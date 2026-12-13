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

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.artworkAt

/**
 * ChordPlay v2 ("Clueless") Optical Liquid Glass surface tokens & primitives.
 *
 * Designed for zero per-row RenderEffect overhead inside scrolling lists:
 * all specular rims, outer refraction rings, meniscus depth, and bottom caustic
 * under-glows render via lightweight [drawBehind] passes.
 */
object CluelessGlassTokens {
    val ControlCornerRadius = 12.dp
    val BentoCornerRadius = 16.dp
    val SheetCornerRadius = 28.dp

    val ControlShape = RoundedCornerShape(ControlCornerRadius)
    val BentoShape = RoundedCornerShape(BentoCornerRadius)

    val SpecularRimWidth = 1.dp
    val OuterRefractionColor = Color(0xFF1B2428)
    val CausticWarmWhite = Color(0xFFFFF8EE)
    val RecessedDarkTint = Color(0xFF0E181E)
}

private fun DrawScope.buildShapePath(shape: Shape): Path {
    val outline = shape.createOutline(size, layoutDirection, this)
    return Path().apply {
        when (outline) {
            is Outline.Rectangle -> addRect(outline.rect)
            is Outline.Rounded -> addRoundRect(outline.roundRect)
            is Outline.Generic -> addPath(outline.path)
        }
    }
}

/**
 * Mode A: Clear Optical Liquid Glass lens modifier.
 *
 * Features a convex meniscus wash, directional ~1.dp specular rim, subtle dark outer
 * refraction ring, and optional chromatic active wash or bottom caustic bloom.
 * Degrades cleanly under [reduceDynamicBlur].
 */
fun Modifier.cluelessOpticalGlass(
    shape: Shape = CircleShape,
    accentColor: Color = Color(0xFF56B89A),
    reduceDynamicBlur: Boolean = false,
    isActive: Boolean = false,
    darkTheme: Boolean = true,
    causticGlow: Boolean = true,
    fallbackContainerColor: Color = Color(0xFF1F272B),
    fallbackBorderColor: Color = Color.White.copy(alpha = 0.24f),
): Modifier = this
    .clip(shape)
    .drawBehind {
        if (size.width <= 0f || size.height <= 0f) return@drawBehind
        val path = buildShapePath(shape)

        if (reduceDynamicBlur) {
            val fill = if (isActive) {
                lerp(fallbackContainerColor, accentColor, 0.34f).copy(alpha = 0.94f)
            } else {
                fallbackContainerColor.copy(alpha = 0.90f)
            }
            drawPath(path = path, color = fill)
            drawPath(
                path = path,
                color = if (isActive) accentColor.copy(alpha = 0.72f) else fallbackBorderColor,
                style = Stroke(width = 0.85.dp.toPx()),
            )
            return@drawBehind
        }

        // 1. Subtle outer refraction ring for glass thickness
        drawPath(
            path = path,
            color = CluelessGlassTokens.OuterRefractionColor.copy(alpha = if (darkTheme) 0.42f else 0.20f),
            style = Stroke(width = 2.dp.toPx()),
        )

        // 2. Interior glass body / chromatic active wash
        if (isActive) {
            val secondary = lerp(accentColor, Color.White, 0.16f)
            drawPath(
                path = path,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.56f),
                        secondary.copy(alpha = 0.42f),
                        accentColor.copy(alpha = 0.32f),
                    ),
                ),
            )
        } else {
            val topAlpha = if (darkTheme) 0.18f else 0.30f
            val bottomAlpha = if (darkTheme) 0.08f else 0.16f
            drawPath(
                path = path,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = topAlpha),
                        Color.White.copy(alpha = bottomAlpha),
                    ),
                ),
            )
        }

        // 3. Meniscus depth: soft dark top inner lip + luminous bottom interior scatter
        drawPath(
            path = path,
            brush = Brush.verticalGradient(
                0f to Color.Black.copy(alpha = if (darkTheme) 0.18f else 0.08f),
                0.28f to Color.Transparent,
                0.72f to Color.Transparent,
                1f to Color.White.copy(alpha = if (isActive) 0.22f else 0.12f),
            ),
        )

        // 4. Signature bottom caustic under-glow
        if (causticGlow) {
            val bloomColor = if (isActive) {
                lerp(accentColor, CluelessGlassTokens.CausticWarmWhite, 0.45f)
            } else {
                CluelessGlassTokens.CausticWarmWhite
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        bloomColor.copy(alpha = if (isActive) 0.42f else 0.20f),
                        Color.Transparent,
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.96f),
                    radius = (size.maxDimension * 0.58f).coerceAtLeast(1f),
                ),
                center = Offset(size.width * 0.5f, size.height * 0.96f),
                radius = (size.maxDimension * 0.58f).coerceAtLeast(1f),
            )
        }

        // 5. Crisp directional ~1.dp specular rim (lit top-left arc -> shaded bottom-right)
        val strokePx = CluelessGlassTokens.SpecularRimWidth.toPx()
        val rimHighlight = if (isActive) 0.88f else 0.78f
        val rimMid = if (isActive) 0.42f else 0.24f
        val rimLow = if (isActive) 0.62f else 0.44f
        drawPath(
            path = path,
            brush = Brush.linearGradient(
                0f to Color.White.copy(alpha = rimHighlight),
                0.45f to Color.White.copy(alpha = rimMid),
                1f to Color.White.copy(alpha = rimLow),
                start = Offset(0f, 0f),
                end = Offset(size.width, size.height),
            ),
            style = Stroke(width = strokePx),
        )
    }

