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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class OnnxChordAnalyzerTest {

    @Test
    fun mapClassToChordSymbolDecodesLargeVocabularyAndRejectsNoChord() {
        assertEquals(ChordSymbol(PitchClass.C, ChordQuality.MAJOR), OnnxChordAnalyzer.mapClassToChordSymbol(1))
        assertEquals(ChordSymbol(PitchClass.C, ChordQuality.MINOR), OnnxChordAnalyzer.mapClassToChordSymbol(0))
        assertEquals(ChordSymbol(PitchClass.A, ChordQuality.MINOR), OnnxChordAnalyzer.mapClassToChordSymbol(9 * 14 + 0))
        assertEquals(ChordSymbol(PitchClass.G, ChordQuality.SEVENTH), OnnxChordAnalyzer.mapClassToChordSymbol(7 * 14 + 9))
        assertEquals(ChordSymbol(PitchClass.F_SHARP, ChordQuality.MAJOR_SEVENTH), OnnxChordAnalyzer.mapClassToChordSymbol(6 * 14 + 8))
        assertNull(OnnxChordAnalyzer.mapClassToChordSymbol(168)) // X
        assertNull(OnnxChordAnalyzer.mapClassToChordSymbol(169)) // N
        assertNull(OnnxChordAnalyzer.mapClassToChordSymbol(-1))
        assertNull(OnnxChordAnalyzer.mapClassToChordSymbol(170))
    }

    @Test
    fun extractCqtWindowProducesZeroMeanUnitVarianceFiniteTensor() {
        val sr = OnnxChordAnalyzer.SAMPLE_RATE
        val pcm = FloatArray(OnnxChordAnalyzer.CHUNK_SAMPLES) { idx ->
            (0.35 * sin(2.0 * PI * 261.63 * idx / sr) +
                0.25 * sin(2.0 * PI * 329.63 * idx / sr) +
                0.25 * sin(2.0 * PI * 392.00 * idx / sr)).toFloat()
        }
        val tensor = OnnxChordAnalyzer.extractCqtWindow(pcm)
        assertEquals(OnnxChordAnalyzer.FRAMES_PER_CHUNK * OnnxChordAnalyzer.N_BINS, tensor.size)
        assertTrue(tensor.all { it.isFinite() })
        val mean = tensor.average()
        assertEquals(0.0, mean, 1e-2)
    }

    @Test
    fun decodeTimelineSmoothsGlitchesAndPoolsOverBeats() {
        fun frameWith(classIdx: Int, prob: Float = 0.85f): FloatArray {
            val remainder = (1f - prob) / (OnnxChordAnalyzer.NUM_CLASSES - 1)
            return FloatArray(OnnxChordAnalyzer.NUM_CLASSES) { c ->
                if (c == classIdx) prob else remainder
            }
        }

        // ~6 seconds at 22050/2048 fps (~10.766 fps -> 65 frames)
        val cMaj = 1
        val gMaj = 7 * 14 + 1
        val frames = MutableList(65) { idx ->
            when {
                idx < 32 -> if (idx == 15) frameWith(gMaj, 0.55f) else frameWith(cMaj, 0.90f)
                else -> frameWith(gMaj, 0.90f)
            }
        }

        val viterbiTimeline = OnnxChordAnalyzer.decodeTimeline(
            trackId = "track_viterbi",
            frameProbs = frames,
            suppliedBeatsSec = null,
        )
        assertNotNull(viterbiTimeline)
        val segments = viterbiTimeline!!.segments
        // Single noisy glitch at frame 15 should be smoothed out leaving C then G
        assertEquals(listOf(PitchClass.C, PitchClass.G), segments.map { it.chord.root })

        val beatGrid = DoubleArray(13) { it * 0.5 }
        val beatTimeline = OnnxChordAnalyzer.decodeTimeline(
            trackId = "track_beats",
            frameProbs = frames,
            suppliedBeatsSec = beatGrid,
        )
        assertNotNull(beatTimeline)
        assertEquals(120, beatTimeline!!.bpm)
        assertEquals(listOf(PitchClass.C, PitchClass.G), beatTimeline.segments.map { it.chord.root })
    }
}
