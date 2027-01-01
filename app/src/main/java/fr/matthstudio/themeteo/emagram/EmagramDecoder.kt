/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.emagram

import com.google.protobuf.ByteString
import fr.matthstudio.themeteo.proto.AltProfileMeteoPayload
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max

/**
 * Décodeur binaire pour les payloads Protobuf `AltProfileMeteoPayload` (Msg 1 de `arome_alt.bin`).
 */
object EmagramDecoder {
    private const val HEADER_SIZE_BYTES = 16
    private const val LEVEL_STRIDE_BYTES = 5
    private const val KT_TO_MS = 0.514444f
    private const val RD = 287.05
    private const val G = 9.80665

    fun parseHeader(headerBytes: ByteString): EmagramHeader {
        require(headerBytes.size() == HEADER_SIZE_BYTES) {
            "AltProfileMeteoPayload header invalide : ${headerBytes.size()} octets (attendu $HEADER_SIZE_BYTES)"
        }
        val buf = ByteBuffer.wrap(headerBytes.toByteArray()).order(ByteOrder.LITTLE_ENDIAN)
        val lat = buf.float
        val lon = buf.float
        val runTs = buf.int.toLong() and 0xFFFFFFFFL
        val orogU16 = buf.short.toInt() and 0xFFFF
        val firstStepHour = buf.get().toInt() and 0xFF
        val flags = buf.get().toInt() and 0xFF

        val hasOrog = (flags and 0x02) != 0 && orogU16 != 0xFFFF
        return EmagramHeader(
            latitude = lat,
            longitude = lon,
            runTimestampUtc = runTs,
            modelOrogM = if (hasOrog) orogU16.toFloat() else null,
            firstStepHour = firstStepHour,
            flags = flags
        )
    }

    /**
     * Fusionne les sections LOW (0.025° AGL) et HIGH (0.1° PL) d'un point en un sondage horaire complet.
     */
    fun decodeSounding(
        lowPayload: AltProfileMeteoPayload,
        highPayload: AltProfileMeteoPayload,
        metadata: AromeAltMetadata,
        selectedAltM: Float?,
        zoneId: ZoneId
    ): EmagramSounding {
        val lowHeader = parseHeader(lowPayload.header)
        val highHeader = parseHeader(highPayload.header)

        val nHours = metadata.nHours
        val lowLevelsMeta = metadata.sections.low.levels
        val highLevelsMeta = metadata.sections.high.levels
        val lowCube = lowPayload.profileCube
        val highCube = highPayload.profileCube
        val scales = metadata.scales

        val orogM = lowHeader.modelOrogM ?: highHeader.modelOrogM
        val baseOrogM = orogM ?: 0f

        val ref00zUtc = LocalDateTime.ofInstant(
            Instant.ofEpochSecond(metadata.reference00zTimestampUtc),
            ZoneOffset.UTC
        )
        val runTs = max(lowHeader.runTimestampUtc, metadata.latestRunTimestampUtc)
        val runTimeUtc = LocalDateTime.ofInstant(Instant.ofEpochSecond(runTs), ZoneOffset.UTC)

        val steps = mutableListOf<EmagramStep>()

        for (h in 0 until nHours) {
            val lowLevels = mutableListOf<EmagramLevel>()
            val lowBaseOffset = h * lowLevelsMeta.size * LEVEL_STRIDE_BYTES

            // 1. Niveaux LOW (AGL au-dessus du relief SP2)
            for (li in lowLevelsMeta.indices) {
                val spec = lowLevelsMeta[li]
                val off = lowBaseOffset + li * LEVEL_STRIDE_BYTES
                if (off + LEVEL_STRIDE_BYTES > lowCube.size()) continue
                val level = decodeRawLevel(
                    cube = lowCube,
                    offset = off,
                    windScaleKt = spec.windScaleKt,
                    tOffsetC = scales.tOffsetC,
                    tStepC = scales.tStepC,
                    tNanU8 = scales.tNanU8,
                    fixedAltM = baseOrogM + spec.value.toFloat(),
                    fixedPressureHpa = null,
                    isLowRes = true
                )
                if (level != null) {
                    lowLevels.add(level)
                }
            }

            // Reconstruire la pression des niveaux LOW par intégration hypsométrique ascendante
            val pSurface = EmagramPhysics.pressureFromAltIsa(baseOrogM)
            val resolvedLow = assignLowPressures(lowLevels.sortedBy { it.altM }, pSurface)
            val maxLowAltM = resolvedLow.lastOrNull()?.altM ?: baseOrogM

            // 2. Niveaux HIGH (niveaux de pression PL strictement au-dessus de LOW)
            val highLevels = mutableListOf<EmagramLevel>()
            val highBaseOffset = h * highLevelsMeta.size * LEVEL_STRIDE_BYTES
            for (hi in highLevelsMeta.indices) {
                val spec = highLevelsMeta[hi]
                val off = highBaseOffset + hi * LEVEL_STRIDE_BYTES
                if (off + LEVEL_STRIDE_BYTES > highCube.size()) continue
                val pHpa = spec.value.toFloat()
                val estAltM = EmagramPhysics.altFromPressureIsa(pHpa)
                if (estAltM <= maxLowAltM + 120f) continue
                val level = decodeRawLevel(
                    cube = highCube,
                    offset = off,
                    windScaleKt = spec.windScaleKt,
                    tOffsetC = scales.tOffsetC,
                    tStepC = scales.tStepC,
                    tNanU8 = scales.tNanU8,
                    fixedAltM = estAltM,
                    fixedPressureHpa = pHpa,
                    isLowRes = false
                )
                if (level != null) {
                    highLevels.add(level)
                }
            }

            // Réajuster les altitudes HIGH par intégration hypsométrique depuis le sommet LOW
            val resolvedHigh = assignHighAltitudes(resolvedLow.lastOrNull(), highLevels.sortedByDescending { it.pressureHpa })
            val merged = (resolvedLow + resolvedHigh).sortedBy { it.altM }

            if (merged.size >= 2) {
                val hourOffset = lowHeader.firstStepHour + h
                val utcTime = ref00zUtc.plusHours(hourOffset.toLong())
                val localTime = utcTime.atZone(ZoneOffset.UTC).withZoneSameInstant(zoneId).toLocalDateTime()
                steps.add(
                    EmagramStep(
                        hourOffsetFrom00z = hourOffset,
                        timeUtc = utcTime,
                        localTime = localTime,
                        levels = merged
                    )
                )
            }
        }

        return EmagramSounding(
            latitude = lowHeader.latitude,
            longitude = lowHeader.longitude,
            modelOrogM = orogM,
            selectedAltM = selectedAltM,
            runTimeUtc = runTimeUtc,
            reference00zUtc = ref00zUtc,
            steps = steps
        )
    }

