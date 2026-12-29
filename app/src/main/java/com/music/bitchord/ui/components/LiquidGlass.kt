/*
 * Copyright (C) 2026 Shivanshu (code4nigel) <https://github.com/code4nigel/ChordPlay>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * The glass rendering itself is Kyant0/backdrop (Apache-2.0), vendored at
 * [com.music.bitchord.ui.components.backdrop] — see that package for the
 * upstream attribution. This file is the integration glue, adapted from
 * EchoMusicApp/Echo-Music's GlassEffectConfig/Modifier.liquidGlass
 * (GPL-3.0), cut down from Echo's full per-component/vibrancy-slider config
 * to the single on/off switch BitChord exposes in Settings. It is used by the
 * floating nav bar and, while enabled, the app-wide floating top controls.
 */
package com.music.bitchord.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.util.lerp
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.DockStyle
import com.music.bitchord.data.settings.SurfaceStyle
import androidx.compose.material3.surfaceColorAtElevation
import com.music.bitchord.ui.components.backdrop.Backdrop
import com.music.bitchord.ui.components.backdrop.BackdropEffectScope
import com.music.bitchord.ui.components.backdrop.backdrops.LayerBackdrop
import com.music.bitchord.ui.components.backdrop.drawBackdrop
import com.music.bitchord.ui.components.backdrop.effects.blur
import com.music.bitchord.ui.components.backdrop.effects.colorControls
import com.music.bitchord.ui.components.backdrop.effects.lens
import com.music.bitchord.ui.components.backdrop.highlight.Highlight
import com.music.bitchord.ui.components.backdrop.highlight.HighlightElement
import com.music.bitchord.ui.components.backdrop.highlight.HighlightStyle
import com.music.bitchord.ui.components.backdrop.internal.ShapeProvider
import com.music.bitchord.ui.components.backdrop.isRuntimeShaderSupported
import com.music.bitchord.ui.components.backdrop.shadow.Shadow
import com.music.bitchord.ui.components.glassv3.OpticalGlassV3Spec
import com.music.bitchord.ui.components.glassv3.drawFallbackOpticalGlass
import com.music.bitchord.ui.components.glassv3.opticalGlassV3
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint

/** Whether the liquid glass nav bar is turned on — see [AppSettings.liquidGlass]. */
val LocalLiquidGlassEnabled = staticCompositionLocalOf { false }

/** Global surface style — see [AppSettings.surfaceStyle]. */
val LocalSurfaceStyle = staticCompositionLocalOf { SurfaceStyle.FROST }

/**
 * Resolves the effective [SurfaceStyle] after accounting for hardware blur support
 * and the user's [AppSettings.reduceDynamicBlur] accessibility preference.
 *
 * - [SurfaceStyle.LIQUID_GLASS] falls back to [SurfaceStyle.FROST] when optical glass
 *   is unsupported (Android < 12), and to [SurfaceStyle.SOLID] under `reduceDynamicBlur`.
 * - [SurfaceStyle.FROST] falls back to [SurfaceStyle.SOLID] under `reduceDynamicBlur`.
 * - [SurfaceStyle.SOLID] always remains [SurfaceStyle.SOLID].
 */
fun resolveEffectiveSurfaceStyle(
    selected: SurfaceStyle,
    glassSupported: Boolean,
    reduceDynamicBlur: Boolean,
): SurfaceStyle = when (selected) {
    SurfaceStyle.LIQUID_GLASS -> when {
        reduceDynamicBlur -> SurfaceStyle.SOLID
        !glassSupported -> SurfaceStyle.FROST
        else -> SurfaceStyle.LIQUID_GLASS
    }
    SurfaceStyle.OPTICAL_GLASS_V3 -> when {
        reduceDynamicBlur -> SurfaceStyle.SOLID
        !glassSupported -> SurfaceStyle.FROST
        else -> SurfaceStyle.OPTICAL_GLASS_V3
    }
    SurfaceStyle.FROST -> if (reduceDynamicBlur) SurfaceStyle.SOLID else SurfaceStyle.FROST
    SurfaceStyle.SOLID -> SurfaceStyle.SOLID
    SurfaceStyle.OG_CHORDPLAY -> SurfaceStyle.OG_CHORDPLAY
}

/** Reads the active global [SurfaceStyle] directly from [AppSettings] with runtime fallbacks applied. */
@Composable
fun rememberEffectiveSurfaceStyle(): SurfaceStyle {
    val selected by AppSettings.surfaceStyle.collectAsStateWithLifecycle()
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    return resolveEffectiveSurfaceStyle(
        selected = selected,
        glassSupported = isGlassSupported(),
        reduceDynamicBlur = reduceDynamicBlur,
    )
}

/**
 * Reads the active Now Playing [SurfaceStyle]: follows the global [AppSettings.surfaceStyle]
 * when [AppSettings.syncSurfaceStyleToNowPlaying] is enabled, or [AppSettings.nowPlayingSurfaceStyle]
 * when unsynced.
 */
@Composable
fun rememberEffectiveNowPlayingSurfaceStyle(): SurfaceStyle {
    val syncToNowPlaying by AppSettings.syncSurfaceStyleToNowPlaying.collectAsStateWithLifecycle()
    val globalSelected by AppSettings.surfaceStyle.collectAsStateWithLifecycle()
    val nowPlayingSelected by AppSettings.nowPlayingSurfaceStyle.collectAsStateWithLifecycle()
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    return resolveEffectiveSurfaceStyle(
        selected = if (syncToNowPlaying) globalSelected else nowPlayingSelected,
        glassSupported = isGlassSupported(),
        reduceDynamicBlur = reduceDynamicBlur,
    )
}

/**
 * Derives a rich, hue-matched solid fill from the track artwork's [accentColor] for
 * [SurfaceStyle.SOLID] on Now Playing, clamping luminance into a readable medium-dark band
 * so white icons and text stay crisp even on bright yellow or pastel artworks.
 */
internal fun resolveArtworkSolidFill(
    accentColor: Color?,
    active: Boolean,
): Color {
    val source = accentColor?.takeIf { it != Color.Transparent && it.alpha > 0.05f }
        ?: return if (active) Color(0xFF3A4458).copy(alpha = 0.96f) else Color(0xFF282D38).copy(alpha = 0.96f)
    val lum = source.luminance()
    val minLum = if (active) 0.16f else 0.12f
    val maxLum = if (active) 0.34f else 0.24f
    val targetLum = if (active) 0.26f else 0.18f
    val adjusted = when {
        lum > maxLum -> {
            // Scale RGB proportionally so yellow/gold stays warm golden-olive instead of muddy grey.
            val factor = kotlin.math.sqrt((targetLum / lum.coerceAtLeast(0.001f)).toDouble())
                .toFloat()
                .coerceIn(0.36f, 0.92f)
            Color(
                red = (source.red * factor).coerceIn(0f, 1f),
                green = (source.green * factor).coerceIn(0f, 1f),
                blue = (source.blue * factor).coerceIn(0f, 1f),
                alpha = 1f,
            )
        }
        lum < minLum -> {
            val lift = ((minLum - lum) * 1.4f).coerceIn(0.10f, 0.34f)
            lerpColor(source, Color.White, lift)
        }
        else -> source
    }
    return adjusted.copy(alpha = 0.96f)
}

