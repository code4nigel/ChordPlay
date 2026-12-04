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

import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos

internal const val SMOOTH_PAUSE_DURATION_MS = 420L
internal const val SMOOTH_PLAY_DURATION_MS = 340L
internal const val SMOOTH_PAUSE_STEP_MS = 16L
internal const val SMOOTH_PAUSE_SETTLE_BEFORE_PAUSE_MS = 20L
internal const val SMOOTH_PAUSE_RESTORE_AFTER_PAUSE_MS = 40L
internal const val SMOOTH_PAUSE_SECOND_TAP_THRESHOLD_MS = 80L
internal const val SMOOTH_PLAY_BUFFER_TIMEOUT_MS = 15_000L

/**
 * Raised-cosine (Hann) fade-out curve:
 * starts with zero slope at `progress = 0` (1.0) and lands smoothly at silence
 * (`0.0`) with zero slope at `progress = 1`.
 */
internal fun smoothPauseGain(progress: Float): Float {
    val p = progress.coerceIn(0f, 1f)
    return (0.5 * (1.0 + cos(p * PI))).toFloat().coerceIn(0f, 1f)
}

/**
 * Symmetric raised-cosine (Hann) fade-in curve:
 * starts with zero slope at `progress = 0` (0.0) and blooms cleanly to full
 * gain (`1.0`) at `progress = 1`.
 */
internal fun smoothPlayGain(progress: Float): Float {
    val p = progress.coerceIn(0f, 1f)
    return (0.5 * (1.0 - cos(p * PI))).toFloat().coerceIn(0f, 1f)
}

/**
 * Orchestrates cancellable fade-in on play/resume and fade-out on pause when
 * [isEnabled] is true.
 *
 * Lives at service scope (not per-[PlaybackService.SessionPlayer] wrapper) so
 * mid-fade handoffs, skips, seeks, or queue replacements cancel cleanly without
 * leaving any player stuck muted.
 */
