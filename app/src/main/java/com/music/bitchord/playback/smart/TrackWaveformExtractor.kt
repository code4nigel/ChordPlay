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
package com.music.bitchord.playback.smart

import android.content.Context
import android.media.MediaDataSource
import android.net.Uri
import android.os.Process
import androidx.media3.common.util.UnstableApi
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.PlayerWaveStyle
import com.music.bitchord.data.settings.TrackAudioWaveform
import com.music.bitchord.playback.AudioCache
import java.io.File
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.pow

/**
 * Produces normalized 96-bin whole-track audio amplitude bars ([TrackAudioWaveform])
 * for [PlayerWaveStyle.AUDIO_GRAPH].
 *
 * Lookup order before decoding:
 * 1. In-memory LRU cache ([memoryCache])
 * 2. Compact binary disk cache ([WaveformDiskCache])
 * 3. In-memory or persisted [TrackAnalyzer] [WaveformPeaks]
 * 4. Fast sparse-seek MediaCodec extraction ([AudioDecoder.decodeWaveformBinsFast]) using a
 *    direct [android.os.ParcelFileDescriptor] for local files (with sequential fallback)
 */
@UnstableApi
internal class TrackWaveformExtractor(
    private val context: Context,
    private val cache: AudioCache,
    private val analyzer: TrackAnalyzer,
) {
    private val resolver by lazy { context.contentResolver }
    private val diskCache = WaveformDiskCache(directoryOf = { File(context.filesDir, WaveformDiskCache.DIRECTORY) })
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "chordplay-wave-extractor").apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY
        }
    }

    private val memoryCache: MutableMap<String, TrackAudioWaveform> = Collections.synchronizedMap(
        object : LinkedHashMap<String, TrackAudioWaveform>(32, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, TrackAudioWaveform>?): Boolean =
                size > MAX_CACHED_WAVEFORMS
        },
    )
    private val lastAttemptedPrefix = ConcurrentHashMap<String, Long>()
    private val inFlightKeys = ConcurrentHashMap.newKeySet<String>()
    private val pendingActiveCount = AtomicInteger(0)

    @Volatile
    private var activeTrackId: String? = null

    fun setActiveTrack(trackId: String?, uri: Uri?, durationMs: Long) {
        activeTrackId = trackId
        if (trackId.isNullOrBlank()) {
            AppSettings.activeTrackWaveform.value = null
            AppSettings.liveAudioLevel.value = 0f
            return
        }

        val cached = memoryCache[trackId]
        if (cached != null) {
            AppSettings.activeTrackWaveform.value = cached
            if (cached.measuredFraction >= COMPLETE_THRESHOLD) return
        } else {
            AppSettings.activeTrackWaveform.value = null
        }

        if (AppSettings.playerWaveStyle.value != PlayerWaveStyle.AUDIO_GRAPH) return
        request(trackId, uri, durationMs)
    }

    fun request(trackId: String, uri: Uri?, durationMs: Long) {
        submit(trackId = trackId, uri = uri, durationMs = durationMs, isPrefetch = false)
    }

    /**
     * Warms [memoryCache] and [diskCache] for an upcoming queued track without interrupting
     * active-track extraction or mutating [AppSettings.activeTrackWaveform] unless it becomes current.
     */
    fun prefetch(trackId: String, uri: Uri?, durationMs: Long) {
        submit(trackId = trackId, uri = uri, durationMs = durationMs, isPrefetch = true)
    }

    private fun submit(trackId: String, uri: Uri?, durationMs: Long, isPrefetch: Boolean) {
        if (trackId.isBlank() || uri == null) return
        if (AppSettings.playerWaveStyle.value != PlayerWaveStyle.AUDIO_GRAPH) return

        val existingComplete = memoryCache[trackId]?.takeIf { it.measuredFraction >= COMPLETE_THRESHOLD }
        if (existingComplete != null) {
            if (activeTrackId == trackId) AppSettings.activeTrackWaveform.value = existingComplete
            return
        }

        val existingAnalysis = analyzer.analysisFor(trackId)
        val durationSec = when {
            durationMs > 0L -> durationMs / 1000.0
            existingAnalysis.duration > 0.0 -> existingAnalysis.duration
            else -> 0.0
        }

        val analyzerWave = existingAnalysis.waveform
        if (analyzerWave != null) {
            val effectiveDur = if (durationSec > 0.0) durationSec else analyzerWave.end
            if (effectiveDur > 0.0) {
                val fromAnalyzer = resamplePeaks(trackId, analyzerWave, effectiveDur)
                if (fromAnalyzer != null) {
                    val isComplete = fromAnalyzer.measuredFraction >= ANALYZER_COMPLETE_THRESHOLD
                    val normalizedWave = if (isComplete) {
                        TrackAudioWaveform(trackId = trackId, bars = fromAnalyzer.bars, measuredFraction = 1f)
                    } else {
                        fromAnalyzer
                    }
                    storeInMemory(trackId, normalizedWave)
                    if (activeTrackId == trackId) {
                        AppSettings.activeTrackWaveform.value = memoryCache[trackId]
                    }
                    if (isComplete) {
                        executor.execute {
                            Process.setThreadPriority(Process.THREAD_PRIORITY_LESS_FAVORABLE)
                            diskCache.put(diskKeyFor(trackId, uri), normalizedWave.bars)
                        }
                        return
                    }
                }
            }
        }

        // Skip redundant re-decodes while a partial stream hasn't accumulated meaningful new bytes.
        val isLocal = LocalAudioSource.isLocal(uri)
        val currentPrefix = if (isLocal) {
            Long.MAX_VALUE
        } else {
            val best = bestAvailableRendition(uri) ?: return
            if (isPrefetch && !best.isComplete) return
            if (best.isComplete) Long.MAX_VALUE else best.cachedPrefix
        }
        val prevAttempt = lastAttemptedPrefix[trackId]
        if (prevAttempt != null && currentPrefix != Long.MAX_VALUE && currentPrefix < prevAttempt + PARTIAL_RETRY_STEP_BYTES) {
            return
        }

        val jobKey = "$trackId:$currentPrefix"
        if (!inFlightKeys.add(jobKey)) return

        if (!isPrefetch) pendingActiveCount.incrementAndGet()
        executor.execute {
            Process.setThreadPriority(
                if (isPrefetch) Process.THREAD_PRIORITY_LESS_FAVORABLE else Process.THREAD_PRIORITY_DEFAULT,
            )
            try {
                if (isPrefetch) {
                    if (pendingActiveCount.get() > 0 && activeTrackId != trackId) return@execute
                } else {
                    if (activeTrackId != trackId) return@execute
                }
                extractInternal(trackId, uri, durationSec, isPrefetch)
            } finally {
                if (!isPrefetch) pendingActiveCount.decrementAndGet()
                inFlightKeys.remove(jobKey)
            }
        }
    }

    private fun bestAvailableRendition(uri: Uri): AudioCache.Rendition? {
        val renditions = cache.renditionsOf(uri).filter { it.cachedPrefix > 0L }
        val complete = renditions.firstOrNull { it.isComplete }
        if (complete != null) return complete
        val partial = renditions.maxByOrNull { it.cachedPrefix } ?: return null
        return partial.takeIf { it.cachedPrefix >= MIN_PARTIAL_BYTES }
    }

    private fun extractInternal(trackId: String, uri: Uri, durationHintSec: Double, isPrefetch: Boolean) {
        val shouldAbort: () -> Boolean = {
            if (isPrefetch) {
                pendingActiveCount.get() > 0 && activeTrackId != trackId
            } else {
                activeTrackId != trackId
            }
        }
        if (shouldAbort()) return

        // 1. Check in-memory cache again in case another job just finished it.
        memoryCache[trackId]?.takeIf { it.measuredFraction >= COMPLETE_THRESHOLD }?.let { cached ->
            if (activeTrackId == trackId) AppSettings.activeTrackWaveform.value = cached
            return
        }

        // 2. Check compact binary disk cache.
        val diskKey = diskKeyFor(trackId, uri)
        diskCache.get(diskKey)?.let { persistedBars ->
            val wave = TrackAudioWaveform(trackId = trackId, bars = persistedBars, measuredFraction = 1f)
            memoryCache[trackId] = wave
            if (activeTrackId == trackId) {
                AppSettings.activeTrackWaveform.value = wave
            }
            return
        }

        // 3. Reuse persisted TrackAnalyzer peaks from disk before starting a new decode.
        val storedAnalysis = analyzer.loadPersistedAnalysis(trackId)
        val storedWave = storedAnalysis?.waveform
        if (storedWave != null) {
            val effectiveDur = when {
                durationHintSec > 0.0 -> durationHintSec
                storedAnalysis.duration > 0.0 -> storedAnalysis.duration
                else -> storedWave.end
            }
            if (effectiveDur > 0.0) {
                val fromAnalyzer = resamplePeaks(trackId, storedWave, effectiveDur)
                if (fromAnalyzer != null && fromAnalyzer.measuredFraction >= ANALYZER_COMPLETE_THRESHOLD) {
                    val complete = TrackAudioWaveform(
                        trackId = trackId,
                        bars = fromAnalyzer.bars,
                        measuredFraction = 1f,
                    )
                    memoryCache[trackId] = complete
                    diskCache.put(diskKey, complete.bars)
                    if (activeTrackId == trackId) {
                        AppSettings.activeTrackWaveform.value = complete
                    }
                    return
                }
            }
        }

        if (shouldAbort()) return

        // 4. Fast sparse-seek decode (direct ParcelFileDescriptor for local files).
        val local = LocalAudioSource.isLocal(uri)
        val completeContainer: Boolean
        val scan: AudioDecoder.WaveformBinResult?

        if (local) {
            completeContainer = true
            val directScan = LocalAudioSource.openDescriptor(resolver, uri)?.use { opened ->
                AudioDecoder.decodeWaveformBinsFast(
                    fileDescriptor = opened.descriptor.fileDescriptor,
                    binCount = BAR_COUNT,
                    durationHintSeconds = durationHintSec,
                    abort = shouldAbort,
                )
            }
            scan = if (directScan != null || shouldAbort()) {
                directScan
            } else {
                LocalAudioSource.open(resolver, uri)?.use { source ->
                    AudioDecoder.decodeWaveformBinsFast(
                        source = source,
                        binCount = BAR_COUNT,
                        durationHintSeconds = durationHintSec,
                        abort = shouldAbort,
                    )
                }
            }
            if (!shouldAbort()) {
                lastAttemptedPrefix[trackId] = Long.MAX_VALUE
            }
        } else {
            val chosen = bestAvailableRendition(uri) ?: return
            if (isPrefetch && !chosen.isComplete) return
            completeContainer = chosen.isComplete
            scan = cache.renditionDataSource(uri, chosen)?.use { source ->
                AudioDecoder.decodeWaveformBinsFast(
                    source = source,
                    binCount = BAR_COUNT,
                    durationHintSeconds = durationHintSec,
                    abort = shouldAbort,
                )
            }
            if (!shouldAbort()) {
                lastAttemptedPrefix[trackId] = if (chosen.isComplete) Long.MAX_VALUE else chosen.cachedPrefix
            }
        }

        if (scan == null || shouldAbort()) return

        val enoughSamples = if (scan.isSparseSampled) {
            scan.hasData.count { it } >= (BAR_COUNT * 0.75f).toInt()
        } else {
            scan.decodedSeconds >= minOf(MIN_DECODED_SECONDS, scan.effectiveDurationSeconds * 0.5)
        }
        if (!enoughSamples) return

        val normalized = normalizeBars(scan.bins, scan.hasData) ?: return
        val fullCoverage = scan.reachedEos && (
            scan.isSparseSampled || scan.decodedSeconds >= scan.effectiveDurationSeconds * 0.92
            )
        val measuredFraction = if (completeContainer && fullCoverage) {
            1f
        } else {
            ((scan.actualStartSeconds + scan.decodedSeconds) / scan.effectiveDurationSeconds)
                .toFloat()
                .coerceIn(0.05f, 1f)
        }

        val wave = TrackAudioWaveform(
            trackId = trackId,
            bars = normalized,
            measuredFraction = measuredFraction,
        )
        storeInMemory(trackId, wave)
        if (measuredFraction >= COMPLETE_THRESHOLD) {
            diskCache.put(diskKey, normalized)
        }
        if (activeTrackId == trackId) {
            AppSettings.activeTrackWaveform.value = wave
        }
    }

    private fun storeInMemory(trackId: String, wave: TrackAudioWaveform) {
        val existing = memoryCache[trackId]
        if (existing == null || wave.measuredFraction >= existing.measuredFraction) {
            memoryCache[trackId] = wave
        }
    }

    private fun diskKeyFor(trackId: String, uri: Uri?): String {
        if (uri != null && uri.scheme == "file") {
            val path = uri.path
            if (!path.isNullOrBlank()) {
                val file = File(path)
                if (file.isFile) {
                    return WaveformDiskCache.cacheKey(trackId, file.length(), file.lastModified())
                }
            }
        }
        return WaveformDiskCache.cacheKey(trackId)
    }

    fun release() {
        executor.shutdownNow()
    }

    private fun resamplePeaks(trackId: String, peaks: WaveformPeaks, durationSec: Double): TrackAudioWaveform? {
        if (peaks.peaks.isEmpty() || durationSec <= 0.0) return null
        val bars = FloatArray(BAR_COUNT)
        val hitCounts = IntArray(BAR_COUNT)
        for (i in peaks.peaks.indices) {
            val tSec = peaks.start + i * peaks.sampleSeconds
            val frac = (tSec / durationSec).toFloat().coerceIn(0f, 0.9999f)
            val barIdx = (frac * BAR_COUNT).toInt().coerceIn(0, BAR_COUNT - 1)
            val mag = (peaks.peaks[i].toInt() and 0x7F) / 127f
            bars[barIdx] += mag
            hitCounts[barIdx]++
        }
        for (b in 0 until BAR_COUNT) {
            if (hitCounts[b] > 0) bars[b] = bars[b] / hitCounts[b]
        }
        val hasData = BooleanArray(BAR_COUNT) { hitCounts[it] > 0 }
        val normalized = normalizeBars(bars, hasData) ?: return null
        val covered = ((peaks.end - peaks.start) / durationSec).toFloat().coerceIn(0f, 1f)
        return TrackAudioWaveform(trackId = trackId, bars = normalized, measuredFraction = covered)
    }

    private fun normalizeBars(raw: FloatArray, hasData: BooleanArray): FloatArray? {
        val values = raw.indices.filter { hasData[it] }.map { raw[it] }.sorted()
        if (values.isEmpty()) return null
        val p95 = values[((values.size - 1) * 0.95f).toInt()].coerceAtLeast(0.06f)
        val out = FloatArray(BAR_COUNT)
        for (i in 0 until BAR_COUNT) {
            if (!hasData[i]) {
                out[i] = 0f
            } else {
                val norm = (raw[i] / p95).coerceIn(0f, 1.15f).coerceAtMost(1f)
                out[i] = norm.pow(0.62f).coerceIn(0.08f, 1f)
            }
        }
        val smoothed = FloatArray(BAR_COUNT)
        for (i in 0 until BAR_COUNT) {
            if (!hasData[i]) continue
            var acc = out[i] * 0.64f
            var weight = 0.64f
            if (i > 0 && hasData[i - 1]) {
                acc += out[i - 1] * 0.18f
                weight += 0.18f
            }
            if (i + 1 < BAR_COUNT && hasData[i + 1]) {
                acc += out[i + 1] * 0.18f
                weight += 0.18f
            }
            smoothed[i] = (acc / weight).coerceIn(0.08f, 1f)
        }
        return smoothed
    }

    companion object {
        const val BAR_COUNT = WaveformDiskCache.BIN_COUNT
        private const val MAX_CACHED_WAVEFORMS = 48
        private const val MIN_PARTIAL_BYTES = 32L * 1024L
        private const val PARTIAL_RETRY_STEP_BYTES = 160L * 1024L
        private const val MIN_DECODED_SECONDS = 0.5
        private const val COMPLETE_THRESHOLD = 0.96f
        private const val ANALYZER_COMPLETE_THRESHOLD = 0.95f
    }
}
