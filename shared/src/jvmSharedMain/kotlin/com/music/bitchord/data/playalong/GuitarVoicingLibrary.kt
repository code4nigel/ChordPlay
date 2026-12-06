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
 * A single finger barring across consecutive strings `[fromString..toString]` (0 = low E .. 5 = high E)
 * at [fret].
 */
data class BarreSpan(
    val fret: Int,
    val fromString: Int,
    val toString: Int,
    val finger: Int = 1,
)

/**
 * Playable 6-string guitar fingering diagram ordered low-E (`0`) to high-E (`5`).
 *
 * Fret values: `-1` = muted (`×`), `0` = open (`○`), `> 0` = fret number.
 * Finger values: `0` for muted/open strings, `1..4` for index..pinky.
 */
data class GuitarVoicing(
    val id: String,
    val frets: List<Int>,
    val fingers: List<Int>,
    val barre: BarreSpan? = null,
    val baseFret: Int = 1,
    val label: String,
) {
    /** Mirrors strings and barre spans for left-handed players while preserving fret offsets. */
    fun mirroredForLeftHanded(): GuitarVoicing = copy(
        frets = frets.asReversed(),
        fingers = fingers.asReversed(),
        barre = barre?.let { b ->
            b.copy(
                fromString = 5 - b.toString,
                toString = 5 - b.fromString,
            )
        },
    )

    /** Builds a complete TalkBack description for screen-reader users. */
    fun accessibilityDescription(
        chord: ChordSymbol,
        voicingIndex: Int,
        totalVoicings: Int,
        leftHanded: Boolean = false,
        preferFlats: Boolean = false,
    ): String {
        val orderedFrets = if (leftHanded) frets.asReversed() else frets
        val stringsSummary = orderedFrets.joinToString(", ") { fret ->
            when {
                fret < 0 -> "muted"
                fret == 0 -> "open"
                else -> "fret $fret"
            }
        }
        val positionNote = if (baseFret > 1) ", starting at fret $baseFret" else ""
        val handednessNote = if (leftHanded) ", left-handed view" else ""
        val countNote = if (totalVoicings > 1) ", voicing ${voicingIndex + 1} of $totalVoicings" else ""
        return "${chord.spokenName(preferFlats)} guitar chord$countNote$positionNote$handednessNote, strings $stringsSummary"
    }
}

/**
 * Curated pure-Kotlin 6-string guitar chord voicing bank covering all 12 pitch classes × 10
 * chord qualities with 2–3 ergonomic voicings per chord and Standard / Drop-D adaptations.
 */
object GuitarVoicingLibrary {

    private const val MAX_FRET = 15

    fun voicingsFor(
        chord: ChordSymbol,
        tuning: GuitarTuning = GuitarTuning.STANDARD,
    ): List<GuitarVoicing> {
        val raw = buildList {
            if (tuning.isDropD) {
                addAll(dropDOpenVoicingsFor(chord))
            }
            addAll(openVoicingsFor(chord, tuning))
            eShapeVoicingFor(chord, tuning)?.let { add(it) }
            aShapeVoicingFor(chord)?.let { add(it) }
            dShapeVoicingFor(chord)?.let { add(it) }
        }

        val adapted = if (tuning.isDropD) {
            raw.mapNotNull { candidate ->
                if (candidate.id.startsWith("dropd_")) candidate else adaptForDropD(candidate, chord.quality)
            }
        } else {
            raw
        }

        val unique = ArrayList<GuitarVoicing>(3)
        val seenFrets = HashSet<List<Int>>()
        for (voicing in adapted) {
            if (isValid(voicing, chord.quality) && seenFrets.add(voicing.frets)) {
                unique.add(voicing)
                if (unique.size >= 3) break
            }
        }
        if (unique.isEmpty()) {
            // Guaranteed fallback via A-shape (low E already muted, works in every tuning)
            fallbackAShape(chord)?.let { if (isValid(it, chord.quality)) unique.add(it) }
        }
        return unique
    }

    private fun openVoicingsFor(
        chord: ChordSymbol,
        tuning: GuitarTuning,
    ): List<GuitarVoicing> {
        // In Drop D we supply dedicated Drop D low-string open voicings first; skip open E/G/etc. shapes that need retuning unless adapted later
        val key = chord.root to chord.quality
        val shapes = OPEN_SHAPES[key] ?: return emptyList()
        if (tuning.isDropD) {
            // Retain open voicings cleanly adaptable (A/D/C shapes with muted 6th string adapt identically)
            return shapes
        }
        return shapes
    }

