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
    fun fadeCurvesAreSymmetricAndMonotonic() {
        assertEquals(1f, smoothPauseGain(0f), 0.0001f)
        assertEquals(0.5f, smoothPauseGain(0.5f), 0.0001f)
        assertEquals(0f, smoothPauseGain(1f), 0.0001f)
        assertTrue(smoothPauseGain(0.25f) > smoothPauseGain(0.5f))
        assertTrue(smoothPauseGain(0.5f) > smoothPauseGain(0.75f))

        assertEquals(0f, smoothPlayGain(0f), 0.0001f)
        assertEquals(0.5f, smoothPlayGain(0.5f), 0.0001f)
        assertEquals(1f, smoothPlayGain(1f), 0.0001f)
        assertTrue(smoothPlayGain(0.25f) < smoothPlayGain(0.5f))
        assertTrue(smoothPlayGain(0.5f) < smoothPlayGain(0.75f))
    }

    @Test
    fun disabledSmoothModeCommitsPlayAndPauseImmediatelyWithoutFading() {
        val scope = TestScope()
        val dispatcher = StandardTestDispatcher(scope.testScheduler)
        val controllerScope = CoroutineScope(dispatcher + SupervisorJob())
        var volume = 1f
        var playWhenReady = true
        var playing = true

        val controller = SmoothPauseController(
            scope = controllerScope,
            isEnabled = { false },
            isPlayerActiveAndPlaying = { playing },
            isPlayWanted = { playWhenReady },
            isTransitioning = { false },
            getCrossfadeScale = { 1f },
            setCrossfadeScale = {},
            getPlayerVolume = { volume },
            setPlayerVolume = { volume = it },
            nowMs = { scope.testScheduler.currentTime },
        )

        controller.requestPause { playWhenReady = false; playing = false }
        assertFalse(playWhenReady)
        assertEquals(1f, volume, 0f)
        assertFalse(controller.isFading)

        controller.requestPlay { playWhenReady = true; playing = true }
        assertTrue(playWhenReady)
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
            isPlayWanted = { !paused },
            isTransitioning = { false },
            getCrossfadeScale = { crossfadeScale },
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

        assertTrue(controller.isFadingOut)
        assertFalse(paused)
        assertEquals(1f, volume, 0.001f)

        scope.advanceTimeBy(200L)
        scope.runCurrent()
        assertFalse(paused)
        assertTrue(volume < 0.7f && volume > 0.3f)

        scope.advanceTimeBy(205L)
        scope.runCurrent()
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
    fun enabledSmoothPauseStartsPlayInstantlyWithoutFadingIn() {
        val scope = TestScope()
        val dispatcher = StandardTestDispatcher(scope.testScheduler)
        val controllerScope = CoroutineScope(dispatcher + SupervisorJob())
        var volume = 1f
        var playWhenReady = false
        var volumeAtCommit = Float.NaN

        val controller = SmoothPauseController(
            scope = controllerScope,
            isEnabled = { true },
            isPlayerActiveAndPlaying = { playWhenReady },
            isPlayWanted = { playWhenReady },
            isTransitioning = { false },
            getCrossfadeScale = { 1f },
            setCrossfadeScale = {},
            getPlayerVolume = { volume },
            setPlayerVolume = { volume = it },
            nowMs = { scope.testScheduler.currentTime },
            playDurationMs = 300L,
            stepMs = 50L,
        )

        // Start playback from paused state: volume remains full and commitPlay runs immediately.
        controller.requestPlay {
            volumeAtCommit = volume
            playWhenReady = true
        }
        assertEquals(1f, volumeAtCommit, 0f)
        assertTrue(playWhenReady)
        assertFalse(controller.isFadingIn)
        assertFalse(controller.isFading)
        assertEquals(1f, volume, 0f)

        // Calling requestPlay again while already actively playing leaves audio untouched.
        var playCommits = 0
        controller.requestPlay { playCommits++ }
        assertEquals(1, playCommits)
        assertFalse(controller.isFading)
        assertEquals(1f, volume, 0f)
    }

    @Test
    fun interruptingPauseWithPlayRestoresGainAndCommitsPlayImmediately() {
        val scope = TestScope()
        val dispatcher = StandardTestDispatcher(scope.testScheduler)
        val controllerScope = CoroutineScope(dispatcher + SupervisorJob())
        var volume = 1f
        var playWhenReady = true

        val controller = SmoothPauseController(
            scope = controllerScope,
            isEnabled = { true },
            isPlayerActiveAndPlaying = { playWhenReady },
            isPlayWanted = { playWhenReady },
            isTransitioning = { false },
            getCrossfadeScale = { 1f },
            setCrossfadeScale = {},
            getPlayerVolume = { volume },
            setPlayerVolume = { volume = it },
            nowMs = { scope.testScheduler.currentTime },
            durationMs = 400L,
            playDurationMs = 300L,
            stepMs = 50L,
            settleBeforePauseMs = 10L,
            restoreAfterPauseMs = 20L,
        )

        // Start pausing and advance halfway (~0.5f).
        controller.requestPause { playWhenReady = false }
        scope.advanceTimeBy(200L)
        scope.runCurrent()
        val midpointOnPause = volume
        assertTrue(midpointOnPause in 0.4f..0.6f)

        // Hit Play mid-pause: cancels fade-out and restores full volume immediately.
        var volumeAtCommit = Float.NaN
        controller.requestPlay {
            volumeAtCommit = volume
            playWhenReady = true
        }
        assertFalse(controller.isFading)
        assertEquals(1f, volumeAtCommit, 0.001f)
        assertEquals(1f, volume, 0.001f)

        // Subsequent Pause fades down smoothly from 1f again.
        controller.requestPause { playWhenReady = false }
        scope.runCurrent()
        assertTrue(controller.isFadingOut)

        scope.advanceUntilIdle()
        assertFalse(playWhenReady)
        assertEquals(1f, volume, 0.001f)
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
            isPlayWanted = { !paused },
            isTransitioning = { false },
            getCrossfadeScale = { 1f },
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
            isPlayWanted = { !paused },
            isTransitioning = { false },
            getCrossfadeScale = { 1f },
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
        controller.requestPause { paused = true; pauseCalls++ }
        assertFalse(paused)

        scope.advanceTimeBy(60L)
        scope.runCurrent()
        controller.requestPause { paused = true; pauseCalls++ }
        assertTrue(paused)
        assertEquals(1, pauseCalls)
        assertEquals(0f, volume, 0.001f)

        scope.advanceUntilIdle()
        assertEquals(1f, volume, 0.001f)
    }

    @Test
    fun transitioningCrossfadeUsesExternalScaleDuringSmoothPauseAndPlay() {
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
            isPlayWanted = { !paused },
            isTransitioning = { true },
            getCrossfadeScale = { crossfadeScale },
            setCrossfadeScale = { crossfadeScale = it },
            getPlayerVolume = { playerVolume },
            setPlayerVolume = { playerVolume = it },
            nowMs = { scope.testScheduler.currentTime },
            durationMs = 300L,
            playDurationMs = 200L,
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

        // Resuming during a paused crossfade starts immediately at full scale.
        controller.requestPlay { paused = false }
        assertEquals(1f, crossfadeScale, 0.0001f)
        assertEquals(0.7f, playerVolume, 0.0001f)
        assertFalse(controller.isFading)

        // Interrupting an in-flight crossfade pause restores crossfadeScale to 1f immediately.
        controller.requestPause { paused = true }
        scope.advanceTimeBy(150L)
        scope.runCurrent()
        assertEquals(0.5f, crossfadeScale, 0.05f)
        controller.requestPlay { paused = false }
        assertEquals(1f, crossfadeScale, 0.0001f)
        assertEquals(0.7f, playerVolume, 0.0001f)
        assertFalse(controller.isFading)
    }
}
