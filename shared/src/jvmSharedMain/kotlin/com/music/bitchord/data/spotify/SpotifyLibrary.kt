package com.music.bitchord.data.spotify

import com.music.bitchord.data.Http
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random

/** Shared HTTP 429 cooldown tracker across Spotify Library, Importer, and Canvas endpoints. */
object SpotifyRateLimit {
    private const val BASE_BACKOFF_MS = 5_000L
    private const val MAX_BACKOFF_MS = 120_000L

    @Volatile
    private var cooldownUntilMs = 0L
    private val streak = AtomicInteger(0)

    fun remainingCooldownMs(now: Long = System.currentTimeMillis()): Long =
        (cooldownUntilMs - now).coerceAtLeast(0L)

    fun parseRetryAfterMs(headerValue: String?): Long? {
        val seconds = headerValue?.trim()?.toLongOrNull() ?: return null
        if (seconds <= 0L) return null
        return (seconds * 1_000L).coerceIn(2_000L, MAX_BACKOFF_MS)
    }

    fun recordRateLimit(retryAfterHeader: String? = null, now: Long = System.currentTimeMillis()): Long {
        val attempt = streak.getAndIncrement().coerceAtMost(4)
        val exp = (BASE_BACKOFF_MS shl attempt).coerceAtMost(MAX_BACKOFF_MS)
        val baseWait = parseRetryAfterMs(retryAfterHeader) ?: exp
        val jitter = Random.nextLong(400L, 1_200L)
        val waitMs = (baseWait + jitter).coerceAtMost(MAX_BACKOFF_MS)
        val target = now + waitMs
        if (target > cooldownUntilMs) {
            cooldownUntilMs = target
        }
        return waitMs
    }

    fun reset() {
        streak.set(0)
        cooldownUntilMs = 0L
    }
}

/** A Spotify playlist's page id in the detail stack: this plus the playlist id (or [SpotifyLibrary.LIKED_ID]). */
const val SPOTIFY_PAGE_PREFIX = "spotify:playlist:"

data class SpotifyPlaylist(
    val id: String,
    val name: String,
    val owner: String?,
    val imageUrl: String?,
)

data class SpotifyTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String?,
    val durationMs: Int,
    val imageUrl: String?,
)

object SpotifyLibrary {
    /** The web player's bearer, and its client token when there is one. */
    class Tokens(val bearer: String, val clientToken: String?)

    /**
     * Where the tokens come from: the phone mints them in a WebView, the desktop in JavaFX's.
     * Null tokens mean signed out or expired.
     */
    fun interface Auth {
        suspend fun tokens(): Tokens?
    }

    /** Installed by each application at start-up; until then every call fails as signed out. */
    @Volatile
    var auth: Auth? = null

    /** Whether a Spotify session is currently configured and available. */
    @Volatile
    var isConnected: () -> Boolean = { auth != null }

    private const val GQL = "https://api-partner.spotify.com/pathfinder/v2/query"
    private const val LIBRARY = "973e511ca44261fda7eebac8b653155e7caee3675abb4fb110cc1b8c78b091c3"
    private const val PLAYLIST = "346811f856fb0b7e4f6c59f8ebea78dd081c6e2fb01b77c954b26259d5fc6763"
    /** The pseudo-playlist id for the Liked Songs collection, which has no playlist uri. */
    const val LIKED_ID = "liked"
    /** Spotify's own Liked Songs artwork, the purple heart; the collection has no cover of its own. */
    private const val LIKED_COVER = "https://misc.scdn.co/liked-songs/liked-songs-640.png"
    private const val LIKED = "087278b20b743578a6262c2b0b4bcd20d879c503cc359a2285baf083ef944240"
    /** WebPlayer Chrome UA matching [SpotifyToken] and [SpotifyCanvas]. */
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/122.0.0.0 Safari/537.36"
    private const val MAX_PAGES = 100
    private const val PAGE_JITTER_MIN_MS = 150L
    private const val PAGE_JITTER_MAX_MS = 350L
    private const val PLAYLISTS_TTL_MS = 90_000L
    private const val TRACKS_HIT_TTL_MS = 3 * 60_000L
    private const val TRACKS_EMPTY_TTL_MS = 45_000L
    private const val META_HIT_TTL_MS = 10 * 60_000L
    private const val META_MISS_TTL_MS = 2 * 60_000L
    private const val CACHE_MAX_ENTRIES = 64

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val mediaType = "application/json; charset=utf-8".toMediaType()
    private val requestSemaphore = Semaphore(2)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private class CacheEntry<T>(val value: T, val expiresAtMs: Long)

