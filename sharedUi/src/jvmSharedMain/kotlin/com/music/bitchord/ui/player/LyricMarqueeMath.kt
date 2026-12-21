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

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.layout
import com.music.bitchord.data.lyrics.LyricLine

/** Pixel span and timing window for one word inside a single-line lyric layout. */
internal data class WordSpanBounds(
    val startMs: Long,
    val endMs: Long,
    val leftPx: Float,
    val rightPx: Float,
)

/** Which horizontal edges should display a soft fade mask for a marquee viewport. */
internal data class LyricMarqueeEdgeFades(
    val fadeLeft: Boolean,
    val fadeRight: Boolean,
)

private fun smoothStep(t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}

/**
 * Computes horizontal scroll offset (px) for a line-synced 1-line lyric so long
 * lines glide smoothly across their overflow over the line's duration instead
 * of truncating. Short lines stay stationary at `0f`.
 */
internal fun computeLineSyncedMarqueeOffset(
    nowMs: Long,
    lineStartMs: Long,
    lineEndMs: Long,
    textWidthPx: Float,
    viewportWidthPx: Float,
    leadHoldFraction: Float = 0.12f,
    tailHoldFraction: Float = 0.12f,
): Float {
    val overflow = textWidthPx - viewportWidthPx
    if (overflow <= 0.5f || viewportWidthPx <= 0f) return 0f
    val duration = lineEndMs - lineStartMs
    if (duration <= 0L) return 0f

    val progress = ((nowMs - lineStartMs).toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    val lead = leadHoldFraction.coerceIn(0f, 0.45f)
    val tail = tailHoldFraction.coerceIn(0f, 0.45f)
    val scrollSpan = (1f - lead - tail).coerceAtLeast(0.01f)
    val normalized = ((progress - lead) / scrollSpan).coerceIn(0f, 1f)
    return (overflow * smoothStep(normalized)).coerceIn(0f, overflow)
}

/**
 * Computes horizontal scroll offset (px) for a word-synced 1-line lyric so long
 * lines glide smoothly right-to-left while keeping at least
 * [upcomingWordsToKeepVisible] upcoming words in view and never pushing the
 * currently sung word's start off the left edge. Clamps at the end.
 */
internal fun computeWordSyncedMarqueeOffset(
    nowMs: Long,
    words: List<WordSpanBounds>,
    textWidthPx: Float,
    viewportWidthPx: Float,
    upcomingWordsToKeepVisible: Int = 2,
    rightMarginPx: Float = 0f,
): Float {
    val maxOffset = (textWidthPx - viewportWidthPx).coerceAtLeast(0f)
    if (maxOffset <= 0.5f || viewportWidthPx <= 0f || words.isEmpty()) return 0f
    if (nowMs <= words.first().startMs) return 0f
    if (nowMs >= words.last().endMs) return maxOffset

    val lookahead = upcomingWordsToKeepVisible.coerceAtLeast(0)
    fun offsetForWord(index: Int): Float {
        val clamped = index.coerceIn(0, words.lastIndex)
        val targetIndex = (clamped + lookahead).coerceAtMost(words.lastIndex)
        val desiredRight = words[targetIndex].rightPx + rightMarginPx
        val neededForUpcoming = desiredRight - viewportWidthPx
        val maxSafeForCurrent = words[clamped].leftPx.coerceAtLeast(0f)
        return minOf(neededForUpcoming, maxSafeForCurrent).coerceIn(0f, maxOffset)
    }

    var currentIndex = 0
    for (i in words.indices) {
        if (nowMs >= words[i].startMs) {
            currentIndex = i
        } else {
            break
        }
    }

    val currentWord = words[currentIndex]
    val startOffset = offsetForWord(currentIndex)
    val endOffset = if (currentIndex < words.lastIndex) {
        offsetForWord(currentIndex + 1)
    } else {
        maxOffset
    }
    val segmentEndMs = if (currentIndex < words.lastIndex) {
        words[currentIndex + 1].startMs
    } else {
        currentWord.endMs
    }
    val segmentSpan = (segmentEndMs - currentWord.startMs).coerceAtLeast(1L)
    val t = smoothStep((nowMs - currentWord.startMs).toFloat() / segmentSpan.toFloat())
    return (startOffset + (endOffset - startOffset) * t).coerceIn(0f, maxOffset)
}

/**
 * Determines which horizontal viewport edges have clipped content and should
 * display soft fade masks.
 */
internal fun computeMarqueeEdgeFades(
    offsetPx: Float,
    textWidthPx: Float,
    viewportWidthPx: Float,
): LyricMarqueeEdgeFades {
    val overflow = textWidthPx - viewportWidthPx
    if (overflow <= 0.5f || viewportWidthPx <= 0f) {
        return LyricMarqueeEdgeFades(fadeLeft = false, fadeRight = false)
    }
    return LyricMarqueeEdgeFades(
        fadeLeft = offsetPx > 1f,
        fadeRight = offsetPx < overflow - 1f,
    )
}

/**
 * Extracts horizontal pixel spans for each word in a single-line [TextLayoutResult].
 */
internal fun buildWordSpanBounds(
    line: LyricLine,
    layout: TextLayoutResult,
): List<WordSpanBounds> {
    if (line.words.isEmpty() || layout.lineCount == 0) return emptyList()
    val textLen = layout.layoutInput.text.length
    if (textLen == 0) return emptyList()
    val lineLeft = layout.getLineLeft(0)
    val lineRight = layout.getLineRight(0)
    val lineStart = layout.getLineStart(0)
    val lineEnd = layout.getLineEnd(0, visibleEnd = true)

    fun safeX(offset: Int): Float = when {
        offset <= lineStart -> lineLeft
        offset >= lineEnd -> lineRight
        else -> layout.getHorizontalPosition(offset.coerceIn(0, textLen), usePrimaryDirection = true)
            .coerceIn(lineLeft, lineRight)
    }

    return line.words.mapIndexed { index, word ->
        val span = line.wordSpans.getOrNull(index)
        val rawLeft = if (span != null) safeX(span.first) else lineLeft
        val rawRight = if (span != null) safeX(span.last + 1) else lineRight
        val left = minOf(rawLeft, rawRight)
        val right = maxOf(rawLeft, rawRight)
        WordSpanBounds(
            startMs = word.startMs,
            endMs = word.endMs,
            leftPx = left,
            rightPx = right,
        )
    }
}

/**
 * Single-line lyric viewport that measures its child unconstrained in width and
 * smoothly translates it right-to-left during the draw phase with soft edge
 * fades when content overflows.
 */
@Composable
internal fun MarqueeLyricViewport(
    offsetPx: (textWidthPx: Float, viewportWidthPx: Float) -> Float,
    modifier: Modifier = Modifier,
    edgeFadeWidth: Dp = 20.dp,
    reduceAnimation: Boolean = false,
    contentAlignment: Alignment = Alignment.CenterStart,
    content: @Composable () -> Unit,
) {
    var textWidthPx by remember { mutableFloatStateOf(0f) }
    var viewportWidthPx by remember { mutableFloatStateOf(0f) }

    Box(
        contentAlignment = contentAlignment,
        modifier = modifier
            .layout { measurable, constraints ->
                val childConstraints = constraints.copy(
                    minWidth = 0,
                    maxWidth = Constraints.Infinity,
                )
                val placeable = measurable.measure(childConstraints)
                val width = if (constraints.hasBoundedWidth) {
                    minOf(placeable.width, constraints.maxWidth).coerceAtLeast(constraints.minWidth)
                } else {
                    placeable.width
                }
                val height = placeable.height.coerceIn(constraints.minHeight, constraints.maxHeight)
                textWidthPx = placeable.width.toFloat()
                viewportWidthPx = width.toFloat()
                layout(width, height) {
                    placeable.placeRelative(0, 0)
                }
            }
            .graphicsLayer {
                compositingStrategy = if (textWidthPx - viewportWidthPx > 0.5f) {
                    CompositingStrategy.Offscreen
                } else {
                    CompositingStrategy.Auto
                }
            }
            .drawWithContent {
                val contentW = textWidthPx
                val viewW = size.width
                val rawOffset = if (reduceAnimation) 0f else offsetPx(contentW, viewW)
                val maxOffset = (contentW - viewW).coerceAtLeast(0f)
                val clampedOffset = rawOffset.coerceIn(0f, maxOffset)

                clipRect(left = 0f, top = -size.height * 0.25f, right = viewW, bottom = size.height * 1.25f) {
                    translate(left = -clampedOffset) {
                        this@drawWithContent.drawContent()
                    }

                    val fades = computeMarqueeEdgeFades(clampedOffset, contentW, viewW)
                    val fadePx = edgeFadeWidth.toPx().coerceAtMost(viewW * 0.28f)
                    if (fadePx > 0f && fades.fadeLeft) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, Color.Black),
                                startX = 0f,
                                endX = fadePx,
                            ),
                            topLeft = Offset(0f, -size.height * 0.25f),
                            size = Size(fadePx, size.height * 1.5f),
                            blendMode = BlendMode.DstIn,
                        )
                    }
                    if (fadePx > 0f && fades.fadeRight) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Black, Color.Transparent),
                                startX = viewW - fadePx,
                                endX = viewW,
                            ),
                            topLeft = Offset(viewW - fadePx, -size.height * 0.25f),
                            size = Size(fadePx, size.height * 1.5f),
                            blendMode = BlendMode.DstIn,
                        )
                    }
                }
            },
    ) {
        content()
    }
}
