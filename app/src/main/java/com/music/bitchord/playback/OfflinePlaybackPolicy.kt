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

/**
 * Pure playback-guard and smart-skip policy for Offline Mode.
 *
 * Kept free of Android framework and ExoPlayer dependencies so queue-recovery
 * decisions can be exercised directly on the JVM.
 */
internal object OfflinePlaybackPolicy {

    /** How playback reached the track currently under evaluation. */
    enum class TransitionTrigger {
        /** Explicit listener selection, queue tap, skip, or initial play. */
        ManualTap,

        /** Automatic queue progression when the previous track ended or repeated. */
        AutoAdvance,
    }

    /** Policy verdict for a track evaluated under Offline Mode. */
    sealed interface Decision {
        /** Offline Mode is off or the target track is playable from disk. */
        data object PlayAllowed : Decision

        /** Listener manually targeted an unplayable online track; pause immediately. */
        data object StopManualTap : Decision

        /** Auto-advance skipped [skippedCount] online tracks directly to [targetIndex]. */
        data class JumpToNext(val targetIndex: Int, val skippedCount: Int) : Decision

        /** Auto-advance found no offline-playable tracks remaining ahead; pause cleanly. */
        data object StopQueueExhausted : Decision
    }

    fun triggerForTransitionReason(isAutoTransition: Boolean): TransitionTrigger =
        if (isAutoTransition) TransitionTrigger.AutoAdvance else TransitionTrigger.ManualTap

    fun isTrackOfflinePlayable(
        isLive: Boolean,
        hasLocalSource: Boolean,
        hasDownloadedCopy: Boolean,
        hasCompleteCache: Boolean,
    ): Boolean = !isLive && (hasLocalSource || hasDownloadedCopy || hasCompleteCache)

    /**
     * Checks whether any identifier or URI attached to a track resolves to a
     * local on-device source (`content://` or an existing `file://` / filesystem path).
     */
    fun hasPlayableLocalSource(
        mediaId: String?,
        uriString: String?,
        requestUriString: String?,
        localUriExtra: String?,
        localPathExtra: String?,
        fileExists: (String) -> Boolean,
    ): Boolean {
        if (!localPathExtra.isNullOrBlank() && fileExists(localPathExtra)) return true
        return isPlayableLocalUri(mediaId, fileExists) ||
            isPlayableLocalUri(uriString, fileExists) ||
            isPlayableLocalUri(requestUriString, fileExists) ||
            isPlayableLocalUri(localUriExtra, fileExists)
    }

    private fun isPlayableLocalUri(raw: String?, fileExists: (String) -> Boolean): Boolean {
        val value = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        if (value.startsWith("content://", ignoreCase = true)) return true
        if (value.startsWith("file://", ignoreCase = true)) {
            val path = runCatching { URI.create(value).path }.getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: value.removePrefix("file://").substringBefore('?').substringBefore('#')
            return path.isNotBlank() && fileExists(path)
        }
        if (value.startsWith("/")) {
            return fileExists(value)
        }
        return false
    }

    /**
     * Resolves what playback should do for [currentIndex] in a queue of [queueSize].
     *
     * - When [offlineModeEnabled] is false or [isPlayableAt]\([currentIndex]\) is true,
     *   returns [Decision.PlayAllowed].
     * - On [TransitionTrigger.ManualTap], returns [Decision.StopManualTap] without advancing.
     * - On [TransitionTrigger.AutoAdvance], scans forward once for the next playable track and
     *   returns [Decision.JumpToNext] with the exact count of skipped online tracks, or
     *   [Decision.StopQueueExhausted] if none remain ahead (wrapping when [repeatAll] is true).
     */
    fun resolve(
        offlineModeEnabled: Boolean,
        currentIndex: Int,
        queueSize: Int,
        trigger: TransitionTrigger,
        isPlayableAt: (Int) -> Boolean,
        repeatAll: Boolean = false,
    ): Decision {
        if (!offlineModeEnabled) return Decision.PlayAllowed
        if (queueSize <= 0 || currentIndex !in 0 until queueSize) {
            return when (trigger) {
                TransitionTrigger.ManualTap -> Decision.StopManualTap
                TransitionTrigger.AutoAdvance -> Decision.StopQueueExhausted
            }
        }
        if (isPlayableAt(currentIndex)) {
            return Decision.PlayAllowed
        }
        if (trigger == TransitionTrigger.ManualTap) {
            return Decision.StopManualTap
        }
        var skipped = 1
        for (index in (currentIndex + 1) until queueSize) {
            if (isPlayableAt(index)) {
                return Decision.JumpToNext(targetIndex = index, skippedCount = skipped)
            }
            skipped++
        }
        if (repeatAll) {
            for (index in 0 until currentIndex) {
                if (isPlayableAt(index)) {
                    return Decision.JumpToNext(targetIndex = index, skippedCount = skipped)
                }
                skipped++
            }
        }
        return Decision.StopQueueExhausted
    }

    /**
     * Returns the ascending queue indices strictly ahead of [currentIndex] that
     * belong to AutoPlay and are not offline-playable, so Offline Mode can
     * prune unplayable online recommendations immediately.
     */
    fun unplayedOnlineAutoplayIndices(
        currentIndex: Int,
        itemCount: Int,
        isAutoplayAt: (Int) -> Boolean,
        isOfflinePlayableAt: (Int) -> Boolean,
    ): List<Int> {
        if (itemCount <= 0 || currentIndex !in 0 until itemCount) return emptyList()
        val indices = mutableListOf<Int>()
        for (index in (currentIndex + 1) until itemCount) {
            if (isAutoplayAt(index) && !isOfflinePlayableAt(index)) {
                indices += index
            }
        }
        return indices
    }
}
