/*
 * Ported from Convx (https://github.com/cosmictaserdev-creator/Convx, GPL-3.0).
 * Copyright (C) 2026 Kushagra Singh and BitChord contributors <https://github.com/kushagrasinghx/BitChord>
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.music.bitchord.data.sources.module

import android.util.Log
import com.music.bitchord.data.TrackLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * A module/index URL with its host hidden, for logging.
 *
 * These URLs point at the module index the build secret supplies —
 * [SourceRegistry][com.music.bitchord.data.sources.SourceRegistry] never
 * shows it on screen (see the sources settings screen), so debug logcat
 * shouldn't hand it out either. Only the host is sensitive; the path is kept
 * so a fetch failure or cache hit is still traceable to which endpoint it was.
 */
internal fun redactModuleUrl(url: String): String =
    runCatching {
        val uri = java.net.URI(url)
        "${uri.scheme}://***${uri.rawPath.orEmpty()}"
    }.getOrDefault("***")

/**
 * Fetches a module index, downloads and loads module JS, and calls the
 * module's exported search/stream functions.
 *
 * Ported from Convx's `ModuleManager`, adapted to use BitChord's shared
 * [Http.client] OkHttp instance rather than a separate Ktor client.
 *
 * One instance should be held per [ModuleSource] config so that loaded
 * engines survive across successive search calls.
 */
class ModuleManager {

