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

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.SurfaceTexture
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.view.PixelCopy
import android.view.Surface
import android.view.TextureView
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.annotation.RequiresApi
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import com.music.bitchord.ui.rememberIsForeground
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.music.bitchord.data.DebugLog as Log
import com.music.bitchord.data.Http
import com.music.bitchord.data.canvas.CANVAS_UA
import com.music.bitchord.data.canvas.CanvasArtwork
import com.music.bitchord.data.canvas.CanvasCache
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.ceil
import kotlin.math.roundToInt
import java.util.Locale

private const val TAG = "CanvasArtworkPlayer"

/**
 * How long a clip gets to paint itself onto a surface it was just handed back
 * before the still art is brought in behind it instead. Long enough to cover a
 * decoder being re-created from cold, short enough that a clip which is never
 * coming back does not sit there as a hole for the length of a glance.
 */
private const val REPAINT_TIMEOUT_MS = 700L

/**
 * How long after a clip leaves the screen its player is released.
 *
 * Not released at once: `ExoPlayer.release()` blocks the thread it is called
 * on until the decoder has been torn down — 40–50 ms — and the thread it is
 * called on here is the one that draws the screen. Released as the player
 * closes, that block lands on the last frame of the movement.
 *
 * `stop()` hands the decoder back on the player's own thread and returns at
 * once; the release left after that is a thread quitting, and it runs a second
 * later, when the close is long over.
 */
private const val DEFERRED_RELEASE_MS = 1_000L

/** Where deferred teardown runs. */
private val mainHandler = Handler(Looper.getMainLooper())

/**
 * The thread a clip's frame copies report back on.
 *
 * Its own thread, and not the app's main one.
 *
 * A copy is a read of the clip's frame off the GPU: it finishes when the GPU
 * finishes with it. It used to be told to report back to the main thread,
 * where it waited behind whatever the main thread was doing — and on a busy
 * phone the main thread is busy. The live blur's frames then arrived at the
 * rate the main thread got round to them: two a second, sometimes none, and
 * the wash behind an animated cover trailed it by seconds.
 *
 * The copy now reports to a thread of its own, so it finishes when the copy
 * finishes. One thread, alive only while a clip is on screen.
 */
private class FrameCopyThread {
    private val thread = HandlerThread("ChordPlayFrameCopy").apply { start() }
    val handler = Handler(thread.looper)

    fun stop() {
        thread.quitSafely()
    }
}

/**
 * What a clip's player needs to leave the screen without blocking it.
 *
 * A surface taken away while the player was closing or collapsing is kept
 * alive rather than handed back to ExoPlayer. Told the surface is gone,
 * ExoPlayer blocks the main thread until the decoder has stopped writing to
 * it — which is the decoder being torn down, on the thread that is drawing
 * the screen. Left holding a surface that still exists, the decoder can be
 * stopped and released at leisure, or move onto the next surface it is
 * given; this one is released after either.
 */
private class Teardown {
    var disposed = false

    /** The surface kept alive across the teardown, if there was one. */
    var orphan: SurfaceTexture? = null

    fun releaseOrphan() {
        orphan?.release()
        orphan = null
    }
}

/**
 * The looping video that plays over a track's cover art, sized to fill and
 * clipped by whatever laid it out.
 *
 * A second, deliberately unassuming ExoPlayer: silent, with its audio track
 * switched off entirely so a clip's soundtrack is never even fetched, and no
 * audio attributes — taking focus here would duck the music this is decorating.
 * It follows the transport, so pausing the track stops the sleeve moving too.
 *
 * Nothing is drawn until the first frame arrives, and the fade in from there
 * means a failed or slow clip simply leaves the still art showing rather than
 * flashing a black square over it. [CanvasArtwork.fallbackUrl] gets one try if
 * the first rendition won't decode.
 */
