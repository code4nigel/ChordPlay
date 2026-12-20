/*
 * Copyright (C) 2024-2026 Kushagra Singh and BitChord contributors <https://github.com/kushagrasinghx/BitChord>
 * Copyright (C) 2026 Shivanshu (code4nigel) <https://github.com/code4nigel/ChordPlay>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.music.bitchord.data.lyrics

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import com.music.bitchord.data.DebugLog as Log
import com.music.bitchord.data.LocalMediaRepository
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.download.DownloadStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer

/**
 * The lyrics already sitting inside a downloaded file.
 *
 * The read side of what the download path wrote — see `MediaTagger`, and the
 * three taggers under it. A track that was downloaded had its lyrics fetched
 * once, at download time, and written into the file; asking four servers for
 * them again every time it is played is a network round trip to arrive at a
 * string that is already on disk, and it is the reason a downloaded song showed
 * nothing at all with the connection off.
 *
 * Two fields are read, in this order:
 *
 *  - `BITCHORD_LYRICS`, this app's own, holding the "enhanced" A2 form with the
 *    word timings intact — see [toEnhancedLrc].
 *  - the container's standard lyrics field, holding plain `[mm:ss.xx]` LRC.
 *
 * The second is what every other player reads and what older downloads have,
 * so it is the fallback rather than the exception. Preferring the first is what
 * keeps a downloaded song lighting up word by word instead of a line at a time.
 *
 * Never throws. A file that isn't one of the three containers, or is one and
 * has no lyrics in it, is a null — the caller falls back to the network, which
 * is exactly what it did before this existed.
 *
 * ### Offline packages
 *
 * One kind of download has no container to have been written into: an HLS or
 * DASH stream is saved as a directory of fMP4 segments behind a playlist, and
 * its `localUri` points at that playlist. `OfflineHls` and `OfflineDash` write
 * the lyrics beside it as a `lyrics.lrc` sidecar for exactly that reason — so
 * [sidecar] is tried first, and a package's lyrics come back the same shape as
 * a tagged file's. Without it those tracks fetched their lyrics from the
 * network on every play and showed none at all offline, which is the failure
 * this whole object exists to prevent.
 */
object EmbeddedLyrics {

    private const val TAG = "BitChord"

    /**
     * Most bytes worth pulling to find a tag.
     *
     * A cap rather than a size: this reads whatever region of the file holds
     * the metadata, and that region is small in all three containers — but its
     * length is stated *by the file*, so a corrupt or hostile one could claim
     * any number at all. `LyricsTag` caps what it writes at 64k, so anything
     * past this is not a tag this app produced.
     */
    private const val MAX_TAG_BYTES = 8 * 1024 * 1024

    /**
     * The lyrics inside [uriString], or null when it has none worth showing.
     *
     * Touches the filesystem, so it runs on [Dispatchers.IO] regardless of
     * where it is called from.
     */
    suspend fun forUri(context: Context, uriString: String): List<LyricLine>? =
        withContext(Dispatchers.IO) {
            val raw = runCatching { read(context, Uri.parse(uriString)) }
                .onFailure { Log.d(TAG, "no embedded lyrics in $uriString: ${it.message}") }
                .getOrNull()
                ?: return@withContext null
            // The same last pass the network sources get, so a downloaded track
            // and a streamed one draw their backing vocals the same way.
            LrcLib.parseLrc(raw).takeIf { lines -> lines.any { it.text.isNotBlank() } }
                ?.withBackgroundVocals()
        }

    /**
     * Resolves offline lyrics for [song], checking embedded tags, sidecar files,
     * and the offline lyrics directories (`Download/Music/ChordPlay/Downloads/Lyrics`
     * and legacy `Download/Music/ChordPlay/lyrics`).
     */
    suspend fun forSong(context: Context, song: Song): List<LyricLine>? =
        forTrack(context, song.localUri, song.videoId, song.title, song.artist, song.localPath)

    suspend fun forTrack(
        context: Context,
        localUri: String?,
        videoId: String,
        title: String,
        artist: String,
        localPath: String? = null,
    ): List<LyricLine>? = withContext(Dispatchers.IO) {
        val songStem = DownloadStore.stemFor(artist, title, videoId).takeIf { it.isNotBlank() }
        if (localUri != null) {
            val raw = runCatching { read(context, Uri.parse(localUri), localPath, songStem) }
                .onFailure { Log.d(TAG, "no embedded lyrics in $localUri: ${it.message}") }
                .getOrNull()
            if (raw != null) {
                LrcLib.parseLrc(raw).takeIf { lines -> lines.any { it.text.isNotBlank() } }
                    ?.withBackgroundVocals()
                    ?.let { return@withContext it }
            }
        }
        val raw = findOfflineLyricsRaw(context, videoId, title, artist) ?: return@withContext null
        LrcLib.parseLrc(raw).takeIf { lines -> lines.any { it.text.isNotBlank() } }
            ?.withBackgroundVocals()
    }

