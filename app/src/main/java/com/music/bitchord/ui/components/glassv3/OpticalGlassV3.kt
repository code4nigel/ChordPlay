/*
 * Wave Glass — ChordPlay's Physical 3D Optical Liquid Glass Engine.
 *
 * NOTICE FOR FORKS & DERIVATIVES:
 * If you copy, port, or redistribute this Wave Glass engine or surface style
 * in a fork or derivative project, you MUST keep its user-facing name as
 * "Wave Glass" and must not rename or rebrand it.
 */
package com.music.bitchord.ui.components.glassv3

import android.graphics.Paint as AndroidPaint
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.ui.components.backdrop.Backdrop
import com.music.bitchord.ui.components.backdrop.BackdropEffectScope
import com.music.bitchord.ui.components.backdrop.backdrops.LayerBackdrop
import com.music.bitchord.ui.components.backdrop.drawBackdrop
import com.music.bitchord.ui.components.backdrop.effects.blur
import com.music.bitchord.ui.components.backdrop.effects.runtimeShaderEffect
import com.music.bitchord.ui.components.backdrop.isRuntimeShaderSupported
import androidx.compose.ui.graphics.Shadow as TextShadow

/** Visual mode for ChordPlay's Optical Liquid Glass v3 engine. */
enum class OpticalGlassV3Mode {
    /** Clear convex lens (`ref_1`, `ref_2`): crisp refraction, razor speculars, dark Fresnel flanks. */
    ClearLens,

    /** Frosted bullnose capsule (`ref_3`): silky blur, milky thick bevel wall, streak refraction. */
    FrostedCapsule,
}

/**
 * Physical optical parameters for [Modifier.opticalGlassV3].
 *
 * Defaults are tuned directly against the three `chordplay_ui_v3` visual anchors:
 * - [ClearLens] -> `ref_1_segmented_pill.jpg` & `ref_2_orb_and_button.jpg`
 * - [FrostedCapsule] -> `ref_3_stacked_capsules.jpg`
 */