/** Shared `1.dp` directional specular rim brush for Frosted Acrylic surfaces (`chordplay_ui_v2`). */
@Composable
internal fun rememberFrostSpecularRimBrush(isLightSurface: Boolean): Brush = remember(isLightSurface) {
    if (isLightSurface) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.72f),
                Color.White.copy(alpha = 0.34f),
                Color.White.copy(alpha = 0.48f),
            ),
        )
    } else {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.38f),
                Color.White.copy(alpha = 0.12f),
                Color.White.copy(alpha = 0.22f),
            ),
        )
    }
}

/** Shared soft matte fill + hairline border for [SurfaceStyle.SOLID] and `reduceDynamicBlur` fallbacks. */
@Composable
internal fun Modifier.solidSurface(
    shape: CornerBasedShape,
    color: Color = MaterialTheme.colorScheme.surfaceColorAtElevation(3.dp),
): Modifier {
    val isLightSurface = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    val borderColor = if (isLightSurface) {
        Color.Black.copy(alpha = 0.10f)
    } else {
        Color.White.copy(alpha = 0.12f)
    }
    return this
        .clip(shape)
        .background(color.copy(alpha = 0.96f), shape)
        .border(GLASS_EDGE_WIDTH, borderColor, shape)
}

/** The backdrop content (app UI) that a liquid glass surface samples from. */
val LocalAppBackdrop = staticCompositionLocalOf<Backdrop> { error("No AppBackdrop provided") }

/** True while app-level motion is active so glass surfaces hold their last capture. */
val LocalAppBackdropFrozen = staticCompositionLocalOf<() -> Boolean> { { false } }

/** Shared app [HazeState] so Adaptive dock surfaces can blur live content behind them. */
val LocalAppHazeState = staticCompositionLocalOf<HazeState?> { null }

/**
 * Recorded backdrop of the open player screen underneath modal overlays
 * (Audio options, Audio Pipeline, Cast, Video quality, Lyrics style).
 */
val LocalPlayerOverlayBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/**
 * Recorded player backdrop layer (mesh/artwork/video/canvas ONLY, sibling to controls)
 * so always-visible player controls can apply real optical Liquid Glass lens refraction
 * without recursive self-capture.
 */
val LocalPlayerControlBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/**
 * Recorded page background layer (sibling to page bodies in `MainActivity`)
 * so inline Home, Library, Explore, and Search chrome can apply live optical
 * Glass v3 shader refraction without recursive self-capture.
 */
internal val LocalPageBackgroundBackdrop = compositionLocalOf<Backdrop?> { null }

/**
 * Where a [liquidGlass] surface composed under it also records the glass it
 * draws — the sampled, blurred and tinted backdrop, without its rim or shadow —
 * so a lens above it can refract that surface rather than the page behind it.
 * The tab bar's travelling selection pill is the one reader; see
 * [com.music.bitchord.ui.components.floatingtabbar.GlassSelectionPill].
 */
internal val LocalGlassExport = compositionLocalOf<LayerBackdrop?> { null }

/**
 * The backdrop blur pipeline requires [android.graphics.RenderEffect] on a
 * [android.graphics.RenderNode], available from Android 12 (API 31).
 */
fun isGlassSupported(sdkInt: Int = Build.VERSION.SDK_INT): Boolean = sdkInt >= Build.VERSION_CODES.S

/** Apple-matched defaults (Echo's GlassEffectConfig()), fixed rather than user sliders. */
private const val VIBRANCY = 1f
private const val BLUR_RADIUS_DP = 8f
private const val LENS_HEIGHT = 0.5f
private const val LENS_AMOUNT = 0.5f
private const val LENS_MAX_DP = 48f
private const val SURFACE_OPACITY = 0.4f

/**
 * Resolution fraction the glass surface records and processes its backdrop at.
 *
 * A third, which is what Echo's `glassResolutionScale` comes to at this blur
 * radius. It was briefly raised to a half while the sharp-text bug was being
 * chased — wrongly, as it turned out: the cause was a transparent backdrop, not
 * the resample (see MainActivity's `paintBackdrop`). A third is nine times fewer
 * pixels than full resolution through the colour matrix, the blur and the lens
 * shader, on as many as six surfaces at once in the middle of a fold, and the
 * blur is what hides the upscale.
 */
private const val GLASS_RESOLUTION_SCALE = 0.33f

/**
 * The hairline along a bar's edge, and what stands in for the glass rim
 * wherever the glass itself is not drawn.
 *
 * A surface filled with the theme's own `surface` colour has no edge of its own
 * against a dark page — it is the same near-black the page is. The glass gets
 * its edge from [Highlight], and this is that edge for everything that does not.
 */
internal val GLASS_EDGE_WIDTH = 0.5.dp
internal val GLASS_EDGE_COLOR = Color.White.copy(alpha = 0.10f)

/**
 * Icon and label colour for content sitting on a glass surface.
 *
 * Glass shows whatever is behind it rather than the theme's surface colour, so
 * the usual onSurface greys have nothing dependable to sit against. Pure black
 * or white off the theme's luminance is the only tint that holds against
 * arbitrary artwork, and it is what Echo's own glass nav bar uses.
 */
@Composable
fun glassContentColor(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) Color.Black else Color.White

/**
 * Resolves the selected-tab pill highlight color for the integrated navigation dock:
 * - Liquid Glass active (`DockStyle.LIQUID`): bright translucent white frost (`White 0.22f` dark / `0.62f` light).
 * - Adaptive dock (`DockStyle.ADAPTIVE` or non-liquid fallback): dark translucent pill (`Black 0.42f` dark / `0.12f` light)
 *   keeping selected tab glyphs crisp white on dark surfaces and black on light surfaces.
 */
internal fun resolveDockIndicatorColor(
    dockStyle: DockStyle,
    liquidGlassEnabled: Boolean,
    isLightSurface: Boolean,
): Color {
    val useWhiteLiquidHighlight = dockStyle == DockStyle.LIQUID ||
        (dockStyle != DockStyle.ADAPTIVE && liquidGlassEnabled)
    return if (useWhiteLiquidHighlight) {
        if (isLightSurface) {
            Color.White.copy(alpha = 0.62f)
        } else {
            Color.White.copy(alpha = 0.22f)
        }
    } else {
        if (isLightSurface) {
            Color.Black.copy(alpha = 0.12f)
        } else {
            Color.Black.copy(alpha = 0.42f)
        }
    }
}

/**
 * Selected-tab indicator colour for the floating dock surface: dark translucent
 * in Adaptive mode, and bright translucent white frost in Liquid Glass mode.
 */
@Composable
fun glassIndicatorColor(): Color {
    val dockStyle by AppSettings.dockStyle.collectAsStateWithLifecycle()
    val effectiveStyle = rememberEffectiveSurfaceStyle()
    val isLightSurface = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    return resolveDockIndicatorColor(
        dockStyle = dockStyle,
        liquidGlassEnabled = effectiveStyle.isLiquidLike,
        isLightSurface = isLightSurface,
    )
}

/**
 * A lightweight visual match for the active [SurfaceStyle] over a stable background.
 *
 * - [SurfaceStyle.LIQUID_GLASS]: translucent tint + directional highlight + hairline.
 * - [SurfaceStyle.FROST]: diffused milky/dark acrylic wash + subtle `1.dp` specular rim.
 * - [SurfaceStyle.SOLID]: crisp [fallbackColor] + subtle hairline.
 */
