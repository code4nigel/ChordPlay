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

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import com.music.bitchord.data.model.CARD_ART_PX
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.settings.SPEED_DIAL_SLOT_LUCKY
import com.music.bitchord.data.settings.SpeedDialLayoutMode
import com.music.bitchord.data.settings.SpeedDialTileStyle
import com.music.bitchord.data.settings.YourSpaceDialTab
import com.music.bitchord.data.settings.computeDialSlots
import com.music.bitchord.data.settings.speedDialStableId
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.customize_your_space
import com.music.bitchord.sharedui.resources.your_space
import com.music.bitchord.sharedui.resources.your_space_artists_empty
import com.music.bitchord.sharedui.resources.your_space_mixes_empty
import com.music.bitchord.sharedui.resources.your_space_tab_artists
import com.music.bitchord.sharedui.resources.your_space_tab_mixes
import com.music.bitchord.sharedui.resources.your_space_tab_space
import com.music.bitchord.ui.AppUi
import com.music.bitchord.ui.chromeSurfaceModifier
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.player.PlayerPlatform
import com.music.bitchord.ui.screens.CompactTrackRow
import com.music.bitchord.ui.theme.ArtworkPalette
import com.music.bitchord.ui.theme.rememberArtworkPalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.math.sin

private const val ARTWORK_COLUMNS = 3
private val ARTWORK_GAP = 8.dp
private val EDGE_PAGE_ZONE = 36.dp

private const val SWIPE_TILT_PER_PAGE_SPEED = 4.5f
private const val SWIPE_TILT_MAX_DEGREES = 10f
private const val SWIPE_TILT_CAMERA_DISTANCE = 16f

private const val ART_WIPE_MS = 850
private const val ART_WIPE_FEATHER = 0.25f

private const val WIGGLE_SHRINK = 0.05f
private const val WIGGLE_DEGREES = 1.4f
private const val WIGGLE_SPEED = 18f
private const val WIGGLE_TAU = 6.2831855f
private const val WIGGLE_DIM = 0.48f

/**
 * Section header for Your Space: title and an Apple-style frosted glass squircle capsule
 * containing the 3-dot Customize trigger and layout switcher.
 */
@Composable
fun SpeedDialSectionHeader(
    layoutMode: SpeedDialLayoutMode,
    onToggleLayoutMode: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenCustomize: (() -> Unit)? = null,
) {
    val haptics = rememberHaptics()
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val glassDensity = LocalFrostedGlassDensity.current
    val capsuleShape = remember { SquirclePillShape() }
    val reduceAnimation by PlayerPlatform.host.settings.reduceAnimation.collectAsStateWithLifecycle()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PAGE_GUTTER, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(Res.string.your_space),
            style = MaterialTheme.typography.headlineMedium.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
            ),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier.height(48.dp),
            contentAlignment = Alignment.Center,
        ) {
            val headerCapsuleMod = AppUi.hostOrNull?.chromeSurfaceModifier(
                shape = CircleShape,
                isContainer = true,
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .padding(vertical = 5.dp)
                    .then(
                        headerCapsuleMod ?: Modifier.frostedGlassFill(
                            tint = frostedTrackTint(isDark, glassDensity * 0.72f),
                            shape = capsuleShape,
                            dark = isDark,
                        ),
                    ),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 2.dp),
            ) {
                if (onOpenCustomize != null) {
                    val customizeLabel = stringResource(Res.string.customize_your_space)
                    val customizeInteraction = remember { MutableInteractionSource() }
                    val customizePressed by customizeInteraction.collectIsPressedAsState()
                    val customizeScale by animateFloatAsState(
                        targetValue = if (customizePressed && !reduceAnimation) 0.90f else 1f,
                        animationSpec = if (reduceAnimation) snap() else spring(dampingRatio = 0.75f, stiffness = 700f),
                        label = "customizePillScale",
                    )
                    Box(
                        modifier = Modifier
                            .size(width = 42.dp, height = 48.dp)
                            .semantics { contentDescription = customizeLabel }
                            .clickable(
                                interactionSource = customizeInteraction,
                                indication = null,
                                role = Role.Button,
                            ) {
                                haptics.play(Haptic.Tap)
                                onOpenCustomize()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreHoriz,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                            modifier = Modifier
                                .size(19.dp)
                                .graphicsLayer {
                                    scaleX = customizeScale
                                    scaleY = customizeScale
                                },
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(0.5.dp)
                            .height(16.dp)
                            .background((if (isDark) Color.White else Color.Black).copy(alpha = 0.14f)),
                    )
                }
                val layoutLabel = "Switch layout: ${layoutMode.label}"
                val layoutInteraction = remember { MutableInteractionSource() }
                val layoutPressed by layoutInteraction.collectIsPressedAsState()
                val layoutScale by animateFloatAsState(
                    targetValue = if (layoutPressed && !reduceAnimation) 0.90f else 1f,
                    animationSpec = if (reduceAnimation) snap() else spring(dampingRatio = 0.75f, stiffness = 700f),
                    label = "layoutPillScale",
                )
                val icon = when (layoutMode) {
                    SpeedDialLayoutMode.TWO_BY_FOUR -> BitChordIcons.GridView
                    SpeedDialLayoutMode.THREE_BY_THREE -> Icons.Rounded.Apps
                    SpeedDialLayoutMode.ONE_BY_FOUR_LIST -> BitChordIcons.ListView
                }
                Box(
                    modifier = Modifier
                        .size(width = 42.dp, height = 48.dp)
                        .semantics { contentDescription = layoutLabel }
                        .clickable(
                            interactionSource = layoutInteraction,
                            indication = null,
                            role = Role.Button,
                        ) {
                            haptics.play(Haptic.Tap)
                            onToggleLayoutMode()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                        modifier = Modifier
                            .size(19.dp)
                            .graphicsLayer {
                                scaleX = layoutScale
                                scaleY = layoutScale
                            },
                    )
                }
            }
        }
    }
}

/**
 * Adaptive Speed Dial / Your Space host supporting:
 * - Multi-dial horizontal swipe (`Space`, `Mixes`, optional `Artists`)
 * - Full-bleed 3-column square artwork grid (`3×3`) with selectable edge treatments,
 *   drag-to-reorder pins, velocity-reactive swipe tilt, staggered diagonal entrance, smooth art
 *   wipe, and ChordPlay's original **Chord Wave** discovery animation
 * - Unified `2×4` compact cards and `1×4` horizontal track list modes
 */
@Composable
fun HomeSpeedDial(
    items: List<ShelfItem>,
    pinnedIds: Set<String>,
    currentSong: Song?,
    isPlaying: Boolean,
    onItemClick: (ShelfItem) -> Unit,
    onLuckyDialClick: () -> Unit,
    modifier: Modifier = Modifier,
    layoutMode: SpeedDialLayoutMode = SpeedDialLayoutMode.THREE_BY_THREE,
    onItemLongPress: ((ShelfItem) -> Unit)? = null,
    onPlayMixClick: ((ShelfItem) -> Unit)? = null,
    mixesItems: List<ShelfItem>? = null,
    artistItems: List<ShelfItem> = emptyList(),
    activeTab: YourSpaceDialTab = YourSpaceDialTab.SPACE,
    onTabChange: (YourSpaceDialTab) -> Unit = {},
    savedPage: Int = 0,
    onPageChange: (Int) -> Unit = {},
    onLuckyDialRoll: ((onLanded: () -> Unit) -> Unit)? = null,
    onReorderPinned: ((List<ShelfItem>) -> Unit)? = null,
) {
    val showMixes by AppUi.host.speedDialShowMixes.collectAsStateWithLifecycle()
    val showArtists by AppUi.host.speedDialShowArtists.collectAsStateWithLifecycle()
    val showChordWave by AppUi.host.speedDialShowChordWave.collectAsStateWithLifecycle()
    val tileStyle by AppUi.host.speedDialTileStyle.collectAsStateWithLifecycle()
    val showLabels by AppUi.host.speedDialShowLabels.collectAsStateWithLifecycle()
    val labelOverrides by AppUi.host.speedDialLabelOverrides.collectAsStateWithLifecycle()
    val showPinBadge by AppUi.host.speedDialShowPinBadge.collectAsStateWithLifecycle()
    val reduceAnimation by PlayerPlatform.host.settings.reduceAnimation.collectAsStateWithLifecycle()
    val disableInfiniteLoops by PlayerPlatform.host.settings.disableInfiniteLoops.collectAsStateWithLifecycle()

    val tabs = remember(showMixes, showArtists) {
        buildList {
            add(YourSpaceDialTab.SPACE)
            if (showMixes) add(YourSpaceDialTab.MIXES)
            if (showArtists) add(YourSpaceDialTab.ARTISTS)
        }
    }

    if (items.isEmpty() && !showMixes && !showArtists) return

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val isDynamicTheme by AppUi.host.isDynamicTheme.collectAsStateWithLifecycle()
    val colorScheme = MaterialTheme.colorScheme
    val themePalette = remember(colorScheme) {
        ArtworkPalette(
            background = colorScheme.background,
            wash = colorScheme.surface,
            elevated = colorScheme.surfaceVariant,
            accent = colorScheme.primary,
            onBackground = colorScheme.onBackground,
            onBackgroundVariant = colorScheme.onSurfaceVariant,
            divider = colorScheme.outline,
        )
    }
    val activePalette = if (isDynamicTheme) {
        rememberArtworkPalette(
            imageUrl = currentSong?.thumbnailUrl,
            dark = isDark,
        )
    } else {
        themePalette
    }

    val rollHandler: (onLanded: () -> Unit) -> Unit = remember(onLuckyDialRoll, onLuckyDialClick) {
        { onLanded ->
            if (onLuckyDialRoll != null) {
                onLuckyDialRoll(onLanded)
            } else {
                onLuckyDialClick()
                onLanded()
            }
        }
    }

    val spacePinnedIds = remember(pinnedIds) {
        pinnedIds.mapTo(HashSet()) { it.removePrefix("VL") } + pinnedIds
    }

    if (layoutMode == SpeedDialLayoutMode.ONE_BY_FOUR_LIST) {
        HomeSpeedDialListPager(
            tabs = tabs,
            spaceItems = items,
            mixesItems = mixesItems,
            artistItems = artistItems,
            pinnedIds = spacePinnedIds,
            currentSong = currentSong,
            isPlaying = isPlaying,
            palette = activePalette,
            showPinBadge = showPinBadge,
            showChordWave = showChordWave,
            reduceAnimation = reduceAnimation,
            activeTab = activeTab,
            onTabChange = onTabChange,
            onItemClick = onItemClick,
            onItemLongPress = onItemLongPress,
            onLuckyDialRoll = rollHandler,
            modifier = modifier,
        )
        return
    }

    HomeSpeedDialUnifiedPager(
        tabs = tabs,
        spaceItems = items,
        mixesItems = mixesItems,
        artistItems = artistItems,
        pinnedIds = spacePinnedIds,
        currentSong = currentSong,
        isPlaying = isPlaying,
        palette = activePalette,
        layoutMode = layoutMode,
        tileStyle = tileStyle,
        showLabels = showLabels,
        labelOverrides = labelOverrides,
        showPinBadge = showPinBadge,
        showChordWave = showChordWave,
        reduceAnimation = reduceAnimation,
        disableInfiniteLoops = disableInfiniteLoops,
        savedPage = savedPage,
        onPageChange = onPageChange,
        onTabChange = onTabChange,
        onItemClick = onItemClick,
        onItemLongPress = onItemLongPress,
        onPlayMixClick = onPlayMixClick,
        onLuckyDialRoll = rollHandler,
        onReorderPinned = onReorderPinned,
        modifier = modifier,
    )
}

