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
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.tanh
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val ELASTIC_SHIFT_GAIN = 0.16f
private const val ELASTIC_STRETCH_GAIN = 1.45f
private const val ELASTIC_MAX_STRETCH = 0.085f
private const val ELASTIC_PRESS_SCALE = 0.985f
private const val ELASTIC_MAX_TILT_DEG = 2.0f

internal data class ElasticMenuTransform(
    val shiftX: Float,
    val shiftY: Float,
    val scaleX: Float,
    val scaleY: Float,
    val tiltX: Float,
    val tiltY: Float,
)

internal fun computeElasticMenuTransform(
    rawDx: Float,
    rawDy: Float,
    widthPx: Float,
    heightPx: Float,
    deadZonePx: Float,
    maxShiftPx: Float,
    refSpanMinPx: Float,
): ElasticMenuTransform {
    fun softDelta(delta: Float): Float =
        if (abs(delta) <= deadZonePx) 0f else (abs(delta) - deadZonePx) * sign(delta)

    val dx = softDelta(rawDx)
    val dy = softDelta(rawDy)
    val refSpan = min(widthPx.coerceAtLeast(1f), heightPx.coerceAtLeast(1f)).coerceAtLeast(refSpanMinPx)

    val safeMaxShift = maxShiftPx.coerceAtLeast(1f)
    val targetX = tanh((dx * ELASTIC_SHIFT_GAIN) / safeMaxShift) * safeMaxShift
    val targetY = tanh((dy * ELASTIC_SHIFT_GAIN) / safeMaxShift) * safeMaxShift

    val dragDist = hypot(dx, dy)
    val dragNorm = (dragDist / (refSpan * 0.25f)).coerceIn(0f, 1f)
    val basePress = ELASTIC_PRESS_SCALE + (1f - ELASTIC_PRESS_SCALE) * dragNorm

    val ax = tanh((abs(dx) / refSpan) * ELASTIC_STRETCH_GAIN) * ELASTIC_MAX_STRETCH
    val ay = tanh((abs(dy) / refSpan) * ELASTIC_STRETCH_GAIN) * ELASTIC_MAX_STRETCH
    val targetScaleX = basePress + ax - ay * 0.42f
    val targetScaleY = basePress + ay - ax * 0.42f

    val targetTiltY = tanh((dx / refSpan) * 1.8f) * ELASTIC_MAX_TILT_DEG
    val targetTiltX = -tanh((dy / refSpan) * 1.8f) * ELASTIC_MAX_TILT_DEG

    return ElasticMenuTransform(
        shiftX = targetX,
        shiftY = targetY,
        scaleX = targetScaleX,
        scaleY = targetScaleY,
        tiltX = targetTiltX,
        tiltY = targetTiltY,
    )
}

/**
 * Lively elastic drag-to-jelly physics for floating popover menus, sheets, alerts, and cards.
 *
 * Observes pointer movement in [PointerEventPass.Initial] without consuming events so
 * scrolling, row taps, drag-across highlights, and nested sliders keep working unchanged.
 * Tracks touch 1:1 in both axes during active drag via direct `snapTo` updates with
 * symmetric 2D stretch, and finishes with a bouncy spring settle on release.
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
        val pressSpec = spring<Float>(dampingRatio = PRESS_DAMPING, stiffness = PRESS_STIFFNESS)
        activeAnimJob?.cancel()
        activeAnimJob = scope.launch {
            launch { stretchX.animateTo(ELASTIC_PRESS_SCALE, pressSpec) }
            launch { stretchY.animateTo(ELASTIC_PRESS_SCALE, pressSpec) }
        }
    }

    internal fun move(
        localPos: Offset,
        deadZonePx: Float,
        maxShiftPx: Float,
        refSpanMinPx: Float,
    ) {
        if (!enabled) return
        val windowPos = toWindow(localPos)
        val transform = computeElasticMenuTransform(
            rawDx = windowPos.x - downWindow.x,
            rawDy = windowPos.y - downWindow.y,
            widthPx = widthPx,
            heightPx = heightPx,
            deadZonePx = deadZonePx,
            maxShiftPx = maxShiftPx,
            refSpanMinPx = refSpanMinPx,
        )

        activeAnimJob?.cancel()
        activeAnimJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            shiftX.snapTo(transform.shiftX)
            shiftY.snapTo(transform.shiftY)
            stretchX.snapTo(transform.scaleX)
            stretchY.snapTo(transform.scaleY)
            tiltX.snapTo(transform.tiltX)
            tiltY.snapTo(transform.tiltY)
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
        activeAnimJob = null
        shiftX.snapTo(0f)
        shiftY.snapTo(0f)
        stretchX.snapTo(1f)
        stretchY.snapTo(1f)
        tiltX.snapTo(0f)
        tiltY.snapTo(0f)
    }

    private companion object {
        const val PRESS_DAMPING = 0.72f
        const val PRESS_STIFFNESS = 700f
        const val SETTLE_DAMPING = 0.40f
        const val SETTLE_STIFFNESS = 360f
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
        val deadZonePx = 1.5.dp.toPx()
        val maxShiftPx = 18.dp.toPx()
        val refSpanMinPx = 180.dp.toPx()
        awaitEachGesture {
            val first = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            state.begin(first.position)
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == first.id } ?: break
                if (change.changedToUpIgnoreConsumed() || !change.pressed) break
                state.move(change.position, deadZonePx, maxShiftPx, refSpanMinPx)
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
