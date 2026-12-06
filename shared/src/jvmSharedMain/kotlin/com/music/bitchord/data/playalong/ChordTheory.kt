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

/**
 * Chromatic pitch class (0 = C .. 11 = B) supporting enharmonic sharp/flat formatting
 * and modular semitone transposition for Play Along chords and Capo Offsets.
 */
enum class PitchClass(
    val semitone: Int,
    val sharpName: String,
    val flatName: String,
    val spokenSharp: String,
    val spokenFlat: String,
) {
    C(0, "C", "C", "C", "C"),
    C_SHARP(1, "C#", "Db", "C sharp", "D flat"),
    D(2, "D", "D", "D", "D"),
    D_SHARP(3, "D#", "Eb", "D sharp", "E flat"),
    E(4, "E", "E", "E", "E"),
    F(5, "F", "F", "F", "F"),
    F_SHARP(6, "F#", "Gb", "F sharp", "G flat"),
    G(7, "G", "G", "G", "G"),
    G_SHARP(8, "G#", "Ab", "G sharp", "A flat"),
    A(9, "A", "A", "A", "A"),
    A_SHARP(10, "A#", "Bb", "A sharp", "B flat"),
    B(11, "B", "B", "B", "B"),
    ;

    fun transpose(semitones: Int): PitchClass = fromSemitone(semitone + semitones)

    fun label(preferFlats: Boolean = false): String = if (preferFlats) flatName else sharpName

    fun spoken(preferFlats: Boolean = false): String = if (preferFlats) spokenFlat else spokenSharp

    companion object {
        private val bySemitone = entries.sortedBy { it.semitone }

        fun fromSemitone(value: Int): PitchClass {
            val normalized = ((value % 12) + 12) % 12
            return bySemitone[normalized]
        }
    }
}

/** Curated chord qualities supported by the Play Along Chord Voicing engine. */
enum class ChordQuality(
    val suffix: String,
    val spokenName: String,
) {
    MAJOR("", "major"),
    MINOR("m", "minor"),
    SEVENTH("7", "dominant seventh"),
    MAJOR_SEVENTH("maj7", "major seventh"),
    MINOR_SEVENTH("m7", "minor seventh"),
    SUS2("sus2", "suspended second"),
    SUS4("sus4", "suspended fourth"),
    ADD9("add9", "add nine"),
    DIMINISHED("dim", "diminished"),
    POWER_5("5", "power chord"),
}

/** Supported 6-string guitar tunings for Play Along. */
enum class GuitarTuning(
    val label: String,
    val shortLabel: String,
    val openStrings: List<String>,
    /** Global pitch shift relative to Standard tuning in semitones (e.g., -1 for Eb Standard). */
    val globalSemitoneOffset: Int,
    val isDropD: Boolean = false,
) {
    STANDARD(
        label = "Standard",
        shortLabel = "Std",
        openStrings = listOf("E", "A", "D", "G", "B", "E"),
        globalSemitoneOffset = 0,
    ),
    HALF_STEP_DOWN(
        label = "Eb Standard",
        shortLabel = "Eb",
        openStrings = listOf("Eb", "Ab", "Db", "Gb", "Bb", "Eb"),
        globalSemitoneOffset = -1,
    ),
    DROP_D(
        label = "Drop D",
        shortLabel = "Drop D",
        openStrings = listOf("D", "A", "D", "G", "B", "E"),
        globalSemitoneOffset = 0,
        isDropD = true,
    ),
    ;

    val tuningSummary: String get() = openStrings.joinToString(" ")
}

/**
 * A resolved played-vs-sounding chord pair accounting for user Transpose,
 * Capo Offset, and selected [GuitarTuning].
 */
data class GuitarChordDisplay(
    val playedShape: ChordSymbol,
    val soundingChord: ChordSymbol,
) {
    val differsFromSounding: Boolean get() = playedShape != soundingChord
}

/** A musical chord symbol with optional slash bass note. */
data class ChordSymbol(
    val root: PitchClass,
    val quality: ChordQuality,
    val bass: PitchClass? = null,
) {
    fun displayName(preferFlats: Boolean = false): String {
        val core = "${root.label(preferFlats)}${quality.suffix}"
        return if (bass != null && bass != root) "$core/${bass.label(preferFlats)}" else core
    }

    fun spokenName(preferFlats: Boolean = false): String {
        val core = "${root.spoken(preferFlats)} ${quality.spokenName}"
        return if (bass != null && bass != root) "$core over ${bass.spoken(preferFlats)}" else core
    }

    fun transpose(semitones: Int): ChordSymbol {
        if (semitones == 0) return this
        return ChordSymbol(
            root = root.transpose(semitones),
            quality = quality,
            bass = bass?.transpose(semitones),
        )
    }

    /** Shifts the displayed shape downward to match a physical capo at [capoFret]. */
    fun forCapo(capoFret: Int): ChordSymbol = transpose(-capoFret.coerceIn(0, MAX_CAPO_FRET))

    /**
     * Computes both the fingered guitar shape and the resulting sounding chord
     * for the given [transposeSemitones], [capoFret], and [tuning].
     */
    fun resolveForGuitar(
        transposeSemitones: Int = 0,
        capoFret: Int = 0,
        tuning: GuitarTuning = GuitarTuning.STANDARD,
    ): GuitarChordDisplay {
        val clampedTranspose = transposeSemitones.coerceIn(MIN_TRANSPOSE, MAX_TRANSPOSE)
        val clampedCapo = capoFret.coerceIn(0, MAX_CAPO_FRET)
        val sounding = transpose(clampedTranspose)
        val played = sounding.transpose(-(clampedCapo + tuning.globalSemitoneOffset))
        return GuitarChordDisplay(
            playedShape = played,
            soundingChord = sounding,
        )
    }

    companion object {
        const val MIN_TRANSPOSE = -6
        const val MAX_TRANSPOSE = 6
        const val MAX_CAPO_FRET = 7
    }
}
