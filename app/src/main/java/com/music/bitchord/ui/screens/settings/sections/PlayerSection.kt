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
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.settings.PlayerLayoutMode
import com.music.bitchord.data.settings.PlayerOptionsStyle
import com.music.bitchord.data.settings.SurfaceStyle
import com.music.bitchord.data.settings.LandscapeFontScale
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.playback.playalong.ChordModelManager
import com.music.bitchord.playback.playalong.ChordModelState
import com.music.bitchord.ui.components.ChordPlaySlider
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.components.isGlassSupported
import com.music.bitchord.ui.screens.*
import com.music.bitchord.ui.screens.settings.localizedDescription
import com.music.bitchord.ui.screens.settings.localizedLabel
import com.music.bitchord.ui.screens.settings.localizedDetail
import com.music.bitchord.ui.screens.settings.previews.PlayerLivePreview

/**
 * Player & Visuals customization sub-page with a pinned live interactive preview card.
 */
@Composable
fun PlayerSection(
    onBack: () -> Unit,
    contentPadding: PaddingValues,
    initialSearchQuery: String = "",
    modifier: Modifier = Modifier,
) {
    val playerLayoutMode by AppSettings.playerLayoutMode.collectAsStateWithLifecycle()
    val surfaceStyle by AppSettings.surfaceStyle.collectAsStateWithLifecycle()
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val liquidGlassIntensity by AppSettings.liquidGlassIntensity.collectAsStateWithLifecycle()
    val adaptiveDockBlurIntensity by AppSettings.adaptiveDockBlurIntensity.collectAsStateWithLifecycle()
    val liquidGlassSupported = isGlassSupported()
    val playerOptionsStyle by AppSettings.playerOptionsStyle.collectAsStateWithLifecycle()
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val playerAnimationSpeed by AppSettings.playerAnimationSpeed.collectAsStateWithLifecycle()
    val miniplayerAnimationSpeed by AppSettings.miniplayerAnimationSpeed.collectAsStateWithLifecycle()
    val hideSongStatus by AppSettings.hideSongStatus.collectAsStateWithLifecycle()
    val hideLyricsPreview by AppSettings.hideLyricsPreview.collectAsStateWithLifecycle()
    val swipeToPlayNext by AppSettings.swipeToPlayNext.collectAsStateWithLifecycle()
    val stopOnTaskRemoved by AppSettings.stopOnTaskRemoved.collectAsStateWithLifecycle()
    val smartVersionAlignment by AppSettings.smartVersionAlignment.collectAsStateWithLifecycle()
    val nerdStats by AppSettings.showNerdStats.collectAsStateWithLifecycle()
    val landscapeFontScale by AppSettings.landscapeFontScale.collectAsStateWithLifecycle()
    val neuralModelEnabled by AppSettings.playAlongNeuralModelEnabled.collectAsStateWithLifecycle()
    val neuralModelState by ChordModelManager.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(Unit) { ChordModelManager.refreshState(context) }

    var searchQuery by remember(initialSearchQuery) { mutableStateOf(initialSearchQuery) }
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(contentPadding),
    ) {
        SettingsSubPageHeader(
            title = stringResource(R.string.playback),
            onBack = onBack,
            searchQuery = searchQuery,
            onSearchQueryChange = { searchQuery = it },
            scrollState = scrollState,
        )

        val showPlayerLayout = matchesSearch(
            searchQuery,
            stringResource(R.string.player_layout),
            playerLayoutMode.localizedDetail(),
            "layout", "compact", "normal",
        )
        val showSurfaceStyle = matchesSearch(
            searchQuery,
            stringResource(R.string.surface_style),
            stringResource(R.string.surface_style_liquid_glass),
            stringResource(R.string.surface_style_frost),
            stringResource(R.string.surface_style_solid),
            stringResource(R.string.glass_intensity),
            stringResource(R.string.frost_blur_intensity),
            stringResource(R.string.frost_blur_intensity_subtitle),
            "surface", "surface style", "liquid", "glass", "frost", "frosted",
            "acrylic", "solid", "matte", "blur", "intensity", "refraction",
        )
        val showPlayerOptionsStyle = matchesSearch(
            searchQuery,
            stringResource(R.string.player_options_style),
            playerOptionsStyle.localizedDetail(),
            "options", "style", "compact", "pill", "strip", "menu", "3-dot", "actions",
        )
        val showPlayerAnimationSpeed = matchesSearch(
            searchQuery,
            stringResource(R.string.player_animation_speed),
            stringResource(R.string.player_animation_speed_subtitle),
            "animation", "speed", "player", "queue", "lyrics", "fast", "smooth", "motion",
        )
        val showMiniplayerAnimationSpeed = matchesSearch(
            searchQuery,
            stringResource(R.string.miniplayer_animation_speed),
            stringResource(R.string.miniplayer_animation_speed_subtitle),
            "animation", "speed", "miniplayer", "mini player", "expand", "minimize", "fast", "smooth", "motion",
        )
        val showHideSongStatus = matchesSearch(
            searchQuery,
            stringResource(R.string.hide_song_status),
            stringResource(R.string.hide_song_status_subtitle),
            "song status", "playing from", "played by",
        )
        val showHideLyricsPreview = matchesSearch(
            searchQuery,
            stringResource(R.string.hide_lyrics_on_player),
            stringResource(R.string.hide_lyrics_on_player_subtitle),
            "hide lyrics", "lyrics preview", "one line", "chip", "player",
        )
        val showPlayNextOnSwipe = matchesSearch(
            searchQuery,
            stringResource(R.string.play_next_on_swipe),
            stringResource(R.string.swipe_plays_next),
            stringResource(R.string.swipe_adds_to_queue),
            "swipe", "queue", "next",
        )
        val showStopMusicOnClose = matchesSearch(
            searchQuery,
            stringResource(R.string.stop_music_on_close),
            stringResource(R.string.stop_music_on_close_subtitle),
            "stop", "recents", "close", "task",
        )
        val showSmartAlignment = matchesSearch(
            searchQuery,
            stringResource(R.string.smart_version_alignment),
            stringResource(R.string.smart_version_alignment_subtitle),
            "smart", "audio", "alignment", "waveform",
        )
        val showNerdStats = matchesSearch(
            searchQuery,
            stringResource(R.string.show_nerd_stats),
            stringResource(R.string.show_nerd_stats_subtitle),
            "nerd", "stats", "codec", "bitrate",
        )
        val showPlayAlongNeuralModel = matchesSearch(
            searchQuery,
            stringResource(R.string.play_along_neural_model_title),
            stringResource(R.string.play_along_settings_header),
            "play along", "chord", "neural", "onnx", "model", "ai", "detection",
        )
        val showLandscapeFontScale = matchesSearch(
            searchQuery,
            stringResource(R.string.landscape_font_size),
            landscapeFontScale.detail,
            "landscape", "car", "in-car", "font", "size", "auto", "text", "auto",
        )

        val anyPlayerMatch = showPlayerLayout || showSurfaceStyle || showPlayerOptionsStyle || showPlayerAnimationSpeed ||
            showMiniplayerAnimationSpeed ||
            showHideSongStatus || showHideLyricsPreview || showPlayNextOnSwipe || showStopMusicOnClose ||
            showLandscapeFontScale || showPlayAlongNeuralModel || showSmartAlignment || showNerdStats

        // Pinned Live Preview (hidden during active search)
        if (searchQuery.isBlank()) {
            PlayerLivePreview()
        }

        if (searchQuery.isNotBlank() && !anyPlayerMatch) {
            SettingsSearchEmpty(query = searchQuery)
        } else {
            // Single Unified Playback Settings Block
            SettingsGroup(header = null) {
                if (showPlayerLayout) {
                    SettingsRow(
                        icon = Icons.Rounded.GraphicEq,
                        title = stringResource(R.string.player_layout),
                        subtitle = playerLayoutMode.localizedDetail(),
                    )
                    SegmentedControl(
                        options = PlayerLayoutMode.entries.map { it.localizedLabel() },
                        selectedIndex = PlayerLayoutMode.entries.indexOf(playerLayoutMode),
                        onSelect = { AppSettings.setPlayerLayoutMode(PlayerLayoutMode.entries[it]) },
                        modifier = Modifier.padding(start = ROW_INSET, end = ROW_INSET, bottom = 14.dp),
                    )
                }

                if (showSurfaceStyle) {
                    if (showPlayerLayout) RowDivider()
                    val surfaceStyleSubtitle = when {
                        reduceDynamicBlur -> stringResource(R.string.surface_style_blur_reduced)
                        surfaceStyle == SurfaceStyle.LIQUID_GLASS && !liquidGlassSupported ->
                            stringResource(R.string.surface_style_unavailable)
                        else -> surfaceStyle.localizedDescription()
                    }
                    SettingsRow(
                        icon = Icons.Rounded.WaterDrop,
                        title = stringResource(R.string.surface_style),
                        subtitle = surfaceStyleSubtitle,
                    )
                    SegmentedControl(
                        options = SurfaceStyle.entries.map { it.localizedLabel() },
                        selectedIndex = SurfaceStyle.entries.indexOf(surfaceStyle),
                        onSelect = { index ->
                            AppSettings.setSurfaceStyle(SurfaceStyle.entries[index])
                        },
                        modifier = Modifier.padding(start = ROW_INSET, end = ROW_INSET, bottom = 10.dp),
                    )

                    AnimatedVisibility(
                        visible = surfaceStyle == SurfaceStyle.LIQUID_GLASS && liquidGlassSupported && !reduceDynamicBlur,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = TEXT_INSET, end = ROW_INSET, top = 2.dp, bottom = 12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.glass_intensity),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = "${(liquidGlassIntensity * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            ChordPlaySlider(
                                value = liquidGlassIntensity,
                                onValueChange = AppSettings::setLiquidGlassIntensity,
                                valueRange = 0.1f..1f,
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = (surfaceStyle == SurfaceStyle.FROST || (surfaceStyle == SurfaceStyle.LIQUID_GLASS && !liquidGlassSupported)) && !reduceDynamicBlur,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = TEXT_INSET, end = ROW_INSET, top = 2.dp, bottom = 12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                                    Text(
                                        text = stringResource(R.string.frost_blur_intensity),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = stringResource(R.string.frost_blur_intensity_subtitle),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = "${(adaptiveDockBlurIntensity * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            ChordPlaySlider(
                                value = adaptiveDockBlurIntensity,
                                onValueChange = AppSettings::setAdaptiveDockBlurIntensity,
                                valueRange = 0f..1f,
                            )
                        }
                    }
                }

                if (showPlayerOptionsStyle) {
                    if (showPlayerLayout || showSurfaceStyle) RowDivider()
                    SettingsRow(
                        icon = Icons.Rounded.ViewCarousel,
                        title = stringResource(R.string.player_options_style),
                        subtitle = playerOptionsStyle.localizedDetail(),
                    )
                    SegmentedControl(
                        options = PlayerOptionsStyle.entries.map { it.localizedLabel() },
                        selectedIndex = PlayerOptionsStyle.entries.indexOf(playerOptionsStyle),
                        onSelect = { AppSettings.setPlayerOptionsStyle(PlayerOptionsStyle.entries[it]) },
                        modifier = Modifier.padding(start = ROW_INSET, end = ROW_INSET, bottom = 14.dp),
                    )
                }

                if (showPlayerAnimationSpeed || showMiniplayerAnimationSpeed) {
                    AnimatedVisibility(
                        visible = !reduceAnimation,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically(),
                    ) {
                        Column {
                            if (showPlayerAnimationSpeed) {
                                if (showPlayerLayout || showSurfaceStyle || showPlayerOptionsStyle) RowDivider()
                                SliderRow(
                                    icon = Icons.Rounded.Speed,
                                    title = stringResource(R.string.player_animation_speed),
                                    subtitle = stringResource(R.string.player_animation_speed_subtitle),
                                    value = playerAnimationSpeedLabel(playerAnimationSpeed),
                                    sliderValue = playerAnimationSpeed,
                                    onSliderValue = AppSettings::setPlayerAnimationSpeed,
                                    valueRange = AppSettings.MIN_PLAYER_ANIMATION_SPEED..AppSettings.MAX_PLAYER_ANIMATION_SPEED,
                                    steps = 14,
                                )
                            }
                            if (showMiniplayerAnimationSpeed) {
                                if (showPlayerLayout || showSurfaceStyle || showPlayerOptionsStyle || showPlayerAnimationSpeed) RowDivider()
                                SliderRow(
                                    icon = Icons.Rounded.Speed,
                                    title = stringResource(R.string.miniplayer_animation_speed),
                                    subtitle = stringResource(R.string.miniplayer_animation_speed_subtitle),
                                    value = playerAnimationSpeedLabel(miniplayerAnimationSpeed),
                                    sliderValue = miniplayerAnimationSpeed,
                                    onSliderValue = AppSettings::setMiniplayerAnimationSpeed,
                                    valueRange = AppSettings.MIN_MINIPLAYER_ANIMATION_SPEED..AppSettings.MAX_MINIPLAYER_ANIMATION_SPEED,
                                    steps = 14,
                                )
                            }
                        }
                    }
                }

                val hasTopVisuals = showPlayerLayout || showSurfaceStyle || showPlayerOptionsStyle || ((showPlayerAnimationSpeed || showMiniplayerAnimationSpeed) && !reduceAnimation)

                // Preferences Section Divider
                val hasPreferences = showHideSongStatus || showHideLyricsPreview || showPlayNextOnSwipe || showStopMusicOnClose
                if (hasPreferences) {
                    if (hasTopVisuals) {
                        SettingsSectionDivider(title = stringResource(R.string.preferences_header))
                    }

                    if (showHideSongStatus) {
                        val hideSongStatusTitle = stringResource(R.string.hide_song_status)
                        SettingsRow(
                            icon = Icons.Rounded.VisibilityOff,
                            title = hideSongStatusTitle,
                            subtitle = stringResource(R.string.hide_song_status_subtitle),
                            trailing = {
                                IosSwitch(
                                    checked = hideSongStatus,
                                    onCheckedChange = AppSettings::setHideSongStatus,
                                )
                            },
                            onClick = { AppSettings.setHideSongStatus(!hideSongStatus) },
                        )
                    }

                    if (showHideLyricsPreview) {
                        SettingsRow(
                            icon = Icons.Rounded.VisibilityOff,
                            title = stringResource(R.string.hide_lyrics_on_player),
                            subtitle = stringResource(R.string.hide_lyrics_on_player_subtitle),
                            trailing = {
                                IosSwitch(
                                    checked = hideLyricsPreview,
                                    onCheckedChange = AppSettings::setHideLyricsPreview,
                                )
                            },
                            onClick = { AppSettings.setHideLyricsPreview(!hideLyricsPreview) },
                        )
                    }

                    if (showPlayNextOnSwipe) {
                        val playNextOnSwipeTitle = stringResource(R.string.play_next_on_swipe)
                        SettingsRow(
                            icon = Icons.Rounded.PlaylistPlay,
                            title = playNextOnSwipeTitle,
                            subtitle = if (swipeToPlayNext) {
                                stringResource(R.string.swipe_plays_next)
                            } else {
                                stringResource(R.string.swipe_adds_to_queue)
                            },
                            trailing = {
                                IosSwitch(
                                    checked = swipeToPlayNext,
                                    onCheckedChange = AppSettings::setSwipeToPlayNext,
                                )
                            },
                            onClick = { AppSettings.setSwipeToPlayNext(!swipeToPlayNext) },
                        )
                    }

                    if (showStopMusicOnClose) {
                        val stopMusicOnCloseTitle = stringResource(R.string.stop_music_on_close)
                        SettingsRow(
                            icon = Icons.Rounded.MusicOff,
                            title = stopMusicOnCloseTitle,
                            subtitle = stringResource(R.string.stop_music_on_close_subtitle),
                            trailing = {
                                IosSwitch(
                                    checked = stopOnTaskRemoved,
                                    onCheckedChange = AppSettings::setStopOnTaskRemoved,
                                )
                            },
                            onClick = { AppSettings.setStopOnTaskRemoved(!stopOnTaskRemoved) },
                        )
                    }
                }

                // Landscape & In-Car Display Section
                if (showLandscapeFontScale) {
                    if (hasTopVisuals || hasPreferences) {
                        SettingsSectionDivider(title = stringResource(R.string.landscape_display_header))
                    }
                    SettingsRow(
                        icon = Icons.Rounded.FormatSize,
                        title = stringResource(R.string.landscape_font_size),
                        subtitle = landscapeFontScale.detail,
                    )
                    SegmentedControl(
                        options = LandscapeFontScale.entries.map { it.label },
                        selectedIndex = LandscapeFontScale.entries.indexOf(landscapeFontScale),
                        onSelect = { AppSettings.setLandscapeFontScale(LandscapeFontScale.entries[it]) },
                        modifier = Modifier.padding(start = ROW_INSET, end = ROW_INSET, bottom = 14.dp),
                    )
                }

                // Play Along Neural Model Section
                if (showPlayAlongNeuralModel) {
                    if (hasTopVisuals || hasPreferences || showLandscapeFontScale) {
                        SettingsSectionDivider(title = stringResource(R.string.play_along_settings_header))
                    }
                    val expectedMb = String.format(Locale.US, "%.1f", ChordModelManager.MODEL_BYTES / (1024.0 * 1024.0))
                    val neuralSubtitle = when (val state = neuralModelState) {
                        ChordModelState.NotDownloaded ->
                            stringResource(R.string.play_along_neural_model_not_downloaded, expectedMb)
                        is ChordModelState.Downloading ->
                            stringResource(R.string.play_along_neural_model_downloading, (state.progress * 100f).toInt())
                        ChordModelState.Verifying ->
                            stringResource(R.string.play_along_neural_model_verifying)
                        is ChordModelState.Error ->
                            stringResource(R.string.play_along_neural_model_error_subtitle)
                        is ChordModelState.Ready -> {
                            val sizeMb = String.format(Locale.US, "%.1f", state.sizeBytes / (1024.0 * 1024.0))
                            if (neuralModelEnabled) {
                                stringResource(R.string.play_along_neural_model_ready_active, sizeMb)
                            } else {
                                stringResource(R.string.play_along_neural_model_ready_paused, sizeMb)
                            }
                        }
                    }
                    val toggleNeuralModel: (Boolean) -> Unit = { enabled ->
                        AppSettings.setPlayAlongNeuralModelEnabled(enabled)
                        if (enabled && neuralModelState !is ChordModelState.Ready) {
                            ChordModelManager.ensureDownloadedAsync(context)
                        }
                    }
                    SettingsRow(
                        icon = Icons.Rounded.AutoAwesome,
                        title = stringResource(R.string.play_along_neural_model_title),
                        subtitle = neuralSubtitle,
                        trailing = {
                            IosSwitch(
                                checked = neuralModelEnabled,
                                onCheckedChange = toggleNeuralModel,
                            )
                        },
                        onClick = {
                            if (neuralModelState is ChordModelState.Error) {
                                ChordModelManager.ensureDownloadedAsync(context)
                            } else {
                                toggleNeuralModel(!neuralModelEnabled)
                            }
                        },
                    )

                    when (val state = neuralModelState) {
                        is ChordModelState.Downloading -> {
                            LinearProgressIndicator(
                                progress = { state.progress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = ROW_INSET, end = ROW_INSET, bottom = 12.dp)
                                    .height(4.dp),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                                strokeCap = StrokeCap.Round,
                                gapSize = 0.dp,
                                drawStopIndicator = {},
                            )
                        }
                        ChordModelState.Verifying -> {
                            val modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = ROW_INSET, end = ROW_INSET, bottom = 12.dp)
                                .height(4.dp)
                            if (reduceAnimation) {
                                LinearProgressIndicator(
                                    progress = { 1f },
                                    modifier = modifier,
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                                    strokeCap = StrokeCap.Round,
                                    gapSize = 0.dp,
                                    drawStopIndicator = {},
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = modifier,
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                                    strokeCap = StrokeCap.Round,
                                    gapSize = 0.dp,
                                )
                            }
                        }
                        is ChordModelState.Error -> {
                            RowDivider()
                            SettingsRow(
                                icon = Icons.Rounded.Refresh,
                                title = stringResource(R.string.play_along_neural_model_retry),
                                subtitle = state.message,
                                onClick = { ChordModelManager.ensureDownloadedAsync(context) },
                            )
                        }
                        is ChordModelState.Ready -> {
                            val sizeMb = String.format(Locale.US, "%.1f", state.sizeBytes / (1024.0 * 1024.0))
                            RowDivider()
                            SettingsRow(
                                icon = Icons.Rounded.DeleteOutline,
                                title = stringResource(R.string.play_along_neural_model_delete),
                                subtitle = stringResource(R.string.play_along_neural_model_delete_subtitle, sizeMb),
                                onClick = {
                                    AppSettings.setPlayAlongNeuralModelEnabled(false)
                                    ChordModelManager.deleteModel(context)
                                },
                            )
                        }
                        ChordModelState.NotDownloaded -> Unit
                    }
                }

                // Advanced & Stats Section Divider
                val hasAdvanced = showSmartAlignment || showNerdStats
                if (hasAdvanced) {
                    if (hasTopVisuals || hasPreferences || showLandscapeFontScale || showPlayAlongNeuralModel) {
                        SettingsSectionDivider(title = stringResource(R.string.advanced_options))
                    }

                    if (showSmartAlignment) {
                        val smartAlignmentTitle = stringResource(R.string.smart_version_alignment)
                        SettingsRow(
                            icon = Icons.Rounded.GraphicEq,
                            title = smartAlignmentTitle,
                            subtitle = stringResource(R.string.smart_version_alignment_subtitle),
                            trailing = {
                                IosSwitch(
                                    checked = smartVersionAlignment,
                                    onCheckedChange = AppSettings::setSmartVersionAlignment,
                                )
                            },
                            onClick = { AppSettings.setSmartVersionAlignment(!smartVersionAlignment) },
                        )
                    }

                    if (showNerdStats) {
                        val showNerdStatsTitle = stringResource(R.string.show_nerd_stats)
                        SettingsRow(
                            icon = Icons.Rounded.BarChart,
                            title = showNerdStatsTitle,
                            subtitle = stringResource(R.string.show_nerd_stats_subtitle),
                            trailing = {
                                IosSwitch(
                                    checked = nerdStats,
                                    onCheckedChange = AppSettings::setShowNerdStats,
                                )
                            },
                            onClick = { AppSettings.setShowNerdStats(!nerdStats) },
                        )
                    }
                }
            }
        }
    }
}

internal fun playerAnimationSpeedLabel(speed: Float): String {
    val rounded = (kotlin.math.round(speed * 10f) / 10f)
    return when {
        rounded <= 0.55f -> "0.5x · Slow"
        rounded in 0.95f..1.05f -> "1.0x · Default"
        rounded in 1.45f..1.55f -> "1.5x · Fast"
        rounded >= 1.95f -> "2.0x · Instant"
        else -> String.format(Locale.US, "%.1fx", rounded)
    }
}
