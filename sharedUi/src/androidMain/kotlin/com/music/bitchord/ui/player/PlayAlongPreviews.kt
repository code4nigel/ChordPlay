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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.playalong.ChordAnalysisState
import com.music.bitchord.data.playalong.GuitarTuning
import com.music.bitchord.data.playalong.PreviewChordTimelineSource
import com.music.bitchord.playback.PlaybackPosition
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

private val DarkArtworkPalette = MeshPalette(
    colors = listOf(
        Color(0xFF0E1526),
        Color(0xFF1E3254),
        Color(0xFF3E2659),
        Color(0xFF0A0D14),
    ),
)

private val BrightArtworkPalette = MeshPalette(
    colors = listOf(
        Color(0xFFF6D58E),
        Color(0xFFE88D67),
        Color(0xFFF3E9D2),
        Color(0xFF9FB7B9),
    ),
)

private val PreviewTimeline = PreviewChordTimelineSource.buildSampleTimeline(
    trackId = "preview-track",
    durationMs = 180_000L,
)

private val PreviewImportedSong = Song(
    videoId = "file:///cache/acoustic_demo.mp3",
    title = "Autumn Leaves (Demo)",
    artist = "Local Recording",
    thumbnailUrl = null,
    durationText = "3:00",
    albumName = "Acoustic Sessions",
)

@Composable
private fun PreviewStage(
    palette: MeshPalette,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.(HazeState) -> Unit,
) {
    val hazeState = remember { HazeState() }
    MaterialTheme(colorScheme = darkColorScheme()) {
        Box(
            modifier = modifier
                .background(Brush.verticalGradient(palette.colors.take(3)))
                .hazeSource(hazeState),
        ) {
            content(hazeState)
        }
    }
}

@Composable
private fun rememberPreviewPlaybackPosition(positionMs: Long = 28_000L): PlaybackPosition =
    remember(positionMs) {
        PlaybackPosition().apply { report(positionMs) }
    }

// ---- Collapsed PlayAlongCard across Dark / Bright artwork ----

