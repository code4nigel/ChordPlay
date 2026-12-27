/*
 * Adapted from Dial (https://github.com/steeben/Dial) by steeben.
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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.SurfaceStyle

/**
 * Returns the frosted-glass opacity multiplier driven by the active [SurfaceStyle] settings.
 * Lives in its own file so it never collides with `sharedUi`'s `IosSwitchKt` JVM facade.
 */
@Composable
internal fun rememberFrostedGlassDensity(): Float {
    val effectiveStyle = rememberEffectiveSurfaceStyle()
    val liquidIntensity by AppSettings.liquidGlassIntensity.collectAsStateWithLifecycle()
    val frostIntensity by AppSettings.adaptiveDockBlurIntensity.collectAsStateWithLifecycle()
    return when (effectiveStyle) {
        SurfaceStyle.LIQUID_GLASS,
        SurfaceStyle.OPTICAL_GLASS_V3,
        -> (0.65f + 0.55f * liquidIntensity).coerceIn(0.55f, 1.25f)
        SurfaceStyle.FROST,
        SurfaceStyle.OG_CHORDPLAY,
        -> (0.78f + 0.40f * frostIntensity).coerceIn(0.65f, 1.18f)
        SurfaceStyle.SOLID -> 1f
    }
}
