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
package com.music.bitchord.ui.screens

import com.music.bitchord.data.model.BrowseItem
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.spotify.LocalPlaylist
import com.music.bitchord.download.DownloadedCollection
import com.music.bitchord.playback.QueueBuilder
import java.util.Locale

/** Filter chips shown when Search runs in Offline Mode or without connectivity. */
val OFFLINE_SEARCH_FILTERS: List<SearchFilter> = listOf(
    SearchFilter.ALL,
    SearchFilter.SONGS,
    SearchFilter.PLAYLISTS,
)

/**
 * Pure Kotlin projection output for Offline Search.
 *
 * Contains the heterogeneous [rows] for `SearchScreen`, resolved [songs] and [playlists],
 * provenance badges (`Downloaded`, `Local`, `Cached`) keyed for UI rendering, and local
 * query suggestions derived without network calls.
 */
data class OfflineSearchProjectionResult(
    val rows: List<SearchResult> = emptyList(),
    val songs: List<Song> = emptyList(),
    val playlists: List<OnDevicePlaylistEntry> = emptyList(),
    val songBadges: Map<String, OfflineSearchBadge> = emptyMap(),
    val browseBadges: Map<String, OfflineSearchBadge> = emptyMap(),
    val suggestions: List<String> = emptyList(),
)

/**
 * Pure Kotlin direct-playback queue built from Offline Search song hits, starting cleanly
 * at [startIndex] without triggering an online YouTube radio station.
 */
data class OfflineSearchQueueResult(
    val songs: List<Song>,
    val startIndex: Int,
)

private data class BadgedSongCandidate(
    val song: Song,
    val badge: OfflineSearchBadge,
)

/**
 * Projects an offline search across downloaded songs, permitted local audio files,
 * completely cached songs (filtering out incomplete partial cache entries), and
 * downloaded/local playlists.
 *
 * Deduplicates overlapping tracks with priority `Downloaded > Local > Cached`.
 */
fun projectOfflineSearch(
    query: String,
    filter: SearchFilter = SearchFilter.ALL,
    onDeviceEntries: List<OnDeviceSongEntry>,
    hasLocalPermission: Boolean = true,
    cachedSongs: List<Song> = emptyList(),
    completeCachedMediaIds: Set<String> = emptySet(),
    downloadedCollections: List<DownloadedCollection> = emptyList(),
    localPlaylists: List<LocalPlaylist> = emptyList(),
): OfflineSearchProjectionResult {
    val term = query.trim()
    if (term.isEmpty()) return OfflineSearchProjectionResult()

    val pool = buildDeduplicatedOfflineSongPool(
        onDeviceEntries = onDeviceEntries,
        hasLocalPermission = hasLocalPermission,
        cachedSongs = cachedSongs,
        completeCachedMediaIds = completeCachedMediaIds,
    )

    val matchedSongCandidates = pool
        .filter { it.song.matchesSearch(term) }
        .sortedWith(
            compareBy<BadgedSongCandidate> { songMatchRank(it.song, term) }
                .thenBy { it.badge.ordinal }
                .thenBy { it.song.title.lowercase(Locale.ROOT) }
                .thenBy { it.song.artist.lowercase(Locale.ROOT) },
        )

    val matchedPlaylists = unifyOnDevicePlaylists(
        downloadedCollections = downloadedCollections,
        localPlaylists = localPlaylists,
        sourceFilter = OnDeviceSourceFilter.ALL,
        searchQuery = term,
    )

    val includeSongs = filter == SearchFilter.ALL || filter == SearchFilter.SONGS
    val includePlaylists = filter == SearchFilter.ALL || filter == SearchFilter.PLAYLISTS

    val finalSongs = if (includeSongs) matchedSongCandidates.map { it.song } else emptyList()
    val finalSongBadges = if (includeSongs) {
        matchedSongCandidates.associate { offlineSearchSongKey(it.song) to it.badge }
    } else {
        emptyMap()
    }

    val finalPlaylists = if (includePlaylists) matchedPlaylists else emptyList()
    val finalBrowseBadges = if (includePlaylists) {
        matchedPlaylists.associate { entry ->
            entry.browseId to when (entry.source) {
                OnDevicePlaylistSource.DOWNLOADED -> OfflineSearchBadge.DOWNLOADED
                OnDevicePlaylistSource.LOCAL -> OfflineSearchBadge.LOCAL
            }
        }
    } else {
        emptyMap()
    }

    val songRows = finalSongs.map { SearchResult.Track(it) }
    val playlistRows = finalPlaylists.map { entry ->
        SearchResult.Browse(
            BrowseItem(
                browseId = entry.browseId,
                title = entry.title,
                subtitle = entry.subtitle,
                thumbnailUrl = entry.thumbnailUrl,
                type = BrowseType.PLAYLIST,
            ),
        )
    }

    val suggestions = buildLocalSuggestions(
        term = term,
        matchedSongs = matchedSongCandidates.map { it.song },
        matchedPlaylists = matchedPlaylists,
    )

    return OfflineSearchProjectionResult(
        rows = songRows + playlistRows,
        songs = finalSongs,
        playlists = finalPlaylists,
        songBadges = finalSongBadges,
        browseBadges = finalBrowseBadges,
        suggestions = suggestions,
    )
}

