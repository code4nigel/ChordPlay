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
package com.music.bitchord.data.spotify

import com.music.bitchord.data.model.Song

/**
 * Parsed row from an exported playlist CSV (such as Metrolist's
 * `Title,Artist,Album,YouTube Video ID` export).
 */
data class CsvPlaylistTrack(
    val title: String,
    val artist: String,
    val album: String? = null,
    val videoId: String? = null,
) {
    fun toDirectSong(): Song? {
        val id = videoId?.takeIf { it.isNotBlank() } ?: return null
        return Song(
            videoId = id,
            title = title.ifBlank { id },
            artist = artist,
            thumbnailUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
            albumName = album?.takeIf { it.isNotBlank() },
        )
    }
}

data class CsvPlaylistParseResult(
    val tracks: List<CsvPlaylistTrack>,
    val directSongCount: Int,
    val needsSearchCount: Int,
)

/**
 * Parses Metrolist and standard music playlist `.csv` exports.
 *
 * Metrolist exports playlists with header:
 * `Title,Artist,Album,YouTube Video ID`
 * and rows formatted with RFC-4180 doubled quotes (`""`), `; `-joined artists,
 * and a YouTube video ID in the fourth column.
 */
object CsvPlaylistParser {

    private val VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
    private val YOUTUBE_URL_REGEX = Regex(
        "(?:youtu\\.be/|youtube\\.com/(?:watch\\?(?:.*&)?v=|shorts/|embed/|live/)|music\\.youtube\\.com/watch\\?(?:.*&)?v=)([A-Za-z0-9_-]{11})",
        RegexOption.IGNORE_CASE,
    )

    fun parse(rawCsv: String): CsvPlaylistParseResult {
        val cleaned = rawCsv.removePrefix("\uFEFF")
        val records = parseCsvRecords(cleaned).filter { row -> row.any { it.isNotBlank() } }
        if (records.isEmpty()) {
            return CsvPlaylistParseResult(emptyList(), directSongCount = 0, needsSearchCount = 0)
        }

        val firstRowLower = records.first().map { it.trim().lowercase() }
        val mapping = detectHeaderMapping(firstRowLower)
        val dataRows = if (mapping.hasHeader) records.drop(1) else records

        val tracks = mutableListOf<CsvPlaylistTrack>()
        for (row in dataRows) {
            val title = row.getOrNull(mapping.titleIndex)?.trim().orEmpty()
            val artist = row.getOrNull(mapping.artistIndex)?.trim()
                ?.replace(Regex("\\s*;\\s*"), ", ")
                .orEmpty()
            val album = mapping.albumIndex?.let { idx -> row.getOrNull(idx)?.trim() }
                ?.takeIf { it.isNotBlank() }
            val rawVideoRef = mapping.videoIdIndex?.let { idx -> row.getOrNull(idx)?.trim() }.orEmpty()
            val videoId = extractVideoId(rawVideoRef)

            if (title.isBlank() && videoId == null) continue

            tracks.add(
                CsvPlaylistTrack(
                    title = title.ifBlank { videoId.orEmpty() },
                    artist = artist,
                    album = album,
                    videoId = videoId,
                ),
            )
        }

        val directCount = tracks.count { it.videoId != null }
        return CsvPlaylistParseResult(
            tracks = tracks,
            directSongCount = directCount,
            needsSearchCount = tracks.size - directCount,
        )
    }

