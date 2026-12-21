/*
 * Copyright (C) 2024-2026 Kushagra Singh and BitChord contributors <https://github.com/kushagrasinghx/BitChord>
 * Copyright (C) 2026 Shivanshu (code4nigel) <https://github.com/code4nigel/ChordPlay>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.music.bitchord.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.model.Song
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.ic_logo
import com.music.bitchord.ui.components.menuFrost
import com.music.bitchord.ui.components.optimizedHazeEffect
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import kotlin.math.roundToInt

internal val PLAYER_GUTTER = 30.dp
internal val PLAYER_MAX_WIDTH = 560.dp

internal const val LYRICS_CONTROLS_IDLE_MS = 5_000L
internal const val SPOTIFY_CANVAS_CONTROLS_IDLE_MS = 5_000L
internal const val SPOTIFY_CANVAS_CONTROLS_ANIMATION_MS = 420
internal const val PLAYER_DECK_FADE_IN_MS = 700
internal const val SPOTIFY_DECK_TOP_FADE_FRACTION = 0.28f

internal fun playerDeckSlideIn() = slideInVertically(
    animationSpec = tween(
        SPOTIFY_CANVAS_CONTROLS_ANIMATION_MS,
        easing = DreamyEaseOutEasing,
    ),
    initialOffsetY = { it },
)

internal fun playerDeckSlideOut() = slideOutVertically(
    animationSpec = tween(
        SPOTIFY_CANVAS_CONTROLS_ANIMATION_MS,
        easing = DreamyEaseOutEasing,
    ),
    targetOffsetY = { it },
)

/**
 * One lower-deck component, with one animation value owning both its pixels
 * and the space it occupies.
 */
@Composable
internal fun SlidingPlayerDeck(
    visible: Boolean,
    reveal: Animatable<Float, AnimationVector1D>,
    modifier: Modifier = Modifier,
    keepMountedInMiniMode: Boolean = false,
    fadeIn: () -> Boolean = { false },
    content: @Composable () -> Unit,
) {
    var mounted by remember { mutableStateOf(visible || keepMountedInMiniMode) }
    val alpha = remember { Animatable(1f) }

    LaunchedEffect(visible, keepMountedInMiniMode) {
        if (visible) {
            if (fadeIn() && reveal.value < 1f) {
                alpha.snapTo(0f)
                reveal.snapTo(1f)
                mounted = true
                alpha.animateTo(
                    1f,
                    tween(PLAYER_DECK_FADE_IN_MS, easing = LinearEasing),
                )
            } else {
                alpha.snapTo(1f)
                mounted = true
                reveal.animateTo(
                    1f,
                    tween(
                        SPOTIFY_CANVAS_CONTROLS_ANIMATION_MS,
                        easing = DreamyEaseOutEasing,
                    ),
                )
            }
        } else {
            if (keepMountedInMiniMode) {
                alpha.snapTo(1f)
                mounted = true
            }
            reveal.animateTo(
                0f,
                tween(
                    SPOTIFY_CANVAS_CONTROLS_ANIMATION_MS,
                    easing = DreamyEaseOutEasing,
                ),
            )
            if (!keepMountedInMiniMode) {
                mounted = false
            }
        }
    }

    if (mounted) {
        Box(
            modifier = modifier
                .graphicsLayer { this.alpha = alpha.value }
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints.copy(minHeight = 0))
                    val animatedHeight = if (keepMountedInMiniMode) {
                        placeable.height
                    } else {
                        (placeable.height * reveal.value)
                            .roundToInt()
                            .coerceIn(constraints.minHeight, constraints.maxHeight)
                    }
                    layout(placeable.width, animatedHeight) {
                        placeable.placeRelative(0, 0)
                    }
                },
        ) {
            content()
        }
    }
}

