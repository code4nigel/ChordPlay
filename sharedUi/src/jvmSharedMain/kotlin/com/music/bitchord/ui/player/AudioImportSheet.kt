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

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.playalong.ChordAnalysisFailureReason
import com.music.bitchord.data.playalong.ChordTimeline
import com.music.bitchord.sharedui.resources.*
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.utils.containSheetGestures
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private val IMPORT_SHEET_SHAPE = RoundedCornerShape(28.dp)
private val IMPORT_META_CARD_SHAPE = RoundedCornerShape(18.dp)
private val IMPORT_ART_SHAPE = RoundedCornerShape(12.dp)

/**
 * Six honest states for Android's shared/picked audio import flow — zero fake percentages.
 */
sealed interface AudioImportUiState {
    data class Preparing(val fileName: String? = null) : AudioImportUiState

    data class Analyzing(
        val fileName: String,
        val title: String,
        val artist: String?,
        val album: String?,
        val durationText: String?,
        val artworkUrl: String?,
        val metadataDetected: Boolean,
    ) : AudioImportUiState

    data class Ready(
        val fileName: String,
        val song: Song,
        val durationMs: Long,
        val metadataDetected: Boolean,
        val timeline: ChordTimeline,
    ) : AudioImportUiState

    data class UnsupportedSource(val sourceLabel: String? = null) : AudioImportUiState

    data class UnsupportedFormat(
        val fileName: String? = null,
        val mimeType: String? = null,
    ) : AudioImportUiState

    data class Failed(
        val fileName: String? = null,
        val message: String? = null,
        val reason: ChordAnalysisFailureReason? = null,
    ) : AudioImportUiState
}

