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
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.playalong.ChordAnalysisState
import com.music.bitchord.data.playalong.ChordTimeline
import com.music.bitchord.data.playalong.GuitarTuning
import com.music.bitchord.data.playalong.GuitarVoicingLibrary
import com.music.bitchord.data.playalong.UnsupportedSourceReason
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.sharedui.resources.*
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import org.jetbrains.compose.resources.stringResource

/**
 * Shared expanded Play Along Panel rendered inside both Portrait (mid-screen above the live
 * WavePlay deck) and Landscape/Desktop (right stage).
 *
 * Strictly reads real [PlaybackPosition] for the active chord with zero independent timers.
 */
@Composable
internal fun PlayAlongPane(
    analysisState: ChordAnalysisState,
    session: PlayAlongSessionState,
    tuning: GuitarTuning,
    showFingerNumbers: Boolean,
    leftHanded: Boolean,
    isPlaying: Boolean,
    position: PlaybackPosition,
    palette: MeshPalette,
    onAnalyze: () -> Unit,
    onRetry: () -> Unit,
    onSeek: (Long) -> Unit,
    onOpenControls: () -> Unit,
    onImportAudio: (() -> Unit)?,
    onClose: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    val accents = rememberLiftedArtworkAccents(palette)
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Compact header — keeps maximum vertical budget for the chord stage & timeline
        PlayAlongPaneHeader(
            analysisState = analysisState,
            session = session,
            tuning = tuning,
            isPlaying = isPlaying,
            accents = accents,
            onOpenControls = {
                haptics.play(Haptic.Tap)
                onOpenControls()
            },
            onImportAudio = onImportAudio?.let { cb ->
                {
                    haptics.play(Haptic.Tap)
                    cb()
                }
            },
            onClose = onClose?.let { cb ->
                {
                    haptics.play(Haptic.Tap)
                    cb()
                }
            },
        )

        // Main stage
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            when (analysisState) {
                is ChordAnalysisState.Idle -> {
                    PlayAlongEmptyStage(
                        title = stringResource(Res.string.play_along_find_chords),
                        accent = accents.primary,
                        primaryLabel = stringResource(Res.string.play_along_analyze_cta),
                        onPrimary = {
                            haptics.play(Haptic.Select)
                            onAnalyze()
                        },
                        secondaryLabel = if (onImportAudio != null) stringResource(Res.string.play_along_import_audio) else null,
                        onSecondary = onImportAudio,
                    )
                }

                is ChordAnalysisState.Preparing,
                is ChordAnalysisState.Analyzing,
                -> {
                    val label = if (analysisState is ChordAnalysisState.Preparing) {
                        stringResource(Res.string.play_along_preparing)
                    } else {
                        stringResource(Res.string.play_along_analyzing)
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color.White.copy(alpha = 0.07f))
                            .border(0.8.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(24.dp))
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        PlayAlongIndeterminateProgress(
                            label = label,
                            accent = accents.primary,
                            reduceAnimation = reduceAnimation,
                        )
                    }
                }

                is ChordAnalysisState.Ready -> {
                    PlayAlongSyncedStage(
                        timeline = analysisState.timeline,
                        session = session,
                        tuning = tuning,
                        showFingerNumbers = showFingerNumbers,
                        leftHanded = leftHanded,
                        position = position,
                        accents = accents,
                        reduceAnimation = reduceAnimation,
                        onSeek = onSeek,
                    )
                }

                is ChordAnalysisState.UnsupportedSource -> {
                    val message = when (analysisState.reason) {
                        UnsupportedSourceReason.LIVE_RADIO -> stringResource(Res.string.play_along_unsupported_live)
                        UnsupportedSourceReason.SPOKEN_WORD -> stringResource(Res.string.play_along_unsupported_spoken)
                        UnsupportedSourceReason.SHARED_URL -> stringResource(Res.string.play_along_unsupported_url)
                    }
                    PlayAlongEmptyStage(
                        title = analysisState.detail ?: message,
                        accent = accents.primary,
                        primaryLabel = if (onImportAudio != null) stringResource(Res.string.play_along_pick_local_file) else null,
                        onPrimary = onImportAudio,
                        secondaryLabel = null,
                        onSecondary = null,
                    )
                }

                is ChordAnalysisState.UnsupportedFormat -> {
                    PlayAlongEmptyStage(
                        title = stringResource(Res.string.play_along_unsupported_format),
                        accent = accents.primary,
                        primaryLabel = if (onImportAudio != null) stringResource(Res.string.play_along_choose_another_file) else null,
                        onPrimary = onImportAudio,
                        secondaryLabel = null,
                        onSecondary = null,
                    )
                }

                is ChordAnalysisState.Failed -> {
                    PlayAlongEmptyStage(
                        title = playAlongFailureMessage(analysisState.reason, analysisState.message),
                        accent = accents.primary,
                        primaryLabel = stringResource(Res.string.play_along_retry),
                        onPrimary = {
                            haptics.play(Haptic.Select)
                            onRetry()
                        },
                        secondaryLabel = null,
                        onSecondary = null,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayAlongPaneHeader(
    analysisState: ChordAnalysisState,
    session: PlayAlongSessionState,
    tuning: GuitarTuning,
    isPlaying: Boolean,
    accents: ChordPlayLiftedAccents,
    onOpenControls: () -> Unit,
    onImportAudio: (() -> Unit)?,
    onClose: (() -> Unit)?,
) {
    val isReady = analysisState is ChordAnalysisState.Ready
    val isPreview = (analysisState as? ChordAnalysisState.Ready)?.timeline?.isPreview == true
    val controlsPillText = buildString {
        append(tuning.shortLabel)
        if (session.capoFret > 0) append(" · Capo ${session.capoFret}")
        if (session.transposeSemitones != 0) append(" · ${formatSignedSemitones(session.transposeSemitones)}")
    }
    val controlsCd = stringResource(Res.string.play_along_controls_cd)
    val importCd = stringResource(Res.string.play_along_import_audio)
    val closeCd = stringResource(Res.string.play_along_close_cd)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        PlayAlongGuitarIcon(
            accents = accents,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = stringResource(Res.string.play_along_title),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White.copy(alpha = 0.94f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (isReady) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (isPlaying) accents.primary else Color.White.copy(alpha = 0.35f)),
            )
            PlayAlongPreviewPill(
                label = stringResource(
                    if (isPreview) Res.string.play_along_preview_chip
                    else Res.string.play_along_synced_badge,
                ),
                accent = if (isPreview) accents.highlight else accents.primary,
            )
        }

        Spacer(Modifier.weight(1f))

        // Compact Guitar Controls trigger pill (48 dp height hit target)
        Row(
            modifier = Modifier
                .defaultMinSize(minHeight = 48.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onOpenControls)
                .semantics { contentDescription = controlsCd }
                .padding(vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.11f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    tint = accents.highlight,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = controlsPillText,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White.copy(alpha = 0.90f),
                    maxLines = 1,
                )
            }
        }

        if (onImportAudio != null) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onImportAudio)
                    .semantics { contentDescription = importCd },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.UploadFile,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.78f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        if (onClose != null) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onClose)
                    .semantics { contentDescription = closeCd },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.78f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun PlayAlongSyncedStage(
    timeline: ChordTimeline,
    session: PlayAlongSessionState,
    tuning: GuitarTuning,
    showFingerNumbers: Boolean,
    leftHanded: Boolean,
    position: PlaybackPosition,
    accents: ChordPlayLiftedAccents,
    reduceAnimation: Boolean,
    onSeek: (Long) -> Unit,
) {
    val haptics = rememberHaptics()
    // Leaf read of PlaybackPosition keeps invalidation tightly scoped here
    val activeIndex = timeline.activeIndexAt(position.positionMs)
    val activeSegment = timeline.segments.getOrNull(activeIndex)
    val upcoming = timeline.upcomingAfter(activeIndex, count = 2)

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Hero stage: active chord diagram + voicing cycle pill flanked by 1–2 tap-to-seek upcoming chords
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left/Center Hero Diagram + Chord Title
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (activeSegment != null) {
                    val display = session.resolveChord(activeSegment.chord, tuning)
                    val playedChord = display.playedShape
                    val voicings = GuitarVoicingLibrary.voicingsFor(playedChord, tuning)
                    val voicingIndex = session.voicingIndexFor(playedChord, voicings.size)
                    val activeVoicing = voicings.getOrNull(voicingIndex)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            AnimatedContent(
                                targetState = activeSegment.id to display,
                                transitionSpec = {
                                    val slideSpec = spring<androidx.compose.ui.unit.IntOffset>(
                                        dampingRatio = 0.86f,
                                        stiffness = Spring.StiffnessMediumLow,
                                    )
                                    val scaleSpec = spring<Float>(
                                        dampingRatio = 0.86f,
                                        stiffness = Spring.StiffnessMediumLow,
                                    )
                                    val spec = if (reduceAnimation) {
                                        fadeIn(snap()) togetherWith fadeOut(snap())
                                    } else {
                                        (slideInHorizontally(slideSpec) { it / 3 } + fadeIn(tween(220)) + scaleIn(scaleSpec, initialScale = 0.92f)) togetherWith
                                            (slideOutHorizontally(slideSpec) { -it / 3 } + fadeOut(tween(160)) + scaleOut(scaleSpec, targetScale = 0.92f))
                                    }
                                    spec.using(SizeTransform(clip = false))
                                },
                                label = "playAlongHeroChordTitle",
                            ) { (_, current) ->
                                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(
                                        text = current.playedShape.displayName(),
                                        style = MaterialTheme.typography.headlineLarge.copy(
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = (-0.8).sp,
                                        ),
                                        color = Color.White,
                                        maxLines = 1,
                                    )
                                    if (current.differsFromSounding) {
                                        Text(
                                            text = stringResource(
                                                Res.string.play_along_sounding_chord,
                                                current.soundingChord.displayName(),
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = accents.highlight.copy(alpha = 0.88f),
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }

                        if (voicings.size > 1) {
                            val voicingText = stringResource(
                                Res.string.play_along_voicing_counter,
                                voicingIndex + 1,
                                voicings.size,
                            )
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                    .clip(CircleShape)
                                    .clickable(role = Role.Button) {
                                        haptics.play(Haptic.Tap)
                                        session.cycleVoicing(playedChord, voicings.size)
                                    }
                                    .semantics(mergeDescendants = true) {
                                        contentDescription = "$voicingText, cycle guitar voicing"
                                    }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.10f))
                                        .border(0.75.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                ) {
                                    Text(
                                        text = voicingText,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = accents.highlight,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }

                    if (activeVoicing != null) {
                        GuitarFretboardDiagram(
                            voicing = activeVoicing,
                            chord = playedChord,
                            voicingIndex = voicingIndex,
                            totalVoicings = voicings.size,
                            showFingerNumbers = showFingerNumbers,
                            leftHanded = leftHanded,
                            accents = accents,
                            reduceAnimation = reduceAnimation,
                            onCycleVoicing = {
                                if (voicings.size > 1) {
                                    haptics.play(Haptic.Tap)
                                    session.cycleVoicing(playedChord, voicings.size)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(0.84f, matchHeightConstraintsFirst = true),
                        )
                    }
                }
            }

            // Right secondary column: 1–2 muted tap-to-seek upcoming chord cards
            if (upcoming.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .width(96.dp)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(Res.string.play_along_next_chords),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.4.sp,
                        ),
                        color = Color.White.copy(alpha = 0.56f),
                        maxLines = 1,
                    )
                    AnimatedContent(
                        targetState = upcoming,
                        contentKey = { list -> list.firstOrNull()?.id },
                        transitionSpec = {
                            val slideSpec = spring<androidx.compose.ui.unit.IntOffset>(
                                dampingRatio = 0.88f,
                                stiffness = 360f,
                            )
                            val spec = if (reduceAnimation) {
                                fadeIn(snap()) togetherWith fadeOut(snap())
                            } else {
                                (slideInVertically(slideSpec) { it / 3 } + fadeIn(tween(200))) togetherWith
                                    (slideOutVertically(slideSpec) { -it / 3 } + fadeOut(tween(150)))
                            }
                            spec.using(SizeTransform(clip = false))
                        },
                        label = "playAlongPaneUpNext",
                    ) { visibleUpcoming ->
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            visibleUpcoming.forEach { nextSegment ->
                                val nextDisplay = session.resolveChord(nextSegment.chord, tuning)
                                val chordLabel = nextDisplay.playedShape.displayName()
                                val spokenChord = nextDisplay.playedShape.spokenName()
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 54.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Color.White.copy(alpha = 0.08f))
                                        .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
                                        .clickable(role = Role.Button) {
                                            haptics.play(Haptic.Select)
                                            onSeek(nextSegment.startMs)
                                        }
                                        .semantics(mergeDescendants = true) {
                                            contentDescription = "Up next $spokenChord, double tap to seek"
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = chordLabel,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color.White.copy(alpha = 0.78f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom proportional playback-synced Chord Timeline strip
        PlayAlongTimeline(
            timeline = timeline,
            session = session,
            tuning = tuning,
            position = position,
            accents = accents,
            reduceAnimation = reduceAnimation,
            onSeek = onSeek,
        )
    }
}

@Composable
private fun PlayAlongEmptyStage(
    title: String,
    accent: Color,
    primaryLabel: String?,
    onPrimary: (() -> Unit)?,
    secondaryLabel: String?,
    onSecondary: (() -> Unit)?,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Color.White.copy(alpha = 0.07f))
            .border(0.8.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(24.dp))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.84f),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (primaryLabel != null && onPrimary != null) {
                PlayAlongPrimaryPill(
                    label = primaryLabel,
                    accent = accent,
                    onClick = onPrimary,
                )
            }
            if (secondaryLabel != null && onSecondary != null) {
                PlayAlongSecondaryPill(
                    label = secondaryLabel,
                    leadingIcon = Icons.Rounded.UploadFile,
                    onClick = onSecondary,
                )
            }
        }
    }
}
