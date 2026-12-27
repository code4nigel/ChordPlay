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
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.settings.ArtistSort
import com.music.bitchord.data.settings.LibrarySort
import com.music.bitchord.data.stats.ActivityStatsSnapshot
import com.music.bitchord.data.stats.ArtistActivityStats
import com.music.bitchord.data.stats.CollectionActivityStats
import com.music.bitchord.ui.theme.SeasonalThemeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryActivitySortingTest {

    private fun playlist(id: String, title: String, addedAt: Long? = null) = ShelfItem(
        title = title,
        subtitle = "Playlist",
        thumbnailUrl = null,
        videoId = null,
        browseId = id,
        browseType = BrowseType.PLAYLIST,
        libraryAddedAt = addedAt,
    )

    @Test
    fun `recently played sorts by lastPlayedAt desc with title tie-break`() {
        val items = listOf(
            playlist("PL_C", "Charlie"),
            playlist("PL_A", "Alpha"),
            playlist("PL_B", "Bravo"),
            playlist("PL_D", "Delta"),
        )
        val stats = ActivityStatsSnapshot(
            collections = mapOf(
                "PL_B" to CollectionActivityStats(lastPlayedAt = 500L),
                "PL_D" to CollectionActivityStats(lastPlayedAt = 500L),
                "PL_C" to CollectionActivityStats(lastPlayedAt = 900L),
                // PL_A unplayed (0L)
            ),
        )
        val result = projectLibraryItems(
            items = items,
            librarySort = LibrarySort.RECENTLY_PLAYED,
            activityStats = stats,
        ).map { it.item.title }

        assertEquals(listOf("Charlie", "Bravo", "Delta", "Alpha"), result)
    }

    @Test
    fun `most played sorts by playCount desc then lastPlayedAt desc then title`() {
        val items = listOf(
            playlist("PL_1", "Zeta"),
            playlist("PL_2", "Beta"),
            playlist("PL_3", "Alpha"),
            playlist("PL_4", "Gamma"),
        )
        val stats = ActivityStatsSnapshot(
            collections = mapOf(
                "PL_1" to CollectionActivityStats(playCount = 5, lastPlayedAt = 100L),
                "PL_2" to CollectionActivityStats(playCount = 5, lastPlayedAt = 300L),
                "PL_3" to CollectionActivityStats(playCount = 2, lastPlayedAt = 900L),
                "PL_4" to CollectionActivityStats(playCount = 2, lastPlayedAt = 900L),
            ),
        )
        val result = projectLibraryItems(
            items = items,
            librarySort = LibrarySort.MOST_PLAYED,
            activityStats = stats,
        ).map { it.item.title }

        assertEquals(listOf("Beta", "Zeta", "Alpha", "Gamma"), result)
    }

    @Test
    fun `recently added sorts by libraryAddedAt desc with nulls last`() {
        val items = listOf(
            playlist("PL_NULL", "No Date", addedAt = null),
            playlist("PL_OLD", "Old", addedAt = 100L),
            playlist("PL_NEW", "New", addedAt = 500L),
        )
        val result = projectLibraryItems(
            items = items,
            librarySort = LibrarySort.DATE_NEWEST,
        ).map { it.item.title }

        assertEquals(listOf("New", "Old", "No Date"), result)
    }

    @Test
    fun `recently modified keeps pinned first then sorts by modifiedAt desc and title`() {
        val items = listOf(
            playlist("PL_PIN", "Pinned Old"),
            playlist("PL_NEW", "New Mod", addedAt = 10L),
            playlist("PL_OLD", "Old Mod", addedAt = 50L),
            playlist("PL_TIE_B", "Beta Added", addedAt = 300L),
            playlist("PL_TIE_A", "Alpha Added", addedAt = 300L),
        )
        val stats = ActivityStatsSnapshot(
            collections = mapOf(
                "PL_PIN" to CollectionActivityStats(modifiedAt = 1L),
                "PL_NEW" to CollectionActivityStats(modifiedAt = 900L),
                "PL_OLD" to CollectionActivityStats(modifiedAt = 400L),
            ),
        )
        val result = projectLibraryItems(
            items = items,
            librarySort = LibrarySort.RECENTLY_MODIFIED,
            pinnedPlaylists = setOf("PL_PIN"),
            activityStats = stats,
        ).map { it.item.title }

        assertEquals(listOf("Pinned Old", "New Mod", "Old Mod", "Alpha Added", "Beta Added"), result)
    }

    @Test
    fun `vl prefix normalizes when matching collection activity stats`() {
        val items = listOf(
            playlist("VLPL_OLD", "Older"),
            playlist("local:playlist:VLPL_NEW", "Newer"),
        )
        val stats = ActivityStatsSnapshot(
            collections = mapOf(
                "PL_OLD" to CollectionActivityStats(lastPlayedAt = 100L),
                "PL_NEW" to CollectionActivityStats(lastPlayedAt = 200L),
            ),
        )
        val result = projectLibraryItems(
            items = items,
            librarySort = LibrarySort.RECENTLY_PLAYED,
            activityStats = stats,
        ).map { it.item.title }

        assertEquals(listOf("Newer", "Older"), result)
    }

    @Test
    fun `date added oldest first sorts by libraryAddedAt asc with nulls last`() {
        val items = listOf(
            playlist("PL_NULL", "No Date", addedAt = null),
            playlist("PL_NEW", "New", addedAt = 500L),
            playlist("PL_OLD", "Old", addedAt = 100L),
        )
        val result = projectLibraryItems(
            items = items,
            librarySort = LibrarySort.DATE_OLDEST,
        ).map { it.item.title }

        assertEquals(listOf("Old", "New", "No Date"), result)
    }

    @Test
    fun `artist sorting supports most played, most songs listened, and recently played`() {
        val artists = listOf(
            ShelfItem(title = "Taylor Swift", subtitle = "Artist", thumbnailUrl = null, videoId = null, browseId = "UC_TS", browseType = BrowseType.ARTIST),
            ShelfItem(title = "NEFFEX", subtitle = "Artist", thumbnailUrl = null, videoId = null, browseId = "UC_NF", browseType = BrowseType.ARTIST),
            ShelfItem(title = "Akon", subtitle = "Artist", thumbnailUrl = null, videoId = null, browseId = "UC_AK", browseType = BrowseType.ARTIST),
        )
        val stats = ActivityStatsSnapshot(
            artists = mapOf(
                "taylor swift" to ArtistActivityStats(playCount = 40, lastPlayedAt = 200L, distinctSongCount = 5),
                "neffex" to ArtistActivityStats(playCount = 25, lastPlayedAt = 900L, distinctSongCount = 18),
                "akon" to ArtistActivityStats(playCount = 10, lastPlayedAt = 500L, distinctSongCount = 8),
            ),
        )

        val byMostPlayed = projectLibraryArtists(
            items = artists,
            artistSort = ArtistSort.MOST_PLAYED,
            activityStats = stats,
        ).map { it.item.title }
        assertEquals(listOf("Taylor Swift", "NEFFEX", "Akon"), byMostPlayed)

        val byMostSongs = projectLibraryArtists(
            items = artists,
            artistSort = ArtistSort.MOST_SONGS,
            activityStats = stats,
        ).map { it.item.title }
        assertEquals(listOf("NEFFEX", "Akon", "Taylor Swift"), byMostSongs)

        val byRecentlyPlayed = projectLibraryArtists(
            items = artists,
            artistSort = ArtistSort.RECENTLY_PLAYED,
            activityStats = stats,
        ).map { it.item.title }
        assertEquals(listOf("NEFFEX", "Akon", "Taylor Swift"), byRecentlyPlayed)
    }

    @Test
    fun `winter seasonal theme window is active only Dec 10 through Dec 25`() {
        assertFalse(SeasonalThemeState.isWinterSeason(12, 9))
        assertTrue(SeasonalThemeState.isWinterSeason(12, 10))
        assertTrue(SeasonalThemeState.isWinterSeason(12, 25))
        assertFalse(SeasonalThemeState.isWinterSeason(12, 26))
        assertFalse(SeasonalThemeState.isWinterSeason(1, 1))
    }
}