    private fun <T> newLruCache(): MutableMap<String, CacheEntry<T>> = Collections.synchronizedMap(
        object : LinkedHashMap<String, CacheEntry<T>>(CACHE_MAX_ENTRIES, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry<T>>) =
                size > CACHE_MAX_ENTRIES
        },
    )

    @Volatile
    private var lastAuthKey: String? = null
    private val playlistsCache = newLruCache<List<SpotifyPlaylist>>()
    private val tracksCache = newLruCache<List<SpotifyTrack>>()
    private val coverCache = newLruCache<String?>()
    private val titleCache = newLruCache<String?>()
    private val inFlightPlaylists = ConcurrentHashMap<String, Deferred<List<SpotifyPlaylist>>>()
    private val inFlightCovers = ConcurrentHashMap<String, Deferred<String?>>()
    private val inFlightTitles = ConcurrentHashMap<String, Deferred<String?>>()

    fun clearCache() {
        playlistsCache.clear()
        tracksCache.clear()
        coverCache.clear()
        titleCache.clear()
    }

    private fun syncSessionCache(tokenBearer: String) {
        val key = tokenBearer.take(24)
        if (lastAuthKey != key) {
            lastAuthKey = key
            clearCache()
        }
    }

    /** Every playlist in the library, however many pages it takes. */
    suspend fun playlists(): List<SpotifyPlaylist> = withContext(Dispatchers.IO) {
        val headers = authHeaders()
        val now = System.currentTimeMillis()
        playlistsCache["all"]?.takeIf { now < it.expiresAtMs }?.let { return@withContext it.value }

        val job = inFlightPlaylists.computeIfAbsent("all") {
            scope.async {
                try {
                    val collected = mutableListOf<SpotifyPlaylist>()
                    var offset = 0
                    var pageCount = 0
                    while (pageCount < MAX_PAGES) {
                        if (pageCount > 0) {
                            delay(Random.nextLong(PAGE_JITTER_MIN_MS, PAGE_JITTER_MAX_MS))
                        }
                        val (items, total, raw) = playlistPage(headers, offset)
                        collected += items
                        offset += raw
                        pageCount += 1
                        if (raw == 0 || offset >= total) break
                    }
                    // Liked Songs is not a playlist to Spotify's library query, so it is
                    // always offered first rather than depending on it turning up there.
                    val result = listOf(
                        SpotifyPlaylist(id = LIKED_ID, name = "Liked Songs", owner = null, imageUrl = LIKED_COVER),
                    ) + collected
                    playlistsCache["all"] = CacheEntry(result, System.currentTimeMillis() + PLAYLISTS_TTL_MS)
                    result
                } finally {
                    inFlightPlaylists.remove("all")
                }
            }
        }
        job.await()
    }

    /**
     * Every track of a playlist, however long. [onPage] gets the running list
     * after each page, so a thousand-song playlist fills in as it loads
     * rather than appearing all at once at the end.
     */
    suspend fun tracks(
        playlistId: String,
        onPage: (List<SpotifyTrack>) -> Unit = {},
    ): List<SpotifyTrack> = withContext(Dispatchers.IO) {
        val headers = authHeaders()
        val now = System.currentTimeMillis()
        tracksCache[playlistId]?.takeIf { now < it.expiresAtMs }?.let { cached ->
            onPage(cached.value)
            return@withContext cached.value
        }

        val collected = mutableListOf<SpotifyTrack>()
        var offset = 0
        var pageCount = 0
        while (pageCount < MAX_PAGES) {
            if (pageCount > 0) {
                delay(Random.nextLong(PAGE_JITTER_MIN_MS, PAGE_JITTER_MAX_MS))
            }
            val (items, total, raw) = if (playlistId == LIKED_ID) {
                likedPage(headers, offset)
            } else {
                trackPage(headers, playlistId, offset)
            }
            collected += items
            offset += raw
            pageCount += 1
            onPage(collected.toList())
            if (raw == 0 || offset >= total) break
        }
        val ttl = if (collected.isNotEmpty()) TRACKS_HIT_TTL_MS else TRACKS_EMPTY_TTL_MS
        tracksCache[playlistId] = CacheEntry(collected.toList(), System.currentTimeMillis() + ttl)
        collected
    }

    private suspend fun playlistPage(headers: Map<String, String>, offset: Int): Triple<List<SpotifyPlaylist>, Int, Int> {
        val variables = buildJsonObject {
            putJsonArray("filters") { add("Playlists") }
            put("order", null as String?)
            put("textFilter", "")
            putJsonArray("features") {
                add("LIKED_SONGS")
                add("YOUR_EPISODES_V2")
                add("PRERELEASES")
                add("EVENTS")
            }
            put("limit", 50)
            put("offset", offset)
            put("flatten", true)
            putJsonArray("expandedFolders") {}
            put("folderUri", null as String?)
            put("includeFoldersWhenFlattening", false)
        }
        return parsePlaylistPage(gql("libraryV3", LIBRARY, variables, headers))
    }

    private suspend fun trackPage(
        headers: Map<String, String>,
        playlistId: String,
        offset: Int,
    ): Triple<List<SpotifyTrack>, Int, Int> {
        val variables = buildJsonObject {
            put("uri", "spotify:playlist:$playlistId")
            put("offset", offset)
            put("limit", 100)
            put("enableWatchFeedEntrypoint", false)
        }
        return parseTrackPage(gql("fetchPlaylist", PLAYLIST, variables, headers))
    }

    /**
     * The playlist's cover at its largest. The library list only carries a
     * thumbnail, which looks soft once it fills a playlist page's header, so
     * the page asks for the real image after it opens.
     */
    suspend fun cover(playlistId: String): String? = withContext(Dispatchers.IO) {
        if (playlistId == LIKED_ID) return@withContext LIKED_COVER
        val headers = authHeaders()
        val now = System.currentTimeMillis()
        coverCache[playlistId]?.takeIf { now < it.expiresAtMs }?.let { return@withContext it.value }

        val job = inFlightCovers.computeIfAbsent(playlistId) {
            scope.async {
                try {
                    val variables = buildJsonObject {
                        put("uri", "spotify:playlist:$playlistId")
                        put("offset", 0)
                        put("limit", 1)
                        put("enableWatchFeedEntrypoint", false)
                    }
                    val root = gql("fetchPlaylist", PLAYLIST, variables, headers)
                    val url = largestSource(root.obj("data")?.obj("playlistV2")?.obj("images"))
                    val ttl = if (url != null) META_HIT_TTL_MS else META_MISS_TTL_MS
                    coverCache[playlistId] = CacheEntry(url, System.currentTimeMillis() + ttl)
                    url
                } finally {
                    inFlightCovers.remove(playlistId)
                }
            }
        }
        job.await()
    }

    /** The playlist's title if known. */
    suspend fun playlistTitle(playlistId: String): String? = withContext(Dispatchers.IO) {
        if (playlistId == LIKED_ID) return@withContext "Liked Songs"
        val headers = authHeaders()
        val now = System.currentTimeMillis()
        titleCache[playlistId]?.takeIf { now < it.expiresAtMs }?.let { return@withContext it.value }

        val job = inFlightTitles.computeIfAbsent(playlistId) {
            scope.async {
                try {
                    val variables = buildJsonObject {
                        put("uri", "spotify:playlist:$playlistId")
                        put("offset", 0)
                        put("limit", 1)
                        put("enableWatchFeedEntrypoint", false)
                    }
                    val root = gql("fetchPlaylist", PLAYLIST, variables, headers)
                    val title = root.obj("data")?.obj("playlistV2")?.str("name")
                    val ttl = if (!title.isNullOrBlank()) META_HIT_TTL_MS else META_MISS_TTL_MS
                    titleCache[playlistId] = CacheEntry(title, System.currentTimeMillis() + ttl)
                    title
                } finally {
                    inFlightTitles.remove(playlistId)
                }
            }
        }
        job.await()
    }

    private suspend fun likedPage(headers: Map<String, String>, offset: Int): Triple<List<SpotifyTrack>, Int, Int> {
        val variables = buildJsonObject {
            put("offset", offset)
            put("limit", 100)
        }
        return parseLikedPage(gql("fetchLibraryTracks", LIKED, variables, headers))
    }

    private suspend fun authHeaders(): Map<String, String> {
        val tokens = auth?.tokens()
            ?: run {
                clearCache()
                lastAuthKey = null
                throw IllegalStateException("Spotify sign-in expired")
            }
        syncSessionCache(tokens.bearer)
        return buildMap {
            put("Authorization", "Bearer ${tokens.bearer}")
            put("Accept", "application/json")
            put("Accept-Language", "en")
            put("App-platform", "WebPlayer")
            put("Origin", "https://open.spotify.com")
            put("Referer", "https://open.spotify.com/")
            put("User-Agent", USER_AGENT)
            tokens.clientToken?.let { put("Client-Token", it) }
        }
    }

    private suspend fun gql(
        operation: String,
        hash: String,
        variables: JsonObject,
        headers: Map<String, String>,
        retriedAfter429: Boolean = false,
    ): JsonObject {
        val remaining = SpotifyRateLimit.remainingCooldownMs()
        if (remaining > 0L) {
            throw IllegalStateException("Spotify rate limit active; retry in ${(remaining + 999L) / 1000L}s")
        }

        val body = buildJsonObject {
            put("variables", variables)
            put("operationName", operation)
            putJsonObject("extensions") {
                putJsonObject("persistedQuery") {
                    put("version", 1)
                    put("sha256Hash", hash)
                }
            }
        }
        val request = Request.Builder()
            .url(GQL)
            .post(body.toString().toRequestBody(mediaType))
            .apply { headers.forEach { (name, value) -> header(name, value) } }
            .build()

        var retryWaitMs: Long? = null
        val text = requestSemaphore.withPermit {
            Http.client.newCall(request).execute().use { response ->
                val payload = response.body?.string().orEmpty()
                if (response.code == 429) {
                    val waitMs = SpotifyRateLimit.recordRateLimit(response.header("Retry-After"))
                    if (!retriedAfter429 && waitMs <= 5_500L) {
                        retryWaitMs = waitMs
                        return@use ""
                    }
                    throw IllegalStateException("Spotify $operation rate limited (429)")
                }
                if (!response.isSuccessful) {
                    throw IllegalStateException("Spotify $operation failed (${response.code})")
                }
                SpotifyRateLimit.reset()
                payload
            }
        }

        retryWaitMs?.let { waitMs ->
            delay(waitMs)
            return gql(operation, hash, variables, headers, retriedAfter429 = true)
        }

        val root = json.parseToJsonElement(text).jsonObject
        val error = root.arr("errors")?.firstOrNull()?.jsonObject?.str("message")
        if (!error.isNullOrBlank()) throw IllegalStateException(error)
        return root
    }
}

