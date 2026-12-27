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
package com.music.bitchord.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.music.bitchord.R
import com.music.bitchord.auth.AuthStore
import com.music.bitchord.auth.GoogleAccountSession
import com.music.bitchord.auth.YouTubeProfile
import com.music.bitchord.auth.profileId
import com.music.bitchord.auth.sessionId
import com.music.bitchord.auth.adjacentProfile
import com.music.bitchord.data.AppUpdateChecker
import com.music.bitchord.data.FestivalRemoteConfig
import com.music.bitchord.data.LocalMediaRepository
import com.music.bitchord.data.LikeState
import com.music.bitchord.data.NetworkMonitor
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.melody.MelodyEngine
import com.music.bitchord.data.melody.MelodyMood
import com.music.bitchord.data.melody.MelodyRules
import com.music.bitchord.data.melody.MelodyStatus
import com.music.bitchord.data.melody.MelodyStore
import com.music.bitchord.data.presence.AndroidPresence
import com.music.bitchord.data.stats.ArtistFacts
import com.music.bitchord.data.model.SPOTIFY_MISSING_PREFIX
import com.music.bitchord.data.model.SPOTIFY_PENDING_PREFIX
import com.music.bitchord.data.spotify.SPOTIFY_PAGE_PREFIX
import com.music.bitchord.data.spotify.SpotifyImporter
import com.music.bitchord.data.spotify.SpotifyLibrary
import com.music.bitchord.data.spotify.SpotifyTrack
import com.music.bitchord.data.lyrics.EmbeddedLyrics
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsRepository
import com.music.bitchord.data.lyrics.LyricsSource
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.HomeShelfKey
import com.music.bitchord.data.settings.SpeedDialSource
import com.music.bitchord.data.mixes.MixesDialEngine
import com.music.bitchord.data.innertube.Innertube
import com.music.bitchord.data.innertube.PlaybackTracker
import com.music.bitchord.data.innertube.StreamResolver
import com.music.bitchord.data.innertube.InnertubeParser
import com.music.bitchord.auth.CapturedSession
import com.music.bitchord.auth.WebSessionMode
import com.music.bitchord.data.model.Account
import com.music.bitchord.data.model.AccountChannel
import com.music.bitchord.data.model.BrowseItem
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.DetailPage
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.HomeShelfSlot
import com.music.bitchord.data.model.KeyedMix
import com.music.bitchord.data.model.orderHomeShelfIds
import com.music.bitchord.data.model.orderRawHomeShelves
import com.music.bitchord.data.model.withoutRepeatsOf
import com.music.bitchord.data.podcasts.EpisodeProgress
import com.music.bitchord.data.podcasts.KnownEpisodes
import com.music.bitchord.data.podcasts.PodcastsDial
import com.music.bitchord.data.podcasts.PodcastsFeed
import com.music.bitchord.data.podcasts.isPodcastTile
import com.music.bitchord.data.model.LibraryPage
import com.music.bitchord.data.model.LibraryState
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.MoodGenre
import com.music.bitchord.data.model.MoodGenreSection
import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.data.model.PlaylistPrivacy
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.SongMenu
import com.music.bitchord.data.model.SubscriptionState
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.model.UserPlaylist
import com.music.bitchord.playback.QueueSource
import com.music.bitchord.ui.components.HomeMood
import com.music.bitchord.ui.components.PlaylistMembershipCache
import com.music.bitchord.data.model.SearchHistoryEntity
import com.music.bitchord.data.model.EntityType
import com.music.bitchord.data.settings.SearchHistory
import com.music.bitchord.download.Downloads
import com.music.bitchord.download.PlaylistDownloadProfile
import com.music.bitchord.download.PlaylistDownloadSync
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.music.bitchord.playback.AndroidAutomixStudio
import com.music.bitchord.playback.PendingQueuePlaylist
import com.music.bitchord.playback.queueMixProfile
import com.music.bitchord.playback.snapshotQueuePlaylist
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import com.music.bitchord.data.sources.SourceKind
import com.music.bitchord.data.sources.SourceRegistry
import com.music.bitchord.data.sources.AddonSource
import com.music.bitchord.data.sources.SourceResolver
import com.music.bitchord.data.sources.TrackMatcher
import com.music.bitchord.playback.AudioCache
import com.music.bitchord.playback.StreamChoice
import com.music.bitchord.data.spotify.LocalPlaylist
import com.music.bitchord.download.SavedCollection
import com.music.bitchord.ui.screens.CACHE_FOLDER_BROWSE_ID
import com.music.bitchord.ui.screens.OFFLINE_SEARCH_FILTERS
import com.music.bitchord.ui.screens.ON_DEVICE_BROWSE_ID
import com.music.bitchord.ui.screens.OfflineDetailSource
import com.music.bitchord.ui.screens.OfflineHomeSnapshot
import com.music.bitchord.ui.screens.OfflineSearchBadge
import com.music.bitchord.ui.screens.OnDeviceAlbumEntry
import com.music.bitchord.ui.screens.OnDeviceSongEntry
import com.music.bitchord.ui.screens.buildOfflineHomeSnapshot
import com.music.bitchord.ui.screens.matchesSearch
import com.music.bitchord.ui.screens.mergeOnDeviceSongs
import com.music.bitchord.ui.screens.projectOfflineSearch
import com.music.bitchord.ui.screens.resolveOfflineDetailEligibility
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

