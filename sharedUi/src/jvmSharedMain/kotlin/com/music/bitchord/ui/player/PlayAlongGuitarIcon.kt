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

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import kotlin.math.min

/**
 * Multi-layer artwork-adaptive acoustic guitar mark modeled after ChordPlay's diagonal
 * guitar icon (`guitar.png`).
 *
 * Renders four harmonic color layers derived from [accents] so the icon naturally blends with
 * both dark and light album artwork while preserving high contrast on the neck, soundhole,
 * bridge, and tuning pegs.
 */
@Composable
internal fun PlayAlongGuitarIcon(
    accents: ChordPlayLiftedAccents,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    val bodyColor = remember(accents.primary) {
        if (accents.primary.luminance() < 0.16f) {
            lerpColor(accents.primary, accents.highlight, 0.35f)
        } else {
            accents.primary
        }
    }
    val bodyShadowColor = remember(bodyColor) {
        lerpColor(bodyColor, Color(0xFF0A0C12), 0.38f)
    }
    val headstockColor = remember(bodyColor, accents.secondary) {
        lerpColor(bodyColor, accents.secondary, 0.28f)
    }
    val trimHighlightColor = remember(accents.highlight) {
        lerpColor(accents.highlight, Color(0xFFFFF4DE), 0.36f)
    }
    val pegColor = remember(accents.highlight) {
        lerpColor(accents.highlight, Color(0xFFFFD178), 0.48f)
    }
    val darkWoodColor = Color(0xFF1F222B)

    val semanticsModifier = if (contentDescription != null) {
        modifier.semantics {
            role = Role.Image
            this.contentDescription = contentDescription
        }
    } else {
        modifier
    }

    Canvas(modifier = semanticsModifier) {
        val u = min(size.width, size.height)
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f

        fun buildAcousticBodyPath(offsetX: Float = 0f, offsetY: Float = 0f): Path {
            val ox = cx + offsetX
            val oy = cy + offsetY
            return Path().apply {
                // Local upright guitar centered around canvas middle; rotated +45 deg below.
                moveTo(ox, oy + 0.42f * u)
                // Bottom-right curve of lower bout -> right waist
                cubicTo(
                    ox + 0.24f * u, oy + 0.42f * u,
                    ox + 0.29f * u, oy + 0.22f * u,
                    ox + 0.165f * u, oy + 0.085f * u,
                )
                // Right waist -> right upper bout -> neck joint
                cubicTo(
                    ox + 0.23f * u, oy - 0.02f * u,
                    ox + 0.18f * u, oy - 0.165f * u,
                    ox, oy - 0.165f * u,
                )
                // Left upper bout -> left waist
                cubicTo(
                    ox - 0.18f * u, oy - 0.165f * u,
                    ox - 0.23f * u, oy - 0.02f * u,
                    ox - 0.165f * u, oy + 0.085f * u,
                )
                // Left lower bout -> bottom center
                cubicTo(
                    ox - 0.29f * u, oy + 0.22f * u,
                    ox - 0.24f * u, oy + 0.42f * u,
                    ox, oy + 0.42f * u,
                )
                close()
            }
        }

        fun buildHeadstockPath(): Path = Path().apply {
            val topY = cy - 0.485f * u
            val bottomY = cy - 0.305f * u
            moveTo(cx, topY)
            cubicTo(
                cx + 0.04f * u, topY,
                cx + 0.075f * u, topY + 0.025f * u,
                cx + 0.082f * u, topY + 0.055f * u,
            )
            lineTo(cx + 0.055f * u, bottomY)
            lineTo(cx - 0.055f * u, bottomY)
            lineTo(cx - 0.082f * u, topY + 0.055f * u)
            cubicTo(
                cx - 0.075f * u, topY + 0.025f * u,
                cx - 0.04f * u, topY,
                cx, topY,
            )
            close()
        }

        rotate(degrees = 45f, pivot = Offset(cx, cy)) {
            // 1. Acoustic body shadow bevel (slightly down-right in diagonal space)
            drawPath(
                path = buildAcousticBodyPath(offsetX = 0.026f * u, offsetY = 0.026f * u),
                color = bodyShadowColor,
            )

            // 2. Acoustic body top
            drawPath(
                path = buildAcousticBodyPath(),
                color = bodyColor,
            )

            // 3. Soundhole outer highlight rosette ring & dark core
            val holeCenter = Offset(cx, cy + 0.035f * u)
            drawCircle(
                color = trimHighlightColor,
                radius = 0.095f * u,
                center = holeCenter,
            )
            drawCircle(
                color = darkWoodColor,
                radius = 0.056f * u,
                center = holeCenter,
            )

            // 4. Bridge (dark bar with subtle highlight saddle accent)
            val bridgeW = 0.175f * u
            val bridgeH = 0.052f * u
            val bridgeTop = cy + 0.225f * u
            drawRoundRect(
                color = darkWoodColor,
                topLeft = Offset(cx - bridgeW * 0.5f, bridgeTop),
                size = Size(bridgeW, bridgeH),
                cornerRadius = CornerRadius(0.016f * u, 0.016f * u),
            )
            drawRect(
                color = Color.White.copy(alpha = 0.24f),
                topLeft = Offset(cx - 0.028f * u, bridgeTop),
                size = Size(0.056f * u, bridgeH),
            )

            // 5. Tuning pegs (3 left, 3 right) behind headstock
            val pegStroke = 0.026f * u
            val pegRows = listOf(cy - 0.425f * u, cy - 0.382f * u, cy - 0.339f * u)
            pegRows.forEach { py ->
                drawLine(
                    color = pegColor,
                    start = Offset(cx - 0.115f * u, py),
                    end = Offset(cx + 0.115f * u, py),
                    strokeWidth = pegStroke,
                    cap = StrokeCap.Round,
                )
            }

            // 6. Headstock top cap
            drawPath(
                path = buildHeadstockPath(),
                color = headstockColor,
            )

            // 7. Fretboard neck + bright nut collar
            val neckW = 0.082f * u
            val neckTop = cy - 0.31f * u
            val neckBottom = cy + 0.035f * u
            drawRoundRect(
                color = darkWoodColor,
                topLeft = Offset(cx - neckW * 0.5f, neckTop),
                size = Size(neckW, neckBottom - neckTop),
                cornerRadius = CornerRadius(0.018f * u, 0.018f * u),
            )
            drawRect(
                color = trimHighlightColor,
                topLeft = Offset(cx - neckW * 0.5f, neckTop),
                size = Size(neckW, 0.048f * u),
            )
        }
    }
}
