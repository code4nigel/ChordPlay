/*
 * Copyright (C) 2024-2026 Kushagra Singh and BitChord contributors <https://github.com/kushagrasinghx/BitChord>
 * Copyright (C) 2026 Shivanshu (code4nigel) <https://github.com/code4nigel/ChordPlay>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.music.bitchord.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.isSpokenWord
import com.music.bitchord.playback.PlaybackPosition
import dev.chrisbanes.haze.HazeState
import kotlin.math.roundToInt

private enum class DeckTopStripMode {
    INLINE_LYRIC,
    PLACEHOLDER,
    LYRICS_HEADER,
    EMPTY,
}

@Composable
private fun CollapsibleDeckSection(
    reveal: () -> Float,
    active: Boolean,
    content: @Composable () -> Unit,
) {
    if (!active) {
        content()
        return
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clipToBounds()
            .graphicsLayer { alpha = reveal().coerceIn(0f, 1f) }
            .pointerInput(active) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (reveal() < 0.05f) {
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
            }
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints.copy(minHeight = 0))
                val r = reveal().coerceIn(0f, 1f)
                val animatedHeight = (placeable.height * r)
                    .roundToInt()
                    .coerceIn(constraints.minHeight, constraints.maxHeight)
                layout(placeable.width, animatedHeight) {
                    placeable.placeRelative(0, 0)
                }
            },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            content()
        }
    }
}

/**
 * The foot of the portrait player: the lyric strip, scrubber (WavePlay or
 * standard), transport (ChordPlay or standard), volume bar, and action row.
 */
