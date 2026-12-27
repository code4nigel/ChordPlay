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

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import com.music.bitchord.data.model.ArtistCredit
import com.music.bitchord.data.model.CreditSegment
import com.music.bitchord.data.model.creditSegments
import com.music.bitchord.ui.components.OdometerText
import com.music.bitchord.sharedui.resources.*

import org.jetbrains.compose.resources.DrawableResource
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.graphics.luminance
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.Crossfade
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.draw.alpha
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.icons.BitChordIcons
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.NerdStats
import com.music.bitchord.data.listentogether.PartyMember
import com.music.bitchord.data.settings.ProgressBarStyle
import com.music.bitchord.data.settings.TrackAnalysisState
import com.music.bitchord.data.settings.AudioQuality
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.components.optimizedHazeEffect
import dev.chrisbanes.haze.materials.HazeMaterials
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * How long the shuffle glyph ignores further taps after one lands.
 *
 * Toggling shuffle replaces the upcoming stretch of the live queue. A second
 * tap while that command is crossing the session boundary could otherwise ask
 * to undo work that has not landed yet. One tap is all a toggle can usefully
 * mean in that window, so the rest are dropped rather than queued behind it.
 */
private const val SHUFFLE_TAP_WINDOW_MS = 400L
/**
 * The same gate for AutoPlay, held longer because its work is heavier: the
 * toggle crosses to the playback service, tears down the in-flight suggestion
 * load, and then either strips AutoPlay's tracks out of the queue or goes back
 * to the network for a fresh set of them.
 */
private const val AUTOPLAY_TAP_WINDOW_MS = 700L

/**
 * "Playing from …", "Played by …" or the radio station — what the player is
 * playing *out of*, in the words the caption uses.
 */
@Composable
internal fun playbackOriginText(song: Song, playedBy: String?): String =
    playedBy?.let {
        stringResource(Res.string.played_by, it)
    } ?: song.radioName?.let {
        stringResource(Res.string.playing_radio, it)
    } ?: stringResource(
        Res.string.playing_from,
        song.playbackSource ?: song.albumName ?: stringResource(Res.string.queue),
    )

/**
 * The small caption naming what the player is playing out of — see
 * [playbackOriginText]. Tappable, back to that place.
 */
@Composable
internal fun PlaybackOriginCaption(
    text: String,
    onClick: () -> Unit,
    textAlign: TextAlign,
    /** Inside the touch target, so it widens what a finger can hit. */
    contentPadding: PaddingValues,
    textColor: Color = Color.White,
    modifier: Modifier = Modifier,
) {
    val isLight = (textColor.red * 0.299f + textColor.green * 0.587f + textColor.blue * 0.114f) > 0.5f
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(
            shadow = if (isLight) {
                Shadow(
                    color = Color.Black.copy(alpha = 0.55f),
                    offset = Offset(0f, 1f),
                    blurRadius = 4f,
                )
            } else null,
        ),
        color = textColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = textAlign,
        modifier = modifier
            .clickable(onClick = onClick)
            .padding(contentPadding),
    )
}

/**
 * The seek bar, with elapsed and remaining either side under it and
 * [centerLabel] — the quality badge — between them.
 */
@Composable
internal fun PlayerScrubber(
    /**
     * Where the handle is, read in here so the playhead's tick recomposes the
     * bar and its two times rather than the player the bar sits in.
     */
    shown: () -> Float,
    durationMs: Long,
    /** A version switch's wait, drawn along the bar — see [ThinSlider.loading]. */
    loading: Boolean,
    /** An analysed Automix handoff, drawn as a travelling sheen. */
    mixing: Boolean,
    transitionWindow: ClosedFloatingPointRange<Float>?,
    onScrub: (Float) -> Unit,
    onScrubFinished: () -> Unit,
    centerLabel: @Composable BoxScope.() -> Unit = {},
) {
    val shown = shown()
    val haptics = rememberHaptics()
    var lastScrubSecond by remember { mutableLongStateOf(-1L) }
    // Held as a State and read only inside the bar's draw: the blend republishes
    // every fade tick, and collecting it by value here would recompose the
    // scrubber and its labels thirty times a second for a change only the
    // canvas needs.
    val mixBlend = PlayerSettings.smartMixBlend.collectAsStateWithLifecycle()
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val disableInfiniteLoops by PlayerSettings.disableInfiniteLoops.collectAsStateWithLifecycle()
    // One clock for the bar and the "Mixing" label, so they breathe on the same beat.
    val mixPulse = rememberMixPulse({ mixBlend.value }, enabled = !reduceAnimation && !disableInfiniteLoops)
    Column(Modifier.fillMaxWidth()) {
        ThinSlider(
            value = shown,
            onValueChange = { frac ->
                if (durationMs > 0L) {
                    val sec = (frac * durationMs / 1000L).toLong()
                    if (sec != lastScrubSecond) {
                        lastScrubSecond = sec
                        haptics.play(Haptic.Tick)
                    }
                }
                onScrub(frac)
            },
            onValueChangeFinished = {
                lastScrubSecond = -1L
                onScrubFinished()
            },
            loading = loading,
            mixing = mixing,
            mixPulse = mixPulse,
            transitionWindow = transitionWindow,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                // The slider's touch target extends well past the drawn bar,
                // so pull the labels back up under it.
                .offset(y = (-9).dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                OdometerText(
                    value = formatTime((shown * durationMs).toLong()),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.55f),
                )
                OdometerText(
                    value = "-" + formatTime(durationMs - (shown * durationMs).toLong()),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.55f),
                )
            }
            // Pinned to the box's own centre rather than squeezed into the gap
            // between the two timestamps: that gap's width changes by a digit's
            // worth every time a minute rolls over. Cross-faded with "Mixing"
            // for as long as a blend holds the bar.
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = 1f - mixPulse.cover },
            ) {
                centerLabel()
            }
            val mixingShown by remember { derivedStateOf { mixPulse.cover > 0f } }
            if (mixingShown) {
                MixingLabel(mixPulse, Modifier.align(Alignment.Center))
            }
        }
    }
}

/**
 * "Mixing", in the quality badge's place while an Automix blend runs, breathing on the same
 * beat as the bar above it. Its opacity is read in a graphics layer, so the pulse redraws the
 * label every frame without recomposing it. Plain text in the badge's own type, no icon and
 * no glow: over artwork, a white haze reads as grey fog rather than light.
 */
@Composable
private fun MixingLabel(pulse: MixPulse, modifier: Modifier = Modifier) {
    Text(
        text = stringResource(Res.string.mixing),
        modifier = modifier.graphicsLayer { alpha = pulse.cover * pulse.alpha(1f, restShare = MIXING_LABEL_REST) },
        style = MaterialTheme.typography.labelMedium.copy(
            fontWeight = FontWeight.SemiBold,
            fontSize = (MaterialTheme.typography.labelMedium.fontSize.value + 1).sp,
        ),
        color = Color.White.copy(alpha = 0.85f),
        maxLines = 1,
    )
}

/** The label dips only to half between beats: text fading further stops reading as a word. */
private const val MIXING_LABEL_REST = 0.5f

/**
 * The quality badge between the timestamps — "Lossless", "Hi-Res", a loading
 * shimmer while a lossless source is still being looked for.
 */
@Composable
internal fun PlaybackQualityLabel(
    song: Song,
    isLoading: Boolean,
    modifier: Modifier = Modifier,
) {
    val wifiQuality by PlayerSettings.audioQualityWifi.collectAsStateWithLifecycle()
    val cellularQuality by PlayerSettings.audioQualityCellular.collectAsStateWithLifecycle()
    val metered by PlayerSettings.meteredConnection.collectAsStateWithLifecycle()
    val nerdStats by NerdStats.current.collectAsStateWithLifecycle()
    // Whether this playback session is even asking for a lossless stream — the
    // same computation SourceResolver.requestForNow() makes, mirrored here so
    // "Loading lossless" only appears when a lossless fetch is actually in
    // flight, not on every buffering YouTube track.
    val effectiveQuality = if (metered == true) cellularQuality else wifiQuality
    // Whether a module is still racing YouTube for this exact track — see
    // [NerdStats.racingLossless]. YouTube can win that race and already be
    // playing while the module lookup is still running detached, and the badge
    // should keep saying "loading" through that stretch rather than going
    // blank only to possibly say "loading" again a moment later.
    val racingLossless by NerdStats.racingLossless.collectAsStateWithLifecycle()
    LosslessOrStats(
        isLoading = isLoading,
        stillRacing = song.videoId in racingLossless,
        losslessRequested = effectiveQuality == AudioQuality.LOSSLESS,
        effectiveQuality = effectiveQuality,
        nerdStats = nerdStats,
        modifier = modifier,
    )
}

/**
 * Stats for nerds, on the foot of the sleeve: the measured stream, and under
 * it what Automix's analysis is doing. Nothing at all while the setting is off.
 */
