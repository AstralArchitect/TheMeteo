/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.forecastMainActivity

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import fr.matthstudio.themeteo.utilClasses.roundToInt
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Umbrella
import fr.matthstudio.themeteo.data.TemperatureUnit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import fr.matthstudio.themeteo.LocationIdentifier
import fr.matthstudio.themeteo.R
import fr.matthstudio.themeteo.TheMeteo
import fr.matthstudio.themeteo.WeatherDataState
import fr.matthstudio.themeteo.rainMapActivity.RadarPreviewData
import fr.matthstudio.themeteo.rainMapActivity.RainMapActivity
import fr.matthstudio.themeteo.data.BentoCardType
import fr.matthstudio.themeteo.ui.theme.TheMeteoTheme
import fr.matthstudio.themeteo.utilClasses.MapUtils
import fr.matthstudio.themeteo.utilClasses.UnitConverter
import fr.matthstudio.themeteo.utilsActivities.SettingsActivity
import kotlinx.coroutines.launch
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import fr.matthstudio.themeteo.AppStateManager
import fr.matthstudio.themeteo.utilClasses.AppUpdateHelper
import fr.matthstudio.themeteo.widget.WidgetUtils
import java.time.LocalDateTime
import kotlin.math.floor
import kotlin.math.pow
import java.time.Duration
import kotlin.math.abs

data class NextSunEvent(
    val type: String,
    val dateTime: LocalDateTime,
    val dayLabel: String
)