private const val MAX_NORMAL_DIAL_PAGES = 3

private sealed class DialPageSpec(
    val tab: YourSpaceDialTab,
    val localPage: Int,
    val key: String,
) {
    class ArtworkPage(
        tab: YourSpaceDialTab,
        localPage: Int,
        val slots: IntArray,
        val showMixBadge: Boolean,
        val isArtistDial: Boolean,
        val canReorderPins: Boolean,
    ) : DialPageSpec(tab, localPage, "${tab.name}:art:$localPage")

    class CardsPage(
        tab: YourSpaceDialTab,
        localPage: Int,
        val entries: List<ShelfItem?>,
        val forceMixStyle: Boolean,
    ) : DialPageSpec(tab, localPage, "${tab.name}:cards:$localPage")

    class SkeletonPage(
        tab: YourSpaceDialTab,
        val isTwoByFour: Boolean,
    ) : DialPageSpec(tab, 0, "${tab.name}:skeleton")

    class EmptyPage(
        tab: YourSpaceDialTab,
        val isMixes: Boolean,
    ) : DialPageSpec(tab, 0, "${tab.name}:empty")
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeSpeedDialUnifiedPager(
    tabs: List<YourSpaceDialTab>,
    spaceItems: List<ShelfItem>,
    mixesItems: List<ShelfItem>?,
    artistItems: List<ShelfItem>,
    pinnedIds: Set<String>,
    currentSong: Song?,
    isPlaying: Boolean,
    palette: ArtworkPalette,
    layoutMode: SpeedDialLayoutMode,
    tileStyle: SpeedDialTileStyle,
    showLabels: Boolean,
    labelOverrides: Set<String>,
    showPinBadge: Boolean,
    showChordWave: Boolean,
    reduceAnimation: Boolean,
    disableInfiniteLoops: Boolean = reduceAnimation,
    savedPage: Int,
    onPageChange: (Int) -> Unit,
    onTabChange: (YourSpaceDialTab) -> Unit,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: ((ShelfItem) -> Unit)?,
    onPlayMixClick: ((ShelfItem) -> Unit)?,
    onLuckyDialRoll: (onLanded: () -> Unit) -> Unit,
    onReorderPinned: ((List<ShelfItem>) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val rows = layoutMode.gridRows
    val artworkPerPage = ARTWORK_COLUMNS * rows
    val spacePinnedTotal = remember(spaceItems, pinnedIds) {
        spaceItems.takeWhile { it.speedDialStableId() in pinnedIds }.size
    }
    val maxSpaceItems = remember(layoutMode, showChordWave, spacePinnedTotal) {
        val normalCap = when (layoutMode) {
            SpeedDialLayoutMode.THREE_BY_THREE ->
                MAX_NORMAL_DIAL_PAGES * artworkPerPage - if (showChordWave) 1 else 0
            SpeedDialLayoutMode.TWO_BY_FOUR ->
                MAX_NORMAL_DIAL_PAGES * 8 - if (showChordWave) 1 else 0
            SpeedDialLayoutMode.ONE_BY_FOUR_LIST -> 12
        }
        normalCap.coerceAtLeast(spacePinnedTotal)
    }
    val cappedSpaceItems = remember(spaceItems, maxSpaceItems) {
        spaceItems.take(maxSpaceItems)
    }

    var spaceOrder by remember(cappedSpaceItems) { mutableStateOf(cappedSpaceItems) }
    val spacePinnedCount = remember(spaceOrder, pinnedIds) {
        spaceOrder.takeWhile { it.speedDialStableId() in pinnedIds }.size
    }

    val pages = remember(
        tabs,
        spaceOrder,
        spacePinnedCount,
        mixesItems,
        artistItems,
        layoutMode,
        showChordWave,
    ) {
        buildUnifiedDialPages(
            tabs = tabs,
            spaceItems = spaceOrder,
            spacePinnedCount = spacePinnedCount,
            mixesItems = mixesItems,
            artistItems = artistItems,
            layoutMode = layoutMode,
            artworkPerPage = artworkPerPage,
            showChordWave = showChordWave,
        )
    }

    if (pages.isEmpty()) return

    val spacePageCount = remember(pages) {
        pages.count { it.tab == YourSpaceDialTab.SPACE }
    }

    val pagerState = rememberPagerState(
        initialPage = savedPage.coerceIn(0, (pages.size - 1).coerceAtLeast(0)),
        pageCount = { pages.size },
    )
    var pendingRestorePage by remember {
        mutableStateOf(savedPage.takeIf { it > (pages.size - 1).coerceAtLeast(0) })
    }
    LaunchedEffect(pages.size) {
        val target = pendingRestorePage
        if (target != null && target in pages.indices) {
            pendingRestorePage = null
            pagerState.scrollToPage(target)
        } else if (pages.isNotEmpty() && pagerState.currentPage >= pages.size) {
            pagerState.scrollToPage(pages.lastIndex)
        }
    }
    LaunchedEffect(pagerState, pages) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { pageIdx ->
                if (pendingRestorePage != null) return@collect
                onPageChange(pageIdx)
                pages.getOrNull(pageIdx)?.tab?.let(onTabChange)
            }
    }

    val swipeTilt = rememberSwipeTilt(pagerState, reduceAnimation || disableInfiniteLoops)

    val latestPages by rememberUpdatedState(pages)
    val latestSpaceOrder by rememberUpdatedState(spaceOrder)
    val latestCappedSpaceItems by rememberUpdatedState(cappedSpaceItems)
    val latestSpacePinnedCount by rememberUpdatedState(spacePinnedCount)
    val latestSpacePageCount by rememberUpdatedState(spacePageCount)
    val latestReorder by rememberUpdatedState(onReorderPinned)
    val latestMenu by rememberUpdatedState(onItemLongPress)

    var dragId by remember { mutableStateOf<String?>(null) }
    var dragPos by remember { mutableStateOf(Offset.Zero) }
    var grab by remember { mutableStateOf(Offset.Zero) }
    var edge by remember { mutableIntStateOf(0) }

    val isReordering = dragId != null
    val wiggleLevel by animateFloatAsState(
        targetValue = if (isReordering && !reduceAnimation) 1f else 0f,
        animationSpec = tween(200),
        label = "artworkWiggle",
    )
    var wiggleClock by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isReordering, reduceAnimation) {
        if (!isReordering || reduceAnimation) return@LaunchedEffect
        val start = withFrameMillis { it }
        while (true) {
            withFrameMillis { wiggleClock = (it - start) / 1000f }
        }
    }

    LaunchedEffect(edge, dragId) {
        if (dragId == null || edge == 0) return@LaunchedEffect
        while (true) {
            delay(550L)
            val maxSpacePage = (latestSpacePageCount - 1).coerceAtLeast(0)
            val target = (pagerState.currentPage + edge).coerceIn(0, maxSpacePage)
            if (target != pagerState.currentPage) {
                pagerState.animateScrollToPage(target)
            }
            delay(380L)
        }
    }

    val enteredIds = remember { HashSet<String>() }
    val artLoaded = remember(cappedSpaceItems, mixesItems, artistItems) {
        mutableStateMapOf<String, Boolean>()
    }
    val pageHeights = remember { mutableStateMapOf<String, Int>() }
    val density = LocalDensity.current
    val haptics = rememberHaptics()
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val contentWidth = maxWidth - PAGE_GUTTER * 2
            val tileSide = ((contentWidth - ARTWORK_GAP * (ARTWORK_COLUMNS - 1)) / ARTWORK_COLUMNS).coerceAtLeast(64.dp)

            val tilePx = with(density) { tileSide.toPx() }
            val gapPx = with(density) { ARTWORK_GAP.toPx() }
            val gutterPx = with(density) { PAGE_GUTTER.toPx() }
            val widthPx = with(density) { maxWidth.toPx() }
            val edgePx = with(density) { EDGE_PAGE_ZONE.toPx() }

            fun cellOrigin(cell: Int) = Offset(
                (cell % ARTWORK_COLUMNS) * (tilePx + gapPx),
                (cell / ARTWORK_COLUMNS) * (tilePx + gapPx),
            )

            fun hitSpaceCell(pos: Offset, pageIdx: Int): Pair<DialPageSpec.ArtworkPage, Int>? {
                val spec = latestPages.getOrNull(pageIdx) as? DialPageSpec.ArtworkPage ?: return null
                if (!spec.canReorderPins) return null
                val x = pos.x - gutterPx
                val col = floor(x / (tilePx + gapPx)).toInt()
                val row = floor(pos.y / (tilePx + gapPx)).toInt()
                if (col !in 0 until ARTWORK_COLUMNS || row !in 0 until rows) return null
                if (x - col * (tilePx + gapPx) > tilePx || pos.y - row * (tilePx + gapPx) > tilePx) return null
                val cell = row * ARTWORK_COLUMNS + col
                return (spec to cell).takeIf { cell in spec.slots.indices && spec.slots[cell] >= 0 }
            }

            fun targetOrderForCell(targetLocalCell: Int, targetPageIdx: Int): Int {
                val targetSpec = latestPages.getOrNull(targetPageIdx) as? DialPageSpec.ArtworkPage ?: return 0
                val direct = targetSpec.slots.getOrNull(targetLocalCell)?.takeIf { it >= 0 }
                if (direct != null) return direct
                var count = 0
                for (p in 0..targetPageIdx) {
                    val pageSpec = latestPages.getOrNull(p) as? DialPageSpec.ArtworkPage ?: continue
                    val limit = if (p == targetPageIdx) targetLocalCell.coerceAtMost(pageSpec.slots.size) else pageSpec.slots.size
                    for (c in 0 until limit) {
                        if (pageSpec.slots[c] >= 0) count++
                    }
                }
                return count
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(layoutMode, rows, tilePx, gapPx, gutterPx) {
                        if (layoutMode != SpeedDialLayoutMode.THREE_BY_THREE) return@pointerInput
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            val endedEarly = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                var done = false
                                while (!done) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                    done = change == null || change.changedToUp() ||
                                        event.changes.size > 1 ||
                                        (change.position - down.position).getDistance() > viewConfiguration.touchSlop
                                }
                                true
                            }
                            if (endedEarly != null) return@awaitEachGesture

                            val startPage = pagerState.currentPage
                            val (spec, cell) = hitSpaceCell(down.position, startPage) ?: return@awaitEachGesture
                            val orderIdx = spec.slots[cell]
                            val reorderCallback = latestReorder ?: return@awaitEachGesture
                            if (orderIdx < 0 || orderIdx >= latestSpacePinnedCount) return@awaitEachGesture

                            val heldItem = latestSpaceOrder.getOrNull(orderIdx) ?: return@awaitEachGesture
                            val heldId = heldItem.speedDialStableId()
                            haptics.play(Haptic.Select)
                            dragId = heldId
                            dragPos = down.position
                            grab = down.position - cellOrigin(cell) - Offset(gutterPx, 0f)

                            var moved = false
                            var committed = false
                            try {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    val lifted = !change.pressed
                                    change.consume()
                                    if (lifted) {
                                        committed = true
                                        if (moved) {
                                            haptics.play(Haptic.Select)
                                            reorderCallback(latestSpaceOrder.take(latestSpacePinnedCount))
                                        } else {
                                            latestMenu?.invoke(heldItem)
                                        }
                                        break
                                    }
                                    dragPos = change.position
                                    if (!moved && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                        moved = true
                                    }
                                    val curPage = pagerState.currentPage
                                    if (moved && !pagerState.isScrollInProgress && latestPages.getOrNull(curPage)?.tab == YourSpaceDialTab.SPACE) {
                                        val x = dragPos.x - gutterPx
                                        val col = floor(x / (tilePx + gapPx)).toInt().coerceIn(0, ARTWORK_COLUMNS - 1)
                                        val row = floor(dragPos.y / (tilePx + gapPx)).toInt().coerceIn(0, rows - 1)
                                        val targetCell = row * ARTWORK_COLUMNS + col
                                        val targetOrder = targetOrderForCell(targetCell, curPage)
                                            .coerceIn(0, (latestSpacePinnedCount - 1).coerceAtLeast(0))
                                        val currentIdx = latestSpaceOrder.indexOfFirst { it.speedDialStableId() == heldId }
                                        if (currentIdx >= 0 && targetOrder != currentIdx) {
                                            spaceOrder = latestSpaceOrder.toMutableList().apply {
                                                add(targetOrder, removeAt(currentIdx))
                                            }
                                            haptics.play(Haptic.Tick)
                                        }
                                    }
                                    edge = when {
                                        !moved -> 0
                                        dragPos.x < edgePx -> -1
                                        dragPos.x > widthPx - edgePx -> 1
                                        else -> 0
                                    }
                                }
                            } finally {
                                if (!committed) spaceOrder = latestCappedSpaceItems
                                dragId = null
                                edge = 0
                            }
                        }
                    },
            ) {
                HorizontalPager(
                    state = pagerState,
                    pageSpacing = 12.dp,
                    contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
                    verticalAlignment = Alignment.Top,
                    beyondViewportPageCount = 1,
                    userScrollEnabled = dragId == null,
                    key = { index -> pages.getOrNull(index)?.key ?: "dial_fallback_$index" },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clipToBounds()
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            val maxIdx = (pages.lastIndex).coerceAtLeast(0)
                            val pageFloat = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                                .coerceIn(0f, maxIdx.toFloat())
                            val fromIdx = floor(pageFloat).toInt().coerceIn(0, maxIdx)
                            val toIdx = ceil(pageFloat).toInt().coerceIn(0, maxIdx)
                            val frac = pageFloat - fromIdx
                            val fromH = pages.getOrNull(fromIdx)?.let { pageHeights[it.key] }
                            val toH = pages.getOrNull(toIdx)?.let { pageHeights[it.key] }
                            val targetH = when {
                                fromH != null && toH != null -> (fromH + (toH - fromH) * frac).roundToInt()
                                fromH != null -> fromH
                                else -> placeable.height
                            }.coerceIn(0, constraints.maxHeight)
                            layout(placeable.width, targetH) {
                                placeable.placeRelative(0, 0)
                            }
                        },
                ) { pageIndex ->
                    val spec = pages.getOrNull(pageIndex) ?: return@HorizontalPager
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onSizeChanged { size ->
                                if (size.height > 0 && pageHeights[spec.key] != size.height) {
                                    pageHeights[spec.key] = size.height
                                }
                            },
                    ) {
                        when (spec) {
                            is DialPageSpec.ArtworkPage -> {
                                val pageItems = when (spec.tab) {
                                    YourSpaceDialTab.SPACE -> spaceOrder
                                    YourSpaceDialTab.MIXES -> mixesItems.orEmpty()
                                    YourSpaceDialTab.ARTISTS -> artistItems
                                }
                                val gridHeight = tileSide * rows + ARTWORK_GAP * (rows - 1)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(gridHeight),
                                ) {
                                    for (cell in 0 until artworkPerPage) {
                                        val slotVal = spec.slots.getOrElse(cell) { -1 }
                                        if (slotVal == -1) continue

                                        val origin = cellOrigin(cell)
                                        if (slotVal == SPEED_DIAL_SLOT_LUCKY) {
                                            val entering = remember("lucky_wave") {
                                                enteredIds.add("lucky_wave") && pageIndex == pagerState.currentPage && !reduceAnimation
                                            }
                                            val appear = remember { Animatable(if (entering) 0f else 1f) }
                                            LaunchedEffect(appear) {
                                                if (appear.value >= 1f) return@LaunchedEffect
                                                delay((cell / ARTWORK_COLUMNS + cell % ARTWORK_COLUMNS) * 40L)
                                                appear.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
                                            }
                                            ChordWaveArtworkTile(
                                                palette = palette,
                                                tileStyle = tileStyle,
                                                showLabel = showLabels,
                                                reduceAnimation = reduceAnimation,
                                                onRoll = onLuckyDialRoll,
                                                artworkUrl = currentSong?.thumbnailUrl,
                                                isPlaying = isPlaying,
                                                dim = { if (isReordering) WIGGLE_DIM * wiggleLevel else 0f },
                                                modifier = Modifier
                                                    .offset { IntOffset(origin.x.roundToInt(), origin.y.roundToInt()) }
                                                    .size(tileSide)
                                                    .graphicsLayer {
                                                        val s = if (entering) 0.93f + 0.07f * appear.value else 1f
                                                        scaleX = s
                                                        scaleY = s
                                                        alpha = appear.value.coerceIn(0f, 1f)
                                                        rotationY = swipeTilt.value
                                                        cameraDistance = SWIPE_TILT_CAMERA_DISTANCE * this.density
                                                    },
                                            )
                                            continue
                                        }

                                        val item = pageItems.getOrNull(slotVal) ?: continue
                                        val id = item.speedDialStableId()
                                        key("${spec.tab.name}:$id") {
                                            val targetOrigin = origin.let { IntOffset(it.x.roundToInt(), it.y.roundToInt()) }
                                            val animatedOffset by animateIntOffsetAsState(
                                                targetValue = targetOrigin,
                                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                                label = "dialArtworkOffset",
                                            )

                                            val enterKey = "${spec.tab.name}:$id"
                                            val entering = remember(enterKey) {
                                                enteredIds.add(enterKey) && pageIndex == pagerState.currentPage && !reduceAnimation
                                            }
                                            val appear = remember(enterKey) { Animatable(if (entering) 0f else 1f) }
                                            LaunchedEffect(appear) {
                                                if (appear.value >= 1f) return@LaunchedEffect
                                                withTimeoutOrNull(450L) {
                                                    snapshotFlow { artLoaded[enterKey] == true }.first { it }
                                                }
                                                delay((cell / ARTWORK_COLUMNS + cell % ARTWORK_COLUMNS) * 40L)
                                                appear.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
                                            }

                                            val isPinned = id in pinnedIds
                                            val phase = remember(id) { (id.hashCode() and 0xFFFF) / 65535f * WIGGLE_TAU }

                                            ArtworkSpeedDialTile(
                                                item = item,
                                                palette = palette,
                                                tileStyle = tileStyle,
                                                isPinned = isPinned && showPinBadge,
                                                isCurrent = isItemCurrent(item, currentSong),
                                                isPlaying = isPlaying,
                                                showLabel = showLabels != (id in labelOverrides),
                                                showMixBadge = spec.showMixBadge,
                                                isArtistTile = spec.isArtistDial || item.detectType() == SpeedDialItemType.ARTIST,
                                                reduceAnimation = reduceAnimation,
                                                onArtLoaded = { artLoaded[enterKey] = true },
                                                dim = {
                                                    if (isReordering && (!spec.canReorderPins || !isPinned)) {
                                                        WIGGLE_DIM * wiggleLevel
                                                    } else {
                                                        0f
                                                    }
                                                },
                                                onClick = { onItemClick(item) },
                                                onLongPress = if (spec.canReorderPins && onReorderPinned != null && isPinned) {
                                                    null
                                                } else {
                                                    onItemLongPress?.let { { it(item) } }
                                                },
                                                modifier = Modifier
                                                    .offset { animatedOffset }
                                                    .size(tileSide)
                                                    .graphicsLayer {
                                                        val shown = appear.value
                                                        var s = if (entering) 0.93f + 0.07f * shown else 1f
                                                        val w = wiggleLevel
                                                        if (w > 0f && spec.canReorderPins && isPinned) {
                                                            s *= 1f - WIGGLE_SHRINK * w
                                                            rotationZ = sin(wiggleClock * WIGGLE_SPEED + phase) * WIGGLE_DEGREES * w
                                                        } else {
                                                            rotationZ = 0f
                                                        }
                                                        scaleX = s
                                                        scaleY = s
                                                        alpha = if (dragId == id && spec.canReorderPins) 0f else shown.coerceIn(0f, 1f)
                                                        rotationY = swipeTilt.value
                                                        cameraDistance = SWIPE_TILT_CAMERA_DISTANCE * this.density
                                                    },
                                            )
                                        }
                                    }
                                }
                            }

                            is DialPageSpec.CardsPage -> {
                                CardsPageContent(
                                    entries = spec.entries,
                                    pinnedIds = pinnedIds,
                                    showPinBadge = showPinBadge,
                                    forceMixStyle = spec.forceMixStyle,
                                    currentSong = currentSong,
                                    isPlaying = isPlaying,
                                    palette = palette,
                                    isDark = isDark,
                                    reduceAnimation = reduceAnimation,
                                    onItemClick = onItemClick,
                                    onItemLongPress = onItemLongPress,
                                    onPlayMixClick = onPlayMixClick,
                                    onLuckyDialRoll = onLuckyDialRoll,
                                )
                            }

                            is DialPageSpec.SkeletonPage -> {
                                if (spec.isTwoByFour) {
                                    TwoByFourDialSkeletonGrid(horizontalPadding = 0.dp)
                                } else {
                                    ArtworkDialSkeletonGrid(rows = rows, horizontalPadding = 0.dp)
                                }
                            }

                            is DialPageSpec.EmptyPage -> {
                                EmptyDialNotice(
                                    message = stringResource(
                                        if (spec.isMixes) Res.string.your_space_mixes_empty
                                        else Res.string.your_space_artists_empty,
                                    ),
                                    horizontalPadding = 0.dp,
                                )
                            }
                        }
                    }
                }

                // Floating lifted tile following pointer while dragging a pinned 3×3 item
                val liftedId = dragId
                if (liftedId != null && layoutMode == SpeedDialLayoutMode.THREE_BY_THREE) {
                    spaceOrder.firstOrNull { it.speedDialStableId() == liftedId }?.let { draggedItem ->
                        ArtworkSpeedDialTile(
                            item = draggedItem,
                            palette = palette,
                            tileStyle = tileStyle,
                            isPinned = showPinBadge,
                            isCurrent = false,
                            isPlaying = false,
                            showLabel = showLabels != (liftedId in labelOverrides),
                            showMixBadge = false,
                            isArtistTile = draggedItem.detectType() == SpeedDialItemType.ARTIST,
                            reduceAnimation = reduceAnimation,
                            onClick = {},
                            onLongPress = null,
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        (dragPos.x - grab.x).roundToInt(),
                                        (dragPos.y - grab.y).roundToInt(),
                                    )
                                }
                                .size(tileSide)
                                .graphicsLayer {
                                    scaleX = 1.07f
                                    scaleY = 1.07f
                                }
                                .shadow(14.dp, SmoothCornerShape(14.dp)),
                        )
                    }
                }
            }
        }

        val spaceTabLabel = stringResource(Res.string.your_space_tab_space)
        val mixesTabLabel = stringResource(Res.string.your_space_tab_mixes)
        val artistsTabLabel = stringResource(Res.string.your_space_tab_artists)
        val pageLabels = remember(pages, spaceTabLabel, mixesTabLabel, artistsTabLabel) {
            val countsByTab = pages.groupingBy { it.tab }.eachCount()
            pages.map { spec ->
                val base = when (spec.tab) {
                    YourSpaceDialTab.SPACE -> spaceTabLabel
                    YourSpaceDialTab.MIXES -> mixesTabLabel
                    YourSpaceDialTab.ARTISTS -> artistsTabLabel
                }
                if ((countsByTab[spec.tab] ?: 0) > 1) "$base ${spec.localPage + 1}" else base
            }
        }

        SpeedDialMorphDots(
            pagerState = pagerState,
            accent = palette.accent,
            reduceAnimation = reduceAnimation,
            pageLabels = pageLabels,
        )
    }
}

