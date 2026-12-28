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
package com.music.bitchord.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Cached
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.zIndex
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.LibraryPage
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.settings.ArtistSort
import com.music.bitchord.data.settings.LibrarySort
import com.music.bitchord.data.settings.LibrarySourceFilter
import com.music.bitchord.data.settings.LibraryViewMode
import com.music.bitchord.data.stats.ActivityStatsSnapshot
import com.music.bitchord.data.spotify.SPOTIFY_PAGE_PREFIX
import com.music.bitchord.data.spotify.SpotifyLibrary
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.albums
import com.music.bitchord.sharedui.resources.clear_search
import com.music.bitchord.sharedui.resources.library_badge_local
import com.music.bitchord.sharedui.resources.library_empty_local_albums
import com.music.bitchord.sharedui.resources.library_empty_local_artists
import com.music.bitchord.sharedui.resources.library_empty_spotify_albums
import com.music.bitchord.sharedui.resources.library_empty_spotify_artists
import com.music.bitchord.sharedui.resources.library_empty_spotify_downloads
import com.music.bitchord.sharedui.resources.library_empty_ytm_downloads
import com.music.bitchord.sharedui.resources.library_filter_all
import com.music.bitchord.sharedui.resources.library_filter_on_device
import com.music.bitchord.sharedui.resources.library_search_hint
import com.music.bitchord.sharedui.resources.no_local_playlists
import com.music.bitchord.sharedui.resources.no_on_device_playlists
import com.music.bitchord.sharedui.resources.sort_library
import com.music.bitchord.sharedui.resources.sort_default
import com.music.bitchord.sharedui.resources.sort_date_added
import com.music.bitchord.sharedui.resources.sort_date_added_oldest
import com.music.bitchord.sharedui.resources.sort_title_ascending
import com.music.bitchord.sharedui.resources.sort_title_descending
import com.music.bitchord.sharedui.resources.switch_to_grid_view
import com.music.bitchord.sharedui.resources.switch_to_list_view
import com.music.bitchord.sharedui.resources.artists
import com.music.bitchord.sharedui.resources.downloaded
import com.music.bitchord.sharedui.resources.import_csv
import com.music.bitchord.sharedui.resources.import_csv_subtitle
import com.music.bitchord.sharedui.resources.import_spotify
import com.music.bitchord.sharedui.resources.import_spotify_subtitle
import com.music.bitchord.sharedui.resources.library
import com.music.bitchord.sharedui.resources.library_sign_in_description
import com.music.bitchord.sharedui.resources.more
import com.music.bitchord.sharedui.resources.new_playlist
import com.music.bitchord.sharedui.resources.on_device
import com.music.bitchord.sharedui.resources.pinned
import com.music.bitchord.sharedui.resources.playlists
import com.music.bitchord.sharedui.resources.retry
import com.music.bitchord.sharedui.resources.saved_to_youtube_music
import com.music.bitchord.sharedui.resources.sign_in
import com.music.bitchord.sharedui.resources.spotify_logo
import com.music.bitchord.ui.AppUi
import com.music.bitchord.ui.chromeSurfaceModifier
import com.music.bitchord.ui.components.FastScroller
import com.music.bitchord.ui.components.LIBRARY_GRID_SPACING
import com.music.bitchord.ui.components.LazyContent
import com.music.bitchord.ui.components.MessageState
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.PillSegmentedControl
import com.music.bitchord.ui.components.PullToRefresh
import com.music.bitchord.ui.components.SHELF_CARD_WIDTH
import com.music.bitchord.ui.components.ShelfRow
import com.music.bitchord.ui.components.SquirclePillShape
import com.music.bitchord.ui.components.contextClick
import com.music.bitchord.ui.components.lazyKey
import com.music.bitchord.ui.components.libraryGrid
import com.music.bitchord.ui.components.librarySkeleton
import com.music.bitchord.ui.components.longPressMenuClickable
import com.music.bitchord.ui.components.rememberShelfKeys
import com.music.bitchord.ui.components.uniqueKeys
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.player.MeshGradientBackground
import com.music.bitchord.ui.player.MeshPalette
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Filter categories for YouTube Music style Library tabs.
 */
