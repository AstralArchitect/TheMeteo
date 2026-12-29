package fr.matthstudio.themeteo

import android.app.Application
import android.location.Location
import android.util.Log
import fr.matthstudio.themeteo.WeatherService
import fr.matthstudio.themeteo.data.DailyForecastUI
import fr.matthstudio.themeteo.data.DailyScenario
import fr.matthstudio.themeteo.data.DailySynopticForecastUI
import fr.matthstudio.themeteo.data.ExtendedForecastUI
import fr.matthstudio.themeteo.data.ForecastTechnicalInfo
import fr.matthstudio.themeteo.data.R2TierDebugInfo
import fr.matthstudio.themeteo.data.GpsCoordinates
import fr.matthstudio.themeteo.data.MediumTermStepUI
import fr.matthstudio.themeteo.dayGraphsActivity.effectiveLiquidRain
import fr.matthstudio.themeteo.dayGraphsActivity.effectiveSnowfall
import fr.matthstudio.themeteo.telemetry.TelemetryManager
import fr.matthstudio.themeteo.utilClasses.AirQualityForecastResponse
import fr.matthstudio.themeteo.utilClasses.AirQualityInfo
import fr.matthstudio.themeteo.utilClasses.DailySunData
import fr.matthstudio.themeteo.utilClasses.FullSunCalculator
import fr.matthstudio.themeteo.utilClasses.MeteoFranceRainResponse
import fr.matthstudio.themeteo.utilClasses.MoonCalculator
import fr.matthstudio.themeteo.utilClasses.MoonData
import fr.matthstudio.themeteo.utilClasses.PollenResponse
import fr.matthstudio.themeteo.utilClasses.VigilanceInfos
import fr.matthstudio.themeteo.utilClasses.computeMediumTermConfidence
import fr.matthstudio.themeteo.utilClasses.round
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds

