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
package com.music.bitchord.lockscreen

import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import coil3.compose.AsyncImage
import com.music.bitchord.ui.components.backdrop.Backdrop
import com.music.bitchord.ui.components.backdrop.backdrops.layerBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.rememberLayerBackdrop
import com.music.bitchord.ui.components.backdrop.drawBackdrop
import com.music.bitchord.ui.components.backdrop.effects.blur
import com.music.bitchord.ui.components.backdrop.effects.colorControls
import com.music.bitchord.ui.components.backdrop.effects.lens
import com.music.bitchord.BitChordApplication
import com.music.bitchord.R
import com.music.bitchord.data.LikeState
import com.music.bitchord.data.canvas.CanvasSource
import com.music.bitchord.data.lyrics.EmbeddedLyrics
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsRepository
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.PLAYER_ART_PX
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.LockScreenGlassStyle
import com.music.bitchord.data.settings.ProgressBarStyle
import com.music.bitchord.data.settings.SurfaceStyle
import com.music.bitchord.ui.components.glassv3.OpticalGlassV3Spec
import com.music.bitchord.ui.components.glassv3.opticalGlassV3
import com.music.bitchord.ui.components.rememberEffectiveNowPlayingSurfaceStyle
import com.music.bitchord.playback.ACTION_TOGGLE_FAVORITE
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.playback.rememberMediaController
import com.music.bitchord.playback.rememberPlayerState
import com.music.bitchord.ui.components.CastDialog
import com.music.bitchord.ui.components.LocalAppBackdrop
import com.music.bitchord.ui.components.LocalAppHazeState
import com.music.bitchord.ui.components.LocalPlayerOverlayBackdrop
import com.music.bitchord.ui.components.isGlassSupported
import com.music.bitchord.ui.components.optimizedHazeEffect
import com.music.bitchord.ui.graphics.FADE_CURVE_STOPS
import com.music.bitchord.ui.graphics.smootherStep
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.player.CanvasArtworkPlayer
import com.music.bitchord.ui.player.CanvasContentMode
import com.music.bitchord.ui.player.FullArtworkBlurBackdrop
import com.music.bitchord.ui.player.LockScreenAudioOutputSheet
import com.music.bitchord.ui.player.LockScreenLyrics
import com.music.bitchord.ui.player.LockScreenNowPlaying
import com.music.bitchord.ui.player.LockScreenTrackSwipe
import com.music.bitchord.ui.player.LockScreenVibrantChromeInk
import com.music.bitchord.ui.player.MeshPalette
import com.music.bitchord.ui.player.PlayerPlatform
import com.music.bitchord.ui.player.additiveChrome
import com.music.bitchord.ui.player.lockScreenCoverRequest
import com.music.bitchord.ui.player.lockScreenRendition
import com.music.bitchord.ui.player.lockScreenTrackSwipe
import com.music.bitchord.ui.player.lockScreenVibrantChrome
import com.music.bitchord.ui.player.rememberArtworkColors
import com.music.bitchord.ui.player.rememberFullArtworkBlurImage
import com.music.bitchord.ui.player.rememberLockScreenCanvasArtwork
import com.music.bitchord.ui.player.rememberLockScreenTrackSwipe
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeEffectScope
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/** How much of the sleeve's height melts into the blurred cover below it. */
private const val ART_FADE_FRACTION = 0.42f

/** How much of the sleeve's height melts into the blurred cover above it. */
private const val ART_TOP_FADE_FRACTION = 0.2f

private fun artTop(cardTop: Dp, screen: Dp, art: Dp): Dp {
    val centre = if (cardTop > 0.dp) cardTop / 2 else screen / 2
    return (centre - art / 2).coerceIn(0.dp, (screen - art).coerceAtLeast(0.dp))
}

private val LYRICS_SIDE_PADDING = 26.dp
private val LYRICS_FADE_TOP = 120.dp
private val LYRICS_FADE_BOTTOM = 80.dp
private const val LIVE_BACKDROP_REFRESH_MS = 100L
private const val LIVE_BACKDROP_CAPTURE_PX = 64
private val UNLOCK_DISTANCE = 110.dp
private const val UNLOCK_FLING_DP_S = 900f
private val CardShape = RoundedCornerShape(32.dp)
private const val DOCK_GLASS_SCALE = 0.35f
private val QUICK_ACTION_SIZE = 52.dp
private val LARGE_CLOCK_GAP = 10.dp
private const val CLOCK_FEATURES = "case"
private val LIVE_BACKDROP_BLUR = 48.dp

/**
 * The lock screen player: a glass clock over the full-bleed sleeve, ChordPlay's
 * liquid glass media card near the foot of the screen, flashlight and ChordPlay
 * quick action buttons below it, and a home indicator to swipe up from.
 */
