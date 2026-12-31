package com.music.bitchord.playback

import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.music.bitchord.data.NerdStats
import com.music.bitchord.data.innertube.StreamResolver
import com.music.bitchord.data.TrackLog
import com.music.bitchord.data.listentogether.ListenTogether
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.sponsorblock.SkipState
import com.music.bitchord.data.sponsorblock.SponsorBlock
import com.music.bitchord.data.sponsorblock.SponsorBlockStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

/**
 * Skips (or prompts to skip in Manual mode) SponsorBlock segments for YouTube tracks.
 *
 * Uses adaptive sleep intervals (200ms near a segment, up to 2s otherwise), prefetches
 * the next queue item on track transitions, guards against audio-vs-video duration
 * mismatches, and respects Listen Together host lock & live streams.
 */
class SponsorBlockSkipper(
    private val scope: CoroutineScope,
    private val player: () -> ExoPlayer?,
    private val onSkipped: (category: String, undo: () -> Unit) -> Unit,
    private val onManualPrompt: (category: String, skipNow: () -> Unit) -> Unit,
) {
    private var playKey: String? = null
    private var planCategories: Set<String> = emptySet()
    private var state: SkipState? = null
    private val asked = ConcurrentHashMap.newKeySet<String>()
    private val loggedSource = HashSet<String>()
    private var ownSeekUntil = 0L
    private val wake = Channel<Unit>(Channel.CONFLATED)

    fun start() {
        scope.launch {
            while (isActive) {
                val rest = runCatching { tick() }.getOrDefault(TICK_MS)
                when {
                    rest == Long.MAX_VALUE -> wake.receive()
                    rest <= TICK_MS -> delay(TICK_MS)
                    else -> withTimeoutOrNull(rest) { wake.receive() }
                }
            }
        }
    }

    fun onPlaybackStateChanged() {
        wake.trySend(Unit)
    }

    fun onTransition(item: MediaItem?) {
        playKey = null
        state = null
        wake.trySend(Unit)
        if (!AppSettings.sponsorBlockEnabled.value) return
        item?.mediaId?.let(::ensureAsked)
        val p = player() ?: return
        val next = p.nextMediaItemIndex
        if (next != C.INDEX_UNSET) ensureAsked(p.getMediaItemAt(next).mediaId)
    }

    fun onSeek(positionMs: Long) {
        wake.trySend(Unit)
        if (SystemClock.elapsedRealtime() < ownSeekUntil) return
        state?.soughtTo(positionMs)
    }

    fun onSettingsChanged() {
        playKey = null
        state = null
        wake.trySend(Unit)
    }

    private fun ensureAsked(mediaId: String) {
        if (!isYouTubeId(mediaId) || !asked.add(mediaId)) return
        scope.launch(Dispatchers.IO) {
            SponsorBlockStore.parts(mediaId)
            wake.trySend(Unit)
        }
    }

    private fun tick(): Long {
        if (!AppSettings.sponsorBlockEnabled.value) return Long.MAX_VALUE
        if (ListenTogether.state.value.controlsLocked) return Long.MAX_VALUE
        val p = player() ?: return Long.MAX_VALUE
        if (!p.playWhenReady) return Long.MAX_VALUE
        val item = p.currentMediaItem ?: return Long.MAX_VALUE
        val id = item.mediaId
        if (!eligible(item)) return Long.MAX_VALUE

        val activeCategories = AppSettings.sponsorBlockCategories.value
        if (playKey != id || planCategories != activeCategories) {
            ensureAsked(id)
            val parts = SponsorBlockStore.cached(id) ?: run {
                lastEvent = "$id: waiting for SponsorBlock" + if (SponsorBlockStore.failedFor(id)) " (unavailable)" else ""
                return WAITING_REST_MS
            }
            val length = p.duration.takeIf { it != C.TIME_UNSET } ?: return TICK_MS
            playKey = id
            planCategories = activeCategories
            val matches = SponsorBlock.timingsMatch(parts, length)
            val plan = if (matches) SponsorBlock.plan(parts, activeCategories) else emptyList()
            lastEvent = "$id: ${parts.size} parts, ${plan.size} to skip" + if (matches) "" else " (duration mismatch ${length}ms)"
            TrackLog.d("SponsorBlock", lastEvent, about = id)
            state = SkipState(plan)
        }

        val s = state ?: return TICK_MS
        val duration = p.duration.takeIf { it != C.TIME_UNSET } ?: 0L
        val position = p.currentPosition
        val action = s.at(position, duration) ?: return restUntilNextPart(s, position)

        if (AppSettings.sponsorBlockSkipMode.value == SponsorBlock.SkipMode.MANUAL_SKIP) {
            val part = when (action) {
                is SkipState.Action.SeekTo -> action.segment
                is SkipState.Action.EndTrack -> action.segment
            }
            lastEvent = "$id: manual prompt for ${part.category}"
            onManualPrompt(part.category) {
                if (player() === p && p.currentMediaItem?.mediaId == id && state === s) {
                    executeAction(p, id, s, duration, action)
                }
            }
            return TICK_MS
        }

        executeAction(p, id, s, duration, action)
        return TICK_MS
    }

    private fun executeAction(
        p: ExoPlayer,
        id: String,
        s: SkipState,
        duration: Long,
        action: SkipState.Action,
    ) {
        ownSeekUntil = SystemClock.elapsedRealtime() + OWN_SEEK_MS
        lastEvent = "$id: skipping $action"
        TrackLog.d("SponsorBlock", lastEvent, about = id)
        val part = when (action) {
            is SkipState.Action.SeekTo -> {
                p.seekTo(action.toMs)
                action.segment
            }
            is SkipState.Action.EndTrack -> {
                if (p.hasNextMediaItem()) p.seekToNextMediaItem() else p.seekTo(duration)
                action.segment
            }
        }
        if (AppSettings.sponsorBlockToast.value && action is SkipState.Action.SeekTo) {
            onSkipped(part.category) {
                if (player() === p && p.currentMediaItem?.mediaId == id && state === s) {
                    s.undo(part.uuid)
                    ownSeekUntil = SystemClock.elapsedRealtime() + OWN_SEEK_MS
                    p.seekTo(part.startMs)
                }
            }
        }
    }

    private fun restUntilNextPart(s: SkipState, positionMs: Long): Long {
        val next = s.parts.filter { it.endMs > positionMs }.minOfOrNull { it.startMs } ?: return MAX_REST_MS
        val gap = next - positionMs
        return if (gap <= NEAR_PART_MS) TICK_MS else minOf(gap / 2, MAX_REST_MS)
    }

    private fun eligible(item: MediaItem): Boolean {
        val id = item.mediaId
        if (!isYouTubeId(id)) return false
        val song = item.toSong()
        if (song.isLive || StreamResolver.isKnownLive(id)) return false
        val source = NerdStats.sourceFor(id)
        if (source != null && !source.startsWith("YouTube", ignoreCase = true)) {
            if (loggedSource.add(id)) {
                lastEvent = "$id: from $source, not YouTube: not skipped"
                TrackLog.d("SponsorBlock", lastEvent, about = id)
            }
            return false
        }
        val podcast = song.episode != null
        return !podcast || AppSettings.sponsorBlockPodcasts.value
    }

    companion object {
        const val TICK_MS = 200L
        private const val OFF_REST_MS = 2_000L
        private const val PAUSED_REST_MS = 1_000L
        private const val WAITING_REST_MS = 500L
        private const val MAX_REST_MS = 2_000L
        private const val NEAR_PART_MS = 1_000L
        private const val OWN_SEEK_MS = 1_500L

        @Volatile var lastEvent: String = "nothing yet"

        fun isYouTubeId(id: String): Boolean =
            id.length == 11 && id.none { it == ':' || it == '/' || it == '.' }
    }
}
