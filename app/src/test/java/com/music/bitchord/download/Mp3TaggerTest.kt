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
package com.music.bitchord.download

import com.music.bitchord.data.remote.EmbeddedArt
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class Mp3TaggerTest {

    @Test
    fun writesId3v23HeaderPreservesFramesAndExtractsCoverArt() {
        val fakeMpegFrames = byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x64.toByte(), 0x11, 0x22, 0x33)
        val fakeCover = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3, 4)

        val tagged = Mp3Tagger.tag(
            bytes = fakeMpegFrames,
            title = "Midnight City",
            artist = "M83",
            album = "Hurry Up",
            lyrics = "[00:05.00]Waiting in the car",
            cover = fakeCover,
            coverMime = "image/jpeg",
            wordLyrics = "[00:05.00]<00:05.00>Waiting",
        )

        assertEquals("ID3", tagged.decodeToString(0, 3))
        assertEquals(3, tagged[3].toInt() and 0xFF)
        assertTrue(tagged.size > fakeMpegFrames.size)
        // Original MPEG audio frames survive intact at the tail.
        val tail = tagged.copyOfRange(tagged.size - fakeMpegFrames.size, tagged.size)
        assertArrayEquals(fakeMpegFrames, tail)

        // Our own EmbeddedArt ID3 reader recovers the embedded cover art.
        val extracted = EmbeddedArt.extract(ByteArrayReader(tagged))
        assertNotNull(extracted)
        assertEquals("image/jpeg", extracted!!.mime)
        assertArrayEquals(fakeCover, extracted.bytes)

        // Title and artist strings appear cleanly in the ID3 payload (UTF-16LE with BOM).
        assertTrue(containsSubarray(tagged, byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "Midnight City".toByteArray(StandardCharsets.UTF_16LE)))
        assertTrue(containsSubarray(tagged, byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "M83".toByteArray(StandardCharsets.UTF_16LE)))
    }

    private fun containsSubarray(haystack: ByteArray, needle: ByteArray): Boolean {
        if (needle.isEmpty() || needle.size > haystack.size) return false
        outer@ for (i in 0..haystack.size - needle.size) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return true
        }
        return false
    }

    @Test
    fun rewritesExistingId3TagWithoutDuplicatingFrames() {
        val firstPass = Mp3Tagger.tag(
            bytes = byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x64.toByte()),
            title = "Old Title",
            artist = "Old Artist",
            album = null,
            lyrics = null,
            cover = null,
            coverMime = "image/jpeg",
        )
        val secondPass = Mp3Tagger.tag(
            bytes = firstPass,
            title = "New Title",
            artist = "New Artist",
            album = "New Album",
            lyrics = null,
            cover = null,
            coverMime = "image/jpeg",
        )

        val rewrite = Mp3Tagger.header(secondPass, "Another", "Artist", null, null, null, "image/jpeg")
        assertNotNull(rewrite)
        val remainingAudio = secondPass.copyOfRange(rewrite!!.audioStart, secondPass.size)
        assertArrayEquals(byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x64.toByte()), remainingAudio)
    }

    private class ByteArrayReader(private val data: ByteArray) : EmbeddedArt.Reader {
        override val size: Long get() = data.size.toLong()
        override fun read(offset: Long, length: Int): ByteArray {
            val from = offset.toInt().coerceIn(0, data.size)
            val to = (from + length).coerceAtMost(data.size)
            return data.copyOfRange(from, to)
        }
    }
}
