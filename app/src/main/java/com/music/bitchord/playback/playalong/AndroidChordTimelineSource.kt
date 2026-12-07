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

import android.content.Context
import android.os.Process
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.isSpokenWord
import com.music.bitchord.data.playalong.ChordAnalysisFailureReason
import com.music.bitchord.data.playalong.ChordAnalysisState
import com.music.bitchord.data.playalong.ChordTimeline
import com.music.bitchord.data.playalong.ChordTimelineSource
import com.music.bitchord.data.playalong.ChordTimelineStore
import com.music.bitchord.data.playalong.OnnxChordAnalyzer
import com.music.bitchord.data.playalong.UnsupportedSourceReason
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.playback.smart.AnalysisStore
import com.music.bitchord.playback.smart.TrackAnalysis
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.coroutineContext

/**
 * Android on-device DSP [ChordTimelineSource] backed by [PlayAlongSourceResolver],
 * [PlayAlongAudioDecoder], [com.music.bitchord.data.playalong.NativeChordAnalyzer], and
 * [ChordTimelineStore].
 *
 * Unanalyzed tracks stay strictly [ChordAnalysisState.Idle] until explicit user action; cached
 * tracks auto-load from disk on [stateFor]; active analyses execute sequentially on a single
 * dedicated background-priority worker with cooperative cancellation on track switch or retry.
 */