@Composable
internal fun LockScreenPlayer(
    unlockCancels: Int,
    onUnlock: () -> Unit,
    quickActions: Boolean,
    torchAvailable: Boolean,
    torchOn: Boolean,
    onToggleTorch: () -> Unit,
    onOpenApp: () -> Unit,
) {
    val largeClock by AppSettings.lockScreenLargeClock.collectAsStateWithLifecycle()
    val controller = rememberMediaController()
    val player = rememberPlayerState(controller)
    val song = player.song

    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val lift = remember { Animatable(0f) }
    val unlockPx = with(density) { UNLOCK_DISTANCE.toPx() }
    var unlocking by remember { mutableStateOf(false) }
    var cardTop by remember { mutableStateOf(0.dp) }
    var lyricsOpen by remember { mutableStateOf(LockScreenController.lyricsOpen) }
    var audioOutputOpen by remember { mutableStateOf(false) }
    var castOpen by remember { mutableStateOf(false) }
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val lockScreenSeekbarStyle by AppSettings.lockScreenSeekbarStyle.collectAsStateWithLifecycle()
    val lockScreenGlassStyle by AppSettings.lockScreenGlassStyle.collectAsStateWithLifecycle()
    val lockScreenClockScale by AppSettings.lockScreenClockScale.collectAsStateWithLifecycle()
    val playerProgressBarStyle by AppSettings.progressBarStyle.collectAsStateWithLifecycle()
    val effectiveSeekbarStyle = lockScreenSeekbarStyle ?: playerProgressBarStyle
    val effectiveNowPlayingStyle = rememberEffectiveNowPlayingSurfaceStyle()
    val useWaveGlass = when (lockScreenGlassStyle) {
        LockScreenGlassStyle.WAVE_GLASS -> true
        LockScreenGlassStyle.LIQUID_GLASS -> false
        LockScreenGlassStyle.FOLLOW_APP -> effectiveNowPlayingStyle == SurfaceStyle.OPTICAL_GLASS_V3
    }
    val toggleLyrics = {
        lyricsOpen = !lyricsOpen
        LockScreenController.lyricsOpen = lyricsOpen
    }
    LaunchedEffect(song?.videoId) {
        if (song == null) {
            audioOutputOpen = false
            castOpen = false
        }
    }

    LaunchedEffect(unlockCancels) {
        if (unlockCancels == 0) return@LaunchedEffect
        unlocking = false
        lift.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 380f))
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(unlockPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (unlocking || audioOutputOpen || castOpen) return@awaitEachGesture
                    val velocity = VelocityTracker()
                    velocity.addPosition(down.uptimeMillis, down.position)
                    var dx = 0f
                    var dy = 0f
                    var claimed = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        if (!claimed && change.isConsumed) return@awaitEachGesture
                        val delta = change.positionChangeIgnoreConsumed()
                        dx += delta.x
                        dy += delta.y
                        velocity.addPosition(change.uptimeMillis, change.position)
                        if (!claimed && -dy > touchSlop && abs(dy) > abs(dx) * 1.2f) claimed = true
                        if (claimed) {
                            change.consume()
                            scope.launch { lift.snapTo(dy.coerceAtMost(0f)) }
                        }
                    }
                    if (!claimed) return@awaitEachGesture
                    val flingUp = -velocity.calculateVelocity().y / density.density > UNLOCK_FLING_DP_S
                    if (-lift.value >= unlockPx || flingUp) {
                        unlocking = true
                        scope.launch { lift.animateTo(-size.height * 0.22f, tween(220, easing = FastOutSlowInEasing)) }
                        onUnlock()
                    } else {
                        scope.launch { lift.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 420f)) }
                    }
                }
            },
    ) {
        val width = maxWidth
        val height = maxHeight
        val heightPx = constraints.maxHeight.toFloat()
        val liftShare = { (-lift.value / (heightPx * 0.35f)).coerceIn(0f, 1f) }

        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = lift.value
                    alpha = 1f - liftShare() * 0.75f
                },
        ) {
            if (song != null) {
                val swipe = rememberLockScreenTrackSwipe(song)
                Box(
                    Modifier
                        .fillMaxSize()
                        .lockScreenTrackSwipe(
                            swipe = swipe,
                            hasPrevious = player.hasPrevious,
                            hasNext = player.hasNext,
                            onPrevious = { controller?.seekToPreviousMediaItem() },
                            onNext = { controller?.seekToNextMediaItem() },
                        ),
                ) {
                    LockScreenSleeve(
                        song = song,
                        isPlaying = player.isPlaying,
                        width = width,
                        height = height,
                        largeClock = largeClock,
                        clockScale = lockScreenClockScale,
                        lyricsOpen = lyricsOpen,
                        cardTop = cardTop,
                        reduceDynamicBlur = reduceDynamicBlur,
                    ) { haze, backdrop, palette ->
                        CompositionLocalProvider(
                            LocalAppBackdrop provides backdrop,
                            LocalPlayerOverlayBackdrop provides backdrop,
                            LocalAppHazeState provides haze,
                        ) {
                            LockScreenChrome(
                                song = song,
                                controller = controller,
                                isPlaying = player.isPlaying,
                                isLoading = player.isLoading,
                                position = player.position,
                                durationMs = player.durationMs,
                                hasNext = player.hasNext,
                                lyricsOpen = lyricsOpen,
                                onToggleLyrics = toggleLyrics,
                                onOpenAudioOutput = { audioOutputOpen = true },
                                haze = haze,
                                backdrop = backdrop,
                                palette = palette,
                                seekbarStyle = effectiveSeekbarStyle,
                                useWaveGlass = useWaveGlass,
                                clockScale = lockScreenClockScale,
                                reduceDynamicBlur = reduceDynamicBlur,
                                freezeGlassGeometry = { abs(lift.value) > 1f || audioOutputOpen || castOpen },
                                largeClock = largeClock,
                                quickActions = quickActions,
                                torchAvailable = torchAvailable,
                                torchOn = torchOn,
                                onToggleTorch = onToggleTorch,
                                onOpenApp = onOpenApp,
                                onCardTop = { cardTop = it },
                                swipe = swipe,
                            )
                            if (audioOutputOpen) {
                                LockScreenAudioOutputSheet(
                                    hazeState = haze,
                                    accountName = null,
                                    accentColor = palette.colors.firstOrNull(),
                                    onDismiss = { audioOutputOpen = false },
                                    onOpenCast = {
                                        audioOutputOpen = false
                                        castOpen = true
                                    },
                                )
                            }
                            if (castOpen) {
                                CastDialog(
                                    hazeState = haze,
                                    onDismiss = { castOpen = false },
                                    accentColor = palette.colors.firstOrNull(),
                                )
                            }
                        }
                    }
                }
            } else {
                LockScreenClock(
                    large = largeClock,
                    clockScale = lockScreenClockScale,
                    useWaveGlass = useWaveGlass,
                    haze = null,
                    backdrop = null,
                    reduceDynamicBlur = reduceDynamicBlur,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = clockTop()),
                )
            }
        }

        HomeIndicator(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp)
                .graphicsLayer {
                    translationY = lift.value * 0.4f
                    alpha = if (audioOutputOpen || castOpen) 0f else 1f
                },
        )
    }
}

/**
 * Live scaled virtual-phone preview for Settings -> Lock Screen.
 * Renders the exact same clock, artwork framing, liquid glass media card,
 * ChordPlay seekbar style, and quick action buttons as [LockScreenPlayer].
 */
@Composable
fun LockScreenLivePreview(
    largeClock: Boolean,
    clockScale: Float = 1.0f,
    glassStyle: LockScreenGlassStyle = LockScreenGlassStyle.FOLLOW_APP,
    tallArtwork: Boolean,
    quickActions: Boolean,
    seekbarStyle: ProgressBarStyle,
    artworkUrl: String?,
    title: String,
    artist: String,
    modifier: Modifier = Modifier,
) {
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val effectiveNowPlayingStyle = rememberEffectiveNowPlayingSurfaceStyle()
    val useWaveGlass = when (glassStyle) {
        LockScreenGlassStyle.WAVE_GLASS -> true
        LockScreenGlassStyle.LIQUID_GLASS -> false
        LockScreenGlassStyle.FOLLOW_APP -> effectiveNowPlayingStyle == SurfaceStyle.OPTICAL_GLASS_V3
    }
    val virtualWidth = 390.dp
    val virtualHeight = 844.dp
    val sampleSong = remember(title, artist, artworkUrl) {
        Song(
            videoId = "lock_screen_preview",
            title = title,
            artist = artist,
            thumbnailUrl = artworkUrl,
        )
    }
    BoxWithConstraints(
        modifier = modifier
            .aspectRatio(virtualWidth / virtualHeight)
            .background(Color(0xFF0A0A0E)),
        contentAlignment = Alignment.Center,
    ) {
        val scale = (maxHeight / virtualHeight).coerceAtMost(maxWidth / virtualWidth)
        Box(
            modifier = Modifier
                .requiredSize(virtualWidth, virtualHeight)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
        ) {
            LockScreenPreviewCanvas(
                song = sampleSong,
                width = virtualWidth,
                height = virtualHeight,
                largeClock = largeClock,
                clockScale = clockScale,
                useWaveGlass = useWaveGlass,
                reduceDynamicBlur = reduceDynamicBlur,
                tallArtwork = tallArtwork,
                quickActions = quickActions,
                seekbarStyle = seekbarStyle,
            )
        }
    }
}

