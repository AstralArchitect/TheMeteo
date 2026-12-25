/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.matthstudio.themeteo.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
private fun rememberTwinklePhase(animate: Boolean): Float {
    if (!animate) return 0.5f
    val transition = rememberInfiniteTransition(label = "seasonal_twinkle")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "twinkle_loop"
    )
    return phase
}

/**
 * Guirlande ou arche festive suspendue en haut de l'écran (non bloquante).
 * Ne modifie jamais l'arrière-plan météo et n'ajoute aucune particule météo (neige, pluie, etc.).
 */
@Composable
fun SeasonalTopGarland(
    seasonalTheme: SeasonalTheme,
    animate: Boolean,
    modifier: Modifier = Modifier
) {
    if (seasonalTheme == SeasonalTheme.NONE) return

    val twinkle = rememberTwinklePhase(animate)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(92.dp)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
        ) {
            val w = size.width
            val h = size.height

            when (seasonalTheme) {
            SeasonalTheme.NONE -> Unit

            SeasonalTheme.CHRISTMAS -> {
                val wireYLeft = h * 0.28f
                val wireYRight = h * 0.26f
                val sagY = h * 0.62f

                // Guirlande de sapin touffue (sans neige)
                val branchPath = Path().apply {
                    moveTo(-10f, wireYLeft)
                    quadraticTo(w * 0.5f, sagY, w + 10f, wireYRight)
                }
                drawPath(
                    path = branchPath,
                    color = Color(0xFF0E3D2A),
                    style = Stroke(width = 22f, cap = StrokeCap.Round)
                )
                drawPath(
                    path = branchPath,
                    color = Color(0xFF1B5E20),
                    style = Stroke(width = 14f, cap = StrokeCap.Round)
                )

                // Épines de sapin légères
                val pineCount = 26
                for (i in 0..pineCount) {
                    val t = i.toFloat() / pineCount
                    val pt = quadBezierPoint(
                        Offset(-10f, wireYLeft),
                        Offset(w * 0.5f, sagY),
                        Offset(w + 10f, wireYRight),
                        t
                    )
                    drawLine(
                        color = if (i % 2 == 0) Color(0xFF2E7D32) else Color(0xFF1B5E20),
                        start = pt,
                        end = Offset(pt.x - 9f, pt.y + 15f),
                        strokeWidth = 2.8f,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = if (i % 2 == 0) Color(0xFF388E3C) else Color(0xFF2E7D32),
                        start = pt,
                        end = Offset(pt.x + 9f, pt.y + 15f),
                        strokeWidth = 2.8f,
                        cap = StrokeCap.Round
                    )
                }

                // Petites boules de Noël suspendues (rouge & or) — pas au centre pour laisser la pancarte
                listOf(0.18f, 0.82f).forEachIndexed { idx, t ->
                    val pt = quadBezierPoint(
                        Offset(-10f, wireYLeft + 4f),
                        Offset(w * 0.5f, sagY + 8f),
                        Offset(w + 10f, wireYRight + 4f),
                        t
                    )
                    val ballCenter = Offset(pt.x, pt.y + 24f)
                    drawLine(Color(0xFFD4AF37), pt, ballCenter, strokeWidth = 1.6f)
                    val ballColor = if (idx % 2 == 0) Color(0xFFD32F2F) else Color(0xFFD4AF37)
                    drawCircle(ballColor, radius = 9.5f, center = ballCenter)
                    drawCircle(
                        Color.White.copy(alpha = 0.7f),
                        radius = 3f,
                        center = Offset(ballCenter.x - 3f, ballCenter.y - 3f)
                    )
                    drawRect(
                        color = Color(0xFFD4AF37),
                        topLeft = Offset(ballCenter.x - 3.5f, ballCenter.y - 12f),
                        size = Size(7f, 4f)
                    )
                }

                // Ampoules lumineuses multicolores
                val bulbColors = listOf(
                    Color(0xFFFF5252),
                    Color(0xFFFFD740),
                    Color(0xFF69F0AE),
                    Color(0xFF40C4FF),
                    Color(0xFFFFF8E1)
                )
                val bulbCount = 11
                for (i in 1 until bulbCount) {
                    val t = i.toFloat() / bulbCount
                    val pt = quadBezierPoint(
                        Offset(-10f, wireYLeft + 4f),
                        Offset(w * 0.5f, sagY + 10f),
                        Offset(w + 10f, wireYRight + 4f),
                        t
                    )
                    val color = bulbColors[i % bulbColors.size]
                    val glowAlpha = 0.52f + 0.35f * sin(twinkle + i * 0.9f)
                    val bulbCenter = Offset(pt.x, pt.y + 11f)
                    drawLine(Color(0xFF1F2A24), pt, bulbCenter, strokeWidth = 2f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(color.copy(alpha = glowAlpha), Color.Transparent),
                            center = bulbCenter,
                            radius = 24f
                        ),
                        center = bulbCenter,
                        radius = 24f
                    )
                    drawCircle(color, radius = 6.8f, center = bulbCenter)
                    drawCircle(
                        Color.White.copy(alpha = 0.85f),
                        radius = 2.2f,
                        center = Offset(bulbCenter.x - 2f, bulbCenter.y - 2f)
                    )
                }
            }

            SeasonalTheme.HALLOWEEN -> {
                // Toiles d'araignée dans les coins supérieurs
                drawSpiderWeb(Offset(0f, 0f), 102f, startAngleDeg = 0f, endAngleDeg = 90f)
                drawSpiderWeb(Offset(w, 0f), 102f, startAngleDeg = 90f, endAngleDeg = 180f)

                // Liane sombre suspendue
                val vinePath = Path().apply {
                    moveTo(-10f, h * 0.24f)
                    quadraticTo(w * 0.5f, h * 0.60f, w + 10f, h * 0.24f)
                }
                drawPath(
                    path = vinePath,
                    color = Color(0xFF1A0F24),
                    style = Stroke(width = 4f, cap = StrokeCap.Round)
                )

                // Petites chauves-souris et mini lanternes citrouille
                val items = 7
                for (i in 1 until items) {
                    val t = i.toFloat() / items
                    val pt = quadBezierPoint(
                        Offset(-10f, h * 0.24f),
                        Offset(w * 0.5f, h * 0.60f),
                        Offset(w + 10f, h * 0.24f),
                        t
                    )
                    val dropY = pt.y + if (i % 2 == 0) 19f else 12f
                    drawLine(Color(0xFF2D1B3D), pt, Offset(pt.x, dropY), strokeWidth = 1.6f)
                    if (i % 2 == 0) {
                        drawMiniLantern(Offset(pt.x, dropY + 7f), 10f, twinkle + i)
                    } else {
                        drawBatSilhouette(Offset(pt.x, dropY + 3f), 13f, Color(0xFF12081B))
                    }
                }
            }

            SeasonalTheme.NEW_YEAR -> {
                val cordPath = Path().apply {
                    moveTo(-10f, h * 0.26f)
                    quadraticTo(w * 0.5f, h * 0.60f, w + 10f, h * 0.26f)
                }
                drawPath(cordPath, Color(0xFFFFD54F).copy(alpha = 0.9f), style = Stroke(width = 2.8f))

                // Petits rubans / serpentins dorés ondulés
                listOf(0.14f, 0.42f, 0.64f, 0.88f).forEachIndexed { idx, t ->
                    val pt = quadBezierPoint(
                        Offset(-10f, h * 0.26f),
                        Offset(w * 0.5f, h * 0.60f),
                        Offset(w + 10f, h * 0.26f),
                        t
                    )
                    val ribbon = Path().apply {
                        moveTo(pt.x, pt.y)
                        cubicTo(
                            pt.x - 6f, pt.y + 10f,
                            pt.x + 8f, pt.y + 18f,
                            pt.x - 2f, pt.y + 28f
                        )
                    }
                    drawPath(
                        ribbon,
                        color = if (idx % 2 == 0) Color(0xFFFFD54F) else Color(0xFFE0E0E0),
                        style = Stroke(width = 2.2f, cap = StrokeCap.Round)
                    )
                }

                // Étoiles dorées et argentées scintillantes
                val starCount = 9
                for (i in 1 until starCount) {
                    val t = i.toFloat() / starCount
                    val pt = quadBezierPoint(
                        Offset(-10f, h * 0.26f),
                        Offset(w * 0.5f, h * 0.60f),
                        Offset(w + 10f, h * 0.26f),
                        t
                    )
                    val cordLen = if (i % 2 == 0) 24f else 13f
                    val starPos = Offset(pt.x, pt.y + cordLen)
                    val starColor = when (i % 3) {
                        0 -> Color(0xFFFFD700)
                        1 -> Color(0xFFF5F5F5)
                        else -> Color(0xFFFFE082)
                    }
                    val glow = 0.45f + 0.35f * sin(twinkle + i * 1.1f)
                    drawLine(starColor.copy(alpha = 0.75f), pt, starPos, strokeWidth = 1.5f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(starColor.copy(alpha = glow), Color.Transparent),
                            center = starPos,
                            radius = 20f
                        ),
                        center = starPos,
                        radius = 20f
                    )
                    drawFourPointStar(starPos, if (i % 2 == 0) 10.5f else 7.5f, starColor)
                }
            }

            SeasonalTheme.VALENTINES -> {
                val cordPath = Path().apply {
                    moveTo(-10f, h * 0.26f)
                    quadraticTo(w * 0.5f, h * 0.58f, w + 10f, h * 0.26f)
                }
                drawPath(cordPath, Color(0xFFF8BBD0), style = Stroke(width = 2.6f))

                val heartColors = listOf(Color(0xFFD81B60), Color(0xFFFF4081), Color(0xFFFFC1D6))
                val count = 9
                for (i in 1 until count) {
                    val t = i.toFloat() / count
                    val pt = quadBezierPoint(
                        Offset(-10f, h * 0.26f),
                        Offset(w * 0.5f, h * 0.58f),
                        Offset(w + 10f, h * 0.26f),
                        t
                    )
                    val heartPos = Offset(pt.x, pt.y + if (i % 2 == 0) 14f else 20f)
                    drawLine(Color(0xFFF8BBD0), pt, heartPos, strokeWidth = 1.5f)
                    drawHeart(heartPos, if (i % 2 == 0) 10.5f else 8.5f, heartColors[i % heartColors.size])
                }
            }

            SeasonalTheme.SPRING_EASTER -> {
                // Branches de cerisier sakura venant des deux coins
                val leftBranch = Path().apply {
                    moveTo(-10f, h * 0.22f)
                    cubicTo(w * 0.14f, h * 0.44f, w * 0.28f, h * 0.26f, w * 0.41f, h * 0.42f)
                }
                val rightBranch = Path().apply {
                    moveTo(w + 10f, h * 0.22f)
                    cubicTo(w * 0.86f, h * 0.44f, w * 0.72f, h * 0.26f, w * 0.59f, h * 0.42f)
                }
                drawPath(leftBranch, Color(0xFF5D4037), style = Stroke(width = 7f, cap = StrokeCap.Round))
                drawPath(rightBranch, Color(0xFF5D4037), style = Stroke(width = 7f, cap = StrokeCap.Round))

                // Deux petits œufs de Pâques pastel suspendus
                val leftEggAnchor = Offset(w * 0.21f, h * 0.34f)
                val rightEggAnchor = Offset(w * 0.79f, h * 0.34f)
                drawLine(Color(0xFFF8BBD0), leftEggAnchor, Offset(leftEggAnchor.x, leftEggAnchor.y + 18f), strokeWidth = 1.5f)
                drawEasterEgg(Offset(leftEggAnchor.x, leftEggAnchor.y + 26f), 8.5f, Color(0xFFF8BBD0), Color(0xFFFFF59D))
                drawLine(Color(0xFFB2DFDB), rightEggAnchor, Offset(rightEggAnchor.x, rightEggAnchor.y + 18f), strokeWidth = 1.5f)
                drawEasterEgg(Offset(rightEggAnchor.x, rightEggAnchor.y + 26f), 8.5f, Color(0xFFB2DFDB), Color(0xFFFFCCBC))

                val blossoms = listOf(
                    Offset(w * 0.06f, h * 0.29f) to 12.5f,
                    Offset(w * 0.15f, h * 0.38f) to 10.5f,
                    Offset(w * 0.28f, h * 0.31f) to 10f,
                    Offset(w * 0.36f, h * 0.39f) to 9f,
                    Offset(w * 0.94f, h * 0.29f) to 12.5f,
                    Offset(w * 0.85f, h * 0.38f) to 10.5f,
                    Offset(w * 0.72f, h * 0.31f) to 10f,
                    Offset(w * 0.64f, h * 0.39f) to 9f
                )
                blossoms.forEachIndexed { idx, (pos, r) ->
                    val leafOffset = Offset(pos.x + (if (idx < 4) 10f else -10f), pos.y + 7f)
                    drawOval(
                        color = Color(0xFF66BB6A),
                        topLeft = Offset(leafOffset.x - 7f, leafOffset.y - 3.5f),
                        size = Size(14f, 7f)
                    )
                    drawSakuraBlossom(
                        center = pos,
                        radius = r,
                        petalColor = if (idx % 2 == 0) Color(0xFFFFC1E3) else Color(0xFFF48FB1),
                        centerColor = Color(0xFFFFD54F)
                    )
                }
            }
        }
        }

        SeasonalGreetingSign(
            seasonalTheme = seasonalTheme,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 41.dp)
        )
    }
}