@Composable
internal fun SleeveNerdStats(song: Song, modifier: Modifier = Modifier) {
    val showNerdStats by PlayerSettings.showNerdStats.collectAsStateWithLifecycle()
    if (!showNerdStats) return
    val nerdStats by NerdStats.current.collectAsStateWithLifecycle()
    val smartFadeOn by PlayerSettings.smartFadeEnabled.collectAsStateWithLifecycle()
    val smartAnalysis by PlayerSettings.smartAnalysis.collectAsStateWithLifecycle()
    // A party doesn't mix, and doesn't analyse for one either — see
    // [com.music.bitchord.playback.CrossfadeController]. So the two flows above
    // simply stop moving there, and the stats line has to say why rather than
    // leave their last values on screen as if they still described something.
    //
    // Read off the party rather than published as a third flow: it is the same
    // fact the controller and the analyzer each read for themselves, and a
    // mirror of it could only ever disagree.
    val inParty by remember {
        PlayerPlatform.host.party.map { it.inParty }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = PlayerPlatform.host.party.value.inParty)
    // A plain white line reads fine over the usual dark tile, but a light
    // stretch of an animated cover — sky, snow, a pale sleeve — washes it out
    // entirely. The shadow costs nothing on a dark background and is what
    // keeps it legible on a bright one.
    val nerdStyle = MaterialTheme.typography.labelSmall.copy(
        shadow = Shadow(
            color = Color.Black.copy(alpha = 0.55f),
            offset = Offset(0f, 1f),
            blurRadius = 4f,
        ),
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier,
    ) {
        nerdStats?.describe()?.let { stats ->
            Text(
                text = stats,
                style = nerdStyle,
                color = Color.White.copy(alpha = 0.65f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
        // Only when Automix is actually switched on: otherwise this would
        // report on analysis nothing is going to use, which is noise rather
        // than a stat.
        if (smartFadeOn) {
            Text(
                // Both sides always named, even when they agree, so the line
                // reads the same way every time and the eye can find the half
                // it wants without re-parsing the sentence.
                text = when {
                    // Ahead of the video case because it is the broader one:
                    // in a party nothing is analysed for any song, video or
                    // not, so naming the video limitation there would describe
                    // a rule that is not the one in force.
                    inParty -> stringResource(Res.string.automix_stopped_in_party)
                    song.isVideoOrigin ->
                        stringResource(Res.string.automix_not_supported_video)
                    else -> stringResource(
                        Res.string.automix_analysis_status,
                        smartAnalysis.current.localizedLabel(),
                        smartAnalysis.next.localizedLabel(),
                    )
                },
                style = nerdStyle,
                // Dimmer than the measured line above it: that one describes
                // the audio, this one describes the app, and the ranking
                // should show.
                color = Color.White.copy(alpha = 0.5f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * Previous, play/pause, next.
 *
 * [compact] is the landscape player on a phone, where the portrait player's
 * 100dp play target is a third of the window's height on its own.
 */
@Composable
internal fun TransportRow(
    isPlaying: Boolean,
    /** While the stream resolves and buffers, the play glyph would be a lie. */
    isLoading: Boolean,
    /**
     * Lit whenever back has something to do — a track to step to, or enough
     * elapsed to restart this one. Faded and inert, not removed, while a party
     * host holds the controls: the transport keeps its shape either way.
     */
    previousEnabled: Boolean,
    nextEnabled: Boolean,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    compact: Boolean = false,
    canvasMiniProgress: () -> Float = { 0f },
) {
    val mini = canvasMiniProgress().coerceIn(0f, 1f)
    val playSize = androidx.compose.ui.unit.lerp(if (compact) 58.dp else 74.dp, 52.dp, mini)
    val playTouch = androidx.compose.ui.unit.lerp(if (compact) 76.dp else 92.dp, 64.dp, mini)
    val skipSize = androidx.compose.ui.unit.lerp(if (compact) 44.dp else PLAYER_SKIP_ICON_SIZE, 36.dp, mini)
    Row(
        modifier = Modifier.fillMaxWidth(),
        // SpaceAround, not SpaceEvenly: the outer margins take half a gap, so
        // the three buttons spread a little further apart from each other.
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TransportGlyph(
            icon = Res.drawable.ic_player_previous,
            contentDescription = stringResource(Res.string.widget_previous),
            size = skipSize,
            touchSize = PLAYER_SKIP_TOUCH_SIZE,
            heightScale = PLAYER_SKIP_HEIGHT_SCALE,
            onClick = onPrevious,
            enabled = previousEnabled,
            haptic = Haptic.SkipPrevious,
        )
        if (isLoading) {
            // Same footprint as the play/pause target — a smaller box here
            // would shunt everything below it on every load.
            Box(Modifier.size(playTouch), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(if (compact) 30.dp else 38.dp),
                )
            }
        } else {
            TransportGlyph(
                icon = if (isPlaying) Res.drawable.ic_player_pause else Res.drawable.ic_player_play,
                contentDescription = stringResource(if (isPlaying) Res.string.pause else Res.string.play),
                size = playSize,
                touchSize = playTouch,
                onClick = onPlayPause,
                onLongClick = { rect -> PlayFx.openWindow(rect) },
                haptic = if (isPlaying) Haptic.Pause else Haptic.Resume,
            )
        }
        TransportGlyph(
            icon = Res.drawable.ic_player_next,
            contentDescription = stringResource(Res.string.widget_next),
            size = skipSize,
            touchSize = PLAYER_SKIP_TOUCH_SIZE,
            heightScale = PLAYER_SKIP_HEIGHT_SCALE,
            onClick = onNext,
            enabled = nextEnabled,
            haptic = Haptic.SkipNext,
        )
    }
}

/** ThinSlider's fixed touch target at the volume bar's size: 10dp + 22dp. */
internal val VOLUME_ROW_HEIGHT = 32.dp

/** The volume bar between its two speaker glyphs. */
@Composable
internal fun VolumeRow(
    /**
     * Read inside the row, so the level's tween recomposes the row alone rather
     * than the whole player around it.
     */
    value: () -> Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.AutoMirrored.Rounded.VolumeDown,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.5f),
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        ThinSlider(
            value = value(),
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            idleHeight = 6.dp,
            activeHeight = 10.dp,
            styleOverride = ProgressBarStyle.PLAIN,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(10.dp))
        Icon(
            Icons.AutoMirrored.Rounded.VolumeUp,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.5f),
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * Coupled 3-node elastic physics environment across `[0=Lyrics, 1=Center Pill, 2=Queue]`.
 *
 * Matches [TransportFieldState]'s wave propagation so pressing or tapping Lyrics,
 * Queue, or any segment of the center capsule organically pulls, pushes, tilts, and
 * illuminates its neighbors.
 */
internal class ActionRowFieldState(
    private val scope: CoroutineScope,
    private val reduceAnimation: () -> Boolean,
) {
    val impulse = Array(3) { Animatable(0f) }
    val pushSign = FloatArray(3)

    fun triggerWave(origin: Int, strength: Float = 1f, directionalSign: Float = 0f) {
        if (reduceAnimation()) return
        for (i in 0 until 3) {
            val dist = kotlin.math.abs(i - origin)
            val weight = when (dist) {
                0 -> 1.0f
                1 -> 0.74f
                else -> 0.40f
            } * strength
            pushSign[i] = when {
                i == origin -> directionalSign
                directionalSign != 0f -> directionalSign
                i < origin -> -1f
                else -> 1f
            }
            scope.launch {
                if (dist > 0) delay(dist * 26L)
                impulse[i].stop()
                impulse[i].snapTo(0f)
                impulse[i].animateTo(
                    targetValue = weight,
                    animationSpec = tween(
                        durationMillis = 52,
                        easing = CubicBezierEasing(0.2f, 0f, 0f, 1f),
                    ),
                )
                impulse[i].animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = 0.66f,
                        stiffness = 580f,
                    ),
                )
            }
        }
    }
}

/**
 * Lyrics, the capsule, and the queue — the row both layouts end on.
 *
 * All three controls participate in a coupled elastic environment (`[0=Lyrics, 1=Pill, 2=Queue]`)
 * with borderless frosted glass droplets for Lyrics and Queue that mirror the WavePlay transport
 * droplets, plus reactive hold gravity and spring impulses across neighbors.
 */
@Composable
internal fun PlayerActionRow(
    lyricsOpen: Boolean,
    queueOpen: Boolean,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    autoplayEnabled: Boolean,
    onToggleLyrics: () -> Unit,
    onLyricsOffset: (() -> Unit)? = null,
    onToggleQueue: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleAutoplay: () -> Unit,
    onOpenOutput: () -> Unit,
    onListenTogether: () -> Unit,
    /** Opens [ListenTogetherMembersSheet] rather than settings directly. */
    onOpenListenTogetherMembers: () -> Unit,
    song: com.music.bitchord.data.model.Song? = null,
    isLoading: Boolean = false,
    isModernOrVinyl: Boolean = false,
    onOpenPipeline: (() -> Unit)? = null,
    palette: MeshPalette? = null,
    animSpeed: Float = 1.0f,
    elasticOverride: com.music.bitchord.data.settings.PlayerElasticConfig? = null,
) {
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val persistedElastic by PlayerSettings.playerElasticConfig.collectAsStateWithLifecycle()
    val elastic = elasticOverride ?: persistedElastic
    val scope = rememberCoroutineScope()
    val field = remember(scope) { ActionRowFieldState(scope) { reduceAnimation || !elastic.enabled } }
    val motionScale = if (reduceAnimation || !elastic.enabled) 0f else 1f
    val crossScale = if (motionScale > 0f && elastic.playPillInteraction) 1f else 0f
    val sLyrics = motionScale * (if (elastic.lyrics) 1f else 0f)
    val sPill = motionScale * (if (elastic.qualityPill) 1f else 0f)
    val sQueue = motionScale * (if (elastic.queue) 1f else 0f)

    val lyricsInteraction = remember { MutableInteractionSource() }
    val isLyricsPressed by lyricsInteraction.collectIsPressedAsState()

    val pillLeftInteraction = remember { MutableInteractionSource() }
    val isPillLeftPressed by pillLeftInteraction.collectIsPressedAsState()

    val pillMidInteraction = remember { MutableInteractionSource() }
    val isPillMidPressed by pillMidInteraction.collectIsPressedAsState()

    val pillRightInteraction = remember { MutableInteractionSource() }
    val isPillRightPressed by pillRightInteraction.collectIsPressedAsState()

    val queueInteraction = remember { MutableInteractionSource() }
    val isQueuePressed by queueInteraction.collectIsPressedAsState()

    val holdSpring = spring<Float>(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium)
    val deckCoupling = LocalDeckPhysicsCoupling.current

    val anyPillPressed = isPillLeftPressed || isPillMidPressed || isPillRightPressed
    LaunchedEffect(
        deckCoupling,
        isLyricsPressed,
        anyPillPressed,
        isQueuePressed,
        crossScale,
        sLyrics,
        sPill,
        sQueue,
    ) {
        deckCoupling?.let {
            it.isLyricsPressed = isLyricsPressed && crossScale > 0f && sLyrics > 0f
            it.isBottomPillPressed = anyPillPressed && crossScale > 0f && sPill > 0f
            it.isQueuePressed = isQueuePressed && crossScale > 0f && sQueue > 0f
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

    val prevOrbHold by animateFloatAsState(
        targetValue = if (deckCoupling?.isPrevPressed == true && crossScale > 0f) 1f else 0f,
        animationSpec = holdSpring,
        label = "PrevOrbHoldCoupling",
    )
    val playOrbHold by animateFloatAsState(
        targetValue = if (deckCoupling?.isPlayPressed == true && crossScale > 0f) 1f else 0f,
        animationSpec = holdSpring,
        label = "PlayOrbHoldCoupling",
    )
    val nextOrbHold by animateFloatAsState(
        targetValue = if (deckCoupling?.isNextPressed == true && crossScale > 0f) 1f else 0f,
        animationSpec = holdSpring,
        label = "NextOrbHoldCoupling",
    )
    val upperWave = (deckCoupling?.upperImpulse?.value ?: 0f) * crossScale
    val upperOrigin = deckCoupling?.upperOrigin ?: 2
    val upperDir = deckCoupling?.upperDirection ?: 0f
    val playWave = if (upperOrigin == 2) upperWave else 0f
    val prevWave = if (upperOrigin == 1) upperWave else 0f
    val nextWave = if (upperOrigin == 3) upperWave else 0f

    val holdLyrics by animateFloatAsState(if (isLyricsPressed && sLyrics > 0f) 1f else 0f, holdSpring, label = "HoldLyrics")
    val holdPill by animateFloatAsState(if (anyPillPressed && sPill > 0f) 1f else 0f, holdSpring, label = "HoldBottomPill")
    val holdQueue by animateFloatAsState(if (isQueuePressed && sQueue > 0f) 1f else 0f, holdSpring, label = "HoldQueue")

    // Expressive micro-motions for Lyrics (quote tilt) & Queue (list bounce) — crisp snappy settle
    val lyricsTiltAnim = remember { Animatable(0f) }
    val lyricsSquishAnim = remember { Animatable(1f) }
    val queueLiftAnim = remember { Animatable(0f) }
    val queueTiltAnim = remember { Animatable(0f) }

    val triggerLyricsGlyphMotion: () -> Unit = {
        if (sLyrics > 0f) {
            scope.launch {
                lyricsTiltAnim.stop()
                lyricsTiltAnim.snapTo(0f)
                lyricsTiltAnim.animateTo(-12f, tween(60, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)))
                lyricsTiltAnim.animateTo(0f, spring(dampingRatio = 0.66f, stiffness = 560f))
            }
            scope.launch {
                lyricsSquishAnim.stop()
                lyricsSquishAnim.snapTo(1f)
                lyricsSquishAnim.animateTo(0.80f, tween(60, easing = CubicBezierEasing(0.4f, 0f, 1f, 1f)))
                lyricsSquishAnim.animateTo(1f, spring(dampingRatio = 0.64f, stiffness = 540f))
            }
        }
    }

    val triggerQueueGlyphMotion: () -> Unit = {
        if (sQueue > 0f) {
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
    }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Match ChordPlayTransportDeck's 4.dp horizontal edge padding so Lyrics sits
        // directly beneath Shuffle and Queue sits directly beneath Repeat (both 48.dp touch boxes).
        val edgeInset = 4.dp
        val liftedAccents = palette?.let { rememberLiftedArtworkAccents(it) }
        val primaryAccent = liftedAccents?.primary ?: Color(0xFFFF6D5A)
        val secondaryAccent = liftedAccents?.highlight ?: primaryAccent
        val queueIcon = playerQueueIcon(
            repeatMode = repeatMode,
            shuffleEnabled = shuffleEnabled,
            autoplayEnabled = autoplayEnabled,
        )

        val w0 = field.impulse[0].value
        val w1 = field.impulse[1].value
        val w2 = field.impulse[2].value

        val lyricsShiftDp = ((if (field.pushSign[0] < 0f) -3.8f * w0 else 2.6f * w0) +
            (1.4f * holdLyrics) - (2.4f * holdPill) + (0.8f * holdQueue) -
            (1.4f * playWave) - (1.8f * prevWave) + (0.7f * nextWave) +
            (0.9f * playOrbHold) + (0.9f * prevOrbHold)) * sLyrics
        val lyricsShiftYDp = (1.6f * playWave + 1.1f * prevWave + 0.5f * nextWave -
            0.8f * playOrbHold - 0.7f * prevOrbHold) * sLyrics
        val lyricsScaleX = if (isLyricsPressed && sLyrics > 0f) {
            0.87f
        } else {
            1f + (0.11f * w0 + 0.035f * playWave + 0.04f * prevWave) * sLyrics
        }
        val lyricsScaleY = if (isLyricsPressed && sLyrics > 0f) {
            0.87f
        } else {
            1f + (-0.08f * w0 - 0.030f * playWave - 0.03f * prevWave) * sLyrics
        }
        val lyricsRotZ = (field.pushSign[0] * 3.8f * w0 - 2.4f * playWave - 2.2f * prevWave) * sLyrics

        val pillShiftDp = ((field.pushSign[1] * 3.2f * w1) -
            (2.2f * holdLyrics) + (2.2f * holdQueue) -
            (0.9f * isPillLeftPressed.compareTo(false)) +
            (0.9f * isPillRightPressed.compareTo(false)) -
            (1.6f * prevOrbHold) + (1.6f * nextOrbHold) +
            (upperDir * 2.2f * (prevWave + nextWave))) * sPill
        val pillShiftYDp = (-2.6f * playOrbHold - 1.5f * prevOrbHold - 1.5f * nextOrbHold +
            4.0f * playWave + 2.6f * (prevWave + nextWave)) * sPill
        val pillScaleX = if (anyPillPressed && sPill > 0f) {
            0.965f
        } else {
            1f + (0.040f * w1 + 0.055f * playWave + 0.032f * (prevWave + nextWave) -
                0.022f * playOrbHold - 0.012f * (prevOrbHold + nextOrbHold)) * sPill
        }
        val pillScaleY = if (anyPillPressed && sPill > 0f) {
            0.965f
        } else {
            1f + (-0.024f * w1 - 0.085f * playWave - 0.050f * (prevWave + nextWave) +
                0.044f * playOrbHold + 0.024f * (prevOrbHold + nextOrbHold)) * sPill
        }
        val pillRotZ = (field.pushSign[1] * 1.2f * w1 +
            (-1.0f * holdLyrics + 1.0f * holdQueue) +
            (-1.1f * prevOrbHold + 1.1f * nextOrbHold) +
            (upperDir * 1.5f * (prevWave + nextWave))) * sPill
        val pillFocalBias = ((-holdLyrics + holdQueue -
            0.55f * prevOrbHold + 0.55f * nextOrbHold +
            (upperDir * 0.65f * (prevWave + nextWave)) +
            if (field.pushSign[1] != 0f) field.pushSign[1] * 0.65f * w1 else 0f) * sPill)
            .coerceIn(-1f, 1f)
        val pillGlowBoost = ((w1 + 0.85f * playWave + 0.65f * (prevWave + nextWave) +
            0.55f * playOrbHold + 0.40f * (prevOrbHold + nextOrbHold)) * sPill).coerceIn(0f, 1.35f)

        val queueShiftDp = ((if (field.pushSign[2] > 0f) 3.8f * w2 else -2.6f * w2) -
            (0.8f * holdLyrics) + (2.4f * holdPill) - (1.4f * holdQueue) +
            (1.4f * playWave) + (1.8f * nextWave) - (0.7f * prevWave) -
            (0.9f * playOrbHold) - (0.9f * nextOrbHold)) * sQueue
        val queueShiftYDp = (1.6f * playWave + 1.1f * nextWave + 0.5f * prevWave -
            0.8f * playOrbHold - 0.7f * nextOrbHold) * sQueue
        val queueScaleX = if (isQueuePressed && sQueue > 0f) {
            0.87f
        } else {
            1f + (0.11f * w2 + 0.035f * playWave + 0.04f * nextWave) * sQueue
        }
        val queueScaleY = if (isQueuePressed && sQueue > 0f) {
            0.87f
        } else {
            1f + (-0.08f * w2 - 0.030f * playWave - 0.03f * nextWave) * sQueue
        }
        val queueRotZ = (field.pushSign[2] * 3.8f * w2 + 2.4f * playWave + 2.2f * nextWave) * sQueue

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = edgeInset),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BottomGlyph(
                icon = BitChordIcons.LyricsQuoteMarks,
                contentDescription = stringResource(if (lyricsOpen) Res.string.close_lyrics else Res.string.open_lyrics),
                onClick = {
                    triggerLyricsGlyphMotion()
                    if (sLyrics > 0f) {
                        field.triggerWave(origin = 0, strength = 1.0f, directionalSign = 1f)
                        if (crossScale > 0f) deckCoupling?.triggerBottomAction(origin = 0, strength = 1.0f)
                    }
                    onToggleLyrics()
                },
                onLongClick = onLyricsOffset?.let { offsetAction ->
                    {
                        triggerLyricsGlyphMotion()
                        if (sLyrics > 0f) {
                            field.triggerWave(origin = 0, strength = 1.05f, directionalSign = 1f)
                            if (crossScale > 0f) deckCoupling?.triggerBottomAction(origin = 0, strength = 1.05f)
                        }
                        offsetAction()
                    }
                },
                highlighted = lyricsOpen,
                accentColor = primaryAccent,
                secondaryAccent = secondaryAccent,
                interactionSource = lyricsInteraction,
                waveImpulse = maxOf(w0, playWave * 0.45f, prevWave * 0.45f) * sLyrics,
                shiftDp = lyricsShiftDp,
                shiftYDp = lyricsShiftYDp,
                dropletScaleX = lyricsScaleX,
                dropletScaleY = lyricsScaleY,
                containerRotZ = lyricsRotZ,
                glyphRotZ = if (sLyrics <= 0f) 0f else lyricsTiltAnim.value,
                glyphScaleY = if (sLyrics <= 0f) 1f else lyricsSquishAnim.value,
                reduceAnimation = sLyrics <= 0f,
            )
            val speed = animSpeed.coerceIn(0.5f, 2.0f)
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        translationX = pillShiftDp.dp.toPx()
                        translationY = pillShiftYDp.dp.toPx()
                        scaleX = pillScaleX
                        scaleY = pillScaleY
                        rotationZ = pillRotZ
                        clip = false
                    },
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(
                    targetState = queueOpen,
                    transitionSpec = {
                        (
                            fadeIn(
                                tween(
                                    durationMillis = (200f / speed).roundToInt().coerceIn(50, 450),
                                    delayMillis = (60f / speed).roundToInt().coerceIn(0, 150),
                                ),
                            ) togetherWith fadeOut(
                                tween(
                                    durationMillis = (140f / speed).roundToInt().coerceIn(35, 300),
                                ),
                            )
                        ).using(
                            SizeTransform(clip = false) { _, _ ->
                                spring(
                                    dampingRatio = 0.82f,
                                    stiffness = Spring.StiffnessMediumLow * speed,
                                )
                            },
                        )
                    },
                    label = "playerBottomPill",
                ) { showQueueModes ->
                    if (showQueueModes) {
                        Pill(
                            accentColor = primaryAccent,
                            secondaryAccent = secondaryAccent,
                        ) {
                            PillSegment(
                                icon = BitChordIcons.PlayerShuffle,
                                contentDescription = stringResource(
                                    if (shuffleEnabled) Res.string.shuffle_on else Res.string.shuffle_off,
                                ),
                                onClick = {
                                    if (sPill > 0f) {
                                        field.triggerWave(origin = 1, strength = 0.92f, directionalSign = -1f)
                                        if (crossScale > 0f) deckCoupling?.triggerBottomAction(origin = 1, strength = 0.95f)
                                    }
                                    onToggleShuffle()
                                },
                                highlighted = shuffleEnabled,
                                haptic = if (shuffleEnabled) Haptic.ToggleOff else Haptic.ToggleOn,
                                tapWindowMs = SHUFFLE_TAP_WINDOW_MS,
                                width = PILL_SEGMENT_WIDTH_TRIPLE,
                                accentColor = primaryAccent,
                                secondaryAccent = secondaryAccent,
                                interactionSource = pillLeftInteraction,
                            )
                            PillDivider()
                            PillSegment(
                                icon = if (repeatMode == RepeatModes.ONE) BitChordIcons.PlayerRepeatOne else BitChordIcons.PlayerRepeat,
                                label = null,
                                contentDescription = when (repeatMode) {
                                    RepeatModes.ONE -> stringResource(Res.string.repeat_one)
                                    RepeatModes.ALL -> stringResource(Res.string.repeat_all)
                                    else -> stringResource(Res.string.repeat_off)
                                },
                                onClick = {
                                    if (sPill > 0f) {
                                        field.triggerWave(origin = 1, strength = 0.95f)
                                        if (crossScale > 0f) deckCoupling?.triggerBottomAction(origin = 1, strength = 0.95f)
                                    }
                                    onCycleRepeat()
                                },
                                highlighted = repeatMode != RepeatModes.OFF,
                                haptic = when (repeatMode) {
                                    RepeatModes.OFF -> Haptic.ToggleOn
                                    RepeatModes.ONE -> Haptic.ToggleOff
                                    else -> Haptic.Select
                                },
                                width = PILL_SEGMENT_WIDTH_TRIPLE,
                                accentColor = primaryAccent,
                                secondaryAccent = secondaryAccent,
                                interactionSource = pillMidInteraction,
                            )
                            PillDivider()
                            PillSegment(
                                icon = BitChordIcons.Infinity,
                                contentDescription = stringResource(
                                    if (autoplayEnabled) Res.string.autoplay_on else Res.string.autoplay_off,
                                ),
                                onClick = {
                                    if (sPill > 0f) {
                                        field.triggerWave(origin = 1, strength = 0.92f, directionalSign = 1f)
                                        if (crossScale > 0f) deckCoupling?.triggerBottomAction(origin = 1, strength = 0.95f)
                                    }
                                    onToggleAutoplay()
                                },
                                highlighted = autoplayEnabled,
                                haptic = if (autoplayEnabled) Haptic.ToggleOff else Haptic.ToggleOn,
                                tapWindowMs = AUTOPLAY_TAP_WINDOW_MS,
                                width = PILL_SEGMENT_WIDTH_TRIPLE,
                                accentColor = primaryAccent,
                                secondaryAccent = secondaryAccent,
                                interactionSource = pillRightInteraction,
                            )
                        }
                    } else {
                        if (isModernOrVinyl && song != null && onOpenPipeline != null) {
                            ChordPlayPipelineBottomPill(
                                song = song,
                                isLoading = isLoading,
                                onOpenPipeline = {
                                    if (sPill > 0f) {
                                        field.triggerWave(origin = 1, strength = 0.9f, directionalSign = -1f)
                                        if (crossScale > 0f) deckCoupling?.triggerBottomAction(origin = 1, strength = 1.0f)
                                    }
                                    onOpenPipeline()
                                },
                                onOpenOutput = {
                                    if (sPill > 0f) {
                                        field.triggerWave(origin = 1, strength = 0.95f, directionalSign = 1f)
                                        if (crossScale > 0f) deckCoupling?.triggerBottomAction(origin = 1, strength = 1.0f)
                                    }
                                    onOpenOutput()
                                },
                                palette = palette ?: remember { MeshPalette(emptyList()) },
                                leftInteractionSource = pillLeftInteraction,
                                rightInteractionSource = pillRightInteraction,
                                focalBias = pillFocalBias,
                                highlightBoost = pillGlowBoost,
                                insideContainer = false,
                            )
                        } else {
                            OutputPartyPill(
                                onOutput = {
                                    if (sPill > 0f) {
                                        field.triggerWave(origin = 1, strength = 0.9f, directionalSign = -1f)
                                        if (crossScale > 0f) deckCoupling?.triggerBottomAction(origin = 1, strength = 1.0f)
                                    }
                                    onOpenOutput()
                                },
                                onParty = {
                                    if (sPill > 0f) {
                                        field.triggerWave(origin = 1, strength = 0.9f, directionalSign = 1f)
                                        if (crossScale > 0f) deckCoupling?.triggerBottomAction(origin = 1, strength = 1.0f)
                                    }
                                    onListenTogether()
                                },
                                onOpenMembers = {
                                    if (sPill > 0f) {
                                        field.triggerWave(origin = 1, strength = 0.9f, directionalSign = 1f)
                                        if (crossScale > 0f) deckCoupling?.triggerBottomAction(origin = 1, strength = 1.0f)
                                    }
                                    onOpenListenTogetherMembers()
                                },
                                outputInteraction = pillLeftInteraction,
                                partyInteraction = pillRightInteraction,
                            )
                        }
                    }
                }
            }
            BottomGlyph(
                icon = queueIcon,
                contentDescription = stringResource(Res.string.up_next),
                onClick = {
                    triggerQueueGlyphMotion()
                    if (sQueue > 0f) {
                        field.triggerWave(origin = 2, strength = 1.0f, directionalSign = -1f)
                        if (crossScale > 0f) deckCoupling?.triggerBottomAction(origin = 2, strength = 1.0f)
                    }
                    onToggleQueue()
                },
                highlighted = queueOpen,
                haptic = if (queueOpen) Haptic.Tap else Haptic.Expand,
                accentColor = primaryAccent,
                secondaryAccent = secondaryAccent,
                interactionSource = queueInteraction,
                waveImpulse = maxOf(w2, playWave * 0.45f, nextWave * 0.45f) * sQueue,
                shiftDp = queueShiftDp,
                shiftYDp = queueShiftYDp,
                dropletScaleX = queueScaleX,
                dropletScaleY = queueScaleY,
                containerRotZ = queueRotZ,
                glyphRotZ = if (sQueue <= 0f) 0f else queueTiltAnim.value,
                glyphOffsetYDp = if (sQueue <= 0f) 0f else queueLiftAnim.value,
                reduceAnimation = sQueue <= 0f,
            )
        }
    }
}

/**
 * Interactive settings preview combining [ChordPlayTransportDeck] and [PlayerActionRow]
 * inside a shared [DeckPhysicsCoupling] scope so toggles can be tested live.
 */
@Composable
fun ChordPlayInteractiveDeckPreview(
    isPlaying: Boolean,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    palette: MeshPalette,
    elasticConfig: com.music.bitchord.data.settings.PlayerElasticConfig,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val coupling = remember(scope) {
        DeckPhysicsCoupling(scope) { reduceAnimation || !elasticConfig.enabled || !elasticConfig.playPillInteraction }
    }
    var lyricsOpen by remember { androidx.compose.runtime.mutableStateOf(false) }
    var queueOpen by remember { androidx.compose.runtime.mutableStateOf(false) }
    val previewSong = remember {
        com.music.bitchord.data.model.Song(
            videoId = "preview_track",
            title = "Bairiya Re",
            artist = "Gursheet Khanuja",
            thumbnailUrl = null,
        )
    }
    CompositionLocalProvider(LocalDeckPhysicsCoupling provides coupling) {
        Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            ChordPlayTransportDeck(
                isPlaying = isPlaying,
                isLoading = false,
                previousEnabled = true,
                nextEnabled = true,
                onPrevious = onPrevious,
                onPlayPause = onPlayPause,
                onNext = onNext,
                shuffleEnabled = shuffleEnabled,
                repeatMode = repeatMode,
                onToggleShuffle = onToggleShuffle,
                onCycleRepeat = onCycleRepeat,
                palette = palette,
                queueOpen = queueOpen,
                elasticOverride = elasticConfig,
            )
            Spacer(Modifier.height(10.dp))
            PlayerActionRow(
                lyricsOpen = lyricsOpen,
                queueOpen = queueOpen,
                shuffleEnabled = shuffleEnabled,
                repeatMode = repeatMode,
                autoplayEnabled = true,
                onToggleLyrics = { lyricsOpen = !lyricsOpen },
                onToggleQueue = { queueOpen = !queueOpen },
                onToggleShuffle = onToggleShuffle,
                onCycleRepeat = onCycleRepeat,
                onToggleAutoplay = {},
                onOpenOutput = {},
                onListenTogether = {},
                onOpenListenTogetherMembers = {},
                song = previewSong,
                isLoading = false,
                isModernOrVinyl = true,
                onOpenPipeline = {},
                palette = palette,
                elasticOverride = elasticConfig,
            )
        }
    }
}

/**
 * Picks the 3-dot + 3-line queue glyph carrying the highest-priority active
 * mode badge (Repeat One > Repeat All > Shuffle > Autoplay > plain Queue).
 */
internal fun playerQueueIcon(
    repeatMode: Int,
    shuffleEnabled: Boolean,
    autoplayEnabled: Boolean,
): ImageVector = when {
    repeatMode == RepeatModes.ONE -> BitChordIcons.PlayerQueueRepeatOne
    repeatMode != RepeatModes.OFF -> BitChordIcons.PlayerQueueRepeat
    shuffleEnabled -> BitChordIcons.PlayerQueueShuffle
    autoplayEnabled -> BitChordIcons.PlayerQueueAutoplay
    else -> BitChordIcons.Queue
}

/**
 * Translucent circular button used for the track menu and the like control.
 *
 * [active] brightens the disc rather than only the glyph: this sits on album
 * artwork of any colour, and a white icon on a white-ish sleeve has no tint
 * change left to make. The filled heart carries the state as a shape too —
 * see [BitChordIcons.HeartFilled].
 */
@Composable
internal fun CircleGlyph(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    active: Boolean = false,
    haptic: Haptic = Haptic.Tap,
) {
    val haptics = rememberHaptics()
    val primary = MaterialTheme.colorScheme.primary
    val bgColor = if (active) primary.copy(alpha = 0.32f) else Color.Black.copy(alpha = 0.38f)
    val borderColor = if (active) primary.copy(alpha = 0.75f) else primary.copy(alpha = 0.22f)
    val iconTint = if (active) primary else Color.White.copy(alpha = 0.90f)

    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(bgColor)
            .border(width = 0.8.dp, color = borderColor, shape = CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                haptics.play(haptic)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(
            targetState = icon,
            animationSpec = tween(durationMillis = 180),
            label = "playerMenuGlyph",
        ) { glyph ->
            Icon(
                imageVector = glyph,
                contentDescription = contentDescription,
                tint = iconTint,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

/**
 * Transport / bottom glyphs. The circular clip belongs on the touch target,
 * never on the [Icon] — clipping the icon itself shaves the corners off wide
 * glyphs like fast-forward and the queue list.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TransportGlyph(
    icon: DrawableResource,
    contentDescription: String,
    size: androidx.compose.ui.unit.Dp,
    touchSize: androidx.compose.ui.unit.Dp = size,
    onClick: () -> Unit,
    onLongClick: ((Rect?) -> Unit)? = null,
    enabled: Boolean = true,
    haptic: Haptic = Haptic.Tap,
    /** Vertical squash of the glyph alone; its width and touch box are untouched. */
    heightScale: Float = 1f,
) {
    val haptics = rememberHaptics()
    var anchorRect by remember { mutableStateOf<Rect?>(null) }
    // Faded rather than hidden: the row keeps its shape at the ends of a queue.
    val alpha by animateFloatAsState(
        targetValue = if (enabled) 1f else 0.3f,
        label = "transportAlpha",
    )
    Box(
        modifier = Modifier
            .size(touchSize)
            .then(
                if (onLongClick != null) {
                    Modifier.onGloballyPositioned { c ->
                        if (c.isAttached) {
                            val origin = c.positionOnScreen()
                            anchorRect = Rect(origin.x, origin.y, origin.x + c.size.width, origin.y + c.size.height)
                        }
                    }
                } else {
                    Modifier
                },
            )
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                onClick = {
                    haptics.play(haptic)
                    onClick()
                },
                onLongClick = onLongClick?.let { longAction ->
                    {
                        haptics.play(Haptic.Expand)
                        longAction(anchorRect)
                    }
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = contentDescription,
            tint = Color.White.copy(alpha = alpha),
            modifier = Modifier
                .size(size)
                .then(if (heightScale != 1f) Modifier.graphicsLayer { scaleY = heightScale } else Modifier),
        )
    }
}

/** The skip glyphs' width, and their touch box, beside the larger play button. */
private val PLAYER_SKIP_ICON_SIZE = 53.dp
private val PLAYER_SKIP_TOUCH_SIZE = 53.dp

/**
 * The skip glyphs are drawn a little flatter than they are wide, so the pair
 * reads lower and longer next to the play button without losing any width.
 */
private const val PLAYER_SKIP_HEIGHT_SCALE = 0.85f

private val BOTTOM_ACTION_SIZE = 44.dp
private val BOTTOM_TOUCH_SIZE = 48.dp
private val BOTTOM_DROPLET_SIZE = 40.dp

/**
 * One half of the output capsule — wider than it is tall, so the capsule reads
 * as a capsule rather than as two circles that have been pushed together.
 */
// The count reserve is kept on both halves, so entering a party never makes
// the capsule lopsided or shifts the queue control beside it.
private val PILL_SEGMENT_WIDTH = 64.dp

/**
 * Segment width for the Shuffle/Repeat/Autoplay capsule, which is always
 * three icons: the two-up spacing left each glyph with room the eye read as
 * empty even at two, and a third icon at the same width just multiplied that
 * empty space instead of tightening it.
 */
private val PILL_SEGMENT_WIDTH_TRIPLE = 52.dp

/**
 * Optical sizes, not equal ones.
 *
 * Headphones is a tall, narrow glyph and Person a taller, narrower one, so
 * drawn at the same nominal size the second reads as the bigger of the two.
 * These are the numbers at which they look like a matched pair.
 */
private val PILL_EARBUDS_SIZE = 22.dp
private val PILL_PARTY_SIZE = 22.dp

/** What a segment's glyph is drawn at when it has no optical quirk to correct. */
private val PILL_ICON_SIZE = 24.dp

/** How wide a capsule of [segments] comes out, dividers included. */
private fun pillWidth(segments: Int): Dp =
    PILL_SEGMENT_WIDTH * segments + 1.dp * (segments - 1)

/**
 * A row of controls joined into one capsule.
 *
 * The join is a hairline rather than a gap, which is what makes several
 * controls read as a single object — the shape the player uses for a set of
 * choices that all answer the same question. There are two: where the sound is
 * going, and how the queue is played.
 */
@Composable
private fun Pill(
    modifier: Modifier = Modifier,
    accentColor: Color? = null,
    secondaryAccent: Color? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val secondary = secondaryAccent ?: accentColor
    val reduceDynamicBlur by PlayerSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val hazeState = LocalPlayerHazeState.current
    val pillSheen = remember(accentColor, secondary) {
        if (accentColor != null) {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.16f),
                    accentColor.copy(alpha = 0.05f),
                    Color.Transparent,
                ),
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.16f),
                    Color.White.copy(alpha = 0.04f),
                    Color.Transparent,
                ),
            )
        }
    }
    val liquidGlassSurface = PlayerPlatform.host.playerControlGlassModifier(
        shape = CircleShape,
        accentColor = accentColor ?: secondary,
        showBorder = false,
    )
    val hazeMod = if (!reduceDynamicBlur && hazeState != null) {
        Modifier.optimizedHazeEffect(
            state = hazeState,
            style = HazeMaterials.ultraThin(),
        )
    } else {
        Modifier
    }
    val surfaceModifier = if (liquidGlassSurface != null) {
        liquidGlassSurface
    } else {
        Modifier
            .clip(CircleShape)
            .then(
                if (!reduceDynamicBlur && hazeState != null) {
                    hazeMod
                } else {
                    Modifier.background(Color.Black.copy(alpha = 0.28f))
                },
            )
            .background(accentColor?.copy(alpha = 0.13f) ?: Color.White.copy(alpha = 0.09f))
            .background(pillSheen)
    }
    Row(
        modifier = modifier
            .height(BOTTOM_ACTION_SIZE)
            .then(surfaceModifier)
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = 0.82f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            ),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun PillDivider() {
    Box(
        Modifier
            .width(1.dp)
            .fillMaxHeight()
            .padding(vertical = 10.dp)
            .background(Color.White.copy(alpha = 0.14f)),
    )
}

