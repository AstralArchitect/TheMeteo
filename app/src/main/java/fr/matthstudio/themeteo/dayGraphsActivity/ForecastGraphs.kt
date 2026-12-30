/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.dayGraphsActivity

import android.graphics.Paint
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.NotInterested
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fr.matthstudio.themeteo.AppStateManager
import fr.matthstudio.themeteo.EnsembleStat
import fr.matthstudio.themeteo.LocationIdentifier
import fr.matthstudio.themeteo.R
import fr.matthstudio.themeteo.ShortTermStepUI
import fr.matthstudio.themeteo.UserSettings
import fr.matthstudio.themeteo.WeatherDataState
import fr.matthstudio.themeteo.data.MediumTermStepUI
import fr.matthstudio.themeteo.data.SynopticStepUI
import fr.matthstudio.themeteo.data.TemperatureUnit
import fr.matthstudio.themeteo.data.WindUnit
import fr.matthstudio.themeteo.forecastMainActivity.LottieWeatherIcon
import fr.matthstudio.themeteo.forecastMainActivity.SimpleWeatherWord
import fr.matthstudio.themeteo.forecastMainActivity.getLottieIconPath
import fr.matthstudio.themeteo.forecastMainActivity.weatherCodeToSimpleWord
import fr.matthstudio.themeteo.utilClasses.DailySunData
import fr.matthstudio.themeteo.utilClasses.FullSunCalculator
import fr.matthstudio.themeteo.utilClasses.UnitConverter
import fr.matthstudio.themeteo.utilClasses.roundToInt
import fr.matthstudio.themeteo.utilClasses.toPrecipString
import fr.matthstudio.themeteo.utilClasses.toSmartString
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.*

enum class GraphType {
    TEMP, A_TEMP,
    DEW_POINT, HUMIDITY,
    PRECIPITATION, PRECIPITATION_PROB, RAIN, SNOWFALL, SNOW_DEPTH,
    WIND_SPEED, WIND_GUST, PRESSURE,
    CLOUD_COVER, CLOUD_COVER_LOW, CLOUD_COVER_MID, CLOUD_COVER_HIGH,
    UV_INDEX, VISIBILITY
}

fun calculateDewPoint(temperature: Float, humidity: Int?): Float? {
    if (humidity == null || humidity <= 0 || !temperature.isFinite()) return null
    val rh = humidity.coerceIn(1, 100).toFloat()
    val a = 17.27f
    val b = 237.7f
    val alpha = ((a * temperature) / (b + temperature)) + ln(rh / 100f)
    val dp = (b * alpha) / (a - alpha)
    return if (dp.isFinite()) dp else null
}

internal fun effectiveSnowfall(
    totalPrecip: Float,
    rawSnow: Float,
    tempP50: Float,
    tempP90: Float = tempP50,
    wmoCode: Int = -1
): Float {
    if (totalPrecip <= 0f) return 0f
    val sf = rawSnow.coerceIn(0f, totalPrecip)
    if (tempP90 <= -1.0f || tempP50 <= -2.0f || wmoCode in 70..79 || wmoCode in 85..86) {
        return totalPrecip
    }
    if (tempP50 <= 0.5f && sf >= 0.80f * totalPrecip) {
        return totalPrecip
    }
    if ((totalPrecip - sf) < 0.05f && sf > 0.50f * totalPrecip) {
        return totalPrecip
    }
    if (sf < 0.05f && tempP50 > 2.5f && wmoCode !in 68..69 && wmoCode !in 83..84) {
        return 0f
    }
    return sf
}

internal fun effectiveLiquidRain(
    totalPrecip: Float,
    rawSnow: Float,
    tempP50: Float,
    tempP90: Float = tempP50,
    wmoCode: Int = -1
): Float {
    if (totalPrecip <= 0f) return 0f
    val sf = effectiveSnowfall(totalPrecip, rawSnow, tempP50, tempP90, wmoCode)
    val rawRain = (totalPrecip - sf).coerceAtLeast(0f)
    if (rawRain < 0.02f) return 0f
    if (totalPrecip in 0.10f..2.0f && sf >= 0.10f && rawRain >= 0.10f) {
        val totalTenth = (totalPrecip * 10f).roundToInt() / 10f
        val snowTenth = (sf * 10f).roundToInt() / 10f
        return (totalTenth - snowTenth).coerceAtLeast(0f)
    }
    return rawRain
}

@Composable
fun GenericGraph(
    viewModel: WeatherViewModel,
    graphType: GraphType,
    graphColor: Color,
    valueRange: ClosedFloatingPointRange<Float>? = null,
    contentWidth: Dp,
    scrollState: ScrollState = rememberScrollState()
) {
    val fullForecast by viewModel.hourlyForecast.collectAsState()
    val userSettings by viewModel.userSettings.collectAsState()
    val settings = userSettings ?: return
    var roundToInt = settings.roundToInt

    if (graphType == GraphType.PRECIPITATION || graphType == GraphType.RAIN ||
        graphType == GraphType.SNOWFALL
    )
        roundToInt = false

    GenericGraphGlobal(
        fullForecast,
        roundToInt,
        settings.temperatureUnit,
        settings.windUnit,
        graphType,
        graphColor,
        valueRange,
        scrollState,
        contentWidth = contentWidth
    )
}

private fun computeWeightedWindDirection(steps: List<ShortTermStepUI>): Float {
    if (steps.size == 1) return steps.first().windDirection
    var sumX = 0.0
    var sumY = 0.0
    var totalWeight = 0.0
    for (step in steps) {
        val weight = step.windSpeed.toDouble().coerceAtLeast(0.0)
        val rad = Math.toRadians(step.windDirection.toDouble())
        sumX += weight * cos(rad)
        sumY += weight * sin(rad)
        totalWeight += weight
    }
    if (totalWeight <= 0.0) {
        for (step in steps) {
            val rad = Math.toRadians(step.windDirection.toDouble())
            sumX += cos(rad)
            sumY += sin(rad)
        }
    }
    if (abs(sumX) < 1e-6 && abs(sumY) < 1e-6) {
        return steps.first().windDirection
    }
    val avgDeg = Math.toDegrees(atan2(sumY, sumX)).toFloat()
    return (avgDeg % 360f + 360f) % 360f
}

