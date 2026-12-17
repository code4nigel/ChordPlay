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

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.LocalMusicSort
import com.music.bitchord.data.spotify.LocalPlaylist
import com.music.bitchord.download.DownloadedCollection
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale

/** Source filter applied across the unified On-Device Music hub. */
enum class OnDeviceSourceFilter {
    ALL,
    DOWNLOADED,
    LOCAL,
}

/** Provenance badge kind for playlists surfaced inside On-Device Music. */
enum class OnDevicePlaylistSource {
    DOWNLOADED,
    LOCAL,
}

/**
 * A deduplicated on-device track with explicit download vs. external-local provenance.
 *
 * Tracks present in both ChordPlay downloads and MediaStore local scans collapse into one
 * entry with [isDownloaded] = `true` and [isLocal] = `false` so ChordPlay downloads retain
 * their download metadata and are not misclassified as external personal audio files.
 */
data class OnDeviceSongEntry(
    val song: Song,
    val isDownloaded: Boolean,
    val isLocal: Boolean,
) {
    /** Only tracks downloaded by ChordPlay can be removed via download delete. */
    val canDeleteDownload: Boolean get() = isDownloaded

    /** Only tracks downloaded by ChordPlay are eligible for hub batch WebDAV upload. */
    val canUploadToWebDav: Boolean get() = isDownloaded
}

/** Unified playlist row in On-Device Music (either a downloaded YTM playlist or a local playlist). */
data class OnDevicePlaylistEntry(
    val id: String,
    val browseId: String,
    val title: String,
    val subtitle: String,
    val thumbnailUrl: String?,
    val songs: List<Song>,
    val source: OnDevicePlaylistSource,
)

/** Unified album/collection row in On-Device Music. */
data class OnDeviceAlbumEntry(
    val key: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String?,
    val playlist: Boolean,
    val songs: List<Song>,
    val asked: Boolean,
)

/**
 * Merges ChordPlay [downloadedSongs] and MediaStore/SAF [localSongs], deduplicating identical
 * files by canonical URI or filesystem path while retaining downloaded track metadata.
 */
fun mergeOnDeviceSongs(
    downloadedSongs: List<Song>,
    localSongs: List<Song>,
): List<OnDeviceSongEntry> {
    val entries = mutableListOf<OnDeviceSongEntry>()
    val indexByCanonicalKey = HashMap<String, Int>()

    for (downloaded in downloadedSongs) {
        val keys = canonicalOnDeviceKeys(downloaded)
        val existingIndex = keys.firstNotNullOfOrNull { indexByCanonicalKey[it] }
        if (existingIndex != null) {
            for (key in keys) indexByCanonicalKey.putIfAbsent(key, existingIndex)
            continue
        }
        val index = entries.size
        entries += OnDeviceSongEntry(
            song = downloaded,
            isDownloaded = true,
            isLocal = false,
        )
        for (key in keys) indexByCanonicalKey[key] = index
    }

    for (local in localSongs) {
        val keys = canonicalOnDeviceKeys(local)
        val existingIndex = keys.firstNotNullOfOrNull { indexByCanonicalKey[it] }
        if (existingIndex != null) {
            val existing = entries[existingIndex]
            if (existing.isDownloaded) {
                entries[existingIndex] = existing.copy(
                    song = enrichDownloadedSongFromLocal(existing.song, local),
                )
            }
            for (key in keys) indexByCanonicalKey.putIfAbsent(key, existingIndex)
            continue
        }
        val index = entries.size
        entries += OnDeviceSongEntry(
            song = local,
            isDownloaded = false,
            isLocal = true,
        )
        for (key in keys) indexByCanonicalKey[key] = index
    }

    return entries
}

/** Filters merged on-device entries according to [sourceFilter]. */
fun filterOnDeviceSongs(
    entries: List<OnDeviceSongEntry>,
    sourceFilter: OnDeviceSourceFilter,
): List<OnDeviceSongEntry> = when (sourceFilter) {
    OnDeviceSourceFilter.ALL -> entries
    OnDeviceSourceFilter.DOWNLOADED -> entries.filter { it.isDownloaded }
    OnDeviceSourceFilter.LOCAL -> entries.filter { !it.isDownloaded && it.isLocal }
}