/**
 * The two ends of "where is this playing": the output capsule.
 *
 * Both halves answer the same question and so belong to one control rather than
 * two glyphs that happen to sit side by side — headphones for which speaker the
 * sound leaves by, the party for which *people* it reaches.
 *
 * Video vs audio-only used to live here as a third segment; it now lives in
 * the player's own three-dot menu, beside Revert to original and Upgrade
 * quality — the same kind of choice, offered the same way. This capsule is
 * back to the two icons it always otherwise had, at their original spacing.
 */
@Composable
private fun OutputPartyPill(
    onOutput: () -> Unit,
    onParty: () -> Unit,
    /** Who's in it, before the settings page — see [ListenTogetherMembersSheet]. */
    onOpenMembers: () -> Unit,
    outputInteraction: MutableInteractionSource = remember { MutableInteractionSource() },
    partyInteraction: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val badge = rememberPartyBadge()
    Pill {
        PillSegment(
            icon = BitChordIcons.Earbuds,
            iconSize = PILL_EARBUDS_SIZE,
            contentDescription = stringResource(Res.string.audio_output),
            onClick = onOutput,
            interactionSource = outputInteraction,
        )
        PillDivider()
        PillSegment(
            // Person rather than Groups: the three-person glyph is drawn half
            // the height of Headphones and wider than the segment holding it,
            // so the two halves of the capsule never looked like a pair.
            icon = Icons.Rounded.Person,
            iconSize = PILL_PARTY_SIZE,
            // The count is here and nowhere else: spoken, it is the whole
            // point of the control; drawn, it would cost the capsule its
            // symmetry for something the caption below already implies.
            contentDescription = if (badge.inParty) {
                stringResource(Res.string.listen_together_open_count, badge.members)
            } else {
                stringResource(Res.string.listen_together_open)
            },
            // Already in a party, this opens who's in it rather than the
            // settings page directly; there is nothing to create or join once
            // there is a party, so [onParty] only ever fires beforehand.
            onClick = if (badge.inParty) onOpenMembers else onParty,
            highlighted = badge.inParty,
            trailingLabel = badge.members.takeIf { badge.inParty }?.toString(),
            interactionSource = partyInteraction,
        )
    }
}

