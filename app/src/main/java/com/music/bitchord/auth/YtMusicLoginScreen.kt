package com.music.bitchord.auth

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.music.bitchord.data.DebugLog as Log
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

private const val MUSIC_ORIGIN = "https://music.youtube.com"
private const val ACCOUNTS_ORIGIN = "https://accounts.google.com"
private const val GOOGLE_ORIGIN = "https://google.com"

private const val LOGIN_URL =
    "https://accounts.google.com/ServiceLogin" +
        "?ltmpl=music&service=youtube&passive=true" +
    "&continue=https%3A%2F%2Fmusic.youtube.com%2F"

private const val TAG = "BitChord"

private val GOOGLE_SESSION_COOKIE_NAMES = setOf(
    "SID",
    "__Secure-1PSID",
    "__Secure-3PSID",
    "HSID",
    "SSID",
)

private val ALLOWED_YT_LOGIN_HOSTS = listOf(
    "accounts.google.com",
    "google.com",
    "music.youtube.com",
    "youtube.com",
    "accounts.youtube.com",
    "gstatic.com",
)

private fun isAllowedYtLoginUrl(uri: Uri?): Boolean {
    if (uri == null || !uri.scheme.equals("https", ignoreCase = true)) return false
    val host = uri.host?.lowercase() ?: return false
    return ALLOWED_YT_LOGIN_HOSTS.any { host == it || host.endsWith(".$it") }
}

private fun isMusicOrigin(url: String?): Boolean {
    val uri = url?.let { runCatching { Uri.parse(it) }.getOrNull() } ?: return false
    return uri.scheme.equals("https", ignoreCase = true) &&
        uri.host?.lowercase() == "music.youtube.com"
}

/**
 * Whether [cookieHeader] contains at least one authenticated Google session cookie
 * with a non-empty value. Used to detect post-login interstitials (such as selfie
 * or verification cancellation screens) where Google left auth cookies in the jar
 * without redirecting back to YouTube Music.
 */
internal fun hasGoogleSessionCookies(cookieHeader: String?): Boolean {
    if (cookieHeader.isNullOrBlank()) return false
    return cookieHeader.split(';').any { entry ->
        val name = entry.substringBefore('=').trim()
        val value = entry.substringAfter('=', "").trim()
        name in GOOGLE_SESSION_COOKIE_NAMES && value.isNotEmpty()
    }
}

private fun nextMusicNavigationUrl(): String {
    val musicCookies = runCatching { CookieManager.getInstance().getCookie(MUSIC_ORIGIN) }.getOrNull().orEmpty()
    return if (AuthStore.hasApiSid(musicCookies)) "$MUSIC_ORIGIN/" else LOGIN_URL
}

