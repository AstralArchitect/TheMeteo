/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.utilClasses

import java.time.*
import kotlin.math.*

data class SunPosition(
    val azimuth: Double,
    val elevation: Double
)

data class DailySunData(
    val date: LocalDate,
    val sunrise: LocalDateTime,
    val sunriseAzimuth: Double,
    val sunset: LocalDateTime,
    val sunsetAzimuth: Double,
    val zenithElevation: Double,
    val dayLength: Duration,
    val goldenHourMorning: Pair<LocalDateTime, LocalDateTime>,
    val goldenHourEvening: Pair<LocalDateTime, LocalDateTime>,
    val isPolarDay: Boolean = false,
    val isPolarNight: Boolean = false
)

data class FullSunData(
    val dailyData: List<DailySunData>,
    val currentPosition: SunPosition,
    val zoneId: ZoneId = ZoneId.systemDefault()
)

class FullSunCalculator(val lat: Double, val lon: Double, val zoneId: ZoneId = ZoneId.systemDefault()) {

    private val degToRad = PI / 180.0
    private val radToDeg = 180.0 / PI

    fun getCompleteSunData(referenceDate: LocalDate = LocalDate.now(zoneId)): FullSunData {
        val days = listOf(
            referenceDate.minusDays(1),
            referenceDate,
            referenceDate.plusDays(1)
        )

        val dailyDataList = days.map { calculateDailyData(it) }

        return FullSunData(
            dailyData = dailyDataList,
            currentPosition = getCurrentPosition(LocalDateTime.now(zoneId)),
            zoneId = zoneId
        )
    }

    fun getCurrentPosition(now: LocalDateTime = LocalDateTime.now(zoneId)): SunPosition {
        val date = now.toLocalDate()
        val declination = calculateDeclination(date)
        val solarNoonDecimal = calculateSolarNoonDecimal(date)
        return calculateCurrentPosition(now, declination, solarNoonDecimal)
    }

    fun getDailySunData(date: LocalDate): DailySunData = calculateDailyData(date)

    private fun calculateDeclination(date: LocalDate): Double {
        val dayOfYear = date.dayOfYear
        return 23.45 * sin(degToRad * (360.0 / 365.0 * (dayOfYear + 284)))
    }

    private fun calculateSolarNoonDecimal(date: LocalDate): Double {
        val dayOfYear = date.dayOfYear
        val b = degToRad * (360.0 / 364.0 * (dayOfYear - 81))
        val eqTime = 9.87 * sin(2 * b) - 7.53 * cos(b) - 1.5 * sin(b)
        val zonedDateTime = date.atTime(12, 0).atZone(zoneId)
        val utcOffset = zonedDateTime.offset.totalSeconds / 3600.0
        return 12.0 - (lon - (utcOffset * 15.0)) / 15.0 - (eqTime / 60.0)
    }

