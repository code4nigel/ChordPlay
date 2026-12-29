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
package com.music.bitchord.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.model.Song
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.ic_player_next
import com.music.bitchord.sharedui.resources.ic_player_pause
import com.music.bitchord.sharedui.resources.ic_player_play
import com.music.bitchord.sharedui.resources.ic_player_previous
import com.music.bitchord.sharedui.resources.pause
import com.music.bitchord.sharedui.resources.play
import com.music.bitchord.sharedui.resources.up_next
import com.music.bitchord.sharedui.resources.widget_next
import com.music.bitchord.sharedui.resources.widget_previous
import com.music.bitchord.ui.components.elasticMenuTouch
import com.music.bitchord.ui.components.optimizedHazeEffect
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.rememberIsForeground
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.materials.HazeMaterials
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.sin

internal val SPOKEN_SPEED_PRESETS = listOf(0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)

@Stable
internal class PodcastSpeedDismissState {
    var isOpen by mutableStateOf(false)
    var barBounds by mutableStateOf(Rect.Zero)
    var rootCoordinates: LayoutCoordinates? = null
}

internal val LocalPodcastSpeedDismiss = staticCompositionLocalOf<PodcastSpeedDismissState?> { null }

private class PodcastRipple(
    val anim: Animatable<Float, androidx.compose.animation.core.AnimationVector1D> = Animatable(0f),
)

private class OrbitalClockState(initialPlaying: Boolean) {
    var primaryPhase by mutableFloatStateOf(0.4f)
    var secondaryPhase by mutableFloatStateOf(2.1f)
    var playMix by mutableFloatStateOf(if (initialPlaying) 1f else 0f)
}

@Composable
private fun rememberOrbitalClock(
    enabled: Boolean,
    isPlaying: Boolean,
): OrbitalClockState {
    val state = remember { OrbitalClockState(initialPlaying = isPlaying && enabled) }

    LaunchedEffect(enabled, isPlaying) {
        if (!enabled) {
            state.playMix = 0f
            return@LaunchedEffect
        }
        val targetMix = if (isPlaying) 1f else 0f
        if (!isPlaying && state.playMix <= 0.002f) {
            state.playMix = 0f
            return@LaunchedEffect
        }
        var lastMs = -1L
        while (true) {
            var keepRunning = true
            withFrameMillis { frameMs ->
                val dt = if (lastMs < 0L) 0.016f else ((frameMs - lastMs) / 1000f).coerceIn(0f, 0.05f)
                lastMs = frameMs

                val mixRate = if (isPlaying) 3.8f else 4.6f
                state.playMix += (targetMix - state.playMix) * (1f - exp(-mixRate * dt))
                if (abs(targetMix - state.playMix) < 0.002f) {
                    state.playMix = targetMix
                }

                // Smooth planetary orbital rotation scaled down smoothly to rest when paused
                val motion = state.playMix
                if (motion > 0.001f) {
                    state.primaryPhase = (state.primaryPhase + dt * 0.44f * motion) % (2f * PI.toFloat())
                    state.secondaryPhase = (state.secondaryPhase - dt * 0.28f * motion) % (2f * PI.toFloat())
                }

                if (!isPlaying && state.playMix <= 0.002f) {
                    state.playMix = 0f
                    keepRunning = false
                }
            }
            if (!keepRunning) break
        }
    }

    return state
}

/**
 * Calm, expressive player deck tailored for podcasts and audiobooks:
 * - Frosted glass capsule scrubber with quartile ticks, artwork gradient, and glowing pearl playhead (no jagged waves).
 * - Artwork-colored ChordPlay Play/Pause orb that dulls and settles when paused and orbits slow planetary rings when playing.
 * - Coupled elastic physics across -10s / +30s / Prev / Next / Speed / Quality & Audio Output / Queue,
 *   separately toggleable under Settings -> Appearance -> Player style.
 */
@Composable
internal fun PodcastPlayerDeck(
    song: Song,
    isPlaying: Boolean,
    isLoading: Boolean,
    isVideoPlayback: Boolean = song.isVideo,
    shown: () -> Float,
    durationMs: Long,
    controlsLocked: Boolean,
    hasPrevious: Boolean,
    pastRestartPoint: Boolean,
    hasNext: Boolean,
    queueOpen: Boolean,
    onScrub: (Float) -> Unit,
    onScrubFinished: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onOpenPipeline: () -> Unit = {},
    onOpenOutput: () -> Unit,
    onToggleQueue: () -> Unit,
    palette: MeshPalette,
    hazeState: HazeState,
    controlSpread: Dp,
) {
    val playbackSpeed by PlayerPlatform.host.playbackSpeed.collectAsStateWithLifecycle()
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val elasticConfig by PlayerSettings.playerElasticConfig.collectAsStateWithLifecycle()
    val podcastMotionEnabled = !reduceAnimation && elasticConfig.podcastEnabled
    val accents = rememberLiftedArtworkAccents(palette)

    val deckScope = rememberCoroutineScope()
    val deckCoupling = remember(deckScope) { DeckPhysicsCoupling(deckScope) { !podcastMotionEnabled } }

    CompositionLocalProvider(LocalDeckPhysicsCoupling provides if (podcastMotionEnabled) deckCoupling else null) {
        Column(
            modifier = Modifier
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(6.dp))
            PodcastScrubber(
                shown = shown,
                durationMs = durationMs,
                isAudiobook = song.isAudiobook,
                isPlaying = isPlaying,
                accentColor = accents.primary,
                secondaryAccent = accents.secondary,
                highlightAccent = accents.highlight,
                motionEnabled = podcastMotionEnabled,
                onScrub = onScrub,
                onScrubFinished = onScrubFinished,
            )

            Spacer(Modifier.height(10.dp + (controlSpread * 0.2f)))

            PodcastTransportDeck(
                isPlaying = isPlaying,
                isLoading = isLoading,
                controlsLocked = controlsLocked,
                previousEnabled = !controlsLocked && (hasPrevious || pastRestartPoint),
                nextEnabled = !controlsLocked && hasNext,
                motionEnabled = podcastMotionEnabled,
                onSeekBack = { if (!controlsLocked) onSeekBy(-10_000L) },
                onSeekForward = { if (!controlsLocked) onSeekBy(30_000L) },
                onPrevious = onPrevious,
                onPlayPause = onPlayPause,
                onNext = onNext,
                palette = palette,
                accents = accents,
                hazeState = hazeState,
            )

            Spacer(Modifier.height(10.dp + (controlSpread * 0.25f)))

            PodcastActionRow(
                song = song,
                isLoading = isLoading,
                isVideoPlayback = isVideoPlayback,
                playbackSpeed = playbackSpeed,
                onSelectSpeed = { speed -> PlayerPlatform.host.setPlaybackSpeed(speed) },
                queueOpen = queueOpen,
                motionEnabled = podcastMotionEnabled,
                onOpenPipeline = onOpenPipeline,
                onOpenOutput = onOpenOutput,
                onToggleQueue = onToggleQueue,
                palette = palette,
                accents = accents,
                hazeState = hazeState,
            )

            Spacer(Modifier.height(18.dp))
        }
    }
}

private class MeteorClockState(initialPlaying: Boolean) {
    var phase by mutableFloatStateOf(0f)
    var playMix by mutableFloatStateOf(if (initialPlaying) 1f else 0f)
    var scrubMix by mutableFloatStateOf(0f)
}

