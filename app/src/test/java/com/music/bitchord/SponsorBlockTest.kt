package com.music.bitchord

import com.music.bitchord.data.sponsorblock.SkipState
import com.music.bitchord.data.sponsorblock.SponsorBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SponsorBlockTest {

    @Test
    fun hashPrefix_returnsFiveHexChars() {
        val prefix = SponsorBlock.hashPrefix("dQw4w9WgXcQ")
        assertEquals(5, prefix.length)
        assertTrue(prefix.all { it in '0'..'9' || it in 'a'..'f' })
    }

    @Test
    fun parseAll_extractsMultipleSiblingVideosAndFiltersCategories() {
        val json = """
            [
              {
                "videoID": "vidAAAAAAAA",
                "segments": [
                  {"category": "music_offtopic", "actionType": "skip", "segment": [0.0, 12.5], "UUID": "u1", "videoDuration": 210.0},
                  {"category": "sponsor", "actionType": "mute", "segment": [30.0, 45.0], "UUID": "u2", "videoDuration": 210.0}
                ]
              },
              {
                "videoID": "vidBBBBBBBB",
                "segments": [
                  {"category": "sponsor", "actionType": "skip", "segment": [50.0, 70.0], "UUID": "u3", "videoDuration": 180.0}
                ]
              }
            ]
        """.trimIndent()

        val all = SponsorBlock.parseAll(json, listOf("music_offtopic", "sponsor"))
        assertEquals(2, all.size)
        assertEquals(1, all["vidAAAAAAAA"]?.size)
        assertEquals(12_500L, all["vidAAAAAAAA"]?.first()?.endMs)
        assertEquals(1, all["vidBBBBBBBB"]?.size)
        assertEquals("u3", all["vidBBBBBBBB"]?.first()?.uuid)
    }

    @Test
    fun plan_mergesAdjacentAndDropsShortSegments() {
        val segments = listOf(
            SponsorBlock.Segment(1_000L, 5_000L, "sponsor", "a"),
            SponsorBlock.Segment(5_300L, 9_000L, "selfpromo", "b"),
            SponsorBlock.Segment(20_000L, 20_500L, "sponsor", "short"),
        )
        val planned = SponsorBlock.plan(segments, setOf("sponsor", "selfpromo"))
        assertEquals(1, planned.size)
        assertEquals(1_000L, planned[0].startMs)
        assertEquals(9_000L, planned[0].endMs)
    }

    @Test
    fun timingsMatch_guardsAgainstAudioVideoLengthMismatch() {
        val parts = listOf(SponsorBlock.Segment(0L, 15_000L, "music_offtopic", "u1", videoMs = 240_000L))
        assertTrue(SponsorBlock.timingsMatch(parts, 241_500L))
        assertFalse(SponsorBlock.timingsMatch(parts, 195_000L))
    }

    @Test
    fun skipState_handlesSeekUndoManualSeekAndEndTrack() {
        val intro = SponsorBlock.Segment(10_000L, 25_000L, "sponsor", "u1")
        val outro = SponsorBlock.Segment(170_000L, 180_000L, "outro", "u2")
        val state = SkipState(listOf(intro, outro))

        val first = state.at(10_000L, 180_000L)
        assertEquals(SkipState.Action.SeekTo(25_000L, intro), first)
        assertNull(state.at(12_000L, 180_000L))

        state.undo("u1")
        assertNull(state.at(10_500L, 180_000L))

        val end = state.at(170_000L, 180_000L)
        assertEquals(SkipState.Action.EndTrack(outro), end)
    }
}
