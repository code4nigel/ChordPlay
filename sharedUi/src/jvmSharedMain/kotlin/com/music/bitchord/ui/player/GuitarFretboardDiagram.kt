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

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.data.playalong.ChordSymbol
import com.music.bitchord.data.playalong.GuitarVoicing

private val DIAGRAM_CONTAINER_SHAPE = RoundedCornerShape(22.dp)
private const val VISIBLE_FRETS = 5
private const val STRING_COUNT = 6

/**
 * Custom artwork-reactive 6-string vertical guitar chord diagram rendered via Compose [Canvas].
 *
 * Supports thick frosted nut vs fret-offset badge (`baseFret > 1`), graduated string thickness,
 * open/muted string markers, rounded barre capsules, optional finger numbers, left-handed mirror,
 * tap-to-cycle voicing transitions (snapping under [reduceAnimation]), and full TalkBack semantics.
 */
@Composable
internal fun GuitarFretboardDiagram(
    voicing: GuitarVoicing,
    chord: ChordSymbol,
    voicingIndex: Int,
    totalVoicings: Int,
    showFingerNumbers: Boolean,
    leftHanded: Boolean,
    accents: ChordPlayLiftedAccents,
    reduceAnimation: Boolean,
    onCycleVoicing: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val displayVoicing = if (leftHanded) voicing.mirroredForLeftHanded() else voicing
    val talkBackSummary = voicing.accessibilityDescription(
        chord = chord,
        voicingIndex = voicingIndex,
        totalVoicings = totalVoicings,
        leftHanded = leftHanded,
    )

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 148.dp, minHeight = 156.dp)
            .clip(DIAGRAM_CONTAINER_SHAPE)
            .background(Color.White.copy(alpha = 0.06f))
            .border(0.75.dp, Color.White.copy(alpha = 0.14f), DIAGRAM_CONTAINER_SHAPE)
            .clickable(
                enabled = totalVoicings > 1,
                role = Role.Button,
                onClick = onCycleVoicing,
            )
            .semantics(mergeDescendants = true) {
                contentDescription = talkBackSummary
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = displayVoicing,
            transitionSpec = {
                if (reduceAnimation) {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                } else {
                    (fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
                        scaleIn(
                            initialScale = 0.96f,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        )) togetherWith fadeOut(spring(stiffness = Spring.StiffnessMedium))
                }
            },
            label = "guitarFretboardVoicing",
        ) { targetVoicing ->
            FretboardCanvas(
                voicing = targetVoicing,
                showFingerNumbers = showFingerNumbers,
                leftHanded = leftHanded,
                accents = accents,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun FretboardCanvas(
    voicing: GuitarVoicing,
    showFingerNumbers: Boolean,
    leftHanded: Boolean,
    accents: ChordPlayLiftedAccents,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    val fretLabelStyle = MaterialTheme.typography.labelSmall.copy(
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        color = accents.highlight.copy(alpha = 0.92f),
    )
    val fingerDotTextColor = if (accents.primary.luminance() > 0.42f) {
        Color(0xFF0E1014)
    } else {
        Color.White
    }
    val fingerNumberStyle = TextStyle(
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        color = fingerDotTextColor,
    )

    Canvas(modifier = modifier) {
        val leftGutterPx = if (voicing.baseFret > 1) 26.dp.toPx() else 10.dp.toPx()
        val rightGutterPx = 10.dp.toPx()
        val topMarkersBandPx = 18.dp.toPx()
        val bottomPadPx = 6.dp.toPx()

        val gridLeft = leftGutterPx
        val gridRight = (size.width - rightGutterPx).coerceAtLeast(gridLeft + 48.dp.toPx())
        val gridTop = topMarkersBandPx
        val gridBottom = (size.height - bottomPadPx).coerceAtLeast(gridTop + 60.dp.toPx())

        val gridWidth = gridRight - gridLeft
        val gridHeight = gridBottom - gridTop
        val stringSpacing = gridWidth / (STRING_COUNT - 1)
        val fretSpacing = gridHeight / VISIBLE_FRETS

        fun stringX(index: Int): Float = gridLeft + index * stringSpacing
        fun fretLineY(row: Int): Float = gridTop + row * fretSpacing
        fun fretCenterY(fret: Int): Float {
            val rel = (fret - voicing.baseFret).coerceIn(0, VISIBLE_FRETS - 1)
            return gridTop + (rel + 0.5f) * fretSpacing
        }

        // Subtle fretboard bed behind strings for reliable readability over saturated album art
        drawRoundRect(
            color = Color(0xFF0E1016).copy(alpha = 0.34f),
            topLeft = Offset(gridLeft - 6.dp.toPx(), gridTop),
            size = Size(gridWidth + 12.dp.toPx(), gridHeight),
            cornerRadius = CornerRadius(6.dp.toPx()),
        )

        // Horizontal fret dividers
        for (row in 1..VISIBLE_FRETS) {
            val y = fretLineY(row)
            drawLine(
                color = Color.White.copy(alpha = 0.16f),
                start = Offset(gridLeft, y),
                end = Offset(gridRight, y),
                strokeWidth = 1.dp.toPx(),
            )
        }

        // Top nut bar (open position) vs fret-offset badge (higher up the neck)
        if (voicing.baseFret == 1) {
            drawLine(
                color = Color.White.copy(alpha = 0.86f),
                start = Offset(gridLeft - 1.5.dp.toPx(), gridTop),
                end = Offset(gridRight + 1.5.dp.toPx(), gridTop),
                strokeWidth = 3.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
        } else {
            drawLine(
                color = Color.White.copy(alpha = 0.24f),
                start = Offset(gridLeft, gridTop),
                end = Offset(gridRight, gridTop),
                strokeWidth = 1.2.dp.toPx(),
            )
            val measuredFret = textMeasurer.measure(
                text = "${voicing.baseFret}fr",
                style = fretLabelStyle,
            )
            drawText(
                textLayoutResult = measuredFret,
                topLeft = Offset(
                    x = (gridLeft - measuredFret.size.width - 5.dp.toPx()).coerceAtLeast(0f),
                    y = fretCenterY(voicing.baseFret) - measuredFret.size.height / 2f,
                ),
            )
        }

        // Six graduated vertical strings (low E thickest -> high e hairline, mirrored for left-handed)
        for (i in 0 until STRING_COUNT) {
            val gaugeFactor = if (leftHanded) {
                (STRING_COUNT - 1 - i) / (STRING_COUNT - 1).toFloat()
            } else {
                i / (STRING_COUNT - 1).toFloat()
            }
            val strokePx = (2.15f - gaugeFactor * 1.20f).dp.toPx()
            val x = stringX(i)
            drawLine(
                color = Color.White.copy(alpha = 0.34f - gaugeFactor * 0.08f),
                start = Offset(x, gridTop),
                end = Offset(x, gridBottom),
                strokeWidth = strokePx,
            )
        }

        // Open (○) and muted (×) indicators above the nut
        val markerCenterY = gridTop - 9.dp.toPx()
        val openRadius = 4.dp.toPx()
        val muteHalf = 3.5.dp.toPx()
        for (i in 0 until STRING_COUNT) {
            val fret = voicing.frets.getOrElse(i) { -1 }
            val x = stringX(i)
            when {
                fret == 0 -> {
                    drawCircle(
                        color = accents.highlight.copy(alpha = 0.92f),
                        radius = openRadius,
                        center = Offset(x, markerCenterY),
                        style = Stroke(width = 1.6.dp.toPx()),
                    )
                }
                fret < 0 -> {
                    drawLine(
                        color = Color.White.copy(alpha = 0.44f),
                        start = Offset(x - muteHalf, markerCenterY - muteHalf),
                        end = Offset(x + muteHalf, markerCenterY + muteHalf),
                        strokeWidth = 1.5.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = Color.White.copy(alpha = 0.44f),
                        start = Offset(x - muteHalf, markerCenterY + muteHalf),
                        end = Offset(x + muteHalf, markerCenterY - muteHalf),
                        strokeWidth = 1.5.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
        }

        val dotRadius = minOf(stringSpacing * 0.34f, fretSpacing * 0.32f, 10.dp.toPx())

        // Barre capsule (drawn beneath higher-fret finger dots)
        val barre = voicing.barre
        if (barre != null) {
            val cy = fretCenterY(barre.fret)
            val startX = stringX(barre.fromString) - dotRadius
            val endX = stringX(barre.toString) + dotRadius
            drawRoundRect(
                color = accents.primary,
                topLeft = Offset(startX, cy - dotRadius),
                size = Size(endX - startX, dotRadius * 2f),
                cornerRadius = CornerRadius(dotRadius, dotRadius),
            )
            drawRoundRect(
                color = accents.filament.copy(alpha = 0.55f),
                topLeft = Offset(startX, cy - dotRadius),
                size = Size(endX - startX, dotRadius * 2f),
                cornerRadius = CornerRadius(dotRadius, dotRadius),
                style = Stroke(width = 1.dp.toPx()),
            )
            if (showFingerNumbers) {
                val anchorX = if (leftHanded) stringX(barre.toString) else stringX(barre.fromString)
                val measured = textMeasurer.measure(barre.finger.toString(), fingerNumberStyle)
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(
                        x = anchorX - measured.size.width / 2f,
                        y = cy - measured.size.height / 2f,
                    ),
                )
            }
        }

        // Individual finger dots
        for (i in 0 until STRING_COUNT) {
            val fret = voicing.frets.getOrElse(i) { -1 }
            if (fret <= 0) continue
            val finger = voicing.fingers.getOrElse(i) { 0 }
            val coveredByBarre = barre != null &&
                fret == barre.fret &&
                i in barre.fromString..barre.toString &&
                finger == barre.finger
            if (coveredByBarre) continue

            val cx = stringX(i)
            val cy = fretCenterY(fret)
            drawCircle(
                color = accents.primary,
                radius = dotRadius,
                center = Offset(cx, cy),
            )
            drawCircle(
                color = accents.filament.copy(alpha = 0.65f),
                radius = dotRadius,
                center = Offset(cx, cy),
                style = Stroke(width = 1.dp.toPx()),
            )
            if (showFingerNumbers && finger > 0) {
                val measured = textMeasurer.measure(finger.toString(), fingerNumberStyle)
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(
                        x = cx - measured.size.width / 2f,
                        y = cy - measured.size.height / 2f,
                    ),
                )
            }
        }
    }
}
