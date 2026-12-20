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

import android.provider.Settings
import androidx.activity.compose.BackHandler
import com.music.bitchord.ui.player.additiveChrome
import com.music.bitchord.ui.utils.containSheetGestures
import com.music.bitchord.ui.components.backdrop.Backdrop
import com.music.bitchord.ui.components.backdrop.BackdropEffectScope
import com.music.bitchord.ui.components.backdrop.drawBackdrop
import com.music.bitchord.ui.components.backdrop.effects.blur
import com.music.bitchord.ui.components.backdrop.effects.colorControls
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.zIndex
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.Haptics
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.theme.ArtworkPalette
import com.music.bitchord.ui.theme.rememberArtworkPalette
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.SurfaceStyle
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

/**
 * The colours of an iOS-style menu panel: a charcoal or frost slab with its
 * own label greys, rather than the theme's surface roles — the panel floats
 * over artwork as often as over a page, and the theme's containers were tuned
 * for neither.
 */
@Immutable
data class IosMenuColors(
    val dark: Boolean,
    val fill: Color,
    val rim: Color,
    val label: Color,
    val secondaryLabel: Color,
    val separator: Color,
    /** The rounded fill under the row a finger is on. */
    val pressed: Color,
)

private val DarkMenu = IosMenuColors(
    dark = true,
    fill = Color(0xFF1C1C1E),
    rim = Color.White.copy(alpha = 0.10f),
    // Below full strength for [additiveChrome], which both panels draw their
    // rows through here: solid white would stay solid white under it.
    label = Color.White.copy(alpha = 0.75f),
    secondaryLabel = Color.White.copy(alpha = 0.60f),
    separator = Color.White.copy(alpha = 0.10f),
    pressed = Color.White.copy(alpha = 0.10f),
)

/** [DarkMenu] with "Disable blend effects" on: the rows laid over the frost at full strength again. */
private val PlainDarkMenu = DarkMenu.copy(
    label = Color.White,
    secondaryLabel = Color.White.copy(alpha = 0.70f),
)

private val LightMenu = IosMenuColors(
    dark = false,
    fill = Color(0xFFF6F6F7),
    rim = Color.Black.copy(alpha = 0.06f),
    label = Color(0xFF1A1A1A),
    secondaryLabel = Color(0xFF1A1A1A).copy(alpha = 0.55f),
    separator = Color.Black.copy(alpha = 0.09f),
    pressed = Color.Black.copy(alpha = 0.07f),
)

/** The panel colours for the theme in force. */
@Composable
fun iosMenuColors(): IosMenuColors {
    val plain = false
    return when {
        MaterialTheme.colorScheme.background.luminance() >= 0.5f -> LightMenu
        plain -> PlainDarkMenu
        else -> DarkMenu
    }
}

/** The panel's silhouette: a large, continuously curved corner. */
val IosMenuShape: Shape = RoundedCornerShape(30.dp).continuous()

/** [IosMenuShape]'s plain rounded-rect twin, for a shadow drawn while it scales. */
private val IosMenuShadowShape: Shape = RoundedCornerShape(30.dp)

/** Wide enough for "Remove from listening history" on one line or two. */
val IosMenuWidth = 256.dp

/**
 * Shadow, slab and rim — the menu's material, without its contents.
 *
 * [translucent] lets what is behind show through the slab, as iOS menus do.
 * Something behind has to be blurred for that to read as frost rather than as
 * a page seen through tinted glass, so it is only translucent when it can blur
 * what is under it, under the slab only and for as long as the panel is up:
 * [backdrop] — the player recorded live, blurred with the page's hue drawn up —
 * or else [hazeState], the page's own haze, which every page is a source of.
 *
 * "Reduce dynamic blur" turns the frost off and the slab opaque: an unblurred
 * page seen through it is exactly what the frost was there to prevent.
 */
