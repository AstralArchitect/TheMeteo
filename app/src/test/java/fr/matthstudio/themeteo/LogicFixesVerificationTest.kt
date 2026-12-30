/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo

import fr.matthstudio.themeteo.data.DailyForecastUI
import fr.matthstudio.themeteo.data.MediumTermStepUI
import fr.matthstudio.themeteo.data.TemperatureUnit
import fr.matthstudio.themeteo.data.WindUnit
import fr.matthstudio.themeteo.data.resolvePrecipitationDisplay
import fr.matthstudio.themeteo.forecastMainActivity.toUtcLocalDateTime
import fr.matthstudio.themeteo.utilClasses.AQIIndex
import fr.matthstudio.themeteo.utilClasses.AirQualityColor
import fr.matthstudio.themeteo.utilClasses.AirQualityForecastResponse
import fr.matthstudio.themeteo.utilClasses.AirQualityInfo
import fr.matthstudio.themeteo.utilClasses.ConfidenceDriver
import fr.matthstudio.themeteo.utilClasses.ConfidenceVariableStatus
import fr.matthstudio.themeteo.utilClasses.DailyPollenInfo
import fr.matthstudio.themeteo.utilClasses.DateInfo
import fr.matthstudio.themeteo.utilClasses.FullSunCalculator
import fr.matthstudio.themeteo.utilClasses.IndexInfo
import fr.matthstudio.themeteo.utilClasses.MapUtils
import fr.matthstudio.themeteo.utilClasses.MoonCalculator
import fr.matthstudio.themeteo.utilClasses.PollenColor
import fr.matthstudio.themeteo.utilClasses.toDailyPrecipString
import java.text.DecimalFormatSymbols
import fr.matthstudio.themeteo.utilClasses.PollenResponse
import fr.matthstudio.themeteo.utilClasses.PollenTypeInfo
import fr.matthstudio.themeteo.utilClasses.UnitConverter
import fr.matthstudio.themeteo.utilClasses.computeMediumTermConfidence
import fr.matthstudio.themeteo.utilClasses.isNightLocalHour
import fr.matthstudio.themeteo.utilClasses.mapToEnvironmentalUI
import fr.matthstudio.themeteo.utilClasses.roundToInt
import fr.matthstudio.themeteo.utilClasses.roundToLong
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import java.util.TimeZone

class LogicFixesVerificationTest {

    private fun dummyStep(utcTime: LocalDateTime) = ShortTermStepUI(
        time = utcTime,
        wmoCode = 0,
        temperature = 15f,
        apparentTemperature = 14f,
        pressure = 1013f,
        windSpeed = 3f,
        windDirection = 180f,
        windGust = 5f,
        precipitation = 0f,
        snowfall = 0f,
        precipitationProbability = 0,
        thunderstormProbability = 0,
        humidity = 50,
        cloudCoverLow = 0,
        cloudCoverMid = 0,
        cloudCoverHigh = 0,
        cloudCoverTotal = 0
    )

