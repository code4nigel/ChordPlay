/*
 * Copyright (C) 2026 BitChord Project
 * Copyright (C) 2026 Shivanshu (code4nigel) <https://github.com/code4nigel/ChordPlay>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.music.bitchord.data.listentogether

import java.util.UUID

/**
 * Migration and fail-closed persistence policy for Listen Together secrets.
 * The secret is usable only after it writes to secure storage and reads back.
 */
internal class PartySecretStore(
    private val readSecure: () -> String?,
    private val writeSecureVerified: (String) -> Boolean,
    private val readLegacy: () -> String?,
    private val removeLegacy: () -> Unit,
    private val generate: () -> String = { UUID.randomUUID().toString() },
) {
    fun secretOrNull(): String? {
        readSecure()?.takeIf { it.isNotBlank() }?.let { return it }
        val candidate = readLegacy()?.takeIf { it.isNotBlank() } ?: generate()
        if (!writeSecureVerified(candidate)) return null
        removeLegacy()
        return candidate
    }
}
