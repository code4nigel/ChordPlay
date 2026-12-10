package com.music.bitchord.ui.player

/**
 * Canonical identifiers and ordering for below-the-fold portrait player cards.
 */
object PlayerCardSlot {
    const val LYRICS = "lyrics"
    const val PLAY_ALONG = "play_along"
    const val SONG_INFO = "song_info"
    const val ARTIST = "artist"

    val DEFAULT_ORDER: List<String> = listOf(LYRICS, PLAY_ALONG, SONG_INFO, ARTIST)
}

/**
 * Preserves the user's saved ordering for known card IDs and appends any newly added
 * default cards at the end without duplicates.
 */
fun orderPlayerCardIds(savedOrder: List<String>): List<String> {
    val valid = PlayerCardSlot.DEFAULT_ORDER.toSet()
    val seen = LinkedHashSet<String>(PlayerCardSlot.DEFAULT_ORDER.size)
    for (id in savedOrder) {
        if (id in valid) seen += id
    }
    for (id in PlayerCardSlot.DEFAULT_ORDER) {
        seen += id
    }
    return seen.toList()
}