@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun Modifier.iosMenuPanel(
    colors: IosMenuColors = iosMenuColors(),
    translucent: Boolean = false,
    backdrop: Backdrop? = null,
    hazeState: HazeState? = null,
    palette: ArtworkPalette? = null,
    isLiquidGlass: Boolean = false,
    /** Paints the slab in this instead, as the held-item menu does to match its item's plate. */
    fillOverride: Color? = null,
    rimOverride: Color? = null,
    /** False where the caller casts [iosMenuShadow] itself, apart from the panel. */
    castsShadow: Boolean = true,
    /** Reuse the last blurred backdrop recording while the panel slides in or out. */
    freezeGeometry: () -> Boolean = NeverFreeze,
    frozen: () -> Boolean = LocalAppBackdropFrozen.current,
): Modifier {
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val effectiveStyle = rememberEffectiveSurfaceStyle()
    val shadowed = if (castsShadow) iosMenuShadow() else this

    // 1. Explicit fill/rim override (e.g. from HeldContextMenu)
    if (fillOverride != null) {
        return shadowed
            .clip(IosMenuShape)
            .background(fillOverride)
            .border(0.5.dp, rimOverride ?: colors.rim, IosMenuShape)
    }

    // 2. Liquid Glass Mode (Refractive AGSL lens UI matching other Liquid elements)
    if (effectiveStyle == SurfaceStyle.LIQUID_GLASS && isLiquidGlass && isGlassSupported()) {
        val liquidPanel = shadowed.liquidGlass(
            shape = IosMenuShape as CornerBasedShape,
            backdrop = backdrop,
            freezeGeometry = freezeGeometry,
        )
        return if (palette != null && palette.accent != Color.Unspecified) {
            val liquidTint = remember(palette) {
                Brush.verticalGradient(
                    listOf(
                        palette.accent.copy(alpha = 0.08f),
                        palette.background.copy(alpha = 0.16f),
                    ),
                )
            }
            liquidPanel.background(liquidTint, shape = IosMenuShape)
        } else {
            liquidPanel
        }
    }

    // 3. Solid Mode or Reduce Dynamic Blur: crisp matte high-contrast fill with hairline rim
    val isSolid = effectiveStyle == SurfaceStyle.SOLID || reduceDynamicBlur
    val blurs = translucent && !isSolid
    val backdropFrost = blurs && backdrop != null && isGlassSupported()
    val hazeFrost = blurs && !backdropFrost && hazeState != null
    val frostIntensity by AppSettings.adaptiveDockBlurIntensity.collectAsStateWithLifecycle()
    val clampedFrost = frostIntensity.coerceIn(0f, 1f)
    val rimBrush = rememberFrostSpecularRimBrush(isLightSurface = !colors.dark)

    val gradientBrush = remember(palette, colors.dark, isSolid, clampedFrost) {
        if (palette != null && palette.accent != Color.Unspecified) {
            val boost = if (isSolid) 0.12f else 0f
            if (colors.dark) {
                Brush.verticalGradient(
                    listOf(
                        palette.wash.copy(alpha = (0.24f + boost).coerceAtMost(0.60f)),
                        palette.elevated.copy(alpha = (0.32f + boost).coerceAtMost(0.68f)),
                        palette.background.copy(alpha = (0.38f + boost).coerceAtMost(0.76f)),
                    ),
                )
            } else {
                Brush.verticalGradient(
                    listOf(
                        palette.wash.copy(alpha = (0.20f + boost).coerceAtMost(0.56f)),
                        palette.elevated.copy(alpha = (0.28f + boost).coerceAtMost(0.64f)),
                        palette.background.copy(alpha = (0.36f + boost).coerceAtMost(0.72f)),
                    ),
                )
            }
        } else if (isSolid) {
            val solidColor = colors.fill.copy(alpha = 0.98f)
            Brush.verticalGradient(listOf(solidColor, solidColor))
        } else {
            val top = if (colors.dark) {
                Color.White.copy(alpha = lerp(0.10f, 0.16f, clampedFrost))
            } else {
                Color.White.copy(alpha = lerp(0.64f, 0.42f, clampedFrost))
            }
            val bottom = colors.fill.copy(alpha = if (colors.dark) lerp(0.62f, 0.40f, clampedFrost) else lerp(0.54f, 0.36f, clampedFrost))
            Brush.verticalGradient(listOf(top, bottom))
        }
    }

    val baseFill = palette?.background ?: colors.fill
    val surface = when {
        hazeFrost && clampedFrost > 0.01f -> {
            val frostAlpha = if (colors.dark) lerp(0.76f, 0.44f, clampedFrost) else lerp(0.80f, 0.56f, clampedFrost)
            val style = rememberMenuFrost(baseFill, alpha = frostAlpha)
            shadowed.clip(IosMenuShape).optimizedHazeEffect(state = hazeState, style = style)
        }
        backdropFrost -> {
            val frostAlpha = if (colors.dark) lerp(0.58f, 0.30f, clampedFrost) else lerp(0.68f, 0.42f, clampedFrost)
            val frostFill = remember(baseFill, frostAlpha) { baseFill.copy(alpha = frostAlpha) }
            val onDrawSurface = remember(frostFill) {
                val block: DrawScope.() -> Unit = { drawRect(frostFill) }
                block
            }
            shadowed.menuBackdropFrost(
                backdrop = backdrop,
                shape = IosMenuShape,
                fill = frostFill,
                frozen = frozen,
                freezeGeometry = freezeGeometry,
                shapeProvider = DefaultIosMenuShapeProvider,
                effects = DefaultMenuBackdropEffects,
                onDrawSurface = onDrawSurface,
            )
        }
        else -> {
            val opaqueBase = if (colors.dark) {
                baseFill.copy(alpha = 0.97f)
            } else {
                colors.fill.copy(alpha = 0.98f)
            }
            shadowed
                .clip(IosMenuShape)
                .background(opaqueBase, shape = IosMenuShape)
        }
    }

    return surface
        .clip(IosMenuShape)
        .background(brush = gradientBrush, shape = IosMenuShape)
        .then(
            when {
                rimOverride != null -> Modifier.border(0.5.dp, rimOverride, IosMenuShape)
                !isSolid && translucent -> Modifier.border(1.dp, rimBrush, IosMenuShape)
                else -> Modifier.border(0.5.dp, colors.rim, IosMenuShape)
            },
        )
}

