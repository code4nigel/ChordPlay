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
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.playalong.ChordAnalysisState
import com.music.bitchord.data.playalong.ChordSymbol
import com.music.bitchord.data.playalong.GuitarTuning
import com.music.bitchord.data.playalong.PreviewChordTimelineSource
import com.music.bitchord.data.playalong.UnsupportedSourceReason
import com.music.bitchord.sharedui.resources.*
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.components.PillSegmentedControl
import com.music.bitchord.ui.components.elasticMenuTouch
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.utils.containSheetGestures
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private val POPOVER_SHAPE = RoundedCornerShape(28.dp)
private val GROUP_CARD_SHAPE = RoundedCornerShape(18.dp)

/**
 * Frosted floating modal popover for Play Along guitar controls:
 * - Global Tuning (`Standard`, `Eb`, `Drop D`) persisted in settings
 * - Per-track Capo Offset (`0..7`) & Transpose (`-6..+6`) with reset
 * - Global fretboard preferences (finger numbers, left-handed mirror)
 * - Debug-only preview state switcher (never compiled/rendered when `playAlongDebugEnabled` is false)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlayAlongControlsPopover(
    hazeState: HazeState,
    trackId: String,
    trackTitle: String,
    durationMs: Long,
    analysisState: ChordAnalysisState,
    session: PlayAlongSessionState,
    tuning: GuitarTuning,
    showFingerNumbers: Boolean,
    leftHanded: Boolean,
    palette: MeshPalette,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onImportAudio: (() -> Unit)? = null,
    onReanalyze: (() -> Unit)? = null,
) {
    val haptics = rememberHaptics()
    val accents = rememberLiftedArtworkAccents(palette)
    val reduceDynamicBlur by PlayerSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val neuralEnabled by PlayerSettings.playAlongNeuralModelEnabled.collectAsStateWithLifecycle()
    val neuralStatus by PlayerPlatform.host.playAlongNeuralModelStatus.collectAsStateWithLifecycle()
    val neuralSupported = PlayerPlatform.host.playAlongNeuralModelSupported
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
        shape = POPOVER_SHAPE,
        hazeState = hazeState,
        accentColor = accents.primary,
        reduceDynamicBlur = reduceDynamicBlur,
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.44f * enterProgress.value))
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
                .widthIn(max = 420.dp)
                .graphicsLayer {
                    val p = enterProgress.value
                    alpha = p
                    translationY = (1f - p) * slideOffsetPx
                }
                .elasticMenuTouch(enabled = !reduceAnimation)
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
                    accents = accents,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = stringResource(Res.string.play_along_controls_title),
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

            // Tuning segmented control (Global persisted)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(Res.string.play_along_tuning_label),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White.copy(alpha = 0.72f),
                )
                PillSegmentedControl(
                    options = GuitarTuning.entries.map { it.label },
                    selectedIndex = GuitarTuning.entries.indexOf(tuning).coerceAtLeast(0),
                    onSelect = { index ->
                        val picked = GuitarTuning.entries.getOrNull(index) ?: return@PillSegmentedControl
                        PlayerSettings.setPlayAlongTuning(picked)
                    },
                    accentColor = accents.primary,
                    forceDarkSurface = true,
                )
            }

            // Capo & Transpose grouped card (Per-track/session)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(GROUP_CARD_SHAPE)
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.12f), GROUP_CARD_SHAPE)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Capo Offset row (0..7)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val capoValueLabel = if (session.capoFret == 0) {
                        stringResource(Res.string.play_along_capo_off)
                    } else {
                        stringResource(Res.string.play_along_capo_badge, session.capoFret)
                    }
                    StepperControlRow(
                        label = stringResource(Res.string.play_along_capo_label),
                        valueLabel = capoValueLabel,
                        canDecrement = session.capoFret > 0,
                        canIncrement = session.capoFret < ChordSymbol.MAX_CAPO_FRET,
                        onDecrement = {
                            haptics.play(Haptic.Tap)
                            session.stepCapo(-1)
                        },
                        onIncrement = {
                            haptics.play(Haptic.Tap)
                            session.stepCapo(1)
                        },
                        accent = accents.primary,
                    )
                    if (session.capoFret > 0) {
                        Text(
                            text = stringResource(Res.string.play_along_capo_hint, session.capoFret),
                            style = MaterialTheme.typography.labelSmall,
                            color = accents.highlight.copy(alpha = 0.88f),
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .size(height = 0.75.dp, width = 0.dp)
                        .background(Color.White.copy(alpha = 0.09f)),
                )

                // Transpose row (-6..+6) with quick Reset pill
                val signedText = formatSignedSemitones(session.transposeSemitones)
                StepperControlRow(
                    label = stringResource(Res.string.play_along_transpose_label),
                    valueLabel = stringResource(Res.string.play_along_transpose_badge, signedText),
                    canDecrement = session.transposeSemitones > ChordSymbol.MIN_TRANSPOSE,
                    canIncrement = session.transposeSemitones < ChordSymbol.MAX_TRANSPOSE,
                    onDecrement = {
                        haptics.play(Haptic.Tap)
                        session.stepTranspose(-1)
                    },
                    onIncrement = {
                        haptics.play(Haptic.Tap)
                        session.stepTranspose(1)
                    },
                    accent = accents.primary,
                    trailingAction = if (session.transposeSemitones != 0) {
                        {
                            val resetLabel = stringResource(Res.string.play_along_reset)
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(CircleShape)
                                    .clickable(role = Role.Button) {
                                        haptics.play(Haptic.Select)
                                        session.resetTranspose()
                                    }
                                    .padding(horizontal = 4.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = resetLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = accents.highlight,
                                )
                            }
                        }
                    } else null,
                )
            }

            // Fretboard display preferences (Global persisted)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(GROUP_CARD_SHAPE)
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.12f), GROUP_CARD_SHAPE)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SwitchPreferenceRow(
                    label = stringResource(Res.string.play_along_finger_numbers),
                    checked = showFingerNumbers,
                    onCheckedChange = PlayerSettings::setPlayAlongShowFingerNumbers,
                    accent = accents.primary,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .size(height = 0.75.dp, width = 0.dp)
                        .background(Color.White.copy(alpha = 0.09f)),
                )
                SwitchPreferenceRow(
                    label = stringResource(Res.string.play_along_left_handed),
                    checked = leftHanded,
                    onCheckedChange = PlayerSettings::setPlayAlongLeftHanded,
                    accent = accents.primary,
                )
            }

            if (neuralSupported || (onReanalyze != null && analysisState is ChordAnalysisState.Ready && !analysisState.timeline.isPreview)) {
                val showReanalyzeRow = onReanalyze != null &&
                    analysisState is ChordAnalysisState.Ready &&
                    !analysisState.timeline.isPreview
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(GROUP_CARD_SHAPE)
                        .background(Color.White.copy(alpha = 0.06f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.12f), GROUP_CARD_SHAPE)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (neuralSupported) {
                        val engineSubtitle = when (val status = neuralStatus) {
                            is PlayAlongNeuralModelStatus.Downloading ->
                                stringResource(Res.string.play_along_engine_downloading, (status.progress * 100f).toInt())
                            PlayAlongNeuralModelStatus.Verifying ->
                                stringResource(Res.string.play_along_engine_verifying)
                            is PlayAlongNeuralModelStatus.Error ->
                                stringResource(Res.string.play_along_engine_error)
                            is PlayAlongNeuralModelStatus.Ready -> if (neuralEnabled) {
                                stringResource(Res.string.play_along_engine_neural_active)
                            } else {
                                stringResource(Res.string.play_along_engine_dsp_ready)
                            }
                            PlayAlongNeuralModelStatus.NotDownloaded ->
                                stringResource(Res.string.play_along_engine_dsp_download)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = accents.highlight,
                                modifier = Modifier.size(18.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(Res.string.play_along_neural_engine_label),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = Color.White.copy(alpha = 0.92f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = engineSubtitle,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (neuralStatus is PlayAlongNeuralModelStatus.Error) {
                                        Color(0xFFFF8A80)
                                    } else {
                                        Color.White.copy(alpha = 0.68f)
                                    },
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            when (val status = neuralStatus) {
                                is PlayAlongNeuralModelStatus.Ready -> {
                                    IosSwitch(
                                        checked = neuralEnabled,
                                        onCheckedChange = PlayerSettings::setPlayAlongNeuralModelEnabled,
                                        darkSurface = true,
                                        accentOverride = accents.primary,
                                    )
                                }
                                is PlayAlongNeuralModelStatus.NotDownloaded,
                                is PlayAlongNeuralModelStatus.Error,
                                -> {
                                    val actionLabel = if (status is PlayAlongNeuralModelStatus.Error) {
                                        stringResource(Res.string.play_along_retry)
                                    } else {
                                        stringResource(Res.string.play_along_download_cta)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                            .clip(CircleShape)
                                            .clickable(role = Role.Button) {
                                                haptics.play(Haptic.Tap)
                                                PlayerSettings.setPlayAlongNeuralModelEnabled(true)
                                                PlayerPlatform.host.downloadPlayAlongNeuralModel()
                                            }
                                            .padding(horizontal = 4.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(accents.primary.copy(alpha = 0.24f))
                                                .border(0.75.dp, accents.highlight.copy(alpha = 0.55f), CircleShape)
                                                .padding(horizontal = 12.dp, vertical = 6.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = actionLabel,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = Color.White,
                                            )
                                        }
                                    }
                                }
                                is PlayAlongNeuralModelStatus.Downloading -> {
                                    Text(
                                        text = "${(status.progress * 100f).toInt()}%",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = accents.highlight,
                                    )
                                }
                                PlayAlongNeuralModelStatus.Verifying -> {
                                    Text(
                                        text = "…",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = accents.highlight,
                                    )
                                }
                            }
                        }
                    }

                    if (neuralSupported && showReanalyzeRow) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .size(height = 0.75.dp, width = 0.dp)
                                .background(Color.White.copy(alpha = 0.09f)),
                        )
                    }

                    if (showReanalyzeRow) {
                        val reanalyzeLabel = stringResource(Res.string.play_along_reanalyze_track)
                        val reanalyzeHint = stringResource(Res.string.play_along_reanalyze_hint)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(role = Role.Button) {
                                    haptics.play(Haptic.Tap)
                                    requestDismiss()
                                    onReanalyze?.invoke()
                                }
                                .semantics(mergeDescendants = true) {
                                    contentDescription = "$reanalyzeLabel. $reanalyzeHint"
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = accents.highlight,
                                modifier = Modifier.size(18.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = reanalyzeLabel,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = Color.White.copy(alpha = 0.92f),
                                )
                                Text(
                                    text = reanalyzeHint,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.64f),
                                )
                            }
                        }
                    }
                }
            }

            if (onImportAudio != null) {
                val importLabel = stringResource(Res.string.play_along_import_audio)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(GROUP_CARD_SHAPE)
                        .background(Color.White.copy(alpha = 0.06f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.12f), GROUP_CARD_SHAPE)
                        .clickable(role = Role.Button) {
                            haptics.play(Haptic.Tap)
                            requestDismiss()
                            onImportAudio()
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.UploadFile,
                        contentDescription = null,
                        tint = accents.highlight,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = importLabel,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = Color.White.copy(alpha = 0.92f),
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Debug-only preview state switcher
            if (PlayerPlatform.host.playAlongDebugEnabled) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(Res.string.play_along_debug_states),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = accents.highlight.copy(alpha = 0.85f),
                    )
                    val source = PlayerPlatform.host.chordTimelineSource
                    val debugOptions = listOf(
                        "Idle" to null,
                        "Preparing" to ChordAnalysisState.Preparing(trackTitle),
                        "Analyzing" to ChordAnalysisState.Analyzing(trackTitle),
                        "Ready" to ChordAnalysisState.Ready(
                            PreviewChordTimelineSource.buildSampleTimeline(trackId, durationMs),
                        ),
                        "Live" to ChordAnalysisState.UnsupportedSource(UnsupportedSourceReason.LIVE_RADIO),
                        "Spoken" to ChordAnalysisState.UnsupportedSource(UnsupportedSourceReason.SPOKEN_WORD),
                        "URL" to ChordAnalysisState.UnsupportedSource(UnsupportedSourceReason.SHARED_URL),
                        "Format" to ChordAnalysisState.UnsupportedFormat(fileName = trackTitle),
                        "Failed" to ChordAnalysisState.Failed(null),
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        debugOptions.forEach { (label, targetState) ->
                            val selected = when {
                                targetState == null -> analysisState is ChordAnalysisState.Idle
                                targetState is ChordAnalysisState.Preparing -> analysisState is ChordAnalysisState.Preparing
                                targetState is ChordAnalysisState.Analyzing -> analysisState is ChordAnalysisState.Analyzing
                                targetState is ChordAnalysisState.Ready -> analysisState is ChordAnalysisState.Ready
                                targetState is ChordAnalysisState.UnsupportedFormat ->
                                    analysisState is ChordAnalysisState.UnsupportedFormat
                                targetState is ChordAnalysisState.Failed -> analysisState is ChordAnalysisState.Failed
                                targetState is ChordAnalysisState.UnsupportedSource &&
                                    analysisState is ChordAnalysisState.UnsupportedSource ->
                                    targetState.reason == analysisState.reason
                                else -> false
                            }
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) accents.primary.copy(alpha = 0.28f)
                                        else Color.White.copy(alpha = 0.08f),
                                    )
                                    .border(
                                        width = if (selected) 1.dp else 0.75.dp,
                                        color = if (selected) accents.highlight else Color.White.copy(alpha = 0.16f),
                                        shape = CircleShape,
                                    )
                                    .clickable(role = Role.Button) {
                                        haptics.play(Haptic.Tap)
                                        source.setDebugStateOverride(trackId, targetState)
                                    }
                                    .semantics(mergeDescendants = true) {
                                        this.selected = selected
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (selected) Color.White else Color.White.copy(alpha = 0.80f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepperControlRow(
    label: String,
    valueLabel: String,
    canDecrement: Boolean,
    canIncrement: Boolean,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    accent: Color,
    trailingAction: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = Color.White.copy(alpha = 0.92f),
            )
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelMedium,
                color = accent,
            )
        }
        trailingAction?.invoke()
        StepperButton(
            icon = Icons.Rounded.Remove,
            contentDescription = stringResource(Res.string.play_along_decrease_cd, label),
            enabled = canDecrement,
            onClick = onDecrement,
        )
        StepperButton(
            icon = Icons.Rounded.Add,
            contentDescription = stringResource(Res.string.play_along_increase_cd, label),
            enabled = canIncrement,
            onClick = onIncrement,
        )
    }
}

@Composable
private fun StepperButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = if (enabled) 0.14f else 0.05f))
                .border(
                    width = 0.75.dp,
                    color = Color.White.copy(alpha = if (enabled) 0.24f else 0.08f),
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White.copy(alpha = if (enabled) 0.92f else 0.30f),
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun SwitchPreferenceRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    accent: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = Color.White.copy(alpha = 0.92f),
            modifier = Modifier.weight(1f),
        )
        IosSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            darkSurface = true,
            accentOverride = accent,
        )
    }
}
