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

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.LibrarySourceFilter
import com.music.bitchord.data.settings.SurfaceStyle
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.spotify_logo
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.theme.LocalSeasonalTheme
import com.music.bitchord.ui.theme.SeasonalTheme
import dev.chrisbanes.haze.HazeState
import org.jetbrains.compose.resources.painterResource
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Interactive ChordPlay UI v2 frosted-acrylic source switcher header for the Library tab.
 *
 * Renders a `48.dp+` pill trigger with a spring-morphing top-left source icon and opens
 * a floating source dropdown styled with the active global [SurfaceStyle] (`LIQUID_GLASS`,
 * `FROST`, or `SOLID`), `1.dp` directional specular rim, OKLCH chromatic active wash,
 * `reduceDynamicBlur` / `reduceAnimation` fallbacks, and TalkBack semantics.
 */
@Composable
fun LibrarySourceSwitcher(
    selectedSource: LibrarySourceFilter,
    onSelectSource: (LibrarySourceFilter) -> Unit,
    showSpotify: Boolean,
    modifier: Modifier = Modifier,
    artworkAccentColor: Color? = null,
    hazeState: HazeState? = null,
) {
    val effectiveStyle = rememberEffectiveSurfaceStyle()
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()
    val isLightSurface = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    val primaryThemeColor = MaterialTheme.colorScheme.primary
    val baseAllAccent = artworkAccentColor ?: primaryThemeColor

    val availableSources = remember(showSpotify) {
        buildList {
            add(LibrarySourceFilter.ALL)
            add(LibrarySourceFilter.YOUTUBE_MUSIC)
            add(LibrarySourceFilter.LOCAL)
            if (showSpotify) add(LibrarySourceFilter.SPOTIFY)
        }
    }

    var menuExpanded by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val effectiveSelected = if (selectedSource == LibrarySourceFilter.SPOTIFY && !showSpotify) {
        LibrarySourceFilter.ALL
    } else {
        selectedSource
    }

    val rawAccent = remember(effectiveSelected, baseAllAccent) {
        rawSourceAccent(effectiveSelected, baseAllAccent)
    }
    val liftedAccent = remember(rawAccent, isLightSurface) {
        liftSourceOklch(rawAccent, isLightSurface)
    }
    val animatedAccent by animateColorAsState(
        targetValue = liftedAccent,
        animationSpec = if (reduceAnimation) tween(0) else spring(stiffness = Spring.StiffnessMediumLow),
        label = "library_source_accent",
    )

    val pressScale by animateFloatAsState(
        targetValue = if (pressed && !reduceAnimation) 0.96f else 1f,
        animationSpec = if (reduceAnimation) {
            tween(0)
        } else {
            spring(dampingRatio = 0.65f, stiffness = 500f)
        },
        label = "library_source_pill_scale",
    )
    val chevronRotation by animateFloatAsState(
        targetValue = if (menuExpanded) 180f else 0f,
        animationSpec = if (reduceAnimation) {
            tween(0)
        } else {
            spring(dampingRatio = 0.72f, stiffness = 420f)
        },
        label = "library_source_chevron_rotation",
    )

    val triggerTitle = when (effectiveSelected) {
        LibrarySourceFilter.ALL -> stringResource(R.string.library)
        LibrarySourceFilter.YOUTUBE_MUSIC -> stringResource(R.string.library_source_youtube_music)
        LibrarySourceFilter.LOCAL -> stringResource(R.string.library_source_local)
        LibrarySourceFilter.SPOTIFY -> stringResource(R.string.library_source_spotify)
    }
    val activeSourceName = when (effectiveSelected) {
        LibrarySourceFilter.ALL -> stringResource(R.string.library_source_all)
        LibrarySourceFilter.YOUTUBE_MUSIC -> stringResource(R.string.library_source_youtube_music)
        LibrarySourceFilter.LOCAL -> stringResource(R.string.library_source_local)
        LibrarySourceFilter.SPOTIFY -> stringResource(R.string.library_source_spotify)
    }
    val expandedStateText = stringResource(
        if (menuExpanded) R.string.library_source_expanded else R.string.library_source_collapsed,
    )
    val triggerCd = stringResource(R.string.library_source_switcher_cd, activeSourceName)
    val actionLabel = stringResource(R.string.library_source_switcher_action)

    val pillShape = CircleShape
    val rimBrush = rememberFrostSpecularRimBrush(isLightSurface)
    val showCaustic = effectiveStyle != SurfaceStyle.SOLID && !reduceDynamicBlur
    val contentColor = when (effectiveStyle) {
        SurfaceStyle.LIQUID_GLASS,
        SurfaceStyle.OPTICAL_GLASS_V3,
        -> glassContentColor()
        SurfaceStyle.FROST,
        SurfaceStyle.OG_CHORDPLAY,
        SurfaceStyle.SOLID,
        -> MaterialTheme.colorScheme.onSurface
    }
    val resolvedHaze = hazeState ?: LocalAppHazeState.current

    val pillSurfaceModifier = when (effectiveStyle) {
        SurfaceStyle.LIQUID_GLASS -> Modifier
            .liquidGlass(shape = pillShape, castsShadow = true)
        SurfaceStyle.OPTICAL_GLASS_V3 -> Modifier
            .liquidGlass(shape = pillShape, castsShadow = true)
        SurfaceStyle.FROST,
        SurfaceStyle.OG_CHORDPLAY,
        -> Modifier
            .liquidGlass(shape = pillShape, hazeStateOverride = resolvedHaze, castsShadow = true)
        SurfaceStyle.SOLID -> Modifier
            .solidSurface(shape = pillShape, color = MaterialTheme.colorScheme.surfaceColorAtElevation(3.dp))
    }

    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .then(
                    if (showCaustic) {
                        Modifier.bottomCausticGlow(
                            color = if (effectiveSelected == LibrarySourceFilter.ALL) Color(0xFFFFF8EE) else animatedAccent,
                            alpha = if (isLightSurface) 0.24f else 0.19f,
                            cornerRadiusDp = 24f,
                        )
                    } else {
                        Modifier
                    },
                )
                .heightIn(min = 48.dp)
                .then(pillSurfaceModifier)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.DropdownList,
                    onClickLabel = actionLabel,
                ) {
                    haptics.play(Haptic.Tap)
                    menuExpanded = !menuExpanded
                }
                .semantics(mergeDescendants = true) {
                    contentDescription = triggerCd
                    stateDescription = expandedStateText
                    role = Role.DropdownList
                    onClick(label = actionLabel) {
                        menuExpanded = !menuExpanded
                        true
                    }
                }
                .padding(start = 8.dp, end = 14.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Morphing top-left source icon inside a nested glass medallion
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(
                        animatedAccent.copy(alpha = if (isLightSurface) 0.18f else 0.22f),
                        CircleShape,
                    )
                    .border(
                        width = 0.75.dp,
                        color = animatedAccent.copy(alpha = if (isLightSurface) 0.40f else 0.46f),
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(
                    targetState = effectiveSelected,
                    transitionSpec = {
                        if (reduceAnimation) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            (fadeIn(tween(180)) + scaleIn(
                                initialScale = 0.58f,
                                animationSpec = spring(dampingRatio = 0.64f, stiffness = 420f),
                            )) togetherWith (fadeOut(tween(120)) + scaleOut(
                                targetScale = 0.70f,
                                animationSpec = tween(120),
                            ))
                        }
                    },
                    label = "library_source_icon_morph",
                ) { source ->
                    LibrarySourceGlyph(
                        source = source,
                        tint = if (effectiveSelected == LibrarySourceFilter.ALL) {
                            contentColor
                        } else {
                            animatedAccent
                        },
                        sizeDp = 19f,
                    )
                }
            }

            Spacer(Modifier.width(10.dp))

            Column(verticalArrangement = Arrangement.Center) {
                Text(
                    text = triggerTitle,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 20.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                    ),
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.width(6.dp))

            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = contentColor.copy(alpha = 0.78f),
                modifier = Modifier
                    .size(20.dp)
                    .rotate(chevronRotation),
            )
        }

        if (menuExpanded) {
            LibrarySourceDropdownPopup(
                sources = availableSources,
                selectedSource = effectiveSelected,
                baseAllAccent = baseAllAccent,
                effectiveStyle = effectiveStyle,
                isLightSurface = isLightSurface,
                reduceAnimation = reduceAnimation,
                reduceDynamicBlur = reduceDynamicBlur,
                hazeState = resolvedHaze,
                onSelect = { chosen ->
                    haptics.play(Haptic.Select)
                    onSelectSource(chosen)
                    menuExpanded = false
                },
                onDismiss = { menuExpanded = false },
            )
        }
    }
}