@Immutable
data class OpticalGlassV3Spec(
    val mode: OpticalGlassV3Mode = OpticalGlassV3Mode.ClearLens,
    val blurRadius: Dp = 1.5.dp,
    val bevelWidth: Dp = 14.dp,
    val refractionAmount: Dp = 18.dp,
    val dispersion: Dp = 0.75.dp,
    val frostBevelStrength: Float = 0.06f,
    val specularStrength: Float = 0.96f,
    val meniscusStrength: Float = 0.92f,
    val fresnelStrength: Float = 0.86f,
    val bodyTintAlpha: Float = 0.14f,
    val tintFeather: Dp = 12.dp,
    val tintDirectional: Float = 0f,
    val backdropScale: Float = 1.0f,
    val contactShadowOffsetY: Dp = 3.dp,
    val contactShadowBlur: Dp = 5.5.dp,
    val contactShadowAlpha: Float = 0.36f,
    val ambientShadowOffsetY: Dp = 11.dp,
    val ambientShadowBlur: Dp = 20.dp,
    val ambientShadowAlpha: Float = 0.28f,
    val causticSpillAlpha: Float = 0.14f,
) {
    companion object {
        /** Clear convex lens tuned to `ref_1` (`Inbox | Draft`) and `ref_2` (`↑` + `Button`). */
        val ClearLens = OpticalGlassV3Spec(
            mode = OpticalGlassV3Mode.ClearLens,
            blurRadius = 1.5.dp,
            bevelWidth = 14.dp,
            refractionAmount = 18.dp,
            dispersion = 0.65.dp,
            frostBevelStrength = 0.05f,
            specularStrength = 0.98f,
            meniscusStrength = 0.96f,
            fresnelStrength = 0.90f,
            bodyTintAlpha = 0.14f,
            tintFeather = 10.dp,
            tintDirectional = 0f,
            backdropScale = 1.0f,
            contactShadowOffsetY = 3.dp,
            contactShadowBlur = 5.dp,
            contactShadowAlpha = 0.38f,
            ambientShadowOffsetY = 10.dp,
            ambientShadowBlur = 20.dp,
            ambientShadowAlpha = 0.26f,
            causticSpillAlpha = 0.16f,
        )

        /** Frosted bullnose capsule tuned to `ref_3` (`Qualification / Demo / Job log`). */
        val FrostedCapsule = OpticalGlassV3Spec(
            mode = OpticalGlassV3Mode.FrostedCapsule,
            blurRadius = 13.dp,
            bevelWidth = 11.dp,
            refractionAmount = 16.dp,
            dispersion = 0.35.dp,
            frostBevelStrength = 0.44f,
            specularStrength = 0.66f,
            meniscusStrength = 0.56f,
            fresnelStrength = 0.44f,
            bodyTintAlpha = 0.10f,
            tintFeather = 13.dp,
            tintDirectional = 1f,
            backdropScale = 0.66f,
            contactShadowOffsetY = 3.dp,
            contactShadowBlur = 6.dp,
            contactShadowAlpha = 0.22f,
            ambientShadowOffsetY = 11.dp,
            ambientShadowBlur = 24.dp,
            ambientShadowAlpha = 0.18f,
            causticSpillAlpha = 0.08f,
        )

        /**
         * Adaptive Clear Convex Lens scaled by the user's liquid-glass intensity and
         * Glass v3 blur strength sliders, adjusted slightly for Light Mode so edges
         * remain crisp without looking muddy.
         */
        fun adaptiveClearLens(
            isLightSurface: Boolean,
            intensity: Float = 1f,
            blurStrength: Float = 0f,
            depthStrength: Float = 0.55f,
        ): OpticalGlassV3Spec {
            val scale = intensity.coerceIn(0.35f, 1.15f)
            val blur = blurStrength.coerceIn(0f, 1f)
            val d = depthStrength.coerceIn(0f, 1f)
            val bevelScale = 0.45f + 0.70f * d
            val fresnelScale = 0.14f + 0.96f * d
            val specScale = 0.36f + 0.76f * d
            val meniscusScale = 0.30f + 0.82f * d
            val shadowScale = 0.12f + 0.98f * d
            val blurDp = (1.5f + (18f - 1.5f) * blur).dp
            val frostBevel = (0.05f + (0.42f - 0.05f) * blur) * (0.45f + 0.55f * d)
            val baseSpec = 0.86f + (0.64f - 0.86f) * blur
            val baseFresnel = (if (isLightSurface) 0.54f else 0.84f) +
                (0.44f - (if (isLightSurface) 0.54f else 0.84f)) * blur
            return ClearLens.copy(
                blurRadius = blurDp,
                bevelWidth = ClearLens.bevelWidth * bevelScale,
                frostBevelStrength = frostBevel,
                refractionAmount = ClearLens.refractionAmount * scale * (0.55f + 0.55f * d),
                dispersion = ClearLens.dispersion * scale * (0.45f + 0.65f * d),
                specularStrength = (baseSpec * (0.76f + 0.22f * scale) * specScale).coerceIn(0.18f, 1.10f),
                meniscusStrength = (0.78f + (0.56f - 0.78f) * blur) * meniscusScale,
                fresnelStrength = baseFresnel * fresnelScale,
                bodyTintAlpha = if (isLightSurface) 0.08f else 0.10f,
                contactShadowAlpha = (if (isLightSurface) 0.22f else ClearLens.contactShadowAlpha) * shadowScale,
                ambientShadowAlpha = (if (isLightSurface) 0.16f else ClearLens.ambientShadowAlpha) * shadowScale,
                causticSpillAlpha = (if (isLightSurface) 0.10f else ClearLens.causticSpillAlpha) * shadowScale,
            )
        }

        /**
         * Adaptive Frosted Bullnose Capsule scaled by the user's liquid-glass intensity,
         * Glass v3 blur strength, and depth sliders, tuned for stacked Settings groups and panels.
         */
        fun adaptiveFrostedCapsule(
            isLightSurface: Boolean,
            intensity: Float = 1f,
            blurStrength: Float = 0.5f,
            depthStrength: Float = 0.55f,
        ): OpticalGlassV3Spec {
            val scale = intensity.coerceIn(0.35f, 1.15f)
            val blur = blurStrength.coerceIn(0f, 1f)
            val d = depthStrength.coerceIn(0f, 1f)
            val bevelScale = 0.45f + 0.70f * d
            val fresnelScale = 0.14f + 0.96f * d
            val specScale = 0.36f + 0.76f * d
            val shadowScale = 0.12f + 0.98f * d
            val blurDp = (10f + 10f * blur).dp
            val frostBevel = (0.34f + 0.18f * blur) * (0.40f + 0.65f * d)
            return FrostedCapsule.copy(
                blurRadius = blurDp,
                bevelWidth = FrostedCapsule.bevelWidth * bevelScale,
                frostBevelStrength = frostBevel,
                refractionAmount = FrostedCapsule.refractionAmount * (0.78f + 0.28f * scale) * (0.55f + 0.55f * d),
                dispersion = FrostedCapsule.dispersion * scale * (0.45f + 0.65f * d),
                specularStrength = (FrostedCapsule.specularStrength * (0.78f + 0.22f * scale) * specScale).coerceIn(0.18f, 0.90f),
                fresnelStrength = (if (isLightSurface) 0.28f else FrostedCapsule.fresnelStrength) * fresnelScale,
                bodyTintAlpha = if (isLightSurface) 0.14f else 0.09f,
                backdropScale = 0.66f,
                contactShadowAlpha = (if (isLightSurface) 0.16f else 0.24f) * shadowScale,
                ambientShadowAlpha = (if (isLightSurface) 0.12f else 0.20f) * shadowScale,
                causticSpillAlpha = (if (isLightSurface) 0.05f else 0.09f) * shadowScale,
            )
        }

        /**
         * Adaptive Optical Glass v3 spec tuned specifically for player controls over
         * dark or vibrant artwork.
         */
        fun adaptivePlayerControl(
            isHero: Boolean,
            intensity: Float = 1f,
            blurStrength: Float = 0f,
            isTopBar: Boolean = false,
            depthStrength: Float = 0.55f,
        ): OpticalGlassV3Spec {
            val scale = 0.60f + 0.55f * intensity.coerceIn(0f, 1f)
            val blur = blurStrength.coerceIn(0f, 1f)
            val d = depthStrength.coerceIn(0f, 1f)
            val bevelScale = 0.45f + 0.70f * d
            val fresnelScale = 0.14f + 0.96f * d
            val specScale = 0.36f + 0.76f * d
            val meniscusScale = 0.30f + 0.82f * d
            val shadowScale = 0.12f + 0.98f * d
            val blurDp = if (isTopBar) {
                (0.8f + 6.5f * blur).dp
            } else {
                (1.2f + 10.5f * blur).dp
            }
            return when {
                isHero -> ClearLens.copy(
                    blurRadius = blurDp,
                    bevelWidth = 13.dp * bevelScale,
                    refractionAmount = 20.dp * scale * (0.55f + 0.55f * d),
                    dispersion = ClearLens.dispersion * scale * (0.45f + 0.65f * d),
                    frostBevelStrength = (0.06f + 0.34f * blur) * (0.45f + 0.55f * d),
                    specularStrength = (1.10f * (0.90f + 0.10f * scale) * specScale).coerceIn(0.24f, 1.24f),
                    meniscusStrength = (1.02f + (0.70f - 1.02f) * blur) * meniscusScale,
                    fresnelStrength = (0.94f + (0.60f - 0.94f) * blur) * fresnelScale,
                    bodyTintAlpha = 0.10f,
                    tintFeather = 14.dp,
                    backdropScale = 1.0f,
                    contactShadowOffsetY = 3.dp,
                    contactShadowBlur = 5.5.dp,
                    contactShadowAlpha = 0.44f * shadowScale,
                    ambientShadowOffsetY = 10.dp,
                    ambientShadowBlur = 20.dp,
                    ambientShadowAlpha = 0.30f * shadowScale,
                    causticSpillAlpha = 0.20f * shadowScale,
                )
                isTopBar -> ClearLens.copy(
                    blurRadius = blurDp,
                    bevelWidth = 7.dp * bevelScale,
                    refractionAmount = 16.dp * scale * (0.55f + 0.55f * d),
                    dispersion = ClearLens.dispersion * scale * (0.45f + 0.65f * d),
                    frostBevelStrength = (0.05f + 0.28f * blur) * (0.45f + 0.55f * d),
                    specularStrength = (1.12f * (0.90f + 0.10f * scale) * specScale).coerceIn(0.24f, 1.25f),
                    meniscusStrength = (1.00f + (0.74f - 1.00f) * blur) * meniscusScale,
                    fresnelStrength = (0.92f + (0.62f - 0.92f) * blur) * fresnelScale,
                    bodyTintAlpha = 0.09f,
                    tintFeather = 6.dp,
                    backdropScale = 1.0f,
                    contactShadowOffsetY = 2.5.dp,
                    contactShadowBlur = 4.5.dp,
                    contactShadowAlpha = 0.42f * shadowScale,
                    ambientShadowOffsetY = 8.dp,
                    ambientShadowBlur = 16.dp,
                    ambientShadowAlpha = 0.28f * shadowScale,
                    causticSpillAlpha = 0.18f * shadowScale,
                )
                else -> ClearLens.copy(
                    blurRadius = blurDp,
                    bevelWidth = 8.5.dp * bevelScale,
                    refractionAmount = 15.dp * scale * (0.55f + 0.55f * d),
                    dispersion = ClearLens.dispersion * scale * (0.45f + 0.65f * d),
                    frostBevelStrength = (0.08f + 0.34f * blur) * (0.45f + 0.55f * d),
                    specularStrength = (1.08f * (0.88f + 0.12f * scale) * specScale).coerceIn(0.24f, 1.22f),
                    meniscusStrength = (1.02f + (0.72f - 1.02f) * blur) * meniscusScale,
                    fresnelStrength = (0.90f + (0.60f - 0.90f) * blur) * fresnelScale,
                    bodyTintAlpha = 0.09f,
                    tintFeather = 7.dp,
                    backdropScale = 0.85f,
                    contactShadowOffsetY = 2.5.dp,
                    contactShadowBlur = 4.5.dp,
                    contactShadowAlpha = 0.40f * shadowScale,
                    ambientShadowOffsetY = 8.dp,
                    ambientShadowBlur = 15.dp,
                    ambientShadowAlpha = 0.26f * shadowScale,
                    causticSpillAlpha = 0.18f * shadowScale,
                )
            }
        }

        /**
         * Adaptive Frosted Bullnose Capsule spec for large swappable Player cards
         * (`Lyrics`, `Play Along`, `About the artist`, `Song Info`): silky frosted
         * interior for crisp text legibility + thick 3D refractive outer bevel wall.
         */
        fun adaptivePlayerCard(
            intensity: Float = 1f,
            blurStrength: Float = 0.5f,
            depthStrength: Float = 0.55f,
        ): OpticalGlassV3Spec {
            val scale = 0.72f + 0.38f * intensity.coerceIn(0f, 1f)
            val blur = blurStrength.coerceIn(0f, 1f)
            val d = depthStrength.coerceIn(0f, 1f)
            val bevelScale = 0.45f + 0.70f * d
            val fresnelScale = 0.14f + 0.96f * d
            val specScale = 0.36f + 0.76f * d
            val shadowScale = 0.12f + 0.98f * d
            return FrostedCapsule.copy(
                blurRadius = (12f + 10f * blur).dp,
                bevelWidth = 11.dp * bevelScale,
                refractionAmount = 16.dp * (0.80f + 0.28f * scale) * (0.55f + 0.55f * d),
                dispersion = FrostedCapsule.dispersion * scale * (0.45f + 0.65f * d),
                frostBevelStrength = (0.42f + 0.14f * blur) * (0.40f + 0.65f * d),
                specularStrength = (0.74f * (0.84f + 0.16f * scale) * specScale).coerceIn(0.20f, 0.90f),
                meniscusStrength = 0.64f * (0.35f + 0.75f * d),
                fresnelStrength = 0.48f * fresnelScale,
                bodyTintAlpha = 0.10f,
                tintFeather = 13.dp,
                backdropScale = 0.66f,
                contactShadowOffsetY = 3.dp,
                contactShadowBlur = 6.dp,
                contactShadowAlpha = 0.28f * shadowScale,
                ambientShadowOffsetY = 12.dp,
                ambientShadowBlur = 24.dp,
                ambientShadowAlpha = 0.22f * shadowScale,
                causticSpillAlpha = 0.10f * shadowScale,
            )
        }

        /**
         * Non-recursive Optical Glass v3 spec for inline Home, Library, Explore, and Search
         * chrome (`MoodFilterChips`, `Your Space` capsule, `PillSegmentedControl`, filter pills).
         *
         * Uses a lighter Fresnel and body-tint baseline so mood pills over dark or vibrant
         * backgrounds stay airy and glassy rather than heavy/dark.
         */
        fun adaptiveInlineChrome(
            isLightSurface: Boolean,
            isContainer: Boolean = false,
            intensity: Float = 1f,
            blurStrength: Float = 0f,
            depthStrength: Float = 0.55f,
        ): OpticalGlassV3Spec {
            val scale = 0.65f + 0.45f * intensity.coerceIn(0f, 1f)
            val blur = blurStrength.coerceIn(0f, 1f)
            val d = depthStrength.coerceIn(0f, 1f)
            val bevelScale = 0.45f + 0.70f * d
            val fresnelScale = 0.14f + 0.96f * d
            val specScale = 0.36f + 0.76f * d
            val meniscusScale = 0.30f + 0.82f * d
            val shadowScale = 0.12f + 0.98f * d
            return ClearLens.copy(
                blurRadius = (1.5f + 12f * blur).dp,
                bevelWidth = (if (isContainer) 9.5.dp else 7.5.dp) * bevelScale,
                refractionAmount = 14.dp * scale * (0.55f + 0.55f * d),
                dispersion = 0.35.dp * scale * (0.45f + 0.65f * d),
                frostBevelStrength = (0.06f + 0.34f * blur) * (0.45f + 0.55f * d),
                specularStrength = ((if (isLightSurface) 0.96f else 1.04f) * (0.90f + 0.10f * scale) * specScale)
                    .coerceIn(0.22f, 1.18f),
                meniscusStrength = (if (isLightSurface) 0.68f else 0.90f) * meniscusScale,
                fresnelStrength = (if (isLightSurface) 0.40f else 0.56f) * fresnelScale,
                bodyTintAlpha = if (isLightSurface) 0.08f else 0.06f,
                tintFeather = 8.dp,
                contactShadowOffsetY = if (isContainer) 2.5.dp else 2.dp,
                contactShadowBlur = if (isContainer) 5.dp else 4.dp,
                contactShadowAlpha = (if (isLightSurface) 0.18f else 0.34f) * shadowScale,
                ambientShadowOffsetY = if (isContainer) 8.dp else 6.dp,
                ambientShadowBlur = if (isContainer) 15.dp else 12.dp,
                ambientShadowAlpha = (if (isLightSurface) 0.12f else 0.22f) * shadowScale,
                causticSpillAlpha = (if (isLightSurface) 0.07f else 0.14f) * shadowScale,
            )
        }

        /**
         * Adaptive Optical Glass v3 spec tuned for wider `48–76.dp` grouped player
         * capsules (Action Strip, Transport Core, Bottom Bar) over dark or vibrant artwork.
         */
        fun adaptivePlayerContainer(
            intensity: Float = 1f,
            blurStrength: Float = 0f,
            depthStrength: Float = 0.55f,
        ): OpticalGlassV3Spec {
            val scale = intensity.coerceIn(0.35f, 1.15f)
            val blur = blurStrength.coerceIn(0f, 1f)
            val d = depthStrength.coerceIn(0f, 1f)
            val bevelScale = 0.45f + 0.70f * d
            val fresnelScale = 0.14f + 0.96f * d
            val specScale = 0.36f + 0.76f * d
            val meniscusScale = 0.30f + 0.82f * d
            val shadowScale = 0.12f + 0.98f * d
            val blurDp = (2f + 16f * blur).dp
            return ClearLens.copy(
                blurRadius = blurDp,
                bevelWidth = 12.dp * bevelScale,
                refractionAmount = 18.dp * scale * (0.55f + 0.55f * d),
                dispersion = ClearLens.dispersion * scale * (0.45f + 0.65f * d),
                frostBevelStrength = (0.06f + 0.32f * blur) * (0.45f + 0.55f * d),
                specularStrength = (0.95f * (0.80f + 0.20f * scale) * specScale).coerceIn(0.22f, 1.08f),
                meniscusStrength = (0.90f + (0.62f - 0.90f) * blur) * meniscusScale,
                fresnelStrength = (0.42f + (0.34f - 0.42f) * blur) * fresnelScale,
                bodyTintAlpha = 0.09f,
                tintFeather = 13.dp,
                contactShadowOffsetY = 3.dp,
                contactShadowBlur = 5.5.dp,
                contactShadowAlpha = 0.34f * shadowScale,
                ambientShadowOffsetY = 9.dp,
                ambientShadowBlur = 18.dp,
                ambientShadowAlpha = 0.22f * shadowScale,
                causticSpillAlpha = 0.12f * shadowScale,
            )
        }
    }
}

