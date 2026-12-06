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
package com.music.bitchord.data.playalong

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.isSpokenWord
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max

/**
 * A single contiguous time span within a [ChordTimeline] representing one active chord.
 */
data class ChordSegment(
    val id: String,
    val chord: ChordSymbol,
    val startMs: Long,
    val endMs: Long,
    val confidence: Float? = null,
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(1L)

    fun progressAt(positionMs: Long): Float {
        if (endMs <= startMs) return 0f
        return ((positionMs - startMs).toFloat() / (endMs - startMs).toFloat()).coerceIn(0f, 1f)
    }
}

/**
 * Time-ordered progression of chords synchronized to a specific track's real playback position.
 *
 * When [isPreview] is true, the UI MUST display an honest preview badge and never present
 * the sample progression as audio-detected chords (see ADR-0002).
 */
data class ChordTimeline(
    val trackId: String,
    val keyLabel: String?,
    val bpm: Int?,
    val segments: List<ChordSegment>,
    val isPreview: Boolean,
) {
    /**
     * Binary search for the active [ChordSegment] index at [positionMs], or `-1` when empty.
     *
     * - Before the first segment's [ChordSegment.startMs], returns `0` so the opening chord is ready.
     * - On exact transition timestamps (`positionMs == next.startMs`), returns the entering segment.
     * - At or after the final segment's [ChordSegment.endMs], clamps to the last segment index.
     */
    fun activeIndexAt(positionMs: Long): Int {
        if (segments.isEmpty()) return -1
        if (positionMs <= segments.first().startMs) return 0
        if (positionMs >= segments.last().endMs) return segments.lastIndex

        var low = 0
        var high = segments.lastIndex
        while (low <= high) {
            val mid = (low + high) ushr 1
            val seg = segments[mid]
            when {
                positionMs < seg.startMs -> high = mid - 1
                positionMs >= seg.endMs -> low = mid + 1
                else -> return mid
            }
        }
        return low.coerceIn(0, segments.lastIndex)
    }

    fun activeSegmentAt(positionMs: Long): ChordSegment? {
        val index = activeIndexAt(positionMs)
        return segments.getOrNull(index)
    }

    /** Returns up to [count] upcoming segments immediately following [activeIndex]. */
    fun upcomingAfter(activeIndex: Int, count: Int = 2): List<ChordSegment> {
        if (segments.isEmpty() || count <= 0) return emptyList()
        val start = (activeIndex + 1).coerceAtLeast(0)
        if (start > segments.lastIndex) return emptyList()
        return segments.subList(start, minOf(segments.size, start + count))
    }

    /** Distinct short chord preview ribbon (e.g. `Am · F · C · G`) for collapsed cards and sheets. */
    fun previewRibbon(maxCount: Int = 4, preferFlats: Boolean = false): List<ChordSymbol> {
        if (segments.isEmpty() || maxCount <= 0) return emptyList()
        val unique = ArrayList<ChordSymbol>(maxCount)
        for (segment in segments) {
            if (unique.lastOrNull() != segment.chord && segment.chord !in unique) {
                unique.add(segment.chord)
                if (unique.size >= maxCount) break
            }
        }
        return unique
    }
}

/** Why a source cannot be analyzed for Play Along chords. */
enum class UnsupportedSourceReason {
    LIVE_RADIO,
    SPOKEN_WORD,
    SHARED_URL,
}

/** Structured failure categories for Play Along chord analysis so UI renders localized copy. */
enum class ChordAnalysisFailureReason {
    DURATION_EXCEEDED,
    OFFLINE_OR_NETWORK,
    STREAM_TOO_LARGE,
    TIMED_OUT,
    NO_CHORDS_DETECTED,
    GENERIC,
}

/**
 * Honest lifecycle states for Play Along chord analysis (no invented percentage progress).
 */