enum class LibraryFilter(val label: String) {
    ALL("All"),
    PLAYLISTS("Playlists"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    DOWNLOADS("Downloads"),
}

/**
 * The signed-in library redesigned to YouTube Music's vertical stack UI.
 * Features top search bar, sorting, grid/list view switcher, category filter selector tabs,
 * and full-width vertical list item rows or 2-column grid cards.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
fun LibraryScreen(
    signedIn: Boolean,
    state: UiState<LibraryPage>,
    listState: LazyListState,
    onShelfItemClick: (ShelfItem) -> Unit,
    onShelfItemLongPress: (ShelfItem) -> Unit,
    onNewPlaylist: () -> Unit,
    onImportSpotifyPlaylist: (() -> Unit)? = null,
    onImportCsvPlaylist: (() -> Unit)? = null,
    onOpenSpotify: (() -> Unit)? = null,
    /** A shelf's "Show all" handler. */
    onShowAll: (HomeShelf) -> Unit,
    /** Replay header cards at the head of the library. */
    replay: @Composable () -> Unit,
    onSignIn: () -> Unit,
    onRetry: () -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    pullState: PullToRefreshState,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues,
    /** The device's folders: downloads, local files, remote sources. */
    links: List<LibraryLink>,
    /** On-device releases / downloaded items. */
    deviceItems: List<ShelfItem>,
    /** Heading visibility. */
    showTitle: Boolean = true,
    /** Optional custom header replacing the default Library display title (e.g. source switcher pill). */
    header: (@Composable () -> Unit)? = null,
    /** Reactive Spotify link state from the host app. */
    spotifyLinked: Boolean = false,
    richLibraryCards: Boolean = false,
    /** True when Offline Mode is enabled or the device has no network connectivity. */
    isOffline: Boolean = false,
    /** Raw collection IDs downloaded on this device (for matching online counterparts). */
    downloadedCollectionIds: Set<String> = emptySet(),
    /** Custom on-device local playlist IDs (`LocalPlaylistStore`). */
    localPlaylistIds: Set<String> = emptySet(),
    externalBrandLockup: Boolean = false,
    verticalListState: LazyListState = rememberLazyListState(),
    showReplayRow: Boolean = false,
    onOpenReplay: (() -> Unit)? = null,
    selectedFilter: LibraryFilter? = null,
    onSelectedFilterChange: ((LibraryFilter) -> Unit)? = null,
    playlistSourceFilter: PlaylistSourceFilter? = null,
    onPlaylistSourceFilterChange: ((PlaylistSourceFilter) -> Unit)? = null,
    searchQuery: String? = null,
    onSearchQueryChange: ((String) -> Unit)? = null,
    searchExpanded: Boolean? = null,
    onSearchExpandedChange: ((Boolean) -> Unit)? = null,
) = BoxWithConstraints(modifier.fillMaxSize()) {
    val columns = if (richLibraryCards) {
        compactLibraryColumns(maxWidth - PAGE_GUTTER * 2, LocalDensity.current.fontScale)
    } else 2
    val pinnedPlaylists by AppUi.host.pinnedPlaylists.collectAsStateWithLifecycle()
    val librarySort by AppUi.host.librarySort.collectAsStateWithLifecycle()
    val artistSort by AppUi.host.artistSort.collectAsStateWithLifecycle()
    val activityStats by AppUi.host.activityStats.collectAsStateWithLifecycle()
    val libraryViewMode by AppUi.host.libraryViewMode.collectAsStateWithLifecycle()
    val persistedSourceFilter by AppUi.host.librarySourceFilter.collectAsStateWithLifecycle()
    val hostSpotifyConnected by AppUi.host.spotifyConnected.collectAsStateWithLifecycle()
    val reduceAnimation by AppUi.host.reduceAnimation.collectAsStateWithLifecycle()
    val downloadedLabel = stringResource(Res.string.downloaded)
    var internalSelectedFilter by rememberSaveable { mutableStateOf(LibraryFilter.ALL) }
    var internalPlaylistSourceFilter by rememberSaveable { mutableStateOf(PlaylistSourceFilter.ALL) }
    var internalSearchQuery by rememberSaveable { mutableStateOf("") }
    var internalSearchExpanded by rememberSaveable { mutableStateOf(false) }
    val activeSelectedFilter = selectedFilter ?: internalSelectedFilter
    val activePlaylistSourceFilter = playlistSourceFilter ?: internalPlaylistSourceFilter
    val activeSearchQuery = searchQuery ?: internalSearchQuery
    val activeSearchExpanded = searchExpanded ?: internalSearchExpanded
    val updateSelectedFilter: (LibraryFilter) -> Unit = { value ->
        if (onSelectedFilterChange != null) onSelectedFilterChange(value) else internalSelectedFilter = value
    }
    val updatePlaylistSourceFilter: (PlaylistSourceFilter) -> Unit = { value ->
        if (onPlaylistSourceFilterChange != null) onPlaylistSourceFilterChange(value) else internalPlaylistSourceFilter = value
    }
    val updateSearchQuery: (String) -> Unit = { value ->
        if (onSearchQueryChange != null) onSearchQueryChange(value) else internalSearchQuery = value
    }
    val updateSearchExpanded: (Boolean) -> Unit = { value ->
        if (onSearchExpandedChange != null) onSearchExpandedChange(value) else internalSearchExpanded = value
    }
    val selectedFilter = activeSelectedFilter
    val playlistSourceFilter = activePlaylistSourceFilter
    val searchQuery = activeSearchQuery
    val searchExpanded = activeSearchExpanded
    var spotifyConnected by remember {
        mutableStateOf(
            hostSpotifyConnected || spotifyLinked || runCatching { SpotifyLibrary.isConnected() }.getOrDefault(false),
        )
    }
    LaunchedEffect(hostSpotifyConnected, spotifyLinked) {
        spotifyConnected =
            hostSpotifyConnected || spotifyLinked || runCatching { SpotifyLibrary.isConnected() }.getOrDefault(false)
    }
    val effectiveSourceFilter = if (persistedSourceFilter == LibrarySourceFilter.SPOTIFY && !spotifyConnected) {
        LibrarySourceFilter.ALL
    } else {
        persistedSourceFilter
    }
    LaunchedEffect(persistedSourceFilter, spotifyConnected) {
        if (persistedSourceFilter == LibrarySourceFilter.SPOTIFY && !spotifyConnected) {
            AppUi.host.setLibrarySourceFilter(LibrarySourceFilter.ALL)
        }
    }
    var spotifyPlaylists by remember { mutableStateOf<List<ShelfItem>>(emptyList()) }
    var spotifyLoading by remember { mutableStateOf(false) }

    var prevViewMode by remember { mutableStateOf(libraryViewMode) }
    val headerCount = (if (externalBrandLockup) 1 else 0) +
        (if (header != null || (showTitle && !externalBrandLockup)) 1 else 0) +
        (if (searchQuery.isBlank() && onOpenReplay == null) 1 else 0) + 1
    val density = LocalDensity.current
    val reservedLockupHeight = with(density) { 30.sp.toDp() }
    val effectiveContentPadding = PaddingValues(
        top = if (externalBrandLockup) {
            (contentPadding.calculateTopPadding() - 60.dp).coerceAtLeast(0.dp)
        } else {
            contentPadding.calculateTopPadding()
        },
        bottom = contentPadding.calculateBottomPadding() + 24.dp,
    )

    val orderedDeviceItems = remember(deviceItems, librarySort) {
        deviceItems.withDeviceDateOrder(librarySort)
    }

    LaunchedEffect(selectedFilter) {
        listState.scrollToItem(0)
        verticalListState.scrollToItem(0)
        if (selectedFilter != LibraryFilter.PLAYLISTS) {
            updatePlaylistSourceFilter(PlaylistSourceFilter.ALL)
        }
    }

    LaunchedEffect(effectiveSourceFilter) {
        listState.scrollToItem(0)
        verticalListState.scrollToItem(0)
        if (effectiveSourceFilter != LibrarySourceFilter.ALL) {
            updatePlaylistSourceFilter(PlaylistSourceFilter.ALL)
        }
    }

    LaunchedEffect(selectedFilter, playlistSourceFilter, effectiveSourceFilter, spotifyConnected) {
        if (!spotifyConnected) {
            spotifyPlaylists = emptyList()
            spotifyLoading = false
            return@LaunchedEffect
        }
        val shouldFetch = selectedFilter == LibraryFilter.PLAYLISTS ||
            effectiveSourceFilter == LibrarySourceFilter.SPOTIFY
        if (shouldFetch && spotifyPlaylists.isEmpty()) {
            spotifyLoading = true
            spotifyPlaylists = runCatching { SpotifyLibrary.playlists() }
                .getOrDefault(emptyList())
                .map { playlist ->
                    ShelfItem(
                        title = playlist.name,
                        subtitle = playlist.owner?.takeIf { it.isNotBlank() }?.let { "Spotify · $it" } ?: "Spotify",
                        thumbnailUrl = playlist.imageUrl,
                        videoId = null,
                        browseId = SPOTIFY_PAGE_PREFIX + playlist.id,
                        browseType = BrowseType.PLAYLIST,
                    )
                }
            spotifyLoading = false
        }
    }

    LaunchedEffect(libraryViewMode) {
        if (prevViewMode != libraryViewMode) {
            prevViewMode = libraryViewMode
            if (libraryViewMode == LibraryViewMode.LIST) {
                val idx = listState.firstVisibleItemIndex
                val offset = listState.firstVisibleItemScrollOffset
                if (idx < headerCount) {
                    verticalListState.scrollToItem(idx, offset)
                } else {
                    verticalListState.scrollToItem(headerCount + (idx - headerCount) * columns, 0)
                }
            } else {
                val idx = verticalListState.firstVisibleItemIndex
                val offset = verticalListState.firstVisibleItemScrollOffset
                if (idx < headerCount) {
                    listState.scrollToItem(idx, offset)
                } else {
                    listState.scrollToItem(headerCount + (idx - headerCount) / columns, 0)
                }
            }
        }
    }

    PullToRefresh(
        refreshing = refreshing,
        onRefresh = onRefresh,
        state = pullState,
        modifier = Modifier.fillMaxSize(),
    ) {
        SharedTransitionLayout(Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = libraryViewMode,
                transitionSpec = {
                    if (reduceAnimation) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        fadeIn(tween(150, delayMillis = 60, easing = FastOutSlowInEasing)) togetherWith
                            fadeOut(tween(90, easing = FastOutSlowInEasing))
                    }
                },
                label = "library_view_mode_morph",
            ) { mode ->
                val activeListState = if (mode == LibraryViewMode.GRID) listState else verticalListState
                FastScroller(
                    listState = activeListState,
                    contentPadding = effectiveContentPadding,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    LazyColumn(
                        state = activeListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = effectiveContentPadding,
                    ) {
                        if (externalBrandLockup) {
                            item(key = "brand_lockup_spacer", contentType = LazyContent.HEADER) {
                                Spacer(Modifier.height(44.dp + 6.dp + reservedLockupHeight + 6.dp))
                            }
                        }
                        if (header != null) {
                            item(key = "title", contentType = LazyContent.HEADER) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .sharedElement(
                                            rememberSharedContentState(key = "lib_header_title"),
                                            animatedVisibilityScope = this@AnimatedContent,
                                        )
                                        .padding(horizontal = PAGE_GUTTER, vertical = 6.dp),
                                ) {
                                    header()
                                }
                            }
                        } else if (showTitle && !externalBrandLockup) {
                            item(key = "title", contentType = LazyContent.HEADER) {
                                Text(
                                    text = stringResource(Res.string.library),
                                    style = MaterialTheme.typography.displayLarge,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier
                                        .sharedElement(
                                            rememberSharedContentState(key = "lib_header_title"),
                                            animatedVisibilityScope = this@AnimatedContent,
                                        )
                                        .padding(horizontal = PAGE_GUTTER, vertical = 8.dp),
                                )
                            }
                        }

                        // 1. Legacy Replay / Stats banner (only when Replay isn't tucked in the category card)
                        if (searchQuery.isBlank() && onOpenReplay == null) {
                            item(key = "replay", contentType = LazyContent.HEADER) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .sharedElement(
                                            rememberSharedContentState(key = "lib_header_replay"),
                                            animatedVisibilityScope = this@AnimatedContent,
                                        ),
                                ) {
                                    replay()
                                }
                            }
                        }

                        // 2. Calm Hybrid Top Control Strip: frosted filter pills, compact actions, expandable search
                        item(key = "calm_control_strip", contentType = LazyContent.HEADER) {
                            LibraryCalmControlStrip(
                                selectedFilter = selectedFilter,
                                playlistSourceFilter = playlistSourceFilter,
                                allowPlaylistSourceSubFilters = effectiveSourceFilter == LibrarySourceFilter.ALL,
                                query = searchQuery,
                                searchExpanded = searchExpanded,
                                onToggleSearch = {
                                    if (searchExpanded) {
                                        updateSearchExpanded(false)
                                        updateSearchQuery("")
                                    } else {
                                        updateSearchExpanded(true)
                                    }
                                },
                                onQueryChange = updateSearchQuery,
                                sortOrder = librarySort,
                                onSortOrderChange = { AppUi.host.setLibrarySort(it) },
                                artistSortOrder = artistSort,
                                onArtistSortOrderChange = { AppUi.host.setArtistSort(it) },
                                viewMode = libraryViewMode,
                                onViewModeToggle = {
                                    AppUi.host.setLibraryViewMode(
                                        if (libraryViewMode == LibraryViewMode.GRID) LibraryViewMode.LIST else LibraryViewMode.GRID,
                                    )
                                },
                                onNewPlaylist = onNewPlaylist,
                                onImportSpotifyPlaylist = onImportSpotifyPlaylist,
                                onImportCsvPlaylist = onImportCsvPlaylist,
                                reduceAnimation = reduceAnimation,
                                onFilterSelect = updateSelectedFilter,
                                onPlaylistSourceSelect = updatePlaylistSourceFilter,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .sharedElement(
                                        rememberSharedContentState(key = "lib_header_chips"),
                                        animatedVisibilityScope = this@AnimatedContent,
                                    )
                                    .padding(bottom = 10.dp),
                            )
                        }

                        // Spotify source view (independent of YouTube Music sign-in state)
                        if (effectiveSourceFilter == LibrarySourceFilter.SPOTIFY) {
                            when (selectedFilter) {
                                LibraryFilter.ALL, LibraryFilter.PLAYLISTS -> {
                                    if (spotifyLoading && spotifyPlaylists.isEmpty()) {
                                        librarySkeleton()
                                    } else {
                                        val filteredSpotify = projectLibraryPlaylists(
                                            devicePlaylists = emptyList(),
                                            remotePlaylists = emptyList(),
                                            spotifyPlaylists = spotifyPlaylists,
                                            spotifyConnected = spotifyConnected,
                                            sourceFilter = PlaylistSourceFilter.SPOTIFY,
                                            isOffline = isOffline,
                                            downloadedCollectionIds = downloadedCollectionIds,
                                            localPlaylistIds = localPlaylistIds,
                                            searchQuery = searchQuery,
                                            librarySort = librarySort,
                                            pinnedPlaylists = pinnedPlaylists.toSet(),
                                            activityStats = activityStats,
                                        )
                                        if (filteredSpotify.isEmpty()) {
                                            item(key = "empty_spotify_source", contentType = LazyContent.MESSAGE) {
                                                MessageState(
                                                    message = if (searchQuery.isNotBlank()) {
                                                        "No Spotify playlists match your search"
                                                    } else {
                                                        "No Spotify playlists found"
                                                    },
                                                )
                                            }
                                        } else {
                                            renderProjectedLibraryItems(
                                                columns = columns,
                                                richArtwork = richLibraryCards,
                                                items = filteredSpotify,
                                                viewMode = mode,
                                                pinnedPlaylists = pinnedPlaylists.toSet(),
                                                onShelfItemClick = onShelfItemClick,
                                                onShelfItemLongPress = onShelfItemLongPress,
                                                keyPrefix = "sp_src:",
                                                sharedTransitionScope = this@SharedTransitionLayout,
                                                animatedVisibilityScope = this@AnimatedContent,
                                                reduceAnimation = reduceAnimation,
                                            )
                                        }
                                    }
                                }
                                LibraryFilter.ALBUMS -> {
                                    item(key = "spotify_no_albums", contentType = LazyContent.MESSAGE) {
                                        MessageState(message = stringResource(Res.string.library_empty_spotify_albums))
                                    }
                                }
                                LibraryFilter.ARTISTS -> {
                                    item(key = "spotify_no_artists", contentType = LazyContent.MESSAGE) {
                                        MessageState(message = stringResource(Res.string.library_empty_spotify_artists))
                                    }
                                }
                                LibraryFilter.DOWNLOADS -> {
                                    item(key = "spotify_no_downloads", contentType = LazyContent.MESSAGE) {
                                        MessageState(message = stringResource(Res.string.library_empty_spotify_downloads))
                                    }
                                }
                            }
                            return@LazyColumn
                        }

                        // Local source view (always works offline / signed out of YouTube Music)
                        if (effectiveSourceFilter == LibrarySourceFilter.LOCAL) {
                            val localLinks = links.filterNot { it.item.browseId == "app:spotify" }
                            when (selectedFilter) {
                                LibraryFilter.ALL -> {
                                    val rawLocal = (localLinks.map { it.item } + orderedDeviceItems)
                                        .distinctBy { normalizeCollectionBrowseId(it.browseId, localPlaylistIds) ?: it.title }
                                    val localItems = projectLibraryItems(
                                        items = rawLocal,
                                        isOffline = isOffline,
                                        downloadedCollectionIds = downloadedCollectionIds,
                                        localPlaylistIds = localPlaylistIds,
                                        searchQuery = searchQuery,
                                        librarySort = librarySort,
                                        pinnedPlaylists = pinnedPlaylists.toSet(),
                                        deviceItemsForInference = orderedDeviceItems,
                                        activityStats = activityStats,
                                    )
                                    if (localItems.isEmpty()) {
                                        item(key = "empty_local_all", contentType = LazyContent.MESSAGE) {
                                            MessageState(
                                                message = if (searchQuery.isNotBlank()) {
                                                    "No local music matches your search"
                                                } else {
                                                    "No local music on this device"
                                                },
                                            )
                                        }
                                    } else {
                                        renderProjectedLibraryItems(
                                            columns = columns,
                                            richArtwork = richLibraryCards,
                                            items = localItems,
                                            viewMode = mode,
                                            pinnedPlaylists = pinnedPlaylists.toSet(),
                                            onShelfItemClick = onShelfItemClick,
                                            onShelfItemLongPress = onShelfItemLongPress,
                                            keyPrefix = "local_src:",
                                            sharedTransitionScope = this@SharedTransitionLayout,
                                            animatedVisibilityScope = this@AnimatedContent,
                                            reduceAnimation = reduceAnimation,
                                        )
                                    }
                                }
                                LibraryFilter.PLAYLISTS -> {
                                    val devicePlaylists = orderedDeviceItems.filter {
                                        isDevicePlaylistItem(it, localPlaylistIds)
                                    }
                                    renderPlaylistsSection(
                                        columns = columns,
                                        richArtwork = richLibraryCards,
                                        devicePlaylists = devicePlaylists,
                                        remotePlaylists = emptyList(),
                                        spotifyPlaylists = emptyList(),
                                        spotifyConnected = false,
                                        spotifyLoading = false,
                                        playlistSourceFilter = PlaylistSourceFilter.ON_DEVICE,
                                        viewMode = mode,
                                        pinnedPlaylists = pinnedPlaylists.toSet(),
                                        searchQuery = searchQuery,
                                        librarySort = librarySort,
                                        activityStats = activityStats,
                                        isOffline = isOffline,
                                        downloadedCollectionIds = downloadedCollectionIds,
                                        localPlaylistIds = localPlaylistIds,
                                        onNewPlaylist = onNewPlaylist,
                                        onImportSpotifyPlaylist = onImportSpotifyPlaylist,
                                        onImportCsvPlaylist = onImportCsvPlaylist,
                                        onOpenSpotify = null,
                                        onShelfItemClick = onShelfItemClick,
                                        onShelfItemLongPress = onShelfItemLongPress,
                                        sharedTransitionScope = this@SharedTransitionLayout,
                                        animatedVisibilityScope = this@AnimatedContent,
                                        reduceAnimation = reduceAnimation,
                                        emptyNonSpotifyContent = {
                                            item(key = "empty_local_src_playlists") {
                                                MessageState(message = stringResource(Res.string.no_local_playlists))
                                            }
                                        },
                                    )
                                }
                                LibraryFilter.ALBUMS -> {
                                    val deviceAlbums = orderedDeviceItems.filter {
                                        val id = it.browseId
                                        !id.isNullOrBlank() && !isDevicePlaylistItem(it, localPlaylistIds)
                                    }
                                    val localAlbums = projectLibraryAlbums(
                                        deviceAlbums = deviceAlbums,
                                        remoteAlbums = emptyList(),
                                        isOffline = isOffline,
                                        downloadedCollectionIds = downloadedCollectionIds,
                                        localPlaylistIds = localPlaylistIds,
                                        searchQuery = searchQuery,
                                        librarySort = librarySort,
                                        pinnedPlaylists = pinnedPlaylists.toSet(),
                                        activityStats = activityStats,
                                    )
                                    if (localAlbums.isEmpty()) {
                                        item(key = "empty_local_albums", contentType = LazyContent.MESSAGE) {
                                            MessageState(
                                                message = if (searchQuery.isNotBlank()) {
                                                    "No albums match your search"
                                                } else {
                                                    stringResource(Res.string.library_empty_local_albums)
                                                },
                                            )
                                        }
                                    } else {
                                        renderProjectedLibraryItems(
                                            columns = columns,
                                            richArtwork = richLibraryCards,
                                            items = localAlbums,
                                            viewMode = mode,
                                            pinnedPlaylists = pinnedPlaylists.toSet(),
                                            onShelfItemClick = onShelfItemClick,
                                            onShelfItemLongPress = onShelfItemLongPress,
                                            keyPrefix = "local_alb:",
                                            sharedTransitionScope = this@SharedTransitionLayout,
                                            animatedVisibilityScope = this@AnimatedContent,
                                            reduceAnimation = reduceAnimation,
                                        )
                                    }
                                }
                                LibraryFilter.ARTISTS -> {
                                    val localArtists = projectLibraryArtists(
                                        items = orderedDeviceItems.filter { isArtistItem(it) },
                                        isOffline = isOffline,
                                        downloadedCollectionIds = downloadedCollectionIds,
                                        localPlaylistIds = localPlaylistIds,
                                        searchQuery = searchQuery,
                                        artistSort = artistSort,
                                        deviceItemsForInference = orderedDeviceItems,
                                        activityStats = activityStats,
                                    )
                                    if (localArtists.isEmpty()) {
                                        item(key = "local_artists_info", contentType = LazyContent.MESSAGE) {
                                            MessageState(message = stringResource(Res.string.library_empty_local_artists))
                                        }
                                    } else {
                                        renderProjectedLibraryItems(
                                            columns = columns,
                                            richArtwork = richLibraryCards,
                                            items = localArtists,
                                            viewMode = mode,
                                            pinnedPlaylists = pinnedPlaylists.toSet(),
                                            onShelfItemClick = onShelfItemClick,
                                            onShelfItemLongPress = onShelfItemLongPress,
                                            keyPrefix = "local_art:",
                                            sharedTransitionScope = this@SharedTransitionLayout,
                                            animatedVisibilityScope = this@AnimatedContent,
                                            reduceAnimation = reduceAnimation,
                                        )
                                    }
                                }
                                LibraryFilter.DOWNLOADS -> {
                                    val primaryDeviceItem = localLinks.firstOrNull { it.item.browseId == "local:on_device" }?.item
                                        ?: localLinks.firstOrNull { it.item.browseId == "local:downloads" }?.item
                                        ?: ShelfItem(
                                            title = downloadedLabel,
                                            subtitle = "",
                                            thumbnailUrl = null,
                                            videoId = null,
                                            browseId = "local:downloads",
                                        )
                                    val rawDownloadItems = (listOf(primaryDeviceItem) + orderedDeviceItems)
                                        .distinctBy { normalizeCollectionBrowseId(it.browseId, localPlaylistIds) ?: it.title }
                                    val downloadItems = projectLibraryItems(
                                        items = rawDownloadItems,
                                        isOffline = isOffline,
                                        downloadedCollectionIds = downloadedCollectionIds,
                                        localPlaylistIds = localPlaylistIds,
                                        searchQuery = searchQuery,
                                        librarySort = librarySort,
                                        pinnedPlaylists = pinnedPlaylists.toSet(),
                                        deviceItemsForInference = orderedDeviceItems,
                                        activityStats = activityStats,
                                    )
                                    if (downloadItems.isEmpty()) {
                                        item(key = "empty_local_downloads", contentType = LazyContent.MESSAGE) {
                                            MessageState(
                                                message = if (searchQuery.isNotBlank()) {
                                                    "No downloads match your search"
                                                } else {
                                                    "No downloaded music on this device"
                                                },
                                            )
                                        }
                                    } else {
                                        renderProjectedLibraryItems(
                                            columns = columns,
                                            richArtwork = richLibraryCards,
                                            items = downloadItems,
                                            viewMode = mode,
                                            pinnedPlaylists = pinnedPlaylists.toSet(),
                                            onShelfItemClick = onShelfItemClick,
                                            onShelfItemLongPress = onShelfItemLongPress,
                                            keyPrefix = "local_dl:",
                                            sharedTransitionScope = this@SharedTransitionLayout,
                                            animatedVisibilityScope = this@AnimatedContent,
                                            reduceAnimation = reduceAnimation,
                                        )
                                    }
                                }
                            }
                            return@LazyColumn
                        }

                        // Always render local downloads regardless of online connection or sign-in state
                        if (selectedFilter == LibraryFilter.DOWNLOADS) {
                            val isYtmOnly = effectiveSourceFilter == LibrarySourceFilter.YOUTUBE_MUSIC
                            val rawDownloadItems = if (isYtmOnly) {
                                orderedDeviceItems.filterNot { isLocalPlaylistItem(it, localPlaylistIds) }
                            } else {
                                val primaryDeviceItem = links.firstOrNull { it.item.browseId == "local:on_device" }?.item
                                    ?: links.firstOrNull { it.item.browseId == "local:downloads" }?.item
                                    ?: ShelfItem(
                                        title = downloadedLabel,
                                        subtitle = "",
                                        thumbnailUrl = null,
                                        videoId = null,
                                        browseId = "local:downloads",
                                    )
                                listOf(primaryDeviceItem) + orderedDeviceItems
                            }.distinctBy { normalizeCollectionBrowseId(it.browseId, localPlaylistIds) ?: it.title }
                            val downloadItems = projectLibraryItems(
                                items = rawDownloadItems,
                                isOffline = isOffline,
                                downloadedCollectionIds = downloadedCollectionIds,
                                localPlaylistIds = localPlaylistIds,
                                searchQuery = searchQuery,
                                librarySort = librarySort,
                                pinnedPlaylists = pinnedPlaylists.toSet(),
                                deviceItemsForInference = orderedDeviceItems,
                                activityStats = activityStats,
                            ).let { projected ->
                                if (isYtmOnly) {
                                    projected.filter { it.metadata.badge == LibraryItemBadge.DOWNLOADED }
                                } else {
                                    projected
                                }
                            }
                            if (downloadItems.isEmpty()) {
                                item(key = "empty_downloads", contentType = LazyContent.MESSAGE) {
                                    MessageState(
                                        message = when {
                                            searchQuery.isNotBlank() -> "No downloads match your search"
                                            isYtmOnly -> stringResource(Res.string.library_empty_ytm_downloads)
                                            else -> "No downloaded music on this device"
                                        },
                                    )
                                }
                            } else {
                                renderProjectedLibraryItems(
                                    columns = columns,
                                    richArtwork = richLibraryCards,
                                    items = downloadItems,
                                    viewMode = mode,
                                    pinnedPlaylists = pinnedPlaylists.toSet(),
                                    onShelfItemClick = onShelfItemClick,
                                    onShelfItemLongPress = onShelfItemLongPress,
                                    keyPrefix = "dl:",
                                    sharedTransitionScope = this@SharedTransitionLayout,
                                    animatedVisibilityScope = this@AnimatedContent,
                                    reduceAnimation = reduceAnimation,
                                )
                            }
                            return@LazyColumn
                        }

                        val isYtmOnly = effectiveSourceFilter == LibrarySourceFilter.YOUTUBE_MUSIC
                        val effectivePlaylistSource = if (isYtmOnly) PlaylistSourceFilter.YOUTUBE else playlistSourceFilter
                        val scopedDeviceItems = if (isYtmOnly) {
                            orderedDeviceItems.filterNot { isLocalPlaylistItem(it, localPlaylistIds) }
                        } else {
                            orderedDeviceItems
                        }
                        val scopedSpotifyPlaylists = if (isYtmOnly) emptyList() else spotifyPlaylists
                        val scopedSpotifyConnected = if (isYtmOnly) false else spotifyConnected

                        if (!signedIn) {
                            when (selectedFilter) {
                                LibraryFilter.PLAYLISTS -> {
                                    val devicePlaylists = scopedDeviceItems.filter {
                                        isDevicePlaylistItem(it, localPlaylistIds)
                                    }

                                    renderPlaylistsSection(
                                        columns = columns,
                                        richArtwork = richLibraryCards,
                                        devicePlaylists = devicePlaylists,
                                        remotePlaylists = emptyList(),
                                        spotifyPlaylists = scopedSpotifyPlaylists,
                                        spotifyConnected = scopedSpotifyConnected,
                                        spotifyLoading = spotifyLoading,
                                        playlistSourceFilter = effectivePlaylistSource,
                                        viewMode = mode,
                                        pinnedPlaylists = pinnedPlaylists.toSet(),
                                        searchQuery = searchQuery,
                                        librarySort = librarySort,
                                        activityStats = activityStats,
                                        isOffline = isOffline,
                                        downloadedCollectionIds = downloadedCollectionIds,
                                        localPlaylistIds = localPlaylistIds,
                                        onNewPlaylist = onNewPlaylist,
                                        onImportSpotifyPlaylist = onImportSpotifyPlaylist,
                                        onImportCsvPlaylist = onImportCsvPlaylist,
                                        onOpenSpotify = onOpenSpotify,
                                        onShelfItemClick = onShelfItemClick,
                                        onShelfItemLongPress = onShelfItemLongPress,
                                        sharedTransitionScope = this@SharedTransitionLayout,
                                        animatedVisibilityScope = this@AnimatedContent,
                                        reduceAnimation = reduceAnimation,
                                        emptyNonSpotifyContent = {
                                            item(key = "sign_in_prompt") {
                                                MessageState(
                                                    message = stringResource(Res.string.library_sign_in_description),
                                                    actionLabel = stringResource(Res.string.sign_in),
                                                    onAction = onSignIn,
                                                )
                                            }
                                        },
                                    )
                                }
                                LibraryFilter.ALBUMS -> {
                                    val deviceAlbums = orderedDeviceItems.filter {
                                        val id = it.browseId
                                        !id.isNullOrBlank() && !isDevicePlaylistItem(it, localPlaylistIds)
                                    }
                                    val offlineAlbums = projectLibraryAlbums(
                                        deviceAlbums = deviceAlbums,
                                        remoteAlbums = emptyList(),
                                        isOffline = isOffline,
                                        downloadedCollectionIds = downloadedCollectionIds,
                                        localPlaylistIds = localPlaylistIds,
                                        searchQuery = searchQuery,
                                        librarySort = librarySort,
                                        pinnedPlaylists = pinnedPlaylists.toSet(),
                                        activityStats = activityStats,
                                    )

                                    if (offlineAlbums.isNotEmpty()) {
                                        renderProjectedLibraryItems(
                                            columns = columns,
                                            richArtwork = richLibraryCards,
                                            items = offlineAlbums,
                                            viewMode = mode,
                                            pinnedPlaylists = pinnedPlaylists.toSet(),
                                            onShelfItemClick = onShelfItemClick,
                                            onShelfItemLongPress = onShelfItemLongPress,
                                            sharedTransitionScope = this@SharedTransitionLayout,
                                            animatedVisibilityScope = this@AnimatedContent,
                                            reduceAnimation = reduceAnimation,
                                        )
                                    } else {
                                        item(key = "sign_in_prompt") {
                                            MessageState(
                                                message = stringResource(Res.string.library_sign_in_description),
                                                actionLabel = stringResource(Res.string.sign_in),
                                                onAction = onSignIn,
                                            )
                                        }
                                    }
                                }
                                else -> {
                                    if (!isYtmOnly && links.isNotEmpty() && selectedFilter == LibraryFilter.ALL) {
                                        val rawLinks = (links.map { it.item } + scopedDeviceItems)
                                            .distinctBy { normalizeCollectionBrowseId(it.browseId, localPlaylistIds) ?: it.title }
                                        val filteredLinks = projectLibraryItems(
                                            items = rawLinks,
                                            isOffline = isOffline,
                                            downloadedCollectionIds = downloadedCollectionIds,
                                            localPlaylistIds = localPlaylistIds,
                                            searchQuery = searchQuery,
                                            librarySort = librarySort,
                                            pinnedPlaylists = pinnedPlaylists.toSet(),
                                            deviceItemsForInference = scopedDeviceItems,
                                            activityStats = activityStats,
                                        )
                                        renderProjectedLibraryItems(
                                            columns = columns,
                                            richArtwork = richLibraryCards,
                                            items = filteredLinks,
                                            viewMode = mode,
                                            pinnedPlaylists = pinnedPlaylists.toSet(),
                                            onShelfItemClick = onShelfItemClick,
                                            onShelfItemLongPress = onShelfItemLongPress,
                                            sharedTransitionScope = this@SharedTransitionLayout,
                                            animatedVisibilityScope = this@AnimatedContent,
                                            reduceAnimation = reduceAnimation,
                                        )
                                    } else {
                                        item(key = "sign_in_prompt") {
                                            MessageState(
                                                message = stringResource(Res.string.library_sign_in_description),
                                                actionLabel = stringResource(Res.string.sign_in),
                                                onAction = onSignIn,
                                            )
                                        }
                                    }
                                }
                            }
                            return@LazyColumn
                        }

                        when (state) {
                            is UiState.Loading -> librarySkeleton()
                            is UiState.Error -> {
                                when (selectedFilter) {
                                LibraryFilter.PLAYLISTS -> {
                                        val devicePlaylists = scopedDeviceItems.filter {
                                            isDevicePlaylistItem(it, localPlaylistIds)
                                        }

                                        renderPlaylistsSection(
                                            columns = columns,
                                            richArtwork = richLibraryCards,
                                            devicePlaylists = devicePlaylists,
                                            remotePlaylists = emptyList(),
                                            spotifyPlaylists = scopedSpotifyPlaylists,
                                            spotifyConnected = scopedSpotifyConnected,
                                            spotifyLoading = spotifyLoading,
                                            playlistSourceFilter = effectivePlaylistSource,
                                            viewMode = mode,
                                            pinnedPlaylists = pinnedPlaylists.toSet(),
                                            searchQuery = searchQuery,
                                            librarySort = librarySort,
                                            activityStats = activityStats,
                                            isOffline = isOffline,
                                            downloadedCollectionIds = downloadedCollectionIds,
                                            localPlaylistIds = localPlaylistIds,
                                            onNewPlaylist = onNewPlaylist,
                                            onImportSpotifyPlaylist = onImportSpotifyPlaylist,
                                            onImportCsvPlaylist = onImportCsvPlaylist,
                                            onOpenSpotify = onOpenSpotify,
                                            onShelfItemClick = onShelfItemClick,
                                            onShelfItemLongPress = onShelfItemLongPress,
                                            sharedTransitionScope = this@SharedTransitionLayout,
                                            animatedVisibilityScope = this@AnimatedContent,
                                            reduceAnimation = reduceAnimation,
                                            emptyNonSpotifyContent = {
                                                item(key = "empty_playlists") {
                                                    MessageState(
                                                        state.message,
                                                        actionLabel = stringResource(Res.string.retry),
                                                        onAction = onRetry,
                                                    )
                                                }
                                            },
                                        )
                                    }
                                    LibraryFilter.ALBUMS -> {
                                        val deviceAlbums = orderedDeviceItems.filter {
                                            val id = it.browseId
                                            !id.isNullOrBlank() && !isDevicePlaylistItem(it, localPlaylistIds)
                                        }
                                        val offlineAlbums = projectLibraryAlbums(
                                            deviceAlbums = deviceAlbums,
                                            remoteAlbums = emptyList(),
                                            isOffline = isOffline,
                                            downloadedCollectionIds = downloadedCollectionIds,
                                            localPlaylistIds = localPlaylistIds,
                                            searchQuery = searchQuery,
                                            librarySort = librarySort,
                                            pinnedPlaylists = pinnedPlaylists.toSet(),
                                            activityStats = activityStats,
                                        )

                                        if (offlineAlbums.isNotEmpty()) {
                                            renderProjectedLibraryItems(
                                                columns = columns,
                                                richArtwork = richLibraryCards,
                                                items = offlineAlbums,
                                                viewMode = mode,
                                                pinnedPlaylists = pinnedPlaylists.toSet(),
                                                onShelfItemClick = onShelfItemClick,
                                                onShelfItemLongPress = onShelfItemLongPress,
                                                sharedTransitionScope = this@SharedTransitionLayout,
                                                animatedVisibilityScope = this@AnimatedContent,
                                                reduceAnimation = reduceAnimation,
                                            )
                                        } else {
                                            item(key = "empty_albums") {
                                                MessageState(
                                                    state.message,
                                                    actionLabel = stringResource(Res.string.retry),
                                                    onAction = onRetry,
                                                )
                                            }
                                        }
                                    }
                                    LibraryFilter.ALL -> {
                                        val rawOfflineItems = if (isYtmOnly) {
                                            scopedDeviceItems
                                        } else {
                                            links.map { it.item } + scopedDeviceItems
                                        }.distinctBy { normalizeCollectionBrowseId(it.browseId, localPlaylistIds) ?: it.title }
                                        val offlineItems = projectLibraryItems(
                                            items = rawOfflineItems,
                                            isOffline = isOffline,
                                            downloadedCollectionIds = downloadedCollectionIds,
                                            localPlaylistIds = localPlaylistIds,
                                            searchQuery = searchQuery,
                                            librarySort = librarySort,
                                            pinnedPlaylists = pinnedPlaylists.toSet(),
                                            deviceItemsForInference = scopedDeviceItems,
                                            activityStats = activityStats,
                                        )
                                        if (offlineItems.isNotEmpty() && searchQuery.isBlank()) {
                                            val offlinePlaylists = scopedDeviceItems.count { isDevicePlaylistItem(it, localPlaylistIds) }
                                            val offlineAlbums = orderedDeviceItems.count {
                                                val id = it.browseId
                                                !id.isNullOrBlank() && !isDevicePlaylistItem(it, localPlaylistIds)
                                            }
                                            renderCalmAllView(
                                                heroItems = offlineItems.take(6),
                                                recentItems = offlineItems,
                                                pinnedPlaylists = pinnedPlaylists.toSet(),
                                                playlistsCount = offlinePlaylists,
                                                artistsCount = 0,
                                                albumsCount = offlineAlbums,
                                                likedMusicItem = null,
                                                sourceLinks = if (isYtmOnly) emptyList() else links,
                                                spotifyConnected = scopedSpotifyConnected,
                                                showReplayRow = showReplayRow && onOpenReplay != null,
                                                onSelectFilter = updateSelectedFilter,
                                                onShelfItemClick = onShelfItemClick,
                                                onShelfItemLongPress = onShelfItemLongPress,
                                                onOpenSpotify = onOpenSpotify,
                                                onOpenReplay = onOpenReplay,
                                                reduceAnimation = reduceAnimation,
                                            )
                                        } else if (offlineItems.isNotEmpty()) {
                                            renderProjectedLibraryItems(
                                                columns = columns,
                                                richArtwork = richLibraryCards,
                                                items = offlineItems,
                                                viewMode = mode,
                                                pinnedPlaylists = pinnedPlaylists.toSet(),
                                                onShelfItemClick = onShelfItemClick,
                                                onShelfItemLongPress = onShelfItemLongPress,
                                                sharedTransitionScope = this@SharedTransitionLayout,
                                                animatedVisibilityScope = this@AnimatedContent,
                                                reduceAnimation = reduceAnimation,
                                            )
                                        } else {
                                            item(key = "offline_empty") {
                                                MessageState(
                                                    state.message,
                                                    actionLabel = stringResource(Res.string.retry),
                                                    onAction = onRetry,
                                                )
                                            }
                                        }
                                    }
                                    else -> {
                                        item(key = "offline_artists") {
                                            MessageState(
                                                state.message,
                                                actionLabel = stringResource(Res.string.retry),
                                                onAction = onRetry,
                                            )
                                        }
                                    }
                                }
                            }
                            is UiState.Success -> {
                                val shelves = state.data.shelves

                                when (selectedFilter) {
                                LibraryFilter.ALL -> {
                                    // Quick links also include the cache when its Storage switch is on.
                                    val likedMusicItem = shelves.flatMap { it.items }.firstOrNull {
                                        it.browseId == "VLLM" || it.browseId == "LM" ||
                                            it.title.equals("Liked Music", ignoreCase = true) ||
                                            it.title.equals("Liked Songs", ignoreCase = true)
                                    } ?: ShelfItem(
                                        title = "Liked Music",
                                        subtitle = "Auto playlist",
                                        thumbnailUrl = null,
                                        videoId = null,
                                        browseId = YtMusicRepository.LIKED_MUSIC,
                                    )

                                    val quickItems = if (isYtmOnly) {
                                        listOf(likedMusicItem)
                                    } else {
                                        val onDeviceItem = links.firstOrNull { it.item.browseId == "local:on_device" }?.item
                                        val cachedSongsItem = links.firstOrNull { it.item.browseId == "local:cache" }?.item
                                        if (onDeviceItem != null) {
                                            listOfNotNull(likedMusicItem, onDeviceItem, cachedSongsItem)
                                        } else {
                                            val downloadsItem = links.firstOrNull { it.item.browseId == "local:downloads" }?.item
                                                ?: ShelfItem(
                                                    title = downloadedLabel,
                                                    subtitle = "",
                                                    thumbnailUrl = null,
                                                    videoId = null,
                                                    browseId = "local:downloads",
                                                )

                                            val localMusicItem = links.firstOrNull { it.item.browseId == "local:all" }?.item
                                                ?: ShelfItem(
                                                    title = "Local Music",
                                                    subtitle = "",
                                                    thumbnailUrl = null,
                                                    videoId = null,
                                                    browseId = "local:all",
                                                )

                                            listOfNotNull(likedMusicItem, downloadsItem, localMusicItem, cachedSongsItem)
                                        }
                                    }
                                    val allProjection = projectLibraryAllItems(
                                        quickItems = quickItems,
                                        shelves = shelves,
                                        deviceItems = scopedDeviceItems,
                                        playlistsShelfTitle = PLAYLISTS,
                                        isOffline = isOffline,
                                        downloadedCollectionIds = downloadedCollectionIds,
                                        localPlaylistIds = localPlaylistIds,
                                        searchQuery = searchQuery,
                                        librarySort = librarySort,
                                        pinnedPlaylists = pinnedPlaylists.toSet(),
                                        activityStats = activityStats,
                                    )

                                    if (searchQuery.isNotBlank()) {
                                        val searchResults = (allProjection.quickItems + allProjection.recentItems)
                                            .distinctBy { normalizeCollectionBrowseId(it.item.browseId, localPlaylistIds) ?: it.item.title }
                                        if (searchResults.isEmpty()) {
                                            item(key = "empty_all_search", contentType = LazyContent.MESSAGE) {
                                                MessageState(message = "No library items match your search")
                                            }
                                        } else {
                                            renderProjectedLibraryItems(
                                                columns = columns,
                                                richArtwork = richLibraryCards,
                                                items = searchResults,
                                                viewMode = mode,
                                                pinnedPlaylists = pinnedPlaylists.toSet(),
                                                onShelfItemClick = onShelfItemClick,
                                                onShelfItemLongPress = onShelfItemLongPress,
                                                keyPrefix = "search:",
                                                sharedTransitionScope = this@SharedTransitionLayout,
                                                animatedVisibilityScope = this@AnimatedContent,
                                                reduceAnimation = reduceAnimation,
                                            )
                                        }
                                    } else {
                                        val playlistShelfCount = shelves.firstOrNull {
                                            it.title == PLAYLISTS || it.title.equals("Playlists", ignoreCase = true)
                                        }?.items.orEmpty().size +
                                            scopedDeviceItems.count { isDevicePlaylistItem(it, localPlaylistIds) } +
                                            scopedSpotifyPlaylists.size
                                        val artistShelfCount = shelves.filter {
                                            it.title.equals("Artists", ignoreCase = true) ||
                                                it.title.equals("Subscriptions", ignoreCase = true)
                                        }.flatMap { it.items }.distinctBy { it.browseId ?: it.title }.size
                                        val albumShelfCount = shelves.firstOrNull {
                                            it.title.equals("Albums", ignoreCase = true)
                                        }?.items.orEmpty().size +
                                            orderedDeviceItems.count {
                                                val id = it.browseId
                                                !id.isNullOrBlank() && !isDevicePlaylistItem(it, localPlaylistIds)
                                            }
                                        val artistShelfItems = shelves.filter {
                                            it.title.equals("Artists", ignoreCase = true) ||
                                                it.title.equals("Subscriptions", ignoreCase = true)
                                        }.flatMap { it.items }
                                            .distinctBy { it.browseId ?: it.title }
                                            .map { item ->
                                                val typed = if (item.browseType == null || item.browseType == BrowseType.OTHER) {
                                                    item.copy(browseType = BrowseType.ARTIST)
                                                } else item
                                                ProjectedLibraryItem(
                                                    item = typed,
                                                    metadata = classifyLibraryItem(
                                                        item = typed,
                                                        isOffline = isOffline,
                                                        downloadedCollectionIds = downloadedCollectionIds,
                                                        localPlaylistIds = localPlaylistIds,
                                                        deviceItems = scopedDeviceItems,
                                                    ),
                                                )
                                            }
                                        val isLikedCandidate: (ProjectedLibraryItem) -> Boolean = {
                                            it.item.browseId == likedMusicItem.browseId ||
                                                it.item.browseId == "VLLM" ||
                                                it.item.browseId == "LM" ||
                                                it.item.title.equals("Liked Music", ignoreCase = true) ||
                                                it.item.title.equals("Liked Songs", ignoreCase = true)
                                        }
                                        val primaryHeroes = (allProjection.recentItems + allProjection.quickItems)
                                            .filterNot(isLikedCandidate)
                                            .distinctBy { normalizeCollectionBrowseId(it.item.browseId, localPlaylistIds) ?: it.item.title }
                                        val topArtists = artistShelfItems
                                            .filter { !it.item.thumbnailUrl.isNullOrBlank() }
                                            .take(2)
                                        val mixedHeroes = buildList {
                                            // Interleave up to 2 circular artist avatars with recent albums/playlists for visual rhythm.
                                            val nonArtists = primaryHeroes.filterNot { isArtistItem(it.item) }
                                            topArtists.getOrNull(0)?.let(::add)
                                            addAll(nonArtists.take(2))
                                            topArtists.getOrNull(1)?.let(::add)
                                            addAll(nonArtists.drop(2))
                                            addAll(primaryHeroes)
                                        }
                                            .distinctBy { normalizeCollectionBrowseId(it.item.browseId, localPlaylistIds) ?: it.item.title }
                                            .take(6)
                                        val heroCandidates = if (mixedHeroes.size >= 6) {
                                            mixedHeroes
                                        } else {
                                            val likedHero = allProjection.quickItems.firstOrNull(isLikedCandidate)
                                                ?: ProjectedLibraryItem(
                                                    item = likedMusicItem,
                                                    metadata = classifyLibraryItem(
                                                        item = likedMusicItem,
                                                        isOffline = isOffline,
                                                        downloadedCollectionIds = downloadedCollectionIds,
                                                        localPlaylistIds = localPlaylistIds,
                                                        deviceItems = scopedDeviceItems,
                                                    ),
                                                )
                                            (mixedHeroes + likedHero)
                                                .distinctBy { normalizeCollectionBrowseId(it.item.browseId, localPlaylistIds) ?: it.item.title }
                                                .take(6)
                                        }

                                        val allCatalogPool = (allProjection.recentItems + allProjection.quickItems + artistShelfItems)
                                            .distinctBy { normalizeCollectionBrowseId(it.item.browseId, localPlaylistIds) ?: it.item.title }
                                        val recentlyPlayedItems = allCatalogPool
                                            .mapNotNull { projected ->
                                                val key = projected.item.browseId ?: return@mapNotNull null
                                                val lastPlayed = activityStats.collections[key]?.lastPlayedAt ?: 0L
                                                if (lastPlayed > 0L) projected to lastPlayed else null
                                            }
                                            .sortedByDescending { it.second }
                                            .map { it.first }
                                            .take(16)
                                        val mostPlayedItems = allCatalogPool
                                            .mapNotNull { projected ->
                                                val key = projected.item.browseId ?: return@mapNotNull null
                                                val plays = activityStats.collections[key]?.playCount ?: 0
                                                if (plays > 0) projected to plays else null
                                            }
                                            .sortedByDescending { it.second }
                                            .map { it.first }
                                            .take(16)

                                        renderCalmAllView(
                                            heroItems = heroCandidates,
                                            recentlyPlayedItems = recentlyPlayedItems,
                                            recentItems = allProjection.recentItems,
                                            mostPlayedItems = mostPlayedItems,
                                            pinnedPlaylists = pinnedPlaylists.toSet(),
                                            playlistsCount = playlistShelfCount,
                                            artistsCount = artistShelfCount,
                                            albumsCount = albumShelfCount,
                                            likedMusicItem = likedMusicItem,
                                            sourceLinks = if (isYtmOnly) emptyList() else links,
                                            spotifyConnected = scopedSpotifyConnected,
                                            showReplayRow = showReplayRow && onOpenReplay != null,
                                            onSelectFilter = updateSelectedFilter,
                                            onShelfItemClick = onShelfItemClick,
                                            onShelfItemLongPress = onShelfItemLongPress,
                                            onOpenSpotify = onOpenSpotify,
                                            onOpenReplay = onOpenReplay,
                                            reduceAnimation = reduceAnimation,
                                        )
                                    }
                                    }

                                    LibraryFilter.PLAYLISTS -> {
                                        val devicePlaylists = scopedDeviceItems.filter {
                                            isDevicePlaylistItem(it, localPlaylistIds)
                                        }
                                        val playlistShelf = shelves.firstOrNull {
                                            it.title == PLAYLISTS || it.title.equals("Playlists", ignoreCase = true)
                                        }
                                        val remotePlaylists = playlistShelf?.let { shelf ->
                                            shelf.copy(items = shelf.items.withCloudDateOrder(librarySort)).pinnedFirst(pinnedPlaylists).items
                                        }.orEmpty()

                                        renderPlaylistsSection(
                                            columns = columns,
                                            richArtwork = richLibraryCards,
                                            devicePlaylists = devicePlaylists,
                                            remotePlaylists = remotePlaylists,
                                            spotifyPlaylists = scopedSpotifyPlaylists,
                                            spotifyConnected = scopedSpotifyConnected,
                                            spotifyLoading = spotifyLoading,
                                            playlistSourceFilter = effectivePlaylistSource,
                                            viewMode = mode,
                                            pinnedPlaylists = pinnedPlaylists.toSet(),
                                            searchQuery = searchQuery,
                                            librarySort = librarySort,
                                            activityStats = activityStats,
                                            isOffline = isOffline,
                                            downloadedCollectionIds = downloadedCollectionIds,
                                            localPlaylistIds = localPlaylistIds,
                                            onNewPlaylist = onNewPlaylist,
                                            onImportSpotifyPlaylist = onImportSpotifyPlaylist,
                                            onImportCsvPlaylist = onImportCsvPlaylist,
                                            onOpenSpotify = onOpenSpotify,
                                            onShelfItemClick = onShelfItemClick,
                                            onShelfItemLongPress = onShelfItemLongPress,
                                            sharedTransitionScope = this@SharedTransitionLayout,
                                            animatedVisibilityScope = this@AnimatedContent,
                                            reduceAnimation = reduceAnimation,
                                            emptyNonSpotifyContent = {
                                                item(key = "empty_playlists") {
                                                    MessageState(
                                                        message = if (searchQuery.isNotBlank()) "No playlists match your search" else "No playlists yet",
                                                    )
                                                }
                                            },
                                        )
                                    }

                                    LibraryFilter.ALBUMS -> {
                                        val deviceAlbums = orderedDeviceItems.filter {
                                            val id = it.browseId
                                            !id.isNullOrBlank() && !isDevicePlaylistItem(it, localPlaylistIds)
                                        }
                                        val albumShelf = shelves.firstOrNull {
                                            it.title.equals("Albums", ignoreCase = true)
                                        }
                                        val remoteAlbums = albumShelf?.items.orEmpty().withCloudDateOrder(librarySort)
                                        val albums = projectLibraryAlbums(
                                            deviceAlbums = deviceAlbums,
                                            remoteAlbums = remoteAlbums,
                                            isOffline = isOffline,
                                            downloadedCollectionIds = downloadedCollectionIds,
                                            localPlaylistIds = localPlaylistIds,
                                            searchQuery = searchQuery,
                                            librarySort = librarySort,
                                            pinnedPlaylists = pinnedPlaylists.toSet(),
                                            activityStats = activityStats,
                                        )

                                        if (albums.isEmpty()) {
                                            item(key = "empty_albums") {
                                                MessageState(
                                                    message = if (searchQuery.isNotBlank()) "No albums match your search" else "No saved albums yet",
                                                )
                                            }
                                        } else {
                                            renderProjectedLibraryItems(
                                                columns = columns,
                                                richArtwork = richLibraryCards,
                                                items = albums,
                                                viewMode = mode,
                                                pinnedPlaylists = pinnedPlaylists.toSet(),
                                                onShelfItemClick = onShelfItemClick,
                                                onShelfItemLongPress = onShelfItemLongPress,
                                                sharedTransitionScope = this@SharedTransitionLayout,
                                                animatedVisibilityScope = this@AnimatedContent,
                                                reduceAnimation = reduceAnimation,
                                            )
                                        }
                                    }

                                    LibraryFilter.ARTISTS -> {
                                        val artistShelves = shelves.filter {
                                            it.title.equals("Artists", ignoreCase = true) ||
                                                it.title.equals("Subscriptions", ignoreCase = true)
                                        }
                                        val rawArtists = artistShelves.flatMap { it.items }
                                            .distinctBy { it.browseId ?: it.title }
                                        val artists = projectLibraryArtists(
                                            items = rawArtists,
                                            isOffline = isOffline,
                                            downloadedCollectionIds = downloadedCollectionIds,
                                            localPlaylistIds = localPlaylistIds,
                                            searchQuery = searchQuery,
                                            artistSort = artistSort,
                                            deviceItemsForInference = orderedDeviceItems,
                                            activityStats = activityStats,
                                        )

                                        if (artists.isEmpty()) {
                                            item(key = "empty_artists") {
                                                MessageState(
                                                    message = if (searchQuery.isNotBlank()) "No artists match your search" else "No subscribed artists yet",
                                                )
                                            }
                                        } else {
                                            renderProjectedLibraryItems(
                                                columns = columns,
                                                richArtwork = richLibraryCards,
                                                items = artists,
                                                viewMode = mode,
                                                pinnedPlaylists = pinnedPlaylists.toSet(),
                                                onShelfItemClick = onShelfItemClick,
                                                onShelfItemLongPress = onShelfItemLongPress,
                                                sharedTransitionScope = this@SharedTransitionLayout,
                                                animatedVisibilityScope = this@AnimatedContent,
                                                reduceAnimation = reduceAnimation,
                                            )
                                        }
                                    }

                                    LibraryFilter.DOWNLOADS -> {
                                        val rawDownloads = (links.map { it.item } + orderedDeviceItems)
                                            .distinctBy { normalizeCollectionBrowseId(it.browseId, localPlaylistIds) ?: it.title }
                                        val downloadItems = projectLibraryItems(
                                            items = rawDownloads,
                                            isOffline = isOffline,
                                            downloadedCollectionIds = downloadedCollectionIds,
                                            localPlaylistIds = localPlaylistIds,
                                            searchQuery = searchQuery,
                                            librarySort = librarySort,
                                            pinnedPlaylists = pinnedPlaylists.toSet(),
                                            deviceItemsForInference = orderedDeviceItems,
                                            activityStats = activityStats,
                                        )

                                        if (downloadItems.isEmpty()) {
                                            item(key = "empty_downloads") {
                                                MessageState(
                                                    message = if (searchQuery.isNotBlank()) "No downloads match your search" else "No downloaded music on this device",
                                                )
                                            }
                                        } else {
                                            renderProjectedLibraryItems(
                                                columns = columns,
                                                richArtwork = richLibraryCards,
                                                items = downloadItems,
                                                viewMode = mode,
                                                pinnedPlaylists = pinnedPlaylists.toSet(),
                                                onShelfItemClick = onShelfItemClick,
                                                onShelfItemLongPress = onShelfItemLongPress,
                                                sharedTransitionScope = this@SharedTransitionLayout,
                                                animatedVisibilityScope = this@AnimatedContent,
                                                reduceAnimation = reduceAnimation,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Real-time search field matching LocalMusicScreen with clear button, view switcher (Grid/List),
 * and sort dropdown menu.
 */
@Composable
private fun LibrarySearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    sortOrder: LibrarySort,
    onSortOrderChange: (LibrarySort) -> Unit,
    artistSortOrder: ArtistSort = ArtistSort.DEFAULT,
    onArtistSortOrderChange: (ArtistSort) -> Unit = {},
    viewMode: LibraryViewMode,
    onViewModeToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var sortMenuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = PAGE_GUTTER, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, remember { SquirclePillShape() })
                .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(
                        text = stringResource(Res.string.library_search_hint),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onBackground,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (query.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable { onQueryChange("") },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = stringResource(Res.string.clear_search),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Spacer(Modifier.width(4.dp))
            }
        }
        Row(
            modifier = Modifier.background(MaterialTheme.colorScheme.surfaceVariant, remember { SquirclePillShape() }),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onViewModeToggle, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = if (viewMode == LibraryViewMode.GRID) BitChordIcons.ListView else BitChordIcons.GridView,
                    contentDescription = stringResource(
                        if (viewMode == LibraryViewMode.GRID) Res.string.switch_to_list_view else Res.string.switch_to_grid_view,
                    ),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp),
                )
            }
            Box {
                IconButton(onClick = { sortMenuOpen = true }, modifier = Modifier.size(48.dp)) {
                    Icon(
                        Icons.Rounded.Sort,
                        contentDescription = stringResource(Res.string.sort_library),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp),
                    )
                }
                LibrarySortMenu(
                    expanded = sortMenuOpen,
                    selected = sortOrder,
                    onSelect = onSortOrderChange,
                    onDismiss = { sortMenuOpen = false },
                )
            }
        }
    }
}

