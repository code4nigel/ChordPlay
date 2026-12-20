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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.request.ImageRequest
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.isSpokenWord
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.theme.HideSystemBars
import com.music.bitchord.ui.components.optimizedHazeEffect
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.materials.HazeMaterials
import kotlinx.coroutines.delay
import kotlin.math.abs

/** How long the controls stay over a playing video untouched. */
private const val VIDEO_CONTROLS_IDLE_MS = 3_500L

/**
 * Shared 20% / 60% / 20% horizontal tap overlay for both Portrait and Fullscreen players:
 * - Double-tapping the outer left 20% skips -5s.
 * - Double-tapping the outer right 20% skips +5s.
 * - Tapping the center 60% fires [onSingleTap] immediately on release with zero double-tap lag.
 * - Single-tapping the outer 20% zones preserves [onSingleTap] once the double-tap window elapses.
 */
@Composable
internal fun HorizontalSeekZonesOverlay(
    canSeekBy: Boolean,
    onSeekBy: ((Long) -> Unit)?,
    onSingleTap: (() -> Unit)?,
    modifier: Modifier = Modifier,
    consumeSingleTap: Boolean = true,
    accentColor: Color = Color.White,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val haptics = rememberHaptics()
    var feedbackDir by remember { mutableIntStateOf(0) }
    var feedbackSeq by remember { mutableIntStateOf(0) }
    LaunchedEffect(feedbackSeq) {
        if (feedbackSeq > 0) {
            delay(650L)
            feedbackDir = 0
        }
    }
    val currentCanSeek by rememberUpdatedState(canSeekBy && onSeekBy != null)
    val currentOnSeekBy by rememberUpdatedState(onSeekBy)
    val currentOnSingleTap by rememberUpdatedState(onSingleTap)
    val currentConsumeSingleTap by rememberUpdatedState(consumeSingleTap)

    Box(
        modifier = modifier.pointerInput(canSeekBy, onSeekBy != null, onSingleTap != null, consumeSingleTap) {
            val touchSlop = viewConfiguration.touchSlop
            val doubleTapTimeoutMs = viewConfiguration.doubleTapTimeoutMillis
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val up = waitForUpOrCancellation() ?: return@awaitEachGesture
                if ((up.position - down.position).getDistance() > touchSlop) return@awaitEachGesture

                val width = size.width.toFloat().coerceAtLeast(1f)
                val ratio = up.position.x / width
                val isLeftEdge = ratio <= 0.20f
                val isRightEdge = ratio >= 0.80f

                if ((!isLeftEdge && !isRightEdge) || !currentCanSeek) {
                    if (currentConsumeSingleTap && currentOnSingleTap != null) {
                        up.consume()
                        currentOnSingleTap?.invoke()
                    }
                    return@awaitEachGesture
                }

                // Consume first edge release when single-tap handling is active so outer
                // Final-pass listeners don't treat tap 1 of a double-tap as an unhandled toggle.
                if (currentConsumeSingleTap) {
                    up.consume()
                }

                val secondDown = withTimeoutOrNull(doubleTapTimeoutMs) {
                    awaitFirstDown(requireUnconsumed = false)
                }
                val secondUp = if (secondDown != null) {
                    val release = waitForUpOrCancellation()
                    if (release != null && (release.position - secondDown.position).getDistance() <= touchSlop) release else null
                } else {
                    null
                }

                if (secondUp != null) {
                    val secondRatio = secondUp.position.x / width
                    val matchedLeft = isLeftEdge && secondRatio <= 0.20f
                    val matchedRight = isRightEdge && secondRatio >= 0.80f
                    if (matchedLeft || matchedRight) {
                        secondUp.consume()
                        haptics.play(Haptic.Tick)
                        currentOnSeekBy?.invoke(if (matchedLeft) -10_000L else 10_000L)
                        feedbackDir = if (matchedLeft) -1 else 1
                        feedbackSeq++
                    } else if (currentConsumeSingleTap && currentOnSingleTap != null) {
                        secondUp.consume()
                        currentOnSingleTap?.invoke()
                    }
                } else if (currentConsumeSingleTap && currentOnSingleTap != null) {
                    currentOnSingleTap?.invoke()
                }
            }
        },
    ) {
        content()
        AnimatedVisibility(
            visible = feedbackDir == -1,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(260)),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 16.dp),
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.56f))
                    .background(accentColor.copy(alpha = 0.20f))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Replay10,
                    contentDescription = "Skip back 10 seconds",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "-10s",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        AnimatedVisibility(
            visible = feedbackDir == 1,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(260)),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 16.dp),
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.56f))
                    .background(accentColor.copy(alpha = 0.20f))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "+10s",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Icon(
                    imageVector = Icons.Rounded.Forward10,
                    contentDescription = "Skip forward 10 seconds",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/**
 * A music video on a phone held sideways: the picture is the whole screen,
 * letterboxed in black, with the system bars away. A tap brings the controls
 * up over it — the title, the scrubber and the transport — and they stand
 * down again a few seconds after the last touch while it plays, as in every
 * video player. [onExitFullscreen] goes back to the ordinary landscape player.
 */
@Composable
internal fun FullscreenVideoPlayer(
    song: Song,
    isPlaying: Boolean,
    artRequest: ImageRequest,
    onRenderedChanged: (Boolean) -> Unit,
    rendered: Boolean,
    onExitFullscreen: () -> Unit,
    onOpenQuality: () -> Unit,
    scrubber: @Composable () -> Unit,
    transport: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    isLive: Boolean = song.isLive,
    isSeekable: Boolean = true,
    onSeekBy: ((Long) -> Unit)? = null,
    playbackSpeed: Float = 1f,
    onSelectSpeed: ((Float) -> Unit)? = null,
    accentColor: Color = Color.White,
    highlightAccent: Color = Color.White,
    motionEnabled: Boolean = true,
    hazeState: HazeState? = null,
) {
    HideSystemBars(true)
    var controlsShown by remember { mutableStateOf(true) }
    var speedPickerOpen by remember { mutableStateOf(false) }
    var speedStripCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var speedButtonCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var rootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    // Bumped by every touch on the controls, so the idle timer starts over.
    var touches by remember { mutableIntStateOf(0) }
    LaunchedEffect(controlsShown, isPlaying, touches, speedPickerOpen) {
        if (!controlsShown) {
            speedPickerOpen = false
        } else if (isPlaying && !speedPickerOpen) {
            delay(VIDEO_CONTROLS_IDLE_MS)
            controlsShown = false
        }
    }
    LaunchedEffect(song.videoId) {
        speedPickerOpen = false
    }

    HorizontalSeekZonesOverlay(
        canSeekBy = isSeekable && !isLive && onSeekBy != null,
        onSeekBy = onSeekBy,
        onSingleTap = {
            if (speedPickerOpen) {
                speedPickerOpen = false
                touches++
            } else {
                controlsShown = !controlsShown
            }
        },
        accentColor = accentColor,
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        // Black with a spinner until the picture's first frame lands.
        if (!rendered) VideoLoadingBackdrop(Modifier.fillMaxSize())
        MusicVideoSurface(
            videoId = song.videoId,
            fit = true,
            onRenderedChanged = onRenderedChanged,
            modifier = Modifier.fillMaxSize(),
        )

        AnimatedVisibility(
            visible = controlsShown,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(300)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.62f),
                            0.30f to Color.Transparent,
                            0.55f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.78f),
                        ),
                    )
                    .onGloballyPositioned { rootCoords = it }
                    // Any touch on the controls starts the idle timer over and dismisses the speed strip on outside tap.
                    .pointerInput(speedPickerOpen) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                touches++
                                if (speedPickerOpen) {
                                    val down = event.changes.firstOrNull { it.pressed && !it.previousPressed }
                                    if (down != null) {
                                        val root = rootCoords
                                        val inStrip = speedStripCoords?.takeIf { it.isAttached }?.let { c ->
                                            val box = root?.takeIf { it.isAttached }?.localBoundingBoxOf(c, false)
                                                ?: Rect(c.positionInRoot(), androidx.compose.ui.geometry.Size(c.size.width.toFloat(), c.size.height.toFloat()))
                                            box.contains(down.position)
                                        } ?: false
                                        val inToggle = speedButtonCoords?.takeIf { it.isAttached }?.let { c ->
                                            val box = root?.takeIf { it.isAttached }?.localBoundingBoxOf(c, false)
                                                ?: Rect(c.positionInRoot(), androidx.compose.ui.geometry.Size(c.size.width.toFloat(), c.size.height.toFloat()))
                                            box.contains(down.position)
                                        } ?: false
                                        if (!inStrip && !inToggle) {
                                            speedPickerOpen = false
                                        }
                                    }
                                }
                            }
                        }
                    }
                    .windowInsetsPadding(WindowInsets.displayCutout)
                    .padding(horizontal = 24.dp, vertical = 16.dp),
            ) {
                Row(
                    modifier = Modifier.align(Alignment.TopStart).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = song.title,
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                        Text(
                            text = song.artist,
                            color = Color.White.copy(alpha = 0.7f),
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    VideoCornerControls(
                        fullscreen = true,
                        onToggleFullscreen = onExitFullscreen,
                        onOpenQuality = onOpenQuality,
                        onEnterPip = { PlayerPlatform.host.enterPip() },
                        pipSupported = PlayerPlatform.host.pipSupported,
                        showFullBleedToggle = false,
                        showSpeedButton = song.isSpokenWord && onSelectSpeed != null,
                        playbackSpeed = playbackSpeed,
                        speedPickerOpen = speedPickerOpen,
                        onToggleSpeedPicker = { speedPickerOpen = !speedPickerOpen },
                        highlightAccent = highlightAccent,
                        onSpeedButtonPositioned = { speedButtonCoords = it },
                        hazeState = hazeState,
                    )
                }

                // Expandable frosted horizontal speed strip under the top-right capsule (podcasts & audiobooks)
                AnimatedVisibility(
                    visible = speedPickerOpen && song.isSpokenWord && onSelectSpeed != null,
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(150)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 42.dp)
                        .widthIn(max = 320.dp),
                ) {
                    val pillSurface = Modifier.videoDockGlassPill(hazeState = hazeState, accentColor = accentColor)
                    PodcastSpeedStrip(
                        playbackSpeed = playbackSpeed,
                        motionEnabled = motionEnabled,
                        accentColor = accentColor,
                        highlightAccent = highlightAccent,
                        pillSurface = pillSurface,
                        onSelectSpeed = { preset ->
                            onSelectSpeed?.invoke(preset)
                            speedPickerOpen = false
                            touches++
                        },
                        onDragDismiss = {
                            speedPickerOpen = false
                            touches++
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { speedStripCoords = it },
                    )
                }

                Box(
                    Modifier
                        .align(Alignment.Center)
                        .widthIn(max = 520.dp),
                ) {
                    transport()
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    scrubber()
                }
            }
        }
    }
}