private fun buildUnifiedDialPages(
    tabs: List<YourSpaceDialTab>,
    spaceItems: List<ShelfItem>,
    spacePinnedCount: Int,
    mixesItems: List<ShelfItem>?,
    artistItems: List<ShelfItem>,
    layoutMode: SpeedDialLayoutMode,
    artworkPerPage: Int,
    showChordWave: Boolean,
): List<DialPageSpec> = buildList {
    tabs.forEach { tab ->
        when (tab) {
            YourSpaceDialTab.SPACE -> {
                if (spaceItems.isEmpty()) return@forEach
                when (layoutMode) {
                    SpeedDialLayoutMode.THREE_BY_THREE -> {
                        val slots = computeDialSlots(
                            itemCount = spaceItems.size,
                            pinnedCount = spacePinnedCount,
                            perPage = artworkPerPage,
                            includeLucky = showChordWave,
                        )
                        val count = (slots.size / artworkPerPage).coerceAtLeast(1)
                        for (p in 0 until count) {
                            add(
                                DialPageSpec.ArtworkPage(
                                    tab = tab,
                                    localPage = p,
                                    slots = slots.sliceArray(p * artworkPerPage until (p + 1) * artworkPerPage),
                                    showMixBadge = false,
                                    isArtistDial = false,
                                    canReorderPins = true,
                                ),
                            )
                        }
                    }

                    SpeedDialLayoutMode.TWO_BY_FOUR -> {
                        val page1Limit = if (showChordWave) 7 else 8
                        val page1Entries = buildList<ShelfItem?> {
                            addAll(spaceItems.take(page1Limit))
                            if (showChordWave) add(null)
                        }
                        add(
                            DialPageSpec.CardsPage(
                                tab = tab,
                                localPage = 0,
                                entries = page1Entries,
                                forceMixStyle = false,
                            ),
                        )
                        spaceItems.drop(page1Limit).chunked(8).forEachIndexed { idx, chunk ->
                            add(
                                DialPageSpec.CardsPage(
                                    tab = tab,
                                    localPage = idx + 1,
                                    entries = chunk,
                                    forceMixStyle = false,
                                ),
                            )
                        }
                    }

                    SpeedDialLayoutMode.ONE_BY_FOUR_LIST -> Unit
                }
            }

            YourSpaceDialTab.MIXES -> {
                val list = mixesItems
                when {
                    list == null -> add(DialPageSpec.SkeletonPage(tab, layoutMode == SpeedDialLayoutMode.TWO_BY_FOUR))
                    list.isEmpty() -> add(DialPageSpec.EmptyPage(tab, isMixes = true))
                    layoutMode == SpeedDialLayoutMode.THREE_BY_THREE -> {
                        val slots = computeDialSlots(
                            itemCount = list.size,
                            pinnedCount = 0,
                            perPage = artworkPerPage,
                            includeLucky = false,
                        )
                        val count = (slots.size / artworkPerPage).coerceAtLeast(1)
                        for (p in 0 until count) {
                            add(
                                DialPageSpec.ArtworkPage(
                                    tab = tab,
                                    localPage = p,
                                    slots = slots.sliceArray(p * artworkPerPage until (p + 1) * artworkPerPage),
                                    showMixBadge = true,
                                    isArtistDial = false,
                                    canReorderPins = false,
                                ),
                            )
                        }
                    }

                    layoutMode == SpeedDialLayoutMode.TWO_BY_FOUR -> {
                        list.take(MAX_NORMAL_DIAL_PAGES * 8).chunked(8).forEachIndexed { idx, chunk ->
                            add(
                                DialPageSpec.CardsPage(
                                    tab = tab,
                                    localPage = idx,
                                    entries = chunk,
                                    forceMixStyle = true,
                                ),
                            )
                        }
                    }

                    else -> Unit
                }
            }

            YourSpaceDialTab.ARTISTS -> {
                when {
                    artistItems.isEmpty() -> add(DialPageSpec.EmptyPage(tab, isMixes = false))
                    layoutMode == SpeedDialLayoutMode.THREE_BY_THREE -> {
                        val slots = computeDialSlots(
                            itemCount = artistItems.size,
                            pinnedCount = 0,
                            perPage = artworkPerPage,
                            includeLucky = false,
                        )
                        val count = (slots.size / artworkPerPage).coerceAtLeast(1)
                        for (p in 0 until count) {
                            add(
                                DialPageSpec.ArtworkPage(
                                    tab = tab,
                                    localPage = p,
                                    slots = slots.sliceArray(p * artworkPerPage until (p + 1) * artworkPerPage),
                                    showMixBadge = false,
                                    isArtistDial = true,
                                    canReorderPins = false,
                                ),
                            )
                        }
                    }

                    layoutMode == SpeedDialLayoutMode.TWO_BY_FOUR -> {
                        artistItems.take(MAX_NORMAL_DIAL_PAGES * 8).chunked(8).forEachIndexed { idx, chunk ->
                            add(
                                DialPageSpec.CardsPage(
                                    tab = tab,
                                    localPage = idx,
                                    entries = chunk,
                                    forceMixStyle = false,
                                ),
                            )
                        }
                    }

                    else -> Unit
                }
            }
        }
    }
}

