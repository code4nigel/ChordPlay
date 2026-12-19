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
package com.music.bitchord.download

import com.music.bitchord.data.SongInfo
import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class OfflineSongInfoStoreTest {

    @Test
    fun `encode and decode round-trips all fields cleanly`() {
        val original = OfflineSongInfoPayload(
            videoId = "dQw4w9WgXcQ",
            title = "Never Gonna Give You Up",
            artist = "Rick Astley",
            album = "Whenever You Need Somebody",
            albumId = "MPREb_12345",
            releaseDate = "1987-07-27",
            releaseYear = "1987",
            views = "1500000000",
            likes = "17M",
            comments = "2.3M",
        )

        val json = OfflineSongInfoStore.encode(original)
        val decoded = OfflineSongInfoStore.decode(json)

        assertEquals(original, decoded)
        val songInfo = decoded!!.toSongInfo()
        assertEquals("Whenever You Need Somebody", songInfo.album)
        assertEquals("1987-07-27", songInfo.releaseDate)
        assertEquals("1987", songInfo.releaseYear)
        assertEquals("1500000000", songInfo.views)
        assertEquals("17M", songInfo.likes)
        assertEquals("2.3M", songInfo.comments)
        assertFalse(songInfo.failed)
    }

    @Test
    fun `decode returns null for blank or corrupt json`() {
        assertNull(OfflineSongInfoStore.decode(""))
        assertNull(OfflineSongInfoStore.decode("   "))
        assertNull(OfflineSongInfoStore.decode("{not valid json"))
        assertNull(OfflineSongInfoStore.decode("{}"))
    }

    @Test
    fun `fromSongAndInfo preserves existing fields when fresh info is absent`() {
        val song = Song(
            videoId = "abc12345678",
            title = "Track",
            artist = "Artist",
            thumbnailUrl = null,
            albumId = "MPREb_new",
            albumName = "Album Name",
        )
        val existing = OfflineSongInfoPayload(
            videoId = "abc12345678",
            title = "Track",
            artist = "Artist",
            album = "Old Album",
            albumId = "MPREb_old",
            releaseDate = "2024-01-15",
            releaseYear = "2024",
            views = "42000",
            likes = "1.2K",
            comments = "55",
        )

        val merged = OfflineSongInfoStore.fromSongAndInfo(song, info = null, existing = existing)
        assertEquals("Album Name", merged.album)
        assertEquals("MPREb_new", merged.albumId)
        assertEquals("2024-01-15", merged.releaseDate)
        assertEquals("2024", merged.releaseYear)
        assertEquals("42000", merged.views)
        assertEquals("1.2K", merged.likes)
        assertEquals("55", merged.comments)

        val updated = OfflineSongInfoStore.fromSongAndInfo(
            song = song,
            info = SongInfo(album = "Fresh Album", views = "50000"),
            existing = existing,
        )
        assertEquals("Fresh Album", updated.album)
        assertEquals("50000", updated.views)
        assertEquals("2024-01-15", updated.releaseDate)
    }

    @Test
    fun `readPayloadFromAudioFile finds sibling Info json by audio stem`() {
        val root = Files.createTempDirectory("chordplay-bundle-test").toFile()
        try {
            val audioDir = File(root, DownloadStore.SUBFOLDER_AUDIO).apply { mkdirs() }
            val infoDir = File(root, DownloadStore.SUBFOLDER_INFO).apply { mkdirs() }
            val audioFile = File(audioDir, "Arijit Singh - Kesariya.m4a").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            val payload = OfflineSongInfoPayload(
                videoId = "BddP6PYo2gs",
                title = "Kesariya",
                artist = "Arijit Singh",
                album = "Brahmastra",
                albumId = "MPREb_brahmastra",
                releaseYear = "2022",
                views = "500000000",
            )
            File(infoDir, "Arijit Singh - Kesariya.json").writeText(
                OfflineSongInfoStore.encode(payload),
                Charsets.UTF_8,
            )

            val loaded = OfflineSongInfoStore.readPayloadFromAudioFile(audioFile)
            assertEquals(payload, loaded)
            assertTrue(OfflineSongInfoStore.candidateSiblingInfoFiles(File(root, "loose.m4a")).isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `readPayloadFromAudioFile falls back to stemOverride when filename differs`() {
        val root = Files.createTempDirectory("chordplay-bundle-override").toFile()
        try {
            val audioDir = File(root, DownloadStore.SUBFOLDER_AUDIO).apply { mkdirs() }
            val infoDir = File(root, DownloadStore.SUBFOLDER_INFO).apply { mkdirs() }
            val audioFile = File(audioDir, "renamed-track.m4a").apply { writeBytes(byteArrayOf(1)) }
            val payload = OfflineSongInfoPayload(
                videoId = "xyz12345678",
                title = "Title",
                artist = "Artist",
                releaseYear = "2025",
            )
            File(infoDir, "Artist - Title.json").writeText(
                OfflineSongInfoStore.encode(payload),
                Charsets.UTF_8,
            )

            val loaded = OfflineSongInfoStore.readPayloadFromAudioFile(
                audioFile = audioFile,
                stemOverride = "Artist - Title",
            )
            assertEquals(payload, loaded)
        } finally {
            root.deleteRecursively()
        }
    }
}
