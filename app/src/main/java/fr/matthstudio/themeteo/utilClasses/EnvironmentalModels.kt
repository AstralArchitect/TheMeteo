/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.utilClasses

import androidx.compose.ui.graphics.Color
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class EnvironmentalUIModel(
    val days: List<EnvironmentalDayUI>,
    val isDataAvailable: Boolean = true
)

data class EnvironmentalDayUI(
    val dateLabel: String,
    val airQuality: AirQualityUI,
    val pollen: PollenUI,
    val globalColor: Color
)

data class AirQualityUI(
    val value: Int,
    val label: String,
    val color: Color,
    val recommendation: String?,
    val pollutants: List<PollutantUI>,
    val healthAdvice: List<HealthAdviceUI>,
    val minAqi: Int = 0,
    val maxAqi: Int = 0,
    val avgAqi: Int = 0,
    val scaleMax: Int = 100,
    val isInvertedScale: Boolean = false
)

data class PollutantUI(
    val name: String,
    val value: String,
    val code: String,
    val color: Color = Color.Gray
)

fun getPollutantColor(code: String, value: Double?, units: String? = null): Color {
    if (value == null || !value.isFinite()) return Color.Gray

    val normalizedCode = code.lowercase()
    val ugPerM3 = when (units) {
        "PARTS_PER_BILLION", "PART_PER_BILLION" -> when (normalizedCode) {
            "o3" -> value * 2.0
            "no2" -> value * 1.91
            "so2" -> value * 2.66
            "co" -> value * 1.15
            else -> value
        }
        "PARTS_PER_MILLION", "PART_PER_MILLION" -> when (normalizedCode) {
            "co" -> value * 1145.0
            else -> value
        }
        else -> value
    }

    // Seuils approximatifs basés sur l'AQI européen/OMS (µg/m³)
    return when (normalizedCode) {
        "pm25" -> when {
            ugPerM3 < 10 -> Color(0xFF50f0e6)
            ugPerM3 < 20 -> Color(0xFF50ccaa)
            ugPerM3 < 25 -> Color(0xFFf0e641)
            ugPerM3 < 50 -> Color(0xFFff5050)
            ugPerM3 < 75 -> Color(0xFF960032)
            else -> Color(0xFF7d2181)
        }
        "pm10" -> when {
            ugPerM3 < 20 -> Color(0xFF50f0e6)
            ugPerM3 < 40 -> Color(0xFF50ccaa)
            ugPerM3 < 50 -> Color(0xFFf0e641)
            ugPerM3 < 100 -> Color(0xFFff5050)
            ugPerM3 < 150 -> Color(0xFF960032)
            else -> Color(0xFF7d2181)
        }
        "no2" -> when {
            ugPerM3 < 40 -> Color(0xFF50f0e6)
            ugPerM3 < 90 -> Color(0xFF50ccaa)
            ugPerM3 < 120 -> Color(0xFFf0e641)
            ugPerM3 < 230 -> Color(0xFFff5050)
            ugPerM3 < 340 -> Color(0xFF960032)
            else -> Color(0xFF7d2181)
        }
        "o3" -> when {
            ugPerM3 < 50 -> Color(0xFF50f0e6)
            ugPerM3 < 100 -> Color(0xFF50ccaa)
            ugPerM3 < 130 -> Color(0xFFf0e641)
            ugPerM3 < 240 -> Color(0xFFff5050)
            ugPerM3 < 380 -> Color(0xFF960032)
            else -> Color(0xFF7d2181)
        }
        "so2" -> when {
            ugPerM3 < 100 -> Color(0xFF50f0e6)
            ugPerM3 < 200 -> Color(0xFF50ccaa)
            ugPerM3 < 350 -> Color(0xFFf0e641)
            ugPerM3 < 500 -> Color(0xFFff5050)
            ugPerM3 < 750 -> Color(0xFF960032)
            else -> Color(0xFF7d2181)
        }
        "co" -> when {
            ugPerM3 < 2200 -> Color(0xFF50f0e6)
            ugPerM3 < 4400 -> Color(0xFF50ccaa)
            ugPerM3 < 6500 -> Color(0xFFf0e641)
            ugPerM3 < 8700 -> Color(0xFFff5050)
            ugPerM3 < 13000 -> Color(0xFF960032)
            else -> Color(0xFF7d2181)
        }
        else -> Color.Gray
    }
}

data class HealthAdviceUI(
    val title: String,
    val advice: String
)

data class PollenUI(
    val grass: PollenTypeUI?,
    val tree: PollenTypeUI?,
    val weed: PollenTypeUI?,
    val riskLevel: Int,
    val riskLabel: String,
    val color: Color,
    val plants: List<PollenPlantUI> = emptyList()
)