@Composable
private fun rememberMeteorClock(
    enabled: Boolean,
    isPlaying: Boolean,
    dragging: Boolean,
): MeteorClockState {
    val state = remember { MeteorClockState(initialPlaying = isPlaying && enabled) }

    LaunchedEffect(enabled, isPlaying, dragging) {
        if (!enabled) {
            state.playMix = 0f
            state.scrubMix = 0f
            return@LaunchedEffect
        }
        val targetPlay = if (isPlaying) 1f else 0f
        val targetScrub = if (dragging) 1f else 0f
        if (!isPlaying && !dragging && state.playMix <= 0.002f && state.scrubMix <= 0.002f) {
            state.playMix = 0f
            state.scrubMix = 0f
            return@LaunchedEffect
        }
        var lastMs = -1L
        while (true) {
            var keepRunning = true
            withFrameMillis { frameMs ->
                val dt = if (lastMs < 0L) 0.016f else ((frameMs - lastMs) / 1000f).coerceIn(0f, 0.05f)
                lastMs = frameMs

                val playRate = if (isPlaying) 3.4f else 4.2f
                state.playMix += (targetPlay - state.playMix) * (1f - exp(-playRate * dt))
                if (abs(targetPlay - state.playMix) < 0.002f) state.playMix = targetPlay

                val scrubRate = if (dragging) 9.0f else 6.0f
                state.scrubMix += (targetScrub - state.scrubMix) * (1f - exp(-scrubRate * dt))
                if (abs(targetScrub - state.scrubMix) < 0.002f) state.scrubMix = targetScrub

                val activeMotion = (state.playMix * 0.65f + state.scrubMix * 1.15f).coerceAtMost(1.6f)
                if (activeMotion > 0.001f) {
                    state.phase = (state.phase + dt * (0.55f + 1.25f * state.scrubMix) * activeMotion.coerceAtLeast(0.2f)) % 1000f
                }

                if (!isPlaying && !dragging && state.playMix <= 0.002f && state.scrubMix <= 0.002f) {
                    state.playMix = 0f
                    state.scrubMix = 0f
                    keepRunning = false
                }
            }
            if (!keepRunning) break
        }
    }

    return state
}

@Composable
internal fun PodcastScrubber(
    shown: () -> Float,
    durationMs: Long,
    isAudiobook: Boolean,
    accentColor: Color,
    highlightAccent: Color,
    onScrub: (Float) -> Unit,
    onScrubFinished: () -> Unit,
    isPlaying: Boolean = true,
    secondaryAccent: Color = highlightAccent,
    motionEnabled: Boolean = true,
) {
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val disableInfiniteLoops by PlayerSettings.disableInfiniteLoops.collectAsStateWithLifecycle()
    val isForeground = rememberIsForeground()
    val effectiveMotion = motionEnabled && !reduceAnimation && !disableInfiniteLoops && isForeground
    var dragging by remember { mutableStateOf(false) }
    val meteorClock = rememberMeteorClock(
        enabled = effectiveMotion,
        isPlaying = isPlaying,
        dragging = dragging,
    )
    val haptics = rememberHaptics()

    val trackHeight by animateDpAsState(
        targetValue = if (dragging) 9.dp else 5.5.dp,
        animationSpec = if (reduceAnimation) snap() else spring(dampingRatio = 0.74f, stiffness = 460f),
        label = "podcastTrackHeight",
    )
    val orbScale by animateFloatAsState(
        targetValue = if (dragging) 1.36f else 1f,
        animationSpec = if (reduceAnimation) snap() else spring(dampingRatio = 0.62f, stiffness = 520f),
        label = "podcastOrbScrubScale",
    )
    val latestOnScrub by rememberUpdatedState(onScrub)
    val latestOnFinished by rememberUpdatedState(onScrubFinished)

    val fillStart = lerp(secondaryAccent, Color.White, 0.08f)
    val fillMid = accentColor
    val fillEnd = lerp(highlightAccent, Color.White, 0.42f)
    val trackBg = Color.White.copy(alpha = 0.13f)
    val trackTopEdge = Color.White.copy(alpha = 0.14f)
    val tailPath = remember { Path() }

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        dragging = true
                        haptics.play(Haptic.Tick)
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        latestOnScrub((down.position.x / width).coerceIn(0f, 1f))
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            if (change.positionChanged()) {
                                change.consume()
                                latestOnScrub((change.position.x / width).coerceIn(0f, 1f))
                            }
                        }
                        dragging = false
                        latestOnFinished()
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(30.dp),
            ) {
                val frac = shown().coerceIn(0f, 1f)
                val barH = trackHeight.toPx()
                val topY = (size.height - barH) / 2f
                val midY = size.height / 2f
                val corner = CornerRadius(barH / 2f, barH / 2f)

                val livePlayMix = if (effectiveMotion) meteorClock.playMix else if (isPlaying) 0.35f else 0f
                val liveScrubMix = if (effectiveMotion) meteorClock.scrubMix else if (dragging) 0.8f else 0f
                val phase = meteorClock.phase

                // 1. Frosted glass groove track
                drawRoundRect(
                    color = trackBg,
                    topLeft = Offset(0f, topY),
                    size = Size(size.width, barH),
                    cornerRadius = corner,
                )
                drawRoundRect(
                    color = trackTopEdge,
                    topLeft = Offset(barH * 0.4f, topY + 0.5.dp.toPx()),
                    size = Size((size.width - barH * 0.8f).coerceAtLeast(0f), 1.dp.toPx()),
                    cornerRadius = CornerRadius(1f, 1f),
                )

                // Soft quartile chapter dots in the unfilled track
                for (q in 1..3) {
                    val qf = q * 0.25f
                    if (qf > frac + 0.02f) {
                        drawCircle(
                            color = Color.White.copy(alpha = 0.22f),
                            radius = 1.2.dp.toPx(),
                            center = Offset(size.width * qf, midY),
                        )
                    }
                }

                val knobRadius = 5.2.dp.toPx() * orbScale
                val usableW = (size.width - 2f * knobRadius).coerceAtLeast(1f)
                val knobX = (knobRadius + frac * usableW).coerceIn(knobRadius, size.width - knobRadius)
                val tailLen = (knobX - barH * 0.3f).coerceAtLeast(0f)

                if (tailLen > 1f) {
                    // 2. Ambient soft nebula wake along played span
                    val wakeAlpha = (0.14f + 0.14f * livePlayMix + 0.16f * liveScrubMix).coerceAtMost(0.45f)
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            0f to Color.Transparent,
                            0.45f to secondaryAccent.copy(alpha = wakeAlpha * 0.45f),
                            0.85f to accentColor.copy(alpha = wakeAlpha * 0.85f),
                            1f to highlightAccent.copy(alpha = wakeAlpha),
                            startX = 0f,
                            endX = knobX.coerceAtLeast(1f),
                        ),
                        topLeft = Offset(0f, topY - 3.dp.toPx()),
                        size = Size(knobX, barH + 6.dp.toPx()),
                        cornerRadius = CornerRadius((barH + 6.dp.toPx()) / 2f, (barH + 6.dp.toPx()) / 2f),
                    )

                    // 3. Tapered luminous comet tail behind meteor head
                    val halfHead = barH * 0.58f
                    val halfOrigin = barH * 0.18f
                    tailPath.reset()
                    val steps = 16
                    for (i in 0..steps) {
                        val u = i / steps.toFloat()
                        val x = u * knobX
                        val taper = halfOrigin + (halfHead - halfOrigin) * u.pow(1.45f)
                        if (i == 0) tailPath.moveTo(x, midY - taper) else tailPath.lineTo(x, midY - taper)
                    }
                    for (i in steps downTo 0) {
                        val u = i / steps.toFloat()
                        val x = u * knobX
                        val taper = halfOrigin + (halfHead - halfOrigin) * u.pow(1.45f)
                        tailPath.lineTo(x, midY + taper)
                    }
                    tailPath.close()

                    drawPath(
                        path = tailPath,
                        brush = Brush.horizontalGradient(
                            0f to fillStart.copy(alpha = 0.18f),
                            0.45f to fillMid.copy(alpha = 0.72f),
                            0.88f to fillEnd.copy(alpha = 0.95f),
                            1f to Color.White.copy(alpha = 0.96f),
                            startX = 0f,
                            endX = knobX.coerceAtLeast(1f),
                        ),
                    )

                    // Inner pearlescent filament near the meteor head
                    val filamentStart = (knobX - (knobX * 0.42f).coerceAtMost(72.dp.toPx())).coerceAtLeast(0f)
                    if (knobX - filamentStart > 2f) {
                        drawLine(
                            brush = Brush.horizontalGradient(
                                0f to Color.Transparent,
                                0.55f to highlightAccent.copy(alpha = 0.55f),
                                1f to Color.White.copy(alpha = 0.92f),
                                startX = filamentStart,
                                endX = knobX,
                            ),
                            start = Offset(filamentStart, midY),
                            end = Offset(knobX, midY),
                            strokeWidth = (barH * 0.34f).coerceAtLeast(1.4.dp.toPx()),
                            cap = StrokeCap.Round,
                        )
                    }

                    // 4. Calm drifting stardust motes in meteor wake
                    val maxTrailSpan = knobX.coerceAtMost(112.dp.toPx())
                    if (maxTrailSpan > 12.dp.toPx()) {
                        val moteCount = 9
                        val moteVisibility = (0.30f + 0.55f * livePlayMix + 0.30f * liveScrubMix).coerceAtMost(1f)
                        for (m in 0 until moteCount) {
                            val seedOffset = m / moteCount.toFloat()
                            val driftU = if (effectiveMotion) {
                                (seedOffset + phase * (0.28f + (m % 3) * 0.08f)) % 1f
                            } else {
                                seedOffset
                            }
                            val mx = knobX - (0.06f + driftU * 0.92f) * maxTrailSpan
                            if (mx > barH) {
                                val fadeTail = (1f - driftU).pow(1.25f)
                                val spreadY = ((m % 5) - 2) * 1.9.dp.toPx() * (0.35f + 0.65f * driftU)
                                val swayY = if (effectiveMotion) {
                                    sin((phase * 2.2f + m * 1.7f).toDouble()).toFloat() * 1.1.dp.toPx() * livePlayMix
                                } else {
                                    0f
                                }
                                val moteAlpha = (fadeTail * moteVisibility * (0.65f + 0.35f * sin((phase * 3.1f + m * 2.3f).toDouble()).toFloat())).coerceIn(0f, 0.92f)
                                val moteRadius = (0.95f + (m % 2) * 0.45f).dp.toPx() * (0.6f + 0.4f * fadeTail)
                                val moteColor = if (m % 3 == 0) Color.White else lerp(highlightAccent, Color.White, 0.5f)
                                drawCircle(
                                    color = moteColor.copy(alpha = moteAlpha),
                                    radius = moteRadius,
                                    center = Offset(mx, midY + spreadY + swayY),
                                )
                            }
                        }
                    }
                }

                // 5. Glowing pearlescent meteor head + artwork corona
                val crest = Offset(knobX, midY)
                val coronaRadius = knobRadius * (2.65f + 0.35f * livePlayMix + 0.55f * liveScrubMix)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = (0.45f + 0.25f * livePlayMix + 0.22f * liveScrubMix).coerceAtMost(0.92f)),
                            highlightAccent.copy(alpha = (0.38f + 0.22f * livePlayMix + 0.18f * liveScrubMix).coerceAtMost(0.75f)),
                            accentColor.copy(alpha = 0.14f + 0.08f * livePlayMix),
                            Color.Transparent,
                        ),
                        center = crest,
                        radius = coronaRadius,
                    ),
                    center = crest,
                    radius = coronaRadius,
                )
                drawCircle(
                    color = lerp(accentColor, Color.White, 0.58f + 0.22f * livePlayMix),
                    center = crest,
                    radius = knobRadius,
                )
                drawCircle(
                    color = Color.White.copy(alpha = (0.84f + 0.14f * livePlayMix + 0.10f * liveScrubMix).coerceAtMost(0.98f)),
                    center = crest,
                    radius = knobRadius,
                    style = Stroke(width = 1.4.dp.toPx()),
                )
                // Inner bright meteor nucleus glint
                drawCircle(
                    color = Color.White.copy(alpha = 0.92f),
                    center = Offset(knobX - knobRadius * 0.22f, midY - knobRadius * 0.22f),
                    radius = knobRadius * 0.28f,
                )
            }
        }

        val currentFraction = shown().coerceIn(0f, 1f)
        val total = durationMs.coerceAtLeast(0L)
        val elapsedMs = (total * currentFraction).roundToLong()
        val remainingMs = (total - elapsedMs).coerceAtLeast(0L)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 1.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = formatSpokenTime(elapsedMs),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFeatureSettings = "tnum",
                    fontSize = 11.sp,
                ),
                color = Color.White.copy(alpha = 0.74f),
            )
            Box(
                modifier = Modifier
                    .height(18.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f))
                    .padding(horizontal = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (isAudiobook) "AUDIOBOOK" else "PODCAST",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.sp,
                        lineHeight = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.8.sp,
                    ),
                    textAlign = TextAlign.Center,
                    color = Color.White.copy(alpha = 0.74f),
                )
            }
            Text(
                text = if (total > 0L) "-${formatSpokenTime(remainingMs)}" else "0:00",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFeatureSettings = "tnum",
                    fontSize = 11.sp,
                ),
                color = Color.White.copy(alpha = 0.74f),
            )
        }
    }
}

