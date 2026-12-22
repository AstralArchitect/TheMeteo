/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.Log
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.airbnb.lottie.LottieCompositionFactory
import com.airbnb.lottie.LottieDrawable
import fr.matthstudio.themeteo.LocationIdentifier
import fr.matthstudio.themeteo.R
import fr.matthstudio.themeteo.TheMeteo
import fr.matthstudio.themeteo.forecastMainActivity.SimpleWeatherWord
import fr.matthstudio.themeteo.forecastMainActivity.getLottieIconPath
import androidx.glance.appwidget.updateAll
import androidx.glance.unit.ColorProvider
import fr.matthstudio.themeteo.AppStateManager
import fr.matthstudio.themeteo.utilClasses.FullSunCalculator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.time.LocalDateTime
import java.time.ZoneId

object WidgetUtils {

    val KEY_LOCATION = stringPreferencesKey("widget_location")
    val KEY_COLOR_THEME = stringPreferencesKey("widget_color_theme")
    val KEY_TRANSPARENCY = intPreferencesKey("transparency")

    const val THEME_SYSTEM = "system"
    const val THEME_SYSTEM_INVERTED = "system_inverted"
    const val THEME_BLUE = "blue"
    const val THEME_GREEN = "green"
    const val THEME_WARM = "warm"
    const val THEME_DARK = "dark"
    const val THEME_LIGHT = "light"

    fun getLottieIconBitmap(
        context: Context,
        word: SimpleWeatherWord?,
        isNight: Boolean = false,
        sizePx: Int = 128
    ): Bitmap? {
        if (word == null) return null
        return try {
            val path = getLottieIconPath(word, isNight = isNight, darkTheme = false)
            val result = LottieCompositionFactory.fromAssetSync(context, path)
            val composition = result.value ?: return null
            val drawable = LottieDrawable().apply {
                setComposition(composition)
                progress = 0.25f
                setBounds(0, 0, sizePx, sizePx)
            }
            val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.draw(canvas)
            bitmap
        } catch (e: Exception) {
            null
        }
    }

    fun getIconImageProvider(
        context: Context,
        word: SimpleWeatherWord?,
        isNight: Boolean = false,
        sizePx: Int = 128
    ): ImageProvider {
        val lottieBitmap = getLottieIconBitmap(context, word ?: SimpleWeatherWord.SUNNY, isNight, sizePx)
            ?: getLottieIconBitmap(context, SimpleWeatherWord.SUNNY, false, sizePx)
            ?: Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        return ImageProvider(lottieBitmap)
    }

    fun getWindIconProvider(sizePx: Int = 64): ImageProvider {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val scale = sizePx / 48f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 3.2f * scale
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        // Top wind swirl
        val topPath = Path().apply {
            moveTo(8f * scale, 17f * scale)
            lineTo(27f * scale, 17f * scale)
            val oval = RectF(22.5f * scale, 8f * scale, 31.5f * scale, 17f * scale)
            arcTo(oval, 90f, -260f, false)
        }
        canvas.drawPath(topPath, paint)

        // Middle wind swirl
        val midPath = Path().apply {
            moveTo(5f * scale, 24f * scale)
            lineTo(36f * scale, 24f * scale)
            val oval = RectF(31.5f * scale, 15f * scale, 40.5f * scale, 24f * scale)
            arcTo(oval, 90f, -260f, false)
        }
        canvas.drawPath(midPath, paint)

        // Bottom wind swirl
        val botPath = Path().apply {
            moveTo(12f * scale, 31f * scale)
            lineTo(29f * scale, 31f * scale)
            val oval = RectF(24.5f * scale, 31f * scale, 33.5f * scale, 40f * scale)
            arcTo(oval, -90f, 260f, false)
        }
        canvas.drawPath(botPath, paint)

        return ImageProvider(bitmap)
    }

    fun getRainIconProvider(sizePx: Int = 64): ImageProvider {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val s = sizePx.toFloat()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }

        val dropPath = Path().apply {
            moveTo(s * 0.50f, s * 0.14f)
            cubicTo(
                s * 0.50f, s * 0.14f,
                s * 0.22f, s * 0.48f,
                s * 0.22f, s * 0.64f
            )
            cubicTo(
                s * 0.22f, s * 0.795f,
                s * 0.345f, s * 0.88f,
                s * 0.50f, s * 0.88f
            )
            cubicTo(
                s * 0.655f, s * 0.88f,
                s * 0.78f, s * 0.795f,
                s * 0.78f, s * 0.64f
            )
            cubicTo(
                s * 0.78f, s * 0.48f,
                s * 0.50f, s * 0.14f,
                s * 0.50f, s * 0.14f
            )
            close()
        }
        canvas.drawPath(dropPath, paint)