/** The shadow the menu panel casts, using a rounded rect so the GPU draws it without CPU path masks. */
fun Modifier.iosMenuShadow(shape: Shape = IosMenuShadowShape): Modifier = shadow(
    elevation = 24.dp,
    shape = shape,
    ambientColor = Color.Black.copy(alpha = 0.30f),
    spotColor = Color.Black.copy(alpha = 0.30f),
)

/**
 * The menu panel's frost drawn from a recorded [backdrop], in [shape] under
 * [fill] — the panel's own, and the player's drawers' and popups', so the two
 * are one material (see [com.music.bitchord.ui.player.PlayerFrost]).
 */
fun Modifier.menuBackdropFrost(
    backdrop: Backdrop,
    shape: Shape,
    fill: Color,
    frozen: () -> Boolean = NeverFreeze,
    freezeGeometry: () -> Boolean = NeverFreeze,
    shapeProvider: (() -> Shape)? = null,
    effects: (BackdropEffectScope.() -> Unit)? = null,
    onDrawSurface: (DrawScope.() -> Unit)? = null,
): Modifier = drawBackdrop(
    backdrop = backdrop,
    shape = shapeProvider ?: { shape },
    effects = effects ?: DefaultMenuBackdropEffects,
    highlight = null,
    shadow = null,
    onDrawSurface = onDrawSurface ?: { drawRect(fill) },
    // Sampled small: the blur hides the upscale, and the effect then runs over
    // a fraction of the pixels.
    backdropScale = MENU_BACKDROP_SCALE,
    frozen = frozen,
    freezeGeometry = freezeGeometry,
)

private val NeverFreeze: () -> Boolean = { false }
private val DefaultIosMenuShapeProvider: () -> Shape = { IosMenuShape }
private val DefaultMenuBackdropEffects: BackdropEffectScope.() -> Unit = {
    // iOS menus carry the page's hue through more strongly than the page
    // has it.
    colorControls(saturation = 1.8f)
    blur(MENU_BLUR.toPx() * MENU_BACKDROP_SCALE)
}

private val MENU_BLUR = 24.dp
private const val MENU_BACKDROP_SCALE = 0.25f

/** The longest a menu waits for its frost's still before growing without it. */
private const val STILL_WAIT_MS = 150L

private class RegisteredMenuItem(
    var coords: LayoutCoordinates,
    var cornerRadiusPx: Float,
    var enabled: Boolean,
    var onClick: () -> Unit,
)