/**
 * Returns only the songs in [entries] whose selection key is in [selectedKeys] AND that are
 * ChordPlay downloads (`isDownloaded == true`). External personal audio files are never returned.
 */
fun filterEligibleDownloadSongs(
    entries: List<OnDeviceSongEntry>,
    selectedKeys: Set<String>,
): List<Song> {
    if (selectedKeys.isEmpty()) return emptyList()
    return entries.mapNotNull { entry ->
        if (!entry.isDownloaded) return@mapNotNull null
        val key = primaryOnDeviceSelectionKey(entry.song)
        if (key in selectedKeys || entry.song.videoId in selectedKeys) entry.song else null
    }
}

/**
 * Combines downloaded YouTube Music playlists and custom [LocalPlaylistStore] playlists into one
 * sorted list, filtered by [sourceFilter] and [searchQuery].
 */
fun unifyOnDevicePlaylists(
    downloadedCollections: List<DownloadedCollection>,
    localPlaylists: List<LocalPlaylist>,
    sourceFilter: OnDeviceSourceFilter,
    searchQuery: String = "",
): List<OnDevicePlaylistEntry> {
    val downloadedEntries = if (sourceFilter == OnDeviceSourceFilter.LOCAL) {
        emptyList()
    } else {
        downloadedCollections.filter { it.playlist }.map { collection ->
            OnDevicePlaylistEntry(
                id = collection.id,
                browseId = "local:playlist:${collection.id}",
                title = collection.title,
                subtitle = collection.subtitle.ifBlank {
                    collection.songs.firstOrNull()?.artist.orEmpty()
                },
                thumbnailUrl = collection.thumbnailUrl ?: collection.songs.firstNotNullOfOrNull { it.thumbnailUrl },
                songs = collection.songs,
                source = OnDevicePlaylistSource.DOWNLOADED,
            )
        }
    }

    val localEntries = if (sourceFilter == OnDeviceSourceFilter.DOWNLOADED) {
        emptyList()
    } else {
        localPlaylists.map { playlist ->
            OnDevicePlaylistEntry(
                id = playlist.id,
                browseId = playlist.browseId,
                title = playlist.title,
                subtitle = "",
                thumbnailUrl = playlist.songs.firstOrNull { !it.thumbnailUrl.isNullOrBlank() }?.thumbnailUrl,
                songs = playlist.songs,
                source = OnDevicePlaylistSource.LOCAL,
            )
        }
    }

    val query = searchQuery.trim()
    return (downloadedEntries + localEntries)
        .filter { entry ->
            query.isEmpty() ||
                entry.title.contains(query, ignoreCase = true) ||
                entry.subtitle.contains(query, ignoreCase = true)
        }
        .sortedWith(
            compareBy<OnDevicePlaylistEntry> { it.title.lowercase(Locale.ROOT) }
                .thenBy { it.id },
        )
}

/**
 * Builds unified album entries from downloaded album collections (when not filtering strictly to
 * external [OnDeviceSourceFilter.LOCAL]) plus tag-derived album groupings sorted naturally.
 */
fun buildOnDeviceAlbums(
    songs: List<Song>,
    collections: List<DownloadedCollection>,
    sourceFilter: OnDeviceSourceFilter,
    searchQuery: String = "",
    includePlaylistCollections: Boolean = false,
): List<OnDeviceAlbumEntry> {
    val eligibleCollections = if (sourceFilter == OnDeviceSourceFilter.LOCAL) {
        emptyList()
    } else {
        collections.filter { includePlaylistCollections || !it.playlist }
    }
    val query = searchQuery.trim()
    return albumEntries(songs, eligibleCollections).filter { entry ->
        query.isEmpty() ||
            entry.title.contains(query, ignoreCase = true) ||
            entry.artist.contains(query, ignoreCase = true)
    }
}