private data class SeasonalSignStyle(
    val textResId: Int,
    val backgroundColor: Color,
    val borderColor: Color,
    val textColor: Color,
    val cordColor: Color
)

/**
 * Petite pancarte festive suspendue au centre de la guirlande supérieure.
 */
@Composable
fun SeasonalGreetingSign(
    seasonalTheme: SeasonalTheme,
    modifier: Modifier = Modifier
) {
    val style = when (seasonalTheme) {
        SeasonalTheme.NONE -> return
        SeasonalTheme.CHRISTMAS -> SeasonalSignStyle(
            textResId = R.string.seasonal_greeting_christmas,
            backgroundColor = Color(0xFF8E1B1B),
            borderColor = Color(0xFFD4AF37),
            textColor = Color(0xFFFFF8E1),
            cordColor = Color(0xFFD4AF37)
        )
        SeasonalTheme.HALLOWEEN -> SeasonalSignStyle(
            textResId = R.string.seasonal_greeting_halloween,
            backgroundColor = Color(0xFF1F122B),
            borderColor = Color(0xFFFF9800),
            textColor = Color(0xFFFFE0B2),
            cordColor = Color(0xFFFF9800).copy(alpha = 0.85f)
        )
        SeasonalTheme.NEW_YEAR -> SeasonalSignStyle(
            textResId = R.string.seasonal_greeting_new_year,
            backgroundColor = Color(0xFF14182B),
            borderColor = Color(0xFFFFD54F),
            textColor = Color(0xFFFFF8E1),
            cordColor = Color(0xFFFFD54F)
        )
        SeasonalTheme.VALENTINES -> SeasonalSignStyle(
            textResId = R.string.seasonal_greeting_valentines,
            backgroundColor = Color(0xFF880E4F),
            borderColor = Color(0xFFF8BBD0),
            textColor = Color(0xFFFFF0F5),
            cordColor = Color(0xFFF8BBD0)
        )
        SeasonalTheme.SPRING_EASTER -> SeasonalSignStyle(
            textResId = R.string.seasonal_greeting_spring_easter,
            backgroundColor = Color(0xFFFFF3F7),
            borderColor = Color(0xFFF48FB1),
            textColor = Color(0xFF5D4037),
            cordColor = Color(0xFFF48FB1)
        )
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.TopCenter
    ) {
        // Cordelette en V reliant le centre de la guirlande à la pancarte
        Canvas(
            modifier = Modifier
                .size(width = 64.dp, height = 16.dp)
        ) {
            val topCenter = Offset(size.width / 2f, 0f)
            val leftAnchor = Offset(size.width * 0.12f, size.height)
            val rightAnchor = Offset(size.width * 0.88f, size.height)
            drawLine(style.cordColor, topCenter, leftAnchor, strokeWidth = 3f, cap = StrokeCap.Round)
            drawLine(style.cordColor, topCenter, rightAnchor, strokeWidth = 3f, cap = StrokeCap.Round)
            drawCircle(style.borderColor, radius = 4f, center = topCenter)
        }

        Surface(
            modifier = Modifier.padding(top = 13.dp),
            shape = RoundedCornerShape(8.dp),
            color = style.backgroundColor.copy(alpha = 0.94f),
            border = BorderStroke(1.2.dp, style.borderColor.copy(alpha = 0.9f)),
            shadowElevation = 4.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(style.textResId),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.3.sp
                    ),
                    color = style.textColor,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        }
    }
}

