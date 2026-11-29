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
import java.time.LocalDateTime
import java.time.ZoneOffset

private val Context.widgetDataStore: DataStore<Preferences> by preferencesDataStore(name = "widget_cache")

@Serializable
data class WidgetWeatherData(
    val hourly: List<ShortTermStepUI>? = null,
    val daily: List<DailyForecastUI>? = null,
    val lastUpdatedEpochSeconds: Long,
    val locationIdentifier: LocationIdentifier,
    val cityName: String? = null
)

class WidgetCacheManager(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; allowStructuredMapKeys = true }

    companion object {
        private val KEY_WIDGET_DATA = stringPreferencesKey("widget_weather_data")
        private const val CACHE_EXPIRATION_MINUTES = 60
    }

    private fun getKeyForLocation(location: LocationIdentifier): Preferences.Key<String> {
        val locString = Json.encodeToString(location)
        return stringPreferencesKey("widget_weather_data_$locString")
    }

    suspend fun saveWidgetData(location: LocationIdentifier, data: WidgetWeatherData) {
        context.widgetDataStore.edit { prefs ->
            prefs[getKeyForLocation(location)] = json.encodeToString(data)
        }
    }

    fun getWidgetData(location: LocationIdentifier): Flow<WidgetWeatherData?> = context.widgetDataStore.data.map { prefs ->
        val key = getKeyForLocation(location)
        prefs[key]?.let { try { json.decodeFromString<WidgetWeatherData>(it) } catch (e: Exception) { null } }
            ?: prefs[KEY_WIDGET_DATA]?.let { try { json.decodeFromString<WidgetWeatherData>(it) } catch (e: Exception) { null } }
    }

    suspend fun refreshIfNeeded(
        location: LocationIdentifier,
        forceRefresh: Boolean = false,
        includeMultiDay: Boolean = true
    ): WidgetWeatherData? {
        val current = getWidgetData(location).first()
        val nowDateTime = LocalDateTime.now()
        val now = nowDateTime.toEpochSecond(ZoneOffset.UTC)
        val today = nowDateTime.toLocalDate()
        val tomorrow = today.plusDays(1)
        val hasNeededDaily = !includeMultiDay || (current?.daily != null && current.daily.size > 1)
        val hasTomorrowHourly = !includeMultiDay ||
            (current?.hourly?.any { it.time.toLocalDate() == tomorrow } == true)
        val cacheAgeSeconds = if (current != null) now - current.lastUpdatedEpochSeconds else Long.MAX_VALUE

        // Ne rafraîchir que si nécessaire (1 heure = 3600 secondes, ou données de demain manquantes après 2 min)
        if (!forceRefresh &&
            current != null &&
            hasNeededDaily &&
            (hasTomorrowHourly || cacheAgeSeconds < 120) &&
            current.locationIdentifier == location &&
            cacheAgeSeconds < CACHE_EXPIRATION_MINUTES * 60
        ) {
            return current
        }

        return try {
            val app = context.applicationContext as TheMeteo
            var detectedCityName: String? = current?.cityName

            val coords: GpsCoordinates? = when (location) {
                is LocationIdentifier.CurrentUserLocation -> {
                    val directCoords = app.container.locationProvider.getCurrentLocation()
                        ?: AppStateManager.currentGpsPosition.value
                    if (directCoords != null) {
                        AppStateManager.updateGpsPosition(directCoords)
                        val name = app.container.weatherParser.getCityName(directCoords.latitude, directCoords.longitude)
                        if (name != null) {
                            detectedCityName = name
                            AppStateManager.updateCityName(name)
                        }
                    }
                    directCoords
                }
                is LocationIdentifier.Saved -> GpsCoordinates(location.location.latitude, location.location.longitude)
            }

            if (coords == null) {
                return current
            }

            val weatherParser = app.container.weatherParser
            val dayStart = today.atStartOfDay()

            var hourly: List<ShortTermStepUI>? = null
            if (!includeMultiDay ||
                current?.hourly == null ||
                !hasTomorrowHourly ||
                forceRefresh ||
                cacheAgeSeconds >= CACHE_EXPIRATION_MINUTES * 60
            ) {
                weatherParser.getShortTerm(dayStart, 48, coords.latitude, coords.longitude).collect { state ->
                    if (state is WeatherDataState.SuccessShortTermHourly) hourly = state.data
                }
            }

            var daily: List<DailyForecastUI>? = null
            val daysToFetch = if (includeMultiDay) 7L else 0L
            weatherParser.getDaily(today, daysToFetch, coords.latitude, coords.longitude).collect { state ->
                if (state is WeatherDataState.SuccessDaily) daily = state.data
            }

            // Compléter les créneaux horaires manquants (nuit/matinée passée ou journée de demain) via le moyen terme déjà en cache
            if (includeMultiDay) {
                val baseHourly = hourly ?: current?.hourly.orEmpty()
                val todayHasNight = baseHourly.any { it.time.toLocalDate() == today && it.time.hour in 0..5 }
                val todayHasMorning = baseHourly.any { it.time.toLocalDate() == today && it.time.hour in 6..11 }
                val tomorrowHasEvening = baseHourly.any { it.time.toLocalDate() == tomorrow && it.time.hour >= 18 }
                if (!todayHasNight || !todayHasMorning || !tomorrowHasEvening) {
                    var mediumSteps: List<fr.matthstudio.themeteo.data.MediumTermStepUI>? = null
                    weatherParser.getMediumTerm(dayStart, dayStart.plusHours(48), coords.latitude, coords.longitude).collect { state ->
                        if (state is WeatherDataState.SuccessMediumTermHourly) mediumSteps = state.data
                    }
                    if (!mediumSteps.isNullOrEmpty()) {
                        val existingTimes = baseHourly.map { it.time }.toHashSet()
                        val supplemental = mediumSteps
                            .filter { it.time !in existingTimes }
                            .map { m ->
                                ShortTermStepUI(
                                    time = m.time,
                                    wmoCode = m.wmoCode,
                                    temperature = m.tempP50,
                                    apparentTemperature = m.apparentTempP50,
                                    pressure = m.pressureP50,
                                    windSpeed = m.windSpeedP50,
                                    windDirection = m.windDirection,
                                    windGust = m.windGustP50,
                                    precipitation = m.totalPrecipitation,
                                    snowfall = m.snowPrecipitation,
                                    precipitationProbability = m.precipitationProbability,
                                    thunderstormProbability = m.instabilityProbability,
                                    humidity = m.humidityP50,
                                    cloudCoverLow = m.cloudCoverTotal,
                                    cloudCoverMid = m.cloudCoverTotal,
                                    cloudCoverHigh = m.cloudCoverTotal,
                                    cloudCoverTotal = m.cloudCoverTotal
                                )
                            }
                        hourly = (baseHourly + supplemental).sortedBy { it.time }
                    }
                }
            }

            if (hourly != null || daily != null) {
                val mergedDaily = when {
                    includeMultiDay && daily != null -> daily
                    !includeMultiDay && current?.daily != null && current.daily.size > 1 && daily != null -> {
                        listOf(daily.first()) + current.daily.filter { it.date > daily.first().date }
                    }
                    else -> daily ?: current?.daily
                }
                val newData = WidgetWeatherData(
                    hourly = hourly ?: current?.hourly,
                    daily = mergedDaily,
                    lastUpdatedEpochSeconds = now,
                    locationIdentifier = location,
                    cityName = detectedCityName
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