/**
 * One control inside a [Pill] — [BottomGlyph]'s twin, squared off.
 *
 * Same behaviour down to the tap window, and deliberately not the same
 * composable: a glyph's highlight is a circle sized to itself, and a segment's
 * has to fill its share of the capsule edge to edge or the join stops reading
 * as one.
 */
@Composable
private fun PillSegment(
    contentDescription: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    iconSize: Dp = PILL_ICON_SIZE,
    label: String? = null,
    trailingLabel: String? = null,
    highlighted: Boolean = false,
    haptic: Haptic = Haptic.Tap,
    loading: Boolean = false,
    /** See [BottomGlyph], where the same window means the same thing. */
    tapWindowMs: Long = 0L,
    /** Per-segment override — see [OutputPartyPill]'s three-up capsule. */
    width: Dp = PILL_SEGMENT_WIDTH,
    accentColor: Color? = null,
    secondaryAccent: Color? = null,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val haptics = rememberHaptics()
    val lastTap = remember { mutableLongStateOf(-tapWindowMs) }
    val highlightState = rememberArtworkHighlightState(
        highlighted = highlighted,
        primaryAccent = accentColor,
        secondaryAccent = secondaryAccent,
    )
    val tint = highlightState.tint
    Box(
        modifier = Modifier
            .width(width)
            .height(BOTTOM_ACTION_SIZE)
            .dualShadeHighlight(
                highlightedFraction = highlightState.fraction,
                style = highlightState.style,
                circular = false,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = !loading,
            ) {
                val now = uptimeMillis()
                if (now - lastTap.longValue >= tapWindowMs) {
                    lastTap.longValue = now
                    haptics.play(haptic)
                    onClick()
                }
            }
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(
            targetState = loading,
            animationSpec = tween(durationMillis = 200),
            label = "pillSegmentLoading",
        ) { isLoading ->
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(17.dp),
                    color = tint,
                    strokeWidth = 2.dp,
                )
            } else if (icon != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Crossfade(
                        targetState = icon,
                        animationSpec = tween(durationMillis = 200),
                        label = "pillSegmentIcon",
                    ) { currentIcon ->
                        Icon(
                            imageVector = currentIcon,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(iconSize),
                        )
                    }
                    if (trailingLabel != null) {
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = trailingLabel,
                            color = tint,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            } else if (label != null) {
                Text(
                    text = label,
                    color = tint,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/**
 * The line under the transport: normally the output, and the party's name
 * whenever there is one.
 *
 * A party overrides the output rather than sitting beside it because the two
 * are not the same kind of fact. "Kushagra's Phone" answers which speaker in
 * this room; once there are four devices playing the same song, the room is no
 * longer what the listener is checking. The tap follows the label — whichever
 * one is on screen is the thing it opens.
 */
@Composable
internal fun OutputCaption(
    accountName: String?,
    onOpenOutput: () -> Unit,
    /** Who's in it, before the settings page — see [ListenTogetherMembersSheet]. */
    onOpenMembers: () -> Unit,
) {
    val badge = rememberPartyBadge()
    val outputName = rememberAudioOutputName(accountName)
    val outputFormat by PlayerPlatform.host.outputFormat.collectAsStateWithLifecycle()
    val nerdStats by NerdStats.current.collectAsStateWithLifecycle()
    // What the route is *capable* of, read off the negotiated AudioTrack —
    // the same figure the Audio Pipeline dialog states as fact, not what the
    // source merely claims.
    //
    // On its own this is a claim about the container, not about the music.
    // A float-capable route opens a float track for everything that plays
    // through it, so a 128kbps Opus scored exactly as high here as a studio
    // master and wore the same shine — which is what this used to do.
    val routeCarriesHiRes = outputFormat.carriesHiRes
    // So the stream has to be worth the container. Measured on the decoder's
    // own format rather than the source's advertised rung — the same figures
    // the Hi-Res Lossless badge below the seek bar reads, and for the same
    // reason: confirmed, not advertised.
    //
    // Both halves, because either alone says something the shine does not
    // mean. A hi-res file on the built-in speaker is capped at 16-bit before
    // it leaves the app, and a lossy stream stays lossy however wide the
    // track under it is. The shine means the device is receiving this music
    // at the quality it was sent in.
    val streamIsHiRes = nerdStats?.isHiRes == true
    val isHiResOutput = streamIsHiRes && routeCarriesHiRes
    // The host's first name, exactly as the output line already shortens the
    // account's — "Kushagra's Jam" alongside "Kushagra's Phone".
    val jamName = badge.hostFirstName
        ?.let { stringResource(Res.string.listen_together_jam, it) }
        ?: stringResource(Res.string.listen_together_jam_unnamed)
    val captionModifier = Modifier
        .fillMaxWidth(0.65f)
        .clickable { if (badge.inParty) onOpenMembers() else onOpenOutput() }
    if (!badge.inParty && isHiResOutput) {
        ShimmerText(
            text = outputName,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            ),
            modifier = captionModifier,
        )
    } else {
        Text(
            text = if (badge.inParty) jamName else outputName,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = Color.White.copy(alpha = 0.55f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = captionModifier,
        )
    }
}

/** The three fields of a party the player draws — see [OutputPartyPill]. */
private data class PartyBadge(
    val inParty: Boolean,
    val members: Int,
    val hostFirstName: String?,
)

private fun PartyUi.badge(): PartyBadge = PartyBadge(
    inParty = inParty,
    members = members.size,
    hostFirstName = members.firstOrNull(PartyMember::isHost)
        ?.displayName
        ?.trim()
        ?.split(Regex("\\s+"))
        ?.firstOrNull()
        ?.takeIf { it.isNotBlank() },
)

/**
 * Whether the host has taken control of the party this device is listening in.
 *
 * Same `distinctUntilChanged` treatment as [rememberPartyBadge], and for the
 * same reason: this answer changes about twice a party, while the state it is
 * read from is replaced every few seconds.
 *
 * @see ListenTogether.State.controlsLocked
 */
@Composable
internal fun rememberControlsLocked(): Boolean {
    val locked = remember {
        PlayerPlatform.host.party.map { it.controlsLocked }.distinctUntilChanged()
    }
    return locked
        .collectAsStateWithLifecycle(initialValue = PlayerPlatform.host.party.value.controlsLocked)
        .value
}

/**
 * [PartyBadge] as it changes, and only when it actually does.
 *
 * `distinctUntilChanged` is the point of this: the party's own state is
 * replaced on every heartbeat and every position report, none of which move any
 * of these three fields.
 */
@Composable
private fun rememberPartyBadge(): PartyBadge {
    val badges = remember {
        PlayerPlatform.host.party.map { it.badge() }.distinctUntilChanged()
    }
    return badges
        .collectAsStateWithLifecycle(initialValue = PlayerPlatform.host.party.value.badge())
        .value
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BottomGlyph(
    icon: ImageVector?,
    contentDescription: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    highlighted: Boolean = false,
    haptic: Haptic = Haptic.Tap,
    label: String? = null,
    tapWindowMs: Long = 0L,
    accentColor: Color? = null,
    secondaryAccent: Color? = null,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    waveImpulse: Float = 0f,
    shiftDp: Float = 0f,
    shiftYDp: Float = 0f,
    dropletScaleX: Float = 1f,
    dropletScaleY: Float = 1f,
    containerRotZ: Float = 0f,
    glyphRotZ: Float = 0f,
    glyphScaleY: Float = 1f,
    glyphOffsetYDp: Float = 0f,
    reduceAnimation: Boolean = false,
    insideContainer: Boolean = false,
) {
    val haptics = rememberHaptics()
    val lastTap = remember { mutableLongStateOf(-tapWindowMs) }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressGlow by animateFloatAsState(
        targetValue = if (isPressed) 1f else 0f,
        animationSpec = tween(140),
        label = "BottomGlyphPressGlow",
    )
    val highlightState = rememberArtworkHighlightState(
        highlighted = highlighted,
        primaryAccent = accentColor,
        secondaryAccent = secondaryAccent,
    )
    val primaryGlow = accentColor ?: Color(0xFFFF6D5A)
    val highGlow = secondaryAccent ?: primaryGlow
    val activeGlow = highlightState.fraction
    val effectiveWave = if (reduceAnimation) 0f else waveImpulse
    val dropletGlow = (activeGlow + 0.28f * pressGlow + 0.35f * effectiveWave).coerceIn(0f, 1.15f)
    val tint by animateColorAsState(
        targetValue = when {
            highlighted -> highlightState.style.activeIconTint
            pressGlow > 0.25f -> Color.White.copy(alpha = 0.96f)
            else -> Color.White.copy(alpha = 0.80f)
        },
        animationSpec = tween(200),
        label = "BottomGlyphTint",
    )
    Box(
        modifier = Modifier
            .size(BOTTOM_TOUCH_SIZE)
            .graphicsLayer {
                translationX = shiftDp.dp.toPx()
                translationY = shiftYDp.dp.toPx()
                rotationZ = containerRotZ
                clip = false
            }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    val now = uptimeMillis()
                    if (now - lastTap.longValue >= tapWindowMs) {
                        lastTap.longValue = now
                        haptics.play(haptic)
                        onClick()
                    }
                },
                onLongClick = onLongClick?.let {
                    {
                        haptics.play(Haptic.Expand)
                        it()
                    }
                },
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        val glyphGlassMod = if (!insideContainer) {
            PlayerPlatform.host.playerControlGlassModifier(
                shape = CircleShape,
                accentColor = accentColor ?: primaryGlow,
                showBorder = true,
                active = highlighted,
            )
        } else {
            null
        }
        if (glyphGlassMod == null && (activeGlow > 0.02f || effectiveWave > 0.02f || pressGlow > 0.02f)) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .graphicsLayer {
                        val auraScale = 0.90f + 0.20f * activeGlow + 0.26f * effectiveWave + 0.14f * pressGlow
                        scaleX = auraScale
                        scaleY = auraScale
                        alpha = (0.56f * activeGlow + 0.45f * effectiveWave + 0.34f * pressGlow).coerceIn(0f, 0.88f)
                    }
                    .background(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                primaryGlow.copy(alpha = 0.38f),
                                highGlow.copy(alpha = 0.16f),
                                Color.Transparent,
                            ),
                        ),
                        shape = CircleShape,
                    ),
            )
        }

        // Standalone circular optical glass droplet (40.dp inside 48.dp hit box)
        val dropletIdleAlpha = 0.072f * (1f - activeGlow.coerceIn(0f, 1f))
        Box(
            modifier = Modifier
                .size(BOTTOM_DROPLET_SIZE)
                .graphicsLayer {
                    scaleX = dropletScaleX
                    scaleY = dropletScaleY
                }
                .then(
                    when {
                        insideContainer -> Modifier
                            .clip(CircleShape)
                            .background(
                                color = if (highlighted || pressGlow > 0.05f || effectiveWave > 0.05f) {
                                    primaryGlow.copy(alpha = (0.34f * activeGlow + 0.16f * pressGlow + 0.14f * effectiveWave).coerceIn(0f, 0.44f))
                                } else {
                                    Color.Transparent
                                },
                                shape = CircleShape,
                            )
                        glyphGlassMod != null -> glyphGlassMod
                        else -> Modifier
                            .clip(CircleShape)
                            .background(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = (dropletIdleAlpha + 0.23f * dropletGlow).coerceIn(0f, 0.44f)),
                                        primaryGlow.copy(alpha = (0.04f + 0.32f * dropletGlow).coerceIn(0f, 0.48f)),
                                        Color.White.copy(alpha = (0.025f + 0.09f * dropletGlow).coerceIn(0f, 0.22f)),
                                    ),
                                ),
                            )
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            val glyphMod = Modifier.graphicsLayer {
                translationY = glyphOffsetYDp.dp.toPx()
                rotationZ = glyphRotZ
                scaleY = glyphScaleY
                scaleX = 1f + (1f - glyphScaleY) * 0.42f
            }
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = glyphMod.size(23.dp),
                )
            } else if (label != null) {
                Text(
                    text = label,
                    color = tint,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = glyphMod,
                )
            }
        }
    }
}