    fun isSynced(lines: List<LyricLine>): Boolean = lines.any { it.timeMs > 0L }

    /** The raw LRC text for the file, preferring this app's word-timed field. */
    private fun read(
        context: Context,
        uri: Uri,
        localPath: String? = null,
        songStem: String? = null,
    ): String? {
        val filePath = localPath?.takeIf { it.isNotBlank() }
            ?: uri.path.takeIf { uri.scheme == "file" }
        sidecar(filePath)?.let { return it }
        readContainerLyrics(context, uri, filePath)?.let { return it }
        return localLrcFile(context, uri, filePath, songStem)
    }

    private fun readContainerLyrics(context: Context, uri: Uri, filePath: String?): String? {
        val readableFile = filePath?.let(::File)?.takeIf { it.isFile && it.canRead() }
        if (readableFile != null) {
            runCatching {
                RandomAccessFile(readableFile, "r").use { raf ->
                    val total = raf.length()
                    val headLen = minOf(total, MAX_TAG_BYTES.toLong()).toInt()
                    val head = ByteArray(headLen)
                    raf.seek(0L)
                    readFully(raf, head)
                    val tail = if (total > MAX_TAG_BYTES.toLong() && needsTailScan(head)) {
                        val tailLen = minOf(total - MAX_TAG_BYTES.toLong(), MAX_TAG_BYTES.toLong()).toInt()
                        val buf = ByteArray(tailLen)
                        raf.seek(total - tailLen)
                        readFully(raf, buf)
                        buf
                    } else {
                        null
                    }
                    return fromHeadAndTail(head, tail)
                }
            }
        }

        val afdResult = runCatching {
            val afd = context.contentResolver.openAssetFileDescriptor(uri, "r") ?: return@runCatching null
            try {
                FileInputStream(afd.fileDescriptor).use { fis ->
                    val channel = fis.channel
                    val baseOffset = afd.startOffset.coerceAtLeast(0L)
                    val total = if (afd.declaredLength > 0L) {
                        afd.declaredLength
                    } else {
                        (channel.size() - baseOffset).coerceAtLeast(0L)
                    }
                    val headLen = minOf(total, MAX_TAG_BYTES.toLong()).toInt()
                    val head = readChannelRange(channel, baseOffset, headLen)
                    val tail = if (total > MAX_TAG_BYTES.toLong() && needsTailScan(head)) {
                        val tailLen = minOf(total - MAX_TAG_BYTES.toLong(), MAX_TAG_BYTES.toLong()).toInt()
                        readChannelRange(channel, baseOffset + total - tailLen, tailLen)
                    } else {
                        null
                    }
                    fromHeadAndTail(head, tail)
                }
            } finally {
                runCatching { afd.close() }
            }
        }
        if (afdResult.isSuccess) return afdResult.getOrNull()

        return open(context, uri)?.use { fromBytes(it.readAtMost(MAX_TAG_BYTES)) }
    }

    private fun needsTailScan(head: ByteArray): Boolean =
        head.startsWith(MATROSKA_MAGIC) || head.isMp4()

    private fun readFully(raf: RandomAccessFile, out: ByteArray) {
        var offset = 0
        while (offset < out.size) {
            val read = raf.read(out, offset, out.size - offset)
            if (read <= 0) break
            offset += read
        }
    }

    private fun readChannelRange(
        channel: java.nio.channels.FileChannel,
        start: Long,
        length: Int,
    ): ByteArray {
        if (length <= 0) return ByteArray(0)
        val buffer = ByteBuffer.allocate(length)
        var pos = start
        while (buffer.hasRemaining()) {
            val read = channel.read(buffer, pos)
            if (read <= 0) break
            pos += read
        }
        val total = buffer.position()
        return if (total == length) buffer.array() else buffer.array().copyOf(total)
    }

