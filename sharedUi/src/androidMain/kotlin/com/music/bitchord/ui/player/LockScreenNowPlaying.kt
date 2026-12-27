/*
 * Ported from TeamBitChord/BitChord v1.12 & Sayan201/YouPlay, adapted for ChordPlay.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.music.bitchord.ui.player

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.request.ImageRequest
import coil3.size.Precision
import com.music.bitchord.data.canvas.CanvasArtwork
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.model.PLAYER_ART_PX
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.settings.ProgressBarStyle
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.audio_output
import com.music.bitchord.sharedui.resources.ic_player_next
import com.music.bitchord.sharedui.resources.ic_player_pause
import com.music.bitchord.sharedui.resources.ic_player_play
import com.music.bitchord.sharedui.resources.ic_player_previous
import com.music.bitchord.sharedui.resources.like
import com.music.bitchord.sharedui.resources.pause
import com.music.bitchord.sharedui.resources.play
import com.music.bitchord.sharedui.resources.remove_from_liked
import com.music.bitchord.sharedui.resources.widget_next
import com.music.bitchord.sharedui.resources.widget_previous
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.icons.BitChordIcons
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import java.util.Locale

/** Re-exported ink token for lock screen chrome drawn outside `:sharedUi`. */
val LockScreenVibrantChromeInk: Color = VibrantChromeInk

/** Re-exported colour-dodge modifier for lock screen chrome drawn outside `:sharedUi`. */
fun Modifier.lockScreenVibrantChrome(enabled: Boolean): Modifier = vibrantChrome(enabled)

/** Public wrapper around the shared Canvas lookup for the lock screen player. */
@Composable
fun rememberLockScreenCanvasArtwork(song: Song, enabled: Boolean = true): CanvasArtwork? =
    rememberCanvasArtwork(song, enabled)

/** Public wrapper around [AudioOutputSheet] so the lock screen player can switch outputs in-place. */
@Composable
fun LockScreenAudioOutputSheet(
    hazeState: HazeState,
    accountName: String?,
    accentColor: Color?,
    onDismiss: () -> Unit,
    onOpenCast: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AudioOutputSheet(
        hazeState = hazeState,
        accountName = accountName,
        onDismiss = onDismiss,
        onOpenCast = onOpenCast,
        accentColor = accentColor,
        modifier = modifier,
    )
}

/**
 * The lock screen dock card's contents, matching ChordPlay's player typography,
 * seekbar styles ([ThinSlider]), and transport controls:
 * - Centered song title & artist.
 * - Inline `elapsed  [ThinSlider]  duration` row using the chosen [seekbarStyle]
 *   (falling back to the main player's seekbar style) tinted by [palette].
 * - 5 evenly spaced transport controls: Heart, Previous, circular frosted Play/Pause,
 *   Next, and Audio Options ([BitChordIcons.Earbuds]).
 */