/**
 * What stands in for a music video until its first frame lands: black, with a
 * spinner, rather than the still artwork. Shared by the portrait card and the
 * fullscreen landscape player.
 */
@Composable
internal fun VideoLoadingBackdrop(modifier: Modifier = Modifier) {
    Box(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            color = Color.White,
            strokeWidth = 3.dp,
            modifier = Modifier.size(36.dp),
        )
    }
}

/**
 * Frosted glass capsule dock combining Video Quality selector, Aspect Ratio Fit/Fill toggle,
 * Edge-to-Edge full-bleed toggle, Picture-in-Picture, and Landscape Fullscreen into one
 * cohesive translucent UI matching ChordPlay's glass design language.
 */
/**
 * Shared frosted glass pill styling used by [VideoControlsDock], [GlassyLyricsActions],
 * player header action capsules, and the landscape minimize button.
 */
@Composable
internal fun Modifier.videoDockGlassPill(
    hazeState: HazeState? = null,
    accentColor: Color? = null,
): Modifier {
    val reduceDynamicBlur by PlayerSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val liquidGlassMod = PlayerPlatform.host.playerControlGlassModifier(
        shape = CircleShape,
        accentColor = accentColor,
        showBorder = true,
    )
    if (liquidGlassMod != null) {
        return this
            .clip(CircleShape)
            .then(
                if (!reduceDynamicBlur && hazeState != null) {
                    Modifier.optimizedHazeEffect(
                        state = hazeState,
                        style = HazeMaterials.ultraThin(),
                    )
                } else {
                    Modifier
                },
            )
            .then(liquidGlassMod)
    }
    val dockGradient = remember(accentColor) {
        if (accentColor != null) {
            Brush.horizontalGradient(
                0.0f to accentColor.copy(alpha = 0.22f),
                0.48f to accentColor.copy(alpha = 0.14f),
                1.0f to accentColor.copy(alpha = 0.24f),
            )
        } else {
            Brush.horizontalGradient(
                0.0f to Color.White.copy(alpha = 0.12f),
                0.48f to Color.White.copy(alpha = 0.06f),
                1.0f to Color.White.copy(alpha = 0.14f),
            )
        }
    }
    val dockSheen = remember {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.18f),
                Color.White.copy(alpha = 0.04f),
                Color.Transparent,
                Color.White.copy(alpha = 0.04f),
            ),
        )
    }
    val borderBrush = remember {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.25f),
                Color.White.copy(alpha = 0.08f),
            ),
        )
    }
    return this
        .clip(CircleShape)
        .then(
            if (!reduceDynamicBlur && hazeState != null) {
                Modifier.optimizedHazeEffect(
                    state = hazeState,
                    style = HazeMaterials.ultraThin(),
                )
            } else if (accentColor != null) {
                Modifier.background(accentColor.copy(alpha = 0.34f), CircleShape)
            } else {
                Modifier.background(Color.Black.copy(alpha = 0.42f), CircleShape)
            },
        )
        .background(dockGradient)
        .background(dockSheen)
        .border(
            width = 0.6.dp,
            brush = borderBrush,
            shape = CircleShape,
        )
}