@Composable
internal fun LibrarySourceDropdownPopup(
    sources: List<LibrarySourceFilter>,
    selectedSource: LibrarySourceFilter,
    baseAllAccent: Color,
    effectiveStyle: SurfaceStyle,
    isLightSurface: Boolean,
    reduceAnimation: Boolean,
    reduceDynamicBlur: Boolean,
    hazeState: HazeState?,
    onSelect: (LibrarySourceFilter) -> Unit,
    onDismiss: () -> Unit,
    verticalOffsetDp: Dp = 56.dp,
) {
    val density = LocalDensity.current
    val verticalOffsetPx = with(density) { verticalOffsetDp.roundToPx() }
    val reveal = remember { Animatable(if (reduceAnimation) 1f else 0f) }

    LaunchedEffect(reduceAnimation) {
        if (reduceAnimation) {
            reveal.snapTo(1f)
        } else {
            reveal.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.76f, stiffness = 460f),
            )
        }
    }

    val panelShape = RoundedCornerShape(22.dp)
    val rimBrush = rememberFrostSpecularRimBrush(isLightSurface)
    val showCaustic = effectiveStyle != SurfaceStyle.SOLID && !reduceDynamicBlur
    val menuColor = MaterialTheme.colorScheme.surfaceColorAtElevation(6.dp)
    val primaryInk = when (effectiveStyle) {
        SurfaceStyle.LIQUID_GLASS,
        SurfaceStyle.OPTICAL_GLASS_V3,
        -> glassContentColor()
        SurfaceStyle.FROST,
        SurfaceStyle.OG_CHORDPLAY,
        SurfaceStyle.SOLID,
        -> MaterialTheme.colorScheme.onSurface
    }
    val secondaryInk = primaryInk.copy(alpha = 0.62f)

    val panelSurfaceModifier = when (effectiveStyle) {
        SurfaceStyle.LIQUID_GLASS -> Modifier
            .shadow(elevation = 16.dp, shape = panelShape, clip = false)
            .liquidGlass(shape = panelShape, surfaceTintOverride = menuColor, castsShadow = true)
        SurfaceStyle.OPTICAL_GLASS_V3 -> Modifier
            .liquidGlass(shape = panelShape, surfaceTintOverride = menuColor, castsShadow = true)
        SurfaceStyle.FROST,
        SurfaceStyle.OG_CHORDPLAY,
        -> Modifier
            .shadow(elevation = 14.dp, shape = panelShape, clip = false)
            .liquidGlass(
                shape = panelShape,
                hazeStateOverride = hazeState,
                surfaceTintOverride = menuColor,
                castsShadow = true,
            )
        SurfaceStyle.SOLID -> Modifier
            .shadow(elevation = 10.dp, shape = panelShape, clip = false)
            .solidSurface(shape = panelShape, color = menuColor)
    }

    Popup(
        alignment = Alignment.TopStart,
        offset = IntOffset(0, verticalOffsetPx),
        onDismissRequest = onDismiss,
        properties = PopupProperties(
            focusable = true,
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
        ),
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 256.dp, max = 316.dp)
                .graphicsLayer {
                    val progress = reveal.value.coerceIn(0f, 1.08f)
                    alpha = reveal.value.coerceIn(0f, 1f)
                    val s = 0.92f + 0.08f * progress
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(0.08f, 0f)
                }
                .then(
                    if (showCaustic) {
                        Modifier.bottomCausticGlow(
                            color = if (isLightSurface) Color.White else Color(0xFFFFF8EE),
                            alpha = if (isLightSurface) 0.24f else 0.14f,
                            cornerRadiusDp = 22f,
                        )
                    } else {
                        Modifier
                    },
                )
                .then(panelSurfaceModifier)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            sources.forEach { source ->
                val isSelected = source == selectedSource
                val label = stringResource(
                    when (source) {
                        LibrarySourceFilter.ALL -> R.string.library_source_all
                        LibrarySourceFilter.YOUTUBE_MUSIC -> R.string.library_source_youtube_music
                        LibrarySourceFilter.LOCAL -> R.string.library_source_local
                        LibrarySourceFilter.SPOTIFY -> R.string.library_source_spotify
                    },
                )
                val subtitle = stringResource(
                    when (source) {
                        LibrarySourceFilter.ALL -> R.string.library_source_all_subtitle
                        LibrarySourceFilter.YOUTUBE_MUSIC -> R.string.library_source_youtube_music_subtitle
                        LibrarySourceFilter.LOCAL -> R.string.library_source_local_subtitle
                        LibrarySourceFilter.SPOTIFY -> R.string.library_source_spotify_subtitle
                    },
                )
                val accent = remember(source, baseAllAccent, isLightSurface) {
                    liftSourceOklch(rawSourceAccent(source, baseAllAccent), isLightSurface)
                }

                LibrarySourceDropdownRow(
                    source = source,
                    label = label,
                    subtitle = subtitle,
                    isSelected = isSelected,
                    accent = accent,
                    primaryInk = primaryInk,
                    secondaryInk = secondaryInk,
                    isLightSurface = isLightSurface,
                    onClick = { onSelect(source) },
                )
            }
        }
    }
}