@OptIn(UnstableApi::class)
@Composable
internal fun AndroidCanvasArtworkPlayer(
    canvas: CanvasArtwork,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    positionMs: Long = 0L,
    isScrubbing: Boolean = false,
    contentMode: CanvasContentMode = CanvasContentMode.CROP,
    /** Align a contained portrait clip to the top; other callers retain centered FIT. */
    alignPortraitTop: Boolean = false,
    /** The decoded video's display aspect, or zero until Media3 knows it. */
    onAspectRatioChanged: (Float) -> Unit = {},
    /** The full player bounds required before a portrait hero may reveal its first frame. */
    portraitRevealBounds: IntSize = IntSize.Zero,
    /** Fades a full-player portrait clip away as the existing sleeve collapses. */
    presentationAlpha: () -> Float = { 1f },
    /** Fires once the clip has an actual frame on screen, and again if it drops back to none. */
    onRenderedChanged: (Boolean) -> Unit = {},
    /** A single frame off the playing clip, for callers that want to re-tint around it. */
    onFrameCaptured: (ImageBitmap) -> Unit = {},
    /**
     * Keep calling [onFrameCaptured] every so many milliseconds instead of
     * only once — for a caller re-tinting its backdrop off a playing clip,
     * which is worth following as it plays rather than settling on whatever
     * colours its opening frame happened to have. That holds for every
     * source, not just
     * [CanvasSource.SPOTIFY][com.music.bitchord.data.canvas.CanvasSource.SPOTIFY]:
     * a clip is a clip, and one that pans or cuts changes colour under its own
     * still sleeve exactly the same way regardless of who published it. Null
     * when a caller has nothing worth re-tinting off a moving colour at all —
     * re-reading a texture off the GPU costs a frame stall, so this stays
     * opt-in rather than always-on.
     */
    refreshFrameEveryMs: Long? = null,
    /**
     * The longest edge of the bitmap [onFrameCaptured] is handed.
     *
     * This is the whole cost of following a clip. `getBitmap()` with no
     * arguments hands back a copy at the view's own size — full-bleed, so most
     * of a phone screen, five or six megabytes read back off the GPU and
     * allocated afresh on every call. Nobody wants that resolution: the one
     * caller there is averages the frame down to a handful of colours. Asking
     * for a small copy instead makes the readback scale during the blit, which
     * is what turns a refresh from something worth doing every few seconds into
     * something affordable several times a second.
     */
    frameCapturePx: Int = FRAME_CAPTURE_PX,
    /**
     * How much of whatever is behind the clip it is currently hiding: 0 while
     * nothing is drawn, ramping to 1 as the first frame fades in, and back down
     * if it drops out again.
     *
     * A caller that stacks a still image under the clip needs this to take that
     * image back out from under it, and cannot get there from
     * [onRenderedChanged] alone — that fires when the fade *starts*. It matters
     * most with [bottomFade]: one gradient over each of two stacked layers
     * leaves the lower one showing through the upper one instead of the backdrop
     * showing through both, so the still art stays half-visible over the clip
     * for as long as it is left lit underneath.
     */
    onCoverChanged: (Float) -> Unit = {},
    /**
     * Share of the clip's height, measured up from its bottom edge, over which
     * it dissolves to nothing — 0 for a hard edge. See [setBottomFade] for why
     * this is a parameter here rather than a mask the caller could draw.
     */
    bottomFade: Float = 0f,
    /** Optional end of the fade in view pixels; defaults to the view's bottom edge. */
    bottomFadeEndPx: Float? = null,
    /**
     * Halts decoding for the length of a caller-driven transition — the sleeve
     * collapsing into the queue or lyrics panel and back — rather than only at
     * the two ends of it. That collapse is driven by the same clock as this
     * clip's own fade, and a decoder left running through it competes with the
     * slide for the same frame budget; the stutter that produced this flag was
     * the decode, not the animation. The clip keeps its last frame on screen
     * while paused, so there is nothing to fade back in once it lifts.
     */
    pausedForTransition: Boolean = false,
    underStillCover: Boolean = false,
) {
    val context = LocalContext.current

    val targetUrl = canvas.url
    val currentCanvas by rememberUpdatedState(canvas)
    val currentTargetUrl by rememberUpdatedState(targetUrl)
    var loadedTargetUrl by remember { mutableStateOf(targetUrl) }
    var url by remember { mutableStateOf(targetUrl) }
    var bypassCache by remember { mutableStateOf(false) }
    var rendered by remember { mutableStateOf(false) }
    var awaitingFirstFrame by remember { mutableStateOf(true) }
    var awaitingSurfaceRepaint by remember { mutableStateOf(false) }
    // Aspect of the clip itself. Zero until the decoder reports it, which is
    // also the signal that there is nothing sensible to crop to yet.
    var clipAspect by remember { mutableFloatStateOf(0f) }
    // The clip's own size, as the decoder reports it. The live frame copy
    // is sized from this — see [captureLiveFrame].
    var currentVideoSize by remember { mutableStateOf<VideoSize?>(null) }
    var bounds by remember { mutableStateOf(IntSize.Zero) }
    var textureView by remember { mutableStateOf<TextureView?>(null) }
    // Frames are counted rather than flagged, because [rendered] cannot answer
    // the question the repaint below has to ask: "did a frame land on *this*
    // surface", not "has one ever landed".
    var frameTick by remember { mutableIntStateOf(0) }
    // Bumped each time the view is handed a surface to replace one that was
    // taken away — which, in practice, means each time the app comes back from
    // off screen. Not bumped for the first surface of all, which arrives with
    // nothing needing doing to it. See the repaint effect below.
    var surfaceGeneration by remember { mutableIntStateOf(0) }
    val currentContentMode by rememberUpdatedState(contentMode)
    val currentAlignPortraitTop by rememberUpdatedState(alignPortraitTop)
    val currentPortraitRevealBounds by rememberUpdatedState(portraitRevealBounds)
    val currentPresentationAlpha by rememberUpdatedState(presentationAlpha)
    val currentUnderStillCover by rememberUpdatedState(underStillCover)
    val currentPausedForTransition by rememberUpdatedState(pausedForTransition)
    val reportAspect by rememberUpdatedState(onAspectRatioChanged)
    val reportRendered by rememberUpdatedState(onRenderedChanged)
    val reportFrame by rememberUpdatedState(onFrameCaptured)
    val reportCover by rememberUpdatedState(onCoverChanged)
    val teardown = remember { Teardown() }
    val currentPositionMs by rememberUpdatedState(positionMs)
    val currentIsScrubbing by rememberUpdatedState(isScrubbing)
    val revealAlpha = remember { Animatable(0f) }
    val canvasMatches = loadedTargetUrl == targetUrl
    val effectiveRendered = rendered && canvasMatches

    fun tryMarkRendered() {
        val view = textureView ?: return
        if (
            !isCanvasFrameReady(
                rendered = rendered,
                awaitingFirstFrame = awaitingFirstFrame,
                awaitingSurfaceRepaint = awaitingSurfaceRepaint,
                surfaceAvailable = view.isAvailable,
                viewSize = IntSize(view.width, view.height),
                clipAspect = clipAspect,
                contentMode = currentContentMode,
                portraitRevealBounds = currentPortraitRevealBounds,
            )
        ) {
            return
        }
        view.applyContentTransform(clipAspect, currentContentMode, currentAlignPortraitTop)
        rendered = true
        frameTick++
        Log.d(TAG, "first frame on surface (tick $frameTick, gen $surfaceGeneration)")
    }

    LaunchedEffect(targetUrl) {
        if (loadedTargetUrl != targetUrl) {
            // Reset prior clip state before flipping loadedTargetUrl so
            // canvasMatches cannot briefly become true while rendered/revealAlpha
            // still reflect the previous video (1-frame flash).
            rendered = false
            awaitingFirstFrame = true
            awaitingSurfaceRepaint = false
            clipAspect = 0f
            currentVideoSize = null
            reportRendered(false)
            reportCover(0f)
            reportAspect(0f)
            revealAlpha.snapTo(0f)
            loadedTargetUrl = targetUrl
            bypassCache = false
            url = targetUrl
        }
    }

    val foreground = rememberIsForeground()
    val shouldPlay = shouldPlayCanvas(
        foreground = foreground,
        pausedForTransition = pausedForTransition,
        isPlaying = isPlaying,
    )
    val currentShouldPlay by rememberUpdatedState(shouldPlay)

    val cachedSourceFactory = remember {
        DefaultMediaSourceFactory(
            CanvasCache.dataSourceFactory(OkHttpDataSource.Factory(Http.client).setUserAgent(CANVAS_UA)),
        )
    }
    val directSourceFactory = remember {
        DefaultMediaSourceFactory(OkHttpDataSource.Factory(Http.client).setUserAgent(CANVAS_UA))
    }

    val player = remember {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 2_000,
                /* maxBufferMs = */ 8_000,
                /* bufferForPlaybackMs = */ 250,
                /* bufferForPlaybackAfterRebufferMs = */ 500,
            )
            .setBackBuffer(/* backBufferDurationMs = */ 10_000, /* retainBackBufferFromKeyframe = */ true)
            .build()
        ExoPlayer.Builder(context)
            .setLoadControl(loadControl)
            .setSeekParameters(androidx.media3.exoplayer.SeekParameters.CLOSEST_SYNC)
            // Shares the app's one OkHttp client, as everything that fetches
            // over the network here does — and wrapped in CanvasCache so a
            // loop past the first is read off disk rather than re-fetched;
            // see that object's doc for why this matters far more here than
            // it would for a clip played once.
            .setMediaSourceFactory(cachedSourceFactory)
            .build()
            .apply {
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ONE
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    .build()
            }
    }

    fun syncPlayback(play: Boolean) {
        player.repeatMode = Player.REPEAT_MODE_ONE
        if (play) {
            if (player.playbackState == Player.STATE_IDLE) {
                player.prepare()
            } else if (player.playbackState == Player.STATE_ENDED) {
                player.seekTo(0L)
            }
            player.playWhenReady = true
            if (player.playbackState == Player.STATE_READY && !player.isPlaying) {
                player.play()
            }
        } else {
            player.playWhenReady = false
            player.pause()
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (!isValidCanvasVideoSize(videoSize.width, videoSize.height)) {
                    Log.d(TAG, "ignoring unknown/empty video size ${videoSize.width}x${videoSize.height}")
                    return
                }
                val width = videoSize.width * videoSize.pixelWidthHeightRatio
                val aspect = if (width.isFinite() && width > 0f && videoSize.height > 0) {
                    width / videoSize.height
                } else 0f
                if (aspect <= 0f) return
                if (aspect != clipAspect) rendered = false
                clipAspect = aspect
                currentVideoSize = videoSize
                reportAspect(aspect)
                textureView?.applyContentTransform(clipAspect, currentContentMode, currentAlignPortraitTop)
                tryMarkRendered()
            }

            override fun onRenderedFirstFrame() {
                awaitingFirstFrame = false
                tryMarkRendered()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val label = when (playbackState) {
                    Player.STATE_IDLE -> "IDLE"
                    Player.STATE_BUFFERING -> "BUFFERING"
                    Player.STATE_READY -> "READY"
                    Player.STATE_ENDED -> "ENDED"
                    else -> playbackState.toString()
                }
                Log.d(TAG, "state=$label source=${currentCanvas.source} host=${urlHost(url)} shouldPlay=$currentShouldPlay")
                if (playbackState == Player.STATE_ENDED && currentShouldPlay) {
                    player.seekTo(0L)
                    player.playWhenReady = true
                    player.play()
                } else if (playbackState == Player.STATE_READY) {
                    syncPlayback(currentShouldPlay)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val causeName = error.cause?.javaClass?.simpleName
                val host = urlHost(url)
                if (!bypassCache) {
                    Log.w(
                        TAG,
                        "cached canvas playback failed (${error.errorCodeName}, cause=$causeName, " +
                            "source=${currentCanvas.source}, host=$host), retrying uncached: ${error.message}",
                    )
                    bypassCache = true
                    return
                }
                // One retry, at the other rendition. If that is the one that
                // just failed there is nowhere left to go: leave the still
                // art up rather than looping through a broken URL.
                val alternate = currentCanvas.fallbackUrl
                if (alternate != null && alternate != url) {
                    Log.w(
                        TAG,
                        "canvas playback failed (${error.errorCodeName}, cause=$causeName, " +
                            "source=${currentCanvas.source}, host=$host), trying fallback URL",
                    )
                    bypassCache = false
                    url = alternate
                } else {
                    Log.w(
                        TAG,
                        "canvas playback failed (${error.errorCodeName}, cause=$causeName, " +
                            "source=${currentCanvas.source}, host=$host): ${error.message}",
                    )
                    rendered = false
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            // Not release(), which blocks the main thread until the decoder
            // has been torn down — 40–50 ms, landing on the last frame of the
            // player closing. stop() hands the decoder back on the player's
            // own thread; the release left after that is a thread quitting,
            // and runs once the close is long over. The surface goes with it,
            // for the reason [Teardown] gives.
            teardown.disposed = true
            player.stop()
            mainHandler.postDelayed(
                {
                    player.release()
                    teardown.releaseOrphan()
                },
                DEFERRED_RELEASE_MS,
            )
        }
    }

    LaunchedEffect(url, bypassCache) {
        rendered = false
        awaitingFirstFrame = true
        if (textureView?.isAvailable == true) {
            awaitingSurfaceRepaint = false
        }
        clipAspect = 0f
        currentVideoSize = null
        reportRendered(false)
        reportCover(0f)
        reportAspect(0f)
        revealAlpha.snapTo(0f)
        val itemBuilder = MediaItem.Builder().setUri(url)
        mimeTypeOf(url)?.let { itemBuilder.setMimeType(it) }
        val factory = if (bypassCache) directSourceFactory else cachedSourceFactory
        Log.d(TAG, "loading canvas source=${currentCanvas.source} host=${urlHost(url)} bypassCache=$bypassCache")
        player.setMediaSource(factory.createMediaSource(itemBuilder.build()), true)
        player.prepare()
        syncPlayback(currentShouldPlay)
    }

    LaunchedEffect(shouldPlay) {
        syncPlayback(shouldPlay)
    }

    // Repaint onto a surface that has just been handed back. A TextureView's
    // SurfaceTexture does not survive every background/layout transition, and
    // ExoPlayer's old "first frame rendered" callback says nothing about the
    // replacement surface. Keep the still artwork visible while waiting, ask
    // the decoder to paint at its current position, and only hand back to the
    // clip when onSurfaceTextureUpdated confirms real pixels below.
    LaunchedEffect(surfaceGeneration) {
        if (surfaceGeneration == 0) return@LaunchedEffect
        rendered = false
        val before = frameTick
        if (!currentShouldPlay && player.playbackState != Player.STATE_IDLE) {
            player.seekTo(player.currentPosition)
        }
        delay(REPAINT_TIMEOUT_MS)
        if (frameTick == before) {
            rendered = false
        }
    }

    // The thread the frame copies report back on — see [FrameCopyThread]. It
    // exists only while a clip is on screen.
    val copyThread = remember { FrameCopyThread() }
    DisposableEffect(copyThread) {
        onDispose { copyThread.stop() }
    }
    LaunchedEffect(effectiveRendered, url) {
        reportRendered(effectiveRendered)
        if (!effectiveRendered) return@LaunchedEffect
        // Let the surface actually paint the frame that just triggered this
        // before reading it back — grabbing it the instant the callback fires
        // can still catch the previous, empty buffer.
        withFrameMillis { }
        val view = textureView ?: return@LaunchedEffect
        // Off the main thread, as the periodic read is. This one lands at the
        // worst possible moment otherwise: the clip has just faded in, which
        // is the frame the player is opening on, and a synchronous copy of
        // the texture there is a GPU stall on the screen's own thread.
        val bitmap = view.captureLiveFrame(
            frameCapturePx,
            currentVideoSize,
            clipAspect,
            contentMode,
            alignPortraitTop,
            copyThread.handler,
        )
        if (bitmap != null) {
            Log.d(TAG, "frame captured after rendered=true, size=${bitmap.width}x${bitmap.height}")
            reportFrame(bitmap.asImageBitmap())
        } else {
            Log.w(TAG, "frame capture returned null after rendered=true")
        }
    }

    // The opt-in follow-up to the capture above, for a caller that asked for
    // one — see [refreshFrameEveryMs]. A separate effect rather than a loop
    // folded into the one above: that one is keyed on [effectiveRendered] so it
    // fires again on every fade-in, and this one only needs to start once a
    // fade-in has actually happened and then keep going for as long as it holds.
    LaunchedEffect(
        effectiveRendered,
        refreshFrameEveryMs,
        frameCapturePx,
        clipAspect,
        contentMode,
        alignPortraitTop,
        foreground,
        isPlaying,
        pausedForTransition,
        currentVideoSize,
    ) {
        val requested = refreshFrameEveryMs ?: return@LaunchedEffect
        Log.d(TAG, "periodic frame refresh started, interval=$requested")
        // A paused clip has no new colours to follow; re-reading the same
        // frame off the GPU would only stall it.
        if (!effectiveRendered || !foreground || !isPlaying || pausedForTransition) return@LaunchedEffect
        while (isActive) {
            val view = textureView
            if (view == null) {
                delay(100)
                continue
            }
            val started = SystemClock.elapsedRealtime()
            val bitmap = view.captureLiveFrame(
                frameCapturePx,
                currentVideoSize,
                clipAspect,
                contentMode,
                alignPortraitTop,
                copyThread.handler,
            )
            val cost = SystemClock.elapsedRealtime() - started
            if (bitmap != null) {
                Log.d(TAG, "periodic frame captured, size=${bitmap.width}x${bitmap.height}, cost=${cost}ms")
                reportFrame(bitmap.asImageBitmap())
            } else {
                Log.w(TAG, "periodic frame capture returned null")
            }
            delay((requested - cost).coerceAtLeast(0L))
        }
    }

    LaunchedEffect(bounds, portraitRevealBounds, clipAspect, awaitingFirstFrame, awaitingSurfaceRepaint, contentMode, alignPortraitTop) {
        tryMarkRendered()
    }

    LaunchedEffect(effectiveRendered, url, awaitingFirstFrame, canvasMatches) {
        if (effectiveRendered) {
            revealAlpha.animateTo(1f, tween(durationMillis = 320))
        } else if (awaitingFirstFrame || !canvasMatches) {
            revealAlpha.snapTo(0f)
        } else {
            revealAlpha.animateTo(0f, tween(durationMillis = 320))
        }
    }

    // Published rather than left for the caller to mirror with a second
    // animation off [onRenderedChanged]: one fade, one account of how far along
    // it is. Zeroed on the way out, or a caller would be left holding something
    // hidden behind a clip that is no longer mounted.
    LaunchedEffect(Unit) {
        snapshotFlow {
            val activeAlpha = if (loadedTargetUrl == currentTargetUrl) revealAlpha.value else 0f
            computeCanvasRevealAlpha(activeAlpha, currentPresentationAlpha(), currentUnderStillCover).coverAlpha
        }.collect { reportCover(it) }
    }
    DisposableEffect(Unit) {
        onDispose {
            // The parent owns the still/canvas handoff. Never leave it holding
            // a Success from a player or TextureView that no longer exists.
            reportRendered(false)
            reportCover(0f)
            reportAspect(0f)
        }
    }

    AndroidView(
        factory = { viewContext ->
            val texture = TextureView(viewContext).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                // Blend rather than punch a hole: the still sleeve stays
                // visible underneath for the length of the fade.
                isOpaque = false
                this.alpha = 0f
                player.setVideoTextureView(this)
                // setVideoTextureView installs ExoPlayer's own listener, and
                // the player has to keep it — it is how the surface reaches
                // the video renderer at all. So wrap it rather than replace
                // it: everything is passed straight through, and the one
                // callback that matters here is noted on the way past.
                //
                // Asking the lifecycle instead would be simpler and wrong. The
                // surface comes back on the first traversal after the activity
                // is visible, which is *after* ON_RESUME — a repaint fired
                // there lands on the placeholder surface and the real one
                // arrives blank a moment later.
                val delegate = surfaceTextureListener
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    /** Whether the next surface is a replacement for one taken away. */
                    private var replacing = false

                    override fun onSurfaceTextureAvailable(
                        surface: SurfaceTexture,
                        width: Int,
                        height: Int,
                    ) {
                        delegate?.onSurfaceTextureAvailable(surface, width, height)
                        // Release any orphaned surface once the new surface has
                        // drawn or after the repaint window closes, avoiding
                        // racing MediaCodec while swapping surfaces.
                        mainHandler.postDelayed({ teardown.releaseOrphan() }, REPAINT_TIMEOUT_MS)
                        // The first surface needs nothing: prepare() paints it.
                        if (!replacing) {
                            awaitingSurfaceRepaint = false
                            tryMarkRendered()
                            return
                        }
                        replacing = false
                        Log.d(TAG, "surface recreated (gen $surfaceGeneration), waiting for frame")
                        surfaceGeneration++
                    }

                    override fun onSurfaceTextureSizeChanged(
                        surface: SurfaceTexture,
                        width: Int,
                        height: Int,
                    ) {
                        delegate?.onSurfaceTextureSizeChanged(surface, width, height)
                        if (shouldResetPortraitOnSurfaceSizeChange(
                                contentMode = currentContentMode,
                                clipAspect = clipAspect,
                                portraitRevealBounds = currentPortraitRevealBounds,
                                newSize = IntSize(width, height),
                            )
                        ) {
                            rendered = false
                        } else {
                            tryMarkRendered()
                        }
                    }

                    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                        replacing = true
                        Log.d(TAG, "surface destroyed, rendered=$rendered")
                        // The old buffer is gone now, not when/if ExoPlayer
                        // later reports another first frame. Restore the still
                        // artwork immediately so an empty replacement surface
                        // can never become the only visible artwork layer.
                        rendered = false
                        awaitingSurfaceRepaint = true
                        // Going with the player — see [Teardown]. The surface
                        // is kept alive rather than handed back, so the
                        // decoder's teardown cannot block the thread that is
                        // drawing the screen while the player is closing.
                        if (currentPausedForTransition || teardown.disposed) {
                            teardown.orphan = surface
                            return false
                        }
                        return delegate?.onSurfaceTextureDestroyed(surface) ?: true
                    }

                    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
                        delegate?.onSurfaceTextureUpdated(surface)
                        teardown.releaseOrphan()
                        // This callback is the proof that the current
                        // TextureView, rather than some previously destroyed
                        // surface, contains a drawable video buffer.
                        // In portrait-fit mode the frame is not handed to the
                        // still artwork until its aspect and transform are ready.
                        if (!awaitingFirstFrame) {
                            awaitingSurfaceRepaint = false
                            tryMarkRendered()
                        }
                    }
                }
            }
            textureView = texture
            // Wrapped on every API level so there is one view tree to reason
            // about: below API 31 the frame is what draws [bottomFade], and
            // above it the frame is just a box around the texture.
            FadingBottomFrame(viewContext).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                addView(texture)
            }
        },
        update = { frame ->
            val view = frame.getChildAt(0) as TextureView
            val applied = frame.applied
            // Set on the view itself. A Compose alpha layer over a TextureView
            // is not reliably composited, and this is the same fade either way.
            view.alpha = if (!canvasMatches || (contentMode == CanvasContentMode.FIT_PORTRAIT && clipAspect <= 0f)) {
                0f
            } else {
                // Called here, in the view's update, so a fade driven by the
                // player's collapse re-runs this block rather than
                // recomposing the player around it.
                computeCanvasRevealAlpha(revealAlpha.value, presentationAlpha(), underStillCover).videoAlpha
            }
            // Only when something they are made of has changed. The fade above
            // re-runs this block on every frame of a collapse or of the player
            // closing into the mini player, and each pass built a fresh matrix,
            // gradient and three RenderEffects for a picture that hadn't
            // moved — and re-setting the effect makes the node rebuild it.
            if (applied.transformDiffers(clipAspect, contentMode, alignPortraitTop, view.width, view.height)) {
                view.applyContentTransform(clipAspect, contentMode, alignPortraitTop)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (applied.fadeDiffers(bottomFade, bounds, bottomFadeEndPx, clipAspect)) {
                    view.setBottomFade(bottomFade, bounds, bottomFadeEndPx, clipAspect)
                }
            } else {
                frame.fadeFraction = bottomFade
                frame.fadeEndPx = bottomFadeEndPx
            }
        },
        modifier = modifier.onSizeChanged { bounds = it },
    )
}

