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
package com.music.bitchord.ui

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.music.bitchord.data.settings.AppDesignStyle
import com.music.bitchord.data.settings.SongSwipeAction
import com.music.bitchord.data.settings.ArtistSort
import com.music.bitchord.data.settings.LibrarySort
import com.music.bitchord.data.settings.LibrarySourceFilter
import com.music.bitchord.data.settings.LibraryViewMode
import com.music.bitchord.data.settings.LibraryViewType
import com.music.bitchord.data.settings.SpeedDialLayoutMode
import com.music.bitchord.data.settings.SpeedDialSource
import com.music.bitchord.data.settings.SpeedDialTileStyle
import com.music.bitchord.data.stats.ActivityStatsSnapshot
import com.music.bitchord.data.model.ShelfItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * What the shared pages — Home, Explore, Library, Search and the rows they are
 * built from — need from the app around them: a handful of the user's settings
 * and which tracks are on disk. The phone answers from `AppSettings` and
 * `Downloads`, the desktop from its own stores; the pages read the same values
 * either way. Installed once at start, beside [com.music.bitchord.ui.player.PlayerPlatform].
 */
interface AppUiHost {
    /** Visual design style (ChordPlay modern vs Classic BitChord). */
    val appDesignStyle: StateFlow<AppDesignStyle>
        get() = MutableStateFlow(AppDesignStyle.CHORDPLAY)

    /** True when dynamic song artwork palette is actively driving the theme (false for presets & custom preserved styles). */
    val isDynamicTheme: StateFlow<Boolean>
        get() = MutableStateFlow(true)

    /** A swipe on a track row plays it next rather than adding it to the end of the queue. */
    val swipeToPlayNext: StateFlow<Boolean>

    val songSwipeRightAction: StateFlow<SongSwipeAction>
        get() = MutableStateFlow(SongSwipeAction.PLAY_NEXT)

    val songSwipeLeftAction: StateFlow<SongSwipeAction>
        get() = MutableStateFlow(SongSwipeAction.ADD_TO_QUEUE)

    /** Home's Recents shelf as a paged list of rows or as a row of cards. */
    val homeRecentsViewType: StateFlow<LibraryViewType>

    fun setHomeRecentsViewType(value: LibraryViewType)

    /** Playlist browse ids pinned to the front of the Library's Playlists shelf, in pin order. */
    val pinnedPlaylists: StateFlow<List<String>>

    /** Items pinned to Home Speed Dial grid. */
    val pinnedSpeedDial: StateFlow<List<ShelfItem>>
        get() = MutableStateFlow(emptyList())

    fun togglePinSpeedDial(item: ShelfItem): Boolean = false

    /** How a Library "Show all" grid is ordered. */
    val librarySort: StateFlow<LibrarySort>

    fun setLibrarySort(value: LibrarySort) {}

    /** Dedicated ordering for Library -> Artists. */
    val artistSort: StateFlow<ArtistSort>
        get() = MutableStateFlow(ArtistSort.DEFAULT)

    fun setArtistSort(value: ArtistSort) {}

    /** Local song/collection play counts, lastPlayedAt, and modifiedAt timestamps. */
    val activityStats: StateFlow<ActivityStatsSnapshot>
        get() = MutableStateFlow(ActivityStatsSnapshot())

    /** Display mode for a Library "Show all" page: grid cards or full-width list rows. */
    val libraryViewMode: StateFlow<LibraryViewMode>
        get() = MutableStateFlow(LibraryViewMode.GRID)

    fun setLibraryViewMode(value: LibraryViewMode) {}

    /** Active top-level source filter for the Library screen switcher. */
    val librarySourceFilter: StateFlow<LibrarySourceFilter>
        get() = MutableStateFlow(LibrarySourceFilter.ALL)

    fun setLibrarySourceFilter(value: LibrarySourceFilter) {}

    /** Layout mode for the Speed Dial section on Home. */
    val speedDialLayoutMode: StateFlow<SpeedDialLayoutMode>
        get() = MutableStateFlow(SpeedDialLayoutMode.THREE_BY_THREE)

    fun setSpeedDialLayoutMode(value: SpeedDialLayoutMode) {}

    val speedDialSource: StateFlow<SpeedDialSource>
        get() = MutableStateFlow(SpeedDialSource.SMART_BLEND)

    fun setSpeedDialSource(value: SpeedDialSource) {}

    val speedDialTileStyle: StateFlow<SpeedDialTileStyle>
        get() = MutableStateFlow(SpeedDialTileStyle.FROSTED_GLASS)

    fun setSpeedDialTileStyle(value: SpeedDialTileStyle) {}

    val speedDialShowLabels: StateFlow<Boolean>
        get() = MutableStateFlow(true)

    fun setSpeedDialShowLabels(value: Boolean) {}

    val speedDialLabelOverrides: StateFlow<Set<String>>
        get() = MutableStateFlow(emptySet())

    fun toggleSpeedDialTileLabel(item: ShelfItem) {}

    val speedDialShowPinBadge: StateFlow<Boolean>
        get() = MutableStateFlow(true)

