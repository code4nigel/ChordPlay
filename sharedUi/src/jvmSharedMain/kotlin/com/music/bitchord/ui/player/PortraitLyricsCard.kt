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
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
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
import com.music.bitchord.sharedui.resources.instrumental
import com.music.bitchord.sharedui.resources.open_lyrics
import com.music.bitchord.sharedui.resources.play_along_open_short
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import dev.chrisbanes.haze.HazeState
import org.jetbrains.compose.resources.stringResource
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

private val MINI_LYRICS_CARD_HEIGHT = 290.dp
private val MINI_LYRIC_EASING = CubicBezierEasing(0.41f, 0f, 0.12f, 0.99f)
private const val MINI_LYRIC_SETTLE_MS = 400
private const val MINI_LYRIC_SCROLL_MS = 420
private const val MINI_BACKING_LEAD_MS = 250L
private const val MINI_BACKING_ALPHA = 0.72f
private const val MINI_GAP_DOTS = 3
private val MINI_GAP_DOT_SIZE = 9.dp
private val MINI_GAP_DOT_GAP = 5.dp
private const val MINI_GAP_DOT_REST = 0.28f
private val MINI_GAP_ROW_HEIGHT = 28.dp

private sealed interface PreviewEntry {
    val key: String
    val origIdx: Int

    data class Sung(
        override val key: String,
        override val origIdx: Int,
        val line: LyricLine,
    ) : PreviewEntry

