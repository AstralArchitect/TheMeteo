/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.rainMapActivity

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.readRawBytes
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class RadarFile(val url: String, val timestamp: Long)

data class RadarPreviewData(
    val bitmap: Bitmap,
    val bounds: RadarBounds,
    val timestamp: Long
)

data class RadarFramesProgress(
    val bounds: RadarBounds,
    val frames: List<TimeFrame>,
    val isComplete: Boolean
)

class RadarRepository(private val appContext: Context) {

    companion object {
        private const val TAG = "RadarRepository"
        private const val BASE_URL = "https://radar-images.19374629.xyz/"
        private const val METADATA_URL = "${BASE_URL}metadata.bin"
        private const val CACHE_TTL_MS = 4 * 3600 * 1000L
        private const val METADATA_MEMORY_TTL_MS = 2 * 60 * 1000L
        private const val METADATA_CACHE_FILE = "metadata.bin"
    }

    data class MetadataResult(
        val bounds: RadarBounds,
        val serverTimeUtc: LocalDateTime?,
        val fetchedAtMs: Long = System.currentTimeMillis()
    )

    private val client = HttpClient(OkHttp) {
        install(HttpTimeout) {
            requestTimeoutMillis = 15_000
            connectTimeoutMillis = 10_000
            socketTimeoutMillis = 15_000
        }
    }

    private val radarCacheDir by lazy {
        File(appContext.cacheDir, "radar_cache").apply {
            if (!exists()) mkdirs()
        }
    }

    private val metadataCacheFile by lazy {
        File(radarCacheDir, METADATA_CACHE_FILE)
    }

    private val metadataMutex = Mutex()

    @Volatile
    private var cachedMetadata: MetadataResult? = null

    private val _cacheVersion = MutableStateFlow(0L)
    val cacheVersion: StateFlow<Long> = _cacheVersion.asStateFlow()

    fun getRadarFiles(
        currentTime: LocalDateTime = LocalDateTime.now(ZoneOffset.UTC),
        count: Int = 8
    ): List<RadarFile> {
        val formatter = DateTimeFormatter.ofPattern("yyyyMMddHHmm")

        var latestTime = currentTime.minusMinutes(3).minusSeconds(30)
        val roundedMinute = (latestTime.minute / 15) * 15
        latestTime = latestTime.withMinute(roundedMinute).withSecond(0).withNano(0)

        return (0 until count).map { i ->
            val time = latestTime.minusMinutes((i * 15).toLong())
            val filename = "radar_${time.format(formatter)}00.webp"
            val timestamp = time.toEpochSecond(ZoneOffset.UTC)
            RadarFile(BASE_URL + filename, timestamp)
        }.reversed() // Du plus ancien au plus récent
    }

    fun getCurrentReferenceTimeUtc(): LocalDateTime {
        return cachedMetadata?.let { meta ->
            val elapsedSeconds = ((System.currentTimeMillis() - meta.fetchedAtMs) / 1000L).coerceAtLeast(0L)
            meta.serverTimeUtc?.plusSeconds(elapsedSeconds)
        } ?: LocalDateTime.now(ZoneOffset.UTC)
    }

    fun isLatestSlotTimestamp(timestamp: Long): Boolean {
        val latestCandidate = getRadarFiles(
            currentTime = getCurrentReferenceTimeUtc(),
            count = 1
        ).lastOrNull()
        return latestCandidate?.timestamp == timestamp
    }

    private fun parseMetadataBounds(bytes: ByteArray): RadarBounds? {
        if (bytes.size < 32) return null
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val north = buffer.double
        val south = buffer.double
        val west = buffer.double
        val east = buffer.double
        return if (north.isFinite() && south.isFinite() && west.isFinite() && east.isFinite() && north > south && east > west) {
            RadarBounds(north = north, south = south, west = west, east = east)
        } else {
            null
        }
    }

    private fun getCachedBounds(): RadarBounds {
        cachedMetadata?.let { return it.bounds }
        return runCatching {
            if (metadataCacheFile.exists() && metadataCacheFile.length() >= 32L) {
                parseMetadataBounds(metadataCacheFile.readBytes())
            } else {
                null
            }
        }.getOrNull() ?: RadarBounds()
    }

    private fun writeFileAtomically(targetFile: File, bytes: ByteArray): Boolean {
        val tempFile = File(radarCacheDir, "${targetFile.name}.${System.nanoTime()}.tmp")
        return runCatching {
            tempFile.writeBytes(bytes)
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
            true
        }.onFailure {
            tempFile.delete()
        }.getOrDefault(false)
    }

