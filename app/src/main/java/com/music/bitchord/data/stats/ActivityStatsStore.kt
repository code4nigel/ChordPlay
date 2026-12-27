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
import com.music.bitchord.ui.screens.normalizeArtistActivityKey
import com.music.bitchord.ui.screens.normalizeCollectionBrowseId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * Persists lightweight local play counts, `lastPlayedAt` timestamps, playlist `modifiedAt`
 * timestamps, and artist listening metrics for Library and Detail track-list sorting.
 */
object ActivityStatsStore {
    private const val PREF_NAME = "bitchord_activity_stats"
    private const val KEY_SNAPSHOT = "snapshot_json"

    private lateinit var prefs: SharedPreferences
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _snapshot = MutableStateFlow(ActivityStatsSnapshot())
    val snapshot = _snapshot.asStateFlow()

    /** Per-artist set of distinct videoIds heard on this device (keyed by normalized artist name). */
    private val artistSongIds = ConcurrentHashMap<String, MutableSet<String>>()

    @Volatile
    var activeCollectionBrowseId: String? = null
        private set

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        ioScope.launch {
            load()
            hydrateHistoricalArtists()
        }
    }

    fun setActiveCollection(browseId: String?) {
        activeCollectionBrowseId = browseId?.trim()?.takeIf { it.isNotEmpty() }
    }

    /**
     * Marks a playlist/album/artist collection as played right when playback starts from it
     * so "Recently Played" immediately reflects the collection even before a full track completes.
     */
    fun recordCollectionPlayed(
        browseId: String?,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val normalizedId = normalizeCollectionBrowseId(browseId) ?: return
        _snapshot.update { current ->
            val prevCol = current.collections[normalizedId] ?: CollectionActivityStats()
            current.copy(
                collections = current.collections + (
                    normalizedId to prevCol.copy(
                        lastPlayedAt = maxOf(prevCol.lastPlayedAt, nowMs),
                    )
                ),
            )
        }
        persist()
    }

    fun recordSongPlay(
        videoId: String,
        collectionBrowseId: String? = activeCollectionBrowseId,
        collectionBrowseIds: List<String?> = listOf(collectionBrowseId),
        artistNames: List<String> = emptyList(),
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val cleanVideoId = videoId.trim()
        if (cleanVideoId.isEmpty()) return
        val normalizedCollections = collectionBrowseIds
            .mapNotNull { normalizeCollectionBrowseId(it) }
            .distinct()
        val normalizedArtists = artistNames
            .mapNotNull { normalizeArtistActivityKey(it) }
            .distinct()

        _snapshot.update { current ->
            val prevSong = current.songs[cleanVideoId] ?: SongActivityStats()
            val updatedSongs = current.songs + (
                cleanVideoId to prevSong.copy(
                    playCount = prevSong.playCount + 1,
                    lastPlayedAt = maxOf(prevSong.lastPlayedAt, nowMs),
                )
            )
            val updatedCollections = if (normalizedCollections.isNotEmpty()) {
                val next = HashMap(current.collections)
                for (colId in normalizedCollections) {
                    val prevCol = next[colId] ?: CollectionActivityStats()
                    next[colId] = prevCol.copy(
                        playCount = prevCol.playCount + 1,
                        lastPlayedAt = maxOf(prevCol.lastPlayedAt, nowMs),
                    )
                }
                next
            } else {
                current.collections
            }
            val updatedArtists = if (normalizedArtists.isNotEmpty()) {
                val next = HashMap(current.artists)
                for (artistKey in normalizedArtists) {
                    val songSet = artistSongIds.getOrPut(artistKey) { ConcurrentHashMap.newKeySet() }
                    songSet.add(cleanVideoId)
                    val prevArtist = next[artistKey] ?: ArtistActivityStats()
                    next[artistKey] = prevArtist.copy(
                        playCount = prevArtist.playCount + 1,
                        lastPlayedAt = maxOf(prevArtist.lastPlayedAt, nowMs),
                        distinctSongCount = maxOf(prevArtist.distinctSongCount, songSet.size),
                    )
                }
                next
            } else {
                current.artists
            }
            ActivityStatsSnapshot(
                songs = updatedSongs,
                collections = updatedCollections,
                artists = updatedArtists,
            )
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

    /**
     * Backfills historical artist play counts, last-played timestamps, and distinct song counts
     * from [ListeningStats] so Library -> Artists sorting reflects all prior listening immediately.
     */
    private suspend fun hydrateHistoricalArtists() {
        val buckets = runCatching { ListeningStats.exportAll() }.getOrNull() ?: return
        if (buckets.isEmpty()) return
        val playsByArtist = HashMap<String, Int>()
        val lastByArtist = HashMap<String, Long>()
        val songsByArtist = HashMap<String, MutableSet<String>>()

        for (bucket in buckets) {
            for (track in bucket.tracks) {
                val primary = ListeningStats.primaryArtist(track.artist) ?: track.artist
                val key = normalizeArtistActivityKey(primary) ?: continue
                if (track.plays > 0) {
                    playsByArtist[key] = (playsByArtist[key] ?: 0) + track.plays
                }
                if (track.last > 0L) {
                    lastByArtist[key] = maxOf(lastByArtist[key] ?: 0L, track.last)
                }
                if (track.id.isNotBlank()) {
                    songsByArtist.getOrPut(key) { HashSet() }.add(track.id)
                }
            }
            for (artist in bucket.artists) {
                val primary = ListeningStats.primaryArtist(artist.name) ?: artist.name
                val key = normalizeArtistActivityKey(primary) ?: continue
                if (artist.plays > 0) {
                    playsByArtist[key] = maxOf(playsByArtist[key] ?: 0, artist.plays)
                }
            }
        }

        if (playsByArtist.isEmpty() && songsByArtist.isEmpty()) return
        for ((key, ids) in songsByArtist) {
            artistSongIds.getOrPut(key) { ConcurrentHashMap.newKeySet() }.addAll(ids)
        }
        _snapshot.update { current ->
            val merged = HashMap(current.artists)
            val allKeys = playsByArtist.keys + lastByArtist.keys + songsByArtist.keys
            for (key in allKeys) {
                val existing = merged[key] ?: ArtistActivityStats()
                val histPlays = playsByArtist[key] ?: 0
                val histLast = lastByArtist[key] ?: 0L
                val histSongs = artistSongIds[key]?.size ?: songsByArtist[key]?.size ?: 0
                merged[key] = ArtistActivityStats(
                    playCount = maxOf(existing.playCount, histPlays),
                    lastPlayedAt = maxOf(existing.lastPlayedAt, histLast),
                    distinctSongCount = maxOf(existing.distinctSongCount, histSongs),
                )
            }
            current.copy(artists = merged)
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
        val artists = HashMap<String, ArtistActivityStats>(disk.artists)
        for ((id, mem) in memory.artists) {
            val old = artists[id]
            artists[id] = if (old == null) mem else ArtistActivityStats(
                playCount = old.playCount + mem.playCount,
                lastPlayedAt = maxOf(old.lastPlayedAt, mem.lastPlayedAt),
                distinctSongCount = maxOf(old.distinctSongCount, mem.distinctSongCount),
            )
        }
        return ActivityStatsSnapshot(songs = songs, collections = collections, artists = artists)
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
        val artistsObj = JSONObject()
        for ((id, stats) in state.artists) {
            artistsObj.put(
                id,
                JSONObject().apply {
                    put("c", stats.playCount)
                    put("l", stats.lastPlayedAt)
                    put("d", stats.distinctSongCount)
                    val trackedSongs = artistSongIds[id]
                    if (!trackedSongs.isNullOrEmpty()) {
                        val arr = JSONArray()
                        trackedSongs.take(250).forEach { arr.put(it) }
                        put("s", arr)
                    }
                },
            )
        }
        root.put("songs", songsObj)
        root.put("collections", colsObj)
        root.put("artists", artistsObj)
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
        val artists = HashMap<String, ArtistActivityStats>()
        root.optJSONObject("artists")?.let { artistsObj ->
            val keys = artistsObj.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val obj = artistsObj.optJSONObject(id) ?: continue
                val arr = obj.optJSONArray("s")
                val songSet = if (arr != null && arr.length() > 0) {
                    val set = artistSongIds.getOrPut(id) { ConcurrentHashMap.newKeySet() }
                    for (i in 0 until arr.length()) {
                        arr.optString(i)?.takeIf { it.isNotBlank() }?.let { set.add(it) }
                    }
                    set
                } else {
                    null
                }
                artists[id] = ArtistActivityStats(
                    playCount = obj.optInt("c", 0),
                    lastPlayedAt = obj.optLong("l", 0L),
                    distinctSongCount = maxOf(obj.optInt("d", 0), songSet?.size ?: 0),
                )
            }
        }
        return ActivityStatsSnapshot(songs = songs, collections = collections, artists = artists)
    }
}
