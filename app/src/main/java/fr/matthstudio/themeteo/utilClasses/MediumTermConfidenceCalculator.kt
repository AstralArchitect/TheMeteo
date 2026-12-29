/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.utilClasses

import fr.matthstudio.themeteo.data.MediumTermStepUI

enum class ConfidenceVariableStatus {
    RELIABLE,
    MODERATE,
    UNCERTAIN
}

enum class ConfidenceDriver {
    TEMPERATURE,
    WIND,
    PRESSURE,
    CLOUD_COVER
}

data class MediumTermConfidenceAssessment(
    val score: Int,
    val combinedScore: Float,
    val tempSpreadP75: Float,
    val tempScore: Float,
    val pressureSpreadP75: Float,
    val pressureScore: Float,
    val windScoreP75: Float,
    val cloudSpreadP75: Float,
    val hasCloudPercentiles: Boolean,
    val cloudBlocksMaxConfidence: Boolean,
    val tempStatus: ConfidenceVariableStatus,
    val windStatus: ConfidenceVariableStatus,
    val pressureStatus: ConfidenceVariableStatus,
    val cloudStatus: ConfidenceVariableStatus,
    val apparentTempUncertain: Boolean,
    val humidityUncertain: Boolean,
    val hasUncertainPrecipitation: Boolean,
    val hasFreezingTransition: Boolean,
    val hasNocturnalRisk: Boolean,
    val mainDrivers: List<ConfidenceDriver>
)

private const val DAY_WEIGHT = 1.0f
private const val NIGHT_WEIGHT = 0.45f
private const val MPS_TO_KPH = 3.6f

internal fun isNightLocalHour(hour: Int): Boolean = hour >= 22 || hour < 6

internal fun weightedPercentile(
    samples: List<Pair<Float, Float>>,
    percentile: Float = 0.75f
): Float {
    val valid = samples.filter { it.first.isFinite() && it.second > 0f }
    if (valid.isEmpty()) return 0f

    val sorted = valid.sortedBy { it.first }
    val totalWeight = sorted.sumOf { it.second.toDouble() }
    val threshold = totalWeight * percentile.toDouble()

    var cumWeight = 0.0
    for ((value, weight) in sorted) {
        cumWeight += weight.toDouble()
        if (cumWeight >= threshold) {
            return value
        }
    }
    return sorted.last().first
}

private fun normalizeSpread(
    spread: Float,
    lowThreshold: Float,
    highThreshold: Float
): Float {
    if (!spread.isFinite() || spread <= 0f) return 0f
    return when {
        spread <= lowThreshold -> spread / lowThreshold
        spread <= highThreshold -> 1f + (spread - lowThreshold) / (highThreshold - lowThreshold)
        else -> (2f + (spread - highThreshold) / (highThreshold - lowThreshold)).coerceAtMost(3.0f)
    }
}

private fun statusFromScore(score: Float): ConfidenceVariableStatus = when {
    score <= 1.0f -> ConfidenceVariableStatus.RELIABLE
    score < 2.0f -> ConfidenceVariableStatus.MODERATE
    else -> ConfidenceVariableStatus.UNCERTAIN
}

private fun computeGustScore(step: MediumTermStepUI): Float? {
    if (!step.windGustP10.isFinite() || !step.windGustP50.isFinite() || !step.windGustP90.isFinite()) {
        return null
    }
    val p50Kph = (step.windGustP50 * MPS_TO_KPH).coerceAtLeast(0f)
    val spreadKph = ((step.windGustP90 - step.windGustP10) * MPS_TO_KPH).coerceAtLeast(0f)
    val low = maxOf(15f, 0.30f * p50Kph)
    val high = maxOf(32f, 0.55f * p50Kph)
    return normalizeSpread(spreadKph, low, high)
}

private fun computeMeanWindScore(step: MediumTermStepUI): Float? {
    if (!step.windSpeedP10.isFinite() || !step.windSpeedP50.isFinite() || !step.windSpeedP90.isFinite()) {
        return null
    }
    val p50Kph = (step.windSpeedP50 * MPS_TO_KPH).coerceAtLeast(0f)
    val spreadKph = ((step.windSpeedP90 - step.windSpeedP10) * MPS_TO_KPH).coerceAtLeast(0f)
    val low = maxOf(10f, 0.30f * p50Kph)
    val high = maxOf(22f, 0.55f * p50Kph)
    return normalizeSpread(spreadKph, low, high)
}

private fun isFreezingTransitionStep(step: MediumTermStepUI): Boolean {
    return step.tempP10.isFinite() &&
        step.tempP90.isFinite() &&
        step.tempP10 <= 0f &&
        step.tempP90 > 0f &&
        ((step.totalPrecipitation.isFinite() && step.totalPrecipitation >= 0.1f) ||
            step.precipitationProbability >= 30)
}