@Composable
fun Modifier.lightweightLiquidGlass(
    shape: CornerBasedShape,
    fallbackColor: Color,
): Modifier {
    val effectiveStyle = rememberEffectiveSurfaceStyle()
    val intensity by AppSettings.liquidGlassIntensity.collectAsStateWithLifecycle()
    val v3Blur by AppSettings.opticalGlassV3Blur.collectAsStateWithLifecycle()
    val v3Depth by AppSettings.opticalGlassV3Depth.collectAsStateWithLifecycle()
    val frostIntensity by AppSettings.adaptiveDockBlurIntensity.collectAsStateWithLifecycle()
    val isLightSurface = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    val shapeProvider = remember(shape) { ShapeProvider { shape } }

    return when (effectiveStyle) {
        SurfaceStyle.OPTICAL_GLASS_V3 -> {
            val spec = OpticalGlassV3Spec.adaptiveClearLens(
                isLightSurface = isLightSurface,
                intensity = intensity,
                blurStrength = v3Blur,
                depthStrength = v3Depth,
            )
            val scrim = if (isLightSurface) {
                Color.White.copy(alpha = 0.28f)
            } else {
                Color.Transparent
            }
            clip(shape).drawFallbackOpticalGlass(
                shape = shape,
                spec = spec,
                adaptiveScrimColor = scrim,
            )
        }
        SurfaceStyle.LIQUID_GLASS -> {
            val glassTint = if (isLightSurface) Color(0xFFFAFAFA) else Color(0xFF121212)
            val alpha = (SURFACE_OPACITY * (0.6f + 0.5f * intensity)).coerceIn(0.15f, 0.85f)
            clip(shape)
                .background(color = glassTint.copy(alpha = alpha), shape = shape)
                .then(
                    HighlightElement(
                        shapeProvider = shapeProvider,
                        highlight = { Highlight.Default },
                    ),
                )
        }
        SurfaceStyle.FROST,
        SurfaceStyle.OG_CHORDPLAY,
        -> {
            val clamped = frostIntensity.coerceIn(0f, 1f)
            val frostWash = remember(isLightSurface, clamped) {
                if (isLightSurface) {
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = lerp(0.84f, 0.60f, clamped)),
                            Color(0xFFF3F5F8).copy(alpha = lerp(0.78f, 0.52f, clamped)),
                        ),
                    )
                } else {
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = lerp(0.12f, 0.19f, clamped)),
                            Color(0xFF1A1C22).copy(alpha = lerp(0.72f, 0.50f, clamped)),
                        ),
                    )
                }
            }
            clip(shape)
                .background(brush = frostWash, shape = shape)
        }
        SurfaceStyle.SOLID -> {
            val borderColor = if (isLightSurface) Color.Black.copy(alpha = 0.08f) else GLASS_EDGE_COLOR
            clip(shape)
                .background(color = fallbackColor, shape = shape)
                .border(GLASS_EDGE_WIDTH, borderColor, shape)
        }
    }
}

/**
 * Renders this composable using the active global [SurfaceStyle]:
 * - [SurfaceStyle.LIQUID_GLASS]: optical backdrop refraction (`lens()` + blur + specular highlight).
 * - [SurfaceStyle.FROST]: smooth diffused frosted acrylic blur (backdrop `blur()` WITHOUT `lens()`,
 *   soft milky/dark tint, subtle `1.dp` directional specular rim) preserving high text legibility.
 * - [SurfaceStyle.SOLID]: crisp matte surface fill with hairline border and minimal GPU overhead.
 *
 * Respects [AppSettings.reduceDynamicBlur] and falls back cleanly on Android < 12.
 *
 * [shape] is restricted to [CornerBasedShape] because the backdrop's lens effect
 * throws for any other shape type.
 */
