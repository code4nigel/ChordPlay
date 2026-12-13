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

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import kotlin.math.abs
import kotlin.math.sign
import kotlin.math.tanh
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Lively elastic drag-to-jelly physics for floating popover menus, sheets, alerts, and cards.
 *
 * Observes pointer movement in [PointerEventPass.Initial] without consuming events so
 * scrolling, row taps, drag-across highlights, and nested sliders keep working unchanged.
 * Uses soft-clamped `tanh` translation, volume-preserving squash-and-stretch, and subtle
 * 3D perspective tilt with a springy settle bounce on release.
 */
@Stable
class ElasticMenuTouchState internal constructor(
    private val scope: CoroutineScope,
) {
    internal var enabled: Boolean = true

    internal val shiftX = Animatable(0f)
    internal val shiftY = Animatable(0f)
    internal val stretchX = Animatable(1f)
    internal val stretchY = Animatable(1f)
    internal val tiltX = Animatable(0f)
    internal val tiltY = Animatable(0f)

    private var coords: LayoutCoordinates? = null
    private var widthPx: Float = 1f
    private var heightPx: Float = 1f
    private var downWindow = Offset.Zero
    private var activeAnimJob: Job? = null

    internal fun attach(coordinates: LayoutCoordinates) {
        coords = coordinates
        val size = coordinates.size.toSize()
        widthPx = size.width.coerceAtLeast(1f)
        heightPx = size.height.coerceAtLeast(1f)
    }

    private fun toWindow(localPos: Offset): Offset =
        coords?.takeIf { it.isAttached }?.localToWindow(localPos) ?: localPos

    internal fun begin(localPos: Offset) {
        downWindow = toWindow(localPos)
        if (!enabled) return
        val pressSpec = spring<Float>(dampingRatio = FOLLOW_DAMPING, stiffness = FOLLOW_STIFFNESS)
        activeAnimJob?.cancel()
        activeAnimJob = scope.launch {
            launch { stretchX.animateTo(PRESS_SCALE, pressSpec) }
            launch { stretchY.animateTo(PRESS_SCALE, pressSpec) }
        }
    }

    internal fun move(localPos: Offset, deadZonePx: Float, maxShiftPx: Float) {
        if (!enabled) return
        val windowPos = toWindow(localPos)
        fun softDelta(delta: Float): Float =
            if (abs(delta) <= deadZonePx) 0f else (abs(delta) - deadZonePx) * sign(delta)

        val dx = softDelta(windowPos.x - downWindow.x)
        val dy = softDelta(windowPos.y - downWindow.y)
        val w = widthPx.coerceAtLeast(1f)
        val h = heightPx.coerceAtLeast(1f)

        val safeMaxShift = maxShiftPx.coerceAtLeast(1f)
        val targetX = tanh((dx * SHIFT_GAIN) / safeMaxShift) * safeMaxShift
        val targetY = tanh((dy * SHIFT_GAIN) / safeMaxShift) * safeMaxShift

        val ax = (abs(dx) / w * STRETCH_GAIN).coerceAtMost(MAX_STRETCH)
        val ay = (abs(dy) / h * STRETCH_GAIN).coerceAtMost(MAX_STRETCH)
        val targetScaleX = 1f + ax - ay * 0.45f
        val targetScaleY = 1f + ay - ax * 0.45f

        val targetTiltY = tanh((dx / w) * 2.2f) * MAX_TILT_DEG
        val targetTiltX = -tanh((dy / h) * 2.2f) * MAX_TILT_DEG

        val followSpec = spring<Float>(dampingRatio = FOLLOW_DAMPING, stiffness = FOLLOW_STIFFNESS)
        activeAnimJob?.cancel()
        activeAnimJob = scope.launch {
            launch { shiftX.animateTo(targetX, followSpec) }
            launch { shiftY.animateTo(targetY, followSpec) }
            launch { stretchX.animateTo(targetScaleX, followSpec) }
            launch { stretchY.animateTo(targetScaleY, followSpec) }
            launch { tiltX.animateTo(targetTiltX, followSpec) }
            launch { tiltY.animateTo(targetTiltY, followSpec) }
        }
    }

    internal fun finish() {
        if (!enabled) return
        val settleSpec = spring<Float>(dampingRatio = SETTLE_DAMPING, stiffness = SETTLE_STIFFNESS)
        activeAnimJob?.cancel()
        activeAnimJob = scope.launch {
            launch { shiftX.animateTo(0f, settleSpec) }
            launch { shiftY.animateTo(0f, settleSpec) }
            launch { stretchX.animateTo(1f, settleSpec) }
            launch { stretchY.animateTo(1f, settleSpec) }
            launch { tiltX.animateTo(0f, settleSpec) }
            launch { tiltY.animateTo(0f, settleSpec) }
        }
    }

    internal suspend fun snapReset() {
        activeAnimJob?.cancel()
        shiftX.snapTo(0f)
        shiftY.snapTo(0f)
        stretchX.snapTo(1f)
        stretchY.snapTo(1f)
        tiltX.snapTo(0f)
        tiltY.snapTo(0f)
    }

    private companion object {
        const val SHIFT_GAIN = 0.135f
        const val STRETCH_GAIN = 0.36f
        const val MAX_STRETCH = 0.085f
        const val PRESS_SCALE = 0.975f
        const val MAX_TILT_DEG = 2.2f
        const val FOLLOW_DAMPING = 0.54f
        const val FOLLOW_STIFFNESS = 520f
        const val SETTLE_DAMPING = 0.38f
        const val SETTLE_STIFFNESS = 340f
    }
}

