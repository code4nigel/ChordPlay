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
package com.music.bitchord.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.music.bitchord.data.playalong.ChordSymbol
import com.music.bitchord.data.playalong.GuitarChordDisplay
import com.music.bitchord.data.playalong.GuitarTuning

/**
 * Per-track Play Along session controls (Capo Offset, Transpose, and chosen Chord Voicing
 * index per chord symbol). Global guitar preferences (Tuning, finger numbers, left-handed)
 * live in [PlayerSettings] so they persist across restarts.
 */
@Stable
internal class PlayAlongSessionState(val trackId: String) {
    var capoFret by mutableIntStateOf(0)
        private set

    var transposeSemitones by mutableIntStateOf(0)
        private set

    private val voicingIndices = mutableStateMapOf<ChordSymbol, Int>()

    fun setCapo(fret: Int) {
        capoFret = fret.coerceIn(0, ChordSymbol.MAX_CAPO_FRET)
    }

    fun stepCapo(delta: Int) = setCapo(capoFret + delta)

    fun setTranspose(semitones: Int) {
        transposeSemitones = semitones.coerceIn(ChordSymbol.MIN_TRANSPOSE, ChordSymbol.MAX_TRANSPOSE)
    }

    fun stepTranspose(delta: Int) = setTranspose(transposeSemitones + delta)

    fun resetTranspose() {
        transposeSemitones = 0
    }

    fun voicingIndexFor(chord: ChordSymbol, voicingCount: Int): Int {
        if (voicingCount <= 1) return 0
        val current = voicingIndices[chord] ?: 0
        return ((current % voicingCount) + voicingCount) % voicingCount
    }

    fun cycleVoicing(chord: ChordSymbol, voicingCount: Int) {
        if (voicingCount <= 1) return
        val next = (voicingIndexFor(chord, voicingCount) + 1) % voicingCount
        voicingIndices[chord] = next
    }

    fun resolveChord(chord: ChordSymbol, tuning: GuitarTuning): GuitarChordDisplay =
        chord.resolveForGuitar(
            transposeSemitones = transposeSemitones,
            capoFret = capoFret,
            tuning = tuning,
        )
}

@Composable
internal fun rememberPlayAlongSessionState(trackId: String): PlayAlongSessionState =
    remember(trackId) { PlayAlongSessionState(trackId) }

/** Formats a signed semitone offset like `+2` or `-3` or `0`. */
internal fun formatSignedSemitones(semitones: Int): String = when {
    semitones > 0 -> "+$semitones"
    else -> "$semitones"
}
