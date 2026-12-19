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
package com.music.bitchord.ui.screens.settings.sections

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.CanvasProvider
import com.music.bitchord.data.settings.CoverAnimationMode
import com.music.bitchord.data.settings.OrderedToggle
import com.music.bitchord.data.settings.PlayerLayoutMode
import com.music.bitchord.data.settings.PlayerOptionsStyle
import com.music.bitchord.data.settings.ProgressBarStyle
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.player.PlayerCardSlot
import com.music.bitchord.ui.player.orderPlayerCardIds
import com.music.bitchord.ui.screens.ROW_INSET
import com.music.bitchord.ui.screens.ReorderableToggleList
import com.music.bitchord.ui.screens.RowDivider
import com.music.bitchord.ui.screens.SegmentedControl
import com.music.bitchord.ui.screens.SettingsGroup
import com.music.bitchord.ui.screens.SettingsRow
import com.music.bitchord.ui.screens.settings.localizedDetail
import com.music.bitchord.ui.screens.settings.localizedLabel
import kotlin.math.PI
import kotlin.math.sin

/**
 * Unified scrollable Customize Player UI bottom sheet opened from the Player's
 * bottom Customize button or Settings -> Your Preferences -> Customize Player UI.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerCustomizeSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
) {
    if (!visible) return

    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val spotifyToken by AppSettings.spotifySpdcToken.collectAsStateWithLifecycle()

    val initialProgressBarStyle = remember { AppSettings.progressBarStyle.value }
    val initialPlayerLayoutMode = remember { AppSettings.playerLayoutMode.value }
    val initialPlayerOptionsStyle = remember { AppSettings.playerOptionsStyle.value }
    val initialCoverAnimation = remember { AppSettings.coverAnimation.value }
    val initialHideLyricsPreview = remember { AppSettings.hideLyricsPreview.value }
    val initialHideSongStatus = remember { AppSettings.hideSongStatus.value }
    val initialTapToToggleFullScreen = remember { AppSettings.tapArtworkToToggleFullScreen.value }
    val initialAnimatedCanvas = remember { AppSettings.animatedCanvas.value }
    val initialCanvasOrder = remember { AppSettings.canvasProviderOrder.value }
    val initialDisabledCanvasProviders = remember { AppSettings.disabledCanvasProviders.value }
    val initialPlayerCardOrder = remember { orderPlayerCardIds(AppSettings.playerCardOrder.value) }
    val initialHiddenPlayerCards = remember { AppSettings.hiddenPlayerCards.value }

    var draftProgressBarStyle by remember { mutableStateOf(initialProgressBarStyle) }
    var draftPlayerLayoutMode by remember { mutableStateOf(initialPlayerLayoutMode) }
    var draftPlayerOptionsStyle by remember { mutableStateOf(initialPlayerOptionsStyle) }
    var draftCoverAnimation by remember { mutableStateOf(initialCoverAnimation) }
    var draftHideLyricsPreview by remember { mutableStateOf(initialHideLyricsPreview) }
    var draftHideSongStatus by remember { mutableStateOf(initialHideSongStatus) }
    var draftTapToToggleFullScreen by remember { mutableStateOf(initialTapToToggleFullScreen) }
    var draftAnimatedCanvas by remember { mutableStateOf(initialAnimatedCanvas) }
    var draftCanvasOrder by remember { mutableStateOf(initialCanvasOrder) }
    var draftDisabledCanvasProviders by remember { mutableStateOf(initialDisabledCanvasProviders) }
    var draftPlayerCardOrder by remember { mutableStateOf(initialPlayerCardOrder) }
    var draftHiddenPlayerCards by remember { mutableStateOf(initialHiddenPlayerCards) }
    var resetPlayerCards by remember { mutableStateOf(false) }
    var resetCanvasProviders by remember { mutableStateOf(false) }

    val committed = remember { booleanArrayOf(false) }
    fun commitOnce() {
        if (committed[0]) return
        committed[0] = true
        if (draftProgressBarStyle != initialProgressBarStyle) {
            AppSettings.setProgressBarStyle(draftProgressBarStyle)
        }
        if (draftPlayerLayoutMode != initialPlayerLayoutMode) {
            AppSettings.setPlayerLayoutMode(draftPlayerLayoutMode)
        }
        if (draftPlayerOptionsStyle != initialPlayerOptionsStyle) {
            AppSettings.setPlayerOptionsStyle(draftPlayerOptionsStyle)
        }
        if (draftCoverAnimation != initialCoverAnimation) {
            AppSettings.setCoverAnimation(draftCoverAnimation)
        }
        if (draftHideLyricsPreview != initialHideLyricsPreview) {
            AppSettings.setHideLyricsPreview(draftHideLyricsPreview)
        }
        if (draftHideSongStatus != initialHideSongStatus) {
            AppSettings.setHideSongStatus(draftHideSongStatus)
        }
        if (draftTapToToggleFullScreen != initialTapToToggleFullScreen) {
            AppSettings.setTapArtworkToToggleFullScreen(draftTapToToggleFullScreen)
        }
        if (draftAnimatedCanvas != initialAnimatedCanvas) {
            AppSettings.setAnimatedCanvas(draftAnimatedCanvas)
        }
        if (resetCanvasProviders &&
            draftCanvasOrder == CanvasProvider.defaultOrder &&
            draftDisabledCanvasProviders.isEmpty()
        ) {
            if (initialCanvasOrder != CanvasProvider.defaultOrder || initialDisabledCanvasProviders.isNotEmpty()) {
                AppSettings.resetCanvasProviderOrder()
            }
        } else {
            if (draftCanvasOrder != initialCanvasOrder) {
                AppSettings.setCanvasProviderOrder(draftCanvasOrder)
            }
            if (draftDisabledCanvasProviders != initialDisabledCanvasProviders) {
                val changedProviders = (initialDisabledCanvasProviders - draftDisabledCanvasProviders) +
                    (draftDisabledCanvasProviders - initialDisabledCanvasProviders)
                changedProviders.forEach { provider ->
                    AppSettings.setCanvasProviderEnabled(provider, provider !in draftDisabledCanvasProviders)
                }
            }
        }
        if (resetPlayerCards &&
            draftPlayerCardOrder == PlayerCardSlot.DEFAULT_ORDER &&
            draftHiddenPlayerCards.isEmpty()
        ) {
            if (initialPlayerCardOrder != PlayerCardSlot.DEFAULT_ORDER || initialHiddenPlayerCards.isNotEmpty()) {
                AppSettings.resetPlayerCards()
            }
        } else {
            if (draftPlayerCardOrder != initialPlayerCardOrder) {
                AppSettings.setPlayerCardOrder(draftPlayerCardOrder)
            }
            if (draftHiddenPlayerCards != initialHiddenPlayerCards) {
                if (draftHiddenPlayerCards.isEmpty()) {
                    AppSettings.showAllPlayerCards()
                } else {
                    val changedCards = (initialHiddenPlayerCards - draftHiddenPlayerCards) +
                        (draftHiddenPlayerCards - initialHiddenPlayerCards)
                    changedCards.forEach { id ->
                        AppSettings.setPlayerCardHidden(id, id in draftHiddenPlayerCards)
                    }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { commitOnce() }
    }

    val draftOrderedCards = remember(draftPlayerCardOrder) { orderPlayerCardIds(draftPlayerCardOrder) }
    val lyricsLabel = stringResource(R.string.player_card_lyrics)
    val playAlongLabel = stringResource(R.string.player_card_play_along)
    val songInfoLabel = stringResource(R.string.player_card_song_info)
    val artistLabel = stringResource(R.string.player_card_artist)

    var draggingCards by remember { mutableStateOf(false) }
    var draggingCanvasSources by remember { mutableStateOf(false) }
    val isDragging = draggingCards || draggingCanvasSources
    val latestIsDragging by rememberUpdatedState(isDragging)
    val confirmValueChange = remember {
        { target: SheetValue -> !latestIsDragging || target != SheetValue.Hidden }
    }
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = confirmValueChange,
    )
    val haptics = LocalHapticFeedback.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    ModalBottomSheet(
        onDismissRequest = {
            commitOnce()
            onDismiss()
        },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState(), enabled = !isDragging)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = stringResource(R.string.customize_player_ui),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )

            // 1. Visual 2x3 Live Progress Bar Style Picker
            Text(
                text = "Progress Bar",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.2.sp,
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 10.dp),
            )
            ProgressBarStyleGrid(
                selectedStyle = draftProgressBarStyle,
                isDark = isDark,
                reduceAnimation = reduceAnimation,
                onSelect = { style ->
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    draftProgressBarStyle = style
                },
                modifier = Modifier.padding(horizontal = 20.dp),
            )

            Spacer(Modifier.height(14.dp))

            // 2. Player Cards (drag-to-reorder & visibility controls)
            SettingsGroup(
                header = "Player Cards",
                footer = stringResource(R.string.drag_to_reorder),
            ) {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    ReorderableToggleList(
                        items = draftOrderedCards.map { id ->
                            OrderedToggle(item = id, enabled = id !in draftHiddenPlayerCards)
                        },
                        label = { id ->
                            when (id) {
                                PlayerCardSlot.LYRICS -> lyricsLabel
                                PlayerCardSlot.PLAY_ALONG -> playAlongLabel
                                PlayerCardSlot.SONG_INFO -> songInfoLabel
                                PlayerCardSlot.ARTIST -> artistLabel
                                else -> id
                            }
                        },
                        onChange = { updated ->
                            resetPlayerCards = false
                            draftPlayerCardOrder = updated.map { it.item }
                            draftHiddenPlayerCards = updated.filterNot { it.enabled }.map { it.item }.toSet()
                        },
                        scrollable = false,
                        onDraggingChange = { draggingCards = it },
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            ) {
                if (draftHiddenPlayerCards.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            resetPlayerCards = false
                            draftHiddenPlayerCards = emptySet()
                        },
                    ) {
                        Text(stringResource(R.string.shelves_show_all))
                    }
                }
                OutlinedButton(
                    onClick = {
                        resetPlayerCards = true
                        draftPlayerCardOrder = PlayerCardSlot.DEFAULT_ORDER
                        draftHiddenPlayerCards = emptySet()
                    },
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(stringResource(R.string.reset_to_default))
                }
            }

            // 3. Cover (Cover Animation, Animated Cover Art & Source Priority, synced with Settings -> Appearance -> Cover)
            SettingsGroup(header = stringResource(R.string.settings_cover)) {
                SettingsRow(
                    icon = Icons.Rounded.Animation,
                    title = stringResource(R.string.cover_animation),
                )
                val coverModes = CoverAnimationMode.entries
                SegmentedControl(
                    options = coverModes.map { option ->
                        stringResource(
                            when (option) {
                                CoverAnimationMode.NONE -> R.string.cover_animation_none
                                CoverAnimationMode.DIRECTIONAL_SWEEP -> R.string.cover_animation_sweep
                                CoverAnimationMode.DISINTEGRATE -> R.string.cover_animation_disintegrate
                            },
                        )
                    },
                    selectedIndex = coverModes.indexOf(draftCoverAnimation).coerceAtLeast(0),
                    onSelect = { index -> draftCoverAnimation = coverModes[index] },
                    modifier = Modifier.padding(start = ROW_INSET, end = ROW_INSET, bottom = 14.dp),
                )
                RowDivider()
                SettingsRow(
                    icon = Icons.Rounded.Animation,
                    title = stringResource(R.string.animated_cover_art),
                    subtitle = stringResource(R.string.animated_cover_art_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = draftAnimatedCanvas,
                            onCheckedChange = { draftAnimatedCanvas = it },
                        )
                    },
                    onClick = { draftAnimatedCanvas = !draftAnimatedCanvas },
                )
                if (draftAnimatedCanvas) {
                    RowDivider()
                    CoverPriorityHeader(
                        canReset = draftCanvasOrder != CanvasProvider.defaultOrder || draftDisabledCanvasProviders.isNotEmpty(),
                        onReset = {
                            resetCanvasProviders = true
                            draftCanvasOrder = CanvasProvider.defaultOrder
                            draftDisabledCanvasProviders = emptySet()
                        },
                    )
                    CoverPriorityList(
                        order = draftCanvasOrder,
                        disabledProviders = draftDisabledCanvasProviders,
                        spotifyConfigured = spotifyToken.isNotBlank(),
                        onReorder = { updatedOrder ->
                            resetCanvasProviders = false
                            draftCanvasOrder = updatedOrder
                        },
                        onToggleProvider = { provider, enabled ->
                            resetCanvasProviders = false
                            draftDisabledCanvasProviders = if (enabled) {
                                draftDisabledCanvasProviders - provider
                            } else {
                                draftDisabledCanvasProviders + provider
                            }
                        },
                        onDraggingChange = { draggingCanvasSources = it },
                    )
                }
            }

            // 4. Player UI Options (synced with Settings -> Appearance -> Player UI)
            SettingsGroup(header = "Player UI") {
                SettingsRow(
                    icon = Icons.Rounded.GraphicEq,
                    title = stringResource(R.string.player_layout),
                    subtitle = draftPlayerLayoutMode.localizedDetail(),
                )
                SegmentedControl(
                    options = PlayerLayoutMode.entries.map { it.localizedLabel() },
                    selectedIndex = PlayerLayoutMode.entries.indexOf(draftPlayerLayoutMode),
                    onSelect = { draftPlayerLayoutMode = PlayerLayoutMode.entries[it] },
                    modifier = Modifier.padding(start = ROW_INSET, end = ROW_INSET, bottom = 14.dp),
                )
                RowDivider()
                SettingsRow(
                    icon = Icons.Rounded.ViewCarousel,
                    title = stringResource(R.string.player_options_style),
                    subtitle = draftPlayerOptionsStyle.localizedDetail(),
                )
                SegmentedControl(
                    options = PlayerOptionsStyle.entries.map { it.localizedLabel() },
                    selectedIndex = PlayerOptionsStyle.entries.indexOf(draftPlayerOptionsStyle),
                    onSelect = { draftPlayerOptionsStyle = PlayerOptionsStyle.entries[it] },
                    modifier = Modifier.padding(start = ROW_INSET, end = ROW_INSET, bottom = 14.dp),
                )
                RowDivider()
                SettingsRow(
                    icon = Icons.Rounded.VisibilityOff,
                    title = stringResource(R.string.hide_lyrics_on_player),
                    subtitle = stringResource(R.string.hide_lyrics_on_player_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = draftHideLyricsPreview,
                            onCheckedChange = { draftHideLyricsPreview = it },
                        )
                    },
                    onClick = { draftHideLyricsPreview = !draftHideLyricsPreview },
                )
                RowDivider()
                SettingsRow(
                    icon = Icons.Rounded.VisibilityOff,
                    title = stringResource(R.string.hide_song_status),
                    subtitle = stringResource(R.string.hide_song_status_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = draftHideSongStatus,
                            onCheckedChange = { draftHideSongStatus = it },
                        )
                    },
                    onClick = { draftHideSongStatus = !draftHideSongStatus },
                )
                RowDivider()
                SettingsRow(
                    icon = Icons.Rounded.TouchApp,
                    title = stringResource(R.string.tap_artwork_toggle_fullscreen),
                    subtitle = stringResource(R.string.tap_artwork_toggle_fullscreen_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = draftTapToToggleFullScreen,
                            onCheckedChange = { draftTapToToggleFullScreen = it },
                        )
                    },
                    onClick = { draftTapToToggleFullScreen = !draftTapToToggleFullScreen },
                )
            }
        }
    }
}

@Composable
private fun ProgressBarStyleGrid(
    selectedStyle: ProgressBarStyle,
    isDark: Boolean,
    reduceAnimation: Boolean,
    onSelect: (ProgressBarStyle) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows = remember {
        listOf(
            ProgressBarStyle.OG_WAVE to ProgressBarStyle.AURORA_SILK,
            ProgressBarStyle.AUDIO_GRAPH to ProgressBarStyle.GLOW,
            ProgressBarStyle.PLAIN to ProgressBarStyle.SQUIGGLE,
        )
    }
    val phase = if (!reduceAnimation) {
        val transition = rememberInfiniteTransition(label = "progressStylePreview")
        val animPhase by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "progressStylePhase",
        )
        animPhase
    } else {
        0f
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        rows.forEach { (left, right) ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ProgressBarStyleCard(
                    style = left,
                    selected = selectedStyle == left,
                    isDark = isDark,
                    phase = phase,
                    onClick = { onSelect(left) },
                    modifier = Modifier.weight(1f),
                )
                ProgressBarStyleCard(
                    style = right,
                    selected = selectedStyle == right,
                    isDark = isDark,
                    phase = phase,
                    onClick = { onSelect(right) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun ProgressBarStyleCard(
    style: ProgressBarStyle,
    selected: Boolean,
    isDark: Boolean,
    phase: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(18.dp)
    val cardBg = if (isDark) Color(0xFF252529) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
    val selectedBorder = if (isDark) Color.White else MaterialTheme.colorScheme.onBackground
    val unselectedBorder = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f)
    val border = BorderStroke(
        width = if (selected) 2.dp else 1.dp,
        color = if (selected) selectedBorder else unselectedBorder,
    )
    val contentColor = if (isDark) Color.White else MaterialTheme.colorScheme.onSurface
    val accentColor = MaterialTheme.colorScheme.primary

    Surface(
        modifier = modifier
            .height(92.dp)
            .clickable(role = Role.RadioButton, onClick = onClick),
        shape = shape,
        color = cardBg,
        border = border,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp),
                ) {
                    drawProgressStylePreview(
                        style = style,
                        phase = phase,
                        isDark = isDark,
                        accent = accentColor,
                    )
                }
            }
            Text(
                text = style.label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 13.5.sp,
                ),
                color = contentColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}

private fun DrawScope.drawProgressStylePreview(
    style: ProgressBarStyle,
    phase: Float,
    isDark: Boolean,
    accent: Color,
) {
    val w = size.width
    val h = size.height
    val midY = h / 2f
    val active = if (isDark) Color.White else accent
    val track = if (isDark) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.16f)
    val splitBase = w * 0.54f
    val glowAccent = if (isDark) Color(0xFFFF7AA2) else accent

    when (style) {
        ProgressBarStyle.OG_WAVE -> {
            val split = splitBase + sin(phase) * 2.5.dp.toPx()
            drawLine(
                color = track,
                start = Offset(split + 3.dp.toPx(), midY),
                end = Offset(w, midY),
                strokeWidth = 2.8.dp.toPx(),
                cap = StrokeCap.Round,
            )
            val path = Path()
            val steps = 42
            val amp = 4.2.dp.toPx()
            for (i in 0..steps) {
                val t = i.toFloat() / steps
                val x = t * (split - 2.dp.toPx())
                val env = (t * 4f).coerceAtMost(1f) * ((1f - t) * 4f).coerceAtMost(1f)
                val y = midY + sin(t * 2f * Math.PI.toFloat() * 1.8f - phase) * amp * env
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                brush = Brush.horizontalGradient(
                    colors = listOf(glowAccent.copy(alpha = 0.9f), active),
                    startX = 0f,
                    endX = split.coerceAtLeast(1f),
                ),
                style = Stroke(width = 3.1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            drawCircle(
                color = glowAccent.copy(alpha = 0.34f),
                radius = 6.2.dp.toPx(),
                center = Offset(split, midY),
            )
            drawCircle(
                color = active,
                radius = 3.5.dp.toPx(),
                center = Offset(split, midY),
            )
        }

        ProgressBarStyle.AURORA_SILK -> {
            val split = splitBase
            val unplayedPath = Path()
            val unplayedSteps = 26
            for (i in 0..unplayedSteps) {
                val t = i.toFloat() / unplayedSteps
                val x = split + t * (w - split)
                val y = midY + sin(t * Math.PI.toFloat() * 2f + phase) * 2.dp.toPx()
                if (i == 0) unplayedPath.moveTo(x, y) else unplayedPath.lineTo(x, y)
            }
            drawPath(
                path = unplayedPath,
                color = track,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
            )

            val silkColors = listOf(
                glowAccent.copy(alpha = 0.42f),
                accent.copy(alpha = 0.65f),
                active.copy(alpha = 0.95f),
            )
            val steps = 40
            val span = (split - 2.dp.toPx()).coerceAtLeast(1f)
            silkColors.forEachIndexed { layerIndex, layerColor ->
                val layerPath = Path()
                val layerPhase = phase + layerIndex * 0.95f
                val amp = (4.8f - layerIndex * 0.7f).dp.toPx()
                for (i in 0..steps) {
                    val t = i.toFloat() / steps
                    val x = t * span
                    val env = (t * 4f).coerceAtMost(1f) * ((1f - t) * 4f).coerceAtMost(1f)
                    val y = midY + sin(t * 2f * Math.PI.toFloat() * 1.4f - layerPhase) * amp * env
                    if (i == 0) layerPath.moveTo(x, y) else layerPath.lineTo(x, y)
                }
                drawPath(
                    path = layerPath,
                    color = layerColor,
                    style = Stroke(
                        width = (3.4f - layerIndex * 0.6f).dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.55f), Color.Transparent),
                    center = Offset(split, midY),
                    radius = 8.dp.toPx(),
                ),
                radius = 8.dp.toPx(),
                center = Offset(split, midY),
            )
            drawCircle(
                color = Color.White,
                radius = 4.2.dp.toPx(),
                center = Offset(split, midY),
            )
            drawCircle(
                color = accent,
                radius = 2.2.dp.toPx(),
                center = Offset(split, midY),
            )
        }

        ProgressBarStyle.AUDIO_GRAPH -> {
            val barCount = 16
            val gap = 2.4.dp.toPx()
            val barWidth = ((w - gap * (barCount - 1)) / barCount).coerceAtLeast(2.dp.toPx())
            val maxBarH = 18.dp.toPx()
            val minBarH = 4.dp.toPx()
            val playedCutoff = 0.56f
            for (i in 0 until barCount) {
                val u = i.toFloat() / (barCount - 1).coerceAtLeast(1)
                val baseAmp = 0.35f + 0.55f * ((sin(i * 1.35f + 0.4f) + 1f) * 0.5f)
                val pulse = 0.78f + 0.22f * sin(phase * 1.5f + i * 0.7f)
                val barH = (minBarH + (maxBarH - minBarH) * baseAmp * pulse).coerceIn(minBarH, maxBarH)
                val x = i * (barWidth + gap)
                val barColor = if (u <= playedCutoff) {
                    if (u > playedCutoff - 0.15f) active else glowAccent.copy(alpha = 0.9f)
                } else {
                    track
                }
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(x, midY - barH / 2f),
                    size = Size(barWidth, barH),
                    cornerRadius = CornerRadius(barWidth / 2f),
                )
            }
        }

        ProgressBarStyle.GLOW -> {
            val barH = 6.5.dp.toPx()
            val pulse = 0.85f + 0.15f * sin(phase)
            val haloH = barH * (2.4f + 0.6f * ((sin(phase) + 1f) * 0.5f))
            val split = splitBase + sin(phase * 0.5f) * 1.5.dp.toPx()
            drawRoundRect(
                color = track,
                topLeft = Offset(0f, midY - barH / 2f),
                size = Size(w, barH),
                cornerRadius = CornerRadius(barH / 2f),
            )
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, glowAccent.copy(alpha = 0.52f * pulse), Color.Transparent),
                    startY = midY - haloH / 2f,
                    endY = midY + haloH / 2f,
                ),
                topLeft = Offset(0f, midY - haloH / 2f),
                size = Size(split, haloH),
                cornerRadius = CornerRadius(haloH / 2f),
            )
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(glowAccent.copy(alpha = 0.88f), active),
                    startX = 0f,
                    endX = split,
                ),
                topLeft = Offset(0f, midY - barH / 2f),
                size = Size(split, barH),
                cornerRadius = CornerRadius(barH / 2f),
            )
            drawCircle(
                color = active,
                radius = (3.8f + 0.6f * ((sin(phase) + 1f) * 0.5f)).dp.toPx(),
                center = Offset(split, midY),
            )
        }

        ProgressBarStyle.PLAIN -> {
            val barH = 5.5.dp.toPx()
            val travel = ((sin(phase) + 1f) * 0.5f) * (w * 0.08f)
            val split = (w * 0.52f + travel).coerceIn(barH, w)
            drawRoundRect(
                color = track,
                topLeft = Offset(0f, midY - barH / 2f),
                size = Size(w, barH),
                cornerRadius = CornerRadius(barH / 2f),
            )
            drawRoundRect(
                color = active,
                topLeft = Offset(0f, midY - barH / 2f),
                size = Size(split, barH),
                cornerRadius = CornerRadius(barH / 2f),
            )
        }

        ProgressBarStyle.SQUIGGLE -> {
            val split = splitBase
            drawLine(
                color = track,
                start = Offset(split + 4.dp.toPx(), midY),
                end = Offset(w, midY),
                strokeWidth = 2.8.dp.toPx(),
                cap = StrokeCap.Round,
            )
            val path = Path()
            val steps = 48
            val amp = 3.6.dp.toPx()
            val span = (split - 2.dp.toPx()).coerceAtLeast(1f)
            for (i in 0..steps) {
                val t = i.toFloat() / steps
                val x = t * span
                val env = (t * 5f).coerceAtMost(1f) * ((1f - t) * 5f).coerceAtMost(1f)
                val y = midY + sin(t * 2f * Math.PI.toFloat() * 3.0f - phase * 2f) * amp * env
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                color = active,
                style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            val thumbW = 3.dp.toPx()
            val thumbH = 12.dp.toPx()
            drawRoundRect(
                color = active,
                topLeft = Offset(split - thumbW / 2f, midY - thumbH / 2f),
                size = Size(thumbW, thumbH),
                cornerRadius = CornerRadius(thumbW / 2f),
            )
        }
    }
}