@Composable
private fun LockScreenPreviewCanvas(
    song: Song,
    width: Dp,
    height: Dp,
    largeClock: Boolean,
    clockScale: Float,
    useWaveGlass: Boolean,
    reduceDynamicBlur: Boolean,
    tallArtwork: Boolean,
    quickActions: Boolean,
    seekbarStyle: ProgressBarStyle,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val haze = remember { HazeState() }
    val backdrop = rememberLayerBackdrop()
    val artworkUrl = song.thumbnailUrl.artworkAt(PLAYER_ART_PX)
    val blur = rememberFullArtworkBlurImage(song.thumbnailUrl, PLAYER_ART_PX)
    val palette = rememberArtworkColors(song.thumbnailUrl, null)
    var cardTop by remember { mutableStateOf(0.dp) }
    val stillHeight = if (tallArtwork) width * 4f / 3f else width
    val stillTop = artTop(cardTop, height, stillHeight)
    val clampedClockScale = clockScale.coerceIn(1.0f, 1.7f)
    val topBlurHeight = 24.dp + if (largeClock) (168f + (clampedClockScale - 1f) * 90f).dp else 96.dp
    val swipe = rememberLockScreenTrackSwipe(song)

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Box(
            Modifier
                .fillMaxSize()
                .hazeSource(haze)
                .then(if (isGlassSupported() && !reduceDynamicBlur) Modifier.layerBackdrop(backdrop) else Modifier),
        ) {
            if (blur != null) {
                FullArtworkBlurBackdrop(blur, Modifier.fillMaxSize())
            } else {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xFF1F2A44),
                                    Color(0xFF131624),
                                    Color(0xFF090A10),
                                ),
                            ),
                        ),
                )
            }
            if (artworkUrl != null) {
                AsyncImage(
                    model = lockScreenCoverRequest(context, song.thumbnailUrl).build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .offset(y = stillTop)
                        .fillMaxWidth()
                        .height(stillHeight)
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .edgeFade(top = ART_TOP_FADE_FRACTION, bottom = ART_FADE_FRACTION),
                )
            } else {
                Box(
                    modifier = Modifier
                        .offset(y = stillTop)
                        .fillMaxWidth()
                        .height(stillHeight)
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    Color(0xFF3E5C9A),
                                    Color(0xFF6B3FA0),
                                    Color(0xFF1A1F36),
                                ),
                            ),
                        )
                        .edgeFade(top = ART_TOP_FADE_FRACTION, bottom = ART_FADE_FRACTION),
                )
            }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .height(topBlurHeight)
                .background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.36f), 1f to Color.Transparent)),
        )

        Column(
            Modifier
                .fillMaxSize()
                .padding(bottom = 27.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                LockScreenClock(
                    large = largeClock,
                    clockScale = clampedClockScale,
                    useWaveGlass = useWaveGlass,
                    haze = haze,
                    backdrop = backdrop,
                    reduceDynamicBlur = reduceDynamicBlur,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 56.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            LockScreenNowPlaying(
                song = song,
                isPlaying = true,
                isLoading = false,
                positionMs = { 78_000L },
                durationMs = 214_000L,
                liked = true,
                canLike = true,
                hasNext = true,
                onToggleLike = {},
                onPrevious = {},
                onPlayPause = {},
                onNext = {},
                onSeek = {},
                onOpenAudioOutput = {},
                palette = palette,
                seekbarStyle = seekbarStyle,
                swipe = swipe,
                modifier = Modifier
                    .padding(horizontal = 13.dp)
                    .onGloballyPositioned { cardTop = with(density) { it.positionInParent().y.toDp() } }
                    .lockScreenArtworkGlass(
                        shape = CardShape,
                        palette = palette,
                        haze = haze,
                        backdrop = backdrop,
                        useWaveGlass = useWaveGlass,
                        reduceDynamicBlur = reduceDynamicBlur,
                        blurRadiusDp = 16f,
                        isQuickAction = false,
                    )
                    .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 12.dp),
            )
            Spacer(Modifier.height(19.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 49.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                QuickAction(
                    icon = rememberVectorPainter(BitChordIcons.LyricsQuoteMarks),
                    iconSize = DpSize(24.dp, 24.dp),
                    contentDescription = stringResource(R.string.lock_screen_lyrics),
                    active = false,
                    haze = haze,
                    backdrop = backdrop,
                    palette = palette,
                    useWaveGlass = useWaveGlass,
                    reduceDynamicBlur = reduceDynamicBlur,
                    freezeGlassGeometry = { true },
                    onClick = {},
                )
                if (quickActions) {
                    QuickAction(
                        icon = rememberVectorPainter(Icons.Rounded.FlashlightOff),
                        iconSize = DpSize(22.dp, 22.dp),
                        contentDescription = stringResource(R.string.lock_screen_flashlight),
                        active = false,
                        haze = haze,
                        backdrop = backdrop,
                        palette = palette,
                        useWaveGlass = useWaveGlass,
                        reduceDynamicBlur = reduceDynamicBlur,
                        freezeGlassGeometry = { true },
                        onClick = {},
                    )
                } else {
                    Spacer(Modifier.size(QUICK_ACTION_SIZE))
                }
                if (quickActions) {
                    QuickAction(
                        icon = painterResource(R.drawable.ic_logo),
                        iconSize = DpSize(26.dp, 26.dp),
                        contentDescription = stringResource(R.string.lock_screen_open_app),
                        active = false,
                        haze = haze,
                        backdrop = backdrop,
                        palette = palette,
                        useWaveGlass = useWaveGlass,
                        reduceDynamicBlur = reduceDynamicBlur,
                        freezeGlassGeometry = { true },
                        onClick = {},
                    )
                } else {
                    Spacer(Modifier.size(QUICK_ACTION_SIZE))
                }
            }
        }

        HomeIndicator(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp),
        )
    }
}

@Composable
private fun clockTop(): Dp =
    WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 42.dp

