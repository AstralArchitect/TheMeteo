/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.forecastMainActivity

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.view.Surface as ViewSurface
import android.util.Log
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.House
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.ExploreOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Flood
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.SatelliteAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SevereCold
import androidx.compose.material.icons.rounded.Terrain
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Tsunami
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Water
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.GlanceAppWidgetManager
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberMultiplePermissionsState
import com.google.accompanist.permissions.rememberPermissionState
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap as GmsGoogleMap
import com.google.android.gms.maps.GoogleMapOptions
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MapColorScheme
import com.google.maps.android.compose.ComposeMapColorScheme
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapType
import com.google.maps.android.compose.TileOverlay
import com.google.maps.android.compose.rememberCameraPositionState
import fr.matthstudio.themeteo.AppStateManager
import fr.matthstudio.themeteo.BuildConfig
import fr.matthstudio.themeteo.GeocodingResult
import fr.matthstudio.themeteo.SearchState
import fr.matthstudio.themeteo.LocationIdentifier
import fr.matthstudio.themeteo.R
import fr.matthstudio.themeteo.ShortTermStepUI
import fr.matthstudio.themeteo.TheMeteo
import fr.matthstudio.themeteo.UserSettings
import fr.matthstudio.themeteo.WeatherDataState
import fr.matthstudio.themeteo.WeatherService
import fr.matthstudio.themeteo.ui.ConfidenceFractionBadge
import fr.matthstudio.themeteo.ui.TheMeteoDialog
import fr.matthstudio.themeteo.ui.rememberCanUseBlur
import fr.matthstudio.themeteo.data.DailyForecastUI
import fr.matthstudio.themeteo.data.resolvePrecipitationDisplay
import fr.matthstudio.themeteo.data.GpsCoordinates
import fr.matthstudio.themeteo.data.SavedLocation
import fr.matthstudio.themeteo.data.TemperatureUnit
import fr.matthstudio.themeteo.data.WindUnit
import fr.matthstudio.themeteo.data.sameCoordinatesAs
import fr.matthstudio.themeteo.dayGraphsActivity.GenericGraphGlobal
import fr.matthstudio.themeteo.dayGraphsActivity.GraphType
import fr.matthstudio.themeteo.dayGraphsActivity.WeatherIconGraphGlobal
import fr.matthstudio.themeteo.dayGraphsActivity.effectiveSnowfall
import fr.matthstudio.themeteo.matchesLocation
import fr.matthstudio.themeteo.rainMapActivity.RadarBitmapTileProvider
import fr.matthstudio.themeteo.rainMapActivity.RadarPreviewData
import fr.matthstudio.themeteo.utilClasses.FullSunData
import fr.matthstudio.themeteo.utilClasses.PhaseType
import fr.matthstudio.themeteo.utilClasses.UnitConverter
import fr.matthstudio.themeteo.utilClasses.toDailyPrecipString
import fr.matthstudio.themeteo.utilClasses.toSmartString
import fr.matthstudio.themeteo.widget.DailyWeatherWidget
import fr.matthstudio.themeteo.widget.TodayTomorrowWeatherWidget
import fr.matthstudio.themeteo.widget.WeatherWidget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Date
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToLong
import kotlin.math.sign
import kotlin.math.sin

/**
 * Énumération pour représenter les conditions météo de manière simple et robuste.
 */
enum class SimpleWeatherWord {
    EXTREME_STORMY_HAIL,
    EXTREME_STORMY,
    STORMY_HAIL,
    STORMY,  // Orageux + pluie
    HAIL,         // Grêle
    SNOWY1,        // Neigeux
    SNOWY2,        // Neige
    SNOWY3,        // Neige forte
    SNOWY_MIX,    // Neige et pluie
    RAIN_SHOWER,      // Averse
    RAIN_SHOWER1,     // Averse faible
    RAIN_SHOWER2,     // Forte averse
    RAINY2,       // Pluvieux
    RAINY1,       // Pluvieux
    DRIZZLY,      // Bruine
    MIST,         // Brume
    FREEZING_FOG, // Brouillard givrant
    FOGGY,        // Brouillard
    CLOUDY,       // Nuageux
    VEILED,       // Ciel voilé
    PARTLY_CLOUDY,
    MOSTLY_CLEAR,
    SUNNY,        // Ensoleillé
}

data class SimpleWeather (
    var sentence: String,
    var word: SimpleWeatherWord?,
    var image: ImageBitmap? = null
)

fun SimpleWeatherWord.isStorm(): Boolean {
    return this == SimpleWeatherWord.STORMY ||
            this == SimpleWeatherWord.STORMY_HAIL ||
            this == SimpleWeatherWord.EXTREME_STORMY ||
            this == SimpleWeatherWord.EXTREME_STORMY_HAIL
}

fun SimpleWeatherWord.isPrecipitation(): Boolean {
    return this == SimpleWeatherWord.RAINY1 ||
            this == SimpleWeatherWord.RAINY2 ||
            this == SimpleWeatherWord.DRIZZLY ||
            this == SimpleWeatherWord.SNOWY1 ||
            this == SimpleWeatherWord.SNOWY2 ||
            this == SimpleWeatherWord.SNOWY3 ||
            this == SimpleWeatherWord.SNOWY_MIX ||
            this == SimpleWeatherWord.HAIL ||
            this == SimpleWeatherWord.RAIN_SHOWER ||
            this == SimpleWeatherWord.RAIN_SHOWER1 ||
            this == SimpleWeatherWord.RAIN_SHOWER2 ||
            this.isStorm()
}

fun weatherCodeToSimpleWord(code: Int?): SimpleWeatherWord? {
    if (code == null || code < 0) return null
    return when (code) {
        0 -> SimpleWeatherWord.SUNNY
        1 -> SimpleWeatherWord.MOSTLY_CLEAR
        2 -> SimpleWeatherWord.PARTLY_CLOUDY
        3 -> SimpleWeatherWord.CLOUDY                 // Overcast
        4 -> SimpleWeatherWord.VEILED                 // Ciel voilé
        5 -> SimpleWeatherWord.MIST                   // Mist
        in 10..12 -> SimpleWeatherWord.FOGGY     // Mist/Shallow fog
        in 13..19 -> SimpleWeatherWord.CLOUDY    // Lightning, Squalls, etc.
        in 40..47 -> SimpleWeatherWord.FOGGY     // Fog
        48, 49 -> SimpleWeatherWord.FREEZING_FOG // Freezing fog
        in 50..59 -> SimpleWeatherWord.DRIZZLY   // Drizzle
        60, 61 -> SimpleWeatherWord.RAINY1       // Pluie faible continue
        62, 63 -> SimpleWeatherWord.RAINY1       // Pluie modérée continue
        64, 65 -> SimpleWeatherWord.RAINY2       // Pluie forte continue
        66, 67 -> SimpleWeatherWord.RAINY2       // Pluie congelante
        68, 69 -> SimpleWeatherWord.SNOWY_MIX    // Pluie et neige mêlées
        70, 71 -> SimpleWeatherWord.SNOWY1            // Neige continue faible (intermittente/continue)
        72, 73 -> SimpleWeatherWord.SNOWY2            // Neige continue modérée (intermittente/continue)
        74, 75 -> SimpleWeatherWord.SNOWY3            // Neige continue forte (intermittente/continue)
        in 76..79 -> SimpleWeatherWord.SNOWY_MIX      // Cristaux de glace / neige en grains / grésil
        80 -> SimpleWeatherWord.RAIN_SHOWER1          // Averse de pluie faible
        81 -> SimpleWeatherWord.RAIN_SHOWER1          // Averse de pluie modérée
        82 -> SimpleWeatherWord.RAIN_SHOWER2          // Forte averse de pluie / grain
        83, 84 -> SimpleWeatherWord.SNOWY_MIX         // Averses de pluie et neige mêlées
        85 -> SimpleWeatherWord.SNOWY1                // Averse de neige faible
        86 -> SimpleWeatherWord.SNOWY3                // Averse de neige modérée/forte
        in 87..90 -> SimpleWeatherWord.HAIL      // Hail showers
        in 91..94 -> SimpleWeatherWord.STORMY    // Thunderstorm with rain
        95 -> SimpleWeatherWord.STORMY
        96 -> SimpleWeatherWord.STORMY_HAIL
        97, 98 -> SimpleWeatherWord.EXTREME_STORMY
        99 -> SimpleWeatherWord.EXTREME_STORMY_HAIL
        else -> SimpleWeatherWord.SUNNY               // Fallback for unknown codes
    }
}

enum class PrecipitationAlertPhase {
    RAIN,
    SNOW,
    MIXED,
    FREEZING_RAIN
}

fun resolvePrecipitationAlertPhase(step: ShortTermStepUI?): PrecipitationAlertPhase {
    if (step == null) return PrecipitationAlertPhase.RAIN
    return when {
        step.wmoCode in 56..57 || step.wmoCode in 66..67 -> PrecipitationAlertPhase.FREEZING_RAIN
        step.wmoCode in 68..69 || step.wmoCode in 83..84 -> PrecipitationAlertPhase.MIXED
        step.wmoCode in 70..79 || step.wmoCode in 85..86 -> PrecipitationAlertPhase.SNOW
        step.precipitation >= 0.02f || step.snowfall >= 0.02f -> {
            val total = maxOf(step.precipitation, step.snowfall)
            val effSnow = effectiveSnowfall(total, step.snowfall, step.temperature, step.temperature, step.wmoCode)
            when {
                effSnow >= 0.80f * total && step.temperature <= 1.5f -> PrecipitationAlertPhase.SNOW
                effSnow >= 0.15f * total -> PrecipitationAlertPhase.MIXED
                step.temperature <= -0.5f && effSnow < 0.05f * total -> PrecipitationAlertPhase.FREEZING_RAIN
                else -> PrecipitationAlertPhase.RAIN
            }
        }
        step.temperature <= 0.0f -> PrecipitationAlertPhase.SNOW
        step.temperature <= 1.5f -> PrecipitationAlertPhase.MIXED
        else -> PrecipitationAlertPhase.RAIN
    }
}

