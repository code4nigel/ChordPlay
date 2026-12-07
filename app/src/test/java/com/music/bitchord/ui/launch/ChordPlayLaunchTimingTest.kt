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
package com.music.bitchord.ui.launch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class ChordPlayLaunchTimingTest {

    @Test
    fun timingConstantsMatchAuroraIrisSpec() {
        assertEquals(280L, ChordPlayLaunchTimings.STAGE_1_PULSE_MS)
        assertEquals(680L, ChordPlayLaunchTimings.STAGE_2_IRIS_MS)
        assertEquals(180L, ChordPlayLaunchTimings.REDUCED_FADE_MS)
    }

    @Test
    fun stage1PulseScaleBreathesSoftlyAndSettlesNear102() {
        val start = ChordPlayLaunchTimings.computeStage1PulseScale(0f)
        val mid = ChordPlayLaunchTimings.computeStage1PulseScale(0.5f)
        val end = ChordPlayLaunchTimings.computeStage1PulseScale(1f)

        assertEquals(1.0f, start, 0.001f)
        assertTrue("Mid pulse $mid should exceed start $start", mid > 1.04f)
        assertEquals(1.02f, end, 0.002f)
    }

    @Test
    fun irisRadiiCoverFarthestCornerPlusFeatherAtProgress1() {
        val width = 1080f
        val height = 2400f
        val cx = width / 2f
        val cy = height / 2f
        val feather = 350f

        val (inner0, outer0) = ChordPlayLaunchTimings.computeIrisRadii(0f, cx, cy, width, height, feather)
        assertEquals(0f, inner0, 0.001f)
        assertEquals(0f, outer0, 0.001f)

        val (inner1, outer1) = ChordPlayLaunchTimings.computeIrisRadii(1f, cx, cy, width, height, feather)
        val farCorner = hypot(cx, cy)
        assertTrue("Inner clear radius $inner1 should clear corner $farCorner", inner1 >= farCorner - 0.1f)
        assertEquals(farCorner + feather, outer1, 0.5f)
    }

    @Test
    fun launchRevealStateTransitionsCleanlyOnResetAndSettle() {
        LaunchRevealState.reset()
        assertFalse(LaunchRevealState.irisSettled.value)
        LaunchRevealState.markIrisSettled()
        assertTrue(LaunchRevealState.irisSettled.value)
        LaunchRevealState.reset()
        assertFalse(LaunchRevealState.irisSettled.value)
    }
}
