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

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CommentsDisabled
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ThumbUpOffAlt
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.bitchord.data.comments.TrackComment
import com.music.bitchord.data.comments.TrackCommentResult
import com.music.bitchord.data.comments.TrackCommentTimestamp
import com.music.bitchord.data.comments.TrackCommentsRepository
import com.music.bitchord.data.comments.formatCompactCommentCount
import com.music.bitchord.data.comments.parseCommentTimestamps
import com.music.bitchord.data.model.Song
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.comments_back_cd
import com.music.bitchord.sharedui.resources.comments_close_cd
import com.music.bitchord.sharedui.resources.comments_creator_badge
import com.music.bitchord.sharedui.resources.comments_empty
import com.music.bitchord.sharedui.resources.comments_error_subtitle
import com.music.bitchord.sharedui.resources.comments_error_title
import com.music.bitchord.sharedui.resources.comments_from_music_video
import com.music.bitchord.sharedui.resources.comments_jump_to_cd
import com.music.bitchord.sharedui.resources.comments_likes_cd
import com.music.bitchord.sharedui.resources.comments_load_more
import com.music.bitchord.sharedui.resources.comments_load_more_failed
import com.music.bitchord.sharedui.resources.comments_load_more_replies
import com.music.bitchord.sharedui.resources.comments_loading
import com.music.bitchord.sharedui.resources.comments_read_more
import com.music.bitchord.sharedui.resources.comments_replies_count
import com.music.bitchord.sharedui.resources.comments_replies_empty
import com.music.bitchord.sharedui.resources.comments_replies_title
import com.music.bitchord.sharedui.resources.comments_reply_singular
import com.music.bitchord.sharedui.resources.comments_retry
import com.music.bitchord.sharedui.resources.comments_show_less
import com.music.bitchord.sharedui.resources.comments_title
import com.music.bitchord.sharedui.resources.comments_turned_off_subtitle
import com.music.bitchord.sharedui.resources.comments_turned_off_title
import com.music.bitchord.sharedui.resources.comments_view_replies_cd
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.utils.containSheetGestures
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

private val COMMENTS_SHEET_SHAPE = RoundedCornerShape(30.dp)
private val COMMENT_CARD_SHAPE = RoundedCornerShape(16.dp)
private const val SHEET_DISMISS_FRACTION = 0.24f
private const val COLLAPSED_COMMENT_LINES = 5
private val DEFAULT_COMMENTS_ACCENT = Color(0xFF7CA9FF)

private sealed interface CommentsFeedUi {
    data object Loading : CommentsFeedUi
    data object Off : CommentsFeedUi
    data class Error(val message: String?) : CommentsFeedUi
    data class Ready(
        val comments: List<TrackComment>,
        val continuation: String?,
        val total: String?,
        val sourceVideoId: String,
        val fromMusicVideo: Boolean,
        val loadingMore: Boolean = false,
        val loadMoreError: Boolean = false,
    ) : CommentsFeedUi
}

private data class ReplyThreadUi(
    val parent: TrackComment,
    val sourceVideoId: String,
    val fromMusicVideo: Boolean,
    val loading: Boolean = true,
    val replies: List<TrackComment> = emptyList(),
    val continuation: String? = null,
    val error: Boolean = false,
    val loadingMore: Boolean = false,
    val loadMoreError: Boolean = false,
)

/**
 * ChordPlay UI v2 frosted-acrylic / active-SurfaceStyle read-only YouTube comments sheet.
 * Fetches comments lazily only while mounted, supports pagination, slide-in reply threads,
 * long-comment expand/collapse, music-video fallback notice, and tappable timestamp seek chips.
 */
