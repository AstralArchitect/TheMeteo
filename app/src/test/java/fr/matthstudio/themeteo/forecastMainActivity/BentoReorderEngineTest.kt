/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.forecastMainActivity

import fr.matthstudio.themeteo.data.BentoCardType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BentoReorderEngineTest {

    private val defaultDraggable: (BentoCardType) -> Boolean = { it.isReorderable(isRadarAvailable = true) }

    @Test
    fun normalizeOrder_enforcesFixedPositionsMissingCardsAndFossMode() {
        val raw = listOf(
            BentoCardType.ADDITIONAL_INFOS,
            BentoCardType.POLLEN,
            BentoCardType.POLLEN, // doublon
            BentoCardType.VIGILANCE
        )

        val normalized = BentoCardType.normalizeOrder(raw, isFossBuild = false)
        assertEquals(BentoCardType.VIGILANCE, normalized[0])
        assertEquals(BentoCardType.RAIN_WITHIN_HOUR, normalized[1])
        assertEquals(BentoCardType.ADDITIONAL_INFOS, normalized.last())
        assertEquals(BentoCardType.entries.size, normalized.size)
        assertEquals(normalized.distinct().size, normalized.size)

        val fossNormalized = BentoCardType.normalizeOrder(raw, isFossBuild = true)
        assertFalse(BentoCardType.RAIN_RADAR in fossNormalized)
        assertEquals(BentoCardType.VIGILANCE, fossNormalized[0])
        assertEquals(BentoCardType.RAIN_WITHIN_HOUR, fossNormalized[1])
        assertEquals(BentoCardType.ADDITIONAL_INFOS, fossNormalized.last())
    }

    @Test
    fun variableHeightSwap_tallOverShort_isExactAndOscillationFree() {
        // Grande carte A (400px) au-dessus d'une petite carte B (150px)
        val order = listOf(
            BentoCardType.VIGILANCE,
            BentoCardType.RAIN_WITHIN_HOUR,
            BentoCardType.DAILY_FORECAST, // A : 400px, offset 0..400
            BentoCardType.POLLEN,         // B : 150px, offset 400..550
            BentoCardType.ADDITIONAL_INFOS
        )
        val beforeBounds = listOf(
            ReorderItemBounds(BentoCardType.DAILY_FORECAST.name, lazyIndex = 2, offset = 0, size = 400),
            ReorderItemBounds(BentoCardType.POLLEN.name, lazyIndex = 3, offset = 400, size = 150)
        )
        val hysteresis = 8f

        // Seuil de swap vers le bas : visualBottom > 400 + 75 + 8 = 483 => visualTop > 83
        assertNull(
            BentoReorderEngine.findSwapCandidate(
                draggedKey = BentoCardType.DAILY_FORECAST.name,
                draggedVisualTop = 82f,
                draggedItemSizePx = 400,
                visibleItems = beforeBounds,
                currentOrder = order,
                isCardDraggable = defaultDraggable,
                hysteresisPx = hysteresis
            )
        )

        val visualTopAtSwap = 84f
        val swapDown = BentoReorderEngine.findSwapCandidate(
            draggedKey = BentoCardType.DAILY_FORECAST.name,
            draggedVisualTop = visualTopAtSwap,
            draggedItemSizePx = 400,
            visibleItems = beforeBounds,
            currentOrder = order,
            isCardDraggable = defaultDraggable,
            hysteresisPx = hysteresis
        )
        assertNotNull(swapDown)
        assertEquals(2, swapDown!!.fromOrderIndex)
        assertEquals(3, swapDown.toOrderIndex)

        // Appliquer le swap et simuler le relayout (B est maintenant 0..150, A est 150..550)
        val newOrder = BentoReorderEngine.moveCard(order, swapDown.fromOrderIndex, swapDown.toOrderIndex)
        val afterBounds = listOf(
            ReorderItemBounds(BentoCardType.POLLEN.name, lazyIndex = 2, offset = 0, size = 150),
            ReorderItemBounds(BentoCardType.DAILY_FORECAST.name, lazyIndex = 3, offset = 150, size = 400)
        )

        // Vérifier que la translationY maintient exactement visualTopAtSwap (aucun saut visuel)
        val newTranslationY = BentoReorderEngine.computeTranslationY(visualTopAtSwap, currentLayoutOffset = 150)
        assertEquals(visualTopAtSwap, 150 + newTranslationY, 0.0001f)

        // Vérifier qu'au même point visualTopAtSwap = 84f, aucun swap inverse (yoyo) ne se déclenche !
        assertNull(
            BentoReorderEngine.findSwapCandidate(
                draggedKey = BentoCardType.DAILY_FORECAST.name,
                draggedVisualTop = visualTopAtSwap,
                draggedItemSizePx = 400,
                visibleItems = afterBounds,
                currentOrder = newOrder,
                isCardDraggable = defaultDraggable,
                hysteresisPx = hysteresis
            )
        )

        // Le swap inverse ne se déclenche que sous 75 - 8 = 67
        val swapBackUp = BentoReorderEngine.findSwapCandidate(
            draggedKey = BentoCardType.DAILY_FORECAST.name,
            draggedVisualTop = 66f,
            draggedItemSizePx = 400,
            visibleItems = afterBounds,
            currentOrder = newOrder,
            isCardDraggable = defaultDraggable,
            hysteresisPx = hysteresis
        )
        assertNotNull(swapBackUp)
        assertEquals(3, swapBackUp!!.fromOrderIndex)
        assertEquals(2, swapBackUp.toOrderIndex)
    }

    @Test
    fun variableHeightSwap_shortOverTall_isExactAndOscillationFree() {
        // Petite carte A (120px) au-dessus d'une grande carte B (460px)
        val order = listOf(
            BentoCardType.VIGILANCE,
            BentoCardType.RAIN_WITHIN_HOUR,
            BentoCardType.AIR_QUALITY,    // A : 120px, offset 0..120
            BentoCardType.DAILY_FORECAST, // B : 460px, offset 120..580
            BentoCardType.ADDITIONAL_INFOS
        )
        val beforeBounds = listOf(
            ReorderItemBounds(BentoCardType.AIR_QUALITY.name, lazyIndex = 2, offset = 0, size = 120),
            ReorderItemBounds(BentoCardType.DAILY_FORECAST.name, lazyIndex = 3, offset = 120, size = 460)
        )
        val hysteresis = 8f

        // Seuil : visualBottom > 120 + 230 + 8 = 358 => visualTop > 238
        val visualTopAtSwap = 240f
        val swapDown = BentoReorderEngine.findSwapCandidate(
            draggedKey = BentoCardType.AIR_QUALITY.name,
            draggedVisualTop = visualTopAtSwap,
            draggedItemSizePx = 120,
            visibleItems = beforeBounds,
            currentOrder = order,
            isCardDraggable = defaultDraggable,
            hysteresisPx = hysteresis
        )
        assertNotNull(swapDown)

        // Après swap : B est 0..460, A est 460..580
        val newOrder = BentoReorderEngine.moveCard(order, swapDown!!.fromOrderIndex, swapDown.toOrderIndex)
        val afterBounds = listOf(
            ReorderItemBounds(BentoCardType.DAILY_FORECAST.name, lazyIndex = 2, offset = 0, size = 460),
            ReorderItemBounds(BentoCardType.AIR_QUALITY.name, lazyIndex = 3, offset = 460, size = 120)
        )

        val newTranslationY = BentoReorderEngine.computeTranslationY(visualTopAtSwap, currentLayoutOffset = 460)
        assertEquals(visualTopAtSwap, 460 + newTranslationY, 0.0001f)

        // Pas de retour arrière immédiat (seuil retour : 230 - 8 = 222)
        assertNull(
            BentoReorderEngine.findSwapCandidate(
                draggedKey = BentoCardType.AIR_QUALITY.name,
                draggedVisualTop = visualTopAtSwap,
                draggedItemSizePx = 120,
                visibleItems = afterBounds,
                currentOrder = newOrder,
                isCardDraggable = defaultDraggable,
                hysteresisPx = hysteresis
            )
        )
    }

    @Test
    fun findSwapCandidate_blocksWhenLayoutIsNotSynchronized() {
        val updatedOrder = listOf(
            BentoCardType.VIGILANCE,
            BentoCardType.RAIN_WITHIN_HOUR,
            BentoCardType.POLLEN,
            BentoCardType.DAILY_FORECAST,
            BentoCardType.ADDITIONAL_INFOS
        )
        // layoutInfo encore sur l'ancien ordre (DAILY_FORECAST avant POLLEN)
        val staleBounds = listOf(
            ReorderItemBounds(BentoCardType.DAILY_FORECAST.name, lazyIndex = 2, offset = 0, size = 400),
            ReorderItemBounds(BentoCardType.POLLEN.name, lazyIndex = 3, offset = 400, size = 150)
        )

        assertFalse(BentoReorderEngine.isLayoutSynchronized(staleBounds, updatedOrder))
        assertNull(
            BentoReorderEngine.findSwapCandidate(
                draggedKey = BentoCardType.DAILY_FORECAST.name,
                draggedVisualTop = 500f,
                draggedItemSizePx = 400,
                visibleItems = staleBounds,
                currentOrder = updatedOrder,
                isCardDraggable = defaultDraggable,
                hysteresisPx = 8f
            )
        )
    }

    @Test
    fun findSwapCandidate_skipsFixedAndZeroHeightCardsAndPicksClosestUpward() {
        val order = listOf(
            BentoCardType.VIGILANCE,       // fixe
            BentoCardType.RAIN_WITHIN_HOUR,// fixe
            BentoCardType.HOURLY_FORECAST, // index 2, offset 100..250
            BentoCardType.POLLEN,          // index 3, masquée (size 0)
            BentoCardType.SUN_DETAILS,     // index 4, offset 250..400
            BentoCardType.AIR_QUALITY,     // index 5, offset 400..550 (glissée vers le haut)
            BentoCardType.ADDITIONAL_INFOS // fixe
        )
        val bounds = listOf(
            ReorderItemBounds(BentoCardType.VIGILANCE.name, 0, 0, 50),
            ReorderItemBounds(BentoCardType.RAIN_WITHIN_HOUR.name, 1, 50, 50),
            ReorderItemBounds(BentoCardType.HOURLY_FORECAST.name, 2, 100, 150),
            ReorderItemBounds(BentoCardType.POLLEN.name, 3, 250, 0),
            ReorderItemBounds(BentoCardType.SUN_DETAILS.name, 4, 250, 150),
            ReorderItemBounds(BentoCardType.AIR_QUALITY.name, 5, 400, 150),
            ReorderItemBounds(BentoCardType.ADDITIONAL_INFOS.name, 6, 550, 100)
        )

        // Même si visualTop passe tout en haut (y = 10f), le voisin le plus proche au-dessus (SUN_DETAILS) est choisi en premier
        val candidateUp = BentoReorderEngine.findSwapCandidate(
            draggedKey = BentoCardType.AIR_QUALITY.name,
            draggedVisualTop = 10f,
            draggedItemSizePx = 150,
            visibleItems = bounds,
            currentOrder = order,
            isCardDraggable = defaultDraggable,
            hysteresisPx = 8f
        )
        assertNotNull(candidateUp)
        assertEquals(5, candidateUp!!.fromOrderIndex)
        assertEquals(4, candidateUp.toOrderIndex)

        // Glisser AIR_QUALITY vers le bas sur ADDITIONAL_INFOS (fixe) ne doit rien déclencher
        val candidateFixedDown = BentoReorderEngine.findSwapCandidate(
            draggedKey = BentoCardType.AIR_QUALITY.name,
            draggedVisualTop = 600f,
            draggedItemSizePx = 150,
            visibleItems = bounds,
            currentOrder = order,
            isCardDraggable = defaultDraggable,
            hysteresisPx = 8f
        )
        assertNull(candidateFixedDown)

        // Glisser HOURLY_FORECAST vers le haut sur VIGILANCE / RAIN_WITHIN_HOUR (fixes) ne doit rien déclencher
        val candidateFixedUp = BentoReorderEngine.findSwapCandidate(
            draggedKey = BentoCardType.HOURLY_FORECAST.name,
            draggedVisualTop = -50f,
            draggedItemSizePx = 150,
            visibleItems = bounds,
            currentOrder = order,
            isCardDraggable = defaultDraggable,
            hysteresisPx = 8f
        )
        assertNull(candidateFixedUp)
    }

    @Test
    fun autoScroll_isFramerateIndependentAndTracksPointerPosition() {
        val viewportStart = -120
        val viewportEnd = 1800
        val edgeZone = 200f
        val maxSpeed = 1500f

        // Au centre de l'écran : aucun scroll
        assertEquals(
            0f,
            BentoReorderEngine.computeAutoScrollPx(
                pointerContentY = 800f,
                viewportStartOffset = viewportStart,
                viewportEndOffset = viewportEnd,
                edgeZonePx = edgeZone,
                maxSpeedPxPerSec = maxSpeed,
                dtSeconds = 1f / 60f
            ),
            0.0001f
        )

        // Près du bas : deux frames à 120 Hz déplacent exactement autant qu'un frame à 60 Hz
        val pointerNearBottom = 1720f
        val oneFrame60Hz = BentoReorderEngine.computeAutoScrollPx(
            pointerContentY = pointerNearBottom,
            viewportStartOffset = viewportStart,
            viewportEndOffset = viewportEnd,
            edgeZonePx = edgeZone,
            maxSpeedPxPerSec = maxSpeed,
            dtSeconds = 1f / 60f
        )
        val twoFrames120Hz = 2f * BentoReorderEngine.computeAutoScrollPx(
            pointerContentY = pointerNearBottom,
            viewportStartOffset = viewportStart,
            viewportEndOffset = viewportEnd,
            edgeZonePx = edgeZone,
            maxSpeedPxPerSec = maxSpeed,
            dtSeconds = 1f / 120f
        )
        assertTrue(oneFrame60Hz > 0f)
        assertEquals(oneFrame60Hz, twoFrames120Hz, 0.001f)

        // Près du haut : scroll négatif (vers le haut)
        val scrollUp = BentoReorderEngine.computeAutoScrollPx(
            pointerContentY = -50f,
            viewportStartOffset = viewportStart,
            viewportEndOffset = viewportEnd,
            edgeZonePx = edgeZone,
            maxSpeedPxPerSec = maxSpeed,
            dtSeconds = 1f / 60f
        )
        assertTrue(scrollUp < 0f)
    }

    @Test
    fun findAdjacentReorderIndex_skipsFixedCardsAndRespectsBounds() {
        val order = listOf(
            BentoCardType.VIGILANCE,
            BentoCardType.RAIN_WITHIN_HOUR,
            BentoCardType.HOURLY_FORECAST,
            BentoCardType.RAIN_RADAR,
            BentoCardType.SUN_DETAILS,
            BentoCardType.ADDITIONAL_INFOS
        )

        // Si le radar est indisponible, déplacer HOURLY_FORECAST vers le bas saute RAIN_RADAR -> SUN_DETAILS (index 4)
        val radarUnavailable: (BentoCardType) -> Boolean = { it.isReorderable(isRadarAvailable = false) }
        assertEquals(4, BentoReorderEngine.findAdjacentReorderIndex(order, 2, direction = +1, radarUnavailable))
        assertNull(BentoReorderEngine.findAdjacentReorderIndex(order, 2, direction = -1, radarUnavailable))
        assertNull(BentoReorderEngine.findAdjacentReorderIndex(order, 4, direction = +1, radarUnavailable))
        assertEquals(2, BentoReorderEngine.findAdjacentReorderIndex(order, 4, direction = -1, radarUnavailable))
    }
}
