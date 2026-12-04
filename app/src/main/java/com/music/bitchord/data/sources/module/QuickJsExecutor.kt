/*
 * Ported from Convx (https://github.com/cosmictaserdev-creator/Convx, GPL-3.0).
 * Copyright (C) 2026 Kushagra Singh and BitChord contributors <https://github.com/kushagrasinghx/BitChord>
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.music.bitchord.data.sources.module

import android.util.Log
import com.music.bitchord.data.TrackLog
import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.AsyncFunctionBinding
import com.dokar.quickjs.binding.FunctionBinding
import com.dokar.quickjs.binding.define
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import okio.Buffer
import org.json.JSONObject
import java.io.IOException
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import java.util.Locale

/**
 * Sandboxed QuickJS engine pool for executing module JS.
 *
 * Modules commonly stash session/auth state in top-level variables set up
 * once at load time (e.g. an eager token pre-fetch). The old one-shot
 * executor re-evaluated the whole script on every function call, so that
 * state never survived from `searchTracks()` to `getStreamUrl()` — each
 * ran in its own throwaway VM. Keeping one engine alive per loaded module,
 * reused across calls, is what a normal module host does and what these
 * modules assume. LRU-capped at [MAX_MODULES]; least-recently-used is
 * evicted to make room rather than refusing to load past the cap.
 *
 * ### Why a module gets several engines and not one
 *
 * A QuickJS VM is a single-threaded interpreter and [callExport] drives it
 * across two `evaluate` calls with the answer parked in a global in between.
 * Both of those make one engine strictly one call at a time: two callers
 * sharing it would interleave their `evaluate`s inside the interpreter, and
 * even if they didn't, the second would overwrite `__spine_resolved_json`
 * before the first had read it — so one track's download would quietly receive
 * another track's stream URL. That was survivable while downloads drained one
 * at a time and playback asked for one track at a time; it is not survivable
 * with several downloads in flight.
 *
 * Serialising on a single engine would be correct and would also give all the
 * concurrency back, since a module's own HTTP fetches happen *inside* the VM
 * and hold it for their whole duration — measured at 7.7s for one module on
 * one query. So each module gets a small pool instead: [ENGINES_PER_MODULE]
 * independent VMs, each handed to one caller at a time, growing lazily so a
 * module nobody is hammering still costs exactly one.
 *
 * Ported from Convx's `QuickJsExecutor`, with the pool added.
 */
internal object QuickJsExecutor {

    private const val TAG = "ChordPlay"

    /**
     * How many modules stay resident.
     *
     * Has to cover a whole index, not a working set. A search fans out to
     * *every* module at once, so a cap below the index size means each search
     * evicts engines the same search is still using — and the eviction is
     * invisible to [ModuleManager], which caches the load separately and goes
     * on reporting a hit for an engine that is gone. What that produced was
     * `Module … is not loaded` on the stream call for whichever modules lost
     * the race, one wasted attempt per track, on every track. Four was the
     * ported default and is below the size of a real index.
     */
    private const val MAX_MODULES = 12

    /**
     * How many callers one module can serve at once.
     *
     * Each is a whole interpreter with the module's script evaluated into it,
     * so this is not free — and each costs whatever the module does at load
     * time, which for several of them is an eager token fetch. Three is sized
     * against the download queue's own width: enough that the workers are not
     * queueing behind each other on the one slow module in the index, few
     * enough that a three-module index is nine VMs and not thirty.
     */
    private const val ENGINES_PER_MODULE = 3

    /** Maximum QuickJS heap allocation per engine (64 MiB). */
    private const val MODULE_MEMORY_LIMIT_BYTES = 64L * 1024L * 1024L

    /** Maximum wall-clock duration for a single QuickJS evaluation (60 seconds). */
    private const val MODULE_EVALUATION_TIMEOUT_MS = 60_000L

    /**
     * One module's interpreters, and the source to make more from.
     *
     * [free] is the ones nobody is inside right now. It is unbounded and only
     * ever holds engines this pool made, so a send to it cannot fail or block;
     * a receive is a caller waiting its turn.
     */
    private class Pool(val jsCode: String, val fetchBase: String, val pinnedSha256: String) {
        val free = Channel<QuickJs>(Channel.UNLIMITED)
        val lock = Mutex()
        /** Engines made or being made — the claim that stops two callers both growing the pool. */
        var started = 0
        /** Engines actually made, for closing them on unload. Guarded by [lock]. */
        val made = mutableListOf<QuickJs>()
        /** Callers currently executing inside this module's engines; skipped during LRU eviction. */
        val inUse = java.util.concurrent.atomic.AtomicInteger()
    }

