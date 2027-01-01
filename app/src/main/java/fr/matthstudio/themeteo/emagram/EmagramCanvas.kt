/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.emagram

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.matthstudio.themeteo.data.TemperatureUnit
import fr.matthstudio.themeteo.data.WindUnit
import fr.matthstudio.themeteo.utilClasses.UnitConverter
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Palette adaptative dérivée directement du `ColorScheme` Material 3 actif de TheMeteo
 * (compatible thèmes Clair / Sombre, Météo, Système et Fixe).
 */
data class EmagramChartPalette(
    val isDark: Boolean,
    val plotBgTop: Color,
    val plotBgBottom: Color,
    val plotBorder: Color,
    val gridLine: Color,
    val gridMajorLine: Color,
    val dryGridColor: Color,
    val moistGridColor: Color,
    val mixingGridColor: Color,
    val cloudStripBg: Color,
    val cloudBarColor: Color,
    val cloudLayerOverlay: Color,
    val cloudLabelDark: Color,
    val cloudLabelLight: Color,
    val terrainFill: Color,
    val terrainHatch: Color,
    val terrainStroke: Color,
    val terrainText: Color,
    val positionColor: Color,
    val tempSimpleCold: Color,
    val tempSimpleWarm: Color,
    val tempSimpleHot: Color,
    val tempExpert: Color,
    val dewPoint: Color,
    val isoZero: Color,
    val lclColor: Color,
    val parcelColor: Color,
    val capeFill: Color,
    val cinFill: Color,
    val cursorDryLine: Color,
    val cursorMixLine: Color,
    val cursorMoistLine: Color,
    val simOffsetAccent: Color,
    val pillBg: Color,
    val pillText: Color,
    val pillSubText: Color,
    val labelBg: Color,
    val axisText: Color,
    val axisSubText: Color,
    val barbColor: Color,
    val hodoBg: Color
) {
    companion object {
        fun fromColorScheme(scheme: ColorScheme): EmagramChartPalette {
            val isDark = scheme.background.luminance() < 0.5f
            return if (isDark) {
                EmagramChartPalette(
                    isDark = true,
                    plotBgTop = Color(0xFF0E131B),
                    plotBgBottom = scheme.surfaceContainerLowest.copy(alpha = 0.96f),
                    plotBorder = scheme.outlineVariant.copy(alpha = 0.55f),
                    gridLine = Color(0xFFFFFFFF).copy(alpha = 0.06f),
                    gridMajorLine = Color(0xFFFFFFFF).copy(alpha = 0.12f),
                    dryGridColor = Color(0xFF4ADE80).copy(alpha = 0.14f),
                    moistGridColor = Color(0xFF2DD4BF).copy(alpha = 0.15f),
                    mixingGridColor = Color(0xFFC084FC).copy(alpha = 0.14f),
                    cloudStripBg = Color.White.copy(alpha = 0.04f),
                    cloudBarColor = Color(0xFFD8E4F2),
                    cloudLayerOverlay = Color.White,
                    cloudLabelDark = Color(0xFF0B1220),
                    cloudLabelLight = Color(0xFFE3ECFA),
                    terrainFill = Color(0xFF1D222B),
                    terrainHatch = Color(0xFF444A57),
                    terrainStroke = Color(0xFF9AA3B2),
                    terrainText = Color(0xFFD5DCE8),
                    positionColor = Color(0xFF4ADE80),
                    tempSimpleCold = Color(0xFF64B5F6),
                    tempSimpleWarm = Color(0xFFFFD54F),
                    tempSimpleHot = Color(0xFFFF7043),
                    tempExpert = Color(0xFFEF5350),
                    dewPoint = Color(0xFF26C6DA),
                    isoZero = scheme.primary.copy(alpha = 0.95f),
                    lclColor = Color(0xFF90CAF9),
                    parcelColor = Color(0xFFFFB300),
                    capeFill = Color(0xFFFF7043).copy(alpha = 0.24f),
                    cinFill = Color(0xFF42A5F5).copy(alpha = 0.18f),
                    cursorDryLine = Color(0xFFCBD5E1).copy(alpha = 0.68f),
                    cursorMixLine = Color(0xFFD946EF).copy(alpha = 0.85f),
                    cursorMoistLine = Color(0xFF22C55E).copy(alpha = 0.82f),
                    simOffsetAccent = Color(0xFFFFB300),
                    pillBg = Color(0xFFECEFF4),
                    pillText = Color(0xFF0B1220),
                    pillSubText = Color(0xFF334155),
                    labelBg = Color(0xFF0B1220).copy(alpha = 0.88f),
                    axisText = scheme.onSurface.copy(alpha = 0.88f),
                    axisSubText = scheme.onSurfaceVariant.copy(alpha = 0.72f),
                    barbColor = Color(0xFFE2E6EE),
                    hodoBg = Color(0xFF0B1018).copy(alpha = 0.90f)
                )
            } else {
                EmagramChartPalette(
                    isDark = false,
                    plotBgTop = scheme.surfaceContainerLowest,
                    plotBgBottom = scheme.surfaceContainerLow,
                    plotBorder = scheme.outlineVariant,
                    gridLine = scheme.onSurface.copy(alpha = 0.08f),
                    gridMajorLine = scheme.onSurface.copy(alpha = 0.16f),
                    dryGridColor = Color(0xFF15803D).copy(alpha = 0.16f),
                    moistGridColor = Color(0xFF0F766E).copy(alpha = 0.18f),
                    mixingGridColor = Color(0xFF7E22CE).copy(alpha = 0.18f),
                    cloudStripBg = scheme.surfaceContainerHigh.copy(alpha = 0.6f),
                    cloudBarColor = Color(0xFF64748B),
                    cloudLayerOverlay = Color(0xFF64748B),
                    cloudLabelDark = Color(0xFF0F172A),
                    cloudLabelLight = Color(0xFFFFFFFF),
                    terrainFill = scheme.surfaceContainerHighest,
                    terrainHatch = scheme.outline.copy(alpha = 0.35f),
                    terrainStroke = scheme.outline,
                    terrainText = scheme.onSurface,
                    positionColor = Color(0xFF16A34A),
                    tempSimpleCold = Color(0xFF0284C7),
                    tempSimpleWarm = Color(0xFFD97706),
                    tempSimpleHot = Color(0xFFDC2626),
                    tempExpert = Color(0xFFDC2626),
                    dewPoint = Color(0xFF0891B2),
                    isoZero = scheme.primary,
                    lclColor = Color(0xFF0284C7),
                    parcelColor = Color(0xFFD97706),
                    capeFill = Color(0xFFEA580C).copy(alpha = 0.22f),
                    cinFill = Color(0xFF0284C7).copy(alpha = 0.16f),
                    cursorDryLine = Color(0xFF475569).copy(alpha = 0.72f),
                    cursorMixLine = Color(0xFFA21CAF).copy(alpha = 0.88f),
                    cursorMoistLine = Color(0xFF15803D).copy(alpha = 0.85f),
                    simOffsetAccent = Color(0xFFD97706),
                    pillBg = scheme.inverseSurface,
                    pillText = scheme.inverseOnSurface,
                    pillSubText = scheme.inverseOnSurface.copy(alpha = 0.78f),
                    labelBg = scheme.surface.copy(alpha = 0.92f),
                    axisText = scheme.onSurface,
                    axisSubText = scheme.onSurfaceVariant,
                    barbColor = scheme.onSurface,
                    hodoBg = scheme.surface.copy(alpha = 0.94f)
                )
            }
        }
    }
}

private fun formatTempDisplay(tempC: Float, unit: TemperatureUnit, decimals: Int = 1): String {
    val v = UnitConverter.convertTemperature(tempC, unit)
    val sym = UnitConverter.getSymbolWithDegree(unit)
    return if (decimals <= 0) "${v.roundToInt()}$sym" else "${String.format("%.${decimals}f", v)}$sym"
}

private fun formatWindValueOnly(ms: Float, unit: WindUnit): String {
    val v = UnitConverter.convertWind(ms, unit)
    return if (unit == WindUnit.MS) String.format("%.1f", v) else "${v.roundToInt()}"
}

private fun formatWindValueUnit(ms: Float, unit: WindUnit): String =
    "${formatWindValueOnly(ms, unit)} ${UnitConverter.getWindSymbol(unit)}"

private fun windSpeedColor(ms: Float, isDark: Boolean): Color {
    val kt = ms * 1.9438445f
    return if (isDark) {
        when {
            kt < 12f -> Color(0xFF66BB6A)
            kt < 22f -> Color(0xFFFFCA28)
            kt < 38f -> Color(0xFFFF8A65)
            kt < 55f -> Color(0xFFEF5350)
            else -> Color(0xFFBA68C8)
        }
    } else {
        when {
            kt < 12f -> Color(0xFF16A34A)
            kt < 22f -> Color(0xFFCA8A04)
            kt < 38f -> Color(0xFFEA580C)
            kt < 55f -> Color(0xFFDC2626)
            else -> Color(0xFF9333EA)
        }
    }
}

