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

/**
 * Returns the frosted-glass opacity multiplier driven by Liquid Glass settings.
 * Lives in its own file so it never collides with `sharedUi`'s `IosSwitchKt` JVM facade.
 */
@Composable
internal fun rememberFrostedGlassDensity(): Float {
    val liquidGlass by AppSettings.liquidGlass.collectAsStateWithLifecycle()
    val intensity by AppSettings.liquidGlassIntensity.collectAsStateWithLifecycle()
    return if (liquidGlass && LocalLiquidGlassEnabled.current && isGlassSupported()) {
        (0.65f + 0.55f * intensity).coerceIn(0.55f, 1.25f)
    } else {
        1f
    }
}
