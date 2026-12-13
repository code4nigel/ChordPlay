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
package com.music.bitchord.data

import java.time.LocalDate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeasonalRemoteConfigTest {

    @Test
    fun `available before end date when active`() {
        assertTrue(
            SeasonalRemoteConfig.isSeasonAvailable(
                active = true,
                endDate = "2026-12-26",
                today = LocalDate.of(2026, 12, 25),
            ),
        )
    }

    @Test
    fun `disabled on end date 26 dec 2026`() {
        assertFalse(
            SeasonalRemoteConfig.isSeasonAvailable(
                active = true,
                endDate = "2026-12-26",
                today = LocalDate.of(2026, 12, 26),
            ),
        )
    }

    @Test
    fun `disabled after end date`() {
        assertFalse(
            SeasonalRemoteConfig.isSeasonAvailable(
                active = true,
                endDate = "2026-12-26",
                today = LocalDate.of(2026, 12, 27),
            ),
        )
    }

    @Test
    fun `disabled when remote active is false even before end date`() {
        assertFalse(
            SeasonalRemoteConfig.isSeasonAvailable(
                active = false,
                endDate = "2026-12-26",
                today = LocalDate.of(2026, 12, 13),
            ),
        )
    }

    @Test
    fun `available when active and end date is null`() {
        assertTrue(
            SeasonalRemoteConfig.isSeasonAvailable(
                active = true,
                endDate = null,
                today = LocalDate.of(2026, 12, 13),
            ),
        )
    }
}
