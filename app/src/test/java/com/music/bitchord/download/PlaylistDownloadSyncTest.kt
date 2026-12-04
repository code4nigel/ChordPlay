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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistDownloadSyncTest {
    private val profile = PlaylistDownloadProfile("account", "profile")

    @Test
    fun refreshKeepsOrderAndOccurrencesAndOnlyRetiresMissingTracks() {
        val legacy = SavedCollection("VLPLtest", "Playlist", playlist = true, videoIds = listOf("a", "b", "a"))
        val refreshed = legacy.withSyncedTracks(profile, listOf("c", "a", "c"))
        assertEquals(listOf("c", "a", "c"), refreshed.videoIds)
        assertEquals(setOf("b"), refreshed.retiredVideoIds)
        assertEquals(profile, refreshed.syncProfile)
        assertEquals(setOf("c"), refreshed.withSyncedTracks(profile, listOf("a", "b")).retiredVideoIds)
        assertEquals(setOf("a", "b", "c"), refreshed.withSyncedTracks(profile, emptyList()).retiredVideoIds)
    }

    @Test
    fun pruningRequiresKnownOwnershipForEveryAliasAndNoRemainingCollection() {
        val aliases = setOf("one", "alias")
        val metadata = aliases.associateWith { id ->
            SavedSongMetadata(videoId = id, title = "Song", artist = "Artist", uri = "file:///song", playlistManaged = true)
        }
        assertTrue(canPrunePlaylistDownload(aliases, metadata, emptyList()))
        assertFalse(canPrunePlaylistDownload(aliases, metadata - "alias", emptyList()))
        assertFalse(canPrunePlaylistDownload(aliases, metadata + ("one" to metadata.getValue("one").copy(playlistManaged = false)), emptyList()))
        val album = SavedCollection("MPREalbum", "Album", videoIds = listOf("alias"))
        assertFalse(canPrunePlaylistDownload(aliases, metadata, listOf(album)))
    }

    @Test
    fun cancelMarksVideoIdAsCancelledUntilCleared() {
        val id = "cancelled-track-test-id"
        Downloads.clearCancelledForTest(id)
        assertFalse(Downloads.isCancelled(id))

        Downloads.cancel(id)
        assertTrue(Downloads.isCancelled(id))

        Downloads.clearCancelledForTest(id)
        assertFalse(Downloads.isCancelled(id))
    }
}
