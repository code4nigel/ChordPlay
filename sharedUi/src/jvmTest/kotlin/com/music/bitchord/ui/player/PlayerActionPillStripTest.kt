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

class PlayerActionPillStripTest {

    @Test
    fun formatDownloadPillLabelFormatsPercentagesAndSavingState() {
        val saving = "Saving…"

        assertEquals("0%", formatDownloadPillLabel(0f, saving))
        assertEquals("42%", formatDownloadPillLabel(0.42f, saving))
        assertEquals("99%", formatDownloadPillLabel(0.99f, saving))
        assertEquals(saving, formatDownloadPillLabel(0.995f, saving))
        assertEquals(saving, formatDownloadPillLabel(1f, saving))
    }

    @Test
    fun formatDownloadPillLabelClampsOutOfRangeValues() {
        val saving = "Saving…"

        assertEquals("0%", formatDownloadPillLabel(-0.25f, saving))
        assertEquals(saving, formatDownloadPillLabel(1.5f, saving))
    }
}
