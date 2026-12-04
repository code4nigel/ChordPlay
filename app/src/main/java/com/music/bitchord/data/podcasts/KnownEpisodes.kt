package com.music.bitchord.data.podcasts

import android.content.Context
import android.content.SharedPreferences
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.isPodcast

/**
 * Remembers video IDs known to be podcast episodes across sessions so music
 * shelves, speed dials, and music history/recommendations can keep them separate.
 */
object KnownEpisodes {
    private var prefs: SharedPreferences? = null
    private val lock = Any()
    private val ids = LinkedHashSet<String>()

    fun init(context: Context) {
        val opened = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        synchronized(lock) {
            prefs = opened
            ids.clear()
            opened.getString(KEY_IDS, null)?.split(SEPARATOR)?.filterTo(ids) { it.isNotBlank() }
            if (!opened.getBoolean(KEY_SEEDED, false)) {
                val counted = context.applicationContext
                    .getSharedPreferences(EpisodeProgress.PREFS_NAME, Context.MODE_PRIVATE)
                    .all.keys
                ids.addAll(counted)
                trim()
                opened.edit().putString(KEY_IDS, ids.joinToString(SEPARATOR)).putBoolean(KEY_SEEDED, true).apply()
            }
        }
    }

    fun add(videoIds: Collection<String>) {
        if (videoIds.isEmpty()) return
        synchronized(lock) {
            var changed = false
            videoIds.forEach { id ->
                if (id.isNotBlank() && ids.add(id)) changed = true
            }
            if (!changed) return
            trim()
            prefs?.edit()?.putString(KEY_IDS, ids.joinToString(SEPARATOR))?.apply()
        }
    }

    fun add(videoId: String) = add(listOf(videoId))

    fun contains(videoId: String?): Boolean =
        videoId != null && synchronized(lock) { videoId in ids }

    fun snapshot(): Set<String> = synchronized(lock) { HashSet(ids) }

    internal fun clearForTest() {
        synchronized(lock) {
            prefs = null
            ids.clear()
        }
    }

    private fun trim() {
        val extra = ids.size - MAX_KEPT
        if (extra <= 0) return
        val iterator = ids.iterator()
        repeat(extra) {
            iterator.next()
            iterator.remove()
        }
    }

    internal const val MAX_KEPT = 2000
    private const val PREFS_NAME = "known_episodes"
    private const val KEY_IDS = "ids"
    private const val KEY_SEEDED = "seeded"
    private const val SEPARATOR = ","
}

fun ShelfItem.isPodcastTile(): Boolean = isPodcast || KnownEpisodes.contains(videoId)
