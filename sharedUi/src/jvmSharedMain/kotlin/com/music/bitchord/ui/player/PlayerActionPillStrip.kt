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
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.HeartBroken
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.HeartBroken
import androidx.compose.material.icons.rounded.IosShare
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import com.music.bitchord.sharedui.resources.listen_together_open
import com.music.bitchord.sharedui.resources.listen_together_open_count
import com.music.bitchord.sharedui.resources.player_pill_audio
import com.music.bitchord.sharedui.resources.player_pill_comments
import com.music.bitchord.sharedui.resources.player_pill_dislike
import com.music.bitchord.sharedui.resources.player_pill_download
import com.music.bitchord.sharedui.resources.player_pill_liked
import com.music.bitchord.sharedui.resources.player_pill_listen_together
import com.music.bitchord.sharedui.resources.player_pill_output
import com.music.bitchord.sharedui.resources.player_pill_party_count
import com.music.bitchord.sharedui.resources.player_pill_queued
import com.music.bitchord.sharedui.resources.player_pill_remove_dislike
import com.music.bitchord.sharedui.resources.player_pill_save
import com.music.bitchord.sharedui.resources.player_pill_saving
import com.music.bitchord.sharedui.resources.player_pill_sleep_timer_active_cd
import com.music.bitchord.sharedui.resources.player_pill_sleep_timer_cd
import com.music.bitchord.sharedui.resources.player_pill_switching
import com.music.bitchord.sharedui.resources.player_pill_timer
import com.music.bitchord.sharedui.resources.player_pill_video
import com.music.bitchord.sharedui.resources.remove_from_liked
import com.music.bitchord.sharedui.resources.share
import com.music.bitchord.ui.components.optimizedHazeEffect
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.Haptics
import com.music.bitchord.ui.icons.BitChordIcons
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.materials.HazeMaterials
import org.jetbrains.compose.resources.stringResource

/** Height reserved directly below the track title when [PlayerOptionsStyle.SCROLLING_PILLS] is active. */
internal val ACTION_PILL_STRIP_SLOT_HEIGHT = 64.dp

private val LIKED_ACCENT = Color(0xFFFF3B66)
private val DOWNLOADED_ACCENT = Color(0xFF34C759)

sealed interface PlayerDownloadUiState {
    data object Idle : PlayerDownloadUiState
    data object Queued : PlayerDownloadUiState
    data class Downloading(val fraction: Float) : PlayerDownloadUiState
    data object Downloaded : PlayerDownloadUiState
    data class Failed(val reason: String) : PlayerDownloadUiState
}

internal fun formatDownloadPillLabel(fraction: Float, savingLabel: String): String {
    val clamped = fraction.coerceIn(0f, 1f)
    return if (clamped >= 0.995f) savingLabel else "${(clamped * 100f).toInt().coerceIn(0, 99)}%"
}

