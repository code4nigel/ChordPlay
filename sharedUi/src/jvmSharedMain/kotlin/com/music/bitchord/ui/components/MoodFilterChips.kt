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

import com.music.bitchord.sharedui.resources.*
import org.jetbrains.compose.resources.stringResource

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.FilterCenterFocus
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.ui.AppUi
import com.music.bitchord.ui.chromeSurfaceModifier
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.player.PlayerSettings
import com.music.bitchord.ui.screens.ReplayYearBadge
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Quick mood filter categories for ChordPlay Living Home Screen.
 * Pure text labels without emojis for a clean, professional aesthetic.
 */
enum class HomeMood(
    val label: String,
    val keywords: List<String>,
    val ytMusicParams: String? = null,
) {
    ALL("All", emptyList(), null),
    CHILL("Chill", listOf("chill", "relax", "lo-fi", "lofi", "peaceful", "calm", "acoustic", "ambient", "soft", "jazz", "mellow"), "ggMPOg1uX1JOQWZFeDByc2Jm"),
    SAD("Sad", listOf("sad", "heartbreak", "cry", "tear", "emotional", "melancholy", "breakup", "lonely", "grief", "pain", "acoustic", "slow", "blue"), null),
    ENERGY("Energy", listOf("energy", "upbeat", "dance", "electronic", "hype", "boost", "rock", "hits", "edm", "pop", "power"), "ggMPOg1uX2lRZUZiMnNrQnJW"),
    FOCUS("Focus", listOf("focus", "study", "work", "instrumental", "concentration", "deep", "piano", "classical", "reading"), "ggMPOg1uX0NvNGNhWThMYWRh"),
    WORKOUT("Workout", listOf("workout", "gym", "fitness", "running", "cardio", "power", "pump", "training", "exercise", "motivation"), "ggMPOg1uX09LWkhnTjRGRUJh"),
    PARTY("Party", listOf("party", "club", "dance", "celebration", "remix", "weekend", "banger", "festival", "night"), null),
    SLEEP("Sleep", listOf("sleep", "night", "bedtime", "dream", "meditation", "gentle", "rain", "lullaby", "serene"), "ggMPOg1uX1MxaFQ3Z0JMZkN4");

    /**
     * Filters home shelves based on keywords matching shelf titles, subtitles, or items.
     * Guarantees a non-empty result by falling back gracefully.
     */
    fun filterShelves(shelves: List<HomeShelf>): List<HomeShelf> {
        if (this == ALL || keywords.isEmpty()) return shelves

        val filtered = shelves.mapNotNull { shelf ->
            val titleMatches = keywords.any { kw ->
                shelf.title.lowercase(Locale.ROOT).contains(kw) ||
                    shelf.subtitle.lowercase(Locale.ROOT).contains(kw)
            }

            if (titleMatches) {
                shelf
            } else {
                val matchingItems = shelf.items.filter { item ->
                    keywords.any { kw ->
                        item.title.lowercase(Locale.ROOT).contains(kw) ||
                            item.subtitle.lowercase(Locale.ROOT).contains(kw)
                    }
                }
                if (matchingItems.isNotEmpty()) {
                    shelf.copy(items = matchingItems)
                } else {
                    null
                }
            }
        }

        return if (filtered.isNotEmpty()) filtered else shelves
    }
}

@Composable
fun HomeMood.localizedLabel(): String = when (this) {
    HomeMood.ALL -> stringResource(Res.string.mood_all)
    HomeMood.CHILL -> stringResource(Res.string.mood_chill)
    HomeMood.SAD -> stringResource(Res.string.mood_sad)
    HomeMood.ENERGY -> stringResource(Res.string.mood_energy)
    HomeMood.FOCUS -> stringResource(Res.string.mood_focus)
    HomeMood.WORKOUT -> stringResource(Res.string.mood_workout)
    HomeMood.PARTY -> stringResource(Res.string.mood_party)
    HomeMood.SLEEP -> stringResource(Res.string.mood_sleep)
}

private fun HomeMood.icon(): ImageVector = when (this) {
    HomeMood.ALL -> Icons.Rounded.AutoAwesome
    HomeMood.CHILL -> Icons.Outlined.Spa
    HomeMood.SAD -> Icons.Outlined.Bedtime
    HomeMood.ENERGY -> Icons.Outlined.Bolt
    HomeMood.FOCUS -> Icons.Outlined.FilterCenterFocus
    HomeMood.WORKOUT -> Icons.Outlined.FitnessCenter
    HomeMood.PARTY -> Icons.Rounded.MusicNote
    HomeMood.SLEEP -> Icons.Outlined.NightsStay
}