@Composable
fun Modifier.liquidGlass(
    shape: CornerBasedShape,
    backdrop: Backdrop? = null,
    hazeStateOverride: HazeState? = null,
    frozen: () -> Boolean = LocalAppBackdropFrozen.current,
    freezeGeometry: () -> Boolean = { false },
    surfaceTintOverride: Color? = null,
    surfaceOpacityOverride: Float? = null,
    castsShadow: Boolean = true,
    surfaceStyleOverride: SurfaceStyle? = null,
): Modifier {
    val isSupported = isGlassSupported()
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val adaptiveBlurIntensity by AppSettings.adaptiveDockBlurIntensity.collectAsStateWithLifecycle()
    val effectiveStyle = surfaceStyleOverride ?: rememberEffectiveSurfaceStyle()
    val hazeState = hazeStateOverride ?: LocalAppHazeState.current
    val isLightSurface = MaterialTheme.colorScheme.surface.luminance() > 0.5f

    // Solid mode or Reduce Dynamic Blur: crisp matte high-contrast fill, zero blur/lens cost.
    if (effectiveStyle == SurfaceStyle.SOLID || reduceDynamicBlur) {
        val surfaceColor = surfaceTintOverride ?: MaterialTheme.colorScheme.surfaceColorAtElevation(3.dp)
        return solidSurface(shape = shape, color = surfaceColor)
    }

    // Frost or OG ChordPlay mode: smooth diffused frosted acrylic blur WITHOUT optical lens refraction.
    if (effectiveStyle == SurfaceStyle.FROST || effectiveStyle == SurfaceStyle.OG_CHORDPLAY) {
        val clamped = adaptiveBlurIntensity.coerceIn(0f, 1f)
        val surfaceColor = surfaceTintOverride ?: MaterialTheme.colorScheme.surfaceColorAtElevation(3.dp)
        val rimBrush = rememberFrostSpecularRimBrush(isLightSurface)
        val acrylicWash = remember(surfaceColor, isLightSurface, clamped) {
            if (isLightSurface) {
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = lerp(0.56f, 0.30f, clamped)),
                        surfaceColor.copy(alpha = lerp(0.42f, 0.22f, clamped)),
                    ),
                )
            } else {
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = lerp(0.11f, 0.16f, clamped)),
                        surfaceColor.copy(alpha = lerp(0.44f, 0.24f, clamped)),
                    ),
                )
            }
        }

        // Prefer explicit recorded backdrop blur (no lens()) when a dedicated recorded backdrop is supplied
        // (e.g. player overlays/controls). Never sample LocalAppBackdrop in FROST mode because MainActivity
        // only records LocalAppBackdrop for Liquid Glass; fall through to live Haze instead.
        val isDedicatedRecordedBackdrop = backdrop != null && backdrop !== LocalAppBackdrop.current
        if (isDedicatedRecordedBackdrop && isSupported) {
            val density = LocalDensity.current
            val blurPx = with(density) { lerp(0f, 36f, clamped).dp.toPx() } * GLASS_RESOLUTION_SCALE
            val frostTintAlpha = surfaceOpacityOverride ?: if (isLightSurface) {
                lerp(0.80f, 0.44f, clamped)
            } else {
                lerp(0.76f, 0.40f, clamped)
            }
            val frostTintColor = remember(surfaceColor, frostTintAlpha) {
                surfaceColor.copy(alpha = frostTintAlpha)
            }
            val shapeProvider = remember(shape) { { shape } }
            val frostEffects = remember(blurPx) {
                val block: BackdropEffectScope.() -> Unit = {
                    colorControls(saturation = 1.15f)
                    if (blurPx > 0.5f) blur(blurPx)
                }
                block
            }
            val onDrawSurface = remember(frostTintColor) {
                val block: DrawScope.() -> Unit = {
                    drawRect(color = frostTintColor, size = size)
                }
                block
            }
            val shadowProvider = remember(castsShadow) { { if (castsShadow) Shadow.Default else null } }
            return drawBackdrop(
                backdrop = backdrop,
                shape = shapeProvider,
                effects = frostEffects,
                highlight = null,
                shadow = shadowProvider,
                onDrawSurface = onDrawSurface,
                backdropScale = GLASS_RESOLUTION_SCALE,
                frozen = {
                    GlassMotion.sheet.frozen() ||
                        GlassMotion.nav.frozen() ||
                        GlassMotion.scroll.frozen() ||
                        frozen()
                },
                freezeGeometry = freezeGeometry,
            )
                .background(acrylicWash, shape)
                .border(width = 1.dp, brush = rimBrush, shape = shape)
        }

        // Live Haze frosted acrylic blur (works on API 31+ with RenderEffect and degrades cleanly on older Android).
        if (hazeState != null && clamped > 0.01f) {
            val blurRadius = lerp(2f, 36f, clamped).dp
            val tintAlpha = surfaceOpacityOverride ?: if (isLightSurface) {
                lerp(0.84f, 0.52f, clamped)
            } else {
                lerp(0.80f, 0.44f, clamped)
            }
            val frostStyle = remember(surfaceColor, blurRadius, tintAlpha) {
                HazeStyle(
                    backgroundColor = surfaceColor,
                    tints = listOf(HazeTint(surfaceColor.copy(alpha = tintAlpha))),
                    blurRadius = blurRadius,
                    noiseFactor = 0.04f,
                    fallbackTint = HazeTint(surfaceColor),
                )
            }
            return this
                .clip(shape)
                .optimizedHazeEffect(state = hazeState, style = frostStyle)
                .background(acrylicWash, shape)
                .border(width = 1.dp, brush = rimBrush, shape = shape)
        }

        // Graceful fallback when neither backdrop nor hazeState is available (or blur intensity is 0%).
        val fallbackAlpha = if (isLightSurface) 0.90f else 0.88f
        return this
            .clip(shape)
            .background(surfaceColor.copy(alpha = fallbackAlpha), shape)
            .background(acrylicWash, shape)
            .border(width = 1.dp, brush = rimBrush, shape = shape)
    }

    // Optical Liquid Glass v3 (chordplay_ui_v3): physical 3D SDF bevel refraction,
    // Fresnel edge darkening, dual-peak top/bottom speculars, and dual-layer shadows.
    if (effectiveStyle == SurfaceStyle.OPTICAL_GLASS_V3) {
        if (!isSupported) {
            val surfaceColor = surfaceTintOverride ?: MaterialTheme.colorScheme.surfaceColorAtElevation(3.dp)
            return solidSurface(shape = shape, color = surfaceColor)
        }
        val activeBackdrop = backdrop ?: LocalAppBackdrop.current
        val exportedBackdrop = LocalGlassExport.current
        val intensity by AppSettings.liquidGlassIntensity.collectAsStateWithLifecycle()
        val v3Blur by AppSettings.opticalGlassV3Blur.collectAsStateWithLifecycle()
        val v3Depth by AppSettings.opticalGlassV3Depth.collectAsStateWithLifecycle()
        val spec = remember(isLightSurface, intensity, v3Blur, v3Depth) {
            OpticalGlassV3Spec.adaptiveClearLens(
                isLightSurface = isLightSurface,
                intensity = intensity,
                blurStrength = v3Blur,
                depthStrength = v3Depth,
            )
        }
        val adaptiveScrimColor = remember(surfaceTintOverride, surfaceOpacityOverride, isLightSurface) {
            if (isLightSurface) {
                (surfaceTintOverride ?: Color.White).copy(alpha = surfaceOpacityOverride ?: 0.22f)
            } else {
                surfaceTintOverride?.copy(alpha = surfaceOpacityOverride ?: 0.14f) ?: Color.Transparent
            }
        }
        return opticalGlassV3(
            backdrop = activeBackdrop,
            shape = shape,
            spec = spec,
            adaptiveScrimColor = adaptiveScrimColor,
            castsShadow = castsShadow,
            frozen = {
                GlassMotion.sheet.frozen() ||
                    GlassMotion.nav.frozen() ||
                    GlassMotion.scroll.frozen() ||
                    frozen()
            },
            freezeGeometry = freezeGeometry,
            exportedBackdrop = exportedBackdrop,
        )
    }

    // Optical Liquid Glass mode (requires API 31+; safe guard in case called directly).
    if (!isSupported) {
        val surfaceColor = surfaceTintOverride ?: MaterialTheme.colorScheme.surfaceColorAtElevation(3.dp)
        return solidSurface(shape = shape, color = surfaceColor)
    }
    val activeBackdrop = backdrop ?: LocalAppBackdrop.current
    val exportedBackdrop = LocalGlassExport.current
    val density = LocalDensity.current
    val intensity by AppSettings.liquidGlassIntensity.collectAsStateWithLifecycle()
    val blurPx = with(density) { (BLUR_RADIUS_DP * (1.2f * intensity.coerceIn(0f, 1f))).dp.toPx() } * GLASS_RESOLUTION_SCALE
    val lensHeightPx = with(density) { (LENS_HEIGHT * LENS_MAX_DP * intensity).dp.toPx() } * GLASS_RESOLUTION_SCALE
    val lensAmountPx = with(density) { (LENS_AMOUNT * LENS_MAX_DP * intensity).dp.toPx() } * GLASS_RESOLUTION_SCALE
    val surfaceTintColor = surfaceTintOverride ?: if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) {
        Color(0xFFFAFAFA)
    } else {
        Color(0xFF121212)
    }
    val surfaceOpacity = surfaceOpacityOverride ?: SURFACE_OPACITY
    val shapeProvider = remember(shape) { { shape } }
    val effects = remember(blurPx, lensHeightPx, lensAmountPx) {
        val block: BackdropEffectScope.() -> Unit = {
            colorControls(saturation = 1f + 0.5f * VIBRANCY)
            if (blurPx > 0.5f) blur(blurPx)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                lens(
                    refractionHeight = lensHeightPx,
                    refractionAmount = lensAmountPx,
                    depthEffect = true,
                    chromaticAberration = true,
                )
            }
        }
        block
    }
    val highlightProvider = remember { { Highlight.Default } }
    val shadowProvider = remember(castsShadow) { { if (castsShadow) Shadow.Default else null } }
    val surfaceColorWithAlpha = remember(surfaceTintColor, surfaceOpacity) {
        surfaceTintColor.copy(alpha = surfaceOpacity)
    }
    val onDrawSurface = remember(surfaceColorWithAlpha) {
        val block: DrawScope.() -> Unit = {
            drawRect(color = surfaceColorWithAlpha, size = size)
        }
        block
    }

    return drawBackdrop(
        backdrop = activeBackdrop,
        shape = shapeProvider,
        effects = effects,
        highlight = highlightProvider,
        shadow = shadowProvider,
        onDrawSurface = onDrawSurface,
        exportedBackdrop = exportedBackdrop,
        backdropScale = GLASS_RESOLUTION_SCALE,
        frozen = {
            GlassMotion.sheet.frozen() ||
                GlassMotion.nav.frozen() ||
                GlassMotion.scroll.frozen() ||
                frozen()
        },
        freezeGeometry = freezeGeometry,
    )
}

/**
 * Shared dark Liquid Glass surface modifier for white-on-dark player modals
 * (Audio options, Audio Pipeline, Cast, Video quality, Lyrics style).
 * Returns `null` when Liquid Glass is disabled, unsupported, or Reduce Dynamic Blur is active
 * so callers fall back seamlessly to Haze / opaque artwork-tinted surfaces.
 */