@Composable
private fun LockScreenSleeve(
    song: Song,
    isPlaying: Boolean,
    width: Dp,
    height: Dp,
    largeClock: Boolean,
    clockScale: Float,
    lyricsOpen: Boolean,
    cardTop: Dp,
    reduceDynamicBlur: Boolean,
    chrome: @Composable (haze: HazeState, backdrop: Backdrop, palette: MeshPalette) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val haze = remember { HazeState() }
    val lockBackdrop = rememberLayerBackdrop()
    val remoteArt = PlayerPlatform.host.rememberRemoteArtworkUrl(song)
    val artworkUrl = remoteArt.artworkAt(PLAYER_ART_PX)
    val blur = rememberFullArtworkBlurImage(remoteArt, PLAYER_ART_PX)
    val tallArtwork by AppSettings.lockScreenTallArtwork.collectAsStateWithLifecycle()
    val animatedArtwork by AppSettings.lockScreenAnimatedArtwork.collectAsStateWithLifecycle()
    val canvas = rememberLockScreenCanvasArtwork(song).takeIf { animatedArtwork }
    val clip = remember(canvas, width) { canvas?.lockScreenRendition(width) }
    val spotify = clip?.source == CanvasSource.SPOTIFY
    var clipAspect by remember(clip?.url) { mutableFloatStateOf(0f) }
    var clipRendered by remember(clip?.url) { mutableStateOf(false) }
    val clipShowing = clip != null && clipRendered
    val stillAlpha by animateFloatAsState(if (clipShowing) 0f else 1f, tween(450), label = "lockStill")

    val stillHeight = if (tallArtwork) width * 4f / 3f else width
    val clipPortrait = clipAspect > 0f && clipAspect < 1f
    val clipHeight = when {
        spotify -> height
        clipPortrait -> minOf(width / clipAspect, height * 0.8f)
        else -> width
    }
    val stillTop = artTop(cardTop, height, stillHeight)
    val clipTop = artTop(cardTop, height, clipHeight)
    var liveFrame by remember(clip?.url) { mutableStateOf<ImageBitmap?>(null) }
    val followClip = clip != null && !spotify
    val backdropFrame = liveFrame.takeIf { followClip && clipShowing }
    val palette = rememberArtworkColors(remoteArt, backdropFrame)
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val clampedClockScale = clockScale.coerceIn(1.0f, 1.7f)
    val topBlurHeight = statusTop + if (largeClock) (168f + (clampedClockScale - 1f) * 90f).dp else 96.dp

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .hazeSource(haze)
                .then(if (isGlassSupported() && !reduceDynamicBlur) Modifier.layerBackdrop(lockBackdrop) else Modifier),
        ) {
            SleeveBackdrop(blur, backdropFrame, Modifier.fillMaxSize())
            if (stillAlpha > 0f && artworkUrl != null) {
                AsyncImage(
                    model = lockScreenCoverRequest(context, remoteArt).build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .offset(y = stillTop)
                        .fillMaxWidth()
                        .height(stillHeight)
                        .graphicsLayer {
                            alpha = stillAlpha
                            compositingStrategy = CompositingStrategy.Offscreen
                        }
                        .edgeFade(top = ART_TOP_FADE_FRACTION, bottom = ART_FADE_FRACTION),
                )
            }
            if (clip != null) {
                val clipBox = if (spotify) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier
                        .offset(y = clipTop)
                        .fillMaxWidth()
                        .height(clipHeight)
                }
                CanvasArtworkPlayer(
                    canvas = clip,
                    isPlaying = isPlaying,
                    contentMode = CanvasContentMode.CROP,
                    onAspectRatioChanged = { clipAspect = it },
                    portraitRevealBounds = with(density) { IntSize(width.roundToPx(), height.roundToPx()) },
                    onRenderedChanged = { clipRendered = it },
                    frameCapturePx = if (followClip) LIVE_BACKDROP_CAPTURE_PX else 0,
                    refreshFrameEveryMs = LIVE_BACKDROP_REFRESH_MS.takeIf { followClip && isPlaying },
                    onFrameCaptured = { if (followClip) liveFrame = it },
                    bottomFade = if (spotify) 0f else ART_FADE_FRACTION * (width / clipHeight).coerceAtMost(1f),
                    modifier = clipBox,
                )
                if (!spotify && clipShowing) {
                    val clipTopPx = with(density) { clipTop.toPx() }
                    val fadePx = with(density) { (clipHeight * ART_TOP_FADE_FRACTION).toPx() }
                    SleeveBackdrop(
                        blur,
                        backdropFrame,
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            .drawWithContent {
                                drawContent()
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        colorStops = Array(FADE_CURVE_STOPS + 1) { i ->
                                            val t = i / FADE_CURVE_STOPS.toFloat()
                                            t to Color.Black.copy(alpha = 1f - smootherStep(t))
                                        },
                                        startY = clipTopPx,
                                        endY = clipTopPx + fadePx,
                                    ),
                                    blendMode = BlendMode.DstIn,
                                )
                            },
                    )
                }
            }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .height(topBlurHeight)
                .lockGlass(haze, edgeBlurStyle) {
                    mask = Brush.verticalGradient(0f to Color.Black, 0.55f to Color.Black.copy(alpha = 0.6f), 1f to Color.Transparent)
                }
                .background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.32f), 1f to Color.Transparent)),
        )

        if (spotify && clipShowing) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(height * 0.42f)
                    .lockGlass(haze, edgeBlurStyle) {
                        mask = Brush.verticalGradient(0f to Color.Transparent, 0.45f to Color.Black, 1f to Color.Black)
                    }
                    .background(Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.38f))),
            )
        }

        val lyricsBlur by animateFloatAsState(
            targetValue = if (lyricsOpen) 1f else 0f,
            animationSpec = tween(if (lyricsOpen) 380 else 280, easing = FastOutSlowInEasing),
            label = "lockLyricsBlur",
        )
        if (lyricsBlur > 0f) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = lyricsBlur }
                    .lockGlass(haze, lyricsBlurStyle)
                    .background(Color.Black.copy(alpha = 0.22f)),
            )
        }

        chrome(haze, lockBackdrop, palette)
    }
}

@Composable
private fun SleeveBackdrop(blur: ImageBitmap?, frame: ImageBitmap?, modifier: Modifier = Modifier) {
    Box(modifier) {
        FullArtworkBlurBackdrop(blur, Modifier.fillMaxSize())
        val frameAlpha by animateFloatAsState(if (frame != null) 1f else 0f, tween(450), label = "lockLiveBackdrop")
        var shown by remember { mutableStateOf<ImageBitmap?>(null) }
        if (frame != null) shown = frame
        val bitmap = shown
        if (bitmap != null && frameAlpha > 0f) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = frameAlpha
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            val radius = LIVE_BACKDROP_BLUR.toPx()
                            renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
                        }
                        clip = true
                    },
            ) {
                val scale = maxOf(size.width / bitmap.width, size.height / bitmap.height)
                val w = bitmap.width * scale
                val h = bitmap.height * scale
                drawImage(
                    image = bitmap,
                    dstOffset = IntOffset(((size.width - w) / 2).roundToInt(), ((size.height - h) / 2).roundToInt()),
                    dstSize = IntSize(w.roundToInt(), h.roundToInt()),
                    filterQuality = FilterQuality.Low,
                )
                drawRect(Color.Black.copy(alpha = 0.3f))
            }
        }
    }
}

