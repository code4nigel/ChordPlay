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

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SmoothPauseControllerTest {
    @Test
    fun smoothPauseGainStartsAtOneAndLandsAtZeroSmoothly() {
        assertEquals(1f, smoothPauseGain(0f), 0.0001f)
        assertEquals(0.5f, smoothPauseGain(0.5f), 0.0001f)
        assertEquals(0f, smoothPauseGain(1f), 0.0001f)
        assertTrue(smoothPauseGain(0.25f) > smoothPauseGain(0.5f))
        assertTrue(smoothPauseGain(0.5f) > smoothPauseGain(0.75f))
    }

    @Test
    fun disabledSmoothPauseCommitsImmediatelyWithoutFading() {
        val scope = TestScope()
        val dispatcher = StandardTestDispatcher(scope.testScheduler)
        val controllerScope = CoroutineScope(dispatcher + SupervisorJob())
        var volume = 1f
        var paused = false

        val controller = SmoothPauseController(
            scope = controllerScope,
            isEnabled = { false },
            isPlayerActiveAndPlaying = { !paused },
            isTransitioning = { false },
            setCrossfadeScale = {},
            getPlayerVolume = { volume },
            setPlayerVolume = { volume = it },
            nowMs = { scope.testScheduler.currentTime },
        )

        controller.requestPause { paused = true }
        assertTrue(paused)
        assertEquals(1f, volume, 0f)
        assertFalse(controller.isFading)
    }

    @Test
    fun enabledSmoothPauseFadesOutBeforePausingAndRestoresVolumeAfterPause() {
        val scope = TestScope()
        val dispatcher = StandardTestDispatcher(scope.testScheduler)
        val controllerScope = CoroutineScope(dispatcher + SupervisorJob())
        var volume = 1f
        val recordedVolumes = mutableListOf<Float>()
        var paused = false
        var crossfadeScale = 1f

        val controller = SmoothPauseController(
            scope = controllerScope,
            isEnabled = { true },
            isPlayerActiveAndPlaying = { !paused },
            isTransitioning = { false },
            setCrossfadeScale = { crossfadeScale = it },
            getPlayerVolume = { volume },
            setPlayerVolume = {
                volume = it
                recordedVolumes += it
            },
            nowMs = { scope.testScheduler.currentTime },
            durationMs = 400L,
            stepMs = 50L,
            settleBeforePauseMs = 20L,
            restoreAfterPauseMs = 30L,
        )

        controller.requestPause { paused = true }
        scope.runCurrent()

        assertTrue(controller.isFading)
        assertFalse(paused)
        assertEquals(1f, volume, 0.001f)

        scope.advanceTimeBy(200L)
        scope.runCurrent()
        assertFalse(paused)
        assertTrue(volume < 0.7f && volume > 0.3f)

        scope.advanceTimeBy(205L)
        scope.runCurrent()
        // At 400ms volume reached 0f, waiting for settleBeforePauseMs before commitPause
        assertEquals(0f, volume, 0.001f)
        assertFalse(paused)

        scope.advanceTimeBy(20L)
        scope.runCurrent()
        assertTrue(paused)

        scope.advanceUntilIdle()
        assertFalse(controller.isFading)
        assertEquals(1f, volume, 0.001f)
        assertEquals(1f, crossfadeScale, 0.001f)
        assertTrue(recordedVolumes.contains(0f))
    }

    @Test
    fun cancelMidFadeAbortsPauseAndRestoresVolume() {
        val scope = TestScope()
        val dispatcher = StandardTestDispatcher(scope.testScheduler)
        val controllerScope = CoroutineScope(dispatcher + SupervisorJob())
        var volume = 1f
        var paused = false

        val controller = SmoothPauseController(
            scope = controllerScope,
            isEnabled = { true },
            isPlayerActiveAndPlaying = { !paused },
            isTransitioning = { false },
            setCrossfadeScale = {},
            getPlayerVolume = { volume },
            setPlayerVolume = { volume = it },
            nowMs = { scope.testScheduler.currentTime },
            durationMs = 400L,
            stepMs = 50L,
        )

        controller.requestPause { paused = true }
        scope.advanceTimeBy(160L)
        scope.runCurrent()
        assertTrue(controller.isFading)
        assertTrue(volume < 1f)

        controller.cancel(restoreVolume = true)
        assertFalse(controller.isFading)
        assertFalse(paused)
        assertEquals(1f, volume, 0.001f)

        scope.advanceUntilIdle()
        assertFalse(paused)
        assertEquals(1f, volume, 0.001f)
    }

    @Test
    fun secondPauseTapAfterDebounceFinishesImmediately() {
        val scope = TestScope()
        val dispatcher = StandardTestDispatcher(scope.testScheduler)
        val controllerScope = CoroutineScope(dispatcher + SupervisorJob())
        var volume = 1f
        var pauseCalls = 0
        var paused = false

        val controller = SmoothPauseController(
            scope = controllerScope,
            isEnabled = { true },
            isPlayerActiveAndPlaying = { !paused },
            isTransitioning = { false },
            setCrossfadeScale = {},
            getPlayerVolume = { volume },
            setPlayerVolume = { volume = it },
            nowMs = { scope.testScheduler.currentTime },
            durationMs = 400L,
            stepMs = 50L,
            restoreAfterPauseMs = 20L,
            secondTapThresholdMs = 80L,
        )

        controller.requestPause { paused = true; pauseCalls++ }
        scope.advanceTimeBy(40L)
        scope.runCurrent()
        // Within debounce (< 80ms): ignored so hardware bounce doesn't abort smooth fade.
        controller.requestPause { paused = true; pauseCalls++ }
        assertFalse(paused)

        scope.advanceTimeBy(60L)
        scope.runCurrent()
        // After debounce (>= 80ms): second tap completes pause immediately.
        controller.requestPause { paused = true; pauseCalls++ }
        assertTrue(paused)
        assertEquals(1, pauseCalls)
        assertEquals(0f, volume, 0.001f)

        scope.advanceUntilIdle()
        assertEquals(1f, volume, 0.001f)
    }

    @Test
    fun transitioningCrossfadeUsesExternalScaleDuringSmoothPause() {
        val scope = TestScope()
        val dispatcher = StandardTestDispatcher(scope.testScheduler)
        val controllerScope = CoroutineScope(dispatcher + SupervisorJob())
        var playerVolume = 0.7f
        var crossfadeScale = 1f
        var paused = false

        val controller = SmoothPauseController(
            scope = controllerScope,
            isEnabled = { true },
            isPlayerActiveAndPlaying = { !paused },
            isTransitioning = { true },
            setCrossfadeScale = { crossfadeScale = it },
            getPlayerVolume = { playerVolume },
            setPlayerVolume = { playerVolume = it },
            nowMs = { scope.testScheduler.currentTime },
            durationMs = 300L,
            stepMs = 50L,
            settleBeforePauseMs = 10L,
            restoreAfterPauseMs = 10L,
        )

        controller.requestPause { paused = true }
        scope.advanceTimeBy(150L)
        scope.runCurrent()
        assertEquals(0.7f, playerVolume, 0.0001f)
        assertEquals(0.5f, crossfadeScale, 0.05f)

        scope.advanceUntilIdle()
        assertTrue(paused)
        assertEquals(1f, crossfadeScale, 0.0001f)
        assertEquals(0.7f, playerVolume, 0.0001f)
    }
}