@Composable
private fun LibrarySourceDropdownRow(
    source: LibrarySourceFilter,
    label: String,
    subtitle: String,
    isSelected: Boolean,
    accent: Color,
    primaryInk: Color,
    secondaryInk: Color,
    isLightSurface: Boolean,
    onClick: () -> Unit,
) {
    val rowShape = CircleShape
    val activeWash = remember(isSelected, accent, isLightSurface) {
        if (!isSelected) {
            null
        } else {
            val startAlpha = if (isLightSurface) 0.24f else 0.36f
            val endAlpha = if (isLightSurface) 0.10f else 0.16f
            Brush.horizontalGradient(
                listOf(
                    accent.copy(alpha = startAlpha),
                    accent.copy(alpha = endAlpha),
                ),
            )
        }
    }
    val activeBorder = if (isSelected) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (isLightSurface) 0.62f else 0.42f),
                accent.copy(alpha = if (isLightSurface) 0.42f else 0.50f),
            ),
        )
    } else {
        null
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clip(rowShape)
            .then(
                if (activeWash != null) {
                    Modifier.background(brush = activeWash, shape = rowShape)
                } else {
                    Modifier
                },
            )
            .then(
                if (activeBorder != null) {
                    Modifier.border(width = 0.85.dp, brush = activeBorder, shape = rowShape)
                } else {
                    Modifier
                },
            )
            .clickable(
                role = Role.RadioButton,
                onClick = onClick,
            )
            .semantics(mergeDescendants = true) {
                selected = isSelected
                role = Role.RadioButton
                contentDescription = "$label. $subtitle"
            }
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(
                    if (isSelected) {
                        accent.copy(alpha = if (isLightSurface) 0.22f else 0.28f)
                    } else {
                        primaryInk.copy(alpha = if (isLightSurface) 0.06f else 0.09f)
                    },
                    CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            LibrarySourceGlyph(
                source = source,
                tint = if (isSelected) accent else primaryInk.copy(alpha = 0.82f),
                sizeDp = 18f,
            )
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = 15.sp,
                ),
                color = primaryInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                color = if (isSelected) primaryInk.copy(alpha = 0.78f) else secondaryInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (isSelected) {
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = if (isLightSurface) 0.22f else 0.26f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = if (isLightSurface) primaryInk else Color.White,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
internal fun LibrarySourceGlyph(
    source: LibrarySourceFilter,
    tint: Color,
    sizeDp: Float,
) {
    val size = sizeDp.dp
    when (source) {
        LibrarySourceFilter.ALL -> {
            val isWinterTheme = LocalSeasonalTheme.current == SeasonalTheme.WINTER
            val appIconVariant by com.music.bitchord.data.settings.AppSettings.appIcon.collectAsStateWithLifecycle()
            val isCustomIcon = appIconVariant != com.music.bitchord.data.settings.AppIconVariant.DEFAULT &&
                appIconVariant != com.music.bitchord.data.settings.AppIconVariant.WINTER
            Box(
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape),
            ) {
                Image(
                    painter = androidx.compose.ui.res.painterResource(
                        appIconVariant.inAppDrawableRes(isWinterTheme),
                    ),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(size)
                        .then(
                            if (isWinterTheme && !isCustomIcon) {
                                Modifier
                            } else {
                                Modifier.graphicsLayer {
                                    scaleX = 1.06f
                                    scaleY = 1.06f
                                }
                            },
                        ),
                )
            }
        }
        LibrarySourceFilter.YOUTUBE_MUSIC -> Icon(
            imageVector = YouTubeMusicIcon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size),
        )
        LibrarySourceFilter.LOCAL -> Icon(
            imageVector = Icons.Rounded.Folder,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size),
        )
        LibrarySourceFilter.SPOTIFY -> Icon(
            painter = painterResource(Res.drawable.spotify_logo),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size),
        )
    }
}