@Composable
internal fun NowPlayingTopBar(
    topStrip: Dp,
    statusBarTop: Dp,
    topScrimBrush: Brush,
    isWavePlay: Boolean,
    spotifyChromeAlpha: Float,
    p: () -> Float,
    collapseAlmostDone: Boolean,
    onOpenPlaybackSource: () -> Unit,
    topBarGlyphTint: Color,
    hideSongStatus: Boolean,
    song: Song,
    playedBy: String?,
    openPlaybackOrigin: () -> Unit,
    animatedCanvas: Boolean,
    isTopBright: Boolean,
    palette: MeshPalette,
    reduceAnimation: Boolean = false,
    onToggleAnimatedCanvas: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .zIndex(1f)
            .fillMaxWidth()
            .height(maxOf(topStrip, 44.dp))
            .drawBehind {
                val above = statusBarTop.toPx()
                translate(top = -above) {
                    drawRect(
                        brush = topScrimBrush,
                        size = Size(size.width, size.height + above),
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (!isWavePlay) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .offset {
                        IntOffset(
                            x = 0,
                            y = lerp(
                                6.dp,
                                (topStrip - 5.dp).coerceAtLeast(0.dp) / 2,
                                p(),
                            ).roundToPx(),
                        )
                    }
                    .width(38.dp)
                    .height(5.dp)
                    .graphicsLayer { alpha = spotifyChromeAlpha }
                    .shadow(2.dp, RoundedCornerShape(3.dp), clip = false)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.White.copy(alpha = 0.70f)),
            )
        }
        if (isWavePlay) {
            WhileShown({ !collapseAlmostDone }) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 16.dp, vertical = 2.dp)
                        .graphicsLayer { alpha = (1f - p()) * spotifyChromeAlpha },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val backInteraction = remember { MutableInteractionSource() }
                    val backPressed by backInteraction.collectIsPressedAsState()
                    val topAccents = rememberLiftedArtworkAccents(palette)
                    Box(
                        modifier = Modifier
                            .requiredSize(38.dp)
                            .playerTopBarGlassButton(
                                isTopBright = isTopBright,
                                accentColor = topAccents.primary,
                                pressed = backPressed,
                            )
                            .clickable(
                                interactionSource = backInteraction,
                                indication = null,
                                onClick = onOpenPlaybackSource,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = topBarGlyphTint,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    if (!hideSongStatus) {
                        PlaybackOriginCaption(
                            text = playbackOriginText(song, playedBy),
                            onClick = openPlaybackOrigin,
                            textAlign = TextAlign.Center,
                            contentPadding = PaddingValues(start = 8.dp, end = 8.dp),
                            textColor = topBarGlyphTint,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                    ChordPlayCanvasToggleButton(
                        animatedCanvas = animatedCanvas,
                        isTopBright = isTopBright,
                        topBarGlyphTint = topBarGlyphTint,
                        palette = palette,
                        reduceAnimation = reduceAnimation,
                        contentAlignment = Alignment.Center,
                        onToggle = onToggleAnimatedCanvas,
                    )
                }
            }
        } else if (!hideSongStatus) {
            WhileShown({ !collapseAlmostDone }) {
                PlaybackOriginCaption(
                    text = playbackOriginText(song, playedBy),
                    onClick = openPlaybackOrigin,
                    textAlign = TextAlign.Center,
                    contentPadding = PaddingValues(start = PLAYER_GUTTER, end = PLAYER_GUTTER, bottom = 1.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .graphicsLayer { alpha = (1f - p()) * spotifyChromeAlpha },
                )
            }
        }
    }
}

@Composable
internal fun Modifier.playerTopBarGlassButton(
    isTopBright: Boolean,
    accentColor: Color? = null,
    pressed: Boolean = false,
): Modifier {
    val playerHaze = LocalPlayerHazeState.current
    val reduceDynamicBlur by PlayerSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 850f),
        label = "topBarGlassButtonScale",
    )
    val liquidGlassMod = PlayerPlatform.host.playerControlGlassModifier(
        shape = CircleShape,
        accentColor = accentColor,
        showBorder = true,
    )
    val surfaceMod = liquidGlassMod ?: run {
        val hazeAvailable = playerHaze != null && !reduceDynamicBlur
        val hazeTint = if (isTopBright) Color(0xFFF2F3F7) else Color(0xFF14161E)
        val frostStyle = remember(isTopBright, hazeTint) {
            menuFrost(hazeTint, alpha = if (isTopBright) 0.26f else 0.28f)
        }
        val baseFill = when {
            hazeAvailable -> Color.Transparent
            isTopBright -> Color.Black.copy(alpha = 0.16f)
            else -> Color.Black.copy(alpha = 0.40f)
        }
        val sheen = remember(isTopBright) {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = if (isTopBright) 0.28f else 0.20f),
                    Color.White.copy(alpha = 0.05f),
                    Color.Transparent,
                ),
            )
        }
        val rimColor = if (isTopBright) {
            Color.Black.copy(alpha = 0.16f)
        } else {
            Color.White.copy(alpha = 0.22f)
        }
        Modifier
            .shadow(
                elevation = 4.dp,
                shape = CircleShape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = 0.28f),
                spotColor = Color.Black.copy(alpha = 0.34f),
            )
            .clip(CircleShape)
            .let { mod ->
                if (playerHaze != null && !reduceDynamicBlur) {
                    mod.optimizedHazeEffect(state = playerHaze, style = frostStyle)
                } else {
                    mod.background(baseFill, CircleShape)
                }
            }
            .background(sheen, CircleShape)
            .border(0.6.dp, rimColor, CircleShape)
    }
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .then(surfaceMod)
}

