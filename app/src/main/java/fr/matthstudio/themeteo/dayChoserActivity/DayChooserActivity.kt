/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.dayChoserActivity

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import fr.matthstudio.themeteo.AppStateManager
import fr.matthstudio.themeteo.LocationIdentifier
import fr.matthstudio.themeteo.R
import fr.matthstudio.themeteo.TheMeteo
import fr.matthstudio.themeteo.WeatherDataState
import fr.matthstudio.themeteo.data.DailyForecastUI
import fr.matthstudio.themeteo.data.WindUnit
import fr.matthstudio.themeteo.data.resolvePrecipitationDisplay
import fr.matthstudio.themeteo.ui.ConfidenceFractionBadge
import fr.matthstudio.themeteo.data.ThemeMode
import fr.matthstudio.themeteo.dayGraphsActivity.DayGraphsActivity
import fr.matthstudio.themeteo.utilClasses.toSmartString
import fr.matthstudio.themeteo.forecastMainActivity.ForecastMainActivity
import fr.matthstudio.themeteo.forecastMainActivity.LocationManagementSheet
import fr.matthstudio.themeteo.forecastMainActivity.LottieWeatherIcon
import fr.matthstudio.themeteo.forecastMainActivity.MapPickerScreen
import fr.matthstudio.themeteo.forecastMainActivity.ResponsiveText
import fr.matthstudio.themeteo.forecastMainActivity.SimpleWeatherWord
import fr.matthstudio.themeteo.forecastMainActivity.getLottieIconPath
import fr.matthstudio.themeteo.forecastMainActivity.weatherCodeToSimpleWord
import androidx.compose.foundation.layout.PaddingValues
import fr.matthstudio.themeteo.ui.BindSheetBlur
import fr.matthstudio.themeteo.ui.TheMeteoBlurHost
import fr.matthstudio.themeteo.ui.TheMeteoDialog
import fr.matthstudio.themeteo.ui.theme.LocalSeasonalTheme
import fr.matthstudio.themeteo.ui.theme.SeasonalCardOverlay
import fr.matthstudio.themeteo.ui.theme.SeasonalTopGarland
import fr.matthstudio.themeteo.ui.theme.TheMeteoTheme
import fr.matthstudio.themeteo.utilClasses.UnitConverter
import fr.matthstudio.themeteo.utilsActivities.SettingsActivity
import fr.matthstudio.themeteo.widget.WidgetUtils
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

class DayChooserActivity : ComponentActivity() {

    private lateinit var weatherViewModel: WeatherViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val isLauncherActivity = intent.getBooleanExtra("LAUNCHER", false)

        // Instancier le viewModel
        val app = (this.application as TheMeteo)
        val factory = object : androidx.lifecycle.ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                return WeatherViewModel(
                    weatherParser = app.container.weatherParser,
                    userLocationsRepository = app.container.userLocationsRepository,
                    userSettingsRepository = app.container.userSettingsRepository,
                    telemetryManager = app.container.telemetryManager
                ) as T
            }
        }
        weatherViewModel = androidx.lifecycle.ViewModelProvider(this, factory)[WeatherViewModel::class.java]
        enableEdgeToEdge()

        if (savedInstanceState == null) {
            val locationExtra = intent.getStringExtra("LOCATION")
            if (locationExtra != null) {
                val location = WidgetUtils.deserializeLocation(locationExtra)
                if (location != null) {
                    weatherViewModel.selectLocation(location)
                }
            }
        }
        setContent {
            val userSettings by weatherViewModel.userSettings.collectAsState()
            val isNight by weatherViewModel.isNight.collectAsState()
            val currentWmo by weatherViewModel.currentWmo.collectAsState()

            TheMeteoTheme(
                themeMode = userSettings.themeMode ?: ThemeMode.FIXED,
                currentWmoCode = currentWmo,
                isNight = isNight
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxSize(),
                    color = if (!isSystemInDarkTheme())
                        MaterialTheme.colorScheme.surfaceVariant
                    else
                        MaterialTheme.colorScheme.background
                ) {
                    TheMeteoBlurHost {
                        DayChooser(weatherViewModel = weatherViewModel, isLauncherActivity)
                    }
                }
            }
        }
    }
}

