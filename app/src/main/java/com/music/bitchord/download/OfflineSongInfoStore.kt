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

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.music.bitchord.data.DebugLog as Log
import com.music.bitchord.data.SongInfo
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.AppSettings
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Serializable sidecar payload saved alongside downloaded tracks so Song Info
 * (album, release date/year, counts, and original YouTube `videoId`) remains
 * available completely offline.
 */
@Serializable
data class OfflineSongInfoPayload(
    val videoId: String,
    val title: String = "",
    val artist: String = "",
    val album: String? = null,
    val albumId: String? = null,
    val releaseDate: String? = null,
    val releaseYear: String? = null,
    val views: String? = null,
    val likes: String? = null,
    val comments: String? = null,
) {
    fun toSongInfo(): SongInfo = SongInfo(
        album = album?.takeIf { it.isNotBlank() },
        releaseYear = releaseYear?.takeIf { it.isNotBlank() },
        releaseDate = releaseDate?.takeIf { it.isNotBlank() },
        views = views?.takeIf { it.isNotBlank() },
        likes = likes?.takeIf { it.isNotBlank() },
        comments = comments?.takeIf { it.isNotBlank() },
        failed = false,
    )
}

/**
 * Persists and reads offline Song Info JSON sidecars:
 * - App-private copy at `filesDir/downloads/info/<videoId>.json` (always written).
 * - Public/custom bundle copy at `Downloads/Info/<stem>.json` (when custom download
 *   location is enabled, routed via [DownloadStore.writeCompanionFile]).
 */
object OfflineSongInfoStore {

    private const val TAG = "ChordPlay"
    private const val PRIVATE_SUBDIR = "downloads/info"
    private const val MIME_JSON = "application/json"
    private const val MAX_INFO_BYTES = 256 * 1024L

    private val ILLEGAL_ID_CHARS = Regex("""[\\/:*?"<>|\x00-\x1F]""")

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    internal fun encode(payload: OfflineSongInfoPayload): String =
        json.encodeToString(OfflineSongInfoPayload.serializer(), payload)

    internal fun decode(raw: String): OfflineSongInfoPayload? =
        runCatching {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return@runCatching null
            json.decodeFromString(OfflineSongInfoPayload.serializer(), trimmed)
                .takeIf { it.videoId.isNotBlank() || it.title.isNotBlank() || it.album != null }
        }.getOrNull()

    internal fun fromSongAndInfo(
        song: Song,
        info: SongInfo?,
        existing: OfflineSongInfoPayload? = null,
    ): OfflineSongInfoPayload = OfflineSongInfoPayload(
        videoId = song.videoId.ifBlank { existing?.videoId.orEmpty() },
        title = song.title.ifBlank { existing?.title.orEmpty() },
        artist = song.artist.ifBlank { existing?.artist.orEmpty() },
        album = info?.album?.takeIf { it.isNotBlank() }
            ?: song.albumName?.takeIf { it.isNotBlank() }
            ?: existing?.album?.takeIf { it.isNotBlank() },
        albumId = song.albumId?.takeIf { it.isNotBlank() }
            ?: existing?.albumId?.takeIf { it.isNotBlank() },
        releaseDate = info?.releaseDate?.takeIf { it.isNotBlank() }
            ?: existing?.releaseDate?.takeIf { it.isNotBlank() },
        releaseYear = info?.releaseYear?.takeIf { it.isNotBlank() }
            ?: existing?.releaseYear?.takeIf { it.isNotBlank() },
        views = info?.views?.takeIf { it.isNotBlank() }
            ?: existing?.views?.takeIf { it.isNotBlank() },
        likes = info?.likes?.takeIf { it.isNotBlank() }
            ?: existing?.likes?.takeIf { it.isNotBlank() },
        comments = info?.comments?.takeIf { it.isNotBlank() }
            ?: existing?.comments?.takeIf { it.isNotBlank() },
    )

    /**
     * Resolves candidate sibling `../Info/<stem>.json` files for a downloaded audio
     * file stored inside an organized `Audio/` folder.
     */
    internal fun candidateSiblingInfoFiles(
        audioFile: File,
        stemOverride: String? = null,
    ): List<File> {
        val parentDir = audioFile.parentFile ?: return emptyList()
        if (!parentDir.name.equals(DownloadStore.SUBFOLDER_AUDIO, ignoreCase = true)) {
            return emptyList()
        }
        val bundleRoot = parentDir.parentFile ?: return emptyList()
        val infoDir = File(bundleRoot, DownloadStore.SUBFOLDER_INFO)
        val stems = buildList {
            audioFile.nameWithoutExtension.takeIf { it.isNotBlank() }?.let(::add)
            stemOverride?.takeIf { it.isNotBlank() }?.let(::add)
        }.distinct()
        return stems.map { File(infoDir, "$it.json") }
    }

    /** Pure filesystem helper used by JVM tests and `file://` lookups. */
    internal fun readPayloadFromAudioFile(
        audioFile: File,
        stemOverride: String? = null,
    ): OfflineSongInfoPayload? {
        for (candidate in candidateSiblingInfoFiles(audioFile, stemOverride)) {
            readPayloadFromFile(candidate)?.let { return it }
        }
        return null
    }

