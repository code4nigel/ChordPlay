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
package com.music.bitchord.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.isSameTrackAs
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.PlayingAccent
import com.music.bitchord.ui.components.ROW_DIVIDER_INSET
import com.music.bitchord.ui.components.ShelfRow
import com.music.bitchord.ui.components.SmoothCornerShape
import com.music.bitchord.ui.components.SongRow
import com.music.bitchord.ui.components.press3D
import com.music.bitchord.ui.components.rememberRemoteArtworkUrl
import com.music.bitchord.ui.components.thumbnailBorder
import com.music.bitchord.ui.icons.BitChordIcons

private val OFFLINE_HOME_TITLE_LIFT = 28.dp

/**
 * Dedicated Offline Home surface rendered in the Home tab whenever [AppSettings.offlineMode] is on.
 *
 * Surfaces only playable on-device content (quick actions, downloaded/local playlists, on-device
 * albums, and on-device songs) along with a compact Offline Mode banner and guided empty state.
 */
@Composable
fun OfflineHomeScreen(
    snapshot: OfflineHomeSnapshot,
    listState: LazyListState,
    currentSong: Song?,
    isPlaying: Boolean,
    contentPadding: PaddingValues,
    onGoOnline: () -> Unit,
    onOpenOnDeviceMusic: () -> Unit,
    onShuffleAll: () -> Unit,
    onOpenCachedSongs: () -> Unit,
    onPlaylistClick: (OfflineHomePlaylistItem) -> Unit,
    onPlaylistLongPress: (OfflineHomePlaylistItem) -> Unit,
    onAlbumClick: (OfflineHomeAlbumItem) -> Unit,
    onAlbumLongPress: (OfflineHomeAlbumItem) -> Unit,
    onSongClick: (List<Song>, Int) -> Unit,
    onSongLongPress: (Song) -> Unit,
    onSongSwipe: (Song) -> Unit,
    onSongSwipeRight: (Song) -> Unit,
    onSongSwipeLeft: (Song) -> Unit,
    onGrantStorageAccess: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val songs = remember(snapshot.songs) { snapshot.songs.map { it.song } }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = (contentPadding.calculateTopPadding() - OFFLINE_HOME_TITLE_LIFT).coerceAtLeast(0.dp),
            bottom = contentPadding.calculateBottomPadding() + 12.dp,
        ),
    ) {
        item(key = "offline_home_title") {
            Text(
                text = stringResource(R.string.offline_home),
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 8.dp),
            )
        }

        item(key = "offline_status_banner") {
            OfflineModeStatusBanner(
                onGoOnline = onGoOnline,
                modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 6.dp),
            )
        }

        if (snapshot.isEmpty) {
            item(key = "offline_empty_state") {
                OfflineHomeEmptyState(
                    hasStoragePermission = snapshot.hasStoragePermission,
                    isCacheBrowseAvailable = snapshot.isCacheBrowseAvailable,
                    onGrantStorageAccess = onGrantStorageAccess,
                    onTurnOffOfflineMode = onGoOnline,
                    onOpenCachedSongs = onOpenCachedSongs,
                    modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 12.dp),
                )
            }
            return@LazyColumn
        }

        item(key = "offline_quick_actions") {
            OfflineQuickActionsRow(
                canShuffleAll = snapshot.canShuffleAll,
                isCacheBrowseAvailable = snapshot.isCacheBrowseAvailable,
                enableTilt = !reduceAnimation,
                onOpenOnDeviceMusic = onOpenOnDeviceMusic,
                onShuffleAll = onShuffleAll,
                onOpenCachedSongs = onOpenCachedSongs,
                modifier = Modifier.padding(top = 8.dp, bottom = 14.dp),
            )
        }

        if (!snapshot.hasStoragePermission) {
            item(key = "offline_storage_prompt") {
                OfflineStoragePermissionPrompt(
                    onGrantClick = onGrantStorageAccess,
                    modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 6.dp),
                )
            }
        }

        if (snapshot.playlists.isNotEmpty()) {
            item(key = "offline_playlists_header") {
                OfflineSectionHeading(
                    title = stringResource(R.string.offline_playlists),
                )
            }
            item(key = "offline_playlists_shelf") {
                ShelfRow(
                    contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.padding(bottom = 22.dp),
                ) {
                    items(
                        items = snapshot.playlists,
                        key = { "${it.badge.name}:${it.entry.browseId}" },
                    ) { playlist ->
                        val fetchedArt = rememberRemoteArtworkUrl(playlist.entry.songs.firstOrNull())
                        val resolvedArt = playlist.shelfItem.thumbnailUrl ?: fetchedArt
                        val songCountLabel = pluralStringResource(
                            R.plurals.song_count_plural,
                            playlist.entry.songs.size,
                            playlist.entry.songs.size,
                        )
                        val cardItem = playlist.shelfItem.copy(
                            subtitle = playlist.shelfItem.subtitle.ifBlank { songCountLabel },
                            thumbnailUrl = resolvedArt,
                        )
                        ShelfCard(
                            item = cardItem,
                            badge = playlist.badge,
                            enableTilt = !reduceAnimation,
                            onClick = { onPlaylistClick(playlist) },
                            onLongPress = { onPlaylistLongPress(playlist) },
                            artwork = if (resolvedArt == null) {
                                {
                                    OfflineCollectionPlaceholderArtwork(
                                        icon = BitChordIcons.Playlist,
                                    )
                                }
                            } else {
                                null
                            },
                        )
                    }
                }
            }
        }

        if (snapshot.albums.isNotEmpty()) {
            item(key = "on_device_albums_header") {
                OfflineSectionHeading(
                    title = stringResource(R.string.on_device_albums),
                )
            }
            item(key = "on_device_albums_shelf") {
                ShelfRow(
                    contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.padding(bottom = 22.dp),
                ) {
                    items(
                        items = snapshot.albums,
                        key = { it.entry.key },
                    ) { album ->
                        val fetchedArt = rememberRemoteArtworkUrl(album.entry.songs.firstOrNull())
                        val resolvedArt = album.shelfItem.thumbnailUrl ?: fetchedArt
                        val songCountLabel = pluralStringResource(
                            R.plurals.song_count_plural,
                            album.entry.songs.size,
                            album.entry.songs.size,
                        )
                        val cardItem = album.shelfItem.copy(
                            subtitle = album.entry.artist.ifBlank { songCountLabel },
                            thumbnailUrl = resolvedArt,
                        )
                        ShelfCard(
                            item = cardItem,
                            enableTilt = !reduceAnimation,
                            onClick = { onAlbumClick(album) },
                            onLongPress = { onAlbumLongPress(album) },
                            artwork = if (resolvedArt == null) {
                                {
                                    OfflineCollectionPlaceholderArtwork(
                                        icon = Icons.Rounded.Album,
                                    )
                                }
                            } else {
                                null
                            },
                        )
                    }
                }
            }
        }

        if (songs.isNotEmpty()) {
            item(key = "on_device_songs_header") {
                OfflineSectionHeading(
                    title = stringResource(R.string.on_device_songs),
                    subtitle = pluralStringResource(R.plurals.song_count_plural, songs.size, songs.size),
                )
            }
            itemsIndexed(
                items = songs,
                key = { index, song -> "${primaryOnDeviceSelectionKey(song)}_$index" },
            ) { index, song ->
                SongRow(
                    song = song,
                    isCurrent = song.isSameTrackAs(currentSong),
                    isPlaying = song.isSameTrackAs(currentSong) && isPlaying,
                    searchPlayingStyle = true,
                    activeTint = PlayingAccent,
                    onClick = { onSongClick(songs, index) },
                    onLongPress = { onSongLongPress(song) },
                    onMore = { onSongLongPress(song) },
                    onSwipeRight = { onSongSwipeRight(song) },
                    onSwipeLeft = { onSongSwipeLeft(song) },
                    onSwipeToQueue = { onSongSwipe(song) },
                )
                if (index < songs.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = ROW_DIVIDER_INSET),
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                }
            }
        }
    }
}

