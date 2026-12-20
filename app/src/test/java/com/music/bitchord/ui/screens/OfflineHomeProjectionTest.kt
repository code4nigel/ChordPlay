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
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.spotify.LocalPlaylist
import com.music.bitchord.download.DownloadedCollection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineHomeProjectionTest {

    @Test
    fun buildOfflineHomeSnapshot_assemblesBadgedPlaylistsAlbumsAndSongs() {
        val downloadedSong = Song(
            videoId = "yt_dl_1",
            title = "Midnight City",
            artist = "M83",
            thumbnailUrl = "https://img.example/m83.jpg",
            albumName = "Hurry Up, We're Dreaming",
            localUri = "content://media/external/audio/media/10",
            localPath = "/storage/emulated/0/Music/ChordPlay/Midnight City.m4a",
        )
        val localSong = Song(
            videoId = "content://media/external/audio/media/20",
            title = "Acoustic Demo",
            artist = "Home Studio",
            thumbnailUrl = null,
            albumName = "Rough Demos",
            localUri = "content://media/external/audio/media/20",
            localPath = "/storage/emulated/0/Music/Rough Demos/Acoustic Demo.flac",
        )
        val mergedEntries = mergeOnDeviceSongs(
            downloadedSongs = listOf(downloadedSong),
            localSongs = listOf(localSong),
        )

        val downloadedPlaylist = DownloadedCollection(
            id = "PL_FOCUS",
            title = "Focus Flow",
            subtitle = "YouTube Music",
            thumbnailUrl = "https://img.example/focus.jpg",
            playlist = true,
            songs = listOf(downloadedSong),
        )
        val downloadedAlbum = DownloadedCollection(
            id = "MPREb_M83",
            title = "Hurry Up, We're Dreaming",
            subtitle = "M83",
            thumbnailUrl = "https://img.example/album.jpg",
            playlist = false,
            songs = listOf(downloadedSong),
        )
        val localPlaylist = LocalPlaylist(
            id = "sp_local_99",
            title = "Late Night Mix",
            songs = listOf(localSong),
        )

        val snapshot = buildOfflineHomeSnapshot(
            onDeviceEntries = mergedEntries,
            downloadedCollections = listOf(downloadedPlaylist, downloadedAlbum),
            localPlaylists = listOf(localPlaylist),
            isCacheBrowseAvailable = true,
            hasStoragePermission = true,
        )

        assertFalse(snapshot.isEmpty)
        assertTrue(snapshot.canShuffleAll)
        assertTrue(snapshot.isCacheBrowseAvailable)
        assertTrue(snapshot.hasStoragePermission)

        // Playlists: sorted alphabetically, carrying DOWNLOADED / LOCAL badges
        assertEquals(listOf("Focus Flow", "Late Night Mix"), snapshot.playlists.map { it.entry.title })
        assertEquals(LibraryItemBadge.DOWNLOADED, snapshot.playlists[0].badge)
        assertEquals("local:playlist:PL_FOCUS", snapshot.playlists[0].shelfItem.browseId)
        assertEquals(BrowseType.PLAYLIST, snapshot.playlists[0].shelfItem.browseType)

        assertEquals(LibraryItemBadge.LOCAL, snapshot.playlists[1].badge)
        assertEquals("local:playlist:sp_local_99", snapshot.playlists[1].shelfItem.browseId)
        assertEquals(BrowseType.PLAYLIST, snapshot.playlists[1].shelfItem.browseType)

        // Albums: asked downloaded album first, then tag-derived local album (excluding playlist collections)
        assertEquals(
            listOf("Hurry Up, We're Dreaming", "Rough Demos"),
            snapshot.albums.map { it.entry.title },
        )
        assertEquals("local:album:MPREb_M83", snapshot.albums[0].shelfItem.browseId)
        assertEquals("local:album:tagged:Rough Demos", snapshot.albums[1].shelfItem.browseId)
        assertEquals(BrowseType.ALBUM, snapshot.albums[0].shelfItem.browseType)

        // Songs
        assertEquals(listOf("Midnight City", "Acoustic Demo"), snapshot.songs.map { it.song.title })
    }

    @Test
    fun buildOfflineHomeSnapshot_detectsEmptyStateAndPermissionGaps() {
        val emptySnapshot = buildOfflineHomeSnapshot(
            onDeviceEntries = emptyList(),
            downloadedCollections = emptyList(),
            localPlaylists = emptyList(),
            isCacheBrowseAvailable = false,
            hasStoragePermission = false,
        )

        assertTrue(emptySnapshot.isEmpty)
        assertFalse(emptySnapshot.canShuffleAll)
        assertFalse(emptySnapshot.isCacheBrowseAvailable)
        assertFalse(emptySnapshot.hasStoragePermission)
        assertTrue(emptySnapshot.playlists.isEmpty())
        assertTrue(emptySnapshot.albums.isEmpty())
        assertTrue(emptySnapshot.songs.isEmpty())
    }

    @Test
    fun buildOfflineHomeSnapshot_disablesShuffleWhenOnlyEmptyPlaylistExists() {
        val emptyLocalPlaylist = LocalPlaylist(
            id = "sp_local_empty",
            title = "Empty Mix",
            songs = emptyList(),
        )

        val snapshot = buildOfflineHomeSnapshot(
            onDeviceEntries = emptyList(),
            downloadedCollections = emptyList(),
            localPlaylists = listOf(emptyLocalPlaylist),
            isCacheBrowseAvailable = false,
            hasStoragePermission = true,
        )

        assertFalse(snapshot.isEmpty)
        assertFalse(snapshot.canShuffleAll)
        assertEquals(1, snapshot.playlists.size)
        assertEquals(LibraryItemBadge.LOCAL, snapshot.playlists.single().badge)
    }

    @Test
    fun buildOfflineHomeSnapshot_reflectsReactiveUpdatesToCacheFlagAndMedia() {
        val song = Song(
            videoId = "yt_1",
            title = "Track One",
            artist = "Artist One",
            thumbnailUrl = null,
            localUri = "content://media/external/audio/media/1",
        )
        val initial = buildOfflineHomeSnapshot(
            onDeviceEntries = emptyList(),
            downloadedCollections = emptyList(),
            localPlaylists = emptyList(),
            isCacheBrowseAvailable = false,
            hasStoragePermission = true,
        )
        assertTrue(initial.isEmpty)
        assertFalse(initial.isCacheBrowseAvailable)

        val updated = buildOfflineHomeSnapshot(
            onDeviceEntries = mergeOnDeviceSongs(listOf(song), emptyList()),
            downloadedCollections = emptyList(),
            localPlaylists = emptyList(),
            isCacheBrowseAvailable = true,
            hasStoragePermission = true,
        )
        assertFalse(updated.isEmpty)
        assertTrue(updated.canShuffleAll)
        assertTrue(updated.isCacheBrowseAvailable)
        assertEquals(1, updated.songs.size)
    }
}
