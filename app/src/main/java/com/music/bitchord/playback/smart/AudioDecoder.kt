/*
 * Modeled on Orchard's own AudioDecoder (https://github.com/SFG5453/Orchard),
 * scoped down to the platform MediaCodec path — Orchard prefers a native
 * libopus decode with the platform decoder as its documented fallback; this
 * only needs the fallback, since BitChord has no reason to carry a second
 * Opus decoder purely for background analysis.
 *
 * Copyright (C) 2026 Kushagra Singh
 * Copyright (C) 2026 Shivanshu (code4nigel) <https://github.com/code4nigel/ChordPlay>
 *
 * This program is free software: you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by the
 * Free Software Foundation, either version 3 of the License, or (at your
 * option) any later version.
 *
 * This program is distributed in the hope that it will be useful, but
 * WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General
 * Public License for more details.
 *
 * You should have received a copy of the GNU General Public License along
 * with this program. If not, see <https://www.gnu.org/licenses/>.
 */

package com.music.bitchord.playback.smart

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.Log
import java.io.FileDescriptor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Decodes a region of a cached track to mono float PCM, for [TrackAnalyzer].
 *
 * Only a region: a transition only ever reads the tail of the outgoing track
 * and the head of the incoming one, not either track in full, and decoding a
 * whole album's worth of audio to analyse thirty seconds of it would cost
 * battery for nothing.
 *
 * Everything here is best-effort. A codec that will not configure, a
 * container Android cannot parse, a region past the end — all return null,
 * and the caller falls back to no analysis, which the transition policy
 * already handles as its bottom rung.
 */
object AudioDecoder {

    private const val TAG = "BitChordAudioDecoder"

    /** Decoded mono PCM at the container's own sample rate; the caller resamples. */
    data class Pcm(val samples: FloatArray, val sampleRate: Double)

    /**
     * Decoded planar stereo PCM at the container's own sample rate.
     *
     * Planar rather than interleaved because the only consumer is the vocal
     * front end, which wants one array per channel; a mono source is widened
     * by sharing the same samples on both sides, which is what the model was
     * trained to see for centre-panned material anyway.
     */
    data class StereoPcm(val left: FloatArray, val right: FloatArray, val sampleRate: Double)

