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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.playalong.ChordAnalysisState
import com.music.bitchord.data.playalong.GuitarTuning
import com.music.bitchord.data.settings.LastPlayerScreen
import com.music.bitchord.playback.PlaybackPosition
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.delay

/**
 * Which surface the portrait player is showing — the sleeve, the lyrics or the
 * queue — and the state that travels with the two panels.
 */
@Stable
internal class PlayerPanelState(restored: LastPlayerScreen) {
    var queueOpen by mutableStateOf(restored == LastPlayerScreen.QUEUE)
    var lyricsOpen by mutableStateOf(restored == LastPlayerScreen.LYRICS)
    var playAlongOpen by mutableStateOf(restored == LastPlayerScreen.PLAY_ALONG)

    val queueSlide: MutableFloatState = mutableFloatStateOf(0f)
    var queueOwnsRestCollapse by mutableStateOf(restored == LastPlayerScreen.QUEUE)

    var lyricsScrolling by mutableStateOf(false)
    var queueScrolling by mutableStateOf(false)

    var lyricsControlsOpen by mutableStateOf(restored == LastPlayerScreen.LYRICS)
    var queueControlsOpen by mutableStateOf(true)
    var queueTransportActivity by mutableIntStateOf(0)

    var queueDragging by mutableStateOf(false)
    var queueReordering by mutableStateOf(false)
    var queueReleased by mutableIntStateOf(0)

    val openLyrics: () -> Unit = {
        lyricsControlsOpen = true
        lyricsOpen = true
        playAlongOpen = false
        queueOpen = false
        queueOwnsRestCollapse = false
    }
    val closeLyrics: () -> Unit = {
        lyricsControlsOpen = false
        lyricsOpen = false
    }
    val toggleLyrics: () -> Unit = {
        if (lyricsOpen) closeLyrics() else openLyrics()
    }
    val openPlayAlong: () -> Unit = {
        playAlongOpen = true
        closeLyrics()
        queueOpen = false
        queueOwnsRestCollapse = false
    }
    val closePlayAlong: () -> Unit = {
        playAlongOpen = false
    }
    val togglePlayAlong: () -> Unit = {
        if (playAlongOpen) closePlayAlong() else openPlayAlong()
    }
    val toggleQueue: () -> Unit = {
        val opening = !queueOpen
        if (opening && (lyricsOpen || playAlongOpen)) queueSlide.floatValue = 1f
        if (opening) {
            queueControlsOpen = true
            queueOwnsRestCollapse = true
        }
        queueOpen = opening
        if (opening) {
            closeLyrics()
            playAlongOpen = false
        }
    }
    val closePanels: () -> Unit = {
        queueOpen = false
        playAlongOpen = false
        closeLyrics()
    }
}

/**
 * How far the portrait sleeve has collapsed into the header, 0 to 1, and the
 * handful of thresholds composition is allowed to ask of it.
 */
@Stable
internal class PlayerCollapse(panels: PlayerPanelState, animated: State<Float>) {
    val p: () -> Float = {
        val queueOwnsCollapse = !panels.lyricsOpen && !panels.playAlongOpen &&
            (panels.queueOpen || panels.queueDragging || panels.queueOwnsRestCollapse)
        val raw = if (queueOwnsCollapse) panels.queueSlide.floatValue else animated.value
        raw.coerceIn(0f, 1f)
    }
    val started by derivedStateOf { p() > 0f }
    val atRest by derivedStateOf { p() == 0f }
    val pastSettling by derivedStateOf { p() >= 0.01f }
    val pastHalf by derivedStateOf { p() >= 0.5f }
    val almostDone by derivedStateOf { p() >= 0.999f }
    val done by derivedStateOf { p() >= 1f }
    val queueShowing by derivedStateOf { panels.queueSlide.floatValue > 0.01f }
}

private val PANEL_MORPH_OFFSET_Y = 44.dp
private val PANEL_MORPH_ORIGIN = TransformOrigin(0.5f, 0.72f)

private fun GraphicsLayerScope.applyPanelReveal(rawReveal: Float) {
    val r = rawReveal.coerceIn(0f, 1f)
    alpha = r
    translationY = (1f - r) * PANEL_MORPH_OFFSET_Y.toPx()
    val scale = 0.96f + 0.04f * r
    scaleX = scale
    scaleY = scale
    transformOrigin = PANEL_MORPH_ORIGIN
}

private fun GraphicsLayerScope.resetHiddenPanelLayer() {
    alpha = 0f
    translationY = 0f
    scaleX = 1f
    scaleY = 1f
}