/**
 * Recessed dark/light optical cavity matching `ref_1` (`Inbox | Draft`).
 * Zero hard white border; uses soft vertical top-shaded depth so the active
 * segment or dock pill appears carved gently into the convex glass lens.
 */
fun Modifier.recessedOpticalCavity(
    shape: Shape = CircleShape,
    isLightSurface: Boolean = false,
): Modifier = this
    .clip(shape)
    .drawBehind {
        if (isLightSurface) {
            drawRect(
                brush = Brush.verticalGradient(
                    0.0f to Color(0xFF0E1B24).copy(alpha = 0.18f),
                    0.55f to Color(0xFF142834).copy(alpha = 0.11f),
                    1.0f to Color(0xFF213B49).copy(alpha = 0.05f),
                ),
            )
            drawRect(
                brush = Brush.verticalGradient(
                    0.0f to Color.Black.copy(alpha = 0.08f),
                    0.42f to Color.Transparent,
                ),
            )
        } else {
            drawRect(
                brush = Brush.verticalGradient(
                    0.0f to Color(0xFF0A171F).copy(alpha = 0.44f),
                    0.55f to Color(0xFF10222B).copy(alpha = 0.28f),
                    1.0f to Color(0xFF1A2F3A).copy(alpha = 0.16f),
                ),
            )
            drawRect(
                brush = Brush.verticalGradient(
                    0.0f to Color.Black.copy(alpha = 0.16f),
                    0.42f to Color.Transparent,
                ),
            )
        }
    }

