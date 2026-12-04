package com.music.bitchord.ui.screens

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
) {
    val haptics = rememberHaptics()
    var sectionIndex by rememberSaveable { mutableIntStateOf(0) } // 0 = Podcasts, 1 = Audiobooks
    val podcastsLabel = stringResource(R.string.podcasts)
    val audiobooksLabel = stringResource(R.string.audiobooks)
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
    val shouldLoadMore by remember(feedState, sectionIndex) {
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

    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        PullToRefreshBox(
            isRefreshing = refreshing && sectionIndex == 0,
            onRefresh = { if (sectionIndex == 0) onRefresh() },
            state = pullState,
            modifier = Modifier.fillMaxSize(),
        ) {
            if (sectionIndex == 0) {
                LazyColumn(
                    state = listState,
                    contentPadding = contentPadding,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    item(key = "header_controls") {
                        PodcastsTopSectionHeader(
                            title = podcastsLabel,
                            podcastsLabel = podcastsLabel,
                            audiobooksLabel = audiobooksLabel,
                            selectedIndex = sectionIndex,
                            onSelectSection = {
                                haptics.play(Haptic.Select)
                                sectionIndex = it
                            },
                            query = podcastQuery,
                            onQueryChange = { podcastQuery = it },
                            searchPlaceholder = stringResource(R.string.podcasts_search_hint),
                        )
                    }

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
                            if (freshShows.isNotEmpty() && PodcastShelfSlot.FRESH_SHOWS !in hiddenPodcastShelves) {
                                item(key = "fresh_shows") {
                                    PodcastShowCarousel(
                                        title = stringResource(R.string.podcasts_new_episodes_shelf),
                                        items = freshShows,
                                        onShowClick = onShowClick,
                                        onLongPress = onItemLongPress,
                                    )
                                }
                            }
                            if (PodcastShelfSlot.FOR_YOU !in hiddenPodcastShelves) {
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
                            val shelves = PodcastsDial.shelvesUnder(feed)
                                .filterNot { it.title in hiddenPodcastShelves }
                            itemsIndexed(
                                items = shelves,
                                key = { idx, shelf -> "pod_shelf_${idx}_${shelf.title}" },
                            ) { _, shelf ->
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
                                    PodcastsCustomizeFooterButton(onClick = onCustomize)
                                }
                            }
                        }
                    }
                }
            }
            } else {
                AudiobooksSectionContent(
                    contentPadding = contentPadding,
                    podcastsLabel = podcastsLabel,
                    audiobooksLabel = audiobooksLabel,
                    selectedIndex = sectionIndex,
                    onSelectSection = {
                        haptics.play(Haptic.Select)
                        sectionIndex = it
                    },
                    query = audiobookQuery,
                    onQueryChange = { audiobookQuery = it },
                    bookmarks = bookmarks,
                    onOpenBook = openBook,
                    onForgetBookmark = { bookId -> AudiobookProgress.forget(context, bookId) },
                )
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
private fun AudiobooksSectionContent(
    contentPadding: PaddingValues,
    podcastsLabel: String,
    audiobooksLabel: String,
    selectedIndex: Int,
    onSelectSection: (Int) -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    bookmarks: List<AudiobookBookmark>,
    onOpenBook: (AudiobookSummary) -> Unit,
    onForgetBookmark: (String) -> Unit,
) {
    val term = query.trim()
    val cached = AudiobookListCache.pages[term]
    var books by remember(term) { mutableStateOf(cached?.first.orEmpty()) }
    var hasMore by remember(term) { mutableStateOf(cached?.second ?: false) }
    var loading by remember(term) { mutableStateOf(cached == null) }
    var loadingMore by remember { mutableStateOf(false) }
    var failed by remember(term) { mutableStateOf(false) }
    var retry by rememberSaveable { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    LaunchedEffect(term, retry) {
        if (AudiobookListCache.pages[term] != null && !failed) return@LaunchedEffect
        loading = true
        failed = false
        if (term.isNotEmpty()) delay(280)
        try {
            val page = LibriVox.search(term, page = 1)
            books = page.books
            hasMore = page.hasMore
            AudiobookListCache.pages[term] = page.books to page.hasMore
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            if (books.isEmpty()) failed = true
        } finally {
            loading = false
        }
    }

    val shouldLoadMore by remember(term, hasMore, loading, loadingMore, books.size) {
        derivedStateOf {
            if (!hasMore || loading || loadingMore || books.isEmpty()) return@derivedStateOf false
            val layout = listState.layoutInfo
            val last = layout.visibleItemsInfo.lastOrNull()?.index ?: 0
            layout.totalItemsCount > 0 && last >= layout.totalItemsCount - 4
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (!shouldLoadMore) return@LaunchedEffect
        loadingMore = true
        val nextPage = (books.size / LibriVox.PAGE_SIZE) + 1
        try {
            val page = LibriVox.search(term, page = nextPage)
            val combined = (books + page.books).distinctBy { it.id }
            books = combined
            hasMore = page.hasMore
            AudiobookListCache.pages[term] = combined to page.hasMore
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            hasMore = false
        } finally {
            loadingMore = false
        }
    }

    LazyColumn(
        state = listState,
        contentPadding = contentPadding,
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "audiobooks_header") {
            PodcastsTopSectionHeader(
                title = audiobooksLabel,
                podcastsLabel = podcastsLabel,
                audiobooksLabel = audiobooksLabel,
                selectedIndex = selectedIndex,
                onSelectSection = onSelectSection,
                query = query,
                onQueryChange = onQueryChange,
                searchPlaceholder = stringResource(R.string.audiobooks_search_hint),
            )
        }

        if (term.isEmpty() && bookmarks.isNotEmpty()) {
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
                                    .clickable { onOpenBook(mark.book) },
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
                                            onClick = { onForgetBookmark(mark.book.id) },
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

        if (term.isEmpty()) {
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
            loading -> {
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
            failed -> {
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
                        Button(onClick = { retry++ }) {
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
                            .clickable { onOpenBook(book) }
                            .padding(horizontal = PAGE_GUTTER, vertical = 6.dp),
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
                if (loadingMore) {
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
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val pillBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.72f else 0.88f)
    val pillBorder = if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PAGE_GUTTER),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.displayLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(top = 8.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MorphingTabPill(
                label = podcastsLabel,
                icon = BitChordIcons.Podcasts,
                expanded = selectedIndex == 0,
                isDark = isDark,
                reduceAnimation = reduceAnimation,
                defaultBg = pillBg,
                defaultBorder = pillBorder,
                onClick = { onSelectSection(0) },
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
                    .clip(CircleShape)
                    .background(pillBg, CircleShape)
                    .border(0.75.dp, pillBorder, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                SearchField(
                    query = query,
                    onQueryChange = onQueryChange,
                    onSubmit = {},
                    placeholder = searchPlaceholder,
                    containerColor = Color.Transparent,
                    shape = CircleShape,
                    height = 46.dp,
                )
            }
            MorphingTabPill(
                label = audiobooksLabel,
                icon = Icons.Rounded.MenuBook,
                expanded = selectedIndex == 1,
                isDark = isDark,
                reduceAnimation = reduceAnimation,
                defaultBg = pillBg,
                defaultBorder = pillBorder,
                onClick = { onSelectSection(1) },
            )
        }
    }
}

@Composable
private fun MorphingTabPill(
    label: String,
    icon: ImageVector,
    expanded: Boolean,
    isDark: Boolean,
    reduceAnimation: Boolean,
    defaultBg: Color,
    defaultBorder: Color,
    onClick: () -> Unit,
) {
    val activeBg = MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.24f else 0.14f)
    val activeBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    val bgColor by animateColorAsState(
        targetValue = if (expanded) activeBg else defaultBg,
        animationSpec = if (reduceAnimation) snap() else tween(220),
        label = "podcastMorphPillBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (expanded) activeBorder else defaultBorder,
        animationSpec = if (reduceAnimation) snap() else tween(220),
        label = "podcastMorphPillBorder",
    )
    val contentTint by animateColorAsState(
        targetValue = if (expanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        animationSpec = if (reduceAnimation) snap() else tween(220),
        label = "podcastMorphPillTint",
    )

    Row(
        modifier = Modifier
            .height(46.dp)
            .animateContentSize(
                animationSpec = if (reduceAnimation) snap() else spring(dampingRatio = 0.82f, stiffness = 460f),
            )
            .clip(CircleShape)
            .background(bgColor, CircleShape)
            .border(0.75.dp, borderColor, CircleShape)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = if (expanded) 14.dp else 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = contentTint,
            modifier = Modifier.size(19.dp),
        )
        AnimatedVisibility(
            visible = expanded,
            enter = if (reduceAnimation) fadeIn(snap()) else fadeIn(tween(180)) + expandHorizontally(tween(220)),
            exit = if (reduceAnimation) fadeOut(snap()) else fadeOut(tween(140)) + shrinkHorizontally(tween(200)),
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
private fun PodcastsCustomizeFooterButton(onClick: () -> Unit) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val shape = RoundedCornerShape(16.dp)
    val bg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.68f else 0.86f)
    val borderColor = if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.10f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PAGE_GUTTER, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .clip(shape)
                .background(bg, shape)
                .border(1.dp, borderColor, shape)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 24.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = stringResource(R.string.customize),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground,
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
