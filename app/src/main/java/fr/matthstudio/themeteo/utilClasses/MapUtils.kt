/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.utilClasses

import fr.matthstudio.themeteo.BuildConfig
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.tan

object MapUtils {
    fun lonToNormalizedX(lon: Double): Double = (lon + 180.0) / 360.0

    fun latToNormalizedY(lat: Double): Double {
        val clampedLat = lat.coerceIn(-85.05112878, 85.05112878)
        val latRad = clampedLat * PI / 180.0
        return (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0
    }

    fun getTileXY(lat: Double, lon: Double, zoom: Int): Pair<Int, Int> {
        val n = 2.0.pow(zoom.toDouble())
        val maxN = n.toInt()
        val x = ((floor(lonToNormalizedX(lon) * n).toInt() % maxN) + maxN) % maxN
        val y = floor(latToNormalizedY(lat) * n).toInt().coerceIn(0, maxN - 1)
        return x to y
    }

    /**
     * Returns a CartoDB tile URL for the given tile indices and zoom level.
     */
    fun getCartoTileUrl(x: Int, y: Int, zoom: Int, isDark: Boolean): String {
        val theme = if (isDark) "dark_all" else "light_all"
        return "https://basemaps.cartocdn.com/$theme/$zoom/$x/$y.png" +
                "?key=${BuildConfig.CARTODB_API_KEY}"
    }

    /**
     * Returns a CartoDB tile URL for the given coordinates and zoom level.
     *
     * @param lat Latitude
     * @param lon Longitude
     * @param zoom Zoom level
     * @param isDark Whether to use the dark theme tile set
     */
    fun getCartoTileUrl(lat: Double, lon: Double, zoom: Int, isDark: Boolean): String {
        val (x, y) = getTileXY(lat, lon, zoom)
        return getCartoTileUrl(x, y, zoom, isDark)
    }
}