/**
 * Horizontally scrollable glass mood filter chips for quick vibes on the Home screen.
 */
@Composable
fun MoodFilterChips(
    selectedMood: HomeMood,
    onMoodSelect: (HomeMood) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = PAGE_GUTTER, vertical = 8.dp),
    accentColors: List<Color> = emptyList(),
    replayYear: ReplayYearBadge? = null,
    seasonalWinter: Boolean = false,
) {
    val rowState = rememberLazyListState()
    val haptics = rememberHaptics()
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val glassV3Active = AppUi.hostOrNull?.isGlassV3Active?.collectAsStateWithLifecycle()?.value == true
    val fadeLeft by remember { derivedStateOf { rowState.canScrollBackward } }
    val fadeRight by remember { derivedStateOf { rowState.canScrollForward } }
    val layoutDirection = LocalLayoutDirection.current
    val extraShadowBottom = if (glassV3Active) 18.dp else 0.dp
    val effectiveContentPadding = remember(contentPadding, extraShadowBottom, layoutDirection) {
        if (extraShadowBottom == 0.dp) {
            contentPadding
        } else {
            PaddingValues(
                start = contentPadding.calculateLeftPadding(layoutDirection),
                end = contentPadding.calculateRightPadding(layoutDirection),
                top = contentPadding.calculateTopPadding(),
                bottom = contentPadding.calculateBottomPadding() + extraShadowBottom,
            )
        }
    }

    LazyRow(
        state = rowState,
        modifier = modifier
            .then(
                if (extraShadowBottom > 0.dp) {
                    Modifier.layout { measurable, constraints ->
                        val extraPx = extraShadowBottom.roundToPx()
                        val placeable = measurable.measure(constraints)
                        val reportedHeight = (placeable.height - extraPx).coerceAtLeast(0)
                        layout(placeable.width, reportedHeight) {
                            placeable.placeRelative(0, 0)
                        }
                    }
                } else {
                    Modifier
                },
            )
            .graphicsLayer {
                clip = false
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawWithContent {
                drawContent()
                val fadePx = 22.dp.toPx().coerceAtMost(size.width * 0.12f)
                if (fadePx > 1f) {
                    if (fadeLeft) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                0f to Color.Transparent,
                                1f to Color.Black,
                                startX = 0f,
                                endX = fadePx,
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    }
                    if (fadeRight) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                0f to Color.Black,
                                1f to Color.Transparent,
                                startX = size.width - fadePx,
                                endX = size.width,
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    }
                }
            },
        contentPadding = effectiveContentPadding,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item(key = HomeMood.ALL.name) {
            MoodChip(
                mood = HomeMood.ALL,
                isSelected = HomeMood.ALL == selectedMood,
                accentColors = accentColors,
                seasonalWinter = seasonalWinter,
                modifier = if (reduceAnimation) {
                    Modifier
                } else {
                    Modifier.animateItem(
                        fadeInSpec = tween(220),
                        placementSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        fadeOutSpec = tween(160),
                    )
                },
                onClick = {
                    if (HomeMood.ALL != selectedMood) {
                        haptics.play(Haptic.Tap)
                    }
                    onMoodSelect(HomeMood.ALL)
                },
            )
        }
        if (replayYear != null) {
            item(key = "replay_year_pill") {
                ReplayMoodPill(
                    badge = replayYear,
                    seasonalWinter = seasonalWinter,
                    modifier = if (reduceAnimation) {
                        Modifier
                    } else {
                        Modifier.animateItem(
                            fadeInSpec = tween(220),
                            placementSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            fadeOutSpec = tween(160),
                        )
                    },
                )
            }
        }
        items(HomeMood.entries.drop(1), key = { it.name }) { mood ->
            MoodChip(
                mood = mood,
                isSelected = mood == selectedMood,
                accentColors = accentColors,
                seasonalWinter = seasonalWinter,
                modifier = if (reduceAnimation) {
                    Modifier
                } else {
                    Modifier.animateItem(
                        fadeInSpec = tween(220),
                        placementSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        fadeOutSpec = tween(160),
                    )
                },
                onClick = {
                    if (mood != selectedMood) {
                        haptics.play(Haptic.Tap)
                    }
                    onMoodSelect(mood)
                },
            )
        }
    }
}

private val REPLAY_PILL_RAINBOW = listOf(
    Color(0xFFFFD166),
    Color(0xFFFF6B6B),
    Color(0xFFC77DFF),
    Color(0xFF4CC9F0),
    Color(0xFF80ED99),
)

