/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.forecastMainActivity

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.Color as AndroidColor
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Grass
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocalFlorist
import androidx.compose.material.icons.rounded.Nature
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import fr.matthstudio.themeteo.data.TemperatureUnit
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.ScrollState
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import fr.matthstudio.themeteo.AppStateManager
import fr.matthstudio.themeteo.BuildConfig
import fr.matthstudio.themeteo.LocationIdentifier
import fr.matthstudio.themeteo.R
import fr.matthstudio.themeteo.TheMeteo
import fr.matthstudio.themeteo.UserSettings
import fr.matthstudio.themeteo.WeatherDataState
import fr.matthstudio.themeteo.data.DailyScenario
import fr.matthstudio.themeteo.data.SynopticScenarioUI
import fr.matthstudio.themeteo.data.WindUnit
import fr.matthstudio.themeteo.dayChoserActivity.DayChooserActivity
import fr.matthstudio.themeteo.dayGraphsActivity.DayGraphsActivity
import fr.matthstudio.themeteo.dayGraphsActivity.GenericGraphGlobal
import fr.matthstudio.themeteo.dayGraphsActivity.GraphType
import fr.matthstudio.themeteo.dayGraphsActivity.WeatherIconGraphGlobal
import fr.matthstudio.themeteo.ui.ConfidenceFractionBadge
import fr.matthstudio.themeteo.ui.theme.LocalSeasonalTheme
import fr.matthstudio.themeteo.ui.theme.SeasonalCardOverlay
import fr.matthstudio.themeteo.utilClasses.AirQualityUI
import fr.matthstudio.themeteo.utilClasses.FullSunData
import fr.matthstudio.themeteo.utilClasses.PollenUI
import fr.matthstudio.themeteo.utilClasses.UnitConverter
import fr.matthstudio.themeteo.utilClasses.toPrecipString
import java.time.ZoneId
import fr.matthstudio.themeteo.utilClasses.toDailyPrecipString
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import fr.matthstudio.themeteo.utilClasses.roundToInt

@Composable
fun BlurredBackground(state: SimpleWeatherWord?, isNight: Boolean = false) {
    val (baseColor, meshColors) = when (state) {
        SimpleWeatherWord.STORMY, SimpleWeatherWord.STORMY_HAIL, SimpleWeatherWord.EXTREME_STORMY, SimpleWeatherWord.EXTREME_STORMY_HAIL -> if (isNight) {
            Color(0xFF0D001A) to listOf(
                Color(0xFF311B92).copy(alpha = 0.7f),
                Color(0xFF1A237E).copy(alpha = 0.5f),
                Color(0xFF4A148C).copy(alpha = 0.4f)
            )
        } else {
            Color(0xFF1B0033) to listOf(
                Color(0xFF673AB7).copy(alpha = 0.8f),
                Color(0xFF3F51B5).copy(alpha = 0.6f),
                Color(0xFF9C27B0).copy(alpha = 0.5f)
            )
        }
        SimpleWeatherWord.HAIL, SimpleWeatherWord.SNOWY1, SimpleWeatherWord.SNOWY2, SimpleWeatherWord.SNOWY3, SimpleWeatherWord.SNOWY_MIX -> if (isNight) {
            Color(0xFF101416) to listOf(
                Color(0xFF37474F).copy(alpha = 0.7f),
                Color(0xFF263238).copy(alpha = 0.6f),
                Color(0xFF455A64).copy(alpha = 0.4f)
            )
        } else {
            Color(0xFF37474F) to listOf(
                Color(0xFFCFD8DC).copy(alpha = 0.8f),
                Color(0xFF90A4AE).copy(alpha = 0.6f),
                Color(0xFF607D8B).copy(alpha = 0.5f)
            )
        }
        SimpleWeatherWord.RAINY1, SimpleWeatherWord.RAINY2, SimpleWeatherWord.DRIZZLY, SimpleWeatherWord.RAIN_SHOWER, SimpleWeatherWord.RAIN_SHOWER1, SimpleWeatherWord.RAIN_SHOWER2 -> if (isNight) {
            Color(0xFF090C29) to listOf(
                Color(0xFF1A237E).copy(alpha = 0.7f),
                Color(0xFF0D47A1).copy(alpha = 0.6f),
                Color(0xFF01579B).copy(alpha = 0.4f)
            )
        } else {
            Color(0xFF1A237E) to listOf(
                Color(0xFF3949AB).copy(alpha = 0.8f),
                Color(0xFF5C6BC0).copy(alpha = 0.6f),
                Color(0xFF283593).copy(alpha = 0.5f)
            )
        }
        SimpleWeatherWord.MIST -> if (isNight) {
            Color(0xFF1A2124) to listOf(
                Color(0xFF37474F).copy(alpha = 0.7f),
                Color(0xFF263238).copy(alpha = 0.6f),
                Color(0xFF455A64).copy(alpha = 0.4f)
            )
        } else {
            Color(0xFF546E7A) to listOf(
                Color(0xFFB0BEC5).copy(alpha = 0.8f),
                Color(0xFFCFD8DC).copy(alpha = 0.6f),
                Color(0xFF90A4AE).copy(alpha = 0.5f)
            )
        }
        SimpleWeatherWord.FREEZING_FOG -> if (isNight) {
            Color(0xFF101820) to listOf(
                Color(0xFF263849).copy(alpha = 0.7f),
                Color(0xFF1E3A5F).copy(alpha = 0.6f),
                Color(0xFF37474F).copy(alpha = 0.4f)
            )
        } else {
            Color(0xFF455A64) to listOf(
                Color(0xFFB3E5FC).copy(alpha = 0.8f),
                Color(0xFFCFD8DC).copy(alpha = 0.6f),
                Color(0xFF80DEEA).copy(alpha = 0.5f)
            )
        }
        SimpleWeatherWord.FOGGY, SimpleWeatherWord.CLOUDY -> if (isNight) {
            Color(0xFF161B1E) to listOf(
                Color(0xFF263238).copy(alpha = 0.7f),
                Color(0xFF37474F).copy(alpha = 0.6f),
                Color(0xFF212121).copy(alpha = 0.4f)
            )
        } else {
            Color(0xFF455A64) to listOf(
                Color(0xFF90A4AE).copy(alpha = 0.8f),
                Color(0xFFB0BEC5).copy(alpha = 0.6f),
                Color(0xFF78909C).copy(alpha = 0.5f)
            )
        }
        SimpleWeatherWord.PARTLY_CLOUDY, SimpleWeatherWord.MOSTLY_CLEAR, SimpleWeatherWord.VEILED, SimpleWeatherWord.SUNNY -> if (isNight) {
            Color(0xFF000814) to listOf(
                Color(0xFF001D3D).copy(alpha = 0.8f),
                Color(0xFF003566).copy(alpha = 0.6f),
                Color(0xFF1B263B).copy(alpha = 0.5f)
            )
        } else {
            Color(0xFF1565C0) to listOf(
                Color(0xFFFFB74D).copy(alpha = 0.8f),
                Color(0xFFFFD740).copy(alpha = 0.6f),
                Color(0xFF42A5F5).copy(alpha = 0.5f)
            )
        }
        null -> MaterialTheme.colorScheme.background to listOf(
            MaterialTheme.colorScheme.background,
            MaterialTheme.colorScheme.background,
            MaterialTheme.colorScheme.background
        )
    }
    val isBatterySaverActive by AppStateManager.isBatterySaverActive.collectAsState()

    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || state == null || isBatterySaverActive) {
        // Mode optimisé : Mélange de dégradés radiaux (Mesh simulé) et linéaire (profondeur)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(baseColor)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                // 1. Dégradé de profondeur pour éviter un rendu trop plat
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.1f),
                        0.5f to Color.Transparent,
                        1.0f to Color.Black.copy(alpha = 0.1f)
                    )
                )

                // 2. Simulation de l'effet "Mesh" avec des dégradés radiaux larges (très léger en CPU)
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(meshColors[0], Color.Transparent),
                        center = Offset(size.width * 0.1f, size.height * 0.2f),
                        radius = size.maxDimension * 0.8f
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(meshColors[1], Color.Transparent),
                        center = Offset(size.width * 0.9f, size.height * 0.1f),
                        radius = size.maxDimension * 0.8f
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(meshColors[2], Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.9f),
                        radius = size.maxDimension * 0.8f
                    )
                )
            }
        }
    } else {
        // Mode Mesh optimisé (Fallback si non défini)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(baseColor)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.1f),
                        0.5f to Color.Transparent,
                        1.0f to Color.Black.copy(alpha = 0.1f)
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(meshColors[0], Color.Transparent),
                        center = Offset(size.width * 0.1f, size.height * 0.2f),
                        radius = size.maxDimension * 0.8f
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(meshColors[1], Color.Transparent),
                        center = Offset(size.width * 0.9f, size.height * 0.1f),
                        radius = size.maxDimension * 0.8f
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(meshColors[2], Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.9f),
                        radius = size.maxDimension * 0.8f
                    )
                )
            }
        }
    }
}


