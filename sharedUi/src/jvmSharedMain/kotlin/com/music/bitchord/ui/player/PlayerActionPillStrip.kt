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
package com.music.bitchord.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.Song
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.add_to_playlist
import com.music.bitchord.sharedui.resources.audio_output
import com.music.bitchord.sharedui.resources.downloaded
import com.music.bitchord.sharedui.resources.like
import com.music.bitchord.sharedui.resources.more
import com.music.bitchord.sharedui.resources.player_pill_audio
import com.music.bitchord.sharedui.resources.player_pill_comments
import com.music.bitchord.sharedui.resources.player_pill_download
import com.music.bitchord.sharedui.resources.player_pill_liked
import com.music.bitchord.sharedui.resources.player_pill_output
import com.music.bitchord.sharedui.resources.player_pill_save
import com.music.bitchord.sharedui.resources.player_pill_sleep_timer_active_cd
import com.music.bitchord.sharedui.resources.player_pill_sleep_timer_cd
import com.music.bitchord.sharedui.resources.player_pill_switching
import com.music.bitchord.sharedui.resources.player_pill_timer
import com.music.bitchord.sharedui.resources.player_pill_video
import com.music.bitchord.sharedui.resources.remove_from_liked
import com.music.bitchord.sharedui.resources.share
import com.music.bitchord.ui.components.menuAnchor
import com.music.bitchord.ui.components.optimizedHazeEffect
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.Haptics
import com.music.bitchord.ui.icons.BitChordIcons
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.materials.HazeMaterials
import org.jetbrains.compose.resources.stringResource

/** Height reserved directly below the track title when [PlayerOptionsStyle.SCROLLING_PILLS] is active. */
internal val ACTION_PILL_STRIP_SLOT_HEIGHT = 56.dp

private val LIKED_ACCENT = Color(0xFFFF3B66)
private val DOWNLOADED_ACCENT = Color(0xFF34C759)
private val DEFAULT_PILL_ACCENT = Color(0xFF7CA9FF)

/**
 * Horizontal scrollable row of ChordPlay UI v2 optical glass / frosted acrylic
 * action capsules displayed directly beneath the track title in Scrolling Pill Strip mode.
 *
 * Includes a pluggable optional Comments slot ([onOpenComments] + [commentsCount]) so
 * downstream comment sheets connect directly without restructuring the strip.
 */
