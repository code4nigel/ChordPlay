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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.basicMarquee
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.model.Song
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.audio_output
import com.music.bitchord.sharedui.resources.ic_player_next
import com.music.bitchord.sharedui.resources.ic_player_pause
import com.music.bitchord.sharedui.resources.ic_player_play
import com.music.bitchord.sharedui.resources.ic_player_previous
import com.music.bitchord.sharedui.resources.pause
import com.music.bitchord.sharedui.resources.play
import com.music.bitchord.sharedui.resources.up_next
import com.music.bitchord.sharedui.resources.widget_next
import com.music.bitchord.sharedui.resources.widget_previous
import com.music.bitchord.ui.components.optimizedHazeEffect
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.icons.BitChordIcons
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.materials.HazeMaterials
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import java.util.Locale
import kotlin.math.roundToLong

private val SPOKEN_SPEED_PRESETS = listOf(0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)

/**
 * Calm, relaxed player deck tailored for podcasts and audiobooks:
 * - Thumb-less rounded capsule scrubber with tabular hours/minutes timestamps (no kinetic wave).
 * - Composed Play/Pause orb flanked by -10s / +30s skip droplets and outer prev/next chapter/episode controls.
 * - Speed selector pill, borderless glass Earbuds output pill (with Liquid Glass variant), and Queue droplet.
 */
@Composable
internal fun PodcastPlayerDeck(
    song: Song,
    isPlaying: Boolean,
    isLoading: Boolean,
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
    onOpenOutput: () -> Unit,
    onToggleQueue: () -> Unit,
    palette: MeshPalette,
    hazeState: HazeState,
    controlSpread: Dp,
) {
    val playbackSpeed by PlayerPlatform.host.playbackSpeed.collectAsStateWithLifecycle()
    val accents = rememberLiftedArtworkAccents(palette)

    Column(
        modifier = Modifier
            .widthIn(max = PLAYER_MAX_WIDTH)
            .fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(6.dp))
        PodcastScrubber(
            shown = shown,
            durationMs = durationMs,
            isAudiobook = song.isAudiobook,
            accentColor = accents.primary,
            highlightAccent = accents.highlight,
            onScrub = onScrub,
            onScrubFinished = onScrubFinished,
        )

        Spacer(Modifier.height(14.dp + (controlSpread * 0.2f)))

        PodcastTransportDeck(
            isPlaying = isPlaying,
            isLoading = isLoading,
            controlsLocked = controlsLocked,
            previousEnabled = !controlsLocked && (hasPrevious || pastRestartPoint),
            nextEnabled = !controlsLocked && hasNext,
            onSeekBack = { if (!controlsLocked) onSeekBy(-10_000L) },
            onSeekForward = { if (!controlsLocked) onSeekBy(30_000L) },
            onPrevious = onPrevious,
            onPlayPause = onPlayPause,
            onNext = onNext,
            accentColor = accents.primary,
            highlightAccent = accents.highlight,
            hazeState = hazeState,
        )

        Spacer(Modifier.height(14.dp + (controlSpread * 0.25f)))

        PodcastActionRow(
            playbackSpeed = playbackSpeed,
            onSelectSpeed = { speed -> PlayerPlatform.host.setPlaybackSpeed(speed) },
            queueOpen = queueOpen,
            onOpenOutput = onOpenOutput,
            onToggleQueue = onToggleQueue,
            accentColor = accents.primary,
            highlightAccent = accents.highlight,
            hazeState = hazeState,
        )

        Spacer(Modifier.height(18.dp))
    }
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
) {
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()
    var dragging by remember { mutableStateOf(false) }

    val trackHeight by animateDpAsState(
        targetValue = if (dragging) 9.dp else 5.dp,
        animationSpec = if (reduceAnimation) snap() else spring(dampingRatio = 0.78f, stiffness = 480f),
        label = "podcastTrackHeight",
    )
    val latestOnScrub by rememberUpdatedState(onScrub)
    val latestOnFinished by rememberUpdatedState(onScrubFinished)

    val fillStart = Color.White.copy(alpha = 0.88f)
    val fillEnd = lerp(Color.White.copy(alpha = 0.92f), highlightAccent, 0.36f)
    val trackBg = Color.White.copy(alpha = 0.16f)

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
                    .height(trackHeight),
            ) {
                val frac = shown().coerceIn(0f, 1f)
                val h = size.height
                val r = CornerRadius(h / 2f, h / 2f)
                drawRoundRect(
                    color = trackBg,
                    topLeft = Offset.Zero,
                    size = size,
                    cornerRadius = r,
                )
                val activeW = (size.width * frac).coerceAtLeast(if (frac > 0f) h else 0f)
                if (activeW > 0f) {
                    if (dragging) {
                        drawRoundRect(
                            color = accentColor.copy(alpha = 0.28f),
                            topLeft = Offset(0f, -2.dp.toPx()),
                            size = Size(activeW, h + 4.dp.toPx()),
                            cornerRadius = CornerRadius((h + 4.dp.toPx()) / 2f, (h + 4.dp.toPx()) / 2f),
                        )
                    }
                    drawRoundRect(
                        brush = Brush.horizontalGradient(listOf(fillStart, fillEnd), endX = activeW.coerceAtLeast(1f)),
                        topLeft = Offset.Zero,
                        size = Size(activeW, h),
                        cornerRadius = r,
                    )
                }
            }
        }

        val currentFraction = shown().coerceIn(0f, 1f)
        val total = durationMs.coerceAtLeast(0L)
        val elapsedMs = (total * currentFraction).roundToLong()
        val remainingMs = (total - elapsedMs).coerceAtLeast(0L)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = formatSpokenTime(elapsedMs),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFeatureSettings = "tnum",
                    fontSize = 11.sp,
                ),
                color = Color.White.copy(alpha = 0.72f),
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
                    color = Color.White.copy(alpha = 0.72f),
                )
            }
            Text(
                text = if (total > 0L) "-${formatSpokenTime(remainingMs)}" else "0:00",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFeatureSettings = "tnum",
                    fontSize = 11.sp,
                ),
                color = Color.White.copy(alpha = 0.72f),
            )
        }
    }
}