        return ImageProvider(bitmap)
    }

    fun createRainNotificationIconBitmap(sizePx: Int = 96): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val s = sizePx.toFloat()

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = s * 0.08f
            strokeCap = Paint.Cap.ROUND
        }

        // Cloud silhouette
        val cloudPath = Path().apply {
            addCircle(s * 0.34f, s * 0.42f, s * 0.16f, Path.Direction.CW)
            addCircle(s * 0.52f, s * 0.33f, s * 0.20f, Path.Direction.CW)
            addCircle(s * 0.68f, s * 0.44f, s * 0.14f, Path.Direction.CW)
            addRect(s * 0.34f, s * 0.38f, s * 0.68f, s * 0.58f, Path.Direction.CW)
        }
        canvas.drawPath(cloudPath, fillPaint)

        // Rain drops below cloud
        canvas.drawLine(s * 0.34f, s * 0.68f, s * 0.30f, s * 0.84f, strokePaint)
        canvas.drawLine(s * 0.51f, s * 0.68f, s * 0.47f, s * 0.86f, strokePaint)
        canvas.drawLine(s * 0.67f, s * 0.68f, s * 0.63f, s * 0.84f, strokePaint)

        return bitmap
    }

    fun getSunIconProvider(sizePx: Int = 40): ImageProvider {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val s = sizePx.toFloat()
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = s * 0.085f
            strokeCap = Paint.Cap.ROUND
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        val cx = s * 0.5f
        val cy = s * 0.5f
        canvas.drawCircle(cx, cy, s * 0.21f, fillPaint)
        for (i in 0 until 8) {
            val angle = Math.toRadians(i * 45.0)
            val x1 = cx + ((s * 0.31f) * kotlin.math.cos(angle).toFloat())
            val y1 = cy + ((s * 0.31f) * kotlin.math.sin(angle).toFloat())
            val x2 = cx + ((s * 0.42f) * kotlin.math.cos(angle).toFloat())
            val y2 = cy + ((s * 0.42f) * kotlin.math.sin(angle).toFloat())
            canvas.drawLine(x1, y1, x2, y2, strokePaint)
        }
        return ImageProvider(bitmap)
    }

    fun simpleWeatherWordToLabel(context: Context, word: SimpleWeatherWord?): String {
        val resId = when (word) {
            SimpleWeatherWord.SUNNY -> R.string.clear
            SimpleWeatherWord.MOSTLY_CLEAR, SimpleWeatherWord.PARTLY_CLOUDY -> R.string.sunny_spells
            SimpleWeatherWord.VEILED -> R.string.voil
            SimpleWeatherWord.CLOUDY -> R.string.cloudy
            SimpleWeatherWord.FOGGY -> R.string.foggy
            SimpleWeatherWord.FREEZING_FOG -> R.string.freezing_fog
            SimpleWeatherWord.MIST -> R.string.haze
            SimpleWeatherWord.DRIZZLY -> R.string.drizzle
            SimpleWeatherWord.RAINY1, SimpleWeatherWord.RAINY2,
            SimpleWeatherWord.RAIN_SHOWER, SimpleWeatherWord.RAIN_SHOWER1, SimpleWeatherWord.RAIN_SHOWER2 -> R.string.rainy
            SimpleWeatherWord.SNOWY1 -> R.string.light_snow
            SimpleWeatherWord.SNOWY2, SimpleWeatherWord.SNOWY3 -> R.string.heavy_snow
            SimpleWeatherWord.SNOWY_MIX -> R.string.mixed_rain_snow
            SimpleWeatherWord.HAIL -> R.string.hail
            SimpleWeatherWord.STORMY -> R.string.stormy
            SimpleWeatherWord.STORMY_HAIL -> R.string.thunder_with_hail
            SimpleWeatherWord.EXTREME_STORMY -> R.string.heavy_thunder
            SimpleWeatherWord.EXTREME_STORMY_HAIL -> R.string.heavy_thunder_with_hail
            null -> R.string.clear
        }
        return context.getString(resId)
    }

    fun serializeLocation(location: LocationIdentifier): String {
        return Json.encodeToString(location)
    }

    fun deserializeLocation(json: String): LocationIdentifier? {
        return try {
            Json.decodeFromString<LocationIdentifier>(json)
        } catch (e: Exception) {
            null
        }
    }

    suspend fun updateWidgetById(context: Context, glanceId: GlanceId) {
        val manager = GlanceAppWidgetManager(context)
        if (manager.getGlanceIds(DailyWeatherWidget::class.java).contains(glanceId)) {
            DailyWeatherWidget().update(context, glanceId)
            return
        }
        if (manager.getGlanceIds(TodayTomorrowWeatherWidget::class.java).contains(glanceId)) {
            TodayTomorrowWeatherWidget().update(context, glanceId)
            return
        }
        if (manager.getGlanceIds(WeatherWidget::class.java).contains(glanceId)) {
            WeatherWidget().update(context, glanceId)
        }
    }

    fun updateAllWidgets(context: Context) {
        val app = context.applicationContext as? TheMeteo ?: return
        app.applicationScope.launch {
            try {
                WeatherWidget().updateAll(app)
                DailyWeatherWidget().updateAll(app)
                TodayTomorrowWeatherWidget().updateAll(app)
            } catch (e: Exception) {
                Log.e("WidgetUtils", "Error updating all widgets", e)
            }
        }
    }

    @android.annotation.SuppressLint("RestrictedApi")
    fun ColorProvider.withAlpha(context: Context, alpha: Float): ColorProvider {
        val clamped = alpha.coerceIn(0f, 1f)
        val dayConfig = android.content.res.Configuration(context.resources.configuration).apply {
            uiMode = (uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK.inv()) or
                android.content.res.Configuration.UI_MODE_NIGHT_NO
        }
        val nightConfig = android.content.res.Configuration(context.resources.configuration).apply {
            uiMode = (uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK.inv()) or
                android.content.res.Configuration.UI_MODE_NIGHT_YES
        }
        val dayColor = this.getColor(context.createConfigurationContext(dayConfig)).copy(alpha = clamped)
        val nightColor = this.getColor(context.createConfigurationContext(nightConfig)).copy(alpha = clamped)
        return androidx.glance.color.ColorProvider(day = dayColor, night = nightColor)
    }

    fun computeIsNightForLocation(latitude: Double?, longitude: Double?, timezone: String?): Boolean {
        if (latitude == null || longitude == null) return AppStateManager.isNight.value
        val zoneId = timezone?.let {
            runCatching { ZoneId.of(it) }.getOrNull()
        } ?: ZoneId.systemDefault()
        return try {
            val now = LocalDateTime.now(zoneId)
            val dailySun = FullSunCalculator(latitude, longitude, zoneId).getDailySunData(now.toLocalDate())
            when {
                dailySun.isPolarDay -> false
                dailySun.isPolarNight -> true
                else -> now.isBefore(dailySun.sunrise) || now.isAfter(dailySun.sunset)
            }
        } catch (e: Exception) {
            AppStateManager.isNight.value
        }
    }

    fun wmoSeverityRank(wmo: Int): Int = when (wmo) {
        in 95..99 -> 9 // Thunderstorms
        66, 67, 75, 86 -> 8 // Freezing rain / heavy snow
        63, 65, 73, 81, 82, 85 -> 7 // Moderate/heavy rain, snow, showers
        68, 69, 71, 77, 83, 84 -> 6 // Sleet / light snow
        61, 80 -> 5 // Light rain / light shower
        in 51..57 -> 4 // Drizzle
        45, 48 -> 3 // Fog
        in 1..3 -> 2 // Clouds
        0 -> 1 // Clear
        else -> 0
    }
}

