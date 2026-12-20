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

import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.spotify.LocalPlaylist
import com.music.bitchord.download.DownloadedCollection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineSearchProjectionTest {

    @Test
    fun projectOfflineSearch_matchesDownloadsPermittedLocalCompleteCacheAndPlaylists() {
        val downloaded = Song(
            videoId = "yt_dl_1",
            title = "Midnight City",
            artist = "M83",
            thumbnailUrl = "https://img.example/m83.jpg",
            albumName = "Hurry Up",
            localUri = "content://media/external/audio/media/10",
            localPath = "/storage/emulated/0/Music/ChordPlay/Midnight City.m4a",
        )
        val local = Song(
            videoId = "content://media/external/audio/media/20",
            title = "Midnight Acoustic",
            artist = "Home Studio",
            thumbnailUrl = null,
            albumName = "Rough Demos",
            localUri = "content://media/external/audio/media/20",
            localPath = "/storage/emulated/0/Music/Rough Demos/Midnight Acoustic.flac",
        )
        val completeCached = Song(
            videoId = "yt_cache_complete",
            title = "Midnight Mirage",
            artist = "Synthwave",
            thumbnailUrl = "https://img.example/cache.jpg",
            albumName = "Neon",
        )
        val partialCached = Song(
            videoId = "yt_cache_partial",
            title = "Midnight Partial Stream",
            artist = "Incomplete",
            thumbnailUrl = null,
        )
        val downloadedPlaylist = DownloadedCollection(
            id = "PL_MIDNIGHT",
            title = "Midnight Drive",
            subtitle = "YouTube Music",
            thumbnailUrl = "https://img.example/pl.jpg",
            playlist = true,
            songs = listOf(downloaded),
        )
        val localPlaylist = LocalPlaylist(
            id = "sp_local_77",
            title = "Midnight Mixtape",
            songs = listOf(local),
        )

        val result = projectOfflineSearch(
            query = "midnight",
            filter = SearchFilter.ALL,
            downloadedSongs = listOf(downloaded),
            localSongs = listOf(local),
            hasLocalPermission = true,
            cachedSongs = listOf(completeCached, partialCached),
            completeCachedMediaIds = setOf("yt_cache_complete"),
            downloadedCollections = listOf(downloadedPlaylist),
            localPlaylists = listOf(localPlaylist),
        )

        // Complete cached track appears; incomplete partial cache entry is excluded.
        // Priority order among equal prefix matches: Downloaded > Local > Cached.
        assertEquals(
            listOf("Midnight City", "Midnight Acoustic", "Midnight Mirage"),
            result.songs.map { it.title },
        )
        assertFalse(result.songs.any { it.videoId == "yt_cache_partial" })

        assertEquals(
            OfflineSearchBadge.LOCAL,
            result.songBadges[offlineSearchSongKey(local)],
        )
        assertEquals(
            OfflineSearchBadge.DOWNLOADED,
            result.songBadges[offlineSearchSongKey(downloaded)],
        )
        assertEquals(
            OfflineSearchBadge.CACHED,
            result.songBadges[offlineSearchSongKey(completeCached)],
        )

        assertEquals(
            listOf("Midnight Drive", "Midnight Mixtape"),
            result.playlists.map { it.title },
        )
        assertEquals(
            OfflineSearchBadge.DOWNLOADED,
            result.browseBadges["local:playlist:PL_MIDNIGHT"],
        )
        assertEquals(
            OfflineSearchBadge.LOCAL,
            result.browseBadges["local:playlist:sp_local_77"],
        )

        val trackRows = result.rows.filterIsInstance<SearchResult.Track>()
        val browseRows = result.rows.filterIsInstance<SearchResult.Browse>()
        assertEquals(3, trackRows.size)
        assertEquals(2, browseRows.size)
        assertTrue(browseRows.all { it.item.type == BrowseType.PLAYLIST })
    }

    @Test
    fun projectOfflineSearch_deduplicatesWithPriorityDownloadedOverLocalOverCached() {
        val sharedUri = "content://media/external/audio/media/42"
        val sharedPath = "/storage/emulated/0/Music/ChordPlay/Neon Lights.m4a"
        val downloaded = Song(
            videoId = "yt_neon",
            title = "Neon Lights",
            artist = "Digitalism",
            thumbnailUrl = "https://img.example/dl.jpg",
            localUri = sharedUri,
            localPath = sharedPath,
        )
        val duplicateLocal = Song(
            videoId = sharedUri,
            title = "Neon Lights",
            artist = "Digitalism",
            thumbnailUrl = null,
            localUri = sharedUri,
            localPath = sharedPath,
        )
        val duplicateCached = Song(
            videoId = "yt_neon",
            title = "Neon Lights",
            artist = "Digitalism",
            thumbnailUrl = "https://img.example/cache.jpg",
        )
        val localOnly = Song(
            videoId = "content://media/external/audio/media/99",
            title = "Neon Echoes",
            artist = "Indie",
            thumbnailUrl = null,
            localUri = "content://media/external/audio/media/99",
            localPath = "/storage/emulated/0/Music/Neon Echoes.mp3",
        )
        val cachedMatchingLocal = Song(
            videoId = "yt_echoes",
            title = "Neon Echoes",
            artist = "Indie",
            thumbnailUrl = null,
        )

        val result = projectOfflineSearch(
            query = "NEON",
            filter = SearchFilter.SONGS,
            downloadedSongs = listOf(downloaded),
            localSongs = listOf(duplicateLocal, localOnly),
            hasLocalPermission = true,
            cachedSongs = listOf(duplicateCached, cachedMatchingLocal),
            completeCachedMediaIds = setOf("yt_neon", "yt_echoes"),
        )

        assertEquals(2, result.songs.size)
        assertEquals(listOf("yt_neon", "content://media/external/audio/media/99"), result.songs.map { it.videoId })
        assertEquals(
            OfflineSearchBadge.DOWNLOADED,
            result.songBadges[offlineSearchSongKey(result.songs[0])],
        )
        assertEquals(
            OfflineSearchBadge.LOCAL,
            result.songBadges[offlineSearchSongKey(result.songs[1])],
        )
    }

    @Test
    fun projectOfflineSearch_excludesUnpermittedLocalFilesWhenStoragePermissionMissing() {
        val downloaded = Song(
            videoId = "yt_1",
            title = "Aurora",
            artist = "Artist A",
            thumbnailUrl = null,
            localUri = "content://media/external/audio/media/1",
        )
        val externalLocal = Song(
            videoId = "content://media/external/audio/media/2",
            title = "Aurora Field Recording",
            artist = "Artist B",
            thumbnailUrl = null,
            localUri = "content://media/external/audio/media/2",
        )
        val cached = Song(
            videoId = "yt_cached_2",
            title = "Aurora Nights",
            artist = "Artist C",
            thumbnailUrl = null,
        )

        val result = projectOfflineSearch(
            query = "aurora",
            downloadedSongs = listOf(downloaded),
            localSongs = listOf(externalLocal),
            hasLocalPermission = false,
            cachedSongs = listOf(cached),
            completeCachedMediaIds = setOf("yt_cached_2"),
        )

        assertEquals(listOf("Aurora", "Aurora Nights"), result.songs.map { it.title })
        assertFalse(result.songs.any { it.videoId == externalLocal.videoId })
    }

    @Test
    fun projectOfflineSearch_respectsFiltersAndEmptyQueries() {
        val song = Song(
            videoId = "yt_1",
            title = "Sunset",
            artist = "The Midnight",
            thumbnailUrl = null,
            localUri = "content://media/external/audio/media/1",
        )
        val playlist = LocalPlaylist(
            id = "sp_local_1",
            title = "Sunset Vibes",
            songs = listOf(song),
        )

        val emptyQuery = projectOfflineSearch(
            query = "   ",
            downloadedSongs = listOf(song),
            localSongs = emptyList(),
            localPlaylists = listOf(playlist),
        )
        assertTrue(emptyQuery.rows.isEmpty())
        assertTrue(emptyQuery.songs.isEmpty())
        assertTrue(emptyQuery.playlists.isEmpty())

        val songsOnly = projectOfflineSearch(
            query = "sunset",
            filter = SearchFilter.SONGS,
            downloadedSongs = listOf(song),
            localSongs = emptyList(),
            localPlaylists = listOf(playlist),
        )
        assertEquals(1, songsOnly.songs.size)
        assertTrue(songsOnly.playlists.isEmpty())
        assertTrue(songsOnly.rows.all { it is SearchResult.Track })

        val playlistsOnly = projectOfflineSearch(
            query = "sunset",
            filter = SearchFilter.PLAYLISTS,
            downloadedSongs = listOf(song),
            localSongs = emptyList(),
            localPlaylists = listOf(playlist),
        )
        assertTrue(playlistsOnly.songs.isEmpty())
        assertEquals(1, playlistsOnly.playlists.size)
        assertTrue(playlistsOnly.rows.all { it is SearchResult.Browse })
    }

    @Test
    fun buildOfflineSearchQueue_startsAtTappedSongAndDeduplicatesWithoutNetwork() {
        val songA = Song(videoId = "yt_a", title = "Alpha", artist = "One", thumbnailUrl = null)
        val songB = Song(videoId = "yt_b", title = "Beta", artist = "Two", thumbnailUrl = null)
        val songC = Song(videoId = "yt_c", title = "Gamma", artist = "Three", thumbnailUrl = null)
        val fallback = Song(videoId = "yt_d", title = "Delta", artist = "Four", thumbnailUrl = null)

        val queue = buildOfflineSearchQueue(
            matchingSongs = listOf(songA, songB, songA, songC),
            tappedIndex = 3, // songC after duplicate songA
        )
        assertEquals(listOf("yt_a", "yt_b", "yt_c"), queue.songs.map { it.videoId })
        assertEquals(2, queue.startIndex)

        val queueWithFallback = buildOfflineSearchQueue(
            matchingSongs = listOf(songB),
            tappedIndex = 0,
            fallbackSongs = listOf(songB, fallback),
        )
        assertEquals(listOf("yt_b", "yt_d"), queueWithFallback.songs.map { it.videoId })
        assertEquals(0, queueWithFallback.startIndex)

        val emptyQueue = buildOfflineSearchQueue(matchingSongs = emptyList(), tappedIndex = 0)
        assertTrue(emptyQueue.songs.isEmpty())
        assertEquals(0, emptyQueue.startIndex)
    }
}