/** A credit that links somewhere, when [browseId] is known. */
internal fun Modifier.opensPage(browseId: String?, onOpen: (String) -> Unit): Modifier =
    if (browseId == null) {
        this
    } else {
        clip(LinkPressShape).clickable { onOpen(browseId) }
    }

/**
 * The press shape of anything in the player that links somewhere.
 *
 * Shared with [opensPage] so a credited name inside the artist line and a whole
 * title row above it answer a finger the same way, rather than one drawing a
 * rounded ripple and the other a square one.
 */
private val LinkPressShape = RoundedCornerShape(6.dp)

/** How fast the title/artist marquee crawls — unhurried, not a ticker. */
private const val MARQUEE_DP_PER_SEC = 26f

/** Clear air between the tail of the line and the copy chasing it round. */
private val MARQUEE_GAP = 48.dp

/** How long a line sits back at its start before the next pass — the "5 seconds" rest. */
private const val MARQUEE_REST_MS = 5_000L

/** Artist's head start is ceded to the title when both are scrolling, so they don't start as one block. */
internal const val MARQUEE_ARTIST_STAGGER_MS = 3_000L

/**
 * A single line of text that scrolls in place, only when it is too long for
 * [modifier]'s width to show in full.
 *
 * Idle text never animates — the scroll only kicks in once measurement proves
 * an ellipsis would otherwise be needed. When it does, the line is drawn twice
 * with [MARQUEE_GAP] between the copies and the pair is crawled leftwards by
 * exactly one copy-plus-gap: the trailing copy chases the leading one in from
 * the right and lands precisely where it started, so the offset reset at the
 * end of the pass falls under a copy already in position and cannot be seen.
 * The line therefore only ever travels one way — right to left, round and back
 * to its resting place — rather than bouncing back the way it came.
 *
 * A pass is: wait [startDelayMillis] (used to stagger the artist line behind
 * the title), crawl one full loop, then rest [MARQUEE_REST_MS] at the start
 * before going again. [onOverflowChange] reports whether this line is scrolling
 * at all, so a sibling line can decide whether it needs to stagger behind it.
 *
 * With [enabled] false the line is a plain ellipsised one — no copies, no
 * animation, nothing left running off screen.
 */
