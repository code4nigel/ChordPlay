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
package com.music.bitchord.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AmbientMotionClockTest {

    @Test
    fun suspendsWhenInactiveOrBackgroundedOrHidden() {
        assertNull(
            computeAmbientTickIntervalMs(
                active = false,
                isForeground = true,
                isPageActive = true,
                reduceAnimation = false,
                disableInfiniteLoops = false,
                idleFrameMs = 33L,
            ),
        )
        assertNull(
            computeAmbientTickIntervalMs(
                active = true,
                isForeground = false,
                isPageActive = true,
                reduceAnimation = false,
                disableInfiniteLoops = false,
                idleFrameMs = 33L,
            ),
        )
        assertNull(
            computeAmbientTickIntervalMs(
                active = true,
                isForeground = true,
                isPageActive = false,
                reduceAnimation = false,
                disableInfiniteLoops = false,
                idleFrameMs = 33L,
            ),
        )
    }

    @Test
    fun ignoresPageActiveWhenOptedOut() {
        assertEquals(
            33L,
            computeAmbientTickIntervalMs(
                active = true,
                isForeground = true,
                isPageActive = false,
                reduceAnimation = false,
                disableInfiniteLoops = false,
                idleFrameMs = 33L,
                respectPageActive = false,
            ),
        )
    }

    @Test
    fun suspendsUnderReducedMotionDisableLoopsOrSaverTier() {
        assertNull(
            computeAmbientTickIntervalMs(
                active = true,
                isForeground = true,
                isPageActive = true,
                reduceAnimation = true,
                disableInfiniteLoops = false,
                idleFrameMs = 0L,
            ),
        )
        assertNull(
            computeAmbientTickIntervalMs(
                active = true,
                isForeground = true,
                isPageActive = true,
                reduceAnimation = false,
                disableInfiniteLoops = true,
                idleFrameMs = 0L,
            ),
        )
        assertNull(
            computeAmbientTickIntervalMs(
                active = true,
                isForeground = true,
                isPageActive = true,
                reduceAnimation = false,
                disableInfiniteLoops = false,
                idleFrameMs = Long.MAX_VALUE,
            ),
        )
    }

    @Test
    fun returnsTierFrameIntervalWhenActive() {
        assertEquals(
            0L,
            computeAmbientTickIntervalMs(
                active = true,
                isForeground = true,
                isPageActive = true,
                reduceAnimation = false,
                disableInfiniteLoops = false,
                idleFrameMs = 0L,
            ),
        )
        assertEquals(
            33L,
            computeAmbientTickIntervalMs(
                active = true,
                isForeground = true,
                isPageActive = true,
                reduceAnimation = false,
                disableInfiniteLoops = false,
                idleFrameMs = 33L,
            ),
        )
        assertEquals(
            0L,
            computeAmbientTickIntervalMs(
                active = true,
                isForeground = true,
                isPageActive = true,
                reduceAnimation = false,
                disableInfiniteLoops = false,
                idleFrameMs = -5L,
            ),
        )
    }
}
