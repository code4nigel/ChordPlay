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
import com.music.bitchord.data.settings.AppIconVariant

/**
 * Switches the Android launcher icon across ChordPlay's default, seasonal, and
 * user-selectable custom icons via manifest `<activity-alias>` entries.
 */
object SeasonalIconManager {

    fun apply(context: Context, winterEnabled: Boolean) {
        applyVariant(
            context = context,
            variant = if (winterEnabled) AppIconVariant.WINTER else AppIconVariant.DEFAULT,
        )
    }

    fun applyVariant(context: Context, variant: AppIconVariant) {
        runCatching {
            val pm = context.packageManager
            val pkg = context.packageName

            // Enable the target alias first so at least one launcher component is always active.
            val targetComponent = ComponentName(pkg, variant.aliasName)
            if (pm.getComponentEnabledSetting(targetComponent) != PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                pm.setComponentEnabledSetting(
                    targetComponent,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }

            // Disable all other launcher aliases.
            for (other in AppIconVariant.entries) {
                if (other == variant) continue
                val otherComponent = ComponentName(pkg, other.aliasName)
                if (pm.getComponentEnabledSetting(otherComponent) != PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                    pm.setComponentEnabledSetting(
                        otherComponent,
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP,
                    )
                }
            }
        }
    }
}
