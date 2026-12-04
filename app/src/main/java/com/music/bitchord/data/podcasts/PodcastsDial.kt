package com.music.bitchord.data.podcasts

import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.isPodcastShow

/** Feed state for the Podcasts surface. */
data class PodcastsFeed(
    val picks: List<ShelfItem>,
    val forYou: HomeShelf?,
    val shelves: List<HomeShelf>,
    val landing: List<HomeShelf>,
    val continuation: String?,
    val pages: Int = 1,
    val fresh: List<FreshShow> = emptyList(),
)

data class FreshShow(val show: ShelfItem, val episodeId: String)

object PodcastShelfSlot {
    const val FRESH_SHOWS = "__podcast_fresh__"
    const val FOR_YOU = "__podcast_for_you__"
}

object PodcastsDial {
    const val MAX_PAGES = 12

    fun showShelves(shelves: List<HomeShelf>): List<HomeShelf> = shelves.mapNotNull { shelf ->
        val shows = shelf.items.filter { it.isPodcastShow }
        if (shows.isEmpty() || shelf.items.any { it.videoId != null }) null else shelf.copy(items = shows)
    }

    fun picks(home: List<HomeShelf>, landing: List<HomeShelf>): List<ShelfItem> =
        (showShelves(home) + showShelves(landing))
            .flatMap { it.items }
            .distinctBy { it.browseId }

    fun feed(
        home: List<HomeShelf>,
        continuation: String?,
        landing: List<HomeShelf>,
        fresh: List<FreshShow> = emptyList(),
    ): PodcastsFeed {
        val forYou = showShelves(home).firstOrNull() ?: showShelves(landing).firstOrNull()
        return PodcastsFeed(
            picks = picks(home, landing),
            forYou = forYou,
            shelves = playable(home),
            landing = playable(landing),
            continuation = continuation,
            fresh = fresh,
        )
    }

    fun fresh(episodes: List<Song>, followed: List<ShelfItem>, known: List<ShelfItem> = emptyList()): List<FreshShow> {
        val tiles = HashMap<String, ShelfItem>()
        (followed + known).forEach { item ->
            val id = item.browseId
            if (id != null && item.isPodcastShow) tiles.putIfAbsent(id, item)
        }
        return episodes
            .mapNotNull { song -> song.episode?.showId?.let { showId -> showId to song } }
            .distinctBy { (showId, _) -> showId }
            .filter { (_, song) -> (song.episode?.playedPercent ?: 0) == 0 }
            .map { (showId, song) ->
                FreshShow(
                    show = tiles[showId] ?: ShelfItem(song.artist, "", song.thumbnailUrl, null, showId),
                    episodeId = song.videoId,
                )
            }
    }

    fun freshShows(fresh: List<FreshShow>, playedInApp: Map<String, Int>): List<ShelfItem> =
        fresh.filter { (playedInApp[it.episodeId] ?: 0) == 0 }.map { it.show }

    fun more(feed: PodcastsFeed, shelves: List<HomeShelf>, continuation: String?): PodcastsFeed {
        val pages = feed.pages + 1
        return feed.copy(
            shelves = feed.shelves + playable(shelves),
            continuation = continuation.takeIf { pages < MAX_PAGES },
            pages = pages,
        )
    }

    private fun playable(shelves: List<HomeShelf>): List<HomeShelf> = shelves.mapNotNull { shelf ->
        val isEpisodeShelf = shelf.items.any { it.videoId != null }
        if (isEpisodeShelf) shelf.takeIf { it.items.isNotEmpty() } else showShelves(listOf(shelf)).firstOrNull()
    }

    fun shelvesUnder(feed: PodcastsFeed): List<HomeShelf> {
        val cards = feed.forYou?.title?.let(::titleKey)
        val listed = if (feed.continuation == null) feed.shelves + feed.landing else feed.shelves
        return listed.filter { titleKey(it.title) != cards }.distinctBy { titleKey(it.title) }
    }

    private fun titleKey(title: String): String = title.trim().lowercase()
}