class AndroidChordTimelineSource(
    private val store: ChordTimelineStore,
    private val resolveSource: suspend (song: Song, durationMs: Long) -> PlayAlongSourceOutcome,
    private val analyzeSource: suspend (
        trackId: String,
        source: PlayAlongAudioSource,
        suppliedBeatsSec: DoubleArray?,
        isCancelled: () -> Boolean,
        watchdogTimeoutMs: Long,
    ) -> Pair<PlayAlongDecodeOutcome, ChordTimeline?>,
    private val lookupBeatsSec: (trackId: String) -> DoubleArray? = { null },
    workerDispatcher: CoroutineDispatcher = createBackgroundWorkerDispatcher(),
    private val watchdogTimeoutMs: Long = PlayAlongAudioDecoder.WATCHDOG_TIMEOUT_MS,
) : ChordTimelineSource {

    constructor(context: Context) : this(
        store = ChordTimelineStore(directoryOf = { context.applicationContext.filesDir }),
        resolveSource = PlayAlongSourceResolver(context.applicationContext).let { resolver ->
            { song, durationMs -> resolver.resolve(song, durationMs) }
        },
        analyzeSource = createStageAwareAnalyzer(context.applicationContext),
        lookupBeatsSec = AnalysisStore { context.applicationContext.filesDir }.let { analysisStore ->
            { trackId -> extractBeatsSec(analysisStore.load(trackId)) }
        },
        workerDispatcher = createBackgroundWorkerDispatcher(),
        watchdogTimeoutMs = PlayAlongAudioDecoder.WATCHDOG_TIMEOUT_MS,
    )

    private val workerScope = CoroutineScope(SupervisorJob() + workerDispatcher)
    private val lock = Any()
    private val flows = HashMap<String, MutableStateFlow<ChordAnalysisState>>()
    private val debugOverrides = HashMap<String, ChordAnalysisState>()

    private var activeTrackId: String? = null
    private var activeJob: Job? = null
    private var activeCancelFlag: AtomicBoolean? = null
    private var activeGeneration: Long = 0L

    override fun stateFor(trackId: String): StateFlow<ChordAnalysisState> = synchronized(lock) {
        getOrCreateFlowLocked(trackId).asStateFlow()
    }

    override fun requestAnalysis(song: Song, durationMs: Long) {
        val trackId = song.videoId
        synchronized(lock) {
            if (debugOverrides.containsKey(trackId)) return
            val flow = getOrCreateFlowLocked(trackId)
            when (flow.value) {
                is ChordAnalysisState.Preparing,
                is ChordAnalysisState.Analyzing,
                is ChordAnalysisState.Ready,
                -> return
                else -> Unit
            }
            startAnalysisLocked(song, durationMs, flow)
        }
    }

    override fun retry(song: Song, durationMs: Long) {
        val trackId = song.videoId
        synchronized(lock) {
            debugOverrides.remove(trackId)
            val flow = getOrCreateFlowLocked(trackId)
            startAnalysisLocked(song, durationMs, flow)
        }
    }

    override fun setDebugStateOverride(trackId: String, state: ChordAnalysisState?) {
        synchronized(lock) {
            if (activeTrackId == trackId) {
                cancelActiveJobLocked(restorePreviousState = false)
            }
            val flow = getOrCreateFlowLocked(trackId)
            if (state == null) {
                debugOverrides.remove(trackId)
                flow.value = loadCachedReady(trackId) ?: ChordAnalysisState.Idle
            } else {
                debugOverrides[trackId] = state
                flow.value = state
            }
        }
    }

    /** Cancels an active analysis if [trackId] is currently running (e.g., on Audio Import dismiss). */
    fun cancelAnalysis(trackId: String) {
        synchronized(lock) {
            if (activeTrackId == trackId) {
                cancelActiveJobLocked(restorePreviousState = true)
            }
        }
    }

    private fun getOrCreateFlowLocked(trackId: String): MutableStateFlow<ChordAnalysisState> =
        flows.getOrPut(trackId) {
            MutableStateFlow(debugOverrides[trackId] ?: loadCachedReady(trackId) ?: ChordAnalysisState.Idle)
        }

    private fun loadCachedReady(trackId: String): ChordAnalysisState.Ready? =
        store.load(trackId)
            ?.takeIf { !it.isPreview && it.segments.isNotEmpty() }
            ?.let { ChordAnalysisState.Ready(it) }

    private fun cancelActiveJobLocked(restorePreviousState: Boolean) {
        val prevTrackId = activeTrackId
        activeCancelFlag?.set(true)
        activeJob?.cancel()
        activeJob = null
        activeCancelFlag = null
        activeTrackId = null
        activeGeneration++
        if (restorePreviousState && prevTrackId != null && !debugOverrides.containsKey(prevTrackId)) {
            val prevFlow = flows[prevTrackId]
            if (prevFlow != null && (prevFlow.value is ChordAnalysisState.Preparing || prevFlow.value is ChordAnalysisState.Analyzing)) {
                prevFlow.value = loadCachedReady(prevTrackId) ?: ChordAnalysisState.Idle
            }
        }
    }

    private fun startAnalysisLocked(
        song: Song,
        durationMs: Long,
        flow: MutableStateFlow<ChordAnalysisState>,
    ) {
        val trackId = song.videoId
        if (song.isLive) {
            if (activeTrackId == trackId) cancelActiveJobLocked(restorePreviousState = false)
            flow.value = ChordAnalysisState.UnsupportedSource(UnsupportedSourceReason.LIVE_RADIO)
            return
        }
        if (song.isSpokenWord) {
            if (activeTrackId == trackId) cancelActiveJobLocked(restorePreviousState = false)
            flow.value = ChordAnalysisState.UnsupportedSource(UnsupportedSourceReason.SPOKEN_WORD)
            return
        }

        cancelActiveJobLocked(restorePreviousState = true)

        val generation = ++activeGeneration
        val cancelFlag = AtomicBoolean(false)
        activeTrackId = trackId
        activeCancelFlag = cancelFlag
        flow.value = ChordAnalysisState.Preparing(sourceName = song.title)

        val job = workerScope.launch(start = CoroutineStart.LAZY) {
            suspend fun isCurrent(): Boolean =
                !cancelFlag.get() &&
                    coroutineContext.isActive &&
                    synchronized(lock) { activeGeneration == generation && !debugOverrides.containsKey(trackId) }

            fun emitIfCurrent(state: ChordAnalysisState) {
                synchronized(lock) {
                    if (!cancelFlag.get() && activeGeneration == generation && !debugOverrides.containsKey(trackId)) {
                        flow.value = state
                    }
                }
            }

            try {
                val sourceOutcome = try {
                    resolveSource(song, durationMs)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    PlayAlongSourceOutcome.Failed(
                        reason = PlayAlongFailureReason.SOURCE_UNREADABLE,
                        message = t.localizedMessage ?: SOURCE_UNREADABLE_MESSAGE,
                    )
                }

                if (!isCurrent()) {
                    if (sourceOutcome is PlayAlongSourceOutcome.Resolved) {
                        runCatching { sourceOutcome.source.close() }
                    }
                    return@launch
                }

                when (sourceOutcome) {
                    is PlayAlongSourceOutcome.UnsupportedSource -> {
                        emitIfCurrent(
                            ChordAnalysisState.UnsupportedSource(
                                reason = sourceOutcome.reason,
                                detail = sourceOutcome.detail,
                            ),
                        )
                    }

                    is PlayAlongSourceOutcome.UnsupportedFormat -> {
                        emitIfCurrent(
                            ChordAnalysisState.UnsupportedFormat(
                                fileName = sourceOutcome.fileName ?: song.title,
                                mimeType = sourceOutcome.mimeType,
                            ),
                        )
                    }

                    is PlayAlongSourceOutcome.Failed -> {
                        val failureReason = when (sourceOutcome.reason) {
                            PlayAlongFailureReason.DURATION_EXCEEDED -> ChordAnalysisFailureReason.DURATION_EXCEEDED
                            PlayAlongFailureReason.NETWORK_ERROR -> ChordAnalysisFailureReason.OFFLINE_OR_NETWORK
                            PlayAlongFailureReason.STREAM_TOO_LARGE -> ChordAnalysisFailureReason.STREAM_TOO_LARGE
                            PlayAlongFailureReason.TIMED_OUT -> ChordAnalysisFailureReason.TIMED_OUT
                            PlayAlongFailureReason.SOURCE_UNREADABLE,
                            PlayAlongFailureReason.DECODE_FAILED,
                            PlayAlongFailureReason.NATIVE_UNAVAILABLE,
                            -> ChordAnalysisFailureReason.GENERIC
                        }
                        emitIfCurrent(
                            ChordAnalysisState.Failed(
                                message = sourceOutcome.message,
                                reason = failureReason,
                            ),
                        )
                    }

                    is PlayAlongSourceOutcome.Resolved -> {
                        sourceOutcome.source.use { resolvedSource ->
                            emitIfCurrent(ChordAnalysisState.Analyzing(sourceName = song.title))
                            val suppliedBeats = runCatching { lookupBeatsSec(trackId) }.getOrNull()
                            val (decodeOutcome, parsedTimeline) = analyzeSource(
                                trackId,
                                resolvedSource,
                                suppliedBeats,
                                { cancelFlag.get() || synchronized(lock) { activeGeneration != generation } },
                                watchdogTimeoutMs,
                            )
                            if (!isCurrent()) return@use

                            when (decodeOutcome) {
                                is PlayAlongDecodeOutcome.Cancelled -> Unit
                                is PlayAlongDecodeOutcome.UnsupportedFormat -> {
                                    emitIfCurrent(
                                        ChordAnalysisState.UnsupportedFormat(
                                            fileName = song.title,
                                            mimeType = decodeOutcome.mimeType,
                                        ),
                                    )
                                }

                                is PlayAlongDecodeOutcome.DurationExceeded -> {
                                    emitIfCurrent(
                                        ChordAnalysisState.Failed(
                                            message = DURATION_EXCEEDED_MESSAGE,
                                            reason = ChordAnalysisFailureReason.DURATION_EXCEEDED,
                                        ),
                                    )
                                }

                                is PlayAlongDecodeOutcome.TimedOut -> {
                                    emitIfCurrent(
                                        ChordAnalysisState.Failed(
                                            message = TIMED_OUT_MESSAGE,
                                            reason = ChordAnalysisFailureReason.TIMED_OUT,
                                        ),
                                    )
                                }

                                is PlayAlongDecodeOutcome.Failed -> {
                                    emitIfCurrent(
                                        ChordAnalysisState.Failed(
                                            message = decodeOutcome.message,
                                            reason = ChordAnalysisFailureReason.GENERIC,
                                        ),
                                    )
                                }

                                is PlayAlongDecodeOutcome.Completed -> {
                                    val realTimeline = parsedTimeline
                                        ?.takeIf { it.segments.isNotEmpty() }
                                        ?.let { timeline -> if (timeline.isPreview) timeline.copy(isPreview = false) else timeline }
                                    if (realTimeline == null) {
                                        emitIfCurrent(
                                            ChordAnalysisState.Failed(
                                                message = NO_CHORDS_DETECTED_MESSAGE,
                                                reason = ChordAnalysisFailureReason.NO_CHORDS_DETECTED,
                                            ),
                                        )
                                    } else {
                                        store.save(trackId, realTimeline)
                                        emitIfCurrent(ChordAnalysisState.Ready(realTimeline))
                                    }
                                }
                            }
                        }
                    }
                }
            } finally {
                synchronized(lock) {
                    if (activeGeneration == generation) {
                        activeJob = null
                        activeTrackId = null
                        activeCancelFlag = null
                        if (cancelFlag.get() && !debugOverrides.containsKey(trackId)) {
                            if (flow.value is ChordAnalysisState.Preparing || flow.value is ChordAnalysisState.Analyzing) {
                                flow.value = loadCachedReady(trackId) ?: ChordAnalysisState.Idle
                            }
                        }
                    }
                }
            }
        }
        activeJob = job
        job.start()
    }

    companion object {
        internal const val DURATION_EXCEEDED_MESSAGE =
            "Tracks longer than 15 minutes can't be analyzed on-device."
        internal const val TIMED_OUT_MESSAGE =
            "Chord analysis timed out. Please retry."
        internal const val SOURCE_UNREADABLE_MESSAGE =
            "Couldn't read audio for chord analysis."
        internal const val NO_CHORDS_DETECTED_MESSAGE =
            "No clear guitar chords were detected in this audio."

        private const val MIN_BEAT_CONFIDENCE = 0.35
        private const val MIN_BEAT_INTERVAL_SEC = 0.25
        private const val MAX_BEAT_INTERVAL_SEC = 2.0

        private fun createStageAwareAnalyzer(
            appContext: Context,
        ): suspend (
            trackId: String,
            source: PlayAlongAudioSource,
            suppliedBeatsSec: DoubleArray?,
            isCancelled: () -> Boolean,
            watchdogTimeoutMs: Long,
        ) -> Pair<PlayAlongDecodeOutcome, ChordTimeline?> {
            val onnxAnalyzer = OnnxChordAnalyzer(
                modelPath = { ChordModelManager.resolvedVerifiedModelPath(appContext) },
            )
            return { trackId, source, beats, isCancelled, timeoutMs ->
                val useNeural = AppSettings.playAlongNeuralModelEnabled.value &&
                    ChordModelManager.resolvedVerifiedModelPath(appContext) != null
                PlayAlongAudioDecoder.analyzeSourceWithOptionalNeural(
                    trackId = trackId,
                    source = source,
                    suppliedBeatsSec = beats,
                    useStageB = useNeural,
                    onnxAnalyzer = onnxAnalyzer,
                    isCancelled = isCancelled,
                    watchdogTimeoutMs = timeoutMs,
                )
            }
        }

        private fun createBackgroundWorkerDispatcher(): CoroutineDispatcher {
            val executor = Executors.newSingleThreadExecutor { runnable ->
                Thread(
                    {
                        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) }
                        runnable.run()
                    },
                    "playalong-chord-worker",
                ).apply {
                    isDaemon = true
                }
            }
            return executor.asCoroutineDispatcher()
        }

        /**
         * Derives a full-track beat-timestamp array in seconds from [AnalysisStore] metadata when
         * beat tracking succeeded with usable confidence; returns `null` otherwise so native DSP
         * falls back to its own onset/beat grid.
         */
        internal fun extractBeatsSec(analysis: TrackAnalysis?): DoubleArray? {
            if (analysis == null || !analysis.isUsable) return null
            if (!analysis.beatConfidence.isFinite() || analysis.beatConfidence < MIN_BEAT_CONFIDENCE) return null

            val interval = analysis.beatInterval
                .takeIf { it.isFinite() && it in MIN_BEAT_INTERVAL_SEC..MAX_BEAT_INTERVAL_SEC }
                ?: (60.0 / analysis.bpm)
                    .takeIf { analysis.bpm.isFinite() && analysis.bpm > 0.0 && it in MIN_BEAT_INTERVAL_SEC..MAX_BEAT_INTERVAL_SEC }
                ?: return null

            val totalSec = analysis.duration.takeIf { it.isFinite() && it > interval } ?: return null
            val anchor = analysis.firstBeat
                .takeIf { it.isFinite() && it >= 0.0 && it < totalSec }
                ?: analysis.downbeats.firstOrNull { it.isFinite() && it >= 0.0 && it < totalSec }
                ?: 0.0

            var start = anchor
            while (start - interval >= 0.0) {
                start -= interval
            }

            val estimatedCount = ((totalSec - start) / interval).toInt().coerceAtLeast(2) + 2
            val beats = ArrayList<Double>(estimatedCount)
            var t = start
            while (t <= totalSec + 1e-6) {
                beats.add(t)
                t += interval
            }
            return if (beats.size >= 2) beats.toDoubleArray() else null
        }
    }
}
