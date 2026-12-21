/*
 * Copyright (C) 2026 Shivanshu (code4nigel) <https://github.com/code4nigel/ChordPlay>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.music.bitchord.data.diagnostics

import android.content.Context
import com.music.bitchord.BuildConfig
import com.music.bitchord.data.redactSensitive
import com.music.bitchord.data.settings.AppSettings
import io.sentry.Breadcrumb
import io.sentry.Sentry
import io.sentry.SentryEvent
import io.sentry.SentryLevel
import io.sentry.android.core.SentryAndroid
import io.sentry.protocol.Message
import io.sentry.protocol.SentryId

/**
 * Redacted in-memory breadcrumb captured for opt-in crash diagnostics and
 * 1-tap manual diagnostic reports.
 */
data class DiagnosticBreadcrumb(
    val timestampMs: Long,
    val level: Char,
    val category: String,
    val message: String,
)

/**
 * Outcome of a user-initiated "Send Diagnostic Report" action.
 */
sealed class ManualReportResult {
    data class Sent(val shortId: String, val fullId: String) : ManualReportResult()
    data object Unavailable : ManualReportResult()
    data class Failed(val reason: String) : ManualReportResult()
}

/**
 * Strictly opt-in Sentry diagnostics manager (default OFF).
 *
 * - Never initializes Sentry when disabled or when [BuildConfig.SENTRY_DSN] is blank.
 * - Calls [Sentry.close] immediately when toggled OFF.
 * - Redacts tokens, credentials, cookies, URL secrets, and email addresses before any
 *   breadcrumb or event enters the ring buffer or leaves the device.
 * - Attaches an anonymous active settings snapshot (Liquid Glass, blur, OLED, canvas,
 *   DSP/audio effects, and app version) with zero song titles, accounts, or PII.
 */
object CrashDiagnostics {

    const val MAX_BREADCRUMBS = 100
    private const val FLUSH_TIMEOUT_MS = 5_000L

    private val EMAIL_REGEX = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")

    private val lock = Any()
    private val breadcrumbBuffer = ArrayDeque<DiagnosticBreadcrumb>(MAX_BREADCRUMBS)

    @Volatile
    private var initialized: Boolean = false

    /** Returns true only when the user opted in AND a non-blank DSN is configured. */
    fun shouldInitialize(enabled: Boolean, dsn: String): Boolean =
        enabled && dsn.isNotBlank()

    /** Redacts tokens, auth headers, cookies, signed query params, and email addresses. */
    fun redactForDiagnostics(text: String): String {
        if (text.isEmpty()) return text
        val base = redactSensitive(text)
        return EMAIL_REGEX.replace(base, "<redacted-email>")
    }

    /** Formats a raw Sentry event UUID into a short human-friendly copyable Report ID. */
    fun formatShortReportId(rawId: String): String {
        val cleaned = rawId.trim().replace("-", "").uppercase()
        return if (cleaned.isEmpty()) "UNKNOWN" else cleaned.take(8)
    }

    /**
     * Records a redacted breadcrumb into the bounded ring buffer (last [MAX_BREADCRUMBS])
     * and forwards it to Sentry only when Sentry is currently initialized.
     */
    fun recordBreadcrumb(category: String, level: Char, message: String) {
        val safeCategory = category.trim().ifEmpty { "app" }.take(64)
        val safeMessage = redactForDiagnostics(message).take(500)
        val entry = DiagnosticBreadcrumb(
            timestampMs = System.currentTimeMillis(),
            level = level,
            category = safeCategory,
            message = safeMessage,
        )
        synchronized(lock) {
            if (breadcrumbBuffer.size >= MAX_BREADCRUMBS) {
                breadcrumbBuffer.removeFirst()
            }
            breadcrumbBuffer.addLast(entry)
        }
        if (initialized) {
            runCatching {
                Sentry.addBreadcrumb(entry.toSentryBreadcrumb())
            }
        }
    }

