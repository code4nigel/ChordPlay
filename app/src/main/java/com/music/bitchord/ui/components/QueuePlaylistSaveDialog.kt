/*
 * Copyright (C) 2026 Shivanshu (code4nigel) <https://github.com/code4nigel/ChordPlay>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.music.bitchord.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.model.PlaylistPrivacy
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.SurfaceStyle
import com.music.bitchord.playback.QueueHistoryRange
import com.music.bitchord.ui.QueuePlaylistSaveState
import com.music.bitchord.ui.QueuePlaylistSaveState.Status
import com.music.bitchord.ui.components.backdrop.Backdrop
import com.music.bitchord.ui.components.backdrop.backdrops.SnapshotBackdrop
import com.music.bitchord.ui.player.DreamyEaseOutEasing
import com.music.bitchord.ui.utils.containSheetGestures
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

private const val SAVE_SHEET_DISMISS_FRACTION = 0.25f

@Composable
internal fun QueuePlaylistSaveDialog(
    state: QueuePlaylistSaveState,
    onDismiss: () -> Unit,
    onSignIn: () -> Unit,
    onCreate: (String, PlaylistPrivacy, QueueHistoryRange?, Boolean) -> Unit,
    onVerify: () -> Unit,
    onFinish: () -> Unit,
    onOpen: (String, String) -> Unit,
    backdrop: Backdrop? = null,
    hazeState: HazeState? = null,
) {
    val title = stringResource(R.string.queue_playlist_title)
    when (state) {
        QueuePlaylistSaveState.SignIn -> FrostedQueueDialog(
            title = title,
            onDismiss = onDismiss,
            backdrop = backdrop,
            hazeState = hazeState,
            body = {
                Text(
                    text = stringResource(R.string.queue_playlist_sign_in),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 19.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            },
            actions = {
                AlertAction(label = stringResource(R.string.sign_in), emphasised = true, onClick = onSignIn)
                AlertRule()
                AlertAction(label = stringResource(R.string.cancel), emphasised = false, onClick = onDismiss)
            },
        )
        is QueuePlaylistSaveState.Form -> {
            var history by remember(state.capture) { mutableStateOf<QueueHistoryRange?>(null) }
            var review by remember(state.capture) { mutableStateOf<Pair<String, PlaylistPrivacy>?>(null) }
            val snapshot = remember(state.capture, history) { state.capture.select(history) }

            QueuePlaylistSaveBottomSheet(
                onDismiss = onDismiss,
                backdrop = backdrop,
                hazeState = hazeState,
            ) { requestDismiss ->
                NewPlaylistForm(
                    onBack = null,
                    onCreate = { name, privacy ->
                        if (snapshot.skipped.isEmpty() && snapshot.upload.videoIds.isNotEmpty()) {
                            onCreate(name, privacy, history, false)
                        } else {
                            review = name to privacy
                        }
                    },
                    onDismiss = requestDismiss,
                    title = title,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    additionalOptions = {
                        QueueHistoryOptions(
                            historySize = state.capture.historySize,
                            included = state.capture.historyCount(history),
                            selected = history,
                        ) {
                            history = it
                        }
                    },
                )
            }
            review?.let { (name, privacy) ->
                val available = snapshot.upload.videoIds.isNotEmpty()
                val message = if (available) R.string.queue_playlist_skip else R.string.queue_playlist_none_available
                val missing = snapshot.skipped.joinToString("\n") { "• ${it.title} · ${it.artist}" }
                FrostedQueueDialog(
                    title = title,
                    onDismiss = { review = null },
                    backdrop = backdrop,
                    hazeState = hazeState,
                    body = {
                        Text(
                            text = stringResource(message) + if (missing.isEmpty()) "" else "\n\n$missing",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 19.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState()),
                        )
                    },
                    actions = {
                        if (available) {
                            AlertAction(
                                label = stringResource(R.string.queue_playlist_save_available),
                                emphasised = true,
                                onClick = {
                                    review = null
                                    onCreate(name, privacy, history, true)
                                },
                            )
                            AlertRule()
                            AlertAction(
                                label = stringResource(R.string.cancel),
                                emphasised = false,
                                onClick = { review = null },
                            )
                        } else {
                            AlertAction(
                                label = stringResource(R.string.close),
                                emphasised = true,
                                onClick = { review = null },
                            )
                        }
                    },
                )
            }
        }
        QueuePlaylistSaveState.Creating -> QueueSaveProgress(
            title = title,
            message = R.string.queue_playlist_creating,
            backdrop = backdrop,
            hazeState = hazeState,
        )
        QueuePlaylistSaveState.CreateUnconfirmed, QueuePlaylistSaveState.ProfileChanged -> FrostedQueueDialog(
            title = title,
            onDismiss = onDismiss,
            backdrop = backdrop,
            hazeState = hazeState,
            body = {
                Text(
                    text = stringResource(
                        if (state == QueuePlaylistSaveState.ProfileChanged) {
                            R.string.queue_playlist_account_changed
                        } else {
                            R.string.queue_playlist_creation_unconfirmed
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 19.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            },
            actions = {
                AlertAction(label = stringResource(R.string.close), emphasised = true, onClick = onDismiss)
            },
        )
        is QueuePlaylistSaveState.Receipt -> {
            if (state.status == Status.VERIFYING) {
                QueueSaveProgress(
                    title = state.pending.title,
                    message = R.string.queue_playlist_verifying,
                    backdrop = backdrop,
                    hazeState = hazeState,
                )
                return
            }
            val message = when (state.status) {
                Status.VERIFIED -> R.string.queue_playlist_saved
                Status.MISMATCH -> R.string.queue_playlist_mismatch
                Status.MIX_SAVE_FAILED -> R.string.queue_playlist_mix_failed
                else -> R.string.queue_playlist_verify_failed
            }
            FrostedQueueDialog(
                title = state.pending.title,
                onDismiss = onDismiss,
                backdrop = backdrop,
                hazeState = hazeState,
                body = {
                    Text(
                        text = stringResource(message),
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 19.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                },
                actions = {
                    if (state.status == Status.VERIFIED) {
                        AlertAction(
                            label = stringResource(R.string.open_playlist),
                            emphasised = true,
                            onClick = { onOpen(state.pending.browseId, state.pending.title) },
                        )
                    } else {
                        AlertAction(
                            label = stringResource(R.string.queue_playlist_retry_verify),
                            emphasised = true,
                            onClick = onVerify,
                        )
                    }
                    AlertRule()
                    AlertAction(label = stringResource(R.string.done), emphasised = false, onClick = onFinish)
                },
            )
        }
    }
}

@Composable
private fun QueuePlaylistSaveBottomSheet(
    onDismiss: () -> Unit,
    backdrop: Backdrop?,
    hazeState: HazeState?,
    content: @Composable (requestDismiss: () -> Unit) -> Unit,
) {
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val effectiveStyle = rememberEffectiveSurfaceStyle()
    val liquidGlass = effectiveStyle == SurfaceStyle.LIQUID_GLASS
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val glassSupported = isGlassSupported() && !reduceDynamicBlur
    val menuColors = iosMenuColors()
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f

    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val slideOffsetPx = with(density) { 44.dp.toPx() }
    val enterProgress = remember { Animatable(0f) }
    var readyToSlide by remember { mutableStateOf(false) }
    var isAnimating by remember { mutableStateOf(false) }
    var dismissing by remember { mutableStateOf(false) }

    var dragY by remember { mutableFloatStateOf(0f) }
    var sheetHeight by remember { mutableIntStateOf(0) }
    val animatedDragY by animateFloatAsState(
        targetValue = dragY,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "queueSaveSheetDragY",
    )

    LaunchedEffect(Unit) {
        if (reduceAnimation) {
            readyToSlide = true
            enterProgress.snapTo(1f)
            isAnimating = false
        } else {
            isAnimating = true
            val snapshotBackdrop = backdrop as? SnapshotBackdrop
            if (snapshotBackdrop != null && !snapshotBackdrop.hasStill && !reduceDynamicBlur) {
                withTimeoutOrNull(150L) {
                    snapshotFlow { snapshotBackdrop.hasStill }.first { it }
                }
            }
            withFrameNanos { }
            readyToSlide = true
            enterProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.86f,
                    stiffness = 460f,
                ),
            )
            isAnimating = false
        }
    }

    val requestDismiss: () -> Unit = {
        if (!dismissing) {
            dismissing = true
            if (reduceAnimation) {
                onDismiss()
            } else {
                scope.launch {
                    isAnimating = true
                    enterProgress.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = 200, easing = DreamyEaseOutEasing),
                    )
                    isAnimating = false
                    onDismiss()
                }
            }
        }
    }

    val handleColor = if (isDark) {
        Color.White.copy(alpha = 0.28f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.32f)
    }
    val hasLiveBackdrop = backdrop != null || hazeState != null
    val fillOverride = if (reduceDynamicBlur || !hasLiveBackdrop) {
        menuColors.fill.copy(alpha = 0.94f)
    } else {
        null
    }

    val p = enterProgress.value.coerceIn(0f, 1f)
    val dragAlpha = if (sheetHeight > 0) (1f - animatedDragY / sheetHeight).coerceIn(0f, 1f) else 1f
    val combinedAlpha = if (readyToSlide || reduceAnimation) p * dragAlpha else 0f

    BackHandler(enabled = true, onBack = requestDismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(100f)
            .containSheetGestures(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.44f * combinedAlpha))
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = requestDismiss,
                ),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .statusBarsPadding()
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                .padding(horizontal = 8.dp, vertical = 8.dp)
                .heightIn(max = 620.dp)
                .onSizeChanged { sheetHeight = it.height }
                .graphicsLayer {
                    if (!readyToSlide && !reduceAnimation) {
                        translationY = 0f
                        alpha = 0f
                    } else {
                        alpha = p
                        translationY = if (reduceAnimation) 0f else (1f - p) * slideOffsetPx + animatedDragY
                    }
                }
                .shadow(
                    elevation = 24.dp,
                    shape = RoundedCornerShape(30.dp),
                    ambientColor = Color.Black.copy(alpha = 0.30f),
                    spotColor = Color.Black.copy(alpha = 0.30f),
                )
                .iosMenuPanel(
                    colors = menuColors,
                    translucent = true,
                    backdrop = backdrop,
                    hazeState = hazeState,
                    isLiquidGlass = liquidGlass && glassSupported && backdrop != null,
                    fillOverride = fillOverride,
                    castsShadow = false,
                    freezeGeometry = { readyToSlide && (isAnimating || dragY > 0f || animatedDragY > 0.5f) },
                )
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = {},
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(sheetHeight) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                if (sheetHeight > 0 && dragY > sheetHeight * SAVE_SHEET_DISMISS_FRACTION) {
                                    requestDismiss()
                                } else {
                                    dragY = 0f
                                }
                            },
                            onDragCancel = { dragY = 0f },
                        ) { _, delta ->
                            dragY = (dragY + delta).coerceAtLeast(0f)
                        }
                    }
                    .padding(top = 10.dp, bottom = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(width = 36.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(handleColor),
                )
            }
            content(requestDismiss)
        }
    }
}

@Composable
private fun QueueSaveProgress(
    title: String,
    message: Int,
    backdrop: Backdrop?,
    hazeState: HazeState?,
) {
    FrostedQueueDialog(
        title = title,
        onDismiss = {},
        dismissable = false,
        backdrop = backdrop,
        hazeState = hazeState,
        body = {
            CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 2.5.dp,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(message),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 19.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        },
        actions = null,
    )
}

@Composable
private fun FrostedQueueDialog(
    title: String,
    onDismiss: () -> Unit,
    backdrop: Backdrop?,
    hazeState: HazeState?,
    dismissable: Boolean = true,
    body: @Composable ColumnScope.() -> Unit,
    actions: (@Composable ColumnScope.() -> Unit)?,
) {
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val effectiveStyle = rememberEffectiveSurfaceStyle()
    val liquidGlass = effectiveStyle == SurfaceStyle.LIQUID_GLASS
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val glassSupported = isGlassSupported() && !reduceDynamicBlur
    val menuColors = iosMenuColors()

    val enterProgress = remember { Animatable(0f) }
    var isAnimating by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (reduceAnimation) {
            enterProgress.snapTo(1f)
            isAnimating = false
        } else {
            isAnimating = true
            withFrameNanos { }
            enterProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 160, easing = DreamyEaseOutEasing),
            )
            isAnimating = false
        }
    }

    val p = enterProgress.value.coerceIn(0f, 1f)
    val hasLiveBackdrop = backdrop != null || hazeState != null
    val fillOverride = if (reduceDynamicBlur || !hasLiveBackdrop) {
        menuColors.fill.copy(alpha = 0.94f)
    } else {
        null
    }

    BackHandler(enabled = true) {
        if (dismissable) onDismiss()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(110f)
            .containSheetGestures(),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.44f * p))
                .clickable(
                    enabled = dismissable,
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = onDismiss,
                ),
        )
        Column(
            modifier = Modifier
                .padding(horizontal = 28.dp)
                .widthIn(max = 320.dp)
                .fillMaxWidth()
                .graphicsLayer { alpha = p }
                .shadow(
                    elevation = 24.dp,
                    shape = RoundedCornerShape(30.dp),
                    ambientColor = Color.Black.copy(alpha = 0.30f),
                    spotColor = Color.Black.copy(alpha = 0.30f),
                )
                .iosMenuPanel(
                    colors = menuColors,
                    translucent = true,
                    backdrop = backdrop,
                    hazeState = hazeState,
                    isLiquidGlass = liquidGlass && glassSupported && backdrop != null,
                    fillOverride = fillOverride,
                    castsShadow = false,
                    freezeGeometry = { isAnimating },
                )
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = {},
                ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 17.sp,
                        fontWeight = FontWeight.W600,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                body()
            }
            if (actions != null) {
                AlertRule()
                actions()
            }
        }
    }
}

@Composable
private fun QueueHistoryOptions(
    historySize: Int,
    included: Int,
    selected: QueueHistoryRange?,
    onSelect: (QueueHistoryRange?) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp)) {
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.queue_history_title).uppercase(Locale.getDefault()),
            style = MaterialTheme.typography.labelSmall.copy(
                letterSpacing = 1.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.queue_history_count, included, historySize),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            QueueHistoryRange.entries.forEach { option ->
                HistoryOptionPill(
                    label = if (option == QueueHistoryRange.ALL) {
                        stringResource(R.string.queue_history_all)
                    } else {
                        stringResource(R.string.queue_history_last, option.limit)
                    },
                    selected = selected == option,
                    enabled = historySize > 0,
                    onClick = { onSelect(option.takeUnless { selected == it }) },
                )
            }
        }
    }
}

@Composable
private fun HistoryOptionPill(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val content = if (selected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val pillBackground = if (selected) {
        MaterialTheme.colorScheme.primary
    } else if (isDark) {
        Color.White.copy(alpha = 0.10f)
    } else {
        Color.Black.copy(alpha = 0.06f)
    }
    val pillBorder = remember(selected, isDark) {
        if (selected) {
            Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
        } else if (isDark) {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.24f),
                    Color.White.copy(alpha = 0.08f),
                ),
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.65f),
                    Color.Black.copy(alpha = 0.10f),
                ),
            )
        }
    }
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .heightIn(min = 48.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(CircleShape)
            .background(pillBackground, CircleShape)
            .border(0.75.dp, pillBorder, CircleShape)
            .clickable(enabled = enabled, role = Role.Button) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
