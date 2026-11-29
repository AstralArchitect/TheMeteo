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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class RadarFile(val url: String, val timestamp: Long)

data class RadarPreviewData(
    val bitmap: Bitmap,
    val bounds: RadarBounds,
    val timestamp: Long
)

class RadarRepository(private val appContext: Context) {

    companion object {
        private const val TAG = "RadarRepository"
        private const val BASE_URL = "https://radar-images.19374629.xyz/"
        private const val METADATA_URL = "${BASE_URL}metadata.bin"
        private const val CACHE_TTL_MS = 3 * 3600 * 1000L
        private const val METADATA_MEMORY_TTL_MS = 2 * 60 * 1000L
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

    private val metadataMutex = Mutex()

    @Volatile
    private var cachedMetadata: MetadataResult? = null

    fun getRadarFiles(
        currentTime: LocalDateTime = LocalDateTime.now(ZoneOffset.UTC),
        count: Int = 8
    ): List<RadarFile> {
        val formatter = DateTimeFormatter.ofPattern("yyyyMMddHHmm")

        var latestTime = currentTime.minusMinutes(4)
        val roundedMinute = (latestTime.minute / 15) * 15
        latestTime = latestTime.withMinute(roundedMinute).withSecond(0).withNano(0)

        return (0 until count).map { i ->
            val time = latestTime.minusMinutes((i * 15).toLong())
            val filename = "radar_${time.format(formatter)}00.webp"
            val timestamp = time.toEpochSecond(ZoneOffset.UTC)
            RadarFile(BASE_URL + filename, timestamp)
        }.reversed() // Du plus ancien au plus récent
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
                return@withLock MetadataResult(RadarBounds(), serverTime, nowMs)
            }

            val bytes = response.readRawBytes()
            val bounds = if (bytes.size >= 32) {
                val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                val north = buffer.double
                val south = buffer.double
                val west = buffer.double
                val east = buffer.double
                if (north.isFinite() && south.isFinite() && west.isFinite() && east.isFinite() && north > south && east > west) {
                    RadarBounds(north = north, south = south, west = west, east = east)
                } else {
                    RadarBounds()
                }
            } else {
                RadarBounds()
            }

            val result = MetadataResult(bounds = bounds, serverTimeUtc = serverTime, fetchedAtMs = nowMs)
            cachedMetadata = result
            result
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w(TAG, "Error fetching radar metadata.bin: ${e.message}")
            MetadataResult(RadarBounds(), null, nowMs)
        }
    }

    suspend fun fetchLatestRadarFrame(
        maxCandidates: Int = 4,
        forceRefreshMetadata: Boolean = false
    ): RadarPreviewData? = withContext(Dispatchers.IO) {
        cleanOldRadarCache()

        val metadata = fetchMetadataBounds(forceRefresh = forceRefreshMetadata)
        val referenceTime = metadata.serverTimeUtc ?: LocalDateTime.now(ZoneOffset.UTC)

        val newestFirstCandidates = getRadarFiles(
            currentTime = referenceTime,
            count = maxCandidates
        ).asReversed()

        for (file in newestFirstCandidates) {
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

    suspend fun fetchRadarFrames(
        targetImageCount: Int = 16,
        candidateImageCount: Int = 16,
        fetchBatchSize: Int = 4
    ): Pair<RadarBounds, List<TimeFrame>> = withContext(Dispatchers.IO) {
        cleanOldRadarCache()

        val metadata = fetchMetadataBounds(forceRefresh = true)
        val referenceTime = metadata.serverTimeUtc ?: LocalDateTime.now(ZoneOffset.UTC)

        // Génère les candidats du plus récent au plus ancien et s'arrête dès que targetImageCount images valides sont obtenues
        val newestFirstCandidates = getRadarFiles(
            currentTime = referenceTime,
            count = candidateImageCount
        ).asReversed()

        val collected = mutableListOf<TimeFrame>()
        for (batch in newestFirstCandidates.chunked(fetchBatchSize)) {
            if (collected.size >= targetImageCount) break
            val batchResults = batch.map { file ->
                async { fetchRadar(file.url, file.timestamp) }
            }.awaitAll().filterNotNull()
            collected.addAll(batchResults)
        }

        // Trie du plus ancien au plus récent et recycle tout surplus éventuel du dernier lot
        val sorted = collected.sortedBy { it.time }
        if (sorted.size > targetImageCount) {
            val droppedCount = sorted.size - targetImageCount
            sorted.take(droppedCount).forEach { frame ->
                frame.bitmap?.takeIf { !it.isRecycled }?.recycle()
            }
        }
        metadata.bounds to sorted.takeLast(targetImageCount)
    }

    private fun cleanOldRadarCache() {
        try {
            val cutoff = System.currentTimeMillis() - CACHE_TTL_MS
            radarCacheDir.listFiles()?.forEach { file ->
                if (file.lastModified() < cutoff || file.length() == 0L || file.name.endsWith(".tmp")) {
                    file.delete()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error cleaning radar cache", e)
        }
    }

    private suspend fun fetchRadar(url: String, timestamp: Long): TimeFrame? {
        return try {
            val fileName = url.substringAfterLast("/")
            val cachedFile = File(radarCacheDir, fileName)
            val cutoff = System.currentTimeMillis() - CACHE_TTL_MS

            val bitmap: Bitmap = if (cachedFile.exists() && cachedFile.length() > 0 && cachedFile.lastModified() >= cutoff) {
                BitmapFactory.decodeFile(cachedFile.absolutePath) ?: run {
                    cachedFile.delete()
                    downloadAndCacheRadar(url, cachedFile)
                }
            } else {
                downloadAndCacheRadar(url, cachedFile)
            } ?: return null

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
            val tempFile = File(radarCacheDir, "${targetFile.name}.${System.nanoTime()}.tmp")
            runCatching {
                tempFile.writeBytes(bytes)
                if (!tempFile.renameTo(targetFile)) {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                }
            }.onFailure {
                tempFile.delete()
            }
            bitmap
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w(TAG, "Failed downloading radar image $url: ${e.message}")
            null
        }
    }
}