/**
 * Frosted Audio Import Sheet using ChordPlay's shared modal glass/solid grammar.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AudioImportSheet(
    state: AudioImportUiState,
    hazeState: HazeState?,
    accentColor: Color?,
    onOpenInPlayer: (Song, Long) -> Unit,
    onPickLocalFile: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    val reduceDynamicBlur by PlayerSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val accent = accentColor ?: Color(0xFF6B8AFF)
    val guitarAccents = remember(accent) {
        val highlight = lerpColor(accent, Color.White, 0.52f)
        ChordPlayLiftedAccents(
            primary = accent,
            secondary = lerpColor(accent, Color(0xFF2B2246), 0.35f),
            highlight = highlight,
            filament = highlight,
        )
    }

    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val slideOffsetPx = with(density) { 28.dp.toPx() }
    val enterProgress = remember { Animatable(0f) }
    var dismissing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (reduceAnimation) {
            enterProgress.snapTo(1f)
        } else {
            enterProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.86f, stiffness = 480f),
            )
        }
    }

    val requestDismiss: () -> Unit = {
        if (!dismissing) {
            dismissing = true
            if (reduceAnimation) {
                onDismiss()
            } else {
                scope.launch {
                    enterProgress.animateTo(0f, spring(dampingRatio = 0.92f, stiffness = 540f))
                    onDismiss()
                }
            }
        }
    }

    val surfaceModifier = playerModalSurfaceModifier(
        shape = IMPORT_SHEET_SHAPE,
        hazeState = hazeState,
        accentColor = accent,
        reduceDynamicBlur = reduceDynamicBlur,
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.50f * enterProgress.value))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = requestDismiss,
            )
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 18.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
                .graphicsLayer {
                    val p = enterProgress.value
                    alpha = p
                    translationY = (1f - p) * slideOffsetPx
                }
                .then(surfaceModifier)
                .containSheetGestures()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PlayAlongGuitarIcon(
                    accents = guitarAccents,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = stringResource(Res.string.audio_import_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val closeCd = stringResource(Res.string.play_along_close_cd)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button) {
                            haptics.play(Haptic.Tap)
                            requestDismiss()
                        }
                        .semantics { contentDescription = closeCd },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.80f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // Metadata card when track metadata / filename has been resolved
            when (state) {
                is AudioImportUiState.Analyzing -> ImportedTrackCard(
                    title = state.title,
                    subtitle = listOfNotNull(state.artist, state.album, state.durationText)
                        .filter { it.isNotBlank() }
                        .joinToString(" · ")
                        .ifBlank { state.fileName },
                    artworkUrl = state.artworkUrl,
                    metadataDetected = state.metadataDetected,
                    accent = accent,
                )
                is AudioImportUiState.Ready -> ImportedTrackCard(
                    title = state.song.title,
                    subtitle = listOfNotNull(state.song.artist, state.song.albumName, state.song.durationText)
                        .filter { it.isNotBlank() }
                        .joinToString(" · ")
                        .ifBlank { state.fileName },
                    artworkUrl = state.song.thumbnailUrl,
                    metadataDetected = state.metadataDetected,
                    accent = accent,
                )
                else -> Unit
            }

            // Honest state body
            when (state) {
                is AudioImportUiState.Preparing -> {
                    PlayAlongIndeterminateProgress(
                        label = stringResource(Res.string.play_along_preparing),
                        accent = accent,
                        reduceAnimation = reduceAnimation,
                    )
                    Text(
                        text = buildString {
                            append(stringResource(Res.string.audio_import_preparing_detail))
                            if (!state.fileName.isNullOrBlank()) {
                                append(" (${state.fileName})")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.70f),
                    )
                }

                is AudioImportUiState.Analyzing -> {
                    PlayAlongIndeterminateProgress(
                        label = stringResource(Res.string.play_along_analyzing),
                        accent = accent,
                        reduceAnimation = reduceAnimation,
                    )
                    Text(
                        text = stringResource(Res.string.audio_import_analyzing_detail),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.70f),
                    )
                }

                is AudioImportUiState.Ready -> {
                    PlayAlongPreviewPill(
                        label = stringResource(
                            if (state.timeline.isPreview) Res.string.play_along_preview_badge
                            else Res.string.play_along_synced_badge,
                        ),
                        accent = accent,
                    )
                    val previewChords = state.timeline.previewRibbon(maxCount = 4)
                    if (previewChords.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            previewChords.forEach { chord ->
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.10f))
                                        .border(0.75.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                ) {
                                    Text(
                                        text = chord.displayName(),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color.White.copy(alpha = 0.92f),
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = stringResource(Res.string.audio_import_ready_detail),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.74f),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PlayAlongPrimaryPill(
                            label = stringResource(Res.string.audio_import_open_in_player),
                            accent = accent,
                            onClick = {
                                haptics.play(Haptic.Select)
                                onOpenInPlayer(state.song, state.durationMs)
                            },
                        )
                        PlayAlongSecondaryPill(
                            label = stringResource(Res.string.play_along_choose_another_file),
                            leadingIcon = Icons.Rounded.UploadFile,
                            onClick = {
                                haptics.play(Haptic.Tap)
                                onPickLocalFile()
                            },
                        )
                    }
                }

                is AudioImportUiState.UnsupportedSource -> {
                    Text(
                        text = stringResource(Res.string.play_along_unsupported_url),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.88f),
                    )
                    if (!state.sourceLabel.isNullOrBlank()) {
                        Text(
                            text = state.sourceLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.56f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    PlayAlongPrimaryPill(
                        label = stringResource(Res.string.play_along_pick_local_file),
                        accent = accent,
                        onClick = {
                            haptics.play(Haptic.Select)
                            onPickLocalFile()
                        },
                    )
                }

                is AudioImportUiState.UnsupportedFormat -> {
                    Text(
                        text = stringResource(Res.string.play_along_unsupported_format),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.88f),
                    )
                    val detail = listOfNotNull(state.fileName, state.mimeType)
                        .filter { it.isNotBlank() }
                        .joinToString(" · ")
                    if (detail.isNotEmpty()) {
                        Text(
                            text = detail,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.56f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    PlayAlongPrimaryPill(
                        label = stringResource(Res.string.play_along_choose_another_file),
                        accent = accent,
                        onClick = {
                            haptics.play(Haptic.Select)
                            onPickLocalFile()
                        },
                    )
                }

                is AudioImportUiState.Failed -> {
                    Text(
                        text = playAlongFailureMessage(state.reason, state.message),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.88f),
                    )
                    if (!state.fileName.isNullOrBlank()) {
                        Text(
                            text = state.fileName,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.56f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PlayAlongPrimaryPill(
                            label = stringResource(Res.string.play_along_retry),
                            accent = accent,
                            onClick = {
                                haptics.play(Haptic.Select)
                                onRetry()
                            },
                        )
                        PlayAlongSecondaryPill(
                            label = stringResource(Res.string.play_along_choose_another_file),
                            leadingIcon = Icons.Rounded.UploadFile,
                            onClick = {
                                haptics.play(Haptic.Tap)
                                onPickLocalFile()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportedTrackCard(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    metadataDetected: Boolean,
    accent: Color,
) {
    val badgeText = if (metadataDetected) {
        stringResource(Res.string.audio_import_metadata_detected)
    } else {
        stringResource(Res.string.audio_import_using_filename)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(IMPORT_META_CARD_SHAPE)
            .background(Color.White.copy(alpha = 0.08f))
            .border(0.75.dp, Color.White.copy(alpha = 0.14f), IMPORT_META_CARD_SHAPE)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(IMPORT_ART_SHAPE)
                .background(Color.White.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.65f),
                modifier = Modifier.size(24.dp),
            )
            if (!artworkUrl.isNullOrBlank()) {
                AsyncImage(
                    model = artworkUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.70f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.size(1.dp))
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = accent.copy(alpha = 0.95f),
                maxLines = 1,
            )
        }
    }
}
