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
import com.music.bitchord.data.lyrics.LyricLine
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
    trackKey: String = "",
    syncedLyricsEnabled: Boolean = false,
    lyrics: List<LyricLine> = emptyList(),
    lyricsPlayhead: LyricPlayhead? = null,
    trackDurationMs: Long = 0L,
) {
    val haptics = rememberHaptics()
    val accents = rememberLiftedArtworkAccents(palette)
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Centered Play Along header with top-right Voicing + Guitar Controls pills
        PlayAlongPaneHeader(
            analysisState = analysisState,
            session = session,
            tuning = tuning,
            position = position,
            accents = accents,
            onOpenControls = {
                haptics.play(Haptic.Tap)
                onOpenControls()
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
                        isPlaying = isPlaying,
                        position = position,
                        accents = accents,
                        reduceAnimation = reduceAnimation,
                        trackKey = trackKey,
                        syncedLyricsEnabled = syncedLyricsEnabled,
                        lyrics = lyrics,
                        lyricsPlayhead = lyricsPlayhead,
                        trackDurationMs = trackDurationMs,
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
    position: PlaybackPosition,
    accents: ChordPlayLiftedAccents,
    onOpenControls: () -> Unit,
) {
    val readyTimeline = (analysisState as? ChordAnalysisState.Ready)?.timeline
    val isPreview = readyTimeline?.isPreview == true
    val controlsPillText = buildString {
        append(tuning.shortLabel)
        if (session.capoFret > 0) append(" · Capo ${session.capoFret}")
        if (session.transposeSemitones != 0) append(" · ${formatSignedSemitones(session.transposeSemitones)}")
    }
    val controlsCd = stringResource(Res.string.play_along_controls_cd)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp),
    ) {
        // Centered brand + title (+ honest Preview chip only when in sample preview mode)
        Row(
            modifier = Modifier.align(Alignment.Center),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PlayAlongGuitarIcon(
                accents = accents,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = stringResource(Res.string.play_along_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White.copy(alpha = 0.94f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (isPreview) {
                PlayAlongPreviewPill(
                    label = stringResource(Res.string.play_along_preview_chip),
                    accent = accents.highlight,
                )
            }
        }

        // Top-right Voicing cycle pill + Guitar Controls pill (48 dp hit targets)
        Row(
            modifier = Modifier.align(Alignment.CenterEnd),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (readyTimeline != null) {
                PlayAlongVoicingHeaderPill(
                    timeline = readyTimeline,
                    session = session,
                    tuning = tuning,
                    position = position,
                    accents = accents,
                )
            }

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
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayAlongVoicingHeaderPill(
    timeline: ChordTimeline,
    session: PlayAlongSessionState,
    tuning: GuitarTuning,
    position: PlaybackPosition,
    accents: ChordPlayLiftedAccents,
) {
    val haptics = rememberHaptics()
    val activeSegment = timeline.activeSegmentAt(position.positionMs) ?: return
    val display = session.resolveChord(activeSegment.chord, tuning)
    val playedChord = display.playedShape
    val voicings = GuitarVoicingLibrary.voicingsFor(playedChord, tuning)
    if (voicings.size <= 1) return

    val voicingIndex = session.voicingIndexFor(playedChord, voicings.size)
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
                .padding(horizontal = 9.dp, vertical = 5.dp),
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

@Composable
private fun PlayAlongSyncedStage(
    timeline: ChordTimeline,
    session: PlayAlongSessionState,
    tuning: GuitarTuning,
    showFingerNumbers: Boolean,
    leftHanded: Boolean,
    isPlaying: Boolean,
    position: PlaybackPosition,
    accents: ChordPlayLiftedAccents,
    reduceAnimation: Boolean,
    trackKey: String,
    syncedLyricsEnabled: Boolean,
    lyrics: List<LyricLine>,
    lyricsPlayhead: LyricPlayhead?,
    trackDurationMs: Long,
    onSeek: (Long) -> Unit,
) {
    val haptics = rememberHaptics()
    // Leaf read of PlaybackPosition keeps invalidation tightly scoped here
    val activeIndex = timeline.activeIndexAt(position.positionMs)
    val activeSegment = timeline.segments.getOrNull(activeIndex)
    val upcoming = timeline.upcomingAfter(activeIndex, count = 2)

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Stage: Left fretboard diagram + Right active chord title stacked above "Up next"
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (activeSegment != null) {
                val display = session.resolveChord(activeSegment.chord, tuning)
                val playedChord = display.playedShape
                val voicings = GuitarVoicingLibrary.voicingsFor(playedChord, tuning)
                val voicingIndex = session.voicingIndexFor(playedChord, voicings.size)
                val activeVoicing = voicings.getOrNull(voicingIndex)

                // Left: Fretboard Diagram
                Box(
                    modifier = Modifier
                        .weight(1.1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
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
                                .fillMaxHeight()
                                .aspectRatio(0.84f, matchHeightConstraintsFirst = true),
                        )
                    }
                }

                // Right: Active Chord Summary stacked cleanly above "Up next" cards
                Column(
                    modifier = Modifier
                        .weight(0.9f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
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
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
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

                    if (upcoming.isNotEmpty()) {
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
                                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                visibleUpcoming.forEach { nextSegment ->
                                    val nextDisplay = session.resolveChord(nextSegment.chord, tuning)
                                    val chordLabel = nextDisplay.playedShape.displayName()
                                    val spokenChord = nextDisplay.playedShape.spokenName()
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 48.dp)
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
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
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
        }

        // Optional 1-line synced lyric strip with chord badges directly above the timeline
        if (lyricsPlayhead != null && hasSyncedLyrics(lyrics, syncedLyricsEnabled)) {
            PlayAlongLyricChordStrip(
                trackKey = trackKey,
                lines = lyrics,
                lyricsPlayhead = lyricsPlayhead,
                isPlaying = isPlaying,
                timeline = timeline,
                trackDurationMs = trackDurationMs,
                session = session,
                tuning = tuning,
                accents = accents,
                reduceAnimation = reduceAnimation,
                onSeek = onSeek,
            )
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