    /**
     * Reads the audio duration a fully-cached container advertises, without
     * decoding it. Queue metadata isn't always trustworthy, so this is the
     * fallback [TrackAnalyzer] reaches for when a track's own duration is
     * missing or non-finite.
     */
    fun containerDurationSeconds(source: MediaDataSource): Double? {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(source)
            (0 until extractor.trackCount)
                .mapNotNull { index ->
                    val format = extractor.getTrackFormat(index)
                    val mime = format.getString(MediaFormat.KEY_MIME) ?: return@mapNotNull null
                    if (!mime.startsWith("audio/") || !format.containsKey(MediaFormat.KEY_DURATION)) {
                        return@mapNotNull null
                    }
                    format.getLong(MediaFormat.KEY_DURATION).takeIf { it > 0 }?.div(1_000_000.0)
                }
                .maxOrNull()
                ?.takeIf { it.isFinite() && it > 0 }
        } catch (error: Exception) {
            Log.w(TAG, "Could not read duration from cached media", error)
            null
        } finally {
            runCatching { extractor.release() }
        }
    }

    /**
     * Decodes [startSeconds] to [endSeconds] of [source], downmixed to mono at
     * the container's native rate.
     *
     * The extractor seeks to the closest sync sample at or before the
     * requested start, so a little more audio than asked for may come back at
     * the front; the caller is given the real start via the returned offset
     * so frame indices still map to true track times.
     *
     * [abort] is polled once per pass of the decode loop; answering true
     * abandons the decode as if it had failed. A whole-track decode is the
     * longest single thing analysis does, and it holds tens of megabytes of
     * PCM while it runs, so the caller that no longer wants the answer wants
     * it stopped rather than merely ignored.
     */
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

    /** Result of a zero-allocation streaming whole-track bar amplitude scan. */
    data class WaveformBinResult(
        val bins: FloatArray,
        val hasData: BooleanArray,
        val decodedSeconds: Double,
        val actualStartSeconds: Double,
        val effectiveDurationSeconds: Double,
        val reachedEos: Boolean,
        val isSparseSampled: Boolean = false,
    )

    fun decodeRegion(
        source: MediaDataSource,
        startSeconds: Double,
        endSeconds: Double,
        abort: () -> Boolean = { false },
    ): Pair<Pcm, Double>? {
        val scratch = PcmScratch()
        val chunks = ArrayList<FloatArray>()
        val decoded = decodeRaw(source, startSeconds, endSeconds, abort) { buffer, info, channels, pcmEncoding ->
            chunks += toMono(buffer, info, channels, pcmEncoding, scratch)
        } ?: return null
        return Pcm(flatten(chunks), decoded.first) to decoded.second
    }

    /**
     * As [decodeRegion], but keeping the two channels apart.
     *
     * Only the vocal front end needs this: open-unmix was trained on stereo,
     * and handing it a duplicated mono mix throws away the very stereo
     * information it uses to tell a centred vocal from the instruments
     * around it.
     */
    fun decodeRegionStereo(
        source: MediaDataSource,
        startSeconds: Double,
        endSeconds: Double,
        abort: () -> Boolean = { false },
    ): Pair<StereoPcm, Double>? {
        val scratch = PcmScratch()
        val left = ArrayList<FloatArray>()
        val right = ArrayList<FloatArray>()
        val decoded = decodeRaw(source, startSeconds, endSeconds, abort) { buffer, info, channels, pcmEncoding ->
            toStereo(buffer, info, channels, pcmEncoding, left, right, scratch)
        } ?: return null
        return StereoPcm(flatten(left), flatten(right), decoded.first) to decoded.second
    }

    /**
     * Fast sparse-seek waveform extractor backed by a direct [FileDescriptor] so
     * `MediaExtractor` reads stay in native code without Binder-IPC `MediaDataSource` callbacks.
     *
     * Seeks across [binCount] evenly spaced windows, decodes ~40 ms per bin directly from raw
     * PCM [ByteBuffer]s (no full float arrays), and falls back to sequential [decodeWaveformBins]
     * if the container is unseekable, duration is unknown, or seeks collapse onto too few sync points.
     */
    fun decodeWaveformBinsFast(
        fileDescriptor: FileDescriptor,
        binCount: Int,
        durationHintSeconds: Double,
        abort: () -> Boolean = { false },
        onProgress: ((bins: FloatArray, hasData: BooleanArray, measuredFraction: Float, effectiveDurationSec: Double) -> Unit)? = null,
    ): WaveformBinResult? {
        var aborted = false
        val sparse = decodeWaveformBinsFastInternal(
            configureExtractor = { it.setDataSource(fileDescriptor) },
            binCount = binCount,
            durationHintSeconds = durationHintSeconds,
            abort = {
                val shouldAbort = abort()
                if (shouldAbort) aborted = true
                shouldAbort
            },
        )
        if (sparse != null) return sparse
        if (aborted) return null
        return decodeWaveformBinsInternal(
            configureExtractor = { it.setDataSource(fileDescriptor) },
            binCount = binCount,
            durationHintSeconds = durationHintSeconds,
            abort = abort,
            onProgress = onProgress,
        )
    }

    /**
     * Fast sparse-seek waveform extractor over a [MediaDataSource] (e.g., cached streams),
     * falling back to sequential [decodeWaveformBins] when sparse seeking is unsuitable.
     */
    fun decodeWaveformBinsFast(
        source: MediaDataSource,
        binCount: Int,
        durationHintSeconds: Double,
        abort: () -> Boolean = { false },
        onProgress: ((bins: FloatArray, hasData: BooleanArray, measuredFraction: Float, effectiveDurationSec: Double) -> Unit)? = null,
    ): WaveformBinResult? {
        var aborted = false
        val sparse = decodeWaveformBinsFastInternal(
            configureExtractor = { it.setDataSource(source) },
            binCount = binCount,
            durationHintSeconds = durationHintSeconds,
            abort = {
                val shouldAbort = abort()
                if (shouldAbort) aborted = true
                shouldAbort
            },
        )
        if (sparse != null) return sparse
        if (aborted) return null
        return decodeWaveformBinsInternal(
            configureExtractor = { it.setDataSource(source) },
            binCount = binCount,
            durationHintSeconds = durationHintSeconds,
            abort = abort,
            onProgress = onProgress,
        )
    }

    /** Direct [FileDescriptor] overload of sequential [decodeWaveformBins]. */
    fun decodeWaveformBins(
        fileDescriptor: FileDescriptor,
        binCount: Int,
        durationHintSeconds: Double,
        abort: () -> Boolean = { false },
        onProgress: ((bins: FloatArray, hasData: BooleanArray, measuredFraction: Float, effectiveDurationSec: Double) -> Unit)? = null,
    ): WaveformBinResult? = decodeWaveformBinsInternal(
        configureExtractor = { it.setDataSource(fileDescriptor) },
        binCount = binCount,
        durationHintSeconds = durationHintSeconds,
        abort = abort,
        onProgress = onProgress,
    )

    /**
     * Streaming whole-track waveform extractor that reduces PCM buffers directly into
     * [binCount] RMS/Peak amplitude bins in-place (< 32 KB heap, zero 40 MB PCM arrays).
     *
     * Invokes [onProgress] periodically (~160 ms) so partial waveforms can appear smoothly
     * during decode on slow devices or large lossless files.
     */
    fun decodeWaveformBins(
        source: MediaDataSource,
        binCount: Int,
        durationHintSeconds: Double,
        abort: () -> Boolean = { false },
        onProgress: ((bins: FloatArray, hasData: BooleanArray, measuredFraction: Float, effectiveDurationSec: Double) -> Unit)? = null,
    ): WaveformBinResult? = decodeWaveformBinsInternal(
        configureExtractor = { it.setDataSource(source) },
        binCount = binCount,
        durationHintSeconds = durationHintSeconds,
        abort = abort,
        onProgress = onProgress,
    )

    private fun decodeWaveformBinsFastInternal(
        configureExtractor: (MediaExtractor) -> Unit,
        binCount: Int,
        durationHintSeconds: Double,
        abort: () -> Boolean,
    ): WaveformBinResult? {
        if (binCount <= 0) return null
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            configureExtractor(extractor)
            val trackIndex = (0 until extractor.trackCount).firstOrNull { index ->
                extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            extractor.selectTrack(trackIndex)
            val format = extractor.getTrackFormat(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            val containerDurSec = format.longOrNull(MediaFormat.KEY_DURATION)
                ?.takeIf { it > 0L }
                ?.div(1_000_000.0)
            val effectiveDuration = when {
                containerDurSec != null && containerDurSec.isFinite() && containerDurSec > 0.0 -> containerDurSec
                durationHintSeconds.isFinite() && durationHintSeconds > 0.0 -> durationHintSeconds
                else -> return null
            }

            codec = runCatching { MediaCodec.createDecoderByType(mime) }
                .onFailure { Log.w(TAG, "No decoder for $mime", it) }
                .getOrNull() ?: return null
            codec.configure(format, null, null, 0)
            codec.start()

            val binSumSq = DoubleArray(binCount)
            val binPeak = FloatArray(binCount)
            val binCountSamples = IntArray(binCount)
            val distinctSyncBuckets = HashSet<Long>(binCount)

            val bufferInfo = MediaCodec.BufferInfo()
            var outputChannels = max(1, format.intOrNull(MediaFormat.KEY_CHANNEL_COUNT) ?: 1)
            var outputRate = format.intOrNull(MediaFormat.KEY_SAMPLE_RATE) ?: 0
            var pcmEncoding = format.intOrNull(MediaFormat.KEY_PCM_ENCODING) ?: AudioFormat.ENCODING_PCM_16BIT
            var totalFrames = 0L
            val maxSeekUs = max(0L, ((effectiveDuration - 0.15).coerceAtLeast(0.0) * 1_000_000.0).toLong())
            val maxExpectedDistinct = max(2, (effectiveDuration / 0.25).toInt())
            val minDistinctRequired = minOf(SPARSE_MIN_DISTINCT_SEEKS, maxExpectedDistinct, max(2, binCount / 4))
            val earlyBailBin = max(4, binCount / 3)

            for (b in 0 until binCount) {
                if (abort()) return null
                val targetUs = (((b + 0.5) / binCount) * effectiveDuration * 1_000_000.0)
                    .toLong()
                    .coerceIn(0L, maxSeekUs)
                if (b > 0) {
                    val flushed = runCatching { codec.flush() }.isSuccess
                    if (!flushed) return null
                }
                extractor.seekTo(targetUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                var sampleTimeUs = extractor.sampleTime
                // On containers with coarse cluster cues (e.g., WebM Opus), advance compressed
                // packets up to just before targetUs so adjacent bins don't read the same cue.
                if (sampleTimeUs >= 0L && targetUs - sampleTimeUs > SPARSE_COARSE_SEEK_THRESHOLD_US) {
                    val primeStartUs = max(0L, targetUs - SPARSE_PRIME_LEAD_US)
                    var skipped = 0
                    var prevTimeUs = sampleTimeUs
                    while (skipped < SPARSE_MAX_SKIP_PACKETS && sampleTimeUs in 0L until primeStartUs) {
                        if (!extractor.advance()) break
                        val nextTimeUs = extractor.sampleTime
                        if (nextTimeUs < 0L || nextTimeUs <= prevTimeUs) break
                        prevTimeUs = nextTimeUs
                        sampleTimeUs = nextTimeUs
                        skipped++
                    }
                }
                if (sampleTimeUs >= 0L) {
                    distinctSyncBuckets.add(sampleTimeUs / 50_000L)
                }

                val minFramesForWindow = if (outputRate > 0) {
                    max(256, (outputRate * SPARSE_WINDOW_SECONDS).roundToInt())
                } else {
                    1_764
                }
                var windowFrames = 0
                var fedPackets = 0
                var outputBuffers = 0
                var inputDone = false
                var outputDone = false
                var windowIdle = 0

                while (windowFrames < minFramesForWindow &&
                    !outputDone &&
                    outputBuffers < SPARSE_MAX_OUTPUT_BUFFERS &&
                    windowIdle < SPARSE_MAX_IDLE_SPINS
                ) {
                    if (abort()) return null
                    var madeProgress = false

                    var fed = 0
                    while (!inputDone && fedPackets < SPARSE_MAX_WINDOW_PACKETS && fed < 2) {
                        val inputIndex = codec.dequeueInputBuffer(0L)
                        if (inputIndex < 0) break
                        fed++
                        val inputBuffer = codec.getInputBuffer(inputIndex)
                        if (inputBuffer == null) {
                            codec.queueInputBuffer(inputIndex, 0, 0, 0, 0)
                            break
                        }
                        madeProgress = true
                        val sampleSize = extractor.readSampleData(inputBuffer, 0)
                        val packetTimeUs = extractor.sampleTime
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inputIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inputIndex, 0, sampleSize, packetTimeUs, 0)
                            fedPackets++
                            extractor.advance()
                        }
                    }

                    var firstOutputWait = if (madeProgress) 0L else IDLE_TIMEOUT_US
                    while (!outputDone &&
                        windowFrames < minFramesForWindow &&
                        outputBuffers < SPARSE_MAX_OUTPUT_BUFFERS
                    ) {
                        if (abort()) return null
                        val outputIndex = codec.dequeueOutputBuffer(bufferInfo, firstOutputWait)
                        firstOutputWait = 0L
                        when {
                            outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                                madeProgress = true
                                val newFormat = codec.outputFormat
                                outputRate = newFormat.intOrNull(MediaFormat.KEY_SAMPLE_RATE) ?: outputRate
                                outputChannels = max(1, newFormat.intOrNull(MediaFormat.KEY_CHANNEL_COUNT) ?: outputChannels)
                                pcmEncoding = newFormat.intOrNull(MediaFormat.KEY_PCM_ENCODING) ?: pcmEncoding
                            }
                            outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER ||
                                outputIndex == MediaCodec.INFO_OUTPUT_BUFFERS_CHANGED -> break
                            outputIndex >= 0 -> {
                                madeProgress = true
                                if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                    outputDone = true
                                }
                                if (bufferInfo.size > 0 && outputRate > 0) {
                                    codec.getOutputBuffer(outputIndex)?.let { output ->
                                        val frames = accumulateRawPcmIntoBin(
                                            buffer = output,
                                            info = bufferInfo,
                                            channels = outputChannels,
                                            pcmEncoding = pcmEncoding,
                                            binIndex = b,
                                            binSumSq = binSumSq,
                                            binPeak = binPeak,
                                            binCountSamples = binCountSamples,
                                        )
                                        if (frames > 0) {
                                            windowFrames += frames
                                            totalFrames += frames
                                            outputBuffers++
                                        }
                                    }
                                }
                                codec.releaseOutputBuffer(outputIndex, false)
                            }
                        }
                    }

                    if (madeProgress) {
                        windowIdle = 0
                    } else {
                        windowIdle++
                    }
                }

                if (b == earlyBailBin && distinctSyncBuckets.size <= 2 && minDistinctRequired > 2) {
                    return null
                }
            }

            if (outputRate <= 0 || totalFrames <= 0L) return null
            val measuredCount = binCountSamples.count { it > 0 }
            if (distinctSyncBuckets.size < minDistinctRequired ||
                measuredCount < (binCount * SPARSE_MIN_COVERAGE).toInt()
            ) {
                return null
            }

            val bins = FloatArray(binCount)
            val hasData = BooleanArray(binCount)
            for (b in 0 until binCount) {
                val cnt = binCountSamples[b]
                if (cnt > 0) {
                    val rms = sqrt(binSumSq[b] / cnt).toFloat()
                    bins[b] = 0.62f * rms + 0.38f * binPeak[b]
                    hasData[b] = true
                }
            }
            // Bridge any isolated empty bin (e.g. near EOF) from its closest measured neighbor.
            if (measuredCount < binCount && measuredCount >= (binCount * 0.75f).toInt()) {
                for (b in 0 until binCount) {
                    if (hasData[b]) continue
                    val prev = (b - 1 downTo 0).firstOrNull { hasData[it] }
                    val next = (b + 1 until binCount).firstOrNull { hasData[it] }
                    val fill = when {
                        prev != null && next != null -> 0.5f * (bins[prev] + bins[next])
                        prev != null -> bins[prev]
                        next != null -> bins[next]
                        else -> continue
                    }
                    bins[b] = fill
                    hasData[b] = true
                }
            }
            return WaveformBinResult(
                bins = bins,
                hasData = hasData,
                decodedSeconds = totalFrames.toDouble() / outputRate,
                actualStartSeconds = 0.0,
                effectiveDurationSeconds = effectiveDuration,
                reachedEos = measuredCount >= (binCount * 0.75f).toInt(),
                isSparseSampled = true,
            )
        } catch (error: Exception) {
            Log.w(TAG, "Sparse waveform decode failed, falling back to sequential", error)
            return null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    /**
     * Computes RMS/peak stats directly from a raw PCM [ByteBuffer] without allocating
     * intermediate float/short/byte arrays. Returns the number of decoded audio frames.
     */
    private fun accumulateRawPcmIntoBin(
        buffer: ByteBuffer,
        info: MediaCodec.BufferInfo,
        channels: Int,
        pcmEncoding: Int,
        binIndex: Int,
        binSumSq: DoubleArray,
        binPeak: FloatArray,
        binCountSamples: IntArray,
    ): Int {
        val safeChannels = max(1, channels)
        val startOffset = info.offset.coerceAtLeast(0)
        val endOffset = (startOffset + info.size.coerceAtLeast(0)).coerceAtMost(buffer.capacity())
        val byteCount = (endOffset - startOffset).coerceAtLeast(0)
        val bytesPerSample = when (pcmEncoding) {
            AudioFormat.ENCODING_PCM_FLOAT, ENCODING_PCM_32BIT -> 4
            ENCODING_PCM_24BIT_PACKED -> 3
            AudioFormat.ENCODING_PCM_8BIT -> 1
            else -> 2
        }
        val frameStrideBytes = bytesPerSample * safeChannels
        val frames = byteCount / frameStrideBytes
        if (frames <= 0) return 0

        val step = max(1, frames / 48)
        val invCh = 1f / safeChannels
        var sumSq = binSumSq[binIndex]
        var peak = binPeak[binIndex]
        var count = binCountSamples[binIndex]
        var f = 0
        while (f < frames) {
            val frameOffset = startOffset + f * frameStrideBytes
            var chSum = 0f
            for (c in 0 until safeChannels) {
                val pos = frameOffset + c * bytesPerSample
                val sample = when (pcmEncoding) {
                    AudioFormat.ENCODING_PCM_FLOAT -> {
                        val bits = (buffer.get(pos).toInt() and 0xFF) or
                            ((buffer.get(pos + 1).toInt() and 0xFF) shl 8) or
                            ((buffer.get(pos + 2).toInt() and 0xFF) shl 16) or
                            ((buffer.get(pos + 3).toInt() and 0xFF) shl 24)
                        val v = Float.fromBits(bits)
                        if (v.isFinite()) v else 0f
                    }
                    AudioFormat.ENCODING_PCM_8BIT -> ((buffer.get(pos).toInt() and 0xFF) - 128) / 128f
                    ENCODING_PCM_24BIT_PACKED -> {
                        val raw = (buffer.get(pos).toInt() and 0xFF) or
                            ((buffer.get(pos + 1).toInt() and 0xFF) shl 8) or
                            (buffer.get(pos + 2).toInt() shl 16)
                        raw / 8_388_608f
                    }
                    ENCODING_PCM_32BIT -> {
                        val raw = (buffer.get(pos).toInt() and 0xFF) or
                            ((buffer.get(pos + 1).toInt() and 0xFF) shl 8) or
                            ((buffer.get(pos + 2).toInt() and 0xFF) shl 16) or
                            (buffer.get(pos + 3).toInt() shl 24)
                        (raw.toDouble() / 2_147_483_648.0).toFloat()
                    }
                    else -> {
                        val lo = buffer.get(pos).toInt() and 0xFF
                        val hi = buffer.get(pos + 1).toInt()
                        ((hi shl 8) or lo) / 32768f
                    }
                }
                chSum += sample
            }
            val a = abs(chSum * invCh)
            sumSq += (a * a).toDouble()
            if (a > peak) peak = a
            count++
            f += step
        }
        binSumSq[binIndex] = sumSq
        binPeak[binIndex] = peak
        binCountSamples[binIndex] = count
        return frames
    }

    private fun decodeWaveformBinsInternal(
        configureExtractor: (MediaExtractor) -> Unit,
        binCount: Int,
        durationHintSeconds: Double,
        abort: () -> Boolean = { false },
        onProgress: ((bins: FloatArray, hasData: BooleanArray, measuredFraction: Float, effectiveDurationSec: Double) -> Unit)? = null,
    ): WaveformBinResult? {
        if (binCount <= 0) return null
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            configureExtractor(extractor)
            val trackIndex = (0 until extractor.trackCount).firstOrNull { index ->
                extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            extractor.selectTrack(trackIndex)
            val format = extractor.getTrackFormat(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            val containerDurSec = format.longOrNull(MediaFormat.KEY_DURATION)
                ?.takeIf { it > 0L }
                ?.div(1_000_000.0)
            val effectiveDuration = when {
                containerDurSec != null && containerDurSec.isFinite() && containerDurSec > 0.0 -> containerDurSec
                durationHintSeconds.isFinite() && durationHintSeconds > 0.0 -> durationHintSeconds
                else -> return null
            }

            extractor.seekTo(0L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            codec = runCatching { MediaCodec.createDecoderByType(mime) }
                .onFailure { Log.w(TAG, "No decoder for $mime", it) }
                .getOrNull() ?: return null
            codec.configure(format, null, null, 0)
            codec.start()

            val scratch = PcmScratch()
            val binSumSq = DoubleArray(binCount)
            val binPeak = FloatArray(binCount)
            val binCountSamples = IntArray(binCount)
            val binDuration = effectiveDuration / binCount

            val bufferInfo = MediaCodec.BufferInfo()
            var outputChannels = max(1, format.intOrNull(MediaFormat.KEY_CHANNEL_COUNT) ?: 1)
            var outputRate = format.intOrNull(MediaFormat.KEY_SAMPLE_RATE) ?: 0
            var pcmEncoding = format.intOrNull(MediaFormat.KEY_PCM_ENCODING) ?: AudioFormat.ENCODING_PCM_16BIT
            var actualStartSeconds = 0.0
            var sawFirstSample = false
            var decodedFrames = 0L
            var lastEmittedMs = System.currentTimeMillis()
            var inputDone = false
            var outputDone = false
            var reachedEosFlag = false
            var idleSpins = 0

            while (!outputDone) {
                if (abort()) return null
                var madeProgress = false

                var fed = 0
                while (!inputDone && fed < 4) {
                    val inputIndex = codec.dequeueInputBuffer(0L)
                    if (inputIndex < 0) break
                    fed++
                    val inputBuffer = codec.getInputBuffer(inputIndex)
                    if (inputBuffer == null) {
                        codec.queueInputBuffer(inputIndex, 0, 0, 0, 0)
                        break
                    }
                    madeProgress = true
                    val sampleSize = extractor.readSampleData(inputBuffer, 0)
                    val sampleTimeUs = extractor.sampleTime
                    if (sampleSize < 0) {
                        codec.queueInputBuffer(inputIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(inputIndex, 0, sampleSize, sampleTimeUs, 0)
                        extractor.advance()
                    }
                }

                var firstOutputWait = if (madeProgress) 0L else IDLE_TIMEOUT_US
                while (!outputDone) {
                    if (abort()) return null
                    val outputIndex = codec.dequeueOutputBuffer(bufferInfo, firstOutputWait)
                    firstOutputWait = 0L
                    when {
                        outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            madeProgress = true
                            val newFormat = codec.outputFormat
                            outputRate = newFormat.intOrNull(MediaFormat.KEY_SAMPLE_RATE) ?: outputRate
                            outputChannels = max(1, newFormat.intOrNull(MediaFormat.KEY_CHANNEL_COUNT) ?: outputChannels)
                            pcmEncoding = newFormat.intOrNull(MediaFormat.KEY_PCM_ENCODING) ?: pcmEncoding
                        }
                        outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER ||
                            outputIndex == MediaCodec.INFO_OUTPUT_BUFFERS_CHANGED -> break
                        outputIndex >= 0 -> {
                            madeProgress = true
                            if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                outputDone = true
                                reachedEosFlag = true
                            }
                            if (bufferInfo.size > 0 && outputRate > 0) {
                                if (!sawFirstSample) {
                                    actualStartSeconds = max(0.0, bufferInfo.presentationTimeUs / 1_000_000.0)
                                    sawFirstSample = true
                                }
                                codec.getOutputBuffer(outputIndex)?.let { output ->
                                    val sampleCount = scratch.loadFloats(output, bufferInfo, pcmEncoding)
                                    val frames = sampleCount / outputChannels
                                    if (frames > 0) {
                                        val floats = scratch.floats
                                        // Stride down within each decoded buffer so CPU cost stays tiny
                                        // (~10-25x faster on full songs) while accurately capturing envelope.
                                        val stride = max(1, frames / 24)
                                        val invCh = 1f / outputChannels
                                        val bufStartSec = actualStartSeconds + decodedFrames.toDouble() / outputRate
                                        var f = 0
                                        while (f < frames) {
                                            val sampleSec = bufStartSec + f.toDouble() / outputRate
                                            val binIdx = (sampleSec / binDuration).toInt()
                                            if (binIdx in 0 until binCount) {
                                                val base = f * outputChannels
                                                var chSum = 0f
                                                for (c in 0 until outputChannels) {
                                                    chSum += floats[base + c]
                                                }
                                                val a = abs(chSum * invCh)
                                                binSumSq[binIdx] += (a * a).toDouble()
                                                if (a > binPeak[binIdx]) binPeak[binIdx] = a
                                                binCountSamples[binIdx]++
                                            }
                                            f += stride
                                        }
                                        decodedFrames += frames
                                    }
                                }
                            }
                            codec.releaseOutputBuffer(outputIndex, false)
                        }
                    }
                }

                if (onProgress != null && sawFirstSample && outputRate > 0) {
                    val now = System.currentTimeMillis()
                    if (now - lastEmittedMs >= 160L) {
                        lastEmittedMs = now
                        val decodedEndSec = actualStartSeconds + decodedFrames.toDouble() / outputRate
                        val frac = (decodedEndSec / effectiveDuration).toFloat().coerceIn(0f, 1f)
                        val snapBins = FloatArray(binCount)
                        val snapHas = BooleanArray(binCount)
                        for (b in 0 until binCount) {
                            val cnt = binCountSamples[b]
                            if (cnt > 0) {
                                val rms = sqrt(binSumSq[b] / cnt).toFloat()
                                snapBins[b] = 0.62f * rms + 0.38f * binPeak[b]
                                snapHas[b] = true
                            }
                        }
                        onProgress(snapBins, snapHas, frac, effectiveDuration)
                    }
                }

                if (madeProgress) {
                    idleSpins = 0
                } else if (++idleSpins >= MAX_IDLE_SPINS) {
                    Log.w(TAG, "Waveform bin decoder stalled after $idleSpins idle iterations")
                    break
                }
            }

            if (!sawFirstSample || outputRate <= 0 || decodedFrames <= 0L) return null
            val bins = FloatArray(binCount)
            val hasData = BooleanArray(binCount)
            for (b in 0 until binCount) {
                val cnt = binCountSamples[b]
                if (cnt > 0) {
                    val rms = sqrt(binSumSq[b] / cnt).toFloat()
                    bins[b] = 0.62f * rms + 0.38f * binPeak[b]
                    hasData[b] = true
                }
            }
            return WaveformBinResult(
                bins = bins,
                hasData = hasData,
                decodedSeconds = decodedFrames.toDouble() / outputRate,
                actualStartSeconds = actualStartSeconds,
                effectiveDurationSeconds = effectiveDuration,
                reachedEos = reachedEosFlag,
            )
        } catch (error: Exception) {
            Log.w(TAG, "Streaming waveform decode failed", error)
            return null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    /**
     * Streaming zero-allocation [WaveformPeaks] extractor for [TrackAnalyzer] and Automix Studio.
     * Decodes straight from [MediaCodec] output buffers into quantized byte peaks (~40 Hz capped at
     * [MAX_PEAK_BINS]) with minimal RAM and no ONNX/DSP blocking.
     */
    fun decodeWaveformPeaks(
        source: MediaDataSource,
        durationHintSeconds: Double,
        abort: () -> Boolean = { false },
    ): WaveformPeaks? {
        val maxBins = MAX_PEAK_BINS
        val hintedBinCount = if (durationHintSeconds.isFinite() && durationHintSeconds > 0.0) {
            min(maxBins, max(160, (durationHintSeconds * 40.0).roundToInt()))
        } else {
            maxBins
        }
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(source)
            val trackIndex = (0 until extractor.trackCount).firstOrNull { index ->
                extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            extractor.selectTrack(trackIndex)
            val format = extractor.getTrackFormat(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            val containerDurSec = format.longOrNull(MediaFormat.KEY_DURATION)
                ?.takeIf { it > 0L }
                ?.div(1_000_000.0)
            val effectiveDuration = when {
                containerDurSec != null && containerDurSec.isFinite() && containerDurSec > 0.0 -> containerDurSec
                durationHintSeconds.isFinite() && durationHintSeconds > 0.0 -> durationHintSeconds
                else -> 0.0
            }
            val targetSampleSeconds = if (effectiveDuration > 0.0) {
                max(0.025, effectiveDuration / maxBins)
            } else {
                0.025
            }
            val initialCapacity = if (effectiveDuration > 0.0) {
                min(maxBins, max(hintedBinCount, (effectiveDuration / targetSampleSeconds).roundToInt() + 16))
            } else {
                maxBins
            }
            val peakBins = FloatArray(initialCapacity)
            var maxWrittenBin = -1

            extractor.seekTo(0L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            codec = runCatching { MediaCodec.createDecoderByType(mime) }
                .onFailure { Log.w(TAG, "No decoder for $mime", it) }
                .getOrNull() ?: return null
            codec.configure(format, null, null, 0)
            codec.start()

            val scratch = PcmScratch()
            val bufferInfo = MediaCodec.BufferInfo()
            var outputChannels = max(1, format.intOrNull(MediaFormat.KEY_CHANNEL_COUNT) ?: 1)
            var outputRate = format.intOrNull(MediaFormat.KEY_SAMPLE_RATE) ?: 0
            var pcmEncoding = format.intOrNull(MediaFormat.KEY_PCM_ENCODING) ?: AudioFormat.ENCODING_PCM_16BIT
            var actualStartSeconds = 0.0
            var sawFirstSample = false
            var decodedSeconds = 0.0
            var inputDone = false
            var outputDone = false
            var idleSpins = 0

            while (!outputDone) {
                if (abort()) return null
                var madeProgress = false

                var fed = 0
                while (!inputDone && fed < 4) {
                    val inputIndex = codec.dequeueInputBuffer(0L)
                    if (inputIndex < 0) break
                    fed++
                    val inputBuffer = codec.getInputBuffer(inputIndex)
                    if (inputBuffer == null) {
                        codec.queueInputBuffer(inputIndex, 0, 0, 0, 0)
                        break
                    }
                    madeProgress = true
                    val sampleSize = extractor.readSampleData(inputBuffer, 0)
                    val sampleTimeUs = extractor.sampleTime
                    if (sampleSize < 0) {
                        codec.queueInputBuffer(inputIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(inputIndex, 0, sampleSize, sampleTimeUs, 0)
                        extractor.advance()
                    }
                }

                var firstOutputWait = if (madeProgress) 0L else IDLE_TIMEOUT_US
                while (!outputDone) {
                    if (abort()) return null
                    val outputIndex = codec.dequeueOutputBuffer(bufferInfo, firstOutputWait)
                    firstOutputWait = 0L
                    when {
                        outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            madeProgress = true
                            val newFormat = codec.outputFormat
                            outputRate = newFormat.intOrNull(MediaFormat.KEY_SAMPLE_RATE) ?: outputRate
                            outputChannels = max(1, newFormat.intOrNull(MediaFormat.KEY_CHANNEL_COUNT) ?: outputChannels)
                            pcmEncoding = newFormat.intOrNull(MediaFormat.KEY_PCM_ENCODING) ?: pcmEncoding
                        }
                        outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER ||
                            outputIndex == MediaCodec.INFO_OUTPUT_BUFFERS_CHANGED -> break
                        outputIndex >= 0 -> {
                            madeProgress = true
                            if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                outputDone = true
                            }
                            if (bufferInfo.size > 0 && outputRate > 0) {
                                if (!sawFirstSample) {
                                    actualStartSeconds = max(0.0, bufferInfo.presentationTimeUs / 1_000_000.0)
                                    sawFirstSample = true
                                }
                                codec.getOutputBuffer(outputIndex)?.let { output ->
                                    val sampleCount = scratch.loadFloats(output, bufferInfo, pcmEncoding)
                                    val frames = sampleCount / outputChannels
                                    if (frames > 0) {
                                        val floats = scratch.floats
                                        val framesPerTargetBin = max(1, (outputRate * targetSampleSeconds).roundToInt())
                                        val stride = max(1, framesPerTargetBin / 12)
                                        val invCh = 1f / outputChannels
                                        var f = 0
                                        while (f < frames) {
                                            val sampleOffsetSec = decodedSeconds + f.toDouble() / outputRate
                                            val binIdx = (sampleOffsetSec / targetSampleSeconds).toInt()
                                            if (binIdx in peakBins.indices) {
                                                val base = f * outputChannels
                                                var chSum = 0f
                                                for (c in 0 until outputChannels) {
                                                    chSum += floats[base + c]
                                                }
                                                val a = abs(chSum * invCh)
                                                if (a > peakBins[binIdx]) peakBins[binIdx] = a
                                                if (binIdx > maxWrittenBin) maxWrittenBin = binIdx
                                            }
                                            f += stride
                                        }
                                        decodedSeconds += frames.toDouble() / outputRate
                                    }
                                }
                            }
                            codec.releaseOutputBuffer(outputIndex, false)
                        }
                    }
                }

                if (madeProgress) {
                    idleSpins = 0
                } else if (++idleSpins >= MAX_IDLE_SPINS) {
                    Log.w(TAG, "Waveform peaks decoder stalled after $idleSpins idle iterations")
                    break
                }
            }

            if (!sawFirstSample || outputRate <= 0 || maxWrittenBin < 0) return null
            val count = maxWrittenBin + 1
            val peaks = ByteArray(count) { i ->
                (peakBins[i].coerceIn(0f, 1f) * 127f).roundToInt().toByte()
            }
            return WaveformPeaks(actualStartSeconds, targetSampleSeconds, peaks)
        } catch (error: Exception) {
            Log.w(TAG, "Streaming peaks decode failed", error)
            return null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    /** Concatenates the decoded chunks into one contiguous buffer. */
    private fun flatten(chunks: List<FloatArray>): FloatArray {
        val samples = FloatArray(chunks.sumOf { it.size })
        var offset = 0
        for (chunk in chunks) {
            chunk.copyInto(samples, offset)
            offset += chunk.size
        }
        return samples
    }

    /**
     * Runs the decode loop, handing each output buffer to [onBuffer], and
     * returns the output sample rate paired with the region's real start.
     *
     * Shared by the mono and stereo entry points so there is one dequeue loop
     * to get right rather than two that can drift apart; all that differs
     * between them is how a buffer is reduced, which is what [onBuffer] owns.
     */
    private fun decodeRaw(
        source: MediaDataSource,
        startSeconds: Double,
        endSeconds: Double,
        abort: () -> Boolean,
        onBuffer: (ByteBuffer, MediaCodec.BufferInfo, Int, Int) -> Unit,
    ): Pair<Double, Double>? {
        if (endSeconds <= startSeconds) return null
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(source)
            val trackIndex = (0 until extractor.trackCount).firstOrNull { index ->
                extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            extractor.selectTrack(trackIndex)
            val format = extractor.getTrackFormat(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null

            val startUs = (startSeconds * 1_000_000).toLong()
            val endUs = (endSeconds * 1_000_000).toLong()
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

            codec = runCatching { MediaCodec.createDecoderByType(mime) }
                .onFailure { Log.w(TAG, "No decoder for $mime", it) }
                .getOrNull() ?: return null
            codec.configure(format, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            var outputChannels = format.intOrNull(MediaFormat.KEY_CHANNEL_COUNT) ?: 1
            var outputRate = format.intOrNull(MediaFormat.KEY_SAMPLE_RATE) ?: 0
            var pcmEncoding = format.intOrNull(MediaFormat.KEY_PCM_ENCODING) ?: AudioFormat.ENCODING_PCM_16BIT
            var actualStartSeconds = -1.0
            var sawFirstSample = false
            var inputDone = false
            var outputDone = false
            var idleSpins = 0

            while (!outputDone) {
                if (abort()) return null
                var madeProgress = false

                var fed = 0
                while (!inputDone && fed < 4) {
                    val inputIndex = codec.dequeueInputBuffer(0L)
                    if (inputIndex < 0) break
                    fed++
                    val inputBuffer = codec.getInputBuffer(inputIndex)
                    if (inputBuffer == null) {
                        codec.queueInputBuffer(inputIndex, 0, 0, 0, 0)
                        break
                    }
                    madeProgress = true
                    val sampleSize = extractor.readSampleData(inputBuffer, 0)
                    val sampleTimeUs = extractor.sampleTime
                    if (sampleSize < 0 || (sampleTimeUs in 0..Long.MAX_VALUE && sampleTimeUs > endUs)) {
                        codec.queueInputBuffer(inputIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(inputIndex, 0, sampleSize, sampleTimeUs, 0)
                        extractor.advance()
                    }
                }

                var firstOutputWait = if (madeProgress) 0L else IDLE_TIMEOUT_US
                while (!outputDone) {
                    if (abort()) return null
                    val outputIndex = codec.dequeueOutputBuffer(bufferInfo, firstOutputWait)
                    firstOutputWait = 0L
                    when {
                        outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            madeProgress = true
                            val newFormat = codec.outputFormat
                            outputRate = newFormat.intOrNull(MediaFormat.KEY_SAMPLE_RATE) ?: outputRate
                            outputChannels = max(1, newFormat.intOrNull(MediaFormat.KEY_CHANNEL_COUNT) ?: outputChannels)
                            pcmEncoding = newFormat.intOrNull(MediaFormat.KEY_PCM_ENCODING) ?: pcmEncoding
                        }
                        outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER ||
                            outputIndex == MediaCodec.INFO_OUTPUT_BUFFERS_CHANGED -> break
                        outputIndex >= 0 -> {
                            madeProgress = true
                            if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                outputDone = true
                            }
                            if (bufferInfo.size > 0) {
                                if (!sawFirstSample) {
                                    actualStartSeconds = bufferInfo.presentationTimeUs / 1_000_000.0
                                    sawFirstSample = true
                                }
                                codec.getOutputBuffer(outputIndex)?.let { output ->
                                    onBuffer(output, bufferInfo, outputChannels, pcmEncoding)
                                }
                                if (bufferInfo.presentationTimeUs > endUs) outputDone = true
                            }
                            codec.releaseOutputBuffer(outputIndex, false)
                        }
                    }
                }

                if (madeProgress) {
                    idleSpins = 0
                } else if (++idleSpins >= MAX_IDLE_SPINS) {
                    Log.w(TAG, "Region decoder stalled after $idleSpins idle iterations")
                    break
                }
            }

            if (!sawFirstSample || outputRate <= 0) return null
            return outputRate.toDouble() to actualStartSeconds
        } catch (error: Exception) {
            Log.w(TAG, "Region decode failed", error)
            return null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    /** Downmixes one PCM output buffer to mono float in [-1, 1]. */
    private fun toMono(
        buffer: ByteBuffer,
        info: MediaCodec.BufferInfo,
        channels: Int,
        pcmEncoding: Int,
        scratch: PcmScratch,
    ): FloatArray {
        val safeChannels = max(1, channels)
        val sampleCount = scratch.loadFloats(buffer, info, pcmEncoding)
        val frames = sampleCount / safeChannels
        val mono = FloatArray(frames)
        val floats = scratch.floats
        val invChannels = 1f / safeChannels
        for (index in 0 until frames) {
            val base = index * safeChannels
            var sum = 0f
            for (c in 0 until safeChannels) sum += floats[base + c]
            mono[index] = sum * invChannels
        }
        return mono
    }

    private fun toStereo(
        buffer: ByteBuffer,
        info: MediaCodec.BufferInfo,
        channels: Int,
        pcmEncoding: Int,
        left: MutableList<FloatArray>,
        right: MutableList<FloatArray>,
        scratch: PcmScratch,
    ) {
        val safeChannels = max(1, channels)
        val sampleCount = scratch.loadFloats(buffer, info, pcmEncoding)
        val frames = sampleCount / safeChannels
        val leftChunk = FloatArray(frames)
        val rightChunk = FloatArray(frames)
        val floats = scratch.floats
        for (index in 0 until frames) {
            val base = index * safeChannels
            leftChunk[index] = floats[base]
            rightChunk[index] = if (safeChannels > 1) floats[base + 1] else floats[base]
        }
        left += leftChunk
        right += rightChunk
    }

    private fun MediaFormat.intOrNull(key: String): Int? = if (containsKey(key)) getInteger(key) else null
    private fun MediaFormat.longOrNull(key: String): Long? = if (containsKey(key)) getLong(key) else null

    private const val IDLE_TIMEOUT_US = 2_000L
    private const val MAX_IDLE_SPINS = 1_500
    private const val MAX_PEAK_BINS = 12_000
    private const val SPARSE_WINDOW_SECONDS = 0.04
    private const val SPARSE_MAX_WINDOW_PACKETS = 10
    private const val SPARSE_MAX_OUTPUT_BUFFERS = 4
    private const val SPARSE_MAX_IDLE_SPINS = 60
    private const val SPARSE_MIN_DISTINCT_SEEKS = 12
    private const val SPARSE_MIN_COVERAGE = 0.65f
    private const val SPARSE_COARSE_SEEK_THRESHOLD_US = 250_000L
    private const val SPARSE_PRIME_LEAD_US = 60_000L
    private const val SPARSE_MAX_SKIP_PACKETS = 300
    private const val ENCODING_PCM_24BIT_PACKED = 21
    private const val ENCODING_PCM_32BIT = 22
}
