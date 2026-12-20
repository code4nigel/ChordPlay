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

import com.music.bitchord.playback.OfflinePlaybackPolicy.Decision
import com.music.bitchord.playback.OfflinePlaybackPolicy.TransitionTrigger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflinePlaybackPolicyTest {

    @Test
    fun offlineModeDisabled_alwaysAllowsPlayback() {
        val decision = OfflinePlaybackPolicy.resolve(
            offlineModeEnabled = false,
            currentIndex = 0,
            queueSize = 3,
            trigger = TransitionTrigger.ManualTap,
            isPlayableAt = { false },
        )

        assertEquals(Decision.PlayAllowed, decision)
    }

    @Test
    fun currentTrackOfflinePlayable_allowsPlaybackForBothManualAndAuto() {
        val manual = OfflinePlaybackPolicy.resolve(
            offlineModeEnabled = true,
            currentIndex = 1,
            queueSize = 3,
            trigger = TransitionTrigger.ManualTap,
            isPlayableAt = { it == 1 },
        )
        val auto = OfflinePlaybackPolicy.resolve(
            offlineModeEnabled = true,
            currentIndex = 1,
            queueSize = 3,
            trigger = TransitionTrigger.AutoAdvance,
            isPlayableAt = { it == 1 },
        )

        assertEquals(Decision.PlayAllowed, manual)
        assertEquals(Decision.PlayAllowed, auto)
    }

    @Test
    fun manualTapOnUnplayableTrack_stopsImmediatelyEvenWhenPlayableTracksFollow() {
        val decision = OfflinePlaybackPolicy.resolve(
            offlineModeEnabled = true,
            currentIndex = 0,
            queueSize = 4,
            trigger = TransitionTrigger.ManualTap,
            isPlayableAt = { it == 1 || it == 3 },
        )

        assertEquals(Decision.StopManualTap, decision)
    }

    @Test
    fun autoAdvanceAcrossSingleOnlineTrack_jumpsDirectlyToNextPlayable() {
        // [downloaded, online, downloaded]
        val playable = listOf(true, false, true)
        val decision = OfflinePlaybackPolicy.resolve(
            offlineModeEnabled = true,
            currentIndex = 1,
            queueSize = playable.size,
            trigger = TransitionTrigger.AutoAdvance,
            isPlayableAt = { playable[it] },
        )

        assertEquals(Decision.JumpToNext(targetIndex = 2, skippedCount = 1), decision)
    }

    @Test
    fun autoAdvanceAcrossConsecutiveOnlineTracks_performsSingleJumpWithExactSkippedCount() {
        // [local, online, online, online, completeCache, online, downloaded]
        val playable = listOf(true, false, false, false, true, false, true)
        val decision = OfflinePlaybackPolicy.resolve(
            offlineModeEnabled = true,
            currentIndex = 1,
            queueSize = playable.size,
            trigger = TransitionTrigger.AutoAdvance,
            isPlayableAt = { playable[it] },
        )

        assertEquals(Decision.JumpToNext(targetIndex = 4, skippedCount = 3), decision)
    }

    @Test
    fun autoAdvanceReachingEndWithNoOfflineTracksAhead_stopsQueueExhausted() {
        // Earlier track at 0 is playable, but repeatAll is off and 1..3 are online-only.
        val playable = listOf(true, false, false, false)
        val decision = OfflinePlaybackPolicy.resolve(
            offlineModeEnabled = true,
            currentIndex = 1,
            queueSize = playable.size,
            trigger = TransitionTrigger.AutoAdvance,
            isPlayableAt = { playable[it] },
            repeatAll = false,
        )

        assertEquals(Decision.StopQueueExhausted, decision)
    }

    @Test
    fun autoAdvanceWithRepeatAll_wrapsToEarlierOfflineTrackWithCorrectSkippedCount() {
        // [downloaded, online, online]
        val playable = listOf(true, false, false)
        val decision = OfflinePlaybackPolicy.resolve(
            offlineModeEnabled = true,
            currentIndex = 1,
            queueSize = playable.size,
            trigger = TransitionTrigger.AutoAdvance,
            isPlayableAt = { playable[it] },
            repeatAll = true,
        )

        assertEquals(Decision.JumpToNext(targetIndex = 0, skippedCount = 2), decision)
    }

    @Test
    fun autoAdvanceWithRepeatAllAndAllOnlineTracks_stopsQueueExhaustedWithoutLooping() {
        val decision = OfflinePlaybackPolicy.resolve(
            offlineModeEnabled = true,
            currentIndex = 1,
            queueSize = 3,
            trigger = TransitionTrigger.AutoAdvance,
            isPlayableAt = { false },
            repeatAll = true,
        )

        assertEquals(Decision.StopQueueExhausted, decision)
    }

    @Test
    fun outOfBoundsOrEmptyQueue_stopsAccordingToTrigger() {
        assertEquals(
            Decision.StopManualTap,
            OfflinePlaybackPolicy.resolve(
                offlineModeEnabled = true,
                currentIndex = -1,
                queueSize = 0,
                trigger = TransitionTrigger.ManualTap,
                isPlayableAt = { true },
            ),
        )
        assertEquals(
            Decision.StopQueueExhausted,
            OfflinePlaybackPolicy.resolve(
                offlineModeEnabled = true,
                currentIndex = 3,
                queueSize = 3,
                trigger = TransitionTrigger.AutoAdvance,
                isPlayableAt = { true },
            ),
        )
    }

    @Test
    fun transitionReasonMapping_separatesAutoFromManual() {
        assertEquals(
            TransitionTrigger.AutoAdvance,
            OfflinePlaybackPolicy.triggerForTransitionReason(isAutoTransition = true),
        )
        assertEquals(
            TransitionTrigger.ManualTap,
            OfflinePlaybackPolicy.triggerForTransitionReason(isAutoTransition = false),
        )
    }

    @Test
    fun trackPlayabilityEligibility_coversLocalDownloadedCompleteCacheAndLive() {
        assertTrue(
            OfflinePlaybackPolicy.isTrackOfflinePlayable(
                isLive = false,
                hasLocalSource = true,
                hasDownloadedCopy = false,
                hasCompleteCache = false,
            ),
        )
        assertTrue(
            OfflinePlaybackPolicy.isTrackOfflinePlayable(
                isLive = false,
                hasLocalSource = false,
                hasDownloadedCopy = true,
                hasCompleteCache = false,
            ),
        )
        assertTrue(
            OfflinePlaybackPolicy.isTrackOfflinePlayable(
                isLive = false,
                hasLocalSource = false,
                hasDownloadedCopy = false,
                hasCompleteCache = true,
            ),
        )
        assertFalse(
            OfflinePlaybackPolicy.isTrackOfflinePlayable(
                isLive = false,
                hasLocalSource = false,
                hasDownloadedCopy = false,
                hasCompleteCache = false,
            ),
        )
        assertFalse(
            OfflinePlaybackPolicy.isTrackOfflinePlayable(
                isLive = true,
                hasLocalSource = true,
                hasDownloadedCopy = true,
                hasCompleteCache = true,
            ),
        )
    }

    @Test
    fun localSourceDetection_handlesContentFilePathsAndMissingFiles() {
        val existingFiles = setOf("/music/track one.flac", "/downloads/song.m4a")
        val fileExists: (String) -> Boolean = { it in existingFiles }

        assertTrue(
            OfflinePlaybackPolicy.hasPlayableLocalSource(
                mediaId = "content://media/external/audio/media/42",
                uriString = null,
                requestUriString = null,
                localUriExtra = null,
                localPathExtra = null,
                fileExists = fileExists,
            ),
        )
        assertTrue(
            OfflinePlaybackPolicy.hasPlayableLocalSource(
                mediaId = "yt123",
                uriString = "file:///music/track%20one.flac",
                requestUriString = null,
                localUriExtra = null,
                localPathExtra = null,
                fileExists = fileExists,
            ),
        )
        assertTrue(
            OfflinePlaybackPolicy.hasPlayableLocalSource(
                mediaId = "yt123",
                uriString = "bitchord://watch?v=yt123",
                requestUriString = null,
                localUriExtra = null,
                localPathExtra = "/downloads/song.m4a",
                fileExists = fileExists,
            ),
        )
        assertFalse(
            OfflinePlaybackPolicy.hasPlayableLocalSource(
                mediaId = "yt123",
                uriString = "file:///music/deleted.flac",
                requestUriString = null,
                localUriExtra = null,
                localPathExtra = null,
                fileExists = fileExists,
            ),
        )
        assertFalse(
            OfflinePlaybackPolicy.hasPlayableLocalSource(
                mediaId = "yt123",
                uriString = "bitchord://watch?v=yt123",
                requestUriString = null,
                localUriExtra = null,
                localPathExtra = null,
                fileExists = fileExists,
            ),
        )
    }
}
