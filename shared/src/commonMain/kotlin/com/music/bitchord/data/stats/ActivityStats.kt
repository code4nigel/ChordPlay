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
package com.music.bitchord.data.stats

/** Lightweight per-song local playback counters used for activity sorting. */
data class SongActivityStats(
    val playCount: Int = 0,
    val lastPlayedAt: Long = 0L,
)

/** Lightweight per-collection (playlist/album) local activity counters used for activity sorting. */
data class CollectionActivityStats(
    val playCount: Int = 0,
    val lastPlayedAt: Long = 0L,
    val modifiedAt: Long = 0L,
)

/** Lightweight per-artist local listening counters used for Artists sorting. */
data class ArtistActivityStats(
    val playCount: Int = 0,
    val lastPlayedAt: Long = 0L,
    val distinctSongCount: Int = 0,
)

/** Immutable snapshot of local song, collection, and artist activity metrics. */
data class ActivityStatsSnapshot(
    val songs: Map<String, SongActivityStats> = emptyMap(),
    val collections: Map<String, CollectionActivityStats> = emptyMap(),
    val artists: Map<String, ArtistActivityStats> = emptyMap(),
)