/**
 * Tracks finger drags across menu items ([IosMenuRow] / [IosMenuQuickAction]) and animates a
 * sliding frosted highlight pill from item to item with tick haptics.
 */
@Stable
internal class IosMenuDragHoverState(
    private val scope: CoroutineScope,
    private val haptics: Haptics,
) {
    internal var reduceMotion: Boolean = false
    internal var containerCoords: LayoutCoordinates? = null

    private val items = linkedMapOf<Any, RegisteredMenuItem>()

    internal var isHoverDragging by mutableStateOf(false)
        private set
    internal var suppressRowClick by mutableStateOf(false)
        private set
    private var hoveredId: Any? = null
    private var downLocal = Offset.Zero
    private var downId: Any? = null
    private var hasSnappedInitialPill = false
    private var rectJob: Job? = null
    private var alphaJob: Job? = null

    internal val pillAlpha = Animatable(0f)
    internal val pillLeft = Animatable(0f)
    internal val pillTop = Animatable(0f)
    internal val pillWidth = Animatable(0f)
    internal val pillHeight = Animatable(0f)
    internal var pillCornerPx by mutableFloatStateOf(0f)
        private set

    internal fun register(
        key: Any,
        coords: LayoutCoordinates,
        cornerRadiusPx: Float,
        enabled: Boolean,
        onClick: () -> Unit,
    ) {
        val existing = items[key]
        if (existing != null) {
            existing.coords = coords
            existing.cornerRadiusPx = cornerRadiusPx
            existing.enabled = enabled
            existing.onClick = onClick
        } else {
            items[key] = RegisteredMenuItem(coords, cornerRadiusPx, enabled, onClick)
        }
    }

    internal fun unregister(key: Any) {
        items.remove(key)
        if (hoveredId == key) hoveredId = null
        if (downId == key) downId = null
    }

    private fun localBoundsOf(item: RegisteredMenuItem): Rect? {
        val root = containerCoords?.takeIf { it.isAttached } ?: return null
        val target = item.coords.takeIf { it.isAttached } ?: return null
        return runCatching { root.localBoundingBoxOf(target, clipBounds = false) }.getOrNull()
    }

    private fun hitTest(localPos: Offset): Pair<Any, Rect>? {
        for ((key, item) in items) {
            if (!item.enabled) continue
            val rect = localBoundsOf(item) ?: continue
            if (rect.contains(localPos)) return key to rect
        }
        return null
    }

    internal fun begin(localPos: Offset) {
        downLocal = localPos
        downId = hitTest(localPos)?.first
        isHoverDragging = false
        suppressRowClick = false
        hoveredId = null
        hasSnappedInitialPill = false
    }

    internal fun move(localPos: Offset, touchSlopPx: Float) {
        val hit = hitTest(localPos)
        if (!isHoverDragging) {
            val movedEnough = (localPos - downLocal).getDistance() > touchSlopPx
            val crossedItem = hit != null && hit.first != downId
            if (!movedEnough && !crossedItem) return
            isHoverDragging = true
        }
        if (hit == null) {
            if (hoveredId != null) {
                hoveredId = null
                alphaJob?.cancel()
                alphaJob = scope.launch {
                    pillAlpha.animateTo(0f, tween(durationMillis = if (reduceMotion) 60 else 110))
                }
            }
            return
        }
        val (hitKey, rect) = hit
        if (hitKey != hoveredId) {
            val hadPrevious = hoveredId != null
            hoveredId = hitKey
            if (hadPrevious || hitKey != downId) {
                haptics.play(Haptic.Tick)
            }
            val item = items[hitKey] ?: return
            pillCornerPx = item.cornerRadiusPx
            rectJob?.cancel()
            if (!hasSnappedInitialPill || reduceMotion) {
                hasSnappedInitialPill = true
                rectJob = scope.launch {
                    pillLeft.snapTo(rect.left)
                    pillTop.snapTo(rect.top)
                    pillWidth.snapTo(rect.width)
                    pillHeight.snapTo(rect.height)
                }
            } else {
                val spec = spring<Float>(dampingRatio = 0.72f, stiffness = 620f)
                rectJob = scope.launch {
                    launch { pillLeft.animateTo(rect.left, spec) }
                    launch { pillTop.animateTo(rect.top, spec) }
                    launch { pillWidth.animateTo(rect.width, spec) }
                    launch { pillHeight.animateTo(rect.height, spec) }
                }
            }
            alphaJob?.cancel()
            alphaJob = scope.launch {
                pillAlpha.animateTo(1f, tween(durationMillis = if (reduceMotion) 40 else 80))
            }
        }
    }

    internal fun finish(localPos: Offset): Boolean {
        if (!isHoverDragging) {
            cancel()
            return false
        }
        val hitKey = hitTest(localPos)?.first ?: hoveredId
        val target = hitKey?.let { items[it] }?.takeIf { it.enabled }
        suppressRowClick = true
        isHoverDragging = false
        hoveredId = null
        downId = null
        hasSnappedInitialPill = false
        alphaJob?.cancel()
        alphaJob = scope.launch {
            pillAlpha.animateTo(0f, tween(durationMillis = if (reduceMotion) 40 else 100))
        }
        target?.onClick?.invoke()
        return true
    }

    internal fun cancel() {
        isHoverDragging = false
        hoveredId = null
        downId = null
        hasSnappedInitialPill = false
        if (pillAlpha.value > 0f) {
            alphaJob?.cancel()
            alphaJob = scope.launch {
                pillAlpha.animateTo(0f, tween(durationMillis = 80))
            }
        }
    }
}