/** Groups [songs] by artist name and filters by [searchQuery]. */
fun groupOnDeviceArtists(
    songs: List<Song>,
    searchQuery: String = "",
): List<Map.Entry<String, List<Song>>> {
    val query = searchQuery.trim()
    return songs.groupBy { it.artist }
        .entries
        .filter { query.isEmpty() || it.key.contains(query, ignoreCase = true) }
        .sortedBy { it.key.lowercase(Locale.ROOT) }
}

internal fun albumEntries(
    songs: List<Song>,
    collections: List<DownloadedCollection>,
): List<OnDeviceAlbumEntry> {
    val asked = collections.map { collection ->
        OnDeviceAlbumEntry(
            key = "asked:${collection.id}",
            title = collection.title,
            artist = collection.subtitle.ifBlank {
                collection.songs.firstOrNull()?.artist.orEmpty()
            },
            thumbnailUrl = collection.thumbnailUrl,
            playlist = collection.playlist,
            songs = collection.songs,
            asked = true,
        )
    }
    val claimed = asked.mapTo(HashSet()) { it.title.lowercase(Locale.ROOT) }
    val derived = songs
        .groupBy { it.albumName }
        .mapNotNull { (name, group) ->
            if (name == null || name.lowercase(Locale.ROOT) in claimed) return@mapNotNull null
            val ordered = group.sortedWith(localAlbumTrackComparator)
            OnDeviceAlbumEntry(
                key = "tagged:$name",
                title = name,
                artist = ordered.firstOrNull()?.artist.orEmpty(),
                thumbnailUrl = ordered.firstNotNullOfOrNull { it.thumbnailUrl },
                playlist = false,
                songs = ordered,
                asked = false,
            )
        }
    return (asked + derived).sortedWith(
        compareByDescending<OnDeviceAlbumEntry> { it.asked }.thenBy { it.title.lowercase(Locale.ROOT) },
    )
}

/** Returns a stable, non-colliding selection key for an on-device song row. */
internal fun primaryOnDeviceSelectionKey(song: Song): String =
    canonicalOnDeviceKeys(song).firstOrNull() ?: "id:${song.videoId}"

internal fun canonicalOnDeviceKeys(song: Song): List<String> {
    val keys = LinkedHashSet<String>(3)
    song.localPath?.trim()?.takeIf { it.isNotEmpty() }?.let { rawPath ->
        keys += "path:${normalizeDevicePath(rawPath)}"
    }
    song.localUri?.trim()?.takeIf { it.isNotEmpty() }?.let { rawUri ->
        if (rawUri.startsWith("file:", ignoreCase = true)) {
            extractFileUriPath(rawUri)?.let { filePath ->
                keys += "path:${normalizeDevicePath(filePath)}"
            }
        }
        keys += "uri:${rawUri.trimEnd('/')}"
    }
    if (keys.isEmpty() && song.videoId.isNotBlank()) {
        keys += "id:${song.videoId}"
    }
    return keys.toList()
}

private fun enrichDownloadedSongFromLocal(downloaded: Song, local: Song): Song =
    downloaded.copy(
        albumName = downloaded.albumName ?: local.albumName,
        localUri = downloaded.localUri ?: local.localUri,
        localPath = downloaded.localPath ?: local.localPath,
        localDateAddedSeconds = downloaded.localDateAddedSeconds ?: local.localDateAddedSeconds,
        localDateModifiedSeconds = downloaded.localDateModifiedSeconds ?: local.localDateModifiedSeconds,
        trackNumber = downloaded.trackNumber ?: local.trackNumber,
        discNumber = downloaded.discNumber ?: local.discNumber,
    )

private fun extractFileUriPath(uri: String): String? {
    val withoutScheme = when {
        uri.startsWith("file://", ignoreCase = true) -> uri.substring("file://".length)
        uri.startsWith("file:", ignoreCase = true) -> uri.substring("file:".length)
        else -> return null
    }
    val beforeQuery = withoutScheme.substringBefore('?').substringBefore('#')
    val decoded = runCatching {
        URLDecoder.decode(beforeQuery.replace("+", "%2B"), StandardCharsets.UTF_8.name())
    }.getOrDefault(beforeQuery)
    return decoded.takeIf { it.isNotBlank() }
}

