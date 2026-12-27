package com.music.bitchord.ui.components

import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.components.glassv3.OpticalGlassV3Mode
import com.music.bitchord.ui.components.glassv3.OpticalGlassV3Spec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpticalGlassV3SpecTest {

    @Test
    fun adaptivePlayerControl_topBar_maintainsCrispOpticalFloorAtLowIntensity() {
        val spec = OpticalGlassV3Spec.adaptivePlayerControl(
            isHero = false,
            intensity = 0.2f,
            blurStrength = 0.26f,
            isTopBar = true,
        )

        assertEquals(OpticalGlassV3Mode.ClearLens, spec.mode)
        assertEquals(7.dp, spec.bevelWidth)
        assertTrue("Expected specularStrength >= 0.82f, got ${spec.specularStrength}", spec.specularStrength >= 0.82f)
        assertTrue("Expected fresnelStrength >= 0.80f, got ${spec.fresnelStrength}", spec.fresnelStrength >= 0.80f)
        assertTrue("Expected refractionAmount > 10.dp, got ${spec.refractionAmount}", spec.refractionAmount > 10.dp)
        assertEquals(1.0f, spec.backdropScale, 0.001f)
    }

    @Test
    fun adaptivePlayerControl_compactChip_keepsOpticalFloorAtLowIntensity() {
        val spec = OpticalGlassV3Spec.adaptivePlayerControl(
            isHero = false,
            intensity = 0.2f,
            blurStrength = 0.26f,
            isTopBar = false,
        )

        assertEquals(OpticalGlassV3Mode.ClearLens, spec.mode)
        assertEquals(8.5.dp, spec.bevelWidth)
        assertTrue(spec.specularStrength >= 0.82f)
        assertTrue(spec.fresnelStrength >= 0.80f)
        assertTrue(spec.refractionAmount > 10.dp)
    }

    @Test
    fun adaptivePlayerCard_usesFrostedCapsuleWithReadableBlur() {
        val spec = OpticalGlassV3Spec.adaptivePlayerCard(intensity = 0.2f, blurStrength = 0.5f)

        assertEquals(OpticalGlassV3Mode.FrostedCapsule, spec.mode)
        assertTrue("Expected card blur >= 12.dp, got ${spec.blurRadius}", spec.blurRadius >= 12.dp)
        assertEquals(11.dp, spec.bevelWidth)
        assertEquals(0.66f, spec.backdropScale, 0.001f)
        assertTrue(spec.frostBevelStrength >= 0.42f)
        assertTrue(spec.contactShadowAlpha > 0f && spec.ambientShadowAlpha > 0f)
    }

    @Test
    fun adaptiveInlineChrome_darkAndLightModes_haveDistinctValidOptics() {
        val darkPill = OpticalGlassV3Spec.adaptiveInlineChrome(isLightSurface = false, isContainer = false, intensity = 0.2f)
        val lightPill = OpticalGlassV3Spec.adaptiveInlineChrome(isLightSurface = true, isContainer = false, intensity = 0.2f)
        val darkContainer = OpticalGlassV3Spec.adaptiveInlineChrome(isLightSurface = false, isContainer = true, intensity = 0.5f)

        assertEquals(8.dp, darkPill.bevelWidth)
        assertEquals(10.dp, darkContainer.bevelWidth)
        assertTrue(darkPill.specularStrength >= 0.85f)
        assertTrue(lightPill.specularStrength >= 0.80f)
        assertTrue(darkPill.fresnelStrength > lightPill.fresnelStrength)
        assertTrue(darkPill.contactShadowAlpha > lightPill.contactShadowAlpha)
    }
}