/**
 * ChordPlay v2 subtle frosted surface modifier for Calm Hybrid pills and grouped cards.
 * Uses a translucent tinted fill, top specular sheen gradient, and a 1.dp directional rim.
 */
@Composable
private fun Modifier.calmFrostedSurface(
    shape: Shape,
    active: Boolean = false,
): Modifier {
    val scheme = MaterialTheme.colorScheme
    val isLight = scheme.surface.luminance() > 0.5f
    val cornerShape = shape as? androidx.compose.foundation.shape.CornerBasedShape
    val chromeMod = if (cornerShape != null) {
        AppUi.hostOrNull?.chromeSurfaceModifier(
            shape = cornerShape,
            accentColor = if (active) scheme.primary else null,
            active = active,
            isContainer = shape != CircleShape,
        )
    } else {
        null
    }
    if (chromeMod != null) {
        return this.then(chromeMod)
    }
    val fill = when {
        active -> scheme.primary.copy(alpha = if (isLight) 0.16f else 0.24f)
        isLight -> Color.Black.copy(alpha = 0.05f)
        else -> Color.White.copy(alpha = 0.08f)
    }
    val sheen = Brush.verticalGradient(
        0f to Color.White.copy(alpha = if (isLight) 0.36f else 0.11f),
        0.55f to Color.White.copy(alpha = if (isLight) 0.06f else 0.02f),
        1f to Color.Transparent,
    )
    val rim = when {
        active -> Brush.verticalGradient(
            listOf(
                scheme.primary.copy(alpha = 0.65f),
                scheme.primary.copy(alpha = 0.35f),
            ),
        )
        isLight -> Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.65f),
                Color.Black.copy(alpha = 0.08f),
            ),
        )
        else -> Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.18f),
                Color.White.copy(alpha = 0.06f),
            ),
        )
    }
    return this
        .clip(shape)
        .background(fill, shape)
        .background(sheen, shape)
        .border(width = 1.dp, brush = rim, shape = shape)
}

