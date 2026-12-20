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

import com.music.bitchord.data.lyrics.EmbeddedLyrics
import com.music.bitchord.data.lyrics.WORD_LYRICS_FIELD
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream

class EmbeddedLyricsId3Test {

    private val plainLrc = "[00:01.00]first line\n[00:05.00]second line"
    private val enhancedLrc = "[00:01.00]<00:01.00>first <00:01.40>line"

    @Test
    fun `mp3 uslt written by Mp3Tagger reads back cleanly`() {
        val tagged = Mp3Tagger.tag(
            bytes = minimalMp3Frame(),
            title = "Track",
            artist = "Artist",
            album = "Album",
            lyrics = plainLrc,
            cover = null,
            coverMime = "image/jpeg",
        )
        assertEquals(plainLrc, EmbeddedLyrics.fromBytes(tagged))
    }

    @Test
    fun `mp3 BITCHORD_LYRICS txxx wins over uslt`() {
        val tagged = Mp3Tagger.tag(
            bytes = minimalMp3Frame(),
            title = "Track",
            artist = "Artist",
            album = null,
            lyrics = plainLrc,
            cover = null,
            coverMime = "image/jpeg",
            wordLyrics = enhancedLrc,
        )
        assertEquals(enhancedLrc, EmbeddedLyrics.fromBytes(tagged))
    }

    @Test
    fun `id3v2_4 synchsafe frames decode utf8 uslt and txxx`() {
        val usltPayload = byteArrayOf(0x03, 'e'.code.toByte(), 'n'.code.toByte(), 'g'.code.toByte(), 0x00) +
            "héllo\n[00:02.00]world".toByteArray(Charsets.UTF_8)
        val txxxPayload = byteArrayOf(0x03) +
            WORD_LYRICS_FIELD.toByteArray(Charsets.UTF_8) +
            byteArrayOf(0x00) +
            "[00:01.00]<00:01.00>héllo <00:01.50>world".toByteArray(Charsets.UTF_8)

        val usltOnly = buildId3(version = 4, frames = listOf("USLT" to usltPayload))
        assertEquals("héllo\n[00:02.00]world", EmbeddedLyrics.fromBytes(usltOnly))

        val both = buildId3(version = 4, frames = listOf("USLT" to usltPayload, "TXXX" to txxxPayload))
        assertEquals("[00:01.00]<00:01.00>héllo <00:01.50>world", EmbeddedLyrics.fromBytes(both))
    }

    @Test
    fun `id3v2_3 decodes iso8859_1 and utf16be uslt frames`() {
        val isoPayload = byteArrayOf(0x00, 'e'.code.toByte(), 'n'.code.toByte(), 'g'.code.toByte(), 0x00) +
            "café line".toByteArray(Charsets.ISO_8859_1)
        val isoTag = buildId3(version = 3, frames = listOf("USLT" to isoPayload))
        assertEquals("café line", EmbeddedLyrics.fromBytes(isoTag))

        val utf16BePayload = byteArrayOf(0x02, 'e'.code.toByte(), 'n'.code.toByte(), 'g'.code.toByte(), 0x00, 0x00) +
            "[00:03.00]日本語".toByteArray(Charsets.UTF_16BE)
        val utf16BeTag = buildId3(version = 3, frames = listOf("USLT" to utf16BePayload))
        assertEquals("[00:03.00]日本語", EmbeddedLyrics.fromBytes(utf16BeTag))
    }

    @Test
    fun `fromHeadAndTail recovers webm EOF tags and late moov mp4 lyrics`() {
        val webmHead = byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte()) +
            byteArrayOf(0x84.toByte()) + ByteArray(4) +
            byteArrayOf(0x18, 0x53, 0x80.toByte(), 0x67, 0x01, 0, 0, 0, 0, 0, 0, 8) +
            ByteArray(8)
        val taggedWebm = WebmTagger.tag(
            bytes = webmHead,
            title = "t",
            artist = "a",
            album = null,
            lyrics = plainLrc,
            cover = null,
            coverMime = "image/jpeg",
        )
        val webmTail = taggedWebm.copyOfRange(webmHead.size, taggedWebm.size)
        assertNull(EmbeddedLyrics.fromBytes(webmHead))
        assertEquals(plainLrc, EmbeddedLyrics.fromHeadAndTail(webmHead, webmTail))

        val mp4Head = mp4Box("ftyp", "isom".toByteArray(Charsets.ISO_8859_1)) +
            mp4Box("mdat", ByteArray(32))
        val taggedMp4 = Mp4Tagger.tag(
            bytes = mp4Box("ftyp", "isom".toByteArray(Charsets.ISO_8859_1)) +
                mp4Box("moov", ByteArray(0)),
            title = "t",
            artist = "a",
            album = null,
            lyrics = plainLrc,
            cover = null,
            coverIsPng = false,
        )
        // Extract only the moov box from taggedMp4 and place it in a tail buffer preceded by garbage mdat bytes.
        val moovStart = mp4Box("ftyp", "isom".toByteArray(Charsets.ISO_8859_1)).size
        val mp4Tail = ByteArray(16) { 0x42 } + taggedMp4.copyOfRange(moovStart, taggedMp4.size)
        assertNull(EmbeddedLyrics.fromBytes(mp4Head))
        assertEquals(plainLrc, EmbeddedLyrics.fromHeadAndTail(mp4Head, mp4Tail))
    }

    private fun minimalMp3Frame(): ByteArray = byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x00) + ByteArray(64)

    private fun buildId3(version: Int, frames: List<Pair<String, ByteArray>>): ByteArray {
        val body = ByteArrayOutputStream()
        for ((id, payload) in frames) {
            body.write(id.toByteArray(Charsets.ISO_8859_1))
            if (version == 4) {
                writeSyncsafe32(body, payload.size)
            } else {
                writeU32(body, payload.size)
            }
            body.write(0)
            body.write(0)
            body.write(payload)
        }
        val frameBytes = body.toByteArray()
        val out = ByteArrayOutputStream()
        out.write("ID3".toByteArray(Charsets.US_ASCII))
        out.write(version)
        out.write(0)
        out.write(0)
        writeSyncsafe32(out, frameBytes.size)
        out.write(frameBytes)
        return out.toByteArray()
    }

    private fun writeSyncsafe32(out: ByteArrayOutputStream, value: Int) {
        out.write((value ushr 21) and 0x7F)
        out.write((value ushr 14) and 0x7F)
        out.write((value ushr 7) and 0x7F)
        out.write(value and 0x7F)
    }

    private fun writeU32(out: ByteArrayOutputStream, value: Int) {
        out.write((value ushr 24) and 0xFF)
        out.write((value ushr 16) and 0xFF)
        out.write((value ushr 8) and 0xFF)
        out.write(value and 0xFF)
    }

    private fun mp4Box(type: String, payload: ByteArray): ByteArray {
        val size = 8 + payload.size
        return byteArrayOf(
            (size ushr 24).toByte(),
            (size ushr 16).toByte(),
            (size ushr 8).toByte(),
            size.toByte(),
        ) + type.toByteArray(Charsets.ISO_8859_1) + payload
    }
}
