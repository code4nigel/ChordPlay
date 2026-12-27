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
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.settings.ArtistSort
import com.music.bitchord.data.settings.LibrarySort
import com.music.bitchord.data.stats.ActivityStatsSnapshot

private const val LOCAL_PLAYLIST_BROWSE_PREFIX = "local:playlist:"
private const val LOCAL_ALBUM_BROWSE_PREFIX = "local:album:"
private const val LOCAL_CUSTOM_PLAYLIST_ID_PREFIX = "sp_local_"
private const val SPOTIFY_PLAYLIST_BROWSE_PREFIX = "spotify:playlist:"

private val OFFLINE_DEVICE_LINK_IDS = setOf(
    "local:on_device",
    "local:downloads",
    "local:all",
    "local:cache",
)

/** Source filter pills available under Library -> Playlists. */
enum class PlaylistSourceFilter(val label: String) {
    ALL("All"),
    ON_DEVICE("On-Device"),
    LOCAL("Local"),
    YOUTUBE("YouTube"),
    SPOTIFY("Spotify"),
}

/** Visual provenance/availability badge rendered on Library cards and list rows. */
enum class LibraryItemBadge {
    DOWNLOADED,
    LOCAL,
    ONLINE_ONLY,
}

/** Availability and badge metadata for a projected Library entry. */
data class LibraryItemMetadata(
    val badge: LibraryItemBadge?,
    val isOfflinePlayable: Boolean,
    val isDimmed: Boolean,
)

/** A Library item paired with its resolved provenance/offline metadata. */
data class ProjectedLibraryItem(
    val item: ShelfItem,
    val metadata: LibraryItemMetadata,
)

/** Result of projecting Library's All view into quick links and recent/library items. */
data class LibraryAllProjection(
    val quickItems: List<ProjectedLibraryItem>,
    val recentItems: List<ProjectedLibraryItem>,
)

/** Offline detail resolution path eligible to serve tracks immediately with zero network call. */
enum class OfflineDetailSource {
    LOCAL_PLAYLIST,
    DOWNLOADED_RECORD,
    DOWNLOADED_COPY,
    ON_DEVICE_HUB,
    CACHE_FOLDER,
    NONE,
}

/**
 * Determines whether opening [browseId] can resolve immediately from on-device storage without
 * issuing a network request.
 */
fun resolveOfflineDetailEligibility(
    browseId: String,
    isOffline: Boolean,
    hasLocalPlaylist: Boolean,
    hasDownloadedRecord: Boolean,
    hasDownloadedCopy: Boolean,
): OfflineDetailSource = when {
    hasLocalPlaylist -> OfflineDetailSource.LOCAL_PLAYLIST
    hasDownloadedRecord -> OfflineDetailSource.DOWNLOADED_RECORD
    browseId == "local:on_device" || browseId == "local:downloads" || browseId == "local:all" ->
        OfflineDetailSource.ON_DEVICE_HUB
    browseId == "local:cache" -> OfflineDetailSource.CACHE_FOLDER
    isOffline && hasDownloadedCopy -> OfflineDetailSource.DOWNLOADED_COPY
    else -> OfflineDetailSource.NONE
}

/**
 * Returns `true` when [openDetail] should avoid issuing any YouTube/remote network request for
 * [browseId], either because an on-device source answers it directly or because the app is offline.
 */
fun shouldSkipNetworkForDetail(
    browseId: String,
    isOffline: Boolean,
    hasLocalPlaylist: Boolean,
    hasDownloadedRecord: Boolean,
    hasDownloadedCopy: Boolean,
): Boolean = isOffline || resolveOfflineDetailEligibility(
    browseId = browseId,
    isOffline = isOffline,
    hasLocalPlaylist = hasLocalPlaylist,
    hasDownloadedRecord = hasDownloadedRecord,
    hasDownloadedCopy = hasDownloadedCopy,
) != OfflineDetailSource.NONE

/**
 * Normalizes a collection [browseId] so downloaded YouTube Music playlists/albums (`local:playlist:VLPL...`,
 * `local:album:MPRE...`) and their online counterparts (`VLPL...`, `PL...`, `MPRE...`) collapse to the same key,
 * while custom local playlists (`local:playlist:sp_local_...` / [localPlaylistIds]) remain distinct.
 */