    /** Whether [moduleId] still has a live pool, i.e. hasn't been evicted. */
    fun isLoaded(moduleId: String): Boolean =
        synchronized(engineLock) { pools.containsKey(moduleId) }

    /** Verifies that the resident pool's script and pinned hash match [expectedSha256]. */
    fun verifyLoadedSha256(moduleId: String, expectedSha256: String): Boolean {
        val pool = synchronized(engineLock) { pools[moduleId] } ?: return false
        return ModuleIndex.constantTimeEquals(pool.pinnedSha256, expectedSha256) &&
            ModuleIndex.constantTimeEquals(ModuleIndex.sha256Hex(pool.jsCode), expectedSha256)
    }

    private val engineLock = Any()

    /**
     * Selects up to [excess] idle modules (oldest used first) that may be
     * closed without disrupting an active call.
     */
    internal fun evictionVictims(
        lruOrder: List<String>,
        inUse: (String) -> Int,
        excess: Int,
    ): List<String> {
        if (excess <= 0) return emptyList()
        return lruOrder.filter { inUse(it) == 0 }.take(excess)
    }

    /** LRU map: access-ordered so the oldest-used entry is first. */
    private val pools = LinkedHashMap<String, Pool>(16, 0.75f, true)

    // ── Load ─────────────────────────────────────────────────────────────

    suspend fun loadModule(
        moduleId: String,
        jsCode: String,
        fetchBase: String = "",
        expectedSha256: String? = null,
    ): Result<Unit> {
        val actualSha256 = ModuleIndex.sha256Hex(jsCode)
        if (expectedSha256 != null && !ModuleIndex.constantTimeEquals(actualSha256, expectedSha256)) {
            return Result.failure(SecurityException("Module $moduleId SHA-256 verification failed before load"))
        }

        val evicted = synchronized(engineLock) {
            val existing = pools[moduleId]
            if (existing != null) {
                if (!ModuleIndex.constantTimeEquals(existing.pinnedSha256, actualSha256) ||
                    !ModuleIndex.constantTimeEquals(ModuleIndex.sha256Hex(existing.jsCode), actualSha256)
                ) {
                    pools.remove(moduleId)?.made.orEmpty()
                } else {
                    TrackLog.d(TAG, "QuickJsExecutor.loadModule($moduleId) — ENGINE CACHE HIT")
                    return Result.success(Unit)
                }
            } else {
                buildList {
                    if (pools.size >= MAX_MODULES) {
                        val victims = evictionVictims(
                            lruOrder = pools.keys.toList(),
                            inUse = { id -> pools[id]?.inUse?.get() ?: 0 },
                            excess = pools.size - MAX_MODULES + 1,
                        )
                        victims.forEach { id ->
                            TrackLog.d(TAG, "  Evicting LRU module engine: $id")
                            pools.remove(id)?.let { addAll(it.made) }
                        }
                    }
                }
            }
        }
        evicted.forEach { runCatching { it.close() } }

        TrackLog.d(TAG, "QuickJsExecutor.loadModule($moduleId) fetchBase=${redactModuleUrl(fetchBase)} jsCodeLength=${jsCode.length}")
        return withContext(Dispatchers.Default) {
            runCatching { newEngine(jsCode, fetchBase, actualSha256) }
                .onSuccess { qjs ->
                    // The pool starts at one and grows only if two callers ever
                    // want this module at the same moment. A module that is
                    // never contended never pays for a second interpreter.
                    val pool = Pool(jsCode, fetchBase, actualSha256)
                    pool.started = 1
                    pool.made += qjs
                    pool.free.trySend(qjs)
                    synchronized(engineLock) { pools[moduleId] = pool }
                }
                .onFailure { TrackLog.e(TAG, "  ✗ loadModule FAILED for $moduleId: ${it.message}", it) }
                .map { }
        }
    }

