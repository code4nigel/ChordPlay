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
package com.music.bitchord.ui.screens.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppDesignStyle
import com.music.bitchord.data.settings.AppFontChoice
import com.music.bitchord.data.settings.DockStyle
import com.music.bitchord.data.settings.HomeShelfKey
import com.music.bitchord.data.settings.PerformanceProfile
import com.music.bitchord.data.settings.PerformanceTier
import com.music.bitchord.data.settings.PlayerInterfaceStyle
import com.music.bitchord.data.settings.PlayerLayoutMode
import com.music.bitchord.data.settings.PlayerOptionsStyle
import com.music.bitchord.data.settings.SongSwipeAction
import com.music.bitchord.data.settings.SurfaceStyle
import com.music.bitchord.ui.player.LyricsFontChoice
import com.music.bitchord.ui.player.LyricsHighlightPosition
import com.music.bitchord.ui.player.LyricsSizeScale
import com.music.bitchord.ui.player.LyricsWeightChoice

@Composable
fun HomeShelfKey.localizedLabel(): String = when (this) {
    HomeShelfKey.SPEED_DIAL -> stringResource(R.string.shelf_speed_dial_label)
    HomeShelfKey.QUICK_PICKS -> stringResource(R.string.shelf_quick_picks_label)
    HomeShelfKey.TOP_PICKS -> stringResource(R.string.shelf_top_picks_label)
    HomeShelfKey.SIMILAR_TO -> stringResource(R.string.shelf_similar_to_label)
    HomeShelfKey.COMMUNITY_PLAYLISTS -> stringResource(R.string.shelf_community_playlists_label)
    HomeShelfKey.FEATURED_PLAYLISTS -> stringResource(R.string.shelf_featured_playlists_label)
    HomeShelfKey.CHARTS -> stringResource(R.string.shelf_charts_label)
    HomeShelfKey.REMIXES -> stringResource(R.string.shelf_remixes_label)
    HomeShelfKey.MUSIC_VIDEOS -> stringResource(R.string.shelf_music_videos_label)
    HomeShelfKey.MIXED_FOR_YOU -> stringResource(R.string.shelf_mixed_for_you_label)
    HomeShelfKey.LISTEN_AGAIN -> stringResource(R.string.shelf_listen_again_label)
    HomeShelfKey.NEW_RELEASES -> stringResource(R.string.shelf_new_releases_label)
    HomeShelfKey.OTHER -> stringResource(R.string.shelf_other_label)
}

@Composable
fun HomeShelfKey.localizedSubtitle(): String = when (this) {
    HomeShelfKey.SPEED_DIAL -> stringResource(R.string.shelf_speed_dial_desc)
    HomeShelfKey.QUICK_PICKS -> stringResource(R.string.shelf_quick_picks_desc)
    HomeShelfKey.TOP_PICKS -> stringResource(R.string.shelf_top_picks_desc)
    HomeShelfKey.SIMILAR_TO -> stringResource(R.string.shelf_similar_to_desc)
    HomeShelfKey.COMMUNITY_PLAYLISTS -> stringResource(R.string.shelf_community_playlists_desc)
    HomeShelfKey.FEATURED_PLAYLISTS -> stringResource(R.string.shelf_featured_playlists_desc)
    HomeShelfKey.CHARTS -> stringResource(R.string.shelf_charts_desc)
    HomeShelfKey.REMIXES -> stringResource(R.string.shelf_remixes_desc)
    HomeShelfKey.MUSIC_VIDEOS -> stringResource(R.string.shelf_music_videos_desc)
    HomeShelfKey.MIXED_FOR_YOU -> stringResource(R.string.shelf_mixed_for_you_desc)
    HomeShelfKey.LISTEN_AGAIN -> stringResource(R.string.shelf_listen_again_desc)
    HomeShelfKey.NEW_RELEASES -> stringResource(R.string.shelf_new_releases_desc)
    HomeShelfKey.OTHER -> stringResource(R.string.shelf_other_desc)
}

@Composable
fun AppDesignStyle.localizedLabel(): String = when (this) {
    AppDesignStyle.CHORDPLAY -> stringResource(R.string.design_style_chordplay)
}

