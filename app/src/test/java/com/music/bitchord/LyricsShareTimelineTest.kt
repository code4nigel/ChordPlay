package com.music.bitchord

import com.music.bitchord.ui.player.LyricsShareLine
import com.music.bitchord.ui.player.shareTimeline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LyricsShareTimelineTest {

    @Test
    fun `shareTimeline merges contiguous lines and separates gaps`() {
        val lines = listOf(
            LyricsShareLine(text = "Line one", subText = null, startMs = 10_000L, endMs = 14_000L),
            LyricsShareLine(text = "Line two", subText = null, startMs = 14_000L, endMs = 18_500L),
            LyricsShareLine(text = "", subText = null, isGap = true),
            LyricsShareLine(text = "Line five", subText = null, startMs = 30_000L, endMs = 35_000L),
        )

        val timeline = shareTimeline(lines)
        assertNotNull(timeline)
        timeline!!
        assertEquals(2, timeline.segments.size)
        assertEquals(10_000L to 18_500L, timeline.segments[0])
        assertEquals(30_000L to 35_000L, timeline.segments[1])
        assertEquals(13_500L, timeline.durationMs)
        assertEquals(12_000L, timeline.trackMsAt(2_000_000L))
        assertEquals(31_000L, timeline.trackMsAt(9_500_000L))
    }

    @Test
    fun `shareTimeline returns null when unsynced`() {
        val lines = listOf(
            LyricsShareLine(text = "Unsynced line", subText = null),
        )

        assertNull(shareTimeline(lines))
    }
}
