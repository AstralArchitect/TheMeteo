/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.emagram

import com.google.protobuf.ByteString
import fr.matthstudio.themeteo.data.BentoCardType
import fr.matthstudio.themeteo.data.WindUnit
import fr.matthstudio.themeteo.proto.AltProfileMeteoPayload
import fr.matthstudio.themeteo.utilClasses.UnitConverter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.math.roundToInt

class EmagramPhysicsTest {

    private fun sampleStep(): EmagramStep {
        val levels = listOf(
            EmagramLevel(1035f, 896f, 21.5f, 12.5f, 57, 2.0f, 245f, 0, true),
            EmagramLevel(1285f, 870f, 18.9f, 11.6f, 62, 4.1f, 258f, 0, true),
            EmagramLevel(1535f, 846f, 16.5f, 11.0f, 70, 5.6f, 268f, 12, true),
            EmagramLevel(2035f, 797f, 11.5f, 10.1f, 91, 7.7f, 285f, 72, true),
            EmagramLevel(2285f, 775f, 9.2f, 8.4f, 95, 8.7f, 292f, 85, true),
            EmagramLevel(3035f, 708f, 3.5f, 0.5f, 81, 11.3f, 306f, 38, true),
            EmagramLevel(4340f, 600f, -5.6f, -14.0f, 52, 15.4f, 318f, 8, false),
            EmagramLevel(5720f, 500f, -14.8f, -24.5f, 44, 18.5f, 325f, 12, false),
            EmagramLevel(7360f, 400f, -27.0f, -36.0f, 43, 23.1f, 330f, 18, false),
            EmagramLevel(9320f, 300f, -42.8f, -48.0f, 57, 31.9f, 340f, 36, false),
            EmagramLevel(11940f, 200f, -56.5f, -65.0f, 38, 35.0f, 355f, 0, false)
        )
        val t = LocalDateTime.of(2027, 1, 1, 14, 0)
        return EmagramStep(14, t, t, levels)
    }

    @Test
    fun mixingRatioRoundTrip_isAccurate() {
        val p = 850.0
        val td = 12.0
        val w = EmagramPhysics.mixingRatioKgKg(td, p)
        val tdRecovered = EmagramPhysics.tempFromMixingRatio(w, p)
        assertEquals(td, tdRecovered, 0.05)
    }

    @Test
    fun dewPointFromTRh_clampsBelowTemp() {
        assertEquals(20.0f, EmagramPhysics.dewPointFromTRh(20.0f, 100), 0.1f)
        val td50 = EmagramPhysics.dewPointFromTRh(20.0f, 50)
        assertTrue(td50 in 8.0f..10.5f)
    }

    @Test
    fun computeStepMetrics_returnsValidPhysicalValues() {
        val metrics = EmagramPhysics.computeStepMetrics(sampleStep(), modelOrogM = 1035f)
        assertNotNull(metrics.iso0M)
        assertTrue("iso0M=${metrics.iso0M}", metrics.iso0M!! in 3300..3800)
        assertNotNull(metrics.lclM)
        assertTrue("lclM=${metrics.lclM}", metrics.lclM!! in 1800..2500)
        assertNotNull(metrics.cclM)
        assertNotNull(metrics.tconC)
        assertNotNull(metrics.shear06Ms)
        assertEquals(85, metrics.maxCloudPct)
    }

    @Test
    fun simulateParcelFromCursor_withPositiveOffset_increasesCapeAndRaisesLcl() {
        val step = sampleStep()
        val base = EmagramPhysics.simulateParcelFromCursor(step, cursorAltM = 1035f, tempOffsetC = 0f)
        val warmed = EmagramPhysics.simulateParcelFromCursor(step, cursorAltM = 1035f, tempOffsetC = 2.0f)

        assertTrue(warmed.simulatedTempC > base.simulatedTempC)
        assertTrue(warmed.dryAdiabatPoints.isNotEmpty())
        assertTrue(warmed.mixingRatioPoints.isNotEmpty())
        assertTrue(warmed.moistAdiabatPoints.isNotEmpty())
        assertNotNull(warmed.lclAltM)
        assertNotNull(base.lclAltM)
        assertTrue("Warmer dry parcel raises LCL: ${warmed.lclAltM} vs ${base.lclAltM}", warmed.lclAltM!! > base.lclAltM!!)
        assertTrue("Warmer parcel increases CAPE: ${warmed.capeJkg} vs ${base.capeJkg}", warmed.capeJkg > base.capeJkg)
    }