data class BulkAddProgress(
    val currentSongIndex: Int,
    val totalSongs: Int,
    val currentBatch: Int,
    val totalBatches: Int,
    val playlistTitle: String,
    val estimatedRemainingSeconds: Long,
    val isComplete: Boolean = false,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val savedQueueMixes by lazy { com.music.bitchord.playback.SavedQueueMixes(app) }
    private val _queuePlaylistSave = MutableStateFlow<QueuePlaylistSaveState?>(null)
    internal val queuePlaylistSave = _queuePlaylistSave.asStateFlow()

    private val authStore = com.music.bitchord.BitChordApplication.authStore
    internal val playlistDownloadSync = PlaylistDownloadSync(app, viewModelScope, ::playlistDownloadProfile)

    internal fun playlistDownloadProfile(): PlaylistDownloadProfile {
        val profile = authStore.queueMixProfile()
        return PlaylistDownloadProfile(profile?.accountId, profile?.profileId)
    }
    private val pickerMembership = PlaylistPickerMembership(viewModelScope, authStore::queueMixProfile)

    internal fun observePickerMembership(songId: String): StateFlow<PlaylistPickerMembershipState> {
        val profile = authStore.queueMixProfile()
        if (profile != null) {
            _detailStack.value.forEach { page ->
                if (page.type != BrowseType.PLAYLIST) return@forEach
                val songs = (page.songs as? UiState.Success)?.data ?: return@forEach
                val row = songs.firstOrNull { it.videoId == songId }?.setVideoId ?: return@forEach
                pickerMembership.seedFromPlaylist(profile, songId, page.browseId, row)
            }
        }
        return pickerMembership.observe(profile, songId)
    }

    internal fun refreshPickerMembership(songId: String) {
        pickerMembership.refresh(authStore.queueMixProfile(), songId)
    }

    private val _signedIn = MutableStateFlow(authStore.isSignedIn)
    val signedIn: StateFlow<Boolean> = _signedIn.asStateFlow()

    /** All loaded raw Home shelves before visibility filtering and user ordering. */
    private val _homeRaw = MutableStateFlow<List<HomeShelf>>(emptyList())

    /**
     * Loaded Home shelf titles in effective display order, including hidden shelves
     * so Settings can display and re-enable them.
     */
    private val _homeShelfTitles = MutableStateFlow<List<String>>(emptyList())
    val homeShelfTitles: StateFlow<List<String>> = _homeShelfTitles.asStateFlow()

    private val _home = MutableStateFlow<UiState<List<HomeShelf>>>(UiState.Loading)
    val home: StateFlow<UiState<List<HomeShelf>>> = _home.asStateFlow()

    private val _podcastsFeed = MutableStateFlow<UiState<PodcastsFeed>>(UiState.Loading)
    val podcastsFeed: StateFlow<UiState<PodcastsFeed>> = _podcastsFeed.asStateFlow()

    private val _podcastsLoadingMore = MutableStateFlow(false)
    val podcastsLoadingMore: StateFlow<Boolean> = _podcastsLoadingMore.asStateFlow()

    private data class PodcastsBundle(
        val home: Result<com.music.bitchord.data.model.HomeFeed>,
        val landing: Result<List<HomeShelf>>,
        val followed: List<ShelfItem>,
        val newEpisodes: List<Song>,
    )

    private var podcastsLoadedIdentity: String? = null
    private var podcastsLoadInFlight = false

    /**
     * Token for the next page of Home shelves; null once there's nothing
     * more. Declared here rather than by [loadMoreHome] because [init] calls
     * [loadHome] synchronously up to its first suspension point — a property
     * declared after [init] would still be null when that runs.
     */
    private var homeContinuation: String? = null
    private var homeContinuationInFlight = false

    /** Titles already on screen, so a later page can't repeat a shelf. */
    private val homeSeenTitles = mutableSetOf<String>()

    private val _homeLoadingMore = MutableStateFlow(false)

    /**
     * Requests still filling out the first Play page. The core feed and each
     * supplement browse run in parallel and publish as they land, so the list
     * goes Success while several shelves are still on the wire — counted here
     * so the feed can say more is coming instead of just ending mid-load.
     */
    private val _homePendingShelves = MutableStateFlow(0)

    /** True whenever shelves are still due at the end of the feed, from either source. */
    val homeLoadingMore: StateFlow<Boolean> =
        combine(_homeLoadingMore, _homePendingShelves) { paging, pending -> paging || pending > 0 }
            .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _homeRecentlyPlayedLoading = MutableStateFlow(false)
    val homeRecentlyPlayedLoading: StateFlow<Boolean> = _homeRecentlyPlayedLoading.asStateFlow()
    private val homeLoadGeneration = AtomicLong(0L)

    private val _explore = MutableStateFlow<UiState<List<MoodGenreSection>>>(UiState.Loading)
    val explore: StateFlow<UiState<List<MoodGenreSection>>> = _explore.asStateFlow()

    private val _liveStations = MutableStateFlow<UiState<List<ShelfItem>>>(UiState.Loading)
    val liveStations: StateFlow<UiState<List<ShelfItem>>> = _liveStations.asStateFlow()
    private var liveStationsJob: Job? = null
    private val mergedHomeLiveIds = mutableSetOf<String>()

    private val _radioMixes = MutableStateFlow<UiState<List<KeyedMix>>>(UiState.Loading)
    val radioMixes: StateFlow<UiState<List<KeyedMix>>> = _radioMixes.asStateFlow()

    private val _fallbackMoodMixes = MutableStateFlow<List<HomeShelf>>(emptyList())
    val fallbackMoodMixes: StateFlow<List<HomeShelf>> = _fallbackMoodMixes.asStateFlow()

    private var radioMixesLoadedIdentity: String? = null
    private var radioMixesJob: Job? = null

    private val _selectedMoodGenre = MutableStateFlow<MoodGenre?>(null)
    val selectedMoodGenre: StateFlow<MoodGenre?> = _selectedMoodGenre.asStateFlow()

    private val _moodGenreShelves = MutableStateFlow<UiState<List<HomeShelf>>>(UiState.Loading)
    val moodGenreShelves: StateFlow<UiState<List<HomeShelf>>> = _moodGenreShelves.asStateFlow()

    private val _selectedHomeMood = MutableStateFlow(HomeMood.ALL)
    val selectedHomeMood: StateFlow<HomeMood> = _selectedHomeMood.asStateFlow()

    private val _moodHomeFeed = MutableStateFlow<UiState<List<HomeShelf>>?>(null)
    val moodHomeFeed: StateFlow<UiState<List<HomeShelf>>?> = _moodHomeFeed.asStateFlow()

    private val homeMoodFeedCache = mutableMapOf<Pair<String?, HomeMood>, List<HomeShelf>>()
    private var homeMoodFeedJob: Job? = null

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _results = MutableStateFlow<UiState<List<SearchResult>>?>(null)
    val results: StateFlow<UiState<List<SearchResult>>?> = _results.asStateFlow()

    /** The mixed YouTube Music result page is the fast, useful default. */
    private val _filter = MutableStateFlow(SearchFilter.ALL)
    val filter: StateFlow<SearchFilter> = _filter.asStateFlow()

    private val _searchLoadingMore = MutableStateFlow(false)
    val searchLoadingMore: StateFlow<Boolean> = _searchLoadingMore.asStateFlow()

    /** Increments once per first-page request so the UI can reset its list. */
    private val _searchScrollReset = MutableStateFlow(0)
    val searchScrollReset: StateFlow<Int> = _searchScrollReset.asStateFlow()

    /** True while a committed search is in flight — gates suggestion/media callbacks. */
    private var searchSubmitted = false

    /**
     * What the search page offers while a query is being typed, led by the
     * query itself.
     *
     * Non-empty *is* the signal that the field is mid-edit, so the screen
     * needs no second flag: these rows are shown in place of the results
     * whenever there are any, and cleared the moment a search is actually run
     * — see [submitSearch], [searchFor].
     *
     * Element 0 is always the raw text as typed. It's put there by the
     * keystroke itself rather than taken from the response, so the row the
     * thumb is already heading for is correct before the network answers, and
     * stays correct if it never does — YouTube's list never contains the
     * half-typed text, only completions of it.
     */
    private val _suggestions = MutableStateFlow<List<String>>(emptyList())
    val suggestions: StateFlow<List<String>> = _suggestions.asStateFlow()

    /**
     * Live media results shown alongside typeahead suggestions. Populated by a
     * lightweight search that runs in parallel with text completions; the UI
     * renders these as playable track cards and browse items below the text
     * suggestion rows. Cleared when the user commits to a search or empties
     * the field.
     */
    private val _typeaheadResults = MutableStateFlow<List<SearchResult>>(emptyList())
    val typeaheadResults: StateFlow<List<SearchResult>> = _typeaheadResults.asStateFlow()

    /** Provenance badges for Offline Search song hits (`Downloaded`, `Local`, `Cached`). */
    private val _offlineSongBadges = MutableStateFlow<Map<String, OfflineSearchBadge>>(emptyMap())
    val offlineSongBadges: StateFlow<Map<String, OfflineSearchBadge>> = _offlineSongBadges.asStateFlow()

    /** Provenance badges for Offline Search playlist hits (`Downloaded`, `Local`). */
    private val _offlineBrowseBadges = MutableStateFlow<Map<String, OfflineSearchBadge>>(emptyMap())
    val offlineBrowseBadges: StateFlow<Map<String, OfflineSearchBadge>> = _offlineBrowseBadges.asStateFlow()

    @Volatile
    private var onDeviceEntriesLoaded = false

    @Volatile
    private var cachedSongsLoaded = false

    @Volatile
    private var cachedSongsSnapshot: List<Song> = emptyList()

    private fun isOfflineNow(): Boolean =
        AppSettings.offlineMode.value || !NetworkMonitor.online.value

    /** Where the Search tab looks — see [setSearchSource]. */
    private val _searchSource = MutableStateFlow(SearchSource.YOUTUBE)
    val searchSource: StateFlow<SearchSource> = _searchSource.asStateFlow()

    /** Every track in the Local Music folder, read when the Library source is picked. */
    private val _librarySongs = MutableStateFlow<UiState<List<Song>>>(UiState.Loading)
    private var librarySongsJob: Job? = null
    private var localMusicDetailJob: Job? = null

    /**
     * The Library source's answer for the current query: the Local Music
     * folder narrowed by the same match its own filter box uses, so the two
     * places never disagree about what is on the device. Null while the field
     * is empty — there is nothing asked yet.
     */
    val libraryResults: StateFlow<UiState<List<Song>>?> = combine(_librarySongs, _query) { state, query ->
        val term = query.trim()
        when {
            term.isEmpty() -> null
            state is UiState.Success -> UiState.Success(state.data.filter { it.matchesSearch(term) })
            else -> state
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // The search pipeline's own state. Declared here, above [init], because
    // that is where the collector is started from and a property declared
    // below it would still be null when it runs. See [startSearchPipeline].

    /**
     * Buffered so an emission is never lost to a collector that happens to be
     * mid-search, and [BufferOverflow.DROP_OLDEST] because when two arrive
     * together the later one is the one meant.
     */
    private val searchRequests = MutableSharedFlow<SearchRequest>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /**
     * The same arrangement as [searchRequests], for the typeahead — where the
     * drop policy earns its keep rather than just being safe: this one really
     * does take a keystroke each, and a fast typist's backlog should collapse
     * to the prefix they ended on instead of being worked through a letter at
     * a time.
     */
    private val suggestRequests = MutableSharedFlow<String>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    private val libraryQueryDebounce = MutableSharedFlow<String>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    private val newestRequestId = AtomicLong(0L)

    /**
     * Results of recent searches, so a query searched before is answered
     * without asking again. That covers the two ways a query is repeated most:
     * a filter tab, which re-runs the same text against a different tab and
     * then usually goes back, and a term tapped out of the recent searches.
     *
     * Its other half is [prefixMatch], which is what the typeahead makes worth
     * keeping: picking "coldplay yellow" off a list is normally preceded by
     * having searched "coldplay", and those results are close enough to leave
     * up for the moment the narrower one takes rather than blanking the page
     * to a spinner.
     */
    private data class SearchCacheEntry(
        val rows: List<SearchResult>,
        val continuation: String?,
    )

    private data class SearchSession(
        val key: String,
        val requestId: Long,
        val filter: SearchFilter,
        val continuation: String?,
    )

    private val searchCache = LruCache<String, SearchCacheEntry>(SEARCH_CACHE_ENTRIES)
    private var searchSession: SearchSession? = null
    private val onMemoryPressure: () -> Unit = {
        searchCache.trimToSize(SEARCH_CACHE_TRIMMED)
    }

    /** Synced lyrics for whatever is playing; null while unknown or absent. */
    private val _lyrics = MutableStateFlow<List<LyricLine>?>(null)
    val lyrics: StateFlow<List<LyricLine>?> = _lyrics.asStateFlow()

    /** Which of the four databases [lyrics] came from, for the panel's credit. */
    private val _lyricsSource = MutableStateFlow<LyricsSource?>(null)
    val lyricsSource: StateFlow<LyricsSource?> = _lyricsSource.asStateFlow()

    /**
     * Whether the lookup for the current track has finished. [lyrics] alone
     * can't tell "still looking" apart from "looked, found nothing" — both
     * are null — and the player needs that distinction to show "Lyrics not
     * available" only once it actually means that.
     */
    private val _lyricsChecked = MutableStateFlow(false)
    val lyricsChecked: StateFlow<Boolean> = _lyricsChecked.asStateFlow()

    private var lyricsJob: Job? = null
    private val manualLyricsJobs = mutableMapOf<LyricsSource, Job>()

    private val _lyricsProviderStates = MutableStateFlow(
        LyricsSource.entries.associateWith { LyricsProviderState.NOT_FETCHED },
    )
    val lyricsProviderStates: StateFlow<Map<LyricsSource, LyricsProviderState>> =
        _lyricsProviderStates.asStateFlow()

    /** Completed hits are retained for the playing track so choosing one is instant. */
    private val lyricsProviderResults = ConcurrentHashMap<LyricsSource, LyricsRepository.Result>()

    private data class LyricsRequest(
        val videoId: String,
        val title: String,
        val artist: String,
        val durationMs: Long,
        val album: String?,
    )

    private var currentLyricsRequest: LyricsRequest? = null
    private var lyricsGeneration = 0L
    private var selectedLyricsSource: LyricsSource? = null

    /**
     * What the loaded lyrics are for. Both the track *and* the settings that
     * chose them, so switching a source on or off re-runs the lookup rather
     * than leaving the last answer sitting on a player that would now find a
     * different one.
     */
    private var lyricsFor: Pair<String, Set<LyricsSource>>? = null

    /**
     * Called as the playing track changes; cheap no-op when already loaded.
     *
     * [localUri] is the file this track plays from when it is on the device,
     * and it is tried before the network: a downloaded track had its lyrics
     * fetched once already and written into its own file (see `LyricsTag`), so
     * asking the same servers again is a round trip to arrive at a string that
     * is on disk — and one that fails outright with the connection off, which
     * is what made a downloaded song show nothing offline.
     */
    fun loadLyrics(
        videoId: String,
        title: String,
        artist: String,
        durationMs: Long,
        album: String? = null,
        localUri: String? = null,
    ) {
        val sources = if (AppSettings.syncedLyrics.value) {
            AppSettings.lyricsSources.value
        } else {
            emptySet()
        }
        val key = videoId to sources
        if (lyricsFor == key) return
        // The duration lands a beat after the track, and a database match needs
        // it. Turned away here rather than inside the job below: claiming the
        // lookup first and giving it up asynchronously means the very re-trigger
        // that carries the duration can arrive while the claim still stands, be
        // dropped as a duplicate, and leave the track marked as being looked up
        // by nobody — which is what left a paused track loading for ever, since
        // pausing is when the duration is most likely to arrive a frame late.
        if (localUri == null && durationMs <= 0L) return
        lyricsFor = key
        lyricsGeneration += 1
        val generation = lyricsGeneration
        val preferredProvider = AppSettings.preferredLyricsProvider(videoId)
        currentLyricsRequest = LyricsRequest(videoId, title, artist, durationMs, album)
        selectedLyricsSource = preferredProvider
        manualLyricsJobs.values.forEach(Job::cancel)
        manualLyricsJobs.clear()
        lyricsProviderResults.clear()
        _lyricsProviderStates.value =
            LyricsSource.entries.associateWith { LyricsProviderState.NOT_FETCHED }
        _lyrics.value = null
        _lyricsSource.value = null
        lyricsJob?.cancel()
        if (sources.isEmpty()) {
            // Switched off, or every source unticked. Nothing to look up, and
            // nothing to say about it — the player drops the lyric strip
            // rather than reporting a track with no lyrics.
            _lyricsChecked.value = true
            return
        }
        _lyricsChecked.value = false
        lyricsJob = viewModelScope.launch {
            // The file first, and without the duration gate below: a length is
            // only needed to *match* a track against a stranger's database, and
            // nothing is being matched here — these lyrics were written into
            // this exact file, for this exact recording.
            // Check embedded tags, sidecar, or offline lyrics folder first
            EmbeddedLyrics.forTrack(getApplication(), localUri, videoId, title, artist)?.let { embedded ->
                _lyrics.value = embedded
                // No source to name: what the file records is the lyrics,
                // not which of the eight services they came from months ago.
                _lyricsSource.value = null
                _lyricsChecked.value = true
                return@launch
            }
            if (durationMs <= 0L) {
                // Duration arrives a beat after the track does; wait for it.
                lyricsFor = null
                return@launch
            }
            val preferredHit = preferredProvider?.let { preferred ->
                LyricsRepository.lyrics(
                    videoId = videoId,
                    title = title,
                    artist = artist,
                    durationMs = durationMs,
                    album = album,
                    sources = setOf(preferred),
                    order = listOf(preferred),
                    prioritizeSyllableSync = false,
                    onSourceStarted = { source -> providerStarted(generation, source) },
                    onSourceResult = { source, result ->
                        providerFinished(generation, source, result)
                    },
                    onSourceCancelled = { source -> providerCancelled(generation, source) },
                )
            }
            val found = preferredHit ?: LyricsRepository.lyrics(
                videoId, title, artist, durationMs, album,
                if (preferredProvider != null) sources - preferredProvider else sources,
                AppSettings.lyricsSourceOrder.value, AppSettings.prioritizeSyllableSync.value,
                onSourceStarted = { source -> providerStarted(generation, source) },
                onSourceResult = { source, result ->
                    providerFinished(generation, source, result)
                },
                onSourceCancelled = { source -> providerCancelled(generation, source) },
            )
            val selected = selectedLyricsSource?.let(lyricsProviderResults::get) ?: found
            _lyrics.value = selected?.lines
            _lyricsSource.value = selected?.source
            _lyricsChecked.value = true
        }
    }

    /**
     * Selects a provider from the player drawer. Completed hits are applied
     * from memory; misses are inert; only an untouched provider goes online.
     */
    fun selectLyricsProvider(source: LyricsSource) {
        val request = currentLyricsRequest ?: return
        when (_lyricsProviderStates.value[source]) {
            LyricsProviderState.FOUND -> {
                selectedLyricsSource = source
                AppSettings.setPreferredLyricsProvider(request.videoId, source)
                lyricsProviderResults[source]?.let(::showLyricsResult)
            }
            LyricsProviderState.FETCHING -> {
                // Apply it as soon as the already-running automatic attempt completes.
                selectedLyricsSource = source
                AppSettings.setPreferredLyricsProvider(request.videoId, source)
            }
            LyricsProviderState.NOT_FETCHED, null -> {
                selectedLyricsSource = source
                AppSettings.setPreferredLyricsProvider(request.videoId, source)
                fetchLyricsProvider(request, lyricsGeneration, source)
            }
            LyricsProviderState.NOT_FOUND -> Unit
        }
    }

    private fun fetchLyricsProvider(
        request: LyricsRequest,
        generation: Long,
        source: LyricsSource,
    ) {
        if (manualLyricsJobs[source]?.isActive == true) return
        manualLyricsJobs[source] = viewModelScope.launch {
            LyricsRepository.lyrics(
                videoId = request.videoId,
                title = request.title,
                artist = request.artist,
                durationMs = request.durationMs,
                album = request.album,
                sources = setOf(source),
                order = listOf(source),
                prioritizeSyllableSync = false,
                onSourceStarted = { provider -> providerStarted(generation, provider) },
                onSourceResult = { provider, result ->
                    providerFinished(generation, provider, result)
                },
                onSourceCancelled = { provider -> providerCancelled(generation, provider) },
            )
        }
    }

    private fun providerStarted(generation: Long, source: LyricsSource) {
        if (generation != lyricsGeneration) return
        _lyricsProviderStates.update { it + (source to LyricsProviderState.FETCHING) }
    }

    private fun providerFinished(
        generation: Long,
        source: LyricsSource,
        result: LyricsRepository.Result?,
    ) {
        if (generation != lyricsGeneration) return
        if (result == null) {
            _lyricsProviderStates.update { it + (source to LyricsProviderState.NOT_FOUND) }
            return
        }
        lyricsProviderResults[source] = result
        _lyricsProviderStates.update { it + (source to LyricsProviderState.FOUND) }
        if (selectedLyricsSource == source) showLyricsResult(result)
    }

    private fun providerCancelled(generation: Long, source: LyricsSource) {
        if (generation != lyricsGeneration) return
        _lyricsProviderStates.update { states ->
            if (states[source] == LyricsProviderState.FETCHING) {
                states + (source to LyricsProviderState.NOT_FETCHED)
            } else {
                states
            }
        }
        // A tap may have selected a provider while the priority race was still
        // using it. If that race then cancels the loser, honour the tap with a
        // dedicated request instead of leaving the row stuck at "Fetching".
        if (selectedLyricsSource == source) {
            currentLyricsRequest?.let { fetchLyricsProvider(it, generation, source) }
        }
    }

    private fun showLyricsResult(result: LyricsRepository.Result) {
        _lyrics.value = result.lines
        _lyricsSource.value = result.source
        _lyricsChecked.value = true
    }

    fun clearLyrics() {
        lyricsGeneration += 1
        lyricsJob?.cancel()
        lyricsJob = null
        manualLyricsJobs.values.forEach(Job::cancel)
        manualLyricsJobs.clear()
        lyricsProviderResults.clear()
        lyricsFor = null
        currentLyricsRequest = null
        selectedLyricsSource = null
        _lyrics.value = null
        _lyricsSource.value = null
        _lyricsChecked.value = true
        _lyricsProviderStates.value =
            LyricsSource.entries.associateWith { LyricsProviderState.NOT_FETCHED }
    }

    private val _account = MutableStateFlow<Account?>(null)
    val account: StateFlow<Account?> = _account.asStateFlow()

    /**
     * The channels this login can act as. Empty until the picker asks for
     * them — it is one more request per sign-in and nothing else on the
     * settings page needs the answer.
     */
    private val _channels = MutableStateFlow<List<AccountChannel>>(emptyList())
    val channels: StateFlow<List<AccountChannel>> = _channels.asStateFlow()

    private val _channelsLoading = MutableStateFlow(false)
    val channelsLoading: StateFlow<Boolean> = _channelsLoading.asStateFlow()

    /**
     * The chosen channel's [AccountChannel.key], or null while the app is
     * acting as whichever channel YouTube Music serves by default.
     */
    private val _selectedChannelKey = MutableStateFlow(
        authStore.activeSession?.activeProfileId ?: authStore.channelPageId ?: authStore.channelDataSyncId,
    )
    val selectedChannelKey: StateFlow<String?> = _selectedChannelKey.asStateFlow()

    private val _selectedChannelName = MutableStateFlow(
        authStore.activeSession?.profiles?.firstOrNull { it.profileId == authStore.activeProfileId }?.name
            ?: authStore.channelName,
    )
    val selectedChannelName: StateFlow<String?> = _selectedChannelName.asStateFlow()

    /** Source of truth for Google sessions and their YouTube identities. */
    private val _googleAccounts = MutableStateFlow(authStore.sessions)
    val googleAccounts: StateFlow<List<GoogleAccountSession>> = _googleAccounts.asStateFlow()
    private val _activeAccountId = MutableStateFlow(authStore.activeSession?.accountId)
    val activeAccountId: StateFlow<String?> = _activeAccountId.asStateFlow()
    private val _activeProfileId = MutableStateFlow(authStore.activeProfileId)
    val activeProfileId: StateFlow<String?> = _activeProfileId.asStateFlow()

    private val _history = MutableStateFlow<UiState<List<Song>>>(UiState.Loading)
    val history: StateFlow<UiState<List<Song>>> = _history.asStateFlow()

    private data class SpeedDialInputs(
        val source: SpeedDialSource,
        val hiddenIds: Set<String>,
        val historySongs: List<Song>,
        val spotifyMixes: List<ShelfItem>,
    )

    private val _spotifyMixesCache = MutableStateFlow<List<ShelfItem>>(emptyList())
    private val _mixesDialItems = MutableStateFlow<List<ShelfItem>?>(null)
    val mixesDialItems: StateFlow<List<ShelfItem>?> = _mixesDialItems.asStateFlow()

    val speedDialBaseItems: StateFlow<List<ShelfItem>> = combine(
        combine(_homeRaw, AppSettings.appDesignStyle, AppSettings.pinnedSpeedDialItems) { shelves, style, pinned ->
            Triple(shelves, style, pinned)
        },
        combine(
            AppSettings.speedDialSource,
            AppSettings.hiddenSpeedDialIds,
            _history,
            _spotifyMixesCache,
        ) { source, hidden, historyState, spotifyMixes ->
            SpeedDialInputs(
                source = source,
                hiddenIds = hidden,
                historySongs = (historyState as? UiState.Success)?.data.orEmpty(),
                spotifyMixes = spotifyMixes,
            )
        },
    ) { (shelves, style, pinned), inputs ->
        val effectiveSource = inputs.source.effective(AppSettings.spotifySpdcToken.value.isNotBlank())
        if (style == com.music.bitchord.data.settings.AppDesignStyle.CHORDPLAY &&
            (shelves.isNotEmpty() || pinned.isNotEmpty() || inputs.historySongs.isNotEmpty() || inputs.spotifyMixes.isNotEmpty())
        ) {
            com.music.bitchord.ui.screens.computeSpeedDialBaseItems(
                shelves = shelves,
                pinnedSpeedDial = pinned,
                source = effectiveSource,
                historySongs = inputs.historySongs,
                spotifyMixes = inputs.spotifyMixes,
                hiddenIds = inputs.hiddenIds,
            )
        } else {
            emptyList()
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val artistDialItems: StateFlow<List<ShelfItem>> = combine(
        _homeRaw,
        AppSettings.pinnedSpeedDialItems,
        AppSettings.hiddenSpeedDialIds,
    ) { shelves, pinned, hidden ->
        MixesDialEngine.extractArtistDialItems(
            shelves = shelves,
            pinnedSpeedDial = pinned,
            hiddenIds = hidden,
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _library = MutableStateFlow<UiState<LibraryPage>>(UiState.Loading)
    val library: StateFlow<UiState<LibraryPage>> = _library.asStateFlow()

    /** In-memory cache is partitioned by account and profile; it is never shared. */
    private data class ListenerSnapshot(
        val account: Account?, val library: UiState<LibraryPage>,
        val history: UiState<List<Song>>, val playlists: List<UserPlaylist>,
        val owned: Map<String, Boolean>,
    )
    private val listenerCache = mutableMapOf<String, ListenerSnapshot>()

    /**
     * Album / artist / playlist pages, as a stack — opening an artist from an
     * album page and pressing back returns to the album, not to search.
     */
    private val _detailStack = MutableStateFlow<List<DetailPage>>(emptyList())
    val detailStack: StateFlow<List<DetailPage>> = _detailStack.asStateFlow()

    private val _onDeviceEntries = MutableStateFlow<List<OnDeviceSongEntry>>(emptyList())
    val onDeviceEntries: StateFlow<List<OnDeviceSongEntry>> = _onDeviceEntries.asStateFlow()

    private val _hasStoragePermission = MutableStateFlow(
        LocalMediaRepository.hasStoragePermission(app),
    )

    private var offlineHomeRefreshJob: Job? = null

    @Suppress("UNCHECKED_CAST")
    val offlineHomeSnapshot: StateFlow<OfflineHomeSnapshot> = combine(
        _onDeviceEntries,
        Downloads.collections,
        Downloads.saved,
        com.music.bitchord.data.spotify.LocalPlaylistStore.playlists,
        AppSettings.showCacheFolder,
        _hasStoragePermission,
        AppSettings.localMusicUseAllFolders,
        AppSettings.localMusicSelectedFolders,
        AppSettings.localMusicCustomSafUris,
    ) { values ->
        val entries = values[0] as List<OnDeviceSongEntry>
        @Suppress("UNUSED_VARIABLE")
        val collectionsMap = values[1] as Map<String, SavedCollection>
        @Suppress("UNUSED_VARIABLE")
        val savedMap = values[2] as Map<String, String>
        val localPlaylists = values[3] as List<LocalPlaylist>
        val showCacheFolder = values[4] as Boolean
        val hasStoragePermission = values[5] as Boolean
        val useAllFolders = values[6] as Boolean
        val selectedFolders = values[7] as Set<String>
        val customSafUris = values[8] as Set<String>
        val hasLocalAccess = hasStoragePermission ||
            (!useAllFolders && selectedFolders.isNotEmpty()) ||
            customSafUris.isNotEmpty()
        val downloadedCollections = Downloads.collectionsAmong(entries.map { it.song })
        buildOfflineHomeSnapshot(
            onDeviceEntries = entries,
            downloadedCollections = downloadedCollections,
            localPlaylists = localPlaylists,
            isCacheBrowseAvailable = showCacheFolder,
            hasStoragePermission = hasLocalAccess,
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, OfflineHomeSnapshot())

    /** In-memory cache for newly created/imported playlists to bridge YouTube Music's backend indexing delay. */
    private val preseededSongs = java.util.concurrent.ConcurrentHashMap<String, List<Song>>()
    private val pendingPlaylistAdditions = java.util.concurrent.ConcurrentHashMap<String, List<Song>>()

    private val _releaseLibrary = MutableStateFlow<Map<String, LibraryState>>(emptyMap())

    /**
     * Library state of releases that are only a card on some page — the artist
     * page's top release — keyed by browse id. They have no page of their own on
     * the stack to carry it, so it is read off the release and kept here.
     */
    val releaseLibrary: StateFlow<Map<String, LibraryState>> = _releaseLibrary.asStateFlow()

    /** Reads whether the release [browseId] is saved, once; a no-op if already known. */
    fun loadReleaseLibrary(browseId: String) {
        if (browseId in _releaseLibrary.value) return
        viewModelScope.launch {
            YtMusicRepository.releaseLibraryState(browseId).getOrNull()?.let { state ->
                _releaseLibrary.value += (browseId to state)
            }
        }
    }

    /** Saves the release [browseId] to the library or takes it out, as [toggleLibrary] does for a page. */
    fun toggleReleaseLibrary(browseId: String) {
        if (!requireSignIn()) return
        viewModelScope.launch {
            val current = _releaseLibrary.value[browseId]
                ?: YtMusicRepository.releaseLibraryState(browseId).getOrNull()
                ?: return@launch
            val target = !current.saved
            _releaseLibrary.value += (browseId to current.copy(saved = target))
            if (YtMusicRepository.setSaved(current.playlistId, target).isSuccess) {
                libraryStale = true
            } else {
                _releaseLibrary.value += (browseId to current)
            }
        }
    }


    /** Set once per launch if GitHub has a release newer than this build. */
    val updateAvailable: StateFlow<AppUpdateChecker.UpdateInfo?> = AppUpdateChecker.available

    // ---- Ratings, library and playlists -------------------------------------

    /**
     * Ratings this session has set, which win over whatever the library feed
     * last said.
     *
     * Kept apart from the library rather than folded into it because the two
     * answer different questions: Liked Music is what YouTube knew when the
     * page was fetched, and this is what the user has done since. Layering
     * them ([likeStatuses]) means a tap shows immediately without the library
     * having to be re-fetched, and a later refresh can't undo it.
     */
    /** Every rating known for this account: the library's, then this session's. */
    val likeStatuses: StateFlow<Map<String, LikeStatus>> =
        combine(_library, LikeState.overrides) { library, overrides ->
            val liked = (library as? UiState.Success)?.data?.likedSongs
                ?.associate { it.videoId to LikeStatus.LIKE }
                .orEmpty()
            liked + overrides
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    fun likeStatusOf(videoId: String): LikeStatus =
        likeStatuses.value[videoId] ?: LikeStatus.INDIFFERENT

    /**
     * Sets (or clears) the thumbs rating on [videoId].
     *
     * Written to the screen first and rolled back if YouTube refuses. A rating
     * is a one-tap, low-stakes action taken while a song is playing; waiting
     * on a round trip before the heart fills reads as the tap not having
     * registered, and people tap again.
     */
    fun setLike(videoId: String, status: LikeStatus) {
        if (!requireSignIn()) return
        val previous = likeStatusOf(videoId)
        if (previous == status) return
        LikeState.set(videoId, status)
        viewModelScope.launch {
            YtMusicRepository.rate(videoId, status).fold(
                onSuccess = {
                    // Liked Music is now out of date either way.
                    libraryStale = true
                    if (status != LikeStatus.LIKE) dropFromLikedLists(videoId)
                    // Clearing the heart means forgetting the song, not
                    // demoting it — see [forgetFromLibrary].
                    val unliked = previous == LikeStatus.LIKE &&
                        status == LikeStatus.INDIFFERENT
                    if (unliked) forgetFromLibrary(videoId)
                },
                onFailure = {
                    LikeState.set(videoId, previous)
                },
            )
        }
    }

    /**
     * Takes an un-liked track out of the library as well, and reports whether
     * it did.
     *
     * Liking and saving are two independent flags on YouTube's side, and
     * clearing only the first leaves the song saved — still feeding the
     * Library tab's Artists shelf, still in the library feeds, with nowhere
     * left in this app to reach it and finish the job. Clearing the heart
     * reads as "forget this song", so it clears both.
     *
     * The token is fetched here rather than taken from [songMenu] because the
     * heart in the player never opens a menu, so there is often nothing
     * cached to take. One extra request, on an action nobody performs in bulk.
     * A song that was never saved has no removal token and this is a no-op.
     */
    private suspend fun forgetFromLibrary(videoId: String): Boolean {
        val menu = YtMusicRepository.songMenu(videoId).getOrNull() ?: return false
        val token = menu.removeFromLibraryToken?.takeIf { menu.inLibrary } ?: return false
        if (YtMusicRepository.setLibraryStatus(token).isFailure) return false
        // The menu may be the one on screen; don't leave it offering a
        // removal that has already happened.
        _songMenu.value = _songMenu.value?.copy(inLibrary = false)
        return true
    }

    /**
     * Takes an un-liked track out of the lists that exist *because* it was
     * liked — the Library tab's Liked Music section, and the Liked Music page
     * itself if it happens to be open.
     *
     * Marking the library stale isn't enough on its own: that only acts when
     * the tab is next opened, and un-liking is nearly always done from inside
     * one of these two lists, looking straight at the row. Leaving it there
     * reads as the tap not having worked — the menu says "Like" again while
     * the song sits in Liked Music.
     *
     * Only ever removes. A track liked from somewhere else doesn't get spliced
     * into a list that YouTube orders for itself; the next fetch places it.
     */
    private fun dropFromLikedLists(videoId: String) {
        val library = (_library.value as? UiState.Success)?.data
        if (library != null && library.likedSongs.any { it.videoId == videoId }) {
            _library.value = UiState.Success(
                library.copy(likedSongs = library.likedSongs.filterNot { it.videoId == videoId }),
            )
        }
        _detailStack.value = _detailStack.value.map { page ->
            val songs = (page.songs as? UiState.Success)?.data
            if (page.browseId != YtMusicRepository.LIKED_MUSIC || songs == null) {
                page
            } else {
                page.copy(songs = UiState.Success(songs.filterNot { it.videoId == videoId }))
            }
        }
    }

    /** The heart: liked becomes neutral, anything else becomes liked. */
    fun toggleLike(videoId: String) = setLike(
        videoId,
        if (likeStatusOf(videoId) == LikeStatus.LIKE) LikeStatus.INDIFFERENT else LikeStatus.LIKE,
    )

    /** As [toggleLike], for the thumb-down. */
    fun toggleDislike(videoId: String): LikeStatus? {
        if (!requireSignIn()) return null
        val previous = likeStatusOf(videoId)
        setLike(
            videoId,
            if (previous == LikeStatus.DISLIKE) {
                LikeStatus.INDIFFERENT
            } else {
                LikeStatus.DISLIKE
            },
        )
        return previous
    }

    /**
     * Saves the album or playlist [browseId] to the library, or takes it out.
     *
     * Written to the screen first and rolled back if YouTube refuses, for the
     * same reason [setLike] is: it is one tap on a page the user is looking at,
     * and a control that waits on a round trip before it changes reads as a tap
     * that missed.
     *
     * A page with no [DetailPage.library] is one YouTube never offered to save
     * — a local page, an auto-playlist, a generated mix — and the UI has no
     * control on it to have been tapped, so this is a no-op rather than a guess.
     */
    fun toggleLibrary(browseId: String) {
        if (!requireSignIn()) return
        val current = _detailStack.value.firstOrNull { it.browseId == browseId }?.library ?: return
        val target = !current.saved
        setSavedOnPage(browseId, target)
        viewModelScope.launch {
            if (YtMusicRepository.setSaved(current.playlistId, target).isSuccess) {
                // The Library tab's Albums/Playlists shelf is now out of date.
                libraryStale = true
            } else {
                setSavedOnPage(browseId, current.saved)
            }
        }
    }

    /**
     * Subscribes to the artist page [browseId]'s channel, or unsubscribes.
     *
     * The release equivalent is [toggleLibrary], and this behaves the same way:
     * optimistic, rolled back on refusal, and a no-op on a page whose header
     * never offered a subscribe button — a signed-out response among them.
     */
    fun toggleSubscription(browseId: String) {
        if (!requireSignIn()) return
        val current = _detailStack.value
            .firstOrNull { it.browseId == browseId }?.subscription ?: return
        val target = !current.subscribed
        setSubscribedOnPage(browseId, target)
        viewModelScope.launch {
            if (YtMusicRepository.setSubscribed(current.channelId, target).isSuccess) {
                // The Library tab's Subscriptions shelf is now out of date.
                libraryStale = true
            } else {
                setSubscribedOnPage(browseId, current.subscribed)
            }
        }
    }

    /** As [setSavedOnPage], for the artist header's subscribe button. */
    private fun setSubscribedOnPage(browseId: String, subscribed: Boolean) {
        _detailStack.value = _detailStack.value.map { page ->
            val subscription = page.subscription
            if (page.browseId != browseId || subscription == null) {
                page
            } else {
                page.copy(subscription = subscription.copy(subscribed = subscribed))
            }
        }
    }

    /**
     * Restates whether a page is saved. By id rather than by index: the user may
     * have pushed or popped pages while the write was in flight.
     */
    private fun setSavedOnPage(browseId: String, saved: Boolean) {
        _detailStack.value = _detailStack.value.map { page ->
            val library = page.library
            if (page.browseId != browseId || library == null) {
                page
            } else {
                page.copy(library = library.copy(saved = saved))
            }
        }
    }

    /**
     * The open track menu's account state, or null while it is still being
     * fetched. Only one menu can be open at a time, so one slot is enough.
     */
    private val _songMenu = MutableStateFlow<SongMenu?>(null)
    val songMenu: StateFlow<SongMenu?> = _songMenu.asStateFlow()

    private var songMenuJob: Job? = null

    /** In-flight liked-library continuation sync — see [syncLikedMusic]. */
    private var likedSyncJob: Job? = null

    /**
     * Loads the account state behind an opening track menu — the library
     * tokens, and any rating the response happens to state.
     *
     * The rating is only ever taken when it *adds* something: a LIKE or a
     * DISLIKE the library couldn't have told us, such as a disliked track or
     * one liked past the tenth page of Liked Music. An INDIFFERENT is
     * discarded.
     *
     * That asymmetry is not fussiness. This lookup reads a watch queue, and a
     * watch queue routinely renders a liked track with no rating on it at all;
     * believing that silence downgraded songs sitting in Liked Music to
     * "not liked" a beat after their menu opened — the label changing under
     * the user, with no request sent and nothing removed.
     */
    fun loadSongMenu(videoId: String?) {
        songMenuJob?.cancel()
        _songMenu.value = null
        if (videoId == null || !_signedIn.value) return
        songMenuJob = viewModelScope.launch {
            val menu = YtMusicRepository.songMenu(videoId).getOrNull() ?: return@launch
            _songMenu.value = menu
            LikeState.rememberStated(videoId, menu.likeStatus)
        }
    }

    /** The account's own playlists, for the picker and the library tab. */
    private val _playlists = MutableStateFlow<List<UserPlaylist>>(emptyList())
    val playlists: StateFlow<List<UserPlaylist>> = _playlists.asStateFlow()

    private val _playlistsLoading = MutableStateFlow(false)
    val playlistsLoading: StateFlow<Boolean> = _playlistsLoading.asStateFlow()

    /** Re-fetched rather than cached for the session: playlists are edited here. */
    fun loadPlaylists() {
        if (!_signedIn.value || _playlistsLoading.value) return
        val identity = listenerKey()
        _playlistsLoading.value = true
        viewModelScope.launch {
            YtMusicRepository.userPlaylists().onSuccess {
                if (identity == listenerKey()) {
                    _playlists.value = it
                    PlaylistMembershipCache.setPlaylistTitles(it)
                }
            }
            if (identity == listenerKey()) _playlistsLoading.value = false
        }
    }

    /**
     * The library feed's Playlists shelf, rewritten by [edit].
     *
     * Every playlist edit has to do this by hand, because the library tab reads
     * `_library` and nothing else — [playlists] is the picker's list, not the
     * tab's — so a rename that only updated that list left the card on screen
     * still bearing the old name.
     *
     * Re-fetching instead is what this replaces, and it did not work: YouTube's
     * `FEmusic_liked_playlists` is eventually consistent, and a fetch fired the
     * moment an edit returns reliably answers with the state from *before* it.
     * So the edit was applied, the feed denied it, and the denial is what
     * reached the screen — the bug this exists to fix. The re-fetch still
     * happens, via [libraryStale], once the tab is next opened and the feed has
     * caught up.
     *
     * A shelf that isn't there yet is created by [edit] returning rows for it
     * (a first playlist has no shelf to add to), and one left empty is dropped —
     * see [LibraryScreen], which draws the create tile with or without a shelf.
     */
    private fun editPlaylistShelf(edit: (List<ShelfItem>) -> List<ShelfItem>) {
        val page = (_library.value as? UiState.Success)?.data ?: return
        val existing = page.shelves.firstOrNull { it.title == YtMusicRepository.PLAYLISTS_SHELF }
        val items = edit(existing?.items.orEmpty())
        if (items == existing?.items) return
        val shelves = when {
            existing == null && items.isEmpty() -> return
            // No shelf yet: this is the account's first playlist, so the feed
            // has never had one to send. Leads the page, as the feed orders it.
            existing == null ->
                listOf(HomeShelf(YtMusicRepository.PLAYLISTS_SHELF, items)) + page.shelves
            // Emptied by deleting the last playlist. Dropped rather than left as
            // a heading over nothing; the create tile is drawn either way.
            items.isEmpty() -> page.shelves.filterNot { it === existing }
            else -> page.shelves.map { if (it === existing) existing.copy(items = items) else it }
        }
        _library.value = UiState.Success(page.copy(shelves = shelves))
    }

    /**
     * Restates a playlist's name everywhere it is currently drawn: its card in
     * the library, the picker's list, and its own open page — header and top
     * bar both, which read [DetailPage.title].
     */
    private fun setPlaylistTitle(playlist: UserPlaylist, title: String) {
        _playlists.value = _playlists.value.map {
            if (it.playlistId == playlist.playlistId) it.copy(title = title) else it
        }
        editPlaylistShelf { items ->
            items.map { if (it.browseId == playlist.browseId) it.copy(title = title) else it }
        }
        _detailStack.value = _detailStack.value.map {
            if (it.browseId == playlist.browseId) it.copy(title = title) else it
        }
    }

    /**
     * Adds [song] to every playlist in [playlists] — the picker's ticked rows —
     * and reports how each went, once, when they all have.
     *
     * Not optimistic, unlike a rating: the picker closes on the tap and there is
     * nothing left of it to update, and a playlist that shows a track it turned
     * out not to have taken is worse than one that shows it a moment late. The
     * playlist's own page is the exception — see [addOne].
     *
     * YouTube itself has no objection to a duplicate row, so whether the track
     * is already there is checked here, against the playlist's open page or a
     * fresh fetch of it, and a real duplicate is never sent.
     *
     * One at a time rather than all at once: each check reads the playlist it
     * is about, and a burst of parallel edits is exactly what YouTube answers
     * with a rate limit. The duplicate check is per playlist, so a track
     * already in one of them is skipped there and still added to the rest.
     */
    /**
     * Updates playlist memberships for [song] by executing additions and removals simultaneously.
     */
    fun updatePlaylistsForSong(
        toAdd: List<UserPlaylist>,
        toRemove: List<UserPlaylist>,
        song: Song,
        onResult: (added: Int, removed: Int, alreadyThere: Int, failed: Int) -> Unit = { _, _, _, _ -> },
    ) {
        if (toAdd.isEmpty() && toRemove.isEmpty()) {
            onResult(0, 0, 0, 0)
            return
        }
        val hasRemote = (toAdd + toRemove).any {
            com.music.bitchord.data.spotify.LocalPlaylistStore.getPlaylist(it.playlistId) == null
        }
        if (hasRemote && !requireSignIn()) return
        val writeProfile = authStore.queueMixProfile()
        val canWrite = { authStore.queueMixProfile() == writeProfile }
        viewModelScope.launch {
            val hasRemoteAdd = toAdd.any {
                com.music.bitchord.data.spotify.LocalPlaylistStore.getPlaylist(it.playlistId) == null
            }
            // Prefetch authoritative membership once for all remote additions instead of once per playlist.
            val prefetchedMembership = if (hasRemoteAdd && !song.isLocalOnly && writeProfile != null) {
                runCatching {
                    YtMusicRepository.getPlaylistMembership(song.videoId, canWrite).getOrNull()
                }.getOrNull()
            } else {
                null
            }
            if (!canWrite()) return@launch

            var addedCount = 0
            var removedCount = 0
            var alreadyThereCount = 0
            var failedCount = 0

            coroutineScope {
                val removeJobs = toRemove.map { playlist ->
                    async {
                        if (!canWrite()) return@async false
                        removeOne(playlist, song)
                    }
                }
                val addJobs = toAdd.map { playlist ->
                    async {
                        if (!canWrite()) return@async AddOutcome.FAILED
                        addOne(playlist, song, prefetchedMembership)
                    }
                }
                val removeResults = removeJobs.awaitAll()
                val addResults = addJobs.awaitAll()
                if (!canWrite()) return@coroutineScope
                removedCount = removeResults.count { it }
                failedCount += removeResults.count { !it }
                addedCount = addResults.count { it == AddOutcome.ADDED }
                alreadyThereCount = addResults.count { it == AddOutcome.ALREADY_THERE }
                failedCount += addResults.count { it == AddOutcome.FAILED }
            }

            if (!canWrite()) return@launch
            onResult(addedCount, removedCount, alreadyThereCount, failedCount)
        }
    }

    fun addToPlaylists(
        playlists: List<UserPlaylist>,
        song: Song,
        onResult: (added: Int, alreadyThere: Int, failed: Int) -> Unit = { _, _, _ -> },
    ) {
        if (playlists.isEmpty()) return
        val hasRemote = playlists.any {
            com.music.bitchord.data.spotify.LocalPlaylistStore.getPlaylist(it.playlistId) == null
        }
        if (hasRemote && !requireSignIn()) return
        val writeProfile = authStore.queueMixProfile()
        viewModelScope.launch {
            val outcomes = playlists.map {
                if (authStore.queueMixProfile() != writeProfile) return@launch
                addOne(it, song)
            }
            onResult(
                outcomes.count { it == AddOutcome.ADDED },
                outcomes.count { it == AddOutcome.ALREADY_THERE },
                outcomes.count { it == AddOutcome.FAILED },
            )
        }
    }

    fun addSongsToPlaylists(
        playlists: List<UserPlaylist>,
        songs: List<Song>,
        batchSize: Int = 35,
        onProgress: ((BulkAddProgress) -> Unit)? = null,
        onResult: (added: Int, alreadyThere: Int, failed: Int, skippedLocal: Int) -> Unit = { _, _, _, _ -> },
    ) {
        if (playlists.isEmpty() || songs.isEmpty()) return
        val writeProfile = authStore.queueMixProfile()
        val canWrite = { writeProfile != null && authStore.queueMixProfile() == writeProfile }
        viewModelScope.launch {
            var totalAdded = 0
            var totalAlreadyThere = 0
            var totalFailed = 0
            var totalSkippedLocal = 0

            playlists.forEach { playlist ->
                val cleanId = playlist.playlistId.removePrefix("VL")
                val isLocal = com.music.bitchord.data.spotify.LocalPlaylistStore.getPlaylist(playlist.playlistId) != null
                if (isLocal) {
                    val added = com.music.bitchord.data.spotify.LocalPlaylistStore.addSongs(playlist.playlistId, songs)
                    songs.forEach { s ->
                        PlaylistMembershipCache.add(cleanId, s.videoId)
                        PlaylistMembershipCache.add(playlist.playlistId, s.videoId)
                        appendToOpenPlaylist(playlist.browseId, s, null)
                    }
                    totalAdded += added
                    totalAlreadyThere += (songs.size - added)
                    onProgress?.invoke(
                        BulkAddProgress(
                            currentSongIndex = songs.size,
                            totalSongs = songs.size,
                            currentBatch = 1,
                            totalBatches = 1,
                            playlistTitle = playlist.title,
                            estimatedRemainingSeconds = 0,
                            isComplete = true,
                        ),
                    )
                } else {
                    if (!requireSignIn()) {
                        totalFailed += songs.size
                        return@forEach
                    }
                    val localSkipped = songs.count { it.isLocalOnly }
                    totalSkippedLocal += localSkipped
                    val validSongs = songs.filter { it.videoId.isNotBlank() && !it.isLocalOnly }
                    if (validSongs.isEmpty()) {
                        totalFailed += (songs.size - localSkipped)
                        return@forEach
                    }
                    val chunks = validSongs.chunked(batchSize.coerceIn(10, 50))
                    val totalBatches = chunks.size
                    val startTime = System.currentTimeMillis()
                    var consecutiveRateLimits = 0

                    for ((index, chunk) in chunks.withIndex()) {
                        if (index > 0) {
                            delay(Random.nextLong(250L, 550L))
                        }
                        val processedSoFar = index * chunk.size
                        val elapsed = System.currentTimeMillis() - startTime
                        val avgTimePerBatch = if (index > 0) elapsed / index else 1400L
                        val remainingBatches = totalBatches - index
                        val estimatedSeconds = ((remainingBatches * avgTimePerBatch) / 1000L).coerceAtLeast(1L)

                        onProgress?.invoke(
                            BulkAddProgress(
                                currentSongIndex = processedSoFar,
                                totalSongs = validSongs.size,
                                currentBatch = index + 1,
                                totalBatches = totalBatches,
                                playlistTitle = playlist.title,
                                estimatedRemainingSeconds = estimatedSeconds,
                                isComplete = false,
                            ),
                        )

                        val videoIds = chunk.map { it.videoId }
                        var result = YtMusicRepository.addToPlaylist(cleanId, videoIds, canWrite)
                        if (!canWrite()) return@launch
                        val firstErr = result.exceptionOrNull()
                        if (firstErr != null && Innertube.isRateLimitedError(firstErr)) {
                            consecutiveRateLimits += 1
                            if (consecutiveRateLimits >= 2) {
                                totalFailed += chunk.size + chunks.drop(index + 1).sumOf { it.size }
                                break
                            }
                            delay(Random.nextLong(2_500L, 4_500L))
                            if (!canWrite()) return@launch
                            result = YtMusicRepository.addToPlaylist(cleanId, videoIds, canWrite)
                            if (!canWrite()) return@launch
                            val retryErr = result.exceptionOrNull()
                            if (retryErr != null && Innertube.isRateLimitedError(retryErr)) {
                                totalFailed += chunk.size + chunks.drop(index + 1).sumOf { it.size }
                                break
                            }
                        }
                        result.fold(
                            onSuccess = { addedMap ->
                                consecutiveRateLimits = 0
                                libraryStale = true
                                com.music.bitchord.data.stats.ActivityStatsStore.recordPlaylistModified(playlist.browseId)
                                chunk.forEach { song ->
                                    val newSetVideoId = addedMap[song.videoId]
                                    pickerMembership.added(writeProfile, song.videoId, cleanId, newSetVideoId)
                                    PlaylistMembershipCache.add(cleanId, song.videoId, newSetVideoId)
                                    appendToOpenPlaylist(playlist.browseId, song, newSetVideoId)
                                }
                                val existingPending = pendingPlaylistAdditions[cleanId].orEmpty()
                                pendingPlaylistAdditions[cleanId] = existingPending + chunk
                                totalAdded += addedMap.size
                                totalAlreadyThere += (chunk.size - addedMap.size)
                            },
                            onFailure = {
                                totalFailed += chunk.size
                            },
                        )
                    }

                    onProgress?.invoke(
                        BulkAddProgress(
                            currentSongIndex = validSongs.size,
                            totalSongs = validSongs.size,
                            currentBatch = totalBatches,
                            totalBatches = totalBatches,
                            playlistTitle = playlist.title,
                            estimatedRemainingSeconds = 0,
                            isComplete = true,
                        ),
                    )
                }
            }

            onResult(totalAdded, totalAlreadyThere, totalFailed, totalSkippedLocal)
        }
    }

    private enum class AddOutcome { ADDED, ALREADY_THERE, FAILED }

    private suspend fun removeOne(playlist: UserPlaylist, song: Song): Boolean {
        val cleanId = playlist.playlistId.removePrefix("VL")
        pendingPlaylistAdditions[cleanId]?.let { pending ->
            pendingPlaylistAdditions[cleanId] = pending.filterNot { it.videoId == song.videoId }
        }
        if (com.music.bitchord.data.spotify.LocalPlaylistStore.getPlaylist(playlist.playlistId) != null) {
            val removed = com.music.bitchord.data.spotify.LocalPlaylistStore.removeSong(playlist.playlistId, song.videoId)
            PlaylistMembershipCache.clearPendingRemove(cleanId, song.videoId)
            PlaylistMembershipCache.clearPendingRemove(playlist.playlistId, song.videoId)
            PlaylistMembershipCache.remove(cleanId, song.videoId)
            PlaylistMembershipCache.remove(playlist.playlistId, song.videoId)
            if (removed) {
                _detailStack.value = _detailStack.value.map { page ->
                    val songs = (page.songs as? UiState.Success)?.data
                    if (page.browseId != playlist.browseId || songs == null) {
                        page
                    } else {
                        page.copy(
                            songs = UiState.Success(
                                songs.filterNot { it.videoId == song.videoId },
                            ),
                        )
                    }
                }
                return true
            }
            return false
        }
        val writeProfile = authStore.queueMixProfile() ?: return false
        val canWrite = { authStore.queueMixProfile() == writeProfile }
        // A picker selection applies to the destination playlist and all its occurrences.
        val entries = YtMusicRepository.playlistEntries(playlist.browseId).getOrNull() ?: return false
        if (!canWrite()) return false
        val matching = entries.filter { it.videoId == song.videoId }
        if (matching.isEmpty()) {
            pickerMembership.removed(writeProfile, song.videoId, cleanId)
            return false
        }
        val removals = matching.map { (it.setVideoId ?: return false) to it.videoId }

        return YtMusicRepository.removeFromPlaylist(
            playlist.playlistId,
            removals,
            canWrite,
        ).fold(
            onSuccess = {
                if (!canWrite()) return false
                pickerMembership.removed(writeProfile, song.videoId, cleanId)
                libraryStale = true
                PlaylistMembershipCache.remove(playlist.playlistId, song.videoId)
                PlaylistMembershipCache.remove(cleanId, song.videoId)
                _detailStack.value = _detailStack.value.map { page ->
                    val songs = (page.songs as? UiState.Success)?.data
                    if (page.browseId != playlist.browseId || songs == null) {
                        page
                    } else {
                        page.copy(
                            songs = UiState.Success(
                                songs.filterNot { it.videoId == song.videoId },
                            ),
                        )
                    }
                }
                true
            },
            onFailure = { false },
        )
    }

    private suspend fun addOne(
        playlist: UserPlaylist,
        song: Song,
        prefetchedMembership: Map<String, Boolean>? = null,
    ): AddOutcome {
        val cleanId = playlist.playlistId.removePrefix("VL")
        if (com.music.bitchord.data.spotify.LocalPlaylistStore.getPlaylist(playlist.playlistId) != null) {
            val addedLocal = com.music.bitchord.data.spotify.LocalPlaylistStore.addSong(playlist.playlistId, song)
            if (addedLocal) {
                PlaylistMembershipCache.add(cleanId, song.videoId)
                appendToOpenPlaylist(playlist.browseId, song, null)
                return AddOutcome.ADDED
            }
            return AddOutcome.ALREADY_THERE
        }
        if (song.isLocalOnly) return AddOutcome.FAILED
        val writeProfile = authStore.queueMixProfile() ?: return AddOutcome.FAILED
        val canWrite = { authStore.queueMixProfile() == writeProfile }
        val openSongs = (_detailStack.value.firstOrNull { it.browseId == playlist.browseId }
            ?.songs as? UiState.Success)?.data
        if (openSongs?.any { it.videoId == song.videoId } == true) {
            pickerMembership.added(writeProfile, song.videoId, cleanId, openSongs.first { it.videoId == song.videoId }.setVideoId)
            PlaylistMembershipCache.clearPendingAdd(cleanId, song.videoId)
            PlaylistMembershipCache.add(cleanId, song.videoId)
            return AddOutcome.ALREADY_THERE
        }

        // Verify against authoritative server membership before adding to prevent duplicates.
        val alreadyOnServer = runCatching {
            val containing = prefetchedMembership ?: YtMusicRepository.getPlaylistMembership(song.videoId, canWrite).getOrNull()
            containing?.get(cleanId)
                ?: YtMusicRepository.browseSongs(playlist.browseId).getOrNull()?.songs
                    ?.any { it.videoId == song.videoId } == true
        }.getOrDefault(false)
        if (!canWrite()) return AddOutcome.FAILED
        if (alreadyOnServer) {
            pickerMembership.added(writeProfile, song.videoId, cleanId)
            PlaylistMembershipCache.clearPendingAdd(cleanId, song.videoId)
            PlaylistMembershipCache.add(cleanId, song.videoId)
            return AddOutcome.ALREADY_THERE
        }

        return YtMusicRepository.addToPlaylist(cleanId, listOf(song.videoId), canWrite).fold(
            onSuccess = { added ->
                if (!canWrite()) return AddOutcome.FAILED
                libraryStale = true
                val newSetVideoId = added[song.videoId]
                pickerMembership.added(writeProfile, song.videoId, cleanId, newSetVideoId)
                val songWithSetId = song.copy(setVideoId = newSetVideoId)
                PlaylistMembershipCache.add(cleanId, song.videoId, newSetVideoId)
                val existingPending = pendingPlaylistAdditions[cleanId].orEmpty()
                if (existingPending.none { it.videoId == song.videoId }) {
                    pendingPlaylistAdditions[cleanId] = existingPending + songWithSetId
                }
                appendToOpenPlaylist(playlist.browseId, song, newSetVideoId)
                AddOutcome.ADDED
            },
            onFailure = {
                PlaylistMembershipCache.clearPendingAdd(cleanId, song.videoId)
                PlaylistMembershipCache.clearPendingAdd(playlist.playlistId, song.videoId)
                PlaylistMembershipCache.remove(cleanId, song.videoId)
                PlaylistMembershipCache.remove(playlist.playlistId, song.videoId)
                AddOutcome.FAILED
            },
        )
    }

    /**
     * Creates an on-device playlist in [LocalPlaylistStore] without requiring
     * a YouTube Music sign-in, optionally seeded with [songs] (local or YTM).
     */
    fun createLocalPlaylist(title: String, songs: List<Song> = emptyList()) {
        val name = title.trim().ifBlank { text(R.string.new_playlist) }
        val created = com.music.bitchord.data.spotify.LocalPlaylistStore.savePlaylist(name, songs)
        AppSettings.addChordplayPlaylistId(created.browseId)
        songs.forEach { s ->
            PlaylistMembershipCache.add(created.id, s.videoId)
            PlaylistMembershipCache.add(created.browseId, s.videoId)
        }
    }

    /**
     * Creates a playlist, seeded with [song] when the flow started from a
     * track's menu — one request, so it can't half-succeed into an empty
     * playlist the user has to add to again.
     */
    fun createPlaylist(title: String, privacy: PlaylistPrivacy, song: Song? = null) {
        if (!requireSignIn()) return
        val writeProfile = authStore.queueMixProfile()
        val canWrite = { writeProfile != null && authStore.queueMixProfile() == writeProfile }
        val name = title.trim().ifBlank { text(R.string.new_playlist) }
        viewModelScope.launch {
            YtMusicRepository.createPlaylist(
                title = name,
                privacy = privacy,
                videoIds = listOfNotNull(song?.videoId),
                canCreate = canWrite,
            ).fold(
                onSuccess = { playlistId ->
                    if (!canWrite()) return@launch
                    AppSettings.addChordplayPlaylistId(playlistId)
                    if (song != null) {
                        pickerMembership.added(writeProfile, song.videoId, playlistId)
                        val seed = listOf(song.copy(setVideoId = null))
                        preseededSongs["VL$playlistId"] = seed
                        preseededSongs[playlistId] = seed
                    }
                    // Nothing to look up for a playlist this account has just
                    // made: it is the owner by construction, so its card is
                    // editable the moment it appears rather than one request
                    // after someone holds it.
                    setPlaylistOwned("VL$playlistId", true)
                    libraryStale = true
                    val created = UserPlaylist(
                        playlistId = playlistId,
                        title = name,
                        // Only what this request itself establishes. Both
                        // surfaces that draw it leave a blank one out, so an
                        // unseeded playlist gets a card of just its name rather
                        // than a guess at what the feed will call it.
                        subtitle = if (song != null) "1 song" else "",
                        thumbnailUrl = song?.thumbnailUrl,
                    )
                    // Drawn from what was just sent rather than waited for: the
                    // library feed does not have this playlist yet, and the
                    // fetch that used to run here answered without it — see
                    // [editPlaylistShelf]. Leads the shelf because it is the
                    // newest, which is the order the feed itself comes in.
                    _playlists.value = listOf(created) +
                        _playlists.value.filterNot { it.playlistId == created.playlistId }
                    editPlaylistShelf { items ->
                        listOf(
                            ShelfItem(
                                title = created.title,
                                subtitle = created.subtitle,
                                thumbnailUrl = created.thumbnailUrl,
                                videoId = null,
                                browseId = created.browseId,
                            ),
                        ) + items.filterNot { it.browseId == created.browseId }
                    }
                },
                onFailure = {},
            )
        }
    }

    internal fun prepareQueuePlaylistSave(queue: List<Song>, currentIndex: Int) {
        val profile = authStore.queueMixProfile()
        val previous = _queuePlaylistSave.value
        if (previous == QueuePlaylistSaveState.Creating || previous is QueuePlaylistSaveState.Receipt &&
            previous.status == QueuePlaylistSaveState.Status.VERIFYING) return
        if (profile == null) {
            _queuePlaylistSave.value = QueuePlaylistSaveState.SignIn
            return
        }
        val pending = savedQueueMixes.pending(profile)
        _queuePlaylistSave.value = if (pending != null) {
            QueuePlaylistSaveState.Receipt(pending, QueuePlaylistSaveState.Status.VERIFY_FAILED)
        } else {
            QueuePlaylistSaveState.Form(profile, snapshotQueuePlaylist(queue, currentIndex))
        }
    }

    internal fun createQueuePlaylist(
        title: String,
        privacy: PlaylistPrivacy,
        history: com.music.bitchord.playback.QueueHistoryRange?,
        skipConfirmed: Boolean,
    ) {
        val state = _queuePlaylistSave.value as? QueuePlaylistSaveState.Form ?: return
        val name = title.trim()
        val snapshot = state.capture.select(history)
        val upload = snapshot.upload
        if (name.isEmpty() || upload.videoIds.isEmpty() ||
            snapshot.skipped.isNotEmpty() && !skipConfirmed) return
        if (authStore.queueMixProfile() != state.profile) {
            _queuePlaylistSave.value = QueuePlaylistSaveState.ProfileChanged
            return
        }
        _queuePlaylistSave.value = QueuePlaylistSaveState.Creating
        viewModelScope.launch {
            val playlistId = YtMusicRepository.createPlaylist(name, privacy, upload.videoIds) {
                authStore.queueMixProfile() == state.profile
            }.getOrNull()?.removePrefix("VL")
            if (playlistId.isNullOrBlank()) {
                _queuePlaylistSave.value = if (authStore.queueMixProfile() == state.profile) {
                    QueuePlaylistSaveState.CreateUnconfirmed
                } else QueuePlaylistSaveState.ProfileChanged
                return@launch
            }
            val pending = PendingQueuePlaylist(state.profile, playlistId, name, upload)
            withContext(Dispatchers.IO) { savedQueueMixes.remember(pending) }
            verifyQueuePlaylist(pending)
        }
    }

    internal fun retryQueuePlaylistVerification() {
        val receipt = _queuePlaylistSave.value as? QueuePlaylistSaveState.Receipt ?: return
        if (receipt.status == QueuePlaylistSaveState.Status.VERIFYING) return
        _queuePlaylistSave.value = receipt.copy(status = QueuePlaylistSaveState.Status.VERIFYING)
        viewModelScope.launch { verifyQueuePlaylist(receipt.pending) }
    }

    internal fun finishQueuePlaylistSave() {
        val receipt = _queuePlaylistSave.value as? QueuePlaylistSaveState.Receipt ?: return
        savedQueueMixes.finish(receipt.pending.profile)
        _queuePlaylistSave.value = null
    }

    private suspend fun verifyQueuePlaylist(pending: PendingQueuePlaylist) {
        if (authStore.queueMixProfile() != pending.profile) {
            _queuePlaylistSave.value = QueuePlaylistSaveState.ProfileChanged
            return
        }
        _queuePlaylistSave.value = QueuePlaylistSaveState.Receipt(pending, QueuePlaylistSaveState.Status.VERIFYING)
        val entries = YtMusicRepository.playlistEntries(pending.browseId).getOrNull()
        if (authStore.queueMixProfile() != pending.profile) {
            _queuePlaylistSave.value = QueuePlaylistSaveState.ProfileChanged
            return
        }
        val mix = entries?.let { pending.upload.verifiedMix(pending.profile, pending.playlistId, it) }
        val status = when {
            entries == null -> QueuePlaylistSaveState.Status.VERIFY_FAILED
            mix == null -> QueuePlaylistSaveState.Status.MISMATCH
            withContext(Dispatchers.IO) { savedQueueMixes.save(mix) } -> QueuePlaylistSaveState.Status.VERIFIED
            else -> QueuePlaylistSaveState.Status.MIX_SAVE_FAILED
        }
        if (authStore.queueMixProfile() != pending.profile) {
            _queuePlaylistSave.value = QueuePlaylistSaveState.ProfileChanged
            return
        }
        AppSettings.addChordplayPlaylistId(pending.playlistId)
        setPlaylistOwned(pending.browseId, true)
        libraryStale = true
        val created = UserPlaylist(pending.playlistId, pending.title, "", entries?.firstOrNull()?.thumbnailUrl)
        _playlists.value = listOf(created) + _playlists.value.filterNot { it.playlistId == pending.playlistId }
        editPlaylistShelf { items ->
            listOf(ShelfItem(created.title, created.subtitle, created.thumbnailUrl, null, created.browseId)) +
                items.filterNot { it.browseId == created.browseId }
        }
        _queuePlaylistSave.value = QueuePlaylistSaveState.Receipt(pending, status)
    }

    fun createPlaylistWithVideoIds(
        title: String,
        privacy: PlaylistPrivacy,
        videoIds: List<String>,
        songs: List<Song> = emptyList(),
        onProgress: ((BulkAddProgress) -> Unit)? = null,
        /** [savedLocally] is true when the playlist went to this device, not YouTube Music. */
        onResult: ((browseId: String?, title: String, savedLocally: Boolean) -> Unit)? = null,
    ) {
        val name = title.trim().ifBlank { text(R.string.new_playlist) }
        viewModelScope.launch {
            if (authStore.isSignedIn) {
                YtMusicRepository.createPlaylist(
                    title = name,
                    privacy = privacy,
                    videoIds = emptyList(),
                ).fold(
                    onSuccess = { playlistId ->
                        AppSettings.addChordplayPlaylistId(playlistId)
                        if (videoIds.isNotEmpty()) {
                            val chunks = videoIds.chunked(35)
                            val totalBatches = chunks.size
                            val startTime = System.currentTimeMillis()
                            var consecutiveRateLimits = 0
                            for ((index, chunk) in chunks.withIndex()) {
                                if (index > 0) {
                                    delay(Random.nextLong(250L, 550L))
                                }
                                val processedSoFar = index * chunk.size
                                val elapsed = System.currentTimeMillis() - startTime
                                val avgTimePerBatch = if (index > 0) elapsed / index else 1400L
                                val remainingBatches = totalBatches - index
                                val estimatedSeconds = ((remainingBatches * avgTimePerBatch) / 1000L).coerceAtLeast(1L)
                                onProgress?.invoke(
                                    BulkAddProgress(
                                        currentSongIndex = processedSoFar,
                                        totalSongs = videoIds.size,
                                        currentBatch = index + 1,
                                        totalBatches = totalBatches,
                                        playlistTitle = name,
                                        estimatedRemainingSeconds = estimatedSeconds,
                                        isComplete = false,
                                    ),
                                )
                                var addResult = YtMusicRepository.addToPlaylist(playlistId, chunk)
                                val err = addResult.exceptionOrNull()
                                if (err != null && Innertube.isRateLimitedError(err)) {
                                    consecutiveRateLimits += 1
                                    if (consecutiveRateLimits >= 2) break
                                    delay(Random.nextLong(2_500L, 4_500L))
                                    addResult = YtMusicRepository.addToPlaylist(playlistId, chunk)
                                    val retryErr = addResult.exceptionOrNull()
                                    if (retryErr != null && Innertube.isRateLimitedError(retryErr)) break
                                }
                                if (addResult.isSuccess) consecutiveRateLimits = 0
                            }
                            onProgress?.invoke(
                                BulkAddProgress(
                                    currentSongIndex = videoIds.size,
                                    totalSongs = videoIds.size,
                                    currentBatch = totalBatches,
                                    totalBatches = totalBatches,
                                    playlistTitle = name,
                                    estimatedRemainingSeconds = 0,
                                    isComplete = true,
                                ),
                            )
                        }
                        if (songs.isNotEmpty()) {
                            val seed = songs.map { it.copy(setVideoId = null) }
                            preseededSongs["VL$playlistId"] = seed
                            preseededSongs[playlistId] = seed
                        }
                        setPlaylistOwned("VL$playlistId", true)
                        libraryStale = true
                        val created = UserPlaylist(
                            playlistId = playlistId,
                            title = name,
                            subtitle = "${videoIds.size} songs",
                            thumbnailUrl = songs.firstOrNull()?.thumbnailUrl,
                        )
                        _playlists.value = listOf(created) +
                            _playlists.value.filterNot { it.playlistId == created.playlistId }
                        editPlaylistShelf { items ->
                            listOf(
                                ShelfItem(
                                    title = created.title,
                                    subtitle = created.subtitle,
                                    thumbnailUrl = created.thumbnailUrl,
                                    videoId = null,
                                    browseId = created.browseId,
                                ),
                            ) + items.filterNot { it.browseId == created.browseId }
                        }
                        onResult?.invoke(created.browseId, created.title, false)
                    },
                    onFailure = {
                        val local = com.music.bitchord.data.spotify.LocalPlaylistStore.savePlaylist(name, songs)
                        AppSettings.addChordplayPlaylistId(local.browseId)
                        onProgress?.invoke(
                            BulkAddProgress(
                                currentSongIndex = songs.size,
                                totalSongs = songs.size,
                                currentBatch = 1,
                                totalBatches = 1,
                                playlistTitle = name,
                                estimatedRemainingSeconds = 0,
                                isComplete = true,
                            ),
                        )
                        onResult?.invoke(local.browseId, local.title, true)
                    },
                )
            } else {
                val local = com.music.bitchord.data.spotify.LocalPlaylistStore.savePlaylist(name, songs)
                AppSettings.addChordplayPlaylistId(local.browseId)
                onProgress?.invoke(
                    BulkAddProgress(
                        currentSongIndex = songs.size,
                        totalSongs = songs.size,
                        currentBatch = 1,
                        totalBatches = 1,
                        playlistTitle = name,
                        estimatedRemainingSeconds = 0,
                        isComplete = true,
                    ),
                )
                onResult?.invoke(local.browseId, local.title, true)
            }
        }
    }

    internal fun canRemovePlaylistTrack(browseId: String): Boolean {
        if (com.music.bitchord.data.spotify.LocalPlaylistStore.getPlaylist(browseId) != null) return true
        val rawId = browseId.removePrefix("VL")
        return _signedIn.value && !browseId.startsWith("local:") &&
            listOf("LM", "SE", "RD", "OLAK", "MPRE").none(rawId::startsWith) &&
            (_playlistOwned.value[browseId] == true || _playlistOwned.value["VL$rawId"] == true)
    }

    /** Removes the selected occurrence from the playlist that supplied the row. */
    fun removeFromPlaylist(browseId: String, song: Song, onResult: (Boolean) -> Unit = {}) {
        if (!canRemovePlaylistTrack(browseId)) {
            onResult(false)
            return
        }
        val cleanId = browseId.removePrefix("VL")
        val local = com.music.bitchord.data.spotify.LocalPlaylistStore.getPlaylist(browseId)
        if (local != null) {
            val store = com.music.bitchord.data.spotify.LocalPlaylistStore
            val removed = store.removeOccurrence(local.id, song)
            if (removed) {
                val remaining = store.getPlaylist(local.id)?.songs.orEmpty()
                if (remaining.none { it.videoId == song.videoId }) {
                    for (id in setOf(browseId, local.browseId, local.id)) PlaylistMembershipCache.remove(id, song.videoId)
                }
                _detailStack.update { pages ->
                    pages.map { if (it.browseId == browseId) it.copy(songs = UiState.Success(remaining)) else it }
                }
            }
            onResult(removed)
            return
        }
        val writeProfile = authStore.queueMixProfile()
        if (writeProfile == null) {
            onResult(false)
            return
        }
        val canWrite = { authStore.queueMixProfile() == writeProfile && canRemovePlaylistTrack(browseId) }
        viewModelScope.launch {
            val tracks = YtMusicRepository.completePlaylistTracks("VL$cleanId", canWrite).getOrNull()
            val matches = tracks.orEmpty().filter { it.videoId == song.videoId }
            val row = if (song.setVideoId == null) matches.singleOrNull()
                else matches.singleOrNull { it.setVideoId == song.setVideoId }
            val rowId = row?.setVideoId
            if (rowId == null || !canWrite()) {
                onResult(false)
                return@launch
            }
            val removed = YtMusicRepository.removeFromPlaylist(cleanId, listOf(rowId to song.videoId), canWrite)
            if (removed.isFailure || !canWrite()) {
                onResult(false)
                return@launch
            }
            libraryStale = true
            com.music.bitchord.data.stats.ActivityStatsStore.recordPlaylistModified(browseId)
            pendingPlaylistAdditions[cleanId]?.let { pending ->
                pendingPlaylistAdditions[cleanId] = pending.filterNot {
                    it.setVideoId == rowId || (it.videoId == song.videoId && matches.size == 1)
                }
            }
            val other = matches.firstOrNull { it.setVideoId != rowId }
            if (other == null) pickerMembership.removed(writeProfile, song.videoId, cleanId)
            else pickerMembership.added(writeProfile, song.videoId, cleanId, other.setVideoId)
            for (id in setOf(cleanId, browseId, "VL$cleanId")) {
                if (other == null) PlaylistMembershipCache.remove(id, song.videoId)
                else PlaylistMembershipCache.add(id, song.videoId, other.setVideoId)
            }
            _detailStack.update { pages ->
                pages.map { page ->
                    val songs = (page.songs as? UiState.Success)?.data
                    if (page.browseId != browseId || songs == null) return@map page
                    val index = songs.indexOfFirst { it.setVideoId == rowId }
                        .takeIf { it >= 0 }
                        ?: if (matches.size == 1) songs.indexOfFirst { it === song } else -1
                    if (index < 0) page
                    else page.copy(songs = UiState.Success(songs.toMutableList().apply { removeAt(index) }))
                }
            }
            onResult(true)
        }
    }

    /** Removes multiple selected occurrences from an editable playlist in one pass. */
    fun removeSongsFromPlaylist(browseId: String, songs: List<Song>, onResult: (Int, Int) -> Unit = { _, _ -> }) {
        if (songs.isEmpty() || !canRemovePlaylistTrack(browseId)) {
            onResult(0, songs.size)
            return
        }
        val cleanId = browseId.removePrefix("VL")
        val local = com.music.bitchord.data.spotify.LocalPlaylistStore.getPlaylist(browseId)
        if (local != null) {
            val store = com.music.bitchord.data.spotify.LocalPlaylistStore
            var removedCount = 0
            for (song in songs) {
                if (store.removeOccurrence(local.id, song)) removedCount++
            }
            if (removedCount > 0) {
                val remaining = store.getPlaylist(local.id)?.songs.orEmpty()
                for (song in songs) {
                    if (remaining.none { it.videoId == song.videoId }) {
                        for (id in setOf(browseId, local.browseId, local.id)) PlaylistMembershipCache.remove(id, song.videoId)
                    }
                }
                _detailStack.update { pages ->
                    pages.map { if (it.browseId == browseId) it.copy(songs = UiState.Success(remaining)) else it }
                }
            }
            onResult(removedCount, songs.size)
            return
        }
        val writeProfile = authStore.queueMixProfile()
        if (writeProfile == null) {
            onResult(0, songs.size)
            return
        }
        val canWrite = { authStore.queueMixProfile() == writeProfile && canRemovePlaylistTrack(browseId) }
        viewModelScope.launch {
            val tracks = YtMusicRepository.completePlaylistTracks("VL$cleanId", canWrite).getOrNull().orEmpty()
            val usedSetIds = mutableSetOf<String>()
            val pairs = mutableListOf<Pair<String, String>>()
            for (song in songs) {
                val matches = tracks.filter { it.videoId == song.videoId }
                val row = if (song.setVideoId == null) {
                    matches.firstOrNull { it.setVideoId != null && it.setVideoId !in usedSetIds }
                } else {
                    matches.firstOrNull { it.setVideoId == song.setVideoId && it.setVideoId !in usedSetIds }
                }
                val rowId = row?.setVideoId
                if (rowId != null) {
                    usedSetIds.add(rowId)
                    pairs.add(rowId to song.videoId)
                }
            }
            if (pairs.isEmpty() || !canWrite()) {
                onResult(0, songs.size)
                return@launch
            }
            val removed = YtMusicRepository.removeFromPlaylist(cleanId, pairs, canWrite)
            if (removed.isFailure || !canWrite()) {
                onResult(0, songs.size)
                return@launch
            }
            libraryStale = true
            val removedIds = pairs.map { it.first }.toSet()
            pendingPlaylistAdditions[cleanId]?.let { pending ->
                pendingPlaylistAdditions[cleanId] = pending.filterNot { it.setVideoId in removedIds }
            }
            val remainingTracks = tracks.filterNot { it.setVideoId in removedIds }
            for ((_, videoId) in pairs) {
                val other = remainingTracks.firstOrNull { it.videoId == videoId }
                if (other == null) pickerMembership.removed(writeProfile, videoId, cleanId)
                else pickerMembership.added(writeProfile, videoId, cleanId, other.setVideoId)
                for (id in setOf(cleanId, browseId, "VL$cleanId")) {
                    if (other == null) PlaylistMembershipCache.remove(id, videoId)
                    else PlaylistMembershipCache.add(id, videoId, other.setVideoId)
                }
            }
            _detailStack.update { pages ->
                pages.map { page ->
                    val pageSongs = (page.songs as? UiState.Success)?.data
                    if (page.browseId != browseId || pageSongs == null) return@map page
                    val nextSongs = pageSongs.toMutableList()
                    for ((rowId, videoId) in pairs) {
                        val idx = nextSongs.indexOfFirst { it.setVideoId == rowId }
                            .takeIf { it >= 0 }
                            ?: nextSongs.indexOfFirst { it.videoId == videoId }
                        if (idx >= 0) nextSongs.removeAt(idx)
                    }
                    page.copy(songs = UiState.Success(nextSongs))
                }
            }
            onResult(pairs.size, songs.size)
        }
    }

    /**
     * Adds one of [DetailPage.suggestedSongs] to the playlist it was suggested
     * for: out of that section, and into the track list above it.
     *
     * Both halves, because either alone is a worse answer than doing nothing.
     * Only removing it — which is what this used to do — reads as the track
     * having been discarded rather than added: it leaves the Suggested list and
     * turns up nowhere, and the playlist it was added to looks unchanged until
     * the page is closed and reopened. Only adding it would leave YouTube still
     * suggesting a track that is now in the playlist.
     *
     * The row goes in complete, per-entry id included, because
     * [YtMusicRepository.addToPlaylist] reports the one it was just filed
     * under — so "Remove from this playlist" works on it immediately rather
     * than after a re-fetch. A response that named no id still adds the row;
     * it just can't offer to take it back out yet.
     */
    fun addSuggestedSong(browseId: String, song: Song, onComplete: ((Boolean) -> Unit)? = null) {
        val cleanId = browseId.removePrefix("VL")
        val localPlaylist = com.music.bitchord.data.spotify.LocalPlaylistStore.getPlaylist(browseId)
            ?: com.music.bitchord.data.spotify.LocalPlaylistStore.getPlaylist(cleanId)
        if (localPlaylist != null) {
            val added = com.music.bitchord.data.spotify.LocalPlaylistStore.addSong(localPlaylist.id, song)
            if (added) {
                PlaylistMembershipCache.add(cleanId, song.videoId)
                PlaylistMembershipCache.add(localPlaylist.id, song.videoId)
                _detailStack.value = _detailStack.value.map { page ->
                    if (page.browseId != browseId) {
                        page
                    } else {
                        page.copy(
                            suggestedSongs = page.suggestedSongs
                                .filterNot { it.videoId == song.videoId },
                        )
                    }
                }
                appendToOpenPlaylist(browseId, song, null)
                onComplete?.invoke(true)
            } else {
                onComplete?.invoke(false)
            }
            return
        }
        if (!requireSignIn()) {
            onComplete?.invoke(false)
            return
        }
        val playlistId = cleanId
        val writeProfile = authStore.queueMixProfile() ?: run { onComplete?.invoke(false); return }
        val canWrite = { authStore.queueMixProfile() == writeProfile }
        viewModelScope.launch {
            YtMusicRepository.addToPlaylist(playlistId, listOf(song.videoId), canWrite).fold(
                onSuccess = { added ->
                    if (!canWrite()) return@launch
                    libraryStale = true
                    val newSetVideoId = added[song.videoId]
                    pickerMembership.added(writeProfile, song.videoId, playlistId, newSetVideoId)
                    val songWithSetId = song.copy(setVideoId = newSetVideoId)
                    PlaylistMembershipCache.add(cleanId, song.videoId, newSetVideoId)
                    val existingPending = pendingPlaylistAdditions[cleanId].orEmpty()
                    if (existingPending.none { it.videoId == song.videoId }) {
                        pendingPlaylistAdditions[cleanId] = existingPending + songWithSetId
                    }
                    _detailStack.value = _detailStack.value.map { page ->
                        if (page.browseId != browseId) {
                            page
                        } else {
                            page.copy(
                                suggestedSongs = page.suggestedSongs
                                    .filterNot { it.videoId == song.videoId },
                            )
                        }
                    }
                    appendToOpenPlaylist(browseId, song, newSetVideoId)
                    onComplete?.invoke(true)
                },
                onFailure = {
                    onComplete?.invoke(false)
                },
            )
        }
    }

    fun addSongToPlaylist(browseId: String, song: Song, onComplete: ((Boolean) -> Unit)? = null) =
        addSuggestedSong(browseId, song, onComplete)

    /**
     * Puts [song] at the end of the playlist page at [browseId], if that page
     * is open — where YouTube itself puts it, so the order survives the next
     * fetch.
     *
     * An empty playlist counts as open: it renders as an empty-state message, and the
     * first track added to one has to replace that message rather than be
     * dropped for want of a list to join. Only that message, though — any other
     * error is a page that failed to load, whose real contents are unknown, and
     * answering it with a one-track listing would be a playlist invented out of
     * a network failure. A page still loading is left alone too: the fetch in
     * flight is newer than this and will land with the addition already in it.
     */
    private fun appendToOpenPlaylist(browseId: String, song: Song, setVideoId: String?) {
        val added = song.copy(setVideoId = setVideoId)
        _detailStack.value = _detailStack.value.map { page ->
            if (page.browseId != browseId) return@map page
            val songs = when (val state = page.songs) {
                is UiState.Success -> state.data
                is UiState.Error -> if (state.message == text(R.string.no_tracks_here) ||
                    state.message == text(R.string.spotify_import_empty_playlist) ||
                    state.message.contains("tracks", ignoreCase = true) ||
                    state.message.contains("empty", ignoreCase = true)
                ) emptyList() else return@map page
                UiState.Loading -> return@map page
            }
            // Already there — a track added twice is two real entries on
            // YouTube's side, but a duplicate row from a double tap is not
            // something the user asked for.
            if (songs.any { it.videoId == song.videoId }) return@map page
            page.copy(
                songs = UiState.Success(
                    songs + added.copy(
                        thumbnailUrl = added.thumbnailUrl ?: page.thumbnailUrl,
                    ),
                ),
            )
        }
    }

    /**
     * Renames a playlist, and says so everywhere it is named — see
     * [setPlaylistTitle]. Renaming is nearly always done from the playlist's
     * own page or its card, so there is always something on screen still
     * showing the old name.
     */
    fun renameLocalPlaylist(browseId: String, title: String) {
        val name = title.trim()
        if (name.isBlank()) return
        val local = com.music.bitchord.data.spotify.LocalPlaylistStore.getPlaylist(browseId) ?: return
        if (name == local.title) return
        com.music.bitchord.data.spotify.LocalPlaylistStore.renamePlaylist(local.id, name)
        _detailStack.update { pages ->
            pages.map { page ->
                if (page.browseId == local.browseId || page.browseId == browseId) {
                    page.copy(title = name)
                } else page
            }
        }
        PlaylistMembershipCache.setPlaylistTitles(
            com.music.bitchord.data.spotify.LocalPlaylistStore.playlists.value.map { lp ->
                UserPlaylist(playlistId = lp.browseId, title = lp.title, subtitle = "", thumbnailUrl = null)
            } + _playlists.value,
        )
    }

    fun renamePlaylist(playlist: UserPlaylist, title: String) {
        if (!requireSignIn()) return
        val name = title.trim()
        if (name.isBlank() || name == playlist.title) return
        viewModelScope.launch {
            YtMusicRepository.renamePlaylist(playlist.playlistId, name).fold(
                onSuccess = {
                    setPlaylistTitle(playlist, name)
                    libraryStale = true
                },
                onFailure = {},
            )
        }
    }

    /**
     * The playlist's entries as they stand on YouTube, for the reorder sheet —
     * see [YtMusicRepository.playlistEntries] for why not the open page's list.
     */
    fun loadPlaylistEntries(playlist: UserPlaylist, onResult: (Result<List<Song>>) -> Unit) {
        val local = com.music.bitchord.data.spotify.LocalPlaylistStore.getPlaylist(playlist.playlistId)
        if (local != null) {
            onResult(Result.success(local.songs))
            return
        }
        if (!requireSignIn()) return onResult(Result.failure(IllegalStateException("signed out")))
        viewModelScope.launch {
            onResult(YtMusicRepository.playlistEntries(playlist.browseId))
        }
    }

    /**
     * Saves a new running order for [playlist], sent as the fewest moves that
     * get from [original] to [reordered], and puts the open page — if this
     * playlist's is — into that order straight away rather than after a
     * re-fetch the feed may answer with the old order.
     */
    fun reorderPlaylist(
        playlist: UserPlaylist,
        original: List<Song>,
        reordered: List<Song>,
        onResult: (Boolean) -> Unit = {},
    ) {
        if (com.music.bitchord.data.spotify.LocalPlaylistStore.getPlaylist(playlist.playlistId) != null) {
            val saved = com.music.bitchord.data.spotify.LocalPlaylistStore.reorderSongs(playlist.playlistId, reordered)
            if (saved) {
                _detailStack.value = _detailStack.value.map { page ->
                    if (page.browseId != playlist.browseId || page.songs !is UiState.Success) {
                        page
                    } else {
                        page.copy(songs = UiState.Success(reordered.withArtwork(page.thumbnailUrl)))
                    }
                }
            }
            onResult(saved)
            return
        }
        if (!requireSignIn()) return onResult(false)
        viewModelScope.launch {
            YtMusicRepository.reorderPlaylist(
                playlist.playlistId,
                current = original.mapNotNull { it.setVideoId },
                target = reordered.mapNotNull { it.setVideoId },
            ).fold(
                onSuccess = {
                    libraryStale = true
                    com.music.bitchord.data.stats.ActivityStatsStore.recordPlaylistModified(playlist.browseId)
                    _detailStack.value = _detailStack.value.map { page ->
                        if (page.browseId != playlist.browseId || page.songs !is UiState.Success) {
                            page
                        } else {
                            page.copy(songs = UiState.Success(reordered.withArtwork(page.thumbnailUrl)))
                        }
                    }
                    onResult(true)
                },
                onFailure = { onResult(false) },
            )
        }
    }

    fun deletePlaylist(playlist: UserPlaylist) {
        if (!requireSignIn()) return
        viewModelScope.launch {
            YtMusicRepository.deletePlaylist(playlist.playlistId).fold(
                onSuccess = {
                    _playlists.value = _playlists.value
                        .filterNot { it.playlistId == playlist.playlistId }
                    // The card in the library tab, which is the surface the
                    // deletion was almost certainly ordered from — and which the
                    // re-fetch that used to stand in for this left in place; see
                    // [editPlaylistShelf].
                    editPlaylistShelf { items ->
                        items.filterNot { it.browseId == playlist.browseId }
                    }
                    // Its page may be the one open; a deleted playlist has
                    // nothing left to show.
                    _detailStack.value = _detailStack.value
                        .filterNot { it.browseId == playlist.browseId }
                    libraryStale = true
                },
                onFailure = {},
            )
        }
    }

    /**
     * Whether [browseId] is a playlist this account can be asked to edit.
     *
     * Only ever yes for a playlist [playlistOwned] has confirmed the account
     * made. "In this account's library" is not the same thing and cannot stand
     * in for it: `FEmusic_liked_playlists` lists a playlist saved from someone
     * else in exactly the shape it lists one this account created, so a lookup
     * in [playlists] alone called a stranger's playlist editable and the menus
     * offered Rename and Delete on it — neither of which YouTube would have
     * honoured.
     *
     * Strict rather than permissive-until-proven, so that every surface gives
     * the same answer for the same playlist. The permissive version was right on
     * a playlist's own page — where the page load supplies the answer — and
     * wrong on a card until that page had been opened once, which is a menu that
     * changes its mind about what a playlist is depending on where it is held.
     */
    fun editablePlaylist(browseId: String?): UserPlaylist? {
        if (browseId == null || _playlistOwned.value[browseId] != true) return null
        return _playlists.value.firstOrNull { it.browseId == browseId }
    }

    /**
     * Which playlists in this account's library the account actually made, by
     * browse id — see
     * [com.music.bitchord.data.innertube.InnertubeParser.parsePlaylistOwned].
     * An id absent from the map is one nothing has asked about yet, which is not
     * the same as a no.
     *
     * Observable, because the answer routinely arrives after whatever wanted it
     * is already on screen: a card's menu opens with nothing fetched, and the
     * rows that depend on this appear as [resolvePlaylistOwnership] answers.
     */
    private val _playlistOwned = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val playlistOwned: StateFlow<Map<String, Boolean>> = _playlistOwned.asStateFlow()

    /**
     * Finds out who made the playlist at [browseId], if it isn't already known.
     *
     * Only the playlist's own page states this, so a surface that has no page —
     * a card in the library, a search result — has to ask for one. Which is why
     * this is on demand rather than swept up front: the alternative is a request
     * per playlist every time the library loads, for a question most of them
     * will never be asked.
     *
     * Silent about anything that isn't a playlist in this account's library.
     * Nothing else can be renamed or deleted whatever the answer, so asking
     * would be a request spent to rule out what was never on offer.
     */
    fun resolvePlaylistOwnership(browseId: String?) {
        if (!_signedIn.value || browseId == null) return
        if (browseId in _playlistOwned.value || browseId in ownershipInFlight) return
        if (_playlists.value.none { it.browseId == browseId }) return
        ownershipInFlight += browseId
        viewModelScope.launch {
            YtMusicRepository.playlistOwned(browseId).onSuccess { owned ->
                if (owned != null) setPlaylistOwned(browseId, owned)
            }
            // Released either way. A failed lookup that stayed marked would
            // never be retried, leaving Rename off the user's own playlist for
            // the rest of the session over one dropped request.
            ownershipInFlight -= browseId
        }
    }

    /** Guards against a second lookup while the first is still out. */
    private val ownershipInFlight = mutableSetOf<String>()

    private fun setPlaylistOwned(browseId: String, owned: Boolean) {
        _playlistOwned.value = _playlistOwned.value + (browseId to owned)
    }


    /**
     * Guards every account write. All of them are signed-in-only, and the UI
     * hides them for guests — this is the backstop for a session that expired
     * between the menu opening and the tap.
     */
    private fun requireSignIn(): Boolean = _signedIn.value

    /**
     * Whether the library needs re-fetching. Set by every write above and
     * acted on when the tab is next opened, for the same reason [homeStale]
     * exists: rearranging a page under whoever is reading it is worse than
     * showing it a moment out of date.
     */
    private var libraryStale = false

    /** Call when the library tab becomes visible. */
    fun onLibraryShown() {
        loadPlaylists()
        if (!libraryStale) return
        libraryStale = false
        if (_library.value is UiState.Success) refresh(Feed.LIBRARY)
    }

    init {
        com.music.bitchord.util.MemoryPressure.register(onMemoryPressure)
        startSearchPipeline()
        startSuggestPipeline()
        startTypeaheadMediaPipeline()
        startLibrarySearchPipeline()
        if (!AppSettings.offlineMode.value) {
            loadHome()
        }
        viewModelScope.launch(Dispatchers.Default) {
            speedDialBaseItems.collect { items ->
                if (items.isNotEmpty()) {
                    com.music.bitchord.widget.SpeedDialWidgetSnapshot.updateFromShelfItems(
                        getApplication(),
                        items,
                    )
                }
            }
        }
        viewModelScope.launch {
            var wasOfflineMode = AppSettings.offlineMode.value
            AppSettings.offlineMode.collect { offline ->
                if (offline) {
                    refreshOfflineHome()
                } else if (wasOfflineMode) {
                    if (_homeRaw.value.isEmpty() && _home.value !is UiState.Success) {
                        loadHome()
                    } else if (homeStale) {
                        homeStale = false
                        refresh(Feed.HOME)
                    }
                }
                wasOfflineMode = offline
            }
        }
        viewModelScope.launch {
            var wasOfflineSearch = isOfflineNow()
            merge(AppSettings.offlineMode.drop(1), NetworkMonitor.online.drop(1)).collect {
                val offlineNow = isOfflineNow()
                if (offlineNow == wasOfflineSearch) return@collect
                wasOfflineSearch = offlineNow
                if (offlineNow) {
                    _suggestions.value = emptyList()
                    _typeaheadResults.value = emptyList()
                    searchSession = null
                    _searchLoadingMore.value = false
                    if (_filter.value !in OFFLINE_SEARCH_FILTERS) {
                        _filter.value = SearchFilter.ALL
                    }
                    refreshOfflineSearchIndex()
                    if (_query.value.isNotBlank()) {
                        runSearch()
                    } else {
                        _results.value = null
                        _offlineSongBadges.value = emptyMap()
                        _offlineBrowseBadges.value = emptyMap()
                    }
                } else {
                    _offlineSongBadges.value = emptyMap()
                    _offlineBrowseBadges.value = emptyMap()
                    if (_query.value.isNotBlank() && (_results.value != null || searchSubmitted)) {
                        runSearch()
                    }
                }
            }
        }
        @OptIn(FlowPreview::class)
        viewModelScope.launch {
            merge(
                Downloads.saved.drop(1),
                Downloads.collections.drop(1),
                AppSettings.localMusicUseAllFolders.drop(1),
                AppSettings.localMusicSelectedFolders.drop(1),
                AppSettings.localMusicCustomSafUris.drop(1),
                AppSettings.filterNonMusicAudio.drop(1),
            )
                .debounce(150)
                .collectLatest {
                    onDeviceEntriesLoaded = false
                    if (AppSettings.offlineMode.value ||
                        _detailStack.value.any { page -> isOnDeviceHubRoute(page.browseId) }
                    ) {
                        refreshOfflineHome()
                    }
                    if (isOfflineNow() && _query.value.isNotBlank()) {
                        runSearch()
                    }
                }
        }
        val isSaverProfile = com.music.bitchord.data.settings.AppSettings.performancePolicy.value.resolvedTier ==
            com.music.bitchord.data.settings.PerformanceTier.SAVER
        // Defer secondary off-screen tabs slightly so startup composition and first frame render
        // smoothly without CPU/network contention; stagger each feed so slow devices don't spike.
        viewModelScope.launch {
            delay(if (isSaverProfile) 900L else 500L)
            loadExplore()
            if (_signedIn.value) {
                delay(if (isSaverProfile) 450L else 200L)
                loadLibrary()
                delay(if (isSaverProfile) 450L else 200L)
                loadAccount()
                delay(if (isSaverProfile) 450L else 200L)
                loadPlaylists()
            }
        }
        viewModelScope.launch {
            // drop(1): the current value is just the count so far, not a play.
            PlaybackTracker.registeredPlays.drop(1).collect { homeStale = true }
        }
        viewModelScope.launch {
            combine(
                AppSettings.localMusicUseAllFolders,
                AppSettings.localMusicSelectedFolders,
                AppSettings.localMusicCustomSafUris,
                AppSettings.filterNonMusicAudio,
            ) { useAll, selected, customSaf, filter ->
                listOf(useAll, selected, customSaf, filter)
            }.drop(1).collect {
                searchCache.snapshot().keys.filter { it.startsWith("${SearchSource.LOCAL.name}:") }
                    .forEach(searchCache::remove)
                if (_searchSource.value == SearchSource.LOCAL && searchSubmitted && _query.value.isNotBlank()) {
                    runSearch()
                }
                if (librarySongsJob != null) loadLibrarySongs()
                for (id in listOf(ON_DEVICE_BROWSE_ID, "local:all", "local:downloads")) {
                    if (_detailStack.value.any { page -> page.browseId == id }) {
                        reloadLocalDetail(id)
                    }
                }
            }
        }
        viewModelScope.launch {
            // Emptied from Settings while the folder sits open underneath.
            AudioCache.contentsChanged.drop(1).collect {
                cachedSongsLoaded = false
                if (_detailStack.value.any { page -> page.browseId == CACHE_FOLDER_BROWSE_ID }) {
                    reloadLocalDetail(CACHE_FOLDER_BROWSE_ID)
                }
                if (isOfflineNow() && _query.value.isNotBlank()) {
                    runSearch()
                }
            }
        }
        viewModelScope.launch {
            AppSettings.webdavUrl.drop(1).collect {
                reloadRemoteDetail(com.music.bitchord.data.webdav.WebDavConfig.BROWSE_ID)
            }
        }
        viewModelScope.launch {
            combine(
                AppSettings.smbHost,
                AppSettings.smbShare,
                AppSettings.smbBasePath,
                AppSettings.smbUsername,
                AppSettings.smbPassword,
            ) { fields -> fields.toList() }
                .drop(1)
                .debounce(300)
                .collect { reloadRemoteDetail(com.music.bitchord.data.smb.SmbConfig.BROWSE_ID) }
        }
        viewModelScope.launch {
            AppSettings.homeShelfOrder.drop(1).collect {
                publishHome()
                if (!AppSettings.offlineMode.value) {
                    prefetchPrioritizedHomeShelves(listenerKey(), homeLoadGeneration.get())
                }
            }
        }
        viewModelScope.launch {
            AppSettings.hiddenHomeShelves.drop(1).collect { publishHome() }
        }
        viewModelScope.launch {
            com.music.bitchord.data.aimusic.AiMusicFilter.changes.drop(1).collectLatest {
                delay(1_000)
                publishHome()
                loadHome()
                loadExplore()
                refreshMixesDial()
            }
        }
        viewModelScope.launch {
            // A leftover APK only means "Install Now" for the session that
            // downloaded it — see AppUpdateChecker.clearCache.
            AppUpdateChecker.clearCache(getApplication())
            AppUpdateChecker.check()
            FestivalRemoteConfig.check()
        }
    }

    override fun onCleared() {
        com.music.bitchord.util.MemoryPressure.unregister(onMemoryPressure)
        super.onCleared()
    }

    /**
     * Whether a play has been registered since the home feed was last fetched.
     *
     * The feed leads with listening history, so it's out of date the moment a
     * track starts — but re-fetching there would rearrange the page under
     * whoever is reading it, and the tab is usually in the background anyway.
     * It's re-fetched when the tab is next opened instead.
     */
    private var homeStale = false

    private var lastLocaleTag: String = Innertube.currentLocaleTag

    /**
     * Checks whether the active application locale has changed since the last fetch.
     * When changed, clears the session scope and re-fetches Home and Explore feeds
     * so localized content from YouTube Music reflects the new language.
     */
    fun checkLocaleChange() {
        val currentTag = Innertube.currentLocaleTag
        if (currentTag != lastLocaleTag) {
            lastLocaleTag = currentTag
            HomeShelfKey.clearCache()
            viewModelScope.launch {
                Innertube.refreshSessionScope()
                loadHome()
                loadExplore()
            }
        }
    }

    /** Call when the home tab becomes visible. */
    fun onHomeShown() {
        if (AppSettings.offlineMode.value) {
            refreshOfflineHome()
            return
        }
        if (!homeStale) return
        homeStale = false
        // A first load already in flight will pick the new play up by itself.
        if (_home.value is UiState.Success) refresh(Feed.HOME)
    }

    /** Refreshes the on-device track snapshot backing Dedicated Offline Home. */
    fun refreshOfflineHome() {
        val context = getApplication<Application>()
        _hasStoragePermission.value = LocalMediaRepository.hasStoragePermission(context)
        offlineHomeRefreshJob?.cancel()
        offlineHomeRefreshJob = viewModelScope.launch {
            loadOnDeviceEntries(context)
        }
    }

    private fun loadAccount() {
        val identity = listenerKey()
        viewModelScope.launch {
            val account = YtMusicRepository.account().getOrNull()
            if (identity != listenerKey()) return@launch
            _account.value = account
            // A channel picked in the in-app browser arrives as ids and nothing
            // else — the page's `ytcfg` never says what the channel is called.
            // The account menu, asked *as* that channel, answers with its name,
            // which is what the settings row needs to show.
            if (account != null && _selectedChannelKey.value != null) {
                _selectedChannelName.value = account.name
                val accountId = _activeAccountId.value
                val profileId = _activeProfileId.value
                val session = accountId?.let { id -> authStore.sessions.firstOrNull { it.accountId == id } }
                val updated = session?.let { saved -> saved.copy(
                    name = account.name, email = account.email,
                    profiles = saved.profiles.map { profile ->
                        if (profile.profileId == profileId) profile.copy(
                            name = account.name, handle = account.email, avatar = account.thumbnailUrl,
                        ) else profile
                    },
                ) }
                if (updated != null) {
                    authStore.upsertSession(updated, activate = false)
                    _googleAccounts.value = authStore.sessions
                }
            }
        }
    }

    /**
     * A feed that can be pulled down to refresh. Tracked per feed rather than
     * as one flag: a pull on Library while Home is still refreshing in the
     * background shouldn't leave the wrong tab showing a loader.
     */
    enum class Feed { HOME, EXPLORE, LIBRARY, PODCASTS }

    private val _refreshing = MutableStateFlow(emptySet<Feed>())
    val refreshing: StateFlow<Set<Feed>> = _refreshing.asStateFlow()

    /**
     * Re-fetches [feed] in place. Unlike the `load*` entry points this leaves
     * the current content on screen rather than dropping back to the loading
     * state — a refresh that swapped the page for a spinner would be a worse
     * experience than the stale content it replaces.
     */
    fun refresh(feed: Feed) {
        if (feed == Feed.HOME && AppSettings.offlineMode.value) {
            refreshOfflineHome()
            return
        }
        if (feed in _refreshing.value) return
        if (feed == Feed.LIBRARY && !_signedIn.value) return
        val identity = listenerKey()
        _refreshing.value = _refreshing.value + feed
        viewModelScope.launch {
            when (feed) {
                Feed.HOME -> {
                    refreshHome(identity)
                    val activeMood = _selectedHomeMood.value
                    if (activeMood != HomeMood.ALL) {
                        selectHomeMood(activeMood, forceRefresh = true)
                    }
                }
                Feed.EXPLORE -> coroutineScope {
                    val exploreJob = async { fetchExplore() }
                    val liveJob = async { fetchLiveStations(force = true) }
                    val mixesJob = async { fetchRadioMixes() }
                    exploreJob.await()
                    liveJob.await()
                    mixesJob.await()
                }
                Feed.LIBRARY -> fetchLibrary(identity)
                Feed.PODCASTS -> fetchPodcasts(identity, inPlace = true)
            }
            _refreshing.value = _refreshing.value - feed
        }
    }

    fun ensurePodcastsLoaded() {
        val identity = listenerKey()
        if (_podcastsFeed.value is UiState.Success && podcastsLoadedIdentity == identity) return
        if (podcastsLoadInFlight) return
        loadPodcasts()
    }

    fun loadPodcasts() {
        val identity = listenerKey()
        if (_podcastsFeed.value !is UiState.Success || podcastsLoadedIdentity != identity) {
            _podcastsFeed.value = UiState.Loading
        }
        viewModelScope.launch { fetchPodcasts(identity, inPlace = false) }
    }

    private suspend fun fetchPodcasts(identity: String?, inPlace: Boolean) {
        if (podcastsLoadInFlight) return
        podcastsLoadInFlight = true
        try {
            val (homeResult, landingResult, followedResult, newEpisodesResult) = coroutineScope {
                val h = async { YtMusicRepository.podcastsHome() }
                val l = async { YtMusicRepository.podcastsLanding() }
                val f = async { if (_signedIn.value) YtMusicRepository.followedShows().getOrNull().orEmpty() else emptyList() }
                val n = async { if (_signedIn.value) YtMusicRepository.newEpisodes().getOrNull().orEmpty() else emptyList() }
                PodcastsBundle(h.await(), l.await(), f.await(), n.await())
            }
            if (identity != listenerKey()) return
            val homeFeed = homeResult.getOrNull()
            val landing = landingResult.getOrNull().orEmpty()
            if (homeFeed == null && landing.isEmpty()) {
                val err = homeResult.exceptionOrNull() ?: landingResult.exceptionOrNull()
                if (!inPlace || _podcastsFeed.value !is UiState.Success) {
                    _podcastsFeed.value = UiState.Error(err?.friendly() ?: "Could not load podcasts")
                }
                return
            }
            val homeShelves = homeFeed?.shelves.orEmpty()
            val fresh = PodcastsDial.fresh(newEpisodesResult, followedResult, PodcastsDial.picks(homeShelves, landing))
            val feed = PodcastsDial.feed(homeShelves, homeFeed?.continuation, landing, fresh)
            val epIds = (feed.shelves + feed.landing).flatMap { it.items }.mapNotNull { it.videoId }
            EpisodeProgress.know(epIds)
            KnownEpisodes.add(epIds)
            podcastsLoadedIdentity = identity
            _podcastsFeed.value = UiState.Success(feed)
        } finally {
            podcastsLoadInFlight = false
        }
    }

    fun loadMorePodcasts() {
        val current = (_podcastsFeed.value as? UiState.Success)?.data ?: return
        val token = current.continuation ?: return
        if (_podcastsLoadingMore.value) return
        val identity = listenerKey()
        _podcastsLoadingMore.value = true
        viewModelScope.launch {
            try {
                YtMusicRepository.morePodcastsHome(token).onSuccess { more ->
                    if (identity != listenerKey()) return@onSuccess
                    val latest = (_podcastsFeed.value as? UiState.Success)?.data ?: return@onSuccess
                    val epIds = more.shelves.flatMap { it.items }.mapNotNull { it.videoId }
                    EpisodeProgress.know(epIds)
                    KnownEpisodes.add(epIds)
                    _podcastsFeed.value = UiState.Success(PodcastsDial.more(latest, more.shelves, more.continuation))
                }
            } finally {
                _podcastsLoadingMore.value = false
            }
        }
    }

    fun loadExplore() {
        _explore.value = UiState.Loading
        viewModelScope.launch { fetchExplore() }
        loadLiveStations()
        viewModelScope.launch { fetchRadioMixes() }
    }

    fun ensureExploreLoaded() {
        if (_explore.value is UiState.Error) loadExplore()
    }

    /** Loads personalised mixes (signed in) or public mood mix shelves (guest) for the Radio tab. */
    fun onRadioShown() {
        val identity = listenerKey()
        val alreadyLoaded = radioMixesLoadedIdentity == identity &&
            (
                if (_signedIn.value) {
                    (_radioMixes.value as? UiState.Success)?.data?.isNotEmpty() == true
                } else {
                    _fallbackMoodMixes.value.isNotEmpty()
                }
            )
        if (alreadyLoaded) return
        if (radioMixesJob?.isActive == true) return
        radioMixesJob = viewModelScope.launch {
            try {
                fetchRadioMixes()
            } finally {
                radioMixesJob = null
            }
        }
    }

    private suspend fun fetchRadioMixes() {
        val identity = listenerKey()
        val signed = _signedIn.value
        if (!signed) {
            _radioMixes.value = UiState.Success(emptyList())
            val shelves = YtMusicRepository.publicMoodMixShelves().getOrDefault(emptyList())
            if (identity != listenerKey() || _signedIn.value) return
            _fallbackMoodMixes.value = shelves
            if (shelves.isNotEmpty()) radioMixesLoadedIdentity = identity
            return
        }

        if (_radioMixes.value !is UiState.Success) {
            _radioMixes.value = UiState.Loading
        }
        val result = YtMusicRepository.mixedForYouKeyed()
        if (identity != listenerKey()) return
        result.fold(
            onSuccess = { mixes ->
                _radioMixes.value = UiState.Success(mixes)
                radioMixesLoadedIdentity = identity
                if (mixes.isEmpty()) {
                    val shelves = YtMusicRepository.publicMoodMixShelves().getOrDefault(emptyList())
                    if (identity == listenerKey()) _fallbackMoodMixes.value = shelves
                } else {
                    _fallbackMoodMixes.value = emptyList()
                }
            },
            onFailure = { err ->
                if ((_radioMixes.value as? UiState.Success)?.data.isNullOrEmpty()) {
                    _radioMixes.value = UiState.Error(err.friendly())
                }
                if (_fallbackMoodMixes.value.isEmpty()) {
                    val shelves = YtMusicRepository.publicMoodMixShelves().getOrDefault(emptyList())
                    if (identity == listenerKey()) _fallbackMoodMixes.value = shelves
                }
            },
        )
    }

    fun loadLiveStations(force: Boolean = false) {
        if (!force && (_liveStations.value as? UiState.Success)?.data?.isNotEmpty() == true) {
            return
        }
        if (!force && liveStationsJob?.isActive == true) return
        liveStationsJob?.cancel()
        if (_liveStations.value !is UiState.Success) {
            _liveStations.value = UiState.Loading
        }
        liveStationsJob = viewModelScope.launch {
            fetchLiveStations(force = force)
        }
    }

    private suspend fun fetchLiveStations(force: Boolean) {
        val seeds = recentArtistSeeds()
        val existingSuccess = (_liveStations.value as? UiState.Success)?.takeIf { it.data.isNotEmpty() }
        _liveStations.value = YtMusicRepository.liveStations(
            homeShelves = _homeRaw.value,
            seedArtists = seeds,
            forceRefresh = force,
        ).fold(
            onSuccess = { stations ->
                if (stations.isEmpty()) existingSuccess ?: UiState.Success(emptyList())
                else UiState.Success(stations)
            },
            onFailure = { failure ->
                existingSuccess ?: UiState.Error(failure.friendly())
            },
        )
    }

    private fun recentArtistSeeds(): List<String> = buildList {
        (_history.value as? UiState.Success)?.data?.forEach { song ->
            val artist = song.artist.trim()
            if (artist.isNotBlank() && !artist.equals("YouTube Music", ignoreCase = true)) {
                add(artist)
            }
        }
        _homeRaw.value.asSequence()
            .flatMap { it.items.asSequence() }
            .forEach { item ->
                val artist = InnertubeParser.artistFromSubtitle(item.subtitle).trim()
                if (artist.isNotBlank() &&
                    !artist.equals("YouTube Music", ignoreCase = true) &&
                    !artist.contains("watching", ignoreCase = true)
                ) {
                    add(artist)
                }
            }
    }.distinct().take(5)

    private fun maybeMergeHomeLiveStations(shelves: List<HomeShelf>) {
        val liveIds = shelves.asSequence()
            .flatMap { it.items.asSequence() }
            .filter { it.isLive }
            .mapNotNull { it.videoId }
            .toSet()
        if (liveIds.isEmpty()) return
        if (mergedHomeLiveIds.addAll(liveIds)) {
            loadLiveStations(force = true)
        }
    }

    private suspend fun fetchExplore() {
        val state = YtMusicRepository.moodAndGenres().fold(
            onSuccess = { sections ->
                if (sections.isEmpty()) {
                    UiState.Error(text(R.string.nothing_to_explore))
                } else {
                    UiState.Success(sections)
                }
            },
            onFailure = { UiState.Error(it.friendly()) },
        )
        _explore.value = state
        (state as? UiState.Success)?.data?.let(::loadMoodGenreArtwork)
    }

    /**
     * Category buttons do not carry thumbnails themselves. Resolve a small
     * number at a time from the shelves they open, so the grid gains real art
     * without saturating the browse client or delaying the category list.
     */
    private fun loadMoodGenreArtwork(sections: List<MoodGenreSection>) {
        viewModelScope.launch {
            val limiter = Semaphore(4)
            coroutineScope {
                sections.flatMap(MoodGenreSection::items).forEach { item ->
                    launch {
                        val artwork = limiter.withPermit {
                            YtMusicRepository.moodGenreArtwork(item.browseId, item.params).getOrNull()
                        } ?: return@launch
                        val current = (_explore.value as? UiState.Success)?.data ?: return@launch
                        _explore.value = UiState.Success(current.map { section ->
                            section.copy(items = section.items.map { currentItem ->
                                if (currentItem.browseId == item.browseId && currentItem.params == item.params) {
                                    currentItem.copy(thumbnailUrl = artwork)
                                } else {
                                    currentItem
                                }
                            })
                        })
                    }
                }
            }
        }
    }

    fun openMoodGenre(item: MoodGenre) {
        _selectedMoodGenre.value = item
        _moodGenreShelves.value = UiState.Loading
        viewModelScope.launch {
            _moodGenreShelves.value = YtMusicRepository.moodGenreShelves(item.browseId, item.params).fold(
                onSuccess = { shelves ->
                    if (shelves.isEmpty()) UiState.Error(text(R.string.nothing_to_explore))
                    else UiState.Success(shelves)
                },
                onFailure = { UiState.Error(it.friendly()) },
            )
        }
    }

    fun closeMoodGenre(): Boolean {
        if (_selectedMoodGenre.value == null) return false
        _selectedMoodGenre.value = null
        return true
    }

    /**
     * Switches Home in-place to the selected [HomeMood] feed. Fetches YT Music
     * mood shelves when available, caches per account & mood, and falls back to
     * mood-filtered Home shelves if the remote feed is sparse or unreachable.
     */
    fun selectHomeMood(mood: HomeMood, forceRefresh: Boolean = false) {
        if (mood == HomeMood.ALL) {
            homeMoodFeedJob?.cancel()
            homeMoodFeedJob = null
            _selectedHomeMood.value = HomeMood.ALL
            _moodHomeFeed.value = null
            return
        }
        if (AppSettings.offlineMode.value) return

        val identity = listenerKey()
        val cacheKey = identity to mood
        _selectedHomeMood.value = mood

        if (!forceRefresh) {
            homeMoodFeedCache[cacheKey]?.let { cached ->
                homeMoodFeedJob?.cancel()
                homeMoodFeedJob = null
                _moodHomeFeed.value = UiState.Success(cached)
                return
            }
        }

        homeMoodFeedJob?.cancel()
        _moodHomeFeed.value = UiState.Loading
        homeMoodFeedJob = viewModelScope.launch {
            val resolvedGenre = resolveMoodGenreTarget(mood)
            val remoteResult = if (resolvedGenre != null) {
                YtMusicRepository.moodGenreShelves(resolvedGenre.browseId, resolvedGenre.params)
            } else {
                null
            }
            if (identity != listenerKey() || _selectedHomeMood.value != mood) return@launch

            val remoteShelves = remoteResult?.getOrNull()
                ?.filter { it.items.isNotEmpty() }
                ?.distinctBy { it.title.trim().lowercase(Locale.ROOT) }
                .orEmpty()

            if (remoteShelves.isNotEmpty()) {
                homeMoodFeedCache[cacheKey] = remoteShelves
                _moodHomeFeed.value = UiState.Success(remoteShelves)
            } else {
                val fallback = mood.filterShelves(_homeRaw.value).filter { it.items.isNotEmpty() }
                _moodHomeFeed.value = UiState.Success(fallback)
            }
        }
    }

    private suspend fun resolveMoodGenreTarget(mood: HomeMood): MoodGenre? {
        val existingSections = (_explore.value as? UiState.Success)?.data
        val sections = existingSections ?: if (mood.ytMusicParams == null) {
            YtMusicRepository.moodAndGenres().getOrNull()?.also { fetched ->
                if (fetched.isNotEmpty() && _explore.value !is UiState.Success) {
                    _explore.value = UiState.Success(fetched)
                }
            }
        } else {
            null
        }
        val allItems = sections.orEmpty().flatMap(MoodGenreSection::items)
        val exactMatch = allItems.firstOrNull { item ->
            item.title.equals(mood.label, ignoreCase = true)
        }
        val keywordMatch = exactMatch ?: allItems.firstOrNull { item ->
            val lower = item.title.lowercase(Locale.ROOT)
            mood.keywords.any { kw -> lower.contains(kw) }
        }
        return keywordMatch ?: mood.ytMusicParams?.let { params ->
            MoodGenre(
                title = mood.label,
                browseId = "FEmusic_moods_and_genres_category",
                params = params,
            )
        }
    }

    /** Tapping a tab should leave any pushed page behind. */
    fun clearDetail() {
        if (_detailStack.value.isNotEmpty()) _detailStack.value = emptyList()
    }

    /** Restores a previously saved detail stack (e.g. when returning to the Library tab). */
    fun restoreDetailStack(pages: List<DetailPage>) {
        _detailStack.value = pages
    }

    fun loadHome() {
        if (AppSettings.offlineMode.value) return
        val identity = listenerKey()
        val generation = homeLoadGeneration.incrementAndGet()
        val betterYtAlgo = AppSettings.betterYtAlgoEnabled.value
        _homeRaw.value = emptyList()
        _homeShelfTitles.value = emptyList()
        _home.value = UiState.Loading
        homeContinuation = null
        homeSeenTitles.clear()
        mergedHomeLiveIds.clear()
        _homeLoadingMore.value = false
        _homeRecentlyPlayedLoading.value = if (betterYtAlgo) false else _signedIn.value
        // The core feed plus one browse per supplement (or just core FEmusic_home in BetterYTAlgo mode).
        _homePendingShelves.value = if (betterYtAlgo) 1 else (1 + YtMusicRepository.HOME_SUPPLEMENT_BROWSE_IDS.size)
        viewModelScope.launch {
            launch {
                try {
                    YtMusicRepository.home()
                        .onSuccess { feed ->
                            if (!isCurrentHomeLoad(identity, generation)) return@onSuccess
                            homeContinuation = feed.continuation
                            val shelvesToPublish = if (betterYtAlgo) {
                                feed.shelves
                            } else {
                                val topPicksItems = feed.shelves.flatMap { it.items }
                                    .distinctBy { it.videoId ?: it.browseId ?: it.title }
                                    .take(6)
                                val synthesizedTopPicks = if (topPicksItems.isNotEmpty()) {
                                    HomeShelf(
                                        title = "Top Picks for You",
                                        subtitle = "",
                                        items = topPicksItems,
                                    )
                                } else null
                                if (synthesizedTopPicks != null) {
                                    listOf(synthesizedTopPicks) + feed.shelves
                                } else {
                                    feed.shelves
                                }
                            }
                            publishHomeShelves(shelvesToPublish)
                            prefetchPrioritizedHomeShelves(identity, generation)
                            refreshMixesDial()
                        }
                        .onFailure { failure ->
                            if (isCurrentHomeLoad(identity, generation) && _home.value !is UiState.Success) {
                                _home.value = UiState.Error(failure.friendly())
                            }
                        }
                } finally {
                    homeShelfRequestSettled(identity, generation)
                }
            }
            if (!betterYtAlgo) {
                launch {
                    YtMusicRepository.homeQuickPicksShelf()
                        .onSuccess { shelf ->
                            if (isCurrentHomeLoad(identity, generation)) {
                                _homeRecentlyPlayedLoading.value = false
                                shelf?.let { publishHomeShelves(listOf(it), prepend = true) }
                            }
                        }
                        .onFailure {
                            if (isCurrentHomeLoad(identity, generation)) _homeRecentlyPlayedLoading.value = false
                        }
                }
                // Defer secondary shelves slightly (400ms) so core home and quick picks load
                // instantly and render the first frame without CPU or network contention.
                launch {
                    delay(400)
                    if (!isCurrentHomeLoad(identity, generation)) return@launch
                    launch {
                        YtMusicRepository.homeRemixesShelf().onSuccess { shelf ->
                            if (isCurrentHomeLoad(identity, generation)) shelf?.let { publishHomeShelves(listOf(it)) }
                        }
                    }
                    launch {
                        YtMusicRepository.homeMusicVideosShelf().onSuccess { shelf ->
                            if (isCurrentHomeLoad(identity, generation)) shelf?.let { publishHomeShelves(listOf(it)) }
                        }
                    }
                    YtMusicRepository.HOME_SUPPLEMENT_BROWSE_IDS.forEach { browseId ->
                        launch {
                            try {
                                YtMusicRepository.homeSupplement(browseId).onSuccess { shelves ->
                                    if (isCurrentHomeLoad(identity, generation)) publishHomeShelves(shelves)
                                }
                            } finally {
                                homeShelfRequestSettled(identity, generation)
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * One of the parallel first-page requests has finished. Ignored once a newer
     * load has taken over, which has already reset the count for its own fan-out.
     */
    private fun homeShelfRequestSettled(identity: String?, generation: Long) {
        if (!isCurrentHomeLoad(identity, generation)) return
        _homePendingShelves.value = (_homePendingShelves.value - 1).coerceAtLeast(0)
    }

    private fun isCurrentHomeLoad(identity: String?, generation: Long) =
        identity == listenerKey() && generation == homeLoadGeneration.get()

    private fun publishHome() {
        val raw = _homeRaw.value
        if (raw.isEmpty() && _home.value !is UiState.Success) return
        val order = AppSettings.homeShelfOrder.value
        val hidden = AppSettings.hiddenHomeShelves.value
        val ordered = orderRawHomeShelves(raw, order)
        _homeShelfTitles.value = orderHomeShelfIds(
            rawShelfTitles = raw.map { it.title },
            savedOrder = order,
            includeSpeedDial = false,
            includeMelody = false,
            includeReplay = false,
            includeFindYourMood = false,
        )
        _home.value = UiState.Success(
            com.music.bitchord.data.aimusic.AiMusicFilter.shelves(
                ordered.filterNot { it.title in hidden },
            ).mapNotNull { shelf ->
                val music = shelf.items.filterNot { it.isPodcastTile() }
                if (music.isEmpty()) null else shelf.copy(items = music)
            },
        )
    }

    private fun publishHomeShelves(shelves: List<HomeShelf>, prepend: Boolean = false) {
        val existing = _homeRaw.value
        if (prepend) {
            // YouTube's core home can also contain a stale "Recently played"
            // shelf. The dedicated history endpoint wins and replaces it.
            val replacing = shelves.map { it.title.lowercase(Locale.ROOT) }.toSet()
            homeSeenTitles.addAll(replacing)
            _homeRaw.value = shelves + existing.filterNot {
                it.title.lowercase(Locale.ROOT) in replacing
            }
            publishHome()
            maybeMergeHomeLiveStations(shelves)
            return
        }
        val added = shelves.withoutRepeatsOf(existing)
            .filter { homeSeenTitles.add(it.title.lowercase(Locale.ROOT)) }
        if (added.isNotEmpty()) {
            val quickPicksIdx = existing.indexOfFirst {
                HomeShelfKey.fromTitle(it.title) == HomeShelfKey.QUICK_PICKS || it.title.equals("Quick picks", ignoreCase = true)
            }
            val updated = if (quickPicksIdx != -1 && added.any {
                HomeShelfKey.fromTitle(it.title) == HomeShelfKey.TOP_PICKS || it.title.equals("Top Picks for You", ignoreCase = true)
            }) {
                val topPicks = added.first {
                    HomeShelfKey.fromTitle(it.title) == HomeShelfKey.TOP_PICKS || it.title.equals("Top Picks for You", ignoreCase = true)
                }
                val remaining = added.filterNot {
                    HomeShelfKey.fromTitle(it.title) == HomeShelfKey.TOP_PICKS || it.title.equals("Top Picks for You", ignoreCase = true)
                }
                val list = existing.toMutableList()
                list.add(quickPicksIdx + 1, topPicks)
                list.addAll(remaining)
                list
            } else {
                existing + added
            }
            _homeRaw.value = updated
            publishHome()
            maybeMergeHomeLiveStations(added)
        }
    }

    /** Refreshes the core feed without blanking the current Play page first. */
    private suspend fun refreshHome(identity: String?) = coroutineScope {
        val betterYtAlgo = AppSettings.betterYtAlgoEnabled.value
        val quickPicks = if (betterYtAlgo) null else async { YtMusicRepository.homeQuickPicksShelf() }
        val remixes = if (betterYtAlgo) null else async { YtMusicRepository.homeRemixesShelf().getOrNull() }
        val videos = if (betterYtAlgo) null else async { YtMusicRepository.homeMusicVideosShelf().getOrNull() }
        val supplements = if (betterYtAlgo) null else async {
            YtMusicRepository.HOME_SUPPLEMENT_BROWSE_IDS.flatMap { browseId ->
                YtMusicRepository.homeSupplement(browseId).getOrDefault(emptyList())
            }
        }
        YtMusicRepository.home().onSuccess { feed ->
            if (identity != listenerKey()) return@onSuccess
            homeContinuation = feed.continuation
            homeSeenTitles.clear()
            val baseShelves = if (betterYtAlgo) {
                feed.shelves
            } else {
                val topPicksItems = feed.shelves.flatMap { it.items }
                    .distinctBy { it.videoId ?: it.browseId ?: it.title }
                    .take(6)
                val synthesizedTopPicks = if (topPicksItems.isNotEmpty()) {
                    HomeShelf(
                        title = "Top Picks for You",
                        subtitle = "",
                        items = topPicksItems,
                    )
                } else null
                listOfNotNull(synthesizedTopPicks) + feed.shelves +
                    listOfNotNull(remixes?.await(), videos?.await()) +
                    supplements?.await().orEmpty()
            }
            val shelves = baseShelves.withoutRepeatsOf(emptyList())
                .filter { homeSeenTitles.add(it.title.lowercase(Locale.ROOT)) }
            if (shelves.isNotEmpty()) {
                _homeRaw.value = shelves
                publishHome()
                maybeMergeHomeLiveStations(shelves)
                prefetchPrioritizedHomeShelves(identity, homeLoadGeneration.get())
                refreshMixesDial()
            }
        }
        quickPicks?.await()?.onSuccess { shelf ->
            if (identity == listenerKey()) shelf?.let { publishHomeShelves(listOf(it), prepend = true) }
        }
    }

    private fun prefetchPrioritizedHomeShelves(identity: String?, generation: Long) {
        if (homeContinuationInFlight || homeContinuation == null) return
        val hidden = AppSettings.hiddenHomeShelves.value
        val prioritizedTitles = AppSettings.homeShelfOrder.value.filter {
            it !in hidden &&
                it != HomeShelfSlot.SPEED_DIAL &&
                it != HomeShelfSlot.FIND_YOUR_MOOD &&
                it != HomeShelfSlot.MELODY &&
                it != HomeShelfSlot.REPLAY
        }
        if (prioritizedTitles.isEmpty()) return

        fun hasMissingPrioritized(): Boolean {
            val loadedTitles = _homeRaw.value.map { it.title }
            return prioritizedTitles.any { wanted ->
                loadedTitles.none { it.equals(wanted, ignoreCase = true) }
            }
        }
        if (!hasMissingPrioritized()) return

        homeContinuationInFlight = true
        viewModelScope.launch {
            var pages = 0
            try {
                while (pages < 5 &&
                    hasMissingPrioritized() &&
                    isCurrentHomeLoad(identity, generation)
                ) {
                    val token = homeContinuation ?: break
                    val result = YtMusicRepository.moreHome(token)
                    val feed = result.getOrNull() ?: break
                    if (!isCurrentHomeLoad(identity, generation)) break
                    val existing = _homeRaw.value
                    val added = feed.shelves.withoutRepeatsOf(existing)
                        .filter { homeSeenTitles.add(it.title.lowercase(Locale.ROOT)) }
                    homeContinuation = feed.continuation.takeIf { added.isNotEmpty() }
                    if (added.isNotEmpty()) {
                        _homeRaw.value = existing + added
                        publishHome()
                        maybeMergeHomeLiveStations(added)
                    } else {
                        break
                    }
                    pages++
                }
            } finally {
                homeContinuationInFlight = false
            }
        }
    }

    /**
     * Called as the Home list nears its end. A no-op while a page is already
     * in flight, once the feed is exhausted, or before the first page has
     * loaded — [homeContinuation] covers all three by construction.
     */
    fun loadMoreHome() {
        if (AppSettings.offlineMode.value) return
        val token = homeContinuation ?: return
        if (_homeLoadingMore.value || homeContinuationInFlight) return
        val identity = listenerKey()
        homeContinuationInFlight = true
        _homeLoadingMore.value = true
        viewModelScope.launch {
            try {
                YtMusicRepository.moreHome(token).onSuccess { feed ->
                    if (identity == listenerKey()) {
                        val existing = _homeRaw.value
                        val added = feed.shelves.withoutRepeatsOf(existing)
                            .filter { homeSeenTitles.add(it.title.lowercase(Locale.ROOT)) }
                        // A page with nothing new signals the feed has looped back on
                        // itself rather than run dry with a token still attached —
                        // treat it the same as exhausted so scrolling can't spin here.
                        homeContinuation = feed.continuation.takeIf { added.isNotEmpty() }
                        if (added.isNotEmpty()) {
                            _homeRaw.value = existing + added
                            publishHome()
                        }
                    }
                }
            } finally {
                homeContinuationInFlight = false
                if (identity == listenerKey()) _homeLoadingMore.value = false
            }
        }
    }

    fun loadLibrary() {
        if (!_signedIn.value) return
        val identity = listenerKey()
        _library.value = UiState.Loading
        viewModelScope.launch { fetchLibrary(identity) }
    }

    private suspend fun fetchLibrary(identity: String?) {
        val next = YtMusicRepository.library().fold(
            onSuccess = { page ->
                // Liked Music is published with just its first page on the tab;
                // the rest of the collection is synced into LikeState here, in
                // this ViewModel's scope, so it is cancelled with the screen and
                // a liked track past the first page still reads as liked.
                page.likedContinuation?.let { token -> syncLikedMusic(identity, token) }
                if (page.isEmpty) UiState.Error(text(R.string.library_empty))
                else UiState.Success(page.copy(likedContinuation = null))
            },
            onFailure = { UiState.Error(it.friendly()) },
        )
        if (identity == listenerKey()) _library.value = next
    }

    /**
     * Follows Liked Music's continuation chain to exhaustion, seeding each
     * page's ids into [LikeState] so every liked track reads as liked.
     *
     * Scoped to [viewModelScope] — a re-fetch of the library cancels and
     * replaces it, and it dies with the screen. It only ever seeds ids, never
     * retaining the full songs for pages already behind the tab.
     *
     * [identity] is the listener this token belongs to, checked before every
     * page: [LikeState] is a single shared map, not scoped per account, so a
     * sync still in flight when the listener switches must stop rather than
     * go on seeding the old account's likes into the new one's session.
     */
    private fun syncLikedMusic(identity: String?, token: String) {
        likedSyncJob?.cancel()
        likedSyncJob = viewModelScope.launch {
            YtMusicRepository.syncLikedMusic(token) { next ->
                if (identity != listenerKey()) null else YtMusicRepository.moreSongs(next).getOrNull()
            }
        }
    }

    /**
     * The account's listening history.
     *
     * Loaded on each visit rather than cached: it is a page whose whole subject
     * is what happened most recently, and one that opened showing the state it
     * was in last time would be answering a different question. Guests get the
     * signed-out message straight away, since there is no account to have a
     * history on.
     */
    fun loadHistory() {
        if (!_signedIn.value) {
            _history.value = UiState.Error(text(R.string.history_sign_in_required))
            return
        }
        val identity = listenerKey()
        _history.value = UiState.Loading
        viewModelScope.launch {
            val next = YtMusicRepository.history().fold(
                onSuccess = { songs ->
                    if (songs.isEmpty()) UiState.Error(text(R.string.history_empty))
                    else UiState.Success(songs)
                },
                onFailure = { UiState.Error(it.friendly()) },
            )
            if (identity == listenerKey()) _history.value = next
        }
    }

    /** Recent searches, kept on device as rich entity records. */
    val searchHistory: StateFlow<List<SearchHistoryEntity>> = SearchHistory.recent

    /**
     * Records a full entity payload in the history — used when the user taps
     * a suggestion, result row, or typeahead card so the recents list shows
     * real artwork and metadata instead of raw text.
     */
    fun recordEntity(entity: SearchHistoryEntity) = SearchHistory.record(entity)

    /**
     * Records a track entity from a search hit.
     * Checks _typeaheadResults first (live media while typing), then _results
     * (committed search). Falls back to recording the raw query if no song data
     * is available.
     */
    fun recordSearch() {
        val q = _query.value.trim()
        if (q.isEmpty()) return
        // Prefer typeahead results — they are live and always available while typing.
        val fromTypeahead = _typeaheadResults.value.firstOrNull {
            it is SearchResult.TopTrack || it is SearchResult.Track
        }
        if (fromTypeahead is SearchResult.Track) {
            recordEntity(SearchHistoryEntity(
                id = fromTypeahead.song.videoId,
                title = fromTypeahead.song.title,
                subtitle = listOfNotNull(fromTypeahead.song.artist).joinToString(" · "),
                artworkUrl = fromTypeahead.song.thumbnailUrl,
                entityType = EntityType.TRACK,
            ))
            return
        }
        if (fromTypeahead is SearchResult.TopTrack) {
            recordEntity(SearchHistoryEntity(
                id = fromTypeahead.song.videoId,
                title = fromTypeahead.song.title,
                subtitle = listOfNotNull(fromTypeahead.song.artist).joinToString(" · "),
                artworkUrl = fromTypeahead.song.thumbnailUrl,
                entityType = EntityType.TRACK,
            ))
            return
        }
        // Fall back to committed search results.
        val topResult = (_results.value as? UiState.Success)?.data?.firstOrNull {
            it is SearchResult.TopTrack || it is SearchResult.Track
        }
        if (topResult is SearchResult.Track) {
            recordEntity(SearchHistoryEntity(
                id = topResult.song.videoId,
                title = topResult.song.title,
                subtitle = listOfNotNull(topResult.song.artist).joinToString(" · "),
                artworkUrl = topResult.song.thumbnailUrl,
                entityType = EntityType.TRACK,
            ))
        } else if (topResult is SearchResult.TopTrack) {
            recordEntity(SearchHistoryEntity(
                id = topResult.song.videoId,
                title = topResult.song.title,
                subtitle = listOfNotNull(topResult.song.artist).joinToString(" · "),
                artworkUrl = topResult.song.thumbnailUrl,
                entityType = EntityType.TRACK,
            ))
        } else {
            // Fallback: record as a raw-text entity for backwards compatibility
            recordEntity(SearchHistoryEntity(
                id = "q:$q",
                title = q,
                subtitle = "",
                artworkUrl = null,
                entityType = EntityType.TRACK,
            ))
        }
    }

    /**
     * Runs a term the user picked out of a list rather than typed — a recent
     * search, or one of [suggestions] — and floats it to the top of the
     * history. Picking is as deliberate as submitting, so it searches on the
     * spot.
     *
     * Recording happens downstream via [recordSearch] when the user actually
     * interacts with a result (taps a song, album, or artist card), which
     * ensures the saved entity carries real artwork and metadata instead of
     * a blank placeholder.
     */
    fun searchFor(term: String) {
        _query.value = term
        searchSubmitted = true
        _suggestions.value = emptyList()
        _typeaheadResults.value = emptyList()
        runSearch()
    }

    fun removeSearch(id: String) = SearchHistory.remove(id)

    fun clearSearchHistory() = SearchHistory.clear()

    fun onQueryChange(newValue: String) {
        _query.value = newValue
        if (newValue.isBlank()) {
            searchSubmitted = false
            _suggestions.value = emptyList()
            _typeaheadResults.value = emptyList()
            _offlineSongBadges.value = emptyMap()
            _offlineBrowseBadges.value = emptyMap()
            _results.value = null
            // The list is about to switch from search results to recent
            // searches (or the empty state) — without this it can keep
            // whatever scroll offset the results list was left at, landing
            // the new, much shorter list somewhere other than the top.
            _searchScrollReset.value += 1
            return
        }
        if (isOfflineNow()) {
            searchSubmitted = true
            _suggestions.value = emptyList()
            _typeaheadResults.value = emptyList()
            runSearch()
            return
        }
        // Reset the submission gate so typeahead pipelines fire again.
        searchSubmitted = false
        if (_searchSource.value != SearchSource.YOUTUBE) {
            libraryQueryDebounce.tryEmit(newValue)
            return
        }
        // While typing, surface text completions — the pipeline already feeds
        // them through [suggestRequests] and publishes results via typeahead.
        suggestRequests.tryEmit(newValue)
    }

    /** Refreshes the in-memory on-device and cached song snapshots used by Offline Search. */
    fun refreshOfflineSearchIndex() {
        val context = getApplication<Application>()
        _hasStoragePermission.value = LocalMediaRepository.hasStoragePermission(context)
        viewModelScope.launch {
            loadOnDeviceEntries(context)
            cachedSongsSnapshot = runCatching {
                AudioCache.cachedSongs().map { it.song }
            }.getOrDefault(emptyList())
            cachedSongsLoaded = true
        }
    }

    private suspend fun ensureOfflineSearchData(context: android.content.Context) {
        if (!onDeviceEntriesLoaded) {
            loadOnDeviceEntries(context)
        }
        if (!cachedSongsLoaded) {
            cachedSongsSnapshot = runCatching {
                AudioCache.cachedSongs().map { it.song }
            }.getOrDefault(emptyList())
            cachedSongsLoaded = true
        }
    }

    @OptIn(FlowPreview::class)
    private fun startLibrarySearchPipeline() = viewModelScope.launch {
        libraryQueryDebounce
            .debounce(350L)
            .collectLatest { query ->
                if ((isOfflineNow() || _searchSource.value != SearchSource.YOUTUBE) && query.isNotBlank()) {
                    runSearch()
                }
            }
    }

    /**
     * Commits the current query text: clears suggestions/typeahead, runs the
     * full search, and records the term in history for future recall.
     */
    fun submitSearch() {
        val q = _query.value.trim()
        if (q.isEmpty()) return
        searchSubmitted = true
        _suggestions.value = emptyList()
        _typeaheadResults.value = emptyList()
        runSearch()
    }

    /**
     * Points the Search tab at YouTube Music, saved Library, or the Local Music folder.
     *
     * The query carries over: whatever is in the field is answered again by
     * the source just picked, so flipping is a way to compare the sources rather
     * than a reset.
     */
    fun setSearchSource(source: SearchSource) {
        if (_searchSource.value == source) return
        _searchSource.value = source
        _suggestions.value = emptyList()
        _typeaheadResults.value = emptyList()
        _searchScrollReset.value += 1
        if (isOfflineNow()) {
            if (_filter.value !in OFFLINE_SEARCH_FILTERS) {
                _filter.value = SearchFilter.ALL
            }
            if (_query.value.isNotBlank()) runSearch()
            return
        }
        when (source) {
            SearchSource.LOCAL -> {
                if (_filter.value != SearchFilter.ALL && _filter.value != SearchFilter.SONGS) {
                    _filter.value = SearchFilter.ALL
                }
                loadLibrarySongs()
                if (_query.value.isNotBlank()) runSearch()
            }
            SearchSource.LIBRARY -> {
                if (_filter.value == SearchFilter.VIDEOS) {
                    _filter.value = SearchFilter.ALL
                }
                loadPlaylists()
                if (_query.value.isNotBlank()) runSearch()
            }
            SearchSource.YOUTUBE -> {
                if (_query.value.isNotBlank()) submitSearch()
            }
            SearchSource.ADDONS -> {
                if (_query.value.isNotBlank()) submitSearch()
            }
        }
    }

    /**
     * Reads the Local Music folder for the Library source. Re-read on every
     * switch to it, so files added since — or a permission granted since —
     * are in the next answer; the last list stays up meanwhile.
     */
    fun loadLibrarySongs() {
        librarySongsJob?.cancel()
        librarySongsJob = viewModelScope.launch {
            val context = getApplication<Application>()
            val state = if (!AppSettings.hasAnyLocalFolderAccess(LocalMediaRepository.hasStoragePermission(context))) {
                UiState.Error(text(R.string.storage_required_read))
            } else {
                runCatching { LocalMediaRepository.getLocalMusic(context) }.fold(
                    onSuccess = { songs ->
                        if (songs.isEmpty()) UiState.Error(text(R.string.no_local_audio_found))
                        else UiState.Success(songs)
                    },
                    onFailure = { UiState.Error(text(R.string.no_local_audio_found)) },
                )
            }
            ensureActive()
            _librarySongs.value = state
        }
    }

    fun onFilterChange(value: SearchFilter) {
        if (_filter.value == value) return
        _filter.value = value
        searchSubmitted = true
        runSearch()
    }

    /**
     * A search asked for, as a request the pipeline below decides what to do
     * with.
     *
     * [requestId] is what makes a late answer harmless: a response is only
     * written to the screen if its id is still the newest one asked for.
     */
    private data class SearchRequest(
        val query: String,
        val filter: SearchFilter,
        val source: SearchSource,
        val requestId: Long,
    )

    private fun cacheKey(query: String, filter: SearchFilter, source: SearchSource) =
        "${source.name}:${filter.name}:$query"

    /**
     * The results of the longest earlier query this one starts with — near
     * enough to leave up while the narrower search runs.
     */
    private fun prefixMatch(query: String, filter: SearchFilter, source: SearchSource): List<SearchResult>? {
        val prefix = "${source.name}:${filter.name}:"
        return searchCache.snapshot()
            .filterKeys { it.startsWith(prefix) && query.startsWith(it.removePrefix(prefix), true) }
            .maxByOrNull { it.key.length }
            ?.value
            ?.rows
    }

    private fun runSearch() {
        val query = _query.value
        if (query.isBlank()) {
            newestRequestId.incrementAndGet()
            searchSession = null
            _searchLoadingMore.value = false
            _results.value = null
            return
        }
        val id = newestRequestId.incrementAndGet()
        _searchScrollReset.value += 1
        searchSession = null
        _searchLoadingMore.value = false
        searchRequests.tryEmit(SearchRequest(query, _filter.value, _searchSource.value, id))
    }

    private fun startSearchPipeline() = viewModelScope.launch {
        searchRequests
            .collectLatest { request ->
                if (isOfflineNow()) {
                    val context = getApplication<Application>()
                    ensureOfflineSearchData(context)
                    val hasLocalPermission = AppSettings.hasAnyLocalFolderAccess(
                        LocalMediaRepository.hasStoragePermission(context),
                    )
                    val entries = _onDeviceEntries.value
                    val downloadedCollections = Downloads.collectionsAmong(entries.map { it.song })
                    val projected = projectOfflineSearch(
                        query = request.query,
                        filter = request.filter,
                        onDeviceEntries = entries,
                        hasLocalPermission = hasLocalPermission,
                        cachedSongs = cachedSongsSnapshot,
                        completeCachedMediaIds = AudioCache.completeCachedMediaIdsSnapshot(),
                        downloadedCollections = downloadedCollections,
                        localPlaylists = com.music.bitchord.data.spotify.LocalPlaylistStore.playlists.value,
                    )
                    if (request.requestId != newestRequestId.get()) return@collectLatest
                    searchSession = null
                    _searchLoadingMore.value = false
                    _suggestions.value = emptyList()
                    _typeaheadResults.value = emptyList()
                    _offlineSongBadges.value = projected.songBadges
                    _offlineBrowseBadges.value = projected.browseBadges
                    _results.value = UiState.Success(projected.rows)
                    return@collectLatest
                }
                _offlineSongBadges.value = emptyMap()
                _offlineBrowseBadges.value = emptyMap()
                val key = cacheKey(request.query, request.filter, request.source)
                val exact = searchCache.get(key)
                val cached = exact?.rows ?: prefixMatch(request.query, request.filter, request.source)
                _results.value = cached?.let { UiState.Success(it) } ?: UiState.Loading
                if (exact != null) {
                    searchSession = SearchSession(key, request.requestId, request.filter, exact.continuation)
                    return@collectLatest
                }

                when (request.source) {
                    SearchSource.LOCAL -> {
                        val context = getApplication<Application>()
                        if (!AppSettings.hasAnyLocalFolderAccess(LocalMediaRepository.hasStoragePermission(context))) {
                            if (request.requestId != newestRequestId.get()) return@collectLatest
                            _results.value = UiState.Error(text(R.string.storage_required_read))
                            return@collectLatest
                        }
                        val localSongs: List<Song> = if (request.filter == SearchFilter.ALL || request.filter == SearchFilter.SONGS) {
                            runCatching { LocalMediaRepository.getLocalMusic(context) }
                                .getOrNull()
                                ?.filter { it.matchesSearch(request.query.trim()) }
                                ?: emptyList()
                        } else emptyList()

                        val localRows = localSongs.map { SearchResult.Track(it) }
                        if (request.requestId != newestRequestId.get()) return@collectLatest
                        if (localRows.isNotEmpty()) {
                            published(YtMusicRepository.SearchPage(localRows, null), key, request.requestId)
                        } else {
                            _results.value = UiState.Error(text(R.string.no_results))
                        }
                    }
                    SearchSource.LIBRARY -> {
                        val matchingPlaylists = if (request.filter == SearchFilter.ALL || request.filter == SearchFilter.PLAYLISTS) {
                            _playlists.value
                                .filter { it.title.contains(request.query.trim(), ignoreCase = true) }
                                .map {
                                    SearchResult.Browse(
                                        BrowseItem(
                                            browseId = it.browseId,
                                            title = it.title,
                                            subtitle = it.subtitle,
                                            thumbnailUrl = it.thumbnailUrl,
                                            type = BrowseType.PLAYLIST,
                                        )
                                    )
                                }
                        } else emptyList()

                        if (_signedIn.value) {
                            val result = YtMusicRepository.searchPage(request.query, request.filter, isLibrary = true)
                            if (request.requestId != newestRequestId.get()) return@collectLatest
                            _results.value = result.fold(
                                onSuccess = { page ->
                                    val existingBrowseIds = page.rows.mapNotNull {
                                        (it as? SearchResult.Browse)?.item?.browseId
                                    }.toSet()
                                    val newPlaylists = matchingPlaylists.filter { it.item.browseId !in existingBrowseIds }
                                    val mergedRows = newPlaylists + page.rows
                                    published(page.copy(rows = mergedRows), key, request.requestId)
                                },
                                onFailure = { failure ->
                                    if (matchingPlaylists.isNotEmpty()) {
                                        published(YtMusicRepository.SearchPage(matchingPlaylists, null), key, request.requestId)
                                    } else {
                                        UiState.Error(failure.friendly())
                                    }
                                },
                            )
                        } else {
                            if (request.requestId != newestRequestId.get()) return@collectLatest
                            if (matchingPlaylists.isNotEmpty()) {
                                published(YtMusicRepository.SearchPage(matchingPlaylists, null), key, request.requestId)
                            } else {
                                _results.value = UiState.Error(text(R.string.library_sign_in_description))
                            }
                        }
                    }
                    SearchSource.YOUTUBE -> {
                        val result = YtMusicRepository.searchPage(request.query, request.filter, isLibrary = false)
                        if (request.requestId != newestRequestId.get()) return@collectLatest
                        _results.value = result.fold(
                            onSuccess = { page -> published(page, key, request.requestId) },
                            onFailure = { failure -> UiState.Error(failure.friendly()) },
                        )
                    }
                    SearchSource.ADDONS -> {
                        val queryTrimmed = request.query.trim()
                        SearchHistory.recordAddonQuery(queryTrimmed)
                        val addons = SourceRegistry.active().filterIsInstance<AddonSource>()
                        if (addons.isEmpty()) {
                            if (request.requestId != newestRequestId.get()) return@collectLatest
                            _results.value = UiState.Error(text(R.string.search_addons_none))
                            return@collectLatest
                        }
                        val perAddon = coroutineScope {
                            addons.map { addon ->
                                async {
                                    withTimeoutOrNull(ADDON_SEARCH_TIMEOUT_MS) {
                                        runCatching { addon.search(queryTrimmed, limit = ADDON_SEARCH_LIMIT) }.getOrDefault(emptyList())
                                    } ?: emptyList()
                                }
                            }.map { it.await() }
                        }
                        val merged = buildList {
                            val longest = perAddon.maxOfOrNull { it.size } ?: 0
                            for (i in 0 until longest) perAddon.forEach { rows -> rows.getOrNull(i)?.let(::add) }
                        }
                        val addonRows = merged.map { SearchResult.Track(it) }
                        if (request.requestId != newestRequestId.get()) return@collectLatest
                        if (addonRows.isNotEmpty()) {
                            published(YtMusicRepository.SearchPage(addonRows, null), key, request.requestId)
                        } else {
                            _results.value = UiState.Error(text(R.string.no_results))
                        }
                    }
                }
            }
    }

    /**
     * Continues the visible search only when the list reaches its end. This is
     * deliberately separate from the first-page request: waiting for every
     * continuation was the reason a search sat on a spinner for seconds.
     */
    fun loadMoreSearchResults() {
        if (isOfflineNow()) return
        val session = searchSession ?: return
        val token = session.continuation ?: return
        if (_searchLoadingMore.value) return
        _searchLoadingMore.value = true
        viewModelScope.launch {
            val next = YtMusicRepository.searchContinuation(token, session.filter)
            val stillCurrent = searchSession == session && session.requestId == newestRequestId.get()
            if (stillCurrent) {
                next.onSuccess { page ->
                    val current = (_results.value as? UiState.Success)?.data.orEmpty()
                    val merged = (current + page.rows).distinctBy(::searchResultKey)
                    searchCache.put(session.key, SearchCacheEntry(merged, page.continuation))
                    searchSession = session.copy(continuation = page.continuation)
                    _results.value = UiState.Success(merged)
                }
                _searchLoadingMore.value = false
            }
        }
    }

    /**
     * The typeahead pipeline, alongside [startSearchPipeline] and for the same
     * structural reason — one long-lived collector rather than a coroutine per
     * keystroke, so a lookup the user has typed past doesn't take a pooled
     * socket down with it.
     *
     * This one *does* debounce, and that isn't the timer that was taken off the
     * search. It's two orders of magnitude shorter, and it's paid for by the
     * request behind it being a few hundred bytes rather than a full page of
     * results — a burst of keystrokes shouldn't each cost a round trip, but the
     * gap has to be short enough that the list is up before the next letter is
     * typed. Nothing is waiting on it either way: the row the user typed is
     * already on screen from the keystroke itself.
     *
     * A failure is left on the floor. There is no worthwhile way to report
     * "couldn't suggest anything" in a list of suggestions, and the typed text
     * is standing there as a working first row regardless.
     */
    @OptIn(FlowPreview::class)
    private fun startSuggestPipeline() = viewModelScope.launch {
        // Whether a list for [input] is still wanted. False once the field has
        // moved on: typed further, or searched — which empties [_suggestions],
        // and a late answer writing to it would reopen the suggestions over
        // the results the user is by then reading.
        fun stillWanted(input: String) = _query.value == input && !searchSubmitted

        suggestRequests
            .debounce(SUGGEST_DEBOUNCE_MS)
            .collectLatest { input ->
                if (isOfflineNow() || !stillWanted(input)) return@collectLatest
                val fetched = YtMusicRepository.searchSuggestions(input).getOrNull()
                    ?: return@collectLatest
                // Asked again on the way back; the field is live throughout.
                if (isOfflineNow() || !stillWanted(input)) return@collectLatest
                _suggestions.value = listOf(input) +
                    fetched.filterNot { it.equals(input, ignoreCase = true) }
            }
    }

    /**
     * Parallel pipeline that fetches live media results (tracks, artists,
     * albums) for the current query text. Runs alongside [startSuggestPipeline]
     * with its own debounce so a fast typist doesn't saturate the network.
     */
    @OptIn(FlowPreview::class)
    private fun startTypeaheadMediaPipeline() = viewModelScope.launch {
        suggestRequests
            .debounce(TYPEAHEAD_MEDIA_DEBOUNCE_MS)
            .collectLatest { input ->
                if (isOfflineNow()) {
                    _typeaheadResults.value = emptyList()
                    return@collectLatest
                }
                if (input.isBlank()) {
                    _typeaheadResults.value = emptyList()
                    return@collectLatest
                }
                // Only show media results while the user is still typing — not
                // reading committed search results. The query-text check on its
                // own isn't enough: a late suggestion callback can repopulate
                // _suggestions after submission, and we must not re-open the
                // typeahead dropdown under an already-committed search.
                if (searchSubmitted) {
                    _typeaheadResults.value = emptyList()
                    return@collectLatest
                }
                val result = YtMusicRepository.searchTypeahead(input).getOrNull()
                // If the field moved on, drop the result silently.
                if (isOfflineNow() || _query.value != input) {
                    _typeaheadResults.value = emptyList()
                    return@collectLatest
                }
                // Cap results so the dropdown doesn't grow unbounded.
                _typeaheadResults.value = result?.rows.orEmpty().take(TYPEAHEAD_MAX_RESULTS)
            }
    }

    /** Caches and publishes the initial result page without waiting for later pages. */
    private fun published(
        page: YtMusicRepository.SearchPage,
        key: String,
        requestId: Long,
    ): UiState<List<SearchResult>> {
        val rows = page.rows
        if (rows.isEmpty()) return UiState.Error(text(R.string.no_results))
        searchCache.put(key, SearchCacheEntry(rows, page.continuation))
        searchSession = SearchSession(key, requestId, _filter.value, page.continuation)
        prefetchTopResult(rows)
        return UiState.Success(rows)
    }

    private fun searchResultKey(row: SearchResult): String = when (row) {
        is SearchResult.TopTrack -> "v:${row.song.videoId}"
        is SearchResult.Track -> "v:${row.song.videoId}"
        is SearchResult.Browse -> "b:${row.item.browseId}"
    }

    // ---- Lucky Draw / Personalized Discovery Engine --------------------------
    private val recentLuckySeedIds = ArrayDeque<String>(24)

    val playRadioEvent = MutableSharedFlow<Pair<Song, QueueSource>>(extraBufferCapacity = 1)
    val luckyRadioToast = MutableSharedFlow<String>(extraBufferCapacity = 1)
    var playRadioHandler: ((Song, QueueSource) -> Unit)? = null

    fun refreshMixesDial() {
        viewModelScope.launch(Dispatchers.IO) {
            val rawShelves = _homeRaw.value
            val homeMixes = rawShelves.flatMap { it.items }.filter(MixesDialEngine::isYouTubeMix)
            val spotifyConnected = AppSettings.spotifySpdcToken.value.isNotBlank()

            val (mixedForYou, spotifyMixes) = coroutineScope {
                val ytJob = async {
                    runCatching {
                        YtMusicRepository.mixedForYou().getOrNull().orEmpty().filter(MixesDialEngine::isYouTubeMix)
                    }.getOrDefault(emptyList())
                }
                val spJob = async {
                    if (!spotifyConnected) {
                        emptyList()
                    } else {
                        runCatching {
                            withTimeoutOrNull(10_000L) {
                                SpotifyLibrary.playlists()
                                    .filter(MixesDialEngine::isSpotifyPersonalMix)
                                    .map(MixesDialEngine::spotifyPlaylistToTile)
                            }.orEmpty()
                        }.getOrDefault(emptyList())
                    }
                }
                ytJob.await() to spJob.await()
            }

            if (spotifyMixes.isNotEmpty()) {
                _spotifyMixesCache.value = spotifyMixes
            }
            val ytPool = (homeMixes + mixedForYou).distinctBy { it.browseId ?: it.title }
            val dealt = MixesDialEngine.pickMixes(
                youTube = ytPool,
                spotify = spotifyMixes,
                hiddenIds = AppSettings.hiddenSpeedDialIds.value,
                sleepTime = MixesDialEngine.isSleepTime(),
            )
            _mixesDialItems.value = dealt

            val freshArtItems = rawShelves.flatMap { it.items } + ytPool + spotifyMixes
            AppSettings.refreshPinnedSpeedDialArt(freshArtItems)
        }
    }

    fun playLuckyRadio(
        onPlayRadio: ((Song, QueueSource) -> Unit)? = null,
        onHaptic: (() -> Unit)? = null,
        onSongPicked: ((Song) -> Unit)? = null,
        onFailed: (() -> Unit)? = null,
    ) {
        onHaptic?.invoke()
        viewModelScope.launch {
            // Harvest candidate tracks attuned to the user's taste with 0ms launch latency:
            val candidates = mutableListOf<Song>()

            // 1. History songs (what the user actually plays)
            val historyState = _history.value
            if (historyState is UiState.Success) {
                candidates.addAll(historyState.data)
            }

            // 2. Home feed shelves (Quick picks, Listen again, Similar to, Mixed for you, etc.)
            val rawShelves = _homeRaw.value.ifEmpty { (_home.value as? UiState.Success)?.data.orEmpty() }
            for (shelf in rawShelves) {
                for (item in shelf.items) {
                    if (com.music.bitchord.data.aimusic.AiMusicFilter.isAi(item)) continue
                    val videoId = item.videoId
                    if (!videoId.isNullOrBlank()) {
                        candidates.add(
                            Song(
                                videoId = videoId,
                                title = item.title,
                                artist = InnertubeParser.artistFromSubtitle(item.subtitle),
                                thumbnailUrl = item.thumbnailUrl,
                            )
                        )
                    }
                }
            }

            // 3. Local/saved library songs
            val librarySongsState = _librarySongs.value
            if (librarySongsState is UiState.Success) {
                candidates.addAll(librarySongsState.data)
            }

            // Deduplicate candidate tracks
            val distinctCandidates = candidates.distinctBy { it.videoId }

            // Filter out recently rolled seeds so each roll feels fresh and surprising
            val freshCandidates = distinctCandidates.filter { it.videoId !in recentLuckySeedIds }
            var candidateSong = (if (freshCandidates.isNotEmpty()) freshCandidates else distinctCandidates)
                .shuffled()
                .firstOrNull()

            // Safe fallback if user has no home or history loaded yet (e.g. pristine first launch)
            if (candidateSong == null) {
                val fallbackSongs = runCatching {
                    YtMusicRepository.browseSongs("FEmusic_charts").getOrNull()?.songs
                }.getOrNull()?.takeIf { it.isNotEmpty() }
                    ?: runCatching {
                        YtMusicRepository.browseSongs("FEmusic_new_releases").getOrNull()?.songs
                    }.getOrNull()

                candidateSong = fallbackSongs?.shuffled()?.firstOrNull()
            }

            if (candidateSong == null) {
                onFailed?.invoke()
            }
            candidateSong?.let { song ->
                recentLuckySeedIds.addLast(song.videoId)
                while (recentLuckySeedIds.size > 24) {
                    recentLuckySeedIds.removeFirst()
                }
                onSongPicked?.invoke(song)

                val source = QueueSource("Chord Wave", PlaybackSourceType.EXPLORE)
                onPlayRadio?.invoke(song, source)
                    ?: playRadioHandler?.invoke(song, source)
                    ?: playRadioEvent.tryEmit(song to source)
            }
        }
    }

    /**
     * The enabled non-YouTube sources, asked at the same time and returned
     * split at YouTube's own place in the order.
     *
     * The split is what makes the Sources screen's ordering visible where it
     * matters most. A library server ranked above YouTube puts its own copies
     * at the top of the results — which is the whole point of ranking it there —
     * and one ranked below appears under them instead.
     *
     * Only the Songs filter fans out: albums, artists and playlists are
     * browse-shaped, and [MusicSource] deliberately answers for tracks only.
     *
     * Asked of the playback list rather than every enabled source, so a result
     * offered here is one this connection's ceiling would actually let play —
     * a row that can only be tapped into a YouTube stream is a lie about where
     * the track is coming from.
     */
    private suspend fun sourceResults(
        query: String,
        filter: SearchFilter,
    ): Pair<List<SearchResult>, List<SearchResult>> = coroutineScope {
        if (filter != SearchFilter.SONGS) return@coroutineScope emptyList<SearchResult>() to emptyList()
        val active = SourceRegistry.activeForPlayback()
        val youtubeRank = active.indexOfFirst { it.kind == SourceKind.YOUTUBE }
            .let { if (it < 0) active.size else it }

        val answers = active
            .filter { it.kind != SourceKind.YOUTUBE }
            .map { source ->
                source to async {
                    // Per-source, so one slow or unreachable server delays the
                    // results by at most this much rather than for as long as
                    // its socket takes to give up.
                    runCatching {
                        withTimeout(SOURCE_SEARCH_TIMEOUT_MS) { source.search(query, SOURCE_SEARCH_LIMIT) }
                    }.getOrDefault(emptyList())
                }
            }

        val above = mutableListOf<SearchResult>()
        val below = mutableListOf<SearchResult>()
        answers.forEach { (source, job) ->
            val rows = job.await().map { SearchResult.Track(it) }
            val rank = active.indexOfFirst { it.configId == source.configId }
            if (rank in 0 until youtubeRank) above += rows else below += rows
        }
        above to below
    }

    /**
     * Warms the stream URL for the top song result the instant results land,
     * not when it's tapped. [AudioCache] gives a head start to whatever's
     * already queued; a fresh search has nothing queued yet, and the top
     * result is overwhelmingly what gets tapped — see [play][MainActivity.play].
     * The exact search result is warmed because video tracks now play their
     * own audio by default; catalogue matching is only requested manually.
     */
    private fun prefetchTopResult(rows: List<SearchResult>) {
        if (isOfflineNow()) return
        val song = rows.firstNotNullOfOrNull {
            when (it) {
                is SearchResult.TopTrack -> it.song
                is SearchResult.Track -> it.song
                is SearchResult.Browse -> null
            }
        } ?: return
        viewModelScope.launch {
            runCatching {
                val audio = song
                // A source-backed row resolves through its own source already
                // and never takes the YouTube path — warming either half of
                // this for one would be work nothing asks for.
                if (SourceRegistry.parseTrackKey(audio.videoId) != null) return@runCatching
                // JioSaavn first, on the same reasoning as the queue's
                // read-ahead: it is the copy that will actually be played if it
                // has the track, so warming YouTube's URL instead warms the one
                // that loses. Pinned through [StreamChoice] so playback opens
                // this very stream rather than racing for it again — see
                // [SourceResolver.prefetchSubstitute], which requires it.
                val warmed = SourceResolver.prefetchSubstitute(
                    TrackMatcher.Target(
                        title = audio.title,
                        artist = audio.artist,
                        durationSec = TrackMatcher.secondsOf(audio.durationText),
                        album = audio.albumName,
                        isExplicit = audio.isExplicit,
                        isVideo = audio.isVideo,
                    ),
                )
                if (warmed != null) {
                    StreamChoice.remember(audio.videoId, warmed, substituted = true)
                    return@runCatching
                }
                // Disabled, or hasn't got it: the tap path falls back to
                // YouTube, so that is what is worth having ready.
                StreamResolver.resolve(audio.videoId)
            }
        }
    }

    companion object {
        private const val ADDON_SEARCH_TIMEOUT_MS = 12_000L
        private const val ADDON_SEARCH_LIMIT = 20

        /** How many Spotify tracks are looked up on YouTube Music at once. */
        private const val SPOTIFY_MATCH_PARALLELISM = 2

        /**
         * How long a keystroke waits before the typeahead is asked about it.
         *
         * Not the search's timer — searches aren't on a timer any more. This
         * one only stops a fast typist spending a round trip per letter, so it
         * wants to be as short as it can be while still collapsing a burst:
         * long enough that "cold" isn't four lookups, short enough that the
         * list is up by the time the thumb has left the key.
         */
        const val SUGGEST_DEBOUNCE_MS = 180L

        /**
         * Debounce for the parallel media-search pipeline. Slightly longer than
         * text suggestions so it doesn't fire on every single keystroke — a
         * full search is heavier than a suggestion request, and the UI only
         * needs a few results to fill the dropdown.
         */
        const val TYPEAHEAD_MEDIA_DEBOUNCE_MS = 350L

        /**
         * Maximum number of live media results shown in the typeahead dropdown.
         * Enough to give variety without making the list unscrollable.
         */
        const val TYPEAHEAD_MAX_RESULTS = 15

        const val SEARCH_CACHE_ENTRIES = 100
        const val SEARCH_CACHE_TRIMMED = 8

        /**
         * How long any one source gets to answer a search.
         *
         * Short on purpose: these run alongside the YouTube search, and their
         * only job is to be *there* when it lands. A home server reached over
         * a VPN that takes eight seconds has effectively not answered, and
         * holding the whole result list for it would make search feel worse
         * for the sake of results the user can still get by searching again.
         */
        const val SOURCE_SEARCH_TIMEOUT_MS = 4000L

        /** Enough to be worth scrolling, short enough not to bury YouTube's own rows. */
        const val SOURCE_SEARCH_LIMIT = 12

        /**
         * What a page with an empty listing says.
         *
         * Named because it is a state one can be got *out* of, not just a
         * message: an own playlist with nothing in it lands here, and adding the
         * first track to it has to be able to tell "this page is empty" apart
         * from "this page failed to load" — see [appendToOpenPlaylist].
         */

        /**
         * What a downloaded playlist's page says once the files under it are
         * gone.
         *
         * A record here outlives the folder it names — the user is expected to
         * manage Downloads with a file manager — so this is a state its page has
         * to be able to reach, not an error. Named because three places say it:
         * the page, its refresh, and the long-press menu that queues it without
         * opening it.
         */

        fun browseTypeOf(browseId: String, fallback: BrowseType = BrowseType.OTHER): BrowseType = when {
            browseId.startsWith(Downloads.PLAYLIST_PREFIX) -> BrowseType.PLAYLIST
            browseId.startsWith(Downloads.ALBUM_PREFIX) -> BrowseType.ALBUM
            browseId.startsWith("UC") -> BrowseType.ARTIST
            browseId.startsWith("MPREb") || browseId.startsWith("VLOLAK") || browseId.startsWith("OLAK") -> BrowseType.ALBUM
            browseId.startsWith("VL") || browseId.startsWith("PL") || browseId.startsWith("RD") || browseId.startsWith("VLRD") -> BrowseType.PLAYLIST
            else -> fallback
        }
    }

    /**
     * A remote file library behind a `local:` page: how to list it and what
     * an empty listing says. One entry per library keeps the detail loader,
     * the refresher and the queue collector from each repeating the switch —
     * a third library adds one line here and nothing anywhere else.
     */
    private data class RemoteLibrary(
        val emptyRes: Int,
        val songs: suspend () -> List<Song>,
    )

    private fun remoteLibrary(browseId: String): RemoteLibrary? = when (browseId) {
        com.music.bitchord.data.webdav.WebDavConfig.BROWSE_ID ->
            RemoteLibrary(
                R.string.webdav_empty,
                com.music.bitchord.data.webdav.WebDavRepository::getSongs,
            )
        com.music.bitchord.data.smb.SmbConfig.BROWSE_ID ->
            RemoteLibrary(
                R.string.smb_empty,
                com.music.bitchord.data.smb.SmbRepository::getSongs,
            )
        else -> null
    }

    private suspend fun remoteSongsState(remote: RemoteLibrary): UiState<List<Song>> =
        com.music.bitchord.data.remote.RemoteListing.state(runCatching { remote.songs() }, text(remote.emptyRes))

    /**
     * Re-reads an open remote-library page after its server settings change.
     * A no-op when the page isn't open — the next visit lists fresh anyway.
     */
    private fun reloadRemoteDetail(browseId: String) {
        if (_detailStack.value.any { page -> page.browseId == browseId }) {
            reloadLocalDetail(browseId)
        }
    }

    fun openDetail(
        browseId: String,
        title: String,
        subtitle: String = "",
        thumbnailUrl: String? = null,
        type: BrowseType = BrowseType.OTHER,
    ) {
        // A fast double tap used to push two identical loading pages and launch
        // two identical browse requests. Besides wasting the connection, both
        // completions then raced to update every matching browse id in the
        // stack. The page is pushed synchronously, so this closes that window
        // without suppressing a deliberate revisit after the first page loads.
        if (_detailStack.value.lastOrNull()?.let {
                it.browseId == browseId && it.songs is UiState.Loading
            } == true
        ) return
        if (browseId.startsWith(SPOTIFY_PAGE_PREFIX)) {
            openSpotifyPage(browseId, title, subtitle, thumbnailUrl)
            return
        }
        val resolved = browseTypeOf(browseId, type)
        val preseeded = preseededSongs[browseId] ?: preseededSongs[browseId.removePrefix("VL")]
        val hasPreseeded = !preseeded.isNullOrEmpty()
        _detailStack.value += DetailPage(
            browseId = browseId,
            title = title,
            subtitle = subtitle,
            thumbnailUrl = thumbnailUrl,
            songs = if (hasPreseeded) UiState.Success(preseeded) else UiState.Loading,
            type = resolved,
        )
        viewModelScope.launch {
            var sections = emptyList<HomeShelf>()
            // Callers that open an artist from a track — the player, the
            // long-press menu — only have that track's cover art and its full
            // credit ("A, B & C") to hand, so the page swaps in the artist's
            // own picture and name once they arrive.
            var artwork: String? = null
            var name: String? = null
            /**
             * The credit line, when the page had to supply its own.
             *
             * Only a link tapped outside the app arrives with neither — see
             * [com.music.bitchord.playback.MusicLink]. Every other caller was
             * looking at a card that already said this.
             */
            var credit: String? = null
            /** Set when the track list carries on past its first response. */
            var more: String? = null
            /** Tracks YouTube offers to round the playlist out — see [DetailPage.suggestedSongs]. */
            var suggested: List<Song> = emptyList()
            /** Whether this release is already saved — see [DetailPage.library]. */
            var library: LibraryState? = null
            /** YouTube's own "About" blurb — see [DetailPage.description]. */
            var description: String? = null
            /** Artist header stats — see [DetailPage.subscriberCountText]. */
            var subscriberCountText: String? = null
            var monthlyListenerCount: String? = null
            /** Whether this artist is subscribed to — see [DetailPage.subscription]. */
            var subscription: SubscriptionState? = null
            val isOffline = AppSettings.offlineMode.value || !NetworkMonitor.online.value
            val localPlaylist = com.music.bitchord.data.spotify.LocalPlaylistStore.getPlaylist(browseId)
            val remote = remoteLibrary(browseId)
            val downloadedRecordId = Downloads.recordIdOf(browseId)
            // A release downloaded whole and opened by its YouTube id — the
            // Playlists shelf, a search hit — used to wait on the network for
            // tracks already on the device, and showed an error with no
            // connection at all. Its downloaded copy goes up first; when
            // offline it resolves immediately without touching the network, and
            // when online the online listing replaces it if and when it arrives.
            val onDevice = if (localPlaylist == null && remote == null && downloadedRecordId == null && !browseId.startsWith("local:")) {
                downloadedCopyOf(browseId)
            } else {
                emptyList()
            }
            if (onDevice.isNotEmpty()) {
                _detailStack.value = _detailStack.value.map {
                    if (it.browseId == browseId && it.songs is UiState.Loading) it.copy(songs = UiState.Success(onDevice)) else it
                }
            }
            val eligibility = resolveOfflineDetailEligibility(
                browseId = browseId,
                isOffline = isOffline,
                hasLocalPlaylist = localPlaylist != null,
                hasDownloadedRecord = downloadedRecordId != null,
                hasDownloadedCopy = onDevice.isNotEmpty(),
            )
            val state = when {
                eligibility == OfflineDetailSource.LOCAL_PLAYLIST && localPlaylist != null -> {
                    name = localPlaylist.title
                    credit = getApplication<Application>().getString(R.string.local_playlist_subtitle, localPlaylist.songs.size)
                    artwork = localPlaylist.songs.firstOrNull { !it.thumbnailUrl.isNullOrBlank() }?.thumbnailUrl
                    if (localPlaylist.songs.isEmpty()) UiState.Error(text(R.string.spotify_import_empty_playlist))
                    else UiState.Success(localPlaylist.songs)
                }
                remote != null -> remoteSongsState(remote)
                eligibility == OfflineDetailSource.DOWNLOADED_RECORD -> {
                    val saved = downloadedCollectionFor(browseId)
                    if (title.isBlank()) name = saved?.title
                    if (subtitle.isBlank()) credit = saved?.subtitle?.ifBlank { null }
                    if (thumbnailUrl == null) artwork = saved?.thumbnailUrl
                    val songs = downloadedPlaylist(browseId)
                    if (songs.isEmpty()) UiState.Error(text(R.string.downloaded_playlist_empty))
                    else UiState.Success(songs)
                }
                eligibility == OfflineDetailSource.ON_DEVICE_HUB -> {
                    if (title.isBlank()) {
                        name = text(R.string.on_device_music)
                    }
                    val entries = loadOnDeviceEntries(getApplication<Application>())
                    UiState.Success(entries.map { it.song })
                }
                eligibility == OfflineDetailSource.CACHE_FOLDER -> cachedSongsState()
                eligibility == OfflineDetailSource.DOWNLOADED_COPY -> {
                    val saved = downloadedCollectionFor(browseId)
                    if (title.isBlank()) name = saved?.title
                    if (subtitle.isBlank()) credit = saved?.subtitle?.ifBlank { null }
                    if (thumbnailUrl == null) {
                        artwork = saved?.thumbnailUrl ?: onDevice.firstNotNullOfOrNull { it.thumbnailUrl }
                    }
                    UiState.Success(onDevice)
                }
                isOffline -> {
                    if (hasPreseeded) {
                        UiState.Success(preseeded)
                    } else {
                        UiState.Error(
                            text(
                                if (AppSettings.offlineMode.value) R.string.offline_mode_active_error
                                else R.string.offline_detail_unavailable,
                            ),
                        )
                    }
                }
                resolved == BrowseType.ARTIST -> {
                    YtMusicRepository.artistPage(browseId).fold(
                        onSuccess = { page ->
                            sections = page.sections
                            artwork = page.thumbnailUrl
                            name = page.name
                            description = page.description
                            subscriberCountText = page.subscriberCountText
                            monthlyListenerCount = page.monthlyListenerCount
                            subscription = page.subscription
                            if (page.songs.isEmpty()) {
                                UiState.Error(text(R.string.no_tracks_here))
                            } else {
                                UiState.Success(page.songs.withArtwork(thumbnailUrl ?: artwork))
                            }
                        },
                        onFailure = { UiState.Error(it.friendly()) },
                    )
                }
                else -> {
                    YtMusicRepository.browseSongs(browseId).fold(
                        onSuccess = { page ->
                            // Free here — the page that returned these rows is
                            // the one thing that states who made the playlist,
                            // so its own menu never has to go and ask. Recorded
                            // even when the listing came back empty.
                            page.owned?.let { setPlaylistOwned(browseId, it) }
                            if (resolved == BrowseType.PLAYLIST || page.owned == true) {
                                PlaylistMembershipCache.addAllIds(browseId, page.songs.map { it.videoId })
                            }
                            // Only for the caller that had nothing: a card's own
                            // title is what the user just tapped, and must not
                            // be swapped for the header's wording underneath them.
                            page.header?.let { header ->
                                if (title.isBlank()) name = header.title
                                // Album cards often only carry the artist, while
                                // the page header also carries the release year.
                                // Prefer that richer line so the year appears
                                // directly below the artist on the album page.
                                if (resolved == BrowseType.ALBUM && header.subtitle.isNotBlank()) {
                                    credit = header.subtitle
                                } else if (subtitle.isBlank()) {
                                    credit = header.subtitle
                                }
                                if (thumbnailUrl == null) artwork = header.thumbnailUrl
                            }
                            description = page.description
                            val cleanPlaylistId = browseId.removePrefix("VL")
                            val pendingAdded = pendingPlaylistAdditions[cleanPlaylistId].orEmpty()
                            val mergedSongs = if (pendingAdded.isEmpty()) {
                                page.songs
                            } else {
                                val remoteIds = page.songs.mapTo(HashSet()) { it.videoId }
                                val stillUnindexed = pendingAdded.filterNot { it.videoId in remoteIds }
                                if (stillUnindexed.isEmpty()) {
                                    pendingPlaylistAdditions.remove(cleanPlaylistId)
                                    page.songs
                                } else {
                                    page.songs + stillUnindexed
                                }
                            }
                            if (mergedSongs.isEmpty()) {
                                val isRadioMix = browseId.startsWith("RD") || browseId.startsWith("VLRD")
                                val cleanId = browseId.removePrefix("VL")
                                val radioVid = cleanId.removePrefix("RDAMVM").takeIf { cleanId.startsWith("RDAMVM") && it.length == 11 && !it.startsWith("RD") }
                                val fallbackSongs = if (isRadioMix && radioVid != null) {
                                    YtMusicRepository.radio(radioVid).getOrNull().orEmpty()
                                } else emptyList()

                                if (fallbackSongs.isNotEmpty()) {
                                    UiState.Success(fallbackSongs.withArtwork(thumbnailUrl ?: artwork))
                                } else if (hasPreseeded) {
                                    UiState.Success(preseeded)
                                } else {
                                    UiState.Error(text(R.string.no_tracks_here))
                                }
                            } else {
                                preseededSongs.remove(browseId)
                                preseededSongs.remove(browseId.removePrefix("VL"))
                                more = page.continuation
                                suggested = page.suggested.withArtwork(thumbnailUrl ?: artwork)
                                library = page.library
                                UiState.Success(mergedSongs.withArtwork(thumbnailUrl ?: artwork))
                            }
                        },
                        onFailure = {
                            val isRadioMix = browseId.startsWith("RD") || browseId.startsWith("VLRD")
                            val cleanId = browseId.removePrefix("VL")
                            val radioVid = cleanId.removePrefix("RDAMVM").takeIf { cleanId.startsWith("RDAMVM") && it.length == 11 && !it.startsWith("RD") }
                            val fallbackSongs = if (isRadioMix && radioVid != null) {
                                YtMusicRepository.radio(radioVid).getOrNull().orEmpty()
                            } else emptyList()

                            if (fallbackSongs.isNotEmpty()) {
                                UiState.Success(fallbackSongs.withArtwork(thumbnailUrl ?: artwork))
                            } else if (hasPreseeded) {
                                UiState.Success(preseeded)
                            } else {
                                UiState.Error(it.friendly())
                            }
                        },
                    )
                }
            }
            // Update by id — the user may have pushed another page meanwhile.
            // A page showing its downloaded copy takes only a real listing: a
            // failed or empty fetch leaves the downloaded tracks up.
            _detailStack.value = _detailStack.value.map {
                if (it.browseId == browseId &&
                    (it.songs is UiState.Loading || (hasPreseeded && state is UiState.Success) || (onDevice.isNotEmpty() && state is UiState.Success))
                ) {
                    it.copy(
                        songs = state,
                        sections = sections,
                        thumbnailUrl = artwork ?: it.thumbnailUrl,
                        title = name ?: it.title,
                        subtitle = credit ?: it.subtitle,
                        suggestedSongs = suggested,
                        library = library,
                        description = description,
                        subscriberCountText = subscriberCountText,
                        monthlyListenerCount = monthlyListenerCount,
                        subscription = subscription,
                    )
                } else {
                    it
                }
            }
            // Only once the first page is on screen: [fillIn] appends to it,
            // and has nothing to append to before this.
            more?.let { fillIn(browseId, it, thumbnailUrl ?: artwork) }
        }
    }

    /**
     * A Spotify playlist opened as an ordinary playlist page.
     *
     * Spotify's rows go up as soon as they are read, each marked as still
     * waiting on its YouTube Music version (see [isMatchPending]); the matches
     * then arrive in order and swap the rows in place, so the page is usable
     * before the last song has been found.
     */
    /** Opens an [OnDeviceAlbumEntry] cleanly in detail view without issuing any network call. */
    fun openLocalAlbum(album: OnDeviceAlbumEntry) {
        if (album.asked) {
            val collectionId = album.key.removePrefix("asked:")
            openDetail(
                browseId = "${com.music.bitchord.download.Downloads.ALBUM_PREFIX}$collectionId",
                title = album.title,
                subtitle = album.artist,
                thumbnailUrl = album.thumbnailUrl,
                type = BrowseType.ALBUM,
            )
            return
        }
        val browseId = "${com.music.bitchord.download.Downloads.ALBUM_PREFIX}${album.key}"
        if (_detailStack.value.lastOrNull()?.browseId == browseId) return
        _detailStack.value += DetailPage(
            browseId = browseId,
            title = album.title,
            subtitle = album.artist,
            thumbnailUrl = album.thumbnailUrl ?: album.songs.firstNotNullOfOrNull { it.thumbnailUrl },
            songs = if (album.songs.isEmpty()) {
                UiState.Error(text(R.string.no_on_device_music))
            } else {
                UiState.Success(album.songs)
            },
            type = BrowseType.ALBUM,
        )
    }

    private fun openSpotifyPage(browseId: String, title: String, subtitle: String, thumbnailUrl: String?) {
        _detailStack.value += DetailPage(
            browseId = browseId,
            title = title,
            subtitle = subtitle,
            thumbnailUrl = thumbnailUrl,
            songs = UiState.Loading,
            type = BrowseType.PLAYLIST,
        )
        viewModelScope.launch {
            val playlistId = browseId.removePrefix(SPOTIFY_PAGE_PREFIX)
            fun open() = _detailStack.value.any { it.browseId == browseId }
            fun setSongs(songs: UiState<List<Song>>) {
                _detailStack.value = _detailStack.value.map {
                    if (it.browseId == browseId) it.copy(songs = songs) else it
                }
            }
            // The list only had a thumbnail; the full-size cover replaces it
            // once this page has asked for it.
            launch {
                val cover = runCatching { SpotifyLibrary.cover(playlistId) }.getOrNull() ?: return@launch
                _detailStack.value = _detailStack.value.map {
                    if (it.browseId == browseId) it.copy(thumbnailUrl = cover) else it
                }
            }
            val tracks = runCatching {
                SpotifyLibrary.tracks(playlistId) { soFar ->
                    setSongs(UiState.Success(soFar.map { it.asPendingSong() }))
                }
            }.getOrElse {
                setSongs(UiState.Error(it.message ?: text(R.string.failed)))
                return@launch
            }
            if (tracks.isEmpty()) {
                setSongs(UiState.Error(text(R.string.spotify_empty_tracks)))
                return@launch
            }
            val gate = Semaphore(SPOTIFY_MATCH_PARALLELISM)
            val consecutiveRateLimits = AtomicInteger(0)
            val abortMatching = AtomicBoolean(false)
            coroutineScope {
                tracks.forEachIndexed { index, track ->
                    launch {
                        gate.withPermit {
                            if (!open() || abortMatching.get()) return@withPermit
                            if (index > 0) {
                                delay(Random.nextLong(150L, 350L))
                            }
                            var result = runCatching { SpotifyImporter.matchTrackResult(track) }.getOrElse { Result.failure(it) }
                            val firstErr = result.exceptionOrNull()
                            if (firstErr != null && Innertube.isRateLimitedError(firstErr)) {
                                if (consecutiveRateLimits.incrementAndGet() >= 3) {
                                    abortMatching.set(true)
                                } else {
                                    delay(Random.nextLong(2_000L, 4_000L))
                                    result = runCatching { SpotifyImporter.matchTrackResult(track) }.getOrElse { Result.failure(it) }
                                    val retryErr = result.exceptionOrNull()
                                    if (retryErr != null && Innertube.isRateLimitedError(retryErr)) {
                                        if (consecutiveRateLimits.incrementAndGet() >= 3) abortMatching.set(true)
                                    } else if (result.isSuccess) {
                                        consecutiveRateLimits.set(0)
                                    }
                                }
                            } else if (result.isSuccess) {
                                consecutiveRateLimits.set(0)
                            }
                            val match = result.getOrNull()
                            val found = match?.copy(thumbnailUrl = match.thumbnailUrl ?: track.imageUrl)
                                ?: track.asPendingSong().let {
                                    it.copy(videoId = SPOTIFY_MISSING_PREFIX + track.id)
                                }
                            _detailStack.value = _detailStack.value.map { page ->
                                val list = (page.songs as? UiState.Success<List<Song>>)?.data
                                if (page.browseId == browseId && list != null && index < list.size) {
                                    page.copy(songs = UiState.Success(list.toMutableList().also { it[index] = found }))
                                } else page
                            }
                        }
                    }
                }
            }
        }
    }

    private fun SpotifyTrack.asPendingSong() = Song(
        videoId = SPOTIFY_PENDING_PREFIX + id,
        title = title,
        artist = artist,
        thumbnailUrl = imageUrl,
        durationText = durationMs.takeIf { it > 0 }?.let { ms ->
            "%d:%02d".format(ms / 60000, ms / 1000 % 60)
        },
        albumName = album,
    )

    private suspend fun loadOnDeviceEntries(context: android.content.Context): List<OnDeviceSongEntry> {
        val downloadedSongs = runCatching { Downloads.getDownloadedSongs(context) }.getOrDefault(emptyList())
        val hasLocalAccess = AppSettings.hasAnyLocalFolderAccess(
            LocalMediaRepository.hasStoragePermission(context),
        )
        val localSongs = if (hasLocalAccess) {
            runCatching { LocalMediaRepository.getLocalMusic(context) }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        return mergeOnDeviceSongs(downloadedSongs, localSongs).also {
            _onDeviceEntries.value = it
            onDeviceEntriesLoaded = true
        }
    }

    private fun isOnDeviceHubRoute(browseId: String): Boolean =
        browseId == ON_DEVICE_BROWSE_ID || browseId == "local:all" || browseId == "local:downloads"

    fun reloadLocalDetail(browseId: String) {
        if (isOnDeviceHubRoute(browseId)) localMusicDetailJob?.cancel()
        val job = viewModelScope.launch {
            val context = getApplication<Application>()
            val localPlaylist = com.music.bitchord.data.spotify.LocalPlaylistStore.getPlaylist(browseId)
            val remote = remoteLibrary(browseId)
            val state: UiState<List<Song>> = when {
                localPlaylist != null -> {
                    if (localPlaylist.songs.isEmpty()) UiState.Error(text(R.string.spotify_import_empty_playlist))
                    else UiState.Success(localPlaylist.songs)
                }
                remote != null -> remoteSongsState(remote)
                Downloads.recordIdOf(browseId) != null -> {
                    val songs = downloadedPlaylist(browseId)
                    if (songs.isEmpty()) UiState.Error(text(R.string.downloaded_playlist_empty))
                    else UiState.Success(songs)
                }
                isOnDeviceHubRoute(browseId) -> {
                    UiState.Success(loadOnDeviceEntries(context).map { it.song })
                }
                browseId == CACHE_FOLDER_BROWSE_ID -> cachedSongsState()
                else -> return@launch
            }
            _detailStack.value = _detailStack.value.map {
                if (it.browseId == browseId) {
                    it.copy(songs = state)
                } else it
            }
        }
        if (isOnDeviceHubRoute(browseId)) localMusicDetailJob = job
    }

    /**
     * The tracks of the downloaded playlist [browseId] names that are still on
     * disk, in the order the playlist had.
     *
     * The download record already names those files, so opening this page must
     * not scan every unrelated download first. [Downloads.getCollectionSongs]
     * verifies only this collection and still collapses aliases that point to
     * the same saved file.
     *
     * Empty is the honest answer for a record whose files have all been deleted
     * from under it, and callers turn that into an empty-state message rather than
     * into a blank page.
     */
    private suspend fun downloadedPlaylist(browseId: String): List<Song> {
        val id = Downloads.recordIdOf(browseId) ?: return emptyList()
        return Downloads.getCollectionSongs(getApplication(), id)
    }

    /**
     * The downloaded copy of the release YouTube calls [browseId], if there
     * is one. A playlist is filed under whichever id it was downloaded from,
     * which may or may not carry the `VL` its page id does.
     */
    private suspend fun downloadedCopyOf(browseId: String): List<Song> {
        val bare = browseId.removePrefix("VL")
        val id = Downloads.collections.value.keys.firstOrNull { it.removePrefix("VL") == bare } ?: return emptyList()
        return Downloads.getCollectionSongs(getApplication(), id)
    }

    private fun downloadedCollectionFor(browseId: String): com.music.bitchord.download.SavedCollection? {
        val stripped = Downloads.recordIdOf(browseId) ?: browseId
        val bare = stripped.removePrefix("VL")
        return Downloads.collections.value.entries
            .firstOrNull { it.key == stripped || it.key == browseId || it.key.removePrefix("VL") == bare }
            ?.value
    }

    /**
     * The Cached songs folder: the YouTube and JioSaavn tracks the song cache
     * is holding, most recently played first. See [AudioCache.cachedSongs].
     */
    private suspend fun cachedSongsState(): UiState<List<Song>> {
        val songs = AudioCache.cachedSongs().map { it.song }
        return if (songs.isEmpty()) UiState.Error(text(R.string.cached_songs_empty)) else UiState.Success(songs)
    }

    /**
     * Follows a detail page's continuations in the background, appending each
     * page to what is already being read.
     *
     * A playlist of a few hundred tracks is several round trips, and taking
     * them before showing anything meant a spinner for all of them. Growing
     * the list underneath the reader is also what makes it safe to keep
     * following continuations however deep the playlist runs — nobody is
     * waiting on the last one — so a playlist past YouTube's ~1000-track,
     * ten-page shelf still loads to the end instead of stopping there.
     *
     * Stops the moment the page leaves the stack: there is no one to append
     * for. A page that adds nothing new (below) is the other exit, for a feed
     * that loops back on itself instead of running dry.
     */
    private fun fillIn(browseId: String, token: String, artworkFallback: String?) {
        viewModelScope.launch {
            // Publish and draw the first response before spending the shared
            // connection on page two. On a long playlist the continuation can
            // otherwise start in the same main-loop turn as the state update,
            // making a ready first screen feel as if it were still loading.
            delay(150)
            var next: String? = token
            while (next != null) {
                val fetched = YtMusicRepository.moreSongs(next).getOrNull() ?: return@launch
                val stack = _detailStack.value
                val index = stack.indexOfFirst { it.browseId == browseId }
                if (index < 0) return@launch
                val current = stack[index]
                val existing = (current.songs as? UiState.Success)?.data ?: return@launch
                val known = existing.mapTo(HashSet()) { it.videoId }
                val knownEntries = existing.mapTo(HashSet()) { it.videoId to it.setVideoId }
                val added = fetched.songs
                    .filter { song ->
                        val newSong = known.add(song.videoId)
                        if (current.type == BrowseType.PLAYLIST) knownEntries.add(song.videoId to song.setVideoId) else newSong
                    }
                    .withArtwork(artworkFallback)
                // Suggestions can arrive on a later page than the real
                // tracks, once the playlist's own continuation runs dry —
                // see parsePlaylistShelf — so they're tracked separately
                // rather than folded into [known].
                val knownSuggested = current.suggestedSongs.mapTo(HashSet()) { it.videoId }
                val addedSuggested = fetched.suggested
                    .filter { it.videoId !in known && knownSuggested.add(it.videoId) }
                    .withArtwork(artworkFallback)
                // A page with nothing new on it means the feed has looped back
                // rather than run dry with a token still attached.
                if (added.isEmpty() && addedSuggested.isEmpty()) return@launch
                _detailStack.value = stack.toMutableList().also {
                    it[index] = current.copy(
                        songs = UiState.Success(existing + added),
                        suggestedSongs = current.suggestedSongs + addedSuggested,
                    )
                }
                next = fetched.continuation
            }
        }
    }

    /**
     * An album's track listing doesn't repeat the cover on every row — the
     * page carries it once — so rows arrive with no artwork and stay blank
     * through to the queue and the notification. Fall back to the page's.
     */
    private fun List<Song>.withArtwork(fallback: String?): List<Song> {
        if (fallback == null) return this
        return map { if (it.thumbnailUrl == null) it.copy(thumbnailUrl = fallback) else it }
    }

    /**
     * Home and Explore cards don't say what they point at, and an artist
     * fetched as an album only yields the five songs on its landing page.
     * YouTube's browse ids are prefixed by kind, so use that.
     *
     * Public because the long-press menus ask the same question of a card
     * before offering to queue what is behind it — an artist is not a running
     * order, so it gets no queue actions.
     */
    fun browseTypeOf(browseId: String, fallback: BrowseType = BrowseType.OTHER): BrowseType =
        Companion.browseTypeOf(browseId, fallback)

    /**
     * Every track behind an album or playlist, handed to [onResult] once it is
     * all in.
     *
     * What a long-press on a card is acting on. A card has nothing but a browse
     * id — its page was never opened, so there is no track list anywhere to
     * read — and "add this album to the queue" means the whole album, so this
     * follows continuations to the end rather than taking the first page.
     *
     * Runs in [viewModelScope], not the caller's: the sheet the tap came from
     * closes immediately, and a three-hundred-track playlist must not be
     * abandoned halfway because of it.
     */
    fun collectSongs(
        browseId: String,
        artworkFallback: String? = null,
        onResult: (Result<List<Song>>) -> Unit,
    ) {
        viewModelScope.launch {
            val context = getApplication<Application>()
            val isOffline = AppSettings.offlineMode.value || !NetworkMonitor.online.value
            val localPlaylist = com.music.bitchord.data.spotify.LocalPlaylistStore.getPlaylist(browseId)
            val remote = remoteLibrary(browseId)
            val result = when {
                localPlaylist != null -> runCatching {
                    localPlaylist.songs.ifEmpty { error(text(R.string.spotify_import_empty_playlist)) }
                }
                remote != null -> runCatching {
                    remote.songs().ifEmpty { error(text(remote.emptyRes)) }
                }
                Downloads.recordIdOf(browseId) != null -> runCatching {
                    downloadedPlaylist(browseId).ifEmpty {
                        error(text(R.string.downloaded_playlist_empty))
                    }
                }
                browseId == ON_DEVICE_BROWSE_ID -> runCatching {
                    loadOnDeviceEntries(context).map { it.song }
                        .ifEmpty { error(text(R.string.no_on_device_music)) }
                }
                browseId == "local:downloads" -> runCatching {
                    Downloads.getDownloadedSongs(context)
                        .ifEmpty { error(text(R.string.no_downloaded_tracks)) }
                }
                browseId == CACHE_FOLDER_BROWSE_ID -> runCatching {
                    AudioCache.cachedSongs().map { it.song }
                        .ifEmpty { error(text(R.string.cached_songs_empty)) }
                }
                browseId == "local:all" -> runCatching {
                    if (!AppSettings.hasAnyLocalFolderAccess(LocalMediaRepository.hasStoragePermission(context))) {
                        error(text(R.string.storage_required_read))
                    }
                    LocalMediaRepository.getLocalMusic(context)
                        .ifEmpty { error(text(R.string.no_local_audio_found)) }
                }
                isOffline -> runCatching {
                    downloadedCopyOf(browseId).ifEmpty {
                        error(
                            text(
                                if (AppSettings.offlineMode.value) R.string.offline_mode_active_error
                                else R.string.offline_detail_unavailable,
                            ),
                        )
                    }
                }
                else -> YtMusicRepository.allSongs(browseId)
            }
            onResult(result.map { it.withArtwork(artworkFallback) })
        }
    }

    /** Pops one page; returns false when there was nothing to pop. */
    fun closeDetail(): Boolean {
        val stack = _detailStack.value
        if (stack.isEmpty()) return false
        _detailStack.value = stack.dropLast(1)
        return true
    }

    /**
     * Loads the channel list, unless it is already in hand.
     *
     * @param force refetch even if it is — after a switch, since the list
     *   itself reports which channel is active.
     */
    fun loadChannels(force: Boolean = false) {
        if (!_signedIn.value) return
        if (_channelsLoading.value) return
        if (!force && _channels.value.isNotEmpty()) return
        viewModelScope.launch {
            _channelsLoading.value = true
            YtMusicRepository.accountChannels()
                .onSuccess {
                    _channels.value = it
                    persistDetectedProfiles(it)
                }
            _channelsLoading.value = false
        }
    }

    /**
     * Acts as [channel] from here on.
     *
     * Everything already on screen belongs to the channel being left — its
     * library, its hearts, its playlists — so the switch clears them and
     * refetches rather than letting the new identity's pages arrive one at a
     * time on top of the old one's.
     */
    fun selectChannel(channel: AccountChannel) {
        val accountId = _activeAccountId.value ?: return
        val profile = YouTubeProfile(
            profileId = profileId(channel.pageId, channel.dataSyncId, channel.name),
            name = channel.name, handle = channel.subtitle, avatar = channel.thumbnailUrl,
            pageId = channel.pageId, dataSyncId = channel.dataSyncId,
            isBrandAccount = channel.pageId != null,
        )
        selectProfile(accountId, profile.profileId, profile)
    }

    /**
     * A session lifted out of the in-app browser — a fresh sign-in, or the same
     * login now pointed at a different channel.
     *
     * One path for both because they differ in exactly one thing: whether the
     * cookie is new. What follows — adopt the identity the captured page
     * reported, remember it, and refetch everything that belongs to a listener
     * — is the same work either way.
     */
    fun onWebSession(
        session: CapturedSession,
        mode: WebSessionMode,
        onComplete: (Boolean) -> Unit = {},
    ) {
        if (!session.loggedIn) {
            onComplete(false)
            return
        }
        val oldAccountId = _activeAccountId.value
        val oldProfileId = _activeProfileId.value
        viewModelScope.launch {
            // Validate the exact cookie/profile pair before writing any of it.
            // The old implementation persisted first and unconditionally set
            // signedIn=true; a half-finished channel chooser therefore became
            // a durable broken "Personal" account.
            Innertube.cookie = session.cookie
            Innertube.adoptSessionScope(
                pageId = session.pageId,
                dataSyncId = session.dataSyncId,
                authUser = session.authUser,
                visitorData = session.visitorData,
                clientVersion = session.clientVersion,
                loggedIn = true,
            )
            Innertube.selectChannel(session.pageId, session.dataSyncId, session.authUser)

            val account = withTimeoutOrNull(20_000L) {
                var result = YtMusicRepository.account()
                if (result.isFailure) {
                    delay(750L)
                    result = YtMusicRepository.account()
                }
                result.getOrNull()
            }
            if (account == null) {
                restoreActiveSession(oldAccountId, oldProfileId)
                onComplete(false)
                return@launch
            }

            // A channel switch is another identity under the same Google
            // login, never a new Google account. For a fresh sign-in, matching
            // a non-empty email upgrades the existing entry instead of adding
            // a duplicate after cookies rotate.
            val accountId = when (mode) {
                WebSessionMode.SWITCH_CHANNEL -> oldAccountId
                WebSessionMode.SIGN_IN -> authStore.sessions.firstOrNull {
                    account.email.isNotBlank() && it.email.equals(account.email, ignoreCase = true)
                }?.accountId ?: sessionId(session.cookie, null)
            }
            if (accountId == null) {
                restoreActiveSession(oldAccountId, oldProfileId)
                onComplete(false)
                return@launch
            }
            val previous = authStore.sessions.firstOrNull { it.accountId == accountId }
            val selectedProfileId = profileId(session.pageId, session.dataSyncId, account.name)
            val profile = YouTubeProfile(
                profileId = selectedProfileId,
                name = account.name,
                handle = account.email,
                avatar = account.thumbnailUrl,
                pageId = session.pageId,
                dataSyncId = session.dataSyncId,
                authUser = session.authUser,
                isBrandAccount = session.pageId != null,
            )
            val hasRealIdentity = profile.pageId != null || profile.dataSyncId != null
            val profiles = previous?.profiles.orEmpty().filterNot { known ->
                known.profileId == profile.profileId ||
                    (hasRealIdentity && known.profileId.startsWith("profile:"))
            } + profile
            val stored = GoogleAccountSession(
                accountId = accountId,
                cookie = session.cookie,
                name = account.name,
                email = account.email,
                profiles = profiles,
                activeProfileId = profile.profileId,
            )

            val wasSignedIn = _signedIn.value
            if (wasSignedIn) cacheCurrentListener()
            pickerMembership.profileChanged()
            authStore.upsertSession(stored)
            authStore.cookie = session.cookie // legacy compatibility only
            _googleAccounts.value = authStore.sessions
            _activeAccountId.value = accountId
            _activeProfileId.value = profile.profileId
            _selectedChannelKey.value = profile.profileId
            _selectedChannelName.value = account.name
            _account.value = account
            _channels.value = emptyList()
            _signedIn.value = true

            // Every resolver verdict and personalised page belongs to the
            // identity that was active before validation succeeded.
            StreamResolver.onSessionChanged()
            if (wasSignedIn) clearListenerState()
            reloadForAccount()
            loadChannels(force = true)
            onComplete(true)
        }
    }

    /** Put request signing back exactly as it was after a rejected candidate. */
    private fun restoreActiveSession(accountId: String?, selectedProfileId: String?) {
        val account = authStore.sessions.firstOrNull { it.accountId == accountId }
        val profile = account?.profiles?.firstOrNull { it.profileId == selectedProfileId }
        Innertube.cookie = account?.cookie
        Innertube.selectChannel(profile?.pageId, profile?.dataSyncId, profile?.authUser)
    }

    /** Selects an identity without ever allowing a response to replace it. */
    fun selectProfile(accountId: String, selectedProfileId: String, supplied: YouTubeProfile? = null) {
        val source = _googleAccounts.value.firstOrNull { it.accountId == accountId } ?: return
        val profile = supplied ?: source.profiles.firstOrNull { it.profileId == selectedProfileId } ?: return
        if (accountId == _activeAccountId.value && profile.profileId == _activeProfileId.value) return
        val switchingAccount = accountId != _activeAccountId.value
        if (switchingAccount) {
            viewModelScope.launch { runCatching { com.music.bitchord.data.listentogether.ListenTogether.leaveParty() } }
        }
        cacheCurrentListener()
        val updated = source.copy(
            profiles = (source.profiles.filterNot { it.profileId == profile.profileId } + profile),
            activeProfileId = profile.profileId,
        )
        pickerMembership.profileChanged()
        authStore.upsertSession(updated)
        authStore.select(accountId, profile.profileId)
        _googleAccounts.value = authStore.sessions
        _activeAccountId.value = accountId
        _activeProfileId.value = profile.profileId
        authStore.cookie = updated.cookie
        Innertube.cookie = updated.cookie
        Innertube.selectChannel(profile.pageId, profile.dataSyncId, profile.authUser)
        _selectedChannelKey.value = profile.profileId
        _selectedChannelName.value = profile.name
        StreamResolver.onSessionChanged()
        clearListenerState(restoreCached = true)
        reloadForAccount()
    }

    /** Returns false at an edge, allowing the avatar to play its elastic cue. */
    fun stepProfile(forward: Boolean): Boolean {
        val target = adjacentProfile(_googleAccounts.value, _activeAccountId.value, _activeProfileId.value, forward)
            ?: return false
        selectProfile(target.first, target.second)
        return true
    }

    fun removeAccount(accountId: String) {
        val wasActive = accountId == _activeAccountId.value
        val fallback = authStore.removeAccount(accountId)
        forgetListenerCache(accountId)
        _googleAccounts.value = authStore.sessions
        if (wasActive && fallback != null) {
            viewModelScope.launch { runCatching { com.music.bitchord.data.listentogether.ListenTogether.leaveParty() } }
        }
        if (fallback == null) { signOut(); return }
        selectProfile(fallback.accountId, fallback.activeProfileId ?: fallback.profiles.firstOrNull()?.profileId ?: return)
    }

    private fun persistDetectedProfiles(channels: List<AccountChannel>) {
        val accountId = _activeAccountId.value ?: return
        val current = authStore.sessions.firstOrNull { it.accountId == accountId } ?: return
        val detected = channels.map { channel -> YouTubeProfile(
            profileId(channel.pageId, channel.dataSyncId, channel.name), channel.name, channel.subtitle,
            channel.thumbnailUrl, channel.pageId, channel.dataSyncId,
            isBrandAccount = channel.pageId != null,
        ) }
        // A profile captured before its channel existed carries a provisional,
        // name-hash id (see profileId()) rather than the pageId/dataSyncId Google
        // reports here once the channel is live. Once Google actually reports a
        // channel, that placeholder is stale — it would have been listed here
        // too if it still lacked real ids — and it's dropped rather than kept
        // alongside the identity it was standing in for. An empty response
        // (channel not created yet, or a transient miss) must never drop it.
        val stalePlaceholder = if (detected.isEmpty()) emptySet() else current.profiles
            .filter { it.profileId.startsWith("profile:") }
            .map { it.profileId }
            .toSet()
        // Keep the captured active identity if Google's endpoint temporarily
        // omits it; an empty/partial response must never erase a selection.
        val profiles = (current.profiles.filter { known ->
            known.profileId !in stalePlaceholder && detected.none { it.profileId == known.profileId }
        } + detected)
        val selected = when {
            current.activeProfileId != null && current.activeProfileId !in stalePlaceholder -> current.activeProfileId
            current.activeProfileId in stalePlaceholder -> detected.singleOrNull()?.profileId
            else -> null
        } ?: profiles.firstOrNull()?.profileId
        authStore.upsertSession(current.copy(profiles = profiles, activeProfileId = selected), activate = false)
        _googleAccounts.value = authStore.sessions
    }

    /**
     * Drops everything on screen that belongs to the identity being left.
     *
     * The hearts, the playlists and the library are all answers to "who is
     * asking", so keeping them across a switch shows the new channel the old
     * one's music until each page happens to be refetched.
     */
    private fun cacheCurrentListener() {
        val key = listenerKey() ?: return
        listenerCache[key] = ListenerSnapshot(
            _account.value, _library.value, _history.value, _playlists.value, _playlistOwned.value,
        )
    }

    private fun listenerKey(): String? = _activeAccountId.value?.let { accountId ->
        _activeProfileId.value?.let { profileId -> listenerCacheKey(accountId, profileId) }
    }

    private fun forgetListenerCache(accountId: String) {
        listenerCache.keys -= listenerCacheKeysOf(listenerCache.keys, accountId)
    }

    private fun clearListenerState(restoreCached: Boolean = false) {
        _account.value = null
        likedSyncJob?.cancel()
        LikeState.clear()
        _playlistsLoading.value = false
        _playlists.value = emptyList()
        _playlistOwned.value = emptyMap()
        ownershipInFlight.clear()
        _songMenu.value = null
        _library.value = UiState.Loading
        _history.value = UiState.Loading
        radioMixesJob?.cancel()
        radioMixesJob = null
        radioMixesLoadedIdentity = null
        homeMoodFeedJob?.cancel()
        homeMoodFeedJob = null
        _selectedHomeMood.value = HomeMood.ALL
        _moodHomeFeed.value = null
        _radioMixes.value = UiState.Loading
        _fallbackMoodMixes.value = emptyList()
        if (restoreCached) listenerCache[listenerKey()]?.let { cached ->
            _account.value = cached.account
            _library.value = cached.library
            _history.value = cached.history
            _playlists.value = cached.playlists
            _playlistOwned.value = cached.owned
        }
    }

    /**
     * Everything that is "the signed-in listener's", refetched.
     *
     * The scope comes first, and inside one coroutine rather than beside them:
     * which channel the session acts as decides what "the library" and "the
     * history" even refer to, so loading them first and scoping second shows
     * the listener the wrong account's music and then silently disagrees with
     * itself.
     */
    private fun reloadForAccount() {
        AndroidAutomixStudio.profileChanged(authStore.queueMixProfile())
        viewModelScope.launch {
            Innertube.ensureSessionScope()
            loadHome()
            loadLibrary()
            loadAccount()
            loadPlaylists()
        }
    }

    fun signOut() {
        // In a multi-account install, sign out removes only the current Google
        // session and restores another one. A legacy single-account install
        // retains the familiar full sign-out behaviour.
        val current = _activeAccountId.value
        if (current != null && authStore.sessions.size > 1) {
            removeAccount(current)
            return
        }
        viewModelScope.launch { runCatching { com.music.bitchord.data.listentogether.ListenTogether.leaveParty() } }
        authStore.signOut()
        listenerCache.clear()
        AndroidAutomixStudio.profileChanged(null)
        Innertube.cookie = null
        // The mirror image: verdicts reached with a session in hand say nothing
        // about what an anonymous walk will be told, and the clients stood down
        // for refusing the session deserve a fresh hearing without it.
        StreamResolver.onSessionChanged()
        _signedIn.value = false
        _account.value = null
        Innertube.selectChannel(null, null)
        _channels.value = emptyList()
        _selectedChannelKey.value = null
        _selectedChannelName.value = null
        _googleAccounts.value = emptyList()
        pickerMembership.profileChanged()
        _activeAccountId.value = null
        _activeProfileId.value = null
        _library.value = UiState.Loading
        // Ratings and playlists belong to the account that just left; keeping
        // them would show the next signed-in user someone else's hearts.
        likedSyncJob?.cancel()
        LikeState.clear()
        _playlists.value = emptyList()
        _playlistOwned.value = emptyMap()
        ownershipInFlight.clear()
        _songMenu.value = null
        radioMixesJob?.cancel()
        radioMixesJob = null
        radioMixesLoadedIdentity = null
        homeMoodFeedJob?.cancel()
        homeMoodFeedJob = null
        _selectedHomeMood.value = HomeMood.ALL
        _moodHomeFeed.value = null
        _radioMixes.value = UiState.Loading
        _fallbackMoodMixes.value = emptyList()
        loadHome()
    }

    // ---- ChordPlay Melody (endless personal mix) ---------------------------

    /**
     * Unlocks as soon as any personal or catalog signal exists (no 16-favorite
     * lock wall). Brand-new accounts with zero signals still open Melody's
     * starter picker seamlessly.
     */
    @Suppress("UNCHECKED_CAST")
    val melodyStatus: StateFlow<MelodyStatus> =
        combine(
            listOf(
                _library,
                likeStatuses,
                _history,
                _librarySongs,
                _homeRaw,
                MelodyStore.starterMoods,
                MelodyStore.starterArtists,
                AppSettings.spotifySpdcToken,
            ),
        ) { values ->
            val library = values[0] as UiState<LibraryPage>
            val likes = values[1] as Map<String, LikeStatus>
            val history = values[2] as UiState<List<Song>>
            val librarySongs = values[3] as UiState<List<Song>>
            val rawHome = values[4] as List<HomeShelf>
            val starterMoods = values[5] as Set<MelodyMood>
            val starterArtists = values[6] as Set<String>
            val spotifyToken = values[7] as String

            val favTracks = likes.count { it.value == LikeStatus.LIKE }
            val shelves = (library as? UiState.Success)?.data?.shelves.orEmpty()
            val artists = shelves.firstOrNull { it.title.equals("Artists", true) }?.items?.size ?: 0
            val subs = shelves.firstOrNull { it.title.equals("Subscriptions", true) }?.items?.size ?: 0
            val favArtists = maxOf(artists, subs)
            val historyCount = (history as? UiState.Success)?.data?.size ?: 0
            val localCount = ((librarySongs as? UiState.Success)?.data?.size ?: 0) + Downloads.saved.value.size
            val hasHomePicks = rawHome.any { s ->
                s.items.any { !it.videoId.isNullOrBlank() }
            }
            val hasStarters = starterMoods.isNotEmpty() || starterArtists.isNotEmpty()

            MelodyStatus(
                unlocked = MelodyRules.isUnlocked(
                    favTrackCount = favTracks,
                    favArtistCount = favArtists,
                    historyCount = historyCount,
                    localTrackCount = localCount,
                    hasHomePicks = hasHomePicks,
                    hasStarterPicks = hasStarters,
                    spotifyConnected = spotifyToken.isNotBlank(),
                ),
                favTrackCount = favTracks,
                favArtistCount = favArtists,
                historyCount = historyCount,
                localTrackCount = localCount,
                hasStarterPicks = hasStarters,
            )
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.Eagerly, MelodyStatus(unlocked = false))

    private val _melodyQueue = MutableStateFlow<UiState<List<Song>>>(UiState.Success(emptyList()))
    val melodyQueue: StateFlow<UiState<List<Song>>> = _melodyQueue.asStateFlow()

    private val _melodyLoading = MutableStateFlow(false)
    val melodyLoading: StateFlow<Boolean> = _melodyLoading.asStateFlow()

    private val _melodySaved = MutableStateFlow(false)
    val melodySaved: StateFlow<Boolean> = _melodySaved.asStateFlow()

    private val _melodySaveNotice = MutableStateFlow<String?>(null)
    val melodySaveNotice: StateFlow<String?> = _melodySaveNotice.asStateFlow()
    fun consumeMelodySaveNotice() { _melodySaveNotice.value = null }

    private var melodyAutoRefreshing = false
    private var melodyRestore: Job? = null

    init {
        melodyRestore = viewModelScope.launch {
            val snapshot = withContext(Dispatchers.IO) {
                MelodyStore.readSnapshot()?.let { (songs, builtAt) ->
                    val age = System.currentTimeMillis() - builtAt
                    val visible = if (age < MelodyStore.MELODY_TTL_MS) {
                        songs.takeIf { it.isNotEmpty() }
                    } else {
                        null
                    }
                    visible to age
                }
            }
            val (restored, age) = snapshot ?: return@launch
            val applied = restored != null &&
                _melodyQueue.compareAndSet(UiState.Success(emptyList()), UiState.Success(restored))
            if (applied) maybeAutoRefreshMelody(snapshotAgeMs = age) else maybeAutoRefreshMelody()
        }
        viewModelScope.launch {
            while (true) {
                delay(MelodyStore.MELODY_AUTO_REFRESH_MS)
                if (AndroidPresence.isForeground) maybeAutoRefreshMelody()
            }
        }
    }

    private fun maybeAutoRefreshMelody(snapshotAgeMs: Long? = null) {
        if (melodyAutoRefreshing || _melodySaved.value) return
        if ((_melodyQueue.value as? UiState.Success)?.data.isNullOrEmpty()) return
        val age = snapshotAgeMs ?: withCatchingNull { MelodyStore.snapshotAgeMs() } ?: return
        if (age < MelodyStore.MELODY_AUTO_REFRESH_MS) return
        melodyAutoRefreshing = true
        viewModelScope.launch {
            runCatching { buildMelodyQueue() }.fold(
                onSuccess = {
                    if (it.isNotEmpty()) {
                        _melodyQueue.value = UiState.Success(it)
                        MelodyStore.saveSnapshot(it)
                    }
                },
                onFailure = { /* keep current mix; retry next hour */ },
            )
            melodyAutoRefreshing = false
        }
    }

    private inline fun <T> withCatchingNull(block: () -> T): T? = runCatching(block).getOrNull()

    fun applyMelodyConfig(
        mood: MelodyMood,
        discovery: Float,
        memory: Float,
        excludedGenres: Set<String>,
        similarLiked: Boolean = MelodyStore.tuner.value.similarLiked,
    ) {
        MelodyStore.setMood(mood)
        MelodyStore.setDiscovery(discovery)
        MelodyStore.setMemory(memory)
        MelodyStore.setExcludedGenres(excludedGenres)
        MelodyStore.setSimilarLiked(similarLiked)
        refreshMelody()
    }

    fun applyMelodyStarterPicks(moods: Set<MelodyMood>, artists: Set<String>) {
        MelodyStore.setStarterPicks(moods, artists)
        if (moods.size == 1) MelodyStore.setMood(moods.first())
        refreshMelody()
    }

    fun seedMelodyFromQuickPicks() {
        refreshMelody()
    }

    fun banFromMelody(videoId: String) = MelodyStore.ban(videoId)
    fun unbanFromMelody(videoId: String) = MelodyStore.unban(videoId)

    /** Skip training: quick skip (<30s or <40%) demotes; fuller listen forgives. */
    fun recordMelodySkip(videoId: String, playedMs: Long, durationMs: Long) {
        if (videoId.isBlank()) return
        val quickSkip = playedMs < 30_000 || (durationMs > 0 && playedMs < durationMs * 0.4)
        if (quickSkip) MelodyStore.recordSkip(videoId) else MelodyStore.recordFullListen(videoId)
    }

    private fun melodyGenreOf(artist: String): List<String> =
        runCatching { ArtistFacts.genresFor(artist) }.getOrDefault(emptyList())

    suspend fun buildMelodyQueue(limit: Int = MelodyEngine.INITIAL_TRACKS): List<Song> = coroutineScope {
        val lib = (_library.value as? UiState.Success)?.data
        val favorites = lib?.likedSongs.orEmpty() + lib?.librarySongs.orEmpty()
        val history = (_history.value as? UiState.Success)?.data
            ?: YtMusicRepository.history().getOrNull().orEmpty()
        val homeShelves = _homeRaw.value.ifEmpty { (_home.value as? UiState.Success)?.data.orEmpty() }
        val homePicks = homeShelves.flatMap { it.items }
            .filter { !it.videoId.isNullOrBlank() }
            .map { item ->
                Song(
                    videoId = item.videoId.orEmpty(),
                    title = item.title,
                    artist = item.subtitle.substringBefore(" • ").trim(),
                    thumbnailUrl = item.thumbnailUrl,
                )
            }
        val downloadedSongs = runCatching { Downloads.getDownloadedSongs(getApplication()) }.getOrDefault(emptyList())
        val localTracks = ((_librarySongs.value as? UiState.Success)?.data.orEmpty() + downloadedSongs)
            .filter { it.videoId.isNotBlank() }
            .distinctBy { it.videoId }
            .take(30)
        val exclude = (favorites.map { it.videoId } + history.map { it.videoId }).toSet()
        val quickPicksDeferred = async {
            (YtMusicRepository.quickPicks(exclude).getOrNull().orEmpty() + homePicks)
                .distinctBy { it.videoId }
        }
        val moodDeferred = async {
            val activeMood = MelodyStore.config.mood
            if (activeMood != MelodyMood.MELODY) {
                fetchMelodyMoodPool(activeMood)
            } else {
                val starters = MelodyStore.starterMoods.value.take(2)
                if (starters.isEmpty()) emptyList()
                else starters.flatMap { fetchMelodyMoodPool(it) }.distinctBy { it.videoId }
            }
        }
        val starterArtistsDeferred = async {
            val artists = MelodyStore.starterArtists.value.take(3)
            if (artists.isEmpty()) {
                emptyList()
            } else {
                artists.map { artist ->
                    async {
                        YtMusicRepository.search(artist, SearchFilter.SONGS)
                            .getOrNull()
                            .orEmpty()
                            .filterIsInstance<SearchResult.Track>()
                            .map { it.song }
                            .take(3)
                    }
                }.flatMap { it.await() }.distinctBy { it.videoId }
            }
        }
        val quickPicks = quickPicksDeferred.await()
        val moodPool = moodDeferred.await()
        val starterTracks = starterArtistsDeferred.await()
        MelodyEngine.buildInitialQueue(
            seeds = MelodyEngine.SeedPool(
                favorites = favorites,
                history = history,
                quickPicks = quickPicks,
                moodPool = moodPool,
                localTracks = localTracks,
                starterTracks = starterTracks,
            ),
            likeStatuses = likeStatuses.value,
            bannedIds = MelodyStore.bannedIds.value,
            skipCounts = MelodyStore.skipCounts.value,
            config = MelodyStore.config,
            limit = limit,
            genreOf = ::melodyGenreOf,
        ).distinctBy { it.videoId }.take(limit)
    }

    private suspend fun fetchMelodyMoodPool(mood: MelodyMood): List<Song> {
        if (mood == MelodyMood.MELODY) return emptyList()
        val wanted = mood.stationNames.map { it.lowercase() }.toSet()
        val stations = YtMusicRepository.moodAndGenres().getOrNull().orEmpty()
            .flatMap { it.items }
            .filter { it.title.lowercase() in wanted }
        if (stations.isEmpty()) return emptyList()
        val songs = LinkedHashMap<String, Song>()
        for (station in stations) {
            val shelves = YtMusicRepository.moodGenreShelves(station.browseId, station.params)
                .getOrNull().orEmpty()
            val playlists = shelves.flatMap { it.items }
                .mapNotNull { it.browseId }
                .distinct()
                .take(MELODY_MOOD_PLAYLISTS)
            for (playlist in playlists) {
                val entries = YtMusicRepository.allSongs(playlist).getOrNull().orEmpty()
                entries.take(MELODY_MOOD_PLAYLIST_SONGS).forEach { song ->
                    songs.putIfAbsent(song.videoId, song)
                }
                if (songs.size >= MELODY_MOOD_POOL_SIZE) break
            }
            if (songs.size >= MELODY_MOOD_POOL_SIZE) break
        }
        return songs.values.toList()
    }

    fun refreshMelody(limit: Int = MelodyEngine.INITIAL_TRACKS) {
        if (_melodyLoading.value) return
        viewModelScope.launch {
            _melodyLoading.value = true
            _melodyQueue.value = UiState.Loading
            runCatching { buildMelodyQueue(limit) }.fold(
                onSuccess = {
                    _melodyQueue.value = UiState.Success(it)
                    if (it.isNotEmpty()) MelodyStore.saveSnapshot(it)
                },
                onFailure = { _melodyQueue.value = UiState.Error(it.friendly()) },
            )
            _melodyLoading.value = false
        }
    }

    suspend fun ensureMelodyTracks(limit: Int = MelodyEngine.INITIAL_TRACKS): List<Song> {
        melodyRestore?.join()
        ((_melodyQueue.value as? UiState.Success)?.data?.takeIf { it.isNotEmpty() })?.let { return it }
        val built = buildMelodyQueue(limit)
        _melodyQueue.value = UiState.Success(built)
        _melodySaved.value = false
        if (built.isNotEmpty()) MelodyStore.saveSnapshot(built)
        return built
    }

    fun newMelodyMix(limit: Int = MelodyEngine.INITIAL_TRACKS) {
        if (_melodyLoading.value) return
        viewModelScope.launch {
            _melodyLoading.value = true
            _melodyQueue.value = UiState.Loading
            runCatching { buildMelodyQueue(limit) }.fold(
                onSuccess = {
                    _melodyQueue.value = UiState.Success(it)
                    _melodySaved.value = false
                    if (it.isNotEmpty()) MelodyStore.saveSnapshot(it)
                },
                onFailure = { _melodyQueue.value = UiState.Error(it.friendly()) },
            )
            _melodyLoading.value = false
        }
    }

    fun saveMelody(title: String = "My Melody") {
        val tracks = (_melodyQueue.value as? UiState.Success)?.data.orEmpty()
        if (tracks.isEmpty() || _melodySaved.value) return
        createPlaylistWithVideoIds(
            title = title,
            privacy = PlaylistPrivacy.PRIVATE,
            videoIds = tracks.map { it.videoId },
            songs = tracks,
            onResult = { _, _, _ ->
                _melodySaved.value = true
                libraryStale = true
                _melodySaveNotice.value = text(R.string.melody_saved)
            },
        )
    }

    private fun Throwable.friendly(): String = when {
        message?.contains("resolve host", true) == true ||
            message?.contains("Unable to resolve", true) == true -> text(R.string.no_internet_connection)
        message?.contains("401") == true || message?.contains("403") == true ->
            text(R.string.youtube_request_rejected)
        else -> message ?: text(R.string.something_went_wrong)
    }

    private fun text(id: Int): String = getApplication<Application>().getString(id)
}

private const val MELODY_MOOD_PLAYLISTS = 4
private const val MELODY_MOOD_PLAYLIST_SONGS = 15
private const val MELODY_MOOD_POOL_SIZE = 40

internal fun listenerCacheKey(accountId: String, profileId: String): String = "$accountId:$profileId"

internal fun listenerCacheKeysOf(keys: Collection<String>, accountId: String): List<String> =
    keys.filter { key -> key.startsWith("$accountId:") }
