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
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.tanh
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Shared neighbor-row elastic pull while swiping a song or queue row horizontally.
 *
 * Uses synchronous `snapTo` tracking during live drags so ±1 / ±2 neighbors follow at
 * full display refresh rate without coroutine spring pile-up, then settles smoothly with
 * damped springs on release.
 */
internal object SwipeRubber {
    private const val DIVISOR_FRACTION = 0.38f
    private const val NEAR_RATIO = 0.055f
    private const val FAR_RATIO = 0.022f

    private val RELEASE_NEAR_SPRING = spring<Float>(dampingRatio = 0.52f, stiffness = 360f)
    private val RELEASE_FAR_SPRING = spring<Float>(dampingRatio = 0.54f, stiffness = 300f)

    var sourceTop by mutableFloatStateOf(0f)
    var sourceHeight by mutableFloatStateOf(0f)
    var releaseTick by mutableIntStateOf(0)
    val near = Animatable(0f)
    val far = Animatable(0f)

    private var followJob: Job? = null
    private var releaseJob: Job? = null

    fun followPull(offsetPx: Float, boxWidthPx: Float, scope: CoroutineScope) {
        if (boxWidthPx <= 0f) return
        val pull = tanh(offsetPx / (boxWidthPx * DIVISOR_FRACTION))
        releaseJob?.cancel()
        followJob?.cancel()
        followJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            near.snapTo(pull * boxWidthPx * NEAR_RATIO)
            far.snapTo(pull * boxWidthPx * FAR_RATIO)
        }
    }

    fun release(scope: CoroutineScope) {
        followJob?.cancel()
        releaseJob?.cancel()
        releaseJob = scope.launch {
            launch { near.animateTo(0f, RELEASE_NEAR_SPRING) }
            launch { far.animateTo(0f, RELEASE_FAR_SPRING) }
        }
    }

    suspend fun snapZero() {
        followJob?.cancel()
        releaseJob?.cancel()
        near.snapTo(0f)
        far.snapTo(0f)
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

@Immutable
data class SwipeActionSpec(
    val icon: ImageVector,
    val label: String,
    val accentColor: Color,
)

internal fun shouldLockHorizontalSwipe(
    totalX: Float,
    totalY: Float,
    horizontalSlop: Float,
): Boolean = abs(totalX) >= horizontalSlop && abs(totalX) >= abs(totalY) * 0.75f

internal fun computeElasticSwipeOffset(
    rawDrag: Float,
    threshold: Float,
    maxTravelPx: Float,
): Float {
    val absDrag = abs(rawDrag)
    val safeThreshold = threshold.coerceAtLeast(1f)
    val extraRange = (maxTravelPx - safeThreshold).coerceAtLeast(1f)
    val visualAbs = if (absDrag <= safeThreshold) {
        absDrag
    } else {
        safeThreshold + extraRange * tanh((absDrag - safeThreshold) / extraRange)
    }
    return visualAbs * sign(rawDrag)
}

/**
 * Custom rubber-band horizontal swipe container with elastic pill reveal and neighbor pull.
 *
 * Uses [detectHorizontalDragGestures] so vertical list scrolling is never intercepted, maps
 * drag past the arm threshold through an asymptotic `tanh` curve, pops a circular icon badge
 * with tick haptics when armed, and rebounds cleanly with a damped spring on release.
 */
@Composable
internal fun ElasticSwipeRow(
    canSwipeRight: Boolean,
    canSwipeLeft: Boolean,
    rightAction: SwipeActionSpec?,
    leftAction: SwipeActionSpec?,
    onSwipeRight: (() -> Unit)?,
    onSwipeLeft: (() -> Unit)?,
    rowBackground: Color,
    reduceAnimation: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val armMaxPx = with(density) { 72.dp.toPx() }
    val maxTravelPx = with(density) { 116.dp.toPx() }

    val rowBounds = remember { floatArrayOf(0f, 0f) }
    var boxWidth by remember { mutableFloatStateOf(0f) }

    val offsetX = remember { Animatable(0f) }
    val badgePop = remember { Animatable(1f) }
    var activeJob by remember { mutableStateOf<Job?>(null) }
    var popJob by remember { mutableStateOf<Job?>(null) }
    val draggingFlag = remember { booleanArrayOf(false) }

    val rightEnabled = canSwipeRight && rightAction != null
    val leftEnabled = canSwipeLeft && leftAction != null
    val currentCanRight by rememberUpdatedState(rightEnabled)
    val currentCanLeft by rememberUpdatedState(leftEnabled)
    val currentOnRight by rememberUpdatedState(onSwipeRight)
    val currentOnLeft by rememberUpdatedState(onSwipeLeft)
    val currentReduce by rememberUpdatedState(reduceAnimation)

    DisposableEffect(Unit) {
        onDispose {
            if (draggingFlag[0]) {
                draggingFlag[0] = false
                SwipeRubber.releaseTick++
            }
        }
    }

    val releaseTick = SwipeRubber.releaseTick
    LaunchedEffect(releaseTick, reduceAnimation) {
        if (reduceAnimation) {
            SwipeRubber.snapZero()
        } else if (releaseTick > 0 && (SwipeRubber.near.value != 0f || SwipeRubber.far.value != 0f)) {
            SwipeRubber.release(this)
        }
    }

    val armPx = if (boxWidth > 0f) min(armMaxPx, boxWidth * 0.24f).coerceAtLeast(1f) else armMaxPx

    Box(
        modifier = modifier
            .onSizeChanged { boxWidth = it.width.toFloat() }
            .swipeRubberNeighbor(rowBounds = rowBounds, reduceAnimation = reduceAnimation)
            .pointerInput(rightEnabled, leftEnabled) {
                if (!rightEnabled && !leftEnabled) return@pointerInput
                val horizontalSlop = viewConfiguration.touchSlop * 0.45f
                val verticalSlop = viewConfiguration.touchSlop * 0.85f

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var totalX = 0f
                    var totalY = 0f
                    var lockedHorizontal = false
                    var rawDrag = 0f
                    var armed = false
                    var armedDir = 0
                    var finishedByUp = false

                    fun applyDragDelta(deltaX: Float) {
                        rawDrag += deltaX
                        if (!currentCanRight && rawDrag > 0f) rawDrag = 0f
                        if (!currentCanLeft && rawDrag < 0f) rawDrag = 0f

                        val width = boxWidth.coerceAtLeast(1f)
                        val threshold = min(armMaxPx, width * 0.24f).coerceAtLeast(1f)
                        val absDrag = abs(rawDrag)
                        val visualOffset = computeElasticSwipeOffset(
                            rawDrag = rawDrag,
                            threshold = threshold,
                            maxTravelPx = maxTravelPx,
                        )

                        activeJob?.cancel()
                        activeJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                            offsetX.snapTo(visualOffset)
                        }

                        if (!currentReduce) {
                            SwipeRubber.followPull(visualOffset, width, scope)
                        }

                        val curDir = when {
                            rawDrag > 0f -> 1
                            rawDrag < 0f -> -1
                            else -> 0
                        }
                        if (absDrag >= threshold && curDir != 0) {
                            if (!armed || armedDir != curDir) {
                                armed = true
                                armedDir = curDir
                                haptics.play(Haptic.Tick)
                                if (!currentReduce) {
                                    popJob?.cancel()
                                    popJob = scope.launch {
                                        badgePop.snapTo(1.18f)
                                        badgePop.animateTo(
                                            1f,
                                            spring(dampingRatio = 0.45f, stiffness = 520f),
                                        )
                                    }
                                }
                            }
                        } else if (armed && absDrag < threshold * 0.82f) {
                            armed = false
                            armedDir = 0
                        }
                    }

                    fun finishDrag(commit: Boolean) {
                        if (commit && armed) {
                            haptics.play(Haptic.Select)
                            if (armedDir > 0) currentOnRight?.invoke()
                            else if (armedDir < 0) currentOnLeft?.invoke()
                        }
                        if (draggingFlag[0]) {
                            draggingFlag[0] = false
                            if (currentReduce) {
                                scope.launch { SwipeRubber.snapZero() }
                            } else {
                                SwipeRubber.release(scope)
                            }
                        }
                        activeJob?.cancel()
                        activeJob = scope.launch {
                            if (currentReduce) {
                                offsetX.animateTo(0f, tween(durationMillis = 120))
                            } else {
                                offsetX.animateTo(
                                    0f,
                                    spring(dampingRatio = 0.56f, stiffness = 420f),
                                )
                            }
                        }
                    }

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                            finishedByUp = true
                            break
                        }
                        if (change.isConsumed && !lockedHorizontal) {
                            break
                        }
                        val delta = change.positionChange()
                        if (!lockedHorizontal) {
                            totalX += delta.x
                            totalY += delta.y
                            if (shouldLockHorizontalSwipe(totalX, totalY, horizontalSlop)) {
                                val canLock = (totalX > 0f && currentCanRight) || (totalX < 0f && currentCanLeft)
                                if (canLock) {
                                    lockedHorizontal = true
                                    draggingFlag[0] = true
                                    SwipeRubber.sourceTop = rowBounds[0]
                                    SwipeRubber.sourceHeight = rowBounds[1]
                                    change.consume()
                                    applyDragDelta(totalX)
                                } else {
                                    break
                                }
                            } else if (abs(totalY) >= verticalSlop && abs(totalY) > abs(totalX) * 1.35f) {
                                break
                            }
                        } else {
                            change.consume()
                            applyDragDelta(delta.x)
                        }
                    }

                    if (lockedHorizontal) {
                        finishDrag(commit = finishedByUp)
                    }
                }
            },
    ) {
        val currentOffset = offsetX.value
        if (abs(currentOffset) > 0.5f) {
            val isRight = currentOffset > 0f
            val spec = if (isRight) rightAction else leftAction
            if (spec != null) {
                val progress = (abs(currentOffset) / armPx).coerceIn(0f, 1f)
                val accent = spec.accentColor
                val pillFill = accent.copy(alpha = lerp(0.14f, 0.28f, progress))
                val pillRim = accent.copy(alpha = lerp(0.22f, 0.48f, progress))
                val badgeFill = accent.copy(alpha = lerp(0.76f, 1f, progress))
                val iconTint = if (accent.luminance() < 0.55f) Color.White else Color(0xFF121212)
                val labelColor = if (accent.luminance() < 0.35f) {
                    lerpColor(accent, Color.White, 0.58f)
                } else {
                    accent
                }
                val labelAlpha = ((progress - 0.16f) / 0.58f).coerceIn(0f, 1f)
                val badgeScale = lerp(0.68f, 1f, progress) * badgePop.value

                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .drawWithContent {
                            val off = offsetX.value
                            if (off > 0f) {
                                clipRect(left = 0f, top = 0f, right = off, bottom = size.height) {
                                    this@drawWithContent.drawContent()
                                }
                            } else if (off < 0f) {
                                clipRect(left = size.width + off, top = 0f, right = size.width, bottom = size.height) {
                                    this@drawWithContent.drawContent()
                                }
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    contentAlignment = if (isRight) Alignment.CenterStart else Alignment.CenterEnd,
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(pillFill)
                            .border(0.75.dp, pillRim, RoundedCornerShape(16.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        if (isRight) {
                            SwipeIconBadge(spec.icon, badgeFill, iconTint, badgeScale)
                            if (labelAlpha > 0.02f) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = spec.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = labelColor.copy(alpha = labelAlpha),
                                    maxLines = 1,
                                )
                            }
                        } else {
                            if (labelAlpha > 0.02f) {
                                Text(
                                    text = spec.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = labelColor.copy(alpha = labelAlpha),
                                    maxLines = 1,
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            SwipeIconBadge(spec.icon, badgeFill, iconTint, badgeScale)
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .graphicsLayer { translationX = offsetX.value }
                .background(rowBackground),
        ) {
            content()
        }
    }
}

@Composable
private fun SwipeIconBadge(
    icon: ImageVector,
    fill: Color,
    tint: Color,
    scale: Float,
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(fill),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
    }
}
