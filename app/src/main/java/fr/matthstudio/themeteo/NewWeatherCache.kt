package fr.matthstudio.themeteo

import android.app.Application
import android.os.Parcelable
import android.util.Log
import fr.matthstudio.themeteo.data.ExtendedForecastUI
import fr.matthstudio.themeteo.data.ForecastType
import fr.matthstudio.themeteo.data.LocalDateTimeSerializer
import fr.matthstudio.themeteo.data.SavedLocation
import fr.matthstudio.themeteo.data.TemperatureUnit
import fr.matthstudio.themeteo.data.ThemeMode
import fr.matthstudio.themeteo.data.WindUnit
import fr.matthstudio.themeteo.forecastMainActivity.toUtcLocalDateTime
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.parcelize.Parcelize
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.math.abs

@Parcelize
@Serializable
sealed class LocationIdentifier : Parcelable {
    @Serializable
    @Parcelize
    object CurrentUserLocation : LocationIdentifier()

    @Serializable
    @Parcelize
    data class Saved(val location: SavedLocation) : LocationIdentifier()
}

fun LocationIdentifier.matchesLocation(other: LocationIdentifier): Boolean {
    return when {
        this is LocationIdentifier.CurrentUserLocation && other is LocationIdentifier.CurrentUserLocation -> true
        this is LocationIdentifier.Saved && other is LocationIdentifier.Saved ->
            abs(location.latitude - other.location.latitude) < 1e-4 &&
                abs(location.longitude - other.location.longitude) < 1e-4
        else -> false
    }
}

enum class DefaultScreen {
    FORECAST_MAIN,
    DAY_CHOSER
}

data class UserSettings(
    val roundToInt: Boolean,
    val defaultLocation: LocationIdentifier,
    val defaultScreen: DefaultScreen,
    val enableAnimatedIcons: Boolean,
    val temperatureUnit: TemperatureUnit,
    val windUnit: WindUnit,
    val firebaseConsent: String,
    val gcuAccepted: Boolean,
    val lastGcuUpdate: String?,
    val lastPrivacyPolicyUpdate: String?,
    val hasOpenedAppOnce: Boolean,
    val useEurAqi: Boolean,
    val backgroundLocationAsked: Boolean,
    val themeMode: ThemeMode,
    val enableRainNotifications: Boolean,
    val enableVigilanceNotifications: Boolean,
    val enableDurationExtension: Boolean,
    val expertMode: Boolean = false
)

@Serializable
data class CachedShortTermForecast(
    val data: ShortTermForecastUI,
    val pointIdx: Long,
    @Serializable(with = LocalDateTimeSerializer::class)
    val runHourUTC: LocalDateTime,
    val fetchTimestamp: Long = 0L
)

@Serializable
data class CachedExtendedTermForecast(
    val data: ExtendedForecastUI,
    val pointIdx: Long,
    @Serializable(with = LocalDateTimeSerializer::class)
    val runHourUTC: LocalDateTime,
    val fetchTimestamp: Long = 0L
)

@Serializable
data class CacheDiskState(
    val shortTerm: Map<Long, CachedShortTermForecast> = emptyMap(),
    val extended: Map<Long, CachedExtendedTermForecast> = emptyMap()
)

data class CacheLookupResult<T>(
    val data: T?,
    val metadata: CDNMeteoMetadata?,
    val resolvedKey: String?
)

