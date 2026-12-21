package com.music.bitchord.data

import com.music.bitchord.data.model.BrowseItem
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song

/**
 * Pure query-building, result-merging, and album-track helpers for Song Fixes searches.
 */
object SongFixSearch {

    fun songQuery(song: Song): String =
        listOf(song.title, song.artist).filter { it.isNotBlank() }.joinToString(" ")

    fun albumQuery(song: Song): String =
        listOf(song.albumName?.takeIf { it.isNotBlank() } ?: song.title, song.artist)
            .filter { it.isNotBlank() }
            .joinToString(" ")

    fun merge(query: String, songs: List<Song>, suggested: List<Song>): List<Song> {
        val seen = songs.mapTo(HashSet()) { it.videoId }
        val out = songs.toMutableList()
        val tail = mutableListOf<Song>()
        val asked = key(query)
        for (suggestion in suggested) {
            if (suggestion.isVideo || !seen.add(suggestion.videoId)) continue
            val twin = out.indexOfLast { sameSong(it, suggestion) }
            if (twin >= 0) {
                out.add(twin + 1, suggestion)
            } else {
                val title = key(baseTitle(suggestion.title))
                if (title.isNotEmpty() && asked.contains(title)) tail += suggestion
            }
        }
        return out + tail
    }

    fun songsOf(rows: List<SearchResult>): List<Song> = rows.mapNotNull {
        when (it) {
            is SearchResult.Track -> it.song
            is SearchResult.TopTrack -> it.song
            is SearchResult.Browse -> null
        }
    }.filterNot { it.isVideo }.distinctBy { it.videoId }

    fun videosOf(rows: List<SearchResult>): List<Song> = rows.mapNotNull {
        when (it) {
            is SearchResult.Track -> it.song
            is SearchResult.TopTrack -> it.song
            is SearchResult.Browse -> null
        }
    }.distinctBy { it.videoId }

    fun albumsOf(rows: List<SearchResult>): List<BrowseItem> = rows
        .filterIsInstance<SearchResult.Browse>()
        .map { it.item }
        .filter { it.type == BrowseType.ALBUM || it.browseId.startsWith(ALBUM_PREFIX) }
        .distinctBy { it.browseId }

    fun albumTrack(track: Song, album: BrowseItem, cover: String? = null): Song = track.copy(
        artist = track.artist.takeUnless { it.isBlank() } ?: albumArtist(album.subtitle).orEmpty(),
        albumName = track.albumName?.takeIf { it.isNotBlank() } ?: album.title,
        albumId = track.albumId ?: album.browseId,
        thumbnailUrl = track.thumbnailUrl ?: cover ?: album.thumbnailUrl,
    )

    fun albumArtist(subtitle: String): String? {
        val parts = subtitle.split('•', '·').map { it.trim() }
            .filter { it.isNotEmpty() && !YEAR.matches(it) }
        return if (parts.size >= 2) parts[1] else null
    }

    private const val ALBUM_PREFIX = "MPREb"
    private val YEAR = Regex("""\d{4}""")

    private fun sameSong(a: Song, b: Song): Boolean =
        key(a.title) == key(b.title) && key(a.artist) == key(b.artist)

    private fun baseTitle(title: String): String =
        title.substringBefore('(').substringBefore('[')

    private fun key(text: String): String = text.lowercase().filter { it.isLetterOrDigit() }
}
