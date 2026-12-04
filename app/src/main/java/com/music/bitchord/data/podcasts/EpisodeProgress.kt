package com.music.bitchord.data.podcasts

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * Tracks playback progress for podcast episodes on device so guests and signed-in
 * listeners alike see episode progress bars and resume where they left off.
 */
object EpisodeProgress {

    internal const val MAX_KEPT = 500
    internal const val DROPPED_AT_ONCE = 100
    internal const val PLAYED_OUT = 97

    private var context: Context? = null
    private var prefs: SharedPreferences? = null
    private var posPrefs: SharedPreferences? = null
    private val lock = Any()

    private val known = HashSet<String>()
    private val stored = HashMap<String, Long>()
    private val positionsMs = HashMap<String, Long>()

    private val _played = MutableStateFlow<Map<String, Int>>(emptyMap())
    val played: StateFlow<Map<String, Int>> = _played.asStateFlow()

    private val _positions = MutableStateFlow<Map<String, Long>>(emptyMap())
    val positions: StateFlow<Map<String, Long>> = _positions.asStateFlow()

    fun init(context: Context) {
        this.context = context.applicationContext
    }

    fun know(ids: Collection<String>) {
        if (ids.isEmpty()) return
        synchronized(lock) { known.addAll(ids) }
        KnownEpisodes.add(ids)
    }

    suspend fun episodeIds(): Set<String> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            open()
            known + stored.keys
        }
    }

    suspend fun load() = withContext(Dispatchers.IO) {
        synchronized(lock) { open() }
    }

    fun positionOf(videoId: String): Long? = synchronized(lock) {
        open()
        positionsMs[videoId]?.takeIf { it > 0L }
    }

    fun onSample(videoId: String, positionMs: Long, durationMs: Long, nowMs: Long = System.currentTimeMillis()) {
        val percent = percentOf(positionMs, durationMs)
        synchronized(lock) {
            open()
            if (videoId !in known && videoId !in stored) return
            recordPositionLocked(videoId, positionMs, percent)
            if (percent == null) return
            val before = stored[videoId]?.let(::percentIn) ?: 0
            if (percent <= before) return
            savePercentLocked(videoId, percent, nowMs)
        }
    }

    /**
     * Immediately persists an episode's exact playback position (e.g. on pause, seek, or service teardown),
     * even if the episode is still under 1% or duration has not settled yet.
     */
    fun savePositionNow(
        videoId: String,
        positionMs: Long,
        durationMs: Long = 0L,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (videoId.isBlank()) return
        val percent = percentOf(positionMs, durationMs)
        synchronized(lock) {
            open()
            known.add(videoId)
            if (percent != null && percent >= 100) {
                positionsMs.remove(videoId)
                posPrefs?.edit()?.remove(videoId)?.apply()
                _positions.value = HashMap(positionsMs)
            } else if (positionMs >= MIN_RESUME_MS) {
                positionsMs[videoId] = positionMs
                posPrefs?.edit()?.putLong(videoId, positionMs)?.apply()
                _positions.value = HashMap(positionsMs)
            }
            if (percent != null) {
                val before = stored[videoId]?.let(::percentIn) ?: 0
                if (percent > before) savePercentLocked(videoId, percent, nowMs)
            }
        }
    }

    /**
     * Resolves where playback should resume for an episode:
     * prefers exact on-device position, and falls back to YouTube's synced [playedPercent] when present.
     */
    fun fallbackResumeMs(song: com.music.bitchord.data.model.Song): Long {
        positionOf(song.videoId)?.takeIf { it >= MIN_RESUME_MS }?.let { return it }
        val ytPct = song.episode?.playedPercent ?: 0
        if (ytPct !in 1 until PLAYED_OUT) return 0L
        val durMs = parseDurationMs(song.durationText) ?: return 0L
        val target = (durMs * ytPct) / 100L
        return target.takeIf { it >= MIN_RESUME_MS } ?: 0L
    }

    private fun recordPositionLocked(videoId: String, positionMs: Long, percent: Int?) {
        if (percent != null && percent >= 100) {
            positionsMs.remove(videoId)
            posPrefs?.edit()?.remove(videoId)?.apply()
            _positions.value = HashMap(positionsMs)
        } else if (positionMs >= MIN_RESUME_MS) {
            val prevPos = positionsMs[videoId] ?: 0L
            if (kotlin.math.abs(positionMs - prevPos) >= 3_000L) {
                positionsMs[videoId] = positionMs
                posPrefs?.edit()?.putLong(videoId, positionMs)?.apply()
                _positions.value = HashMap(positionsMs)
            }
        }
    }

    private fun savePercentLocked(videoId: String, percent: Int, nowMs: Long) {
        val packed = pack(percent, nowMs)
        stored[videoId] = packed
        val editor = prefs?.edit()?.putLong(videoId, packed)
        if (stored.size > MAX_KEPT) {
            val dropped = oldest(stored, DROPPED_AT_ONCE)
            val posEditor = posPrefs?.edit()
            dropped.forEach { id ->
                stored.remove(id)
                positionsMs.remove(id)
                editor?.remove(id)
                posEditor?.remove(id)
            }
            posEditor?.apply()
            _positions.value = HashMap(positionsMs)
        }
        editor?.apply()
        _played.value = stored.mapValues { percentIn(it.value) }
    }

    private fun parseDurationMs(text: String?): Long? {
        val parts = text?.trim()?.split(':')?.mapNotNull { it.toLongOrNull() } ?: return null
        val seconds = when (parts.size) {
            2 -> parts[0] * 60L + parts[1]
            3 -> parts[0] * 3600L + parts[1] * 60L + parts[2]
            else -> return null
        }
        return (seconds * 1000L).takeIf { it > 0L }
    }

    private const val MIN_RESUME_MS = 3_000L

    private fun open() {
        if (prefs != null) return
        val app = context ?: return
        val opened = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val openedPos = app.getSharedPreferences(POS_PREFS_NAME, Context.MODE_PRIVATE)
        prefs = opened
        posPrefs = openedPos
        opened.all.forEach { (id, value) -> if (value is Long) stored[id] = value }
        openedPos.all.forEach { (id, value) -> if (value is Long) positionsMs[id] = value }
        _played.value = stored.mapValues { percentIn(it.value) }
        _positions.value = HashMap(positionsMs)
    }

    internal fun percentOf(positionMs: Long, durationMs: Long): Int? {
        if (durationMs <= 0L || positionMs <= 0L) return null
        val percent = (positionMs * 100 / durationMs).toInt().coerceIn(0, 100)
        return when {
            percent >= PLAYED_OUT -> 100
            percent < 1 -> null
            else -> percent
        }
    }

    internal fun pack(percent: Int, nowMs: Long): Long = (nowMs / 60_000L) * 128L + percent.coerceIn(0, 100)

    internal fun percentIn(packed: Long): Int = (packed % 128L).toInt()

    internal fun oldest(entries: Map<String, Long>, count: Int): List<String> =
        entries.entries.sortedBy { it.value / 128L }.take(count).map { it.key }

    fun shown(fromYouTube: Int, fromApp: Int?): Int = maxOf(fromYouTube, fromApp ?: 0).coerceIn(0, 100)

    internal const val PREFS_NAME = "episode_progress"
    private const val POS_PREFS_NAME = "episode_positions"
}