@Composable
private fun CardsPageContent(
    entries: List<ShelfItem?>,
    pinnedIds: Set<String>,
    showPinBadge: Boolean,
    forceMixStyle: Boolean,
    currentSong: Song?,
    isPlaying: Boolean,
    palette: ArtworkPalette,
    isDark: Boolean,
    reduceAnimation: Boolean,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: ((ShelfItem) -> Unit)?,
    onPlayMixClick: ((ShelfItem) -> Unit)?,
    onLuckyDialRoll: (onLanded: () -> Unit) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val rows = entries.chunked(2)
        rows.forEachIndexed { rowIndex, pair ->
            val first = pair.getOrNull(0)
            val second = pair.getOrNull(1)
            val hasLucky = (first == null && rowIndex == rows.lastIndex) ||
                (pair.size == 2 && second == null)
            if (!hasLucky) {
                SpeedDialRow(
                    item1 = first,
                    item2 = second,
                    pinnedIds = pinnedIds,
                    showPinBadge = showPinBadge,
                    forceMixStyle = forceMixStyle,
                    currentSong = currentSong,
                    isPlaying = isPlaying,
                    palette = palette,
                    onItemClick = onItemClick,
                    onItemLongPress = onItemLongPress,
                    onPlayMixClick = onPlayMixClick,
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (first != null) {
                        val firstId = first.speedDialStableId()
                        SpeedDialTile(
                            item = first,
                            isPinned = showPinBadge && (firstId in pinnedIds || first.videoId in pinnedIds || first.browseId in pinnedIds),
                            isCurrent = isItemCurrent(first, currentSong),
                            isPlaying = isPlaying,
                            palette = palette,
                            forceMixStyle = forceMixStyle,
                            isCompact = false,
                            onItemClick = onItemClick,
                            onItemLongPress = onItemLongPress,
                            onPlayMixClick = onPlayMixClick,
                            modifier = Modifier.weight(1f),
                        )
                        ChordWaveCompactCard(
                            palette = palette,
                            isDark = isDark,
                            reduceAnimation = reduceAnimation,
                            onRoll = onLuckyDialRoll,
                            artworkUrl = currentSong?.thumbnailUrl,
                            isPlaying = isPlaying,
                            isCompact = false,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        ChordWaveCompactCard(
                            palette = palette,
                            isDark = isDark,
                            reduceAnimation = reduceAnimation,
                            onRoll = onLuckyDialRoll,
                            artworkUrl = currentSong?.thumbnailUrl,
                            isPlaying = isPlaying,
                            isCompact = false,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeSpeedDialListPager(
    tabs: List<YourSpaceDialTab>,
    spaceItems: List<ShelfItem>,
    mixesItems: List<ShelfItem>?,
    artistItems: List<ShelfItem>,
    pinnedIds: Set<String>,
    currentSong: Song?,
    isPlaying: Boolean,
    palette: ArtworkPalette,
    showPinBadge: Boolean,
    showChordWave: Boolean,
    reduceAnimation: Boolean,
    activeTab: YourSpaceDialTab,
    onTabChange: (YourSpaceDialTab) -> Unit,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: ((ShelfItem) -> Unit)?,
    onLuckyDialRoll: (onLanded: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (tabs.size == 1) {
        HomeSpeedDialList(
            items = spaceItems,
            pinnedIds = pinnedIds,
            showPinBadge = showPinBadge,
            currentSong = currentSong,
            isPlaying = isPlaying,
            palette = palette,
            showChordWave = showChordWave,
            reduceAnimation = reduceAnimation,
            onItemClick = onItemClick,
            onLuckyDialRoll = onLuckyDialRoll,
            onItemLongPress = onItemLongPress,
            modifier = modifier,
        )
        return
    }

    val outerPagerState = rememberPagerState(
        initialPage = tabs.indexOf(activeTab).coerceAtLeast(0),
        pageCount = { tabs.size },
    )
    LaunchedEffect(tabs.size) {
        if (tabs.isNotEmpty() && outerPagerState.currentPage >= tabs.size) {
            outerPagerState.scrollToPage(tabs.lastIndex)
        }
    }
    LaunchedEffect(outerPagerState, tabs) {
        snapshotFlow { outerPagerState.settledPage }
            .distinctUntilChanged()
            .collect { pageIdx ->
                tabs.getOrNull(pageIdx)?.let(onTabChange)
            }
    }

    val scope = rememberCoroutineScope()
    val minFlingPx = with(LocalDensity.current) { 320.dp.toPx() }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val handoff = remember(outerPagerState, scope, minFlingPx, rtl) {
        DialTabFlingHandoff(outerPagerState, scope, minFlingPx, rtl)
    }
    val tabHeights = remember { mutableStateMapOf<YourSpaceDialTab, Int>() }

    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalPager(
            state = outerPagerState,
            verticalAlignment = Alignment.Top,
            key = { index -> tabs.getOrNull(index)?.name ?: "dial_tab_fallback_$index" },
            beyondViewportPageCount = 1,
            modifier = Modifier
                .fillMaxWidth()
                .clipToBounds()
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    val maxIdx = tabs.lastIndex.coerceAtLeast(0)
                    val pageFloat = (outerPagerState.currentPage + outerPagerState.currentPageOffsetFraction)
                        .coerceIn(0f, maxIdx.toFloat())
                    val fromIdx = floor(pageFloat).toInt().coerceIn(0, maxIdx)
                    val toIdx = ceil(pageFloat).toInt().coerceIn(0, maxIdx)
                    val frac = pageFloat - fromIdx
                    val fromH = tabs.getOrNull(fromIdx)?.let { tabHeights[it] }
                    val toH = tabs.getOrNull(toIdx)?.let { tabHeights[it] }
                    val targetH = when {
                        fromH != null && toH != null -> (fromH + (toH - fromH) * frac).roundToInt()
                        fromH != null -> fromH
                        else -> placeable.height
                    }.coerceIn(0, constraints.maxHeight)
                    layout(placeable.width, targetH) {
                        placeable.placeRelative(0, 0)
                    }
                },
        ) { pageIndex ->
            val tab = tabs.getOrNull(pageIndex) ?: return@HorizontalPager
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .nestedScroll(handoff)
                    .onSizeChanged { size ->
                        if (size.height > 0 && tabHeights[tab] != size.height) {
                            tabHeights[tab] = size.height
                        }
                    },
            ) {
                when (tab) {
                    YourSpaceDialTab.SPACE -> HomeSpeedDialList(
                        items = spaceItems,
                        pinnedIds = pinnedIds,
                        showPinBadge = showPinBadge,
                        currentSong = currentSong,
                        isPlaying = isPlaying,
                        palette = palette,
                        showChordWave = showChordWave,
                        reduceAnimation = reduceAnimation,
                        onItemClick = onItemClick,
                        onLuckyDialRoll = onLuckyDialRoll,
                        onItemLongPress = onItemLongPress,
                    )
                    YourSpaceDialTab.MIXES -> when {
                        mixesItems == null -> ArtworkDialSkeletonGrid(rows = 3)
                        mixesItems.isEmpty() -> EmptyDialNotice(
                            message = stringResource(Res.string.your_space_mixes_empty),
                        )
                        else -> HomeSpeedDialList(
                            items = mixesItems,
                            pinnedIds = pinnedIds,
                            showPinBadge = showPinBadge,
                            currentSong = currentSong,
                            isPlaying = isPlaying,
                            palette = palette,
                            showChordWave = false,
                            reduceAnimation = reduceAnimation,
                            onItemClick = onItemClick,
                            onLuckyDialRoll = onLuckyDialRoll,
                            onItemLongPress = onItemLongPress,
                        )
                    }
                    YourSpaceDialTab.ARTISTS -> if (artistItems.isEmpty()) {
                        EmptyDialNotice(
                            message = stringResource(Res.string.your_space_artists_empty),
                        )
                    } else {
                        HomeSpeedDialList(
                            items = artistItems,
                            pinnedIds = pinnedIds,
                            showPinBadge = showPinBadge,
                            currentSong = currentSong,
                            isPlaying = isPlaying,
                            palette = palette,
                            showChordWave = false,
                            reduceAnimation = reduceAnimation,
                            onItemClick = onItemClick,
                            onLuckyDialRoll = onLuckyDialRoll,
                            onItemLongPress = onItemLongPress,
                        )
                    }
                }
            }
        }

        val spaceTabLabel = stringResource(Res.string.your_space_tab_space)
        val mixesTabLabel = stringResource(Res.string.your_space_tab_mixes)
        val artistsTabLabel = stringResource(Res.string.your_space_tab_artists)
        val pageLabels = remember(tabs, spaceTabLabel, mixesTabLabel, artistsTabLabel) {
            tabs.map { tab ->
                when (tab) {
                    YourSpaceDialTab.SPACE -> spaceTabLabel
                    YourSpaceDialTab.MIXES -> mixesTabLabel
                    YourSpaceDialTab.ARTISTS -> artistsTabLabel
                }
            }
        }

        SpeedDialMorphDots(
            pagerState = outerPagerState,
            accent = palette.accent,
            reduceAnimation = reduceAnimation,
            pageLabels = pageLabels,
        )
    }
}

@Composable
private fun SpeedDialMorphDots(
    pagerState: PagerState,
    accent: Color,
    reduceAnimation: Boolean,
    pageLabels: List<String> = emptyList(),
    modifier: Modifier = Modifier,
) {
    val count = pagerState.pageCount
    if (count <= 1) return

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()

    val dotPx = with(density) { 5.dp.toPx() }
    val pillPx = with(density) { 16.dp.toPx() }
    val gapPx = with(density) { 5.dp.toPx() }
    val totalWidth = 5.dp * (count - 1) + 16.dp + 5.dp * (count - 1)

    var scrubbing by remember { mutableStateOf(false) }
    var scrubProgress by remember { mutableFloatStateOf(pagerState.currentPage.toFloat()) }
    var scrubTargetPage by remember { mutableIntStateOf(pagerState.currentPage) }

    val popupExpansion by animateFloatAsState(
        targetValue = if (scrubbing) 1f else 0f,
        animationSpec = if (reduceAnimation) snap() else spring(dampingRatio = 0.74f, stiffness = 520f),
        label = "dialScrubberPopup",
    )

    val currentCount by rememberUpdatedState(count)
    val currentReduceAnim by rememberUpdatedState(reduceAnimation)
    val scrubStepPx = with(density) {
        (200.dp / (count - 1).coerceAtLeast(1)).coerceIn(22.dp, 34.dp).toPx()
    }
    val currentStepPx by rememberUpdatedState(scrubStepPx)
    val currentRtl by rememberUpdatedState(isRtl)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Generous hit zone centered around the dots so long-press is effortless without
        // bloating visual height at rest.
        Box(
            modifier = Modifier
                .padding(horizontal = 32.dp)
                .heightIn(min = 28.dp)
                .padding(horizontal = 24.dp, vertical = 8.dp)
                .pointerInput(pagerState) {
                    var scrollJob: Job? = null
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val totalCount = currentCount
                        if (totalCount <= 1) return@awaitEachGesture

                        val endedEarly = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || change.changedToUp() || event.changes.size > 1) {
                                    return@withTimeoutOrNull true
                                }
                                if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                    return@withTimeoutOrNull true
                                }
                            }
                            true
                        }
                        if (endedEarly != null) return@awaitEachGesture

                        val startPage = pagerState.currentPage.coerceIn(0, totalCount - 1)
                        scrubbing = true
                        scrubProgress = startPage.toFloat()
                        scrubTargetPage = startPage
                        var lastTarget = startPage
                        haptics.play(Haptic.Select)

                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                change.consume()
                                if (!change.pressed) break

                                val dx = (change.position.x - down.position.x) * (if (currentRtl) -1f else 1f)
                                val nextProgress = (startPage + dx / currentStepPx)
                                    .coerceIn(0f, (totalCount - 1).toFloat())
                                scrubProgress = nextProgress
                                val target = nextProgress.roundToInt().coerceIn(0, totalCount - 1)
                                scrubTargetPage = target

                                if (target != lastTarget) {
                                    lastTarget = target
                                    haptics.play(Haptic.Tick)
                                    scrollJob?.cancel()
                                    scrollJob = scope.launch {
                                        if (currentReduceAnim) {
                                            pagerState.scrollToPage(target)
                                        } else {
                                            pagerState.animateScrollToPage(
                                                target,
                                                animationSpec = spring(dampingRatio = 0.88f, stiffness = 600f),
                                            )
                                        }
                                    }
                                }
                            }
                        } finally {
                            scrubbing = false
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.size(width = totalWidth, height = 5.dp)) {
                val progress = if (scrubbing) {
                    scrubProgress.coerceIn(0f, (count - 1).toFloat())
                } else if (reduceAnimation) {
                    pagerState.currentPage.toFloat()
                } else {
                    (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                        .coerceIn(0f, (count - 1).toFloat())
                }
                val corner = CornerRadius(dotPx / 2f, dotPx / 2f)
                var x = 0f
                for (i in 0 until count) {
                    val closeness = (1f - abs(progress - i)).coerceIn(0f, 1f)
                    val width = dotPx + (pillPx - dotPx) * closeness
                    val color = lerp(inactiveColor, accent, closeness)
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(x, 0f),
                        size = Size(width, dotPx),
                        cornerRadius = corner,
                    )
                    x += width + gapPx
                }
            }
        }

        if (scrubbing || popupExpansion > 0.01f) {
            val popupOffsetY = with(density) { -38.dp.roundToPx() }
            val capsuleShape = remember { SquirclePillShape() }
            val popSurface = if (isDark) {
                Color(0xFF1A1C24).copy(alpha = 0.92f)
            } else {
                Color.White.copy(alpha = 0.94f)
            }
            val popBorder = if (isDark) {
                Color.White.copy(alpha = 0.22f)
            } else {
                Color.Black.copy(alpha = 0.10f)
            }
            val popDotDp = 7.dp
            val popPillDp = 22.dp
            val popGapDp = 10.dp
            val popDotPx = with(density) { popDotDp.toPx() }
            val popPillPx = with(density) { popPillDp.toPx() }
            val popGapPx = with(density) { popGapDp.toPx() }
            val popDotsWidth = popDotDp * (count - 1) + popPillDp + popGapDp * (count - 1)

            val activeIdx = scrubTargetPage.coerceIn(0, count - 1)
            val labelText = pageLabels.getOrNull(activeIdx)?.takeIf { it.isNotBlank() }?.let {
                "$it · ${activeIdx + 1}/$count"
            } ?: "${activeIdx + 1} / $count"

            Popup(
                alignment = Alignment.BottomCenter,
                offset = IntOffset(0, popupOffsetY),
                properties = PopupProperties(focusable = false, clippingEnabled = false),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.graphicsLayer {
                        alpha = popupExpansion.coerceIn(0f, 1f)
                        val scale = 0.84f + 0.16f * popupExpansion
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    },
                ) {
                    Box(
                        modifier = Modifier
                            .shadow(10.dp, capsuleShape, clip = false)
                            .clip(capsuleShape)
                            .background(popSurface)
                            .border(0.75.dp, popBorder, capsuleShape)
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = labelText,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.1.sp,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .shadow(14.dp, capsuleShape, clip = false)
                            .clip(capsuleShape)
                            .background(popSurface)
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.White.copy(alpha = if (isDark) 0.10f else 0.35f),
                                    0.6f to Color.Transparent,
                                ),
                            )
                            .border(0.75.dp, popBorder, capsuleShape)
                            .padding(horizontal = 16.dp, vertical = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(modifier = Modifier.size(width = popDotsWidth, height = popDotDp)) {
                            val progress = scrubProgress.coerceIn(0f, (count - 1).toFloat())
                            val corner = CornerRadius(popDotPx / 2f, popDotPx / 2f)
                            var x = 0f
                            for (i in 0 until count) {
                                val closeness = (1f - abs(progress - i)).coerceIn(0f, 1f)
                                val width = popDotPx + (popPillPx - popDotPx) * closeness
                                val color = lerp(inactiveColor, accent, closeness)
                                drawRoundRect(
                                    color = color,
                                    topLeft = Offset(x, 0f),
                                    size = Size(width, popDotPx),
                                    cornerRadius = corner,
                                )
                                x += width + popGapPx
                            }
                        }
                    }
                }
            }
        }
    }
}

