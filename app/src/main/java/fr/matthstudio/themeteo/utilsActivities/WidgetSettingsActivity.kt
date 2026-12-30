/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.utilsActivities

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import fr.matthstudio.themeteo.AppStateManager
import fr.matthstudio.themeteo.LocationIdentifier
import fr.matthstudio.themeteo.R
import fr.matthstudio.themeteo.TheMeteo
import fr.matthstudio.themeteo.data.TemperatureUnit
import fr.matthstudio.themeteo.data.ThemeMode
import fr.matthstudio.themeteo.data.WindUnit
import fr.matthstudio.themeteo.forecastMainActivity.LottieWeatherIcon
import fr.matthstudio.themeteo.forecastMainActivity.SimpleWeatherWord
import fr.matthstudio.themeteo.forecastMainActivity.getLottieIconPath
import fr.matthstudio.themeteo.ui.TheMeteoBlurHost
import fr.matthstudio.themeteo.ui.theme.TheMeteoTheme
import fr.matthstudio.themeteo.utilClasses.UnitConverter
import fr.matthstudio.themeteo.utilClasses.toDailyPrecipString
import fr.matthstudio.themeteo.utilClasses.toPrecipString
import fr.matthstudio.themeteo.widget.DailyWeatherWidget
import fr.matthstudio.themeteo.widget.TodayTomorrowWeatherWidget
import fr.matthstudio.themeteo.widget.WeatherWidget
import fr.matthstudio.themeteo.widget.WidgetUtils
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.time.format.TextStyle as JavaTextStyle

class WidgetSettingsActivity : ComponentActivity() {
    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            setResult(RESULT_CANCELED)
        }

        enableEdgeToEdge()
        
        setContent {
            val userSettings by AppStateManager.userSettings.collectAsState()
            val currentWmo by AppStateManager.currentWmoCode.collectAsState()
            val isNight by AppStateManager.isNight.collectAsState()

            TheMeteoTheme(
                themeMode = userSettings?.themeMode ?: ThemeMode.FIXED,
                currentWmoCode = currentWmo,
                isNight = isNight
            ) {
                TheMeteoBlurHost {
                    WidgetSettingsScreen(
                        appWidgetId = appWidgetId,
                        onBack = {
                            if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                                val resultValue = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                                setResult(RESULT_OK, resultValue)
                            }
                            finish()
                        }
                    )
                }
            }
        }
    }
}