@Composable
private fun PodcastTransportDeck(
    isPlaying: Boolean,
    isLoading: Boolean,
    controlsLocked: Boolean,
    previousEnabled: Boolean,
    nextEnabled: Boolean,
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    accentColor: Color,
    highlightAccent: Color,
    hazeState: HazeState,
) {
    val haptics = rememberHaptics()
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val reduceDynamicBlur by PlayerSettings.reduceDynamicBlur.collectAsStateWithLifecycle()

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PodcastFrostedDroplet(
            size = 38.dp,
            enabled = previousEnabled,
            accentColor = accentColor,
            hazeState = hazeState,
            contentDescription = stringResource(Res.string.widget_previous),
            onClick = {
                haptics.play(Haptic.Tap)
                onPrevious()
            },
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_player_previous),
                contentDescription = null,
                tint = Color.White.copy(alpha = if (previousEnabled) 0.86f else 0.34f),
                modifier = Modifier.size(19.dp),
            )
        }

        PodcastFrostedDroplet(
            size = 48.dp,
            enabled = !controlsLocked,
            accentColor = accentColor,
            hazeState = hazeState,
            contentDescription = "Rewind 10 seconds",
            onClick = {
                haptics.play(Haptic.Tap)
                onSeekBack()
            },
        ) {
            Icon(
                imageVector = Icons.Rounded.Replay10,
                contentDescription = null,
                tint = Color.White.copy(alpha = if (!controlsLocked) 0.94f else 0.36f),
                modifier = Modifier.size(26.dp),
            )
        }

        val orbInteraction = remember { MutableInteractionSource() }
        val orbPressed by orbInteraction.collectIsPressedAsState()
        val orbScale by animateFloatAsState(
            targetValue = if (orbPressed && !reduceAnimation) 0.93f else 1f,
            animationSpec = if (reduceAnimation) snap() else spring(dampingRatio = 0.72f, stiffness = 620f),
            label = "podcastOrbScale",
        )
        val orbBg by animateColorAsState(
            targetValue = lerp(accentColor.copy(alpha = 0.24f), Color.White.copy(alpha = 0.20f), 0.4f),
            animationSpec = tween(260),
            label = "podcastOrbBg",
        )
        val liquidGlass = PlayerPlatform.host.playerControlGlassModifier(
            shape = CircleShape,
            accentColor = highlightAccent,
            showBorder = false,
        )
        val orbSurface = if (liquidGlass != null) {
            Modifier
                .clip(CircleShape)
                .then(
                    if (!reduceDynamicBlur) Modifier.optimizedHazeEffect(hazeState, HazeMaterials.ultraThin()) else Modifier,
                )
                .then(liquidGlass)
        } else {
            Modifier
                .clip(CircleShape)
                .then(
                    if (!reduceDynamicBlur) Modifier.optimizedHazeEffect(hazeState, HazeMaterials.ultraThin()) else Modifier,
                )
                .background(Color.Black.copy(alpha = 0.20f))
                .background(orbBg)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.22f),
                            Color.Transparent,
                        ),
                    ),
                )
        }

        val playLabel = stringResource(if (isPlaying) Res.string.pause else Res.string.play)
        Box(
            modifier = Modifier
                .size(76.dp)
                .graphicsLayer {
                    scaleX = orbScale
                    scaleY = orbScale
                },
            contentAlignment = Alignment.Center,
        ) {
            // Soft radial artwork halo
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accentColor.copy(alpha = 0.26f), Color.Transparent),
                    ),
                )
            }
            Box(
                modifier = Modifier
                    .size(66.dp)
                    .then(orbSurface)
                    .semantics { contentDescription = playLabel }
                    .clickable(
                        interactionSource = orbInteraction,
                        indication = null,
                        enabled = !controlsLocked,
                    ) {
                        haptics.play(Haptic.Tap)
                        onPlayPause()
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.4.dp,
                        modifier = Modifier.size(26.dp),
                    )
                } else {
                    Icon(
                        painter = painterResource(if (isPlaying) Res.drawable.ic_player_pause else Res.drawable.ic_player_play),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }
        }

        PodcastFrostedDroplet(
            size = 48.dp,
            enabled = !controlsLocked,
            accentColor = accentColor,
            hazeState = hazeState,
            contentDescription = "Forward 30 seconds",
            onClick = {
                haptics.play(Haptic.Tap)
                onSeekForward()
            },
        ) {
            Icon(
                imageVector = Icons.Rounded.Forward30,
                contentDescription = null,
                tint = Color.White.copy(alpha = if (!controlsLocked) 0.94f else 0.36f),
                modifier = Modifier.size(26.dp),
            )
        }

        PodcastFrostedDroplet(
            size = 38.dp,
            enabled = nextEnabled,
            accentColor = accentColor,
            hazeState = hazeState,
            contentDescription = stringResource(Res.string.widget_next),
            onClick = {
                haptics.play(Haptic.Tap)
                onNext()
            },
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_player_next),
                contentDescription = null,
                tint = Color.White.copy(alpha = if (nextEnabled) 0.86f else 0.34f),
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

