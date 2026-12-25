/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.forecastMainActivity

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import fr.matthstudio.themeteo.data.BentoCardType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Représentation légère des bornes d'un élément du [LazyListState],
 * isolée de Compose pour permettre des tests unitaires déterministes.
 */
internal data class ReorderItemBounds(
    val key: String,
    val lazyIndex: Int,
    val offset: Int,
    val size: Int
)

/**
 * Résultat d'une détection d'échange entre la carte glissée et une cible visible.
 */
internal data class SwapCandidate(
    val fromOrderIndex: Int,
    val toOrderIndex: Int,
    val draggedLazyIndex: Int,
    val targetLazyIndex: Int
)

/**
 * Moteur pur (sans dépendance UI) de l'algorithme d'ancrage absolu en espace viewport :
 * - Translation exacte `draggedVisualTop - layoutOffset` (zéro compensation de delta).
 * - Détection de swap par bord avant vs centre cible avec hystérésis (symétrique et sans oscillation).
 * - Auto-scroll basé sur la position du doigt et le temps écoulé (`dt`), indépendant du 60/120 Hz.
 */
internal object BentoReorderEngine {

    /**
     * Vérifie sans allocation que l'ordre des cartes Bento dans `visibleItems` correspond
     * exactement à `currentOrder` (évite les doubles swaps avant la fin du relayout).
     */
    fun isLayoutSynchronized(
        visibleItems: List<ReorderItemBounds>,
        currentOrder: List<BentoCardType>
    ): Boolean {
        var lastOrderIndex = -1
        for (i in visibleItems.indices) {
            val item = visibleItems[i]
            val orderIndex = indexOfCard(currentOrder, item.key)
            if (orderIndex != -1) {
                if (orderIndex <= lastOrderIndex) return false
                lastOrderIndex = orderIndex
            }
        }
        return true
    }

    /**
     * Calcule la translationY exacte à appliquer à la carte glissée pour la maintenir
     * visuellement ancrée à [draggedVisualTop] malgré les changements de layout ou de scroll.
     */
    fun computeTranslationY(
        draggedVisualTop: Float,
        currentLayoutOffset: Int
    ): Float = draggedVisualTop - currentLayoutOffset

    /**
     * Détermine si la carte glissée doit s'échanger avec un voisin draggable visible.
     *
     * Le seuil compare le **bord avant** de la carte glissée (`visualBottom` en descendant,
     * `visualTop` en montant) au **centre** de la carte cible (`target.offset + target.size / 2`)
     * augmenté d'une marge d'[hysteresisPx]. Pour toute paire de hauteurs (H_A, H_B), les deux
     * seuils sont symétriques autour du même point `Y0 + H_B / 2`, empêchant toute oscillation.
     */
    fun findSwapCandidate(
        draggedKey: String,
        draggedVisualTop: Float,
        draggedItemSizePx: Int,
        visibleItems: List<ReorderItemBounds>,
        currentOrder: List<BentoCardType>,
        isCardDraggable: (BentoCardType) -> Boolean,
        hysteresisPx: Float
    ): SwapCandidate? {
        if (!isLayoutSynchronized(visibleItems, currentOrder)) return null

        val draggedLayout = visibleItems.firstOrNull { it.key == draggedKey } ?: return null
        val currentIdx = indexOfCard(currentOrder, draggedKey)
        if (currentIdx == -1) return null

        val visualTop = draggedVisualTop
        val visualBottom = draggedVisualTop + draggedItemSizePx

        // 1. Recherche vers le BAS (ordre naturel : du voisin le plus proche au plus éloigné)
        for (i in visibleItems.indices) {
            val item = visibleItems[i]
            if (item.size <= 0 || item.key == draggedKey) continue
            val targetIdx = indexOfCard(currentOrder, item.key)
            if (targetIdx > currentIdx && isCardDraggable(currentOrder[targetIdx])) {
                val targetMid = item.offset + item.size / 2f
                if (visualBottom > targetMid + hysteresisPx) {
                    return SwapCandidate(
                        fromOrderIndex = currentIdx,
                        toOrderIndex = targetIdx,
                        draggedLazyIndex = draggedLayout.lazyIndex,
                        targetLazyIndex = item.lazyIndex
                    )
                }
            }
        }

        // 2. Recherche vers le HAUT (ordre inversé : du voisin le plus proche au plus éloigné)
        for (i in visibleItems.lastIndex downTo 0) {
            val item = visibleItems[i]
            if (item.size <= 0 || item.key == draggedKey) continue
            val targetIdx = indexOfCard(currentOrder, item.key)
            if (targetIdx in 0 until currentIdx && isCardDraggable(currentOrder[targetIdx])) {
                val targetMid = item.offset + item.size / 2f
                if (visualTop < targetMid - hysteresisPx) {
                    return SwapCandidate(
                        fromOrderIndex = currentIdx,
                        toOrderIndex = targetIdx,
                        draggedLazyIndex = draggedLayout.lazyIndex,
                        targetLazyIndex = item.lazyIndex
                    )
                }
            }
        }

        return null
    }