private const val REPLAY_PILL_LAUNCH_LOOPS = 3

@kotlin.concurrent.Volatile
private var replayPillLoopsCompleted = 0

@Composable
private fun ReplayMoodPill(
    badge: ReplayYearBadge,
    seasonalWinter: Boolean,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val disableInfiniteLoops by PlayerSettings.disableInfiniteLoops.collectAsStateWithLifecycle()
    val animate = !reduceAnimation && !disableInfiniteLoops
    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f

    // Cycle the soft gradient underneath up to 3 times after launch, then freeze
    // with only a light gradient outline so it stays distinct without distracting.
    val glowProgress = remember { Animatable(0f) }
    LaunchedEffect(animate) {
        if (!animate || replayPillLoopsCompleted >= REPLAY_PILL_LAUNCH_LOOPS) {
            glowProgress.snapTo(0f)
            return@LaunchedEffect
        }
        glowProgress.snapTo(0f)
        while (replayPillLoopsCompleted < REPLAY_PILL_LAUNCH_LOOPS) {
            delay(if (replayPillLoopsCompleted == 0) 1400L else 2800L)
            glowProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            )
            delay(500L)
            glowProgress.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
            )
            replayPillLoopsCompleted++
        }
    }

    val glowAlpha = glowProgress.value.coerceIn(0f, 1f)
    val baseFill = if (isDarkTheme) {
        Color(0xFF1F1F24).copy(alpha = 0.88f)
    } else {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
    }
    val textColor = when {
        isDarkTheme -> Color.White
        glowAlpha > 0.45f -> Color(0xFF121216)
        else -> MaterialTheme.colorScheme.onSurface
    }
    val label = remember(badge.year) {
        "Replay " + (badge.year % 100).toString().padStart(2, '0')
    }
    val interactionSource = remember { MutableInteractionSource() }
    val replayChromeMod = AppUi.hostOrNull?.chromeSurfaceModifier(
        shape = CircleShape,
        accentColor = null,
        active = false,
        isContainer = false,
    )

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 36.dp)
            .then(
                replayChromeMod ?: Modifier
                    .clip(CircleShape)
                    .background(baseFill),
            )
            .drawWithContent {
                if (glowAlpha > 0.01f) {
                    val fillAlpha = glowAlpha * 0.72f
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = REPLAY_PILL_RAINBOW.map { it.copy(alpha = fillAlpha) },
                            start = Offset.Zero,
                            end = Offset(size.width, size.height),
                        ),
                    )
                }
                drawContent()
                if (seasonalWinter) {
                    drawMoodSnowCap()
                }
                val strokeWidth = 1.2.dp.toPx()
                val corner = size.height / 2f
                val borderAlpha = 0.38f + glowAlpha * 0.48f
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = REPLAY_PILL_RAINBOW.map { it.copy(alpha = borderAlpha) },
                        start = Offset.Zero,
                        end = Offset(size.width, size.height),
                    ),
                    cornerRadius = CornerRadius(corner, corner),
                    style = Stroke(width = strokeWidth),
                )
            }
            .semantics {
                contentDescription = badge.contentDescription
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
            ) {
                haptics.play(Haptic.Tap)
                badge.onOpen()
            }
            .padding(horizontal = 15.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = textColor,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.2.sp,
            maxLines = 1,
        )
    }
}

private fun DrawScope.drawMoodSnowCap() {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return
    val capDepth = (h * 0.20f).coerceAtMost(7.dp.toPx())
    val path = Path().apply {
        moveTo(w * 0.14f, 0f)
        lineTo(w * 0.86f, 0f)
        cubicTo(
            w * 0.80f, capDepth * 0.95f,
            w * 0.68f, capDepth * 0.45f,
            w * 0.54f, capDepth * 0.90f,
        )
        cubicTo(
            w * 0.40f, capDepth * 1.25f,
            w * 0.24f, capDepth * 0.55f,
            w * 0.14f, 0f,
        )
        close()
    }
    drawPath(
        path = path,
        brush = Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.52f),
            1f to Color.White.copy(alpha = 0.08f),
            startY = 0f,
            endY = capDepth * 1.25f,
        ),
    )
}