@Preview(showBackground = true, backgroundColor = 0xFF0E1526, widthDp = 390)
@Composable
private fun PlayAlongCardIdleDarkPreview() {
    val session = remember { PlayAlongSessionState("preview-track") }
    val position = rememberPreviewPlaybackPosition()
    PreviewStage(
        palette = DarkArtworkPalette,
        modifier = Modifier.fillMaxWidth().padding(16.dp),
    ) { hazeState ->
        PlayAlongCard(
            analysisState = ChordAnalysisState.Idle,
            session = session,
            tuning = GuitarTuning.STANDARD,
            position = position,
            palette = DarkArtworkPalette,
            hazeState = hazeState,
            onAnalyze = {},
            onRetry = {},
            onOpenPanel = {},
            onImportAudio = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0E1526, widthDp = 390)
@Composable
private fun PlayAlongCardReadyDarkPreview() {
    val session = remember { PlayAlongSessionState("preview-track") }
    val position = rememberPreviewPlaybackPosition()
    PreviewStage(
        palette = DarkArtworkPalette,
        modifier = Modifier.fillMaxWidth().padding(16.dp),
    ) { hazeState ->
        PlayAlongCard(
            analysisState = ChordAnalysisState.Ready(PreviewTimeline),
            session = session,
            tuning = GuitarTuning.STANDARD,
            position = position,
            palette = DarkArtworkPalette,
            hazeState = hazeState,
            onAnalyze = {},
            onRetry = {},
            onOpenPanel = {},
            onImportAudio = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF6D58E, widthDp = 390)
@Composable
private fun PlayAlongCardIdleBrightPreview() {
    val session = remember { PlayAlongSessionState("preview-track") }
    val position = rememberPreviewPlaybackPosition()
    PreviewStage(
        palette = BrightArtworkPalette,
        modifier = Modifier.fillMaxWidth().padding(16.dp),
    ) { hazeState ->
        PlayAlongCard(
            analysisState = ChordAnalysisState.Idle,
            session = session,
            tuning = GuitarTuning.STANDARD,
            position = position,
            palette = BrightArtworkPalette,
            hazeState = hazeState,
            onAnalyze = {},
            onRetry = {},
            onOpenPanel = {},
            onImportAudio = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFF6D58E, widthDp = 390)
@Composable
private fun PlayAlongCardReadyBrightPreview() {
    val session = remember { PlayAlongSessionState("preview-track") }
    val position = rememberPreviewPlaybackPosition()
    PreviewStage(
        palette = BrightArtworkPalette,
        modifier = Modifier.fillMaxWidth().padding(16.dp),
    ) { hazeState ->
        PlayAlongCard(
            analysisState = ChordAnalysisState.Ready(PreviewTimeline),
            session = session,
            tuning = GuitarTuning.STANDARD,
            position = position,
            palette = BrightArtworkPalette,
            hazeState = hazeState,
            onAnalyze = {},
            onRetry = {},
            onOpenPanel = {},
            onImportAudio = {},
        )
    }
}

// ---- Expanded PlayAlongPane (Standard & Capo 2) ----

@Preview(showBackground = true, backgroundColor = 0xFF0E1526, widthDp = 400, heightDp = 640)
@Composable
private fun PlayAlongPaneStandardPreview() {
    val session = remember { PlayAlongSessionState("preview-track") }
    val position = rememberPreviewPlaybackPosition(28_000L)
    PreviewStage(
        palette = DarkArtworkPalette,
        modifier = Modifier.fillMaxWidth().height(640.dp).padding(horizontal = 16.dp),
    ) { _ ->
        PlayAlongPane(
            analysisState = ChordAnalysisState.Ready(PreviewTimeline),
            session = session,
            tuning = GuitarTuning.STANDARD,
            showFingerNumbers = true,
            leftHanded = false,
            isPlaying = true,
            position = position,
            palette = DarkArtworkPalette,
            onAnalyze = {},
            onRetry = {},
            onSeek = {},
            onOpenControls = {},
            onImportAudio = {},
            onClose = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0E1526, widthDp = 400, heightDp = 640)
@Composable
private fun PlayAlongPaneCapo2Preview() {
    val session = remember {
        PlayAlongSessionState("preview-track").apply {
            setCapo(2)
        }
    }
    val position = rememberPreviewPlaybackPosition(28_000L)
    PreviewStage(
        palette = DarkArtworkPalette,
        modifier = Modifier.fillMaxWidth().height(640.dp).padding(horizontal = 16.dp),
    ) { _ ->
        PlayAlongPane(
            analysisState = ChordAnalysisState.Ready(PreviewTimeline),
            session = session,
            tuning = GuitarTuning.STANDARD,
            showFingerNumbers = true,
            leftHanded = false,
            isPlaying = true,
            position = position,
            palette = DarkArtworkPalette,
            onAnalyze = {},
            onRetry = {},
            onSeek = {},
            onOpenControls = {},
            onImportAudio = {},
            onClose = {},
        )
    }
}

// ---- Guitar Controls Popover ----

@Preview(showBackground = true, backgroundColor = 0xFF0E1526, widthDp = 412, heightDp = 760)
@Composable
private fun PlayAlongControlsPopoverPreview() {
    val session = remember {
        PlayAlongSessionState("preview-track").apply {
            setCapo(2)
            setTranspose(1)
        }
    }
    PreviewStage(
        palette = DarkArtworkPalette,
        modifier = Modifier.fillMaxSize(),
    ) { hazeState ->
        PlayAlongControlsPopover(
            hazeState = hazeState,
            trackId = "preview-track",
            trackTitle = PreviewImportedSong.title,
            durationMs = 180_000L,
            analysisState = ChordAnalysisState.Ready(PreviewTimeline),
            session = session,
            tuning = GuitarTuning.STANDARD,
            showFingerNumbers = true,
            leftHanded = false,
            palette = DarkArtworkPalette,
            onDismiss = {},
        )
    }
}

// ---- All 6 AudioImportSheet States ----

@Preview(showBackground = true, backgroundColor = 0xFF0E1526, widthDp = 412, heightDp = 520)
@Composable
private fun AudioImportPreparingPreview() {
    PreviewStage(palette = DarkArtworkPalette, modifier = Modifier.fillMaxSize()) { hazeState ->
        AudioImportSheet(
            state = AudioImportUiState.Preparing("acoustic_demo.mp3"),
            hazeState = hazeState,
            accentColor = Color(0xFF7B9EFF),
            onOpenInPlayer = { _, _ -> },
            onPickLocalFile = {},
            onRetry = {},
            onDismiss = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0E1526, widthDp = 412, heightDp = 560)
@Composable
private fun AudioImportAnalyzingPreview() {
    PreviewStage(palette = DarkArtworkPalette, modifier = Modifier.fillMaxSize()) { hazeState ->
        AudioImportSheet(
            state = AudioImportUiState.Analyzing(
                fileName = "acoustic_demo.mp3",
                title = PreviewImportedSong.title,
                artist = PreviewImportedSong.artist,
                album = PreviewImportedSong.albumName,
                durationText = PreviewImportedSong.durationText,
                artworkUrl = null,
                metadataDetected = true,
            ),
            hazeState = hazeState,
            accentColor = Color(0xFF7B9EFF),
            onOpenInPlayer = { _, _ -> },
            onPickLocalFile = {},
            onRetry = {},
            onDismiss = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0E1526, widthDp = 412, heightDp = 600)
@Composable
private fun AudioImportReadyPreview() {
    PreviewStage(palette = DarkArtworkPalette, modifier = Modifier.fillMaxSize()) { hazeState ->
        AudioImportSheet(
            state = AudioImportUiState.Ready(
                fileName = "acoustic_demo.mp3",
                song = PreviewImportedSong,
                durationMs = 180_000L,
                metadataDetected = true,
                timeline = PreviewTimeline,
            ),
            hazeState = hazeState,
            accentColor = Color(0xFF7B9EFF),
            onOpenInPlayer = { _, _ -> },
            onPickLocalFile = {},
            onRetry = {},
            onDismiss = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0E1526, widthDp = 412, heightDp = 520)
@Composable
private fun AudioImportUnsupportedSourcePreview() {
    PreviewStage(palette = DarkArtworkPalette, modifier = Modifier.fillMaxSize()) { hazeState ->
        AudioImportSheet(
            state = AudioImportUiState.UnsupportedSource("https://example.com/track"),
            hazeState = hazeState,
            accentColor = Color(0xFF7B9EFF),
            onOpenInPlayer = { _, _ -> },
            onPickLocalFile = {},
            onRetry = {},
            onDismiss = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0E1526, widthDp = 412, heightDp = 520)
@Composable
private fun AudioImportUnsupportedFormatPreview() {
    PreviewStage(palette = DarkArtworkPalette, modifier = Modifier.fillMaxSize()) { hazeState ->
        AudioImportSheet(
            state = AudioImportUiState.UnsupportedFormat(
                fileName = "voice_memo.amr",
                mimeType = "audio/amr",
            ),
            hazeState = hazeState,
            accentColor = Color(0xFF7B9EFF),
            onOpenInPlayer = { _, _ -> },
            onPickLocalFile = {},
            onRetry = {},
            onDismiss = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0E1526, widthDp = 412, heightDp = 520)
@Composable
private fun AudioImportFailedPreview() {
    PreviewStage(palette = DarkArtworkPalette, modifier = Modifier.fillMaxSize()) { hazeState ->
        AudioImportSheet(
            state = AudioImportUiState.Failed(
                fileName = "corrupted.mp3",
                message = "Couldn't read audio stream from the selected file.",
            ),
            hazeState = hazeState,
            accentColor = Color(0xFF7B9EFF),
            onOpenInPlayer = { _, _ -> },
            onPickLocalFile = {},
            onRetry = {},
            onDismiss = {},
        )
    }
}