private class DialTabFlingHandoff(
    private val state: PagerState,
    private val scope: CoroutineScope,
    private val minFlingPx: Float,
    private val reversed: Boolean,
) : NestedScrollConnection {
    override suspend fun onPreFling(available: Velocity): Velocity {
        val offset = state.currentPageOffsetFraction
        if (abs(offset) < 0.001f) return Velocity.Zero
        val position = state.currentPage + offset
        val velocity = if (reversed) -available.x else available.x
        val target = when {
            velocity <= -minFlingPx -> ceil(position)
            velocity >= minFlingPx -> floor(position)
            else -> round(position)
        }.toInt().coerceIn(0, (state.pageCount - 1).coerceAtLeast(0))
        scope.launch {
            state.animateScrollToPage(target, animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
        }
        return available
    }
}

@Composable
private fun EmptyDialNotice(
    message: String,
    horizontalPadding: androidx.compose.ui.unit.Dp = PAGE_GUTTER,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 8.dp)
            .height(176.dp)
            .clip(SmoothCornerShape(18.dp))
            .background(if (isDark) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.04f))
            .border(
                0.75.dp,
                if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f),
                SmoothCornerShape(18.dp),
            )
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ArtworkDialSkeletonGrid(
    rows: Int,
    horizontalPadding: androidx.compose.ui.unit.Dp = PAGE_GUTTER,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 6.dp),
    ) {
        val tileSide = (maxWidth - ARTWORK_GAP * (ARTWORK_COLUMNS - 1)) / ARTWORK_COLUMNS
        Column(verticalArrangement = Arrangement.spacedBy(ARTWORK_GAP)) {
            repeat(rows) {
                Row(horizontalArrangement = Arrangement.spacedBy(ARTWORK_GAP)) {
                    repeat(ARTWORK_COLUMNS) {
                        ShimmerBox(
                            modifier = Modifier.size(tileSide),
                            shape = SmoothCornerShape(14.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TwoByFourDialSkeletonGrid(
    horizontalPadding: androidx.compose.ui.unit.Dp = PAGE_GUTTER,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        repeat(4) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                repeat(2) {
                    ShimmerBox(
                        modifier = Modifier
                            .weight(1f)
                            .height(64.dp),
                        shape = RoundedCornerShape(22.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ArtworkSpeedDialTile(
    item: ShelfItem,
    palette: ArtworkPalette,
    tileStyle: SpeedDialTileStyle,
    isPinned: Boolean,
    isCurrent: Boolean,
    isPlaying: Boolean,
    showLabel: Boolean,
    showMixBadge: Boolean,
    isArtistTile: Boolean,
    reduceAnimation: Boolean,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)?,
    modifier: Modifier = Modifier,
    dim: () -> Float = { 0f },
    onArtLoaded: (() -> Unit)? = null,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val disableInfiniteLoops by PlayerPlatform.host.settings.disableInfiniteLoops.collectAsStateWithLifecycle()
    val shape = SmoothCornerShape(14.dp)
    val type = item.detectType()
    val placeholderBg = mutedSpeedDialSurface(
        palette = palette,
        isDark = isDark,
        isCurrent = isCurrent,
        fallbackSurface = MaterialTheme.colorScheme.surfaceVariant,
    )
    val placeholderTint = (if (isDark) Color.White else MaterialTheme.colorScheme.onSurfaceVariant).copy(alpha = 0.45f)
    val candidateUrl = item.thumbnailUrl?.artworkAt(CARD_ART_PX) ?: item.thumbnailUrl

    val clickModifier = if (onLongPress != null) {
        Modifier
            .longPressMenuClickable(onClick = onClick, onLongClick = onLongPress)
            .contextClick(onLongPress)
    } else {
        Modifier.clickable(onClick = onClick)
    }

    Box(
        modifier = modifier
            .press3D(enabled = !reduceAnimation && !disableInfiniteLoops)
            .clip(shape)
            .background(placeholderBg)
            .speedDialTileEdge(
                style = tileStyle,
                shape = shape,
                accent = palette.accent,
                isDark = isDark,
                isCurrent = isCurrent,
            )
            .semantics { contentDescription = item.title }
            .then(clickModifier),
    ) {
        // Fallback icon behind artwork
        Icon(
            imageVector = when {
                isArtistTile -> Icons.Rounded.Person
                type == SpeedDialItemType.LIVE -> Icons.Rounded.Sensors
                type == SpeedDialItemType.ALBUM -> Icons.Rounded.Album
                type == SpeedDialItemType.MIX -> Icons.Rounded.Casino
                type == SpeedDialItemType.PLAYLIST -> BitChordIcons.Playlist
                else -> Icons.Rounded.LibraryMusic
            },
            contentDescription = null,
            tint = placeholderTint,
            modifier = Modifier
                .align(Alignment.Center)
                .size(26.dp),
        )

        if (!candidateUrl.isNullOrBlank()) {
            SpeedDialArtworkImage(
                url = candidateUrl,
                contentDescription = null,
                reduceAnimation = reduceAnimation,
                onLoaded = onArtLoaded,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            LaunchedEffect(Unit) { onArtLoaded?.invoke() }
        }

        // Bottom vertical scrim + title
        if (showLabel && item.title.isNotBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.48f to Color.Black.copy(alpha = 0.42f),
                            1f to Color.Black.copy(alpha = 0.80f),
                        ),
                    ),
            )
            Text(
                text = item.title,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.15).sp,
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }

        // Top-start tag: ChordPlay MIX badge / Spotify source (Mixes Dial) or LIVE pill
        if (showMixBadge) {
            val badgeSource = mixBadgeSourceOf(item)
            if (badgeSource == MixBadgeSource.SPOTIFY) {
                MixSourceBadge(
                    source = badgeSource,
                    artworkUrl = candidateUrl,
                    modifier = Modifier.align(Alignment.TopStart),
                )
            } else {
                val mixBadgeText = if (palette.accent.luminance() > 0.5f) Color(0xFF0F080B) else Color.White
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(palette.accent)
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "MIX",
                        color = mixBadgeText,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Black,
                        lineHeight = 9.sp,
                    )
                }
            }
        } else if (type == SpeedDialItemType.LIVE) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(5.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color.Black.copy(alpha = 0.74f))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFF3B30)),
                )
                Text(
                    text = "LIVE",
                    color = Color.White,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Black,
                    lineHeight = 9.sp,
                )
            }
        }

        // Top-end transparent borderless gold LocationPin badge
        if (isPinned) {
            YourSpacePinBadge(
                iconSize = 14.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
                    .size(20.dp),
            )
        }

        // Centered equalizer bars when playing
        if (isCurrent && isPlaying) {
            SearchPlayingBars(modifier = Modifier.align(Alignment.Center))
        }

        // Dim overlay for unpinned tiles while reordering
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val d = dim()
                    if (d > 0f) drawRect(Color.Black.copy(alpha = d))
                },
        )
    }
}