/**
 * In-app Google sign-in for YouTube Music, and the way to change which channel
 * it listens as.
 *
 * [WebSessionMode.SIGN_IN] loads the standard Google web login with
 * `continue=music.youtube.com`. The user authenticates directly against
 * accounts.google.com (2FA, passkeys etc. all work — it's the real page). When
 * Google redirects back to music.youtube.com the listener confirms the profile
 * shown by the live page. This deliberately leaves a multiple-channel account
 * enough time to choose its Personal or Brand identity before anything is
 * saved. The browser's local Google cookies are cleared on the way in without
 * visiting Google's logout endpoint, so adding an account cannot invalidate a
 * previously saved session.
 *
 * [WebSessionMode.SWITCH_CHANNEL] keeps those cookies and opens YouTube Music
 * itself, so the listener can use the avatar menu's own Accounts list — the one
 * screen that authoritatively knows which channels exist and which is which.
 * Nothing is taken automatically there: the session is read when they say so,
 * by raising [captureRequest].
 *
 * Either way what is read is the page's own `ytcfg`, not a guess made later
 * from a server-side fetch. The credential itself never passes through app code.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YtMusicLoginScreen(
    mode: WebSessionMode,
    /** Cookie snapshot to install before opening an existing account's channel picker. */
    initialCookie: String? = null,
    onCaptured: (CapturedSession) -> Unit,
    modifier: Modifier = Modifier,
    /**
     * Raise to take the session from the page as it stands. Ignored at its
     * initial value, so arriving on the screen doesn't capture anything.
     */
    captureRequest: Int = 0,
    /**
     * Raise to navigate to YouTube Music using any Google session already
     * present in the WebView cookie jar (for example after dismissing a
     * post-login Google verification screen).
     */
    continueRequest: Int = 0,
    /** Told when a capture was asked for and there was no session to take. */
    onCaptureUnavailable: () -> Unit = {},
    /** True once a signed-in YouTube Music page is available for confirmation. */
    onPageReady: (Boolean) -> Unit = {},
    /** True while still on a Google page after authenticated session cookies exist. */
    onSessionCookiesDetected: (Boolean) -> Unit = {},
    /** Normalized WebView load progress in `[0f, 1f]`. */
    onLoadingProgress: (Float) -> Unit = {},
) {
    var webView by remember { mutableStateOf<WebView?>(null) }
    var autoNavigatedToMusic by remember(mode) { mutableStateOf(false) }
    val currentOnCaptured by rememberUpdatedState(onCaptured)
    val currentOnUnavailable by rememberUpdatedState(onCaptureUnavailable)
    val currentOnPageReady by rememberUpdatedState(onPageReady)
    val currentOnSessionCookiesDetected by rememberUpdatedState(onSessionCookiesDetected)
    val currentOnLoadingProgress by rememberUpdatedState(onLoadingProgress)

    LaunchedEffect(captureRequest) {
        if (captureRequest == 0) return@LaunchedEffect
        val view = webView
        if (view == null) currentOnUnavailable()
        else captureFrom(view, currentOnCaptured, currentOnUnavailable)
    }

    LaunchedEffect(continueRequest) {
        if (continueRequest == 0) return@LaunchedEffect
        val view = webView ?: return@LaunchedEffect
        runCatching { CookieManager.getInstance().flush() }
        view.loadUrl(nextMusicNavigationUrl())
    }

    fun syncPageState(view: WebView?, url: String?) {
        if (isMusicOrigin(url)) {
            currentOnSessionCookiesDetected(false)
            currentOnPageReady(true)
            return
        }
        currentOnPageReady(false)
        if (mode != WebSessionMode.SIGN_IN) {
            currentOnSessionCookiesDetected(false)
            return
        }
        val manager = runCatching { CookieManager.getInstance() }.getOrNull() ?: return
        val musicCookies = manager.getCookie(MUSIC_ORIGIN).orEmpty()
        if (AuthStore.hasApiSid(musicCookies)) {
            if (!autoNavigatedToMusic && view != null) {
                autoNavigatedToMusic = true
                manager.flush()
                view.loadUrl("$MUSIC_ORIGIN/")
                return
            }
            currentOnSessionCookiesDetected(true)
            return
        }
        val accountCookies = manager.getCookie(ACCOUNTS_ORIGIN)
            ?: manager.getCookie(GOOGLE_ORIGIN)
        currentOnSessionCookiesDetected(hasGoogleSessionCookies(accountCookies))
    }

    AndroidView(
        modifier = modifier.fillMaxSize(),
        factory = { context ->
            // Clearing the local jar is enough to show a fresh Google login.
            // Never visit accounts.google.com/Logout here: that invalidates a
            // previously saved account on Google's server, so adding account B
            // silently breaks account A.
            if (mode == WebSessionMode.SIGN_IN) BrowserSession.clearGoogleCookies()
            else initialCookie?.let(BrowserSession::installGoogleCookies)
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                @Suppress("DEPRECATION")
                settings.allowFileAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                settings.allowUniversalAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                settings.setGeolocationEnabled(false)

                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        currentOnLoadingProgress((newProgress / 100f).coerceIn(0f, 1f))
                    }

                    override fun onCloseWindow(window: WebView?) {
                        if (!isMusicOrigin(url)) {
                            loadUrl(nextMusicNavigationUrl())
                        }
                    }
                }

                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView,
                        request: WebResourceRequest,
                    ): Boolean {
                        if (!isAllowedYtLoginUrl(request.url)) {
                            Log.w(TAG, "Blocked non-allowlisted YT Music login navigation")
                            return true
                        }
                        return false
                    }

                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                        currentOnLoadingProgress(0.05f)
                        if (isMusicOrigin(url)) {
                            currentOnSessionCookiesDetected(false)
                        }
                    }

                    override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                        syncPageState(view, url)
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        // Reaching the Music origin only enables confirmation.
                        // A multi-channel login can still be waiting for the
                        // listener to choose an identity on this very page.
                        // Capturing automatically here is the race that used to
                        // create a fake "Personal" profile and close too soon.
                        currentOnLoadingProgress(1f)
                        syncPageState(view, url)
                    }
                }

                webView = this
                loadUrl(if (mode == WebSessionMode.SIGN_IN) LOGIN_URL else "$MUSIC_ORIGIN/")
            }
        },
    )
}

