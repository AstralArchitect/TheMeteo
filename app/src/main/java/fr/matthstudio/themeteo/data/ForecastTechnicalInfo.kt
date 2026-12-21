package fr.matthstudio.themeteo.data

import java.time.LocalDateTime

data class R2TierDebugInfo(
    val label: String,
    val binFile: String,
    val metaFile: String,
    val model: String,
    val gridLat: Double?,
    val gridLon: Double?,
    val distanceKm: Double?,
    val pointIndex: Long,
    val rowY: Int? = null,
    val colX: Int? = null,
    val isVariableMesh: Boolean = false,
    val isHighRes: Boolean? = null,
    val resolutionDeg: Double? = null,
    val byteRange: String? = null,
    val pointByteSize: Int? = null,
    val runHour: LocalDateTime? = null
)

data class ForecastTechnicalInfo(
    val requestedLat: Double,
    val requestedLon: Double,
    val gridLat: Double,
    val gridLon: Double,
    val distanceKm: Double,
    val shortTermModel: String,
    val extendedModel: String,
    val shortTermRunHour: LocalDateTime?,
    val extendedRunHour: LocalDateTime?,
    val queryLat: Double = requestedLat,
    val queryLon: Double = requestedLon,
    val shortTermTierDebug: R2TierDebugInfo? = null,
    val mediumTermTierDebug: R2TierDebugInfo? = null,
    val longTermTierDebug: R2TierDebugInfo? = null
)
