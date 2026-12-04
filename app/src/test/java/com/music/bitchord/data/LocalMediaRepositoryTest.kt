package com.music.bitchord.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalMediaRepositoryTest {

    @Test
    fun keepsWebmTracksWhenDurationIsPositiveOrUnknown() {
        assertTrue(
            LocalMediaRepository.isEligibleLocalMusic(
                durationMs = 195_000L,
                displayName = "Track.webm",
                path = "/storage/emulated/0/Download/music/chordplay/Track.webm",
            ),
        )
        assertTrue(
            LocalMediaRepository.isEligibleLocalMusic(
                durationMs = 0L,
                displayName = "Track.webm",
                path = "/storage/emulated/0/Download/music/chordplay/Track.webm",
            ),
        )
    }

    @Test
    fun supportsTreeAudioFormatsRespectingFilterSetting() {
        assertTrue(LocalMediaRepository.isSupportedTreeAudioName("Track.webm", filterNonMusic = true))
        assertTrue(LocalMediaRepository.isSupportedTreeAudioName("Track.WEBM", filterNonMusic = false))
        assertFalse(LocalMediaRepository.isSupportedTreeAudioName("Clip.wav", filterNonMusic = true))
        assertTrue(LocalMediaRepository.isSupportedTreeAudioName("Clip.wav", filterNonMusic = false))
    }

    @Test
    fun deduplicatesMediaStoreAndSafRowsByPathOrParentAndName() {
        val seenPaths = mutableSetOf<String>()
        val seenKeys = mutableSetOf<String>()

        val mediaStorePath = "/storage/emulated/0/Download/music/chordplay/Song.webm"
        LocalMediaRepository.markSeen(mediaStorePath, "Song.webm", seenPaths, seenKeys)

        assertTrue(
            LocalMediaRepository.isAlreadySeen(
                path = "/storage/emulated/0/Download/music/chordplay/Song.webm",
                parentDirName = "chordplay",
                displayName = "Song.webm",
                seenPaths = seenPaths,
                seenKeys = seenKeys,
            ),
        )
        assertTrue(
            LocalMediaRepository.isAlreadySeen(
                path = null,
                parentDirName = "ChordPlay",
                displayName = "song.webm",
                seenPaths = seenPaths,
                seenKeys = seenKeys,
            ),
        )
        assertFalse(
            LocalMediaRepository.isAlreadySeen(
                path = null,
                parentDirName = "OtherAlbum",
                displayName = "Song.webm",
                seenPaths = seenPaths,
                seenKeys = seenKeys,
            ),
        )
    }
}