sealed interface ChordAnalysisState {
    data object Idle : ChordAnalysisState
    data class Preparing(val sourceName: String? = null) : ChordAnalysisState
    data class Analyzing(val sourceName: String? = null) : ChordAnalysisState
    data class Ready(val timeline: ChordTimeline) : ChordAnalysisState
    data class UnsupportedSource(
        val reason: UnsupportedSourceReason,
        val detail: String? = null,
    ) : ChordAnalysisState
    data class UnsupportedFormat(
        val fileName: String? = null,
        val mimeType: String? = null,
    ) : ChordAnalysisState
    data class Failed(
        val message: String? = null,
        val reason: ChordAnalysisFailureReason? = null,
    ) : ChordAnalysisState
}

/**
 * Pluggable source of [ChordTimeline]s for Play Along (ADR-0002).
 *
 * Phase 1 (`ud`) binds [PreviewChordTimelineSource]; Phase 2 swaps in on-device C++ / ONNX
 * chord recognition behind this exact contract without UI rewrites.
 */
interface ChordTimelineSource {
    fun stateFor(trackId: String): StateFlow<ChordAnalysisState>
    fun requestAnalysis(song: Song, durationMs: Long)
    fun retry(song: Song, durationMs: Long)
    fun setDebugStateOverride(trackId: String, state: ChordAnalysisState?)
    fun clearDebugStateOverride(trackId: String) = setDebugStateOverride(trackId, null)
}

/**
 * Honest preview [ChordTimelineSource] shipped on `ud` ahead of Phase 2 on-device detection.
 *
 * Tracks always start in [ChordAnalysisState.Idle]. Explicitly requesting analysis progresses
 * through [ChordAnalysisState.Preparing] -> [ChordAnalysisState.Analyzing] -> [ChordAnalysisState.Ready]
 * with `isPreview = true` and a duration-scaled musical progression synced strictly to real playback.
 */