/**
 * Takes the session from [view], if it is holding one.
 *
 * @return whether there was one to take. False means the cookie jar has no
 *   signing secret in it yet — the page is mid-login, or is not a YouTube page
 *   at all — and the caller should leave the screen open rather than saving
 *   something that cannot sign a request. See [AuthStore.hasApiSid].
 */
private fun captureFrom(
    view: WebView,
    onCaptured: (CapturedSession) -> Unit,
    onUnavailable: () -> Unit,
) {
    val cookies = CookieManager.getInstance().getCookie(MUSIC_ORIGIN)
    if (cookies == null || !AuthStore.hasApiSid(cookies)) {
        onUnavailable()
        return
    }
    // Flushed here rather than left to the WebView's own schedule: the screen
    // is usually closing in the next frame, and a cookie jar written after
    // that is a jar the next sign-in reads instead of this one.
    CookieManager.getInstance().flush()

    view.evaluateJavascript(YTCFG_PROBE) { raw ->
        val config = raw.parseConfig()
        val loggedIn = config?.get("loggedIn").let {
            it is JsonPrimitive && it.content == "true"
        }
        if (config == null || !loggedIn) {
            Log.w(TAG, "confirmation requested before the page exposed a signed-in identity")
            onUnavailable()
            return@evaluateJavascript
        }
        val pageId = config.string("pageId")
        onCaptured(
            CapturedSession(
                cookie = cookies,
                // A delegated identity is the most specific answer the live
                // page can give. Otherwise normalise its DATASYNC_ID.
                dataSyncId = pageId ?: normalizeDataSyncId(config.string("dataSyncId")),
                pageId = pageId,
                authUser = config.string("authUser"),
                visitorData = config.string("visitorData"),
                clientVersion = config.string("clientVersion"),
                loggedIn = true,
            ),
        )
    }
}

/**
 * The identity of the page as the page itself has it.
 *
 * Returns an object rather than a string so the WebView serialises it — a
 * probe that stringified its own result would come back double-encoded. A page
 * without `ytcfg` (an error page, a redirect that hasn't landed) returns null,
 * which is a fine answer and not an error.
 */
private const val YTCFG_PROBE = """
(function () {
  try {
    if (!window.ytcfg || !window.ytcfg.get) return null;
    var get = function (key) {
      var value = window.ytcfg.get(key);
      return (value === undefined || value === null || value === '') ? null : String(value);
    };
    return {
      loggedIn: String(!!window.ytcfg.get('LOGGED_IN')),
      pageId: get('DELEGATED_SESSION_ID'),
      dataSyncId: get('DATASYNC_ID'),
      authUser: get('SESSION_INDEX'),
      visitorData: get('VISITOR_DATA'),
      clientVersion: get('INNERTUBE_CLIENT_VERSION')
    };
  } catch (e) {
    return null;
  }
})()
"""

private val json = Json { ignoreUnknownKeys = true }

/** The probe's result, or null for anything that isn't the object it promises. */
private fun String?.parseConfig(): JsonObject? =
    this?.let { runCatching { json.parseToJsonElement(it).jsonObject }.getOrNull() }

private fun JsonObject.string(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