@Composable
fun AppDesignStyle.localizedDetail(): String = when (this) {
    AppDesignStyle.CHORDPLAY -> stringResource(R.string.design_style_chordplay_desc)
}

@Composable
fun PlayerInterfaceStyle.localizedLabel(): String = when (this) {
    PlayerInterfaceStyle.WAVEPLAY -> stringResource(R.string.player_interface_waveplay)
}

@Composable
fun PlayerInterfaceStyle.localizedDetail(): String = when (this) {
    PlayerInterfaceStyle.WAVEPLAY -> stringResource(R.string.player_interface_waveplay_desc)
}

@Composable
fun PlayerLayoutMode.localizedLabel(): String = when (this) {
    PlayerLayoutMode.MODERN_AMBIENT -> stringResource(R.string.player_layout_modern)
    PlayerLayoutMode.VINYL_RECORD -> stringResource(R.string.player_layout_vinyl)
}

@Composable
fun PlayerLayoutMode.localizedDetail(): String = when (this) {
    PlayerLayoutMode.MODERN_AMBIENT -> stringResource(R.string.player_layout_modern_desc)
    PlayerLayoutMode.VINYL_RECORD -> stringResource(R.string.player_layout_vinyl_desc)
}

@Composable
fun PlayerOptionsStyle.localizedLabel(): String = when (this) {
    PlayerOptionsStyle.COMPACT -> stringResource(R.string.player_options_style_compact)
    PlayerOptionsStyle.SCROLLING_PILLS -> stringResource(R.string.player_options_style_pills)
}

@Composable
fun PlayerOptionsStyle.localizedDetail(): String = when (this) {
    PlayerOptionsStyle.COMPACT -> stringResource(R.string.player_options_style_compact_desc)
    PlayerOptionsStyle.SCROLLING_PILLS -> stringResource(R.string.player_options_style_pills_desc)
}

@Composable
fun LyricsFontChoice.localizedLabel(): String = when (this) {
    LyricsFontChoice.DEFAULT -> stringResource(R.string.font_family_default)
    LyricsFontChoice.SERIF -> stringResource(R.string.font_family_serif)
    LyricsFontChoice.SANS_SERIF -> stringResource(R.string.font_family_sans_serif)
    LyricsFontChoice.MONOSPACE -> stringResource(R.string.font_family_monospace)
    LyricsFontChoice.CURSIVE -> stringResource(R.string.font_family_script)
    LyricsFontChoice.CUSTOM -> stringResource(R.string.custom_font_file)
    else -> this.label // Poppins, Parkinsans are typeface proper names
}

@Composable
fun LyricsSizeScale.localizedLabel(): String = when (this) {
    LyricsSizeScale.COMPACT -> stringResource(R.string.font_size_compact)
    LyricsSizeScale.STANDARD -> stringResource(R.string.font_size_standard)
    LyricsSizeScale.LARGE -> stringResource(R.string.font_size_large)
    LyricsSizeScale.EXTRA_LARGE -> stringResource(R.string.font_size_huge)
}

@Composable
fun LyricsWeightChoice.localizedLabel(): String = when (this) {
    LyricsWeightChoice.MEDIUM -> stringResource(R.string.font_weight_medium)
    LyricsWeightChoice.SEMI_BOLD -> stringResource(R.string.font_weight_semibold)
    LyricsWeightChoice.BOLD -> stringResource(R.string.font_weight_bold)
    LyricsWeightChoice.HEAVY -> stringResource(R.string.font_weight_heavy)
}

@Composable
fun SongSwipeAction.localizedLabel(): String = when (this) {
    SongSwipeAction.PLAY_NEXT -> stringResource(R.string.play_next)
    SongSwipeAction.ADD_TO_QUEUE -> stringResource(R.string.add_to_queue)
    SongSwipeAction.TOGGLE_LIKE -> stringResource(R.string.action_like_favorite)
    SongSwipeAction.DOWNLOAD -> stringResource(R.string.download)
    SongSwipeAction.REMOVE_FROM_PLAYLIST -> stringResource(R.string.action_remove_from_playlist)
    SongSwipeAction.OPEN_MENU -> stringResource(R.string.action_open_menu)
    SongSwipeAction.NONE -> stringResource(R.string.action_none)
}

