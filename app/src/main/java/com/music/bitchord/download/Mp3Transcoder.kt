package com.music.bitchord.download

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import com.music.bitchord.data.settings.DownloadQuality
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Decodes downloaded audio containers (M4A/AAC, WebM/Opus/Vorbis, FLAC, WAV, etc.)
 * through platform `MediaExtractor` + `MediaCodec` and streams PCM frames into
 * native LAME (`Mp3Encoder`) to produce an MP3 file with a finalized Xing/LAME header.
 */
internal object Mp3Transcoder {
    private const val IDLE_TIMEOUT_US = 2_000L
    private const val MAX_IDLE_SPINS = 1_500
    private const val ENCODING_PCM_24BIT_PACKED = 21
    private const val ENCODING_PCM_32BIT = 22

    /** Selects the LAME CBR bitrate (kbps) for a [DownloadQuality] target. */
    internal fun targetBitrateKbps(quality: DownloadQuality): Int {
        if (quality.keepsLossless || quality.maxKbps <= 0) return 320
        return when {
            quality.maxKbps <= 160 -> 192
            quality.maxKbps <= 256 -> 256
            else -> 320
        }
    }

    /**
     * Transcodes [sourceFile] into an MP3 at [outputFile] using [bitrateKbps].
     * Returns the encoded MP3 bitrate in kbps.
     */
    suspend fun transcodeToMp3(
        sourceFile: File,
        outputFile: File,
        bitrateKbps: Int,
        onProgress: (Float) -> Unit = {},
    ): Int {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var encoder: Mp3Encoder? = null
        val scratch = PcmScratch()
        var mp3Buf = ByteArray(32_768)

        try {
            extractor.setDataSource(sourceFile.absolutePath)
            val trackIndex = selectAudioTrack(extractor)
                ?: error("No audio track found in downloaded media")
            extractor.selectTrack(trackIndex)

            val trackFormat = extractor.getTrackFormat(trackIndex)
            val mime = trackFormat.getString(MediaFormat.KEY_MIME)
                ?: error("Missing MIME type in audio track")
            val durationUs = trackFormat.longOrNull(MediaFormat.KEY_DURATION) ?: 0L
            var outputRate = trackFormat.intOrNull(MediaFormat.KEY_SAMPLE_RATE) ?: 44_100
            var outputChannels = trackFormat.intOrNull(MediaFormat.KEY_CHANNEL_COUNT) ?: 2
            var pcmEncoding = trackFormat.intOrNull(MediaFormat.KEY_PCM_ENCODING)
                ?: AudioFormat.ENCODING_PCM_16BIT

            val decoder = MediaCodec.createDecoderByType(mime).also { codec = it }
            decoder.configure(trackFormat, null, null, 0)
            decoder.start()

            RandomAccessFile(outputFile, "rw").use { raf ->
                raf.setLength(0L)
                val bufferInfo = MediaCodec.BufferInfo()
                var inputDone = false
                var outputDone = false
                var idleSpins = 0
                var lastReportedProgress = -1f

                while (!outputDone) {
                    currentCoroutineContext().ensureActive()
                    var madeProgress = false

                    if (!inputDone) {
                        val inputIndex = decoder.dequeueInputBuffer(IDLE_TIMEOUT_US)
                        if (inputIndex >= 0) {
                            madeProgress = true
                            val inputBuffer = decoder.getInputBuffer(inputIndex)
                            val sampleSize = if (inputBuffer != null) {
                                extractor.readSampleData(inputBuffer, 0)
                            } else {
                                -1
                            }
                            if (sampleSize < 0) {
                                decoder.queueInputBuffer(
                                    inputIndex,
                                    0,
                                    0,
                                    0L,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                                )
                                inputDone = true
                            } else {
                                decoder.queueInputBuffer(
                                    inputIndex,
                                    0,
                                    sampleSize,
                                    extractor.sampleTime.coerceAtLeast(0L),
                                    0,
                                )
                                extractor.advance()
                            }
                        }
                    }

                    drain@ while (!outputDone) {
                        currentCoroutineContext().ensureActive()
                        val outputIndex = decoder.dequeueOutputBuffer(bufferInfo, IDLE_TIMEOUT_US)
                        when {
                            outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                                madeProgress = true
                                val newFormat = decoder.outputFormat
                                newFormat.intOrNull(MediaFormat.KEY_SAMPLE_RATE)?.let {
                                    outputRate = it
                                }
                                newFormat.intOrNull(MediaFormat.KEY_CHANNEL_COUNT)?.let {
                                    outputChannels = it
                                }
                                newFormat.intOrNull(MediaFormat.KEY_PCM_ENCODING)?.let {
                                    pcmEncoding = it
                                }
                            }
                            outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> break@drain
                            outputIndex >= 0 -> {
                                madeProgress = true
                                if (bufferInfo.size > 0) {
                                    val buffer = decoder.getOutputBuffer(outputIndex)
                                    if (buffer != null) {
                                        val safeChannels = max(1, outputChannels)
                                        val targetChannels = if (safeChannels == 1) 1 else 2
                                        val activeEncoder = encoder ?: Mp3Encoder.open(
                                            sampleRate = outputRate,
                                            channels = targetChannels,
                                            bitrateKbps = bitrateKbps,
                                        ).also { encoder = it }

                                        val frames = scratch.loadInterleavedShorts(
                                            buffer = buffer,
                                            info = bufferInfo,
                                            sourceChannels = safeChannels,
                                            pcmEncoding = pcmEncoding,
                                        )
                                        if (frames > 0) {
                                            val neededMp3Bytes = (frames * 1.25).toInt() + 7_200
                                            if (mp3Buf.size < neededMp3Bytes) {
                                                mp3Buf = ByteArray(max(neededMp3Bytes, mp3Buf.size * 2))
                                            }
                                            val encoded = activeEncoder.encode(
                                                pcm = scratch.shorts,
                                                samplesPerChannel = frames,
                                                outMp3 = mp3Buf,
                                            )
                                            if (encoded > 0) {
                                                raf.write(mp3Buf, 0, encoded)
                                            }
                                        }
                                        if (durationUs > 0L) {
                                            val progress = (bufferInfo.presentationTimeUs.toFloat() / durationUs)
                                                .coerceIn(0f, 0.96f)
                                            if (progress - lastReportedProgress >= 0.02f) {
                                                lastReportedProgress = progress
                                                onProgress(progress)
                                            }
                                        }
                                    }
                                }
                                if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                    outputDone = true
                                }
                                decoder.releaseOutputBuffer(outputIndex, false)
                            }
                        }
                    }

                    if (madeProgress) {
                        idleSpins = 0
                    } else if (++idleSpins >= MAX_IDLE_SPINS) {
                        error("MP3 decoder stalled after $idleSpins idle iterations")
                    }
                }

                val activeEncoder = encoder
                    ?: error("Decoded media produced no audio samples for MP3 encoding")
                if (mp3Buf.size < 7_200) {
                    mp3Buf = ByteArray(7_200)
                }
                val flushed = activeEncoder.flush(mp3Buf)
                if (flushed > 0) {
                    raf.write(mp3Buf, 0, flushed)
                }
                val lameTag = activeEncoder.lameTagFrame()
                if (lameTag.isNotEmpty() && raf.length() >= lameTag.size) {
                    raf.seek(0L)
                    raf.write(lameTag)
                }
                onProgress(1f)
            }