/**
 * Petite décoration incrustée sur les coins supérieurs des cartes [BentoCard].
 * Aucune neige ni élément météo n'est ajouté pour éviter toute confusion.
 */
@Composable
fun SeasonalCardOverlay(
    seasonalTheme: SeasonalTheme,
    modifier: Modifier = Modifier
) {
    if (seasonalTheme == SeasonalTheme.NONE) return

    Canvas(modifier = modifier) {
        val w = size.width

        when (seasonalTheme) {
            SeasonalTheme.NONE -> Unit

            SeasonalTheme.CHRISTMAS -> {
                // Petite étoile dorée dans le coin supérieur gauche
                drawFourPointStar(Offset(18f, 15f), 6.5f, Color(0xFFD4AF37))
                // Brin de sapin + feuilles de houx et baies rouges dans le coin supérieur droit
                val hx = w - 22f
                val hy = 15f
                drawLine(Color(0xFF1B5E20), Offset(hx - 18f, hy - 3f), Offset(hx + 6f, hy + 2f), strokeWidth = 2.5f, cap = StrokeCap.Round)
                drawOval(Color(0xFF2E7D32), Offset(hx - 12f, hy - 4f), Size(12f, 6.5f))
                drawOval(Color(0xFF388E3C), Offset(hx, hy - 4f), Size(12f, 6.5f))
                drawCircle(Color(0xFFD32F2F), 3.3f, Offset(hx - 1.5f, hy + 1f))
                drawCircle(Color(0xFFD32F2F), 3.3f, Offset(hx + 3.5f, hy + 1.5f))
                drawCircle(Color(0xFFB71C1C), 3f, Offset(hx + 1f, hy - 2.5f))
            }

            SeasonalTheme.HALLOWEEN -> {
                // Petite toile d'araignée dans le coin gauche
                drawSpiderWeb(Offset(0f, 0f), 38f, 0f, 90f, alpha = 0.32f)
                // Citrouille lumineuse (Jack-o'-lantern) dans le coin supérieur droit
                drawPumpkin(Offset(w - 22f, 18f), 11f)
            }

            SeasonalTheme.NEW_YEAR -> {
                drawFourPointStar(Offset(w - 20f, 15f), 7f, Color(0xFFD4AF37))
                drawFourPointStar(Offset(w - 34f, 22f), 4.2f, Color(0xFFFFCA28))
                drawFourPointStar(Offset(20f, 15f), 4.5f, Color(0xFF40C4FF).copy(alpha = 0.8f))
                // Mini confettis décoratifs en haut
                rotate(degrees = 24f, pivot = Offset(w * 0.5f - 18f, 8f)) {
                    drawRoundRect(
                        color = Color(0xFFD4AF37).copy(alpha = 0.85f),
                        topLeft = Offset(w * 0.5f - 22f, 6f),
                        size = Size(8f, 3.5f),
                        cornerRadius = CornerRadius(1.5f, 1.5f)
                    )
                }
                rotate(degrees = -18f, pivot = Offset(w * 0.5f + 16f, 9f)) {
                    drawRoundRect(
                        color = Color(0xFFE040FB).copy(alpha = 0.75f),
                        topLeft = Offset(w * 0.5f + 12f, 7f),
                        size = Size(7f, 3.5f),
                        cornerRadius = CornerRadius(1.5f, 1.5f)
                    )
                }
            }

            SeasonalTheme.VALENTINES -> {
                drawHeart(Offset(w - 20f, 16f), 7f, Color(0xFFD81B60).copy(alpha = 0.9f))
                drawHeart(Offset(w - 32f, 12f), 4.5f, Color(0xFFFF80AB).copy(alpha = 0.88f))
            }

            SeasonalTheme.SPRING_EASTER -> {
                // Petit œuf de Pâques pastel en haut à gauche
                drawEasterEgg(Offset(18f, 16f), 6.5f, Color(0xFFB2DFDB), Color(0xFFFFF59D))
                // Fleur de cerisier sakura en haut à droite
                drawOval(Color(0xFF66BB6A), Offset(w - 32f, 13f), Size(10f, 5f))
                drawSakuraBlossom(Offset(w - 20f, 16f), 7.5f, Color(0xFFF48FB1), Color(0xFFFFD54F))
            }
        }
    }
}

