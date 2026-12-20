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
package com.music.bitchord.widget

import android.content.Context
import com.music.bitchord.data.melody.MelodyRules
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.settings.speedDialStableId
import com.music.bitchord.data.spotify.SPOTIFY_PAGE_PREFIX
import org.json.JSONArray
import org.json.JSONObject

/** Content kind carried by a Speed Dial widget tile, controlling mask shape and tap behavior. */
enum class SpeedDialTileKind {
    SONG,
    ALBUM,
    ARTIST,
    PLAYLIST,
}

/** One persisted tile displayed in the 4×2 Speed Dial home-screen widget. */
data class SpeedDialWidgetItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val videoId: String?,
    val browseId: String?,
    val kind: SpeedDialTileKind,
    val thumbnailUrl: String?,
)

/**
 * Persisted snapshot of up to [MAX_ITEMS] Speed Dial tiles.
 *
 * Stored in `SharedPreferences` so the home-screen widget can render after
 * reboot or process death without waking the app or querying the network for
 * feed data.
 */
data class SpeedDialWidgetSnapshot(
    val items: List<SpeedDialWidgetItem>,
    val updatedAt: Long,
) {
    companion object {
        const val MAX_ITEMS = 16

        val EMPTY = SpeedDialWidgetSnapshot(items = emptyList(), updatedAt = 0L)

        /**
         * Maps home-screen Speed Dial [ShelfItem]s into up to [MAX_ITEMS]
         * widget entries, skipping non-playable placeholders.
         */
        fun fromShelfItems(items: List<ShelfItem>): List<SpeedDialWidgetItem> =
            items.asSequence()
                .filter { item ->
                    val bId = item.browseId
                    (item.videoId != null || bId != null) && bId != MelodyRules.MELODY_BROWSE_ID
                }
                .map { item ->
                    SpeedDialWidgetItem(
                        id = item.speedDialStableId().ifBlank {
                            item.videoId ?: item.browseId ?: item.title
                        },
                        title = item.title,
                        subtitle = item.subtitle,
                        videoId = item.videoId,
                        browseId = item.browseId,
                        kind = classifyKind(item),
                        thumbnailUrl = item.thumbnailUrl,
                    )
                }
                .distinctBy { it.id }
                .take(MAX_ITEMS)
                .toList()

        /**
         * Determines whether a Speed Dial [ShelfItem] represents a song, album,
         * artist, or playlist — matching `HomeSpeedDial`'s classification and
         * `MainViewModel.browseTypeOf`.
         */
        internal fun classifyKind(item: ShelfItem): SpeedDialTileKind {
            val bId = item.browseId
            val sub = item.subtitle.lowercase()
            return when {
                item.browseType == BrowseType.ARTIST ||
                    bId?.startsWith("UC") == true ||
                    (item.videoId == null && sub.contains("artist")) -> SpeedDialTileKind.ARTIST

                item.browseType == BrowseType.PLAYLIST ||
                    bId?.startsWith("VL") == true ||
                    bId?.startsWith("PL") == true ||
                    bId?.startsWith("RD") == true ||
                    bId?.startsWith("VLRD") == true ||
                    bId?.startsWith(SPOTIFY_PAGE_PREFIX) == true ||
                    sub.contains("playlist") ||
                    sub.contains("mix") ||
                    sub.contains("radio") ||
                    sub.contains("station") -> SpeedDialTileKind.PLAYLIST

                item.browseType == BrowseType.ALBUM ||
                    bId?.startsWith("MPREb") == true ||
                    bId?.startsWith("OLAK") == true ||
                    bId?.startsWith("VLOLAK") == true ||
                    sub.contains("album") ||
                    sub.contains("single") ||
                    sub.contains("ep") -> SpeedDialTileKind.ALBUM

                item.videoId != null || sub.startsWith("song") -> SpeedDialTileKind.SONG
                bId != null -> SpeedDialTileKind.ALBUM
                else -> SpeedDialTileKind.SONG
            }
        }

        /**
         * Persists up to [MAX_ITEMS] entries. Returns `true` only when the
         * serialized item list actually changed so callers can avoid redundant
         * widget refreshes.
         */
        fun save(
            context: Context,
            items: List<SpeedDialWidgetItem>,
            updatedAt: Long = System.currentTimeMillis(),
        ): Boolean {
            val encoded = encodeItems(items.take(MAX_ITEMS))
            val prefs = prefs(context)
            if (prefs.getString(KEY_ITEMS_JSON, null) == encoded) {
                return false
            }
            prefs.edit()
                .putString(KEY_ITEMS_JSON, encoded)
                .putLong(KEY_UPDATED_AT, updatedAt)
                .apply()
            return true
        }

        /** Loads the last persisted Speed Dial snapshot, falling back to [EMPTY]. */
        fun load(context: Context): SpeedDialWidgetSnapshot {
            val prefs = prefs(context)
            val raw = prefs.getString(KEY_ITEMS_JSON, null) ?: return EMPTY
            val updatedAt = prefs.getLong(KEY_UPDATED_AT, 0L)
            val items = runCatching { decodeItems(raw) }.getOrDefault(emptyList())
            return SpeedDialWidgetSnapshot(items = items, updatedAt = updatedAt)
        }

        /**
         * Updates the persisted snapshot from fresh Speed Dial [ShelfItem]s and
         * triggers a background widget redraw only when the top items changed.
         */
        fun updateFromShelfItems(context: Context, items: List<ShelfItem>) {
            val app = context.applicationContext
            val mapped = fromShelfItems(items)
            if (mapped.isEmpty()) return
            if (save(app, mapped)) {
                SpeedDialWidget.refresh(app)
            }
        }

        private fun encodeItems(items: List<SpeedDialWidgetItem>): String =
            JSONArray().apply {
                for (item in items) {
                    put(
                        JSONObject().apply {
                            put("id", item.id)
                            put("title", item.title)
                            put("subtitle", item.subtitle)
                            if (item.videoId != null) put("videoId", item.videoId)
                            if (item.browseId != null) put("browseId", item.browseId)
                            put("kind", item.kind.name)
                            if (item.thumbnailUrl != null) put("thumbnailUrl", item.thumbnailUrl)
                        },
                    )
                }
            }.toString()

        private fun decodeItems(raw: String): List<SpeedDialWidgetItem> {
            val array = JSONArray(raw)
            val out = ArrayList<SpeedDialWidgetItem>(minOf(array.length(), MAX_ITEMS))
            for (i in 0 until minOf(array.length(), MAX_ITEMS)) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                val videoId = obj.optString("videoId").takeIf { it.isNotBlank() }
                val browseId = obj.optString("browseId").takeIf { it.isNotBlank() }
                if (videoId == null && browseId == null) continue
                val kindName = obj.optString("kind")
                val kind = SpeedDialTileKind.entries.firstOrNull { it.name == kindName }
                    ?: SpeedDialTileKind.SONG
                out.add(
                    SpeedDialWidgetItem(
                        id = id,
                        title = obj.optString("title"),
                        subtitle = obj.optString("subtitle"),
                        videoId = videoId,
                        browseId = browseId,
                        kind = kind,
                        thumbnailUrl = obj.optString("thumbnailUrl").takeIf { it.isNotBlank() },
                    ),
                )
            }
            return out
        }

        private fun prefs(context: Context) =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        private const val PREFS_NAME = "bitchord_speed_dial_widget"
        private const val KEY_ITEMS_JSON = "items_json"
        private const val KEY_UPDATED_AT = "updated_at"
    }
}