@Composable
internal fun PodcastTransportDeck(
    isPlaying: Boolean,
    isLoading: Boolean,
    controlsLocked: Boolean,
    previousEnabled: Boolean,
    nextEnabled: Boolean,
    motionEnabled: Boolean,
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    palette: MeshPalette,
    accents: ChordPlayLiftedAccents,
    hazeState: HazeState,
) {
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val disableInfiniteLoops by PlayerSettings.disableInfiniteLoops.collectAsStateWithLifecycle()
    val isForeground = rememberIsForeground()

    val accentColor = accents.primary
    val secondaryAccent = accents.secondary
    val highlightAccent = accents.highlight

    val field = remember(scope) { TransportFieldState(scope) { !motionEnabled } }
    val deckCoupling = LocalDeckPhysicsCoupling.current

    val ripples = remember { mutableStateListOf<PodcastRipple>() }
    val triggerRipple: () -> Unit = {
        if (motionEnabled) {
            if (ripples.size >= 4) ripples.removeAt(0)
            val wave = PodcastRipple()
            ripples.add(wave)
            scope.launch {
                try {
                    wave.anim.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 620, easing = CubicBezierEasing(0.12f, 1f, 0.28f, 1f)),
                    )
                } finally {
                    ripples.remove(wave)
                }
            }
        }
    }

    val rewindKickAnim = remember { Animatable(0f) }
    val forwardKickAnim = remember { Animatable(0f) }

    val prevInteraction = remember { MutableInteractionSource() }
    val isPrevPressed by prevInteraction.collectIsPressedAsState()

    val rewindInteraction = remember { MutableInteractionSource() }
    val isRewindPressed by rewindInteraction.collectIsPressedAsState()

    val playInteraction = remember { MutableInteractionSource() }
    val isPlayPressed by playInteraction.collectIsPressedAsState()

    val forwardInteraction = remember { MutableInteractionSource() }
    val isForwardPressed by forwardInteraction.collectIsPressedAsState()

    val nextInteraction = remember { MutableInteractionSource() }
    val isNextPressed by nextInteraction.collectIsPressedAsState()

    val motionScale = if (motionEnabled) 1f else 0f

    LaunchedEffect(deckCoupling, isRewindPressed, isPlayPressed, isForwardPressed, motionScale) {
        deckCoupling?.let {
            it.isPrevPressed = isRewindPressed && motionScale > 0f
            it.isPlayPressed = isPlayPressed && motionScale > 0f
            it.isNextPressed = isForwardPressed && motionScale > 0f
        }
    }
    DisposableEffect(deckCoupling) {
        onDispose {
            deckCoupling?.let {
                it.isPrevPressed = false
                it.isPlayPressed = false
                it.isNextPressed = false
            }
        }
    }

    val holdSpring = spring<Float>(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium)
    val holdPrev by animateFloatAsState(if (isPrevPressed && motionScale > 0f) 1f else 0f, holdSpring, label = "PodHoldPrev")
    val holdRewind by animateFloatAsState(if (isRewindPressed && motionScale > 0f) 1f else 0f, holdSpring, label = "PodHoldRewind")
    val holdPlay by animateFloatAsState(if (isPlayPressed && motionScale > 0f) 1f else 0f, holdSpring, label = "PodHoldPlay")
    val holdForward by animateFloatAsState(if (isForwardPressed && motionScale > 0f) 1f else 0f, holdSpring, label = "PodHoldForward")
    val holdNext by animateFloatAsState(if (isNextPressed && motionScale > 0f) 1f else 0f, holdSpring, label = "PodHoldNext")

    val bHoldSpeed by animateFloatAsState(
        targetValue = if (deckCoupling?.isLyricsPressed == true && motionScale > 0f) 1f else 0f,
        animationSpec = holdSpring,
        label = "PodBottomHoldSpeed",
    )
    val bHoldPill by animateFloatAsState(
        targetValue = if (deckCoupling?.isBottomPillPressed == true && motionScale > 0f) 1f else 0f,
        animationSpec = holdSpring,
        label = "PodBottomHoldPill",
    )
    val bHoldQueue by animateFloatAsState(
        targetValue = if (deckCoupling?.isQueuePressed == true && motionScale > 0f) 1f else 0f,
        animationSpec = holdSpring,
        label = "PodBottomHoldQueue",
    )

    val playMorphProgress by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = if (motionEnabled) spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium) else snap(),
        label = "PodcastPlayMorph",
    )

    val orbitalClock = rememberOrbitalClock(
        enabled = motionEnabled && isForeground && !disableInfiniteLoops,
        isPlaying = isPlaying,
    )
    val settledBrightness by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = if (motionEnabled) tween(380) else snap(),
        label = "PodcastOrbPlayMix",
    )
    val liveMix = if (motionEnabled && !disableInfiniteLoops) orbitalClock.playMix else settledBrightness

    val w0 = field.impulse[0].value
    val w1 = field.impulse[1].value
    val w2 = field.impulse[2].value
    val w3 = field.impulse[3].value
    val w4 = field.impulse[4].value

    val bw0 = (deckCoupling?.bottomToUpper?.get(0)?.value ?: 0f) * motionScale
    val bw1 = (deckCoupling?.bottomToUpper?.get(1)?.value ?: 0f) * motionScale
    val bw2 = (deckCoupling?.bottomToUpper?.get(2)?.value ?: 0f) * motionScale
    val bw3 = (deckCoupling?.bottomToUpper?.get(3)?.value ?: 0f) * motionScale
    val bw4 = (deckCoupling?.bottomToUpper?.get(4)?.value ?: 0f) * motionScale
    val bs0 = deckCoupling?.bottomPushSign?.get(0) ?: 0f
    val bs1 = deckCoupling?.bottomPushSign?.get(1) ?: 0f
    val bs2 = deckCoupling?.bottomPushSign?.get(2) ?: 0f
    val bs3 = deckCoupling?.bottomPushSign?.get(3) ?: 0f
    val bs4 = deckCoupling?.bottomPushSign?.get(4) ?: 0f

    val orbFocalBias = ((holdForward * 0.45f + holdNext * 0.25f + bHoldQueue * 0.22f) -
        (holdRewind * 0.45f + holdPrev * 0.25f + bHoldSpeed * 0.22f) +
        (w2 * field.pushSign[2] * 0.55f) + (bw2 * bs2 * 0.22f)) * motionScale

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // [0] Previous Episode
        val prevShiftX = ((-4.8f * w0 * (if (field.pushSign[0] < 0f) 1f else -0.65f)) +
            (2.2f * holdPlay) - (1.8f * holdPrev) +
            (bs0 * 1.4f * bw0) - (0.8f * bHoldSpeed) + (0.6f * bHoldPill)) * motionScale
        val prevShiftY = (-1.9f * bw0 + 1.0f * bHoldSpeed + 0.5f * bHoldPill) * motionScale
        val prevScaleX = if (isPrevPressed && motionScale > 0f) 0.86f else 1f + (0.18f * w0 + 0.06f * bw0) * motionScale
        val prevScaleY = if (isPrevPressed && motionScale > 0f) 0.86f else 1f + (-0.13f * w0 - 0.04f * bw0) * motionScale
        val prevRot = ((field.pushSign[0] * 4.5f * w0 + bs0 * 2.2f * bw0) * if (isPrevPressed) 0f else 1f) * motionScale

        PodcastFrostedDroplet(
            size = 38.dp,
            enabled = previousEnabled,
            accentColor = accentColor,
            hazeState = hazeState,
            contentDescription = stringResource(Res.string.widget_previous),
            interactionSource = prevInteraction,
            motionModifier = Modifier.graphicsLayer {
                translationX = prevShiftX.dp.toPx()
                translationY = prevShiftY.dp.toPx()
                scaleX = prevScaleX
                scaleY = prevScaleY
                rotationZ = prevRot
            },
            onClick = {
                haptics.play(Haptic.SkipPrevious)
                if (motionEnabled) field.triggerWave(origin = 0, strength = 0.95f, directionalSign = 1f)
                onPrevious()
            },
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_player_previous),
                contentDescription = null,
                tint = Color.White.copy(alpha = if (previousEnabled) 0.88f else 0.34f),
                modifier = Modifier.size(19.dp),
            )
        }

        // [1] -10s Rewind
        val rewindShiftX = (if (field.pushSign[1] == -1f) -6.4f * w1 else 4.6f * w1 +
            (2.4f * holdPlay) - (2.2f * holdRewind) - (1.8f * holdPrev) +
            (bs1 * 1.5f * bw1) - (0.8f * bHoldSpeed) + (0.7f * bHoldPill)) * motionScale
        val rewindShiftY = (-2.1f * bw1 + 1.0f * bHoldSpeed + 0.8f * bHoldPill) * motionScale
        val rewindScaleX = if (isRewindPressed && motionScale > 0f) 0.85f else 1f + (0.12f * w1 + 0.05f * bw1) * motionScale
        val rewindScaleY = if (isRewindPressed && motionScale > 0f) 0.85f else 1f + (-0.09f * w1 - 0.035f * bw1) * motionScale
        val rewindRot = (field.pushSign[1] * 5.0f * w1 + bs1 * 2.2f * bw1) * motionScale

        PodcastFrostedDroplet(
            size = 48.dp,
            enabled = !controlsLocked,
            accentColor = accentColor,
            hazeState = hazeState,
            contentDescription = "Rewind 10 seconds",
            interactionSource = rewindInteraction,
            motionModifier = Modifier.graphicsLayer {
                translationX = rewindShiftX.dp.toPx()
                translationY = rewindShiftY.dp.toPx()
                scaleX = rewindScaleX
                scaleY = rewindScaleY
                rotationZ = rewindRot
            },
            onClick = {
                haptics.play(Haptic.Tap)
                if (motionEnabled) {
                    field.triggerWave(origin = 1, strength = 1.0f, directionalSign = -1f)
                    deckCoupling?.triggerUpperAction(origin = 1, strength = 0.82f, directionalSign = -1f)
                    scope.launch {
                        rewindKickAnim.stop()
                        rewindKickAnim.snapTo(0f)
                        rewindKickAnim.animateTo(-20f, tween(70, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)))
                        rewindKickAnim.animateTo(0f, spring(dampingRatio = 0.48f, stiffness = 460f))
                    }
                }
                onSeekBack()
            },
        ) {
            Icon(
                imageVector = Icons.Rounded.Replay10,
                contentDescription = null,
                tint = Color.White.copy(alpha = if (!controlsLocked) 0.94f else 0.36f),
                modifier = Modifier
                    .size(26.dp)
                    .graphicsLayer { rotationZ = rewindKickAnim.value },
            )
        }

        // [2] Artwork-Colored Play/Pause Orb with Planetary Orbital Rings
        val playShiftX = (field.pushSign[2] * 5.4f * w2 +
            (2.2f * holdForward) - (2.2f * holdRewind) + (bs2 * 1.4f * bw2)) * motionScale
        val playShiftY = (-2.6f * bw2 + 1.2f * bHoldPill + 0.5f * (bHoldSpeed + bHoldQueue)) * motionScale
        val playScaleX = if (isPlayPressed && motionScale > 0f) 0.91f else {
            val rebound = if (field.pushSign[2] == 0f) -0.07f * w2 else 0.08f * w2
            1f + (rebound + 0.045f * bw2) * motionScale
        }
        val playScaleY = if (isPlayPressed && motionScale > 0f) 0.91f else {
            val rebound = if (field.pushSign[2] == 0f) 0.10f * w2 else -0.04f * w2
            1f + (rebound - 0.032f * bw2) * motionScale
        }
        val playRot = (field.pushSign[2] * 2.8f * w2 + bs2 * 1.5f * bw2) * motionScale

        val orbScalePress by animateFloatAsState(
            targetValue = if (isPlayPressed && motionEnabled) 0.93f else 1f,
            animationSpec = if (motionEnabled) spring(dampingRatio = 0.62f, stiffness = 560f) else snap(),
            label = "podcastOrbPress",
        )
        val orbAlpha by animateFloatAsState(
            targetValue = if (isPlaying) 1f else 0.78f,
            animationSpec = if (motionEnabled) tween(360) else snap(),
            label = "podcastOrbAlpha",
        )

        val mutedTone = Color(0xFF3E4047)
        val primaryPaletteBase = palette.colors.getOrElse(0) { accentColor }
        val playLabel = stringResource(if (isPlaying) Res.string.pause else Res.string.play)

        Box(
            modifier = Modifier
                .size(86.dp)
                .graphicsLayer {
                    translationX = playShiftX.dp.toPx()
                    translationY = playShiftY.dp.toPx()
                    scaleX = playScaleX * orbScalePress
                    scaleY = playScaleY * orbScalePress
                    rotationZ = playRot
                    alpha = orbAlpha
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                    clip = false
                }
                .semantics { contentDescription = playLabel }
                .clickable(
                    interactionSource = playInteraction,
                    indication = null,
                    enabled = !controlsLocked,
                ) {
                    if (motionEnabled) {
                        triggerRipple()
                        field.triggerWave(origin = 2, strength = 1.05f, directionalSign = 0f)
                        deckCoupling?.triggerUpperAction(origin = 2, strength = 1.0f, directionalSign = 0f)
                    }
                    haptics.play(if (isPlaying) Haptic.Pause else Haptic.Resume)
                    onPlayPause()
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        clip = false
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    },
            ) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val coreR = 33.dp.toPx()
                val biasX = orbFocalBias * coreR * 0.38f

                // Tap expansion ripples (elastic wave only, never standing wobble waves)
                for (wave in ripples) {
                    val p = wave.anim.value.coerceIn(0f, 1f)
                    val r = coreR * (1f + p * 1.95f)
                    val distFade = (1f - p).coerceIn(0f, 1f).pow(2.6f)
                    if (distFade <= 0.003f) continue
                    val haloRadius = r * 1.12f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0.00f to Color.Transparent,
                                0.68f to Color.Transparent,
                                0.90f to accentColor.copy(alpha = (distFade * 0.22f).coerceIn(0f, 1f)),
                                1.00f to Color.Transparent,
                            ),
                            center = Offset(cx, cy),
                            radius = haloRadius,
                        ),
                        radius = haloRadius,
                        center = Offset(cx, cy),
                    )
                    drawCircle(
                        color = highlightAccent.copy(alpha = (distFade * 0.62f).coerceIn(0f, 1f)),
                        radius = r,
                        center = Offset(cx, cy),
                        style = Stroke(width = 2.1.dp.toPx() * (1f - p * 0.65f)),
                    )
                }

                // Soft artwork ambient halo (fades softly when paused & settled)
                val haloMix = maxOf(liveMix, abs(orbFocalBias) * 0.55f)
                if (haloMix > 0.01f) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accentColor.copy(alpha = 0.42f * haloMix),
                                secondaryAccent.copy(alpha = 0.16f * haloMix),
                                Color.Transparent,
                            ),
                            center = Offset(cx + biasX, cy),
                            radius = coreR * 1.66f,
                        ),
                        center = Offset(cx + biasX, cy),
                        radius = coreR * 1.66f,
                    )
                }

                // Planetary back orbital arcs (drawn behind the orb core? Or clean full revolving orbits framing the orb)
                if (liveMix > 0.01f && motionEnabled && !disableInfiniteLoops) {
                    val ring1Rx = coreR * 1.28f
                    val ring1Ry = coreR * 1.06f
                    val ring2Rx = coreR * 1.38f
                    val ring2Ry = coreR * 1.13f

                    val tilt1Deg = -22f + Math.toDegrees((sin(orbitalClock.primaryPhase) * 0.10).toDouble()).toFloat()
                    val tilt2Deg = 19f + Math.toDegrees((cos(orbitalClock.secondaryPhase) * 0.08).toDouble()).toFloat()

                    // Inner planetary ring + small orbiting moon
                    withTransform({
                        rotate(degrees = tilt1Deg, pivot = Offset(cx, cy))
                    }) {
                        drawOval(
                            brush = Brush.sweepGradient(
                                colors = listOf(
                                    highlightAccent.copy(alpha = 0.72f * liveMix),
                                    accentColor.copy(alpha = 0.24f * liveMix),
                                    secondaryAccent.copy(alpha = 0.54f * liveMix),
                                    highlightAccent.copy(alpha = 0.72f * liveMix),
                                ),
                                center = Offset(cx, cy),
                            ),
                            topLeft = Offset(cx - ring1Rx, cy - ring1Ry),
                            size = Size(ring1Rx * 2f, ring1Ry * 2f),
                            style = Stroke(width = 1.25.dp.toPx()),
                        )
                        val sx = cx + ring1Rx * cos(orbitalClock.primaryPhase)
                        val sy = cy + ring1Ry * sin(orbitalClock.primaryPhase)
                        drawCircle(
                            color = Color.White.copy(alpha = 0.88f * liveMix),
                            radius = 2.3.dp.toPx(),
                            center = Offset(sx, sy),
                        )
                    }

                    // Outer secondary planetary ring + faint companion moon
                    withTransform({
                        rotate(degrees = tilt2Deg, pivot = Offset(cx, cy))
                    }) {
                        drawOval(
                            brush = Brush.sweepGradient(
                                colors = listOf(
                                    secondaryAccent.copy(alpha = 0.48f * liveMix),
                                    Color.Transparent,
                                    highlightAccent.copy(alpha = 0.42f * liveMix),
                                    secondaryAccent.copy(alpha = 0.48f * liveMix),
                                ),
                                center = Offset(cx, cy),
                            ),
                            topLeft = Offset(cx - ring2Rx, cy - ring2Ry),
                            size = Size(ring2Rx * 2f, ring2Ry * 2f),
                            style = Stroke(width = 1.05.dp.toPx()),
                        )
                        val sx2 = cx + ring2Rx * cos(orbitalClock.secondaryPhase + 1.8f)
                        val sy2 = cy + ring2Ry * sin(orbitalClock.secondaryPhase + 1.8f)
                        drawCircle(
                            color = highlightAccent.copy(alpha = 0.82f * liveMix),
                            radius = 1.8.dp.toPx(),
                            center = Offset(sx2, sy2),
                        )
                    }
                }

                // Artwork-sampled ChordPlay Core Orb (vibrant when playing, softly dulled when paused)
                val coreCenter = lerp(mutedTone, accentColor, 0.35f + 0.65f * liveMix)
                val coreMid = lerp(mutedTone, primaryPaletteBase, 0.35f + 0.65f * liveMix)
                val coreEdge = lerp(mutedTone.copy(alpha = 0.9f), secondaryAccent, 0.35f + 0.65f * liveMix)

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            coreCenter.copy(alpha = 0.94f),
                            coreMid,
                            coreEdge,
                        ),
                        center = Offset(cx + biasX * 0.7f, cy - coreR * 0.16f),
                        radius = coreR * 1.08f,
                    ),
                    center = Offset(cx, cy),
                    radius = coreR,
                )
                drawCircle(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.White.copy(alpha = 0.14f + 0.11f * liveMix), Color.Transparent),
                        startY = cy - coreR,
                        endY = cy + coreR * 0.2f,
                    ),
                    center = Offset(cx, cy),
                    radius = coreR * 0.96f,
                )
                drawCircle(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.46f + 0.40f * liveMix),
                            lerp(mutedTone, highlightAccent, liveMix).copy(alpha = 0.64f),
                            coreEdge.copy(alpha = 0.82f),
                        ),
                        start = Offset(cx - coreR, cy - coreR),
                        end = Offset(cx + coreR, cy + coreR),
                    ),
                    center = Offset(cx, cy),
                    radius = coreR,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
            }

            if (isLoading) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 2.6.dp,
                    modifier = Modifier.size(28.dp),
                )
            } else {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_player_pause),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier
                            .size(31.dp)
                            .graphicsLayer {
                                val s = 0.55f + 0.45f * playMorphProgress
                                scaleX = s
                                scaleY = s
                                rotationZ = (1f - playMorphProgress) * -70f
                                alpha = playMorphProgress
                            },
                    )
                    Icon(
                        painter = painterResource(Res.drawable.ic_player_play),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier
                            .size(31.dp)
                            .graphicsLayer {
                                val inv = 1f - playMorphProgress
                                val s = 0.55f + 0.45f * inv
                                scaleX = s
                                scaleY = s
                                rotationZ = playMorphProgress * 70f
                                alpha = inv
                            },
                    )
                }
            }
        }

        // [3] +30s Forward
        val forwardShiftX = (if (field.pushSign[3] == 1f) 6.4f * w3 else -4.6f * w3 -
            (2.4f * holdPlay) + (2.2f * holdForward) + (1.8f * holdNext) +
            (bs3 * 1.5f * bw3) + (0.8f * bHoldQueue) - (0.7f * bHoldPill)) * motionScale
        val forwardShiftY = (-2.1f * bw3 + 1.0f * bHoldQueue + 0.8f * bHoldPill) * motionScale
        val forwardScaleX = if (isForwardPressed && motionScale > 0f) 0.85f else 1f + (0.12f * w3 + 0.05f * bw3) * motionScale
        val forwardScaleY = if (isForwardPressed && motionScale > 0f) 0.85f else 1f + (-0.09f * w3 - 0.035f * bw3) * motionScale
        val forwardRot = (field.pushSign[3] * 5.0f * w3 + bs3 * 2.2f * bw3) * motionScale

        PodcastFrostedDroplet(
            size = 48.dp,
            enabled = !controlsLocked,
            accentColor = accentColor,
            hazeState = hazeState,
            contentDescription = "Forward 30 seconds",
            interactionSource = forwardInteraction,
            motionModifier = Modifier.graphicsLayer {
                translationX = forwardShiftX.dp.toPx()
                translationY = forwardShiftY.dp.toPx()
                scaleX = forwardScaleX
                scaleY = forwardScaleY
                rotationZ = forwardRot
            },
            onClick = {
                haptics.play(Haptic.Tap)
                if (motionEnabled) {
                    field.triggerWave(origin = 3, strength = 1.0f, directionalSign = 1f)
                    deckCoupling?.triggerUpperAction(origin = 3, strength = 0.82f, directionalSign = 1f)
                    scope.launch {
                        forwardKickAnim.stop()
                        forwardKickAnim.snapTo(0f)
                        forwardKickAnim.animateTo(20f, tween(70, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)))
                        forwardKickAnim.animateTo(0f, spring(dampingRatio = 0.48f, stiffness = 460f))
                    }
                }
                onSeekForward()
            },
        ) {
            Icon(
                imageVector = Icons.Rounded.Forward30,
                contentDescription = null,
                tint = Color.White.copy(alpha = if (!controlsLocked) 0.94f else 0.36f),
                modifier = Modifier
                    .size(26.dp)
                    .graphicsLayer { rotationZ = forwardKickAnim.value },
            )
        }

        // [4] Next Episode
        val nextShiftX = ((4.8f * w4 * (if (field.pushSign[4] > 0f) 1f else -0.65f)) -
            (2.2f * holdPlay) + (1.8f * holdNext) +
            (bs4 * 1.4f * bw4) + (0.8f * bHoldQueue) - (0.6f * bHoldPill)) * motionScale
        val nextShiftY = (-1.9f * bw4 + 1.0f * bHoldQueue + 0.5f * bHoldPill) * motionScale
        val nextScaleX = if (isNextPressed && motionScale > 0f) 0.86f else 1f + (0.18f * w4 + 0.06f * bw4) * motionScale
        val nextScaleY = if (isNextPressed && motionScale > 0f) 0.86f else 1f + (-0.13f * w4 - 0.04f * bw4) * motionScale
        val nextRot = ((field.pushSign[4] * 4.5f * w4 + bs4 * 2.2f * bw4) * if (isNextPressed) 0f else 1f) * motionScale

        PodcastFrostedDroplet(
            size = 38.dp,
            enabled = nextEnabled,
            accentColor = accentColor,
            hazeState = hazeState,
            contentDescription = stringResource(Res.string.widget_next),
            interactionSource = nextInteraction,
            motionModifier = Modifier.graphicsLayer {
                translationX = nextShiftX.dp.toPx()
                translationY = nextShiftY.dp.toPx()
                scaleX = nextScaleX
                scaleY = nextScaleY
                rotationZ = nextRot
            },
            onClick = {
                haptics.play(Haptic.SkipNext)
                if (motionEnabled) field.triggerWave(origin = 4, strength = 0.95f, directionalSign = -1f)
                onNext()
            },
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_player_next),
                contentDescription = null,
                tint = Color.White.copy(alpha = if (nextEnabled) 0.88f else 0.34f),
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

