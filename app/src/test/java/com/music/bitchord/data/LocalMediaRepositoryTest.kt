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

import com.music.bitchord.data.settings.AppSettings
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

    @Test
    fun matchesMultipleSelectedFoldersCaseInsensitively() {
        val selected = setOf(
            "/storage/emulated/0/Music/ChordPlay",
            "/storage/emulated/0/Download/Music/ChordPlay/Downloads/Audio",
        )
        assertTrue(
            LocalMediaRepository.isInAnySelectedFolder(
                "/storage/emulated/0/music/chordplay/Track.m4a",
                selected,
            ),
        )
        assertTrue(
            LocalMediaRepository.isInAnySelectedFolder(
                "/storage/emulated/0/Download/Music/ChordPlay/Downloads/Audio/Sub/Track.flac",
                selected,
            ),
        )
        assertFalse(
            LocalMediaRepository.isInAnySelectedFolder(
                "/storage/emulated/0/Music/ChordPlayExtra/Track.m4a",
                selected,
            ),
        )
        assertFalse(LocalMediaRepository.isInAnySelectedFolder(null, selected))
        assertFalse(
            LocalMediaRepository.isInAnySelectedFolder(
                "/storage/emulated/0/Music/ChordPlay/Track.m4a",
                emptySet(),
            ),
        )
    }

    @Test
    fun migratesLegacySingleFolderSettingOnce() {
        val legacyUri = "content://com.android.externalstorage.documents/tree/primary%3AMusic"

        val migrated = AppSettings.migrateLegacyLocalFolder(
            legacyUri = legacyUri,
            hasUseAllKey = false,
            savedUseAll = true,
            savedSelected = null,
            savedCustomSaf = null,
        )
        assertFalse(migrated.useAllFolders)
        assertEquals(setOf(legacyUri), migrated.selectedFolders)
        assertEquals(setOf(legacyUri), migrated.customSafUris)

        val fresh = AppSettings.migrateLegacyLocalFolder(
            legacyUri = "",
            hasUseAllKey = false,
            savedUseAll = true,
            savedSelected = null,
            savedCustomSaf = null,
        )
        assertTrue(fresh.useAllFolders)
        assertTrue(fresh.selectedFolders.isEmpty())
        assertTrue(fresh.customSafUris.isEmpty())

        val alreadyMigrated = AppSettings.migrateLegacyLocalFolder(
            legacyUri = legacyUri,
            hasUseAllKey = true,
            savedUseAll = true,
            savedSelected = emptySet(),
            savedCustomSaf = setOf("content://other/tree"),
        )
        assertTrue(alreadyMigrated.useAllFolders)
        assertTrue(alreadyMigrated.selectedFolders.isEmpty())
        assertEquals(setOf("content://other/tree"), alreadyMigrated.customSafUris)
    }

    @Test
    fun evaluatesLocalFolderAccessForSafOnlyUsers() {
        val oldUseAll = AppSettings.localMusicUseAllFolders.value
        val oldSelected = AppSettings.localMusicSelectedFolders.value
        val oldCustom = AppSettings.localMusicCustomSafUris.value
        try {
            AppSettings.localMusicUseAllFolders.value = true
            AppSettings.localMusicSelectedFolders.value = emptySet()
            AppSettings.localMusicCustomSafUris.value = emptySet()
            assertFalse(AppSettings.hasAnyLocalFolderAccess(hasStoragePermission = false))
            assertTrue(AppSettings.hasAnyLocalFolderAccess(hasStoragePermission = true))

            AppSettings.localMusicCustomSafUris.value = setOf("content://tree/custom")
            assertTrue(AppSettings.hasAnyLocalFolderAccess(hasStoragePermission = false))

            AppSettings.localMusicCustomSafUris.value = emptySet()
            AppSettings.localMusicUseAllFolders.value = false
            AppSettings.localMusicSelectedFolders.value = setOf("content://tree/selected")
            assertTrue(AppSettings.hasAnyLocalFolderAccess(hasStoragePermission = false))
        } finally {
            AppSettings.localMusicUseAllFolders.value = oldUseAll
            AppSettings.localMusicSelectedFolders.value = oldSelected
            AppSettings.localMusicCustomSafUris.value = oldCustom
        }
    }
}
