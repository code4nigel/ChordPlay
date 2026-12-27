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
package com.music.bitchord.ui.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Downloading
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlaylistRemove
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.outlined.HeartBroken
import androidx.compose.material.icons.rounded.HeartBroken
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.data.CanvasAudioFixes
import com.music.bitchord.data.SongMetadataFixes
import com.music.bitchord.data.canvas.CanvasRepository
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.VideoQuality
import com.music.bitchord.data.webdav.WebDavUploads
import com.music.bitchord.download.DownloadState
import com.music.bitchord.download.Downloads
import com.music.bitchord.ui.components.thumbnailBorder
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.theme.ArtworkPalette
import com.music.bitchord.ui.theme.rememberArtworkPalette
import kotlinx.coroutines.launch

/**
 * Long-press & 3-dot floating menu for a track, styled in the modern iOS-like frosted popover layout.
 *
 * Structure:
 * - Quick Actions: 3-tile horizontal row with Like, Dislike, Share.
 * - Group 1: Version actions (Revert/Upgrade quality, Convert to video/audio, Video quality).
 * - Group 2: Playlist & Speed dial (Add to playlist, Pin to Your Space).
 * - Group 3: Offline & Cache (Download, Remove from cache, WebDAV upload).
 * - Group 4: Queue & Radio (Start radio, AI Mix, Play next, Add to queue).
 * - Group 5: Navigation (Open album with album name, Open artist with artist name).
 * - Group 6: Utilities (Song Info dialog, Sleep timer, Lyrics offset, Copy log).
 */
