/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.data

import kotlinx.serialization.Serializable
import java.time.LocalDate

@Serializable
data class DailyScenario(
    val percentage: Int,
    val wmo: Int,
    val minTemperature: Float,
    val maxTemperature: Float,
    val precipitationProbability: Int,
    val maxWindSpeed: Float,
    val dominantWindDirection: Float,
    val precipitationSum: Float = 0f,
    val rainSum: Float = 0f,
    val snowfallSum: Float = 0f,
)

@Serializable
data class DailyForecastUI(
    @Serializable(with = LocalDateSerializer::class)
    val date: LocalDate,
    val wmoCode: Int,
    val minTemperature: Float,
    val maxTemperature: Float,
    val precipitationSum: Float,
    val precipitationProbability: Int,
    val maxWindSpeed: Float,
    val maxWindGust: Float = 0f,
    val dominantWindDirection: Float,
    val sunrise: String,
    val sunset: String,
    val scenario: DailyScenario? = null,
    val scenarios: List<DailyScenario>? = null,
    val rainSum: Float = 0f,
    val snowfallSum: Float = 0f,
    val confidenceScore: Int? = null
)

@Serializable
data class DailyForecastListUI(
    val latitude: Float,
    val longitude: Float,
    val days: List<DailyForecastUI>
)

data class DailyPrecipitationDisplay(
    val rainMm: Float?,
    val snowCm: Float?
)

fun DailyForecastUI.resolvePrecipitationDisplay(): DailyPrecipitationDisplay {
    val effectiveRain = if (rainSum == 0f && snowfallSum == 0f && precipitationSum > 0f) {
        precipitationSum
    } else {
        rainSum
    }
    val hasRain = effectiveRain >= 0.1f
    val hasSnow = snowfallSum >= 0.1f
    return when {
        hasRain && hasSnow -> DailyPrecipitationDisplay(rainMm = effectiveRain, snowCm = snowfallSum)
        hasSnow -> DailyPrecipitationDisplay(rainMm = null, snowCm = snowfallSum)
        hasRain -> DailyPrecipitationDisplay(rainMm = effectiveRain, snowCm = null)
        precipitationSum >= 0.1f -> {
            if (snowfallSum > effectiveRain) {
                DailyPrecipitationDisplay(rainMm = null, snowCm = precipitationSum)
            } else {
                DailyPrecipitationDisplay(rainMm = precipitationSum, snowCm = null)
            }
        }
        else -> DailyPrecipitationDisplay(rainMm = null, snowCm = null)
    }
}