@Composable
internal fun PortraitControlDeck(
    panels: PlayerPanelState,
    spotifyCanvasPresentation: Boolean,
    onSpotifyDeckHeight: (Dp) -> Unit,
    canvasMiniModeEligible: Boolean = false,
    deckReveal: () -> Float = { 1f },
    syncedLyricsEnabled: Boolean,
    hideLyricsPreview: Boolean = false,
    lyricsTranslation: LyricsTranslationUi,
    hasLyrics: Boolean,
    song: Song,
    lyricsPlayhead: LyricPlayhead,
    isPlaying: Boolean,
    position: PlaybackPosition,
    durationMs: Long,
    isLive: Boolean = song.isLive,
    isSeekable: Boolean = true,
    isAtLiveEdge: Boolean = true,
    liveOffsetMs: Long = 0L,
    onJumpToLive: () -> Unit = {},
    lyricsUnavailable: Boolean,
    lyricsLoadingText: String,
    pickingLyrics: Boolean,
    onShowLyricsProviders: () -> Unit,
    onOpenLyricsStyle: () -> Unit,
    isWavePlay: Boolean,
    synesthesiaPalette: MeshPalette,
    shown: () -> Float,
    versionSwitching: Boolean,
    mixing: Boolean,
    scrub: PlayerScrub,
    onScrub: (Float) -> Unit,
    onScrubFinished: () -> Unit,
    isLoading: Boolean,
    controlSpread: Dp,
    audioVersionSwitching: Boolean,
    controlsLocked: Boolean,
    hasPrevious: Boolean,
    pastRestartPoint: Boolean,
    hasNext: Boolean,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    playerHaze: HazeState,
    hideVolumeBar: Boolean,
    volume: PlayerVolume,
    onVolumeChange: (Float) -> Unit,
    onVolumeChangeFinished: () -> Unit,
    onSeekBy: (Long) -> Unit = {},
    onOpenOutput: () -> Unit = {},
    onOpenPipeline: () -> Unit = {},
    isVideoPlayback: Boolean = song.isVideo,
    reduceAnimation: Boolean = false,
    animSpeed: Float = 1f,
    playerActions: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val effectiveAnimSpeed = animSpeed.coerceAtLeast(0.25f)
    val deckAnimDurationMs = (320f / effectiveAnimSpeed).roundToInt().coerceIn(140, 650)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.onSizeChanged { size ->
            if (spotifyCanvasPresentation && (!canvasMiniModeEligible || deckReveal() >= 0.99f)) {
                onSpotifyDeckHeight(with(density) { size.height.toDp() })
            }
        },
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = PLAYER_MAX_WIDTH)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (!isLive && song.isSpokenWord) {
                PodcastPlayerDeck(
                    song = song,
                    isPlaying = isPlaying,
                    isLoading = isLoading || audioVersionSwitching,
                    isVideoPlayback = isVideoPlayback,
                    shown = shown,
                    durationMs = durationMs,
                    controlsLocked = controlsLocked,
                    hasPrevious = hasPrevious,
                    pastRestartPoint = pastRestartPoint,
                    hasNext = hasNext,
                    queueOpen = panels.queueOpen,
                    onScrub = onScrub,
                    onScrubFinished = onScrubFinished,
                    onSeekBy = onSeekBy,
                    onPrevious = onPrevious,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onOpenPipeline = onOpenPipeline,
                    onOpenOutput = onOpenOutput,
                    onToggleQueue = panels.toggleQueue,
                    palette = synesthesiaPalette,
                    hazeState = playerHaze,
                    controlSpread = controlSpread,
                )
            } else {
            val showInlineLyricStrip = syncedLyricsEnabled && !hideLyricsPreview
            val lyricOffsetY = if (isWavePlay) 2.dp else 6.dp
            val stripMode = when {
                panels.lyricsOpen -> DeckTopStripMode.LYRICS_HEADER
                !panels.playAlongOpen && showInlineLyricStrip && !isLive -> DeckTopStripMode.INLINE_LYRIC
                !panels.playAlongOpen -> DeckTopStripMode.PLACEHOLDER
                else -> DeckTopStripMode.EMPTY
            }
            CollapsibleDeckSection(
                reveal = deckReveal,
                active = canvasMiniModeEligible,
            ) {
            AnimatedContent(
                targetState = stripMode,
                transitionSpec = {
                    val spec = if (reduceAnimation) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        val openingHeader = targetState == DeckTopStripMode.LYRICS_HEADER
                        val enterDir = if (openingHeader) 1 else -1
                        val exitDir = if (openingHeader) -1 else 1
                        (fadeIn(tween(durationMillis = deckAnimDurationMs, easing = FastInEaseOutEasing)) +
                            slideInVertically(tween(durationMillis = deckAnimDurationMs, easing = FastInEaseOutEasing)) {
                                (it / 3) * enterDir
                            }) togetherWith
                            (fadeOut(tween(durationMillis = (deckAnimDurationMs * 0.65f).roundToInt().coerceAtLeast(90), easing = FastInEaseOutEasing)) +
                                slideOutVertically(tween(durationMillis = (deckAnimDurationMs * 0.65f).roundToInt().coerceAtLeast(90), easing = FastInEaseOutEasing)) {
                                    (it / 3) * exitDir
                                })
                    }
                    spec.using(
                        SizeTransform(clip = false) { _, _ ->
                            if (reduceAnimation) snap() else tween(durationMillis = deckAnimDurationMs, easing = FastInEaseOutEasing)
                        },
                    )
                },
                label = "portraitDeckTopStrip",
            ) { mode ->
                when (mode) {
                    DeckTopStripMode.INLINE_LYRIC -> {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            CurrentLyricStrip(
                                lines = lyricsTranslation.displayedLyrics,
                                trackKey = song.videoId,
                                playhead = lyricsPlayhead,
                                isPlaying = isPlaying && position.advancing,
                                durationMs = durationMs,
                                lyricsUnavailable = lyricsUnavailable,
                                loadingText = lyricsLoadingText,
                                onClick = panels.openLyrics,
                            )
                            if (isWavePlay) {
                                Spacer(Modifier.height(2.dp))
                            }
                        }
                    }
                    DeckTopStripMode.PLACEHOLDER -> {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "\u00A0",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .offset(y = lyricOffsetY)
                                    .padding(vertical = 4.dp),
                            )
                            if (isWavePlay) {
                                Spacer(Modifier.height(2.dp))
                            }
                        }
                    }
                    DeckTopStripMode.LYRICS_HEADER -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .offset(y = 6.dp)
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            LyricsStatusWithChange(
                                status = lyricsTranslation.status,
                                onStatusClick = onShowLyricsProviders,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                            )
                            if (!pickingLyrics && hasLyrics) {
                                GlassyLyricsActions(
                                    showingRomanization = lyricsTranslation.showingRomanization,
                                    romanizationState = lyricsTranslation.romanizationState,
                                    onToggleRomanization = lyricsTranslation.toggleRomanization,
                                    showingTranslation = lyricsTranslation.showingTranslation,
                                    translationState = lyricsTranslation.translationState,
                                    onToggleTranslation = lyricsTranslation.toggleTranslation,
                                    onOpenStyle = onOpenLyricsStyle,
                                    palette = synesthesiaPalette,
                                    enabled = panels.lyricsControlsOpen,
                                )
                            }
                        }
                    }
                    DeckTopStripMode.EMPTY -> {
                        Spacer(Modifier.fillMaxWidth())
                    }
                }
            }
            if (isLive) {
                LiveStationBar(
                    shown = shown,
                    durationMs = durationMs,
                    isPlaying = isPlaying && position.advancing,
                    isSeekable = isSeekable,
                    isAtLiveEdge = isAtLiveEdge,
                    liveOffsetMs = liveOffsetMs,
                    liveViewersText = song.liveViewersText,
                    onScrub = onScrub,
                    onScrubFinished = onScrubFinished,
                    onJumpToLive = onJumpToLive,
                    trackKey = song.videoId,
                    palette = synesthesiaPalette,
                )
            } else if (isWavePlay) {
                SynesthesiaWaveformScrubber(
                    shown = shown,
                    durationMs = durationMs,
                    isPlaying = isPlaying && position.advancing,
                    onScrub = onScrub,
                    onScrubFinished = onScrubFinished,
                    trackKey = song.videoId,
                    palette = synesthesiaPalette,
                )
            } else {
                val transitionWindow by PlayerSettings.smartTransitionWindow.collectAsStateWithLifecycle()
                PlayerScrubber(
                    shown = shown,
                    durationMs = durationMs,
                    loading = versionSwitching,
                    mixing = mixing && !scrub.scrubbing,
                    transitionWindow = transitionWindow
                        ?.takeIf { !scrub.scrubbing && it.end > it.start }
                        ?.let { it.start..it.end },
                    onScrub = onScrub,
                    onScrubFinished = onScrubFinished,
                    isPlaying = isPlaying,
                ) {
                    PlaybackQualityLabel(
                        song = song,
                        isLoading = isLoading,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 8.dp),
                    )
                }
            }

            Spacer(Modifier.height(if (isWavePlay) (4.dp + controlSpread * 0.12f) else (8.dp + controlSpread / 2)))
            }

            val canvasMiniProgress: () -> Float = {
                if (canvasMiniModeEligible) (1f - deckReveal()).coerceIn(0f, 1f) else 0f
            }
            val previousEnabled = !controlsLocked && if (isLive) hasPrevious else (hasPrevious || pastRestartPoint)
            val deckScope = rememberCoroutineScope()
            val deckCoupling = remember(deckScope) { DeckPhysicsCoupling(deckScope) { reduceAnimation } }
            CompositionLocalProvider(LocalDeckPhysicsCoupling provides if (isWavePlay) deckCoupling else null) {
                if (isWavePlay) {
                    ChordPlayTransportDeck(
                        isPlaying = isPlaying,
                        isLoading = isLoading || audioVersionSwitching,
                        previousEnabled = previousEnabled,
                        nextEnabled = !controlsLocked && hasNext,
                        onPrevious = onPrevious,
                        onPlayPause = onPlayPause,
                        onNext = onNext,
                        shuffleEnabled = shuffleEnabled,
                        repeatMode = repeatMode,
                        onToggleShuffle = onToggleShuffle,
                        onCycleRepeat = onCycleRepeat,
                        palette = synesthesiaPalette,
                        hazeState = playerHaze,
                        queueOpen = panels.queueOpen,
                        isLive = isLive,
                        canvasMiniProgress = canvasMiniProgress,
                    )
                } else {
                    TransportRow(
                        isPlaying = isPlaying,
                        isLoading = isLoading || audioVersionSwitching,
                        previousEnabled = previousEnabled,
                        nextEnabled = !controlsLocked && hasNext,
                        onPrevious = onPrevious,
                        onPlayPause = onPlayPause,
                        onNext = onNext,
                        canvasMiniProgress = canvasMiniProgress,
                    )
                }

                CollapsibleDeckSection(
                    reveal = deckReveal,
                    active = canvasMiniModeEligible,
                ) {
                if (!isWavePlay) {
                    Spacer(Modifier.height(12.dp + controlSpread / 2))

                    if (!hideVolumeBar) {
                        VolumeRow(
                            value = { volume.level.value },
                            onValueChange = onVolumeChange,
                            onValueChangeFinished = onVolumeChangeFinished,
                        )
                    } else {
                        Spacer(Modifier.height(VOLUME_ROW_HEIGHT))
                    }

                    Spacer(Modifier.height(6.dp))
                } else {
                    Spacer(Modifier.height(10.dp + controlSpread * 0.25f))
                }

                playerActions()
                }
            }
            val bottomSpacer = if (canvasMiniModeEligible) {
                lerp(18.dp, 10.dp, canvasMiniProgress())
            } else {
                18.dp
            }
            Spacer(Modifier.height(bottomSpacer))
            }
        }
    }
}