private fun DrawScope.makePaint(
    color: Color,
    textSizeSp: Float,
    bold: Boolean = false,
    align: Paint.Align = Paint.Align.LEFT
): Paint = Paint().apply {
    isAntiAlias = true
    this.color = color.toArgb()
    textSize = textSizeSp.sp.toPx()
    textAlign = align
    typeface = if (bold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
}

private fun DrawScope.drawPillLabel(
    text: String,
    x: Float,
    yBaseline: Float,
    textColor: Color,
    bgColor: Color,
    textSizeSp: Float = 8.0f,
    alignRight: Boolean = false,
    alignCenter: Boolean = false
) {
    val paint = makePaint(textColor, textSizeSp, bold = true)
    val tw = paint.measureText(text)
    val padX = 4.dp.toPx()
    val boxH = 12.5.dp.toPx()
    val left = when {
        alignRight -> x - tw - padX * 2f
        alignCenter -> x - (tw + padX * 2f) / 2f
        else -> x
    }
    val top = yBaseline - boxH + 3.dp.toPx()
    drawRoundRect(
        color = bgColor,
        topLeft = Offset(left, top),
        size = Size(tw + padX * 2f, boxH),
        cornerRadius = CornerRadius(4.dp.toPx())
    )
    drawIntoCanvas { canvas ->
        canvas.nativeCanvas.drawText(text, left + padX, yBaseline, paint)
    }
}

private fun DrawScope.drawMarginCursorPill(
    topText: String,
    bottomText: String,
    centerX: Float,
    centerY: Float,
    widthPx: Float,
    palette: EmagramChartPalette
) {
    val h = 24.dp.toPx()
    val left = (centerX - widthPx / 2f).coerceIn(1.dp.toPx(), size.width - widthPx - 1.dp.toPx())
    val top = centerY - h / 2f
    drawRoundRect(
        color = palette.pillBg,
        topLeft = Offset(left, top),
        size = Size(widthPx, h),
        cornerRadius = CornerRadius(5.dp.toPx())
    )
    drawIntoCanvas { canvas ->
        val pTop = makePaint(palette.pillText, 7.6f, bold = true, align = Paint.Align.CENTER)
        val pBot = makePaint(palette.pillSubText, 6.7f, bold = true, align = Paint.Align.CENTER)
        canvas.nativeCanvas.drawText(topText, left + widthPx / 2f, top + 10.5.dp.toPx(), pTop)
        canvas.nativeCanvas.drawText(bottomText, left + widthPx / 2f, top + 19.5.dp.toPx(), pBot)
    }
}

private fun DrawScope.drawWindBarb(
    origin: Offset,
    speedKt: Float,
    dirDeg: Float,
    color: Color,
    shaftLengthPx: Float
) {
    val rad = (dirDeg * PI / 180.0).toFloat()
    val dx = sin(rad)
    val dy = -cos(rad)
    val tip = Offset(origin.x + dx * shaftLengthPx, origin.y + dy * shaftLengthPx)

    drawCircle(color = color, radius = 1.8.dp.toPx(), center = origin)
    if (speedKt < 2.5f) {
        drawCircle(color = color, radius = 4.dp.toPx(), center = origin, style = Stroke(1.dp.toPx()))
        return
    }
    drawLine(color = color, start = origin, end = tip, strokeWidth = 1.35.dp.toPx(), cap = StrokeCap.Round)

    val px = -dy * 0.94f + dx * 0.34f
    val py = dx * 0.94f + dy * 0.34f
    val barbLen = shaftLengthPx * 0.38f
    val step = shaftLengthPx * 0.16f

    var rem = (speedKt / 5f).roundToInt() * 5
    var pos = 0f
    while (rem >= 50) {
        val b1 = Offset(tip.x - dx * pos, tip.y - dy * pos)
        val b2 = Offset(tip.x - dx * (pos + step * 1.45f), tip.y - dy * (pos + step * 1.45f))
        val apex = Offset(b1.x + px * barbLen, b1.y + py * barbLen)
        val p = Path().apply { moveTo(b1.x, b1.y); lineTo(apex.x, apex.y); lineTo(b2.x, b2.y); close() }
        drawPath(p, color = color)
        pos += step * 1.85f
        rem -= 50
    }
    while (rem >= 10) {
        val b = Offset(tip.x - dx * pos, tip.y - dy * pos)
        val e = Offset(b.x + px * barbLen, b.y + py * barbLen)
        drawLine(color = color, start = b, end = e, strokeWidth = 1.35.dp.toPx(), cap = StrokeCap.Round)
        pos += step
        rem -= 10
    }
    if (rem >= 5) {
        if (pos == 0f) pos = step * 0.85f
        val b = Offset(tip.x - dx * pos, tip.y - dy * pos)
        val e = Offset(b.x + px * (barbLen * 0.56f), b.y + py * (barbLen * 0.56f))
        drawLine(color = color, start = b, end = e, strokeWidth = 1.35.dp.toPx(), cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawTerrainAndPosition(
    plot: Rect,
    yMaille: Float,
    yPosition: Float?,
    modelOrogM: Int?,
    selectedAltM: Int?,
    gridLabel: String?,
    posLabel: String?,
    compact: Boolean,
    cursorY: Float?,
    palette: EmagramChartPalette
) {
    if (modelOrogM != null && yMaille < plot.bottom) {
        drawRect(
            color = palette.terrainFill,
            topLeft = Offset(plot.left, yMaille),
            size = Size(plot.width, plot.bottom - yMaille)
        )
        var xH = plot.left - (plot.bottom - yMaille)
        while (xH < plot.right) {
            drawLine(
                color = palette.terrainHatch,
                start = Offset(xH, plot.bottom),
                end = Offset(xH + (plot.bottom - yMaille), yMaille),
                strokeWidth = 1.dp.toPx()
            )
            xH += 10.dp.toPx()
        }
        drawLine(
            color = palette.terrainStroke,
            start = Offset(plot.left, yMaille),
            end = Offset(plot.right, yMaille),
            strokeWidth = 1.5.dp.toPx()
        )
        if (!compact && gridLabel != null && (plot.bottom - yMaille) > 12.dp.toPx()) {
            drawIntoCanvas { canvas ->
                val pSol = makePaint(palette.terrainText, 7.6f, bold = true)
                canvas.nativeCanvas.drawText(
                    gridLabel,
                    plot.left + 6.dp.toPx(),
                    (yMaille + plot.bottom) * 0.5f + 2.8.dp.toPx(),
                    pSol
                )
            }
        }
    }

    if (yPosition != null && selectedAltM != null && yPosition in plot.top..plot.bottom) {
        drawLine(
            color = palette.positionColor,
            start = Offset(plot.left, yPosition),
            end = Offset(plot.right, yPosition),
            strokeWidth = if (compact) 1.3.dp.toPx() else 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 5f))
        )
        if (!compact && posLabel != null && (cursorY == null || abs(yPosition - cursorY) > 24.dp.toPx())) {
            drawPillLabel(
                text = posLabel,
                x = plot.right - 4.dp.toPx(),
                yBaseline = yPosition - 4.dp.toPx(),
                textColor = palette.positionColor,
                bgColor = palette.labelBg,
                textSizeSp = 7.5f,
                alignRight = true
            )
        }
    }
}

private class SkewTProjection(
    val plot: Rect,
    val pMax: Float,
    val pMin: Float,
    val tMin: Float,
    val tMax: Float,
    val skewFactor: Float
) {
    private val lnPMax = ln(pMax)
    private val lnPMin = ln(pMin)
    fun yFracForP(pHpa: Float): Float = (lnPMax - ln(pHpa.coerceAtLeast(80f))) / (lnPMax - lnPMin)
    fun yForP(pHpa: Float): Float = plot.bottom - yFracForP(pHpa) * plot.height
    fun xForTP(tC: Float, pHpa: Float): Float =
        plot.left + ((tC - tMin) / (tMax - tMin)) * plot.width + yFracForP(pHpa) * plot.width * skewFactor
    fun point(tC: Float, pHpa: Float): Offset = Offset(xForTP(tC, pHpa), yForP(pHpa))
    fun pForY(y: Float): Float {
        val f = ((plot.bottom - y) / plot.height).coerceIn(0f, 1f)
        return exp(lnPMax - f * (lnPMax - lnPMin))
    }
}

// =============================================================================
// 1. MINI APERÇU POUR LA BENTO CARD (STYLE 1, 0°C VERTICAL, NUAGES EN %)
// =============================================================================

@Composable
fun EmagramBentoMiniCanvas(
    step: EmagramStep,
    metrics: EmagramStepMetrics,
    modelOrogM: Float?,
    selectedAltM: Float?,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val palette = remember(scheme) { EmagramChartPalette.fromColorScheme(scheme) }

    Canvas(modifier = modifier) {
        val pad = 3.dp.toPx()
        val plot = Rect(pad, pad, size.width - pad, size.height - pad)
        if (plot.width <= 12f || plot.height <= 12f) return@Canvas

        drawRoundRect(
            brush = Brush.verticalGradient(listOf(palette.plotBgTop, palette.plotBgBottom), startY = plot.top, endY = plot.bottom),
            topLeft = Offset(plot.left, plot.top),
            size = Size(plot.width, plot.height),
            cornerRadius = CornerRadius(12.dp.toPx())
        )

        val sorted = step.levels.sortedBy { it.altM }
        if (sorted.size < 2) return@Canvas

        val baseAlt = (modelOrogM ?: sorted.first().altM)
        val minAlt = max(0f, baseAlt - 450f)
        val maxAlt = min(sorted.last().altM, max(baseAlt + 6500f, 8500f))
        val visibleLevels = sorted.filter { it.altM <= maxAlt + 400f }
        val rawTMin = visibleLevels.minOfOrNull { min(it.tempC, it.dewPointC) } ?: -35f
        val rawTMax = visibleLevels.maxOfOrNull { it.tempC } ?: 25f
        val tMin = min(-12f, rawTMin - 4f)
        val tMax = max(12f, rawTMax + 5f)

        fun yForAlt(alt: Float): Float = plot.bottom - ((alt - minAlt) / max(100f, maxAlt - minAlt)) * plot.height
        fun xForT(t: Float): Float = plot.left + ((t - tMin) / max(10f, tMax - tMin)) * plot.width

        clipRect(plot.left, plot.top, plot.right, plot.bottom) {
            val xZero = xForT(0f)

            // Zone froide bleutée
            if (xZero > plot.left) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        listOf(palette.isoZero.copy(alpha = 0.14f), palette.isoZero.copy(alpha = 0.02f)),
                        startX = plot.left,
                        endX = min(xZero, plot.right)
                    ),
                    topLeft = Offset(plot.left, plot.top),
                    size = Size((min(xZero, plot.right) - plot.left).coerceAtLeast(0f), plot.height)
                )
            }

            // Strates nuageuses (%)
            for (i in 0 until sorted.size - 1) {
                val a = sorted[i]
                val b = sorted[i + 1]
                val cc = ((a.cloudPct ?: 0) + (b.cloudPct ?: 0)) / 2f / 100f
                if (cc > 0.20f) {
                    val yTop = yForAlt(b.altM)
                    val yBot = yForAlt(a.altM)
                    drawRect(
                        color = palette.cloudLayerOverlay.copy(alpha = cc * if (palette.isDark) 0.14f else 0.22f),
                        topLeft = Offset(plot.left, yTop),
                        size = Size(plot.width, max(1f, yBot - yTop))
                    )
                }
            }

            // Grille horizontale discrète
            val stepM = 2000f
            var gAlt = (kotlin.math.ceil((minAlt + 500f) / stepM) * stepM)
            while (gAlt < maxAlt - 300f) {
                val y = yForAlt(gAlt)
                drawLine(palette.gridLine, Offset(plot.left, y), Offset(plot.right, y), 0.75.dp.toPx())
                gAlt += stepM
            }

            // Isotherme 0°C verticale
            drawLine(
                color = palette.isoZero,
                start = Offset(xZero, plot.top),
                end = Offset(xZero, plot.bottom),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 5f))
            )

            // LCL horizontal discret
            metrics.lclM?.let { lcl ->
                val yLcl = yForAlt(lcl.toFloat())
                if (yLcl in plot.top..plot.bottom) {
                    drawLine(
                        color = palette.lclColor.copy(alpha = 0.6f),
                        start = Offset(plot.left, yLcl),
                        end = Offset(plot.right, yLcl),
                        strokeWidth = 0.9.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 5f))
                    )
                }
            }

            // Remplissage humidité
            val hum = Path()
            visibleLevels.forEachIndexed { i, lv ->
                val pt = Offset(xForT(lv.tempC), yForAlt(lv.altM))
                if (i == 0) hum.moveTo(pt.x, pt.y) else hum.lineTo(pt.x, pt.y)
            }
            for (i in visibleLevels.lastIndex downTo 0) {
                val lv = visibleLevels[i]
                hum.lineTo(xForT(lv.dewPointC), yForAlt(lv.altM))
            }
            hum.close()
            drawPath(hum, color = palette.dewPoint.copy(alpha = if (palette.isDark) 0.14f else 0.10f))

            // Courbe Td
            val tdPath = Path()
            visibleLevels.forEachIndexed { i, lv ->
                val pt = Offset(xForT(lv.dewPointC), yForAlt(lv.altM))
                if (i == 0) tdPath.moveTo(pt.x, pt.y) else tdPath.lineTo(pt.x, pt.y)
            }
            drawPath(tdPath, color = palette.dewPoint, style = Stroke(1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

            // Courbe T
            val tPath = Path()
            visibleLevels.forEachIndexed { i, lv ->
                val pt = Offset(xForT(lv.tempC), yForAlt(lv.altM))
                if (i == 0) tPath.moveTo(pt.x, pt.y) else tPath.lineTo(pt.x, pt.y)
            }
            drawPath(
                tPath,
                brush = Brush.horizontalGradient(
                    0f to palette.tempSimpleCold,
                    0.68f to palette.tempSimpleWarm,
                    1f to palette.tempSimpleHot,
                    startX = plot.left,
                    endX = plot.right
                ),
                style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // Croisement Iso 0°C
            metrics.iso0M?.let { i0 ->
                val yI0 = yForAlt(i0.toFloat())
                if (yI0 in plot.top..plot.bottom) {
                    drawCircle(palette.plotBgTop, radius = 4.dp.toPx(), center = Offset(xZero, yI0))
                    drawCircle(palette.isoZero, radius = 2.8.dp.toPx(), center = Offset(xZero, yI0))
                }
            }
            drawPillLabel("0°C", xZero.coerceIn(plot.left + 16.dp.toPx(), plot.right - 16.dp.toPx()), plot.top + 14.dp.toPx(), palette.isoZero, palette.labelBg, 7.2f, alignCenter = true)

            drawTerrainAndPosition(
                plot = plot,
                yMaille = yForAlt(baseAlt),
                yPosition = selectedAltM?.let { yForAlt(it) },
                modelOrogM = modelOrogM?.roundToInt(),
                selectedAltM = selectedAltM?.roundToInt(),
                gridLabel = null,
                posLabel = null,
                compact = true,
                cursorY = null,
                palette = palette
            )
        }

        drawRoundRect(
            color = palette.plotBorder,
            topLeft = Offset(plot.left, plot.top),
            size = Size(plot.width, plot.height),
            cornerRadius = CornerRadius(12.dp.toPx()),
            style = Stroke(1.dp.toPx())
        )
    }
}

