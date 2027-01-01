/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.emagram

import android.content.Context
import android.util.Log
import fr.matthstudio.themeteo.WeatherService
import java.time.ZoneId
import java.util.concurrent.CancellationException
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.round

/**
 * Orchestre le téléchargement HTTP Range O(1) de `arome_alt.bin` (Msg 1 uniquement),
 * la résolution de l'altitude réelle de la position et du fuseau horaire,
 * et met en cache le sondage décodé entre la carte Bento et EmagramActivity.
 */
class EmagramRepository(
    private val weatherService: WeatherService,
    private val appContext: Context
) {
    private data class CacheKey(val latKey: Double, val lonKey: Double)
    private data class CachedEntry(val sounding: EmagramSounding, val fetchedAtMs: Long, val runTs: Long)

    private val cache = ConcurrentHashMap<CacheKey, CachedEntry>()

    private fun keyFor(lat: Double, lon: Double): CacheKey =
        CacheKey(round(lat * 40.0) / 40.0, round(lon * 40.0) / 40.0)

    suspend fun isAvailableAt(lat: Double, lon: Double): Boolean =
        weatherService.isPointInAromeAltDomain(lat, lon)

    fun isAvailableAtSync(lat: Double, lon: Double): Boolean =
        weatherService.isPointInAromeAltDomainSync(lat, lon)

    fun getCachedSounding(lat: Double, lon: Double): EmagramSounding? {
        val entry = cache[keyFor(lat, lon)] ?: return null
        return if (System.currentTimeMillis() - entry.fetchedAtMs < CACHE_TTL_MS) entry.sounding else null
    }

    suspend fun loadSounding(
        lat: Double,
        lon: Double,
        forceRefresh: Boolean = false
    ): EmagramSounding? {
        val key = keyFor(lat, lon)
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            cache[key]?.takeIf { now - it.fetchedAtMs < CACHE_TTL_MS }?.let { return it.sounding }
        }

        return try {
            val fetched = weatherService.fetchAromeAltMeteoPayloads(lat, lon, forceRefreshMeta = forceRefresh)
                ?: return cache[key]?.sounding

            val (lowPayload, highPayload, meta) = fetched
            val tzId = runCatching {
                val tzName = weatherService.getTimezoneFromCoords(lat, lon, appContext)
                if (!tzName.isNullOrBlank()) ZoneId.of(tzName) else ZoneId.systemDefault()
            }.getOrDefault(ZoneId.systemDefault())

            val elevationM = weatherService.fetchElevationMeters(lat, lon)
            val sounding = EmagramDecoder.decodeSounding(
                lowPayload = lowPayload,
                highPayload = highPayload,
                metadata = meta,
                selectedAltM = elevationM,
                zoneId = tzId
            )

            cache[key] = CachedEntry(sounding, now, meta.latestRunTimestampUtc)
            sounding
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e("EmagramRepository", "Failed to load sounding for ($lat, $lon): ${e.message}", e)
            cache[key]?.sounding
        }
    }

    companion object {
        private const val CACHE_TTL_MS = 10 * 60 * 1000L
    }
}
