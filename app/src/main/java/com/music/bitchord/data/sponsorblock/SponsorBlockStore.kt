package com.music.bitchord.data.sponsorblock

import android.content.Context
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * SponsorBlock segment cache & cookie-free fetcher.
 *
 * Combines:
 * - 5-char SHA-256 hash prefix privacy lookup with a dedicated cookie-free OkHttpClient
 * - 7-day JSON disk cache (up to 500 videos) so replays & offline downloads still skip
 * - 5-minute global backoff on 429/5xx errors
 * - Sibling-bucket caching (caches all videos returned in the same prefix response)
 * - In-flight prefix deduplication via [CompletableDeferred]
 */
object SponsorBlockStore {
    const val TTL_MS = 7L * 24 * 60 * 60 * 1000
    const val MAX_DISK = 500
    const val BACKOFF_MS = 5L * 60 * 1000
    private const val FILE = "sponsorblock.json"

    @Serializable
    private data class Entry(val at: Long, val parts: List<SponsorBlock.Segment>)

    private val serializer = MapSerializer(String.serializer(), Entry.serializer())
    private val memory = ConcurrentHashMap<String, Entry>()
    private val failed = ConcurrentHashMap.newKeySet<String>()
    private val inFlightPrefixes = ConcurrentHashMap<String, CompletableDeferred<Map<String, List<SponsorBlock.Segment>>?>>()
    private val mutex = Mutex()
    private var file: File? = null
    private var loaded = false

    @Volatile private var pausedUntil = 0L

    @Volatile internal var apiBase: String = SponsorBlock.API
    @Volatile internal var now: () -> Long = System::currentTimeMillis

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .callTimeout(4, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    fun init(context: Context) {
        file = File(context.filesDir, FILE)
    }

    /** Cached segments for [videoId] (all skip categories), or null if uncached/expired. */
    fun cached(videoId: String): List<SponsorBlock.Segment>? {
        val entry = memory[videoId] ?: return null
        return entry.parts.takeIf { now() - entry.at < TTL_MS }
    }

    /** Fetches or returns cached SponsorBlock skip segments for [videoId]. */
    suspend fun parts(videoId: String): List<SponsorBlock.Segment> = withContext(Dispatchers.IO) {
        loadDisk()
        cached(videoId)?.let { return@withContext it }
        if (videoId in failed || now() < pausedUntil) return@withContext emptyList()

        val prefix = SponsorBlock.hashPrefix(videoId)
        val created = CompletableDeferred<Map<String, List<SponsorBlock.Segment>>?>()
        val existing = inFlightPrefixes.putIfAbsent(prefix, created)
        val bucket = if (existing != null) {
            existing.await()
        } else {
            try {
                val fetched = fetchPrefixBucket(prefix)
                created.complete(fetched)
                fetched
            } catch (t: Throwable) {
                created.complete(null)
                null
            } finally {
                inFlightPrefixes.remove(prefix, created)
            }
        }

        if (bucket == null) {
            failed += videoId
            return@withContext emptyList()
        }

        val timestamp = now()
        // Cache all sibling videos returned in this prefix bucket to avoid future lookups.
        bucket.forEach { (vid, segs) ->
            memory[vid] = Entry(timestamp, segs)
        }
        val targetParts = bucket[videoId].orEmpty()
        memory.putIfAbsent(videoId, Entry(timestamp, targetParts))
        saveDisk()
        targetParts
    }

    private fun fetchPrefixBucket(prefix: String): Map<String, List<SponsorBlock.Segment>>? {
        val all = SponsorBlock.Category.entries.map { it.key }
        val url = SponsorBlock.lookupUrlForPrefix(prefix, all).replaceFirst(SponsorBlock.API, apiBase)
        val request = Request.Builder().url(url).header("Accept", "application/json").get().build()
        return runCatching {
            client.newCall(request).execute().use { response ->
                when {
                    response.code == 404 -> emptyMap()
                    response.isSuccessful -> SponsorBlock.parseAll(response.body.string(), all)
                    else -> {
                        pausedUntil = now() + BACKOFF_MS
                        null
                    }
                }
            }
        }.getOrElse {
            pausedUntil = now() + BACKOFF_MS
            null
        }
    }

    fun failedFor(videoId: String): Boolean = videoId in failed

    internal fun reset() {
        memory.clear()
        failed.clear()
        inFlightPrefixes.clear()
        pausedUntil = 0L
        loaded = true
    }

    private suspend fun loadDisk() {
        if (loaded) return
        mutex.withLock {
            if (loaded) return
            loaded = true
            val f = file ?: return
            runCatching {
                if (!f.exists()) return
                val stored = SponsorBlock.json.decodeFromString(serializer, f.readText())
                val fresh = stored.filterValues { now() - it.at < TTL_MS }
                fresh.forEach { (k, v) -> memory.putIfAbsent(k, v) }
            }
        }
    }

    private suspend fun saveDisk() {
        val f = file ?: return
        mutex.withLock {
            runCatching {
                val keep = memory.entries
                    .filter { now() - it.value.at < TTL_MS }
                    .sortedByDescending { it.value.at }
                    .take(MAX_DISK)
                    .associate { it.key to it.value }
                val tmp = File(f.parentFile, "$FILE.tmp")
                tmp.writeText(SponsorBlock.json.encodeToString(serializer, keep))
                tmp.renameTo(f)
            }
        }
    }
}