/** The playlists kept, the library's total, and how many entries the page held before filtering. */
internal fun parsePlaylistPage(root: JsonObject): Triple<List<SpotifyPlaylist>, Int, Int> {
    val library = root.obj("data")?.obj("me")?.obj("libraryV3")
        ?: throw IllegalStateException("Spotify library response was empty")
    val rawItems = library.arr("items").orEmpty()
    val items = rawItems.mapNotNull { element ->
        val wrapper = element.jsonObject.obj("item") ?: return@mapNotNull null
        val typeName = wrapper.str("__typename").orEmpty()
        if (!typeName.contains("Playlist", ignoreCase = true)) return@mapNotNull null
        val data = wrapper.obj("data") ?: return@mapNotNull null
        if (data.str("__typename") != "Playlist") return@mapNotNull null
        val uri = wrapper.str("_uri") ?: return@mapNotNull null
        val name = data.str("name").orEmpty()
        if (name.isBlank()) return@mapNotNull null
        SpotifyPlaylist(
            id = uri.substringAfterLast(":"),
            name = name,
            owner = data.obj("ownerV2")?.obj("data")?.str("name"),
            imageUrl = coverUrl(data.obj("images")),
        )
    }
    return Triple(items, library.int("totalCount") ?: rawItems.size, rawItems.size)
}