@Composable
internal fun rememberPlayerLiquidGlassSurfaceModifier(
    shape: CornerBasedShape,
    accentColor: Color?,
    freezeGeometry: () -> Boolean = { false },
    castsShadow: Boolean = false,
): Modifier? {
    val effectiveStyle = rememberEffectiveNowPlayingSurfaceStyle()
    if (effectiveStyle == SurfaceStyle.SOLID || effectiveStyle == SurfaceStyle.OG_CHORDPLAY) return null

    val effectiveAccent = accentColor ?: Color(0xFF4F5D8A)
    val tintedDarkBase = remember(effectiveAccent) {
        lerpColor(Color(0xFF13141B), effectiveAccent, 0.18f)
    }
    val washGradient = remember(effectiveAccent, tintedDarkBase, effectiveStyle) {
        if (effectiveStyle == SurfaceStyle.FROST) {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.11f),
                    effectiveAccent.copy(alpha = 0.08f),
                    tintedDarkBase.copy(alpha = 0.30f),
                ),
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.13f),
                    effectiveAccent.copy(alpha = 0.09f),
                    tintedDarkBase.copy(alpha = 0.22f),
                    Color.White.copy(alpha = 0.04f),
                ),
            )
        }
    }
    val rimBrush = remember(effectiveAccent, effectiveStyle) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (effectiveStyle == SurfaceStyle.FROST) 0.36f else 0.44f),
                effectiveAccent.copy(alpha = 0.18f),
                Color.White.copy(alpha = 0.14f),
            ),
        )
    }
    val overlayBackdrop = LocalPlayerOverlayBackdrop.current
    val activeBackdrop = overlayBackdrop ?: LocalAppBackdrop.current

    if (effectiveStyle == SurfaceStyle.FROST) {
        val frostIntensity by AppSettings.adaptiveDockBlurIntensity.collectAsStateWithLifecycle()
        val clamped = frostIntensity.coerceIn(0f, 1f)
        // Only draw via LayerBackdrop when ProvidePlayerOverlayBackdrop actually recorded the player;
        // otherwise return null so the caller falls back cleanly to live Haze with the same blur slider.
        if (overlayBackdrop == null || !isGlassSupported()) return null
        val density = LocalDensity.current
        val blurPx = with(density) { lerp(0f, 36f, clamped).dp.toPx() } * GLASS_RESOLUTION_SCALE
        val frostTintAlpha = lerp(0.76f, 0.42f, clamped)
        val frostTintColor = remember(tintedDarkBase, frostTintAlpha) {
            tintedDarkBase.copy(alpha = frostTintAlpha)
        }
        val shapeProvider = remember(shape) { { shape } }
        val frostEffects = remember(blurPx) {
            val block: BackdropEffectScope.() -> Unit = {
                colorControls(saturation = 1.12f)
                if (blurPx > 0.5f) blur(blurPx)
            }
            block
        }
        val onDrawSurface = remember(frostTintColor) {
            val block: DrawScope.() -> Unit = {
                drawRect(color = frostTintColor, size = size)
            }
            block
        }
        val shadowProvider = remember(castsShadow) { { if (castsShadow) Shadow.Default else null } }
        return Modifier
            .clip(shape)
            .drawBackdrop(
                backdrop = overlayBackdrop,
                shape = shapeProvider,
                effects = frostEffects,
                highlight = null,
                shadow = shadowProvider,
                onDrawSurface = onDrawSurface,
                backdropScale = GLASS_RESOLUTION_SCALE,
                frozen = {
                    GlassMotion.sheet.frozen() ||
                        GlassMotion.nav.frozen() ||
                        GlassMotion.scroll.frozen()
                },
                freezeGeometry = freezeGeometry,
            )
            .background(washGradient, shape)
            .border(1.0.dp, rimBrush, shape)
    }

    if (effectiveStyle == SurfaceStyle.OPTICAL_GLASS_V3) {
        val intensity by AppSettings.liquidGlassIntensity.collectAsStateWithLifecycle()
        val v3Blur by AppSettings.opticalGlassV3Blur.collectAsStateWithLifecycle()
        val v3Depth by AppSettings.opticalGlassV3Depth.collectAsStateWithLifecycle()
        val spec = remember(intensity, v3Blur, v3Depth) {
            val baseSpec = OpticalGlassV3Spec.adaptiveClearLens(
                isLightSurface = false,
                intensity = intensity,
                blurStrength = v3Blur,
                depthStrength = v3Depth,
            )
            baseSpec.copy(blurRadius = (22f * v3Blur.coerceIn(0f, 1f)).dp)
        }
        return Modifier.opticalGlassV3(
            backdrop = activeBackdrop,
            shape = shape,
            spec = spec,
            activeTint = effectiveAccent.copy(alpha = 0.28f),
            adaptiveScrimColor = tintedDarkBase.copy(alpha = 0.34f),
            castsShadow = castsShadow,
            freezeGeometry = freezeGeometry,
        )
    }

    return Modifier
        .clip(shape)
        .liquidGlass(
            shape = shape,
            backdrop = activeBackdrop,
            freezeGeometry = freezeGeometry,
            surfaceTintOverride = tintedDarkBase,
            surfaceOpacityOverride = if (effectiveStyle == SurfaceStyle.FROST) 0.52f else 0.36f,
            castsShadow = castsShadow,
            surfaceStyleOverride = effectiveStyle,
        )
        .background(washGradient, shape)
        .border(1.0.dp, rimBrush, shape)
}

/**
 * Optical Liquid Glass / artwork-tinted Frost modifier for always-visible player controls
 * (top bar buttons, bottom quality pill, header capsule, action pills, and transport droplets).
 * - [SurfaceStyle.LIQUID_GLASS]: real optical `drawBackdrop` + `blur` + `lens()` refraction
 *   against [LocalPlayerControlBackdrop] with curved specular highlight and zero border when
 *   [showBorder] is `false`. Falls back to translucent artwork-tinted wash + highlight when
 *   backdrop capture is unavailable (e.g. API < 31 or `reduceDynamicBlur`).
 * - [SurfaceStyle.FROST]: artwork-derived acrylic wash scaled by frost intensity (no dark
 *   hardcoded charcoal gray over bright artworks).
 * - [SurfaceStyle.SOLID]: returns `null` so callers render their matte artwork-tinted fill.
 */
