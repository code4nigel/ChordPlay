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

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.Log
import com.music.bitchord.data.playalong.ChordTimeline
import com.music.bitchord.data.playalong.NativeChordAnalyzer
import com.music.bitchord.data.playalong.OnnxChordAnalyzer
import com.music.bitchord.playback.smart.TrackFeatures
import kotlinx.coroutines.CancellationException
import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** Consumer of bounded 11,025 Hz mono Float32 PCM chunks. */
interface PcmChunkSink {
    fun feedChunk(samples: FloatArray, count: Int = samples.size)
}

/** Resamples mono Float32 PCM from [inputRate] to [outputRate]. */
fun interface PcmResampler {
    fun resample(samples: FloatArray, count: Int, inputRate: Double, outputRate: Double): FloatArray
}

/** Pull-based streaming PCM reader yielding bounded mono Float32 chunks without buffering the whole track. */
interface StreamingPcmReader : Closeable {
    val sampleRate: Int
    val containerDurationSeconds: Double?

    /**
     * Fills up to `outBuffer.size` mono samples in `[-1, 1]`.
     * Returns the number of samples written, or `0` when end-of-stream is reached.
     */
    fun readMonoChunk(outBuffer: FloatArray, abort: () -> Boolean): Int
}

/** Outcome of streaming chunked decode + native chunk feeding. */
sealed interface PlayAlongDecodeOutcome {
    data class Completed(
        val decodedSeconds: Double,
        val chunksFed: Int,
        val samplesFed: Long,
    ) : PlayAlongDecodeOutcome

    data class UnsupportedFormat(
        val mimeType: String? = null,
        val detail: String? = null,
    ) : PlayAlongDecodeOutcome

    data class DurationExceeded(val durationSeconds: Double) : PlayAlongDecodeOutcome
    data object TimedOut : PlayAlongDecodeOutcome
    data object Cancelled : PlayAlongDecodeOutcome
    data class Failed(
        val message: String,
        val cause: Throwable? = null,
    ) : PlayAlongDecodeOutcome
}