/**
 * Tile artwork renderer with smooth diagonal wipe when dynamic mix covers update, avoiding
 * jarring grey flashes. Falls back to an instant cut when [reduceAnimation] is enabled.
 */
@Composable
private fun SpeedDialArtworkImage(
    url: String,
    contentDescription: String?,
    reduceAnimation: Boolean,
    onLoaded: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalPlatformContext.current
    var shownUrl by remember { mutableStateOf(url) }
    var settled by remember { mutableStateOf(true) }

    Box(modifier) {
        val currentReq = remember(shownUrl, context) {
            ImageRequest.Builder(context)
                .data(shownUrl)
                .size(CARD_ART_PX)
                .build()
        }
        AsyncImage(
            model = currentReq,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            onSuccess = {
                settled = true
                onLoaded?.invoke()
            },
            onError = {
                settled = true
                onLoaded?.invoke()
            },
            modifier = Modifier.fillMaxSize(),
        )

        if (url != shownUrl || !settled) {
            val incomingReq = remember(url, context) {
                ImageRequest.Builder(context)
                    .data(url)
                    .size(CARD_ART_PX)
                    .build()
            }
            var loaded by remember(url) { mutableStateOf(false) }
            val wipe = remember(url) { Animatable(0f) }

            LaunchedEffect(url, loaded, reduceAnimation) {
                if (!loaded) return@LaunchedEffect
                if (reduceAnimation) {
                    wipe.snapTo(1f)
                } else {
                    wipe.animateTo(1f, tween(ART_WIPE_MS, easing = FastOutSlowInEasing))
                }
                settled = false
                shownUrl = url
            }

            AsyncImage(
                model = incomingReq,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onSuccess = { loaded = true },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        val edge = wipe.value * (1f + ART_WIPE_FEATHER) - ART_WIPE_FEATHER
                        val w = size.width
                        val h = size.height
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(Color.Black, Color.Transparent),
                                start = Offset(w * edge, h * edge),
                                end = Offset(w * (edge + ART_WIPE_FEATHER), h * (edge + ART_WIPE_FEATHER)),
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    },
            )
        }
    }
}