@Composable
internal fun MarqueeText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    startDelayMillis: Long = 0L,
    leading: (@Composable () -> Unit)? = null,
    onOverflowChange: (Boolean) -> Unit = {},
) {
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(6.dp))
        }
        if (!enabled) {
            Text(
                text = text,
                style = style,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            return@Row
        }
        BoxWithConstraints(Modifier.weight(1f, fill = false).clipToBounds()) {
            val maxWidthPx = constraints.maxWidth
            val layout = remember(text, style, maxWidthPx) {
                textMeasurer.measure(text = text, style = style, maxLines = 1, softWrap = false)
            }
            val overflowing = layout.size.width > maxWidthPx
            LaunchedEffect(overflowing) { onOverflowChange(overflowing) }

            // One whole copy plus the gap behind it: that is the distance at
            // which the second copy is sitting exactly where the first was.
            val travelPx = if (overflowing) {
                layout.size.width + with(density) { MARQUEE_GAP.roundToPx() }
            } else {
                0
            }

            val offsetX = remember { Animatable(0f) }
            LaunchedEffect(text, travelPx, startDelayMillis) {
                offsetX.snapTo(0f)
                if (travelPx <= 0) return@LaunchedEffect
                val pxPerMs = with(density) { MARQUEE_DP_PER_SEC.dp.toPx() } / 1000f
                val scrollMs = (travelPx / pxPerMs).roundToInt().coerceAtLeast(400)
                delay(startDelayMillis)
                while (true) {
                    offsetX.animateTo(-travelPx.toFloat(), tween(scrollMs, easing = LinearEasing))
                    // Invisible: the trailing copy has arrived at the leading
                    // one's starting mark, so the line is already back where
                    // this puts it.
                    offsetX.snapTo(0f)
                    delay(MARQUEE_REST_MS)
                }
            }

            Row(
                // Measured unbounded so the copies actually lay out at their
                // full width, wider than the clipped box around them — bounded,
                // the text is truncated during its own measurement and sliding
                // it sideways just moves an already-cut string.
                modifier = Modifier
                    .wrapContentWidth(align = Alignment.Start, unbounded = true)
                    .offset { IntOffset(offsetX.value.roundToInt(), 0) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MarqueeLine(text = text, style = style, color = color)
                if (overflowing) {
                    Spacer(Modifier.width(MARQUEE_GAP))
                    MarqueeLine(text = text, style = style, color = color)
                }
            }
        }
    }
}

