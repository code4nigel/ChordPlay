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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Gradient
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.util.Locale
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.settings.PlayerLayoutMode
import com.music.bitchord.data.settings.LandscapeFontScale
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.playback.playalong.ChordModelManager
import com.music.bitchord.playback.playalong.ChordModelState
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.screens.*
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
    val enableBreathingAura by AppSettings.enableBreathingAura.collectAsStateWithLifecycle()
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val playerAnimationSpeed by AppSettings.playerAnimationSpeed.collectAsStateWithLifecycle()
    val miniplayerAnimationSpeed by AppSettings.miniplayerAnimationSpeed.collectAsStateWithLifecycle()
    val legacyMeshGradient by AppSettings.legacyMeshGradient.collectAsStateWithLifecycle()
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
        val showBreathingAura = matchesSearch(
            searchQuery,
            stringResource(R.string.breathing_artwork_aura),
            stringResource(R.string.breathing_artwork_aura_desc),
            "aura", "breathing", "glow",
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
        val showLegacyMeshGradient = matchesSearch(
            searchQuery,
            stringResource(R.string.legacy_mesh_gradient),
            stringResource(R.string.legacy_mesh_gradient_subtitle),
            "mesh", "gradient", "backdrop",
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

        val anyPlayerMatch = showPlayerLayout || showBreathingAura || showPlayerAnimationSpeed ||
            showMiniplayerAnimationSpeed || showLegacyMeshGradient ||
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

                if (showBreathingAura) {
                    SettingsRow(
                        icon = Icons.Rounded.Animation,
                        title = stringResource(R.string.breathing_artwork_aura),
                        subtitle = stringResource(R.string.breathing_artwork_aura_desc),
                        trailing = {
                            IosSwitch(
                                checked = enableBreathingAura,
                                onCheckedChange = AppSettings::setEnableBreathingAura,
                            )
                        },
                        onClick = { AppSettings.setEnableBreathingAura(!enableBreathingAura) },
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
                                if (showPlayerLayout || showBreathingAura) RowDivider()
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
                                if (showPlayerLayout || showBreathingAura || showPlayerAnimationSpeed) RowDivider()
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

                // Artwork & Video Visuals Section Divider
                val hasTopVisuals = showPlayerLayout || showBreathingAura || ((showPlayerAnimationSpeed || showMiniplayerAnimationSpeed) && !reduceAnimation)
                val hasArtworkVisuals = showLegacyMeshGradient
                if (hasArtworkVisuals) {
                    if (hasTopVisuals) {
                        SettingsSectionDivider(title = stringResource(R.string.artwork_and_visuals))
                    }

                    if (showLegacyMeshGradient) {
                        val legacyMeshGradientTitle = stringResource(R.string.legacy_mesh_gradient)
                        SettingsRow(
                            icon = Icons.Rounded.Gradient,
                            title = legacyMeshGradientTitle,
                            subtitle = stringResource(R.string.legacy_mesh_gradient_subtitle),
                            trailing = {
                                IosSwitch(
                                    checked = legacyMeshGradient,
                                    onCheckedChange = AppSettings::setLegacyMeshGradient,
                                )
                            },
                            onClick = { AppSettings.setLegacyMeshGradient(!legacyMeshGradient) },
                        )
                    }

                }

                // Preferences Section Divider
                val hasPreferences = showHideSongStatus || showHideLyricsPreview || showPlayNextOnSwipe || showStopMusicOnClose
                if (hasPreferences) {
                    if (hasTopVisuals || hasArtworkVisuals) {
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
                    if (hasTopVisuals || hasArtworkVisuals || hasPreferences) {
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
                    if (hasTopVisuals || hasArtworkVisuals || hasPreferences || showLandscapeFontScale) {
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
                    if (hasTopVisuals || hasArtworkVisuals || hasPreferences || showLandscapeFontScale || showPlayAlongNeuralModel) {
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