class ForecastMainActivity : ComponentActivity() {
    private val weatherViewModel: WeatherViewModel by viewModels {
        val app = application as TheMeteo
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return WeatherViewModel(
                    weatherParser = app.container.weatherParser,
                    userLocationsRepository = app.container.userLocationsRepository,
                    userSettingsRepository = app.container.userSettingsRepository,
                    appContext = app,
                    telemetryManager = app.container.telemetryManager
                ) as T
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val isLauncherActivity = intent.getBooleanExtra("LAUNCHER", false)

        if (savedInstanceState == null) {
            intent.getStringExtra("LOCATION")?.let { locationExtra ->
                WidgetUtils.deserializeLocation(locationExtra)?.let { location ->
                    AppStateManager.markExplicitLaunchLocation(location)
                    weatherViewModel.selectLocation(location)
                }
            }
        }

        enableEdgeToEdge()
        setContent {
            val userSettings by weatherViewModel.userSettings.collectAsState()
            val isNight by weatherViewModel.isNight.collectAsState()

            val currentWmo = AppStateManager.currentWmoCode.collectAsState().value

            TheMeteoTheme(
                themeMode = userSettings.themeMode,
                currentWmoCode = currentWmo,
                isNight = isNight
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    ForecastMainActivityScreen(weatherViewModel, isLauncherActivity)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra("LOCATION")?.let { locationExtra ->
            WidgetUtils.deserializeLocation(locationExtra)?.let { location ->
                AppStateManager.markExplicitLaunchLocation(location)
                weatherViewModel.selectLocation(location)
            }
        }
    }
}

@Composable
fun BentoCardContent(
    cardType: BentoCardType,
    viewModel: WeatherViewModel,
    hourlyForecast: WeatherDataState,
    dailyForecast: WeatherDataState,
    radarPreview: RadarPreviewData?,
    context: android.content.Context,
    isLauncherActivity: Boolean,
    onShowSunMoonDetails: () -> Unit,
    onShowAirQuality: () -> Unit,
    onShowVigilance: () -> Unit
) {
    when (cardType) {
        BentoCardType.VIGILANCE -> VigilanceCard(viewModel, onCardClick = onShowVigilance)
        BentoCardType.HOURLY_FORECAST -> HourlyForecastCard(hourlyForecast, context = context, viewModel = viewModel)
        BentoCardType.SUN_DETAILS -> Sun(viewModel, onShowSunMoonDetails = onShowSunMoonDetails)
        BentoCardType.DAILY_FORECAST -> if (isLauncherActivity) DailyForecastCard(dailyForecast, viewModel, context)
        BentoCardType.AIR_QUALITY -> {
            val environmentalData by viewModel.environmentalData.collectAsState()
            environmentalData?.let { env ->
                val firstDay = env.days.firstOrNull()?.airQuality
                if (firstDay != null) {
                    AirQualityCard(data = firstDay, onClick = onShowAirQuality)
                }
            }
        }
        BentoCardType.POLLEN -> {
            val environmentalData by viewModel.environmentalData.collectAsState()
            environmentalData?.days?.firstOrNull()?.pollen?.let { data ->
                PollenCard(data = data, onClick = onShowAirQuality)
            }
        }
        BentoCardType.RAIN_RADAR -> {
            val isRadarAvailable by viewModel.isRainRadarAvailable.collectAsState()
            if (isRadarAvailable) {
                val location by viewModel.selectedLocation.collectAsState()
                val userLocation by viewModel.userLocation.collectAsState()
                val coords = when (val loc = location) {
                    is LocationIdentifier.CurrentUserLocation -> userLocation
                    is LocationIdentifier.Saved -> fr.matthstudio.themeteo.data.GpsCoordinates(loc.location.latitude, loc.location.longitude)
                }
                if (coords != null) {
                    RainMapPreviewCard(
                        lat = coords.latitude,
                        lon = coords.longitude,
                        radarPreview = radarPreview,
                        onClick = {
                            val intent = Intent(context, RainMapActivity::class.java).apply {
                                putExtra("LAT", coords.latitude)
                                putExtra("LON", coords.longitude)
                            }
                            context.startActivity(intent)
                        }
                    )
                }
            }
        }
        BentoCardType.RAIN_WITHIN_HOUR -> RainWithinHourCard(viewModel)
        BentoCardType.ADDITIONAL_INFOS -> AdditionalInfos(viewModel, context)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForecastMainActivityScreen(viewModel: WeatherViewModel, isLauncherActivity: Boolean) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val hourlyForecast by viewModel.next24hForecast.collectAsState()
    val dailyForecast by viewModel.dailyForecast.collectAsState()
    val isNight by viewModel.isNight.collectAsState()
    val isBatterySaverActive by AppStateManager.isBatterySaverActive.collectAsState()
    val isRadarAvailable by viewModel.isRainRadarAvailable.collectAsState()
    val latestRadarPreview by viewModel.latestRadarPreview.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val userSettings by viewModel.userSettings.collectAsState()

    LaunchedEffect(Unit) {
        AppStateManager.inAppUpdateEvent.collect {
            AppUpdateHelper.promptUpdateIfAvailable(context)
        }
    }

    // --- LOGIQUE DE RÉSOLUTION DU GPS ---
    val locationSettingsException by viewModel.locationSettingsException.collectAsState()
    val settingLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.refreshLocation()
        }
        viewModel.consumeLocationSettingsException()
    }

    LaunchedEffect(locationSettingsException) {
        val exception = locationSettingsException
        if (exception is com.google.android.gms.common.api.ResolvableApiException) {
            try {
                val intentSenderRequest = IntentSenderRequest.Builder(exception.resolution.intentSender).build()
                settingLauncher.launch(intentSenderRequest)
            } catch (e: Exception) {
                // Ignore failure
            }
        }
    }

    // Demander les permissions
    LocationPermissionHandler(viewModel)

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onResume()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val currentHourlyStep = when (val state = hourlyForecast) {
        is WeatherDataState.SuccessShortTermHourly -> {
            val now = LocalDateTime.now().withMinute(0).withSecond(0).withNano(0)
            state.data.find { it.time.withMinute(0).withSecond(0).withNano(0) == now }
                ?: state.data.minByOrNull { abs(Duration.between(it.time, now).toMinutes()) }
                ?: state.data.firstOrNull()
        }
        else -> null
    }

    val weatherState = when (hourlyForecast) {
        is WeatherDataState.SuccessShortTermHourly -> {
            currentHourlyStep?.let { getSimpleWeather(it) } ?: SimpleWeather("Error", SimpleWeatherWord.SUNNY)
        }
        WeatherDataState.Loading -> SimpleWeather("Loading", SimpleWeatherWord.SUNNY)
        else -> SimpleWeather("Error", SimpleWeatherWord.SUNNY)
    }

    val rainWithinHour by viewModel.rainWithinHour.collectAsState()

    val finalWeatherState = remember(weatherState, rainWithinHour, currentHourlyStep) {
        if (rainWithinHour is WeatherDataState.SuccessRainWithinHour) {
            val forecast = (rainWithinHour as WeatherDataState.SuccessRainWithinHour).data.properties.forecast
            if (forecast.isNotEmpty()) {
                val maxIntensity = forecast.maxOfOrNull { it.rainIntensity } ?: 1
                val currentWord = weatherState.word
                if (maxIntensity <= 1) {
                    return@remember if (currentWord?.isPrecipitation() == true && !currentWord.isStorm()) {
                        weatherState.copy(word = SimpleWeatherWord.CLOUDY)
                    } else {
                        weatherState
                    }
                }

                val nowInstant = Instant.now()
                val slotInstants = forecast.map { slot ->
                    runCatching { Instant.parse(slot.time) }.getOrNull()
                        ?: runCatching { java.time.OffsetDateTime.parse(slot.time).toInstant() }.getOrNull()
                }
                val activeSlotIndex = slotInstants.indices.lastOrNull { idx ->
                    val ts = slotInstants[idx]
                    ts != null && !ts.isAfter(nowInstant)
                } ?: 0
                val currentIntensity = forecast[activeSlotIndex].rainIntensity
                when {
                    currentWord?.isStorm() == true -> weatherState
                    currentIntensity == 1 -> {
                        if (currentWord?.isPrecipitation() == true) {
                            weatherState.copy(word = SimpleWeatherWord.CLOUDY)
                        } else {
                            weatherState
                        }
                    }
                    currentIntensity in 2..4 -> {
                        when (currentWord) {
                            SimpleWeatherWord.SNOWY1, SimpleWeatherWord.SNOWY2 -> {
                                if (currentIntensity == 4) weatherState.copy(word = SimpleWeatherWord.SNOWY3) else weatherState
                            }
                            SimpleWeatherWord.SNOWY3, SimpleWeatherWord.SNOWY_MIX, SimpleWeatherWord.HAIL -> weatherState
                            else -> {
                                val resolvedWord = when (resolvePrecipitationAlertPhase(currentHourlyStep)) {
                                    PrecipitationAlertPhase.SNOW -> {
                                        if (currentIntensity == 4) SimpleWeatherWord.SNOWY3 else SimpleWeatherWord.SNOWY2
                                    }
                                    PrecipitationAlertPhase.MIXED -> SimpleWeatherWord.SNOWY_MIX
                                    PrecipitationAlertPhase.FREEZING_RAIN -> SimpleWeatherWord.RAINY2
                                    PrecipitationAlertPhase.RAIN -> {
                                        if (currentIntensity == 4) SimpleWeatherWord.RAINY2 else SimpleWeatherWord.RAINY1
                                    }
                                }
                                weatherState.copy(word = resolvedWord)
                            }
                        }
                    }
                    else -> weatherState
                }
            } else weatherState
        } else weatherState
    }

    val description = when(finalWeatherState.word) {
        SimpleWeatherWord.STORMY -> stringResource(R.string.stormy)
        SimpleWeatherWord.STORMY_HAIL -> stringResource(R.string.thunder_with_hail)
        SimpleWeatherWord.EXTREME_STORMY -> stringResource(R.string.heavy_thunder)
        SimpleWeatherWord.EXTREME_STORMY_HAIL -> stringResource(R.string.heavy_thunder_with_hail)
        SimpleWeatherWord.HAIL -> stringResource(R.string.hail)
        SimpleWeatherWord.SNOWY1, SimpleWeatherWord.SNOWY2 -> stringResource(R.string.light_snow)
        SimpleWeatherWord.SNOWY3 -> stringResource(R.string.heavy_snow)
        SimpleWeatherWord.SNOWY_MIX -> stringResource(R.string.mixed_rain_snow)
        SimpleWeatherWord.RAINY1, SimpleWeatherWord.RAINY2, SimpleWeatherWord.RAIN_SHOWER, SimpleWeatherWord.RAIN_SHOWER1, SimpleWeatherWord.RAIN_SHOWER2 -> stringResource(R.string.rainy)
        SimpleWeatherWord.DRIZZLY -> stringResource(R.string.drizzle)
        SimpleWeatherWord.MIST -> stringResource(R.string.haze)
        SimpleWeatherWord.FREEZING_FOG -> stringResource(R.string.freezing_fog)
        SimpleWeatherWord.FOGGY -> stringResource(R.string.foggy)
        SimpleWeatherWord.CLOUDY -> stringResource(R.string.cloudy)
        SimpleWeatherWord.VEILED -> stringResource(R.string.sky_veiled)
        SimpleWeatherWord.PARTLY_CLOUDY -> stringResource(R.string.sunny_cloudy)
        SimpleWeatherWord.MOSTLY_CLEAR -> stringResource(R.string.mostly_cloudy)
        SimpleWeatherWord.SUNNY -> stringResource(R.string.clear)
        null -> ""
    }

    // --- GESTION DE L'ÉTAT DE L'UI ---
    val selectedLocation by viewModel.selectedLocation.collectAsState()
    val currentCityName by viewModel.currentCityName.collectAsState()
    val bentoCardsOrder by viewModel.bentoCardsOrder.collectAsState()
    var showLocationSheet by remember { mutableStateOf(false) }
    var showMapPicker by remember { mutableStateOf(false) }
    var showAirQualityDialog by remember { mutableStateOf(false) }
    var showVigilanceDialog by remember { mutableStateOf(false) }
    var showSunMoonDialog by remember { mutableStateOf(false) }

    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true
    )