internal class SmoothPauseController(
    private val scope: CoroutineScope,
    private val isEnabled: () -> Boolean,
    private val isPlayerActiveAndPlaying: () -> Boolean,
    private val isPlayWanted: () -> Boolean,
    private val isTransitioning: () -> Boolean,
    private val getCrossfadeScale: () -> Float,
    private val setCrossfadeScale: (Float) -> Unit,
    private val getPlayerVolume: () -> Float,
    private val setPlayerVolume: (Float) -> Unit,
    private val nowMs: () -> Long = SystemClock::elapsedRealtime,
    private val durationMs: Long = SMOOTH_PAUSE_DURATION_MS,
    private val playDurationMs: Long = SMOOTH_PLAY_DURATION_MS,
    private val stepMs: Long = SMOOTH_PAUSE_STEP_MS,
    private val settleBeforePauseMs: Long = SMOOTH_PAUSE_SETTLE_BEFORE_PAUSE_MS,
    private val restoreAfterPauseMs: Long = SMOOTH_PAUSE_RESTORE_AFTER_PAUSE_MS,
    private val secondTapThresholdMs: Long = SMOOTH_PAUSE_SECOND_TAP_THRESHOLD_MS,
    private val playBufferTimeoutMs: Long = SMOOTH_PLAY_BUFFER_TIMEOUT_MS,
) {
    private enum class Mode { IDLE, FADING_OUT, FADING_IN }

    private var fadeJob: Job? = null
    private var restoreJob: Job? = null
    private var mode: Mode = Mode.IDLE
    private var fadeStartedAtMs: Long = 0L
    private var startVolume: Float = 1f
    private var usingCrossfadeScale: Boolean = false

    val isFading: Boolean get() = mode != Mode.IDLE
    val isFadingOut: Boolean get() = mode == Mode.FADING_OUT
    val isFadingIn: Boolean get() = mode == Mode.FADING_IN

    fun requestPlay(commitPlay: () -> Unit) {
        restoreJob?.cancel()
        restoreJob = null

        if (!isEnabled()) {
            cancel(restoreVolume = isFading)
            commitPlay()
            return
        }

        if (mode == Mode.FADING_IN && fadeJob?.isActive == true) {
            // Already ramping in (or waiting for buffering to start the ramp).
            commitPlay()
            return
        }

        val interruptingFadeOut = mode == Mode.FADING_OUT && fadeJob?.isActive == true
        if (!interruptingFadeOut && isPlayWanted()) {
            // Already actively playing (e.g., queue switch while listening): leave untouched.
            cancel(restoreVolume = isFading)
            commitPlay()
            return
        }

        fadeJob?.cancel()
        fadeJob = null
        val inTransition = isTransitioning()
        val initialVolume = if (interruptingFadeOut) {
            currentAppliedGain(inTransition).coerceIn(0f, 1f)
        } else {
            0f
        }
        mode = Mode.IDLE

        // Apply starting gain before playWhenReady flips true so ExoPlayer's FIFO
        // processes silence ahead of resuming the audio sink.
        if (inTransition) {
            setCrossfadeScale(initialVolume)
        } else {
            setPlayerVolume(initialVolume)
        }
        commitPlay()

        if (initialVolume >= 1f - SILENT_EPSILON) {
            restoreLevels(restorePlayerVolume = !isTransitioning())
            return
        }

        mode = Mode.FADING_IN
        startVolume = initialVolume
        usingCrossfadeScale = inTransition
        val waitStartedAtMs = nowMs()
        fadeStartedAtMs = if (isPlayerActiveAndPlaying()) waitStartedAtMs else UNSET_TIME

        fadeJob = scope.launch {
            try {
                while (isActive) {
                    if (!isEnabled() || !isPlayWanted()) {
                        restoreLevels(restorePlayerVolume = !isTransitioning())
                        return@launch
                    }

                    val now = nowMs()
                    if (fadeStartedAtMs == UNSET_TIME) {
                        if (isPlayerActiveAndPlaying()) {
                            fadeStartedAtMs = now
                        } else {
                            if ((now - waitStartedAtMs) >= playBufferTimeoutMs) {
                                restoreLevels(restorePlayerVolume = !isTransitioning())
                                return@launch
                            }
                            applyGain(startVolume)
                            delay(stepMs)
                            continue
                        }
                    }

                    val elapsed = (now - fadeStartedAtMs).coerceAtLeast(0L)
                    val progress = (elapsed.toFloat() / playDurationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
                    val gain = (startVolume + (1f - startVolume) * smoothPlayGain(progress)).coerceIn(0f, 1f)
                    applyGain(gain)

                    if (progress >= 1f) {
                        restoreLevels(restorePlayerVolume = !isTransitioning())
                        return@launch
                    }
                    delay(stepMs)
                }
            } finally {
                if (mode == Mode.FADING_IN) {
                    mode = Mode.IDLE
                }
            }
        }
    }

    fun requestPause(commitPause: () -> Unit) {
        restoreJob?.cancel()
        restoreJob = null

        if (!isEnabled() || !isPlayerActiveAndPlaying()) {
            cancel(restoreVolume = isFading)
            commitPause()
            return
        }

        if (mode == Mode.FADING_OUT && fadeJob?.isActive == true) {
            val elapsed = nowMs() - fadeStartedAtMs
            if (elapsed >= secondTapThresholdMs) {
                finishPauseImmediately(commitPause)
            }
            return
        }

        val interruptingFadeIn = mode == Mode.FADING_IN && fadeJob?.isActive == true
        val inTransition = isTransitioning()
        val initialVolume = if (interruptingFadeIn) {
            currentAppliedGain(inTransition).coerceIn(0f, 1f)
        } else if (inTransition) {
            1f
        } else {
            getPlayerVolume().coerceIn(0f, 1f)
        }

        fadeJob?.cancel()
        fadeJob = null
        mode = Mode.IDLE

        if (initialVolume <= SILENT_EPSILON) {
            commitPause()
            restoreLevels(restorePlayerVolume = !inTransition)
            return
        }

        mode = Mode.FADING_OUT
        fadeStartedAtMs = nowMs()
        usingCrossfadeScale = inTransition
        startVolume = initialVolume

        fadeJob = scope.launch {
            var completed = false
            try {
                while (isActive) {
                    if (!isEnabled()) {
                        restoreLevels(restorePlayerVolume = !isTransitioning())
                        commitPause()
                        return@launch
                    }
                    if (!isPlayerActiveAndPlaying()) {
                        restoreLevels(restorePlayerVolume = !isTransitioning())
                        return@launch
                    }

                    val elapsed = (nowMs() - fadeStartedAtMs).coerceAtLeast(0L)
                    val progress = (elapsed.toFloat() / durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
                    val gain = (startVolume * smoothPauseGain(progress)).coerceIn(0f, 1f)
                    applyGain(gain)

                    if (progress >= 1f) {
                        completed = true
                        break
                    }
                    delay(stepMs)
                }

                if (completed && isActive) {
                    if (settleBeforePauseMs > 0L) delay(settleBeforePauseMs)
                    if (!isActive) return@launch
                    commitPause()
                    mode = Mode.IDLE
                    if (restoreAfterPauseMs > 0L) delay(restoreAfterPauseMs)
                    if (isActive && !isPlayerActiveAndPlaying()) {
                        restoreLevels(restorePlayerVolume = !isTransitioning())
                    }
                }
            } finally {
                if (mode == Mode.FADING_OUT) {
                    mode = Mode.IDLE
                }
            }
        }
    }

    /**
     * Cancels any in-flight smooth fade or delayed restore.
     *
     * Call before skipping, seeking, replacing the queue, swapping session
     * players, or destroying the service.
     */
    fun cancel(restoreVolume: Boolean = true) {
        val wasActive = mode != Mode.IDLE || fadeJob?.isActive == true || restoreJob?.isActive == true
        fadeJob?.cancel()
        fadeJob = null
        restoreJob?.cancel()
        restoreJob = null
        mode = Mode.IDLE
        if (restoreVolume && wasActive) {
            restoreLevels(restorePlayerVolume = !isTransitioning())
        }
    }

    private fun currentAppliedGain(inTransition: Boolean): Float =
        if (usingCrossfadeScale || inTransition) getCrossfadeScale() else getPlayerVolume()

    private fun applyGain(gain: Float) {
        if (!usingCrossfadeScale && isTransitioning()) {
            usingCrossfadeScale = true
        }
        if (usingCrossfadeScale) {
            setCrossfadeScale(gain)
        } else {
            setPlayerVolume(gain)
        }
    }

    private fun finishPauseImmediately(commitPause: () -> Unit) {
        fadeJob?.cancel()
        fadeJob = null
        if (usingCrossfadeScale || isTransitioning()) {
            setCrossfadeScale(0f)
        } else {
            setPlayerVolume(0f)
        }
        mode = Mode.IDLE
        commitPause()
        if (restoreAfterPauseMs > 0L) {
            restoreJob = scope.launch {
                try {
                    delay(restoreAfterPauseMs)
                    if (isActive && !isPlayerActiveAndPlaying()) {
                        restoreLevels(restorePlayerVolume = !isTransitioning())
                    }
                } finally {
                    restoreJob = null
                }
            }
        } else {
            restoreLevels(restorePlayerVolume = !isTransitioning())
        }
    }

    private fun restoreLevels(restorePlayerVolume: Boolean) {
        setCrossfadeScale(1f)
        if (restorePlayerVolume) {
            setPlayerVolume(1f)
        }
        startVolume = 1f
        usingCrossfadeScale = false
    }

    private companion object {
        const val SILENT_EPSILON = 0.001f
        const val UNSET_TIME = -1L
    }
}