@Composable
private fun PodcastActionRow(
    song: Song,
    isLoading: Boolean,
    isVideoPlayback: Boolean,
    playbackSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    queueOpen: Boolean,
    motionEnabled: Boolean,
    onOpenPipeline: () -> Unit,
    onOpenOutput: () -> Unit,
    onToggleQueue: () -> Unit,
    palette: MeshPalette,
    accents: ChordPlayLiftedAccents,
    hazeState: HazeState,
) {
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val reduceDynamicBlur by PlayerSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val dismissState = LocalPodcastSpeedDismiss.current
    var localSpeedOpen by remember { mutableStateOf(false) }

    val speedPickerOpen = dismissState?.isOpen ?: localSpeedOpen
    val setSpeedPickerOpen: (Boolean) -> Unit = { open ->
        if (dismissState != null) {
            dismissState.isOpen = open
        } else {
            localSpeedOpen = open
        }
    }
    DisposableEffect(dismissState) {
        onDispose {
            dismissState?.isOpen = false
        }
    }

    val field = remember(scope) { ActionRowFieldState(scope) { !motionEnabled } }
    val deckCoupling = LocalDeckPhysicsCoupling.current

    val speedInteraction = remember { MutableInteractionSource() }
    val isSpeedPressed by speedInteraction.collectIsPressedAsState()
    val pillLeftInteraction = remember { MutableInteractionSource() }
    val isPillLeftPressed by pillLeftInteraction.collectIsPressedAsState()
    val pillRightInteraction = remember { MutableInteractionSource() }
    val isPillRightPressed by pillRightInteraction.collectIsPressedAsState()
    val queueInteraction = remember { MutableInteractionSource() }
    val isQueuePressed by queueInteraction.collectIsPressedAsState()

    val anyPillPressed = isPillLeftPressed || isPillRightPressed
    val motionScale = if (motionEnabled) 1f else 0f

    LaunchedEffect(deckCoupling, isSpeedPressed, anyPillPressed, isQueuePressed, motionScale) {
        deckCoupling?.let {
            it.isLyricsPressed = isSpeedPressed && motionScale > 0f
            it.isBottomPillPressed = anyPillPressed && motionScale > 0f
            it.isQueuePressed = isQueuePressed && motionScale > 0f
        }
    }
    DisposableEffect(deckCoupling) {
        onDispose {
            deckCoupling?.let {
                it.isLyricsPressed = false
                it.isBottomPillPressed = false
                it.isQueuePressed = false
            }
        }
    }

    val holdSpring = spring<Float>(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium)
    val prevOrbHold by animateFloatAsState(if (deckCoupling?.isPrevPressed == true && motionScale > 0f) 1f else 0f, holdSpring, label = "PodPrevOrbHold")
    val playOrbHold by animateFloatAsState(if (deckCoupling?.isPlayPressed == true && motionScale > 0f) 1f else 0f, holdSpring, label = "PodPlayOrbHold")
    val nextOrbHold by animateFloatAsState(if (deckCoupling?.isNextPressed == true && motionScale > 0f) 1f else 0f, holdSpring, label = "PodNextOrbHold")

    val upperWave = (deckCoupling?.upperImpulse?.value ?: 0f) * motionScale
    val upperOrigin = deckCoupling?.upperOrigin ?: 2
    val upperDir = deckCoupling?.upperDirection ?: 0f
    val playWave = if (upperOrigin == 2) upperWave else 0f
    val prevWave = if (upperOrigin == 1) upperWave else 0f
    val nextWave = if (upperOrigin == 3) upperWave else 0f

    val holdSpeed by animateFloatAsState(if (isSpeedPressed && motionScale > 0f) 1f else 0f, holdSpring, label = "PodHoldSpeed")
    val holdPill by animateFloatAsState(if (anyPillPressed && motionScale > 0f) 1f else 0f, holdSpring, label = "PodHoldPill")
    val holdQueue by animateFloatAsState(if (isQueuePressed && motionScale > 0f) 1f else 0f, holdSpring, label = "PodHoldQueue")

    val queueLiftAnim = remember { Animatable(0f) }
    val queueTiltAnim = remember { Animatable(0f) }

    val speedLabel = remember(playbackSpeed) { formatSpeedLabel(playbackSpeed) }
    val accentColor = accents.primary
    val highlightAccent = accents.highlight

    val liquidGlassPill = PlayerPlatform.host.playerControlGlassModifier(
        shape = CircleShape,
        accentColor = accentColor,
        showBorder = false,
    )
    val hazeMod = if (!reduceDynamicBlur) {
        Modifier.optimizedHazeEffect(state = hazeState, style = HazeMaterials.ultraThin())
    } else {
        Modifier
    }
    val pillSurface = if (liquidGlassPill != null) {
        Modifier
            .clip(CircleShape)
            .then(hazeMod)
            .then(liquidGlassPill)
            .background(accentColor.copy(alpha = 0.08f))
    } else {
        Modifier
            .clip(CircleShape)
            .then(if (!reduceDynamicBlur) hazeMod else Modifier.background(Color.Black.copy(alpha = 0.28f)))
            .background(accentColor.copy(alpha = 0.13f))
            .background(
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.04f), Color.Transparent),
                ),
            )
    }

    AnimatedContent(
        targetState = speedPickerOpen,
        transitionSpec = {
            if (!motionEnabled) {
                fadeIn(snap()) togetherWith fadeOut(snap())
            } else if (targetState) {
                (fadeIn(tween(220)) + slideInHorizontally(tween(260)) { -it / 4 } + scaleIn(initialScale = 0.94f)) togetherWith
                    (fadeOut(tween(150)) + slideOutHorizontally(tween(200)) { it / 5 })
            } else {
                (fadeIn(tween(220)) + slideInHorizontally(tween(240)) { -it / 5 }) togetherWith
                    (fadeOut(tween(150)) + slideOutHorizontally(tween(200)) { -it / 4 } + scaleOut(targetScale = 0.94f))
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = if (!motionEnabled) snap() else spring(dampingRatio = 0.82f, stiffness = 460f),
            ),
        label = "podcastSpeedMorph",
    ) { expanded ->
        if (expanded) {
            PodcastSpeedStrip(
                playbackSpeed = playbackSpeed,
                motionEnabled = motionEnabled,
                accentColor = accentColor,
                highlightAccent = highlightAccent,
                pillSurface = pillSurface,
                onSelectSpeed = { preset ->
                    onSelectSpeed(preset)
                    setSpeedPickerOpen(false)
                },
                onDragDismiss = { setSpeedPickerOpen(false) },
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        dismissState?.barBounds = dismissState?.rootCoordinates
                            ?.takeIf { it.isAttached }
                            ?.localBoundingBoxOf(coords, clipBounds = false)
                            ?: coords.boundsInRoot()
                    },
            )
        } else {
            val w0 = field.impulse[0].value
            val w1 = field.impulse[1].value
            val w2 = field.impulse[2].value

            val speedShiftX = ((if (field.pushSign[0] < 0f) -3.8f * w0 else 2.6f * w0) +
                (1.4f * holdSpeed) - (2.4f * holdPill) + (0.8f * holdQueue) -
                (1.4f * playWave) - (1.8f * prevWave) + (0.7f * nextWave) +
                (0.9f * playOrbHold) + (0.9f * prevOrbHold)) * motionScale
            val speedShiftY = (1.6f * playWave + 1.1f * prevWave + 0.5f * nextWave -
                0.8f * playOrbHold - 0.7f * prevOrbHold) * motionScale
            val speedScaleX = if (isSpeedPressed && motionScale > 0f) 0.87f else 1f + (0.11f * w0 + 0.035f * playWave + 0.04f * prevWave) * motionScale
            val speedScaleY = if (isSpeedPressed && motionScale > 0f) 0.87f else 1f + (-0.08f * w0 - 0.030f * playWave - 0.03f * prevWave) * motionScale
            val speedRotZ = (field.pushSign[0] * 3.8f * w0 - 2.4f * playWave - 2.2f * prevWave) * motionScale

            val pillShiftX = ((field.pushSign[1] * 3.2f * w1) -
                (2.2f * holdSpeed) + (2.2f * holdQueue) -
                (0.9f * isPillLeftPressed.compareTo(false)) +
                (0.9f * isPillRightPressed.compareTo(false)) -
                (1.6f * prevOrbHold) + (1.6f * nextOrbHold) +
                (upperDir * 2.2f * (prevWave + nextWave))) * motionScale
            val pillShiftY = (-2.6f * playOrbHold - 1.5f * prevOrbHold - 1.5f * nextOrbHold +
                4.0f * playWave + 2.6f * (prevWave + nextWave)) * motionScale
            val pillScaleX = if (anyPillPressed && motionScale > 0f) {
                0.965f
            } else {
                1f + (0.040f * w1 + 0.055f * playWave + 0.032f * (prevWave + nextWave) -
                    0.022f * playOrbHold - 0.012f * (prevOrbHold + nextOrbHold)) * motionScale
            }
            val pillScaleY = if (anyPillPressed && motionScale > 0f) {
                0.965f
            } else {
                1f + (-0.024f * w1 - 0.085f * playWave - 0.050f * (prevWave + nextWave) +
                    0.044f * playOrbHold + 0.024f * (prevOrbHold + nextOrbHold)) * motionScale
            }
            val pillRotZ = (field.pushSign[1] * 1.2f * w1 +
                (-1.0f * holdSpeed + 1.0f * holdQueue) +
                (-1.1f * prevOrbHold + 1.1f * nextOrbHold) +
                (upperDir * 1.5f * (prevWave + nextWave))) * motionScale
            val pillFocalBias = ((-holdSpeed + holdQueue -
                0.55f * prevOrbHold + 0.55f * nextOrbHold +
                (upperDir * 0.65f * (prevWave + nextWave)) +
                if (field.pushSign[1] != 0f) field.pushSign[1] * 0.65f * w1 else 0f) * motionScale)
                .coerceIn(-1f, 1f)
            val pillGlowBoost = ((w1 + 0.85f * playWave + 0.65f * (prevWave + nextWave) +
                0.55f * playOrbHold + 0.40f * (prevOrbHold + nextOrbHold)) * motionScale).coerceIn(0f, 1.35f)

            val queueShiftX = ((if (field.pushSign[2] > 0f) 3.8f * w2 else -2.6f * w2) -
                (0.8f * holdSpeed) + (2.4f * holdPill) - (1.4f * holdQueue) +
                (1.4f * playWave) + (1.8f * nextWave) - (0.7f * prevWave) -
                (0.9f * playOrbHold) - (0.9f * nextOrbHold)) * motionScale
            val queueShiftY = (1.6f * playWave + 1.1f * nextWave + 0.5f * prevWave -
                0.8f * playOrbHold - 0.7f * nextOrbHold) * motionScale
            val queueScaleX = if (isQueuePressed && motionScale > 0f) 0.87f else 1f + (0.11f * w2 + 0.035f * playWave + 0.04f * nextWave) * motionScale
            val queueScaleY = if (isQueuePressed && motionScale > 0f) 0.87f else 1f + (-0.08f * w2 - 0.030f * playWave - 0.03f * nextWave) * motionScale
            val queueRotZ = (field.pushSign[2] * 3.8f * w2 + 2.4f * playWave + 2.2f * nextWave) * motionScale

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val speedWidth = 52.dp
                val queueWidth = 48.dp
                val minGap = 10.dp
                val pillWidth = (maxWidth - speedWidth - queueWidth - minGap * 2)
                    .coerceIn(156.dp, PIPELINE_PILL_WIDTH)
                val widestRow = speedWidth + queueWidth + pillWidth + minGap * 2
                val edgeInset = ((maxWidth - widestRow) / 2).coerceAtLeast(0.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = edgeInset),
                    horizontalArrangement = Arrangement.spacedBy(minGap, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Left: Fixed-width 52dp Morphing Speed Pill so 1.25x / 1.75x never collides with neighbors
                    Box(
                        modifier = Modifier
                            .width(speedWidth)
                            .height(44.dp)
                            .graphicsLayer {
                                translationX = speedShiftX.dp.toPx()
                                translationY = speedShiftY.dp.toPx()
                                scaleX = speedScaleX
                                scaleY = speedScaleY
                                rotationZ = speedRotZ
                            }
                            .then(pillSurface)
                            .clickable(
                                interactionSource = speedInteraction,
                                indication = null,
                            ) {
                                haptics.play(Haptic.Expand)
                                if (motionEnabled) {
                                    field.triggerWave(origin = 0, strength = 0.90f, directionalSign = 1f)
                                    deckCoupling?.triggerBottomAction(origin = 0, strength = 0.85f)
                                }
                                setSpeedPickerOpen(true)
                            }
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = speedLabel,
                            maxLines = 1,
                            softWrap = false,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = if (abs(playbackSpeed - 1.0f) > 0.05f) highlightAccent else Color.White.copy(alpha = 0.90f),
                        )
                    }

                    // Center: Quality & Audio Output Glass Pill (responsive 156..186dp so 10dp spacing holds)
                    ChordPlayPipelineBottomPill(
                        song = song,
                        isLoading = isLoading,
                        onOpenPipeline = {
                            if (motionEnabled) {
                                field.triggerWave(origin = 1, strength = 0.85f, directionalSign = -1f)
                                deckCoupling?.triggerBottomAction(origin = 1, strength = 0.92f)
                            }
                            onOpenPipeline()
                        },
                        onOpenOutput = {
                            if (motionEnabled) {
                                field.triggerWave(origin = 1, strength = 0.85f, directionalSign = 1f)
                                deckCoupling?.triggerBottomAction(origin = 1, strength = 0.92f)
                            }
                            onOpenOutput()
                        },
                        palette = palette,
                        isVideoPlayback = isVideoPlayback,
                        pillWidth = pillWidth,
                        leftInteractionSource = pillLeftInteraction,
                        rightInteractionSource = pillRightInteraction,
                        focalBias = pillFocalBias,
                        highlightBoost = pillGlowBoost,
                        modifier = Modifier.graphicsLayer {
                            translationX = pillShiftX.dp.toPx()
                            translationY = pillShiftY.dp.toPx()
                            scaleX = pillScaleX
                            scaleY = pillScaleY
                            rotationZ = pillRotZ
                        },
                    )

                    // Right: Queue / Chapters droplet
                    PodcastFrostedDroplet(
                        size = 40.dp,
                        enabled = true,
                        highlighted = queueOpen,
                        accentColor = accentColor,
                        hazeState = hazeState,
                        contentDescription = stringResource(Res.string.up_next),
                        interactionSource = queueInteraction,
                        motionModifier = Modifier.graphicsLayer {
                            translationX = queueShiftX.dp.toPx()
                            translationY = queueShiftY.dp.toPx()
                            scaleX = queueScaleX
                            scaleY = queueScaleY
                            rotationZ = queueRotZ
                        },
                        onClick = {
                            haptics.play(if (queueOpen) Haptic.Tap else Haptic.Expand)
                            if (motionEnabled) {
                                field.triggerWave(origin = 2, strength = 0.95f, directionalSign = -1f)
                                deckCoupling?.triggerBottomAction(origin = 2, strength = 0.90f)
                                scope.launch {
                                    queueTiltAnim.stop()
                                    queueTiltAnim.snapTo(0f)
                                    queueTiltAnim.animateTo(10f, tween(60, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)))
                                    queueTiltAnim.animateTo(0f, spring(dampingRatio = 0.66f, stiffness = 560f))
                                }
                                scope.launch {
                                    queueLiftAnim.stop()
                                    queueLiftAnim.snapTo(0f)
                                    queueLiftAnim.animateTo(-3.2f, tween(60, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)))
                                    queueLiftAnim.animateTo(0f, spring(dampingRatio = 0.64f, stiffness = 540f))
                                }
                            }
                            onToggleQueue()
                        },
                    ) {
                        Icon(
                            imageVector = BitChordIcons.Queue,
                            contentDescription = null,
                            tint = if (queueOpen) highlightAccent else Color.White.copy(alpha = 0.90f),
                            modifier = Modifier
                                .size(20.dp)
                                .graphicsLayer {
                                    translationY = queueLiftAnim.value.dp.toPx()
                                    rotationZ = queueTiltAnim.value
                                },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun PodcastSpeedStrip(
    playbackSpeed: Float,
    motionEnabled: Boolean,
    accentColor: Color,
    highlightAccent: Color,
    pillSurface: Modifier,
    onSelectSpeed: (Float) -> Unit,
    onDragDismiss: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    Row(
        modifier = modifier
            .height(44.dp)
            .elasticMenuTouch(enabled = motionEnabled)
            .then(pillSurface)
            .pointerInput(playbackSpeed) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var moved = false
                    val width = size.width.toFloat().coerceAtLeast(1f)
                    fun pickAt(x: Float) {
                        val idx = ((x / width) * SPOKEN_SPEED_PRESETS.size)
                            .toInt()
                            .coerceIn(0, SPOKEN_SPEED_PRESETS.lastIndex)
                        val chosen = SPOKEN_SPEED_PRESETS[idx]
                        if (abs(chosen - playbackSpeed) >= 0.05f) {
                            haptics.play(Haptic.Tick)
                            onSelectSpeed(chosen)
                        }
                    }
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (!change.pressed) {
                            if (moved) {
                                change.consume()
                                onDragDismiss()
                            }
                            break
                        }
                        if (change.positionChanged() &&
                            abs(change.position.x - down.position.x) > viewConfiguration.touchSlop
                        ) {
                            moved = true
                            change.consume()
                            pickAt(change.position.x)
                        }
                    }
                }
            }
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        SPOKEN_SPEED_PRESETS.forEach { preset ->
            val selected = abs(preset - playbackSpeed) < 0.05f
            val chipBg by animateColorAsState(
                targetValue = if (selected) accentColor.copy(alpha = 0.34f) else Color.Transparent,
                animationSpec = if (!motionEnabled) snap() else tween(180),
                label = "speedChipBg",
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(CircleShape)
                    .background(chipBg)
                    .clickable {
                        haptics.play(Haptic.Select)
                        onSelectSpeed(preset)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = formatSpeedLabel(preset),
                    maxLines = 1,
                    softWrap = false,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        fontFeatureSettings = "tnum",
                    ),
                    color = if (selected) highlightAccent else Color.White.copy(alpha = 0.84f),
                )
            }
        }
    }
}