/**
 * Mode B: Luminous Frosted Acrylic surface modifier.
 *
 * Features milky translucent depth, crisp ~1.dp white specular border,
 * directional ambient shadow warmth, and bottom-edge caustic light bloom.
 */
fun Modifier.cluelessFrostedAcrylic(
    shape: Shape = CluelessGlassTokens.BentoShape,
    causticColor: Color = CluelessGlassTokens.CausticWarmWhite,
    reduceDynamicBlur: Boolean = false,
    isElevated: Boolean = false,
    darkTheme: Boolean = true,
    fallbackContainerColor: Color = Color(0xFF23282D),
    fallbackBorderColor: Color = Color.White.copy(alpha = 0.22f),
): Modifier = this
    .clip(shape)
    .drawBehind {
        if (size.width <= 0f || size.height <= 0f) return@drawBehind
        val path = buildShapePath(shape)

        if (reduceDynamicBlur) {
            drawPath(
                path = path,
                color = fallbackContainerColor.copy(alpha = if (isElevated) 0.95f else 0.90f),
            )
            drawPath(
                path = path,
                color = fallbackBorderColor,
                style = Stroke(width = 0.85.dp.toPx()),
            )
            return@drawBehind
        }

        // 1. Milky frosted acrylic fill
        val baseTop = if (isElevated) 0.28f else if (darkTheme) 0.18f else 0.34f
        val baseBot = if (isElevated) 0.18f else if (darkTheme) 0.11f else 0.22f
        drawPath(
            path = path,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = baseTop),
                    Color.White.copy(alpha = baseBot),
                ),
            ),
        )

        // Subtle dark stabilizing tint in dark mode so white ink stays crisp over bright art
        if (darkTheme) {
            drawPath(
                path = path,
                color = Color(0xFF0E1418).copy(alpha = if (isElevated) 0.22f else 0.30f),
            )
        }

        // 2. Bottom caustic under-glow inside the lower acrylic edge
        val bloomTint = lerp(causticColor, CluelessGlassTokens.CausticWarmWhite, 0.35f)
        val bloomRadius = (size.width * 0.62f).coerceAtLeast(1f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    bloomTint.copy(alpha = if (isElevated) 0.42f else 0.26f),
                    Color.Transparent,
                ),
                center = Offset(size.width * 0.5f, size.height * 1.02f),
                radius = bloomRadius,
            ),
            center = Offset(size.width * 0.5f, size.height * 1.02f),
            radius = bloomRadius,
        )

        // 3. Directional white specular rim
        drawPath(
            path = path,
            brush = Brush.linearGradient(
                0f to Color.White.copy(alpha = if (isElevated) 0.76f else 0.62f),
                0.5f to Color.White.copy(alpha = 0.24f),
                1f to Color.White.copy(alpha = 0.52f),
                start = Offset(0f, 0f),
                end = Offset(size.width, size.height),
            ),
            style = Stroke(width = CluelessGlassTokens.SpecularRimWidth.toPx()),
        )
    }

