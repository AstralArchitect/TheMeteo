/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.dayGraphsActivity

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.times
import fr.matthstudio.themeteo.AppStateManager
import fr.matthstudio.themeteo.R
import fr.matthstudio.themeteo.TheMeteo
import fr.matthstudio.themeteo.WeatherDataState
import fr.matthstudio.themeteo.data.ThemeMode
import fr.matthstudio.themeteo.data.WindUnit
import fr.matthstudio.themeteo.forecastMainActivity.InfoExplanationDialog
import fr.matthstudio.themeteo.forecastMainActivity.LottieWeatherIcon
import fr.matthstudio.themeteo.forecastMainActivity.PrecipitationExplanationDialog
import fr.matthstudio.themeteo.forecastMainActivity.ResponsiveText
import fr.matthstudio.themeteo.forecastMainActivity.getLottieIconPath
import fr.matthstudio.themeteo.forecastMainActivity.weatherCodeToSimpleWord
import fr.matthstudio.themeteo.ui.ConfidenceExplanationDialog
import fr.matthstudio.themeteo.ui.DayGraphsConfidenceBanner
import fr.matthstudio.themeteo.ui.TheMeteoBlurHost
import fr.matthstudio.themeteo.ui.theme.TheMeteoTheme
import fr.matthstudio.themeteo.utilClasses.UnitConverter
import fr.matthstudio.themeteo.utilClasses.computeMediumTermConfidence
import fr.matthstudio.themeteo.utilsActivities.SettingsActivity
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class DayGraphsActivity : ComponentActivity() {

    private lateinit var weatherViewModel: WeatherViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        var startDateTime: LocalDateTime? = try {
            val dateStr = intent.getStringExtra("START_DATE_TIME")
            if (dateStr != null) LocalDateTime.parse(dateStr) else null
        } catch (e: Exception) {
            null
        }

        if (startDateTime == null) {
            startDateTime = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getSerializableExtra("START_DATE_TIME", LocalDateTime::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getSerializableExtra("START_DATE_TIME") as? LocalDateTime
            }
        }

        val fullPeriod = intent.getBooleanExtra("FULL_PERIOD", false)
        val isRolling24h = intent.getBooleanExtra("IS_ROLLING_24H", false)
        val initialScenarioIndex = intent.getIntExtra("SCENARIO_INDEX", 0)

        if (startDateTime == null) {
            Log.e("DayGraphsActivity", "start date time is null. Defaulting to now.")
            startDateTime = LocalDateTime.now()
        }

        val app = (this.application as TheMeteo)
        val resolvedStart = startDateTime
        val factory = object : androidx.lifecycle.ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                return WeatherViewModel(
                    weatherParser = app.container.weatherParser,
                    initialStartDateTime = resolvedStart,
                    fullPeriod = fullPeriod,
                    initialRolling24h = isRolling24h,
                    telemetryManager = app.container.telemetryManager
                ) as T
            }
        }
        weatherViewModel = androidx.lifecycle.ViewModelProvider(this, factory)[WeatherViewModel::class.java]

        enableEdgeToEdge()
        setContent {
            val userSettings by weatherViewModel.userSettings.collectAsState()
            val isNight by weatherViewModel.isNight.collectAsState()
            val currentWmo by weatherViewModel.currentWmo.collectAsState()

            TheMeteoTheme(
                themeMode = userSettings?.themeMode ?: ThemeMode.FIXED,
                currentWmoCode = currentWmo,
                isNight = isNight
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        TheMeteoBlurHost {
                            GraphsScreen(weatherViewModel, fullPeriod, initialScenarioIndex)
                        }
                    }
                }
            }
        }
    }
}

private enum class GraphInfoHint {
    PRECIPITATION_SHORT,
    PRECIPITATION_MEDIUM,
    PRECIPITATION_PROB,
    RAIN,
    SNOWFALL,
    WIND,
    DEW_POINT,
    CLOUD_LAYERS,
    MEDIUM_TERM_PERCENTILES,
    MEDIUM_TERM_CONFIDENCE
}