    private fun dropDOpenVoicingsFor(chord: ChordSymbol): List<GuitarVoicing> {
        val list = ArrayList<GuitarVoicing>(2)
        if (chord.quality == ChordQuality.POWER_5) {
            val offset = (chord.root.semitone - 2 + 12) % 12
            if (offset == 0) {
                list.add(
                    makeVoicing(
                        id = "dropd_open_d5",
                        frets = listOf(0, 0, 0, -1, -1, -1),
                        fingers = listOf(0, 0, 0, 0, 0, 0),
                        label = "Drop D Open",
                    ),
                )
            } else {
                list.add(
                    makeVoicing(
                        id = "dropd_power_${offset}",
                        frets = listOf(offset, offset, offset, -1, -1, -1),
                        fingers = listOf(1, 1, 1, 0, 0, 0),
                        barre = BarreSpan(fret = offset, fromString = 0, toString = 2, finger = 1),
                        label = "Drop D 1-Finger",
                    ),
                )
            }
        }
        DROP_D_CURATED[chord.root to chord.quality]?.let { list.addAll(it) }
        return list
    }

    private fun eShapeVoicingFor(
        chord: ChordSymbol,
        tuning: GuitarTuning,
    ): GuitarVoicing? {
        if (tuning.isDropD) return null
        val r = (chord.root.semitone - 4 + 12) % 12
        if (r == 0) return null // Covered by curated Open E shapes
        return when (chord.quality) {
            ChordQuality.MAJOR -> makeVoicing(
                id = "e_maj_$r",
                frets = listOf(r, r + 2, r + 2, r + 1, r, r),
                fingers = listOf(1, 3, 4, 2, 1, 1),
                barre = BarreSpan(fret = r, fromString = 0, toString = 5, finger = 1),
                label = "E-shape Barre",
            )
            ChordQuality.MINOR -> makeVoicing(
                id = "e_min_$r",
                frets = listOf(r, r + 2, r + 2, r, r, r),
                fingers = listOf(1, 3, 4, 1, 1, 1),
                barre = BarreSpan(fret = r, fromString = 0, toString = 5, finger = 1),
                label = "Em-shape Barre",
            )
            ChordQuality.SEVENTH -> makeVoicing(
                id = "e_7_$r",
                frets = listOf(r, r + 2, r, r + 1, r, r),
                fingers = listOf(1, 3, 1, 2, 1, 1),
                barre = BarreSpan(fret = r, fromString = 0, toString = 5, finger = 1),
                label = "E7-shape Barre",
            )
            ChordQuality.MAJOR_SEVENTH -> makeVoicing(
                id = "e_maj7_$r",
                frets = listOf(r, -1, r + 1, r + 1, r, -1),
                fingers = listOf(1, 0, 3, 4, 2, 0),
                label = "6th-Root Shell",
            )
            ChordQuality.MINOR_SEVENTH -> makeVoicing(
                id = "e_m7_$r",
                frets = listOf(r, r + 2, r, r, r, r),
                fingers = listOf(1, 3, 1, 1, 1, 1),
                barre = BarreSpan(fret = r, fromString = 0, toString = 5, finger = 1),
                label = "Em7-shape Barre",
            )
            ChordQuality.SUS2 -> if (r >= 2) {
                makeVoicing(
                    id = "e_sus2_$r",
                    frets = listOf(r, -1, r + 2, r - 1, r, -1),
                    fingers = listOf(2, 0, 4, 1, 3, 0),
                    label = "6th-Root Sus2",
                )
            } else {
                null
            }
            ChordQuality.SUS4 -> makeVoicing(
                id = "e_sus4_$r",
                frets = listOf(r, r + 2, r + 2, r + 2, r, r),
                fingers = listOf(1, 2, 3, 4, 1, 1),
                barre = BarreSpan(fret = r, fromString = 0, toString = 5, finger = 1),
                label = "Esus4-shape Barre",
            )
            ChordQuality.ADD9 -> makeVoicing(
                id = "e_add9_$r",
                frets = listOf(r, -1, r + 2, r + 1, r, r + 2),
                fingers = listOf(1, 0, 3, 2, 1, 4),
                barre = BarreSpan(fret = r, fromString = 0, toString = 4, finger = 1),
                label = "6th-Root Add9",
            )
            ChordQuality.DIMINISHED -> makeVoicing(
                id = "e_dim_$r",
                frets = listOf(r, r + 1, r + 2, r, -1, -1),
                fingers = listOf(1, 2, 4, 1, 0, 0),
                barre = BarreSpan(fret = r, fromString = 0, toString = 3, finger = 1),
                label = "6th-Root Dim",
            )
            ChordQuality.POWER_5 -> makeVoicing(
                id = "e_5_$r",
                frets = listOf(r, r + 2, r + 2, -1, -1, -1),
                fingers = listOf(1, 3, 4, 0, 0, 0),
                label = "6th-Root Power",
            )
        }
    }