    /**
     * Calcule le déplacement de scroll automatique (en px) pour ce frame en fonction de la
     * position du doigt [pointerContentY] et du temps écoulé [dtSeconds] (indépendant du 60/120 Hz).
     */
    fun computeAutoScrollPx(
        pointerContentY: Float,
        viewportStartOffset: Int,
        viewportEndOffset: Int,
        edgeZonePx: Float,
        maxSpeedPxPerSec: Float,
        dtSeconds: Float
    ): Float {
        if (edgeZonePx <= 0f || maxSpeedPxPerSec <= 0f || dtSeconds <= 0f) return 0f
        val clampedDt = dtSeconds.coerceIn(0f, 0.05f)
        val topThreshold = viewportStartOffset + edgeZonePx
        val bottomThreshold = viewportEndOffset - edgeZonePx

        return when {
            pointerContentY < topThreshold -> {
                val proximity = ((topThreshold - pointerContentY) / edgeZonePx).coerceIn(0f, 1f)
                val speed = maxSpeedPxPerSec * (0.15f + 0.85f * proximity * proximity)
                -speed * clampedDt
            }
            pointerContentY > bottomThreshold -> {
                val proximity = ((pointerContentY - bottomThreshold) / edgeZonePx).coerceIn(0f, 1f)
                val speed = maxSpeedPxPerSec * (0.15f + 0.85f * proximity * proximity)
                speed * clampedDt
            }
            else -> 0f
        }
    }

    /**
     * Retourne une nouvelle liste avec l'élément déplacé de [fromIndex] vers [toIndex].
     */
    fun moveCard(
        order: List<BentoCardType>,
        fromIndex: Int,
        toIndex: Int
    ): List<BentoCardType> {
        if (fromIndex == toIndex || fromIndex !in order.indices || toIndex !in order.indices) {
            return order
        }
        return order.toMutableList().apply {
            add(toIndex, removeAt(fromIndex))
        }
    }

    /**
     * Trouve l'index cible adjacent pour les actions d'accessibilité (Monter = -1, Descendre = +1),
     * en sautant les cartes fixes et optionnellement les cartes masquées/vides.
     */
    fun findAdjacentReorderIndex(
        order: List<BentoCardType>,
        currentIndex: Int,
        direction: Int,
        isCardDraggable: (BentoCardType) -> Boolean,
        nonEmptyKeys: Set<String>? = null
    ): Int? {
        if (direction == 0 || currentIndex !in order.indices) return null
        if (!isCardDraggable(order[currentIndex])) return null

        var idx = currentIndex + direction
        while (idx in order.indices) {
            val candidate = order[idx]
            val isVisible = nonEmptyKeys == null || candidate.name in nonEmptyKeys
            if (isCardDraggable(candidate) && isVisible) {
                return idx
            }
            idx += direction
        }
        return null
    }

    private fun indexOfCard(order: List<BentoCardType>, key: String): Int {
        for (i in order.indices) {
            if (order[i].name == key) return i
        }
        return -1
    }
}

/**
 * Machine à états de réorganisation des cartes Bento basée sur l'ancrage absolu en espace viewport.
 * Portée au niveau du `LazyColumn` afin de survivre au recyclage d'items et à l'auto-scroll.
 */