private fun aggregateTwoHourSteps(rawSteps: List<ShortTermStepUI>): List<ShortTermStepUI> {
    if (rawSteps.isEmpty()) return emptyList()
    val validSteps = rawSteps.filterNot { it.isMissingData }.ifEmpty { rawSteps }
    val tempMean = validSteps.map { it.temperature.toDouble() }.average()
    val appTempMean = validSteps.map { it.apparentTemperature.toDouble() }.average()
    return rawSteps.chunked(2).map { chunk ->
        val validChunk = chunk.filterNot { it.isMissingData }
        if (validChunk.isEmpty()) {
            chunk.first()
        } else if (validChunk.size == 1) {
            validChunk.first()
        } else {
            val first = validChunk.first()
            val extremeTemp = validChunk.maxByOrNull { abs(it.temperature.toDouble() - tempMean) }?.temperature ?: first.temperature
            val extremeAppTemp = validChunk.maxByOrNull { abs(it.apparentTemperature.toDouble() - appTempMean) }?.apparentTemperature ?: first.apparentTemperature
            first.copy(
                temperature = extremeTemp,
                apparentTemperature = extremeAppTemp,
                windSpeed = validChunk.maxOf { it.windSpeed },
                windGust = validChunk.maxOf { it.windGust },
                windDirection = computeWeightedWindDirection(validChunk),
                precipitation = validChunk.sumOf { it.precipitation.toDouble() }.toFloat(),
                snowfall = validChunk.sumOf { it.snowfall.toDouble() }.toFloat(),
                precipitationProbability = validChunk.mapNotNull { it.precipitationProbability }.maxOrNull(),
                humidity = validChunk.mapNotNull { it.humidity }.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
            )
        }
    }
}

