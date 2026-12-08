/*
 * Copyright (C) 2024-2026 Kushagra Singh and BitChord contributors <https://github.com/kushagrasinghx/BitChord>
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

import android.content.Intent
import android.graphics.Bitmap
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.canvas.CanvasArtwork
import com.music.bitchord.data.canvas.CanvasRepository
import com.music.bitchord.data.canvas.CanvasSource
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.replay.ShareAction
import com.music.bitchord.ui.replay.cacheForSharing
import com.music.bitchord.ui.replay.saveToGallery
import com.music.bitchord.ui.replay.sendIntent
import com.music.bitchord.ui.screens.SegmentedControl
import dev.chrisbanes.haze.HazeState
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun AndroidLyricsShareSheet(
    hazeState: HazeState,
    request: LyricsShareRequest,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()

    var image by remember(request) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(request) { mutableStateOf(false) }
    var saved by remember(request) { mutableStateOf(false) }
    var story by remember(request) { mutableStateOf(true) }
    val showLogo by AppSettings.lyricsCardLogo.collectAsStateWithLifecycle()

    var clips by remember(request) {
        mutableStateOf(
            CanvasRepository.cached(request.song)?.let { mapOf(it.source to it) }.orEmpty(),
        )
    }
    LaunchedEffect(request) {
        clips = clips + runCatching { CanvasRepository.shareClipsFor(request.song) }.getOrDefault(emptyMap())
    }
    var background by remember(request) { mutableStateOf(ShareBackground.GRADIENT) }
    var asVideo by remember(request) { mutableStateOf(true) }
    val clip = background.source?.takeIf { asVideo }?.let(clips::get)?.let { found ->
        if (story) found.copy(url = found.portraitUrl ?: found.url) else found
    }
    val timeline = remember(request) { shareTimeline(request.lines) }
    val videoPossible = timeline != null || clips.isNotEmpty()
    val isVideo = asVideo && (clip != null || timeline != null)
    var saving by remember(request) { mutableStateOf(false) }

    var painter by remember(request) { mutableStateOf<LyricsCardPainter?>(null) }
    LaunchedEffect(request, story, showLogo, background, asVideo) {
        image = null
        painter = null
        failed = false
        saved = false
        runCatching {
            val paint = lyricsCardPainter(context, request, story, showLogo, transparent = clip != null)
            image = withContext(Dispatchers.Default) { paint.render(null) }
            painter = paint
        }.onFailure { failed = true }
    }

    var exporting by remember(request) { mutableStateOf(false) }
    var exported by remember(request) { mutableStateOf<Pair<Any, File>?>(null) }
    suspend fun videoFile(): File? {
        val look = listOf(clip, story, showLogo)
        exported?.takeIf { it.first == look && it.second.exists() }?.let { return it.second }
        exporting = true
        return try {
            val overlay = lyricsCardPainter(context, request, story, showLogo, transparent = true)
            exportLyricsVideo(context, request, clip, overlay, portrait = story)
                ?.also { exported = look to it }
        } finally {
            exporting = false
        }
    }

    PlayerDrawer(
        hazeState = hazeState,
        title = stringResource(R.string.lyrics_share_title),
        onDismiss = onDismiss,
        modifier = modifier,
        titleGap = 2.dp,
        maxHeight = (LocalConfiguration.current.screenHeightDp * DRAWER_SCREEN_SHARE).dp,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.lyrics_share_description),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.7f),
                textAlign = TextAlign.Start,
                modifier = Modifier.fillMaxWidth().padding(start = 4.dp),
            )

            SegmentedControl(
                options = listOf(
                    stringResource(R.string.lyrics_share_video),
                    stringResource(R.string.lyrics_share_image),
                ),
                selectedIndex = if (asVideo && videoPossible) 0 else 1,
                onSelect = {
                    haptics.play(Haptic.Tap)
                    asVideo = it == 0
                },
                disabled = if (videoPossible) emptySet() else setOf(0),
            )

            if (asVideo && videoPossible) {
                val choices = ShareBackground.entries.filter {
                    it != ShareBackground.OTHER || CanvasSource.OTHER in clips
                }
                SegmentedControl(
                    options = choices.map { stringResource(it.label) },
                    selectedIndex = choices.indexOf(background).coerceAtLeast(0),
                    onSelect = { background = choices[it] },
                    disabled = choices.withIndex()
                        .filter { (_, choice) -> choice.source != null && choice.source !in clips }
                        .mapTo(HashSet()) { it.index },
                )
            }

            val bitmap = image
            val ratio = bitmap?.let { it.width.toFloat() / it.height } ?: (9f / 16f)
            val previewH = (LocalConfiguration.current.screenHeightDp * PREVIEW_SCREEN_SHARE).dp
            val preview = Modifier
                .fillMaxWidth(0.92f)
                .wrapContentWidth()
                .height(previewH)
                .aspectRatio(ratio, matchHeightConstraintsFirst = true)
                .clip(RoundedCornerShape(18.dp))
            if (bitmap == null) {
                Box(
                    modifier = preview.background(Color.White.copy(alpha = 0.06f)),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(26.dp),
                        strokeWidth = 2.5.dp,
                        color = Color.White.copy(alpha = 0.75f),
                    )
                }
            } else if (clip != null) {
                Box(modifier = preview, contentAlignment = Alignment.Center) {
                    AndroidCanvasArtworkPlayer(
                        canvas = clip,
                        isPlaying = true,
                        modifier = Modifier.matchParentSize().blur(PREVIEW_BLUR),
                    )
                    Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = CLIP_SCRIM)))
                    CardPreview(
                        painter = painter,
                        card = bitmap,
                        timeline = timeline.takeIf { isVideo && !reduceAnimation },
                        modifier = Modifier.matchParentSize(),
                    )
                    if (exporting) ExportSpinner()
                }
            } else {
                Box(modifier = preview, contentAlignment = Alignment.Center) {
                    CardPreview(
                        painter = painter,
                        card = bitmap,
                        timeline = timeline.takeIf { isVideo && !reduceAnimation },
                        modifier = Modifier.matchParentSize(),
                    )
                    if (exporting) ExportSpinner()
                }
            }

            ShareAction(
                label = stringResource(if (story) R.string.lyrics_share_story_revert else R.string.lyrics_share_story),
                icon = if (story) Icons.Rounded.Image else ImageVector.vectorResource(R.drawable.ic_instagram),
                accent = false,
                enabled = image != null,
                plainFill = PlainFill,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    haptics.play(Haptic.Tap)
                    story = !story
                },
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(PlainFill)
                    .toggleable(
                        value = showLogo,
                        role = Role.Switch,
                        onValueChange = {
                            haptics.play(Haptic.Tap)
                            AppSettings.setLyricsCardLogo(it)
                        },
                    )
                    .padding(start = 18.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.lyrics_share_show_logo),
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                )
                IosSwitch(checked = showLogo, onCheckedChange = null)
            }

            if (failed) {
                Text(
                    text = stringResource(R.string.couldnt_draw_picture),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ShareAction(
                    label = stringResource(R.string.save),
                    icon = Icons.Rounded.Download,
                    accent = false,
                    enabled = image != null && !exporting && !saving,
                    plainFill = PlainFill,
                    modifier = Modifier.weight(1f),
                    saved = saved,
                    savedLabel = stringResource(R.string.saved_bang),
                    busy = saving,
                    busyLabel = stringResource(R.string.lyrics_share_saving),
                    onClick = {
                        val drawn = image
                        if (drawn != null) {
                            haptics.play(Haptic.Tap)
                            saved = false
                            saving = true
                            scope.launch {
                                val done = try {
                                    if (isVideo) {
                                        val video = videoFile()
                                        video != null && saveVideoToGallery(context, video, request.song.title)
                                    } else {
                                        saveToGallery(context, drawn, request.song.title, LYRICS_FILE_PREFIX)
                                    }
                                } finally {
                                    saving = false
                                }
                                if (!done) failed = true
                                saved = done
                            }
                        }
                    },
                )
                ShareAction(
                    label = stringResource(R.string.share),
                    icon = Icons.Rounded.IosShare,
                    accent = true,
                    enabled = image != null && !exporting && !saving,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val drawn = image
                        if (drawn != null) {
                            haptics.play(Haptic.Tap)
                            val caption = ChordPlayShareLinks.songCaption(request.song)
                            scope.launch {
                                val send = if (isVideo) {
                                    videoFile()?.let { shareVideoIntent(context, it, text = caption) }
                                } else {
                                    cacheForSharing(context, drawn, LYRICS_FILE_NAME)?.let {
                                        sendIntent(it, text = caption)
                                    }
                                }
                                if (send == null) {
                                    failed = true
                                    saved = false
                                } else {
                                    context.startActivity(
                                        Intent.createChooser(send, context.getString(R.string.share_your_lyrics)),
                                    )
                                }
                            }
                        }
                    },
                )
            }
        }
    }
}

private const val LYRICS_FILE_NAME = "lyrics.png"

private enum class ShareBackground(@param:StringRes val label: Int, val source: CanvasSource?) {
    GRADIENT(R.string.lyrics_share_gradient, null),
    APPLE(R.string.lyrics_share_apple_canvas, CanvasSource.APPLE),
    SPOTIFY(R.string.lyrics_share_spotify_canvas, CanvasSource.SPOTIFY),
    OTHER(R.string.lyrics_share_canvas, CanvasSource.OTHER),
}

@Composable
private fun ExportSpinner() {
    Box(
        modifier = Modifier
            .size(52.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(Color.Black.copy(alpha = 0.35f)),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(26.dp),
            strokeWidth = 2.5.dp,
            color = Color.White.copy(alpha = 0.85f),
        )
    }
}

@Composable
private fun CardPreview(
    painter: LyricsCardPainter?,
    card: Bitmap,
    timeline: ShareTimeline?,
    modifier: Modifier,
) {
    val description = stringResource(R.string.your_lyrics_card)
    if (painter == null || timeline == null) {
        Image(bitmap = card.asImageBitmap(), contentDescription = description, modifier = modifier)
        return
    }
    var elapsedMs by remember(painter, timeline) { mutableLongStateOf(0L) }
    LaunchedEffect(painter, timeline) {
        val start = withFrameMillis { it }
        val length = (timeline.durationMs + PREVIEW_REST_MS).coerceAtLeast(1L)
        while (true) withFrameMillis { elapsedMs = (it - start) % length }
    }
    Canvas(modifier.semantics { contentDescription = description }) {
        val at = timeline.trackMsAt(elapsedMs * 1000)
        val scale = size.width / painter.width
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            native.save()
            native.scale(scale, scale)
            painter.drawOn(native, at)
            native.restore()
        }
    }
}

private const val DRAWER_SCREEN_SHARE = 0.92f
private const val PREVIEW_SCREEN_SHARE = 0.3f
private const val PREVIEW_REST_MS = 1_200L
private const val CLIP_SCRIM = 0.4f
private val PREVIEW_BLUR = 10.dp
private val PlainFill = Color.White.copy(alpha = 0.10f)
private const val LYRICS_FILE_PREFIX = "chordplay-lyrics"
