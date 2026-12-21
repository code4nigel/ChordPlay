package com.music.bitchord.data.canvas

import com.music.bitchord.data.DebugLog as Log
import com.music.bitchord.data.Http
import com.music.bitchord.data.spotify.SpotifyRateLimit
import com.google.protobuf.CodedInputStream
import com.google.protobuf.CodedOutputStream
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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.util.Collections
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

/**
 * Spotify's own Canvas — the feature these other providers are named after.
 *
 * There is no public API for it. The web player asks for it with the `canvas`
 * GraphQL query on Pathfinder ([SpotifyCanvasQuery]), authenticated with a
 * bearer token minted from the listener's own session — see [SpotifyToken].
 * The older protobuf endpoint ([CANVAS_URL]) is kept as a fallback for when
 * that query fails outright.
 * That means this source is the one of the four that needs the listener to
 * hand something over first (Settings > their `sp_dc` session cookie); with
 * no cookie set [SpotifyToken.accessToken] returns null before any request is
 * made, so this is a free no-op until then.
 *
 * The wire format is hand-rolled rather than generated: the message shapes
 * are tiny — one string in, a handful of strings out — and pulling in protoc
 * codegen for two fields is not worth the build-time dependency. Field
 * numbers below are Spotify's own, not chosen by us; get them wrong and the
 * response silently parses to nothing rather than failing loudly, so they
 * are commented with what each one actually is.
 */
object SpotifyCanvas {

    private const val TAG = "SpotifyCanvas"
    private const val SEARCH_URL = "https://api.spotify.com/v1/search"
    private const val ALBUM_TRACKS_URL = "https://api.spotify.com/v1/albums"
    private const val CANVAS_URL = "https://spclient.wg.spotify.com/canvaz-cache/v0/canvases"
    private const val PATHFINDER_URL = "https://api-partner.spotify.com/pathfinder/v1/query"
    private const val MAX_PATHFINDER_HITS = 5
    private const val MAX_CANVAS_CANDIDATES = 3
    private const val HIT_TTL_MS = 15 * 60_000L
    private const val MISS_TTL_MS = 60_000L
    private const val TRACK_CACHE_SIZE = 128
    private const val ALBUM_CACHE_SIZE = 64

    /**
     * spclient gates this path to Spotify's own apps by user agent; the web
     * player's own UA is turned away, so this wears a mobile client's instead.
     */
    private const val SPOTIFY_APP_UA = "Spotify/9.0.34.593 iOS/18.4 (iPhone15,3)"

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val CANVAS_URL_REGEX = Regex("""https://[^"'\s\x00-\x1F]+\.cnvs\.mp4""")
    private val requestSemaphore = Semaphore(2)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private class CacheEntry<T>(val value: T, val expiresAtMs: Long)