fun isBackgroundLocationGranted(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_BACKGROUND_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetSettingsScreen(
    appWidgetId: Int,
    onBack: () -> Unit
) {
    val settingsState by AppStateManager.userSettings.collectAsState()
    val settings = settingsState ?: return
    val context = LocalContext.current
    val appScope = (context.applicationContext as? TheMeteo)?.applicationScope ?: rememberCoroutineScope()

    var selectedTheme by remember { mutableStateOf(WidgetUtils.THEME_SYSTEM) }
    var transparency by remember { mutableIntStateOf(0) }
    var selectedLocation by remember { mutableStateOf<LocationIdentifier>(settings.defaultLocation) }
    var isSummaryWidget by remember { mutableStateOf(appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) }
    var isCurrentWidget by remember { mutableStateOf(appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) }
    var isDailyWidget by remember { mutableStateOf(appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) }
    var isBgLocationGranted by remember { mutableStateOf(isBackgroundLocationGranted(context)) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isBgLocationGranted = isBackgroundLocationGranted(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Load current settings if they exist
    LaunchedEffect(appWidgetId) {
        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            val manager = GlanceAppWidgetManager(context)
            val glanceId = manager.getGlanceIdBy(appWidgetId)
            isSummaryWidget = manager.getGlanceIds(TodayTomorrowWeatherWidget::class.java).contains(glanceId)
            isDailyWidget = manager.getGlanceIds(DailyWeatherWidget::class.java).contains(glanceId)
            isCurrentWidget = manager.getGlanceIds(WeatherWidget::class.java).contains(glanceId)
            if (!isSummaryWidget && !isDailyWidget && !isCurrentWidget) {
                isSummaryWidget = true
                isDailyWidget = true
                isCurrentWidget = true
            }
            val prefs = getAppWidgetState(
                context,
                PreferencesGlanceStateDefinition,
                glanceId
            )
            prefs[WidgetUtils.KEY_COLOR_THEME]?.let { selectedTheme = it }
            prefs[WidgetUtils.KEY_TRANSPARENCY]?.let { transparency = it }
            prefs[WidgetUtils.KEY_LOCATION]?.let { locJson ->
                WidgetUtils.deserializeLocation(locJson)?.let { selectedLocation = it }
            }
        }
    }

    fun triggerWidgetUpdate() {
        WidgetUtils.updateAllWidgets(context)
    }

    fun persistAllAndFinish() {
        val appContext = context.applicationContext
        val locToSave = selectedLocation
        val themeToSave = selectedTheme
        val transpToSave = transparency
        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            appScope.launch {
                val glanceId = GlanceAppWidgetManager(appContext).getGlanceIdBy(appWidgetId)
                updateAppWidgetState(appContext, glanceId) { prefs ->
                    prefs[WidgetUtils.KEY_LOCATION] = WidgetUtils.serializeLocation(locToSave)
                    prefs[WidgetUtils.KEY_COLOR_THEME] = themeToSave
                    prefs[WidgetUtils.KEY_TRANSPARENCY] = transpToSave
                }
                WidgetUtils.updateWidgetById(appContext, glanceId)
            }
        }
        onBack()
    }

    BackHandler {
        persistAllAndFinish()
    }

    fun saveLocationToWidget(location: LocationIdentifier) {
        selectedLocation = location
        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            val appContext = context.applicationContext
            appScope.launch {
                val glanceId = GlanceAppWidgetManager(appContext).getGlanceIdBy(appWidgetId)
                updateAppWidgetState(appContext, glanceId) { prefs ->
                    prefs[WidgetUtils.KEY_LOCATION] = WidgetUtils.serializeLocation(location)
                }
                WidgetUtils.updateWidgetById(appContext, glanceId)
            }
        }
    }

    fun saveThemeToWidget(theme: String) {
        selectedTheme = theme
        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            val appContext = context.applicationContext
            appScope.launch {
                val glanceId = GlanceAppWidgetManager(appContext).getGlanceIdBy(appWidgetId)
                updateAppWidgetState(appContext, glanceId) { prefs ->
                    prefs[WidgetUtils.KEY_COLOR_THEME] = theme
                }
                WidgetUtils.updateWidgetById(appContext, glanceId)
            }
        }
    }

    fun saveTransparencyToWidget(transp: Int) {
        transparency = transp
        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            val appContext = context.applicationContext
            appScope.launch {
                val glanceId = GlanceAppWidgetManager(appContext).getGlanceIdBy(appWidgetId)
                updateAppWidgetState(appContext, glanceId) { prefs ->
                    prefs[WidgetUtils.KEY_TRANSPARENCY] = transp
                }
                WidgetUtils.updateWidgetById(appContext, glanceId)
            }
        } else {
            triggerWidgetUpdate()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.widget_settings)) },
                navigationIcon = {
                    IconButton(onClick = { persistAllAndFinish() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                        IconButton(onClick = { persistAllAndFinish() }) {
                            Icon(Icons.Rounded.Check, contentDescription = "Done")
                        }
                    }
                }
            )
        },
        modifier = Modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // --- LOCATION SELECTION ---
            Text(
                text = "Emplacement du widget",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.align(Alignment.Start).padding(bottom = 8.dp)
            )

            var locationDropdownExpanded by remember { mutableStateOf(false) }
            val savedLocations by AppStateManager.savedLocations.collectAsState()

            val currentLocationLabel = stringResource(R.string.current_location)
            val selectedLocationLabel = when (val loc = selectedLocation) {
                is LocationIdentifier.CurrentUserLocation -> currentLocationLabel
                is LocationIdentifier.Saved -> loc.location.name
            }

            ExposedDropdownMenuBox(
                expanded = locationDropdownExpanded,
                onExpandedChange = { locationDropdownExpanded = !locationDropdownExpanded },
                modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)
            ) {
                OutlinedTextField(
                    value = selectedLocationLabel,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Localisation") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = locationDropdownExpanded) },
                    modifier = Modifier.menuAnchor().fillMaxWidth()
                )

                ExposedDropdownMenu(
                    expanded = locationDropdownExpanded,
                    onDismissRequest = { locationDropdownExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(
                                    text = currentLocationLabel,
                                    color = if (isBgLocationGranted) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                                )
                                if (!isBgLocationGranted) {
                                    Text(
                                        text = "Non disponible (Localisation en arrière-plan 'Toujours autoriser' requise)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
                                    )
                                }
                            }
                        },
                        enabled = isBgLocationGranted,
                        onClick = {
                            saveLocationToWidget(LocationIdentifier.CurrentUserLocation)
                            locationDropdownExpanded = false
                        }
                    )

                    savedLocations.forEach { savedLoc ->
                        DropdownMenuItem(
                            text = { Text(savedLoc.name) },
                            onClick = {
                                saveLocationToWidget(LocationIdentifier.Saved(savedLoc))
                                locationDropdownExpanded = false
                            }
                        )
                    }
                }
            }

            // --- THEME SELECTION ---
            Text(
                text = "Widget Theme",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.align(Alignment.Start).padding(bottom = 8.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                ThemeOption("System", Color.Gray, selectedTheme == WidgetUtils.THEME_SYSTEM) { saveThemeToWidget(WidgetUtils.THEME_SYSTEM) }
                ThemeOption("System Inv.", Color.LightGray, selectedTheme == WidgetUtils.THEME_SYSTEM_INVERTED) { saveThemeToWidget(
                    WidgetUtils.THEME_SYSTEM_INVERTED) }
                ThemeOption("Blue", Color(0xFF2196F3), selectedTheme == WidgetUtils.THEME_BLUE) { saveThemeToWidget(WidgetUtils.THEME_BLUE) }
                ThemeOption("Green", Color(0xFF4CAF50), selectedTheme == WidgetUtils.THEME_GREEN) { saveThemeToWidget(WidgetUtils.THEME_GREEN) }
                ThemeOption("Warm", Color(0xFFFF9800), selectedTheme == WidgetUtils.THEME_WARM) { saveThemeToWidget(WidgetUtils.THEME_WARM) }
                ThemeOption("Dark", Color(0xFF212121), selectedTheme == WidgetUtils.THEME_DARK) { saveThemeToWidget(WidgetUtils.THEME_DARK) }
                ThemeOption("Light", Color(0xFFF5F5F5), selectedTheme == WidgetUtils.THEME_LIGHT) { saveThemeToWidget(WidgetUtils.THEME_LIGHT) }
            }

            // --- PREVIEW SECTION ---
            Text(
                text = "Preview",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.align(Alignment.Start).padding(bottom = 16.dp)
            )
            
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        brush = Brush.linearGradient(
                            colors = listOf(Color(0xFF4B6CB7), Color(0xFF182848))
                        ),
                        shape = RoundedCornerShape(16.dp)
                    )
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                val currentCityName by AppStateManager.currentCityName.collectAsState()
                val previewLocationName = when (val loc = selectedLocation) {
                    is LocationIdentifier.CurrentUserLocation -> {
                        if (!currentCityName.isNullOrBlank()) "$currentCityName • GPS"
                        else "${stringResource(R.string.current_location)} • GPS"
                    }
                    is LocationIdentifier.Saved -> loc.location.name
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (isSummaryWidget) {
                        TodayTomorrowPreviewCard(
                            title = stringResource(R.string.today_tomorrow_widget_description),
                            locationName = previewLocationName,
                            transparency = transparency,
                            theme = selectedTheme,
                            tempUnit = settings.temperatureUnit,
                            windUnit = settings.windUnit,
                            roundToInt = settings.roundToInt
                        )
                    }
                    if (isCurrentWidget) {
                        WidgetPreviewCard(
                            title = "Current Weather (2x1)",
                            locationName = previewLocationName,
                            transparency = transparency,
                            isDaily = false,
                            theme = selectedTheme,
                            tempUnit = settings.temperatureUnit,
                            windUnit = settings.windUnit,
                            roundToInt = settings.roundToInt
                        )
                    }
                    if (isDailyWidget) {
                        WidgetPreviewCard(
                            title = "Daily Forecast (3x2)",
                            locationName = previewLocationName,
                            transparency = transparency,
                            isDaily = true,
                            theme = selectedTheme,
                            tempUnit = settings.temperatureUnit,
                            windUnit = settings.windUnit,
                            roundToInt = settings.roundToInt
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            // --- CONTROLS SECTION ---
            Text(
                text = "${stringResource(R.string.widget_transparency)}: ${transparency}%",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.align(Alignment.Start)
            )
            Slider(
                value = transparency.toFloat(),
                onValueChange = {
                    transparency = it.toInt()
                },
                onValueChangeFinished = {
                    saveTransparencyToWidget(transparency)
                },
                valueRange = 0f..100f,
                steps = 10
            )
        }
    }
}