@Composable
fun getSimpleWeather(value: ShortTermStepUI): SimpleWeather {
    val skySunny = stringResource(R.string.sky_sunny)
    val skyClear = stringResource(R.string.sky_clear)
    val skyVeiled = stringResource(R.string.sky_veiled)
    val skyScattered = stringResource(R.string.sky_scattered)
    val skyPartlyCloudy = stringResource(R.string.sky_partly_cloudy)
    val skyOvercast = stringResource(R.string.sky_overcast)

    val modWithVeil = stringResource(R.string.mod_with_veil)
    val modWithVeiledSky = stringResource(R.string.mod_with_veiled_sky)
    val modWithLightSnow = stringResource(R.string.mod_with_light_snow)
    val modWithModerateSnow = stringResource(R.string.mod_with_moderate_snow)
    val modWithHeavySnow = stringResource(R.string.mod_with_heavy_snow)
    val modWithLightRain = stringResource(R.string.mod_with_light_rain)
    val modWithModerateRain = stringResource(R.string.mod_with_moderate_rain)
    val modWithHeavyRain = stringResource(R.string.mod_with_heavy_rain)
    val modWithTorrentialRain = stringResource(R.string.mod_with_torrential_rain)
    val modWithPrecipitation = stringResource(R.string.mod_with_precipitation)

    val sentenceFormat = stringResource(R.string.weather_sentence_format)
    val dataUnavailable = stringResource(R.string.data_unavailable)

    return remember(
        value,
        skySunny, skyClear, skyVeiled, skyScattered, skyPartlyCloudy, skyOvercast,
        modWithVeil, modWithVeiledSky, modWithLightSnow, modWithModerateSnow,
        modWithHeavySnow, modWithLightRain, modWithModerateRain, modWithHeavyRain,
        modWithTorrentialRain, modWithPrecipitation, sentenceFormat, dataUnavailable
    ) {
        if (value.isMissingData) {
            return@remember SimpleWeather(dataUnavailable, null)
        }
        val precipitation = value.precipitation.toDouble()
        val snow = value.snowfall.toDouble()
        val rain = (value.precipitation - value.snowfall).coerceAtLeast(0f).toDouble()
        val wCode = value.wmoCode

        val cloudLow = value.cloudCoverLow ?: 0
        val cloudMid = value.cloudCoverMid ?: 0
        val cloudHigh = value.cloudCoverHigh ?: 0
        val cloudTotal = value.cloudCoverTotal ?: 0

        var skySentence: String
        var modifier: String? = null

        // 1. État du ciel
        if (cloudTotal in 1..25) {
            skySentence = skySunny
            if (cloudHigh > 50) modifier = modWithVeil
        } else if (max(cloudLow, cloudMid) <= 25) {
            skySentence = if (cloudHigh > 50) skyVeiled else skyClear
        } else if (max(cloudLow, cloudMid) <= 50) {
            skySentence = skyScattered
            if (cloudHigh > 50) modifier = modWithVeiledSky
        } else if (max(cloudLow, cloudMid) <= 75) {
            skySentence = skyPartlyCloudy
            if (cloudHigh > 50) modifier = modWithVeil
        } else {
            skySentence = skyOvercast
        }

        // 2. Précipitations (Priorité à la neige)
        var precipModifier: String? = null
        if (precipitation >= 0.1) {
            if (snow >= 0.1) {
                precipModifier = if (snow < 0.5) modWithLightSnow else if (snow < 1.0) modWithModerateSnow else modWithHeavySnow
            } else if (rain >= 0.1) {
                precipModifier = if (rain < 0.5) modWithLightRain else if (rain < 3.0) modWithModerateRain else if (rain < 10.0) modWithHeavyRain else modWithTorrentialRain
            } else {
                precipModifier = modWithPrecipitation
            }
        }

        // Assemblage final
        var finalSentence = skySentence
        if (modifier != null) {
            finalSentence = String.format(sentenceFormat, finalSentence, modifier)
        }
        if (precipModifier != null) {
            finalSentence = String.format(sentenceFormat, finalSentence, precipModifier)
        }

        SimpleWeather(finalSentence, weatherCodeToSimpleWord(wCode))
    }
}

enum class ChosenVar {
    TEMPERATURE,
    APPARENT_TEMPERATURE,
    PRECIPITATION,
    WIND
}

@Composable
fun TemperatureRangeBar(
    minTemp: Double,
    maxTemp: Double,
    minOverallTemp: Double,
    maxOverallTemp: Double,
    unit: TemperatureUnit,
    modifier: Modifier = Modifier
) {
    val range = maxOverallTemp - minOverallTemp
    if (range <= 0) return

    val startFactor = (minTemp - minOverallTemp) / range
    val endFactor = (maxTemp - minOverallTemp) / range

    Canvas(modifier = modifier
        .height(6.dp)
        .fillMaxWidth()) {
        val width = size.width
        val height = size.height
        val startX = (width * startFactor).toFloat()
        val endX = (width * endFactor).toFloat()

        // Background track
        drawRoundRect(
            color = Color.White.copy(alpha = 0.2f),
            size = Size(width, height),
            cornerRadius = CornerRadius(height / 2, height / 2)
        )

        // Range bar
        drawRoundRect(
            brush = Brush.horizontalGradient(
                colors = listOf(Color(0xFF64B5F6), Color(0xFFFFD54F), Color(0xFFFF8A65))
            ),
            topLeft = Offset(startX, 0f),
            size = Size(endX - startX, height),
            cornerRadius = CornerRadius(height / 2, height / 2)
        )
    }
}