private val lyricsBlurStyle = HazeStyle(
    backgroundColor = Color.Transparent,
    tints = emptyList(),
    blurRadius = 56.dp,
    noiseFactor = 0f,
    fallbackTint = HazeTint(Color.Black.copy(alpha = 0.55f)),
)

@OptIn(ExperimentalHazeApi::class)
private fun Modifier.lockGlass(
    haze: HazeState,
    style: HazeStyle,
    block: (HazeEffectScope.() -> Unit)? = null,
): Modifier = optimizedHazeEffect(haze, style) {
    canDrawArea = { true }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) blurEnabled = true
    block?.invoke(this)
}

private val edgeBlurStyle = HazeStyle(
    backgroundColor = Color.Transparent,
    tints = emptyList(),
    blurRadius = 36.dp,
    noiseFactor = 0f,
    fallbackTint = HazeTint(Color.Black.copy(alpha = 0.25f)),
)

/**
 * Album-art-matched liquid glass surface for the lock screen media dock and quick action buttons.
 */
@Composable
private fun Modifier.lockScreenArtworkGlass(
    shape: CornerBasedShape,
    palette: MeshPalette,
    haze: HazeState,
    backdrop: Backdrop,
    useWaveGlass: Boolean,
    reduceDynamicBlur: Boolean,
    freezeGeometry: () -> Boolean = { false },
    blurRadiusDp: Float = 16f,
    isQuickAction: Boolean = false,
): Modifier {
    val rawPrimary = palette.colors.getOrElse(0) { Color(0xFF5D4632) }
    val rawSecondary = palette.colors.getOrElse(1) { rawPrimary }
    val dominant by animateColorAsState(rawPrimary, tween(650), label = "lockDockPrimary")
    val secondary by animateColorAsState(rawSecondary, tween(650), label = "lockDockSecondary")
    val darkCore = remember(dominant, secondary) {
        lerpColor(Color(0xFF101014), lerpColor(dominant, secondary, 0.35f), 0.36f)
    }
    val edgeGlow = remember(dominant, secondary) {
        lerpColor(lerpColor(dominant, secondary, 0.5f), Color.White, 0.22f)
    }
    val washBrush = remember(darkCore, dominant, edgeGlow, isQuickAction) {
        if (isQuickAction) {
            Brush.verticalGradient(
                0.00f to Color.White.copy(alpha = 0.14f),
                0.48f to darkCore.copy(alpha = 0.30f),
                1.00f to edgeGlow.copy(alpha = 0.22f),
            )
        } else {
            Brush.verticalGradient(
                0.00f to Color.White.copy(alpha = 0.12f),
                0.24f to darkCore.copy(alpha = 0.30f),
                0.72f to darkCore.copy(alpha = 0.44f),
                1.00f to edgeGlow.copy(alpha = 0.26f),
            )
        }
    }
    val rimBrush = remember(edgeGlow, isQuickAction) {
        Brush.verticalGradient(
            0.00f to Color.White.copy(alpha = if (isQuickAction) 0.38f else 0.44f),
            0.42f to Color.White.copy(alpha = 0.12f),
            0.80f to edgeGlow.copy(alpha = 0.18f),
            1.00f to edgeGlow.copy(alpha = if (isQuickAction) 0.32f else 0.40f),
        )
    }
    val liquidIntensity by AppSettings.liquidGlassIntensity.collectAsStateWithLifecycle()
    val v3Blur by AppSettings.opticalGlassV3Blur.collectAsStateWithLifecycle()
    val v3Depth by AppSettings.opticalGlassV3Depth.collectAsStateWithLifecycle()
    if (useWaveGlass && !reduceDynamicBlur && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val spec = remember(isQuickAction, liquidIntensity, v3Blur, v3Depth) {
            if (isQuickAction) {
                OpticalGlassV3Spec.adaptivePlayerControl(
                    isHero = false,
                    intensity = liquidIntensity,
                    blurStrength = v3Blur,
                    isTopBar = false,
                    depthStrength = v3Depth,
                )
            } else {
                OpticalGlassV3Spec.adaptivePlayerCard(
                    intensity = liquidIntensity,
                    blurStrength = v3Blur,
                    depthStrength = v3Depth,
                )
            }
        }
        return this.opticalGlassV3(
            backdrop = backdrop,
            shape = shape,
            spec = spec,
            activeTint = edgeGlow.copy(alpha = if (isQuickAction) 0.14f else 0.18f),
            adaptiveScrimColor = darkCore.copy(alpha = if (isQuickAction) 0.34f else 0.42f),
            castsShadow = true,
            freezeGeometry = freezeGeometry,
        )
    }
    val density = LocalDensity.current
    val glassBase = if (isGlassSupported() && !reduceDynamicBlur) {
        val blurPx = with(density) { blurRadiusDp.dp.toPx() } * DOCK_GLASS_SCALE
        val lensHeightPx = with(density) { (if (isQuickAction) 10f else 18f).dp.toPx() } * DOCK_GLASS_SCALE
        val lensAmountPx = with(density) { (if (isQuickAction) 16f else 28f).dp.toPx() } * DOCK_GLASS_SCALE
        this
            .clip(shape)
            .drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    colorControls(saturation = 1.48f)
                    blur(blurPx)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        lens(
                            refractionHeight = lensHeightPx,
                            refractionAmount = lensAmountPx,
                            depthEffect = true,
                            chromaticAberration = true,
                        )
                    }
                },
                highlight = null,
                onDrawSurface = {
                    drawRect(brush = washBrush, size = size)
                },
                backdropScale = DOCK_GLASS_SCALE,
                frozen = freezeGeometry,
            )
    } else {
        val fallbackStyle = remember(darkCore, isQuickAction) {
            HazeStyle(
                backgroundColor = Color.Transparent,
                tints = listOf(HazeTint(darkCore.copy(alpha = if (isQuickAction) 0.42f else 0.46f))),
                blurRadius = if (isQuickAction) 22.dp else 28.dp,
                noiseFactor = 0f,
                fallbackTint = HazeTint(darkCore.copy(alpha = if (isQuickAction) 0.68f else 0.72f)),
            )
        }
        this
            .clip(shape)
            .lockGlass(haze, fallbackStyle)
            .background(washBrush, shape)
    }
    return glassBase.border(0.85.dp, rimBrush, shape)
}