@Composable
fun HourlyForecastCard(hourlyForecast: WeatherDataState, context: Context, viewModel: WeatherViewModel) {
    val userSettings by viewModel.userSettings.collectAsState()
    val isBatterySaverActive by AppStateManager.isBatterySaverActive.collectAsState()

    HourlyForecastCardContent(
        hourlyForecast = hourlyForecast,
        userSettings = userSettings,
        isBatterySaverActive = isBatterySaverActive,
        onCardClick = {
            if (hourlyForecast is WeatherDataState.SuccessShortTermHourly) {
                val intent = Intent(context, DayGraphsActivity::class.java).apply {
                    putExtra("START_DATE_TIME", LocalDateTime.now().withMinute(0).withSecond(0).withNano(0))
                    putExtra("IS_ROLLING_24H", true)
                }
                context.startActivity(intent)
            }
        }
    )
}

@Composable
fun HourlyForecastCardContent(
    hourlyForecast: WeatherDataState,
    userSettings: UserSettings,
    isBatterySaverActive: Boolean,
    onCardClick: () -> Unit = {}
) {
    var variable: ChosenVar by remember { mutableStateOf(ChosenVar.TEMPERATURE) }
    BentoCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
            .clickable(enabled = hourlyForecast is WeatherDataState.SuccessShortTermHourly, onClick = onCardClick)
    ) {
        Column(
            modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 0.dp)
        ) {
            Row (
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row (
                    modifier = Modifier.padding(start = 12.dp, top = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.hourly_forecast),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier
                        .size(40.dp)
                        .padding(end = 20.dp, top = 20.dp)
                )
            }

            if (hourlyForecast is WeatherDataState.Loading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                }
                return@BentoCard
            }

            if (hourlyForecast is WeatherDataState.Error) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = hourlyForecast.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                return@BentoCard
            }

            if ((hourlyForecast as? WeatherDataState.SuccessShortTermHourly)?.data?.isEmpty() ?: true)
                return@BentoCard

            val scrollState = rememberScrollState()
            val density = LocalDensity.current
            val hasScrolled = remember { mutableStateOf(false) }

            LaunchedEffect(hourlyForecast) {
                if (!hasScrolled.value) {
                    val data = hourlyForecast.data
                    val now = LocalDateTime.now().withMinute(0).withSecond(0).withNano(0)
                    val targetIndex = data.indexOfFirst { it.time.withMinute(0).withSecond(0).withNano(0) == now }
                    if (targetIndex > 0 && data.size > 1) {
                        val contentWidthPx = with(density) { 1250.dp.toPx() }
                        val xPadding = with(density) { 20.dp.toPx() }
                        val xStep = (contentWidthPx - 2 * xPadding) / (data.size - 1)
                        val scrollOffset = (xPadding + targetIndex * xStep - (xStep / 2)).coerceAtLeast(0f)
                        scrollState.scrollTo(scrollOffset.toInt())
                        hasScrolled.value = true
                    }
                }
            }

            val tempUnit = userSettings.temperatureUnit
            val windUnit = userSettings.windUnit
            val roundToInt = userSettings.roundToInt
            when (variable) {
                ChosenVar.TEMPERATURE -> GenericGraphGlobal(
                    fullForecast = hourlyForecast,
                    roundToInt = roundToInt,
                    temperatureUnit = tempUnit,
                    windUnit = windUnit,
                    graphType = GraphType.TEMP,
                    graphColor = Color(0xFFFFF176),
                    scrollState = scrollState
                )

                ChosenVar.APPARENT_TEMPERATURE -> GenericGraphGlobal(
                    fullForecast = hourlyForecast,
                    roundToInt = roundToInt,
                    temperatureUnit = tempUnit,
                    windUnit = windUnit,
                    graphType = GraphType.A_TEMP,
                    graphColor = Color(0xFFFFB300),
                    scrollState = scrollState
                )

                ChosenVar.PRECIPITATION -> GenericGraphGlobal(
                    fullForecast = hourlyForecast,
                    roundToInt = false,
                    temperatureUnit = tempUnit,
                    windUnit = windUnit,
                    graphType = GraphType.PRECIPITATION,
                    graphColor = Color(0xFF039BE5),
                    valueRange = 0f..3f,
                    scrollState = scrollState
                )

                ChosenVar.WIND -> GenericGraphGlobal(
                    fullForecast = hourlyForecast,
                    roundToInt = roundToInt,
                    temperatureUnit = tempUnit,
                    windUnit = windUnit,
                    graphType = GraphType.WIND_SPEED,
                    graphColor = Color(0xFF7CB342),
                    scrollState = scrollState
                )
            }

            HourlyRainRateRow(
                hourlyForecast = hourlyForecast,
                scrollState = scrollState
            )

            if (variable != ChosenVar.WIND) {
                WeatherIconGraphGlobal(
                    forecast = hourlyForecast,
                    scrollState = scrollState,
                    userSettings = userSettings,
                    isBatterySaverActive = isBatterySaverActive,
                    contentWidth = 1250.dp,
                    iconSize = 70.dp
                )
            }

            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                ChosenVar.entries.forEach { buttonVariable ->
                    val isSelected = variable == buttonVariable

                    if (buttonVariable == ChosenVar.PRECIPITATION && (hourlyForecast.data.maxOfOrNull { maxOf(it.precipitation, it.precipitationCond, it.precipitationQ90) }?.toDouble() ?: 0.0) < 0.02)
                        return@forEach

                    OutlinedButton(
                        modifier = Modifier
                            .padding(4.dp),
                        enabled = !isSelected,
                        onClick = { variable = buttonVariable }
                    ) {
                        Text(
                            when (buttonVariable) {
                                ChosenVar.TEMPERATURE -> stringResource(R.string.temperature_unit) + " " + UnitConverter.getSymbolWithDegree(tempUnit)
                                ChosenVar.APPARENT_TEMPERATURE -> stringResource(R.string.a_temperature_unit) + " " + UnitConverter.getSymbolWithDegree(tempUnit)
                                ChosenVar.PRECIPITATION -> stringResource(R.string.precipitation_unit)
                                ChosenVar.WIND -> stringResource(R.string.wind_speed_unit) + if (windUnit == WindUnit.MPH) " mph" else if (windUnit == WindUnit.KPH) " kph" else ""
                            },
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HourlyRainRateRow(
    hourlyForecast: WeatherDataState,
    scrollState: ScrollState = rememberScrollState(),
    contentWidth: Dp = 1250.dp
) {
    val steps = (hourlyForecast as? WeatherDataState.SuccessShortTermHourly)?.data ?: return
    if (steps.isEmpty()) return

    val hasRain = steps.any { it.precipitation >= 0.02f }
    if (!hasRain) return

    val density = LocalDensity.current
    val textColor = if (isSystemInDarkTheme()) Color(0xFF64B5F6) else Color(0xFF356486)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .padding(top = 2.dp, bottom = 2.dp)
    ) {
        Canvas(
            modifier = Modifier
                .width(contentWidth)
                .height(10.dp)
        ) {
            val xPaddingPx = with(density) { 20.dp.toPx() }
            val canvasWidthPx = size.width
            val xStepPx = (canvasWidthPx - 2 * xPaddingPx) / (steps.size - 1).coerceAtLeast(1)

            steps.forEachIndexed { i, step ->
                val precip = step.precipitation
                if (precip >= 0.02f) {
                    val x = xPaddingPx + (i * xStepPx)
                    val text = precip.toPrecipString()

                    drawContext.canvas.nativeCanvas.drawText(
                        text,
                        x,
                        size.height - 4f,
                        Paint().apply {
                            textAlign = Paint.Align.CENTER
                            textSize = 32f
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
}


// --- Sun & Details ---
// Main Component
@Composable
fun Sun(viewModel: WeatherViewModel, onShowSunMoonDetails: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val sunData by viewModel.sunData.collectAsState()
        if (sunData == null)
            return

        val data = sunData!!.dailyData
        if (data.isEmpty())
            return

        // variable to determine if the sun card can be shown
        var isSunOk = true
        // --- Logic for calculating next two sun events ---
        val now = LocalDateTime.now(sunData!!.zoneId)

        val allEvents = mutableListOf<NextSunEvent>()

        // Today's events (Data index 1 for FullSunCalculator)
        val todayReading = data.getOrNull(1) ?: return
        val todaySunrise = todayReading.sunrise
        val todaySunset = if (todayReading.sunset.isBefore(todaySunrise)) {
            todayReading.sunset.plusHours(24)
        } else {
            todayReading.sunset
        }

        if (!todayReading.isPolarDay && !todayReading.isPolarNight) {
            allEvents.add(
                NextSunEvent(
                    stringResource(R.string.sunrise),
                    todaySunrise,
                    stringResource(R.string.today)
                )
            )
            allEvents.add(
                NextSunEvent(
                    stringResource(R.string.sunset),
                    todaySunset,
                    if (todaySunset.toLocalDate() == todayReading.date) stringResource(R.string.today) else stringResource(R.string.tomorrow)
                )
            )
        }

        // Tomorrow's events (Data index 2)
        val tomorrowReading = data.getOrNull(2)
        tomorrowReading?.takeIf { !it.isPolarDay && !it.isPolarNight }?.let {
            val tmrwSunrise = it.sunrise
            val tmrwSunset = if (it.sunset.isBefore(tmrwSunrise)) it.sunset.plusHours(24) else it.sunset
            allEvents.add(
                NextSunEvent(
                    stringResource(R.string.sunrise),
                    tmrwSunrise,
                    stringResource(R.string.tomorrow)
                )
            )
            allEvents.add(
                NextSunEvent(
                    stringResource(R.string.sunset),
                    tmrwSunset,
                    stringResource(R.string.tomorrow)
                )
            )
        }

        // Filter out past events and sort by time (chronological order)
        val futureEvents = allEvents
            .filter { it.dateTime.isAfter(now) }
            .sortedBy { it.dateTime }
            .take(2)

        var text: String = ""
        if (todayReading.isPolarDay) {
            text = stringResource(R.string.polar_day)
            isSunOk = false
        } else if (todayReading.isPolarNight) {
            text = stringResource(R.string.polar_night)
            isSunOk = false
        } else if (futureEvents.size < 2) {
            isSunOk = false
        }

        if (isSunOk) {
            when (futureEvents[0].type) {
                stringResource(R.string.sunrise) -> {
                    val yesterdayReading = data.getOrNull(0)
                    val prevSunset = if (now.isBefore(todaySunrise) && yesterdayReading != null) {
                        if (yesterdayReading.sunset.isBefore(yesterdayReading.sunrise)) {
                            yesterdayReading.sunset.plusHours(24)
                        } else {
                            yesterdayReading.sunset
                        }
                    } else {
                        todaySunset
                    }
                    val duration = Duration.between(prevSunset, futureEvents[0].dateTime)
                    text =
                        "${stringResource(R.string.night)} : ${duration.toHours()}h ${duration.toMinutes() % 60}min"
                }

                stringResource(R.string.sunset) -> {
                    val duration = Duration.between(
                        todaySunrise,
                        todaySunset
                    )
                    text =
                        "${stringResource(R.string.day)} : ${duration.toHours()}h ${duration.toMinutes() % 60}min"
                }

                else -> {
                    text = ""
                }
            }
        }

        // Determine which events to display
        val displayEvent1 =
            futureEvents.getOrNull(0) ?: allEvents.getOrNull(0)
        val displayEvent2 = futureEvents.getOrNull(1)

        if (text != "" && displayEvent1 != null) {
            SunriseSunsetCard(
                modifier = Modifier.weight(1f).padding(bottom = 16.dp),
                event1 = displayEvent1,
                event2 = displayEvent2,
                text,
                sunData = sunData!!,
                onClick = onShowSunMoonDetails
            )
        }
    }
}


// Sun Card
@Composable
fun SunriseSunsetCard(modifier: Modifier, event1: NextSunEvent, event2: NextSunEvent?, text: String, sunData: FullSunData, onClick: () -> Unit) {
    // Helper function to format the time string required (HH:mm)
    fun LocalDateTime.formatTime(): String {
        return String.format(Locale.getDefault(), "%02d:%02d", this.hour, this.minute)
    }

    BentoCard(modifier = modifier.height(140.dp), onClick = onClick) {
        Row() {
            Column(
                modifier = Modifier.fillMaxHeight().padding(16.dp),
                verticalArrangement = Arrangement.Top
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.WbSunny,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.sun),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    computeDaylightDeltaMinutes(sunData)?.let { deltaMin ->
                        Spacer(modifier = Modifier.width(8.dp))
                        val badgeColor = when {
                            deltaMin > 0L -> Color(0xFF4CAF50)
                            deltaMin < 0L -> Color(0xFFFF8A65)
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Surface(
                            color = badgeColor.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = formatDaylightDeltaShort(deltaMin),
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeColor,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Column(
                    modifier = Modifier
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.Top
                ) {
                    ResponsiveText(
                        text = text,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )

                    // Next event (Event 1)
                    Column {
                        val time1 = event1.dateTime.formatTime()

                        val label1 = if (event1.dayLabel == stringResource(R.string.today)) {
                            stringResource(R.string.sun_event_format, event1.type, time1)
                        } else {
                            stringResource(
                                R.string.sun_event_day_format,
                                event1.type,
                                event1.dayLabel,
                                time1
                            )
                        }

                        ResponsiveText(
                            label1,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold
                        )

                        // Second next event (Event 2)
                        event2?.let { event ->
                            val time2 = event.dateTime.formatTime()
                            val label2 = if (event.dayLabel == stringResource(R.string.today)) {
                                stringResource(R.string.sun_event_format, event.type, time2)
                            } else {
                                stringResource(
                                    R.string.sun_event_day_format,
                                    event.type,
                                    event.dayLabel,
                                    time2
                                )
                            }

                            ResponsiveText(
                                label2,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
            }

            // Background Visualization
            SunGraph(
                data = sunData,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 12.dp, start = 16.dp, end = 16.dp)
            )
        }
    }
}


@Composable
fun DailyForecastCard(
    dailyForecast: WeatherDataState,
    viewModel: WeatherViewModel,
    context: Context
) {
    val dailyData = (dailyForecast as? WeatherDataState.SuccessDaily)?.data

    BentoCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
    ) {
        val nDays = 8
        if (dailyForecast is WeatherDataState.Loading && dailyData == null) {
            Box(
                modifier = Modifier.padding(32.dp).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
            return@BentoCard
        }

        if (dailyData.isNullOrEmpty())
            return@BentoCard

        val userSettings by viewModel.userSettings.collectAsState()
        val settings = userSettings
        val isBatterySaverActive by AppStateManager.isBatterySaverActive.collectAsState()

        var expandedDayIndex by remember { mutableIntStateOf(-1) }

        Column(modifier = Modifier.padding(vertical = 16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .clickable {
                        val intent = Intent(context, DayChooserActivity::class.java)
                        context.startActivity(intent)
                    },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Rounded.CalendarMonth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.daily_forecast),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            val maxTempOverDays = dailyData.take(nDays).maxOf { it.maxTemperature }
            val minTempOverDays = dailyData.take(nDays).minOf { it.minTemperature }
            var variable: ChosenVar by remember { mutableStateOf(ChosenVar.TEMPERATURE) }

            dailyData.take(nDays).forEachIndexed { index, dayReading ->
                DailyForecastRow(
                    dayReading = dayReading,
                    isExpanded = expandedDayIndex == index,
                    userSettings = settings,
                    isBatterySaverActive = isBatterySaverActive,
                    onClick = {
                        expandedDayIndex = if (expandedDayIndex == index) -1 else index
                    },
                    minTemp = minTempOverDays.toDouble(),
                    maxTemp = maxTempOverDays.toDouble()
                ) {
                    if (expandedDayIndex == index) {
                        // Expanded Content: Graph and Details
                        val rangeFlow = remember(dayReading.date) {
                            viewModel.getForecastForRange(
                                dayReading.date.atTime(0, 0),
                                dayReading.date.plusDays(1).atTime(0, 0)
                            )
                        }
                        val hourlyForecast by rangeFlow.collectAsState(initial = WeatherDataState.Loading)

                        val scrollState = rememberScrollState()
                        val density = LocalDensity.current
                        val hasScrolled = remember { mutableStateOf(false) }

                        LaunchedEffect(hourlyForecast) {
                            // Define the scroll to match with the 6th hour
                            if (hourlyForecast is WeatherDataState.SuccessShortTermHourly && !hasScrolled.value) {
                                val data = (hourlyForecast as WeatherDataState.SuccessShortTermHourly).data
                                if (data.size > 1 && data.first().time.hour == 0) {
                                    val index6h = data.indexOfFirst { it.time.hour == 6 }
                                    if (index6h != -1) {
                                        val contentWidthPx = with(density) { 700.dp.toPx() }
                                        val xPadding = with(density) { 20.dp.toPx() }
                                        val xStep = (contentWidthPx - 2 * xPadding) / (data.size - 1)
                                        val scrollOffset = (xPadding + index6h * xStep - (xStep / 2)).coerceAtLeast(0f)
                                        scrollState.scrollTo(scrollOffset.toInt())
                                        hasScrolled.value = true
                                    }
                                }
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    MaterialTheme.colorScheme.surfaceVariant.copy(
                                        alpha = 0.3f
                                    ), RoundedCornerShape(16.dp)
                                )
                                .padding(12.dp)
                                .clickable {
                                    val intent = Intent(
                                        context,
                                        DayGraphsActivity::class.java
                                    ).apply {
                                        putExtra(
                                            "START_DATE_TIME",
                                            dayReading.date.atTime(0, 0)
                                        )
                                        putExtra("IS_ROLLING_24H", false)
                                    }
                                    context.startActivity(intent)
                                }
                        ) {
                            when (val state = hourlyForecast) {
                                is WeatherDataState.Loading -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                    }
                                }
                                is WeatherDataState.SuccessShortTermHourly -> {
                                    Text(
                                        text = when (variable) {
                                            ChosenVar.TEMPERATURE -> stringResource(R.string.temperature)
                                            ChosenVar.APPARENT_TEMPERATURE -> stringResource(R.string.apparent_temperature)
                                            ChosenVar.PRECIPITATION -> stringResource(R.string.precipitation)
                                            ChosenVar.WIND -> stringResource(R.string.wind_speed)
                                        },
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                    when (variable) {
                                        ChosenVar.TEMPERATURE -> AdvancedGraph(
                                            state,
                                            userSettings.roundToInt,
                                            userSettings.temperatureUnit,
                                            userSettings.windUnit,
                                            GraphType.TEMP,
                                            Color(0xFFFFF176),
                                            scrollState = scrollState,
                                            contentWidth = 700.dp,
                                            contentHeight = 100.dp,
                                            compactHourFormat = false
                                        )
                                        ChosenVar.APPARENT_TEMPERATURE -> AdvancedGraph(
                                            state,
                                            userSettings.roundToInt,
                                            userSettings.temperatureUnit,
                                            userSettings.windUnit,
                                            GraphType.A_TEMP,
                                            Color(0xFFFFB300),
                                            scrollState = scrollState,
                                            contentWidth = 700.dp,
                                            contentHeight = 100.dp,
                                            compactHourFormat = false
                                        )
                                        ChosenVar.PRECIPITATION -> AdvancedGraph(
                                            state,
                                            userSettings.roundToInt,
                                            userSettings.temperatureUnit,
                                            userSettings.windUnit,
                                            GraphType.PRECIPITATION,
                                            Color(0xFF039BE5),
                                            scrollState = scrollState,
                                            contentWidth = 700.dp,
                                            contentHeight = 100.dp,
                                            compactHourFormat = false
                                        )
                                        ChosenVar.WIND -> AdvancedGraph(
                                            state,
                                            userSettings.roundToInt,
                                            userSettings.temperatureUnit,
                                            userSettings.windUnit,
                                            GraphType.WIND_SPEED,
                                            Color(0xFF7CB342),
                                            scrollState = scrollState,
                                            contentWidth = 700.dp,
                                            contentHeight = 100.dp,
                                            compactHourFormat = false
                                        )
                                    }

                                    WeatherIconGraph(
                                        viewModel = viewModel,
                                        forecast = state,
                                        scrollState = scrollState,
                                        contentWidth = 700.dp,
                                        showPairsOnly = true,
                                        iconSize = 70.dp
                                    )

                                    Row(
                                        modifier = Modifier
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.SpaceEvenly
                                    ) {
                                        ChosenVar.entries.forEach { buttonVariable ->
                                            val isSelected = variable == buttonVariable

                                            if (buttonVariable == ChosenVar.PRECIPITATION)
                                                return@forEach

                                            OutlinedButton(
                                                modifier = Modifier
                                                    .padding(4.dp),
                                                enabled = !isSelected,
                                                onClick = { variable = buttonVariable }
                                            ) {
                                                Text(
                                                    when (buttonVariable) {
                                                        ChosenVar.TEMPERATURE -> stringResource(R.string.temperature_unit) + " " + UnitConverter.getSymbolWithDegree(userSettings.temperatureUnit)
                                                        ChosenVar.APPARENT_TEMPERATURE -> stringResource(R.string.a_temperature_unit) + " " + UnitConverter.getSymbolWithDegree(userSettings.temperatureUnit)
                                                        ChosenVar.PRECIPITATION -> stringResource(R.string.precipitation_unit)
                                                        ChosenVar.WIND -> stringResource(R.string.wind_speed_unit) + if (userSettings.windUnit == WindUnit.MPH) " mph" else if (userSettings.windUnit == WindUnit.KPH) " kph" else ""
                                                    },
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                        }
                                    }
                                }
                                is WeatherDataState.SuccessMediumTermHourly -> {
                                    Text(
                                        text = when (variable) {
                                            ChosenVar.TEMPERATURE -> stringResource(R.string.temperature)
                                            ChosenVar.APPARENT_TEMPERATURE -> stringResource(R.string.apparent_temperature)
                                            ChosenVar.PRECIPITATION -> stringResource(R.string.precipitation)
                                            ChosenVar.WIND -> stringResource(R.string.wind_speed)
                                        },
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                    when (variable) {
                                        ChosenVar.TEMPERATURE -> AdvancedGraph(
                                            state,
                                            userSettings.roundToInt,
                                            userSettings.temperatureUnit,
                                            userSettings.windUnit,
                                            GraphType.TEMP,
                                            Color(0xFFFFF176),
                                            scrollState = scrollState,
                                            contentWidth = 520.dp,
                                            contentHeight = 80.dp,
                                            compactHourFormat = false
                                        )
                                        ChosenVar.APPARENT_TEMPERATURE -> AdvancedGraph(
                                            state,
                                            userSettings.roundToInt,
                                            userSettings.temperatureUnit,
                                            userSettings.windUnit,
                                            GraphType.A_TEMP,
                                            Color(0xFFFFB300),
                                            scrollState = scrollState,
                                            contentWidth = 520.dp,
                                            contentHeight = 80.dp,
                                            compactHourFormat = false
                                        )
                                        ChosenVar.PRECIPITATION -> AdvancedGraph(
                                            state,
                                            userSettings.roundToInt,
                                            userSettings.temperatureUnit,
                                            userSettings.windUnit,
                                            GraphType.PRECIPITATION,
                                            Color(0xFF039BE5),
                                            scrollState = scrollState,
                                            contentWidth = 520.dp,
                                            contentHeight = 80.dp,
                                            compactHourFormat = false
                                        )
                                        ChosenVar.WIND -> AdvancedGraph(
                                            state,
                                            userSettings.roundToInt,
                                            userSettings.temperatureUnit,
                                            userSettings.windUnit,
                                            GraphType.WIND_SPEED,
                                            Color(0xFF7CB342),
                                            scrollState = scrollState,
                                            contentWidth = 520.dp,
                                            contentHeight = 80.dp,
                                            compactHourFormat = false
                                        )
                                    }
                                    WeatherIconGraph(
                                        viewModel = viewModel,
                                        forecast = state,
                                        scrollState = scrollState,
                                        contentWidth = 520.dp,
                                        showPairsOnly = false,
                                        iconSize = 70.dp
                                    )
                                    Row(
                                        modifier = Modifier
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.SpaceEvenly
                                    ) {
                                        ChosenVar.entries.forEach { buttonVariable ->
                                            val isSelected = variable == buttonVariable

                                            if (buttonVariable == ChosenVar.PRECIPITATION)
                                                return@forEach

                                            OutlinedButton(
                                                modifier = Modifier
                                                    .padding(horizontal = 4.dp),
                                                enabled = !isSelected,
                                                onClick = { variable = buttonVariable }
                                            ) {
                                                Text(
                                                    when (buttonVariable) {
                                                        ChosenVar.TEMPERATURE -> stringResource(R.string.temperature_unit) + " " + UnitConverter.getSymbolWithDegree(userSettings.temperatureUnit)
                                                        ChosenVar.APPARENT_TEMPERATURE -> stringResource(R.string.a_temperature_unit) + " " + UnitConverter.getSymbolWithDegree(userSettings.temperatureUnit)
                                                        ChosenVar.WIND -> stringResource(R.string.wind_speed_unit) + if (userSettings.windUnit == WindUnit.MPH) " mph" else if (userSettings.windUnit == WindUnit.KPH) " kph" else ""
                                                        ChosenVar.PRECIPITATION -> ""
                                                    },
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                        }
                                    }
                                }
                                is WeatherDataState.SuccessLongTermDaily -> {
                                    val longTermDay = state.data.find { it.date == dayReading.date }
                                        ?: state.data.firstOrNull()
                                    val scenarios = longTermDay?.scenarios ?: emptyList()
                                    if (scenarios.isNotEmpty()) {
                                        LongTermScenariosPreview(
                                            scenarios = scenarios,
                                            userSettings = userSettings,
                                            isBatterySaverActive = isBatterySaverActive
                                        )
                                    } else if (dayReading.scenario != null) {
                                        SingleScenarioFallbackPreview(
                                            scenario = dayReading.scenario,
                                            userSettings = userSettings,
                                            isBatterySaverActive = isBatterySaverActive
                                        )
                                    } else {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Prévision synoptique",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = "Voir détails ➔",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                else -> {
                                    if (dayReading.scenario != null) {
                                        SingleScenarioFallbackPreview(
                                            scenario = dayReading.scenario,
                                            userSettings = userSettings,
                                            isBatterySaverActive = isBatterySaverActive
                                        )
                                    } else {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Scénario synoptique",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = "Voir détails ➔",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }

                            if (dayReading.confidenceScore != null) {
                                Spacer(modifier = Modifier.height(10.dp))
                                ConfidenceFractionBadge(
                                    score = dayReading.confidenceScore,
                                    showLabel = true,
                                    modifier = Modifier.align(Alignment.CenterHorizontally)
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceAround,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Wind
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = stringResource(R.string.wind_speed),
                                        modifier = Modifier
                                            .size(18.dp)
                                            .rotate(
                                                dayReading.dominantWindDirection.plus(90f)
                                            ),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        UnitConverter.formatWind(
                                            dayReading.maxWindSpeed,
                                            userSettings.windUnit,
                                            roundToInt = userSettings.roundToInt
                                        ), style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                // Precipitation
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        Icons.Rounded.WaterDrop,
                                        contentDescription = stringResource(R.string.precipitation),
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.secondary
                                    )

                                    val percentage = dayReading.precipitationProbability
                                    val sum = dayReading.precipitationSum.toDailyPrecipString()

                                    Text(
                                        text = if (dayReading.precipitationSum > 0f) "$sum mm / $percentage%" else "$percentage%",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                // Sunrise & Sunset
                                if (dayReading.sunrise.isNotEmpty() && dayReading.sunset.isNotEmpty()) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(
                                            Icons.Rounded.WbSunny,
                                            contentDescription = stringResource(R.string.sunrise_no_value),
                                            modifier = Modifier.size(18.dp),
                                            tint = Color(0xFFFFB300)
                                        )
                                        Text(
                                            text = dayReading.sunrise,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(
                                            Icons.Rounded.WbTwilight,
                                            contentDescription = stringResource(R.string.sunset_no_value),
                                            modifier = Modifier.size(18.dp),
                                            tint = Color(0xFFFF7043)
                                        )
                                        Text(
                                            text = dayReading.sunset,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            }
                    }
                    }
                }
                if (index < minOf(nDays, dailyData.size) - 1) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                    )
                }
            }
        }
    }
}


// --- Air Quality And Pollen ---
@Composable
fun AirQualityCard(
    data: AirQualityUI,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    BentoCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
            .height(110.dp)
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier
                .padding(20.dp)
                .fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Groupe Gauche : Titre et Label
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.air_quality),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = data.label,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.ExtraBold
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Barre horizontale colorée (Jauge)
                Box(
                    modifier = Modifier
                        .fillMaxWidth(if (data.value == 0) 1f else .8f)
                        .height(9.dp)
                        .clip(CircleShape)
                        .background(data.color.copy(alpha = 0.2f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(if (data.value > 0) (data.value.toFloat() / data.scaleMax.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f) else 0f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(data.color)
                    )
                }
            }

            if (data.value != 0) {
                // Groupe Droite : AQI en très grand
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = data.value.toString(),
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Black,
                        lineHeight = 40.sp
                    )
                    Text(
                        text = "AQI",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}


@Composable
fun PollenCard(
    data: PollenUI,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    BentoCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
            .height(160.dp)
            .clickable { onClick() }
    ) {
        Column(
            modifier = Modifier
                .padding(vertical = 10.dp, horizontal = 16.dp)
                .fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Pollen",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Bold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOfNotNull(
                    data.tree to Pair(stringResource(R.string.trees), Icons.Rounded.Nature),
                    data.grass to Pair(stringResource(R.string.grasses), Icons.Rounded.Grass),
                    data.weed to Pair(stringResource(R.string.weed), Icons.Rounded.LocalFlorist)
                ).forEach { (type, data) ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Box {
                            EnvironmentalGauge(
                                value = (type?.level?.toFloat() ?: 0f) / 5f,
                                color = type?.color ?: MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.size(80.dp)
                            )
                            Text(
                                text = data.first,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.align(Alignment.Center).offset(y = 6.dp)
                            )
                            Icon(
                                imageVector = data.second,
                                contentDescription = null,
                                modifier = Modifier.align(Alignment.Center).offset(y = (-11).dp),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "${type?.level ?: 0}/5",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        // Display a short description (ex: Low, Moderate, etc.)
                        Text(
                            text = getPollenShortDescFromLevel(type?.level ?: 0),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}


@Composable
fun VigilanceCard(viewModel: WeatherViewModel, onCardClick: () -> Unit) {
    val context = LocalContext.current
    val vigilanceState by viewModel.weatherVigilanceInfo.collectAsState()

    if (vigilanceState !is WeatherDataState.SuccessVigilance) return
    val vigilanceData = (vigilanceState as WeatherDataState.SuccessVigilance).data

    // Si aucune alerte (> vert), on n'affiche pas la carte
    if (vigilanceData.alerts.isEmpty()) return

    // On récupère l'alerte avec le niveau le plus élevé pour l'affichage principal
    val mainAlert = vigilanceData.alerts.maxBy { it.maxColorId }
    val isMinified = vigilanceData.maxColorId < 3

    // Si l'alerte a un niveau strictement inférieur 2 (jaune) on n'affiche pas, car c'est vigilance verte (pas d'alerte).
    if (mainAlert.maxColorId < 2) return

    // On récupère en priorité les étapes au niveau maximal de l'alerte principale.
    val activeSteps = mainAlert.steps.filter { it.colorId > 1 }
    val peakSteps = activeSteps.filter { it.colorId == mainAlert.maxColorId }.ifEmpty { activeSteps }
    val parisZone = remember { ZoneId.of("Europe/Paris") }
    val formatter = remember { DateTimeFormatter.ofPattern("HH:mm") }
    val dayFormatter = remember { DateTimeFormatter.ofPattern("dd/MM") }
    val now = LocalDate.now(parisZone)

    val startDateTime = peakSteps.firstOrNull()?.beginTime?.let {
        runCatching { OffsetDateTime.parse(it).atZoneSameInstant(parisZone) }.getOrNull()
    }
    val endDateTime = peakSteps.lastOrNull()?.endTime?.let {
        runCatching { OffsetDateTime.parse(it).atZoneSameInstant(parisZone) }.getOrNull()
    }

    val startTimeStr = startDateTime?.format(formatter)
    val endTimeStr = endDateTime?.format(formatter)

    val showDate = startDateTime?.toLocalDate() != now || endDateTime?.toLocalDate() != now

    val startLabel = if (showDate && startDateTime != null) {
        val label = when (startDateTime.toLocalDate()) {
            now -> stringResource(R.string.today_lower)
            now.plusDays(1) -> stringResource(R.string.tomorrow_lower)
            else -> startDateTime.format(dayFormatter)
        }
        " ($label)"
    } else ""

    val endLabel = if (showDate && endDateTime != null) {
        val label = when (endDateTime.toLocalDate()) {
            now -> stringResource(R.string.today_lower)
            now.plusDays(1) -> stringResource(R.string.tomorrow_lower)
            else -> endDateTime.format(dayFormatter)
        }
        " ($label)"
    } else ""

    // Formatage du préfixe d'alerte

    val alertPrefix : String = when (vigilanceData.maxColorId) {
        2 -> stringResource(R.string.weather_alert)
        3 -> stringResource(R.string.weather_warning)
        4 -> stringResource(R.string.severe_weather_warning)
        else -> ""
    }

    val isDark = isSystemInDarkTheme()
    // Mapping des couleurs et des noms Météo-France vers Compose
    val alertColor = when (vigilanceData.maxColorId) {
        1 -> Color(0xFF4CAF50) // Vert
        2 -> Color(0xFFFFEB3B) // Jaune
        3 -> Color(0xFFFF9800) // Orange
        4 -> Color(0xFFF44336) // Rouge
        else -> MaterialTheme.colorScheme.secondaryContainer
    }

    val alertValue = when (vigilanceData.maxColorId) {
        1 -> "Vert"
        2 -> "Jaune"
        3 -> "Orange"
        4 -> "Rouge"
        else -> null
    }

    val contentColor = if (!isDark) when (vigilanceData.maxColorId) {
        2 -> Color(0xFF422B00) // Jaune (Marron foncé)
        3 -> Color(0xFFE65100) // Orange foncé
        4 -> Color(0xFFB71C1C) // Rouge foncé
        else -> MaterialTheme.colorScheme.onSecondaryContainer
    } else alertColor

    BentoCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
            .clickable { onCardClick() }
    ) {
        if (isMinified) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(alertColor.copy(alpha = 0.2f))
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = getPhenomenonIcon(mainAlert.phenomenonId),
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    text = "$alertPrefix : ${stringResource(mapPhenomenonIdToName(mainAlert.phenomenonId)).uppercase()}",
                    style = MaterialTheme.typography.labelLarge,
                    color = contentColor,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.weight(1f))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(alertColor.copy(alpha = 0.2f))
                    .padding(16.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = getPhenomenonIcon(mainAlert.phenomenonId),
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(40.dp)
                )

                Spacer(modifier = Modifier.width(16.dp))

                Column {
                    Text(
                        text = "$alertPrefix : ${stringResource(mapPhenomenonIdToName(mainAlert.phenomenonId)).uppercase()}",
                        style = MaterialTheme.typography.labelLarge,
                        color = contentColor,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (startTimeStr != null && endTimeStr != null) {
                            stringResource(
                                R.string.vigilance_level_time_format,
                                mainAlert.maxColorId,
                                alertValue ?: "",
                                "$startTimeStr$startLabel",
                                "$endTimeStr$endLabel"
                            )
                        } else {
                            stringResource(R.string.vigilance_level_ongoing_format, mainAlert.maxColorId)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = contentColor.copy(alpha = 0.8f)
                    )
                }
            }
        }
    }
}


// --- Additional Infos ---
@Composable
fun AdditionalInfos(viewModel: WeatherViewModel, context: Context) {
    Spacer(modifier = Modifier.height(24.dp))
    val userSettings by viewModel.userSettings.collectAsState()
    val selectedLocation by viewModel.selectedLocation.collectAsState()
    val technicalInfo by viewModel.forecastTechnicalInfo.collectAsState()
    val locale = remember { Locale.getDefault() }
    val runFormatter = remember { DateTimeFormatter.ofPattern("dd/MM HH:mm") }
    val runShortFormatter = remember { DateTimeFormatter.ofPattern("HH:mm") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 32.dp + 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        technicalInfo?.let { info ->
            if (userSettings.expertMode) {
                // Modèles utilisés
                Text(
                    text = "Modèles : ${info.shortTermModel} + ${info.extendedModel}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.8f),
                )
            } else {
                // Modèles utilisés
                Text(
                    text = "Source : Météo France + ECMWF",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.8f),
                )
            }

            // Dates des runs
            val shortRun = info.shortTermRunHour?.let { "${it.format(runFormatter)}" }
            val extRun = info.extendedRunHour?.let {
                if (it == info.shortTermRunHour) ""
                else if (it.dayOfMonth == info.shortTermRunHour?.dayOfMonth) it.format(runShortFormatter)
                else it.format(runFormatter)
            }
            Text(
                text = "Date : $shortRun ${if (extRun != null && extRun != "") (" / $extRun") else ""}",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.7f)
            )

            // Coordonnées, point de grille et écart
            val posStr = String.format(
                locale,
                "Position : %.4f, %.4f",
                info.requestedLat, info.requestedLon,
            )
            ResponsiveText(
                text = posStr,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.7f)
            )

            // Encart debug discret (build debug uniquement)
            if (BuildConfig.DEBUG) {
                Spacer(modifier = Modifier.height(6.dp))
                DebugTechnicalInfoBox(info = info, locale = locale)
            }
        } ?: run {
            val locationText = when (val loc = selectedLocation) {
                is LocationIdentifier.CurrentUserLocation -> stringResource(
                    R.string.location_coords_format,
                    viewModel.userLocation.collectAsState().value?.latitude ?: 0.0,
                    viewModel.userLocation.collectAsState().value?.longitude ?: 0.0
                )
                is LocationIdentifier.Saved -> stringResource(
                    R.string.location_coords_format,
                    loc.location.latitude,
                    loc.location.longitude
                )
            }

            ResponsiveText(
                text = locationText,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.7f)
            )
        }
    }
}

@Composable
private fun DebugTechnicalInfoBox(
    info: fr.matthstudio.themeteo.data.ForecastTechnicalInfo,
    locale: Locale
) {
    val runFmt = remember { DateTimeFormatter.ofPattern("dd/MM HH:mm") }
    fun formatDist(km: Double): String = if (km < 10.0) {
        String.format(locale, "%.2f km (%d m)", km, (km * 1000.0).toInt())
    } else {
        String.format(locale, "%.2f km", km)
    }

    val monoStyle = MaterialTheme.typography.labelSmall.copy(
        fontFamily = FontFamily.Monospace,
        fontSize = 10.5.sp,
        lineHeight = 14.sp
    )

    val tiers = listOfNotNull(
        info.shortTermTierDebug,
        info.mediumTermTierDebug,
        info.longTermTierDebug
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = Color.Black.copy(alpha = 0.25f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = "DEBUG (${BuildConfig.BUILD_TYPE})",
                style = monoStyle.copy(fontWeight = FontWeight.Bold),
                color = Color.White.copy(alpha = 0.85f)
            )
            Text(
                text = String.format(
                    locale,
                    "Pos : %.5f, %.5f (req: %.3f, %.3f)",
                    info.requestedLat, info.requestedLon,
                    info.queryLat, info.queryLon
                ),
                style = monoStyle,
                color = Color.White.copy(alpha = 0.72f)
            )

            tiers.forEach { tier ->
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 2.dp),
                    color = Color.White.copy(alpha = 0.12f)
                )
                val meshTag = when {
                    tier.isVariableMesh && tier.isHighRes == true -> " · HR"
                    tier.isVariableMesh && tier.isHighRes == false -> " · LR"
                    tier.isVariableMesh -> " · mesh"
                    tier.resolutionDeg != null -> " · ${tier.resolutionDeg.toBigDecimal().stripTrailingZeros().toPlainString()}°"
                    else -> ""
                }
                val runPart = tier.runHour?.let { " · ${it.format(runFmt)}" } ?: ""
                Text(
                    text = "${tier.label.padEnd(2)}  : ${tier.binFile} (${tier.model}$meshTag)$runPart",
                    style = monoStyle,
                    color = Color.White.copy(alpha = 0.84f)
                )
                Text(
                    text = "      meta: ${tier.metaFile}",
                    style = monoStyle,
                    color = Color.White.copy(alpha = 0.60f)
                )
                val ptLine = if (tier.gridLat != null && tier.gridLon != null && tier.distanceKm != null) {
                    String.format(
                        locale,
                        "      pt %.4f, %.4f · dist %s",
                        tier.gridLat, tier.gridLon,
                        formatDist(tier.distanceKm)
                    )
                } else {
                    "      pt — (indisponible)"
                }
                Text(
                    text = ptLine,
                    style = monoStyle,
                    color = Color.White.copy(alpha = 0.72f)
                )
                val coordPart = when {
                    tier.isVariableMesh -> " (mesh)"
                    tier.rowY != null && tier.colX != null -> " (${tier.rowY},${tier.colX})"
                    else -> ""
                }
                val sizePart = tier.pointByteSize?.let { " (${it}B)" } ?: ""
                val rangePart = tier.byteRange?.let { " · $it$sizePart" } ?: ""
                Text(
                    text = "      idx #${tier.pointIndex}$coordPart$rangePart",
                    style = monoStyle,
                    color = Color.White.copy(alpha = 0.65f)
                )
            }
        }
    }
}


@Composable
fun RainAlertCard(
    hourlyForecast: WeatherDataState,
    rainWithinHour: WeatherDataState = WeatherDataState.Loading
) {
    val appContext = LocalContext.current.applicationContext as TheMeteo
    val now = LocalDateTime.now()
    val currentHour = now.withMinute(0).withSecond(0).withNano(0)

    val mfForecast = (rainWithinHour as? WeatherDataState.SuccessRainWithinHour)
        ?.data?.properties?.forecast
        ?.takeIf { list -> list.isNotEmpty() && (list.maxOfOrNull { it.rainIntensity } ?: 1) > 1 }

    val mfParsed = mfForecast?.mapNotNull { interval ->
        interval.time.toEventLocalDateTime(appContext)?.let { time -> time to interval.rainIntensity }
    }

    val isRainingFromMf: Boolean? = mfParsed?.takeIf { it.isNotEmpty() }?.let { slots ->
        val currentSlot = slots.lastOrNull { (time, _) ->
            !time.isAfter(now) && !time.isBefore(now.minusMinutes(15))
        } ?: slots.firstOrNull { (time, _) ->
            !time.isBefore(now.minusMinutes(15)) && !time.isAfter(now.plusMinutes(5))
        }
        currentSlot?.let { it.second > 1 }
    }

    val hourlySteps = (hourlyForecast as? WeatherDataState.SuccessShortTermHourly)?.data
    val currentHourlyStep = hourlySteps?.find {
        it.time.withMinute(0).withSecond(0).withNano(0) == currentHour
    }

    val isRainingNow = isRainingFromMf ?: ((currentHourlyStep?.precipitation ?: 0f) > 0.1f)

    val nextRainTime: LocalDateTime? = if (isRainingNow) {
        null
    } else {
        val nextMfRain = mfParsed?.firstOrNull { (time, intensity) ->
            time.isAfter(now) && intensity > 1
        }?.first

        nextMfRain ?: hourlySteps
            ?.filter { it.time.isAfter(now) && it.time.isBefore(now.plusHours(12)) }
            ?.firstOrNull { it.precipitation > 0.1f }
            ?.time
    }

    if (isRainingNow || nextRainTime != null) {
        val targetStep = if (isRainingNow) {
            currentHourlyStep ?: hourlySteps?.minByOrNull {
                kotlin.math.abs(java.time.Duration.between(it.time, now).toMinutes())
            }
        } else {
            val targetHour = nextRainTime!!.withMinute(0).withSecond(0).withNano(0)
            hourlySteps?.find { it.time.withMinute(0).withSecond(0).withNano(0) == targetHour }
                ?: hourlySteps?.minByOrNull {
                    kotlin.math.abs(java.time.Duration.between(it.time, nextRainTime).toMinutes())
                }
        }
        val phase = resolvePrecipitationAlertPhase(targetStep)
        val icon = when (phase) {
            PrecipitationAlertPhase.SNOW, PrecipitationAlertPhase.MIXED -> Icons.Rounded.AcUnit
            PrecipitationAlertPhase.RAIN, PrecipitationAlertPhase.FREEZING_RAIN -> Icons.Rounded.WaterDrop
        }
        val ongoingRes = when (phase) {
            PrecipitationAlertPhase.SNOW -> R.string.snow_ongoing
            PrecipitationAlertPhase.MIXED -> R.string.mixed_ongoing
            PrecipitationAlertPhase.FREEZING_RAIN -> R.string.freezing_rain_ongoing
            PrecipitationAlertPhase.RAIN -> R.string.rain_ongoing
        }
        val expectedRes = when (phase) {
            PrecipitationAlertPhase.SNOW -> R.string.snow_expected
            PrecipitationAlertPhase.MIXED -> R.string.mixed_expected
            PrecipitationAlertPhase.FREEZING_RAIN -> R.string.freezing_rain_expected
            PrecipitationAlertPhase.RAIN -> R.string.rain_expected
        }
        val atFormatRes = when (phase) {
            PrecipitationAlertPhase.SNOW -> R.string.snow_at_format
            PrecipitationAlertPhase.MIXED -> R.string.mixed_at_format
            PrecipitationAlertPhase.FREEZING_RAIN -> R.string.freezing_rain_at_format
            PrecipitationAlertPhase.RAIN -> R.string.rain_at_format
        }

        BentoCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .padding(16.dp)
                    .fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column {
                    if (isRainingNow) {
                        Text(
                            text = stringResource(ongoingRes),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    } else if (nextRainTime != null) {
                        val formatter = DateTimeFormatter.ofPattern("HH:mm")
                        val rainTime = nextRainTime.format(formatter)
                        Text(
                            text = stringResource(expectedRes),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = stringResource(atFormatRes, rainTime),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun RainWithinHourCard(viewModel: WeatherViewModel) {
    val appContext = LocalContext.current.applicationContext as TheMeteo
    val rainState by viewModel.rainWithinHour.collectAsState()

    if (rainState !is WeatherDataState.SuccessRainWithinHour) return

    val rainData = (rainState as WeatherDataState.SuccessRainWithinHour).data
    val forecast = rainData.properties.forecast
    if (forecast.isEmpty()) return

    // On ne montre la carte que s'il y a de la pluie prévue (intensité > 1).
    val hasRain = forecast.any { it.rainIntensity > 1 }
    if (!hasRain) return

    var showDialog by remember { mutableStateOf(false) }

    if (showDialog) {
        RainForecastExplanationDialog(onDismiss = { showDialog = false })
    }

    BentoCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable {
                    showDialog = true
                },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Rounded.WaterDrop,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.precipitation_forecast),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Icon(
                    Icons.Rounded.Info,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            val rowHeight = 40.dp

            BoxWithConstraints {
                val parentWidth = maxWidth

                Column(modifier = Modifier.fillMaxWidth()) {

                    val isDark = isSystemInDarkTheme()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(rowHeight)
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val gridColor = if (isDark) Color.White.copy(alpha = 0.15f) else Color.Black.copy(alpha = 0.1f)
                            val strokeWidth = 0.5.dp.toPx()
                            val stepX = size.width / 12f

                            // Dessine une ligne toutes les 5 minutes (12 segments au total)
                            for (i in 0..12) {
                                val x = i * stepX
                                drawLine(
                                    color = gridColor,
                                    start = Offset(x, 0f),
                                    end = Offset(x, size.height),
                                    strokeWidth = strokeWidth
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.Start,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            for (i in forecast.indices) {
                                val interval = forecast[i]
                                val localDateTime = interval.time.toEventLocalDateTime(appContext)
                                    ?: return@Row

                                val localMinutes = localDateTime.minute
                                val previousMinutes = if (i > 0) {
                                    forecast[i - 1].time.toEventLocalDateTime(appContext)?.minute
                                        ?: return@Row
                                } else {
                                    localMinutes - 5
                                }

                                val diffMinutes = (localMinutes - previousMinutes + 60) % 60
                                val multiplicator = if (diffMinutes == 10) 2 else 1
                                val itemWidth = (parentWidth / 12) * multiplicator

                                val color = when (interval.rainIntensity) {
                                    1 -> Color.Transparent // Sec
                                    2 -> Color(0xFF90CAF9) // Light blue
                                    3 -> Color(0xFF42A5F5) // Blue
                                    4 -> Color(0xFF2962FF) // Dark blue
                                    else -> Color.Transparent
                                }

                                Box(
                                    modifier = Modifier
                                        .width(itemWidth)
                                        .padding(end = 2.dp)
                                        .fillMaxHeight(),
                                    contentAlignment = Alignment.BottomCenter
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(
                                                when (interval.rainIntensity) {
                                                    1 -> 0.dp
                                                    2 -> (rowHeight / 3) * 1
                                                    3 -> (rowHeight / 3) * 2
                                                    4 -> (rowHeight / 3) * 3
                                                    else -> rowHeight
                                                }
                                            )
                                            .background(
                                                color = color,
                                                shape = RoundedCornerShape(6.dp)
                                            )
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Start
                    ) {
                        var i = 0
                        while (i < forecast.size) {
                            val interval = forecast[i]
                            val localDateTime = interval.time.toEventLocalDateTime(appContext)

                            val localMinutes = localDateTime?.minute ?: 0
                            val previousMinutes = if (i > 0) {
                                forecast[i - 1].time.toEventLocalDateTime(appContext)?.minute ?: (localMinutes - 5)
                            } else {
                                localMinutes - 5
                            }
                            val diffMinutes = (localMinutes - previousMinutes + 60) % 60
                            val multiplicator = if (diffMinutes == 10) 2 else 1
                            val currentWidth = (parentWidth / 12) * multiplicator

                            // Si c'est un intervalle de 5 min, on fusionne la largeur de 2 cases
                            val (labelWidth, step) = if (multiplicator == 2) {
                                currentWidth to 1
                            } else if (i + 1 < forecast.size) {
                                val nextInterval = forecast[i + 1]
                                val nextDateTime = nextInterval.time.toEventLocalDateTime(appContext)
                                val nextLocalMinutes = nextDateTime?.minute ?: (localMinutes + 5)
                                val nextDiff = (nextLocalMinutes - localMinutes + 60) % 60
                                val nextMultiplicator = if (nextDiff == 10) 2 else 1
                                val nextWidth = (parentWidth / 12) * nextMultiplicator

                                (currentWidth + nextWidth) to 2
                            } else {
                                currentWidth to 1
                            }

                            if (localDateTime != null) {
                                val timeToShow = if (multiplicator == 2) {
                                    localDateTime.minusMinutes(5)
                                } else {
                                    localDateTime
                                }
                                val locale = LocalConfiguration.current.locales[0]
                                val formattedTime = String.format(
                                    locale,
                                    "%02dh%02d",
                                    timeToShow.hour,
                                    timeToShow.minute
                                )
                                Box(
                                    modifier = Modifier.width(labelWidth),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = formattedTime,
                                        style = MaterialTheme.typography.labelMedium, // Texte plus grand et lisible
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }

                            i += step
                        }
                    }
                }
            }
        }
    }
}

val LocalBentoCardDragElevation = compositionLocalOf { 0.dp }

@Composable
fun BentoCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val dragElevation = LocalBentoCardDragElevation.current
    Surface(
        modifier = if (onClick != null) modifier.clickable { onClick() } else modifier,
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.9f),
        shape = RoundedCornerShape(28.dp),
        tonalElevation = 12.dp,
        shadowElevation = dragElevation,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
    ) {
        Box {
            content()
            // No Seasonal overlay in forecastMainActivity
        }
    }
}

@Composable
private fun LongTermScenariosPreview(
    scenarios: List<SynopticScenarioUI>,
    userSettings: UserSettings,
    isBatterySaverActive: Boolean,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val animated = userSettings.enableAnimatedIcons && !isBatterySaverActive

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Scénarios synoptiques :",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Voir détails ➔",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        scenarios.forEachIndexed { index, scenario ->
            val minTempC = scenario.steps.minOfOrNull { it.tempP50 }
                ?: scenario.steps.minOfOrNull { it.tempP10 } ?: 0f
            val maxTempC = scenario.steps.maxOfOrNull { it.tempP50 }
                ?: scenario.steps.maxOfOrNull { it.tempP90 } ?: 0f

            val weatherWord = weatherCodeToSimpleWord(scenario.wmoCode) ?: SimpleWeatherWord.SUNNY

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        color = if (isBatterySaverActive) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Scénario ${index + 1} (${scenario.probability.roundToInt()}%)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Box(
                    modifier = Modifier.size(36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    LottieWeatherIcon(
                        iconPath = getLottieIconPath(weatherWord, false, isDark),
                        animate = animated,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Text(
                    text = "${UnitConverter.formatCompactTemperature(minTempC, userSettings.temperatureUnit, userSettings.roundToInt)} / ${UnitConverter.formatCompactTemperature(maxTempC, userSettings.temperatureUnit, userSettings.roundToInt)}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun SingleScenarioFallbackPreview(
    scenario: DailyScenario,
    userSettings: UserSettings,
    isBatterySaverActive: Boolean,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val animated = userSettings.enableAnimatedIcons && !isBatterySaverActive
    val weatherWord = weatherCodeToSimpleWord(scenario.wmo) ?: SimpleWeatherWord.SUNNY

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Scénario synoptique :",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Voir détails ➔",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    color = if (isBatterySaverActive) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(12.dp)
                )
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Scénario principal (${scenario.percentage}%)",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Box(
                modifier = Modifier.size(36.dp),
                contentAlignment = Alignment.Center
            ) {
                LottieWeatherIcon(
                    iconPath = getLottieIconPath(weatherWord, false, isDark),
                    animate = animated,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Text(
                text = "${UnitConverter.formatCompactTemperature(scenario.minTemperature, userSettings.temperatureUnit, userSettings.roundToInt)} / ${UnitConverter.formatCompactTemperature(scenario.maxTemperature, userSettings.temperatureUnit, userSettings.roundToInt)}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}