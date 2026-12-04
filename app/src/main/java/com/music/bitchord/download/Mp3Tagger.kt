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

import com.music.bitchord.data.lyrics.WORD_LYRICS_FIELD
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

/**
 * Rewrites or prepends an ID3v2.3 metadata header on an MP3 file so title,
 * artist, album, embedded lyrics, and cover art travel cleanly to Android
 * MediaStore, car head units, and external players.
 *
 * Uses ID3v2.3 (UTF-16LE with BOM text encoding = `0x01` for universal player
 * compatibility, plain 32-bit big-endian frame sizes, syncsafe 28-bit ID3 header
 * size) and leaves every MPEG audio frame untouched. Mirrors [FlacTagger] with
 * a streaming [Rewrite] result so [MediaTagger] only holds the tag region in RAM.
 */
object Mp3Tagger {

    class Rewrite(val metadata: ByteArray, val audioStart: Int)

    fun tag(
        bytes: ByteArray,
        title: String,
        artist: String,
        album: String?,
        lyrics: String?,
        cover: ByteArray?,
        coverMime: String,
        wordLyrics: String? = null,
    ): ByteArray = runCatching {
        val done = header(bytes, title, artist, album, lyrics, cover, coverMime, wordLyrics)
            ?: return@runCatching bytes
        val out = ByteArrayOutputStream(done.metadata.size + (bytes.size - done.audioStart).coerceAtLeast(0))
        out.write(done.metadata)
        if (done.audioStart < bytes.size) {
            out.write(bytes, done.audioStart, bytes.size - done.audioStart)
        }
        out.toByteArray()
    }.getOrDefault(bytes)

    /**
     * Builds a fresh ID3v2.3 tag header replacing any existing ID3v2 block at the
     * front of [head]. Returns `null` if there are no metadata fields to write or
     * if [head] begins with a valid ID3v2 header whose body extends past [head].
     */
    fun header(
        head: ByteArray,
        title: String,
        artist: String,
        album: String?,
        lyrics: String?,
        cover: ByteArray?,
        coverMime: String,
        wordLyrics: String? = null,
    ): Rewrite? {
        val audioStart = existingTagEnd(head) ?: return null

        val frames = ByteArrayOutputStream()
        if (title.isNotBlank()) writeTextFrame(frames, "TIT2", title)
        if (artist.isNotBlank()) writeTextFrame(frames, "TPE1", artist)
        if (!album.isNullOrBlank()) writeTextFrame(frames, "TALB", album)
        if (!lyrics.isNullOrBlank()) writeUsltFrame(frames, lyrics)
        if (!wordLyrics.isNullOrBlank()) writeTxxxFrame(frames, WORD_LYRICS_FIELD, wordLyrics)
        if (cover != null && cover.isNotEmpty()) {
            val mime = coverMime.ifBlank { "image/jpeg" }
            writeApicFrame(frames, cover, mime)
        }

        val frameBytes = frames.toByteArray()
        if (frameBytes.isEmpty()) return null
        // Syncsafe 28-bit ceiling = 256 MiB - 1.
        if (frameBytes.size > MAX_TAG_BYTES) return null

        val out = ByteArrayOutputStream(ID3_HEADER_SIZE + frameBytes.size)
        out.write('I'.code)
        out.write('D'.code)
        out.write('3'.code)
        out.write(3) // Major version: ID3v2.3
        out.write(0) // Revision
        out.write(0) // Flags: no unsync, no ext header
        writeSyncsafe32(out, frameBytes.size)
        out.write(frameBytes)
        return Rewrite(out.toByteArray(), audioStart)
    }

    private fun existingTagEnd(head: ByteArray): Int? {
        if (head.size < ID3_HEADER_SIZE) return 0
        if (head[0] != 'I'.code.toByte() || head[1] != 'D'.code.toByte() || head[2] != '3'.code.toByte()) {
            return 0
        }
        val version = head[3].toInt() and 0xFF
        if (version !in 2..4) return 0
        val size = readSyncsafe32(head, 6)
        if (size < 0) return 0
        val hasFooter = (head[5].toInt() and 0x10) != 0 && version == 4
        val total = ID3_HEADER_SIZE + size + if (hasFooter) ID3_HEADER_SIZE else 0
        return if (total <= head.size) total else null
    }

