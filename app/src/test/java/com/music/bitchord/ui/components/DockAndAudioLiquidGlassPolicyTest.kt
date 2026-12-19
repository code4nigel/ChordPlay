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

import androidx.compose.ui.graphics.Color
import com.music.bitchord.data.settings.DockStyle
import com.music.bitchord.data.settings.PerformanceProfile
import com.music.bitchord.data.settings.PerformanceTier
import com.music.bitchord.data.settings.SurfaceStyle
import com.music.bitchord.data.settings.resolveEffectivePerformancePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DockAndAudioLiquidGlassPolicyTest {

    @Test
    fun dockIndicatorIsDarkInAdaptiveAndWhiteInLiquidGlass() {
        assertEquals(
            Color.Black.copy(alpha = 0.42f),
            resolveDockIndicatorColor(
                dockStyle = DockStyle.ADAPTIVE,
                liquidGlassEnabled = false,
                isLightSurface = false,
            ),
        )
        assertEquals(
            Color.Black.copy(alpha = 0.12f),
            resolveDockIndicatorColor(
                dockStyle = DockStyle.ADAPTIVE,
                liquidGlassEnabled = true,
                isLightSurface = true,
            ),
        )
        assertEquals(
            Color.White.copy(alpha = 0.22f),
            resolveDockIndicatorColor(
                dockStyle = DockStyle.LIQUID,
                liquidGlassEnabled = true,
                isLightSurface = false,
            ),
        )
        assertEquals(
            Color.White.copy(alpha = 0.62f),
            resolveDockIndicatorColor(
                dockStyle = DockStyle.LIQUID,
                liquidGlassEnabled = false,
                isLightSurface = true,
            ),
        )
    }

    @Test
    fun audioPipelinePulseObeysPerformanceProfilesAndMotionGuards() {
        val high = resolveEffectivePerformancePolicy(PerformanceProfile.HIGH, PerformanceTier.HIGH)
        val balanced = resolveEffectivePerformancePolicy(PerformanceProfile.BALANCED, PerformanceTier.BALANCED)
        val saver = resolveEffectivePerformancePolicy(PerformanceProfile.SAVER, PerformanceTier.HIGH)

        assertNull(
            resolveAudioPipelinePulseIntervalMs(
                isPlaying = false,
                systemReducedMotion = false,
                reduceAnimation = high.reduceAnimation,
                disableInfiniteLoops = high.disableInfiniteLoops,
                idleAnimationFrameMs = high.idleAnimationFrameMs,
            ),
        )
        assertNull(
            resolveAudioPipelinePulseIntervalMs(
                isPlaying = true,
                systemReducedMotion = true,
                reduceAnimation = high.reduceAnimation,
                disableInfiniteLoops = high.disableInfiniteLoops,
                idleAnimationFrameMs = high.idleAnimationFrameMs,
            ),
        )
        assertNull(
            resolveAudioPipelinePulseIntervalMs(
                isPlaying = true,
                systemReducedMotion = false,
                reduceAnimation = saver.reduceAnimation,
                disableInfiniteLoops = saver.disableInfiniteLoops,
                idleAnimationFrameMs = saver.idleAnimationFrameMs,
            ),
        )
        assertEquals(
            33L,
            resolveAudioPipelinePulseIntervalMs(
                isPlaying = true,
                systemReducedMotion = false,
                reduceAnimation = balanced.reduceAnimation,
                disableInfiniteLoops = balanced.disableInfiniteLoops,
                idleAnimationFrameMs = balanced.idleAnimationFrameMs,
            ),
        )
        assertEquals(
            0L,
            resolveAudioPipelinePulseIntervalMs(
                isPlaying = true,
                systemReducedMotion = false,
                reduceAnimation = high.reduceAnimation,
                disableInfiniteLoops = high.disableInfiniteLoops,
                idleAnimationFrameMs = high.idleAnimationFrameMs,
            ),
        )
    }

    @Test
    fun surfaceStyleResolvesFallbacksForUnsupportedHardwareAndReducedBlur() {
        assertEquals(
            SurfaceStyle.LIQUID_GLASS,
            resolveEffectiveSurfaceStyle(
                selected = SurfaceStyle.LIQUID_GLASS,
                glassSupported = true,
                reduceDynamicBlur = false,
            ),
        )
        assertEquals(
            SurfaceStyle.FROST,
            resolveEffectiveSurfaceStyle(
                selected = SurfaceStyle.LIQUID_GLASS,
                glassSupported = false,
                reduceDynamicBlur = false,
            ),
        )
        assertEquals(
            SurfaceStyle.SOLID,
            resolveEffectiveSurfaceStyle(
                selected = SurfaceStyle.LIQUID_GLASS,
                glassSupported = true,
                reduceDynamicBlur = true,
            ),
        )
        assertEquals(
            SurfaceStyle.FROST,
            resolveEffectiveSurfaceStyle(
                selected = SurfaceStyle.FROST,
                glassSupported = true,
                reduceDynamicBlur = false,
            ),
        )
        assertEquals(
            SurfaceStyle.SOLID,
            resolveEffectiveSurfaceStyle(
                selected = SurfaceStyle.FROST,
                glassSupported = true,
                reduceDynamicBlur = true,
            ),
        )
        assertEquals(
            SurfaceStyle.SOLID,
            resolveEffectiveSurfaceStyle(
                selected = SurfaceStyle.SOLID,
                glassSupported = true,
                reduceDynamicBlur = false,
            ),
        )
    }
}
