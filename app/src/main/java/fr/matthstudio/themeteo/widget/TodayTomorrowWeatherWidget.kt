/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.widget

import android.annotation.SuppressLint
import android.appwidget.AppWidgetManager
import android.content.Context
import android.util.Log
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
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
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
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
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import fr.matthstudio.themeteo.AppStateManager
import fr.matthstudio.themeteo.LocationIdentifier
import fr.matthstudio.themeteo.R
import fr.matthstudio.themeteo.ShortTermStepUI
import fr.matthstudio.themeteo.TheMeteo
import fr.matthstudio.themeteo.data.DailyForecastUI
import fr.matthstudio.themeteo.data.TemperatureUnit
import fr.matthstudio.themeteo.data.WindUnit
import fr.matthstudio.themeteo.forecastMainActivity.SimpleWeatherWord
import fr.matthstudio.themeteo.forecastMainActivity.weatherCodeToSimpleWord
import fr.matthstudio.themeteo.utilClasses.UnitConverter
import fr.matthstudio.themeteo.utilClasses.toDailyPrecipString
import fr.matthstudio.themeteo.utilClasses.toPrecipString
import fr.matthstudio.themeteo.utilsActivities.LauncherActivity
import fr.matthstudio.themeteo.widget.WidgetUtils.withAlpha
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import fr.matthstudio.themeteo.utilClasses.roundToInt

data class DayPeriodSummary(
    val labelResId: Int,
    val hourRangeLabel: String,
    val wmoCode: Int,
    val temperature: Float,
    val precipitationProb: Int,
    val precipitationMm: Float,
    val isNight: Boolean,
    val isActiveNow: Boolean = false,
)

data class DaySummaryBundle(
    val daily: DailyForecastUI?,
    val dateLabel: String,
    val periods: List<DayPeriodSummary>,
)

data class TodayTomorrowBundle(
    val today: DaySummaryBundle,
    val tomorrow: DaySummaryBundle,
)

data class DaySummaryVisualAssets(
    val periodIcons: Map<Pair<SimpleWeatherWord, Boolean>, ImageProvider>,
    val todayDayIcon: ImageProvider?,
    val tomorrowDayIcon: ImageProvider?,
    val rainIcon: ImageProvider,
    val windIcon: ImageProvider,
    val sunIcon: ImageProvider,
)

private data class DaySummaryPalette(
    val rootBg: ColorProvider,
    val todayCardBg: ColorProvider,
    val tomorrowCardBg: ColorProvider,
    val periodBg: ColorProvider,
    val activePeriodBg: ColorProvider,
    val textPrimary: ColorProvider,
    val textSecondary: ColorProvider,
    val rainTint: ColorProvider,
    val maxTempColor: ColorProvider,
    val minTempColor: ColorProvider,
    val sunTint: ColorProvider,
)

class TodayTomorrowWeatherWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        Log.d("TodayTomorrowWidget", "provideGlance started for glanceId: $id")
        val app = context.applicationContext as TheMeteo
        val prefs = getAppWidgetState(context, PreferencesGlanceStateDefinition, id)

        val savedDefault = try {
            app.container.userSettingsRepository.defaultLocation.first() ?: LocationIdentifier.CurrentUserLocation
        } catch (_: Exception) {
            LocationIdentifier.CurrentUserLocation
        }

        val fallbackTempUnit = try {
            app.container.userSettingsRepository.temperatureUnit.first()
        } catch (_: Exception) {
            TemperatureUnit.CELSIUS
        }

        val fallbackWindUnit = try {
            app.container.userSettingsRepository.windUnit.first()
        } catch (_: Exception) {
            WindUnit.KPH
        }

        val fallbackRoundToInt = try {
            app.container.userSettingsRepository.roundToInt.first()
        } catch (_: Exception) {
            true
        }

        val locJson = prefs[WidgetUtils.KEY_LOCATION]
        val selectedLocation = if (locJson != null) {
            WidgetUtils.deserializeLocation(locJson) ?: savedDefault
        } else {
            savedDefault
        }

        val manager = WidgetCacheManager(context)
        val data = manager.refreshIfNeeded(selectedLocation, includeMultiDay = true)
        val zoneId = data?.timezone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()

        val colorTheme = prefs[WidgetUtils.KEY_COLOR_THEME] ?: WidgetUtils.THEME_SYSTEM
        val transparency = prefs[WidgetUtils.KEY_TRANSPARENCY] ?: 0
        val tempUnit = AppStateManager.userSettings.value?.temperatureUnit ?: fallbackTempUnit
        val windUnit = AppStateManager.userSettings.value?.windUnit ?: fallbackWindUnit
        val roundToInt = AppStateManager.userSettings.value?.roundToInt ?: fallbackRoundToInt

        val bundle = buildBundle(data, zoneId)
        val assets = preDecodeVisualAssets(context, bundle)

        provideContent {
            val currentPrefs = currentState<Preferences>()
            val liveTheme = currentPrefs[WidgetUtils.KEY_COLOR_THEME] ?: colorTheme
            val liveTransparency = currentPrefs[WidgetUtils.KEY_TRANSPARENCY] ?: transparency

            val currentCityNameState by AppStateManager.currentCityName.collectAsState(initial = null)
            val cityName = data?.cityName ?: if (selectedLocation is LocationIdentifier.CurrentUserLocation) currentCityNameState else null
            val locationName = when (selectedLocation) {
                is LocationIdentifier.CurrentUserLocation -> {
                    if (!cityName.isNullOrBlank()) "$cityName • GPS"
                    else "${context.getString(R.string.current_location)} • GPS"
                }
                is LocationIdentifier.Saved -> selectedLocation.location.name
            }

            val userSettings by AppStateManager.userSettings.collectAsState()
            val liveTempUnit = userSettings?.temperatureUnit ?: tempUnit
            val liveWindUnit = userSettings?.windUnit ?: windUnit
            val liveRoundToInt = userSettings?.roundToInt ?: roundToInt

            GlanceTheme {
                TodayTomorrowWidgetContent(
                    bundle = bundle,
                    assets = assets,
                    tempUnit = liveTempUnit,
                    windUnit = liveWindUnit,
                    roundToInt = liveRoundToInt,
                    locationName = locationName,
                    selectedLocation = selectedLocation,
                    transparency = liveTransparency,
                    theme = liveTheme,
                )
            }
        }
    }

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val today = LocalDate.now()
        val dayStart = today.atStartOfDay()
        val sampleHourly = (0..47).map { offset ->
            val t = dayStart.plusHours(offset.toLong())
            val h = t.hour
            val isTomorrow = t.toLocalDate().isAfter(today)
            val temp = when {
                isTomorrow && h < 6 -> 9f
                isTomorrow && h < 12 -> 10f
                isTomorrow && h < 18 -> 17f
                isTomorrow -> 12f
                h < 6 -> 11f
                h < 12 -> 14f
                h < 18 -> 22f
                else -> 16f
            }
            val wmo = when {
                isTomorrow && h < 6 -> 3
                isTomorrow && h in 12..17 -> 61
                isTomorrow && h >= 18 -> 3
                isTomorrow -> 2
                h < 6 -> 1
                h in 14..16 -> 80
                h >= 18 -> 1
                else -> 2
            }
            val rainProb = when {
                isTomorrow && h < 6 -> 20
                isTomorrow && h in 12..17 -> 80
                isTomorrow && h >= 18 -> 40
                isTomorrow -> 25
                h < 6 -> 5
                h in 14..16 -> 65
                h >= 18 -> 15
                else -> 10
            }
            val precipMm = when {
                isTomorrow && h in 12..17 -> 0.7f
                isTomorrow && h >= 18 -> 0.1f
                !isTomorrow && h in 14..16 -> 0.6f
                else -> 0f
            }
            ShortTermStepUI(
                time = t,
                wmoCode = wmo,
                temperature = temp,
                apparentTemperature = temp - 1f,
                pressure = 1016f,
                windSpeed = if (isTomorrow) 5.8f else 4.2f,
                windDirection = if (isTomorrow) 240f else 225f,
                windGust = if (isTomorrow) 11.1f else 8.3f,
                precipitation = precipMm,
                snowfall = 0f,
                precipitationProbability = rainProb,
                thunderstormProbability = 0,
                humidity = if (isTomorrow) 78 else 62,
                cloudCoverLow = 25,
                cloudCoverMid = 20,
                cloudCoverHigh = 10,
                cloudCoverTotal = 40,
            )
        }
        val sampleData = WidgetWeatherData(
            hourly = sampleHourly,
            daily = listOf(
                DailyForecastUI(today, 2, 11f, 22f, 1.8f, 65, 4.2f, 9.2f, 225f, "07:55", "17:15"),
                DailyForecastUI(today.plusDays(1), 61, 9f, 17f, 4.8f, 80, 5.8f, 11.1f, 240f, "07:57", "17:14"),
            ),
            lastUpdatedEpochSeconds = 0L,
            locationIdentifier = LocationIdentifier.CurrentUserLocation,
            cityName = "Paris",
        )

        val bundle = buildBundle(sampleData, ZoneId.systemDefault())
        val assets = preDecodeVisualAssets(context, bundle)

        provideContent {
            GlanceTheme {
                TodayTomorrowWidgetContent(
                    bundle = bundle,
                    assets = assets,
                    tempUnit = TemperatureUnit.CELSIUS,
                    windUnit = WindUnit.KPH,
                    roundToInt = true,
                    locationName = "Paris",
                    selectedLocation = LocationIdentifier.CurrentUserLocation,
                    transparency = 0,
                    theme = WidgetUtils.THEME_SYSTEM,
                )
            }
        }
    }

    override fun onCompositionError(
        context: Context,
        glanceId: GlanceId,
        appWidgetId: Int,
        throwable: Throwable
    ) {
        Log.e("TodayTomorrowWidget", "Composition error for widget $appWidgetId", throwable)
        val fallback = RemoteViews(context.packageName, R.layout.widget_loading_layout)
        AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, fallback)
    }

    private fun buildBundle(data: WidgetWeatherData?, zoneId: ZoneId = ZoneId.systemDefault()): TodayTomorrowBundle {
        val today = LocalDate.now(zoneId)
        val tomorrow = today.plusDays(1)
        val nowHour = LocalDateTime.now(zoneId).hour
        val locale = Locale.getDefault()
        val dateFmt = DateTimeFormatter.ofPattern("EEE d", locale)

        val hourly = data?.hourly.orEmpty()
        val todayHourly = hourly.filter { it.time.toLocalDate() == today }
        val tomorrowHourly = hourly.filter { it.time.toLocalDate() == tomorrow }

        val todayDaily = data?.daily?.firstOrNull { it.date == today } ?: data?.daily?.firstOrNull()
        val tomorrowDaily = data?.daily?.firstOrNull { it.date == tomorrow }
            ?: data?.daily?.getOrNull(1)

        val todayPeriods = buildDayPeriods(
            dayHourly = todayHourly,
            activeHour = nowHour,
        )
        val tomorrowPeriods = buildDayPeriods(
            dayHourly = tomorrowHourly,
            activeHour = null,
        )

        val tomorrowDateLabel = tomorrowDaily?.date
            ?.format(dateFmt)
            ?.replaceFirstChar { it.uppercase(locale) }
            .orEmpty()

        return TodayTomorrowBundle(
            today = DaySummaryBundle(
                daily = todayDaily,
                dateLabel = "",
                periods = todayPeriods,
            ),
            tomorrow = DaySummaryBundle(
                daily = tomorrowDaily,
                dateLabel = tomorrowDateLabel,
                periods = tomorrowPeriods,
            ),
        )
    }

    private fun buildDayPeriods(
        dayHourly: List<ShortTermStepUI>,
        activeHour: Int?,
    ): List<DayPeriodSummary> {
        if (dayHourly.isEmpty()) return emptyList()

        data class PeriodSpec(
            val labelResId: Int,
            val hourRangeLabel: String,
            val hourRange: IntRange,
            val anchorHour: Int,
            val useMaxTemp: Boolean,
            val isNight: Boolean,
            val activeRange: IntRange,
        )

        val specs = listOf(
            PeriodSpec(R.string.period_night, "00h–06h", 0..5, 0, useMaxTemp = false, isNight = true, activeRange = 0..5),
            PeriodSpec(R.string.period_morning, "06h–12h", 6..11, 9, useMaxTemp = false, isNight = false, activeRange = 6..11),
            PeriodSpec(R.string.period_afternoon_short, "12h–18h", 12..17, 15, useMaxTemp = true, isNight = false, activeRange = 12..17),
            PeriodSpec(R.string.period_evening, "18h–00h", 18..23, 21, useMaxTemp = false, isNight = true, activeRange = 18..23),
        )

        return specs.map { spec ->
            val window = dayHourly.filter { it.time.hour in spec.hourRange }
            val fallbackStep = dayHourly.minByOrNull { abs(it.time.hour - spec.anchorHour) } ?: dayHourly.first()
            val anchorStep = window.minByOrNull { abs(it.time.hour - spec.anchorHour) } ?: fallbackStep

            val temp = when {
                window.isEmpty() -> fallbackStep.temperature
                spec.useMaxTemp -> window.maxOf { it.temperature }
                else -> anchorStep.temperature
            }
            val rainProb = if (window.isEmpty()) {
                fallbackStep.precipitationProbability ?: 0
            } else {
                window.maxOf { it.precipitationProbability ?: 0 }
            }
            val rainMm = if (window.isEmpty()) {
                fallbackStep.precipitation
            } else {
                window.sumOf { it.precipitation.toDouble() }.toFloat()
            }
            val significantWmo = window
                .maxByOrNull { WidgetUtils.wmoSeverityRank(it.wmoCode) }
                ?.takeIf { WidgetUtils.wmoSeverityRank(it.wmoCode) > WidgetUtils.wmoSeverityRank(anchorStep.wmoCode) }
                ?.wmoCode
                ?: anchorStep.wmoCode

            DayPeriodSummary(
                labelResId = spec.labelResId,
                hourRangeLabel = spec.hourRangeLabel,
                wmoCode = significantWmo,
                temperature = temp,
                precipitationProb = rainProb,
                precipitationMm = rainMm,
                isNight = spec.isNight,
                isActiveNow = activeHour != null && activeHour in spec.activeRange,
            )
        }
    }

    private fun preDecodeVisualAssets(
        context: Context,
        bundle: TodayTomorrowBundle
    ): DaySummaryVisualAssets {
        val allPeriods = bundle.today.periods + bundle.tomorrow.periods
        val distinctKeys = allPeriods
            .asSequence()
            .map { (weatherCodeToSimpleWord(it.wmoCode) ?: SimpleWeatherWord.SUNNY) to it.isNight }
            .distinct()
            .toList()

        val periodIcons = distinctKeys.associateWith { (word, isNight) ->
            WidgetUtils.getIconImageProvider(
                context = context,
                word = word,
                isNight = isNight,
                sizePx = 112,
            )
        }

        val todayWord = weatherCodeToSimpleWord(bundle.today.daily?.wmoCode) ?: SimpleWeatherWord.SUNNY
        val todayDayIcon = periodIcons[todayWord to false]
            ?: WidgetUtils.getIconImageProvider(context, todayWord, isNight = false, sizePx = 112)

        val tomorrowWord = weatherCodeToSimpleWord(bundle.tomorrow.daily?.wmoCode) ?: SimpleWeatherWord.SUNNY
        val tomorrowDayIcon = if (tomorrowWord == todayWord) {
            todayDayIcon
        } else {
            periodIcons[tomorrowWord to false]
                ?: WidgetUtils.getIconImageProvider(context, tomorrowWord, isNight = false, sizePx = 112)
        }

        return DaySummaryVisualAssets(
            periodIcons = periodIcons,
            todayDayIcon = todayDayIcon,
            tomorrowDayIcon = tomorrowDayIcon,
            rainIcon = WidgetUtils.getRainIconProvider(sizePx = 40),
            windIcon = WidgetUtils.getWindIconProvider(sizePx = 40),
            sunIcon = WidgetUtils.getSunIconProvider(sizePx = 40),
        )
    }

    @SuppressLint("RestrictedApi")
    @Composable
    private fun resolvePalette(theme: String, transparency: Int): DaySummaryPalette {
        val context = LocalContext.current
        val alpha = (100 - transparency) / 100f
        val cardAlpha = (0.18f + 0.82f * alpha).coerceIn(0.18f, 1f)

        val rootBg = when (theme) {
            WidgetUtils.THEME_BLUE -> ColorProvider(Color(0xFFE3F2FD).copy(alpha = alpha))
            WidgetUtils.THEME_GREEN -> ColorProvider(Color(0xFFE8F5E9).copy(alpha = alpha))
            WidgetUtils.THEME_WARM -> ColorProvider(Color(0xFFFFF3E0).copy(alpha = alpha))
            WidgetUtils.THEME_DARK -> ColorProvider(Color(0xFF16161A).copy(alpha = alpha))
            WidgetUtils.THEME_LIGHT -> ColorProvider(Color(0xFFF9FAEF).copy(alpha = alpha))
            WidgetUtils.THEME_SYSTEM_INVERTED -> GlanceTheme.colors.onSurface.withAlpha(context, alpha)
            else -> GlanceTheme.colors.widgetBackground.withAlpha(context, alpha)
        }

        val textPrimary = when (theme) {
            WidgetUtils.THEME_DARK -> ColorProvider(Color.White)
            WidgetUtils.THEME_LIGHT -> ColorProvider(Color(0xFF141518))
            WidgetUtils.THEME_BLUE, WidgetUtils.THEME_GREEN, WidgetUtils.THEME_WARM ->
                ColorProvider(if (transparency < 50) Color(0xFF121417) else Color.White)
            WidgetUtils.THEME_SYSTEM_INVERTED ->
                if (transparency > 75) GlanceTheme.colors.onSurface else GlanceTheme.colors.surface
            else ->
                if (transparency < 75) GlanceTheme.colors.onSurface else GlanceTheme.colors.surface
        }

        val textSecondary = when (theme) {
            WidgetUtils.THEME_DARK -> ColorProvider(Color(0xFFBDC0CA))
            WidgetUtils.THEME_LIGHT -> ColorProvider(Color(0xFF4F525C))
            WidgetUtils.THEME_BLUE, WidgetUtils.THEME_GREEN, WidgetUtils.THEME_WARM ->
                ColorProvider(if (transparency < 50) Color(0xFF3E4752) else Color(0xFFE0E3EB))
            WidgetUtils.THEME_SYSTEM_INVERTED ->
                if (transparency > 75) GlanceTheme.colors.onSurfaceVariant else GlanceTheme.colors.surfaceVariant
            else ->
                if (transparency < 75) GlanceTheme.colors.onSurfaceVariant else GlanceTheme.colors.surfaceVariant
        }

        val todayCardBg = when (theme) {
            WidgetUtils.THEME_DARK -> ColorProvider(Color(0xFF252836).copy(alpha = cardAlpha))
            WidgetUtils.THEME_LIGHT -> ColorProvider(Color(0xFFEBF1FA).copy(alpha = cardAlpha))
            WidgetUtils.THEME_BLUE -> ColorProvider(Color(0xFFC8E4FC).copy(alpha = cardAlpha))
            WidgetUtils.THEME_GREEN -> ColorProvider(Color(0xFFD2EDD4).copy(alpha = cardAlpha))
            WidgetUtils.THEME_WARM -> ColorProvider(Color(0xFFFFE5C2).copy(alpha = cardAlpha))
            WidgetUtils.THEME_SYSTEM_INVERTED -> GlanceTheme.colors.primaryContainer.withAlpha(context, 0.28f)
            else -> GlanceTheme.colors.primaryContainer.withAlpha(context, (0.50f * cardAlpha).coerceAtLeast(0.25f))
        }

        val tomorrowCardBg = when (theme) {
            WidgetUtils.THEME_DARK -> ColorProvider(Color(0xFF22242C).copy(alpha = cardAlpha))
            WidgetUtils.THEME_LIGHT -> ColorProvider(Color.White.copy(alpha = cardAlpha))
            WidgetUtils.THEME_BLUE, WidgetUtils.THEME_GREEN, WidgetUtils.THEME_WARM -> {
                if (transparency < 50) ColorProvider(Color.White.copy(alpha = (0.78f * cardAlpha).coerceAtLeast(0.45f)))
                else ColorProvider(Color.Black.copy(alpha = 0.28f))
            }
            WidgetUtils.THEME_SYSTEM_INVERTED -> GlanceTheme.colors.surface.withAlpha(context, 0.20f)
            else -> GlanceTheme.colors.secondaryContainer.withAlpha(context, (0.68f * cardAlpha).coerceAtLeast(0.30f))
        }

        val periodBg = when (theme) {
            WidgetUtils.THEME_DARK -> ColorProvider(Color(0xFF2E313E).copy(alpha = cardAlpha))
            WidgetUtils.THEME_LIGHT -> ColorProvider(Color(0xFFF4F6FA).copy(alpha = cardAlpha))
            WidgetUtils.THEME_BLUE, WidgetUtils.THEME_GREEN, WidgetUtils.THEME_WARM -> {
                if (transparency < 50) ColorProvider(Color.White.copy(alpha = 0.65f))
                else ColorProvider(Color.White.copy(alpha = 0.13f))
            }
            WidgetUtils.THEME_SYSTEM_INVERTED -> GlanceTheme.colors.surface.withAlpha(context, 0.16f)
            else -> GlanceTheme.colors.surface.withAlpha(context, (0.62f * cardAlpha).coerceAtLeast(0.22f))
        }

        val activePeriodBg = when (theme) {
            WidgetUtils.THEME_DARK -> ColorProvider(Color(0xFF39415A).copy(alpha = cardAlpha))
            WidgetUtils.THEME_LIGHT -> ColorProvider(Color.White.copy(alpha = cardAlpha))
            WidgetUtils.THEME_BLUE -> ColorProvider(Color(0xFF90CAF9).copy(alpha = 0.50f * cardAlpha))
            WidgetUtils.THEME_GREEN -> ColorProvider(Color(0xFFA5D6A7).copy(alpha = 0.50f * cardAlpha))
            WidgetUtils.THEME_WARM -> ColorProvider(Color(0xFFFFCC80).copy(alpha = 0.55f * cardAlpha))
            WidgetUtils.THEME_SYSTEM_INVERTED -> GlanceTheme.colors.primaryContainer.withAlpha(context, 0.42f)
            else -> GlanceTheme.colors.surface.withAlpha(context, (0.90f * cardAlpha).coerceAtLeast(0.36f))
        }

        val rainTint = androidx.glance.color.ColorProvider(Color(0xFF1976D2), Color(0xFF64B5F6))
        val maxColor = androidx.glance.color.ColorProvider(Color(0xFFD32F2F), Color(0xFFEF5350))
        val minColor = androidx.glance.color.ColorProvider(Color(0xFF1976D2), Color(0xFF64B5F6))
        val sunTint = androidx.glance.color.ColorProvider(Color(0xFFE65100), Color(0xFFFFB74D))

        return DaySummaryPalette(
            rootBg = rootBg,
            todayCardBg = todayCardBg,
            tomorrowCardBg = tomorrowCardBg,
            periodBg = periodBg,
            activePeriodBg = activePeriodBg,
            textPrimary = textPrimary,
            textSecondary = textSecondary,
            rainTint = rainTint,
            maxTempColor = maxColor,
            minTempColor = minColor,
            sunTint = sunTint,
        )
    }

    @Composable
    internal fun TodayTomorrowWidgetContent(
        bundle: TodayTomorrowBundle,
        assets: DaySummaryVisualAssets,
        tempUnit: TemperatureUnit,
        windUnit: WindUnit,
        roundToInt: Boolean,
        locationName: String,
        selectedLocation: LocationIdentifier,
        transparency: Int,
        theme: String
    ) {
        val context = LocalContext.current
        val size = LocalSize.current
        val palette = resolvePalette(theme, transparency)
        val openAppAction = actionStartActivity<LauncherActivity>(
            actionParametersOf(
                ActionParameters.Key<String>("LOCATION") to WidgetUtils.serializeLocation(selectedLocation)
            )
        )

        if (bundle.today.daily == null && bundle.today.periods.isEmpty()) {
            Box(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .cornerRadius(20.dp)
                    .background(palette.rootBg)
                    .clickable(actionRunCallback<RefreshWidgetAction>())
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "—",
                    style = TextStyle(color = palette.textPrimary, fontSize = 14.sp)
                )
            }
            return
        }

        val isCompactHeight = size.height < 220.dp
        val isCompactWidth = size.width < 260.dp

        val periodIconSize = when {
            size.height < 220.dp -> 22.dp
            size.height < 265.dp -> 26.dp
            size.height < 305.dp -> 30.dp
            else -> 34.dp
        }

        val todayDaily = bundle.today.daily
        val tomorrowDaily = bundle.tomorrow.daily
        fun compareVal(c: Float?): Float? = c?.let {
            val conv = UnitConverter.convertTemperature(it, tempUnit)
            if (roundToInt) conv.roundToInt().toFloat() else UnitConverter.snapToHalf(conv)
        }
        val todayMaxVal = compareVal(todayDaily?.maxTemperature)
        val tomorrowMaxVal = compareVal(tomorrowDaily?.maxTemperature)
        val todayMinVal = compareVal(todayDaily?.minTemperature)
        val tomorrowMinVal = compareVal(tomorrowDaily?.minTemperature)

        val highlightTodayMax = todayMaxVal != null && tomorrowMaxVal != null && todayMaxVal > tomorrowMaxVal
        val highlightTomorrowMax = todayMaxVal != null && tomorrowMaxVal != null && tomorrowMaxVal > todayMaxVal
        val highlightTodayMin = todayMinVal != null && tomorrowMinVal != null && todayMinVal < tomorrowMinVal
        val highlightTomorrowMin = todayMinVal != null && tomorrowMinVal != null && tomorrowMinVal < todayMinVal

        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .cornerRadius(20.dp)
                .background(palette.rootBg)
                .padding(horizontal = 8.dp, vertical = 7.dp)
        ) {
            Column(modifier = GlanceModifier.fillMaxSize().clickable(openAppAction)) {
                // Header
                Row(
                    modifier = GlanceModifier.fillMaxWidth().padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = locationName,
                        style = TextStyle(
                            color = palette.textPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1,
                        modifier = GlanceModifier.defaultWeight()
                    )
                    Spacer(modifier = GlanceModifier.width(6.dp))
                    Image(
                        provider = ImageProvider(R.drawable.ic_refresh),
                        contentDescription = "Refresh",
                        modifier = GlanceModifier
                            .size(18.dp)
                            .clickable(actionRunCallback<RefreshWidgetAction>()),
                        colorFilter = ColorFilter.tint(palette.textSecondary)
                    )
                }

                Spacer(modifier = GlanceModifier.height(4.dp))

                // =============================================================
                // JOURNÉE D'AUJOURD'HUI : Résumé complet + 4 créneaux (00h–00h)
                // =============================================================
                DaySummaryCard(
                    title = context.getString(R.string.today_full),
                    day = bundle.today,
                    cardBg = palette.todayCardBg,
                    dayIcon = assets.todayDayIcon,
                    highlightMax = highlightTodayMax,
                    highlightMin = highlightTodayMin,
                    assets = assets,
                    palette = palette,
                    tempUnit = tempUnit,
                    windUnit = windUnit,
                    roundToInt = roundToInt,
                    periodIconSize = periodIconSize,
                    isCompactHeight = isCompactHeight,
                    isCompactWidth = isCompactWidth,
                    modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
                )

                Spacer(modifier = GlanceModifier.height(5.dp))

                // =============================================================
                // JOURNÉE DE DEMAIN : Résumé complet + 4 créneaux (00h–00h)
                // =============================================================
                DaySummaryCard(
                    title = context.getString(R.string.tomorrow_full),
                    day = bundle.tomorrow,
                    cardBg = palette.tomorrowCardBg,
                    dayIcon = assets.tomorrowDayIcon,
                    highlightMax = highlightTomorrowMax,
                    highlightMin = highlightTomorrowMin,
                    assets = assets,
                    palette = palette,
                    tempUnit = tempUnit,
                    windUnit = windUnit,
                    roundToInt = roundToInt,
                    periodIconSize = periodIconSize,
                    isCompactHeight = isCompactHeight,
                    isCompactWidth = isCompactWidth,
                    modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
                )
            }
        }
    }

    @Composable
    private fun DaySummaryCard(
        title: String,
        day: DaySummaryBundle,
        cardBg: ColorProvider,
        dayIcon: ImageProvider?,
        highlightMax: Boolean,
        highlightMin: Boolean,
        assets: DaySummaryVisualAssets,
        palette: DaySummaryPalette,
        tempUnit: TemperatureUnit,
        windUnit: WindUnit,
        roundToInt: Boolean,
        periodIconSize: Dp,
        isCompactHeight: Boolean,
        isCompactWidth: Boolean,
        modifier: GlanceModifier,
    ) {
        val context = LocalContext.current
        val daily = day.daily

        val maxTemp = UnitConverter.formatCompactTemperature(daily?.maxTemperature, tempUnit, roundToInt = true)
        val minTemp = UnitConverter.formatCompactTemperature(daily?.minTemperature, tempUnit, roundToInt = true)
        val skyLabel = WidgetUtils.simpleWeatherWordToLabel(context, weatherCodeToSimpleWord(daily?.wmoCode))
        val rainMmVal = daily?.precipitationSum ?: 0f
        val rainProb = daily?.precipitationProbability ?: 0
        val rainText = if (rainMmVal >= .1f) {
            "${rainMmVal.toDailyPrecipString()} mm"
        } else {
            "$rainProb%"
        }
        val windText = UnitConverter.formatWind(daily?.maxWindSpeed ?: 0f, windUnit, roundToInt = roundToInt)
        val hasSunTimes = !daily?.sunrise.isNullOrBlank() && daily.sunset.isNotBlank()

        Column(
            modifier = modifier
                .cornerRadius(15.dp)
                .background(cardBg)
                .padding(horizontal = 8.dp, vertical = if (isCompactHeight) 4.dp else 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (dayIcon != null) {
                    Image(
                        provider = dayIcon,
                        contentDescription = null,
                        modifier = GlanceModifier.size(if (isCompactHeight) 22.dp else 30.dp)
                    )
                    Spacer(modifier = GlanceModifier.width(6.dp))
                }
                Column(modifier = GlanceModifier.defaultWeight()) {
                    // Ligne 1 : Titre du jour (+ date / ciel) + Max / Min (rouge/bleu uniquement sur les records)
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (day.dateLabel.isNotBlank()) "$title · ${day.dateLabel}" else title,
                            style = TextStyle(
                                color = palette.textPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                        Spacer(modifier = GlanceModifier.defaultWeight())
                        Spacer(modifier = GlanceModifier.width(6.dp))
                        Text(
                            text = maxTemp,
                            style = TextStyle(
                                color = if (highlightMax) palette.maxTempColor else palette.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                        Text(
                            text = " / ",
                            style = TextStyle(
                                color = palette.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Normal
                            ),
                            maxLines = 1
                        )
                        Text(
                            text = minTemp,
                            style = TextStyle(
                                color = if (highlightMin) palette.minTempColor else palette.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                    }

                    // Ligne 2 : Infos clés de la journée (Pluie, Vent, Lever→Coucher du soleil)
                    if (!isCompactHeight) {
                        Spacer(modifier = GlanceModifier.height(1.dp))
                        Row(
                            modifier = GlanceModifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Image(
                                provider = assets.rainIcon,
                                contentDescription = null,
                                modifier = GlanceModifier.size(11.dp),
                                colorFilter = ColorFilter.tint(palette.rainTint)
                            )
                            Spacer(modifier = GlanceModifier.width(3.dp))
                            Text(
                                text = rainText,
                                style = TextStyle(color = palette.textPrimary, fontSize = 10.sp, fontWeight = FontWeight.Medium),
                                maxLines = 1
                            )
                            Spacer(modifier = GlanceModifier.width(8.dp))
                            Image(
                                provider = assets.windIcon,
                                contentDescription = null,
                                modifier = GlanceModifier.size(11.dp),
                                colorFilter = ColorFilter.tint(palette.textSecondary)
                            )
                            Spacer(modifier = GlanceModifier.width(3.dp))
                            Text(
                                text = windText,
                                style = TextStyle(color = palette.textSecondary, fontSize = 10.sp),
                                maxLines = 1,
                                modifier = GlanceModifier.defaultWeight()
                            )
                            if (!isCompactWidth && hasSunTimes) {
                                Image(
                                    provider = assets.sunIcon,
                                    contentDescription = null,
                                    modifier = GlanceModifier.size(11.dp),
                                    colorFilter = ColorFilter.tint(palette.sunTint)
                                )
                                Spacer(modifier = GlanceModifier.width(3.dp))
                                Text(
                                    text = "${daily.sunrise}–${daily.sunset}",
                                    style = TextStyle(color = palette.textSecondary, fontSize = 9.5.sp),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = GlanceModifier.height(if (isCompactHeight) 3.dp else 4.dp))

            // Ligne 3 : Déroulé de la journée en 4 cartes (Nuit 00h–06h / Matin 06h–12h / Après-m. 12h–18h / Soir 18h–00h)
            if (day.periods.isNotEmpty()) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    day.periods.forEachIndexed { index, slot ->
                        if (index > 0) {
                            Spacer(modifier = GlanceModifier.width(4.dp))
                        }
                        val slotTemp = UnitConverter.formatCompactTemperature(
                            slot.temperature, tempUnit, roundToInt = roundToInt
                        )
                        val slotWord = weatherCodeToSimpleWord(slot.wmoCode) ?: SimpleWeatherWord.SUNNY
                        val slotIcon = assets.periodIcons[slotWord to slot.isNight]
                        val slotBg = if (slot.isActiveNow) palette.activePeriodBg else palette.periodBg
                        val hasSignificantRain = slot.precipitationMm >= 0.1f || slot.precipitationProb >= 30
                        val rainColor = if (hasSignificantRain) palette.rainTint else palette.textSecondary
                        val slotRainMm = "${slot.precipitationMm.toPrecipString()}mm"
                        val slotRainText = if (slot.precipitationMm >= 0.1) {
                            "$slotRainMm"
                        } else {
                            "${slot.precipitationProb}%"
                        }

                        Column(
                            modifier = GlanceModifier
                                .defaultWeight()
                                .fillMaxHeight()
                                .cornerRadius(11.dp)
                                .background(slotBg)
                                .padding(horizontal = 2.dp, vertical = if (isCompactHeight) 2.dp else 3.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = context.getString(slot.labelResId),
                                style = TextStyle(
                                    color = if (slot.isActiveNow) palette.textPrimary else palette.textSecondary,
                                    fontSize = if (isCompactHeight) 8.5.sp else 9.5.sp,
                                    fontWeight = if (slot.isActiveNow) FontWeight.Bold else FontWeight.Medium
                                ),
                                maxLines = 1
                            )
                            Text(
                                text = slot.hourRangeLabel,
                                style = TextStyle(
                                    color = palette.textSecondary,
                                    fontSize = if (isCompactHeight) 7.5.sp else 8.sp,
                                    fontWeight = FontWeight.Normal
                                ),
                                maxLines = 1
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (slotIcon != null) {
                                    Image(
                                        provider = slotIcon,
                                        contentDescription = null,
                                        modifier = GlanceModifier.size(periodIconSize)
                                    )
                                    Spacer(modifier = GlanceModifier.width(2.dp))
                                }
                                Text(
                                    text = slotTemp,
                                    style = TextStyle(
                                        color = palette.textPrimary,
                                        fontSize = if (isCompactHeight) 11.sp else 12.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    maxLines = 1
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (!isCompactWidth && !isCompactHeight) {
                                    Image(
                                        provider = assets.rainIcon,
                                        contentDescription = null,
                                        modifier = GlanceModifier.size(8.dp),
                                        colorFilter = ColorFilter.tint(rainColor)
                                    )
                                    Spacer(modifier = GlanceModifier.width(2.dp))
                                }
                                Text(
                                    text = slotRainText,
                                    style = TextStyle(
                                        color = rainColor,
                                        fontSize = if (isCompactHeight) 7.5.sp else 8.5.sp,
                                        fontWeight = if (hasSignificantRain) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            } else if (dayIcon != null) {
                // Repli propre si les tranches horaires ne sont pas disponibles
                Row(
                    modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        provider = dayIcon,
                        contentDescription = null,
                        modifier = GlanceModifier.size(44.dp)
                    )
                    Spacer(modifier = GlanceModifier.width(10.dp))
                    Text(
                        text = skyLabel,
                        style = TextStyle(color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                        maxLines = 1
                    )
                }
            }
        }
    }
}
