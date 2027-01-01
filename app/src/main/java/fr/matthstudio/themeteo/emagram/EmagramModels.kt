/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.emagram

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.LocalDateTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// =============================================================================
// 1. MÉTADONNÉES CDN (arome_alt_metadata.json)
// =============================================================================

@Serializable
data class AromeAltBounds(
    @SerialName("lat_max") val latMax: Double,
    @SerialName("lat_min") val latMin: Double,
    @SerialName("lon_min") val lonMin: Double,
    @SerialName("lon_max") val lonMax: Double,
    val resolution: Double
) {
    fun contains(lat: Double, lon: Double): Boolean =
        lat in latMin..latMax && lon in lonMin..lonMax
}

@Serializable
data class AromeAltLevelSpec(
    val type: String,
    val value: Int,
    val label: String = "",
    @SerialName("wind_scale_kt") val windScaleKt: Float = 1.0f
)

@Serializable
data class AromeAltScales(
    @SerialName("t_offset_c") val tOffsetC: Float = -80.0f,
    @SerialName("t_step_c") val tStepC: Float = 0.5f,
    @SerialName("t_nan_u8") val tNanU8: Int = 255
)

@Serializable
data class AromeAltSectionMeta(
    @SerialName("offset_bytes") val offsetBytes: Long,
    @SerialName("spatial_shape") val spatialShape: List<Int>,
    val bounds: AromeAltBounds,
    @SerialName("meteo_byte_size") val meteoByteSize: Int,
    @SerialName("aero_byte_size") val aeroByteSize: Int = 0,
    @SerialName("point_byte_size") val pointByteSize: Int,
    val levels: List<AromeAltLevelSpec>
) {
    fun computePointIndex(lat: Double, lon: Double): Long {
        val nLat = spatialShape.getOrNull(0)?.coerceAtLeast(1) ?: 1
        val nLon = spatialShape.getOrNull(1)?.coerceAtLeast(1) ?: 1
        val res = bounds.resolution
        val y = kotlin.math.round((bounds.latMax - lat) / res).toInt().coerceIn(0, nLat - 1)
        val x = kotlin.math.round((lon - bounds.lonMin) / res).toInt().coerceIn(0, nLon - 1)
        return y.toLong() * nLon.toLong() + x.toLong()
    }

    /**
     * Retourne la plage HTTP Range (inclusive) pour lire uniquement Msg 1 (AltProfileMeteoPayload).
     */
    fun getMeteoByteRange(lat: Double, lon: Double): Pair<Long, Long> {
        val idx = computePointIndex(lat, lon)
        val start = offsetBytes + idx * pointByteSize.toLong()
        val end = start + meteoByteSize.toLong() - 1L
        return start to end
    }
}

@Serializable
data class AromeAltSections(
    val low: AromeAltSectionMeta,
    val high: AromeAltSectionMeta
)

@Serializable
data class AromeAltMetadata(
    val format: String = "themeteo_alt_binary_v1",
    val model: String = "arome_0025",
    @SerialName("reference_00z_timestamp_utc") val reference00zTimestampUtc: Long,
    @SerialName("reference_00z_datetime_utc") val reference00zDatetimeUtc: String = "",
    @SerialName("latest_run_datetime_utc") val latestRunDatetimeUtc: String = "",
    @SerialName("latest_run_timestamp_utc") val latestRunTimestampUtc: Long = 0L,
    @SerialName("first_step_hour") val firstStepHour: Int = 0,
    @SerialName("n_hours") val nHours: Int = 52,
    @SerialName("total_file_size_bytes") val totalFileSizeBytes: Long = 0L,
    @SerialName("has_orog") val hasOrog: Boolean = true,
    val scales: AromeAltScales = AromeAltScales(),
    val sections: AromeAltSections
)

// =============================================================================
// 2. MODÈLES DÉCODÉS POUR L'UI & LA PHYSIQUE
// =============================================================================

data class EmagramLevel(
    val altM: Float,
    val pressureHpa: Float,
    val tempC: Float,
    val dewPointC: Float,
    val rhPct: Int,
    val windSpeedMs: Float,
    val windDirDeg: Float,
    val cloudPct: Int?,
    val isLowRes: Boolean
) {
    val windKt: Float get() = windSpeedMs * 1.9438445f
    val uKt: Float get() = -windKt * sin(windDirDeg * PI / 180.0).toFloat()
    val vKt: Float get() = -windKt * cos(windDirDeg * PI / 180.0).toFloat()
}

data class EmagramStep(
    val hourOffsetFrom00z: Int,
    val timeUtc: LocalDateTime,
    val localTime: LocalDateTime,
    val levels: List<EmagramLevel>
)

data class EmagramSounding(
    val latitude: Float,
    val longitude: Float,
    val modelOrogM: Float?,
    val selectedAltM: Float?,
    val runTimeUtc: LocalDateTime,
    val reference00zUtc: LocalDateTime,
    val steps: List<EmagramStep>
)

data class EmagramStepMetrics(
    val iso0M: Int?,
    val lclM: Int?,
    val cclM: Int?,
    val cclPressureHpa: Float?,
    val cclTempC: Float?,
    val tconC: Float?,
    val lfcM: Int?,
    val elM: Int?,
    val capeJkg: Int,
    val cinJkg: Int,
    val shear06Ms: Float?,
    val maxCloudPct: Int?
)

/**
 * Résultat temps réel d'une simulation de parcelle à partir du curseur aimanté sur T
 * avec un décalage thermique optionnel (tempOffsetC dans [-5°C, +5°C]).
 */
data class ParcelSimulationResult(
    val originAltM: Float,
    val originPressureHpa: Float,
    val envTempC: Float,
    val simulatedTempC: Float,
    val dewPointC: Float,
    val tempOffsetC: Float,
    val windSpeedMs: Float,
    val windDirDeg: Float,
    val cloudPct: Int?,
    val thetaGroundC: Float,
    val lclPressureHpa: Float?,
    val lclAltM: Float?,
    val lclTempC: Float?,
    val lfcAltM: Float?,
    val elAltM: Float?,
    val capeJkg: Int,
    val cinJkg: Int,
    val parcelPoints: List<Pair<Float, Float>>,        // (pressureHpa, tempC)
    val dryAdiabatPoints: List<Pair<Float, Float>>,    // (pressureHpa, tempC)
    val mixingRatioPoints: List<Pair<Float, Float>>,   // (pressureHpa, tempC)
    val moistAdiabatPoints: List<Pair<Float, Float>>   // (pressureHpa, tempC)
)

data class EmagramHeader(
    val latitude: Float,
    val longitude: Float,
    val runTimestampUtc: Long,
    val modelOrogM: Float?,
    val firstStepHour: Int,
    val flags: Int
)
