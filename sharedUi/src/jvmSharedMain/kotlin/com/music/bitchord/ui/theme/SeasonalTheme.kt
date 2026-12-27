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
package com.music.bitchord.ui.theme

import androidx.compose.runtime.compositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Active seasonal UI theme for ChordPlay.
 *
 * Designed as an enum so future seasons (spring, autumn, etc.) can plug in cleanly.
 */
enum class SeasonalTheme {
    OFF,
    WINTER,
}

/**
 * Shared reactive holder for the user-controlled seasonal theme state.
 */
object SeasonalThemeState {
    private val _current = MutableStateFlow(SeasonalTheme.OFF)
    val current: StateFlow<SeasonalTheme> = _current.asStateFlow()

    /**
     * Winter/Christmas seasonal theme is automatically active only from
     * December 10 through December 25 (inclusive) each year.
     */
    fun isWinterSeason(month: Int, dayOfMonth: Int): Boolean =
        month == 12 && dayOfMonth in 10..25

    fun setEnabled(enabled: Boolean) {
        _current.value = if (enabled) SeasonalTheme.WINTER else SeasonalTheme.OFF
    }
}

val LocalSeasonalTheme = compositionLocalOf { SeasonalTheme.OFF }