@Composable
fun SongActionsMenu(
    song: Song,
    signedIn: Boolean,
    likeStatus: LikeStatus,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onStartRadio: () -> Unit,
    onDownload: () -> Unit,
    onUploadToWebDav: (() -> Unit)? = null,
    onToggleLike: () -> Unit,
    onToggleDislike: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    modifier: Modifier = Modifier,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    onRemoveFromCache: (() -> Unit)? = null,
    onRemoveFromHistory: (() -> Unit)? = null,
    showSleepTimer: Boolean = false,
    onRollbackToOriginal: (() -> Unit)? = null,
    onUpgradeQuality: (() -> Unit)? = null,
    upgradeQualityInProgress: Boolean = false,
    onToggleAudioVersion: (() -> Unit)? = null,
    isAudioVersion: Boolean = false,
    audioVersionMissing: Boolean = false,
    versionSwitching: Boolean = false,
    onShare: (() -> Unit)? = null,
    onCopyLog: (() -> Unit)? = null,
    onLyricsOffset: (() -> Unit)? = null,
    onOpenAudioEffects: (() -> Unit)? = null,
    showSongFixes: Boolean = false,
    onDismissMenu: (() -> Unit)? = null,
    onOpenComments: (() -> Unit)? = null,
    onAutomixOverview: (() -> Unit)? = null,
    resolvingLinks: Boolean = false,
) {
    var showingSongInfo by remember(song.videoId) { mutableStateOf(false) }
    var pickingSleepTimer by remember { mutableStateOf(false) }
    var pickingVideoQuality by remember { mutableStateOf(false) }
    val currentVideoQuality by AppSettings.videoQuality.collectAsStateWithLifecycle()
    val mvQuality by com.music.bitchord.ui.player.PlayerPlatform.host.musicVideoQuality.collectAsStateWithLifecycle()
    val videoQualityText = com.music.bitchord.ui.player.videoQualitySummary(mvQuality, currentVideoQuality)

    if (showingSongInfo) {
        SongInfoDialog(song) { showingSongInfo = false }
    }

    if (pickingVideoQuality) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { pickingVideoQuality = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        ) {
            com.music.bitchord.ui.player.VideoQualitySheet(
                hazeState = null,
                onDismiss = { pickingVideoQuality = false },
                accentColor = MaterialTheme.colorScheme.primary,
            )
        }
    }

    val artworkPalette = rememberArtworkPalette(imageUrl = song.thumbnailUrl)
    val palette = if (artworkPalette.accent != Color.Unspecified && artworkPalette.background != Color.Unspecified) {
        artworkPalette
    } else {
        neutralMenuPalette()
    }
    val liked = likeStatus == LikeStatus.LIKE
    val disliked = likeStatus == LikeStatus.DISLIKE
    val isOffline = song.localUri != null

    val context = LocalContext.current
    val pinnedSpeedDial by AppSettings.pinnedSpeedDialItems.collectAsStateWithLifecycle()
    val isSpeedDialPinned = remember(pinnedSpeedDial, song.videoId) {
        AppSettings.isSpeedDialPinned(song.videoId)
    }

    val rows: @Composable ColumnScope.() -> Unit = {
        var drawnAny = false
        fun startsGroup(): Boolean = drawnAny.also { drawnAny = true }
        val canRate = isOffline || signedIn
        val shareAction = onShare?.takeIf { !isOffline }

        // Top Quick Actions bar: Like, Dislike, Share
        if (canRate || shareAction != null) {
            if (startsGroup()) IosMenuSeparator()
            IosMenuQuickActions {
                if (canRate) {
                    IosMenuQuickAction(
                        icon = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        label = stringResource(R.string.like),
                        tint = if (liked) palette.accent else null,
                        onClick = onToggleLike,
                    )
                }
                if (signedIn && !isOffline) {
                    IosMenuQuickAction(
                        icon = if (disliked) Icons.Rounded.HeartBroken else Icons.Outlined.HeartBroken,
                        label = stringResource(R.string.dislike),
                        tint = if (disliked) palette.accent else null,
                        onClick = onToggleDislike,
                    )
                }
                shareAction?.let {
                    IosMenuQuickAction(
                        icon = Icons.Rounded.IosShare,
                        label = stringResource(R.string.share),
                        onClick = it,
                    )
                }
            }
        }

        // Group 1: Version actions
        val hasVersionActions = onRollbackToOriginal != null || onUpgradeQuality != null || onToggleAudioVersion != null
        val showVideoQualityAction = !isAudioVersion || song.isVideo || song.isLive
        if (hasVersionActions || showVideoQualityAction) {
            if (startsGroup()) IosMenuSeparator()
            (onRollbackToOriginal ?: onUpgradeQuality)?.let {
                ActionRow(
                    icon = if (onRollbackToOriginal != null) Icons.AutoMirrored.Rounded.Undo else Icons.Rounded.HighQuality,
                    label = stringResource(
                        if (onRollbackToOriginal != null) R.string.revert_to_original else R.string.upgrade_quality,
                    ),
                    accent = palette.accent,
                    enabled = onRollbackToOriginal != null || !upgradeQualityInProgress,
                    onClick = it,
                )
            }
            onToggleAudioVersion?.let { toggleVersion ->
                val isVideoActive = !isAudioVersion && !audioVersionMissing
                val statusText = when {
                    audioVersionMissing && isAudioVersion -> stringResource(R.string.no_video_version)
                    audioVersionMissing -> stringResource(R.string.no_audio_version)
                    versionSwitching -> stringResource(R.string.switching_version)
                    isAudioVersion -> stringResource(R.string.convert_to_video)
                    else -> stringResource(R.string.convert_to_audio)
                }
                val switchEnabled = !audioVersionMissing && !versionSwitching
                ActionRow(
                    icon = if (isVideoActive) Icons.Rounded.Videocam else BitChordIcons.MusicNote,
                    label = stringResource(R.string.video_version),
                    description = statusText,
                    accent = palette.accent,
                    enabled = switchEnabled,
                    trailing = {
                        val switchScheme = MaterialTheme.colorScheme.copy(primary = palette.accent)
                        MaterialTheme(colorScheme = switchScheme) {
                            IosSwitch(
                                checked = isVideoActive,
                                enabled = switchEnabled,
                                onCheckedChange = { toggleVersion() },
                            )
                        }
                    },
                    onClick = toggleVersion,
                )
            }
            if (showVideoQualityAction) {
                ActionRow(
                    icon = Icons.Rounded.Tune,
                    label = "Video quality",
                    value = videoQualityText,
                    accent = palette.accent,
                    onClick = { pickingVideoQuality = true },
                )
            }
        }

        // Group 2: Playlist & Speed Dial
        if (canRate || onRemoveFromPlaylist != null) {
            if (startsGroup()) IosMenuSeparator()
            if (canRate) ActionRow(
                icon = BitChordIcons.PlaylistAdd,
                label = stringResource(R.string.add_to_playlist),
                accent = palette.accent,
                onClick = onAddToPlaylist,
            )
            onRemoveFromPlaylist?.let {
                ActionRow(
                    icon = Icons.Rounded.PlaylistRemove,
                    label = stringResource(R.string.remove_from_playlist),
                    accent = palette.accent,
                    onClick = it,
                )
            }
            if (canRate) ActionRow(
                icon = Icons.Rounded.PushPin,
                label = if (isSpeedDialPinned) stringResource(R.string.unpin_from_your_space) else stringResource(R.string.pin_to_your_space),
                value = if (isSpeedDialPinned) "Pinned" else null,
                accent = palette.accent,
                onClick = {
                    val nowPinned = AppSettings.togglePinSpeedDial(
                        ShelfItem(
                            title = song.title,
                            subtitle = song.artist,
                            thumbnailUrl = song.thumbnailUrl,
                            videoId = song.videoId,
                            browseId = null,
                            isVideo = song.isVideo || song.isLive,
                            isLive = song.isLive,
                            liveViewersText = song.liveViewersText,
                        ),
                    )
                    DialToasts.show(
                        context.getString(
                            if (nowPinned) R.string.toast_speed_dial_pinned else R.string.toast_speed_dial_unpinned,
                        ),
                        if (nowPinned) ToastGlyph.DONE else ToastGlyph.REMOVED,
                    )
                },
            )
            if (AppSettings.appDesignStyle.collectAsStateWithLifecycle().value == com.music.bitchord.data.settings.AppDesignStyle.CHORDPLAY) {
                val songShelfItem = remember(song) {
                    ShelfItem(
                        title = song.title,
                        subtitle = song.artist,
                        thumbnailUrl = song.thumbnailUrl,
                        videoId = song.videoId,
                        browseId = null,
                        isVideo = song.isVideo || song.isLive,
                        isLive = song.isLive,
                        liveViewersText = song.liveViewersText,
                    )
                }
                val globalShowLabels by AppSettings.speedDialShowLabels.collectAsStateWithLifecycle()
                val labelOverrides by AppSettings.speedDialLabelOverrides.collectAsStateWithLifecycle()
                val tileId = song.videoId ?: song.title.trim()
                val isTileLabelShown = globalShowLabels != (tileId in labelOverrides)
                if (isSpeedDialPinned) {
                    ActionRow(
                        icon = Icons.Rounded.Edit,
                        label = if (isTileLabelShown) stringResource(R.string.hide_tile_name) else stringResource(R.string.show_tile_name),
                        accent = palette.accent,
                        onClick = { AppSettings.toggleSpeedDialTileLabel(songShelfItem) },
                    )
                }
                ActionRow(
                    icon = Icons.Rounded.VisibilityOff,
                    label = stringResource(R.string.hide_from_your_space),
                    accent = palette.accent,
                    onClick = {
                        AppSettings.hideFromSpeedDial(songShelfItem)
                        DialToasts.show(context.getString(R.string.toast_speed_dial_hidden), ToastGlyph.REMOVED)
                    },
                )
            }
        }

        // Group 3: Downloads & Offline cache
        val showCacheGroup = !song.isLive || onRemoveFromCache != null || onRemoveFromHistory != null ||
            (onUploadToWebDav != null && isOffline)
        if (showCacheGroup) {
            if (startsGroup()) IosMenuSeparator()
            if (!song.isLive) DownloadRow(song, palette, isOffline, onDownload)
            onRemoveFromCache?.let {
                ActionRow(
                    icon = Icons.Rounded.DeleteOutline,
                    label = stringResource(R.string.remove_from_cache),
                    accent = palette.accent,
                    onClick = it,
                )
            }
            WebDavUploadRow(song, palette, isOffline, onUploadToWebDav)
            onRemoveFromHistory?.let {
                ActionRow(
                    icon = Icons.Rounded.DeleteOutline,
                    label = stringResource(R.string.remove_from_history),
                    accent = palette.accent,
                    onClick = it,
                )
            }
        }

        // Group 4: Queue & Radio
        if (startsGroup()) IosMenuSeparator()
        ActionRow(
            icon = Icons.Rounded.Radio,
            label = stringResource(R.string.start_radio),
            accent = palette.accent,
            onClick = onStartRadio,
        )
        onAutomixOverview?.let {
            ActionRow(
                icon = Icons.Rounded.Headphones,
                label = "AI Mix",
                value = "(beta)",
                accent = palette.accent,
                onClick = it,
            )
        }
        ActionRow(
            icon = BitChordIcons.PlayNext,
            label = stringResource(R.string.play_next),
            accent = palette.accent,
            onClick = onPlayNext,
        )
        ActionRow(
            icon = BitChordIcons.AddToQueue,
            label = stringResource(R.string.add_to_queue),
            accent = palette.accent,
            onClick = onAddToQueue,
        )

        // Group 5: Navigation with subtitle descriptions
        if (startsGroup()) IosMenuSeparator()
        when (val id = song.albumId) {
            null -> if (resolvingLinks) {
                LoadingActionRow(Icons.Rounded.Album, stringResource(R.string.open_album), palette)
            }
            else -> ActionRow(
                icon = Icons.Rounded.Album,
                label = stringResource(R.string.open_album),
                description = song.albumName,
                accent = palette.accent,
            ) { onOpenAlbum(id) }
        }
        when (val id = song.artistId) {
            null -> if (resolvingLinks) {
                LoadingActionRow(Icons.Rounded.Mic, stringResource(R.string.open_artist), palette)
            }
            else -> ActionRow(
                icon = Icons.Rounded.Mic,
                label = stringResource(R.string.open_artist),
                description = song.artist.takeIf { it.isNotBlank() },
                accent = palette.accent,
            ) { onOpenArtist(id) }
        }

        // Group 6: Utilities
        if (startsGroup()) IosMenuSeparator()
        if (!isOffline) {
            onOpenComments?.let {
                ActionRow(
                    icon = Icons.Rounded.ChatBubbleOutline,
                    label = stringResource(R.string.comments),
                    accent = palette.accent,
                    onClick = it,
                )
            }
        }
        ActionRow(
            icon = Icons.Rounded.Info,
            label = stringResource(R.string.song_info),
            accent = palette.accent,
        ) {
            showingSongInfo = true
        }
        if (showSleepTimer) {
            ActionRow(
                icon = Icons.Rounded.Bedtime,
                label = stringResource(R.string.sleep_timer),
                value = sleepTimerStatus(),
                accent = palette.accent,
            ) { pickingSleepTimer = true }
        }
        onOpenAudioEffects?.let {
            ActionRow(
                icon = Icons.Rounded.Tune,
                label = stringResource(R.string.audio_effects),
                accent = palette.accent,
                onClick = it,
            )
        }
        if (showSongFixes) {
            val canvasFixes by CanvasAudioFixes.state.collectAsStateWithLifecycle()
            val metadataFixes by SongMetadataFixes.fixes.collectAsStateWithLifecycle()
            val canFixDetails = remember(song.videoId, song.localUri) { SongMetadataFixes.canFix(song) }
            val hasDetailsFix = remember(metadataFixes, song.videoId, song.localUri) {
                SongMetadataFixes.fixOf(song) != null
            }
            val usingAlbumArt = song.videoId in canvasFixes.albumArtCanvas
            val artInk = CanvasAudioFixes.lyricInkOf(canvasFixes, song.videoId, overCanvas = false)
            val canvasInk = CanvasAudioFixes.lyricInkOf(canvasFixes, song.videoId, overCanvas = true)

            fun inkLabel(ink: CanvasAudioFixes.LyricInk?): Int = when (ink) {
                null -> R.string.lyrics_text_auto
                CanvasAudioFixes.LyricInk.LIGHT -> R.string.lyrics_text_light
                CanvasAudioFixes.LyricInk.DARK -> R.string.lyrics_text_dark
            }

            fun nextInk(ink: CanvasAudioFixes.LyricInk?): CanvasAudioFixes.LyricInk? = when (ink) {
                null -> CanvasAudioFixes.LyricInk.LIGHT
                CanvasAudioFixes.LyricInk.LIGHT -> CanvasAudioFixes.LyricInk.DARK
                CanvasAudioFixes.LyricInk.DARK -> null
            }

            if (startsGroup()) IosMenuSeparator()
            if (song.localUri == null && song.videoId.isNotBlank()) {
                ActionRow(
                    icon = Icons.Rounded.LibraryMusic,
                    label = stringResource(R.string.song_fix_find_song),
                    accent = palette.accent,
                    onClick = {
                        onDismissMenu?.invoke()
                        SongFixRequests.open(SongFixRequests.Kind.SONG, song)
                    },
                )
            }
            if (song.videoId.isNotBlank()) {
                ActionRow(
                    icon = Icons.Rounded.VideoLibrary,
                    label = stringResource(R.string.song_fix_find_video),
                    accent = palette.accent,
                    onClick = {
                        onDismissMenu?.invoke()
                        SongFixRequests.open(SongFixRequests.Kind.VIDEO, song)
                    },
                )
            }
            if (canFixDetails) {
                ActionRow(
                    icon = Icons.Rounded.EditNote,
                    label = stringResource(R.string.song_fix_find_details),
                    accent = palette.accent,
                    onClick = {
                        onDismissMenu?.invoke()
                        SongFixRequests.open(SongFixRequests.Kind.DETAILS, song)
                    },
                )
            }
            if (hasDetailsFix) {
                ActionRow(
                    icon = Icons.Rounded.Restore,
                    label = stringResource(R.string.song_fix_restore_details),
                    accent = palette.accent,
                    onClick = {
                        onDismissMenu?.invoke()
                        SongFixRequests.open(SongFixRequests.Kind.RESTORE_DETAILS, song)
                    },
                )
            }
            if (!song.albumName.isNullOrBlank() || usingAlbumArt) {
                val toggleAlbumArt = {
                    if (usingAlbumArt) {
                        CanvasAudioFixes.clearAlbumArt(song.videoId)
                        CanvasRepository.forget(song)
                    } else {
                        CanvasRepository.forget(song)
                        CanvasAudioFixes.useAlbumArt(song.videoId)
                        DialToasts.show(context.getString(R.string.song_fix_applied_album_art), ToastGlyph.DONE)
                    }
                    onDismissMenu?.invoke()
                    Unit
                }
                ActionRow(
                    icon = Icons.Rounded.AutoAwesome,
                    label = stringResource(R.string.song_fix_album_art),
                    accent = palette.accent,
                    trailing = {
                        val switchScheme = MaterialTheme.colorScheme.copy(primary = palette.accent)
                        MaterialTheme(colorScheme = switchScheme) {
                            IosSwitch(
                                checked = usingAlbumArt,
                                onCheckedChange = { toggleAlbumArt() },
                            )
                        }
                    },
                    onClick = toggleAlbumArt,
                )
            }
            if (canvasFixes.touches(song.videoId)) {
                ActionRow(
                    icon = Icons.Rounded.Restore,
                    label = stringResource(R.string.reset_to_default),
                    accent = palette.accent,
                    onClick = {
                        CanvasAudioFixes.reset(song.videoId)
                        CanvasRepository.forget(song)
                        onDismissMenu?.invoke()
                    },
                )
            }
            ActionRow(
                icon = Icons.Rounded.Image,
                label = stringResource(R.string.lyrics_text_over_art),
                value = stringResource(inkLabel(artInk)),
                accent = palette.accent,
                onClick = { CanvasAudioFixes.setLyricInk(song.videoId, overCanvas = false, nextInk(artInk)) },
            )
            ActionRow(
                icon = Icons.Rounded.Movie,
                label = stringResource(R.string.lyrics_text_over_canvas),
                value = stringResource(inkLabel(canvasInk)),
                accent = palette.accent,
                onClick = { CanvasAudioFixes.setLyricInk(song.videoId, overCanvas = true, nextInk(canvasInk)) },
            )
        }
        onLyricsOffset?.let {
            ActionRow(
                icon = Icons.Rounded.Tune,
                label = stringResource(R.string.lyrics_offset),
                accent = palette.accent,
                onClick = it,
            )
        }
        onCopyLog?.let {
            ActionRow(
                icon = Icons.Rounded.BugReport,
                label = stringResource(R.string.copy_log),
                accent = palette.accent,
                onClick = it,
            )
        }
    }

    CompositionLocalProvider(LocalActionRowStyle provides ActionRowStyle.Menu) {
        Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            if (pickingSleepTimer) {
                SleepTimerPicker(palette = palette, onBack = { pickingSleepTimer = false })
            } else {
                rows()
            }
        }
    }
}

