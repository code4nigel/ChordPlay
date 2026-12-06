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
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.UploadFile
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
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.playalong.ChordAnalysisFailureReason
import com.music.bitchord.data.playalong.ChordAnalysisState
import com.music.bitchord.data.playalong.ChordTimeline
import com.music.bitchord.data.playalong.GuitarTuning
import com.music.bitchord.data.playalong.UnsupportedSourceReason
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.sharedui.resources.*
import com.music.bitchord.ui.components.menuFrost
import com.music.bitchord.ui.components.optimizedHazeEffect
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import dev.chrisbanes.haze.HazeState
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

internal val PLAY_ALONG_PEEK_LIP_HEIGHT = 44.dp
private val PLAY_ALONG_CARD_SHAPE = RoundedCornerShape(26.dp)

/**
 * Spotify-style frosted-glass Play Along card sitting below [PortraitControlDeck] in the
 * scrollable resting portrait Now Playing view.
 *
 * The top ~34 dp acts as a subtle peek lip visible at scroll `0`, inviting the user to
 * swipe up or tap to expand into the mid-screen [PlayAlongPane].
 */
@Composable
internal fun PlayAlongCard(
    analysisState: ChordAnalysisState,
    session: PlayAlongSessionState,
    tuning: GuitarTuning,
    position: PlaybackPosition,
    palette: MeshPalette,
    hazeState: HazeState?,
    onAnalyze: () -> Unit,
    onRetry: () -> Unit,
    onOpenPanel: () -> Unit,
    onImportAudio: (() -> Unit)?,
    interactive: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    val accents = rememberLiftedArtworkAccents(palette)
    val reduceDynamicBlur by PlayerSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val playerAnimationSpeed by PlayerSettings.playerAnimationSpeed.collectAsStateWithLifecycle()
    val animSpeed = playerAnimationSpeed.coerceIn(0.5f, 2.0f)

    val tintedBase = remember(accents.primary) {
        lerpColor(Color(0xFF14161E), accents.primary, 0.14f)
    }
    val surfaceGradient = remember(accents.primary, accents.secondary, tintedBase) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.14f),
                accents.primary.copy(alpha = 0.10f),
                tintedBase.copy(alpha = 0.34f),
            ),
        )
    }
    val rimBrush = remember(accents.primary, reduceDynamicBlur, hazeState) {
        val opaque = reduceDynamicBlur || hazeState == null
        Brush.verticalGradient(
            listOf(
                if (opaque) accents.primary.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.34f),
                accents.secondary.copy(alpha = 0.12f),
                Color.White.copy(alpha = 0.08f),
            ),
        )
    }

    val surfaceModifier = if (reduceDynamicBlur || hazeState == null) {
        Modifier
            .clip(PLAY_ALONG_CARD_SHAPE)
            .background(tintedBase.copy(alpha = 0.90f), PLAY_ALONG_CARD_SHAPE)
            .background(surfaceGradient, PLAY_ALONG_CARD_SHAPE)
            .border(0.9.dp, rimBrush, PLAY_ALONG_CARD_SHAPE)
    } else {
        val frost = remember(tintedBase) { menuFrost(tintedBase, alpha = 0.16f) }
        Modifier
            .clip(PLAY_ALONG_CARD_SHAPE)
            .optimizedHazeEffect(state = hazeState, style = frost)
            .background(surfaceGradient, PLAY_ALONG_CARD_SHAPE)
            .border(1.dp, rimBrush, PLAY_ALONG_CARD_SHAPE)
    }

    val openCardCd = stringResource(Res.string.play_along_open_cta)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(surfaceModifier)
            .padding(start = 18.dp, end = 12.dp, top = 6.dp, bottom = 14.dp),
    ) {
        val isReadyPreview = (analysisState as? ChordAnalysisState.Ready)?.timeline?.isPreview == true

        // Clean header row — multi-layer guitar mark, title (+ Synced or Preview pill),
        // and frosted bubble Expand button (no drag bar, no duplicate top-right chord ribbon).
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PlayAlongGuitarIcon(
                accents = accents,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = stringResource(Res.string.play_along_title),
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.1.sp,
                ),
                color = Color.White.copy(alpha = 0.94f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (analysisState is ChordAnalysisState.Ready) {
                PlayAlongPreviewPill(
                    label = stringResource(
                        if (isReadyPreview) Res.string.play_along_preview_chip
                        else Res.string.play_along_synced_badge,
                    ),
                    accent = if (isReadyPreview) accents.highlight else accents.primary,
                )
            }
            if (analysisState !is ChordAnalysisState.Ready) {
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    PlayAlongPeekStatus(state = analysisState)
                }
            } else {
                Spacer(Modifier.weight(1f))
            }
            PlayAlongOpenPill(
                label = stringResource(Res.string.play_along_open_short),
                contentDescription = openCardCd,
                enabled = interactive,
                onClick = {
                    haptics.play(Haptic.Expand)
                    onOpenPanel()
                },
            )
        }

        Spacer(Modifier.height(10.dp))

        // Full scrolled card body adapting to ChordAnalysisState
        when (analysisState) {
            is ChordAnalysisState.Idle -> {
                Text(
                    text = stringResource(Res.string.play_along_find_chords),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.78f),
                )
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PlayAlongPrimaryPill(
                        label = stringResource(Res.string.play_along_analyze_cta),
                        accent = accents.primary,
                        enabled = interactive,
                        onClick = {
                            haptics.play(Haptic.Select)
                            onAnalyze()
                        },
                    )
                    if (onImportAudio != null) {
                        PlayAlongSecondaryPill(
                            label = stringResource(Res.string.play_along_import_audio),
                            leadingIcon = Icons.Rounded.UploadFile,
                            enabled = interactive,
                            onClick = {
                                haptics.play(Haptic.Tap)
                                onImportAudio()
                            },
                        )
                    }
                }
            }

            is ChordAnalysisState.Preparing,
            is ChordAnalysisState.Analyzing,
            -> {
                val label = if (analysisState is ChordAnalysisState.Preparing) {
                    stringResource(Res.string.play_along_preparing)
                } else {
                    stringResource(Res.string.play_along_analyzing)
                }
                PlayAlongIndeterminateProgress(
                    label = label,
                    accent = accents.primary,
                    reduceAnimation = reduceAnimation,
                )
            }

            is ChordAnalysisState.Ready -> {
                PlayAlongReadyCardBody(
                    timeline = analysisState.timeline,
                    session = session,
                    tuning = tuning,
                    position = position,
                    accents = accents,
                    reduceAnimation = reduceAnimation,
                    animSpeed = animSpeed,
                )
            }

            is ChordAnalysisState.UnsupportedSource -> {
                val message = when (analysisState.reason) {
                    UnsupportedSourceReason.LIVE_RADIO -> stringResource(Res.string.play_along_unsupported_live)
                    UnsupportedSourceReason.SPOKEN_WORD -> stringResource(Res.string.play_along_unsupported_spoken)
                    UnsupportedSourceReason.SHARED_URL -> stringResource(Res.string.play_along_unsupported_url)
                }
                Text(
                    text = analysisState.detail ?: message,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.74f),
                )
                if (onImportAudio != null) {
                    Spacer(Modifier.height(12.dp))
                    PlayAlongSecondaryPill(
                        label = stringResource(Res.string.play_along_pick_local_file),
                        leadingIcon = Icons.Rounded.UploadFile,
                        enabled = interactive,
                        onClick = {
                            haptics.play(Haptic.Tap)
                            onImportAudio()
                        },
                    )
                }
            }

            is ChordAnalysisState.UnsupportedFormat -> {
                Text(
                    text = stringResource(Res.string.play_along_unsupported_format),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.74f),
                )
                if (onImportAudio != null) {
                    Spacer(Modifier.height(12.dp))
                    PlayAlongSecondaryPill(
                        label = stringResource(Res.string.play_along_choose_another_file),
                        leadingIcon = Icons.Rounded.UploadFile,
                        enabled = interactive,
                        onClick = {
                            haptics.play(Haptic.Tap)
                            onImportAudio()
                        },
                    )
                }
            }

            is ChordAnalysisState.Failed -> {
                Text(
                    text = playAlongFailureMessage(analysisState.reason, analysisState.message),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.76f),
                )
                Spacer(Modifier.height(12.dp))
                PlayAlongSecondaryPill(
                    label = stringResource(Res.string.play_along_retry),
                    leadingIcon = Icons.Rounded.Refresh,
                    enabled = interactive,
                    onClick = {
                        haptics.play(Haptic.Select)
                        onRetry()
                    },
                )
            }
        }

        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun PlayAlongOpenPill(
    label: String,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.96f))
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .semantics { this.contentDescription = contentDescription }
                .padding(horizontal = 16.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = Color(0xFF111216),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PlayAlongPeekStatus(
    state: ChordAnalysisState,
) {
    val text = when (state) {
        is ChordAnalysisState.Idle -> stringResource(Res.string.play_along_find_chords)
        is ChordAnalysisState.Preparing -> stringResource(Res.string.play_along_preparing)
        is ChordAnalysisState.Analyzing -> stringResource(Res.string.play_along_analyzing)
        is ChordAnalysisState.Ready -> ""
        is ChordAnalysisState.UnsupportedSource,
        is ChordAnalysisState.UnsupportedFormat,
        is ChordAnalysisState.Failed,
        -> stringResource(Res.string.play_along_retry)
    }
    if (text.isNotEmpty()) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
            color = Color.White.copy(alpha = 0.62f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PlayAlongReadyCardBody(
    timeline: ChordTimeline,
    session: PlayAlongSessionState,
    tuning: GuitarTuning,
    position: PlaybackPosition,
    accents: ChordPlayLiftedAccents,
    reduceAnimation: Boolean,
    animSpeed: Float,
) {
    // Leaf read of position.positionMs keeps recomposition isolated strictly to this preview body
    val activeIndex = timeline.activeIndexAt(position.positionMs)
    val activeSegment = timeline.segments.getOrNull(activeIndex)
    val upcomingSegments = timeline.upcomingAfter(activeIndex, count = 3)
    val scaledStiffness = (340f * animSpeed * animSpeed).coerceIn(85f, 1360f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Active chord morph slot: entering chord glides in & expands while exiting slides out left & fades
        AnimatedContent(
            targetState = activeSegment,
            contentKey = { it?.id },
            transitionSpec = {
                val enterSpec = spring<androidx.compose.ui.unit.IntOffset>(
                    dampingRatio = 0.86f,
                    stiffness = scaledStiffness,
                )
                val scaleSpec = spring<Float>(dampingRatio = 0.86f, stiffness = scaledStiffness)
                val slide = if (reduceAnimation) {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                } else {
                    (slideInHorizontally(enterSpec) { it / 2 } +
                        fadeIn(tween((240f / animSpeed).roundToInt().coerceIn(60, 600))) +
                        scaleIn(scaleSpec, initialScale = 0.85f)) togetherWith
                        (slideOutHorizontally(enterSpec) { -it / 2 } +
                            fadeOut(tween((180f / animSpeed).roundToInt().coerceIn(60, 600))) +
                            scaleOut(scaleSpec, targetScale = 0.88f))
                }
                slide.using(SizeTransform(clip = false))
            },
            label = "playAlongCardActiveChord",
        ) { segment ->
            val chordDisplay = segment?.let { session.resolveChord(it.chord, tuning) }
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 68.dp, minHeight = 58.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(accents.primary.copy(alpha = 0.22f))
                    .border(1.dp, accents.highlight.copy(alpha = 0.36f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = chordDisplay?.playedShape?.displayName() ?: "—",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = Color.White,
                    maxLines = 1,
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AnimatedContent(
                targetState = upcomingSegments,
                contentKey = { list -> list.firstOrNull()?.id },
                transitionSpec = {
                    val slideSpec = spring<androidx.compose.ui.unit.IntOffset>(
                        dampingRatio = 0.88f,
                        stiffness = scaledStiffness,
                    )
                    val spec = if (reduceAnimation) {
                        fadeIn(snap()) togetherWith fadeOut(snap())
                    } else {
                        (slideInHorizontally(slideSpec) { it / 3 } +
                            fadeIn(tween((220f / animSpeed).roundToInt().coerceIn(60, 600)))) togetherWith
                            (slideOutHorizontally(slideSpec) { -it / 3 } +
                                fadeOut(tween((170f / animSpeed).roundToInt().coerceIn(60, 600))))
                    }
                    spec.using(SizeTransform(clip = false))
                },
                label = "playAlongCardUpcomingRibbon",
            ) { upcoming ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    upcoming.forEachIndexed { idx, segment ->
                        val label = session.resolveChord(segment.chord, tuning).playedShape.displayName()
                        val alpha = when (idx) {
                            0 -> 0.14f
                            1 -> 0.10f
                            else -> 0.07f
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = alpha))
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = Color.White.copy(alpha = if (idx == 0) 0.92f else 0.76f),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            val keyAndBpm = listOfNotNull(
                timeline.keyLabel,
                timeline.bpm?.let { "$it BPM" },
            ).joinToString(" · ")
            if (keyAndBpm.isNotBlank()) {
                Text(
                    text = keyAndBpm,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.62f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun PlayAlongIndeterminateProgress(
    label: String,
    accent: Color,
    reduceAnimation: Boolean,
    modifier: Modifier = Modifier,
) {
    val pulseAlpha = if (reduceAnimation) {
        0.55f
    } else {
        val transition = rememberInfiniteTransition(label = "playAlongPulse")
        val animated by transition.animateFloat(
            initialValue = 0.28f,
            targetValue = 0.78f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "playAlongPulseAlpha",
        )
        animated
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = pulseAlpha)),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = Color.White.copy(alpha = 0.86f),
            )
        }
        // Calm indeterminate frosted shimmer bar (never a fake percentage)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.10f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                accent.copy(alpha = pulseAlpha * 0.25f),
                                accent.copy(alpha = pulseAlpha),
                                accent.copy(alpha = pulseAlpha * 0.25f),
                            ),
                        ),
                    ),
            )
        }
    }
}

@Composable
internal fun PlayAlongPreviewPill(
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.14f))
            .border(0.75.dp, accent.copy(alpha = 0.32f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun PlayAlongPrimaryPill(
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val contentColor = if (accent.luminance() > 0.45f) Color(0xFF121318) else Color.White
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(CircleShape)
            .background(accent)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = contentColor,
            maxLines = 1,
        )
    }
}

@Composable
internal fun PlayAlongSecondaryPill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.12f))
            .border(0.8.dp, Color.White.copy(alpha = 0.18f), CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.88f),
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
            color = Color.White.copy(alpha = 0.90f),
            maxLines = 1,
        )
    }
}

@Composable
internal fun playAlongFailureMessage(
    reason: ChordAnalysisFailureReason?,
    fallbackMessage: String?,
): String = when (reason) {
    ChordAnalysisFailureReason.DURATION_EXCEEDED ->
        stringResource(Res.string.play_along_failed_duration_limit)
    ChordAnalysisFailureReason.OFFLINE_OR_NETWORK ->
        stringResource(Res.string.play_along_failed_offline_stream)
    ChordAnalysisFailureReason.STREAM_TOO_LARGE ->
        stringResource(Res.string.play_along_failed_stream_too_large)
    ChordAnalysisFailureReason.TIMED_OUT ->
        stringResource(Res.string.play_along_failed_timeout)
    ChordAnalysisFailureReason.NO_CHORDS_DETECTED ->
        stringResource(Res.string.play_along_failed_no_chords)
    ChordAnalysisFailureReason.GENERIC,
    null,
    -> fallbackMessage?.takeIf { it.isNotBlank() } ?: stringResource(Res.string.play_along_failed_generic)
}