/**
 * The full lyrics panel of the portrait player, with its translation,
 * romanisation and share controls.
 */
@Composable
internal fun BoxScope.PortraitLyricsPane(
    visible: Boolean,
    reveal: () -> Float,
    panels: PlayerPanelState,
    lyrics: List<LyricLine>?,
    lyricsTranslation: LyricsTranslationUi,
    song: Song,
    lyricsPlayhead: LyricPlayhead,
    lyricsUnavailable: Boolean,
    isPlaying: Boolean,
    position: PlaybackPosition,
    onSeekToLine: (Long) -> Unit,
    canPick: Boolean,
    lyricPicker: LyricsPicker,
    hazeState: HazeState? = null,
    palette: MeshPalette? = null,
    reduceAnimation: Boolean = false,
    reduceDynamicBlur: Boolean = false,
    active: Boolean = visible,
) {
    LyricsTranslationMotion(
        trigger = lyricsTranslation.transition,
        reduceMotion = lyricsTranslation.reduceMotion,
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 68.dp)
            .offset {
                if (visible) IntOffset.Zero else IntOffset(100_000, 0)
            }
            .graphicsLayer {
                if (visible) applyPanelReveal(reveal()) else resetHiddenPanelLayer()
            },
    ) { particleProgress ->
        LyricsPanel(
            lines = lyrics.orEmpty(),
            subLines = lyricsTranslation.subLines,
            trackKey = song.videoId,
            playhead = lyricsPlayhead,
            looking = !lyricsUnavailable,
            isPlaying = isPlaying && position.advancing,
            active = active,
            onSeekToLine = onSeekToLine,
            controlsOpen = panels.lyricsControlsOpen,
            onRevealControls = { panels.lyricsControlsOpen = true },
            onHideControls = { panels.lyricsControlsOpen = false },
            translationProgress = particleProgress,
            onScrollingChange = { panels.lyricsScrolling = it },
            canPick = canPick,
            picking = lyricPicker.picking,
            picked = lyricPicker.picks,
            onPickLine = lyricPicker.pick,
            onTogglePick = lyricPicker.toggle,
            modifier = Modifier.fillMaxSize(),
        )
    }

    AnimatedVisibility(
        visible = panels.lyricsOpen && lyricPicker.picking,
        modifier = Modifier.align(Alignment.BottomCenter),
        enter = if (reduceAnimation) {
            fadeIn(tween(120))
        } else {
            slideInVertically(
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 480f),
                initialOffsetY = { it / 2 },
            ) + fadeIn(tween(160)) + scaleIn(
                initialScale = 0.94f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 480f),
            )
        },
        exit = if (reduceAnimation) {
            fadeOut(tween(100))
        } else {
            slideOutVertically(
                animationSpec = tween(160),
                targetOffsetY = { it / 2 },
            ) + fadeOut(tween(140)) + scaleOut(
                targetScale = 0.94f,
                animationSpec = tween(140),
            )
        },
    ) {
        LyricsPickBar(
            shareEnabled = lyricPicker.picks.isNotEmpty() && !lyricPicker.overBudget,
            onCancel = lyricPicker.cancel,
            onShare = lyricPicker.share,
            hazeState = hazeState,
            palette = palette,
            reduceAnimation = reduceAnimation,
            reduceDynamicBlur = reduceDynamicBlur,
        )
    }
}

/**
 * The queue panel of the portrait player.
 */