@Stable
class BentoReorderState(
    val lazyListState: LazyListState,
    private val scope: CoroutineScope,
    private val density: Density,
    private val haptic: HapticFeedback,
    private val currentOrderProvider: () -> List<BentoCardType>,
    private val isCardDraggableProvider: (BentoCardType) -> Boolean,
    private val onMove: (fromIndex: Int, toIndex: Int) -> Unit,
    private val onCommit: () -> Unit,
    private val onRevert: () -> Unit
) {
    var draggedKey by mutableStateOf<String?>(null)
        private set

    var isActivelyDragging by mutableStateOf(false)
        private set

    var isSettling by mutableStateOf(false)
        private set

    /** True tant qu'un drag ou son animation de dépôt est en cours. */
    val isBusy: Boolean
        get() = isActivelyDragging || isSettling

    private var draggedVisualTop by mutableFloatStateOf(0f)
    private var pointerContentY by mutableFloatStateOf(0f)
    private var draggedItemSizePx by mutableIntStateOf(0)
    private var lastKnownLayoutOffset by mutableIntStateOf(0)

    private val settleAnimatable = Animatable(0f)
    private var autoScrollJob: Job? = null
    private var settleJob: Job? = null

    private val hysteresisPx: Float
        get() = with(density) { 8.dp.toPx() }

    private val edgeZonePx: Float
        get() = with(density) { 84.dp.toPx() }

    private val maxAutoScrollSpeedPxPerSec: Float
        get() = with(density) { 640.dp.toPx() }

    /**
     * Retourne la translationY exacte (en px) pour [key] à appliquer dans `graphicsLayer`.
     */
    fun translationYFor(key: String): Float {
        if (key != draggedKey) return 0f
        if (!isActivelyDragging) return settleAnimatable.value

        val layoutItem = lazyListState.layoutInfo.visibleItemsInfo.find { it.key == key }
        val layoutOffset = if (layoutItem != null) {
            lastKnownLayoutOffset = layoutItem.offset
            layoutItem.offset
        } else {
            lastKnownLayoutOffset
        }
        return BentoReorderEngine.computeTranslationY(draggedVisualTop, layoutOffset)
    }

    /**
     * Vérifie rapidement si un appui à [pointerY] (coordonnées locales du LazyColumn)
     * touche une carte Bento déplaçable.
     */
    fun canStartDragAt(pointerY: Float): Boolean {
        val hit = findHitBentoItem(pointerY) ?: return false
        val card = currentOrderProvider().firstOrNull { it.name == hit.key } ?: return false
        return hit.size > 0 && isCardDraggableProvider(card)
    }

    fun onDragStart(pointerY: Float): Boolean {
        val layoutInfo = lazyListState.layoutInfo
        val contentY = pointerY - layoutInfo.beforeContentPadding
        val hit = findHitBentoItem(pointerY) ?: return false
        val card = currentOrderProvider().firstOrNull { it.name == hit.key } ?: return false
        if (hit.size <= 0 || !isCardDraggableProvider(card)) return false

        // Annuler une éventuelle animation de dépôt précédente
        settleJob?.cancel()
        settleJob = null
        autoScrollJob?.cancel()
        autoScrollJob = null
        isSettling = false

        draggedKey = hit.key as String
        draggedVisualTop = hit.offset.toFloat()
        pointerContentY = contentY
        draggedItemSizePx = hit.size
        lastKnownLayoutOffset = hit.offset
        isActivelyDragging = true

        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        startAutoScrollLoop()
        return true
    }

    fun onDragDelta(dy: Float) {
        if (!isActivelyDragging) return
        draggedVisualTop += dy
        pointerContentY += dy
        checkForSwap()
    }

    fun finishDrag(cancelled: Boolean) {
        val key = draggedKey ?: return
        if (!isActivelyDragging) return

        autoScrollJob?.cancel()
        autoScrollJob = null

        val currentTranslation = translationYFor(key)
        isActivelyDragging = false
        isSettling = true

        if (cancelled) {
            onRevert()
        } else {
            onCommit()
        }

        settleJob?.cancel()
        settleJob = scope.launch {
            try {
                settleAnimatable.snapTo(currentTranslation)
                settleAnimatable.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            } finally {
                if (draggedKey == key && !isActivelyDragging) {
                    draggedKey = null
                    isSettling = false
                }
            }
        }
    }

    private fun startAutoScrollLoop() {
        autoScrollJob?.cancel()
        autoScrollJob = scope.launch {
            var lastFrameNanos = withFrameNanos { it }
            var pendingSwapAfterScroll = false
            while (isActive && isActivelyDragging && draggedKey != null) {
                val frameNanos = withFrameNanos { it }
                val dtSeconds = (frameNanos - lastFrameNanos) / 1_000_000_000f
                lastFrameNanos = frameNanos

                if (pendingSwapAfterScroll) {
                    pendingSwapAfterScroll = false
                    checkForSwap()
                }

                val layoutInfo = lazyListState.layoutInfo
                val scrollPx = BentoReorderEngine.computeAutoScrollPx(
                    pointerContentY = pointerContentY,
                    viewportStartOffset = layoutInfo.viewportStartOffset,
                    viewportEndOffset = layoutInfo.viewportEndOffset,
                    edgeZonePx = edgeZonePx,
                    maxSpeedPxPerSec = maxAutoScrollSpeedPxPerSec,
                    dtSeconds = dtSeconds
                )

                if (scrollPx != 0f) {
                    val consumed = lazyListState.scrollBy(scrollPx)
                    if (consumed != 0f) {
                        // Au frame suivant, layoutInfo reflétera ce scroll et checkForSwap s'exécutera
                        pendingSwapAfterScroll = true
                    }
                }
            }
        }
    }

    private fun checkForSwap() {
        val key = draggedKey ?: return
        if (!isActivelyDragging) return

        val layoutInfo = lazyListState.layoutInfo
        val visibleBounds = layoutInfo.visibleItemsInfo.mapNotNull { item ->
            val itemKey = item.key as? String ?: return@mapNotNull null
            ReorderItemBounds(
                key = itemKey,
                lazyIndex = item.index,
                offset = item.offset,
                size = item.size
            )
        }

        val currentOrder = currentOrderProvider()
        val candidate = BentoReorderEngine.findSwapCandidate(
            draggedKey = key,
            draggedVisualTop = draggedVisualTop,
            draggedItemSizePx = draggedItemSizePx,
            visibleItems = visibleBounds,
            currentOrder = currentOrder,
            isCardDraggable = isCardDraggableProvider,
            hysteresisPx = hysteresisPx
        ) ?: return

        // Conserver l'ancre de scroll si le premier élément visible est impliqué dans le swap
        val firstVisibleIndex = lazyListState.firstVisibleItemIndex
        val firstVisibleOffset = lazyListState.firstVisibleItemScrollOffset
        onMove(candidate.fromOrderIndex, candidate.toOrderIndex)
        if (candidate.draggedLazyIndex == firstVisibleIndex ||
            candidate.targetLazyIndex == firstVisibleIndex
        ) {
            lazyListState.requestScrollToItem(firstVisibleIndex, firstVisibleOffset)
        }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    private fun findHitBentoItem(pointerY: Float): LazyListItemInfo? {
        val layoutInfo = lazyListState.layoutInfo
        val contentY = pointerY - layoutInfo.beforeContentPadding
        return layoutInfo.visibleItemsInfo.firstOrNull { item ->
            item.key is String &&
                item.size > 0 &&
                contentY >= item.offset &&
                contentY <= item.offset + item.size
        }
    }
}

@Composable
fun rememberBentoReorderState(
    lazyListState: LazyListState,
    currentOrder: List<BentoCardType>,
    isCardDraggable: (BentoCardType) -> Boolean,
    onMove: (fromIndex: Int, toIndex: Int) -> Unit,
    onCommit: () -> Unit,
    onRevert: () -> Unit
): BentoReorderState {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

    val latestOrder by rememberUpdatedState(currentOrder)
    val latestIsDraggable by rememberUpdatedState(isCardDraggable)
    val latestOnMove by rememberUpdatedState(onMove)
    val latestOnCommit by rememberUpdatedState(onCommit)
    val latestOnRevert by rememberUpdatedState(onRevert)

    return remember(lazyListState, scope, density, haptic) {
        BentoReorderState(
            lazyListState = lazyListState,
            scope = scope,
            density = density,
            haptic = haptic,
            currentOrderProvider = { latestOrder },
            isCardDraggableProvider = { latestIsDraggable(it) },
            onMove = { from, to -> latestOnMove(from, to) },
            onCommit = { latestOnCommit() },
            onRevert = { latestOnRevert() }
        )
    }
}

/**
 * Modificateur de geste unique à attacher au `LazyColumn` contenant les cartes Bento.
 * N'interfère ni avec le scroll normal ni avec les éléments non déplaçables.
 */
fun Modifier.bentoDragReorder(state: BentoReorderState): Modifier =
    this.pointerInput(state) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (!state.canStartDragAt(down.position.y)) return@awaitEachGesture

            val longPress = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
            if (!state.onDragStart(longPress.position.y)) return@awaitEachGesture
            longPress.consume()

            try {
                val completedNormally = drag(longPress.id) { change ->
                    val dy = change.positionChange().y
                    change.consume()
                    if (dy != 0f) {
                        state.onDragDelta(dy)
                    }
                }
                if (completedNormally) {
                    // Consommer l'événement UP final pour éviter de déclencher un clic enfant
                    currentEvent.changes.forEach { if (it.changedToUp()) it.consume() }
                }
                state.finishDrag(cancelled = !completedNormally)
            } catch (e: CancellationException) {
                state.finishDrag(cancelled = true)
                throw e
            }
        }
    }
