/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.widget

import android.content.Context
import android.location.Geocoder
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import fr.matthstudio.themeteo.AppStateManager
import fr.matthstudio.themeteo.LocationIdentifier
import fr.matthstudio.themeteo.ShortTermStepUI
import fr.matthstudio.themeteo.TheMeteo
import fr.matthstudio.themeteo.WeatherDataState
import fr.matthstudio.themeteo.data.DailyForecastUI
import fr.matthstudio.themeteo.data.GpsCoordinates
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.abs

private val Context.widgetDataStore: DataStore<Preferences> by preferencesDataStore(name = "widget_cache")

@Serializable
data class WidgetWeatherData(
    val hourly: List<ShortTermStepUI>? = null,
    val daily: List<DailyForecastUI>? = null,
    val lastUpdatedEpochSeconds: Long,
    val locationIdentifier: LocationIdentifier,
    val cityName: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val timezone: String? = null,
    val lastMultiDayUpdatedEpochSeconds: Long = 0L
)

class WidgetCacheManager(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; allowStructuredMapKeys = true }

    companion object {
        private const val CACHE_EXPIRATION_MINUTES = 60
        private const val COORD_INVALIDATION_DEG = 0.02
    }

    private fun getKeyForLocation(location: LocationIdentifier): Preferences.Key<String> {
        val locString = Json.encodeToString(location)
        return stringPreferencesKey("widget_weather_data_$locString")
    }

    private fun coordsMatch(lat1: Double?, lon1: Double?, lat2: Double, lon2: Double): Boolean {
        if (lat1 == null || lon1 == null) return false
        return abs(lat1 - lat2) <= COORD_INVALIDATION_DEG && abs(lon1 - lon2) <= COORD_INVALIDATION_DEG
    }

    suspend fun saveWidgetData(location: LocationIdentifier, data: WidgetWeatherData) {
        context.widgetDataStore.edit { prefs ->
            prefs[getKeyForLocation(location)] = json.encodeToString(data)
        }
    }

    fun getWidgetData(location: LocationIdentifier): Flow<WidgetWeatherData?> = context.widgetDataStore.data.map { prefs ->
        val key = getKeyForLocation(location)
        prefs[key]?.let { try { json.decodeFromString<WidgetWeatherData>(it) } catch (e: Exception) { null } }
    }

    suspend fun refreshIfNeeded(
        location: LocationIdentifier,
        forceRefresh: Boolean = false,
        includeMultiDay: Boolean = true
    ): WidgetWeatherData? {
        val current = getWidgetData(location).first()
        val nowEpoch = Instant.now().epochSecond
        val cacheAgeSeconds = if (current != null) nowEpoch - current.lastUpdatedEpochSeconds else Long.MAX_VALUE
        val multiDayAgeSeconds = if (current != null && current.lastMultiDayUpdatedEpochSeconds > 0L) {
            nowEpoch - current.lastMultiDayUpdatedEpochSeconds
        } else {
            Long.MAX_VALUE
        }

        return try {
            val app = context.applicationContext as TheMeteo
            val weatherParser = app.container.weatherParser
            var detectedCityName: String? = current?.cityName

            val coords: GpsCoordinates? = when (location) {
                is LocationIdentifier.CurrentUserLocation -> {
                    val directCoords = app.container.locationProvider.getCurrentLocation()
                        ?: AppStateManager.currentGpsPosition.value
                    if (directCoords != null) {
                        AppStateManager.updateGpsPosition(directCoords)
                        val name = weatherParser.getCityName(directCoords.latitude, directCoords.longitude)
                        if (name != null) {
                            detectedCityName = name
                            if (AppStateManager.selectedLocation.value is LocationIdentifier.CurrentUserLocation) {
                                AppStateManager.updateCityName(name)
                            }
                        }
                    }
                    directCoords
                }
                is LocationIdentifier.Saved -> GpsCoordinates(location.location.latitude, location.location.longitude)
            }

            if (coords == null) {
                return current
            }

            val zoneId = weatherParser.resolveLocationZoneId(coords.latitude, coords.longitude)
            val today = LocalDate.now(zoneId)
            val tomorrow = today.plusDays(1)
            val sameCoords = coordsMatch(current?.latitude, current?.longitude, coords.latitude, coords.longitude)
            val isSameDay = current?.daily?.firstOrNull()?.date == today
            val hasNeededDaily = !includeMultiDay || (current?.daily != null && current.daily.size > 1)
            val hasTomorrowHourly = !includeMultiDay ||
                (current?.hourly?.any { it.time.toLocalDate() == tomorrow } == true)

            val hourlyFresh = cacheAgeSeconds < CACHE_EXPIRATION_MINUTES * 60
            val multiDayFresh = !includeMultiDay || (
                multiDayAgeSeconds < CACHE_EXPIRATION_MINUTES * 60 &&
                    hasNeededDaily &&
                    (hasTomorrowHourly || multiDayAgeSeconds < 120)
                )

            if (!forceRefresh &&
                current != null &&
                current.locationIdentifier == location &&
                (location !is LocationIdentifier.CurrentUserLocation || sameCoords) &&
                (current.daily == null || isSameDay) &&
                hourlyFresh &&
                multiDayFresh
            ) {
                return current
            }

            val dayStart = today.atStartOfDay()
            val usablePrevHourly = if (sameCoords && isSameDay) current?.hourly.orEmpty() else emptyList()

            var hourly: List<ShortTermStepUI>? = null
            val needHourlyFetch = forceRefresh ||
                !hourlyFresh ||
                !sameCoords ||
                !isSameDay ||
                current?.hourly.isNullOrEmpty() ||
                (includeMultiDay && !hasTomorrowHourly)
            if (needHourlyFetch) {
                weatherParser.getShortTerm(
                    startHour = dayStart,
                    numHours = 48,
                    latitude = coords.latitude,
                    longitude = coords.longitude,
                    forceRefresh = forceRefresh,
                    requireFullDaysFromJPlus1 = false
                ).collect { state ->
                    if (state is WeatherDataState.SuccessShortTermHourly) hourly = state.data
                }
            }

            var daily: List<DailyForecastUI>? = null
            val daysToFetch = if (includeMultiDay) 7L else 0L
            weatherParser.getDaily(
                date = today,
                nDays = daysToFetch,
                latitude = coords.latitude,
                longitude = coords.longitude,
                forceRefresh = forceRefresh
            ).collect { state ->
                if (state is WeatherDataState.SuccessDaily) daily = state.data
            }

            // Preserve earlier today hours from previous valid cache for same location/day
            val mergedShortTerm: List<ShortTermStepUI>? = if (hourly != null) {
                val freshTimes = hourly.map { it.time }.toHashSet()
                val earliestFresh = hourly.minOfOrNull { it.time }
                val earlierToday = if (earliestFresh != null) {
                    usablePrevHourly.filter {
                        it.time.toLocalDate() == today && it.time.isBefore(earliestFresh) && it.time !in freshTimes
                    }
                } else emptyList()
                (earlierToday + hourly).sortedBy { it.time }
            } else {
                usablePrevHourly.takeIf { it.isNotEmpty() }
            }

            var finalHourly = mergedShortTerm

            // Compléter les créneaux horaires manquants via le moyen terme en découpant les pas 3h en pas 1h
            if (includeMultiDay) {
                val baseHourly = finalHourly.orEmpty()
                val todayHasNight = baseHourly.any { it.time.toLocalDate() == today && it.time.hour in 0..5 }
                val todayHasMorning = baseHourly.any { it.time.toLocalDate() == today && it.time.hour in 6..11 }
                val tomorrowHasEvening = baseHourly.any { it.time.toLocalDate() == tomorrow && it.time.hour >= 18 }
                if (!todayHasNight || !todayHasMorning || !tomorrowHasEvening) {
                    var mediumSteps: List<fr.matthstudio.themeteo.data.MediumTermStepUI>? = null
                    weatherParser.getMediumTerm(
                        startHour = dayStart,
                        endHour = dayStart.plusHours(48),
                        latitude = coords.latitude,
                        longitude = coords.longitude,
                        forceRefresh = forceRefresh
                    ).collect { state ->
                        if (state is WeatherDataState.SuccessMediumTermHourly) mediumSteps = state.data
                    }
                    if (!mediumSteps.isNullOrEmpty()) {
                        val existingTimes = baseHourly.map { it.time }.toHashSet()
                        val maxBackfillEnd = dayStart.plusHours(48)
                        val supplemental = mediumSteps.flatMap { m ->
                            (0..2).mapNotNull { hourOffset ->
                                val t = m.time.plusHours(hourOffset.toLong())
                                if (t.isBefore(dayStart) || !t.isBefore(maxBackfillEnd) || t in existingTimes) {
                                    null
                                } else {
                                    ShortTermStepUI(
                                        time = t,
                                        wmoCode = m.wmoCode,
                                        temperature = m.tempP50,
                                        apparentTemperature = m.apparentTempP50,
                                        pressure = m.pressureP50,
                                        windSpeed = m.windSpeedP50,
                                        windDirection = m.windDirection,
                                        windGust = m.windGustP50,
                                        precipitation = m.totalPrecipitation / 3f,
                                        snowfall = m.snowPrecipitation / 3f,
                                        precipitationProbability = m.precipitationProbability.takeIf { it >= 0 },
                                        thunderstormProbability = m.instabilityProbability.takeIf { it >= 0 },
                                        humidity = m.humidityP50,
                                        cloudCoverLow = m.cloudCoverTotal,
                                        cloudCoverMid = m.cloudCoverTotal,
                                        cloudCoverHigh = m.cloudCoverTotal,
                                        cloudCoverTotal = m.cloudCoverTotal
                                    )
                                }
                            }
                        }
                        if (supplemental.isNotEmpty()) {
                            finalHourly = (baseHourly + supplemental).sortedBy { it.time }
                        }
                    }
                }
            }

            if (finalHourly != null || daily != null) {
                val mergedDaily = when {
                    includeMultiDay && daily != null -> daily
                    !includeMultiDay && sameCoords && isSameDay && current?.daily != null && current.daily.size > 1 && daily != null -> {
                        listOf(daily.first()) + current.daily.filter { it.date > daily.first().date }
                    }
                    else -> daily ?: if (sameCoords && isSameDay) current?.daily else null
                }
                val newMultiDayUpdated = if (includeMultiDay && (daily != null || finalHourly != null)) {
                    nowEpoch
                } else {
                    if (sameCoords && isSameDay) current?.lastMultiDayUpdatedEpochSeconds ?: 0L else 0L
                }
                val newData = WidgetWeatherData(
                    hourly = finalHourly,
                    daily = mergedDaily,
                    lastUpdatedEpochSeconds = nowEpoch,
                    locationIdentifier = location,
                    cityName = detectedCityName,
                    latitude = coords.latitude,
                    longitude = coords.longitude,
                    timezone = zoneId.id,
                    lastMultiDayUpdatedEpochSeconds = newMultiDayUpdated
                )
                saveWidgetData(location, newData)
                newData
            } else current
        } catch (e: Exception) {
            Log.e("WidgetCache", "Refresh failed", e)
            current
        }
    }
}
