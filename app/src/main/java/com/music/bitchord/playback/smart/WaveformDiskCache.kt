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

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Compact bounded binary disk cache for extracted 96-bin audio waveforms.
 *
 * Each entry is stored under `<dir>/<sha256>.wf` as:
 * - 1 byte schema version ([FORMAT_VERSION])
 * - [BIN_COUNT] big-endian IEEE-754 floats in `0f..1f`
 *
 * Total payload size is 385 bytes per track, bounded by LRU eviction at [maxEntries].
 * Pure JVM (no Android framework dependencies) so it can be unit-tested directly.
 */
internal class WaveformDiskCache(
    private val directoryOf: () -> File,
    private val maxEntries: Int = MAX_ENTRIES,
) {
    constructor(directory: File, maxEntries: Int = MAX_ENTRIES) : this({ directory }, maxEntries)

    private val directory: File by lazy { directoryOf() }
    private val entryCount = AtomicInteger(-1)
    private val lastTouchMs = AtomicLong(0L)
    private val pruneLock = Any()

    /** Reads the cached 96-bin waveform for [key], or null on miss/corruption. */
    fun get(key: String): FloatArray? {
        if (key.isBlank()) return null
        val file = File(directory, fileNameFor(key))
        if (!file.isFile) return null
        val decoded = runCatching { decode(file.readBytes()) }.getOrNull()
        if (decoded == null) {
            if (file.delete()) decrementCount()
            return null
        }
        // Touch mtime monotonically so LRU eviction works even under tight same-ms bursts.
        runCatching { file.setLastModified(nextTouchMs()) }
        return decoded
    }

    /** Atomically writes [bins] for [key] and enforces the [maxEntries] LRU cap. */
    fun put(key: String, bins: FloatArray) {
        if (key.isBlank()) return
        val encoded = encode(bins)
        runCatching {
            if (!directory.exists()) directory.mkdirs()
            val target = File(directory, fileNameFor(key))
            val existed = target.isFile
            val temp = File(directory, target.name + ".tmp")
            try {
                temp.writeBytes(encoded)
                moveInto(temp, target)
            } finally {
                temp.delete()
            }
            target.setLastModified(nextTouchMs())
            val count = ensureCountInitialized()
            val updated = if (existed) count else entryCount.incrementAndGet()
            if (updated > maxEntries) {
                prune()
            }
        }
    }

    private fun nextTouchMs(): Long {
        val now = System.currentTimeMillis()
        while (true) {
            val prev = lastTouchMs.get()
            val next = if (now > prev) now else prev + 1L
            if (lastTouchMs.compareAndSet(prev, next)) return next
        }
    }

    private fun ensureCountInitialized(): Int {
        val current = entryCount.get()
        if (current >= 0) return current
        synchronized(pruneLock) {
            val again = entryCount.get()
            if (again >= 0) return again
            val count = listEntries().size
            entryCount.set(count)
            return count
        }
    }

    private fun decrementCount() {
        while (true) {
            val current = entryCount.get()
            if (current <= 0) return
            if (entryCount.compareAndSet(current, current - 1)) return
        }
    }

    private fun prune() {
        synchronized(pruneLock) {
            val files = listEntries()
            if (files.size <= maxEntries) {
                entryCount.set(files.size)
                return
            }
            val toRemove = (files.size - maxEntries).coerceAtLeast(0)
            var deleted = 0
            files.sortedWith(compareBy<File> { it.lastModified() }.thenBy { it.name })
                .take(toRemove)
                .forEach { file ->
                    if (file.delete()) deleted++
                }
            entryCount.set((files.size - deleted).coerceAtLeast(0))
        }
    }

    private fun listEntries(): List<File> =
        directory.listFiles { file -> file.isFile && file.name.endsWith(FILE_EXTENSION) }
            ?.toList()
            ?: emptyList()

    private fun moveInto(temporary: File, target: File) {
        try {
            Files.move(
                temporary.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    companion object {
        const val DIRECTORY = "waveforms"
        const val BIN_COUNT = 96
        const val FORMAT_VERSION: Byte = 1
        const val ENCODED_SIZE = 1 + BIN_COUNT * 4
        const val MAX_ENTRIES = 2_000
        private const val FILE_EXTENSION = ".wf"

        /** Builds a stable cache key, incorporating local file size/mtime when available. */
        fun cacheKey(trackId: String, fileSize: Long = -1L, lastModifiedMs: Long = -1L): String =
            if (fileSize >= 0L && lastModifiedMs >= 0L) "$trackId|$fileSize|$lastModifiedMs" else trackId

        /** Encodes [BIN_COUNT] normalized bins into a 385-byte versioned big-endian payload. */
        fun encode(bins: FloatArray): ByteArray {
            require(bins.size == BIN_COUNT) { "Expected $BIN_COUNT waveform bins, got ${bins.size}" }
            val buffer = ByteBuffer.allocate(ENCODED_SIZE).order(ByteOrder.BIG_ENDIAN)
            buffer.put(FORMAT_VERSION)
            for (i in 0 until BIN_COUNT) {
                val raw = bins[i]
                val sanitized = if (raw.isFinite()) raw.coerceIn(0f, 1f) else 0f
                buffer.putFloat(sanitized)
            }
            return buffer.array()
        }

        /** Decodes a versioned big-endian payload into [BIN_COUNT] floats, or null if invalid. */
        fun decode(bytes: ByteArray): FloatArray? {
            if (bytes.size != ENCODED_SIZE) return null
            if (bytes[0] != FORMAT_VERSION) return null
            val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)
            buffer.position(1)
            val bins = FloatArray(BIN_COUNT)
            for (i in 0 until BIN_COUNT) {
                val value = buffer.getFloat()
                if (!value.isFinite() || value < 0f || value > 1f) return null
                bins[i] = value
            }
            return bins
        }

        internal fun fileNameFor(key: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
            val hex = CharArray(digest.size * 2)
            for (i in digest.indices) {
                val v = digest[i].toInt() and 0xFF
                hex[i * 2] = HEX_CHARS[v ushr 4]
                hex[i * 2 + 1] = HEX_CHARS[v and 0x0F]
            }
            return String(hex) + FILE_EXTENSION
        }

        private val HEX_CHARS = charArrayOf(
            '0', '1', '2', '3', '4', '5', '6', '7',
            '8', '9', 'a', 'b', 'c', 'd', 'e', 'f',
        )
    }
}