// =============================================================================
// 2. GRAPHE PRINCIPAL INTERACTIF (SIMPLE & EXPERT+ + W + CURSEUR AIMANTÉ T + ΔT)
// =============================================================================

@Composable
fun EmagramInteractiveCanvas(
    step: EmagramStep,
    metrics: EmagramStepMetrics,
    simulation: ParcelSimulationResult,
    modelOrogM: Float?,
    selectedAltM: Float?,
    isExpertMode: Boolean,
    isLowZoom: Boolean,
    showCloudStrip: Boolean,
    showParcel: Boolean,
    showMixingLines: Boolean,
    showHodo: Boolean,
    windUnit: WindUnit,
    tempUnit: TemperatureUnit,
    gridLabelFormat: (Int) -> String,
    posLabelFormat: (Int) -> String,
    cloudHeader: String,
    windHeader: String,
    hodoHeader: String,
    lclLabel: String,
    onCursorAltChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val palette = remember(scheme) { EmagramChartPalette.fromColorScheme(scheme) }

    val sortedLevels = remember(step) { step.levels.sortedBy { it.altM } }
    val latestLevels by rememberUpdatedState(sortedLevels)
    val latestIsExpert by rememberUpdatedState(isExpertMode)
    val latestIsLowZoom by rememberUpdatedState(isLowZoom)
    val latestOrog by rememberUpdatedState(modelOrogM ?: sortedLevels.firstOrNull()?.altM ?: 0f)
    val latestOnChange by rememberUpdatedState(onCursorAltChange)

    val pointerModifier = Modifier
        .pointerInput(Unit) {
            detectTapGestures { offset ->
                val levels = latestLevels
                if (levels.size < 2) return@detectTapGestures
                val topPx = 24.dp.toPx()
                val botPx = 24.dp.toPx()
                val plotH = (size.height - topPx - botPx).coerceAtLeast(1f)
                val frac = ((size.height - botPx - offset.y) / plotH).coerceIn(0f, 1f)
                val alt = mapFracToAlt(frac, levels, latestOrog, latestIsExpert, latestIsLowZoom)
                latestOnChange(alt)
            }
        }
        .pointerInput(Unit) {
            detectVerticalDragGestures { change, _ ->
                change.consume()
                val levels = latestLevels
                if (levels.size < 2) return@detectVerticalDragGestures
                val topPx = 24.dp.toPx()
                val botPx = 24.dp.toPx()
                val plotH = (size.height - topPx - botPx).coerceAtLeast(1f)
                val frac = ((size.height - botPx - change.position.y) / plotH).coerceIn(0f, 1f)
                val alt = mapFracToAlt(frac, levels, latestOrog, latestIsExpert, latestIsLowZoom)
                latestOnChange(alt)
            }
        }

    Canvas(modifier = modifier.then(pointerModifier)) {
        if (sortedLevels.size < 2) return@Canvas
        if (isExpertMode) {
            drawExpertSkewT(
                levels = sortedLevels,
                metrics = metrics,
                simulation = simulation,
                modelOrogM = modelOrogM,
                selectedAltM = selectedAltM,
                isLowZoom = isLowZoom,
                showCloudStrip = showCloudStrip,
                showParcel = showParcel,
                showMixingLines = showMixingLines,
                showHodo = showHodo,
                windUnit = windUnit,
                tempUnit = tempUnit,
                gridLabelFormat = gridLabelFormat,
                posLabelFormat = posLabelFormat,
                cloudHeader = cloudHeader,
                windHeader = windHeader,
                hodoHeader = hodoHeader,
                lclLabel = lclLabel,
                palette = palette
            )
        } else {
            drawSimpleVertical(
                levels = sortedLevels,
                metrics = metrics,
                simulation = simulation,
                modelOrogM = modelOrogM,
                selectedAltM = selectedAltM,
                isLowZoom = isLowZoom,
                showCloudStrip = showCloudStrip,
                windUnit = windUnit,
                tempUnit = tempUnit,
                gridLabelFormat = gridLabelFormat,
                posLabelFormat = posLabelFormat,
                cloudHeader = cloudHeader,
                windHeader = windHeader,
                lclLabel = lclLabel,
                palette = palette
            )
        }
    }
}