@Composable
internal fun PlayerActionPillStrip(
    song: Song,
    signedIn: Boolean,
    likeStatus: LikeStatus,
    likeBurstState: LikeBurstState,
    isDownloaded: Boolean,
    isAudioVersion: Boolean,
    versionSwitching: Boolean,
    showRevertCue: Boolean,
    palette: MeshPalette,
    hazeState: HazeState,
    haptics: Haptics,
    isBrightBackdrop: Boolean,
    reduceAnimation: Boolean,
    onToggleLike: () -> Unit,
    onOpenComments: (() -> Unit)?,
    commentsCount: String?,
    onAddToPlaylist: (() -> Unit)?,
    onShareSong: (() -> Unit)?,
    onToggleAudioVersion: (() -> Unit)?,
    onDownloadSong: (() -> Unit)?,
    onOpenSleepTimer: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    onOpenMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduceDynamicBlur by PlayerSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val solidSurface by PlayerSettings.solidSurface.collectAsStateWithLifecycle()
    val sleepTimer = PlayerPlatform.host.rememberSleepTimerUi()

    val isOffline = song.localUri != null
    val liked = likeStatus == LikeStatus.LIKE
    val accent = remember(palette.colors) {
        palette.colors.firstOrNull()?.let { lerpColor(it, Color.White, 0.24f) } ?: DEFAULT_PILL_ACCENT
    }
    val listState = rememberLazyListState()
    val canScrollStart by remember { derivedStateOf { listState.canScrollBackward } }
    val canScrollEnd by remember { derivedStateOf { listState.canScrollForward } }

    val likeLabel = stringResource(if (liked) Res.string.player_pill_liked else Res.string.like)
    val likeCd = stringResource(if (liked) Res.string.remove_from_liked else Res.string.like)
    val commentsDefaultLabel = stringResource(Res.string.player_pill_comments)
    val commentsLabel = commentsCount?.takeIf(String::isNotBlank) ?: commentsDefaultLabel
    val saveLabel = stringResource(Res.string.player_pill_save)
    val saveCd = stringResource(Res.string.add_to_playlist)
    val shareLabel = stringResource(Res.string.share)
    val videoLabel = stringResource(
        when {
            versionSwitching -> Res.string.player_pill_switching
            isAudioVersion -> Res.string.player_pill_audio
            else -> Res.string.player_pill_video
        },
    )
    val downloadLabel = stringResource(if (isDownloaded) Res.string.downloaded else Res.string.player_pill_download)
    val timerLabel = sleepTimer.label ?: stringResource(Res.string.player_pill_timer)
    val timerCd = sleepTimer.label?.let {
        stringResource(Res.string.player_pill_sleep_timer_active_cd, it)
    } ?: stringResource(Res.string.player_pill_sleep_timer_cd)
    val outputLabel = stringResource(Res.string.player_pill_output)
    val outputCd = stringResource(Res.string.audio_output)
    val moreLabel = stringResource(Res.string.more)

    LazyRow(
        state = listState,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 2.dp),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .graphicsLayer {
                compositingStrategy = if (canScrollStart || canScrollEnd) {
                    CompositingStrategy.Offscreen
                } else {
                    CompositingStrategy.Auto
                }
            }
            .drawWithContent {
                drawContent()
                val fadePx = 22.dp.toPx().coerceAtMost(size.width * 0.14f)
                if (fadePx > 0f && canScrollStart) {
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, Color.Black),
                            startX = 0f,
                            endX = fadePx,
                        ),
                        topLeft = Offset.Zero,
                        size = Size(fadePx, size.height),
                        blendMode = BlendMode.DstIn,
                    )
                }
                if (fadePx > 0f && canScrollEnd) {
                    val startX = (size.width - fadePx).coerceAtLeast(0f)
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color.Black, Color.Transparent),
                            startX = startX,
                            endX = size.width,
                        ),
                        topLeft = Offset(startX, 0f),
                        size = Size(fadePx, size.height),
                        blendMode = BlendMode.DstIn,
                    )
                }
            },
    ) {
        if (signedIn || isOffline) {
            item(key = "like") {
                ActionGlassPill(
                    icon = if (liked) BitChordIcons.HeartFilled else BitChordIcons.Heart,
                    label = likeLabel,
                    contentDescription = likeCd,
                    active = liked,
                    activeAccent = LIKED_ACCENT,
                    iconTint = if (liked) LIKED_ACCENT else Color.White.copy(alpha = 0.90f),
                    hazeState = hazeState,
                    solidSurface = solidSurface,
                    reduceDynamicBlur = reduceDynamicBlur,
                    reduceAnimation = reduceAnimation,
                    isBrightBackdrop = isBrightBackdrop,
                    modifier = Modifier.likeButtonTarget(likeBurstState),
                    onClick = {
                        haptics.play(if (liked) Haptic.ToggleOff else Haptic.ToggleOn)
                        likeBurstState.launchFromButton(liked, onToggleLike)
                    },
                )
            }
        }

        // Ready slot for ticket 14 Comments without restructuring this strip.
        if (onOpenComments != null) {
            item(key = "comments") {
                ActionGlassPill(
                    icon = Icons.Rounded.ChatBubbleOutline,
                    label = commentsLabel,
                    contentDescription = if (!commentsCount.isNullOrBlank()) {
                        "$commentsDefaultLabel, $commentsCount"
                    } else {
                        commentsDefaultLabel
                    },
                    active = false,
                    activeAccent = accent,
                    hazeState = hazeState,
                    solidSurface = solidSurface,
                    reduceDynamicBlur = reduceDynamicBlur,
                    reduceAnimation = reduceAnimation,
                    isBrightBackdrop = isBrightBackdrop,
                    onClick = {
                        haptics.play(Haptic.Tap)
                        onOpenComments()
                    },
                )
            }
        }

        if (onAddToPlaylist != null) {
            item(key = "save") {
                ActionGlassPill(
                    icon = BitChordIcons.PlaylistAdd,
                    label = saveLabel,
                    contentDescription = saveCd,
                    active = false,
                    activeAccent = accent,
                    hazeState = hazeState,
                    solidSurface = solidSurface,
                    reduceDynamicBlur = reduceDynamicBlur,
                    reduceAnimation = reduceAnimation,
                    isBrightBackdrop = isBrightBackdrop,
                    onClick = {
                        haptics.play(Haptic.Tap)
                        onAddToPlaylist()
                    },
                )
            }
        }

        if (onShareSong != null && !isOffline) {
            item(key = "share") {
                ActionGlassPill(
                    icon = Icons.Rounded.IosShare,
                    label = shareLabel,
                    contentDescription = shareLabel,
                    active = false,
                    activeAccent = accent,
                    hazeState = hazeState,
                    solidSurface = solidSurface,
                    reduceDynamicBlur = reduceDynamicBlur,
                    reduceAnimation = reduceAnimation,
                    isBrightBackdrop = isBrightBackdrop,
                    onClick = {
                        haptics.play(Haptic.Select)
                        onShareSong()
                    },
                )
            }
        }

        if (onToggleAudioVersion != null && !isOffline) {
            val videoActive = !isAudioVersion
            item(key = "version") {
                ActionGlassPill(
                    icon = if (videoActive) Icons.Rounded.Videocam else Icons.Rounded.MusicNote,
                    label = videoLabel,
                    contentDescription = videoLabel,
                    active = videoActive,
                    activeAccent = accent,
                    enabled = !versionSwitching,
                    hazeState = hazeState,
                    solidSurface = solidSurface,
                    reduceDynamicBlur = reduceDynamicBlur,
                    reduceAnimation = reduceAnimation,
                    isBrightBackdrop = isBrightBackdrop,
                    onClick = {
                        haptics.play(Haptic.Select)
                        onToggleAudioVersion()
                    },
                )
            }
        }

        if (onDownloadSong != null && !isOffline) {
            item(key = "download") {
                ActionGlassPill(
                    icon = if (isDownloaded) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                    label = downloadLabel,
                    contentDescription = downloadLabel,
                    active = isDownloaded,
                    activeAccent = DOWNLOADED_ACCENT,
                    iconTint = if (isDownloaded) DOWNLOADED_ACCENT else Color.White.copy(alpha = 0.90f),
                    hazeState = hazeState,
                    solidSurface = solidSurface,
                    reduceDynamicBlur = reduceDynamicBlur,
                    reduceAnimation = reduceAnimation,
                    isBrightBackdrop = isBrightBackdrop,
                    onClick = {
                        haptics.play(Haptic.Select)
                        onDownloadSong()
                    },
                )
            }
        }

        item(key = "sleep_timer") {
            ActionGlassPill(
                icon = Icons.Rounded.Bedtime,
                label = timerLabel,
                contentDescription = timerCd,
                active = sleepTimer.active,
                activeAccent = accent,
                hazeState = hazeState,
                solidSurface = solidSurface,
                reduceDynamicBlur = reduceDynamicBlur,
                reduceAnimation = reduceAnimation,
                isBrightBackdrop = isBrightBackdrop,
                onClick = {
                    haptics.play(Haptic.Tap)
                    onOpenSleepTimer()
                },
            )
        }

        item(key = "audio_output") {
            ActionGlassPill(
                icon = Icons.Rounded.Headphones,
                label = outputLabel,
                contentDescription = outputCd,
                active = false,
                activeAccent = accent,
                hazeState = hazeState,
                solidSurface = solidSurface,
                reduceDynamicBlur = reduceDynamicBlur,
                reduceAnimation = reduceAnimation,
                isBrightBackdrop = isBrightBackdrop,
                onClick = {
                    haptics.play(Haptic.Tap)
                    onOpenAudioOutput()
                },
            )
        }

        item(key = "more") {
            ActionGlassPill(
                icon = if (showRevertCue) Icons.AutoMirrored.Rounded.Undo else Icons.Rounded.MoreHoriz,
                label = moreLabel,
                contentDescription = moreLabel,
                active = showRevertCue,
                activeAccent = accent,
                hazeState = hazeState,
                solidSurface = solidSurface,
                reduceDynamicBlur = reduceDynamicBlur,
                reduceAnimation = reduceAnimation,
                isBrightBackdrop = isBrightBackdrop,
                modifier = Modifier.menuAnchor(),
                onClick = {
                    haptics.play(Haptic.Tap)
                    onOpenMenu()
                },
            )
        }
    }
}