/**
 * Convenience overload accepting separate [downloadedSongs] and [localSongs] lists, merging
 * and deduplicating them before projecting the offline search result.
 */
fun projectOfflineSearch(
    query: String,
    filter: SearchFilter = SearchFilter.ALL,
    downloadedSongs: List<Song>,
    localSongs: List<Song>,
    hasLocalPermission: Boolean = true,
    cachedSongs: List<Song> = emptyList(),
    completeCachedMediaIds: Set<String> = emptySet(),
    downloadedCollections: List<DownloadedCollection> = emptyList(),
    localPlaylists: List<LocalPlaylist> = emptyList(),
): OfflineSearchProjectionResult {
    val mergedEntries = mergeOnDeviceSongs(
        downloadedSongs = downloadedSongs,
        localSongs = if (hasLocalPermission) localSongs else emptyList(),
    )
    return projectOfflineSearch(
        query = query,
        filter = filter,
        onDeviceEntries = mergedEntries,
        hasLocalPermission = hasLocalPermission,
        cachedSongs = cachedSongs,
        completeCachedMediaIds = completeCachedMediaIds,
        downloadedCollections = downloadedCollections,
        localPlaylists = localPlaylists,
    )
}

/**
 * Builds a direct on-device playback queue from [matchingSongs] starting at [tappedIndex],
 * deduplicating tracks while preserving the tapped song as the active index.
 */
fun buildOfflineSearchQueue(
    matchingSongs: List<Song>,
    tappedIndex: Int,
    fallbackSongs: List<Song> = emptyList(),
): OfflineSearchQueueResult {
    if (matchingSongs.isEmpty() && fallbackSongs.isEmpty()) {
        return OfflineSearchQueueResult(songs = emptyList(), startIndex = 0)
    }
    if (matchingSongs.isEmpty()) {
        return OfflineSearchQueueResult(
            songs = deduplicateQueueSongs(fallbackSongs),
            startIndex = 0,
        )
    }
    val safeTapped = tappedIndex.coerceIn(matchingSongs.indices)
    val tappedSong = matchingSongs[safeTapped]
    val dedupPrimary = deduplicateQueueSongs(matchingSongs)
    val seenKeys = dedupPrimary.mapTo(HashSet()) { offlineSearchSongKey(it) }
    val seenIds = dedupPrimary.mapNotNullTo(HashSet()) { it.videoId.takeIf(String::isNotBlank) }
    val extra = deduplicateQueueSongs(fallbackSongs).filter { candidate ->
        offlineSearchSongKey(candidate) !in seenKeys &&
            (candidate.videoId.isBlank() || candidate.videoId !in seenIds)
    }
    val queue = dedupPrimary + extra
    val tappedKey = offlineSearchSongKey(tappedSong)
    val resolvedIndex = queue.indexOfFirst {
        offlineSearchSongKey(it) == tappedKey ||
            (tappedSong.videoId.isNotBlank() && it.videoId == tappedSong.videoId)
    }.coerceAtLeast(0)
    return OfflineSearchQueueResult(
        songs = queue,
        startIndex = resolvedIndex,
    )
}