@Composable
fun ThemeOption(label: String, color: Color, isSelected: Boolean, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(color, RoundedCornerShape(20.dp))
                .border(
                    width = if (isSelected) 3.dp else 1.dp,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else Color.LightGray.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(20.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            if (isSelected) {
                Icon(
                    Icons.Rounded.Check,
                    null,
                    tint = if (color.luminance() > 0.5f) Color.Black else Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        Text(label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
    }
}

private data class DailyPreviewSample(
    val dayOffset: Long,
    val word: SimpleWeatherWord,
    val maxTempC: Float,
    val minTempC: Float,
    val precipSum: Float,
    val precipProb: Int,
    val windSpeedMs: Float
)

@Composable
fun WidgetPreviewCard(
    title: String,
    locationName: String,
    transparency: Int,
    isDaily: Boolean,
    theme: String,
    tempUnit: TemperatureUnit = TemperatureUnit.CELSIUS,
    windUnit: WindUnit = WindUnit.KPH,
    roundToInt: Boolean = true
) {
    val alpha = (100 - transparency) / 100f

    val backgroundColor = when (theme) {
        WidgetUtils.THEME_BLUE -> Color(0xFFE3F2FD)
        WidgetUtils.THEME_GREEN -> Color(0xFFE8F5E9)
        WidgetUtils.THEME_WARM -> Color(0xFFFFF3E0)
        WidgetUtils.THEME_DARK -> Color(0xFF1C1B1F)
        WidgetUtils.THEME_LIGHT -> Color(0xFFF9FAEF)
        WidgetUtils.THEME_SYSTEM -> MaterialTheme.colorScheme.secondaryContainer
        WidgetUtils.THEME_SYSTEM_INVERTED -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.secondaryContainer
    }

    val contentColor = when (theme) {
        WidgetUtils.THEME_DARK -> Color.White
        WidgetUtils.THEME_LIGHT -> Color.Black
        WidgetUtils.THEME_BLUE, WidgetUtils.THEME_GREEN, WidgetUtils.THEME_WARM ->
            if (transparency < 50) Color.Black else Color.White
        WidgetUtils.THEME_SYSTEM_INVERTED ->
            if (transparency > 75) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surface
        else ->
            if (transparency < 75) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surface
    }

    val variantColor = when (theme) {
        WidgetUtils.THEME_DARK -> Color(0xFFCAC4D0)
        WidgetUtils.THEME_LIGHT -> Color(0xFF49454F)
        WidgetUtils.THEME_BLUE, WidgetUtils.THEME_GREEN, WidgetUtils.THEME_WARM ->
            if (transparency < 50) Color(0xFF3F4948) else Color(0xFFE6E1E5)
        WidgetUtils.THEME_SYSTEM_INVERTED ->
            if (transparency > 75) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.surfaceVariant
        else ->
            if (transparency < 75) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.surfaceVariant
    }

    val cardAlpha = (0.18f + 0.82f * alpha).coerceIn(0.18f, 1f)
    val cardBackgroundColor = when (theme) {
        WidgetUtils.THEME_DARK -> Color(0xFF2B2930).copy(alpha = cardAlpha)
        WidgetUtils.THEME_LIGHT -> Color.White.copy(alpha = cardAlpha)
        WidgetUtils.THEME_BLUE, WidgetUtils.THEME_GREEN, WidgetUtils.THEME_WARM -> {
            if (transparency < 50) Color.White.copy(alpha = (0.72f * cardAlpha).coerceAtLeast(0.45f))
            else Color.Black.copy(alpha = 0.28f)
        }
        WidgetUtils.THEME_SYSTEM_INVERTED -> {
            if (transparency > 75) MaterialTheme.colorScheme.surface.copy(alpha = 0.35f)
            else MaterialTheme.colorScheme.surface.copy(alpha = (0.14f * cardAlpha).coerceAtLeast(0.12f))
        }
        else -> {
            if (transparency < 75) MaterialTheme.colorScheme.surface.copy(alpha = (0.65f * cardAlpha).coerceAtLeast(0.35f))
            else Color.Black.copy(alpha = 0.24f)
        }
    }

    val rainTint = when (theme) {
        WidgetUtils.THEME_DARK -> Color(0xFF64B5F6)
        WidgetUtils.THEME_LIGHT -> Color(0xFF1976D2)
        WidgetUtils.THEME_BLUE, WidgetUtils.THEME_GREEN, WidgetUtils.THEME_WARM ->
            if (transparency < 50) Color(0xFF1976D2) else Color(0xFF64B5F6)
        else -> Color(0xFF1976D2)
    }

    val maxTempColor = when (theme) {
        WidgetUtils.THEME_DARK -> Color(0xFFEF5350)
        WidgetUtils.THEME_LIGHT -> Color(0xFFD32F2F)
        WidgetUtils.THEME_BLUE, WidgetUtils.THEME_GREEN, WidgetUtils.THEME_WARM ->
            if (transparency < 50) Color(0xFFD32F2F) else Color(0xFFEF5350)
        WidgetUtils.THEME_SYSTEM_INVERTED ->
            if (transparency > 75) Color(0xFFD32F2F) else Color(0xFFEF5350)
        else ->
            if (transparency < 75) Color(0xFFD32F2F) else Color(0xFFEF5350)
    }

    val minTempColor = when (theme) {
        WidgetUtils.THEME_DARK -> Color(0xFF64B5F6)
        WidgetUtils.THEME_LIGHT -> Color(0xFF1976D2)
        WidgetUtils.THEME_BLUE, WidgetUtils.THEME_GREEN, WidgetUtils.THEME_WARM ->
            if (transparency < 50) Color(0xFF1976D2) else Color(0xFF64B5F6)
        WidgetUtils.THEME_SYSTEM_INVERTED ->
            if (transparency > 75) Color(0xFF1976D2) else Color(0xFF64B5F6)
        else ->
            if (transparency < 75) Color(0xFF1976D2) else Color(0xFF64B5F6)
    }

    val baseTextSize = 12.sp
    val bigTextSize = 24.sp
    val smallTextSize = 10.sp

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            title,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.7f),
            modifier = Modifier.padding(bottom = 4.dp)
        )
        Surface(
            modifier = if (isDaily) {
                Modifier.width(270.dp).wrapContentHeight()
            } else {
                Modifier.width(210.dp).wrapContentHeight()
            },
            color = backgroundColor.copy(alpha = alpha),
            contentColor = contentColor,
            shape = RoundedCornerShape(16.dp)
        ) {
            if (!isDaily) {
                // Aperçu fidèle au WeatherWidget (2x1)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Spacer(modifier = Modifier.width(22.dp))
                        Text(
                            text = locationName,
                            color = contentColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = variantColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Row(
                        modifier = Modifier.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        LottieWeatherIcon(
                            iconPath = getLottieIconPath(SimpleWeatherWord.PARTLY_CLOUDY, isNight = false, darkTheme = false),
                            animate = false,
                            modifier = Modifier.size(54.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = UnitConverter.formatTemperature(22f, tempUnit, roundToInt = roundToInt),
                                color = contentColor,
                                fontSize = bigTextSize,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${UnitConverter.formatTemperature(24f, tempUnit, roundToInt = roundToInt)} / ${UnitConverter.formatTemperature(15f, tempUnit, roundToInt = roundToInt)}",
                                color = variantColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Air,
                            contentDescription = null,
                            tint = variantColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = UnitConverter.formatWind(12f, windUnit, roundToInt = roundToInt),
                            color = variantColor,
                            fontSize = 11.sp
                        )
                    }
                }
            } else {
                // Aperçu fidèle au DailyWeatherWidget (cartes de jours scrollables)
                val today = remember { LocalDate.now() }
                val locale = remember { Locale.getDefault() }
                val dateFormatter = remember(locale) { DateTimeFormatter.ofPattern("d MMM", locale) }
                val todayLabel = stringResource(R.string.today)
                val samples = remember {
                    listOf(
                        DailyPreviewSample(0, SimpleWeatherWord.SUNNY, 24f, 15f, 0f, 5, 3.3f),
                        DailyPreviewSample(1, SimpleWeatherWord.PARTLY_CLOUDY, 22f, 14f, 0f, 45, 4.2f),
                        DailyPreviewSample(2, SimpleWeatherWord.RAINY1, 19f, 12f, 3.2f, 80, 5.5f),
                        DailyPreviewSample(3, SimpleWeatherWord.CLOUDY, 20f, 13f, 0f, 15, 2.8f)
                    )
                }

                Column(
                    modifier = Modifier.padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Spacer(modifier = Modifier.width(22.dp))
                        Text(
                            text = locationName,
                            color = contentColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = variantColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    val maxOfAll = remember(samples) { samples.maxOfOrNull { it.maxTempC } ?: Float.MAX_VALUE }
                    val minOfAll = remember(samples) { samples.minOfOrNull { it.minTempC } ?: -Float.MAX_VALUE }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        samples.forEach { sample ->
                            val date = today.plusDays(sample.dayOffset)
                            val dayName = if (sample.dayOffset == 0L) todayLabel
                            else date.dayOfWeek.getDisplayName(JavaTextStyle.SHORT, locale)
                                .replaceFirstChar { it.uppercase(locale) }
                            val dateText = date.format(dateFormatter)
                            val maxTemp = UnitConverter.formatCompactTemperature(sample.maxTempC, tempUnit, roundToInt = roundToInt)
                            val minTemp = UnitConverter.formatCompactTemperature(sample.minTempC, tempUnit, roundToInt = roundToInt)
                            val hasRain = sample.precipSum >= 0.1f || sample.precipProb >= 20

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(cardBackgroundColor, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 8.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.width(56.dp)) {
                                    Text(
                                        text = dayName,
                                        color = contentColor,
                                        fontSize = baseTextSize,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = dateText,
                                        color = variantColor,
                                        fontSize = smallTextSize,
                                        maxLines = 1
                                    )
                                }

                                Spacer(modifier = Modifier.width(4.dp))

                                LottieWeatherIcon(
                                    iconPath = getLottieIconPath(sample.word, isNight = false, darkTheme = false),
                                    animate = false,
                                    modifier = Modifier.size(28.dp)
                                )

                                Spacer(modifier = Modifier.width(6.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    if (hasRain) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Rounded.WaterDrop,
                                                contentDescription = null,
                                                tint = rainTint,
                                                modifier = Modifier.size(11.dp)
                                            )
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(
                                                text = if (sample.precipSum >= 0.1f) "${sample.precipSum} mm" else "${sample.precipProb}%",
                                                color = variantColor,
                                                fontSize = smallTextSize,
                                                maxLines = 1
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Rounded.Air,
                                            contentDescription = null,
                                            tint = variantColor,
                                            modifier = Modifier.size(11.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = UnitConverter.formatWind(sample.windSpeedMs, windUnit, roundToInt = roundToInt),
                                            color = variantColor,
                                            fontSize = smallTextSize,
                                            maxLines = 1
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(4.dp))

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = maxTemp,
                                        color = if (sample.maxTempC >= maxOfAll) maxTempColor else contentColor,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = " / ",
                                        color = variantColor,
                                        fontSize = baseTextSize,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = minTemp,
                                        color = if (sample.minTempC <= minOfAll) minTempColor else variantColor,
                                        fontSize = baseTextSize,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class PreviewPeriodSlot(
    val labelRes: Int,
    val hourRange: String,
    val word: SimpleWeatherWord,
    val isNight: Boolean,
    val tempC: Float,
    val rainProb: Int,
    val rainMm: Float,
    val isActive: Boolean = false,
)

@Composable
fun TodayTomorrowPreviewCard(
    title: String,
    locationName: String,
    transparency: Int,
    theme: String,
    tempUnit: TemperatureUnit = TemperatureUnit.CELSIUS,
    windUnit: WindUnit = WindUnit.KPH,
    roundToInt: Boolean = true
) {
    val alpha = (100 - transparency) / 100f
    val cardAlpha = (0.18f + 0.82f * alpha).coerceIn(0.18f, 1f)

    val backgroundColor = when (theme) {
        WidgetUtils.THEME_BLUE -> Color(0xFFE3F2FD)
        WidgetUtils.THEME_GREEN -> Color(0xFFE8F5E9)
        WidgetUtils.THEME_WARM -> Color(0xFFFFF3E0)
        WidgetUtils.THEME_DARK -> Color(0xFF16161A)
        WidgetUtils.THEME_LIGHT -> Color(0xFFF9FAEF)
        WidgetUtils.THEME_SYSTEM_INVERTED -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.secondaryContainer
    }
    val contentColor = when (theme) {
        WidgetUtils.THEME_DARK -> Color.White
        WidgetUtils.THEME_LIGHT -> Color(0xFF141518)
        WidgetUtils.THEME_BLUE, WidgetUtils.THEME_GREEN, WidgetUtils.THEME_WARM ->
            if (transparency < 50) Color(0xFF121417) else Color.White
        WidgetUtils.THEME_SYSTEM_INVERTED ->
            if (transparency > 75) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surface
        else ->
            if (transparency < 75) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surface
    }
    val variantColor = contentColor.copy(alpha = 0.72f)
    val todayCardBg = when (theme) {
        WidgetUtils.THEME_DARK -> Color(0xFF252836).copy(alpha = cardAlpha)
        WidgetUtils.THEME_LIGHT -> Color(0xFFEBF1FA).copy(alpha = cardAlpha)
        WidgetUtils.THEME_BLUE -> Color(0xFFC8E4FC).copy(alpha = cardAlpha)
        WidgetUtils.THEME_GREEN -> Color(0xFFD2EDD4).copy(alpha = cardAlpha)
        WidgetUtils.THEME_WARM -> Color(0xFFFFE5C2).copy(alpha = cardAlpha)
        else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    }
    val tomorrowCardBg = when (theme) {
        WidgetUtils.THEME_DARK -> Color(0xFF22242C).copy(alpha = cardAlpha)
        WidgetUtils.THEME_LIGHT -> Color.White.copy(alpha = cardAlpha)
        WidgetUtils.THEME_BLUE, WidgetUtils.THEME_GREEN, WidgetUtils.THEME_WARM ->
            if (transparency < 50) Color.White.copy(alpha = 0.78f) else Color.Black.copy(alpha = 0.28f)
        else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.68f)
    }
    val periodBg = when (theme) {
        WidgetUtils.THEME_DARK -> Color(0xFF2E313E).copy(alpha = cardAlpha)
        WidgetUtils.THEME_LIGHT -> Color(0xFFF4F6FA).copy(alpha = cardAlpha)
        WidgetUtils.THEME_BLUE, WidgetUtils.THEME_GREEN, WidgetUtils.THEME_WARM ->
            if (transparency < 50) Color.White.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.13f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    }
    val activePeriodBg = when (theme) {
        WidgetUtils.THEME_DARK -> Color(0xFF39415A).copy(alpha = cardAlpha)
        WidgetUtils.THEME_LIGHT -> Color.White.copy(alpha = cardAlpha)
        WidgetUtils.THEME_BLUE -> Color(0xFF90CAF9).copy(alpha = 0.50f * cardAlpha)
        WidgetUtils.THEME_GREEN -> Color(0xFFA5D6A7).copy(alpha = 0.50f * cardAlpha)
        WidgetUtils.THEME_WARM -> Color(0xFFFFCC80).copy(alpha = 0.55f * cardAlpha)
        else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.90f)
    }

    val maxColor = Color(0xFFD32F2F)
    val minColor = Color(0xFF1976D2)
    val sunColor = Color(0xFFE65100)

    val tMax = UnitConverter.formatCompactTemperature(22f, tempUnit, roundToInt = roundToInt)
    val tMin = UnitConverter.formatCompactTemperature(11f, tempUnit, roundToInt = roundToInt)
    val todayWindStr = UnitConverter.formatWind(4.2f, windUnit, roundToInt = roundToInt)

    val tmrwDateStr = remember {
        val locale = Locale.getDefault()
        LocalDate.now().plusDays(1)
            .format(DateTimeFormatter.ofPattern("EEE d", locale))
            .replaceFirstChar { it.uppercase(locale) }
    }
    val tmrwMax = UnitConverter.formatCompactTemperature(17f, tempUnit, roundToInt = roundToInt)
    val tmrwMin = UnitConverter.formatCompactTemperature(9f, tempUnit, roundToInt = roundToInt)
    val tmrwWindStr = UnitConverter.formatWind(5.8f, windUnit, roundToInt = roundToInt)

    val todaySlots = listOf(
        PreviewPeriodSlot(R.string.period_night, "00h–06h", SimpleWeatherWord.MOSTLY_CLEAR, true, 11f, 5, 0f, isActive = false),
        PreviewPeriodSlot(R.string.period_morning, "06h–12h", SimpleWeatherWord.PARTLY_CLOUDY, false, 14f, 10, 0f, isActive = false),
        PreviewPeriodSlot(R.string.period_afternoon_short, "12h–18h", SimpleWeatherWord.RAIN_SHOWER1, false, 22f, 65, 1.8f, isActive = true),
        PreviewPeriodSlot(R.string.period_evening, "18h–00h", SimpleWeatherWord.MOSTLY_CLEAR, true, 16f, 15, 0f, isActive = false),
    )
    val tomorrowSlots = listOf(
        PreviewPeriodSlot(R.string.period_night, "00h–06h", SimpleWeatherWord.CLOUDY, true, 9f, 20, 0f),
        PreviewPeriodSlot(R.string.period_morning, "06h–12h", SimpleWeatherWord.PARTLY_CLOUDY, false, 10f, 25, 0f),
        PreviewPeriodSlot(R.string.period_afternoon_short, "12h–18h", SimpleWeatherWord.RAINY1, false, 17f, 80, 4.2f),
        PreviewPeriodSlot(R.string.period_evening, "18h–00h", SimpleWeatherWord.CLOUDY, true, 12f, 40, 0.6f),
    )

    @Composable
    fun PreviewDayBlock(
        dayTitle: String,
        dayWord: SimpleWeatherWord,
        maxStr: String,
        minStr: String,
        highlightMax: Boolean,
        highlightMin: Boolean,
        rainStr: String,
        windStr: String,
        sunStr: String,
        cardBg: Color,
        slots: List<PreviewPeriodSlot>,
        modifier: Modifier,
    ) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .background(cardBg, RoundedCornerShape(15.dp))
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                LottieWeatherIcon(
                    iconPath = getLottieIconPath(dayWord, false, false),
                    animate = false,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(dayTitle, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = contentColor, maxLines = 1)
                        Spacer(modifier = Modifier.weight(1f))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = maxStr,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (highlightMax) maxColor else contentColor
                        )
                        Text(" / ", fontSize = 11.5.sp, color = variantColor)
                        Text(
                            text = minStr,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (highlightMin) minColor else contentColor
                        )
                    }
                    Spacer(modifier = Modifier.height(1.dp))
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.WaterDrop, null, tint = minColor, modifier = Modifier.size(11.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(rainStr, fontSize = 9.5.sp, fontWeight = FontWeight.Medium, color = contentColor, maxLines = 1)
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(Icons.Rounded.Air, null, tint = variantColor, modifier = Modifier.size(11.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(windStr, fontSize = 9.5.sp, color = variantColor, maxLines = 1, modifier = Modifier.weight(1f))
                        Icon(Icons.Rounded.WbSunny, null, tint = sunColor, modifier = Modifier.size(11.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(sunStr, fontSize = 9.sp, color = variantColor, maxLines = 1)
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                slots.forEach { slot ->
                    val tempStr = UnitConverter.formatCompactTemperature(slot.tempC, tempUnit, roundToInt = roundToInt)
                    val hasSignificantRain = slot.rainMm >= 0.1f || slot.rainProb >= 30
                    val rainTint = if (hasSignificantRain) minColor else variantColor
                    val rainLabel = if (slot.rainMm >= 0.1f) {
                        "${slot.rainMm.toPrecipString()}mm"
                    } else {
                        "${slot.rainProb}%"
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(if (slot.isActive) activePeriodBg else periodBg, RoundedCornerShape(11.dp))
                            .padding(horizontal = 2.dp, vertical = 3.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = stringResource(slot.labelRes),
                            fontSize = 9.sp,
                            lineHeight = 10.sp,
                            fontWeight = if (slot.isActive) FontWeight.Bold else FontWeight.Medium,
                            color = if (slot.isActive) contentColor else variantColor,
                            maxLines = 1
                        )
                        Text(
                            text = slot.hourRange,
                            fontSize = 8.sp,
                            lineHeight = 9.sp,
                            color = variantColor,
                            maxLines = 1
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LottieWeatherIcon(
                                iconPath = getLottieIconPath(slot.word, slot.isNight, false),
                                animate = false,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = tempStr,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = contentColor,
                                lineHeight = 13.sp,
                                maxLines = 1
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.WaterDrop, null, tint = rainTint, modifier = Modifier.size(8.dp))
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = rainLabel,
                                fontSize = 8.sp,
                                fontWeight = if (hasSignificantRain) FontWeight.Bold else FontWeight.Normal,
                                color = rainTint,
                                lineHeight = 9.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.7f),
            modifier = Modifier.padding(bottom = 4.dp)
        )
        Surface(
            modifier = Modifier.width(324.dp).height(278.dp),
            color = backgroundColor.copy(alpha = alpha),
            contentColor = contentColor,
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 7.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = locationName,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = variantColor,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Spacer(modifier = Modifier.height(5.dp))

                PreviewDayBlock(
                    dayTitle = stringResource(R.string.today_full),
                    dayWord = SimpleWeatherWord.PARTLY_CLOUDY,
                    maxStr = tMax,
                    minStr = tMin,
                    highlightMax = true,
                    highlightMin = false,
                    rainStr = "${1.8f.toDailyPrecipString()} mm",
                    windStr = todayWindStr,
                    sunStr = "07:55–17:15",
                    cardBg = todayCardBg,
                    slots = todaySlots,
                    modifier = Modifier.weight(1f),
                )

                Spacer(modifier = Modifier.height(6.dp))

                PreviewDayBlock(
                    dayTitle = "${stringResource(R.string.tomorrow_full)} · $tmrwDateStr",
                    dayWord = SimpleWeatherWord.RAINY1,
                    maxStr = tmrwMax,
                    minStr = tmrwMin,
                    highlightMax = false,
                    highlightMin = true,
                    rainStr = "${4.8f.toDailyPrecipString()} mm",
                    windStr = tmrwWindStr,
                    sunStr = "07:57–17:14",
                    cardBg = tomorrowCardBg,
                    slots = tomorrowSlots,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