    private fun <T> newLruCache(maxSize: Int): MutableMap<String, CacheEntry<T>> =
        Collections.synchronizedMap(
            object : LinkedHashMap<String, CacheEntry<T>>(maxSize, 0.75f, true) {
                override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry<T>>) =
                    size > maxSize
            },
        )

    private val trackSearchCache = newLruCache<CanvasArtwork?>(TRACK_CACHE_SIZE)
    private val albumSearchCache = newLruCache<CanvasArtwork?>(ALBUM_CACHE_SIZE)
    private val canvasUrlCache = newLruCache<String?>(TRACK_CACHE_SIZE)
    private val inFlightTrackSearch = ConcurrentHashMap<String, Deferred<CanvasArtwork?>>()
    private val inFlightAlbumSearch = ConcurrentHashMap<String, Deferred<CanvasArtwork?>>()
    private val cacheGeneration = AtomicLong(0L)

    fun clearCache() {
        cacheGeneration.incrementAndGet()
        synchronized(trackSearchCache) { trackSearchCache.clear() }
        synchronized(albumSearchCache) { albumSearchCache.clear() }
        synchronized(canvasUrlCache) { canvasUrlCache.clear() }
    }

    private fun cacheKey(vararg parts: String?): String =
        parts.joinToString("|") { it.orEmpty().trim().lowercase(Locale.ROOT) }

    private data class TrackHit(val uri: String, val title: String, val artist: String, val album: String?)
    private data class SearchResult(val hits: List<TrackHit>, val transientFailure: Boolean)
    private data class CanvasUrlOutcome(val url: String?, val transientFailure: Boolean)
    private data class TrackSearchOutcome(val artwork: CanvasArtwork?, val cacheableMiss: Boolean)

    suspend fun search(title: String, artist: String, album: String?): CanvasArtwork? {
        if (SpotifyRateLimit.remainingCooldownMs() > 0L) {
            Log.d(TAG, "Spotify rate-limit cooldown active; skipping canvas search")
            return null
        }
        val key = cacheKey(title, artist, album)
        val now = System.currentTimeMillis()
        trackSearchCache[key]?.takeIf { now < it.expiresAtMs }?.let { return it.value }

        val token = SpotifyToken.accessToken()
        if (token == null) {
            Log.d(TAG, "no access token (cookie unset or mint failed); skipping")
            return null
        }

        val startGen = cacheGeneration.get()
        val job = inFlightTrackSearch.computeIfAbsent(key) {
            scope.async {
                try {
                    performTrackSearch(title, artist, album, token, startGen).also { outcome ->
                        val found = outcome.artwork
                        if (cacheGeneration.get() == startGen &&
                            SpotifyRateLimit.remainingCooldownMs() == 0L &&
                            (found != null || outcome.cacheableMiss)
                        ) {
                            val ttl = if (found != null) HIT_TTL_MS else MISS_TTL_MS
                            trackSearchCache[key] = CacheEntry(found, System.currentTimeMillis() + ttl)
                        }
                    }.artwork
                } finally {
                    inFlightTrackSearch.remove(key)
                }
            }
        }
        return job.await()
    }

    private suspend fun performTrackSearch(
        title: String,
        artist: String,
        album: String?,
        token: String,
        startGen: Long,
    ): TrackSearchOutcome {
        val triedUris = HashSet<String>(MAX_CANVAS_CANDIDATES * 4)
        var anyTransientFailure = false

        suspend fun tryCandidates(
            label: String,
            hits: List<TrackHit>,
            queryAlbum: String?,
        ): CanvasArtwork? {
            val wantAlbumNorm = album?.takeIf { it.isNotBlank() }?.normalizeForMatch()
            for ((index, hit) in hits.asSequence().filter { it.uri !in triedUris }.take(MAX_CANVAS_CANDIDATES).withIndex()) {
                if (SpotifyRateLimit.remainingCooldownMs() > 0L) {
                    anyTransientFailure = true
                    return null
                }
                if (index > 0) delay(Random.nextLong(50L, 120L))
                triedUris.add(hit.uri)
                val outcome = fetchCanvasUrl(hit.uri, token, startGen)
                if (outcome.transientFailure) anyTransientFailure = true
                val canvasUrl = outcome.url ?: continue
                val safeAlbum = hit.album?.takeIf {
                    wantAlbumNorm == null || it.normalizeForMatch() == wantAlbumNorm
                }
                Log.d(TAG, "canvas for '${hit.title}' by '${hit.artist}' ($label, queryAlbum=${queryAlbum != null})")
                return CanvasArtwork(
                    url = canvasUrl,
                    title = hit.title,
                    artist = hit.artist,
                    album = safeAlbum,
                    source = CanvasSource.SPOTIFY,
                )
            }
            return null
        }

        // Pathfinder first (web player search), then REST fallback; retry both
        // without the album qualifier if YouTube Music's album name prevented hits.
        val attempts: List<Pair<String, String?>> = if (album.isNullOrBlank()) {
            listOf("primary" to null)
        } else {
            listOf("with-album" to album, "album-free" to null)
        }

        for ((phase, queryAlbum) in attempts) {
            if (SpotifyRateLimit.remainingCooldownMs() > 0L) {
                anyTransientFailure = true
                break
            }
            val pathfinder = searchViaPathfinder(title, artist, queryAlbum, token)
            if (pathfinder.transientFailure) anyTransientFailure = true
            Log.d(TAG, "pathfinder ($phase) returned ${pathfinder.hits.size} hit(s) (transient=${pathfinder.transientFailure})")
            tryCandidates("pathfinder/$phase", pathfinder.hits, queryAlbum)?.let {
                return TrackSearchOutcome(it, cacheableMiss = true)
            }

            if (SpotifyRateLimit.remainingCooldownMs() > 0L) {
                anyTransientFailure = true
                break
            }
            val rest = searchViaRest(title, artist, queryAlbum, token)
            if (rest.transientFailure) anyTransientFailure = true
            Log.d(TAG, "rest ($phase) returned ${rest.hits.size} hit(s) (transient=${rest.transientFailure})")
            tryCandidates("rest/$phase", rest.hits, queryAlbum)?.let {
                return TrackSearchOutcome(it, cacheableMiss = true)
            }
        }

        Log.d(TAG, "no canvas for '$title' by '$artist' (tried=${triedUris.size}, transientFailure=$anyTransientFailure)")
        return TrackSearchOutcome(artwork = null, cacheableMiss = !anyTransientFailure)
    }

    /**
     * Asks Spotify Pathfinder for up to [MAX_PATHFINDER_HITS] candidate tracks via v2 POST
     * (refreshing a stale persisted-query hash once), falling back to v1 GET if needed.
     *
     * When a hit includes `name`/`artists`, exact matches are ranked first; when those GraphQL
     * fields are absent, the top hits are preserved in order so Pathfinder relevance still works.
     */
    private suspend fun searchViaPathfinder(
        title: String,
        artist: String,
        album: String?,
        token: String,
        isRetry: Boolean = false,
    ): SearchResult {
        if (SpotifyRateLimit.remainingCooldownMs() > 0L) return SearchResult(emptyList(), transientFailure = true)
        val clientToken = SpotifyToken.clientToken()
        if (clientToken == null) {
            Log.d(TAG, "no client token; skipping pathfinder search")
            return SearchResult(emptyList(), transientFailure = true)
        }
        val hash = queryHashes.hashFor(
            operation = SpotifyCanvasQuery.SEARCH_TRACKS_OPERATION,
            fallback = SpotifyCanvasQuery.KNOWN_SEARCH_TRACKS_HASH,
            forceRefresh = isRetry,
        )
        val searchTerm = listOfNotNull(title, artist, album)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        val variablesObj = buildJsonObject {
            put("searchTerm", searchTerm)
            put("offset", 0)
            put("limit", 10)
            put("numberOfTopResults", 5)
            put("includeAudiobooks", false)
            put("includePreReleases", false)
        }
        val postBody = buildJsonObject {
            put("operationName", SpotifyCanvasQuery.SEARCH_TRACKS_OPERATION)
            put("variables", variablesObj)
            putJsonObject("extensions") {
                putJsonObject("persistedQuery") {
                    put("version", 1)
                    put("sha256Hash", hash)
                }
            }
        }.toString()

        val headers = webPlayerHeaders(token, clientToken)
        val v2Res = requestSemaphore.withPermit {
            canvasPostResponse(
                SpotifyCanvasQuery.ENDPOINT,
                postBody.toRequestBody("application/json".toMediaType()),
                headers,
            )
        }
        if (v2Res.code == 429) {
            SpotifyRateLimit.recordRateLimit(v2Res.retryAfterMs?.div(1_000L)?.toString())
            Log.w(TAG, "pathfinder v2 search rate-limited (429)")
            return SearchResult(emptyList(), transientFailure = true)
        }
        if (v2Res.code in 200..299) SpotifyRateLimit.reset()

        val v2Root = v2Res.body?.let { runCatching { json.parseToJsonElement(it) as? JsonObject }.getOrNull() }
        val v2Stale = (v2Root?.get("errors") as? JsonArray)
            ?.mapNotNull { (it as? JsonObject)?.get("message")?.jsonPrimitive?.contentOrNull }
            ?.any { it.contains("PersistedQueryNotFound", ignoreCase = true) } == true
        if (v2Stale && !isRetry) {
            return searchViaPathfinder(title, artist, album, token, isRetry = true)
        }
        val v2Hits = parsePathfinderHits(v2Root, title, artist, album)
        if (v2Hits.isNotEmpty()) return SearchResult(v2Hits, transientFailure = false)
        val v2ValidResponse = v2Res.code in 200..299 && v2Root != null && v2Root["data"] is JsonObject
        if (v2Res.body == null) Log.w(TAG, "pathfinder v2 search failed, http ${v2Res.code}; trying v1")

        if (SpotifyRateLimit.remainingCooldownMs() > 0L) return SearchResult(emptyList(), transientFailure = true)

        val extensions = buildJsonObject {
            putJsonObject("persistedQuery") {
                put("version", 1)
                put("sha256Hash", hash)
            }
        }.toString()
        val v1Url = PATHFINDER_URL.toHttpUrl().newBuilder()
            .addQueryParameter("operationName", SpotifyCanvasQuery.SEARCH_TRACKS_OPERATION)
            .addQueryParameter("variables", variablesObj.toString())
            .addQueryParameter("extensions", extensions)
            .build()
            .toString()
        val v1Res = requestSemaphore.withPermit {
            canvasGetResponse(v1Url, headers)
        }
        if (v1Res.code == 429) {
            SpotifyRateLimit.recordRateLimit(v1Res.retryAfterMs?.div(1_000L)?.toString())
            Log.w(TAG, "pathfinder v1 search rate-limited (429)")
            return SearchResult(emptyList(), transientFailure = true)
        }
        if (v1Res.code in 200..299) SpotifyRateLimit.reset()
        val v1Body = v1Res.body
        if (v1Body == null) {
            Log.w(TAG, "pathfinder search failed, http ${v1Res.code}")
            return SearchResult(emptyList(), transientFailure = !v2ValidResponse)
        }
        val v1Root = runCatching { json.parseToJsonElement(v1Body) as? JsonObject }.getOrNull()
        val v1ValidResponse = v1Res.code in 200..299 && v1Root != null && v1Root["data"] is JsonObject
        val v1Hits = parsePathfinderHits(v1Root, title, artist, album)
        if (v1Hits.isEmpty()) {
            Log.w(TAG, "pathfinder response had no hits (http ${v1Res.code})")
        }
        return SearchResult(v1Hits, transientFailure = !v2ValidResponse && !v1ValidResponse)
    }

    private fun parsePathfinderHits(
        root: JsonObject?,
        title: String,
        artist: String,
        album: String?,
    ): List<TrackHit> {
        val items = root?.get("data")?.jsonObject
            ?.get("searchV2")?.jsonObject
            ?.get("tracksV2")?.jsonObject
            ?.get("items")?.jsonArray
            ?: return emptyList()

        val exact = mutableListOf<Pair<TrackHit, Boolean>>()
        val unlabelled = mutableListOf<TrackHit>()
        val wantAlbumNorm = album?.takeIf { it.isNotBlank() }?.normalizeForMatch()

        for (entry in items) {
            val itemObj = (entry as? JsonObject)?.get("item") as? JsonObject ?: continue
            val data = itemObj["data"] as? JsonObject ?: continue
            val uri = data["uri"]?.jsonPrimitive?.contentOrNull
                ?: data["id"]?.jsonPrimitive?.contentOrNull?.let { "spotify:track:$it" }
                ?: continue
            val gotName = data["name"]?.jsonPrimitive?.contentOrNull
            val gotArtists = ((data["artists"] as? JsonObject)?.get("items") as? JsonArray)
                ?.mapNotNull { artistItem ->
                    val obj = artistItem as? JsonObject ?: return@mapNotNull null
                    (obj["profile"] as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull
                        ?: obj["name"]?.jsonPrimitive?.contentOrNull
                }
                .orEmpty()
            val gotAlbum = (data["albumOfTrack"] as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull

            if (gotName != null && gotArtists.isNotEmpty()) {
                if (!isMatch(gotName, gotArtists, title, artist)) continue
                val albumExact = wantAlbumNorm != null && gotAlbum?.normalizeForMatch() == wantAlbumNorm
                val matchedAlbum = gotAlbum?.takeIf { album.isNullOrBlank() || it.normalizeForMatch() == wantAlbumNorm }
                exact += TrackHit(uri, gotName, gotArtists.joinToString(", "), matchedAlbum) to albumExact
            } else {
                unlabelled += TrackHit(uri, title, artist, album)
            }
        }

        val rankedExact = exact.sortedByDescending { it.second }.map { it.first }
        return (rankedExact + unlabelled).distinctBy { it.uri }.take(MAX_PATHFINDER_HITS)
    }

    private suspend fun searchViaRest(title: String, artist: String, album: String?, token: String): SearchResult {
        if (SpotifyRateLimit.remainingCooldownMs() > 0L) return SearchResult(emptyList(), transientFailure = true)
        val query = listOfNotNull(title, artist, album)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        val url = SEARCH_URL.toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("type", "track")
            .addQueryParameter("limit", "10")
            .build()
            .toString()

        val res = requestSemaphore.withPermit {
            canvasGetResponse(url, webPlayerHeaders(token))
        }
        if (res.code == 429) {
            SpotifyRateLimit.recordRateLimit(res.retryAfterMs?.div(1_000L)?.toString())
            Log.w(TAG, "search request rate-limited (429)")
            return SearchResult(emptyList(), transientFailure = true)
        }
        if (res.code in 200..299) SpotifyRateLimit.reset()
        val body = res.body
        if (body == null) {
            Log.w(TAG, "search request failed, http ${res.code}")
            return SearchResult(emptyList(), transientFailure = true)
        }
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
        if (root == null) {
            Log.w(TAG, "search response wasn't JSON (http ${res.code})")
            return SearchResult(emptyList(), transientFailure = true)
        }
        val items = root["tracks"]?.jsonObject?.get("items")?.jsonArray
        if (items == null) {
            Log.w(TAG, "search response had no tracks.items (http ${res.code})")
            return SearchResult(emptyList(), transientFailure = true)
        }

        val wantAlbumNorm = album?.takeIf { it.isNotBlank() }?.normalizeForMatch()
        val matches = mutableListOf<Pair<TrackHit, Boolean>>()
        for (item in items) {
            val track = item as? JsonObject ?: continue
            val trackTitle = track["name"]?.jsonPrimitive?.contentOrNull ?: continue
            val artists = track["artists"]?.jsonArray
                ?.mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.contentOrNull }
                .orEmpty()
            if (!isMatch(trackTitle, artists, title, artist)) continue

            val uri = track["uri"]?.jsonPrimitive?.contentOrNull ?: continue
            val albumName = track["album"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull
            val albumExact = wantAlbumNorm != null && albumName?.normalizeForMatch() == wantAlbumNorm
            val safeAlbum = albumName?.takeIf { album.isNullOrBlank() || it.normalizeForMatch() == wantAlbumNorm }
            matches += TrackHit(uri, trackTitle, artists.joinToString(", ").ifBlank { artist }, safeAlbum) to albumExact
        }
        return SearchResult(matches.sortedByDescending { it.second }.map { it.first }, transientFailure = false)
    }

    /**
     * A release's canvas, read off its first track — Spotify hangs Canvas off
     * individual tracks, not the release itself, so there is no album-level
     * lookup to make directly.
     */
    suspend fun searchAlbum(album: String, artist: String): CanvasArtwork? {
        if (SpotifyRateLimit.remainingCooldownMs() > 0L) {
            Log.d(TAG, "Spotify rate-limit cooldown active; skipping album canvas search")
            return null
        }
        val key = cacheKey(album, artist)
        val now = System.currentTimeMillis()
        albumSearchCache[key]?.takeIf { now < it.expiresAtMs }?.let { return it.value }

        val token = SpotifyToken.accessToken() ?: return null
        val startGen = cacheGeneration.get()
        val job = inFlightAlbumSearch.computeIfAbsent(key) {
            scope.async {
                try {
                    performAlbumSearch(album, artist, token, startGen).also { outcome ->
                        val found = outcome.artwork
                        if (cacheGeneration.get() == startGen &&
                            SpotifyRateLimit.remainingCooldownMs() == 0L &&
                            (found != null || outcome.cacheableMiss)
                        ) {
                            val ttl = if (found != null) HIT_TTL_MS else MISS_TTL_MS
                            albumSearchCache[key] = CacheEntry(found, System.currentTimeMillis() + ttl)
                        }
                    }.artwork
                } finally {
                    inFlightAlbumSearch.remove(key)
                }
            }
        }
        return job.await()
    }

    private suspend fun performAlbumSearch(
        album: String,
        artist: String,
        token: String,
        startGen: Long,
    ): TrackSearchOutcome {
        val url = SEARCH_URL.toHttpUrl().newBuilder()
            .addQueryParameter("q", "$album $artist")
            .addQueryParameter("type", "album")
            .addQueryParameter("limit", "10")
            .build()
            .toString()

        val res = requestSemaphore.withPermit {
            canvasGetResponse(url, webPlayerHeaders(token))
        }
        if (res.code == 429) {
            SpotifyRateLimit.recordRateLimit(res.retryAfterMs?.div(1_000L)?.toString())
            return TrackSearchOutcome(null, cacheableMiss = false)
        }
        if (res.code in 200..299) SpotifyRateLimit.reset()
        val body = res.body
        if (body == null) {
            Log.w(TAG, "album search failed, http ${res.code}")
            return TrackSearchOutcome(null, cacheableMiss = false)
        }
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: return TrackSearchOutcome(null, cacheableMiss = false)
        val items = root["albums"]?.jsonObject?.get("items")?.jsonArray
            ?: return TrackSearchOutcome(null, cacheableMiss = false)

        var anyTransientFailure = false
        for (item in items) {
            if (SpotifyRateLimit.remainingCooldownMs() > 0L) {
                anyTransientFailure = true
                break
            }
            val record = item as? JsonObject ?: continue
            val recordTitle = record["name"]?.jsonPrimitive?.contentOrNull ?: continue
            val artists = record["artists"]?.jsonArray
                ?.mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.contentOrNull }
                .orEmpty()
            if (!isMatch(recordTitle, artists, album, artist)) continue

            val albumId = record["id"]?.jsonPrimitive?.contentOrNull ?: continue
            val trackUri = firstTrackUri(albumId, token) ?: continue
            val outcome = fetchCanvasUrl(trackUri, token, startGen)
            if (outcome.transientFailure) anyTransientFailure = true
            val canvasUrl = outcome.url ?: continue

            Log.d(TAG, "canvas for album '$recordTitle' by ${artists.joinToString()}")
            return TrackSearchOutcome(
                artwork = CanvasArtwork(
                    url = canvasUrl,
                    title = recordTitle,
                    artist = artists.joinToString(", ").ifBlank { null },
                    album = recordTitle,
                    source = CanvasSource.SPOTIFY,
                ),
                cacheableMiss = true,
            )
        }
        return TrackSearchOutcome(null, cacheableMiss = !anyTransientFailure)
    }

    private suspend fun firstTrackUri(albumId: String, token: String): String? {
        if (SpotifyRateLimit.remainingCooldownMs() > 0L) return null
        val url = "$ALBUM_TRACKS_URL/$albumId/tracks".toHttpUrl().newBuilder()
            .addQueryParameter("limit", "1")
            .build()
            .toString()
        val res = requestSemaphore.withPermit {
            canvasGetResponse(url, webPlayerHeaders(token))
        }
        if (res.code == 429) {
            SpotifyRateLimit.recordRateLimit(res.retryAfterMs?.div(1_000L)?.toString())
            return null
        }
        if (res.code in 200..299) SpotifyRateLimit.reset()
        val body = res.body
        if (body == null) {
            Log.w(TAG, "album tracks request failed, http ${res.code}")
            return null
        }
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        return root["items"]?.jsonArray?.firstOrNull()
            ?.jsonObject?.get("uri")?.jsonPrimitive?.contentOrNull
    }

    /**
     * Coherent WebPlayer headers for `open.spotify.com`, `api-partner.spotify.com`, and
     * `api.spotify.com`. Never mixed with the mobile `SPOTIFY_APP_UA` used on `spclient`.
     */
    private fun webPlayerHeaders(
        token: String,
        clientToken: String? = SpotifyToken.clientToken(),
    ): Map<String, String> {
        val headers = mutableMapOf(
            "Authorization" to "Bearer $token",
            "App-platform" to "WebPlayer",
            "Origin" to "https://open.spotify.com",
            "Referer" to "https://open.spotify.com/",
            "Accept" to "application/json",
            "Accept-Language" to "en",
            "User-Agent" to CANVAS_UA,
        )
        clientToken?.let { headers["Client-Token"] = it }
        return headers
    }

    private fun isMatch(gotName: String, gotArtists: List<String>, wantName: String, wantArtist: String): Boolean =
        titlesMatchForCanvas(gotName, wantName) &&
            artistsMatchForCanvas(gotArtists, wantArtist, gotTitle = gotName, wantTitle = wantName)

    // ---- Pathfinder: the `canvas` GraphQL query ------------------------

    /** The live `canvas` query hash, read off the web player's own scripts. */
    private val queryHashes = SpotifyCanvasQuery.QueryHashes(
        fetch = { url -> canvasGet(url, mapOf("User-Agent" to CANVAS_UA)) },
    )

    /**
     * The track's canvas, asked for the way the current web player does; the
     * older `canvaz-cache` endpoint when Pathfinder fails or has no playable MP4.
     */
    private suspend fun fetchCanvasUrl(trackUri: String, token: String, startGen: Long): CanvasUrlOutcome {
        if (SpotifyRateLimit.remainingCooldownMs() > 0L) {
            return CanvasUrlOutcome(null, transientFailure = true)
        }
        val now = System.currentTimeMillis()
        canvasUrlCache[trackUri]?.takeIf { now < it.expiresAtMs }?.let {
            return CanvasUrlOutcome(it.value, transientFailure = false)
        }

        val outcome = when (val answer = fetchCanvasViaPathfinder(trackUri, token)) {
            is SpotifyCanvasQuery.Answer.Found -> {
                Log.d(TAG, "pathfinder canvas (${answer.type ?: "no type"}) for $trackUri")
                CanvasUrlOutcome(answer.url, transientFailure = false)
            }
            is SpotifyCanvasQuery.Answer.NoCanvas -> {
                // Pathfinder's answer isn't the last word: a video canvas can come back there
                // in a shape this can't play while canvaz-cache still hands out the plain .cnvs.mp4.
                Log.d(TAG, "pathfinder: no playable canvas for $trackUri (${answer.detail}); trying canvaz-cache")
                if (SpotifyRateLimit.remainingCooldownMs() > 0L) {
                    CanvasUrlOutcome(null, transientFailure = true)
                } else {
                    fetchCanvasViaCanvaz(trackUri, token)
                }
            }
            is SpotifyCanvasQuery.Answer.Failed -> {
                Log.w(TAG, "pathfinder canvas query failed (${answer.reason}); trying canvaz-cache")
                if (SpotifyRateLimit.remainingCooldownMs() > 0L) {
                    CanvasUrlOutcome(null, transientFailure = true)
                } else {
                    val canvaz = fetchCanvasViaCanvaz(trackUri, token)
                    CanvasUrlOutcome(canvaz.url, transientFailure = canvaz.url == null && canvaz.transientFailure)
                }
            }
        }
        if (cacheGeneration.get() == startGen &&
            SpotifyRateLimit.remainingCooldownMs() == 0L &&
            (outcome.url != null || !outcome.transientFailure)
        ) {
            val ttl = if (outcome.url != null) HIT_TTL_MS else MISS_TTL_MS
            canvasUrlCache[trackUri] = CacheEntry(outcome.url, System.currentTimeMillis() + ttl)
        }
        return outcome
    }

    private suspend fun fetchCanvasViaPathfinder(
        trackUri: String,
        token: String,
        isRetry: Boolean = false,
    ): SpotifyCanvasQuery.Answer {
        if (SpotifyRateLimit.remainingCooldownMs() > 0L) {
            return SpotifyCanvasQuery.Answer.Failed("rate limited")
        }
        val hash = queryHashes.canvasHash(forceRefresh = isRetry)
        val res = requestSemaphore.withPermit {
            canvasPostResponse(
                SpotifyCanvasQuery.ENDPOINT,
                SpotifyCanvasQuery.requestBody(trackUri, hash).toRequestBody("application/json".toMediaType()),
                webPlayerHeaders(token),
            )
        }
        if (res.code == 429) {
            SpotifyRateLimit.recordRateLimit(res.retryAfterMs?.div(1_000L)?.toString())
            return SpotifyCanvasQuery.Answer.Failed("http 429")
        }
        if (res.code in 200..299) SpotifyRateLimit.reset()
        val body = res.body ?: return SpotifyCanvasQuery.Answer.Failed("http ${res.code}")

        val answer = SpotifyCanvasQuery.parse(body)
        // A rebuilt web player retires the old hash: look it up again once.
        if (answer is SpotifyCanvasQuery.Answer.Failed && answer.staleHash && !isRetry) {
            return fetchCanvasViaPathfinder(trackUri, token, isRetry = true)
        }
        return answer
    }

    // ---- canvaz-cache: protobuf request/response (fallback) ------------

    private data class CanvasHit(val id: String?, val url: String, val trackUri: String?)

    private suspend fun fetchCanvasViaCanvaz(trackUri: String, token: String): CanvasUrlOutcome {
        if (SpotifyRateLimit.remainingCooldownMs() > 0L) {
            return CanvasUrlOutcome(null, transientFailure = true)
        }
        val requestBody = encodeCanvasRequest(trackUri)
            .toRequestBody("application/protobuf".toMediaType())
        // spclient uses the mobile app fingerprint ONLY — never attach WebPlayer
        // Client-Token, App-platform: WebPlayer, Origin, or Chrome UA alongside it.
        val request = Request.Builder()
            .url(CANVAS_URL)
            .post(requestBody)
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/protobuf")
            .header("Accept-Language", "en")
            .header("User-Agent", SPOTIFY_APP_UA)
            .build()

        var transientFailure = false
        val bytes = requestSemaphore.withPermit {
            runCatching {
                Http.client.newCall(request).execute().use { response ->
                    if (response.code == 429) {
                        SpotifyRateLimit.recordRateLimit(response.header("Retry-After"))
                        Log.w(TAG, "canvaz-cache http 429 for $trackUri")
                        transientFailure = true
                        return@use null
                    }
                    if (!response.isSuccessful) {
                        Log.w(TAG, "canvaz-cache http ${response.code} for $trackUri")
                        transientFailure = true
                        return@use null
                    }
                    SpotifyRateLimit.reset()
                    response.body?.bytes()
                }
            }.onFailure {
                Log.w(TAG, "canvaz-cache request threw: ${it.message}")
                transientFailure = true
            }.getOrNull()
        } ?: return CanvasUrlOutcome(null, transientFailure = transientFailure)

        // The structured parse first — it can tell this track's own clip apart
        // from another one Spotify bundled in the same response. The regex is
        // the fallback: it only needs a *.cnvs.mp4 URL to be sitting somewhere
        // in the bytes as a plain UTF-8 string, so it still finds a clip if a
        // field number above turns out to be stale even though the search
        // above already picked the right track.
        val hits = decodeCanvasResponse(bytes)
        val structured = hits.firstOrNull { it.trackUri == trackUri }?.url ?: hits.firstOrNull()?.url
        if (structured != null) {
            Log.d(TAG, "canvaz-cache hit for $trackUri")
            return CanvasUrlOutcome(structured, transientFailure = false)
        }

        val fallback = CANVAS_URL_REGEX.find(String(bytes, Charsets.ISO_8859_1))?.value
        if (fallback == null) {
            Log.d(TAG, "canvaz-cache had nothing for $trackUri")
        } else {
            Log.d(TAG, "canvaz-cache url recovered by regex fallback for $trackUri")
        }
        return CanvasUrlOutcome(fallback, transientFailure = false)
    }

    /** `CanvasRequest { repeated Track tracks = 1; Track { string track_uri = 1; } }` */
    private fun encodeCanvasRequest(trackUri: String): ByteArray {
        val track = ByteArrayOutputStream().let { buffer ->
            val out = CodedOutputStream.newInstance(buffer)
            out.writeString(1, trackUri)
            out.flush()
            buffer.toByteArray()
        }
        val request = ByteArrayOutputStream()
        val out = CodedOutputStream.newInstance(request)
        out.writeByteArray(1, track)
        out.flush()
        return request.toByteArray()
    }

    /**
     * `CanvasResponse { repeated Canvas canvases = 1; }`, `Canvas { id = 1;
     * canvas_url = 2; ...; track_uri = 5; ... }` — only the fields this needs
     * are read, everything else is skipped rather than modelled.
     */
    private fun decodeCanvasResponse(bytes: ByteArray): List<CanvasHit> = runCatching {
        val hits = mutableListOf<CanvasHit>()
        val input = CodedInputStream.newInstance(bytes)
        while (!input.isAtEnd) {
            val tag = input.readTag()
            if (tag == 0) break
            if (tag ushr 3 == 1) {
                decodeCanvas(input.readByteArray())?.let(hits::add)
            } else {
                input.skipField(tag)
            }
        }
        hits
    }.getOrElse { emptyList() }

    private fun decodeCanvas(bytes: ByteArray): CanvasHit? = runCatching {
        var id: String? = null
        var url: String? = null
        var trackUri: String? = null
        val input = CodedInputStream.newInstance(bytes)
        while (!input.isAtEnd) {
            val tag = input.readTag()
            if (tag == 0) break
            when (tag ushr 3) {
                1 -> id = input.readString()
                2 -> url = input.readString()
                5 -> trackUri = input.readString()
                else -> input.skipField(tag)
            }
        }
        url?.let { CanvasHit(id, it, trackUri) }
    }.getOrNull()
}
