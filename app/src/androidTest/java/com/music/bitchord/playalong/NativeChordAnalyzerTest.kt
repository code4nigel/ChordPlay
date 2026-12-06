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
package com.music.bitchord.playalong

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.music.bitchord.data.playalong.ChordQuality
import com.music.bitchord.data.playalong.ChordTimeline
import com.music.bitchord.data.playalong.NativeChordAnalyzer
import com.music.bitchord.data.playalong.PitchClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

@RunWith(AndroidJUnit4::class)
class NativeChordAnalyzerTest {

    private fun chordMidiNotes(root: Int, quality: ChordQuality): List<Int> {
        val bass = 48 + root - if (root >= 7) 12 else 0
        val upper = 60 + root
        val intervals = when (quality) {
            ChordQuality.MAJOR -> listOf(upper, upper + 4, upper + 7)
            ChordQuality.MINOR -> listOf(upper, upper + 3, upper + 7)
            ChordQuality.SEVENTH -> listOf(upper, upper + 4, upper + 7, upper + 10)
            ChordQuality.MINOR_SEVENTH -> listOf(upper, upper + 3, upper + 7, upper + 10)
            ChordQuality.MAJOR_SEVENTH -> listOf(upper, upper + 4, upper + 7, upper + 11)
            else -> listOf(upper, upper + 4, upper + 7)
        }
        return listOf(bass) + intervals
    }

    private fun synthesizeChord(
        root: PitchClass,
        quality: ChordQuality,
        seconds: Double,
        centsOffset: Double = 0.0,
    ): FloatArray {
        val sampleRate = NativeChordAnalyzer.SAMPLE_RATE
        val total = (seconds * sampleRate).roundToInt()
        val notes = chordMidiNotes(root.semitone, quality)
        val out = FloatArray(total)
        for (i in 0 until total) {
            val t = i / sampleRate
            var sum = 0.0
            for ((idx, midi) in notes.withIndex()) {
                val freq = 440.0 * 2.0.pow((midi + centsOffset / 100.0 - 69.0) / 12.0)
                val gain = if (idx == 0) 0.28 else 0.24
                sum += gain * (
                    sin(2.0 * PI * freq * t) +
                        0.42 * sin(4.0 * PI * freq * t) +
                        0.22 * sin(6.0 * PI * freq * t) +
                        0.10 * sin(8.0 * PI * freq * t)
                    )
            }
            out[i] = (sum * 0.24).toFloat()
        }
        return out
    }

    private fun analyzeChunked(
        trackId: String,
        samples: FloatArray,
        beats: DoubleArray? = null,
    ): ChordTimeline? {
        val session = NativeChordAnalyzer.openSession() ?: error("NativeChordAnalyzer unavailable")
        val chunkSize = 44_100
        return session.use { active ->
            var offset = 0
            while (offset < samples.size) {
                val count = min(chunkSize, samples.size - offset)
                active.feedChunk(samples.copyOfRange(offset, offset + count), count)
                offset += count
            }
            active.finalize(trackId, beats)
        }
    }

    @Test
    fun detectsProgressionAndTuningAcrossJni() {
        val progression = listOf(
            PitchClass.A to ChordQuality.MINOR,
            PitchClass.F to ChordQuality.MAJOR,
            PitchClass.C to ChordQuality.MAJOR,
            PitchClass.G to ChordQuality.MAJOR,
        )
        val chunks = progression.map { (root, q) -> synthesizeChord(root, q, 2.0, centsOffset = +25.0) }
        val totalLen = chunks.sumOf { it.size }
        val pcm = FloatArray(totalLen)
        var cursor = 0
        for (chunk in chunks) {
            chunk.copyInto(pcm, cursor)
            cursor += chunk.size
        }

        val beats = DoubleArray(16) { it * 0.5 }
        val timeline = analyzeChunked("jni_prog", pcm, beats)
        assertNotNull(timeline)
        timeline!!
        assertFalse(timeline.isPreview)
        assertTrue(timeline.segments.size >= 4)
        assertEquals(PitchClass.A, timeline.activeSegmentAt(800L)?.chord?.root)
        assertEquals(PitchClass.F, timeline.activeSegmentAt(2_800L)?.chord?.root)
        assertEquals(PitchClass.C, timeline.activeSegmentAt(4_800L)?.chord?.root)
        assertEquals(PitchClass.G, timeline.activeSegmentAt(6_800L)?.chord?.root)
        assertTrue(timeline.segments.all { it.durationMs >= 590L })
    }

    @Test
    fun silenceReturnsNullAndEarlyCloseIsSafe() {
        val silence = FloatArray(44_100)
        assertNull(analyzeChunked("jni_silence", silence))

        val session = NativeChordAnalyzer.openSession()!!
        session.feedChunk(synthesizeChord(PitchClass.C, ChordQuality.MAJOR, 1.0))
        session.close()
        session.close() // Idempotent close without crash or double free.
    }
}