// --- Helpers de dessin géométrique ---

private fun quadBezierPoint(p0: Offset, p1: Offset, p2: Offset, t: Float): Offset {
    val inv = 1f - t
    val x = inv * inv * p0.x + 2f * inv * t * p1.x + t * t * p2.x
    val y = inv * inv * p0.y + 2f * inv * t * p1.y + t * t * p2.y
    return Offset(x, y)
}

private fun DrawScope.drawBatSilhouette(center: Offset, wingSpan: Float, color: Color) {
    val w = wingSpan
    val h = wingSpan * 0.45f
    val path = Path().apply {
        moveTo(center.x, center.y - h * 0.25f)
        cubicTo(
            center.x - w * 0.35f, center.y - h * 0.95f,
            center.x - w * 0.8f, center.y - h * 0.55f,
            center.x - w, center.y + h * 0.1f
        )
        quadraticTo(center.x - w * 0.65f, center.y - h * 0.05f, center.x - w * 0.48f, center.y + h * 0.35f)
        quadraticTo(center.x - w * 0.25f, center.y + h * 0.05f, center.x, center.y + h * 0.42f)
        quadraticTo(center.x + w * 0.25f, center.y + h * 0.05f, center.x + w * 0.48f, center.y + h * 0.35f)
        quadraticTo(center.x + w * 0.65f, center.y - h * 0.05f, center.x + w, center.y + h * 0.1f)
        cubicTo(
            center.x + w * 0.8f, center.y - h * 0.55f,
            center.x + w * 0.35f, center.y - h * 0.95f,
            center.x, center.y - h * 0.25f
        )
        close()
    }
    drawPath(path, color)
}

