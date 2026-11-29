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
internal const val SMOOTH_PAUSE_STEP_MS = 16L
internal const val SMOOTH_PAUSE_SETTLE_BEFORE_PAUSE_MS = 20L
internal const val SMOOTH_PAUSE_RESTORE_AFTER_PAUSE_MS = 40L
internal const val SMOOTH_PAUSE_SECOND_TAP_THRESHOLD_MS = 80L

/**
 * Raised-cosine (Hann) fade-out curve for Smooth Pause:
 * starts with zero slope at `progress = 0` (1.0) and lands smoothly at silence
 * (`0.0`) with zero slope at `progress = 1`, avoiding transient clicks and
 * matching perceptual loudness drop better than a raw linear ramp.
 */
internal fun smoothPauseGain(progress: Float): Float {
    val p = progress.coerceIn(0f, 1f)
    return (0.5 * (1.0 + cos(p * PI))).toFloat().coerceIn(0f, 1f)
}

/**
 * Orchestrates a non-blocking, cancellable fade-out before committing `pause()`
 * on the active playback deck(s) when [isEnabled] returns true.
 *
 * Designed to live at service scope (not per-[PlaybackService.SessionPlayer]
 * wrapper) so mid-fade handoffs, skips, seeks, or queue replacements cancel
 * cleanly without leaving any player stuck muted.
 */
internal class SmoothPauseController(
    private val scope: CoroutineScope,
    private val isEnabled: () -> Boolean,
    private val isPlayerActiveAndPlaying: () -> Boolean,
    private val isTransitioning: () -> Boolean,
    private val setCrossfadeScale: (Float) -> Unit,
    private val getPlayerVolume: () -> Float,
    private val setPlayerVolume: (Float) -> Unit,
    private val nowMs: () -> Long = SystemClock::elapsedRealtime,
    private val durationMs: Long = SMOOTH_PAUSE_DURATION_MS,
    private val stepMs: Long = SMOOTH_PAUSE_STEP_MS,
    private val settleBeforePauseMs: Long = SMOOTH_PAUSE_SETTLE_BEFORE_PAUSE_MS,
    private val restoreAfterPauseMs: Long = SMOOTH_PAUSE_RESTORE_AFTER_PAUSE_MS,
    private val secondTapThresholdMs: Long = SMOOTH_PAUSE_SECOND_TAP_THRESHOLD_MS,
) {
    private var fadeJob: Job? = null
    private var restoreJob: Job? = null
    private var fading: Boolean = false
    private var fadeStartedAtMs: Long = 0L
    private var startVolume: Float = 1f
    private var usingCrossfadeScale: Boolean = false

    val isFading: Boolean get() = fading

    fun requestPause(commitPause: () -> Unit) {
        restoreJob?.cancel()
        restoreJob = null

        if (!isEnabled() || !isPlayerActiveAndPlaying()) {
            cancel(restoreVolume = fading)
            commitPause()
            return
        }

        if (fading && fadeJob?.isActive == true) {
            val elapsed = nowMs() - fadeStartedAtMs
            if (elapsed >= secondTapThresholdMs) {
                finishImmediately(commitPause)
            }
            return
        }

        val inTransition = isTransitioning()
        val initialVolume = if (inTransition) 1f else getPlayerVolume().coerceIn(0f, 1f)
        if (initialVolume <= SILENT_EPSILON) {
            commitPause()
            restoreLevels(restorePlayerVolume = !inTransition)
            return
        }

        fading = true
        fadeStartedAtMs = nowMs()
        usingCrossfadeScale = inTransition
        startVolume = initialVolume

        fadeJob = scope.launch {
            var completed = false
            try {
                while (isActive) {
                    if (!isEnabled()) {
                        restoreLevels(restorePlayerVolume = !usingCrossfadeScale && !isTransitioning())
                        commitPause()
                        return@launch
                    }
                    if (!isPlayerActiveAndPlaying()) {
                        restoreLevels(restorePlayerVolume = !usingCrossfadeScale && !isTransitioning())
                        return@launch
                    }

                    val elapsed = (nowMs() - fadeStartedAtMs).coerceAtLeast(0L)
                    val progress = (elapsed.toFloat() / durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
                    val gain = smoothPauseGain(progress)

                    if (!usingCrossfadeScale && isTransitioning()) {
                        // A crossfade began between ticks; hand volume ownership to
                        // CrossfadeController and continue fading via its external scale.
                        usingCrossfadeScale = true
                        startVolume = 1f
                    }

                    if (usingCrossfadeScale) {
                        setCrossfadeScale(gain)
                    } else {
                        setPlayerVolume(startVolume * gain)
                    }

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
                        fading = false
                        if (restoreAfterPauseMs > 0L) delay(restoreAfterPauseMs)
                        if (isActive && !isPlayerActiveAndPlaying()) {
                            restoreLevels(restorePlayerVolume = !isTransitioning())
                        }
                    }
                } finally {
                    fading = false
                }
        }
    }

    /**
     * Cancels any in-flight smooth pause or delayed restore.
     *
     * Call before resuming (`play`), skipping, seeking, replacing the queue,
     * swapping session players, or destroying the service.
     */
    fun cancel(restoreVolume: Boolean = true) {
        val wasActive = fading || fadeJob?.isActive == true || restoreJob?.isActive == true
        fadeJob?.cancel()
        fadeJob = null
        restoreJob?.cancel()
        restoreJob = null
        fading = false
        if (restoreVolume && wasActive) {
            restoreLevels(restorePlayerVolume = !isTransitioning())
        }
    }

    private fun finishImmediately(commitPause: () -> Unit) {
        fadeJob?.cancel()
        fadeJob = null
        if (usingCrossfadeScale || isTransitioning()) {
            setCrossfadeScale(0f)
        } else {
            setPlayerVolume(0f)
        }
        fading = false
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
    }
}