    private fun localLrcFile(
        context: Context,
        uri: Uri,
        filePath: String?,
        songStem: String?,
    ): String? = runCatching {
        val candidateStems = LinkedHashSet<String>()
        if (!filePath.isNullOrBlank()) {
            val file = File(filePath)
            file.nameWithoutExtension.takeIf { it.isNotBlank() }?.let(candidateStems::add)
            songStem?.takeIf { it.isNotBlank() }?.let(candidateStems::add)

            val parentDir = file.parentFile
            val candidateDirs = buildList {
                if (parentDir != null) {
                    add(parentDir)
                    if (parentDir.name.equals(DownloadStore.SUBFOLDER_AUDIO, ignoreCase = true)) {
                        parentDir.parentFile?.let { bundleRoot ->
                            add(File(bundleRoot, DownloadStore.SUBFOLDER_LYRICS))
                            add(File(bundleRoot, "lyrics"))
                        }
                    }
                    add(File(parentDir, DownloadStore.SUBFOLDER_LYRICS))
                    add(File(parentDir, "lyrics"))
                }
                val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                add(File(downloadsDir, "Music/ChordPlay/Downloads/${DownloadStore.SUBFOLDER_LYRICS}"))
                add(File(downloadsDir, "Music/ChordPlay/lyrics"))
            }
            for (dir in candidateDirs) {
                for (stem in candidateStems) {
                    val candidate = File(dir, "$stem.lrc")
                    if (candidate.isFile && candidate.length() in 1..MAX_TAG_BYTES.toLong()) {
                        candidate.readText().takeIf { it.isNotBlank() }?.let { return@runCatching it }
                    }
                }
            }
        } else {
            songStem?.takeIf { it.isNotBlank() }?.let(candidateStems::add)
        }

        // SAF tree / document URI sibling Lyrics/<stem>.lrc and same-dir <stem>.lrc lookup.
        if (DocumentsContract.isTreeUri(uri)) {
            DownloadStore.safDocumentStem(context, uri)?.let(candidateStems::add)
            for (stem in candidateStems) {
                val fileName = "$stem.lrc"
                DownloadStore.readSafCompanionFile(context, uri, DownloadStore.SUBFOLDER_LYRICS, fileName)
                    ?.decodeToString()
                    ?.takeIf { it.isNotBlank() }
                    ?.let { return@runCatching it }
                DownloadStore.readSafCompanionFile(context, uri, "lyrics", fileName)
                    ?.decodeToString()
                    ?.takeIf { it.isNotBlank() }
                    ?.let { return@runCatching it }
                DownloadStore.readSafSameDirFile(context, uri, fileName)
                    ?.decodeToString()
                    ?.takeIf { it.isNotBlank() }
                    ?.let { return@runCatching it }
            }
        }

        // MediaStore default public bundle fallback (e.g. reinstalled files in Download/Music/ChordPlay/Downloads/).
        for (stem in candidateStems) {
            DownloadStore.readCompanionFile(context, DownloadStore.SUBFOLDER_LYRICS, "$stem.lrc")
                ?.decodeToString()
                ?.takeIf { it.isNotBlank() }
                ?.let { return@runCatching it }
        }
        null
    }.getOrNull()

    private fun findOfflineLyricsRaw(
        context: Context,
        videoId: String,
        title: String,
        artist: String,
    ): String? = runCatching {
        val stem = DownloadStore.fileNameFor(artist, title, videoId, "")
        val candidates = listOf(
            "$videoId.lrc",
            "$stem.lrc",
        )

        val searchDirs = buildList {
            // 1. Download/Music/ChordPlay/Downloads/Lyrics (new organized bundle)
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            add(File(downloadsDir, "Music/ChordPlay/Downloads/${DownloadStore.SUBFOLDER_LYRICS}"))
            // 2. Legacy Download/Music/ChordPlay/lyrics
            add(File(downloadsDir, "Music/ChordPlay/lyrics"))
            // 3. Custom folder / Lyrics (and legacy lowercase lyrics)
            val customUri = AppSettings.customDownloadLocationUri.value
            if (AppSettings.saveToCustomDownloadLocation.value && !customUri.isNullOrBlank()) {
                val folder = LocalMediaRepository.selectedFolder(customUri)
                if (folder != null) {
                    add(File(folder.absolutePath, DownloadStore.SUBFOLDER_LYRICS))
                    add(File(folder.absolutePath, "lyrics"))
                }
            }
            // 4. App private lyrics backup
            add(File(context.filesDir, "downloads/lyrics"))
        }

        for (dir in searchDirs) {
            if (!dir.exists() || !dir.isDirectory) continue
            for (candidateName in candidates) {
                val file = File(dir, candidateName)
                if (file.isFile && file.length() in 1..MAX_TAG_BYTES.toLong()) {
                    val text = file.readText()
                    if (text.isNotBlank()) return@runCatching text
                }
            }
        }
        null
    }.getOrNull()