    private fun calculateDailyData(date: LocalDate): DailySunData {
        val declination = calculateDeclination(date)
        val solarNoonDecimal = calculateSolarNoonDecimal(date)

        val cosHSunrise = computeCosHourAngle(-0.83, declination)
        val isPolarNight = cosHSunrise >= 1.0
        val isPolarDay = cosHSunrise <= -1.0

        val hSunrise = hourAngleFromCos(cosHSunrise)
        val cosHGoldenHigh = computeCosHourAngle(6.0, declination)
        val cosHGoldenLow = computeCosHourAngle(-4.0, declination)
        val hGoldenHour = hourAngleFromCos(cosHGoldenHigh)
        val hGoldenHourEnd = hourAngleFromCos(cosHGoldenLow)

        fun toDateTime(decimalHour: Double): LocalDateTime {
            return date.atStartOfDay().plusSeconds((decimalHour * 3600.0).roundToLong())
        }

        val solarNoonDt = toDateTime(solarNoonDecimal)
        val sunrise = when {
            isPolarDay || isPolarNight -> date.atStartOfDay()
            else -> toDateTime(solarNoonDecimal - (hSunrise / 15.0))
        }
        val sunset = when {
            isPolarDay -> date.plusDays(1).atStartOfDay()
            isPolarNight -> date.atStartOfDay()
            else -> toDateTime(solarNoonDecimal + (hSunrise / 15.0))
        }

        val goldenStartMorn = if (cosHGoldenLow in -1.0..1.0) toDateTime(solarNoonDecimal - (hGoldenHourEnd / 15.0)) else sunrise
        val goldenEndMorn = if (cosHGoldenHigh in -1.0..1.0) toDateTime(solarNoonDecimal - (hGoldenHour / 15.0)) else solarNoonDt

        val goldenStartEve = if (cosHGoldenHigh in -1.0..1.0) toDateTime(solarNoonDecimal + (hGoldenHour / 15.0)) else solarNoonDt
        val goldenEndEve = if (cosHGoldenLow in -1.0..1.0) toDateTime(solarNoonDecimal + (hGoldenHourEnd / 15.0)) else sunset

        val azRise = calculateAzimuth(declination, -0.83, true)
        val azSet = (360.0 - azRise) % 360.0

        val zenithPos = calculatePositionAtHour(solarNoonDecimal, declination)

        val dayLength = when {
            isPolarNight -> Duration.ZERO
            isPolarDay -> Duration.ofHours(24)
            else -> Duration.ofMinutes(((hSunrise / 15.0) * 2.0 * 60.0).roundToLong())
        }

        return DailySunData(
            date = date,
            sunrise = sunrise,
            sunriseAzimuth = azRise,
            sunset = sunset,
            sunsetAzimuth = azSet,
            zenithElevation = zenithPos.elevation,
            dayLength = dayLength,
            goldenHourMorning = Pair(goldenStartMorn, goldenEndMorn),
            goldenHourEvening = Pair(goldenStartEve, goldenEndEve),
            isPolarDay = isPolarDay,
            isPolarNight = isPolarNight
        )
    }

    private fun computeCosHourAngle(targetElevation: Double, declination: Double): Double {
        val denom = cos(lat * degToRad) * cos(declination * degToRad)
        if (abs(denom) < 1e-9) {
            return if (sin(lat * degToRad) * sin(declination * degToRad) >= sin(targetElevation * degToRad)) -1.0 else 1.0
        }
        return (sin(targetElevation * degToRad) - sin(lat * degToRad) * sin(declination * degToRad)) / denom
    }

    private fun hourAngleFromCos(cosH: Double): Double {
        return if (cosH >= 1.0) 0.0 else if (cosH <= -1.0) 180.0 else acos(cosH) * radToDeg
    }

    private fun calculateAzimuth(declination: Double, elevation: Double, morning: Boolean): Double {
        val denom = cos(elevation * degToRad) * cos(lat * degToRad)
        if (abs(denom) < 1e-9) {
            return if (lat >= 0.0) 180.0 else 0.0
        }
        val cosAz = (sin(declination * degToRad) - sin(elevation * degToRad) * sin(lat * degToRad)) / denom
        val az = acos(cosAz.coerceIn(-1.0, 1.0)) * radToDeg
        return (if (morning) az else 360.0 - az) % 360.0
    }

    private fun calculateCurrentPosition(now: LocalDateTime, declination: Double, solarNoon: Double): SunPosition {
        val currentHourDecimal = now.hour + now.minute / 60.0 + now.second / 3600.0
        return calculatePositionAtHour(currentHourDecimal, declination, solarNoon)
    }

    private fun calculatePositionAtHour(hourDecimal: Double, declination: Double, solarNoon: Double? = null): SunPosition {
        // Si solarNoon est null, on calcule pour midi solaire (hourAngle = 0)
        val hourAngle = if (solarNoon != null) 15.0 * (hourDecimal - solarNoon) else 0.0

        val sinElevation = sin(lat * degToRad) * sin(declination * degToRad) +
                           cos(lat * degToRad) * cos(declination * degToRad) * cos(hourAngle * degToRad)
        val hRad = asin(sinElevation.coerceIn(-1.0, 1.0))

        val elevationDeg = hRad * radToDeg
        val azimuth = calculateAzimuth(declination, elevationDeg, sin(hourAngle * degToRad) < 0.0)

        return SunPosition(azimuth, elevationDeg)
    }
}
