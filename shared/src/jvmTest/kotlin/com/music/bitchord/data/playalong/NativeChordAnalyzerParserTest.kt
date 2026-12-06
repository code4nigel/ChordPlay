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
package com.music.bitchord.data.playalong

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NativeChordAnalyzerParserTest {

    @Test
    fun parsesAllSixtyChordsFiltersNoChordAndMarksRealTimeline() {
        val segmentsJson = ArrayList<String>()
        var idx = 0
        var timeSec = 0.0
        for (root in 0 until 12) {
            for (q in 0 until 5) {
                val start = timeSec
                val end = timeSec + 1.0
                segmentsJson.add(
                    """{"r":$root,"q":$q,"s":$start,"e":$end,"c":0.88}""",
                )
                timeSec = end
                idx++
            }
        }
        // Include an N (root = -1) no-chord segment plus an out-of-range confidence to test filtering/clamping.
        segmentsJson.add("""{"r":-1,"q":0,"s":$timeSec,"e":${timeSec + 1.0},"c":1.0}""")
        segmentsJson.add("""{"r":0,"q":0,"s":${timeSec + 1.0},"e":${timeSec + 2.0},"c":1.42}""")

        val payload =
            """{"duration":62.0,"bpm":119.6,"key":"C major","tuningCents":12.5,"segments":[${segmentsJson.joinToString(",")}]}"""

        val timeline = NativeChordAnalyzer.parseTimelineJson("track_all_60", payload)
        assertNotNull(timeline)
        assertFalse(timeline.isPreview)
        assertEquals("C major", timeline.keyLabel)
        assertEquals(120, timeline.bpm)
        assertEquals(61, timeline.segments.size)
        assertEquals(ChordSymbol(PitchClass.C, ChordQuality.MAJOR), timeline.segments[0].chord)
        assertEquals(ChordSymbol(PitchClass.C, ChordQuality.MAJOR_SEVENTH), timeline.segments[4].chord)
        assertEquals(ChordSymbol(PitchClass.B, ChordQuality.MAJOR_SEVENTH), timeline.segments[59].chord)
        assertEquals(1.0f, timeline.segments.last().confidence)
        assertTrue(timeline.segments.all { it.confidence != null && it.confidence in 0f..1f })
    }

    @Test
    fun rejectsEmptyMalformedOrNoChordOnlyPayloads() {
        assertNull(NativeChordAnalyzer.parseTimelineJson("t1", ""))
        assertNull(NativeChordAnalyzer.parseTimelineJson("", """{"segments":[]}"""))
        assertNull(NativeChordAnalyzer.parseTimelineJson("t1", "{bad json"))
        assertNull(
            NativeChordAnalyzer.parseTimelineJson(
                "t1",
                """{"duration":5.0,"bpm":0.0,"key":"","segments":[{"r":-1,"q":0,"s":0.0,"e":5.0,"c":1.0}]}""",
            ),
        )
    }
}