    /**
     * The `lyrics.lrc` written next to the offline package playlist at [path].
     *
     * Recognised by the playlist rather than by the directory it sits in: the
     * package lives under a path this module has no business knowing, and a
     * local `.m3u8` is only ever one of these packages — nothing else in the
     * app saves a playlist to disk. What the sidecar holds is the enhanced A2
     * form where the download found one, which is why it is preferred over a
     * container search rather than used as a fallback to it.
     *
     * Takes the path rather than the `Uri` it came out of so the pairing with
     * the writers can be tested on a real directory, without a device.
     */
    internal fun sidecar(path: String?): String? {
        val playlist = path?.let(::File)?.takeIf { it.name.endsWith(".m3u8", ignoreCase = true) }
            ?: return null
        val file = File(playlist.parentFile ?: return null, "lyrics.lrc")
        // Bounded for the same reason [MAX_TAG_BYTES] is: this is read into a
        // string, and the size on disk is the only thing that says how big one.
        if (!file.isFile || file.length() !in 1..MAX_TAG_BYTES.toLong()) return null
        return runCatching { file.readText() }
            .onFailure { Log.d(TAG, "could not read $file: ${it.message}") }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
    }

    /**
     * The raw LRC text in [head], whichever of the four containers it is.
     *
     * Split from [read] so the parsing can be tested against bytes a tagger
     * just produced, without a device or a `Context` in the way — the round
     * trip is the only thing that proves a reader and a writer agree.
     */
    internal fun fromBytes(head: ByteArray): String? {
        val found = when {
            head.startsWith(ID3_MAGIC) -> id3(head)
            head.startsWith(FLAC_MAGIC) -> flac(head)
            head.startsWith(MATROSKA_MAGIC) -> matroska(head)
            head.isMp4() -> mp4(head)
            else -> null
        }
        return found?.takeIf { it.isNotBlank() }
    }

    /**
     * Reads embedded lyrics from [head] and, when absent, falls back to [tail]
     * for Matroska/WebM files whose `Tags` are appended at EOF and late-`moov`
     * MP4 files larger than [MAX_TAG_BYTES].
     */
    internal fun fromHeadAndTail(head: ByteArray, tail: ByteArray?): String? {
        fromBytes(head)?.let { return it }
        if (tail == null || tail.isEmpty()) return null
        val found = when {
            head.startsWith(MATROSKA_MAGIC) -> matroska(tail)
            head.isMp4() -> mp4Tail(tail)
            else -> null
        }
        return found?.takeIf { it.isNotBlank() }
    }

    // ---- MP3 / ID3v2 --------------------------------------------------------