    @Test
    fun unitConverter_halfStepAndRoundingAndKelvin() {
        val originalLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
        try {
            // Half-step snapping (including negative and no -0)
            assertEquals(0f, UnitConverter.snapToHalf(-0.1f), 0.0001f)
            assertEquals(-0.5f, UnitConverter.snapToHalf(-0.6f), 0.0001f)
            assertEquals(20.5f, UnitConverter.snapToHalf(20.4f), 0.0001f)
            assertEquals(21f, UnitConverter.snapToHalf(20.8f), 0.0001f)

            assertEquals("20.5°C", UnitConverter.formatTemperature(20.4f, TemperatureUnit.CELSIUS, roundToInt = false))
            assertEquals("-0.5°C", UnitConverter.formatTemperature(-0.6f, TemperatureUnit.CELSIUS, roundToInt = false))
            assertEquals("0°C", UnitConverter.formatTemperature(-0.1f, TemperatureUnit.CELSIUS, roundToInt = false))
            assertEquals("20°C", UnitConverter.formatTemperature(20.4f, TemperatureUnit.CELSIUS, roundToInt = true))

            // Kelvin NEVER contains degree symbol
            assertEquals("K", UnitConverter.getSymbolWithDegree(TemperatureUnit.KELVIN))
            assertEquals("K", UnitConverter.getCompactSymbol(TemperatureUnit.KELVIN))
            val kCompact = UnitConverter.formatCompactTemperature(20f, TemperatureUnit.KELVIN, roundToInt = true)
            val kFull = UnitConverter.formatTemperature(20f, TemperatureUnit.KELVIN, roundToInt = true)
            val kHalf = UnitConverter.formatTemperature(20f, TemperatureUnit.KELVIN, roundToInt = false)
            assertFalse("Kelvin compact must not have °: $kCompact", kCompact.contains("°"))
            assertFalse("Kelvin full must not have °: $kFull", kFull.contains("°"))
            assertFalse("Kelvin half must not have °: $kHalf", kHalf.contains("°"))
            assertEquals("293 K", kFull)
            assertEquals("293 K", kCompact)
            assertEquals("293 K", kHalf)

            // convertTemperature(Int) rounding
            assertEquals(34, UnitConverter.convertTemperature(1, TemperatureUnit.FAHRENHEIT))
            assertEquals(273, UnitConverter.convertTemperature(0, TemperatureUnit.KELVIN))

            // Wind rounding
            assertEquals("18 km/h", UnitConverter.formatWind(5.1f, WindUnit.KPH, roundToInt = true))
            assertEquals("18.4 km/h", UnitConverter.formatWind(5.1f, WindUnit.KPH, roundToInt = false))

            // NaN / Infinity guards
            assertEquals(0, Float.NaN.roundToInt())
            assertEquals(0L, Double.NaN.roundToLong())
            assertEquals("--", UnitConverter.formatTemperature(Float.NaN, TemperatureUnit.CELSIUS, roundToInt = false))
            assertEquals("--", UnitConverter.formatWind(Float.POSITIVE_INFINITY, WindUnit.KPH, roundToInt = false))
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    @Test
    fun sunCalculator_postMidnightSunsetAndAzimuthQuadrantAndPolar() {
        // Western longitude in UTC+2 zone pushes sunset past local midnight (2026-06-21)
        val zoneParis = ZoneId.of("Europe/Paris")
        val calcLate = FullSunCalculator(lat = 48.0, lon = -15.0, zoneId = zoneParis)
        val lateData = calcLate.getDailySunData(LocalDate.of(2026, 6, 21))
        assertTrue("Expected sunset after sunrise without 24h wrap: ${lateData.sunrise} -> ${lateData.sunset}", lateData.sunset.isAfter(lateData.sunrise))

        // Azimuth quadrant: morning < 180°, afternoon > 180° even for wide hour angles in summer
        val calcParis = FullSunCalculator(lat = 48.8566, lon = 2.3522, zoneId = zoneParis)
        val morning = calcParis.getCurrentPosition(LocalDateTime.of(2026, 6, 21, 9, 0))
        val afternoon = calcParis.getCurrentPosition(LocalDateTime.of(2026, 6, 21, 16, 0))
        assertTrue("Morning azimuth should be < 180°, was ${morning.azimuth}", morning.azimuth < 180.0)
        assertTrue("Afternoon azimuth should be > 180°, was ${afternoon.azimuth}", afternoon.azimuth > 180.0)

        // Polar day / night clamping
        val arctic = FullSunCalculator(lat = 78.22, lon = 15.65, zoneId = ZoneId.of("UTC"))
        assertTrue(arctic.getDailySunData(LocalDate.of(2026, 6, 21)).isPolarDay)
        assertTrue(arctic.getDailySunData(LocalDate.of(2026, 12, 21)).isPolarNight)
    }

    @Test
    fun moonCalculator_dstTransitionDays() {
        val paris = ZoneId.of("Europe/Paris")
        val calc = MoonCalculator(lat = 48.8566, lon = 2.3522, zoneId = paris)
        val springEvents = calc.getDailyEvents(LocalDate.of(2026, 3, 29))
        val autumnEvents = calc.getDailyEvents(LocalDate.of(2026, 10, 25))
        assertNotNull(springEvents)
        assertNotNull(autumnEvents)
    }

    @Test
    fun weatherParser_fullLocalDayRuleWithDst() {
        val paris = ZoneId.of("Europe/Paris")

        // Normal day: 24h
        val normalDay = LocalDate.of(2026, 6, 15)
        assertEquals(24, WeatherParser.expectedHoursInLocalDay(normalDay, paris))
        val normalStartUtc = normalDay.atStartOfDay(paris).toInstant()
        val normalSteps24 = (0 until 24).map { dummyStep(LocalDateTime.ofInstant(normalStartUtc.plusSeconds(it * 3600L), ZoneOffset.UTC)) }
        val normalSteps23 = normalSteps24.dropLast(1)
        assertTrue(WeatherParser.hasCompleteShortTermDay(normalSteps24, normalDay, paris))
        assertFalse(WeatherParser.hasCompleteShortTermDay(normalSteps23, normalDay, paris))

        // Spring-forward DST: 2026-03-29 has 23 hours in Europe/Paris
        val springDay = LocalDate.of(2026, 3, 29)
        assertEquals(23, WeatherParser.expectedHoursInLocalDay(springDay, paris))
        val springStartUtc = springDay.atStartOfDay(paris).toInstant()
        val springSteps23 = (0 until 23).map { dummyStep(LocalDateTime.ofInstant(springStartUtc.plusSeconds(it * 3600L), ZoneOffset.UTC)) }
        val springSteps22 = springSteps23.dropLast(1)
        assertTrue(WeatherParser.hasCompleteShortTermDay(springSteps23, springDay, paris))
        assertFalse(WeatherParser.hasCompleteShortTermDay(springSteps22, springDay, paris))

        // Fall-back DST: 2026-10-25 has 25 hours in Europe/Paris
        val autumnDay = LocalDate.of(2026, 10, 25)
        assertEquals(25, WeatherParser.expectedHoursInLocalDay(autumnDay, paris))
        val autumnStartUtc = autumnDay.atStartOfDay(paris).toInstant()
        val autumnSteps25 = (0 until 25).map { dummyStep(LocalDateTime.ofInstant(autumnStartUtc.plusSeconds(it * 3600L), ZoneOffset.UTC)) }
        val autumnSteps24 = autumnSteps25.dropLast(1)
        assertTrue(WeatherParser.hasCompleteShortTermDay(autumnSteps25, autumnDay, paris))
        assertFalse(WeatherParser.hasCompleteShortTermDay(autumnSteps24, autumnDay, paris))
    }

    @Test
    fun toUtcLocalDateTime_isIndependentOfJvmTimezone() {
        val originalTz = TimeZone.getDefault()
        try {
            val iso = "2026-06-15T14:30:00+02:00"
            TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
            val inNy = iso.toUtcLocalDateTime()
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"))
            val inTokyo = iso.toUtcLocalDateTime()
            assertEquals(LocalDateTime.of(2026, 6, 15, 12, 30), inNy)
            assertEquals(inNy, inTokyo)
        } finally {
            TimeZone.setDefault(originalTz)
        }
    }

    @Test
    fun mapUtils_wrapsLongitudeAndClampsLatitude() {
        val zoom = 2 // 4x4 grid
        val (xWrapLow, _) = MapUtils.getTileXY(0.0, -181.0, zoom)
        val (xWrapHigh, _) = MapUtils.getTileXY(0.0, 181.0, zoom)
        assertEquals(3, xWrapLow)
        assertEquals(0, xWrapHigh)

        val (_, yNorth) = MapUtils.getTileXY(89.0, 0.0, zoom)
        val (_, ySouth) = MapUtils.getTileXY(-89.0, 0.0, zoom)
        assertEquals(0, yNorth)
        assertEquals(3, ySouth)
    }

    @Test
    fun mapToEnvironmentalUI_omitsPollenWhenUnavailableOnFourthDay() {
        val zone = ZoneId.of("Europe/Paris")
        val today = LocalDate.now(zone)

        fun aqiAt(date: LocalDate, hour: Int, aqiValue: Int) = AirQualityInfo(
            dateTime = date.atTime(hour, 0).atZone(zone).toInstant().toString(),
            indexes = listOf(
                AQIIndex(
                    code = "fra_atmo",
                    aqi = aqiValue,
                    category = "Moyen",
                    color = AirQualityColor(red = 0.2f, green = 0.7f, blue = 0.3f)
                )
            )
        )

        fun pollenDay(date: LocalDate) = DailyPollenInfo(
            date = DateInfo(year = date.year, month = date.monthValue, day = date.dayOfMonth),
            pollenTypeInfo = listOf(
                PollenTypeInfo(
                    code = "TREE",
                    displayName = "Arbres",
                    inSeason = true,
                    indexInfo = IndexInfo(
                        code = "upi",
                        value = 2,
                        category = "Faible",
                        color = PollenColor(red = 0.8f, green = 0.6f, blue = 0.1f)
                    )
                )
            )
        )

        val currentAqi = aqiAt(today, 12, 2)
        val aqiForecast = AirQualityForecastResponse(
            hourlyForecasts = (0L..3L).map { offset -> aqiAt(today.plusDays(offset), 12, 2 + offset.toInt()) }
        )
        val pollen3Days = PollenResponse(
            dailyInfo = (0L..2L).map { offset -> pollenDay(today.plusDays(offset)) }
        )

        val result = mapToEnvironmentalUI(
            aqi = currentAqi,
            aqiForecast = aqiForecast,
            pollen = pollen3Days,
            useEurAqi = true,
            zoneId = zone
        )

        assertEquals(4, result.days.size)
        assertNotNull(result.days[0].pollen)
        assertNotNull(result.days[1].pollen)
        assertNotNull(result.days[2].pollen)
        assertNull(result.days[3].pollen)
        assertEquals(result.days[3].airQuality.color, result.days[3].globalColor)

        val withoutPollen = mapToEnvironmentalUI(
            aqi = currentAqi,
            aqiForecast = aqiForecast,
            pollen = null,
            useEurAqi = true,
            zoneId = zone
        )
        assertEquals(4, withoutPollen.days.size)
        assertTrue(withoutPollen.days.all { it.pollen == null })

        val emptyPollenDay = mapToEnvironmentalUI(
            aqi = null,
            aqiForecast = aqiForecast,
            pollen = PollenResponse(
                dailyInfo = listOf(
                    DailyPollenInfo(
                        date = DateInfo(year = today.year, month = today.monthValue, day = today.dayOfMonth),
                        pollenTypeInfo = emptyList(),
                        plantInfo = emptyList()
                    )
                )
            ),
            useEurAqi = true,
            zoneId = zone
        )
        assertNull(emptyPollenDay.days.first().pollen)
    }

    @Test
    fun dailyPrecipitationDisplay_handlesRainSnowAndMixed() {
        fun daily(precip: Float, rain: Float, snow: Float) = DailyForecastUI(
            date = LocalDate.of(2026, 12, 29),
            wmoCode = 73,
            minTemperature = -2f,
            maxTemperature = 2f,
            precipitationSum = precip,
            precipitationProbability = 80,
            maxWindSpeed = 4f,
            dominantWindDirection = 180f,
            sunrise = "08:30",
            sunset = "17:00",
            rainSum = rain,
            snowfallSum = snow
        )

        // Rain only
        val rainOnly = daily(precip = 4.2f, rain = 4.2f, snow = 0f).resolvePrecipitationDisplay()
        assertEquals(4.2f, rainOnly.rainMm!!, 0.001f)
        assertNull(rainOnly.snowCm)

        // Snow only
        val snowOnly = daily(precip = 5.5f, rain = 0f, snow = 5.5f).resolvePrecipitationDisplay()
        assertNull(snowOnly.rainMm)
        assertEquals(5.5f, snowOnly.snowCm!!, 0.001f)

        // Both rain and snow
        val mixed = daily(precip = 6.0f, rain = 3.5f, snow = 2.5f).resolvePrecipitationDisplay()
        assertEquals(3.5f, mixed.rainMm!!, 0.001f)
        assertEquals(2.5f, mixed.snowCm!!, 0.001f)

        // Legacy cached entry (rainSum=0, snowfallSum=0, precipitationSum > 0)
        val legacy = daily(precip = 2.1f, rain = 0f, snow = 0f).resolvePrecipitationDisplay()
        assertEquals(2.1f, legacy.rainMm!!, 0.001f)
        assertNull(legacy.snowCm)

        // Dry / negligible day
        val dry = daily(precip = 0.05f, rain = 0.05f, snow = 0f).resolvePrecipitationDisplay()
        assertNull(dry.rainMm)
        assertNull(dry.snowCm)

        // Tiny mixed sum totalling >= 0.1
        val tinyMixRain = daily(precip = 0.12f, rain = 0.07f, snow = 0.05f).resolvePrecipitationDisplay()
        assertEquals(0.12f, tinyMixRain.rainMm!!, 0.001f)
        assertNull(tinyMixRain.snowCm)

        val tinyMixSnow = daily(precip = 0.12f, rain = 0.05f, snow = 0.07f).resolvePrecipitationDisplay()
        assertNull(tinyMixSnow.rainMm)
        assertEquals(0.12f, tinyMixSnow.snowCm!!, 0.001f)
    }

    @Test
    fun dailyPrecipString_roundsAboveTwoMillimeters() {
        val sep = DecimalFormatSymbols.getInstance(Locale.getDefault()).decimalSeparator
        assertEquals("0", 0f.toDailyPrecipString())
        assertEquals("0${sep}1", 0.1f.toDailyPrecipString())
        assertEquals("1${sep}4", 1.4f.toDailyPrecipString())
        assertEquals("2", 2.0f.toDailyPrecipString())
        assertEquals("2", 2.04f.toDailyPrecipString())
        assertEquals("2", 2.4f.toDailyPrecipString())
        assertEquals("3", 2.5f.toDailyPrecipString())
        assertEquals("13", 12.7f.toDailyPrecipString())
        assertEquals("--", Float.NaN.toDailyPrecipString())
        assertEquals("--", Float.POSITIVE_INFINITY.toDailyPrecipString())
    }

    private fun mediumStep(
        hour: Int,
        tempP10: Float = 10f,
        tempP50: Float = 10.5f,
        tempP90: Float = 11f,
        apparentTempP10: Float = 10f,
        apparentTempP90: Float = 11f,
        pressureP10: Float = 1013f,
        pressureP90: Float = 1015f,
        windP10Kph: Float = 7.2f,
        windP50Kph: Float = 9.0f,
        windP90Kph: Float = 10.8f,
        gustP10Kph: Float = 10.8f,
        gustP50Kph: Float = 12.6f,
        gustP90Kph: Float = 14.4f,
        totalPrecipitation: Float = 0f,
        precipProb: Int = 10,
        humidityP10: Int = 55,
        humidityP90: Int = 65,
        cloudP10: Int = 10,
        cloudTotal: Int = 20,
        cloudP90: Int = 30
    ) = MediumTermStepUI(
        time = LocalDateTime.of(2026, 12, 29, hour, 0),
        wmoCode = 2,
        tempP10 = tempP10,
        tempP50 = tempP50,
        tempP90 = tempP90,
        apparentTempP10 = apparentTempP10,
        apparentTempP50 = (apparentTempP10 + apparentTempP90) / 2f,
        apparentTempP90 = apparentTempP90,
        pressureP10 = pressureP10,
        pressureP50 = (pressureP10 + pressureP90) / 2f,
        pressureP90 = pressureP90,
        windSpeedP10 = windP10Kph / 3.6f,
        windSpeedP50 = windP50Kph / 3.6f,
        windSpeedP90 = windP90Kph / 3.6f,
        windDirection = 180f,
        windGustP10 = gustP10Kph / 3.6f,
        windGustP50 = gustP50Kph / 3.6f,
        windGustP90 = gustP90Kph / 3.6f,
        totalPrecipitation = totalPrecipitation,
        snowPrecipitation = 0f,
        precipitationProbability = precipProb,
        instabilityProbability = 0,
        humidityP10 = humidityP10,
        humidityP50 = (humidityP10 + humidityP90) / 2,
        humidityP90 = humidityP90,
        cloudCoverTotal = cloudTotal,
        cloudCoverP10 = cloudP10,
        cloudCoverP90 = cloudP90
    )

    @Test
    fun mediumTermConfidence_calmDayAndCloudLock() {
        val hours = listOf(1, 4, 7, 10, 13, 16, 19, 22)

        // Calm day with cloud spread <= 35 pts -> 5/5
        val calm = computeMediumTermConfidence(hours.map { mediumStep(hour = it, cloudP10 = 10, cloudTotal = 25, cloudP90 = 45) })
        assertNotNull(calm)
        assertEquals(5, calm!!.score)
        assertTrue(calm.mainDrivers.isEmpty())
        assertFalse(calm.cloudBlocksMaxConfidence)
        assertEquals(ConfidenceVariableStatus.RELIABLE, calm.cloudStatus)

        // Calm day with cloud spread > 35 pts -> capped at 4/5 with CLOUD_COVER driver
        val cloudy = computeMediumTermConfidence(hours.map { mediumStep(hour = it, cloudP10 = 5, cloudTotal = 50, cloudP90 = 95) })
        assertNotNull(cloudy)
        assertEquals(4, cloudy!!.score)
        assertTrue(cloudy.cloudBlocksMaxConfidence)
        assertEquals(ConfidenceVariableStatus.UNCERTAIN, cloudy.cloudStatus)
        assertEquals(listOf(ConfidenceDriver.CLOUD_COVER), cloudy.mainDrivers)
    }

    @Test
    fun mediumTermConfidence_nightWeightingStartsAt22() {
        assertTrue(isNightLocalHour(22))
        assertFalse(isNightLocalHour(21))
        assertTrue(isNightLocalHour(5))
        assertFalse(isNightLocalHour(6))

        val hours = listOf(1, 4, 7, 10, 13, 16, 19, 22)

        // 2 uncertain night steps (22h & 1h: weight 0.90) are absorbed by weighted P75 (top 25% = 1.5875)
        val nightUncertain = hours.map { h ->
            if (h == 22 || h == 1) {
                mediumStep(hour = h, tempP10 = 5f, tempP50 = 10f, tempP90 = 15f, pressureP10 = 1005f, pressureP90 = 1019f, windP10Kph = 5f, windP50Kph = 20f, windP90Kph = 35f)
            } else {
                mediumStep(hour = h)
            }
        }
        val nightResult = computeMediumTermConfidence(nightUncertain)
        assertNotNull(nightResult)
        assertEquals(5, nightResult!!.score)

        // 2 uncertain daytime steps (10h & 13h: weight 2.0) are NOT absorbed
        val dayUncertain = hours.map { h ->
            if (h == 10 || h == 13) {
                mediumStep(hour = h, tempP10 = 5f, tempP50 = 10f, tempP90 = 15f)
            } else {
                mediumStep(hour = h)
            }
        }
        val dayResult = computeMediumTermConfidence(dayUncertain)
        assertNotNull(dayResult)
        assertEquals(10f, dayResult!!.tempSpreadP75, 0.001f)
        assertEquals(ConfidenceVariableStatus.UNCERTAIN, dayResult.tempStatus)
        assertTrue(dayResult.score <= 2)
    }

    @Test
    fun mediumTermConfidence_hybridWindAndSevereDivergence() {
        val hours = listOf(1, 4, 7, 10, 13, 16, 19, 22)

        // 5..35 km/h (P50 = 20 km/h) -> UNCERTAIN wind, low score
        val lowWindSpread = computeMediumTermConfidence(
            hours.map {
                mediumStep(hour = it, windP10Kph = 5f, windP50Kph = 20f, windP90Kph = 35f, gustP10Kph = 5f, gustP50Kph = 20f, gustP90Kph = 35f)
            }
        )
        assertNotNull(lowWindSpread)
        assertEquals(ConfidenceVariableStatus.UNCERTAIN, lowWindSpread!!.windStatus)
        assertTrue(lowWindSpread.score <= 2)

        // 100..130 km/h (P50 = 115 km/h) -> RELIABLE wind with relaxed storm thresholds, score >= 4
        val stormWindSpread = computeMediumTermConfidence(
            hours.map {
                mediumStep(hour = it, windP10Kph = 100f, windP50Kph = 115f, windP90Kph = 130f, gustP10Kph = 100f, gustP50Kph = 115f, gustP90Kph = 130f)
            }
        )
        assertNotNull(stormWindSpread)
        assertEquals(ConfidenceVariableStatus.RELIABLE, stormWindSpread!!.windStatus)
        assertTrue(stormWindSpread.windScoreP75 < lowWindSpread.windScoreP75)
        assertTrue(stormWindSpread.score >= 4)

        // Moderate divergence across core variables -> 3/5 (not prematurely collapsed to 1/5)
        val moderate = computeMediumTermConfidence(
            hours.map {
                mediumStep(
                    hour = it,
                    tempP10 = 7.5f, tempP50 = 10f, tempP90 = 12.5f,
                    pressureP10 = 1008f, pressureP90 = 1018f,
                    windP10Kph = 10f, windP50Kph = 19f, windP90Kph = 28f,
                    gustP10Kph = 15f, gustP50Kph = 27f, gustP90Kph = 39f
                )
            }
        )
        assertNotNull(moderate)
        assertEquals(3, moderate!!.score)
        assertEquals(ConfidenceVariableStatus.MODERATE, moderate.tempStatus)
        assertEquals(ConfidenceVariableStatus.MODERATE, moderate.pressureStatus)

        // One borderline uncertain variable (score = 2.0) with reliable others -> 3/5 (no cliff to 2/5)
        val oneBorderlineUncertain = computeMediumTermConfidence(
            hours.map {
                mediumStep(
                    hour = it,
                    tempP10 = 8.5f, tempP50 = 10f, tempP90 = 11.5f, // spread 3.0 -> score 1.0
                    pressureP10 = 1010f, pressureP90 = 1016f, // spread 6.0 -> score 1.0
                    windP10Kph = 10f, windP50Kph = 20f, windP90Kph = 32f // spread 22.0 (high=22) -> score 2.0
                )
            }
        )
        assertNotNull(oneBorderlineUncertain)
        assertEquals(ConfidenceVariableStatus.UNCERTAIN, oneBorderlineUncertain!!.windStatus)
        assertEquals(3, oneBorderlineUncertain.score)
        assertEquals(listOf(ConfidenceDriver.WIND), oneBorderlineUncertain.mainDrivers)

        // Single severe variable with calm others -> 2/5 instead of 1/5
        val singleSevere = computeMediumTermConfidence(
            hours.map {
                mediumStep(
                    hour = it,
                    tempP10 = 5f, tempP50 = 10f, tempP90 = 15f
                )
            }
        )
        assertNotNull(singleSevere)
        assertEquals(2, singleSevere!!.score)
        assertEquals(listOf(ConfidenceDriver.TEMPERATURE), singleSevere.mainDrivers)

        // Severe divergence across all core variables -> 1/5
        val severe = computeMediumTermConfidence(
            hours.map {
                mediumStep(
                    hour = it,
                    tempP10 = 5f, tempP50 = 10f, tempP90 = 15f,
                    pressureP10 = 1000f, pressureP90 = 1020f,
                    windP10Kph = 5f, windP50Kph = 20f, windP90Kph = 35f
                )
            }
        )
        assertNotNull(severe)
        assertEquals(1, severe!!.score)
        assertEquals(2, severe.mainDrivers.size)
    }

    @Test
    fun mediumTermConfidence_legacyCloudPercentilesContextualFlagsAndNanSafety() {
        val hours = listOf(1, 4, 7, 10, 13, 16, 19, 22)

        // Legacy missing cloud percentiles -> hasCloudPercentiles == false, does not block 5/5
        val legacy = computeMediumTermConfidence(hours.map { mediumStep(hour = it, cloudP10 = 50, cloudTotal = 50, cloudP90 = 50) })
        assertNotNull(legacy)
        assertFalse(legacy!!.hasCloudPercentiles)
        assertFalse(legacy.cloudBlocksMaxConfidence)
        assertEquals(5, legacy.score)

        // Contextual flags: freezing transition + uncertain precipitation + nocturnal risk
        val flags = computeMediumTermConfidence(
            hours.map { h ->
                mediumStep(
                    hour = h,
                    tempP10 = if (h == 1 || h == 10) -1f else 10f,
                    tempP50 = if (h == 1 || h == 10) 0.5f else 10.5f,
                    tempP90 = if (h == 1 || h == 10) 2f else 11f,
                    totalPrecipitation = if (h == 1 || h == 10) 0.5f else 0f,
                    precipProb = if (h == 10 || h == 13) 50 else 10
                )
            }
        )
        assertNotNull(flags)
        assertTrue(flags!!.hasFreezingTransition)
        assertTrue(flags.hasUncertainPrecipitation)
        assertTrue(flags.hasNocturnalRisk)

        // NaN / -1 sentinel safety
        val nanStep = mediumStep(
            hour = 12,
            tempP10 = Float.NaN,
            tempP90 = Float.NaN,
            pressureP10 = Float.NaN,
            pressureP90 = Float.NaN,
            windP10Kph = Float.NaN,
            windP50Kph = Float.NaN,
            windP90Kph = Float.NaN,
            gustP10Kph = Float.NaN,
            gustP50Kph = Float.NaN,
            gustP90Kph = Float.NaN,
            precipProb = -1
        )
        val nanResult = computeMediumTermConfidence(listOf(nanStep))
        assertNotNull(nanResult)
        assertEquals(5, nanResult!!.score)
        assertTrue(nanResult.tempSpreadP75.isFinite())
        assertTrue(nanResult.windScoreP75.isFinite())
        assertTrue(nanResult.pressureSpreadP75.isFinite())
    }
}
