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
import com.music.bitchord.data.settings.LibrarySort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryProjectionTest {

    private fun shelfItem(
        title: String,
        browseId: String?,
        subtitle: String = "",
        thumbnailUrl: String? = null,
        libraryAddedAt: Long? = null,
        browseType: BrowseType? = null,
    ) = ShelfItem(
        title = title,
        subtitle = subtitle,
        thumbnailUrl = thumbnailUrl,
        videoId = null,
        browseId = browseId,
        libraryAddedAt = libraryAddedAt,
        browseType = browseType,
    )

    @Test
    fun signedInAll_surfacesLocalAndDownloadedPlaylistsAlongsideOnlineShelves() {
        val quickItems = listOf(
            shelfItem("Liked Music", "VLLM", "Auto playlist"),
            shelfItem("On-Device Music", "local:on_device", "Downloads and local audio files"),
        )
        val localPlaylist = shelfItem(
            title = "Gym Local Mix",
            browseId = "local:playlist:sp_local_101",
            subtitle = "12 songs • On this device",
            browseType = BrowseType.PLAYLIST,
        )
        val downloadedOnlyAlbum = shelfItem(
            title = "Offline EP",
            browseId = "local:album:MPREb_offline_only",
            subtitle = "Artist X",
            browseType = BrowseType.ALBUM,
        )
        val onlinePlaylist = shelfItem(
            title = "Focus Beats",
            browseId = "VLPL_focus",
            subtitle = "Playlist • YouTube Music",
            browseType = BrowseType.PLAYLIST,
        )
        val shelves = listOf(
            HomeShelf(title = "Playlists", items = listOf(onlinePlaylist)),
        )

        val projection = projectLibraryAllItems(
            quickItems = quickItems,
            shelves = shelves,
            deviceItems = listOf(localPlaylist, downloadedOnlyAlbum),
            playlistsShelfTitle = "Playlists",
            isOffline = false,
            downloadedCollectionIds = setOf("MPREb_offline_only"),
            localPlaylistIds = setOf("sp_local_101"),
        )

        val titles = projection.recentItems.map { it.item.title }
        assertTrue("Expected local playlist in signed-in All view", "Gym Local Mix" in titles)
        assertTrue("Expected downloaded album in signed-in All view", "Offline EP" in titles)
        assertTrue("Expected online playlist in signed-in All view", "Focus Beats" in titles)

        val localProjected = projection.recentItems.first { it.item.title == "Gym Local Mix" }
        assertEquals(LibraryItemBadge.LOCAL, localProjected.metadata.badge)
        assertTrue(localProjected.metadata.isOfflinePlayable)
        assertFalse(localProjected.metadata.isDimmed)

        val dlProjected = projection.recentItems.first { it.item.title == "Offline EP" }
        assertEquals(LibraryItemBadge.DOWNLOADED, dlProjected.metadata.badge)
        assertTrue(dlProjected.metadata.isOfflinePlayable)

        val onlineProjected = projection.recentItems.first { it.item.title == "Focus Beats" }
        assertNull(onlineProjected.metadata.badge)
        assertFalse(onlineProjected.metadata.isOfflinePlayable)
    }

    @Test
    fun downloadedYtmPlaylistsAndAlbums_deduplicateWithOnlineCounterpartsIntoOneDownloadedCard() {
        val downloadedPlaylist = shelfItem(
            title = "Late Night Vibes",
            browseId = "local:playlist:VLPL_late_night",
            subtitle = "Downloaded playlist",
            thumbnailUrl = "https://img.example/local.jpg",
            libraryAddedAt = 5000L,
            browseType = BrowseType.PLAYLIST,
        )
        val onlinePlaylist = shelfItem(
            title = "Late Night Vibes",
            browseId = "VLPL_late_night",
            subtitle = "Playlist • You",
            thumbnailUrl = "https://img.example/online.jpg",
            browseType = BrowseType.PLAYLIST,
        )
        val downloadedAlbum = shelfItem(
            title = "Discovery",
            browseId = "local:album:MPREb_discovery",
            subtitle = "Daft Punk",
            libraryAddedAt = 9000L,
            browseType = BrowseType.ALBUM,
        )
        val onlineAlbum = shelfItem(
            title = "Discovery",
            browseId = "MPREb_discovery",
            subtitle = "Album • Daft Punk",
            thumbnailUrl = "https://img.example/discovery.jpg",
            browseType = BrowseType.ALBUM,
        )

        val projectedPlaylists = projectLibraryPlaylists(
            devicePlaylists = listOf(downloadedPlaylist),
            remotePlaylists = listOf(onlinePlaylist),
            spotifyPlaylists = emptyList(),
            spotifyConnected = false,
            sourceFilter = PlaylistSourceFilter.ALL,
            isOffline = false,
            downloadedCollectionIds = setOf("VLPL_late_night"),
        )
        assertEquals(1, projectedPlaylists.size)
        assertEquals("VLPL_late_night", projectedPlaylists.single().item.browseId)
        assertEquals(5000L, projectedPlaylists.single().item.libraryAddedAt)
        assertEquals(LibraryItemBadge.DOWNLOADED, projectedPlaylists.single().metadata.badge)

        val projectedAlbums = projectLibraryAlbums(
            deviceAlbums = listOf(downloadedAlbum),
            remoteAlbums = listOf(onlineAlbum),
            isOffline = false,
            downloadedCollectionIds = setOf("MPREb_discovery"),
        )
        assertEquals(1, projectedAlbums.size)
        assertEquals("MPREb_discovery", projectedAlbums.single().item.browseId)
        assertEquals(9000L, projectedAlbums.single().item.libraryAddedAt)
        assertEquals(LibraryItemBadge.DOWNLOADED, projectedAlbums.single().metadata.badge)
    }

    @Test
    fun playlistSourcePills_filterAccuratelyAndExcludeLocalFromYoutube() {
        val localPlaylist = shelfItem(
            title = "My Local Mix",
            browseId = "local:playlist:sp_local_55",
            subtitle = "8 songs • On this device",
            browseType = BrowseType.PLAYLIST,
        )
        val downloadedYtmCard = shelfItem(
            title = "Downloaded YTM",
            browseId = "local:playlist:VLPL_dl_1",
            subtitle = "Downloaded playlist",
            browseType = BrowseType.PLAYLIST,
        )
        val onlineCounterpartOfDownloaded = shelfItem(
            title = "Downloaded YTM",
            browseId = "VLPL_dl_1",
            subtitle = "Playlist • You",
            browseType = BrowseType.PLAYLIST,
        )
        val onlineOnlyYtm = shelfItem(
            title = "Cloud Only YTM",
            browseId = "VLPL_cloud_2",
            subtitle = "Playlist • You",
            browseType = BrowseType.PLAYLIST,
        )
        val spotifyPlaylist = shelfItem(
            title = "Spotify Discover",
            browseId = "spotify:playlist:sp_123",
            subtitle = "Spotify",
            browseType = BrowseType.PLAYLIST,
        )

        val all = projectLibraryPlaylists(
            devicePlaylists = listOf(localPlaylist, downloadedYtmCard),
            remotePlaylists = listOf(onlineCounterpartOfDownloaded, onlineOnlyYtm),
            spotifyPlaylists = listOf(spotifyPlaylist),
            spotifyConnected = true,
            sourceFilter = PlaylistSourceFilter.ALL,
            downloadedCollectionIds = setOf("VLPL_dl_1"),
            localPlaylistIds = setOf("sp_local_55"),
        )
        assertEquals(
            setOf("My Local Mix", "Downloaded YTM", "Cloud Only YTM", "Spotify Discover"),
            all.map { it.item.title }.toSet(),
        )
        assertEquals(4, all.size)

        val onDevice = projectLibraryPlaylists(
            devicePlaylists = listOf(localPlaylist, downloadedYtmCard),
            remotePlaylists = listOf(onlineCounterpartOfDownloaded, onlineOnlyYtm),
            spotifyPlaylists = listOf(spotifyPlaylist),
            spotifyConnected = true,
            sourceFilter = PlaylistSourceFilter.ON_DEVICE,
            downloadedCollectionIds = setOf("VLPL_dl_1"),
            localPlaylistIds = setOf("sp_local_55"),
        )
        assertEquals(setOf("My Local Mix", "Downloaded YTM"), onDevice.map { it.item.title }.toSet())

        val localOnly = projectLibraryPlaylists(
            devicePlaylists = listOf(localPlaylist, downloadedYtmCard),
            remotePlaylists = listOf(onlineCounterpartOfDownloaded, onlineOnlyYtm),
            spotifyPlaylists = listOf(spotifyPlaylist),
            spotifyConnected = true,
            sourceFilter = PlaylistSourceFilter.LOCAL,
            downloadedCollectionIds = setOf("VLPL_dl_1"),
            localPlaylistIds = setOf("sp_local_55"),
        )
        assertEquals(listOf("My Local Mix"), localOnly.map { it.item.title })
        assertEquals(LibraryItemBadge.LOCAL, localOnly.single().metadata.badge)

        val youtubeOnly = projectLibraryPlaylists(
            devicePlaylists = listOf(localPlaylist, downloadedYtmCard),
            remotePlaylists = listOf(onlineCounterpartOfDownloaded, onlineOnlyYtm),
            spotifyPlaylists = listOf(spotifyPlaylist),
            spotifyConnected = true,
            sourceFilter = PlaylistSourceFilter.YOUTUBE,
            downloadedCollectionIds = setOf("VLPL_dl_1"),
            localPlaylistIds = setOf("sp_local_55"),
        )
        assertEquals(setOf("Downloaded YTM", "Cloud Only YTM"), youtubeOnly.map { it.item.title }.toSet())
        assertTrue(youtubeOnly.none { it.item.title == "My Local Mix" || it.item.title == "Spotify Discover" })

        val spotifyOnly = projectLibraryPlaylists(
            devicePlaylists = listOf(localPlaylist, downloadedYtmCard),
            remotePlaylists = listOf(onlineCounterpartOfDownloaded, onlineOnlyYtm),
            spotifyPlaylists = listOf(spotifyPlaylist),
            spotifyConnected = true,
            sourceFilter = PlaylistSourceFilter.SPOTIFY,
            downloadedCollectionIds = setOf("VLPL_dl_1"),
            localPlaylistIds = setOf("sp_local_55"),
        )
        assertEquals(listOf("Spotify Discover"), spotifyOnly.map { it.item.title })
    }

    @Test
    fun offlineMode_prioritizesOfflinePlayableItemsAndMarksOnlineOnlyDimmed() {
        val likedMusic = shelfItem("Liked Music", "VLLM", "Auto playlist")
        val onDeviceHub = shelfItem("On-Device Music", "local:on_device", "Downloads and local audio files")
        val pinnedOnline = shelfItem("Pinned Cloud Playlist", "VLPL_pinned_cloud", "Playlist", browseType = BrowseType.PLAYLIST)
        val downloadedYtm = shelfItem("Saved Offline", "VLPL_saved", "Playlist", browseType = BrowseType.PLAYLIST)
        val localPlaylist = shelfItem("Local Mix", "local:playlist:sp_local_9", "5 songs", browseType = BrowseType.PLAYLIST)

        val projection = projectLibraryAllItems(
            quickItems = listOf(likedMusic, onDeviceHub),
            shelves = listOf(HomeShelf("Playlists", items = listOf(pinnedOnline, downloadedYtm))),
            deviceItems = listOf(
                localPlaylist,
                shelfItem("Saved Offline", "local:playlist:VLPL_saved", "Downloaded playlist", browseType = BrowseType.PLAYLIST),
            ),
            playlistsShelfTitle = "Playlists",
            isOffline = true,
            downloadedCollectionIds = setOf("VLPL_saved"),
            localPlaylistIds = setOf("sp_local_9"),
            librarySort = LibrarySort.DEFAULT,
            pinnedPlaylists = setOf("VLPL_pinned_cloud"),
        )

        // Quick items prioritize On-Device Music ahead of un-downloaded Liked Music when offline.
        assertEquals(listOf("local:on_device", "VLLM"), projection.quickItems.map { it.item.browseId })
        assertFalse(projection.quickItems[0].metadata.isDimmed)
        assertNull(projection.quickItems[0].metadata.badge)
        assertTrue(projection.quickItems[1].metadata.isDimmed)
        assertEquals(LibraryItemBadge.ONLINE_ONLY, projection.quickItems[1].metadata.badge)

        // Offline-playable playlists appear before pinned online-only playlists.
        val recent = projection.recentItems
        assertEquals(3, recent.size)
        assertTrue(recent[0].metadata.isOfflinePlayable)
        assertTrue(recent[1].metadata.isOfflinePlayable)
        assertFalse(recent[2].metadata.isOfflinePlayable)
        assertEquals("Pinned Cloud Playlist", recent[2].item.title)
        assertEquals(LibraryItemBadge.ONLINE_ONLY, recent[2].metadata.badge)
        assertTrue(recent[2].metadata.isDimmed)
    }

    @Test
    fun resolveOfflineDetailEligibility_servesDownloadedAndLocalWithoutNetworkWhenOffline() {
        assertEquals(
            OfflineDetailSource.LOCAL_PLAYLIST,
            resolveOfflineDetailEligibility(
                browseId = "local:playlist:sp_local_1",
                isOffline = false,
                hasLocalPlaylist = true,
                hasDownloadedRecord = false,
                hasDownloadedCopy = false,
            ),
        )
        assertEquals(
            OfflineDetailSource.DOWNLOADED_RECORD,
            resolveOfflineDetailEligibility(
                browseId = "local:playlist:VLPL1",
                isOffline = true,
                hasLocalPlaylist = false,
                hasDownloadedRecord = true,
                hasDownloadedCopy = false,
            ),
        )
        assertEquals(
            OfflineDetailSource.DOWNLOADED_COPY,
            resolveOfflineDetailEligibility(
                browseId = "VLPL1",
                isOffline = true,
                hasLocalPlaylist = false,
                hasDownloadedRecord = false,
                hasDownloadedCopy = true,
            ),
        )
        // When online, an online browseId still allows background refresh after pre-showing downloaded tracks.
        assertEquals(
            OfflineDetailSource.NONE,
            resolveOfflineDetailEligibility(
                browseId = "VLPL1",
                isOffline = false,
                hasLocalPlaylist = false,
                hasDownloadedRecord = false,
                hasDownloadedCopy = true,
            ),
        )
        assertTrue(
            shouldSkipNetworkForDetail(
                browseId = "MPREb_album",
                isOffline = true,
                hasLocalPlaylist = false,
                hasDownloadedRecord = false,
                hasDownloadedCopy = true,
            ),
        )
        assertTrue(
            shouldSkipNetworkForDetail(
                browseId = "MPREb_not_downloaded",
                isOffline = true,
                hasLocalPlaylist = false,
                hasDownloadedRecord = false,
                hasDownloadedCopy = false,
            ),
        )
        assertFalse(
            shouldSkipNetworkForDetail(
                browseId = "MPREb_album",
                isOffline = false,
                hasLocalPlaylist = false,
                hasDownloadedRecord = false,
                hasDownloadedCopy = true,
            ),
        )
    }
}
