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

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.open_lyrics
import com.music.bitchord.sharedui.resources.play_along_open_short
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import dev.chrisbanes.haze.HazeState
import org.jetbrains.compose.resources.stringResource

/**
 * Spotify-style frosted-glass mini Lyrics preview card shown below the portrait player deck.
 */
@Composable
internal fun PortraitLyricsCard(
    song: Song,
    lyrics: List<LyricLine>?,
    lyricsPlayhead: LyricPlayhead,
    isPlaying: Boolean,
    lyricsSourceLabel: String?,
    palette: MeshPalette,
    hazeState: HazeState?,
    interactive: Boolean = true,
    onOpenLyrics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    val accents = rememberLiftedArtworkAccents(palette)
    val reduceDynamicBlur by PlayerSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()

    val (tintedBase, surfaceModifier) = rememberPortraitCardSurface(
        accents = accents,
        hazeState = hazeState,
        reduceDynamicBlur = reduceDynamicBlur,
    )

    val title = stringResource(Res.string.open_lyrics)
    val openLabel = stringResource(Res.string.play_along_open_short)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(surfaceModifier)
            .semantics {
                role = Role.Button
                contentDescription = title
            }
            .clickable(
                enabled = interactive,
                role = Role.Button,
                onClick = {
                    haptics.play(Haptic.Expand)
                    onOpenLyrics()
                },
            )
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 17.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.1.sp,
                    ),
                    color = Color.White.copy(alpha = 0.96f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!lyricsSourceLabel.isNullOrBlank()) {
                    Text(
                        text = lyricsSourceLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = Color.White.copy(alpha = 0.64f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.10f), CircleShape)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(CircleShape)
                    .clickable(
                        enabled = interactive,
                        role = Role.Button,
                        onClick = {
                            haptics.play(Haptic.Expand)
                            onOpenLyrics()
                        },
                    ),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f), CircleShape)
                        .border(0.8.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInFull,
                        contentDescription = openLabel,
                        tint = Color.White.copy(alpha = 0.95f),
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = openLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White.copy(alpha = 0.95f),
                        maxLines = 1,
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        when {
            lyrics == null -> {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val widths = listOf(0.86f, 0.72f, 0.92f, 0.64f)
                    widths.forEach { fraction ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction)
                                .height(16.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White.copy(alpha = 0.12f)),
                        )
                    }
                }
            }

            else -> {
                val isSynced = remember(lyrics) { lyrics.any { it.timeMs > 0L } }
                if (isSynced) {
                    SyncedLyricsPreviewLines(
                        trackKey = song.videoId,
                        lines = lyrics,
                        playhead = lyricsPlayhead,
                        isPlaying = isPlaying,
                        accent = accents.highlight,
                        reduceAnimation = reduceAnimation,
                    )
                } else {
                    PlainLyricsPreviewLines(
                        lines = lyrics,
                        tintedBase = tintedBase,
                    )
                }
            }
        }
    }
}

@Composable
private fun SyncedLyricsPreviewLines(
    trackKey: String,
    lines: List<LyricLine>,
    playhead: LyricPlayhead,
    isPlaying: Boolean,
    accent: Color,
    reduceAnimation: Boolean,
) {
    val clock = rememberLyricClock(trackKey = trackKey, playhead = playhead, isPlaying = isPlaying)
    val now = clock.value
    val activeRows = activeLyricRows(lines, now)
    val activeIdx = activeRows.lastOrNull() ?: lines.indexOfFirst { !it.isGap && it.text.isNotBlank() }.coerceAtLeast(0)

    val nonEmptyIndices = remember(lines) {
        lines.indices.filter { idx -> !lines[idx].isGap && lines[idx].text.isNotBlank() }
    }
    if (nonEmptyIndices.isEmpty()) return

    val posInNonEmpty = nonEmptyIndices.indexOfFirst { it >= activeIdx }.let { if (it < 0) nonEmptyIndices.lastIndex else it }
    val windowSize = 5
    val maxStart = (nonEmptyIndices.size - windowSize).coerceAtLeast(0)
    val start = (posInNonEmpty - 1).coerceIn(0, maxStart)
    val end = (start + windowSize).coerceAtMost(nonEmptyIndices.size)
    val visibleIndices = nonEmptyIndices.subList(start, end)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        visibleIndices.forEach { idx ->
            val line = lines[idx]
            val isActive = idx in activeRows || (activeRows.isEmpty() && idx == visibleIndices.firstOrNull())
            val isPast = idx < activeIdx && !isActive
            val targetColor = when {
                isActive -> Color.White.copy(alpha = 0.98f)
                isPast -> accent.copy(alpha = 0.45f).compositeWithWhite(0.32f)
                else -> Color.White.copy(alpha = 0.56f)
            }
            val color by animateColorAsState(
                targetValue = targetColor,
                animationSpec = if (reduceAnimation) snap() else tween(durationMillis = 220),
                label = "miniLyricColor",
            )
            Text(
                text = line.text,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = if (isActive) 18.sp else 16.sp,
                    lineHeight = if (isActive) 24.sp else 22.sp,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                ),
                color = color,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PlainLyricsPreviewLines(
    lines: List<LyricLine>,
    tintedBase: Color,
) {
    val preview = remember(lines) {
        lines.map { it.text.trim() }.filter { it.isNotEmpty() }.take(5)
    }
    Box(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            preview.forEachIndexed { index, text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 16.sp,
                        lineHeight = 22.sp,
                        fontWeight = if (index == 0) FontWeight.Bold else FontWeight.SemiBold,
                    ),
                    color = Color.White.copy(alpha = if (index == 0) 0.95f else 0.72f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(24.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, tintedBase.copy(alpha = 0.45f)),
                    ),
                ),
        )
    }
}

private fun Color.compositeWithWhite(whiteAlpha: Float): Color = Color(
    red = red * (1f - whiteAlpha) + whiteAlpha,
    green = green * (1f - whiteAlpha) + whiteAlpha,
    blue = blue * (1f - whiteAlpha) + whiteAlpha,
    alpha = alpha.coerceIn(0f, 1f),
)
