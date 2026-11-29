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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.SpeedDialLayoutMode
import com.music.bitchord.data.settings.SpeedDialSource
import com.music.bitchord.data.settings.SpeedDialTileStyle
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.customize_your_space
import com.music.bitchord.sharedui.resources.speed_dial_artist_dial
import com.music.bitchord.sharedui.resources.speed_dial_chord_wave
import com.music.bitchord.sharedui.resources.speed_dial_layout
import com.music.bitchord.sharedui.resources.speed_dial_mixes_dial
import com.music.bitchord.sharedui.resources.speed_dial_picks
import com.music.bitchord.sharedui.resources.speed_dial_reset_hidden
import com.music.bitchord.sharedui.resources.speed_dial_show_names
import com.music.bitchord.sharedui.resources.speed_dial_show_pins
import com.music.bitchord.sharedui.resources.speed_dial_tile_border
import com.music.bitchord.sharedui.resources.your_space_drag_hint
import com.music.bitchord.ui.AppUi
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.player.PlayerPlatform
import dev.chrisbanes.haze.HazeState
import org.jetbrains.compose.resources.stringResource

/**
 * Frosted glass live customization sheet for ChordPlay's "Your Space" section.
 * Uses ChordPlay's Apple-style [PillSegmentedControl], [IosSwitch], and frosted
 * squircle action capsules while keeping a light scrim so live layout changes stay visible.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YourSpaceCustomizeSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    hazeState: HazeState? = null,
) {
    if (!visible) return

    val layoutMode by AppUi.host.speedDialLayoutMode.collectAsStateWithLifecycle()
    val source by AppUi.host.speedDialSource.collectAsStateWithLifecycle()
    val tileStyle by AppUi.host.speedDialTileStyle.collectAsStateWithLifecycle()
    val showLabels by AppUi.host.speedDialShowLabels.collectAsStateWithLifecycle()
    val showPinBadge by AppUi.host.speedDialShowPinBadge.collectAsStateWithLifecycle()
    val showMixes by AppUi.host.speedDialShowMixes.collectAsStateWithLifecycle()
    val showArtists by AppUi.host.speedDialShowArtists.collectAsStateWithLifecycle()
    val showChordWave by AppUi.host.speedDialShowChordWave.collectAsStateWithLifecycle()
    val hiddenIds by AppUi.host.hiddenSpeedDialIds.collectAsStateWithLifecycle()
    val spotifyConnected by AppUi.host.spotifyConnected.collectAsStateWithLifecycle()
    val reduceDynamicBlur by PlayerPlatform.host.settings.reduceDynamicBlur.collectAsStateWithLifecycle()

    val haptics = rememberHaptics()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val accent = MaterialTheme.colorScheme.primary

    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val baseSurface = if (isDark) Color(0xFF16181F) else Color(0xFFF6F7FA)
    val borderColor = if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)
    val groupShape = SmoothCornerShape(16.dp)
    val pillShape = remember { SquirclePillShape() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = sheetShape,
        containerColor = Color.Transparent,
        scrimColor = Color.Black.copy(alpha = 0.24f),
        dragHandle = null,
    ) {
        val frostModifier = if (hazeState != null && !reduceDynamicBlur) {
            Modifier
                .clip(sheetShape)
                .optimizedHazeEffect(
                    state = hazeState,
                    style = menuFrost(baseSurface, alpha = 0.78f),
                )
        } else {
            Modifier
                .clip(sheetShape)
                .background(baseSurface.copy(alpha = 0.96f))
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(frostModifier)
                .border(1.dp, borderColor, sheetShape)
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
        ) {
            // Drag pill
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 36.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)),
                )
            }

            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.verticalGradient(
                                0f to accent.copy(alpha = 0.22f),
                                1f to accent.copy(alpha = 0.10f),
                            ),
                        )
                        .border(
                            0.5.dp,
                            accent.copy(alpha = 0.35f),
                            CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(Res.string.customize_your_space),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(Res.string.your_space_drag_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                modifier = Modifier.padding(vertical = 8.dp),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Layout Selector
                val layoutOptions = SpeedDialLayoutMode.entries
                val layoutLabels = listOf("2×4", "3×3", "List")
                SheetSegmentedSection(
                    title = stringResource(Res.string.speed_dial_layout),
                    labels = layoutLabels,
                    selectedIndex = layoutOptions.indexOf(layoutMode).coerceAtLeast(0),
                    accent = accent,
                    isDark = isDark,
                    onSelect = { idx ->
                        AppUi.host.setSpeedDialLayoutMode(layoutOptions[idx])
                    },
                )

                // Picks Source Selector
                val sources = SpeedDialSource.choices(spotifyConnected)
                val activeSource = source.effective(spotifyConnected)
                SheetSegmentedSection(
                    title = stringResource(Res.string.speed_dial_picks),
                    labels = sources.map { it.label },
                    selectedIndex = sources.indexOf(activeSource).coerceAtLeast(0),
                    accent = accent,
                    isDark = isDark,
                    onSelect = { idx ->
                        AppUi.host.setSpeedDialSource(sources[idx])
                    },
                )

                // Tile Style Selector (applicable in 3-column artwork grids)
                val tileStyles = SpeedDialTileStyle.entries
                SheetSegmentedSection(
                    title = stringResource(Res.string.speed_dial_tile_border),
                    labels = listOf("Minimal", "Bevel", "Glass"),
                    selectedIndex = tileStyles.indexOf(tileStyle).coerceAtLeast(0),
                    accent = accent,
                    isDark = isDark,
                    onSelect = { idx ->
                        AppUi.host.setSpeedDialTileStyle(tileStyles[idx])
                    },
                )

                // Toggles (grouped Apple-style inset card with IosSwitch)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(groupShape)
                        .background(
                            if (isDark) Color.White.copy(alpha = 0.055f) else Color.Black.copy(alpha = 0.04f),
                        )
                        .border(
                            0.5.dp,
                            if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.07f),
                            groupShape,
                        ),
                ) {
                    SheetSwitchRow(
                        label = stringResource(Res.string.speed_dial_mixes_dial),
                        checked = showMixes,
                        onCheckedChange = AppUi.host::setSpeedDialShowMixes,
                    )
                    RowHairline(isDark)
                    SheetSwitchRow(
                        label = stringResource(Res.string.speed_dial_artist_dial),
                        checked = showArtists,
                        onCheckedChange = AppUi.host::setSpeedDialShowArtists,
                    )
                    RowHairline(isDark)
                    SheetSwitchRow(
                        label = stringResource(Res.string.speed_dial_chord_wave),
                        checked = showChordWave,
                        onCheckedChange = AppUi.host::setSpeedDialShowChordWave,
                    )
                    RowHairline(isDark)
                    SheetSwitchRow(
                        label = stringResource(Res.string.speed_dial_show_names),
                        checked = showLabels,
                        onCheckedChange = AppUi.host::setSpeedDialShowLabels,
                    )
                    RowHairline(isDark)
                    SheetSwitchRow(
                        label = stringResource(Res.string.speed_dial_show_pins),
                        checked = showPinBadge,
                        onCheckedChange = AppUi.host::setSpeedDialShowPinBadge,
                    )
                }

                AnimatedVisibility(visible = hiddenIds.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .frostedGlassFill(
                                tint = accent.copy(alpha = if (isDark) 0.18f else 0.12f),
                                shape = pillShape,
                                dark = isDark,
                            )
                            .clickable(role = Role.Button) {
                                haptics.play(Haptic.Select)
                                AppUi.host.resetHiddenSpeedDial()
                            }
                            .padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${stringResource(Res.string.speed_dial_reset_hidden)} (${hiddenIds.size})",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = accent,
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun SheetSegmentedSection(
    title: String,
    labels: List<String>,
    selectedIndex: Int,
    accent: Color,
    isDark: Boolean,
    onSelect: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.2.sp,
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        PillSegmentedControl(
            options = labels,
            selectedIndex = selectedIndex,
            onSelect = onSelect,
            accentColor = accent,
            forceDarkSurface = isDark,
            labelHorizontalPadding = 12.dp,
        )
    }
}

@Composable
private fun SheetSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(role = Role.Switch) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).padding(end = 12.dp),
        )
        IosSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun RowHairline(isDark: Boolean) {
    HorizontalDivider(
        thickness = 0.5.dp,
        color = (if (isDark) Color.White else Color.Black).copy(alpha = 0.08f),
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}