private fun mapFracToAlt(
    frac: Float,
    levels: List<EmagramLevel>,
    baseOrogM: Float,
    isExpert: Boolean,
    isLowZoom: Boolean
): Float {
    val maxLevelAlt = levels.last().altM
    val minAlt = levels.first().altM
    return if (!isExpert) {
        val plotMin = max(0f, baseOrogM - 450f)
        val plotMax = if (isLowZoom) min(maxLevelAlt, baseOrogM + 3200f) else max(maxLevelAlt, 12000f)
        (plotMin + frac * (plotMax - plotMin)).coerceIn(minAlt, maxLevelAlt)
    } else {
        val pMax = min(1030f, levels.first().pressureHpa + 45f)
        val pMin = if (isLowZoom) max(580f, EmagramPhysics.pressureFromAltIsa(baseOrogM + 3300f)) else 200f
        val p = exp(ln(pMax) - frac * (ln(pMax) - ln(pMin)))
        EmagramPhysics.interpolateAltAtPressure(levels, p).coerceIn(minAlt, maxLevelAlt)
    }
}

private fun DrawScope.drawCloudPercentStrip(
    plot: Rect,
    cloudW: Float,
    levels: List<EmagramLevel>,
    yForLevel: (EmagramLevel) -> Float,
    palette: EmagramChartPalette
) {
    val stripLeft = plot.left - cloudW
    drawRect(
        color = palette.cloudStripBg,
        topLeft = Offset(stripLeft, plot.top),
        size = Size(cloudW - 3.dp.toPx(), plot.height)
    )
    clipRect(stripLeft, plot.top, plot.left - 3.dp.toPx(), plot.bottom) {
        for (i in 0 until levels.size - 1) {
            val a = levels[i]
            val b = levels[i + 1]
            val avgCc = ((a.cloudPct ?: 0) + (b.cloudPct ?: 0)) / 2f / 100f
            if (avgCc > 0.04f) {
                val yBot = yForLevel(a)
                val yTop = yForLevel(b)
                val top = min(yTop, yBot)
                val h = max(1f, abs(yBot - yTop))
                drawRect(
                    color = palette.cloudBarColor.copy(alpha = (avgCc * 0.85f).coerceIn(0.10f, 0.88f)),
                    topLeft = Offset(stripLeft + 1.5.dp.toPx(), top),
                    size = Size(cloudW - 6.dp.toPx(), h)
                )
            }
        }
        // Étiquettes en % sans jamais superposer deux valeurs proches
        val pDark = makePaint(palette.cloudLabelDark, 6.4f, bold = true, align = Paint.Align.CENTER)
        val pLight = makePaint(palette.cloudLabelLight, 6.4f, bold = true, align = Paint.Align.CENTER)
        var lastLabelY = -1000f
        val candidates = levels.filter { (it.cloudPct ?: 0) >= 20 }.sortedByDescending { it.cloudPct ?: 0 }
        val chosen = mutableListOf<EmagramLevel>()
        for (lv in candidates) {
            val y = yForLevel(lv)
            if (y !in (plot.top + 8.dp.toPx())..(plot.bottom - 8.dp.toPx())) continue
            if (chosen.all { abs(yForLevel(it) - y) > 22.dp.toPx() }) {
                chosen.add(lv)
            }
        }
        drawIntoCanvas { canvas ->
            chosen.sortedBy { it.altM }.forEach { lv ->
                val y = yForLevel(lv)
                val pct = lv.cloudPct ?: return@forEach
                if (abs(y - lastLabelY) > 18.dp.toPx()) {
                    val paint = if (palette.isDark) {
                        if (pct >= 55) pDark else pLight
                    } else {
                        if (pct >= 55) pLight else pDark
                    }
                    canvas.nativeCanvas.drawText("$pct%", stripLeft + (cloudW - 3.dp.toPx()) / 2f, y + 2.4.dp.toPx(), paint)
                    lastLabelY = y
                }
            }
        }
    }
}

