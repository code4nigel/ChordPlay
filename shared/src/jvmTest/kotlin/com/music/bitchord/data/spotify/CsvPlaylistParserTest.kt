package com.music.bitchord.data.spotify

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CsvPlaylistParserTest {

    @Test
    fun parsesMetrolistExportCsv() {
        val csv = """
            Title,Artist,Album,YouTube Video ID
            "Bohemian Rhapsody","Queen","A Night at the Opera",fJ9rUzIMcZQ
            "Song with ""Quotes"", and Comma","Artist A; Artist B","",dQw4w9WgXcQ
        """.trimIndent()

        val result = CsvPlaylistParser.parse(csv)
        assertEquals(2, result.tracks.size)
        assertEquals(2, result.directSongCount)
        assertEquals(0, result.needsSearchCount)

        val first = result.tracks[0]
        assertEquals("Bohemian Rhapsody", first.title)
        assertEquals("Queen", first.artist)
        assertEquals("A Night at the Opera", first.album)
        assertEquals("fJ9rUzIMcZQ", first.videoId)

        val second = result.tracks[1]
        assertEquals("Song with \"Quotes\", and Comma", second.title)
        assertEquals("Artist A, Artist B", second.artist)
        assertNull(second.album)
        assertEquals("dQw4w9WgXcQ", second.videoId)
    }

    @Test
    fun parsesUtf8BomAndYoutubeUrlsAndMissingIds() {
        val csv = "\uFEFFTitle,Artist,YouTube URL\n" +
            "\"Track One\",\"Artist 1\",https://music.youtube.com/watch?v=9bZkp7q19f0&feature=share\n" +
            "\"Track Two\",\"Artist 2\",\n"

        val result = CsvPlaylistParser.parse(csv)
        assertEquals(2, result.tracks.size)
        assertEquals(1, result.directSongCount)
        assertEquals(1, result.needsSearchCount)
        assertEquals("9bZkp7q19f0", result.tracks[0].videoId)
        assertNull(result.tracks[1].videoId)
    }

    @Test
    fun extractsVideoIdFromVariants() {
        assertEquals("dQw4w9WgXcQ", CsvPlaylistParser.extractVideoId("dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", CsvPlaylistParser.extractVideoId("https://youtu.be/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", CsvPlaylistParser.extractVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=12"))
        assertNull(CsvPlaylistParser.extractVideoId("not-an-id"))
    }
}
