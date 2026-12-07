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
package com.music.bitchord.ui.player

import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.playalong.ChordQuality
import com.music.bitchord.data.playalong.ChordSegment
import com.music.bitchord.data.playalong.ChordSymbol
import com.music.bitchord.data.playalong.ChordTimeline
import com.music.bitchord.data.playalong.PitchClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayAlongLyricAlignmentTest {

    private fun sampleTimeline(): ChordTimeline = ChordTimeline(
        trackId = "track-1",
        keyLabel = "C",
        bpm = 120,
        segments = listOf(
            ChordSegment("s0", ChordSymbol(PitchClass.C, ChordQuality.MAJOR), startMs = 0L, endMs = 4_000L),
            ChordSegment("s1", ChordSymbol(PitchClass.G, ChordQuality.MAJOR), startMs = 4_000L, endMs = 8_000L),
            ChordSegment("s2", ChordSymbol(PitchClass.A, ChordQuality.MINOR), startMs = 8_000L, endMs = 12_000L),
            ChordSegment("s3", ChordSymbol(PitchClass.F, ChordQuality.MAJOR), startMs = 12_000L, endMs = 16_000L),
        ),
        isPreview = false,
    )

    @Test
    fun hasSyncedLyricsRequiresEnabledAndNonZeroTimestamps() {
        val unsynced = listOf(
            LyricLine(timeMs = 0L, text = "Plain lyric line 1"),
            LyricLine(timeMs = 0L, text = "Plain lyric line 2"),
        )
        val synced = listOf(
            LyricLine(timeMs = 0L, text = ""),
            LyricLine(timeMs = 2_500L, text = "Hello world"),
        )
        assertFalse(hasSyncedLyrics(emptyList(), syncedLyricsEnabled = true))
        assertFalse(hasSyncedLyrics(unsynced, syncedLyricsEnabled = true))
        assertFalse(hasSyncedLyrics(synced, syncedLyricsEnabled = false))
        assertTrue(hasSyncedLyrics(synced, syncedLyricsEnabled = true))
    }

    @Test
    fun alignChordsToLyricLineCapturesOverlappingChordsAndActiveProgress() {
        val lines = listOf(
            LyricLine(timeMs = 0L, text = ""),
            LyricLine(timeMs = 3_000L, text = "Singing over G and Am"),
            LyricLine(timeMs = 10_000L, text = "Next line on F"),
        )
        // Line 1 window is 3000..10000ms -> overlaps s0(0..4s), s1(4..8s), s2(8..12s).
        // At 6000ms, s1 (4000..8000) is active with 50% progress.
        val window = alignChordsToLyricLine(
            lines = lines,
            nowMs = 6_000L,
            timeline = sampleTimeline(),
            trackDurationMs = 20_000L,
        )

        assertEquals(1, window.lineIndex)
        assertFalse(window.isInstrumental)
        assertFalse(window.isIntro)
        assertEquals(3, window.chords.size)
        assertEquals(listOf("s0", "s1", "s2"), window.chords.map { it.segment.id })

        val activeTag = window.chords[1]
        assertTrue(activeTag.isActive)
        assertEquals(0.5f, activeTag.activeProgress, 0.001f)
        assertFalse(window.chords[0].isActive)
        assertFalse(window.chords[2].isActive)
    }

    @Test
    fun alignChordsMarksIntroBeforeFirstSungLineAndHandlesLastLineFallback() {
        val lines = listOf(
            LyricLine(timeMs = 0L, text = ""),
            LyricLine(timeMs = 5_000L, text = "First sung line"),
            LyricLine(timeMs = 11_000L, text = "Closing line"),
        )
        val intro = alignChordsToLyricLine(
            lines = lines,
            nowMs = 1_500L,
            timeline = sampleTimeline(),
            trackDurationMs = 18_000L,
        )
        assertTrue(intro.isInstrumental)
        assertTrue(intro.isIntro)
        assertTrue(intro.chords.isNotEmpty())

        val closing = alignChordsToLyricLine(
            lines = lines,
            nowMs = 14_000L,
            timeline = sampleTimeline(),
            trackDurationMs = 18_000L,
        )
        assertEquals(2, closing.lineIndex)
        assertEquals(listOf("s2", "s3"), closing.chords.map { it.segment.id })
        assertTrue(closing.chords[1].isActive)
        assertEquals(0.5f, closing.chords[1].activeProgress, 0.001f)
    }

    @Test
    fun alignChordsHandlesEmptyLyricsAndTimelineSafely() {
        val emptyTimeline = ChordTimeline("t", null, null, emptyList(), isPreview = false)
        val window = alignChordsToLyricLine(
            lines = emptyList(),
            nowMs = 1_000L,
            timeline = emptyTimeline,
            trackDurationMs = 10_000L,
        )
        assertEquals(-1, window.lineIndex)
        assertNull(window.line)
        assertTrue(window.isInstrumental)
        assertTrue(window.chords.isEmpty())
    }
}