/**
 * Stacked Chromatic Pill Row (`5.jpg` reference).
 *
 * Full-pill [CircleShape] translucent row (`heightIn(min = 66.dp)`). Inactive rows stay
 * clean neutral glass; the active/playing row ignites with a smooth artwork-tinted chromatic
 * glass wash and a nested trailing [CircleShape] action pill.
 */
@Composable
fun CluelessChromaticPillRow(
    title: String,
    subtitle: String,
    thumbnailUrl: String?,
    isActive: Boolean,
    isPlaying: Boolean,
    accentColor: Color,
    reduceDynamicBlur: Boolean,
    onClick: () -> Unit,
    onMoreClick: (() -> Unit)? = null,
    activeActionLabel: String = "Playing",
    modifier: Modifier = Modifier,
    leadingContent: (@Composable () -> Unit)? = null,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val animatedAccent by animateColorAsState(
        targetValue = accentColor,
        animationSpec = tween(420),
        label = "cluelessRowAccent",
    )
    val primaryInk = if (isDark || isActive) Color.White else MaterialTheme.colorScheme.onSurface
    val mutedInk = if (isDark || isActive) Color.White.copy(alpha = 0.65f) else MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 66.dp)
            .cluelessOpticalGlass(
                shape = CircleShape,
                accentColor = animatedAccent,
                reduceDynamicBlur = reduceDynamicBlur,
                isActive = isActive,
                darkTheme = isDark,
                causticGlow = isActive,
                fallbackContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                fallbackBorderColor = MaterialTheme.colorScheme.outlineVariant,
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 12.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingContent != null) {
            leadingContent()
        } else {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                if (!thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = thumbnailUrl.artworkAt(ROW_ART_PX),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        Spacer(Modifier.width(14.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 16.sp,
                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = primaryInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    color = mutedInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(Modifier.width(10.dp))

        if (isActive) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minHeight = 34.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.22f))
                    .clickable(
                        role = Role.Button,
                        onClick = onMoreClick ?: onClick,
                    )
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (isPlaying) activeActionLabel else "Paused",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = Color.White,
                    maxLines = 1,
                )
            }
        } else if (onMoreClick != null) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onMoreClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "More options",
                    tint = primaryInk.copy(alpha = 0.72f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/**
 * Glass-on-Glass Bento Card (`4.jpg` reference) with `16.dp` corners, ~1.dp specular rim,
 * bottom caustic bloom, and optional artwork backdrop with a `58.dp` `0.80f` bottom scrim.
 */
@Composable
fun CluelessBentoCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    thumbnailUrl: String? = null,
    causticColor: Color = CluelessGlassTokens.CausticWarmWhite,
    reduceDynamicBlur: Boolean = false,
    contentPadding: Dp = 14.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Box(
        modifier = modifier
            .cluelessFrostedAcrylic(
                shape = CluelessGlassTokens.BentoShape,
                causticColor = causticColor,
                reduceDynamicBlur = reduceDynamicBlur,
                isElevated = false,
                darkTheme = isDark,
                fallbackContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                fallbackBorderColor = MaterialTheme.colorScheme.outlineVariant,
            )
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        if (!thumbnailUrl.isNullOrBlank()) {
            AsyncImage(
                model = thumbnailUrl.artworkAt(ROW_ART_PX * 2),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            // Preserve v1 58.dp, 0.80f bottom artwork scrim for crisp white text legibility
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.80f),
                        ),
                    ),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding),
            content = content,
        )
    }
}