/** The tracks kept, the playlist's total, and how many entries the page held before filtering. */
internal fun parseTrackPage(root: JsonObject): Triple<List<SpotifyTrack>, Int, Int> {
    val content = root.obj("data")?.obj("playlistV2")?.obj("content")
        ?: throw IllegalStateException("Spotify playlist response was empty")
    val rawItems = content.arr("items").orEmpty()
    val items = rawItems.mapNotNull { element ->
        val data = element.jsonObject.obj("itemV2")?.obj("data") ?: return@mapNotNull null
        val title = data.str("name").orEmpty()
        if (title.isBlank()) return@mapNotNull null
        val uri = data.str("uri") ?: data.str("_uri") ?: return@mapNotNull null
        val artist = data.obj("artists")?.arr("items").orEmpty().mapNotNull { artist ->
            artist.jsonObject.obj("profile")?.str("name")?.takeIf { it.isNotBlank() }
        }.joinToString(", ")
        val album = data.obj("albumOfTrack")
        SpotifyTrack(
            id = uri.substringAfterLast(":"),
            title = title,
            artist = artist,
            album = album?.str("name"),
            durationMs = data.obj("duration")?.int("totalMilliseconds") ?: 0,
            imageUrl = album?.obj("coverArt")?.arr("sources")?.lastUrl(),
        )
    }
    return Triple(items, content.int("totalCount") ?: rawItems.size, rawItems.size)
}