    private fun aShapeVoicingFor(chord: ChordSymbol): GuitarVoicing? {
        val r = (chord.root.semitone - 9 + 12) % 12
        if (r == 0) return null // Covered by curated Open A shapes
        return buildAShape(chord.quality, r)
    }

    private fun fallbackAShape(chord: ChordSymbol): GuitarVoicing? {
        val r = ((chord.root.semitone - 9 + 12) % 12).let { if (it == 0) 12 else it }
        return buildAShape(chord.quality, r)
    }

    private fun buildAShape(quality: ChordQuality, r: Int): GuitarVoicing? = when (quality) {
        ChordQuality.MAJOR -> makeVoicing(
            id = "a_maj_$r",
            frets = listOf(-1, r, r + 2, r + 2, r + 2, r),
            fingers = listOf(0, 1, 2, 3, 4, 1),
            barre = BarreSpan(fret = r, fromString = 1, toString = 5, finger = 1),
            label = "A-shape Barre",
        )
        ChordQuality.MINOR -> makeVoicing(
            id = "a_min_$r",
            frets = listOf(-1, r, r + 2, r + 2, r + 1, r),
            fingers = listOf(0, 1, 3, 4, 2, 1),
            barre = BarreSpan(fret = r, fromString = 1, toString = 5, finger = 1),
            label = "Am-shape Barre",
        )
        ChordQuality.SEVENTH -> makeVoicing(
            id = "a_7_$r",
            frets = listOf(-1, r, r + 2, r, r + 2, r),
            fingers = listOf(0, 1, 3, 1, 4, 1),
            barre = BarreSpan(fret = r, fromString = 1, toString = 5, finger = 1),
            label = "A7-shape Barre",
        )
        ChordQuality.MAJOR_SEVENTH -> makeVoicing(
            id = "a_maj7_$r",
            frets = listOf(-1, r, r + 2, r + 1, r + 2, r),
            fingers = listOf(0, 1, 3, 2, 4, 1),
            barre = BarreSpan(fret = r, fromString = 1, toString = 5, finger = 1),
            label = "Amaj7-shape Barre",
        )
        ChordQuality.MINOR_SEVENTH -> makeVoicing(
            id = "a_m7_$r",
            frets = listOf(-1, r, r + 2, r, r + 1, r),
            fingers = listOf(0, 1, 3, 1, 2, 1),
            barre = BarreSpan(fret = r, fromString = 1, toString = 5, finger = 1),
            label = "Am7-shape Barre",
        )
        ChordQuality.SUS2 -> makeVoicing(
            id = "a_sus2_$r",
            frets = listOf(-1, r, r + 2, r + 2, r, r),
            fingers = listOf(0, 1, 3, 4, 1, 1),
            barre = BarreSpan(fret = r, fromString = 1, toString = 5, finger = 1),
            label = "Asus2-shape Barre",
        )
        ChordQuality.SUS4 -> makeVoicing(
            id = "a_sus4_$r",
            frets = listOf(-1, r, r + 2, r + 2, r + 3, r),
            fingers = listOf(0, 1, 2, 3, 4, 1),
            barre = BarreSpan(fret = r, fromString = 1, toString = 5, finger = 1),
            label = "Asus4-shape Barre",
        )
        ChordQuality.ADD9 -> makeVoicing(
            id = "a_add9_$r",
            frets = listOf(-1, r, r + 2, r + 4, r + 2, -1),
            fingers = listOf(0, 1, 2, 4, 3, 0),
            label = "5th-Root Add9",
        )
        ChordQuality.DIMINISHED -> makeVoicing(
            id = "a_dim_$r",
            frets = listOf(-1, r, r + 1, r + 2, r + 1, -1),
            fingers = listOf(0, 1, 2, 4, 3, 0),
            label = "5th-Root Dim",
        )
        ChordQuality.POWER_5 -> makeVoicing(
            id = "a_5_$r",
            frets = listOf(-1, r, r + 2, r + 2, -1, -1),
            fingers = listOf(0, 1, 3, 4, 0, 0),
            label = "5th-Root Power",
        )
    }

