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

import android.content.Intent
import android.graphics.Bitmap
import androidx.annotation.StringRes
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
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.canvas.CanvasRepository
import com.music.bitchord.data.canvas.CanvasSource
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.components.rememberRemoteArtworkUrl
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.replay.ShareAction
import com.music.bitchord.ui.replay.cacheForSharing
import com.music.bitchord.ui.replay.saveToGallery
import com.music.bitchord.ui.replay.sendIntent
import com.music.bitchord.ui.screens.SegmentedControl
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch

/**
 * Frosted share drawer for any track, pairing a BitChord-style Artwork Card preview (9:16 Story
 * or 4:5 Card with optional Canvas/gradient background and ChordPlay logo) with Save, Share Card,
 * and Share Link actions that attach the song URL + ChordPlay GitHub Releases link.
 */
@Composable
internal fun AndroidSongShareSheet(
    hazeState: HazeState,
    song: Song,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val artworkUrl = rememberRemoteArtworkUrl(song)

    var image by remember(song.videoId) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(song.videoId) { mutableStateOf(false) }
    var saved by remember(song.videoId) { mutableStateOf(false) }
    var saving by remember(song.videoId) { mutableStateOf(false) }
    var story by remember(song.videoId) { mutableStateOf(true) }
    val showLogo by AppSettings.lyricsCardLogo.collectAsStateWithLifecycle()

    var clips by remember(song.videoId) {
        mutableStateOf(
            CanvasRepository.cached(song)?.let { mapOf(it.source to it) }.orEmpty(),
        )
    }
    LaunchedEffect(song.videoId) {
        clips = clips + runCatching { CanvasRepository.shareClipsFor(song) }.getOrDefault(emptyMap())
    }
    var background by remember(song.videoId) { mutableStateOf(SongShareBackground.GRADIENT) }
    val clip = background.source?.let(clips::get)?.let { found ->
        if (story) found.copy(url = found.portraitUrl ?: found.url) else found
    }

    LaunchedEffect(song.videoId, artworkUrl, story, showLogo, clip != null) {
        image = null
        failed = false
        saved = false
        runCatching {
            renderSongShareCard(
                context = context,
                song = song,
                artworkUrl = artworkUrl,
                story = story,
                showLogo = showLogo,
                transparent = clip != null,
            )
        }.onSuccess { image = it }
            .onFailure { failed = true }
    }

    PlayerDrawer(
        hazeState = hazeState,
        title = stringResource(R.string.song_share_title),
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
                text = stringResource(R.string.song_share_description),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.7f),
                textAlign = TextAlign.Start,
                modifier = Modifier.fillMaxWidth().padding(start = 4.dp),
            )

            if (clips.isNotEmpty()) {
                val choices = SongShareBackground.entries.filter {
                    it != SongShareBackground.OTHER || CanvasSource.OTHER in clips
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
            val previewMod = Modifier
                .fillMaxWidth(0.92f)
                .wrapContentWidth()
                .height(previewH)
                .aspectRatio(ratio, matchHeightConstraintsFirst = true)
                .clip(RoundedCornerShape(18.dp))

            if (bitmap == null) {
                Box(
                    modifier = previewMod.background(Color.White.copy(alpha = 0.06f)),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(26.dp),
                        strokeWidth = 2.5.dp,
                        color = Color.White.copy(alpha = 0.75f),
                    )
                }
            } else if (clip != null) {
                Box(modifier = previewMod, contentAlignment = Alignment.Center) {
                    AndroidCanvasArtworkPlayer(
                        canvas = clip,
                        isPlaying = true,
                        modifier = Modifier.matchParentSize().blur(PREVIEW_BLUR),
                    )
                    Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = CLIP_SCRIM)))
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = stringResource(R.string.your_song_card),
                        modifier = Modifier.matchParentSize(),
                    )
                }
            } else {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = stringResource(R.string.your_song_card),
                    modifier = previewMod,
                )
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
                    enabled = image != null && !saving,
                    plainFill = PlainFill,
                    modifier = Modifier.weight(1f),
                    saved = saved,
                    savedLabel = stringResource(R.string.saved_bang),
                    busy = saving,
                    busyLabel = stringResource(R.string.lyrics_share_saving),
                    onClick = {
                        val drawn = image ?: return@ShareAction
                        haptics.play(Haptic.Tap)
                        saved = false
                        saving = true
                        scope.launch {
                            val exportBitmap = if (clip != null) {
                                runCatching {
                                    renderSongShareCard(
                                        context = context,
                                        song = song,
                                        artworkUrl = artworkUrl,
                                        story = story,
                                        showLogo = showLogo,
                                        transparent = false,
                                    )
                                }.getOrNull() ?: drawn
                            } else {
                                drawn
                            }
                            val done = try {
                                saveToGallery(context, exportBitmap, song.title, SONG_FILE_PREFIX)
                            } finally {
                                saving = false
                            }
                            if (!done) failed = true
                            saved = done
                        }
                    },
                )
                ShareAction(
                    label = stringResource(R.string.song_share_card_cta),
                    icon = Icons.Rounded.IosShare,
                    accent = true,
                    enabled = image != null && !saving,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val drawn = image ?: return@ShareAction
                        haptics.play(Haptic.Tap)
                        val caption = ChordPlayShareLinks.songCaption(song)
                        scope.launch {
                            val exportBitmap = if (clip != null) {
                                runCatching {
                                    renderSongShareCard(
                                        context = context,
                                        song = song,
                                        artworkUrl = artworkUrl,
                                        story = story,
                                        showLogo = showLogo,
                                        transparent = false,
                                    )
                                }.getOrNull() ?: drawn
                            } else {
                                drawn
                            }
                            val send = cacheForSharing(context, exportBitmap, SONG_FILE_NAME)
                                ?.let { sendIntent(it, text = caption) }
                            if (send == null) {
                                failed = true
                                saved = false
                            } else {
                                context.startActivity(Intent.createChooser(send, song.title))
                            }
                        }
                    },
                )
            }

            if (ChordPlayShareLinks.hasShareableTrackUrl(song)) {
                ShareAction(
                    label = stringResource(R.string.song_share_link_cta),
                    icon = Icons.Rounded.Link,
                    accent = false,
                    enabled = true,
                    plainFill = PlainFill,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        haptics.play(Haptic.Tap)
                        context.startActivity(
                            Intent.createChooser(
                                ChordPlayShareLinks.shareLinkIntent(song),
                                song.title,
                            ),
                        )
                    },
                )
            }
        }
    }
}

private enum class SongShareBackground(@param:StringRes val label: Int, val source: CanvasSource?) {
    GRADIENT(R.string.lyrics_share_gradient, null),
    APPLE(R.string.lyrics_share_apple_canvas, CanvasSource.APPLE),
    SPOTIFY(R.string.lyrics_share_spotify_canvas, CanvasSource.SPOTIFY),
    OTHER(R.string.lyrics_share_canvas, CanvasSource.OTHER),
}

private const val SONG_FILE_NAME = "song.png"
private const val SONG_FILE_PREFIX = "chordplay-song"
private const val DRAWER_SCREEN_SHARE = 0.92f
private const val PREVIEW_SCREEN_SHARE = 0.30f
private const val CLIP_SCRIM = 0.4f
private val PREVIEW_BLUR = 10.dp
private val PlainFill = Color.White.copy(alpha = 0.10f)
