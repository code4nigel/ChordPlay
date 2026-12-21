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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LyricMarqueeMathTest {

    @Test
    fun shortLineSyncedLineStaysStationary() {
        val offsetStart = computeLineSyncedMarqueeOffset(
            nowMs = 1_000L,
            lineStartMs = 1_000L,
            lineEndMs = 5_000L,
            textWidthPx = 240f,
            viewportWidthPx = 300f,
        )
        val offsetMid = computeLineSyncedMarqueeOffset(
            nowMs = 3_000L,
            lineStartMs = 1_000L,
            lineEndMs = 5_000L,
            textWidthPx = 300f,
            viewportWidthPx = 300f,
        )
        assertEquals(0f, offsetStart)
        assertEquals(0f, offsetMid)
    }

    @Test
    fun longLineSyncedLineHoldsGlidesAndClamps() {
        val viewport = 300f
        val textWidth = 500f
        val maxOffset = textWidth - viewport

        // Lead hold stays at 0
        val atStart = computeLineSyncedMarqueeOffset(1_000L, 1_000L, 11_000L, textWidth, viewport)
        val inLead = computeLineSyncedMarqueeOffset(2_000L, 1_000L, 11_000L, textWidth, viewport)
        assertEquals(0f, atStart)
        assertEquals(0f, inLead)

        // Mid-line smoothly glides monotonically
        val at30 = computeLineSyncedMarqueeOffset(4_000L, 1_000L, 11_000L, textWidth, viewport)
        val at50 = computeLineSyncedMarqueeOffset(6_000L, 1_000L, 11_000L, textWidth, viewport)
        val at70 = computeLineSyncedMarqueeOffset(8_000L, 1_000L, 11_000L, textWidth, viewport)
        assertTrue(at30 > 0f && at30 < at50, "expected $at30 between 0 and $at50")
        assertTrue(at50 < at70 && at70 < maxOffset, "expected $at50 < $at70 < $maxOffset")

        // Tail hold and past-end clamp at maxOffset
        val inTail = computeLineSyncedMarqueeOffset(10_200L, 1_000L, 11_000L, textWidth, viewport)
        val afterEnd = computeLineSyncedMarqueeOffset(15_000L, 1_000L, 11_000L, textWidth, viewport)
        assertEquals(maxOffset, inTail)
        assertEquals(maxOffset, afterEnd)
    }

    @Test
    fun shortWordSyncedLineStaysStationary() {
        val words = listOf(
            WordSpanBounds(0L, 500L, 0f, 80f),
            WordSpanBounds(500L, 1_000L, 90f, 170f),
            WordSpanBounds(1_000L, 1_500L, 180f, 250f),
        )
        assertEquals(0f, computeWordSyncedMarqueeOffset(0L, words, 250f, 300f))
        assertEquals(0f, computeWordSyncedMarqueeOffset(750L, words, 250f, 300f))
        assertEquals(0f, computeWordSyncedMarqueeOffset(1_500L, words, 250f, 300f))
    }

    @Test
    fun longWordSyncedLineKeepsUpcomingWordsAndClamps() {
        val words = listOf(
            WordSpanBounds(0L, 1_000L, 0f, 90f),
            WordSpanBounds(1_000L, 2_000L, 100f, 190f),
            WordSpanBounds(2_000L, 3_000L, 200f, 310f),
            WordSpanBounds(3_000L, 4_000L, 320f, 430f),
            WordSpanBounds(4_000L, 5_000L, 440f, 560f),
            WordSpanBounds(5_000L, 6_000L, 570f, 680f),
        )
        val textWidth = 680f
        val viewport = 300f
        val maxOffset = textWidth - viewport

        // At word 0 start, offset is 0
        assertEquals(0f, computeWordSyncedMarqueeOffset(0L, words, textWidth, viewport))

        // While singing word 1 (100..190), word 3 (320..430) is 2 words ahead -> should scroll right
        // but never push word 1's left edge (100f) off-screen
        val atWord2 = computeWordSyncedMarqueeOffset(2_000L, words, textWidth, viewport)
        assertTrue(atWord2 > 0f, "expected scrolling by word 2, got $atWord2")
        assertTrue(atWord2 <= words[2].leftPx, "active word start must remain visible: $atWord2 <= ${words[2].leftPx}")

        // Verify monotonic glide across the line
        val samples = (0..6000 step 500).map { t ->
            computeWordSyncedMarqueeOffset(t.toLong(), words, textWidth, viewport)
        }
        for (i in 1 until samples.size) {
            assertTrue(samples[i] >= samples[i - 1], "marquee moved backward at step $i: $samples")
        }

        // At word 3 (3000ms), upcoming word 5 ends at 680 -> target clamped to maxOffset (380),
        // constrained by word 3 left (320) until word 4 starts
        val atWord4 = computeWordSyncedMarqueeOffset(4_000L, words, textWidth, viewport)
        assertEquals(maxOffset, atWord4)

        // After end, stays clamped at maxOffset
        assertEquals(maxOffset, computeWordSyncedMarqueeOffset(9_000L, words, textWidth, viewport))
    }

    @Test
    fun edgeFadesReflectOverflowPosition() {
        assertEquals(
            LyricMarqueeEdgeFades(fadeLeft = false, fadeRight = false),
            computeMarqueeEdgeFades(offsetPx = 0f, textWidthPx = 250f, viewportWidthPx = 300f),
        )
        assertEquals(
            LyricMarqueeEdgeFades(fadeLeft = false, fadeRight = true),
            computeMarqueeEdgeFades(offsetPx = 0f, textWidthPx = 500f, viewportWidthPx = 300f),
        )
        val mid = computeMarqueeEdgeFades(offsetPx = 100f, textWidthPx = 500f, viewportWidthPx = 300f)
        assertTrue(mid.fadeLeft)
        assertTrue(mid.fadeRight)
        val end = computeMarqueeEdgeFades(offsetPx = 200f, textWidthPx = 500f, viewportWidthPx = 300f)
        assertTrue(end.fadeLeft)
        assertFalse(end.fadeRight)
    }
}