@Composable
internal fun rememberPlayerControlLiquidGlassModifier(
    shape: CornerBasedShape,
    accentColor: Color? = null,
    showBorder: Boolean = true,
    active: Boolean = false,
    isHeroControl: Boolean = false,
    isContainer: Boolean = false,
    isTopBar: Boolean = false,
): Modifier? {
    val effectiveStyle = rememberEffectiveNowPlayingSurfaceStyle()
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val intensity by AppSettings.liquidGlassIntensity.collectAsStateWithLifecycle()
    val v3Blur by AppSettings.opticalGlassV3Blur.collectAsStateWithLifecycle()
    val v3Depth by AppSettings.opticalGlassV3Depth.collectAsStateWithLifecycle()
    val frostIntensity by AppSettings.adaptiveDockBlurIntensity.collectAsStateWithLifecycle()
    val isLightSurface = MaterialTheme.colorScheme.surface.luminance() > 0.5f

    // OG ChordPlay: return null so Now Playing uses its authentic artwork-tinted
    // translucent pills, warm blended controls, and signature two-tone Play/Pause orb.
    if (effectiveStyle == SurfaceStyle.OG_CHORDPLAY) {
        return null
    }

    if (effectiveStyle == SurfaceStyle.SOLID) {
        // Let ChordPlayTransportDeck render the signature two-tone artwork radial orb
        // in crisp matte Solid styling instead of a flat white circle.
        if (isHeroControl) return null
        val solidFill = remember(accentColor, active) {
            resolveArtworkSolidFill(accentColor = accentColor, active = active)
        }
        return Modifier
            .shadow(3.dp, shape, clip = false)
            .clip(shape)
            .background(solidFill, shape)
    }

    if (effectiveStyle == SurfaceStyle.FROST) {
        val controlBackdrop = LocalPlayerControlBackdrop.current
        val clamped = frostIntensity.coerceIn(0f, 1f)
        val frostBase = remember(accentColor, isLightSurface, active, isHeroControl, isTopBar) {
            if (isTopBar) {
                lerpColor(Color.White, accentColor ?: Color.White, 0.32f)
            } else {
                val neutral = if (isLightSurface) Color(0xFFFAFAFA) else Color(0xFF2B2F3A)
                when {
                    isHeroControl && accentColor != null && accentColor != Color.Transparent ->
                        lerpColor(neutral, accentColor, 0.68f)
                    active && accentColor != null && accentColor != Color.Transparent ->
                        lerpColor(neutral, accentColor, 0.52f)
                    accentColor != null && accentColor != Color.Transparent ->
                        lerpColor(neutral, accentColor, 0.38f)
                    else -> neutral
                }
            }
        }
        val frostAlpha = if (isTopBar) {
            lerp(0.32f, 0.22f, clamped)
        } else if (isContainer) {
            lerp(0.76f, 0.56f, clamped)
        } else if (isHeroControl) {
            lerp(0.46f, 0.34f, clamped)
        } else {
            lerp(0.66f, 0.46f, clamped)
        }
        val frostSheen = remember(accentColor, isLightSurface, active, isHeroControl, isTopBar) {
            if (isTopBar) {
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.28f),
                        Color.Transparent,
                    ),
                )
            } else {
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = if (isLightSurface) 0.36f else 0.16f),
                        (accentColor ?: Color.White).copy(alpha = if (active || isHeroControl) 0.14f else 0.06f),
                        Color.Transparent,
                    ),
                )
            }
        }
        if (controlBackdrop != null && isGlassSupported() && !reduceDynamicBlur) {
            val density = LocalDensity.current
            val blurPx = with(density) { lerp(16f, 28f, clamped).dp.toPx() } * GLASS_RESOLUTION_SCALE
            val shapeProvider = remember(shape) { { shape } }
            val frostEffects = remember(blurPx) {
                val block: BackdropEffectScope.() -> Unit = {
                    colorControls(saturation = 1.05f)
                    blur(blurPx)
                }
                block
            }
            val frostTintColor = remember(frostBase, frostAlpha) { frostBase.copy(alpha = frostAlpha) }
            val onDrawSurface = remember(frostTintColor) {
                val block: DrawScope.() -> Unit = {
                    drawRect(color = frostTintColor, size = size)
                }
                block
            }
            return Modifier
                .drawBackdrop(
                    backdrop = controlBackdrop,
                    shape = shapeProvider,
                    effects = frostEffects,
                    highlight = null,
                    shadow = null,
                    onDrawSurface = onDrawSurface,
                    backdropScale = GLASS_RESOLUTION_SCALE,
                    frozen = {
                        GlassMotion.sheet.frozen() ||
                            GlassMotion.nav.frozen() ||
                            GlassMotion.scroll.frozen()
                    },
                )
                .background(frostSheen, shape)
        }
        return Modifier
            .clip(shape)
            .background(frostBase.copy(alpha = frostAlpha), shape)
            .background(frostSheen, shape)
    }

    if (effectiveStyle == SurfaceStyle.OPTICAL_GLASS_V3) {
        val controlBackdrop = LocalPlayerControlBackdrop.current
        val spec = remember(isContainer, isHeroControl, isTopBar, intensity, v3Blur, v3Depth) {
            if (isContainer) {
                OpticalGlassV3Spec.adaptivePlayerContainer(
                    intensity = intensity,
                    blurStrength = v3Blur,
                    depthStrength = v3Depth,
                )
            } else {
                OpticalGlassV3Spec.adaptivePlayerControl(
                    isHero = isHeroControl,
                    intensity = intensity,
                    blurStrength = v3Blur,
                    isTopBar = isTopBar,
                    depthStrength = v3Depth,
                )
            }
        }
        val activeTint = remember(active, isHeroControl, isContainer, accentColor) {
            if (!isContainer && (active || isHeroControl) && accentColor != null && accentColor != Color.Transparent) {
                accentColor.copy(alpha = if (isHeroControl) 0.34f else 0.28f)
            } else {
                Color.Transparent
            }
        }
        val useLiveShader = controlBackdrop != null && isRuntimeShaderSupported() && !reduceDynamicBlur
        return if (useLiveShader) {
            Modifier.opticalGlassV3(
                backdrop = controlBackdrop!!,
                shape = shape,
                spec = spec,
                activeTint = activeTint,
                castsShadow = true,
                useShader = true,
                frozen = {
                    GlassMotion.sheet.frozen() ||
                        GlassMotion.nav.frozen() ||
                        GlassMotion.scroll.frozen()
                },
            )
        } else {
            Modifier.opticalGlassV3(
                backdrop = LocalAppBackdrop.current,
                shape = shape,
                spec = spec,
                activeTint = activeTint,
                castsShadow = true,
                useShader = false,
            )
        }
    }

    // SurfaceStyle.LIQUID_GLASS — pure borderless optical refraction without light outline borders.
    val controlBackdrop = LocalPlayerControlBackdrop.current
    val diagonalSheenBrush = remember(accentColor, active, isHeroControl) {
        Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = if (isHeroControl || active) 0.30f else 0.22f),
                Color.Transparent,
                (accentColor ?: Color.White).copy(alpha = if (isHeroControl || active) 0.20f else 0.12f),
            ),
        )
    }
    val glassWash = remember(accentColor, intensity, active, isHeroControl, isContainer) {
        val whiteLift = if (isContainer) 0.14f else 0.15f
        when {
            isHeroControl && accentColor != null && accentColor != Color.Transparent ->
                lerpColor(Color.White, accentColor, 0.72f).copy(alpha = (0.34f + 0.14f * intensity).coerceIn(0.30f, 0.50f))
            active && accentColor != null && accentColor != Color.Transparent ->
                lerpColor(Color.White, accentColor, 0.62f).copy(alpha = (0.24f + 0.14f * intensity).coerceIn(0.22f, 0.42f))
            else -> {
                val tint = if (accentColor != null && accentColor != Color.Transparent) {
                    lerpColor(Color.White, accentColor, 0.28f)
                } else {
                    Color.White
                }
                tint.copy(alpha = (whiteLift + 0.08f * intensity).coerceIn(0.12f, 0.24f))
            }
        }
    }

    if (controlBackdrop != null && isGlassSupported() && !reduceDynamicBlur) {
        val density = LocalDensity.current
        // Maintain a crisp optical floor even when Glass Intensity is set low (e.g. 20%)
        val effectiveIntensity = 0.45f + 0.55f * intensity.coerceIn(0f, 1f)
        val blurPx = with(density) { (BLUR_RADIUS_DP * (0.28f + 0.35f * effectiveIntensity)).dp.toPx() } * GLASS_RESOLUTION_SCALE
        val lensHeightPx = with(density) { (LENS_HEIGHT * LENS_MAX_DP * effectiveIntensity).dp.toPx() } * GLASS_RESOLUTION_SCALE
        val lensAmountPx = with(density) { (LENS_AMOUNT * LENS_MAX_DP * effectiveIntensity).dp.toPx() } * GLASS_RESOLUTION_SCALE
        val effects = remember(blurPx, lensHeightPx, lensAmountPx) {
            val block: BackdropEffectScope.() -> Unit = {
                colorControls(saturation = 1.48f)
                blur(blurPx)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    lens(
                        refractionHeight = lensHeightPx,
                        refractionAmount = lensAmountPx,
                        depthEffect = true,
                        chromaticAberration = true,
                    )
                }
            }
            block
        }
        val onDrawSurface = remember(glassWash) {
            val block: DrawScope.() -> Unit = {
                drawRect(color = glassWash, size = size)
            }
            block
        }
        return Modifier
            .drawBackdrop(
                backdrop = controlBackdrop,
                shape = { shape },
                effects = effects,
                highlight = null,
                shadow = null,
                onDrawSurface = onDrawSurface,
                backdropScale = GLASS_RESOLUTION_SCALE,
                frozen = {
                    GlassMotion.sheet.frozen() ||
                        GlassMotion.nav.frozen() ||
                        GlassMotion.scroll.frozen()
                },
            )
            .background(diagonalSheenBrush, shape)
    }

    return Modifier
        .clip(shape)
        .background(glassWash, shape)
        .background(diagonalSheenBrush, shape)
}