/** The Liked Songs page: `me.library.tracks`, each entry wrapping the track under `track`. */
internal fun parseLikedPage(root: JsonObject): Triple<List<SpotifyTrack>, Int, Int> {
    val tracks = root.obj("data")?.obj("me")?.obj("library")?.obj("tracks")
        ?: throw IllegalStateException("Spotify liked songs response was empty")
    val rawItems = tracks.arr("items").orEmpty()
    val items = rawItems.mapNotNull { element ->
        val wrapper = element.jsonObject.obj("track") ?: return@mapNotNull null
        val data = wrapper.obj("data") ?: return@mapNotNull null
        val title = data.str("name").orEmpty()
        if (title.isBlank()) return@mapNotNull null
        val uri = wrapper.str("_uri") ?: data.str("uri") ?: return@mapNotNull null
        val album = data.obj("albumOfTrack")
        SpotifyTrack(
            id = uri.substringAfterLast(":"),
            title = title,
            artist = data.obj("artists")?.arr("items").orEmpty().mapNotNull { artist ->
                artist.jsonObject.obj("profile")?.str("name")?.takeIf { it.isNotBlank() }
            }.joinToString(", "),
            album = album?.str("name"),
            durationMs = (data.obj("trackDuration") ?: data.obj("duration"))?.int("totalMilliseconds") ?: 0,
            imageUrl = album?.obj("coverArt")?.arr("sources")?.lastUrl(),
        )
    }
    return Triple(items, tracks.int("totalCount") ?: rawItems.size, rawItems.size)
}

/**
 * The widest source of an image's first entry. Spotify lists a playlist's
 * sizes in no fixed order — a 60px thumbnail can come last — so the list is
 * read by width rather than by position.
 */
private fun largestSource(images: JsonObject?): String? =
    images?.arr("items")?.firstOrNull()?.jsonObject?.arr("sources")
        ?.mapNotNull { source ->
            val url = source.jsonObject.str("url") ?: return@mapNotNull null
            url to (source.jsonObject.int("width") ?: 0)
        }
        ?.maxByOrNull { it.second }
        ?.first

private fun coverUrl(images: JsonObject?): String? = largestSource(images)

private fun JsonArray.lastUrl(): String? =
    mapNotNull { it.jsonObject.str("url") }.lastOrNull()

private fun JsonObject.obj(key: String): JsonObject? =
    this[key]?.takeIf { it !is JsonNull }?.let { runCatching { it.jsonObject }.getOrNull() }

private fun JsonObject.arr(key: String): JsonArray? =
    this[key]?.takeIf { it !is JsonNull }?.let { runCatching { it.jsonArray }.getOrNull() }

private fun JsonObject.str(key: String): String? =
    this[key]?.takeIf { it !is JsonNull }?.jsonPrimitive?.contentOrNull

private fun JsonObject.int(key: String): Int? =
    this[key]?.takeIf { it !is JsonNull }?.jsonPrimitive?.intOrNull