internal fun formatSpeedLabel(speed: Float): String {
    val rounded = (speed * 100f).toInt()
    return when (rounded) {
        100 -> "1×"
        150 -> "1.5×"
        200 -> "2×"
        else -> "${speed}×".replace(".0×", "×")
    }
}

@Composable
private fun PodcastFrostedDroplet(
    size: Dp,
    enabled: Boolean,
    accentColor: Color,
    hazeState: HazeState,
    contentDescription: String,
    highlighted: Boolean = false,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    motionModifier: Modifier = Modifier,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val reduceDynamicBlur by PlayerSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val liquid = PlayerPlatform.host.playerControlGlassModifier(
        shape = CircleShape,
        accentColor = if (highlighted) accentColor else null,
        showBorder = false,
    )
    val surface = if (liquid != null) {
        Modifier
            .clip(CircleShape)
            .then(if (!reduceDynamicBlur) Modifier.optimizedHazeEffect(hazeState, HazeMaterials.ultraThin()) else Modifier)
            .then(liquid)
    } else {
        Modifier
            .clip(CircleShape)
            .then(
                if (!reduceDynamicBlur) {
                    Modifier.optimizedHazeEffect(hazeState, HazeMaterials.ultraThin())
                } else {
                    Modifier.background(Color.Black.copy(alpha = 0.24f))
                },
            )
            .background(if (highlighted) accentColor.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.10f))
    }

    Box(
        modifier = Modifier
            .size(48.dp)
            .then(motionModifier)
            .semantics { this.contentDescription = contentDescription }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .then(surface),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}

internal fun formatSpokenTime(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = ms / 1000L
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) {
        String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.ROOT, "%d:%02d", m, s)
    }
}