class NewWeatherCache(
    private val applicationContext: Application
) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
        allowSpecialFloatingPointValues = true
    }

    private val cacheDir = File(applicationContext.cacheDir, "weather_cache").apply { if (!exists()) mkdirs() }
    private val oldCacheFile = File(applicationContext.cacheDir, "new_weather_cache.json")

    companion object {
        private const val MAX_RAM_ENTRIES = 6
        private const val METADATA_RECHECK_INTERVAL_MS = 30 * 60 * 1000L
        private val LEGACY_FILE_REGEX = Regex("^(short|extended)_-?\\d+\\.json$")
        private val UNSAFE_KEY_CHARS = Regex("[^a-zA-Z0-9._-]")

        private fun legacyKey(index: Long): String = "legacy_idx_$index"
        private fun sanitizeKey(key: String): String = key.replace(UNSAFE_KEY_CHARS, "_")
    }

    // En mémoire vive (RAM) : 3 caches LRU bornés indépendants (court terme, moyen terme IFS 0.1°, long terme AIFS)
    private val shortKeyCache = object : LinkedHashMap<String, CachedShortTermForecast>(MAX_RAM_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedShortTermForecast>?): Boolean {
            return size > MAX_RAM_ENTRIES
        }
    }
    private val mediumKeyCache = object : LinkedHashMap<String, CachedExtendedTermForecast>(MAX_RAM_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedExtendedTermForecast>?): Boolean {
            return size > MAX_RAM_ENTRIES
        }
    }
    private val longKeyCache = object : LinkedHashMap<String, CachedExtendedTermForecast>(MAX_RAM_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedExtendedTermForecast>?): Boolean {
            return size > MAX_RAM_ENTRIES
        }
    }

    private val lastShortKeyFetchTimes = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val lastMediumKeyFetchTimes = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val lastLongKeyFetchTimes = java.util.concurrent.ConcurrentHashMap<String, Long>()

    @Volatile
    private var minValidShortFetchTimestampMs = 0L
    @Volatile
    private var minValidMediumFetchTimestampMs = 0L
    @Volatile
    private var minValidLongFetchTimestampMs = 0L

    private val _shortKeyUpdates = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val shortKeyUpdates: SharedFlow<String> = _shortKeyUpdates.asSharedFlow()

    private val _mediumKeyUpdates = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val mediumKeyUpdates: SharedFlow<String> = _mediumKeyUpdates.asSharedFlow()

    private val _longKeyUpdates = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val longKeyUpdates: SharedFlow<String> = _longKeyUpdates.asSharedFlow()

    // Flux historiques conservés pour compatibilité ascendante
    private val _shortCacheUpdates = MutableSharedFlow<Long>(extraBufferCapacity = 16)
    val shortCacheUpdates: SharedFlow<Long> = _shortCacheUpdates.asSharedFlow()

    private val _extendedCacheUpdates = MutableSharedFlow<Long>(extraBufferCapacity = 16)
    val extendedCacheUpdates: SharedFlow<Long> = _extendedCacheUpdates.asSharedFlow()

    init {
        // Supprime l'ancien fichier de cache monolithique s'il existe
        if (oldCacheFile.exists()) {
            oldCacheFile.delete()
        }
        // Purge les fichiers de cache v1 indexés par entier brut (incompatibles avec le maillage variable 0.1°)
        try {
            cacheDir.listFiles()?.forEach { file ->
                if (file.isFile && LEGACY_FILE_REGEX.matches(file.name)) {
                    file.delete()
                }
            }
        } catch (e: Exception) {
            Log.w("NewWeatherCache", "Error cleaning legacy cache files", e)
        }
    }

    private fun shortFile(key: String): File = File(cacheDir, "short_v2_${sanitizeKey(key)}.json")
    private fun mediumFile(key: String): File = File(cacheDir, "medium_v2_${sanitizeKey(key)}.json")
    private fun longFile(key: String): File = File(cacheDir, "long_v2_${sanitizeKey(key)}.json")

    private fun loadShortFromDisk(key: String): CachedShortTermForecast? {
        val file = shortFile(key)
        if (!file.exists()) return null
        return try {
            val text = file.readText()
            if (text.isNotBlank()) json.decodeFromString<CachedShortTermForecast>(text) else null
        } catch (e: Exception) {
            Log.e("NewWeatherCache", "Error reading short term cache for $key", e)
            file.delete()
            null
        }
    }

    private fun saveShortToDisk(key: String, item: CachedShortTermForecast) {
        val file = shortFile(key)
        try {
            file.writeText(json.encodeToString(item))
        } catch (e: Exception) {
            Log.e("NewWeatherCache", "Error saving short term cache for $key", e)
        }
    }

    private fun loadExtendedFromDisk(file: File, label: String, key: String): CachedExtendedTermForecast? {
        if (!file.exists()) return null
        return try {
            val text = file.readText()
            if (text.isNotBlank()) json.decodeFromString<CachedExtendedTermForecast>(text) else null
        } catch (e: Exception) {
            Log.e("NewWeatherCache", "Error reading $label cache for $key", e)
            file.delete()
            null
        }
    }

    private fun saveExtendedToDisk(file: File, label: String, key: String, item: CachedExtendedTermForecast) {
        try {
            file.writeText(json.encodeToString(item))
        } catch (e: Exception) {
            Log.e("NewWeatherCache", "Error saving $label cache for $key", e)
        }
    }

    @Synchronized
    private fun getShortInRam(key: String): CachedShortTermForecast? = shortKeyCache[key]

    @Synchronized
    private fun keepShortInRam(key: String, item: CachedShortTermForecast) {
        shortKeyCache[key] = item
    }

    @Synchronized
    private fun getMediumInRam(key: String): CachedExtendedTermForecast? = mediumKeyCache[key]

    @Synchronized
    private fun keepMediumInRam(key: String, item: CachedExtendedTermForecast) {
        mediumKeyCache[key] = item
    }

    @Synchronized
    private fun getLongInRam(key: String): CachedExtendedTermForecast? = longKeyCache[key]

    @Synchronized
    private fun keepLongInRam(key: String, item: CachedExtendedTermForecast) {
        longKeyCache[key] = item
    }

    private fun loadOrCacheShort(key: String): CachedShortTermForecast? {
        return getShortInRam(key) ?: loadShortFromDisk(key)?.also { keepShortInRam(key, it) }
    }

    private fun loadOrCacheMedium(key: String): CachedExtendedTermForecast? {
        return getMediumInRam(key) ?: loadExtendedFromDisk(mediumFile(key), "medium term", key)?.also { keepMediumInRam(key, it) }
    }

    private fun loadOrCacheLong(key: String): CachedExtendedTermForecast? {
        return getLongInRam(key) ?: loadExtendedFromDisk(longFile(key), "long term", key)?.also { keepLongInRam(key, it) }
    }

    fun saveToDisk() {
        // Obsolet avec le stockage individuel par fichier de ville
    }

    @Synchronized
    fun clearCache() {
        shortKeyCache.clear()
        mediumKeyCache.clear()
        longKeyCache.clear()
        lastShortKeyFetchTimes.clear()
        lastMediumKeyFetchTimes.clear()
        lastLongKeyFetchTimes.clear()
        minValidShortFetchTimestampMs = 0L
        minValidMediumFetchTimestampMs = 0L
        minValidLongFetchTimestampMs = 0L
        try {
            cacheDir.listFiles()?.forEach { it.delete() }
            if (oldCacheFile.exists()) oldCacheFile.delete()
        } catch (e: Exception) {
            Log.e("NewWeatherCache", "Error clearing cache directory", e)
        }
    }

    fun clearFetchTimes() {
        val watermark = System.currentTimeMillis()
        lastShortKeyFetchTimes.clear()
        lastMediumKeyFetchTimes.clear()
        lastLongKeyFetchTimes.clear()
        minValidShortFetchTimestampMs = watermark
        minValidMediumFetchTimestampMs = watermark
        minValidLongFetchTimestampMs = watermark
    }

    private fun isShortTermUsable(cached: CachedShortTermForecast): Boolean {
        val nowUTC = LocalDateTime.now(ZoneOffset.UTC)
        val futureSteps = cached.data.steps.count { !it.time.isBefore(nowUTC) }
        return futureSteps >= 6
    }

    private fun isMediumTermUsable(cached: CachedExtendedTermForecast): Boolean {
        val todayUTC = LocalDate.now(ZoneOffset.UTC)
        val futureMedSteps = cached.data.mediumTermSteps.count { !it.time.toLocalDate().isBefore(todayUTC) }
        return futureMedSteps >= 4
    }

    private fun isLongTermUsable(cached: CachedExtendedTermForecast): Boolean {
        val todayUTC = LocalDate.now(ZoneOffset.UTC)
        val futureDays = cached.data.longTermDays.count { !it.date.isBefore(todayUTC) }
        return futureDays >= 2
    }

    private fun isExtendedUsable(cached: CachedExtendedTermForecast): Boolean {
        return isMediumTermUsable(cached) || isLongTermUsable(cached)
    }

    private suspend fun <E, T> lookupTierByKey(
        hintKey: String?,
        forceRefresh: Boolean,
        fetchMetadata: suspend () -> CDNMeteoMetadata?,
        keyFromMetadata: (CDNMeteoMetadata) -> String,
        loadEntry: (String) -> E?,
        saveEntry: (String, E) -> Unit,
        extractData: (E) -> T,
        extractRunHour: (E) -> LocalDateTime,
        extractFetchTimestamp: (E) -> Long,
        copyWithTimestamp: (E, Long) -> E,
        isUsable: (E) -> Boolean,
        fetchTimes: java.util.concurrent.ConcurrentHashMap<String, Long>,
        getMinValidFetchTimestampMs: () -> Long
    ): CacheLookupResult<T> {
        var currentKey = hintKey
        var cachedPoint = currentKey?.let { loadEntry(it) }
        var usable = cachedPoint != null && isUsable(cachedPoint)

        val now = System.currentTimeMillis()
        val rawLastFetch = currentKey?.let { fetchTimes[it] } ?: cachedPoint?.let { extractFetchTimestamp(it) } ?: 0L
        val lastFetchTime = if (rawLastFetch >= getMinValidFetchTimestampMs()) rawLastFetch else 0L

        if (currentKey != null && cachedPoint != null && usable && !forceRefresh && lastFetchTime > 0L && (now - lastFetchTime < METADATA_RECHECK_INTERVAL_MS)) {
            return CacheLookupResult(extractData(cachedPoint), null, currentKey)
        }

        val meta = fetchMetadata()
        if (meta == null) {
            return CacheLookupResult(if (usable && cachedPoint != null) extractData(cachedPoint) else null, null, currentKey)
        }

        val actualKey = keyFromMetadata(meta)
        if (actualKey != currentKey) {
            currentKey = actualKey
            cachedPoint = loadEntry(actualKey)
            usable = cachedPoint != null && isUsable(cachedPoint)
        }

        val serverRunUTC = meta.latestRunDatetimeUtc.toUtcLocalDateTime()
            ?: return CacheLookupResult(if (usable && cachedPoint != null) extractData(cachedPoint) else null, meta, actualKey)

        val point = cachedPoint ?: return CacheLookupResult(null, meta, actualKey)

        return if (!forceRefresh && usable && !extractRunHour(point).isBefore(serverRunUTC)) {
            fetchTimes[actualKey] = now
            val refreshedPoint = copyWithTimestamp(point, now)
            saveEntry(actualKey, refreshedPoint)
            CacheLookupResult(extractData(refreshedPoint), meta, actualKey)
        } else {
            // Un run plus récent est disponible sur le serveur : on ne met PAS à jour lastFetchTime
            // tant que le nouveau binaire n'a pas été téléchargé et stocké avec succès.
            CacheLookupResult(null, meta, actualKey)
        }
    }

    /**
     * Retourne immédiatement les données court terme en cache si elles sont encore utilisables.
     */
    fun getCachedShortByKeyIfUsable(key: String?): ShortTermForecastUI? {
        if (key == null) return null
        val cachedPoint = loadOrCacheShort(key) ?: return null
        return if (isShortTermUsable(cachedPoint)) cachedPoint.data else null
    }

    /**
     * Retourne immédiatement les données moyen terme (IFS 0.1°) en cache si elles sont encore utilisables.
     */
    fun getCachedMediumByKeyIfUsable(key: String?): ExtendedForecastUI? {
        if (key == null) return null
        val cachedPoint = loadOrCacheMedium(key) ?: return null
        return if (isMediumTermUsable(cachedPoint)) cachedPoint.data else null
    }

    /**
     * Retourne immédiatement les données long terme (AIFS) en cache si elles sont encore utilisables.
     */
    fun getCachedLongByKeyIfUsable(key: String?): ExtendedForecastUI? {
        if (key == null) return null
        val cachedPoint = loadOrCacheLong(key) ?: return null
        return if (isLongTermUsable(cachedPoint)) cachedPoint.data else null
    }

    suspend fun getShortByKey(
        hintKey: String?,
        forceRefresh: Boolean = false,
        fetchMetadata: suspend () -> CDNMeteoMetadata? = { null },
        keyFromMetadata: (CDNMeteoMetadata) -> String = { hintKey ?: "short_unknown" }
    ): CacheLookupResult<ShortTermForecastUI> = lookupTierByKey(
        hintKey = hintKey,
        forceRefresh = forceRefresh,
        fetchMetadata = fetchMetadata,
        keyFromMetadata = keyFromMetadata,
        loadEntry = ::loadOrCacheShort,
        saveEntry = { k, item ->
            keepShortInRam(k, item)
            saveShortToDisk(k, item)
        },
        extractData = { it.data },
        extractRunHour = { it.runHourUTC },
        extractFetchTimestamp = { it.fetchTimestamp },
        copyWithTimestamp = { it, ts -> it.copy(fetchTimestamp = ts) },
        isUsable = ::isShortTermUsable,
        fetchTimes = lastShortKeyFetchTimes,
        getMinValidFetchTimestampMs = { minValidShortFetchTimestampMs }
    )

    fun setShortByKey(
        key: String,
        runHourUTC: LocalDateTime,
        data: ShortTermForecastUI
    ) {
        val now = System.currentTimeMillis()
        lastShortKeyFetchTimes[key] = now
        val item = CachedShortTermForecast(
            data = data,
            pointIdx = key.hashCode().toLong(),
            runHourUTC = runHourUTC,
            fetchTimestamp = now
        )
        keepShortInRam(key, item)
        saveShortToDisk(key, item)
        _shortKeyUpdates.tryEmit(key)
    }

    suspend fun getMediumByKey(
        hintKey: String?,
        forceRefresh: Boolean = false,
        fetchMetadata: suspend () -> CDNMeteoMetadata? = { null },
        keyFromMetadata: (CDNMeteoMetadata) -> String = { hintKey ?: "medium_unknown" }
    ): CacheLookupResult<ExtendedForecastUI> = lookupTierByKey(
        hintKey = hintKey,
        forceRefresh = forceRefresh,
        fetchMetadata = fetchMetadata,
        keyFromMetadata = keyFromMetadata,
        loadEntry = ::loadOrCacheMedium,
        saveEntry = { k, item ->
            keepMediumInRam(k, item)
            saveExtendedToDisk(mediumFile(k), "medium term", k, item)
        },
        extractData = { it.data },
        extractRunHour = { it.runHourUTC },
        extractFetchTimestamp = { it.fetchTimestamp },
        copyWithTimestamp = { it, ts -> it.copy(fetchTimestamp = ts) },
        isUsable = ::isMediumTermUsable,
        fetchTimes = lastMediumKeyFetchTimes,
        getMinValidFetchTimestampMs = { minValidMediumFetchTimestampMs }
    )

    fun setMediumByKey(
        key: String,
        runHourUTC: LocalDateTime,
        data: ExtendedForecastUI
    ) {
        val now = System.currentTimeMillis()
        lastMediumKeyFetchTimes[key] = now
        val item = CachedExtendedTermForecast(
            data = data,
            pointIdx = key.hashCode().toLong(),
            runHourUTC = runHourUTC,
            fetchTimestamp = now
        )
        keepMediumInRam(key, item)
        saveExtendedToDisk(mediumFile(key), "medium term", key, item)
        _mediumKeyUpdates.tryEmit(key)
    }

    suspend fun getLongByKey(
        hintKey: String?,
        forceRefresh: Boolean = false,
        fetchMetadata: suspend () -> CDNMeteoMetadata? = { null },
        keyFromMetadata: (CDNMeteoMetadata) -> String = { hintKey ?: "long_unknown" }
    ): CacheLookupResult<ExtendedForecastUI> = lookupTierByKey(
        hintKey = hintKey,
        forceRefresh = forceRefresh,
        fetchMetadata = fetchMetadata,
        keyFromMetadata = keyFromMetadata,
        loadEntry = ::loadOrCacheLong,
        saveEntry = { k, item ->
            keepLongInRam(k, item)
            saveExtendedToDisk(longFile(k), "long term", k, item)
        },
        extractData = { it.data },
        extractRunHour = { it.runHourUTC },
        extractFetchTimestamp = { it.fetchTimestamp },
        copyWithTimestamp = { it, ts -> it.copy(fetchTimestamp = ts) },
        isUsable = ::isLongTermUsable,
        fetchTimes = lastLongKeyFetchTimes,
        getMinValidFetchTimestampMs = { minValidLongFetchTimestampMs }
    )

    fun setLongByKey(
        key: String,
        runHourUTC: LocalDateTime,
        data: ExtendedForecastUI
    ) {
        val now = System.currentTimeMillis()
        lastLongKeyFetchTimes[key] = now
        val item = CachedExtendedTermForecast(
            data = data,
            pointIdx = key.hashCode().toLong(),
            runHourUTC = runHourUTC,
            fetchTimestamp = now
        )
        keepLongInRam(key, item)
        saveExtendedToDisk(longFile(key), "long term", key, item)
        _longKeyUpdates.tryEmit(key)
    }

    // --- Méthodes historiques indexées par Long (conservées pour compatibilité tests/appelants existants) ---

    fun getCachedShortIfUsable(index: Long): ShortTermForecastUI? {
        return getCachedShortByKeyIfUsable(legacyKey(index))
    }

    fun getCachedExtendedIfUsable(index: Long): ExtendedForecastUI? {
        val cachedPoint = loadOrCacheMedium(legacyKey(index)) ?: return null
        return if (isExtendedUsable(cachedPoint)) cachedPoint.data else null
    }

    suspend fun getShortFromIndex(
        index: Long,
        forceRefresh: Boolean = false,
        fetchMetadata: suspend () -> CDNMeteoMetadata? = { null }
    ): Pair<ShortTermForecastUI?, CDNMeteoMetadata?> {
        val key = legacyKey(index)
        val result = getShortByKey(
            hintKey = key,
            forceRefresh = forceRefresh,
            fetchMetadata = fetchMetadata,
            keyFromMetadata = { key }
        )
        return Pair(result.data, result.metadata)
    }

    fun setShortFromIndex(
        index: Long,
        runHourUTC: LocalDateTime,
        data: ShortTermForecastUI
    ) {
        val key = legacyKey(index)
        val now = System.currentTimeMillis()
        lastShortKeyFetchTimes[key] = now
        val item = CachedShortTermForecast(
            data = data,
            pointIdx = index,
            runHourUTC = runHourUTC,
            fetchTimestamp = now
        )
        keepShortInRam(key, item)
        saveShortToDisk(key, item)
        _shortKeyUpdates.tryEmit(key)
        _shortCacheUpdates.tryEmit(index)
    }

    suspend fun getExtendedFromIndex(
        index: Long,
        forceRefresh: Boolean = false,
        fetchMetadata: suspend () -> CDNMeteoMetadata? = { null }
    ): Pair<ExtendedForecastUI?, CDNMeteoMetadata?> {
        val key = legacyKey(index)
        val result = lookupTierByKey(
            hintKey = key,
            forceRefresh = forceRefresh,
            fetchMetadata = fetchMetadata,
            keyFromMetadata = { key },
            loadEntry = ::loadOrCacheMedium,
            saveEntry = { k, item ->
                keepMediumInRam(k, item)
                saveExtendedToDisk(mediumFile(k), "medium term", k, item)
            },
            extractData = { it.data },
            extractRunHour = { it.runHourUTC },
            extractFetchTimestamp = { it.fetchTimestamp },
            copyWithTimestamp = { it, ts -> it.copy(fetchTimestamp = ts) },
            isUsable = ::isExtendedUsable,
            fetchTimes = lastMediumKeyFetchTimes,
            getMinValidFetchTimestampMs = { minValidMediumFetchTimestampMs }
        )
        return Pair(result.data, result.metadata)
    }

    fun setExtendedFromIndex(
        index: Long,
        runHourUTC: LocalDateTime,
        data: ExtendedForecastUI
    ) {
        val key = legacyKey(index)
        val now = System.currentTimeMillis()
        lastMediumKeyFetchTimes[key] = now
        val item = CachedExtendedTermForecast(
            data = data,
            pointIdx = index,
            runHourUTC = runHourUTC,
            fetchTimestamp = now
        )
        keepMediumInRam(key, item)
        saveExtendedToDisk(mediumFile(key), "medium term", key, item)
        _mediumKeyUpdates.tryEmit(key)
        _extendedCacheUpdates.tryEmit(index)
    }
}