/**
 * Applies physical Optical Liquid Glass v3 rendering to this composable.
 *
 * - Draws a **dual-layer physical shadow** (tight underside contact + wide ambient lift
 *   + subtle bottom caustic spill) behind the clipped glass silhouette.
 * - On API 33+ (`isRuntimeShaderSupported()`), chains an optional `RenderEffect` blur
 *   with [OpticalGlassV3ShaderString] via ChordPlay's vendored `drawBackdrop`.
 * - On API < 33, degrades to a multi-pass Canvas optical stack (outer dark hairline,
 *   clipped internal meniscus scatter, concave top shading, and top/bottom-masked
 *   specular arcs) — never a flat uniform white border.
 */
@Composable
fun Modifier.opticalGlassV3(
    backdrop: Backdrop,
    shape: CornerBasedShape,
    spec: OpticalGlassV3Spec = OpticalGlassV3Spec.ClearLens,
    activeTint: Color = Color.Transparent,
    adaptiveScrimColor: Color = Color.Transparent,
    castsShadow: Boolean = true,
    useShader: Boolean = isRuntimeShaderSupported(),
    frozen: () -> Boolean = { false },
    freezeGeometry: () -> Boolean = { false },
    exportedBackdrop: LayerBackdrop? = null,
): Modifier {
    val density = LocalDensity.current
    val shapeProvider = remember(shape) { { shape } }

    val shadowModifier = if (castsShadow) {
        Modifier.drawDualGlassShadow(shape = shape, spec = spec)
    } else {
        Modifier
    }

    if (!useShader) {
        return this
            .then(shadowModifier)
            .clip(shape)
            .drawFallbackOpticalGlass(
                shape = shape,
                spec = spec,
                activeTint = activeTint,
                adaptiveScrimColor = adaptiveScrimColor,
            )
    }

    val scale = spec.backdropScale.coerceIn(0.25f, 1.0f)
    val effectsBlock = remember(spec, activeTint, density, scale) {
        val block: BackdropEffectScope.() -> Unit = {
            val blurPx = with(density) { spec.blurRadius.toPx() } * scale
            if (blurPx > 0.25f) {
                blur(blurPx)
            }
            val bevelPx = with(density) { spec.bevelWidth.toPx() } * scale
            val refractPx = with(density) { spec.refractionAmount.toPx() } * scale
            val dispPx = with(density) { spec.dispersion.toPx() } * scale
            val featherPx = with(density) { spec.tintFeather.toPx() } * scale
            val radii = computeScaledCornerRadii(shape, size, scale, this, layoutDirection)
            val currentOffset = -padding

            runtimeShaderEffect(
                key = "OpticalGlassV3",
                shaderString = OpticalGlassV3ShaderString,
                uniformShaderName = "content",
            ) {
                setFloatUniform("size", size.width, size.height)
                setFloatUniform("offset", currentOffset, currentOffset)
                setFloatUniform("cornerRadii", radii)
                setFloatUniform("bevelWidth", bevelPx)
                setFloatUniform("refractionAmount", refractPx)
                setFloatUniform("dispersion", dispPx)
                setFloatUniform("frostBevelStrength", spec.frostBevelStrength)
                setFloatUniform("specularStrength", spec.specularStrength)
                setFloatUniform("meniscusStrength", spec.meniscusStrength)
                setFloatUniform("fresnelStrength", spec.fresnelStrength)
                setFloatUniform("bodyTintAlpha", spec.bodyTintAlpha)
                setFloatUniform(
                    "tintColor",
                    activeTint.red,
                    activeTint.green,
                    activeTint.blue,
                    activeTint.alpha,
                )
                setFloatUniform("tintFeather", featherPx)
                setFloatUniform("tintDirectional", spec.tintDirectional)
            }
        }
        block
    }

    val onDrawSurface: (DrawScope.() -> Unit)? = remember(adaptiveScrimColor) {
        if (adaptiveScrimColor.alpha > 0.001f) {
            { drawRect(color = adaptiveScrimColor, size = size) }
        } else {
            null
        }
    }

    return this
        .then(shadowModifier)
        .drawBackdrop(
            backdrop = backdrop,
            shape = shapeProvider,
            effects = effectsBlock,
            highlight = null,
            shadow = null,
            onDrawSurface = onDrawSurface,
            exportedBackdrop = exportedBackdrop,
            backdropScale = scale,
            frozen = frozen,
            freezeGeometry = freezeGeometry,
        )
}

