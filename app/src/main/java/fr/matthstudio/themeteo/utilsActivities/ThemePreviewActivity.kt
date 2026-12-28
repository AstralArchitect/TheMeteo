/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.utilsActivities

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import fr.matthstudio.themeteo.DefaultScreen
import fr.matthstudio.themeteo.LocationIdentifier
import fr.matthstudio.themeteo.R
import fr.matthstudio.themeteo.ShortTermStepUI
import fr.matthstudio.themeteo.UserSettings
import fr.matthstudio.themeteo.WeatherDataState
import fr.matthstudio.themeteo.data.TemperatureUnit
import fr.matthstudio.themeteo.data.ThemeMode
import fr.matthstudio.themeteo.data.WindUnit
import fr.matthstudio.themeteo.forecastMainActivity.AirQualityCard
import fr.matthstudio.themeteo.forecastMainActivity.BlurredBackground
import fr.matthstudio.themeteo.forecastMainActivity.HourlyForecastCardContent
import fr.matthstudio.themeteo.forecastMainActivity.NextSunEvent
import fr.matthstudio.themeteo.forecastMainActivity.PollenCard
import fr.matthstudio.themeteo.forecastMainActivity.SimpleWeatherWord
import fr.matthstudio.themeteo.forecastMainActivity.SunriseSunsetCard
import fr.matthstudio.themeteo.forecastMainActivity.WeatherHeroSection
import fr.matthstudio.themeteo.ui.TheMeteoBlurHost
import fr.matthstudio.themeteo.ui.theme.SeasonalTheme
import fr.matthstudio.themeteo.ui.theme.SeasonalTopGarland
import fr.matthstudio.themeteo.ui.theme.TheMeteoTheme
import fr.matthstudio.themeteo.utilClasses.AirQualityUI
import fr.matthstudio.themeteo.utilClasses.FullSunCalculator
import fr.matthstudio.themeteo.utilClasses.PollenTypeUI
import fr.matthstudio.themeteo.utilClasses.PollenUI
import fr.matthstudio.themeteo.utilClasses.PollutantUI
import java.time.LocalDateTime

/**
 * Activité de prévisualisation des thèmes saisonniers et festifs.
 * Utilise exactement les mêmes composables que [fr.matthstudio.themeteo.forecastMainActivity.ForecastMainActivity]
 * (y compris [HourlyForecastCardContent] qui appelle `GenericGraphGlobal`, `HourlyRainRateRow` et `WeatherIconGraphGlobal`)
 * afin de garantir un rendu strictement identique à l'écran réel.
 *
 * Les thèmes n'altèrent jamais l'arrière-plan météo ni la palette de l'application : ils ajoutent
 * uniquement des éléments décoratifs (guirlande supérieure, bordures et coins de cartes).
 */
class ThemePreviewActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val initialThemeName = intent.getStringExtra(EXTRA_THEME)
        val initialTheme = SeasonalTheme.entries.find { it.name == initialThemeName }
            ?: SeasonalTheme.CHRISTMAS

        setContent {
            ThemePreviewScreen(
                initialTheme = initialTheme,
                onBack = { finish() }
            )
        }
    }

    companion object {
        const val EXTRA_THEME = "SEASONAL_THEME"
    }
}