            check(outputFile.length() > 0L) { "MP3 encoder wrote an empty output file" }
            return bitrateKbps
        } finally {
            runCatching { encoder?.close() }
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun selectAudioTrack(extractor: MediaExtractor): Int? {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)
            if (mime != null && mime.startsWith("audio/", ignoreCase = true)) {
                return i
            }
        }
        return null
    }

    private fun MediaFormat.intOrNull(key: String): Int? =
        if (containsKey(key)) getInteger(key) else null

    private fun MediaFormat.longOrNull(key: String): Long? =
        if (containsKey(key)) getLong(key) else null

    /**
     * Reusable PCM conversion scratch buffer producing 1- or 2-channel interleaved
     * 16-bit signed PCM frames ready for `Mp3Encoder.encode`.
     */
    internal class PcmScratch {
        var shorts = ShortArray(8_192)
        private var tempShorts = ShortArray(8_192)
        private var bytes = ByteArray(16_384)
        private var floats = FloatArray(8_192)

        fun loadInterleavedShorts(
            buffer: ByteBuffer,
            info: MediaCodec.BufferInfo,
            sourceChannels: Int,
            pcmEncoding: Int,
        ): Int {
            val byteCount = info.size.coerceAtLeast(0)
            if (byteCount <= 0) return 0
            val view = buffer.duplicate().apply {
                order(ByteOrder.LITTLE_ENDIAN)
                position(info.offset)
                limit(info.offset + byteCount)
            }
            return loadFromLittleEndianBuffer(view, byteCount, sourceChannels, pcmEncoding)
        }

        internal fun loadFromLittleEndianBuffer(
            view: ByteBuffer,
            byteCount: Int,
            sourceChannels: Int,
            pcmEncoding: Int,
        ): Int {
            val safeChannels = max(1, sourceChannels)
            val targetChannels = if (safeChannels == 1) 1 else 2

            if (pcmEncoding == AudioFormat.ENCODING_PCM_16BIT) {
                val sampleCount = byteCount / 2
                val frames = sampleCount / safeChannels
                if (frames <= 0) return 0
                if (safeChannels <= 2) {
                    val needed = frames * safeChannels
                    ensureShorts(needed)
                    val end = view.position() + needed * 2
                    view.limit(end)
                    view.asShortBuffer().get(shorts, 0, needed)
                    return frames
                }
                ensureTempShorts(sampleCount)
                view.limit(view.position() + sampleCount * 2)
                view.asShortBuffer().get(tempShorts, 0, sampleCount)
                ensureShorts(frames * targetChannels)
                foldMultiChannelShortsToStereo(tempShorts, shorts, frames, safeChannels)
                return frames
            }

            val totalSamples = when (pcmEncoding) {
                AudioFormat.ENCODING_PCM_FLOAT -> {
                    val count = byteCount / 4
                    if (count <= 0) return 0
                    ensureFloats(count)
                    view.limit(view.position() + count * 4)
                    view.asFloatBuffer().get(floats, 0, count)
                    count
                }
                AudioFormat.ENCODING_PCM_8BIT -> {
                    val count = byteCount
                    if (count <= 0) return 0
                    ensureFloats(count)
                    ensureBytes(count)
                    view.limit(view.position() + count)
                    view.get(bytes, 0, count)
                    for (i in 0 until count) {
                        floats[i] = ((bytes[i].toInt() and 0xFF) - 128) / 128f
                    }
                    count
                }
                ENCODING_PCM_24BIT_PACKED -> {
                    val count = byteCount / 3
                    if (count <= 0) return 0
                    val packedBytes = count * 3
                    ensureFloats(count)
                    ensureBytes(packedBytes)
                    view.limit(view.position() + packedBytes)
                    view.get(bytes, 0, packedBytes)
                    for (i in 0 until count) {
                        val b = i * 3
                        val raw = (bytes[b].toInt() and 0xFF) or
                            ((bytes[b + 1].toInt() and 0xFF) shl 8) or
                            (bytes[b + 2].toInt() shl 16)
                        floats[i] = raw / 8_388_608f
                    }
                    count
                }
                ENCODING_PCM_32BIT -> {
                    val count = byteCount / 4
                    if (count <= 0) return 0
                    val packedBytes = count * 4
                    ensureFloats(count)
                    ensureBytes(packedBytes)
                    view.limit(view.position() + packedBytes)
                    view.get(bytes, 0, packedBytes)
                    for (i in 0 until count) {
                        val b = i * 4
                        val raw = (bytes[b].toInt() and 0xFF) or
                            ((bytes[b + 1].toInt() and 0xFF) shl 8) or
                            ((bytes[b + 2].toInt() and 0xFF) shl 16) or
                            (bytes[b + 3].toInt() shl 24)
                        floats[i] = (raw.toDouble() / 2_147_483_648.0).toFloat()
                    }
                    count
                }
                else -> return 0
            }

            val frames = totalSamples / safeChannels
            if (frames <= 0) return 0
            ensureShorts(frames * targetChannels)
            if (safeChannels == 1) {
                for (i in 0 until frames) {
                    shorts[i] = floatToPcm16(floats[i])
                }
            } else {
                for (i in 0 until frames) {
                    val base = i * safeChannels
                    shorts[i * 2] = floatToPcm16(floats[base])
                    shorts[i * 2 + 1] = floatToPcm16(floats[base + 1])
                }
            }
            return frames
        }

        private fun foldMultiChannelShortsToStereo(
            src: ShortArray,
            dst: ShortArray,
            frames: Int,
            channels: Int,
        ) {
            for (i in 0 until frames) {
                val base = i * channels
                dst[i * 2] = src[base]
                dst[i * 2 + 1] = src[base + 1]
            }
        }

        private fun ensureShorts(needed: Int) {
            if (shorts.size < needed) {
                shorts = ShortArray(max(needed, shorts.size * 2))
            }
        }

        private fun ensureTempShorts(needed: Int) {
            if (tempShorts.size < needed) {
                tempShorts = ShortArray(max(needed, tempShorts.size * 2))
            }
        }

        private fun ensureBytes(needed: Int) {
            if (bytes.size < needed) {
                bytes = ByteArray(max(needed, bytes.size * 2))
            }
        }

        private fun ensureFloats(needed: Int) {
            if (floats.size < needed) {
                floats = FloatArray(max(needed, floats.size * 2))
            }
        }

        private fun floatToPcm16(sample: Float): Short {
            val scaled = (sample.coerceIn(-1f, 1f) * 32_767f).roundToInt()
            return scaled.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }
}
