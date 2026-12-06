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

import com.music.bitchord.playback.smart.AnalysisLog
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Versioned, bounded LRU disk cache for real [ChordTimeline]s (`isPreview = false`).
 *
 * Mirrors [com.music.bitchord.playback.smart.AnalysisStore]: one compact JSON file per track ID,
 * written atomically via `.tmp` + move/replace so interrupted writes cannot corrupt existing entries.
 */
class ChordTimelineStore(
    private val directoryOf: () -> File,
    private val maxEntries: Int = MAX_ENTRIES,
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    private val directory by lazy { File(directoryOf(), DIRECTORY) }
    private val known = ConcurrentHashMap<String, Boolean>()
    private val ioLock = Any()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /** Loads the cached [ChordTimeline] for [trackId], updating LRU recency, or returns null on miss/invalid data. */
    fun load(trackId: String): ChordTimeline? {
        if (trackId.isBlank()) return null
        if (known[trackId] == false) return null

        synchronized(ioLock) {
            if (known[trackId] == false) return null
            val file = File(directory, fileNameFor(trackId))
            if (!file.exists()) {
                known[trackId] = false
                return null
            }

            return runCatching {
                val stored = json.decodeFromString(Stored.serializer(), file.readText())
                require(stored.version == SCHEMA_VERSION) { "schema ${stored.version}" }
                val timeline = stored.toTimeline(trackId)
                file.setLastModified(clockMs())
                known[trackId] = true
                timeline
            }.onFailure {
                AnalysisLog.warn("Discarding unreadable chord timeline for $trackId", it)
                file.delete()
                known[trackId] = false
            }.getOrNull()
        }
    }

    /**
     * Atomically stores [timeline] for [trackId] and enforces the [maxEntries] LRU bound.
     * Refuses blank IDs, preview timelines (`isPreview = true`), or empty timelines.
     */
    fun save(trackId: String, timeline: ChordTimeline) {
        if (trackId.isBlank() || timeline.isPreview || timeline.segments.isEmpty()) return

        synchronized(ioLock) {
            runCatching {
                directory.mkdirs()
                val file = File(directory, fileNameFor(trackId))
                val temporary = File(directory, "${file.name}.tmp")
                try {
                    val payload = json.encodeToString(Stored.serializer(), Stored.of(trackId, timeline))
                    temporary.writeText(payload)
                    moveInto(temporary, file)
                    file.setLastModified(clockMs())
                } finally {
                    temporary.delete()
                }
                known[trackId] = true
            }.onFailure {
                AnalysisLog.warn("Could not store chord timeline for $trackId", it)
            }
            pruneLocked()
        }
    }

    /** Removes [trackId] from disk cache if present. */
    fun delete(trackId: String) {
        if (trackId.isBlank()) return
        synchronized(ioLock) {
            File(directory, fileNameFor(trackId)).delete()
            known[trackId] = false
        }
    }

    /** Returns the number of cached timeline JSON entries currently stored on disk. */
    fun entryCount(): Int = synchronized(ioLock) {
        directory.listFiles { _, name -> name.endsWith(".json") }?.size ?: 0
    }

    /** Returns the cache file name used for [trackId] (collision-resistant SHA-256 prefix). */
    internal fun fileNameFor(trackId: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(trackId.toByteArray(StandardCharsets.UTF_8))
        val hex = buildString(24) {
            for (i in 0 until 12) {
                val b = digest[i].toInt() and 0xFF
                append(HEX_CHARS[b ushr 4])
                append(HEX_CHARS[b and 0x0F])
            }
        }
        return "$hex.json"
    }

    private fun moveInto(temporary: File, file: File) {
        try {
            Files.move(
                temporary.toPath(),
                file.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun pruneLocked() {
        val cap = maxEntries.coerceAtLeast(0)
        val files = directory.listFiles { _, name -> name.endsWith(".json") } ?: return
        if (files.size <= cap) return
        files.sortedWith(compareBy<File> { it.lastModified() }.thenBy { it.name })
            .take(files.size - cap)
            .forEach { it.delete() }
    }

    @Serializable
    private data class Stored(
        val version: Int = SCHEMA_VERSION,
        val trackId: String = "",
        val keyLabel: String? = null,
        val bpm: Int? = null,
        val segments: List<StoredSegment> = emptyList(),
    ) {
        fun toTimeline(requestedTrackId: String): ChordTimeline {
            require(segments.isNotEmpty()) { "empty segments" }
            val resolvedTrackId = trackId.ifBlank { requestedTrackId }
            val parsedSegments = segments.map { segment ->
                require(segment.root in 0..11) { "invalid root ${segment.root}" }
                val bassPitch = segment.bass?.let { bass ->
                    require(bass in 0..11) { "invalid bass $bass" }
                    PitchClass.fromSemitone(bass)
                }
                require(segment.endMs > segment.startMs) {
                    "invalid segment bounds ${segment.startMs}..${segment.endMs}"
                }
                val quality = ChordQuality.valueOf(segment.quality)
                ChordSegment(
                    id = segment.id,
                    chord = ChordSymbol(
                        root = PitchClass.fromSemitone(segment.root),
                        quality = quality,
                        bass = bassPitch,
                    ),
                    startMs = segment.startMs,
                    endMs = segment.endMs,
                    confidence = segment.confidence,
                )
            }
            return ChordTimeline(
                trackId = resolvedTrackId,
                keyLabel = keyLabel,
                bpm = bpm,
                segments = parsedSegments,
                isPreview = false,
            )
        }

        companion object {
            fun of(trackId: String, timeline: ChordTimeline): Stored = Stored(
                version = SCHEMA_VERSION,
                trackId = timeline.trackId.ifBlank { trackId },
                keyLabel = timeline.keyLabel,
                bpm = timeline.bpm,
                segments = timeline.segments.map { seg ->
                    StoredSegment(
                        id = seg.id,
                        root = seg.chord.root.semitone,
                        quality = seg.chord.quality.name,
                        bass = seg.chord.bass?.semitone,
                        startMs = seg.startMs,
                        endMs = seg.endMs,
                        confidence = seg.confidence?.takeIf { it.isFinite() },
                    )
                },
            )
        }
    }

    @Serializable
    private data class StoredSegment(
        val id: String,
        val root: Int,
        val quality: String,
        val bass: Int? = null,
        val startMs: Long,
        val endMs: Long,
        val confidence: Float? = null,
    )

    companion object {
        const val DIRECTORY = "play_along_chords"
        const val SCHEMA_VERSION = 1
        const val MAX_ENTRIES = 200
        private const val HEX_CHARS = "0123456789abcdef"
    }
}