/**
 * A frame off the clip, no bigger than [maxPx] on its longest edge — see
 * [CanvasArtworkPlayer]'s `frameCapturePx`.
 *
 * The aspect is kept rather than squared off. Nothing downstream draws this,
 * but everything downstream *averages* it, and squashing one axis would quietly
 * reweight which part of the frame each average is mostly made of.
 *
 * Null whenever the view has no frame to give — it is laid out but not yet
 * measured, or its surface has gone. A caller that gets null should keep what
 * it already had; the next tick will have one.
 */
private fun TextureView.captureAt(
    maxPx: Int,
    clipAspect: Float,
    contentMode: CanvasContentMode,
    alignPortraitTop: Boolean,
): Bitmap? {
    val viewWidth = width
    val viewHeight = height
    if (viewWidth <= 0 || viewHeight <= 0) return null
    val scale = maxPx.toFloat() / maxOf(viewWidth, viewHeight)
    return runCatching {
        // TextureView.getBitmap copies its texture layer, before the view's
        // RenderEffect; the pre-31 mask is on the parent frame instead.
        // Neither display-only fade is baked into the mesh's sampled frame.
        val frame = if (scale >= 1f) {
            getBitmap()
        } else {
            getBitmap(
                (viewWidth * scale).roundToInt().coerceAtLeast(1),
                (viewHeight * scale).roundToInt().coerceAtLeast(1),
            )
        } ?: return null
        if (contentMode != CanvasContentMode.FIT_PORTRAIT || clipAspect >= 1f || clipAspect <= 0f) {
            return frame
        }

        // getBitmap includes the view's transform. Read back only at the small
        // requested size, then exclude the transparent contain margins before
        // handing pixels to the mesh or legacy palette (both average RGB).
        val viewAspect = viewWidth.toFloat() / viewHeight
        val contentWidth = if (clipAspect < viewAspect) frame.height * clipAspect else frame.width.toFloat()
        val contentHeight = if (clipAspect < viewAspect) frame.height.toFloat() else frame.width / clipAspect
        val left = ceil((frame.width - contentWidth) / 2f).toInt().coerceIn(0, frame.width - 1)
        val top = if (alignPortraitTop) 0 else
            ceil((frame.height - contentHeight) / 2f).toInt().coerceIn(0, frame.height - 1)
        val right = (frame.width - left).coerceAtLeast(left + 1)
        val bottom = if (alignPortraitTop) contentHeight.toInt().coerceIn(1, frame.height) else
            (frame.height - top).coerceAtLeast(top + 1)
        Bitmap.createBitmap(frame, left, top, right - left, bottom - top)
    }.getOrNull()
}