    /**
     * Reads ID3v2.3 / ID3v2.4 lyrics frames, preferring `TXXX` with description
     * [WORD_LYRICS_FIELD] over standard `USLT` (and falling back to `TXXX` `"LYRICS"`).
     */
    private fun id3(bytes: ByteArray): String? {
        if (bytes.size < 10) return null
        val majorVersion = bytes[3].toInt() and 0xFF
        if (majorVersion !in 3..4) return null
        val flags = bytes[5].toInt() and 0xFF
        val tagUnsync = (flags and 0x80) != 0
        val hasExtHeader = (flags and 0x40) != 0
        val tagSize = readSyncsafe32(bytes, 6)
        if (tagSize <= 0) return null
        val limit = minOf(10 + tagSize, bytes.size)

        var pos = 10
        if (hasExtHeader && pos + 4 <= limit) {
            val declared = if (majorVersion == 4) readSyncsafe32(bytes, pos) else readU32(bytes, pos).toInt()
            val candidateOffsets = listOf(pos + declared, pos + declared - 4, pos + 6, pos + 10)
            pos = candidateOffsets.firstOrNull { it in pos..limit && looksLikeId3FrameStart(bytes, it, limit) }
                ?: return null
        }

        var usltText: String? = null
        var txxxLyrics: String? = null

        while (pos + 10 <= limit) {
            val frameId = String(bytes, pos, 4, Charsets.ISO_8859_1)
            if (frameId[0] == '\u0000') break
            if (!frameId.all { it.isLetterOrDigit() }) break
            val rawSize = if (majorVersion == 4) {
                readSyncsafe32(bytes, pos + 4)
            } else {
                readU32(bytes, pos + 4).toInt()
            }
            if (rawSize <= 0 || pos + 10 + rawSize > limit) break
            val frameFlagsLow = bytes[pos + 9].toInt() and 0xFF
            val frameUnsync = tagUnsync || (majorVersion == 4 && (frameFlagsLow and 0x02) != 0)
            val dataLenIndicator = majorVersion == 4 && (frameFlagsLow and 0x01) != 0
            val payloadStart = pos + 10 + if (dataLenIndicator) 4 else 0
            val payloadEnd = pos + 10 + rawSize
            if (payloadStart <= payloadEnd && (frameId == "TXXX" || frameId == "USLT")) {
                val rawPayload = bytes.copyOfRange(payloadStart, payloadEnd)
                val payload = if (frameUnsync) deunsync(rawPayload) else rawPayload
                if (payload.isNotEmpty()) {
                    val encoding = payload[0].toInt() and 0xFF
                    if (frameId == "TXXX") {
                        val (descEnd, valueStart) = findNullTerminator(payload, 1, encoding)
                        if (descEnd >= 1) {
                            val desc = decodeId3Text(payload, 1, descEnd, encoding).trim()
                            val value = decodeId3Text(payload, valueStart, payload.size, encoding)
                            if (value.isNotBlank()) {
                                if (desc.equals(WORD_LYRICS_FIELD, ignoreCase = true)) {
                                    return value
                                }
                                if (desc.equals("LYRICS", ignoreCase = true) && txxxLyrics == null) {
                                    txxxLyrics = value
                                }
                            }
                        }
                    } else if (frameId == "USLT" && payload.size >= 5) {
                        val (descEnd, textStart) = findNullTerminator(payload, 4, encoding)
                        if (descEnd >= 4) {
                            val value = decodeId3Text(payload, textStart, payload.size, encoding)
                            if (value.isNotBlank() && usltText == null) {
                                usltText = value
                            }
                        }
                    }
                }
            }
            pos += 10 + rawSize
        }

        return usltText ?: txxxLyrics
    }

    private fun looksLikeId3FrameStart(bytes: ByteArray, offset: Int, limit: Int): Boolean {
        if (offset + 4 > limit) return false
        if (bytes[offset] == 0.toByte() && bytes[offset + 1] == 0.toByte()) return true
        return String(bytes, offset, 4, Charsets.ISO_8859_1).all { it.isLetterOrDigit() }
    }

    private fun findNullTerminator(payload: ByteArray, start: Int, encoding: Int): Pair<Int, Int> {
        val isWide = encoding == 1 || encoding == 2
        var i = start
        if (isWide) {
            while (i + 1 < payload.size) {
                if (payload[i] == 0.toByte() && payload[i + 1] == 0.toByte()) {
                    return i to (i + 2)
                }
                i += 2
            }
        } else {
            while (i < payload.size) {
                if (payload[i] == 0.toByte()) {
                    return i to (i + 1)
                }
                i++
            }
        }
        return -1 to payload.size
    }

    private fun decodeId3Text(bytes: ByteArray, from: Int, until: Int, encoding: Int): String {
        if (from >= until || from < 0 || until > bytes.size) return ""
        val decoded = when (encoding) {
            0 -> String(bytes, from, until - from, Charsets.ISO_8859_1)
            1 -> {
                val len = until - from
                if (len >= 2 && bytes[from] == 0xFF.toByte() && bytes[from + 1] == 0xFE.toByte()) {
                    String(bytes, from + 2, len - 2, Charsets.UTF_16LE)
                } else if (len >= 2 && bytes[from] == 0xFE.toByte() && bytes[from + 1] == 0xFF.toByte()) {
                    String(bytes, from + 2, len - 2, Charsets.UTF_16BE)
                } else {
                    String(bytes, from, len, Charsets.UTF_16)
                }
            }
            2 -> String(bytes, from, until - from, Charsets.UTF_16BE)
            3 -> String(bytes, from, until - from, Charsets.UTF_8)
            else -> String(bytes, from, until - from, Charsets.ISO_8859_1)
        }
        return decoded.trimEnd('\u0000')
    }