private fun DrawScope.drawSpiderWeb(
    origin: Offset,
    radius: Float,
    startAngleDeg: Float,
    endAngleDeg: Float,
    alpha: Float = 0.42f
) {
    val webColor = Color.White.copy(alpha = alpha)
    val spokes = 5
    for (i in 0..spokes) {
        val deg = startAngleDeg + (endAngleDeg - startAngleDeg) * (i.toFloat() / spokes)
        val rad = deg * PI / 180.0
        val end = Offset(
            origin.x + (cos(rad) * radius).toFloat(),
            origin.y + (sin(rad) * radius).toFloat()
        )
        drawLine(webColor, origin, end, strokeWidth = 1.4f)
    }
    listOf(0.35f, 0.65f, 0.92f).forEach { ring ->
        val r = radius * ring
        for (i in 0 until spokes) {
            val a1 = (startAngleDeg + (endAngleDeg - startAngleDeg) * (i.toFloat() / spokes)) * PI / 180.0
            val a2 = (startAngleDeg + (endAngleDeg - startAngleDeg) * ((i + 1).toFloat() / spokes)) * PI / 180.0
            val p1 = Offset(origin.x + (cos(a1) * r).toFloat(), origin.y + (sin(a1) * r).toFloat())
            val p2 = Offset(origin.x + (cos(a2) * r).toFloat(), origin.y + (sin(a2) * r).toFloat())
            val mid = Offset((p1.x + p2.x) * 0.5f, (p1.y + p2.y) * 0.5f)
            val pull = Offset(
                origin.x + (mid.x - origin.x) * 0.84f,
                origin.y + (mid.y - origin.y) * 0.84f
            )
            val path = Path().apply {
                moveTo(p1.x, p1.y)
                quadraticTo(pull.x, pull.y, p2.x, p2.y)
            }
            drawPath(path, webColor, style = Stroke(width = 1.2f))
        }
    }
}