/**
 * A frame off the clip, copied off the GPU without stalling the main thread.
 *
 * [TextureView.getBitmap] is a synchronous copy: it takes the texture layer's
 * pixels back off the GPU and blocks until they are here. Done on the thread
 * that draws the screen, that is a stall on every frame of a moving clip — and
 * the stall was what made the caller back its own cadence off, so the picture
 * arrived every 400ms and then every 800ms, and the backdrop behind an
 * animated cover lagged it by seconds.
 *
 * [PixelCopy] asks the render thread for the copy instead and hands the
 * picture back when it is done, so the main thread keeps running and the
 * cadence stays where the caller asked for it.
 *
 * The copy is of the clip's own frame — no view transform, no letterbox
 * margins — which is what the colour averages want anyway: they used to have
 * to crop the transparent margins out of a contained portrait clip first, and
 * a frame with no margins in it needs none of that.
 *
 * Where the copy cannot be made, the view is read the old way instead.
 */
private suspend fun TextureView.captureLiveFrame(
    maxPx: Int,
    video: VideoSize?,
    clipAspect: Float,
    contentMode: CanvasContentMode,
    alignPortraitTop: Boolean,
    copyHandler: Handler,
): Bitmap? {
    val texture = surfaceTexture
    val size = video
    if (texture == null || size == null || size.width <= 0 || size.height <= 0) {
        return captureAt(maxPx, clipAspect, contentMode, alignPortraitTop)
    }
    val videoWidth = (size.width * size.pixelWidthHeightRatio).roundToInt()
    val videoHeight = size.height
    if (videoWidth <= 0 || videoHeight <= 0) {
        return captureAt(maxPx, clipAspect, contentMode, alignPortraitTop)
    }
    // The clip's own shape, no bigger than [maxPx] on its longest edge.
    val scale = minOf(1f, maxPx.toFloat() / maxOf(videoWidth, videoHeight))
    val bitmap = Bitmap.createBitmap(
        (videoWidth * scale).roundToInt().coerceAtLeast(1),
        (videoHeight * scale).roundToInt().coerceAtLeast(1),
        Bitmap.Config.ARGB_8888,
    )
    val surface = Surface(texture)
    val result = runCatching {
        suspendCancellableCoroutine { continuation ->
            PixelCopy.request(
                surface,
                bitmap,
                { copied ->
                    // Let go of the surface here rather than on cancellation:
                    // the copy may still be reading from it.
                    if (continuation.isActive) continuation.resume(copied)
                },
                // The copy's own thread, not the main one: the copy finishes
                // when the GPU finishes with it, and the main thread's
                // backlog is not part of that. See [FrameCopyThread].
                copyHandler,
            )
        }
    }.getOrDefault(PixelCopy.ERROR_UNKNOWN)
    surface.release()
    if (result != PixelCopy.SUCCESS) {
        Log.w(TAG, "live frame copy failed ($result), reading the view instead")
        bitmap.recycle()
        return captureAt(maxPx, clipAspect, contentMode, alignPortraitTop)
    }
    return bitmap
}