    data class Gap(
        override val key: String,
        override val origIdx: Int,
        val fromMs: Long,
        val untilMs: Long,
        val isIntro: Boolean,
    ) : PreviewEntry
}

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

    val entries = remember(trackKey, lines) {
        buildList {
            val firstSungIdx = lines.indexOfFirst { !it.isGap && it.text.isNotBlank() }
            if (firstSungIdx < 0) return@buildList
            val firstSung = lines[firstSungIdx]
            // If the song starts with a vocal lead-in and no explicit intro gap row,
            // add a virtual intro indicator so we never dim or highlight line 0 early.
            if (lines.firstOrNull()?.isGap != true && firstSung.timeMs > 0L) {
                add(
                    PreviewEntry.Gap(
                        key = "${trackKey}_intro_virtual",
                        origIdx = -1,
                        fromMs = 0L,
                        untilMs = firstSung.timeMs,
                        isIntro = true,
                    ),
                )
            }
            lines.forEachIndexed { idx, line ->
                if (line.isGap) {
                    // Collapse consecutive gap rows to the last one in the run (Dial parity).
                    if (lines.getOrNull(idx + 1)?.isGap == true) return@forEachIndexed
                    var breakStart = idx
                    while (breakStart > 0 && lines[breakStart - 1].isGap) breakStart--
                    val from = lines[breakStart].timeMs
                    val until = lines.getOrNull(idx + 1)?.timeMs ?: line.endMs
                    add(
                        PreviewEntry.Gap(
                            key = "${trackKey}_gap_$idx",
                            origIdx = idx,
                            fromMs = from,
                            untilMs = until.coerceAtLeast(from + 1L),
                            isIntro = idx < firstSungIdx,
                        ),
                    )
                } else if (line.text.isNotBlank()) {
                    add(
                        PreviewEntry.Sung(
                            key = "${trackKey}_line_$idx",
                            origIdx = idx,
                            line = line,
                        ),
                    )
                }
            }
        }
    }
    if (entries.isEmpty()) return

    val activeLineIdx = activeRows.lastOrNull() ?: -1
    val activePos = remember(entries, activeLineIdx) {
        when {
            activeLineIdx < 0 -> entries.indexOfFirst { it is PreviewEntry.Gap && it.isIntro }.coerceAtLeast(0)
            else -> entries.indexOfFirst { it.origIdx >= activeLineIdx }.let { if (it < 0) entries.lastIndex else it }
        }
    }

    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val targetAnchorPx = with(density) { 42.dp.roundToPx() }
    var hasPlaced by remember(trackKey, entries.size) { mutableStateOf(false) }

    LaunchedEffect(activePos, reduceAnimation) {
        if (activePos !in entries.indices) return@LaunchedEffect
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

    val instrumentalLabel = stringResource(Res.string.instrumental)
    val introPulse = if (!reduceAnimation && isPlaying) {
        val infinite = rememberInfiniteTransition(label = "miniIntroPulse")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "miniIntroPhase",
        )
    } else {
        null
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
                items = entries,
                key = { _, entry -> entry.key },
            ) { itemPos, entry ->
                val isActive = when (entry) {
                    is PreviewEntry.Gap -> if (activeRows.isEmpty()) entry.isIntro else entry.origIdx in activeRows
                    is PreviewEntry.Sung -> entry.origIdx in activeRows
                }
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

                when (entry) {
                    is PreviewEntry.Gap -> {
                        val swell by animateFloatAsState(
                            targetValue = if (isActive) 1f else 0f,
                            animationSpec = if (reduceAnimation) snap() else tween(MINI_LYRIC_SETTLE_MS, easing = MINI_LYRIC_EASING),
                            label = "miniGapSwell",
                        )
                        Box(
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(MINI_GAP_ROW_HEIGHT)
                                .graphicsLayer {
                                    val grow = 0.78f + 0.22f * swell
                                    scaleX = grow
                                    scaleY = grow
                                    transformOrigin = TransformOrigin(0f, 0.5f)
                                    alpha = if (isActive) lineAlpha else lineAlpha * 0.65f
                                }
                                .semantics { contentDescription = instrumentalLabel },
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(
                                        width = MINI_GAP_DOT_SIZE * MINI_GAP_DOTS + MINI_GAP_DOT_GAP * (MINI_GAP_DOTS - 1),
                                        height = MINI_GAP_DOT_SIZE,
                                    )
                                    .drawBehind {
                                        val now = clock.longValue
                                        val span = (entry.untilMs - entry.fromMs).coerceAtLeast(1L)
                                        val through = ((now - entry.fromMs).toFloat() / span).coerceIn(0f, 1f)
                                        val pulsePhase = introPulse?.value
                                        val radius = MINI_GAP_DOT_SIZE.toPx() / 2f
                                        val stride = (MINI_GAP_DOT_SIZE + MINI_GAP_DOT_GAP).toPx()
                                        repeat(MINI_GAP_DOTS) { dot ->
                                            val lit = when {
                                                !isActive -> if (now >= entry.untilMs) 1f else 0f
                                                reduceAnimation -> 1f
                                                entry.isIntro && pulsePhase != null -> {
                                                    val wave = sin((pulsePhase * 2f * PI.toFloat()) - dot * 0.8f)
                                                    (wave * 0.5f + 0.5f).coerceIn(0f, 1f)
                                                }
                                                else -> (through * MINI_GAP_DOTS - dot).coerceIn(0f, 1f)
                                            }
                                            drawCircle(
                                                color = Color.White.copy(
                                                    alpha = MINI_GAP_DOT_REST + (1f - MINI_GAP_DOT_REST) * lit,
                                                ),
                                                radius = radius,
                                                center = Offset(radius + dot * stride, size.height / 2f),
                                            )
                                        }
                                    },
                            )
                        }
                    }

                    is PreviewEntry.Sung -> {
                        val line = entry.line
                        val lineStyle = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = fontFamily,
                            fontSize = if (isActive) 21.sp else 15.5.sp,
                            lineHeight = if (isActive) 27.sp else 20.sp,
                            fontWeight = if (isActive) activeWeight else inactiveWeight,
                        )
                        Column(
                            modifier = rowModifier,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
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

                            line.background?.let { backing ->
                                val cleanBacking = remember(backing) { backing.withoutBracketPunctuation() }
                                val backingDue by remember(backing, clock) {
                                    derivedStateOf {
                                        val now = clock.longValue
                                        now >= backing.timeMs - MINI_BACKING_LEAD_MS && now < backing.endMs
                                    }
                                }
                                val backingWanted = if (backing.isWordSynced) {
                                    isActive && backingDue
                                } else {
                                    isActive
                                }
                                val backingAlpha by animateFloatAsState(
                                    targetValue = if (backingWanted) MINI_BACKING_ALPHA else MINI_BACKING_ALPHA * 0.65f,
                                    animationSpec = if (reduceAnimation) snap() else tween(MINI_LYRIC_SETTLE_MS, easing = MINI_LYRIC_EASING),
                                    label = "miniBackingAlpha",
                                )
                                val backingStyle = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = fontFamily,
                                    fontSize = if (isActive) 14.5.sp else 12.5.sp,
                                    lineHeight = if (isActive) 19.sp else 16.sp,
                                    fontWeight = inactiveWeight,
                                )
                                if (isActive && cleanBacking.isWordSynced) {
                                    SweptLyricLine(
                                        line = cleanBacking,
                                        clock = clock,
                                        style = backingStyle,
                                        dimAlpha = 0.50f,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        feather = true,
                                        rise = false,
                                        modifier = Modifier.graphicsLayer { alpha = backingAlpha },
                                    )
                                } else {
                                    Text(
                                        text = cleanBacking.text,
                                        style = backingStyle,
                                        color = Color.White,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.graphicsLayer { alpha = backingAlpha },
                                    )
                                }
                            }
                        }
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