private val YouTubeMusicIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "YouTubeMusic",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        // Outer disc ring
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
        ) {
            moveTo(12f, 2.5f)
            curveTo(17.25f, 2.5f, 21.5f, 6.75f, 21.5f, 12f)
            curveTo(21.5f, 17.25f, 17.25f, 21.5f, 12f, 21.5f)
            curveTo(6.75f, 21.5f, 2.5f, 17.25f, 2.5f, 12f)
            curveTo(2.5f, 6.75f, 6.75f, 2.5f, 12f, 2.5f)
            close()
        }
        // Inner ring
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.3f,
        ) {
            moveTo(12f, 6.2f)
            curveTo(15.2f, 6.2f, 17.8f, 8.8f, 17.8f, 12f)
            curveTo(17.8f, 15.2f, 15.2f, 17.8f, 12f, 17.8f)
            curveTo(8.8f, 17.8f, 6.2f, 15.2f, 6.2f, 12f)
            curveTo(6.2f, 8.8f, 8.8f, 6.2f, 12f, 6.2f)
            close()
        }
        // Play triangle
        path(fill = SolidColor(Color.Black)) {
            moveTo(10.2f, 8.9f)
            lineTo(15.6f, 12f)
            lineTo(10.2f, 15.1f)
            close()
        }
    }.build()
}

