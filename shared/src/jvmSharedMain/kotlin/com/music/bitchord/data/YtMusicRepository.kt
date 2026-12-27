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
package com.music.bitchord.data

import com.music.bitchord.data.DebugLog as Log
import com.music.bitchord.data.aimusic.AiMusicFilter
import com.music.bitchord.data.innertube.Innertube
import com.music.bitchord.data.innertube.InnertubeParser
import com.music.bitchord.data.model.Account
import com.music.bitchord.data.model.AccountChannel
import com.music.bitchord.data.model.isExactArtistMatch
import com.music.bitchord.data.model.normalizedArtistName
import com.music.bitchord.data.model.ArtistPage
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.HomeFeed
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.KeyedMix
import com.music.bitchord.data.model.LibraryPage
import com.music.bitchord.data.model.LibraryState
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.LiveStationCategory
import com.music.bitchord.data.model.MoodGenreSection
import com.music.bitchord.data.model.PODCAST_SHOW_PREFIX
import com.music.bitchord.data.model.playlistMoves
import com.music.bitchord.data.model.PlaylistPrivacy
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.SongMenu
import com.music.bitchord.data.model.UserPlaylist
import com.music.bitchord.data.model.isPodcast
import com.music.bitchord.data.model.isPodcastShow
import com.music.bitchord.data.sources.TrackMatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random

/** Suspend API over Innertube. Every call returns a Result so the UI can show a real error. */
object YtMusicRepository {

    private const val TAG = "BitChord"
    private val moodGenreShelfCache = ConcurrentHashMap<String, List<HomeShelf>>()
    // Includes unchanged video fallbacks as well as successful matches. The
    // queue prefetcher asks before a track becomes current; remembering its
    // answer makes the eventual player switch use the exact rendition whose
    // bytes were warmed, without repeating a 10–30 second catalogue search.
    private val audioVersionCache = ConcurrentHashMap<String, Song>()
    // Cache for video version lookups from audio tracks (null means no video found).
    private val videoVersionCache = ConcurrentHashMap<String, Song?>()

    fun cachedAudioVersion(videoId: String): Song? = audioVersionCache[videoId]
    fun cachedVideoVersion(videoId: String): Song? = videoVersionCache[videoId]

    /**
     * The core personalised feed. It stays deliberately independent from the
     * optional shelves below: callers can paint this response immediately,
     * rather than making the Play page wait for every supplementary endpoint.
     *
     * FEmusic_home's own continuation token comes back, for [moreHome] —
     * signed in, it keeps paging into mood mixes and more personalised
     * shelves the same way the official app does as you scroll; signed out
     * it's empty and there's nothing more to fetch.
     */
    suspend fun home(): Result<HomeFeed> = callDeduped("home", "home") {
        val home = Innertube.browse("FEmusic_home")
        HomeFeed(AiMusicFilter.shelves(InnertubeParser.parseHome(home)), InnertubeParser.continuationToken(home))
    }

    /** Recently played is rendered independently, at the top of the Play page. */
    suspend fun homeRecentlyPlayed(): Result<HomeShelf?> = callDeduped("home:recent", "home:recent") { recentlyPlayed() }

    /** Extra Play shelves are independently fetchable so each can appear as soon as it arrives. */
    suspend fun homeSupplement(browseId: String): Result<List<HomeShelf>> = callDeduped("home:$browseId", "home:$browseId") {
        AiMusicFilter.shelves(shelvesOf(browseId))
    }

    val HOME_SUPPLEMENT_BROWSE_IDS = listOf(
        "FEmusic_new_releases",
        "FEmusic_explore",
    )

    /**
     * More Home shelves past [home]'s first page, following FEmusic_home's
     * own continuation — the lever the official app pulls as you scroll
     * rather than a fixed one-shot page. "Recently played" and
     * FEmusic_new_releases are one-shot and don't participate.
     */
    suspend fun moreHome(token: String): Result<HomeFeed> = callDeduped("home:more:$token", "home:more") {
        val response = Innertube.browseContinuation(token)
        HomeFeed(
            shelves = AiMusicFilter.shelves(InnertubeParser.parseHomeContinuation(response)),
            continuation = InnertubeParser.continuationToken(response),
        )
    }