@Composable
private fun neutralMenuPalette(): ArtworkPalette {
    val accent = MaterialTheme.colorScheme.primary
    val colors = iosMenuColors()
    return remember(accent, colors) {
        ArtworkPalette(
            background = colors.fill,
            wash = colors.fill,
            elevated = colors.fill,
            accent = accent,
            onBackground = colors.label,
            onBackgroundVariant = colors.secondaryLabel,
            divider = colors.separator,
        )
    }
}

@Composable
private fun DownloadRow(song: Song, palette: ArtworkPalette, isOffline: Boolean, onDownload: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val active by Downloads.active.collectAsStateWithLifecycle()
    val saved by Downloads.saved.collectAsStateWithLifecycle()

    val recorded = saved[song.videoId]
    val file by produceState(recorded?.let(Uri::parse), song.videoId, recorded) {
        value = Downloads.savedUri(context, song.videoId)
    }

    DisposableEffect(song.videoId) {
        onDispose { Downloads.dismissFailure(song.videoId) }
    }

    when (val state = active[song.videoId]) {
        is DownloadState.Queued -> ActionRow(
            icon = Icons.Rounded.Downloading,
            label = stringResource(R.string.queued),
            value = stringResource(R.string.cancel),
            accent = palette.accent,
        ) { Downloads.cancel(song.videoId) }

        is DownloadState.Running -> ActionRow(
            icon = Icons.Rounded.Downloading,
            label = stringResource(R.string.download_notification_title),
            value = if (state.fraction > 0f) "${(state.fraction * 100).toInt()}%" else null,
            tint = palette.accent,
            accent = palette.accent,
        ) { Downloads.cancel(song.videoId) }

        is DownloadState.Failed -> ActionRow(
            icon = Icons.Rounded.ErrorOutline,
            label = state.reason,
            value = stringResource(R.string.retry),
            tint = MaterialTheme.colorScheme.error,
            accent = MaterialTheme.colorScheme.error,
            onClick = onDownload,
        )

        null -> if (file != null) {
            ActionRow(
                icon = Icons.Rounded.DownloadDone,
                label = stringResource(R.string.saved_to_downloads),
                value = stringResource(R.string.delete),
                tint = palette.accent,
                accent = palette.accent,
            ) {
                scope.launch {
                    Downloads.delete(context, song.videoId)
                    DialToasts.show(context.getString(R.string.toast_download_removed), ToastGlyph.REMOVED)
                }
            }
        } else if (!isOffline) {
            ActionRow(
                icon = Icons.Rounded.Download,
                label = stringResource(R.string.download),
                accent = palette.accent,
                onClick = onDownload,
            )
        }
    }
}