/** One copy of a marquee's line, laid out at its full width rather than clipped. */
@Composable
private fun MarqueeLine(text: String, style: TextStyle, color: Color) {
    Text(
        text = text,
        style = style,
        color = color,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
    )
}

/**
 * The artist line: [MarqueeText] again, with every credited name in it tappable.
 *
 * ## Why not a scrolling row of links
 *
 * It was tried, and it is the obvious thing to reach for. It cannot be made to
 * work: a scroll state has to mutate to move the text, and every mutation
 * cancels whatever the finger was doing. With the crawl advancing the row every
 * frame, a tap that landed was a tap on whatever name the crawl had moved a name
 * into the finger's place — tapping "Blacha 2115" opened "Bedoes 2115". The
 * crawl also ran a scroll mutation per frame, which is what stopped a drag from
 * ever holding the row still.
 *
 * [MarqueeText] has neither problem, because it never scrolls anything. It
 * measures the string, draws it twice, and slides the pair with an
 * `Animatable` — no scroll state, no pointer interaction, and a tap lands on the
 * name that is under it. So this is that component, unchanged in every respect
 * that can be seen: same measurement, same clip, same two copies with the same
 * gap, same travel, same pace, same rest, same stagger, same ellipsis-free
 * clipping.
 *
 * The only difference is inside the copies, where the single line of text is now
 * the stretches [creditSegments] cut it into. The stretches are laid out back to
 * back with no gap of their own, so the line measures and draws the same; only
 * the stretches that are credited carry a tap target, and a credit with no
 * channel behind it carries none.
 */
@Composable
internal fun ArtistCreditsMarquee(
    /** The credit line as the source spelled it — this is what gets drawn. */
    text: String,
    credits: List<ArtistCredit>,
    style: TextStyle,
    color: Color,
    onOpenArtist: (browseId: String?, name: String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    startDelayMillis: Long = 0L,
) {
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val segments = remember(text, credits) { creditSegments(text, credits) }

    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        if (!enabled) {
            CreditLine(segments = segments, style = style, color = color, onOpenArtist = onOpenArtist)
            return@Row
        }
        BoxWithConstraints(Modifier.weight(1f, fill = false).clipToBounds()) {
            val maxWidthPx = constraints.maxWidth
            // Measured as one string, exactly as the single-line version measured
            // it, so the line starts crawling at the same moment and travels the
            // same distance.
            val layout = remember(text, style, maxWidthPx) {
                textMeasurer.measure(text = text, style = style, maxLines = 1, softWrap = false)
            }
            val overflowing = layout.size.width > maxWidthPx
            val travelPx = if (overflowing) {
                layout.size.width + with(density) { MARQUEE_GAP.roundToPx() }
            } else {
                0
            }

            val offsetX = remember { Animatable(0f) }
            LaunchedEffect(text, travelPx, startDelayMillis) {
                offsetX.snapTo(0f)
                if (travelPx <= 0) return@LaunchedEffect
                val pxPerMs = with(density) { MARQUEE_DP_PER_SEC.dp.toPx() } / 1000f
                val scrollMs = (travelPx / pxPerMs).roundToInt().coerceAtLeast(400)
                delay(startDelayMillis)
                while (true) {
                    offsetX.animateTo(-travelPx.toFloat(), tween(scrollMs, easing = LinearEasing))
                    // Invisible, for the reason the single-line version's is: the
                    // trailing copy has arrived where the leading one started.
                    offsetX.snapTo(0f)
                    delay(MARQUEE_REST_MS)
                }
            }

            Row(
                modifier = Modifier
                    .wrapContentWidth(align = Alignment.Start, unbounded = true)
                    .offset { IntOffset(offsetX.value.roundToInt(), 0) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CreditLine(segments = segments, style = style, color = color, onOpenArtist = onOpenArtist)
                if (overflowing) {
                    Spacer(Modifier.width(MARQUEE_GAP))
                    CreditLine(segments = segments, style = style, color = color, onOpenArtist = onOpenArtist)
                }
            }
        }
    }
}

/**
 * One copy of the credit line: its stretches laid end to end, each credited one
 * tappable.
 *
 * No padding and no gap around a name, because any air of the project's own
 * would be air the single-line version never had — a name's tap target is its
 * glyphs, which is what the title above it does too.
 */
@Composable
private fun CreditLine(
    segments: List<CreditSegment>,
    style: TextStyle,
    color: Color,
    onOpenArtist: (browseId: String?, name: String) -> Unit,
) {
    segments.forEach { segment ->
        val credit = segment.credit
        Text(
            text = segment.text,
            style = style,
            color = color,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            modifier = if (credit == null) {
                Modifier
            } else {
                Modifier
                    // The same shape a whole linked row presses with, so a name
                    // answers a finger the way the title above it does.
                    .clip(LinkPressShape)
                    // Tappable even with no channel behind it. YouTube links the
                    // credited artists inconsistently — the same album leaves
                    // one name linked and another not — so a name without an id
                    // is a name the reader still expects to be able to open, and
                    // the host resolves it by asking for that exact name and
                    // opening only what answers to it exactly.
                    .clickable { onOpenArtist(credit.browseId, credit.name) }
            },
        )
    }
}

/** The small "E" pill for explicit tracks, kept outside the scrolling text. */
@Composable
internal fun ExplicitBadge(color: Color) {
    Text(
        text = "E",
        style = MaterialTheme.typography.labelSmall,
        color = color,
        modifier = Modifier
            .border(1.dp, color.copy(alpha = 0.72f), RoundedCornerShape(2.dp))
            .padding(horizontal = 3.dp),
    )
}

/**
 * Measure a child wider than its slot by [gutter] on each side and place it back
 * over that margin, still reporting the original width to the parent.
 *
 * The lists are the only things in the player you can scroll, and the side
 * padding left a strip of bare sheet down each edge. A finger that drifted into
 * one scrolled nothing and closed the player instead. Matching content padding
 * puts every row back exactly where it was drawn, so this is invisible.
 */
internal fun Modifier.bleedHorizontally(gutter: Dp): Modifier = layout { measurable, constraints ->
    val extra = gutter.roundToPx() * 2
    val widened = if (constraints.hasBoundedWidth) {
        constraints.copy(
            minWidth = constraints.minWidth + extra,
            maxWidth = constraints.maxWidth + extra,
        )
    } else {
        constraints
    }
    val placeable = measurable.measure(widened)
    val width = (placeable.width - extra).coerceAtLeast(0)
    layout(width, placeable.height) {
        placeable.place(-(placeable.width - width) / 2, 0)
    }
}

private fun formatTime(ms: Long): String {
    if (ms <= 0) return "0:00"
    val minutes = TimeUnit.MILLISECONDS.toMinutes(ms)
    val seconds = TimeUnit.MILLISECONDS.toSeconds(ms) % 60
    return "%d:%02d".format(Locale.ROOT, minutes, seconds)
}

/**
 * The gap between the two timestamps under the seek bar: just the "Lossless"
 * badge when one applies, and nothing otherwise. The stats line that used to
 * fall back to lives inside the sleeve now (see the bottom-centre overlay on
 * the artwork Box above), so there is no tap here to swap it in — the two say
 * the same thing at different resolutions, both read off the stream being
 * decoded rather than off what a source offered to send.
 */
@Composable
private fun LosslessOrStats(
    isLoading: Boolean,
    stillRacing: Boolean,
    losslessRequested: Boolean,
    effectiveQuality: AudioQuality,
    nerdStats: NerdStats.Snapshot?,
    modifier: Modifier = Modifier,
) {
    when {
        // Still resolving — either the player itself is buffering, or a
        // module is still racing YouTube for this track in the background
        // (see [NerdStats.racingLossless]) even though YouTube already won
        // and is audible. Either way nothing measured yet to confirm with,
        // so this is a statement of intent, not a result — no shimmer, so
        // it never reads as "confirmed" before it is.
        // [stillRacing] on its own, not gated on the lossless preference: a
        // module outranks YouTube on the strength of the source order alone,
        // so the lookup runs — and can come back lossless — with that switch
        // off. Gating this on it left the badge blank through the wait and
        // then jumped straight to "Hi-Res Lossless".
        // The [isLoading] half is gated on `nerdStats == null` rather than
        // `nerdStats?.isLossless != true`: `isLoading` is just
        // `STATE_BUFFERING`, which a seek trips for a track whose quality
        // question was already settled — swallowing back into cache still
        // rebuffers. Gating on `!= true` read that rebuffer as "resolving"
        // again and flashed "Upgrading Quality" over a track already known
        // to be, say, Hi-Quality with no lossless copy anywhere. Once
        // [nerdStats] exists there is something measured to show instead, so
        // only a genuinely unmeasured track — or a real race via
        // [stillRacing] — earns this label.
        (stillRacing && nerdStats?.isLossless != true) ||
            (isLoading && losslessRequested && nerdStats == null) -> LosslessLabel(
            // What is already true, ahead of what is still being looked for.
            // A race running over JioSaavn's 320kbps AAC and one running over
            // YouTube's 160kbps Opus were both drawn as a bare "Upgrading
            // Quality", which reads as "this is not good yet" — wrong on the
            // first, where the track is already at the top of what lossy gets
            // and the search is only chasing a lossless copy that may not
            // exist. Naming the floor first makes the label describe a track
            // rather than a wait.
            //
            // Decided on [NerdStats.Snapshot.isHiQuality] rather than on which
            // source won, for the reason that property already gives: a
            // 320kbps stream is a 320kbps stream wherever it came from. It is
            // read off the stream rather than off what the module offered, so
            // a JioSaavn AAC qualifies once its container has stated its rate;
            // YouTube's Opus sits under the threshold and keeps the plain
            // label it had.
            text = if (nerdStats?.isHiQuality == true) {
                stringResource(Res.string.high_quality_upgrading)
            } else {
                stringResource(Res.string.upgrading_quality)
            },
            animated = false,
            modifier = modifier,
        )
        nerdStats?.isLossless == true -> LosslessLabel(
            // Same line Tidal, Qobuz and Apple Music draw it at — see
            // [NerdStats.Snapshot.isHiRes].
            text = stringResource(if (nerdStats.isHiRes) Res.string.hi_res_lossless else Res.string.lossless),
            // Shimmer is reserved for the thing that was asked for and
            // confirmed. It is what makes the badge read as an achievement
            // rather than a label, which only one of these two is.
            animated = true,
            modifier = modifier,
        )
        nerdStats?.isDolbyAtmos == true -> LosslessLabel(
            text = "Dolby Atmos",
            animated = true,
            iconPainter = painterResource(Res.drawable.ic_dolby_atmos),
            modifier = modifier,
        )
        // Lossy, but the good end of lossy — a module's 320kbps tier, which
        // for a great many tracks is the best copy that exists anywhere the
        // app can reach. See [NerdStats.Snapshot.isHiQuality].
        nerdStats?.isHiQuality == true -> LosslessLabel(
            text = stringResource(Res.string.high_quality),
            animated = false,
            modifier = modifier,
        )
        effectiveQuality == AudioQuality.LOW && nerdStats?.isLowQuality == true -> LosslessLabel(
            text = stringResource(Res.string.data_saver),
            animated = false,
            modifier = modifier,
        )
        effectiveQuality == AudioQuality.MEDIUM && nerdStats?.isMediumQuality == true -> LosslessLabel(
            text = stringResource(Res.string.medium_quality),
            animated = false,
            modifier = modifier,
        )
        else -> {}
    }
}

/** A quality glyph ahead of the status label. */
@Composable
private fun LosslessLabel(
    text: String,
    animated: Boolean,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Rounded.Headphones,
    iconPainter: Painter? = null,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tint = Color.White.copy(alpha = if (animated) 0.7f else 0.45f)
        if (iconPainter != null) {
            Icon(
                painter = iconPainter,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(width = 13.dp, height = 10.dp),
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(13.dp),
            )
        }
        Spacer(Modifier.width(4.dp))
        if (animated) {
            ShimmerText(text = text)
        } else {
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = (MaterialTheme.typography.labelMedium.fontSize.value + 1).sp,
                ),
                color = Color.White.copy(alpha = 0.45f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * "Lossless", with a highlight band sweeping left to right across it every
 * three seconds — confirmed, not just claimed, so it's worth the shine.
 *
 * The band's width is measured off the text itself via [onSizeChanged]
 * rather than assumed, so the sweep always clears the word fully at both
 * ends instead of being sized for whatever length happened to be typical.
 *
 * [style] and [baseAlpha] default to the quality badge's own look; the output
 * caption under the transport passes its own so the same sweep can run across
 * a differently-sized, centred line without the badge's styling leaking in.
 */
@Composable
private fun ShimmerText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.labelMedium.copy(
        fontWeight = FontWeight.SemiBold,
        fontSize = (MaterialTheme.typography.labelMedium.fontSize.value + 1).sp,
    ),
    baseAlpha: Float = 0.55f,
) {
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val disableInfiniteLoops by PlayerSettings.disableInfiniteLoops.collectAsStateWithLifecycle()
    val baseColor = Color.White.copy(alpha = baseAlpha)
    if (reduceAnimation || disableInfiniteLoops) {
        Text(
            text = text,
            style = style,
            color = baseColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier,
        )
        return
    }
    val transition = rememberInfiniteTransition(label = "lossless-shimmer")
    val progress = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "lossless-shimmer-progress",
    )
    // The glyphs are laid out and drawn once, in plain white, and the moving
    // band is painted over them in the draw phase with SrcIn — which keeps the
    // glyphs' coverage and takes the gradient's colour, the same pixels a
    // brush in the text style draws. As a brush the band was part of the
    // style, so every frame of the sweep recomposed the text for the whole
    // length of a lossless track.
    Text(
        text = text,
        style = style,
        color = Color.White,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val width = size.width
                val band = width * 0.6f
                val center = -band + progress.value * (width + 2 * band)
                drawRect(
                    brush = Brush.linearGradient(
                        colorStops = arrayOf(0f to baseColor, 0.5f to Color.White, 1f to baseColor),
                        start = Offset(center - band, 0f),
                        end = Offset(center + band, 0f),
                    ),
                    blendMode = BlendMode.SrcIn,
                )
            },
    )
}