class WeatherParser(
    private val appContext: Application,
    private val scope: CoroutineScope
) {
    private val weatherService = (appContext as TheMeteo).container.weatherService
    private val weatherCache = NewWeatherCache(appContext as TheMeteo)
    private val locationZoneCache = ConcurrentHashMap<String, ZoneId>()

    private fun roundTo3Decimals(value: Double): Double {
        return round(value * 1000.0) / 1000.0
    }

    private fun zoneCacheKey(lat: Double, lon: Double): String {
        val rLat = roundTo3Decimals(lat).let { if (abs(it) < 0.0005) 0.0 else it }
        val rLon = roundTo3Decimals(lon).let { if (abs(it) < 0.0005) 0.0 else it }
        return "$rLat,$rLon"
    }

    private fun isCurrentlySelectedCoords(lat: Double, lon: Double): Boolean {
        val selected = AppStateManager.selectedLocation.value
        val activeCoords = when (selected) {
            is LocationIdentifier.Saved -> Pair(selected.location.latitude, selected.location.longitude)
            is LocationIdentifier.CurrentUserLocation -> AppStateManager.currentGpsPosition.value?.let {
                Pair(it.latitude, it.longitude)
            }
        } ?: return false
        return abs(roundTo3Decimals(activeCoords.first) - roundTo3Decimals(lat)) < 0.002 &&
            abs(roundTo3Decimals(activeCoords.second) - roundTo3Decimals(lon)) < 0.002
    }

    private var lastResolvedCoords: Pair<Double, Double>? = null

    companion object {
        fun expectedHoursInLocalDay(date: LocalDate, zoneId: ZoneId): Int {
            val start = date.atStartOfDay(zoneId)
            val end = date.plusDays(1).atStartOfDay(zoneId)
            return Duration.between(start, end).toHours().toInt().coerceIn(23, 25)
        }

        fun hasCompleteShortTermDay(
            steps: List<ShortTermStepUI>,
            date: LocalDate,
            zoneId: ZoneId
        ): Boolean {
            val startInstant = date.atStartOfDay(zoneId).toInstant()
            val endInstant = date.plusDays(1).atStartOfDay(zoneId).toInstant()
            val expected = Duration.between(startInstant, endInstant).toHours().toInt()
            if (expected <= 0) return false
            val distinctHours = steps.asSequence()
                .map { it.time.toInstant(ZoneOffset.UTC) }
                .filter { !it.isBefore(startInstant) && it.isBefore(endInstant) }
                .map { it.epochSecond / 3600L }
                .distinct()
                .count()
            return distinctHours >= expected
        }

        fun utcToLocalDisplay(utc: LocalDateTime): LocalDateTime {
            return utc.atOffset(ZoneOffset.UTC)
                .atZoneSameInstant(ZoneId.systemDefault())
                .toLocalDateTime()
        }
    }

    init {
        startHourlyTicker()
    }

    fun clearCacheTimes() {
        weatherCache.clearFetchTimes()
        weatherService.clearVolatileCaches()
    }

    suspend fun forceRefreshAll(latitude: Double, longitude: Double) {
        val lat = roundTo3Decimals(latitude)
        val lon = roundTo3Decimals(longitude)
        coroutineScope {
            val shortDeferred = async { fetchShortTermForecast(lat, lon, forceRefresh = true) }
            val mediumDeferred = async { fetchMediumTermForecast(lat, lon, forceRefresh = true) }
            val longDeferred = async { fetchLongTermForecast(lat, lon, forceRefresh = true) }
            shortDeferred.await()
            mediumDeferred.await()
            longDeferred.await()
        }
    }

    private fun startHourlyTicker() {
        scope.launch {
            while (isActive) {
                lastResolvedCoords?.let { (lat, lon) ->
                    updateCurrentWmoAndNight(lat, lon)
                }
                val delayMs = getMillisToNextHour()
                delay(delayMs)
            }
        }
    }

    private fun getMillisToNextHour(): Long {
        val now = LocalDateTime.now()
        val nextHour = now.plusHours(1).withMinute(0).withSecond(0).withNano(0)
        return Duration.between(now, nextHour).toMillis().coerceAtLeast(1000L) + 50L
    }

    fun resolveLocationZoneIdCached(latitude: Double, longitude: Double): ZoneId? {
        val lat = roundTo3Decimals(latitude)
        val lon = roundTo3Decimals(longitude)
        val cacheKey = zoneCacheKey(lat, lon)
        locationZoneCache[cacheKey]?.let { return it }

        val savedMatch = AppStateManager.savedLocations.value.find { saved ->
            abs(roundTo3Decimals(saved.latitude) - lat) < 0.002 &&
                abs(roundTo3Decimals(saved.longitude) - lon) < 0.002 &&
                saved.timezone != null
        }
        savedMatch?.timezone?.let { tz ->
            runCatching { ZoneId.of(tz) }.getOrNull()?.let { parsed ->
                locationZoneCache[cacheKey] = parsed
                return parsed
            }
        }

        if (isCurrentlySelectedCoords(lat, lon)) {
            AppStateManager.sunData.value?.zoneId?.let { return it }
        }
        return null
    }

    suspend fun resolveLocationZoneId(latitude: Double, longitude: Double): ZoneId {
        val lat = roundTo3Decimals(latitude)
        val lon = roundTo3Decimals(longitude)
        val cacheKey = zoneCacheKey(lat, lon)

        locationZoneCache[cacheKey]?.let { return it }

        val savedList = AppStateManager.savedLocations.value
        val savedMatch = savedList.find { saved ->
            abs(roundTo3Decimals(saved.latitude) - lat) < 0.002 &&
                abs(roundTo3Decimals(saved.longitude) - lon) < 0.002
        }
        savedMatch?.timezone?.let { tz ->
            runCatching { ZoneId.of(tz) }.getOrNull()?.let { parsed ->
                locationZoneCache[cacheKey] = parsed
                return parsed
            }
        }

        val resolvedTz = weatherService.getTimezoneFromCoords(lat, lon, appContext)
        if (resolvedTz != null) {
            val parsedZone = runCatching { ZoneId.of(resolvedTz) }.getOrNull()
            if (parsedZone != null) {
                locationZoneCache[cacheKey] = parsedZone
                if (savedMatch != null && savedMatch.timezone != resolvedTz) {
                    (appContext as? TheMeteo)?.container?.userLocationsRepository?.updateLocationTimezone(
                        savedMatch.latitude,
                        savedMatch.longitude,
                        resolvedTz
                    )
                    val selected = AppStateManager.selectedLocation.value
                    if (selected is LocationIdentifier.Saved &&
                        abs(roundTo3Decimals(selected.location.latitude) - lat) < 0.002 &&
                        abs(roundTo3Decimals(selected.location.longitude) - lon) < 0.002
                    ) {
                        AppStateManager.updateSelectedLocation(
                            LocationIdentifier.Saved(selected.location.copy(timezone = resolvedTz))
                        )
                    }
                }
                return parsedZone
            }
        }

        return ZoneId.systemDefault()
    }

    suspend fun updateCurrentWmoAndNight(latitude: Double, longitude: Double) {
        val lat = roundTo3Decimals(latitude)
        val lon = roundTo3Decimals(longitude)
        if (!isCurrentlySelectedCoords(lat, lon)) {
            return
        }
        lastResolvedCoords = Pair(lat, lon)

        val locationZone = resolveLocationZoneId(lat, lon)

        val (sunData, moonData) = withContext(Dispatchers.Default) {
            val sunCalc = FullSunCalculator(lat, lon, locationZone)
            val sData = sunCalc.getCompleteSunData(LocalDate.now(locationZone))

            val moonCalc = MoonCalculator(lat, lon, locationZone)
            val currentPos = moonCalc.getMoonPosition(LocalDateTime.now(locationZone))
            val dailyEvents = moonCalc.getDailyEvents(LocalDate.now(locationZone))
            val mData = MoonData(
                dailyEvents = dailyEvents,
                currentPosition = currentPos,
                zoneId = locationZone,
                isNorthernHemisphere = lat >= 0.0
            )
            Pair(sData, mData)
        }

        // Re-check after suspend calculation in case the user switched cities meanwhile
        if (!isCurrentlySelectedCoords(lat, lon)) {
            return
        }

        AppStateManager.updateSunData(sunData)
        AppStateManager.updateIsNight(sunData.currentPosition.elevation <= 0.0)
        AppStateManager.updateMoonData(moonData)

        val shortKey = weatherService.resolveShortCacheKeySync(lon, lat)
        val cachedPoint = weatherCache.getCachedShortByKeyIfUsable(shortKey)
        if (cachedPoint != null && isCurrentlySelectedCoords(lat, lon)) {
            val now = LocalDateTime.now(locationZone).withMinute(0).withSecond(0).withNano(0)

            val currentStep = cachedPoint.steps.find { step ->
                val stepLocal = step.time.atZone(ZoneId.of("UTC")).withZoneSameInstant(locationZone).toLocalDateTime()
                stepLocal == now
            } ?: cachedPoint.steps.minByOrNull { step ->
                val stepLocal = step.time.atZone(ZoneId.of("UTC")).withZoneSameInstant(locationZone).toLocalDateTime()
                abs(Duration.between(stepLocal, now).toMinutes())
            }

            currentStep?.let { step ->
                AppStateManager.updateCurrentWmoCode(step.wmoCode)
            }
        }
    }

    suspend fun getCityName(lat: Double, lon: Double): String? {
        val roundedLat = roundTo3Decimals(lat)
        val roundedLon = roundTo3Decimals(lon)
        return weatherService.getCityNameFromCoords(roundedLat, roundedLon, appContext)
    }

    suspend fun getCachedOrFetchShortTerm(latitude: Double, longitude: Double): ShortTermForecastUI? {
        return fetchShortTermForecast(latitude = latitude, longitude = longitude, forceRefresh = false)
    }

    private fun filterShortTermSteps(
        steps: List<ShortTermStepUI>,
        startHour: LocalDateTime,
        endHour: LocalDateTime,
        zoneId: ZoneId
    ): List<ShortTermStepUI> {
        val startInstant = startHour.atZone(zoneId).toInstant()
        val endInstant = endHour.atZone(zoneId).toInstant()
        return steps.mapNotNull { step ->
            val stepInstant = step.time.toInstant(ZoneOffset.UTC)
            if (!stepInstant.isBefore(startInstant) && stepInstant.isBefore(endInstant)) {
                val localTime = stepInstant.atZone(zoneId).toLocalDateTime()
                step.copy(time = localTime)
            } else {
                null
            }
        }
    }

    private fun updateCurrentWmoFromSteps(
        steps: List<ShortTermStepUI>,
        lat: Double,
        lon: Double,
        zoneId: ZoneId
    ) {
        if (!isCurrentlySelectedCoords(lat, lon)) return
        val now = LocalDateTime.now(zoneId).withMinute(0).withSecond(0).withNano(0)
        val currentStep = steps.find { step ->
            val stepLocal = step.time.atZone(ZoneId.of("UTC")).withZoneSameInstant(zoneId).toLocalDateTime()
            stepLocal == now
        } ?: steps.minByOrNull { step ->
            val stepLocal = step.time.atZone(ZoneId.of("UTC")).withZoneSameInstant(zoneId).toLocalDateTime()
            abs(Duration.between(stepLocal, now).toMinutes())
        }
        currentStep?.let { step ->
            AppStateManager.updateCurrentWmoCode(step.wmoCode)
        }
    }

    fun getShortTerm(
        startHour: LocalDateTime,
        numHours: Int,
        latitude: Double,
        longitude: Double,
        forceRefresh: Boolean = false,
        keepObserving: Boolean = false,
        onInitialLoadComplete: (() -> Unit)? = null,
        requireFullDaysFromJPlus1: Boolean = true
    ): Flow<WeatherDataState> = flow {
        val lat = roundTo3Decimals(latitude)
        val lon = roundTo3Decimals(longitude)
        val zoneId = resolveLocationZoneId(lat, lon)
        val today = LocalDate.now(zoneId)
        val midnightLocal = today.atStartOfDay()
        val cutoffLocal = midnightLocal.plusHours(72)

        if (!startHour.isBefore(cutoffLocal)) {
            emit(WeatherDataState.Error("Short term forecast not available beyond H+72"))
            onInitialLoadComplete?.invoke()
            return@flow
        }

        val requestedEnd = startHour.plusHours(numHours.toLong())
        val endHour = if (requireFullDaysFromJPlus1 && requestedEnd.isAfter(cutoffLocal)) cutoffLocal else requestedEnd
        var shortKey = weatherService.resolveShortCacheKeySync(lon, lat)

        fun hasRequiredFullDays(forecast: ShortTermForecastUI): Boolean {
            if (!requireFullDaysFromJPlus1) return true
            val firstDay = startHour.toLocalDate()
            val lastDay = endHour.minusSeconds(1).toLocalDate()
            var d = firstDay
            while (!d.isAfter(lastDay)) {
                if (d.isAfter(today) && !hasCompleteShortTermDay(forecast.steps, d, zoneId)) {
                    return false
                }
                d = d.plusDays(1)
            }
            return true
        }

        fun buildShortSuccess(forecast: ShortTermForecastUI): WeatherDataState.SuccessShortTermHourly? {
            if (!hasRequiredFullDays(forecast)) return null
            val filtered = filterShortTermSteps(forecast.steps, startHour, endHour, zoneId)
            return if (filtered.isNotEmpty()) {
                WeatherDataState.SuccessShortTermHourly(filtered, forecast.runHour)
            } else {
                null
            }
        }

        // 1. Émission immédiate du cache utilisable si présent (Stale-While-Revalidate)
        var hasEmittedData = false
        var lastEmittedSuccess: WeatherDataState.SuccessShortTermHourly? = null
        if (!forceRefresh) {
            val initialCached = weatherCache.getCachedShortByKeyIfUsable(shortKey)
            if (initialCached != null) {
                val cachedSuccess = buildShortSuccess(initialCached)
                if (cachedSuccess != null) {
                    updateCurrentWmoFromSteps(initialCached.steps, lat, lon, zoneId)
                    emit(cachedSuccess)
                    lastEmittedSuccess = cachedSuccess
                    hasEmittedData = true
                }
            }
        }

        if (!hasEmittedData) {
            emit(WeatherDataState.Loading)
        }

        // 2. Revalidation réseau
        val forecast = fetchShortTermForecast(lat, lon, forceRefresh)
        shortKey = weatherService.resolveShortCacheKeySync(lon, lat) ?: shortKey
        if (forecast == null) {
            if (!hasEmittedData) {
                emit(WeatherDataState.Error("Unable to get short term forecast"))
            }
        } else {
            val success = buildShortSuccess(forecast)
            updateCurrentWmoFromSteps(forecast.steps, lat, lon, zoneId)
            if (success != null) {
                if (success != lastEmittedSuccess) {
                    emit(success)
                    lastEmittedSuccess = success
                }
                hasEmittedData = true
            } else if (!hasEmittedData) {
                emit(WeatherDataState.Error("Short term forecast does not cover full required day(s)"))
            }
        }

        onInitialLoadComplete?.invoke()

        if (!keepObserving) return@flow

        // 3. Reprise différée en cas d'échec initial et observation réactive du cache
        val retryDelaysMs = longArrayOf(3_000L, 7_000L, 15_000L)
        var retryIndex = 0
        while (currentCoroutineContext().isActive && !hasEmittedData && retryIndex < retryDelaysMs.size) {
            val notified = withTimeoutOrNull(retryDelaysMs[retryIndex]) {
                weatherCache.shortKeyUpdates.first { shortKey == null || it == shortKey }
            }
            val candidate = if (notified != null) {
                val resolvedKey = weatherService.resolveShortCacheKeySync(lon, lat) ?: notified
                shortKey = resolvedKey
                weatherCache.getCachedShortByKeyIfUsable(resolvedKey)
            } else {
                val fetched = fetchShortTermForecast(lat, lon, forceRefresh = false)
                shortKey = weatherService.resolveShortCacheKeySync(lon, lat) ?: shortKey
                fetched
            }
            if (candidate != null) {
                val success = buildShortSuccess(candidate)
                if (success != null) {
                    updateCurrentWmoFromSteps(candidate.steps, lat, lon, zoneId)
                    if (success != lastEmittedSuccess) {
                        emit(success)
                        lastEmittedSuccess = success
                    }
                    hasEmittedData = true
                    break
                }
            }
            if (notified == null) {
                retryIndex++
            }
        }

        if (currentCoroutineContext().isActive) {
            weatherCache.shortKeyUpdates
                .filter { shortKey == null || it == shortKey }
                .collect { emittedKey ->
                    val resolvedKey = weatherService.resolveShortCacheKeySync(lon, lat) ?: emittedKey
                    shortKey = resolvedKey
                    val updated = weatherCache.getCachedShortByKeyIfUsable(resolvedKey) ?: return@collect
                    val updatedSuccess = buildShortSuccess(updated) ?: return@collect
                    if (updatedSuccess != lastEmittedSuccess) {
                        updateCurrentWmoFromSteps(updated.steps, lat, lon, zoneId)
                        emit(updatedSuccess)
                        lastEmittedSuccess = updatedSuccess
                    }
                }
        }
    }

    fun getMediumTerm(
        startHour: LocalDateTime,
        endHour: LocalDateTime,
        latitude: Double,
        longitude: Double,
        forceRefresh: Boolean = false
    ): Flow<WeatherDataState> = flow {
        val lat = roundTo3Decimals(latitude)
        val lon = roundTo3Decimals(longitude)
        val zoneId = resolveLocationZoneId(lat, lon)
        val mediumKey = weatherService.resolveMediumCacheKeySync(lon, lat)

        fun buildMediumSteps(forecast: ExtendedForecastUI): List<MediumTermStepUI> {
            val startInstant = startHour.atZone(zoneId).toInstant()
            val endInstant = endHour.atZone(zoneId).toInstant()
            return forecast.mediumTermSteps.mapNotNull { step ->
                val stepInstant = step.time.toInstant(ZoneOffset.UTC)
                if (!stepInstant.isBefore(startInstant) && stepInstant.isBefore(endInstant)) {
                    val localTime = stepInstant.atZone(zoneId).toLocalDateTime()
                    step.copy(time = localTime)
                } else {
                    null
                }
            }
        }

        var hasEmittedData = false
        var lastEmittedSuccess: WeatherDataState.SuccessMediumTermHourly? = null
        if (!forceRefresh) {
            val initialCached = weatherCache.getCachedMediumByKeyIfUsable(mediumKey)
            if (initialCached != null) {
                val cachedFiltered = buildMediumSteps(initialCached)
                if (cachedFiltered.isNotEmpty()) {
                    val state = WeatherDataState.SuccessMediumTermHourly(cachedFiltered)
                    emit(state)
                    lastEmittedSuccess = state
                    hasEmittedData = true
                }
            }
        }

        if (!hasEmittedData) {
            emit(WeatherDataState.Loading)
        }

        val mediumForecast = fetchMediumTermForecast(lat, lon, forceRefresh)
        if (mediumForecast == null) {
            if (!hasEmittedData) {
                emit(WeatherDataState.Error("Unable to get extended forecast"))
            }
            return@flow
        }

        val finalValue = buildMediumSteps(mediumForecast)

        if (finalValue.isNotEmpty()) {
            val state = WeatherDataState.SuccessMediumTermHourly(finalValue)
            if (state != lastEmittedSuccess) {
                emit(state)
            }
        } else if (!hasEmittedData) {
            emit(WeatherDataState.Error("No medium term steps available for this period"))
        }
    }

    fun getLongTerm(
        startDate: LocalDate,
        endDate: LocalDate,
        latitude: Double,
        longitude: Double,
        forceRefresh: Boolean = false
    ): Flow<WeatherDataState> = flow {
        val lat = roundTo3Decimals(latitude)
        val lon = roundTo3Decimals(longitude)
        val zoneId = resolveLocationZoneId(lat, lon)
        val sunCalculator = FullSunCalculator(lat, lon, zoneId)
        val longKey = weatherService.resolveLongCacheKeySync(lon, lat)

        fun buildLongTermList(longForecast: ExtendedForecastUI): List<DailySynopticForecastUI> {
            val resultList = mutableListOf<DailySynopticForecastUI>()
            var currentDate = startDate
            while (!currentDate.isAfter(endDate)) {
                val targetDate = currentDate
                val sunData = sunCalculator.getDailySunData(targetDate)
                val matchingDay = longForecast.longTermDays.find { day ->
                    day.date == targetDate || day.scenarios.any { scenario ->
                        scenario.steps.any { step ->
                            step.time.atZone(ZoneId.of("UTC")).withZoneSameInstant(zoneId).toLocalDate() == targetDate
                        }
                    }
                }

                if (matchingDay != null) {
                    val convertedScenarios = matchingDay.scenarios.mapNotNull { scenario ->
                        val daySteps = scenario.steps.ifEmpty { emptyList() }
                        if (daySteps.isEmpty()) null
                        else {
                            val scenarioDayWmo = computeDailyWmoCode(
                                daySteps.map { DailyWmoSample(it.time, it.wmoCode, it.precipitation, stepHours = 6) },
                                zoneId,
                                sunData
                            )
                            scenario.copy(
                                wmoCode = scenarioDayWmo,
                                steps = daySteps
                            )
                        }
                    }

                    if (convertedScenarios.isNotEmpty()) {
                        resultList.add(
                            DailySynopticForecastUI(
                                dayNumber = matchingDay.dayNumber,
                                date = targetDate,
                                scenarios = convertedScenarios
                            )
                        )
                    }
                }

                currentDate = currentDate.plusDays(1)
            }
            return resultList
        }

        var hasEmittedData = false
        var lastEmittedList: List<DailySynopticForecastUI>? = null
        if (!forceRefresh) {
            val initialCached = weatherCache.getCachedLongByKeyIfUsable(longKey)
            if (initialCached != null) {
                val cachedList = buildLongTermList(initialCached)
                if (cachedList.isNotEmpty()) {
                    emit(WeatherDataState.SuccessLongTermDaily(cachedList))
                    lastEmittedList = cachedList
                    hasEmittedData = true
                }
            }
        }

        if (!hasEmittedData) {
            emit(WeatherDataState.Loading)
        }

        val longForecast = fetchLongTermForecast(lat, lon, forceRefresh)
        if (longForecast == null) {
            if (!hasEmittedData) {
                emit(WeatherDataState.Error("Unable to get extended forecast"))
            }
            return@flow
        }

        val resultList = buildLongTermList(longForecast)
        if (resultList.isNotEmpty()) {
            if (resultList != lastEmittedList) {
                emit(WeatherDataState.SuccessLongTermDaily(resultList))
            }
        } else if (!hasEmittedData) {
            emit(WeatherDataState.Error("No long term forecast available for $startDate"))
        }
    }

    internal fun computeDailyWmoCode(
        samples: List<DailyWmoSample>,
        zoneId: ZoneId,
        sunData: DailySunData? = null
    ): Int = aggregateDailyWmo(samples, zoneId, sunData)

    fun getDaily(
        date: LocalDate,
        nDays: Long,
        latitude: Double,
        longitude: Double,
        forceRefresh: Boolean = false,
        keepObserving: Boolean = false,
        onInitialLoadComplete: (() -> Unit)? = null
    ): Flow<WeatherDataState> = getDaily(date, date.plusDays(nDays), latitude, longitude, forceRefresh, keepObserving, onInitialLoadComplete)

    private fun buildDailyForecastList(
        shortForecast: ShortTermForecastUI?,
        extendedForecast: ExtendedForecastUI?,
        startDate: LocalDate,
        endDate: LocalDate,
        lat: Double,
        lon: Double,
        zoneId: ZoneId
    ): List<DailyForecastUI> {
        val resultList = mutableListOf<DailyForecastUI>()
        val today = LocalDate.now(zoneId)
        val sunCalculator = FullSunCalculator(lat, lon, zoneId)
        val sunTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
        var currentDate = startDate
        while (!currentDate.isAfter(endDate)) {
            val daysDiff = ChronoUnit.DAYS.between(today, currentDate)
            val sunData = sunCalculator.getDailySunData(currentDate)
            val sunriseStr = sunData.sunrise.format(sunTimeFormatter)
            val sunsetStr = sunData.sunset.format(sunTimeFormatter)

            val shortSteps = shortForecast?.steps?.filter { step ->
                step.time.atZone(ZoneId.of("UTC")).withZoneSameInstant(zoneId).toLocalDate() == currentDate
            }

            val mediumSteps = extendedForecast?.mediumTermSteps?.filter { step ->
                step.time.atZone(ZoneId.of("UTC")).withZoneSameInstant(zoneId).toLocalDate() == currentDate
            }

            val synopticDay = extendedForecast?.longTermDays?.find { day ->
                day.date == currentDate || day.scenarios.any { scenario ->
                    scenario.steps.any { step ->
                        step.time.atZone(ZoneId.of("UTC")).withZoneSameInstant(zoneId).toLocalDate() == currentDate
                    }
                }
            }

            val nowLocalHour = LocalDateTime.now(zoneId).withMinute(0).withSecond(0).withNano(0)
            val hasRemainingTodayShortSteps = shortSteps?.any { step ->
                val stepLocal = step.time.atZone(ZoneId.of("UTC")).withZoneSameInstant(zoneId).toLocalDateTime()
                !stepLocal.isBefore(nowLocalHour)
            } ?: false

            val canUseShortTerm = when {
                daysDiff == 0L -> !shortSteps.isNullOrEmpty() && (hasRemainingTodayShortSteps || mediumSteps.isNullOrEmpty())
                daysDiff >= 1L -> shortForecast != null && hasCompleteShortTermDay(shortForecast.steps, currentDate, zoneId)
                else -> false
            }

            val dailyUI: DailyForecastUI? = when {
                canUseShortTerm && !shortSteps.isNullOrEmpty() -> {
                    val effectiveSteps = shortSteps.filterNot { it.isMissingData }.ifEmpty { shortSteps }
                    val minTemp = effectiveSteps.minOf { it.temperature }
                    val maxTemp = effectiveSteps.maxOf { it.temperature }
                    val precipSum = effectiveSteps.sumOf { it.precipitation.toDouble() }.toFloat()
                    val snowSum = effectiveSteps.sumOf {
                        effectiveSnowfall(it.precipitation, it.snowfall, it.temperature, it.temperature, it.wmoCode).toDouble()
                    }.toFloat()
                    val rainSum = effectiveSteps.sumOf {
                        effectiveLiquidRain(it.precipitation, it.snowfall, it.temperature, it.temperature, it.wmoCode).toDouble()
                    }.toFloat()
                    val precipProb = effectiveSteps.mapNotNull { it.precipitationProbability }.maxOrNull()?.coerceAtLeast(0) ?: 0
                    val maxWind = effectiveSteps.maxOf { it.windSpeed }
                    val maxGust = effectiveSteps.maxOfOrNull { it.windGust } ?: maxWind
                    val windDir = effectiveSteps.maxByOrNull { it.windSpeed }?.windDirection ?: 0f
                    val wmo = computeDailyWmoCode(
                        effectiveSteps.map { DailyWmoSample(it.time, it.wmoCode, it.precipitation, stepHours = 1) },
                        zoneId,
                        sunData
                    )

                    DailyForecastUI(
                        date = currentDate,
                        wmoCode = wmo,
                        minTemperature = minTemp,
                        maxTemperature = maxTemp,
                        precipitationSum = precipSum,
                        precipitationProbability = precipProb,
                        maxWindSpeed = maxWind,
                        maxWindGust = maxGust,
                        dominantWindDirection = windDir,
                        sunrise = sunriseStr,
                        sunset = sunsetStr,
                        rainSum = rainSum,
                        snowfallSum = snowSum
                    )
                }

                daysDiff < 7 && !mediumSteps.isNullOrEmpty() -> {
                    val minTemp = mediumSteps.minOf { it.tempP50.toDouble() }.toFloat()
                    val maxTemp = mediumSteps.maxOf { it.tempP50.toDouble() }.toFloat()
                    val precipSum = mediumSteps.sumOf { it.totalPrecipitation.toDouble() }.toFloat()
                    val snowSum = mediumSteps.sumOf {
                        effectiveSnowfall(it.totalPrecipitation, it.snowPrecipitation, it.tempP50, it.tempP90, it.wmoCode).toDouble()
                    }.toFloat()
                    val rainSum = mediumSteps.sumOf {
                        effectiveLiquidRain(it.totalPrecipitation, it.snowPrecipitation, it.tempP50, it.tempP90, it.wmoCode).toDouble()
                    }.toFloat()
                    val precipProb = mediumSteps.maxOf { it.precipitationProbability.coerceAtLeast(0) }
                    val maxWind = mediumSteps.maxOf { it.windSpeedP50 }
                    val maxGust = mediumSteps.maxOfOrNull { it.windGustP50 } ?: maxWind
                    val windDir = mediumSteps.maxByOrNull { it.windSpeedP50 }?.windDirection ?: 0f
                    val wmo = computeDailyWmoCode(
                        mediumSteps.map { DailyWmoSample(it.time, it.wmoCode, it.totalPrecipitation, stepHours = 3) },
                        zoneId,
                        sunData
                    )
                    val confidenceAssessment = computeMediumTermConfidence(mediumSteps) {
                        it.time.atZone(ZoneOffset.UTC).withZoneSameInstant(zoneId).hour
                    }
                    confidenceAssessment?.let { assessment ->
                        Log.d(
                            "MediumTermConfidence",
                            String.format(
                                java.util.Locale.US,
                                "[%.3f,%.3f] %s (J+%d): score=%d/5 combined=%.2f | T=%.1f°C (s=%.2f,%s) W=(s=%.2f,%s) P=%.1fhPa (s=%.2f,%s) C=%.0f%% (hasP=%b,%s) drivers=%s",
                                lat,
                                lon,
                                currentDate,
                                daysDiff,
                                assessment.score,
                                assessment.combinedScore,
                                assessment.tempSpreadP75,
                                assessment.tempScore,
                                assessment.tempStatus,
                                assessment.windScoreP75,
                                assessment.windStatus,
                                assessment.pressureSpreadP75,
                                assessment.pressureScore,
                                assessment.pressureStatus,
                                assessment.cloudSpreadP75,
                                assessment.hasCloudPercentiles,
                                assessment.cloudStatus,
                                assessment.mainDrivers
                            )
                        )
                    }
                    val confidenceScore = confidenceAssessment?.score

                    DailyForecastUI(
                        date = currentDate,
                        wmoCode = wmo,
                        minTemperature = minTemp,
                        maxTemperature = maxTemp,
                        precipitationSum = precipSum,
                        precipitationProbability = precipProb,
                        maxWindSpeed = maxWind,
                        maxWindGust = maxGust,
                        dominantWindDirection = windDir,
                        sunrise = sunriseStr,
                        sunset = sunsetStr,
                        rainSum = rainSum,
                        snowfallSum = snowSum,
                        confidenceScore = confidenceScore
                    )
                }

                synopticDay != null && synopticDay.scenarios.isNotEmpty() -> {
                    val allScenarios = synopticDay.scenarios.map { scenarioItem ->
                        val steps = scenarioItem.steps
                        val minTemp = if (steps.isNotEmpty()) steps.minOf { it.tempP50.toDouble() }.toFloat() else 0f
                        val maxTemp = if (steps.isNotEmpty()) steps.maxOf { it.tempP50.toDouble() }.toFloat() else 0f
                        val precipProb = if (steps.isNotEmpty()) steps.maxOf { it.precipitationProbability.coerceAtLeast(0) } else 0
                        val maxWind = if (steps.isNotEmpty()) steps.maxOf { it.windSpeedP50 } else 0f
                        val windDir = steps.maxByOrNull { it.windSpeedP50 }?.windDirection ?: 0f
                        val snowSum = if (steps.isNotEmpty()) {
                            steps.sumOf {
                                effectiveSnowfall(it.precipitation, 0f, it.tempP50, it.tempP90, it.wmoCode).toDouble()
                            }.toFloat()
                        } else 0f
                        val rainSum = if (steps.isNotEmpty()) {
                            steps.sumOf {
                                effectiveLiquidRain(it.precipitation, 0f, it.tempP50, it.tempP90, it.wmoCode).toDouble()
                            }.toFloat()
                        } else scenarioItem.precipitationSum

                        val scenarioWmo = if (steps.isNotEmpty()) {
                            computeDailyWmoCode(
                                steps.map { DailyWmoSample(it.time, it.wmoCode, it.precipitation, stepHours = 6) },
                                zoneId,
                                sunData
                            )
                        } else {
                            scenarioItem.wmoCode
                        }

                        DailyScenario(
                            percentage = kotlin.math.round(scenarioItem.probability).toInt(),
                            wmo = scenarioWmo,
                            minTemperature = minTemp,
                            maxTemperature = maxTemp,
                            precipitationProbability = precipProb,
                            maxWindSpeed = maxWind,
                            dominantWindDirection = windDir,
                            precipitationSum = scenarioItem.precipitationSum,
                            rainSum = rainSum,
                            snowfallSum = snowSum
                        )
                    }

                    val mainScenario = allScenarios.first()
                    val mainSteps = synopticDay.scenarios.first().steps
                    val maxGust = mainSteps.maxOfOrNull { it.windGustP50 } ?: mainScenario.maxWindSpeed
                    val precipSumMain = mainScenario.precipitationSum

                    DailyForecastUI(
                        date = currentDate,
                        wmoCode = mainScenario.wmo,
                        minTemperature = mainScenario.minTemperature,
                        maxTemperature = mainScenario.maxTemperature,
                        precipitationSum = precipSumMain,
                        precipitationProbability = mainScenario.precipitationProbability,
                        maxWindSpeed = mainScenario.maxWindSpeed,
                        maxWindGust = maxGust,
                        dominantWindDirection = mainScenario.dominantWindDirection,
                        sunrise = sunriseStr,
                        sunset = sunsetStr,
                        scenario = mainScenario,
                        scenarios = allScenarios,
                        rainSum = mainScenario.rainSum,
                        snowfallSum = mainScenario.snowfallSum
                    )
                }

                !mediumSteps.isNullOrEmpty() -> {
                    val minTemp = mediumSteps.minOf { it.tempP50.toDouble() }.toFloat()
                    val maxTemp = mediumSteps.maxOf { it.tempP50.toDouble() }.toFloat()
                    val precipSum = mediumSteps.sumOf { it.totalPrecipitation.toDouble() }.toFloat()
                    val snowSum = mediumSteps.sumOf {
                        effectiveSnowfall(it.totalPrecipitation, it.snowPrecipitation, it.tempP50, it.tempP90, it.wmoCode).toDouble()
                    }.toFloat()
                    val rainSum = mediumSteps.sumOf {
                        effectiveLiquidRain(it.totalPrecipitation, it.snowPrecipitation, it.tempP50, it.tempP90, it.wmoCode).toDouble()
                    }.toFloat()
                    val precipProb = mediumSteps.maxOf { it.precipitationProbability.coerceAtLeast(0) }
                    val maxWind = mediumSteps.maxOf { it.windSpeedP50 }
                    val maxGust = mediumSteps.maxOfOrNull { it.windGustP50 } ?: maxWind
                    val windDir = mediumSteps.maxByOrNull { it.windSpeedP50 }?.windDirection ?: 0f
                    val wmo = computeDailyWmoCode(
                        mediumSteps.map { DailyWmoSample(it.time, it.wmoCode, it.totalPrecipitation, stepHours = 3) },
                        zoneId,
                        sunData
                    )
                    val confidenceAssessment = computeMediumTermConfidence(mediumSteps) {
                        it.time.atZone(ZoneOffset.UTC).withZoneSameInstant(zoneId).hour
                    }
                    confidenceAssessment?.let { assessment ->
                        Log.d(
                            "MediumTermConfidence",
                            String.format(
                                java.util.Locale.US,
                                "[%.3f,%.3f] %s (J+%d,fallback): score=%d/5 combined=%.2f | T=%.1f°C (s=%.2f,%s) W=(s=%.2f,%s) P=%.1fhPa (s=%.2f,%s) C=%.0f%% (hasP=%b,%s) drivers=%s",
                                lat,
                                lon,
                                currentDate,
                                daysDiff,
                                assessment.score,
                                assessment.combinedScore,
                                assessment.tempSpreadP75,
                                assessment.tempScore,
                                assessment.tempStatus,
                                assessment.windScoreP75,
                                assessment.windStatus,
                                assessment.pressureSpreadP75,
                                assessment.pressureScore,
                                assessment.pressureStatus,
                                assessment.cloudSpreadP75,
                                assessment.hasCloudPercentiles,
                                assessment.cloudStatus,
                                assessment.mainDrivers
                            )
                        )
                    }
                    val confidenceScore = confidenceAssessment?.score

                    DailyForecastUI(
                        date = currentDate,
                        wmoCode = wmo,
                        minTemperature = minTemp,
                        maxTemperature = maxTemp,
                        precipitationSum = precipSum,
                        precipitationProbability = precipProb,
                        maxWindSpeed = maxWind,
                        maxWindGust = maxGust,
                        dominantWindDirection = windDir,
                        sunrise = sunriseStr,
                        sunset = sunsetStr,
                        rainSum = rainSum,
                        snowfallSum = snowSum,
                        confidenceScore = confidenceScore
                    )
                }

                daysDiff == 0L && !shortSteps.isNullOrEmpty() -> {
                    val effectiveSteps = shortSteps.filterNot { it.isMissingData }.ifEmpty { shortSteps }
                    val minTemp = effectiveSteps.minOf { it.temperature }
                    val maxTemp = effectiveSteps.maxOf { it.temperature }
                    val precipSum = effectiveSteps.sumOf { it.precipitation.toDouble() }.toFloat()
                    val snowSum = effectiveSteps.sumOf {
                        effectiveSnowfall(it.precipitation, it.snowfall, it.temperature, it.temperature, it.wmoCode).toDouble()
                    }.toFloat()
                    val rainSum = effectiveSteps.sumOf {
                        effectiveLiquidRain(it.precipitation, it.snowfall, it.temperature, it.temperature, it.wmoCode).toDouble()
                    }.toFloat()
                    val precipProb = effectiveSteps.mapNotNull { it.precipitationProbability }.maxOrNull()?.coerceAtLeast(0) ?: 0
                    val maxWind = effectiveSteps.maxOf { it.windSpeed }
                    val maxGust = effectiveSteps.maxOfOrNull { it.windGust } ?: maxWind
                    val windDir = effectiveSteps.maxByOrNull { it.windSpeed }?.windDirection ?: 0f
                    val wmo = computeDailyWmoCode(
                        effectiveSteps.map { DailyWmoSample(it.time, it.wmoCode, it.precipitation, stepHours = 1) },
                        zoneId,
                        sunData
                    )

                    DailyForecastUI(
                        date = currentDate,
                        wmoCode = wmo,
                        minTemperature = minTemp,
                        maxTemperature = maxTemp,
                        precipitationSum = precipSum,
                        precipitationProbability = precipProb,
                        maxWindSpeed = maxWind,
                        maxWindGust = maxGust,
                        dominantWindDirection = windDir,
                        sunrise = sunriseStr,
                        sunset = sunsetStr,
                        rainSum = rainSum,
                        snowfallSum = snowSum
                    )
                }

                else -> null
            }

            if (dailyUI != null) {
                resultList.add(dailyUI)
            }

            currentDate = currentDate.plusDays(1)
        }
        return resultList
    }

    private fun mergeExtendedForecasts(
        medium: ExtendedForecastUI?,
        long: ExtendedForecastUI?
    ): ExtendedForecastUI? {
        return when {
            medium == null && long == null -> null
            medium == null -> long
            long == null -> medium
            else -> ExtendedForecastUI(
                latitude = medium.latitude,
                longitude = medium.longitude,
                runHour = medium.runHour,
                mediumTermSteps = medium.mediumTermSteps,
                longTermDays = long.longTermDays,
                mediumTermDailyPrecipitation = medium.mediumTermDailyPrecipitation
            )
        }
    }

    fun getDaily(
        startDate: LocalDate,
        endDate: LocalDate,
        latitude: Double,
        longitude: Double,
        forceRefresh: Boolean = false,
        keepObserving: Boolean = false,
        onInitialLoadComplete: (() -> Unit)? = null
    ): Flow<WeatherDataState> = flow {
        val lat = roundTo3Decimals(latitude)
        val lon = roundTo3Decimals(longitude)
        val zoneId = resolveLocationZoneId(lat, lon)
        var shortKey = weatherService.resolveShortCacheKeySync(lon, lat)
        var mediumKey = weatherService.resolveMediumCacheKeySync(lon, lat)
        var longKey = weatherService.resolveLongCacheKeySync(lon, lat)

        var currentShort: ShortTermForecastUI? = null
        var currentMedium: ExtendedForecastUI? = null
        var currentLong: ExtendedForecastUI? = null
        var lastEmittedList: List<DailyForecastUI>? = null

        // 1. Émission immédiate du cache utilisable si disponible (Stale-While-Revalidate)
        var hasEmittedData = false
        if (!forceRefresh) {
            val cachedShort = weatherCache.getCachedShortByKeyIfUsable(shortKey)
            val cachedMedium = weatherCache.getCachedMediumByKeyIfUsable(mediumKey)
            val cachedLong = weatherCache.getCachedLongByKeyIfUsable(longKey)
            currentShort = cachedShort
            currentMedium = cachedMedium
            currentLong = cachedLong
            val mergedCached = mergeExtendedForecasts(cachedMedium, cachedLong)
            if (cachedShort != null || mergedCached != null) {
                val cachedList = buildDailyForecastList(cachedShort, mergedCached, startDate, endDate, lat, lon, zoneId)
                if (cachedList.isNotEmpty()) {
                    emit(WeatherDataState.SuccessDaily(cachedList))
                    lastEmittedList = cachedList
                    hasEmittedData = true
                }
            }
        }

        if (!hasEmittedData) {
            emit(WeatherDataState.Loading)
        }

        val today = LocalDate.now(zoneId)
        val daysSpan = ChronoUnit.DAYS.between(today, endDate)
        val requiresMedium = daysSpan > 0
        val requiresLong = daysSpan >= 7

        val time = LocalDateTime.now()
        val (shortForecast, mediumForecast, longForecast) = coroutineScope {
            val shortDeferred = async { fetchShortTermForecast(lat, lon, forceRefresh) }
            val mediumDeferred = if (requiresMedium) async { fetchMediumTermForecast(lat, lon, forceRefresh) } else null
            val longDeferred = if (requiresLong) async { fetchLongTermForecast(lat, lon, forceRefresh) } else null

            val shortRes = shortDeferred.await()
            val mediumRes = if (mediumDeferred != null) {
                mediumDeferred.await()
            } else {
                val hasShortForStart = shortRes?.steps?.any { step ->
                    step.time.atZone(ZoneId.of("UTC")).withZoneSameInstant(zoneId).toLocalDate() == startDate
                } == true
                if (hasShortForStart) null else fetchMediumTermForecast(lat, lon, forceRefresh)
            }
            val longRes = longDeferred?.await()
            Triple(shortRes, mediumRes, longRes)
        }
        val duration = Duration.between(time, LocalDateTime.now())

        Log.d("WeatherParser", "Got short/medium/long forecast in ${duration.toMillis()} ms")

        shortKey = weatherService.resolveShortCacheKeySync(lon, lat) ?: shortKey
        mediumKey = weatherService.resolveMediumCacheKeySync(lon, lat) ?: mediumKey
        longKey = weatherService.resolveLongCacheKeySync(lon, lat)

        currentShort = shortForecast ?: currentShort
        currentMedium = mediumForecast ?: currentMedium
        currentLong = longForecast ?: currentLong

        val resultList = buildDailyForecastList(
            currentShort,
            mergeExtendedForecasts(currentMedium, currentLong),
            startDate,
            endDate,
            lat,
            lon,
            zoneId
        )

        if (resultList.isNotEmpty()) {
            if (resultList != lastEmittedList) {
                emit(WeatherDataState.SuccessDaily(resultList))
                lastEmittedList = resultList
            }
            hasEmittedData = true
        } else if (!hasEmittedData) {
            emit(WeatherDataState.Error("No forecast data available"))
        }

        onInitialLoadComplete?.invoke()

        if (!keepObserving) return@flow

        // 2. Reprise différée ciblée sur la/les source(s) manquante(s) + observation réactive du cache
        val cacheUpdates = merge(
            weatherCache.shortKeyUpdates.filter { shortKey == null || it == shortKey },
            weatherCache.mediumKeyUpdates.filter { mediumKey == null || it == mediumKey },
            weatherCache.longKeyUpdates.filter { it == longKey }
        )
        val retryDelaysMs = longArrayOf(3_000L, 7_000L, 15_000L)
        var retryIndex = 0
        while (currentCoroutineContext().isActive && retryIndex < retryDelaysMs.size) {
            val missingShort = currentShort == null
            val missingMedium = if (requiresMedium) {
                currentMedium == null
            } else {
                val hasShortForStart = currentShort?.steps?.any { step ->
                    step.time.atZone(ZoneId.of("UTC")).withZoneSameInstant(zoneId).toLocalDate() == startDate
                } == true
                !hasShortForStart && currentMedium == null
            }
            val missingLong = requiresLong && currentLong == null
            if (!missingShort && !missingMedium && !missingLong) break

            val notified = withTimeoutOrNull(retryDelaysMs[retryIndex]) {
                cacheUpdates.first()
            }
            if (notified != null) {
                shortKey = weatherService.resolveShortCacheKeySync(lon, lat) ?: shortKey
                mediumKey = weatherService.resolveMediumCacheKeySync(lon, lat) ?: mediumKey
                longKey = weatherService.resolveLongCacheKeySync(lon, lat)
                currentShort = weatherCache.getCachedShortByKeyIfUsable(shortKey) ?: currentShort
                currentMedium = weatherCache.getCachedMediumByKeyIfUsable(mediumKey) ?: currentMedium
                currentLong = weatherCache.getCachedLongByKeyIfUsable(longKey) ?: currentLong
            } else {
                coroutineScope {
                    val shortDef = if (missingShort) async { fetchShortTermForecast(lat, lon, forceRefresh = false) } else null
                    val medDef = if (missingMedium) async { fetchMediumTermForecast(lat, lon, forceRefresh = false) } else null
                    val longDef = if (missingLong) async { fetchLongTermForecast(lat, lon, forceRefresh = false) } else null
                    shortDef?.await()?.let { currentShort = it }
                    medDef?.await()?.let { currentMedium = it }
                    longDef?.await()?.let { currentLong = it }
                }
                shortKey = weatherService.resolveShortCacheKeySync(lon, lat) ?: shortKey
                mediumKey = weatherService.resolveMediumCacheKeySync(lon, lat) ?: mediumKey
                longKey = weatherService.resolveLongCacheKeySync(lon, lat)
                retryIndex++
            }

            val updatedList = buildDailyForecastList(
                currentShort,
                mergeExtendedForecasts(currentMedium, currentLong),
                startDate,
                endDate,
                lat,
                lon,
                zoneId
            )
            if (updatedList.isNotEmpty() && updatedList != lastEmittedList) {
                emit(WeatherDataState.SuccessDaily(updatedList))
                lastEmittedList = updatedList
                hasEmittedData = true
            }
        }

        if (currentCoroutineContext().isActive) {
            cacheUpdates.collect {
                shortKey = weatherService.resolveShortCacheKeySync(lon, lat) ?: shortKey
                mediumKey = weatherService.resolveMediumCacheKeySync(lon, lat) ?: mediumKey
                longKey = weatherService.resolveLongCacheKeySync(lon, lat)
                currentShort = weatherCache.getCachedShortByKeyIfUsable(shortKey) ?: currentShort
                currentMedium = weatherCache.getCachedMediumByKeyIfUsable(mediumKey) ?: currentMedium
                currentLong = weatherCache.getCachedLongByKeyIfUsable(longKey) ?: currentLong
                val updatedList = buildDailyForecastList(
                    currentShort,
                    mergeExtendedForecasts(currentMedium, currentLong),
                    startDate,
                    endDate,
                    lat,
                    lon,
                    zoneId
                )
                if (updatedList.isNotEmpty() && updatedList != lastEmittedList) {
                    emit(WeatherDataState.SuccessDaily(updatedList))
                    lastEmittedList = updatedList
                }
            }
        }
    }

    private class InFlightRequest<T>(
        val forceRefresh: Boolean,
        val deferred: Deferred<T>
    )

    private val shortTermMutex = Mutex()
    private val mediumTermMutex = Mutex()
    private val longTermMutex = Mutex()
    private val inFlightShortLock = Any()
    private val inFlightShort = mutableMapOf<String, InFlightRequest<ShortTermForecastUI?>>()
    private val inFlightMediumLock = Any()
    private val inFlightMedium = mutableMapOf<String, InFlightRequest<ExtendedForecastUI?>>()
    private val inFlightLongLock = Any()
    private val inFlightLong = mutableMapOf<String, InFlightRequest<ExtendedForecastUI?>>()

    private suspend fun fetchShortTermForecast(
        latitude: Double,
        longitude: Double,
        forceRefresh: Boolean = false
    ): ShortTermForecastUI? {
        val lat = roundTo3Decimals(latitude)
        val lon = roundTo3Decimals(longitude)
        val hintKey = weatherService.resolveShortCacheKeySync(lon, lat)
        val flightKey = hintKey ?: "short:$lat,$lon"

        // Strict lock ordering: never acquire shortTermMutex while holding inFlightShortLock.
        val request = synchronized(inFlightShortLock) {
            val existing = inFlightShort[flightKey]
            if (existing != null && (!forceRefresh || existing.forceRefresh) && !existing.deferred.isCompleted) {
                existing
            } else {
                lateinit var created: InFlightRequest<ShortTermForecastUI?>
                val deferred = scope.async(Dispatchers.IO, start = CoroutineStart.LAZY) {
                    try {
                        val result = shortTermMutex.withLock {
                            val lookup = weatherCache.getShortByKey(
                                hintKey = hintKey,
                                forceRefresh = forceRefresh,
                                fetchMetadata = { weatherService.downloadShortTermMeta(lon, lat) },
                                keyFromMetadata = { WeatherService.buildGridCacheKey(lon, lat, it) }
                            )

                            if (lookup.data != null) {
                                return@withLock lookup.data
                            }

                            val fetched = weatherService.fetchShortTermForecastPayload(lon, lat, appContext, lookup.metadata)
                                ?: return@withLock weatherCache.getCachedShortByKeyIfUsable(lookup.resolvedKey ?: hintKey)
                            val forecast = BinaryDecoder.parseFullShortTerm(fetched.payload, fetched.runUtc)
                            val actualKey = WeatherService.buildGridCacheKey(lon, lat, fetched.metadata)

                            weatherCache.setShortByKey(actualKey, forecast.runHour, forecast)
                            forecast
                        }
                        if (result != null && isCurrentlySelectedCoords(lat, lon)) {
                            val zoneId = resolveLocationZoneId(lat, lon)
                            updateCurrentWmoFromSteps(result.steps, lat, lon, zoneId)
                            scope.launch {
                                runCatching { updateCurrentWmoAndNight(lat, lon) }
                                    .onFailure { Log.w("WeatherParser", "updateCurrentWmoAndNight failed", it) }
                            }
                        }
                        result
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e("WeatherParser", "Error fetching short term forecast", e)
                        weatherCache.getCachedShortByKeyIfUsable(hintKey)
                    } finally {
                        synchronized(inFlightShortLock) {
                            if (inFlightShort[flightKey] === created) {
                                inFlightShort.remove(flightKey)
                            }
                        }
                    }
                }
                created = InFlightRequest(forceRefresh, deferred)
                inFlightShort[flightKey] = created
                created
            }
        }
        request.deferred.start()
        return request.deferred.await()
    }

    private suspend fun fetchMediumTermForecast(
        latitude: Double,
        longitude: Double,
        forceRefresh: Boolean = false
    ): ExtendedForecastUI? {
        val lat = roundTo3Decimals(latitude)
        val lon = roundTo3Decimals(longitude)
        val hintKey = weatherService.resolveMediumCacheKeySync(lon, lat)
        val flightKey = hintKey ?: "medium:$lat,$lon"

        // Strict lock ordering: never acquire mediumTermMutex while holding inFlightMediumLock.
        val request = synchronized(inFlightMediumLock) {
            val existing = inFlightMedium[flightKey]
            if (existing != null && (!forceRefresh || existing.forceRefresh) && !existing.deferred.isCompleted) {
                existing
            } else {
                lateinit var created: InFlightRequest<ExtendedForecastUI?>
                val deferred = scope.async(Dispatchers.IO, start = CoroutineStart.LAZY) {
                    try {
                        mediumTermMutex.withLock {
                            val lookup = weatherCache.getMediumByKey(
                                hintKey = hintKey,
                                forceRefresh = forceRefresh,
                                fetchMetadata = { weatherService.getMediumTermMetadata() },
                                keyFromMetadata = { WeatherService.buildGridCacheKey(lon, lat, it) }
                            )

                            if (lookup.data != null) {
                                return@withLock lookup.data
                            }

                            val fetched = weatherService.fetchMediumTermForecastPayload(lon, lat, appContext, lookup.metadata)
                                ?: return@withLock weatherCache.getCachedMediumByKeyIfUsable(lookup.resolvedKey ?: hintKey)
                            val version = fetched.metadata.formatVersion ?: fetched.metadata.version
                            val forecast = BinaryDecoder.parseFullExtendedTerm(fetched.payload, fetched.runUtc, version)
                            val actualKey = WeatherService.buildGridCacheKey(lon, lat, fetched.metadata)

                            weatherCache.setMediumByKey(actualKey, forecast.runHour, forecast)
                            forecast
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e("WeatherParser", "Error fetching medium term forecast", e)
                        weatherCache.getCachedMediumByKeyIfUsable(hintKey)
                    } finally {
                        synchronized(inFlightMediumLock) {
                            if (inFlightMedium[flightKey] === created) {
                                inFlightMedium.remove(flightKey)
                            }
                        }
                    }
                }
                created = InFlightRequest(forceRefresh, deferred)
                inFlightMedium[flightKey] = created
                created
            }
        }
        request.deferred.start()
        return request.deferred.await()
    }

    private suspend fun fetchLongTermForecast(
        latitude: Double,
        longitude: Double,
        forceRefresh: Boolean = false
    ): ExtendedForecastUI? {
        val lat = roundTo3Decimals(latitude)
        val lon = roundTo3Decimals(longitude)
        val hintKey = weatherService.resolveLongCacheKeySync(lon, lat)

        // Strict lock ordering: never acquire longTermMutex while holding inFlightLongLock.
        val request = synchronized(inFlightLongLock) {
            val existing = inFlightLong[hintKey]
            if (existing != null && (!forceRefresh || existing.forceRefresh) && !existing.deferred.isCompleted) {
                existing
            } else {
                lateinit var created: InFlightRequest<ExtendedForecastUI?>
                val deferred = scope.async(Dispatchers.IO, start = CoroutineStart.LAZY) {
                    try {
                        longTermMutex.withLock {
                            val lookup = weatherCache.getLongByKey(
                                hintKey = hintKey,
                                forceRefresh = forceRefresh,
                                fetchMetadata = { weatherService.getLongTermMetadata() },
                                keyFromMetadata = { WeatherService.buildGridCacheKey(lon, lat, it) }
                            )

                            if (lookup.data != null) {
                                return@withLock lookup.data
                            }

                            val fetched = weatherService.fetchLongTermForecastPayload(lon, lat, appContext, lookup.metadata)
                                ?: return@withLock weatherCache.getCachedLongByKeyIfUsable(lookup.resolvedKey ?: hintKey)
                            val version = fetched.metadata.formatVersion ?: fetched.metadata.version
                            val forecast = BinaryDecoder.parseFullExtendedTerm(fetched.payload, fetched.runUtc, version)
                            val actualKey = WeatherService.buildGridCacheKey(lon, lat, fetched.metadata)

                            weatherCache.setLongByKey(actualKey, forecast.runHour, forecast)
                            forecast
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e("WeatherParser", "Error fetching long term forecast", e)
                        weatherCache.getCachedLongByKeyIfUsable(hintKey)
                    } finally {
                        synchronized(inFlightLongLock) {
                            if (inFlightLong[hintKey] === created) {
                                inFlightLong.remove(hintKey)
                            }
                        }
                    }
                }
                created = InFlightRequest(forceRefresh, deferred)
                inFlightLong[hintKey] = created
                created
            }
        }
        request.deferred.start()
        return request.deferred.await()
    }

    suspend fun getTechnicalInfo(latitude: Double, longitude: Double, forceRefresh: Boolean = false): ForecastTechnicalInfo? {
        val lat = roundTo3Decimals(latitude)
        val lon = roundTo3Decimals(longitude)

        val (shortTerm, mediumTerm, longTerm) = coroutineScope {
            val shortDeferred = async { fetchShortTermForecast(lat, lon, forceRefresh) }
            val mediumDeferred = async { fetchMediumTermForecast(lat, lon, forceRefresh) }
            val longDeferred = async { fetchLongTermForecast(lat, lon, forceRefresh) }
            Triple(shortDeferred.await(), mediumDeferred.await(), longDeferred.await())
        }
        if (shortTerm == null) return null

        val requestedLat = if (BuildConfig.DEBUG) latitude else lat
        val requestedLon = if (BuildConfig.DEBUG) longitude else lon
        val gridLat = shortTerm.latitude.toDouble()
        val gridLon = shortTerm.longitude.toDouble()

        val results = FloatArray(1)
        Location.distanceBetween(requestedLat, requestedLon, gridLat, gridLon, results)
        val distanceKm = results[0] / 1000.0

        val activeShortSource = when (shortTerm.modelName.uppercase()) {
            "AROME" -> WeatherService.ShortTermSource.AROME
            "ARPEGE" -> WeatherService.ShortTermSource.ARPEGE
            "IFS", "IFS_0P1" -> WeatherService.ShortTermSource.IFS
            else -> weatherService.resolveShortTermSource(lon, lat)
        }
        val shortTermModel = when (activeShortSource) {
            WeatherService.ShortTermSource.AROME -> "AROME"
            WeatherService.ShortTermSource.ARPEGE -> "ARPEGE"
            WeatherService.ShortTermSource.IFS -> "IFS"
        }
        val medIfsLabel = "IFS"
        val extendedModel = if (activeShortSource == WeatherService.ShortTermSource.IFS) "AIFS" else "$medIfsLabel + AIFS"
        val shortRunLocal = utcToLocalDisplay(shortTerm.runHour)
        val mediumRunLocal = mediumTerm?.runHour?.let { utcToLocalDisplay(it) }
        val longRunLocal = longTerm?.runHour?.let { utcToLocalDisplay(it) }
        val extendedRunHour = mediumRunLocal ?: longRunLocal

        if (!BuildConfig.DEBUG) {
            return ForecastTechnicalInfo(
                requestedLat = requestedLat,
                requestedLon = requestedLon,
                gridLat = gridLat,
                gridLon = gridLon,
                distanceKm = distanceKm,
                shortTermModel = shortTermModel,
                extendedModel = extendedModel,
                shortTermRunHour = shortRunLocal,
                extendedRunHour = extendedRunHour
            )
        }

        fun distanceBetweenKm(fromLat: Double, fromLon: Double, toLat: Double?, toLon: Double?): Double? {
            if (toLat == null || toLon == null) return null
            val out = FloatArray(1)
            Location.distanceBetween(fromLat, fromLon, toLat, toLon, out)
            return out[0] / 1000.0
        }

        val shortLookup = weatherService.resolveShortTermLookup(lon, lat, sourceOverride = activeShortSource)
        val mediumLookup = weatherService.resolveMediumTermLookup(lon, lat)
        val longLookup = weatherService.resolveLongTermLookup(lon, lat)

        val medGridLat = mediumTerm?.latitude?.toDouble()
        val medGridLon = mediumTerm?.longitude?.toDouble()
        val longGridLat = longTerm?.latitude?.toDouble()
        val longGridLon = longTerm?.longitude?.toDouble()

        val shortTierDebug = R2TierDebugInfo(
            label = "CT",
            binFile = shortLookup.binFileName,
            metaFile = shortLookup.metaFileName,
            model = shortTermModel,
            gridLat = gridLat,
            gridLon = gridLon,
            distanceKm = distanceKm,
            pointIndex = shortLookup.pointIndex,
            rowY = shortLookup.rowY,
            colX = shortLookup.colX,
            isVariableMesh = shortLookup.isVariableMesh,
            isHighRes = shortLookup.isHighRes,
            resolutionDeg = shortLookup.resolutionDeg,
            byteRange = shortLookup.byteRange,
            pointByteSize = shortLookup.pointByteSize,
            runHour = shortRunLocal
        )
        val mediumTierDebug = R2TierDebugInfo(
            label = "MT",
            binFile = mediumLookup.binFileName,
            metaFile = mediumLookup.metaFileName,
            model = medIfsLabel,
            gridLat = medGridLat,
            gridLon = medGridLon,
            distanceKm = distanceBetweenKm(requestedLat, requestedLon, medGridLat, medGridLon),
            pointIndex = mediumLookup.pointIndex,
            rowY = mediumLookup.rowY,
            colX = mediumLookup.colX,
            isVariableMesh = mediumLookup.isVariableMesh,
            isHighRes = mediumLookup.isHighRes,
            resolutionDeg = mediumLookup.resolutionDeg,
            byteRange = mediumLookup.byteRange,
            pointByteSize = mediumLookup.pointByteSize,
            runHour = mediumRunLocal
        )
        val longTierDebug = R2TierDebugInfo(
            label = "LT",
            binFile = longLookup.binFileName,
            metaFile = longLookup.metaFileName,
            model = "AIFS",
            gridLat = longGridLat,
            gridLon = longGridLon,
            distanceKm = distanceBetweenKm(requestedLat, requestedLon, longGridLat, longGridLon),
            pointIndex = longLookup.pointIndex,
            rowY = longLookup.rowY,
            colX = longLookup.colX,
            isVariableMesh = longLookup.isVariableMesh,
            isHighRes = longLookup.isHighRes,
            resolutionDeg = longLookup.resolutionDeg,
            byteRange = longLookup.byteRange,
            pointByteSize = longLookup.pointByteSize,
            runHour = longRunLocal
        )

        return ForecastTechnicalInfo(
            requestedLat = requestedLat,
            requestedLon = requestedLon,
            gridLat = gridLat,
            gridLon = gridLon,
            distanceKm = distanceKm,
            shortTermModel = shortTermModel,
            extendedModel = extendedModel,
            shortTermRunHour = shortRunLocal,
            extendedRunHour = extendedRunHour,
            queryLat = lat,
            queryLon = lon,
            shortTermTierDebug = shortTierDebug,
            mediumTermTierDebug = mediumTierDebug,
            longTermTierDebug = longTierDebug
        )
    }
}

sealed class WeatherDataState {
    object Loading : WeatherDataState()
    data class SuccessShortTermHourly(
        val data: List<ShortTermStepUI>,
        val runHour: LocalDateTime? = null
    ): WeatherDataState()
    data class SuccessMediumTermHourly(val data: List<MediumTermStepUI>): WeatherDataState()
    data class SuccessLongTermDaily(val data: List<DailySynopticForecastUI>): WeatherDataState()
    data class SuccessDaily(val data: List<DailyForecastUI>): WeatherDataState()
    data class SuccessCurrent(val data: Map<Pair<Double, Double>, CurrentWeatherReading>) : WeatherDataState()
    data class SuccessAirQuality(val data: Triple<AirQualityInfo?, AirQualityForecastResponse?, PollenResponse?>) : WeatherDataState()
    data class SuccessVigilance(val data: VigilanceInfos) : WeatherDataState()
    data class SuccessRainWithinHour(val data: MeteoFranceRainResponse) : WeatherDataState()
    data class Error(val message: String, val staleData: WeatherDataState? = null) : WeatherDataState()
}

internal data class DailyWmoSample(
    val utcTime: LocalDateTime,
    val wmoCode: Int,
    val precipMm: Float = 0f,
    val stepHours: Int = 1
)

private enum class DailyPrecipFamily { LIQUID, MIXED, SNOW }

private fun classifyPrecipFamily(wmo: Int): DailyPrecipFamily? = when (wmo) {
    in 50..55, in 60..65, in 80..82 -> DailyPrecipFamily.LIQUID
    in 56..57, in 66..69, in 83..84, in 87..90 -> DailyPrecipFamily.MIXED
    in 70..79, in 85..86 -> DailyPrecipFamily.SNOW
    else -> null
}

private fun isStormWmo(wmo: Int): Boolean = wmo in 91..99

private fun isFogWmo(wmo: Int): Boolean = wmo in 40..49

internal fun aggregateDailyWmo(
    samples: List<DailyWmoSample>,
    zoneId: ZoneId,
    sunData: DailySunData? = null
): Int {
    val valid = samples.filter { it.wmoCode >= 0 }
    if (valid.isEmpty()) return 0

    data class AnnotatedSample(
        val sample: DailyWmoSample,
        val isDaylight: Boolean
    )

    val annotated = valid.map { sample ->
        val localDt = sample.utcTime.atZone(ZoneId.of("UTC")).withZoneSameInstant(zoneId).toLocalDateTime()
        val isDaylight = if (sunData != null) {
            when {
                sunData.isPolarDay -> true
                sunData.isPolarNight -> false
                else -> !localDt.isBefore(sunData.sunrise.minusMinutes(30)) &&
                    !localDt.isAfter(sunData.sunset.plusMinutes(15))
            }
        } else {
            localDt.hour in 8..18
        }
        AnnotatedSample(sample, isDaylight)
    }

    val totalSpanHours = annotated.sumOf { it.sample.stepHours }.coerceAtLeast(1)

    // 1. Orages : exiger persistance ou cumul significatif (pas un pic isolé sec)
    val stormSamples = annotated.filter { isStormWmo(it.sample.wmoCode) }
    val stormHours = stormSamples.sumOf { it.sample.stepHours }
    val stormPrecipMm = stormSamples.sumOf { it.sample.precipMm.toDouble() }.toFloat()
    if (stormHours >= 2 || stormPrecipMm >= 1.0f || (totalSpanHours <= 4 && stormHours >= 1)) {
        return stormSamples.maxOf { it.sample.wmoCode }
    }

    // 2. Précipitations hors orage : regrouper par famille physique et voter par poids durée + cumul
    val precipSamples = annotated.mapNotNull { ann ->
        val family = classifyPrecipFamily(ann.sample.wmoCode) ?: return@mapNotNull null
        Triple(ann, family, ann.sample.stepHours.toDouble() + ann.sample.precipMm.coerceAtLeast(0f) * 2.0)
    }
    val precipHours = precipSamples.sumOf { it.first.sample.stepHours }
    val totalPrecipMm = precipSamples.sumOf { it.first.sample.precipMm.toDouble() }.toFloat()
    if (precipHours >= 2 || totalPrecipMm >= 0.5f || (totalSpanHours <= 6 && precipHours >= 1)) {
        val familyWeights = precipSamples.groupBy { it.second }
            .mapValues { (_, items) -> items.sumOf { it.third } }
        val winningFamily = familyWeights.entries
            .maxWithOrNull(compareBy<Map.Entry<DailyPrecipFamily, Double>> { it.value }.thenBy { it.key.ordinal })
            ?.key
        if (winningFamily != null) {
            val codeWeights = precipSamples.filter { it.second == winningFamily }
                .groupBy { it.first.sample.wmoCode }
                .mapValues { (_, items) -> items.sumOf { it.third } }
            val winningCode = codeWeights.entries
                .maxWithOrNull(compareBy<Map.Entry<Int, Double>> { it.value }.thenBy { it.key })
                ?.key
            if (winningCode != null) return winningCode
        }
    }

    // 3. Brouillard persistant (diurne ou généralisé)
    val fogSamples = annotated.filter { isFogWmo(it.sample.wmoCode) }
    val fogHours = fogSamples.sumOf { it.sample.stepHours }
    val fogDaylightHours = fogSamples.filter { it.isDaylight }.sumOf { it.sample.stepHours }
    if (fogDaylightHours >= 3 || fogHours >= 6) {
        val fogWeights = fogSamples.groupBy { it.sample.wmoCode }
            .mapValues { (_, items) -> items.sumOf { it.sample.stepHours * if (it.isDaylight) 2 else 1 } }
        val winningFog = fogWeights.entries
            .maxWithOrNull(compareBy<Map.Entry<Int, Int>> { it.value }.thenBy { it.key })
            ?.key
        if (winningFog != null) return winningFog
    }

    // 4. Journée sèche : nébulosité moyenne pondérée sur les heures de jour (lever-30m .. coucher+15m)
    val daylightSamples = annotated.filter { it.isDaylight }
    val target = if (daylightSamples.isNotEmpty()) daylightSamples else annotated
    var totalHours = 0f
    var rankSum = 0f
    var veiledHours = 0f
    for (ann in target) {
        val h = ann.sample.stepHours.toFloat().coerceAtLeast(1f)
        val wmo = ann.sample.wmoCode
        val rank = when (wmo) {
            0 -> 0f
            1 -> 1f
            4 -> 1.3f
            2 -> 2f
            3 -> 3f
            5, in 10..12 -> 2f
            in 13..19 -> 2.5f
            in 40..49 -> 3f
            else -> 2f
        }
        totalHours += h
        rankSum += rank * h
        if (wmo == 4) veiledHours += h
    }

    val meanRank = if (totalHours > 0f) rankSum / totalHours else 0f
    val veiledRatio = if (totalHours > 0f) veiledHours / totalHours else 0f
    if (veiledRatio >= 0.40f && meanRank <= 2.2f) return 4

    return when {
        meanRank < 0.5f -> 0
        meanRank < 1.5f -> 1
        meanRank < 2.5f -> 2
        else -> 3
    }
}