    suspend fun fetchMetadataBounds(forceRefresh: Boolean = false): MetadataResult = metadataMutex.withLock {
        val nowMs = System.currentTimeMillis()
        if (!forceRefresh) {
            cachedMetadata?.takeIf { nowMs - it.fetchedAtMs < METADATA_MEMORY_TTL_MS }?.let { cached ->
                val elapsedSeconds = (nowMs - cached.fetchedAtMs) / 1000L
                return@withLock cached.copy(
                    serverTimeUtc = cached.serverTimeUtc?.plusSeconds(elapsedSeconds)
                )
            }
        }

        return@withLock try {
            val response = client.get(METADATA_URL) {
                header(HttpHeaders.AcceptEncoding, "identity")
            }
            val serverTime = response.headers[HttpHeaders.Date]?.let { dateHeader ->
                runCatching {
                    ZonedDateTime.parse(dateHeader, DateTimeFormatter.RFC_1123_DATE_TIME)
                        .withZoneSameInstant(ZoneOffset.UTC)
                        .toLocalDateTime()
                }.getOrNull()
            }

            if (!response.status.isSuccess()) {
                Log.w(TAG, "metadata.bin returned HTTP ${response.status.value}")
                return@withLock MetadataResult(getCachedBounds(), serverTime, nowMs)
            }

            val bytes = response.readRawBytes()
            val parsedBounds = parseMetadataBounds(bytes)
            if (parsedBounds != null) {
                writeFileAtomically(metadataCacheFile, bytes)
            }
            val bounds = parsedBounds ?: getCachedBounds()

            val result = MetadataResult(bounds = bounds, serverTimeUtc = serverTime, fetchedAtMs = nowMs)
            cachedMetadata = result
            result
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w(TAG, "Error fetching radar metadata.bin: ${e.message}")
            MetadataResult(getCachedBounds(), null, nowMs)
        }
    }

    suspend fun fetchLatestRadarFrame(
        maxCandidates: Int = 4,
        forceRefreshMetadata: Boolean = false,
        cacheOnly: Boolean = false,
        existingPreview: RadarPreviewData? = null
    ): RadarPreviewData? = withContext(Dispatchers.IO) {
        cleanOldRadarCache()
        val cutoff = System.currentTimeMillis() - CACHE_TTL_MS

        if (cacheOnly) {
            val referenceTime = getCurrentReferenceTimeUtc()
            val bounds = getCachedBounds()
            val newestFirstCandidates = getRadarFiles(
                currentTime = referenceTime,
                count = maxCandidates
            ).asReversed()

            for (file in newestFirstCandidates) {
                if (existingPreview != null &&
                    existingPreview.timestamp == file.timestamp &&
                    existingPreview.bounds == bounds &&
                    !existingPreview.bitmap.isRecycled
                ) {
                    val cachedFile = File(radarCacheDir, file.url.substringAfterLast("/"))
                    if (cachedFile.exists() && cachedFile.length() > 0L && cachedFile.lastModified() >= cutoff) {
                        return@withContext existingPreview
                    }
                }
                val frame = readCachedRadar(file.url, file.timestamp)
                if (frame?.bitmap != null) {
                    return@withContext RadarPreviewData(
                        bitmap = frame.bitmap,
                        bounds = bounds,
                        timestamp = frame.time
                    )
                }
            }
            return@withContext null
        }

        val metadata = fetchMetadataBounds(forceRefresh = forceRefreshMetadata)
        val referenceTime = metadata.serverTimeUtc ?: LocalDateTime.now(ZoneOffset.UTC)

        val newestFirstCandidates = getRadarFiles(
            currentTime = referenceTime,
            count = maxCandidates
        ).asReversed()

        for (file in newestFirstCandidates) {
            if (existingPreview != null &&
                existingPreview.timestamp == file.timestamp &&
                existingPreview.bounds == metadata.bounds &&
                !existingPreview.bitmap.isRecycled
            ) {
                return@withContext existingPreview
            }
            val frame = fetchRadar(file.url, file.timestamp)
            if (frame?.bitmap != null) {
                return@withContext RadarPreviewData(
                    bitmap = frame.bitmap,
                    bounds = metadata.bounds,
                    timestamp = frame.time
                )
            }
        }
        null
    }