    internal fun readPayloadFromFile(file: File): OfflineSongInfoPayload? = runCatching {
        if (!file.isFile || file.length() !in 1..MAX_INFO_BYTES) return@runCatching null
        decode(file.readText(Charsets.UTF_8))
    }.getOrNull()

    private fun safeIdFileName(videoId: String): String {
        val cleaned = videoId.trim().replace(ILLEGAL_ID_CHARS, "_")
        return "${cleaned.ifEmpty { "unknown" }}.json"
    }

    private fun privateInfoDir(context: Context): File = File(context.filesDir, PRIVATE_SUBDIR)

    /**
     * Saves offline Song Info for [song]. Never throws so callers can run it as a
     * best-effort sidecar step after audio download completion.
     */
    fun save(context: Context, song: Song, info: SongInfo?): Boolean = runCatching {
        val existing = loadByVideoId(context, song.videoId)
        val payload = fromSongAndInfo(song, info, existing)
        val bytes = encode(payload).toByteArray(Charsets.UTF_8)

        // 1. Always keep app-private copy keyed by videoId.
        if (song.videoId.isNotBlank()) {
            val dir = privateInfoDir(context)
            if (!dir.exists() && !dir.mkdirs()) error("Could not create ${dir.path}")
            val target = File(dir, safeIdFileName(song.videoId))
            val part = File(dir, ".${target.name}.part")
            try {
                part.writeBytes(bytes)
                if (!part.renameTo(target)) {
                    part.copyTo(target, overwrite = true)
                }
            } finally {
                part.delete()
            }
        }

        // 2. When custom/device download location is enabled, save clean <stem>.json in Downloads/Info/.
        if (AppSettings.saveToCustomDownloadLocation.value) {
            val stem = DownloadStore.stemFor(song)
            DownloadStore.writeCompanionFile(
                context = context,
                subfolderName = DownloadStore.SUBFOLDER_INFO,
                fileName = "$stem.json",
                mimeType = MIME_JSON,
                bytes = bytes,
            )
        }
        true
    }.onFailure {
        Log.w(TAG, "could not save offline song info for ${song.videoId}: ${it.message}")
    }.getOrDefault(false)

    fun loadByVideoId(context: Context, videoId: String): OfflineSongInfoPayload? {
        if (videoId.isBlank()) return null
        val file = File(privateInfoDir(context), safeIdFileName(videoId))
        return readPayloadFromFile(file)
    }

    /**
     * Looks up the full persisted payload for [song] from app-private storage,
     * sibling `../Info/<stem>.json` (both `file://` and SAF tree URIs), or the
     * default custom public `Downloads/Info/` MediaStore bundle.
     */
    fun loadPayloadForSong(context: Context, song: Song): OfflineSongInfoPayload? = runCatching {
        // 1. App-private lookup by videoId.
        loadByVideoId(context, song.videoId)?.let { return@runCatching it }

        val stem = DownloadStore.stemFor(song)
        val candidateStems = LinkedHashSet<String>()

        // 2. Sibling ../Info/<stem>.json for file:// paths (or MediaStore rows exposing localPath).
        val filePath = song.localPath?.takeIf { it.isNotBlank() }
            ?: song.localUri?.takeIf { it.startsWith("file:", ignoreCase = true) }
                ?.let { runCatching { Uri.parse(it).path }.getOrNull() }
        if (!filePath.isNullOrBlank()) {
            val audioFile = File(filePath)
            audioFile.nameWithoutExtension.takeIf { it.isNotBlank() }?.let(candidateStems::add)
            readPayloadFromAudioFile(audioFile, stemOverride = stem)?.let { return@runCatching it }
        }
        stem.takeIf { it.isNotBlank() }?.let(candidateStems::add)

        // 3. SAF tree sibling ../Info/<stem>.json when localUri is inside a tree URI.
        val localUriString = song.localUri
        if (!localUriString.isNullOrBlank()) {
            val parsedUri = runCatching { Uri.parse(localUriString) }.getOrNull()
            if (parsedUri != null && DocumentsContract.isTreeUri(parsedUri)) {
                DownloadStore.safDocumentStem(context, parsedUri)?.let(candidateStems::add)
                for (candidateStem in candidateStems) {
                    DownloadStore.readSafCompanionFile(
                        context = context,
                        treeOrDocUri = parsedUri,
                        subfolderName = DownloadStore.SUBFOLDER_INFO,
                        fileName = "$candidateStem.json",
                    )?.let { bytes ->
                        decode(bytes.decodeToString())?.let { return@runCatching it }
                    }
                }
            }

            // 4. Default public bundle fallback (e.g. MediaStore.Downloads after reinstall).
            for (candidateStem in candidateStems) {
                DownloadStore.readCompanionFile(
                    context = context,
                    subfolderName = DownloadStore.SUBFOLDER_INFO,
                    fileName = "$candidateStem.json",
                )?.let { bytes ->
                    decode(bytes.decodeToString())?.let { return@runCatching it }
                }
            }
        }
        null
    }.onFailure {
        Log.w(TAG, "could not read offline song info for ${song.videoId}: ${it.message}")
    }.getOrNull()

    fun loadForSong(context: Context, song: Song): SongInfo? =
        loadPayloadForSong(context, song)?.toSongInfo()
}
