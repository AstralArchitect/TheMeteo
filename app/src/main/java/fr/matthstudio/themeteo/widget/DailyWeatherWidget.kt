/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.widget

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import fr.matthstudio.themeteo.AppStateManager
import fr.matthstudio.themeteo.LocationIdentifier
import fr.matthstudio.themeteo.R
import fr.matthstudio.themeteo.TheMeteo
import fr.matthstudio.themeteo.WeatherDataState
import fr.matthstudio.themeteo.data.DailyForecastUI
import fr.matthstudio.themeteo.data.TemperatureUnit
import fr.matthstudio.themeteo.data.WindUnit
import fr.matthstudio.themeteo.forecastMainActivity.SimpleWeatherWord
import fr.matthstudio.themeteo.forecastMainActivity.weatherCodeToSimpleWord
import fr.matthstudio.themeteo.ui.confidenceScoreColor
import fr.matthstudio.themeteo.utilClasses.UnitConverter
import fr.matthstudio.themeteo.utilClasses.toDailyPrecipString
import fr.matthstudio.themeteo.utilsActivities.LauncherActivity
import fr.matthstudio.themeteo.widget.WidgetUtils.withAlpha
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JavaTextStyle
import java.util.Locale

class DailyWeatherWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        Log.d("DailyWeatherWidget", "provideGlance started for glanceId: $id")
        val app = context.applicationContext as TheMeteo
        val prefs = getAppWidgetState(context, PreferencesGlanceStateDefinition, id)

        val savedDefault = try {
            app.container.userSettingsRepository.defaultLocation.first() ?: LocationIdentifier.CurrentUserLocation
        } catch (e: Exception) {
            LocationIdentifier.CurrentUserLocation
        }

        val fallbackTempUnit = try {
            app.container.userSettingsRepository.temperatureUnit.first()
        } catch (e: Exception) {
            TemperatureUnit.CELSIUS
        }

        val fallbackWindUnit = try {
            app.container.userSettingsRepository.windUnit.first()
        } catch (e: Exception) {
            WindUnit.KPH
        }

        val fallbackRoundToInt = try {
            app.container.userSettingsRepository.roundToInt.first()
        } catch (e: Exception) {
            true
        }

        val locJson = prefs[WidgetUtils.KEY_LOCATION]
        val selectedLocation = if (locJson != null) {
            WidgetUtils.deserializeLocation(locJson) ?: savedDefault
        } else {
            savedDefault
        }

        Log.d("DailyWeatherWidget", "glanceId: $id -> selectedLocation: $selectedLocation")

        val manager = WidgetCacheManager(context)
        val data = manager.refreshIfNeeded(selectedLocation)
        val zoneId = data?.timezone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()

        Log.d("DailyWeatherWidget", "glanceId: $id -> data result: daily=${data?.daily?.size}")

        // Pre-decode & deduplicate shared bitmaps once outside provideContent (for SizeMode.Exact & LazyColumn memory safety)
        val distinctWords = data?.daily
            ?.map { weatherCodeToSimpleWord(it.wmoCode) ?: SimpleWeatherWord.SUNNY }
            ?.distinct()
            ?: emptyList()
        val iconProviders: Map<SimpleWeatherWord, ImageProvider> = distinctWords.associateWith { word ->
            WidgetUtils.getIconImageProvider(
                context = context,
                word = word,
                isNight = false,
                sizePx = 96
            )
        }
        val rainIconProvider = WidgetUtils.getRainIconProvider(sizePx = 48)
        val windIconProvider = WidgetUtils.getWindIconProvider(sizePx = 48)

        provideContent {
            val currentPrefs = currentState<Preferences>()

            val dailyState = if (data?.daily != null) WeatherDataState.SuccessDaily(data.daily)
            else WeatherDataState.Error("No data")

            val currentCityNameState by AppStateManager.currentCityName.collectAsState(initial = null)
            val cityName = data?.cityName ?: if (selectedLocation is LocationIdentifier.CurrentUserLocation) currentCityNameState else null
            val locationName = when (selectedLocation) {
                is LocationIdentifier.CurrentUserLocation -> {
                    if (!cityName.isNullOrBlank()) "$cityName • GPS"
                    else "${context.getString(R.string.current_location)} - GPS"
                }
                is LocationIdentifier.Saved -> selectedLocation.location.name
            }

            val colorTheme = currentPrefs[WidgetUtils.KEY_COLOR_THEME] ?: WidgetUtils.THEME_SYSTEM
            val transparency = currentPrefs[WidgetUtils.KEY_TRANSPARENCY] ?: 0

            val userSettings by AppStateManager.userSettings.collectAsState()
            val tempUnit = userSettings?.temperatureUnit ?: fallbackTempUnit
            val windUnit = userSettings?.windUnit ?: fallbackWindUnit
            val roundToInt = userSettings?.roundToInt ?: fallbackRoundToInt

            GlanceTheme {
                DailyWidgetContent(
                    state = dailyState,
                    tempUnit = tempUnit,
                    windUnit = windUnit,
                    roundToInt = roundToInt,
                    locationName = locationName,
                    selectedLocation = selectedLocation,
                    transparency = transparency,
                    theme = colorTheme,
                    iconProviders = iconProviders,
                    rainIconProvider = rainIconProvider,
                    windIconProvider = windIconProvider,
                    zoneId = zoneId
                )
            }
        }
    }

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val today = LocalDate.now()
        val sampleDays = listOf(
            DailyForecastUI(today, 0, 15f, 24f, 0f, 5, 3.3f, 5f, 180f, "", ""),
            DailyForecastUI(today.plusDays(1), 2, 14f, 22f, 0f, 45, 4.2f, 6f, 200f, "", "", confidenceScore = 5),
            DailyForecastUI(today.plusDays(2), 61, 12f, 19f, 3.2f, 80, 5.5f, 8f, 220f, "", "", confidenceScore = 3),
            DailyForecastUI(today.plusDays(3), 3, 13f, 20f, 0f, 15, 2.8f, 4f, 190f, "", "", confidenceScore = 4),
            DailyForecastUI(today.plusDays(4), 1, 15f, 23f, 0f, 10, 3.1f, 5f, 170f, "", "", confidenceScore = 2)
        )
        val distinctWords = sampleDays
            .map { weatherCodeToSimpleWord(it.wmoCode) ?: SimpleWeatherWord.SUNNY }
            .distinct()
        val iconProviders = distinctWords.associateWith { word ->
            WidgetUtils.getIconImageProvider(
                context = context,
                word = word,
                isNight = false,
                sizePx = 96
            )
        }
        val rainIconProvider = WidgetUtils.getRainIconProvider(sizePx = 48)
        val windIconProvider = WidgetUtils.getWindIconProvider(sizePx = 48)

        provideContent {
            GlanceTheme {
                DailyWidgetContent(
                    state = WeatherDataState.SuccessDaily(sampleDays),
                    tempUnit = TemperatureUnit.CELSIUS,
                    windUnit = WindUnit.KPH,
                    roundToInt = true,
                    locationName = "Paris",
                    selectedLocation = LocationIdentifier.CurrentUserLocation,
                    transparency = 0,
                    theme = WidgetUtils.THEME_SYSTEM,
                    iconProviders = iconProviders,
                    rainIconProvider = rainIconProvider,
                    windIconProvider = windIconProvider,
                    zoneId = ZoneId.systemDefault()
                )
            }
        }
    }

    @SuppressLint("RestrictedApi")
    @androidx.compose.runtime.Composable
    internal fun DailyWidgetContent(
        state: WeatherDataState,
        tempUnit: TemperatureUnit,
        windUnit: WindUnit,
        roundToInt: Boolean,
        locationName: String,
        selectedLocation: LocationIdentifier,
        transparency: Int,
        theme: String,
        iconProviders: Map<SimpleWeatherWord, ImageProvider>,
        rainIconProvider: ImageProvider,
        windIconProvider: ImageProvider,
        zoneId: ZoneId = ZoneId.systemDefault()
    ) {
        val context = LocalContext.current
        val size = LocalSize.current
        val alpha = (100 - transparency) / 100f

        val isCompactWidth = size.width < 220.dp
        val isWide = size.width >= 300.dp

        val baseTextSize = (size.width.value / 18f).coerceIn(11f, 15f).sp
        val smallTextSize = (baseTextSize.value - 2f).coerceIn(9f, 12f).sp
        val tempTextSize = (baseTextSize.value + 1f).coerceIn(12f, 16f).sp

        val backgroundProvider = when (theme) {
            WidgetUtils.THEME_BLUE -> ColorProvider(Color(0xFFE3F2FD).copy(alpha = alpha))
            WidgetUtils.THEME_GREEN -> ColorProvider(Color(0xFFE8F5E9).copy(alpha = alpha))
            WidgetUtils.THEME_WARM -> ColorProvider(Color(0xFFFFF3E0).copy(alpha = alpha))
            WidgetUtils.THEME_DARK -> ColorProvider(Color(0xFF1C1B1F).copy(alpha = alpha))
            WidgetUtils.THEME_LIGHT -> ColorProvider(Color(0xFFF9FAEF).copy(alpha = alpha))
            WidgetUtils.THEME_SYSTEM -> GlanceTheme.colors.widgetBackground.withAlpha(context, alpha)
            WidgetUtils.THEME_SYSTEM_INVERTED -> GlanceTheme.colors.onSurface.withAlpha(context, alpha)
            else -> GlanceTheme.colors.widgetBackground.withAlpha(context, alpha)
        }

        val textColorProvider = when (theme) {
            WidgetUtils.THEME_DARK -> ColorProvider(Color.White)
            WidgetUtils.THEME_LIGHT -> ColorProvider(Color.Black)
            WidgetUtils.THEME_BLUE, WidgetUtils.THEME_GREEN, WidgetUtils.THEME_WARM ->
                ColorProvider(if (transparency < 50) Color.Black else Color.White)
            WidgetUtils.THEME_SYSTEM_INVERTED -> if (transparency > 75) GlanceTheme.colors.onSurface else GlanceTheme.colors.surface
            else -> if (transparency < 75) GlanceTheme.colors.onSurface else GlanceTheme.colors.surface
        }

        val textColorVariantProvider = when (theme) {
            WidgetUtils.THEME_DARK -> ColorProvider(Color(0xFFCAC4D0))
            WidgetUtils.THEME_LIGHT -> ColorProvider(Color(0xFF49454F))
            WidgetUtils.THEME_BLUE, WidgetUtils.THEME_GREEN, WidgetUtils.THEME_WARM ->
                ColorProvider(if (transparency < 50) Color(0xFF3F4948) else Color(0xFFE6E1E5))
            WidgetUtils.THEME_SYSTEM_INVERTED -> if (transparency > 75) GlanceTheme.colors.onSurfaceVariant else GlanceTheme.colors.surfaceVariant
            else -> if (transparency < 75) GlanceTheme.colors.onSurfaceVariant else GlanceTheme.colors.surfaceVariant
        }

        val rainTintProvider = when (theme) {
            WidgetUtils.THEME_DARK -> ColorProvider(Color(0xFF64B5F6))
            WidgetUtils.THEME_LIGHT -> ColorProvider(Color(0xFF1976D2))
            WidgetUtils.THEME_BLUE, WidgetUtils.THEME_GREEN, WidgetUtils.THEME_WARM ->
                ColorProvider(if (transparency < 50) Color(0xFF1976D2) else Color(0xFF64B5F6))
            WidgetUtils.THEME_SYSTEM_INVERTED ->
                if (transparency > 75) androidx.glance.color.ColorProvider(Color(0xFF1976D2), Color(0xFF64B5F6))
                else ColorProvider(Color(0xFF64B5F6))
            else ->
                if (transparency < 75) androidx.glance.color.ColorProvider(Color(0xFF1976D2), Color(0xFF64B5F6))
                else ColorProvider(Color(0xFF64B5F6))
        }

        val maxTempColorProvider = when (theme) {
            WidgetUtils.THEME_DARK -> ColorProvider(Color(0xFFEF5350))
            WidgetUtils.THEME_LIGHT -> ColorProvider(Color(0xFFD32F2F))
            WidgetUtils.THEME_BLUE, WidgetUtils.THEME_GREEN, WidgetUtils.THEME_WARM ->
                ColorProvider(if (transparency < 50) Color(0xFFD32F2F) else Color(0xFFEF5350))
            WidgetUtils.THEME_SYSTEM_INVERTED ->
                if (transparency > 75) androidx.glance.color.ColorProvider(Color(0xFFD32F2F), Color(0xFFEF5350))
                else androidx.glance.color.ColorProvider(Color(0xFFEF5350), Color(0xFFD32F2F))
            else ->
                if (transparency < 75) androidx.glance.color.ColorProvider(Color(0xFFD32F2F), Color(0xFFEF5350))
                else ColorProvider(Color(0xFFEF5350))
        }

        val minTempColorProvider = when (theme) {
            WidgetUtils.THEME_DARK -> ColorProvider(Color(0xFF64B5F6))
            WidgetUtils.THEME_LIGHT -> ColorProvider(Color(0xFF1976D2))
            WidgetUtils.THEME_BLUE, WidgetUtils.THEME_GREEN, WidgetUtils.THEME_WARM ->
                ColorProvider(if (transparency < 50) Color(0xFF1976D2) else Color(0xFF64B5F6))
            WidgetUtils.THEME_SYSTEM_INVERTED ->
                if (transparency > 75) androidx.glance.color.ColorProvider(Color(0xFF1976D2), Color(0xFF64B5F6))
                else androidx.glance.color.ColorProvider(Color(0xFF64B5F6), Color(0xFF1976D2))
            else ->
                if (transparency < 75) androidx.glance.color.ColorProvider(Color(0xFF1976D2), Color(0xFF64B5F6))
                else ColorProvider(Color(0xFF64B5F6))
        }

        val cardAlpha = (0.18f + 0.82f * alpha).coerceIn(0.18f, 1f)
        val cardBackgroundProvider: ColorProvider = when (theme) {
            WidgetUtils.THEME_DARK -> ColorProvider(Color(0xFF2B2930).copy(alpha = cardAlpha))
            WidgetUtils.THEME_LIGHT -> ColorProvider(Color.White.copy(alpha = cardAlpha))
            WidgetUtils.THEME_BLUE, WidgetUtils.THEME_GREEN, WidgetUtils.THEME_WARM -> {
                if (transparency < 50) ColorProvider(Color.White.copy(alpha = (0.72f * cardAlpha).coerceAtLeast(0.45f)))
                else ColorProvider(Color.Black.copy(alpha = 0.28f))
            }
            WidgetUtils.THEME_SYSTEM_INVERTED -> {
                if (transparency > 75) GlanceTheme.colors.surface.withAlpha(context, 0.35f)
                else GlanceTheme.colors.surface.withAlpha(context, (0.14f * cardAlpha).coerceAtLeast(0.12f))
            }
            else -> {
                if (transparency < 75) GlanceTheme.colors.secondaryContainer.withAlpha(context, (0.65f * cardAlpha).coerceAtLeast(0.35f))
                else ColorProvider(Color.Black.copy(alpha = 0.24f))
            }
        }

        val openAppAction = actionStartActivity<LauncherActivity>(
            actionParametersOf(
                ActionParameters.Key<String>("LOCATION") to WidgetUtils.serializeLocation(selectedLocation)
            )
        )

        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .cornerRadius(16.dp)
                .background(backgroundProvider)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = GlanceModifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        .clickable(openAppAction),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(modifier = GlanceModifier.width(24.dp))
                    Text(
                        text = locationName,
                        style = TextStyle(
                            color = textColorProvider,
                            fontSize = smallTextSize,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        ),
                        maxLines = 1,
                        modifier = GlanceModifier.defaultWeight()
                    )
                    Spacer(modifier = GlanceModifier.width(4.dp))
                    Image(
                        provider = ImageProvider(R.drawable.ic_refresh),
                        contentDescription = "Refresh",
                        modifier = GlanceModifier
                            .size(20.dp)
                            .clickable(actionRunCallback<RefreshWidgetAction>()),
                        colorFilter = ColorFilter.tint(textColorVariantProvider)
                    )
                }

                Spacer(modifier = GlanceModifier.height(6.dp))

                Box(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .defaultWeight()
                        .cornerRadius(12.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    when (state) {
                        is WeatherDataState.Loading -> {
                            Box(
                                modifier = GlanceModifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(text = "...", style = TextStyle(color = textColorProvider))
                            }
                        }
                        is WeatherDataState.SuccessDaily -> {
                            val today = LocalDate.now(zoneId)
                            val upcomingDays = state.data.filter { !it.date.isBefore(today) }
                            val lastDate = upcomingDays.lastOrNull()?.date
                            val maxOfAll = upcomingDays.maxOfOrNull { it.maxTemperature } ?: Float.MAX_VALUE
                            val minOfAll = upcomingDays.minOfOrNull { it.minTemperature } ?: -Float.MAX_VALUE

                            if (upcomingDays.isEmpty()) {
                                Box(
                                    modifier = GlanceModifier.fillMaxSize().clickable(openAppAction),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "—",
                                        style = TextStyle(color = textColorVariantProvider, fontSize = baseTextSize)
                                    )
                                }
                            } else {
                                LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
                                    items(
                                        items = upcomingDays,
                                        itemId = { day -> day.date.toEpochDay() }
                                    ) { day ->
                                        Column(modifier = GlanceModifier.fillMaxWidth()) {
                                            DailyDayCard(
                                                day = day,
                                                today = today,
                                                tempUnit = tempUnit,
                                                windUnit = windUnit,
                                                roundToInt = roundToInt,
                                                isCompactWidth = isCompactWidth,
                                                isWide = isWide,
                                                baseTextSize = baseTextSize,
                                                smallTextSize = smallTextSize,
                                                tempTextSize = tempTextSize,
                                                cardBackgroundColor = cardBackgroundProvider,
                                                textColor = textColorProvider,
                                                textColorVariant = textColorVariantProvider,
                                                rainTint = rainTintProvider,
                                                maxTempColor = if (day.maxTemperature >= maxOfAll) maxTempColorProvider else textColorProvider,
                                                minTempColor = if (day.minTemperature <= minOfAll) minTempColorProvider else textColorVariantProvider,
                                                iconProvider = iconProviders[weatherCodeToSimpleWord(day.wmoCode) ?: SimpleWeatherWord.SUNNY],
                                                rainIconProvider = rainIconProvider,
                                                windIconProvider = windIconProvider,
                                                selectedLocation = selectedLocation,
                                                theme = theme,
                                                transparency = transparency
                                            )
                                            if (day.date != lastDate) {
                                                Spacer(modifier = GlanceModifier.height(6.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        else -> {
                            Box(
                                modifier = GlanceModifier
                                    .fillMaxSize()
                                    .clickable(actionRunCallback<RefreshWidgetAction>()),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Error",
                                    style = TextStyle(color = GlanceTheme.colors.error, fontSize = baseTextSize)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    internal fun DailyDayCard(
        day: DailyForecastUI,
        today: LocalDate,
        tempUnit: TemperatureUnit,
        windUnit: WindUnit,
        roundToInt: Boolean,
        isCompactWidth: Boolean,
        isWide: Boolean,
        baseTextSize: TextUnit,
        smallTextSize: TextUnit,
        tempTextSize: TextUnit,
        cardBackgroundColor: ColorProvider,
        textColor: ColorProvider,
        textColorVariant: ColorProvider,
        rainTint: ColorProvider,
        maxTempColor: ColorProvider,
        minTempColor: ColorProvider,
        iconProvider: ImageProvider?,
        rainIconProvider: ImageProvider,
        windIconProvider: ImageProvider,
        selectedLocation: LocationIdentifier,
        theme: String,
        transparency: Int
    ) {
        val context = LocalContext.current
        val locale = remember { Locale.getDefault() }
        val dateFormatter = remember(locale, isCompactWidth) {
            DateTimeFormatter.ofPattern(if (isCompactWidth) "dd/MM" else "d MMM", locale)
        }

        val dayName = if (day.date == today) {
            context.getString(R.string.today)
        } else {
            val style = if (isWide) JavaTextStyle.FULL else JavaTextStyle.SHORT
            day.date.dayOfWeek.getDisplayName(style, locale).replaceFirstChar { it.uppercase(locale) }
        }
        val dateText = day.date.format(dateFormatter)

        val maxTemp = UnitConverter.formatCompactTemperature(day.maxTemperature, tempUnit, roundToInt = true) // Toujours arrondi ici
        val minTemp = UnitConverter.formatCompactTemperature(day.minTemperature, tempUnit, roundToInt = true)

        val hasRain = day.precipitationSum >= 0.1f || day.precipitationProbability >= 20
        val rainText = if (day.precipitationSum >= 0.1f) {
            "${day.precipitationSum.toDailyPrecipString()} mm"
        } else {
            "${day.precipitationProbability}%"
        }
        val windText = UnitConverter.formatWind(day.maxWindSpeed, windUnit, roundToInt = roundToInt)
        val confidenceText = day.confidenceScore?.let {
            context.getString(R.string.confidence_fraction, it.coerceIn(1, 5))
        }
        val confidenceColors = day.confidenceScore?.let {
            confidenceBadgeColors(score = it, theme = theme, transparency = transparency)
        }
        val confidenceTextSize = (smallTextSize.value - 1f).coerceAtLeast(8.5f).sp

        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .cornerRadius(12.dp)
                .background(cardBackgroundColor)
                .padding(horizontal = 8.dp, vertical = 7.dp)
                .clickable(
                    actionStartActivity<LauncherActivity>(
                        actionParametersOf(
                            ActionParameters.Key<String>("LOCATION") to WidgetUtils.serializeLocation(selectedLocation)
                        )
                    )
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 1. Day name & date (+ confidence badge on normal/wide widths)
            Column(
                modifier = GlanceModifier.width(if (isWide) 84.dp else if (isCompactWidth) 25.dp else 62.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = dayName,
                    style = TextStyle(
                        color = textColor,
                        fontSize = baseTextSize,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                if (isWide && confidenceText != null && confidenceColors != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = dateText,
                            style = TextStyle(
                                color = textColorVariant,
                                fontSize = smallTextSize,
                                fontWeight = FontWeight.Normal
                            ),
                            maxLines = 1
                        )
                        Spacer(modifier = GlanceModifier.width(4.dp))
                        Box(
                            modifier = GlanceModifier
                                .cornerRadius(4.dp)
                                .background(confidenceColors.second)
                                .padding(horizontal = 3.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = confidenceText,
                                style = TextStyle(
                                    color = confidenceColors.first,
                                    fontSize = confidenceTextSize,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1
                            )
                        }
                    }
                } else {
                    Text(
                        text = dateText,
                        style = TextStyle(
                            color = textColorVariant,
                            fontSize = smallTextSize,
                            fontWeight = FontWeight.Normal
                        ),
                        maxLines = 1
                    )
                    if (!isCompactWidth && confidenceText != null && confidenceColors != null) {
                        Spacer(modifier = GlanceModifier.height(2.dp))
                        Box(
                            modifier = GlanceModifier
                                .cornerRadius(4.dp)
                                .background(confidenceColors.second)
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = confidenceText,
                                style = TextStyle(
                                    color = confidenceColors.first,
                                    fontSize = confidenceTextSize,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            //Spacer(modifier = GlanceModifier.width(4.dp))

            // 2. Weather icon
            if (iconProvider != null) {
                Image(
                    provider = iconProvider,
                    contentDescription = null,
                    modifier = GlanceModifier.size(if (isCompactWidth) 35.dp else 45.dp)
                )
            } else {
                Spacer(modifier = GlanceModifier.size(if (isCompactWidth) 26.dp else 30.dp))
            }

            Spacer(modifier = GlanceModifier.width(6.dp))

            // 3. Rain & Wind details
            Column(
                modifier = GlanceModifier.defaultWeight(),
                horizontalAlignment = Alignment.Start
            ) {
                if (hasRain) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            provider = rainIconProvider,
                            contentDescription = null,
                            modifier = GlanceModifier.size(11.dp),
                            colorFilter = ColorFilter.tint(rainTint)
                        )
                        Spacer(modifier = GlanceModifier.width(3.dp))
                        Text(
                            text = rainText,
                            style = TextStyle(
                                color = textColorVariant,
                                fontSize = smallTextSize
                            ),
                            maxLines = 1
                        )
                    }
                }
                if (!isCompactWidth || !hasRain) {
                    if (hasRain) {
                        Spacer(modifier = GlanceModifier.height(2.dp))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            provider = windIconProvider,
                            contentDescription = null,
                            modifier = GlanceModifier.size(11.dp),
                            colorFilter = ColorFilter.tint(textColorVariant)
                        )
                        Spacer(modifier = GlanceModifier.width(3.dp))
                        Text(
                            text = windText,
                            style = TextStyle(
                                color = textColorVariant,
                                fontSize = smallTextSize
                            ),
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = GlanceModifier.width(4.dp))

            // 4. Max / Min temperatures
            if (isCompactWidth) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = maxTemp,
                        style = TextStyle(
                            color = maxTempColor,
                            fontSize = tempTextSize,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    Text(
                        text = minTemp,
                        style = TextStyle(
                            color = minTempColor,
                            fontSize = smallTextSize,
                            fontWeight = FontWeight.Medium
                        ),
                        maxLines = 1
                    )
                    if (confidenceText != null && confidenceColors != null) {
                        Spacer(modifier = GlanceModifier.height(2.dp))
                        Box(
                            modifier = GlanceModifier
                                .cornerRadius(4.dp)
                                .background(confidenceColors.second)
                                .padding(horizontal = 3.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = confidenceText,
                                style = TextStyle(
                                    color = confidenceColors.first,
                                    fontSize = confidenceTextSize,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = maxTemp,
                        style = TextStyle(
                            color = maxTempColor,
                            fontSize = tempTextSize,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    Text(
                        text = " / ",
                        style = TextStyle(
                            color = textColorVariant,
                            fontSize = baseTextSize,
                            fontWeight = FontWeight.Medium
                        ),
                        maxLines = 1
                    )
                    Text(
                        text = minTemp,
                        style = TextStyle(
                            color = minTempColor,
                            fontSize = baseTextSize,
                            fontWeight = FontWeight.Medium
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }

    @SuppressLint("RestrictedApi")
    private fun confidenceBadgeColors(
        score: Int,
        theme: String,
        transparency: Int
    ): Pair<ColorProvider, ColorProvider> {
        val lightText = confidenceScoreColor(score, isDark = false)
        val darkText = confidenceScoreColor(score, isDark = true)
        val lightBg = lightText.copy(alpha = 0.16f)
        val darkBg = darkText.copy(alpha = 0.18f)
        return when (theme) {
            WidgetUtils.THEME_DARK -> ColorProvider(darkText) to ColorProvider(darkBg)
            WidgetUtils.THEME_LIGHT -> ColorProvider(lightText) to ColorProvider(lightBg)
            WidgetUtils.THEME_BLUE, WidgetUtils.THEME_GREEN, WidgetUtils.THEME_WARM -> {
                if (transparency < 50) ColorProvider(lightText) to ColorProvider(lightBg)
                else ColorProvider(darkText) to ColorProvider(darkBg)
            }
            WidgetUtils.THEME_SYSTEM_INVERTED -> {
                if (transparency > 75) {
                    androidx.glance.color.ColorProvider(lightText, darkText) to
                        androidx.glance.color.ColorProvider(lightBg, darkBg)
                } else {
                    androidx.glance.color.ColorProvider(darkText, lightText) to
                        androidx.glance.color.ColorProvider(darkBg, lightBg)
                }
            }
            else -> {
                if (transparency < 75) {
                    androidx.glance.color.ColorProvider(lightText, darkText) to
                        androidx.glance.color.ColorProvider(lightBg, darkBg)
                } else {
                    ColorProvider(darkText) to ColorProvider(darkBg)
                }
            }
        }
    }
}
