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
import fr.matthstudio.themeteo.data.GpsCoordinates
import fr.matthstudio.themeteo.data.MediumTermStepUI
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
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
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.time.Duration.Companion.milliseconds

class WeatherParser(
    private val appContext: Application,
    private val scope: CoroutineScope
) {
    private val weatherService = (appContext as TheMeteo).container.weatherService
    private val weatherCache = NewWeatherCache(appContext as TheMeteo)

    private fun roundTo3Decimals(value: Double): Double {
        return kotlin.math.round(value * 1000.0) / 1000.0
    }

    private var lastResolvedCoords: Pair<Double, Double>? = null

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
            val extendedDeferred = async { fetchExtendedTermForecast(lat, lon, forceRefresh = true) }
            shortDeferred.await()
            extendedDeferred.await()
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

    private suspend fun resolveLocationZoneId(lat: Double, lon: Double): ZoneId {
        val selected = AppStateManager.selectedLocation.value
        if (selected is LocationIdentifier.Saved) {
            val saved = selected.location
            val matchesSelected = kotlin.math.abs(roundTo3Decimals(saved.latitude) - lat) < 0.002 &&
                kotlin.math.abs(roundTo3Decimals(saved.longitude) - lon) < 0.002
            if (matchesSelected) {
                saved.timezone?.let { tz ->
                    runCatching { ZoneId.of(tz) }.getOrNull()?.let { return it }
                }
            }
        }

        val resolvedTz = weatherService.getTimezoneFromCoords(lat, lon, appContext)
        if (resolvedTz != null) {
            val parsedZone = runCatching { ZoneId.of(resolvedTz) }.getOrNull()
            if (parsedZone != null) {
                if (selected is LocationIdentifier.Saved) {
                    val saved = selected.location
                    val matchesSelected = kotlin.math.abs(roundTo3Decimals(saved.latitude) - lat) < 0.002 &&
                        kotlin.math.abs(roundTo3Decimals(saved.longitude) - lon) < 0.002
                    if (matchesSelected && saved.timezone != resolvedTz) {
                        (appContext as? TheMeteo)?.container?.userLocationsRepository?.updateLocationTimezone(
                            saved.latitude,
                            saved.longitude,
                            resolvedTz
                        )
                        AppStateManager.updateSelectedLocation(
                            LocationIdentifier.Saved(saved.copy(timezone = resolvedTz))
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

        AppStateManager.updateSunData(sunData)
        AppStateManager.updateIsNight(sunData.currentPosition.elevation <= 0.0)
        AppStateManager.updateMoonData(moonData)

        val pointIndex = weatherService.getPointIndex(lon, lat)
        val cachedPoint = weatherCache.getCachedShortIfUsable(pointIndex)
        if (cachedPoint != null) {
            val zoneId = ZoneId.systemDefault()
            val now = LocalDateTime.now(zoneId).withMinute(0).withSecond(0).withNano(0)

            val currentStep = cachedPoint.steps.find { step ->
                val stepLocal = step.time.atZone(ZoneId.of("UTC")).withZoneSameInstant(zoneId).toLocalDateTime()
                stepLocal == now
            } ?: cachedPoint.steps.minByOrNull { step ->
                val stepLocal = step.time.atZone(ZoneId.of("UTC")).withZoneSameInstant(zoneId).toLocalDateTime()
                Math.abs(Duration.between(stepLocal, now).toMinutes())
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
        return steps.mapNotNull { step ->
            val localTime = step.time.atZone(ZoneId.of("UTC"))
                .withZoneSameInstant(zoneId)
                .toLocalDateTime()

            if (!localTime.isBefore(startHour) && localTime.isBefore(endHour)) {
                step.copy(time = localTime)
            } else {
                null
            }
        }
    }

    private fun updateCurrentWmoFromSteps(steps: List<ShortTermStepUI>, zoneId: ZoneId) {
        val now = LocalDateTime.now(zoneId).withMinute(0).withSecond(0).withNano(0)
        val currentStep = steps.find { step ->
            val stepLocal = step.time.atZone(ZoneId.of("UTC")).withZoneSameInstant(zoneId).toLocalDateTime()
            stepLocal == now
        } ?: steps.minByOrNull { step ->
            val stepLocal = step.time.atZone(ZoneId.of("UTC")).withZoneSameInstant(zoneId).toLocalDateTime()
            Math.abs(Duration.between(stepLocal, now).toMinutes())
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
        forceRefresh: Boolean = false
    ): Flow<WeatherDataState> = flow {
        val lat = roundTo3Decimals(latitude)
        val lon = roundTo3Decimals(longitude)
        val zoneId = ZoneId.systemDefault()
        val midnightLocal = LocalDate.now(zoneId).atStartOfDay()
        val cutoffLocal = midnightLocal.plusHours(48)

        if (!startHour.isBefore(cutoffLocal)) {
            emit(WeatherDataState.Error("Short term forecast not available beyond H+48"))
            return@flow
        }

        val requestedEnd = startHour.plusHours(numHours.toLong())
        val endHour = if (requestedEnd.isAfter(cutoffLocal)) cutoffLocal else requestedEnd
        val pointIndex = weatherService.getPointIndex(lon, lat)

        val today = LocalDate.now(zoneId)
        val isDay2OrLater = startHour.toLocalDate().isAfter(today)

        // 1. Émission immédiate du cache utilisable si présent (Stale-While-Revalidate)
        var hasEmittedData = false
        if (!forceRefresh) {
            val initialCached = weatherCache.getCachedShortIfUsable(pointIndex)
            if (initialCached != null) {
                val isCachedFromYesterday = initialCached.runHour.toLocalDate().isBefore(today)
                if (!isDay2OrLater || !isCachedFromYesterday) {
                    val cachedFiltered = filterShortTermSteps(initialCached.steps, startHour, endHour, zoneId)
                    val minSteps = if (isDay2OrLater) 20 else 1
                    if (cachedFiltered.size >= minSteps) {
                        updateCurrentWmoFromSteps(initialCached.steps, zoneId)
                        emit(WeatherDataState.SuccessShortTermHourly(cachedFiltered, initialCached.runHour))
                        hasEmittedData = true
                    }
                }
            }
        }

        if (!hasEmittedData) {
            emit(WeatherDataState.Loading)
        }

        // 2. Revalidation réseau
        val forecast = fetchShortTermForecast(lat, lon, forceRefresh)
        if (forecast == null) {
            if (!hasEmittedData) {
                emit(WeatherDataState.Error("Unable to get short term forecast"))
            }
            return@flow
        }

        val isForecastFromYesterday = forecast.runHour.toLocalDate().isBefore(today)
        if (isDay2OrLater && isForecastFromYesterday) {
            if (!hasEmittedData) {
                emit(WeatherDataState.Error("Short term forecast is from yesterday, not available for day 2+"))
            }
            return@flow
        }

        val finalValue = filterShortTermSteps(forecast.steps, startHour, endHour, zoneId)
        updateCurrentWmoFromSteps(forecast.steps, zoneId)

        val minSteps = if (isDay2OrLater) 20 else 1
        if (finalValue.size >= minSteps) {
            emit(WeatherDataState.SuccessShortTermHourly(finalValue, forecast.runHour))
        } else if (!hasEmittedData) {
            emit(WeatherDataState.Error("Unable to get short term forecast"))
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
        val zoneId = ZoneId.systemDefault()
        val pointIndex = weatherService.getPointIndex(lon, lat, true)

        var hasEmittedData = false
        if (!forceRefresh) {
            val initialCached = weatherCache.getCachedExtendedIfUsable(pointIndex)
            if (initialCached != null) {
                val cachedFiltered = initialCached.mediumTermSteps.mapNotNull { step ->
                    val localTime = step.time.atZone(ZoneId.of("UTC"))
                        .withZoneSameInstant(zoneId)
                        .toLocalDateTime()

                    if (!localTime.isBefore(startHour) && localTime.isBefore(endHour)) {
                        step.copy(time = localTime)
                    } else {
                        null
                    }
                }
                if (cachedFiltered.isNotEmpty()) {
                    emit(WeatherDataState.SuccessMediumTermHourly(cachedFiltered))
                    hasEmittedData = true
                }
            }
        }

        if (!hasEmittedData) {
            emit(WeatherDataState.Loading)
        }

        val extendedForecast = fetchExtendedTermForecast(lat, lon, forceRefresh)
        if (extendedForecast == null) {
            if (!hasEmittedData) {
                emit(WeatherDataState.Error("Unable to get extended forecast"))
            }
            return@flow
        }

        val mediumTermSteps = extendedForecast.mediumTermSteps
        val finalValue = mediumTermSteps.mapNotNull { step ->
            val localTime = step.time.atZone(ZoneId.of("UTC"))
                .withZoneSameInstant(zoneId)
                .toLocalDateTime()

            if (!localTime.isBefore(startHour) && localTime.isBefore(endHour)) {
                step.copy(time = localTime)
            } else {
                null
            }
        }

        if (finalValue.isNotEmpty()) {
            emit(WeatherDataState.SuccessMediumTermHourly(finalValue))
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
        emit(WeatherDataState.Loading)

        val lat = roundTo3Decimals(latitude)
        val lon = roundTo3Decimals(longitude)
        val zoneId = ZoneId.systemDefault()
        val sunCalculator = FullSunCalculator(lat, lon, zoneId)
        val extendedForecast = fetchExtendedTermForecast(lat, lon, forceRefresh)
        if (extendedForecast == null) {
            emit(WeatherDataState.Error("Unable to get extended forecast"))
            return@flow
        }

        val resultList = mutableListOf<DailySynopticForecastUI>()

        var currentDate = startDate
        while (!currentDate.isAfter(endDate)) {
            val targetDate = currentDate
            val sunData = sunCalculator.getDailySunData(targetDate)
            // Find matching long term day or scenarios by date
            val matchingDay = extendedForecast.longTermDays.find { day ->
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

        if (resultList.isEmpty()) {
            emit(WeatherDataState.Error("No long term forecast available for $startDate"))
        } else {
            emit(WeatherDataState.SuccessLongTermDaily(resultList))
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
        forceRefresh: Boolean = false
    ): Flow<WeatherDataState> = getDaily(date, date.plusDays(nDays), latitude, longitude, forceRefresh)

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
        val today = LocalDate.now()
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

            val isShortFromYesterday = shortForecast?.runHour?.toLocalDate()?.isBefore(today) ?: false

            val hasCompleteDay2ShortSteps = (shortSteps?.size ?: 0) >= 20 && (shortSteps?.any {
                val localH = it.time.atZone(ZoneId.of("UTC")).withZoneSameInstant(zoneId).hour
                localH >= 20
            } ?: false)

            val canUseShortTerm = when (daysDiff) {
                0L -> !shortSteps.isNullOrEmpty()
                1L -> !isShortFromYesterday && hasCompleteDay2ShortSteps
                else -> false
            }

            val dailyUI: DailyForecastUI? = when {
                canUseShortTerm && !shortSteps.isNullOrEmpty() -> {
                    val minTemp = shortSteps.minOf { it.temperature }
                    val maxTemp = shortSteps.maxOf { it.temperature }
                    val precipSum = shortSteps.sumOf { it.precipitation.toDouble() }.toFloat()
                    val precipProb = shortSteps.mapNotNull { it.precipitationProbability }.maxOrNull() ?: 0
                    val maxWind = shortSteps.maxOf { it.windSpeed }
                    val maxGust = shortSteps.maxOfOrNull { it.windGust } ?: maxWind
                    val windDir = shortSteps.firstOrNull()?.windDirection ?: 0f
                    val wmo = computeDailyWmoCode(
                        shortSteps.map { DailyWmoSample(it.time, it.wmoCode, it.precipitation, stepHours = 1) },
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
                        sunset = sunsetStr
                    )
                }

                daysDiff < 7 && !mediumSteps.isNullOrEmpty() -> {
                    val minTemp = mediumSteps.minOf { it.tempP50.toDouble() }.toFloat()
                    val maxTemp = mediumSteps.maxOf { it.tempP50.toDouble() }.toFloat()
                    val precipSum = mediumSteps.sumOf { it.totalPrecipitation.toDouble() }.toFloat()
                    val precipProb = mediumSteps.maxOf { it.precipitationProbability }
                    val maxWind = mediumSteps.maxOf { it.windSpeedP50 }
                    val maxGust = mediumSteps.maxOfOrNull { it.windGustP50 } ?: maxWind
                    val windDir = mediumSteps.firstOrNull()?.windDirection ?: 0f
                    val wmo = computeDailyWmoCode(
                        mediumSteps.map { DailyWmoSample(it.time, it.wmoCode, it.totalPrecipitation, stepHours = 3) },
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
                        sunset = sunsetStr
                    )
                }

                synopticDay != null && synopticDay.scenarios.isNotEmpty() -> {
                    val allScenarios = synopticDay.scenarios.map { scenarioItem ->
                        val steps = scenarioItem.steps
                        val minTemp = if (steps.isNotEmpty()) steps.minOf { it.tempP50.toDouble() }.toFloat() else 0f
                        val maxTemp = if (steps.isNotEmpty()) steps.maxOf { it.tempP50.toDouble() }.toFloat() else 0f
                        val precipProb = if (steps.isNotEmpty()) steps.maxOf { it.precipitationProbability } else 0
                        val maxWind = if (steps.isNotEmpty()) steps.maxOf { it.windSpeedP50 } else 0f
                        val windDir = if (steps.isNotEmpty()) steps.firstOrNull()?.windDirection ?: 0f else 0f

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
                            percentage = scenarioItem.probability.toInt(),
                            wmo = scenarioWmo,
                            minTemperature = minTemp,
                            maxTemperature = maxTemp,
                            precipitationProbability = precipProb,
                            maxWindSpeed = maxWind,
                            dominantWindDirection = windDir,
                            precipitationSum = scenarioItem.precipitationSum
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
                        scenarios = allScenarios
                    )
                }

                !mediumSteps.isNullOrEmpty() -> {
                    val minTemp = mediumSteps.minOf { it.tempP50.toDouble() }.toFloat()
                    val maxTemp = mediumSteps.maxOf { it.tempP50.toDouble() }.toFloat()
                    val precipSum = mediumSteps.sumOf { it.totalPrecipitation.toDouble() }.toFloat()
                    val precipProb = mediumSteps.maxOf { it.precipitationProbability }
                    val maxWind = mediumSteps.maxOf { it.windSpeedP50 }
                    val maxGust = mediumSteps.maxOfOrNull { it.windGustP50 } ?: maxWind
                    val windDir = mediumSteps.firstOrNull()?.windDirection ?: 0f
                    val wmo = computeDailyWmoCode(
                        mediumSteps.map { DailyWmoSample(it.time, it.wmoCode, it.totalPrecipitation, stepHours = 3) },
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
                        sunset = sunsetStr
                    )
                }

                canUseShortTerm && !shortSteps.isNullOrEmpty() -> {
                    val minTemp = shortSteps.minOf { it.temperature }
                    val maxTemp = shortSteps.maxOf { it.temperature }
                    val precipSum = shortSteps.sumOf { it.precipitation.toDouble() }.toFloat()
                    val precipProb = shortSteps.mapNotNull { it.precipitationProbability }.maxOrNull() ?: 0
                    val maxWind = shortSteps.maxOf { it.windSpeed }
                    val maxGust = shortSteps.maxOfOrNull { it.windGust } ?: maxWind
                    val windDir = shortSteps.firstOrNull()?.windDirection ?: 0f
                    val wmo = computeDailyWmoCode(
                        shortSteps.map { DailyWmoSample(it.time, it.wmoCode, it.precipitation, stepHours = 1) },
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
                        sunset = sunsetStr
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

    fun getDaily(
        startDate: LocalDate,
        endDate: LocalDate,
        latitude: Double,
        longitude: Double,
        forceRefresh: Boolean = false
    ): Flow<WeatherDataState> = flow {
        val lat = roundTo3Decimals(latitude)
        val lon = roundTo3Decimals(longitude)
        val zoneId = ZoneId.systemDefault()
        val shortPointIndex = weatherService.getPointIndex(lon, lat)
        val extPointIndex = weatherService.getPointIndex(lon, lat, true)

        // 1. Émission immédiate du cache utilisable si disponible (Stale-While-Revalidate)
        var hasEmittedData = false
        if (!forceRefresh) {
            val cachedShort = weatherCache.getCachedShortIfUsable(shortPointIndex)
            val cachedExt = weatherCache.getCachedExtendedIfUsable(extPointIndex)
            if (cachedShort != null || cachedExt != null) {
                val cachedList = buildDailyForecastList(cachedShort, cachedExt, startDate, endDate, lat, lon, zoneId)
                if (cachedList.isNotEmpty()) {
                    emit(WeatherDataState.SuccessDaily(cachedList))
                    hasEmittedData = true
                }
            }
        }

        if (!hasEmittedData) {
            emit(WeatherDataState.Loading)
        }

        val today = LocalDate.now()
        val requiresExtended = ChronoUnit.DAYS.between(today, endDate) > 0

        val time = LocalDateTime.now()
        val (shortForecast, extendedForecast) = coroutineScope {
            if (requiresExtended) {
                val shortDeferred = async { fetchShortTermForecast(lat, lon, forceRefresh) }
                val extendedDeferred = async { fetchExtendedTermForecast(lat, lon, forceRefresh) }
                Pair(shortDeferred.await(), extendedDeferred.await())
            } else {
                val shortOnly = fetchShortTermForecast(lat, lon, forceRefresh)
                val hasShortForStart = shortOnly?.steps?.any { step ->
                    step.time.atZone(ZoneId.of("UTC")).withZoneSameInstant(zoneId).toLocalDate() == startDate
                } == true
                val extFallback = if (hasShortForStart) null else fetchExtendedTermForecast(lat, lon, forceRefresh)
                Pair(shortOnly, extFallback)
            }
        }
        val duration = Duration.between(time, LocalDateTime.now())

        Log.d("WeatherParser", "Got short and extended forecast in ${duration.toMillis()} ms")

        val resultList = buildDailyForecastList(shortForecast, extendedForecast, startDate, endDate, lat, lon, zoneId)

        if (resultList.isNotEmpty()) {
            emit(WeatherDataState.SuccessDaily(resultList))
        } else if (!hasEmittedData) {
            emit(WeatherDataState.Error("No forecast data available"))
        }
    }

    private val shortTermMutex = Mutex()
    private val extendedTermMutex = Mutex()

    private suspend fun fetchShortTermForecast(
        latitude: Double,
        longitude: Double,
        forceRefresh: Boolean = false
    ): ShortTermForecastUI? = shortTermMutex.withLock {
        val lat = roundTo3Decimals(latitude)
        val lon = roundTo3Decimals(longitude)
        val pointIndex = weatherService.getPointIndex(lon, lat)

        val (cachedPoint, meta) = weatherCache.getShortFromIndex(pointIndex, forceRefresh) {
            weatherService.downloadShortTermMeta(lon, lat)
        }

        if (cachedPoint != null) {
            updateCurrentWmoAndNight(lat, lon)
            return@withLock cachedPoint
        }

        val rawData = weatherService.getShortTermForecast(lon, lat, appContext, meta)
        if (rawData == null) {
            val fallback = weatherCache.getCachedShortIfUsable(pointIndex)
            if (fallback != null) {
                updateCurrentWmoAndNight(lat, lon)
                return@withLock fallback
            }
            return@withLock null
        }
        val forecast = BinaryDecoder.parseFullShortTerm(rawData.first, rawData.second)

        weatherCache.setShortFromIndex(pointIndex, forecast.runHour, forecast)
        updateCurrentWmoAndNight(lat, lon)
        return@withLock forecast
    }

    private suspend fun fetchExtendedTermForecast(
        latitude: Double,
        longitude: Double,
        forceRefresh: Boolean = false
    ): ExtendedForecastUI? = extendedTermMutex.withLock {
        val lat = roundTo3Decimals(latitude)
        val lon = roundTo3Decimals(longitude)
        val pointIndex = weatherService.getPointIndex(lon, lat, true)

        val (cachedPoint, meta) = weatherCache.getExtendedFromIndex(pointIndex, forceRefresh) {
            weatherService.getExtendedMetadata()
        }

        if (cachedPoint != null) {
            return@withLock cachedPoint
        }

        val rawData = weatherService.getExtendedForecast(lon, lat, appContext, meta)
        if (rawData == null) {
            val fallback = weatherCache.getCachedExtendedIfUsable(pointIndex)
            if (fallback != null) {
                return@withLock fallback
            }
            return@withLock null
        }
        val forecast = BinaryDecoder.parseFullExtendedTerm(rawData.first, rawData.second, meta?.version ?: 2)

        weatherCache.setExtendedFromIndex(pointIndex, forecast.runHour, forecast)
        return@withLock forecast
    }

    suspend fun getTechnicalInfo(latitude: Double, longitude: Double, forceRefresh: Boolean = false): ForecastTechnicalInfo? {
        val lat = roundTo3Decimals(latitude)
        val lon = roundTo3Decimals(longitude)

        val (shortTerm, extendedTerm) = coroutineScope {
            val shortDeferred = async { fetchShortTermForecast(lat, lon, forceRefresh) }
            val extendedDeferred = async { fetchExtendedTermForecast(lat, lon, forceRefresh) }
            Pair(shortDeferred.await(), extendedDeferred.await())
        }
        if (shortTerm == null) return null

        val requestedLat = lat
        val requestedLon = lon
        val gridLat = shortTerm.latitude.toDouble()
        val gridLon = shortTerm.longitude.toDouble()

        val results = FloatArray(1)
        Location.distanceBetween(requestedLat, requestedLon, gridLat, gridLon, results)
        val distanceKm = results[0] / 1000.0

        val useArome = weatherService.shouldUseAROME(requestedLon, requestedLat)
        val shortTermModel = if (useArome) "AROME" else "IFS"
        val extendedModel = if (shortTermModel[0] == 'I') "AIFS" else "IFS + AIFS"

        return ForecastTechnicalInfo(
            requestedLat = requestedLat,
            requestedLon = requestedLon,
            gridLat = gridLat,
            gridLon = gridLon,
            distanceKm = distanceKm,
            shortTermModel = shortTermModel,
            extendedModel = extendedModel,
            shortTermRunHour = shortTerm.runHour,
            extendedRunHour = extendedTerm?.runHour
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
    data class SuccessAirQuality(val data: Triple<AirQualityInfo, AirQualityForecastResponse?, PollenResponse?>) : WeatherDataState()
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