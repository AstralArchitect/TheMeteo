/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.forecastMainActivity

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WbCloudy
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import com.airbnb.lottie.LottieCompositionFactory
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import fr.matthstudio.themeteo.AppStateManager
import fr.matthstudio.themeteo.TheMeteo
import kotlinx.coroutines.launch
import kotlin.math.hypot
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.ZonedDateTime

fun getLottieIconPath(word: SimpleWeatherWord, isNight: Boolean = false, darkTheme: Boolean = false): String {
    val baseFolder = if (darkTheme) "icons/weather/dark/" else "icons/weather/light/"
    return baseFolder + when (word) {
        SimpleWeatherWord.SUNNY -> if (isNight) "clear-night.json" else "clear-day.json"
        SimpleWeatherWord.MOSTLY_CLEAR -> if (isNight) "mostly-clear-night.json" else "mostly-clear-day.json"
        SimpleWeatherWord.PARTLY_CLOUDY -> if (isNight) "partly-cloudy-night.json" else "partly-cloudy-day.json"
        SimpleWeatherWord.VEILED -> if (isNight) "veiled-night.json" else "veiled-day.json"
        SimpleWeatherWord.CLOUDY -> "cloudy.json"
        SimpleWeatherWord.FREEZING_FOG -> "freezing-fog.json"
        SimpleWeatherWord.FOGGY -> "fog.json"//if (isNight) "fog-night.json" else "fog-day.json"
        SimpleWeatherWord.MIST -> if (isNight) "mist-night.json" else "mist-day.json"
        SimpleWeatherWord.DRIZZLY -> "drizzle.json"
        SimpleWeatherWord.RAINY1 -> "rain.json"
        SimpleWeatherWord.RAINY2 -> "extreme-rain.json"
        SimpleWeatherWord.RAIN_SHOWER, SimpleWeatherWord.RAIN_SHOWER1 -> if (isNight) "showers-night.json" else "showers-day.json"
        SimpleWeatherWord.RAIN_SHOWER2 -> if (isNight) "extreme-shower-night.json" else "extreme-shower-day.json"
        SimpleWeatherWord.HAIL -> "hail.json"
        SimpleWeatherWord.SNOWY1 -> "snow.json"
        SimpleWeatherWord.SNOWY2 -> "overcast-snow.json"
        SimpleWeatherWord.SNOWY3 -> "extreme-snow.json"
        SimpleWeatherWord.SNOWY_MIX -> "sleet.json"
        SimpleWeatherWord.STORMY -> "thunderstorms-rain.json"
        SimpleWeatherWord.STORMY_HAIL -> "thunderstorms-hail.json"
        SimpleWeatherWord.EXTREME_STORMY -> "severe-thunderstorm-extreme.json"
        SimpleWeatherWord.EXTREME_STORMY_HAIL -> "thunderstorms-extreme-hail.json"
    }
}

@Composable
fun LottieWeatherIcon(
    iconPath: String,
    animate: Boolean,
    modifier: Modifier = Modifier,
    interactiveBounce: Boolean = true
) {
    val isPreview = LocalInspectionMode.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val composition = if (isPreview) {
        remember(iconPath) {
            try {
                context.assets.open(iconPath).use { stream ->
                    LottieCompositionFactory.fromJsonInputStreamSync(stream, iconPath).value
                }
            } catch (e: Exception) {
                null
            }
        }
    } else {
        val asyncComp by rememberLottieComposition(
            LottieCompositionSpec.Asset(iconPath),
            cacheKey = iconPath
        )
        asyncComp
    }

    val isBatterySaverActive by AppStateManager.isBatterySaverActive.collectAsState()
    val shouldAnimate = animate && !isBatterySaverActive

    val bounceScale = remember { Animatable(1f) }
    val bounceRotation = remember { Animatable(0f) }
    var bounceDirection by remember { mutableIntStateOf(1) }

    val bounceModifier = if (!isPreview && shouldAnimate && interactiveBounce) {
        modifier
            .graphicsLayer {
                scaleX = bounceScale.value
                scaleY = bounceScale.value
                rotationZ = bounceRotation.value
            }
            .pointerInput(shouldAnimate, interactiveBounce) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val up = waitForUpOrCancellation()
                    if (up != null) {
                        val dx = up.position.x - down.position.x
                        val dy = up.position.y - down.position.y
                        if (hypot(dx, dy) < viewConfiguration.touchSlop) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val targetRot = 12f * bounceDirection
                            bounceDirection = -bounceDirection
                            scope.launch {
                                bounceScale.snapTo(1f)
                                bounceScale.animateTo(1.24f, animationSpec = tween(durationMillis = 100))
                                bounceScale.animateTo(
                                    targetValue = 1f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                )
                            }
                            scope.launch {
                                bounceRotation.snapTo(0f)
                                bounceRotation.animateTo(targetRot, animationSpec = tween(durationMillis = 100))
                                bounceRotation.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                )
                            }
                            val statsRepo = (context.applicationContext as? TheMeteo)?.container?.userStatsRepository
                            if (statsRepo != null) {
                                scope.launch { statsRepo.incrementIconBounce() }
                            }
                        }
                    }
                }
            }
    } else {
        modifier
    }

    if (isPreview) {
        if (composition != null) {
            LottieAnimation(
                composition = composition,
                progress = { 0.25f },
                modifier = modifier
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.WbCloudy,
                contentDescription = null,
                modifier = modifier,
                tint = MaterialTheme.colorScheme.primary
            )
        }
    } else {
        if (shouldAnimate) {
            val progress by animateLottieCompositionAsState(
                composition = composition,
                isPlaying = true,
                iterations = LottieConstants.IterateForever
            )

            LottieAnimation(
                composition = composition,
                progress = { progress },
                modifier = bounceModifier
            )
        } else {
            LottieAnimation(
                composition = composition,
                progress = { 0.25f },
                modifier = modifier
            )
        }
    }
}

// Helper function to convert ISO8601 string (e.g., "2024-05-30T05:58:00+02:00") to LocalDateTime
fun String.toEventLocalDateTime(appContext: Context): LocalDateTime? {
    return try {
        // Try parsing with timezone offset (OffsetDateTime) and convert to system local time
        OffsetDateTime.parse(this).atZoneSameInstant(java.time.ZoneId.systemDefault()).toLocalDateTime()
    } catch (e: Exception) {
        try {
            // Fallback: ZonedDateTime (if zone ID is used) and convert to system local time
            ZonedDateTime.parse(this).withZoneSameInstant(java.time.ZoneId.systemDefault()).toLocalDateTime()
        } catch (e2: Exception) {
            try {
                // Fallback: Simple LocalDateTime (if no offset/zone is included)
                LocalDateTime.parse(this)
            } catch (e3: Exception) {
                // Handle parsing error
                (appContext as TheMeteo).container.telemetryManager.logException(e3)
                null
            }
        }
    }
}

/**
 * Parse une chaîne ISO-8601 en LocalDateTime exprimée strictement en UTC (indépendant du fuseau de l'appareil).
 */
fun String.toUtcLocalDateTime(): LocalDateTime? {
    return runCatching {
        OffsetDateTime.parse(this).withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime()
    }.recoverCatching {
        Instant.parse(this).atOffset(ZoneOffset.UTC).toLocalDateTime()
    }.recoverCatching {
        ZonedDateTime.parse(this).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime()
    }.recoverCatching {
        LocalDateTime.parse(this)
    }.getOrNull()
}