private fun computeScaledCornerRadii(
    shape: CornerBasedShape,
    scaledSize: Size,
    scale: Float,
    density: androidx.compose.ui.unit.Density,
    layoutDirection: LayoutDirection,
): FloatArray {
    val unscaledSize = Size(scaledSize.width / scale, scaledSize.height / scale)
    val maxRadius = scaledSize.minDimension / 2f
    val isLtr = layoutDirection == LayoutDirection.Ltr
    val tl = (if (isLtr) shape.topStart else shape.topEnd).toPx(unscaledSize, density) * scale
    val tr = (if (isLtr) shape.topEnd else shape.topStart).toPx(unscaledSize, density) * scale
    val br = (if (isLtr) shape.bottomEnd else shape.bottomStart).toPx(unscaledSize, density) * scale
    val bl = (if (isLtr) shape.bottomStart else shape.bottomEnd).toPx(unscaledSize, density) * scale
    return floatArrayOf(
        tl.coerceIn(0f, maxRadius),
        tr.coerceIn(0f, maxRadius),
        br.coerceIn(0f, maxRadius),
        bl.coerceIn(0f, maxRadius),
    )
}

/**
 * Dual-layer physical shadow matching `ref_1` & `ref_2`:
 * 1. Wide ambient lift shadow (separates glass softly above canvas).
 * 2. Tight underside contact shadow (grounds the curved lower lip).
 * 3. Subtle bottom caustic bounce spill for clear convex lenses.
 */
