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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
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

enum class WinterSnowSurfaceStyle {
    MINI_PLAYER,
    BOTTOM_DOCK,
    SEARCH_CIRCLE,
}

private data class FrostDustPoint(
    val xFrac: Float,
    val yFrac: Float,
    val radiusDp: Float,
    val alpha: Float,
)

private val DockFrostDustPoints: List<FrostDustPoint> by lazy {
    val rng = Random(20261231)
    List(38) { idx ->
        // Bias micro-dust near upper & lower glass rims for natural frost buildup
        val rimBias = if (idx % 3 != 0) {
            if (idx % 2 == 0) rng.nextFloat() * 0.32f else 1f - rng.nextFloat() * 0.28f
        } else {
            0.25f + rng.nextFloat() * 0.50f
        }
        FrostDustPoint(
            xFrac = 0.03f + rng.nextFloat() * 0.94f,
            yFrac = rimBias,
            radiusDp = 0.45f + rng.nextFloat() * 0.85f,
            alpha = 0.12f + rng.nextFloat() * 0.28f,
        )
    }
}

/**
 * Draws frosted icy edges, micro-snow dust inside the pill outline, and fluffy
 * unclipped snow drifts resting along the top rim of the mini-player or dock pills.
 * Apply BEFORE `.clip(...)` so snow crests rise naturally above the top glass edge.
 */
fun Modifier.winterDockSnowOverlay(
    enabled: Boolean,
    style: WinterSnowSurfaceStyle,
): Modifier {
    if (!enabled) return this
    return this.drawWithContent {
        drawContent()
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@drawWithContent

        val cornerR = minOf(w, h) * 0.5f
        val pillPath = Path().apply {
            addRoundRect(
                RoundRect(
                    rect = Rect(0f, 0f, w, h),
                    cornerRadius = CornerRadius(cornerR, cornerR),
                ),
            )
        }

        // 1. Frosted icy inner rim + micro-snow dust clipped strictly to the pill outline
        clipPath(pillPath) {
            // Soft icy mist across top & bottom borders
            drawRect(
                brush = Brush.verticalGradient(
                    0.0f to Color(0x36EEF7FF),
                    0.26f to Color.Transparent,
                    0.76f to Color.Transparent,
                    1.0f to Color(0x22D6ECFF),
                ),
            )
            // Delicate icy inner border stroke
            drawRoundRect(
                brush = Brush.verticalGradient(
                    0.0f to Color(0x88FFFFFF),
                    0.45f to Color(0x28D6ECFF),
                    1.0f to Color(0x58E8F4FF),
                ),
                cornerRadius = CornerRadius(cornerR, cornerR),
                style = Stroke(width = 1.4.dp.toPx()),
            )
            // Frost speckles
            val dustCount = if (style == WinterSnowSurfaceStyle.SEARCH_CIRCLE) 16 else DockFrostDustPoints.size
            for (i in 0 until dustCount) {
                val p = DockFrostDustPoints[i]
                drawCircle(
                    color = Color.White.copy(alpha = p.alpha),
                    radius = p.radiusDp.dp.toPx(),
                    center = Offset(p.xFrac * w, p.yFrac * h),
                )
            }
        }

        // 2. Fluffy snow drifts cresting along the top edge (unclipped)
        when (style) {
            WinterSnowSurfaceStyle.MINI_PLAYER -> {
                drawTopSnowDrift(w, 0.72f, 0.95f, crestDp = 4.2f, dipDp = 2.6f)
                drawTopSnowDrift(w, 0.10f, 0.25f, crestDp = 2.1f, dipDp = 1.4f)
            }
            WinterSnowSurfaceStyle.BOTTOM_DOCK -> {
                drawTopSnowDrift(w, 0.04f, 0.24f, crestDp = 4.2f, dipDp = 2.8f)
                drawTopSnowDrift(w, 0.50f, 0.82f, crestDp = 4.0f, dipDp = 2.6f)
            }
            WinterSnowSurfaceStyle.SEARCH_CIRCLE -> {
                drawTopSnowDrift(w, 0.20f, 0.80f, crestDp = 4.0f, dipDp = 2.4f)
            }
        }
    }
}