    private fun deunsync(input: ByteArray): ByteArray {
        val out = ByteArray(input.size)
        var w = 0
        var r = 0
        while (r < input.size) {
            out[w++] = input[r]
            if (input[r] == 0xFF.toByte() && r + 1 < input.size && input[r + 1] == 0.toByte()) r++
            r++
        }
        return out.copyOf(w)
    }

    private fun readSyncsafe32(bytes: ByteArray, offset: Int): Int {
        if (offset + 4 > bytes.size) return -1
        val b0 = bytes[offset].toInt() and 0xFF
        val b1 = bytes[offset + 1].toInt() and 0xFF
        val b2 = bytes[offset + 2].toInt() and 0xFF
        val b3 = bytes[offset + 3].toInt() and 0xFF
        if ((b0 or b1 or b2 or b3) and 0x80 != 0) return -1
        return (b0 shl 21) or (b1 shl 14) or (b2 shl 7) or b3
    }

    private fun open(context: Context, uri: Uri): InputStream? =
        if (uri.scheme == "file") {
            uri.path?.let { File(it).takeIf(File::exists)?.inputStream() }
        } else {
            context.contentResolver.openInputStream(uri)
        }

    // ---- MP4 / M4A ----------------------------------------------------------

    /**
     * The `©lyr` atom's text, or this app's freeform one where it is present.
     *
     * Both live under `moov/udta/meta/ilst`, and the search is scoped to `moov`
     * rather than run over the file: a four-byte pattern turns up in audio data
     * often enough that scanning the whole thing would eventually read a frame
     * as a tag. Inside `moov` the same pattern is a tag or it is nothing.
     */
    private fun mp4(bytes: ByteArray): String? {
        val moov = topLevelBox(bytes, "moov") ?: return null
        // Exclusive, and deliberately so: the lyrics are the last item written
        // into `ilst`, so their value ends exactly on `moov`'s own end — an
        // inclusive bound here rejects the one atom this is looking for.
        val end = moov.last + 1
        return ilstText(bytes, moov.first, end, freeform = true)
            ?: ilstText(bytes, moov.first, end, freeform = false)
    }

    /**
     * Searches a tail slice of a large MP4 file for a complete late `moov` box.
     */
    private fun mp4Tail(tail: ByteArray): String? {
        val moov = findLateMoov(tail) ?: return null
        val end = moov.last + 1
        return ilstText(tail, moov.first, end, freeform = true)
            ?: ilstText(tail, moov.first, end, freeform = false)
    }

    internal fun findLateMoov(bytes: ByteArray): IntRange? {
        val marker = "moov".toByteArray(Charsets.ISO_8859_1)
        var from = 4
        while (true) {
            val at = bytes.indexOf(marker, from, bytes.size) ?: return null
            val boxStart = at - 4
            val declared = readU32(bytes, boxStart)
            val size = if (declared == 1L && boxStart + 16 <= bytes.size) {
                readU64(bytes, boxStart + 8)
            } else {
                declared
            }
            if (size >= 16L && boxStart + size <= bytes.size) {
                return boxStart until (boxStart + size).toInt()
            }
            from = at + 4
        }
    }

    /**
     * The bounds of a top-level box, without walking into it.
     *
     * `moov` is not required to come before the audio — a file written without
     * the faststart pass puts it after `mdat` — so this steps box to box rather
     * than assuming a position.
     */
    private fun topLevelBox(bytes: ByteArray, type: String): IntRange? {
        var pos = 0
        while (pos + 8 <= bytes.size) {
            val declared = readU32(bytes, pos)
            var headerLen = 8
            var size = declared
            if (declared == 1L) {
                if (pos + 16 > bytes.size) return null
                size = readU64(bytes, pos + 8)
                headerLen = 16
            } else if (declared == 0L) {
                size = (bytes.size - pos).toLong()
            }
            if (size < headerLen || size > Int.MAX_VALUE) return null
            val end = (pos + size).toInt().coerceAtMost(bytes.size)
            if (String(bytes, pos + 4, 4, Charsets.ISO_8859_1) == type) return pos until end
            pos += size.toInt()
        }
        return null
    }