@Composable
fun DailyForecastRow(
    dayReading: DailyForecastUI,
    isExpanded: Boolean,
    userSettings: UserSettings,
    isBatterySaverActive: Boolean,
    onClick: () -> Unit,
    minTemp: Double,
    maxTemp: Double,
    expandedContent: @Composable () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Jour
            val locale = LocalConfiguration.current.locales[0]
            Column(
                modifier = Modifier.width(44.dp),
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.Center
            ) {
                ResponsiveText(
                    text = if (dayReading.date == LocalDate.now()) stringResource(R.string.today)
                    else dayReading.date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale).replaceFirstChar { it.uppercase() },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (dayReading.confidenceScore != null) {
                    Spacer(Modifier.height(2.dp))
                    ConfidenceFractionBadge(score = dayReading.confidenceScore)
                }
            }

            // Icône météo
            val weatherWord = weatherCodeToSimpleWord(dayReading.wmoCode)
            Box(
                modifier = Modifier.size(80.dp),
                contentAlignment = Alignment.Center
            ) {
                LottieWeatherIcon(
                    iconPath = getLottieIconPath(weatherWord!!, false, isSystemInDarkTheme()),
                    animate = userSettings.enableAnimatedIcons && !isBatterySaverActive,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Précipitations
            val precipDisplay = dayReading.resolvePrecipitationDisplay()
            val rainColor = if (isDark) Color(0xFF64B5F6) else Color(0xFF356486)
            val snowColor = if (isDark) Color(0xFFE3F2FD) else Color(0xFF455A64)
            when {
                precipDisplay.rainMm != null && precipDisplay.snowCm != null -> {
                    Column(
                        modifier = Modifier
                            .padding(start = 12.dp)
                            .width(72.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        horizontalAlignment = Alignment.Start
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.WaterDrop,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = rainColor
                            )
                            Spacer(Modifier.width(2.dp))
                            ResponsiveText(
                                text = "${precipDisplay.rainMm.toDailyPrecipString()}mm",
                                style = MaterialTheme.typography.labelMedium,
                                color = rainColor
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.AcUnit,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = snowColor
                            )
                            Spacer(Modifier.width(2.dp))
                            ResponsiveText(
                                text = "${precipDisplay.snowCm.toDailyPrecipString()}cm",
                                style = MaterialTheme.typography.labelMedium,
                                color = snowColor
                            )
                        }
                    }
                }
                precipDisplay.snowCm != null -> {
                    Row(
                        modifier = Modifier
                            .padding(start = 12.dp)
                            .width(72.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Start
                    ) {
                        Icon(
                            Icons.Rounded.AcUnit,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                            tint = snowColor
                        )
                        Spacer(Modifier.width(2.dp))
                        ResponsiveText(
                            text = "${precipDisplay.snowCm.toDailyPrecipString()}cm",
                            style = MaterialTheme.typography.labelMedium,
                            color = snowColor
                        )
                    }
                }
                else -> {
                    Row(
                        modifier = Modifier
                            .padding(start = 12.dp)
                            .width(72.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Start
                    ) {
                        Icon(
                            Icons.Rounded.WaterDrop,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                            tint = rainColor
                        )
                        Spacer(Modifier.width(2.dp))
                        ResponsiveText(
                            text = if (precipDisplay.rainMm != null) "${precipDisplay.rainMm.toDailyPrecipString()}mm"
                            else "${dayReading.precipitationProbability.toSmartString()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = rainColor
                        )
                    }
                }
            }

            // Vent
            Row(
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start
            ) {
                val gustValue = if (dayReading.maxWindGust > 0f) dayReading.maxWindGust else dayReading.maxWindSpeed
                val maxGustKph = UnitConverter.convertWind(gustValue, WindUnit.KPH)
                val maxWind = UnitConverter.convertWind(dayReading.maxWindSpeed, WindUnit.KPH)
                if (maxGustKph >= 45f || maxWind >= 30f) {
                    Icon(
                        Icons.Rounded.Air,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = if (isDark) Color(0xFF80CBC4) else Color(0xFF00695C)
                    )
                }
            }

            // Températures
            Row(
                modifier = Modifier.widthIn(min = 75.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                Text(
                    text = UnitConverter.formatTemperature(
                        dayReading.maxTemperature,
                        userSettings.temperatureUnit,
                        true, // Force the round on this view (it is wanted)
                        showUnitSymbol = false
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (dayReading.maxTemperature >= maxTemp) Color.Red else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Start
                )
                Text(
                    text = "/",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 2.dp)
                )
                Text(
                    text = UnitConverter.formatTemperature(
                        dayReading.minTemperature,
                        userSettings.temperatureUnit,
                        true,
                        showUnitSymbol = false
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (dayReading.minTemperature <= minTemp) Color(0xFF2196F3) else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End
                )
            }
        }

        AnimatedVisibility(visible = isExpanded) {
            Column(modifier = Modifier.padding(top = 16.dp)) {
                expandedContent()
            }
        }
    }
}

@Composable
fun getUVColor(uv: Int): Color {
    return when {
        uv < 3 -> Color(0xFFB2FF59)
        uv < 6 -> Color(0xFFFFAB40)
        uv < 8 -> Color(0xFFFF5252)
        uv < 11 -> Color(0xFFE040FB)
        else -> Color(0x00FFFFFF)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalPermissionsApi::class)
@Composable
fun LocationManagementSheet(
    savedLocations: List<SavedLocation>,
    selectedLocation: LocationIdentifier,
    userSettings: UserSettings,
    isPermissionGranted: Boolean,
    searchState: SearchState,
    currentCityName: String? = null,
    onSearch: (String) -> Unit,
    onSelectLocation: (LocationIdentifier) -> Unit,
    onRemoveLocation: (SavedLocation) -> Unit,
    onRenameLocation: (SavedLocation, String) -> Unit,
    onReorderLocations: (List<SavedLocation>) -> Unit,
    onSetDefaultLocation: (LocationIdentifier) -> Unit,
    onAddLocation: (SavedLocation) -> Unit,
    onMapClick: () -> Unit,
    onDismiss: () -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState()
) {
    // État local pour la liste réorganisable
    var listState by remember(savedLocations) { mutableStateOf(savedLocations) }
    val lazyListState = rememberLazyListState()
    var renamingLocation by remember { mutableStateOf<SavedLocation?>(null) }
    var searchQuery by remember { mutableStateOf("") }

    val locationPermissionsState = rememberMultiplePermissionsState(
        remember {
            listOf(
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        }
    )
    val anyLocationGranted = locationPermissionsState.permissions.any { it.status.isGranted }
    LaunchedEffect(anyLocationGranted) {
        if (anyLocationGranted) {
            AppStateManager.updateLocationPermission(true)
        }
    }

    if (renamingLocation != null) {
        RenameLocationDialog(
            currentLocation = renamingLocation!!,
            onRename = { location, newName ->
                onRenameLocation(location, newName)
                renamingLocation = null
            },
            onDismiss = { renamingLocation = null }
        )
    }

    val canUseBlur = rememberCanUseBlur()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (canUseBlur) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f) else MaterialTheme.colorScheme.surface,
        scrimColor = if (canUseBlur) Color.Transparent else Color.Black.copy(alpha = 0.5f)
    ) {
        Column(modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp))
        {
            Text(
                text = stringResource(R.string.manage_locations),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(vertical = 16.dp)
            )

            // Barre de recherche intégrée
            OutlinedTextField(
                value = searchQuery,
                onValueChange = {
                    searchQuery = it
                    onSearch(it)
                },
                placeholder = { Text(stringResource(R.string.search_city)) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = ""; onSearch("") }) {
                            Icon(Icons.Default.Delete, contentDescription = "Clear", modifier = Modifier.size(18.dp))
                        }
                    } else {
                        IconButton(onClick = onMapClick) {
                            Icon(Icons.Rounded.Explore, contentDescription = "Map")
                        }
                    }
                },
                singleLine = true
            )

            Spacer(Modifier.height(16.dp))
            
            Box(modifier = Modifier.weight(1f, fill = false)) {
                if (searchQuery.isNotEmpty()) {
                    // Affichage des résultats de recherche
                    when (searchState) {
                        is SearchState.Loading -> {
                            Box(Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                        is SearchState.Success -> {
                            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                                items(searchState.results) { result ->
                                    val newLoc = SavedLocation(
                                        name = result.name,
                                        latitude = result.latitude,
                                        longitude = result.longitude,
                                        country = result.country ?: result.countryCode ?: "",
                                        timezone = result.timezone
                                    )
                                    val countryName = result.country ?: result.countryCode
                                    val regionName = result.region?.takeIf { it.isNotBlank() && !it.equals(result.name, ignoreCase = true) }
                                    val displayName = listOfNotNull(
                                        result.name,
                                        regionName,
                                        countryName?.takeIf { it.isNotBlank() }
                                    ).joinToString(", ")

                                    LocationRow(
                                        name = displayName,
                                        isSelected = false,
                                        isDefault = false,
                                        onClick = {
                                            onAddLocation(newLoc)
                                            onSelectLocation(LocationIdentifier.Saved(newLoc))
                                            onDismiss()
                                        },
                                        onSetAsDefault = {},
                                        onDelete = null,
                                        isGps = false
                                    )
                                }
                            }
                        }
                        is SearchState.Empty -> {
                            Text(
                                stringResource(R.string.no_results),
                                modifier = Modifier.padding(16.dp).align(Alignment.Center)
                            )
                        }
                        is SearchState.Error -> {
                            Text(
                                searchState.message,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(16.dp).align(Alignment.Center)
                            )
                        }
                        else -> {}
                    }
                } else {
                    // Liste normale (Position actuelle + Lieux sauvegardés)
                    LazyColumn(
                        state = lazyListState,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isPermissionGranted || anyLocationGranted) {
                            item {
                                LocationRow(
                                    name = currentCityName ?: stringResource(R.string.current_location),
                                    isSelected = selectedLocation is LocationIdentifier.CurrentUserLocation,
                                    isDefault = userSettings.defaultLocation is LocationIdentifier.CurrentUserLocation,
                                    temperatureUnit = userSettings.temperatureUnit,
                                    roundToInt = userSettings.roundToInt,
                                    isGps = true,
                                    onClick = {
                                        onSelectLocation(LocationIdentifier.CurrentUserLocation)
                                        onDismiss()
                                    },
                                    onDelete = null,
                                    onSetAsDefault = { onSetDefaultLocation(LocationIdentifier.CurrentUserLocation) }
                                )
                            }
                        } else {
                            item {
                                LocationRow(
                                    name = stringResource(R.string.current_location) + " (" + stringResource(R.string.permission_required) + ")",
                                    isSelected = false,
                                    isDefault = false,
                                    temperatureUnit = userSettings.temperatureUnit,
                                    roundToInt = userSettings.roundToInt,
                                    isGps = true,
                                    onClick = {
                                        locationPermissionsState.launchMultiplePermissionRequest()
                                    },
                                    onDelete = null,
                                    onSetAsDefault = {
                                        locationPermissionsState.launchMultiplePermissionRequest()
                                    }
                                )
                            }
                        }

                        items(listState.size, key = { "${listState[it].latitude},${listState[it].longitude}" }) { index ->
                            val location = listState[index]
                            val isDefault = (userSettings.defaultLocation as? LocationIdentifier.Saved)?.location?.sameCoordinatesAs(location) == true

                            var itemOffset by remember { mutableStateOf(0f) }
                            var didReorderDuringDrag by remember { mutableStateOf(false) }
                            val currentIndex by rememberUpdatedState(index)
                            val currentListState by rememberUpdatedState(listState)
                            val itemHeight = 64f

                            LocationRow(
                                name = location.name,
                                isSelected = (selectedLocation as? LocationIdentifier.Saved)?.location?.sameCoordinatesAs(location) == true,
                                temperatureUnit = userSettings.temperatureUnit,
                                roundToInt = userSettings.roundToInt,
                                isDefault = isDefault,
                                onClick = {
                                    onSelectLocation(LocationIdentifier.Saved(location))
                                    onDismiss()
                                },
                                onDelete = { onRemoveLocation(location) },
                                onRename = { renamingLocation = location },
                                onSetAsDefault = { onSetDefaultLocation(LocationIdentifier.Saved(location)) },
                                modifier = Modifier
                                    .animateItem()
                                    .offset(y = itemOffset.dp)
                                    .pointerInput(Unit) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = { didReorderDuringDrag = false },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                itemOffset += dragAmount.y / density
                                                val threshold = 32f
                                                if (itemOffset > threshold && currentIndex < listState.size - 1) {
                                                    val newList = listState.toMutableList()
                                                    val item = newList.removeAt(currentIndex)
                                                    newList.add(currentIndex + 1, item)
                                                    listState = newList
                                                    itemOffset -= itemHeight
                                                    didReorderDuringDrag = true
                                                } else if (itemOffset < -threshold && currentIndex > 0) {
                                                    val newList = listState.toMutableList()
                                                    val item = newList.removeAt(currentIndex)
                                                    newList.add(currentIndex - 1, item)
                                                    listState = newList
                                                    itemOffset += itemHeight
                                                    didReorderDuringDrag = true
                                                }
                                            },
                                            onDragEnd = {
                                                itemOffset = 0f
                                                if (didReorderDuringDrag) {
                                                    didReorderDuringDrag = false
                                                    onReorderLocations(currentListState)
                                                }
                                            },
                                            onDragCancel = {
                                                itemOffset = 0f
                                                if (didReorderDuringDrag) {
                                                    didReorderDuringDrag = false
                                                    onReorderLocations(currentListState)
                                                }
                                            }
                                        )
                                    },
                                dragHandle = {
                                    Icon(
                                        imageVector = Icons.Default.DragHandle,
                                        contentDescription = "Réorganiser",
                                        modifier = Modifier.size(24.dp).padding(4.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}


@Composable
fun LocationRow(
    modifier: Modifier = Modifier,
    name: String,
    isSelected: Boolean,
    isDefault: Boolean,
    temperatureUnit: TemperatureUnit = TemperatureUnit.CELSIUS,
    roundToInt: Boolean = true,
    isGps: Boolean = false,
    onSetAsDefault: () -> Unit,
    onClick: () -> Unit,
    onDelete: (() -> Unit)?, 
    onRename: (() -> Unit)? = null,
    dragHandle: (@Composable () -> Unit)? = null
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .height(48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (dragHandle != null) {
                dragHandle()
                Spacer(Modifier.width(8.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isGps) {
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            Icons.Default.LocationOn,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (isDefault) {
                    Text(
                        text = stringResource(R.string.default_location),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Row {
                if (onRename != null) {
                    IconButton(onClick = onRename, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = "Rename", modifier = Modifier.size(18.dp))
                    }
                }
                
                IconButton(onClick = onSetAsDefault, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = if (isDefault) Icons.Default.House else HouseOutline,
                        contentDescription = "Default",
                        modifier = Modifier.size(18.dp),
                        tint = if (isDefault) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (onDelete != null) {
                    IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}


@Composable
fun RenameLocationDialog(
    currentLocation: SavedLocation,
    onRename: (SavedLocation, String) -> Unit,
    onDismiss: () -> Unit
) {
    var newName by remember { mutableStateOf(currentLocation.name) }

    TheMeteoDialog(
        onDismissRequest = onDismiss,
        title = { Text("Renommer le lieu") },
        footer = { dismiss ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = dismiss) {
                    Text("Annuler")
                }
                TextButton(
                    onClick = {
                        if (newName.isNotBlank()) {
                            onRename(currentLocation, newName)
                        }
                    }
                ) {
                    Text("Enregistrer")
                }
            }
        }
    ) {
        OutlinedTextField(
            value = newName,
            onValueChange = { newName = it },
            label = { Text("Nouveau nom") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
    }
}



@Composable
fun EnvironmentalGauge(
    value: Float, // 0.0 to 1.0
    color: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit = {}
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 8.dp.toPx()
            // Fond de la jauge (gris discret)
            drawArc(
                color = color.copy(alpha = 0.15f),
                startAngle = 140f,
                sweepAngle = 260f,
                useCenter = false,
                style = Stroke(strokeWidth, cap = StrokeCap.Round)
            )
            // Partie active de la jauge (couleur API)
            drawArc(
                color = color,
                startAngle = 140f,
                sweepAngle = 260f * value.coerceIn(0f, 1f),
                useCenter = false,
                style = Stroke(strokeWidth, cap = StrokeCap.Round)
            )
        }
        content()
    }
}

@Composable
fun getPollenShortDescFromLevel(level: Int): String {
    return when (level) {
        0 -> stringResource(R.string.none)
        1 -> stringResource(R.string.low)
        2 -> stringResource(R.string.moderate)
        3 -> stringResource(R.string.high)
        4 -> stringResource(R.string.very_high)
        5 -> stringResource(R.string.extreme)
        else -> stringResource(R.string.unknown)
    }
}

@SuppressLint("LocalContextGetResourceValueCall")
@Composable
fun MapPickerScreen(
    initialLocation: GpsCoordinates?,
    weatherService: WeatherService,
    onLocationSelected: (GpsCoordinates, String) -> Unit,
    onDismiss: () -> Unit,
    initialRadarPreview: RadarPreviewData? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val networkErrorText = stringResource(R.string.network_error)
    var selectedMapType by remember { mutableStateOf(MapType.TERRAIN) }
    var showLayerMenu by remember { mutableStateOf(false) }
    val mapProperties = remember(selectedMapType) { MapProperties(mapType = selectedMapType) }
    var fetchedRadarPreview by remember { mutableStateOf<RadarPreviewData?>(null) }

    var searchQuery by remember { mutableStateOf("") }
    var searchState by remember { mutableStateOf<SearchState>(SearchState.Idle) }
    var showSuggestions by remember { mutableStateOf(false) }
    var lastQueryToSkip by remember { mutableStateOf<String?>(null) }
    var immediateSearch by remember { mutableStateOf(false) }
    var searchTrigger by remember { mutableIntStateOf(0) }

    LaunchedEffect(initialRadarPreview) {
        if (initialRadarPreview == null && fetchedRadarPreview == null && BuildConfig.BUILD_TYPE != "foss") {
            try {
                val radarRepository = (context.applicationContext as? TheMeteo)?.container?.radarRepository
                fetchedRadarPreview = radarRepository?.fetchLatestRadarFrame()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("MapPickerScreen", "Failed to load latest radar preview: ${e.message}")
            }
        }
    }

    LaunchedEffect(searchQuery, searchTrigger) {
        val skipped = lastQueryToSkip
        if (skipped != null && searchQuery == skipped) {
            lastQueryToSkip = null
            return@LaunchedEffect
        }
        lastQueryToSkip = null

        val trimmed = searchQuery.trim()
        if (trimmed.length < 2) {
            immediateSearch = false
            searchState = SearchState.Idle
            return@LaunchedEffect
        }

        val shouldDebounce = !immediateSearch
        immediateSearch = false
        if (shouldDebounce) {
            delay(300L)
        }

        searchState = SearchState.Loading
        val results = weatherService.searchCity(trimmed)
        searchState = when {
            results == null -> SearchState.Error(networkErrorText)
            results.isEmpty() -> SearchState.Empty
            else -> SearchState.Success(results)
        }
    }

    val radarPreview = initialRadarPreview ?: fetchedRadarPreview

    // Position initiale : GPS, fallback Paris
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(
            LatLng(
                initialLocation?.latitude ?: 48.8566,
                initialLocation?.longitude ?: 2.3522
            ),
            10f
        )
    }

    val jumpToCity: (GeocodingResult) -> Unit = { result ->
        lastQueryToSkip = if (searchQuery != result.name) result.name else null
        searchQuery = result.name
        showSuggestions = false
        searchState = SearchState.Idle
        focusManager.clearFocus()
        keyboardController?.hide()
        scope.launch {
            cameraPositionState.animate(
                update = CameraUpdateFactory.newLatLngZoom(
                    LatLng(result.latitude, result.longitude),
                    11f
                ),
                durationMs = 600
            )
        }
    }

    val isDarkTheme = isSystemInDarkTheme()

    Box(modifier = Modifier.fillMaxSize()) {
        GoogleMap(
            modifier = Modifier.fillMaxSize(),
            cameraPositionState = cameraPositionState,
            googleMapOptionsFactory = {
                GoogleMapOptions()
                    .mapType(GmsGoogleMap.MAP_TYPE_TERRAIN)
                    .mapColorScheme(MapColorScheme.FOLLOW_SYSTEM)
                    .backgroundColor(if (isDarkTheme) 0xFF121212.toInt() else 0xFFFFFFFF.toInt())
            },
            properties = mapProperties,
            mapColorScheme = ComposeMapColorScheme.FOLLOW_SYSTEM,
            onMapClick = {
                showSuggestions = false
                showLayerMenu = false
                focusManager.clearFocus()
                keyboardController?.hide()
            }
        ) {
            radarPreview?.let { preview ->
                val bounds = preview.bounds
                val bitmap = preview.bitmap
                if (!bitmap.isRecycled && bounds.north > bounds.south && bounds.east > bounds.west) {
                    val tileProvider = remember(bitmap, bounds) {
                        RadarBitmapTileProvider(bitmap = bitmap, bounds = bounds)
                    }
                    TileOverlay(
                        tileProvider = tileProvider,
                        fadeIn = true,
                        transparency = 0.5f,
                        zIndex = 1f
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                shadowElevation = 4.dp
            ) {
                TextField(
                    value = searchQuery,
                    onValueChange = { newValue ->
                        searchQuery = newValue
                        showSuggestions = newValue.trim().length >= 2
                    },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.search_city)) },
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null
                        )
                    },
                    trailingIcon = {
                        if (searchState is SearchState.Loading && showSuggestions) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                        } else if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    lastQueryToSkip = null
                                    searchQuery = ""
                                    searchState = SearchState.Idle
                                    showSuggestions = false
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.close)
                                )
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            val currentState = searchState
                            if (currentState is SearchState.Success && currentState.results.isNotEmpty()) {
                                jumpToCity(currentState.results.first())
                            } else if (searchQuery.trim().length >= 2) {
                                showSuggestions = true
                                immediateSearch = true
                                searchTrigger++
                            }
                        }
                    ),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        disabledContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent
                    )
                )
            }

            if (showSuggestions && searchQuery.trim().length >= 2 && searchState !is SearchState.Idle) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    shadowElevation = 6.dp
                ) {
                    when (val state = searchState) {
                        is SearchState.Loading -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.dp
                                )
                            }
                        }
                        is SearchState.Success -> {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 220.dp)
                            ) {
                                items(state.results.size) { index ->
                                    val result = state.results[index]
                                    val countryName = result.country ?: result.countryCode
                                    val regionName = result.region?.takeIf {
                                        it.isNotBlank() && !it.equals(result.name, ignoreCase = true)
                                    }
                                    val displayName = listOfNotNull(
                                        result.name,
                                        regionName,
                                        countryName?.takeIf { it.isNotBlank() }
                                    ).joinToString(", ")

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { jumpToCity(result) }
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.LocationOn,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = displayName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (index < state.results.lastIndex) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(horizontal = 16.dp),
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                        )
                                    }
                                }
                            }
                        }
                        is SearchState.Empty -> {
                            Text(
                                text = stringResource(R.string.no_results),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                        is SearchState.Error -> {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                        is SearchState.Idle -> {}
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (radarPreview != null) {
                        val locale = LocalLocale.current.platformLocale
                        val timeStr = remember(radarPreview.timestamp, locale) {
                            SimpleDateFormat("HH:mm", locale).format(Date(radarPreview.timestamp * 1000L))
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xCC121212)
                        ) {
                            Text(
                                text = stringResource(R.string.map_picker_radar_badge, timeStr),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }

                    val activeLayerLabel = when (selectedMapType) {
                        MapType.NORMAL -> stringResource(R.string.map_layer_normal)
                        MapType.HYBRID, MapType.SATELLITE -> stringResource(R.string.map_layer_satellite)
                        else -> stringResource(R.string.map_layer_terrain)
                    }

                    Box {
                        Surface(
                            onClick = { showLayerMenu = true },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                            shadowElevation = 4.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Layers,
                                    contentDescription = stringResource(R.string.map_layers_button),
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = activeLayerLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = showLayerMenu,
                            onDismissRequest = { showLayerMenu = false }
                        ) {
                            val layerOptions = listOf(
                                Triple(MapType.TERRAIN, R.string.map_layer_terrain, Icons.Rounded.Terrain),
                                Triple(MapType.NORMAL, R.string.map_layer_normal, Icons.Rounded.Map),
                                Triple(MapType.HYBRID, R.string.map_layer_satellite, Icons.Rounded.SatelliteAlt)
                            )
                            layerOptions.forEach { (type, labelRes, icon) ->
                                val isSelected = selectedMapType == type
                                DropdownMenuItem(
                                    text = { Text(stringResource(labelRes)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    trailingIcon = if (isSelected) {
                                        {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    onClick = {
                                        selectedMapType = type
                                        showLayerMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Indicateur visuel au centre de la carte (une épingle fixe)
        Icon(
            imageVector = Icons.Default.LocationOn,
            contentDescription = null,
            modifier = Modifier
                .align(Alignment.Center)
                .size(40.dp)
                // On remonte l'icône de 20dp (la moitié de sa taille)
                // pour que le bas de l'icône soit au centre du parent
                .offset(y = (-20).dp),
            tint = Color.Red
        )

        // Bouton de confirmation
        Button(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 32.dp),
            onClick = {
                val target = cameraPositionState.position.target
                val coords = GpsCoordinates(target.latitude, target.longitude)

                scope.launch {
                    val cityName = weatherService.getCityNameFromCoords(
                        target.latitude,
                        target.longitude,
                        context
                    ) ?: context.getString(R.string.custom_location)
                    
                    onLocationSelected(coords, cityName)
                }
            }
        ) {
            Text(stringResource(R.string.pick_this_location))
        }
    }
}

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun LocationPermissionHandler(
    viewModel: WeatherViewModel
) {
    val settings by viewModel.userSettings.collectAsState()
    LocationPermissionHandler(
        onRefreshLocation = { viewModel.refreshLocation() },
        backgroundLocationAsked = settings.backgroundLocationAsked,
        onMarkBackgroundLocationAsked = { viewModel.markBackgroundLocationAsked() }
    )
}

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun LocationPermissionHandler(
    onRefreshLocation: () -> Unit,
    backgroundLocationAsked: Boolean,
    onMarkBackgroundLocationAsked: () -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as? TheMeteo
    val container = app?.container
    val initialLocationConfigured = if (container != null) {
        container.userSettingsRepository.initialLocationConfigured.collectAsState(initial = null).value
    } else {
        true
    }

    val permissions = remember {
        val list = mutableListOf(
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_FINE_LOCATION
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            list.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        list
    }

    var handledInitialDecision by remember { mutableStateOf(false) }

    fun finalizeInitialLocation(granted: Boolean) {
        if (handledInitialDecision || app == null || container == null) return
        handledInitialDecision = true
        app.applicationScope.launch {
            if (container.userSettingsRepository.initialLocationConfigured.first()) return@launch
            container.userSettingsRepository.setInitialLocationConfigured(true)
            if (granted) {
                container.userSettingsRepository.updateDefaultLocation(LocationIdentifier.CurrentUserLocation)
                if (!AppStateManager.hasExplicitLaunchLocation) {
                    AppStateManager.updateSelectedLocation(LocationIdentifier.CurrentUserLocation)
                }
                onRefreshLocation()
            } else {
                val savedParis = container.userLocationsRepository.addLocation(
                    SavedLocation("Paris", 48.8566, 2.3522, "France", "Europe/Paris")
                )
                val parisId = LocationIdentifier.Saved(savedParis)
                container.userSettingsRepository.updateDefaultLocation(parisId)
                if (!AppStateManager.hasExplicitLaunchLocation) {
                    AppStateManager.updateSelectedLocation(parisId)
                }
            }
        }
    }

    val locationPermissionState = rememberMultiplePermissionsState(permissions) { resultMap ->
        val locGranted = resultMap[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            resultMap[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        AppStateManager.updateLocationPermission(locGranted)
        if (initialLocationConfigured == false) {
            finalizeInitialLocation(locGranted)
        } else if (locGranted) {
            onRefreshLocation()
        }
    }

    // Background permission state (separate request as required by Android)
    val backgroundLocationPermissionState = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        rememberPermissionState(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
    } else {
        null
    }

    var showBackgroundRationale by remember { mutableStateOf(false) }

    // Check strictly location permissions (NOT POST_NOTIFICATIONS)
    val anyForegroundGranted = locationPermissionState.permissions.any {
        (it.permission == Manifest.permission.ACCESS_FINE_LOCATION ||
            it.permission == Manifest.permission.ACCESS_COARSE_LOCATION) && it.status.isGranted
    }

    var hasLaunchedInitialRequest by remember { mutableStateOf(false) }
    LaunchedEffect(initialLocationConfigured, anyForegroundGranted) {
        if (!anyForegroundGranted && !hasLaunchedInitialRequest) {
            val shouldRequest = (initialLocationConfigured == false) || !locationPermissionState.shouldShowRationale
            if (shouldRequest) {
                hasLaunchedInitialRequest = true
                locationPermissionState.launchMultiplePermissionRequest()
            }
        } else if (initialLocationConfigured == false && anyForegroundGranted) {
            finalizeInitialLocation(true)
        }
    }

    // Trigger refresh when foreground is granted
    LaunchedEffect(anyForegroundGranted) {
        AppStateManager.updateLocationPermission(anyForegroundGranted)
        if (anyForegroundGranted) {
            onRefreshLocation()

            // Check if there are any widgets added
            val hasWidgets = GlanceAppWidgetManager(context).getGlanceIds(WeatherWidget::class.java).isNotEmpty() ||
                    GlanceAppWidgetManager(context).getGlanceIds(DailyWeatherWidget::class.java).isNotEmpty() ||
                    GlanceAppWidgetManager(context).getGlanceIds(TodayTomorrowWeatherWidget::class.java).isNotEmpty()

            // Only suggest background location if widgets exist and we haven't asked yet
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                backgroundLocationPermissionState?.status?.isGranted == false &&
                !backgroundLocationAsked &&
                hasWidgets) {
                showBackgroundRationale = true
            }
        }
    }

    if (showBackgroundRationale) {
        TheMeteoDialog(
            onDismissRequest = {
                showBackgroundRationale = false
                onMarkBackgroundLocationAsked()
            },
            title = { Text(stringResource(R.string.background_location_rationale_title)) },
            footer = { dismiss ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = dismiss) {
                        Text(stringResource(R.string.decline))
                    }
                    Button(onClick = {
                        showBackgroundRationale = false
                        backgroundLocationPermissionState?.launchPermissionRequest()
                        // If they click to launch request, we also mark as asked
                        onMarkBackgroundLocationAsked()
                    }) {
                        Text(stringResource(R.string.background_location_button))
                    }
                }
            }
        ) {
            Text(
                text = stringResource(R.string.background_location_rationale_message),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
fun GenericGraph(
    viewModel: WeatherViewModel,
    temperatureUnit: TemperatureUnit,
    windUnit: WindUnit,
    graphType: GraphType,
    graphColor: Color,
    valueRange: ClosedFloatingPointRange<Float>? = null,
    scrollState: ScrollState = rememberScrollState()
) {
    val fullForecast by viewModel.next24hForecast.collectAsState()
    var roundToInt = viewModel.userSettings.collectAsState().value.roundToInt

    if (graphType == GraphType.PRECIPITATION || graphType == GraphType.RAIN ||
        graphType == GraphType.SNOWFALL
    )
        roundToInt = false

    GenericGraphGlobal(
        fullForecast,
        roundToInt,
        temperatureUnit,
        windUnit,
        graphType,
        graphColor,
        valueRange,
        scrollState
    )
}

@Composable
fun AdvancedGraph(
    fullForecast: WeatherDataState,
    roundToInt: Boolean,
    temperatureUnit: TemperatureUnit,
    windUnit: WindUnit,
    graphType: GraphType,
    graphColor: Color,
    valueRange: ClosedFloatingPointRange<Float>? = null,
    scrollState: ScrollState = rememberScrollState(),
    contentWidth: Dp = 1000.dp,
    contentHeight: Dp = 150.dp,
    compactHourFormat: Boolean = false
) {
    var roundToInt = roundToInt

    if (graphType == GraphType.PRECIPITATION || graphType == GraphType.RAIN ||
        graphType == GraphType.SNOWFALL
    )
        roundToInt = false

    GenericGraphGlobal(
        fullForecast,
        roundToInt,
        temperatureUnit,
        windUnit,
        graphType,
        graphColor,
        valueRange,
        scrollState,
        contentWidth,
        contentHeight,
        compactHourFormat,
        sparseMode = true
    )
}

@Composable
fun WeatherIconGraph(
    viewModel: WeatherViewModel,
    forecast: WeatherDataState?,
    scrollState: ScrollState = rememberScrollState(),
    contentWidth: Dp = 1250.dp,
    iconSize: Dp? = null,
    showPairsOnly: Boolean = false
) {
    // Get the forecast
    val defaultForecast by viewModel.next24hForecast.collectAsState()
    val userSettings by viewModel.userSettings.collectAsState()
    val settings = userSettings
    val isBatterySaverActive by AppStateManager.isBatterySaverActive.collectAsState()

    WeatherIconGraphGlobal(
        forecast = forecast ?: defaultForecast,
        scrollState = scrollState,
        userSettings = settings,
        isBatterySaverActive = isBatterySaverActive,
        contentWidth = contentWidth,
        iconSize = iconSize,
        showPairsOnly = showPairsOnly
    )
}

@Composable
fun HealthAdviceCard(title: String, advice: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f))
            .padding(16.dp)
    ) {
        Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text(advice, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun EnvironmentalSectionHeader(title: String, icon: ImageVector, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = color, modifier = Modifier.size(24.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    }
}


@Composable
fun SunGraph(data: FullSunData, modifier: Modifier = Modifier) {
    val isDarkTheme = isSystemInDarkTheme()
    val totalSecondsDay = 24 * 3600f
    val now = LocalDateTime.now(data.zoneId)
    val currentSeconds = now.hour * 3600f + now.minute * 60f + now.second

    val today = data.dailyData.getOrNull(1)
    val tomorrow = data.dailyData.getOrNull(2)

    val sr0 = today?.sunrise?.let { it.hour * 3600f + it.minute * 60f + it.second } ?: (6f * 3600f)
    val ss0 = today?.sunset?.let { it.hour * 3600f + it.minute * 60f + it.second } ?: (18f * 3600f)

    val isShifted = ss0 < sr0

    val (srUsed, ssUsed, windowStart, windowEnd) = if (isShifted && tomorrow != null) {
        val ss1 = tomorrow.sunset.let { it.hour * 3600f + it.minute * 60f + it.second }
        val ss1Shifted = ss1 + totalSecondsDay
        val noon = (sr0 + ss1Shifted) / 2f
        listOf(sr0, ss1Shifted, noon - totalSecondsDay / 2, noon + totalSecondsDay / 2)
    } else {
        val ss0Fixed = if (ss0 < sr0) ss0 + totalSecondsDay else ss0
        listOf(sr0, ss0Fixed, 0f, totalSecondsDay)
    }

    val noonSecs = (srUsed + ssUsed) / 2f

    var sunSecs = currentSeconds
    while (sunSecs < windowStart) sunSecs += totalSecondsDay
    while (sunSecs > windowEnd) sunSecs -= totalSecondsDay
    val sunProgress = (sunSecs - windowStart) / totalSecondsDay

    Canvas(modifier = modifier) {
        val strokeWidth = 1.dp.toPx()
        val horizonY = size.height * 0.7f

        val crossingCos = cos(2.0 * PI * (srUsed - noonSecs) / totalSecondsDay).toFloat()
        val scaleY = (size.height * 0.4f) / (1f + abs(crossingCos))

        val path = Path()
        val segments = 60
        for (i in 0..segments) {
            val tSecs = windowStart + (i.toFloat() / segments) * totalSecondsDay
            val x = (i.toFloat() / segments) * size.width
            val yOffset = cos(2.0 * PI * (tSecs - noonSecs) / totalSecondsDay).toFloat() - crossingCos
            val y = horizonY - yOffset * scaleY
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }

        drawPath(
            path = path,
            color = if (isDarkTheme) Color.White.copy(alpha = 0.2f) else Color.Black.copy(alpha = 0.2f),
            style = Stroke(
                width = strokeWidth,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
            )
        )

        drawLine(
            color = if (isDarkTheme) Color.White.copy(alpha = 0.2f) else Color.Black.copy(alpha = 0.2f),
            start = Offset(0f, horizonY),
            end = Offset(size.width, horizonY),
            strokeWidth = 1.dp.toPx()
        )

        val currentYOffset = cos(2.0 * PI * (sunSecs - noonSecs) / totalSecondsDay).toFloat() - crossingCos
        val sunY = horizonY - currentYOffset * scaleY

        val isDay = currentYOffset > 0
        val sunColor = if (isDay) Color(0xFFFFD700) else Color(0xFFB0C4DE)

        drawCircle(
            color = sunColor,
            radius = 3.dp.toPx(),
            center = Offset(sunProgress * size.width, sunY)
        )

        if (isDay) {
            drawCircle(
                color = sunColor.copy(alpha = 0.3f),
                radius = 6.dp.toPx(),
                center = Offset(sunProgress * size.width, sunY)
            )
        }
    }
}
@Composable
fun SunPathVisualization(viewModel: WeatherViewModel) {
    val sunData by viewModel.sunData.collectAsState()
    if (sunData == null) return
    val data = sunData!!

    val formatter = DateTimeFormatter.ofPattern("HH:mm")

    val now = LocalDateTime.now(data.zoneId)
    val totalSecondsDay = 24 * 3600f
    val currentSeconds = now.hour * 3600f + now.minute * 60f + now.second

    // hier = dailyData[0], aujourd'hui = dailyData[1], demain = dailyData[2]
    val yesterday = data.dailyData.getOrNull(0)
    val today = data.dailyData.getOrNull(1)
    val tomorrow = data.dailyData.getOrNull(2)

    val sr0 = today?.sunrise?.let { it.hour * 3600f + it.minute * 60f + it.second } ?: (6f * 3600f)
    val ss0 = today?.sunset?.let { it.hour * 3600f + it.minute * 60f + it.second } ?: (18f * 3600f)

    val isShifted = ss0 < sr0

    val (srUsed, ssUsed, windowStart, windowEnd) = if (isShifted && tomorrow != null) {
        // Logique Shifting : centré sur le midi solaire
        val ss1 = tomorrow.sunset.let { it.hour * 3600f + it.minute * 60f + it.second }
        val ss1Shifted = ss1 + totalSecondsDay
        val noon = (sr0 + ss1Shifted) / 2f
        listOf(sr0, ss1Shifted, noon - totalSecondsDay / 2, noon + totalSecondsDay / 2)
    } else {
        // Logique Standard : 00:00 à 24:00
        val ss0Fixed = if (ss0 < sr0) ss0 + totalSecondsDay else ss0
        listOf(sr0, ss0Fixed, 0f, totalSecondsDay)
    }

    val noonSecs = (srUsed + ssUsed) / 2f

    var sunSecs = currentSeconds
    // Normalize currentSeconds into [windowStart, windowEnd]
    while (sunSecs < windowStart) sunSecs += totalSecondsDay
    while (sunSecs > windowEnd) sunSecs -= totalSecondsDay
    val sunProgress = (sunSecs - windowStart) / totalSecondsDay

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .background(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                RoundedCornerShape(24.dp)
            )
            .padding(16.dp)
    ) {
        // --- ENTÊTE : Durée du jour / nuit et Zenith ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                if (today != null && tomorrow != null && yesterday != null) {
                    val locale = LocalConfiguration.current.locales[0]
                    when {
                        today.isPolarDay -> {
                            Text(
                                text = stringResource(R.string.day_duration_no_value),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = stringResource(R.string.polar_day),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        today.isPolarNight -> {
                            Text(
                                text = stringResource(R.string.night_duration),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = stringResource(R.string.polar_night),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        sunSecs >= srUsed && sunSecs < ssUsed -> {
                            Text(
                                text = stringResource(R.string.day_duration_no_value),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = String.format(
                                    locale,
                                    "%dh %dmin",
                                    today.dayLength.toHours(),
                                    today.dayLength.toMinutes() % 60
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            computeDaylightDeltaMinutes(data)?.let { deltaMin ->
                                Text(
                                    text = formatDaylightDeltaFull(deltaMin),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (deltaMin >= 0) Color(0xFF4CAF50) else Color(0xFFFF8A65),
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        sunSecs >= ssUsed -> {
                            val todaySunsetAdj = if (today.sunset.isBefore(today.sunrise)) {
                                today.sunset.plusHours(24)
                            } else {
                                today.sunset
                            }
                            val tomorrowSunriseAdj = if (tomorrow.sunrise.isBefore(todaySunsetAdj)) {
                                tomorrow.sunrise.plusHours(24)
                            } else {
                                tomorrow.sunrise
                            }
                            val nightLength = Duration.between(todaySunsetAdj, tomorrowSunriseAdj)
                            Text(
                                text = stringResource(R.string.night_duration),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = String.format(
                                    locale,
                                    "%dh %dmin",
                                    nightLength.toHours(),
                                    nightLength.toMinutes() % 60
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            computeDaylightDeltaMinutes(data)?.let { deltaMin ->
                                Text(
                                    text = formatDaylightDeltaFull(deltaMin),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (deltaMin >= 0) Color(0xFF4CAF50) else Color(0xFFFF8A65),
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        else -> {
                            val yesterdaySunsetAdj = if (yesterday.sunset.isBefore(yesterday.sunrise)) {
                                yesterday.sunset.plusHours(24)
                            } else {
                                yesterday.sunset
                            }
                            val nightLength = Duration.between(yesterdaySunsetAdj, today.sunrise)
                            Text(
                                text = stringResource(R.string.night_duration),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = String.format(
                                    locale,
                                    "%dh %dmin",
                                    nightLength.toHours(),
                                    nightLength.toMinutes() % 60
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            computeDaylightDeltaMinutes(data)?.let { deltaMin ->
                                Text(
                                    text = formatDaylightDeltaFull(deltaMin),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (deltaMin >= 0) Color(0xFF4CAF50) else Color(0xFFFF8A65),
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = stringResource(R.string.zenith),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val locale = LocalConfiguration.current.locales[0]
                Text(
                    text = String.format(locale, "%.1f°", today?.zenithElevation ?: 0.0),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // --- VISUALISATION PRINCIPALE (Canvas) ---
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
        ) {
            val widthDp = maxWidth

            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeWidth = 2.dp.toPx()
                val horizonY = size.height / 2

                val crossingCos = cos(2.0 * PI * (srUsed - noonSecs) / totalSecondsDay).toFloat()
                val scaleY = (size.height / 2 - 25.dp.toPx()) / (1f + abs(crossingCos))

                val path = Path()
                val segments = 150
                for (i in 0..segments) {
                    val tSecs = windowStart + (i.toFloat() / segments) * totalSecondsDay
                    val x = (i.toFloat() / segments) * size.width
                    val yOffset =
                        cos(2.0 * PI * (tSecs - noonSecs) / totalSecondsDay).toFloat() - crossingCos
                    val y = horizonY - yOffset * scaleY
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }

                drawPath(
                    path = path,
                    color = Color.Gray.copy(alpha = 0.3f),
                    style = Stroke(
                        width = strokeWidth,
                        pathEffect = PathEffect.dashPathEffect(
                            floatArrayOf(10f, 10f),
                            0f
                        )
                    )
                )

                // Horizon line
                drawLine(
                    color = Color.Gray.copy(alpha = 0.5f),
                    start = Offset(0f, horizonY),
                    end = Offset(size.width, horizonY),
                    strokeWidth = 1.dp.toPx()
                )

                // Current sun position on the curve
                val currentYOffset =
                    cos(2.0 * PI * (sunSecs - noonSecs) / totalSecondsDay).toFloat() - crossingCos
                val sunY = horizonY - currentYOffset * scaleY

                val isDay = data.currentPosition.elevation > 0.0
                val sunColor = if (isDay) Color(0xFFFFD700) else Color(0xFFB0C4DE)

                drawCircle(
                    color = sunColor,
                    radius = 8.dp.toPx(),
                    center = Offset(sunProgress * size.width, sunY)
                )

                if (isDay) {
                    drawCircle(
                        color = sunColor.copy(alpha = 0.3f),
                        radius = 12.dp.toPx(),
                        center = Offset(sunProgress * size.width, sunY)
                    )
                }
            }

            // Time markers
            Box(modifier = Modifier.fillMaxSize()) {
                val locale = LocalConfiguration.current.locales[0]

                // Absolute markers (Dynamic based on window)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    fun formatSecs(secs: Float): String {
                        val s = (secs % totalSecondsDay + totalSecondsDay) % totalSecondsDay
                        val m = (s / 60).toInt()
                        val h = m / 60
                        val mm = m % 60
                        return String.format(locale, "%02d:%02d", h, mm)
                    }
                    Text(formatSecs(windowStart), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                    Text(formatSecs((windowStart + windowEnd) / 2f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                    Text(formatSecs(windowEnd), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                }

                // Solar Noon Marker near the top peak
                val noonProgress = ((noonSecs - windowStart) / totalSecondsDay).coerceIn(0f, 1f)
                val noonX = noonProgress * widthDp.value
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset(x = noonX.dp, y = 2.dp)
                        .graphicsLayer { translationX = -size.width / 2 }
                ) {
                    Text(
                        text = ((noonSecs % totalSecondsDay + totalSecondsDay) % totalSecondsDay).let { s ->
                            val m = (s / 60).toInt()
                            val h = m / 60
                            val mm = m % 60
                            String.format(locale, "%02d:%02d", h, mm)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // --- PIED DE PAGE : Heures et Azimut précis ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val locale = LocalConfiguration.current.locales[0]
            val isNormalDay = today != null && !today.isPolarDay && !today.isPolarNight

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Rounded.WbSunny, null, Modifier.size(22.dp), tint = Color(0xFFFFB300))
                ResponsiveText(
                    if (isNormalDay) today.sunrise.format(formatter) else "--:--",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )
                ResponsiveText(
                    if (isNormalDay) {
                        stringResource(R.string.azimuth_short_format, String.format(locale, "%.1f", today.sunriseAzimuth))
                    } else "--",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.Gray
                )
            }

            Column(
                modifier = Modifier.weight(2f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ResponsiveText(
                    text = stringResource(R.string.elevation_format, String.format(locale, "%.2f", data.currentPosition.elevation)),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
                ResponsiveText(
                    text = stringResource(R.string.azimuth_format, String.format(locale, "%.2f", data.currentPosition.azimuth)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    textAlign = TextAlign.Center
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Rounded.WbTwilight, null, Modifier.size(22.dp), tint = Color(0xFFFF7043))
                ResponsiveText(
                    if (isNormalDay) today.sunset.format(formatter) else "--:--",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )
                ResponsiveText(
                    if (isNormalDay) {
                        stringResource(R.string.azimuth_short_format, String.format(locale, "%.1f", today.sunsetAzimuth))
                    } else "--",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.Gray
                )
            }
        }

        // --- SECTION HEURES DORÉES ---
        if (today != null) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFFFB300).copy(alpha = 0.1f))
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    ResponsiveText(
                        stringResource(R.string.golden_hour_morning),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFE65100)
                    )
                    Text(
                        "${today.goldenHourMorning.first.format(formatter)} - ${today.goldenHourMorning.second.format(formatter)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                VerticalDivider(modifier = Modifier.height(30.dp), thickness = 1.dp, color = Color(0xFFFFB300).copy(alpha = 0.3f))
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    ResponsiveText(
                        stringResource(R.string.golden_hour_evening),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFE65100)
                    )
                    Text(
                        "${today.goldenHourEvening.first.format(formatter)} - ${today.goldenHourEvening.second.format(formatter)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SunMoonCompass(viewModel: WeatherViewModel) {
    val sunData by viewModel.sunData.collectAsState()
    val moonData by viewModel.moonData.collectAsState()
    val selectedLocation by AppStateManager.selectedLocation.collectAsState()
    val currentGps by AppStateManager.currentGpsPosition.collectAsState()
    val context = LocalContext.current

    if (sunData == null || moonData == null) return

    val sunToday = sunData!!.dailyData.getOrNull(1) ?: return
    val moonPos = moonData!!.currentPosition
    val sunPos = sunData!!.currentPosition

    val coords = when (val loc = selectedLocation) {
        is LocationIdentifier.Saved -> Pair(loc.location.latitude, loc.location.longitude)
        is LocationIdentifier.CurrentUserLocation -> currentGps?.let { Pair(it.latitude, it.longitude) }
    }
    val magneticDeclination = remember(coords) {
        coords?.let { (lat, lon) ->
            GeomagneticField(lat.toFloat(), lon.toFloat(), 0f, System.currentTimeMillis()).declination
        } ?: 0f
    }

    val sensorManager = remember(context) {
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    }
    val hasCompassSensor = remember(sensorManager) {
        sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null ||
            (sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null &&
                sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) != null)
    }

    // Sensor-based rotation state
    var isRotationEnabled by remember { mutableStateOf(false) }
    var currentHeading by remember { mutableFloatStateOf(0f) }

    // Sensor Logic
    DisposableEffect(isRotationEnabled, hasCompassSensor, magneticDeclination) {
        if (!isRotationEnabled || !hasCompassSensor) return@DisposableEffect onDispose {}

        val rotVec = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val accel = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val magnet = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

        var smoothedAz = 0f
        val alpha = 0.15f
        val rMat = FloatArray(9)
        val iMat = FloatArray(9)
        val orient = FloatArray(3)
        val accelVals = FloatArray(3)
        val magnetVals = FloatArray(3)
        var haveAccel = false
        var haveMag = false

        val listener = object : SensorEventListener {
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(rMat, event.values)
                        SensorManager.getOrientation(rMat, orient)
                        updateAzimuth(Math.toDegrees(orient[0].toDouble()).toFloat())
                    }
                    Sensor.TYPE_ACCELEROMETER -> {
                        for (i in event.values.indices) accelVals[i] += alpha * (event.values[i] - accelVals[i])
                        haveAccel = true
                        maybeUpdateFallback()
                    }
                    Sensor.TYPE_MAGNETIC_FIELD -> {
                        for (i in event.values.indices) magnetVals[i] += alpha * (event.values[i] - magnetVals[i])
                        haveMag = true
                        maybeUpdateFallback()
                    }
                }
            }

            private fun maybeUpdateFallback() {
                if (haveAccel && haveMag) {
                    if (SensorManager.getRotationMatrix(rMat, iMat, accelVals, magnetVals)) {
                        SensorManager.getOrientation(rMat, orient)
                        updateAzimuth(Math.toDegrees(orient[0].toDouble()).toFloat())
                    }
                }
            }

            private fun updateAzimuth(rawDeg: Float) {
                var deg = (rawDeg + magneticDeclination + 360f) % 360f

                // Add display rotation
                val rotation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    try {
                        context.display.rotation
                    } catch (e: Exception) {
                        ViewSurface.ROTATION_0
                    }
                } else {
                    @Suppress("DEPRECATION")
                    (context.getSystemService(Context.WINDOW_SERVICE) as? android.view.WindowManager)
                        ?.defaultDisplay?.rotation ?: ViewSurface.ROTATION_0
                }

                val rotationDegrees = when (rotation) {
                    ViewSurface.ROTATION_0 -> 0f
                    ViewSurface.ROTATION_90 -> 90f
                    ViewSurface.ROTATION_180 -> 180f
                    ViewSurface.ROTATION_270 -> 270f
                    else -> 0f
                }
                deg = (deg + rotationDegrees + 360f) % 360f

                var diff = deg - smoothedAz
                if (abs(diff) > 180f) diff -= 360f * sign(diff)
                smoothedAz = (smoothedAz + alpha * diff + 360f) % 360f
                currentHeading = smoothedAz
            }
        }

        if (rotVec != null) {
            sensorManager.registerListener(listener, rotVec, SensorManager.SENSOR_DELAY_UI)
        } else if (accel != null && magnet != null) {
            sensorManager.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI)
            sensorManager.registerListener(listener, magnet, SensorManager.SENSOR_DELAY_UI)
        }

        onDispose {
            sensorManager.unregisterListener(listener)
        }
    }

    val notAvailableMsg = stringResource(R.string.rotation_not_available)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(Modifier.width(48.dp))
            Text(
                text = stringResource(R.string.compass_view),
                style = MaterialTheme.typography.titleMedium
            )
            IconButton(
                onClick = {
                    if (hasCompassSensor) {
                        isRotationEnabled = !isRotationEnabled
                    } else {
                        Toast.makeText(context, notAvailableMsg, Toast.LENGTH_SHORT).show()
                    }
                }
            ) {
                Icon(
                    if (isRotationEnabled) Icons.Rounded.Explore else Icons.Rounded.ExploreOff,
                    contentDescription = stringResource(R.string.enable_rotation),
                    tint = if (isRotationEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .graphicsLayer {
                    if (isRotationEnabled) {
                        rotationZ = -currentHeading
                    }
                }
                .background(
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f),
                    CircleShape
                )
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)) {
                val center = Offset(size.width / 2, size.height / 2)
                val radius = size.width / 2

                // Outer Circle
                drawCircle(
                    color = Color.Gray.copy(alpha = 0.1f),
                    radius = radius,
                    center = center,
                    style = Stroke(width = 1.dp.toPx())
                )

                // Markers for N, E, S, W
                val markerLength = 10.dp.toPx()
                for (angle in 0 until 360 step 90) {
                    val rad = (angle - 90) * (PI / 180.0)
                    val start = Offset(
                        center.x + (radius - markerLength) * cos(rad).toFloat(),
                        center.y + (radius - markerLength) * sin(rad).toFloat()
                    )
                    val end = Offset(
                        center.x + radius * cos(rad).toFloat(),
                        center.y + radius * sin(rad).toFloat()
                    )
                    drawLine(Color.Gray, start, end, strokeWidth = 2.dp.toPx())
                }

                // Sunrise & Sunset Azimuth markers (hidden in polar day/night)
                if (!sunToday.isPolarDay && !sunToday.isPolarNight) {
                    drawAzimuthMarker(
                        center, radius, sunToday.sunriseAzimuth,
                        color = Color(0xFFFFB300)
                    )
                    drawAzimuthMarker(
                        center, radius, sunToday.sunsetAzimuth,
                        color = Color(0xFFFF7043)
                    )
                }

                // Current Sun Position
                if (sunPos.elevation >= 0.0) {
                    drawAzimuthPointer(
                        center,
                        radius * cos(sunPos.elevation * (PI / 180.0)).toFloat(),
                        sunPos.azimuth,
                        color = Color(0xFFFFD700),
                        iconRadius = 8.dp.toPx()
                    )
                } else {
                    // Keep only the glow effect when under the horizon to see where the celestial body is
                    drawAzimuthPointer(
                        center,
                        radius * cos(sunPos.elevation * (PI / 180.0)).toFloat(),
                        sunPos.azimuth,
                        color = Color(0xFFFFD700),
                        iconRadius = 8.dp.toPx(),
                        glowOnly = true
                    )
                }

                // Current Moon Position (drawn only when above horizon)
                if (moonPos.elevation >= 0.0) {
                    drawAzimuthPointer(
                        center,
                        radius * cos(moonPos.elevation * (PI / 180.0)).toFloat(),
                        moonPos.azimuth,
                        color = Color(0xFFB0C4DE),
                        iconRadius = 6.dp.toPx()
                    )
                } else {
                    drawAzimuthPointer(
                        center,
                        radius * cos(moonPos.elevation * (PI / 180.0)).toFloat(),
                        moonPos.azimuth,
                        color = Color(0xFFB0C4DE),
                        iconRadius = 6.dp.toPx(),
                        glowOnly = true
                    )
                }
            }

            // Cardinal points
            Text(
                "N",
                style = MaterialTheme.typography.labelLarge,
                color = Color.Red,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 2.dp)
            )
            Text(
                "S",
                style = MaterialTheme.typography.labelLarge,
                color = Color.Gray,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 2.dp)
            )
            Text(
                "E",
                style = MaterialTheme.typography.labelLarge,
                color = Color.Gray,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 4.dp)
            )
            Text(
                "W",
                style = MaterialTheme.typography.labelLarge,
                color = Color.Gray,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 4.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Legend
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LegendItem(Color(0xFFFFB300), stringResource(R.string.sunrise))
            LegendItem(Color(0xFFFF7043), stringResource(R.string.sunset))
            LegendItem(Color(0xFFFFD700), stringResource(R.string.sun))
            LegendItem(Color(0xFFB0C4DE), stringResource(R.string.moon))
        }
    }
}

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color, CircleShape)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawAzimuthMarker(
    center: Offset,
    radius: Float,
    azimuth: Double,
    color: Color
) {
    val rad = (azimuth - 90) * (PI / 180.0)
    val pos = Offset(
        center.x + radius * cos(rad).toFloat(),
        center.y + radius * sin(rad).toFloat()
    )

    drawCircle(
        color = color,
        radius = 4.dp.toPx(),
        center = pos
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawAzimuthPointer(
    center: Offset,
    length: Float,
    azimuth: Double,
    color: Color,
    iconRadius: Float,
    glowOnly: Boolean = false
) {
    val rad = (azimuth - 90) * (PI / 180.0)
    val pointerEnd = Offset(
        center.x + length * cos(rad).toFloat(),
        center.y + length * sin(rad).toFloat()
    )

    if (!glowOnly) {
        drawLine(
            color = color,
            start = center,
            end = pointerEnd,
            strokeWidth = 2.dp.toPx()
        )

        drawCircle(
            color = color,
            radius = iconRadius,
            center = pointerEnd
        )
    }

    // Add glow
    drawCircle(
        color = color.copy(alpha = 0.3f),
        radius = iconRadius + 4.dp.toPx(),
        center = pointerEnd
    )
}


@Composable
fun MoonDetailsSection(viewModel: WeatherViewModel) {
    val moonData by viewModel.moonData.collectAsState()
    if (moonData == null) return
    val data = moonData!!
    val formatter = DateTimeFormatter.ofPattern("HH:mm")

    val phaseName = when (data.dailyEvents.phase.phaseType) {
        PhaseType.NEW_MOON -> stringResource(R.string.moon_phase_new_moon)
        PhaseType.WAXING_CRESCENT -> stringResource(R.string.moon_phase_waxing_crescent)
        PhaseType.FIRST_QUARTER -> stringResource(R.string.moon_phase_first_quarter)
        PhaseType.WAXING_GIBBOUS -> stringResource(R.string.moon_phase_waxing_gibbous)
        PhaseType.FULL_MOON -> stringResource(R.string.moon_phase_full_moon)
        PhaseType.WANING_GIBBOUS -> stringResource(R.string.moon_phase_waning_gibbous)
        PhaseType.LAST_QUARTER -> stringResource(R.string.moon_phase_last_quarter)
        PhaseType.WANING_CRESCENT -> stringResource(R.string.moon_phase_waning_crescent)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .background(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                RoundedCornerShape(24.dp)
            )
            .padding(16.dp)
    ) {
        // --- En-tête : Phase et Illumination ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(stringResource(R.string.moon_phase), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(phaseName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                val locale = LocalConfiguration.current.locales[0]
                Text(stringResource(R.string.illumination, String.format(locale, "%.1f%%", data.dailyEvents.phase.fractionIlluminated * 100)), style = MaterialTheme.typography.bodyMedium)
            }

            // Icone dynamique de la lune
            Canvas(modifier = Modifier.size(48.dp)) {
                val r = size.width / 2
                val center = Offset(r, r)

                // 1. Fond : Partie sombre de la lune
                drawCircle(
                    color = Color(0xFF2C3E50).copy(alpha = 0.4f),
                    radius = r,
                    center = center
                )

                val fraction = data.dailyEvents.phase.fractionIlluminated.toFloat().coerceIn(0f, 1f)
                val isWaxing = data.dailyEvents.phase.ageDays < 14.765
                val isLitOnRight = if (data.isNorthernHemisphere) isWaxing else !isWaxing

                if (fraction > 0.01f) {
                    val path = Path()
                    val x = r * (1f - 2f * fraction)
                    val limbSweep = if (isLitOnRight) 180f else -180f
                    val terminatorSweep = -limbSweep

                    // 2. Dessiner la partie illuminée
                    path.moveTo(center.x, center.y - r)

                    // Arc du bord extérieur (Limb)
                    path.arcTo(
                        rect = androidx.compose.ui.geometry.Rect(center.x - r, center.y - r, center.x + r, center.y + r),
                        startAngleDegrees = -90f,
                        sweepAngleDegrees = limbSweep,
                        forceMoveTo = false
                    )

                    // Arc du terminateur (ligne droite aux quartiers lorsque abs(x) < 0.5f)
                    if (abs(x) < 0.5f) {
                        path.lineTo(center.x, center.y - r)
                    } else {
                        path.arcTo(
                            rect = androidx.compose.ui.geometry.Rect(center.x - abs(x), center.y - r, center.x + abs(x), center.y + r),
                            startAngleDegrees = 90f,
                            sweepAngleDegrees = if (x > 0) terminatorSweep else limbSweep,
                            forceMoveTo = false
                        )
                    }

                    path.close()

                    drawPath(
                        path = path,
                        color = Color(0xFFF5F5F5) // Blanc cassé / Argent
                    )

                    // Petit effet de lueur
                    drawCircle(
                        color = Color(0xFFF5F5F5).copy(alpha = 0.1f),
                        radius = r + 2.dp.toPx(),
                        center = center
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // --- Infos de Position ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val locale = LocalConfiguration.current.locales[0]

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ResponsiveText(stringResource(R.string.moonrise), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ResponsiveText(data.dailyEvents.moonrise?.format(formatter) ?: "--:--", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                if (data.dailyEvents.moonriseAzimuth != null) {
                    ResponsiveText(
                        stringResource(R.string.azimuth_short_format, String.format(locale, "%.1f", data.dailyEvents.moonriseAzimuth)),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.Gray
                    )
                }
            }

            Column(
                modifier = Modifier.weight(2f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ResponsiveText(
                    text = stringResource(R.string.elevation_format, String.format(locale, "%.2f", data.currentPosition.elevation)),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF5C6BC0), // Indigo pour la lune
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
                ResponsiveText(
                    text = stringResource(R.string.azimuth_format, String.format(locale, "%.2f", data.currentPosition.azimuth)),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF7986CB),
                    textAlign = TextAlign.Center
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ResponsiveText(stringResource(R.string.moonset), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ResponsiveText(data.dailyEvents.moonset?.format(formatter) ?: "--:--", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                if (data.dailyEvents.moonsetAzimuth != null) {
                    ResponsiveText(
                        stringResource(R.string.azimuth_short_format, String.format(locale, "%.1f", data.dailyEvents.moonsetAzimuth)),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.Gray
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        val distanceLocale = LocalConfiguration.current.locales[0]
        Text(
            text = stringResource(R.string.distance_km_format, String.format(distanceLocale, "%,d", data.currentPosition.distanceKm.toInt())),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
    }
}

@Composable
fun ResponsiveText(
    text: AnnotatedString,
    style: androidx.compose.ui.text.TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    maxLines: Int = 1,
    targetTextSizeHeight: TextUnit = style.fontSize
) {
    var textSize by remember(text, targetTextSizeHeight) { mutableStateOf(targetTextSizeHeight) }
    var readyToDraw by remember(text, targetTextSizeHeight) { mutableStateOf(false) }

    Text(
        text = text,
        modifier = modifier,
        color = color,
        fontWeight = fontWeight,
        textAlign = textAlign,
        fontSize = textSize,
        style = style,
        maxLines = maxLines,
        softWrap = false,
        overflow = TextOverflow.Clip,
        onTextLayout = { textLayoutResult ->
            if (textLayoutResult.hasVisualOverflow && textSize.value > 8f) {
                textSize = (textSize.value * 0.9f).coerceAtLeast(8f).sp
            } else {
                readyToDraw = true
            }
        }
    )
}

@Composable
fun ResponsiveText(
    text: String,
    style: androidx.compose.ui.text.TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    maxLines: Int = 1,
    targetTextSizeHeight: TextUnit = style.fontSize
) {
    var textSize by remember(text, targetTextSizeHeight) { mutableStateOf(targetTextSizeHeight) }
    var readyToDraw by remember(text, targetTextSizeHeight) { mutableStateOf(false) }

    Text(
        text = text,
        modifier = modifier,
        color = color,
        fontWeight = fontWeight,
        textAlign = textAlign,
        fontSize = textSize,
        style = style,
        maxLines = maxLines,
        softWrap = false,
        overflow = TextOverflow.Clip,
        onTextLayout = { textLayoutResult ->
            if (textLayoutResult.hasVisualOverflow && textSize.value > 8f) {
                textSize = (textSize.value * 0.9f).coerceAtLeast(8f).sp
            } else {
                readyToDraw = true
            }
        }
    )
}

/**
 * Mappe les identifiants numériques de phénomènes Météo-France vers leurs noms en français.
 * Basé sur la nomenclature officielle de l'API Vigilance.
 */
fun mapPhenomenonIdToName(id: String): Int = when (id) {
    "1" -> R.string.violent_wind
    "2" -> R.string.rain_flood
    "3" -> R.string.thunderstorms_phenomenon
    "4" -> R.string.floods
    "5" -> R.string.snow_ice
    "6" -> R.string.heatwave
    "7" -> R.string.extreme_cold
    "8" -> R.string.flooding
    "9" -> R.string.waves_submersion
    else -> R.string.unknown_phenomenon
}

fun getPhenomenonIcon(phenomenonId: String): ImageVector {
    return when (phenomenonId) {
        "1" -> Icons.Rounded.Air // Vent
        "2" -> Icons.Rounded.Water // Pluie / Innondations
        "3" -> Icons.Rounded.FlashOn // Orages
        "4" -> Icons.Rounded.Flood // Crues
        "5" -> Icons.Rounded.AcUnit // Neige
        "6" -> Icons.Rounded.Thermostat // Chaud
        "7" -> Icons.Rounded.SevereCold // Froid
        "8" -> Icons.Rounded.Terrain // Avalanches
        "9" -> Icons.Rounded.Tsunami // Waves
        else -> Icons.Rounded.Warning
    }
}

/**
 * Retourne la différence de durée du jour en minutes entre aujourd'hui et hier,
 * ou null en cas de jour/nuit polaire ou de données manquantes.
 */
fun computeDaylightDeltaMinutes(sunData: FullSunData): Long? {
    val yesterday = sunData.dailyData.getOrNull(0) ?: return null
    val today = sunData.dailyData.getOrNull(1) ?: return null
    if (yesterday.isPolarDay || yesterday.isPolarNight || today.isPolarDay || today.isPolarNight) {
        return null
    }
    return ((today.dayLength.seconds - yesterday.dayLength.seconds) / 60.0).roundToLong()
}

@Composable
fun formatDaylightDeltaShort(deltaMinutes: Long): String {
    if (deltaMinutes == 0L) return stringResource(R.string.daylight_delta_same_short)
    val absMin = abs(deltaMinutes)
    return if (deltaMinutes > 0L) {
        stringResource(R.string.daylight_delta_more_short, absMin)
    } else {
        stringResource(R.string.daylight_delta_less_short, absMin)
    }
}

@Composable
fun formatDaylightDeltaFull(deltaMinutes: Long): String {
    if (deltaMinutes == 0L) return stringResource(R.string.daylight_delta_same_full)
    val absMin = abs(deltaMinutes)
    return if (deltaMinutes > 0L) {
        stringResource(R.string.daylight_delta_more_full, absMin)
    } else {
        stringResource(R.string.daylight_delta_less_full, absMin)
    }
}

