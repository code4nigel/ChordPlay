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

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * Switches the Android launcher icon between the standard ChordPlay icon and the
 * Winter/Christmas seasonal icon via manifest `<activity-alias>` entries.
 */
object SeasonalIconManager {
    private const val ALIAS_DEFAULT = "com.music.bitchord.MainActivityDefault"
    private const val ALIAS_WINTER = "com.music.bitchord.MainActivityWinter"

    fun apply(context: Context, winterEnabled: Boolean) {
        runCatching {
            val pm = context.packageManager
            val pkg = context.packageName
            val defaultComponent = ComponentName(pkg, ALIAS_DEFAULT)
            val winterComponent = ComponentName(pkg, ALIAS_WINTER)

            val desiredDefault = if (winterEnabled) {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            }
            val desiredWinter = if (winterEnabled) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }

            if (pm.getComponentEnabledSetting(winterComponent) != desiredWinter) {
                pm.setComponentEnabledSetting(
                    winterComponent,
                    desiredWinter,
                    PackageManager.DONT_KILL_APP,
                )
            }
            if (pm.getComponentEnabledSetting(defaultComponent) != desiredDefault) {
                pm.setComponentEnabledSetting(
                    defaultComponent,
                    desiredDefault,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
    }
}