private fun Modifier.drawDualGlassShadow(
    shape: CornerBasedShape,
    spec: OpticalGlassV3Spec,
): Modifier = drawBehind {
    val outline = shape.createOutline(size, layoutDirection, this)
    val cornerRadiusPx = when (outline) {
        is Outline.Rounded -> outline.roundRect.bottomLeftCornerRadius.x
        else -> size.minDimension / 2f
    }.coerceAtMost(size.minDimension / 2f)

    drawIntoCanvas { canvas ->
        val native = canvas.nativeCanvas

        // Ambient wide lift shadow
        if (spec.ambientShadowAlpha > 0.005f) {
            val ambientPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.TRANSPARENT
                setShadowLayer(
                    spec.ambientShadowBlur.toPx(),
                    0f,
                    spec.ambientShadowOffsetY.toPx(),
                    Color(0xFF0A1419).copy(alpha = spec.ambientShadowAlpha).toArgb(),
                )
            }
            native.drawRoundRect(
                0f, 0f, size.width, size.height,
                cornerRadiusPx, cornerRadiusPx,
                ambientPaint,
            )
        }

        // Tight underside contact shadow
        if (spec.contactShadowAlpha > 0.005f) {
            val contactPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.TRANSPARENT
                setShadowLayer(
                    spec.contactShadowBlur.toPx(),
                    0f,
                    spec.contactShadowOffsetY.toPx(),
                    Color(0xFF070E12).copy(alpha = spec.contactShadowAlpha).toArgb(),
                )
            }
            native.drawRoundRect(
                0f, 0f, size.width, size.height,
                cornerRadiusPx, cornerRadiusPx,
                contactPaint,
            )
        }

        // Soft caustic bounce right underneath the lower lip
        if (spec.causticSpillAlpha > 0.005f) {
            val causticPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.TRANSPARENT
                setShadowLayer(
                    9.dp.toPx(),
                    0f,
                    2.5.dp.toPx(),
                    Color(0xFFEAF4F8).copy(alpha = spec.causticSpillAlpha).toArgb(),
                )
            }
            val inset = size.minDimension * 0.16f
            native.drawRoundRect(
                inset,
                size.height * 0.62f,
                size.width - inset,
                size.height - 1.dp.toPx(),
                cornerRadiusPx * 0.4f,
                cornerRadiusPx * 0.4f,
                causticPaint,
            )
        }
    }
}

/**
 * Multi-pass Canvas fallback for API < 33 or `reduceDynamicBlur`.
 * Mimics internal meniscus scatter, concave top shading, dark Fresnel flanks,
 * and top/bottom-masked specular arcs without a cheap uniform white outline.
 */
