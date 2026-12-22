/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.utilClasses

import java.time.*
import java.time.temporal.ChronoUnit
import kotlin.math.*

// --- ENUMS ---

enum class PhaseType {
    NEW_MOON,
    WAXING_CRESCENT,
    FIRST_QUARTER,
    WAXING_GIBBOUS,
    FULL_MOON,
    WANING_GIBBOUS,
    LAST_QUARTER,
    WANING_CRESCENT
}

// --- DATA CLASSES ---

data class MoonPhase(
    val ageDays: Double,
    val fractionIlluminated: Double,
    val phaseType: PhaseType
)

data class MoonPosition(
    val azimuth: Double,
    val elevation: Double,
    val distanceKm: Double
)

data class DailyMoonEvents(
    val date: LocalDate,
    val moonrise: LocalDateTime?,
    val moonriseAzimuth: Double?,
    val moonset: LocalDateTime?,
    val moonsetAzimuth: Double?,
    val phase: MoonPhase
)

data class MoonData(
    val dailyEvents: DailyMoonEvents,
    val currentPosition: MoonPosition,
    val zoneId: ZoneId = ZoneId.systemDefault(),
    val isNorthernHemisphere: Boolean = true
)

// --- CALCULATOR ---

class MoonCalculator(val lat: Double, val lon: Double, val zoneId: ZoneId = ZoneId.systemDefault()) {

    private val radToDeg = 180.0 / PI
    private val degToRad = PI / 180.0

    private fun getDaysSinceJ2000(instant: Instant): Double {
        val epoch = LocalDateTime.of(2000, 1, 1, 12, 0, 0).toInstant(ZoneOffset.UTC)
        val millis = ChronoUnit.MILLIS.between(epoch, instant)
        return millis / 86400000.0
    }

    private fun getDaysSinceJ2000(dateTime: LocalDateTime): Double {
        return getDaysSinceJ2000(dateTime.atZone(zoneId).toInstant())
    }

    private data class MoonInternalCoords(val ra: Double, val dec: Double, val distance: Double, val l: Double, val b: Double)

    private fun getMoonCoords(d: Double): MoonInternalCoords {
        val L = (218.316 + 13.176396 * d) * degToRad
        val M = (134.963 + 13.064993 * d) * degToRad
        val F = (93.272 + 13.229350 * d) * degToRad

        val l = L + (6.289 * sin(M) * degToRad)
        val b = 5.128 * sin(F) * degToRad
        val dt = 385001.0 - 20905.0 * cos(M)

        val ra = atan2(sin(l) * cos(23.44 * degToRad) - tan(b) * sin(23.44 * degToRad), cos(l))
        val dec = asin((sin(b) * cos(23.44 * degToRad) + cos(b) * sin(23.44 * degToRad) * sin(l)).coerceIn(-1.0, 1.0))

        return MoonInternalCoords(ra, dec, dt, l, b)
    }

    private fun getMoonPositionAtInstant(instant: Instant): MoonPosition {
        val d = getDaysSinceJ2000(instant)
        val (ra, dec, distance) = getMoonCoords(d)

        val h = 18.697374558 + 24.06570982441908 * d
        val lst = (h * 15.0 + lon) * degToRad
        val ha = lst - ra

        var hRad = asin((sin(lat * degToRad) * sin(dec) + cos(lat * degToRad) * cos(dec) * cos(ha)).coerceIn(-1.0, 1.0))
        val azRad = atan2(sin(ha), cos(ha) * sin(lat * degToRad) - tan(dec) * cos(lat * degToRad))

        // Correction de parallaxe horizontale -> élévation topocentrique
        hRad -= asin((6371.0 / distance).coerceIn(-1.0, 1.0)) * cos(hRad)

        var azDeg = azRad * radToDeg + 180.0
        if (azDeg >= 360.0) azDeg -= 360.0

        return MoonPosition(azDeg, hRad * radToDeg, distance)
    }

    fun getMoonPosition(dateTime: LocalDateTime = LocalDateTime.now(zoneId)): MoonPosition {
        return getMoonPositionAtInstant(dateTime.atZone(zoneId).toInstant())
    }