    @Test
    fun windUnitConversions_supportAllFourUnits() {
        assertEquals("km/h", UnitConverter.getWindSymbol(WindUnit.KPH))
        assertEquals("mph", UnitConverter.getWindSymbol(WindUnit.MPH))
        assertEquals("m/s", UnitConverter.getWindSymbol(WindUnit.MS))
        assertEquals("kt", UnitConverter.getWindSymbol(WindUnit.KTS))
        assertEquals(10.0f, UnitConverter.convertWind(10.0f, WindUnit.MS), 0.001f)
        assertEquals(36.0f, UnitConverter.convertWind(10.0f, WindUnit.KPH), 0.05f)
        assertEquals(19.44f, UnitConverter.convertWind(10.0f, WindUnit.KTS), 0.05f)
        assertEquals(22.37f, UnitConverter.convertWind(10.0f, WindUnit.MPH), 0.05f)
    }

    @Test
    fun bentoCardType_emagramRespectsAvailability() {
        assertTrue(BentoCardType.EMAGRAM.isReorderable(isRadarAvailable = false, isEmagramAvailable = true))
        assertFalse(BentoCardType.EMAGRAM.isReorderable(isRadarAvailable = true, isEmagramAvailable = false))
    }

    @Test
    fun decodeSounding_mergesLowAndHighPayloads() {
        val nHours = 2
        val lowSpecs = listOf(
            AromeAltLevelSpec("AGL", 35, "35 m AGL", 1.0f),
            AromeAltLevelSpec("AGL", 1000, "1000 m AGL", 1.0f)
        )
        val highSpecs = listOf(
            AromeAltLevelSpec("PL", 700, "700 hPa", 2.0f),
            AromeAltLevelSpec("PL", 500, "500 hPa", 2.0f)
        )
        val meta = AromeAltMetadata(
            reference00zTimestampUtc = 1798761600L,
            latestRunTimestampUtc = 1798761600L,
            nHours = nHours,
            sections = AromeAltSections(
                low = AromeAltSectionMeta(0L, listOf(10, 10), AromeAltBounds(55.4, 37.5, -12.0, 16.0, 0.025), 50, 0, 80, lowSpecs),
                high = AromeAltSectionMeta(8000L, listOf(10, 10), AromeAltBounds(55.4, 37.5, -12.0, 16.0, 0.1), 50, 0, 80, highSpecs)
            )
        )

        fun buildHeader(flags: Int, orogM: Int): ByteString {
            val buf = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)
            buf.putFloat(45.92f)
            buf.putFloat(6.87f)
            buf.putInt(1798761600)
            buf.putShort(orogM.toShort())
            buf.put(0.toByte())
            buf.put(flags.toByte())
            return ByteString.copyFrom(buf.array())
        }

        fun packLevel(u: Int, v: Int, tempC: Float, rh: Int, cc: Int): ByteArray {
            val tRaw = ((tempC + 80.0f) / 0.5f).roundToInt().coerceIn(0, 254)
            return byteArrayOf(u.toByte(), v.toByte(), tRaw.toByte(), rh.toByte(), cc.toByte())
        }

        val lowBytes = ByteBuffer.allocate(nHours * lowSpecs.size * 5).apply {
            repeat(nHours) {
                put(packLevel(5, 3, 20.0f, 60, 10))
                put(packLevel(10, 5, 12.0f, 75, 65))
            }
        }.array()
        val highBytes = ByteBuffer.allocate(nHours * highSpecs.size * 5).apply {
            repeat(nHours) {
                put(packLevel(12, 8, 2.0f, 55, 30))
                put(packLevel(20, 10, -15.0f, 40, 15))
            }
        }.array()

        val lowPayload = AltProfileMeteoPayload.newBuilder()
            .setHeader(buildHeader(0x02 or 0x04 or 0x08, 1035))
            .setProfileCube(ByteString.copyFrom(lowBytes))
            .build()
        val highPayload = AltProfileMeteoPayload.newBuilder()
            .setHeader(buildHeader(0x01 or 0x02 or 0x04 or 0x08, 1035))
            .setProfileCube(ByteString.copyFrom(highBytes))
            .build()

        val sounding = EmagramDecoder.decodeSounding(lowPayload, highPayload, meta, 1240f, ZoneOffset.UTC)
        assertEquals(2, sounding.steps.size)
        assertEquals(1035f, sounding.modelOrogM!!, 0.1f)
        assertEquals(1240f, sounding.selectedAltM!!, 0.1f)
        assertEquals(4, sounding.steps[0].levels.size)
        assertEquals(65, sounding.steps[0].levels[1].cloudPct)
    }
}