@Composable
internal fun PortraitQueuePane(
    visible: Boolean,
    reveal: () -> Float,
    panels: PlayerPanelState,
    queue: List<Song>,
    queueIndex: Int,
    autoplayEnabled: Boolean,
    controlsLocked: Boolean,
    onJumpTo: (Int) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onMoveInQueue: (Int, Int) -> Unit,
    onClearQueue: () -> Unit,
    onQueueDragActiveChange: (Boolean) -> Unit,
    onPlayNext: (Song) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 68.dp)
            .graphicsLayer {
                if (!visible) {
                    resetHiddenPanelLayer()
                    translationX = 100_000f
                } else if (panels.queueDragging) {
                    translationX = 0f
                    alpha = ((panels.queueSlide.floatValue - 0.45f) / 0.55f).coerceIn(0f, 1f)
                    translationY = (1f - panels.queueSlide.floatValue) * 26.dp.toPx()
                    scaleX = 1f
                    scaleY = 1f
                } else {
                    translationX = 0f
                    applyPanelReveal(reveal())
                }
            },
    ) {
        InlineQueue(
            queue = queue,
            currentIndex = queueIndex,
            autoplayEnabled = autoplayEnabled,
            controlsLocked = controlsLocked,
            onJumpTo = onJumpTo,
            onRemove = onRemoveFromQueue,
            onMove = onMoveInQueue,
            onClear = onClearQueue,
            onScrollingChange = { panels.queueScrolling = it },
            onDragActiveChange = {
                panels.queueReordering = it
                onQueueDragActiveChange(it)
            },
            collapsePlayerOnScroll = true,
            onRevealPlayer = {
                panels.queueControlsOpen = true
                panels.queueTransportActivity++
            },
            onHidePlayer = { panels.queueControlsOpen = false },
            onPlayNext = onPlayNext,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * The mid-screen Play Along panel of the portrait player, anchored between the
 * collapsed track header and the live WavePlay transport deck.
 */
@Composable
internal fun PortraitPlayAlongPane(
    visible: Boolean,
    reveal: () -> Float,
    analysisState: ChordAnalysisState,
    session: PlayAlongSessionState,
    tuning: GuitarTuning,
    showFingerNumbers: Boolean,
    leftHanded: Boolean,
    isPlaying: Boolean,
    position: PlaybackPosition,
    palette: MeshPalette,
    onAnalyze: () -> Unit,
    onRetry: () -> Unit,
    onSeek: (Long) -> Unit,
    onOpenControls: () -> Unit,
    onImportAudio: (() -> Unit)?,
    onClose: () -> Unit,
    trackKey: String = "",
    syncedLyricsEnabled: Boolean = false,
    lyrics: List<LyricLine> = emptyList(),
    lyricsPlayhead: LyricPlayhead? = null,
    trackDurationMs: Long = 0L,
) {
    val swipeThresholdPx = with(LocalDensity.current) { 56.dp.toPx() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 68.dp)
            .offset {
                if (visible) IntOffset.Zero else IntOffset(100_000, 0)
            }
            .graphicsLayer {
                if (visible) applyPanelReveal(reveal()) else resetHiddenPanelLayer()
            }
            .pointerInput(visible, onClose) {
                if (!visible) return@pointerInput
                var totalDrag = 0f
                var closed = false
                detectVerticalDragGestures(
                    onDragStart = {
                        totalDrag = 0f
                        closed = false
                    },
                    onVerticalDrag = { _, dragAmount ->
                        if (closed) return@detectVerticalDragGestures
                        totalDrag = (totalDrag + dragAmount).coerceAtLeast(0f)
                        if (totalDrag >= swipeThresholdPx) {
                            closed = true
                            onClose()
                        }
                    },
                    onDragEnd = { totalDrag = 0f },
                    onDragCancel = { totalDrag = 0f },
                )
            },
    ) {
        PlayAlongPane(
            analysisState = analysisState,
            session = session,
            tuning = tuning,
            showFingerNumbers = showFingerNumbers,
            leftHanded = leftHanded,
            isPlaying = isPlaying,
            position = position,
            palette = palette,
            onAnalyze = onAnalyze,
            onRetry = onRetry,
            onSeek = onSeek,
            onOpenControls = onOpenControls,
            onImportAudio = onImportAudio,
            onClose = onClose,
            trackKey = trackKey,
            syncedLyricsEnabled = syncedLyricsEnabled,
            lyrics = lyrics,
            lyricsPlayhead = lyricsPlayhead,
            trackDurationMs = trackDurationMs,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * The lyrics panel's half player stands down after [idleMs] left alone, and
 * never while a finger is on the scrubber or the volume bar.
 */
@Composable
internal fun LyricsControlsIdleEffect(
    panels: PlayerPanelState,
    scrub: PlayerScrub,
    volume: PlayerVolume,
    idleMs: Long = 5_000L,
) {
    LaunchedEffect(panels.lyricsOpen, panels.lyricsControlsOpen, scrub.scrubbing, volume.dragging) {
        if (panels.lyricsOpen && panels.lyricsControlsOpen && !scrub.scrubbing && !volume.dragging) {
            delay(idleMs)
            panels.lyricsControlsOpen = false
        }
    }
}

@Composable
internal fun QueueControlsIdleEffect(panels: PlayerPanelState, suspended: Boolean, idleMs: Long) {
    val timeout = LocalAccessibilityManager.current?.calculateRecommendedTimeoutMillis(
        idleMs, containsIcons = true, containsText = true, containsControls = true,
    ) ?: idleMs
    LaunchedEffect(panels.queueOpen, panels.queueControlsOpen, suspended, panels.queueTransportActivity, timeout) {
        if (panels.queueOpen && panels.queueControlsOpen && !suspended) {
            delay(timeout)
            panels.queueControlsOpen = false
        }
    }
}

