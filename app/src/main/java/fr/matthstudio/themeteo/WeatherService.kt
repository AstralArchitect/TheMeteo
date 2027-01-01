/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo

import android.content.Context
import android.os.Parcelable
import android.util.Log
import fr.matthstudio.themeteo.data.CityNameDiskCache
import fr.matthstudio.themeteo.data.LocalDateSerializer
import fr.matthstudio.themeteo.data.LocalDateTimeSerializer
import fr.matthstudio.themeteo.data.VigilanceDomainProvider
import fr.matthstudio.themeteo.emagram.AromeAltMetadata
import fr.matthstudio.themeteo.forecastMainActivity.toUtcLocalDateTime
import fr.matthstudio.themeteo.proto.AltProfileMeteoPayload
import fr.matthstudio.themeteo.proto.ExtendedForecastPointPayload
import fr.matthstudio.themeteo.proto.ShortTermPointPayload
import fr.matthstudio.themeteo.telemetry.TelemetryManager
import fr.matthstudio.themeteo.utilClasses.AirQualityForecastResponse
import fr.matthstudio.themeteo.utilClasses.AirQualityInfo
import fr.matthstudio.themeteo.utilClasses.AirQualityLocation
import fr.matthstudio.themeteo.utilClasses.AirQualityPeriod
import fr.matthstudio.themeteo.utilClasses.AirQualityRequest
import fr.matthstudio.themeteo.utilClasses.AlertStep
import fr.matthstudio.themeteo.utilClasses.MeshFormulaEvaluator
import fr.matthstudio.themeteo.utilClasses.MeteoFranceRainResponse
import fr.matthstudio.themeteo.utilClasses.PhenomenonAlert
import fr.matthstudio.themeteo.utilClasses.PollenResponse
import fr.matthstudio.themeteo.utilClasses.VigilanceInfos
import fr.matthstudio.themeteo.utilClasses.VigilanceMapResponse
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logger
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.prepareGet
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.readBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentLength
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.util.concurrent.CancellationException
import java.util.concurrent.ConcurrentHashMap
import fr.matthstudio.themeteo.utilClasses.round
import fr.matthstudio.themeteo.utilClasses.roundToInt
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.parcelize.Parcelize
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Cache

private const val MAPS_GATEWAY_URL = "gateway.19374629.xyz"

// --- DATA CLASSES ---
@Serializable
data class PrecipitationData(
    val precipitation: Double?, // en mm
    val precipitationProbability: Int?, // en %
    val rain: Double?, // en mm
    val snowfall: Double?, // en cm
    val snowDepth: Int?, // en m
)

@Serializable
data class SkyInfoData(
    val cloudcoverTotal: Int?, // en %
    val cloudcoverLow: Int?,
    val cloudcoverMid: Int?,
    val cloudcoverHigh: Int?,
    val shortwaveRadiation: Double?, // en W/m^2
    val directRadiation: Double?, // en W/m^2
    val diffuseRadiation: Double?, // en W/m^2
    val opacity: Int?, // en %
    val uvIndex: Int?, // index UV
    val visibility: Int?, // en km
)

@Parcelize
@Serializable
data class WindData(
    val windspeed: Double?,
    val windGusts: Double?,
    val windDirection: Double?,
) : Parcelable

@Serializable
data class AllHourlyVarsReading(
    @Serializable(with = LocalDateTimeSerializer::class)
    val time: LocalDateTime,
    val temperature: Double?,
    val apparentTemperature: Double?,
    val precipitationData: PrecipitationData,
    val skyInfo: SkyInfoData,
    val wind: WindData,
    val pressure: Int?,
    val humidity: Int?,
    val dewpoint: Double?,
    val wmo: Int?,
    val ensembleStats: Map<String, EnsembleStat>? = null,
    val wmoEnsemble: WmoEnsembleStat? = null
)

@Parcelize
@Serializable
data class DailyReading(
    @Serializable(with = LocalDateSerializer::class)
    val date: LocalDate,
    val maxTemperature: Double?,
    val minTemperature: Double?,
    val precipitation: Double?,
    val maxWind: WindData,
    val maxUvIndex: Int?,
    val wmo: Int?,
    val sunset: String,
    val sunrise: String,
    val wmoEnsemble: WmoEnsembleStat? = null
) : Parcelable

@Parcelize
data class MinutelyReading(
    val time: LocalDateTime,
    val snowfall: Double?,
    val rain: Double?
) : Parcelable


@Serializable
data class CurrentWeatherReading(
    val temperature: Double?,
    val wmo: Int
)

@Serializable
data class GeocodingResponse(val results: List<GeocodingResult>? = null)

@Serializable
data class GeocodingResult(
    val id: Int = 0,
    val name: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    @SerialName("country_code") val countryCode: String? = null,
    val country: String? = null,
    @SerialName("admin1") val region: String? = null,
    val timezone: String? = null
)

sealed class SearchState {
    object Idle : SearchState()
    object Loading : SearchState()
    data class Success(val results: List<GeocodingResult>) : SearchState()
    data class Error(val message: String) : SearchState()
    object Empty : SearchState()
}

fun Double?.nanToNull(): Double? {
    return if (this == null || this.isNaN()) null else this
}

@Serializable
data class VersionPolicyInfo(
    @SerialName("min_build") val minBuild: Int? = null,
    @SerialName("max_build") val maxBuild: Int? = null,
    @SerialName("min_version_code") val minVersionCode: Int? = null,
    @SerialName("blocked_version_codes") val blockedVersionCodes: List<Int> = emptyList(),
    @SerialName("gcu_url") val gcuUrl: String? = null,
    @SerialName("terms_url") val termsUrl: String? = null,
    @SerialName("privacy_policy_url") val privacyPolicyUrl: String? = null,
    @SerialName("last_gcu_update") val lastGcuUpdate: String? = null,
    @SerialName("last_privacy_policy_update") val lastPrivacyPolicyUpdate: String? = null
)

data class ResolvedPolicyInfo(
    val gcuUrl: String,
    val privacyPolicyUrl: String,
    val lastGcuUpdate: String,
    val lastPrivacyPolicyUpdate: String
)

@Serializable(with = PolicyUpdateInfoSerializer::class)
data class PolicyUpdateInfo(
    val minVersionCode: Int? = null,
    val blockedVersionCodes: List<Int> = emptyList(),
    val lastGcuUpdate: String? = null,
    val lastPrivacyPolicyUpdate: String? = null,
    val gcuUrl: String? = null,
    val privacyPolicyUrl: String? = null,
    val versionList: List<VersionPolicyInfo> = emptyList(),
    val versionMap: Map<String, VersionPolicyInfo> = emptyMap()
) {
    fun isUpdateRequired(versionCode: Int): Boolean {
        // 1. Check top level requirements
        if (minVersionCode != null && versionCode < minVersionCode) return true
        if (versionCode in blockedVersionCodes) return true

        // 2. Check version map rules if key matches
        for ((key, info) in versionMap) {
            if (matchesKey(key, versionCode)) {
                if (info.minVersionCode != null && versionCode < info.minVersionCode) return true
                if (versionCode in info.blockedVersionCodes) return true
            }
        }

        // 3. Check version list rules if bounds match
        for (info in versionList) {
            val minOk = info.minBuild == null || versionCode >= info.minBuild
            val maxOk = info.maxBuild == null || versionCode <= info.maxBuild
            if (minOk && maxOk) {
                if (info.minVersionCode != null && versionCode < info.minVersionCode) return true
                if (versionCode in info.blockedVersionCodes) return true
            }
        }

        return false
    }

    fun getPolicyForVersion(versionCode: Int): ResolvedPolicyInfo? {
        // 1. Check version map if present (e.g. ">780", "<=780")
        for ((key, info) in versionMap) {
            if (matchesKey(key, versionCode)) {
                val gUrl = info.gcuUrl ?: info.termsUrl ?: gcuUrl ?: return null
                val pUrl = info.privacyPolicyUrl ?: privacyPolicyUrl ?: gUrl
                val lastGcu = info.lastGcuUpdate ?: lastGcuUpdate ?: return null
                val lastPriv = info.lastPrivacyPolicyUpdate ?: lastPrivacyPolicyUpdate ?: return null
                return ResolvedPolicyInfo(
                    gcuUrl = gUrl,
                    privacyPolicyUrl = pUrl,
                    lastGcuUpdate = lastGcu,
                    lastPrivacyPolicyUpdate = lastPriv
                )
            }
        }

        // 2. Check version list if present
        for (info in versionList) {
            val minOk = info.minBuild == null || versionCode >= info.minBuild
            val maxOk = info.maxBuild == null || versionCode <= info.maxBuild
            if (minOk && maxOk) {
                val gUrl = info.gcuUrl ?: info.termsUrl ?: gcuUrl ?: return null
                val pUrl = info.privacyPolicyUrl ?: privacyPolicyUrl ?: gUrl
                val lastGcu = info.lastGcuUpdate ?: lastGcuUpdate ?: return null
                val lastPriv = info.lastPrivacyPolicyUpdate ?: lastPrivacyPolicyUpdate ?: return null
                return ResolvedPolicyInfo(
                    gcuUrl = gUrl,
                    privacyPolicyUrl = pUrl,
                    lastGcuUpdate = lastGcu,
                    lastPrivacyPolicyUpdate = lastPriv
                )
            }
        }

        // 3. Check top level if present
        if (lastGcuUpdate != null && lastPrivacyPolicyUpdate != null) {
            val gUrl = gcuUrl ?: return null
            val pUrl = privacyPolicyUrl ?: gUrl
            return ResolvedPolicyInfo(
                gcuUrl = gUrl,
                privacyPolicyUrl = pUrl,
                lastGcuUpdate = lastGcuUpdate,
                lastPrivacyPolicyUpdate = lastPrivacyPolicyUpdate
            )
        }

        return null
    }

    private fun matchesKey(key: String, versionCode: Int): Boolean {
        return when {
            key.startsWith(">=") -> versionCode >= (key.substring(2).trim().toIntOrNull() ?: Int.MIN_VALUE)
            key.startsWith(">") -> versionCode > (key.substring(1).trim().toIntOrNull() ?: Int.MIN_VALUE)
            key.startsWith("<=") -> versionCode <= (key.substring(2).trim().toIntOrNull() ?: Int.MAX_VALUE)
            key.startsWith("<") -> versionCode < (key.substring(1).trim().toIntOrNull() ?: Int.MAX_VALUE)
            key.toIntOrNull() != null -> versionCode == key.toInt()
            else -> false
        }
    }
}

