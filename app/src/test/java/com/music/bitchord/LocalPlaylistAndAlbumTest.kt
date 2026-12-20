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
package com.music.bitchord

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UserPlaylist
import com.music.bitchord.data.spotify.LocalPlaylist
import com.music.bitchord.data.spotify.LocalPlaylistStore
import com.music.bitchord.ui.screens.localAlbumTrackComparator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalPlaylistAndAlbumTest {

    @Test
    fun isLocalOnlyDistinguishesDeviceFilesFromDownloadedYtmTracks() {
        val mediaStoreTrack = Song(
            videoId = "content://media/external/audio/media/42",
            title = "Local Song",
            artist = "Artist",
            thumbnailUrl = null,
            localUri = "content://media/external/audio/media/42",
        )
        val prefixedLocalTrack = Song(
            videoId = "local:track:99",
            title = "Local Prefixed",
            artist = "Artist",
            thumbnailUrl = null,
        )
        val downloadedYtmTrack = Song(
            videoId = "dQw4w9WgXcQ",
            title = "Downloaded YTM",
            artist = "Artist",
            thumbnailUrl = null,
            localUri = "content://media/external/audio/media/100",
        )
        val streamingYtmTrack = Song(
            videoId = "abc123xyz",
            title = "Streaming YTM",
            artist = "Artist",
            thumbnailUrl = null,
        )

        assertTrue(mediaStoreTrack.isLocalOnly)
        assertTrue(prefixedLocalTrack.isLocalOnly)
        assertFalse(downloadedYtmTrack.isLocalOnly)
        assertFalse(streamingYtmTrack.isLocalOnly)
    }

    @Test
    fun userPlaylistBrowseIdPreservesLocalPrefix() {
        val local = UserPlaylist("local:playlist:sp_local_1", "Local Mix", "", null)
        val remote = UserPlaylist("PL12345", "YTM Mix", "", null)

        assertEquals("local:playlist:sp_local_1", local.browseId)
        assertEquals("VLPL12345", remote.browseId)
    }

    @Test
    fun localAlbumTrackComparatorOrdersByDiscTrackAndNaturalFilename() {
        val disc2Track1 = Song("c1", "Zeta", "Artist", null, trackNumber = 1, discNumber = 2)
        val disc1Track10 = Song("c2", "Alpha", "Artist", null, trackNumber = 10, discNumber = 1)
        val disc1Track2 = Song("c3", "Beta", "Artist", null, trackNumber = 2, discNumber = 1)
        val untagged10 = Song("c4", "10 - Outro", "Artist", null, localPath = "/music/10 - Outro.mp3")
        val untagged2 = Song("c5", "02 - Verse", "Artist", null, localPath = "/music/02 - Verse.mp3")
        val untagged1 = Song("c6", "01 - Intro", "Artist", null, localPath = "/music/01 - Intro.mp3")

        val sorted = listOf(untagged10, disc2Track1, untagged1, disc1Track10, untagged2, disc1Track2)
            .sortedWith(localAlbumTrackComparator)

        assertEquals(
            listOf("c3", "c2", "c1", "c6", "c5", "c4"),
            sorted.map { it.videoId },
        )
    }

    @Test
    fun localPlaylistStoreReordersAndRoundTripsLocalMetadata() {
        val s1 = Song(
            videoId = "content://media/external/audio/media/1",
            title = "Track One",
            artist = "Artist",
            thumbnailUrl = null,
            localUri = "content://media/external/audio/media/1",
            localPath = "/music/01.mp3",
            trackNumber = 1,
            discNumber = 1,
        )
        val s2 = Song(
            videoId = "ytm_id_2",
            title = "Track Two",
            artist = "Artist",
            thumbnailUrl = null,
        )
        val playlist = LocalPlaylistStore.savePlaylist("Mixed Local", listOf(s1, s2))
        try {
            assertTrue(LocalPlaylistStore.reorderSongs(playlist.id, listOf(s2, s1)))
            val updated = LocalPlaylistStore.getPlaylist(playlist.id)!!
            assertEquals(listOf("ytm_id_2", "content://media/external/audio/media/1"), updated.songs.map { it.videoId })

            val restoredLocal = updated.songs[1]
            assertEquals("content://media/external/audio/media/1", restoredLocal.localUri)
            assertEquals("/music/01.mp3", restoredLocal.localPath)
            assertEquals(1, restoredLocal.trackNumber)
            assertEquals(1, restoredLocal.discNumber)
        } finally {
            LocalPlaylistStore.deletePlaylist(playlist.id)
        }
    }
}
