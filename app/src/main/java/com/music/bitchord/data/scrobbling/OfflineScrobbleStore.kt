package com.music.bitchord.data.scrobbling

import android.content.Context
import com.music.bitchord.data.DebugLog as Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
enum class ScrobbleService {
    LASTFM,
    LISTENBRAINZ,
}

@Serializable
data class PendingScrobble(
    val service: ScrobbleService,
    val artist: String,
    val track: String,
    val album: String? = null,
    val durationSeconds: Int = 0,
    val timestampSeconds: Long = 0L,
    val startMs: Long = 0L,
    val endMs: Long = 0L,
    val durationMs: Long = 0L,
)

/**
 * Persists failed/offline scrobbles (Last.fm and ListenBrainz) on disk and
 * replays them in chronological order once connectivity is available.
 */
object OfflineScrobbleStore {
    private const val TAG = "OfflineScrobbleStore"
    private const val FILE_NAME = "offline_scrobbles.json"
    internal const val MAX_ENTRIES = 500
    internal const val MAX_AGE_SECONDS = 14L * 24L * 60L * 60L

    private val json = Json { ignoreUnknownKeys = true }
    private val listSerializer = ListSerializer(PendingScrobble.serializer())
    private val mutex = Mutex()

    @Volatile
    private var storeFile: File? = null
    private var loaded = false
    private val pending = mutableListOf<PendingScrobble>()

    fun init(context: Context) {
        initForDirectory(context.applicationContext.filesDir)
    }

    internal fun initForDirectory(dir: File, reset: Boolean = false) {
        val target = File(dir, FILE_NAME)
        if (!reset && storeFile == target) return
        storeFile = target
        loaded = false
        pending.clear()
    }

    suspend fun enqueueLastFm(
        artist: String,
        track: String,
        timestampSeconds: Long,
        album: String? = null,
        durationSeconds: Int = 0,
        nowSeconds: () -> Long = { System.currentTimeMillis() / 1000L },
    ) {
        enqueue(
            PendingScrobble(
                service = ScrobbleService.LASTFM,
                artist = artist,
                track = track,
                album = album,
                durationSeconds = durationSeconds,
                timestampSeconds = timestampSeconds,
            ),
            nowSeconds = nowSeconds,
        )
    }

    suspend fun enqueueListenBrainz(
        artist: String,
        track: String,
        album: String?,
        startMs: Long,
        endMs: Long,
        durationMs: Long,
        nowSeconds: () -> Long = { System.currentTimeMillis() / 1000L },
    ) {
        val ts = (startMs / 1000L).takeIf { it > 0L } ?: nowSeconds()
        enqueue(
            PendingScrobble(
                service = ScrobbleService.LISTENBRAINZ,
                artist = artist,
                track = track,
                album = album,
                timestampSeconds = ts,
                startMs = startMs,
                endMs = endMs,
                durationMs = durationMs,
            ),
            nowSeconds = nowSeconds,
        )
    }

    private suspend fun enqueue(
        entry: PendingScrobble,
        nowSeconds: () -> Long,
    ) = withContext(Dispatchers.IO) {
        mutex.withLock {
            ensureLoadedLocked()
            pending.add(entry)
            pruneLocked(nowSeconds())
            persistLocked()
        }
    }

    internal suspend fun snapshot(): List<PendingScrobble> = withContext(Dispatchers.IO) {
        mutex.withLock {
            ensureLoadedLocked()
            pending.toList()
        }
    }

    suspend fun flush(
        isOnline: Boolean,
        lastFmEnabled: Boolean,
        listenBrainzToken: String?,
        nowSeconds: () -> Long = { System.currentTimeMillis() / 1000L },
        submitLastFm: suspend (PendingScrobble) -> Boolean = { item ->
            LastFM.scrobble(
                artist = item.artist,
                track = item.track,
                timestamp = item.timestampSeconds,
                album = item.album,
                duration = item.durationSeconds.takeIf { it > 0 },
            ).isSuccess
        },
        submitListenBrainz: suspend (String, PendingScrobble) -> Boolean = { token, item ->
            ListenBrainzManager.submitFinishedRaw(
                token = token,
                artist = item.artist,
                track = item.track,
                album = item.album,
                startMs = item.startMs,
                endMs = item.endMs,
                durationMs = item.durationMs,
            )
        },
    ) {
        if (!isOnline) return
        withContext(Dispatchers.IO) {
            mutex.withLock {
                ensureLoadedLocked()
                pruneLocked(nowSeconds())
                if (pending.isEmpty()) {
                    persistLocked()
                    return@withLock
                }

                var lastFmStopped = !lastFmEnabled
                var lbStopped = listenBrainzToken.isNullOrBlank()
                val remaining = mutableListOf<PendingScrobble>()
                var changed = false

                for (item in pending) {
                    when (item.service) {
                        ScrobbleService.LASTFM -> {
                            if (lastFmStopped) {
                                remaining.add(item)
                            } else if (submitLastFm(item)) {
                                changed = true
                            } else {
                                lastFmStopped = true
                                remaining.add(item)
                            }
                        }

                        ScrobbleService.LISTENBRAINZ -> {
                            val token = listenBrainzToken
                            if (lbStopped || token.isNullOrBlank()) {
                                remaining.add(item)
                            } else if (submitListenBrainz(token, item)) {
                                changed = true
                            } else {
                                lbStopped = true
                                remaining.add(item)
                            }
                        }
                    }
                }

                if (changed) {
                    pending.clear()
                    pending.addAll(remaining)
                    persistLocked()
                }
            }
        }
    }

    private fun ensureLoadedLocked() {
        if (loaded) return
        loaded = true
        val file = storeFile ?: return
        if (!file.exists()) return
        runCatching {
            val raw = file.readText()
            if (raw.isNotBlank()) {
                pending.clear()
                pending.addAll(json.decodeFromString(listSerializer, raw))
            }
        }.onFailure {
            Log.w(TAG, "Failed to read offline scrobbles: ${it.message}")
        }
    }

    private fun pruneLocked(nowSec: Long) {
        val minTs = nowSec - MAX_AGE_SECONDS
        pending.removeAll { item ->
            val itemTs = item.timestampSeconds.takeIf { it > 0L } ?: (item.startMs / 1000L)
            itemTs in 1L until minTs
        }
        if (pending.size > MAX_ENTRIES) {
            val dropCount = pending.size - MAX_ENTRIES
            repeat(dropCount) { pending.removeAt(0) }
        }
    }

    private fun persistLocked() {
        val file = storeFile ?: return
        runCatching {
            file.parentFile?.mkdirs()
            if (pending.isEmpty()) {
                if (file.exists()) file.delete()
            } else {
                val tmp = File(file.parentFile, "$FILE_NAME.tmp")
                tmp.writeText(json.encodeToString(listSerializer, pending))
                if (!tmp.renameTo(file)) {
                    file.writeText(tmp.readText())
                    tmp.delete()
                }
            }
        }.onFailure {
            Log.w(TAG, "Failed to persist offline scrobbles: ${it.message}")
        }
    }
}