    private fun dShapeVoicingFor(chord: ChordSymbol): GuitarVoicing? {
        val r = (chord.root.semitone - 2 + 12) % 12
        if (r == 0) return null // Covered by curated Open D shapes
        return when (chord.quality) {
            ChordQuality.MAJOR -> makeVoicing(
                id = "d_maj_$r",
                frets = listOf(-1, -1, r, r + 2, r + 3, r + 2),
                fingers = listOf(0, 0, 1, 2, 4, 3),
                label = "D-shape High",
            )
            ChordQuality.MINOR -> makeVoicing(
                id = "d_min_$r",
                frets = listOf(-1, -1, r, r + 2, r + 3, r + 1),
                fingers = listOf(0, 0, 1, 3, 4, 2),
                label = "Dm-shape High",
            )
            ChordQuality.SEVENTH -> makeVoicing(
                id = "d_7_$r",
                frets = listOf(-1, -1, r, r + 2, r + 1, r + 2),
                fingers = listOf(0, 0, 1, 3, 2, 4),
                label = "D7-shape High",
            )
            ChordQuality.MAJOR_SEVENTH -> makeVoicing(
                id = "d_maj7_$r",
                frets = listOf(-1, -1, r, r + 2, r + 2, r + 2),
                fingers = listOf(0, 0, 1, 2, 2, 2),
                barre = BarreSpan(fret = r + 2, fromString = 3, toString = 5, finger = 2),
                label = "Dmaj7-shape High",
            )
            ChordQuality.MINOR_SEVENTH -> makeVoicing(
                id = "d_m7_$r",
                frets = listOf(-1, -1, r, r + 2, r + 1, r + 1),
                fingers = listOf(0, 0, 1, 3, 2, 2),
                barre = BarreSpan(fret = r + 1, fromString = 4, toString = 5, finger = 2),
                label = "Dm7-shape High",
            )
            ChordQuality.SUS2 -> makeVoicing(
                id = "d_sus2_$r",
                frets = listOf(-1, -1, r, r + 2, r + 3, r),
                fingers = listOf(0, 0, 1, 2, 3, 1),
                barre = BarreSpan(fret = r, fromString = 2, toString = 5, finger = 1),
                label = "Dsus2-shape High",
            )
            ChordQuality.SUS4 -> makeVoicing(
                id = "d_sus4_$r",
                frets = listOf(-1, -1, r, r + 2, r + 3, r + 3),
                fingers = listOf(0, 0, 1, 2, 3, 4),
                label = "Dsus4-shape High",
            )
            ChordQuality.DIMINISHED -> makeVoicing(
                id = "d_dim_$r",
                frets = listOf(-1, -1, r, r + 1, r + 3, r + 1),
                fingers = listOf(0, 0, 1, 2, 4, 3),
                label = "4th-Root Dim",
            )
            ChordQuality.POWER_5 -> makeVoicing(
                id = "d_5_$r",
                frets = listOf(-1, -1, r, r + 2, r + 3, -1),
                fingers = listOf(0, 0, 1, 2, 4, 0),
                label = "4th-Root Power",
            )
            ChordQuality.ADD9 -> null
        }
    }

    private fun adaptForDropD(
        voicing: GuitarVoicing,
        quality: ChordQuality,
    ): GuitarVoicing? {
        if (voicing.frets[0] < 0) return voicing
        // Muting low string avoids pitch mismatch on Drop D while keeping open/barre shapes intact
        val mutedFrets = voicing.frets.toMutableList().apply { set(0, -1) }
        val mutedFingers = voicing.fingers.toMutableList().apply { set(0, 0) }
        val adjustedBarre = voicing.barre?.let { b ->
            if (b.fromString == 0) {
                if (b.toString >= 2) b.copy(fromString = 1) else null
            } else {
                b
            }
        }
        val shifted = makeVoicing(
            id = "${voicing.id}_dropd_mute",
            frets = mutedFrets,
            fingers = mutedFingers,
            barre = adjustedBarre,
            label = voicing.label,
        )
        return shifted.takeIf { isValid(it, quality) }
    }

    private fun makeVoicing(
        id: String,
        frets: List<Int>,
        fingers: List<Int>,
        barre: BarreSpan? = null,
        label: String,
    ): GuitarVoicing {
        val positive = frets.filter { it > 0 }
        val baseFret = if (positive.isEmpty() || positive.max() <= 4) 1 else positive.min()
        return GuitarVoicing(
            id = id,
            frets = frets,
            fingers = fingers,
            barre = barre,
            baseFret = baseFret,
            label = label,
        )
    }

