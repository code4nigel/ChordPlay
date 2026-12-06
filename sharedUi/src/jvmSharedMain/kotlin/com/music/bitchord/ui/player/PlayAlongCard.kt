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

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowUp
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
import com.music.bitchord.ui.icons.BitChordIcons
import dev.chrisbanes.haze.HazeState
import org.jetbrains.compose.resources.stringResource

internal val PLAY_ALONG_PEEK_LIP_HEIGHT = 34.dp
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
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    val accents = rememberLiftedArtworkAccents(palette)
    val reduceDynamicBlur by PlayerSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()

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
            .clickable(
                role = Role.Button,
                onClick = {
                    haptics.play(Haptic.Expand)
                    onOpenPanel()
                },
            )
            .semantics { contentDescription = openCardCd }
            .padding(horizontal = 18.dp, vertical = 10.dp),
    ) {
        // Subtle drag handle inside the peek lip
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .size(width = 34.dp, height = 3.5.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.32f)),
        )

        Spacer(Modifier.height(6.dp))

        // Peek header row — stays crisp and legible inside the ~34 dp peek lip at scroll 0
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = BitChordIcons.PlayAlongGuitar,
                contentDescription = null,
                tint = accents.highlight,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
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
            Spacer(Modifier.weight(1f))
            PlayAlongPeekStatus(
                state = analysisState,
                session = session,
                tuning = tuning,
                accent = accents.highlight,
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowUp,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.62f),
                modifier = Modifier.size(18.dp),
            )
        }

        Spacer(Modifier.height(14.dp))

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
                        onClick = {
                            haptics.play(Haptic.Select)
                            onAnalyze()
                        },
                    )
                    if (onImportAudio != null) {
                        PlayAlongSecondaryPill(
                            label = stringResource(Res.string.play_along_import_audio),
                            leadingIcon = Icons.Rounded.UploadFile,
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
                    onOpenPanel = {
                        haptics.play(Haptic.Expand)
                        onOpenPanel()
                    },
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
                        onClick = {
                            haptics.play(Haptic.Tap)
                            onImportAudio()
                        },
                    )
                }
            }

            is ChordAnalysisState.Failed -> {
                Text(
                    text = analysisState.message ?: stringResource(Res.string.play_along_failed_generic),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.76f),
                )
                Spacer(Modifier.height(12.dp))
                PlayAlongSecondaryPill(
                    label = stringResource(Res.string.play_along_retry),
                    leadingIcon = Icons.Rounded.Refresh,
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
private fun PlayAlongPeekStatus(
    state: ChordAnalysisState,
    session: PlayAlongSessionState,
    tuning: GuitarTuning,
    accent: Color,
) {
    val text = when (state) {
        is ChordAnalysisState.Idle -> stringResource(Res.string.play_along_find_chords)
        is ChordAnalysisState.Preparing -> stringResource(Res.string.play_along_preparing)
        is ChordAnalysisState.Analyzing -> stringResource(Res.string.play_along_analyzing)
        is ChordAnalysisState.Ready -> {
            val ribbon = state.timeline.previewRibbon(maxCount = 4)
            ribbon.joinToString(" · ") { chord ->
                session.resolveChord(chord, tuning).playedShape.displayName()
            }
        }
        is ChordAnalysisState.UnsupportedSource,
        is ChordAnalysisState.UnsupportedFormat,
        is ChordAnalysisState.Failed,
        -> stringResource(Res.string.play_along_retry)
    }
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(
            fontWeight = if (state is ChordAnalysisState.Ready) FontWeight.SemiBold else FontWeight.Medium,
        ),
        color = if (state is ChordAnalysisState.Ready) accent else Color.White.copy(alpha = 0.62f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun PlayAlongReadyCardBody(
    timeline: ChordTimeline,
    session: PlayAlongSessionState,
    tuning: GuitarTuning,
    position: PlaybackPosition,
    accents: ChordPlayLiftedAccents,
    onOpenPanel: () -> Unit,
) {
    // Leaf read of position.positionMs keeps recomposition isolated strictly to this preview body
    val activeSegment = timeline.activeSegmentAt(position.positionMs)
    val activeDisplay = activeSegment?.let { session.resolveChord(it.chord, tuning) }
    val ribbon = remember(timeline, session.capoFret, session.transposeSemitones, tuning) {
        timeline.previewRibbon(maxCount = 4).map {
            session.resolveChord(it, tuning).playedShape.displayName()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (timeline.isPreview) {
            PlayAlongPreviewPill(
                label = stringResource(Res.string.play_along_preview_badge),
                accent = accents.highlight,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Live active chord tile
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 64.dp, minHeight = 56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(accents.primary.copy(alpha = 0.22f))
                    .border(1.dp, accents.highlight.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = activeDisplay?.playedShape?.displayName() ?: "—",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = Color.White,
                    maxLines = 1,
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ribbon.forEach { label ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = 0.10f))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = Color.White.copy(alpha = 0.88f),
                                maxLines = 1,
                            )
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

        PlayAlongPrimaryPill(
            label = stringResource(Res.string.play_along_open_cta),
            accent = accents.primary,
            onClick = onOpenPanel,
        )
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
) {
    val contentColor = if (accent.luminance() > 0.45f) Color(0xFF121318) else Color.White
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(CircleShape)
            .background(accent)
            .clickable(role = Role.Button, onClick = onClick)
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
) {
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.12f))
            .border(0.8.dp, Color.White.copy(alpha = 0.18f), CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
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
