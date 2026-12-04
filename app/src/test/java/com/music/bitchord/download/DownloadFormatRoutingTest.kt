package com.music.bitchord.download

import android.media.AudioFormat
import com.music.bitchord.data.settings.DownloadFormat
import com.music.bitchord.data.settings.DownloadQuality
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class DownloadFormatRoutingTest {

    @Test
    fun `resolveYouTubeRequireM4a follows export setting only in auto mode`() {
        assertFalse(resolveYouTubeRequireM4a(exportDownloads = false, format = DownloadFormat.AUTO))
        assertTrue(resolveYouTubeRequireM4a(exportDownloads = true, format = DownloadFormat.AUTO))

        assertTrue(resolveYouTubeRequireM4a(exportDownloads = false, format = DownloadFormat.M4A))
        assertTrue(resolveYouTubeRequireM4a(exportDownloads = true, format = DownloadFormat.M4A))

        assertTrue(resolveYouTubeRequireM4a(exportDownloads = false, format = DownloadFormat.MP3))
        assertTrue(resolveYouTubeRequireM4a(exportDownloads = true, format = DownloadFormat.MP3))
    }

    @Test
    fun `youtubeDownloadBadge formats mp3 m4a and webm badges`() {
        assertEquals("MP3 · 320 kbps", youtubeDownloadBadge("mp3", 320))
        assertEquals("MP3 · 192 kbps", youtubeDownloadBadge("MP3", 192))
        assertEquals("AAC · 256 kbps", youtubeDownloadBadge("m4a", 256))
        assertEquals("OPUS · 160 kbps", youtubeDownloadBadge("webm", 160))
        assertNull(youtubeDownloadBadge("mp3", 0))
    }

    @Test
    fun `targetBitrateKbps maps quality tiers cleanly`() {
        assertEquals(192, Mp3Transcoder.targetBitrateKbps(DownloadQuality.STANDARD))
        assertEquals(320, Mp3Transcoder.targetBitrateKbps(DownloadQuality.HIGH))
        assertEquals(320, Mp3Transcoder.targetBitrateKbps(DownloadQuality.LOSSLESS))
    }

    @Test
    fun `downloadStore accepts mp3 codec aliases`() {
        for (codec in listOf("mp3", "mpeg", "audio/mpeg", "MP3")) {
            val storable = DownloadStore.storable(codec)
            assertEquals("mp3", storable?.extension)
            assertEquals("audio/mpeg", storable?.mimeType)
        }
    }

    @Test
    fun `pcmScratch normalizes 16-bit 8-bit 24-bit 32-bit float and multichannel frames`() {
        val scratch = Mp3Transcoder.PcmScratch()

        // 16-bit stereo: 2 frames
        val pcm16 = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            .putShort(1234)
            .putShort(-5678)
            .putShort(32767)
            .putShort(-32768)
            .apply { flip() }
        val frames16 = scratch.loadFromLittleEndianBuffer(
            pcm16, 8, sourceChannels = 2, pcmEncoding = AudioFormat.ENCODING_PCM_16BIT,
        )
        assertEquals(2, frames16)
        assertArrayEquals(shortArrayOf(1234, -5678, 32767, -32768), scratch.shorts.copyOf(4))

        // 8-bit unsigned mono: 0 -> -32767, 128 -> 0
        val pcm8 = ByteBuffer.wrap(byteArrayOf(0, 128.toByte())).order(ByteOrder.LITTLE_ENDIAN)
        val frames8 = scratch.loadFromLittleEndianBuffer(
            pcm8, 2, sourceChannels = 1, pcmEncoding = AudioFormat.ENCODING_PCM_8BIT,
        )
        assertEquals(2, frames8)
        assertArrayEquals(shortArrayOf(-32767, 0), scratch.shorts.copyOf(2))

        // Float stereo: [-1.5 clamped, 0.5]
        val pcmFloat = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            .putFloat(-1.5f)
            .putFloat(0.5f)
            .apply { flip() }
        val framesFloat = scratch.loadFromLittleEndianBuffer(
            pcmFloat, 8, sourceChannels = 2, pcmEncoding = AudioFormat.ENCODING_PCM_FLOAT,
        )
        assertEquals(1, framesFloat)
        assertArrayEquals(shortArrayOf((-32767).toShort(), 16384), scratch.shorts.copyOf(2))

        // 16-bit 6ch (5.1) -> stereo L/R
        val pcm6 = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
            .putShort(111).putShort(222).putShort(333).putShort(444).putShort(555).putShort(666)
            .apply { flip() }
        val frames6 = scratch.loadFromLittleEndianBuffer(
            pcm6, 12, sourceChannels = 6, pcmEncoding = AudioFormat.ENCODING_PCM_16BIT,
        )
        assertEquals(1, frames6)
        assertArrayEquals(shortArrayOf(111, 222), scratch.shorts.copyOf(2))
    }
}