@Composable
fun GenericGraphGlobal(
    fullForecast: WeatherDataState,
    roundToInt: Boolean,
    temperatureUnit: TemperatureUnit = TemperatureUnit.CELSIUS,
    windUnit: WindUnit = WindUnit.KPH,
    graphType: GraphType,
    graphColor: Color,
    valueRange: ClosedFloatingPointRange<Float>? = null,
    scrollState: ScrollState = rememberScrollState(),
    contentWidth: Dp = 1250.dp,
    contentHeight: Dp = 125.dp,
    compactHourFormat: Boolean = false,
    sparseMode: Boolean = false
) {
    val rawShortTermData = (fullForecast as? WeatherDataState.SuccessShortTermHourly)?.data
    val shortTermData = if (sparseMode && rawShortTermData != null) {
        aggregateTwoHourSteps(rawShortTermData)
    } else {
        rawShortTermData
    }
    val mediumTermData = (fullForecast as? WeatherDataState.SuccessMediumTermHourly)?.data
    if (shortTermData == null && mediumTermData == null) return

    val totalSteps = shortTermData?.size ?: mediumTermData?.size ?: 0
    if (totalSteps == 0) return

    val density = LocalDensity.current
    val userSettingsState by AppStateManager.userSettings.collectAsState()
    val isExpertMode = userSettingsState?.expertMode ?: false

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState),
    ) {
        var forecast: List<Number>
        var condForecast: List<Number>? = null
        var q90Forecast: List<Number>? = null
        val times: List<String>
        val missingMask: List<Boolean>

        val isTemperatureGraph = graphType == GraphType.TEMP || graphType == GraphType.A_TEMP || graphType == GraphType.DEW_POINT

        if (shortTermData != null) {
            times = shortTermData.map { it.time.format(DateTimeFormatter.ofPattern("HH")) + if (!compactHourFormat) "h" else "" }
            missingMask = shortTermData.map { it.isMissingData }
            forecast = when (graphType) {
                GraphType.TEMP -> shortTermData.map { UnitConverter.convertTemperature(it.temperature, temperatureUnit) }
                GraphType.A_TEMP -> shortTermData.map { UnitConverter.convertTemperature(it.apparentTemperature, temperatureUnit) }
                GraphType.DEW_POINT -> shortTermData.map { f ->
                    val dp = calculateDewPoint(f.temperature, f.humidity)
                    if (dp != null) UnitConverter.convertTemperature(dp, temperatureUnit) else Float.NaN
                }
                GraphType.PRECIPITATION_PROB -> shortTermData.map { it.precipitationProbability ?: 0 }
                GraphType.PRECIPITATION -> {
                    if (!sparseMode) {
                        condForecast = shortTermData.map { it.precipitationCond }
                        if (isExpertMode) {
                            q90Forecast = shortTermData.map { it.precipitationQ90 }
                        }
                    }
                    shortTermData.map { it.precipitation }
                }
                GraphType.RAIN -> shortTermData.map { effectiveLiquidRain(it.precipitation, it.snowfall, it.temperature, it.temperature, it.wmoCode) }
                GraphType.SNOWFALL -> shortTermData.map { effectiveSnowfall(it.precipitation, it.snowfall, it.temperature, it.temperature, it.wmoCode) }
                GraphType.WIND_SPEED -> shortTermData.map { UnitConverter.convertWind(it.windSpeed, windUnit) }
                GraphType.WIND_GUST -> shortTermData.map { UnitConverter.convertWind(it.windGust, windUnit) }
                GraphType.PRESSURE -> shortTermData.map { it.pressure }
                GraphType.HUMIDITY -> shortTermData.map { it.humidity ?: 0 }
                GraphType.CLOUD_COVER -> shortTermData.map { it.cloudCoverTotal ?: 0 }
                GraphType.CLOUD_COVER_LOW -> shortTermData.map { (it.cloudCoverLow ?: 0).toFloat() }
                GraphType.CLOUD_COVER_MID -> shortTermData.map { (it.cloudCoverMid ?: 0).toFloat() }
                GraphType.CLOUD_COVER_HIGH -> shortTermData.map { (it.cloudCoverHigh ?: 0).toFloat() }
                else -> shortTermData.map { it.temperature }
            }
        } else {
            val mediumData = mediumTermData!!
            times = mediumData.map { it.time.format(DateTimeFormatter.ofPattern("HH")) + if (!compactHourFormat) "h" else "" }
            missingMask = List(mediumData.size) { false }
            forecast = when (graphType) {
                GraphType.TEMP -> mediumData.map { UnitConverter.convertTemperature(it.tempP50, temperatureUnit) }
                GraphType.A_TEMP -> mediumData.map { UnitConverter.convertTemperature(it.apparentTempP50, temperatureUnit) }
                GraphType.DEW_POINT -> mediumData.map { f ->
                    val dp = calculateDewPoint(f.tempP50, f.humidityP50)
                    if (dp != null) UnitConverter.convertTemperature(dp, temperatureUnit) else Float.NaN
                }
                GraphType.PRECIPITATION_PROB -> mediumData.map { it.precipitationProbability.coerceAtLeast(0) }
                GraphType.PRECIPITATION -> mediumData.map { it.totalPrecipitation }
                GraphType.RAIN -> mediumData.map { effectiveLiquidRain(it.totalPrecipitation, it.snowPrecipitation, it.tempP50, it.tempP90, it.wmoCode) }
                GraphType.SNOWFALL -> mediumData.map { effectiveSnowfall(it.totalPrecipitation, it.snowPrecipitation, it.tempP50, it.tempP90, it.wmoCode) }
                GraphType.WIND_SPEED -> mediumData.map { UnitConverter.convertWind(it.windSpeedP50, windUnit) }
                GraphType.WIND_GUST -> mediumData.map { UnitConverter.convertWind(it.windGustP50, windUnit) }
                GraphType.PRESSURE -> mediumData.map { it.pressureP50 }
                GraphType.HUMIDITY -> mediumData.map { it.humidityP50 }
                GraphType.CLOUD_COVER -> mediumData.map { it.cloudCoverTotal }
                GraphType.CLOUD_COVER_LOW -> mediumData.map { 0f }
                GraphType.CLOUD_COVER_MID -> mediumData.map { 0f }
                GraphType.CLOUD_COVER_HIGH -> mediumData.map { 0f }
                else -> mediumData.map { it.tempP50 }
            }
        }

        if (forecast.isEmpty() || forecast.none { it.toDouble().isFinite() }) return@Box

        val isBarChart = graphType == GraphType.PRECIPITATION || graphType == GraphType.RAIN || graphType == GraphType.SNOWFALL

        val hasCondPrecip = condForecast != null && condForecast.indices.any { i ->
            if (missingMask[i]) return@any false
            val cv = condForecast[i].toFloat()
            val mv = forecast[i].toFloat()
            cv.isFinite() && mv.isFinite() && cv > mv + 0.02f
        }
        val isQ90DistinctList: List<Boolean> = if (isExpertMode && q90Forecast != null) {
            q90Forecast.indices.map { i ->
                if (missingMask[i]) return@map false
                val mainVal = forecast[i].toFloat()
                val condVal = if (hasCondPrecip) condForecast.getOrNull(i)?.toFloat() ?: mainVal else mainVal
                val q90Val = q90Forecast[i].toFloat()
                q90Val.isFinite() && mainVal.isFinite() && q90Val >= 0.02f && q90Val > maxOf(mainVal, condVal) + 0.02f
            }
        } else {
            emptyList()
        }
        val hasQ90Precip = isQ90DistinctList.any { it }

        val extraTopDp = (if (hasCondPrecip) 16.dp else 0.dp) + (if (hasQ90Precip) 18.dp else 0.dp)
        val effectiveHeight = if (isBarChart) contentHeight + extraTopDp else contentHeight

        val textColor: Int = AndroidColor.rgb(
            MaterialTheme.colorScheme.onBackground.red,
            MaterialTheme.colorScheme.onBackground.green,
            MaterialTheme.colorScheme.onBackground.blue
        )

        Canvas(
            modifier = Modifier
                .width(contentWidth)
                .height(effectiveHeight)
        ) {
            val xPadding = 20.dp.toPx()
            val yPaddingBottom = 28.dp.toPx()
            val yPaddingTop = (24.dp +
                (if (isBarChart && hasCondPrecip) 14.dp else 0.dp) +
                (if (isBarChart && hasQ90Precip) 16.dp else 0.dp)).toPx()

            fun plotValue(n: Number): Double {
                val raw = n.toDouble()
                if (!raw.isFinite()) return Double.NaN
                return when {
                    roundToInt -> raw.roundToInt().toDouble()
                    isTemperatureGraph -> UnitConverter.snapToHalf(raw.toFloat()).toDouble()
                    else -> raw
                }
            }

            val finitePlots = forecast.indices
                .filter { !missingMask[it] }
                .map { plotValue(forecast[it]) }
                .filter { it.isFinite() }
            var maxValue = finitePlots.maxOrNull() ?: 1.0
            if (hasCondPrecip) {
                condForecast.indices
                    .filter { !missingMask[it] }
                    .map { plotValue(condForecast[it]) }
                    .filter { it.isFinite() }
                    .maxOrNull()
                    ?.let { maxValue = maxOf(maxValue, it) }
            }
            if (hasQ90Precip && q90Forecast != null) {
                val maxDistinctQ90 = q90Forecast.indices
                    .filter { !missingMask[it] && isQ90DistinctList.getOrElse(it) { false } }
                    .mapNotNull { idx ->
                        val v = plotValue(q90Forecast[idx])
                        if (v.isFinite()) v else null
                    }
                    .maxOrNull()
                if (maxDistinctQ90 != null) {
                    maxValue = maxOf(maxValue, maxDistinctQ90)
                }
            }
            var minValue = finitePlots.minOrNull() ?: 0.0

            if (isBarChart) {
                minValue = minValue.coerceAtMost(0.0)
            }

            if (valueRange != null) {
                maxValue = maxValue.coerceAtLeast(valueRange.endInclusive.toDouble())
                minValue = minValue.coerceAtMost(valueRange.start.toDouble())
            } else if (!isBarChart && abs(maxValue - minValue) < 1e-4) {
                // Keep constant line centered vertically instead of pinned to bottom axis
                minValue -= 1.0
                maxValue += 1.0
            }

            val canvasWidth = size.width
            val xStep = (canvasWidth - 2 * xPadding) / (totalSteps - 1).coerceAtLeast(1)
            val yScale = (size.height - (yPaddingBottom + yPaddingTop)) / (maxValue - minValue).coerceAtLeast(1.0)

            val mainBarTextPx = 17.dp.toPx()
            val condTextPx = 15.dp.toPx()
            val q90TextPx = 13.dp.toPx()
            val lineValueTextPx = 17.dp.toPx()
            val timeTextPx = 17.dp.toPx()
            val timeBaselineY = size.height - 6.dp.toPx()

            if (isBarChart) {
                val yZero = (size.height - yPaddingBottom - ((0.0 - minValue) * yScale)).toFloat()
                val barWidth = (xStep * 0.75f).coerceIn(6.dp.toPx(), 36.dp.toPx())
                val barRadius = CornerRadius(barWidth * 0.15f, barWidth * 0.15f)
                val zeroStubHeight = 1.5.dp.toPx()
                val minBarHeight = 2.5.dp.toPx()
                val labelOffset = 4.dp.toPx()
                val condGap = 14.dp.toPx()
                val q90Gap = 12.5.dp.toPx()
                val topFloorY = q90TextPx + 2.dp.toPx()
                val cutoutPad = 3.dp.toPx()

                data class BarLabelSpec(
                    val text: String,
                    val x: Float,
                    val y: Float,
                    val paint: Paint
                )

                val mainPaintNormal = Paint().apply {
                    textAlign = Paint.Align.CENTER
                    textSize = mainBarTextPx
                    color = textColor
                    isAntiAlias = true
                }
                val mainPaintBold = Paint().apply {
                    textAlign = Paint.Align.CENTER
                    textSize = mainBarTextPx
                    color = textColor
                    isFakeBoldText = true
                    isAntiAlias = true
                }
                val condPaint = Paint().apply {
                    textAlign = Paint.Align.CENTER
                    textSize = condTextPx
                    color = textColor
                    alpha = (255 * 0.80f).toInt()
                    isAntiAlias = true
                }
                val q90Paint = Paint().apply {
                    textAlign = Paint.Align.CENTER
                    textSize = q90TextPx
                    color = textColor
                    alpha = (255 * 0.75f).toInt()
                    isAntiAlias = true
                }
                val timePaint = Paint().apply {
                    textAlign = Paint.Align.CENTER
                    textSize = timeTextPx
                    color = textColor
                    isAntiAlias = true
                }

                val labelsToDraw = mutableListOf<BarLabelSpec>()
                val labelCutoutsPath = Path()

                fun addLabelWithCutout(text: String, x: Float, y: Float, paint: Paint) {
                    labelsToDraw.add(BarLabelSpec(text, x, y, paint))
                    val halfW = paint.measureText(text) / 2f
                    val fm = paint.fontMetrics
                    labelCutoutsPath.addRect(
                        Rect(
                            left = x - halfW - cutoutPad,
                            top = y + fm.ascent - cutoutPad,
                            right = x + halfW + cutoutPad,
                            bottom = y + fm.descent + cutoutPad
                        )
                    )
                }

                // Ligne de base horizontale positionnée selon l'intervalle (yZero)
                drawLine(
                    color = graphColor.copy(alpha = 0.25f),
                    start = Offset(xPadding - barWidth / 2f, yZero),
                    end = Offset(xPadding + (forecast.size - 1) * xStep + barWidth / 2f, yZero),
                    strokeWidth = 1.dp.toPx()
                )

                // 1 & 2. Barres (conditionnelle puis nominale) + précalcul des étiquettes et cutouts
                val q90Dots = mutableListOf<Offset>()
                val q90Path = Path()
                var inQ90Segment = false

                forecast.forEachIndexed { i, mainPoint ->
                    val x = xPadding + (i * xStep)
                    if (missingMask[i]) {
                        inQ90Segment = false
                        drawRect(
                            color = Color.Gray.copy(alpha = 0.12f),
                            topLeft = Offset(x - xStep / 2f, 0f),
                            size = Size(xStep, size.height - yPaddingBottom + 10f)
                        )
                        drawContext.canvas.nativeCanvas.drawText(
                            "--",
                            x,
                            yZero - 12f,
                            Paint().apply {
                                textAlign = Paint.Align.CENTER
                                textSize = lineValueTextPx
                                color = textColor
                                alpha = (255 * 0.50f).toInt()
                                isAntiAlias = true
                            }
                        )
                        return@forEachIndexed
                    }
                    val mainVal = mainPoint.toFloat()
                    val mainValDouble = if (roundToInt) mainPoint.toDouble().roundToInt().toDouble() else mainPoint.toDouble()
                    val yMain = (size.height - yPaddingBottom - ((mainValDouble - minValue) * yScale)).toFloat()

                    val condPoint = condForecast?.getOrNull(i)
                    val condVal = condPoint?.toFloat() ?: mainVal
                    val condValDouble = condPoint?.let { if (roundToInt) it.toDouble().roundToInt().toDouble() else it.toDouble() } ?: mainValDouble
                    val yCond = (size.height - yPaddingBottom - ((condValDouble - minValue) * yScale)).toFloat()

                    val q90Point = q90Forecast?.getOrNull(i)
                    val q90Val = q90Point?.toFloat() ?: 0f
                    val q90ValDouble = q90Point?.let { if (roundToInt) it.toDouble().roundToInt().toDouble() else it.toDouble() } ?: 0.0
                    val yQ90 = (size.height - yPaddingBottom - ((q90ValDouble - minValue) * yScale)).toFloat()

                    val hasMainBar = mainVal >= 0.02f
                    val hasCondBar = hasCondPrecip && condVal > mainVal + 0.02f && condVal >= 0.02f
                    val isQ90Distinct = isQ90DistinctList.getOrElse(i) { false } && q90Point != null

                    if (hasCondBar) {
                        val condBarHeight = (yZero - yCond).coerceAtLeast(minBarHeight)
                        val condBarTop = yZero - condBarHeight
                        drawRoundRect(
                            color = graphColor.copy(alpha = 0.28f),
                            topLeft = Offset(x - barWidth / 2f, condBarTop),
                            size = Size(barWidth, condBarHeight),
                            cornerRadius = barRadius
                        )
                        drawRoundRect(
                            color = graphColor.copy(alpha = 0.75f),
                            topLeft = Offset(x - barWidth / 2f, condBarTop),
                            size = Size(barWidth, condBarHeight),
                            cornerRadius = barRadius,
                            style = Stroke(
                                width = 1.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx()), 0f)
                            )
                        )
                    }

                    if (hasMainBar) {
                        val mainBarHeight = (yZero - yMain).coerceAtLeast(minBarHeight)
                        val mainBarTop = yZero - mainBarHeight
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    graphColor,
                                    graphColor.copy(alpha = 0.80f)
                                ),
                                startY = mainBarTop,
                                endY = yZero
                            ),
                            topLeft = Offset(x - barWidth / 2f, mainBarTop),
                            size = Size(barWidth, mainBarHeight),
                            cornerRadius = barRadius
                        )
                    } else {
                        drawRoundRect(
                            color = graphColor.copy(alpha = 0.65f),
                            topLeft = Offset(x - barWidth / 2f, yZero - zeroStubHeight / 2f),
                            size = Size(barWidth, zeroStubHeight),
                            cornerRadius = CornerRadius(zeroStubHeight / 2f, zeroStubHeight / 2f)
                        )
                    }

                    val mainBarTop = if (hasMainBar) yZero - (yZero - yMain).coerceAtLeast(minBarHeight) else yZero
                    val mainTextY = (if (hasMainBar) mainBarTop - labelOffset else yZero - labelOffset).coerceAtLeast(topFloorY)
                    val mainText = if (hasMainBar) {
                        if (roundToInt) mainPoint.toDouble().roundToInt().toString() else mainPoint.toPrecipString()
                    } else {
                        "0"
                    }
                    addLabelWithCutout(mainText, x, mainTextY, if (hasMainBar) mainPaintBold else mainPaintNormal)

                    var condTextY: Float? = null
                    if (hasCondBar && condPoint != null) {
                        val condBarTop = yZero - (yZero - yCond).coerceAtLeast(minBarHeight)
                        val naturalCondY = condBarTop - labelOffset
                        val adaptedCondY = naturalCondY.coerceAtMost(mainTextY - condGap).coerceAtLeast(topFloorY)
                        condTextY = adaptedCondY
                        val condText = if (roundToInt) condPoint.toDouble().roundToInt().toString() else condPoint.toPrecipString()
                        addLabelWithCutout(condText, x, adaptedCondY, condPaint)
                    }

                    if (isQ90Distinct) {
                        if (!inQ90Segment) {
                            q90Path.moveTo(x, yQ90)
                            inQ90Segment = true
                        } else {
                            q90Path.lineTo(x, yQ90)
                        }
                        q90Dots.add(Offset(x, yQ90))

                        val naturalQ90Y = yQ90 - labelOffset
                        val lowerBoundY = condTextY ?: mainTextY
                        val adaptedQ90Y = naturalQ90Y.coerceAtMost(lowerBoundY - q90Gap).coerceAtLeast(topFloorY)
                        val q90Text = if (roundToInt) q90Point.toDouble().roundToInt().toString() else q90Point.toPrecipString()
                        addLabelWithCutout(q90Text, x, adaptedQ90Y, q90Paint)
                    } else {
                        inQ90Segment = false
                    }
                }

                // 3. Courbe pointillée Q90 masquée sous les étiquettes (Mode Expert)
                if (hasQ90Precip) {
                    val q90Color = graphColor.copy(alpha = 0.90f)
                    clipPath(labelCutoutsPath, clipOp = ClipOp.Difference) {
                        drawPath(
                            path = q90Path,
                            color = q90Color,
                            style = Stroke(
                                width = 1.3.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()), 0f)
                            )
                        )
                    }
                    val dotRadius = 2.dp.toPx()
                    q90Dots.forEach { pt ->
                        drawCircle(q90Color, radius = dotRadius, center = pt)
                    }
                }

                // 4. Étiquettes de valeurs puis heures en bas
                val nativeCanvas = drawContext.canvas.nativeCanvas
                labelsToDraw.forEach { spec ->
                    nativeCanvas.drawText(spec.text, spec.x, spec.y, spec.paint)
                }
                forecast.indices.forEach { i ->
                    val x = xPadding + (i * xStep)
                    nativeCanvas.drawText(times[i], x, timeBaselineY, timePaint)
                }
            } else {
                val linePath = Path()
                val gradientPath = Path()
                val dotPoints = mutableListOf<Triple<Int, Float, Float>>()

                var inSegment = false
                var lastValidX = xPadding
                forecast.forEachIndexed { i, point ->
                    val valDouble = plotValue(point)
                    if (missingMask[i] || !valDouble.isFinite()) {
                        inSegment = false
                        return@forEachIndexed
                    }
                    val x = xPadding + (i * xStep)
                    val y = (size.height - yPaddingBottom - ((valDouble - minValue) * yScale)).toFloat()
                    if (!inSegment) {
                        linePath.moveTo(x, y)
                        gradientPath.moveTo(x, size.height)
                        gradientPath.lineTo(x, y)
                        inSegment = true
                    } else {
                        linePath.lineTo(x, y)
                        gradientPath.lineTo(x, y)
                    }
                    lastValidX = x
                    dotPoints.add(Triple(i, x, y))
                }

                if (dotPoints.isNotEmpty()) {
                    gradientPath.lineTo(lastValidX, size.height)
                    gradientPath.close()

                    drawPath(
                        path = gradientPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                graphColor.copy(alpha = 0.35f),
                                graphColor.copy(alpha = 0.0f)
                            ),
                            startY = 0f,
                            endY = size.height
                        )
                    )

                    // Courbe principale (ligne continue)
                    drawPath(linePath, graphColor, style = Stroke(width = 2.6.dp.toPx()))
                }

                val valuePaint = Paint().apply {
                    textAlign = Paint.Align.CENTER
                    textSize = lineValueTextPx
                    color = textColor
                    isAntiAlias = true
                }
                val timePaint = Paint().apply {
                    textAlign = Paint.Align.CENTER
                    textSize = timeTextPx
                    color = textColor
                    isAntiAlias = true
                }
                val dotRadius = 2.5.dp.toPx()
                val valueOffset = 6.dp.toPx()
                val valueTopFloor = lineValueTextPx + 2.dp.toPx()
                val midMissingY = (yPaddingTop + (size.height - yPaddingBottom)) / 2f

                forecast.forEachIndexed { i, mainPoint ->
                    val x = xPadding + (i * xStep)
                    val mainValDouble = plotValue(mainPoint)
                    if (missingMask[i]) {
                        drawRect(
                            color = Color.Gray.copy(alpha = 0.12f),
                            topLeft = Offset(x - xStep / 2f, 0f),
                            size = Size(xStep, size.height - yPaddingBottom + 10f)
                        )
                        drawContext.canvas.nativeCanvas.drawText(
                            "--",
                            x,
                            midMissingY,
                            Paint().apply {
                                textAlign = Paint.Align.CENTER
                                textSize = lineValueTextPx
                                color = textColor
                                alpha = (255 * 0.50f).toInt()
                                isAntiAlias = true
                            }
                        )
                    } else if (mainValDouble.isFinite()) {
                        val yMain = (size.height - yPaddingBottom - ((mainValDouble - minValue) * yScale)).toFloat()

                        drawCircle(Color.White, radius = dotRadius, center = Offset(x, yMain))

                        val label = when {
                            roundToInt -> mainValDouble.roundToInt().let { if (it == 0) 0 else it }.toString()
                            isTemperatureGraph -> UnitConverter.formatHalfStepValue(mainPoint.toFloat())
                            else -> mainPoint.toSmartString()
                        }
                        drawContext.canvas.nativeCanvas.drawText(
                            label,
                            x,
                            (yMain - valueOffset).coerceAtLeast(valueTopFloor),
                            valuePaint
                        )
                    }

                    drawContext.canvas.nativeCanvas.drawText(
                        times[i],
                        x,
                        timeBaselineY,
                        timePaint
                    )
                }
            }
        }
    }

    if (graphType == GraphType.WIND_SPEED && shortTermData != null) {
        WindVectors(shortTermData, windUnit, scrollState, contentWidth, false, totalSteps, roundToInt)
    }
}