private fun DrawScope.drawTopSnowDrift(
    width: Float,
    startFrac: Float,
    endFrac: Float,
    crestDp: Float,
    dipDp: Float,
) {
    val x0 = width * startFrac
    val x1 = width * endFrac
    val span = (x1 - x0).coerceAtLeast(1f)
    val crest = crestDp.dp.toPx()
    val dip = dipDp.dp.toPx()
    val yRim = 0.6.dp.toPx()

    val driftPath = Path().apply {
        moveTo(x0, yRim)
        // Left shoulder rising into two soft snow pillows
        cubicTo(
            x0 + span * 0.14f, -crest * 0.75f,
            x0 + span * 0.34f, -crest * 1.05f,
            x0 + span * 0.52f, -crest * 0.62f,
        )
        // Right fuller pillow sloping down into the glass rim
        cubicTo(
            x0 + span * 0.68f, -crest * 1.10f,
            x0 + span * 0.86f, -crest * 0.78f,
            x1, yRim + dip * 0.22f,
        )
        // Soft draped underside hugging the pill top edge
        cubicTo(
            x0 + span * 0.76f, yRim + dip,
            x0 + span * 0.56f, yRim + dip * 0.45f,
            x0 + span * 0.36f, yRim + dip * 0.92f,
        )
        cubicTo(
            x0 + span * 0.18f, yRim + dip * 0.55f,
            x0 + span * 0.06f, yRim + dip * 0.35f,
            x0, yRim,
        )
        close()
    }

    // Soft underside drop shadow onto the frosted glass
    drawPath(
        path = Path().apply {
            addPath(driftPath, Offset(0f, 1.3.dp.toPx()))
        },
        color = Color(0x456E90B0),
    )

    // Fluffy shaded snow mound
    drawPath(
        path = driftPath,
        brush = Brush.verticalGradient(
            0.0f to Color.White,
            0.58f to Color(0xFFF3F8FF),
            1.0f to Color(0xFFD5E6F7),
            startY = -crest,
            endY = yRim + dip,
        ),
    )
}

/**
 * Tiny snow cap perched on top of selected Winter dock icons (`Home`, `Podcasts`, `Library`),
 * styled to sit cleanly on top of the 25dp navigation glyphs.
 */
@Composable
fun WinterIconSnowCap(
    tabIndex: Int,
    modifier: Modifier = Modifier,
) {
    if (tabIndex !in setOf(0, 2, 3)) return
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val capPath = when (tabIndex) {
            // Home roof chevron snow cap
            0 -> Path().apply {
                moveTo(w * 0.10f, h * 0.42f)
                quadraticTo(w * 0.30f, h * 0.16f, w * 0.50f, h * 0.05f)
                quadraticTo(w * 0.70f, h * 0.16f, w * 0.90f, h * 0.42f)
                quadraticTo(w * 0.74f, h * 0.47f, w * 0.50f, h * 0.25f)
                quadraticTo(w * 0.26f, h * 0.47f, w * 0.10f, h * 0.42f)
                close()
            }
            // Podcasts microphone top dome cap
            2 -> Path().apply {
                moveTo(w * 0.30f, h * 0.26f)
                cubicTo(w * 0.34f, h * 0.04f, w * 0.66f, h * 0.04f, w * 0.70f, h * 0.26f)
                quadraticTo(w * 0.58f, h * 0.34f, w * 0.50f, h * 0.29f)
                quadraticTo(w * 0.42f, h * 0.34f, w * 0.30f, h * 0.26f)
                close()
            }
            // Library top horizontal shelf/book cap
            else -> Path().apply {
                moveTo(w * 0.20f, h * 0.20f)
                cubicTo(w * 0.32f, h * 0.06f, w * 0.68f, h * 0.06f, w * 0.80f, h * 0.20f)
                quadraticTo(w * 0.62f, h * 0.29f, w * 0.50f, h * 0.25f)
                quadraticTo(w * 0.38f, h * 0.29f, w * 0.20f, h * 0.20f)
                close()
            }
        }
        drawPath(
            path = capPath,
            brush = Brush.verticalGradient(
                colors = listOf(Color.White, Color(0xFFE1EEFB)),
                startY = 0f,
                endY = h * 0.48f,
            ),
        )
    }
}