    private fun decodeRawLevel(
        cube: ByteString,
        offset: Int,
        windScaleKt: Float,
        tOffsetC: Float,
        tStepC: Float,
        tNanU8: Int,
        fixedAltM: Float,
        fixedPressureHpa: Float?,
        isLowRes: Boolean
    ): EmagramLevel? {
        val uRaw = cube.byteAt(offset).toInt() // signé (-128..127)
        val vRaw = cube.byteAt(offset + 1).toInt()
        val tRaw = cube.byteAt(offset + 2).toInt() and 0xFF
        val rhRaw = cube.byteAt(offset + 3).toInt() and 0xFF
        val ccRaw = cube.byteAt(offset + 4).toInt() and 0xFF

        if (tRaw == tNanU8 || rhRaw == 255) return null
        val tempC = tOffsetC + tRaw * tStepC
        val rhPct = rhRaw.coerceIn(1, 100)
        val dewPointC = EmagramPhysics.dewPointFromTRh(tempC, rhPct)

        val (windSpeedMs, windDirDeg) = if (uRaw == -128 || vRaw == -128) {
            0f to 0f
        } else {
            val uKt = uRaw * windScaleKt
            val vKt = vRaw * windScaleKt
            val speedMs = hypot(uKt.toDouble(), vKt.toDouble()).toFloat() * KT_TO_MS
            val dirDeg = ((atan2(-uKt.toDouble(), -vKt.toDouble()) * 180.0 / PI) + 360.0) % 360.0
            speedMs to dirDeg.toFloat()
        }

        val cloudPct = if (ccRaw == 255) null else ccRaw.coerceIn(0, 100)

        return EmagramLevel(
            altM = fixedAltM,
            pressureHpa = fixedPressureHpa ?: EmagramPhysics.pressureFromAltIsa(fixedAltM),
            tempC = tempC,
            dewPointC = dewPointC,
            rhPct = rhPct,
            windSpeedMs = windSpeedMs,
            windDirDeg = windDirDeg,
            cloudPct = cloudPct,
            isLowRes = isLowRes
        )
    }

    private fun assignLowPressures(sortedAsc: List<EmagramLevel>, pSurfaceHpa: Float): List<EmagramLevel> {
        if (sortedAsc.isEmpty()) return emptyList()
        val out = mutableListOf<EmagramLevel>()
        val first = sortedAsc.first()
        var prevAlt = first.altM
        var prevTempK = first.tempC + 273.15
        var prevP = pSurfaceHpa.toDouble()
        out.add(first.copy(pressureHpa = prevP.toFloat()))

        for (i in 1 until sortedAsc.size) {
            val lv = sortedAsc[i]
            val dz = (lv.altM - prevAlt).toDouble()
            val curTempK = lv.tempC + 273.15
            val tMeanK = 0.5 * (prevTempK + curTempK)
            val p = prevP * exp(-G * dz / (RD * tMeanK))
            out.add(lv.copy(pressureHpa = p.toFloat()))
            prevAlt = lv.altM
            prevTempK = curTempK
            prevP = p
        }
        return out
    }

    private fun assignHighAltitudes(
        topLow: EmagramLevel?,
        sortedHighDescP: List<EmagramLevel>
    ): List<EmagramLevel> {
        if (sortedHighDescP.isEmpty()) return emptyList()
        if (topLow == null) return sortedHighDescP
        val out = mutableListOf<EmagramLevel>()
        var prevAlt = topLow.altM.toDouble()
        var prevTempK = topLow.tempC + 273.15
        var prevP = topLow.pressureHpa.toDouble()

        for (lv in sortedHighDescP) {
            if (lv.pressureHpa >= prevP) continue
            val curTempK = lv.tempC + 273.15
            val tMeanK = 0.5 * (prevTempK + curTempK)
            val dz = (RD * tMeanK / G) * kotlin.math.ln(prevP / lv.pressureHpa.toDouble())
            val altM = prevAlt + dz
            out.add(lv.copy(altM = altM.toFloat()))
            prevAlt = altM
            prevTempK = curTempK
            prevP = lv.pressureHpa.toDouble()
        }
        return out
    }
}
