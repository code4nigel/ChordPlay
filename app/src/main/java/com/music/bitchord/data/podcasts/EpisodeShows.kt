package com.music.bitchord.data.podcasts

import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.PODCAST_SHOW_PREFIX
import com.music.bitchord.data.model.Song
import java.util.concurrent.ConcurrentHashMap

/** Resolves the podcast show browse id (`MPSP…`) for an episode. */
object EpisodeShows {

    private val byName = ConcurrentHashMap<String, String>()

    suspend fun idOf(song: Song): String? {
        knownIdOf(song)?.let { return it }
        val name = song.artist.trim().takeIf { it.isNotEmpty() } ?: return null
        byName[name]?.let { return it }
        val found = YtMusicRepository.searchShows(name).getOrNull().orEmpty()
        val id = PodcastSources.match(name, found)?.browseId ?: return null
        byName[name] = id
        return id
    }

    fun knownIdOf(song: Song): String? =
        listOf(song.episode?.showId, song.playbackSourceId, song.artistId)
            .firstOrNull { it?.startsWith(PODCAST_SHOW_PREFIX) == true }
}