    /**
     * The text of the lyrics item inside [within].
     *
     * [freeform] picks which of the two: this app's `----` item, whose name is
     * carried in a `name` box beside the value, or the standard `©lyr`, whose
     * four-byte type *is* the name. They are stored differently enough that one
     * search cannot find both.
     */
    private fun ilstText(bytes: ByteArray, from: Int, endExclusive: Int, freeform: Boolean): String? {
        val marker = if (freeform) WORD_LYRICS_FIELD.toByteArray(Charsets.UTF_8) else LYR_ATOM
        var at = from
        while (true) {
            val found = bytes.indexOf(marker, at, endExclusive) ?: return null
            // The value is the first `data` box after the name, in both layouts:
            // a freeform item is mean/name/data, a standard one is type/data.
            val data = bytes.indexOf(DATA_ATOM, found, endExclusive) ?: return null
            dataText(bytes, data, endExclusive)?.let { return it }
            at = found + marker.size
        }
    }

    /**
     * An iTunes `data` box's payload as text.
     *
     * The box is version/flags(4) + locale(4) + the value, and the length in
     * front of it is what says where the value stops — a lyric sheet has
     * newlines in it and nothing else terminates it.
     */
    private fun dataText(bytes: ByteArray, dataAt: Int, endExclusive: Int): String? {
        val start = dataAt - 4
        if (start < 0 || dataAt + 12 > endExclusive) return null
        val size = readU32(bytes, start).toInt()
        if (size <= 16 || start + size > endExclusive) return null
        // Type indicator 1 is UTF-8 text; a cover's 13/14 is the other thing a
        // `data` box holds, and decoding a JPEG as a string is not a lyric.
        if (readU32(bytes, dataAt + 4).toInt() != 1) return null
        return String(bytes, dataAt + 12, start + size - (dataAt + 12), Charsets.UTF_8)
    }

    // ---- FLAC ---------------------------------------------------------------

    /**
     * The `LYRICS` (or [WORD_LYRICS_FIELD]) comment out of the `VORBIS_COMMENT` block.
     *
     * Every length in the block is **little-endian** — it reuses Ogg Vorbis'
     * layout, which is the one part of FLAC that isn't big-endian.
     */
    private fun flac(bytes: ByteArray): String? {
        var pos = FLAC_MAGIC.size
        while (pos + 4 <= bytes.size) {
            val flags = bytes[pos].toInt() and 0xFF
            val length = ((bytes[pos + 1].toInt() and 0xFF) shl 16) or
                ((bytes[pos + 2].toInt() and 0xFF) shl 8) or
                (bytes[pos + 3].toInt() and 0xFF)
            val start = pos + 4
            if (start + length > bytes.size) return null
            if (flags and 0x7F == FLAC_VORBIS_COMMENT) {
                return vorbisComment(bytes, start, start + length)
            }
            if (flags and 0x80 != 0) return null
            pos = start + length
        }
        return null
    }

    private fun vorbisComment(bytes: ByteArray, start: Int, end: Int): String? {
        var pos = start
        fun u32(): Int? {
            if (pos + 4 > end) return null
            val v = (bytes[pos].toInt() and 0xFF) or ((bytes[pos + 1].toInt() and 0xFF) shl 8) or
                ((bytes[pos + 2].toInt() and 0xFF) shl 16) or ((bytes[pos + 3].toInt() and 0xFF) shl 24)
            pos += 4
            return v
        }
        val vendor = u32() ?: return null
        pos += vendor
        val count = u32() ?: return null
        var plain: String? = null
        repeat(count.coerceAtMost(4_096)) {
            val length = u32() ?: return plain
            if (length < 0 || pos + length > end) return plain
            val entry = String(bytes, pos, length, Charsets.UTF_8)
            pos += length
            val name = entry.substringBefore('=').uppercase()
            val value = entry.substringAfter('=', "")
            // This app's own field wins outright; the standard one is held in
            // case it turns out to be the only one there.
            if (name == WORD_LYRICS_FIELD && value.isNotBlank()) return value
            if (name == "LYRICS" && plain == null && value.isNotBlank()) plain = value
        }
        return plain
    }

    // ---- Matroska / WebM ----------------------------------------------------