private fun Modifier.edgeFade(top: Float, bottom: Float): Modifier = drawWithContent {
    drawContent()
    val stops = Array(FADE_CURVE_STOPS + 1) { i ->
        val t = i / FADE_CURVE_STOPS.toFloat()
        t to Color.Black.copy(alpha = 1f - smootherStep(t))
    }
    drawRect(
        brush = Brush.verticalGradient(colorStops = stops, startY = size.height * (1f - bottom), endY = size.height),
        blendMode = BlendMode.DstIn,
    )
    drawRect(
        brush = Brush.verticalGradient(colorStops = stops, startY = size.height * top, endY = 0f),
        blendMode = BlendMode.DstIn,
    )
}

@Composable
private fun LockScreenChrome(
    song: Song,
    controller: MediaController?,
    isPlaying: Boolean,
    isLoading: Boolean,
    position: PlaybackPosition,
    durationMs: Long,
    hasNext: Boolean,
    lyricsOpen: Boolean,
    onToggleLyrics: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    haze: HazeState,
    backdrop: Backdrop,
    palette: MeshPalette,
    seekbarStyle: ProgressBarStyle,
    useWaveGlass: Boolean,
    clockScale: Float,
    reduceDynamicBlur: Boolean,
    freezeGlassGeometry: () -> Boolean,
    largeClock: Boolean,
    quickActions: Boolean,
    torchAvailable: Boolean,
    torchOn: Boolean,
    onToggleTorch: () -> Unit,
    onOpenApp: () -> Unit,
    onCardTop: (Dp) -> Unit,
    swipe: LockScreenTrackSwipe,
) {
    val density = LocalDensity.current
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .widthIn(max = 520.dp)
                .fillMaxSize()
                .padding(bottom = 27.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            Box(Modifier.weight(1f).fillMaxWidth()) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = !lyricsOpen,
                    enter = fadeIn(tween(320)),
                    exit = fadeOut(tween(200)),
                    modifier = Modifier.align(Alignment.TopCenter),
                ) {
                    LockScreenClock(
                        large = largeClock,
                        clockScale = clockScale,
                        useWaveGlass = useWaveGlass,
                        haze = haze,
                        backdrop = backdrop,
                        reduceDynamicBlur = reduceDynamicBlur,
                        modifier = Modifier.padding(top = clockTop()),
                    )
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = lyricsOpen,
                    enter = fadeIn(tween(320)),
                    exit = fadeOut(tween(200)),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    val lyrics = rememberLockScreenLyrics(song, durationMs)
                    LockScreenLyrics(
                        lines = lyrics.lines,
                        trackKey = song.videoId,
                        looking = !lyrics.checked,
                        position = position,
                        isPlaying = isPlaying,
                        onSeek = { controller?.seekTo(it) },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = statusTop)
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            .drawWithContent {
                                drawContent()
                                val top = LYRICS_FADE_TOP.toPx().coerceAtMost(size.height / 2)
                                val bottom = LYRICS_FADE_BOTTOM.toPx().coerceAtMost(size.height / 2)
                                val stops = Array(FADE_CURVE_STOPS + 1) { i ->
                                    val t = i / FADE_CURVE_STOPS.toFloat()
                                    t to Color.Black.copy(alpha = smootherStep(t))
                                }
                                drawRect(
                                    Brush.verticalGradient(colorStops = stops, startY = 0f, endY = top),
                                    topLeft = Offset.Zero,
                                    size = Size(size.width, top),
                                    blendMode = BlendMode.DstIn,
                                )
                                drawRect(
                                    Brush.verticalGradient(colorStops = stops, startY = size.height, endY = size.height - bottom),
                                    topLeft = Offset(0f, size.height - bottom),
                                    size = Size(size.width, bottom),
                                    blendMode = BlendMode.DstIn,
                                )
                            }
                            .padding(horizontal = LYRICS_SIDE_PADDING),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            MediaCard(
                song = song,
                controller = controller,
                isPlaying = isPlaying,
                isLoading = isLoading,
                positionMs = { position.positionMs },
                durationMs = durationMs,
                hasNext = hasNext,
                onOpenAudioOutput = onOpenAudioOutput,
                palette = palette,
                seekbarStyle = seekbarStyle,
                swipe = swipe,
                haze = haze,
                backdrop = backdrop,
                useWaveGlass = useWaveGlass,
                reduceDynamicBlur = reduceDynamicBlur,
                freezeGlassGeometry = freezeGlassGeometry,
                modifier = Modifier
                    .padding(horizontal = 13.dp)
                    .onGloballyPositioned { onCardTop(with(density) { it.positionInParent().y.toDp() }) },
            )
            Spacer(Modifier.height(19.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 49.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                QuickAction(
                    icon = rememberVectorPainter(BitChordIcons.LyricsQuoteMarks),
                    iconSize = DpSize(24.dp, 24.dp),
                    contentDescription = stringResource(R.string.lock_screen_lyrics),
                    active = lyricsOpen,
                    haze = haze,
                    backdrop = backdrop,
                    palette = palette,
                    useWaveGlass = useWaveGlass,
                    reduceDynamicBlur = reduceDynamicBlur,
                    freezeGlassGeometry = freezeGlassGeometry,
                    onClick = onToggleLyrics,
                )
                if (quickActions && torchAvailable) {
                    QuickAction(
                        iconSize = DpSize(22.dp, 22.dp),
                        icon = rememberVectorPainter(if (torchOn) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff),
                        contentDescription = stringResource(R.string.lock_screen_flashlight),
                        active = torchOn,
                        haze = haze,
                        backdrop = backdrop,
                        palette = palette,
                        useWaveGlass = useWaveGlass,
                        reduceDynamicBlur = reduceDynamicBlur,
                        freezeGlassGeometry = freezeGlassGeometry,
                        onClick = onToggleTorch,
                    )
                } else {
                    Spacer(Modifier.size(QUICK_ACTION_SIZE))
                }
                if (quickActions) {
                    QuickAction(
                        icon = painterResource(R.drawable.ic_logo),
                        iconSize = DpSize(26.dp, 26.dp),
                        contentDescription = stringResource(R.string.lock_screen_open_app),
                        active = false,
                        haze = haze,
                        backdrop = backdrop,
                        palette = palette,
                        useWaveGlass = useWaveGlass,
                        reduceDynamicBlur = reduceDynamicBlur,
                        freezeGlassGeometry = freezeGlassGeometry,
                        onClick = onOpenApp,
                    )
                } else {
                    Spacer(Modifier.size(QUICK_ACTION_SIZE))
                }
            }
        }
    }
}