    fun getMoonPhase(date: LocalDate = LocalDate.now(zoneId)): MoonPhase {
        val dateTime = date.atTime(12, 0)
        val d = getDaysSinceJ2000(dateTime)
        val moonCoords = getMoonCoords(d)

        val M = (356.0470 + 0.9856002585 * d) * degToRad
        val L_sun = (280.460 + 0.9856474 * d + 1.915 * sin(M) + 0.020 * sin(2 * M)) * degToRad

        val elongation = moonCoords.l - L_sun
        val cosPhi = cos(moonCoords.b) * cos(elongation)
        val fraction = (1 - cosPhi) / 2

        val synodicMonth = 29.53058867
        var age = (elongation * radToDeg / 360.0) * synodicMonth
        while (age < 0) age += synodicMonth
        age %= synodicMonth

        val type = when {
            age < 1.84 -> PhaseType.NEW_MOON
            age < 5.53 -> PhaseType.WAXING_CRESCENT
            age < 9.22 -> PhaseType.FIRST_QUARTER
            age < 12.91 -> PhaseType.WAXING_GIBBOUS
            age < 16.61 -> PhaseType.FULL_MOON
            age < 20.30 -> PhaseType.WANING_GIBBOUS
            age < 23.99 -> PhaseType.LAST_QUARTER
            age < 27.68 -> PhaseType.WANING_CRESCENT
            else -> PhaseType.NEW_MOON
        }

        return MoonPhase(age, fraction, type)
    }

    /**
     * Calcule les événements journaliers (lever, coucher, phase) en avançant en instants UTC réels
     * pour éviter les sauts/inversions lors des changements d'heure (DST).
     */
    fun getDailyEvents(date: LocalDate = LocalDate.now(zoneId)): DailyMoonEvents {
        val startZdt = date.atStartOfDay(zoneId)
        val endZdt = date.plusDays(1).atStartOfDay(zoneId)
        val startInstant = startZdt.toInstant()
        val totalMinutes = Duration.between(startZdt, endZdt).toMinutes().toInt()

        var moonrise: LocalDateTime? = null
        var moonset: LocalDateTime? = null
        var riseAz: Double? = null
        var setAz: Double? = null

        var previousElevation = getMoonPositionAtInstant(startInstant).elevation
        // getMoonPosition retourne déjà l'élévation topocentrique (parallaxe soustraite) :
        // bord supérieur lunaire à l'horizon ≈ -(34' réfraction + 16' demi-diamètre) = -0.833°
        val horizonOffset = -0.833

        for (minutes in 1..totalMinutes) {
            val prevInstant = startInstant.plusSeconds((minutes - 1) * 60L)
            val currInstant = startInstant.plusSeconds(minutes * 60L)
            val pos = getMoonPositionAtInstant(currInstant)

            if (moonrise == null && previousElevation <= horizonOffset && pos.elevation > horizonOffset) {
                val denom = pos.elevation - previousElevation
                val frac = if (abs(denom) > 1e-9) (horizonOffset - previousElevation) / denom else 0.5
                val secOffset = (frac * 60.0).roundToLong().coerceIn(0L, 59L)
                moonrise = prevInstant.plusSeconds(secOffset).atZone(zoneId).toLocalDateTime()
                riseAz = pos.azimuth
            }
            if (moonset == null && previousElevation >= horizonOffset && pos.elevation < horizonOffset) {
                val denom = pos.elevation - previousElevation
                val frac = if (abs(denom) > 1e-9) (horizonOffset - previousElevation) / denom else 0.5
                val secOffset = (frac * 60.0).roundToLong().coerceIn(0L, 59L)
                moonset = prevInstant.plusSeconds(secOffset).atZone(zoneId).toLocalDateTime()
                setAz = pos.azimuth
            }
            previousElevation = pos.elevation
        }

        return DailyMoonEvents(
            date = date,
            moonrise = moonrise,
            moonriseAzimuth = riseAz,
            moonset = moonset,
            moonsetAzimuth = setAz,
            phase = getMoonPhase(date)
        )
    }
}
