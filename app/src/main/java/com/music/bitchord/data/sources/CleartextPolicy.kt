/*
 * Copyright (C) 2026 Kushagra Singh and BitChord contributors <https://github.com/kushagrasinghx/BitChord>
 * Copyright (C) 2026 Shivanshu (code4nigel) <https://github.com/code4nigel/ChordPlay>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.music.bitchord.data.sources

import android.security.NetworkSecurityPolicy
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Whether Android will let this app send plain HTTP to [url]'s host.
 *
 * Asked of the platform rather than inferred from the build type: cleartext
 * is a flavor setting here (`dev` turns `usesCleartextTraffic` on, `prod`
 * leaves it off), and per host so any network-security config exception is
 * respected too.
 */
internal fun cleartextPermitted(url: String): Boolean {
    val host = url.trim().toHttpUrlOrNull()?.host ?: return true
    return runCatching { NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted(host) }
        .getOrDefault(true)
}