@Composable
private fun OfflineModeStatusBanner(
    onGoOnline: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    listOf(
                        scheme.surfaceVariant.copy(alpha = 0.82f),
                        scheme.surfaceVariant.copy(alpha = 0.58f),
                    ),
                ),
            )
            .border(0.75.dp, scheme.outlineVariant.copy(alpha = 0.55f), shape)
            .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(scheme.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.CloudOff,
                contentDescription = null,
                tint = scheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.offline_mode_banner_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.offline_mode_banner_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .defaultMinSize(minHeight = 48.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onGoOnline)
                .padding(horizontal = 4.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(scheme.primary)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Wifi,
                    contentDescription = null,
                    tint = scheme.onPrimary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.go_online),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onPrimary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun OfflineQuickActionsRow(
    canShuffleAll: Boolean,
    isCacheBrowseAvailable: Boolean,
    enableTilt: Boolean,
    onOpenOnDeviceMusic: () -> Unit,
    onShuffleAll: () -> Unit,
    onOpenCachedSongs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PAGE_GUTTER),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OfflineQuickActionTile(
            icon = Icons.Rounded.LibraryMusic,
            label = stringResource(R.string.on_device_music),
            enabled = true,
            enableTilt = enableTilt,
            onClick = onOpenOnDeviceMusic,
            modifier = Modifier.weight(1f),
        )
        OfflineQuickActionTile(
            icon = Icons.Rounded.Shuffle,
            label = stringResource(R.string.shuffle_all),
            enabled = canShuffleAll,
            enableTilt = enableTilt,
            onClick = onShuffleAll,
            modifier = Modifier.weight(1f),
        )
        if (isCacheBrowseAvailable) {
            OfflineQuickActionTile(
                icon = Icons.Rounded.Storage,
                label = stringResource(R.string.cached_songs),
                enabled = true,
                enableTilt = enableTilt,
                onClick = onOpenCachedSongs,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun OfflineQuickActionTile(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    enableTilt: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 76.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .press3D(enabled = enableTilt && enabled)
            .clip(shape)
            .background(scheme.surfaceVariant.copy(alpha = 0.65f))
            .border(0.75.dp, scheme.outlineVariant.copy(alpha = 0.45f), shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = scheme.primary,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun OfflineStoragePermissionPrompt(
    onGrantClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Folder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = stringResource(R.string.on_device_storage_permission_prompt),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onGrantClick,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.grant_access),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun OfflineHomeEmptyState(
    hasStoragePermission: Boolean,
    isCacheBrowseAvailable: Boolean,
    onGrantStorageAccess: () -> Unit,
    onTurnOffOfflineMode: () -> Unit,
    onOpenCachedSongs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(scheme.surfaceVariant.copy(alpha = 0.55f))
            .border(0.75.dp, scheme.outlineVariant.copy(alpha = 0.5f), shape)
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(scheme.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.LibraryMusic,
                contentDescription = null,
                tint = scheme.primary,
                modifier = Modifier.size(28.dp),
            )
        }
        Text(
            text = stringResource(R.string.no_on_device_music),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = scheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.offline_home_empty_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        if (!hasStoragePermission) {
            Button(
                onClick = onGrantStorageAccess,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp),
                shape = CircleShape,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Folder,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(text = stringResource(R.string.grant_storage_access))
            }
        }
        OutlinedButton(
            onClick = onTurnOffOfflineMode,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp),
            shape = CircleShape,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = scheme.onSurface),
        ) {
            Icon(
                imageVector = Icons.Rounded.Wifi,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(text = stringResource(R.string.turn_off_offline_mode))
        }
        if (isCacheBrowseAvailable) {
            TextButton(
                onClick = onOpenCachedSongs,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Storage,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(text = stringResource(R.string.cached_songs))
            }
        }
    }
}

@Composable
private fun OfflineSectionHeading(
    title: String,
    subtitle: String = "",
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PAGE_GUTTER, vertical = 10.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (subtitle.isNotBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun OfflineCollectionPlaceholderArtwork(
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    val cardShape = SmoothCornerShape(16.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(cardShape)
            .thumbnailBorder(cardShape)
            .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(40.dp),
        )
    }
}