@Composable
fun LockScreenNowPlaying(
    song: Song,
    isPlaying: Boolean,
    isLoading: Boolean,
    positionMs: () -> Long,
    durationMs: Long,
    liked: Boolean,
    canLike: Boolean,
    hasNext: Boolean,
    onToggleLike: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onOpenAudioOutput: () -> Unit,
    palette: MeshPalette,
    seekbarStyle: ProgressBarStyle,
    swipe: LockScreenTrackSwipe,
    modifier: Modifier = Modifier,
) {
    val accents = rememberLiftedArtworkAccents(palette)
    CompositionLocalProvider(LocalPlayerChrome provides true) {
        Column(modifier.fillMaxWidth()) {
            // Row 1: centered title + artist.
            AnimatedContent(
                targetState = song,
                contentKey = { it.videoId },
                transitionSpec = {
                    val dir = if (swipe.lastDirection >= 0) 1 else -1
                    (slideInHorizontally(tween(240)) { it * dir / 3 } + fadeIn(tween(200)))
                        .togetherWith(slideOutHorizontally(tween(200)) { -it * dir / 3 } + fadeOut(tween(150)))
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
                    .graphicsLayer { translationX = swipe.dragOffset },
                label = "lockCredits",
            ) { infoSong ->
                LockCredits(infoSong)
            }
            Spacer(Modifier.height(6.dp))
            // Row 2: elapsed timestamp + ChordPlay ThinSlider + total duration.
            LockScrubber(
                positionMs = positionMs,
                durationMs = durationMs,
                onSeek = onSeek,
                accentColor = accents.primary,
                seekbarStyle = seekbarStyle,
            )
            Spacer(Modifier.height(4.dp))
            // Row 3: Heart, Previous, circular glass Play/Pause, Next, Audio Options.
            LockTransport(
                isPlaying = isPlaying,
                isLoading = isLoading,
                liked = liked,
                canLike = canLike,
                hasNext = hasNext,
                accentColor = accents.primary,
                onToggleLike = onToggleLike,
                onPrevious = onPrevious,
                onPlayPause = onPlayPause,
                onNext = onNext,
                onOpenAudioOutput = onOpenAudioOutput,
            )
        }
    }
}

@Composable
private fun LockCredits(song: Song) {
    var titleOverflowing by remember(song.videoId) { mutableStateOf(false) }
    val artistColor = Color.White.copy(alpha = 0.68f)
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MarqueeText(
            text = song.title,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = LOCK_TITLE_SIZE,
                fontWeight = FontWeight.W700,
                letterSpacing = (-0.2).sp,
            ),
            color = Color.White.copy(alpha = 0.96f),
            leading = if (song.isExplicit == true) {
                { ExplicitBadge(color = artistColor) }
            } else {
                null
            },
            onOverflowChange = { titleOverflowing = it },
        )
        Spacer(Modifier.height(1.dp))
        MarqueeText(
            text = song.artist,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = LOCK_ARTIST_SIZE,
                fontWeight = FontWeight.W500,
            ),
            color = artistColor,
            startDelayMillis = if (titleOverflowing) 1200L else 0L,
        )
    }
}

@Composable
private fun LockScrubber(
    positionMs: () -> Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    accentColor: Color,
    seekbarStyle: ProgressBarStyle,
) {
    val haptics = rememberHaptics()
    var scrub by remember { mutableStateOf<Float?>(null) }
    var lastScrubSecond by remember { mutableStateOf(-1L) }
    val duration = durationMs.coerceAtLeast(0L)
    val played = scrub?.let { (it * duration).toLong() } ?: positionMs().coerceIn(0L, duration)
    val fraction = scrub ?: if (duration > 0) played.toFloat() / duration else 0f
    val timeStyle = MaterialTheme.typography.labelMedium.copy(
        fontSize = 11.5.sp,
        fontWeight = FontWeight.W500,
        fontFeatureSettings = "tnum",
    )
    val timeColor = Color.White.copy(alpha = 0.68f)
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = lockTime(played),
            style = timeStyle,
            color = timeColor,
            modifier = Modifier.widthIn(min = 38.dp),
        )
        ThinSlider(
            value = fraction.coerceIn(0f, 1f),
            onValueChange = { frac ->
                if (duration > 0L) {
                    val sec = (frac * duration / 1000L).toLong()
                    if (sec != lastScrubSecond) {
                        lastScrubSecond = sec
                        haptics.play(Haptic.Tick)
                    }
                }
                scrub = frac
            },
            onValueChangeFinished = {
                lastScrubSecond = -1L
                scrub?.takeIf { duration > 0L }?.let { onSeek((it * duration).toLong()) }
                scrub = null
            },
            idleHeight = 9.dp,
            activeHeight = 13.dp,
            active = scrub != null,
            activeColor = lerp(Color.White, accentColor, 0.35f).copy(alpha = 0.94f),
            inactiveColor = Color.White.copy(alpha = 0.24f),
            styleOverride = seekbarStyle,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp),
        )
        Text(
            text = lockTime(duration),
            style = timeStyle.copy(textAlign = TextAlign.End),
            color = timeColor,
            modifier = Modifier.widthIn(min = 38.dp),
        )
    }
}

