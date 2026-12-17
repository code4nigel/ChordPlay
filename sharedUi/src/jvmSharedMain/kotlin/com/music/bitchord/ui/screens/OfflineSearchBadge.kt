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
package com.music.bitchord.ui.screens

import com.music.bitchord.data.model.Song

/** Provenance badge rendered on Offline Search song and playlist results. */
enum class OfflineSearchBadge {
    DOWNLOADED,
    LOCAL,
    CACHED,
}

/** Stable lookup key for associating an offline search [Song] with its [OfflineSearchBadge]. */
fun offlineSearchSongKey(song: Song): String =
    song.localUri?.trim()?.takeIf { it.isNotEmpty() }
        ?: song.localPath?.trim()?.takeIf { it.isNotEmpty() }
        ?: song.videoId
