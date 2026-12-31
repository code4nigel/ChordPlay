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
package com.music.bitchord.playback

import com.music.bitchord.data.lyrics.LyricLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LyricSubtitleSchedulerTest {

    private val sampleLines = listOf(
        LyricLine(timeMs = 1_000L, text = "First line"),
        LyricLine(timeMs = 5_000L, text = ""),
        LyricLine(timeMs = 8_000L, text = "Second line"),
    )

    @Test
    fun returnsNullDelayWhenDisabledOrEmpty() {
        val disabled = computeLyricSubtitleSchedule(
            lines = sampleLines,
            positionMs = 1_500L,
            playbackSpeed = 1f,
            defaultArtist = "Artist",
            syncedLyricsEnabled = false,
        )
        assertEquals("Artist", disabled.subtitle)
        assertNull(disabled.nextDelayMs)

        val empty = computeLyricSubtitleSchedule(
            lines = emptyList(),
            positionMs = 1_500L,
            playbackSpeed = 1f,
            defaultArtist = "Artist",
            syncedLyricsEnabled = true,
        )
        assertEquals("Artist", empty.subtitle)
        assertNull(empty.nextDelayMs)
    }

    @Test
    fun schedulesExactDelayBeforeFirstLineAndBetweenLines() {
        val beforeFirst = computeLyricSubtitleSchedule(
            lines = sampleLines,
            positionMs = 200L,
            playbackSpeed = 1f,
            defaultArtist = "Artist",
            syncedLyricsEnabled = true,
        )
        assertEquals("Artist", beforeFirst.subtitle)
        assertEquals(800L, beforeFirst.nextDelayMs)

        val duringFirst = computeLyricSubtitleSchedule(
            lines = sampleLines,
            positionMs = 2_000L,
            playbackSpeed = 1f,
            defaultArtist = "Artist",
            syncedLyricsEnabled = true,
        )
        assertEquals("♪ First line", duringFirst.subtitle)
        assertEquals(3_000L, duringFirst.nextDelayMs)

        val duringGap = computeLyricSubtitleSchedule(
            lines = sampleLines,
            positionMs = 5_500L,
            playbackSpeed = 1f,
            defaultArtist = "Artist",
            syncedLyricsEnabled = true,
        )
        assertEquals("Artist", duringGap.subtitle)
        assertEquals(2_500L, duringGap.nextDelayMs)
    }

    @Test
    fun scalesDelayByPlaybackSpeedAndStopsAfterLastLine() {
        val doubled = computeLyricSubtitleSchedule(
            lines = sampleLines,
            positionMs = 2_000L,
            playbackSpeed = 2f,
            defaultArtist = "Artist",
            syncedLyricsEnabled = true,
        )
        assertEquals(1_500L, doubled.nextDelayMs)

        val lastLine = computeLyricSubtitleSchedule(
            lines = sampleLines,
            positionMs = 9_000L,
            playbackSpeed = 1f,
            defaultArtist = "Artist",
            syncedLyricsEnabled = true,
        )
        assertEquals("♪ Second line", lastLine.subtitle)
        assertNull(lastLine.nextDelayMs)
    }

    @Test
    fun clampsMinimumDelayToAvoidTightLoop() {
        val imminent = computeLyricSubtitleSchedule(
            lines = sampleLines,
            positionMs = 990L,
            playbackSpeed = 1f,
            defaultArtist = "Artist",
            syncedLyricsEnabled = true,
        )
        assertEquals(100L, imminent.nextDelayMs)
    }
}