fun normalizeCollectionBrowseId(
    browseId: String?,
    localPlaylistIds: Set<String> = emptySet(),
): String? {
    val raw = browseId?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    if (isExplicitLocalPlaylistId(raw, localPlaylistIds)) {
        return LOCAL_PLAYLIST_BROWSE_PREFIX + raw.removePrefix(LOCAL_PLAYLIST_BROWSE_PREFIX)
    }
    if (raw in OFFLINE_DEVICE_LINK_IDS ||
        raw.startsWith(SPOTIFY_PLAYLIST_BROWSE_PREFIX) ||
        raw.startsWith("app:") ||
        raw.startsWith("webdav:") ||
        raw.startsWith("smb:")
    ) {
        return raw
    }
    val stripped = raw
        .removePrefix(LOCAL_PLAYLIST_BROWSE_PREFIX)
        .removePrefix(LOCAL_ALBUM_BROWSE_PREFIX)
        .removePrefix("VL")
    return stripped.ifBlank { raw }
}

/** Returns whether [item] represents a custom on-device local playlist (not a downloaded YTM playlist). */
fun isLocalPlaylistItem(
    item: ShelfItem,
    localPlaylistIds: Set<String> = emptySet(),
    normalizedDownloadedIds: Set<String> = emptySet(),
): Boolean {
    val id = item.browseId?.trim()?.takeIf { it.isNotEmpty() } ?: return false
    if (isExplicitLocalPlaylistId(id, localPlaylistIds)) return true
    if (!id.startsWith(LOCAL_PLAYLIST_BROWSE_PREFIX)) return false
    val norm = normalizeCollectionBrowseId(id, localPlaylistIds)
    if (norm != null && norm in normalizedDownloadedIds) return false
    val bare = id.removePrefix(LOCAL_PLAYLIST_BROWSE_PREFIX)
    return !looksLikeYtmCollectionId(bare)
}

/** Returns whether [item] from `deviceItems` is a playlist rather than an album. */
fun isDevicePlaylistItem(
    item: ShelfItem,
    localPlaylistIds: Set<String> = emptySet(),
): Boolean {
    if (item.browseType == BrowseType.PLAYLIST) return true
    if (item.browseType == BrowseType.ALBUM || item.browseType == BrowseType.ARTIST) return false
    val id = item.browseId?.trim()
    if (!id.isNullOrEmpty()) {
        if (id.startsWith(LOCAL_PLAYLIST_BROWSE_PREFIX)) return true
        if (id.startsWith(LOCAL_ALBUM_BROWSE_PREFIX)) return false
        if (isExplicitLocalPlaylistId(id, localPlaylistIds)) return true
    }
    return item.subtitle.contains("playlist", ignoreCase = true)
}

/** Classifies a single [item] into its provenance badge, offline playability, and dimming state. */
fun classifyLibraryItem(
    item: ShelfItem,
    isOffline: Boolean,
    downloadedCollectionIds: Set<String> = emptySet(),
    localPlaylistIds: Set<String> = emptySet(),
    deviceItems: List<ShelfItem> = emptyList(),
): LibraryItemMetadata {
    val normalizedDownloadedIds = buildNormalizedDownloadedIdSet(
        downloadedCollectionIds = downloadedCollectionIds,
        deviceItems = deviceItems + item,
        localPlaylistIds = localPlaylistIds,
    )
    return classifyLibraryItemInternal(
        item = item,
        isOffline = isOffline,
        normalizedDownloadedIds = normalizedDownloadedIds,
        localPlaylistIds = localPlaylistIds,
    )
}

/**
 * Deduplicates [deviceItems] and [remoteItems] by normalized collection ID, collapsing downloaded
 * YouTube Music playlists and albums with their online counterparts into a single entry.
 */
