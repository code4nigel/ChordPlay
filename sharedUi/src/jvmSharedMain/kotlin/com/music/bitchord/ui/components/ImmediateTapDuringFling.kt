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

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput

private const val IMMEDIATE_TAP_DEDUP_NANOS = 250_000_000L

/**
 * Tracks a recent tap dispatched by [immediateTapDuringFling] so a paired
 * `Modifier.clickable` cannot double-fire if the scroll settles between down and up.
 */
@Stable
class ImmediateTapGuard internal constructor() {
    private var lastImmediateTapNanos: Long = 0L

    internal fun markFired() {
        lastImmediateTapNanos = System.nanoTime()
    }

    /**
     * Returns true (and clears the stamp) when a tap was just dispatched by
     * [immediateTapDuringFling] within the deduplication window.
     */
    fun consumeIfDuplicate(): Boolean {
        val last = lastImmediateTapNanos
        if (last == 0L) return false
        lastImmediateTapNanos = 0L
        val elapsed = System.nanoTime() - last
        return elapsed in 0L until IMMEDIATE_TAP_DEDUP_NANOS
    }
}

@Composable
fun rememberImmediateTapGuard(): ImmediateTapGuard = remember { ImmediateTapGuard() }

/**
 * Dispatches clean quick taps (down-to-up within `viewConfiguration.touchSlop` and
 * without drag, multi-touch, or long-press timeout) on [PointerEventPass.Initial]
 * while [isScrollInProgress] is true.
 *
 * Parent scroll containers normally consume the tap that stops a decelerating fling
 * or settling overscroll, forcing users to tap a second time. Observing on
 * [PointerEventPass.Initial] lets footer action buttons activate on the first tap
 * without interfering with drags, stationary `Modifier.clickable` ripples, or
 * accessibility semantics.
 *
 * Pair with [rememberImmediateTapGuard] on the sibling `Modifier.clickable` so a
 * scroll finishing between down and up cannot double-fire [onClick].
 */
@Composable
fun Modifier.immediateTapDuringFling(
    isScrollInProgress: () -> Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
    guard: ImmediateTapGuard? = null,
    onStopScroll: (() -> Unit)? = null,
): Modifier {
    if (!enabled) return this
    val currentIsScrollInProgress by rememberUpdatedState(isScrollInProgress)
    val currentOnClick by rememberUpdatedState(onClick)
    val currentGuard by rememberUpdatedState(guard)
    val currentOnStopScroll by rememberUpdatedState(onStopScroll)

    return this.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(
                requireUnconsumed = false,
                pass = PointerEventPass.Initial,
            )
            if (!currentIsScrollInProgress()) return@awaitEachGesture

            val touchSlop = viewConfiguration.touchSlop
            val maxTapDurationMs = viewConfiguration.longPressTimeoutMillis
            val downPosition = down.position
            val downUptimeMs = down.uptimeMillis
            val pointerId = down.id

            while (true) {
                val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                if (event.changes.count { it.pressed } > 1) break
                if ((change.position - downPosition).getDistance() > touchSlop) break
                if (change.uptimeMillis - downUptimeMs > maxTapDurationMs) break

                if (change.changedToUpIgnoreConsumed()) {
                    change.consume()
                    currentGuard?.markFired()
                    currentOnStopScroll?.invoke()
                    currentOnClick()
                    break
                }
                if (!change.pressed) break
            }
        }
    }
}
