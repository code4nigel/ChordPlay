package com.music.bitchord.ui.replay

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class ReplayCardFormattingTest {

    @Test
    fun wordTitleCaseCapitalizesFirstLetterOfEachWordOnly() {
        assertEquals("Your Listening Experience", "Your listening experience".toWordTitleCase(Locale.US))
        assertEquals("Your Listening Experience", "YOUR LISTENING EXPERIENCE".toWordTitleCase(Locale.US))
        assertEquals("Minutes Listened", "Minutes listened".toWordTitleCase(Locale.US))
        assertEquals("Time Listened", "Time listened".toWordTitleCase(Locale.US))
        assertEquals("Top Song", "TOP SONG".toWordTitleCase(Locale.US))
        assertEquals("Top Artist", "top artist".toWordTitleCase(Locale.US))
        assertEquals("Top Album", "Top album".toWordTitleCase(Locale.US))
        assertEquals("", "".toWordTitleCase(Locale.US))
    }
}
