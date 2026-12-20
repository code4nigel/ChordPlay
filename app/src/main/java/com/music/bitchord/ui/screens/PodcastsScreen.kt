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

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkRemove
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.audiobooks.Audiobook
import com.music.bitchord.data.audiobooks.AudiobookBookmark
import com.music.bitchord.data.audiobooks.AudiobookProgress
import com.music.bitchord.data.audiobooks.AudiobookSummary
import com.music.bitchord.data.audiobooks.LibriVox
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.PODCAST_SHOW_PREFIX
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.model.isPodcastShow
import com.music.bitchord.data.podcasts.EpisodeProgress
import com.music.bitchord.data.podcasts.PodcastShelfSlot
import com.music.bitchord.data.podcasts.PodcastsDial
import com.music.bitchord.data.podcasts.PodcastsFeed
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.SearchField
import com.music.bitchord.ui.components.ShelfRow
import com.music.bitchord.ui.components.immediateTapDuringFling
import com.music.bitchord.ui.components.rememberImmediateTapGuard
import com.music.bitchord.ui.components.thumbnailBorder
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.icons.BitChordIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private object AudiobookListCache {
    val pages = HashMap<String, Pair<List<AudiobookSummary>, Boolean>>()
    val books = object : LinkedHashMap<String, Audiobook>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Audiobook>?) = size > 12
    }
}