@Composable
private fun WebDavUploadRow(
    song: Song,
    palette: ArtworkPalette,
    isOffline: Boolean,
    onUpload: (() -> Unit)?,
) {
    onUpload ?: return
    if (!isOffline || !WebDavUploads.isUploadable(song)) return
    val active by WebDavUploads.active.collectAsStateWithLifecycle()
    when (val state = active[song.videoId]) {
        is WebDavUploads.TrackState.Running -> ActionRow(
            icon = Icons.Rounded.FileUpload,
            label = stringResource(R.string.upload_to_webdav),
            value = "${(state.fraction * 100).toInt()}%",
            tint = palette.accent,
            accent = palette.accent,
            onClick = {},
        )
        is WebDavUploads.TrackState.Failed -> ActionRow(
            icon = Icons.Rounded.FileUpload,
            label = state.reason,
            value = stringResource(R.string.try_again),
            tint = MaterialTheme.colorScheme.error,
            accent = MaterialTheme.colorScheme.error,
            onClick = onUpload,
        )
        else -> ActionRow(
            icon = Icons.Rounded.FileUpload,
            label = stringResource(R.string.upload_to_webdav),
            accent = palette.accent,
            onClick = onUpload,
        )
    }
}

@Composable
internal fun ActionRow(
    icon: ImageVector,
    label: String,
    value: String? = null,
    tint: Color? = null,
    accent: Color = MaterialTheme.colorScheme.primary,
    enabled: Boolean = true,
    description: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    if (LocalActionRowStyle.current == ActionRowStyle.Menu) {
        IosMenuRow(
            label = label,
            icon = icon,
            onClick = onClick,
            description = description,
            value = value,
            iconTint = tint,
            valueColor = accent,
            enabled = enabled,
            trailing = trailing,
        )
        return
    }
    val foreground = MaterialTheme.colorScheme.onBackground
    val alpha = if (enabled) 1f else 0.4f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = (tint ?: foreground).copy(alpha = alpha),
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(18.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = foreground.copy(alpha = alpha),
            modifier = Modifier.weight(1f),
        )
        if (value != null) {
            Spacer(Modifier.width(12.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodyLarge,
                color = accent.copy(alpha = alpha),
                maxLines = 1,
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}

@Composable
private fun LoadingActionRow(icon: ImageVector, label: String, palette: ArtworkPalette) {
    IosMenuRow(label = label, icon = icon, onClick = null, enabled = false) {
        CircularProgressIndicator(
            color = palette.onBackgroundVariant,
            strokeWidth = 2.dp,
            modifier = Modifier.size(16.dp),
        )
    }
}