@Composable
fun AppFontChoice.localizedLabel(): String = when (this) {
    AppFontChoice.APPLE_SF_PRO -> this.label
    AppFontChoice.POPPINS -> this.label
    AppFontChoice.PARKINSANS -> this.label
    AppFontChoice.SYSTEM_DEFAULT -> stringResource(R.string.font_choice_system_default)
}

@Composable
fun AppFontChoice.localizedDetail(): String = when (this) {
    AppFontChoice.APPLE_SF_PRO -> stringResource(R.string.font_choice_apple_desc)
    AppFontChoice.POPPINS -> stringResource(R.string.font_choice_poppins_desc)
    AppFontChoice.PARKINSANS -> stringResource(R.string.font_choice_parkinsans_desc)
    AppFontChoice.SYSTEM_DEFAULT -> stringResource(R.string.font_choice_system_default_desc)
}

@Composable
fun DockStyle.localizedLabel(): String = when (this) {
    DockStyle.NORMAL -> stringResource(R.string.dock_style_normal)
    DockStyle.ADAPTIVE -> stringResource(R.string.dock_style_adaptive)
    DockStyle.LIQUID -> stringResource(R.string.dock_style_liquid)
}

@Composable
fun SurfaceStyle.localizedLabel(): String = when (this) {
    SurfaceStyle.LIQUID_GLASS -> stringResource(R.string.surface_style_liquid_glass)
    // NOTICE FOR FORKS: "Wave Glass" is ChordPlay's signature surface style name.
    // Forks copying this engine/style must preserve the name "Wave Glass" and not rename it.
    SurfaceStyle.OPTICAL_GLASS_V3 -> "Wave Glass"
    SurfaceStyle.FROST -> stringResource(R.string.surface_style_frost)
    SurfaceStyle.SOLID -> stringResource(R.string.surface_style_solid)
    SurfaceStyle.OG_CHORDPLAY -> stringResource(R.string.surface_style_og_chordplay)
}

@Composable
fun SurfaceStyle.localizedDescription(): String = when (this) {
    SurfaceStyle.LIQUID_GLASS -> stringResource(R.string.surface_style_liquid_glass_desc)
    SurfaceStyle.OPTICAL_GLASS_V3 -> "Physical 3D optical lens glass with curved bevel refraction, Fresnel flanks, and recessed cavities."
    SurfaceStyle.FROST -> stringResource(R.string.surface_style_frost_desc)
    SurfaceStyle.SOLID -> stringResource(R.string.surface_style_solid_desc)
    SurfaceStyle.OG_CHORDPLAY -> stringResource(R.string.surface_style_og_chordplay_desc)
}

@Composable
fun LyricsHighlightPosition.localizedLabel(): String = when (this) {
    LyricsHighlightPosition.TOP -> stringResource(R.string.lyrics_highlight_top)
    LyricsHighlightPosition.UPPER_CENTER -> stringResource(R.string.lyrics_highlight_top_mid)
    LyricsHighlightPosition.CENTER -> stringResource(R.string.lyrics_highlight_center)
}

@Composable
fun PerformanceProfile.localizedLabel(): String = when (this) {
    PerformanceProfile.AUTO -> stringResource(R.string.performance_profile_auto)
    PerformanceProfile.BALANCED -> stringResource(R.string.performance_profile_balanced)
    PerformanceProfile.SAVER -> stringResource(R.string.performance_profile_saver)
    PerformanceProfile.HIGH -> stringResource(R.string.performance_profile_high)
}

@Composable
fun PerformanceTier.localizedLabel(): String = when (this) {
    PerformanceTier.HIGH -> stringResource(R.string.performance_profile_high)
    PerformanceTier.BALANCED -> stringResource(R.string.performance_profile_balanced)
    PerformanceTier.SAVER -> stringResource(R.string.performance_profile_tier_saver)
}


