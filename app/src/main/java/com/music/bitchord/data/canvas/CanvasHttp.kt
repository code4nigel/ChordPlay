package com.music.bitchord.data.canvas

import com.music.bitchord.data.Http
import okhttp3.Request
import okhttp3.RequestBody

/** Result of a Canvas HTTP call carrying status, optional body, and optional Retry-After delay. */
internal data class CanvasHttpResponse(
    val code: Int,
    val body: String?,
    val retryAfterMs: Long? = null,
)

/**
 * Parses an HTTP `Retry-After` header (integer seconds) into milliseconds,
 * clamped to `[2_000L, 120_000L]`.
 */
internal fun parseRetryAfterMs(headerValue: String?): Long? {
    val seconds = headerValue?.trim()?.toLongOrNull() ?: return null
    if (seconds <= 0L) return null
    return (seconds * 1_000L).coerceIn(2_000L, 120_000L)
}

/**
 * A plain GET returning the body, or null for anything that isn't a 2xx or
 * that throws. Canvas is decoration: no provider failure is allowed to reach
 * the caller, and none of these hosts are ours to depend on.
 *
 * Shares [Http.client] with the rest of the app so these lookups reuse its
 * connection pool rather than standing up a second HTTP stack.
 */
internal fun canvasGet(url: String, headers: Map<String, String> = emptyMap()): String? =
    canvasGetResponse(url, headers).body

/**
 * Same as [canvasGet], but keeps the status code even on failure — for the
 * few callers where "it wasn't a 2xx" needs to say *which* code, rather than
 * collapsing every kind of failure into the same null.
 */
internal fun canvasGetWithStatus(url: String, headers: Map<String, String> = emptyMap()): Pair<Int, String?> {
    val res = canvasGetResponse(url, headers)
    return res.code to res.body
}

internal fun canvasGetResponse(url: String, headers: Map<String, String> = emptyMap()): CanvasHttpResponse {
    val request = Request.Builder().url(url).apply {
        headers.forEach { (name, value) -> header(name, value) }
    }.build()
    return runCatching {
        Http.client.newCall(request).execute().use { response ->
            CanvasHttpResponse(
                code = response.code,
                body = if (response.isSuccessful) response.body?.string() else null,
                retryAfterMs = parseRetryAfterMs(response.header("Retry-After")),
            )
        }
    }.getOrDefault(CanvasHttpResponse(-1, null, null))
}

internal fun canvasPostResponse(
    url: String,
    body: RequestBody,
    headers: Map<String, String> = emptyMap(),
): CanvasHttpResponse {
    val request = Request.Builder().url(url).post(body).apply {
        headers.forEach { (name, value) -> header(name, value) }
    }.build()
    return runCatching {
        Http.client.newCall(request).execute().use { response ->
            CanvasHttpResponse(
                code = response.code,
                body = if (response.isSuccessful) response.body?.string() else null,
                retryAfterMs = parseRetryAfterMs(response.header("Retry-After")),
            )
        }
    }.getOrDefault(CanvasHttpResponse(-1, null, null))
}

/** The browser UA these catalog endpoints expect; they 403 an unknown one. */
internal const val CANVAS_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
        "Chrome/122.0.0.0 Safari/537.36"
