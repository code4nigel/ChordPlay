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
package com.music.bitchord.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.ProgressBarStyle
import com.music.bitchord.playback.SleepTimer
import com.music.bitchord.ui.player.ThinSlider
import com.music.bitchord.ui.theme.ArtworkPalette
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

/** End of track, preset durations, a custom picker, and a way to turn off an active timer. */
@Composable
internal fun SleepTimerPicker(palette: ArtworkPalette, onBack: () -> Unit) {
    val isMenu = LocalActionRowStyle.current == ActionRowStyle.Menu
    val chosen by SleepTimer.minutes.collectAsStateWithLifecycle()
    val afterTrack by SleepTimer.afterTrack.collectAsStateWithLifecycle()
    val countdown = sleepTimerCountdown()
    // A running timer no preset matches is a custom one: the row ticks and names it.
    val custom = chosen?.takeIf { it !in SleepTimer.PRESETS }
    var pickingCustom by remember { mutableStateOf(false) }

    if (pickingCustom) {
        CustomSleepTimerPage(
            palette = palette,
            initialMinutes = custom ?: 90,
            onBack = { pickingCustom = false },
            onStart = { minutes ->
                SleepTimer.start(minutes)
                onBack()
            },
        )
        return
    }

    Column(Modifier.fillMaxWidth()) {
        SleepTimerHeader(
            title = stringResource(R.string.sleep_timer),
            subtitle = when {
                countdown != null -> stringResource(R.string.pause_countdown, countdown)
                afterTrack -> stringResource(R.string.pause_after_song)
                else -> stringResource(R.string.pause_after_a_while)
            },
            palette = palette,
            onBack = onBack,
        )
        HorizontalDivider(thickness = 0.5.dp, color = palette.divider)

        // Finishing the song is the one people reach for at the end of a
        // listen, so it leads rather than sitting under the durations.
        SleepOption(
            label = stringResource(R.string.after_this_song),
            selected = afterTrack,
            accent = palette.accent,
            foreground = palette.onBackground,
        ) {
            SleepTimer.startAfterTrack()
            onBack()
        }
        SleepTimer.PRESETS.forEach { minutes ->
            SleepOption(
                label = if (minutes == 60) {
                    stringResource(R.string.one_hour)
                } else {
                    pluralStringResource(R.plurals.minute_count, minutes, minutes)
                },
                selected = minutes == chosen,
                accent = palette.accent,
                foreground = palette.onBackground,
            ) {
                SleepTimer.start(minutes)
                onBack()
            }
        }
        SleepOption(
            label = custom?.let {
                stringResource(R.string.sleep_timer_custom) + " · " + sleepDuration(it)
            } ?: stringResource(R.string.sleep_timer_custom),
            value = countdown.takeIf { custom != null },
            selected = custom != null,
            accent = palette.accent,
            foreground = palette.onBackground,
        ) { pickingCustom = true }
        if (chosen != null || afterTrack) {
            SleepActionRow(
                icon = Icons.Rounded.Close,
                label = stringResource(R.string.turn_off_timer),
                accent = palette.accent,
                foreground = palette.onBackground,
            ) {
                SleepTimer.cancel()
                onBack()
            }
        }
        if (!isMenu) Spacer(Modifier.height(12.dp))
    }
}

/** Back arrow, title and a line under it — the top of both sleep timer pages. */
@Composable
private fun SleepTimerHeader(
    title: String,
    subtitle: String,
    palette: ArtworkPalette,
    onBack: () -> Unit,
) {
    val isMenu = LocalActionRowStyle.current == ActionRowStyle.Menu
    val colors = iosMenuColors()
    val titleColor = if (isMenu) colors.label else palette.onBackground
    val subtitleColor = if (isMenu) colors.secondaryLabel else palette.onBackgroundVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 22.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
        ) {
            Icon(
                Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.back),
                tint = titleColor,
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = if (isMenu) Arrangement.spacedBy(1.dp) else Arrangement.Top,
        ) {
            Text(
                text = title,
                style = if (isMenu) {
                    MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 17.sp,
                        lineHeight = 21.sp,
                        letterSpacing = (-0.3).sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                } else {
                    MaterialTheme.typography.titleLarge
                },
                color = titleColor,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = if (isMenu) {
                        MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            lineHeight = 17.sp,
                        )
                    } else {
                        MaterialTheme.typography.bodyMedium
                    },
                    color = subtitleColor,
                )
            }
        }
    }
}

/**
 * Any length up to twelve hours: a large readout over [ThinSlider], with − and +
 * step buttons for a single step either way. Renders inside the host sheet or
 * menu so it inherits the active surface's colours.
 */
