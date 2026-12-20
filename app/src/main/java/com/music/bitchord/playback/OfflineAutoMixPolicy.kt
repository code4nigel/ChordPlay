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
package com.music.bitchord.playback

import java.net.URI
import java.util.Locale

/**
 * Pure Kotlin policy rules for offline/local AutoMix container eligibility,
 * manifest exclusion, direct file-path preference, and standby transition
 * error/hold recovery.
 *
 * Kept free of Android framework and ExoPlayer dependencies so all rules run
 * directly on the JVM unit-test runner.
 */
internal object OfflineAutoMixPolicy {

    private val MANIFEST_EXTENSIONS = setOf("m3u8", "mpd")

    private val MANIFEST_MIME_TYPES = setOf(
        "application/vnd.apple.mpegurl",
        "application/x-mpegurl",
        "audio/mpegurl",
        "audio/x-mpegurl",
        "application/dash+xml",
    )

    private val ELIGIBLE_LOCAL_CONTAINER_EXTENSIONS = setOf(
        "flac", "m4a", "m4b", "m4p", "mp4", "mp3", "ogg", "oga", "opus",
        "wav", "aac", "webm", "alac", "amr", "awb", "wma", "aif", "aiff",
        "3ga", "3gp", "3gpp", "ac3", "dts", "dsf", "dff", "mka", "wv", "ape",
    )

    /**
     * Containers whose header/index/cues layout relies on backward seeks that
     * `ContentDataSource` (`content://`) can stall on during cued AutoMix seeks
     * or near-end read-ahead.
     */
    private val DIRECT_FILE_CONTAINER_EXTENSIONS = setOf(
        "m4a", "m4b", "m4p", "mp4", "aac", "3ga", "3gp", "3gpp",
        "alac", "amr", "awb", "wma", "aif", "aiff", "ac3", "dts",
        "dsf", "dff", "opus", "ogg", "oga", "webm", "mka",
    )

    const val NEAR_END_READ_AHEAD_WINDOW_MS = 10_000L

    data class AutoMixTrackDescriptor(
        val isLive: Boolean = false,
        val isVideoOrigin: Boolean = false,
        val isSpokenWord: Boolean = false,
        val isManifest: Boolean = false,
        val isOfflinePlayable: Boolean = false,
    )

    enum class AutoMixEligibilityReason {
        ELIGIBLE,
        MANIFEST_PACKAGE,
        CURRENT_EXCLUDED,
        NEXT_EXCLUDED,
        NEXT_UNPLAYABLE_OFFLINE,
    }

    enum class StandbyState {
        BUFFERING,
        READY,
        IDLE,
        ENDED,
    }

    enum class ArmingAction {
        WAIT,
        START_FADE,
        ABORT,
    }

    enum class EndOfItemHoldAction {
        IGNORE,
        COMPLETE_HANDOFF,
        RELEASE_HOLD_AND_ADVANCE,
    }

    /**
     * Extracts the lowercase path extension from [raw] after stripping query/fragment,
     * or null when the final path segment has no extension.
     */
    fun extensionOfUriOrPath(raw: String?): String? {
        val value = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val path = runCatching {
            val parsed = URI.create(value)
            parsed.path?.takeIf { it.isNotEmpty() }
        }.getOrNull() ?: value.substringBefore('?').substringBefore('#')
        val lastSegment = path.substringAfterLast('/')
        val dot = lastSegment.lastIndexOf('.')
        if (dot < 0 || dot == lastSegment.lastIndex) return null
        return lastSegment.substring(dot + 1).lowercase(Locale.ROOT).takeIf { it.isNotBlank() }
    }

    fun isManifestMimeType(mimeType: String?): Boolean {
        val normalized = mimeType?.trim()?.lowercase(Locale.ROOT)?.substringBefore(';')?.trim()
            ?.takeIf { it.isNotEmpty() } ?: return false
        return normalized in MANIFEST_MIME_TYPES
    }

    fun isManifestUriOrPath(raw: String?): Boolean {
        val value = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        val ext = extensionOfUriOrPath(value)
        if (ext in MANIFEST_EXTENSIONS) return true
        val normalized = value.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
        // OfflineHls/OfflineDash directory paths without a known audio container extension
        // (e.g. .../offline-hls/<hash>/) are treated as manifest packages rather than audio files.
        return normalized.contains("/offline-hls/") && ext !in ELIGIBLE_LOCAL_CONTAINER_EXTENSIONS
    }

    fun isManifestMedia(mimeType: String? = null, vararg urisOrPaths: String?): Boolean =
        isManifestMimeType(mimeType) || urisOrPaths.any(::isManifestUriOrPath)

    /**
     * True when [uriOrPath] identifies a local on-device seekable audio container
     * (`file://`, `content://`, or absolute path) and NOT an HLS/DASH manifest or
     * non-audio sidecar file.
     */
    fun isEligibleLocalContainerUri(uriOrPath: String?, mimeType: String? = null): Boolean {
        val value = uriOrPath?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        if (isManifestMedia(mimeType, value)) return false
        val lower = value.lowercase(Locale.ROOT)
        val isContent = lower.startsWith("content://")
        val isFile = lower.startsWith("file://")
        val isAbsPath = value.startsWith("/")
        if (!isContent && !isFile && !isAbsPath) return false
        val ext = extensionOfUriOrPath(value)
        if (isContent && ext == null) return true
        return ext != null && ext in ELIGIBLE_LOCAL_CONTAINER_EXTENSIONS
    }

