/*
TheMeteo - A modern weather app.
Copyright (C) 2026  AstralArchitect
 */
package fr.matthstudio.themeteo.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import fr.matthstudio.themeteo.R
import fr.matthstudio.themeteo.ui.theme.TheMeteoTheme

val LocalTheMeteoDialogDismiss = staticCompositionLocalOf<(() -> Unit)?> { null }

/**
 * Dialog partagé de l'application, basé sur le design des dialogs Pollen/AQI et Sun&Moon :
 * surface arrondie à élévation tonale, animation fade + scale à l'ouverture/fermeture,
 * scrim transparent compatible avec le flou dynamique en mode overlay (API 33+).
 */
@Composable
fun TheMeteoDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    dismissible: Boolean = true,
    usePlatformDialog: Boolean = true,
    fillMaxHeightFraction: Float? = null,
    shape: Shape = RoundedCornerShape(28.dp),
    containerColor: Color = MaterialTheme.colorScheme.surface,
    tonalElevation: Dp = 6.dp,
    outerPadding: PaddingValues = PaddingValues(24.dp),
    contentPadding: PaddingValues = PaddingValues(24.dp),
    headerHorizontalAlignment: Alignment.Horizontal = Alignment.Start,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    subtitle: (@Composable () -> Unit)? = null,
    headerContent: (@Composable ColumnScope.() -> Unit)? = null,
    confirmButton: (@Composable () -> Unit)? = null,
    dismissButton: (@Composable () -> Unit)? = null,
    footer: (@Composable (dismiss: () -> Unit) -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val isInPreview = LocalInspectionMode.current
    val visibleState = remember {
        MutableTransitionState(isInPreview).apply { targetState = true }
    }
    val canBlur = rememberCanUseBlur()
    val blurController = LocalTheMeteoBlurController.current
    val useTransparentScrim = canBlur && (blurController != null || !usePlatformDialog)

    DisposableEffect(blurController, visibleState.targetState) {
        if (blurController != null && visibleState.targetState) {
            blurController.acquireDialogBlur()
            onDispose { blurController.releaseDialogBlur() }
        } else {
            onDispose {}
        }
    }

    fun animateAndDismiss() {
        visibleState.targetState = false
    }

    LaunchedEffect(visibleState.isIdle, visibleState.currentState, visibleState.targetState) {
        if (visibleState.isIdle && !visibleState.currentState && !visibleState.targetState) {
            onDismissRequest()
        }
    }

    val dialogBody: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    if (dismissible) animateAndDismiss()
                },
            contentAlignment = Alignment.Center
        ) {
            if (!useTransparentScrim) {
                AnimatedVisibility(
                    visibleState = visibleState,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.6f))
                    )
                }
            }

            AnimatedVisibility(
                visibleState = visibleState,
                enter = fadeIn() + scaleIn(initialScale = 0.9f),
                exit = fadeOut() + scaleOut(targetScale = 0.9f),
                modifier = if (usePlatformDialog) {
                    Modifier.safeDrawingPadding().imePadding()
                } else {
                    Modifier
                }
            ) {
                Surface(
                    modifier = modifier
                        .padding(outerPadding)
                        .fillMaxWidth()
                        .let { base ->
                            if (fillMaxHeightFraction != null) {
                                base.fillMaxHeight(fillMaxHeightFraction)
                            } else {
                                base
                            }
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { },
                    shape = shape,
                    color = containerColor,
                    tonalElevation = tonalElevation
                ) {
                    CompositionLocalProvider(LocalTheMeteoDialogDismiss provides ::animateAndDismiss) {
                        Column(
                            modifier = Modifier.padding(contentPadding)
                        ) {
                            if (icon != null || title != null || subtitle != null) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = headerHorizontalAlignment
                                ) {
                                    if (icon != null) {
                                        Box(modifier = Modifier.padding(bottom = 12.dp)) {
                                            icon()
                                        }
                                    }
                                    if (title != null) {
                                        CompositionLocalProvider(
                                            LocalTextStyle provides MaterialTheme.typography.headlineSmall.copy(
                                                fontWeight = FontWeight.Bold
                                            ),
                                            LocalContentColor provides MaterialTheme.colorScheme.onSurface
                                        ) {
                                            title()
                                        }
                                    }
                                    if (subtitle != null) {
                                        CompositionLocalProvider(
                                            LocalTextStyle provides MaterialTheme.typography.labelMedium,
                                            LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant
                                        ) {
                                            Box(modifier = Modifier.padding(top = 2.dp)) {
                                                subtitle()
                                            }
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(16.dp))
                            }

                            if (headerContent != null) {
                                headerContent()
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f, fill = fillMaxHeightFraction != null),
                                content = content
                            )

                            val hasFooter = footer != null || confirmButton != null || dismissButton != null
                            if (hasFooter) {
                                Spacer(modifier = Modifier.height(16.dp))
                                if (footer != null) {
                                    footer(::animateAndDismiss)
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        dismissButton?.invoke()
                                        confirmButton?.invoke()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (usePlatformDialog) {
        Dialog(
            onDismissRequest = {
                if (dismissible) animateAndDismiss()
            },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
                dismissOnBackPress = dismissible,
                dismissOnClickOutside = false
            )
        ) {
            val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
            SideEffect {
                dialogWindow?.let { window ->
                    window.setDimAmount(0f)
                    window.setBackgroundDrawableResource(android.R.color.transparent)
                }
            }
            dialogBody()
        }
    } else {
        BackHandler(enabled = dismissible && visibleState.targetState) {
            animateAndDismiss()
        }
        dialogBody()
    }
}

@Preview(name = "TheMeteoDialog Light")
@Composable
private fun TheMeteoDialogLightPreview() {
    TheMeteoTheme(darkTheme = false) {
        TheMeteoDialog(
            onDismissRequest = {},
            usePlatformDialog = false,
            title = { Text(text = stringResource(R.string.environmental_details)) },
            subtitle = { Text(text = "Europe/Paris (UTC+01:00)") },
            footer = { dismiss ->
                Button(
                    onClick = dismiss,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(stringResource(R.string.close))
                }
            }
        ) {
            Text(
                text = "Contenu détaillé du dialogue avec animation fade et scale.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Preview(name = "TheMeteoDialog Dark")
@Composable
private fun TheMeteoDialogDarkPreview() {
    TheMeteoTheme(darkTheme = true) {
        TheMeteoDialog(
            onDismissRequest = {},
            usePlatformDialog = false,
            title = { Text(text = stringResource(R.string.sun_details)) },
            dismissButton = {
                TextButton(onClick = {}) {
                    Text(stringResource(R.string.decline))
                }
            },
            confirmButton = {
                Button(onClick = {}) {
                    Text(stringResource(R.string.accept))
                }
            }
        ) {
            Text(
                text = "Variante avec boutons de confirmation et d'annulation.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
