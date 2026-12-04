package com.music.bitchord.data.podcasts

import com.music.bitchord.data.model.ShelfItem

/**
 * Show matching & deduplication utilities for podcast feeds.
 */
object PodcastSources {

    fun match(name: String, results: List<ShelfItem>): ShelfItem? {
        val wanted = key(name)
        if (wanted.isEmpty()) return null
        val keyed = results.map { it to key(it.title) }
        return keyed.firstOrNull { (_, title) -> title == wanted }?.first
            ?: keyed.firstOrNull { (_, title) ->
                val shorter = minOf(title.length, wanted.length)
                shorter >= MIN_PREFIX && (title.startsWith(wanted) || wanted.startsWith(title))
            }?.first
    }

    internal fun key(name: String): String =
        name.lowercase().filter { it.isLetterOrDigit() }.removePrefix("the")

    private const val MIN_PREFIX = 8
}