@Composable
private fun rememberSwipeTilt(
    pagerState: PagerState,
    reduceAnimation: Boolean,
): Animatable<Float, AnimationVector1D> {
    val tilt = remember { Animatable(0f) }
    LaunchedEffect(pagerState, reduceAnimation) {
        if (reduceAnimation) {
            tilt.snapTo(0f)
            return@LaunchedEffect
        }
        var lastPos = Float.NaN
        var lastNanos = 0L
        snapshotFlow { pagerState.currentPage + pagerState.currentPageOffsetFraction }
            .collectLatest { pos ->
                val now = System.nanoTime()
                val dt = (now - lastNanos) / 1_000_000_000f
                val velocity = if (lastPos.isNaN() || dt <= 0f || dt > 0.1f) 0f else (pos - lastPos) / dt
                lastPos = pos
                lastNanos = now
                val target = (-velocity * SWIPE_TILT_PER_PAGE_SPEED)
                    .coerceIn(-SWIPE_TILT_MAX_DEGREES, SWIPE_TILT_MAX_DEGREES)
                tilt.animateTo(target, spring(stiffness = Spring.StiffnessMedium))
                tilt.animateTo(
                    0f,
                    spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow),
                )
            }
    }
    return tilt
}

@Composable
private fun HomeSpeedDialList(
    items: List<ShelfItem>,
    pinnedIds: Set<String>,
    showPinBadge: Boolean,
    currentSong: Song?,
    isPlaying: Boolean,
    palette: ArtworkPalette,
    showChordWave: Boolean,
    reduceAnimation: Boolean,
    onItemClick: (ShelfItem) -> Unit,
    onLuckyDialRoll: (onLanded: () -> Unit) -> Unit,
    onItemLongPress: ((ShelfItem) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val columnWidth = trackColumnWidth(maxWidth)
        ShelfRow(
            contentPadding = PaddingValues(horizontal = PAGE_GUTTER, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val allListItems = items.take(if (showChordWave) 11 else 12)
            val columns = allListItems.chunked(4)
            val tuckWaveIntoLastColumn = showChordWave && columns.isNotEmpty() && columns.last().size < 4
            val appendStandaloneWave = showChordWave && (columns.isEmpty() || (columns.last().size == 4 && columns.size < 3))

            items(columns.size) { colIndex ->
                val column = columns[colIndex]
                Column(Modifier.width(columnWidth)) {
                    column.forEach { item ->
                        val id = item.speedDialStableId()
                        val isCurrent = isItemCurrent(item, currentSong)
                        val isPinned = showPinBadge && (id in pinnedIds || item.videoId in pinnedIds || item.browseId in pinnedIds)
                        CompactTrackRow(
                            title = item.title,
                            subtitle = cleanTypeSubtitle(item.subtitle, item.detectType()),
                            thumbnailUrl = item.thumbnailUrl,
                            onClick = { onItemClick(item) },
                            onLongPress = onItemLongPress?.let { { it(item) } },
                            isCurrent = isCurrent,
                            isPlaying = isCurrent && isPlaying,
                            isPinned = isPinned,
                        )
                    }
                    if (tuckWaveIntoLastColumn && colIndex == columns.lastIndex) {
                        Spacer(Modifier.height(4.dp))
                        ChordWaveCompactCard(
                            palette = palette,
                            isDark = isDark,
                            reduceAnimation = reduceAnimation,
                            onRoll = onLuckyDialRoll,
                            artworkUrl = currentSong?.thumbnailUrl,
                            isPlaying = isPlaying,
                            isCompact = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            if (appendStandaloneWave) {
                item(key = "speed_dial_list_lucky") {
                    Column(
                        modifier = Modifier
                            .width(columnWidth)
                            .padding(vertical = 4.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        ChordWaveCompactCard(
                            palette = palette,
                            isDark = isDark,
                            reduceAnimation = reduceAnimation,
                            onRoll = onLuckyDialRoll,
                            artworkUrl = currentSong?.thumbnailUrl,
                            isPlaying = isPlaying,
                            isCompact = false,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

private fun isItemCurrent(item: ShelfItem, currentSong: Song?): Boolean {
    if (currentSong == null) return false
    if (item.videoId != null && item.videoId == currentSong.videoId) return true
    return currentSong.title.isNotBlank() && item.title == currentSong.title &&
        (item.subtitle == currentSong.artist || item.subtitle.isBlank())
}

@Composable
private fun SpeedDialRow(
    item1: ShelfItem?,
    item2: ShelfItem?,
    pinnedIds: Set<String>,
    showPinBadge: Boolean,
    forceMixStyle: Boolean,
    currentSong: Song?,
    isPlaying: Boolean,
    palette: ArtworkPalette,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: ((ShelfItem) -> Unit)?,
    onPlayMixClick: ((ShelfItem) -> Unit)? = null,
) {
    if (item1 == null && item2 == null) return
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (item1 != null) {
            val id1 = item1.speedDialStableId()
            SpeedDialTile(
                item = item1,
                isPinned = showPinBadge && (id1 in pinnedIds || item1.videoId in pinnedIds || item1.browseId in pinnedIds),
                isCurrent = isItemCurrent(item1, currentSong),
                isPlaying = isPlaying,
                palette = palette,
                forceMixStyle = forceMixStyle,
                isCompact = false,
                onItemClick = onItemClick,
                onItemLongPress = onItemLongPress,
                onPlayMixClick = onPlayMixClick,
                modifier = Modifier.weight(1f),
            )
        } else {
            Spacer(modifier = Modifier.weight(1f))
        }

        if (item2 != null) {
            val id2 = item2.speedDialStableId()
            SpeedDialTile(
                item = item2,
                isPinned = showPinBadge && (id2 in pinnedIds || item2.videoId in pinnedIds || item2.browseId in pinnedIds),
                isCurrent = isItemCurrent(item2, currentSong),
                isPlaying = isPlaying,
                palette = palette,
                forceMixStyle = forceMixStyle,
                isCompact = false,
                onItemClick = onItemClick,
                onItemLongPress = onItemLongPress,
                onPlayMixClick = onPlayMixClick,
                modifier = Modifier.weight(1f),
            )
        } else {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

private enum class SpeedDialItemType {
    LIVE,
    MIX,
    SONG,
    ALBUM,
    PLAYLIST,
    ARTIST,
}

private fun ShelfItem.detectType(): SpeedDialItemType {
    val bId = browseId
    val vId = videoId
    val sub = subtitle.lowercase()
    val t = title.lowercase()
    return when {
        isLive -> SpeedDialItemType.LIVE
        bId?.startsWith("RD") == true || bId?.startsWith("VLRD") == true ||
            sub.contains("mix") || sub.contains("radio") || sub.contains("station") ||
            t.contains("supermix") || t.contains("my mix") || t.endsWith(" mix") || t.endsWith(" radio") -> SpeedDialItemType.MIX
        bId?.startsWith("UC") == true || sub.contains("artist") -> SpeedDialItemType.ARTIST
        bId?.startsWith("VL") == true || bId?.startsWith("PL") == true || bId?.contains("playlist") == true ||
            sub.contains("playlist") || sub.contains("track") || (sub.contains("song") && sub.contains("•")) ||
            title.startsWith("♫") -> SpeedDialItemType.PLAYLIST
        bId?.startsWith("MPREb_") == true || bId?.startsWith("OLAK") == true || sub.contains("album") || sub.contains("single") || sub.contains("ep") -> SpeedDialItemType.ALBUM
        vId != null || sub.startsWith("song") -> SpeedDialItemType.SONG
        bId != null -> SpeedDialItemType.ALBUM
        else -> SpeedDialItemType.SONG
    }
}

private fun cleanTypeSubtitle(subtitle: String, type: SpeedDialItemType): String {
    if (subtitle.isBlank()) return if (type == SpeedDialItemType.LIVE) "Live Station" else ""
    return when (type) {
        SpeedDialItemType.LIVE -> subtitle.removePrefix("Live • ").removePrefix("LIVE • ").trim()
        SpeedDialItemType.MIX -> subtitle.removePrefix("Mix • ").removePrefix("Radio • ").trim()
        SpeedDialItemType.SONG -> subtitle.removePrefix("Song • ").trim()
        SpeedDialItemType.ALBUM -> subtitle.removePrefix("Album • ").removePrefix("Single • ").removePrefix("EP • ").trim()
        SpeedDialItemType.PLAYLIST -> subtitle.removePrefix("Playlist • ").trim()
        SpeedDialItemType.ARTIST -> subtitle.removePrefix("Artist • ").trim()
    }
}

private fun mutedSpeedDialSurface(
    palette: ArtworkPalette,
    isDark: Boolean,
    isCurrent: Boolean,
    fallbackSurface: Color,
): Color {
    val neutralBase = if (isDark) Color(0xFF1A1B1E) else fallbackSurface
    val tintWeight = when {
        isDark && isCurrent -> 0.24f
        isDark -> 0.14f
        isCurrent -> 0.18f
        else -> 0.10f
    }
    return lerp(neutralBase, palette.elevated, tintWeight).copy(alpha = if (isDark) 0.88f else 0.92f)
}

@Composable
private fun SpeedDialArtwork(
    item: ShelfItem,
    type: SpeedDialItemType,
    candidateArtUrl: String?,
    palette: ArtworkPalette,
    isDark: Boolean,
    isCompact: Boolean,
    isPinned: Boolean,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onPlayMixClick: ((ShelfItem) -> Unit)?,
    onItemClick: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val artContainerSize = if (isCompact) 47.dp else 53.dp
    val placeholderBg = mutedSpeedDialSurface(
        palette = palette,
        isDark = isDark,
        isCurrent = isCurrent,
        fallbackSurface = MaterialTheme.colorScheme.surfaceVariant,
    )
    val placeholderTint = (if (isDark) Color.White else MaterialTheme.colorScheme.onSurfaceVariant).copy(alpha = 0.45f)

    Box(
        modifier = modifier.size(artContainerSize),
        contentAlignment = Alignment.Center,
    ) {
        when (type) {
            SpeedDialItemType.LIVE -> {
                val liveSize = if (isCompact) 44.dp else 50.dp
                val liveShape = RoundedCornerShape(if (isCompact) 11.dp else 13.dp)
                val liveBorderBrush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFFFF453A).copy(alpha = 0.85f),
                        palette.accent.copy(alpha = 0.72f),
                    ),
                )
                Box(
                    modifier = Modifier
                        .size(liveSize)
                        .clip(liveShape)
                        .background(placeholderBg)
                        .border(1.3.dp, liveBorderBrush, liveShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Sensors,
                        contentDescription = null,
                        tint = placeholderTint,
                        modifier = Modifier.size(if (isCompact) 20.dp else 22.dp),
                    )
                    if (!candidateArtUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = candidateArtUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(2.5.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.Black.copy(alpha = 0.74f))
                            .padding(horizontal = 3.5.dp, vertical = 1.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFFF3B30)),
                        )
                        Text(
                            text = "LIVE",
                            color = Color.White,
                            fontSize = 6.5.sp,
                            fontWeight = FontWeight.Black,
                            lineHeight = 7.sp,
                        )
                    }
                    val broadcastAlignment = if (isPinned) Alignment.TopEnd else Alignment.BottomEnd
                    val broadcastBadgeSize = if (isCompact) 15.dp else 17.dp
                    Box(
                        modifier = Modifier
                            .align(broadcastAlignment)
                            .padding(2.5.dp)
                            .size(broadcastBadgeSize)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.76f))
                            .border(0.5.dp, Color.White.copy(alpha = 0.20f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sensors,
                            contentDescription = "Live station",
                            tint = Color(0xFFFF6961),
                            modifier = Modifier.size(if (isCompact) 9.5.dp else 11.dp),
                        )
                    }
                }
            }

            SpeedDialItemType.ARTIST -> {
                val avatarSize = if (isCompact) 43.dp else 49.dp
                Box(
                    modifier = Modifier
                        .size(avatarSize)
                        .clip(CircleShape)
                        .background(placeholderBg)
                        .border(1.25.dp, palette.accent.copy(alpha = 0.50f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null,
                        tint = placeholderTint,
                        modifier = Modifier.size(if (isCompact) 20.dp else 24.dp),
                    )
                    if (!candidateArtUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = candidateArtUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }

            SpeedDialItemType.ALBUM -> {
                val jacketSize = if (isCompact) 39.dp else 45.dp
                val vinylSize = if (isCompact) 38.dp else 44.dp
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Box(
                        modifier = Modifier
                            .padding(start = if (isCompact) 8.dp else 9.dp)
                            .size(vinylSize)
                            .clip(CircleShape)
                            .background(Color(0xFF121417))
                            .border(0.8.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (isCompact) 20.dp else 23.dp)
                                .border(0.6.dp, Color.White.copy(alpha = 0.14f), CircleShape),
                        )
                        Box(
                            modifier = Modifier
                                .size(if (isCompact) 9.dp else 11.dp)
                                .clip(CircleShape)
                                .background(palette.accent.copy(alpha = 0.90f)),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(jacketSize)
                            .clip(RoundedCornerShape(if (isCompact) 8.dp else 10.dp))
                            .background(placeholderBg)
                            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(if (isCompact) 8.dp else 10.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Album,
                            contentDescription = null,
                            tint = placeholderTint,
                            modifier = Modifier.size(if (isCompact) 18.dp else 22.dp),
                        )
                        if (!candidateArtUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = candidateArtUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }

            SpeedDialItemType.PLAYLIST -> {
                val backW = if (isCompact) 41.dp else 47.dp
                val backH = if (isCompact) 43.dp else 49.dp
                val frontSize = if (isCompact) 41.dp else 47.dp

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = backW, height = backH)
                            .offset(y = (-2.5).dp)
                            .clip(RoundedCornerShape(if (isCompact) 8.dp else 10.dp))
                            .background(palette.accent.copy(alpha = 0.30f))
                            .border(1.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(if (isCompact) 8.dp else 10.dp)),
                    )

                    Box(
                        modifier = Modifier
                            .size(frontSize)
                            .clip(RoundedCornerShape(if (isCompact) 10.dp else 12.dp))
                            .background(placeholderBg)
                            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(if (isCompact) 10.dp else 12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = BitChordIcons.Playlist,
                            contentDescription = null,
                            tint = placeholderTint,
                            modifier = Modifier.size(if (isCompact) 22.dp else 26.dp),
                        )
                        if (!candidateArtUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = candidateArtUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        if (!isPinned) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(3.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(Color.Black.copy(alpha = 0.72f))
                                    .padding(horizontal = 3.5.dp, vertical = 2.dp),
                            ) {
                                Icon(
                                    imageVector = BitChordIcons.Playlist,
                                    contentDescription = "Playlist",
                                    tint = Color.White.copy(alpha = 0.92f),
                                    modifier = Modifier.size(if (isCompact) 12.dp else 14.dp),
                                )
                            }
                        }
                    }
                }
            }

            SpeedDialItemType.MIX -> {
                val mixSize = if (isCompact) 44.dp else 50.dp
                val isLightAccent = palette.accent.luminance() > 0.5f
                val mixBadgeText = if (isLightAccent) Color(0xFF0F080B) else Color.White

                Box(
                    modifier = Modifier
                        .size(mixSize)
                        .clip(RoundedCornerShape(if (isCompact) 10.dp else 12.dp))
                        .background(placeholderBg)
                        .border(1.4.dp, palette.accent.copy(alpha = 0.85f), RoundedCornerShape(if (isCompact) 10.dp else 12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Casino,
                        contentDescription = null,
                        tint = placeholderTint,
                        modifier = Modifier.size(if (isCompact) 18.dp else 22.dp),
                    )
                    if (!candidateArtUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = candidateArtUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(2.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(palette.accent)
                            .padding(horizontal = 3.dp, vertical = 1.dp),
                    ) {
                        Text(
                            text = "MIX",
                            color = mixBadgeText,
                            fontSize = 7.sp,
                            fontWeight = FontWeight.Black,
                            lineHeight = 8.sp,
                        )
                    }

                    if (!isPinned) {
                        val playBtnSize = if (isCompact) 17.dp else 20.dp
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(2.dp)
                                .size(playBtnSize)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.75f))
                                .clickable { onPlayMixClick?.invoke(item) ?: onItemClick(item) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Play Mix",
                                tint = Color.White,
                                modifier = Modifier.size(if (isCompact) 11.dp else 13.dp),
                            )
                        }
                    }
                }
            }

            SpeedDialItemType.SONG -> {
                val songSize = artContainerSize
                val artworkShape = RoundedCornerShape(if (isCompact) 13.dp else 15.dp)

                Box(
                    modifier = Modifier
                        .size(songSize)
                        .clip(artworkShape)
                        .background(placeholderBg)
                        .border(1.dp, Color.White.copy(alpha = 0.10f), artworkShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LibraryMusic,
                        contentDescription = null,
                        tint = placeholderTint,
                        modifier = Modifier.size(if (isCompact) 20.dp else 24.dp),
                    )
                    if (!candidateArtUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = candidateArtUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }

        if (isCurrent && isPlaying) {
            SearchPlayingBars(modifier = Modifier.align(Alignment.Center))
        }

        if (isPinned) {
            val badgeSize = if (isCompact) 16.dp else 18.dp
            val pinIconSize = if (isCompact) 11.5.dp else 13.dp
            YourSpacePinBadge(
                iconSize = pinIconSize,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(3.dp)
                    .size(badgeSize),
            )
        }
    }
}

/**
 * Transparent, borderless gold pin glyph with a soft drop-shadow silhouette so pinned
 * indicators stay crisp over both bright and dark cover art without an opaque badge frame.
 */
@Composable
internal fun YourSpacePinBadge(
    iconSize: Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = BitChordIcons.LocationPin,
            contentDescription = null,
            tint = Color.Black.copy(alpha = 0.45f),
            modifier = Modifier
                .size(iconSize)
                .graphicsLayer { translationY = 0.8.dp.toPx() },
        )
        Icon(
            imageVector = BitChordIcons.LocationPin,
            contentDescription = "Pinned to Your Space",
            tint = Color(0xFFD6B27D),
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
private fun SpeedDialTile(
    item: ShelfItem,
    isPinned: Boolean,
    isCurrent: Boolean,
    isPlaying: Boolean,
    palette: ArtworkPalette,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: ((ShelfItem) -> Unit)?,
    forceMixStyle: Boolean = false,
    isCompact: Boolean = false,
    modifier: Modifier = Modifier,
    onPlayMixClick: ((ShelfItem) -> Unit)? = null,
) {
    val type = if (forceMixStyle) SpeedDialItemType.MIX else item.detectType()
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    val tileHeight = if (isCompact) 56.dp else 64.dp
    val outerShape = RoundedCornerShape(if (isCompact) 18.dp else 22.dp)
    val cardPadding = if (isCompact) 4.5.dp else 5.5.dp

    val cardBg = mutedSpeedDialSurface(
        palette = palette,
        isDark = isDark,
        isCurrent = isCurrent,
        fallbackSurface = MaterialTheme.colorScheme.surfaceVariant,
    )
    val cardBorder = when {
        isCurrent -> (if (isDark) palette.accent else PlayingAccent).copy(alpha = 0.42f)
        isDark -> Color.White.copy(alpha = 0.08f)
        else -> Color.Black.copy(alpha = 0.08f)
    }

    val titleColor = when {
        isCurrent -> if (isDark) palette.accent else PlayingAccent
        else -> MaterialTheme.colorScheme.onSurface
    }
    val subtitleColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)

    val clickModifier = if (onItemLongPress != null) {
        Modifier
            .longPressMenuClickable(
                onClick = { onItemClick(item) },
                onLongClick = { onItemLongPress(item) },
            )
            .contextClick { onItemLongPress(item) }
    } else {
        Modifier.clickable { onItemClick(item) }
    }

    val candidateArtUrl = item.thumbnailUrl?.artworkAt(CARD_ART_PX) ?: item.thumbnailUrl

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(tileHeight)
            .clip(outerShape)
            .background(cardBg)
            .border(0.5.dp, cardBorder, outerShape)
            .then(clickModifier),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = cardPadding, end = if (isCompact) 8.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (isCompact) 7.dp else 9.dp),
        ) {
            SpeedDialArtwork(
                item = item,
                type = type,
                candidateArtUrl = candidateArtUrl,
                palette = palette,
                isDark = isDark,
                isCompact = isCompact,
                isPinned = isPinned,
                isCurrent = isCurrent,
                isPlaying = isPlaying,
                onPlayMixClick = onPlayMixClick,
                onItemClick = onItemClick,
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = item.title,
                    style = if (isCompact) {
                        MaterialTheme.typography.titleSmall.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.15).sp,
                        )
                    } else {
                        MaterialTheme.typography.titleMedium.copy(
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.2).sp,
                        )
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = titleColor,
                )

                val cleanSubtitle = cleanTypeSubtitle(item.subtitle, type)
                if (cleanSubtitle.isNotBlank()) {
                    Spacer(modifier = Modifier.height(1.5.dp))
                    Text(
                        text = cleanSubtitle,
                        style = if (isCompact) {
                            MaterialTheme.typography.bodySmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        } else {
                            MaterialTheme.typography.bodySmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = subtitleColor,
                    )
                }
            }
        }
    }
}
