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

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.spotify.LocalPlaylist
import com.music.bitchord.download.DownloadedCollection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnDeviceMusicProjectionTest {

    @Test
    fun mergeOnDeviceSongs_deduplicatesIdenticalContentUriRetainingDownloadedMetadata() {
        val downloaded = Song(
            videoId = "yt_abc123",
            title = "Midnight City (Official)",
            artist = "M83",
            thumbnailUrl = "https://img.example/cover.jpg",
            durationText = "4:03",
            localUri = "content://media/external/audio/media/42",
            downloadFormat = "AAC",
        )
        val scannedDuplicate = Song(
            videoId = "yt_abc123",
            title = "Midnight City_128k",
            artist = "Unknown Artist",
            thumbnailUrl = null,
            albumName = "Hurry Up, We're Dreaming",
            localUri = "content://media/external/audio/media/42",
            localPath = "/storage/emulated/0/Music/ChordPlay/Midnight City.m4a",
            trackNumber = 1,
            discNumber = 1,
        )
        val externalLocal = Song(
            videoId = "content://media/external/audio/media/99",
            title = "Personal Demo",
            artist = "Home Studio",
            thumbnailUrl = null,
            localUri = "content://media/external/audio/media/99",
            localPath = "/storage/emulated/0/Music/Demos/Personal Demo.flac",
        )

        val merged = mergeOnDeviceSongs(
            downloadedSongs = listOf(downloaded),
            localSongs = listOf(scannedDuplicate, externalLocal),
        )

        assertEquals(2, merged.size)

        val first = merged[0]
        assertTrue(first.isDownloaded)
        assertFalse(first.isLocal)
        assertEquals("Midnight City (Official)", first.song.title)
        assertEquals("M83", first.song.artist)
        assertEquals("https://img.example/cover.jpg", first.song.thumbnailUrl)
        assertEquals("AAC", first.song.downloadFormat)
        // Missing metadata on the download row is enriched from the local scan.
        assertEquals("Hurry Up, We're Dreaming", first.song.albumName)
        assertEquals("/storage/emulated/0/Music/ChordPlay/Midnight City.m4a", first.song.localPath)
        assertEquals(1, first.song.trackNumber)

        val second = merged[1]
        assertFalse(second.isDownloaded)
        assertTrue(second.isLocal)
        assertEquals("Personal Demo", second.song.title)
    }

    @Test
    fun mergeOnDeviceSongs_deduplicatesFileUriAgainstLocalPath() {
        val downloaded = Song(
            videoId = "yt_file_1",
            title = "Aurora",
            artist = "Artist One",
            thumbnailUrl = "https://img.example/aurora.jpg",
            localUri = "file:///storage/emulated/0/Music/ChordPlay/My%20Aurora.m4a",
        )
        val localScan = Song(
            videoId = "content://com.android.externalstorage.documents/document/1",
            title = "My Aurora",
            artist = "Unknown Artist",
            thumbnailUrl = null,
            localUri = "content://com.android.externalstorage.documents/document/1",
            localPath = "/storage/emulated/0/Music/ChordPlay/My Aurora.m4a",
        )

        val merged = mergeOnDeviceSongs(
            downloadedSongs = listOf(downloaded),
            localSongs = listOf(localScan),
        )

        assertEquals(1, merged.size)
        assertTrue(merged.single().isDownloaded)
        assertEquals("Aurora", merged.single().song.title)
    }

    @Test
    fun filterOnDeviceSongs_respectsAllDownloadedAndLocalSources() {
        val dl = Song(
            videoId = "yt_1",
            title = "Downloaded Song",
            artist = "A",
            thumbnailUrl = null,
            localUri = "content://media/external/audio/media/10",
            localPath = "/storage/emulated/0/Music/ChordPlay/dl.m4a",
        )
        val dlDuplicateInMediaStore = dl.copy(title = "dl", artist = "Unknown")
        val personal = Song(
            videoId = "content://media/external/audio/media/20",
            title = "External Song",
            artist = "B",
            thumbnailUrl = null,
            localUri = "content://media/external/audio/media/20",
            localPath = "/storage/emulated/0/Music/External.mp3",
        )

        val merged = mergeOnDeviceSongs(
            downloadedSongs = listOf(dl),
            localSongs = listOf(dlDuplicateInMediaStore, personal),
        )

        assertEquals(2, filterOnDeviceSongs(merged, OnDeviceSourceFilter.ALL).size)
        assertEquals(
            listOf("Downloaded Song"),
            filterOnDeviceSongs(merged, OnDeviceSourceFilter.DOWNLOADED).map { it.song.title },
        )
        assertEquals(
            listOf("External Song"),
            filterOnDeviceSongs(merged, OnDeviceSourceFilter.LOCAL).map { it.song.title },
        )
    }

    @Test
    fun unifyOnDevicePlaylists_combinesDownloadedAndLocalAndFiltersCleanly() {
        val ytmPlaylist = DownloadedCollection(
            id = "PL_YTM_1",
            title = "Focus Mix",
            subtitle = "YouTube Music",
            thumbnailUrl = "https://img.example/pl.jpg",
            playlist = true,
            songs = listOf(Song("yt_1", "Track 1", "Artist", null)),
        )
        val ytmAlbum = DownloadedCollection(
            id = "MPREb_1",
            title = "Downloaded Album",
            subtitle = "Band",
            thumbnailUrl = null,
            playlist = false,
            songs = listOf(Song("yt_2", "Album Track", "Band", null)),
        )
        val localPlaylist = LocalPlaylist(
            id = "sp_local_100",
            title = "Roadtrip",
            songs = listOf(Song("content://local/1", "Drive", "Driver", null)),
        )

        val all = unifyOnDevicePlaylists(
            downloadedCollections = listOf(ytmPlaylist, ytmAlbum),
            localPlaylists = listOf(localPlaylist),
            sourceFilter = OnDeviceSourceFilter.ALL,
        )
        assertEquals(listOf("Focus Mix", "Roadtrip"), all.map { it.title })
        assertEquals(OnDevicePlaylistSource.DOWNLOADED, all[0].source)
        assertEquals("local:playlist:PL_YTM_1", all[0].browseId)
        assertEquals(OnDevicePlaylistSource.LOCAL, all[1].source)
        assertEquals("local:playlist:sp_local_100", all[1].browseId)

        val onlyDownloaded = unifyOnDevicePlaylists(
            downloadedCollections = listOf(ytmPlaylist, ytmAlbum),
            localPlaylists = listOf(localPlaylist),
            sourceFilter = OnDeviceSourceFilter.DOWNLOADED,
        )
        assertEquals(listOf("Focus Mix"), onlyDownloaded.map { it.title })

        val onlyLocal = unifyOnDevicePlaylists(
            downloadedCollections = listOf(ytmPlaylist, ytmAlbum),
            localPlaylists = listOf(localPlaylist),
            sourceFilter = OnDeviceSourceFilter.LOCAL,
        )
        assertEquals(listOf("Roadtrip"), onlyLocal.map { it.title })

        val searched = unifyOnDevicePlaylists(
            downloadedCollections = listOf(ytmPlaylist),
            localPlaylists = listOf(localPlaylist),
            sourceFilter = OnDeviceSourceFilter.ALL,
            searchQuery = "road",
        )
        assertEquals(listOf("Roadtrip"), searched.map { it.title })
    }

    @Test
    fun buildOnDeviceAlbums_preservesNaturalTrackOrderAndFiltersCollections() {
        val dlAlbum = DownloadedCollection(
            id = "MPREb_dl",
            title = "Cloud Album",
            subtitle = "Artist C",
            thumbnailUrl = null,
            playlist = false,
            songs = listOf(Song("yt_a", "One", "Artist C", null)),
        )
        val localSongs = listOf(
            Song(
                videoId = "local:10",
                title = "10 - Outro",
                artist = "Local Band",
                thumbnailUrl = null,
                albumName = "Local LP",
                localPath = "/storage/emulated/0/Music/10 - Outro.flac",
            ),
            Song(
                videoId = "local:2",
                title = "2 - Middle",
                artist = "Local Band",
                thumbnailUrl = null,
                albumName = "Local LP",
                localPath = "/storage/emulated/0/Music/2 - Middle.flac",
            ),
            Song(
                videoId = "local:1",
                title = "01 - Intro",
                artist = "Local Band",
                thumbnailUrl = null,
                albumName = "Local LP",
                localPath = "/storage/emulated/0/Music/01 - Intro.flac",
            ),
        )

        val allAlbums = buildOnDeviceAlbums(
            songs = localSongs,
            collections = listOf(dlAlbum),
            sourceFilter = OnDeviceSourceFilter.ALL,
        )
        assertEquals(listOf("Cloud Album", "Local LP"), allAlbums.map { it.title })
        assertEquals(
            listOf("01 - Intro", "2 - Middle", "10 - Outro"),
            allAlbums[1].songs.map { it.title },
        )

        val localOnlyAlbums = buildOnDeviceAlbums(
            songs = localSongs,
            collections = listOf(dlAlbum),
            sourceFilter = OnDeviceSourceFilter.LOCAL,
        )
        assertEquals(listOf("Local LP"), localOnlyAlbums.map { it.title })
    }

    @Test
    fun filterEligibleDownloadSongs_excludesExternalLocalSongsFromDeleteAndWebDav() {
        val downloaded = Song(
            videoId = "yt_dl",
            title = "Downloaded",
            artist = "Artist",
            thumbnailUrl = null,
            localUri = "content://media/external/audio/media/1",
            localPath = "/storage/emulated/0/Music/ChordPlay/dl.m4a",
        )
        val personal = Song(
            videoId = "content://media/external/audio/media/2",
            title = "Personal",
            artist = "Artist",
            thumbnailUrl = null,
            localUri = "content://media/external/audio/media/2",
            localPath = "/storage/emulated/0/Music/Personal.mp3",
        )

        val merged = mergeOnDeviceSongs(
            downloadedSongs = listOf(downloaded),
            localSongs = listOf(personal),
        )

        assertTrue(merged[0].canDeleteDownload)
        assertTrue(merged[0].canUploadToWebDav)
        assertFalse(merged[1].canDeleteDownload)
        assertFalse(merged[1].canUploadToWebDav)

        // Even if both keys are passed into selectedKeys, only the downloaded song is eligible.
        val selectedKeys = setOf(
            primaryOnDeviceSelectionKey(downloaded),
            primaryOnDeviceSelectionKey(personal),
            personal.videoId,
        )
        val eligible = filterEligibleDownloadSongs(merged, selectedKeys)
        assertEquals(listOf("yt_dl"), eligible.map { it.videoId })
    }
}