fun deduplicateWithDeviceItems(
    deviceItems: List<ShelfItem>,
    remoteItems: List<ShelfItem>,
    localPlaylistIds: Set<String> = emptySet(),
): List<ShelfItem> {
    val deviceByKey = LinkedHashMap<String, ShelfItem>()
    for (device in deviceItems) {
        val key = dedupKeyFor(device, localPlaylistIds)
        deviceByKey.putIfAbsent(key, device)
    }

    val mergedRemote = ArrayList<ShelfItem>(remoteItems.size)
    val seenKeys = HashSet<String>()

    for (remote in remoteItems) {
        val key = dedupKeyFor(remote, localPlaylistIds)
        if (!seenKeys.add(key)) continue
        val matchingDevice = deviceByKey.remove(key)
        mergedRemote += if (matchingDevice != null) {
            mergeRemoteWithDevice(remote, matchingDevice)
        } else {
            remote
        }
    }

    val remainingDevice = deviceByKey.values.filter { seenKeys.add(dedupKeyFor(it, localPlaylistIds)) }
    return remainingDevice + mergedRemote
}

/** Normalizes an artist display name into a stable case-insensitive stats lookup key. */
fun normalizeArtistActivityKey(name: String?): String? =
    name?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }

/**
 * Projects Library's `Artists` tab using dedicated [ArtistSort] options backed by
 * [ActivityStatsSnapshot.artists] (play count, distinct songs listened, and last played time).
 */
fun projectLibraryArtists(
    items: List<ShelfItem>,
    isOffline: Boolean = false,
    downloadedCollectionIds: Set<String> = emptySet(),
    localPlaylistIds: Set<String> = emptySet(),
    searchQuery: String = "",
    artistSort: ArtistSort = ArtistSort.DEFAULT,
    deviceItemsForInference: List<ShelfItem> = items,
    activityStats: ActivityStatsSnapshot = ActivityStatsSnapshot(),
): List<ProjectedLibraryItem> {
    val normalizedDownloadedIds = buildNormalizedDownloadedIdSet(
        downloadedCollectionIds = downloadedCollectionIds,
        deviceItems = deviceItemsForInference,
        localPlaylistIds = localPlaylistIds,
    )
    val filtered = if (searchQuery.isBlank()) {
        items
    } else {
        val q = searchQuery.trim()
        items.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.subtitle.contains(q, ignoreCase = true)
        }
    }
    fun artistStatsFor(item: ShelfItem) =
        normalizeArtistActivityKey(item.title)?.let { activityStats.artists[it] }

    val sorted = when (artistSort) {
        ArtistSort.DEFAULT -> filtered
        ArtistSort.MOST_PLAYED -> filtered.sortedWith(
            compareByDescending<ShelfItem> { artistStatsFor(it)?.playCount ?: 0 }
                .thenByDescending { artistStatsFor(it)?.distinctSongCount ?: 0 }
                .thenByDescending { artistStatsFor(it)?.lastPlayedAt ?: 0L }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
        )
        ArtistSort.MOST_SONGS -> filtered.sortedWith(
            compareByDescending<ShelfItem> { artistStatsFor(it)?.distinctSongCount ?: 0 }
                .thenByDescending { artistStatsFor(it)?.playCount ?: 0 }
                .thenByDescending { artistStatsFor(it)?.lastPlayedAt ?: 0L }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
        )
        ArtistSort.RECENTLY_PLAYED -> filtered.sortedWith(
            compareByDescending<ShelfItem> { artistStatsFor(it)?.lastPlayedAt ?: 0L }
                .thenByDescending { artistStatsFor(it)?.playCount ?: 0 }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
        )
        ArtistSort.TITLE_ASC -> filtered.sortedWith(
            compareBy(String.CASE_INSENSITIVE_ORDER) { it.title },
        )
        ArtistSort.TITLE_DESC -> filtered.sortedWith(
            compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.title },
        )
    }

    val projected = sorted.map { item ->
        ProjectedLibraryItem(
            item = item,
            metadata = classifyLibraryItemInternal(
                item = item,
                isOffline = isOffline,
                normalizedDownloadedIds = normalizedDownloadedIds,
                localPlaylistIds = localPlaylistIds,
            ),
        )
    }
    return if (isOffline) {
        projected.sortedByDescending { it.metadata.isOfflinePlayable }
    } else {
        projected
    }
}