internal val LocalIosMenuDragHover = compositionLocalOf<IosMenuDragHoverState?> { null }

@Composable
internal fun rememberIosMenuDragHover(reduceMotion: Boolean): IosMenuDragHoverState {
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val state = remember(scope, haptics) { IosMenuDragHoverState(scope, haptics) }
    state.reduceMotion = reduceMotion
    return state
}

@Composable
internal fun Modifier.iosMenuDragHoverContainer(
    state: IosMenuDragHoverState,
    colors: IosMenuColors = iosMenuColors(),
): Modifier {
    val fill = colors.pressed.copy(alpha = (colors.pressed.alpha * 1.4f).coerceAtMost(0.22f))
    val rim = Color.White.copy(alpha = if (colors.dark) 0.14f else 0.10f)
    return this
        .onGloballyPositioned { state.containerCoords = it }
        .drawBehind {
            val a = state.pillAlpha.value
            val w = state.pillWidth.value
            val h = state.pillHeight.value
            if (a > 0.005f && w > 0f && h > 0f) {
                val topLeft = Offset(state.pillLeft.value, state.pillTop.value)
                val size = Size(w, h)
                val radius = CornerRadius(state.pillCornerPx, state.pillCornerPx)
                drawRoundRect(
                    color = fill.copy(alpha = fill.alpha * a),
                    topLeft = topLeft,
                    size = size,
                    cornerRadius = radius,
                )
                drawRoundRect(
                    color = rim.copy(alpha = rim.alpha * a),
                    topLeft = topLeft,
                    size = size,
                    cornerRadius = radius,
                    style = Stroke(width = 0.75.dp.toPx()),
                )
            }
        }
        .pointerInput(state) {
            val slopPx = 6.dp.toPx()
            awaitEachGesture {
                val first = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                state.begin(first.position)
                while (true) {
                    val initialEvent = awaitPointerEvent(PointerEventPass.Initial)
                    val initialChange = initialEvent.changes.firstOrNull { it.id == first.id } ?: break
                    if (initialChange.changedToUpIgnoreConsumed() || !initialChange.pressed) {
                        if (state.finish(initialChange.position)) {
                            initialChange.consume()
                        }
                        break
                    }
                    val finalEvent = awaitPointerEvent(PointerEventPass.Final)
                    val finalChange = finalEvent.changes.firstOrNull { it.id == first.id } ?: break
                    if (finalChange.changedToUpIgnoreConsumed() || !finalChange.pressed) {
                        state.finish(finalChange.position)
                        break
                    }
                    if (finalChange.isConsumed) {
                        state.cancel()
                    } else {
                        state.move(finalChange.position, slopPx)
                    }
                }
            }
        }
}

/** The break between groups: a hairline inset from the panel's edges, with air either side. */
@Composable
fun IosMenuSeparator(colors: IosMenuColors = iosMenuColors()) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(17.dp)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(colors.separator),
        )
    }
}

