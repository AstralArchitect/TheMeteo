/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo

import fr.matthstudio.themeteo.data.TemperatureUnit
import fr.matthstudio.themeteo.data.WindUnit
import fr.matthstudio.themeteo.forecastMainActivity.toUtcLocalDateTime
import fr.matthstudio.themeteo.utilClasses.AQIIndex
import fr.matthstudio.themeteo.utilClasses.AirQualityColor
import fr.matthstudio.themeteo.utilClasses.AirQualityForecastResponse
import fr.matthstudio.themeteo.utilClasses.AirQualityInfo
import fr.matthstudio.themeteo.utilClasses.DailyPollenInfo
import fr.matthstudio.themeteo.utilClasses.DateInfo
import fr.matthstudio.themeteo.utilClasses.FullSunCalculator
import fr.matthstudio.themeteo.utilClasses.IndexInfo
import fr.matthstudio.themeteo.utilClasses.MapUtils
import fr.matthstudio.themeteo.utilClasses.MoonCalculator
import fr.matthstudio.themeteo.utilClasses.PollenColor
import fr.matthstudio.themeteo.utilClasses.PollenResponse
import fr.matthstudio.themeteo.utilClasses.PollenTypeInfo
import fr.matthstudio.themeteo.utilClasses.UnitConverter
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
}
