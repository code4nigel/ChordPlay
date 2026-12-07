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
package com.music.bitchord.playback.playalong

import com.music.bitchord.data.playalong.ChordQuality
import com.music.bitchord.data.playalong.ChordSegment
import com.music.bitchord.data.playalong.ChordSymbol
import com.music.bitchord.data.playalong.ChordTimeline
import com.music.bitchord.data.playalong.PitchClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StageBFallbackTest {

    private fun timeline(id: String, root: PitchClass) = ChordTimeline(
        trackId = id,
        keyLabel = root.sharpName,
        bpm = 120,
        segments = listOf(
            ChordSegment("${id}_0", ChordSymbol(root, ChordQuality.MAJOR), 0L, 4_000L),
        ),
        isPreview = false,
    )

    @Test
    fun stageBRunsWhenEnabledAndSkipsStageA() {
        var stageACalls = 0
        val completed = PlayAlongDecodeOutcome.Completed(4.0, 1, 88_200L)
        val stageBTimeline = timeline("b", PitchClass.D)

        val (outcome, result) = PlayAlongAudioDecoder.runStageBWithStageAFallback(
            trackId = "t1",
            useStageB = true,
            isCancelled = { false },
            runStageB = { completed to stageBTimeline },
            runStageA = {
                stageACalls++
                completed to timeline("a", PitchClass.C)
            },
        )

        assertEquals(completed, outcome)
        assertEquals(stageBTimeline, result)
        assertEquals(0, stageACalls)
    }

    @Test
    fun stageADirectlyRunsWhenStageBDisabled() {
        var stageBCalls = 0
        val completed = PlayAlongDecodeOutcome.Completed(4.0, 1, 44_100L)
        val stageATimeline = timeline("a", PitchClass.C)

        val (_, result) = PlayAlongAudioDecoder.runStageBWithStageAFallback(
            trackId = "t1",
            useStageB = false,
            isCancelled = { false },
            runStageB = {
                stageBCalls++
                completed to timeline("b", PitchClass.D)
            },
            runStageA = { completed to stageATimeline },
        )

        assertEquals(0, stageBCalls)
        assertEquals(stageATimeline, result)
    }

    @Test
    fun transparentFallbackToStageAOnOomErrorEmptyOrTimeout() {
        val completed = PlayAlongDecodeOutcome.Completed(4.0, 1, 44_100L)
        val stageATimeline = timeline("a", PitchClass.G)

        // Case 1: OutOfMemoryError in Stage B
        val (_, oomFallback) = PlayAlongAudioDecoder.runStageBWithStageAFallback(
            trackId = "t_oom",
            useStageB = true,
            isCancelled = { false },
            runStageB = { throw OutOfMemoryError("Simulated ORT allocation OOM") },
            runStageA = { completed to stageATimeline },
        )
        assertEquals(stageATimeline, oomFallback)

        // Case 2: Stage B returns null timeline
        val (_, nullFallback) = PlayAlongAudioDecoder.runStageBWithStageAFallback(
            trackId = "t_null",
            useStageB = true,
            isCancelled = { false },
            runStageB = { completed to null },
            runStageA = { completed to stageATimeline },
        )
        assertEquals(stageATimeline, nullFallback)

        // Case 3: Stage B fails with runtime decode error
        val (_, errFallback) = PlayAlongAudioDecoder.runStageBWithStageAFallback(
            trackId = "t_err",
            useStageB = true,
            isCancelled = { false },
            runStageB = { PlayAlongDecodeOutcome.Failed("Corrupt weights") to null },
            runStageA = { completed to stageATimeline },
        )
        assertEquals(stageATimeline, errFallback)
    }

    @Test
    fun cancellationStopsWithoutFallingBackToStageA() {
        var stageACalls = 0
        var cancelled = false

        val (outcome, result) = PlayAlongAudioDecoder.runStageBWithStageAFallback(
            trackId = "t_cancel",
            useStageB = true,
            isCancelled = { cancelled },
            runStageB = {
                cancelled = true
                PlayAlongDecodeOutcome.Cancelled to null
            },
            runStageA = {
                stageACalls++
                PlayAlongDecodeOutcome.Completed(4.0, 1, 44_100L) to timeline("a", PitchClass.C)
            },
        )

        assertTrue(outcome is PlayAlongDecodeOutcome.Cancelled)
        assertNull(result)
        assertEquals(0, stageACalls)
    }
}
