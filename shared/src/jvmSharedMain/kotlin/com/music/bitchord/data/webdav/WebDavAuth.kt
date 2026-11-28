package com.music.bitchord.data.webdav

import java.net.URI
import java.util.Locale

/**
 * In-memory credentials for [com.music.bitchord.data.Http]'s interceptor.
 *
 * Held outside SharedPreferences so the network layer never touches prefs:
 * [com.music.bitchord.data.settings.AppSettings] publishes here on init and
 * on every WebDAV edit.
 */
object WebDavAuth {

    private data class Origin(
        val scheme: String,
        val host: String,
        val effectivePort: Int,
    )

    @Volatile var host: String? = null
    @Volatile var authHeader: String? = null
    @Volatile private var configuredOrigin: Origin? = null

    /** [host] and [header] as WebDavConfig derives them from the saved server. */
    fun update(host: String?, header: String?) {
        val normalizedHost = host?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
        this.host = normalizedHost
        this.configuredOrigin = null
        authHeader = header
    }

    /** Binds [header] strictly to [url]'s full origin (scheme + host + effective port). */
    fun updateForUrl(url: String, header: String?) {
        val trimmed = url.trim().trimEnd('/')
        if (trimmed.isEmpty() || header.isNullOrBlank()) {
            host = null
            configuredOrigin = null
            authHeader = null
            return
        }
        val normalized = if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }
        val uri = runCatching { URI(normalized) }.getOrNull()
        val parsedScheme = uri?.scheme?.lowercase(Locale.ROOT)?.takeIf { it == "http" || it == "https" }
        val parsedHost = uri?.host?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
        if (parsedScheme == null || parsedHost == null) {
            host = null
            configuredOrigin = null
            authHeader = null
            return
        }
        val port = effectivePort(parsedScheme, uri.port)
        this.host = parsedHost
        this.configuredOrigin = Origin(parsedScheme, parsedHost, port)
        this.authHeader = header
    }

    fun shouldAuthorize(requestHost: String): Boolean {
        val expected = host ?: return false
        val header = authHeader ?: return false
        if (header.isBlank()) return false
        return requestHost.equals(expected, ignoreCase = true)
    }

    fun shouldAuthorize(requestScheme: String, requestHost: String, requestPort: Int): Boolean {
        val expected = host ?: return false
        val header = authHeader ?: return false
        if (header.isBlank()) return false
        val normalizedScheme = requestScheme.lowercase(Locale.ROOT)
        if (normalizedScheme != "http" && normalizedScheme != "https") return false
        if (!requestHost.equals(expected, ignoreCase = true)) return false
        val origin = configuredOrigin
            ?: return normalizedScheme == "https"
        return normalizedScheme == origin.scheme &&
            effectivePort(normalizedScheme, requestPort) == origin.effectivePort
    }

    private fun effectivePort(scheme: String, port: Int): Int =
        if (port > 0) port else if (scheme == "https") 443 else 80
}