/**
 * Calm Hybrid top control strip:
 * - Row 1: Horizontal frosted filter pills (`All`, `Playlists`, `Artists`, `Albums`, `Downloads`).
 * - Optional inline playlist source sub-filter chips when `Playlists` is selected.
 * - Row 2: Compact action bar (`+ New`, `Import` dropdown, trailing circular `Search` toggle and `Sort/View` menu).
 * - Expandable inline frosted search field.
 */
@Composable
private fun LibraryCalmControlStrip(
    selectedFilter: LibraryFilter,
    playlistSourceFilter: PlaylistSourceFilter,
    allowPlaylistSourceSubFilters: Boolean,
    query: String,
    searchExpanded: Boolean,
    onToggleSearch: () -> Unit,
    onQueryChange: (String) -> Unit,
    sortOrder: LibrarySort,
    onSortOrderChange: (LibrarySort) -> Unit,
    artistSortOrder: ArtistSort = ArtistSort.DEFAULT,
    onArtistSortOrderChange: (ArtistSort) -> Unit = {},
    viewMode: LibraryViewMode,
    onViewModeToggle: () -> Unit,
    onNewPlaylist: () -> Unit,
    onImportSpotifyPlaylist: (() -> Unit)?,
    onImportCsvPlaylist: (() -> Unit)?,
    reduceAnimation: Boolean,
    onFilterSelect: (LibraryFilter) -> Unit,
    onPlaylistSourceSelect: (PlaylistSourceFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val isLight = scheme.surface.luminance() > 0.5f
    var sortMenuOpen by remember { mutableStateOf(false) }
    var importMenuOpen by remember { mutableStateOf(false) }

    val orderedFilters = remember {
        listOf(
            LibraryFilter.ALL,
            LibraryFilter.PLAYLISTS,
            LibraryFilter.ARTISTS,
            LibraryFilter.ALBUMS,
            LibraryFilter.DOWNLOADS,
        )
    }
    val allLabel = stringResource(Res.string.library_filter_all)
    val playlistsLabel = stringResource(Res.string.playlists)
    val artistsLabel = stringResource(Res.string.artists)
    val albumsLabel = stringResource(Res.string.albums)
    val downloadsLabel = LibraryFilter.DOWNLOADS.label
    val onDeviceLabel = stringResource(Res.string.library_filter_on_device)
    val localLabel = stringResource(Res.string.library_badge_local)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Row 1: Horizontal frosted filter pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = PAGE_GUTTER),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            orderedFilters.forEach { filter ->
                val isSelected = filter == selectedFilter
                val label = when (filter) {
                    LibraryFilter.ALL -> allLabel
                    LibraryFilter.PLAYLISTS -> playlistsLabel
                    LibraryFilter.ARTISTS -> artistsLabel
                    LibraryFilter.ALBUMS -> albumsLabel
                    LibraryFilter.DOWNLOADS -> downloadsLabel
                }
                Box(
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .calmFrostedSurface(shape = CircleShape, active = isSelected)
                        .clickable { onFilterSelect(filter) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = if (isSelected) {
                            if (scheme.primary.luminance() > 0.45f) Color(0xFF141414) else Color.White
                        } else {
                            scheme.onSurfaceVariant
                        },
                        maxLines = 1,
                    )
                }
            }
        }

        // Optional playlist source sub-filters when Playlists is active
        AnimatedVisibility(
            visible = allowPlaylistSourceSubFilters && selectedFilter == LibraryFilter.PLAYLISTS,
            enter = if (reduceAnimation) EnterTransition.None else fadeIn(tween(180)) + expandVertically(tween(200)),
            exit = if (reduceAnimation) ExitTransition.None else fadeOut(tween(140)) + shrinkVertically(tween(180)),
        ) {
            val subFilters = listOf(
                PlaylistSourceFilter.ALL to allLabel,
                PlaylistSourceFilter.YOUTUBE to PlaylistSourceFilter.YOUTUBE.label,
                PlaylistSourceFilter.ON_DEVICE to onDeviceLabel,
                PlaylistSourceFilter.LOCAL to localLabel,
                PlaylistSourceFilter.SPOTIFY to PlaylistSourceFilter.SPOTIFY.label,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = PAGE_GUTTER),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                subFilters.forEach { (source, label) ->
                    val selected = playlistSourceFilter == source
                    Box(
                        modifier = Modifier
                            .heightIn(min = 32.dp)
                            .calmFrostedSurface(shape = CircleShape, active = selected)
                            .clickable { onPlaylistSourceSelect(source) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = if (selected) {
                                if (scheme.primary.luminance() > 0.45f) Color(0xFF141414) else Color.White
                            } else {
                                scheme.onSurfaceVariant
                            },
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // Row 2: Compact action bar (New, Import, trailing Search toggle + Sort/View menu)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PAGE_GUTTER),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .height(38.dp)
                    .calmFrostedSurface(shape = CircleShape)
                    .clickable(onClick = onNewPlaylist)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    tint = scheme.onBackground,
                    modifier = Modifier.size(17.dp),
                )
                Text(
                    text = "New",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                    color = scheme.onBackground,
                    maxLines = 1,
                )
            }

            if (onImportSpotifyPlaylist != null || onImportCsvPlaylist != null) {
                Box {
                    Row(
                        modifier = Modifier
                            .height(38.dp)
                            .calmFrostedSurface(shape = CircleShape)
                            .clickable { importMenuOpen = true }
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.UploadFile,
                            contentDescription = null,
                            tint = scheme.onBackground,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Import",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                            color = scheme.onBackground,
                            maxLines = 1,
                        )
                    }
                    DropdownMenu(
                        expanded = importMenuOpen,
                        onDismissRequest = { importMenuOpen = false },
                        shape = MaterialTheme.shapes.extraLarge,
                        containerColor = lerp(scheme.surface, scheme.surfaceVariant, 0.72f),
                        tonalElevation = 0.dp,
                    ) {
                        if (onImportSpotifyPlaylist != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.import_spotify)) },
                                onClick = {
                                    importMenuOpen = false
                                    onImportSpotifyPlaylist()
                                },
                            )
                        }
                        if (onImportCsvPlaylist != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.import_csv)) },
                                onClick = {
                                    importMenuOpen = false
                                    onImportCsvPlaylist()
                                },
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            val searchActive = searchExpanded || query.isNotBlank()
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onToggleSearch),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .calmFrostedSurface(shape = CircleShape, active = searchActive),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (searchActive) Icons.Rounded.Close else Icons.Rounded.Search,
                        contentDescription = if (searchActive) {
                            stringResource(Res.string.clear_search)
                        } else {
                            stringResource(Res.string.library_search_hint)
                        },
                        tint = if (searchActive) {
                            if (scheme.primary.luminance() > 0.45f) Color(0xFF141414) else Color.White
                        } else {
                            scheme.onBackground
                        },
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Box {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable { sortMenuOpen = !sortMenuOpen },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .calmFrostedSurface(shape = CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sort,
                            contentDescription = stringResource(Res.string.sort_library),
                            tint = scheme.onBackground,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                if (selectedFilter == LibraryFilter.ARTISTS) {
                    ArtistSortMenu(
                        expanded = sortMenuOpen,
                        selected = artistSortOrder,
                        onSelect = onArtistSortOrderChange,
                        viewMode = viewMode,
                        onViewModeToggle = onViewModeToggle,
                        onDismiss = { sortMenuOpen = false },
                    )
                } else {
                    LibrarySortMenu(
                        expanded = sortMenuOpen,
                        selected = sortOrder,
                        onSelect = onSortOrderChange,
                        viewMode = viewMode,
                        onViewModeToggle = onViewModeToggle,
                        onDismiss = { sortMenuOpen = false },
                    )
                }
            }
        }

        // Expandable inline frosted search field
        AnimatedVisibility(
            visible = searchExpanded || query.isNotBlank(),
            enter = if (reduceAnimation) EnterTransition.None else fadeIn(tween(180)) + expandVertically(tween(200)),
            exit = if (reduceAnimation) ExitTransition.None else fadeOut(tween(140)) + shrinkVertically(tween(180)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PAGE_GUTTER)
                    .heightIn(min = 44.dp)
                    .calmFrostedSurface(shape = CircleShape)
                    .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.Search,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = stringResource(Res.string.library_search_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = scheme.onBackground,
                        ),
                        cursorBrush = SolidColor(scheme.primary),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable { onQueryChange("") },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = stringResource(Res.string.clear_search),
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Calm Hybrid 3-beat `All` view inside a [LazyListScope]:
 * 1. 3x2 Pinned & Recent Hero Grid
 * 2. Single frosted grouped category card (Playlists, Artists, Albums, Songs/Liked, On-Device & Sources, Replay)
 * 3. `Recently Added` horizontal scrolling shelf
 */
private fun LazyListScope.renderCalmAllView(
    heroItems: List<ProjectedLibraryItem>,
    recentlyPlayedItems: List<ProjectedLibraryItem> = emptyList(),
    recentItems: List<ProjectedLibraryItem>,
    mostPlayedItems: List<ProjectedLibraryItem> = emptyList(),
    pinnedPlaylists: Set<String>,
    playlistsCount: Int,
    artistsCount: Int,
    albumsCount: Int,
    likedMusicItem: ShelfItem?,
    sourceLinks: List<LibraryLink>,
    spotifyConnected: Boolean,
    showReplayRow: Boolean,
    onSelectFilter: (LibraryFilter) -> Unit,
    onShelfItemClick: (ShelfItem) -> Unit,
    onShelfItemLongPress: (ShelfItem) -> Unit,
    onOpenSpotify: (() -> Unit)?,
    onOpenReplay: (() -> Unit)?,
    reduceAnimation: Boolean,
) {
    if (heroItems.isNotEmpty()) {
        item(key = "calm_hero_grid", contentType = LazyContent.HERO_SHELF) {
            LibraryHeroGrid(
                items = heroItems,
                pinnedPlaylists = pinnedPlaylists,
                onClick = onShelfItemClick,
                onLongPress = onShelfItemLongPress,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PAGE_GUTTER)
                    .padding(top = 4.dp, bottom = 14.dp),
            )
        }
    }

    item(key = "calm_category_card", contentType = LazyContent.BROWSE_ROW) {
        LibraryGroupedCategoryCard(
            playlistsCount = playlistsCount,
            artistsCount = artistsCount,
            albumsCount = albumsCount,
            likedMusicItem = likedMusicItem,
            sourceLinks = sourceLinks,
            spotifyConnected = spotifyConnected,
            showReplayRow = showReplayRow,
            onSelectFilter = onSelectFilter,
            onShelfItemClick = onShelfItemClick,
            onOpenSpotify = onOpenSpotify,
            onOpenReplay = onOpenReplay,
            reduceAnimation = reduceAnimation,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 18.dp),
        )
    }

    if (recentlyPlayedItems.isNotEmpty()) {
        item(key = "calm_recently_played_shelf", contentType = LazyContent.RECENT_SHELF) {
            LibraryHorizontalShelf(
                title = "Recently Played",
                keyPrefix = "recently_played_shelf",
                items = recentlyPlayedItems.take(16),
                onClick = onShelfItemClick,
                onLongPress = onShelfItemLongPress,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 18.dp),
            )
        }
    }

    if (recentItems.isNotEmpty()) {
        item(key = "calm_recent_shelf", contentType = LazyContent.RECENT_SHELF) {
            LibraryHorizontalShelf(
                title = "Recently Added",
                keyPrefix = "recent_shelf",
                items = recentItems.take(16),
                onClick = onShelfItemClick,
                onLongPress = onShelfItemLongPress,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 18.dp),
            )
        }
    }

    if (mostPlayedItems.isNotEmpty()) {
        item(key = "calm_most_played_shelf", contentType = LazyContent.RECENT_SHELF) {
            LibraryHorizontalShelf(
                title = "Most Played",
                keyPrefix = "most_played_shelf",
                items = mostPlayedItems.take(16),
                onClick = onShelfItemClick,
                onLongPress = onShelfItemLongPress,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
            )
        }
    }
}