    /**
     * The `LYRICS` SimpleTag's string.
     *
     * Scanned for rather than walked down to: the tags a download writes are
     * appended after everything else (see `WebmTagger`), so reaching them
     * properly would mean parsing the whole Segment — every cluster of audio —
     * to arrive at the last few hundred bytes. The name is matched inside a
     * `TagName` element and the value read out of the `TagString` that follows,
     * so this is looking at tag structure rather than guessing at loose bytes.
     */
    private fun matroska(bytes: ByteArray): String? {
        var plain: String? = null
        for (name in listOf(WORD_LYRICS_FIELD, "LYRICS")) {
            val needle = name.toByteArray(Charsets.US_ASCII)
            var from = 0
            while (true) {
                val at = bytes.indexOf(needle, from, bytes.size) ?: break
                from = at + needle.size
                // The name element's own header sits immediately in front of it:
                // id(2) + a one-byte length for a name this short.
                if (at < 3 || bytes[at - 3] != ID_TAGNAME[0] || bytes[at - 2] != ID_TAGNAME[1]) continue
                if ((bytes[at - 1].toInt() and 0x7F) != needle.size) continue
                val string = bytes.indexOf(ID_TAGSTRING, from, bytes.size) ?: continue
                val size = readVint(bytes, string + 2) ?: continue
                val valueAt = string + 2 + size.width
                if (size.value <= 0 || valueAt + size.value > bytes.size) continue
                val value = String(bytes, valueAt, size.value.toInt(), Charsets.UTF_8)
                if (value.isBlank()) continue
                if (name == WORD_LYRICS_FIELD) return value
                if (plain == null) plain = value
            }
        }
        return plain
    }

    private class Vint(val value: Long, val width: Int)

    /**
     * An EBML variable-length integer: the highest set bit of the first byte
     * gives the width, and the bits after it are the value.
     */
    private fun readVint(bytes: ByteArray, offset: Int): Vint? {
        if (offset >= bytes.size) return null
        val first = bytes[offset].toInt() and 0xFF
        if (first == 0) return null
        var width = 1
        var mask = 0x80
        while (first and mask == 0) {
            mask = mask shr 1
            width++
        }
        if (offset + width > bytes.size) return null
        var value = (first and mask.inv() and 0xFF).toLong()
        for (i in 1 until width) value = (value shl 8) or (bytes[offset + i].toLong() and 0xFF)
        return Vint(value, width)
    }

    // ---- Bytes --------------------------------------------------------------

    /** Reads up to [max] bytes, which is all of a normal file and a prefix of a huge one. */
    private fun InputStream.readAtMost(max: Int): ByteArray {
        val out = ByteArrayOutputStream(minOf(max, 1 shl 16))
        val buffer = ByteArray(1 shl 16)
        var total = 0
        while (total < max) {
            val read = read(buffer, 0, minOf(buffer.size, max - total))
            if (read <= 0) break
            out.write(buffer, 0, read)
            total += read
        }
        return out.toByteArray()
    }

    private fun ByteArray.startsWith(prefix: ByteArray): Boolean {
        if (size < prefix.size) return false
        return prefix.indices.all { this[it] == prefix[it] }
    }

    /** `ftyp` at offset 4 is what says "this is an MP4" — there is no leading magic. */
    private fun ByteArray.isMp4(): Boolean =
        size > 12 && this[4] == 'f'.code.toByte() && this[5] == 't'.code.toByte() &&
            this[6] == 'y'.code.toByte() && this[7] == 'p'.code.toByte()

    private fun ByteArray.indexOf(needle: ByteArray, from: Int, until: Int): Int? {
        if (needle.isEmpty()) return null
        val last = minOf(until, size) - needle.size
        var i = from.coerceAtLeast(0)
        outer@ while (i <= last) {
            for (j in needle.indices) {
                if (this[i + j] != needle[j]) {
                    i++
                    continue@outer
                }
            }
            return i
        }
        return null
    }

    private fun readU32(b: ByteArray, off: Int): Long =
        ((b[off].toLong() and 0xFF) shl 24) or ((b[off + 1].toLong() and 0xFF) shl 16) or
            ((b[off + 2].toLong() and 0xFF) shl 8) or (b[off + 3].toLong() and 0xFF)

    private fun readU64(b: ByteArray, off: Int): Long {
        var v = 0L
        for (i in 0 until 8) v = (v shl 8) or (b[off + i].toLong() and 0xFF)
        return v
    }

    private const val FLAC_VORBIS_COMMENT = 4
    private val ID3_MAGIC = "ID3".toByteArray(Charsets.US_ASCII)
    private val FLAC_MAGIC = "fLaC".toByteArray(Charsets.US_ASCII)
    private val MATROSKA_MAGIC = byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte())
    private val DATA_ATOM = "data".toByteArray(Charsets.ISO_8859_1)
    private val LYR_ATOM = byteArrayOf(0xA9.toByte()) + "lyr".toByteArray(Charsets.ISO_8859_1)
    private val ID_TAGNAME = byteArrayOf(0x45, 0xA3.toByte())
    private val ID_TAGSTRING = byteArrayOf(0x44, 0x87.toByte())
}
