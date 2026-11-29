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
package com.music.bitchord.ui.components.backdrop.backdrops

import com.music.bitchord.data.settings.PerformanceProfile
import com.music.bitchord.data.settings.PerformanceTier
import com.music.bitchord.data.settings.resolveEffectivePerformancePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PacedLiveBackdropPolicyTest {

    @Test
    fun returnsNullWhenCanvasOffOrPausedOrOverlayClosed() {
        val highPolicy = resolveEffectivePerformancePolicy(PerformanceProfile.HIGH, PerformanceTier.HIGH)

        assertNull(
            resolveLiveMenuBackdropIntervalMs(
                overlayOpen = false,
                reduceDynamicBlur = false,
                liveCanvasVisible = true,
                isPlaying = true,
                policy = highPolicy,
            ),
        )
        assertNull(
            resolveLiveMenuBackdropIntervalMs(
                overlayOpen = true,
                reduceDynamicBlur = false,
                liveCanvasVisible = false,
                isPlaying = true,
                policy = highPolicy,
            ),
        )
        assertNull(
            resolveLiveMenuBackdropIntervalMs(
                overlayOpen = true,
                reduceDynamicBlur = false,
                liveCanvasVisible = true,
                isPlaying = false,
                policy = highPolicy,
            ),
        )
        assertNull(
            resolveLiveMenuBackdropIntervalMs(
                overlayOpen = true,
                reduceDynamicBlur = true,
                liveCanvasVisible = true,
                isPlaying = true,
                policy = highPolicy,
            ),
        )
    }

    @Test
    fun respectsPerformanceProfileCadenceAndSaverFreeze() {
        val high = resolveEffectivePerformancePolicy(PerformanceProfile.HIGH, PerformanceTier.HIGH)
        val balanced = resolveEffectivePerformancePolicy(PerformanceProfile.BALANCED, PerformanceTier.BALANCED)
        val saver = resolveEffectivePerformancePolicy(PerformanceProfile.SAVER, PerformanceTier.HIGH)
        val balancedReducedAnim = resolveEffectivePerformancePolicy(
            selectedProfile = PerformanceProfile.BALANCED,
            autoDeviceTier = PerformanceTier.BALANCED,
            reduceAnimationOverride = true,
        )

        assertEquals(
            HIGH_LIVE_MENU_BACKDROP_INTERVAL_MS,
            resolveLiveMenuBackdropIntervalMs(true, false, true, true, high),
        )
        assertEquals(
            BALANCED_LIVE_MENU_BACKDROP_INTERVAL_MS,
            resolveLiveMenuBackdropIntervalMs(true, false, true, true, balanced),
        )
        assertNull(resolveLiveMenuBackdropIntervalMs(true, false, true, true, saver))
        assertNull(resolveLiveMenuBackdropIntervalMs(true, false, true, true, balancedReducedAnim))
    }
}