@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
private fun ActionGlassPill(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    active: Boolean,
    activeAccent: Color,
    hazeState: HazeState,
    solidSurface: Boolean,
    reduceDynamicBlur: Boolean,
    reduceAnimation: Boolean,
    isBrightBackdrop: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    iconTint: Color? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.94f else 1f,
        animationSpec = if (reduceAnimation) {
            snap()
        } else {
            spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium)
        },
        label = "actionPillScale",
    )
    val useSolid = solidSurface || reduceDynamicBlur
    val liquidGlassMod = if (!useSolid) {
        PlayerPlatform.host.playerControlGlassModifier(
            shape = CircleShape,
            accentColor = activeAccent.takeIf { active },
            showBorder = false,
        )
    } else {
        null
    }

    val animatedTint by animateColorAsState(
        targetValue = when {
            !enabled -> Color.White.copy(alpha = 0.42f)
            iconTint != null -> iconTint
            active -> Color.White
            else -> Color.White.copy(alpha = 0.90f)
        },
        animationSpec = if (reduceAnimation) snap() else tween(200),
        label = "actionPillIconTint",
    )
    val textColor = when {
        !enabled -> Color.White.copy(alpha = 0.45f)
        active -> Color.White
        else -> Color.White.copy(alpha = 0.92f)
    }

    // ChordPlay UI v2 directional 1.dp specular rim: bright lit top-left arc -> shaded bottom-right arc.
    val rimBrush = remember(active, activeAccent, useSolid, pressed) {
        when {
            useSolid -> Brush.verticalGradient(
                listOf(
                    if (active) activeAccent.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.22f),
                    if (active) activeAccent.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.14f),
                ),
            )
            active -> Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (pressed) 0.92f else 0.80f),
                    lerpColor(activeAccent, Color.White, 0.35f).copy(alpha = 0.52f),
                    activeAccent.copy(alpha = 0.40f),
                ),
            )
            else -> Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (pressed) 0.85f else 0.62f),
                    Color.White.copy(alpha = 0.22f),
                    Color.White.copy(alpha = 0.34f),
                ),
            )
        }
    }

    val surfaceFill = remember(active, activeAccent, useSolid, isBrightBackdrop, liquidGlassMod != null) {
        when {
            useSolid -> Brush.verticalGradient(
                colors = if (active) {
                    listOf(
                        lerpColor(Color(0xFF1F2128), activeAccent, 0.36f).copy(alpha = 0.94f),
                        lerpColor(Color(0xFF17181E), activeAccent, 0.24f).copy(alpha = 0.94f),
                    )
                } else {
                    listOf(
                        Color(0xFF23252D).copy(alpha = 0.92f),
                        Color(0xFF181A20).copy(alpha = 0.92f),
                    )
                },
            )
            active -> Brush.horizontalGradient(
                colors = listOf(
                    activeAccent.copy(alpha = 0.36f),
                    lerpColor(activeAccent, Color.White, 0.18f).copy(alpha = 0.26f),
                    activeAccent.copy(alpha = 0.32f),
                ),
            )
            liquidGlassMod != null -> Brush.verticalGradient(
                colors = if (isBrightBackdrop) {
                    listOf(
                        Color.Black.copy(alpha = 0.30f),
                        Color.Black.copy(alpha = 0.20f),
                    )
                } else {
                    listOf(
                        Color.White.copy(alpha = 0.14f),
                        Color.White.copy(alpha = 0.05f),
                    )
                },
            )
            else -> Brush.verticalGradient(
                colors = if (isBrightBackdrop) {
                    listOf(
                        Color.Black.copy(alpha = 0.38f),
                        Color.Black.copy(alpha = 0.26f),
                    )
                } else {
                    listOf(
                        Color.White.copy(alpha = 0.18f),
                        Color.White.copy(alpha = 0.09f),
                    )
                },
            )
        }
    }

    // Outer 48.dp touch target box hosts the bottom-edge caustic light bloom so it never clips.
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(48.dp)
            .widthIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .drawBehind {
                if (active && enabled && !useSolid) {
                    val glowWidth = size.width * 0.90f
                    val glowHeight = size.height * 0.56f
                    val cx = size.width / 2f
                    val cy = size.height - 6.dp.toPx()
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                lerpColor(activeAccent, Color(0xFFFFF8EE), 0.25f).copy(alpha = 0.46f),
                                activeAccent.copy(alpha = 0.18f),
                                Color.Transparent,
                            ),
                            center = Offset(cx, cy),
                            radius = maxOf(glowWidth * 0.56f, 24.dp.toPx()),
                        ),
                        topLeft = Offset((size.width - glowWidth) / 2f, size.height - glowHeight),
                        size = Size(glowWidth, glowHeight),
                        cornerRadius = CornerRadius(glowHeight / 2f, glowHeight / 2f),
                    )
                }
            }
            .semantics {
                role = Role.Button
                this.contentDescription = contentDescription
                this.selected = active
                if (active) stateDescription = label
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .height(38.dp)
                .clip(CircleShape)
                .then(
                    when {
                        useSolid -> Modifier
                        liquidGlassMod != null -> Modifier
                            .optimizedHazeEffect(state = hazeState, style = HazeMaterials.ultraThin())
                            .then(liquidGlassMod)
                        else -> Modifier.optimizedHazeEffect(state = hazeState, style = HazeMaterials.ultraThin())
                    },
                )
                .background(surfaceFill, CircleShape)
                .border(
                    width = if (useSolid) 0.75.dp else 1.dp,
                    brush = rimBrush,
                    shape = CircleShape,
                )
                .padding(horizontal = 13.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = animatedTint,
                modifier = Modifier.size(17.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 13.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    letterSpacing = 0.1.sp,
                ),
                color = textColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