    /** A fresh interpreter with [jsCode] evaluated into it, or a throw saying why not. */
    private suspend fun newEngine(jsCode: String, fetchBase: String, expectedSha256: String): QuickJs {
        if (!ModuleIndex.constantTimeEquals(ModuleIndex.sha256Hex(jsCode), expectedSha256)) {
            throw SecurityException("Module script failed SHA-256 integrity check")
        }
        val qjs = QuickJs.create(Dispatchers.Default)
        qjs.maxStackSize = 512 * 1024L
        qjs.memoryLimit = MODULE_MEMORY_LIMIT_BYTES
        qjs.evaluationTimeoutMillis = MODULE_EVALUATION_TIMEOUT_MS
        try {
            bindConsole(qjs)
            bindAsyncFetch(qjs, fetchBase)

            qjs.evaluate<String>(POLYFILLS)
            val cleanCode = preprocessModuleCode(jsCode)

            qjs.evaluate<String>(
                """
                var __spine_iife_error = null;
                var __spine_mod = (function() {
                    try {
                        var module = { exports: {} };
                        var exports = module.exports;
                        var self = {};
                        $cleanCode
                        if (module.exports && (module.exports.searchTracks || module.exports.getTrackStreamUrl)) {
                            return module.exports;
                        }
                        return {};
                    } catch(e) {
                        __spine_iife_error = e && e.message ? e.message : String(e);
                        return {};
                    }
                })();
                'ok'
                """.trimIndent()
            )

            val iifeError = qjs.evaluate<String>("__spine_iife_error || 'none'")
            if (iifeError != "none") throw IllegalStateException("Module init error: $iifeError")

            val keys = qjs.evaluate<String>("Object.keys(__spine_mod).join(', ')")
            TrackLog.d(TAG, "  Module exports: [$keys]")
            return qjs
        } catch (e: Throwable) {
            qjs.close()
            throw e
        }
    }

    // ── Pool ─────────────────────────────────────────────────────────────

    /**
     * An interpreter of [moduleId]'s, exclusively, until it is given back.
     *
     * Takes a free one if there is one, makes another if the pool has room, and
     * otherwise waits for whoever is using one to finish. The claim on a new
     * engine is taken *before* it is built and released if building throws, so
     * a module whose script fails to evaluate cannot permanently consume a slot
     * in the pool it never joined.
     */
    private suspend fun acquire(moduleId: String, pool: Pool): QuickJs {
        pool.free.tryReceive().getOrNull()?.let { return it }

        val mine = pool.lock.withLock {
            if (pool.started >= ENGINES_PER_MODULE) return@withLock false
            pool.started++
            true
        }
        if (!mine) return pool.free.receive()

        return try {
            newEngine(pool.jsCode, pool.fetchBase, pool.pinnedSha256).also { fresh ->
                pool.lock.withLock { pool.made += fresh }
            }
        } catch (e: Throwable) {
            pool.lock.withLock { pool.started-- }
            throw e
        }
    }

    // ── Call ─────────────────────────────────────────────────────────────