/**
 * Combined Podcasts (Dial-inspired YouTube Music shows & episodes) and
 * Audiobooks (Melo-inspired LibriVox catalog) hub.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PodcastsScreen(
    feedState: UiState<PodcastsFeed>,
    loadingMore: Boolean,
    refreshing: Boolean,
    pullState: PullToRefreshState,
    listState: LazyListState,
    currentSong: Song?,
    isPlaying: Boolean,
    contentPadding: PaddingValues,
    onRetry: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onShowClick: (ShelfItem) -> Unit,
    onPlayEpisode: (ShelfItem, String) -> Unit,
    onPlaySearchedEpisode: (Song) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    onPlayAudiobook: (List<Song>, Int, Long) -> Unit,
    onCustomize: (() -> Unit)? = null,
    externalBrandLockup: Boolean = false,
) {
    val haptics = rememberHaptics()
    var sectionIndex by rememberSaveable { mutableIntStateOf(0) } // 0 = Podcasts, 1 = Audiobooks
    val podcastsLabel = stringResource(R.string.podcasts)
    val audiobooksLabel = stringResource(R.string.audiobooks)
    val podcastShelfOrder by AppSettings.podcastShelfOrder.collectAsStateWithLifecycle()
    val hiddenPodcastShelves by AppSettings.hiddenPodcastShelves.collectAsStateWithLifecycle()

    var podcastQuery by rememberSaveable { mutableStateOf("") }
    var audiobookQuery by rememberSaveable { mutableStateOf("") }
    var podcastSearchShows by remember { mutableStateOf<List<ShelfItem>>(emptyList()) }
    var podcastSearchEpisodes by remember { mutableStateOf<List<Song>>(emptyList()) }
    var podcastSearching by remember { mutableStateOf(false) }

    LaunchedEffect(podcastQuery, sectionIndex) {
        if (sectionIndex != 0) return@LaunchedEffect
        val q = podcastQuery.trim()
        if (q.length < 2) {
            podcastSearchShows = emptyList()
            podcastSearchEpisodes = emptyList()
            podcastSearching = false
            return@LaunchedEffect
        }
        delay(320)
        podcastSearching = true
        try {
            val (shows, episodes) = coroutineScope {
                val s = async { YtMusicRepository.searchShows(q).getOrDefault(emptyList()) }
                val e = async { YtMusicRepository.searchEpisodes(q).getOrDefault(emptyList()) }
                s.await() to e.await()
            }
            podcastSearchShows = shows
            podcastSearchEpisodes = episodes
            EpisodeProgress.know(episodes.map { it.videoId })
        } finally {
            podcastSearching = false
        }
    }

    val context = LocalContext.current
    val episodePlayed by EpisodeProgress.played.collectAsStateWithLifecycle()
    val bookmarks by remember(context) { AudiobookProgress.bookmarks(context) }.collectAsStateWithLifecycle()

    LaunchedEffect(feedState) {
        if (feedState is UiState.Success) {
            EpisodeProgress.load()
        }
    }

    var selectedBookSummary by remember { mutableStateOf<AudiobookSummary?>(null) }
    var selectedBook by remember { mutableStateOf<Audiobook?>(null) }
    var selectedBookLoading by remember { mutableStateOf(false) }
    var selectedBookError by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val openBook: (AudiobookSummary) -> Unit = { summary ->
        selectedBookSummary = summary
        selectedBook = AudiobookListCache.books[summary.id]
        selectedBookError = false
        if (selectedBook == null) {
            selectedBookLoading = true
            scope.launch {
                try {
                    val fetched = runCatching { LibriVox.book(summary.id) }.getOrNull()
                    if (fetched != null) {
                        AudiobookListCache.books[summary.id] = fetched
                        selectedBook = fetched
                    } else {
                        selectedBookError = true
                    }
                } finally {
                    selectedBookLoading = false
                }
            }
        } else {
            selectedBookLoading = false
        }
    }

    // Trigger pagination near the end of the Podcasts feed
    val shouldLoadMore by remember(feedState, sectionIndex, podcastQuery) {
        derivedStateOf {
            if (sectionIndex != 0 || podcastQuery.isNotBlank()) return@derivedStateOf false
            val feed = (feedState as? UiState.Success)?.data ?: return@derivedStateOf false
            if (feed.continuation == null) return@derivedStateOf false
            val layout = listState.layoutInfo
            val last = layout.visibleItemsInfo.lastOrNull()?.index ?: 0
            layout.totalItemsCount > 0 && last >= layout.totalItemsCount - 3
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) onLoadMore()
    }

    // Audiobooks paging & state kept hoisted so switching tabs preserves the header animation continuously
    val bookTerm = audiobookQuery.trim()
    val cachedBooks = AudiobookListCache.pages[bookTerm]
    var books by remember(bookTerm) { mutableStateOf(cachedBooks?.first.orEmpty()) }
    var booksHasMore by remember(bookTerm) { mutableStateOf(cachedBooks?.second ?: false) }
    var booksLoading by remember(bookTerm) { mutableStateOf(cachedBooks == null) }
    var booksLoadingMore by remember { mutableStateOf(false) }
    var booksFailed by remember(bookTerm) { mutableStateOf(false) }
    var booksRetry by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(sectionIndex, bookTerm, booksRetry) {
        if (sectionIndex != 1) return@LaunchedEffect
        if (AudiobookListCache.pages[bookTerm] != null && !booksFailed) return@LaunchedEffect
        booksLoading = true
        booksFailed = false
        if (bookTerm.isNotEmpty()) delay(280)
        try {
            val page = LibriVox.search(bookTerm, page = 1)
            books = page.books
            booksHasMore = page.hasMore
            AudiobookListCache.pages[bookTerm] = page.books to page.hasMore
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            if (books.isEmpty()) booksFailed = true
        } finally {
            booksLoading = false
        }
    }

    val shouldLoadMoreBooks by remember(sectionIndex, bookTerm, booksHasMore, booksLoading, booksLoadingMore, books.size) {
        derivedStateOf {
            if (sectionIndex != 1 || !booksHasMore || booksLoading || booksLoadingMore || books.isEmpty()) {
                return@derivedStateOf false
            }
            val layout = listState.layoutInfo
            val last = layout.visibleItemsInfo.lastOrNull()?.index ?: 0
            layout.totalItemsCount > 0 && last >= layout.totalItemsCount - 4
        }
    }
    LaunchedEffect(shouldLoadMoreBooks) {
        if (!shouldLoadMoreBooks) return@LaunchedEffect
        booksLoadingMore = true
        val nextPage = (books.size / LibriVox.PAGE_SIZE) + 1
        try {
            val page = LibriVox.search(bookTerm, page = nextPage)
            val combined = (books + page.books).distinctBy { it.id }
            books = combined
            booksHasMore = page.hasMore
            AudiobookListCache.pages[bookTerm] = combined to page.hasMore
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            booksHasMore = false
        } finally {
            booksLoadingMore = false
        }
    }

    val activeQuery = if (sectionIndex == 0) podcastQuery else audiobookQuery
    val activeTitle = if (sectionIndex == 0) podcastsLabel else audiobooksLabel
    val activeSearchPlaceholder = if (sectionIndex == 0) {
        stringResource(R.string.podcasts_search_hint)
    } else {
        stringResource(R.string.audiobooks_search_hint)
    }

    val effectiveContentPadding = if (externalBrandLockup) {
        PaddingValues(
            top = (contentPadding.calculateTopPadding() - 60.dp).coerceAtLeast(0.dp),
            bottom = contentPadding.calculateBottomPadding(),
        )
    } else {
        contentPadding
    }

    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        PullToRefreshBox(
            isRefreshing = refreshing && sectionIndex == 0,
            onRefresh = { if (sectionIndex == 0) onRefresh() },
            state = pullState,
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                state = listState,
                contentPadding = effectiveContentPadding,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                item(key = "header_controls") {
                    PodcastsTopSectionHeader(
                        title = activeTitle,
                        podcastsLabel = podcastsLabel,
                        audiobooksLabel = audiobooksLabel,
                        selectedIndex = sectionIndex,
                        onSelectSection = {
                            haptics.play(Haptic.Select)
                            sectionIndex = it
                        },
                        query = activeQuery,
                        onQueryChange = { newText ->
                            if (sectionIndex == 0) podcastQuery = newText else audiobookQuery = newText
                        },
                        searchPlaceholder = activeSearchPlaceholder,
                        externalBrandLockup = externalBrandLockup,
                    )
                }

                if (sectionIndex == 0) {

                val q = podcastQuery.trim()
                if (q.length >= 2) {
                    if (podcastSearching) {
                        item(key = "podcast_searching") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator()
                            }
                        }
                    } else if (podcastSearchShows.isEmpty() && podcastSearchEpisodes.isEmpty()) {
                        item(key = "podcast_no_results") {
                            Text(
                                text = stringResource(R.string.podcasts_no_results),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = PAGE_GUTTER),
                            )
                        }
                    } else {
                        if (podcastSearchShows.isNotEmpty()) {
                            item(key = "search_shows") {
                                PodcastShowCarousel(
                                    title = stringResource(R.string.podcasts_recommended_shows),
                                    items = podcastSearchShows,
                                    onShowClick = onShowClick,
                                    onLongPress = onItemLongPress,
                                )
                            }
                        }
                        if (podcastSearchEpisodes.isNotEmpty()) {
                            itemsIndexed(
                                items = podcastSearchEpisodes,
                                key = { idx, ep -> "ep_search_${idx}_${ep.videoId}" },
                            ) { _, ep ->
                                EpisodeListRow(
                                    title = ep.title,
                                    show = ep.artist,
                                    duration = ep.durationText,
                                    thumbnailUrl = ep.thumbnailUrl,
                                    playedPercent = EpisodeProgress.shown(
                                        ep.episode?.playedPercent ?: 0,
                                        episodePlayed[ep.videoId],
                                    ),
                                    isCurrent = currentSong?.videoId == ep.videoId,
                                    isPlaying = isPlaying,
                                    onClick = { onPlaySearchedEpisode(ep) },
                                )
                            }
                        }
                    }
                } else {
                    when (feedState) {
                        is UiState.Loading -> {
                            item(key = "podcasts_loading") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 48.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator()
                                }
                            }
                        }
                        is UiState.Error -> {
                            item(key = "podcasts_error") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = PAGE_GUTTER, vertical = 32.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        text = feedState.message,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Button(onClick = onRetry) {
                                        Text(stringResource(R.string.retry))
                                    }
                                }
                            }
                        }
                        is UiState.Success -> {
                            val feed = feedState.data
                            val freshShows = PodcastsDial.freshShows(feed.fresh, episodePlayed)
                            val dynamicShelves = PodcastsDial.shelvesUnder(feed)
                                .filterNot { it.title in hiddenPodcastShelves }
                            val dynamicByTitle = dynamicShelves.associateBy { it.title }
                            val available = buildList {
                                if (freshShows.isNotEmpty() && PodcastShelfSlot.FRESH_SHOWS !in hiddenPodcastShelves) {
                                    add(PodcastShelfSlot.FRESH_SHOWS)
                                }
                                if (feed.forYou != null && PodcastShelfSlot.FOR_YOU !in hiddenPodcastShelves) {
                                    add(PodcastShelfSlot.FOR_YOU)
                                }
                                dynamicShelves.forEach { add(it.title) }
                            }
                            val orderedTokens = if (podcastShelfOrder.isEmpty()) {
                                available
                            } else {
                                val availableSet = available.toSet()
                                val seen = HashSet<String>()
                                val result = ArrayList<String>(available.size)
                                podcastShelfOrder.forEach { token ->
                                    if (token in availableSet && seen.add(token)) result.add(token)
                                }
                                available.forEach { token ->
                                    if (seen.add(token)) result.add(token)
                                }
                                result
                            }
                            orderedTokens.forEachIndexed { idx, token ->
                                when (token) {
                                    PodcastShelfSlot.FRESH_SHOWS -> {
                                        item(key = "fresh_shows") {
                                            PodcastShowCarousel(
                                                title = stringResource(R.string.podcasts_new_episodes_shelf),
                                                items = freshShows,
                                                onShowClick = onShowClick,
                                                onLongPress = onItemLongPress,
                                            )
                                        }
                                    }
                                    PodcastShelfSlot.FOR_YOU -> {
                                        feed.forYou?.let { forYou ->
                                            item(key = "for_you_shows") {
                                                PodcastShowCarousel(
                                                    title = forYou.title,
                                                    items = forYou.items,
                                                    onShowClick = onShowClick,
                                                    onLongPress = onItemLongPress,
                                                )
                                            }
                                        }
                                    }
                                    else -> {
                                        val shelf = dynamicByTitle[token]
                                        if (shelf != null) {
                                            item(key = "pod_shelf_${idx}_${shelf.title}") {
                                                val isShowShelf = shelf.items.all { it.isPodcastShow }
                                                if (isShowShelf) {
                                                    PodcastShowCarousel(
                                                        title = shelf.title,
                                                        items = shelf.items,
                                                        onShowClick = onShowClick,
                                                        onLongPress = onItemLongPress,
                                                    )
                                                } else {
                                                    PodcastEpisodeShelf(
                                                        shelf = shelf,
                                                        episodePlayed = episodePlayed,
                                                        currentVideoId = currentSong?.videoId,
                                                        isPlaying = isPlaying,
                                                        onShowClick = onShowClick,
                                                        onPlayEpisode = { item -> onPlayEpisode(item, shelf.title) },
                                                        onLongPress = onItemLongPress,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            if (loadingMore) {
                                item(key = "podcasts_more_loading") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 16.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                    }
                                }
                            }
                            if (onCustomize != null && !loadingMore) {
                                item(key = "podcasts_customize_footer") {
                                    PodcastsCustomizeFooterButton(
                                        onClick = onCustomize,
                                        isScrollInProgress = { listState.isScrollInProgress },
                                    )
                                }
                            }
                        }
                    }
                }
                } else {
                    if (bookTerm.isEmpty() && bookmarks.isNotEmpty()) {
                        item(key = "audiobooks_continue") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = stringResource(R.string.audiobooks_continue_listening),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.padding(horizontal = PAGE_GUTTER),
                                )
                                ShelfRow(
                                    contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(bookmarks, key = { it.book.id }) { mark ->
                                        Box(
                                            modifier = Modifier
                                                .width(142.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .clickable { openBook(mark.book) },
                                        ) {
                                            Column {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .aspectRatio(1f)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .thumbnailBorder(RoundedCornerShape(12.dp))
                                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                                ) {
                                                    AsyncImage(
                                                        model = mark.book.coverUrl,
                                                        contentDescription = mark.book.title,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize(),
                                                    )
                                                    IconButton(
                                                        onClick = { AudiobookProgress.forget(context, mark.book.id) },
                                                        modifier = Modifier
                                                            .align(Alignment.TopEnd)
                                                            .padding(4.dp)
                                                            .size(28.dp)
                                                            .clip(CircleShape)
                                                            .background(Color.Black.copy(alpha = 0.55f)),
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.BookmarkRemove,
                                                            contentDescription = null,
                                                            tint = Color.White,
                                                            modifier = Modifier.size(16.dp),
                                                        )
                                                    }
                                                }
                                                Spacer(Modifier.height(6.dp))
                                                Text(
                                                    text = mark.book.title,
                                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                                    color = MaterialTheme.colorScheme.onBackground,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                if (mark.book.author.isNotBlank()) {
                                                    Text(
                                                        text = mark.book.author,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (bookTerm.isEmpty()) {
                        item(key = "audiobooks_popular_label") {
                            Text(
                                text = stringResource(R.string.audiobooks_popular),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.padding(horizontal = PAGE_GUTTER),
                            )
                        }
                    }

                    when {
                        booksLoading -> {
                            item(key = "books_loading") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 48.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator()
                                }
                            }
                        }
                        booksFailed -> {
                            item(key = "books_error") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = PAGE_GUTTER, vertical = 24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.podcasts_no_results),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Button(onClick = { booksRetry++ }) {
                                        Text(stringResource(R.string.retry))
                                    }
                                }
                            }
                        }
                        books.isEmpty() -> {
                            item(key = "books_empty") {
                                Text(
                                    text = stringResource(R.string.podcasts_no_results),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = PAGE_GUTTER),
                                )
                            }
                        }
                        else -> {
                            items(books, key = { it.id }) { book ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { openBook(book) }
                                        .padding(horizontal = PAGE_GUTTER, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(60.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .thumbnailBorder(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.MenuBook,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(22.dp),
                                        )
                                        AsyncImage(
                                            model = book.coverUrl,
                                            contentDescription = book.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = book.title,
                                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                            color = MaterialTheme.colorScheme.onBackground,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val sub = listOfNotNull(
                                            book.author.takeIf { it.isNotBlank() },
                                            book.runtime.takeIf { it.isNotBlank() },
                                        ).joinToString(" • ")
                                        if (sub.isNotBlank()) {
                                            Text(
                                                text = sub,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                            if (booksLoadingMore) {
                                item(key = "books_more") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 12.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    selectedBookSummary?.let { summary ->
        ModalBottomSheet(
            onDismissRequest = { selectedBookSummary = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            AudiobookDetailSheetContent(
                summary = summary,
                book = selectedBook,
                loading = selectedBookLoading,
                failed = selectedBookError,
                bookmark = bookmarks.firstOrNull { it.book.id == summary.id },
                onRetry = { openBook(summary) },
                onPlay = { chapterIndex, positionMs ->
                    val book = selectedBook ?: return@AudiobookDetailSheetContent
                    val tracks = book.tracks()
                    val chapter = book.chapters.getOrNull(chapterIndex) ?: return@AudiobookDetailSheetContent
                    AudiobookProgress.start(context, summary, chapter.fileName, positionMs)
                    onPlayAudiobook(tracks, chapterIndex, positionMs)
                    selectedBookSummary = null
                },
            )
        }
    }
}

@Composable
private fun PodcastsTopSectionHeader(
    title: String,
    podcastsLabel: String,
    audiobooksLabel: String,
    selectedIndex: Int,
    onSelectSection: (Int) -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    searchPlaceholder: String,
    externalBrandLockup: Boolean = false,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val density = LocalDensity.current
    val reservedLockupHeight = with(density) { 30.sp.toDp() }
    val containerBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.66f else 0.88f)
    val containerBorder = if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f)
    val dividerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isDark) 0.12f else 0.10f)
    val sheenBrush = remember(isDark) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (isDark) 0.07f else 0.36f),
                Color.Transparent,
            ),
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PAGE_GUTTER),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (externalBrandLockup) {
            Spacer(Modifier.height(44.dp + 6.dp + reservedLockupHeight + 6.dp))
        } else {
            AnimatedContent(
                targetState = title,
                transitionSpec = {
                    if (reduceAnimation) {
                        fadeIn(snap()) togetherWith fadeOut(snap())
                    } else {
                        (fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 5 }) togetherWith
                            (fadeOut(tween(140)) + slideOutVertically(tween(140)) { -it / 5 })
                    }
                },
                label = "podcastsTitleMorph",
            ) { currentTitle ->
                Text(
                    text = currentTitle,
                    style = MaterialTheme.typography.displayLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }

        // Single continuous unified frosted capsule containing [Podcasts | Search | Audiobooks]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .clip(CircleShape)
                .background(containerBg, CircleShape)
                .background(sheenBrush, CircleShape)
                .border(0.75.dp, containerBorder, CircleShape)
                .padding(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MorphingTabSegment(
                label = podcastsLabel,
                icon = BitChordIcons.Podcasts,
                expanded = selectedIndex == 0,
                isDark = isDark,
                reduceAnimation = reduceAnimation,
                onClick = { onSelectSection(0) },
            )
            Box(
                modifier = Modifier
                    .padding(horizontal = 2.dp)
                    .width(0.75.dp)
                    .height(20.dp)
                    .background(dividerColor),
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center,
            ) {
                SearchField(
                    query = query,
                    onQueryChange = onQueryChange,
                    onSubmit = {},
                    placeholder = searchPlaceholder,
                    containerColor = Color.Transparent,
                    shape = CircleShape,
                    height = 40.dp,
                    animatePlaceholder = !reduceAnimation,
                )
            }
            Box(
                modifier = Modifier
                    .padding(horizontal = 2.dp)
                    .width(0.75.dp)
                    .height(20.dp)
                    .background(dividerColor),
            )
            MorphingTabSegment(
                label = audiobooksLabel,
                icon = Icons.Rounded.MenuBook,
                expanded = selectedIndex == 1,
                isDark = isDark,
                reduceAnimation = reduceAnimation,
                onClick = { onSelectSection(1) },
            )
        }
    }
}

@Composable
private fun MorphingTabSegment(
    label: String,
    icon: ImageVector,
    expanded: Boolean,
    isDark: Boolean,
    reduceAnimation: Boolean,
    onClick: () -> Unit,
) {
    val activeBg = MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.24f else 0.14f)
    val bgColor by animateColorAsState(
        targetValue = if (expanded) activeBg else Color.Transparent,
        animationSpec = if (reduceAnimation) snap() else tween(240),
        label = "podcastMorphSegBg",
    )
    val contentTint by animateColorAsState(
        targetValue = if (expanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = if (reduceAnimation) snap() else tween(220),
        label = "podcastMorphSegTint",
    )

    Row(
        modifier = Modifier
            .fillMaxHeight()
            .animateContentSize(
                animationSpec = if (reduceAnimation) snap() else spring(dampingRatio = 0.80f, stiffness = 420f),
            )
            .clip(CircleShape)
            .background(bgColor, CircleShape)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = if (expanded) 12.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = contentTint,
            modifier = Modifier.size(18.dp),
        )
        AnimatedVisibility(
            visible = expanded,
            enter = if (reduceAnimation) fadeIn(snap()) else fadeIn(tween(200, delayMillis = 40)) + expandHorizontally(spring(dampingRatio = 0.82f, stiffness = 440f)),
            exit = if (reduceAnimation) fadeOut(snap()) else fadeOut(tween(120)) + shrinkHorizontally(spring(dampingRatio = 0.86f, stiffness = 480f)),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = contentTint,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun PodcastsCustomizeFooterButton(
    onClick: () -> Unit,
    isScrollInProgress: () -> Boolean = { false },
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val bg = if (isDark) Color.White else Color(0xFF141418)
    val contentColor = if (isDark) Color.Black else Color.White
    val tapGuard = rememberImmediateTapGuard()
    val guardedOnClick: () -> Unit = {
        if (!tapGuard.consumeIfDuplicate()) onClick()
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PAGE_GUTTER, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(bg, CircleShape)
                .immediateTapDuringFling(
                    isScrollInProgress = isScrollInProgress,
                    onClick = onClick,
                    guard = tapGuard,
                )
                .clickable(role = Role.Button, onClick = guardedOnClick)
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = stringResource(R.string.customize),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = contentColor,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PodcastShowCarousel(
    title: String,
    items: List<ShelfItem>,
    onShowClick: (ShelfItem) -> Unit,
    onLongPress: (ShelfItem) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = PAGE_GUTTER),
        )
        ShelfRow(
            contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items, key = { it.browseId ?: it.videoId ?: it.title }) { item ->
                Column(
                    modifier = Modifier
                        .width(146.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .combinedClickable(
                            onClick = { onShowClick(item) },
                            onLongClick = { onLongPress(item) },
                        ),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .thumbnailBorder(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = BitChordIcons.Podcasts,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(28.dp),
                        )
                        AsyncImage(
                            model = item.thumbnailUrl?.artworkAt(400),
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (item.subtitle.isNotBlank()) {
                        Text(
                            text = item.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PodcastEpisodeShelf(
    shelf: HomeShelf,
    episodePlayed: Map<String, Int>,
    currentVideoId: String?,
    isPlaying: Boolean,
    onShowClick: (ShelfItem) -> Unit,
    onPlayEpisode: (ShelfItem) -> Unit,
    onLongPress: (ShelfItem) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = shelf.title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = PAGE_GUTTER),
        )
        ShelfRow(
            contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(shelf.items, key = { it.videoId ?: it.browseId ?: it.title }) { item ->
                val active = item.videoId != null && item.videoId == currentVideoId
                val pct = item.videoId?.let { episodePlayed[it] } ?: 0
                Column(
                    modifier = Modifier
                        .width(216.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .combinedClickable(
                            onClick = {
                                if (item.videoId != null) onPlayEpisode(item)
                                else if (item.browseId?.startsWith(PODCAST_SHOW_PREFIX) == true) onShowClick(item)
                            },
                            onLongClick = { onLongPress(item) },
                        ),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(12.dp))
                            .thumbnailBorder(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        AsyncImage(
                            model = item.thumbnailUrl?.artworkAt(480),
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        item.durationText?.let { dur ->
                            Surface(
                                color = Color.Black.copy(alpha = 0.72f),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp),
                            ) {
                                Text(
                                    text = dur,
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                        if (active) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(8.dp)
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.9f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        if (pct > 0) {
                            LinearProgressIndicator(
                                progress = { pct / 100f },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .height(3.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (item.subtitle.isNotBlank()) {
                        Text(
                            text = item.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
private fun EpisodeListRow(
    title: String,
    show: String,
    duration: String?,
    thumbnailUrl: String?,
    playedPercent: Int,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = PAGE_GUTTER, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(10.dp))
                .thumbnailBorder(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Headphones,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            AsyncImage(
                model = thumbnailUrl?.artworkAt(240),
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (playedPercent > 0) {
                LinearProgressIndicator(
                    progress = { playedPercent / 100f },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val sub = listOfNotNull(show.takeIf { it.isNotBlank() }, duration).joinToString(" • ")
            if (sub.isNotBlank()) {
                Text(
                    text = sub,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (isCurrent) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun AudiobookDetailSheetContent(
    summary: AudiobookSummary,
    book: Audiobook?,
    loading: Boolean,
    failed: Boolean,
    bookmark: AudiobookBookmark?,
    onRetry: () -> Unit,
    onPlay: (Int, Long) -> Unit,
) {
    val resumeIndex = remember(book, bookmark) {
        if (book == null || bookmark == null) 0
        else book.chapters.indexOfFirst { it.fileName == bookmark.fileName }.coerceAtLeast(0)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = summary.coverUrl,
                contentDescription = summary.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(84.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .thumbnailBorder(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = summary.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (summary.author.isNotBlank()) {
                    Text(
                        text = summary.author,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (book != null) {
                    Text(
                        text = stringResource(R.string.audiobooks_chapters_count, book.chapters.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        when {
            loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
            failed -> {
                OutlinedButton(onClick = onRetry, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.retry))
                }
            }
            book != null -> {
                Button(
                    onClick = { onPlay(resumeIndex, bookmark?.positionMs ?: 0L) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape,
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(
                            if (bookmark != null) R.string.audiobooks_resume_book else R.string.audiobooks_play_book,
                        ),
                    )
                }
                if (book.description.isNotBlank()) {
                    Text(
                        text = book.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    itemsIndexed(book.chapters, key = { idx, ch -> "${idx}_${ch.fileName}" }) { idx, chapter ->
                        val isSaved = bookmark?.fileName == chapter.fileName
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onPlay(idx, 0L) }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${idx + 1}.",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(28.dp),
                            )
                            Text(
                                text = chapter.title,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = if (isSaved) FontWeight.SemiBold else FontWeight.Normal,
                                ),
                                color = if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            chapter.durationSec?.takeIf { it > 0 }?.let { sec ->
                                val h = sec / 3600
                                val m = (sec % 3600) / 60
                                val s = sec % 60
                                Text(
                                    text = if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