    internal fun isValid(voicing: GuitarVoicing, quality: ChordQuality): Boolean {
        if (voicing.frets.size != 6 || voicing.fingers.size != 6) return false
        val soundingCount = voicing.frets.count { it >= 0 }
        val minSounding = if (quality == ChordQuality.POWER_5) 2 else 3
        if (soundingCount < minSounding) return false

        for (i in 0..5) {
            val f = voicing.frets[i]
            val finger = voicing.fingers[i]
            if (f !in -1..MAX_FRET) return false
            if (f <= 0 && finger != 0) return false
            if (f > 0 && finger !in 1..4) return false
        }

        val positive = voicing.frets.filter { it > 0 }
        if (positive.isNotEmpty()) {
            val minPos = positive.min()
            val maxPos = positive.max()
            if (maxPos - minPos > 4) return false
            if (minPos < voicing.baseFret || maxPos > voicing.baseFret + 4) return false
        } else if (voicing.baseFret != 1) {
            return false
        }

        val barre = voicing.barre
        if (barre != null) {
            if (barre.fret !in voicing.baseFret..(voicing.baseFret + 4)) return false
            if (barre.fromString !in 0..4 || barre.toString !in (barre.fromString + 1)..5) return false
            if (barre.finger !in 1..4) return false
            val anchoredStrings = (barre.fromString..barre.toString).count { s ->
                voicing.frets[s] == barre.fret && voicing.fingers[s] == barre.finger
            }
            if (anchoredStrings < 2) return false
        }
        return true
    }

    private val DROP_D_CURATED: Map<Pair<PitchClass, ChordQuality>, List<GuitarVoicing>> = mapOf(
        (PitchClass.D to ChordQuality.MAJOR) to listOf(
            makeVoicing("dropd_open_d_maj", listOf(0, 0, 0, 2, 3, 2), listOf(0, 0, 0, 1, 3, 2), label = "Drop D Open"),
        ),
        (PitchClass.D to ChordQuality.MINOR) to listOf(
            makeVoicing("dropd_open_d_min", listOf(0, 0, 0, 2, 3, 1), listOf(0, 0, 0, 2, 3, 1), label = "Drop D Open"),
        ),
        (PitchClass.D to ChordQuality.SEVENTH) to listOf(
            makeVoicing("dropd_open_d_7", listOf(0, 0, 0, 2, 1, 2), listOf(0, 0, 0, 2, 1, 3), label = "Drop D Open"),
        ),
        (PitchClass.D to ChordQuality.MAJOR_SEVENTH) to listOf(
            makeVoicing(
                id = "dropd_open_d_maj7",
                frets = listOf(0, 0, 0, 2, 2, 2),
                fingers = listOf(0, 0, 0, 1, 1, 1),
                barre = BarreSpan(2, 3, 5, 1),
                label = "Drop D Open",
            ),
        ),
        (PitchClass.D to ChordQuality.MINOR_SEVENTH) to listOf(
            makeVoicing(
                id = "dropd_open_d_m7",
                frets = listOf(0, 0, 0, 2, 1, 1),
                fingers = listOf(0, 0, 0, 2, 1, 1),
                barre = BarreSpan(1, 4, 5, 1),
                label = "Drop D Open",
            ),
        ),
        (PitchClass.D to ChordQuality.SUS2) to listOf(
            makeVoicing("dropd_open_d_sus2", listOf(0, 0, 0, 2, 3, 0), listOf(0, 0, 0, 1, 3, 0), label = "Drop D Open"),
        ),
        (PitchClass.D to ChordQuality.SUS4) to listOf(
            makeVoicing("dropd_open_d_sus4", listOf(0, 0, 0, 2, 3, 3), listOf(0, 0, 0, 1, 3, 4), label = "Drop D Open"),
        ),
        (PitchClass.D to ChordQuality.ADD9) to listOf(
            makeVoicing("dropd_open_d_add9", listOf(0, 0, 4, 2, 3, 0), listOf(0, 0, 3, 1, 2, 0), label = "Drop D Open"),
        ),
        (PitchClass.D to ChordQuality.DIMINISHED) to listOf(
            makeVoicing("dropd_open_d_dim", listOf(0, -1, 0, 1, 3, 1), listOf(0, 0, 0, 1, 3, 2), label = "Drop D Open"),
        ),
        (PitchClass.E to ChordQuality.MINOR) to listOf(
            makeVoicing(
                id = "dropd_open_em",
                frets = listOf(2, 2, 2, 0, 0, 0),
                fingers = listOf(1, 1, 1, 0, 0, 0),
                barre = BarreSpan(2, 0, 2, 1),
                label = "Drop D Open",
            ),
        ),
        (PitchClass.E to ChordQuality.POWER_5) to listOf(
            makeVoicing(
                id = "dropd_e5",
                frets = listOf(2, 2, 2, -1, -1, -1),
                fingers = listOf(1, 1, 1, 0, 0, 0),
                barre = BarreSpan(2, 0, 2, 1),
                label = "Drop D 1-Finger",
            ),
        ),
        (PitchClass.G to ChordQuality.MAJOR) to listOf(
            makeVoicing("dropd_open_g", listOf(5, 2, 0, 0, 0, 3), listOf(4, 1, 0, 0, 0, 2), label = "Drop D G"),
        ),
    )