@Composable
private fun CustomSleepTimerPage(
    palette: ArtworkPalette,
    initialMinutes: Int,
    onBack: () -> Unit,
    onStart: (Int) -> Unit,
) {
    val isMenu = LocalActionRowStyle.current == ActionRowStyle.Menu
    val colors = iosMenuColors()
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    var minutes by remember { mutableIntStateOf(initialMinutes.coerceIn(SleepTimer.STEP_MINUTES, SleepTimer.MAX_MINUTES)) }
    val foreground = if (isMenu) colors.label else palette.onBackground
    val sliderLabel = stringResource(R.string.sleep_timer_custom)
    val durationText = sleepDuration(minutes)
    val sliderSteps = ((SleepTimer.MAX_MINUTES - SleepTimer.STEP_MINUTES) / SleepTimer.STEP_MINUTES) - 1

    Column(Modifier.fillMaxWidth()) {
        SleepTimerHeader(
            title = sliderLabel,
            subtitle = stringResource(R.string.pause_after_a_while),
            palette = palette,
            onBack = onBack,
        )
        HorizontalDivider(thickness = 0.5.dp, color = palette.divider)

        Text(
            text = durationText,
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
            color = foreground,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = if (isMenu) 20.dp else 24.dp, bottom = 8.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StepButton(
                label = "−",
                contentDescription = stringResource(R.string.less),
                enabled = minutes > SleepTimer.STEP_MINUTES,
                foreground = foreground,
            ) { minutes = (minutes - SleepTimer.STEP_MINUTES).coerceAtLeast(SleepTimer.STEP_MINUTES) }
            ThinSlider(
                value = SleepTimer.fractionOf(minutes),
                onValueChange = { minutes = SleepTimer.minutesAt(it) },
                idleHeight = 6.dp,
                activeHeight = if (reduceAnimation) 6.dp else 10.dp,
                activeColor = foreground.copy(alpha = 0.92f),
                inactiveColor = foreground.copy(alpha = 0.26f),
                styleOverride = ProgressBarStyle.PLAIN,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .semantics {
                        contentDescription = sliderLabel
                        stateDescription = durationText
                        progressBarRangeInfo = ProgressBarRangeInfo(
                            current = minutes.toFloat(),
                            range = SleepTimer.STEP_MINUTES.toFloat()..SleepTimer.MAX_MINUTES.toFloat(),
                            steps = sliderSteps,
                        )
                        setProgress { target ->
                            val snapped = ((target / SleepTimer.STEP_MINUTES).roundToInt() * SleepTimer.STEP_MINUTES)
                                .coerceIn(SleepTimer.STEP_MINUTES, SleepTimer.MAX_MINUTES)
                            val changed = snapped != minutes
                            minutes = snapped
                            changed
                        }
                    },
            )
            StepButton(
                label = "+",
                contentDescription = stringResource(R.string.more),
                enabled = minutes < SleepTimer.MAX_MINUTES,
                foreground = foreground,
            ) { minutes = (minutes + SleepTimer.STEP_MINUTES).coerceAtMost(SleepTimer.MAX_MINUTES) }
        }
        Spacer(Modifier.height(if (isMenu) 12.dp else 16.dp))
        HorizontalDivider(thickness = 0.5.dp, color = palette.divider)
        SleepActionRow(
            icon = Icons.Rounded.Bedtime,
            label = stringResource(R.string.start_sleep_timer),
            accent = palette.accent,
            foreground = foreground,
        ) {
            onStart(minutes)
        }
        if (!isMenu) Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun StepButton(
    label: String,
    contentDescription: String,
    enabled: Boolean,
    foreground: Color,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .semantics { this.contentDescription = contentDescription },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleLarge,
            color = foreground.copy(alpha = if (enabled) 0.85f else 0.25f),
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

@Composable
private fun SleepActionRow(
    icon: ImageVector,
    label: String,
    accent: Color,
    foreground: Color = MaterialTheme.colorScheme.onBackground,
    onClick: () -> Unit,
) {
    if (LocalActionRowStyle.current == ActionRowStyle.Menu) {
        IosMenuRow(
            label = label,
            icon = icon,
            onClick = onClick,
            modifier = Modifier.heightIn(min = 48.dp),
            valueColor = accent,
        )
        return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = foreground,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(18.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = foreground,
            modifier = Modifier.weight(1f),
        )
    }
}

/** "45 min", or "1h 25m" from an hour up. */
@Composable
private fun sleepDuration(minutes: Int): String = if (minutes >= 60) {
    stringResource(R.string.hours_minutes_short, minutes / 60, minutes % 60)
} else {
    stringResource(R.string.minutes_short, minutes)
}

@Composable
private fun SleepOption(
    label: String,
    selected: Boolean,
    accent: Color,
    foreground: Color = MaterialTheme.colorScheme.onBackground,
    value: String? = null,
    onClick: () -> Unit,
) {
    val runningLabel = stringResource(R.string.running)
    val selectionSemantics = Modifier.semantics {
        this.selected = selected
        if (selected) this.stateDescription = runningLabel
    }
    if (LocalActionRowStyle.current == ActionRowStyle.Menu) {
        IosMenuRow(
            label = label,
            icon = if (selected) Icons.Rounded.Check else null,
            onClick = onClick,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .then(selectionSemantics),
            value = value,
            iconTint = accent,
            valueColor = accent,
        )
        return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .then(selectionSemantics)
            .padding(horizontal = 22.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = foreground,
            modifier = Modifier.weight(1f),
        )
        if (value != null) {
            Spacer(Modifier.width(12.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodyLarge,
                color = accent,
                maxLines = 1,
            )
        }
        if (selected) {
            Spacer(Modifier.width(12.dp))
            Icon(
                Icons.Rounded.Check,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/** What the sleep timer row shows on the right, or null when none is armed. */
@Composable
internal fun sleepTimerStatus(): String? {
    val afterTrack by SleepTimer.afterTrack.collectAsStateWithLifecycle()
    return sleepTimerCountdown() ?: stringResource(R.string.after_this_song).takeIf { afterTrack }
}

/** Live "m:ss" until the sleep timer fires, or null when none is running. */
@Composable
internal fun sleepTimerCountdown(): String? {
    val deadline by SleepTimer.deadline.collectAsStateWithLifecycle()
    val remaining by produceState<Long?>(initialValue = SleepTimer.remainingMs(), deadline) {
        while (deadline != null) {
            value = SleepTimer.remainingMs()
            delay(1_000)
        }
        value = null
    }
    return remaining?.let {
        val seconds = it / 1000
        "%d:%02d".format(Locale.ROOT, seconds / 60, seconds % 60)
    }
}
