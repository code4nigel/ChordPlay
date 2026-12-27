/*
 * The bar's structure and its inline/expanded behaviour are
 * EchoMusicApp/Echo-Music's AppFloatingNavBar + FloatingMiniPlayer (GPL-3.0),
 * over the FloatingTabBar vendored in [com.music.bitchord.ui.components.floatingtabbar].
 * BitChord's own tabs, song model, transport and haptics are wired through it in
 * place of Echo's Screens routing and PlayerConnection.
 */
@file:OptIn(ExperimentalSharedTransitionApi::class)

package com.music.bitchord.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.settings.AppDesignStyle
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.MiniPlayerTimelineStyle
import com.music.bitchord.data.settings.SurfaceStyle
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.ui.components.floatingtabbar.FloatingTabBar
import com.music.bitchord.ui.components.floatingtabbar.FloatingTabBarDefaults
import com.music.bitchord.ui.components.floatingtabbar.FloatingTabBarScrollConnection
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.player.PlayerDock
import com.music.bitchord.ui.theme.LocalSeasonalTheme
import com.music.bitchord.ui.theme.SeasonalTheme
import com.music.bitchord.ui.theme.rememberArtworkPalette
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * The liquid glass navigation bar: the iOS 26 shape where the now playing
 * controls and the tabs are one component rather than two stacked bars.
 *
 * Expanded, it is a full width now playing pill sitting over the tab pill and a
 * separate circular Search tab. Scrolling down collapses it inline — the tabs
 * fold down to just the selected one, the now playing controls narrow into the
 * gap between it and Search, and the whole thing becomes a single row the width
 * of the screen. Scrolling back up expands it. The fold is driven by
 * [scrollConnection], which the page's scroll has to be dispatched into for any
 * of this to move; see MainActivity's `nestedScroll`.
 *
 * Every surface here samples the app backdrop through [Modifier.liquidGlass], so
 * this is only ever used where that is supported and switched on — off either,
 * MainActivity draws [MiniPlayer] and [FloatingBottomBar] instead.
 *
 * [song] null means nothing is playing, and the accessory is simply absent: the
 * bar is then the tab pill and Search alone, and the collapse still works.
 */
/**
 * Resolves the subtle artwork-tinted glass wash for collapsed dock pills
 * (`[Active Tab Pill] + [Inline Mini-Player] + [Search Circle]`).
 *
 * Returns `null` when [artworkAccent] is absent so the pills remain neutral
 * when no track is playing. Blend ratios are kept low so dark/light ink
 * contrast remains crisp across [SurfaceStyle.LIQUID_GLASS], [SurfaceStyle.FROST],
 * and [SurfaceStyle.SOLID] (reduced dynamic blur keeps at most a subtle static tint).
 */
internal fun resolveCollapsedDockSurfaceTint(
    artworkAccent: Color?,
    isLightSurface: Boolean,
    effectiveStyle: SurfaceStyle,
): Color? {
    val accent = artworkAccent ?: return null
    val base = when (effectiveStyle) {
        SurfaceStyle.LIQUID_GLASS,
        SurfaceStyle.OPTICAL_GLASS_V3,
        -> if (isLightSurface) Color(0xFFFAFAFA) else Color(0xFF121212)
        SurfaceStyle.FROST,
        SurfaceStyle.OG_CHORDPLAY,
        SurfaceStyle.SOLID,
        -> if (isLightSurface) Color(0xFFF5F5F7) else Color(0xFF1C1C1E)
    }
    val fraction = when (effectiveStyle) {
        SurfaceStyle.LIQUID_GLASS,
        SurfaceStyle.OPTICAL_GLASS_V3,
        -> if (isLightSurface) 0.12f else 0.20f
        SurfaceStyle.FROST,
        SurfaceStyle.OG_CHORDPLAY,
        -> if (isLightSurface) 0.10f else 0.16f
        SurfaceStyle.SOLID -> if (isLightSurface) 0.08f else 0.12f
    }
    return lerpColor(base, accent, fraction)
}

