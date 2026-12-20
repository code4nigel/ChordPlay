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

import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.spotify.LocalPlaylist
import com.music.bitchord.download.DownloadedCollection

/**
 * Projected playlist card for Dedicated Offline Home, pairing an [OnDevicePlaylistEntry]
 * with its [LibraryItemBadge] (`DOWNLOADED` or `LOCAL`) and a ready-to-render [ShelfItem].
 */
data class OfflineHomePlaylistItem(
    val entry: OnDevicePlaylistEntry,
    val badge: LibraryItemBadge,
    val shelfItem: ShelfItem,
)

/**
 * Projected on-device album card for Dedicated Offline Home, pairing an [OnDeviceAlbumEntry]
 * with a ready-to-render [ShelfItem].
 */
data class OfflineHomeAlbumItem(
    val entry: OnDeviceAlbumEntry,
    val shelfItem: ShelfItem,
)

/**
 * Pure Kotlin state snapshot for Dedicated Offline Home.
 *
 * Assembled from merged on-device tracks, downloaded YouTube Music playlists/albums,
 * custom local playlists, cache browse visibility, and storage permission status with
 * zero Android or network dependencies.
 */
data class OfflineHomeSnapshot(
    val playlists: List<OfflineHomePlaylistItem> = emptyList(),
    val albums: List<OfflineHomeAlbumItem> = emptyList(),
    val songs: List<OnDeviceSongEntry> = emptyList(),
    val isCacheBrowseAvailable: Boolean = false,
    val hasStoragePermission: Boolean = true,
) {
    /** True when there are no playable on-device songs, playlists, or albums. */
    val isEmpty: Boolean
        get() = songs.isEmpty() && playlists.isEmpty() && albums.isEmpty()

    /** True when at least one on-device song exists to shuffle immediately. */
    val canShuffleAll: Boolean
        get() = songs.isNotEmpty()
}

/**
 * Builds an [OfflineHomeSnapshot] from deduplicated on-device entries, downloaded collections,
 * custom local playlists, cache-browse availability, and storage permission state.
 */
fun buildOfflineHomeSnapshot(
    onDeviceEntries: List<OnDeviceSongEntry>,
    downloadedCollections: List<DownloadedCollection>,
    localPlaylists: List<LocalPlaylist>,
    isCacheBrowseAvailable: Boolean,
    hasStoragePermission: Boolean,
): OfflineHomeSnapshot {
    val localPlaylistByBrowseId = localPlaylists.associateBy { it.browseId }
    val playlists = unifyOnDevicePlaylists(
        downloadedCollections = downloadedCollections,
        localPlaylists = localPlaylists,
        sourceFilter = OnDeviceSourceFilter.ALL,
    ).map { entry ->
        val badge = when (entry.source) {
            OnDevicePlaylistSource.DOWNLOADED -> LibraryItemBadge.DOWNLOADED
            OnDevicePlaylistSource.LOCAL -> LibraryItemBadge.LOCAL
        }
        val localPlaylist = localPlaylistByBrowseId[entry.browseId]
        val collageUrls = localPlaylist?.songs
            ?.mapNotNull { it.thumbnailUrl?.takeIf { u -> u.isNotBlank() } }
            ?.distinct()
            ?.take(4)
            .orEmpty()
        OfflineHomePlaylistItem(
            entry = entry,
            badge = badge,
            shelfItem = ShelfItem(
                title = entry.title,
                subtitle = entry.subtitle,
                thumbnailUrl = if (collageUrls.size >= 4) null else (entry.thumbnailUrl ?: collageUrls.firstOrNull()),
                videoId = null,
                browseId = entry.browseId,
                browseType = BrowseType.PLAYLIST,
                collageThumbnailUrls = collageUrls,
            ),
        )
    }

    val albums = buildOnDeviceAlbums(
        songs = onDeviceEntries.map { it.song },
        collections = downloadedCollections.filter { !it.playlist },
        sourceFilter = OnDeviceSourceFilter.ALL,
    ).map { entry ->
        val albumBrowseId = if (entry.asked) {
            "local:album:${entry.key.removePrefix("asked:")}"
        } else {
            "local:album:${entry.key}"
        }
        OfflineHomeAlbumItem(
            entry = entry,
            shelfItem = ShelfItem(
                title = entry.title,
                subtitle = entry.artist,
                thumbnailUrl = entry.thumbnailUrl,
                videoId = null,
                browseId = albumBrowseId,
                browseType = BrowseType.ALBUM,
            ),
        )
    }

    return OfflineHomeSnapshot(
        playlists = playlists,
        albums = albums,
        songs = onDeviceEntries,
        isCacheBrowseAvailable = isCacheBrowseAvailable,
        hasStoragePermission = hasStoragePermission,
    )
}
