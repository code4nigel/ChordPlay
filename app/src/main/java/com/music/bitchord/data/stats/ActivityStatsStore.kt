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

import android.content.Context
import android.content.SharedPreferences
import com.music.bitchord.download.CoalescingWriter
import com.music.bitchord.ui.screens.normalizeCollectionBrowseId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Persists lightweight local play counts, `lastPlayedAt` timestamps, and playlist `modifiedAt`
 * timestamps for Library and Detail track-list sorting.
 */
object ActivityStatsStore {
    private const val PREF_NAME = "bitchord_activity_stats"
    private const val KEY_SNAPSHOT = "snapshot_json"

    private lateinit var prefs: SharedPreferences
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _snapshot = MutableStateFlow(ActivityStatsSnapshot())
    val snapshot = _snapshot.asStateFlow()

    @Volatile
    var activeCollectionBrowseId: String? = null
        private set

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        ioScope.launch { load() }
    }

    fun setActiveCollection(browseId: String?) {
        activeCollectionBrowseId = browseId?.trim()?.takeIf { it.isNotEmpty() }
    }

    fun recordSongPlay(
        videoId: String,
        collectionBrowseId: String? = activeCollectionBrowseId,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val cleanVideoId = videoId.trim()
        if (cleanVideoId.isEmpty()) return
        val normalizedCollectionId = normalizeCollectionBrowseId(collectionBrowseId)
        _snapshot.update { current ->
            val prevSong = current.songs[cleanVideoId] ?: SongActivityStats()
            val updatedSongs = current.songs + (
                cleanVideoId to prevSong.copy(
                    playCount = prevSong.playCount + 1,
                    lastPlayedAt = maxOf(prevSong.lastPlayedAt, nowMs),
                )
            )
            val updatedCollections = if (normalizedCollectionId != null) {
                val prevCol = current.collections[normalizedCollectionId] ?: CollectionActivityStats()
                current.collections + (
                    normalizedCollectionId to prevCol.copy(
                        playCount = prevCol.playCount + 1,
                        lastPlayedAt = maxOf(prevCol.lastPlayedAt, nowMs),
                    )
                )
            } else {
                current.collections
            }
            ActivityStatsSnapshot(songs = updatedSongs, collections = updatedCollections)
        }
        persist()
    }

    fun recordPlaylistModified(
        browseId: String,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val normalizedId = normalizeCollectionBrowseId(browseId) ?: return
        _snapshot.update { current ->
            val prevCol = current.collections[normalizedId] ?: CollectionActivityStats()
            val updatedCollections = current.collections + (
                normalizedId to prevCol.copy(
                    modifiedAt = maxOf(prevCol.modifiedAt, nowMs),
                )
            )
            current.copy(collections = updatedCollections)
        }
        persist()
    }

    private fun load() {
        if (!this::prefs.isInitialized) return
        val raw = prefs.getString(KEY_SNAPSHOT, null) ?: return
        runCatching {
            val loaded = deserialize(raw)
            _snapshot.update { current -> mergeSnapshots(loaded, current) }
        }
    }

    private fun mergeSnapshots(
        disk: ActivityStatsSnapshot,
        memory: ActivityStatsSnapshot,
    ): ActivityStatsSnapshot {
        val songs = HashMap<String, SongActivityStats>(disk.songs)
        for ((id, mem) in memory.songs) {
            val old = songs[id]
            songs[id] = if (old == null) mem else SongActivityStats(
                playCount = old.playCount + mem.playCount,
                lastPlayedAt = maxOf(old.lastPlayedAt, mem.lastPlayedAt),
            )
        }
        val collections = HashMap<String, CollectionActivityStats>(disk.collections)
        for ((id, mem) in memory.collections) {
            val old = collections[id]
            collections[id] = if (old == null) mem else CollectionActivityStats(
                playCount = old.playCount + mem.playCount,
                lastPlayedAt = maxOf(old.lastPlayedAt, mem.lastPlayedAt),
                modifiedAt = maxOf(old.modifiedAt, mem.modifiedAt),
            )
        }
        return ActivityStatsSnapshot(songs = songs, collections = collections)
    }

    private val writer = CoalescingWriter { _ -> writeNow(_snapshot.value) }

    private fun persist() {
        if (!this::prefs.isInitialized) return
        writer.submit(emptyMap())
    }

    private fun writeNow(state: ActivityStatsSnapshot) {
        runCatching {
            prefs.edit().putString(KEY_SNAPSHOT, serialize(state)).apply()
        }
    }

    internal fun serialize(state: ActivityStatsSnapshot): String {
        val root = JSONObject()
        val songsObj = JSONObject()
        for ((id, stats) in state.songs) {
            songsObj.put(
                id,
                JSONObject().apply {
                    put("c", stats.playCount)
                    put("l", stats.lastPlayedAt)
                },
            )
        }
        val colsObj = JSONObject()
        for ((id, stats) in state.collections) {
            colsObj.put(
                id,
                JSONObject().apply {
                    put("c", stats.playCount)
                    put("l", stats.lastPlayedAt)
                    put("m", stats.modifiedAt)
                },
            )
        }
        root.put("songs", songsObj)
        root.put("collections", colsObj)
        return root.toString()
    }

    internal fun deserialize(raw: String): ActivityStatsSnapshot {
        val root = JSONObject(raw)
        val songs = HashMap<String, SongActivityStats>()
        root.optJSONObject("songs")?.let { songsObj ->
            val keys = songsObj.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val obj = songsObj.optJSONObject(id) ?: continue
                songs[id] = SongActivityStats(
                    playCount = obj.optInt("c", 0),
                    lastPlayedAt = obj.optLong("l", 0L),
                )
            }
        }
        val collections = HashMap<String, CollectionActivityStats>()
        root.optJSONObject("collections")?.let { colsObj ->
            val keys = colsObj.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val obj = colsObj.optJSONObject(id) ?: continue
                collections[id] = CollectionActivityStats(
                    playCount = obj.optInt("c", 0),
                    lastPlayedAt = obj.optLong("l", 0L),
                    modifiedAt = obj.optLong("m", 0L),
                )
            }
        }
        return ActivityStatsSnapshot(songs = songs, collections = collections)
    }
}
