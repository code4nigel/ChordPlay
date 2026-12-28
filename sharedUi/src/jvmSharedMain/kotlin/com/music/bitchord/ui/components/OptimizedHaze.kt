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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeEffectScope
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

@OptIn(ExperimentalHazeApi::class)
private val DefaultOptimizedHazeBlock: HazeEffectScope.() -> Unit = {
    inputScale = HazeInputScale.Fixed(DEFAULT_FROST_INPUT_SCALE)
}

@OptIn(ExperimentalHazeApi::class)
private val LiveMenuFrostBlock: HazeEffectScope.() -> Unit = {
    inputScale = HazeInputScale.Fixed(LIVE_FROST_INPUT_SCALE)
}

@OptIn(ExperimentalHazeApi::class)
private data class ChainedHazeBlock(
    val block: HazeEffectScope.() -> Unit,
) : (HazeEffectScope) -> Unit {
    override fun invoke(scope: HazeEffectScope) {
        scope.inputScale = HazeInputScale.Fixed(DEFAULT_FROST_INPUT_SCALE)
        block(scope)
    }
}

/**
 * Keeps Haze's visual style while allowing it to reduce its sampling resolution.
 * Haze 1.x otherwise processes every effect at full resolution, even when a
 * large blur makes those extra source pixels invisible.
 *
 * A third rather than [HazeInputScale.Auto]. Auto only steps the resolution down
 * once the blur radius is large enough for it to be confident, which left the
 * mini player and the nav bar sampling at full resolution on every frame of
 * every scroll. A third is what the liquid glass surfaces already sample at, and
 * what [com.music.bitchord.ui.components.TopFadeBlur] was moved to for the same
 * reason: the blur is what hides the upscale, so the pixels that were being paid
 * for could not be seen either way. [block] can still override it per call site.
 */
@OptIn(ExperimentalHazeApi::class)
fun Modifier.optimizedHazeEffect(
    state: HazeState,
    style: HazeStyle = HazeStyle.Unspecified,
    block: (HazeEffectScope.() -> Unit)? = null,
): Modifier = hazeEffect(
    state = state,
    style = style,
    block = if (block == null) DefaultOptimizedHazeBlock else ChainedHazeBlock(block),
)

/**
 * The frost of the iOS menu panel: what is behind blurred well past legibility,
 * under [fill] at the alpha the panel's slab takes — so a page or the player
 * shows through as colour, not as a page seen through tinted glass. One style
 * for the menu and the player's drawers and popups alike, so they read as
 * the same material.
 *
 * [fill] alone stands in where the blur can't be drawn.
 */
fun menuFrost(
    fill: Color,
    alpha: Float = MENU_FROST_ALPHA,
    blurRadius: androidx.compose.ui.unit.Dp = 24.dp,
): HazeStyle = HazeStyle(
    backgroundColor = fill,
    tints = listOf(HazeTint(fill.copy(alpha = alpha))),
    blurRadius = blurRadius,
    noiseFactor = 0f,
    fallbackTint = HazeTint(fill),
)

/** Remembers [menuFrost] keyed on [fill], [alpha], and [blurRadius] to avoid invalidating Haze caches on recomposition. */
@Composable
fun rememberMenuFrost(
    fill: Color,
    alpha: Float = MENU_FROST_ALPHA,
    blurRadius: androidx.compose.ui.unit.Dp = 24.dp,
): HazeStyle =
    remember(fill, alpha, blurRadius) { menuFrost(fill = fill, alpha = alpha, blurRadius = blurRadius) }

/**
 * [menuFrost] blurred live off [state] rather than off a still — for a panel
 * over something that keeps moving under it, the player's full-screen Spotify
 * Canvas. Sampled at a tenth: it is re-blurred on every frame of the video, and
 * under a blur this wide and a slab this opaque, more pixels than that are not
 * there to be seen.
 */
@OptIn(ExperimentalHazeApi::class)
fun Modifier.liveMenuFrost(state: HazeState, fill: Color): Modifier =
    hazeEffect(state = state, style = menuFrost(fill), block = LiveMenuFrostBlock)

private const val DEFAULT_FROST_INPUT_SCALE = 0.33f
private const val LIVE_FROST_INPUT_SCALE = 0.10f

/** How much of the slab covers the frost on the player's drawers and popups. */
const val MENU_FROST_ALPHA = 0.80f

/** The menu panel's charcoal, and the player's — which is dark whatever the theme. */
val MenuFrostDark = Color(0xFF1C1C1E)