/** Projects a flat list of Library items with search, sort, pinned order, badges, and offline prioritization. */
fun projectLibraryItems(
    items: List<ShelfItem>,
    isOffline: Boolean = false,
    downloadedCollectionIds: Set<String> = emptySet(),
    localPlaylistIds: Set<String> = emptySet(),
    searchQuery: String = "",
    librarySort: LibrarySort = LibrarySort.DEFAULT,
    pinnedPlaylists: Set<String> = emptySet(),
    deviceItemsForInference: List<ShelfItem> = items,
    activityStats: ActivityStatsSnapshot = ActivityStatsSnapshot(),
): List<ProjectedLibraryItem> {
    val normalizedDownloadedIds = buildNormalizedDownloadedIdSet(
        downloadedCollectionIds = downloadedCollectionIds,
        deviceItems = deviceItemsForInference,
        localPlaylistIds = localPlaylistIds,
    )
    val filteredAndSorted = items.applyLibraryFilterAndSort(
        query = searchQuery,
        sort = librarySort,
        pinned = pinnedPlaylists,
        localPlaylistIds = localPlaylistIds,
        activityStats = activityStats,
    )
    val projected = filteredAndSorted.map { item ->
        ProjectedLibraryItem(
            item = item,
            metadata = classifyLibraryItemInternal(
                item = item,
                isOffline = isOffline,
                normalizedDownloadedIds = normalizedDownloadedIds,
                localPlaylistIds = localPlaylistIds,
            ),
        )
    }
    return if (isOffline) {
        projected.sortedByDescending { it.metadata.isOfflinePlayable }
    } else {
        projected
    }
}

/**
 * Projects Library's `All` tab when signed in, surfacing local and downloaded playlists/albums
 * alongside deduplicated online shelves, prioritizing offline-playable items in Offline Mode.
 */
fun projectLibraryAllItems(
    quickItems: List<ShelfItem>,
    shelves: List<HomeShelf>,
    deviceItems: List<ShelfItem>,
    playlistsShelfTitle: String,
    isOffline: Boolean = false,
    downloadedCollectionIds: Set<String> = emptySet(),
    localPlaylistIds: Set<String> = emptySet(),
    searchQuery: String = "",
    librarySort: LibrarySort = LibrarySort.DEFAULT,
    pinnedPlaylists: Set<String> = emptySet(),
    activityStats: ActivityStatsSnapshot = ActivityStatsSnapshot(),
): LibraryAllProjection {
    val normalizedDownloadedIds = buildNormalizedDownloadedIdSet(
        downloadedCollectionIds = downloadedCollectionIds,
        deviceItems = deviceItems + quickItems,
        localPlaylistIds = localPlaylistIds,
    )
    val query = searchQuery.trim()
    val filteredQuick = if (query.isEmpty()) {
        quickItems
    } else {
        quickItems.filter { it.title.contains(query, ignoreCase = true) }
    }
    val projectedQuick = filteredQuick.map { item ->
        ProjectedLibraryItem(
            item = item,
            metadata = classifyLibraryItemInternal(
                item = item,
                isOffline = isOffline,
                normalizedDownloadedIds = normalizedDownloadedIds,
                localPlaylistIds = localPlaylistIds,
            ),
        )
    }.let { list ->
        if (isOffline) list.sortedByDescending { it.metadata.isOfflinePlayable } else list
    }

    val quickKeys = quickItems.mapNotNullTo(mutableSetOf("VLLM", "LM")) { it.browseId }
    val remoteRecent = shelves.flatMap { shelf ->
        val ordered = if (librarySort == LibrarySort.DATE_OLDEST) shelf.items.asReversed() else shelf.items
        if (shelf.title == playlistsShelfTitle || shelf.title.equals("Playlists", ignoreCase = true)) {
            ordered.pinnedFirstItems(pinnedPlaylists)
        } else {
            ordered
        }
    }.filter { item ->
        item.browseId !in quickKeys &&
            !item.title.equals("Liked Music", ignoreCase = true) &&
            !item.title.equals("Liked Songs", ignoreCase = true)
    }

    val eligibleDevice = deviceItems.filter { item ->
        item.browseId !in quickKeys &&
            !item.title.equals("Liked Music", ignoreCase = true) &&
            !item.title.equals("Liked Songs", ignoreCase = true)
    }

    val deduplicated = deduplicateWithDeviceItems(
        deviceItems = eligibleDevice,
        remoteItems = remoteRecent,
        localPlaylistIds = localPlaylistIds,
    )

    val projectedRecent = projectLibraryItems(
        items = deduplicated,
        isOffline = isOffline,
        downloadedCollectionIds = downloadedCollectionIds,
        localPlaylistIds = localPlaylistIds,
        searchQuery = searchQuery,
        librarySort = librarySort,
        pinnedPlaylists = pinnedPlaylists,
        deviceItemsForInference = deviceItems,
        activityStats = activityStats,
    )

    return LibraryAllProjection(
        quickItems = projectedQuick,
        recentItems = projectedRecent,
    )
}