/**
 * Big enough that averaging it is stable, small enough that reading it back off
 * the GPU is not an event. Every consumer reduces this to a handful of colours.
 */
private const val FRAME_CAPTURE_PX = 128

/**
 * A TextureView stretches its content to its own bounds. Compensate with a
 * transform: cover by default, or contain for a portrait clip when the hero
 * explicitly requests it. An unknown size clears the old transform.
 */
private fun TextureView.applyContentTransform(
    clipAspect: Float,
    contentMode: CanvasContentMode,
    alignPortraitTop: Boolean,
): Boolean {
    val bounds = IntSize(width, height)
    if (bounds.width <= 0 || bounds.height <= 0 || !clipAspect.isFinite() || clipAspect <= 0f) {
        setTransform(Matrix())
        return false
    }
    val viewAspect = bounds.width.toFloat() / bounds.height
    val pivotX = bounds.width / 2f
    val pivotY = if (alignPortraitTop && contentMode == CanvasContentMode.FIT_PORTRAIT && clipAspect < 1f) {
        0f
    } else bounds.height / 2f
    val matrix = Matrix().apply {
        if (clipAspect > 1.15f) {
            // Center-fit 16:9 widescreen video cleanly inside its stage without vertical distortion
            if (clipAspect > viewAspect) {
                setScale(1f, viewAspect / clipAspect, bounds.width / 2f, bounds.height / 2f)
            } else {
                setScale(clipAspect / viewAspect, 1f, bounds.width / 2f, bounds.height / 2f)
            }
        } else {
            val fit = contentMode == CanvasContentMode.FIT_PORTRAIT && clipAspect < 1f
            if (fit && clipAspect > viewAspect) {
                setScale(1f, viewAspect / clipAspect, pivotX, pivotY)
            } else if (fit) {
                setScale(clipAspect / viewAspect, 1f, pivotX, pivotY)
            } else if (clipAspect > viewAspect) {
                setScale(clipAspect / viewAspect, 1f, pivotX, pivotY)
            } else {
                setScale(1f, viewAspect / clipAspect, pivotX, pivotY)
            }
        }
    }
    setTransform(matrix)
    return true
}