    /**
     * Charge strictement en séquentiel (une image à la fois) en commençant par la dernière échéance
     * afin de l'afficher le plus vite possible, puis émet chaque échéance précédente au fur et à mesure.
     */
    fun streamRadarFramesSequential(
        targetImageCount: Int = 16,
        candidateImageCount: Int = 18
    ): Flow<RadarFramesProgress> = flow {
        cleanOldRadarCache()

        val metadata = fetchMetadataBounds(forceRefresh = true)
        val referenceTime = metadata.serverTimeUtc ?: LocalDateTime.now(ZoneOffset.UTC)

        val newestFirstCandidates = getRadarFiles(
            currentTime = referenceTime,
            count = maxOf(candidateImageCount, targetImageCount)
        ).asReversed()

        val collected = mutableListOf<TimeFrame>()
        for (file in newestFirstCandidates) {
            if (collected.size >= targetImageCount) break
            val frame = fetchRadar(file.url, file.timestamp)
            if (frame != null) {
                collected.add(frame)
                val sortedSnapshot = collected.sortedBy { it.time }
                val done = collected.size >= targetImageCount
                emit(
                    RadarFramesProgress(
                        bounds = metadata.bounds,
                        frames = sortedSnapshot,
                        isComplete = done
                    )
                )
            }
        }

        if (collected.isEmpty()) {
            emit(
                RadarFramesProgress(
                    bounds = metadata.bounds,
                    frames = emptyList(),
                    isComplete = true
                )
            )
        } else if (collected.size < targetImageCount) {
            emit(
                RadarFramesProgress(
                    bounds = metadata.bounds,
                    frames = collected.sortedBy { it.time },
                    isComplete = true
                )
            )
        }
    }.flowOn(Dispatchers.IO)

    private fun cleanOldRadarCache() {
        try {
            val cutoff = System.currentTimeMillis() - CACHE_TTL_MS
            radarCacheDir.listFiles()?.forEach { file ->
                if (file.name == METADATA_CACHE_FILE) {
                    if (file.length() == 0L) file.delete()
                } else if (file.lastModified() < cutoff || file.length() == 0L || file.name.endsWith(".tmp")) {
                    file.delete()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error cleaning radar cache", e)
        }
    }

    private fun readCachedRadar(url: String, timestamp: Long): TimeFrame? {
        return try {
            val fileName = url.substringAfterLast("/")
            val cachedFile = File(radarCacheDir, fileName)
            val cutoff = System.currentTimeMillis() - CACHE_TTL_MS

            if (!cachedFile.exists() || cachedFile.length() <= 0L || cachedFile.lastModified() < cutoff) {
                return null
            }

            val bitmap = BitmapFactory.decodeFile(cachedFile.absolutePath) ?: run {
                cachedFile.delete()
                return null
            }

            TimeFrame(
                time = timestamp,
                bitmap = bitmap,
                width = bitmap.width,
                height = bitmap.height
            )
        } catch (e: Exception) {
            Log.w(TAG, "Error reading cached radar frame $url: ${e.message}")
            null
        }
    }

    private suspend fun fetchRadar(url: String, timestamp: Long): TimeFrame? {
        return try {
            readCachedRadar(url, timestamp)?.let { return it }

            val fileName = url.substringAfterLast("/")
            val cachedFile = File(radarCacheDir, fileName)
            val bitmap = downloadAndCacheRadar(url, cachedFile) ?: return null

            TimeFrame(
                time = timestamp,
                bitmap = bitmap,
                width = bitmap.width,
                height = bitmap.height
            )
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w(TAG, "Error fetching radar frame $url: ${e.message}")
            null
        }
    }

    private suspend fun downloadAndCacheRadar(url: String, targetFile: File): Bitmap? {
        return try {
            val response = client.get(url) {
                header(HttpHeaders.AcceptEncoding, "identity")
            }
            if (!response.status.isSuccess()) {
                return null
            }
            // Utilise readRawBytes() au lieu de body<ByteArray>() pour éviter le crash Ktor checkContentLength
            // lorsque OkHttp décompresse de manière transparente une réponse gzip/brotli.
            val bytes = response.readRawBytes()
            if (bytes.isEmpty()) {
                return null
            }
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null

            // Écriture atomique uniquement après validation du décodage WebP
            if (writeFileAtomically(targetFile, bytes)) {
                _cacheVersion.update { it + 1L }
            }
            bitmap
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w(TAG, "Failed downloading radar image $url: ${e.message}")
            null
        }
    }
}