@Composable
private fun MoodChip(
    mood: HomeMood,
    isSelected: Boolean,
    accentColors: List<Color>,
    seasonalWinter: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = accentColors.getOrNull(1)
        ?: accentColors.firstOrNull()?.let { lerp(primaryColor, it, 0.45f) }
        ?: MaterialTheme.colorScheme.tertiary

    val activeStart = remember(accentColors, primaryColor, isDarkTheme) {
        val raw = accentColors.firstOrNull()?.let { lerp(primaryColor, it, 0.35f) } ?: primaryColor
        if (isDarkTheme && raw.luminance() < 0.14f) lerp(raw, primaryColor, 0.55f) else raw
    }
    val activeEnd = remember(secondaryColor, primaryColor, isDarkTheme) {
        val raw = lerp(primaryColor, secondaryColor, 0.52f)
        if (isDarkTheme && raw.luminance() < 0.14f) lerp(raw, primaryColor, 0.55f) else raw
    }
    val activeMeanLuminance = (activeStart.luminance() + activeEnd.luminance()) * 0.5f
    val isLightPrimary = activeMeanLuminance > 0.48f

    val unselectedGlassFill = if (isDarkTheme) {
        Color.White.copy(alpha = 0.075f)
    } else {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
    }

    val startBg by animateColorAsState(
        targetValue = if (isSelected) activeStart else unselectedGlassFill,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "moodChipStart",
    )
    val endBg by animateColorAsState(
        targetValue = if (isSelected) activeEnd else unselectedGlassFill,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "moodChipEnd",
    )

    val selectedContentColor = if (isLightPrimary) Color(0xFF0F080B) else Color.White
    val unselectedContentColor = if (isDarkTheme) {
        Color.White.copy(alpha = 0.84f)
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f)
    }

    val contentColor by animateColorAsState(
        targetValue = if (isSelected) selectedContentColor else unselectedContentColor,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "moodChipContent",
    )

    val topBorderColor by animateColorAsState(
        targetValue = if (isSelected) {
            if (isLightPrimary) Color.Black.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.38f)
        } else {
            if (isDarkTheme) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.10f)
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "moodChipTopBorder",
    )
    val bottomBorderColor by animateColorAsState(
        targetValue = if (isSelected) {
            if (isLightPrimary) Color.Black.copy(alpha = 0.08f) else activeEnd.copy(alpha = 0.45f)
        } else {
            if (isDarkTheme) Color.White.copy(alpha = 0.04f) else Color.Black.copy(alpha = 0.05f)
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "moodChipBottomBorder",
    )

    val interactionSource = remember { MutableInteractionSource() }
    val chipLabel = mood.localizedLabel()
    val activeAccent = remember(activeStart, activeEnd) { lerp(activeStart, activeEnd, 0.5f) }
    val chromeMod = AppUi.hostOrNull?.chromeSurfaceModifier(
        shape = CircleShape,
        accentColor = if (isSelected) activeAccent else null,
        active = isSelected,
        isContainer = false,
    )

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 36.dp)
            .then(
                if (chromeMod != null) {
                    chromeMod
                } else {
                    Modifier
                        .then(
                            if (isSelected) {
                                Modifier.shadow(
                                    elevation = if (isLightPrimary) 4.dp else 10.dp,
                                    shape = CircleShape,
                                    spotColor = if (isLightPrimary) Color.Black.copy(alpha = 0.25f) else activeStart.copy(alpha = 0.55f),
                                    ambientColor = if (isLightPrimary) Color.Black.copy(alpha = 0.12f) else activeEnd.copy(alpha = 0.30f),
                                )
                            } else {
                                Modifier
                            },
                        )
                        .clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(startBg, endBg)))
                        .then(
                            if (!isSelected) {
                                Modifier.background(
                                    Brush.verticalGradient(
                                        0f to Color.White.copy(alpha = if (isDarkTheme) 0.07f else 0.18f),
                                        0.55f to Color.Transparent,
                                    ),
                                )
                            } else {
                                Modifier.background(
                                    Brush.verticalGradient(
                                        0f to Color.White.copy(alpha = if (isLightPrimary) 0.10f else 0.18f),
                                        0.5f to Color.Transparent,
                                    ),
                                )
                            },
                        )
                        .border(
                            width = 1.dp,
                            brush = Brush.verticalGradient(listOf(topBorderColor, bottomBorderColor)),
                            shape = CircleShape,
                        )
                },
            )
            .drawWithContent {
                drawContent()
                if (seasonalWinter) {
                    drawMoodSnowCap()
                }
            }
            .semantics {
                selected = isSelected
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(horizontal = 13.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = mood.icon(),
                contentDescription = null,
                tint = contentColor.copy(alpha = if (isSelected) 0.96f else 0.78f),
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = chipLabel,
                color = contentColor,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                letterSpacing = 0.15.sp,
                maxLines = 1,
            )
        }
    }
}