private fun normalizeDevicePath(path: String): String {
    val normalizedSlashes = path.replace('\\', '/')
    val collapsed = buildString(normalizedSlashes.length) {
        var prevSlash = false
        for (ch in normalizedSlashes) {
            if (ch == '/') {
                if (!prevSlash) append(ch)
                prevSlash = true
            } else {
                append(ch)
                prevSlash = false
            }
        }
    }
    return collapsed.trimEnd('/').ifEmpty { "/" }.lowercase(Locale.ROOT)
}

/**
 * Whether this track is a hit for a query typed into the On-Device filter box — or
 * into the Search tab with its Library/Local source picked.
 */
internal fun Song.matchesSearch(query: String): Boolean =
    title.contains(query, ignoreCase = true) ||
        artist.contains(query, ignoreCase = true) ||
        albumName?.contains(query, ignoreCase = true) == true

internal fun List<Song>.sortedForLibrary(order: LocalMusicSort): List<Song> = when (order) {
    LocalMusicSort.TITLE_ASC -> sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
    LocalMusicSort.TITLE_DESC -> sortedWith(compareByDescending<Song> { it.title.lowercase(Locale.ROOT) })
    LocalMusicSort.DATE_ADDED -> sortedWith(
        compareByDescending<Song> { it.localDateAddedSeconds ?: Long.MIN_VALUE }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
    )
    LocalMusicSort.DATE_MODIFIED -> sortedWith(
        compareByDescending<Song> { it.localDateModifiedSeconds ?: Long.MIN_VALUE }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
    )
}

/**
 * Sorts tracks within a local album by `(discNumber, trackNumber)` when tagged,
 * placing tagged tracks ahead of untagged ones and falling back to natural
 * numeric comparison on filename/title so `"01 - Intro"` precedes `"10 - Outro"`.
 */
internal val localAlbumTrackComparator: Comparator<Song> = Comparator { a, b ->
    val aTagged = a.trackNumber != null
    val bTagged = b.trackNumber != null
    if (aTagged != bTagged) return@Comparator if (aTagged) -1 else 1
    if (aTagged && bTagged) {
        val discCmp = (a.discNumber ?: 1).compareTo(b.discNumber ?: 1)
        if (discCmp != 0) return@Comparator discCmp
        val trackCmp = a.trackNumber!!.compareTo(b.trackNumber!!)
        if (trackCmp != 0) return@Comparator trackCmp
    }
    val aKey = a.localPath?.replace('\\', '/')?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: a.title
    val bKey = b.localPath?.replace('\\', '/')?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: b.title
    val naturalCmp = compareNaturalText(aKey, bKey)
    if (naturalCmp != 0) naturalCmp else compareNaturalText(a.title, b.title)
}

internal fun compareNaturalText(a: String, b: String): Int {
    val la = a.lowercase(Locale.ROOT)
    val lb = b.lowercase(Locale.ROOT)
    var ia = 0
    var ib = 0
    while (ia < la.length && ib < lb.length) {
        val ca = la[ia]
        val cb = lb[ib]
        if (ca.isDigit() && cb.isDigit()) {
            var ea = ia
            while (ea < la.length && la[ea].isDigit()) ea++
            var eb = ib
            while (eb < lb.length && lb[eb].isDigit()) eb++
            val sa = la.substring(ia, ea).trimStart('0')
            val sb = lb.substring(ib, eb).trimStart('0')
            if (sa.length != sb.length) return sa.length.compareTo(sb.length)
            val numCmp = sa.compareTo(sb)
            if (numCmp != 0) return numCmp
            val lenCmp = (ea - ia).compareTo(eb - ib)
            if (lenCmp != 0) return lenCmp
            ia = ea
            ib = eb
        } else {
            if (ca != cb) return ca.compareTo(cb)
            ia++
            ib++
        }
    }
    return la.length.compareTo(lb.length)
}