data class PollenPlantUI(
    val name: String,
    val level: Int,
    val description: String?,
    val color: Color,
    val type: String? // "TREE", "GRASS", "WEED"
)

data class PollenTypeUI(
    val level: Int,
    val color: Color,
    val label: String,
    val description: String? = null
)

fun formatPollutantUnit(unit: String?): String {
    return when (unit) {
        "PARTS_PER_BILLION" -> "ppb"
        "PART_PER_BILLION" -> "ppb"
        "PARTS_PER_MILLION" -> "ppm"
        "PART_PER_MILLION" -> "ppm"
        "MICROGRAMS_PER_CUBIC_METER" -> "µg/m³"
        null -> ""
        else -> unit.lowercase()
    }
}

private fun pickMainIndex(info: AirQualityInfo, useEurAqi: Boolean): AQIIndex? {
    return if (useEurAqi) {
        info.indexes.find { it.code == "fra_atmo" }
            ?: info.indexes.find { it.code != "uaqi" }
            ?: info.indexes.firstOrNull()
    } else {
        info.indexes.find { it.code == "uaqi" } ?: info.indexes.firstOrNull()
    }
}

private fun aqiSeverity(index: AQIIndex?): Float {
    val value = index?.aqi ?: return 0f
    return when (index.code) {
        "fra_atmo" -> (value / 6f).coerceIn(0f, 1f)
        "uaqi" -> ((100f - value) / 100f).coerceIn(0f, 1f)
        else -> (value / 100f).coerceIn(0f, 1f)
    }
}

