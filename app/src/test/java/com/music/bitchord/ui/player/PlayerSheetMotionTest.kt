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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerSheetMotionTest {

    private class TestFrameClock : MonotonicFrameClock {
        private var frameTimeNanos = 0L

        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
            yield()
            frameTimeNanos += 16_000_000L
            return onFrame(frameTimeNanos)
        }
    }

    private fun createMotion(
        scope: CoroutineScope,
        travelPx: Float = 2000f,
        flingVelocityPx: Float = 1200f,
        dismissDistancePx: Float = 300f,
        initialShown: Boolean = true,
    ): Pair<PlayerSheetMotion, () -> Boolean> {
        var shown = initialShown
        val dock = PlayerDock().apply { sheetTravel = travelPx }
        val motion = PlayerSheetMotion(
            scope = scope,
            dock = dock,
            shown = { shown },
            setShown = { shown = it },
        ).apply {
            laidOut = true
            flingVelocity = flingVelocityPx
            dismissDistance = dismissDistancePx
        }
        return motion to { shown }
    }

    @Test
    fun slowPullPastDismissDistanceDismissesPlayer() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val clock = TestFrameClock()
        val (motion, isShown) = createMotion(CoroutineScope(dispatcher + clock))

        motion.pullBy(320f)
        assertTrue(motion.pulling)
        assertEquals(320f, motion.held, 0.01f)

        motion.releasePull(velocity = 40f)
        assertTrue(motion.closing)
        advanceUntilIdle()
        assertFalse(isShown())
    }

    @Test
    fun fastShortDownwardFlickDismissesPlayer() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val clock = TestFrameClock()
        val (motion, isShown) = createMotion(CoroutineScope(dispatcher + clock))

        motion.pullBy(120f)
        motion.releasePull(velocity = 650f)
        assertTrue(motion.closing)
        advanceUntilIdle()
        assertFalse(isShown())
    }

    @Test
    fun shortSlowPullSnapsBackOpen() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val clock = TestFrameClock()
        val (motion, isShown) = createMotion(CoroutineScope(dispatcher + clock))

        motion.pullBy(120f)
        motion.releasePull(velocity = 50f)
        assertFalse(motion.closing)
        advanceUntilIdle()
        assertTrue(isShown())
        assertTrue(motion.held.isNaN())
    }

    @Test
    fun deliberateUpwardFlickCancelsDismissEvenPastDistance() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val clock = TestFrameClock()
        val (motion, isShown) = createMotion(CoroutineScope(dispatcher + clock))

        motion.pullBy(360f)
        motion.releasePull(velocity = -950f)
        assertFalse(motion.closing)
        advanceUntilIdle()
        assertTrue(isShown())
        assertTrue(motion.held.isNaN())
    }

    @Test
    fun innerScrollOvershootWithAllowFlickFalseDoesNotDismiss() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val clock = TestFrameClock()
        val (motion, isShown) = createMotion(CoroutineScope(dispatcher + clock))

        motion.pullBy(80f)
        motion.releasePull(velocity = 1500f, allowFlick = false)
        assertFalse(motion.closing)
        advanceUntilIdle()
        assertTrue(isShown())
        assertTrue(motion.held.isNaN())
    }

    @Test
    fun pushingBackToTopExitsDismissPullMode() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val clock = TestFrameClock()
        val (motion, isShown) = createMotion(CoroutineScope(dispatcher + clock))

        assertEquals(150f, motion.pullBy(150f), 0.01f)
        assertTrue(motion.pulling)

        assertEquals(-150f, motion.pullBy(-200f), 0.01f)
        assertFalse(motion.pulling)
        assertTrue(motion.held.isNaN())
        assertTrue(isShown())
    }
}