@Composable
fun BackgroundGrid(
    forecast: WeatherDataState,
    modifier: Modifier = Modifier,
    contentWidth: Dp
) {
    val times: List<LocalDateTime>? = when (forecast) {
        is WeatherDataState.SuccessShortTermHourly -> forecast.data.map { it.time }
        is WeatherDataState.SuccessMediumTermHourly -> forecast.data.map { it.time }
        is WeatherDataState.SuccessLongTermDaily -> forecast.data.firstOrNull()?.scenarios?.firstOrNull()?.steps?.map { it.time }
        else -> null
    }
    if (times.isNullOrEmpty()) return

    val itemCount = times.size
    val density = LocalDensity.current
    val xPadding = with(density) { 20.dp.toPx() }
    val textColor = MaterialTheme.colorScheme.onBackground

    Canvas(
        modifier = modifier
            .width(contentWidth)
            .fillMaxHeight()
    ) {
        val xStep = (size.width - 2 * xPadding) / (itemCount - 1).coerceAtLeast(1)
        val gridColor = Color.Gray.copy(alpha = 0.3f)
        val daySeparatorColor = Color.Gray.copy(alpha = 0.7f)

        times.forEachIndexed { i, time ->
            val drawX = xPadding + (i * xStep)

            if (i < itemCount - 1) {
                val midX = drawX + xStep / 2
                drawLine(
                    color = gridColor,
                    start = Offset(midX, 0f),
                    end = Offset(midX, size.height),
                    strokeWidth = 2f
                )
            }

            if (i > 0 && time.toLocalDate() != times[i - 1].toLocalDate()) {
                val separatorX = drawX - xStep / 2
                drawLine(
                    color = daySeparatorColor,
                    start = Offset(separatorX, 0f),
                    end = Offset(separatorX, size.height),
                    strokeWidth = 4f
                )

                val dayLabel = time.format(DateTimeFormatter.ofPattern("EEE d MMM"))
                drawContext.canvas.nativeCanvas.drawText(
                    dayLabel,
                    drawX + 10f,
                    40f,
                    Paint().apply {
                        textAlign = Paint.Align.LEFT
                        textSize = 35f
                        color = AndroidColor.rgb(
                            (textColor.red * 255).toInt(),
                            (textColor.green * 255).toInt(),
                            (textColor.blue * 255).toInt()
                        )
                        isFakeBoldText = true
                    }
                )
            }
        }
    }
}

