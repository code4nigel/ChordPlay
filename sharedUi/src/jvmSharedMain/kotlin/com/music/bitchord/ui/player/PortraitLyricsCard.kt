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

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.model.Song
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.open_lyrics
import com.music.bitchord.sharedui.resources.play_along_open_short
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import dev.chrisbanes.haze.HazeState
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

private val MINI_LYRICS_CARD_HEIGHT = 290.dp
private val MINI_LYRIC_EASING = CubicBezierEasing(0.41f, 0f, 0.12f, 0.99f)
private const val MINI_LYRIC_SETTLE_MS = 400
private const val MINI_LYRIC_SCROLL_MS = 420

private fun lyricsPreviewInactiveWeight(active: FontWeight): FontWeight = when {
    active.weight >= FontWeight.ExtraBold.weight -> FontWeight.SemiBold
    active.weight >= FontWeight.Bold.weight -> FontWeight.Medium
    else -> FontWeight.Normal
}

/**
 * Spotify-style fixed-height frosted mini Lyrics card shown below the portrait player deck.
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
    val customStyle by LyricsStyleManager.style.collectAsStateWithLifecycle()
    val lyricsFontFamily = rememberLyricsFontFamily(customStyle)
    val activeWeight = customStyle.weightChoice.weight

    val (_, surfaceModifier) = rememberPortraitCardSurface(
        accents = accents,
        hazeState = hazeState,
        reduceDynamicBlur = reduceDynamicBlur,
    )

    val title = stringResource(Res.string.open_lyrics)
    val openLabel = stringResource(Res.string.play_along_open_short)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(MINI_LYRICS_CARD_HEIGHT)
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
            horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                    color = Color.White.copy(alpha = 0.68f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.10f), CircleShape)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            when {
                lyrics == null -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                    ) {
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
                            reduceDynamicBlur = reduceDynamicBlur,
                            reduceAnimation = reduceAnimation,
                            fontFamily = lyricsFontFamily,
                            activeWeight = activeWeight,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        PlainLyricsPreviewLines(
                            lines = lyrics,
                            fontFamily = lyricsFontFamily,
                            activeWeight = activeWeight,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }

            PlayAlongWhiteActionPill(
                label = openLabel,
                contentDescription = title,
                enabled = interactive,
                onClick = {
                    haptics.play(Haptic.Expand)
                    onOpenLyrics()
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 2.dp)
                    .widthIn(min = 104.dp)
                    .shadow(10.dp, CircleShape),
            )
        }
    }
}

@Composable
private fun SyncedLyricsPreviewLines(
    trackKey: String,
    lines: List<LyricLine>,
    playhead: LyricPlayhead,
    isPlaying: Boolean,
    reduceDynamicBlur: Boolean,
    reduceAnimation: Boolean,
    fontFamily: FontFamily,
    activeWeight: FontWeight,
    modifier: Modifier = Modifier,
) {
    val inactiveWeight = lyricsPreviewInactiveWeight(activeWeight)
    val clock = rememberLyricClock(trackKey = trackKey, playhead = playhead, isPlaying = isPlaying)
    val activeRows by remember(lines, clock) {
        derivedStateOf { activeLyricRows(lines, clock.longValue) }
    }
    val activeLineIdx = activeRows.lastOrNull()
        ?: lines.indexOfFirst { !it.isGap && it.text.isNotBlank() }.coerceAtLeast(0)

    val visibleLines = remember(lines) {
        lines.mapIndexedNotNull { idx, line ->
            if (!line.isGap && line.text.isNotBlank()) idx to line else null
        }
    }
    if (visibleLines.isEmpty()) return

    val activePos = visibleLines.indexOfFirst { (idx, _) -> idx >= activeLineIdx }
        .let { if (it < 0) visibleLines.lastIndex else it }

    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val targetAnchorPx = with(density) { 42.dp.roundToPx() }
    var hasPlaced by remember(trackKey, visibleLines.size) { mutableStateOf(false) }

    LaunchedEffect(activePos, reduceAnimation) {
        if (activePos !in visibleLines.indices) return@LaunchedEffect
        val visible = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == activePos }
        if (!hasPlaced || reduceAnimation) {
            listState.scrollToItem(index = activePos, scrollOffset = -targetAnchorPx)
            hasPlaced = true
        } else if (visible != null) {
            val delta = visible.offset.toFloat() - targetAnchorPx
            listState.animateScrollBy(
                value = delta,
                animationSpec = tween(durationMillis = MINI_LYRIC_SCROLL_MS, easing = MINI_LYRIC_EASING),
            )
        } else {
            listState.animateScrollToItem(index = activePos, scrollOffset = -targetAnchorPx)
        }
    }

    Box(
        modifier = modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.12f to Color.Black,
                        0.66f to Color.Black,
                        1.0f to Color.Transparent,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            },
    ) {
        LazyColumn(
            state = listState,
            userScrollEnabled = false,
            contentPadding = PaddingValues(top = 24.dp, bottom = 72.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            itemsIndexed(
                items = visibleLines,
                key = { pos, (origIdx, _) -> "${trackKey}_${origIdx}_$pos" },
            ) { itemPos, (origIdx, line) ->
                val isActive = origIdx in activeRows || (activeRows.isEmpty() && itemPos == 0)
                val distance = abs(itemPos - activePos)

                val targetAlpha = when {
                    isActive -> 1f
                    distance == 1 -> 0.42f
                    else -> 0.25f
                }
                val targetScale = if (isActive) 1.0f else 0.92f
                val targetBlur = when {
                    reduceDynamicBlur || reduceAnimation || isActive -> 0.dp
                    distance == 1 -> 1.0.dp
                    else -> 2.0.dp
                }

                val lineAlpha by animateFloatAsState(
                    targetValue = targetAlpha,
                    animationSpec = if (reduceAnimation) snap() else tween(MINI_LYRIC_SETTLE_MS, easing = MINI_LYRIC_EASING),
                    label = "miniLyricAlpha",
                )
                val lineScale by animateFloatAsState(
                    targetValue = targetScale,
                    animationSpec = if (reduceAnimation) snap() else tween(MINI_LYRIC_SETTLE_MS, easing = MINI_LYRIC_EASING),
                    label = "miniLyricScale",
                )
                val lineBlur by animateDpAsState(
                    targetValue = targetBlur,
                    animationSpec = if (reduceAnimation) snap() else tween(MINI_LYRIC_SETTLE_MS, easing = MINI_LYRIC_EASING),
                    label = "miniLyricBlur",
                )

                val lineStyle = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = fontFamily,
                    fontSize = if (isActive) 21.sp else 15.5.sp,
                    lineHeight = if (isActive) 27.sp else 20.sp,
                    fontWeight = if (isActive) activeWeight else inactiveWeight,
                )

                val rowModifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = lineAlpha
                        scaleX = lineScale
                        scaleY = lineScale
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    }
                    .then(
                        if (lineBlur > 0.dp) {
                            Modifier.blur(lineBlur, BlurredEdgeTreatment.Unbounded)
                        } else {
                            Modifier
                        },
                    )

                Box(modifier = rowModifier) {
                    if (isActive && line.isWordSynced) {
                        SweptLyricLine(
                            line = line,
                            clock = clock,
                            style = lineStyle,
                            dimAlpha = 0.50f,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            feather = true,
                            rise = false,
                        )
                    } else {
                        Text(
                            text = line.text,
                            style = lineStyle,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlainLyricsPreviewLines(
    lines: List<LyricLine>,
    fontFamily: FontFamily,
    activeWeight: FontWeight,
    modifier: Modifier = Modifier,
) {
    val inactiveWeight = lyricsPreviewInactiveWeight(activeWeight)
    val preview = remember(lines) {
        lines.map { it.text.trim() }.filter { it.isNotEmpty() }.take(8)
    }
    Box(
        modifier = modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.Black,
                        0.68f to Color.Black,
                        1.0f to Color.Transparent,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 4.dp, bottom = 64.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            preview.forEachIndexed { index, text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = fontFamily,
                        fontSize = 16.sp,
                        lineHeight = 22.sp,
                        fontWeight = if (index == 0) activeWeight else inactiveWeight,
                    ),
                    color = Color.White.copy(alpha = if (index == 0) 0.96f else 0.74f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