@Composable
private fun ThemePreviewScreen(
    initialTheme: SeasonalTheme,
    onBack: () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    var selectedTheme by remember { mutableStateOf(initialTheme) }
    // Météo fixe volontairement : changer de fête ne modifie jamais le fond météo ni les couleurs
    val previewWeather = SimpleWeatherWord.PARTLY_CLOUDY
    var isNight by remember { mutableStateOf(false) }
    var isDarkTheme by remember { mutableStateOf(systemDark) }
    var showControls by remember { mutableStateOf(true) }

    val wmoCode = remember(previewWeather) { weatherWordToPreviewWmo(previewWeather) }

    val sampleUserSettings = remember {
        UserSettings(
            roundToInt = true,
            defaultLocation = LocationIdentifier.CurrentUserLocation,
            defaultScreen = DefaultScreen.FORECAST_MAIN,
            enableAnimatedIcons = true,
            temperatureUnit = TemperatureUnit.CELSIUS,
            windUnit = WindUnit.KPH,
            firebaseConsent = "PENDING",
            gcuAccepted = false,
            lastGcuUpdate = null,
            lastPrivacyPolicyUpdate = null,
            hasOpenedAppOnce = false,
            useEurAqi = true,
            backgroundLocationAsked = false,
            themeMode = ThemeMode.WEATHER,
            enableRainNotifications = true,
            enableVigilanceNotifications = true,
            enableDurationExtension = false,
            expertMode = false
        )
    }

    val sampleHourlyForecast = remember {
        buildSampleHourlyForecast()
    }
    val previewCurrentTemp = remember(sampleHourlyForecast) {
        sampleHourlyForecast.data.firstOrNull()?.temperature ?: 14f
    }
    val previewMinTemp = remember(sampleHourlyForecast) {
        sampleHourlyForecast.data.minOfOrNull { it.temperature } ?: 9f
    }
    val previewMaxTemp = remember(sampleHourlyForecast) {
        sampleHourlyForecast.data.maxOfOrNull { it.temperature } ?: 16f
    }

    val sunData = remember {
        FullSunCalculator(48.8566, 2.3522).getCompleteSunData()
    }
    val todaySun = sunData.dailyData.getOrNull(1)
    val sunriseLabel = stringResource(R.string.sunrise)
    val sunsetLabel = stringResource(R.string.sunset)
    val todayLabel = stringResource(R.string.today)
    val tomorrowLabel = stringResource(R.string.tomorrow)

    val sampleAirQuality = remember {
        AirQualityUI(
            value = 28,
            label = "Bonne",
            color = Color(0xFF50CCAA),
            recommendation = "Conditions idéales pour les activités en extérieur.",
            pollutants = listOf(
                PollutantUI("PM2.5", "8.4 µg/m³", "pm25", Color(0xFF50F0E6)),
                PollutantUI("NO2", "18 µg/m³", "no2", Color(0xFF50F0E6))
            ),
            healthAdvice = emptyList(),
            minAqi = 20,
            maxAqi = 36,
            avgAqi = 28
        )
    }

    val samplePollen = remember {
        PollenUI(
            grass = PollenTypeUI(level = 1, color = Color(0xFF66BB6A), label = "Faible"),
            tree = PollenTypeUI(level = 2, color = Color(0xFFFFCA28), label = "Modéré"),
            weed = PollenTypeUI(level = 0, color = Color(0xFF4CAF50), label = "Nul"),
            riskLevel = 2,
            riskLabel = "Modéré",
            color = Color(0xFFFFCA28)
        )
    }

    TheMeteoTheme(
        themeMode = ThemeMode.WEATHER,
        currentWmoCode = wmoCode,
        isNight = isNight,
        darkTheme = isDarkTheme,
        seasonalTheme = selectedTheme
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Fond météo RÉEL, strictement inchangé quel que soit le thème festif
                BlurredBackground(state = previewWeather, isNight = isNight)

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.05f))
                )

                TheMeteoBlurHost {
                    Box(modifier = Modifier.fillMaxSize()) {

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = 40.dp,
                        start = 16.dp,
                        end = 16.dp,
                        bottom = if (showControls) 190.dp else 32.dp
                    ),
                    verticalArrangement = Arrangement.Top
                ) {
                    // Barre supérieure identique à ForecastMainActivity + boutons retour/masquer
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilledIconButton(
                                onClick = onBack,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledIconButton(
                                    onClick = { showControls = !showControls },
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                ) {
                                    Icon(
                                        imageVector = if (showControls) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = "Afficher/Masquer les contrôles"
                                    )
                                }
                                FilledIconButton(
                                    onClick = {},
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                ) {
                                    Icon(Icons.Rounded.Settings, contentDescription = "Paramètres")
                                }
                            }
                        }
                    }

                    // En-tête météo principal RÉEL (extrait de ForecastMainActivity)
                    item {
                        WeatherHeroSection(
                            cityName = "Paris",
                            isGps = true,
                            showLocationHeader = true,
                            onLocationClick = {},
                            weatherWord = previewWeather,
                            isNight = isNight,
                            animateIcon = true,
                            temperatureCelsius = previewCurrentTemp,
                            minTempCelsius = previewMinTemp,
                            maxTempCelsius = previewMaxTemp,
                            description = weatherWordDescription(previewWeather),
                            temperatureUnit = TemperatureUnit.CELSIUS,
                            roundToInt = true
                        )
                    }

                    // VRAIE carte prévisions horaires (appelle GenericGraphGlobal, HourlyRainRateRow et WeatherIconGraphGlobal)
                    item {
                        HourlyForecastCardContent(
                            hourlyForecast = sampleHourlyForecast,
                            userSettings = sampleUserSettings,
                            isBatterySaverActive = false,
                            onCardClick = {}
                        )
                    }

                    // Vraie carte Soleil de ActivityMainElements
                    item {
                        if (todaySun != null) {
                            val event1 = NextSunEvent(
                                type = if (isNight) sunriseLabel else sunsetLabel,
                                dateTime = if (isNight) sunData.dailyData.getOrNull(2)?.sunrise ?: todaySun.sunrise else todaySun.sunset,
                                dayLabel = if (isNight) tomorrowLabel else todayLabel
                            )
                            val event2 = NextSunEvent(
                                type = if (isNight) sunsetLabel else sunriseLabel,
                                dateTime = if (isNight) sunData.dailyData.getOrNull(2)?.sunset ?: todaySun.sunset else sunData.dailyData.getOrNull(2)?.sunrise ?: todaySun.sunrise,
                                dayLabel = tomorrowLabel
                            )
                            SunriseSunsetCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 16.dp),
                                event1 = event1,
                                event2 = event2,
                                text = "Paris",
                                sunData = sunData,
                                onClick = {}
                            )
                        }
                    }

                    // Vraie carte Qualité de l'Air de ActivityMainElements
                    item {
                        AirQualityCard(
                            data = sampleAirQuality,
                            onClick = {}
                        )
                    }

                    // Vraie carte Pollen de ActivityMainElements
                    item {
                        PollenCard(
                            data = samplePollen,
                            onClick = {}
                        )
                    }
                }

                // Guirlande / décoration festive supérieure toujours au-dessus du contenu
                SeasonalTopGarland(
                    seasonalTheme = selectedTheme,
                    animate = true,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .zIndex(10f)
                )

                // Barre flottante de sélection des thèmes (repliable pour les captures d'écran)
                AnimatedVisibility(
                    visible = showControls,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .zIndex(3f)
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        tonalElevation = 12.dp,
                        shadowElevation = 12.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = selectedTheme.displayName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = selectedTheme.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        modifier = Modifier.clickable { isNight = !isNight }
                                    ) {
                                        Icon(
                                            imageVector = if (isNight) Icons.Rounded.NightsStay else Icons.Rounded.WbSunny,
                                            contentDescription = "Jour/Nuit",
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(8.dp)
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        modifier = Modifier.clickable { isDarkTheme = !isDarkTheme }
                                    ) {
                                        Icon(
                                            imageVector = if (isDarkTheme) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                                            contentDescription = "Clair/Sombre",
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(8.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SeasonalTheme.entries.forEach { theme ->
                                    FilterChip(
                                        selected = selectedTheme == theme,
                                        onClick = { selectedTheme = theme },
                                        label = { Text(theme.displayName) }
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
    }
}

private fun buildSampleHourlyForecast(): WeatherDataState.SuccessShortTermHourly {
    val startTime = LocalDateTime.now().withMinute(0).withSecond(0).withNano(0)
    val temps = listOf(
        14f, 15f, 16f, 16f, 15f, 14f, 13f, 12f, 11f, 11f, 10f, 10f,
        9f, 9f, 9f, 10f, 10f, 11f, 12f, 13f, 14f, 15f, 15f, 14f
    )
    val wmoCodes = listOf(
        2, 2, 1, 1, 2, 2, 3, 3, 2, 2, 1, 1,
        2, 2, 2, 3, 2, 2, 1, 1, 2, 2, 1, 2
    )
    val steps = temps.indices.map { i ->
        val temp = temps[i]
        ShortTermStepUI(
            time = startTime.plusHours(i.toLong()),
            wmoCode = wmoCodes[i],
            temperature = temp,
            apparentTemperature = temp - 1f,
            pressure = 1016f + (i % 4),
            windSpeed = 12f + (i % 5) * 2f,
            windDirection = 220f,
            windGust = 22f + (i % 6) * 2f,
            precipitation = 0f,
            snowfall = 0f,
            precipitationQ90 = 0f,
            precipitationCond = 0f,
            precipitationProbability = 10,
            thunderstormProbability = 0,
            humidity = 62 + (i % 15),
            cloudCoverLow = 20,
            cloudCoverMid = 30,
            cloudCoverHigh = 15,
            cloudCoverTotal = 45
        )
    }
    return WeatherDataState.SuccessShortTermHourly(steps)
}

@Composable
private fun weatherWordDescription(word: SimpleWeatherWord): String {
    return when (word) {
        SimpleWeatherWord.STORMY -> stringResource(R.string.stormy)
        SimpleWeatherWord.STORMY_HAIL -> "Orage avec Grêle"
        SimpleWeatherWord.EXTREME_STORMY -> "Orage Fort"
        SimpleWeatherWord.EXTREME_STORMY_HAIL -> "Orage Fort avec Grêle"
        SimpleWeatherWord.HAIL -> stringResource(R.string.hail)
        SimpleWeatherWord.SNOWY1, SimpleWeatherWord.SNOWY2 -> stringResource(R.string.light_snow)
        SimpleWeatherWord.SNOWY3 -> stringResource(R.string.heavy_snow)
        SimpleWeatherWord.SNOWY_MIX -> stringResource(R.string.mixed_rain_snow)
        SimpleWeatherWord.RAINY1,
        SimpleWeatherWord.RAINY2,
        SimpleWeatherWord.RAIN_SHOWER,
        SimpleWeatherWord.RAIN_SHOWER1,
        SimpleWeatherWord.RAIN_SHOWER2 -> stringResource(R.string.rainy)
        SimpleWeatherWord.DRIZZLY -> stringResource(R.string.drizzle)
        SimpleWeatherWord.MIST -> stringResource(R.string.haze)
        SimpleWeatherWord.FREEZING_FOG -> stringResource(R.string.freezing_fog)
        SimpleWeatherWord.FOGGY -> stringResource(R.string.foggy)
        SimpleWeatherWord.CLOUDY -> stringResource(R.string.cloudy)
        SimpleWeatherWord.VEILED -> stringResource(R.string.sky_veiled)
        SimpleWeatherWord.PARTLY_CLOUDY -> stringResource(R.string.sunny_cloudy)
        SimpleWeatherWord.MOSTLY_CLEAR -> stringResource(R.string.mostly_cloudy)
        SimpleWeatherWord.SUNNY -> stringResource(R.string.clear)
    }
}

private fun weatherWordToPreviewWmo(word: SimpleWeatherWord): Int {
    return when (word) {
        SimpleWeatherWord.SUNNY -> 0
        SimpleWeatherWord.MOSTLY_CLEAR -> 1
        SimpleWeatherWord.VEILED -> 4
        SimpleWeatherWord.PARTLY_CLOUDY -> 2
        SimpleWeatherWord.CLOUDY -> 3
        SimpleWeatherWord.FOGGY, SimpleWeatherWord.MIST -> 45
        SimpleWeatherWord.FREEZING_FOG -> 48
        SimpleWeatherWord.DRIZZLY -> 53
        SimpleWeatherWord.RAINY1, SimpleWeatherWord.RAIN_SHOWER, SimpleWeatherWord.RAIN_SHOWER1 -> 61
        SimpleWeatherWord.RAINY2, SimpleWeatherWord.RAIN_SHOWER2 -> 65
        SimpleWeatherWord.SNOWY_MIX -> 68
        SimpleWeatherWord.SNOWY1 -> 71
        SimpleWeatherWord.SNOWY2 -> 73
        SimpleWeatherWord.SNOWY3 -> 75
        SimpleWeatherWord.HAIL -> 77
        SimpleWeatherWord.STORMY, SimpleWeatherWord.STORMY_HAIL -> 95
        SimpleWeatherWord.EXTREME_STORMY, SimpleWeatherWord.EXTREME_STORMY_HAIL -> 99
    }
}
