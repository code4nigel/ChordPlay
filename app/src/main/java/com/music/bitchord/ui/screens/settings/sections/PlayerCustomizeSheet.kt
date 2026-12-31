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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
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
import com.music.bitchord.data.settings.OneUiProgressVariant
import com.music.bitchord.data.settings.PlayerLayoutMode
import com.music.bitchord.data.settings.PlayerOptionsStyle
import com.music.bitchord.ui.screens.SurfaceStyleChipRow
import com.music.bitchord.data.settings.ProgressBarStyle
import com.music.bitchord.data.settings.SurfaceStyle
import com.music.bitchord.ui.components.ChordPlaySlider
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.components.isGlassSupported
import com.music.bitchord.ui.player.PlayerCardSlot
import com.music.bitchord.ui.player.orderPlayerCardIds
import com.music.bitchord.ui.screens.ROW_INSET
import com.music.bitchord.ui.screens.ReorderableToggleList
import com.music.bitchord.ui.screens.RowDivider
import com.music.bitchord.ui.screens.SegmentedControl
import com.music.bitchord.ui.screens.SettingsGroup
import com.music.bitchord.ui.screens.SettingsRow
import com.music.bitchord.ui.screens.settings.localizedDescription
import com.music.bitchord.ui.screens.settings.localizedDetail
import com.music.bitchord.ui.screens.settings.localizedLabel
import kotlin.math.PI
import kotlin.math.cos
import java.util.Locale
import kotlin.math.exp
import kotlin.math.pow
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
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val liquidGlassSupported = isGlassSupported()
    val spotifyToken by AppSettings.spotifySpdcToken.collectAsStateWithLifecycle()

    val initialProgressBarStyle = remember { AppSettings.progressBarStyle.value }
    val initialSquiggleFrequency = remember { AppSettings.squiggleFrequency.value }
    val initialSquiggleAmplitude = remember { AppSettings.squiggleAmplitude.value }
    val initialSquiggleStrokeWidthDp = remember { AppSettings.squiggleStrokeWidthDp.value }
    val initialSquiggleSpeed = remember { AppSettings.squiggleSpeed.value }
    val initialSilkStrandsStrokeWidthDp = remember { AppSettings.silkStrandsStrokeWidthDp.value }
    val initialNeonWaveStrokeWidthDp = remember { AppSettings.neonWaveStrokeWidthDp.value }
    val initialOneUiWaveHeight = remember { AppSettings.oneUiWaveHeight.value }
    val initialOneUiWaveSpeed = remember { AppSettings.oneUiWaveSpeed.value }
    val initialOneUiProgressVariant = remember { AppSettings.oneUiProgressVariant.value }
    val initialPlayerLayoutMode = remember { AppSettings.playerLayoutMode.value }
    val initialSurfaceStyle = remember { AppSettings.surfaceStyle.value }
    val initialSyncSurfaceToNowPlaying = remember { AppSettings.syncSurfaceStyleToNowPlaying.value }
    val initialNowPlayingSurfaceStyle = remember { AppSettings.nowPlayingSurfaceStyle.value }
    val initialOpticalGlassV3Blur = remember { AppSettings.opticalGlassV3Blur.value }
    val initialOpticalGlassV3Depth = remember { AppSettings.opticalGlassV3Depth.value }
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
    var draftSquiggleFrequency by remember { mutableStateOf(initialSquiggleFrequency) }
    var draftSquiggleAmplitude by remember { mutableStateOf(initialSquiggleAmplitude) }
    var draftSquiggleStrokeWidthDp by remember { mutableStateOf(initialSquiggleStrokeWidthDp) }
    var draftSquiggleSpeed by remember { mutableStateOf(initialSquiggleSpeed) }
    var draftSilkStrandsStrokeWidthDp by remember { mutableStateOf(initialSilkStrandsStrokeWidthDp) }
    var draftNeonWaveStrokeWidthDp by remember { mutableStateOf(initialNeonWaveStrokeWidthDp) }
    var draftOneUiWaveHeight by remember { mutableStateOf(initialOneUiWaveHeight) }
    var draftOneUiWaveSpeed by remember { mutableStateOf(initialOneUiWaveSpeed) }
    var draftOneUiProgressVariant by remember { mutableStateOf(initialOneUiProgressVariant) }
    var draftPlayerLayoutMode by remember { mutableStateOf(initialPlayerLayoutMode) }
    var draftSurfaceStyle by remember { mutableStateOf(initialSurfaceStyle) }
    var draftSyncSurfaceToNowPlaying by remember { mutableStateOf(initialSyncSurfaceToNowPlaying) }
    var draftNowPlayingSurfaceStyle by remember { mutableStateOf(initialNowPlayingSurfaceStyle) }
    var draftOpticalGlassV3Blur by remember { mutableStateOf(initialOpticalGlassV3Blur) }
    var draftOpticalGlassV3Depth by remember { mutableStateOf(initialOpticalGlassV3Depth) }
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
        if (draftSquiggleFrequency != initialSquiggleFrequency) {
            AppSettings.setSquiggleFrequency(draftSquiggleFrequency)
        }
        if (draftSquiggleAmplitude != initialSquiggleAmplitude) {
            AppSettings.setSquiggleAmplitude(draftSquiggleAmplitude)
        }
        if (draftSquiggleStrokeWidthDp != initialSquiggleStrokeWidthDp) {
            AppSettings.setSquiggleStrokeWidthDp(draftSquiggleStrokeWidthDp)
        }
        if (draftSquiggleSpeed != initialSquiggleSpeed) {
            AppSettings.setSquiggleSpeed(draftSquiggleSpeed)
        }
        if (draftSilkStrandsStrokeWidthDp != initialSilkStrandsStrokeWidthDp) {
            AppSettings.setSilkStrandsStrokeWidthDp(draftSilkStrandsStrokeWidthDp)
        }
        if (draftNeonWaveStrokeWidthDp != initialNeonWaveStrokeWidthDp) {
            AppSettings.setNeonWaveStrokeWidthDp(draftNeonWaveStrokeWidthDp)
        }
        if (draftOneUiWaveHeight != initialOneUiWaveHeight) {
            AppSettings.setOneUiWaveHeight(draftOneUiWaveHeight)
        }
        if (draftOneUiWaveSpeed != initialOneUiWaveSpeed) {
            AppSettings.setOneUiWaveSpeed(draftOneUiWaveSpeed)
        }
        if (draftOneUiProgressVariant != initialOneUiProgressVariant) {
            AppSettings.setOneUiProgressVariant(draftOneUiProgressVariant)
        }
        if (draftPlayerLayoutMode != initialPlayerLayoutMode) {
            AppSettings.setPlayerLayoutMode(draftPlayerLayoutMode)
        }
        if (draftSurfaceStyle != initialSurfaceStyle) {
            AppSettings.setSurfaceStyle(draftSurfaceStyle)
        }
        if (draftSyncSurfaceToNowPlaying != initialSyncSurfaceToNowPlaying) {
            AppSettings.setSyncSurfaceStyleToNowPlaying(draftSyncSurfaceToNowPlaying)
        }
        if (draftNowPlayingSurfaceStyle != initialNowPlayingSurfaceStyle) {
            AppSettings.setNowPlayingSurfaceStyle(draftNowPlayingSurfaceStyle)
        }
        if (draftOpticalGlassV3Blur != initialOpticalGlassV3Blur) {
            AppSettings.setOpticalGlassV3Blur(draftOpticalGlassV3Blur)
        }
        if (draftOpticalGlassV3Depth != initialOpticalGlassV3Depth) {
            AppSettings.setOpticalGlassV3Depth(draftOpticalGlassV3Depth)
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

            // 1. Visual 2x4 Live Progress Bar Style Picker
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
                squiggleFrequency = draftSquiggleFrequency,
                squiggleAmplitude = draftSquiggleAmplitude,
                squiggleStrokeWidthDp = draftSquiggleStrokeWidthDp,
                squiggleSpeed = draftSquiggleSpeed,
                silkStrandsStrokeWidthDp = draftSilkStrandsStrokeWidthDp,
                neonWaveStrokeWidthDp = draftNeonWaveStrokeWidthDp,
                oneUiWaveHeight = draftOneUiWaveHeight,
                oneUiWaveSpeed = draftOneUiWaveSpeed,
                oneUiProgressVariant = draftOneUiProgressVariant,
                onSelect = { style ->
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    draftProgressBarStyle = style
                },
                modifier = Modifier.padding(horizontal = 20.dp),
            )

            AnimatedVisibility(
                visible = draftProgressBarStyle == ProgressBarStyle.SILK_STRANDS,
                enter = expandVertically(animationSpec = tween(220)) + fadeIn(animationSpec = tween(180)),
                exit = shrinkVertically(animationSpec = tween(180)) + fadeOut(animationSpec = tween(140)),
            ) {
                WaveThicknessPanel(
                    strokeWidthDp = draftSilkStrandsStrokeWidthDp,
                    onStrokeWidthChange = { draftSilkStrandsStrokeWidthDp = it },
                    isDark = isDark,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp),
                )
            }

            AnimatedVisibility(
                visible = draftProgressBarStyle == ProgressBarStyle.NEON_WAVE,
                enter = expandVertically(animationSpec = tween(220)) + fadeIn(animationSpec = tween(180)),
                exit = shrinkVertically(animationSpec = tween(180)) + fadeOut(animationSpec = tween(140)),
            ) {
                WaveThicknessPanel(
                    strokeWidthDp = draftNeonWaveStrokeWidthDp,
                    onStrokeWidthChange = { draftNeonWaveStrokeWidthDp = it },
                    isDark = isDark,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp),
                )
            }

            AnimatedVisibility(
                visible = draftProgressBarStyle == ProgressBarStyle.SQUIGGLE,
                enter = expandVertically(animationSpec = tween(220)) + fadeIn(animationSpec = tween(180)),
                exit = shrinkVertically(animationSpec = tween(180)) + fadeOut(animationSpec = tween(140)),
            ) {
                SquiggleCustomizationPanel(
                    frequency = draftSquiggleFrequency,
                    onFrequencyChange = { draftSquiggleFrequency = it },
                    amplitude = draftSquiggleAmplitude,
                    onAmplitudeChange = { draftSquiggleAmplitude = it },
                    strokeWidthDp = draftSquiggleStrokeWidthDp,
                    onStrokeWidthChange = { draftSquiggleStrokeWidthDp = it },
                    speed = draftSquiggleSpeed,
                    onSpeedChange = { raw ->
                        draftSquiggleSpeed = when {
                            raw < 0.1f -> 0f
                            raw < 0.2f -> 0.2f
                            else -> raw
                        }
                    },
                    isDark = isDark,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp),
                )
            }

            AnimatedVisibility(
                visible = draftProgressBarStyle == ProgressBarStyle.ONE_UI,
                enter = expandVertically(animationSpec = tween(220)) + fadeIn(animationSpec = tween(180)),
                exit = shrinkVertically(animationSpec = tween(180)) + fadeOut(animationSpec = tween(140)),
            ) {
                OneUiCustomizationPanel(
                    heightScale = draftOneUiWaveHeight,
                    onHeightChange = { draftOneUiWaveHeight = it },
                    speedScale = draftOneUiWaveSpeed,
                    onSpeedChange = { draftOneUiWaveSpeed = it },
                    variant = draftOneUiProgressVariant,
                    onVariantChange = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        draftOneUiProgressVariant = it
                    },
                    isDark = isDark,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp),
                )
            }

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
                val activeDraftNowPlayingStyle = if (draftSyncSurfaceToNowPlaying) {
                    draftSurfaceStyle
                } else {
                    draftNowPlayingSurfaceStyle
                }
                val anyDraftGlassV3 = draftSurfaceStyle == SurfaceStyle.OPTICAL_GLASS_V3 ||
                    activeDraftNowPlayingStyle == SurfaceStyle.OPTICAL_GLASS_V3
                val surfaceStyleSubtitle = when {
                    reduceDynamicBlur -> stringResource(R.string.surface_style_blur_reduced)
                    draftSurfaceStyle.isLiquidLike && !liquidGlassSupported ->
                        stringResource(R.string.surface_style_unavailable)
                    else -> draftSurfaceStyle.localizedDescription()
                }
                SettingsRow(
                    icon = Icons.Rounded.WaterDrop,
                    title = stringResource(R.string.surface_style),
                    subtitle = surfaceStyleSubtitle,
                )
                SurfaceStyleChipRow(
                    options = SurfaceStyle.entries.map { it.localizedLabel() },
                    selectedIndex = SurfaceStyle.entries.indexOf(draftSurfaceStyle),
                    onSelect = { draftSurfaceStyle = SurfaceStyle.entries[it] },
                    modifier = Modifier.padding(start = ROW_INSET, end = ROW_INSET, bottom = 10.dp),
                )
                SettingsRow(
                    icon = Icons.Rounded.Tune,
                    title = stringResource(R.string.surface_style_sync_now_playing),
                    subtitle = stringResource(R.string.surface_style_sync_now_playing_desc),
                    trailing = {
                        IosSwitch(
                            checked = draftSyncSurfaceToNowPlaying,
                            onCheckedChange = { draftSyncSurfaceToNowPlaying = it },
                        )
                    },
                    onClick = { draftSyncSurfaceToNowPlaying = !draftSyncSurfaceToNowPlaying },
                )
                AnimatedVisibility(
                    visible = !draftSyncSurfaceToNowPlaying,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        SettingsRow(
                            icon = Icons.Rounded.WaterDrop,
                            title = stringResource(R.string.now_playing_surface_style),
                            subtitle = draftNowPlayingSurfaceStyle.localizedDescription(),
                        )
                        SurfaceStyleChipRow(
                            options = SurfaceStyle.entries.map { it.localizedLabel() },
                            selectedIndex = SurfaceStyle.entries.indexOf(draftNowPlayingSurfaceStyle),
                            onSelect = { draftNowPlayingSurfaceStyle = SurfaceStyle.entries[it] },
                            modifier = Modifier.padding(start = ROW_INSET, end = ROW_INSET, bottom = 10.dp),
                        )
                    }
                }
                AnimatedVisibility(
                    visible = anyDraftGlassV3 &&
                        liquidGlassSupported && !reduceDynamicBlur,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = ROW_INSET, end = ROW_INSET, top = 2.dp, bottom = 12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = stringResource(R.string.glass_depth),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = stringResource(R.string.glass_depth_subtitle),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = "${(draftOpticalGlassV3Depth * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        ChordPlaySlider(
                            value = draftOpticalGlassV3Depth,
                            onValueChange = { draftOpticalGlassV3Depth = it },
                            valueRange = 0f..1f,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = "Blur Strength",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "0% crystal clear lens to 100% frosted glass",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = "${(draftOpticalGlassV3Blur * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        ChordPlaySlider(
                            value = draftOpticalGlassV3Blur,
                            onValueChange = { draftOpticalGlassV3Blur = it },
                            valueRange = 0f..1f,
                        )
                    }
                }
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
    squiggleFrequency: Float,
    squiggleAmplitude: Float,
    squiggleStrokeWidthDp: Float,
    squiggleSpeed: Float,
    silkStrandsStrokeWidthDp: Float,
    neonWaveStrokeWidthDp: Float,
    oneUiWaveHeight: Float,
    oneUiWaveSpeed: Float,
    oneUiProgressVariant: OneUiProgressVariant,
    onSelect: (ProgressBarStyle) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows: List<Pair<ProgressBarStyle, ProgressBarStyle?>> = remember {
        listOf(
            ProgressBarStyle.OG_WAVE to ProgressBarStyle.AURORA_SILK,
            ProgressBarStyle.NEON_WAVE to ProgressBarStyle.SILK_STRANDS,
            ProgressBarStyle.AUDIO_GRAPH to ProgressBarStyle.GLOW,
            ProgressBarStyle.PLAIN to ProgressBarStyle.SQUIGGLE,
            ProgressBarStyle.ONE_UI to null,
        )
    }
    var animatingStyle by remember { mutableStateOf<ProgressBarStyle?>(null) }
    val activePhaseState = com.music.bitchord.ui.components.rememberAmbientPhase(
        active = animatingStyle != null && !reduceAnimation,
        speedRadPerSec = (2.0 * PI / 2.4).toFloat(),
        respectPageActive = false,
        overrideReduceAnimation = reduceAnimation,
    )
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
                    phaseProvider = if (animatingStyle == left && !reduceAnimation) {
                        { activePhaseState.value }
                    } else {
                        { 0f }
                    },
                    reduceAnimation = reduceAnimation,
                    squiggleFrequency = squiggleFrequency,
                    squiggleAmplitude = squiggleAmplitude,
                    squiggleStrokeWidthDp = squiggleStrokeWidthDp,
                    squiggleSpeed = squiggleSpeed,
                    silkStrandsStrokeWidthDp = silkStrandsStrokeWidthDp,
                    neonWaveStrokeWidthDp = neonWaveStrokeWidthDp,
                    oneUiWaveHeight = oneUiWaveHeight,
                    oneUiWaveSpeed = oneUiWaveSpeed,
                    oneUiProgressVariant = oneUiProgressVariant,
                    onClick = {
                        onSelect(left)
                        animatingStyle = if (animatingStyle == left) null else left
                    },
                    modifier = Modifier.weight(1f),
                )
                if (right != null) {
                    ProgressBarStyleCard(
                        style = right,
                        selected = selectedStyle == right,
                        isDark = isDark,
                        phaseProvider = if (animatingStyle == right && !reduceAnimation) {
                            { activePhaseState.value }
                        } else {
                            { 0f }
                        },
                        reduceAnimation = reduceAnimation,
                        squiggleFrequency = squiggleFrequency,
                        squiggleAmplitude = squiggleAmplitude,
                        squiggleStrokeWidthDp = squiggleStrokeWidthDp,
                        squiggleSpeed = squiggleSpeed,
                        silkStrandsStrokeWidthDp = silkStrandsStrokeWidthDp,
                        neonWaveStrokeWidthDp = neonWaveStrokeWidthDp,
                        oneUiWaveHeight = oneUiWaveHeight,
                        oneUiWaveSpeed = oneUiWaveSpeed,
                        oneUiProgressVariant = oneUiProgressVariant,
                        onClick = {
                            onSelect(right)
                            animatingStyle = if (animatingStyle == right) null else right
                        },
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

private class ProgressPreviewScratch {
    val p1 = Path()
    val p2 = Path()
    val p3 = Path()
    val p4 = Path()
}

@Composable
private fun ProgressBarStyleCard(
    style: ProgressBarStyle,
    selected: Boolean,
    isDark: Boolean,
    phaseProvider: () -> Float,
    reduceAnimation: Boolean,
    squiggleFrequency: Float,
    squiggleAmplitude: Float,
    squiggleStrokeWidthDp: Float,
    squiggleSpeed: Float,
    silkStrandsStrokeWidthDp: Float,
    neonWaveStrokeWidthDp: Float,
    oneUiWaveHeight: Float,
    oneUiWaveSpeed: Float,
    oneUiProgressVariant: OneUiProgressVariant,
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
                val scratch = remember { ProgressPreviewScratch() }
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp),
                ) {
                    drawProgressStylePreview(
                        style = style,
                        phase = phaseProvider(),
                        isDark = isDark,
                        accent = accentColor,
                        reduceAnimation = reduceAnimation,
                        squiggleFrequency = squiggleFrequency,
                        squiggleAmplitude = squiggleAmplitude,
                        squiggleStrokeWidthDp = squiggleStrokeWidthDp,
                        squiggleSpeed = squiggleSpeed,
                        silkStrandsStrokeWidthDp = silkStrandsStrokeWidthDp,
                        neonWaveStrokeWidthDp = neonWaveStrokeWidthDp,
                        oneUiWaveHeight = oneUiWaveHeight,
                        oneUiWaveSpeed = oneUiWaveSpeed,
                        oneUiProgressVariant = oneUiProgressVariant,
                        scratch = scratch,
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
    reduceAnimation: Boolean = false,
    squiggleFrequency: Float = 1.0f,
    squiggleAmplitude: Float = 1.0f,
    squiggleStrokeWidthDp: Float = AppSettings.DEFAULT_WAVE_STROKE_WIDTH_DP,
    squiggleSpeed: Float = 1.0f,
    silkStrandsStrokeWidthDp: Float = AppSettings.DEFAULT_WAVE_STROKE_WIDTH_DP,
    neonWaveStrokeWidthDp: Float = AppSettings.DEFAULT_WAVE_STROKE_WIDTH_DP,
    oneUiWaveHeight: Float = 1.0f,
    oneUiWaveSpeed: Float = 1.0f,
    oneUiProgressVariant: OneUiProgressVariant = OneUiProgressVariant.ONE_UI,
    scratch: ProgressPreviewScratch = ProgressPreviewScratch(),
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
            val midWaveY = h * 0.62f
            val maxAmp = h * 0.44f
            val orbRadius = 3.8.dp.toPx()
            val split = (orbRadius + 0.56f * (w - 2f * orbRadius)).coerceIn(orbRadius, w - orbRadius)
            val steps = 64

            fun samplePeak(t: Float): Float {
                val p1 = 0.72f * exp(-((t - 0.16f) / 0.08f).pow(2))
                val p2 = 0.96f * exp(-((t - 0.36f) / 0.09f).pow(2))
                val p3 = 0.68f * exp(-((t - 0.58f) / 0.08f).pow(2))
                val p4 = 0.88f * exp(-((t - 0.80f) / 0.09f).pow(2))
                val detail = 0.06f * sin(t * 18f) + 0.04f * cos(t * 27f)
                val taper = sin((t * PI).toFloat()).coerceIn(0f, 1f)
                val breath = 0.05f * sin(t * 12f + phase)
                return ((0.14f + p1 + p2 + p3 + p4 + detail) * (0.35f + 0.65f * taper) + breath).coerceIn(0.06f, 1.0f)
            }

            val upperPath = scratch.p1.apply { reset() }
            val upperFillPath = scratch.p2.apply { reset() }
            val lowerPath = scratch.p3.apply { reset() }
            upperFillPath.moveTo(0f, midWaveY)
            for (i in 0..steps) {
                val t = i.toFloat() / steps
                val x = t * w
                val env = samplePeak(t)
                val uy = midWaveY - env * maxAmp
                val ly = midWaveY + (env * 0.44f + 0.03f * cos(t * 14f - phase)) * maxAmp
                if (i == 0) {
                    upperPath.moveTo(x, uy)
                    lowerPath.moveTo(x, ly)
                } else {
                    upperPath.lineTo(x, uy)
                    lowerPath.lineTo(x, ly)
                }
                upperFillPath.lineTo(x, uy)
            }
            upperFillPath.lineTo(w, midWaveY)
            upperFillPath.close()

            clipRect(left = split, top = 0f, right = w, bottom = h) {
                drawLine(
                    color = track,
                    start = Offset(0f, midWaveY),
                    end = Offset(w, midWaveY),
                    strokeWidth = 1.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawPath(
                    path = upperFillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(contentLineAlpha(isDark, 0.12f), Color.Transparent),
                        startY = midWaveY - maxAmp,
                        endY = midWaveY,
                    ),
                )
                drawPath(
                    path = upperPath,
                    color = contentLineAlpha(isDark, 0.26f),
                    style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                drawPath(
                    path = lowerPath,
                    color = contentLineAlpha(isDark, 0.16f),
                    style = Stroke(width = 1.0.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }

            clipRect(left = 0f, top = 0f, right = split, bottom = h) {
                drawPath(
                    path = upperFillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(glowAccent.copy(alpha = 0.56f), accent.copy(alpha = 0.20f), Color.Transparent),
                        startY = midWaveY - maxAmp,
                        endY = midWaveY + 2.dp.toPx(),
                    ),
                )
                drawLine(
                    brush = Brush.horizontalGradient(
                        colors = listOf(glowAccent, accent),
                        startX = 0f,
                        endX = split.coerceAtLeast(1f),
                    ),
                    start = Offset(0f, midWaveY),
                    end = Offset(split, midWaveY),
                    strokeWidth = 1.9.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawPath(
                    path = upperPath,
                    color = glowAccent.copy(alpha = 0.36f),
                    style = Stroke(width = 3.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                drawPath(
                    path = upperPath,
                    brush = Brush.horizontalGradient(
                        colors = listOf(glowAccent, active),
                        startX = 0f,
                        endX = split.coerceAtLeast(1f),
                    ),
                    style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }

            val crest = Offset(split, midWaveY)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glowAccent.copy(alpha = 0.60f), Color.Transparent),
                    center = crest,
                    radius = orbRadius * 2.3f,
                ),
                radius = orbRadius * 2.3f,
                center = crest,
            )
            drawCircle(
                color = glowAccent,
                radius = orbRadius,
                center = crest,
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.94f),
                radius = orbRadius,
                center = crest,
                style = Stroke(width = 1.3.dp.toPx()),
            )
        }

        ProgressBarStyle.AURORA_SILK -> {
            val midWaveY = h * 0.62f
            val maxAmp = h * 0.46f
            val orbRadius = 3.6.dp.toPx()
            val split = (orbRadius + 0.56f * (w - 2f * orbRadius)).coerceIn(orbRadius, w - orbRadius)
            val steps = 64

            fun sampleSilkBase(t: Float): Float {
                val p1 = 0.66f * exp(-((t - 0.18f) / 0.10f).pow(2))
                val p2 = 0.92f * exp(-((t - 0.40f) / 0.11f).pow(2))
                val p3 = 0.72f * exp(-((t - 0.64f) / 0.10f).pow(2))
                val p4 = 0.78f * exp(-((t - 0.84f) / 0.09f).pow(2))
                val taper = sin((t * PI).toFloat()).coerceAtLeast(0f).pow(0.68f)
                return ((0.16f + p1 + p2 + p3 + p4) * (0.40f + 0.60f * taper)).coerceIn(0.06f, 1.0f)
            }

            val upperPath = scratch.p1.apply { reset() }
            val upperFillPath = scratch.p2.apply { reset() }
            val veilPath = scratch.p3.apply { reset() }
            val lowerPath = scratch.p4.apply { reset() }
            upperFillPath.moveTo(0f, midWaveY)
            for (i in 0..steps) {
                val u = i.toFloat() / steps
                val x = u * w
                val env = sin(PI * u).toFloat().coerceAtLeast(0f).pow(0.68f)
                val base = sampleSilkBase(u)
                val ripple = 0.055f * (sin(u * 13f - phase) + 0.45f * cos(u * 21f + phase * 0.72f))
                val upperAmp = (base + ripple * env).coerceIn(0.06f, 1.04f)
                val uy = (midWaveY - upperAmp * maxAmp).coerceIn(1.dp.toPx(), h - 1.dp.toPx())
                val veilOffset = 0.12f * sin(u * 11f + phase * 0.85f + 1.4f) * env
                val veilAmp = (base * 0.74f + veilOffset).coerceIn(0.04f, 0.94f)
                val vy = (midWaveY - veilAmp * maxAmp).coerceIn(1.dp.toPx(), h - 1.dp.toPx())
                val lowerAmp = (base * 0.34f + 0.04f * cos(u * 15f - phase * 0.7f) * env).coerceIn(0.02f, 0.50f)
                val ly = (midWaveY + lowerAmp * maxAmp).coerceIn(midWaveY, h - 1.dp.toPx())

                if (i == 0) {
                    upperPath.moveTo(x, uy)
                    veilPath.moveTo(x, vy)
                    lowerPath.moveTo(x, ly)
                } else {
                    upperPath.lineTo(x, uy)
                    veilPath.lineTo(x, vy)
                    lowerPath.lineTo(x, ly)
                }
                upperFillPath.lineTo(x, uy)
            }
            upperFillPath.lineTo(w, midWaveY)
            upperFillPath.close()

            clipRect(left = split, top = 0f, right = w, bottom = h) {
                drawLine(
                    color = track,
                    start = Offset(0f, midWaveY),
                    end = Offset(w, midWaveY),
                    strokeWidth = 1.1.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawPath(
                    path = upperFillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(contentLineAlpha(isDark, 0.10f), Color.Transparent),
                        startY = midWaveY - maxAmp,
                        endY = midWaveY,
                    ),
                )
                drawPath(
                    path = veilPath,
                    color = contentLineAlpha(isDark, 0.14f),
                    style = Stroke(width = 0.95.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                drawPath(
                    path = upperPath,
                    color = contentLineAlpha(isDark, 0.25f),
                    style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                drawPath(
                    path = lowerPath,
                    color = contentLineAlpha(isDark, 0.14f),
                    style = Stroke(width = 0.9.dp.toPx(), cap = StrokeCap.Round),
                )
            }

            clipRect(left = 0f, top = 0f, right = split, bottom = h) {
                val endX = split.coerceAtLeast(1f)
                drawPath(
                    path = upperFillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(glowAccent.copy(alpha = 0.48f), accent.copy(alpha = 0.18f), Color.Transparent),
                        startY = midWaveY - maxAmp,
                        endY = midWaveY + 2.dp.toPx(),
                    ),
                )
                drawLine(
                    brush = Brush.horizontalGradient(
                        0.00f to accent.copy(alpha = 0.72f),
                        0.65f to glowAccent,
                        1.00f to active,
                        startX = 0f,
                        endX = endX,
                    ),
                    start = Offset(0f, midWaveY),
                    end = Offset(split, midWaveY),
                    strokeWidth = 1.8.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawPath(
                    path = lowerPath,
                    brush = Brush.horizontalGradient(
                        colors = listOf(accent.copy(alpha = 0.24f), glowAccent.copy(alpha = 0.42f)),
                        startX = 0f,
                        endX = endX,
                    ),
                    style = Stroke(width = 1.0.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                drawPath(
                    path = veilPath,
                    brush = Brush.horizontalGradient(
                        0.00f to glowAccent.copy(alpha = 0.30f),
                        0.70f to accent.copy(alpha = 0.64f),
                        1.00f to active.copy(alpha = 0.78f),
                        startX = 0f,
                        endX = endX,
                    ),
                    style = Stroke(width = 1.35.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                drawPath(
                    path = upperPath,
                    brush = Brush.horizontalGradient(
                        colors = listOf(accent.copy(alpha = 0.30f), glowAccent.copy(alpha = 0.48f)),
                        startX = 0f,
                        endX = endX,
                    ),
                    style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                drawPath(
                    path = upperPath,
                    brush = Brush.horizontalGradient(
                        0.00f to accent,
                        0.60f to glowAccent,
                        1.00f to active,
                        startX = 0f,
                        endX = endX,
                    ),
                    style = Stroke(width = 1.65.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                drawPath(
                    path = upperPath,
                    brush = Brush.horizontalGradient(
                        0.00f to accent.copy(alpha = 0.24f),
                        0.65f to glowAccent.copy(alpha = 0.76f),
                        1.00f to Color.White.copy(alpha = 0.94f),
                        startX = 0f,
                        endX = endX,
                    ),
                    style = Stroke(width = 0.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }

            val crest = Offset(split, midWaveY)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glowAccent.copy(alpha = 0.62f), accent.copy(alpha = 0.22f), Color.Transparent),
                    center = crest,
                    radius = orbRadius * 2.5f,
                ),
                radius = orbRadius * 2.5f,
                center = crest,
            )
            drawCircle(
                color = glowAccent,
                radius = orbRadius,
                center = crest,
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.94f),
                radius = orbRadius,
                center = crest,
                style = Stroke(width = 1.3.dp.toPx()),
            )
        }

        ProgressBarStyle.NEON_WAVE -> {
            val split = splitBase + sin(phase) * 2.5.dp.toPx()
            drawLine(
                color = track,
                start = Offset(split + 3.dp.toPx(), midY),
                end = Offset(w, midY),
                strokeWidth = 2.8.dp.toPx(),
                cap = StrokeCap.Round,
            )
            val path = scratch.p1.apply { reset() }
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
                style = Stroke(
                    width = neonWaveStrokeWidthDp.coerceIn(
                        AppSettings.MIN_WAVE_STROKE_WIDTH_DP,
                        AppSettings.MAX_WAVE_STROKE_WIDTH_DP,
                    ).dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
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

        ProgressBarStyle.SILK_STRANDS -> {
            val split = splitBase
            val unplayedPath = scratch.p1.apply { reset() }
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
            val baseSilkWidth = silkStrandsStrokeWidthDp.coerceIn(
                AppSettings.MIN_WAVE_STROKE_WIDTH_DP,
                AppSettings.MAX_WAVE_STROKE_WIDTH_DP,
            )
            silkColors.forEachIndexed { layerIndex, layerColor ->
                val layerPath = scratch.p2.apply { reset() }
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
                        width = (baseSilkWidth - layerIndex * 0.6f).coerceAtLeast(0.8f).dp.toPx(),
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
            val dotRadius = 4.2.dp.toPx()
            val rightStart = split + dotRadius * 1.2f
            if (rightStart < w) {
                drawLine(
                    color = track,
                    start = Offset(rightStart, midY),
                    end = Offset(w, midY),
                    strokeWidth = 2.8.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            val path = scratch.p1.apply { reset() }
            val steps = 72
            val amp = (3.6f * squiggleAmplitude.coerceIn(AppSettings.MIN_SQUIGGLE_AMPLITUDE, AppSettings.MAX_SQUIGGLE_AMPLITUDE)).dp.toPx()
            val span = (split - dotRadius * 0.9f).coerceAtLeast(1f)
            val cycles = 3.0f * squiggleFrequency.coerceIn(AppSettings.MIN_SQUIGGLE_FREQUENCY, AppSettings.MAX_SQUIGGLE_FREQUENCY)
            val phaseOffset = if (reduceAnimation || squiggleSpeed <= 0.01f) 0f else phase * squiggleSpeed * 2f
            for (i in 0..steps) {
                val t = i.toFloat() / steps
                val x = t * span
                val env = (t * 5f).coerceAtMost(1f) * ((1f - t) * 5f).coerceAtMost(1f)
                val y = midY + sin(t * 2f * Math.PI.toFloat() * cycles - phaseOffset) * amp * env
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                color = active,
                style = Stroke(
                    width = squiggleStrokeWidthDp.coerceIn(
                    AppSettings.MIN_WAVE_STROKE_WIDTH_DP,
                    AppSettings.MAX_WAVE_STROKE_WIDTH_DP,
                ).dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
            val dotCenter = Offset(split, midY)
            drawCircle(
                color = active.copy(alpha = 0.28f),
                radius = dotRadius * 1.9f,
                center = dotCenter,
            )
            drawCircle(
                color = active,
                radius = dotRadius,
                center = dotCenter,
            )
        }

        ProgressBarStyle.ONE_UI -> {
            val isThin = oneUiProgressVariant == OneUiProgressVariant.THIN
            val trackY = h * 0.72f
            val trackH = (if (isThin) 2.2.dp else 3.4.dp).toPx()
            val pad = (if (isThin) 4.dp else 6.dp).toPx()
            val split = (pad + (w - pad * 2f) * 0.62f).coerceIn(pad, w - pad)
            val activeLen = (split - pad).coerceAtLeast(1f)
            val animPhase = if (reduceAnimation) 0f else phase * oneUiWaveSpeed.coerceIn(
                AppSettings.MIN_ONE_UI_WAVE_SPEED,
                AppSettings.MAX_ONE_UI_WAVE_SPEED,
            ) * 1.4f
            val variantAmp = if (isThin) 0.68f else 1.0f
            val maxAmp = (h * 0.56f * oneUiWaveHeight.coerceIn(
                AppSettings.MIN_ONE_UI_WAVE_HEIGHT,
                AppSettings.MAX_ONE_UI_WAVE_HEIGHT,
            ) * variantAmp).coerceAtMost(trackY - 1.dp.toPx())

            // Inactive track
            drawRoundRect(
                color = track,
                topLeft = Offset(pad, trackY - trackH / 2f),
                size = Size((w - pad * 2f).coerceAtLeast(0f), trackH),
                cornerRadius = CornerRadius(trackH / 2f),
            )

            // 3-layer aurora ribbons rising above active segment
            val baseColor = if (isDark) accent else accent
            val waveColors = listOf(
                baseColor.copy(alpha = 0.42f),
                androidx.compose.ui.graphics.lerp(baseColor, Color.White, 0.48f).copy(alpha = 0.58f),
                Color.White.copy(alpha = if (isDark) 0.66f else 0.78f),
            )
            val waveAmps = floatArrayOf(0.72f, 0.94f, 0.80f)
            val waveFreqs = arrayOf(
                floatArrayOf(2.1f, 3.7f),
                floatArrayOf(1.7f, 2.9f, 4.3f),
                floatArrayOf(2.3f, 3.9f),
            )
            val waveSpeeds = arrayOf(
                floatArrayOf(1.0f, 1.5f),
                floatArrayOf(1.3f, 1.8f, 0.9f),
                floatArrayOf(1.6f, 2.1f),
            )
            val wavePhases = arrayOf(
                floatArrayOf(0.0f, 1.4f),
                floatArrayOf(1.2f, 2.8f, 0.5f),
                floatArrayOf(2.5f, 0.7f),
            )
            val baseY = trackY - trackH * 0.1f
            val steps = 36
            clipRect(left = pad, top = 0f, right = split, bottom = trackY + trackH * 0.5f) {
                for (layer in 0..2) {
                    val path = scratch.p1.apply { reset() }
                    path.moveTo(pad, baseY)
                    for (i in 0..steps) {
                        val u = i.toFloat() / steps
                        val x = pad + u * activeLen
                        val env = sin(Math.PI.toFloat() * u).coerceAtLeast(0f).pow(1.35f)
                        var sum = 0f
                        val freqs = waveFreqs[layer]
                        val speeds = waveSpeeds[layer]
                        val phases = wavePhases[layer]
                        for (k in freqs.indices) {
                            val weight = when (k) {
                                0 -> 0.55f
                                1 -> 0.32f
                                else -> 0.18f
                            }
                            sum += weight * sin(u * Math.PI.toFloat() * freqs[k] * 2f - animPhase * speeds[k] + phases[k])
                        }
                        val swell = 0.48f + 0.52f * sum
                        val breathing = 0.86f + 0.14f * sin(animPhase * 1.15f + layer * 1.8f)
                        val height = (env * swell * breathing * maxAmp * waveAmps[layer]).coerceAtLeast(0f)
                        path.lineTo(x, baseY - height)
                    }
                    path.lineTo(split, baseY)
                    path.close()
                    drawPath(
                        path = path,
                        color = waveColors[layer],
                        blendMode = if (layer == 2) BlendMode.Plus else BlendMode.SrcOver,
                    )
                }
            }

            // Active track
            drawRoundRect(
                color = baseColor,
                topLeft = Offset(pad, trackY - trackH / 2f),
                size = Size(activeLen, trackH),
                cornerRadius = CornerRadius(trackH / 2f),
            )

            // Thumb
            val center = Offset(split, trackY)
            if (isThin) {
                drawCircle(
                    color = active,
                    radius = 3.6.dp.toPx(),
                    center = center,
                )
            } else {
                val r = 5.4.dp.toPx()
                drawCircle(
                    color = baseColor,
                    radius = r,
                    center = center,
                )
                drawCircle(
                    color = Color.White,
                    radius = r,
                    center = center,
                    style = Stroke(width = 1.9.dp.toPx()),
                )
            }
        }
    }
}

@Composable
private fun OneUiCustomizationPanel(
    heightScale: Float,
    onHeightChange: (Float) -> Unit,
    speedScale: Float,
    onSpeedChange: (Float) -> Unit,
    variant: OneUiProgressVariant,
    onVariantChange: (OneUiProgressVariant) -> Unit,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val cardBg = if (isDark) Color(0xFF252529) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
    val borderColor = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f)
    val accent = if (isDark) Color.White else MaterialTheme.colorScheme.primary
    val inactive = if (isDark) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.14f)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = cardBg,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Style",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OneUiProgressVariant.entries.forEach { option ->
                        val selected = variant == option
                        val pillBg = if (selected) {
                            if (isDark) Color.White else MaterialTheme.colorScheme.primary
                        } else {
                            if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)
                        }
                        val pillText = if (selected) {
                            if (isDark) Color(0xFF16161A) else MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = pillBg,
                            modifier = Modifier.clickable(role = Role.RadioButton) {
                                onVariantChange(option)
                            },
                        ) {
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                color = pillText,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
            SquiggleSliderRow(
                label = "Wave Height",
                valueText = String.format(Locale.US, "%.1fx", heightScale),
                value = heightScale,
                valueRange = AppSettings.MIN_ONE_UI_WAVE_HEIGHT..AppSettings.MAX_ONE_UI_WAVE_HEIGHT,
                onValueChange = onHeightChange,
                activeColor = accent,
                inactiveColor = inactive,
            )
            SquiggleSliderRow(
                label = "Animation Speed",
                valueText = String.format(Locale.US, "%.1fx", speedScale),
                value = speedScale,
                valueRange = AppSettings.MIN_ONE_UI_WAVE_SPEED..AppSettings.MAX_ONE_UI_WAVE_SPEED,
                onValueChange = onSpeedChange,
                activeColor = accent,
                inactiveColor = inactive,
            )
        }
    }
}

@Composable
private fun WaveThicknessPanel(
    strokeWidthDp: Float,
    onStrokeWidthChange: (Float) -> Unit,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val cardBg = if (isDark) Color(0xFF252529) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
    val borderColor = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f)
    val accent = if (isDark) Color.White else MaterialTheme.colorScheme.primary
    val inactive = if (isDark) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.14f)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = cardBg,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            SquiggleSliderRow(
                label = "Thickness",
                valueText = String.format(Locale.US, "%.1f dp", strokeWidthDp),
                value = strokeWidthDp,
                valueRange = AppSettings.MIN_WAVE_STROKE_WIDTH_DP..AppSettings.MAX_WAVE_STROKE_WIDTH_DP,
                onValueChange = onStrokeWidthChange,
                activeColor = accent,
                inactiveColor = inactive,
            )
        }
    }
}

@Composable
private fun SquiggleCustomizationPanel(
    frequency: Float,
    onFrequencyChange: (Float) -> Unit,
    amplitude: Float,
    onAmplitudeChange: (Float) -> Unit,
    strokeWidthDp: Float,
    onStrokeWidthChange: (Float) -> Unit,
    speed: Float,
    onSpeedChange: (Float) -> Unit,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val cardBg = if (isDark) Color(0xFF252529) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
    val borderColor = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f)
    val accent = if (isDark) Color.White else MaterialTheme.colorScheme.primary
    val inactive = if (isDark) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.14f)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = cardBg,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SquiggleSliderRow(
                label = "Wave Frequency",
                valueText = String.format(Locale.US, "%.2fx", frequency),
                value = frequency,
                valueRange = AppSettings.MIN_SQUIGGLE_FREQUENCY..AppSettings.MAX_SQUIGGLE_FREQUENCY,
                onValueChange = onFrequencyChange,
                activeColor = accent,
                inactiveColor = inactive,
            )
            SquiggleSliderRow(
                label = "Wave Amplitude",
                valueText = String.format(Locale.US, "%.1fx", amplitude),
                value = amplitude,
                valueRange = AppSettings.MIN_SQUIGGLE_AMPLITUDE..AppSettings.MAX_SQUIGGLE_AMPLITUDE,
                onValueChange = onAmplitudeChange,
                activeColor = accent,
                inactiveColor = inactive,
            )
            SquiggleSliderRow(
                label = "Stroke Width",
                valueText = String.format(Locale.US, "%.1f dp", strokeWidthDp),
                value = strokeWidthDp,
                valueRange = AppSettings.MIN_WAVE_STROKE_WIDTH_DP..AppSettings.MAX_WAVE_STROKE_WIDTH_DP,
                onValueChange = onStrokeWidthChange,
                activeColor = accent,
                inactiveColor = inactive,
            )
            SquiggleSliderRow(
                label = "Animation Speed",
                valueText = if (speed <= 0.01f) "Off" else String.format(Locale.US, "%.1fx", speed),
                value = speed,
                valueRange = 0.0f..2.2f,
                onValueChange = onSpeedChange,
                activeColor = accent,
                inactiveColor = inactive,
            )
        }
    }
}

@Composable
private fun SquiggleSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    activeColor: Color,
    inactiveColor: Color,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ChordPlaySlider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            activeColor = activeColor,
            inactiveTrackColor = inactiveColor,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun contentLineAlpha(isDark: Boolean, alpha: Float): Color =
    if (isDark) Color.White.copy(alpha = alpha) else Color.Black.copy(alpha = alpha * 0.85f)