internal fun rawSourceAccent(source: LibrarySourceFilter, allAccent: Color): Color = when (source) {
    LibrarySourceFilter.ALL -> allAccent
    LibrarySourceFilter.YOUTUBE_MUSIC -> Color(0xFFFF3B5C)
    LibrarySourceFilter.LOCAL -> Color(0xFF4DA3FF)
    LibrarySourceFilter.SPOTIFY -> Color(0xFF1ED760)
}

/**
 * Lightweight bottom-edge caustic bloom (`chordplay_ui_v2`) drawn with zero blur passes.
 */
internal fun Modifier.bottomCausticGlow(
    color: Color,
    alpha: Float,
    cornerRadiusDp: Float,
): Modifier = drawBehind {
    val radius = (size.width * 0.42f).coerceAtLeast(1f)
    val center = Offset(size.width * 0.5f, size.height + cornerRadiusDp * 0.08f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = alpha), Color.Transparent),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )
}

/**
 * Balances [color] in OKLCH space so the active chromatic wash stays vivid and legible
 * on both dark frosted glass and light frosted acrylic surfaces.
 */
internal fun liftSourceOklch(color: Color, isLightSurface: Boolean): Color {
    val argb = color.toArgb()
    val r = srgbToLinear(((argb shr 16) and 0xFF) / 255f)
    val g = srgbToLinear(((argb shr 8) and 0xFF) / 255f)
    val b = srgbToLinear((argb and 0xFF) / 255f)

    val l = cbrt(0.4122214708f * r + 0.5363325363f * g + 0.0514459929f * b)
    val m = cbrt(0.2119034982f * r + 0.6806995451f * g + 0.1073969566f * b)
    val s = cbrt(0.0883024619f * r + 0.2817188376f * g + 0.6299787005f * b)

    val lightness = 0.2104542553f * l + 0.7936177850f * m - 0.0040720468f * s
    val a = 1.9779984951f * l - 2.4285922050f * m + 0.4505937099f * s
    val bb = 0.0259040371f * l + 0.7827717662f * m - 0.8086757660f * s
    var hue = atan2(bb.toDouble(), a.toDouble()).toFloat() * (180f / PI.toFloat())
    if (hue < 0f) hue += 360f
    val rawChroma = sqrt(a * a + bb * bb)

    val targetL = if (isLightSurface) {
        lightness.coerceIn(0.46f, 0.60f)
    } else {
        lightness.coerceIn(0.70f, 0.84f)
    }
    val targetC = if (rawChroma < 0.025f) {
        rawChroma
    } else {
        rawChroma.coerceIn(0.12f, 0.22f)
    }

    fun toLinear(c: Float): FloatArray {
        val rad = hue * (PI / 180.0)
        val aa = c * cos(rad).toFloat()
        val ab = c * sin(rad).toFloat()
        val lC = targetL + 0.3963377774f * aa + 0.2158037573f * ab
        val mC = targetL - 0.1055613458f * aa - 0.0638541728f * ab
        val sC = targetL - 0.0894841775f * aa - 1.2914855480f * ab
        val l3 = lC * lC * lC
        val m3 = mC * mC * mC
        val s3 = sC * sC * sC
        return floatArrayOf(
            4.0767416621f * l3 - 3.3077115913f * m3 + 0.2309699292f * s3,
            -1.2684380046f * l3 + 2.6097574011f * m3 - 0.3413193965f * s3,
            -0.0041960863f * l3 - 0.7034186147f * m3 + 1.7076147010f * s3,
        )
    }

    fun inGamut(rgb: FloatArray) = rgb.all { it in -0.0001f..1.0001f }
    var c = max(0f, targetC)
    if (!inGamut(toLinear(c))) {
        var lo = 0f
        var hi = c
        repeat(14) {
            val mid = (lo + hi) * 0.5f
            if (inGamut(toLinear(mid))) lo = mid else hi = mid
        }
        c = lo
    }
    val rgb = toLinear(c)
    return Color(
        red = linearToSrgb(rgb[0].coerceIn(0f, 1f)),
        green = linearToSrgb(rgb[1].coerceIn(0f, 1f)),
        blue = linearToSrgb(rgb[2].coerceIn(0f, 1f)),
    )
}

private fun srgbToLinear(c: Float): Float =
    if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)

private fun linearToSrgb(c: Float): Float =
    if (c <= 0.0031308f) c * 12.92f else 1.055f * c.pow(1f / 2.4f) - 0.055f

private fun cbrt(v: Float): Float =
    if (v < 0f) -(-v).pow(1f / 3f) else v.pow(1f / 3f)