fun mapToEnvironmentalUI(
    aqi: AirQualityInfo?,
    aqiForecast: AirQualityForecastResponse?,
    pollen: PollenResponse?,
    useEurAqi: Boolean = true,
    zoneId: ZoneId = ZoneId.systemDefault()
): EnvironmentalUIModel {

    fun mapAqi(info: AirQualityInfo, min: Int = 0, max: Int = 0, avg: Int = 0): AirQualityUI {
        val mainIndex = pickMainIndex(info, useEurAqi)
        val isFraAtmo = mainIndex?.code == "fra_atmo"
        val isUaqi = mainIndex?.code == "uaqi"

        val pollutants = info.pollutants?.mapNotNull { pollutant ->
            val rawValue = pollutant.concentration?.value ?: return@mapNotNull null
            val unitStr = formatPollutantUnit(pollutant.concentration.units)
            PollutantUI(
                name = pollutant.displayName,
                value = if (unitStr.isNotEmpty()) "${rawValue.toSmartString()} $unitStr" else rawValue.toSmartString(),
                code = pollutant.code,
                color = getPollutantColor(pollutant.code, rawValue, pollutant.concentration.units)
            )
        } ?: emptyList()

        val healthAdvice = mutableListOf<HealthAdviceUI>()
        info.healthRecommendations?.let { hr ->
            hr.generalPopulation?.let { healthAdvice.add(HealthAdviceUI("Général", it)) }
            hr.elderly?.let { healthAdvice.add(HealthAdviceUI("Personnes fragiles", it)) }
            hr.children?.let { healthAdvice.add(HealthAdviceUI("Enfants", it)) }
            hr.athletes?.let { healthAdvice.add(HealthAdviceUI("Sportifs", it)) }
        }

        val rawValue = mainIndex?.aqi ?: 0

        return AirQualityUI(
            value = rawValue,
            label = mainIndex?.category ?: "N/A",
            color = mainIndex?.color?.let { Color(it.red ?: 0f, it.green ?: 0f, it.blue ?: 0f) } ?: Color.Gray,
            recommendation = info.healthRecommendations?.generalPopulation,
            pollutants = pollutants,
            healthAdvice = healthAdvice,
            minAqi = min,
            maxAqi = max,
            avgAqi = avg,
            scaleMax = if (isFraAtmo) 6 else 100,
            isInvertedScale = isUaqi
        )
    }

    fun mapPollenDay(day: DailyPollenInfo?): PollenUI {
        if (day == null) {
            return PollenUI(
                grass = null,
                tree = null,
                weed = null,
                riskLevel = 0,
                riskLabel = "N/A",
                color = Color.Gray,
                plants = emptyList()
            )
        }

        fun getPollenType(code: String): PollenTypeUI? {
            val info = day.pollenTypeInfo?.find { it.code == code } ?: return null
            return PollenTypeUI(
                level = info.indexInfo?.value ?: 0,
                color = info.indexInfo?.color?.let { Color(it.red ?: 0f, it.green ?: 0f, it.blue ?: 0f) } ?: Color.Gray,
                label = info.displayName ?: code,
                description = info.healthRecommendations?.joinToString(". ")
            )
        }

        val plants = day.plantInfo?.filter { it.inSeason == true }?.map {
            val plantLabel = buildString {
                append(it.displayName ?: it.code)
                it.plantDescription?.family?.let { fam -> append(" - $fam") }
            }
            PollenPlantUI(
                name = plantLabel,
                level = it.indexInfo?.value ?: 0,
                description = it.healthRecommendations?.joinToString(". "),
                color = it.indexInfo?.color?.let { c -> Color(c.red ?: 0f, c.green ?: 0f, c.blue ?: 0f) } ?: Color.Gray,
                type = it.plantDescription?.type // ex: "TREE", "GRASS", "WEED"
            )
        } ?: emptyList()

        val maxType = day.pollenTypeInfo?.maxByOrNull { it.indexInfo?.value ?: 0 }
        return PollenUI(
            grass = getPollenType("GRASS"),
            tree = getPollenType("TREE"),
            weed = getPollenType("WEED"),
            riskLevel = maxType?.indexInfo?.value ?: 0,
            riskLabel = maxType?.indexInfo?.category ?: "Aucun",
            color = maxType?.indexInfo?.color?.let { Color(it.red ?: 0f, it.green ?: 0f, it.blue ?: 0f) } ?: Color.Gray,
            plants = plants
        )
    }

    val pollenByDate = mutableMapOf<LocalDate, DailyPollenInfo>()
    pollen?.dailyInfo?.forEach { dailyPollen ->
        runCatching {
            LocalDate.of(dailyPollen.date.year, dailyPollen.date.month, dailyPollen.date.day)
        }.getOrNull()?.let { date ->
            pollenByDate[date] = dailyPollen
        }
    }

    val aqiByDay = mutableMapOf<LocalDate, MutableList<AirQualityInfo>>()
    aqiForecast?.hourlyForecasts?.forEach { hourly ->
        runCatching {
            val date = Instant.parse(hourly.dateTime).atZone(zoneId).toLocalDate()
            aqiByDay.getOrPut(date) { mutableListOf() }.add(hourly)
        }
    }

    val allDates = buildSet {
        addAll(pollenByDate.keys)
        addAll(aqiByDay.keys)
        if (aqi != null) add(LocalDate.now(zoneId))
    }.sorted().take(5)

    val today = LocalDate.now(zoneId)
    val days = allDates.map { date ->
        val dateLabel = "${date.dayOfMonth}/${date.monthValue}"
        val dailyPollen = pollenByDate[date]
        val dayHours = aqiByDay[date].orEmpty()

        val dayAqiInfo = if (date == today && aqi != null) {
            aqi
        } else {
            // Pour uaqi (100 = excellent, 0 = très mauvais), le pire horaire est le minimum
            val sampleIsUaqi = dayHours.firstOrNull()?.let { pickMainIndex(it, useEurAqi)?.code == "uaqi" } == true
            if (sampleIsUaqi) {
                dayHours.minByOrNull { pickMainIndex(it, useEurAqi)?.aqi ?: Int.MAX_VALUE }
            } else {
                dayHours.maxByOrNull { pickMainIndex(it, useEurAqi)?.aqi ?: Int.MIN_VALUE }
            }
        }

        val dayAqiValues = dayHours.mapNotNull { info ->
            pickMainIndex(info, useEurAqi)?.aqi
        }

        val min = dayAqiValues.minOrNull() ?: 0
        val max = dayAqiValues.maxOrNull() ?: 0
        val avg = if (dayAqiValues.isNotEmpty()) dayAqiValues.average().roundToInt() else 0

        val mappedAqi = if (dayAqiInfo != null) {
            mapAqi(dayAqiInfo, min, max, avg)
        } else {
            AirQualityUI(
                value = 0,
                label = "N/A",
                color = Color.Gray,
                recommendation = null,
                pollutants = emptyList(),
                healthAdvice = emptyList(),
                minAqi = min,
                maxAqi = max,
                avgAqi = avg
            )
        }
        val mappedPollen = mapPollenDay(dailyPollen)

        val airSev = dayAqiInfo?.let { aqiSeverity(pickMainIndex(it, useEurAqi)) } ?: 0f
        val pollenSev = (mappedPollen.riskLevel / 5f).coerceIn(0f, 1f)
        val globalColor = when {
            dayAqiInfo == null && dailyPollen == null -> Color.Gray
            dayAqiInfo == null -> mappedPollen.color
            dailyPollen == null -> mappedAqi.color
            airSev >= pollenSev -> mappedAqi.color
            else -> mappedPollen.color
        }

        EnvironmentalDayUI(
            dateLabel = dateLabel,
            airQuality = mappedAqi,
            pollen = mappedPollen,
            globalColor = globalColor
        )
    }

    return EnvironmentalUIModel(days, aqi != null || aqiForecast != null || pollen != null)
}