    /**
     * The lead shelf: the account's listening history, newest first.
     *
     * YouTube's home already carries a "Listen again", but it ranks by how
     * *often* something has been played rather than how recently — so it keeps
     * leading with last month's favourites for days after a change of mood,
     * which reads as the feed being broken. The history feed reflects a play
     * the moment it's registered, so it's what the top of the page is built
     * from. YouTube's own shelf stays below, where its ranking is a feature.
     *
     * Signed-in only; there is no history to read as a guest.
     */
    private suspend fun recentlyPlayed(): HomeShelf? {
        val ytSongs = if (Innertube.cookie != null) {
            runCatching { fetchHistory() }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val allSongs = ytSongs.distinctBy { it.videoId }.take(RECENT_LIMIT)
        if (allSongs.isEmpty()) return null
        return HomeShelf(
            title = RECENT_TITLE,
            items = allSongs.map {
                ShelfItem(
                    title = it.title,
                    subtitle = it.artist,
                    thumbnailUrl = it.thumbnailUrl,
                    videoId = it.videoId,
                    browseId = null,
                )
            },
        )
    }

    /**
     * The raw fetch behind both [recentlyPlayed] and [history]: the account's
     * listening history, newest first, one row per play collapsed to one row
     * per track.
     *
     * A track played three times today is three rows in the feed — what that
     * dedupe costs is the times, which is fine for "what you have been
     * listening to" but would matter for a log. YouTube's own page groups them
     * under Today and Yesterday headings that the shelf parser doesn't carry
     * through either.
     */
    private suspend fun fetchHistory(): List<Song> =
        InnertubeParser.collectSongsDeep(Innertube.browse(HISTORY)).distinctBy { it.videoId }

    /**
     * The account's listening history, in the order YouTube Music keeps it.
     *
     * The same feed [recentlyPlayed] reads, without the truncation: that one is
     * a shelf on the home page and stops at [RECENT_LIMIT] so it stays a shelf,
     * whereas this is the page you open when twenty is not enough.
     */
    suspend fun history(): Result<List<Song>> = call("history") { fetchHistory() }

    /** Account listening history for the Recents feed. */
    suspend fun recents(): Result<List<Song>> = call("recents") {
        if (Innertube.cookie != null) {
            val history = runCatching { fetchHistory() }.getOrDefault(emptyList())
            if (history.isNotEmpty()) return@call history
        }
        emptyList()
    }

    /** Home's Podcasts chip feed (picked shows and episode shelves). */
    suspend fun podcastsHome(): Result<HomeFeed> = callDeduped("podcasts", "podcasts") {
        val response = Innertube.browse("FEmusic_home", PODCASTS_CHIP_PARAMS)
        HomeFeed(InnertubeParser.parsePodcastShelves(response), InnertubeParser.continuationToken(response))
    }

    /** Next page of [podcastsHome] shelves. */
    suspend fun morePodcastsHome(token: String): Result<HomeFeed> =
        callDeduped("podcasts:more:$token", "podcasts:more") {
            val response = Innertube.browseContinuation(token)
            HomeFeed(InnertubeParser.parsePodcastShelves(response), InnertubeParser.continuationToken(response))
        }

    /** YouTube Music Podcasts landing page (popular shows/episodes and categories). */
    suspend fun podcastsLanding(): Result<List<HomeShelf>> = callDeduped("podcasts:landing", "podcasts:landing") {
        InnertubeParser.parsePodcastShelves(Innertube.browse("FEmusic_non_music_audio"))
    }

    /** Followed shows' newest episodes playlist. */
    suspend fun newEpisodes(): Result<List<Song>> = callDeduped("podcasts:new", "podcasts:new") {
        val response = Innertube.browse(NEW_EPISODES)
        InnertubeParser.parsePlaylistShelf(response)?.songs
            ?: InnertubeParser.collectSongsDeep(response)
    }

    /** Followed podcast shows from the library. */
    suspend fun followedShows(): Result<List<ShelfItem>> = callDeduped("podcasts:followed", "podcasts:followed") {
        InnertubeParser.parseLibraryItems(Innertube.browse(LIBRARY_PODCASTS)).filter { it.isPodcastShow }
    }

    /** Podcast shows matching [query]. */
    suspend fun searchShows(query: String): Result<List<ShelfItem>> = callDeduped("search:shows:$query", "search:shows") {
        fun shows(response: JsonObject): List<ShelfItem> =
            InnertubeParser.parseSearchPage(response, includeVideos = false).rows
                .filterIsInstance<SearchResult.Browse>()
                .map { it.item }
                .filter { it.browseId.startsWith(PODCAST_SHOW_PREFIX) }
                .map { ShelfItem(it.title, it.subtitle.substringAfterLast("•").trim(), it.thumbnailUrl, null, it.browseId) }
        shows(Innertube.search(query, PODCASTS_SEARCH_PARAMS)).ifEmpty { shows(Innertube.search(query)) }
    }

    /** Podcast episodes matching [query]. */
    suspend fun searchEpisodes(query: String): Result<List<Song>> = callDeduped("search:episodes:$query", "search:episodes") {
        fun episodes(response: JsonObject): List<Song> =
            InnertubeParser.parseSearchPage(response, includeVideos = false).rows
                .mapNotNull { row ->
                    when (row) {
                        is SearchResult.Track -> row.song
                        is SearchResult.TopTrack -> row.song
                        else -> null
                    }
                }
                .distinctBy { it.videoId }
        episodes(Innertube.search(query, EPISODES_SEARCH_PARAMS)).ifEmpty {
            episodes(Innertube.search(query)).filter { it.episode != null }
        }
    }

    /**
     * Recommended discovery tracks for Quick Picks, strictly excluding listening history and recents.
     */
    suspend fun quickPicks(
        excludeSongIds: Set<String> = emptySet(),
        songsOnly: Boolean = false,
    ): Result<List<Song>> = call("quickPicks") {
        val homeRaw = runCatching { Innertube.browse("FEmusic_home") }.getOrNull()
        val shelves = if (homeRaw != null) InnertubeParser.parseHome(homeRaw) else emptyList()

        val videoIdPattern = Regex("[A-Za-z0-9_-]{11}")
        fun track(item: ShelfItem): Song? {
            if (item.isPodcast) return null
            val id = item.videoId ?: return null
            if (songsOnly && (item.isLive || item.isVideo || item.browseId != null ||
                    item.browseType != null || !videoIdPattern.matches(id))
            ) return null
            return Song(
                videoId = id,
                title = item.title,
                artist = InnertubeParser.artistFromSubtitle(item.subtitle),
                thumbnailUrl = item.thumbnailUrl,
            )
        }

        // 1. Direct "Quick picks" or "Mix" or "Recommendations" shelf
        val qpShelf = shelves.firstOrNull {
            com.music.bitchord.data.settings.HomeShelfKey.fromTitle(it.title) == com.music.bitchord.data.settings.HomeShelfKey.QUICK_PICKS ||
                it.title.contains("quick", ignoreCase = true) ||
                it.title.contains("pick", ignoreCase = true) ||
                it.title.contains("mix", ignoreCase = true) ||
                it.title.contains("recommend", ignoreCase = true)
        }
        val qpSongs = qpShelf?.items.orEmpty().mapNotNull(::track)
            .filterNot { it.videoId in excludeSongIds }.distinctBy(Song::videoId)
        if (qpSongs.isNotEmpty()) return@call qpSongs

        // 2. All shelves on Home (excluding shelves mentioning recent/history, and skipping top shelf if multiple exist)
        val candidateShelves = if (shelves.size > 1) {
            shelves.drop(1).filterNot {
                com.music.bitchord.data.settings.HomeShelfKey.fromTitle(it.title) == com.music.bitchord.data.settings.HomeShelfKey.LISTEN_AGAIN ||
                    it.title.contains("recent", ignoreCase = true) ||
                    it.title.contains("history", ignoreCase = true) ||
                    it.title.contains("listen again", ignoreCase = true)
            }
        } else shelves

        val homeShelfSongs = candidateShelves.flatMap { shelf -> shelf.items.mapNotNull(::track) }
            .filterNot { it.videoId in excludeSongIds }.distinctBy(Song::videoId)

        if (homeShelfSongs.isNotEmpty()) return@call homeShelfSongs

        // 3. Any shelf items on Home that have videoId
        val allHomeTrackSongs = shelves.flatMap { shelf -> shelf.items.mapNotNull(::track) }
            .distinctBy(Song::videoId)

        val uniqueAllHome = allHomeTrackSongs.filterNot { it.videoId in excludeSongIds }
        if (uniqueAllHome.isNotEmpty()) return@call uniqueAllHome

        // 4. Explore / New releases
        val explore = runCatching { shelvesOf("FEmusic_new_releases") }.getOrDefault(emptyList())
        val exploreSongs = explore.flatMap { shelf -> shelf.items.mapNotNull(::track) }
            .filterNot { it.videoId in excludeSongIds }.distinctBy(Song::videoId)
        if (exploreSongs.isNotEmpty()) return@call exploreSongs

        // The editor must never suggest tracks that are already on the playlist.
        if (songsOnly) emptyList() else allHomeTrackSongs
    }

    suspend fun homeQuickPicksShelf(): Result<HomeShelf?> = call("home:quickPicks") {
        val songs = AiMusicFilter.songs(quickPicks().getOrNull().orEmpty()).take(20)
        if (songs.isEmpty()) null
        else HomeShelf(
            title = "Quick picks",
            items = songs.map {
                ShelfItem(
                    title = it.title,
                    subtitle = it.artist,
                    thumbnailUrl = it.thumbnailUrl,
                    videoId = it.videoId,
                    browseId = null,
                    artistIds = (listOfNotNull(it.artistId) + it.artists.mapNotNull { ref -> ref.browseId }).distinct(),
                )
            },
            subtitle = "",
        )
    }

    suspend fun homeRemixesShelf(): Result<HomeShelf?> = call("home:remixes") {
        val response = Innertube.search("trending remixes club mix", SearchFilter.SONGS.params)
        val tracks = AiMusicFilter.songs(
            InnertubeParser.parseSearchPage(response).rows.mapNotNull {
                (it as? SearchResult.Track)?.song ?: (it as? SearchResult.TopTrack)?.song
            },
        )
        if (tracks.isEmpty()) null
        else HomeShelf(
            title = "Remixes & Edits",
            items = tracks.take(12).map {
                ShelfItem(
                    title = it.title,
                    subtitle = it.artist,
                    thumbnailUrl = it.thumbnailUrl,
                    videoId = it.videoId,
                    browseId = null,
                    artistIds = (listOfNotNull(it.artistId) + it.artists.mapNotNull { ref -> ref.browseId }).distinct(),
                )
            },
            subtitle = "",
        )
    }

    suspend fun homeMusicVideosShelf(): Result<HomeShelf?> = call("home:videos") {
        val response = Innertube.search("official music videos hits", SearchFilter.VIDEOS.params)
        val tracks = AiMusicFilter.songs(
            InnertubeParser.parseSearchPage(response, includeVideos = true).rows.mapNotNull {
                (it as? SearchResult.Track)?.song ?: (it as? SearchResult.TopTrack)?.song
            },
        )
        if (tracks.isEmpty()) null
        else HomeShelf(
            title = "Music Videos for You",
            items = tracks.take(12).map {
                ShelfItem(
                    title = it.title,
                    subtitle = it.artist,
                    thumbnailUrl = it.thumbnailUrl,
                    videoId = it.videoId,
                    browseId = null,
                    isVideo = true,
                    artistIds = (listOfNotNull(it.artistId) + it.artists.mapNotNull { ref -> ref.browseId }).distinct(),
                )
            },
            subtitle = "",
        )
    }

    @Volatile
    private var liveStationsCache: Pair<List<ShelfItem>, Long>? = null

    private val artistLiveStationsCache =
        java.util.concurrent.ConcurrentHashMap<String, Pair<List<ShelfItem>, Long>>()

    /**
     * 24/7 Live Artist Stations & active live music radio broadcasts for the Radio tab.
     * Merges Home's personalized "Listen together / STATION" shelf (when available) with
     * live-filtered YouTube searches across curated categories so guests and all regions
     * always see active 24/7 live streams.
     */
    suspend fun liveStations(
        homeShelves: List<HomeShelf> = emptyList(),
        seedArtists: List<String> = emptyList(),
        forceRefresh: Boolean = false,
    ): Result<List<ShelfItem>> = call("radio:liveStations") {
        val homeLive = homeShelves
            .flatMap { it.items }
            .filter { it.isLive && !it.videoId.isNullOrBlank() }
            .map {
                it.copy(
                    isVideo = true,
                    liveCategory = it.liveCategory ?: LiveStationCategory.ARTIST_STATIONS,
                )
            }

        val now = MonotonicClock.nowMs()
        if (!forceRefresh) {
            liveStationsCache?.takeIf { now - it.second < LIVE_STATIONS_TTL_MS }?.let { (cached, _) ->
                if (cached.isNotEmpty()) {
                    return@call (homeLive + cached)
                        .distinctBy { it.videoId }
                }
            }
        }

        val fetched = coroutineScope {
            val validSeedArtists = seedArtists.filter { it.isNotBlank() }.take(4)
            val queries = buildList {
                validSeedArtists.forEach { artist ->
                    add(LiveStationCategory.ARTIST_STATIONS to "$artist \"The Station\" live")
                }
                add(LiveStationCategory.ARTIST_STATIONS to "\"The Station\" live music 24/7")
                add(LiveStationCategory.LOFI_CHILL to "24/7 lofi hip hop chill beats live radio")
                add(LiveStationCategory.LOFI_CHILL to "synthwave radio live chill beats")
                add(LiveStationCategory.HITS to "24/7 top hits pop music live radio")
                add(LiveStationCategory.HIPHOP_RNB to "24/7 hip hop rap live music radio")
                add(LiveStationCategory.ELECTRONIC_EDM to "24/7 edm dance music live radio")
                add(LiveStationCategory.ROCK_POP to "24/7 rock pop classic hits live music radio")
                add(LiveStationCategory.JAZZ_CAFE to "24/7 jazz cafe relaxing music live radio")
            }
            val searchPermits = Semaphore(2)
            val searchBatches = queries.mapIndexed { index, (category, query) ->
                async {
                    searchPermits.withPermit {
                        if (index > 0) delay(Random.nextLong(50L, 140L))
                        runCatching {
                            InnertubeParser.parseYouTubeLiveSearch(
                                Innertube.searchLiveYouTube(query),
                                category = category,
                            ).take(12)
                        }.getOrDefault(emptyList())
                    }
                }
            }
            val ytMusicStationFallback = async {
                searchPermits.withPermit {
                    runCatching {
                        InnertubeParser.parseSearchPage(
                            Innertube.search("\"The Station\"", SearchFilter.VIDEOS.params),
                            includeVideos = true,
                        ).rows.mapNotNull { row ->
                            val song = (row as? SearchResult.Track)?.song ?: (row as? SearchResult.TopTrack)?.song
                            song?.takeIf { it.isLive || it.title.endsWith(": The Station", ignoreCase = true) }?.let {
                                ShelfItem(
                                    title = it.title,
                                    subtitle = it.artist,
                                    thumbnailUrl = it.thumbnailUrl,
                                    videoId = it.videoId,
                                    browseId = null,
                                    isVideo = true,
                                    isLive = true,
                                    liveViewersText = it.liveViewersText,
                                    liveCategory = LiveStationCategory.ARTIST_STATIONS,
                                )
                            }
                        }.take(12)
                    }.getOrDefault(emptyList())
                }
            }
            searchBatches.awaitAll().flatten() + ytMusicStationFallback.await()
        }

        val combined = (homeLive + fetched).distinctBy { it.videoId }
        if (combined.isNotEmpty()) {
            liveStationsCache = combined to now
        }
        combined
    }

    private const val LIVE_STATIONS_TTL_MS = 5 * 60 * 1000L

    private const val HISTORY = "FEmusic_history"
    private const val RECENT_TITLE = "Recents"

    /** Enough to scroll through, short of turning the shelf into the history page. */
    private const val RECENT_LIMIT = 20

    private suspend fun shelvesOf(browseId: String): List<HomeShelf> =
        InnertubeParser.parseHome(Innertube.browse(browseId))

    /** The server-defined mood and genre categories used by Explore. */
    suspend fun moodAndGenres(): Result<List<MoodGenreSection>> = call("moods-and-genres") {
        InnertubeParser.parseMoodAndGenres(Innertube.browse("FEmusic_moods_and_genres"))
    }

    /**
     * The playlist shelves behind one mood/genre category. This result also
     * supplies its tile artwork, so caching it avoids a second request when a
     * user taps a category whose cover has already appeared.
     */
    suspend fun moodGenreShelves(browseId: String, params: String?): Result<List<HomeShelf>> {
        val key = "$browseId:${params.orEmpty()}"
        moodGenreShelfCache[key]?.let { return Result.success(AiMusicFilter.shelves(it)) }
        return callDeduped("mood-genre:$key", "mood-genre:$browseId") {
            InnertubeParser.parseHome(Innertube.browse(browseId, params))
        }.also { result -> result.getOrNull()?.let { moodGenreShelfCache.putIfAbsent(key, it) } }
            .map(AiMusicFilter::shelves)
    }

    /** A category card borrows the first real cover from the playlists it opens. */
    suspend fun moodGenreArtwork(browseId: String, params: String?): Result<String?> =
        moodGenreShelves(browseId, params).map { shelves ->
            shelves.asSequence().flatMap { it.items.asSequence() }
                .mapNotNull(ShelfItem::thumbnailUrl)
                .firstOrNull()
        }

    /** One page of a search response, with the token for its next page if present. */
    data class SearchPage(
        val rows: List<SearchResult>,
        val continuation: String?,
    )

    /**
     * Fetches only the first search page. Publishing it immediately keeps the
     * search responsive; the UI asks [searchContinuation] for later pages as
     * the listener reaches the end of the list.
     */
    suspend fun searchPage(
        query: String,
        filter: SearchFilter,
        isLibrary: Boolean = false,
    ): Result<SearchPage> =
        callDeduped(
            dedupeKey = "search:${if (isLibrary) "lib:" else ""}${filter.name}:$query",
            label = "search:${if (isLibrary) "lib:" else ""}${filter.name}",
        ) {
            if (filter == SearchFilter.LIVE) {
                val liveItems = runCatching {
                    InnertubeParser.parseYouTubeLiveSearch(
                        Innertube.searchLiveYouTube(query),
                        category = LiveStationCategory.ALL,
                    )
                }.getOrDefault(emptyList())
                val rows = liveItems.map { item ->
                    SearchResult.Track(
                        Song(
                            videoId = item.videoId ?: "",
                            title = item.title,
                            artist = item.subtitle,
                            thumbnailUrl = item.thumbnailUrl,
                            isVideo = true,
                            isLive = true,
                            liveViewersText = item.liveViewersText,
                        )
                    )
                }
                return@callDeduped SearchPage(rows.distinctBy { it.identityKey() }, null)
            }
            val params = if (isLibrary) filter.libraryParams else filter.params
            InnertubeParser.parseSearchPage(
                Innertube.search(query, params),
                includeVideos = !isLibrary && filter == SearchFilter.VIDEOS,
            ).let { page ->
                val rows = page.rows.distinctBy { it.identityKey() }
                SearchPage(if (isLibrary) rows else AiMusicFilter.searchRows(rows), page.continuation)
            }
        }

    /**
     * Looks up whether an artist currently has an active 24/7 live station stream.
     */
    suspend fun artistLiveStation(artistName: String): Result<ShelfItem?> = call("artist:liveStation:$artistName") {
        artistLiveStations(artistName).getOrNull()?.firstOrNull()
    }

    /**
     * Returns all active live station streams matching [artistName], merging cached
     * global stations with targeted live YouTube searches.
     */
    suspend fun artistLiveStations(artistName: String): Result<List<ShelfItem>> =
        call("artist:liveStations:$artistName") {
            val queryName = artistName.trim()
            if (queryName.isBlank()) return@call emptyList()
            val cacheKey = queryName.lowercase()
            val now = MonotonicClock.nowMs()

            val fromGlobal = liveStationsCache?.first.orEmpty().filter { station ->
                isDedicatedArtistLiveStation(station, queryName)
            }

            artistLiveStationsCache[cacheKey]?.takeIf { now - it.second < LIVE_STATIONS_TTL_MS }?.let { (cached, _) ->
                return@call (fromGlobal + cached).distinctBy { it.videoId }
            }

            val liveItems = coroutineScope {
                val primary = async {
                    runCatching {
                        InnertubeParser.parseYouTubeLiveSearch(
                            Innertube.searchLiveYouTube("\"$queryName\" live radio"),
                            category = LiveStationCategory.ARTIST_STATIONS,
                        ).take(10)
                    }.getOrDefault(emptyList())
                }
                val stationSpecific = async {
                    runCatching {
                        InnertubeParser.parseYouTubeLiveSearch(
                            Innertube.searchLiveYouTube("\"$queryName\" \"The Station\" live"),
                            category = LiveStationCategory.ARTIST_STATIONS,
                        ).take(10)
                    }.getOrDefault(emptyList())
                }
                (stationSpecific.await() + primary.await())
                    .filter { isDedicatedArtistLiveStation(it, queryName) }
                    .distinctBy { it.videoId }
            }

            artistLiveStationsCache[cacheKey] = liveItems to now
            (fromGlobal + liveItems).distinctBy { it.videoId }
        }

    /**
     * Strict matcher that only accepts live stations genuinely dedicated to [artistName]
     * (either broadcast directly on an artist-owned channel or titled specifically as a
     * single-artist radio/station stream), filtering out multi-artist Billboard / Top 100 /
     * SEO compilation streams.
     */
    fun isDedicatedArtistLiveStation(item: ShelfItem, artistName: String): Boolean {
        val artist = artistName.trim()
        if (artist.isBlank() || !item.isLive || item.videoId.isNullOrBlank()) return false

        val channel = InnertubeParser.artistFromSubtitle(item.subtitle).trim()
        val channelLower = channel.lowercase()
        val artistLower = artist.lowercase()
        val channelOwned = channelLower == artistLower ||
            channelLower == "$artistLower - topic" ||
            channelLower == "${artistLower}vevo" ||
            channelLower == "$artistLower vevo" ||
            channelLower == "$artistLower official" ||
            channelLower == "$artistLower radio" ||
            (channelLower.startsWith("$artistLower ") &&
                !channel.contains(",") &&
                !channel.contains("&") &&
                !channelLower.contains(" vs "))

        if (channelOwned) return true

        val rawTitle = item.title.trim()
        val titleLower = rawTitle.lowercase()
        if (COMPILATION_KEYWORDS.any { titleLower.contains(it) } || rawTitle.count { it == ',' } >= 2) {
            return false
        }

        val cleanedTitle = rawTitle.replace(LEADING_LIVE_PREFIX_REGEX, "").trim()
        val escapedArtist = Regex.escape(artist)
        val wordBoundary = Regex("\\b$escapedArtist\\b", RegexOption.IGNORE_CASE)
        if (!wordBoundary.containsMatchIn(cleanedTitle)) return false

        val dedicatedPrefix = Regex(
            "^$escapedArtist(?:$|\\s*[-–:|•(/]|\\s+(?:live|radio|station|24/7|24\\\\7|tv|fm|hits|songs|music|mix|chill|beats|stream)\\b)",
            RegexOption.IGNORE_CASE,
        )
        if (dedicatedPrefix.containsMatchIn(cleanedTitle)) return true

        val dedicatedPhrase = Regex(
            "\\b$escapedArtist\\b\\s*[-–:|]?\\s*(?:the\\s+station|24/7\\s+radio|24/7\\s+live|live\\s+radio|live\\s+station|radio\\s+station|station|24/7|radio)\\b",
            RegexOption.IGNORE_CASE,
        )
        return dedicatedPhrase.containsMatchIn(cleanedTitle)
    }

    /** Fetches the next page of a search only when the result list needs it. */
    suspend fun searchContinuation(token: String, filter: SearchFilter): Result<SearchPage> =
        callDeduped("search:cont:${filter.name}:$token", "search:continuation") {
            InnertubeParser.parseSearchPage(
                Innertube.searchContinuation(token),
                includeVideos = filter == SearchFilter.VIDEOS,
            ).let { page ->
                SearchPage(AiMusicFilter.searchRows(page.rows.distinctBy { it.identityKey() }), page.continuation)
            }
        }

    /**
     * Compatibility helper for callers that need candidates but not a scrolling
     * result screen. Those callers need the first, most relevant page only.
     */
    suspend fun search(query: String, filter: SearchFilter): Result<List<SearchResult>> =
        searchPage(query, filter).map { it.rows }

    private fun SearchResult.identityKey(): String = when (this) {
        is SearchResult.TopTrack -> "v:${song.videoId}"
        is SearchResult.Track -> "v:${song.videoId}"
        is SearchResult.Browse -> "b:${item.browseId}"
    }

    /**
     * What YouTube Music would suggest completing [input] to, for the search
     * field's typeahead. Unfiltered on purpose: a suggestion is a query, and
     * which tab it is then run against is the user's to pick afterwards.
     */
    suspend fun searchSuggestions(input: String): Result<List<String>> =
        call("suggest") {
            InnertubeParser.parseSearchSuggestions(Innertube.searchSuggestions(input))
        }

    /**
     * Live media results for the typeahead phase — a lightweight search that
     * returns tracks, artists, and albums so the dropdown can show playable
     * cards alongside text completions. Uses the ALL filter to get mixed
     * results quickly; callers may want to limit how many they display.
     *
     * Deliberately unauthenticated: [Innertube.searchTypeahead] strips the
     * session cookie so YouTube Music does not log each debounced keystroke
     * to the account's server-side search history. Confirmed searches (Enter /
     * IME Search / tapping a suggestion) still use the normal authenticated
     * [searchPage] path and are recorded properly.
     */
    suspend fun searchTypeahead(input: String): Result<SearchPage> =
        call("typeahead:$input") {
            InnertubeParser.parseSearchPage(
                Innertube.searchTypeahead(input),
                includeVideos = false,
            ).let { page ->
                SearchPage(AiMusicFilter.searchRows(page.rows.distinctBy { it.identityKey() }), page.continuation)
            }
        }

    /**
     * The catalogue (audio-only) release of a music-video upload, found the
     * same way the "Switch to audio" toggle in the real app would land on
     * it: searching the title and artist and taking the closest song match.
     * Called before a video-tagged [Song] ever reaches the queue, so
     * playback, the mini player/notification, and YouTube's own history all
     * see the audio track — never the video upload's title, art or id.
     *
     * Matched through [TrackMatcher] rather than a bare title compare, for
     * the same reason [SourceResolver][com.music.bitchord.data.sources.SourceResolver]
     * does: a query for a niche title can come back with nothing that is
     * really the recording, and taking the first row regardless was landing
     * on a same-language, wrong-song hit — a Telugu folk video resolving to
     * an unrelated devotional track was reported from exactly this path.
     * [TrackMatcher.best] returning null is a normal answer, not a failure to
     * work around.
     *
     * Returns [song] unchanged when it isn't a video, or when nothing better
     * turns up — playing the video's own audio track beats guessing at a
     * substitute. This is deliberately an explicit action from the player,
     * never part of normal queueing or playback.
     *
     * [search] already drops video rows from its results (see
     * [InnertubeParser.parseSearch]), so every candidate here is audio-only
     * without a second check.
     */
    suspend fun resolveAudio(song: Song): Song {
        if (!song.isVideo) return song
        audioVersionCache[song.videoId]?.let { return it }
        val target = TrackMatcher.targetOf(song)
        for (query in TrackMatcher.queries(target)) {
            val candidates = search(query, SearchFilter.SONGS)
                .getOrNull()
                ?.filterIsInstance<SearchResult.Track>()
                ?.map { it.song }
                .orEmpty()
            TrackMatcher.best(candidates, target)?.let { match ->
                Log.d(TAG, "audio switch: '${song.title}' -> '${match.title}' ($query)")
                audioVersionCache[song.videoId] = match
                return match
            }
            // Music-video timing is visual timing, not the audio release's
            // timing. The manual switch may therefore use the exact official
            // song/artist match even when the video has a long intro or outro.
            TrackMatcher.bestOfficialAudioForVideo(candidates, target)?.let { match ->
                Log.d(TAG, "audio switch: accepted video/runtime drift '${song.title}' -> '${match.title}' ($query)")
                audioVersionCache[song.videoId] = match
                return match
            }
        }
        Log.w(TAG, "audio switch: no official song match for '${song.title}' by '${song.artist}'")
        audioVersionCache[song.videoId] = song
        return song
    }

    /**
     * The inverse of [resolveAudio]: finds the video/music-video version of an
     * audio-only track, used when switching back from audio to video.
     * Resolves an audio-only track to its video version.
     *
     * This is the inverse of [resolveAudio] - it finds the music video
     * for a catalogue track. Returns null when no video version is found.
     */
    suspend fun resolveVideo(song: Song): Song? {
        if (song.isVideo) return null
        videoVersionCache[song.videoId]?.let { return it }
        val target = TrackMatcher.targetOf(song)
        for (query in TrackMatcher.queries(target)) {
            val candidates = search(query, SearchFilter.VIDEOS)
                .getOrNull()
                ?.filterIsInstance<SearchResult.Track>()
                ?.map { it.song }
                .orEmpty()
            TrackMatcher.best(candidates, target)?.let { match ->
                Log.d(TAG, "video switch: '${song.title}' -> '${match.title}' ($query)")
                videoVersionCache[song.videoId] = match
                return match
            }
        }
        Log.w(TAG, "video switch: no video match for '${song.title}' by '${song.artist}'")
        videoVersionCache[song.videoId] = null
        return null
    }

    /** Signed-in profile for the settings header. Null when signed out. */
    suspend fun account(): Result<Account> = call("account") {
        InnertubeParser.parseAccount(Innertube.accountMenu())
            ?: error("No account details")
    }

    /**
     * The channels this login can act as — its own, plus any brand channels.
     *
     * Two endpoints are asked in turn because either can come back with an
     * envelope holding no `accountItem` at all, and the two do not fail
     * together: `accounts_list` is the first-party route and the switcher is
     * what youtube.com's own avatar menu uses. An empty list from the first is
     * not an answer, it is a shape this parser didn't recognise, so it is
     * treated the same as a failure and the other route is tried.
     */
    suspend fun accountChannels(): Result<List<AccountChannel>> = call("channels") {
        val viaInnertube = runCatching {
            InnertubeParser.parseAccountChannels(Innertube.accountsList())
        }.onFailure { Log.w(TAG, "accounts_list unavailable: ${it.message}") }
            .getOrNull()
            .orEmpty()
        if (viaInnertube.isNotEmpty()) return@call viaInnertube
        InnertubeParser.parseAccountChannels(Innertube.accountSwitcher())
    }

    /**
     * The whole library in one shot — requires a signed-in session.
     *
     * YouTube Music has no single "my library" feed: Liked Music is the `LM`
     * auto-playlist, the songs added to the library are a separate feed, and
     * every saved collection has its own browse id. They're fetched in
     * parallel and a feed that fails or is simply empty (a fresh account has
     * no saved albums) is dropped rather than failing the whole page.
     */
    suspend fun library(): Result<LibraryPage> = callDeduped("library", "library") {
        coroutineScope {
            // Liked Music is read one page at a time. The first page is what
            // the Library tab needs to fill and is published straight away;
            // the rest of the collection is synced into LikeState in the
            // background, so a liked track past the first page still reads as
            // liked without holding this page open behind the whole list —
            // see [syncLikedMusic] and MainViewModel's fetchLibrary.
            val liked = async { browseSongs(LIKED_MUSIC).getOrNull() }
            val added = async { runCatching { songsPaged(LIBRARY_SONGS) }.getOrDefault(emptyList()) }
            val feedPermits = Semaphore(3)
            val shelves = LIBRARY_FEEDS
                .map { (title, browseId) ->
                    async {
                        feedPermits.withPermit {
                            HomeShelf(title, runCatching { libraryItemsPaged(browseId) }.getOrDefault(emptyList()))
                        }
                    }
                }
                .awaitAll()
                .filter { it.items.isNotEmpty() }

            val likedPage = liked.await()
            val likedSongs = likedPage?.songs.orEmpty()
            val likedIds = likedSongs.mapTo(HashSet()) { it.videoId }
            LikeState.seedLiked(likedIds)
            LibraryPage(
                likedSongs = likedSongs,
                // Thumbs-up'd tracks are also in the library feed; only what
                // the "Liked Music" list doesn't already cover is worth a
                // second section.
                librarySongs = added.await().filterNot { it.videoId in likedIds },
                shelves = shelves,
                likedContinuation = likedPage?.continuation,
            )
        }
    }

    /**
     * Finishes syncing the liked collection into [LikeState], following
     * [firstToken] page by page until the feed runs dry.
     *
     * Unlike [songsPaged]'s [MAX_PAGES], this is deliberately unbounded: it
     * seeds only video ids (not the full [Song]s), so syncing a long Liked
     * Music library stays cheap, and stopping at a page cap would leave every
     * liked track past that page reading as "not liked" — the very symptom
     * #219 reported.
     *
     * [loadNext] is injectable so the pagination loop is unit-testable; the
     * default reads through [moreSongs] and stops on a failed page rather
     * than surfacing an error for a background sync. Cancellation is
     * cooperative and the caller (a ViewModel scope in the app) decides when
     * this outlives its usefulness.
     *
     * Guards only against a token repeating — a page pointing back at one
     * already read, which would otherwise spin forever — rather than a page
     * count, since a genuinely large library is exactly what this exists to
     * keep reading.
     */
    suspend fun syncLikedMusic(
        firstToken: String?,
        loadNext: suspend (String) -> SongPage? = { moreSongs(it).getOrNull() },
    ) {
        if (firstToken == null) return
        val seen = HashSet<String>()
        var next: String? = firstToken
        var pageCount = 0
        var emptyStreak = 0
        while (next != null && pageCount < MAX_CONTINUATION_PAGES && seen.add(next)) {
            if (pageCount > 0) {
                delay(Random.nextLong(CONTINUATION_JITTER_MIN_MS, CONTINUATION_JITTER_MAX_MS))
            }
            val page = loadNext(next) ?: return
            pageCount += 1
            if (page.songs.isEmpty()) {
                emptyStreak += 1
                if (emptyStreak >= 2) return
            } else {
                emptyStreak = 0
                LikeState.seedLiked(page.songs.mapTo(HashSet()) { it.videoId })
            }
            next = page.continuation
        }
    }

    /** One page of a YouTube Music Up Next / radio queue. */
    data class RadioPage(
        val songs: List<Song>,
        val continuation: String? = null,
    )

    /**
     * What YouTube Music would play on after [videoId] (or from a [continuation] token).
     * Feeds AutoPlay; when [useYtmAlgorithm] is true, resolves YouTube Music's own
     * automix endpoint (`automixPreviewVideoRenderer`) for normal single-song playback
     * while still honoring the user's independent [AiMusicFilter] toggle.
     */
    suspend fun radioPage(
        videoId: String? = null,
        playlistId: String? = null,
        continuation: String? = null,
        useYtmAlgorithm: Boolean = false,
    ): Result<RadioPage> = call("radio:${continuation ?: playlistId ?: videoId.orEmpty()}:$useYtmAlgorithm") {
        val response = when {
            !useYtmAlgorithm -> Innertube.next(
                videoId = videoId,
                playlistId = playlistId,
                continuation = continuation,
            )
            continuation != null -> Innertube.next(
                continuation = continuation,
                enablePersistentPlaylistPanel = true,
                tunerSettingValue = "AUTOMIX_SETTING_NORMAL",
            )
            playlistId != null || videoId == null -> Innertube.next(
                videoId = videoId,
                playlistId = playlistId,
                enablePersistentPlaylistPanel = true,
                tunerSettingValue = "AUTOMIX_SETTING_NORMAL",
            )
            else -> {
                val seedResponse = Innertube.next(
                    videoId = videoId,
                    includeDefaultPlaylistFallback = false,
                    enablePersistentPlaylistPanel = true,
                    tunerSettingValue = "AUTOMIX_SETTING_NORMAL",
                )
                val seedQueue = InnertubeParser.parseWatchQueue(seedResponse)
                val automix = InnertubeParser.parseWatchAutomixEndpoint(seedResponse)
                when {
                    seedQueue.size > 1 -> seedResponse
                    automix != null -> Innertube.next(
                        videoId = videoId,
                        playlistId = automix.playlistId,
                        params = automix.params,
                        enablePersistentPlaylistPanel = true,
                        tunerSettingValue = "AUTOMIX_SETTING_NORMAL",
                    )
                    else -> Innertube.next(
                        videoId = videoId,
                        playlistId = "RDAMVM$videoId",
                        params = "wAEB",
                        enablePersistentPlaylistPanel = true,
                        tunerSettingValue = "AUTOMIX_SETTING_NORMAL",
                    )
                }
            }
        }
        val parsed = InnertubeParser.parseWatchQueue(response)
        val songs = AiMusicFilter.songs(parsed, keepVideoId = videoId)
        RadioPage(
            songs = songs,
            continuation = InnertubeParser.parseWatchContinuation(response),
        )
    }

    /**
     * What YouTube Music would play on after [videoId]. Feeds AutoPlay; the
     * seed track itself comes back first, so callers filter what they have.
     */
    suspend fun radio(videoId: String): Result<List<Song>> =
        radioPage(videoId = videoId).map { it.songs }

    /**
     * The page of the artist called exactly [name], or null when there is none.
     *
     * YouTube does not link every credited artist. On a real two-artist track
     * the byline and even the album header linked only the first name, so
     * there is no channel behind the second name anywhere in the response. A
     * name is all that is left, and the first search hit for one is not it: ask
     * for `2115` and the results are White 2115, Bedoes 2115, Blacha 2115 and
     * Kuqe 2115, four different people.
     *
     * So a hit is accepted only when its own title is the name asked for. That
     * one rule is the whole of the safety here: `Monday Waxie` finds its page,
     * and `2115` finds nothing and opens nothing rather than somebody else.
     * Asking for `Mate` can land on either of two artists of that name, which
     * is the honest answer to an ambiguous question rather than a wrong one.
     */
    suspend fun findArtistPageId(name: String): Result<String?> = call("artistByName:$name") {
        if (normalizedArtistName(name).isEmpty()) return@call null
        val filter = SearchFilter.ARTISTS
        InnertubeParser.parseSearchPage(Innertube.search(name, filter.params)).rows
            .filterIsInstance<SearchResult.Browse>()
            .map { it.item }
            .firstOrNull { it.type == BrowseType.ARTIST && isExactArtistMatch(it.title, name) }
            ?.browseId
    }

    /**
     * The artist and album pages a track links out to.
     *
     * Search rows carry them, but home cards and anything already sitting in a
     * queue often don't — and the credits in the player have to lead somewhere
     * either way. A track's own watch queue entry always names both.
     */
    suspend fun trackLinks(videoId: String): Result<Song> = call("links:$videoId") {
        InnertubeParser.parseWatchQueue(Innertube.next(videoId))
            .firstOrNull { it.videoId == videoId }
            ?: error("no watch entry for $videoId")
    }

    /**
     * One page of a browse feed's tracks, and the token for the page after
     * it — null once there is nothing more. [suggested] is only ever
     * non-empty for a playlist page — see [InnertubeParser.parsePlaylistShelf].
     */
    data class SongPage(
        val songs: List<Song>,
        val continuation: String?,
        val suggested: List<Song> = emptyList(),
        /**
         * Whether the release this page describes is in the library. Only the
         * first page can answer — a continuation carries rows and nothing else
         * — so it is null from [moreSongs] and must not overwrite what
         * [browseSongs] already established.
         */
        val library: LibraryState? = null,
        /**
         * Whether this page's playlist is one the account made rather than one
         * it saved — see [InnertubeParser.parsePlaylistOwned]. Null for an
         * album, a continuation, or a page that doesn't say.
         */
        val owned: Boolean? = null,
        /**
         * What the page calls itself — only needed by callers that opened it
         * with nothing but a browse id, i.e. a tapped link. Null on a
         * continuation, which carries rows and no header.
         */
        val header: InnertubeParser.BrowseHeader? = null,
        /**
         * The editorial blurb YouTube Music writes for the release, when it
         * has one — see [InnertubeParser.parseDescription]. Null from a
         * continuation, same as [header].
         */
        val description: String? = null,
    )

    /**
     * The first page of an album/playlist's tracks, and nothing more.
     *
     * Deliberately not the whole list. Following every continuation before
     * returning meant a long playlist spent up to ten round trips showing a
     * spinner, when every row needed to fill the first screenful was in the
     * first response. The rest arrives behind a page that is by then already
     * being read — see [moreSongs].
     */
    suspend fun browseSongs(browseId: String): Result<SongPage> = callDeduped("browse:$browseId", "browse:$browseId") {
        val isRadioMix = browseId.startsWith("RD") || browseId.startsWith("VLRD")
        val isSongRadio = browseId.startsWith("RDAMVM") || browseId.startsWith("VLRDAMVM")
        // Radio mixes based on a specific song (RDAMVM) have no /browse endpoint in YouTube Music.
        // For other IDs, attempt /browse safely without letting an HTTP 400 error crash the call.
        val response = if (isSongRadio) {
            null
        } else {
            runCatching { Innertube.browse(browseId) }.getOrNull()
        }

        val initialPage = when {
            response == null -> SongPage(songs = emptyList(), continuation = null)
            browseId.startsWith("MPREb") -> albumPageOf(response)
            else -> pageOf(response)
        }

        val page = if (isRadioMix && initialPage.songs.isEmpty()) {
            val cleanId = browseId.removePrefix("VL")
            val rawVid = cleanId.removePrefix("RDAMVM")
            val validVid = rawVid.takeIf { cleanId.startsWith("RDAMVM") && it.length == 11 && !it.startsWith("RD") }

            var radioSongs = runCatching {
                InnertubeParser.parseWatchQueue(
                    Innertube.next(
                        videoId = validVid,
                        playlistId = cleanId,
                    ),
                )
            }.getOrElse { emptyList() }

            if (radioSongs.isEmpty() && validVid != null) {
                radioSongs = runCatching {
                    InnertubeParser.parseWatchQueue(Innertube.next(videoId = validVid))
                }.getOrElse { emptyList() }
            }

            initialPage.copy(
                songs = radioSongs,
                header = initialPage.header ?: InnertubeParser.BrowseHeader(
                    title = "Mix",
                    subtitle = "YouTube Music Mix",
                    thumbnailUrl = radioSongs.firstOrNull()?.thumbnailUrl,
                ),
            )
        } else {
            initialPage
        }
        // Only a playlist has an owner in the sense that matters — see
        // parsePlaylistOwned — and only its own first response can be asked.
        val finalized = if (!browseId.startsWith("VL") || response == null) page
        else page.copy(owned = InnertubeParser.parsePlaylistOwned(response))
        finalized.withoutAiMusic(browseId)
    }

    /**
     * "Hide AI music" on a page of songs: YouTube's suggestions under a playlist
     * always, and the rows themselves on a YouTube mix (`RD` / `VLRD`). Albums
     * and user playlists stay intact.
     */
    private fun SongPage.withoutAiMusic(browseId: String?): SongPage {
        if (!AiMusicFilter.active) return this
        val isEndlessMix = browseId != null && (browseId.startsWith("RD") || browseId.startsWith("VLRD"))
        return copy(
            songs = if (isEndlessMix) AiMusicFilter.songs(songs) else songs,
            suggested = AiMusicFilter.songs(suggested),
        )
    }

    /**
     * Joins an album's metadata page to its authoritative track listing.
     *
     * Catalogue album pages sometimes carry only a handful of preview rows.
     * Their header play action names a backing playlist containing every track,
     * so read songs and pagination from there while retaining the richer album
     * header and controls from the original response.
     */
    private suspend fun albumPageOf(albumResponse: JsonObject): SongPage {
        val metadata = pageOf(albumResponse)
        val playlistId = InnertubeParser.parseAlbumPlaylistId(albumResponse) ?: return metadata
        val tracks = pageOf(Innertube.browse("VL${playlistId.removePrefix("VL")}"))
        return tracks.copy(
            library = metadata.library,
            header = metadata.header,
            description = metadata.description,
        )
    }

    private val showByToken = ConcurrentHashMap<String, String>()

    /** The page [SongPage.continuation] points at. */
    suspend fun moreSongs(token: String): Result<SongPage> = callDeduped("browse:more:$token", "browse:more") {
        val show = showByToken.remove(token)
        pageOf(Innertube.browseContinuation(token), show).withoutAiMusic(null)
    }

    /**
     * Whether [browseId] is a playlist the account made — see
     * [InnertubeParser.parsePlaylistOwned].
     *
     * The same question [browseSongs] answers on the way past, asked on its own
     * by whatever needs it without a page open: holding a playlist card offers
     * Rename and Delete, and the card itself cannot say whether either applies.
     * The rows it fetches are thrown away, which is the price of one request for
     * a menu that would otherwise have to guess.
     */
    suspend fun playlistOwned(browseId: String): Result<Boolean?> = call("owner:$browseId") {
        InnertubeParser.parsePlaylistOwned(Innertube.browse(browseId))
    }

    private fun pageOf(response: JsonObject, show: String? = null): SongPage {
        val library = InnertubeParser.parseLibraryState(response)
        val header = InnertubeParser.parseBrowseHeader(response)
        // A playlist page is scoped to its own shelf so its "Suggested
        // tracks" never read as songs the user added — see
        // parsePlaylistShelf. Anything else (album, library, history) has no
        // such shelf, and falls back to the layout-agnostic walk.
        InnertubeParser.parsePlaylistShelf(response)?.let { shelf ->
            return SongPage(shelf.songs, shelf.continuation, shelf.suggested, library, header = header)
        }
        val podcast = InnertubeParser.podcastShow(response) ?: show
        val continuation = InnertubeParser.continuationToken(response)
        if (podcast != null && continuation != null) showByToken[continuation] = podcast
        return SongPage(
            // One response can name the same track twice — an album page that
            // also carries a "you might also like" shelf, say. Collecting into a
            // map used to take care of that; paging by hand means saying so.
            songs = InnertubeParser.collectSongsDeep(response, podcast).distinctBy { it.videoId },
            continuation = continuation,
            library = library,
            header = header,
            description = InnertubeParser.parseDescription(response),
        )
    }

    /**
     * The complete track listing behind an album or playlist browse id.
     *
     * The whole list rather than [browseSongs]' first page, because the callers
     * are the ones that act on all of it at once — "Add to queue" on a card
     * whose page was never opened. Queueing the first hundred rows of a
     * three-hundred-track playlist and calling it the playlist would be a
     * quieter kind of wrong than failing outright.
     *
     * Takes as long as the list is long — see [songsPaged].
     */
    suspend fun allSongs(browseId: String, requireComplete: Boolean = false): Result<List<Song>> = call("all:$browseId") {
        songsPaged(browseId, requireComplete).ifEmpty { error("No tracks here") }
    }

    /**
     * Every track behind a browse id, following continuations.
     *
     * A playlist page returns its first ~100 rows and a token for the rest, so
     * a long list otherwise arrives silently truncated. Capped at
     * [MAX_PAGES] so a runaway feed can't hold the UI open forever, and a
     * failed page keeps whatever was already collected.
     *
     * Holds its caller until the last page lands, so it belongs behind things
     * nobody is watching — the library sync, an artist's back catalogue. For
     * anything a screen is waiting on, use [browseSongs] and [moreSongs].
     */
    private suspend fun songsPaged(browseId: String, requireComplete: Boolean = false): List<Song> {
        val out = LinkedHashMap<Pair<String, String?>, Song>()
        val seenTokens = HashSet<String>()
        var response = Innertube.browse(browseId)
        if (browseId.startsWith("MPREb")) {
            InnertubeParser.parseAlbumPlaylistId(response)?.let { playlistId ->
                response = Innertube.browse("VL${playlistId.removePrefix("VL")}")
            }
        }
        var page = 1
        val show = InnertubeParser.podcastShow(response)
        while (true) {
            // Same shelf-scoping as pageOf: a playlist (Liked Music and the
            // Library Songs auto-playlist included) is read from its own
            // shelf so a trailing "Suggested tracks" shelf never joins in.
            val shelf = InnertubeParser.parsePlaylistShelf(response)
            (shelf?.songs ?: InnertubeParser.collectSongsDeep(response, show)).forEach {
                out[it.videoId to it.setVideoId.takeIf { shelf != null }] = it
            }
            val token = shelf?.continuation ?: InnertubeParser.continuationToken(response)
            if (token == null || !seenTokens.add(token)) break
            if (page++ >= MAX_PAGES) {
                check(!requireComplete) { "Could not load every track in $browseId" }
                break
            }
            delay(Random.nextLong(CONTINUATION_JITTER_MIN_MS, CONTINUATION_JITTER_MAX_MS))
            response = if (requireComplete) {
                Innertube.browseContinuation(token)
            } else {
                runCatching { Innertube.browseContinuation(token) }.getOrNull() ?: break
            }
        }
        return out.values.toList()
    }

    /**
     * Every saved library card behind a feed browse id, following continuations.
     *
     * The library shelves are capped by YouTube's first page just like search:
     * playlists, albums and artists often stop at about twenty-five rows unless
     * their feed continuation is followed. These are background library loads,
     * so collecting the full bounded set before publishing is preferable to a
     * shelf that looks complete and silently is not.
     */
    private suspend fun itemsPaged(browseId: String, params: String? = null): List<ShelfItem> {
        val out = LinkedHashMap<String, ShelfItem>()
        val seenTokens = HashSet<String>()
        var response = Innertube.browse(browseId, params)
        var page = 1
        while (true) {
            val parsed = InnertubeParser.parseLibraryItemPage(response)
            parsed.items.forEach { item ->
                val key = item.browseId ?: item.videoId ?: "${item.title}\n${item.subtitle}"
                out.putIfAbsent(key, item)
            }
            val token = parsed.continuation ?: break
            if (!seenTokens.add(token) || page++ >= MAX_PAGES) break
            delay(Random.nextLong(CONTINUATION_JITTER_MIN_MS, CONTINUATION_JITTER_MAX_MS))
            response = runCatching { Innertube.browseContinuation(token) }.getOrNull() ?: break
        }
        return out.values.toList()
    }

    private suspend fun libraryItemsPaged(browseId: String): List<ShelfItem> = itemsPaged(browseId, null)

    private const val PODCASTS_CHIP_PARAMS = "ggMGSgQIDBAD"
    private const val PODCASTS_SEARCH_PARAMS = "EgWKAQJQAWoKEAkQChAFEAMQBA=="
    private const val EPISODES_SEARCH_PARAMS = "EgWKAQJIAWoKEAkQChAFEAMQBA=="
    private const val NEW_EPISODES = "VLRDPN"
    private const val LIBRARY_PODCASTS = "FEmusic_library_non_music_audio_list"

    const val MAX_PAGES = 10
    const val MAX_CONTINUATION_PAGES = 100
    private const val CONTINUATION_JITTER_MIN_MS = 80L
    private const val CONTINUATION_JITTER_MAX_MS = 180L

    /**
     * Liked Music: the `LM` auto-playlist, addressed as a playlist browse id.
     * Public because it is also the page a track has to disappear from the
     * moment it stops being liked — see MainViewModel's `dropFromLikedLists`.
     */
    const val LIKED_MUSIC = "VLLM"

    /** Songs explicitly added to the library — distinct from Liked Music. */
    private const val LIBRARY_SONGS = "FEmusic_liked_videos"

    /** Saved and own playlists; also what the "add to playlist" picker lists. */
    private const val LIBRARY_PLAYLISTS = "FEmusic_liked_playlists"

    /**
     * What the playlists shelf is called in a [LibraryPage].
     *
     * Coined here, and named here rather than spelt out at each use, because it
     * is the only shelf in the library anything else looks for by name: it is
     * the one the create tile leads (see LibraryScreen) and the one a rename or
     * a delete has to reach into (see MainViewModel's `editPlaylistShelf`).
     * Three copies of a bare "Playlists" is three places a retitling silently
     * turns those features off.
     */
    const val PLAYLISTS_SHELF = "Playlists"

    private val LIBRARY_FEEDS = listOf(
        PLAYLISTS_SHELF to LIBRARY_PLAYLISTS,
        "Albums" to "FEmusic_liked_albums",
        "Artists" to "FEmusic_library_corpus_track_artists",
        "Subscriptions" to "FEmusic_library_corpus_artists",
        "Podcasts" to "FEmusic_library_non_music_audio_list",
    )

    // ---- Writes -------------------------------------------------------------

    /**
     * The account's own state for one track — rating and library membership.
     *
     * Deliberately a lookup rather than something cached with the [Song]: a
     * track reaching the player through the queue has been round-tripped
     * through a MediaItem, which carries an id and little else, and the
     * feedback tokens are per-row anyway. Fetched when a menu is opened, which
     * is the only moment the answer is looked at.
     */
    suspend fun songMenu(videoId: String): Result<SongMenu> = call("menu:$videoId") {
        InnertubeParser.parseSongMenu(Innertube.next(videoId), videoId)
            ?: error("no menu for $videoId")
    }

    suspend fun rate(videoId: String, status: LikeStatus): Result<Unit> =
        call("rate:$videoId") { Innertube.rate(videoId, status) }

    /** Adds or removes a track from the library; [token] says which. */
    suspend fun setLibraryStatus(token: String): Result<Unit> =
        call("library:feedback") { Innertube.sendFeedback(token) }

    /**
     * Saves an album or playlist to the library, or removes it. [playlistId] is
     * the one the page named — see [LibraryState].
     */
    /**
     * Whether the release at [browseId] is in the library, and the playlist that
     * saving it acts on — read off the release's own page, since a card that
     * only knows the browse id has neither. Null where the page offers no save
     * button (a signed-out response, or a release YouTube marks unsaveable).
     */
    suspend fun releaseLibraryState(browseId: String): Result<LibraryState?> =
        call("library-state:$browseId") { InnertubeParser.parseLibraryState(Innertube.browse(browseId)) }

    suspend fun setSaved(playlistId: String, saved: Boolean): Result<Unit> =
        call("library:$playlistId") { Innertube.ratePlaylist(playlistId, saved) }

    /**
     * Subscribes to an artist's channel, or unsubscribes. [channelId] is the one
     * the page's own subscribe button named — see
     * [com.music.bitchord.data.model.SubscriptionState].
     */
    suspend fun setSubscribed(channelId: String, subscribed: Boolean): Result<Unit> =
        call("subscription:$channelId") { Innertube.setSubscribed(channelId, subscribed) }

    /**
     * The playlists a track can be added to. Paged because accounts with long
     * playlist collections otherwise lose everything past YouTube's first
     * library-feed response.
     */
    suspend fun userPlaylists(): Result<List<UserPlaylist>> = call("playlists") {
        InnertubeParser.parseUserPlaylists(libraryItemsPaged(LIBRARY_PLAYLISTS))
    }

    /**
     * All playlists in user library (including Liked Music and saved playlists).
     */
    suspend fun libraryPlaylists(): Result<List<ShelfItem>> = call("libraryPlaylists") {
        InnertubeParser.parseLibraryItems(Innertube.browse(LIBRARY_PLAYLISTS))
    }

    /** Creates a playlist, optionally seeded with [videoIds]; returns its id. */
    suspend fun createPlaylist(
        title: String,
        privacy: PlaylistPrivacy,
        videoIds: List<String> = emptyList(),
        canCreate: (() -> Boolean)? = null,
    ): Result<String> = call("playlist:create") {
        Innertube.createPlaylist(title, privacy, videoIds = videoIds, canCreate = canCreate)
    }

    /**
     * Adds tracks to a playlist. Succeeds with the per-entry ids YouTube minted
     * for them — see [Innertube.addToPlaylist]. A caller with nothing on screen
     * to update can ignore the map; one splicing the row into a playlist it is
     * looking at needs it for the row's "remove".
     */
    suspend fun addToPlaylist(
        playlistId: String,
        videoIds: List<String>,
        canRequest: (() -> Boolean)? = null,
    ): Result<Map<String, String>> =
        call("playlist:add") { Innertube.addToPlaylist(playlistId, videoIds, canRequest) }

    /** [entries] are (setVideoId, videoId) pairs — see [Song.setVideoId]. */
    suspend fun removeFromPlaylist(
        playlistId: String,
        entries: List<Pair<String, String>>,
        canRequest: (() -> Boolean)? = null,
    ): Result<Unit> = call("playlist:remove") {
        Innertube.removeFromPlaylist(playlistId, entries, canRequest)
    }

    /**
     * Queries which of the user's playlists currently contain [videoId].
     */
    suspend fun getPlaylistsContainingSong(videoId: String): Result<Set<String>> =
        getPlaylistMembership(videoId).map { rows -> rows.filterValues { it }.keys }

    suspend fun getPlaylistMembership(
        videoId: String,
        canRequest: (() -> Boolean)? = null,
    ): Result<Map<String, Boolean>> = call("playlist:membership:$videoId") {
        val destinations = Innertube.getPlaylistMembership(videoId, canRequest)
        val permits = Semaphore(2)
        coroutineScope {
            destinations.entries.mapIndexed { index, (id, selected) ->
                async {
                    val present = selected ?: permits.withPermit {
                        if (index > 0) delay(Random.nextLong(40L, 100L))
                        completePlaylistTracks("VL$id", canRequest).getOrNull()?.any { it.videoId == videoId }
                    }
                    present?.let { id to it }
                }
            }.awaitAll().filterNotNull().toMap().also {
                check(destinations.isEmpty() || it.isNotEmpty()) { "Could not confirm playlist membership" }
            }
        }
    }

    /** Reads the playlist's own tracks, including empty playlists, or fails on an incomplete result. */
    suspend fun completePlaylistTracks(
        browseId: String,
        canRequest: (() -> Boolean)? = null,
    ): Result<List<Song>> = call("playlist:complete:$browseId") {
        val songs = mutableListOf<Song>()
        val seenTokens = mutableSetOf<String>()
        var response = Innertube.browse(browseId, canRequest = canRequest)
        while (true) {
            val page = InnertubeParser.parsePlaylistShelf(response, playlistContinuation = seenTokens.isNotEmpty())
            if (page?.endsWithSuggestions == true) break
            check(page != null && page.hasTrackShelf && !page.hasUnparsedTracks) {
                "Could not confirm every track in $browseId"
            }
            songs += page.trackOccurrences
            val token = page.continuation ?: break
            check(seenTokens.size < MAX_PAGES - 1 && seenTokens.add(token)) { "Incomplete playlist $browseId" }
            delay(Random.nextLong(CONTINUATION_JITTER_MIN_MS, CONTINUATION_JITTER_MAX_MS))
            response = Innertube.browseContinuation(token, canRequest)
        }
        check(canRequest?.invoke() != false) { "The active YouTube Music profile changed" }
        songs
    }

    /**
     * A playlist's entries in their current order, every page of them, for
     * rearranging.
     *
     * Fetched fresh rather than read off the open page, because a reorder is
     * sent as moves relative to neighbours (see [playlistMoves]) and a list
     * that stops short of the end — the open page while it is still filling
     * in — would send the last row it has "to the end" past rows it never saw.
     * Fails when an entry comes back without the set-video-id a move has to
     * name, rather than offering to reorder something it can't.
     */
    suspend fun playlistEntries(browseId: String): Result<List<Song>> = callDeduped("entries:$browseId", "entries:$browseId") {
        val out = LinkedHashMap<String, Song>()
        val seenTokens = HashSet<String>()
        var response = Innertube.browse(browseId)
        var page = 1
        while (true) {
            val shelf = InnertubeParser.parsePlaylistShelf(response) ?: break
            shelf.songs.forEach { song ->
                val setVideoId = song.setVideoId ?: error("playlist entry without an id")
                out.putIfAbsent(setVideoId, song)
            }
            val token = shelf.continuation ?: break
            // Same cap as [songsPaged] — a playlist past it can't be listed
            // whole, and a partial list can't be reordered safely.
            if (!seenTokens.add(token) || page++ >= MAX_PAGES) error("playlist too long to reorder")
            delay(Random.nextLong(CONTINUATION_JITTER_MIN_MS, CONTINUATION_JITTER_MAX_MS))
            response = Innertube.browseContinuation(token)
        }
        out.values.toList()
    }

    /**
     * Rearranges a playlist from [current] to [target], both its entries'
     * set-video-ids — see [playlistMoves]. Sent in batches so a large
     * rearrangement doesn't become one oversized request.
     */
    suspend fun reorderPlaylist(
        playlistId: String,
        current: List<String>,
        target: List<String>,
    ): Result<Unit> = call("playlist:reorder") {
        playlistMoves(current, target).chunked(MOVE_BATCH).forEach { batch ->
            Innertube.movePlaylistItems(playlistId, batch)
        }
    }

    private const val MOVE_BATCH = 50

    suspend fun renamePlaylist(playlistId: String, title: String): Result<Unit> =
        call("playlist:rename") { Innertube.renamePlaylist(playlistId, title) }

    suspend fun deletePlaylist(playlistId: String): Result<Unit> =
        call("playlist:delete") { Innertube.deletePlaylist(playlistId) }

    /**
     * Artist page. The landing page only lists ~5 songs, so the linked
     * "Top songs" playlist is fetched to fill the list out, and any linked
     * full release shelves (Albums, Singles & EPs) are fetched to populate
     * their complete discography.
     */
    suspend fun artistPage(browseId: String): Result<ArtistPage> = callDeduped("artist:$browseId", "artist:$browseId") {
        val page = InnertubeParser.parseArtistPage(Innertube.browse(browseId))
        val shelfPermits = Semaphore(2)
        coroutineScope {
            val fullSongsDeferred = async {
                page.moreSongsBrowseId?.let { playlistId ->
                    runCatching { songsPaged(playlistId) }.getOrNull()
                }
            }
            val shelvesDeferred = page.sections.map { shelf ->
                async {
                    val moreBrowseId = shelf.moreBrowseId
                    if (moreBrowseId != null) {
                        val fullItems = shelfPermits.withPermit {
                            runCatching {
                                itemsPaged(moreBrowseId, shelf.moreParams)
                            }.getOrNull()
                        }
                        if (!fullItems.isNullOrEmpty()) {
                            shelf.copy(items = fullItems)
                        } else {
                            shelf
                        }
                    } else {
                        shelf
                    }
                }
            }
            val fullSongs = fullSongsDeferred.await()
            val fullShelves = shelvesDeferred.awaitAll()
            val resolvedSongs = if (!fullSongs.isNullOrEmpty()) fullSongs else page.songs
            page.copy(songs = resolvedSongs, sections = fullShelves)
        }
    }

    private class InFlightCall(
        val deferred: Deferred<Result<Any?>>,
        var waiters: Int = 1,
    )

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlightLock = Any()
    private val inFlightCalls = HashMap<String, InFlightCall>()

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T> callDeduped(
        dedupeKey: String,
        label: String,
        block: suspend () -> T,
    ): Result<T> {
        var createdNew = false
        val entry = synchronized(inFlightLock) {
            val existing = inFlightCalls[dedupeKey]
            if (existing != null && existing.deferred.isActive) {
                existing.waiters += 1
                existing
            } else {
                createdNew = true
                val fresh = InFlightCall(
                    deferred = repoScope.async(start = CoroutineStart.LAZY) {
                        call(label, block) as Result<Any?>
                    },
                )
                inFlightCalls[dedupeKey] = fresh
                fresh
            }
        }
        if (createdNew) {
            entry.deferred.invokeOnCompletion {
                synchronized(inFlightLock) {
                    if (inFlightCalls[dedupeKey] === entry) {
                        inFlightCalls.remove(dedupeKey)
                    }
                }
            }
            entry.deferred.start()
        }
        return try {
            entry.deferred.await() as Result<T>
        } finally {
            synchronized(inFlightLock) {
                entry.waiters -= 1
                if (entry.waiters <= 0) {
                    if (inFlightCalls[dedupeKey] === entry) {
                        inFlightCalls.remove(dedupeKey)
                    }
                    if (entry.deferred.isActive) {
                        entry.deferred.cancel()
                    }
                }
            }
        }
    }

    private suspend fun <T> call(label: String, block: suspend () -> T): Result<T> =
        withContext(Dispatchers.IO) {
            runCatching { block() }.recoverCatching { failure ->
                // Context cookies can rotate while a process is alive. Refresh
                // once and retry; never loop or silently sign the listener out.
                if (Innertube.isRateLimitedError(failure)) throw failure
                val rejected = failure.message?.contains("401") == true ||
                    failure.message?.contains("403") == true ||
                    failure.message?.contains("rejected", true) == true
                if (!rejected || Innertube.cookie == null) throw failure
                Log.w(TAG, "$label rejected; refreshing active session context once")
                Innertube.refreshSessionScope()
                block()
            }
                // runCatching catches Throwable, cancellation included, which
                // would turn "the user typed another letter" into a failed
                // Result and put the abandoned request's error on screen.
                // Cancellation isn't this call's to answer for.
                .onFailure { if (it is CancellationException) throw it }
                .onSuccess { Log.d(TAG, "$label ok") }
                .onFailure { Log.w(TAG, "$label failed: ${it.message}") }
        }

    /** Personalised "Mixed for you" playlists (Supermix, My Mix 1..7, mood mixes). */
    suspend fun mixedForYou(language: String? = null): Result<List<ShelfItem>> = call("explore:mixedForYou") {
        AiMusicFilter.items(
            InnertubeParser.parseTwoRowItemsDeep(Innertube.browse("FEmusic_mixed_for_you", language = language)),
        )
    }

    /**
     * Fetches personalised mixes paired with English titles so Radio grouping stays
     * consistent even when YouTube localises the visible mix names.
     */
    suspend fun mixedForYouKeyed(): Result<List<KeyedMix>> = call("explore:mixedForYouKeyed") {
        val localized = AiMusicFilter.items(
            InnertubeParser.parseTwoRowItemsDeep(
                Innertube.browse("FEmusic_mixed_for_you"),
            ),
        )
        if (Innertube.currentLanguage.startsWith("en", ignoreCase = true) || localized.isEmpty()) {
            return@call localized.map { KeyedMix(it, it.title) }
        }
        val englishById = runCatching {
            InnertubeParser.parseTwoRowItemsDeep(
                Innertube.browse("FEmusic_mixed_for_you", language = "en"),
            )
        }.getOrNull()
            .orEmpty()
            .mapNotNull { item -> item.browseId?.let { it to item.title } }
            .toMap()
        localized.map { item ->
            KeyedMix(item, item.browseId?.let(englishById::get) ?: item.title)
        }
    }

    /**
     * Signed-out Radio fallback: public mood playlists grouped under Sleep, Energy,
     * Chill, and Focus from YouTube Music's mood category pages.
     */
    suspend fun publicMoodMixShelves(): Result<List<HomeShelf>> = call("explore:publicMoodMixes") {
        val moodSpecs = listOf(
            "Sleep" to "ggMPOg1uX1MxaFQ3Z0JMZkN4",
            "Energy" to "ggMPOg1uX2lRZUZiMnNrQnJW",
            "Chill" to "ggMPOg1uX1JOQWZFeDByc2Jm",
            "Focus" to "ggMPOg1uX0NvNGNhWThMYWRh",
        )
        coroutineScope {
            moodSpecs.map { (title, params) ->
                async {
                    val shelves = moodGenreShelves("FEmusic_moods_and_genres_category", params)
                        .getOrNull()
                        .orEmpty()
                    val playlists = shelves.asSequence()
                        .flatMap { it.items.asSequence() }
                        .filter { !it.browseId.isNullOrBlank() }
                        .distinctBy { it.browseId ?: it.title }
                        .take(12)
                        .toList()
                    if (playlists.isEmpty()) null
                    else HomeShelf(title = title, items = playlists, subtitle = "")
                }
            }.awaitAll().filterNotNull()
        }
    }

    private val COMPILATION_KEYWORDS = listOf(
        "billboard",
        "hot 100",
        "top 100",
        "top 50",
        "top 40",
        "spotify hits",
        "pop song live",
        "pop songs 20",
        "best songs 20",
        "hits 202",
        "top hits 20",
        "various artists",
        "nonstop hits",
        "tiktok",
    )

    private val LEADING_LIVE_PREFIX_REGEX = Regex(
        "^(?:[^\\p{L}\\p{N}]|(?:live|on\\s+air|24/7|🔴)\\b)+\\s*[:\\-–|•]*\\s*",
        RegexOption.IGNORE_CASE,
    )
}