/**
 * 4-style surface modifier for swappable Player cards (`PortraitLyricsCard`,
 * `PlayAlongCard`, `PortraitArtistCard`, `PortraitSongInfoCard`).
 * Safely samples the sibling [LocalPlayerControlBackdrop] so zero recursion occurs.
 */
@Composable
internal fun rememberPlayerCardSurfaceModifier(
    shape: CornerBasedShape,
    accentColor: Color? = null,
    freezeGeometry: () -> Boolean = { false },
): Modifier? {
    val effectiveStyle = rememberEffectiveNowPlayingSurfaceStyle()
    if (effectiveStyle == SurfaceStyle.OG_CHORDPLAY) return null
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val intensity by AppSettings.liquidGlassIntensity.collectAsStateWithLifecycle()
    val v3Blur by AppSettings.opticalGlassV3Blur.collectAsStateWithLifecycle()
    val v3Depth by AppSettings.opticalGlassV3Depth.collectAsStateWithLifecycle()
    val frostIntensity by AppSettings.adaptiveDockBlurIntensity.collectAsStateWithLifecycle()
    val controlBackdrop = LocalPlayerControlBackdrop.current
    val effectiveAccent = accentColor?.takeIf { it != Color.Transparent } ?: Color(0xFF4A6FA5)
    val tintedDarkBase = remember(effectiveAccent) {
        lerpColor(Color(0xFF14161E), effectiveAccent, 0.16f)
    }

    if (effectiveStyle == SurfaceStyle.SOLID) {
        val solidFill = remember(effectiveAccent) {
            resolveArtworkSolidFill(accentColor = effectiveAccent, active = false)
        }
        return Modifier
            .shadow(3.dp, shape, clip = false)
            .clip(shape)
            .background(solidFill, shape)
    }

    if (effectiveStyle == SurfaceStyle.OPTICAL_GLASS_V3) {
        val spec = remember(intensity, v3Blur, v3Depth) {
            OpticalGlassV3Spec.adaptivePlayerCard(
                intensity = intensity,
                blurStrength = v3Blur,
                depthStrength = v3Depth,
            )
        }
        val useLiveShader = controlBackdrop != null && isRuntimeShaderSupported() && !reduceDynamicBlur
        return if (useLiveShader) {
            Modifier.opticalGlassV3(
                backdrop = controlBackdrop,
                shape = shape,
                spec = spec,
                activeTint = effectiveAccent.copy(alpha = 0.14f),
                adaptiveScrimColor = tintedDarkBase.copy(alpha = 0.28f),
                castsShadow = true,
                useShader = true,
                frozen = {
                    GlassMotion.sheet.frozen() ||
                        GlassMotion.nav.frozen() ||
                        GlassMotion.scroll.frozen()
                },
                freezeGeometry = freezeGeometry,
            )
        } else {
            Modifier.opticalGlassV3(
                backdrop = LocalAppBackdrop.current,
                shape = shape,
                spec = spec,
                activeTint = effectiveAccent.copy(alpha = 0.14f),
                adaptiveScrimColor = tintedDarkBase.copy(alpha = 0.34f),
                castsShadow = true,
                useShader = false,
            )
        }
    }

    if (effectiveStyle == SurfaceStyle.FROST) {
        val clamped = frostIntensity.coerceIn(0f, 1f)
        val frostAlpha = lerp(0.56f, 0.42f, clamped)
        val frostSheen = remember(effectiveAccent) {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.12f),
                    effectiveAccent.copy(alpha = 0.06f),
                    Color.Transparent,
                ),
            )
        }
        val rimBrush = remember {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.22f),
                    Color.White.copy(alpha = 0.08f),
                ),
            )
        }
        if (controlBackdrop != null && isGlassSupported() && !reduceDynamicBlur) {
            val density = LocalDensity.current
            val blurPx = with(density) { lerp(2f, 36f, clamped).dp.toPx() } * GLASS_RESOLUTION_SCALE
            val shapeProvider = remember(shape) { { shape } }
            val frostEffects = remember(blurPx) {
                val block: BackdropEffectScope.() -> Unit = {
                    colorControls(saturation = 1.05f)
                    blur(blurPx)
                }
                block
            }
            val tintColor = remember(tintedDarkBase, frostAlpha) { tintedDarkBase.copy(alpha = frostAlpha) }
            val onDrawSurface = remember(tintColor) {
                val block: DrawScope.() -> Unit = {
                    drawRect(color = tintColor, size = size)
                }
                block
            }
            return Modifier
                .drawBackdrop(
                    backdrop = controlBackdrop,
                    shape = shapeProvider,
                    effects = frostEffects,
                    highlight = null,
                    shadow = null,
                    onDrawSurface = onDrawSurface,
                    backdropScale = GLASS_RESOLUTION_SCALE,
                    frozen = {
                        GlassMotion.sheet.frozen() ||
                            GlassMotion.nav.frozen() ||
                            GlassMotion.scroll.frozen()
                    },
                    freezeGeometry = freezeGeometry,
                )
                .background(frostSheen, shape)
                .border(0.85.dp, rimBrush, shape)
        }
        return Modifier
            .clip(shape)
            .background(tintedDarkBase.copy(alpha = frostAlpha), shape)
            .background(frostSheen, shape)
            .border(0.85.dp, rimBrush, shape)
    }

    // SurfaceStyle.LIQUID_GLASS
    val liquidRimBrush = remember(effectiveAccent) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.78f),
                effectiveAccent.copy(alpha = 0.34f),
                Color.White.copy(alpha = 0.56f),
            ),
        )
    }
    val diagonalSheen = remember(effectiveAccent) {
        Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.24f),
                Color.Transparent,
                effectiveAccent.copy(alpha = 0.14f),
            ),
        )
    }
    val glassWash = remember(tintedDarkBase, intensity) {
        tintedDarkBase.copy(alpha = (0.20f + 0.08f * intensity).coerceIn(0.18f, 0.30f))
    }
    if (controlBackdrop != null && isGlassSupported() && !reduceDynamicBlur) {
        val density = LocalDensity.current
        val effectiveIntensity = 0.45f + 0.55f * intensity.coerceIn(0f, 1f)
        val blurPx = with(density) { (BLUR_RADIUS_DP * (0.65f + 0.35f * effectiveIntensity)).dp.toPx() } * GLASS_RESOLUTION_SCALE
        val lensHeightPx = with(density) { (14f * effectiveIntensity).dp.toPx() } * GLASS_RESOLUTION_SCALE
        val lensAmountPx = with(density) { (16f * effectiveIntensity).dp.toPx() } * GLASS_RESOLUTION_SCALE
        val shapeProvider = remember(shape) { { shape } }
        val effects = remember(blurPx, lensHeightPx, lensAmountPx) {
            val block: BackdropEffectScope.() -> Unit = {
                colorControls(saturation = 1.44f)
                blur(blurPx)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    lens(
                        refractionHeight = lensHeightPx,
                        refractionAmount = lensAmountPx,
                        depthEffect = true,
                        chromaticAberration = true,
                    )
                }
            }
            block
        }
        val onDrawSurface = remember(glassWash) {
            val block: DrawScope.() -> Unit = {
                drawRect(color = glassWash, size = size)
            }
            block
        }
        return Modifier
            .drawBackdrop(
                backdrop = controlBackdrop,
                shape = shapeProvider,
                effects = effects,
                highlight = null,
                shadow = null,
                onDrawSurface = onDrawSurface,
                backdropScale = GLASS_RESOLUTION_SCALE,
                frozen = {
                    GlassMotion.sheet.frozen() ||
                        GlassMotion.nav.frozen() ||
                        GlassMotion.scroll.frozen()
                },
                freezeGeometry = freezeGeometry,
            )
            .background(diagonalSheen, shape)
            .border(1.2.dp, liquidRimBrush, shape)
    }
    return Modifier
        .clip(shape)
        .background(glassWash, shape)
        .background(diagonalSheen, shape)
        .border(1.2.dp, liquidRimBrush, shape)
}

