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

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.data.playalong.ChordSegment
import com.music.bitchord.data.playalong.ChordTimeline
import com.music.bitchord.data.playalong.GuitarTuning
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import kotlinx.coroutines.delay

private val TIMELINE_CAPSULE_SHAPE = RoundedCornerShape(14.dp)
private val TIMELINE_CAPSULE_HEIGHT = 52.dp
private const val AUTO_SCROLL_RESUME_DELAY_MS = 2500L

/** Computes a duration-proportional capsule width in dp (`56 dp .. 220 dp`) so longer chords occupy wider space. */
internal fun computeTimelineSegmentWidthDp(durationMs: Long): Float {
    val seconds = (durationMs.coerceAtLeast(1L) / 1000f)
    return (seconds * 18f).coerceIn(56f, 220f)
}

/**
 * Interactive horizontal proportional [ChordTimeline] strip anchored at the bottom of [PlayAlongPane].
 *
 * Reads real [PlaybackPosition] cleanly at leaf scope so active fill and playhead stay strictly
 * synchronized with audio playback and zero independent clock drift.
 */
@Composable
internal fun PlayAlongTimeline(
    timeline: ChordTimeline,
    session: PlayAlongSessionState,
    tuning: GuitarTuning,
    position: PlaybackPosition,
    accents: ChordPlayLiftedAccents,
    reduceAnimation: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    val listState = rememberLazyListState()
    val isDragged by listState.interactionSource.collectIsDraggedAsState()
    var userPausedAutoScroll by remember { mutableStateOf(false) }

    // Pause auto-scroll during manual horizontal scrubbing and resume gently after 2.5s
    LaunchedEffect(isDragged) {
        if (isDragged) {
            userPausedAutoScroll = true
        } else if (userPausedAutoScroll) {
            delay(AUTO_SCROLL_RESUME_DELAY_MS)
            userPausedAutoScroll = false
        }
    }

    // Leaf read of real playback timestamp
    val positionMs = position.positionMs
    val activeIndex = timeline.activeIndexAt(positionMs)

    LaunchedEffect(activeIndex, userPausedAutoScroll, reduceAnimation) {
        if (activeIndex < 0 || userPausedAutoScroll || timeline.segments.isEmpty()) return@LaunchedEffect
        val targetIndex = (activeIndex - 1).coerceAtLeast(0)
        if (reduceAnimation) {
            listState.scrollToItem(targetIndex)
        } else {
            listState.animateScrollToItem(targetIndex)
        }
    }

    LazyRow(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 2.dp),
    ) {
        itemsIndexed(
            items = timeline.segments,
            key = { _, seg -> seg.id },
        ) { index, segment ->
            val isActive = index == activeIndex
            val rawProgress = if (isActive) segment.progressAt(positionMs) else 0f
            val display = remember(
                segment.chord,
                session.capoFret,
                session.transposeSemitones,
                tuning,
            ) {
                session.resolveChord(segment.chord, tuning)
            }

            TimelineSegmentCapsule(
                segment = segment,
                chordLabel = display.playedShape.displayName(),
                spokenChordName = display.playedShape.spokenName(),
                isActive = isActive,
                rawProgress = rawProgress,
                seekEpoch = position.seeks,
                accents = accents,
                reduceAnimation = reduceAnimation,
                onClick = {
                    haptics.play(Haptic.Select)
                    onSeek(segment.startMs)
                },
            )
        }
    }
}

@Composable
private fun TimelineSegmentCapsule(
    segment: ChordSegment,
    chordLabel: String,
    spokenChordName: String,
    isActive: Boolean,
    rawProgress: Float,
    seekEpoch: Int,
    accents: ChordPlayLiftedAccents,
    reduceAnimation: Boolean,
    onClick: () -> Unit,
) {
    val widthDp = remember(segment.durationMs) {
        computeTimelineSegmentWidthDp(segment.durationMs).dp
    }
    val startLabel = remember(segment.startMs) { formatTimelineTimestamp(segment.startMs) }
    val borderColor = if (isActive) {
        accents.highlight.copy(alpha = 0.52f)
    } else {
        Color.White.copy(alpha = 0.14f)
    }
    val containerColor = if (isActive) {
        Color.White.copy(alpha = 0.13f)
    } else {
        Color.White.copy(alpha = 0.07f)
    }

    Box(
        modifier = Modifier
            .width(widthDp)
            .height(TIMELINE_CAPSULE_HEIGHT)
            .clip(TIMELINE_CAPSULE_SHAPE)
            .background(containerColor)
            .border(if (isActive) 1.dp else 0.75.dp, borderColor, TIMELINE_CAPSULE_SHAPE)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {
                selected = isActive
                contentDescription = "$spokenChordName at $startLabel, double tap to seek"
            },
    ) {
        if (isActive) {
            key(segment.id, seekEpoch) {
                val smoothProgress by animateFloatAsState(
                    targetValue = rawProgress,
                    animationSpec = if (reduceAnimation) {
                        snap()
                    } else {
                        tween(durationMillis = 420, easing = LinearEasing)
                    },
                    label = "playAlongTimelineProgress",
                )
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val fillW = (size.width * smoothProgress.coerceIn(0f, 1f))
                    if (fillW > 0f) {
                        drawRect(
                            color = accents.primary.copy(alpha = 0.26f),
                            topLeft = Offset.Zero,
                            size = Size(fillW, size.height),
                        )
                    }
                    val strokeW = 2.5.dp.toPx()
                    val headX = fillW.coerceIn(strokeW * 0.5f, (size.width - strokeW * 0.5f).coerceAtLeast(strokeW))
                    drawLine(
                        color = accents.highlight,
                        start = Offset(headX, 4.dp.toPx()),
                        end = Offset(headX, size.height - 4.dp.toPx()),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.Start,
        ) {
            Text(
                text = chordLabel,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                    fontSize = 13.sp,
                ),
                color = if (isActive) Color.White else Color.White.copy(alpha = 0.84f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = startLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = if (isActive) accents.highlight.copy(alpha = 0.90f) else Color.White.copy(alpha = 0.48f),
                maxLines = 1,
            )
        }
    }
}

private fun formatTimelineTimestamp(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    val secStr = if (seconds < 10L) "0$seconds" else seconds.toString()
    return "$minutes:$secStr"
}