/**
 * Projects Library's `Playlists` tab across `All | On-Device | Local | YouTube | Spotify`,
 * deduplicating downloaded YouTube Music playlists with their online counterparts, keeping
 * custom local playlists out of `YouTube`, and prioritizing offline-playable playlists offline.
 */
fun projectLibraryPlaylists(
    devicePlaylists: List<ShelfItem>,
    remotePlaylists: List<ShelfItem>,
    spotifyPlaylists: List<ShelfItem>,
    spotifyConnected: Boolean,
    sourceFilter: PlaylistSourceFilter,
    isOffline: Boolean = false,
    downloadedCollectionIds: Set<String> = emptySet(),
    localPlaylistIds: Set<String> = emptySet(),
    searchQuery: String = "",
    librarySort: LibrarySort = LibrarySort.DEFAULT,
    pinnedPlaylists: Set<String> = emptySet(),
    activityStats: ActivityStatsSnapshot = ActivityStatsSnapshot(),
): List<ProjectedLibraryItem> {
    val normalizedDownloadedIds = buildNormalizedDownloadedIdSet(
        downloadedCollectionIds = downloadedCollectionIds,
        deviceItems = devicePlaylists,
        localPlaylistIds = localPlaylistIds,
    )
    val unifiedYtAndLocal = deduplicateWithDeviceItems(
        deviceItems = devicePlaylists,
        remoteItems = remotePlaylists,
        localPlaylistIds = localPlaylistIds,
    )

    val candidateItems = when (sourceFilter) {
        PlaylistSourceFilter.SPOTIFY -> spotifyPlaylists
        PlaylistSourceFilter.LOCAL -> unifiedYtAndLocal.filter { item ->
            classifyLibraryItemInternal(
                item = item,
                isOffline = isOffline,
                normalizedDownloadedIds = normalizedDownloadedIds,
                localPlaylistIds = localPlaylistIds,
            ).badge == LibraryItemBadge.LOCAL
        }
        PlaylistSourceFilter.ON_DEVICE -> unifiedYtAndLocal.filter { item ->
            val badge = classifyLibraryItemInternal(
                item = item,
                isOffline = isOffline,
                normalizedDownloadedIds = normalizedDownloadedIds,
                localPlaylistIds = localPlaylistIds,
            ).badge
            badge == LibraryItemBadge.DOWNLOADED || badge == LibraryItemBadge.LOCAL
        }
        PlaylistSourceFilter.YOUTUBE -> unifiedYtAndLocal.filterNot { item ->
            isLocalPlaylistItem(item, localPlaylistIds, normalizedDownloadedIds)
        }
        PlaylistSourceFilter.ALL -> {
            if (!spotifyConnected) {
                unifiedYtAndLocal
            } else {
                deduplicateWithDeviceItems(
                    deviceItems = emptyList(),
                    remoteItems = unifiedYtAndLocal + spotifyPlaylists,
                    localPlaylistIds = localPlaylistIds,
                )
            }
        }
    }

    return projectLibraryItems(
        items = candidateItems,
        isOffline = isOffline,
        downloadedCollectionIds = downloadedCollectionIds,
        localPlaylistIds = localPlaylistIds,
        searchQuery = searchQuery,
        librarySort = librarySort,
        pinnedPlaylists = pinnedPlaylists,
        deviceItemsForInference = devicePlaylists,
        activityStats = activityStats,
    )
}

/**
 * Projects Library's `Albums` tab, deduplicating downloaded albums with their saved online
 * counterparts and prioritizing offline-playable albums when offline.
 */
