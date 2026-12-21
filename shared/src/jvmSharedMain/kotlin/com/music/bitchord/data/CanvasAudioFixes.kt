package com.music.bitchord.data

import com.music.bitchord.data.model.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Persisted per-song overrides for audio track, Canvas/video, album-art Canvas,
 * and lyrics/controls brightness over Art vs. Canvas.
 */
object CanvasAudioFixes {
    data class State(
        val keepVideoAudio: Set<String> = emptySet(),
        val hiddenCanvas: Set<String> = emptySet(),
        val hiddenVideoCanvas: Set<String> = emptySet(),
        val syncOffsets: Map<String, Long> = emptyMap(),
        val pairedVideo: Map<String, String> = emptyMap(),
        val songPicks: Map<String, SongPick> = emptyMap(),
        val albumArtCanvas: Set<String> = emptySet(),
        val lyricInkArt: Map<String, LyricInk> = emptyMap(),
        val lyricInkCanvas: Map<String, LyricInk> = emptyMap(),
    ) {
        fun touches(videoId: String): Boolean =
            videoId in keepVideoAudio || videoId in hiddenCanvas || videoId in hiddenVideoCanvas ||
                videoId in pairedVideo || videoId in songPicks || videoId in albumArtCanvas ||
                videoId in lyricInkArt || videoId in lyricInkCanvas ||
                syncOffsets.keys.any { it.startsWith("$videoId>") || it.endsWith(">$videoId") }
    }

    /** Serializable subset of [Song] needed to replay an audio override after restart. */
    data class SongPick(
        val videoId: String,
        val title: String,
        val artist: String,
        val thumbnailUrl: String? = null,
        val durationText: String? = null,
        val albumName: String? = null,
        val albumId: String? = null,
        val artistId: String? = null,
    ) {
        fun toSong(): Song = Song(
            videoId = videoId,
            title = title,
            artist = artist,
            thumbnailUrl = thumbnailUrl,
            durationText = durationText,
            artistId = artistId,
            albumId = albumId,
            albumName = albumName,
        )

        companion object {
            fun of(song: Song) = SongPick(
                videoId = song.videoId,
                title = song.title,
                artist = song.artist,
                thumbnailUrl = song.thumbnailUrl,
                durationText = song.durationText,
                albumName = song.albumName,
                albumId = song.albumId,
                artistId = song.artistId,
            )
        }
    }

    /** Manual lyrics/controls brightness override; null means automatic. */
    enum class LyricInk { LIGHT, DARK }

    enum class Shown { NONE, CANVAS, VIDEO_PICTURE }

    data class Showing(val songVideoId: String, val kind: Shown, val pictureVideoId: String? = null)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    val showing = MutableStateFlow<Showing?>(null)

    @Volatile
    var persist: ((State) -> Unit)? = null

    fun load(state: State) {
        _state.value = state
    }

    fun keepsVideoAudio(musicVideoId: String): Boolean = musicVideoId in _state.value.keepVideoAudio

    fun syncOffset(musicVideoId: String, songVideoId: String): Long? =
        _state.value.syncOffsets[key(musicVideoId, songVideoId)]

    fun keepVideoAudio(musicVideoId: String) = update { it.copy(keepVideoAudio = it.keepVideoAudio + musicVideoId) }

    fun hideCanvas(songVideoId: String) = update { it.copy(hiddenCanvas = it.hiddenCanvas + songVideoId) }

    fun hideVideoCanvas(songVideoId: String) = update {
        it.copy(
            hiddenVideoCanvas = it.hiddenVideoCanvas + songVideoId,
            pairedVideo = it.pairedVideo - songVideoId,
        )
    }

    fun pairedVideo(songVideoId: String): String? = _state.value.pairedVideo[songVideoId]

    fun songPick(videoId: String): Song? = _state.value.songPicks[videoId]?.toSong()

    fun showsAlbumArt(songVideoId: String): Boolean = songVideoId in _state.value.albumArtCanvas

    fun pairVideo(songVideoId: String, musicVideoId: String) = update {
        it.copy(
            pairedVideo = it.pairedVideo + (songVideoId to musicVideoId),
            hiddenVideoCanvas = it.hiddenVideoCanvas - songVideoId,
            hiddenCanvas = it.hiddenCanvas - songVideoId,
            albumArtCanvas = it.albumArtCanvas - songVideoId,
        )
    }

    fun pickSong(replacing: String, song: Song) {
        if (replacing == song.videoId) return
        update {
            it.copy(
                songPicks = it.songPicks + (replacing to SongPick.of(song)),
                keepVideoAudio = it.keepVideoAudio - replacing,
            )
        }
    }

    fun useAlbumArt(songVideoId: String) = update {
        it.copy(
            albumArtCanvas = it.albumArtCanvas + songVideoId,
            hiddenCanvas = it.hiddenCanvas - songVideoId,
            pairedVideo = it.pairedVideo - songVideoId,
        )
    }

    fun clearAlbumArt(songVideoId: String) = update {
        it.copy(albumArtCanvas = it.albumArtCanvas - songVideoId)
    }

    fun lyricInk(songVideoId: String, overCanvas: Boolean): LyricInk? =
        lyricInkOf(_state.value, songVideoId, overCanvas)

    fun setLyricInk(songVideoId: String, overCanvas: Boolean, ink: LyricInk?) = update { state ->
        val current = if (overCanvas) state.lyricInkCanvas else state.lyricInkArt
        val next = if (ink == null) current - songVideoId else current + (songVideoId to ink)
        if (overCanvas) state.copy(lyricInkCanvas = next) else state.copy(lyricInkArt = next)
    }

    fun lyricInkOf(state: State, songVideoId: String, overCanvas: Boolean): LyricInk? =
        (if (overCanvas) state.lyricInkCanvas else state.lyricInkArt)[songVideoId]

    fun setSyncOffset(musicVideoId: String, songVideoId: String, offsetMs: Long) =
        update { it.copy(syncOffsets = it.syncOffsets + (key(musicVideoId, songVideoId) to offsetMs)) }

    fun reset(vararg videoIds: String) = update { state ->
        val ids = videoIds.toSet()
        state.copy(
            keepVideoAudio = state.keepVideoAudio - ids,
            hiddenCanvas = state.hiddenCanvas - ids,
            hiddenVideoCanvas = state.hiddenVideoCanvas - ids,
            pairedVideo = state.pairedVideo - ids,
            songPicks = state.songPicks - ids,
            albumArtCanvas = state.albumArtCanvas - ids,
            lyricInkArt = state.lyricInkArt - ids,
            lyricInkCanvas = state.lyricInkCanvas - ids,
            syncOffsets = state.syncOffsets.filterKeys { k ->
                ids.none { k.startsWith("$it>") || k.endsWith(">$it") }
            },
        )
    }

    private fun key(musicVideoId: String, songVideoId: String) = "$musicVideoId>$songVideoId"

    private inline fun update(change: (State) -> State) {
        val next = change(_state.value)
        if (next == _state.value) return
        _state.value = next
        persist?.invoke(next)
    }
}
