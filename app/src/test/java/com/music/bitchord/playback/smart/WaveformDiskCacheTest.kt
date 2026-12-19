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
package com.music.bitchord.playback.smart

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files

class WaveformDiskCacheTest {

    private lateinit var tempDir: File

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("waveform-disk-cache-test").toFile()
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun encodeAndDecodeRoundTrip() {
        val bins = FloatArray(WaveformDiskCache.BIN_COUNT) { i ->
            i.toFloat() / (WaveformDiskCache.BIN_COUNT - 1)
        }
        val encoded = WaveformDiskCache.encode(bins)

        assertEquals(WaveformDiskCache.ENCODED_SIZE, encoded.size)
        assertEquals(385, encoded.size)
        assertEquals(WaveformDiskCache.FORMAT_VERSION, encoded[0])

        val decoded = WaveformDiskCache.decode(encoded)
        assertNotNull(decoded)
        assertArrayEquals(bins, decoded, 0f)
    }

    @Test(expected = IllegalArgumentException::class)
    fun encodeRejectsWrongBinCount() {
        WaveformDiskCache.encode(FloatArray(64))
    }

    @Test
    fun encodeClampsAndSanitizesOutOfRangeValues() {
        val bins = FloatArray(WaveformDiskCache.BIN_COUNT) { 0.5f }
        bins[0] = -0.25f
        bins[1] = 1.75f
        bins[2] = Float.NaN
        bins[3] = Float.POSITIVE_INFINITY

        val decoded = WaveformDiskCache.decode(WaveformDiskCache.encode(bins))
        assertNotNull(decoded)
        assertEquals(0f, decoded!![0], 0f)
        assertEquals(1f, decoded[1], 0f)
        assertEquals(0f, decoded[2], 0f)
        assertEquals(0f, decoded[3], 0f)
    }

    @Test
    fun decodeRejectsCorruptPayloads() {
        assertNull(WaveformDiskCache.decode(ByteArray(0)))
        assertNull(WaveformDiskCache.decode(ByteArray(10)))

        val valid = WaveformDiskCache.encode(FloatArray(WaveformDiskCache.BIN_COUNT) { 0.4f })

        val badVersion = valid.copyOf().apply { this[0] = 99 }
        assertNull(WaveformDiskCache.decode(badVersion))

        val truncated = valid.copyOf(valid.size - 1)
        assertNull(WaveformDiskCache.decode(truncated))

        val nanPayload = valid.copyOf()
        ByteBuffer.wrap(nanPayload).order(ByteOrder.BIG_ENDIAN).putFloat(1, Float.NaN)
        assertNull(WaveformDiskCache.decode(nanPayload))

        val outOfRange = valid.copyOf()
        ByteBuffer.wrap(outOfRange).order(ByteOrder.BIG_ENDIAN).putFloat(1, 1.5f)
        assertNull(WaveformDiskCache.decode(outOfRange))

        val negative = valid.copyOf()
        ByteBuffer.wrap(negative).order(ByteOrder.BIG_ENDIAN).putFloat(1, -0.01f)
        assertNull(WaveformDiskCache.decode(negative))
    }

    @Test
    fun putAndGetPersistAcrossInstances() {
        val key = WaveformDiskCache.cacheKey("track-42", fileSize = 4_096L, lastModifiedMs = 1_700_000_000_000L)
        val bins = FloatArray(WaveformDiskCache.BIN_COUNT) { i -> 0.1f + (i % 10) * 0.08f }

        WaveformDiskCache(tempDir).put(key, bins)

        val restored = WaveformDiskCache(tempDir).get(key)
        assertNotNull(restored)
        assertArrayEquals(bins, restored, 0f)
    }

    @Test
    fun getDeletesCorruptFileAndReturnsNull() {
        val cache = WaveformDiskCache(tempDir)
        val key = "corrupt-track"
        val file = File(tempDir, WaveformDiskCache.fileNameFor(key))
        file.writeBytes(byteArrayOf(1, 2, 3, 4))
        assertTrue(file.isFile)

        assertNull(cache.get(key))
        assertFalse(file.exists())
    }

    @Test
    fun lruEvictionRemovesLeastRecentlyUsedEntry() {
        val cache = WaveformDiskCache(tempDir, maxEntries = 3)
        val a = FloatArray(WaveformDiskCache.BIN_COUNT) { 0.1f }
        val b = FloatArray(WaveformDiskCache.BIN_COUNT) { 0.2f }
        val c = FloatArray(WaveformDiskCache.BIN_COUNT) { 0.3f }
        val d = FloatArray(WaveformDiskCache.BIN_COUNT) { 0.4f }

        cache.put("track-a", a)
        cache.put("track-b", b)
        cache.put("track-c", c)

        // Touch track-a so track-b becomes least recently used.
        assertNotNull(cache.get("track-a"))

        cache.put("track-d", d)

        assertNull(cache.get("track-b"))
        assertArrayEquals(a, cache.get("track-a"), 0f)
        assertArrayEquals(c, cache.get("track-c"), 0f)
        assertArrayEquals(d, cache.get("track-d"), 0f)
    }

    @Test
    fun cacheKeyIncludesMetadataOnlyWhenValid() {
        val base = WaveformDiskCache.cacheKey("song-1")
        val withMeta = WaveformDiskCache.cacheKey("song-1", fileSize = 100L, lastModifiedMs = 200L)
        val differentSize = WaveformDiskCache.cacheKey("song-1", fileSize = 101L, lastModifiedMs = 200L)

        assertEquals("song-1", base)
        assertNotEquals(base, withMeta)
        assertNotEquals(withMeta, differentSize)
    }
}