/**
 * A Composable function that displays a list of Cards, each showing the date,
 * day of the week, and max/min temperature for the next days.
 *
 * @param weatherViewModel The ViewModel to observe for daily forecast data.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayChooser(weatherViewModel: WeatherViewModel, isLauncherActivity: Boolean) {
    val context = LocalContext.current
    val currentUserSettings by weatherViewModel.userSettings.collectAsState()
    if (isLauncherActivity) {
        fr.matthstudio.themeteo.forecastMainActivity.LocationPermissionHandler(
            onRefreshLocation = { weatherViewModel.refreshLocation() },
            backgroundLocationAsked = currentUserSettings.backgroundLocationAsked,
            onMarkBackgroundLocationAsked = { weatherViewModel.markBackgroundLocationAsked() }
        )
    }
    // Collect the daily forecast and loading state from the ViewModel
    val dailyForecast by weatherViewModel.forecast.collectAsState()

    // --- GESTION DE L'ÉTAT DE L'UI ---
    val selectedLocation by weatherViewModel.selectedLocation.collectAsState()
    var showLocationSheet by remember { mutableStateOf(false) }
    var showMapPicker by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true
    )

    // --- AFFICHAGE CONDITIONNEL DES PANNEAUX ---
    if (showLocationSheet) {
        val savedLocations by weatherViewModel.savedLocations.collectAsState()
        val selectedLocation by weatherViewModel.selectedLocation.collectAsState()
        val isPermissionGranted by weatherViewModel.isLocationPermissionGranted.collectAsState()
        val currentCityName by weatherViewModel.currentCityName.collectAsState()
        val searchState by weatherViewModel.searchState.collectAsState()
        val userSettingsState by weatherViewModel.userSettings.collectAsState()

        LocationManagementSheet(
            savedLocations = savedLocations,
            selectedLocation = selectedLocation,
            userSettings = userSettingsState,
            isPermissionGranted = isPermissionGranted,
            searchState = searchState,
            currentCityName = currentCityName,
            onSearch = { weatherViewModel.searchCity(it) },
            onSelectLocation = { weatherViewModel.selectLocation(it) },
            onRemoveLocation = { weatherViewModel.removeLocation(it) },
            onRenameLocation = { location, newName -> weatherViewModel.renameLocation(location, newName) },
            onReorderLocations = { weatherViewModel.reorderLocations(it) },
            onSetDefaultLocation = { weatherViewModel.setDefaultLocation(it) },
            onAddLocation = { weatherViewModel.addLocation(it) },
            onMapClick = {
                showLocationSheet = false
                showMapPicker = true
            },
            onDismiss = { showLocationSheet = false },
            sheetState = sheetState
        )
    }

    if (showMapPicker) {
        val userLocation by weatherViewModel.userLocation.collectAsState()
        TheMeteoDialog(
            onDismissRequest = { showMapPicker = false },
            fillMaxHeightFraction = 0.85f,
            contentPadding = PaddingValues(0.dp)
        ) {
            MapPickerScreen(
                initialLocation = userLocation,
                weatherService = weatherViewModel.weatherService,
                onLocationSelected = { coords, name ->
                    weatherViewModel.addLocationFromMap(coords, name)
                    showMapPicker = false
                },
                onDismiss = { showMapPicker = false }
            )
        }
    }

    val isBatterySaverActive by AppStateManager.isBatterySaverActive.collectAsState()
    val seasonalTheme = LocalSeasonalTheme.current

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val screenHeightPx = constraints.maxHeight.toFloat()
        BindSheetBlur(
            visible = showLocationSheet,
            sheetState = sheetState,
            screenHeightPx = screenHeightPx
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(WindowInsets.safeDrawing.asPaddingValues())
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (isLauncherActivity) {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopEnd) {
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

                Row(
                    modifier = Modifier
                        .clickable { showLocationSheet = true }, // OUVRE LE PANNEAU
                ) {
                    Icon(
                        Icons.Default.LocationOn,
                        contentDescription = "Current location icon",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.width(8.dp))
                    // Affiche le nom du lieu actuellement sélectionné
                    val currentCityName by weatherViewModel.currentCityName.collectAsState()
                    Text(
                        text = when (val loc = selectedLocation) {
                            is LocationIdentifier.CurrentUserLocation -> currentCityName ?: stringResource(R.string.current_location)
                            is LocationIdentifier.Saved -> loc.location.name
                        },
                        style = MaterialTheme.typography.titleLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    )
                    if (selectedLocation is LocationIdentifier.CurrentUserLocation) {
                        Spacer(Modifier.width(8.dp))
                        Surface(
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
                        contentDescription = "Change location icon",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            ResponsiveText(
                text = stringResource(
                    R.string.next_days_temperature_forecast,
                    (dailyForecast as? WeatherDataState.SuccessDaily)?.data?.size ?: 0
                ),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(vertical = 12.dp)
            )

            if (dailyForecast == WeatherDataState.Loading) {
                CircularProgressIndicator(modifier = Modifier.padding(16.dp))
            } else if (dailyForecast is WeatherDataState.Error || (dailyForecast as? WeatherDataState.SuccessDaily)?.data?.isEmpty() == true) {
                Text("Données non disponibles", modifier = Modifier.padding(16.dp))
                Text("Erreur : ${(dailyForecast as? WeatherDataState.Error)?.message}", color = MaterialTheme.colorScheme.error)
            } else {
                val data = (dailyForecast as WeatherDataState.SuccessDaily).data

                // Calculate absolute min and max temperatures for the entire forecast period
                val minOfAll = data.minOfOrNull { it.minTemperature } ?: 0.0f
                val maxOfAll = data.maxOfOrNull { it.maxTemperature } ?: 0.0f

                val rows = remember(data) {
                    val list = mutableListOf<List<DailyForecastUI>>()
                    var i = 0
                    while (i < data.size) {
                        val current = data[i]
                        val isLongTermSynoptic = !current.scenarios.isNullOrEmpty()
                        if (isLongTermSynoptic) {
                            list.add(listOf(current))
                            i++
                        } else {
                            if (i + 1 < data.size && data[i + 1].scenarios.isNullOrEmpty()) {
                                list.add(listOf(current, data[i + 1]))
                                i += 2
                            } else {
                                list.add(listOf(current))
                                i++
                            }
                        }
                    }
                    list
                }

                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isLauncherActivity) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Box {
                                    Column(
                                        modifier = Modifier
                                            .clickable {
                                                val intent = Intent(
                                                    context,
                                                    ForecastMainActivity::class.java
                                                ).apply {
                                                    putExtra("LAUNCHER", false)
                                                }
                                                context.startActivity(intent)
                                            }
                                            .padding(8.dp)
                                            .fillMaxWidth(),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        // Icon first and bigger
                                        Icon(
                                            imageVector = Icons.Rounded.AccessTime,
                                            contentDescription = "Icône météo",
                                            modifier = Modifier
                                                .size(56.dp)
                                                .padding(4.dp),
                                            tint = Color.White
                                        )

                                        Text(
                                            text = stringResource(R.string.currently),
                                            style = MaterialTheme.typography.labelLarge
                                        )

                                        Text(
                                            text = stringResource(R.string.goes_to_current_weather_page),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    SeasonalCardOverlay(
                                        seasonalTheme = seasonalTheme,
                                        modifier = Modifier
                                            .matchParentSize()
                                            .zIndex(1f)
                                    )
                                }
                            }
                        }
                    }
                    items(rows) { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowItems.forEach { dayReading ->
                                Box(modifier = Modifier.weight(1f)) {
                                    SingleDailyForecastCard(
                                        dayReading = dayReading,
                                        viewModel = weatherViewModel,
                                        minOfAll = minOfAll,
                                        maxOfAll = maxOfAll
                                    )
                                }
                            }
                            // Add an empty space if the row has only one item that is not long-term synoptic
                            if (rowItems.size == 1 && rowItems.first().scenarios.isNullOrEmpty()) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        SeasonalTopGarland(
            seasonalTheme = seasonalTheme,
            animate = !isBatterySaverActive,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .zIndex(10f)
        )
    }
}

@Composable
fun EnsembleIcon(wmo: Int, animated: Boolean, filter: ColorFilter?) {
    val isDark = isSystemInDarkTheme()
    LottieWeatherIcon(
        // Since WMO is never null, we can safely use the !! operator
        iconPath = getLottieIconPath(weatherCodeToSimpleWord(wmo)!!, darkTheme = isDark),
        animate = animated,
        modifier = Modifier.size(55.dp)
    )
}

/**
 * A Composable function to display a single daily forecast in a Card.
 */