@Composable
private fun LibraryHeroGrid(
    items: List<ProjectedLibraryItem>,
    pinnedPlaylists: Set<String>,
    onClick: (ShelfItem) -> Unit,
    onLongPress: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val isLight = scheme.surface.luminance() > 0.5f
    val hairlineColor = if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.12f)
    val rows = items.take(6).chunked(3)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                rowItems.forEach { projected ->
                    val item = projected.item
                    val isArtist = isArtistItem(item)
                    val isPinned = item.browseId != null && item.browseId in pinnedPlaylists
                    val shape = if (isArtist) CircleShape else RoundedCornerShape(14.dp)

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .longPressMenuClickable(
                                onClick = { onClick(item) },
                                onLongClick = { onLongPress(item) },
                            )
                            .contextClick { onLongPress(item) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(shape)
                                .background(scheme.surfaceVariant, shape)
                                .border(width = 1.dp, color = hairlineColor, shape = shape),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isArtist) {
                                ArtistAvatarThumbnail(item = item, modifier = Modifier.fillMaxSize())
                            } else {
                                ThumbnailContent(item = item)
                            }
                            if (isPinned) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.52f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = BitChordIcons.Pin,
                                        contentDescription = stringResource(Res.string.pinned),
                                        tint = Color.White,
                                        modifier = Modifier.size(11.dp),
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = scheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                        )
                    }
                }
                repeat(3 - rowItems.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun LibraryGroupedCategoryCard(
    playlistsCount: Int,
    artistsCount: Int,
    albumsCount: Int,
    likedMusicItem: ShelfItem?,
    sourceLinks: List<LibraryLink>,
    spotifyConnected: Boolean,
    showReplayRow: Boolean,
    onSelectFilter: (LibraryFilter) -> Unit,
    onShelfItemClick: (ShelfItem) -> Unit,
    onOpenSpotify: (() -> Unit)?,
    onOpenReplay: (() -> Unit)?,
    reduceAnimation: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val isLight = scheme.surface.luminance() > 0.5f
    val dividerColor = if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.10f)
    var sourcesExpanded by rememberSaveable { mutableStateOf(false) }

    val hasSpotifySource = spotifyConnected && onOpenSpotify != null
    val totalSources = sourceLinks.size + (if (hasSpotifySource) 1 else 0)

    // Clean, borderless Melo/Dial-style flat menu rows directly on the page background
    // so the middle section flows seamlessly between the 3x2 grid above and shelves below.
    Column(
        modifier = modifier.padding(vertical = 2.dp),
    ) {
        LibraryCategoryRow(
            icon = BitChordIcons.Playlist,
            label = stringResource(Res.string.playlists),
            count = playlistsCount.takeIf { it > 0 },
            onClick = { onSelectFilter(LibraryFilter.PLAYLISTS) },
        )
        LibraryCategoryRow(
            icon = Icons.Rounded.Person,
            label = stringResource(Res.string.artists),
            count = artistsCount.takeIf { it > 0 },
            onClick = { onSelectFilter(LibraryFilter.ARTISTS) },
        )
        LibraryCategoryRow(
            icon = Icons.Rounded.Album,
            label = stringResource(Res.string.albums),
            count = albumsCount.takeIf { it > 0 },
            onClick = { onSelectFilter(LibraryFilter.ALBUMS) },
        )
        if (likedMusicItem != null) {
            LibraryCategoryRow(
                icon = Icons.Rounded.Favorite,
                label = "Liked Music",
                count = null,
                onClick = { onShelfItemClick(likedMusicItem) },
            )
        }
        if (totalSources > 0) {
            LibraryCategoryRow(
                icon = Icons.Rounded.Storage,
                label = "On-Device & Sources",
                count = totalSources,
                expanded = if (totalSources > 1) sourcesExpanded else null,
                onClick = {
                    when {
                        totalSources == 1 && sourceLinks.size == 1 -> onShelfItemClick(sourceLinks.first().item)
                        totalSources == 1 && hasSpotifySource -> onOpenSpotify?.invoke()
                        else -> sourcesExpanded = !sourcesExpanded
                    }
                },
            )
            if (totalSources > 1) {
                AnimatedVisibility(
                    visible = sourcesExpanded,
                    enter = if (reduceAnimation) EnterTransition.None else fadeIn(tween(180)) + expandVertically(tween(200)),
                    exit = if (reduceAnimation) ExitTransition.None else fadeOut(tween(140)) + shrinkVertically(tween(180)),
                ) {
                    Column(modifier = Modifier.padding(start = 24.dp)) {
                        sourceLinks.forEach { link ->
                            LibraryCategoryRow(
                                icon = link.icon,
                                label = link.item.title,
                                count = null,
                                compact = true,
                                onClick = { onShelfItemClick(link.item) },
                            )
                        }
                        if (hasSpotifySource) {
                            LibraryCategoryRow(
                                icon = Icons.Rounded.LibraryMusic,
                                label = "Spotify",
                                count = null,
                                compact = true,
                                onClick = { onOpenSpotify?.invoke() },
                            )
                        }
                    }
                }
            }
        }
        if (showReplayRow && onOpenReplay != null) {
            LibraryCategoryRow(
                icon = Icons.Rounded.Cached,
                label = "Replay",
                count = null,
                onClick = onOpenReplay,
            )
        }
    }
}

