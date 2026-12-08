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
package com.music.bitchord.ui.player

import android.content.Intent
import com.music.bitchord.data.model.Song

internal object ChordPlayShareLinks {
    const val CHORDPLAY_RELEASES_URL = "https://github.com/code4nigel/ChordPlay/releases/latest"

    fun hasShareableTrackUrl(song: Song): Boolean =
        song.localUri == null && song.videoId.isNotBlank() &&
            !song.videoId.startsWith("content://") && !song.videoId.startsWith("file://")

    fun songUrl(song: Song): String = "https://music.youtube.com/watch?v=${song.videoId}"

    fun songCaption(song: Song): String {
        val header = if (song.artist.isNotBlank()) {
            "${song.title} — ${song.artist}"
        } else {
            song.title
        }
        return if (hasShareableTrackUrl(song)) {
            "$header\n${songUrl(song)}\n\nListen on ChordPlay:\n$CHORDPLAY_RELEASES_URL"
        } else {
            "$header\n\nListen on ChordPlay:\n$CHORDPLAY_RELEASES_URL"
        }
    }

    fun shareLinkIntent(song: Song): Intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, songCaption(song))
    }
}