    /**
     * Converts parsed CSV tracks into [Song] objects:
     * - Tracks that already have a YouTube video ID are converted directly.
     * - Tracks without a video ID are matched on YouTube Music via [SpotifyImporter.resolveToSongs].
     */
    suspend fun resolveTracksToSongs(
        tracks: List<CsvPlaylistTrack>,
        onSearchProgress: (completed: Int, total: Int) -> Unit = { _, _ -> },
    ): Pair<List<Song>, List<CsvPlaylistTrack>> {
        val directByIndex = mutableMapOf<Int, Song>()
        val toSearchIndices = mutableListOf<Int>()
        val toSearchQueries = mutableListOf<SpotifyImportTrack>()

        tracks.forEachIndexed { index, track ->
            val direct = track.toDirectSong()
            if (direct != null) {
                directByIndex[index] = direct
            } else if (track.title.isNotBlank()) {
                toSearchIndices.add(index)
                toSearchQueries.add(
                    SpotifyImportTrack(
                        title = track.title,
                        artist = track.artist,
                    ),
                )
            }
        }

        val matchedByIndex = mutableMapOf<Int, Song>()
        val unmatched = mutableListOf<CsvPlaylistTrack>()

        if (toSearchQueries.isNotEmpty()) {
            val (foundSongs, missed) = SpotifyImporter.resolveToSongs(toSearchQueries, onSearchProgress)
            val missedSet = missed.toSet()
            var foundCursor = 0
            toSearchIndices.forEachIndexed { i, originalIndex ->
                val query = toSearchQueries[i]
                if (query in missedSet) {
                    unmatched.add(tracks[originalIndex])
                } else {
                    val song = foundSongs.getOrNull(foundCursor++)
                    if (song != null) {
                        matchedByIndex[originalIndex] = song
                    } else {
                        unmatched.add(tracks[originalIndex])
                    }
                }
            }
        }

        val orderedSongs = buildList {
            for (i in tracks.indices) {
                val song = directByIndex[i] ?: matchedByIndex[i]
                if (song != null) add(song)
            }
        }.distinctBy { it.videoId }

        return orderedSongs to unmatched
    }

    internal fun extractVideoId(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (VIDEO_ID_REGEX.matches(trimmed)) return trimmed
        return YOUTUBE_URL_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
    }

    private data class ColumnMapping(
        val hasHeader: Boolean,
        val titleIndex: Int,
        val artistIndex: Int,
        val albumIndex: Int?,
        val videoIdIndex: Int?,
    )

    private fun detectHeaderMapping(firstRowLower: List<String>): ColumnMapping {
        val titleIdx = firstRowLower.indexOfFirst {
            it in setOf("title", "song", "track", "track name", "song name", "name")
        }
        val artistIdx = firstRowLower.indexOfFirst {
            it in setOf("artist", "artists", "artist name", "artist name(s)", "author")
        }
        val albumIdx = firstRowLower.indexOfFirst {
            it in setOf("album", "album name")
        }.takeIf { it >= 0 }
        val videoIdx = firstRowLower.indexOfFirst {
            it in setOf(
                "youtube video id",
                "video id",
                "videoid",
                "youtube id",
                "youtube url",
                "url",
                "id",
            )
        }.takeIf { it >= 0 }

        if (titleIdx >= 0 || artistIdx >= 0 || videoIdx != null) {
            return ColumnMapping(
                hasHeader = true,
                titleIndex = if (titleIdx >= 0) titleIdx else 0,
                artistIndex = if (artistIdx >= 0) artistIdx else 1,
                albumIndex = albumIdx,
                videoIdIndex = videoIdx,
            )
        }

        // Default to Metrolist's 4-column layout: Title, Artist, Album, YouTube Video ID
        return ColumnMapping(
            hasHeader = false,
            titleIndex = 0,
            artistIndex = 1,
            albumIndex = if (firstRowLower.size >= 3) 2 else null,
            videoIdIndex = if (firstRowLower.size >= 4) 3 else null,
        )
    }

    /**
     * RFC-4180 CSV record parser supporting quoted commas, escaped `""` quotes,
     * and embedded newlines inside quoted fields.
     */
    internal fun parseCsvRecords(input: String): List<List<String>> {
        val records = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < input.length) {
            val c = input[i]
            when {
                inQuotes -> {
                    if (c == '"') {
                        if (i + 1 < input.length && input[i + 1] == '"') {
                            field.append('"')
                            i += 2
                            continue
                        } else {
                            inQuotes = false
                        }
                    } else {
                        field.append(c)
                    }
                }
                c == '"' -> inQuotes = true
                c == ',' -> {
                    currentRow.add(field.toString())
                    field.setLength(0)
                }
                c == '\r' -> {
                    if (i + 1 < input.length && input[i + 1] == '\n') i++
                    currentRow.add(field.toString())
                    field.setLength(0)
                    records.add(currentRow.toList())
                    currentRow.clear()
                }
                c == '\n' -> {
                    currentRow.add(field.toString())
                    field.setLength(0)
                    records.add(currentRow.toList())
                    currentRow.clear()
                }
                else -> field.append(c)
            }
            i++
        }
        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            records.add(currentRow.toList())
        }
        return records
    }
}