@Composable
private fun LibraryCategoryRow(
    icon: ImageVector,
    label: String,
    count: Int?,
    expanded: Boolean? = null,
    compact: Boolean = false,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (compact) 46.dp else 52.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = PAGE_GUTTER, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = scheme.primary,
            modifier = Modifier.size(if (compact) 21.dp else 25.dp),
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = label,
            style = if (compact) {
                MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
            } else {
                MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
            },
            color = scheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (count != null) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant.copy(alpha = 0.80f),
                modifier = Modifier.padding(end = 6.dp),
            )
        }
        Icon(
            imageVector = when (expanded) {
                true -> Icons.Rounded.KeyboardArrowDown
                false -> Icons.AutoMirrored.Rounded.KeyboardArrowRight
                null -> Icons.AutoMirrored.Rounded.KeyboardArrowRight
            },
            contentDescription = null,
            tint = scheme.onSurfaceVariant.copy(alpha = 0.60f),
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun LibraryHorizontalShelf(
    title: String,
    keyPrefix: String,
    items: List<ProjectedLibraryItem>,
    onClick: (ShelfItem) -> Unit,
    onLongPress: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val isLight = scheme.surface.luminance() > 0.5f
    val hairlineColor = if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.12f)

    Column(modifier = modifier) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = scheme.onBackground,
            modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 8.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(
                items = items,
                key = { projected -> "$keyPrefix:${projected.item.browseId ?: projected.item.title}" },
            ) { projected ->
                val item = projected.item
                val isArtist = isArtistItem(item)
                val shape = if (isArtist) CircleShape else RoundedCornerShape(12.dp)
                Column(
                    modifier = Modifier
                        .width(134.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .longPressMenuClickable(
                            onClick = { onClick(item) },
                            onLongClick = { onLongPress(item) },
                        )
                        .contextClick { onLongPress(item) },
                ) {
                    Box(
                        modifier = Modifier
                            .size(134.dp)
                            .clip(shape)
                            .background(scheme.surfaceVariant, shape)
                            .border(width = 1.dp, color = hairlineColor, shape = shape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isArtist) {
                            ArtistAvatarThumbnail(item = item, modifier = Modifier.fillMaxSize())
                        } else {
                            ThumbnailContent(item = item)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = scheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitle = localizeCardSubtitle(item.subtitle)
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LibrarySortMenu(
    expanded: Boolean,
    selected: LibrarySort,
    onSelect: (LibrarySort) -> Unit,
    onDismiss: () -> Unit,
    viewMode: LibraryViewMode? = null,
    onViewModeToggle: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = lerp(scheme.surface, scheme.surfaceVariant, 0.72f),
        tonalElevation = 0.dp,
        modifier = Modifier.widthIn(min = 196.dp, max = 300.dp),
    ) {
        LibrarySort.entries.forEach { option ->
            val label = when (option) {
                LibrarySort.DEFAULT -> stringResource(Res.string.sort_default)
                LibrarySort.RECENTLY_PLAYED -> "Recently Played"
                LibrarySort.MOST_PLAYED -> "Most Played"
                LibrarySort.DATE_NEWEST -> stringResource(Res.string.sort_date_added)
                LibrarySort.DATE_OLDEST -> stringResource(Res.string.sort_date_added_oldest)
                LibrarySort.RECENTLY_MODIFIED -> "Recently Modified"
                LibrarySort.TITLE_ASC -> stringResource(Res.string.sort_title_ascending)
                LibrarySort.TITLE_DESC -> stringResource(Res.string.sort_title_descending)
            }
            DropdownMenuItem(
                text = { Text(label, style = MaterialTheme.typography.bodyLarge) },
                trailingIcon = if (option == selected) {
                    { Icon(Icons.Rounded.Check, contentDescription = null, tint = scheme.primary) }
                } else null,
                onClick = {
                    onSelect(option)
                    onDismiss()
                },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
        if (viewMode != null && onViewModeToggle != null) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = scheme.outlineVariant.copy(alpha = 0.5f),
                modifier = Modifier.padding(vertical = 4.dp),
            )
            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(
                            if (viewMode == LibraryViewMode.GRID) Res.string.switch_to_list_view
                            else Res.string.switch_to_grid_view,
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = if (viewMode == LibraryViewMode.GRID) BitChordIcons.ListView else BitChordIcons.GridView,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp),
                    )
                },
                onClick = {
                    onViewModeToggle()
                    onDismiss()
                },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }
}

@Composable
fun ArtistSortMenu(
    expanded: Boolean,
    selected: ArtistSort,
    onSelect: (ArtistSort) -> Unit,
    onDismiss: () -> Unit,
    viewMode: LibraryViewMode? = null,
    onViewModeToggle: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = lerp(scheme.surface, scheme.surfaceVariant, 0.72f),
        tonalElevation = 0.dp,
        modifier = Modifier.widthIn(min = 216.dp, max = 300.dp),
    ) {
        ArtistSort.entries.forEach { option ->
            val label = when (option) {
                ArtistSort.DEFAULT -> stringResource(Res.string.sort_default)
                ArtistSort.MOST_PLAYED -> "Most Played"
                ArtistSort.MOST_SONGS -> "Most Songs Listened"
                ArtistSort.RECENTLY_PLAYED -> "Recently Played"
                ArtistSort.TITLE_ASC -> stringResource(Res.string.sort_title_ascending)
                ArtistSort.TITLE_DESC -> stringResource(Res.string.sort_title_descending)
            }
            DropdownMenuItem(
                text = { Text(label, style = MaterialTheme.typography.bodyLarge) },
                trailingIcon = if (option == selected) {
                    { Icon(Icons.Rounded.Check, contentDescription = null, tint = scheme.primary) }
                } else null,
                onClick = {
                    onSelect(option)
                    onDismiss()
                },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
        if (viewMode != null && onViewModeToggle != null) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = scheme.outlineVariant.copy(alpha = 0.5f),
                modifier = Modifier.padding(vertical = 4.dp),
            )
            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(
                            if (viewMode == LibraryViewMode.GRID) Res.string.switch_to_list_view
                            else Res.string.switch_to_grid_view,
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = if (viewMode == LibraryViewMode.GRID) BitChordIcons.ListView else BitChordIcons.GridView,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp),
                    )
                },
                onClick = {
                    onViewModeToggle()
                    onDismiss()
                },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }
}

// YouTube Music returns separate shelves without item-level timestamps.
private fun List<ShelfItem>.withCloudDateOrder(sort: LibrarySort): List<ShelfItem> =
    if (sort == LibrarySort.DATE_OLDEST) asReversed() else this

private fun List<ShelfItem>.withDeviceDateOrder(sort: LibrarySort): List<ShelfItem> {
    val oldestFirst = compareBy<ShelfItem> { it.libraryAddedAt }
    val byDate = when (sort) {
        LibrarySort.DATE_NEWEST -> oldestFirst.reversed()
        LibrarySort.DATE_OLDEST -> oldestFirst
        else -> return this
    }
    return sortedWith(compareBy<ShelfItem> { it.libraryAddedAt == null }.then(byDate))
}

private sealed interface PlaylistGridSlot {
    val stableKey: String

    data class Action(
        override val stableKey: String,
        val content: @Composable (Modifier) -> Unit,
    ) : PlaylistGridSlot

    data class Item(
        override val stableKey: String,
        val projected: ProjectedLibraryItem,
    ) : PlaylistGridSlot
}

@OptIn(ExperimentalSharedTransitionApi::class)
private fun LazyListScope.renderPlaylistsSection(
    columns: Int,
    richArtwork: Boolean,
    devicePlaylists: List<ShelfItem>,
    remotePlaylists: List<ShelfItem>,
    spotifyPlaylists: List<ShelfItem>,
    spotifyConnected: Boolean,
    spotifyLoading: Boolean,
    playlistSourceFilter: PlaylistSourceFilter,
    viewMode: LibraryViewMode,
    pinnedPlaylists: Set<String>,
    searchQuery: String,
    librarySort: LibrarySort,
    activityStats: ActivityStatsSnapshot = ActivityStatsSnapshot(),
    isOffline: Boolean,
    downloadedCollectionIds: Set<String>,
    localPlaylistIds: Set<String>,
    onNewPlaylist: () -> Unit,
    onImportSpotifyPlaylist: (() -> Unit)?,
    onImportCsvPlaylist: (() -> Unit)?,
    onOpenSpotify: (() -> Unit)?,
    onShelfItemClick: (ShelfItem) -> Unit,
    onShelfItemLongPress: (ShelfItem) -> Unit,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    reduceAnimation: Boolean = false,
    emptyNonSpotifyContent: LazyListScope.() -> Unit,
) {
    if (playlistSourceFilter == PlaylistSourceFilter.SPOTIFY) {
        if (!spotifyConnected) {
            item(key = "spotify_connect_prompt", contentType = LazyContent.MESSAGE) {
                MessageState(
                    message = "Connect Spotify to browse your Spotify playlists directly in Library",
                    actionLabel = if (onOpenSpotify != null) "Connect Spotify" else null,
                    onAction = onOpenSpotify,
                )
            }
        } else if (spotifyLoading && spotifyPlaylists.isEmpty()) {
            librarySkeleton()
        } else {
            val filteredSpotify = projectLibraryPlaylists(
                devicePlaylists = emptyList(),
                remotePlaylists = emptyList(),
                spotifyPlaylists = spotifyPlaylists,
                spotifyConnected = spotifyConnected,
                sourceFilter = PlaylistSourceFilter.SPOTIFY,
                isOffline = isOffline,
                downloadedCollectionIds = downloadedCollectionIds,
                localPlaylistIds = localPlaylistIds,
                searchQuery = searchQuery,
                librarySort = librarySort,
                pinnedPlaylists = pinnedPlaylists,
                activityStats = activityStats,
            )
            if (filteredSpotify.isEmpty()) {
                item(key = "empty_spotify_playlists", contentType = LazyContent.MESSAGE) {
                    MessageState(
                        message = if (searchQuery.isNotBlank()) {
                            "No Spotify playlists match your search"
                        } else {
                            "No Spotify playlists found"
                        },
                    )
                }
            } else {
                renderProjectedLibraryItems(
                    columns = columns,
                    richArtwork = richArtwork,
                    items = filteredSpotify,
                    viewMode = viewMode,
                    pinnedPlaylists = pinnedPlaylists,
                    onShelfItemClick = onShelfItemClick,
                    onShelfItemLongPress = onShelfItemLongPress,
                    keyPrefix = "sp:",
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope,
                    reduceAnimation = reduceAnimation,
                )
            }
        }
        return
    }

    val visibleItems = projectLibraryPlaylists(
        devicePlaylists = devicePlaylists,
        remotePlaylists = remotePlaylists,
        spotifyPlaylists = spotifyPlaylists,
        spotifyConnected = spotifyConnected,
        sourceFilter = playlistSourceFilter,
        isOffline = isOffline,
        downloadedCollectionIds = downloadedCollectionIds,
        localPlaylistIds = localPlaylistIds,
        searchQuery = searchQuery,
        librarySort = librarySort,
        pinnedPlaylists = pinnedPlaylists,
        activityStats = activityStats,
    )
    val showActions = searchQuery.isBlank() &&
        (playlistSourceFilter == PlaylistSourceFilter.ALL || playlistSourceFilter == PlaylistSourceFilter.YOUTUBE)
    val effectiveEmptyContent: LazyListScope.() -> Unit = when (playlistSourceFilter) {
        PlaylistSourceFilter.ON_DEVICE -> {
            {
                item(key = "empty_on_device_playlists", contentType = LazyContent.MESSAGE) {
                    MessageState(
                        message = if (searchQuery.isNotBlank()) {
                            "No playlists match your search"
                        } else {
                            stringResource(Res.string.no_on_device_playlists)
                        },
                    )
                }
            }
        }
        PlaylistSourceFilter.LOCAL -> {
            {
                item(key = "empty_local_playlists", contentType = LazyContent.MESSAGE) {
                    MessageState(
                        message = if (searchQuery.isNotBlank()) {
                            "No playlists match your search"
                        } else {
                            stringResource(Res.string.no_local_playlists)
                        },
                    )
                }
            }
        }
        else -> emptyNonSpotifyContent
    }

    renderPlaylistTabContent(
        columns = columns,
        richArtwork = richArtwork,
        items = visibleItems,
        viewMode = viewMode,
        pinnedPlaylists = pinnedPlaylists,
        showActions = showActions,
        onNewPlaylist = onNewPlaylist,
        onImportSpotifyPlaylist = onImportSpotifyPlaylist,
        onImportCsvPlaylist = onImportCsvPlaylist,
        onShelfItemClick = onShelfItemClick,
        onShelfItemLongPress = onShelfItemLongPress,
        sharedTransitionScope = sharedTransitionScope,
        animatedVisibilityScope = animatedVisibilityScope,
        reduceAnimation = reduceAnimation,
        emptyContent = effectiveEmptyContent,
    )
}

@OptIn(ExperimentalSharedTransitionApi::class)
private fun LazyListScope.renderPlaylistTabContent(
    columns: Int,
    richArtwork: Boolean,
    items: List<ProjectedLibraryItem>,
    viewMode: LibraryViewMode,
    pinnedPlaylists: Set<String>,
    showActions: Boolean,
    onNewPlaylist: () -> Unit,
    onImportSpotifyPlaylist: (() -> Unit)?,
    onImportCsvPlaylist: (() -> Unit)?,
    onShelfItemClick: (ShelfItem) -> Unit,
    onShelfItemLongPress: (ShelfItem) -> Unit,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    reduceAnimation: Boolean = false,
    emptyContent: LazyListScope.() -> Unit,
) {
    if (viewMode == LibraryViewMode.LIST) {
        if (items.isEmpty()) {
            emptyContent()
        } else {
            renderProjectedLibraryItems(
                columns = columns,
                richArtwork = richArtwork,
                items = items,
                viewMode = viewMode,
                pinnedPlaylists = pinnedPlaylists,
                onShelfItemClick = onShelfItemClick,
                onShelfItemLongPress = onShelfItemLongPress,
                sharedTransitionScope = sharedTransitionScope,
                animatedVisibilityScope = animatedVisibilityScope,
                reduceAnimation = reduceAnimation,
            )
        }
        return
    }

    // Top bar already provides "+ New" and "Import" (Spotify / CSV) pills;
    // omit duplicate square action cards from the Playlists grid.
    val actionSlots = emptyList<PlaylistGridSlot>()

    val itemKeys = uniqueKeys(items) { it.item.lazyKey() }
    val itemSlots = items.mapIndexed { index, projected ->
        PlaylistGridSlot.Item("grid:" + itemKeys[index], projected)
    }
    val slots = actionSlots + itemSlots
    if (slots.isNotEmpty()) {
        val rows = slots.chunked(columns)
        itemsIndexed(
            rows,
            key = { _, row -> "playlists:" + row.joinToString("|") { it.stableKey } },
            contentType = { _, _ -> LazyContent.CARD },
        ) { _, rowSlots ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PAGE_GUTTER, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                rowSlots.forEach { slot ->
                    when (slot) {
                        is PlaylistGridSlot.Action -> slot.content(Modifier.weight(1f))
                        is PlaylistGridSlot.Item -> {
                            val projected = slot.projected
                            val item = projected.item
                            val sharedKey = slot.stableKey.removePrefix("grid:")
                            val isPinned = item.browseId != null && item.browseId in pinnedPlaylists
                            ShelfCard(
                                item = item,
                                isPinned = isPinned,
                                badge = projected.metadata.badge,
                                dimmed = projected.metadata.isDimmed,
                                onClick = { onShelfItemClick(item) },
                                onLongPress = { onShelfItemLongPress(item) },
                                modifier = Modifier.weight(1f),
                                artwork = libraryCardArtwork(item, richArtwork),
                                artworkModifier = Modifier.librarySharedBounds(
                                    key = "lib_art:$sharedKey",
                                    sharedTransitionScope = sharedTransitionScope,
                                    animatedVisibilityScope = animatedVisibilityScope,
                                    reduceAnimation = reduceAnimation,
                                ),
                                titleModifier = Modifier.librarySharedBounds(
                                    key = "lib_title:$sharedKey",
                                    sharedTransitionScope = sharedTransitionScope,
                                    animatedVisibilityScope = animatedVisibilityScope,
                                    reduceAnimation = reduceAnimation,
                                ),
                            )
                        }
                    }
                }
                repeat(columns - rowSlots.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
    if (items.isEmpty()) {
        emptyContent()
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
private fun LazyListScope.renderProjectedLibraryItems(
    columns: Int,
    richArtwork: Boolean,
    items: List<ProjectedLibraryItem>,
    viewMode: LibraryViewMode,
    pinnedPlaylists: Set<String>,
    onShelfItemClick: (ShelfItem) -> Unit,
    onShelfItemLongPress: (ShelfItem) -> Unit,
    keyPrefix: String = "",
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    reduceAnimation: Boolean = false,
) {
    val itemSharedKeys = uniqueKeys(items) { keyPrefix + it.item.lazyKey() }
    if (viewMode == LibraryViewMode.GRID) {
        val indexedItems = items.mapIndexed { index, projected -> projected to itemSharedKeys[index] }
        val rows = indexedItems.chunked(columns)
        val pairKeys = uniqueKeys(rows) { pair ->
            keyPrefix + "grid:" + (pair.firstOrNull()?.second ?: "")
        }
        itemsIndexed(
            rows,
            key = { index, _ -> pairKeys[index] },
            contentType = { _, _ -> LazyContent.CARD },
        ) { _, rowItems ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PAGE_GUTTER, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                rowItems.forEach { (projected, sharedKey) ->
                    val item = projected.item
                    val isPinned = item.browseId != null && item.browseId in pinnedPlaylists
                    ShelfCard(
                        item = item,
                        isPinned = isPinned,
                        badge = projected.metadata.badge,
                        dimmed = projected.metadata.isDimmed,
                        onClick = { onShelfItemClick(item) },
                        onLongPress = { onShelfItemLongPress(item) },
                        modifier = Modifier.weight(1f),
                        artwork = libraryCardArtwork(item, richArtwork),
                        artworkModifier = Modifier.librarySharedBounds(
                            key = "lib_art:$sharedKey",
                            sharedTransitionScope = sharedTransitionScope,
                            animatedVisibilityScope = animatedVisibilityScope,
                            reduceAnimation = reduceAnimation,
                        ),
                        titleModifier = Modifier.librarySharedBounds(
                            key = "lib_title:$sharedKey",
                            sharedTransitionScope = sharedTransitionScope,
                            animatedVisibilityScope = animatedVisibilityScope,
                            reduceAnimation = reduceAnimation,
                        ),
                    )
                }
                repeat(columns - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    } else {
        itemsIndexed(
            items,
            key = { index, _ -> itemSharedKeys[index] },
            contentType = { _, _ -> LazyContent.BROWSE_ROW },
        ) { index, projected ->
            val item = projected.item
            val sharedKey = itemSharedKeys[index]
            val isPinned = item.browseId != null && item.browseId in pinnedPlaylists
            val isArtist = isArtistItem(item)
            LibraryItemRow(
                item = item,
                isPinned = isPinned,
                isArtist = isArtist,
                albumSleeve = richArtwork && libraryArtworkType(item) == BrowseType.ALBUM,
                badge = projected.metadata.badge,
                dimmed = projected.metadata.isDimmed,
                onClick = { onShelfItemClick(item) },
                onLongPress = { onShelfItemLongPress(item) },
                artworkModifier = Modifier.librarySharedBounds(
                    key = "lib_art:$sharedKey",
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope,
                    reduceAnimation = reduceAnimation,
                ),
                titleModifier = Modifier.librarySharedBounds(
                    key = "lib_title:$sharedKey",
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = animatedVisibilityScope,
                    reduceAnimation = reduceAnimation,
                ),
            )
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun Modifier.librarySharedBounds(
    key: String,
    sharedTransitionScope: SharedTransitionScope?,
    animatedVisibilityScope: AnimatedVisibilityScope?,
    reduceAnimation: Boolean,
): Modifier {
    if (reduceAnimation || sharedTransitionScope == null || animatedVisibilityScope == null) return this
    return with(sharedTransitionScope) {
        this@librarySharedBounds.sharedBounds(
            sharedContentState = rememberSharedContentState(key = key),
            animatedVisibilityScope = animatedVisibilityScope,
            boundsTransform = { _, _ ->
                spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 420f)
            },
        )
    }
}

/**
 * Filter chip row right below the Library title. Selecting Playlists smoothly transforms the
 * bar into `[X] [Playlists] [YouTube] [Spotify]` so users can switch inline.
 */
@Composable
private fun LibraryFilterChips(
    selectedFilter: LibraryFilter,
    playlistSourceFilter: PlaylistSourceFilter,
    allowPlaylistSourceSubFilters: Boolean,
    reduceAnimation: Boolean,
    onFilterSelect: (LibraryFilter) -> Unit,
    onPlaylistSourceSelect: (PlaylistSourceFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val allLabel = stringResource(Res.string.library_filter_all)
    val onDeviceLabel = stringResource(Res.string.library_filter_on_device)
    val localLabel = stringResource(Res.string.library_badge_local)
    val playlistsLabel = stringResource(Res.string.playlists)
    val albumsLabel = stringResource(Res.string.albums)
    val artistsLabel = stringResource(Res.string.artists)
    val isPlaylistsExpanded = allowPlaylistSourceSubFilters && selectedFilter == LibraryFilter.PLAYLISTS

    AnimatedContent(
        targetState = isPlaylistsExpanded,
        transitionSpec = {
            if (reduceAnimation) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                    slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { if (targetState) it / 8 else -it / 8 }) togetherWith
                    (fadeOut(tween(160, easing = FastOutSlowInEasing)) +
                        slideOutHorizontally(tween(160, easing = FastOutSlowInEasing)) { if (targetState) -it / 8 else it / 8 })
            }
        },
        modifier = modifier,
        label = "library_filter_chips",
    ) { expanded ->
        if (!expanded) {
            val labels = listOf(
                allLabel,
                playlistsLabel,
                albumsLabel,
                artistsLabel,
                LibraryFilter.DOWNLOADS.label,
            )
            PillSegmentedControl(
                options = labels,
                selectedIndex = LibraryFilter.entries.indexOf(selectedFilter).coerceAtLeast(0),
                onSelect = { index -> onFilterSelect(LibraryFilter.entries[index]) },
                modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 4.dp),
            )
        } else {
            val scheme = MaterialTheme.colorScheme
            val light = scheme.surface.luminance() > 0.5f
            val chipTrackFill = if (light) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.12f)
            val activeAccent = scheme.primary
            val activeLabelColor = if (activeAccent.luminance() > 0.45f) Color(0xFF141414) else Color.White

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = PAGE_GUTTER),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable {
                            onPlaylistSourceSelect(PlaylistSourceFilter.ALL)
                            onFilterSelect(LibraryFilter.ALL)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(chipTrackFill),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear Playlists filter",
                            tint = scheme.onBackground,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                val isCombined = playlistSourceFilter != PlaylistSourceFilter.ALL
                val combineGap by animateDpAsState(
                    targetValue = if (isCombined) (-14).dp else 8.dp,
                    animationSpec = if (reduceAnimation) tween(0) else tween(220, easing = FastOutSlowInEasing),
                    label = "library_pill_combine_gap",
                )
                val seamAlpha by animateFloatAsState(
                    targetValue = if (isCombined) 1f else 0f,
                    animationSpec = if (reduceAnimation) tween(0) else tween(180, easing = FastOutSlowInEasing),
                    label = "library_pill_seam_alpha",
                )
                val sourceEnter = if (reduceAnimation) {
                    EnterTransition.None
                } else {
                    fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                        expandHorizontally(tween(220, easing = FastOutSlowInEasing), expandFrom = Alignment.Start)
                }
                val sourceExit = if (reduceAnimation) {
                    ExitTransition.None
                } else {
                    fadeOut(tween(150, easing = FastOutSlowInEasing)) +
                        shrinkHorizontally(tween(220, easing = FastOutSlowInEasing), shrinkTowards = Alignment.Start)
                }

                // Custom Row placement so collapsing an unselected sibling smoothly pulls the
                // active source pill underneath Playlists into a connected dual-pill with a seam.
                Layout(
                    content = {
                        LibraryNestedPill(
                            label = playlistsLabel,
                            selected = true,
                            activeColor = activeAccent,
                            activeLabelColor = activeLabelColor,
                            trackFill = chipTrackFill,
                            seamColor = if (seamAlpha > 0.01f) scheme.background.copy(alpha = seamAlpha) else null,
                            extraStartPadding = 0.dp,
                            modifier = Modifier.zIndex(1f),
                            onClick = {
                                if (isCombined) {
                                    onPlaylistSourceSelect(PlaylistSourceFilter.ALL)
                                } else {
                                    onFilterSelect(LibraryFilter.ALL)
                                }
                            },
                        )

                        AnimatedVisibility(
                            visible = playlistSourceFilter == PlaylistSourceFilter.ALL,
                            enter = sourceEnter,
                            exit = sourceExit,
                        ) {
                            LibraryNestedPill(
                                label = allLabel,
                                selected = playlistSourceFilter == PlaylistSourceFilter.ALL,
                                activeColor = activeAccent,
                                activeLabelColor = activeLabelColor,
                                trackFill = chipTrackFill,
                                seamColor = null,
                                extraStartPadding = 0.dp,
                                onClick = { onPlaylistSourceSelect(PlaylistSourceFilter.ALL) },
                            )
                        }

                        AnimatedVisibility(
                            visible = playlistSourceFilter == PlaylistSourceFilter.ALL ||
                                playlistSourceFilter == PlaylistSourceFilter.ON_DEVICE,
                            enter = sourceEnter,
                            exit = sourceExit,
                        ) {
                            val selected = playlistSourceFilter == PlaylistSourceFilter.ON_DEVICE
                            val extraStart by animateDpAsState(
                                targetValue = if (selected) 10.dp else 0.dp,
                                animationSpec = if (reduceAnimation) tween(0) else tween(220, easing = FastOutSlowInEasing),
                                label = "on_device_pill_start_pad",
                            )
                            LibraryNestedPill(
                                label = onDeviceLabel,
                                selected = selected,
                                activeColor = activeAccent,
                                activeLabelColor = activeLabelColor,
                                trackFill = chipTrackFill,
                                seamColor = null,
                                extraStartPadding = extraStart,
                                onClick = {
                                    onPlaylistSourceSelect(
                                        if (selected) PlaylistSourceFilter.ALL else PlaylistSourceFilter.ON_DEVICE,
                                    )
                                },
                            )
                        }

                        AnimatedVisibility(
                            visible = playlistSourceFilter == PlaylistSourceFilter.ALL ||
                                playlistSourceFilter == PlaylistSourceFilter.LOCAL,
                            enter = sourceEnter,
                            exit = sourceExit,
                        ) {
                            val selected = playlistSourceFilter == PlaylistSourceFilter.LOCAL
                            val extraStart by animateDpAsState(
                                targetValue = if (selected) 10.dp else 0.dp,
                                animationSpec = if (reduceAnimation) tween(0) else tween(220, easing = FastOutSlowInEasing),
                                label = "local_pill_start_pad",
                            )
                            LibraryNestedPill(
                                label = localLabel,
                                selected = selected,
                                activeColor = activeAccent,
                                activeLabelColor = activeLabelColor,
                                trackFill = chipTrackFill,
                                seamColor = null,
                                extraStartPadding = extraStart,
                                onClick = {
                                    onPlaylistSourceSelect(
                                        if (selected) PlaylistSourceFilter.ALL else PlaylistSourceFilter.LOCAL,
                                    )
                                },
                            )
                        }

                        AnimatedVisibility(
                            visible = playlistSourceFilter == PlaylistSourceFilter.ALL ||
                                playlistSourceFilter == PlaylistSourceFilter.YOUTUBE,
                            enter = sourceEnter,
                            exit = sourceExit,
                        ) {
                            val selected = playlistSourceFilter == PlaylistSourceFilter.YOUTUBE
                            val extraStart by animateDpAsState(
                                targetValue = if (selected) 10.dp else 0.dp,
                                animationSpec = if (reduceAnimation) tween(0) else tween(220, easing = FastOutSlowInEasing),
                                label = "yt_pill_start_pad",
                            )
                            LibraryNestedPill(
                                label = PlaylistSourceFilter.YOUTUBE.label,
                                selected = selected,
                                activeColor = activeAccent,
                                activeLabelColor = activeLabelColor,
                                trackFill = chipTrackFill,
                                seamColor = null,
                                extraStartPadding = extraStart,
                                onClick = {
                                    onPlaylistSourceSelect(
                                        if (selected) PlaylistSourceFilter.ALL else PlaylistSourceFilter.YOUTUBE,
                                    )
                                },
                            )
                        }

                        AnimatedVisibility(
                            visible = playlistSourceFilter == PlaylistSourceFilter.ALL ||
                                playlistSourceFilter == PlaylistSourceFilter.SPOTIFY,
                            enter = sourceEnter,
                            exit = sourceExit,
                        ) {
                            val selected = playlistSourceFilter == PlaylistSourceFilter.SPOTIFY
                            val extraStart by animateDpAsState(
                                targetValue = if (selected) 10.dp else 0.dp,
                                animationSpec = if (reduceAnimation) tween(0) else tween(220, easing = FastOutSlowInEasing),
                                label = "spotify_pill_start_pad",
                            )
                            LibraryNestedPill(
                                label = PlaylistSourceFilter.SPOTIFY.label,
                                selected = selected,
                                activeColor = activeAccent,
                                activeLabelColor = activeLabelColor,
                                trackFill = chipTrackFill,
                                seamColor = null,
                                extraStartPadding = extraStart,
                                onClick = {
                                    onPlaylistSourceSelect(
                                        if (selected) PlaylistSourceFilter.ALL else PlaylistSourceFilter.SPOTIFY,
                                    )
                                },
                            )
                        }
                    },
                ) { measurables, constraints ->
                    val loose = constraints.copy(minWidth = 0)
                    val placeables = measurables.map { it.measure(loose) }
                    val playlistsPlaceable = placeables[0]
                    val visibleSources = placeables.drop(1).filter { it.width > 0 }
                    val gapPx = combineGap.toPx().roundToInt()
                    val allGapPx = 8.dp.roundToPx()
                    val height = placeables.maxOfOrNull { it.height } ?: 0

                    var cursorX = playlistsPlaceable.width
                    val sourceX = ArrayList<Int>(visibleSources.size)
                    visibleSources.forEachIndexed { idx, p ->
                        val spacing = if (idx == 0) gapPx else allGapPx
                        cursorX += spacing
                        sourceX += cursorX
                        cursorX += p.width
                    }
                    val totalW = cursorX.coerceIn(constraints.minWidth, constraints.maxWidth)
                    layout(totalW, height) {
                        playlistsPlaceable.placeRelative(0, (height - playlistsPlaceable.height) / 2, zIndex = 1f)
                        visibleSources.forEachIndexed { idx, p ->
                            p.placeRelative(sourceX[idx], (height - p.height) / 2, zIndex = 0f)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryNestedPill(
    label: String,
    selected: Boolean,
    activeColor: Color,
    activeLabelColor: Color,
    trackFill: Color,
    seamColor: Color?,
    extraStartPadding: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val bg = if (selected) activeColor else trackFill
    val fg = if (selected) activeLabelColor else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.84f)
    val pillShape = SquirclePillShape()
    val chromeMod = AppUi.hostOrNull?.chromeSurfaceModifier(
        shape = pillShape,
        accentColor = if (selected) activeColor else null,
        active = selected,
        isContainer = false,
    )
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(pillShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .height(36.dp)
                .then(
                    chromeMod ?: Modifier
                        .clip(pillShape)
                        .background(bg),
                )
                .then(
                    if (seamColor != null) {
                        Modifier.border(width = 1.5.dp, color = seamColor, shape = pillShape)
                    } else {
                        Modifier
                    },
                )
                .padding(start = 16.dp + extraStartPadding, end = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = fg,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/**
 * Flat full-bleed Melo-style list row (`72.dp` min height, `56.dp` artwork with `1.dp` hairline outline,
 * title + subtitle, subtle source badge, pin indicator, and trailing overflow menu; zero card borders).
 */
@Composable
private fun LibraryItemRow(
    item: ShelfItem,
    isPinned: Boolean,
    isArtist: Boolean,
    albumSleeve: Boolean = false,
    badge: LibraryItemBadge? = null,
    dimmed: Boolean = false,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
    artworkModifier: Modifier = Modifier,
    titleModifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val isLight = scheme.surface.luminance() > 0.5f
    val hairlineColor = if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.12f)
    val artShape = if (isArtist) CircleShape else RoundedCornerShape(10.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .alpha(if (dimmed) 0.52f else 1f)
            .longPressMenuClickable(onClick = onClick, onLongClick = onLongPress)
            .contextClick(onLongPress)
            .padding(horizontal = PAGE_GUTTER, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isArtist) {
            ArtistAvatarThumbnail(
                item = item,
                modifier = artworkModifier
                    .size(56.dp)
                    .border(width = 1.dp, color = hairlineColor, shape = CircleShape),
            )
        } else {
            Box(
                modifier = artworkModifier
                    .size(56.dp)
                    .clip(artShape)
                    .background(scheme.surfaceVariant, artShape)
                    .border(width = 1.dp, color = hairlineColor, shape = artShape),
                contentAlignment = Alignment.Center,
            ) {
                ThumbnailContent(item = item)
            }
        }

        Spacer(Modifier.width(14.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = item.title,
                modifier = titleModifier,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = scheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val displaySubtitle = localizeCardSubtitle(item.subtitle)
            if (badge != null || displaySubtitle.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (badge != null) {
                        LibraryBadgePill(badge)
                    }
                    if (displaySubtitle.isNotBlank()) {
                        Text(
                            text = displaySubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                }
            }
        }

        if (isPinned) {
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = BitChordIcons.Pin,
                contentDescription = stringResource(Res.string.pinned),
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
        }

        IconButton(
            onClick = onLongPress,
            modifier = Modifier.size(40.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = stringResource(Res.string.more),
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * Landscape folder thumbnail (~84.dp wide × ~50.dp high, rounded 10.dp) featuring
 * the YouTube-style "folder peek" (subtle stacked card border peeking behind).
 */
@Composable
private fun LandscapeFolderThumbnail(
    item: ShelfItem,
    modifier: Modifier = Modifier,
    artworkModifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.size(width = 84.dp, height = 54.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Stacked top card peek (folder peek)
        Box(
            modifier = Modifier
                .width(72.dp)
                .height(46.dp)
                .align(Alignment.TopCenter)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                .border(
                    width = 0.5.dp,
                    color = Color.White.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(8.dp),
                ),
        )

        // Main landscape thumbnail in front
        Box(
            modifier = artworkModifier
                .size(width = 84.dp, height = 50.dp)
                .align(Alignment.BottomCenter)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(
                    width = 0.5.dp,
                    color = Color.White.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(10.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            ThumbnailContent(item = item)
        }
    }
}

/**
 * Circular avatar thumbnail for subscribed and saved artists.
 */
@Composable
private fun ArtistAvatarThumbnail(
    item: ShelfItem,
    modifier: Modifier = Modifier.size(50.dp),
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(
                width = 0.5.dp,
                color = Color.White.copy(alpha = 0.15f),
                shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (!item.thumbnailUrl.isNullOrBlank()) {
            AsyncImage(
                model = item.thumbnailUrl.artworkAt(200),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Person,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(26.dp),
            )
        }
    }
}

private fun compactLibraryColumns(available: androidx.compose.ui.unit.Dp, fontScale: Float): Int =
    if (fontScale >= 1.5f || (available - LIBRARY_GRID_SPACING * 2) / 3 < 96.dp) 2 else 3

private fun libraryArtworkType(item: ShelfItem): BrowseType? {
    item.browseType?.takeUnless { it == BrowseType.OTHER }?.let { return it }
    val id = item.browseId ?: return null
    return when {
        id.startsWith("UC") || id.startsWith("MPLA") ||
            id.startsWith("FEmusic_library_privately_owned_artist_detail") ||
            id.startsWith("local:artist:") -> BrowseType.ARTIST
        id.startsWith("MPRE") || id.removePrefix("VL").startsWith("OLAK") ||
            id.startsWith("local:album:") -> BrowseType.ALBUM
        id.startsWith("VL") || id.startsWith("PL") ||
            id.startsWith("local:playlist:") -> BrowseType.PLAYLIST
        else -> null
    }
}

private fun libraryCardArtwork(item: ShelfItem, enabled: Boolean): (@Composable () -> Unit)? {
    if (!enabled) return null
    return when {
        isArtistItem(item) -> {
            { ArtistAvatarThumbnail(item, Modifier.fillMaxWidth().aspectRatio(1f)) }
        }
        libraryArtworkType(item) == BrowseType.ALBUM -> {
            { AlbumSleeveArtwork(item, Modifier.fillMaxWidth().aspectRatio(1f)) }
        }
        else -> null
    }
}

@Composable
private fun AlbumSleeveArtwork(item: ShelfItem, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    BoxWithConstraints(modifier, contentAlignment = Alignment.BottomCenter) {
        val sleeve = minOf(maxWidth, maxHeight) * 0.86f
        Canvas(Modifier.align(Alignment.TopCenter).size(sleeve * 0.89f)) {
            val radius = size.minDimension / 2
            drawCircle(scheme.inverseSurface, radius)
            for (fraction in listOf(0.80f, 0.88f, 0.95f)) {
                drawCircle(
                    scheme.inverseOnSurface.copy(alpha = 0.28f),
                    radius * fraction,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.5.dp.toPx()),
                )
            }
        }
        val shape = RoundedCornerShape(3.dp)
        Box(
            Modifier.size(sleeve).clip(shape).background(scheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (item.thumbnailUrl.isNullOrBlank()) {
                Icon(Icons.Rounded.Album, contentDescription = null, tint = scheme.onSurfaceVariant)
            } else {
                AsyncImage(
                    item.thumbnailUrl.artworkAt(320), contentDescription = null,
                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                )
            }
        }
    }
}

/**
 * Thumbnail content: either dedicated vector icons for standard collections
 * (Liked Songs, Watch Later, Downloads, Local Music) or album/playlist art via AsyncImage.
 */
@Composable
private fun ThumbnailContent(item: ShelfItem) {
    val specialTile = libraryTileStyle(item)
    val isWatchLater = item.browseId == "WL" || item.title.equals("Watch Later", ignoreCase = true)
    val isPlaylist = item.browseId?.startsWith("local:playlist") == true ||
        item.browseId?.startsWith("VL") == true ||
        item.browseId?.startsWith("PL") == true ||
        item.subtitle.contains("playlist", ignoreCase = true)

    when {
        specialTile != null -> {
            val palette = remember(specialTile.colors) { MeshPalette(specialTile.colors) }
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                MeshGradientBackground(
                    palette = palette,
                    trackKey = specialTile.key,
                    continuous = true,
                    blurRadius = 16.dp,
                )
                Icon(
                    imageVector = specialTile.icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        isWatchLater -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF4A4E69), Color(0xFF22223B)),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = BitChordIcons.Clock,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        !item.thumbnailUrl.isNullOrBlank() -> {
            val coverUrl = item.thumbnailUrl.artworkAt(240)
            var loadFailed by remember(coverUrl) { mutableStateOf(false) }
            if (loadFailed) {
                StyledCollectionPlaceholder(item = item, isPlaylist = isPlaylist)
            } else {
                AsyncImage(
                    model = coverUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onError = { loadFailed = true },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        item.collageThumbnailUrls.size >= 4 -> {
            val urls = item.collageThumbnailUrls.take(4)
            Column(modifier = Modifier.fillMaxSize()) {
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    CollageTileImage(url = urls[0], seedKey = "${item.title}:0", modifier = Modifier.weight(1f).fillMaxHeight())
                    CollageTileImage(url = urls[1], seedKey = "${item.title}:1", modifier = Modifier.weight(1f).fillMaxHeight())
                }
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    CollageTileImage(url = urls[2], seedKey = "${item.title}:2", modifier = Modifier.weight(1f).fillMaxHeight())
                    CollageTileImage(url = urls[3], seedKey = "${item.title}:3", modifier = Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
        item.collageThumbnailUrls.isNotEmpty() -> {
            val coverUrl = item.collageThumbnailUrls.first().artworkAt(240)
            var loadFailed by remember(coverUrl) { mutableStateOf(false) }
            if (loadFailed) {
                StyledCollectionPlaceholder(item = item, isPlaylist = isPlaylist)
            } else {
                AsyncImage(
                    model = coverUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onError = { loadFailed = true },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        else -> {
            StyledCollectionPlaceholder(item = item, isPlaylist = isPlaylist)
        }
    }
}

@Composable
private fun CollageTileImage(
    url: String,
    seedKey: String,
    modifier: Modifier = Modifier,
) {
    val modelUrl = url.artworkAt(160)
    var loadFailed by remember(modelUrl) { mutableStateOf(false) }
    if (loadFailed) {
        Box(
            modifier = modifier.background(Brush.linearGradient(placeholderGradientColors(seedKey))),
        )
    } else {
        AsyncImage(
            model = modelUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            onError = { loadFailed = true },
            modifier = modifier,
        )
    }
}

@Composable
private fun StyledCollectionPlaceholder(
    item: ShelfItem,
    isPlaylist: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    val isLight = scheme.surface.luminance() > 0.5f
    val top = if (isLight) scheme.surfaceVariant else lerp(scheme.surfaceVariant, scheme.primary, 0.08f)
    val bottom = if (isLight) lerp(scheme.surfaceVariant, Color.Black, 0.05f) else Color(0xFF1A1B20)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(listOf(top, bottom))),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (isPlaylist) BitChordIcons.Playlist else Icons.Rounded.LibraryMusic,
            contentDescription = null,
            tint = scheme.onSurfaceVariant.copy(alpha = 0.72f),
            modifier = Modifier.size(28.dp),
        )
    }
}

private val COLLECTION_PLACEHOLDER_PALETTES = listOf(
    listOf(Color(0xFF4F46E5), Color(0xFF9333EA)),
    listOf(Color(0xFF0F766E), Color(0xFF0284C7)),
    listOf(Color(0xFFBE185D), Color(0xFFF97316)),
    listOf(Color(0xFF1D4ED8), Color(0xFF06B6D4)),
    listOf(Color(0xFF7C2D12), Color(0xFFD97706)),
    listOf(Color(0xFF334155), Color(0xFF6366F1)),
)

private fun placeholderGradientColors(seed: String): List<Color> {
    val idx = abs(seed.hashCode()) % COLLECTION_PLACEHOLDER_PALETTES.size
    return COLLECTION_PLACEHOLDER_PALETTES[idx]
}

/**
 * Action row for creating a new playlist with YouTube-style folder peek styling.
 */
@Composable
private fun NewPlaylistActionRow(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = PAGE_GUTTER, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(width = 84.dp, height = 54.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .width(72.dp)
                    .height(46.dp)
                    .align(Alignment.TopCenter)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                    .border(
                        width = 0.5.dp,
                        color = Color.White.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(8.dp),
                    ),
            )
            Box(
                modifier = Modifier
                    .size(width = 84.dp, height = 50.dp)
                    .align(Alignment.BottomCenter)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(
                        width = 0.5.dp,
                        color = Color.White.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(10.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = BitChordIcons.Plus,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
            }
        }

        Spacer(Modifier.width(14.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = stringResource(Res.string.new_playlist),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = stringResource(Res.string.saved_to_youtube_music),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Action row for Spotify playlist import.
 */
@Composable
private fun ImportSpotifyActionRow(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = PAGE_GUTTER, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(width = 84.dp, height = 54.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .width(72.dp)
                    .height(46.dp)
                    .align(Alignment.TopCenter)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                    .border(
                        width = 0.5.dp,
                        color = Color.White.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(8.dp),
                    ),
            )
            Box(
                modifier = Modifier
                    .size(width = 84.dp, height = 50.dp)
                    .align(Alignment.BottomCenter)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(
                        width = 0.5.dp,
                        color = Color.White.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(10.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(Res.drawable.spotify_logo),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(24.dp),
                )
            }
        }

        Spacer(Modifier.width(14.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = stringResource(Res.string.import_spotify),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = stringResource(Res.string.import_spotify_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Action row for importing a Metrolist / CSV playlist file.
 */
@Composable
private fun ImportCsvActionRow(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = PAGE_GUTTER, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(width = 84.dp, height = 54.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .width(72.dp)
                    .height(46.dp)
                    .align(Alignment.TopCenter)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                    .border(
                        width = 0.5.dp,
                        color = Color.White.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(8.dp),
                    ),
            )
            Box(
                modifier = Modifier
                    .size(width = 84.dp, height = 50.dp)
                    .align(Alignment.BottomCenter)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(
                        width = 0.5.dp,
                        color = Color.White.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(10.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = BitChordIcons.PlaylistAdd,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
            }
        }

        Spacer(Modifier.width(14.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = stringResource(Res.string.import_csv),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = stringResource(Res.string.import_csv_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Determines whether a shelf item represents an artist or channel. */
private fun isArtistItem(item: ShelfItem): Boolean {
    val type = libraryArtworkType(item)
    if (type != null && type != BrowseType.OTHER) return type == BrowseType.ARTIST
    val sub = item.subtitle
    return sub.equals("Artist", ignoreCase = true) ||
        sub.contains("subscriber", ignoreCase = true) ||
        sub.contains("Subscribers", ignoreCase = true)
}

/** One of the Library's folder rows: the page [item] opens, behind [icon]. */
/** [logo], when set, is drawn in place of [icon] — a service's own mark. */
data class LibraryLink(val item: ShelfItem, val icon: ImageVector, val logo: DrawableResource? = null)

/**
 * A Library shelf: a sideways-scrolling row of [SHELF_CARD_WIDTH] cards, retained for backwards
 * compatibility with any callers requiring shelf layout.
 */
@Composable
internal fun LibraryGridShelf(
    shelf: HomeShelf,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    onShowAll: () -> Unit,
    leadingCard: (@Composable () -> Unit)? = null,
    pinnedPlaylists: List<String> = emptyList(),
) {
    val visibleItems = remember(shelf.items) { shelf.items.take(5) }
    val keys = rememberShelfKeys(visibleItems)
    val pinned = remember(pinnedPlaylists) { pinnedPlaylists.toHashSet() }
    Column(Modifier.padding(bottom = 26.dp)) {
        SectionHeader(
            title = shelf.title,
            subtitle = shelf.subtitle,
            onShowAll = onShowAll.takeIf { shelf.items.size > 5 },
        )
        ShelfRow(
            contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
            horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING),
        ) {
            leadingCard?.let { card ->
                item(key = "leading", contentType = LazyContent.LEADING_CARD) { card() }
            }
            itemsIndexed(
                visibleItems,
                key = { index, _ -> keys[index] },
                contentType = { _, _ -> LazyContent.CARD },
            ) { _, item ->
                ShelfCard(
                    item = item,
                    onClick = { onItemClick(item) },
                    onLongPress = { onItemLongPress(item) },
                    isPinned = item.browseId != null && item.browseId in pinned,
                )
            }
        }
    }
}

/**
 * Everything a Library shelf's "Show all" opens onto — supports grid and vertical list view modes.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun LibraryGridPage(
    shelf: HomeShelf,
    gridState: LazyGridState,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onNewPlaylist: (() -> Unit)? = null,
    richLibraryCards: Boolean = false,
    isOffline: Boolean = false,
    downloadedCollectionIds: Set<String> = emptySet(),
    localPlaylistIds: Set<String> = emptySet(),
) {
    val pinnedPlaylists by AppUi.host.pinnedPlaylists.collectAsStateWithLifecycle()
    val librarySort by AppUi.host.librarySort.collectAsStateWithLifecycle()
    val artistSort by AppUi.host.artistSort.collectAsStateWithLifecycle()
    val activityStats by AppUi.host.activityStats.collectAsStateWithLifecycle()
    val libraryViewMode by AppUi.host.libraryViewMode.collectAsStateWithLifecycle()
    val reduceAnimation by AppUi.host.reduceAnimation.collectAsStateWithLifecycle()

    val sortedShelf = remember(shelf, pinnedPlaylists, librarySort) {
        shelf.copy(items = shelf.items.withCloudDateOrder(librarySort))
            .sortedForLibrary(librarySort).pinnedFirst(pinnedPlaylists)
    }
    val projectedItems = remember(
        sortedShelf,
        isOffline,
        downloadedCollectionIds,
        localPlaylistIds,
        librarySort,
        pinnedPlaylists,
        activityStats,
    ) {
        projectLibraryItems(
            items = sortedShelf.items,
            isOffline = isOffline,
            downloadedCollectionIds = downloadedCollectionIds,
            localPlaylistIds = localPlaylistIds,
            librarySort = librarySort,
            pinnedPlaylists = pinnedPlaylists.toSet(),
            activityStats = activityStats,
        )
    }
    val pinned = remember(pinnedPlaylists) { pinnedPlaylists.toHashSet() }
    val keys = rememberShelfKeys(projectedItems.map { it.item })
    val listState = rememberLazyListState()

    LaunchedEffect(libraryViewMode) {
        val totalCount = projectedItems.size + if (onNewPlaylist != null) 1 else 0
        if (totalCount > 0) {
            if (libraryViewMode == LibraryViewMode.LIST) {
                val target = gridState.firstVisibleItemIndex.coerceIn(0, totalCount - 1)
                listState.scrollToItem(target)
            } else {
                val target = listState.firstVisibleItemIndex.coerceIn(0, totalCount - 1)
                gridState.scrollToItem(target)
            }
        }
    }

    SharedTransitionLayout(modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = libraryViewMode,
            transitionSpec = {
                if (reduceAnimation) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    fadeIn(tween(150, delayMillis = 60, easing = FastOutSlowInEasing)) togetherWith
                        fadeOut(tween(90, easing = FastOutSlowInEasing))
                }
            },
            label = "library_grid_page_morph",
        ) { mode ->
            when (mode) {
                LibraryViewMode.GRID -> {
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        val available = maxWidth - PAGE_GUTTER * 2
                        val columns = if (richLibraryCards) compactLibraryColumns(available, LocalDensity.current.fontScale)
                        else libraryGrid(available).columns
                        FastScroller(
                            gridState = gridState,
                            contentPadding = contentPadding,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(columns),
                                state = gridState,
                                contentPadding = contentPadding,
                                horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING),
                                verticalArrangement = Arrangement.spacedBy(20.dp),
                                modifier = Modifier.padding(horizontal = PAGE_GUTTER),
                            ) {
                                if (onNewPlaylist != null) {
                                    item(key = "leading", contentType = LazyContent.LEADING_CARD) {
                                        NewShelfCard(
                                            icon = BitChordIcons.Plus,
                                            label = stringResource(Res.string.new_playlist),
                                            subtitle = stringResource(Res.string.saved_to_youtube_music),
                                            onClick = onNewPlaylist,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                                gridItemsIndexed(
                                    projectedItems,
                                    key = { index, _ -> keys[index] },
                                    contentType = { _, _ -> LazyContent.CARD },
                                ) { index, projected ->
                                    val item = projected.item
                                    val sharedKey = keys[index]
                                    ShelfCard(
                                        item = item,
                                        onClick = { onItemClick(item) },
                                        onLongPress = { onItemLongPress(item) },
                                        modifier = Modifier.fillMaxWidth(),
                                        isPinned = item.browseId != null && item.browseId in pinned,
                                        badge = projected.metadata.badge,
                                        dimmed = projected.metadata.isDimmed,
                                        artwork = libraryCardArtwork(item, richLibraryCards),
                                        artworkModifier = Modifier.librarySharedBounds(
                                            key = "lib_art:$sharedKey",
                                            sharedTransitionScope = this@SharedTransitionLayout,
                                            animatedVisibilityScope = this@AnimatedContent,
                                            reduceAnimation = reduceAnimation,
                                        ),
                                        titleModifier = Modifier.librarySharedBounds(
                                            key = "lib_title:$sharedKey",
                                            sharedTransitionScope = this@SharedTransitionLayout,
                                            animatedVisibilityScope = this@AnimatedContent,
                                            reduceAnimation = reduceAnimation,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
                LibraryViewMode.LIST -> {
                    FastScroller(
                        listState = listState,
                        contentPadding = contentPadding,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        LazyColumn(
                            state = listState,
                            contentPadding = contentPadding,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            if (onNewPlaylist != null) {
                                item(key = "leading", contentType = LazyContent.LEADING_CARD) {
                                    NewPlaylistActionRow(onClick = onNewPlaylist)
                                }
                            }
                            itemsIndexed(
                                projectedItems,
                                key = { index, _ -> keys[index] },
                                contentType = { _, _ -> LazyContent.BROWSE_ROW },
                            ) { index, projected ->
                                val item = projected.item
                                val sharedKey = keys[index]
                                LibraryItemRow(
                                    item = item,
                                    isPinned = item.browseId != null && item.browseId in pinned,
                                    isArtist = isArtistItem(item),
                                    albumSleeve = richLibraryCards && libraryArtworkType(item) == BrowseType.ALBUM,
                                    badge = projected.metadata.badge,
                                    dimmed = projected.metadata.isDimmed,
                                    onClick = { onItemClick(item) },
                                    onLongPress = { onItemLongPress(item) },
                                    artworkModifier = Modifier.librarySharedBounds(
                                        key = "lib_art:$sharedKey",
                                        sharedTransitionScope = this@SharedTransitionLayout,
                                        animatedVisibilityScope = this@AnimatedContent,
                                        reduceAnimation = reduceAnimation,
                                    ),
                                    titleModifier = Modifier.librarySharedBounds(
                                        key = "lib_title:$sharedKey",
                                        sharedTransitionScope = this@SharedTransitionLayout,
                                        animatedVisibilityScope = this@AnimatedContent,
                                        reduceAnimation = reduceAnimation,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Moves whichever of this shelf's cards are in [pinned] to the front, in the order they were pinned.
 */
private fun HomeShelf.pinnedFirst(pinned: List<String>): HomeShelf {
    if (pinned.isEmpty()) return this
    val byId = items.filter { it.browseId != null }.associateBy { it.browseId }
    val pinnedItems = pinned.mapNotNull { byId[it] }
    if (pinnedItems.isEmpty()) return this
    val pinnedSet = pinnedItems.toSet()
    return copy(items = pinnedItems + items.filter { it !in pinnedSet })
}

/**
 * Sorts shelf items alphabetically when requested.
 */
private fun HomeShelf.sortedForLibrary(sort: LibrarySort): HomeShelf = when (sort) {
    LibrarySort.DEFAULT,
    LibrarySort.RECENTLY_PLAYED,
    LibrarySort.MOST_PLAYED,
    LibrarySort.DATE_NEWEST,
    LibrarySort.DATE_OLDEST,
    LibrarySort.RECENTLY_MODIFIED -> this
    LibrarySort.TITLE_ASC -> copy(items = items.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }))
    LibrarySort.TITLE_DESC -> copy(
        items = items.sortedWith(compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.title }),
    )
}

/** The library feed whose cards are the account's own. */
private const val PLAYLISTS = YtMusicRepository.PLAYLISTS_SHELF