object PolicyUpdateInfoSerializer : KSerializer<PolicyUpdateInfo> {
    override val descriptor: SerialDescriptor =
        buildClassSerialDescriptor("fr.matthstudio.themeteo.PolicyUpdateInfo")

    override fun serialize(encoder: Encoder, value: PolicyUpdateInfo) {
        val jsonEncoder = encoder as? JsonEncoder ?: throw SerializationException("Expected JsonEncoder")
        val map = mutableMapOf<String, JsonElement>()
        value.minVersionCode?.let { map["min_version_code"] = JsonPrimitive(it) }
        if (value.blockedVersionCodes.isNotEmpty()) {
            map["blocked_version_codes"] = JsonArray(value.blockedVersionCodes.map { JsonPrimitive(it) })
        }
        value.lastGcuUpdate?.let { map["last_gcu_update"] = JsonPrimitive(it) }
        value.lastPrivacyPolicyUpdate?.let { map["last_privacy_policy_update"] = JsonPrimitive(it) }
        value.gcuUrl?.let { map["gcu_url"] = JsonPrimitive(it) }
        value.privacyPolicyUrl?.let { map["privacy_policy_url"] = JsonPrimitive(it) }
        jsonEncoder.encodeJsonElement(JsonObject(map))
    }

    override fun deserialize(decoder: Decoder): PolicyUpdateInfo {
        val jsonDecoder = decoder as? JsonDecoder ?: throw SerializationException("Expected JsonDecoder")
        val element = jsonDecoder.decodeJsonElement()
        if (element !is JsonObject) return PolicyUpdateInfo()

        val json = jsonDecoder.json

        val minVersionCode = element["min_version_code"]?.jsonPrimitive?.intOrNull
            ?: element["min_version"]?.jsonPrimitive?.intOrNull
        val blockedVersionCodes = (element["blocked_version_codes"] as? JsonArray)
            ?.mapNotNull { it.jsonPrimitive.intOrNull } ?: emptyList()

        val lastGcu = element["last_gcu_update"]?.jsonPrimitive?.contentOrNull
        val lastPrivacy = element["last_privacy_policy_update"]?.jsonPrimitive?.contentOrNull
        val gcuUrl = element["gcu_url"]?.jsonPrimitive?.contentOrNull ?: element["terms_url"]?.jsonPrimitive?.contentOrNull
        val privacyUrl = element["privacy_policy_url"]?.jsonPrimitive?.contentOrNull

        var versionList = emptyList<VersionPolicyInfo>()
        var versionMap = emptyMap<String, VersionPolicyInfo>()

        element["versions"]?.let { vElement ->
            when (vElement) {
                is JsonArray -> {
                    versionList = json.decodeFromJsonElement(ListSerializer(VersionPolicyInfo.serializer()), vElement)
                }
                is JsonObject -> {
                    versionMap = json.decodeFromJsonElement(MapSerializer(String.serializer(), VersionPolicyInfo.serializer()), vElement)
                }
                else -> {}
            }
        }

        return PolicyUpdateInfo(
            minVersionCode = minVersionCode,
            blockedVersionCodes = blockedVersionCodes,
            lastGcuUpdate = lastGcu,
            lastPrivacyPolicyUpdate = lastPrivacy,
            gcuUrl = gcuUrl,
            privacyPolicyUrl = privacyUrl,
            versionList = versionList,
            versionMap = versionMap
        )
    }
}

@Serializable
data class CDNVariableMesh(
    @SerialName("mesh_type") val meshType: String = "variable_tile_1deg_0p1_0p5",
    @SerialName("tile_deg") val tileDeg: Double = 1.0,
    @SerialName("n_tiles_lat") val nTilesLat: Int = 180,
    @SerialName("n_tiles_lon") val nTilesLon: Int = 360,
    @SerialName("hr_step_deg") val hrStepDeg: Double = 0.1,
    @SerialName("hr_points_per_tile") val hrPointsPerTile: Int = 100,
    @SerialName("lr_step_deg") val lrStepDeg: Double = 0.5,
    @SerialName("lr_offsets_in_tile") val lrOffsetsInTile: List<Int> = listOf(2, 7),
    @SerialName("lr_points_per_tile") val lrPointsPerTile: Int = 4,
    @SerialName("bits_per_tile") val bitsPerTile: Int = 1,
    @SerialName("tier_points_per_tile") val tierPointsPerTile: List<Int>? = null,
    @SerialName("origin_lat") val originLat: Double = 90.0,
    @SerialName("origin_lon") val originLon: Double = -180.0,
    @SerialName("wrap_lon") val wrapLon: Boolean = true,
    @SerialName("total_points") val totalPoints: Int = 0,
    @SerialName("tile_mask_bitorder") val tileMaskBitorder: String = "little",
    @SerialName("tile_mask_bitset_b64") val tileMaskBitsetB64: String,
    @SerialName("lookup_program") val lookupProgram: String? = null,
    @SerialName("lookup_formula") val lookupFormula: String? = null
)

@Serializable
data class CDNMeteoMetadata(
    val format: String? = null,
    val model: String,
    val domain: String = "global",
    @SerialName("window_hours") val windowHours: Int? = null,
    @SerialName("window_offset_utc") val windowOffsetUtc: Int? = null,
    @SerialName("point_byte_size") val pointByteSize: Int,
    @SerialName("total_file_size_bytes") val totalFileSizeBytes: Long,
    @SerialName("total_points") val totalPoints: Int? = null,
    @SerialName("spatial_shape") val spatialShape: List<Int>? = null,
    val bounds: CDNMetadataBounds? = null,
    @SerialName("variable_mesh") val variableMesh: CDNVariableMesh? = null,
    @SerialName("n_steps") val nSteps: Int? = null,
    @SerialName("base_timestamp_utc") val baseTimestampUtc: Long? = null,
    @SerialName("base_datetime_utc") val baseDatetimeUtc: String? = null,
    @SerialName("reference_00z_timestamp_utc") val reference00zTimestampUtc: Long? = null,
    @SerialName("reference_00z_datetime_utc") val reference00zDatetimeUtc: String? = null,
    @SerialName("latest_run_datetime_utc") val latestRunDatetimeUtc: String,
    @SerialName("n_medium_steps") val nMediumSteps: Int? = null,
    @SerialName("min_hour_offset_from_00z") val minHourOffsetFrom00z: Int? = null,
    @SerialName("max_hour_offset_from_00z") val maxHourOffsetFrom00z: Int? = null,
    @SerialName("hour_offsets_from_00z") val hourOffsetsFrom00z: List<Int>? = null,
    @SerialName("has_aifs_long_term") val hasAifsLongTerm: Boolean? = null,
    @SerialName("aifs_days") val aifsDays: List<Int>? = null,
    @SerialName("version") val version: Int = 1,
    @SerialName("format_version") val formatVersion: Int? = null,
    @SerialName("aifs_steps_per_day") val aifsStepsPerDay: Int? = null
)

data class FetchedBinaryForecast<T>(
    val payload: T,
    val runUtc: LocalDateTime,
    val metadata: CDNMeteoMetadata
)

@Serializable
data class CDNMetadataBounds(
    @SerialName("lat_max") val latMax: Double,
    @SerialName("lat_min") val latMin: Double,
    @SerialName("lon_min") val lonMin: Double,
    @SerialName("lon_max") val lonMax: Double,
    val resolution: Double
) {
    fun contains(lat: Double, lon: Double): Boolean {
        return lat in latMin..latMax && lon in lonMin..lonMax
    }
}

