package com.music.bitchord.data.innertube

import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.QueueBuilder
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class BetterYtAlgoParserTest {

    @Test
    fun parseWatchContinuation_prefersRadioContinuation() {
        val root = Json.parseToJsonElement(
            """
            {
              "contents": {
                "continuations": [
                  {"nextRadioContinuationData": {"continuation": "RADIO_TOK_123"}}
                ]
              }
            }
            """.trimIndent(),
        )
        assertEquals("RADIO_TOK_123", InnertubeParser.parseWatchContinuation(root))
    }

    @Test
    fun parseWatchAutomixEndpoint_extractsPlaylistIdAndParams() {
        val root = Json.parseToJsonElement(
            """
            {
              "automixPreviewVideoRenderer": {
                "content": {
                  "automixPlaylistVideoRenderer": {
                    "navigationEndpoint": {
                      "watchPlaylistEndpoint": {
                        "playlistId": "RDAMVMabc123",
                        "params": "wAEB8gEC"
                      }
                    }
                  }
                }
              }
            }
            """.trimIndent(),
        )
        val endpoint = InnertubeParser.parseWatchAutomixEndpoint(root)
        assertEquals("RDAMVMabc123", endpoint?.playlistId)
        assertEquals("wAEB8gEC", endpoint?.params)
    }

    @Test
    fun extendExactOrder_preservesOrderWithoutArtistCapAndDeduplicates() {
        val existing = listOf(Song(videoId = "v1", title = "Track 1", artist = "Artist A", thumbnailUrl = null, durationText = "3:00"))
        val candidates = listOf(
            Song(videoId = "v1", title = "Track 1", artist = "Artist A", thumbnailUrl = null, durationText = "3:00"),
            Song(videoId = "v2", title = "Track 2", artist = "Artist A", thumbnailUrl = null, durationText = "3:00", isVideo = true),
            Song(videoId = "v3", title = "Track 3", artist = "Artist A", thumbnailUrl = null, durationText = "3:00"),
            Song(videoId = "v4", title = "Track 4", artist = "Artist A", thumbnailUrl = null, durationText = "3:00"),
            Song(videoId = "v5", title = "Track 5", artist = "Artist A", thumbnailUrl = null, durationText = "3:00"),
        )
        val out = QueueBuilder.extendExactOrder(existing, candidates)
        assertEquals(listOf("v2", "v3", "v4", "v5"), out.map { it.videoId })
    }
}