@Composable
internal fun VideoControlsDock(
    videoFill: Boolean = false,
    onToggleVideoFill: (() -> Unit)? = null,
    videoFullBleed: Boolean = false,
    onToggleVideoFullBleed: (() -> Unit)? = null,
    fullscreen: Boolean = false,
    onToggleFullscreen: () -> Unit = {},
    onOpenQuality: () -> Unit = {},
    onEnterPip: (() -> Unit)? = null,
    pipSupported: Boolean = false,
    showFullBleedToggle: Boolean = true,
    showSpeedButton: Boolean = false,
    playbackSpeed: Float = 1f,
    speedPickerOpen: Boolean = false,
    onToggleSpeedPicker: (() -> Unit)? = null,
    highlightAccent: Color = Color.White,
    onSpeedButtonPositioned: ((LayoutCoordinates) -> Unit)? = null,
    hazeState: HazeState? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .videoDockGlassPill(hazeState = hazeState)
            .padding(horizontal = 6.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 0. Speed Pill (podcasts / audiobooks in fullscreen)
        if (showSpeedButton && onToggleSpeedPicker != null) {
            val haptics = rememberHaptics()
            val speedActive = speedPickerOpen || abs(playbackSpeed - 1.0f) > 0.05f
            Box(
                modifier = Modifier
                    .height(28.dp)
                    .widthIn(min = 38.dp)
                    .then(
                        if (onSpeedButtonPositioned != null) {
                            Modifier.onGloballyPositioned(onSpeedButtonPositioned)
                        } else {
                            Modifier
                        },
                    )
                    .clip(CircleShape)
                    .background(if (speedPickerOpen) Color.White.copy(alpha = 0.16f) else Color.Transparent)
                    .clickable {
                        haptics.play(Haptic.Tap)
                        onToggleSpeedPicker()
                    }
                    .padding(horizontal = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = formatSpeedLabel(playbackSpeed),
                    maxLines = 1,
                    softWrap = false,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = if (speedActive) highlightAccent else Color.White.copy(alpha = 0.92f),
                )
            }
            Box(
                modifier = Modifier
                    .width(0.8.dp)
                    .height(14.dp)
                    .background(Color.White.copy(alpha = 0.22f)),
            )
        }

        // 1. Quality Pill
        VideoQualityBox(onClick = onOpenQuality)

        // Hairline separator
        Box(
            modifier = Modifier
                .width(0.8.dp)
                .height(14.dp)
                .background(Color.White.copy(alpha = 0.22f)),
        )

        // 2. Edge-to-Edge / Fill Video Toggle
        if (showFullBleedToggle && onToggleVideoFill != null) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onToggleVideoFill,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = BitChordIcons.AspectRatio,
                    contentDescription = if (videoFill) "Fit Video" else "Fill Video",
                    tint = if (videoFill) Color.White else Color.White.copy(alpha = 0.65f),
                    modifier = Modifier.size(19.dp),
                )
            }
        }

        // 4. Picture-in-Picture
        if (pipSupported && onEnterPip != null) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onEnterPip,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = BitChordIcons.PictureInPicture,
                    contentDescription = "Picture in Picture",
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(19.dp),
                )
            }
        }

        // 5. Fullscreen Toggle
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onToggleFullscreen,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (fullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                contentDescription = if (fullscreen) "Exit Fullscreen" else "Fullscreen",
                tint = Color.White.copy(alpha = 0.90f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * Backward-compatible wrapper delegating to [VideoControlsDock].
 */
@Composable
internal fun VideoCornerControls(
    fullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onOpenQuality: () -> Unit,
    modifier: Modifier = Modifier,
    videoFill: Boolean = false,
    onToggleVideoFill: (() -> Unit)? = null,
    videoFullBleed: Boolean = false,
    onToggleVideoFullBleed: (() -> Unit)? = null,
    onEnterPip: (() -> Unit)? = null,
    pipSupported: Boolean = false,
    showFullBleedToggle: Boolean = true,
    showSpeedButton: Boolean = false,
    playbackSpeed: Float = 1f,
    speedPickerOpen: Boolean = false,
    onToggleSpeedPicker: (() -> Unit)? = null,
    highlightAccent: Color = Color.White,
    onSpeedButtonPositioned: ((LayoutCoordinates) -> Unit)? = null,
    hazeState: HazeState? = null,
) = VideoControlsDock(
    videoFill = videoFill,
    onToggleVideoFill = onToggleVideoFill,
    videoFullBleed = videoFullBleed,
    onToggleVideoFullBleed = onToggleVideoFullBleed,
    fullscreen = fullscreen,
    onToggleFullscreen = onToggleFullscreen,
    onOpenQuality = onOpenQuality,
    onEnterPip = onEnterPip,
    pipSupported = pipSupported,
    showFullBleedToggle = showFullBleedToggle,
    showSpeedButton = showSpeedButton,
    playbackSpeed = playbackSpeed,
    speedPickerOpen = speedPickerOpen,
    onToggleSpeedPicker = onToggleSpeedPicker,
    highlightAccent = highlightAccent,
    onSpeedButtonPositioned = onSpeedButtonPositioned,
    hazeState = hazeState,
    modifier = modifier,
)

/** What the quality box and drawer say is playing: the held height, else the one on screen. */
private fun MusicVideoQualityUi.selected(): Int? =
    if (held == null || held !in heights) activeHeight else held

/**
 * The playing video's quality: 360p, 480p, HD, FullHD, 2K, 4K — what is on
 * screen, which is not always what was picked (4K held, then a video shot in
 * 1080p).
 */
@Composable
private fun VideoQualityBox(onClick: () -> Unit) {
    val selectedQuality by PlayerSettings.videoQuality.collectAsStateWithLifecycle()
    val quality by PlayerPlatform.host.musicVideoQuality.collectAsStateWithLifecycle()
    val label = videoQualityBadge(quality, selectedQuality)
    Box(
        modifier = Modifier
            .height(28.dp)
            .widthIn(min = 38.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = label,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(220)) },
            label = "videoQualityLabel",
        ) { text ->
            Text(
                text = text,
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.4.sp,
                maxLines = 1,
            )
        }
    }
}

