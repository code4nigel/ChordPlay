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

import androidx.compose.runtime.mutableFloatStateOf
import com.music.bitchord.data.settings.LastPlayerScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerCollapseTest {
    @Test
    fun animatedCollapseProgressIsClampedToUnitRange() {
        val panels = PlayerPanelState(LastPlayerScreen.MAIN)
        val animated = mutableFloatStateOf(0f)
        val collapse = PlayerCollapse(panels, animated)

        animated.floatValue = -0.1f
        assertEquals(0f, collapse.p(), 0.0001f)
        assertTrue(collapse.atRest)
        assertFalse(collapse.started)

        animated.floatValue = 0.5f
        assertEquals(0.5f, collapse.p(), 0.0001f)
        assertTrue(collapse.pastHalf)
        assertFalse(collapse.done)

        animated.floatValue = 1.2f
        assertEquals(1f, collapse.p(), 0.0001f)
        assertTrue(collapse.almostDone)
        assertTrue(collapse.done)
    }

    @Test
    fun queueSlideProgressIsClampedToUnitRange() {
        val panels = PlayerPanelState(LastPlayerScreen.QUEUE)
        val animated = mutableFloatStateOf(0f)
        val collapse = PlayerCollapse(panels, animated)

        panels.queueSlide.floatValue = -0.25f
        assertEquals(0f, collapse.p(), 0.0001f)
        assertTrue(collapse.atRest)

        panels.queueSlide.floatValue = 0.5f
        assertEquals(0.5f, collapse.p(), 0.0001f)

        panels.queueSlide.floatValue = 1.2f
        assertEquals(1f, collapse.p(), 0.0001f)
        assertTrue(collapse.done)
    }
}