private fun Color.deepenArtworkTone(factor: Float): Color {
    val minC = minOf(red, green, blue)
    val chromaBoost = minC * 0.35f
    val r = ((red - chromaBoost).coerceIn(0f, 1f) * factor).coerceIn(0f, 1f)
    val g = ((green - chromaBoost).coerceIn(0f, 1f) * factor).coerceIn(0f, 1f)
    val b = ((blue - chromaBoost).coerceIn(0f, 1f) * factor).coerceIn(0f, 1f)
    return Color(red = r, green = g, blue = b, alpha = 1f)
}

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
    palette: MeshPalette,
    hazeState: HazeState,
    haptics: Haptics,
    isBrightBackdrop: Boolean,
    reduceAnimation: Boolean,
    onToggleLike: () -> Unit,
    onToggleDislike: (() -> Unit)? = null,
    likeCount: String? = null,
    onOpenComments: (() -> Unit)?,
    commentsCount: String?,
    onAddToPlaylist: (() -> Unit)?,
    onShareSong: (() -> Unit)?,
    onToggleAudioVersion: (() -> Unit)?,
    onDownloadSong: (() -> Unit)?,
    onOpenSleepTimer: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    onListenTogether: (() -> Unit)? = null,
    onOpenListenTogetherMembers: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    horizontalEdgePadding: Dp = 2.dp,
    downloadState: PlayerDownloadUiState = if (isDownloaded) PlayerDownloadUiState.Downloaded else PlayerDownloadUiState.Idle,
) {
    val reduceDynamicBlur by PlayerSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val solidSurface by PlayerSettings.solidSurface.collectAsStateWithLifecycle()
    val sleepTimer = PlayerPlatform.host.rememberSleepTimerUi()
    val party by PlayerPlatform.host.party.collectAsStateWithLifecycle()

    val isOffline = song.localUri != null
    val liked = likeStatus == LikeStatus.LIKE
    val disliked = likeStatus == LikeStatus.DISLIKE
    val accents = rememberLiftedArtworkAccents(palette)
    val paletteTint = accents.primary
    val accent = accents.highlight
    val listState = rememberLazyListState()
    val canScrollStart by remember { derivedStateOf { listState.canScrollBackward } }
    val canScrollEnd by remember { derivedStateOf { listState.canScrollForward } }

    val likeDefaultLabel = stringResource(if (liked) Res.string.player_pill_liked else Res.string.like)
    val likeLabel = likeCount?.takeIf(String::isNotBlank) ?: likeDefaultLabel
    val likeCd = stringResource(if (liked) Res.string.remove_from_liked else Res.string.like)
    val dislikeCd = stringResource(
        if (disliked) Res.string.player_pill_remove_dislike else Res.string.player_pill_dislike,
    )
    val commentsDefaultLabel = stringResource(Res.string.player_pill_comments)
    val commentsLabel = commentsCount?.takeIf(String::isNotBlank) ?: commentsDefaultLabel
    val saveLabel = stringResource(Res.string.player_pill_save)
    val saveCd = stringResource(Res.string.add_to_playlist)
    val shareLabel = stringResource(Res.string.share)
    val videoLabel = stringResource(
        when {
            versionSwitching -> Res.string.player_pill_switching
            isAudioVersion -> Res.string.player_pill_video
            else -> Res.string.player_pill_audio
        },
    )
    val downloadIdleLabel = stringResource(Res.string.player_pill_download)
    val downloadedLabel = stringResource(Res.string.downloaded)
    val queuedLabel = stringResource(Res.string.player_pill_queued)
    val savingLabel = stringResource(Res.string.player_pill_saving)
    val downloadingFraction by animateFloatAsState(
        targetValue = (downloadState as? PlayerDownloadUiState.Downloading)?.fraction?.coerceIn(0f, 1f) ?: 0f,
        animationSpec = if (reduceAnimation) snap() else tween(220),
        label = "downloadPillProgress",
    )
    val timerLabel = sleepTimer.label ?: stringResource(Res.string.player_pill_timer)
    val timerCd = sleepTimer.label?.let {
        stringResource(Res.string.player_pill_sleep_timer_active_cd, it)
    } ?: stringResource(Res.string.player_pill_sleep_timer_cd)
    val outputLabel = stringResource(Res.string.player_pill_output)
    val outputCd = stringResource(Res.string.audio_output)
    val partyMemberCount = party.members.size.coerceAtLeast(1)
    val listenTogetherLabel = if (party.inParty) {
        stringResource(Res.string.player_pill_party_count, partyMemberCount)
    } else {
        stringResource(Res.string.player_pill_listen_together)
    }
    val listenTogetherCd = if (party.inParty) {
        stringResource(Res.string.listen_together_open_count, partyMemberCount)
    } else {
        stringResource(Res.string.listen_together_open)
    }

    val opticalGlassV3 by PlayerSettings.opticalGlassV3.collectAsStateWithLifecycle()
    // Reserve extra bottom shadow bleed inside the LazyRow's offscreen fade layer so Glass v3
    // dual-layer drop shadows never clip against the viewport bottom edge.
    val stripBottomPadding = if (opticalGlassV3) 24.dp else 4.dp
    LazyRow(
        state = listState,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(
            start = horizontalEdgePadding,
            end = horizontalEdgePadding,
            top = 4.dp,
            bottom = stripBottomPadding,
        ),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (opticalGlassV3) 76.dp else 56.dp)
            .graphicsLayer {
                clip = false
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
                SplitLikeDislikeGlassPill(
                    liked = liked,
                    disliked = disliked,
                    likeLabel = likeLabel,
                    likeContentDescription = if (!likeCount.isNullOrBlank()) "$likeCd, $likeCount" else likeCd,
                    dislikeContentDescription = dislikeCd,
                    showDislike = onToggleDislike != null && !isOffline,
                    paletteTint = paletteTint,
                    hazeState = hazeState,
                    solidSurface = solidSurface,
                    reduceDynamicBlur = reduceDynamicBlur,
                    reduceAnimation = reduceAnimation,
                    isBrightBackdrop = isBrightBackdrop,
                    likeTargetModifier = Modifier.likeButtonTarget(likeBurstState),
                    onClickLike = {
                        haptics.play(if (liked) Haptic.ToggleOff else Haptic.ToggleOn)
                        likeBurstState.launchFromButton(liked, onToggleLike)
                    },
                    onClickDislike = {
                        haptics.play(if (disliked) Haptic.ToggleOff else Haptic.ToggleOn)
                        onToggleDislike?.invoke()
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
                    paletteTint = paletteTint,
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
                    paletteTint = paletteTint,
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
                    paletteTint = paletteTint,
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
            item(key = "version") {
                ActionGlassPill(
                    icon = if (isAudioVersion) Icons.Rounded.Videocam else Icons.Rounded.MusicNote,
                    label = videoLabel,
                    contentDescription = videoLabel,
                    active = false,
                    activeAccent = accent,
                    paletteTint = paletteTint,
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
                val pillIcon = when (downloadState) {
                    PlayerDownloadUiState.Downloaded -> Icons.Rounded.CheckCircle
                    else -> Icons.Rounded.Download
                }
                val pillLabel = when (downloadState) {
                    PlayerDownloadUiState.Queued -> queuedLabel
                    is PlayerDownloadUiState.Downloading -> formatDownloadPillLabel(downloadState.fraction, savingLabel)
                    PlayerDownloadUiState.Downloaded -> downloadedLabel
                    PlayerDownloadUiState.Idle,
                    is PlayerDownloadUiState.Failed,
                    -> downloadIdleLabel
                }
                val pillCd = when (downloadState) {
                    is PlayerDownloadUiState.Downloading -> "$downloadIdleLabel, $pillLabel"
                    else -> pillLabel
                }
                val pillActive = downloadState is PlayerDownloadUiState.Queued ||
                    downloadState is PlayerDownloadUiState.Downloading ||
                    downloadState is PlayerDownloadUiState.Downloaded
                val pillAccent = when (downloadState) {
                    PlayerDownloadUiState.Queued -> accent
                    else -> DOWNLOADED_ACCENT
                }
                val pillIconTint = when (downloadState) {
                    PlayerDownloadUiState.Downloaded -> DOWNLOADED_ACCENT
                    else -> Color.White.copy(alpha = 0.90f)
                }
                val pillProgress = if (downloadState is PlayerDownloadUiState.Downloading) {
                    downloadingFraction
                } else {
                    null
                }
                val pillLeading: (@Composable () -> Unit)? = when (downloadState) {
                    PlayerDownloadUiState.Queued -> {
                        {
                            DownloadProgressRing(
                                fraction = null,
                                tint = Color.White,
                                reduceAnimation = reduceAnimation,
                            )
                        }
                    }
                    is PlayerDownloadUiState.Downloading -> {
                        {
                            DownloadProgressRing(
                                fraction = downloadingFraction,
                                tint = DOWNLOADED_ACCENT,
                                reduceAnimation = reduceAnimation,
                            )
                        }
                    }
                    else -> null
                }
                ActionGlassPill(
                    icon = pillIcon,
                    label = pillLabel,
                    contentDescription = pillCd,
                    active = pillActive,
                    activeAccent = pillAccent,
                    paletteTint = paletteTint,
                    iconTint = pillIconTint,
                    leadingContent = pillLeading,
                    progressFraction = pillProgress,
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
                paletteTint = paletteTint,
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
                icon = BitChordIcons.Earbuds,
                label = outputLabel,
                contentDescription = outputCd,
                active = false,
                activeAccent = accent,
                paletteTint = paletteTint,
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

        if (onListenTogether != null) {
            item(key = "listen_together") {
                ActionGlassPill(
                    icon = Icons.Rounded.Groups,
                    label = listenTogetherLabel,
                    contentDescription = listenTogetherCd,
                    active = party.inParty,
                    activeAccent = accent,
                    paletteTint = paletteTint,
                    hazeState = hazeState,
                    solidSurface = solidSurface,
                    reduceDynamicBlur = reduceDynamicBlur,
                    reduceAnimation = reduceAnimation,
                    isBrightBackdrop = isBrightBackdrop,
                    onClick = {
                        haptics.play(Haptic.Tap)
                        if (party.inParty && onOpenListenTogetherMembers != null) {
                            onOpenListenTogetherMembers()
                        } else {
                            onListenTogether()
                        }
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
private fun SplitLikeDislikeGlassPill(
    liked: Boolean,
    disliked: Boolean,
    likeLabel: String,
    likeContentDescription: String,
    dislikeContentDescription: String,
    showDislike: Boolean,
    paletteTint: Color,
    hazeState: HazeState,
    solidSurface: Boolean,
    reduceDynamicBlur: Boolean,
    reduceAnimation: Boolean,
    isBrightBackdrop: Boolean,
    likeTargetModifier: Modifier,
    onClickLike: () -> Unit,
    onClickDislike: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val likeInteraction = remember { MutableInteractionSource() }
    val dislikeInteraction = remember { MutableInteractionSource() }
    val likePressed by likeInteraction.collectIsPressedAsState()
    val dislikePressed by dislikeInteraction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (likePressed || dislikePressed) 0.95f else 1f,
        animationSpec = if (reduceAnimation) {
            snap()
        } else {
            spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium)
        },
        label = "splitLikePillScale",
    )
    val useSolid = solidSurface || reduceDynamicBlur
    val opticalGlassV3 by PlayerSettings.opticalGlassV3.collectAsStateWithLifecycle()
    val pillGlassAccent = remember(liked, isBrightBackdrop, paletteTint) {
        when {
            liked -> LIKED_ACCENT
            isBrightBackdrop -> paletteTint.deepenArtworkTone(0.55f)
            else -> paletteTint
        }
    }
    val pillGlassMod = PlayerPlatform.host.playerControlGlassModifier(
        shape = CircleShape,
        accentColor = pillGlassAccent,
        showBorder = true,
        active = liked,
    )
    val likeIconTint by animateColorAsState(
        targetValue = if (liked) LIKED_ACCENT else Color.White.copy(alpha = 0.90f),
        animationSpec = if (reduceAnimation) snap() else tween(200),
        label = "splitLikeIconTint",
    )
    val dislikeIconTint by animateColorAsState(
        targetValue = if (disliked) Color.White else Color.White.copy(alpha = 0.86f),
        animationSpec = if (reduceAnimation) snap() else tween(200),
        label = "splitDislikeIconTint",
    )
    val darkBoost = remember(paletteTint) {
        ((0.22f - paletteTint.luminance()) / 0.22f).coerceIn(0f, 1f)
    }
    val surfaceFill = remember(liked, paletteTint, darkBoost, useSolid, isBrightBackdrop, pillGlassMod != null) {
        when {
            useSolid -> Brush.verticalGradient(
                colors = when {
                    isBrightBackdrop && liked -> {
                        val deepActive = LIKED_ACCENT.deepenArtworkTone(0.68f)
                        listOf(
                            lerpColor(deepActive, LIKED_ACCENT, 0.35f).copy(alpha = 0.78f),
                            deepActive.copy(alpha = 0.70f),
                        )
                    }
                    isBrightBackdrop -> {
                        val richTint = paletteTint.deepenArtworkTone(0.56f)
                        listOf(
                            lerpColor(richTint, paletteTint, 0.22f).copy(alpha = 0.68f),
                            richTint.copy(alpha = 0.58f),
                        )
                    }
                    liked -> listOf(
                        lerpColor(LIKED_ACCENT, Color.White, 0.18f).copy(alpha = 0.42f),
                        LIKED_ACCENT.copy(alpha = 0.30f),
                    )
                    else -> {
                        val topLift = 0.22f + 0.20f * darkBoost
                        val bottomLift = 0.10f + 0.18f * darkBoost
                        val topAlpha = 0.26f + 0.14f * darkBoost
                        val bottomAlpha = 0.18f + 0.12f * darkBoost
                        listOf(
                            lerpColor(paletteTint, Color.White, topLift).copy(alpha = topAlpha),
                            lerpColor(paletteTint, Color.White, bottomLift).copy(alpha = bottomAlpha),
                        )
                    }
                },
            )
            liked && pillGlassMod != null -> Brush.horizontalGradient(
                colors = listOf(
                    LIKED_ACCENT.copy(alpha = 0.20f),
                    lerpColor(LIKED_ACCENT, Color.White, 0.16f).copy(alpha = 0.12f),
                    LIKED_ACCENT.copy(alpha = 0.18f),
                ),
            )
            liked -> Brush.horizontalGradient(
                colors = listOf(
                    LIKED_ACCENT.copy(alpha = 0.36f),
                    lerpColor(LIKED_ACCENT, Color.White, 0.18f).copy(alpha = 0.26f),
                    LIKED_ACCENT.copy(alpha = 0.32f),
                ),
            )
            pillGlassMod != null -> Brush.verticalGradient(
                colors = if (isBrightBackdrop) {
                    listOf(Color.Black.copy(alpha = 0.16f), Color.Black.copy(alpha = 0.10f))
                } else {
                    listOf(Color.Transparent, Color.Transparent)
                },
            )
            else -> Brush.verticalGradient(
                colors = if (isBrightBackdrop) {
                    val warmTint = paletteTint.deepenArtworkTone(0.54f)
                    listOf(warmTint.copy(alpha = 0.44f), warmTint.copy(alpha = 0.32f))
                } else {
                    listOf(
                        Color.White.copy(alpha = 0.18f + 0.08f * darkBoost),
                        Color.White.copy(alpha = 0.09f + 0.05f * darkBoost),
                    )
                },
            )
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .height(38.dp)
                .then(
                    pillGlassMod ?: Modifier
                        .clip(CircleShape)
                        .optimizedHazeEffect(state = hazeState, style = HazeMaterials.ultraThin())
                        .background(surfaceFill, CircleShape),
                )
                .then(
                    if (pillGlassMod != null && isBrightBackdrop && !opticalGlassV3) {
                        Modifier.background(Color.Black.copy(alpha = 0.16f), CircleShape)
                    } else {
                        Modifier
                    },
                ),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = likeTargetModifier
                    .fillMaxHeight()
                    .semantics {
                        role = Role.Button
                        contentDescription = likeContentDescription
                        selected = liked
                        if (liked) stateDescription = likeLabel
                    }
                    .clickable(
                        interactionSource = likeInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = onClickLike,
                    )
                    .padding(start = 13.dp, end = if (showDislike) 10.dp else 13.dp),
            ) {
                Icon(
                    imageVector = if (liked) BitChordIcons.HeartFilled else BitChordIcons.Heart,
                    contentDescription = null,
                    tint = likeIconTint,
                    modifier = Modifier.size(17.dp),
                )
                Text(
                    text = likeLabel,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 13.sp,
                        fontWeight = if (liked) FontWeight.SemiBold else FontWeight.Medium,
                        letterSpacing = 0.1.sp,
                    ),
                    color = if (liked) Color.White else Color.White.copy(alpha = 0.92f),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (showDislike) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(18.dp)
                        .background(Color.White.copy(alpha = 0.18f)),
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxHeight()
                        .widthIn(min = 38.dp)
                        .semantics {
                            role = Role.Button
                            contentDescription = dislikeContentDescription
                            selected = disliked
                        }
                        .clickable(
                            interactionSource = dislikeInteraction,
                            indication = null,
                            role = Role.Button,
                            onClick = onClickDislike,
                        )
                        .padding(start = 10.dp, end = 12.dp),
                ) {
                    Icon(
                        imageVector = if (disliked) Icons.Rounded.HeartBroken else Icons.Outlined.HeartBroken,
                        contentDescription = null,
                        tint = dislikeIconTint,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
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
    paletteTint: Color,
    hazeState: HazeState,
    solidSurface: Boolean,
    reduceDynamicBlur: Boolean,
    reduceAnimation: Boolean,
    isBrightBackdrop: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    iconTint: Color? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    progressFraction: Float? = null,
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
    val opticalGlassV3 by PlayerSettings.opticalGlassV3.collectAsStateWithLifecycle()
    val pillGlassAccent = remember(active, activeAccent, isBrightBackdrop, paletteTint) {
        when {
            active -> activeAccent
            isBrightBackdrop -> paletteTint.deepenArtworkTone(0.55f)
            else -> paletteTint
        }
    }
    val pillGlassMod = PlayerPlatform.host.playerControlGlassModifier(
        shape = CircleShape,
        accentColor = pillGlassAccent,
        showBorder = true,
        active = active,
    )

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

    val darkBoost = remember(paletteTint) {
        ((0.22f - paletteTint.luminance()) / 0.22f).coerceIn(0f, 1f)
    }
    val surfaceFill = remember(active, activeAccent, paletteTint, darkBoost, useSolid, isBrightBackdrop, pillGlassMod != null) {
        when {
            useSolid -> Brush.verticalGradient(
                colors = when {
                    isBrightBackdrop && active -> {
                        val deepActive = activeAccent.deepenArtworkTone(0.68f)
                        listOf(
                            lerpColor(deepActive, activeAccent, 0.35f).copy(alpha = 0.78f),
                            deepActive.copy(alpha = 0.70f),
                        )
                    }
                    isBrightBackdrop -> {
                        val richTint = paletteTint.deepenArtworkTone(0.56f)
                        listOf(
                            lerpColor(richTint, paletteTint, 0.22f).copy(alpha = 0.68f),
                            richTint.copy(alpha = 0.58f),
                        )
                    }
                    active -> listOf(
                        lerpColor(activeAccent, Color.White, 0.18f).copy(alpha = 0.42f),
                        activeAccent.copy(alpha = 0.30f),
                    )
                    else -> {
                        val topLift = 0.22f + 0.20f * darkBoost
                        val bottomLift = 0.10f + 0.18f * darkBoost
                        val topAlpha = 0.26f + 0.14f * darkBoost
                        val bottomAlpha = 0.18f + 0.12f * darkBoost
                        listOf(
                            lerpColor(paletteTint, Color.White, topLift).copy(alpha = topAlpha),
                            lerpColor(paletteTint, Color.White, bottomLift).copy(alpha = bottomAlpha),
                        )
                    }
                },
            )
            active && pillGlassMod != null -> Brush.horizontalGradient(
                colors = listOf(
                    activeAccent.copy(alpha = 0.20f),
                    lerpColor(activeAccent, Color.White, 0.16f).copy(alpha = 0.12f),
                    activeAccent.copy(alpha = 0.18f),
                ),
            )
            active -> Brush.horizontalGradient(
                colors = listOf(
                    activeAccent.copy(alpha = 0.36f),
                    lerpColor(activeAccent, Color.White, 0.18f).copy(alpha = 0.26f),
                    activeAccent.copy(alpha = 0.32f),
                ),
            )
            pillGlassMod != null -> Brush.verticalGradient(
                colors = if (isBrightBackdrop) {
                    listOf(
                        Color.Black.copy(alpha = 0.16f),
                        Color.Black.copy(alpha = 0.10f),
                    )
                } else {
                    listOf(Color.Transparent, Color.Transparent)
                },
            )
            else -> Brush.verticalGradient(
                colors = if (isBrightBackdrop) {
                    val warmTint = paletteTint.deepenArtworkTone(0.54f)
                    listOf(
                        warmTint.copy(alpha = 0.44f),
                        warmTint.copy(alpha = 0.32f),
                    )
                } else {
                    listOf(
                        Color.White.copy(alpha = 0.18f + 0.08f * darkBoost),
                        Color.White.copy(alpha = 0.09f + 0.05f * darkBoost),
                    )
                },
            )
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(48.dp)
            .widthIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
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
                .then(
                    pillGlassMod ?: Modifier
                        .clip(CircleShape)
                        .optimizedHazeEffect(state = hazeState, style = HazeMaterials.ultraThin())
                        .background(surfaceFill, CircleShape),
                )
                .then(
                    if (pillGlassMod != null && isBrightBackdrop && !opticalGlassV3) {
                        Modifier.background(Color.Black.copy(alpha = 0.16f), CircleShape)
                    } else {
                        Modifier
                    },
                )
                .drawWithContent {
                    if (progressFraction != null) {
                        val clamped = progressFraction.coerceIn(0f, 1f)
                        if (clamped > 0f) {
                            val fillWidth = size.width * clamped
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        activeAccent.copy(alpha = 0.22f),
                                        activeAccent.copy(alpha = 0.34f),
                                    ),
                                    startX = 0f,
                                    endX = fillWidth,
                                ),
                                size = Size(fillWidth, size.height),
                            )
                        }
                    }
                    drawContent()
                }
                .padding(horizontal = 13.dp),
        ) {
            if (leadingContent != null) {
                leadingContent()
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = animatedTint,
                    modifier = Modifier.size(17.dp),
                )
            }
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

@Composable
private fun DownloadProgressRing(
    fraction: Float?,
    tint: Color,
    reduceAnimation: Boolean,
    modifier: Modifier = Modifier,
) {
    val rotation = if (fraction == null && !reduceAnimation) {
        val infiniteTransition = rememberInfiniteTransition(label = "downloadRingRotation")
        val animatedRotation by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = LinearEasing),
            ),
            label = "downloadRingAngle",
        )
        animatedRotation
    } else {
        0f
    }
    Canvas(modifier = modifier.size(17.dp)) {
        val strokeWidthPx = 2.dp.toPx()
        val inset = strokeWidthPx / 2f
        val arcSize = Size(size.width - strokeWidthPx, size.height - strokeWidthPx)
        val stroke = Stroke(width = strokeWidthPx, cap = StrokeCap.Round)
        drawCircle(
            color = Color.White.copy(alpha = 0.22f),
            radius = (size.minDimension - strokeWidthPx) / 2f,
            style = stroke,
        )
        if (fraction == null) {
            val startAngle = if (reduceAnimation) -90f else rotation - 90f
            val sweepAngle = if (reduceAnimation) 270f else 260f
            drawArc(
                color = tint,
                startAngle = startAngle,
                sweepAngle = sweepAngle,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = stroke,
            )
        } else {
            val sweepAngle = 360f * fraction.coerceIn(0f, 1f)
            if (sweepAngle > 0f) {
                drawArc(
                    color = tint,
                    startAngle = -90f,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = stroke,
                )
            }
        }
    }
}
