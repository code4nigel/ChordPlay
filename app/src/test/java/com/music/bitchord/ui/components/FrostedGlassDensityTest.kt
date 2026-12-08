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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FrostedGlassDensityTest {
    @Test
    fun iosSwitchKtDoesNotCollideAcrossModules() {
        val loader = checkNotNull(FrostedGlassDensityTest::class.java.classLoader)
        val switchClasses = loader.getResources("com/music/bitchord/ui/components/IosSwitchKt.class").toList()
        assertEquals(
            "Expected a single IosSwitchKt class definition across app and sharedUi modules, found: $switchClasses",
            1,
            switchClasses.size,
        )
        val iosSwitchKt = Class.forName("com.music.bitchord.ui.components.IosSwitchKt")
        assertTrue(
            "Expected IosSwitch in IosSwitchKt",
            iosSwitchKt.declaredMethods.any { it.name == "IosSwitch" || it.name.startsWith("IosSwitch-") },
        )
    }

    @Test
    fun rememberFrostedGlassDensityLivesInDedicatedFacade() {
        val loader = checkNotNull(FrostedGlassDensityTest::class.java.classLoader)
        val densityClasses = loader.getResources("com/music/bitchord/ui/components/FrostedGlassDensityKt.class").toList()
        assertEquals(1, densityClasses.size)
        val densityKt = Class.forName("com.music.bitchord.ui.components.FrostedGlassDensityKt")
        assertTrue(
            "Expected rememberFrostedGlassDensity in FrostedGlassDensityKt",
            densityKt.declaredMethods.any { it.name == "rememberFrostedGlassDensity" },
        )
    }
}