private fun lockTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(Locale.ROOT, total / 60, total % 60)
}

@Composable
private fun LockTransport(
    isPlaying: Boolean,
    isLoading: Boolean,
    liked: Boolean,
    canLike: Boolean,
    hasNext: Boolean,
    accentColor: Color,
    onToggleLike: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onOpenAudioOutput: () -> Unit,
) {
    val haptics = rememberHaptics()
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 1. Heart / Like
        if (canLike) {
            LockIconGlyph(
                icon = if (liked) BitChordIcons.HeartFilled else BitChordIcons.Heart,
                contentDescription = stringResource(if (liked) Res.string.remove_from_liked else Res.string.like),
                onClick = onToggleLike,
                haptic = if (liked) Haptic.ToggleOff else Haptic.ToggleOn,
                iconSize = 23.dp,
                tint = if (liked) accentColor else Color.White.copy(alpha = 0.88f),
            )
        } else {
            Spacer(Modifier.size(LOCK_SIDE_TOUCH_SIZE))
        }

        // 2. Previous
        LockDrawableGlyph(
            icon = Res.drawable.ic_player_previous,
            contentDescription = stringResource(Res.string.widget_previous),
            size = LOCK_SKIP_SIZE,
            touchSize = LOCK_SIDE_TOUCH_SIZE,
            onClick = onPrevious,
            haptic = Haptic.SkipPrevious,
        )

        // 3. Center circular glass Play/Pause button matching ChordPlay's morph + pop wave
        val playInteraction = remember { MutableInteractionSource() }
        val isPlayPressed by playInteraction.collectIsPressedAsState()
        val playScope = rememberCoroutineScope()
        val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
        val popRipples = remember { mutableStateListOf<Animatable<Float, *>>() }
        val popRebound = remember { Animatable(0f) }
        val playMorphProgress by animateFloatAsState(
            targetValue = if (isPlaying) 1f else 0f,
            animationSpec = if (reduceAnimation) tween(0) else spring(dampingRatio = 0.65f, stiffness = 360f),
            label = "lockPlayMorph",
        )
        val playPressScale by animateFloatAsState(
            targetValue = if (isPlayPressed && !reduceAnimation) 0.86f else 1f,
            animationSpec = spring(dampingRatio = 0.56f, stiffness = 520f),
            label = "lockPlayPress",
        )
        val highlightAccent = lerp(accentColor, Color.White, 0.42f)

        val playFill = Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.16f),
                lerp(Color.White, accentColor, 0.25f).copy(alpha = 0.08f),
                Color.Black.copy(alpha = 0.14f),
            ),
        )
        val playRim = Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.42f),
                Color.White.copy(alpha = 0.14f),
                lerp(Color.White, accentColor, 0.30f).copy(alpha = 0.24f),
            ),
        )
        Box(
            modifier = Modifier
                .size(LOCK_PLAY_CIRCLE_SIZE)
                .graphicsLayer { clip = false },
            contentAlignment = Alignment.Center,
        ) {
            if (popRipples.isNotEmpty()) {
                Canvas(
                    modifier = Modifier
                        .size(LOCK_PLAY_CIRCLE_SIZE)
                        .graphicsLayer { clip = false },
                ) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val coreR = LOCK_PLAY_CIRCLE_SIZE.toPx() / 2f
                    for (anim in popRipples) {
                        val p = anim.value
                        val r = coreR * (1f + p * 1.45f)
                        val a = (1f - p) * (1f - p) * 0.62f
                        drawCircle(
                            color = accentColor.copy(alpha = a * 0.30f),
                            radius = r * 0.92f,
                            center = center,
                        )
                        drawCircle(
                            color = highlightAccent.copy(alpha = a),
                            radius = r,
                            center = center,
                            style = Stroke(width = 2.0.dp.toPx() * (1f - p * 0.45f)),
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .size(LOCK_PLAY_CIRCLE_SIZE)
                    .graphicsLayer {
                        val s = playPressScale + 0.11f * popRebound.value
                        scaleX = s
                        scaleY = s
                    }
                    .clip(CircleShape)
                    .background(playFill, CircleShape)
                    .border(0.9.dp, playRim, CircleShape)
                    .clickable(
                        enabled = !isLoading || isPlaying,
                        interactionSource = playInteraction,
                        indication = null,
                        onClick = {
                            if (!reduceAnimation) {
                                if (popRipples.size >= 4) popRipples.removeAt(0)
                                val wave = Animatable(0f)
                                popRipples.add(wave)
                                playScope.launch {
                                    try {
                                        wave.animateTo(
                                            targetValue = 1f,
                                            animationSpec = tween(durationMillis = 560, easing = CubicBezierEasing(0.18f, 0.86f, 0.32f, 1f)),
                                        )
                                    } finally {
                                        popRipples.remove(wave)
                                    }
                                }
                                playScope.launch {
                                    popRebound.stop()
                                    popRebound.snapTo(0f)
                                    popRebound.animateTo(1f, tween(90, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)))
                                    popRebound.animateTo(0f, spring(dampingRatio = 0.46f, stiffness = 420f))
                                }
                            }
                            haptics.play(if (isPlaying) Haptic.Pause else Haptic.Resume)
                            onPlayPause()
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (isLoading && !isPlaying) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.2.dp,
                        modifier = Modifier.size(22.dp),
                    )
                } else {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = vectorResource(Res.drawable.ic_player_pause),
                            contentDescription = stringResource(Res.string.pause),
                            tint = Color.White.copy(alpha = 0.96f),
                            modifier = Modifier
                                .size(LOCK_PLAY_GLYPH_SIZE)
                                .graphicsLayer {
                                    val s = 0.55f + 0.45f * playMorphProgress
                                    scaleX = s
                                    scaleY = s
                                    rotationZ = (1f - playMorphProgress) * -70f
                                    alpha = playMorphProgress
                                },
                        )
                        Icon(
                            imageVector = vectorResource(Res.drawable.ic_player_play),
                            contentDescription = stringResource(Res.string.play),
                            tint = Color.White.copy(alpha = 0.96f),
                            modifier = Modifier
                                .size(LOCK_PLAY_GLYPH_SIZE)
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
        }

        // 4. Next
        LockDrawableGlyph(
            icon = Res.drawable.ic_player_next,
            contentDescription = stringResource(Res.string.widget_next),
            size = LOCK_SKIP_SIZE,
            touchSize = LOCK_SIDE_TOUCH_SIZE,
            onClick = onNext,
            enabled = hasNext,
            haptic = Haptic.SkipNext,
        )

        // 5. Audio Options switcher (ChordPlay earbuds icon)
        LockIconGlyph(
            icon = BitChordIcons.Earbuds,
            contentDescription = stringResource(Res.string.audio_output),
            onClick = onOpenAudioOutput,
            iconSize = 23.dp,
            tint = Color.White.copy(alpha = 0.88f),
        )
    }
}

@Composable
private fun LockDrawableGlyph(
    icon: DrawableResource,
    contentDescription: String,
    size: Dp,
    touchSize: Dp,
    onClick: () -> Unit,
    enabled: Boolean = true,
    haptic: Haptic = Haptic.Tap,
) {
    val haptics = rememberHaptics()
    Box(
        modifier = Modifier
            .size(touchSize)
            .clip(CircleShape)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true, color = Color.White),
                onClick = {
                    haptics.play(haptic)
                    onClick()
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = vectorResource(icon),
            contentDescription = contentDescription,
            tint = Color.White.copy(alpha = if (enabled) 0.94f else 0.35f),
            modifier = Modifier.size(size),
        )
    }
}