private fun DrawScope.drawMiniLantern(center: Offset, radius: Float, phase: Float) {
    val glowAlpha = 0.45f + 0.25f * sin(phase.toDouble()).toFloat()
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFF9800).copy(alpha = glowAlpha), Color.Transparent),
            center = center,
            radius = radius * 2.4f
        ),
        center = center,
        radius = radius * 2.4f
    )
    drawPumpkin(center, radius)
}

private fun DrawScope.drawPumpkin(center: Offset, r: Float) {
    drawLine(
        color = Color(0xFF4CAF50),
        start = Offset(center.x, center.y - r * 0.65f),
        end = Offset(center.x + r * 0.18f, center.y - r * 1.15f),
        strokeWidth = r * 0.26f,
        cap = StrokeCap.Round
    )
    drawOval(
        color = Color(0xFFE65100),
        topLeft = Offset(center.x - r * 1.15f, center.y - r * 0.72f),
        size = Size(r * 2.3f, r * 1.5f)
    )
    drawOval(
        color = Color(0xFFFF9800),
        topLeft = Offset(center.x - r * 0.62f, center.y - r * 0.78f),
        size = Size(r * 1.24f, r * 1.6f)
    )
    val glow = Color(0xFFFFEE58)
    val leftEye = Path().apply {
        moveTo(center.x - r * 0.52f, center.y - r * 0.05f)
        lineTo(center.x - r * 0.16f, center.y - r * 0.05f)
        lineTo(center.x - r * 0.34f, center.y - r * 0.42f)
        close()
    }
    val rightEye = Path().apply {
        moveTo(center.x + r * 0.16f, center.y - r * 0.05f)
        lineTo(center.x + r * 0.52f, center.y - r * 0.05f)
        lineTo(center.x + r * 0.34f, center.y - r * 0.42f)
        close()
    }
    drawPath(leftEye, glow)
    drawPath(rightEye, glow)
    val smile = Path().apply {
        moveTo(center.x - r * 0.56f, center.y + r * 0.2f)
        lineTo(center.x - r * 0.28f, center.y + r * 0.46f)
        lineTo(center.x, center.y + r * 0.28f)
        lineTo(center.x + r * 0.28f, center.y + r * 0.46f)
        lineTo(center.x + r * 0.56f, center.y + r * 0.2f)
    }
    drawPath(smile, glow, style = Stroke(width = r * 0.18f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.drawEasterEgg(center: Offset, r: Float, baseColor: Color, stripeColor: Color) {
    drawOval(
        color = baseColor,
        topLeft = Offset(center.x - r * 0.78f, center.y - r),
        size = Size(r * 1.56f, r * 2f)
    )
    drawLine(
        color = stripeColor,
        start = Offset(center.x - r * 0.65f, center.y - r * 0.12f),
        end = Offset(center.x + r * 0.65f, center.y - r * 0.12f),
        strokeWidth = r * 0.24f,
        cap = StrokeCap.Round
    )
    drawCircle(Color.White.copy(alpha = 0.85f), r * 0.16f, Offset(center.x - r * 0.25f, center.y + r * 0.34f))
    drawCircle(Color.White.copy(alpha = 0.85f), r * 0.16f, Offset(center.x + r * 0.25f, center.y + r * 0.34f))
}

private fun DrawScope.drawFourPointStar(center: Offset, radius: Float, color: Color) {
    val inner = radius * 0.28f
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        lineTo(center.x + inner, center.y - inner)
        lineTo(center.x + radius, center.y)
        lineTo(center.x + inner, center.y + inner)
        lineTo(center.x, center.y + radius)
        lineTo(center.x - inner, center.y + inner)
        lineTo(center.x - radius, center.y)
        lineTo(center.x - inner, center.y - inner)
        close()
    }
    drawPath(path, color)
}

private fun DrawScope.drawHeart(center: Offset, size: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y + size * 0.68f)
        cubicTo(
            center.x - size * 1.15f, center.y + size * 0.05f,
            center.x - size * 0.85f, center.y - size * 0.9f,
            center.x, center.y - size * 0.28f
        )
        cubicTo(
            center.x + size * 0.85f, center.y - size * 0.9f,
            center.x + size * 1.15f, center.y + size * 0.05f,
            center.x, center.y + size * 0.68f
        )
        close()
    }
    drawPath(path, color)
}

private fun DrawScope.drawSakuraBlossom(center: Offset, radius: Float, petalColor: Color, centerColor: Color) {
    for (i in 0 until 5) {
        val deg = i * 72f
        rotate(degrees = deg, pivot = center) {
            drawOval(
                color = petalColor,
                topLeft = Offset(center.x - radius * 0.36f, center.y - radius * 1.05f),
                size = Size(radius * 0.72f, radius * 0.95f)
            )
        }
    }
    drawCircle(centerColor, radius = radius * 0.26f, center = center)
}