    suspend fun callExport(moduleId: String, functionName: String, args: JsonArray): Result<String> {
        val pool = synchronized(engineLock) { pools[moduleId] }
            ?: return Result.failure(IllegalStateException("Module $moduleId is not loaded"))

        if (!ModuleIndex.constantTimeEquals(ModuleIndex.sha256Hex(pool.jsCode), pool.pinnedSha256)) {
            unload(moduleId)
            return Result.failure(SecurityException("Module $moduleId failed SHA-256 verification before execution"))
        }

        TrackLog.d(TAG, "QuickJsExecutor.callExport($moduleId, $functionName) argCount=${args.size}")
        return withContext(Dispatchers.Default) {
            val qjs = try {
                acquire(moduleId, pool)
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                return@withContext Result.failure(e)
            }
            pool.inUse.incrementAndGet()
            val cancellation = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
                if (cause is kotlinx.coroutines.CancellationException) {
                    runCatching { qjs.interruptEvaluation() }
                }
            }
            try {
                callOn(qjs, moduleId, functionName, args)
            } finally {
                cancellation?.dispose()
                pool.inUse.decrementAndGet()
                // Back into circulation on every path, including a throw: an
                // engine that is never returned is a slot the pool can never
                // hand out again, and three of those would deadlock the module.
                pool.free.trySend(qjs)
            }
        }
    }

    private suspend fun callOn(
        qjs: QuickJs,
        moduleId: String,
        functionName: String,
        args: JsonArray,
    ): Result<String> =
        run {
            runCatching {
                val fnNameLiteral = encodeJsString(functionName)
                val argsJsonLiteral = encodeJsString(args.toString())

                val hasFn = qjs.evaluate<String>("typeof __spine_mod[$fnNameLiteral]")
                if (hasFn != "function") {
                    throw IllegalStateException("$functionName is not a function on module $moduleId")
                }

                // evaluate() converts a Promise via toString() instead of awaiting it.
                // Workaround: store the resolved JSON in a global var inside the async
                // IIFE, then read it in a second evaluate() call.
                qjs.evaluate<String>(
                    """
                    var __spine_resolved_json = undefined;
                    (async function() {
                        var __fnName = $fnNameLiteral;
                        var __fn = __spine_mod[__fnName];
                        if (!__fn) {
                            __spine_resolved_json = JSON.stringify({ error: __fnName + ' not found' });
                            return;
                        }
                        try {
                            var __args = JSON.parse($argsJsonLiteral);
                            var r = await __fn(...__args);
                            __spine_resolved_json = typeof r === 'string' ? r : JSON.stringify(r);
                        } catch(e) {
                            __spine_resolved_json = JSON.stringify({ error: e && e.message ? e.message : String(e) });
                        }
                    })();
                    """.trimIndent()
                )

                val rawResult = qjs.evaluate<String>("__spine_resolved_json")
                TrackLog.d(TAG, "  callExport result (${rawResult.length} chars): ${rawResult.take(500)}")
                rawResult
            }.onFailure { failure ->
                if (failure is kotlinx.coroutines.CancellationException) throw failure
                TrackLog.e(TAG, "  ✗ callExport FAILED for $moduleId.$functionName: ${failure.message}", failure)
            }
        }

    internal fun encodeJsString(value: String): String =
        Json.encodeToString(String.serializer(), value)
            .replace("\u2028", "\\u2028")
            .replace("\u2029", "\\u2029")

    // ── Unload ───────────────────────────────────────────────────────────

    fun unload(moduleId: String) {
        val closing = synchronized(engineLock) { pools.remove(moduleId) }?.made.orEmpty()
        closing.forEach { runCatching { it.close() } }
        TrackLog.d(TAG, "QuickJsExecutor.unload($moduleId)")
    }

    fun unloadAll() {
        val all = synchronized(engineLock) {
            val values = pools.values.flatMap { it.made }
            pools.clear()
            values
        }
        all.forEach { runCatching { it.close() } }
        TrackLog.d(TAG, "QuickJsExecutor.unloadAll()")
    }

    // ── Code pre-processing ──────────────────────────────────────────────

    /**
     * Strips ES-module `export` keywords so the code runs inside an IIFE
     * that wraps it in a CommonJS-style `module.exports` object.
     *
     * Also handles the template-literal export format some Spine sources use:
     * `export const x = \`…actual JS…\``
     */
    private fun preprocessModuleCode(jsCode: String): String {
        val code = jsCode.trim()

        val exportPattern = Regex("""^export\s+const\s+\w+\s*=\s*`""")
        val exportMatch = exportPattern.find(code)
        if (exportMatch != null) {
            val contentStart = exportMatch.range.last + 1
            var i = contentStart
            while (i < code.length) {
                if (code[i] == '\\' && i + 1 < code.length) { i += 2; continue }
                if (code[i] == '`') {
                    return code.substring(contentStart, i).trim()
                }
                i++
            }
            TrackLog.w(TAG, "  Template literal not closed, falling through to regex preprocess")
        }

        var result = code
        result = result.replace(Regex("""\bexport\s+default\s+(?=function|class|const|let|var|async)"""), "")
        result = result.replace(Regex("""\bexport\s+(const|let|var|function|class|async)\b"""), "$1")
        result = result.replace(Regex("""\bexport\s*\{[^}]*\}\s*;?"""), "")
        return result
    }

    // ── Console binding ──────────────────────────────────────────────────

    private fun bindConsole(qjs: QuickJs) {
        qjs.define("console") {
            function("log", object : FunctionBinding<Unit> {
                override fun invoke(args: Array<Any?>) {
                    TrackLog.d(TAG, "[JS] ${args.joinToString(" ") { it?.toString() ?: "null" }}")
                }
            })
            function("error", object : FunctionBinding<Unit> {
                override fun invoke(args: Array<Any?>) {
                    TrackLog.e(TAG, "[JS-ERR] ${args.joinToString(" ") { it?.toString() ?: "null" }}")
                }
            })
            function("warn", object : FunctionBinding<Unit> {
                override fun invoke(args: Array<Any?>) {
                    TrackLog.w(TAG, "[JS-WARN] ${args.joinToString(" ") { it?.toString() ?: "null" }}")
                }
            })
            function("info", object : FunctionBinding<Unit> {
                override fun invoke(args: Array<Any?>) {
                    TrackLog.i(TAG, "[JS-INFO] ${args.joinToString(" ") { it?.toString() ?: "null" }}")
                }
            })
        }
    }

    // ── Fetch binding ────────────────────────────────────────────────────

    private suspend fun bindAsyncFetch(qjs: QuickJs, fetchBase: String) {
        qjs.define("__spine") {
            asyncFunction("fetch", object : AsyncFunctionBinding<String> {
                override suspend fun invoke(args: Array<Any?>): String {
                    val rawUrl = args.getOrNull(0)?.toString()
                        ?: throw IllegalArgumentException("fetch requires a URL")
                    val method = args.getOrNull(1)?.toString() ?: "GET"
                    val headersJson = args.getOrNull(2)?.toString() ?: "{}"
                    val body = args.getOrNull(3)?.toString()
                    val url = resolveUrl(rawUrl, fetchBase)

                    TrackLog.d(TAG, "  → fetch $method ${redactModuleUrl(url)}")
                    val (statusCode, responseBody) = fetchUrlSync(url, method, headersJson, body)
                    TrackLog.d(TAG, "    HTTP $statusCode (${responseBody.length} bytes)")

                    val respObj = JSONObject().apply {
                        put("status", statusCode)
                        put("ok", statusCode in 200..299)
                        put("body", responseBody)
                    }
                    return respObj.toString()
                }
            })
            asyncFunction("setTimeout", object : AsyncFunctionBinding<String> {
                override suspend fun invoke(args: Array<Any?>): String {
                    val ms = args.getOrNull(1)?.toString()?.toLongOrNull() ?: 0L
                    kotlinx.coroutines.delay(ms)
                    return "0"
                }
            })
            asyncFunction("clearTimeout", object : AsyncFunctionBinding<String> {
                override suspend fun invoke(args: Array<Any?>): String = "ok"
            })
        }

        // Expose a web-compatible fetch() surface over the native binding.
        qjs.evaluate<Unit>(
            """
            var fetch = async function(url, options) {
                var method = 'GET';
                var headers = '{}';
                var body = null;
                if (options) {
                    method = options.method || 'GET';
                    if (options.headers) {
                        if (typeof options.headers === 'string') {
                            headers = options.headers;
                        } else {
                            try { headers = JSON.stringify(options.headers); } catch(e) { headers = '{}'; }
                        }
                    }
                    if (options.body !== undefined && options.body !== null) {
                        body = typeof options.body === 'string' ? options.body : JSON.stringify(options.body);
                    }
                    if (options.signal && options.signal.aborted) {
                        throw new Error('Aborted');
                    }
                }
                var raw = JSON.parse(await __spine.fetch(url, method, headers, body));
                var respBody = raw.body;
                return {
                    ok: raw.ok,
                    status: raw.status,
                    statusText: raw.ok ? 'OK' : 'Error',
                    json: function() { try { return JSON.parse(respBody); } catch(e) { throw new Error('Invalid JSON: ' + respBody.substring(0, 200)); } },
                    text: function() { return respBody; },
                    arrayBuffer: function() { throw new Error('Not implemented'); },
                    clone: function() { return this; },
                    headers: { get: function(k) { return null; } }
                };
            };

            var setTimeout = async function(fn, ms) {
                await __spine.setTimeout(null, ms || 0);
                if (typeof fn === 'function') fn();
                return 0;
            };
            var clearTimeout = function(id) {};
            """.trimIndent()
        )
    }

    // ── URL resolution ───────────────────────────────────────────────────

    internal fun resolveUrl(url: String, base: String): String {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) throw IllegalArgumentException("Empty URL")
        if (trimmed.startsWith("//")) {
            throw SecurityException("Protocol-relative URLs are not allowed")
        }
        val colonIdx = trimmed.indexOf(':')
        val firstDelim = trimmed.indexOfAny(charArrayOf('/', '?', '#'))
        val hasExplicitScheme = colonIdx > 0 && (firstDelim == -1 || colonIdx < firstDelim)
        if (hasExplicitScheme) {
            return trimmed
        }
        if (base.isBlank()) return trimmed
        val baseWithSlash = (base.trimEnd('/') + "/").toHttpUrlOrNull()
            ?: throw IllegalArgumentException("Invalid base URL")
        return baseWithSlash.resolve(trimmed)?.toString()
            ?: throw IllegalArgumentException("Could not resolve relative URL")
    }

    private fun fetchUrlSync(
        url: String,
        method: String,
        headersJson: String,
        body: String?,
    ): Pair<Int, String> {
        val headers = linkedMapOf<String, String>()
        var hasUserAgent = false
        try {
            val headersObj = JSONObject(headersJson)
            for (key in headersObj.keys()) {
                val value = headersObj.optString(key, "")
                headers[key] = value
                if (key.equals("user-agent", ignoreCase = true)) hasUserAgent = true
            }
        } catch (_: Exception) {
        }

        if (!hasUserAgent) {
            headers["User-Agent"] =
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36"
        }

        val normalizedMethod = method.uppercase(Locale.ROOT)
        val requestBody: RequestBody? = when (normalizedMethod) {
            "POST", "PUT" -> (body ?: "").toRequestBody("application/json; charset=utf-8".toMediaType())
            else -> null
        }

        val fetched = ModuleHttp.fetchWithRedirects(
            initialUrl = url,
            method = normalizedMethod,
            headers = headers,
            body = requestBody,
            maxBytes = ModuleHttp.MAX_FETCH_BYTES,
        )
        return fetched.code to fetched.bytes.toString(fetched.charset)
    }

    // ── Polyfills ────────────────────────────────────────────────────────

    private const val POLYFILLS = """
        if (typeof AbortController === 'undefined') {
            var AbortController = function() { this.signal = { aborted: false }; };
            AbortController.prototype.abort = function() { this.signal.aborted = true; };
        }

        if (typeof Object.assign !== 'function') {
            Object.assign = function(target) {
                if (target == null) throw new TypeError('Cannot convert undefined or null to object');
                var to = Object(target);
                for (var i = 1; i < arguments.length; i++) {
                    var source = arguments[i];
                    if (source != null) {
                        for (var key in source) {
                            if (Object.prototype.hasOwnProperty.call(source, key)) {
                                to[key] = source[key];
                            }
                        }
                    }
                }
                return to;
            };
        }

        if (typeof Promise.any !== 'function') {
            Promise.any = function(promises) {
                return new Promise(function(resolve, reject) {
                    var errors = [];
                    var remaining = promises.length;
                    if (remaining === 0) { reject(new AggregateError([], 'All promises were rejected')); return; }
                    promises.forEach(function(p, i) {
                        Promise.resolve(p).then(resolve, function(e) {
                            errors[i] = e;
                            remaining--;
                            if (remaining === 0) reject(new AggregateError(errors, 'All promises were rejected'));
                        });
                    });
                });
            };
        }

        if (typeof Promise.allSettled !== 'function') {
            Promise.allSettled = function(promises) {
                return Promise.all(promises.map(function(p) {
                    return Promise.resolve(p).then(
                        function(value) { return { status: 'fulfilled', value: value }; },
                        function(reason) { return { status: 'rejected', reason: reason }; }
                    );
                }));
            };
        }

        if (typeof AggregateError === 'undefined') {
            var AggregateError = function(errors, message) {
                this.errors = errors;
                this.message = message || '';
                this.name = 'AggregateError';
            };
            AggregateError.prototype = Object.create(Error.prototype);
        }

        if (typeof atob === 'undefined') {
            var atob = function(input) {
                var chars = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/=';
                var str = String(input).replace(/=+${'$'}/, '');
                var output = '';
                for (var bc = 0, bs, buffer, idx = 0; buffer = str.charAt(idx++); ~buffer && (bs = bc % 4 ? bs * 64 + buffer : buffer, bc++ % 4) ? output += String.fromCharCode(255 & bs >> (-2 * bc & 6)) : 0) {
                    buffer = chars.indexOf(buffer);
                }
                return output;
            };
        }

        if (typeof setTimeout === 'undefined') {
            var __spine_timers = {};
            var __spine_timer_id = 0;
            var setTimeout = function(fn, ms) {
                var id = ++__spine_timer_id;
                __spine_timers[id] = { fn: fn, ms: ms || 0 };
                return id;
            };
            var clearTimeout = function(id) {
                if (__spine_timers[id]) delete __spine_timers[id];
            };
        }
        if (typeof clearTimeout === 'undefined') {
            var clearTimeout = function(id) {
                if (typeof __spine_timers !== 'undefined' && __spine_timers[id]) delete __spine_timers[id];
            };
        }

        if (typeof URL === 'undefined') {
            var URL = function(url, base) {
                this.href = url;
                try {
                    var a = url.replace(/^[^:]+:/, 'http:');
                    var match = a.match(/^\/\/([^/]+)(\/.*)?$/);
                    if (match) {
                        this.hostname = match[1];
                        this.pathname = match[2] || '/';
                    } else {
                        var m2 = a.match(/^https?:\/\/([^/]+)(\/.*)?$/);
                        if (m2) { this.hostname = m2[1]; this.pathname = m2[2] || '/'; }
                    }
                } catch(e) {}
            };
        }
    """
}