@Composable
private fun PodcastActionRow(
    playbackSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    queueOpen: Boolean,
    onOpenOutput: () -> Unit,
    onToggleQueue: () -> Unit,
    accentColor: Color,
    highlightAccent: Color,
    hazeState: HazeState,
) {
    val haptics = rememberHaptics()
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val reduceDynamicBlur by PlayerSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val outputName = rememberAudioOutputName(accountName = null)
    var speedPickerOpen by remember { mutableStateOf(false) }

    val speedLabel = remember(playbackSpeed) { formatSpeedLabel(playbackSpeed) }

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
            if (reduceAnimation) {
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
                animationSpec = if (reduceAnimation) snap() else spring(dampingRatio = 0.82f, stiffness = 460f),
            ),
        label = "podcastSpeedMorph",
    ) { expanded ->
        if (expanded) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .then(pillSurface)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var moved = false
                            val width = size.width.toFloat().coerceAtLeast(1f)
                            fun pickAt(x: Float) {
                                val idx = ((x / width) * SPOKEN_SPEED_PRESETS.size)
                                    .toInt()
                                    .coerceIn(0, SPOKEN_SPEED_PRESETS.lastIndex)
                                val chosen = SPOKEN_SPEED_PRESETS[idx]
                                if (kotlin.math.abs(chosen - playbackSpeed) >= 0.05f) {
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
                                        speedPickerOpen = false
                                    }
                                    break
                                }
                                if (change.positionChanged() &&
                                    kotlin.math.abs(change.position.x - down.position.x) > viewConfiguration.touchSlop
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
                    val selected = kotlin.math.abs(preset - playbackSpeed) < 0.05f
                    val chipBg by animateColorAsState(
                        targetValue = if (selected) accentColor.copy(alpha = 0.34f) else Color.Transparent,
                        animationSpec = if (reduceAnimation) snap() else tween(180),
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
                                speedPickerOpen = false
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = formatSpeedLabel(preset),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                            ),
                            color = if (selected) highlightAccent else Color.White.copy(alpha = 0.84f),
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Left: Morphing Speed Pill
                Box(
                    modifier = Modifier
                        .height(44.dp)
                        .then(pillSurface)
                        .clickable {
                            haptics.play(Haptic.Expand)
                            speedPickerOpen = true
                        }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = speedLabel,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = if (kotlin.math.abs(playbackSpeed - 1.0f) > 0.05f) highlightAccent else Color.White.copy(alpha = 0.90f),
                    )
                }

                // Center: Audio Output Glass Pill (borderless glass + Liquid Glass variant + new Earbuds icon)
                Row(
                    modifier = Modifier
                        .widthIn(min = 148.dp, max = 210.dp)
                        .height(44.dp)
                        .then(pillSurface)
                        .clickable {
                            haptics.play(Haptic.Tap)
                            onOpenOutput()
                        }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = BitChordIcons.Earbuds,
                        contentDescription = stringResource(Res.string.audio_output),
                        tint = Color.White.copy(alpha = 0.92f),
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = outputName,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                        color = Color.White.copy(alpha = 0.90f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.basicMarquee(),
                    )
                }

                // Right: Queue / Chapters droplet
                PodcastFrostedDroplet(
                    size = 42.dp,
                    enabled = true,
                    highlighted = queueOpen,
                    accentColor = accentColor,
                    hazeState = hazeState,
                    contentDescription = stringResource(Res.string.up_next),
                    onClick = {
                        haptics.play(if (queueOpen) Haptic.Tap else Haptic.Expand)
                        onToggleQueue()
                    },
                ) {
                    Icon(
                        imageVector = BitChordIcons.Queue,
                        contentDescription = null,
                        tint = if (queueOpen) highlightAccent else Color.White.copy(alpha = 0.90f),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

private fun formatSpeedLabel(speed: Float): String {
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
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val reduceDynamicBlur by PlayerSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduceAnimation) 0.90f else 1f,
        animationSpec = if (reduceAnimation) snap() else spring(dampingRatio = 0.72f, stiffness = 620f),
        label = "dropletScale",
    )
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
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .semantics { this.contentDescription = contentDescription }
            .clickable(
                interactionSource = interaction,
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