class WeatherService(
    private val telemetryManager: TelemetryManager? = null,
    private val appContext: Context? = null,
    externalVigilanceDomainProvider: VigilanceDomainProvider? = null,
    private val isSharedInstance: Boolean = appContext != null
) {
    private data class TimedEntry<T>(val value: T, val timestampMs: Long)

    companion object {
        const val CDN_BASE_URL = "https://weatherdata.19374629.xyz"
        const val AROME_BIN_FILE = "arome_short_term.bin"
        const val AROME_META_FILE = "arome_short_term_metadata.json"
        const val ARPEGE_BIN_FILE = "arpege_short_term.bin"
        const val ARPEGE_META_FILE = "arpege_short_term_metadata.json"
        const val IFS_SHORT_BIN_FILE = "ifs_short_term_0p1.bin"
        const val IFS_SHORT_META_FILE = "ifs_short_term_0p1_metadata.json"
        const val IFS_MEDIUM_BIN_FILE = "ifs_medium_term_0p1.bin"
        const val IFS_MEDIUM_META_FILE = "ifs_medium_term_0p1_metadata.json"
        const val AROME_ALT_BIN_FILE = "arome_alt.bin"
        const val AROME_ALT_META_FILE = "arome_alt_metadata.json"
        const val AIFS_LONG_BIN_FILE = "aifs_long_term.bin"
        const val AIFS_LONG_META_FILE = "aifs_long_term_metadata.json"

        private const val VIGILANCE_TTL_MS = 15 * 60 * 1000L
        private const val AIR_QUALITY_TTL_MS = 30 * 60 * 1000L
        private const val ENV_FORECAST_TTL_MS = 60 * 60 * 1000L
        private const val RAIN_WITHIN_HOUR_TTL_MS = 4 * 60 * 1000L
        private const val METADATA_TTL_MS = 2 * 60 * 1000L
        private const val ARPEGE_FALLBACK_COOLDOWN_MS = 10 * 60 * 1000L
        private const val POLICY_TTL_MS = 30 * 60 * 1000L
        private const val NO_DEPT_SENTINEL = "__NONE__"
        private const val META_SLOT_AROME = "arome_short"
        private const val META_SLOT_AROME_ALT = "arome_alt"
        private const val META_SLOT_ARPEGE = "arpege_short"
        private const val META_SLOT_IFS_SHORT = "ifs_short_0p1"
        private const val META_SLOT_IFS_MEDIUM = "ifs_medium_0p1"
        private const val META_SLOT_AIFS_LONG = "aifs_long"

        private val metadataJson = Json {
            ignoreUnknownKeys = true
            prettyPrint = false
            coerceInputValues = true
        }

        private fun computeAromeIndex(lon: Double, lat: Double): Long {
            val rowY = ((55.4 - lat) / 0.025).roundToInt().coerceIn(0, 716)
            val colX = ((lon + 12.0) / 0.025).roundToInt().coerceIn(0, 1120)
            return rowY.toLong() * 1121L + colX.toLong()
        }

        private fun computeArpegeIndex(lon: Double, lat: Double): Long {
            val rowY = ((72.0 - lat) / 0.1).roundToInt().coerceIn(0, 520)
            val colX = ((lon + 32.0) / 0.1).roundToInt().coerceIn(0, 740)
            return rowY.toLong() * 741L + colX.toLong()
        }

        private fun computeGlobal0p25Index(lon: Double, lat: Double): Long {
            val rowY = ((90.0 - lat) / 0.25).roundToInt().coerceIn(0, 720)
            val rawCol = ((lon + 180.0) / 0.25).roundToInt()
            val colX = ((rawCol % 1440) + 1440) % 1440
            return rowY.toLong() * 1440L + colX.toLong()
        }

        fun computePointIndex(lon: Double, lat: Double, metadata: CDNMeteoMetadata): Long {
            val vm = metadata.variableMesh
            if (vm != null) {
                return MeshFormulaEvaluator.lookup(lat, lon, vm).pointIndex
            }
            val bounds = metadata.bounds
            val shape = metadata.spatialShape
            if (bounds != null && shape != null && shape.size >= 2) {
                val nLat = shape[0].coerceAtLeast(1)
                val nLon = shape[1].coerceAtLeast(1)
                val res = bounds.resolution
                val rowY = ((bounds.latMax - lat) / res).roundToInt().coerceIn(0, nLat - 1)
                val rawCol = ((lon - bounds.lonMin) / res).roundToInt()
                val wrapsGlobe = (nLon * res) >= 359.5
                val colX = if (wrapsGlobe) ((rawCol % nLon) + nLon) % nLon else rawCol.coerceIn(0, nLon - 1)
                return rowY.toLong() * nLon.toLong() + colX.toLong()
            }
            return when {
                metadata.model.equals("arome", ignoreCase = true) -> computeAromeIndex(lon, lat)
                metadata.model.equals("arpege", ignoreCase = true) -> computeArpegeIndex(lon, lat)
                else -> computeGlobal0p25Index(lon, lat)
            }
        }

        fun buildGridCacheKey(lon: Double, lat: Double, metadata: CDNMeteoMetadata): String {
            val idx = computePointIndex(lon, lat, metadata)
            val vm = metadata.variableMesh
            return if (vm != null) {
                val maskHash = vm.tileMaskBitsetB64.hashCode().toUInt().toString(16)
                "vm_${vm.totalPoints}_${maskHash}_$idx"
            } else if (metadata.spatialShape != null && metadata.spatialShape.size >= 2) {
                "reg_${metadata.model.lowercase()}_${metadata.spatialShape[0]}x${metadata.spatialShape[1]}_$idx"
            } else {
                "grid_${metadata.model.lowercase()}_$idx"
            }
        }

        fun getRangeForMetadata(lon: Double, lat: Double, metadata: CDNMeteoMetadata): Pair<Long, Long> {
            val pointIndex = computePointIndex(lon, lat, metadata)
            val size = metadata.pointByteSize.toLong()
            require(size > 0L) { "Invalid pointByteSize=$size for model=${metadata.model}" }
            val byteStart = pointIndex * size
            val byteEnd = byteStart + size - 1L
            require(byteStart >= 0L && (metadata.totalFileSizeBytes <= 0L || byteEnd < metadata.totalFileSizeBytes)) {
                "Computed byte range $byteStart-$byteEnd out of bounds (total=${metadata.totalFileSizeBytes}) for model=${metadata.model}"
            }
            return Pair(byteStart, byteEnd)
        }
    }

    data class GridPointLookup(
        val rowY: Int?,
        val colX: Int?,
        val pointIndex: Long,
        val binFileName: String,
        val metaFileName: String,
        val isVariableMesh: Boolean = false,
        val isHighRes: Boolean? = null,
        val resolutionDeg: Double? = null,
        val pointByteSize: Int? = null,
        val byteRange: String? = null
    )

    private val vigilanceDomainProvider by lazy {
        externalVigilanceDomainProvider ?: VigilanceDomainProvider(appContext)
    }

    // On définit la config une seule fois ici
    private val jsonParser = metadataJson

    private val client =
        HttpClient(OkHttp) {
            engine {
                config {
                    appContext?.let { ctx ->
                        cache(Cache(File(ctx.cacheDir, "okhttp_http_cache"), 20L * 1024L * 1024L))
                    }
                }
            }
            install(ContentNegotiation) {
                json(jsonParser)
            }
            install(HttpTimeout) {
                requestTimeoutMillis = 15000 // 15 secondes max
                connectTimeoutMillis = 10000
                socketTimeoutMillis = 15000
            }
            if (BuildConfig.DEBUG) {
                install(Logging) {
                    logger = object : Logger {
                        override fun log(message: String) {
                            Log.d("HTTP Client", message)
                        }
                    }
                    // LogLevel.INFO évite de sérialiser/afficher des réponses volumineuses en RAM
                    level = LogLevel.INFO
                }
            }
        }




    private val cityNameCache = ConcurrentHashMap<Pair<Double, Double>, String>()
    private val cityNameMutex = Mutex()
    private var cityNameDiskCache: CityNameDiskCache? = null

    private fun getOrCreateCityDiskCache(context: Context): CityNameDiskCache {
        return cityNameDiskCache ?: synchronized(this) {
            cityNameDiskCache ?: CityNameDiskCache(context.applicationContext).also {
                cityNameDiskCache = it
            }
        }
    }

    private val timezoneCache = ConcurrentHashMap<Pair<Double, Double>, String>()
    private val timezoneMutex = Mutex()
    private var timezoneDiskCache: CityNameDiskCache? = null

    private fun getOrCreateTimezoneDiskCache(context: Context): CityNameDiskCache {
        return timezoneDiskCache ?: synchronized(this) {
            timezoneDiskCache ?: CityNameDiskCache(
                context.applicationContext,
                fileName = "timezones_lru.json",
                includeLanguage = false
            ).also {
                timezoneDiskCache = it
            }
        }
    }

    fun getCachedTimezone(latitude: Double, longitude: Double): String? {
        val key = Pair(roundCoord2(latitude), roundCoord2(longitude))
        return timezoneCache[key]
    }

    private val departmentCodeCache = ConcurrentHashMap<Pair<Double, Double>, String>()

    private val airQualityCache = ConcurrentHashMap<Pair<Double, Double>, TimedEntry<AirQualityInfo>>()
    private val airQualityForecastCache = ConcurrentHashMap<Pair<Double, Double>, TimedEntry<AirQualityForecastResponse>>()
    private val pollenCache = ConcurrentHashMap<Pair<Double, Double>, TimedEntry<PollenResponse>>()
    private val rainWithinHourCache = ConcurrentHashMap<Pair<Double, Double>, TimedEntry<MeteoFranceRainResponse>>()

    private val vigilanceMutex = Mutex()
    private var cachedVigilanceMap: TimedEntry<VigilanceMapResponse>? = null

    private val metadataMutex = Mutex()
    private var cachedAromeMeta: TimedEntry<CDNMeteoMetadata>? = null
    private var cachedArpegeMeta: TimedEntry<CDNMeteoMetadata>? = null
    private var cachedIfsMeta: TimedEntry<CDNMeteoMetadata>? = null
    private var cachedMediumMeta: TimedEntry<CDNMeteoMetadata>? = null
    private var cachedLongMeta: TimedEntry<CDNMeteoMetadata>? = null
    private val aromeAltMetaMutex = Mutex()
    private var cachedAromeAltMeta: TimedEntry<AromeAltMetadata>? = null
    private val elevationCache = ConcurrentHashMap<Pair<Double, Double>, Float>()

    @Volatile
    private var lastKnownAromeMeta: CDNMeteoMetadata? = loadMetadataSnapshot(META_SLOT_AROME)
    @Volatile
    private var lastKnownAromeAltMeta: AromeAltMetadata? = loadAromeAltMetadataSnapshot()
    @Volatile
    private var lastKnownArpegeMeta: CDNMeteoMetadata? = loadMetadataSnapshot(META_SLOT_ARPEGE)
    @Volatile
    private var lastKnownIfsShortMeta: CDNMeteoMetadata? = loadMetadataSnapshot(META_SLOT_IFS_SHORT)
    @Volatile
    private var lastKnownIfsMediumMeta: CDNMeteoMetadata? = loadMetadataSnapshot(META_SLOT_IFS_MEDIUM)
    @Volatile
    private var lastKnownAifsLongMeta: CDNMeteoMetadata? = loadMetadataSnapshot(META_SLOT_AIFS_LONG)
    @Volatile
    private var arpegeFallbackUntilMs: Long = 0L

    private fun getMetadataSnapshotDir(): File? {
        val ctx = appContext ?: return null
        return File(ctx.cacheDir, "cdn_meta_v2").apply { if (!exists()) mkdirs() }
    }

    private fun persistMetadataSnapshot(slot: String, meta: CDNMeteoMetadata) {
        try {
            val dir = getMetadataSnapshotDir() ?: return
            val target = File(dir, "$slot.json")
            val tmp = File(dir, "$slot.json.tmp")
            tmp.writeText(metadataJson.encodeToString(CDNMeteoMetadata.serializer(), meta))
            if (!tmp.renameTo(target)) {
                target.writeText(tmp.readText())
                tmp.delete()
            }
        } catch (e: Exception) {
            Log.w("WeatherService", "Unable to persist metadata snapshot for $slot: ${e.message}")
        }
    }

    private fun persistAromeAltMetadataSnapshot(meta: AromeAltMetadata) {
        try {
            val dir = getMetadataSnapshotDir() ?: return
            val target = File(dir, "$META_SLOT_AROME_ALT.json")
            val tmp = File(dir, "$META_SLOT_AROME_ALT.json.tmp")
            tmp.writeText(metadataJson.encodeToString(AromeAltMetadata.serializer(), meta))
            if (!tmp.renameTo(target)) {
                target.writeText(tmp.readText())
                tmp.delete()
            }
        } catch (e: Exception) {
            Log.w("WeatherService", "Unable to persist arome_alt metadata snapshot: ${e.message}")
        }
    }

    private fun loadAromeAltMetadataSnapshot(): AromeAltMetadata? {
        return try {
            val dir = getMetadataSnapshotDir() ?: return null
            val file = File(dir, "$META_SLOT_AROME_ALT.json")
            if (!file.exists()) return null
            val text = file.readText()
            if (text.isBlank()) {
                file.delete()
                null
            } else {
                metadataJson.decodeFromString(AromeAltMetadata.serializer(), text)
            }
        } catch (e: Exception) {
            Log.w("WeatherService", "Corrupt arome_alt metadata snapshot, deleting: ${e.message}")
            runCatching { getMetadataSnapshotDir()?.let { File(it, "$META_SLOT_AROME_ALT.json").delete() } }
            null
        }
    }

    private fun loadMetadataSnapshot(slot: String): CDNMeteoMetadata? {
        return try {
            val dir = getMetadataSnapshotDir() ?: return null
            val file = File(dir, "$slot.json")
            if (!file.exists()) return null
            val text = file.readText()
            if (text.isBlank()) {
                file.delete()
                null
            } else {
                metadataJson.decodeFromString(CDNMeteoMetadata.serializer(), text)
            }
        } catch (e: Exception) {
            Log.w("WeatherService", "Corrupt metadata snapshot for $slot, deleting: ${e.message}")
            runCatching { getMetadataSnapshotDir()?.let { File(it, "$slot.json").delete() } }
            null
        }
    }

    private fun getKnownAromeMetadata(): CDNMeteoMetadata? = cachedAromeMeta?.value ?: lastKnownAromeMeta
    private fun getKnownAromeAltMetadata(): AromeAltMetadata? = cachedAromeAltMeta?.value ?: lastKnownAromeAltMeta
    private fun getKnownArpegeMetadata(): CDNMeteoMetadata? = cachedArpegeMeta?.value ?: lastKnownArpegeMeta
    private fun getKnownIfsShortMetadata(): CDNMeteoMetadata? = cachedIfsMeta?.value ?: lastKnownIfsShortMeta
    private fun getKnownMediumMetadata(): CDNMeteoMetadata? = cachedMediumMeta?.value ?: lastKnownIfsMediumMeta
    private fun getKnownLongMetadata(): CDNMeteoMetadata? = cachedLongMeta?.value ?: lastKnownAifsLongMeta

    private val policyMutex = Mutex()
    private var cachedPolicyInfo: TimedEntry<PolicyUpdateInfo>? = null

    fun clearVolatileCaches() {
        cachedAromeMeta = null
        cachedAromeAltMeta = null
        cachedArpegeMeta = null
        cachedIfsMeta = null
        cachedMediumMeta = null
        cachedLongMeta = null
        arpegeFallbackUntilMs = 0L
        cachedVigilanceMap = null
        airQualityCache.clear()
        airQualityForecastCache.clear()
        pollenCache.clear()
        rainWithinHourCache.clear()
    }

    private fun roundCoord2(value: Double): Double = round(value * 100.0) / 100.0
    private fun roundCoord3(value: Double): Double = round(value * 1000.0) / 1000.0

    suspend fun searchCity(query: String): List<GeocodingResult>? {
        if (query.isBlank()) return emptyList()
        return try {
            val response = client.get("https://geocoding-api.open-meteo.com/v1/search") {
                parameter("name", query)
                parameter("count", 10)
                parameter("language", "fr")
                parameter("format", "json")
            }.body<GeocodingResponse>()
            response.results ?: emptyList()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e("Geocoder", "Erreur de géocodage : ${e.message}")
            telemetryManager?.logException(e)
            null
        }
    }
    
    suspend fun getAirQuality(latitude: Double, longitude: Double, context: Context): AirQualityInfo? {
        val key = Pair(roundCoord2(latitude), roundCoord2(longitude))
        val now = System.currentTimeMillis()
        airQualityCache[key]?.takeIf { now - it.timestampMs < AIR_QUALITY_TTL_MS }?.let { return it.value }

        val url = "https://$MAPS_GATEWAY_URL/airquality/v1/currentConditions:lookup"



        return try {
            val response = client.post(url) {



                // On envoie la position dans le corps de la requête (POST)
                setBody(
                    AirQualityRequest(
                        location = AirQualityLocation(latitude, longitude),
                        extraComputations = listOf(
                            "LOCAL_AQI",
                            "HEALTH_RECOMMENDATIONS",
                            "DOMINANT_POLLUTANT_CONCENTRATION",
                            "POLLUTANT_CONCENTRATION"
                        ),
                        languageCode = java.util.Locale.getDefault().language
                    )
                )
                // Ktor s'occupe de la sérialisation en JSON grâce au plugin ContentNegotiation
                contentType(ContentType.Application.Json)
            }

            if (response.status.value == 200) {
                val result = response.body<AirQualityInfo>()
                airQualityCache[key] = TimedEntry(result, now)
                result
            } else {
                val errorBody = response.body<String>()
                Log.e("AirQuality", "Erreur API Google : ${response.status} - $errorBody")
                telemetryManager?.logEvent("api_error", mapOf("api" to "google-air-quality", "status" to response.status.value, "error" to errorBody))
                null
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e("AirQuality", "Exception lors de la récupération de la qualité de l'air : ${e.message}")
            telemetryManager?.logException(e)
            null
        }
    }

    suspend fun getAirQualityForecast(latitude: Double, longitude: Double, context: Context): AirQualityForecastResponse? {
        val key = Pair(roundCoord2(latitude), roundCoord2(longitude))
        val now = System.currentTimeMillis()
        airQualityForecastCache[key]?.takeIf { now - it.timestampMs < ENV_FORECAST_TTL_MS }?.let { return it.value }

        val url = "https://$MAPS_GATEWAY_URL/airquality/v1/forecast:lookup"
        val nowUtc = java.time.ZonedDateTime.now(java.time.ZoneOffset.UTC).withMinute(0).withSecond(0).withNano(0)
        // Google Air Quality Forecast requiert strictement que startTime soit dans le futur (prochaine heure UTC)
        val startTimeStr = nowUtc.plusHours(1).format(java.time.format.DateTimeFormatter.ISO_INSTANT)
        val endTimeStr = nowUtc.plusHours(72).format(java.time.format.DateTimeFormatter.ISO_INSTANT)



        return try {
            val response = client.post(url) {



                setBody(
                    AirQualityRequest(
                        location = AirQualityLocation(latitude, longitude),
                        extraComputations = listOf(
                            "LOCAL_AQI",
                            "HEALTH_RECOMMENDATIONS",
                            "DOMINANT_POLLUTANT_CONCENTRATION",
                            "POLLUTANT_CONCENTRATION"
                        ),
                        period = AirQualityPeriod(
                            startTime = startTimeStr,
                            endTime = endTimeStr
                        ),
                        pageSize = 72,
                        languageCode = java.util.Locale.getDefault().language
                    )
                )
                contentType(ContentType.Application.Json)
            }

            if (response.status.value == 200) {
                val result = response.body<AirQualityForecastResponse>()
                airQualityForecastCache[key] = TimedEntry(result, now)
                result
            } else {
                val errorBody = response.body<String>()
                Log.e("AirQuality", "Erreur API Google Forecast : ${response.status} - $errorBody")
                null
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e("AirQuality", "Exception lors de la récupération des prévisions d'air : ${e.message}")
            null
        }
    }

    suspend fun getCityNameFromCoords(latitude: Double, longitude: Double, context: Context): String? {
        val key = Pair(roundCoord2(latitude), roundCoord2(longitude))
        cityNameCache[key]?.let { return it }

        return cityNameMutex.withLock {
            cityNameCache[key]?.let { return@withLock it }

            val diskCache = getOrCreateCityDiskCache(context)
            val diskCached = diskCache.get(latitude, longitude)
            if (diskCached != null) {
                cityNameCache[key] = diskCached
                return@withLock diskCached
            }

            val url = "https://$MAPS_GATEWAY_URL/maps/api/geocode/json"

            try {
                val response = client.get(url) {
                    parameter("latlng", "$latitude,$longitude")
    
                    parameter("language", java.util.Locale.getDefault().language)
                    parameter("result_type", "locality|sublocality|administrative_area_level_1|administrative_area_level_2")

    
                }
                if (response.status.value == 200) {
                    val geocodingResponse = response.body<GoogleGeocodingResponse>()
                    if (geocodingResponse.status == "OK" && geocodingResponse.results.isNotEmpty()) {
                        val components = geocodingResponse.results.first().addressComponents
                        val name = components.find { "locality" in it.types }?.longName
                            ?: components.find { "sublocality" in it.types }?.longName
                            ?: components.find { "administrative_area_level_2" in it.types }?.longName
                            ?: components.find { "administrative_area_level_1" in it.types }?.longName
                        if (name != null) {
                            cityNameCache[key] = name
                            diskCache.put(latitude, longitude, name)
                        }
                        name
                    } else null
                } else null
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                telemetryManager?.logException(e)
                null
            }
        }
    }

    /**
     * Résout le fuseau horaire IANA (ex: "Europe/Paris", "Asia/Tokyo") pour des coordonnées données.
     */
    suspend fun getTimezoneFromCoords(latitude: Double, longitude: Double, context: Context): String? {
        val key = Pair(roundCoord2(latitude), roundCoord2(longitude))
        timezoneCache[key]?.let { return it }

        return timezoneMutex.withLock {
            timezoneCache[key]?.let { return@withLock it }

            val diskCache = getOrCreateTimezoneDiskCache(context)
            val diskCached = diskCache.get(latitude, longitude)
            if (diskCached != null) {
                val isValid = runCatching { java.time.ZoneId.of(diskCached) }.isSuccess
                if (isValid) {
                    timezoneCache[key] = diskCached
                    return@withLock diskCached
                }
            }

            try {
                val response = client.get("https://api.open-meteo.com/v1/forecast") {
                    parameter("latitude", latitude)
                    parameter("longitude", longitude)
                    parameter("timezone", "auto")
                    parameter("forecast_days", 1)
                }
                if (response.status.value == 200) {
                    val bodyText = response.bodyAsText()
                    val jsonObj = jsonParser.parseToJsonElement(bodyText) as? JsonObject
                    val tz = jsonObj?.get("timezone")?.jsonPrimitive?.contentOrNull
                    if (!tz.isNullOrBlank() && runCatching { java.time.ZoneId.of(tz) }.isSuccess) {
                        timezoneCache[key] = tz
                        diskCache.put(latitude, longitude, tz)
                        tz
                    } else null
                } else null
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.e("WeatherService", "Erreur lors de la récupération du fuseau horaire : ${e.message}")
                null
            }
        }
    }

    /**
     * Récupère les prévisions de pollen auprès de l'API Google Maps Pollen.
     */
    suspend fun getPollenForecast(latitude: Double, longitude: Double, context: Context): PollenResponse? {
        val key = Pair(roundCoord2(latitude), roundCoord2(longitude))
        val now = System.currentTimeMillis()
        pollenCache[key]?.takeIf { now - it.timestampMs < ENV_FORECAST_TTL_MS }?.let { return it.value }

        // L'endpoint pour les prévisions (forecast)
        val url = "https://$MAPS_GATEWAY_URL/pollen/v1/forecast:lookup"

        // Réutilisation de la sécurité SHA-1 et package name comme pour l'Air Quality



        return try {
            val response = client.get(url) {
                // Paramètres de l'API Google

                parameter("location.latitude", latitude)
                parameter("location.longitude", longitude)
                parameter("days", 3) // Nombre de jours de prévisions (1 à 5)
                parameter("languageCode", java.util.Locale.getDefault().language)
                parameter("plantsDescription", "true")

                // Headers de sécurité pour restreindre l'usage de la clé API à votre app


            }

            if (response.status.value == 200) {
                val result = response.body<PollenResponse>()
                pollenCache[key] = TimedEntry(result, now)
                result
            } else {
                val errorBody = response.body<String>()
                Log.e("PollenAPI", "Erreur API Google : ${response.status} - $errorBody")
                telemetryManager?.logEvent("api_error", mapOf("api" to "google-pollen", "status" to response.status.value, "error" to errorBody))
                null
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e("PollenAPI", "Exception lors de la récupération des données pollen : ${e.message}")
            telemetryManager?.logException(e)
            null
        }
    }

    /**
     * Récupère la carte nationale de vigilance Météo-France avec mise en cache mémoire + disque (15 min),
     * afin de ne pas retélécharger le fichier national complet pour chaque ville ou réveil du Worker.
     */
    private suspend fun getNationalVigilanceMap(): VigilanceMapResponse? = vigilanceMutex.withLock {
        val now = System.currentTimeMillis()
        cachedVigilanceMap?.takeIf { now - it.timestampMs < VIGILANCE_TTL_MS }?.let {
            return@withLock it.value
        }

        val diskFile = appContext?.let { File(it.cacheDir, "vigilance_encours_cache.json") }
        if (diskFile != null && diskFile.exists() && now - diskFile.lastModified() < VIGILANCE_TTL_MS) {
            runCatching {
                val cached = jsonParser.decodeFromString<VigilanceMapResponse>(diskFile.readText())
                cachedVigilanceMap = TimedEntry(cached, diskFile.lastModified())
                return@withLock cached
            }.onFailure {
                diskFile.delete()
            }
        }

        val url = "https://public-api.meteofrance.fr/public/DPVigilance/v1/cartevigilance/encours"
        val apiKey = BuildConfig.METEO_FRANCE_VIGILANCE_API_KEY

        try {
            val response = client.get(url) {
                header("accept", "*/*")
                header("apikey", apiKey)
            }

            if (response.status.value == 200) {
                val fullResponse = response.body<VigilanceMapResponse>()
                cachedVigilanceMap = TimedEntry(fullResponse, now)
                if (diskFile != null) {
                    runCatching { diskFile.writeText(jsonParser.encodeToString(fullResponse)) }
                }
                fullResponse
            } else {
                val errorBody = response.body<String>()
                Log.e("WeatherService", "Erreur API Carte Vigilance : ${response.status} - $errorBody")
                telemetryManager?.logEvent("api_error", mapOf("api" to "meteo-france-vigilance", "status" to response.status.value, "error" to errorBody))
                cachedVigilanceMap?.value
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e("WeatherService", "Exception lors de la récupération de la carte vigilance", e)
            telemetryManager?.logException(e)
            cachedVigilanceMap?.value
        }
    }

    /**
     * Récupère les textes de vigilance spécifiques au département de l'utilisateur.
     */
    suspend fun getVigilanceForLocation(lat: Double, lon: Double): VigilanceInfos? {
        val departmentCode = getDepartmentCodeFromLocation(lat, lon) ?: return null
        val fullResponse = getNationalVigilanceMap() ?: return null

        return try {
            val now = OffsetDateTime.now()

            // 1. On récupère les périodes qui contiennent notre département
            val periodsWithDept = fullResponse.product.periods.mapNotNull { period ->
                val dept = period.timelaps.domainIds.find { it.domainId == departmentCode }
                if (dept != null) period to dept else null
            }

            // 2. Fusionner les alertes par phénomène
            val mergedAlerts = periodsWithDept
                .flatMap { (period, dept) ->
                    dept.phenomenonItems.map { it to period }
                }
                .filter { (phenom, _) -> phenom.phenomenonMaxColorId > 1 }
                .groupBy { (phenom, _) -> phenom.phenomenonId }
                .mapNotNull { (id, pairs) ->
                    // On traite chaque paire (PhenomenonItem, VigilancePeriod)
                    val steps = pairs.flatMap { (phenom, period) ->
                        if (phenom.timelapsItems.isEmpty()) {
                            // Si pas de timelaps détaillés (ex : Crues), on crée un step couvrant toute la période
                            listOf(AlertStep(period.beginValidityTime, period.endValidityTime, phenom.phenomenonMaxColorId))
                        } else {
                            phenom.timelapsItems.map { AlertStep(it.beginTime, it.endTime, it.colorId) }
                        }
                    }

                    // Filtrer les steps qui sont terminés
                    val filteredSteps = steps.filter {
                        try {
                            OffsetDateTime.parse(it.endTime).isAfter(now)
                        } catch (e: Exception) {
                            if (e is CancellationException) throw e
                            true
                        }
                    }.sortedBy { it.beginTime }

                    if (filteredSteps.isEmpty()) return@mapNotNull null

                    PhenomenonAlert(
                        phenomenonId = id,
                        maxColorId = filteredSteps.maxOf { it.colorId },
                        steps = filteredSteps
                    )
                }

            // 3. Déterminer le maxColorId global sur les alertes restantes (1 par défaut si vide)
            val globalMaxColor = mergedAlerts.maxOfOrNull { it.maxColorId } ?: 1

            VigilanceInfos(
                departmentCode = departmentCode,
                maxColorId = globalMaxColor,
                alerts = mergedAlerts
            )
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e("WeatherService", "Exception lors du traitement de la carte vigilance", e)
            telemetryManager?.logException(e)
            null
        }
    }

    /**
     * Récupère les prévisions de pluie dans l'heure de Météo-France.
     */
    suspend fun getRainWithinHour(
        lat: Double,
        lon: Double,
        forceRefresh: Boolean = false
    ): MeteoFranceRainResponse? {
        val key = Pair(roundCoord3(lat), roundCoord3(lon))
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            rainWithinHourCache[key]?.takeIf { now - it.timestampMs < RAIN_WITHIN_HOUR_TTL_MS }?.let {
                return it.value
            }
        }

        val url = "https://webservice.meteofrance.com/v3/rain"
        val token = "__Wj7dVSTjV9YGu1guveLyDq0g7S7TfTjaHBTPTpO0kj8__"

        return try {
            val response = client.get(url) {
                parameter("lat", lat)
                parameter("lon", lon)
                parameter("token", token)
            }

            if (response.status.value == 200) {
                val result = response.body<MeteoFranceRainResponse>()
                rainWithinHourCache[key] = TimedEntry(result, now)
                result
            } else {
                val errorBody = response.body<String>()
                Log.e("WeatherService", "Erreur API Rain Within Hour : ${response.status} - $errorBody")
                null
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e("WeatherService", "Exception lors de la récupération de la pluie dans l'heure : ${e.message}")
            null
        }
    }

    /**
     * Récupère le code du département pour des coordonnées (lat, lon).
     * Utilise l'intersection spatiale avec le GeoJSON officiel de Météo-France (avec enclaves fusionnées).
     */
    private suspend fun getDepartmentCodeFromLocation(lat: Double, lon: Double): String? {
        val key = Pair(roundCoord3(lat), roundCoord3(lon))
        departmentCodeCache[key]?.let { cached ->
            return if (cached == NO_DEPT_SENTINEL) null else cached
        }

        var lookupSucceeded = true
        try {
            val domainCode = vigilanceDomainProvider.getVigilanceDomain(lat, lon)
            if (!domainCode.isNullOrBlank()) {
                val formatted = formatDeptCode(domainCode)
                departmentCodeCache[key] = formatted
                Log.d("WeatherService", "Département trouvé via GeoJSON Météo-France : $formatted")
                return formatted
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            lookupSucceeded = false
            Log.e("WeatherService", "Erreur lors de la recherche spatiale du domaine de vigilance", e)
        }

        // Fallback secours : API Pluie Météo-France (/v3/rain), limité à la France métropolitaine / Corse
        if (lat in 41.0..51.5 && lon in -5.5..10.0) {
            try {
                val rainData = getRainWithinHour(lat, lon)
                val deptFromRain = rainData?.properties?.frenchDepartment
                if (!deptFromRain.isNullOrBlank()) {
                    val formatted = formatDeptCode(deptFromRain)
                    departmentCodeCache[key] = formatted
                    Log.d("WeatherService", "Département trouvé via Météo-France Rain API : $formatted")
                    return formatted
                } else if (rainData == null) {
                    lookupSucceeded = false
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                lookupSucceeded = false
                Log.e("WeatherService", "Erreur Météo-France Rain API", e)
            }
        }

        if (lookupSucceeded) {
            departmentCodeCache[key] = NO_DEPT_SENTINEL
        }
        return null
    }

    private fun formatDeptCode(dept: String): String {
        val trimmed = dept.trim()
        return if (trimmed.length == 1 && trimmed.all { it.isDigit() }) {
            "0$trimmed"
        } else {
            trimmed
        }
    }

    suspend fun getCurrentWeather(positions: List<Pair<Double, Double>>): Map<Pair<Double, Double>, CurrentWeatherReading>? {
        val apiUrl = "https://api.open-meteo.com/v1/forecast"

        try {
            val latitudes = positions.joinToString(",") { it.first.toString() }
            val longitudes = positions.joinToString(",") { it.second.toString() }
            val response = client.get(apiUrl) {
                parameter("latitude", latitudes)
                parameter("longitude", longitudes)
                parameter("current", "temperature_2m,weather_code")
            }

            // 1. Log le code de statut (200, 400, 500 ?)
            Log.d("WeatherService", "Status: ${response.status}")

            if (response.status.value == 200) {
                // 1. On récupère le corps en String brute
                val bodyText = response.body<String>()
                val jsonElement = jsonParser.parseToJsonElement(bodyText)

                // 2. On transforme en liste de WeatherApiResponse
                val apiResponses: List<WeatherApiResponse> = if (jsonElement is JsonArray) {
                    // C'est déjà une liste (plusieurs positions)
                    jsonParser.decodeFromJsonElement<List<WeatherApiResponse>>(jsonElement)
                } else {
                    // C'est un objet simple (une seule position), on le met dans une liste
                    listOf(jsonParser.decodeFromJsonElement<WeatherApiResponse>(jsonElement))
                }

                val results: MutableMap<Pair<Double, Double>, CurrentWeatherReading> = mutableMapOf()
                val parsedData = parseCurrentWeatherData(apiResponses) ?: return null
                if (parsedData.size != positions.size) return null
                for (i in parsedData.indices) {
                    results[positions[i]] = parsedData[i]
                }

                return results
            } else {
                val errorText = response.body<String>()
                Log.e("WeatherService", "Erreur API : $errorText")
                telemetryManager?.logEvent("api_error", mapOf("api" to "open-meteo-current", "status" to response.status.value, "error" to errorText))
                return null
            }

        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e("getCurrentWeather", "Erreur lors de la récupération des prévisions complètes: ${e.message}")
            telemetryManager?.logException(e)
            return null
        }
    }

    enum class ShortTermSource(val modelLabel: String) {
        IFS("IFS"),
        AROME("AROME"),
        ARPEGE("ARPEGE")
    }

    private fun sourceFromMetadata(meta: CDNMeteoMetadata, lon: Double, lat: Double): ShortTermSource {
        return when (meta.model.lowercase()) {
            "arome" -> ShortTermSource.AROME
            "arpege" -> ShortTermSource.ARPEGE
            "ifs", "ifs_0p1" -> ShortTermSource.IFS
            else -> resolveShortTermSource(lon, lat)
        }
    }

    private fun binFileForSource(source: ShortTermSource): String {
        return when (source) {
            ShortTermSource.AROME -> AROME_BIN_FILE
            ShortTermSource.ARPEGE -> ARPEGE_BIN_FILE
            ShortTermSource.IFS -> IFS_SHORT_BIN_FILE
        }
    }

    fun shouldUseARPEGE(lon: Double, lat: Double): Boolean {
        if (System.currentTimeMillis() < arpegeFallbackUntilMs) {
            return false
        }
        val bounds = getKnownArpegeMetadata()?.bounds
        return if (bounds != null) {
            bounds.contains(lat, lon)
        } else {
            lat in 20.0..72.0 && lon in -32.0..42.0
        }
    }

    fun resolveShortTermSource(lon: Double, lat: Double): ShortTermSource {
        return when {
            shouldUseAROME(lon, lat) -> ShortTermSource.AROME
            shouldUseARPEGE(lon, lat) -> ShortTermSource.ARPEGE
            else -> ShortTermSource.IFS
        }
    }

    private fun buildTierLookup(
        lon: Double,
        lat: Double,
        meta: CDNMeteoMetadata?,
        binFileName: String,
        metaFileName: String,
        isArome: Boolean,
        isArpege: Boolean = false
    ): GridPointLookup {
        val vm = meta?.variableMesh
        val index: Long
        val rowY: Int?
        val colX: Int?
        val isVariableMesh: Boolean
        val isHighRes: Boolean?
        val resolutionDeg: Double?

        if (vm != null) {
            val res = MeshFormulaEvaluator.lookup(lat, lon, vm)
            index = res.pointIndex
            rowY = null
            colX = null
            isVariableMesh = true
            isHighRes = res.isHighRes
            resolutionDeg = if (res.isHighRes) vm.hrStepDeg else vm.lrStepDeg
        } else if (isArome) {
            rowY = ((55.4 - lat) / 0.025).roundToInt().coerceIn(0, 716)
            colX = ((lon + 12.0) / 0.025).roundToInt().coerceIn(0, 1120)
            index = meta?.let { computePointIndex(lon, lat, it) } ?: computeAromeIndex(lon, lat)
            isVariableMesh = false
            isHighRes = null
            resolutionDeg = meta?.bounds?.resolution ?: 0.025
        } else if (isArpege && (meta?.bounds == null || meta.spatialShape == null || meta.spatialShape.size < 2)) {
            rowY = ((72.0 - lat) / 0.1).roundToInt().coerceIn(0, 520)
            colX = ((lon + 32.0) / 0.1).roundToInt().coerceIn(0, 740)
            index = meta?.let { computePointIndex(lon, lat, it) } ?: computeArpegeIndex(lon, lat)
            isVariableMesh = false
            isHighRes = null
            resolutionDeg = 0.1
        } else {
            val shape = meta?.spatialShape
            val bounds = meta?.bounds
            val resDeg = bounds?.resolution ?: 0.25
            if (bounds != null && shape != null && shape.size >= 2) {
                val nLat = shape[0].coerceAtLeast(1)
                val nLon = shape[1].coerceAtLeast(1)
                rowY = ((bounds.latMax - lat) / resDeg).roundToInt().coerceIn(0, nLat - 1)
                val rawCol = ((lon - bounds.lonMin) / resDeg).roundToInt()
                val wrapsGlobe = (nLon * resDeg) >= 359.5
                colX = if (wrapsGlobe) ((rawCol % nLon) + nLon) % nLon else rawCol.coerceIn(0, nLon - 1)
                index = computePointIndex(lon, lat, meta)
            } else {
                rowY = ((90.0 - lat) / 0.25).roundToInt().coerceIn(0, 720)
                colX = (((lon + 180.0) / 0.25).roundToInt() % 1440 + 1440) % 1440
                index = meta?.let { computePointIndex(lon, lat, it) } ?: computeGlobal0p25Index(lon, lat)
            }
            isVariableMesh = false
            isHighRes = null
            resolutionDeg = resDeg
        }

        val pointByteSize = meta?.pointByteSize?.takeIf { it > 0 }
        val byteRange = pointByteSize?.let { size ->
            val start = index * size.toLong()
            val end = start + size.toLong() - 1L
            "bytes=$start-$end"
        }

        return GridPointLookup(
            rowY = rowY,
            colX = colX,
            pointIndex = index,
            binFileName = binFileName,
            metaFileName = metaFileName,
            isVariableMesh = isVariableMesh,
            isHighRes = isHighRes,
            resolutionDeg = resolutionDeg,
            pointByteSize = pointByteSize,
            byteRange = byteRange
        )
    }

    fun resolveShortTermLookup(
        lon: Double,
        lat: Double,
        sourceOverride: ShortTermSource? = null
    ): GridPointLookup {
        val source = sourceOverride ?: resolveShortTermSource(lon, lat)
        return when (source) {
            ShortTermSource.AROME -> buildTierLookup(
                lon = lon,
                lat = lat,
                meta = getKnownAromeMetadata(),
                binFileName = AROME_BIN_FILE,
                metaFileName = AROME_META_FILE,
                isArome = true
            )
            ShortTermSource.ARPEGE -> buildTierLookup(
                lon = lon,
                lat = lat,
                meta = getKnownArpegeMetadata(),
                binFileName = ARPEGE_BIN_FILE,
                metaFileName = ARPEGE_META_FILE,
                isArome = false,
                isArpege = true
            )
            ShortTermSource.IFS -> buildTierLookup(
                lon = lon,
                lat = lat,
                meta = getKnownIfsShortMetadata(),
                binFileName = IFS_SHORT_BIN_FILE,
                metaFileName = IFS_SHORT_META_FILE,
                isArome = false
            )
        }
    }

    fun resolveMediumTermLookup(lon: Double, lat: Double): GridPointLookup {
        return buildTierLookup(
            lon = lon,
            lat = lat,
            meta = getKnownMediumMetadata(),
            binFileName = IFS_MEDIUM_BIN_FILE,
            metaFileName = IFS_MEDIUM_META_FILE,
            isArome = false
        )
    }

    fun resolveLongTermLookup(lon: Double, lat: Double): GridPointLookup {
        return buildTierLookup(
            lon = lon,
            lat = lat,
            meta = getKnownLongMetadata(),
            binFileName = AIFS_LONG_BIN_FILE,
            metaFileName = AIFS_LONG_META_FILE,
            isArome = false
        )
    }

    fun resolveGridPoint(lon: Double, lat: Double, forceGlobal: Boolean = false): GridPointLookup {
        return if (!forceGlobal) resolveShortTermLookup(lon, lat) else resolveMediumTermLookup(lon, lat)
    }

    fun getPointIndex(lon: Double, lat: Double, forceGlobal: Boolean = false): Long {
        return resolveGridPoint(lon, lat, forceGlobal).pointIndex
    }

    fun getRangeForLocation(lon: Double, lat: Double, pointByteSize: Int, forceGlobal: Boolean = false): Pair<Long, Long> {
        val pointIndex = getPointIndex(lon, lat, forceGlobal)
        val byteStart = pointIndex * pointByteSize.toLong()
        val byteEnd = byteStart + pointByteSize.toLong() - 1
        return Pair(byteStart, byteEnd)
    }

    fun resolveShortCacheKeySync(lon: Double, lat: Double): String? {
        return when (resolveShortTermSource(lon, lat)) {
            ShortTermSource.AROME -> getKnownAromeMetadata()?.let { buildGridCacheKey(lon, lat, it) }
                ?: "reg_arome_717x1121_${computeAromeIndex(lon, lat)}"
            ShortTermSource.ARPEGE -> getKnownArpegeMetadata()?.let { buildGridCacheKey(lon, lat, it) }
                ?: "reg_arpege_521x741_${computeArpegeIndex(lon, lat)}"
            ShortTermSource.IFS -> getKnownIfsShortMetadata()?.let { buildGridCacheKey(lon, lat, it) }
        }
    }

    fun resolveMediumCacheKeySync(lon: Double, lat: Double): String? {
        return getKnownMediumMetadata()?.let { buildGridCacheKey(lon, lat, it) }
    }

    fun resolveLongCacheKeySync(lon: Double, lat: Double): String {
        return getKnownLongMetadata()?.let { buildGridCacheKey(lon, lat, it) }
            ?: "reg_aifs_long_term_721x1440_${computeGlobal0p25Index(lon, lat)}"
    }

    fun isHighResShortPointSync(lon: Double, lat: Double, forceIfs: Boolean = false): Boolean? {
        if (!forceIfs && resolveShortTermSource(lon, lat) != ShortTermSource.IFS) return true
        val vm = getKnownIfsShortMetadata()?.variableMesh ?: return null
        return MeshFormulaEvaluator.lookup(lat, lon, vm).isHighRes
    }

    fun isHighResMediumPointSync(lon: Double, lat: Double): Boolean? {
        val vm = getKnownMediumMetadata()?.variableMesh ?: return null
        return MeshFormulaEvaluator.lookup(lat, lon, vm).isHighRes
    }

    fun shouldUseAROME(lon: Double, lat: Double): Boolean {
        // 1. Boîte englobante
        if (lat !in 37.5..55.375) {
            return false
        }

        // 2. Demi-largeur conique Lambert (symétrique autour du méridien 2.0°E)
        var halfWidth = 10.175 + (13.875 - 10.175) * ((lat - 37.5) / (54.15 - 37.5))

        // 3. Correction de l'arc conique supérieur (Nord de la France)
        if (lat > 54.15) {
            val maxConic = sqrt((55.375 - lat) / 0.006363)
            halfWidth = halfWidth.coerceAtMost(maxConic)
        }

        return abs(lon - 2.0) <= halfWidth
    }

    private suspend fun <T> retryWithBackoff(
        delaysMs: LongArray = longArrayOf(600L, 1500L),
        block: suspend (attempt: Int) -> T
    ): T {
        var lastException: Exception? = null
        for (attempt in 0..delaysMs.size) {
            try {
                return block(attempt)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                lastException = e
                if (attempt < delaysMs.size) {
                    delay(delaysMs[attempt])
                }
            }
        }
        throw lastException ?: IllegalStateException("Retry failed")
    }

    private suspend fun fetchMetadataEndpoint(
        url: String,
        slot: String,
        label: String,
        forceNetwork: Boolean,
        getCached: () -> TimedEntry<CDNMeteoMetadata>?,
        setCached: (TimedEntry<CDNMeteoMetadata>) -> Unit,
        setLastKnown: (CDNMeteoMetadata) -> Unit
    ): CDNMeteoMetadata? = metadataMutex.withLock {
        val now = System.currentTimeMillis()
        if (!forceNetwork) {
            getCached()?.takeIf { now - it.timestampMs < METADATA_TTL_MS }?.let { return@withLock it.value }
        }

        try {
            retryWithBackoff { attempt ->
                val response = client.get(url) {
                    if (forceNetwork || attempt > 0) {
                        header(HttpHeaders.CacheControl, "no-cache")
                    }
                }
                if (response.status.value / 100 == 2) {
                    val meta = response.body<CDNMeteoMetadata>()
                    setCached(TimedEntry(meta, System.currentTimeMillis()))
                    setLastKnown(meta)
                    persistMetadataSnapshot(slot, meta)
                    meta
                } else {
                    Log.e("WeatherService", "Error fetching $label metadata: ${response.status}")
                    throw IllegalStateException("HTTP ${response.status}")
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e("WeatherService", "Exception fetching $label metadata: ${e.message}")
            telemetryManager?.logException(e)
            null
        }
    }

    suspend fun getAromeMetadata(forceNetwork: Boolean = false): CDNMeteoMetadata? =
        fetchMetadataEndpoint(
            url = "$CDN_BASE_URL/arome_short_term_metadata.json",
            slot = META_SLOT_AROME,
            label = "AROME",
            forceNetwork = forceNetwork,
            getCached = { cachedAromeMeta },
            setCached = { cachedAromeMeta = it },
            setLastKnown = { lastKnownAromeMeta = it }
        )

    suspend fun getArpegeMetadata(forceNetwork: Boolean = false): CDNMeteoMetadata? {
        val now = System.currentTimeMillis()
        if (!forceNetwork && now < arpegeFallbackUntilMs) {
            return null
        }
        val meta = fetchMetadataEndpoint(
            url = "$CDN_BASE_URL/$ARPEGE_META_FILE",
            slot = META_SLOT_ARPEGE,
            label = "ARPEGE 0.1°",
            forceNetwork = forceNetwork,
            getCached = { cachedArpegeMeta },
            setCached = { cachedArpegeMeta = it },
            setLastKnown = { lastKnownArpegeMeta = it }
        )
        if (meta != null) {
            arpegeFallbackUntilMs = 0L
        } else {
            Log.w("WeatherService", "ARPEGE metadata unavailable, falling back to IFS for 10m")
            arpegeFallbackUntilMs = System.currentTimeMillis() + ARPEGE_FALLBACK_COOLDOWN_MS
        }
        return meta
    }

    /**
     * Vérifie si les coordonnées fournies sont situées dans le domaine de France
     * défini par les métadonnées AROME (bounds : latMin <= lat <= latMax && lonMin <= lon <= lonMax).
     */
    suspend fun isPointInFranceDomain(lat: Double, lon: Double): Boolean {
        val meta = getAromeMetadata()
        val bounds = meta?.bounds
        return if (bounds != null) {
            bounds.contains(lat, lon)
        } else {
            isPointInFranceDomainSync(lat, lon)
        }
    }

    /**
     * Vérification synchrone utilisant les métadonnées en cache ou les bornes par défaut du domaine France.
     */
    fun isPointInFranceDomainSync(lat: Double, lon: Double): Boolean {
        val bounds = getKnownAromeMetadata()?.bounds
        return if (bounds != null) {
            bounds.contains(lat, lon)
        } else {
            lat in 37.5..55.4 && lon in -12.0..16.0
        }
    }

    suspend fun getIfsMetadata(forceNetwork: Boolean = false): CDNMeteoMetadata? =
        fetchMetadataEndpoint(
            url = "$CDN_BASE_URL/ifs_short_term_0p1_metadata.json",
            slot = META_SLOT_IFS_SHORT,
            label = "IFS short-term 0.1°",
            forceNetwork = forceNetwork,
            getCached = { cachedIfsMeta },
            setCached = { cachedIfsMeta = it },
            setLastKnown = { lastKnownIfsShortMeta = it }
        )

    suspend fun getMediumTermMetadata(forceNetwork: Boolean = false): CDNMeteoMetadata? =
        fetchMetadataEndpoint(
            url = "$CDN_BASE_URL/ifs_medium_term_0p1_metadata.json",
            slot = META_SLOT_IFS_MEDIUM,
            label = "IFS medium-term 0.1°",
            forceNetwork = forceNetwork,
            getCached = { cachedMediumMeta },
            setCached = { cachedMediumMeta = it },
            setLastKnown = { lastKnownIfsMediumMeta = it }
        )

    suspend fun getLongTermMetadata(forceNetwork: Boolean = false): CDNMeteoMetadata? =
        fetchMetadataEndpoint(
            url = "$CDN_BASE_URL/aifs_long_term_metadata.json",
            slot = META_SLOT_AIFS_LONG,
            label = "AIFS long-term",
            forceNetwork = forceNetwork,
            getCached = { cachedLongMeta },
            setCached = { cachedLongMeta = it },
            setLastKnown = { lastKnownAifsLongMeta = it }
        )

    suspend fun getExtendedMetadata(forceNetwork: Boolean = false): CDNMeteoMetadata? =
        getMediumTermMetadata(forceNetwork)

    suspend fun downloadShortTermMeta(lon: Double, lat: Double): CDNMeteoMetadata? {
        return when (resolveShortTermSource(lon, lat)) {
            ShortTermSource.AROME -> getAromeMetadata()
            ShortTermSource.ARPEGE -> getArpegeMetadata() ?: getIfsMetadata()
            ShortTermSource.IFS -> getIfsMetadata()
        }
    }

    suspend fun downloadExtendedMeta(): CDNMeteoMetadata? {
        return getExtendedMetadata()
    }

    /**
     * Télécharge une tranche binaire stricte (HTTP 206 Partial Content uniquement) en streaming,
     * afin d'interdire tout téléchargement accidentel du fichier complet (1,7 à 6 Go) si un proxy/CDN répond 200 OK.
     */
    private suspend fun fetchRangeBytes(
        url: String,
        range: Pair<Long, Long>,
        bypassCache: Boolean = false
    ): ByteArray {
        val expectedLength = (range.second - range.first + 1L)
        val maxAllowedLength = max(expectedLength * 2L, 65_536L)

        return client.prepareGet(url) {
            header(HttpHeaders.Range, "bytes=${range.first}-${range.second}")
            header(HttpHeaders.AcceptEncoding, "identity")
            if (bypassCache) {
                header(HttpHeaders.CacheControl, "no-cache")
            }
        }.execute { response ->
            if (response.status != HttpStatusCode.PartialContent) {
                throw IllegalStateException("Expected 206 Partial Content for $url, got ${response.status}")
            }
            val contentLength = response.contentLength()
            if (contentLength != null && (contentLength <= 0L || contentLength > maxAllowedLength)) {
                throw IllegalStateException("Refusing oversized range payload ($contentLength bytes) from $url")
            }
            val bytesToRead = (contentLength ?: expectedLength).toInt()
            response.readBytes(bytesToRead)
        }
    }

    private suspend fun fetchShortTermFromSource(
        lon: Double,
        lat: Double,
        context: Context,
        source: ShortTermSource,
        initialMetadata: CDNMeteoMetadata?
    ): FetchedBinaryForecast<ShortTermPointPayload> {
        val binUrl = "$CDN_BASE_URL/${binFileForSource(source)}"
        return retryWithBackoff { attempt ->
            val meta = if (attempt == 0) {
                initialMetadata ?: when (source) {
                    ShortTermSource.AROME -> getAromeMetadata()
                    ShortTermSource.ARPEGE -> getArpegeMetadata()
                    ShortTermSource.IFS -> getIfsMetadata()
                } ?: throw IllegalStateException("Failed to get ${source.modelLabel} short-term metadata")
            } else {
                when (source) {
                    ShortTermSource.AROME -> getAromeMetadata(forceNetwork = true)
                    ShortTermSource.ARPEGE -> getArpegeMetadata(forceNetwork = true)
                    ShortTermSource.IFS -> getIfsMetadata(forceNetwork = true)
                } ?: initialMetadata
                    ?: throw IllegalStateException("Failed to refresh ${source.modelLabel} short-term metadata")
            }
            val range = getRangeForMetadata(lon, lat, meta)
            val bytes = fetchRangeBytes(binUrl, range, bypassCache = attempt > 0)
            val response = ShortTermPointPayload.parseFrom(bytes)
            val runUTC = meta.latestRunDatetimeUtc.toUtcLocalDateTime()
                ?: throw IllegalStateException("Unable to get LocalDateTime from the metadata")

            FetchedBinaryForecast(response, runUTC, meta)
        }
    }

    suspend fun fetchShortTermForecastPayload(
        lon: Double,
        lat: Double,
        context: Context,
        metadata: CDNMeteoMetadata? = null
    ): FetchedBinaryForecast<ShortTermPointPayload>? {
        val preferredSource = resolveShortTermSource(lon, lat)
        val initialMeta = metadata ?: when (preferredSource) {
            ShortTermSource.AROME -> getAromeMetadata()
            ShortTermSource.ARPEGE -> getArpegeMetadata() ?: getIfsMetadata()
            ShortTermSource.IFS -> getIfsMetadata()
        } ?: return null
        val activeSource = sourceFromMetadata(initialMeta, lon, lat)

        return try {
            fetchShortTermFromSource(lon, lat, context, activeSource, initialMeta)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (activeSource == ShortTermSource.ARPEGE) {
                Log.w("WeatherService", "ARPEGE bin fetch failed (${e.message}), falling back to IFS for 10m")
                arpegeFallbackUntilMs = System.currentTimeMillis() + ARPEGE_FALLBACK_COOLDOWN_MS
                return try {
                    val ifsMeta = getIfsMetadata() ?: return null
                    fetchShortTermFromSource(lon, lat, context, ShortTermSource.IFS, ifsMeta)
                } catch (e2: Exception) {
                    if (e2 is CancellationException) throw e2
                    Log.e("WeatherService", "IFS fallback also failed: ${e2.message}")
                    null
                }
            }
            Log.e("WeatherService", "Error in fetchShortTermForecastPayload: ${e.message}")
            null
        }
    }

    suspend fun fetchMediumTermForecastPayload(
        lon: Double,
        lat: Double,
        context: Context,
        metadata: CDNMeteoMetadata? = null
    ): FetchedBinaryForecast<ExtendedForecastPointPayload>? {
        return try {
            retryWithBackoff { attempt ->
                val meta = if (attempt == 0) {
                    metadata
                        ?: getMediumTermMetadata()
                        ?: throw IllegalStateException("Failed to get medium-term metadata")
                } else {
                    getMediumTermMetadata(forceNetwork = true)
                        ?: metadata
                        ?: throw IllegalStateException("Failed to refresh medium-term metadata")
                }
                val range = getRangeForMetadata(lon, lat, meta)
                val bytes = fetchRangeBytes(
                    "$CDN_BASE_URL/ifs_medium_term_0p1.bin",
                    range,
                    bypassCache = attempt > 0
                )
                val response = ExtendedForecastPointPayload.parseFrom(bytes)
                val runUTC = meta.latestRunDatetimeUtc.toUtcLocalDateTime()
                    ?: throw IllegalStateException("Unable to get LocalDateTime from the metadata")

                FetchedBinaryForecast(response, runUTC, meta)
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e("WeatherService", "Error in fetchMediumTermForecastPayload: ${e.message}")
            null
        }
    }

    suspend fun fetchLongTermForecastPayload(
        lon: Double,
        lat: Double,
        context: Context,
        metadata: CDNMeteoMetadata? = null
    ): FetchedBinaryForecast<ExtendedForecastPointPayload>? {
        return try {
            retryWithBackoff { attempt ->
                val meta = if (attempt == 0) {
                    metadata
                        ?: getLongTermMetadata()
                        ?: throw IllegalStateException("Failed to get long-term metadata")
                } else {
                    getLongTermMetadata(forceNetwork = true)
                        ?: metadata
                        ?: throw IllegalStateException("Failed to refresh long-term metadata")
                }
                val range = getRangeForMetadata(lon, lat, meta)
                val bytes = fetchRangeBytes(
                    "$CDN_BASE_URL/aifs_long_term.bin",
                    range,
                    bypassCache = attempt > 0
                )
                val response = ExtendedForecastPointPayload.parseFrom(bytes)
                val runUTC = meta.latestRunDatetimeUtc.toUtcLocalDateTime()
                    ?: throw IllegalStateException("Unable to get LocalDateTime from the metadata")

                FetchedBinaryForecast(response, runUTC, meta)
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e("WeatherService", "Error in fetchLongTermForecastPayload: ${e.message}")
            null
        }
    }

    suspend fun getShortTermForecast(
        lon: Double,
        lat: Double,
        context: Context,
        metadata: CDNMeteoMetadata? = null
    ): Pair<ShortTermPointPayload, LocalDateTime>? {
        return fetchShortTermForecastPayload(lon, lat, context, metadata)
            ?.let { Pair(it.payload, it.runUtc) }
    }

    suspend fun getExtendedForecast(
        lon: Double,
        lat: Double,
        context: Context,
        metadata: CDNMeteoMetadata? = null
    ): Pair<ExtendedForecastPointPayload, LocalDateTime>? {
        return fetchMediumTermForecastPayload(lon, lat, context, metadata)
            ?.let { Pair(it.payload, it.runUtc) }
    }

    fun parseCurrentWeatherData(response: List<WeatherApiResponse>): List<CurrentWeatherReading>? {
        try {
            val result: MutableList<CurrentWeatherReading> = mutableListOf()
            for (currentLocationData in response) {
                val temp = currentLocationData.getCurrentWeatherData("temperature_2m")
                val wmo = currentLocationData.getCurrentWeatherData("weather_code")
                result.add(CurrentWeatherReading(
                    temperature = (temp as? Double).nanToNull(),
                    wmo = (wmo as Double).toInt()
                ))
            }
            return result
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e("WeatherServiceParser", "Erreur lors du parsing des données actuelles", e)
            telemetryManager?.logException(e)
            return null
        }
    }

    // =========================================================================
    // AROME_ALT (Émagramme / profil vertical O(1) HTTP Range Msg 1 uniquement)
    // =========================================================================

    suspend fun getAromeAltMetadata(forceNetwork: Boolean = false): AromeAltMetadata? = aromeAltMetaMutex.withLock {
        val now = System.currentTimeMillis()
        if (!forceNetwork) {
            cachedAromeAltMeta?.takeIf { now - it.timestampMs < METADATA_TTL_MS }?.let { return@withLock it.value }
        }
        return@withLock try {
            val url = "$CDN_BASE_URL/$AROME_ALT_META_FILE"
            val response = client.get(url) {
                if (forceNetwork) {
                    header(HttpHeaders.CacheControl, "no-cache")
                }
            }
            if (response.status == HttpStatusCode.OK) {
                val text = response.bodyAsText()
                val meta = metadataJson.decodeFromString(AromeAltMetadata.serializer(), text)
                cachedAromeAltMeta = TimedEntry(meta, now)
                lastKnownAromeAltMeta = meta
                persistAromeAltMetadataSnapshot(meta)
                meta
            } else {
                Log.w("WeatherService", "AROME_ALT metadata HTTP ${response.status}")
                getKnownAromeAltMetadata()
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w("WeatherService", "Error fetching AROME_ALT metadata: ${e.message}")
            getKnownAromeAltMetadata()
        }
    }

    suspend fun isPointInAromeAltDomain(lat: Double, lon: Double): Boolean {
        val meta = getAromeAltMetadata()
        val bounds = meta?.sections?.low?.bounds
        return bounds?.contains(lat, lon) ?: isPointInAromeAltDomainSync(lat, lon)
    }

    fun isPointInAromeAltDomainSync(lat: Double, lon: Double): Boolean {
        val bounds = getKnownAromeAltMetadata()?.sections?.low?.bounds
        return bounds?.contains(lat, lon) ?: (lat in 37.5..55.4 && lon in -12.0..16.0)
    }

    /**
     * Télécharge en parallèle uniquement Msg 1 (`AltProfileMeteoPayload`) des sections LOW et HIGH
     * de `arome_alt.bin` via HTTP 206 Partial Content strict (~5,5 Ko au total).
     */
    suspend fun fetchAromeAltMeteoPayloads(
        lat: Double,
        lon: Double,
        forceRefreshMeta: Boolean = false
    ): Triple<AltProfileMeteoPayload, AltProfileMeteoPayload, AromeAltMetadata>? {
        return try {
            retryWithBackoff { attempt ->
                val meta = getAromeAltMetadata(forceNetwork = forceRefreshMeta || attempt > 0)
                    ?: throw IllegalStateException("AROME_ALT metadata unavailable")

                val lowRange = meta.sections.low.getMeteoByteRange(lat, lon)
                val highRange = meta.sections.high.getMeteoByteRange(lat, lon)
                val binUrl = "$CDN_BASE_URL/$AROME_ALT_BIN_FILE"

                val (lowBytes, highBytes) = coroutineScope {
                    val lowDeferred = async { fetchRangeBytes(binUrl, lowRange, bypassCache = attempt > 0) }
                    val highDeferred = async { fetchRangeBytes(binUrl, highRange, bypassCache = attempt > 0) }
                    lowDeferred.await() to highDeferred.await()
                }

                val lowPayload = AltProfileMeteoPayload.parseFrom(lowBytes)
                val highPayload = AltProfileMeteoPayload.parseFrom(highBytes)
                Triple(lowPayload, highPayload, meta)
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e("WeatherService", "Error fetching AROME_ALT payloads: ${e.message}")
            null
        }
    }

    /**
     * Récupère l'altitude terrain réelle (m AMSL) via Open-Meteo Elevation API (mise en cache).
     */
    suspend fun fetchElevationMeters(lat: Double, lon: Double): Float? {
        val key = Pair(roundCoord3(lat), roundCoord3(lon))
        elevationCache[key]?.let { return it }
        return try {
            val response = client.get("https://api.open-meteo.com/v1/elevation") {
                parameter("latitude", lat)
                parameter("longitude", lon)
            }
            if (response.status == HttpStatusCode.OK) {
                val obj = jsonParser.parseToJsonElement(response.bodyAsText()) as? JsonObject
                val arr = obj?.get("elevation") as? JsonArray
                val value = arr?.firstOrNull()?.jsonPrimitive?.contentOrNull?.toFloatOrNull()
                if (value != null && value.isFinite()) {
                    elevationCache[key] = value
                }
                value
            } else {
                null
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w("WeatherService", "Elevation fetch failed: ${e.message}")
            null
        }
    }

    fun close() {
        if (!isSharedInstance) {
            client.close()
        }
    }

    suspend fun getPolicyUpdateInfo(): PolicyUpdateInfo? = policyMutex.withLock {
        val now = System.currentTimeMillis()
        cachedPolicyInfo?.takeIf { now - it.timestampMs < POLICY_TTL_MS }?.let { return@withLock it.value }

        try {
            val responseText = client.get("https://themeteodocs.19374629.xyz/last-updates.json").bodyAsText()
            val decoded = jsonParser.decodeFromString<PolicyUpdateInfo>(responseText)
            cachedPolicyInfo = TimedEntry(decoded, now)
            decoded
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e("WeatherService", "Error fetching policy updates: ${e.message}")
            telemetryManager?.logException(e)
            cachedPolicyInfo?.value
        }
    }

    suspend fun getTermsOfUse(): String? {
        return try {
            client.get("https://themeteodocs.19374629.xyz/terms.html").body<String>()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e("WeatherService", "Error fetching terms of use: ${e.message}")
            telemetryManager?.logException(e)
            null
        }
    }
}