/**
 * The quality list, in the same drawer as the audio output: Auto, then every
 * height this video offers, the one playing marked. Picking one holds it from
 * now on — for the next video too, where that video has it.
 */
@Composable
internal fun MusicVideoQualityDrawer(hazeState: HazeState, onDismiss: () -> Unit) {
    val quality by PlayerPlatform.host.musicVideoQuality.collectAsStateWithLifecycle()
    val selected = quality.selected()
    PlayerDrawer(
        hazeState = hazeState,
        title = "Video Quality",
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            QualityRow(
                name = "Auto",
                detail = if (quality.held == null) selected?.let(::videoQualityLabel) else null,
                active = quality.held == null,
            ) {
                PlayerPlatform.host.setMusicVideoQuality(null)
                onDismiss()
            }
            quality.heights.forEach { height ->
                QualityRow(
                    name = videoQualityLabel(height),
                    detail = "${height}p",
                    active = quality.held != null && selected == height,
                ) {
                    PlayerPlatform.host.setMusicVideoQuality(height)
                    onDismiss()
                }
            }
        }
    }
}

/** One row of [MusicVideoQualityDrawer], drawn as the audio output drawer draws an output. */
@Composable
private fun QualityRow(name: String, detail: String?, active: Boolean, onSelect: () -> Unit) {
    val haptics = rememberHaptics()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ROW_SHAPE)
            .background(Color.White.copy(alpha = if (active) 0.10f else 0.05f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = !active,
            ) {
                haptics.play(Haptic.Select)
                onSelect()
            }
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            ),
            color = Color.White.copy(alpha = if (active) 1f else 0.85f),
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        if (detail != null) {
            Text(
                text = detail,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.55f),
                modifier = Modifier.padding(horizontal = 10.dp),
            )
        }
        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
            if (active) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