    private fun writeTextFrame(out: ByteArrayOutputStream, frameId: String, text: String) {
        val encoded = encodeUtf16LeWithBom(text)
        val payload = ByteArray(1 + encoded.size)
        payload[0] = ENCODING_UTF16_BOM
        encoded.copyInto(payload, destinationOffset = 1)
        writeFrame(out, frameId, payload)
    }

    private fun writeUsltFrame(out: ByteArrayOutputStream, lyrics: String) {
        val desc = encodeUtf16LeWithBom("")
        val body = encodeUtf16LeWithBom(lyrics)
        val payload = ByteArrayOutputStream(1 + 3 + desc.size + 2 + body.size)
        payload.write(ENCODING_UTF16_BOM.toInt())
        payload.write('x'.code)
        payload.write('x'.code)
        payload.write('x'.code)
        payload.write(desc)
        payload.write(0)
        payload.write(0) // UTF-16 null terminator
        payload.write(body)
        writeFrame(out, "USLT", payload.toByteArray())
    }

    private fun writeTxxxFrame(out: ByteArrayOutputStream, key: String, value: String) {
        val keyBytes = encodeUtf16LeWithBom(key)
        val valBytes = encodeUtf16LeWithBom(value)
        val payload = ByteArrayOutputStream(1 + keyBytes.size + 2 + valBytes.size)
        payload.write(ENCODING_UTF16_BOM.toInt())
        payload.write(keyBytes)
        payload.write(0)
        payload.write(0) // UTF-16 null terminator
        payload.write(valBytes)
        writeFrame(out, "TXXX", payload.toByteArray())
    }

    private fun writeApicFrame(out: ByteArrayOutputStream, image: ByteArray, mime: String) {
        val mimeBytes = mime.toByteArray(StandardCharsets.ISO_8859_1)
        val payload = ByteArrayOutputStream(1 + mimeBytes.size + 1 + 1 + 1 + image.size)
        payload.write(ENCODING_ISO_8859_1.toInt())
        payload.write(mimeBytes)
        payload.write(0) // NUL-terminated MIME
        payload.write(PICTURE_TYPE_FRONT_COVER)
        payload.write(0) // Empty ISO-8859-1 description + NUL
        payload.write(image)
        writeFrame(out, "APIC", payload.toByteArray())
    }

    private fun writeFrame(out: ByteArrayOutputStream, frameId: String, payload: ByteArray) {
        require(frameId.length == 4)
        for (c in frameId) out.write(c.code)
        writeU32(out, payload.size)
        out.write(0) // Flags high
        out.write(0) // Flags low
        out.write(payload)
    }

    private fun encodeUtf16LeWithBom(text: String): ByteArray {
        val body = text.toByteArray(StandardCharsets.UTF_16LE)
        val out = ByteArray(2 + body.size)
        out[0] = 0xFF.toByte()
        out[1] = 0xFE.toByte()
        body.copyInto(out, destinationOffset = 2)
        return out
    }

    private fun writeU32(out: ByteArrayOutputStream, value: Int) {
        out.write((value ushr 24) and 0xFF)
        out.write((value ushr 16) and 0xFF)
        out.write((value ushr 8) and 0xFF)
        out.write(value and 0xFF)
    }

    private fun writeSyncsafe32(out: ByteArrayOutputStream, value: Int) {
        out.write((value ushr 21) and 0x7F)
        out.write((value ushr 14) and 0x7F)
        out.write((value ushr 7) and 0x7F)
        out.write(value and 0x7F)
    }

    private fun readSyncsafe32(bytes: ByteArray, offset: Int): Int {
        val b0 = bytes[offset].toInt() and 0xFF
        val b1 = bytes[offset + 1].toInt() and 0xFF
        val b2 = bytes[offset + 2].toInt() and 0xFF
        val b3 = bytes[offset + 3].toInt() and 0xFF
        if ((b0 or b1 or b2 or b3) and 0x80 != 0) return -1
        return (b0 shl 21) or (b1 shl 14) or (b2 shl 7) or b3
    }

    private const val ID3_HEADER_SIZE = 10
    private const val ENCODING_ISO_8859_1: Byte = 0x00
    private const val ENCODING_UTF16_BOM: Byte = 0x01
    private const val PICTURE_TYPE_FRONT_COVER = 0x03
    private const val MAX_TAG_BYTES = (1 shl 28) - 1
}