/** The tiles across the top of a menu: the actions reached for most, side by side. */
@Composable
fun IosMenuQuickActions(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(66.dp)
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        content = content,
    )
}

/** One tile of [IosMenuQuickActions]: the glyph over a short label. */
@Composable
fun RowScope.IosMenuQuickAction(
    icon: ImageVector,
    label: String,
    tint: Color? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = iosMenuColors()
    val dragHover = LocalIosMenuDragHover.current
    val itemKey = remember { Any() }
    val currentOnClick by rememberUpdatedState(onClick)
    val currentEnabled by rememberUpdatedState(enabled)
    val cornerPx = with(LocalDensity.current) { 16.dp.toPx() }
    DisposableEffect(dragHover) {
        onDispose { dragHover?.unregister(itemKey) }
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val showPressed = pressed && dragHover?.isHoverDragging != true
    val color = if (enabled) colors.label else colors.secondaryLabel
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .onGloballyPositioned {
                dragHover?.register(itemKey, it, cornerPx, currentEnabled) { currentOnClick() }
            }
            .clip(RoundedCornerShape(16.dp))
            .background(if (showPressed) colors.pressed else Color.White.copy(alpha = if (colors.dark) 0.08f else 0.12f))
            .border(
                0.5.dp,
                Color.White.copy(alpha = if (colors.dark) 0.09f else 0.06f),
                RoundedCornerShape(16.dp),
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = {
                    if (dragHover?.suppressRowClick != true) onClick()
                },
            )
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint ?: color,
            modifier = Modifier.size(23.dp),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            color = color,
            fontSize = 12.sp,
            lineHeight = 15.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * One line of an iOS-style menu: the glyph leading in a fixed column, so the
 * labels line up whether a row has one or not, then the label with an
 * optional dimmer line under it, and an optional value at the far end.
 *
 * Pressing paints a rounded fill under the row rather than a ripple, the way
 * the panel's own platform does it.
 */
@Composable
fun IosMenuRow(
    label: String,
    icon: ImageVector?,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    description: String? = null,
    value: String? = null,
    iconTint: Color? = null,
    labelColor: Color? = null,
    valueColor: Color? = null,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = iosMenuColors()
    val dragHover = LocalIosMenuDragHover.current
    val itemKey = remember { Any() }
    val currentOnClick by rememberUpdatedState(onClick)
    val currentEnabled by rememberUpdatedState(enabled && onClick != null)
    val cornerPx = with(LocalDensity.current) { 14.dp.toPx() }
    DisposableEffect(dragHover) {
        onDispose { dragHover?.unregister(itemKey) }
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val showPressed = pressed && dragHover?.isHoverDragging != true
    val alpha = if (enabled) 1f else 0.4f
    val foreground = labelColor ?: colors.label
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .onGloballyPositioned {
                dragHover?.register(itemKey, it, cornerPx, currentEnabled) { currentOnClick?.invoke() }
            }
            .clip(RoundedCornerShape(14.dp))
            .background(if (showPressed) colors.pressed else Color.Transparent)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = null,
                        enabled = enabled,
                        onClick = {
                            if (dragHover?.suppressRowClick != true) onClick()
                        },
                    )
                } else {
                    Modifier
                },
            )
            .heightIn(min = 44.dp)
            .padding(start = 12.dp, end = 14.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = (iconTint ?: foreground).let { it.copy(alpha = it.alpha * alpha) },
                    modifier = Modifier.size(21.dp),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = label,
                color = foreground.copy(alpha = foreground.alpha * alpha),
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 17.sp,
                    lineHeight = 21.sp,
                    letterSpacing = (-0.3).sp,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (description != null) {
                Text(
                    text = description,
                    color = colors.secondaryLabel.copy(alpha = colors.secondaryLabel.alpha * alpha),
                    fontSize = 14.sp,
                    lineHeight = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (value != null) {
            Spacer(Modifier.width(10.dp))
            Text(
                text = value,
                color = (valueColor ?: colors.secondaryLabel).let { it.copy(alpha = it.alpha * alpha) },
                fontSize = 15.sp,
                maxLines = 1,
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

/**
 * A menu hung off a button rather than lifted out of a list — every ⋮ and ⋯ in
 * the app opens its menu this way. The iOS panel lines its trailing edge up
 * with [anchor]'s and grows out of the corner nearest the button: for one in
 * the lower half of the screen, as the player's ⋯ is, it settles at the bottom
 * and grows from its bottom corner; for one higher up, a row's ⋮ near the top
 * of a list, it hangs down from the button's top and grows from its top
 * corner. With no anchor it takes the bottom end.
 *
 * Drawn in place, over whatever it is composed on top of — the player puts it
 * inside its own sheet, so [backdrop], the player recorded live, can be
 * blurred under the panel; over a page, [hazeState] is the page's haze and
 * does the same (see [iosMenuPanel]). Both of the app's accessibility
 * switches hold: "Reduce animation" (or the system's animator scale at zero)
 * makes the growth a short fade, and "Reduce dynamic blur" an opaque slab.
 *
 * [item] is non-null while the menu is wanted. The last one is kept so the
 * panel can play its way out after the caller has already let go of it, the
 * same arrangement [HeldContextMenu] uses.
 */
@Composable
fun <T : Any> IosMenuPopover(
    item: T?,
    anchor: Rect?,
    onDismiss: () -> Unit,
    backdrop: Backdrop? = null,
    hazeState: HazeState? = null,
    artworkUrl: String? = (item as? Song)?.thumbnailUrl,
    content: @Composable (T) -> Unit,
) {
    var last by remember { mutableStateOf<Pair<T, Rect?>?>(null) }
    val requested = item?.let { it to anchor }
    if (requested != null && requested.first != last?.first) {
        SideEffect { last = requested }
    }
    val shown = requested ?: last ?: return
    val (menuItem, menuAnchor) = shown
    val open = item != null

    val songArtworkPalette = if (!artworkUrl.isNullOrBlank()) {
        rememberArtworkPalette(imageUrl = artworkUrl)
    } else null
    val effectiveStyle = rememberEffectiveSurfaceStyle()
    val isLiquidGlassOn = effectiveStyle == SurfaceStyle.LIQUID_GLASS

    val context = LocalContext.current
    val appReduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val systemAnimationsOff = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
    val reduceMotion = appReduceAnimation || systemAnimationsOff

    val progress = remember { Animatable(0f) }
    val menuTouch = rememberElasticMenuTouch(enabled = !reduceMotion)
    val dragHover = rememberIosMenuDragHover(reduceMotion = reduceMotion)
    LaunchedEffect(open) {
        if (open) {
            // The opening frame is the heaviest the menu has: every row
            // composed and measured, the player pausing its canvas, and the
            // still the frost blurs taken and read back. Grown from that frame,
            // the spring — which runs on the clock — jumps across it. So the
            // panel waits, unseen, for that frame and the still to be done;
            // not when it is coming back from part-way out. Only a still
            // the panel will frost with is waited for: with no glass, or the
            // blur reduced, none is taken.
            if (progress.value == 0f) {
                withFrameNanos { }
                withFrameNanos { }
            }
            progress.animateTo(
                1f,
                if (reduceMotion) {
                    tween(durationMillis = 120, easing = LinearEasing)
                } else {
                    spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 520f)
                },
            )
        } else {
            progress.animateTo(0f, tween(durationMillis = if (reduceMotion) 100 else 170, easing = FastOutSlowInEasing))
            last = null
        }
    }

    // Inside the player's sheet that loses to the sheet's own dismiss, and back would take the player down under the menu.
    BackHandler(enabled = open, onBack = onDismiss)

    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val plain = false
    val scrim = Color.Black.copy(alpha = if (dark) 0.30f else 0.14f)
    val insets = WindowInsets.safeDrawing
    var overlayOffset by remember { mutableStateOf(Offset.Zero) }

    Layout(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(100f)
            .onGloballyPositioned { overlayOffset = it.positionInWindow() }
            // Nothing under the menu moves while it is up: a drag that the
            // rows didn't take would otherwise reach the sheet the player is
            // in and pull the whole player down. Taps still go through.
            .containSheetGestures(),
        content = {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) }
                    .background(scrim)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = open,
                        onClick = onDismiss,
                    ),
            )
            // The panel's shadow, cast by a plate of its own behind it: the
            // panel is drawn into a layer of its own size (see the placement
            // below), which would cut a shadow of its own off at its edges.
            // Cast from a plain rounded rect: a shadow that size is a blur
            // deep enough that the continuous corner can't be told from it,
            // and the GPU draws a rounded rect's straight off, where a path's
            // is a mask the size of the panel rasterized on the CPU — again
            // at each new scale, every frame of the growth.
            Box(Modifier.iosMenuShadow(IosMenuShadowShape))
            Box(
                Modifier
                    // Taps between rows land on the panel, not the scrim under it.
                    .pointerInput(Unit) {}
                    .observeElasticMenuTouch(menuTouch)
                    .iosMenuPanel(
                        translucent = true,
                        backdrop = backdrop,
                        hazeState = hazeState,
                        palette = songArtworkPalette,
                        isLiquidGlass = isLiquidGlassOn,
                        castsShadow = false,
                    ),
                propagateMinConstraints = true,
            ) {
                // The rows in a layer of their own. The frost under them is
                // drawn again on every frame of the growth — it holds the
                // still in place while the panel scales over it — and drawn
                // in the same layer, every label and glyph went with it, each
                // frame at a new scale: rasterized again and uploaded again on
                // the render thread. Apart, they are drawn once, full size,
                // and only scaled. On a dark panel that layer is the blend's
                // own, added onto the frost; on a light one it would wash the
                // dark labels out, so it stays plain.
                Box(
                    Modifier.iosMenuDragHoverContainer(dragHover),
                ) {
                    CompositionLocalProvider(LocalIosMenuDragHover provides dragHover) {
                        Column(
                            Modifier
                                .then(
                                    if (dark && !plain) {
                                        Modifier.additiveChrome(true)
                                    } else {
                                        Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                                    },
                                )
                                .padding(vertical = 8.dp),
                        ) {
                            content(menuItem)
                        }
                    }
                }
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val margin = 14.dp.roundToPx()
        val top = insets.getTop(this) + 8.dp.roundToPx()
        val bottom = height - insets.getBottom(this) - 12.dp.roundToPx()

        val scrimPlaceable = measurables[0].measure(Constraints.fixed(width, height))
        val panelWidth = IosMenuWidth.roundToPx().coerceAtMost(width - margin * 2)
        val panel = measurables[2].measure(
            Constraints(minWidth = panelWidth, maxWidth = panelWidth, maxHeight = (bottom - top).coerceAtLeast(0)),
        )
        val shadowPlate = measurables[1].measure(Constraints.fixed(panel.width, panel.height))
        val anchorBounds = menuAnchor?.translate(-overlayOffset)
        val right = anchorBounds?.right?.roundToInt() ?: (width - margin)
        val panelX = (right - panel.width)
            .coerceIn(margin, (width - margin - panel.width).coerceAtLeast(margin))
        val lowest = (bottom - panel.height).coerceAtLeast(top)
        val hangsDown = anchorBounds != null && anchorBounds.center.y < height / 2f
        val panelY = if (hangsDown) anchorBounds.top.roundToInt().coerceIn(top, lowest) else lowest

        val growth: GraphicsLayerScope.() -> Unit = {
            val p = progress.value
            alpha = (p * 2.5f).coerceIn(0f, 1f)
            if (!reduceMotion) {
                val pivotY = if (hangsDown) 0f else 1f
                transformOrigin = TransformOrigin(1f, pivotY)
                val scale = lerp(0.3f, 1f, p)
                scaleX = scale
                scaleY = scale
                applyElasticMenuTouch(
                    state = menuTouch,
                    pivotX = 1f,
                    pivotY = pivotY,
                    baseScale = scale,
                )
            }
        }
        layout(width, height) {
            scrimPlaceable.place(0, 0)
            shadowPlate.placeWithLayer(panelX, panelY, layerBlock = growth)
            panel.placeWithLayer(panelX, panelY) {
                growth()
                // Drawn full size into a layer of its own, and only that
                // picture scaled. Scaled as it was drawn, the panel's
                // continuous corners — a path, not a rounded rect — were
                // rasterized again on the CPU for its clips and rim at every
                // new scale, and uploaded again, frame after frame of the
                // growth. At one size the masks are made once and kept.
                compositingStrategy = CompositingStrategy.Offscreen
            }
        }
    }
}
