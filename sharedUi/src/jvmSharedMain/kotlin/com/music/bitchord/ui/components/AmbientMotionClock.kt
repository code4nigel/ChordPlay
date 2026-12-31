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
package com.music.bitchord.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.ui.player.PlayerPlatform
import com.music.bitchord.ui.rememberIsForeground
import kotlinx.coroutines.delay
import kotlin.math.PI

/**
 * Pure policy resolver for ambient decorative animations.
 *
 * Returns `null` when the clock should stay completely suspended (zero wakeups),
 * or the target delay in milliseconds between frame ticks (`0L` = display refresh rate).
 */
internal fun computeAmbientTickIntervalMs(
    active: Boolean,
    isForeground: Boolean,
    isPageActive: Boolean,
    reduceAnimation: Boolean,
    disableInfiniteLoops: Boolean,
    idleFrameMs: Long,
    respectPageActive: Boolean = true,
    respectInfiniteLoops: Boolean = true,
): Long? {
    if (!active || !isForeground) return null
    if (respectPageActive && !isPageActive) return null
    if (reduceAnimation) return null
    if (respectInfiniteLoops && disableInfiniteLoops) return null
    if (idleFrameMs == Long.MAX_VALUE) return null
    return idleFrameMs.coerceAtLeast(0L)
}

/**
 * Shared draw-phase ambient clock for decorative animations.
 *
 * Centralizes foreground gating, [LocalPageActive] gating, reduced-motion &
 * infinite-loop policy flags, and performance-tier frame pacing so callers
 * read `.value` only inside `Canvas` / `graphicsLayer` / `drawWithContent`
 * lambdas — eliminating composition-phase recompositions and idle wakeups.
 */
@Composable
fun rememberAmbientPhase(
    active: Boolean,
    speedRadPerSec: Float,
    periodRad: Float = (2.0 * PI).toFloat(),
    respectPageActive: Boolean = true,
    respectInfiniteLoops: Boolean = true,
    initialPhase: Float = 0f,
    overrideReduceAnimation: Boolean = false,
): State<Float> {
    val isForeground = rememberIsForeground()
    val isPageActive = if (respectPageActive) LocalPageActive.current else true
    val settings = PlayerPlatform.host.settings
    val policyReduceAnimation by settings.reduceAnimation.collectAsStateWithLifecycle()
    val disableInfiniteLoops by settings.disableInfiniteLoops.collectAsStateWithLifecycle()
    val idleFrameMs by settings.idleAnimationFrameMs.collectAsStateWithLifecycle()

    val intervalMs = computeAmbientTickIntervalMs(
        active = active,
        isForeground = isForeground,
        isPageActive = isPageActive,
        reduceAnimation = overrideReduceAnimation || policyReduceAnimation,
        disableInfiniteLoops = disableInfiniteLoops,
        idleFrameMs = idleFrameMs,
        respectPageActive = respectPageActive,
        respectInfiniteLoops = respectInfiniteLoops,
    )

    val phase = remember { mutableFloatStateOf(initialPhase) }
    LaunchedEffect(intervalMs, speedRadPerSec, periodRad) {
        val delayMs = intervalMs ?: return@LaunchedEffect
        if (speedRadPerSec == 0f || periodRad <= 0f) return@LaunchedEffect
        var lastMs = withFrameMillis { it }
        while (true) {
            if (delayMs > 0L) {
                delay(delayMs)
            }
            val now = withFrameMillis { it }
            val dtSec = ((now - lastMs) / 1000f).coerceIn(0f, 0.08f)
            lastMs = now
            val next = phase.floatValue + speedRadPerSec * dtSec
            phase.floatValue = ((next % periodRad) + periodRad) % periodRad
        }
    }
    return phase
}