private fun DrawScope.drawSimpleVertical(
    levels: List<EmagramLevel>,
    metrics: EmagramStepMetrics,
    simulation: ParcelSimulationResult,
    modelOrogM: Float?,
    selectedAltM: Float?,
    isLowZoom: Boolean,
    showCloudStrip: Boolean,
    windUnit: WindUnit,
    tempUnit: TemperatureUnit,
    gridLabelFormat: (Int) -> String,
    posLabelFormat: (Int) -> String,
    cloudHeader: String,
    windHeader: String,
    lclLabel: String,
    palette: EmagramChartPalette
) {
    val leftAxisW = 46.dp.toPx()
    val cloudW = if (showCloudStrip) 28.dp.toPx() else 0f
    val windW = 54.dp.toPx()
    val bottomAxisH = 22.dp.toPx()
    val topPad = 22.dp.toPx()
    val leftPad = 3.dp.toPx()
    val rightPad = 4.dp.toPx()

    val plot = Rect(
        left = leftPad + leftAxisW + cloudW,
        top = topPad,
        right = size.width - rightPad - windW,
        bottom = size.height - bottomAxisH - 2.dp.toPx()
    )
    if (plot.width <= 12f || plot.height <= 12f) return

    val baseAlt = modelOrogM ?: levels.first().altM
    val minAlt = max(0f, baseAlt - 450f)
    val maxAlt = if (isLowZoom) min(levels.last().altM, baseAlt + 3200f) else max(levels.last().altM, 12000f)
    val visible = levels.filter { it.altM <= maxAlt + 600f }
    val tMin = if (isLowZoom) min(-14f, (visible.minOfOrNull { it.dewPointC } ?: -10f) - 4f) else -65f
    val tMax = max(26f, (visible.maxOfOrNull { it.tempC } ?: 22f) + 6f)

    fun yForAlt(alt: Float): Float = plot.bottom - ((alt - minAlt) / max(100f, maxAlt - minAlt)) * plot.height
    fun xForT(t: Float): Float = plot.left + ((t - tMin) / max(10f, tMax - tMin)) * plot.width

    val ySel = yForAlt(simulation.originAltM).coerceIn(plot.top, plot.bottom)

    drawRoundRect(
        brush = Brush.verticalGradient(listOf(palette.plotBgTop, palette.plotBgBottom), startY = plot.top, endY = plot.bottom),
        topLeft = Offset(plot.left, plot.top),
        size = Size(plot.width, plot.height),
        cornerRadius = CornerRadius(10.dp.toPx())
    )

    if (showCloudStrip) {
        drawCloudPercentStrip(plot, cloudW, levels, { yForAlt(it.altM) }, palette)
    }

    clipRect(plot.left, plot.top, plot.right, plot.bottom) {
        val xZero = xForT(0f)

        // Zone froide bleutée
        if (xZero > plot.left) {
            drawRect(
                brush = Brush.horizontalGradient(
                    listOf(palette.isoZero.copy(alpha = 0.12f), palette.isoZero.copy(alpha = 0.02f)),
                    startX = plot.left,
                    endX = min(xZero, plot.right)
                ),
                topLeft = Offset(plot.left, plot.top),
                size = Size((min(xZero, plot.right) - plot.left).coerceAtLeast(0f), plot.height)
            )
        }

        // Strates nuageuses diffuses
        for (i in 0 until levels.size - 1) {
            val a = levels[i]
            val b = levels[i + 1]
            val avgCc = ((a.cloudPct ?: 0) + (b.cloudPct ?: 0)) / 2f / 100f
            if (avgCc > 0.22f) {
                val yTop = yForAlt(b.altM)
                val yBot = yForAlt(a.altM)
                drawRect(
                    color = palette.cloudLayerOverlay.copy(alpha = avgCc * if (palette.isDark) 0.09f else 0.14f),
                    topLeft = Offset(plot.left, yTop),
                    size = Size(plot.width, max(1f, yBot - yTop))
                )
            }
        }

        // Grille horizontale AMSL
        val altStep = if (isLowZoom) 500f else 2000f
        var gAlt = kotlin.math.ceil(minAlt / altStep) * altStep
        while (gAlt <= maxAlt) {
            val y = yForAlt(gAlt)
            drawLine(palette.gridLine, Offset(plot.left, y), Offset(plot.right, y), 0.75.dp.toPx())
            gAlt += altStep
        }

        // Grille verticale T + 0°C vertical
        val tStep = if (isLowZoom) 5f else 20f
        var gT = kotlin.math.ceil(tMin / tStep) * tStep
        while (gT <= tMax) {
            val x = xForT(gT)
            val isZero = abs(gT) < 0.1f
            drawLine(
                color = if (isZero) palette.isoZero else palette.gridLine,
                start = Offset(x, plot.top),
                end = Offset(x, plot.bottom),
                strokeWidth = if (isZero) 1.6.dp.toPx() else 0.7.dp.toPx(),
                pathEffect = if (isZero) PathEffect.dashPathEffect(floatArrayOf(9f, 6f)) else null
            )
            gT += tStep
        }

        // Humidité entre Td et T
        val hum = Path()
        visible.forEachIndexed { i, lv ->
            val pt = Offset(xForT(lv.tempC), yForAlt(lv.altM))
            if (i == 0) hum.moveTo(pt.x, pt.y) else hum.lineTo(pt.x, pt.y)
        }
        for (i in visible.lastIndex downTo 0) {
            val lv = visible[i]
            hum.lineTo(xForT(lv.dewPointC), yForAlt(lv.altM))
        }
        hum.close()
        drawPath(hum, color = palette.dewPoint.copy(alpha = if (palette.isDark) 0.13f else 0.10f))

        // Courbes Td & T
        val tdPath = Path()
        visible.forEachIndexed { i, lv ->
            val pt = Offset(xForT(lv.dewPointC), yForAlt(lv.altM))
            if (i == 0) tdPath.moveTo(pt.x, pt.y) else tdPath.lineTo(pt.x, pt.y)
        }
        drawPath(tdPath, color = palette.dewPoint, style = Stroke(2.3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

        val tPath = Path()
        visible.forEachIndexed { i, lv ->
            val pt = Offset(xForT(lv.tempC), yForAlt(lv.altM))
            if (i == 0) tPath.moveTo(pt.x, pt.y) else tPath.lineTo(pt.x, pt.y)
        }
        drawPath(
            tPath,
            brush = Brush.horizontalGradient(
                0f to palette.tempSimpleCold,
                0.68f to palette.tempSimpleWarm,
                1f to palette.tempSimpleHot,
                startX = plot.left,
                endX = plot.right
            ),
            style = Stroke(2.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Iso 0°C
        metrics.iso0M?.let { i0 ->
            val yI0 = yForAlt(i0.toFloat())
            if (yI0 in plot.top..plot.bottom) {
                drawLine(palette.isoZero.copy(alpha = 0.45f), Offset(plot.left, yI0), Offset(plot.right, yI0), 0.9.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 6f)))
                drawCircle(palette.plotBgTop, 4.8.dp.toPx(), Offset(xZero, yI0))
                drawCircle(palette.isoZero, 3.4.dp.toPx(), Offset(xZero, yI0))
                if (abs(yI0 - ySel) > 24.dp.toPx()) {
                    drawPillLabel("0°C • $i0 m", (xZero + 7.dp.toPx()).coerceAtMost(plot.right - 72.dp.toPx()), yI0 - 4.dp.toPx(), palette.isoZero, palette.labelBg, 7.6f)
                }
            }
        }

        // LCL
        metrics.lclM?.let { lcl ->
            val yLcl = yForAlt(lcl.toFloat())
            if (yLcl in plot.top..plot.bottom) {
                drawLine(palette.lclColor.copy(alpha = 0.55f), Offset(plot.left, yLcl), Offset(plot.right, yLcl), 0.9.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 6f)))
                if (abs(yLcl - ySel) > 24.dp.toPx()) {
                    drawPillLabel("$lclLabel $lcl m", plot.left + 5.dp.toPx(), yLcl + 12.dp.toPx(), palette.lclColor, palette.labelBg, 7.5f)
                }
            }
        }

        drawTerrainAndPosition(
            plot = plot,
            yMaille = yForAlt(baseAlt),
            yPosition = selectedAltM?.let { yForAlt(it) },
            modelOrogM = modelOrogM?.roundToInt(),
            selectedAltM = selectedAltM?.roundToInt(),
            gridLabel = modelOrogM?.let { gridLabelFormat(it.roundToInt()) },
            posLabel = selectedAltM?.let { posLabelFormat(it.roundToInt()) },
            compact = false,
            cursorY = ySel,
            palette = palette
        )

        // Curseur aimanté sur T + Td
        val xT = xForT(simulation.envTempC)
        val xTd = xForT(simulation.dewPointC)
        drawLine(palette.pillBg.copy(alpha = if (palette.isDark) 0.58f else 0.45f), Offset(plot.left, ySel), Offset(plot.right, ySel), 1.1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 5f)))
        drawCircle(palette.plotBgTop, 5.5.dp.toPx(), Offset(xT, ySel))
        drawCircle(palette.tempSimpleWarm, 3.8.dp.toPx(), Offset(xT, ySel))
        drawCircle(palette.plotBgTop, 4.8.dp.toPx(), Offset(xTd, ySel))
        drawCircle(palette.dewPoint, 3.1.dp.toPx(), Offset(xTd, ySel))

        drawPillLabel(
            formatTempDisplay(simulation.dewPointC, tempUnit),
            (xTd - 7.dp.toPx()).coerceAtLeast(plot.left + 44.dp.toPx()),
            ySel - 5.dp.toPx(),
            palette.dewPoint,
            palette.labelBg,
            7.6f,
            alignRight = true
        )
        drawPillLabel(
            formatTempDisplay(simulation.envTempC, tempUnit),
            (xT + 7.dp.toPx()).coerceAtMost(plot.right - 44.dp.toPx()),
            ySel - 5.dp.toPx(),
            palette.tempSimpleWarm,
            palette.labelBg,
            7.6f
        )
    }

    drawRoundRect(
        color = palette.plotBorder,
        topLeft = Offset(plot.left, plot.top),
        size = Size(plot.width, plot.height),
        cornerRadius = CornerRadius(10.dp.toPx()),
        style = Stroke(1.dp.toPx())
    )

    // Badge 0°C au-dessus
    val xZeroHeader = xForT(0f)
    if (xZeroHeader in plot.left..plot.right) {
        drawPillLabel("0°C", xZeroHeader, plot.top - 5.dp.toPx(), palette.isoZero, palette.labelBg, 7.8f, alignCenter = true)
    }

    // Axes gauche & bas
    drawIntoCanvas { canvas ->
        val pAlt = makePaint(palette.axisText, 7.8f, bold = true, align = Paint.Align.RIGHT)
        val pHpa = makePaint(palette.axisSubText, 6.4f, align = Paint.Align.RIGHT)
        val yStep = if (isLowZoom) 500f else 2000f
        var tickAlt = kotlin.math.ceil(minAlt / yStep) * yStep
        while (tickAlt <= maxAlt) {
            val y = yForAlt(tickAlt)
            if (y in (plot.top + 8.dp.toPx())..(plot.bottom - 8.dp.toPx()) && abs(y - ySel) > 22.dp.toPx()) {
                val pVal = EmagramPhysics.interpolatePressureAtAlt(levels, tickAlt).roundToInt()
                val label = if (tickAlt >= 10000f) "${(tickAlt / 1000f).roundToInt()} km" else "${tickAlt.roundToInt()} m"
                canvas.nativeCanvas.drawText(label, leftPad + leftAxisW - 5.dp.toPx(), y + 1.dp.toPx(), pAlt)
                canvas.nativeCanvas.drawText("$pVal hPa", leftPad + leftAxisW - 5.dp.toPx(), y + 9.dp.toPx(), pHpa)
            }
            tickAlt += yStep
        }

        val pT = makePaint(palette.axisSubText, 8.0f, align = Paint.Align.CENTER)
        val pT0 = makePaint(palette.isoZero, 8.0f, bold = true, align = Paint.Align.CENTER)
        val xStep = if (isLowZoom) 5f else 20f
        var tickT = kotlin.math.ceil(tMin / xStep) * xStep
        while (tickT <= tMax) {
            val x = xForT(tickT)
            if (x in (plot.left + 12.dp.toPx())..(plot.right - 12.dp.toPx())) {
                val conv = UnitConverter.convertTemperature(tickT, tempUnit).roundToInt()
                canvas.nativeCanvas.drawText("$conv°", x, plot.bottom + 14.dp.toPx(), if (abs(tickT) < 0.1f) pT0 else pT)
            }
            tickT += xStep
        }

        val pHdr = makePaint(palette.axisSubText, 6.8f, bold = true, align = Paint.Align.CENTER)
        if (showCloudStrip) canvas.nativeCanvas.drawText(cloudHeader, plot.left - cloudW / 2f - 1.dp.toPx(), plot.bottom + 14.dp.toPx(), pHdr)
        canvas.nativeCanvas.drawText(windHeader, plot.right + windW / 2f, plot.bottom + 14.dp.toPx(), pHdr)
    }

    // Colonne de vents (flèches + vitesse dans l'unité utilisateur)
    var lastWindY = -1000f
    levels.forEach { lv ->
        val y = yForAlt(lv.altM)
        if (y !in (plot.top + 8.dp.toPx())..(plot.bottom - 8.dp.toPx())) return@forEach
        if (abs(y - ySel) < 18.dp.toPx() || abs(y - lastWindY) < 20.dp.toPx()) return@forEach
        lastWindY = y
        val cx = plot.right + 12.dp.toPx()
        val wc = windSpeedColor(lv.windSpeedMs, palette.isDark)
        val rad = ((lv.windDirDeg + 180f) * PI / 180.0).toFloat()
        val r = 4.8.dp.toPx()
        drawLine(wc, Offset(cx - sin(rad) * r, y + cos(rad) * r), Offset(cx + sin(rad) * r, y - cos(rad) * r), 1.7.dp.toPx(), StrokeCap.Round)
        drawCircle(wc, 1.8.dp.toPx(), Offset(cx + sin(rad) * r, y - cos(rad) * r))
        drawIntoCanvas { canvas ->
            val pSpd = makePaint(wc, 8.0f, bold = true, align = Paint.Align.LEFT)
            canvas.nativeCanvas.drawText(formatWindValueOnly(lv.windSpeedMs, windUnit), plot.right + 21.dp.toPx(), y + 2.8.dp.toPx(), pSpd)
        }
    }

    // Pilules curseur strictement contenues dans leurs colonnes
    drawMarginCursorPill(
        topText = "${simulation.originAltM.roundToInt()} m",
        bottomText = "${simulation.originPressureHpa.roundToInt()} hPa",
        centerX = leftPad + leftAxisW / 2f,
        centerY = ySel,
        widthPx = leftAxisW - 2.dp.toPx(),
        palette = palette
    )
    drawMarginCursorPill(
        topText = formatWindValueUnit(simulation.windSpeedMs, windUnit),
        bottomText = "${simulation.windDirDeg.roundToInt()}°",
        centerX = plot.right + windW / 2f,
        centerY = ySel,
        widthPx = windW - 4.dp.toPx(),
        palette = palette
    )
}

