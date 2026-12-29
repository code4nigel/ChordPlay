/*
 * Ported from TeamBitChord/BitChord v1.12 & Sayan201/YouPlay, adapted for ChordPlay
 * with a pinned live preview pane.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.music.bitchord.ui.screens.settings.sections

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CropPortrait
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Height
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ScreenLockPortrait
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.LockScreenGlassStyle
import com.music.bitchord.data.settings.ProgressBarStyle
import java.util.Locale
import com.music.bitchord.lockscreen.LockScreenAccess
import com.music.bitchord.lockscreen.LockScreenLivePreview
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.screens.ROW_INSET
import com.music.bitchord.ui.screens.RowDivider
import com.music.bitchord.ui.screens.SegmentedControl
import com.music.bitchord.ui.screens.SettingsGroup
import com.music.bitchord.ui.screens.SettingsRow

/**
 * Settings -> Lock Screen: ChordPlay lock screen player options (ported from YouPlay / BitChord)
 * paired with a pinned live preview card that updates instantaneously as options are adjusted.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LockScreenSection(
    onBack: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lockScreenPlayer by AppSettings.lockScreenPlayer.collectAsStateWithLifecycle()
    val lockScreenWhenPaused by AppSettings.lockScreenWhenPaused.collectAsStateWithLifecycle()
    val lockScreenLargeClock by AppSettings.lockScreenLargeClock.collectAsStateWithLifecycle()
    val lockScreenAnimatedArtwork by AppSettings.lockScreenAnimatedArtwork.collectAsStateWithLifecycle()
    val lockScreenTallArtwork by AppSettings.lockScreenTallArtwork.collectAsStateWithLifecycle()
    val lockScreenQuickActions by AppSettings.lockScreenQuickActions.collectAsStateWithLifecycle()
    val lockScreenKeepAwake by AppSettings.lockScreenKeepAwake.collectAsStateWithLifecycle()
    val lockScreenSeekbarStyle by AppSettings.lockScreenSeekbarStyle.collectAsStateWithLifecycle()
    val lockScreenGlassStyle by AppSettings.lockScreenGlassStyle.collectAsStateWithLifecycle()
    val lockScreenClockScale by AppSettings.lockScreenClockScale.collectAsStateWithLifecycle()
    val playerProgressBarStyle by AppSettings.progressBarStyle.collectAsStateWithLifecycle()
    val activeArtworkUrl by AppSettings.activeTrackArtworkUrl.collectAsStateWithLifecycle()
    val effectiveSeekbarStyle = lockScreenSeekbarStyle ?: playerProgressBarStyle

    var lockAccess by remember { mutableStateOf(LockScreenAccess.granted(context)) }
    var enableOnReturn by rememberSaveable { mutableStateOf(false) }

    LifecycleResumeEffect(Unit) {
        lockAccess = LockScreenAccess.granted(context)
        if (enableOnReturn) {
            enableOnReturn = false
            if (lockAccess) AppSettings.setLockScreenPlayer(true)
        }
        onPauseOrDispose {}
    }

    val setLockScreenPlayer: (Boolean) -> Unit = { on ->
        when {
            !on -> AppSettings.setLockScreenPlayer(false)
            lockAccess -> AppSettings.setLockScreenPlayer(true)
            else -> {
                enableOnReturn = true
                LockScreenAccess.openNextMissing(context)
            }
        }
    }

    val scrollState = rememberScrollState()
    val previewHeight = (LocalConfiguration.current.screenHeightDp * 0.28f).coerceIn(190f, 260f).dp

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(top = contentPadding.calculateTopPadding()),
    ) {
        Text(
            text = stringResource(R.string.lock_screen_title),
            style = MaterialTheme.typography.displayLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
        )

        // Pinned live preview card — updates instantaneously with clock, seekbar, artwork & quick action toggles.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .height(previewHeight)
                    .clip(RoundedCornerShape(22.dp))
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(22.dp),
                    ),
            ) {
                LockScreenLivePreview(
                    largeClock = lockScreenLargeClock,
                    clockScale = lockScreenClockScale,
                    glassStyle = lockScreenGlassStyle,
                    tallArtwork = lockScreenTallArtwork,
                    quickActions = lockScreenQuickActions,
                    seekbarStyle = effectiveSeekbarStyle,
                    artworkUrl = activeArtworkUrl,
                    title = stringResource(R.string.lock_screen_sample_title),
                    artist = stringResource(R.string.lock_screen_sample_artist),
                    modifier = Modifier.height(previewHeight),
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(bottom = contentPadding.calculateBottomPadding() + 24.dp),
        ) {
            SettingsGroup(
                header = stringResource(R.string.lock_screen_title),
                footer = stringResource(R.string.lock_screen_footer),
            ) {
                SettingsRow(
                    icon = Icons.Rounded.Lock,
                    title = stringResource(R.string.lock_screen_player),
                    subtitle = stringResource(R.string.lock_screen_player_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = lockScreenPlayer,
                            onCheckedChange = setLockScreenPlayer,
                        )
                    },
                    onClick = { setLockScreenPlayer(!lockScreenPlayer) },
                )
                if (lockScreenPlayer && !lockAccess) {
                    RowDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { LockScreenAccess.openNextMissing(context) }
                            .padding(start = ROW_INSET, end = ROW_INSET, top = 8.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.lock_screen_player_permission),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(R.string.lock_screen_player_permission_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                RowDivider()
                SettingsRow(
                    icon = Icons.Rounded.PlayCircle,
                    title = stringResource(R.string.lock_screen_when_paused),
                    subtitle = stringResource(R.string.lock_screen_when_paused_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = lockScreenWhenPaused,
                            onCheckedChange = AppSettings::setLockScreenWhenPaused,
                            enabled = lockScreenPlayer,
                        )
                    },
                    onClick = { if (lockScreenPlayer) AppSettings.setLockScreenWhenPaused(!lockScreenWhenPaused) },
                )
                RowDivider()
                SettingsRow(
                    icon = Icons.Rounded.Schedule,
                    title = stringResource(R.string.lock_screen_clock),
                    subtitle = stringResource(R.string.lock_screen_clock_subtitle),
                )
                SegmentedControl(
                    options = listOf(
                        stringResource(R.string.lock_screen_clock_large),
                        stringResource(R.string.lock_screen_clock_compact),
                    ),
                    selectedIndex = if (lockScreenLargeClock) 0 else 1,
                    onSelect = { AppSettings.setLockScreenLargeClock(it == 0) },
                    enabled = lockScreenPlayer,
                    modifier = Modifier.padding(start = ROW_INSET, end = ROW_INSET, bottom = 14.dp),
                )
                if (lockScreenLargeClock) {
                    RowDivider()
                    SettingsRow(
                        icon = Icons.Rounded.Height,
                        title = stringResource(R.string.lock_screen_clock_height),
                        subtitle = stringResource(R.string.lock_screen_clock_height_subtitle),
                        trailing = {
                            Text(
                                text = String.format(Locale.ROOT, "%.2fx", lockScreenClockScale),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    )
                    Slider(
                        value = lockScreenClockScale,
                        onValueChange = AppSettings::setLockScreenClockScale,
                        valueRange = 1.0f..1.7f,
                        enabled = lockScreenPlayer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = ROW_INSET, end = ROW_INSET, bottom = 10.dp),
                    )
                }
                RowDivider()
                SettingsRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = stringResource(R.string.lock_screen_glass_style),
                    subtitle = stringResource(R.string.lock_screen_glass_style_subtitle),
                )
                SegmentedControl(
                    options = listOf(
                        stringResource(R.string.lock_screen_glass_follow),
                        stringResource(R.string.lock_screen_glass_liquid),
                        stringResource(R.string.lock_screen_glass_wave),
                    ),
                    selectedIndex = LockScreenGlassStyle.entries.indexOf(lockScreenGlassStyle).coerceAtLeast(0),
                    onSelect = { index ->
                        LockScreenGlassStyle.entries.getOrNull(index)?.let(AppSettings::setLockScreenGlassStyle)
                    },
                    enabled = lockScreenPlayer,
                    modifier = Modifier.padding(start = ROW_INSET, end = ROW_INSET, bottom = 14.dp),
                )
                RowDivider()
                SettingsRow(
                    icon = Icons.Rounded.LinearScale,
                    title = stringResource(R.string.lock_screen_seekbar),
                    subtitle = stringResource(R.string.lock_screen_seekbar_subtitle),
                )
                val followLabel = stringResource(R.string.lock_screen_seekbar_follow_player)
                val seekbarChoices: List<Pair<ProgressBarStyle?, String>> = remember(followLabel) {
                    buildList {
                        add(null to followLabel)
                        ProgressBarStyle.entries.forEach { style ->
                            add(style to style.label)
                        }
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = ROW_INSET, end = ROW_INSET, bottom = 14.dp)
                        .alpha(if (lockScreenPlayer) 1f else 0.45f),
                ) {
                    seekbarChoices.forEach { (choice, label) ->
                        val selected = lockScreenSeekbarStyle == choice
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                            },
                            border = BorderStroke(
                                width = if (selected) 1.2.dp else 0.8.dp,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.78f)
                                } else {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
                                },
                            ),
                            modifier = Modifier.clickable(enabled = lockScreenPlayer) {
                                AppSettings.setLockScreenSeekbarStyle(choice)
                            },
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onBackground
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
                RowDivider()
                SettingsRow(
                    icon = Icons.Rounded.Animation,
                    title = stringResource(R.string.lock_screen_animated_artwork),
                    subtitle = stringResource(R.string.lock_screen_animated_artwork_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = lockScreenAnimatedArtwork,
                            onCheckedChange = AppSettings::setLockScreenAnimatedArtwork,
                            enabled = lockScreenPlayer,
                        )
                    },
                    onClick = { if (lockScreenPlayer) AppSettings.setLockScreenAnimatedArtwork(!lockScreenAnimatedArtwork) },
                )
                RowDivider()
                SettingsRow(
                    icon = Icons.Rounded.CropPortrait,
                    title = stringResource(R.string.lock_screen_tall_artwork),
                    subtitle = stringResource(R.string.lock_screen_tall_artwork_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = lockScreenTallArtwork,
                            onCheckedChange = AppSettings::setLockScreenTallArtwork,
                            enabled = lockScreenPlayer,
                        )
                    },
                    onClick = { if (lockScreenPlayer) AppSettings.setLockScreenTallArtwork(!lockScreenTallArtwork) },
                )
                RowDivider()
                SettingsRow(
                    icon = Icons.Rounded.FlashlightOn,
                    title = stringResource(R.string.lock_screen_quick_actions),
                    subtitle = stringResource(R.string.lock_screen_quick_actions_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = lockScreenQuickActions,
                            onCheckedChange = AppSettings::setLockScreenQuickActions,
                            enabled = lockScreenPlayer,
                        )
                    },
                    onClick = { if (lockScreenPlayer) AppSettings.setLockScreenQuickActions(!lockScreenQuickActions) },
                )
                RowDivider()
                SettingsRow(
                    icon = Icons.Rounded.ScreenLockPortrait,
                    title = stringResource(R.string.lock_screen_keep_awake),
                    subtitle = stringResource(R.string.lock_screen_keep_awake_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = lockScreenKeepAwake,
                            onCheckedChange = AppSettings::setLockScreenKeepAwake,
                            enabled = lockScreenPlayer,
                        )
                    },
                    onClick = { if (lockScreenPlayer) AppSettings.setLockScreenKeepAwake(!lockScreenKeepAwake) },
                )
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