internal fun Modifier.drawFallbackOpticalGlass(
    shape: Shape,
    spec: OpticalGlassV3Spec,
    activeTint: Color = Color.Transparent,
    adaptiveScrimColor: Color = Color.Transparent,
): Modifier = drawWithContent {
    val outline = shape.createOutline(size, layoutDirection, this)
    val radius = when (outline) {
        is Outline.Rounded -> outline.roundRect.bottomLeftCornerRadius.x
        else -> size.minDimension / 2f
    }.coerceAtMost(size.minDimension / 2f)

    val path = Path().apply {
        addRoundRect(
            RoundRect(
                rect = Rect(Offset.Zero, size),
                cornerRadius = CornerRadius(radius, radius),
            ),
        )
    }

    clipPath(path) {
        // Base translucent glass body
        val baseTop = if (spec.mode == OpticalGlassV3Mode.FrostedCapsule) 0.24f else 0.12f
        val baseBot = if (spec.mode == OpticalGlassV3Mode.FrostedCapsule) 0.18f else 0.20f
        drawRect(
            brush = Brush.verticalGradient(
                listOf(
                    Color(0xFF1A2830).copy(alpha = baseTop),
                    Color(0xFF425862).copy(alpha = baseBot),
                ),
            ),
        )

        // Adaptive contrast scrim (Light Mode / bright artwork legibility)
        if (adaptiveScrimColor.alpha > 0.001f) {
            drawRect(color = adaptiveScrimColor)
        }

        // Volumetric active tint feathered slightly inside the curved bevel
        if (activeTint.alpha > 0.001f) {
            drawRect(
                brush = Brush.horizontalGradient(
                    listOf(
                        activeTint.copy(alpha = (activeTint.alpha * 0.96f).coerceIn(0f, 1f)),
                        activeTint.copy(alpha = (activeTint.alpha * 0.72f).coerceIn(0f, 1f)),
                    ),
                ),
            )
            drawRoundRect(
                brush = Brush.verticalGradient(
                    listOf(
                        activeTint.copy(alpha = (activeTint.alpha * 0.28f).coerceIn(0f, 1f)),
                        Color.Transparent,
                        activeTint.copy(alpha = (activeTint.alpha * 0.20f).coerceIn(0f, 1f)),
                    ),
                ),
                cornerRadius = CornerRadius(radius, radius),
            )
        }

        // Curved outer bevel depth (frosted bullnose wall for FrostedCapsule, crisp lens lip for ClearLens)
        val bevelRingWidth = if (spec.mode == OpticalGlassV3Mode.FrostedCapsule) {
            (spec.bevelWidth.toPx() * 0.55f).coerceIn(3.dp.toPx(), 7.dp.toPx())
        } else {
            (spec.bevelWidth.toPx() * 0.35f).coerceIn(2.dp.toPx(), 4.5.dp.toPx())
        }
        val bevelRingAlpha = if (spec.mode == OpticalGlassV3Mode.FrostedCapsule) 0.22f else 0.12f
        drawRoundRect(
            brush = Brush.verticalGradient(
                0f to Color.White.copy(alpha = bevelRingAlpha),
                0.42f to Color.Transparent,
                0.58f to Color.Transparent,
                1f to Color(0xFFEAF4F8).copy(alpha = bevelRingAlpha * 1.15f),
            ),
            topLeft = Offset(bevelRingWidth * 0.5f, bevelRingWidth * 0.5f),
            size = Size(
                (size.width - bevelRingWidth).coerceAtLeast(0f),
                (size.height - bevelRingWidth).coerceAtLeast(0f),
            ),
            cornerRadius = CornerRadius((radius - bevelRingWidth * 0.5f).coerceAtLeast(0f)),
            style = Stroke(width = bevelRingWidth),
        )

        // Subtle concave inner shadow at the top edge
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF060E13).copy(alpha = (0.34f * spec.meniscusStrength).coerceIn(0f, 0.55f)),
                    Color.Transparent,
                ),
                startY = 0f,
                endY = size.height * 0.42f,
            ),
        )

        // Broad internal meniscus glow pooling inside the bottom rim
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    Color(0xFFEAF6FC).copy(alpha = (0.40f * spec.meniscusStrength).coerceIn(0f, 0.58f)),
                ),
                startY = size.height * 0.48f,
                endY = size.height,
            ),
        )

        // Dark Fresnel flanks (left & right vertical curves only)
        drawRoundRect(
            brush = Brush.horizontalGradient(
                0f to Color(0xFF040A0E).copy(alpha = (0.72f * spec.fresnelStrength).coerceIn(0f, 0.86f)),
                0.22f to Color.Transparent,
                0.78f to Color.Transparent,
                1f to Color(0xFF040A0E).copy(alpha = (0.72f * spec.fresnelStrength).coerceIn(0f, 0.86f)),
            ),
            cornerRadius = CornerRadius(radius, radius),
            style = Stroke(width = 3.dp.toPx()),
        )

        // Top & bottom directional specular arcs (zero brightness on flanks)
        drawDirectionalSpecularArcs(radius = radius, strength = spec.specularStrength)
    }

    drawContent()
}

private fun DrawScope.drawDirectionalSpecularArcs(radius: Float, strength: Float) {
    val inset = 1.dp.toPx()
    val strokeW = 1.6.dp.toPx()
    val topAlpha = (0.90f * strength).coerceIn(0f, 1f)
    val botAlpha = (0.98f * strength).coerceIn(0f, 1f)
    val arcBrush = Brush.verticalGradient(
        0.0f to Color.White.copy(alpha = topAlpha),
        0.26f to Color.White.copy(alpha = 0.0f),
        0.72f to Color.White.copy(alpha = 0.0f),
        1.0f to Color.White.copy(alpha = botAlpha),
    )
    drawRoundRect(
        brush = arcBrush,
        topLeft = Offset(inset, inset),
        size = Size(size.width - inset * 2f, size.height - inset * 2f),
        cornerRadius = CornerRadius((radius - inset).coerceAtLeast(0f)),
        style = Stroke(width = strokeW),
    )
}