private fun DrawScope.drawExpertSkewT(
    levels: List<EmagramLevel>,
    metrics: EmagramStepMetrics,
    simulation: ParcelSimulationResult,
    modelOrogM: Float?,
    selectedAltM: Float?,
    isLowZoom: Boolean,
    showCloudStrip: Boolean,
    showParcel: Boolean,
    showMixingLines: Boolean,
    showHodo: Boolean,
    windUnit: WindUnit,
    tempUnit: TemperatureUnit,
    gridLabelFormat: (Int) -> String,
    posLabelFormat: (Int) -> String,
    cloudHeader: String,
    windHeader: String,
    hodoHeader: String,
    lclLabel: String,
    palette: EmagramChartPalette
) {
    val leftAxisW = 46.dp.toPx()
    val cloudW = if (showCloudStrip) 28.dp.toPx() else 0f
    val windW = 56.dp.toPx()
    val bottomAxisH = 22.dp.toPx()
    val topPad = 24.dp.toPx()
    val leftPad = 3.dp.toPx()
    val rightPad = 4.dp.toPx()

    val plot = Rect(
        left = leftPad + leftAxisW + cloudW,
        top = topPad,
        right = size.width - rightPad - windW,
        bottom = size.height - bottomAxisH - 2.dp.toPx()
    )
    if (plot.width <= 12f || plot.height <= 12f) return

    val baseAlt = modelOrogM ?: levels.first().altM
    val pMax = min(1030f, levels.first().pressureHpa + 45f)
    val pMin = if (isLowZoom) max(580f, EmagramPhysics.pressureFromAltIsa(baseAlt + 3300f)) else 200f
    val tMin = if (isLowZoom) -18f else -42f
    val tMax = if (isLowZoom) 36f else 40f
    val skew = if (isLowZoom) 0.42f else 0.72f
    val proj = SkewTProjection(plot, pMax, pMin, tMin, tMax, skew)
    val ySel = proj.yForP(simulation.originPressureHpa).coerceIn(plot.top, plot.bottom)

    drawRoundRect(
        brush = Brush.verticalGradient(listOf(palette.plotBgTop, palette.plotBgBottom), startY = plot.top, endY = plot.bottom),
        topLeft = Offset(plot.left, plot.top),
        size = Size(plot.width, plot.height),
        cornerRadius = CornerRadius(10.dp.toPx())
    )

    if (showCloudStrip) {
        drawCloudPercentStrip(plot, cloudW, levels, { proj.yForP(it.pressureHpa) }, palette)
    }

    clipRect(plot.left, plot.top, plot.right, plot.bottom) {
        // Isobares
        val isoBars = if (isLowZoom) listOf(1000f, 950f, 900f, 850f, 800f, 750f, 700f, 650f, 600f)
        else listOf(1000f, 900f, 850f, 700f, 600f, 500f, 400f, 300f, 250f, 200f)
        isoBars.filter { it in pMin..pMax }.forEach { p ->
            val y = proj.yForP(p)
            val isMajor = p == 850f || p == 500f
            drawLine(if (isMajor) palette.gridMajorLine else palette.gridLine, Offset(plot.left, y), Offset(plot.right, y), if (isMajor) 0.85.dp.toPx() else 0.6.dp.toPx())
        }

        // Isothermes obliques 45°
        (-60..40 step 10).forEach { t ->
            val isZero = t == 0
            drawLine(
                color = if (isZero) palette.isoZero.copy(alpha = 0.78f) else palette.gridLine,
                start = proj.point(t.toFloat(), pMax),
                end = proj.point(t.toFloat(), pMin),
                strokeWidth = if (isZero) 1.3.dp.toPx() else 0.6.dp.toPx(),
                pathEffect = if (isZero) PathEffect.dashPathEffect(floatArrayOf(8f, 6f)) else null
            )
        }

        // Adiabatiques sèches (fond discret)
        (-10..110 step 20).forEach { thetaC ->
            val thetaK = thetaC + 273.15
            val path = Path()
            var p = pMax.toDouble()
            var first = true
            while (p >= pMin.toDouble()) {
                val pt = proj.point((thetaK * (p / 1000.0).pow(0.2857) - 273.15).toFloat(), p.toFloat())
                if (first) { path.moveTo(pt.x, pt.y); first = false } else path.lineTo(pt.x, pt.y)
                p -= 25.0
            }
            drawPath(path, palette.dryGridColor, style = Stroke(0.7.dp.toPx()))
        }

        // Adiabatiques saturées (fond discret)
        listOf(-8, 0, 8, 16, 24, 32).forEach { t0 ->
            val path = Path()
            var p = pMax.toDouble()
            var t = t0.toDouble()
            val s = proj.point(t.toFloat(), p.toFloat())
            path.moveTo(s.x, s.y)
            while (p > pMin.toDouble()) {
                val np = max(pMin.toDouble(), p - 25.0)
                t = EmagramPhysics.moistAdiabaticStep(t, p, np - p)
                val pt = proj.point(t.toFloat(), np.toFloat())
                path.lineTo(pt.x, pt.y)
                p = np
            }
            drawPath(path, palette.moistGridColor, style = Stroke(0.7.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 6f))))
        }

        // Évolution n°1 : Lignes d'iso-rapport de mélange (fond)
        if (showMixingLines) {
            listOf(1.0, 2.0, 4.0, 7.0, 10.0, 15.0, 20.0).forEach { wGkg ->
                val w = wGkg / 1000.0
                val path = Path()
                var p = pMax.toDouble()
                var first = true
                val topMix = max(pMin.toDouble(), 350.0)
                while (p >= topMix) {
                    val td = EmagramPhysics.tempFromMixingRatio(w, p).toFloat()
                    val pt = proj.point(td, p.toFloat())
                    if (first) { path.moveTo(pt.x, pt.y); first = false } else path.lineTo(pt.x, pt.y)
                    p -= 30.0
                }
                drawPath(path, palette.mixingGridColor, style = Stroke(0.75.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 5f))))
            }
        }

        // Humidité entre Td et T
        val hum = Path()
        levels.forEachIndexed { i, lv ->
            val pt = proj.point(lv.tempC, lv.pressureHpa)
            if (i == 0) hum.moveTo(pt.x, pt.y) else hum.lineTo(pt.x, pt.y)
        }
        for (i in levels.lastIndex downTo 0) {
            val lv = levels[i]
            hum.lineTo(proj.xForTP(lv.dewPointC, lv.pressureHpa), proj.yForP(lv.pressureHpa))
        }
        hum.close()
        drawPath(hum, color = palette.dewPoint.copy(alpha = if (palette.isDark) 0.08f else 0.07f))

        // Aires CAPE / CIN dynamiques + trajectoire de la particule simulée
        if (showParcel && simulation.parcelPoints.size >= 2) {
            drawBuoyancyAreas(simulation.parcelPoints, levels, proj, pMin, palette)
            val pPath = Path()
            simulation.parcelPoints.forEachIndexed { i, (p, t) ->
                val pt = proj.point(t, p)
                if (i == 0) pPath.moveTo(pt.x, pt.y) else pPath.lineTo(pt.x, pt.y)
            }
            drawPath(
                pPath,
                color = palette.parcelColor.copy(alpha = 0.90f),
                style = Stroke(1.7.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 6f)))
            )
        }

        // Courbes dynamiques depuis le curseur aimanté sur T (+ offset ΔT) :
        // 1) Adiabatique sèche grise
        if (simulation.dryAdiabatPoints.size >= 2) {
            val dryPath = Path()
            simulation.dryAdiabatPoints.forEachIndexed { i, (p, t) ->
                val pt = proj.point(t, p)
                if (i == 0) dryPath.moveTo(pt.x, pt.y) else dryPath.lineTo(pt.x, pt.y)
            }
            drawPath(dryPath, palette.cursorDryLine, style = Stroke(1.25.dp.toPx()))
        }

        // 2) Évolution n°1 : Iso-rapport de mélange dynamique depuis Td au curseur
        if (showMixingLines && simulation.mixingRatioPoints.size >= 2) {
            val mixPath = Path()
            simulation.mixingRatioPoints.forEachIndexed { i, (p, t) ->
                val pt = proj.point(t, p)
                if (i == 0) mixPath.moveTo(pt.x, pt.y) else mixPath.lineTo(pt.x, pt.y)
            }
            drawPath(
                mixPath,
                palette.cursorMixLine,
                style = Stroke(1.35.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f)))
            )
        }

        // 3) Adiabatique saturée verte montant depuis T (+ offset ΔT)
        if (simulation.moistAdiabatPoints.size >= 2) {
            val mPath = Path()
            simulation.moistAdiabatPoints.forEachIndexed { i, (p, t) ->
                val pt = proj.point(t, p)
                if (i == 0) mPath.moveTo(pt.x, pt.y) else mPath.lineTo(pt.x, pt.y)
            }
            drawPath(
                mPath,
                palette.cursorMoistLine,
                style = Stroke(1.4.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 5f)))
            )
        }

        // Courbes Td & T réelles
        val tdPath = Path()
        levels.forEachIndexed { i, lv ->
            val pt = proj.point(lv.dewPointC, lv.pressureHpa)
            if (i == 0) tdPath.moveTo(pt.x, pt.y) else tdPath.lineTo(pt.x, pt.y)
        }
        drawPath(tdPath, palette.dewPoint, style = Stroke(2.3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

        val tPath = Path()
        levels.forEachIndexed { i, lv ->
            val pt = proj.point(lv.tempC, lv.pressureHpa)
            if (i == 0) tPath.moveTo(pt.x, pt.y) else tPath.lineTo(pt.x, pt.y)
        }
        drawPath(tPath, palette.tempExpert, style = Stroke(2.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

        // Point LCL dynamique (intersection adiabatique sèche × iso-w)
        val lclP = simulation.lclPressureHpa
        val lclT = simulation.lclTempC
        if (lclP != null && lclT != null && lclP in pMin..pMax) {
            val ptLcl = proj.point(lclT, lclP)
            drawLine(palette.lclColor.copy(alpha = 0.45f), Offset(plot.left, ptLcl.y), Offset(plot.right, ptLcl.y), 0.9.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 6f)))
            drawCircle(palette.plotBgTop, 4.8.dp.toPx(), ptLcl)
            drawCircle(palette.cursorMixLine, 3.2.dp.toPx(), ptLcl)
            if (abs(ptLcl.y - ySel) > 22.dp.toPx()) {
                drawPillLabel(lclLabel, (ptLcl.x - 6.dp.toPx()).coerceAtLeast(plot.left + 32.dp.toPx()), ptLcl.y - 4.dp.toPx(), palette.lclColor, palette.labelBg, 7.2f, alignRight = true)
            }
        }

        // Iso 0°C discret au croisement réel de T = 0°C
        metrics.iso0M?.let { i0 ->
            val pZero = EmagramPhysics.interpolatePressureAtAlt(levels, i0.toFloat())
            if (pZero in pMin..pMax) {
                val ptZero = proj.point(0f, pZero)
                drawCircle(palette.plotBgTop, 4.6.dp.toPx(), ptZero)
                drawCircle(palette.isoZero, 3.2.dp.toPx(), ptZero)
                if (abs(ptZero.y - ySel) > 24.dp.toPx()) {
                    drawPillLabel("0°C", ptZero.x + 7.dp.toPx(), ptZero.y - 4.dp.toPx(), palette.isoZero, palette.labelBg, 7.2f)
                }
            }
        }

        // Relief maille + position sélectionnée
        val yMaille = proj.yForP(EmagramPhysics.interpolatePressureAtAlt(levels, baseAlt))
        drawTerrainAndPosition(
            plot = plot,
            yMaille = yMaille,
            yPosition = selectedAltM?.let { proj.yForP(EmagramPhysics.interpolatePressureAtAlt(levels, it)) },
            modelOrogM = modelOrogM?.roundToInt(),
            selectedAltM = selectedAltM?.roundToInt(),
            gridLabel = modelOrogM?.let { gridLabelFormat(it.roundToInt()) },
            posLabel = selectedAltM?.let { posLabelFormat(it.roundToInt()) },
            compact = false,
            cursorY = ySel,
            palette = palette
        )

        // Intercept sol θ dans la bande hachurée à droite de "Maille"
        if (yMaille < plot.bottom - 12.dp.toPx()) {
            val xDrySol = proj.xForTP(simulation.thetaGroundC, pMax).coerceIn(plot.left + 92.dp.toPx(), plot.right - 26.dp.toPx())
            drawPillLabel(
                "θ ${simulation.thetaGroundC.roundToInt()}°C",
                xDrySol,
                (yMaille + plot.bottom) * 0.5f + 2.8.dp.toPx(),
                palette.cursorDryLine.copy(alpha = 1f),
                palette.labelBg,
                7.0f,
                alignCenter = true
            )
        }

        // Réticule horizontal + curseur aimanté sur T (+ connecteur ΔT si simulation active)
        drawLine(palette.pillBg.copy(alpha = if (palette.isDark) 0.55f else 0.42f), Offset(plot.left, ySel), Offset(plot.right, ySel), 1.05.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 5f)))
        val ptEnvT = proj.point(simulation.envTempC, simulation.originPressureHpa)
        val ptSimT = proj.point(simulation.simulatedTempC, simulation.originPressureHpa)
        val ptTd = proj.point(simulation.dewPointC, simulation.originPressureHpa)
        val hasOffset = abs(simulation.tempOffsetC) >= 0.05f

        if (hasOffset) {
            drawLine(palette.simOffsetAccent, ptEnvT, ptSimT, strokeWidth = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 3f)))
            drawCircle(palette.plotBgTop, 4.2.dp.toPx(), ptEnvT)
            drawCircle(palette.tempExpert.copy(alpha = 0.7f), 2.8.dp.toPx(), ptEnvT)
            drawCircle(palette.plotBgTop, 6.2.dp.toPx(), ptSimT)
            drawCircle(palette.simOffsetAccent, 4.4.dp.toPx(), ptSimT)
        } else {
            drawCircle(palette.plotBgTop, 5.5.dp.toPx(), ptEnvT)
            drawCircle(palette.tempExpert, 3.8.dp.toPx(), ptEnvT)
        }
        drawCircle(palette.plotBgTop, 4.8.dp.toPx(), ptTd)
        drawCircle(palette.dewPoint, 3.2.dp.toPx(), ptTd)

        drawPillLabel(
            formatTempDisplay(simulation.dewPointC, tempUnit),
            (ptTd.x - 7.dp.toPx()).coerceAtLeast(plot.left + 44.dp.toPx()),
            ySel - 5.dp.toPx(),
            palette.dewPoint,
            palette.labelBg,
            7.5f,
            alignRight = true
        )
        drawPillLabel(
            formatTempDisplay(simulation.simulatedTempC, tempUnit),
            (ptSimT.x + 7.dp.toPx()).coerceAtMost(plot.right - 44.dp.toPx()),
            ySel - 5.dp.toPx(),
            if (hasOffset) palette.simOffsetAccent else palette.tempExpert,
            palette.labelBg,
            7.5f
        )

        // Hodographe optionnel (OFF par défaut)
        if (showHodo && !isLowZoom) {
            val hodoSize = 72.dp.toPx()
            val pad = 8.dp.toPx()
            val cx = plot.right - hodoSize / 2f - pad
            val cy = plot.top + hodoSize / 2f + pad
            val rMax = hodoSize / 2f - 4.dp.toPx()
            val maxKt = max(60f, (levels.maxOfOrNull { it.windKt } ?: 50f) * 1.15f)
            drawCircle(palette.hodoBg, rMax + 4.dp.toPx(), Offset(cx, cy))
            drawCircle(palette.plotBorder, rMax + 4.dp.toPx(), Offset(cx, cy), style = Stroke(1.dp.toPx()))
            listOf(0.33f, 0.66f, 1.0f).forEach { frac ->
                drawCircle(palette.gridMajorLine, frac * rMax, Offset(cx, cy), style = Stroke(0.7.dp.toPx()))
            }
            drawLine(palette.gridMajorLine, Offset(cx - rMax, cy), Offset(cx + rMax, cy), 0.7.dp.toPx())
            drawLine(palette.gridMajorLine, Offset(cx, cy - rMax), Offset(cx, cy + rMax), 0.7.dp.toPx())
            for (i in 0 until levels.size - 1) {
                val a = levels[i]
                val b = levels[i + 1]
                val pa = Offset(cx + (a.uKt / maxKt) * rMax, cy - (a.vKt / maxKt) * rMax)
                val pb = Offset(cx + (b.uKt / maxKt) * rMax, cy - (b.vKt / maxKt) * rMax)
                val col = when {
                    a.altM < 2000f -> Color(0xFF66BB6A)
                    a.altM < 4000f -> Color(0xFFFFCA28)
                    a.altM < 7000f -> Color(0xFFFF7043)
                    else -> Color(0xFFAB47BC)
                }
                drawLine(col, pa, pb, strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            }
            drawIntoCanvas { canvas ->
                val pLbl = makePaint(palette.axisSubText, 6.8f, bold = true, align = Paint.Align.CENTER)
                canvas.nativeCanvas.drawText(hodoHeader, cx, cy + rMax + 11.dp.toPx(), pLbl)
            }
        }
    }

    drawRoundRect(
        color = palette.plotBorder,
        topLeft = Offset(plot.left, plot.top),
        size = Size(plot.width, plot.height),
        cornerRadius = CornerRadius(10.dp.toPx()),
        style = Stroke(1.dp.toPx())
    )

    // Axes gauche & bas
    val axisPressures = if (isLowZoom) listOf(950f, 900f, 850f, 800f, 750f, 700f, 650f)
    else listOf(900f, 850f, 700f, 600f, 500f, 400f, 300f, 200f)

    drawIntoCanvas { canvas ->
        val pAlt = makePaint(palette.axisText, 7.8f, bold = true, align = Paint.Align.RIGHT)
        val pP = makePaint(palette.axisSubText, 6.4f, align = Paint.Align.RIGHT)
        axisPressures.filter { it in pMin..pMax }.forEach { p ->
            val y = proj.yForP(p)
            if (y in (plot.top + 8.dp.toPx())..(plot.bottom - 8.dp.toPx()) && abs(y - ySel) > 22.dp.toPx()) {
                val altM = EmagramPhysics.interpolateAltAtPressure(levels, p).roundToInt()
                val altLbl = if (altM >= 10000) "${(altM / 1000f).roundToInt()} km" else "$altM m"
                canvas.nativeCanvas.drawText(altLbl, leftPad + leftAxisW - 5.dp.toPx(), y + 1.dp.toPx(), pAlt)
                canvas.nativeCanvas.drawText("${p.roundToInt()} hPa", leftPad + leftAxisW - 5.dp.toPx(), y + 9.dp.toPx(), pP)
            }
        }

        val pT = makePaint(palette.axisSubText, 8.0f, align = Paint.Align.CENTER)
        (-40..40 step 10).forEach { t ->
            val x = proj.xForTP(t.toFloat(), pMax)
            if (x in (plot.left + 10.dp.toPx())..(plot.right - 10.dp.toPx())) {
                val conv = UnitConverter.convertTemperature(t.toFloat(), tempUnit).roundToInt()
                canvas.nativeCanvas.drawText("$conv°", x, plot.bottom + 14.dp.toPx(), pT)
            }
        }

        val pHdr = makePaint(palette.axisSubText, 6.8f, bold = true, align = Paint.Align.CENTER)
        if (showCloudStrip) canvas.nativeCanvas.drawText(cloudHeader, plot.left - cloudW / 2f - 1.dp.toPx(), plot.bottom + 14.dp.toPx(), pHdr)
        canvas.nativeCanvas.drawText(windHeader, plot.right + windW / 2f, plot.bottom + 14.dp.toPx(), pHdr)
    }

    // Colonne de barbules
    val barbX = plot.right + 19.dp.toPx()
    drawLine(palette.plotBorder, Offset(barbX, plot.top + 6.dp.toPx()), Offset(barbX, plot.bottom - 6.dp.toPx()), 0.8.dp.toPx())
    var lastBarbY = -1000f
    levels.forEach { lv ->
        val y = proj.yForP(lv.pressureHpa)
        if (y !in (plot.top + 10.dp.toPx())..(plot.bottom - 10.dp.toPx())) return@forEach
        if (abs(y - ySel) < 18.dp.toPx() || abs(y - lastBarbY) < 22.dp.toPx()) return@forEach
        lastBarbY = y
        drawWindBarb(Offset(barbX, y), lv.windKt, lv.windDirDeg, palette.barbColor, 16.dp.toPx())
        drawIntoCanvas { canvas ->
            val pSpd = makePaint(windSpeedColor(lv.windSpeedMs, palette.isDark), 7.5f, bold = true, align = Paint.Align.RIGHT)
            canvas.nativeCanvas.drawText(formatWindValueOnly(lv.windSpeedMs, windUnit), size.width - rightPad - 1.dp.toPx(), y + 2.8.dp.toPx(), pSpd)
        }
    }

    // Pilules curseur strictement contenues dans leurs colonnes
    drawMarginCursorPill(
        topText = "${simulation.originAltM.roundToInt()} m",
        bottomText = "${simulation.originPressureHpa.roundToInt()} hPa",
        centerX = leftPad + leftAxisW / 2f,
        centerY = ySel,
        widthPx = leftAxisW - 2.dp.toPx(),
        palette = palette
    )
    drawMarginCursorPill(
        topText = formatWindValueUnit(simulation.windSpeedMs, windUnit),
        bottomText = "${simulation.windDirDeg.roundToInt()}°",
        centerX = plot.right + windW / 2f,
        centerY = ySel,
        widthPx = windW - 4.dp.toPx(),
        palette = palette
    )
}

