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
package com.music.bitchord.data.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class ProgressBarSettingsTest {

    @Test
    fun defaultsMatchExpectedValues() {
        assertEquals(1.0f, AppSettings.squiggleFrequency.value, 0.0001f)
        assertEquals(1.0f, AppSettings.squiggleAmplitude.value, 0.0001f)
        assertEquals(3.4f, AppSettings.silkStrandsStrokeWidthDp.value, 0.0001f)
        assertEquals(3.1f, AppSettings.neonWaveStrokeWidthDp.value, 0.0001f)
    }

    @Test
    fun squiggleFrequencyClampsToExtendedRange() {
        assertEquals(0.10f, AppSettings.clampSquiggleFrequency(0.0f), 0.0001f)
        assertEquals(0.10f, AppSettings.clampSquiggleFrequency(0.10f), 0.0001f)
        assertEquals(0.25f, AppSettings.clampSquiggleFrequency(0.25f), 0.0001f)
        assertEquals(1.5f, AppSettings.clampSquiggleFrequency(1.5f), 0.0001f)
        assertEquals(2.2f, AppSettings.clampSquiggleFrequency(5.0f), 0.0001f)
    }

    @Test
    fun squiggleAmplitudeClampsToExpectedRange() {
        assertEquals(0.2f, AppSettings.clampSquiggleAmplitude(-1.0f), 0.0001f)
        assertEquals(0.2f, AppSettings.clampSquiggleAmplitude(0.2f), 0.0001f)
        assertEquals(1.25f, AppSettings.clampSquiggleAmplitude(1.25f), 0.0001f)
        assertEquals(2.0f, AppSettings.clampSquiggleAmplitude(3.5f), 0.0001f)
    }

    @Test
    fun waveStrokeWidthClampsToExpectedRange() {
        assertEquals(1.4f, AppSettings.clampWaveStrokeWidthDp(0.5f), 0.0001f)
        assertEquals(1.4f, AppSettings.clampWaveStrokeWidthDp(1.4f), 0.0001f)
        assertEquals(3.2f, AppSettings.clampWaveStrokeWidthDp(3.2f), 0.0001f)
        assertEquals(5.5f, AppSettings.clampWaveStrokeWidthDp(8.0f), 0.0001f)
    }
}