    // --- AFFICHAGE CONDITIONNEL DES PANNEAUX ---
    if (showLocationSheet) {
        val savedLocations by viewModel.savedLocations.collectAsState()
        val selectedLocation by viewModel.selectedLocation.collectAsState()
        val userSettings by viewModel.userSettings.collectAsState()
        val isPermissionGranted by viewModel.isLocationPermissionGranted.collectAsState()
        val currentCityName by viewModel.currentCityName.collectAsState()
        val searchState by viewModel.searchState.collectAsState()

        val settings = userSettings ?: return
        LocationManagementSheet(
            savedLocations = savedLocations,
            selectedLocation = selectedLocation,
            userSettings = settings,
            isPermissionGranted = isPermissionGranted,
            searchState = searchState,
            currentCityName = currentCityName,
            onSearch = { viewModel.searchCity(it) },
            onSelectLocation = { viewModel.selectLocation(it) },
            onRemoveLocation = { viewModel.removeLocation(it) },
            onRenameLocation = { location, newName -> viewModel.renameLocation(location, newName) },
            onReorderLocations = { viewModel.reorderLocations(it) },
            onSetDefaultLocation = { viewModel.setDefaultLocation(it) },
            onAddLocation = { viewModel.addLocation(it) },
            onMapClick = {
                showLocationSheet = false
                showMapPicker = true
            },
            onDismiss = { showLocationSheet = false },
            sheetState = sheetState
        )
    }

