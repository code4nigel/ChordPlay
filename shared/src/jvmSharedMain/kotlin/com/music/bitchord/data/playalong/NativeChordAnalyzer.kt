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
import com.music.bitchord.playback.smart.NativeAnalysisLibrary
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Streaming Kotlin -> JNI wrapper around [bitchord_analysis] (`native/analyzer/chord_analysis.cpp`).
 *
 * Processes 11,025 Hz mono Float32 PCM chunks incrementally through [Session], ensuring deterministic
 * single-free native cleanup via [Session.close] even on early cancellation.
 */
object NativeChordAnalyzer {

    const val SAMPLE_RATE = 11_025.0

    val available: Boolean get() = NativeAnalysisLibrary.available

    /** Opens a streaming native chord analysis handle, or returns null if native libs are unavailable. */
    fun openSession(sampleRate: Double = SAMPLE_RATE): Session? {
        if (!available) return null
        val handle = runCatching { nativeCreate(sampleRate) }
            .onFailure { AnalysisLog.warn("Could not initialize native chord analyzer", it) }
            .getOrDefault(0L)
        if (handle == 0L) return null
        return Session(handle)
    }

    /** Stateful streaming handle owning one native [StreamingChordAnalyzer] instance. */
    class Session internal constructor(initialHandle: Long) : AutoCloseable {
        private val handle = AtomicLong(initialHandle)

        fun feedChunk(samples: FloatArray, count: Int = samples.size) {
            val current = handle.get()
            if (current == 0L || samples.isEmpty() || count <= 0) return
            nativeFeedChunk(current, samples, minOf(samples.size, count))
        }

        fun finalize(
            trackId: String,
            suppliedBeatsSec: DoubleArray? = null,
        ): ChordTimeline? {
            val current = handle.get()
            if (current == 0L) return null
            val json = runCatching { nativeFinalize(current, suppliedBeatsSec) }
                .onFailure { AnalysisLog.warn("Native chord finalize failed for $trackId", it) }
                .getOrNull() ?: return null
            return parseTimelineJson(trackId, json)
        }

        override fun close() {
            val ptr = handle.getAndSet(0L)
            if (ptr != 0L) {
                nativeDestroy(ptr)
            }
        }
    }

    internal fun parseTimelineJson(trackId: String, jsonText: String): ChordTimeline? {
        if (trackId.isBlank() || jsonText.isBlank()) return null
        return runCatching {
            val root = Json.parseToJsonElement(jsonText).jsonObject
            val rawBpm = root["bpm"]?.jsonPrimitive?.doubleOrNull
            val bpm = rawBpm
                ?.takeIf { it.isFinite() && it > 0.0 }
                ?.roundToInt()
            val keyLabel = root["key"]?.jsonPrimitive?.contentOrNull
                ?.trim()
                ?.takeIf { it.isNotEmpty() }

            val rawSegments = root["segments"]?.jsonArray ?: return@runCatching null
            val segments = ArrayList<ChordSegment>(rawSegments.size)
            for ((idx, element) in rawSegments.withIndex()) {
                val obj = element.jsonObject
                val rootSemitone = obj["r"]?.jsonPrimitive?.intOrNull ?: continue
                if (rootSemitone !in 0..11) continue // Skip no-chord (`-1` / `N`) and out-of-range states.

                val qualityCode = obj["q"]?.jsonPrimitive?.intOrNull ?: continue
                val quality = mapQualityCode(qualityCode) ?: continue

                val startSec = obj["s"]?.jsonPrimitive?.doubleOrNull?.takeIf { it.isFinite() } ?: continue
                val endSec = obj["e"]?.jsonPrimitive?.doubleOrNull?.takeIf { it.isFinite() } ?: continue
                val startMs = (startSec * 1000.0).roundToLong().coerceAtLeast(0L)
                val endMs = (endSec * 1000.0).roundToLong()
                if (endMs <= startMs) continue

                val confidence = obj["c"]?.jsonPrimitive?.doubleOrNull
                    ?.takeIf { it.isFinite() }
                    ?.toFloat()
                    ?.coerceIn(0f, 1f)

                segments.add(
                    ChordSegment(
                        id = "${trackId}_$idx",
                        chord = ChordSymbol(
                            root = PitchClass.fromSemitone(rootSemitone),
                            quality = quality,
                        ),
                        startMs = startMs,
                        endMs = endMs,
                        confidence = confidence,
                    ),
                )
            }
            if (segments.isEmpty()) return@runCatching null

            ChordTimeline(
                trackId = trackId,
                keyLabel = keyLabel,
                bpm = bpm,
                segments = segments,
                isPreview = false,
            )
        }.onFailure {
            AnalysisLog.warn("Could not parse native chord timeline for $trackId", it)
        }.getOrNull()
    }

    internal fun mapQualityCode(code: Int): ChordQuality? = when (code) {
        0 -> ChordQuality.MAJOR
        1 -> ChordQuality.MINOR
        2 -> ChordQuality.SEVENTH
        3 -> ChordQuality.MINOR_SEVENTH
        4 -> ChordQuality.MAJOR_SEVENTH
        else -> null
    }

    @JvmStatic
    private external fun nativeCreate(sampleRate: Double): Long

    @JvmStatic
    private external fun nativeFeedChunk(handle: Long, samples: FloatArray, count: Int)

    @JvmStatic
    private external fun nativeFinalize(handle: Long, suppliedBeats: DoubleArray?): String?

    @JvmStatic
    private external fun nativeDestroy(handle: Long)
}