@Composable
fun rememberElasticMenuTouch(enabled: Boolean = true): ElasticMenuTouchState {
    val scope = rememberCoroutineScope()
    val state = remember(scope) { ElasticMenuTouchState(scope) }
    state.enabled = enabled
    LaunchedEffect(enabled) {
        if (!enabled) {
            state.snapReset()
        }
    }
    return state
}

/**
 * Non-consuming pointer observer that feeds [state] while the finger drags over a menu panel.
 */
fun Modifier.observeElasticMenuTouch(state: ElasticMenuTouchState): Modifier = this
    .onGloballyPositioned { state.attach(it) }
    .pointerInput(state) {
        val deadZonePx = 3.dp.toPx()
        val maxShiftPx = 18.dp.toPx()
        awaitEachGesture {
            val first = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            state.begin(first.position)
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == first.id } ?: break
                if (change.changedToUpIgnoreConsumed() || !change.pressed) break
                state.move(change.position, deadZonePx, maxShiftPx)
            }
            state.finish()
        }
    }

/**
 * Applies [state]'s shift, stretch, and subtle 3D tilt on top of the layer's current transform,
 * keeping stretch centered even when the host layer scales around an edge/corner [pivotX]/[pivotY].
 */
fun GraphicsLayerScope.applyElasticMenuTouch(
    state: ElasticMenuTouchState,
    pivotX: Float = transformOrigin.pivotFractionX,
    pivotY: Float = transformOrigin.pivotFractionY,
    baseScale: Float = 1f,
) {
    if (!state.enabled) return
    val sx = state.stretchX.value
    val sy = state.stretchY.value
    scaleX *= sx
    scaleY *= sy
    translationX += state.shiftX.value + (0.5f - pivotX) * size.width * baseScale * (1f - sx)
    translationY += state.shiftY.value + (0.5f - pivotY) * size.height * baseScale * (1f - sy)
    val rx = state.tiltX.value
    val ry = state.tiltY.value
    if (rx != 0f || ry != 0f) {
        cameraDistance = 14f * density
        rotationX += rx
        rotationY += ry
    }
}

/**
 * All-in-one elastic touch modifier for self-contained menu surfaces, popovers, alerts, and cards.
 */
@Composable
fun Modifier.elasticMenuTouch(enabled: Boolean = true): Modifier {
    val state = rememberElasticMenuTouch(enabled = enabled)
    return this
        .observeElasticMenuTouch(state)
        .graphicsLayer { applyElasticMenuTouch(state) }
}
