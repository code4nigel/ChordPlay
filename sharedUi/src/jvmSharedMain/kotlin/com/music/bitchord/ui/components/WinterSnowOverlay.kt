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

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.ui.player.PlayerSettings
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private data class SnowFlakeSeed(
    val xFraction: Float,
    val yOffset: Float,
    val radiusDp: Float,
    val speedPerSec: Float,
    val swayAmplitudeDp: Float,
    val swayFreq: Float,
    val phase: Float,
    val alpha: Float,
    val isCrystal: Boolean,
)

/**
 * Subtle, non-interactive falling snow overlay for Winter seasonal mode.
 */
@Composable
fun WinterSnowOverlay(
    modifier: Modifier = Modifier,
    flakeCount: Int = 32,
) {
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val disableInfiniteLoops by PlayerSettings.disableInfiniteLoops.collectAsStateWithLifecycle()
    val animate = !reduceAnimation && !disableInfiniteLoops

    val flakes = remember(flakeCount) {
        val rng = Random(20261225)
        List(flakeCount) { index ->
            SnowFlakeSeed(
                xFraction = rng.nextFloat(),
                yOffset = rng.nextFloat(),
                radiusDp = 1.2f + rng.nextFloat() * 2.1f,
                speedPerSec = 0.022f + rng.nextFloat() * 0.032f,
                swayAmplitudeDp = 6f + rng.nextFloat() * 14f,
                swayFreq = 0.6f + rng.nextFloat() * 0.9f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
                alpha = 0.14f + rng.nextFloat() * 0.24f,
                isCrystal = index % 6 == 0,
            )
        }
    }

    var elapsedSeconds by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(animate) {
        if (!animate) return@LaunchedEffect
        var startMs = -1L
        while (true) {
            withFrameMillis { frameMs ->
                if (startMs < 0L) startMs = frameMs
                elapsedSeconds = (frameMs - startMs) / 1000f
            }
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        for (flake in flakes) {
            val yFrac = if (animate) {
                (flake.yOffset + elapsedSeconds * flake.speedPerSec) % 1f
            } else {
                flake.yOffset
            }
            val y = yFrac * h
            val swayPx = if (animate) {
                sin(elapsedSeconds * flake.swayFreq + flake.phase) * flake.swayAmplitudeDp.dp.toPx()
            } else {
                0f
            }
            val x = ((flake.xFraction * w) + swayPx).coerceIn(0f, w)

            // Fade softly near top edge and lower third so the center/bottom UI stays crisp
            val topFade = (yFrac / 0.06f).coerceIn(0f, 1f)
            val bottomFade = (1f - (yFrac - 0.55f).coerceAtLeast(0f) / 0.45f).coerceIn(0.25f, 1f)
            val alpha = flake.alpha * topFade * bottomFade
            val radiusPx = flake.radiusDp.dp.toPx()

            if (flake.isCrystal) {
                drawTinyCrystal(
                    center = Offset(x, y),
                    armLength = radiusPx * 1.45f,
                    color = Color.White.copy(alpha = alpha * 0.92f),
                )
            } else {
                drawCircle(
                    color = Color.White.copy(alpha = alpha),
                    radius = radiusPx,
                    center = Offset(x, y),
                )
            }
        }
    }
}

private fun DrawScope.drawTinyCrystal(
    center: Offset,
    armLength: Float,
    color: Color,
) {
    val stroke = (armLength * 0.28f).coerceAtLeast(1f)
    for (i in 0 until 3) {
        val angle = (i * 60.0) * (PI / 180.0)
        val dx = (cos(angle) * armLength).toFloat()
        val dy = (sin(angle) * armLength).toFloat()
        drawLine(
            color = color,
            start = Offset(center.x - dx, center.y - dy),
            end = Offset(center.x + dx, center.y + dy),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

/**
 * Miniature Santa hat perched on the top-right corner of the profile avatar in Winter mode.
 */
@Composable
fun MiniSantaHat(
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(18.dp)) {
        val w = size.width
        val h = size.height

        // Tilted red hat cone
        val hatPath = Path().apply {
            moveTo(w * 0.14f, h * 0.68f)
            quadraticTo(w * 0.42f, h * 0.08f, w * 0.84f, h * 0.34f)
            quadraticTo(w * 0.78f, h * 0.52f, w * 0.72f, h * 0.72f)
            close()
        }
        drawPath(
            path = hatPath,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFE53935), Color(0xFFB71C1C)),
                start = Offset(w * 0.2f, h * 0.2f),
                end = Offset(w * 0.8f, h * 0.75f),
            ),
        )

        // Fluffy white brim
        drawLine(
            color = Color(0xFFF7FAFF),
            start = Offset(w * 0.12f, h * 0.70f),
            end = Offset(w * 0.74f, h * 0.76f),
            strokeWidth = h * 0.22f,
            cap = StrokeCap.Round,
        )

        // White pom-pom at tip
        drawCircle(
            color = Color(0xFFF7FAFF),
            radius = w * 0.135f,
            center = Offset(w * 0.86f, h * 0.36f),
        )
    }
}