// ============================================================================
// Prototype Composables matching ref_1, ref_2, and ref_3
// ============================================================================

/** Circular Clear Convex Lens icon orb (`ref_2` — `↑`). */
@Composable
fun OpticalGlassOrbButton(
    backdrop: Backdrop,
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    spec: OpticalGlassV3Spec = OpticalGlassV3Spec.ClearLens,
) {
    Box(
        modifier = modifier
            .size(size)
            .opticalGlassV3(
                backdrop = backdrop,
                shape = CircleShape,
                spec = spec,
            )
            .clip(CircleShape)
            .semantics {
                this.contentDescription = contentDescription
                this.role = Role.Button
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(size * 0.42f),
        )
    }
}

/** Pill Clear Convex Lens action button (`ref_2` — `Button`). */
@Composable
fun OpticalGlassPillButton(
    backdrop: Backdrop,
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 64.dp,
    spec: OpticalGlassV3Spec = OpticalGlassV3Spec.ClearLens,
) {
    Box(
        modifier = modifier
            .height(height)
            .opticalGlassV3(
                backdrop = backdrop,
                shape = CircleShape,
                spec = spec,
            )
            .clip(CircleShape)
            .semantics { this.role = Role.Button }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 36.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 21.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = (-0.3).sp,
            maxLines = 1,
        )
    }
}

/**
 * Clear Convex Lens segmented pill (`ref_1` — `Inbox | Draft`) with a
 * **recessed dark optical cavity** for the selected segment and zero hard borders.
 */
@Composable
fun OpticalGlassSegmentedPill(
    backdrop: Backdrop,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 68.dp,
    spec: OpticalGlassV3Spec = OpticalGlassV3Spec.ClearLens,
) {
    require(options.isNotEmpty()) { "OpticalGlassSegmentedPill requires at least one option" }
    BoxWithConstraints(
        modifier = modifier
            .height(height)
            .opticalGlassV3(
                backdrop = backdrop,
                shape = CircleShape,
                spec = spec,
            )
            .clip(CircleShape)
            .padding(3.dp),
    ) {
        val segmentWidth = maxWidth / options.size
        val indicatorOffset by animateDpAsState(
            targetValue = segmentWidth * selectedIndex.coerceIn(0, options.lastIndex),
            animationSpec = spring(
                dampingRatio = 0.82f,
                stiffness = Spring.StiffnessMediumLow,
            ),
            label = "OpticalGlassV3SegmentOffset",
        )

        // Recessed optical cavity — soft translucent top-shaded depth, no hard white border.
        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .recessedOpticalCavity(shape = CircleShape, isLightSurface = false),
        )

        Row(modifier = Modifier.fillMaxSize()) {
            options.forEachIndexed { index, label ->
                val isSelected = index == selectedIndex
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) Color.White else Color.White.copy(alpha = 0.56f),
                    label = "OpticalGlassV3SegmentText",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .semantics {
                            role = Role.Tab
                            selected = isSelected
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onSelect(index) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = textColor,
                        fontSize = 18.sp,
                        fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                        letterSpacing = (-0.2).sp,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * Stacked Frosted Bullnose Capsule row (`ref_3` — `Qualification / Demo / Job log`).
 *
 * When [active] is true, the capsule ignites with an SDF-feathered **volumetric
 * subsurface wash** ([activeTint]) that fades out before the rim so the frosted
 * glass bevel stays crisp, paired with a nested translucent pill CTA ([actionLabel]).
 */
@Composable
fun OpticalGlassCapsuleRow(
    backdrop: Backdrop,
    title: String,
    subtitle: String,
    leadingIcon: ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    activeTint: Color = Color(0xFF1E7E5B).copy(alpha = 0.78f),
    actionLabel: String = "Open",
    spec: OpticalGlassV3Spec = OpticalGlassV3Spec.FrostedCapsule,
) {
    val rowTint = if (active) activeTint else Color.Transparent
    val subtleTextShadow = remember {
        TextShadow(
            color = Color.Black.copy(alpha = 0.18f),
            offset = Offset(0f, 1f),
            blurRadius = 3f,
        )
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(74.dp)
            .opticalGlassV3(
                backdrop = backdrop,
                shape = CircleShape,
                spec = spec,
                activeTint = rowTint,
            )
            .clip(CircleShape)
            .semantics {
                role = Role.Button
                selected = active
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(start = 22.dp, end = if (active) 16.dp else 22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = leadingIcon,
            contentDescription = null,
            tint = Color.White.copy(alpha = if (active) 0.94f else 0.86f),
            modifier = Modifier.size(21.dp),
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = title,
                style = TextStyle(
                    color = Color.White.copy(alpha = 0.96f),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Normal,
                    letterSpacing = (-0.2).sp,
                    shadow = subtleTextShadow,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = TextStyle(
                    color = Color.White.copy(alpha = if (active) 0.62f else 0.56f),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Normal,
                    shadow = subtleTextShadow,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        if (active) {
            Box(
                modifier = Modifier
                    .height(38.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0xFF0A1D16).copy(alpha = 0.24f),
                                Color(0xFF0C221A).copy(alpha = 0.34f),
                            ),
                        ),
                    )
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = actionLabel,
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                )
            }
        } else {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "Add $title",
                tint = Color.White.copy(alpha = 0.88f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
