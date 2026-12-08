package com.music.bitchord

import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.player.ChordPlayShareLinks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChordPlayShareLinksTest {

    @Test
    fun `songCaption includes title artist youtube url and chordplay releases link`() {
        val song = Song(
            videoId = "dQw4w9WgXcQ",
            title = "Never Gonna Give You Up",
            artist = "Rick Astley",
            thumbnailUrl = null,
            fromAutoplay = false,
        )

        val caption = ChordPlayShareLinks.songCaption(song)

        assertTrue(ChordPlayShareLinks.hasShareableTrackUrl(song))
        assertEquals("https://music.youtube.com/watch?v=dQw4w9WgXcQ", ChordPlayShareLinks.songUrl(song))
        assertEquals(
            "Never Gonna Give You Up — Rick Astley\n" +
                "https://music.youtube.com/watch?v=dQw4w9WgXcQ\n\n" +
                "Listen on ChordPlay:\n" +
                "https://github.com/code4nigel/ChordPlay/releases/latest",
            caption,
        )
    }

    @Test
    fun `songCaption omits artist separator when artist is blank`() {
        val song = Song(
            videoId = "abc123XYZ09",
            title = "Instrumental Sketch",
            artist = "",
            thumbnailUrl = null,
            fromAutoplay = false,
        )

        val caption = ChordPlayShareLinks.songCaption(song)

        assertTrue(caption.startsWith("Instrumental Sketch\nhttps://music.youtube.com/watch?v=abc123XYZ09"))
        assertFalse(caption.contains(" — "))
        assertTrue(caption.contains(ChordPlayShareLinks.CHORDPLAY_RELEASES_URL))
    }

    @Test
    fun `local songs drop track url but still include chordplay releases link`() {
        val song = Song(
            videoId = "local:42",
            title = "Voice Memo",
            artist = "Demo",
            thumbnailUrl = null,
            localUri = "content://media/external/audio/42",
            fromAutoplay = false,
        )

        val caption = ChordPlayShareLinks.songCaption(song)

        assertFalse(ChordPlayShareLinks.hasShareableTrackUrl(song))
        assertFalse(caption.contains("music.youtube.com/watch"))
        assertTrue(caption.contains(ChordPlayShareLinks.CHORDPLAY_RELEASES_URL))
    }
}