@Composable
internal fun NowPlayingCommentsSheet(
    song: Song,
    hazeState: HazeState,
    accentColor: Color?,
    onSeekToMs: (Long) -> Unit,
    onCommentsCountLoaded: (String?) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    val reduceDynamicBlur by PlayerSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val solidSurface by PlayerSettings.solidSurface.collectAsStateWithLifecycle()
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val animationSpeed by PlayerSettings.playerAnimationSpeed.collectAsStateWithLifecycle()
    val useSolid = reduceDynamicBlur || solidSurface
    val effectiveAccent = remember(accentColor) {
        accentColor?.let { lerpColor(it, Color.White, 0.22f) } ?: DEFAULT_COMMENTS_ACCENT
    }

    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val slideOffsetPx = with(density) { 48.dp.toPx() }
    val enterProgress = remember { Animatable(0f) }
    var dismissing by remember { mutableStateOf(false) }

    var dragY by remember { mutableFloatStateOf(0f) }
    var sheetHeight by remember { mutableIntStateOf(0) }
    val animatedDragY by animateFloatAsState(
        targetValue = dragY,
        animationSpec = if (reduceAnimation) {
            snap()
        } else {
            spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow,
            )
        },
        label = "commentsSheetDragY",
    )

    val speed = animationSpeed.coerceIn(0.5f, 2.0f)

    LaunchedEffect(Unit) {
        if (reduceAnimation) {
            enterProgress.snapTo(1f)
        } else {
            enterProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.86f,
                    stiffness = 440f * speed * speed,
                ),
            )
        }
    }

    val requestDismiss: () -> Unit = {
        if (!dismissing) {
            dismissing = true
            if (reduceAnimation) {
                onDismiss()
            } else {
                scope.launch {
                    val outDuration = (200f / speed).roundToInt().coerceIn(80, 320)
                    enterProgress.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = outDuration, easing = DreamyEaseOutEasing),
                    )
                    onDismiss()
                }
            }
        }
    }

    // Track-scoped feed state: lazily fetched only when this sheet opens for song.videoId.
    var feed by remember(song.videoId) {
        val cached = TrackCommentsRepository.cachedPage(song.videoId)
        mutableStateOf<CommentsFeedUi>(
            if (cached != null) {
                CommentsFeedUi.Ready(
                    comments = cached.comments,
                    continuation = cached.continuation,
                    total = cached.total,
                    sourceVideoId = cached.sourceVideoId,
                    fromMusicVideo = cached.fromMusicVideo,
                )
            } else {
                CommentsFeedUi.Loading
            },
        )
    }
    var reloadNonce by remember(song.videoId) { mutableIntStateOf(0) }
    var activeReplyThread by remember(song.videoId) { mutableStateOf<ReplyThreadUi?>(null) }
    var lastSeekedMs by remember(song.videoId) { mutableStateOf<Long?>(null) }

    LaunchedEffect(song.videoId, reloadNonce) {
        val force = reloadNonce > 0
        if (!force && feed is CommentsFeedUi.Ready) {
            val ready = feed as CommentsFeedUi.Ready
            onCommentsCountLoaded(formatCompactCommentCount(ready.total))
            return@LaunchedEffect
        }
        feed = CommentsFeedUi.Loading
        when (val result = TrackCommentsRepository.loadFirstPage(song, forceRefresh = force)) {
            is TrackCommentResult.Loaded -> {
                val page = result.page
                onCommentsCountLoaded(formatCompactCommentCount(page.total))
                feed = CommentsFeedUi.Ready(
                    comments = page.comments,
                    continuation = page.continuation,
                    total = page.total,
                    sourceVideoId = page.sourceVideoId,
                    fromMusicVideo = page.fromMusicVideo,
                )
            }
            is TrackCommentResult.CommentsOff -> {
                onCommentsCountLoaded(null)
                feed = CommentsFeedUi.Off
            }
            is TrackCommentResult.Error -> {
                feed = CommentsFeedUi.Error(result.message)
            }
        }
    }

    val loadMoreComments: () -> Unit = {
        val current = feed as? CommentsFeedUi.Ready
        val token = current?.continuation
        if (current != null && token != null && !current.loadingMore) {
            feed = current.copy(loadingMore = true, loadMoreError = false)
            scope.launch {
                val result = TrackCommentsRepository.loadMore(
                    trackVideoId = song.videoId,
                    continuation = token,
                    sourceVideoId = current.sourceVideoId,
                    fromMusicVideo = current.fromMusicVideo,
                )
                val latest = feed as? CommentsFeedUi.Ready ?: return@launch
                if (latest.sourceVideoId != current.sourceVideoId) return@launch
                result.onSuccess { next ->
                    feed = latest.copy(
                        comments = (latest.comments + next.comments).distinctBy { it.id },
                        continuation = next.continuation,
                        loadingMore = false,
                        loadMoreError = false,
                    )
                }.onFailure {
                    feed = latest.copy(loadingMore = false, loadMoreError = true)
                }
            }
        }
    }

    val openReplies: (TrackComment) -> Unit = { parent ->
        val current = feed as? CommentsFeedUi.Ready
        val token = parent.repliesToken
        if (current != null && token != null) {
            haptics.play(Haptic.Tap)
            activeReplyThread = ReplyThreadUi(
                parent = parent,
                sourceVideoId = current.sourceVideoId,
                fromMusicVideo = current.fromMusicVideo,
                loading = true,
            )
            scope.launch {
                val result = TrackCommentsRepository.loadReplies(
                    repliesToken = token,
                    sourceVideoId = current.sourceVideoId,
                    fromMusicVideo = current.fromMusicVideo,
                )
                val thread = activeReplyThread ?: return@launch
                if (thread.parent.id != parent.id) return@launch
                result.onSuccess { page ->
                    activeReplyThread = thread.copy(
                        loading = false,
                        replies = page.comments,
                        continuation = page.continuation,
                        error = false,
                    )
                }.onFailure {
                    activeReplyThread = thread.copy(loading = false, error = true)
                }
            }
        }
    }

    val retryReplies: () -> Unit = {
        val thread = activeReplyThread
        if (thread != null) openReplies(thread.parent)
    }

    val loadMoreReplies: () -> Unit = {
        val thread = activeReplyThread
        val token = thread?.continuation
        if (thread != null && token != null && !thread.loadingMore) {
            activeReplyThread = thread.copy(loadingMore = true, loadMoreError = false)
            scope.launch {
                val result = TrackCommentsRepository.loadReplies(
                    repliesToken = token,
                    sourceVideoId = thread.sourceVideoId,
                    fromMusicVideo = thread.fromMusicVideo,
                )
                val latest = activeReplyThread ?: return@launch
                if (latest.parent.id != thread.parent.id) return@launch
                result.onSuccess { page ->
                    activeReplyThread = latest.copy(
                        replies = (latest.replies + page.comments).distinctBy { it.id },
                        continuation = page.continuation,
                        loadingMore = false,
                        loadMoreError = false,
                    )
                }.onFailure {
                    activeReplyThread = latest.copy(loadingMore = false, loadMoreError = true)
                }
            }
        }
    }

    val onBackPressed: () -> Unit = {
        if (activeReplyThread != null) {
            haptics.play(Haptic.Tap)
            activeReplyThread = null
        } else {
            requestDismiss()
        }
    }

    PlayerBackHandler(enabled = true, onBack = onBackPressed)

    val p = enterProgress.value.coerceIn(0f, 1f)
    val dragAlpha = if (sheetHeight > 0) (1f - animatedDragY / sheetHeight).coerceIn(0f, 1f) else 1f
    val combinedAlpha = p * dragAlpha

    val readyFeed = feed as? CommentsFeedUi.Ready
    val totalBadge = remember(readyFeed?.total) { formatCompactCommentCount(readyFeed?.total) }
    val showingReplies = activeReplyThread != null
    val fromMusicVideo = activeReplyThread?.fromMusicVideo ?: readyFeed?.fromMusicVideo ?: false

    Box(
        modifier = modifier
            .fillMaxSize()
            .containSheetGestures()
            .background(Color.Black.copy(alpha = 0.46f * combinedAlpha))
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = requestDismiss,
            ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        val surfaceModifier = playerModalSurfaceModifier(
            shape = COMMENTS_SHEET_SHAPE,
            hazeState = hazeState,
            accentColor = effectiveAccent,
            reduceDynamicBlur = useSolid,
            freezeGeometry = { dismissing || dragY > 0f || enterProgress.isRunning },
        )

        val outerRimBrush = remember(effectiveAccent, useSolid) {
            Brush.linearGradient(
                colors = if (useSolid) {
                    listOf(
                        effectiveAccent.copy(alpha = 0.36f),
                        Color.White.copy(alpha = 0.14f),
                        effectiveAccent.copy(alpha = 0.20f),
                    )
                } else {
                    listOf(
                        Color.White.copy(alpha = 0.62f),
                        effectiveAccent.copy(alpha = 0.36f),
                        Color.White.copy(alpha = 0.20f),
                    )
                },
            )
        }

        Column(
            modifier = Modifier
                .widthIn(max = DRAWER_MAX_WIDTH + 48.dp)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .heightIn(min = 320.dp, max = 640.dp)
                .onSizeChanged { sheetHeight = it.height }
                .offset { IntOffset(0, animatedDragY.roundToInt().coerceAtLeast(0)) }
                .graphicsLayer {
                    alpha = combinedAlpha
                    if (!reduceAnimation) {
                        translationY = (1f - p) * slideOffsetPx
                    }
                }
                .drawBehind {
                    if (!useSolid) {
                        val glowH = 44.dp.toPx()
                        val glowW = size.width * 0.78f
                        drawRoundRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    effectiveAccent.copy(alpha = 0.24f),
                                    Color.Transparent,
                                ),
                                center = Offset(size.width / 2f, size.height - 6.dp.toPx()),
                                radius = maxOf(glowW * 0.55f, 60.dp.toPx()),
                            ),
                            topLeft = Offset((size.width - glowW) / 2f, size.height - glowH),
                            size = Size(glowW, glowH),
                            cornerRadius = CornerRadius(glowH / 2f, glowH / 2f),
                        )
                    }
                }
                .shadow(
                    elevation = 24.dp,
                    shape = COMMENTS_SHEET_SHAPE,
                    ambientColor = Color.Black.copy(alpha = 0.36f),
                    spotColor = Color.Black.copy(alpha = 0.36f),
                )
                .then(surfaceModifier)
                .border(1.dp, outerRimBrush, COMMENTS_SHEET_SHAPE)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            // Draggable grab handle + header bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(sheetHeight, reduceAnimation) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                val threshold = if (sheetHeight > 0) sheetHeight * SHEET_DISMISS_FRACTION else 160f
                                if (dragY > threshold) {
                                    requestDismiss()
                                } else {
                                    dragY = 0f
                                }
                            },
                            onDragCancel = { dragY = 0f },
                            onVerticalDrag = { _, dragAmount ->
                                val next = (dragY + dragAmount).coerceAtLeast(0f)
                                dragY = next
                            },
                        )
                    }
                    .padding(top = 10.dp, bottom = 8.dp),
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 36.dp, height = 4.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.32f)),
                    )
                }
                Spacer(Modifier.height(6.dp))
                CommentsSheetHeader(
                    showingReplies = showingReplies,
                    totalBadge = totalBadge,
                    fromMusicVideo = fromMusicVideo,
                    accent = effectiveAccent,
                    useSolid = useSolid,
                    onBack = {
                        haptics.play(Haptic.Tap)
                        activeReplyThread = null
                    },
                    onClose = {
                        haptics.play(Haptic.Tap)
                        requestDismiss()
                    },
                )
            }

            HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.12f))

            AnimatedContent(
                targetState = activeReplyThread != null,
                transitionSpec = {
                    if (reduceAnimation) {
                        fadeIn(snap()) togetherWith fadeOut(snap())
                    } else if (targetState) {
                        (slideInHorizontally(tween(260, easing = DreamyEaseOutEasing)) { it / 3 } + fadeIn(tween(220))) togetherWith
                            (slideOutHorizontally(tween(220)) { -it / 4 } + fadeOut(tween(180)))
                    } else {
                        (slideInHorizontally(tween(260, easing = DreamyEaseOutEasing)) { -it / 4 } + fadeIn(tween(220))) togetherWith
                            (slideOutHorizontally(tween(220)) { it / 3 } + fadeOut(tween(180)))
                    }
                },
                label = "commentsSubviewTransition",
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
            ) { isReplySubview ->
                val thread = activeReplyThread
                if (isReplySubview && thread != null) {
                    ReplyThreadContent(
                        thread = thread,
                        accent = effectiveAccent,
                        useSolid = useSolid,
                        reduceAnimation = reduceAnimation,
                        lastSeekedMs = lastSeekedMs,
                        onSeekToMs = { ms ->
                            haptics.play(Haptic.Select)
                            lastSeekedMs = ms
                            onSeekToMs(ms)
                        },
                        onRetry = retryReplies,
                        onLoadMore = loadMoreReplies,
                    )
                } else {
                    TopCommentsContent(
                        feed = feed,
                        accent = effectiveAccent,
                        useSolid = useSolid,
                        reduceAnimation = reduceAnimation,
                        lastSeekedMs = lastSeekedMs,
                        onSeekToMs = { ms ->
                            haptics.play(Haptic.Select)
                            lastSeekedMs = ms
                            onSeekToMs(ms)
                        },
                        onOpenReplies = openReplies,
                        onRetry = {
                            haptics.play(Haptic.Tap)
                            reloadNonce++
                        },
                        onLoadMore = loadMoreComments,
                    )
                }
            }
        }
    }
}

