package com.music.bitchord.download

import java.io.Closeable

/**
 * Thin JNI wrapper around vendored `libmp3lame` (`libbitchord_mp3.so`) for
 * encoding decoded 16-bit PCM frames into CBR MP3 streams.
 */
internal class Mp3Encoder private constructor(
    val channels: Int,
) : Closeable {
    private var handle: Long = 0L

    companion object {
        @Volatile
        private var loaded = false

        private fun ensureLoaded() {
            if (loaded) return
            synchronized(this) {
                if (!loaded) {
                    System.loadLibrary("bitchord_mp3")
                    loaded = true
                }
            }
        }

        fun open(
            sampleRate: Int,
            channels: Int,
            bitrateKbps: Int,
            quality: Int = 2,
        ): Mp3Encoder {
            ensureLoaded()
            return Mp3Encoder(channels).apply {
                init(sampleRate, channels, bitrateKbps, quality)
            }
        }
    }

    private fun init(
        sampleRate: Int,
        channels: Int,
        bitrateKbps: Int,
        quality: Int,
    ) {
        val created = nativeCreate(sampleRate, channels, bitrateKbps, quality)
        check(created != 0L) {
            "Failed to initialize LAME encoder (${sampleRate}Hz, ${channels}ch, ${bitrateKbps}kbps)"
        }
        handle = created
    }

    /** Encodes [samplesPerChannel] interleaved PCM frames into [outMp3] and returns written bytes. */
    fun encode(pcm: ShortArray, samplesPerChannel: Int, outMp3: ByteArray): Int {
        check(handle != 0L) { "Mp3Encoder is closed" }
        val encoded = nativeEncodeShort(handle, pcm, samplesPerChannel, outMp3)
        check(encoded >= 0) { "LAME encode failed with code $encoded" }
        return encoded
    }

    /** Flushes buffered encoder lookahead frames into [outMp3] (>= 7200 bytes) and returns written bytes. */
    fun flush(outMp3: ByteArray): Int {
        check(handle != 0L) { "Mp3Encoder is closed" }
        val flushed = nativeFlush(handle, outMp3)
        check(flushed >= 0) { "LAME flush failed with code $flushed" }
        return flushed
    }

    /** Returns the finalized Xing/LAME info frame to patch at offset 0 of the MP3 stream. */
    fun lameTagFrame(): ByteArray {
        check(handle != 0L) { "Mp3Encoder is closed" }
        return nativeGetLameTagFrame(handle) ?: ByteArray(0)
    }

    override fun close() {
        val current = handle
        if (current != 0L) {
            handle = 0L
            nativeDestroy(current)
        }
    }

    private external fun nativeCreate(
        sampleRate: Int,
        channels: Int,
        bitrateKbps: Int,
        quality: Int,
    ): Long

    private external fun nativeEncodeShort(
        handle: Long,
        pcm: ShortArray,
        samplesPerChannel: Int,
        outMp3: ByteArray,
    ): Int

    private external fun nativeFlush(handle: Long, outMp3: ByteArray): Int

    private external fun nativeGetLameTagFrame(handle: Long): ByteArray?

    private external fun nativeDestroy(handle: Long)
}
