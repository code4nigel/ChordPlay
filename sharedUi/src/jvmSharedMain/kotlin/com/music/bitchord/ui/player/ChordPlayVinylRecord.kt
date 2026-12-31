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
package com.music.bitchord.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import kotlinx.coroutines.isActive

/**
 * Full centered spinning vinyl turntable disc with micro-grooves, anisotropic light sheen,
 * rotating center album-art label, metallic spindle hub, and an animated metallic tonearm
 * in [PlayerLayoutMode.VINYL_RECORD].
 */
@Composable
fun ChordPlayVinylRecord(
    model: Any?,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val disableInfiniteLoops by PlayerSettings.disableInfiniteLoops.collectAsStateWithLifecycle()
    val isForeground = com.music.bitchord.ui.rememberIsForeground()
    val currentRotation = remember { Animatable(0f) }

    LaunchedEffect(isPlaying, isForeground, reduceAnimation, disableInfiniteLoops) {
        if (isPlaying && isForeground && !reduceAnimation && !disableInfiniteLoops) {
            while (isActive) {
                currentRotation.animateTo(
                    targetValue = currentRotation.value + 360f,
                    animationSpec = tween(durationMillis = 6500, easing = LinearEasing),
                )
            }
        }
    }

    val tonearmAngle by animateFloatAsState(
        targetValue = if (isPlaying) 25f else 0f,
        animationSpec = if (reduceAnimation) {
            snap()
        } else {
            tween(durationMillis = 480, easing = FastOutSlowInEasing)
        },
        label = "vinylTonearmAngle",
    )

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        // Centered vinyl platter & grooved disc
        Box(
            modifier = Modifier
                .fillMaxSize(0.86f)
                .shadow(20.dp, CircleShape, spotColor = Color.Black)
                .clip(CircleShape)
                .background(Color(0xFF0E0F12))
                .border(1.dp, Color(0x28FFFFFF), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            // Grooved vinyl surface with realistic anisotropic light sheen
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = this.center
                val maxR = size.minDimension / 2f
                val labelR = maxR * 0.36f

                // Subtle platter depth gradient
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to Color(0xFF15171C),
                        0.72f to Color(0xFF0D0E11),
                        1.0f to Color(0xFF181A20),
                        center = center,
                        radius = maxR,
                    ),
                    radius = maxR,
                    center = center,
                )

                // Micro-grooves between the center label and the outer run-in groove
                var r = labelR + 4f
                val step = 4.5f
                var idx = 0
                while (r < maxR - 8f) {
                    val alpha = if (idx % 4 == 0) 0.11f else 0.06f
                    drawCircle(
                        color = Color.White.copy(alpha = alpha),
                        radius = r,
                        center = center,
                        style = Stroke(width = 1f),
                    )
                    r += step
                    idx++
                }

                // Outer lead-in groove
                drawCircle(
                    color = Color(0x30FFFFFF),
                    radius = maxR - 4f,
                    center = center,
                    style = Stroke(width = 1.5f),
                )

                // Inner lead-out groove
                drawCircle(
                    color = Color(0x30FFFFFF),
                    radius = labelR + 2f,
                    center = center,
                    style = Stroke(width = 1.5f),
                )

                // Anisotropic light sheen reflecting overhead lighting on the micro-grooves
                val sheenBrush = Brush.sweepGradient(
                    0.00f to Color.Transparent,
                    0.10f to Color(0x1CFFFFFF),
                    0.22f to Color.Transparent,
                    0.50f to Color.Transparent,
                    0.60f to Color(0x1CFFFFFF),
                    0.72f to Color.Transparent,
                    1.00f to Color.Transparent,
                )
                drawCircle(
                    brush = sheenBrush,
                    radius = maxR,
                    center = center,
                )
            }

            // Center album-art label that rotates with playback
            Box(
                modifier = Modifier
                    .fillMaxSize(0.36f)
                    .graphicsLayer { rotationZ = currentRotation.value }
                    .clip(CircleShape)
                    .border(1.5.dp, Color(0x3DFFFFFF), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = model,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Metallic spindle hub fixed at exact center
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                Color(0xFFD5D8E0),
                                Color(0xFF7B808C),
                                Color(0xFFE4E7EE),
                            ),
                        ),
                    )
                    .border(1.dp, Color(0x80FFFFFF), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF0B0C0F))
                        .border(0.75.dp, Color(0x55FFFFFF), CircleShape),
                )
            }
        }

        // Animated metallic tonearm in top-right corner
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val pivot = Offset(w * 0.90f, h * 0.13f)
            val baseRadius = w * 0.068f

            // Gimbal pivot base ring & shadow
            drawCircle(
                color = Color.Black.copy(alpha = 0.45f),
                radius = baseRadius * 1.15f,
                center = pivot + Offset(1.dp.toPx(), 3.dp.toPx()),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF565B66),
                        Color(0xFF282B33),
                        Color(0xFF17191E),
                    ),
                    center = pivot - Offset(baseRadius * 0.25f, baseRadius * 0.25f),
                    radius = baseRadius * 1.4f,
                ),
                radius = baseRadius,
                center = pivot,
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.22f),
                radius = baseRadius,
                center = pivot,
                style = Stroke(width = 1.2.dp.toPx()),
            )

            // Rotating tonearm assembly anchored at gimbal pivot
            rotate(degrees = tonearmAngle, pivot = pivot) {
                val counterweightTop = Offset(pivot.x - w * 0.008f, pivot.y - h * 0.065f)
                val elbow = Offset(pivot.x + w * 0.042f, pivot.y + h * 0.25f)
                val headshellStart = Offset(pivot.x + w * 0.025f, pivot.y + h * 0.34f)
                val headshellEnd = Offset(pivot.x + w * 0.004f, pivot.y + h * 0.405f)

                val metalBrush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFFE3E6EE),
                        Color(0xFF9096A4),
                        Color(0xFFD2D6E0),
                    ),
                    start = counterweightTop,
                    end = headshellEnd,
                )

                // Tonearm shadow
                val shadowOffset = Offset(2.dp.toPx(), 4.dp.toPx())
                val shadowPath = Path().apply {
                    moveTo(counterweightTop.x + shadowOffset.x, counterweightTop.y + shadowOffset.y)
                    lineTo(pivot.x + shadowOffset.x, pivot.y + shadowOffset.y)
                    lineTo(elbow.x + shadowOffset.x, elbow.y + shadowOffset.y)
                    lineTo(headshellStart.x + shadowOffset.x, headshellStart.y + shadowOffset.y)
                }
                drawPath(
                    path = shadowPath,
                    color = Color.Black.copy(alpha = 0.40f),
                    style = Stroke(
                        width = 4.5.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )

                // Counterweight cylinder behind pivot
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color(0xFF434752), Color(0xFFB4B9C6), Color(0xFF393D47)),
                        startX = counterweightTop.x - 8.dp.toPx(),
                        endX = counterweightTop.x + 8.dp.toPx(),
                    ),
                    topLeft = Offset(counterweightTop.x - 7.dp.toPx(), counterweightTop.y - 6.dp.toPx()),
                    size = Size(14.dp.toPx(), 16.dp.toPx()),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                )

                // Metallic S-curve arm tube
                val armPath = Path().apply {
                    moveTo(counterweightTop.x, counterweightTop.y + 4.dp.toPx())
                    lineTo(pivot.x, pivot.y)
                    lineTo(elbow.x, elbow.y)
                    lineTo(headshellStart.x, headshellStart.y)
                }
                drawPath(
                    path = armPath,
                    brush = metalBrush,
                    style = Stroke(
                        width = 4.2.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )

                // Specular highlight along arm tube
                drawLine(
                    color = Color.White.copy(alpha = 0.45f),
                    start = pivot,
                    end = elbow,
                    strokeWidth = 1.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )

                // Angled headshell & cartridge
                drawLine(
                    color = Color(0xFF1D1F26),
                    start = headshellStart,
                    end = headshellEnd,
                    strokeWidth = 8.5.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = Color(0xFF9EA4B3),
                    start = headshellStart,
                    end = headshellEnd,
                    strokeWidth = 1.4.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                // Stylus needle dot
                drawCircle(
                    color = Color(0xFFEAECEF),
                    radius = 1.6.dp.toPx(),
                    center = headshellEnd,
                )
            }

            // Top gimbal cap over pivot
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFDFE3EC), Color(0xFF6B707D)),
                    center = pivot - Offset(2.dp.toPx(), 2.dp.toPx()),
                    radius = baseRadius * 0.65f,
                ),
                radius = baseRadius * 0.48f,
                center = pivot,
            )
        }
    }
}