fun computeMediumTermConfidence(
    steps: List<MediumTermStepUI>,
    localHourProvider: (MediumTermStepUI) -> Int = { it.time.hour }
): MediumTermConfidenceAssessment? {
    if (steps.isEmpty()) return null

    fun stepWeight(step: MediumTermStepUI): Float =
        if (isNightLocalHour(localHourProvider(step))) NIGHT_WEIGHT else DAY_WEIGHT

    // Temperature (°C)
    val tempSamples = steps.mapNotNull { step ->
        if (step.tempP10.isFinite() && step.tempP90.isFinite()) {
            (step.tempP90 - step.tempP10).coerceAtLeast(0f) to stepWeight(step)
        } else {
            null
        }
    }
    val tempSpreadP75 = weightedPercentile(tempSamples, 0.75f)
    val tempScore = normalizeSpread(tempSpreadP75, 3.0f, 6.0f)

    // Wind & gusts (hybrid per-step rule in km/h)
    val windStepSamples = steps.mapNotNull { step ->
        val stepScore = listOfNotNull(computeMeanWindScore(step), computeGustScore(step)).maxOrNull()
        stepScore?.let { it to stepWeight(step) }
    }
    val windScoreP75 = weightedPercentile(windStepSamples, 0.75f)

    // Pressure (hPa)
    val pressureSamples = steps.mapNotNull { step ->
        if (step.pressureP10.isFinite() && step.pressureP90.isFinite()) {
            (step.pressureP90 - step.pressureP10).coerceAtLeast(0f) to stepWeight(step)
        } else {
            null
        }
    }
    val pressureSpreadP75 = weightedPercentile(pressureSamples, 0.75f)
    val pressureScore = normalizeSpread(pressureSpreadP75, 6.0f, 12.0f)

    // Cloud cover (pts of %, lock-only rule)
    val hasCloudPercentiles = !(
        steps.size > 1 &&
            steps.all { it.cloudCoverP10 == it.cloudCoverTotal && it.cloudCoverP90 == it.cloudCoverTotal } &&
            steps.any { it.cloudCoverTotal in 1..99 }
        )
    val cloudSpreadP75 = if (hasCloudPercentiles) {
        weightedPercentile(
            steps.map { step ->
                (step.cloudCoverP90 - step.cloudCoverP10).coerceAtLeast(0).toFloat() to stepWeight(step)
            },
            0.75f
        )
    } else {
        0f
    }
    val cloudBlocksMaxConfidence = hasCloudPercentiles && cloudSpreadP75 > 35f
    val cloudStatus = if (cloudBlocksMaxConfidence) {
        ConfidenceVariableStatus.UNCERTAIN
    } else {
        ConfidenceVariableStatus.RELIABLE
    }

    // Overall 1..5 score
    val coreScores = listOf(tempScore, windScoreP75, pressureScore)
    val maxCore = coreScores.max()
    val avgCore = coreScores.average().toFloat()
    val combined = 0.45f * maxCore + 0.55f * avgCore
    val score = when {
        maxCore <= 1.0f && !cloudBlocksMaxConfidence -> 5
        maxCore <= 1.0f -> 4
        maxCore <= 1.5f && combined <= 1.35f -> 4
        combined < 1.80f -> 3
        combined < 2.60f -> 2
        else -> 1
    }

    // Main drivers (up to 2)
    val mainDrivers = if (score == 5) {
        emptyList()
    } else {
        val coreDrivers = listOf(
            ConfidenceDriver.TEMPERATURE to tempScore,
            ConfidenceDriver.WIND to windScoreP75,
            ConfidenceDriver.PRESSURE to pressureScore
        )
            .filter { it.second > 1.0f }
            .sortedByDescending { it.second }
            .take(2)
            .map { it.first }

        if (coreDrivers.isEmpty() && cloudBlocksMaxConfidence) {
            listOf(ConfidenceDriver.CLOUD_COVER)
        } else {
            coreDrivers
        }
    }

    // Contextual / secondary flags
    val apparentTempSamples = steps.mapNotNull { step ->
        if (step.apparentTempP10.isFinite() && step.apparentTempP90.isFinite()) {
            (step.apparentTempP90 - step.apparentTempP10).coerceAtLeast(0f) to stepWeight(step)
        } else {
            null
        }
    }
    val apparentTempSpreadP75 = weightedPercentile(apparentTempSamples, 0.75f)
    val apparentTempUncertain = apparentTempSpreadP75 > 5.0f && tempScore < 2.0f

    val humiditySamples = steps.map { step ->
        (step.humidityP90 - step.humidityP10).coerceAtLeast(0).toFloat() to stepWeight(step)
    }
    val humiditySpreadP75 = weightedPercentile(humiditySamples, 0.75f)
    val humidityUncertain = humiditySpreadP75 > 30.0f

    val uncertainPrecipWeight = steps.sumOf { step ->
        if (step.precipitationProbability in 35..65) stepWeight(step).toDouble() else 0.0
    }.toFloat()
    val hasUncertainPrecipitation = uncertainPrecipWeight >= 1.5f

    val hasFreezingTransition = steps.any { isFreezingTransitionStep(it) }

    val hasNocturnalRisk = steps.any { step ->
        if (!isNightLocalHour(localHourProvider(step))) return@any false
        val nocturnalFreezing = isFreezingTransitionStep(step)
        val gustScore = computeGustScore(step) ?: 0f
        val nocturnalGust = step.windGustP90.isFinite() &&
            step.windGustP90 * MPS_TO_KPH >= 60f &&
            gustScore >= 2.0f &&
            windScoreP75 < 1.5f
        nocturnalFreezing || nocturnalGust
    }

    return MediumTermConfidenceAssessment(
        score = score,
        combinedScore = combined,
        tempSpreadP75 = tempSpreadP75,
        tempScore = tempScore,
        pressureSpreadP75 = pressureSpreadP75,
        pressureScore = pressureScore,
        windScoreP75 = windScoreP75,
        cloudSpreadP75 = cloudSpreadP75,
        hasCloudPercentiles = hasCloudPercentiles,
        cloudBlocksMaxConfidence = cloudBlocksMaxConfidence,
        tempStatus = statusFromScore(tempScore),
        windStatus = statusFromScore(windScoreP75),
        pressureStatus = statusFromScore(pressureScore),
        cloudStatus = cloudStatus,
        apparentTempUncertain = apparentTempUncertain,
        humidityUncertain = humidityUncertain,
        hasUncertainPrecipitation = hasUncertainPrecipitation,
        hasFreezingTransition = hasFreezingTransition,
        hasNocturnalRisk = hasNocturnalRisk,
        mainDrivers = mainDrivers
    )
}