/**
 * Dissolves the clip's bottom edge into whatever is behind it.
 *
 * Done here, on the view's own RenderNode, rather than with a DstIn mask in the
 * caller's draw scope: a TextureView's frames are composited from its surface
 * and a Compose blend drawn over the node simply doesn't reach them — the mask
 * lands on the layer around the video and leaves the video's own hard edge
 * exactly where it was.
 *
 * [RenderEffect] is API 31+; below that [FadingBottomFrame] does the same job
 * the older way, with a saveLayer and a Porter-Duff mask.
 */
@RequiresApi(Build.VERSION_CODES.S)
internal fun TextureView.setBottomFade(
    fraction: Float,
    bounds: IntSize,
    endPx: Float?,
    clipAspect: Float = 0f,
) {
    if (bounds.width <= 0 || bounds.height <= 0) {
        setRenderEffect(null)
        return
    }
    val endY = endPx?.coerceIn(0f, bounds.height.toFloat()) ?: bounds.height.toFloat()
    if (fraction <= 0.001f || endY <= 0f) {
        setRenderEffect(null)
        return
    }
    val gradient = LinearGradient(
        0f,
        endY * (1f - fraction.coerceAtMost(1f)),
        0f,
        endY,
        android.graphics.Color.BLACK,
        android.graphics.Color.TRANSPARENT,
        Shader.TileMode.CLAMP,
    )
    // createOffsetEffect(0, 0) is the identity effect over the node's own
    // content, which is the only way to name "what this view drew" as the
    // destination of a blend.
    setRenderEffect(
        RenderEffect.createBlendModeEffect(
            RenderEffect.createOffsetEffect(0f, 0f),
            RenderEffect.createShaderEffect(gradient),
            BlendMode.DST_IN,
        ),
    )
}

