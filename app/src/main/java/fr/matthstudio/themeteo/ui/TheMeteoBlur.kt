/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.ui

import android.os.Build
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fr.matthstudio.themeteo.AppStateManager

/**
 * Condition unique de disponibilité du flou dans toute l'application
 * (identique à ForecastMainActivity) : API 33+ et mode économie d'énergie inactif.
 */
fun canUseBlur(isBatterySaverActive: Boolean): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !isBatterySaverActive

@Composable
fun rememberCanUseBlur(): Boolean {
    val isBatterySaverActive by AppStateManager.isBatterySaverActive.collectAsState()
    return canUseBlur(isBatterySaverActive)
}

@Stable
class TheMeteoBlurController internal constructor() {
    private var dialogBlurCount by mutableIntStateOf(0)
    private var _customBlurRadius by mutableStateOf(0.dp)

    val customBlurRadius: Dp
        get() = _customBlurRadius

    val isDialogBlurActive: Boolean
        get() = dialogBlurCount > 0

    fun acquireDialogBlur() {
        dialogBlurCount++
    }

    fun releaseDialogBlur() {
        if (dialogBlurCount > 0) {
            dialogBlurCount--
        }
    }

    fun setCustomBlurRadius(radius: Dp) {
        _customBlurRadius = radius.coerceAtLeast(0.dp)
    }

    companion object {
        val DIALOG_BLUR_RADIUS: Dp = 10.dp
        val SHEET_MAX_BLUR_RADIUS: Dp = 16.dp
    }
}

val LocalTheMeteoBlurController = staticCompositionLocalOf<TheMeteoBlurController?> { null }

@Composable
fun rememberTheMeteoBlurController(): TheMeteoBlurController = remember { TheMeteoBlurController() }

@Composable
fun TheMeteoBlurController.resolveBlurRadius(): Dp {
    val canBlur = rememberCanUseBlur()
    val animatedDialogBlur by animateDpAsState(
        targetValue = if (canBlur && isDialogBlurActive) {
            TheMeteoBlurController.DIALOG_BLUR_RADIUS
        } else {
            0.dp
        },
        label = "theMeteoDialogBlur"
    )
    if (!canBlur) return 0.dp
    return maxOf(animatedDialogBlur, customBlurRadius)
}

@Composable
fun Modifier.theMeteoBlur(
    controller: TheMeteoBlurController? = LocalTheMeteoBlurController.current
): Modifier {
    val blurRadius = controller?.resolveBlurRadius() ?: 0.dp
    return if (blurRadius > 0.dp) this.blur(blurRadius) else this
}

/**
 * Fournit un [TheMeteoBlurController] sans appliquer de `.blur()` directement.
 * Utile quand l'écran contient un fond déjà flouté ou des overlays in-layout
 * qui ne doivent pas être floutés eux-mêmes (ex. ForecastMainActivity).
 */
@Composable
fun TheMeteoBlurProvider(
    controller: TheMeteoBlurController = rememberTheMeteoBlurController(),
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalTheMeteoBlurController provides controller, content = content)
}

/**
 * Fournit un [TheMeteoBlurController] et floute automatiquement son contenu lorsqu'un
 * [TheMeteoDialog] ou une feuille/effet externe demande un flou (API 33+, hors économie d'énergie).
 */
@Composable
fun TheMeteoBlurHost(
    modifier: Modifier = Modifier,
    controller: TheMeteoBlurController = rememberTheMeteoBlurController(),
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalTheMeteoBlurController provides controller) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .theMeteoBlur(controller)
        ) {
            content()
        }
    }
}

/**
 * Relie l'ouverture d'une [SheetState] (ModalBottomSheet) au [TheMeteoBlurController]
 * avec une progression fluide de 0.dp à [maxBlurRadius].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BindSheetBlur(
    visible: Boolean,
    sheetState: SheetState,
    screenHeightPx: Float,
    controller: TheMeteoBlurController? = LocalTheMeteoBlurController.current,
    maxBlurRadius: Dp = TheMeteoBlurController.SHEET_MAX_BLUR_RADIUS
) {
    if (controller == null) return

    LaunchedEffect(controller, visible, sheetState, screenHeightPx, maxBlurRadius) {
        if (!visible || screenHeightPx <= 0f) {
            controller.setCustomBlurRadius(0.dp)
            return@LaunchedEffect
        }
        snapshotFlow {
            val offset = try {
                sheetState.requireOffset()
            } catch (_: Exception) {
                screenHeightPx
            }
            ((screenHeightPx - offset) / screenHeightPx).coerceIn(0f, 1f)
        }.collect { progress ->
            controller.setCustomBlurRadius(maxBlurRadius * progress)
        }
    }

    DisposableEffect(controller) {
        onDispose {
            controller.setCustomBlurRadius(0.dp)
        }
    }
}