    private val OPEN_SHAPES: Map<Pair<PitchClass, ChordQuality>, List<GuitarVoicing>> = mapOf(
        // C
        (PitchClass.C to ChordQuality.MAJOR) to listOf(
            makeVoicing("open_c_maj", listOf(-1, 3, 2, 0, 1, 0), listOf(0, 3, 2, 0, 1, 0), label = "Open"),
        ),
        (PitchClass.C to ChordQuality.SEVENTH) to listOf(
            makeVoicing("open_c_7", listOf(-1, 3, 2, 3, 1, 0), listOf(0, 3, 2, 4, 1, 0), label = "Open"),
        ),
        (PitchClass.C to ChordQuality.MAJOR_SEVENTH) to listOf(
            makeVoicing("open_c_maj7", listOf(-1, 3, 2, 0, 0, 0), listOf(0, 3, 2, 0, 0, 0), label = "Open"),
        ),
        (PitchClass.C to ChordQuality.SUS2) to listOf(
            makeVoicing("open_c_sus2", listOf(-1, 3, 0, 0, 3, 3), listOf(0, 2, 0, 0, 3, 4), label = "Open"),
        ),
        (PitchClass.C to ChordQuality.SUS4) to listOf(
            makeVoicing(
                id = "open_c_sus4",
                frets = listOf(-1, 3, 3, 0, 1, 1),
                fingers = listOf(0, 3, 4, 0, 1, 1),
                barre = BarreSpan(1, 4, 5, 1),
                label = "Open",
            ),
        ),
        (PitchClass.C to ChordQuality.ADD9) to listOf(
            makeVoicing("open_c_add9", listOf(-1, 3, 2, 0, 3, 0), listOf(0, 2, 1, 0, 3, 0), label = "Open"),
        ),

        // D
        (PitchClass.D to ChordQuality.MAJOR) to listOf(
            makeVoicing("open_d_maj", listOf(-1, -1, 0, 2, 3, 2), listOf(0, 0, 0, 1, 3, 2), label = "Open"),
        ),
        (PitchClass.D to ChordQuality.MINOR) to listOf(
            makeVoicing("open_d_min", listOf(-1, -1, 0, 2, 3, 1), listOf(0, 0, 0, 2, 3, 1), label = "Open"),
        ),
        (PitchClass.D to ChordQuality.SEVENTH) to listOf(
            makeVoicing("open_d_7", listOf(-1, -1, 0, 2, 1, 2), listOf(0, 0, 0, 2, 1, 3), label = "Open"),
        ),
        (PitchClass.D to ChordQuality.MAJOR_SEVENTH) to listOf(
            makeVoicing(
                id = "open_d_maj7",
                frets = listOf(-1, -1, 0, 2, 2, 2),
                fingers = listOf(0, 0, 0, 1, 1, 1),
                barre = BarreSpan(2, 3, 5, 1),
                label = "Open",
            ),
        ),
        (PitchClass.D to ChordQuality.MINOR_SEVENTH) to listOf(
            makeVoicing(
                id = "open_d_m7",
                frets = listOf(-1, -1, 0, 2, 1, 1),
                fingers = listOf(0, 0, 0, 2, 1, 1),
                barre = BarreSpan(1, 4, 5, 1),
                label = "Open",
            ),
        ),
        (PitchClass.D to ChordQuality.SUS2) to listOf(
            makeVoicing("open_d_sus2", listOf(-1, -1, 0, 2, 3, 0), listOf(0, 0, 0, 1, 3, 0), label = "Open"),
        ),
        (PitchClass.D to ChordQuality.SUS4) to listOf(
            makeVoicing("open_d_sus4", listOf(-1, -1, 0, 2, 3, 3), listOf(0, 0, 0, 1, 3, 4), label = "Open"),
        ),
        (PitchClass.D to ChordQuality.ADD9) to listOf(
            makeVoicing("open_d_add9", listOf(-1, 5, 4, 2, 3, 0), listOf(0, 4, 3, 1, 2, 0), label = "Open Hybrid"),
        ),
        (PitchClass.D to ChordQuality.DIMINISHED) to listOf(
            makeVoicing("open_d_dim", listOf(-1, -1, 0, 1, 3, 1), listOf(0, 0, 0, 1, 3, 2), label = "Open"),
        ),
        (PitchClass.D to ChordQuality.POWER_5) to listOf(
            makeVoicing("open_d_5", listOf(-1, -1, 0, 2, 3, -1), listOf(0, 0, 0, 1, 3, 0), label = "Open"),
        ),

        // E
        (PitchClass.E to ChordQuality.MAJOR) to listOf(
            makeVoicing("open_e_maj", listOf(0, 2, 2, 1, 0, 0), listOf(0, 2, 3, 1, 0, 0), label = "Open"),
        ),
        (PitchClass.E to ChordQuality.MINOR) to listOf(
            makeVoicing("open_e_min", listOf(0, 2, 2, 0, 0, 0), listOf(0, 2, 3, 0, 0, 0), label = "Open"),
        ),
        (PitchClass.E to ChordQuality.SEVENTH) to listOf(
            makeVoicing("open_e_7", listOf(0, 2, 0, 1, 0, 0), listOf(0, 2, 0, 1, 0, 0), label = "Open"),
        ),
        (PitchClass.E to ChordQuality.MAJOR_SEVENTH) to listOf(
            makeVoicing("open_e_maj7", listOf(0, 2, 1, 1, 0, 0), listOf(0, 3, 1, 2, 0, 0), label = "Open"),
        ),
        (PitchClass.E to ChordQuality.MINOR_SEVENTH) to listOf(
            makeVoicing("open_e_m7", listOf(0, 2, 0, 0, 0, 0), listOf(0, 2, 0, 0, 0, 0), label = "Open"),
        ),
        (PitchClass.E to ChordQuality.SUS2) to listOf(
            makeVoicing("open_e_sus2", listOf(0, 2, 4, 4, 0, 0), listOf(0, 1, 3, 4, 0, 0), label = "Open"),
        ),
        (PitchClass.E to ChordQuality.SUS4) to listOf(
            makeVoicing("open_e_sus4", listOf(0, 2, 2, 2, 0, 0), listOf(0, 2, 3, 4, 0, 0), label = "Open"),
        ),
        (PitchClass.E to ChordQuality.ADD9) to listOf(
            makeVoicing("open_e_add9", listOf(0, 2, 4, 1, 0, 0), listOf(0, 2, 4, 1, 0, 0), label = "Open"),
        ),
        (PitchClass.E to ChordQuality.DIMINISHED) to listOf(
            makeVoicing("open_e_dim", listOf(0, 1, 2, 0, -1, -1), listOf(0, 1, 2, 0, 0, 0), label = "Open"),
        ),
        (PitchClass.E to ChordQuality.POWER_5) to listOf(
            makeVoicing("open_e_5", listOf(0, 2, 2, -1, -1, -1), listOf(0, 1, 2, 0, 0, 0), label = "Open"),
        ),

        // F
        (PitchClass.F to ChordQuality.MAJOR) to listOf(
            makeVoicing(
                id = "open_f_small",
                frets = listOf(-1, -1, 3, 2, 1, 1),
                fingers = listOf(0, 0, 3, 2, 1, 1),
                barre = BarreSpan(1, 4, 5, 1),
                label = "Compact Open",
            ),
        ),
        (PitchClass.F to ChordQuality.MAJOR_SEVENTH) to listOf(
            makeVoicing("open_f_maj7", listOf(-1, -1, 3, 2, 1, 0), listOf(0, 0, 3, 2, 1, 0), label = "Open"),
        ),
        (PitchClass.F to ChordQuality.ADD9) to listOf(
            makeVoicing("open_f_add9", listOf(-1, -1, 3, 2, 1, 3), listOf(0, 0, 3, 2, 1, 4), label = "Open"),
        ),

        // G
        (PitchClass.G to ChordQuality.MAJOR) to listOf(
            makeVoicing("open_g_maj", listOf(3, 2, 0, 0, 0, 3), listOf(2, 1, 0, 0, 0, 3), label = "Open"),
        ),
        (PitchClass.G to ChordQuality.SEVENTH) to listOf(
            makeVoicing("open_g_7", listOf(3, 2, 0, 0, 0, 1), listOf(3, 2, 0, 0, 0, 1), label = "Open"),
        ),
        (PitchClass.G to ChordQuality.MAJOR_SEVENTH) to listOf(
            makeVoicing("open_g_maj7", listOf(3, 2, 0, 0, 0, 2), listOf(3, 1, 0, 0, 0, 2), label = "Open"),
        ),
        (PitchClass.G to ChordQuality.SUS2) to listOf(
            makeVoicing("open_g_sus2", listOf(3, 0, 0, 0, 3, 3), listOf(2, 0, 0, 0, 3, 4), label = "Open"),
        ),
        (PitchClass.G to ChordQuality.SUS4) to listOf(
            makeVoicing("open_g_sus4", listOf(3, 3, 0, 0, 1, 3), listOf(2, 3, 0, 0, 1, 4), label = "Open"),
        ),
        (PitchClass.G to ChordQuality.ADD9) to listOf(
            makeVoicing("open_g_add9", listOf(3, 2, 0, 2, 0, 3), listOf(2, 1, 0, 3, 0, 4), label = "Open"),
        ),

        // A
        (PitchClass.A to ChordQuality.MAJOR) to listOf(
            makeVoicing("open_a_maj", listOf(-1, 0, 2, 2, 2, 0), listOf(0, 0, 1, 2, 3, 0), label = "Open"),
        ),
        (PitchClass.A to ChordQuality.MINOR) to listOf(
            makeVoicing("open_a_min", listOf(-1, 0, 2, 2, 1, 0), listOf(0, 0, 2, 3, 1, 0), label = "Open"),
        ),
        (PitchClass.A to ChordQuality.SEVENTH) to listOf(
            makeVoicing("open_a_7", listOf(-1, 0, 2, 0, 2, 0), listOf(0, 0, 2, 0, 3, 0), label = "Open"),
        ),
        (PitchClass.A to ChordQuality.MAJOR_SEVENTH) to listOf(
            makeVoicing("open_a_maj7", listOf(-1, 0, 2, 1, 2, 0), listOf(0, 0, 2, 1, 3, 0), label = "Open"),
        ),
        (PitchClass.A to ChordQuality.MINOR_SEVENTH) to listOf(
            makeVoicing("open_a_m7", listOf(-1, 0, 2, 0, 1, 0), listOf(0, 0, 2, 0, 1, 0), label = "Open"),
        ),
        (PitchClass.A to ChordQuality.SUS2) to listOf(
            makeVoicing("open_a_sus2", listOf(-1, 0, 2, 2, 0, 0), listOf(0, 0, 2, 3, 0, 0), label = "Open"),
        ),
        (PitchClass.A to ChordQuality.SUS4) to listOf(
            makeVoicing("open_a_sus4", listOf(-1, 0, 2, 2, 3, 0), listOf(0, 0, 1, 2, 3, 0), label = "Open"),
        ),
        (PitchClass.A to ChordQuality.ADD9) to listOf(
            makeVoicing("open_a_add9", listOf(-1, 0, 2, 4, 2, 0), listOf(0, 0, 1, 4, 2, 0), label = "Open"),
        ),
        (PitchClass.A to ChordQuality.DIMINISHED) to listOf(
            makeVoicing("open_a_dim", listOf(-1, 0, 1, 2, 1, -1), listOf(0, 0, 1, 3, 2, 0), label = "Open"),
        ),
        (PitchClass.A to ChordQuality.POWER_5) to listOf(
            makeVoicing("open_a_5", listOf(-1, 0, 2, 2, -1, -1), listOf(0, 0, 1, 2, 0, 0), label = "Open"),
        ),

        // B
        (PitchClass.B to ChordQuality.SEVENTH) to listOf(
            makeVoicing("open_b_7", listOf(-1, 2, 1, 2, 0, 2), listOf(0, 2, 1, 3, 0, 4), label = "Open"),
        ),
        (PitchClass.B to ChordQuality.MINOR_SEVENTH) to listOf(
            makeVoicing("open_b_m7", listOf(-1, 2, 0, 2, 0, 2), listOf(0, 1, 0, 2, 0, 3), label = "Open"),
        ),
    )
}