/**
 * The pre-[Build.VERSION_CODES.S] bottom fade: the same dissolve
 * [setBottomFade] gets from a [RenderEffect], done the way it was done before
 * there was one.
 *
 * Draw the child into an offscreen layer, paint a gradient over that layer with
 * [PorterDuff.Mode.DST_IN], then compose the result down. Because the layer is
 * this group's — not the TextureView's own node — the video frames are inside it
 * by the time the mask lands, which is exactly what a Compose blend over the
 * texture cannot achieve.
 *
 * It costs a full-screen offscreen buffer per frame, so it stays off entirely
 * while [fadeFraction] is zero: with no fade asked for this is a plain
 * FrameLayout and `dispatchDraw` takes the ordinary path.
 */
/**
 * What the update block last applied to the clip's view, so it re-applies a
 * transform or a fade only when one of its inputs has actually changed.
 */
internal class AppliedLook {
    private var aspect = Float.NaN
    private var mode: CanvasContentMode? = null
    private var alignTop = false
    private var width = -1
    private var height = -1

    private var fade = Float.NaN
    private var fadeBounds = IntSize(-1, -1)
    private var fadeEnd: Float? = Float.NaN
    private var fadeClipAspect = Float.NaN

    fun transformDiffers(
        clipAspect: Float,
        contentMode: CanvasContentMode,
        alignPortraitTop: Boolean,
        viewWidth: Int,
        viewHeight: Int,
    ): Boolean {
        if (clipAspect == aspect && contentMode == mode && alignPortraitTop == alignTop &&
            viewWidth == width && viewHeight == height
        ) return false
        aspect = clipAspect
        mode = contentMode
        alignTop = alignPortraitTop
        width = viewWidth
        height = viewHeight
        return true
    }