@Composable
private fun LockScreenClock(
    large: Boolean,
    clockScale: Float,
    useWaveGlass: Boolean,
    haze: HazeState?,
    backdrop: Backdrop?,
    reduceDynamicBlur: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            delay((60 - now.second) * 1000L - now.nano / 1_000_000L + 50L)
        }
    }
    val locale = Locale.getDefault()
    val timeFormat = remember(locale) {
        DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(context)) "H:mm" else "h:mm", locale)
    }
    val dateFormat = remember(locale, large) {
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEMMMd"), locale)
    }
    val family = MaterialTheme.typography.titleLarge.fontFamily
    if (large) {
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = now.format(dateFormat),
                style = TextStyle(fontFamily = family, fontSize = 23.sp, fontWeight = FontWeight.W700, letterSpacing = 0.sp),
                color = Color.White.copy(alpha = 0.84f),
                modifier = Modifier.additiveChrome(true),
            )
            val timeStyle = TextStyle(
                fontFamily = family,
                fontSize = 104.sp,
                lineHeight = 104.sp,
                fontWeight = FontWeight.W800,
                letterSpacing = (-2).sp,
                fontFeatureSettings = CLOCK_FEATURES,
                lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
            )
            if (haze != null) {
                GlassText(
                    text = now.format(timeFormat),
                    style = timeStyle,
                    clockScale = clockScale,
                    useWaveGlass = useWaveGlass,
                    haze = haze,
                    backdrop = backdrop,
                    reduceDynamicBlur = reduceDynamicBlur,
                    modifier = Modifier.padding(top = LARGE_CLOCK_GAP),
                )
            } else {
                Text(now.format(timeFormat), style = timeStyle, color = Color.White)
            }
        }
        return
    }
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        Text(
            text = now.format(timeFormat),
            style = TextStyle(
                fontFamily = family,
                fontSize = 25.sp,
                fontWeight = FontWeight.W800,
                letterSpacing = (-0.2).sp,
                fontFeatureSettings = CLOCK_FEATURES,
            ),
            color = Color.White.copy(alpha = 0.86f),
            modifier = Modifier.additiveChrome(true),
        )
        Spacer(Modifier.width(22.dp))
        Text(
            text = now.format(dateFormat),
            style = TextStyle(fontFamily = family, fontSize = 25.sp, fontWeight = FontWeight.W700, letterSpacing = (-0.2).sp),
            color = LockScreenVibrantChromeInk,
            modifier = Modifier.lockScreenVibrantChrome(true),
        )
    }
}

@Composable
private fun GlassText(
    text: String,
    style: TextStyle,
    clockScale: Float,
    useWaveGlass: Boolean,
    haze: HazeState,
    backdrop: Backdrop?,
    reduceDynamicBlur: Boolean,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val fonts = LocalFontFamilyResolver.current
    val clampedScale = clockScale.coerceIn(1.0f, 1.7f)
    val typeface = remember(style.fontFamily, style.fontWeight, fonts) {
        fonts.resolve(style.fontFamily, style.fontWeight ?: FontWeight.Normal).value as? Typeface
    }
    val glyphs = remember(text, style, clampedScale, typeface, density) {
        val fontSizePx = with(density) { style.fontSize.toPx() }
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = fontSizePx
            if (style.letterSpacing.isSp && style.fontSize.isSp) letterSpacing = style.letterSpacing.value / style.fontSize.value
            fontFeatureSettings = style.fontFeatureSettings
        }
        val outline = android.graphics.Path()
        paint.getTextPath(text, 0, text.length, 0f, 0f, outline)
        if (clampedScale > 1.001f) {
            val scaleMatrix = android.graphics.Matrix().apply { setScale(1f, clampedScale) }
            outline.transform(scaleMatrix)
        }
        val ink = RectF()
        outline.computeBounds(ink, true)
        outline.offset(-ink.left, -ink.top)
        GlassGlyphs(
            outline.asComposePath(),
            IntSize(ceil(ink.width()).toInt().coerceAtLeast(1), ceil(ink.height()).toInt().coerceAtLeast(1)),
        )
    }
    val shape = remember(glyphs) { GenericShape { _, _ -> addPath(glyphs.path) } }
    val size = with(density) { DpSize(glyphs.size.width.toDp(), glyphs.size.height.toDp()) }
    val useLiveGlass = backdrop != null && isGlassSupported() && !reduceDynamicBlur
    val clockSurfaceWash = remember(useWaveGlass) {
        if (useWaveGlass) {
            Brush.verticalGradient(
                0.00f to Color.White.copy(alpha = 0.28f),
                0.28f to Color.White.copy(alpha = 0.08f),
                0.68f to Color.White.copy(alpha = 0.12f),
                1.00f to Color.White.copy(alpha = 0.34f),
            )
        } else {
            Brush.verticalGradient(
                0.00f to Color.White.copy(alpha = 0.38f),
                0.50f to Color.White.copy(alpha = 0.22f),
                1.00f to Color.White.copy(alpha = 0.36f),
            )
        }
    }
    val clockRimBrush = remember(useWaveGlass) {
        if (useWaveGlass) {
            Brush.verticalGradient(
                0.00f to Color.White.copy(alpha = 0.72f),
                0.22f to Color.White.copy(alpha = 0.24f),
                0.50f to Color.White.copy(alpha = 0.08f),
                0.78f to Color.White.copy(alpha = 0.24f),
                1.00f to Color.White.copy(alpha = 0.62f),
            )
        } else {
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.45f),
                0.5f to Color.White.copy(alpha = 0.1f),
                1f to Color.White.copy(alpha = 0.26f),
            )
        }
    }
    Box(modifier.size(size)) {
        Canvas(
            Modifier
                .matchParentSize()
                .graphicsLayer {
                    translationY = 2.dp.toPx()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val radius = 10.dp.toPx()
                        renderEffect = BlurEffect(radius, radius, TileMode.Decal)
                    }
                },
        ) { drawPath(glyphs.path, Color.Black.copy(alpha = if (useWaveGlass) 0.22f else 0.18f)) }
        val glassModifier = if (useLiveGlass && backdrop != null) {
            val blurPx = with(density) { (if (useWaveGlass) 4.dp else 10.dp).toPx() }
            val lensHeightPx = with(density) { (if (useWaveGlass) 12.dp else 8.dp).toPx() }
            val lensAmountPx = with(density) { (if (useWaveGlass) 22.dp else 14.dp).toPx() }
            Modifier
                .matchParentSize()
                .clip(shape)
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { RoundedCornerShape(0.dp) },
                    effects = {
                        colorControls(saturation = if (useWaveGlass) 1.52f else 1.38f)
                        blur(blurPx)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            lens(
                                refractionHeight = lensHeightPx,
                                refractionAmount = lensAmountPx,
                                depthEffect = true,
                                chromaticAberration = true,
                            )
                        }
                    },
                    highlight = null,
                    onDrawSurface = {
                        drawRect(brush = clockSurfaceWash, size = this.size)
                    },
                    backdropScale = 0.65f,
                )
        } else {
            Modifier
                .matchParentSize()
                .clip(shape)
                .lockGlass(haze, clockGlassStyle)
        }
        Box(glassModifier)
        Box(
            Modifier
                .matchParentSize()
                .additiveChrome(true)
                .clip(shape),
        ) {
            Canvas(
                Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            val radius = (if (useWaveGlass) 2.2.dp else 3.dp).toPx()
                            renderEffect = BlurEffect(radius, radius, TileMode.Decal)
                        }
                    },
            ) {
                drawPath(
                    glyphs.path,
                    brush = clockRimBrush,
                    style = Stroke(width = (if (useWaveGlass) 3.4.dp else 3.dp).toPx()),
                )
            }
        }
    }
}