@Composable
fun GlassNavBar(
    tabs: List<BottomTab>,
    selectedIndex: Int,
    onTabSelected: (Int) -> Unit,
    scrollConnection: FloatingTabBarScrollConnection,
    song: Song?,
    isPlaying: Boolean,
    isLoading: Boolean,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onExpand: () -> Unit,
    playbackPosition: PlaybackPosition? = null,
    durationMs: Long = 0L,
    onSeek: ((Long) -> Unit)? = null,
    /** @see com.music.bitchord.data.listentogether.ListenTogether.State.controlsLocked */
    controlsLocked: Boolean = false,
    onBlockedControl: () -> Unit = {},
    /** Where the player's artwork lands when it closes into this bar. */
    dock: PlayerDock? = null,
    /** Dragging the bar's player up into the full player. */
    pull: MiniPlayerPull? = null,
    modifier: Modifier = Modifier,
) {
    // Held for the same reason [tabs] is. The glass factory below closes over
    // this shape, and a fresh RoundedCornerShape each pass means a fresh factory
    // lambda, which the tab bar sees as a changed argument and recomposes on.
    val pillShape = remember { RoundedCornerShape(percent = 50) }
    val contentColor = glassContentColor()
    val selectedColor = contentColor
    val unselectedColor = contentColor.copy(alpha = 0.65f)
    val haptics = rememberHaptics()
    val view = LocalView.current

    // The tab content lambdas below are captured once per contentKey and held
    // until it changes, so a click handler that reached back to this call's
    // `onTabSelected` would go stale the moment anything it closes over moved.
    // Held through a state that is always current instead, which also keeps the
    // handler out of the key.
    val currentOnTabSelected by rememberUpdatedState(onTabSelected)

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val effectiveStyle = rememberEffectiveSurfaceStyle()
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val artworkPalette = song?.let { rememberArtworkPalette(it.thumbnailUrl, artPx = ROW_ART_PX, dark = isDark) }
    val collapsedSurfaceTint = resolveCollapsedDockSurfaceTint(
        artworkAccent = artworkPalette?.accent,
        isLightSurface = !isDark,
        effectiveStyle = effectiveStyle,
    )

    // Search is the odd one out in the iOS 26 layout: a circle of its own beside
    // the pill when collapsed, and the fifth tab inside the unified capsule when
    // expanded.
    val standaloneIndex = tabs.lastIndex

    // Factories, not values — see the note in FloatingTabBar's header. Each of
    // the three surfaces gets its own glass modifier and so its own shape cache.
    val glassSurface: @Composable () -> Modifier = { Modifier.liquidGlass(shape = pillShape) }
    val inlineGlassSurface: @Composable () -> Modifier = {
        Modifier.liquidGlass(shape = pillShape, surfaceTintOverride = collapsedSurfaceTint)
    }
    val isWinterTheme = LocalSeasonalTheme.current == SeasonalTheme.WINTER

    FloatingTabBar(
        selectedTabKey = selectedIndex,
        scrollConnection = scrollConnection,
        modifier = modifier
            .windowInsetsPadding(floatingBarInsets)
            .padding(horizontal = BAR_GUTTER)
            .padding(bottom = 2.dp)
            .fillMaxWidth(),
        tabBarContentModifier = glassSurface,
        inlineTabBarContentModifier = inlineGlassSurface,
        tabBarOverlayModifier = {
            Modifier.winterDockSnowOverlay(isWinterTheme, WinterSnowSurfaceStyle.BOTTOM_DOCK)
        },
        standaloneOverlayModifier = {
            Modifier.winterDockSnowOverlay(isWinterTheme, WinterSnowSurfaceStyle.SEARCH_CIRCLE)
        },
        accessoryOverlayModifier = {
            Modifier.winterDockSnowOverlay(isWinterTheme, WinterSnowSurfaceStyle.MINI_PLAYER)
        },
        inlineAccessory = song?.let { current ->
            { accessoryModifier, _ ->
                GlassNowPlaying(
                    song = current,
                    isInline = true,
                    isPlaying = isPlaying,
                    isLoading = isLoading,
                    contentColor = contentColor,
                    playbackPosition = playbackPosition,
                    durationMs = durationMs,
                    onSeek = onSeek,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onExpand = onExpand,
                    controlsLocked = controlsLocked,
                    onBlockedControl = onBlockedControl,
                    dock = dock,
                    pull = pull,
                    modifier = accessoryModifier.then(inlineGlassSurface()),
                )
            }
        },
        expandedAccessory = song?.let { current ->
            { accessoryModifier, _ ->
                GlassNowPlaying(
                    song = current,
                    isInline = false,
                    isPlaying = isPlaying,
                    isLoading = isLoading,
                    contentColor = contentColor,
                    playbackPosition = playbackPosition,
                    durationMs = durationMs,
                    onSeek = onSeek,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onExpand = onExpand,
                    controlsLocked = controlsLocked,
                    onBlockedControl = onBlockedControl,
                    dock = dock,
                    pull = pull,
                    modifier = accessoryModifier.fillMaxWidth().then(glassSurface()),
                )
            }
        },
        // Transparent: the glass surface underneath is the background, and a
        // colour over it would be the thing you saw instead of the backdrop.
        colors = FloatingTabBarDefaults.colors(
            backgroundColor = Color.Transparent,
            accessoryBackgroundColor = Color.Transparent,
            indicatorColor = glassIndicatorColor(),
        ),
        // Flat, because the glass is not. Every surface here already draws its
        // own [Shadow.Default] as part of the backdrop pass, and the library's
        // Modifier.shadow on top of that is a second offscreen layer and a
        // second shadow render for each of them — three at rest, six mid-fold,
        // paying twice for a shadow you can only see once.
        elevations = FloatingTabBarDefaults.elevations(
            inlineElevation = 0.dp,
            expandedElevation = 0.dp,
        ),
        // Expanded, this is meant to be the plain [FloatingBottomBar] with a
        // different material — same outer width, same pill inset, same tab
        // padding, same 25dp glyph — so the two bars measure identically and the
        // toggle changes the surface rather than the layout. The horizontal tab
        // padding is gone with it: the tabs divide the pill by weight now, the
        // way the plain bar's do, so a per-tab horizontal padding would only
        // inset the ripple.
        sizes = FloatingTabBarDefaults.sizes(
            tabBarContentPadding = PaddingValues(PILL_INSET),
            tabExpandedContentPadding = PaddingValues(vertical = TAB_VERTICAL_PADDING),
        ),
        // Held too: this is declared `Any?`, so a fresh list every pass is a
        // changed argument by identity and defeats skipping on its own.
        contentKey = remember(selectedIndex, tabs, contentColor, reduceAnimation) {
            listOf(selectedIndex, tabs, contentColor, reduceAnimation)
        },
    ) {
        tabs.forEachIndexed { index, tab ->
            val isSelected = index == selectedIndex
            val tint = if (isSelected) selectedColor else unselectedColor
            val onClick = {
                if (!isSelected) {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    haptics.play(Haptic.Select)
                }
                currentOnTabSelected(index)
            }
            if (index == standaloneIndex) {
                standaloneTab(
                    key = index,
                    icon = {
                        GlassTabIcon(
                            icon = if (isSelected) tab.selectedIcon else tab.icon,
                            contentDescription = tab.label,
                            tint = tint,
                            isSelected = isSelected,
                            tabIndex = index,
                            isWinterTheme = isWinterTheme,
                            reduceAnimation = reduceAnimation,
                        )
                    },
                    title = {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = tint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = TAB_ICON_LABEL_GAP),
                        )
                    },
                    onClick = onClick,
                )
            } else {
                tab(
                    key = index,
                    icon = {
                        GlassTabIcon(
                            icon = if (isSelected) tab.selectedIcon else tab.icon,
                            contentDescription = tab.label,
                            tint = tint,
                            isSelected = isSelected,
                            tabIndex = index,
                            isWinterTheme = isWinterTheme,
                            reduceAnimation = reduceAnimation,
                        )
                    },
                    title = {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = tint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            // The library's Tab stacks the glyph and the label
                            // with nothing between them; the plain bar spaces
                            // them, and this is where that gap goes.
                            modifier = Modifier.padding(top = TAB_ICON_LABEL_GAP),
                        )
                    },
                    onClick = onClick,
                )
            }
        }
    }
}