fun projectLibraryAlbums(
    deviceAlbums: List<ShelfItem>,
    remoteAlbums: List<ShelfItem>,
    isOffline: Boolean = false,
    downloadedCollectionIds: Set<String> = emptySet(),
    localPlaylistIds: Set<String> = emptySet(),
    searchQuery: String = "",
    librarySort: LibrarySort = LibrarySort.DEFAULT,
    pinnedPlaylists: Set<String> = emptySet(),
    activityStats: ActivityStatsSnapshot = ActivityStatsSnapshot(),
): List<ProjectedLibraryItem> {
    val deduplicated = deduplicateWithDeviceItems(
        deviceItems = deviceAlbums,
        remoteItems = remoteAlbums,
        localPlaylistIds = localPlaylistIds,
    )
    return projectLibraryItems(
        items = deduplicated,
        isOffline = isOffline,
        downloadedCollectionIds = downloadedCollectionIds,
        localPlaylistIds = localPlaylistIds,
        searchQuery = searchQuery,
        librarySort = librarySort,
        pinnedPlaylists = pinnedPlaylists,
        deviceItemsForInference = deviceAlbums,
        activityStats = activityStats,
    )
}

private fun classifyLibraryItemInternal(
    item: ShelfItem,
    isOffline: Boolean,
    normalizedDownloadedIds: Set<String>,
    localPlaylistIds: Set<String>,
): LibraryItemMetadata {
    val id = item.browseId?.trim()
    if (id != null && id in OFFLINE_DEVICE_LINK_IDS) {
        return LibraryItemMetadata(
            badge = null,
            isOfflinePlayable = true,
            isDimmed = false,
        )
    }

    val normId = normalizeCollectionBrowseId(id, localPlaylistIds)
    if (normId != null && normId in normalizedDownloadedIds) {
        return LibraryItemMetadata(
            badge = LibraryItemBadge.DOWNLOADED,
            isOfflinePlayable = true,
            isDimmed = false,
        )
    }

    if (isLocalPlaylistItem(item, localPlaylistIds, normalizedDownloadedIds) ||
        (id != null && id.startsWith(LOCAL_ALBUM_BROWSE_PREFIX))
    ) {
        return LibraryItemMetadata(
            badge = LibraryItemBadge.LOCAL,
            isOfflinePlayable = true,
            isDimmed = false,
        )
    }

    return LibraryItemMetadata(
        badge = if (isOffline) LibraryItemBadge.ONLINE_ONLY else null,
        isOfflinePlayable = false,
        isDimmed = isOffline,
    )
}

private fun buildNormalizedDownloadedIdSet(
    downloadedCollectionIds: Set<String>,
    deviceItems: List<ShelfItem>,
    localPlaylistIds: Set<String>,
): Set<String> {
    val out = HashSet<String>(downloadedCollectionIds.size + deviceItems.size)
    for (raw in downloadedCollectionIds) {
        normalizeCollectionBrowseId(raw, localPlaylistIds)?.let { out += it }
    }
    for (item in deviceItems) {
        val id = item.browseId?.trim() ?: continue
        if (isExplicitLocalPlaylistId(id, localPlaylistIds)) continue
        val bare = when {
            id.startsWith(LOCAL_PLAYLIST_BROWSE_PREFIX) -> id.removePrefix(LOCAL_PLAYLIST_BROWSE_PREFIX)
            id.startsWith(LOCAL_ALBUM_BROWSE_PREFIX) -> id.removePrefix(LOCAL_ALBUM_BROWSE_PREFIX)
            else -> continue
        }
        if (looksLikeYtmCollectionId(bare)) {
            normalizeCollectionBrowseId(bare, localPlaylistIds)?.let { out += it }
        }
    }
    return out
}

private fun isExplicitLocalPlaylistId(
    rawId: String,
    localPlaylistIds: Set<String>,
): Boolean {
    if (rawId.startsWith(LOCAL_PLAYLIST_BROWSE_PREFIX + LOCAL_CUSTOM_PLAYLIST_ID_PREFIX)) return true
    if (rawId.startsWith(LOCAL_CUSTOM_PLAYLIST_ID_PREFIX)) return true
    val bare = rawId.removePrefix(LOCAL_PLAYLIST_BROWSE_PREFIX)
    return rawId in localPlaylistIds || bare in localPlaylistIds
}