    if (showMapPicker) {
        val userLocation by viewModel.userLocation.collectAsState()
        androidx.compose.ui.window.Dialog(onDismissRequest = { showMapPicker = false }) {
            MapPickerScreen(
                initialLocation = userLocation,
                weatherService = viewModel.weatherService,
                onLocationSelected = { coords, name ->
                    viewModel.addLocationFromMap(coords, name)
                    showMapPicker = false
                },
                onDismiss = { showMapPicker = false }
            )
        }
    }


    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val screenHeightPx = constraints.maxHeight.toFloat()
        // Calculer le flou dynamiquement en fonction de l'offset de la sheet
        val dynamicBlur by remember {
            derivedStateOf {
                if (isBatterySaverActive) 0.dp
                else if (!showLocationSheet) {
                    if (showAirQualityDialog || showVigilanceDialog || showSunMoonDialog)
                        10.dp
                    else 0.dp
                } else {
                    // requireOffset() renvoie la position Y du haut de la sheet
                    // Si caché = screenHeightPx, Si ouvert = 0 (ou proche de 0)
                    val offset = try {
                        sheetState.requireOffset()
                    } catch (e: Exception) {
                        screenHeightPx
                    }

                    // On calcule la progression (0.0 = fermé, 1.0 = totalement ouvert)
                    val progress = ((screenHeightPx - offset) / screenHeightPx).coerceIn(0f, 1f)

                    // On multiplie par le rayon de flou max souhaité (ex: 16.dp)
                    (progress * 16).dp
                }
            }
        }

