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
import com.music.bitchord.data.settings.SongSort
import com.music.bitchord.data.stats.ActivityStatsSnapshot
import com.music.bitchord.data.stats.SongActivityStats
import org.junit.Assert.assertEquals
import org.junit.Test

class DetailActivitySortingTest {

    private fun song(id: String, title: String, addedSec: Long? = null) = Song(
        videoId = id,
        title = title,
        artist = "Artist",
        thumbnailUrl = null,
        localDateAddedSeconds = addedSec,
    )

    @Test
    fun `recently played sorts by lastPlayedAt desc with original index tie-break`() {
        val tracks = listOf(
            song("s1", "One"),
            song("s2", "Two"),
            song("s3", "Three"),
            song("s4", "Four"),
        )
        val stats = ActivityStatsSnapshot(
            songs = mapOf(
                "s2" to SongActivityStats(lastPlayedAt = 200L),
                "s3" to SongActivityStats(lastPlayedAt = 500L),
                "s4" to SongActivityStats(lastPlayedAt = 200L),
            ),
        )
        val result = tracks.sortedForDetail(SongSort.RECENTLY_PLAYED, stats).map { it.videoId }
        assertEquals(listOf("s3", "s2", "s4", "s1"), result)
    }

    @Test
    fun `most played sorts by playCount desc then lastPlayedAt desc then original index`() {
        val tracks = listOf(
            song("s1", "One"),
            song("s2", "Two"),
            song("s3", "Three"),
            song("s4", "Four"),
        )
        val stats = ActivityStatsSnapshot(
            songs = mapOf(
                "s1" to SongActivityStats(playCount = 3, lastPlayedAt = 100L),
                "s2" to SongActivityStats(playCount = 3, lastPlayedAt = 400L),
                "s3" to SongActivityStats(playCount = 7, lastPlayedAt = 50L),
                "s4" to SongActivityStats(playCount = 3, lastPlayedAt = 100L),
            ),
        )
        val result = tracks.sortedForDetail(SongSort.MOST_PLAYED, stats).map { it.videoId }
        assertEquals(listOf("s3", "s2", "s1", "s4"), result)
    }

    @Test
    fun `date added desc preserves existing timestamp and reverse-position order`() {
        val tracks = listOf(
            song("s1", "Old", addedSec = 10L),
            song("s2", "New", addedSec = 30L),
            song("s3", "NoTs1", addedSec = null),
            song("s4", "NoTs2", addedSec = null),
        )
        val result = tracks.sortedForDetail(SongSort.DATE_ADDED_DESC).map { it.videoId }
        assertEquals(listOf("s2", "s1", "s4", "s3"), result)
    }
}