/**
 * SSRF-hardened HTTP client and URL/DNS validator shared by [ModuleManager]
 * and [QuickJsExecutor].
 *
 * Enforces `https://`, blocks private/loopback/link-local/CGNAT/multicast/local
 * hostnames both before lookup and at actual DNS resolution time (preventing
 * DNS rebinding), validates redirect targets manually up to [MAX_REDIRECTS],
 * and caps response bodies so modules cannot OOM the app.
 */
internal object ModuleHttp {
    private const val MAX_REDIRECTS = 5
    const val MAX_INDEX_BYTES = 5L * 1024 * 1024
    const val MAX_MODULE_JS_BYTES = 5L * 1024 * 1024
    const val MAX_FETCH_BYTES = 8L * 1024 * 1024

    private val ipv4LiteralRegex = Regex("""^\d{1,3}(?:\.\d{1,3}){3}$""")
    private val ipv6CharsRegex = Regex("""^[0-9a-fA-F:.]+$""")
    private val localSuffixes = listOf(".local", ".internal", ".localhost", ".localdomain", ".home.arpa")
    private val redirectCodes = setOf(301, 302, 303, 307, 308)

    internal class FetchedResponse(
        val code: Int,
        val bytes: ByteArray,
        val charset: java.nio.charset.Charset,
    )

