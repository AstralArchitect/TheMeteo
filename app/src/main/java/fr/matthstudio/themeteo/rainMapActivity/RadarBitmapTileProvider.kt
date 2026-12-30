/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.rainMapActivity

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.util.Log
import com.google.android.gms.maps.model.Tile
import com.google.android.gms.maps.model.TileProvider
import fr.matthstudio.themeteo.utilClasses.MapUtils
import java.io.ByteArrayOutputStream
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow

/**
 * Thread-safe [TileProvider] that slices a Web Mercator radar [Bitmap] into
 * small PNG tiles on demand for Google Maps [com.google.maps.android.compose.TileOverlay].
 *
 * This avoids sending a multi-megabyte full-resolution bitmap (e.g. 3472x3472 ARGB_8888 ≈ 48 MB)
 * through `BitmapDescriptorFactory.fromBitmap` / `GroundOverlay`, while preserving crisp pixels
 * at every zoom level.
 */
class RadarBitmapTileProvider(
    private val bitmap: Bitmap,
    bounds: RadarBounds,
    private val tileSize: Int = DEFAULT_TILE_SIZE
) : TileProvider {

    companion object {
        private const val TAG = "RadarTileProvider"
        const val DEFAULT_TILE_SIZE = 256
        private const val MIN_ZOOM = 0
        private const val MAX_ZOOM = 22
    }

    private val bitmapWidth = if (!bitmap.isRecycled) bitmap.width else 0
    private val bitmapHeight = if (!bitmap.isRecycled) bitmap.height else 0

    private val radarLeft = MapUtils.lonToNormalizedX(bounds.west)
    private val radarRight = MapUtils.lonToNormalizedX(bounds.east)
    private val radarTop = MapUtils.latToNormalizedY(bounds.north)
    private val radarBottom = MapUtils.latToNormalizedY(bounds.south)
    private val radarSpanX = radarRight - radarLeft
    private val radarSpanY = radarBottom - radarTop

    private val isValid = bitmapWidth > 0 &&
        bitmapHeight > 0 &&
        radarSpanX > 0.0 &&
        radarSpanY > 0.0

    private val pixelBuffer = object : ThreadLocal<IntArray>() {
        override fun initialValue(): IntArray = IntArray(tileSize * tileSize)
    }

    private val paint = Paint().apply {
        isFilterBitmap = false
        isAntiAlias = false
        isDither = false
    }

    override fun getTile(x: Int, y: Int, zoom: Int): Tile {
        if (!isValid || bitmap.isRecycled || zoom < MIN_ZOOM || zoom > MAX_ZOOM) {
            return TileProvider.NO_TILE
        }

        val numTilesDouble = 2.0.pow(zoom)
        val numTiles = numTilesDouble.toInt()
        if (y < 0 || y >= numTiles) {
            return TileProvider.NO_TILE
        }

        val wrappedX = ((x % numTiles) + numTiles) % numTiles
        val tileLeft = wrappedX / numTilesDouble
        val tileRight = (wrappedX + 1) / numTilesDouble
        val tileTop = y / numTilesDouble
        val tileBottom = (y + 1) / numTilesDouble

        val intersectLeft = maxOf(tileLeft, radarLeft)
        val intersectRight = minOf(tileRight, radarRight)
        val intersectTop = maxOf(tileTop, radarTop)
        val intersectBottom = minOf(tileBottom, radarBottom)

        if (intersectLeft >= intersectRight || intersectTop >= intersectBottom) {
            return TileProvider.NO_TILE
        }

        val rawSrcLeft = ((intersectLeft - radarLeft) / radarSpanX) * bitmapWidth
        val rawSrcRight = ((intersectRight - radarLeft) / radarSpanX) * bitmapWidth
        val rawSrcTop = ((intersectTop - radarTop) / radarSpanY) * bitmapHeight
        val rawSrcBottom = ((intersectBottom - radarTop) / radarSpanY) * bitmapHeight

        // Snap source rect to whole pixels and remap destination rect accordingly
        // so adjacent tiles share identical boundaries with zero seams at high zoom.
        val sLeft = floor(rawSrcLeft).toInt().coerceIn(0, bitmapWidth)
        val sTop = floor(rawSrcTop).toInt().coerceIn(0, bitmapHeight)
        val sRight = ceil(rawSrcRight).toInt().coerceIn(sLeft, bitmapWidth)
        val sBottom = ceil(rawSrcBottom).toInt().coerceIn(sTop, bitmapHeight)

        if (sLeft >= sRight || sTop >= sBottom) {
            return TileProvider.NO_TILE
        }

        val snappedLeft = radarLeft + (sLeft.toDouble() / bitmapWidth) * radarSpanX
        val snappedRight = radarLeft + (sRight.toDouble() / bitmapWidth) * radarSpanX
        val snappedTop = radarTop + (sTop.toDouble() / bitmapHeight) * radarSpanY
        val snappedBottom = radarTop + (sBottom.toDouble() / bitmapHeight) * radarSpanY

        val tileSpanX = tileRight - tileLeft
        val tileSpanY = tileBottom - tileTop

        val dstRect = RectF(
            (((snappedLeft - tileLeft) / tileSpanX) * tileSize).toFloat(),
            (((snappedTop - tileTop) / tileSpanY) * tileSize).toFloat(),
            (((snappedRight - tileLeft) / tileSpanX) * tileSize).toFloat(),
            (((snappedBottom - tileTop) / tileSpanY) * tileSize).toFloat()
        )
        val srcRect = Rect(sLeft, sTop, sRight, sBottom)

        var tileBitmap: Bitmap? = null
        return try {
            tileBitmap = Bitmap.createBitmap(tileSize, tileSize, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(tileBitmap)
            canvas.drawBitmap(bitmap, srcRect, dstRect, paint)

            val pixels = pixelBuffer.get() ?: IntArray(tileSize * tileSize)
            tileBitmap.getPixels(pixels, 0, tileSize, 0, 0, tileSize, tileSize)
            var hasVisiblePixel = false
            for (pixel in pixels) {
                if ((pixel ushr 24) != 0) {
                    hasVisiblePixel = true
                    break
                }
            }
            if (!hasVisiblePixel) {
                return TileProvider.NO_TILE
            }

            val outputStream = ByteArrayOutputStream()
            val compressed = tileBitmap.compress(Bitmap.CompressFormat.PNG, 100, outputStream)
            if (!compressed) {
                return TileProvider.NO_TILE
            }
            Tile(tileSize, tileSize, outputStream.toByteArray())
        } catch (e: Exception) {
            Log.w(TAG, "Failed to render radar tile z=$zoom x=$x y=$y: ${e.message}")
            TileProvider.NO_TILE
        } finally {
            tileBitmap?.takeIf { !it.isRecycled }?.recycle()
        }
    }
}