    /** Snapshot of the currently buffered redacted breadcrumbs. */
    fun recentBreadcrumbs(): List<DiagnosticBreadcrumb> = synchronized(lock) {
        breadcrumbBuffer.toList()
    }

    /** Clears the in-memory ring buffer (unit tests only). */
    internal fun clearBreadcrumbsForTest() {
        synchronized(lock) {
            breadcrumbBuffer.clear()
        }
    }

    /**
     * Builds an anonymous snapshot of active visual, canvas, DSP, and build settings.
     * Deliberately excludes user names, account IDs, cookies, tokens, and song titles.
     */
    fun buildSettingsSnapshot(): Map<String, String> {
        val fx = AppSettings.audioFx()
        val disabledProviders = AppSettings.disabledCanvasProviders.value
        val activeProviders = AppSettings.canvasProviderOrder.value
            .filter { it !in disabledProviders }
            .joinToString(",") { it.name }
        return linkedMapOf(
            "liquid_glass" to AppSettings.liquidGlass.value.toString(),
            "liquid_glass_intensity" to "%.2f".format(java.util.Locale.US, AppSettings.liquidGlassIntensity.value),
            "reduce_dynamic_blur" to AppSettings.reduceDynamicBlur.value.toString(),
            "reduce_animation" to AppSettings.reduceAnimation.value.toString(),
            "amoled_dark_mode" to AppSettings.amoledDarkMode.value.toString(),
            "color_palette" to AppSettings.colorPalette.value.name,
            "canvas_enabled" to AppSettings.animatedCanvas.value.toString(),
            "canvas_over_cellular" to AppSettings.canvasOverCellular.value.toString(),
            "canvas_providers" to activeProviders.ifEmpty { "none" },
            "dsp_speed" to "%.2f".format(java.util.Locale.US, fx.speed),
            "dsp_pitch_shift" to fx.pitchShift.toString(),
            "dsp_reverb" to fx.reverb.toString(),
            "dsp_muffle" to fx.muffle.toString(),
            "dsp_circle" to fx.circle.toString(),
            "dsp_fx_chain" to AppSettings.playbackFxChain.value.toString(),
            "version_name" to BuildConfig.VERSION_NAME,
            "version_code" to BuildConfig.VERSION_CODE.toString(),
            "flavor" to BuildConfig.FLAVOR,
        )
    }

    /** Initializes Sentry at app launch only when opted in and DSN is non-blank. */
    fun initIfEnabled(
        context: Context,
        enabled: Boolean,
        dsn: String = BuildConfig.SENTRY_DSN,
    ) {
        if (!shouldInitialize(enabled, dsn)) {
            closeIfInitialized()
            return
        }
        initInternal(context.applicationContext, dsn)
    }

    /** Enables or disables Sentry at runtime in response to the user toggle. */
    fun setEnabled(
        context: Context,
        enabled: Boolean,
        dsn: String = BuildConfig.SENTRY_DSN,
    ) {
        if (shouldInitialize(enabled, dsn)) {
            initInternal(context.applicationContext, dsn)
        } else {
            closeIfInitialized()
        }
    }