/**
 * "FLAC · 24-bit · 96.0 kHz · 4608 kbps · Stereo" — whichever of those the
 * player has actually reported. A figure it hasn't is dropped rather than
 * filled in, so a short line means little was known, never that something was
 * invented.
 *
 * Bitrate is stated for a lossless stream too, and is the rate its samples
 * decode to — 1411 for 16-bit/44.1kHz, 4608 for 24-bit/96kHz. It is the same
 * figure Tidal, Qobuz and Apple Music print next to a lossless track, and the
 * one a listener can carry from track to track; a FLAC's compressed rate
 * cannot, because it says more about how compressible that recording was than
 * about the copy being played.
 */
@Composable
private fun NerdStats.Snapshot.describe(): String? {
    val parts = buildList {
        codecLabel(mimeType)?.let(::add)
        bitDepth?.let { add(stringResource(Res.string.bit_depth, it)) }
        sampleRateHz?.let { add(NerdStats.megahertzLabel(it) ?: "%.1f kHz".format(Locale.ROOT, it / 1000f)) }
        bitrateKbps?.let { add("$it kbps") }
        channels?.let {
            add(
                when (it) {
                    1 -> stringResource(Res.string.mono)
                    2 -> stringResource(Res.string.stereo)
                    else -> stringResource(Res.string.channel_count, it)
                },
            )
        }
    }
    return parts.joinToString(" · ").takeIf { it.isNotEmpty() }
}

/** The codec under its usual name rather than its MIME type. */
private fun codecLabel(mimeType: String?): String? = when {
    mimeType == null -> null
    mimeType.endsWith("opus") -> "Opus"
    mimeType.endsWith("mp4a-latm") -> "AAC"
    mimeType.endsWith("vorbis") -> "Vorbis"
    mimeType.endsWith("mpeg") -> "MP3"
    mimeType.endsWith("flac") -> "FLAC"
    mimeType.endsWith("alac") -> "ALAC"
    else -> mimeType.substringAfter('/').uppercase(Locale.ROOT)
}

/** Wording for the stats line; see [TrackAnalysisState]. */
@Composable
private fun TrackAnalysisState.localizedLabel(): String = when (this) {
    TrackAnalysisState.ANALYSED -> stringResource(Res.string.analysis_complete)
    TrackAnalysisState.REFINING -> stringResource(Res.string.analysis_refining)
    TrackAnalysisState.ANALYSING -> stringResource(Res.string.analysis_in_progress)
    TrackAnalysisState.WAITING -> stringResource(Res.string.waiting)
    TrackAnalysisState.FAILED -> stringResource(Res.string.failed)
}

private const val BRIGHT_HIGHLIGHT_LUMINANCE_CAP = 0.22f

internal data class ArtworkHighlightStyle(
    val fillPrimary: Color,
    val fillSecondary: Color,
    val fillAlphaPrimary: Float,
    val fillAlphaSecondary: Float,
    val underlayAlpha: Float,
    val rimTop: Color,
    val rimMid: Color,
    val rimBottom: Color,
    val activeIconTint: Color,
)

private data class ArtworkHighlightState(
    val fraction: Float,
    val style: ArtworkHighlightStyle,
    val tint: Color,
)

private fun Color.calmBrightTone(): Color {
    val lum = luminance()
    if (lum <= BRIGHT_HIGHLIGHT_LUMINANCE_CAP) return this
    val scale = (BRIGHT_HIGHLIGHT_LUMINANCE_CAP / lum).pow(1f / 2.2f)
    val t = (1f - scale).coerceIn(0f, 0.56f)
    return lerp(this, Color.Black, t)
}

internal fun resolveArtworkHighlightStyle(
    primaryAccent: Color?,
    secondaryAccent: Color?,
): ArtworkHighlightStyle {
    if (primaryAccent == null) {
        return ArtworkHighlightStyle(
            fillPrimary = Color.White,
            fillSecondary = Color.White,
            fillAlphaPrimary = 0.20f,
            fillAlphaSecondary = 0.14f,
            underlayAlpha = 0f,
            rimTop = Color.White.copy(alpha = 0.36f),
            rimMid = Color.White.copy(alpha = 0.20f),
            rimBottom = Color.White.copy(alpha = 0.28f),
            activeIconTint = Color.White.copy(alpha = 0.96f),
        )
    }
    val secondary = secondaryAccent ?: primaryAccent
    val fillPrimary = primaryAccent.calmBrightTone()
    val fillSecondary = secondary.calmBrightTone()
    val maxLum = maxOf(primaryAccent.luminance(), secondary.luminance())
    val brightExcess = ((maxLum - BRIGHT_HIGHLIGHT_LUMINANCE_CAP) / (1f - BRIGHT_HIGHLIGHT_LUMINANCE_CAP))
        .coerceIn(0f, 1f)
    return ArtworkHighlightStyle(
        fillPrimary = fillPrimary,
        fillSecondary = fillSecondary,
        fillAlphaPrimary = 0.72f,
        fillAlphaSecondary = 0.66f,
        underlayAlpha = 0.26f + 0.18f * brightExcess,
        rimTop = Color.White.copy(alpha = 0.42f),
        rimMid = fillPrimary.copy(alpha = 0.45f),
        rimBottom = fillSecondary.copy(alpha = 0.65f),
        activeIconTint = Color.White.copy(alpha = 0.96f),
    )
}

@Composable
private fun rememberArtworkHighlightState(
    highlighted: Boolean,
    primaryAccent: Color?,
    secondaryAccent: Color?,
): ArtworkHighlightState {
    val hasPalette = primaryAccent != null
    val animPrimary by animateColorAsState(
        targetValue = primaryAccent ?: Color.White,
        animationSpec = tween(500),
        label = "highlightPrimary",
    )
    val animSecondary by animateColorAsState(
        targetValue = secondaryAccent ?: primaryAccent ?: Color.White,
        animationSpec = tween(500),
        label = "highlightSecondary",
    )
    val fraction by animateFloatAsState(
        targetValue = if (highlighted) 1f else 0f,
        animationSpec = tween(220),
        label = "highlightFraction",
    )
    val style = remember(hasPalette, animPrimary, animSecondary) {
        resolveArtworkHighlightStyle(
            primaryAccent = if (hasPalette) animPrimary else null,
            secondaryAccent = if (hasPalette) animSecondary else null,
        )
    }
    val targetTint = if (highlighted) style.activeIconTint else Color.White.copy(alpha = 0.75f)
    val tint by animateColorAsState(targetTint, label = "highlightTint")
    return ArtworkHighlightState(fraction = fraction, style = style, tint = tint)
}

private fun Modifier.dualShadeHighlight(
    highlightedFraction: Float,
    style: ArtworkHighlightStyle,
    circular: Boolean,
): Modifier = drawBehind {
    if (highlightedFraction <= 0.005f) return@drawBehind
    if (style.underlayAlpha > 0f) {
        drawRect(color = Color.Black.copy(alpha = style.underlayAlpha * highlightedFraction))
    }
    val radius = size.maxDimension * (if (circular) 0.72f else 0.85f)
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(
                style.fillPrimary.copy(alpha = style.fillAlphaPrimary * highlightedFraction),
                style.fillSecondary.copy(alpha = style.fillAlphaSecondary * highlightedFraction),
            ),
            center = Offset(size.width * 0.5f, size.height * 0.36f),
            radius = radius,
        ),
    )
    val strokePx = 0.9.dp.toPx()
    val rimBrush = Brush.linearGradient(
        colors = listOf(
            style.rimTop.copy(alpha = style.rimTop.alpha * highlightedFraction),
            style.rimMid.copy(alpha = style.rimMid.alpha * highlightedFraction),
            style.rimBottom.copy(alpha = style.rimBottom.alpha * highlightedFraction),
        ),
        start = Offset.Zero,
        end = Offset(size.width, size.height),
    )
    if (circular) {
        drawCircle(
            brush = rimBrush,
            radius = (size.minDimension - strokePx) / 2f,
            style = Stroke(width = strokePx),
        )
    } else {
        drawRect(
            brush = rimBrush,
            topLeft = Offset(strokePx / 2f, strokePx / 2f),
            size = Size(size.width - strokePx, size.height - strokePx),
            style = Stroke(width = strokePx),
        )
    }
}
