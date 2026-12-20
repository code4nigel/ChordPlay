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

import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PlayerSheetMotionTest {

    private class FakeClock(var nanos: Long = 1_000_000_000L) {
        fun advanceMs(ms: Long) {
            nanos += ms * 1_000_000L
        }
    }

    private class SteppingFrameClock : MonotonicFrameClock {
        private var frameTimeNanos = 0L

        override suspend fun <R> withFrameNanos(onFrame: (frameTimeNanos: Long) -> R): R {
            frameTimeNanos += 16_000_000L
            return onFrame(frameTimeNanos)
        }
    }

    private lateinit var scope: CoroutineScope
    private lateinit var clock: FakeClock
    private lateinit var dock: PlayerDock
    private var shown: Boolean = true
    private lateinit var motion: PlayerSheetMotion

    private val travelPx = 2000f
    private val flingVelocityPx = 1000f
    private val dismissDistancePx = 250f // min(250, 2000 * 0.16 = 320) -> 250f

    @Before
    fun setUp() {
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined + SteppingFrameClock())
        clock = FakeClock()
        dock = PlayerDock().apply { sheetTravel = travelPx }
        shown = true
        motion = PlayerSheetMotion(
            scope = scope,
            dock = dock,
            shown = { shown },
            setShown = { shown = it },
            nanoTime = { clock.nanos },
        ).apply {
            flingVelocity = flingVelocityPx
            dismissDistancePx = this@PlayerSheetMotionTest.dismissDistancePx
            laidOut = true
        }
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun slowPullPastDistanceThresholdDismisses() {
        // Pull slowly 260px (> 250px cap) over 2 seconds (130 px/s, well below flick threshold).
        motion.pullBy(130f)
        clock.advanceMs(1000)
        motion.pullBy(130f)
        clock.advanceMs(1000)

        motion.releasePull(velocity = 0f)

        assertFalse("Expected slow pull past distance threshold to dismiss", shown)
        assertFalse(motion.pulling)
    }

    @Test
    fun slowPullUsesSixteenPercentTravelCapWhenSmallerThanDismissDistance() {
        dock.sheetTravel = 1000f // 16% = 160px < 250px dismissDistancePx
        motion.pullBy(85f)
        clock.advanceMs(1000)
        motion.pullBy(85f) // total 170px > 160px
        clock.advanceMs(1000)

        motion.releasePull(velocity = 0f)

        assertFalse("Expected pull past 16% travel cap to dismiss", shown)
    }

    @Test
    fun quickDownwardFlickDismissesBelowDistanceThreshold() {
        // Only 60px pulled (well below 250px), but velocity >= 40% of flingVelocity (400 px/s).
        motion.pullBy(30f)
        clock.advanceMs(20)
        motion.pullBy(30f)

        motion.releasePull(velocity = flingVelocityPx * PULL_DOWN_FLICK_FACTOR)

        assertFalse("Expected downward flick >= 40% flingVelocity to dismiss", shown)
    }

    @Test
    fun quickDownwardFlickWithZeroLiftVelocityUsesScreenSpaceDeltaSpeed() {
        // Lift reports 0 velocity (device quirk), but recent screen-space deltas are fast.
        motion.pullBy(20f)
        clock.advanceMs(20)
        motion.pullBy(25f) // 1250 px/s instant

        motion.releasePull(velocity = 0f)

        assertFalse("Expected screen-space velocity tracking to dismiss flick with 0 lift velocity", shown)
    }

    @Test
    fun shortSlowPullSnapsBackOpen() {
        motion.pullBy(100f)
        clock.advanceMs(1000)
        motion.pullBy(80f) // total 180px < 250px
        clock.advanceMs(1000)

        motion.releasePull(velocity = 0f)

        assertTrue("Expected short slow pull to snap back open", shown)
        assertFalse(motion.holding)
        assertFalse(motion.pulling)
    }

    @Test
    fun upwardFlickCancelsDismissalEvenPastDistanceThreshold() {
        motion.pullBy(200f)
        clock.advanceMs(500)
        motion.pullBy(200f) // total 400px > 250px

        // Upward flick at 65% of flingVelocity cancels dismissal.
        motion.releasePull(velocity = -(flingVelocityPx * PULL_UP_CANCEL_FLICK_FACTOR))

        assertTrue("Expected upward flick >= 65% to cancel dismissal", shown)
        assertFalse(motion.holding)
        assertFalse(motion.pulling)
    }

    @Test
    fun smallUpwardJitterPastDistanceThresholdDoesNotCancelDismissal() {
        motion.pullBy(160f)
        clock.advanceMs(500)
        motion.pullBy(140f) // total 300px > 250px
        clock.advanceMs(20)
        // Small upward jitter: -5px over 20ms (-250 px/s, far below -650 px/s upward flick).
        motion.pullBy(-5f)

        motion.releasePull(velocity = -150f)

        assertFalse("Expected small upward jitter past distance threshold not to cancel dismissal", shown)
    }

    @Test
    fun innerScrollOvershootSuppressesFlickDismissalBelowDistanceThreshold() {
        // Overshoot directly after scrolling inner cards: fast downward movement, but < 250px.
        motion.pullBy(40f, fromInnerScrollOvershoot = true)
        clock.advanceMs(16)
        motion.pullBy(40f, fromInnerScrollOvershoot = true)

        motion.releasePull(velocity = 2000f)

        assertTrue("Expected inner-scroll overshoot not to flick-dismiss below distance threshold", shown)
        assertFalse(motion.holding)
    }

    @Test
    fun innerScrollOvershootStillDismissesWhenPulledPastDistanceThreshold() {
        motion.pullBy(150f, fromInnerScrollOvershoot = true)
        clock.advanceMs(16)
        motion.pullBy(150f, fromInnerScrollOvershoot = true) // total 300px > 250px

        motion.releasePull(velocity = 1500f)

        assertFalse("Expected intentional pull past distance threshold after overshoot to dismiss", shown)
    }

    @Test
    fun pushingPanelBackToZeroExitsPullModeCleanly() {
        motion.pullBy(120f)
        assertTrue(motion.pulling)
        assertTrue(motion.holding)

        val consumed = motion.pullBy(-150f)

        assertEquals(-120f, consumed, 0.01f)
        assertFalse("Expected pushing back to 0 to exit pull mode", motion.pulling)
        assertFalse("Expected pushing back to 0 to clear holding state", motion.holding)
        assertTrue(shown)
    }
}
