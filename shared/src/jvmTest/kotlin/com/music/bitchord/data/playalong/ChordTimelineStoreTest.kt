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
package com.music.bitchord.data.playalong

import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicLong
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChordTimelineStoreTest {

    private fun withTempDir(block: (File) -> Unit) {
        val dir = Files.createTempDirectory("chord_timeline_store_test").toFile()
        try {
            block(dir)
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun sampleRealTimeline(
        trackId: String = "track_real_1",
        keyLabel: String? = "A minor",
        bpm: Int? = 118,
    ): ChordTimeline = ChordTimeline(
        trackId = trackId,
        keyLabel = keyLabel,
        bpm = bpm,
        segments = listOf(
            ChordSegment(
                id = "${trackId}_0",
                chord = ChordSymbol(PitchClass.A, ChordQuality.MINOR),
                startMs = 0L,
                endMs = 2_400L,
                confidence = 0.91f,
            ),
            ChordSegment(
                id = "${trackId}_1",
                chord = ChordSymbol(PitchClass.F, ChordQuality.MAJOR_SEVENTH, bass = PitchClass.C),
                startMs = 2_400L,
                endMs = 4_800L,
                confidence = 0.84f,
            ),
            ChordSegment(
                id = "${trackId}_2",
                chord = ChordSymbol(PitchClass.G, ChordQuality.SEVENTH),
                startMs = 4_800L,
                endMs = 7_200L,
                confidence = null,
            ),
        ),
        isPreview = false,
    )

    @Test
    fun roundTripPreservesTimelineMetadataAndSegments() = withTempDir { dir ->
        val store = ChordTimelineStore(directoryOf = { dir })
        val original = sampleRealTimeline()

        store.save(original.trackId, original)
        val loaded = store.load(original.trackId)

        assertNotNull(loaded)
        assertFalse(loaded.isPreview)
        assertEquals(original.trackId, loaded.trackId)
        assertEquals("A minor", loaded.keyLabel)
        assertEquals(118, loaded.bpm)
        assertEquals(original.segments, loaded.segments)
        assertEquals(1, store.entryCount())
    }

    @Test
    fun refusesToPersistPreviewEmptyOrBlankEntries() = withTempDir { dir ->
        val store = ChordTimelineStore(directoryOf = { dir })
        val real = sampleRealTimeline("valid_track")

        store.save("", real)
        store.save("   ", real)
        store.save("preview_track", real.copy(trackId = "preview_track", isPreview = true))
        store.save("empty_track", real.copy(trackId = "empty_track", segments = emptyList()))

        assertEquals(0, store.entryCount())
        assertNull(store.load(""))
        assertNull(store.load("preview_track"))
        assertNull(store.load("empty_track"))
    }

    @Test
    fun atomicSaveLeavesNoTempLeftoversAndReplacesExisting() = withTempDir { dir ->
        val store = ChordTimelineStore(directoryOf = { dir })
        val trackId = "track_replace"

        store.save(trackId, sampleRealTimeline(trackId, keyLabel = "C major", bpm = 100))
        val updated = sampleRealTimeline(trackId, keyLabel = "G major", bpm = 124)
        store.save(trackId, updated)

        val loaded = store.load(trackId)
        assertNotNull(loaded)
        assertEquals("G major", loaded.keyLabel)
        assertEquals(124, loaded.bpm)

        val cacheDir = File(dir, ChordTimelineStore.DIRECTORY)
        val tempFiles = cacheDir.listFiles { _, name -> name.endsWith(".tmp") } ?: emptyArray()
        assertEquals(0, tempFiles.size)
        assertEquals(1, store.entryCount())
    }

    @Test
    fun corruptedJsonFileIsDeletedOnLoad() = withTempDir { dir ->
        val store = ChordTimelineStore(directoryOf = { dir })
        val trackId = "corrupt_track"
        val cacheDir = File(dir, ChordTimelineStore.DIRECTORY).apply { mkdirs() }
        val target = File(cacheDir, store.fileNameFor(trackId))
        target.writeText("{not valid json!!!")
        assertTrue(target.exists())

        assertNull(store.load(trackId))
        assertFalse(target.exists())
        assertEquals(0, store.entryCount())
    }

    @Test
    fun schemaVersionMismatchInvalidatesAndDeletesEntry() = withTempDir { dir ->
        val store = ChordTimelineStore(directoryOf = { dir })
        val cacheDir = File(dir, ChordTimelineStore.DIRECTORY).apply { mkdirs() }

        for (badVersion in listOf(0, ChordTimelineStore.SCHEMA_VERSION + 1, 99)) {
            val trackId = "old_schema_$badVersion"
            val target = File(cacheDir, store.fileNameFor(trackId))
            target.writeText(
                """
                {
                  "version": $badVersion,
                  "trackId": "$trackId",
                  "keyLabel": "C major",
                  "bpm": 120,
                  "segments": [
                    {"id": "s0", "root": 0, "quality": "MAJOR", "startMs": 0, "endMs": 2000, "confidence": 0.9}
                  ]
                }
                """.trimIndent(),
            )
            assertTrue(target.exists())
            assertNull(store.load(trackId))
            assertFalse(target.exists())
        }
        assertEquals(0, store.entryCount())
    }

    @Test
    fun enforces200EntryLruEvictionPolicy() = withTempDir { dir ->
        val clock = AtomicLong(1_000_000L)
        val store = ChordTimelineStore(
            directoryOf = { dir },
            clockMs = { clock.addAndGet(1_000L) },
        )

        for (i in 0 until ChordTimelineStore.MAX_ENTRIES) {
            val id = "track_$i"
            store.save(id, sampleRealTimeline(id))
        }
        assertEquals(ChordTimelineStore.MAX_ENTRIES, store.entryCount())

        // Touch track_0 via load so track_1 becomes the least-recently-used entry.
        val touchedZero = store.load("track_0")
        assertNotNull(touchedZero)

        // Adding entry #201 must evict track_1, keeping count strictly bounded at 200.
        store.save("track_200", sampleRealTimeline("track_200"))

        assertEquals(ChordTimelineStore.MAX_ENTRIES, store.entryCount())
        assertNotNull(store.load("track_0"), "Recently accessed track_0 must be retained")
        assertNull(store.load("track_1"), "Oldest untouched track_1 must be evicted")
        assertNotNull(store.load("track_200"), "Newly saved track_200 must be present")
    }
}