class PreviewChordTimelineSource(
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val preparingDelayMs: Long = 450L,
    private val analyzingDelayMs: Long = 850L,
) : ChordTimelineSource {

    private val lock = Any()
    private val flows = HashMap<String, MutableStateFlow<ChordAnalysisState>>()
    private val jobs = HashMap<String, Job>()
    private val debugOverrides = HashMap<String, ChordAnalysisState>()

    override fun stateFor(trackId: String): StateFlow<ChordAnalysisState> = synchronized(lock) {
        flows.getOrPut(trackId) {
            MutableStateFlow(debugOverrides[trackId] ?: ChordAnalysisState.Idle)
        }.asStateFlow()
    }

    override fun requestAnalysis(song: Song, durationMs: Long) {
        val trackId = song.videoId
        synchronized(lock) {
            if (debugOverrides.containsKey(trackId)) return
            val flow = flows.getOrPut(trackId) { MutableStateFlow(ChordAnalysisState.Idle) }
            if (flow.value is ChordAnalysisState.Preparing ||
                flow.value is ChordAnalysisState.Analyzing ||
                flow.value is ChordAnalysisState.Ready
            ) {
                return
            }
            startAnalysisLocked(song, durationMs, flow)
        }
    }

    override fun retry(song: Song, durationMs: Long) {
        val trackId = song.videoId
        synchronized(lock) {
            debugOverrides.remove(trackId)
            val flow = flows.getOrPut(trackId) { MutableStateFlow(ChordAnalysisState.Idle) }
            jobs.remove(trackId)?.cancel()
            startAnalysisLocked(song, durationMs, flow)
        }
    }

    override fun setDebugStateOverride(trackId: String, state: ChordAnalysisState?) {
        synchronized(lock) {
            jobs.remove(trackId)?.cancel()
            val flow = flows.getOrPut(trackId) { MutableStateFlow(ChordAnalysisState.Idle) }
            if (state == null) {
                debugOverrides.remove(trackId)
                flow.value = ChordAnalysisState.Idle
            } else {
                debugOverrides[trackId] = state
                flow.value = state
            }
        }
    }

    /** Seeds a ready preview timeline directly (used by Android Audio Import handoff). */
    fun seedPreviewReady(song: Song, durationMs: Long): ChordTimeline {
        val timeline = buildSampleTimeline(song.videoId, durationMs)
        synchronized(lock) {
            jobs.remove(song.videoId)?.cancel()
            debugOverrides.remove(song.videoId)
            val flow = flows.getOrPut(song.videoId) { MutableStateFlow(ChordAnalysisState.Idle) }
            flow.value = ChordAnalysisState.Ready(timeline)
        }
        return timeline
    }

    private fun startAnalysisLocked(
        song: Song,
        durationMs: Long,
        flow: MutableStateFlow<ChordAnalysisState>,
    ) {
        val trackId = song.videoId
        if (song.isLive) {
            flow.value = ChordAnalysisState.UnsupportedSource(UnsupportedSourceReason.LIVE_RADIO)
            return
        }
        if (song.isSpokenWord) {
            flow.value = ChordAnalysisState.UnsupportedSource(UnsupportedSourceReason.SPOKEN_WORD)
            return
        }
        jobs[trackId] = scope.launch {
            flow.value = ChordAnalysisState.Preparing(sourceName = song.title)
            if (preparingDelayMs > 0L) delay(preparingDelayMs)
            flow.value = ChordAnalysisState.Analyzing(sourceName = song.title)
            if (analyzingDelayMs > 0L) delay(analyzingDelayMs)
            val timeline = buildSampleTimeline(trackId = trackId, durationMs = durationMs)
            flow.value = ChordAnalysisState.Ready(timeline)
        }
    }

    companion object {
        private data class ProgressionTemplate(
            val keyLabel: String,
            val bpm: Int,
            val chords: List<ChordSymbol>,
            val barWeights: List<Int>,
        )

        private val TEMPLATES = listOf(
            ProgressionTemplate(
                keyLabel = "A minor",
                bpm = 96,
                chords = listOf(
                    ChordSymbol(PitchClass.A, ChordQuality.MINOR),
                    ChordSymbol(PitchClass.F, ChordQuality.MAJOR),
                    ChordSymbol(PitchClass.C, ChordQuality.MAJOR),
                    ChordSymbol(PitchClass.G, ChordQuality.MAJOR),
                ),
                barWeights = listOf(2, 2, 2, 2),
            ),
            ProgressionTemplate(
                keyLabel = "E minor",
                bpm = 104,
                chords = listOf(
                    ChordSymbol(PitchClass.E, ChordQuality.MINOR),
                    ChordSymbol(PitchClass.C, ChordQuality.MAJOR),
                    ChordSymbol(PitchClass.G, ChordQuality.MAJOR),
                    ChordSymbol(PitchClass.D, ChordQuality.MAJOR),
                ),
                barWeights = listOf(2, 2, 2, 2),
            ),
            ProgressionTemplate(
                keyLabel = "G major",
                bpm = 92,
                chords = listOf(
                    ChordSymbol(PitchClass.G, ChordQuality.MAJOR),
                    ChordSymbol(PitchClass.D, ChordQuality.MAJOR),
                    ChordSymbol(PitchClass.E, ChordQuality.MINOR_SEVENTH),
                    ChordSymbol(PitchClass.C, ChordQuality.ADD9),
                ),
                barWeights = listOf(2, 1, 2, 3),
            ),
        )

        /**
         * Builds a deterministic, duration-scaled sample progression marked `isPreview = true`
         * so playback sync, seeking, transpose, capo, and fretboard transitions behave authentically.
         */
        fun buildSampleTimeline(trackId: String, durationMs: Long): ChordTimeline {
            val safeDuration = max(durationMs, 180_000L)
            val template = TEMPLATES[abs(trackId.hashCode()) % TEMPLATES.size]
            val beatMs = (60_000.0 / template.bpm).toLong()
            val barMs = beatMs * 4L

            val segments = ArrayList<ChordSegment>()
            var cursor = 0L
            var index = 0
            while (cursor < safeDuration) {
                val step = index % template.chords.size
                val chord = template.chords[step]
                val segLen = barMs * template.barWeights[step]
                val end = minOf(safeDuration, cursor + segLen)
                segments.add(
                    ChordSegment(
                        id = "${trackId}_$index",
                        chord = chord,
                        startMs = cursor,
                        endMs = end,
                    ),
                )
                cursor = end
                index++
            }
            return ChordTimeline(
                trackId = trackId,
                keyLabel = template.keyLabel,
                bpm = template.bpm,
                segments = segments,
                isPreview = true,
            )
        }
    }
}