    private val json = Json {
        isLenient = true
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    /**
     * JS engines, keyed by module id. Delegates to [QuickJsExecutor]'s LRU pool.
     *
     * Concurrent because [ModuleSource.search][com.music.bitchord.data.sources.ModuleSource.search]
     * loads every module in an index at the same time, and a plain HashMap
     * resizing under two of those at once corrupts quietly rather than loudly.
     */
    private val loadedModules = java.util.concurrent.ConcurrentHashMap<String, LoadedModule>()
    private val pinnedMetadata = java.util.concurrent.ConcurrentHashMap<String, PinnedModuleMetadata>()

    private data class PinnedModuleMetadata(
        val codeSha256: String,
        val wireSha256: String,
        val version: String,
        val code: Int,
        val downloadUrl: String,
    )

    data class LoadedModule(
        val module: SpineModule,
        val jsCode: String,
        val baseUrl: String,
        val pinnedSha256: String = ModuleIndex.sha256Hex(jsCode),
    )

    // ── Sharing one answer between every caller that wants it ──────────────

    /**
     * Where every module call this class makes is started, deliberately *not*
     * the caller's scope, and why the losers of a race no longer cost the
     * module's server a wasted answer. See [SharedCalls].
     */
    private val calls = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * A cache key from its parts, each one length-prefixed.
     *
     * Not a separator character, because there isn't a safe one: a query is
     * arbitrary user-adjacent text and a track id is whatever the module's
     * backend uses, so any byte picked as a delimiter is a byte one of them
     * may legitimately contain. Length prefixes make the parts unambiguous
     * whatever they hold. A collision here would not fail — it would serve one
     * track's stream URL for another.
     */
    private fun keyOf(vararg parts: String) = parts.joinToString("|") { "${it.length}:$it" }

    private val loads = SharedCalls<LoadedModule>(ttlMs = 0, scope = calls, log = ::logReuse)
    private val searches = SharedCalls<ModuleSearchResponse>(SEARCH_TTL_MS, calls, ::logReuse)
    private val streams = SharedCalls<ModuleStreamResponse>(STREAM_TTL_MS, calls, ::logReuse)

    private fun logReuse(line: String) = TrackLog.d(TAG, line)

    // ── Index ─────────────────────────────────────────────────────────────

    private class CachedIndex(val modules: List<SpineModule>, val fetchedAtMs: Long)

    /**
     * Parsed indexes, keyed by source URL.
     *
     * Substituting one track asks for the index twice — once to search, once
     * to turn the match into a stream URL — and every track after it asks
     * again. That is two network round trips per play for a document that
     * changes when someone publishes a module, which is to say hardly ever:
     * measured at ~460ms of a ~2.1s substitution, or roughly a fifth of the
     * wait before audio starts, spent re-fetching bytes already in hand.
     *
     * Held behind [indexLock] rather than a plain map because the search and
     * the stream call can overlap across tracks, and two coroutines missing
     * the cache together would each start their own fetch.
     */
    private val indexCache = mutableMapOf<String, CachedIndex>()
    private val indexLock = Mutex()

    /**
     * GETs [sourceUrl], parses every `"category:*"` key, returns all modules.
     *
     * Served from [indexCache] while an earlier answer is still inside
     * [INDEX_TTL_MS]. A failed fetch is never cached — a source that was
     * briefly unreachable should be retried on the next track, not written
     * off for the rest of the window.
     */
    suspend fun fetchIndex(sourceUrl: String): Result<List<SpineModule>> =
        withContext(Dispatchers.IO) {
            runCatching { ModuleHttp.validateSafeHttpsUrl(sourceUrl) }
                .onFailure {
                    TrackLog.e(TAG, "  ✗ fetchIndex REJECTED unsafe URL ${redactModuleUrl(sourceUrl)}: ${it.message}")
                }
                .getOrElse { return@withContext Result.failure(it) }

            indexLock.withLock {
                val cached = indexCache[sourceUrl]
                if (cached != null &&
                    System.currentTimeMillis() - cached.fetchedAtMs < INDEX_TTL_MS
                ) {
                    TrackLog.d(TAG, "▶ fetchIndex(${redactModuleUrl(sourceUrl)}) — CACHE HIT (${cached.modules.size} modules)")
                    return@withContext Result.success(cached.modules)
                }

                TrackLog.d(TAG, "▶ fetchIndex(${redactModuleUrl(sourceUrl)})")
                runCatching {
                    val body = ModuleHttp.executeGetText(
                        url = sourceUrl,
                        maxBytes = ModuleHttp.MAX_INDEX_BYTES,
                    )
                    if (body.isBlank()) {
                        throw Exception("Empty body from ${redactModuleUrl(sourceUrl)}")
                    }
                    val modules = ModuleIndex.parseModules(json, body)
                    TrackLog.d(TAG, "  Parsed ${modules.size} modules")
                    modules
                }.onSuccess {
                    indexCache[sourceUrl] = CachedIndex(it, System.currentTimeMillis())
                }.onFailure {
                    TrackLog.e(TAG, "  ✗ fetchIndex FAILED for ${redactModuleUrl(sourceUrl)}: ${it.message}", it)
                }
            }
        }

    // ── Load ──────────────────────────────────────────────────────────────

    /**
     * Downloads a module's JS and initialises a QuickJS engine for it.
     *
     * [resolveBaseUrl] turns a relative `module.download` filename into an
     * absolute base — callers pass `{ sourceUrl.substringBeforeLast("/") }`.
     *
     * Results are cached; a second call for the same id returns immediately.
     *
     * The cache is checked against the executor rather than on its own. Engines
     * are LRU-capped over there and this map is not told when one is evicted,
     * so a hit here could name a module whose engine had already been closed —
     * and the caller then went straight to a `callExport` that could only fail
     * with "not loaded". Re-initialising costs a JS evaluation, but not the
     * download: the source is what this map is really holding.
     */
    suspend fun loadModule(
        module: SpineModule,
        resolveBaseUrl: suspend (String) -> String = { it },
    ): Result<LoadedModule> = loads.get(
        key = module.id,
        describe = { "▶ loadModule(${module.id})" },
    ) {
        loadModuleNow(module, resolveBaseUrl)
    }

    /**
     * The download and engine initialisation itself.
     *
     * Shared only while it is running, never by time: what it returns depends
     * on whether [QuickJsExecutor] still holds an engine for the module, and
     * that pool evicts on its own schedule. Caching the answer across time
     * would hand back a [LoadedModule] whose engine had since been closed —
     * the exact failure the `isLoaded` check below exists to catch. Sharing the
     * *download* between two callers who miss together is the part worth
     * having, and it is the part that reaches the network.
     */
    private suspend fun loadModuleNow(
        module: SpineModule,
        resolveBaseUrl: suspend (String) -> String,
    ): Result<LoadedModule> = withContext(Dispatchers.IO) {
        val cached = loadedModules[module.id]
        if (cached != null) {
            if (isModuleUpdated(cached.module, module)) {
                TrackLog.d(TAG, "▶ loadModule(${module.id}) — descriptor updated, reloading")
                unloadModule(module.id)
            } else {
                val integrityError = verifyStoredIntegrity(cached, module)
                if (integrityError != null) {
                    TrackLog.e(TAG, "  ✗ Integrity check FAILED for cached module ${module.id}: ${integrityError.message}")
                    unloadModule(module.id)
                    return@withContext Result.failure(integrityError)
                }
                if (QuickJsExecutor.isLoaded(module.id)) {
                    if (!QuickJsExecutor.verifyLoadedSha256(module.id, cached.pinnedSha256)) {
                        TrackLog.e(TAG, "  ✗ QuickJS engine SHA-256 mismatch for ${module.id}")
                        unloadModule(module.id)
                        return@withContext Result.failure(
                            SecurityException("Module ${module.id} engine failed SHA-256 verification"),
                        )
                    }
                    TrackLog.d(TAG, "▶ loadModule(${module.id}) — CACHE HIT")
                    return@withContext Result.success(cached)
                }
                val revived = QuickJsExecutor
                    .loadModule(
                        moduleId = module.id,
                        jsCode = cached.jsCode,
                        fetchBase = cached.baseUrl,
                        expectedSha256 = cached.pinnedSha256,
                    )
                    .map { cached }
                if (revived.isSuccess) return@withContext revived
                unloadModule(module.id)
                return@withContext revived
            }
        }

        TrackLog.d(TAG, "▶ loadModule(${module.id}) download=${module.download}")
        runCatching {
            val expectedSha256 = if (!module.sha256.isNullOrBlank()) {
                ModuleIndex.normalizeSha256(module.sha256)
                    ?: throw SecurityException("Invalid sha256 checksum format for module ${module.id}")
            } else {
                null
            }

            val downloadUrl = resolveModuleDownloadUrl(module, resolveBaseUrl)
            ModuleHttp.validateSafeHttpsUrl(downloadUrl)

            TrackLog.d(TAG, "  Resolved download URL: ${redactModuleUrl(downloadUrl)}")
            val fetched = ModuleHttp.executeGetBytes(
                url = downloadUrl,
                maxBytes = ModuleHttp.MAX_MODULE_JS_BYTES,
            )
            if (fetched.bytes.isEmpty()) {
                throw Exception("Empty body for module ${module.id}")
            }

            val wireSha256 = ModuleIndex.sha256Hex(fetched.bytes)
            if (expectedSha256 != null && !ModuleIndex.constantTimeEquals(wireSha256, expectedSha256)) {
                throw SecurityException(
                    "SHA-256 mismatch for module ${module.id}: expected=$expectedSha256 actual=$wireSha256",
                )
            }

            val jsCode = fetched.bytes.toString(fetched.charset)
            val codeSha256 = ModuleIndex.sha256Hex(jsCode)
            val baseUrl = downloadUrl.substringBeforeLast("/")

            QuickJsExecutor.loadModule(
                moduleId = module.id,
                jsCode = jsCode,
                fetchBase = baseUrl,
                expectedSha256 = codeSha256,
            ).getOrThrow()

            val loaded = LoadedModule(
                module = module,
                jsCode = jsCode,
                baseUrl = baseUrl,
                pinnedSha256 = codeSha256,
            )
            pinnedMetadata[module.id] = PinnedModuleMetadata(
                codeSha256 = codeSha256,
                wireSha256 = wireSha256,
                version = module.version,
                code = module.code,
                downloadUrl = downloadUrl,
            )
            loadedModules[module.id] = loaded
            TrackLog.d(TAG, "  ✓ Loaded module ${module.id}: ${jsCode.length} chars, sha256=${codeSha256.take(12)}…, baseUrl=${redactModuleUrl(baseUrl)}")
            loaded
        }.onFailure {
            TrackLog.e(TAG, "  ✗ loadModule FAILED for ${module.id}: ${it.message}", it)
        }
    }

    private suspend fun resolveModuleDownloadUrl(
        module: SpineModule,
        resolveBaseUrl: suspend (String) -> String,
    ): String {
        val rawDownload = module.download.trim()
        if (rawDownload.isEmpty()) {
            throw IllegalArgumentException("Empty download URL for module ${module.id}")
        }
        if (rawDownload.startsWith("//")) {
            throw SecurityException("Protocol-relative download URL is not allowed for module ${module.id}")
        }
        val colonIdx = rawDownload.indexOf(':')
        val firstDelim = rawDownload.indexOfAny(charArrayOf('/', '?', '#'))
        val hasExplicitScheme = colonIdx > 0 && (firstDelim == -1 || colonIdx < firstDelim)
        if (hasExplicitScheme) {
            return ModuleHttp.validateSafeHttpsUrl(rawDownload).toString()
        }
        val base = resolveBaseUrl(rawDownload).trim()
        val baseUrl = ModuleHttp.validateSafeHttpsUrl(base)
        val baseWithSlash = (baseUrl.toString().trimEnd('/') + "/").toHttpUrlOrNull()
            ?: throw IllegalArgumentException("Invalid base URL for module ${module.id}")
        return baseWithSlash.resolve(rawDownload)?.toString()
            ?: throw IllegalArgumentException("Could not resolve download path for module ${module.id}")
    }

    private fun isModuleUpdated(previous: SpineModule, current: SpineModule): Boolean =
        previous.version != current.version ||
            previous.code != current.code ||
            previous.download != current.download ||
            previous.sha256 != current.sha256

    private fun verifyStoredIntegrity(loaded: LoadedModule, current: SpineModule): SecurityException? {
        val actualCodeSha256 = ModuleIndex.sha256Hex(loaded.jsCode)
        if (!ModuleIndex.constantTimeEquals(actualCodeSha256, loaded.pinnedSha256)) {
            return SecurityException("Stored module ${loaded.module.id} JS failed pinned SHA-256 verification")
        }
        val pinned = pinnedMetadata[loaded.module.id]
            ?: return SecurityException("Missing pinned metadata for module ${loaded.module.id}")
        if (!ModuleIndex.constantTimeEquals(actualCodeSha256, pinned.codeSha256)) {
            return SecurityException("Stored module ${loaded.module.id} JS diverged from pinned metadata SHA-256")
        }
        if (!current.sha256.isNullOrBlank()) {
            val expected = ModuleIndex.normalizeSha256(current.sha256)
                ?: return SecurityException("Invalid sha256 checksum format for module ${current.id}")
            if (!ModuleIndex.constantTimeEquals(pinned.wireSha256, expected)) {
                return SecurityException("Pinned module ${current.id} SHA-256 does not match index sha256")
            }
        }
        return null
    }

    // ── Search ────────────────────────────────────────────────────────────

    suspend fun searchTracks(
        loaded: LoadedModule,
        query: String,
        limit: Int = 50,
        settings: Map<String, String> = emptyMap(),
    ): Result<ModuleSearchResponse> = searches.get(
        // Everything the module is told, because everything the module is told
        // can change the answer. The settings belong in the key as much as the
        // query does: the same search under a different quality tier is a
        // different question.
        key = keyOf(loaded.module.id, query, limit.toString(), contextArg(settings)),
        describe = { "▶ searchTracks() module=${loaded.module.id} query=\"$query\" limit=$limit" },
    ) {
        searchTracksNow(loaded, query, limit, settings)
    }

    private suspend fun searchTracksNow(
        loaded: LoadedModule,
        query: String,
        limit: Int,
        settings: Map<String, String>,
    ): Result<ModuleSearchResponse> = withContext(Dispatchers.IO) {
        val contextObj = contextJson(settings)
        TrackLog.d(TAG, "▶ searchTracks() module=${loaded.module.id} query=\"$query\" limit=$limit")
        runCatching {
            verifyStoredIntegrity(loaded, loaded.module)?.let { err ->
                unloadModule(loaded.module.id)
                throw err
            }
            val args = buildJsonArray {
                add(query)
                add(limit)
                add(contextObj)
            }
            val result = QuickJsExecutor.callExport(
                moduleId = loaded.module.id,
                functionName = "searchTracks",
                args = args,
            ).getOrThrow()
            json.decodeFromString<ModuleSearchResponse>(result).also {
                TrackLog.d(TAG, "  ✓ Parsed ${it.tracks.size} tracks (total=${it.total})")
            }
        }.onCancellation().onFailure {
            TrackLog.e(TAG, "  ✗ searchTracks FAILED for ${loaded.module.id} query='$query': ${it.message}", it)
        }
    }

    // ── Stream ────────────────────────────────────────────────────────────

    /**
     * @param quality the tier to ask for — `LOSSLESS`, `HIGH` or `LOW`.
     *   Passed as the export's second argument *and* as a setting, because
     *   modules read it from whichever of the two they were written against:
     *   `getTrackStreamUrl(id, preferredQuality, context)` takes the argument,
     *   while the multi-source ones prefer `context.settings.quality.value`
     *   and treat the argument as a fallback. Sending only one of them left
     *   the better-featured modules on their own default, which is how a
     *   request for lossless arrived at the server as no request at all.
     */
    suspend fun getStreamUrl(
        loaded: LoadedModule,
        trackId: String,
        quality: String = "",
        settings: Map<String, String> = emptyMap(),
    ): Result<ModuleStreamResponse> = streams.get(
        key = keyOf(loaded.module.id, trackId, quality, contextArg(settings)),
        describe = { "▶ getStreamUrl() module=${loaded.module.id} trackId=$trackId quality=$quality" },
    ) {
        getStreamUrlNow(loaded, trackId, quality, settings)
    }

    private suspend fun getStreamUrlNow(
        loaded: LoadedModule,
        trackId: String,
        quality: String,
        settings: Map<String, String>,
    ): Result<ModuleStreamResponse> = withContext(Dispatchers.IO) {
        val contextObj = contextJson(settings)
        TrackLog.d(TAG, "▶ getStreamUrl() module=${loaded.module.id} trackId=$trackId quality=$quality")
        runCatching {
            verifyStoredIntegrity(loaded, loaded.module)?.let { err ->
                unloadModule(loaded.module.id)
                throw err
            }
            val args = buildJsonArray {
                add(trackId)
                add(quality)
                add(contextObj)
            }
            val result = QuickJsExecutor.callExport(
                moduleId = loaded.module.id,
                functionName = "getTrackStreamUrl",
                args = args,
            ).getOrThrow()
            json.decodeFromString<ModuleStreamResponse>(result).also {
                TrackLog.d(TAG, "  ✓ streamUrl=${it.streamUrl?.take(100) ?: "<none>"} quality=${it.track?.audioQuality}")
            }
        }.onCancellation().onFailure {
            TrackLog.e(TAG, "  ✗ getStreamUrl FAILED for ${loaded.module.id} trackId=$trackId: ${it.message}", it)
        }
    }

    // ── Failure handling ──────────────────────────────────────────────────

    /**
     * Re-throws a cancellation that [runCatching] caught.
     *
     * `runCatching` catches `Throwable`, which includes the
     * `CancellationException` a coroutine is cancelled with — so a caller
     * giving up on a lookup came back through here as a *module failure*,
     * logged with a stack trace as though somebody's server had misbehaved.
     * It sent debugging in the wrong direction more than once: a lookup
     * abandoned 66ms short of its answer reads identically to one the server
     * refused. Worse, it lets the rest of the block carry on doing work for a
     * coroutine that is already dead.
     */
    private fun <T> Result<T>.onCancellation(): Result<T> = also {
        (exceptionOrNull() as? CancellationException)?.let { throw it }
    }

    // ── Context ───────────────────────────────────────────────────────────

    /**
     * The `context` argument every export takes.
     *
     * A module reads a setting as `context.settings.<key>.value` — the extra
     * `value` wrapper is there because a module's own settings schema
     * describes each key as an object with a type, a label and a current
     * value, and the host hands back the same shape it was given. This was
     * previously built as `{settings:{value:{…}}}`, one level short and with
     * the wrapper on the wrong side, so *no* module could read *any* setting
     * out of it: every lookup landed on undefined and fell through to the
     * module's own default. Silent, and worth exactly one misplaced brace.
     */
    private fun contextJson(settings: Map<String, String>): JsonObject = buildJsonObject {
        putJsonObject("settings") {
            for ((key, value) in settings) {
                putJsonObject(key) {
                    put("value", value)
                }
            }
        }
    }

    private fun contextArg(settings: Map<String, String>): String = contextJson(settings).toString()

    // ── Lifecycle ─────────────────────────────────────────────────────────

    fun unloadModule(moduleId: String) {
        loadedModules.remove(moduleId)
        pinnedMetadata.remove(moduleId)
        QuickJsExecutor.unload(moduleId)
    }

    /**
     * Everything this manager is holding, dropped.
     *
     * The shared answers go with the engines rather than outliving them. This
     * is reached when a source is edited or removed — the module index, and so
     * every answer that came out of it, is about a configuration that no longer
     * exists, and serving one from cache afterwards would be answering a
     * question about the old server with the new one selected.
     */
    fun unloadAll() {
        loadedModules.clear()
        pinnedMetadata.clear()
        loads.clear()
        searches.clear()
        streams.clear()
        QuickJsExecutor.unloadAll()
    }

    private companion object {
        const val TAG = "BitChord"

        /**
         * How long a fetched index is trusted. Long enough that a run of
         * tracks costs one fetch between them, short enough that a module
         * published or pulled today is picked up without restarting the app.
         */
        const val INDEX_TTL_MS = 10 * 60 * 1000L

        /**
         * How long a search answer is trusted, on the same reasoning as
         * [INDEX_TTL_MS] and for a question that changes even less often:
         * whether a catalogue holds a given recording is not a fact that turns
         * over minute to minute. Every query that reaches here is a
         * [TrackMatcher][com.music.bitchord.data.sources.TrackMatcher] one —
         * title and artist for a track being matched, never anything a user
         * typed — so nobody is ever looking at these results waiting for them
         * to refresh.
         */
        const val SEARCH_TTL_MS = 10 * 60 * 1000L

        /**
         * How long a stream URL is reused.
         *
         * Shorter than the rest, because this one has an expiry that is not
         * ours to set: a module's URL is signed, at around five hours on the
         * catalogues in use here. Five minutes is far enough inside that to be
         * certain a reused URL still works, and long enough to cover what
         * actually repeats — the two candidates one match tries in turn, and
         * the second look arriving at the same track moments later. The same
         * trade [StreamChoice][com.music.bitchord.playback.StreamChoice] makes,
         * with a wider margin because nothing here can tell whether the bytes
         * behind the URL were ever successfully read.
         */
        const val STREAM_TTL_MS = 5 * 60 * 1000L

        /**
         * How many shared answers to keep. A queue's worth of tracks at two
         * queries and a stream call each, several times over, with room to
         * spare — the point is a bound, not a budget.
         */
        const val MAX_SHARED = 128
    }
}
