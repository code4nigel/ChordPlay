/*
 * Copyright (C) 2026 Shivanshu (code4nigel) <https://github.com/code4nigel/ChordPlay>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.music.bitchord.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    @Test
    fun decodesMediaStoreTrackAndTagIndices() {
        assertEquals(null to null, LocalMediaRepository.decodeMediaStoreTrack(0))
        assertEquals(null to 4, LocalMediaRepository.decodeMediaStoreTrack(4))
        assertEquals(1 to 7, LocalMediaRepository.decodeMediaStoreTrack(1007))
        assertEquals(2 to 12, LocalMediaRepository.decodeMediaStoreTrack(2012))
        assertEquals(2 to null, LocalMediaRepository.decodeMediaStoreTrack(2000))

        assertEquals(3, LocalMediaRepository.parseTagIndex("3/12"))
        assertEquals(1, LocalMediaRepository.parseTagIndex(" 01 "))
        assertNull(LocalMediaRepository.parseTagIndex("0/10"))
        assertNull(LocalMediaRepository.parseTagIndex(null))
    }
}