private fun looksLikeYtmCollectionId(bareId: String): Boolean =
    bareId.startsWith("VL") ||
        bareId.startsWith("PL") ||
        bareId.startsWith("OLAK") ||
        bareId.startsWith("RD") ||
        bareId.startsWith("MPRE") ||
        bareId == "LM" ||
        bareId == "SE"

private fun dedupKeyFor(item: ShelfItem, localPlaylistIds: Set<String>): String =
    normalizeCollectionBrowseId(item.browseId, localPlaylistIds) ?: "title:${item.title}"

private fun mergeRemoteWithDevice(remote: ShelfItem, device: ShelfItem): ShelfItem =
    remote.copy(
        title = remote.title.ifBlank { device.title },
        subtitle = remote.subtitle.ifBlank { device.subtitle },
        thumbnailUrl = remote.thumbnailUrl ?: device.thumbnailUrl,
        libraryAddedAt = remote.libraryAddedAt ?: device.libraryAddedAt,
        browseType = remote.browseType ?: device.browseType,
        collageThumbnailUrls = remote.collageThumbnailUrls.ifEmpty { device.collageThumbnailUrls },
    )

private fun List<ShelfItem>.pinnedFirstItems(pinned: Set<String>): List<ShelfItem> {
    if (pinned.isEmpty()) return this
    return sortedByDescending { it.browseId != null && it.browseId in pinned }
}

private fun List<ShelfItem>.applyLibraryFilterAndSort(
    query: String,
    sort: LibrarySort,
    pinned: Set<String>,
    localPlaylistIds: Set<String> = emptySet(),
    activityStats: ActivityStatsSnapshot = ActivityStatsSnapshot(),
): List<ShelfItem> {
    val filtered = if (query.isBlank()) {
        this
    } else {
        val q = query.trim()
        filter {
            it.title.contains(q, ignoreCase = true) ||
                it.subtitle.contains(q, ignoreCase = true)
        }
    }
    fun statsFor(item: ShelfItem) =
        normalizeCollectionBrowseId(item.browseId, localPlaylistIds)?.let { activityStats.collections[it] }
    val pinnedFirst = compareByDescending<ShelfItem> { it.browseId != null && it.browseId in pinned }
    return when (sort) {
        LibrarySort.DEFAULT -> {
            filtered.sortedWith(pinnedFirst)
        }
        LibrarySort.DATE_NEWEST -> {
            filtered.sortedWith(
                pinnedFirst
                    .thenBy { it.libraryAddedAt == null }
                    .thenByDescending { it.libraryAddedAt ?: Long.MIN_VALUE },
            )
        }
        LibrarySort.DATE_OLDEST -> {
            filtered.sortedWith(
                pinnedFirst
                    .thenBy { it.libraryAddedAt == null }
                    .thenBy { it.libraryAddedAt ?: Long.MAX_VALUE },
            )
        }
        LibrarySort.RECENTLY_PLAYED -> {
            filtered.sortedWith(
                pinnedFirst
                    .thenByDescending { statsFor(it)?.lastPlayedAt ?: 0L }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
            )
        }
        LibrarySort.MOST_PLAYED -> {
            filtered.sortedWith(
                pinnedFirst
                    .thenByDescending { statsFor(it)?.playCount ?: 0 }
                    .thenByDescending { statsFor(it)?.lastPlayedAt ?: 0L }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
            )
        }
        LibrarySort.RECENTLY_MODIFIED -> {
            filtered.sortedWith(
                pinnedFirst
                    .thenByDescending { maxOf(statsFor(it)?.modifiedAt ?: 0L, 0L) }
                    .thenByDescending { it.libraryAddedAt ?: 0L }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
            )
        }
        LibrarySort.TITLE_ASC -> {
            filtered.sortedWith(
                pinnedFirst.thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
            )
        }
        LibrarySort.TITLE_DESC -> {
            filtered.sortedWith(
                pinnedFirst.thenByDescending(String.CASE_INSENSITIVE_ORDER) { it.title },
            )
        }
    }
}