private fun buildDeduplicatedOfflineSongPool(
    onDeviceEntries: List<OnDeviceSongEntry>,
    hasLocalPermission: Boolean,
    cachedSongs: List<Song>,
    completeCachedMediaIds: Set<String>,
): List<BadgedSongCandidate> {
    val result = mutableListOf<BadgedSongCandidate>()
    val seenVideoIds = HashSet<String>()
    val seenCanonicalKeys = HashSet<String>()
    val acceptedSongs = mutableListOf<Song>()

    fun tryAdd(song: Song, badge: OfflineSearchBadge) {
        if (song.isLive) return
        val id = song.videoId.trim()
        if (id.isNotEmpty() && id in seenVideoIds) return
        val canonicalKeys = canonicalOnDeviceKeys(song)
        if (canonicalKeys.any { it in seenCanonicalKeys }) return
        if (acceptedSongs.any { existing ->
                existing.artist.isNotBlank() &&
                    song.artist.isNotBlank() &&
                    QueueBuilder.isSameRecording(existing, song)
            }
        ) {
            return
        }
        if (id.isNotEmpty()) seenVideoIds += id
        seenCanonicalKeys += canonicalKeys
        acceptedSongs += song
        result += BadgedSongCandidate(song = song, badge = badge)
    }

    // 1. ChordPlay downloaded tracks (highest priority)
    for (entry in onDeviceEntries) {
        if (entry.isDownloaded) {
            tryAdd(entry.song, OfflineSearchBadge.DOWNLOADED)
        }
    }

    // 2. Permitted external local audio files
    if (hasLocalPermission) {
        for (entry in onDeviceEntries) {
            if (!entry.isDownloaded && entry.isLocal) {
                tryAdd(entry.song, OfflineSearchBadge.LOCAL)
            }
        }
    }

    // 3. Completely cached songs only (partial cache entries must never appear)
    if (completeCachedMediaIds.isNotEmpty()) {
        for (cached in cachedSongs) {
            if (cached.videoId.isNotBlank() && cached.videoId in completeCachedMediaIds) {
                tryAdd(cached, OfflineSearchBadge.CACHED)
            }
        }
    }

    return result
}

private fun deduplicateQueueSongs(songs: List<Song>): List<Song> {
    if (songs.size <= 1) return songs
    val out = ArrayList<Song>(songs.size)
    val seenKeys = HashSet<String>(songs.size)
    val seenIds = HashSet<String>(songs.size)
    for (song in songs) {
        val key = offlineSearchSongKey(song)
        val id = song.videoId.trim()
        if (!seenKeys.add(key)) continue
        if (id.isNotEmpty() && !seenIds.add(id)) continue
        out += song
    }
    return out
}

private fun songMatchRank(song: Song, term: String): Int = when {
    song.title.equals(term, ignoreCase = true) -> 0
    song.title.startsWith(term, ignoreCase = true) -> 1
    song.title.contains(term, ignoreCase = true) -> 2
    song.artist.contains(term, ignoreCase = true) -> 3
    else -> 4
}

private fun buildLocalSuggestions(
    term: String,
    matchedSongs: List<Song>,
    matchedPlaylists: List<OnDevicePlaylistEntry>,
): List<String> {
    val candidates = LinkedHashSet<String>()
    for (song in matchedSongs) {
        if (song.title.contains(term, ignoreCase = true)) candidates += song.title
        if (song.artist.contains(term, ignoreCase = true)) candidates += song.artist
        if (candidates.size >= MAX_LOCAL_SUGGESTIONS) break
    }
    if (candidates.size < MAX_LOCAL_SUGGESTIONS) {
        for (playlist in matchedPlaylists) {
            if (playlist.title.contains(term, ignoreCase = true)) candidates += playlist.title
            if (candidates.size >= MAX_LOCAL_SUGGESTIONS) break
        }
    }
    return candidates
        .filterNot { it.equals(term, ignoreCase = true) }
        .take(MAX_LOCAL_SUGGESTIONS)
}

private const val MAX_LOCAL_SUGGESTIONS = 6