internal class PlayAlongUnsupportedFormatException(
    val mimeType: String?,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

internal class PlayAlongWatchdogTimeoutException : Exception("Play Along analysis timed out")

internal class PlayAlongCancelledException : Exception("Play Along decode cancelled")

/**
 * Decodes audio in bounded 4-second windows via [MediaExtractor] + [MediaCodec], downmixes
 * channels to mono, resamples to 11,025 Hz Float32 PCM, and streams directly into a native chord
 * session (~4 MB peak RAM, never holding full-track PCM on heap).
 */
object PlayAlongAudioDecoder {

    private const val TAG = "PlayAlongAudioDecoder"

    const val TARGET_SAMPLE_RATE = NativeChordAnalyzer.SAMPLE_RATE
    const val CHUNK_WINDOW_SECONDS = 4.0
    const val MAX_WINDOW_FRAMES = 262_144
    const val MAX_TRACK_DURATION_SECONDS = 900.0
    const val WATCHDOG_TIMEOUT_MS = 30_000L

    private const val IDLE_TIMEOUT_US = 2_000L
    private const val MAX_IDLE_SPINS = 1_500
    private const val ENCODING_PCM_24BIT_PACKED = 21
    private const val ENCODING_PCM_32BIT = 22

    /** Resamples via native windowed-sinc when loaded, or anti-aliased Kotlin fallback for unit tests. */
    val defaultResampler: PcmResampler = PcmResampler { samples, count, inputRate, outputRate ->
        if (count <= 0) return@PcmResampler FloatArray(0)
        if (abs(inputRate - outputRate) < 1.0) {
            return@PcmResampler if (count == samples.size) samples else samples.copyOf(count)
        }
        if (TrackFeatures.available) {
            val slice = if (count == samples.size) samples else samples.copyOf(count)
            TrackFeatures.resample(slice, inputRate, outputRate)?.let { return@PcmResampler it }
        }
        linearBoxcarResample(samples, count, inputRate, outputRate)
    }

    /**
     * Streams chunks from [openReader] into [sink] with duration guard, cooperative cancellation,
     * and hard watchdog timeout, guaranteeing reader cleanup in `finally`.
     */
    fun decodeToSink(
        openReader: (deadlineMs: Long) -> StreamingPcmReader,
        sink: PcmChunkSink,
        isCancelled: () -> Boolean = { false },
        watchdogTimeoutMs: Long = WATCHDOG_TIMEOUT_MS,
        maxDurationSeconds: Double = MAX_TRACK_DURATION_SECONDS,
        chunkWindowSeconds: Double = CHUNK_WINDOW_SECONDS,
        targetSampleRate: Double = TARGET_SAMPLE_RATE,
        clockMs: () -> Long = System::currentTimeMillis,
        resampler: PcmResampler = defaultResampler,
    ): PlayAlongDecodeOutcome {
        val startMs = clockMs()
        val deadlineMs = startMs + watchdogTimeoutMs.coerceAtLeast(1L)

        if (isCancelled()) return PlayAlongDecodeOutcome.Cancelled
        if (clockMs() >= deadlineMs) return PlayAlongDecodeOutcome.TimedOut

        var reader: StreamingPcmReader? = null
        try {
            reader = openReader(deadlineMs)

            if (isCancelled()) return PlayAlongDecodeOutcome.Cancelled
            if (clockMs() >= deadlineMs) return PlayAlongDecodeOutcome.TimedOut

            val containerDuration = reader.containerDurationSeconds
            if (containerDuration != null && containerDuration.isFinite() && containerDuration > maxDurationSeconds) {
                return PlayAlongDecodeOutcome.DurationExceeded(containerDuration)
            }

            val initialRate = reader.sampleRate.takeIf { it > 0 } ?: 44_100
            val windowFrames = (initialRate * chunkWindowSeconds).roundToInt()
                .coerceIn(1024, MAX_WINDOW_FRAMES)
            val windowBuffer = FloatArray(windowFrames)

            var decodedSeconds = 0.0
            var chunksFed = 0
            var samplesFed = 0L

            while (true) {
                if (isCancelled()) return PlayAlongDecodeOutcome.Cancelled
                if (clockMs() >= deadlineMs) return PlayAlongDecodeOutcome.TimedOut

                val framesRead = reader.readMonoChunk(windowBuffer) {
                    isCancelled() || clockMs() >= deadlineMs
                }
                if (framesRead <= 0) break

                val currentRate = reader.sampleRate.takeIf { it > 0 } ?: initialRate
                decodedSeconds += framesRead / currentRate.toDouble()
                if (decodedSeconds > maxDurationSeconds + 1.0) {
                    return PlayAlongDecodeOutcome.DurationExceeded(decodedSeconds)
                }

                if (isCancelled()) return PlayAlongDecodeOutcome.Cancelled
                if (clockMs() >= deadlineMs) return PlayAlongDecodeOutcome.TimedOut

                val resampled = resampler.resample(
                    samples = windowBuffer,
                    count = framesRead,
                    inputRate = currentRate.toDouble(),
                    outputRate = targetSampleRate,
                )
                if (resampled.isNotEmpty()) {
                    sink.feedChunk(resampled, resampled.size)
                    chunksFed++
                    samplesFed += resampled.size
                }
            }

            if (samplesFed <= 0L) {
                return PlayAlongDecodeOutcome.Failed("No audio samples could be decoded.")
            }

            return PlayAlongDecodeOutcome.Completed(
                decodedSeconds = decodedSeconds,
                chunksFed = chunksFed,
                samplesFed = samplesFed,
            )
        } catch (unsupported: PlayAlongUnsupportedFormatException) {
            return PlayAlongDecodeOutcome.UnsupportedFormat(
                mimeType = unsupported.mimeType,
                detail = unsupported.message,
            )
        } catch (_: PlayAlongWatchdogTimeoutException) {
            return PlayAlongDecodeOutcome.TimedOut
        } catch (_: PlayAlongCancelledException) {
            return PlayAlongDecodeOutcome.Cancelled
        } catch (_: CancellationException) {
            return PlayAlongDecodeOutcome.Cancelled
        } catch (error: Throwable) {
            if (isCancelled()) return PlayAlongDecodeOutcome.Cancelled
            if (clockMs() >= deadlineMs) return PlayAlongDecodeOutcome.TimedOut
            Log.w(TAG, "Play Along streaming decode failed", error)
            return PlayAlongDecodeOutcome.Failed(
                message = error.localizedMessage ?: "Audio decode failed.",
                cause = error,
            )
        } finally {
            runCatching { reader?.close() }
        }
    }

    private fun decodeSourceIntoSinkUnclosed(
        resolvedSource: PlayAlongAudioSource,
        sink: PcmChunkSink,
        targetSampleRate: Double = TARGET_SAMPLE_RATE,
        isCancelled: () -> Boolean = { false },
        watchdogTimeoutMs: Long = WATCHDOG_TIMEOUT_MS,
        maxDurationSeconds: Double = MAX_TRACK_DURATION_SECONDS,
        clockMs: () -> Long = System::currentTimeMillis,
    ): PlayAlongDecodeOutcome = decodeToSink(
        openReader = { deadlineMs ->
            MediaCodecStreamingReader(
                source = resolvedSource.openMediaDataSource(),
                clockMs = clockMs,
                deadlineMs = deadlineMs,
            )
        },
        sink = sink,
        isCancelled = isCancelled,
        watchdogTimeoutMs = watchdogTimeoutMs,
        maxDurationSeconds = maxDurationSeconds,
        targetSampleRate = targetSampleRate,
        clockMs = clockMs,
    )

    /** Decodes [source] in 4-second chunks directly into [session], closing [source] in `finally`. */
    fun decodeSourceIntoSession(
        source: PlayAlongAudioSource,
        session: NativeChordAnalyzer.Session,
        isCancelled: () -> Boolean = { false },
        watchdogTimeoutMs: Long = WATCHDOG_TIMEOUT_MS,
        maxDurationSeconds: Double = MAX_TRACK_DURATION_SECONDS,
        clockMs: () -> Long = System::currentTimeMillis,
    ): PlayAlongDecodeOutcome = source.use { resolvedSource ->
        val sink = object : PcmChunkSink {
            override fun feedChunk(samples: FloatArray, count: Int) {
                session.feedChunk(samples, count)
            }
        }
        decodeSourceIntoSinkUnclosed(
            resolvedSource = resolvedSource,
            sink = sink,
            targetSampleRate = TARGET_SAMPLE_RATE,
            isCancelled = isCancelled,
            watchdogTimeoutMs = watchdogTimeoutMs,
            maxDurationSeconds = maxDurationSeconds,
            clockMs = clockMs,
        )
    }

    /**
     * Convenience entry point managing both [NativeChordAnalyzer.Session] and [PlayAlongAudioSource]
     * lifetimes in `finally`, returning both the decode outcome and finalized [ChordTimeline].
     */
    fun analyzeSource(
        trackId: String,
        source: PlayAlongAudioSource,
        suppliedBeatsSec: DoubleArray? = null,
        isCancelled: () -> Boolean = { false },
        watchdogTimeoutMs: Long = WATCHDOG_TIMEOUT_MS,
        clockMs: () -> Long = System::currentTimeMillis,
    ): Pair<PlayAlongDecodeOutcome, ChordTimeline?> {
        return source.use { managedSource ->
            analyzeUnclosedStageA(
                trackId = trackId,
                managedSource = managedSource,
                suppliedBeatsSec = suppliedBeatsSec,
                isCancelled = isCancelled,
                watchdogTimeoutMs = watchdogTimeoutMs,
                clockMs = clockMs,
            )
        }
    }

    /**
     * Attempts Stage B [OnnxChordAnalyzer] inference when [useStageB] returns true, falling back
     * seamlessly to Stage A [NativeChordAnalyzer] on any missing/corrupt weights, empty timeline,
     * runtime error, or OOM without closing [source] prematurely.
     */
    fun analyzeSourceWithOptionalNeural(
        trackId: String,
        source: PlayAlongAudioSource,
        suppliedBeatsSec: DoubleArray? = null,
        useStageB: Boolean = false,
        onnxAnalyzer: OnnxChordAnalyzer? = null,
        isCancelled: () -> Boolean = { false },
        watchdogTimeoutMs: Long = WATCHDOG_TIMEOUT_MS,
        clockMs: () -> Long = System::currentTimeMillis,
    ): Pair<PlayAlongDecodeOutcome, ChordTimeline?> {
        return source.use { managedSource ->
            runStageBWithStageAFallback(
                trackId = trackId,
                useStageB = useStageB && onnxAnalyzer != null,
                isCancelled = isCancelled,
                runStageB = {
                    val session = onnxAnalyzer?.openSession()
                        ?: return@runStageBWithStageAFallback PlayAlongDecodeOutcome.Failed("Stage B ONNX unavailable.") to null
                    session.use { activeSession ->
                        val sink = object : PcmChunkSink {
                            override fun feedChunk(samples: FloatArray, count: Int) {
                                activeSession.feedChunk(samples, count)
                            }
                        }
                        val outcome = decodeSourceIntoSinkUnclosed(
                            resolvedSource = managedSource,
                            sink = sink,
                            targetSampleRate = OnnxChordAnalyzer.SAMPLE_RATE,
                            isCancelled = isCancelled,
                            watchdogTimeoutMs = watchdogTimeoutMs,
                            clockMs = clockMs,
                        )
                        if (outcome !is PlayAlongDecodeOutcome.Completed) {
                            return@runStageBWithStageAFallback outcome to null
                        }
                        if (isCancelled()) return@runStageBWithStageAFallback PlayAlongDecodeOutcome.Cancelled to null
                        val timeline = activeSession.finalize(trackId, suppliedBeatsSec)
                        outcome to timeline
                    }
                },
                runStageA = {
                    analyzeUnclosedStageA(
                        trackId = trackId,
                        managedSource = managedSource,
                        suppliedBeatsSec = suppliedBeatsSec,
                        isCancelled = isCancelled,
                        watchdogTimeoutMs = watchdogTimeoutMs,
                        clockMs = clockMs,
                    )
                },
            )
        }
    }

    internal fun runStageBWithStageAFallback(
        trackId: String,
        useStageB: Boolean,
        isCancelled: () -> Boolean,
        runStageB: () -> Pair<PlayAlongDecodeOutcome, ChordTimeline?>,
        runStageA: () -> Pair<PlayAlongDecodeOutcome, ChordTimeline?>,
    ): Pair<PlayAlongDecodeOutcome, ChordTimeline?> {
        if (!useStageB) return runStageA()
        if (isCancelled()) return PlayAlongDecodeOutcome.Cancelled to null

        val stageBResult = try {
            runStageB()
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.w(TAG, "Stage B neural chord analysis threw for $trackId; falling back to Stage A", t)
            null
        }

        if (isCancelled()) return PlayAlongDecodeOutcome.Cancelled to null
        if (stageBResult != null) {
            val (outcome, timeline) = stageBResult
            when (outcome) {
                is PlayAlongDecodeOutcome.Cancelled -> return outcome to null
                is PlayAlongDecodeOutcome.UnsupportedFormat,
                is PlayAlongDecodeOutcome.DurationExceeded,
                -> return outcome to null
                is PlayAlongDecodeOutcome.Completed -> {
                    if (timeline != null && timeline.segments.isNotEmpty()) {
                        return outcome to timeline
                    }
                    Log.w(TAG, "Stage B produced empty chord timeline for $trackId; falling back to Stage A")
                }
                is PlayAlongDecodeOutcome.Failed,
                is PlayAlongDecodeOutcome.TimedOut,
                -> {
                    Log.w(TAG, "Stage B analysis did not complete ($outcome) for $trackId; falling back to Stage A")
                }
            }
        }
        return runStageA()
    }

    private fun analyzeUnclosedStageA(
        trackId: String,
        managedSource: PlayAlongAudioSource,
        suppliedBeatsSec: DoubleArray?,
        isCancelled: () -> Boolean,
        watchdogTimeoutMs: Long,
        clockMs: () -> Long,
    ): Pair<PlayAlongDecodeOutcome, ChordTimeline?> {
        val session = NativeChordAnalyzer.openSession(TARGET_SAMPLE_RATE)
            ?: return PlayAlongDecodeOutcome.Failed("Native chord analyzer unavailable.") to null
        return session.use { activeSession ->
            val sink = object : PcmChunkSink {
                override fun feedChunk(samples: FloatArray, count: Int) {
                    activeSession.feedChunk(samples, count)
                }
            }
            val outcome = decodeSourceIntoSinkUnclosed(
                resolvedSource = managedSource,
                sink = sink,
                targetSampleRate = TARGET_SAMPLE_RATE,
                isCancelled = isCancelled,
                watchdogTimeoutMs = watchdogTimeoutMs,
                clockMs = clockMs,
            )
            if (outcome !is PlayAlongDecodeOutcome.Completed) {
                return@use outcome to null
            }
            if (isCancelled()) return@use PlayAlongDecodeOutcome.Cancelled to null
            val timeline = activeSession.finalize(trackId, suppliedBeatsSec)
            outcome to timeline
        }
    }

    internal fun linearBoxcarResample(
        samples: FloatArray,
        count: Int,
        inputRate: Double,
        outputRate: Double,
    ): FloatArray {
        val safeCount = minOf(count, samples.size).coerceAtLeast(0)
        if (safeCount == 0 || inputRate <= 0.0 || outputRate <= 0.0) return FloatArray(0)
        if (abs(inputRate - outputRate) < 1.0) return samples.copyOf(safeCount)

        val ratio = inputRate / outputRate
        val outCount = max(1, (safeCount / ratio).roundToInt())
        val output = FloatArray(outCount)
        val halfWidth = if (ratio > 1.0) ratio * 0.5 else 0.0

        for (i in 0 until outCount) {
            val center = i * ratio
            if (ratio <= 1.0) {
                val idx0 = center.toInt().coerceIn(0, safeCount - 1)
                val idx1 = (idx0 + 1).coerceIn(0, safeCount - 1)
                val frac = (center - idx0).toFloat()
                output[i] = samples[idx0] * (1f - frac) + samples[idx1] * frac
            } else {
                val start = (center - halfWidth).toInt().coerceIn(0, safeCount - 1)
                val end = (center + halfWidth).toInt().coerceIn(start, safeCount - 1)
                var sum = 0f
                for (j in start..end) sum += samples[j]
                output[i] = sum / (end - start + 1)
            }
        }
        return output
    }

    /**
     * Streaming [MediaExtractor] + [MediaCodec] reader producing bounded mono Float32 chunks without
     * retaining decoded buffers across windows.
     */
    private class MediaCodecStreamingReader(
        private val source: MediaDataSource,
        private val clockMs: () -> Long,
        private val deadlineMs: Long,
    ) : StreamingPcmReader {

        private val closed = AtomicBoolean(false)
        private val extractor = MediaExtractor()
        private var codec: MediaCodec? = null
        private val scratch = PcmScratch()
        private val bufferInfo = MediaCodec.BufferInfo()

        override val containerDurationSeconds: Double?
        private var outputChannels: Int
        private var outputRate: Int
        private var pcmEncoding: Int

        override val sampleRate: Int
            get() = outputRate.takeIf { it > 0 } ?: 44_100

        private var inputDone = false
        private var outputDone = false
        private var idleSpins = 0

        // Bounded remainder from one MediaCodec output buffer that exceeded the caller's outBuffer.
        private var overflow = FloatArray(0)
        private var overflowRead = 0
        private var overflowSize = 0

        init {
            var initialized = false
            try {
                extractor.setDataSource(source)
                val trackIndex = (0 until extractor.trackCount).firstOrNull { index ->
                    extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
                } ?: throw PlayAlongUnsupportedFormatException(null, "Container does not contain an audio track.")

                extractor.selectTrack(trackIndex)
                val format = extractor.getTrackFormat(trackIndex)
                val mime = format.getString(MediaFormat.KEY_MIME)
                    ?: throw PlayAlongUnsupportedFormatException(null, "Missing audio MIME type.")

                val durSec = format.longOrNull(MediaFormat.KEY_DURATION)
                    ?.takeIf { it > 0L }
                    ?.div(1_000_000.0)
                    ?.takeIf { it.isFinite() && it > 0.0 }
                containerDurationSeconds = durSec

                outputChannels = max(1, format.intOrNull(MediaFormat.KEY_CHANNEL_COUNT) ?: 1)
                outputRate = format.intOrNull(MediaFormat.KEY_SAMPLE_RATE) ?: 44_100
                pcmEncoding = format.intOrNull(MediaFormat.KEY_PCM_ENCODING) ?: AudioFormat.ENCODING_PCM_16BIT

                val overCap = durSec != null && durSec > MAX_TRACK_DURATION_SECONDS

                if (!overCap) {
                    extractor.seekTo(0L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                    val created = runCatching { MediaCodec.createDecoderByType(mime) }
                        .getOrElse { err ->
                            throw PlayAlongUnsupportedFormatException(mime, "No audio decoder for $mime", err)
                        }
                    codec = created
                    runCatching {
                        created.configure(format, null, null, 0)
                        created.start()
                    }.getOrElse { err ->
                        throw PlayAlongUnsupportedFormatException(mime, "Failed to configure decoder for $mime", err)
                    }
                }
                initialized = true
            } catch (e: PlayAlongUnsupportedFormatException) {
                throw e
            } catch (e: Throwable) {
                throw PlayAlongUnsupportedFormatException(null, e.localizedMessage ?: "Unreadable audio container.", e)
            } finally {
                if (!initialized) close()
            }
        }

        override fun readMonoChunk(outBuffer: FloatArray, abort: () -> Boolean): Int {
            if (closed.get() || outBuffer.isEmpty()) return 0
            val activeCodec = codec ?: return 0

            var written = 0
            val overflowAvailable = overflowSize - overflowRead
            if (overflowAvailable > 0) {
                val copyCount = minOf(overflowAvailable, outBuffer.size)
                overflow.copyInto(outBuffer, 0, overflowRead, overflowRead + copyCount)
                overflowRead += copyCount
                written += copyCount
                if (overflowRead >= overflowSize) {
                    overflowRead = 0
                    overflowSize = 0
                }
            }

            while (written < outBuffer.size && !outputDone) {
                if (clockMs() >= deadlineMs) throw PlayAlongWatchdogTimeoutException()
                if (abort()) throw PlayAlongCancelledException()

                var madeProgress = false
                var fed = 0
                while (!inputDone && fed < 4) {
                    val inputIndex = activeCodec.dequeueInputBuffer(0L)
                    if (inputIndex < 0) break
                    fed++
                    val inputBuffer = activeCodec.getInputBuffer(inputIndex)
                    if (inputBuffer == null) {
                        activeCodec.queueInputBuffer(inputIndex, 0, 0, 0, 0)
                        break
                    }
                    madeProgress = true
                    val sampleSize = extractor.readSampleData(inputBuffer, 0)
                    val sampleTimeUs = extractor.sampleTime
                    if (sampleSize < 0) {
                        activeCodec.queueInputBuffer(
                            inputIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                        )
                        inputDone = true
                    } else {
                        activeCodec.queueInputBuffer(inputIndex, 0, sampleSize, sampleTimeUs, 0)
                        extractor.advance()
                    }
                }

                var firstOutputWait = if (madeProgress) 0L else IDLE_TIMEOUT_US
                while (written < outBuffer.size && !outputDone) {
                    if (clockMs() >= deadlineMs) throw PlayAlongWatchdogTimeoutException()
                    if (abort()) throw PlayAlongCancelledException()

                    val outputIndex = activeCodec.dequeueOutputBuffer(bufferInfo, firstOutputWait)
                    firstOutputWait = 0L
                    when {
                        outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            madeProgress = true
                            val newFormat = activeCodec.outputFormat
                            outputRate = newFormat.intOrNull(MediaFormat.KEY_SAMPLE_RATE) ?: outputRate
                            outputChannels = max(1, newFormat.intOrNull(MediaFormat.KEY_CHANNEL_COUNT) ?: outputChannels)
                            pcmEncoding = newFormat.intOrNull(MediaFormat.KEY_PCM_ENCODING) ?: pcmEncoding
                        }
                        outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> break
                        @Suppress("DEPRECATION")
                        outputIndex == MediaCodec.INFO_OUTPUT_BUFFERS_CHANGED -> break
                        outputIndex >= 0 -> {
                            madeProgress = true
                            if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                outputDone = true
                            }
                            if (bufferInfo.size > 0 && outputRate > 0) {
                                activeCodec.getOutputBuffer(outputIndex)?.let { output ->
                                    written += drainToMonoAndOverflow(output, written, outBuffer)
                                }
                            }
                            activeCodec.releaseOutputBuffer(outputIndex, false)
                        }
                    }
                }

                if (madeProgress) {
                    idleSpins = 0
                } else if (++idleSpins >= MAX_IDLE_SPINS) {
                    throw PlayAlongWatchdogTimeoutException()
                }
            }
            return written
        }

        private fun drainToMonoAndOverflow(
            buffer: ByteBuffer,
            currentWritten: Int,
            outBuffer: FloatArray,
        ): Int {
            val safeChannels = max(1, outputChannels)
            val sampleCount = scratch.loadFloats(buffer, bufferInfo, pcmEncoding)
            val frames = sampleCount / safeChannels
            if (frames <= 0) return 0

            val floats = scratch.floats
            val invCh = 1f / safeChannels
            val room = outBuffer.size - currentWritten
            val directFrames = minOf(frames, room)

            for (f in 0 until directFrames) {
                val base = f * safeChannels
                var sum = 0f
                for (c in 0 until safeChannels) sum += floats[base + c]
                outBuffer[currentWritten + f] = sum * invCh
            }

            val remaining = frames - directFrames
            if (remaining > 0) {
                if (overflow.size < remaining) {
                    overflow = FloatArray(remaining)
                }
                for (r in 0 until remaining) {
                    val base = (directFrames + r) * safeChannels
                    var sum = 0f
                    for (c in 0 until safeChannels) sum += floats[base + c]
                    overflow[r] = sum * invCh
                }
                overflowRead = 0
                overflowSize = remaining
            }
            return directFrames
        }

        override fun close() {
            if (!closed.compareAndSet(false, true)) return
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            codec = null
            runCatching { extractor.release() }
            runCatching { source.close() }
        }
    }

    private class PcmScratch {
        var floats = FloatArray(8192)
        private var bytes = ByteArray(16384)
        private var shorts = ShortArray(8192)

        fun loadFloats(buffer: ByteBuffer, info: MediaCodec.BufferInfo, pcmEncoding: Int): Int {
            val byteCount = info.size.coerceAtLeast(0)
            if (byteCount <= 0) return 0
            val view = buffer.duplicate().apply {
                order(ByteOrder.LITTLE_ENDIAN)
                position(info.offset)
                limit(info.offset + byteCount)
            }
            return when (pcmEncoding) {
                AudioFormat.ENCODING_PCM_FLOAT -> {
                    val sampleCount = byteCount / 4
                    if (sampleCount <= 0) return 0
                    ensureFloats(sampleCount)
                    view.limit(info.offset + sampleCount * 4)
                    view.asFloatBuffer().get(floats, 0, sampleCount)
                    sampleCount
                }
                AudioFormat.ENCODING_PCM_8BIT -> {
                    val sampleCount = byteCount
                    ensureFloats(sampleCount)
                    ensureBytes(sampleCount)
                    view.get(bytes, 0, sampleCount)
                    for (i in 0 until sampleCount) {
                        floats[i] = ((bytes[i].toInt() and 0xFF) - 128) / 128f
                    }
                    sampleCount
                }
                ENCODING_PCM_24BIT_PACKED -> {
                    val sampleCount = byteCount / 3
                    if (sampleCount <= 0) return 0
                    ensureFloats(sampleCount)
                    val packedBytes = sampleCount * 3
                    ensureBytes(packedBytes)
                    view.limit(info.offset + packedBytes)
                    view.get(bytes, 0, packedBytes)
                    for (i in 0 until sampleCount) {
                        val b = i * 3
                        val raw = (bytes[b].toInt() and 0xFF) or
                            ((bytes[b + 1].toInt() and 0xFF) shl 8) or
                            (bytes[b + 2].toInt() shl 16)
                        floats[i] = raw / 8_388_608f
                    }
                    sampleCount
                }
                ENCODING_PCM_32BIT -> {
                    val sampleCount = byteCount / 4
                    if (sampleCount <= 0) return 0
                    ensureFloats(sampleCount)
                    val packedBytes = sampleCount * 4
                    ensureBytes(packedBytes)
                    view.limit(info.offset + packedBytes)
                    view.get(bytes, 0, packedBytes)
                    for (i in 0 until sampleCount) {
                        val b = i * 4
                        val raw = (bytes[b].toInt() and 0xFF) or
                            ((bytes[b + 1].toInt() and 0xFF) shl 8) or
                            ((bytes[b + 2].toInt() and 0xFF) shl 16) or
                            (bytes[b + 3].toInt() shl 24)
                        floats[i] = (raw.toDouble() / 2_147_483_648.0).toFloat()
                    }
                    sampleCount
                }
                else -> {
                    val sampleCount = byteCount / 2
                    if (sampleCount <= 0) return 0
                    ensureFloats(sampleCount)
                    if (shorts.size < sampleCount) {
                        shorts = ShortArray(max(sampleCount, shorts.size * 2))
                    }
                    view.limit(info.offset + sampleCount * 2)
                    view.asShortBuffer().get(shorts, 0, sampleCount)
                    for (i in 0 until sampleCount) {
                        floats[i] = shorts[i] / 32768f
                    }
                    sampleCount
                }
            }
        }

        private fun ensureFloats(count: Int) {
            if (floats.size < count) floats = FloatArray(max(count, floats.size * 2))
        }

        private fun ensureBytes(count: Int) {
            if (bytes.size < count) bytes = ByteArray(max(count, bytes.size * 2))
        }
    }

    private fun MediaFormat.intOrNull(key: String): Int? = if (containsKey(key)) getInteger(key) else null
    private fun MediaFormat.longOrNull(key: String): Long? = if (containsKey(key)) getLong(key) else null
}
