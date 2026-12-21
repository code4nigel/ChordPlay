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
    fun timingConstantsMatchSonicResonanceSpec() {
        assertEquals(320L, ChordPlayLaunchTimings.STAGE_1_PULSE_MS)
        assertEquals(640L, ChordPlayLaunchTimings.STAGE_2_IRIS_MS)
        assertEquals(180L, ChordPlayLaunchTimings.REDUCED_FADE_MS)
    }

    @Test
    fun stage1PulseScaleInhalesThenSwellsElastically() {
        val start = ChordPlayLaunchTimings.computeStage1PulseScale(0f)
        val inhale = ChordPlayLaunchTimings.computeStage1PulseScale(0.28f)
        val peak = ChordPlayLaunchTimings.computeStage1PulseScale(0.68f)
        val end = ChordPlayLaunchTimings.computeStage1PulseScale(1f)

        assertEquals(1.0f, start, 0.001f)
        assertEquals(0.965f, inhale, 0.002f)
        assertTrue("Elastic swell peak $peak should overshoot 1.04", peak > 1.04f)
        assertEquals(1.04f, end, 0.002f)
    }

    @Test
    fun wavefrontRingsStaggerAndAdvanceCleanly() {
        assertEquals(3, ChordPlayLaunchTimings.WAVEFRONT_COUNT)
        for (i in 0 until ChordPlayLaunchTimings.WAVEFRONT_COUNT) {
            assertEquals(0f, ChordPlayLaunchTimings.computeWavefrontProgress(i, 0f, 0f), 0.001f)
        }

        val r0Mid = ChordPlayLaunchTimings.computeWavefrontProgress(0, 0.5f, 0f)
        val r1Mid = ChordPlayLaunchTimings.computeWavefrontProgress(1, 0.5f, 0f)
        val r2Mid = ChordPlayLaunchTimings.computeWavefrontProgress(2, 0.5f, 0f)
        assertTrue("Rings should be strictly staggered at stage1=0.5: $r0Mid > $r1Mid > $r2Mid", r0Mid > r1Mid && r1Mid > r2Mid)

        val r0Stage2 = ChordPlayLaunchTimings.computeWavefrontProgress(0, 1f, 0.5f)
        val r2Stage2 = ChordPlayLaunchTimings.computeWavefrontProgress(2, 1f, 0.5f)
        assertTrue("Ring 0 should advance monotonically into stage 2", r0Stage2 >= ChordPlayLaunchTimings.computeWavefrontProgress(0, 1f, 0f))
        assertTrue("Ring 2 should advance monotonically into stage 2", r2Stage2 >= ChordPlayLaunchTimings.computeWavefrontProgress(2, 1f, 0f))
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
        assertFalse(LaunchRevealState.splashExitStarted.value)
        LaunchRevealState.markSplashExitStarted()
        assertTrue(LaunchRevealState.splashExitStarted.value)
        LaunchRevealState.markIrisSettled()
        assertTrue(LaunchRevealState.irisSettled.value)
        LaunchRevealState.reset()
        assertFalse(LaunchRevealState.irisSettled.value)
        assertFalse(LaunchRevealState.splashExitStarted.value)
    }

    @Test
    fun launchRevealSettleIfUnsettledIsIdempotentFallback() {
        LaunchRevealState.reset()
        assertTrue(LaunchRevealState.settleIfUnsettled())
        assertTrue(LaunchRevealState.irisSettled.value)
        assertFalse(LaunchRevealState.settleIfUnsettled())
        assertTrue(LaunchRevealState.irisSettled.value)
    }

    @Test
    fun failSafeTimeoutConstantsCoverSplashAndIris() {
        assertTrue(ChordPlayLaunchTimings.SPLASH_EXIT_CALLBACK_TIMEOUT_MS > 0L)
        val totalAnimMs = ChordPlayLaunchTimings.STAGE_1_PULSE_MS + ChordPlayLaunchTimings.STAGE_2_IRIS_MS
        assertTrue(
            "Fail-safe ${ChordPlayLaunchTimings.LAUNCH_REVEAL_FAILSAFE_MS}ms should exceed total animation ${totalAnimMs}ms",
            ChordPlayLaunchTimings.LAUNCH_REVEAL_FAILSAFE_MS > totalAnimMs,
        )
    }
}
