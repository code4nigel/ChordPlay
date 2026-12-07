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
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.playalong.ChordTimeline
import com.music.bitchord.data.playalong.GuitarTuning
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.instrumental
import com.music.bitchord.sharedui.resources.lyrics_intro_lines
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.icons.BitChordIcons
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource

/**
 * Compact 1-line synced lyric strip positioned directly above [PlayAlongTimeline],
 * showing active/overlapping chord badges with a live duration progress fill aligned
 * over the current lyric line. Reads [rememberLyricClock] strictly at the leaf so
 * 60 fps updates never recompose the outer Play Along fretboard or header.
 */
@Composable
internal fun PlayAlongLyricChordStrip(
    trackKey: String,
    lines: List<LyricLine>,
    lyricsPlayhead: LyricPlayhead,
    isPlaying: Boolean,
    timeline: ChordTimeline,
    trackDurationMs: Long,
    session: PlayAlongSessionState,
    tuning: GuitarTuning,
    accents: ChordPlayLiftedAccents,
    reduceAnimation: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    val clock = rememberLyricClock(trackKey, lyricsPlayhead, isPlaying)

    val window by remember(lines, timeline, trackDurationMs) {
        derivedStateOf {
            alignChordsToLyricLine(
                lines = lines,
                nowMs = clock.longValue,
                timeline = timeline,
                trackDurationMs = trackDurationMs,
                maxTags = 4,
            )
        }
    }

    val introLines = stringArrayResource(Res.array.lyrics_intro_lines)
    val introLine = remember(trackKey) { introLines.random() }
    val instrumentalText = stringResource(Res.string.instrumental)
    val displayText = when {
        window.isIntro -> introLine
        window.isInstrumental -> instrumentalText
        else -> window.line?.text.orEmpty()
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(0.75.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (window.chords.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                window.chords.forEach { tag ->
                    val display = session.resolveChord(tag.segment.chord, tuning)
                    val chordLabel = display.playedShape.displayName()
                    val spokenChord = display.playedShape.spokenName()
                    val active = tag.isActive
                    val progress = tag.activeProgress.coerceIn(0f, 1f)

                    Box(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 26.dp)
                            .width(IntrinsicSize.Max)
                            .clip(CircleShape)
                            .background(
                                if (active) accents.primary.copy(alpha = 0.24f)
                                else Color.White.copy(alpha = 0.08f),
                            )
                            .border(
                                width = if (active) 1.dp else 0.75.dp,
                                color = if (active) accents.highlight.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.14f),
                                shape = CircleShape,
                            )
                            .clickable(role = Role.Button) {
                                haptics.play(Haptic.Tap)
                                onSeek(tag.segment.startMs)
                            }
                            .semantics(mergeDescendants = true) {
                                contentDescription = "$chordLabel chord during line, tap to seek"
                                    .replace(chordLabel, spokenChord)
                            },
                    ) {
                        if (active && progress > 0f) {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .fillMaxHeight(),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(progress)
                                        .fillMaxHeight()
                                        .background(accents.primary.copy(alpha = 0.34f)),
                                )
                            }
                        }
                        Text(
                            text = chordLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                            ),
                            color = if (active) Color.White else Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (window.isInstrumental) {
                Icon(
                    imageVector = BitChordIcons.MusicNote,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.68f),
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(6.dp))
            }
            AnimatedContent(
                targetState = Triple(window.lineIndex, window.isInstrumental, displayText),
                transitionSpec = {
                    if (reduceAnimation) {
                        (fadeIn(snap()) togetherWith fadeOut(snap())).using(
                            SizeTransform(clip = false, sizeAnimationSpec = { _, _ -> snap() }),
                        )
                    } else {
                        val duration = 260
                        (fadeIn(tween(duration, easing = FastOutSlowInEasing)) +
                            slideInVertically(tween(duration, easing = FastOutSlowInEasing)) { (it * 0.35f).toInt() })
                            .togetherWith(
                                fadeOut(tween(180, easing = FastOutSlowInEasing)) +
                                    slideOutVertically(tween(180, easing = FastOutSlowInEasing)) { -(it * 0.35f).toInt() },
                            ).using(
                                SizeTransform(clip = false, sizeAnimationSpec = { _, _ -> tween(duration) }),
                            )
                    }
                },
                label = "playAlongLyricLine",
                modifier = Modifier.weight(1f, fill = false),
            ) { (_, itemInstrumental, text) ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (itemInstrumental) FontWeight.Medium else FontWeight.SemiBold,
                    ),
                    color = if (itemInstrumental) Color.White.copy(alpha = 0.56f) else Color.White.copy(alpha = 0.92f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