@Composable
fun SingleDailyForecastCard(
    dayReading: DailyForecastUI,
    viewModel: WeatherViewModel,
    minOfAll: Float,
    maxOfAll: Float
) {
    val context = LocalContext.current
    val userSettings by viewModel.userSettings.collectAsState()
    val isBatterySaverActive by AppStateManager.isBatterySaverActive.collectAsState()
    val settings = userSettings
    val isDark = isSystemInDarkTheme()
    val seasonalTheme = LocalSeasonalTheme.current

    val scenariosList = dayReading.scenarios ?: dayReading.scenario?.let { listOf(it) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        colors = CardDefaults.cardColors(
            containerColor = if (!isDark)
                MaterialTheme.colorScheme.background.copy(alpha = 0.4f)
            else
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        )
    ) {
        Box {
        Column(
            modifier = Modifier
                .clickable {
                    val intent = Intent(context, DayGraphsActivity::class.java).apply {
                        putExtra("START_DATE_TIME", dayReading.date.atTime(0, 0).toString())
                    }
                    context.startActivity(intent)
                }
                .padding(8.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Display date
            val dateFormatter = DateTimeFormatter.ofPattern("dd MMM")
            Text(
                text = dayReading.date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault()) + " " + dayReading.date.format(dateFormatter),
                style = MaterialTheme.typography.labelLarge
            )

            if (!scenariosList.isNullOrEmpty()) {
                // Affichage des scénarios à l'horizontale pour les jours long terme
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val animated = settings.enableAnimatedIcons && !isBatterySaverActive
                    val maxPercentage = scenariosList.maxOfOrNull { it.percentage } ?: 0

                    scenariosList.forEachIndexed { index, scenario ->
                        val isMainScenario = (index == 0 || scenario.percentage == maxPercentage)
                        val scenarioWord = weatherCodeToSimpleWord(scenario.wmo) ?: SimpleWeatherWord.SUNNY

                        val scenarioTempText = buildAnnotatedString {
                            withStyle(
                                style = SpanStyle(
                                    fontWeight = FontWeight.Bold,
                                    color = if (isMainScenario && scenario.maxTemperature == maxOfAll) Color.Red else Color.Unspecified
                                )
                            ) {
                                append(UnitConverter.formatCompactTemperature(scenario.maxTemperature, settings.temperatureUnit, settings.roundToInt))
                            }
                            append(" / ")
                            withStyle(
                                style = SpanStyle(
                                    fontWeight = FontWeight.Bold,
                                    color = if (isMainScenario && scenario.minTemperature == minOfAll) Color(0xFF2196F3) else Color.Unspecified
                                )
                            ) {
                                append(UnitConverter.formatCompactTemperature(scenario.minTemperature, settings.temperatureUnit, settings.roundToInt))
                            }
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    val intent = Intent(context, DayGraphsActivity::class.java).apply {
                                        putExtra("START_DATE_TIME", dayReading.date.atTime(0, 0).toString())
                                        putExtra("SCENARIO_INDEX", index)
                                    }
                                    context.startActivity(intent)
                                }
                                .background(
                                    color = if (!isDark)
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.5f)
                                    else
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Scénario ${index + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )

                            Surface(
                                shape = MaterialTheme.shapes.extraSmall,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                modifier = Modifier.padding(vertical = 2.dp)
                            ) {
                                Text(
                                    text = "${scenario.percentage}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            LottieWeatherIcon(
                                iconPath = getLottieIconPath(scenarioWord, darkTheme = isDark),
                                animate = animated,
                                modifier = Modifier
                                    .size(50.dp)
                                    .padding(vertical = 2.dp)
                            )

                            ResponsiveText(
                                text = scenarioTempText,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            } else {
                // Affichage classique pour les jours déterministes
                val weatherWord = weatherCodeToSimpleWord(dayReading.wmoCode)
                val precipDisplay = dayReading.resolvePrecipitationDisplay()
                val rainColor = if (isDark) Color(0xFF64B5F6) else Color(0xFF1565C0)
                val snowColor = if (isDark) Color(0xFFE3F2FD) else Color(0xFF37474F)
                val windColor = if (isDark) Color(0xFF80CBC4) else Color(0xFF00695C)
                val subtlePillBg = if (isDark) {
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.28f)
                } else {
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)
                }

                val tempText = buildAnnotatedString {
                    withStyle(
                        style = SpanStyle(
                            fontWeight = FontWeight.Bold,
                            color = if (dayReading.maxTemperature == maxOfAll) Color.Red else Color.Unspecified
                        )
                    ) {
                        append(UnitConverter.formatCompactTemperature(dayReading.maxTemperature, settings.temperatureUnit, true)) // Les températures sont toujours arrondis ici, question d'esthetique
                    }
                    append(" / ")
                    withStyle(
                        style = SpanStyle(
                            fontWeight = FontWeight.Bold,
                            color = if (dayReading.minTemperature == minOfAll) Color(0xFF2196F3) else Color.Unspecified
                        )
                    ) {
                        append(UnitConverter.formatCompactTemperature(dayReading.minTemperature, settings.temperatureUnit, true))
                    }
                }

                val windKph = UnitConverter.convertWind(dayReading.maxWindSpeed, WindUnit.KPH)
                val rawGustMs = if (dayReading.maxWindGust > dayReading.maxWindSpeed) dayReading.maxWindGust else dayReading.maxWindSpeed
                val gustKph = UnitConverter.convertWind(rawGustMs, WindUnit.KPH)
                val isWindy = gustKph >= 45f || windKph >= 30f
                val windSymbol = when (settings.windUnit) {
                    WindUnit.KPH -> "km/h"
                    WindUnit.MPH -> "mph"
                }
                val windDisplayVal = UnitConverter.convertWind(dayReading.maxWindSpeed, settings.windUnit)
                val gustDisplayVal = UnitConverter.convertWind(rawGustMs, settings.windUnit)
                val windValStr = if (settings.roundToInt) {
                    kotlin.math.round(windDisplayVal).toInt().toString()
                } else {
                    windDisplayVal.toSmartString()
                }
                val gustValStr = if (settings.roundToInt) {
                    kotlin.math.round(gustDisplayVal).toInt().toString()
                } else {
                    gustDisplayVal.toSmartString()
                }
                val hasDistinctGust = dayReading.maxWindGust > 0f && gustValStr != windValStr && gustDisplayVal > windDisplayVal
                val gustShortLabel = stringResource(R.string.gusts_short_label)

                val hasRain = precipDisplay.rainMm != null
                val hasSnow = precipDisplay.snowCm != null
                val precipPillBg = when {
                    hasRain && hasSnow -> rainColor.copy(alpha = if (isDark) 0.16f else 0.12f)
                    hasSnow -> snowColor.copy(alpha = if (isDark) 0.16f else 0.12f)
                    hasRain -> rainColor.copy(alpha = if (isDark) 0.16f else 0.12f)
                    dayReading.precipitationProbability >= 20 -> subtlePillBg
                    else -> Color.Transparent
                }
                val windPillBg = if (isWindy) {
                    windColor.copy(alpha = if (isDark) 0.18f else 0.14f)
                } else {
                    subtlePillBg
                }
                val windTint = if (isWindy) windColor else MaterialTheme.colorScheme.onSurfaceVariant

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    // Upper row: Weather icon + Temperatures & Confidence badge
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val animated = settings.enableAnimatedIcons && !isBatterySaverActive

                        if (weatherWord != null) {
                            LottieWeatherIcon(
                                iconPath = getLottieIconPath(weatherWord, darkTheme = isDark),
                                animate = animated,
                                modifier = Modifier.size(88.dp)
                            )
                        } else {
                            Spacer(Modifier.size(88.dp))
                        }

                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            ResponsiveText(
                                text = tempText,
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (dayReading.confidenceScore != null) {
                                ConfidenceFractionBadge(score = dayReading.confidenceScore)
                            }
                        }
                    }

                    // Precipitation row (with explicit type)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(precipPillBg, RoundedCornerShape(8.dp))
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        when {
                            hasRain && hasSnow -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.WaterDrop,
                                        contentDescription = stringResource(R.string.precip_type_rain),
                                        modifier = Modifier.size(14.dp),
                                        tint = rainColor
                                    )
                                    ResponsiveText(
                                        text = "${precipDisplay.rainMm.toSmartString()} mm",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = rainColor
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.AcUnit,
                                        contentDescription = stringResource(R.string.precip_type_snow),
                                        modifier = Modifier.size(14.dp),
                                        tint = snowColor
                                    )
                                    ResponsiveText(
                                        text = "${precipDisplay.snowCm.toSmartString()} cm",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = snowColor
                                    )
                                }
                            }
                            hasSnow -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.AcUnit,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = snowColor
                                    )
                                    ResponsiveText(
                                        text = stringResource(R.string.precip_type_snow),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = snowColor
                                    )
                                }
                                ResponsiveText(
                                    text = "${precipDisplay.snowCm.toSmartString()} cm",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = snowColor
                                )
                            }
                            hasRain -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.WaterDrop,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = rainColor
                                    )
                                    ResponsiveText(
                                        text = stringResource(R.string.precip_type_rain),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = rainColor
                                    )
                                }
                                ResponsiveText(
                                    text = "${precipDisplay.rainMm.toSmartString()} mm",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = rainColor
                                )
                            }
                            else -> {
                                val probActive = dayReading.precipitationProbability >= 20
                                val probColor = if (probActive) rainColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.WaterDrop,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp),
                                        tint = probColor
                                    )
                                    ResponsiveText(
                                        text = stringResource(R.string.precipitation_short_label),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = probColor
                                    )
                                }
                                ResponsiveText(
                                    text = "${dayReading.precipitationProbability}%",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (probActive) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = probColor
                                )
                            }
                        }
                    }

                    // Wind & Gusts row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(windPillBg, RoundedCornerShape(8.dp))
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Air,
                                contentDescription = stringResource(R.string.wind_speed),
                                modifier = Modifier.size(14.dp),
                                tint = windTint
                            )
                            ResponsiveText(
                                text = if (hasDistinctGust) windValStr else "$windValStr $windSymbol",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (isWindy) windColor else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (hasDistinctGust) {
                            ResponsiveText(
                                text = "$gustShortLabel $gustValStr $windSymbol",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = windTint
                            )
                        }
                    }
                }
            }
        }
        SeasonalCardOverlay(
            seasonalTheme = seasonalTheme,
            modifier = Modifier
                .matchParentSize()
                .zIndex(1f)
        )
        }
    }
}
