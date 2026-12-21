package com.music.bitchord.data

import com.music.bitchord.data.model.Song
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Persisted metadata overrides (title, artist, album, cover) for local/device/uploaded tracks.
 * Supports one-tap restore to the original tags.
 */
object SongMetadataFixes {
    data class Details(
        val title: String,
        val artist: String,
        val albumName: String? = null,
        val albumId: String? = null,
        val artistId: String? = null,
        val thumbnailUrl: String? = null,
        val matchedVideoId: String? = null,
        val linkedVideoId: String? = null,
    ) {
        companion object {
            fun of(song: Song) = Details(
                title = song.title,
                artist = song.artist,
                albumName = song.albumName,
                albumId = song.albumId,
                artistId = song.artistId,
                thumbnailUrl = song.thumbnailUrl,
                matchedVideoId = song.videoId,
            )
        }
    }

    data class Fix(val details: Details, val original: Details)

    data class Change(val key: String, val details: Details)

    private val _changes = MutableSharedFlow<Change>(extraBufferCapacity = 16)
    val changes: SharedFlow<Change> = _changes

    private val _fixes = MutableStateFlow<Map<String, Fix>>(emptyMap())
    val fixes: StateFlow<Map<String, Fix>> = _fixes.asStateFlow()

    @Volatile
    var persist: ((Map<String, Fix>) -> Unit)? = null

    fun load(fixes: Map<String, Fix>) {
        _fixes.value = fixes
    }

    /**
     * Key under which [song] is fixed, or null if it is a regular YouTube Music catalogue track.
     */
    fun keyOf(song: Song): String? {
        val file = song.localUri
            ?: song.videoId.takeIf {
                it.startsWith("content://") || it.startsWith("file://") || it.startsWith("local:")
            }
        if (file != null && !song.hasYouTubeId()) return file
        return null
    }

    fun canFix(song: Song): Boolean = keyOf(song) != null

    fun fixOf(song: Song): Fix? {
        val map = _fixes.value
        if (map.isEmpty()) return null
        return song.localUri?.let(map::get) ?: map[song.videoId]
    }

    fun apply(song: Song): Song = fixOf(song)?.let { song.showing(it.details) } ?: song

    fun fix(song: Song, match: Song, linked: Boolean = false): Song? {
        val key = keyOf(song) ?: return null
        val original = _fixes.value[key]?.original ?: Details.of(song).copy(matchedVideoId = null)
        val details = Details.of(match).copy(linkedVideoId = match.videoId.takeIf { linked }).let { d ->
            if (d.thumbnailUrl == null) d.copy(thumbnailUrl = original.thumbnailUrl) else d
        }
        update { it + (key to Fix(details, original)) }
        _changes.tryEmit(Change(key, details))
        return song.showing(details)
    }

    fun linkedIds(fixes: Map<String, Fix> = _fixes.value): Map<String, String> =
        fixes.mapNotNull { (key, fix) -> fix.details.linkedVideoId?.let { key to it } }.toMap()

    fun relink(key: String, videoId: String?) {
        update { map ->
            val fix = map[key] ?: return@update map
            val now = fix.details.linkedVideoId ?: return@update map
            if (now == videoId) map else map + (key to fix.copy(details = fix.details.copy(linkedVideoId = videoId)))
        }
    }

    fun restore(song: Song): Song? {
        val fix = fixOf(song) ?: return null
        val key = _fixes.value.entries.firstOrNull { it.value === fix }?.key
        update { map -> map.filterValues { it !== fix } }
        key?.let { _changes.tryEmit(Change(it, fix.original)) }
        return song.showing(fix.original)
    }

    fun refreshed(song: Song, change: Change): Song =
        if (song.localUri == change.key || song.videoId == change.key) song.showing(change.details) else song

    private fun Song.showing(details: Details): Song = copy(
        title = details.title,
        artist = details.artist,
        albumName = details.albumName,
        albumId = details.albumId,
        artistId = details.artistId,
        artists = emptyList(),
        thumbnailUrl = details.thumbnailUrl ?: thumbnailUrl,
    )

    private fun Song.hasYouTubeId(): Boolean =
        videoId.length == 11 && videoId.none { it == ':' || it == '/' }

    private fun update(change: (Map<String, Fix>) -> Map<String, Fix>) {
        val before = _fixes.value
        val after = change(before)
        if (after == before) return
        _fixes.value = after
        persist?.invoke(after)
    }
}