/**
 * The now playing controls docked into [GlassNavBar] as its accessory.
 *
 * Two densities of the same row rather than two components, so the shared
 * element carrying it between the bar's states has one thing to interpolate:
 * [isInline] narrows the artwork, drops the artist line and drops the skip
 * button, which is what makes it fit the collapsed row's height.
 *
 * The content is [MiniPlayer]'s — same artwork, same transport, same haptics —
 * and not Echo's, which reaches into a player connection this app doesn't have.
 * The press response is Echo's, and belongs to the glass rather than the row:
 * a surface you can push on is the whole point of the material.
 */
@Composable
private fun GlassNowPlaying(
    song: Song,
    isInline: Boolean,
    isPlaying: Boolean,
    isLoading: Boolean,
    contentColor: Color,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onExpand: () -> Unit,
    controlsLocked: Boolean,
    onBlockedControl: () -> Unit,
    dock: PlayerDock?,
    pull: MiniPlayerPull?,
    playbackPosition: PlaybackPosition? = null,
    durationMs: Long = 0L,
    onSeek: ((Long) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val horizontalDragOffset = remember { Animatable(0f) }
    val maxSwipeNudgePx = with(LocalDensity.current) { 14.dp.toPx() }
    val designStyle by AppSettings.appDesignStyle.collectAsStateWithLifecycle()
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val playerElasticConfig by AppSettings.playerElasticConfig.collectAsStateWithLifecycle()
    val elasticButtons = !reduceAnimation && playerElasticConfig.enabled
    val miniplayerAnimationSpeed by AppSettings.miniplayerAnimationSpeed.collectAsStateWithLifecycle()
    val timelineStyle by AppSettings.miniPlayerTimelineStyle.collectAsStateWithLifecycle()
    var skipDirection by remember { mutableIntStateOf(1) }
    val trackSlideDurationMs = (
        320f / miniplayerAnimationSpeed.coerceIn(
            AppSettings.MIN_MINIPLAYER_ANIMATION_SPEED,
            AppSettings.MAX_MINIPLAYER_ANIMATION_SPEED,
        )
    ).roundToInt().coerceIn(140, 600)

    var scrubFraction by remember(song.videoId) { mutableStateOf<Float?>(null) }
    var suppressExpandUntilNanos by remember { mutableLongStateOf(0L) }
    val currentDurationMs by rememberUpdatedState(durationMs)
    val currentPlaybackPosition by rememberUpdatedState(playbackPosition)
    val currentOnSeek by rememberUpdatedState(onSeek)

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val artworkPalette = rememberArtworkPalette(song.thumbnailUrl, artPx = ROW_ART_PX, dark = isDark)
    val auroraPalette = rememberChordWaveAuroraPalette(
        artworkUrl = song.thumbnailUrl,
        fallbackPalette = artworkPalette,
        isDark = isDark,
        reduceAnimation = reduceAnimation,
    )
    val auroraPhase = rememberMiniPlayerAuroraPhase(
        enabled = timelineStyle != MiniPlayerTimelineStyle.OG_CIRCLE && durationMs > 0L && dock?.panelShown != true,
        isPlaying = isPlaying,
        isScrubbing = scrubFraction != null,
        reduceAnimation = reduceAnimation,
    )
    val timelinePaths = remember { MiniPlayerTimelinePaths() }

    val pressSource = remember { MutableInteractionSource() }
    val isPressed by pressSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 1.04f else 1f,
        animationSpec = if (reduceAnimation) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "accessoryPressScale",
    )

    val artSize = if (isInline) 32.dp else 40.dp
    val glyphSlot = if (isInline) 32.dp else 40.dp
    val glyphSize = if (isInline) 24.dp else 32.dp

    Box(
        // Inline, the accessory is stretched to the row's height by the tab bar
        // (`fillMaxHeight` on a row measured at IntrinsicSize.Max), and this row
        // is shorter than that — the tab pill beside it, with a 25dp glyph in
        // 10dp of padding, is the tallest thing in the row and sets the height.
        // A Box defaults to TopStart, so the artwork and the transport sat a
        // couple of dp above the pill's centre line. Expanded the Box wraps its
        // content, so centring is a no-op there.
        contentAlignment = Alignment.Center,
        // The gestures and the tap belong to the whole glass surface, not the
        // row centred in it. Inline, that row is shorter than the pill it sits
        // in, and a pull started in the strip above or below it went nowhere —
        // on a bar only 45dp tall to begin with.
        modifier = Modifier
            // Ahead of the pull lift, so the dock grows from the pill at rest.
            .playerDockPill(dock)
            // Outside the press scale, which it lifts along with everything else.
            .miniPlayerGestures(
                pull = pull,
                onNext = {
                    skipDirection = 1
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    haptics.play(Haptic.SkipNext)
                    onNext()
                },
                onPrevious = {
                    skipDirection = -1
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    haptics.play(Haptic.SkipPrevious)
                    onPrevious()
                },
                locked = controlsLocked,
                onBlocked = onBlockedControl,
                enableSwipeToSkip = true,
                onHorizontalDrag = { offset ->
                    val dampened = dampenMiniPlayerSwipe(offset, maxSwipeNudgePx)
                    scope.launch { horizontalDragOffset.snapTo(dampened) }
                },
                onHorizontalDragEnd = {
                    scope.launch {
                        horizontalDragOffset.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(
                                dampingRatio = 0.85f,
                                stiffness = Spring.StiffnessMedium,
                            ),
                        )
                    }
                },
                durationMs = durationMs,
                currentPositionMs = { currentPlaybackPosition?.positionMs ?: 0L },
                onScrubStart = {
                    suppressExpandUntilNanos = Long.MAX_VALUE
                    scrubFraction = if (currentDurationMs > 0L) {
                        ((currentPlaybackPosition?.positionMs ?: 0L).toFloat() / currentDurationMs.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                },
                onScrubMove = { fraction -> scrubFraction = fraction },
                onScrubSeek = null,
                onScrubEnd = { ms ->
                    currentOnSeek?.invoke(ms)
                    scrubFraction = null
                    suppressExpandUntilNanos = System.nanoTime() + 250_000_000L
                },
                onScrubCancel = {
                    if (scrubFraction != null) {
                        scrubFraction = null
                        suppressExpandUntilNanos = System.nanoTime() + 250_000_000L
                    }
                },
            )
            .graphicsLayer {
                val factor = if (dock?.panelShown == true) 1f else pressScale
                scaleX = factor
                scaleY = factor
            }
            .then(modifier)
            .drawWithContent {
                val activeScrub = scrubFraction
                val currentMs = playbackPosition?.positionMs ?: 0L
                val progress = if (durationMs > 0L) {
                    activeScrub ?: (currentMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                val scrubbing = activeScrub != null
                drawMiniPlayerTimelineUnderlay(
                    style = timelineStyle,
                    progress = progress,
                    scrubbing = scrubbing,
                    phase = auroraPhase,
                    aurora = auroraPalette,
                    isDark = isDark,
                    paths = timelinePaths,
                )
                drawContent()
                drawMiniPlayerTimelineOverlay(
                    style = timelineStyle,
                    progress = progress,
                    scrubbing = scrubbing,
                    phase = auroraPhase,
                    aurora = auroraPalette,
                    ogGlowColor = contentColor,
                    isInline = isInline,
                    paths = timelinePaths,
                )
            }
            .clickable(
                interactionSource = pressSource,
                indication = null,
                onClick = {
                    if (scrubFraction == null && System.nanoTime() >= suppressExpandUntilNanos) {
                        onExpand()
                    }
                },
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = if (isInline) 8.dp else 12.dp,
                    vertical = if (isInline) 4.dp else 8.dp,
                ),
        ) {
            val artCorner = if (isInline) 6.dp else 8.dp
            Box(
                modifier = Modifier
                    .size(artSize)
                    .graphicsLayer {
                        translationX = horizontalDragOffset.value
                    }
                    // Whichever of the two densities is on screen is the one
                    // the player flies to: only one is composed at rest.
                    .playerDockArt(dock, artCorner)
                    .clip(RoundedCornerShape(artCorner))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                AnimatedContent(
                    targetState = song,
                    contentKey = { it.videoId },
                    transitionSpec = {
                        miniPlayerArtTransitionSpec(
                            direction = skipDirection,
                            durationMs = trackSlideDurationMs,
                            reduceAnimation = reduceAnimation,
                        )
                    },
                    label = "glassMiniPlayerArtSlide",
                ) { targetSong ->
                    AsyncImage(
                        model = rememberRemoteArtworkUrl(targetSong)?.artworkAt(ROW_ART_PX),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Spacer(Modifier.width(if (isInline) 8.dp else 10.dp))
            val activeScrub = scrubFraction
            val scrubTimeText = if (activeScrub != null && durationMs > 0L) {
                val previewMs = (activeScrub * durationMs).roundToLong().coerceIn(0L, durationMs)
                "${formatMiniScrubTime(previewMs)} / ${formatMiniScrubTime(durationMs)}"
            } else {
                null
            }
            if (isInline) {
                AnimatedContent(
                    targetState = song,
                    contentKey = { it.videoId },
                    transitionSpec = {
                        miniPlayerTextTransitionSpec(
                            direction = skipDirection,
                            durationMs = trackSlideDurationMs,
                            reduceAnimation = reduceAnimation,
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .clipToBounds(),
                    label = "glassMiniPlayerInlineTextSlide",
                ) { targetSong ->
                    val targetScrubText = if (targetSong.videoId == song.videoId) scrubTimeText else null
                    Text(
                        text = targetScrubText ?: targetSong.title,
                        // The same size the expanded row sets it in. Collapsing the
                        // bar drops the artist line and the skip button, not the
                        // title's weight in the row — a title that shrank as well
                        // would read as a different component rather than the same
                        // one folded up, and the shared element carrying it between
                        // the two states has one less thing to interpolate.
                        //
                        // It costs nothing in height: the row is stretched to the
                        // tab pill's 45dp either way, and titleMedium's line box
                        // still clears the 32dp artwork beside it.
                        style = MaterialTheme.typography.titleMedium,
                        color = contentColor,
                        // The inline row shares its width with the tab pill and the
                        // Search circle, so most titles will not fit at this size.
                        // Cut with an ellipsis rather than wrapped or scaled.
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                val titleStyle = MaterialTheme.typography.titleMedium
                val titlePx = with(LocalDensity.current) { titleStyle.fontSize.toPx() }
                AnimatedContent(
                    targetState = song,
                    contentKey = { it.videoId },
                    transitionSpec = {
                        miniPlayerTextTransitionSpec(
                            direction = skipDirection,
                            durationMs = trackSlideDurationMs,
                            reduceAnimation = reduceAnimation,
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .graphicsLayer {
                            translationX = horizontalDragOffset.value * 0.65f
                        }
                        .playerDockText(dock, titlePx)
                        .clipToBounds(),
                    label = "glassMiniPlayerTextSlide",
                ) { targetSong ->
                    val targetScrubText = if (targetSong.videoId == song.videoId) scrubTimeText else null
                    Column(modifier = Modifier.fillMaxWidth()) {
                        ExplicitSongTitle(
                            song = targetSong,
                            style = titleStyle,
                            color = contentColor,
                        )
                        Text(
                            text = targetScrubText ?: targetSong.artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (targetScrubText != null) contentColor else contentColor.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            val playInteraction = remember { MutableInteractionSource() }
            val playScale = rememberMiniPlayerElasticScale(
                interactionSource = playInteraction,
                enabled = elasticButtons,
            )
            if (isLoading) {
                Box(Modifier.size(glyphSlot), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        color = contentColor,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(if (isInline) 18.dp else 22.dp),
                    )
                }
            } else {
                IconButton(
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        haptics.play(if (isPlaying) Haptic.Pause else Haptic.Resume)
                        onPlayPause()
                    },
                    interactionSource = playInteraction,
                    modifier = Modifier
                        .size(glyphSlot)
                        .graphicsLayer {
                            val s = if (elasticButtons) playScale else 1f
                            scaleX = s
                            scaleY = s
                        },
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(if (isPlaying) R.string.pause else R.string.play),
                        tint = contentColor,
                        modifier = Modifier.size(glyphSize),
                    )
                }
            }
            // Dropped inline: the collapsed row is sharing its width with the
            // tab pill and the Search circle, and the title is what has to
            // survive that, not a second transport button.
            if (!isInline) {
                Spacer(Modifier.width(8.dp))
                val nextInteraction = remember { MutableInteractionSource() }
                val nextScale = rememberMiniPlayerElasticScale(
                    interactionSource = nextInteraction,
                    enabled = elasticButtons && !controlsLocked,
                )
                val (nextKickOffsetPx, triggerNextKick) = rememberMiniPlayerNextKick(
                    enabled = elasticButtons && !controlsLocked,
                )
                IconButton(
                    onClick = {
                        skipDirection = 1
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        haptics.play(Haptic.SkipNext)
                        triggerNextKick()
                        onNext()
                    },
                    enabled = !controlsLocked,
                    interactionSource = nextInteraction,
                    modifier = Modifier
                        .size(glyphSlot)
                        .graphicsLayer {
                            val s = if (elasticButtons && !controlsLocked) nextScale else 1f
                            scaleX = s
                            scaleY = s
                            translationX = if (elasticButtons && !controlsLocked) nextKickOffsetPx else 0f
                        },
                ) {
                    MiniPlayerNextGlyph(
                        tint = contentColor.copy(alpha = if (controlsLocked) 0.3f else 1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassTabIcon(
    icon: ImageVector,
    contentDescription: String?,
    tint: Color,
    isSelected: Boolean,
    tabIndex: Int,
    isWinterTheme: Boolean,
    reduceAnimation: Boolean,
) {
    val iconScale by animateFloatAsState(
        targetValue = if (isSelected) 1.10f else 1.0f,
        animationSpec = if (reduceAnimation) snap() else spring(dampingRatio = 0.6f, stiffness = 400f),
        label = "glassTabScale",
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(25.dp)
            .graphicsLayer {
                scaleX = iconScale
                scaleY = iconScale
            },
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.fillMaxSize(),
        )
        if (isWinterTheme) {
            WinterIconSnowCap(tabIndex = tabIndex)
        }
    }
}