    /**
     * True when a MediaStore `content://` download should switch to a direct `file://`
     * URI backed by [localPath] because its container relies on backward seeks and
     * [isReadableFile] confirms direct filesystem read access.
     */
    fun shouldPreferDirectFileUri(
        uriString: String?,
        localPath: String?,
        isReadableFile: (String) -> Boolean,
    ): Boolean {
        if (uriString.isNullOrBlank() || !uriString.startsWith("content://", ignoreCase = true)) return false
        if (localPath.isNullOrBlank()) return false
        if (isManifestUriOrPath(localPath)) return false
        val ext = extensionOfUriOrPath(localPath) ?: return false
        if (ext !in DIRECT_FILE_CONTAINER_EXTENSIONS) return false
        return isReadableFile(localPath)
    }

    /**
     * Crossfade arming gate used by [CrossfadeController] to reject offline manifest
     * packages, live broadcasts, and unplayable online-only next tracks while offline.
     */
    fun isPairEligibleForCrossfade(
        isOffline: Boolean,
        currentIsManifest: Boolean,
        nextIsManifest: Boolean,
        currentIsLive: Boolean,
        nextIsLive: Boolean,
        nextIsOfflinePlayable: Boolean,
    ): Boolean {
        if (currentIsManifest || nextIsManifest) return false
        if (currentIsLive || nextIsLive) return false
        if (isOffline && !nextIsOfflinePlayable) return false
        return true
    }

    /**
     * Full AutoMix pair eligibility evaluation including spoken-word and video-origin exclusions.
     */
    fun evaluatePairEligibility(
        isOffline: Boolean,
        current: AutoMixTrackDescriptor,
        next: AutoMixTrackDescriptor,
    ): AutoMixEligibilityReason {
        if (current.isManifest || next.isManifest) return AutoMixEligibilityReason.MANIFEST_PACKAGE
        if (current.isLive || current.isVideoOrigin || current.isSpokenWord) {
            return AutoMixEligibilityReason.CURRENT_EXCLUDED
        }
        if (next.isLive || next.isVideoOrigin || next.isSpokenWord) {
            return AutoMixEligibilityReason.NEXT_EXCLUDED
        }
        if (isOffline && !next.isOfflinePlayable) {
            return AutoMixEligibilityReason.NEXT_UNPLAYABLE_OFFLINE
        }
        return AutoMixEligibilityReason.ELIGIBLE
    }

    fun isPairEligible(
        isOffline: Boolean,
        current: AutoMixTrackDescriptor,
        next: AutoMixTrackDescriptor,
    ): Boolean = evaluatePairEligibility(isOffline, current, next) == AutoMixEligibilityReason.ELIGIBLE

    /**
     * Decides whether an arming transition should wait, start fading, or abort immediately
     * (e.g. when the standby player enters an error or drops back to IDLE).
     */
    fun resolveArmingAction(
        stillWorthFading: Boolean,
        outgoingPlayWhenReady: Boolean,
        outgoingHasError: Boolean,
        outgoingState: StandbyState,
        standbyHasError: Boolean,
        standbyState: StandbyState,
        armExpired: Boolean,
        atFadePoint: Boolean,
    ): ArmingAction {
        if (!stillWorthFading || !outgoingPlayWhenReady) return ArmingAction.ABORT
        if (outgoingHasError || outgoingState == StandbyState.IDLE || outgoingState == StandbyState.ENDED) {
            return ArmingAction.ABORT
        }
        if (standbyHasError || standbyState == StandbyState.IDLE || standbyState == StandbyState.ENDED) {
            return ArmingAction.ABORT
        }
        val ready = standbyState == StandbyState.READY
        if (armExpired && !ready) return ArmingAction.ABORT
        return if (atFadePoint && ready) ArmingAction.START_FADE else ArmingAction.WAIT
    }

    fun shouldBailFadeBeforeHandoff(
        handedOff: Boolean,
        standbyHasError: Boolean,
        standbyState: StandbyState,
    ): Boolean = !handedOff &&
        (standbyHasError || standbyState == StandbyState.IDLE || standbyState == StandbyState.ENDED)

    /**
     * Resolves an outgoing `END_OF_MEDIA_ITEM` pause caused by `holdAtEnd` so playback
     * either hands off immediately to a healthy running fade or releases the hold and
     * advances cleanly without hanging at the end of a song.
     */
    fun resolveEndOfItemHoldAction(
        isSessionPlayer: Boolean,
        wasHeldAtEnd: Boolean,
        inActiveFade: Boolean,
        alreadyHandedOff: Boolean,
        standbyHealthy: Boolean,
    ): EndOfItemHoldAction {
        if (!isSessionPlayer || !wasHeldAtEnd) return EndOfItemHoldAction.IGNORE
        if (inActiveFade && !alreadyHandedOff && standbyHealthy) {
            return EndOfItemHoldAction.COMPLETE_HANDOFF
        }
        return EndOfItemHoldAction.RELEASE_HOLD_AND_ADVANCE
    }

    /**
     * Suppresses repeated AutoMix arming on the exact same track pair after a standby
     * failure or arming abort until the current track or queue changes.
     */
    fun shouldSuppressFailedPair(
        failedPairKey: String?,
        candidatePairKey: String,
    ): Boolean = !failedPairKey.isNullOrBlank() && failedPairKey == candidatePairKey

    /**
     * True when an already-audible track fails near its end while a next queued item exists,
     * which indicates a near-end read-ahead failure rather than a mid-song playback failure.
     */
    fun isNearEndReadAheadError(
        durationMs: Long,
        positionMs: Long,
        hasNextItem: Boolean,
        wasAudible: Boolean,
        windowMs: Long = NEAR_END_READ_AHEAD_WINDOW_MS,
    ): Boolean {
        if (!wasAudible || !hasNextItem || durationMs <= 0L) return false
        val clampedPos = positionMs.coerceAtLeast(0L)
        return durationMs - clampedPos <= windowMs
    }
}
