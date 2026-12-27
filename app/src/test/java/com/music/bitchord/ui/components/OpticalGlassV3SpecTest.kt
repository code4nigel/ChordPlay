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
            depthStrength = 0.55f,
        )

        assertEquals(OpticalGlassV3Mode.ClearLens, spec.mode)
        assertTrue("Expected bevelWidth in 5..8.dp, got ${spec.bevelWidth}", spec.bevelWidth in 5.dp..8.dp)
        assertTrue("Expected specularStrength >= 0.70f, got ${spec.specularStrength}", spec.specularStrength >= 0.70f)
        assertTrue("Expected fresnelStrength in 0.45f..0.75f, got ${spec.fresnelStrength}", spec.fresnelStrength in 0.45f..0.75f)
        assertTrue("Expected refractionAmount > 8.dp, got ${spec.refractionAmount}", spec.refractionAmount > 8.dp)
        assertEquals(1.0f, spec.backdropScale, 0.001f)
    }

    @Test
    fun adaptivePlayerControl_compactChip_keepsOpticalFloorAtLowIntensity() {
        val spec = OpticalGlassV3Spec.adaptivePlayerControl(
            isHero = false,
            intensity = 0.2f,
            blurStrength = 0.26f,
            isTopBar = false,
            depthStrength = 0.55f,
        )

        assertEquals(OpticalGlassV3Mode.ClearLens, spec.mode)
        assertTrue("Expected bevelWidth in 6..9.dp, got ${spec.bevelWidth}", spec.bevelWidth in 6.dp..9.dp)
        assertTrue(spec.specularStrength >= 0.70f)
        assertTrue(spec.fresnelStrength in 0.45f..0.75f)
        assertTrue(spec.refractionAmount > 8.dp)
    }

    @Test
    fun adaptivePlayerCard_usesFrostedCapsuleWithReadableBlur() {
        val spec = OpticalGlassV3Spec.adaptivePlayerCard(intensity = 0.2f, blurStrength = 0.5f, depthStrength = 0.55f)

        assertEquals(OpticalGlassV3Mode.FrostedCapsule, spec.mode)
        assertTrue("Expected card blur >= 12.dp, got ${spec.blurRadius}", spec.blurRadius >= 12.dp)
        assertTrue("Expected card bevelWidth in 8..12.dp, got ${spec.bevelWidth}", spec.bevelWidth in 8.dp..12.dp)
        assertEquals(0.66f, spec.backdropScale, 0.001f)
        assertTrue(spec.frostBevelStrength >= 0.30f)
        assertTrue(spec.contactShadowAlpha > 0f && spec.ambientShadowAlpha > 0f)
    }

    @Test
    fun adaptiveInlineChrome_darkAndLightModes_haveDistinctValidOptics() {
        val darkPill = OpticalGlassV3Spec.adaptiveInlineChrome(isLightSurface = false, isContainer = false, intensity = 0.2f, depthStrength = 0.55f)
        val lightPill = OpticalGlassV3Spec.adaptiveInlineChrome(isLightSurface = true, isContainer = false, intensity = 0.2f, depthStrength = 0.55f)
        val darkContainer = OpticalGlassV3Spec.adaptiveInlineChrome(isLightSurface = false, isContainer = true, intensity = 0.5f, depthStrength = 0.55f)

        assertTrue(darkContainer.bevelWidth > darkPill.bevelWidth)
        assertTrue(darkPill.specularStrength >= 0.70f)
        assertTrue(lightPill.specularStrength >= 0.65f)
        assertTrue(darkPill.fresnelStrength > lightPill.fresnelStrength)
        assertTrue(darkPill.fresnelStrength < 0.45f)
        assertTrue(darkPill.contactShadowAlpha > lightPill.contactShadowAlpha)
    }
}
