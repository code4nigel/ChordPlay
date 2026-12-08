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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.tanh
import kotlinx.coroutines.launch

/**
 * Shared neighbor-row elastic pull while swiping a song or queue row horizontally.
 *
 * Lighter than Zenith's heavy pull: ±1 neighbor follows up to ~4.5% of row width and ±2
 * follows up to ~1.8%, settling cleanly without prolonged oscillation. Only modifies
 * [graphicsLayer] translationX on idle neighbors so their own swipe states stay untouched.
 */
internal object SwipeRubber {
    private const val DIVISOR_FRACTION = 0.45f
    private const val NEAR_RATIO = 0.045f
    private const val FAR_RATIO = 0.018f

    private val FOLLOW_NEAR_SPRING = spring<Float>(dampingRatio = 0.68f, stiffness = 460f)
    private val FOLLOW_FAR_SPRING = spring<Float>(dampingRatio = 0.68f, stiffness = 300f)
    private val RELEASE_NEAR_SPRING = spring<Float>(dampingRatio = 0.62f, stiffness = 380f)
    private val RELEASE_FAR_SPRING = spring<Float>(dampingRatio = 0.62f, stiffness = 300f)

    var sourceTop: Float = 0f
    var sourceHeight: Float = 0f
    var releaseTick by mutableIntStateOf(0)
    val near = Animatable(0f)
    val far = Animatable(0f)

    fun followPull(offsetPx: Float, boxWidthPx: Float, scope: kotlinx.coroutines.CoroutineScope) {
        if (boxWidthPx <= 0f) return
        val pull = tanh(offsetPx / (boxWidthPx * DIVISOR_FRACTION))
        scope.launch { near.animateTo(pull * boxWidthPx * NEAR_RATIO, FOLLOW_NEAR_SPRING) }
        scope.launch { far.animateTo(pull * boxWidthPx * FAR_RATIO, FOLLOW_FAR_SPRING) }
    }

    fun release(scope: kotlinx.coroutines.CoroutineScope) {
        scope.launch { near.animateTo(0f, RELEASE_NEAR_SPRING) }
        scope.launch { far.animateTo(0f, RELEASE_FAR_SPRING) }
    }
}

/**
 * Drives [SwipeRubber] from a swipeable row's active [swipeState] and releases neighbors when
 * the drag ends or if the dragged row leaves composition mid-swipe.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SwipeRubberRowEffect(
    swipeState: SwipeToDismissBoxState,
    boxWidth: Float,
    rowBounds: FloatArray,
    reduceAnimation: Boolean,
) {
    val dragFlag = remember { booleanArrayOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            if (dragFlag[0]) {
                dragFlag[0] = false
                SwipeRubber.releaseTick++
            }
        }
    }

    val releaseTick = SwipeRubber.releaseTick
    LaunchedEffect(releaseTick, reduceAnimation) {
        if (reduceAnimation) {
            SwipeRubber.near.snapTo(0f)
            SwipeRubber.far.snapTo(0f)
        } else if (releaseTick > 0 && (SwipeRubber.near.value != 0f || SwipeRubber.far.value != 0f)) {
            SwipeRubber.release(this)
        }
    }

    val dragging = swipeState.dismissDirection != SwipeToDismissBoxValue.Settled
    LaunchedEffect(swipeState, boxWidth, dragging, reduceAnimation) {
        if (reduceAnimation) {
            if (dragFlag[0]) {
                dragFlag[0] = false
                SwipeRubber.near.snapTo(0f)
                SwipeRubber.far.snapTo(0f)
            }
            return@LaunchedEffect
        }
        if (!dragging && dragFlag[0]) {
            dragFlag[0] = false
            SwipeRubber.release(this)
            return@LaunchedEffect
        }
        if (!dragging || boxWidth <= 0f) return@LaunchedEffect
        dragFlag[0] = true
        SwipeRubber.sourceTop = rowBounds[0]
        SwipeRubber.sourceHeight = rowBounds[1]
        snapshotFlow { try { swipeState.requireOffset() } catch (_: Exception) { 0f } }
            .collect { offset ->
                SwipeRubber.followPull(offset, boxWidth, this)
            }
    }
}

/**
 * Records this row's root-Y position & height in [rowBounds] and translates adjacent ±1 / ±2
 * rows horizontally using [SwipeRubber] while another row is being swiped.
 */
internal fun Modifier.swipeRubberNeighbor(
    rowBounds: FloatArray,
    reduceAnimation: Boolean,
): Modifier = this
    .onGloballyPositioned {
        rowBounds[0] = it.positionInRoot().y
        rowBounds[1] = it.size.height.toFloat()
    }
    .graphicsLayer {
        if (reduceAnimation) return@graphicsLayer
        val sourceHeight = SwipeRubber.sourceHeight
        if (sourceHeight <= 0f) return@graphicsLayer
        val rowDelta = abs(((rowBounds[0] - SwipeRubber.sourceTop) / sourceHeight).roundToInt())
        translationX = when (rowDelta) {
            1 -> SwipeRubber.near.value
            2 -> SwipeRubber.far.value
            else -> 0f
        }
    }
