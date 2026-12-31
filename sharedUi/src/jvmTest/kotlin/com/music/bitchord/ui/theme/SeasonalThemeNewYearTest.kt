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
package com.music.bitchord.ui.theme

import com.music.bitchord.ui.screens.NEW_YEAR_GREETINGS
import com.music.bitchord.ui.screens.getMusicalGreeting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeasonalThemeNewYearTest {

    @Test
    fun isNewYearSeason_matchesOnlyJan1ThroughJan3() {
        assertTrue(SeasonalThemeState.isNewYearSeason(month = 1, dayOfMonth = 1))
        assertTrue(SeasonalThemeState.isNewYearSeason(month = 1, dayOfMonth = 2))
        assertTrue(SeasonalThemeState.isNewYearSeason(month = 1, dayOfMonth = 3))

        assertFalse(SeasonalThemeState.isNewYearSeason(month = 12, dayOfMonth = 31))
        assertFalse(SeasonalThemeState.isNewYearSeason(month = 1, dayOfMonth = 4))
        assertFalse(SeasonalThemeState.isNewYearSeason(month = 2, dayOfMonth = 1))
    }

    @Test
    fun resolveForDate_prioritizesNewYearAndWinterWindows() {
        assertEquals(SeasonalTheme.NEW_YEAR, SeasonalThemeState.resolveForDate(1, 1))
        assertEquals(SeasonalTheme.NEW_YEAR, SeasonalThemeState.resolveForDate(1, 2))
        assertEquals(SeasonalTheme.NEW_YEAR, SeasonalThemeState.resolveForDate(1, 3))
        assertEquals(SeasonalTheme.OFF, SeasonalThemeState.resolveForDate(1, 4))

        assertEquals(SeasonalTheme.WINTER, SeasonalThemeState.resolveForDate(12, 10))
        assertEquals(SeasonalTheme.WINTER, SeasonalThemeState.resolveForDate(12, 25))
        assertEquals(SeasonalTheme.OFF, SeasonalThemeState.resolveForDate(12, 26))
        assertEquals(SeasonalTheme.OFF, SeasonalThemeState.resolveForDate(12, 31))
    }

    @Test
    fun getMusicalGreeting_usesOnlyNewYearLinesWhenActive() {
        assertEquals(6, NEW_YEAR_GREETINGS.size)
        for (i in 0 until NEW_YEAR_GREETINGS.size) {
            val picked = getMusicalGreeting(
                isNewYearTheme = true,
                rollProvider = { i },
            )
            assertTrue("Unexpected greeting in New Year mode: $picked", picked in NEW_YEAR_GREETINGS)
        }
        val excluded = NEW_YEAR_GREETINGS.first()
        val next = getMusicalGreeting(
            excluding = excluded,
            isNewYearTheme = true,
            rollProvider = { 0 },
        )
        assertTrue(next in NEW_YEAR_GREETINGS && next != excluded)
    }

    @Test
    fun getMusicalGreeting_neverUsesNewYearLinesWhenOff() {
        for (roll in 0 until 20) {
            val picked = getMusicalGreeting(
                isNewYearTheme = false,
                rollProvider = { bound -> roll % bound },
            )
            assertFalse("New Year greeting leaked outside New Year mode: $picked", picked in NEW_YEAR_GREETINGS)
        }
    }
}