/**
 * Animated ChordPlay canvas toggle badge shared across portrait and landscape player chrome.
 * Syncs its active color with the player's lifted artwork accent (matching the Play orb) and
 * transitions cleanly back to muted grey with an animated slash when turned off.
 */
@Composable
internal fun ChordPlayCanvasToggleButton(
    animatedCanvas: Boolean,
    isTopBright: Boolean,
    topBarGlyphTint: Color,
    palette: MeshPalette,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Dp = 20.dp,
    contentAlignment: Alignment = Alignment.Center,
    showGlassSurface: Boolean = true,
    inactiveTint: Color = topBarGlyphTint.copy(alpha = 0.42f),
    reduceAnimation: Boolean = PlayerSettings.reduceAnimation.collectAsStateWithLifecycle().value,
) {
    val accents = rememberLiftedArtworkAccents(palette)
    val rawPrimary = palette.colors.getOrElse(0) { accents.primary }
    val brightSurfaceAccent = remember(rawPrimary, accents.primary) {
        liftArtworkAccentColor(
            color = rawPrimary,
            minLightness = 0.34f,
            maxLightness = 0.52f,
        )
    }
    val activeTintTarget = if (isTopBright) brightSurfaceAccent else accents.primary
    val iconTint by animateColorAsState(
        targetValue = if (animatedCanvas) activeTintTarget else inactiveTint,
        animationSpec = if (reduceAnimation) snap() else tween(280, easing = DreamyEaseOutEasing),
        label = "canvasToggleTint",
    )
    val activeAura by animateFloatAsState(
        targetValue = if (animatedCanvas) 1f else 0f,
        animationSpec = if (reduceAnimation) snap() else tween(320, easing = DreamyEaseOutEasing),
        label = "canvasToggleAura",
    )
    val slashProgress by animateFloatAsState(
        targetValue = if (animatedCanvas) 0f else 1f,
        animationSpec = if (reduceAnimation) snap() else tween(240, easing = DreamyEaseOutEasing),
        label = "canvasToggleSlash",
    )

    val pulseScale = remember { Animatable(1f) }
    val pulseRotation = remember { Animatable(0f) }
    val rippleWave = remember { Animatable(0f) }
    var initialized by remember { mutableStateOf(false) }

    LaunchedEffect(animatedCanvas, reduceAnimation) {
        if (!initialized) {
            initialized = true
            return@LaunchedEffect
        }
        if (reduceAnimation) {
            pulseScale.snapTo(1f)
            pulseRotation.snapTo(0f)
            rippleWave.snapTo(0f)
            return@LaunchedEffect
        }
        if (animatedCanvas) {
            coroutineScope {
                launch {
                    pulseScale.snapTo(0.82f)
                    pulseScale.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(dampingRatio = 0.48f, stiffness = 480f),
                    )
                }
                launch {
                    pulseRotation.snapTo(-14f)
                    pulseRotation.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f),
                    )
                }
                launch {
                    rippleWave.snapTo(0f)
                    rippleWave.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 420, easing = DreamyEaseOutEasing),
                    )
                    rippleWave.snapTo(0f)
                }
            }
        } else {
            coroutineScope {
                launch {
                    pulseScale.snapTo(1.06f)
                    pulseScale.animateTo(0.86f, tween(durationMillis = 90, easing = FastOutSlowInEasing))
                    pulseScale.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(dampingRatio = 0.68f, stiffness = 540f),
                    )
                }
                launch {
                    pulseRotation.snapTo(7f)
                    pulseRotation.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = 0.68f, stiffness = 520f),
                    )
                }
                rippleWave.snapTo(0f)
            }
        }
    }

    val stageSize = iconSize + 6.dp
    val toggleInteraction = remember { MutableInteractionSource() }
    val togglePressed by toggleInteraction.collectIsPressedAsState()
    val buttonSurfaceModifier = if (showGlassSurface) {
        Modifier
            .requiredSize(38.dp)
            .playerTopBarGlassButton(
                isTopBright = isTopBright,
                accentColor = if (animatedCanvas) activeTintTarget else null,
                pressed = togglePressed,
            )
    } else {
        Modifier.size(36.dp)
    }
    Box(
        modifier = modifier
            .then(buttonSurfaceModifier)
            .clickable(
                interactionSource = toggleInteraction,
                indication = null,
                onClick = onToggle,
            ),
        contentAlignment = contentAlignment,
    ) {
        Box(
            modifier = Modifier
                .size(stageSize)
                .drawBehind {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val contrastHaloRadius = size.minDimension * 0.62f
                    val contrastHaloColor = if (isTopBright) {
                        Color.White.copy(alpha = 0.30f)
                    } else {
                        Color.Black.copy(alpha = 0.26f)
                    }
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(contrastHaloColor, Color.Transparent),
                            center = center,
                            radius = contrastHaloRadius,
                        ),
                        center = center,
                        radius = contrastHaloRadius,
                    )
                    if (activeAura > 0.01f) {
                        val auraRadius = size.minDimension * 0.72f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    activeTintTarget.copy(alpha = 0.30f * activeAura),
                                    Color.Transparent,
                                ),
                                center = center,
                                radius = auraRadius,
                            ),
                            center = center,
                            radius = auraRadius,
                        )
                    }
                    val wave = rippleWave.value
                    if (wave > 0.001f && wave < 0.999f) {
                        val ringRadius = size.minDimension * (0.36f + 0.50f * wave)
                        drawCircle(
                            color = activeTintTarget.copy(alpha = (1f - wave) * 0.55f),
                            radius = ringRadius,
                            center = center,
                            style = Stroke(width = (1.6f * (1f - wave * 0.45f)).dp.toPx()),
                        )
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            val shadowTint = if (isTopBright) {
                Color.White.copy(alpha = 0.45f)
            } else {
                Color.Black.copy(alpha = 0.55f)
            }
            Icon(
                painter = painterResource(Res.drawable.ic_logo),
                contentDescription = null,
                tint = shadowTint,
                modifier = Modifier
                    .size(iconSize)
                    .offset(y = 1.dp)
                    .graphicsLayer {
                        scaleX = pulseScale.value
                        scaleY = pulseScale.value
                        rotationZ = pulseRotation.value
                    },
            )
            Icon(
                painter = painterResource(Res.drawable.ic_logo),
                contentDescription = if (animatedCanvas) "Turn off Animated Canvas" else "Turn on Animated Canvas",
                tint = iconTint,
                modifier = Modifier
                    .size(iconSize)
                    .graphicsLayer {
                        scaleX = pulseScale.value
                        scaleY = pulseScale.value
                        rotationZ = pulseRotation.value
                    }
                    .drawWithContent {
                        drawContent()
                        if (slashProgress > 0.01f) {
                            val pad = 2.dp.toPx()
                            val strokeWidth = 2.dp.toPx()
                            val start = Offset(size.width - pad, pad)
                            val end = Offset(pad, size.height - pad)
                            val currentEnd = Offset(
                                x = start.x + (end.x - start.x) * slashProgress,
                                y = start.y + (end.y - start.y) * slashProgress,
                            )
                            drawLine(
                                color = iconTint,
                                start = start,
                                end = currentEnd,
                                strokeWidth = strokeWidth,
                                cap = StrokeCap.Round,
                            )
                        }
                    },
            )
        }
    }
}