    internal val safeDns: Dns = Dns { hostname ->
        validateHostnameSyntax(hostname)
        val addresses = Dns.SYSTEM.lookup(hostname)
        if (addresses.isEmpty()) {
            throw UnknownHostException("No addresses resolved for $hostname")
        }
        for (addr in addresses) {
            if (isBlockedAddress(addr)) {
                throw UnknownHostException("Blocked non-public address for $hostname")
            }
        }
        addresses
    }

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .dns(safeDns)
            .build()
    }

    fun validateSafeHttpsUrl(rawUrl: String): HttpUrl {
        val parsed = rawUrl.trim().toHttpUrlOrNull()
            ?: throw IllegalArgumentException("Invalid URL")
        if (!parsed.isHttps) {
            throw SecurityException("Only https:// URLs are allowed (got ${parsed.scheme})")
        }
        validateHostnameSyntax(parsed.host)
        return parsed
    }

    internal fun validateHostnameSyntax(rawHost: String) {
        val host = rawHost.trim().trimEnd('.').lowercase(Locale.ROOT)
        if (host.isBlank()) {
            throw UnknownHostException("Blank hostname")
        }
        if (isIpLiteral(host)) {
            val addr = try {
                InetAddress.getByName(host)
            } catch (_: Exception) {
                throw UnknownHostException("Invalid IP literal: $host")
            }
            if (isBlockedAddress(addr)) {
                throw UnknownHostException("Blocked non-public IP address: $host")
            }
            return
        }
        if (host == "localhost" || localSuffixes.any { host.endsWith(it) }) {
            throw UnknownHostException("Blocked local hostname: $host")
        }
        if (!host.contains('.')) {
            throw UnknownHostException("Blocked single-label hostname: $host")
        }
    }

    private fun isIpLiteral(host: String): Boolean =
        ipv4LiteralRegex.matches(host) || (host.contains(':') && ipv6CharsRegex.matches(host))

    internal fun isBlockedAddress(addr: InetAddress): Boolean {
        if (addr.isAnyLocalAddress ||
            addr.isLoopbackAddress ||
            addr.isLinkLocalAddress ||
            addr.isSiteLocalAddress ||
            addr.isMulticastAddress
        ) {
            return true
        }
        val bytes = addr.address
        return when (bytes.size) {
            4 -> isBlockedIpv4(bytes)
            16 -> isBlockedIpv6(bytes)
            else -> true
        }
    }

    private fun isBlockedIpv4(bytes: ByteArray): Boolean {
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        return when {
            b0 == 0 -> true // 0.0.0.0/8 unspecified / this network
            b0 == 10 -> true // 10.0.0.0/8 RFC1918
            b0 == 100 && (b1 and 0xC0) == 64 -> true // 100.64.0.0/10 CGNAT
            b0 == 127 -> true // 127.0.0.0/8 loopback
            b0 == 169 && b1 == 254 -> true // 169.254.0.0/16 link-local / cloud metadata
            b0 == 172 && b1 in 16..31 -> true // 172.16.0.0/12 RFC1918
            b0 == 192 && b1 == 168 -> true // 192.168.0.0/16 RFC1918
            b0 >= 224 -> true // 224.0.0.0/4 multicast + 240.0.0.0/4 reserved/broadcast
            else -> false
        }
    }

    private fun isBlockedIpv6(bytes: ByteArray): Boolean {
        if (bytes.all { it == 0.toByte() }) return true // :: unspecified
        val isLoopback = (0 until 15).all { bytes[it] == 0.toByte() } && bytes[15] == 1.toByte()
        if (isLoopback) return true // ::1 loopback

        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        if ((b0 and 0xFE) == 0xFC) return true // fc00::/7 unique local
        if (b0 == 0xFE && (b1 and 0xC0) == 0x80) return true // fe80::/10 link-local
        if (b0 == 0xFE && (b1 and 0xC0) == 0xC0) return true // fec0::/10 site-local
        if (b0 == 0xFF) return true // ff00::/8 multicast

        // IPv4-mapped ::ffff:0:0/96 or IPv4-compatible ::/96
        val firstTenZero = (0 until 10).all { bytes[it] == 0.toByte() }
        if (firstTenZero &&
            ((bytes[10] == 0xFF.toByte() && bytes[11] == 0xFF.toByte()) ||
                (bytes[10] == 0.toByte() && bytes[11] == 0.toByte()))
        ) {
            return isBlockedIpv4(bytes.copyOfRange(12, 16))
        }
        // 6to4 2002::/16 embeds IPv4 in bytes 2..5
        if (b0 == 0x20 && b1 == 0x02) {
            return isBlockedIpv4(bytes.copyOfRange(2, 6))
        }
        return false
    }

    fun executeGetBytes(
        url: String,
        maxBytes: Long,
        headers: Map<String, String> = emptyMap(),
    ): FetchedResponse {
        val fetched = fetchWithRedirects(
            initialUrl = url,
            method = "GET",
            headers = headers,
            body = null,
            maxBytes = maxBytes,
        )
        if (fetched.code !in 200..299) {
            throw IOException("HTTP ${fetched.code} from ${redactModuleUrl(url)}")
        }
        return fetched
    }

    fun executeGetText(
        url: String,
        maxBytes: Long,
        headers: Map<String, String> = emptyMap(),
    ): String {
        val fetched = executeGetBytes(url, maxBytes, headers)
        return fetched.bytes.toString(fetched.charset)
    }

    fun fetchWithRedirects(
        initialUrl: String,
        method: String,
        headers: Map<String, String>,
        body: RequestBody?,
        maxBytes: Long,
    ): FetchedResponse {
        var currentUrl = validateSafeHttpsUrl(initialUrl)
        var currentMethod = method.uppercase(Locale.ROOT)
        var currentBody = body
        val currentHeaders = headers.toMutableMap()

        for (hop in 0..MAX_REDIRECTS) {
            val builder = Request.Builder().url(currentUrl)
            for ((k, v) in currentHeaders) {
                runCatching { builder.header(k, v) }
            }
            when (currentMethod) {
                "POST" -> builder.post(currentBody ?: ByteArray(0).toRequestBody(null))
                "PUT" -> builder.put(currentBody ?: ByteArray(0).toRequestBody(null))
                "DELETE" -> if (currentBody != null) builder.delete(currentBody) else builder.delete()
                "HEAD" -> builder.head()
                else -> builder.get()
            }

            client.newCall(builder.build()).execute().use { resp ->
                if (resp.code in redirectCodes) {
                    if (hop == MAX_REDIRECTS) {
                        throw IOException("Too many redirects (>$MAX_REDIRECTS)")
                    }
                    val location = resp.header("Location")?.takeIf { it.isNotBlank() }
                        ?: throw IOException("Redirect ${resp.code} missing Location")
                    val resolved = currentUrl.resolve(location)
                        ?: throw IOException("Invalid redirect Location")
                    val nextUrl = validateSafeHttpsUrl(resolved.toString())
                    if (!nextUrl.host.equals(currentUrl.host, ignoreCase = true) ||
                        nextUrl.port != currentUrl.port
                    ) {
                        currentHeaders.keys.removeIf {
                            it.equals("authorization", ignoreCase = true) ||
                                it.equals("cookie", ignoreCase = true)
                        }
                    }
                    if (resp.code == 303 ||
                        ((resp.code == 301 || resp.code == 302) &&
                            currentMethod != "GET" && currentMethod != "HEAD")
                    ) {
                        currentMethod = "GET"
                        currentBody = null
                    }
                    currentUrl = nextUrl
                } else {
                    val respBody = resp.body
                    val charset = respBody?.contentType()?.charset(Charsets.UTF_8) ?: Charsets.UTF_8
                    val bytes = respBody?.let { readBodyCapped(it, maxBytes) } ?: ByteArray(0)
                    return FetchedResponse(resp.code, bytes, charset)
                }
            }
        }
        throw IOException("Too many redirects (>$MAX_REDIRECTS)")
    }

    private fun readBodyCapped(body: ResponseBody, maxBytes: Long): ByteArray {
        val contentLength = body.contentLength()
        if (contentLength > maxBytes) {
            throw IOException("Response too large ($contentLength bytes > $maxBytes limit)")
        }
        val source = body.source()
        val buffer = Buffer()
        var total = 0L
        while (true) {
            val read = source.read(buffer, 8192L)
            if (read == -1L) break
            total += read
            if (total > maxBytes) {
                throw IOException("Response body exceeded $maxBytes byte limit")
            }
        }
        return buffer.readByteArray()
    }
}