@Composable
fun WindVectors(
    hourlyData: List<ShortTermStepUI>,
    windUnit: WindUnit = WindUnit.KPH,
    scrollState: ScrollState = rememberScrollState(),
    contentWidth: Dp = 1250.dp,
    sparseMode: Boolean = false,
    originalSize: Int = 24,
    roundToInt: Boolean = false
) {
    val density = LocalDensity.current
    val xPaddingDp = 20.dp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState),
    ) {
        Box(modifier = Modifier.width(contentWidth)) {
            if (hourlyData.isNotEmpty()) {
                val canvasWidthPx = with(density) { contentWidth.toPx() }
                val xPaddingPx = with(density) { xPaddingDp.toPx() }
                val xStepPx = (canvasWidthPx - 2 * xPaddingPx) / (originalSize - 1).coerceAtLeast(1)

                hourlyData.forEachIndexed { i, allVarsReading ->
                    val xPosPx = xPaddingPx + (i * (if(sparseMode) 2 else 1) * xStepPx)
                    val xPosDp = with(density) { xPosPx.toDp() }

                    Column(
                        modifier = Modifier
                            .offset(x = xPosDp - 20.dp)
                            .width(40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (allVarsReading.isMissingData) {
                            Text(
                                text = "--",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                                modifier = Modifier.padding(bottom = 1.dp)
                            )
                            Spacer(modifier = Modifier.size(24.dp))
                        } else {
                            val windGusts = allVarsReading.windGust
                            val convertedGust = UnitConverter.convertWind(windGusts, windUnit)
                            Text(
                                text = if (roundToInt) {
                                    if (convertedGust.isFinite()) convertedGust.roundToInt().let { if (it == 0) 0 else it }.toString() else "--"
                                } else {
                                    UnitConverter.formatValue(convertedGust)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.padding(bottom = 1.dp)
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier
                                    .size(24.dp)
                                    .rotate(
                                        allVarsReading.windDirection + 90f
                                    )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WeatherIconGraphGlobal(
    modifier: Modifier = Modifier,
    forecast: WeatherDataState,
    scrollState: ScrollState = rememberScrollState(),
    userSettings: UserSettings,
    isBatterySaverActive: Boolean,
    contentWidth: Dp = 1250.dp,
    iconSize: Dp? = null,
    showPairsOnly: Boolean = false
) {
    val animated = userSettings.enableAnimatedIcons && !isBatterySaverActive
    val rawHourlyList: List<Triple<LocalDateTime, Int, Boolean>>? = when (forecast) {
        is WeatherDataState.SuccessShortTermHourly -> forecast.data.map { Triple(it.time, it.wmoCode, it.isMissingData) }
        is WeatherDataState.SuccessMediumTermHourly -> forecast.data.map { Triple(it.time, it.wmoCode, it.wmoCode < 0) }
        else -> null
    }
    val hourlyList = if (showPairsOnly && rawHourlyList != null) {
        rawHourlyList.filterIndexed { index, _ -> index % 2 == 0 }
    } else {
        rawHourlyList
    }
    val sunData by AppStateManager.sunData.collectAsState()
    val selectedLocation by AppStateManager.selectedLocation.collectAsState()
    val currentGpsPosition by AppStateManager.currentGpsPosition.collectAsState()
    val fallbackSunCalculator = remember(selectedLocation, currentGpsPosition, sunData?.zoneId) {
        val coords = when (val loc = selectedLocation) {
            is LocationIdentifier.Saved -> Pair(loc.location.latitude, loc.location.longitude)
            is LocationIdentifier.CurrentUserLocation -> currentGpsPosition?.let { Pair(it.latitude, it.longitude) }
        }
        coords?.let { (lat, lon) ->
            val zoneId = fr.matthstudio.themeteo.TheMeteo.instance.container.weatherParser
                .resolveLocationZoneIdCached(lat, lon)
                ?: sunData?.zoneId
                ?: ZoneId.systemDefault()
            FullSunCalculator(lat, lon, zoneId)
        }
    }

    if (hourlyList.isNullOrEmpty()) return

    val density = LocalDensity.current
    val xPaddingPx = with(density) { 20.dp.toPx() }
    val canvasWidthPx = with(density) { contentWidth.toPx() }
    val xStepPx = (canvasWidthPx - 2 * xPaddingPx) / (hourlyList.size - 1).coerceAtLeast(1)
    val xStepDp = with(density) { xStepPx.toDp() }
    val resolvedIconSize: Dp = iconSize ?: xStepDp.coerceIn(40.dp, 68.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState),
    ) {
        Box(modifier = Modifier.width(contentWidth).height(resolvedIconSize)) {
            val fallbackDailySunMap = mutableMapOf<LocalDate, DailySunData>()

            for ((i, step) in hourlyList.withIndex()) {
                val stepTime = step.first
                val wmoCode = step.second
                val isMissing = step.third
                val xPosPx = xPaddingPx + (i * xStepPx)
                val xPosDp = with(density) { xPosPx.toDp() }

                val weatherWord = if (isMissing) null else weatherCodeToSimpleWord(wmoCode)

                val stepDate = stepTime.toLocalDate()
                val dailySun = fallbackSunCalculator?.let { calc ->
                    fallbackDailySunMap.getOrPut(stepDate) { calc.getDailySunData(stepDate) }
                } ?: sunData?.dailyData?.find { it.date == stepDate }
                val isNightStep = when {
                    dailySun == null -> stepTime.hour !in 7..<21
                    dailySun.isPolarDay -> false
                    dailySun.isPolarNight -> true
                    else -> stepTime.isBefore(dailySun.sunrise) || stepTime.isAfter(dailySun.sunset)
                }

                Box(
                    modifier = Modifier
                        .offset(x = xPosDp - (resolvedIconSize / 2))
                        .size(resolvedIconSize),
                    contentAlignment = Alignment.Center
                ) {
                    if (weatherWord != null) {
                        LottieWeatherIcon(
                            iconPath = getLottieIconPath(weatherWord, isNightStep, isSystemInDarkTheme()),
                            animate = animated,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.NotInterested,
                            contentDescription = stringResource(R.string.data_unavailable),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun WeatherIconGraph(
    modifier: Modifier = Modifier,
    viewModel: WeatherViewModel,
    scrollState: ScrollState = rememberScrollState(),
    contentWidth: Dp = 1250.dp,
    iconSize: Dp? = null
) {
    val forecast by viewModel.hourlyForecast.collectAsState()
    val userSettings by viewModel.userSettings.collectAsState()
    val settings = userSettings ?: return
    val isBatterySaverActive by AppStateManager.isBatterySaverActive.collectAsState()

    WeatherIconGraphGlobal(
        modifier = modifier,
        forecast = forecast,
        scrollState = scrollState,
        userSettings = settings,
        isBatterySaverActive = isBatterySaverActive,
        contentWidth = contentWidth,
        iconSize = iconSize,
        showPairsOnly = false,
    )
}

@Composable
fun MediumTermTripleLineGraph(
    steps: List<MediumTermStepUI>,
    valueExtractorP10: (MediumTermStepUI) -> Float,
    valueExtractorP50: (MediumTermStepUI) -> Float,
    valueExtractorP90: (MediumTermStepUI) -> Float,
    mainColor: Color = Color(0xFFFFCA28),
    valueRange: ClosedFloatingPointRange<Float>? = null,
    scrollState: ScrollState = rememberScrollState(),
    contentWidth: Dp = 1250.dp,
    contentHeight: Dp = 140.dp,
    isTemperature: Boolean = false
) {
    val density = LocalDensity.current
    val isDark = isSystemInDarkTheme()
    val userSettingsState by AppStateManager.userSettings.collectAsState()
    val isExpertMode = userSettingsState?.expertMode ?: false

    val textColor: Int = AndroidColor.rgb(
        MaterialTheme.colorScheme.onBackground.red,
        MaterialTheme.colorScheme.onBackground.green,
        MaterialTheme.colorScheme.onBackground.blue
    )

    val p10s = steps.map { valueExtractorP10(it) }
    val p50s = steps.map { valueExtractorP50(it) }
    val p90s = steps.map { valueExtractorP90(it) }

    val max = (if (isExpertMode) p90s.maxOrNull() else p50s.maxOrNull()) ?: 0f

    val minVal = valueRange?.start ?: (if (isExpertMode) p10s.minOrNull() else p50s.minOrNull()) ?: 0f
    val maxVal = if (valueRange != null) max(valueRange.endInclusive, max) else max
    val range = (maxVal - minVal).coerceAtLeast(1.5f)

    val effectiveHeight = if (isExpertMode && contentHeight < 168.dp) 168.dp else contentHeight

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
    ) {
        Canvas(
            modifier = Modifier
                .width(contentWidth)
                .height(effectiveHeight)
        ) {
            val xPadding = 20.dp.toPx()
            val yPaddingTop = (if (isExpertMode) 46.dp else 26.dp).toPx()
            val yPaddingBottom = (if (isExpertMode) 44.dp else 28.dp).toPx()
            val xStep = (size.width - 2 * xPadding) / (steps.size - 1).coerceAtLeast(1)
            val yScale = (size.height - (yPaddingTop + yPaddingBottom)) / range

            fun getY(value: Float): Float {
                return size.height - yPaddingBottom - ((value - minVal) * yScale)
            }

            val p90Path = Path()
            val p50Path = Path()
            val p10Path = Path()

            steps.forEachIndexed { i, _ ->
                val x = xPadding + i * xStep
                val y10 = getY(p10s[i])
                val y50 = getY(p50s[i])
                val y90 = getY(p90s[i])

                if (i == 0) {
                    p90Path.moveTo(x, y90)
                    p50Path.moveTo(x, y50)
                    p10Path.moveTo(x, y10)
                } else {
                    p90Path.lineTo(x, y90)
                    p50Path.lineTo(x, y50)
                    p10Path.lineTo(x, y10)
                }
            }

            if (isExpertMode) {
                val bandPath = Path().apply {
                    addPath(p90Path)
                    for (i in steps.indices.reversed()) {
                        val x = xPadding + i * xStep
                        val y10 = getY(p10s[i])
                        lineTo(x, y10)
                    }
                    close()
                }

                drawPath(
                    path = bandPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(mainColor.copy(alpha = if (isDark) 0.30f else 0.20f), mainColor.copy(alpha = 0.03f))
                    )
                )
            }

            val p50Color = mainColor
            val p90Color = mainColor.copy(alpha = 0.85f)
            val p10Color = mainColor.copy(alpha = 0.65f)
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()), 0f)

            if (isExpertMode) {
                drawPath(
                    path = p90Path,
                    color = p90Color,
                    style = Stroke(
                        width = 1.3.dp.toPx(),
                        pathEffect = dashEffect
                    )
                )
            }

            drawPath(
                path = p50Path,
                color = p50Color,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )

            if (isExpertMode) {
                drawPath(
                    path = p10Path,
                    color = p10Color,
                    style = Stroke(
                        width = 1.3.dp.toPx(),
                        pathEffect = dashEffect
                    )
                )
            }

            val p50TextPx = 17.dp.toPx()
            val sideTextPx = 13.dp.toPx()
            val dateTextPx = 17.dp.toPx()
            val y90Offset = 6.dp.toPx()
            val y50Offset = 6.dp.toPx()
            val labelVerticalPad = 4.dp.toPx()
            val timeBaselineY = size.height - 6.dp.toPx()
            val dotRadiusP50 = 2.5.dp.toPx()
            val dotRadiusSide = 1.8.dp.toPx()

            drawIntoCanvas { canvas ->
                val p50Paint = Paint().apply {
                    textAlign = Paint.Align.CENTER
                    textSize = p50TextPx
                    color = textColor
                    isAntiAlias = true
                }

                val p90Paint = Paint().apply {
                    textSize = sideTextPx
                    color = textColor
                    textAlign = Paint.Align.CENTER
                    isAntiAlias = true
                }

                val p10Paint = Paint().apply {
                    textSize = sideTextPx
                    color = textColor
                    textAlign = Paint.Align.CENTER
                    isAntiAlias = true
                }

                val datePaint = Paint().apply {
                    textSize = dateTextPx
                    color = textColor
                    textAlign = Paint.Align.CENTER
                    isAntiAlias = true
                }

                val numericSample = "-0123456789.,"
                val p90Bounds = android.graphics.Rect().also { p90Paint.getTextBounds(numericSample, 0, numericSample.length, it) }
                val p50Bounds = android.graphics.Rect().also { p50Paint.getTextBounds(numericSample, 0, numericSample.length, it) }
                val p10Bounds = android.graphics.Rect().also { p10Paint.getTextBounds(numericSample, 0, numericSample.length, it) }
                val dateBounds = android.graphics.Rect().also { datePaint.getTextBounds("00h", 0, 3, it) }

                val p90Ascent = max(-p90Bounds.top, 0).toFloat()
                val p90Descent = max(p90Bounds.bottom, 0).toFloat()
                val p50Ascent = max(-p50Bounds.top, 0).toFloat()
                val p50Descent = max(p50Bounds.bottom, 0).toFloat()
                val p10Ascent = max(-p10Bounds.top, 0).toFloat()
                val dateAscent = max(-dateBounds.top, 0).toFloat()

                val minGap50Above90 = p50Descent + p90Ascent + 1.5.dp.toPx()
                val minGap90To10 = p90Descent + p10Ascent + labelVerticalPad
                val y10Offset = p10Ascent + 5.dp.toPx()

                val p50TopFloor = p50Ascent + 2.dp.toPx()
                val bottomCeiling = (timeBaselineY - dateAscent - 5.dp.toPx()).coerceAtLeast(
                    p50TopFloor + minGap50Above90 + minGap90To10
                )

                val roundToInt = userSettingsState?.roundToInt ?: true
                fun formatPoint(v: Float): String = when {
                    roundToInt -> v.roundToInt().let { if (it == 0) 0 else it }.toString()
                    isTemperature -> UnitConverter.formatHalfStepValue(v)
                    else -> v.toSmartString()
                }

                steps.forEachIndexed { i, step ->
                    val x = xPadding + i * xStep
                    val y10 = getY(p10s[i])
                    val y50 = getY(p50s[i])
                    val y90 = getY(p90s[i])

                    if (isExpertMode) {
                        drawCircle(p90Color, radius = dotRadiusSide, center = Offset(x, y90))
                    }
                    drawCircle(if (isDark) Color.White else p50Color, radius = dotRadiusP50, center = Offset(x, y50))
                    if (isExpertMode) {
                        drawCircle(p10Color, radius = dotRadiusSide, center = Offset(x, y10))
                    }

                    if (isExpertMode) {
                        // Comme avant 1da989b : P90 près de sa courbe, P50 toujours au-dessus de P90, P10 en dessous
                        var y90Text = y90 - y90Offset
                        var y50Text = minOf(y50 - y50Offset, y90Text - minGap50Above90)
                        var y10Text = maxOf(y10 + y10Offset, y90Text + minGap90To10)

                        // Passe haut -> bas : évite tout dépassement en haut et tout chevauchement
                        if (y50Text < p50TopFloor) {
                            y50Text = p50TopFloor
                        }
                        if (y90Text < y50Text + minGap50Above90) {
                            y90Text = y50Text + minGap50Above90
                        }
                        if (y10Text < y90Text + minGap90To10) {
                            y10Text = y90Text + minGap90To10
                        }

                        // Passe bas -> haut : évite tout chevauchement avec l'heure en bas
                        if (y10Text > bottomCeiling) {
                            y10Text = bottomCeiling
                        }
                        if (y90Text > y10Text - minGap90To10) {
                            y90Text = y10Text - minGap90To10
                        }
                        if (y50Text > y90Text - minGap50Above90) {
                            y50Text = y90Text - minGap50Above90
                        }

                        canvas.nativeCanvas.drawText(formatPoint(p90s[i]), x, y90Text, p90Paint)
                        canvas.nativeCanvas.drawText(formatPoint(p50s[i]), x, y50Text, p50Paint)
                        canvas.nativeCanvas.drawText(formatPoint(p10s[i]), x, y10Text, p10Paint)
                    } else {
                        val y50Text = (y50 - y50Offset).coerceAtLeast(p50TopFloor)
                        canvas.nativeCanvas.drawText(formatPoint(p50s[i]), x, y50Text, p50Paint)
                    }

                    val timeLabel = step.time.format(DateTimeFormatter.ofPattern("HH'h'"))
                    canvas.nativeCanvas.drawText(
                        timeLabel,
                        x,
                        timeBaselineY,
                        datePaint
                    )
                }
            }
        }
    }
}