class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        Log.d("RefreshWidgetAction", "Forced refresh requested by user for glanceId: $glanceId")
        val app = context.applicationContext as? TheMeteo ?: return

        app.container.weatherParser.clearCacheTimes()

        val prefs = getAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId)
        val locJson = prefs[WidgetUtils.KEY_LOCATION]
        val savedDefault = try {
            app.container.userSettingsRepository.defaultLocation.first() ?: LocationIdentifier.CurrentUserLocation
        } catch (e: Exception) {
            LocationIdentifier.CurrentUserLocation
        }
        val selectedLocation = if (locJson != null) WidgetUtils.deserializeLocation(locJson) ?: savedDefault else savedDefault

        val manager = GlanceAppWidgetManager(context)
        val isMultiDay = manager.getGlanceIds(DailyWeatherWidget::class.java).contains(glanceId) ||
            manager.getGlanceIds(TodayTomorrowWeatherWidget::class.java).contains(glanceId)

        val cacheManager = WidgetCacheManager(context)
        cacheManager.refreshIfNeeded(selectedLocation, forceRefresh = true, includeMultiDay = isMultiDay)

        WidgetUtils.updateWidgetById(context, glanceId)
        Log.d("RefreshWidgetAction", "Widget refresh complete for glanceId: $glanceId")
    }
}
