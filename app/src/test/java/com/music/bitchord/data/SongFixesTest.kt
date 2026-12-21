package com.music.bitchord.data

import com.music.bitchord.data.model.BrowseItem
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SongFixesTest {

    @Before
    fun resetStores() {
        CanvasAudioFixes.persist = null
        CanvasAudioFixes.load(CanvasAudioFixes.State())
        SongMetadataFixes.persist = null
        SongMetadataFixes.load(emptyMap())
    }

    @Test
    fun canvasAudioFixesPersistSongPickPairVideoAlbumArtAndLyricInk() {
        var persistedCount = 0
        var lastState: CanvasAudioFixes.State? = null
        CanvasAudioFixes.persist = { state ->
            persistedCount++
            lastState = state
        }

        val replacement = Song(
            videoId = "newVideoId1",
            title = "Fixed Track",
            artist = "Real Artist",
            thumbnailUrl = "https://example.com/art.jpg",
            albumName = "Real Album",
        )
        CanvasAudioFixes.pickSong("origVid0001", replacement)
        assertEquals("newVideoId1", CanvasAudioFixes.songPick("origVid0001")?.videoId)
        assertEquals("Fixed Track", CanvasAudioFixes.songPick("origVid0001")?.title)

        CanvasAudioFixes.pairVideo("origVid0001", "mvVideoId01")
        assertEquals("mvVideoId01", CanvasAudioFixes.pairedVideo("origVid0001"))

        CanvasAudioFixes.useAlbumArt("origVid0001")
        assertTrue(CanvasAudioFixes.showsAlbumArt("origVid0001"))
        assertNull(CanvasAudioFixes.pairedVideo("origVid0001"))

        CanvasAudioFixes.setLyricInk("origVid0001", overCanvas = false, CanvasAudioFixes.LyricInk.DARK)
        CanvasAudioFixes.setLyricInk("origVid0001", overCanvas = true, CanvasAudioFixes.LyricInk.LIGHT)
        assertEquals(CanvasAudioFixes.LyricInk.DARK, CanvasAudioFixes.lyricInk("origVid0001", overCanvas = false))
        assertEquals(CanvasAudioFixes.LyricInk.LIGHT, CanvasAudioFixes.lyricInk("origVid0001", overCanvas = true))

        assertTrue(persistedCount >= 4)
        assertNotNull(lastState)

        CanvasAudioFixes.reset("origVid0001")
        assertNull(CanvasAudioFixes.songPick("origVid0001"))
        assertFalse(CanvasAudioFixes.showsAlbumArt("origVid0001"))
        assertNull(CanvasAudioFixes.lyricInk("origVid0001", overCanvas = false))
        assertNull(CanvasAudioFixes.lyricInk("origVid0001", overCanvas = true))
    }

    @Test
    fun clearAlbumArtRemovesOverrideWithoutTouchingOtherFixes() {
        var persistedCount = 0
        CanvasAudioFixes.persist = { persistedCount++ }

        CanvasAudioFixes.useAlbumArt("origVid0001")
        CanvasAudioFixes.setLyricInk("origVid0001", overCanvas = false, CanvasAudioFixes.LyricInk.DARK)
        assertTrue(CanvasAudioFixes.showsAlbumArt("origVid0001"))

        val beforeClear = persistedCount
        CanvasAudioFixes.clearAlbumArt("origVid0001")
        assertFalse(CanvasAudioFixes.showsAlbumArt("origVid0001"))
        assertEquals(CanvasAudioFixes.LyricInk.DARK, CanvasAudioFixes.lyricInk("origVid0001", overCanvas = false))
        assertEquals(beforeClear + 1, persistedCount)
    }

    @Test
    fun songMetadataFixesSupportLocalFixApplyAndRestore() {
        val localSong = Song(
            videoId = "content://media/external/audio/media/42",
            title = "track_final_v2.mp3",
            artist = "Unknown Artist",
            thumbnailUrl = null,
            localUri = "content://media/external/audio/media/42",
        )
        val ytSong = Song(
            videoId = "dQw4w9WgXcQ",
            title = "Never Gonna Give You Up",
            artist = "Rick Astley",
            thumbnailUrl = "https://example.com/thumb.jpg",
        )

        assertTrue(SongMetadataFixes.canFix(localSong))
        assertFalse(SongMetadataFixes.canFix(ytSong))
        assertNull(SongMetadataFixes.fix(ytSong, ytSong))

        val fixed = SongMetadataFixes.fix(localSong, ytSong)
        assertNotNull(fixed)
        assertEquals("Never Gonna Give You Up", fixed?.title)
        assertEquals("Rick Astley", fixed?.artist)

        val applied = SongMetadataFixes.apply(localSong)
        assertEquals("Never Gonna Give You Up", applied.title)
        assertNotNull(SongMetadataFixes.fixOf(localSong))

        val change = SongMetadataFixes.Change(
            key = localSong.localUri!!,
            details = SongMetadataFixes.Details.of(ytSong),
        )
        assertEquals("Rick Astley", SongMetadataFixes.refreshed(localSong, change).artist)

        val restored = SongMetadataFixes.restore(localSong)
        assertNotNull(restored)
        assertEquals("track_final_v2.mp3", restored?.title)
        assertEquals("Unknown Artist", restored?.artist)
        assertNull(SongMetadataFixes.fixOf(localSong))
    }

    @Test
    fun songFixSearchBuildsQueriesMergesDuplicatesAndExtractsAlbumTracks() {
        val song = Song(
            videoId = "a1",
            title = "In My Place",
            artist = "Coldplay",
            thumbnailUrl = null,
            albumName = "A Rush of Blood to the Head",
        )
        assertEquals("In My Place Coldplay", SongFixSearch.songQuery(song))
        assertEquals("A Rush of Blood to the Head Coldplay", SongFixSearch.albumQuery(song))

        val twin = song.copy(videoId = "a2", albumName = "Single")
        val unrelated = Song(videoId = "b1", title = "Yellow", artist = "Coldplay", thumbnailUrl = null)
        val merged = SongFixSearch.merge("In My Place Coldplay", listOf(song), listOf(twin, unrelated))
        assertEquals(listOf("a1", "a2"), merged.map { it.videoId })

        val album = BrowseItem(
            browseId = "MPREb12345",
            title = "Parachutes",
            subtitle = "Album • Coldplay • 2000",
            thumbnailUrl = "https://example.com/album.jpg",
            type = BrowseType.ALBUM,
        )
        val rows = listOf(SearchResult.Browse(album), SearchResult.Track(song))
        assertEquals(listOf(album), SongFixSearch.albumsOf(rows))
        assertEquals(listOf(song), SongFixSearch.songsOf(rows))
        assertEquals("Coldplay", SongFixSearch.albumArtist(album.subtitle))

        val filled = SongFixSearch.albumTrack(
            track = Song(videoId = "t1", title = "Shiver", artist = "", thumbnailUrl = null),
            album = album,
        )
        assertEquals("Coldplay", filled.artist)
        assertEquals("Parachutes", filled.albumName)
        assertEquals("MPREb12345", filled.albumId)
        assertEquals("https://example.com/album.jpg", filled.thumbnailUrl)
    }
}
