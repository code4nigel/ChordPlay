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

import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.playalong.ChordSegment
import com.music.bitchord.data.playalong.ChordTimeline

internal data class PlayAlongLyricChordTag(
    val segment: ChordSegment,
    val relativeStart: Float,
    val isActive: Boolean,
    val activeProgress: Float,
)

internal data class PlayAlongLyricChordWindow(
    val lineIndex: Int,
    val line: LyricLine?,
    val isIntro: Boolean,
    val isInstrumental: Boolean,
    val chords: List<PlayAlongLyricChordTag>,
)

internal fun hasSyncedLyrics(
    lines: List<LyricLine>,
    syncedLyricsEnabled: Boolean,
): Boolean = syncedLyricsEnabled && lines.any { it.timeMs > 0L }

internal fun alignChordsToLyricLine(
    lines: List<LyricLine>,
    nowMs: Long,
    timeline: ChordTimeline,
    trackDurationMs: Long,
    maxTags: Int = 4,
): PlayAlongLyricChordWindow {
    val safeNowMs = nowMs.coerceAtLeast(0L)
    val index = lines.indexOfLast { it.timeMs <= safeNowMs }
    val current = lines.getOrNull(index)
    val firstSung = lines.indexOfFirst { !it.isGap }
    val isInstrumental = current == null || current.isGap
    val isIntro = isInstrumental && firstSung >= 0 && index < firstSung

    val lineStartMs = current?.timeMs ?: 0L
    val nextStartMs = lines.getOrNull(index + 1)?.timeMs
    val timelineEndMs = timeline.segments.lastOrNull()?.endMs ?: 0L
    val fallbackEndMs = maxOf(timelineEndMs, trackDurationMs, lineStartMs + 4_000L)
    val lineEndMs = (nextStartMs ?: fallbackEndMs).coerceAtLeast(lineStartMs + 1L)
    val windowSpanMs = (lineEndMs - lineStartMs).coerceAtLeast(1L)

    val overlapping = if (timeline.segments.isEmpty() || maxTags <= 0) {
        emptyList()
    } else {
        timeline.segments.filter { seg ->
            seg.endMs > lineStartMs && seg.startMs < lineEndMs
        }
    }

    val visibleSegments = if (overlapping.size <= maxTags) {
        overlapping
    } else {
        val pivot = overlapping.indexOfFirst { safeNowMs in it.startMs until it.endMs }
            .takeIf { it >= 0 }
            ?: overlapping.indexOfFirst { it.endMs > safeNowMs }.takeIf { it >= 0 }
            ?: (overlapping.size - maxTags).coerceAtLeast(0)
        val start = pivot.coerceIn(0, (overlapping.size - maxTags).coerceAtLeast(0))
        overlapping.subList(start, minOf(overlapping.size, start + maxTags))
    }

    val activeTimelineIndex = timeline.activeIndexAt(safeNowMs)
    val activeSegId = timeline.segments.getOrNull(activeTimelineIndex)?.id

    val tags = visibleSegments.map { seg ->
        val relStart = ((seg.startMs - lineStartMs).toFloat() / windowSpanMs.toFloat()).coerceIn(0f, 1f)
        val isActive = safeNowMs in seg.startMs until seg.endMs ||
            (seg.id == activeSegId && safeNowMs >= seg.startMs)
        val progress = if (isActive) seg.progressAt(safeNowMs) else 0f
        PlayAlongLyricChordTag(
            segment = seg,
            relativeStart = relStart,
            isActive = isActive,
            activeProgress = progress,
        )
    }

    return PlayAlongLyricChordWindow(
        lineIndex = index,
        line = current,
        isIntro = isIntro,
        isInstrumental = isInstrumental,
        chords = tags,
    )
}