/**
 * Non-recursive 4-style surface modifier for inline chrome inside Home, Library,
 * Explore, and Search (`MoodFilterChips`, `Your Space` capsule, `PillSegmentedControl`,
 * filter/action pills).
 *
 * Intentionally does NOT call `drawBackdrop(LocalAppBackdrop.current)` because
 * `MainActivity` wraps page bodies inside `Modifier.layerBackdrop(effectiveAppBackdrop)`.
 */
@Composable
internal fun rememberAppChromeSurfaceModifier(
    shape: CornerBasedShape,
    accentColor: Color? = null,
    active: Boolean = false,
    isContainer: Boolean = false,
): Modifier? {
    val effectiveStyle = rememberEffectiveSurfaceStyle()
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val intensity by AppSettings.liquidGlassIntensity.collectAsStateWithLifecycle()
    val v3Blur by AppSettings.opticalGlassV3Blur.collectAsStateWithLifecycle()
    val v3Depth by AppSettings.opticalGlassV3Depth.collectAsStateWithLifecycle()
    val pageBgBackdrop = LocalPageBackgroundBackdrop.current
    val isLightSurface = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    val hasAccent = active && accentColor != null && accentColor != Color.Transparent

    return when (effectiveStyle) {
        SurfaceStyle.OG_CHORDPLAY -> null

        SurfaceStyle.SOLID -> {
            val fill = if (hasAccent) {
                accentColor.copy(alpha = 0.98f)
            } else {
                MaterialTheme.colorScheme.surfaceColorAtElevation(if (isContainer) 3.dp else 4.dp)
                    .copy(alpha = 0.98f)
            }
            val borderColor = when {
                hasAccent -> if (accentColor.luminance() > 0.48f) {
                    Color.Black.copy(alpha = 0.16f)
                } else {
                    Color.White.copy(alpha = 0.20f)
                }
                isLightSurface -> Color.Black.copy(alpha = 0.12f)
                else -> Color.White.copy(alpha = 0.14f)
            }
            Modifier
                .shadow(if (isContainer) 2.dp else 3.dp, shape, clip = false)
                .clip(shape)
                .background(fill, shape)
                .border(1.dp, borderColor, shape)
        }

        SurfaceStyle.OPTICAL_GLASS_V3 -> {
            val spec = remember(isLightSurface, isContainer, intensity, v3Blur, v3Depth) {
                OpticalGlassV3Spec.adaptiveInlineChrome(
                    isLightSurface = isLightSurface,
                    isContainer = isContainer,
                    intensity = intensity,
                    blurStrength = v3Blur,
                    depthStrength = v3Depth,
                )
            }
            val activeTint = if (hasAccent) accentColor.copy(alpha = 0.72f) else Color.Transparent
            val scrim = when {
                hasAccent -> Color.Transparent
                isLightSurface -> Color.White.copy(alpha = 0.22f)
                else -> Color.White.copy(alpha = 0.04f)
            }
            if (pageBgBackdrop != null && isRuntimeShaderSupported() && !reduceDynamicBlur) {
                Modifier.opticalGlassV3(
                    backdrop = pageBgBackdrop,
                    shape = shape,
                    spec = spec,
                    activeTint = activeTint,
                    adaptiveScrimColor = scrim,
                    castsShadow = true,
                    useShader = true,
                    frozen = {
                        GlassMotion.sheet.frozen() ||
                            GlassMotion.nav.frozen() ||
                            GlassMotion.scroll.frozen()
                    },
                )
            } else {
                Modifier.opticalGlassV3(
                    backdrop = LocalAppBackdrop.current,
                    shape = shape,
                    spec = spec,
                    activeTint = activeTint,
                    adaptiveScrimColor = scrim,
                    castsShadow = true,
                    useShader = false,
                )
            }
        }

        SurfaceStyle.FROST -> {
            val fill = when {
                hasAccent -> accentColor.copy(alpha = 0.86f)
                isLightSurface -> Color(0xFFF3F4F7).copy(alpha = 0.78f)
                else -> Color(0xFF282C36).copy(alpha = 0.62f)
            }
            val sheen = Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = if (isLightSurface) 0.32f else 0.10f),
                    Color.Transparent,
                ),
            )
            Modifier
                .clip(shape)
                .background(fill, shape)
                .background(sheen, shape)
        }

        SurfaceStyle.LIQUID_GLASS -> {
            val fill = when {
                hasAccent -> Brush.horizontalGradient(
                    listOf(
                        lerpColor(accentColor, Color.White, 0.14f).copy(alpha = 0.92f),
                        accentColor.copy(alpha = 0.86f),
                    ),
                )
                isLightSurface -> Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.80f),
                        Color(0xFFE9EEF5).copy(alpha = 0.62f),
                    ),
                )
                else -> Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.22f),
                        Color.White.copy(alpha = 0.10f),
                    ),
                )
            }
            val diagonalSheen = Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = if (hasAccent) 0.28f else if (isLightSurface) 0.38f else 0.22f),
                    Color.Transparent,
                    (accentColor ?: Color.White).copy(alpha = if (hasAccent) 0.16f else 0.08f),
                ),
            )
            Modifier
                .shadow(
                    elevation = if (hasAccent) 8.dp else 4.dp,
                    shape = shape,
                    clip = false,
                    spotColor = (accentColor ?: Color.Black).copy(alpha = if (hasAccent) 0.45f else 0.25f),
                )
                .clip(shape)
                .background(fill, shape)
                .background(diagonalSheen, shape)
        }
    }
}