    fun setSpeedDialShowPinBadge(value: Boolean) {}

    val speedDialShowMixes: StateFlow<Boolean>
        get() = MutableStateFlow(true)

    fun setSpeedDialShowMixes(value: Boolean) {}

    val speedDialShowArtists: StateFlow<Boolean>
        get() = MutableStateFlow(false)

    fun setSpeedDialShowArtists(value: Boolean) {}

    val speedDialShowChordWave: StateFlow<Boolean>
        get() = MutableStateFlow(true)

    fun setSpeedDialShowChordWave(value: Boolean) {}

    val hiddenSpeedDialIds: StateFlow<Set<String>>
        get() = MutableStateFlow(emptySet())

    fun hideFromSpeedDial(item: ShelfItem) {}

    fun resetHiddenSpeedDial() {}

    fun reorderPinnedSpeedDial(reordered: List<ShelfItem>) {}

    val spotifyConnected: StateFlow<Boolean>
        get() = MutableStateFlow(false)

    /** Custom arrangement order for Home sections by feed shelf title or [HomeShelfSlot] token. */
    val homeShelfOrder: StateFlow<List<String>>
        get() = MutableStateFlow(emptyList())

    /** Hidden Home sections by feed shelf title or [HomeShelfSlot] token. */
    val hiddenHomeShelves: StateFlow<Set<String>>
        get() = MutableStateFlow(emptySet())

    /** Whether the ChordPlay Melody entry card is shown on Home. */
    val homeMelodyVisible: StateFlow<Boolean>
        get() = MutableStateFlow(true)

    /** Whether the Replay entry card is shown on Home. */
    val homeReplayVisible: StateFlow<Boolean>
        get() = MutableStateFlow(true)

    /** Hides music video shelves and cards from Home. */
    val hideHomeVideos: StateFlow<Boolean>
        get() = MutableStateFlow(false)

    /** Displays music video cards as 1:1 squares rather than 16:9 thumbnails. */
    val squareVideoThumbnails: StateFlow<Boolean>
        get() = MutableStateFlow(false)

    val reduceDynamicBlur: StateFlow<Boolean>
        get() = MutableStateFlow(false)

    val reduceAnimation: StateFlow<Boolean>
        get() = MutableStateFlow(false)

    val disableInfiniteLoops: StateFlow<Boolean>
        get() = reduceAnimation

    val idleAnimationFrameMs: StateFlow<Long>
        get() = MutableStateFlow(0L)

    /** Fires once when the launch splash iris (or crossfade) settles. */
    val launchIrisSettled: StateFlow<Boolean>
        get() = DefaultIrisSettled

    /** True when the effective app-wide surface style is [Optical Glass v3]. */
    val isGlassV3Active: StateFlow<Boolean>
        get() = DefaultGlassV3Active

    /**
     * Non-default-parameter implementation hook for [chromeSurfaceModifier].
     *
     * Kept free of default parameter values because `@Composable` interface
     * methods with both default parameters and a default body (`= null`) can
     * be constant-folded to `null` by R8 through Compose's generated
     * `$ComposeDefaultImpls.*$default` bridge.
     */
    @Composable
    fun resolveChromeSurfaceModifier(
        shape: CornerBasedShape,
        accentColor: Color?,
        active: Boolean,
        isContainer: Boolean,
    ): Modifier? = null

    /** Video ids of the tracks already downloaded, for the mark on their rows. */
    @Composable
    fun downloadedIds(): Set<String>
}

/**
 * Returns a non-recursive 4-style surface modifier for inline Home, Library,
 * Explore, and Search chrome (`MoodFilterChips`, `Your Space` capsule,
 * `PillSegmentedControl`, filter/action pills), or `null` when unavailable.
 */
@Composable
fun AppUiHost.chromeSurfaceModifier(
    shape: CornerBasedShape,
    accentColor: Color? = null,
    active: Boolean = false,
    isContainer: Boolean = false,
): Modifier? = resolveChromeSurfaceModifier(
    shape = shape,
    accentColor = accentColor,
    active = active,
    isContainer = isContainer,
)

private val DefaultIrisSettled = MutableStateFlow(true)
private val DefaultGlassV3Active = MutableStateFlow(false)

object AppUi {
    @Volatile
    private var installed: AppUiHost? = null

    fun install(host: AppUiHost) {
        installed = host
    }

    val host: AppUiHost
        get() = checkNotNull(installed) { "AppUi.install was not called" }

    val hostOrNull: AppUiHost?
        get() = installed
}

/**
 * Whether the feeds answer a pull at the top with a refresh.
 *
 * On a phone that is a drag with a finger. A window has no such gesture — only
 * the mouse wheel, which scrolling up past the top of a page would turn into a
 * refresh nobody asked for — so the desktop switches it off.
 */
val LocalPullToRefreshEnabled = staticCompositionLocalOf { true }

/**
 * Whether the app is connected to Android Auto, Automotive OS, or in In-Car display mode.
 */
val LocalCarConnected = staticCompositionLocalOf { false }