        BlurredBackground(finalWeatherState.word, isNight)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.05f))
        )

        PullToRefreshBox(
            modifier = Modifier.fillMaxSize(),
            onRefresh = { viewModel.refresh(force = true) },
            isRefreshing = isRefreshing
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                val lazyListState = androidx.compose.foundation.lazy.rememberLazyListState()
                var draggedItemKey by remember { mutableStateOf<String?>(null) }
                var isActivelyDragging by remember { mutableStateOf(false) }
                var draggingOffset by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
                val coroutineScope = rememberCoroutineScope()
                val density = androidx.compose.ui.platform.LocalDensity.current.density
                var tempOrder by remember { mutableStateOf(bentoCardsOrder) }
                val currentOrder by androidx.compose.runtime.rememberUpdatedState(tempOrder)

                LaunchedEffect(bentoCardsOrder, isActivelyDragging) {
                    if (!isActivelyDragging) {
                        tempOrder = bentoCardsOrder
                    }
                }

                // Shared swap logic to be called on drag and auto-scroll
                val checkAndSwap: () -> Unit = {
                    val key = draggedItemKey
                    if (key != null) {
                        val layoutInfo = lazyListState.layoutInfo
                        val visibleItems = layoutInfo.visibleItemsInfo
                        val draggedItemInfo = visibleItems.find { it.key == key }
                        
                        if (draggedItemInfo != null) {
                            val currentIndex = currentOrder.indexOfFirst { it.name == key }
                            
                            // Prevent double swaps and layout state de-syncs by verifying 
                            // the visible layout order of draggable items matches our state.
                            val visibleDraggableItems = visibleItems.filter { item -> currentOrder.any { it.name == item.key } }
                            val visibleDraggableKeys = visibleDraggableItems.map { it.key }
                            val currentOrderVisibleKeys = currentOrder.map { it.name }.filter { it in visibleDraggableKeys }
                            
                            if (visibleDraggableKeys == currentOrderVisibleKeys && currentIndex != -1) {

                                val draggedItemCenter = draggedItemInfo.offset + draggedItemInfo.size / 2 + draggingOffset

                                val targetItem = visibleItems.find { item ->
                                    val targetIndex = currentOrder.indexOfFirst { it.name == item.key }
                                    val isTargetDraggable = item.size > 0 &&
                                            item.key != BentoCardType.VIGILANCE.name &&
                                            item.key != BentoCardType.RAIN_WITHIN_HOUR.name &&
                                            item.key != BentoCardType.ADDITIONAL_INFOS.name
                                    item.key != key && targetIndex != -1 && isTargetDraggable &&
                                            if (targetIndex > currentIndex) draggedItemCenter > item.offset + item.size / 2
                                            else draggedItemCenter < item.offset + item.size / 2
                                }

                                if (targetItem != null) {
                                    val targetIndex = currentOrder.indexOfFirst { it.name == targetItem.key }
                                    if (targetIndex != -1) {
                                        // Compensate for layout shift immediately, synchronously
                                        draggingOffset += (draggedItemInfo.offset - targetItem.offset)
                                        
                                        tempOrder = currentOrder.toMutableList().apply {
                                            add(targetIndex, removeAt(currentIndex))
                                        }
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                            }
                        }
                    }
                }

                // Auto-scroll logic when dragging near edges
                LaunchedEffect(draggedItemKey, isActivelyDragging) {
                    while (draggedItemKey != null && isActivelyDragging) {
                        val layoutInfo = lazyListState.layoutInfo
                        val draggedItemInfo = layoutInfo.visibleItemsInfo.find { it.key == draggedItemKey }

                        if (draggedItemInfo != null) {
                            val viewPortTop = layoutInfo.viewportStartOffset
                            val viewPortBottom = layoutInfo.viewportEndOffset
                            val draggedItemTop = draggedItemInfo.offset + draggingOffset
                            val draggedItemBottom = draggedItemTop + draggedItemInfo.size

                            val scrollThreshold = 60f * density
                            var scrollAmount = 0f

                            if (draggedItemTop < viewPortTop + scrollThreshold) {
                                val diff = viewPortTop + scrollThreshold - draggedItemTop
                                scrollAmount = -(diff / 8f).coerceIn(1f * density, 10f * density)
                            } else if (draggedItemBottom > viewPortBottom - scrollThreshold) {
                                val diff = draggedItemBottom - (viewPortBottom - scrollThreshold)
                                scrollAmount = (diff / 8f).coerceIn(1f * density, 10f * density)
                            }

                            if (scrollAmount != 0f) {
                                val consumed = lazyListState.scrollBy(scrollAmount)
                                // CRITICAL: Keep item perfectly under finger during auto-scroll
                                draggingOffset += consumed
                                // Only update layout offsets, do NOT call checkAndSwap directly here.
                                // We wait for the next frame's layout pass to avoid state de-syncs.
                            }
                        }
                        androidx.compose.runtime.withFrameNanos { } // Loop perfectly synced with display refresh rate
                    }
                }

                LazyColumn(
                    state = lazyListState,
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(dynamicBlur),
                    contentPadding = PaddingValues(
                        top = 40.dp,
                        start = 16.dp,
                        end = 16.dp,
                        bottom = 16.dp
                    ),
                    verticalArrangement = Arrangement.Top // Replaced Arrangement.spacedBy(16.dp)
                ) {
                    if (isLauncherActivity) {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                                contentAlignment = Alignment.TopEnd
                            ) {
                                FilledIconButton(
                                    onClick = {
                                        val intent = Intent(context, SettingsActivity::class.java)
                                        context.startActivity(intent)
                                    },
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(
                                            alpha = 0.6f
                                        ),
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                ) {
                                    Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                                }
                            }
                        }
                    }

                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (isLauncherActivity) {
                                Row(
                                    modifier = Modifier
                                        .clickable { showLocationSheet = true },
                                ) {
                                    Icon(
                                        Icons.Default.LocationOn,
                                        contentDescription = null,
                                        tint = Color.White
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = when (val loc = selectedLocation) {
                                            is LocationIdentifier.CurrentUserLocation -> currentCityName ?: stringResource(
                                                R.string.current_location
                                            )

                                            is LocationIdentifier.Saved -> loc.location.name
                                        },
                                        style = MaterialTheme.typography.titleLarge.copy(color = Color.White),
                                    )
                                    if (selectedLocation is LocationIdentifier.CurrentUserLocation) {
                                        Spacer(Modifier.width(8.dp))
                                        Surface(
                                            modifier = Modifier.align(Alignment.CenterVertically),
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f),
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(
                                                text = "GPS",
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                    Icon(
                                        Icons.Default.ArrowDropDown,
                                        contentDescription = null,
                                        tint = Color.White
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                if (hourlyForecast !is WeatherDataState.SuccessShortTermHourly)
                                    return@Row

                                val isBatterySaverActive by AppStateManager.isBatterySaverActive.collectAsState()

                                LottieWeatherIcon(
                                    iconPath = getLottieIconPath(
                                        finalWeatherState.word ?: SimpleWeatherWord.SUNNY, isNight
                                    ),
                                    animate = (userSettings?.enableAnimatedIcons == true) && !isBatterySaverActive,
                                    modifier = Modifier.size(120.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                val steps = (hourlyForecast as WeatherDataState.SuccessShortTermHourly).data
                                val locZone = viewModel.sunData.collectAsState().value?.zoneId ?: ZoneId.systemDefault()
                                val now = LocalDateTime.now(locZone).withMinute(0).withSecond(0).withNano(0)
                                val currentStep = steps.find { it.time.withMinute(0).withSecond(0).withNano(0) == now }
                                    ?: steps.minByOrNull {
                                        abs(
                                            Duration.between(it.time, now).toMinutes()
                                        )
                                    }
                                    ?: steps.firstOrNull() ?: return@Row

                                val isCurrentMissing = currentStep.isMissingData
                                val temperature = currentStep.temperature
                                val tempUnit = userSettings?.temperatureUnit ?: TemperatureUnit.CELSIUS
                                val roundToInt = userSettings?.roundToInt ?: true
                                val tempConverted = UnitConverter.convertTemperature(temperature, tempUnit)
                                val (intPart, decPart) = if (isCurrentMissing) {
                                    "--" to ""
                                } else if (roundToInt) {
                                    val iv = tempConverted.roundToInt().let { if (it == 0) 0 else it }
                                    iv.toString() to ""
                                } else {
                                    val snapped = UnitConverter.snapToHalf(tempConverted)
                                    val isNeg = snapped < 0f
                                    val absVal = abs(snapped)
                                    val whole = floor(absVal + 1e-4f).toInt()
                                    val hasHalf = abs(absVal - whole - 0.5f) < 0.25f
                                    val sep = DecimalFormatSymbols.getInstance(Locale.getDefault()).decimalSeparator
                                    val iPart = (if (isNeg) "-" else "") + whole.toString()
                                    val dPart = if (hasHalf) "${sep}5" else ""
                                    iPart to dPart
                                }
                                val unitSlotText = if (tempUnit == TemperatureUnit.KELVIN) {
                                    if (decPart.isNotEmpty()) "$decPart K" else "K"
                                } else {
                                    if (decPart.isNotEmpty()) "$decPart°" else "°"
                                }

                                Row(
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(
                                        text = intPart,
                                        style = MaterialTheme.typography.displayLarge.copy(
                                            fontSize = 104.sp,
                                            fontWeight = FontWeight.Medium
                                        ),
                                        color = Color.White
                                    )
                                    if (!isCurrentMissing) {
                                        Text(
                                            text = unitSlotText,
                                            style = MaterialTheme.typography.displayLarge.copy(
                                                fontSize = if (decPart.isNotEmpty()) 48.sp else if (tempUnit == TemperatureUnit.KELVIN) 52.sp else 64.sp,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            color = Color.White,
                                            modifier = Modifier.padding(top = 12.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = description,
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White.copy(alpha = 0.9f)
                            )
                            val validShortSteps = (hourlyForecast as? WeatherDataState.SuccessShortTermHourly)?.data?.filterNot { it.isMissingData }
                            val max = validShortSteps?.maxOfOrNull { it.temperature }
                            val min = validShortSteps?.minOfOrNull { it.temperature }
                            max?.let { maxVal ->
                                val tempUnit = userSettings?.temperatureUnit ?: TemperatureUnit.CELSIUS
                                val roundToInt = userSettings?.roundToInt ?: true
                                Text(
                                    text = stringResource(
                                        R.string.max_min_24h,
                                        UnitConverter.formatTemperature(maxVal, tempUnit, roundToInt),
                                        UnitConverter.formatTemperature(min, tempUnit, roundToInt)
                                    ),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White.copy(alpha = 0.9f)
                                )
                            }
                        }
                    }

                    item {
                        RainAlertCard(hourlyForecast, rainWithinHour)
                    }

                    items(tempOrder, key = { it.name }) { cardType ->
                        val isDragged = draggedItemKey == cardType.name
                        val scale by animateFloatAsState(if (isDragged) 1.03f else 1f, label = "scale")
                        val elevation by animateDpAsState(if (isDragged) 12.dp else 0.dp, label = "elevation")

                        val isDraggable = cardType != BentoCardType.VIGILANCE &&
                                cardType != BentoCardType.RAIN_WITHIN_HOUR &&
                                cardType != BentoCardType.ADDITIONAL_INFOS &&
                                (cardType != BentoCardType.RAIN_RADAR || isRadarAvailable)

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (isDragged) Modifier else Modifier.animateItem())
                                .zIndex(if (isDragged) 1f else 0f)
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                    shadowElevation = elevation.toPx()
                                    if (isDragged) {
                                        translationY = draggingOffset
                                    }
                                }
                                .then(
                                    if (isDraggable) {
                                        Modifier.pointerInput(Unit) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    draggingOffset = 0f
                                                    draggedItemKey = cardType.name
                                                    isActivelyDragging = true
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    draggingOffset += dragAmount.y
                                                    checkAndSwap()
                                                },
                                                onDragEnd = {
                                                    viewModel.updateBentoCardsOrder(tempOrder)
                                                    isActivelyDragging = false
                                                    val capturedKey = draggedItemKey
                                                    coroutineScope.launch {
                                                        androidx.compose.animation.core.animate(
                                                            initialValue = draggingOffset,
                                                            targetValue = 0f
                                                        ) { value, _ ->
                                                            if (draggedItemKey == capturedKey) {
                                                                draggingOffset = value
                                                            }
                                                        }
                                                        if (draggedItemKey == capturedKey) {
                                                            draggedItemKey = null
                                                        }
                                                    }
                                                },
                                                onDragCancel = {
                                                    tempOrder = bentoCardsOrder // Revert
                                                    isActivelyDragging = false
                                                    val capturedKey = draggedItemKey
                                                    coroutineScope.launch {
                                                        androidx.compose.animation.core.animate(
                                                            initialValue = draggingOffset,
                                                            targetValue = 0f
                                                        ) { value, _ ->
                                                            if (draggedItemKey == capturedKey) {
                                                                draggingOffset = value
                                                            }
                                                        }
                                                        if (draggedItemKey == capturedKey) {
                                                            draggedItemKey = null
                                                        }
                                                    }
                                                }
                                            )
                                        }
                                    } else Modifier
                                )
                        ) {
                            BentoCardContent(
                                cardType,
                                viewModel,
                                hourlyForecast,
                                dailyForecast,
                                latestRadarPreview,
                                context,
                                isLauncherActivity,
                                { showSunMoonDialog = true },
                                { showAirQualityDialog = true },
                                { showVigilanceDialog = true }
                            )
                        }
                    }
                }

                if (showAirQualityDialog) {
                    AirQualityDetailsDialog(viewModel, onDismiss = { showAirQualityDialog = false })
                }

                if (showVigilanceDialog) {
                    val vigilanceState by viewModel.weatherVigilanceInfo.collectAsState()
                    if (vigilanceState is WeatherDataState.SuccessVigilance) {
                        VigilanceDetailsDialog(
                            vigilanceData = (vigilanceState as WeatherDataState.SuccessVigilance).data,
                            onDismiss = { showVigilanceDialog = false }
                        )
                    }
                }

                if (showSunMoonDialog) {
                    SunMoonDetailsDialog(viewModel, onDismiss = { showSunMoonDialog = false })
                }

                val shouldShowPolicyUpdateDialog by viewModel.shouldShowPolicyUpdateDialog.collectAsState()
                if (shouldShowPolicyUpdateDialog) {
                    PolicyUpdateDialog(
                        onAccept = { viewModel.acceptPolicyUpdates() }
                    )
                }

                val isForcedUpdateRequired by AppStateManager.isForcedUpdateRequired.collectAsState()
                if (isForcedUpdateRequired) {
                    val context = LocalContext.current
                    val scope = rememberCoroutineScope()
                    ForcedUpdateDialog(
                        onUpdateClick = {
                            scope.launch {
                                AppUpdateHelper.promptUpdateIfAvailable(context)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun RainMapPreviewCard(
    lat: Double,
    lon: Double,
    radarPreview: RadarPreviewData? = null,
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
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
        ) {
            val zoom = 7
            val isDark = isSystemInDarkTheme()
            val boxWidthPx = constraints.maxWidth.toFloat()
            val boxHeightPx = constraints.maxHeight.toFloat()

            if (boxWidthPx > 0f && boxHeightPx > 0f) {
                val tileSizePx = maxOf(boxWidthPx, boxHeightPx) / 2f

                val n = 2.0.pow(zoom.toDouble())
                val maxTileIndex = n.toInt() - 1
                val centerTileX = MapUtils.lonToNormalizedX(lon) * n
                val centerTileY = MapUtils.latToNormalizedY(lat) * n

                val halfTilesX = (boxWidthPx / 2f) / tileSizePx
                val halfTilesY = (boxHeightPx / 2f) / tileSizePx

                val minTx = floor(centerTileX - halfTilesX).toInt()
                val maxTx = floor(centerTileX + halfTilesX).toInt()
                val minTy = floor(centerTileY - halfTilesY).toInt().coerceIn(0, maxTileIndex)
                val maxTy = floor(centerTileY + halfTilesY).toInt().coerceIn(0, maxTileIndex)

                // Background tiles centered on user's location
                val tileColorFilter = remember(isDark) {
                    if (isDark) {
                        val scale = 1.45f
                        val offset = 28f
                        ColorFilter.colorMatrix(
                            ColorMatrix(
                                floatArrayOf(
                                    scale, 0f, 0f, 0f, offset,
                                    0f, scale, 0f, 0f, offset,
                                    0f, 0f, scale, 0f, offset,
                                    0f, 0f, 0f, 1f, 0f
                                )
                            )
                        )
                    } else {
                        null
                    }
                }
                for (ty in minTy..maxTy) {
                    for (tx in minTx..maxTx) {
                        val wrappedTx = ((tx % n.toInt()) + n.toInt()) % n.toInt()
                        val tileUrl = remember(wrappedTx, ty, zoom, isDark) {
                            MapUtils.getCartoTileUrl(wrappedTx, ty, zoom, isDark)
                        }
                        val left = (boxWidthPx / 2f + (tx - centerTileX) * tileSizePx).roundToInt()
                        val right = (boxWidthPx / 2f + (tx + 1 - centerTileX) * tileSizePx).roundToInt()
                        val top = (boxHeightPx / 2f + (ty - centerTileY) * tileSizePx).roundToInt()
                        val bottom = (boxHeightPx / 2f + (ty + 1 - centerTileY) * tileSizePx).roundToInt()
                        val tileW = (right - left).coerceAtLeast(1)
                        val tileH = (bottom - top).coerceAtLeast(1)

                        key(tileUrl) {
                            AsyncImage(
                                model = tileUrl,
                                contentDescription = null,
                                contentScale = ContentScale.FillBounds,
                                colorFilter = tileColorFilter,
                                modifier = Modifier.layout { measurable, _ ->
                                    val placeable = measurable.measure(Constraints.fixed(tileW, tileH))
                                    layout(0, 0) {
                                        placeable.place(left, top)
                                    }
                                }
                            )
                        }
                    }
                }

                // Latest precipitation radar image overlaid on top of the centered map once downloaded
                val radarImageBitmap = remember(radarPreview) {
                    radarPreview?.bitmap?.asImageBitmap()
                }
                val radarAlpha by animateFloatAsState(
                    targetValue = if (radarImageBitmap != null) 0.62f else 0f,
                    animationSpec = tween(durationMillis = 300),
                    label = "radarOverlayAlpha"
                )

                if (radarImageBitmap != null && radarPreview != null) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .clipToBounds()
                    ) {
                        val bounds = radarPreview.bounds
                        val radarLeftTile = MapUtils.lonToNormalizedX(bounds.west) * n
                        val radarRightTile = MapUtils.lonToNormalizedX(bounds.east) * n
                        val radarTopTile = MapUtils.latToNormalizedY(bounds.north) * n
                        val radarBottomTile = MapUtils.latToNormalizedY(bounds.south) * n

                        val dstLeft = (size.width / 2f + (radarLeftTile - centerTileX) * tileSizePx).roundToInt()
                        val dstTop = (size.height / 2f + (radarTopTile - centerTileY) * tileSizePx).roundToInt()
                        val dstRight = (size.width / 2f + (radarRightTile - centerTileX) * tileSizePx).roundToInt()
                        val dstBottom = (size.height / 2f + (radarBottomTile - centerTileY) * tileSizePx).roundToInt()

                        val dstWidth = dstRight - dstLeft
                        val dstHeight = dstBottom - dstTop

                        if (dstWidth > 0 && dstHeight > 0) {
                            drawImage(
                                image = radarImageBitmap,
                                dstOffset = IntOffset(dstLeft, dstTop),
                                dstSize = IntSize(dstWidth, dstHeight),
                                alpha = radarAlpha,
                                filterQuality = FilterQuality.None
                            )
                        }
                    }
                }
            }

            // Semi-transparent overlay
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.4f))
            )

            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Rounded.Umbrella,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                ResponsiveText(
                    text = stringResource(R.string.rain_radar),
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                ResponsiveText(
                    text = stringResource(R.string.click_to_view_full_screen),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.8f)
                )
            }
        }
    }
}