@Composable
private fun CommentsSheetHeader(
    showingReplies: Boolean,
    totalBadge: String?,
    fromMusicVideo: Boolean,
    accent: Color,
    useSolid: Boolean,
    onBack: () -> Unit,
    onClose: () -> Unit,
) {
    val closeCd = stringResource(Res.string.comments_close_cd)
    val backCd = stringResource(Res.string.comments_back_cd)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = if (showingReplies) 4.dp else 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showingReplies) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .semantics {
                        role = Role.Button
                        contentDescription = backCd
                    }
                    .clickable(role = Role.Button, onClick = onBack),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
        } else {
            Icon(
                imageVector = Icons.Rounded.ChatBubbleOutline,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
        }

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(
                        if (showingReplies) Res.string.comments_replies_title else Res.string.comments_title,
                    ),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.2).sp,
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
                if (!showingReplies && !totalBadge.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = if (useSolid) 0.12f else 0.14f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = totalBadge,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = Color.White.copy(alpha = 0.88f),
                            maxLines = 1,
                        )
                    }
                }
            }
            if (fromMusicVideo) {
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(accent.copy(alpha = if (useSolid) 0.20f else 0.18f))
                        .border(0.75.dp, accent.copy(alpha = 0.42f), CircleShape)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Videocam,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(12.dp),
                    )
                    Text(
                        text = stringResource(Res.string.comments_from_music_video),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = Color.White.copy(alpha = 0.90f),
                        maxLines = 1,
                    )
                }
            }
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .semantics {
                    role = Role.Button
                    contentDescription = closeCd
                }
                .clickable(role = Role.Button, onClick = onClose),
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.86f),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun TopCommentsContent(
    feed: CommentsFeedUi,
    accent: Color,
    useSolid: Boolean,
    reduceAnimation: Boolean,
    lastSeekedMs: Long?,
    onSeekToMs: (Long) -> Unit,
    onOpenReplies: (TrackComment) -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
) {
    val listState = rememberLazyListState()
    when (feed) {
        CommentsFeedUi.Loading -> CommentsLoadingSkeleton(
            reduceAnimation = reduceAnimation,
            useSolid = useSolid,
        )
        CommentsFeedUi.Off -> CommentsStateMessage(
            icon = Icons.Rounded.CommentsDisabled,
            title = stringResource(Res.string.comments_turned_off_title),
            subtitle = stringResource(Res.string.comments_turned_off_subtitle),
            accent = accent,
            useSolid = useSolid,
        )
        is CommentsFeedUi.Error -> CommentsStateMessage(
            icon = Icons.Rounded.CloudOff,
            title = stringResource(Res.string.comments_error_title),
            subtitle = feed.message?.takeIf(String::isNotBlank) ?: stringResource(Res.string.comments_error_subtitle),
            accent = accent,
            useSolid = useSolid,
            actionLabel = stringResource(Res.string.comments_retry),
            onAction = onRetry,
        )
        is CommentsFeedUi.Ready -> {
            if (feed.comments.isEmpty()) {
                CommentsStateMessage(
                    icon = Icons.Rounded.ChatBubbleOutline,
                    title = stringResource(Res.string.comments_empty),
                    subtitle = null,
                    accent = accent,
                    useSolid = useSolid,
                )
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    itemsIndexed(
                        items = feed.comments,
                        key = { _, item -> item.id },
                    ) { index, comment ->
                        StaggeredCommentEntry(
                            index = index,
                            reduceAnimation = reduceAnimation,
                        ) {
                            CommentCard(
                                comment = comment,
                                accent = accent,
                                useSolid = useSolid,
                                reduceAnimation = reduceAnimation,
                                isReply = false,
                                lastSeekedMs = lastSeekedMs,
                                onSeekToMs = onSeekToMs,
                                onOpenReplies = if (comment.repliesToken != null) {
                                    { onOpenReplies(comment) }
                                } else {
                                    null
                                },
                            )
                        }
                    }

                    if (feed.continuation != null) {
                        item(key = "load_more") {
                            LoadMoreCommentsButton(
                                label = stringResource(
                                    if (feed.loadMoreError) Res.string.comments_load_more_failed else Res.string.comments_load_more,
                                ),
                                loading = feed.loadingMore,
                                accent = accent,
                                useSolid = useSolid,
                                onClick = onLoadMore,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReplyThreadContent(
    thread: ReplyThreadUi,
    accent: Color,
    useSolid: Boolean,
    reduceAnimation: Boolean,
    lastSeekedMs: Long?,
    onSeekToMs: (Long) -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
) {
    val listState = rememberLazyListState()
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        item(key = "parent_${thread.parent.id}") {
            CommentCard(
                comment = thread.parent,
                accent = accent,
                useSolid = useSolid,
                reduceAnimation = reduceAnimation,
                isReply = false,
                highlighted = true,
                lastSeekedMs = lastSeekedMs,
                onSeekToMs = onSeekToMs,
                onOpenReplies = null,
            )
        }

        when {
            thread.loading -> {
                item(key = "replies_loading") {
                    CommentsLoadingSkeleton(
                        reduceAnimation = reduceAnimation,
                        useSolid = useSolid,
                        count = 3,
                        startPadding = 18.dp,
                    )
                }
            }
            thread.error -> {
                item(key = "replies_error") {
                    CommentsStateMessage(
                        icon = Icons.Rounded.CloudOff,
                        title = stringResource(Res.string.comments_error_title),
                        subtitle = stringResource(Res.string.comments_error_subtitle),
                        accent = accent,
                        useSolid = useSolid,
                        actionLabel = stringResource(Res.string.comments_retry),
                        onAction = onRetry,
                    )
                }
            }
            thread.replies.isEmpty() -> {
                item(key = "replies_empty") {
                    Text(
                        text = stringResource(Res.string.comments_replies_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.62f),
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                    )
                }
            }
            else -> {
                itemsIndexed(
                    items = thread.replies,
                    key = { _, item -> "reply_${item.id}" },
                ) { index, reply ->
                    StaggeredCommentEntry(
                        index = index,
                        reduceAnimation = reduceAnimation,
                    ) {
                        Box(modifier = Modifier.padding(start = 18.dp)) {
                            CommentCard(
                                comment = reply,
                                accent = accent,
                                useSolid = useSolid,
                                reduceAnimation = reduceAnimation,
                                isReply = true,
                                lastSeekedMs = lastSeekedMs,
                                onSeekToMs = onSeekToMs,
                                onOpenReplies = null,
                            )
                        }
                    }
                }
                if (thread.continuation != null) {
                    item(key = "replies_load_more") {
                        LoadMoreCommentsButton(
                            label = stringResource(
                                if (thread.loadMoreError) Res.string.comments_load_more_failed else Res.string.comments_load_more_replies,
                            ),
                            loading = thread.loadingMore,
                            accent = accent,
                            useSolid = useSolid,
                            onClick = onLoadMore,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StaggeredCommentEntry(
    index: Int,
    reduceAnimation: Boolean,
    content: @Composable () -> Unit,
) {
    if (reduceAnimation) {
        content()
        return
    }
    var visible by remember { mutableStateOf(index >= 10) }
    LaunchedEffect(Unit) {
        if (!visible) {
            delay((index.coerceAtMost(7) * 32L))
            visible = true
        }
    }
    val progress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 260, easing = DreamyEaseOutEasing),
        label = "commentEntryProgress",
    )
    Box(
        modifier = Modifier.graphicsLayer {
            alpha = progress
            translationY = (1f - progress) * 16.dp.toPx()
        },
    ) {
        content()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CommentCard(
    comment: TrackComment,
    accent: Color,
    useSolid: Boolean,
    reduceAnimation: Boolean,
    isReply: Boolean,
    lastSeekedMs: Long?,
    onSeekToMs: (Long) -> Unit,
    onOpenReplies: (() -> Unit)?,
    highlighted: Boolean = false,
) {
    var expanded by remember(comment.id) { mutableStateOf(false) }
    var canExpand by remember(comment.id) { mutableStateOf(false) }
    val timestamps = remember(comment.text) {
        parseCommentTimestamps(comment.text).distinctBy { it.targetMs }
    }
    val styledBody = remember(comment.text, accent) {
        buildTimestampAnnotatedText(comment.text, accent)
    }

    val cardBg = remember(highlighted, isReply, useSolid, accent) {
        when {
            highlighted -> Brush.verticalGradient(
                listOf(
                    accent.copy(alpha = if (useSolid) 0.24f else 0.18f),
                    Color.White.copy(alpha = if (useSolid) 0.08f else 0.06f),
                ),
            )
            useSolid -> Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = if (isReply) 0.06f else 0.08f),
                    Color.White.copy(alpha = if (isReply) 0.04f else 0.05f),
                ),
            )
            else -> Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = if (isReply) 0.08f else 0.11f),
                    Color.White.copy(alpha = if (isReply) 0.03f else 0.04f),
                ),
            )
        }
    }
    val cardRim = remember(highlighted, useSolid, accent) {
        if (highlighted) {
            Brush.linearGradient(
                listOf(
                    accent.copy(alpha = 0.62f),
                    Color.White.copy(alpha = 0.18f),
                    accent.copy(alpha = 0.34f),
                ),
            )
        } else {
            Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = if (useSolid) 0.12f else 0.26f),
                    Color.White.copy(alpha = 0.08f),
                ),
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(COMMENT_CARD_SHAPE)
            .background(cardBg, COMMENT_CARD_SHAPE)
            .border(width = if (highlighted) 1.dp else 0.75.dp, brush = cardRim, shape = COMMENT_CARD_SHAPE)
            .then(if (reduceAnimation) Modifier else Modifier.animateContentSize(tween(200)))
            .padding(horizontal = 13.dp, vertical = 12.dp),
    ) {
        // Author header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            CommentAvatar(
                author = comment.author,
                avatarUrl = comment.avatarUrl,
                accent = accent,
                sizeDp = if (isReply) 28 else 34,
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = comment.author,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = Color.White.copy(alpha = 0.94f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (comment.byCreator) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.26f))
                                .border(0.75.dp, accent.copy(alpha = 0.55f), CircleShape)
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                        ) {
                            Text(
                                text = stringResource(Res.string.comments_creator_badge),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = Color.White,
                                maxLines = 1,
                            )
                        }
                    }
                }
                comment.published?.let { published ->
                    Text(
                        text = published,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                        color = Color.White.copy(alpha = 0.56f),
                        maxLines = 1,
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Comment body (collapsible to 5 lines; tap expands/collapses when long)
        Text(
            text = styledBody,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 14.sp,
                lineHeight = 20.sp,
            ),
            color = Color.White.copy(alpha = 0.92f),
            maxLines = if (expanded) Int.MAX_VALUE else COLLAPSED_COMMENT_LINES,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { layout ->
                if (!expanded) {
                    canExpand = layout.hasVisualOverflow
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (canExpand || expanded) {
                        Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { expanded = !expanded },
                        )
                    } else {
                        Modifier
                    },
                ),
        )

        if (canExpand || expanded) {
            val toggleLabel = stringResource(
                if (expanded) Res.string.comments_show_less else Res.string.comments_read_more,
            )
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .semantics {
                        role = Role.Button
                        contentDescription = toggleLabel
                    }
                    .clickable(role = Role.Button) { expanded = !expanded }
                    .padding(end = 12.dp),
            ) {
                Text(
                    text = toggleLabel,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = accent,
                )
            }
        }

        // Tappable timestamp seek chips (48.dp minimum touch target height)
        if (timestamps.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                timestamps.take(6).forEach { ts ->
                    TimestampSeekChip(
                        timestamp = ts,
                        accent = accent,
                        active = lastSeekedMs == ts.targetMs,
                        useSolid = useSolid,
                        onClick = { onSeekToMs(ts.targetMs) },
                    )
                }
            }
        }

        // Footer: read-only likes + reply thread pill
        if (comment.likes != null || onOpenReplies != null) {
            Spacer(Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (comment.likes != null) {
                    val likesCd = stringResource(Res.string.comments_likes_cd, comment.likes!!)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .semantics { contentDescription = likesCd },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ThumbUpOffAlt,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.62f),
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = comment.likes!!,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFeatureSettings = "tnum",
                                fontWeight = FontWeight.Medium,
                            ),
                            color = Color.White.copy(alpha = 0.66f),
                        )
                    }
                }

                if (onOpenReplies != null) {
                    val countText = comment.replies
                    val replyLabel = when {
                        countText == "1" -> stringResource(Res.string.comments_reply_singular)
                        !countText.isNullOrBlank() -> stringResource(Res.string.comments_replies_count, countText)
                        else -> stringResource(Res.string.comments_replies_title)
                    }
                    val replyCd = if (!countText.isNullOrBlank()) {
                        stringResource(Res.string.comments_view_replies_cd, countText)
                    } else {
                        replyLabel
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .semantics {
                                role = Role.Button
                                contentDescription = replyCd
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Button,
                                onClick = onOpenReplies,
                            ),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .height(32.dp)
                                .clip(CircleShape)
                                .background(accent.copy(alpha = if (useSolid) 0.18f else 0.16f))
                                .border(0.75.dp, accent.copy(alpha = 0.40f), CircleShape)
                                .padding(horizontal = 11.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ChatBubbleOutline,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = replyLabel,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = Color.White.copy(alpha = 0.94f),
                                maxLines = 1,
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimestampSeekChip(
    timestamp: TrackCommentTimestamp,
    accent: Color,
    active: Boolean,
    useSolid: Boolean,
    onClick: () -> Unit,
) {
    val jumpCd = stringResource(Res.string.comments_jump_to_cd, timestamp.label)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .semantics {
                role = Role.Button
                contentDescription = jumpCd
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier
                .height(30.dp)
                .clip(CircleShape)
                .background(
                    if (active) accent.copy(alpha = 0.34f)
                    else accent.copy(alpha = if (useSolid) 0.20f else 0.16f),
                )
                .border(
                    width = if (active) 1.dp else 0.75.dp,
                    color = if (active) Color.White.copy(alpha = 0.75f) else accent.copy(alpha = 0.46f),
                    shape = CircleShape,
                )
                .padding(horizontal = 10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = if (active) Color.White else accent,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = timestamp.label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                color = Color.White,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun CommentAvatar(
    author: String,
    avatarUrl: String?,
    accent: Color,
    sizeDp: Int,
) {
    val initial = remember(author) {
        author.trimStart('@').firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.24f))
            .border(0.75.dp, Color.White.copy(alpha = 0.24f), CircleShape),
    ) {
        Text(
            text = initial,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = Color.White.copy(alpha = 0.90f),
        )
        if (!avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape),
            )
        }
    }
}

@Composable
private fun LoadMoreCommentsButton(
    label: String,
    loading: Boolean,
    accent: Color,
    useSolid: Boolean,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = if (useSolid) 0.12f else 0.10f))
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.42f),
                        accent.copy(alpha = 0.28f),
                    ),
                ),
                shape = CircleShape,
            )
            .semantics { role = Role.Button }
            .clickable(enabled = !loading, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp),
    ) {
        if (loading) {
            CircularProgressIndicator(
                color = accent,
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp),
            )
        } else {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White.copy(alpha = 0.92f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CommentsLoadingSkeleton(
    reduceAnimation: Boolean,
    useSolid: Boolean,
    count: Int = 4,
    startPadding: androidx.compose.ui.unit.Dp = 0.dp,
) {
    val shimmerAlpha = if (reduceAnimation) {
        0.10f
    } else {
        val transition = rememberInfiniteTransition(label = "commentsSkeletonPulse")
        val a by transition.animateFloat(
            initialValue = 0.06f,
            targetValue = 0.16f,
            animationSpec = infiniteRepeatable(tween(850), RepeatMode.Reverse),
            label = "commentsSkeletonAlpha",
        )
        a
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp + startPadding, end = 14.dp, top = 14.dp, bottom = 18.dp),
    ) {
        if (startPadding == 0.dp) {
            Text(
                text = stringResource(Res.string.comments_loading),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.62f),
                modifier = Modifier.padding(bottom = 2.dp),
            )
        }
        repeat(count) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(COMMENT_CARD_SHAPE)
                    .background(Color.White.copy(alpha = if (useSolid) 0.07f else shimmerAlpha * 0.65f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.10f), COMMENT_CARD_SHAPE)
                    .padding(13.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        Modifier.size(30.dp).clip(CircleShape).background(Color.White.copy(alpha = shimmerAlpha)),
                    )
                    Box(
                        Modifier.height(12.dp).width(120.dp).clip(CircleShape).background(Color.White.copy(alpha = shimmerAlpha)),
                    )
                }
                Box(
                    Modifier.height(11.dp).fillMaxWidth(0.92f).clip(CircleShape).background(Color.White.copy(alpha = shimmerAlpha)),
                )
                Box(
                    Modifier.height(11.dp).fillMaxWidth(0.68f).clip(CircleShape).background(Color.White.copy(alpha = shimmerAlpha)),
                )
            }
        }
    }
}

@Composable
private fun CommentsStateMessage(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String?,
    accent: Color,
    useSolid: Boolean,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 48.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = if (useSolid) 0.10f else 0.12f))
                .border(1.dp, Color.White.copy(alpha = 0.20f), CircleShape),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.80f),
                modifier = Modifier.size(26.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                color = Color.White.copy(alpha = 0.64f),
                textAlign = TextAlign.Center,
            )
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(18.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = if (useSolid) 0.28f else 0.24f))
                    .border(1.dp, accent.copy(alpha = 0.56f), CircleShape)
                    .semantics { role = Role.Button }
                    .clickable(role = Role.Button, onClick = onAction)
                    .padding(horizontal = 22.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                )
            }
        }
    }
}

private fun buildTimestampAnnotatedText(text: String, accent: Color): AnnotatedString {
    val timestamps = parseCommentTimestamps(text)
    if (timestamps.isEmpty()) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text)
        timestamps.forEach { ts ->
            addStyle(
                style = SpanStyle(
                    color = accent,
                    fontWeight = FontWeight.SemiBold,
                ),
                start = ts.range.first,
                end = ts.range.last + 1,
            )
        }
    }
}