    /**
     * 1-tap manual diagnostic report: uploads the redacted breadcrumb buffer and active
     * settings snapshot, returning a short copyable Report ID. Safely no-ops when the
     * build has no configured DSN.
     */
    fun sendManualReport(
        context: Context,
        dsn: String = BuildConfig.SENTRY_DSN,
    ): ManualReportResult {
        val cleanDsn = dsn.trim()
        if (cleanDsn.isEmpty()) return ManualReportResult.Unavailable

        val wasInitialized = initialized
        return try {
            if (!wasInitialized) {
                initInternal(context.applicationContext, cleanDsn)
            }
            if (!initialized) {
                return ManualReportResult.Failed("Diagnostics could not be initialized")
            }

            val event = SentryEvent().apply {
                level = SentryLevel.INFO
                message = Message().apply { message = "Manual diagnostic report" }
                user = null
                contexts["app_settings"] = buildSettingsSnapshot()
                setTag("report_type", "manual")
                setTag("auto_reporting_enabled", AppSettings.crashDiagnosticsEnabled.value.toString())
                breadcrumbs = recentBreadcrumbs().map { it.toSentryBreadcrumb() }
            }

            val sentryId: SentryId = Sentry.captureEvent(event)
            Sentry.flush(FLUSH_TIMEOUT_MS)

            val rawId = sentryId.toString()
            if (sentryId == SentryId.EMPTY_ID || rawId.isBlank()) {
                ManualReportResult.Failed("Report was not accepted")
            } else {
                ManualReportResult.Sent(
                    shortId = formatShortReportId(rawId),
                    fullId = rawId,
                )
            }
        } catch (t: Throwable) {
            ManualReportResult.Failed(redactForDiagnostics(t.message ?: t::class.java.simpleName))
        } finally {
            if (!wasInitialized && !AppSettings.crashDiagnosticsEnabled.value) {
                closeIfInitialized()
            }
        }
    }

    @Synchronized
    private fun initInternal(appContext: Context, dsn: String) {
        if (initialized) return
        val cleanDsn = dsn.trim()
        if (cleanDsn.isEmpty()) return
        runCatching {
            SentryAndroid.init(appContext) { options ->
                options.dsn = cleanDsn
                options.isAnrEnabled = true
                options.isEnableNdk = true
                options.isEnableFramesTracking = true
                options.isSendDefaultPii = false
                options.maxBreadcrumbs = MAX_BREADCRUMBS
                options.release = "${BuildConfig.APPLICATION_ID}@${BuildConfig.VERSION_NAME}+${BuildConfig.VERSION_CODE}"
                options.environment = BuildConfig.FLAVOR
                options.setBeforeSend { event, _ ->
                    sanitizeEvent(event)
                }
                options.setBeforeBreadcrumb { breadcrumb, _ ->
                    sanitizeBreadcrumb(breadcrumb)
                }
            }
            initialized = true
            recentBreadcrumbs().forEach { entry ->
                Sentry.addBreadcrumb(entry.toSentryBreadcrumb())
            }
        }
    }

    @Synchronized
    private fun closeIfInitialized() {
        if (!initialized) return
        initialized = false
        runCatching { Sentry.close() }
    }

    private fun sanitizeEvent(event: SentryEvent): SentryEvent {
        event.user = null
        event.message?.let { msg ->
            msg.message = msg.message?.let(::redactForDiagnostics)
            msg.formatted = msg.formatted?.let(::redactForDiagnostics)
        }
        event.exceptions?.forEach { ex ->
            ex.value = ex.value?.let(::redactForDiagnostics)
        }
        event.breadcrumbs?.forEach { sanitizeBreadcrumb(it) }
        event.contexts["app_settings"] = buildSettingsSnapshot()
        return event
    }

    private fun sanitizeBreadcrumb(breadcrumb: Breadcrumb): Breadcrumb {
        breadcrumb.message = breadcrumb.message?.let(::redactForDiagnostics)
        val snapshotData = breadcrumb.data.toMap()
        snapshotData.forEach { (key, value) ->
            if (value is String) {
                breadcrumb.setData(key, redactForDiagnostics(value))
            }
        }
        return breadcrumb
    }

    private fun DiagnosticBreadcrumb.toSentryBreadcrumb(): Breadcrumb = Breadcrumb().apply {
        category = this@toSentryBreadcrumb.category
        message = this@toSentryBreadcrumb.message
        level = when (this@toSentryBreadcrumb.level) {
            'E' -> SentryLevel.ERROR
            'W' -> SentryLevel.WARNING
            'I' -> SentryLevel.INFO
            else -> SentryLevel.DEBUG
        }
    }
}