private fun DrawScope.drawBuoyancyAreas(
    parcelPoints: List<Pair<Float, Float>>,
    levels: List<EmagramLevel>,
    proj: SkewTProjection,
    pMin: Float,
    palette: EmagramChartPalette
) {
    fun flush(poly: Path, back: MutableList<Offset>, color: Color) {
        if (back.size >= 2) {
            for (i in back.lastIndex downTo 0) poly.lineTo(back[i].x, back[i].y)
            poly.close()
            drawPath(poly, color = color)
        }
        poly.reset()
        back.clear()
    }

    val capePath = Path()
    val capeBack = mutableListOf<Offset>()
    var inCape = false
    val cinPath = Path()
    val cinBack = mutableListOf<Offset>()
    var inCin = false

    parcelPoints.forEach { (p, tp) ->
        if (p < pMin) return@forEach
        val te = EmagramPhysics.interpolateEnvTempAtPressure(levels, p)
        val pp = proj.point(tp, p)
        val ep = proj.point(te, p)
        val diff = tp - te
        if (diff > 0.05f) {
            if (inCin) { flush(cinPath, cinBack, palette.cinFill); inCin = false }
            if (!inCape) { capePath.moveTo(ep.x, ep.y); capePath.lineTo(pp.x, pp.y); inCape = true }
            else capePath.lineTo(pp.x, pp.y)
            capeBack.add(ep)
        } else if (diff < -0.05f && !inCape && capeBack.isEmpty()) {
            // CIN uniquement sous le LFC
            if (!inCin) { cinPath.moveTo(ep.x, ep.y); cinPath.lineTo(pp.x, pp.y); inCin = true }
            else cinPath.lineTo(pp.x, pp.y)
            cinBack.add(ep)
        } else {
            if (inCape) { flush(capePath, capeBack, palette.capeFill); inCape = false }
            if (inCin) { flush(cinPath, cinBack, palette.cinFill); inCin = false }
        }
    }
    if (inCape) flush(capePath, capeBack, palette.capeFill)
    if (inCin) flush(cinPath, cinBack, palette.cinFill)
}