@Composable
private fun GraphTitleWithInfo(
    text: String,
    infoContentDescription: String = stringResource(R.string.info_icon_cd),
    modifier: Modifier = Modifier,
    onInfoClick: () -> Unit
) {
    Row(
        modifier = modifier.clickable(onClick = onInfoClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(text = text)
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = infoContentDescription,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun GraphsScreen(viewModel: WeatherViewModel, fullPeriod: Boolean = false, initialScenarioIndex: Int = 0) {

    val context = LocalContext.current
    val forecast by viewModel.hourlyForecast.collectAsState()
    val scrollState = rememberScrollState()
    val userSettings by viewModel.userSettings.collectAsState()
    val settings = userSettings ?: return
    val currentStartDateTime by viewModel.currentStartDateTime.collectAsState()

    val verticalScrollState = rememberScrollState()
    val isRolling24h by viewModel.isRolling24h.collectAsState()
    val mediumConfidence = remember(forecast) {
        (forecast as? WeatherDataState.SuccessMediumTermHourly)
            ?.data
            ?.takeIf { it.isNotEmpty() }
            ?.let { computeMediumTermConfidence(it) }
    }

    val hasScrolled = remember { mutableStateOf(false) }
    var activeInfoHint by remember { mutableStateOf<GraphInfoHint?>(null) }

    when (activeInfoHint) {
        GraphInfoHint.PRECIPITATION_SHORT -> PrecipitationExplanationDialog(
            isShortTerm = true,
            isExpertMode = settings.expertMode,
            onDismiss = { activeInfoHint = null }
        )
        GraphInfoHint.PRECIPITATION_MEDIUM -> PrecipitationExplanationDialog(
            isShortTerm = false,
            isExpertMode = settings.expertMode,
            onDismiss = { activeInfoHint = null }
        )
        GraphInfoHint.PRECIPITATION_PROB -> InfoExplanationDialog(
            title = stringResource(R.string.precipitation_prob_explanation_title),
            body = stringResource(R.string.precipitation_prob_explanation_body),
            onDismiss = { activeInfoHint = null }
        )
        GraphInfoHint.RAIN -> InfoExplanationDialog(
            title = stringResource(R.string.rain_explanation_title),
            body = stringResource(R.string.rain_explanation_body),
            onDismiss = { activeInfoHint = null }
        )
        GraphInfoHint.SNOWFALL -> InfoExplanationDialog(
            title = stringResource(R.string.snowfall_explanation_title),
            body = stringResource(R.string.snowfall_explanation_body),
            onDismiss = { activeInfoHint = null }
        )
        GraphInfoHint.WIND -> InfoExplanationDialog(
            title = stringResource(R.string.wind_explanation_title),
            body = stringResource(R.string.wind_explanation_body),
            onDismiss = { activeInfoHint = null }
        )
        GraphInfoHint.DEW_POINT -> InfoExplanationDialog(
            title = stringResource(R.string.dew_point_explanation_title),
            body = stringResource(R.string.dew_point_explanation_body),
            onDismiss = { activeInfoHint = null }
        )
        GraphInfoHint.CLOUD_LAYERS -> InfoExplanationDialog(
            title = stringResource(R.string.cloud_layers_explanation_title),
            body = stringResource(R.string.cloud_layers_explanation_body),
            onDismiss = { activeInfoHint = null }
        )
        GraphInfoHint.MEDIUM_TERM_PERCENTILES -> InfoExplanationDialog(
            title = stringResource(R.string.percentiles_explanation_title),
            body = stringResource(R.string.percentiles_explanation_body),
            onDismiss = { activeInfoHint = null }
        )
        GraphInfoHint.MEDIUM_TERM_CONFIDENCE -> mediumConfidence?.let { assessment ->
            ConfidenceExplanationDialog(
                assessment = assessment,
                onOpenSettings = {
                    context.startActivity(Intent(context, SettingsActivity::class.java))
                },
                onDismiss = { activeInfoHint = null }
            )
        }
        null -> Unit
    }
    val density = LocalDensity.current
    val contentWidth = when (forecast) {
        is WeatherDataState.SuccessShortTermHourly -> {
            (forecast as WeatherDataState.SuccessShortTermHourly).data.size * 52.dp
        }

        is WeatherDataState.SuccessMediumTermHourly -> {
            (forecast as WeatherDataState.SuccessMediumTermHourly).data.size * 65.dp
        }

        else -> {
            1250.dp
        }
    }

    LaunchedEffect(currentStartDateTime) {
        hasScrolled.value = false
    }

    LaunchedEffect(forecast) {
        if (forecast is WeatherDataState.SuccessShortTermHourly && !hasScrolled.value && !fullPeriod) {
            val data = (forecast as WeatherDataState.SuccessShortTermHourly).data
            if (data.isNotEmpty()) {
                val targetHour = currentStartDateTime.withMinute(0).withSecond(0).withNano(0)
                val targetIndex = data.indexOfFirst { it.time.withMinute(0).withSecond(0).withNano(0) == targetHour }
                val indexToScroll = if (targetIndex != -1) targetIndex else data.indexOfFirst { it.time.hour == 6 }
                if (indexToScroll > 0) {
                    val contentWidthPx = with(density) { contentWidth.toPx() }
                    val xPadding = with(density) { 20.dp.toPx() }
                    val xStep = (contentWidthPx - 2 * xPadding) / (data.size - 1).coerceAtLeast(1)
                    val scrollOffset = xPadding + indexToScroll * xStep - (xStep / 2)
                    scrollState.scrollTo(scrollOffset.toInt())

                    hasScrolled.value = true
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Top
        ) {
            if (!fullPeriod && !isRolling24h) {
                DaySelector(viewModel)
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 16.dp, end = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Top
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    ResponsiveText(
                        text = if (fullPeriod)
                            stringResource(R.string.full_period_forecast)
                        else if (!isRolling24h)
                            stringResource(R.string.forecast_for_the, currentStartDateTime.format(DateTimeFormatter.ofPattern("dd MMMM yyyy")))
                        else
                            stringResource(R.string.next_24h_forecast),
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

                val hasMissingHistory = (forecast as? WeatherDataState.SuccessShortTermHourly)?.data?.any { it.isMissingData } == true
                if (hasMissingHistory) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.missing_history_banner),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (!settings.expertMode && mediumConfidence != null) {
                    DayGraphsConfidenceBanner(
                        assessment = mediumConfidence,
                        onClick = { activeInfoHint = GraphInfoHint.MEDIUM_TERM_CONFIDENCE },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                    )
                }

                val hasWmo = when (val currentForecast = forecast) {
                    is WeatherDataState.SuccessShortTermHourly -> currentForecast.data.isNotEmpty()
                    is WeatherDataState.SuccessMediumTermHourly -> currentForecast.data.isNotEmpty()
                    else -> false
                }

                if (hasWmo) {
                    WeatherIconGraph(
                        modifier = Modifier.padding(top = 8.dp),
                        viewModel = viewModel,
                        scrollState = scrollState,
                        contentWidth = contentWidth,
                        iconSize = 65.dp
                    )
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    val currentForecast = forecast
                    val hasHourlyData = (currentForecast is WeatherDataState.SuccessShortTermHourly && currentForecast.data.isNotEmpty()) ||
                            (currentForecast is WeatherDataState.SuccessMediumTermHourly && currentForecast.data.isNotEmpty())
                    if (hasHourlyData) {
                        Box(modifier = Modifier
                            .matchParentSize()
                            .horizontalScroll(scrollState)
                        ) {
                            BackgroundGrid(
                                forecast = currentForecast,
                                contentWidth = contentWidth
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(verticalScrollState)
                            .padding(top = 10.dp),
                    ) {
                        val titleModifier = Modifier.padding(vertical = 4.dp, horizontal = 8.dp)

                        if (forecast == WeatherDataState.Loading) {
                            CircularProgressIndicator(modifier = Modifier.padding(vertical = 50.dp))
                        } else if (forecast is WeatherDataState.SuccessShortTermHourly && (forecast as WeatherDataState.SuccessShortTermHourly).data.isNotEmpty()) {
                            val hourlyData = (forecast as WeatherDataState.SuccessShortTermHourly).data

                            // Temperature
                            Text(
                                text = stringResource(R.string.temperature) + " (${UnitConverter.getSymbolWithDegree(settings.temperatureUnit)})",
                                modifier = titleModifier
                            )
                            GenericGraph(
                                viewModel = viewModel,
                                graphType = GraphType.TEMP,
                                graphColor = Color(0xFFFFF176),
                                scrollState = scrollState,
                                contentWidth = contentWidth
                            )
                            Spacer(modifier = Modifier.height(16.dp))

                            // Apparent Temperature
                            Text(
                                text = stringResource(R.string.apparent_temperature) + " (${UnitConverter.getSymbolWithDegree(settings.temperatureUnit)})",
                                modifier = titleModifier
                            )
                            GenericGraph(
                                viewModel = viewModel,
                                graphType = GraphType.A_TEMP,
                                graphColor = Color(0xFFFFD54F),
                                scrollState = scrollState,
                                contentWidth = contentWidth
                            )
                            Spacer(modifier = Modifier.height(16.dp))

                            // Precipitation Probability
                            if (hourlyData.any { it.precipitationProbability != null }) {
                                GraphTitleWithInfo(
                                    text = stringResource(R.string.precipitation_prob),
                                    modifier = titleModifier,
                                    onInfoClick = { activeInfoHint = GraphInfoHint.PRECIPITATION_PROB }
                                )
                                GenericGraph(
                                    viewModel = viewModel,
                                    graphType = GraphType.PRECIPITATION_PROB,
                                    graphColor = Color(0xFF64B5F6),
                                    scrollState = scrollState,
                                    valueRange = 0f..100f,
                                    contentWidth = contentWidth
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                            }

                            // Precipitation
                            if ((hourlyData.maxOfOrNull { maxOf(it.precipitation, it.precipitationCond, it.precipitationQ90) } ?: 0f) >= 0.02f) {
                                GraphTitleWithInfo(
                                    text = stringResource(R.string.precipitation),
                                    infoContentDescription = stringResource(R.string.precipitation_info_cd),
                                    modifier = titleModifier,
                                    onInfoClick = { activeInfoHint = GraphInfoHint.PRECIPITATION_SHORT }
                                )
                                GenericGraph(
                                    viewModel = viewModel,
                                    graphType = GraphType.PRECIPITATION,
                                    graphColor = Color(0xFF64B5F6),
                                    scrollState = scrollState,
                                    valueRange = 0f..3f,
                                    contentWidth = contentWidth
                                )
                                Spacer(modifier = Modifier.height(16.dp))

                                if (hourlyData.any { effectiveSnowfall(it.precipitation, it.snowfall, it.temperature, it.temperature, it.wmoCode) >= 0.02f }) {
                                    // Rain
                                    if (hourlyData.any { effectiveLiquidRain(it.precipitation, it.snowfall, it.temperature, it.temperature, it.wmoCode) >= 0.02f } && settings.expertMode) {
                                        GraphTitleWithInfo(
                                            text = stringResource(R.string.rain),
                                            modifier = titleModifier,
                                            onInfoClick = { activeInfoHint = GraphInfoHint.RAIN }
                                        )
                                        GenericGraph(
                                            viewModel = viewModel,
                                            graphType = GraphType.RAIN,
                                            graphColor = Color(0xFF64B5F6),
                                            scrollState = scrollState,
                                            valueRange = 0f..3f,
                                            contentWidth = contentWidth
                                        )
                                        Spacer(modifier = Modifier.height(16.dp))
                                    }

                                    // Snowfall
                                    GraphTitleWithInfo(
                                        text = stringResource(R.string.snowfall_cm_h),
                                        modifier = titleModifier,
                                        onInfoClick = { activeInfoHint = GraphInfoHint.SNOWFALL }
                                    )
                                    GenericGraph(
                                        viewModel = viewModel,
                                        graphType = GraphType.SNOWFALL,
                                        graphColor = Color(0xFFFFFFFF),
                                        scrollState = scrollState,
                                        valueRange = 0f..3f,
                                        contentWidth = contentWidth
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp)
                                        .background(
                                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
                                            shape = RoundedCornerShape(16.dp)
                                        )
                                        .padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stringResource(R.string.no_precipitations),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                Spacer(modifier = Modifier.height(16.dp))
                            }

                            // Wind Speed
                            GraphTitleWithInfo(
                                text = stringResource(R.string.wind_speed) + " (${if (settings.windUnit == WindUnit.KPH) "km/h" else "mph"})",
                                modifier = titleModifier,
                                onInfoClick = { activeInfoHint = GraphInfoHint.WIND }
                            )
                            GenericGraph(
                                viewModel = viewModel,
                                graphType = GraphType.WIND_SPEED,
                                graphColor = Color(0xFFAED581),
                                scrollState = scrollState,
                                contentWidth = contentWidth
                            )
                            Spacer(modifier = Modifier.height(16.dp))

                            // Humidity & Dew Point
                            if (hourlyData.any { it.humidity != null }) {
                                Text(text = stringResource(R.string.humidity), modifier = titleModifier)
                                GenericGraph(
                                    viewModel = viewModel,
                                    graphType = GraphType.HUMIDITY,
                                    graphColor = Color(0xFF4DD0E1),
                                    scrollState = scrollState,
                                    valueRange = 0f..100f,
                                    contentWidth = contentWidth
                                )
                                Spacer(modifier = Modifier.height(16.dp))

                                GraphTitleWithInfo(
                                    text = stringResource(R.string.dew_point) + " (${UnitConverter.getSymbolWithDegree(settings.temperatureUnit)})",
                                    modifier = titleModifier,
                                    onInfoClick = { activeInfoHint = GraphInfoHint.DEW_POINT }
                                )
                                GenericGraph(
                                    viewModel = viewModel,
                                    graphType = GraphType.DEW_POINT,
                                    graphColor = Color(0xFFFF8A65),
                                    scrollState = scrollState,
                                    contentWidth = contentWidth
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                            }

                            // Cloud Cover
                            if (settings.expertMode && !(hourlyData.any { it.cloudCoverHigh == -1 } || hourlyData.any { it.cloudCoverMid == -1 } || hourlyData.any { it.cloudCoverLow == -1 })) {
                                if (hourlyData.any { it.cloudCoverHigh != null }) {
                                    GraphTitleWithInfo(
                                        text = "Nuages hauts (%)",
                                        modifier = titleModifier,
                                        onInfoClick = { activeInfoHint = GraphInfoHint.CLOUD_LAYERS }
                                    )
                                    GenericGraph(
                                        viewModel = viewModel,
                                        graphType = GraphType.CLOUD_COVER_HIGH,
                                        graphColor = Color(0xFFB0C4DE),
                                        scrollState = scrollState,
                                        valueRange = 0f..100f,
                                        contentWidth = contentWidth
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                }

                                if (hourlyData.any { it.cloudCoverMid != null }) {
                                    GraphTitleWithInfo(
                                        text = "Nuages moyens (%)",
                                        modifier = titleModifier,
                                        onInfoClick = { activeInfoHint = GraphInfoHint.CLOUD_LAYERS }
                                    )
                                    GenericGraph(
                                        viewModel = viewModel,
                                        graphType = GraphType.CLOUD_COVER_MID,
                                        graphColor = Color(0xFF7B92A8),
                                        scrollState = scrollState,
                                        valueRange = 0f..100f,
                                        contentWidth = contentWidth
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                }

                                if (hourlyData.any { it.cloudCoverLow != null }) {
                                    GraphTitleWithInfo(
                                        text = "Nuages bas (%)",
                                        modifier = titleModifier,
                                        onInfoClick = { activeInfoHint = GraphInfoHint.CLOUD_LAYERS }
                                    )
                                    GenericGraph(
                                        viewModel = viewModel,
                                        graphType = GraphType.CLOUD_COVER_LOW,
                                        graphColor = Color(0xFF52687D),
                                        scrollState = scrollState,
                                        valueRange = 0f..100f,
                                        contentWidth = contentWidth
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                }
                            } else {
                                if (hourlyData.any { it.cloudCoverTotal != null }) {
                                    Text(text = stringResource(R.string.cloud_cover), modifier = titleModifier)
                                    GenericGraph(
                                        viewModel = viewModel,
                                        graphType = GraphType.CLOUD_COVER,
                                        graphColor = Color(0xFF8E9AAF),
                                        scrollState = scrollState,
                                        valueRange = 0f..100f,
                                        contentWidth = contentWidth
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                }
                            }

                            // Pressure
                            Text(text = stringResource(R.string.pressure), modifier = titleModifier)
                            GenericGraph(
                                viewModel = viewModel,
                                graphType = GraphType.PRESSURE,
                                graphColor = Color(0xFF9575CD),
                                scrollState = scrollState,
                                contentWidth = contentWidth
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                        } else if (forecast is WeatherDataState.SuccessMediumTermHourly && (forecast as WeatherDataState.SuccessMediumTermHourly).data.isNotEmpty()) {
                            val mediumData = (forecast as WeatherDataState.SuccessMediumTermHourly).data

                            if (settings.expertMode) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    modifier = Modifier
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                        .clickable { activeInfoHint = GraphInfoHint.MEDIUM_TERM_PERCENTILES }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Info,
                                            contentDescription = stringResource(R.string.info_icon_cd),
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = stringResource(R.string.uncertainty_range),
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                            }

                            // 1. Temperature
                            Text(
                                text = stringResource(R.string.temperature) + " (${UnitConverter.getSymbolWithDegree(settings.temperatureUnit)})",
                                modifier = titleModifier
                            )
                            if (settings.expertMode) {
                                MediumTermTripleLineGraph(
                                    steps = mediumData,
                                    valueExtractorP10 = { UnitConverter.convertTemperature(it.tempP10, settings.temperatureUnit) },
                                    valueExtractorP50 = { UnitConverter.convertTemperature(it.tempP50, settings.temperatureUnit) },
                                    valueExtractorP90 = { UnitConverter.convertTemperature(it.tempP90, settings.temperatureUnit) },
                                    mainColor = Color(0xFFFFF176),
                                    scrollState = scrollState,
                                    contentWidth = contentWidth,
                                    isTemperature = true
                                )
                            } else {
                                GenericGraphGlobal(
                                    fullForecast = forecast,
                                    roundToInt = settings.roundToInt,
                                    temperatureUnit = settings.temperatureUnit,
                                    windUnit = settings.windUnit,
                                    graphType = GraphType.TEMP,
                                    graphColor = Color(0xFFFFF176),
                                    scrollState = scrollState,
                                    contentWidth = contentWidth
                                )
                            }
                            Spacer(modifier = Modifier.height(16.dp))

                            // 2. Apparent Temperature
                            Text(
                                text = stringResource(R.string.apparent_temperature) + " (${UnitConverter.getSymbolWithDegree(settings.temperatureUnit)})",
                                modifier = titleModifier
                            )
                            if (settings.expertMode) {
                                MediumTermTripleLineGraph(
                                    steps = mediumData,
                                    valueExtractorP10 = { UnitConverter.convertTemperature(it.apparentTempP10, settings.temperatureUnit) },
                                    valueExtractorP50 = { UnitConverter.convertTemperature(it.apparentTempP50, settings.temperatureUnit) },
                                    valueExtractorP90 = { UnitConverter.convertTemperature(it.apparentTempP90, settings.temperatureUnit) },
                                    mainColor = Color(0xFFFFD54F),
                                    scrollState = scrollState,
                                    contentWidth = contentWidth,
                                    isTemperature = true
                                )
                            } else {
                                GenericGraphGlobal(
                                    fullForecast = forecast,
                                    roundToInt = settings.roundToInt,
                                    temperatureUnit = settings.temperatureUnit,
                                    windUnit = settings.windUnit,
                                    graphType = GraphType.A_TEMP,
                                    graphColor = Color(0xFFFFD54F),
                                    scrollState = scrollState,
                                    contentWidth = contentWidth
                                )
                            }
                            Spacer(modifier = Modifier.height(16.dp))

                            // 3. Precipitation Probability (%)
                            if (mediumData.any { it.precipitationProbability >= 0 }) {
                                GraphTitleWithInfo(
                                    text = stringResource(R.string.precipitation_prob),
                                    modifier = titleModifier,
                                    onInfoClick = { activeInfoHint = GraphInfoHint.PRECIPITATION_PROB }
                                )
                                GenericGraphGlobal(
                                    fullForecast = forecast,
                                    roundToInt = settings.roundToInt,
                                    temperatureUnit = settings.temperatureUnit,
                                    windUnit = settings.windUnit,
                                    graphType = GraphType.PRECIPITATION_PROB,
                                    graphColor = Color(0xFF64B5F6),
                                    valueRange = 0f..100f,
                                    scrollState = scrollState,
                                    contentWidth = contentWidth
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                            }

                            // 4. Total Precipitation (mm/3h)
                            if (mediumData.any { it.totalPrecipitation >= 0.02f }) {
                                GraphTitleWithInfo(
                                    text = stringResource(R.string.precipitation_medium),
                                    infoContentDescription = stringResource(R.string.precipitation_info_cd),
                                    modifier = titleModifier,
                                    onInfoClick = { activeInfoHint = GraphInfoHint.PRECIPITATION_MEDIUM }
                                )
                                GenericGraphGlobal(
                                    fullForecast = forecast,
                                    roundToInt = false,
                                    temperatureUnit = settings.temperatureUnit,
                                    windUnit = settings.windUnit,
                                    graphType = GraphType.PRECIPITATION,
                                    graphColor = Color(0xFF29B6F6),
                                    valueRange = 0f..3f,
                                    scrollState = scrollState,
                                    contentWidth = contentWidth
                                )
                                Spacer(modifier = Modifier.height(16.dp))

                                val hasMediumSnow = mediumData.any {
                                    effectiveSnowfall(it.totalPrecipitation, it.snowPrecipitation, it.tempP50, it.tempP90, it.wmoCode) >= 0.02f
                                }
                                val hasMediumRain = mediumData.any {
                                    effectiveLiquidRain(it.totalPrecipitation, it.snowPrecipitation, it.tempP50, it.tempP90, it.wmoCode) >= 0.02f
                                }
                                if (hasMediumSnow) {
                                    if (hasMediumRain && settings.expertMode) {
                                        GraphTitleWithInfo(
                                            text = stringResource(R.string.rain_medium),
                                            modifier = titleModifier,
                                            onInfoClick = { activeInfoHint = GraphInfoHint.RAIN }
                                        )
                                        GenericGraphGlobal(
                                            fullForecast = forecast,
                                            roundToInt = false,
                                            temperatureUnit = settings.temperatureUnit,
                                            windUnit = settings.windUnit,
                                            graphType = GraphType.RAIN,
                                            graphColor = Color(0xFF64B5F6),
                                            valueRange = 0f..3f,
                                            scrollState = scrollState,
                                            contentWidth = contentWidth
                                        )
                                        Spacer(modifier = Modifier.height(16.dp))
                                    }

                                    GraphTitleWithInfo(
                                        text = stringResource(R.string.snowfall_cm_3h),
                                        modifier = titleModifier,
                                        onInfoClick = { activeInfoHint = GraphInfoHint.SNOWFALL }
                                    )
                                    GenericGraphGlobal(
                                        fullForecast = forecast,
                                        roundToInt = false,
                                        temperatureUnit = settings.temperatureUnit,
                                        windUnit = settings.windUnit,
                                        graphType = GraphType.SNOWFALL,
                                        graphColor = Color(0xFFFFFFFF),
                                        valueRange = 0f..3f,
                                        scrollState = scrollState,
                                        contentWidth = contentWidth,
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp)
                                        .background(
                                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
                                            shape = RoundedCornerShape(16.dp)
                                        )
                                        .padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stringResource(R.string.no_precipitations),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                Spacer(modifier = Modifier.height(16.dp))
                            }

                            // 5. Wind Speed
                            GraphTitleWithInfo(
                                text = stringResource(R.string.wind_speed) + " (${if (settings.windUnit == WindUnit.KPH) "km/h" else "mph"})",
                                modifier = titleModifier,
                                onInfoClick = { activeInfoHint = GraphInfoHint.WIND }
                            )
                            if (settings.expertMode) {
                                MediumTermTripleLineGraph(
                                    steps = mediumData,
                                    valueExtractorP10 = { UnitConverter.convertWind(it.windSpeedP10, settings.windUnit) },
                                    valueExtractorP50 = { UnitConverter.convertWind(it.windSpeedP50, settings.windUnit) },
                                    valueExtractorP90 = { UnitConverter.convertWind(it.windSpeedP90, settings.windUnit) },
                                    mainColor = Color(0xFFAED581),
                                    valueRange = 0f..10f,
                                    scrollState = scrollState,
                                    contentWidth = contentWidth
                                )
                            } else {
                                GenericGraphGlobal(
                                    fullForecast = forecast,
                                    roundToInt = settings.roundToInt,
                                    temperatureUnit = settings.temperatureUnit,
                                    windUnit = settings.windUnit,
                                    graphType = GraphType.WIND_SPEED,
                                    graphColor = Color(0xFFAED581),
                                    scrollState = scrollState,
                                    contentWidth = contentWidth
                                )
                            }
                            Spacer(modifier = Modifier.height(16.dp))

                            // 6. Wind Gusts
                            GraphTitleWithInfo(
                                text = "Rafales de vent (${if (settings.windUnit == WindUnit.KPH) "km/h" else "mph"})",
                                modifier = titleModifier,
                                onInfoClick = { activeInfoHint = GraphInfoHint.WIND }
                            )
                            if (settings.expertMode) {
                                MediumTermTripleLineGraph(
                                    steps = mediumData,
                                    valueExtractorP10 = { UnitConverter.convertWind(it.windGustP10, settings.windUnit) },
                                    valueExtractorP50 = { UnitConverter.convertWind(it.windGustP50, settings.windUnit) },
                                    valueExtractorP90 = { UnitConverter.convertWind(it.windGustP90, settings.windUnit) },
                                    mainColor = Color(0xFF7CB342),
                                    valueRange = 0f..10f,
                                    scrollState = scrollState,
                                    contentWidth = contentWidth
                                )
                            } else {
                                GenericGraphGlobal(
                                    fullForecast = forecast,
                                    roundToInt = settings.roundToInt,
                                    temperatureUnit = settings.temperatureUnit,
                                    windUnit = settings.windUnit,
                                    graphType = GraphType.WIND_GUST,
                                    graphColor = Color(0xFF7CB342),
                                    scrollState = scrollState,
                                    contentWidth = contentWidth
                                )
                            }
                            Spacer(modifier = Modifier.height(16.dp))

                            // 7. Humidity
                            Text(text = stringResource(R.string.humidity), modifier = titleModifier)
                            if (settings.expertMode) {
                                MediumTermTripleLineGraph(
                                    steps = mediumData,
                                    valueExtractorP10 = { it.humidityP10.toFloat() },
                                    valueExtractorP50 = { it.humidityP50.toFloat() },
                                    valueExtractorP90 = { it.humidityP90.toFloat() },
                                    mainColor = Color(0xFF4DD0E1),
                                    valueRange = 0f..100f,
                                    scrollState = scrollState,
                                    contentWidth = contentWidth
                                )
                            } else {
                                GenericGraphGlobal(
                                    fullForecast = forecast,
                                    roundToInt = settings.roundToInt,
                                    temperatureUnit = settings.temperatureUnit,
                                    windUnit = settings.windUnit,
                                    graphType = GraphType.HUMIDITY,
                                    graphColor = Color(0xFF4DD0E1),
                                    valueRange = 0f..100f,
                                    scrollState = scrollState,
                                    contentWidth = contentWidth
                                )
                            }
                            Spacer(modifier = Modifier.height(16.dp))

                            // 8. Cloud Cover (%)
                            Text(text = stringResource(R.string.cloud_cover), modifier = titleModifier)
                            if (settings.expertMode) {
                                MediumTermTripleLineGraph(
                                    steps = mediumData,
                                    valueExtractorP10 = { it.cloudCoverP10.toFloat() },
                                    valueExtractorP50 = { it.cloudCoverTotal.toFloat() },
                                    valueExtractorP90 = { it.cloudCoverP90.toFloat() },
                                    mainColor = Color(0xFF8E9AAF),
                                    valueRange = 0f..100f,
                                    scrollState = scrollState,
                                    contentWidth = contentWidth
                                )
                            } else {
                                GenericGraphGlobal(
                                    fullForecast = forecast,
                                    roundToInt = settings.roundToInt,
                                    temperatureUnit = settings.temperatureUnit,
                                    windUnit = settings.windUnit,
                                    graphType = GraphType.CLOUD_COVER,
                                    graphColor = Color(0xFF8E9AAF),
                                    valueRange = 0f..100f,
                                    scrollState = scrollState,
                                    contentWidth = contentWidth
                                )
                            }
                            Spacer(modifier = Modifier.height(16.dp))

                            // 9. Pressure
                            Text(text = stringResource(R.string.pressure), modifier = titleModifier)
                            if (settings.expertMode) {
                                MediumTermTripleLineGraph(
                                    steps = mediumData,
                                    valueExtractorP10 = { it.pressureP10 },
                                    valueExtractorP50 = { it.pressureP50 },
                                    valueExtractorP90 = { it.pressureP90 },
                                    mainColor = Color(0xFF9575CD),
                                    scrollState = scrollState,
                                    contentWidth = contentWidth
                                )
                            } else {
                                GenericGraphGlobal(
                                    fullForecast = forecast,
                                    roundToInt = settings.roundToInt,
                                    temperatureUnit = settings.temperatureUnit,
                                    windUnit = settings.windUnit,
                                    graphType = GraphType.PRESSURE,
                                    graphColor = Color(0xFF9575CD),
                                    scrollState = scrollState,
                                    contentWidth = contentWidth
                                )
                            }
                            Spacer(modifier = Modifier.height(24.dp))
                        } else if (forecast is WeatherDataState.SuccessLongTermDaily && (forecast as WeatherDataState.SuccessLongTermDaily).data.isNotEmpty()) {
                            val currentDay = (forecast as WeatherDataState.SuccessLongTermDaily).data.firstOrNull()
                            if (currentDay != null) {
                                LongTermDayPreview(dayForecast = currentDay, initialScenarioIndex = initialScenarioIndex)
                            }
                        } else {
                            Text(stringResource(R.string.no_data_available_for_day))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DaySelector(viewModel: WeatherViewModel) {
    val availableDaysState by viewModel.availableDays.collectAsState()
    val currentStartDate by viewModel.currentStartDateTime.collectAsState()
    val userSettings by viewModel.userSettings.collectAsState()
    val settings = userSettings ?: return
    val isBatterySaverActive by AppStateManager.isBatterySaverActive.collectAsState()

    val listState = rememberLazyListState()
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current

    val screenWidthPx = with(density) { configuration.screenWidthDp.dp.toPx() }
    val approxItemWidthPx = with(density) { 72.dp.toPx() }

    if (availableDaysState is WeatherDataState.SuccessDaily) {
        val days = (availableDaysState as WeatherDataState.SuccessDaily).data

        LaunchedEffect(currentStartDate, days) {
            val selectedIndex = days.indexOfFirst { it.date == currentStartDate.toLocalDate() }
            if (selectedIndex >= 0) {
                val visibleItem = listState.layoutInfo.visibleItemsInfo.find { it.index == selectedIndex }
                val itemSize = visibleItem?.size ?: approxItemWidthPx.toInt()
                val viewportWidth = if (listState.layoutInfo.viewportSize.width > 0)
                    listState.layoutInfo.viewportSize.width
                else
                    screenWidthPx.toInt()

                val offset = -(viewportWidth / 2 - itemSize / 2)

                listState.animateScrollToItem(
                    index = selectedIndex,
                    scrollOffset = offset
                )
            }
        }

        LazyRow(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 16.dp)
        ) {
            items(days) { dailyReading ->
                val isSelected = dailyReading.date == currentStartDate.toLocalDate()
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    tonalElevation = if (isSelected) 0.dp else 2.dp,
                    modifier = Modifier.clickable {
                        viewModel.updateStartDate(dailyReading.date.atStartOfDay())
                    }
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = dailyReading.date.format(DateTimeFormatter.ofPattern("EEE")) + " " + dailyReading.date.dayOfMonth.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                        )

                        val weatherWord = weatherCodeToSimpleWord(dailyReading.wmoCode)
                        if (weatherWord != null) {
                            LottieWeatherIcon(
                                iconPath = getLottieIconPath(weatherWord, false, isSystemInDarkTheme()),
                                animate = settings.enableAnimatedIcons && !isBatterySaverActive,
                                modifier = Modifier.size(48.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}