    fun fadeDiffers(fraction: Float, bounds: IntSize, endPx: Float?, clipAspect: Float = 0f): Boolean {
        if (fraction == fade && bounds == fadeBounds && endPx == fadeEnd && clipAspect == fadeClipAspect) return false
        fade = fraction
        fadeBounds = bounds
        fadeEnd = endPx
        fadeClipAspect = clipAspect
        return true
    }
}

internal class FadingBottomFrame(context: Context) : FrameLayout(context) {
    /** See [AppliedLook]. */
    val applied = AppliedLook()

    /** Share of the height, from the bottom, over which the child dissolves. */
    var fadeFraction: Float = 0f
        set(value) {
            val clamped = value.coerceIn(0f, 1f)
            if (clamped == field) return
            field = clamped
            // A software layer would defeat the point — the texture has to stay
            // hardware-composited — so this is only ever the invalidate.
            gradient = null
            invalidate()
        }
    /** Optional video bottom in this frame's pixels; null retains the historical view bottom. */
    var fadeEndPx: Float? = null
        set(value) {
            if (value == field) return
            field = value
            gradient = null
            invalidate()
        }

    private val maskPaint = Paint().apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }
    private var gradient: LinearGradient? = null
    private var gradientHeight = 0

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        gradient = null
    }

    override fun dispatchDraw(canvas: Canvas) {
        val fade = fadeFraction
        val endY = fadeEndPx?.coerceIn(0f, height.toFloat()) ?: height.toFloat()
        if (fade <= 0.001f || endY <= 0f) {
            super.dispatchDraw(canvas)
            return
        }
        val shader = gradient?.takeIf { gradientHeight == height } ?: LinearGradient(
            0f,
            endY * (1f - fade),
            0f,
            endY,
            android.graphics.Color.BLACK,
            android.graphics.Color.TRANSPARENT,
            Shader.TileMode.CLAMP,
        ).also {
            gradient = it
            gradientHeight = height
        }
        maskPaint.shader = shader
        val layer = canvas.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null)
        super.dispatchDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), maskPaint)
        canvas.restoreToCount(layer)
    }
}

private fun urlHost(url: String): String =
    runCatching { Uri.parse(url).host }.getOrNull().takeUnless { it.isNullOrBlank() } ?: "unknown"

/**
 * Apple serves HLS, Tidal and the community index serve MP4. Naming the type
 * saves ExoPlayer a sniff, and an unrecognised URL is left for it to work out.
 */
private fun mimeTypeOf(url: String): String? {
    if (url.contains("mime=video%2Fwebm") || url.contains("mime=video/webm")) {
        return MimeTypes.VIDEO_WEBM
    }
    if (url.contains("mime=video%2Fmp4") || url.contains("mime=video/mp4")) {
        return MimeTypes.VIDEO_MP4
    }
    val path = url.substringBefore('?').lowercase(Locale.ROOT)
    return when {
        path.endsWith(".m3u8") -> MimeTypes.APPLICATION_M3U8
        path.endsWith(".mp4") -> MimeTypes.VIDEO_MP4
        path.endsWith(".webm") -> MimeTypes.VIDEO_WEBM
        else -> null
    }
}

/** The phone's decoder behind [CanvasArtworkPlayer] — see [PlayerHost.CanvasVideo]. */
@Composable
internal fun AndroidCanvasVideo(spec: CanvasVideoSpec, modifier: Modifier) {
    AndroidCanvasArtworkPlayer(
        canvas = spec.canvas,
        isPlaying = spec.isPlaying,
        positionMs = spec.positionMs,
        isScrubbing = spec.isScrubbing,
        modifier = modifier,
        contentMode = spec.contentMode,
        alignPortraitTop = spec.alignPortraitTop,
        onAspectRatioChanged = spec.onAspectRatioChanged,
        portraitRevealBounds = spec.portraitRevealBounds,
        presentationAlpha = spec.presentationAlpha,
        onRenderedChanged = spec.onRenderedChanged,
        onFrameCaptured = spec.onFrameCaptured,
        refreshFrameEveryMs = spec.refreshFrameEveryMs,
        frameCapturePx = spec.frameCapturePx,
        onCoverChanged = spec.onCoverChanged,
        bottomFade = spec.bottomFade,
        bottomFadeEndPx = spec.bottomFadeEndPx,
        pausedForTransition = spec.pausedForTransition,
        underStillCover = spec.underStillCover,
    )
}
