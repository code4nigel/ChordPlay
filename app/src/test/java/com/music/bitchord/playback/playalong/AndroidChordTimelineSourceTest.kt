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
package com.music.bitchord.playback.playalong

import android.media.MediaDataSource
import com.music.bitchord.data.model.EpisodeInfo
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.playalong.ChordAnalysisFailureReason
import com.music.bitchord.data.playalong.ChordAnalysisState
import com.music.bitchord.data.playalong.ChordQuality
import com.music.bitchord.data.playalong.ChordSegment
import com.music.bitchord.data.playalong.ChordSymbol
import com.music.bitchord.data.playalong.ChordTimeline
import com.music.bitchord.data.playalong.ChordTimelineStore
import com.music.bitchord.data.playalong.PitchClass
import com.music.bitchord.data.playalong.UnsupportedSourceReason
import com.music.bitchord.playback.smart.TrackAnalysis
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class AndroidChordTimelineSourceTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun testSong(
        videoId: String = "track_1",
        title: String = "Test Track",
        isLive: Boolean = false,
        isAudiobook: Boolean = false,
        episode: EpisodeInfo? = null,
    ) = Song(
        videoId = videoId,
        title = title,
        artist = "Test Artist",
        thumbnailUrl = null,
        durationText = "3:20",
        isLive = isLive,
        isAudiobook = isAudiobook,
        episode = episode,
    )

    private fun sampleTimeline(trackId: String = "track_1", isPreview: Boolean = false) = ChordTimeline(
        trackId = trackId,
        keyLabel = "C major",
        bpm = 120,
        segments = listOf(
            ChordSegment(
                id = "${trackId}_0",
                chord = ChordSymbol(PitchClass.C, ChordQuality.MAJOR),
                startMs = 0L,
                endMs = 2_000L,
                confidence = 0.9f,
            ),
            ChordSegment(
                id = "${trackId}_1",
                chord = ChordSymbol(PitchClass.G, ChordQuality.MAJOR),
                startMs = 2_000L,
                endMs = 4_000L,
                confidence = 0.88f,
            ),
        ),
        isPreview = isPreview,
    )

    private fun dummySource(label: String = "test.mp3", tempFile: File? = null): PlayAlongAudioSource =
        PlayAlongAudioSource(
            origin = if (tempFile != null) PlayAlongSourceOrigin.HTTP_TEMP_FILE else PlayAlongSourceOrigin.AUDIO_CACHE,
            label = label,
            tempFile = tempFile,
            mediaDataSourceFactory = {
                object : MediaDataSource() {
                    override fun getSize(): Long = 0L
                    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int = -1
                    override fun close() = Unit
                }
            },
        )

    private fun newStore(): ChordTimelineStore {
        val dir = tempFolder.newFolder()
        return ChordTimelineStore(directoryOf = { dir })
    }

    private fun TestScope.newSource(
        store: ChordTimelineStore = newStore(),
        resolveSource: suspend (Song, Long) -> PlayAlongSourceOutcome = { song, _ ->
            PlayAlongSourceOutcome.Resolved(dummySource(song.title))
        },
        analyzeSource: suspend (
            String,
            PlayAlongAudioSource,
            DoubleArray?,
            () -> Boolean,
            Long,
        ) -> Pair<PlayAlongDecodeOutcome, ChordTimeline?> = { trackId, _, _, _, _ ->
            PlayAlongDecodeOutcome.Completed(decodedSeconds = 4.0, chunksFed = 1, samplesFed = 44_100L) to
                sampleTimeline(trackId = trackId, isPreview = false)
        },
        lookupBeatsSec: (String) -> DoubleArray? = { null },
    ) = AndroidChordTimelineSource(
        store = store,
        resolveSource = resolveSource,
        analyzeSource = analyzeSource,
        lookupBeatsSec = lookupBeatsSec,
        workerDispatcher = StandardTestDispatcher(testScheduler),
    )

    @Test
    fun unanalyzedTrackStaysIdleWithoutBackgroundWork() = runTest {
        var resolverCalls = 0
        var analyzerCalls = 0
        val source = newSource(
            resolveSource = { song, _ ->
                resolverCalls++
                PlayAlongSourceOutcome.Resolved(dummySource(song.title))
            },
            analyzeSource = { trackId, _, _, _, _ ->
                analyzerCalls++
                PlayAlongDecodeOutcome.Completed(4.0, 1, 44_100L) to sampleTimeline(trackId)
            },
        )

        val state = source.stateFor("never_analyzed")
        advanceUntilIdle()

        assertEquals(ChordAnalysisState.Idle, state.value)
        assertEquals(0, resolverCalls)
        assertEquals(0, analyzerCalls)
    }

    @Test
    fun cachedTimelineAutoLoadsOnStateForAndSkipsReanalysis() = runTest {
        val store = newStore()
        val cached = sampleTimeline(trackId = "cached_1", isPreview = false)
        store.save("cached_1", cached)

        var resolverCalls = 0
        val source = newSource(
            store = store,
            resolveSource = { song, _ ->
                resolverCalls++
                PlayAlongSourceOutcome.Resolved(dummySource(song.title))
            },
        )

        val state = source.stateFor("cached_1")
        assertTrue(state.value is ChordAnalysisState.Ready)
        val ready = state.value as ChordAnalysisState.Ready
        assertFalse(ready.timeline.isPreview)
        assertEquals(cached.segments, ready.timeline.segments)

        source.requestAnalysis(testSong(videoId = "cached_1"), 200_000L)
        advanceUntilIdle()
        assertEquals(0, resolverCalls)
    }

    @Test
    fun requestAnalysisWalksPreparingAnalyzingReadyForwardsBeatsAndCaches() = runTest {
        val store = newStore()
        val resolveGate = CompletableDeferred<PlayAlongSourceOutcome>()
        val analyzeGate = CompletableDeferred<Pair<PlayAlongDecodeOutcome, ChordTimeline?>>()
        val expectedBeats = doubleArrayOf(0.5, 1.0, 1.5, 2.0)
        var capturedBeats: DoubleArray? = null

        val source = newSource(
            store = store,
            lookupBeatsSec = { expectedBeats },
            resolveSource = { _, _ -> resolveGate.await() },
            analyzeSource = { _, _, beats, _, _ ->
                capturedBeats = beats
                analyzeGate.await()
            },
        )

        val flow = source.stateFor("track_walk")
        assertEquals(ChordAnalysisState.Idle, flow.value)

        source.requestAnalysis(testSong(videoId = "track_walk", title = "Walk Song"), 180_000L)
        assertEquals(ChordAnalysisState.Preparing("Walk Song"), flow.value)

        resolveGate.complete(PlayAlongSourceOutcome.Resolved(dummySource("Walk Song")))
        testScheduler.runCurrent()
        assertEquals(ChordAnalysisState.Analyzing("Walk Song"), flow.value)

        val expectedTimeline = sampleTimeline(trackId = "track_walk", isPreview = false)
        analyzeGate.complete(
            PlayAlongDecodeOutcome.Completed(180.0, 45, 1_984_500L) to expectedTimeline,
        )
        advanceUntilIdle()

        val ready = flow.value as? ChordAnalysisState.Ready
        assertNotNull(ready)
        assertFalse(ready!!.timeline.isPreview)
        assertTrue(expectedBeats.contentEquals(capturedBeats))

        val loadedFromDisk = store.load("track_walk")
        assertNotNull(loadedFromDisk)
        assertFalse(loadedFromDisk!!.isPreview)
        assertEquals(expectedTimeline.segments, loadedFromDisk.segments)
    }

    @Test
    fun liveRadioAndSpokenWordReturnUnsupportedSourceWithoutAnalyzing() = runTest {
        var analyzerCalls = 0
        val source = newSource(
            analyzeSource = { trackId, _, _, _, _ ->
                analyzerCalls++
                PlayAlongDecodeOutcome.Completed(4.0, 1, 44_100L) to sampleTimeline(trackId)
            },
        )

        val liveSong = testSong(videoId = "live_1", isLive = true)
        source.requestAnalysis(liveSong, 0L)
        assertEquals(
            ChordAnalysisState.UnsupportedSource(UnsupportedSourceReason.LIVE_RADIO),
            source.stateFor("live_1").value,
        )

        val audiobookSong = testSong(videoId = "book_1", isAudiobook = true)
        source.requestAnalysis(audiobookSong, 300_000L)
        assertEquals(
            ChordAnalysisState.UnsupportedSource(UnsupportedSourceReason.SPOKEN_WORD),
            source.stateFor("book_1").value,
        )

        advanceUntilIdle()
        assertEquals(0, analyzerCalls)
    }

    @Test
    fun unsupportedFormatFromResolverOrDecoderMapsToUnsupportedFormat() = runTest {
        val source = newSource(
            resolveSource = { song, _ ->
                when (song.videoId) {
                    "bad_ext" -> PlayAlongSourceOutcome.UnsupportedFormat(fileName = "clip.midi", mimeType = "audio/midi")
                    else -> PlayAlongSourceOutcome.Resolved(dummySource(song.title))
                }
            },
            analyzeSource = { _, _, _, _, _ ->
                PlayAlongDecodeOutcome.UnsupportedFormat(mimeType = "audio/x-unknown") to null
            },
        )

        source.requestAnalysis(testSong(videoId = "bad_ext", title = "clip.midi"), 10_000L)
        advanceUntilIdle()
        assertEquals(
            ChordAnalysisState.UnsupportedFormat(fileName = "clip.midi", mimeType = "audio/midi"),
            source.stateFor("bad_ext").value,
        )

        source.requestAnalysis(testSong(videoId = "bad_codec", title = "weird.m4a"), 10_000L)
        advanceUntilIdle()
        assertEquals(
            ChordAnalysisState.UnsupportedFormat(fileName = "weird.m4a", mimeType = "audio/x-unknown"),
            source.stateFor("bad_codec").value,
        )
    }

    @Test
    fun durationStreamSizeAndTimeoutGuardrailsMapToFailed() = runTest {
        val source = newSource(
            resolveSource = { song, _ ->
                when (song.videoId) {
                    "over_15m" -> PlayAlongSourceOutcome.Failed(
                        reason = PlayAlongFailureReason.DURATION_EXCEEDED,
                        message = "Too long (>15 min).",
                    )
                    "over_25mb" -> PlayAlongSourceOutcome.Failed(
                        reason = PlayAlongFailureReason.STREAM_TOO_LARGE,
                        message = "Stream exceeds 25 MB limit.",
                    )
                    else -> PlayAlongSourceOutcome.Resolved(dummySource(song.title))
                }
            },
            analyzeSource = { trackId, _, _, _, _ ->
                when (trackId) {
                    "decoder_over_15m" -> PlayAlongDecodeOutcome.DurationExceeded(960.0) to null
                    "timed_out" -> PlayAlongDecodeOutcome.TimedOut to null
                    else -> PlayAlongDecodeOutcome.Failed("Unexpected") to null
                }
            },
        )

        source.requestAnalysis(testSong(videoId = "over_15m"), 950_000L)
        advanceUntilIdle()
        val f1 = source.stateFor("over_15m").value as ChordAnalysisState.Failed
        assertFalse(f1.message.isNullOrBlank())
        assertEquals(ChordAnalysisFailureReason.DURATION_EXCEEDED, f1.reason)

        source.requestAnalysis(testSong(videoId = "over_25mb"), 200_000L)
        advanceUntilIdle()
        val f2 = source.stateFor("over_25mb").value as ChordAnalysisState.Failed
        assertFalse(f2.message.isNullOrBlank())
        assertEquals(ChordAnalysisFailureReason.STREAM_TOO_LARGE, f2.reason)

        source.requestAnalysis(testSong(videoId = "decoder_over_15m"), 200_000L)
        advanceUntilIdle()
        val f3 = source.stateFor("decoder_over_15m").value as ChordAnalysisState.Failed
        assertEquals(AndroidChordTimelineSource.DURATION_EXCEEDED_MESSAGE, f3.message)
        assertEquals(ChordAnalysisFailureReason.DURATION_EXCEEDED, f3.reason)

        source.requestAnalysis(testSong(videoId = "timed_out"), 200_000L)
        advanceUntilIdle()
        val f4 = source.stateFor("timed_out").value as ChordAnalysisState.Failed
        assertEquals(AndroidChordTimelineSource.TIMED_OUT_MESSAGE, f4.message)
        assertEquals(ChordAnalysisFailureReason.TIMED_OUT, f4.reason)
    }

    @Test
    fun startingNewTrackSupersedesInFlightJobClosesTempFileAndCompletesSecondTrack() = runTest {
        val trackATempFile = tempFolder.newFile("trackA_temp.m4a").apply { writeBytes(ByteArray(32)) }
        var trackACancelObserved = false
        val trackAEnteredAnalyze = CompletableDeferred<Unit>()
        val trackARelease = CompletableDeferred<Unit>()

        val source = newSource(
            resolveSource = { song, _ ->
                if (song.videoId == "track_a") {
                    PlayAlongSourceOutcome.Resolved(dummySource("Track A", tempFile = trackATempFile))
                } else {
                    PlayAlongSourceOutcome.Resolved(dummySource("Track B"))
                }
            },
            analyzeSource = { trackId, _, _, isCancelled, _ ->
                if (trackId == "track_a") {
                    trackAEnteredAnalyze.complete(Unit)
                    try {
                        trackARelease.await()
                    } finally {
                        trackACancelObserved = isCancelled()
                    }
                    PlayAlongDecodeOutcome.Cancelled to null
                } else {
                    PlayAlongDecodeOutcome.Completed(120.0, 30, 1_323_000L) to sampleTimeline(trackId = "track_b")
                }
            },
        )

        source.requestAnalysis(testSong(videoId = "track_a", title = "Track A"), 180_000L)
        testScheduler.runCurrent()
        assertTrue(trackAEnteredAnalyze.isCompleted)

        source.requestAnalysis(testSong(videoId = "track_b", title = "Track B"), 180_000L)
        assertEquals(ChordAnalysisState.Idle, source.stateFor("track_a").value)
        assertEquals(ChordAnalysisState.Preparing("Track B"), source.stateFor("track_b").value)

        trackARelease.complete(Unit)
        advanceUntilIdle()

        assertTrue(trackACancelObserved)
        assertFalse(trackATempFile.exists())
        assertEquals(ChordAnalysisState.Idle, source.stateFor("track_a").value)
        val trackBState = source.stateFor("track_b").value as ChordAnalysisState.Ready
        assertFalse(trackBState.timeline.isPreview)
    }

    @Test
    fun retryRerunsFailedOrReadyTrackAndClearsDebugOverride() = runTest {
        var attempts = 0
        val source = newSource(
            resolveSource = { song, _ ->
                attempts++
                if (attempts == 1) {
                    PlayAlongSourceOutcome.Failed(PlayAlongFailureReason.NETWORK_ERROR, "Offline")
                } else {
                    PlayAlongSourceOutcome.Resolved(dummySource(song.title))
                }
            },
        )

        val song = testSong(videoId = "retry_track")
        source.requestAnalysis(song, 120_000L)
        advanceUntilIdle()
        assertTrue(source.stateFor("retry_track").value is ChordAnalysisState.Failed)

        // Apply debug override, then confirm retry clears it and succeeds on attempt 2.
        source.setDebugStateOverride("retry_track", ChordAnalysisState.Idle)
        source.retry(song, 120_000L)
        advanceUntilIdle()

        val ready = source.stateFor("retry_track").value as ChordAnalysisState.Ready
        assertFalse(ready.timeline.isPreview)
        assertEquals(2, attempts)

        // Explicit retry even from Ready re-analyzes freshly.
        source.retry(song, 120_000L)
        advanceUntilIdle()
        assertEquals(3, attempts)
    }

    @Test
    fun debugOverridesPauseAnalysisAndRestoreCachedOrIdleOnClear() = runTest {
        val store = newStore()
        val cached = sampleTimeline(trackId = "dbg_cached", isPreview = false)
        store.save("dbg_cached", cached)

        var resolverCalls = 0
        val source = newSource(
            store = store,
            resolveSource = { song, _ ->
                resolverCalls++
                PlayAlongSourceOutcome.Resolved(dummySource(song.title))
            },
        )

        val failedOverride = ChordAnalysisState.Failed("Simulated failure")
        source.setDebugStateOverride("dbg_uncached", failedOverride)
        assertEquals(failedOverride, source.stateFor("dbg_uncached").value)
        source.requestAnalysis(testSong(videoId = "dbg_uncached"), 120_000L)
        advanceUntilIdle()
        assertEquals(0, resolverCalls)
        assertEquals(failedOverride, source.stateFor("dbg_uncached").value)

        source.clearDebugStateOverride("dbg_uncached")
        assertEquals(ChordAnalysisState.Idle, source.stateFor("dbg_uncached").value)

        val analyzingOverride = ChordAnalysisState.Analyzing("Manual override")
        source.setDebugStateOverride("dbg_cached", analyzingOverride)
        assertEquals(analyzingOverride, source.stateFor("dbg_cached").value)
        source.clearDebugStateOverride("dbg_cached")
        val restored = source.stateFor("dbg_cached").value as ChordAnalysisState.Ready
        assertEquals(cached.segments, restored.timeline.segments)
    }

    @Test
    fun extractBeatsSecValidatesConfidenceAndReturnsFullBeatGrid() {
        val lowConfidence = TrackAnalysis(
            status = TrackAnalysis.STATUS_READY,
            trackId = "t1",
            duration = 10.0,
            bpm = 120.0,
            beatInterval = 0.5,
            beatConfidence = 0.2,
            firstBeat = 0.25,
        )
        assertNull(AndroidChordTimelineSource.extractBeatsSec(lowConfidence))

        val highConfidence = TrackAnalysis(
            status = TrackAnalysis.STATUS_READY,
            trackId = "t2",
            duration = 4.0,
            bpm = 120.0,
            beatInterval = 0.5,
            beatConfidence = 0.85,
            firstBeat = 0.75,
        )
        val beats = AndroidChordTimelineSource.extractBeatsSec(highConfidence)
        assertNotNull(beats)
        assertEquals(0.25, beats!!.first(), 1e-6)
        assertEquals(3.75, beats.last(), 1e-6)
        assertEquals(8, beats.size)
    }
}