private class GlassGlyphs(val path: Path, val size: IntSize)

private val clockGlassStyle = HazeStyle(
    backgroundColor = Color.Transparent,
    tints = listOf(HazeTint(Color.White.copy(alpha = 0.38f))),
    blurRadius = 14.dp,
    noiseFactor = 0f,
    fallbackTint = HazeTint(Color.White.copy(alpha = 0.6f)),
)

@Composable
private fun MediaCard(
    song: Song,
    controller: MediaController?,
    isPlaying: Boolean,
    isLoading: Boolean,
    positionMs: () -> Long,
    durationMs: Long,
    hasNext: Boolean,
    onOpenAudioOutput: () -> Unit,
    palette: MeshPalette,
    seekbarStyle: ProgressBarStyle,
    swipe: LockScreenTrackSwipe,
    haze: HazeState,
    backdrop: Backdrop,
    useWaveGlass: Boolean,
    reduceDynamicBlur: Boolean,
    freezeGlassGeometry: () -> Boolean,
    modifier: Modifier = Modifier,
) {
    val signedIn = BitChordApplication.authStore.isSignedIn
    val likeOverrides by LikeState.overrides.collectAsStateWithLifecycle()
    val liked = likeOverrides[song.videoId] == LikeStatus.LIKE

    LockScreenNowPlaying(
        song = song,
        isPlaying = isPlaying,
        isLoading = isLoading,
        positionMs = positionMs,
        durationMs = durationMs,
        liked = liked,
        canLike = signedIn,
        hasNext = hasNext,
        onToggleLike = {
            controller?.sendCustomCommand(SessionCommand(ACTION_TOGGLE_FAVORITE, Bundle.EMPTY), Bundle.EMPTY)
        },
        onPrevious = { controller?.seekToPrevious() },
        onPlayPause = {
            controller?.let {
                if (it.isPlaying) {
                    it.pause()
                } else {
                    if (it.playbackState == Player.STATE_ENDED) it.seekTo(0L)
                    if (it.playbackState == Player.STATE_IDLE) it.prepare()
                    it.play()
                }
            }
        },
        onNext = { controller?.seekToNextMediaItem() },
        onSeek = { controller?.seekTo(it) },
        onOpenAudioOutput = onOpenAudioOutput,
        palette = palette,
        seekbarStyle = seekbarStyle,
        swipe = swipe,
        modifier = modifier
            .lockScreenArtworkGlass(
                shape = CardShape,
                palette = palette,
                haze = haze,
                backdrop = backdrop,
                useWaveGlass = useWaveGlass,
                reduceDynamicBlur = reduceDynamicBlur,
                freezeGeometry = freezeGlassGeometry,
                blurRadiusDp = 16f,
                isQuickAction = false,
            )
            .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 12.dp),
    )
}

@Composable
private fun QuickAction(
    icon: Painter,
    iconSize: DpSize,
    contentDescription: String,
    active: Boolean,
    haze: HazeState,
    backdrop: Backdrop,
    palette: MeshPalette,
    useWaveGlass: Boolean,
    reduceDynamicBlur: Boolean,
    freezeGlassGeometry: () -> Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(QUICK_ACTION_SIZE)
            .then(
                if (active) {
                    Modifier.clip(CircleShape).background(Color.White)
                } else {
                    Modifier.lockScreenArtworkGlass(
                        shape = CircleShape,
                        palette = palette,
                        haze = haze,
                        backdrop = backdrop,
                        useWaveGlass = useWaveGlass,
                        reduceDynamicBlur = reduceDynamicBlur,
                        freezeGeometry = freezeGlassGeometry,
                        blurRadiusDp = 14f,
                        isQuickAction = true,
                    )
                },
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = if (active) Color.Black else Color.White),
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = icon,
            contentDescription = contentDescription,
            tint = if (active) Color.Black else Color.White.copy(alpha = 0.90f),
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
private fun HomeIndicator(modifier: Modifier = Modifier) {
    Box(
        modifier
            .width(140.dp)
            .height(5.dp)
            .clip(CircleShape)
            .background(Color.White),
    )
}

private class LockLyrics(val lines: List<LyricLine>?, val checked: Boolean)

@Composable
private fun rememberLockScreenLyrics(song: Song, durationMs: Long): LockLyrics {
    val context = LocalContext.current
    var result by remember(song.videoId) { mutableStateOf(LockLyrics(null, false)) }
    LaunchedEffect(song.videoId, durationMs > 0L) {
        if (!AppSettings.syncedLyrics.value || AppSettings.lyricsSources.value.isEmpty()) {
            result = LockLyrics(null, true)
            return@LaunchedEffect
        }
        val embedded = withContext(Dispatchers.IO) {
            song.localUri?.let { EmbeddedLyrics.forUri(context, it) }
        }
        if (embedded != null && EmbeddedLyrics.isSynced(embedded)) {
            result = LockLyrics(embedded, true)
            return@LaunchedEffect
        }
        if (embedded != null) result = LockLyrics(embedded, false)
        if (durationMs <= 0L) return@LaunchedEffect
        val found = withContext(Dispatchers.IO) {
            runCatching {
                val preferred = AppSettings.preferredLyricsProvider(song.videoId)
                val preferredHit = preferred?.let { source ->
                    LyricsRepository.lyrics(
                        videoId = song.videoId,
                        title = song.title,
                        artist = song.artist,
                        durationMs = durationMs,
                        album = song.albumName,
                        sources = setOf(source),
                        order = listOf(source),
                        prioritizeSyllableSync = false,
                    )
                }
                preferredHit ?: LyricsRepository.lyrics(
                    videoId = song.videoId,
                    title = song.title,
                    artist = song.artist,
                    durationMs = durationMs,
                    album = song.albumName,
                    sources = AppSettings.lyricsSources.value,
                    order = AppSettings.lyricsSourceOrder.value,
                    prioritizeSyllableSync = AppSettings.prioritizeSyllableSync.value,
                )
            }.getOrNull()
        }
        val lines = found?.lines?.takeIf { embedded == null || EmbeddedLyrics.isSynced(it) } ?: embedded ?: found?.lines
        result = LockLyrics(lines, true)
    }
    return result
}