@Composable
private fun LockIconGlyph(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    haptic: Haptic = Haptic.Tap,
    iconSize: Dp = 23.dp,
    tint: Color = Color.White.copy(alpha = 0.88f),
) {
    val haptics = rememberHaptics()
    Box(
        modifier = Modifier
            .size(LOCK_SIDE_TOUCH_SIZE)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true, color = Color.White),
                onClick = {
                    haptics.play(haptic)
                    onClick()
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}

/** Sideways swipe state for skipping tracks directly from the lock screen player. */
@Stable
class LockScreenTrackSwipe internal constructor() {
    internal var dragOffset by mutableFloatStateOf(0f)
    internal var lastDirection by mutableIntStateOf(1)
}

@Composable
fun rememberLockScreenTrackSwipe(song: Song): LockScreenTrackSwipe =
    remember { LockScreenTrackSwipe() }

@Composable
fun Modifier.lockScreenTrackSwipe(
    swipe: LockScreenTrackSwipe,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
): Modifier {
    val haptics = rememberHaptics()
    val threshold = with(LocalDensity.current) { 72.dp.toPx() }
    val currentHasPrevious by rememberUpdatedState(hasPrevious)
    val currentHasNext by rememberUpdatedState(hasNext)
    val currentOnPrevious by rememberUpdatedState(onPrevious)
    val currentOnNext by rememberUpdatedState(onNext)
    return pointerInput(swipe) {
        var total = 0f
        detectHorizontalDragGestures(
            onDragStart = { total = 0f },
            onDragCancel = { swipe.dragOffset = 0f },
            onDragEnd = {
                when {
                    total <= -threshold && currentHasNext -> {
                        swipe.lastDirection = 1
                        haptics.play(Haptic.SkipNext)
                        currentOnNext()
                    }
                    total >= threshold && currentHasPrevious -> {
                        swipe.lastDirection = -1
                        haptics.play(Haptic.SkipPrevious)
                        currentOnPrevious()
                    }
                }
                swipe.dragOffset = 0f
            },
            onHorizontalDrag = { change, delta ->
                change.consume()
                total += delta
                swipe.dragOffset = (total * 0.25f).coerceIn(-64f, 64f)
            },
        )
    }
}

/** Picks the best Canvas rendition for the lock screen width (portrait when available). */
fun CanvasArtwork.lockScreenRendition(windowWidth: Dp): CanvasArtwork {
    val tall = portraitUrl?.takeIf { it.isNotBlank() }
    return if (tall != null && windowWidth <= 640.dp) copy(url = tall) else this
}

/** Shared artwork request so Coil hits the main player's memory cache without a second decode. */
fun lockScreenCoverRequest(context: Context, artworkUrl: String?): ImageRequest.Builder =
    ImageRequest.Builder(context)
        .data(artworkUrl.artworkAt(PLAYER_ART_PX))
        .size(PLAYER_ART_PX)
        .precision(Precision.INEXACT)

/** Shared synced lyrics panel wired to the lock screen player's playhead and offset. */
@Composable
fun LockScreenLyrics(
    lines: List<LyricLine>?,
    trackKey: String,
    looking: Boolean,
    position: PlaybackPosition,
    isPlaying: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val playhead = rememberLyricPlayhead(position)
    val offsetMs by PlayerSettings.lyricsOffsetMs.collectAsStateWithLifecycle()
    LyricsPanel(
        lines = lines.orEmpty(),
        trackKey = trackKey,
        playhead = playhead,
        looking = looking,
        isPlaying = isPlaying && position.advancing,
        onSeekToLine = { onSeek(adjustedLyricsSeekTarget(it, offsetMs)) },
        controlsOpen = true,
        onRevealControls = {},
        onHideControls = {},
        modifier = modifier,
    )
}

private val LOCK_TITLE_SIZE = 18.5.sp
private val LOCK_ARTIST_SIZE = 13.5.sp
private val LOCK_HEADER_ACTION_SIZE = 38.dp
private val LOCK_SKIP_SIZE = 27.dp
private val LOCK_PLAY_CIRCLE_SIZE = 54.dp
private val LOCK_PLAY_GLYPH_SIZE = 26.dp
private val LOCK_SIDE_TOUCH_SIZE = 44.dp
