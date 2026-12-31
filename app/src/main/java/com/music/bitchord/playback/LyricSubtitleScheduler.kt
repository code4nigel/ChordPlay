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
package com.music.bitchord.playback

import com.music.bitchord.data.lyrics.LyricLine

internal data class LyricSubtitleSchedule(
    val subtitle: String,
    val nextDelayMs: Long?,
)

/**
 * Pure deadline calculator for synced notification/MediaSession lyric subtitles.
 *
 * Returns `nextDelayMs = null` when synced lyrics are disabled, empty, or past the
 * final line so the caller suspends cleanly with zero polling wakeups.
 */
internal fun computeLyricSubtitleSchedule(
    lines: List<LyricLine>?,
    positionMs: Long,
    playbackSpeed: Float,
    defaultArtist: String,
    syncedLyricsEnabled: Boolean,
): LyricSubtitleSchedule {
    if (!syncedLyricsEnabled || lines.isNullOrEmpty()) {
        return LyricSubtitleSchedule(subtitle = defaultArtist, nextDelayMs = null)
    }
    val idx = lines.indexOfLast { it.timeMs <= positionMs }
    val currentLine = lines.getOrNull(idx)
    val subtitle = if (currentLine != null && !currentLine.isGap && currentLine.text.isNotBlank()) {
        "♪ ${currentLine.text}"
    } else {
        defaultArtist
    }
    val nextLine = lines.getOrNull(idx + 1)
        ?: return LyricSubtitleSchedule(subtitle = subtitle, nextDelayMs = null)
    val deltaMs = (nextLine.timeMs - positionMs).coerceAtLeast(0L)
    val effectiveSpeed = playbackSpeed.takeIf { it.isFinite() && it > 0f }?.coerceAtLeast(0.25f) ?: 1f
    val delayMs = (deltaMs / effectiveSpeed).toLong().coerceAtLeast(100L)
    return LyricSubtitleSchedule(subtitle = subtitle, nextDelayMs = delayMs)
}
