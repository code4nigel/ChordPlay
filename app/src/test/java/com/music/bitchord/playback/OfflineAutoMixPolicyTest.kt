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

import com.music.bitchord.playback.OfflineAutoMixPolicy.ArmingAction
import com.music.bitchord.playback.OfflineAutoMixPolicy.AutoMixEligibilityReason
import com.music.bitchord.playback.OfflineAutoMixPolicy.AutoMixTrackDescriptor
import com.music.bitchord.playback.OfflineAutoMixPolicy.EndOfItemHoldAction
import com.music.bitchord.playback.OfflineAutoMixPolicy.StandbyState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineAutoMixPolicyTest {

    @Test
    fun manifestDetection_rejectsHlsAndDashUrisPathsAndMimeTypes() {
        assertTrue(OfflineAutoMixPolicy.isManifestUriOrPath("file:///data/user/0/app/files/offline-hls/1a2b/playlist.m3u8"))
        assertTrue(OfflineAutoMixPolicy.isManifestUriOrPath("file:///storage/emulated/0/Music/track.M3U8?token=abc"))
        assertTrue(OfflineAutoMixPolicy.isManifestUriOrPath("file:///storage/emulated/0/Music/stream.mpd#frag"))
        assertTrue(OfflineAutoMixPolicy.isManifestUriOrPath("/data/user/0/app/files/offline-hls/9f0e/"))
        assertTrue(OfflineAutoMixPolicy.isManifestMedia(mimeType = "application/vnd.apple.mpegurl"))
        assertTrue(OfflineAutoMixPolicy.isManifestMedia(mimeType = "application/dash+xml"))
        assertTrue(OfflineAutoMixPolicy.isManifestMedia(mimeType = "audio/mpegurl; charset=utf-8"))

        assertFalse(OfflineAutoMixPolicy.isManifestUriOrPath("file:///storage/emulated/0/Music/song.flac"))
        assertFalse(OfflineAutoMixPolicy.isManifestUriOrPath("file:///storage/emulated/0/Music/song.m4a"))
        assertFalse(OfflineAutoMixPolicy.isManifestUriOrPath("content://media/external/audio/media/42"))
        assertFalse(OfflineAutoMixPolicy.isManifestMedia(mimeType = "audio/mp4", "file:///storage/emulated/0/Music/song.m4a"))
    }

    @Test
    fun eligibleLocalContainer_allowsAudioContainersAndRejectsManifestsAndStreams() {
        assertTrue(OfflineAutoMixPolicy.isEligibleLocalContainerUri("file:///music/track.flac"))
        assertTrue(OfflineAutoMixPolicy.isEligibleLocalContainerUri("file:///music/track.m4a"))
        assertTrue(OfflineAutoMixPolicy.isEligibleLocalContainerUri("file:///music/track.mp3"))
        assertTrue(OfflineAutoMixPolicy.isEligibleLocalContainerUri("file:///music/track.ogg"))
        assertTrue(OfflineAutoMixPolicy.isEligibleLocalContainerUri("file:///music/track.opus"))
        assertTrue(OfflineAutoMixPolicy.isEligibleLocalContainerUri("file:///music/track.wav"))
        assertTrue(OfflineAutoMixPolicy.isEligibleLocalContainerUri("file:///music/track.mp4"))
        assertTrue(OfflineAutoMixPolicy.isEligibleLocalContainerUri("content://media/external/audio/media/101"))

        assertFalse(OfflineAutoMixPolicy.isEligibleLocalContainerUri("file:///data/user/0/app/files/offline-hls/1234/playlist.m3u8"))
        assertFalse(OfflineAutoMixPolicy.isEligibleLocalContainerUri("file:///music/manifest.mpd"))
        assertFalse(OfflineAutoMixPolicy.isEligibleLocalContainerUri("content://media/external/audio/media/101", mimeType = "application/vnd.apple.mpegurl"))
        assertFalse(OfflineAutoMixPolicy.isEligibleLocalContainerUri("file:///music/cover.jpg"))
        assertFalse(OfflineAutoMixPolicy.isEligibleLocalContainerUri("file:///music/lyrics.lrc"))
        assertFalse(OfflineAutoMixPolicy.isEligibleLocalContainerUri("https://cdn.example.com/audio.flac"))
        assertFalse(OfflineAutoMixPolicy.isEligibleLocalContainerUri("bitchord://watch?v=dQw4w9WgXcQ"))
    }

    @Test
    fun directFilePreference_usesReadablePathForSeekSensitiveContainersIncludingOpusAndWebm() {
        val readableFiles = setOf(
            "/storage/emulated/0/Music/ChordPlay/Artist - Track.m4a",
            "/storage/emulated/0/Music/ChordPlay/Artist - Video.mp4",
            "/storage/emulated/0/Music/ChordPlay/Artist - Track.opus",
            "/storage/emulated/0/Music/ChordPlay/Artist - Track.ogg",
            "/storage/emulated/0/Music/ChordPlay/Artist - Track.oga",
            "/storage/emulated/0/Music/ChordPlay/Artist - Track.webm",
            "/storage/emulated/0/Music/ChordPlay/Artist - Track.mka",
            "/storage/emulated/0/Music/ChordPlay/Artist - Lossless.flac",
        )
        val isReadable: (String) -> Boolean = { it in readableFiles }

        assertTrue(
            OfflineAutoMixPolicy.shouldPreferDirectFileUri(
                uriString = "content://media/external/audio/media/50",
                localPath = "/storage/emulated/0/Music/ChordPlay/Artist - Track.m4a",
                isReadableFile = isReadable,
            ),
        )
        assertTrue(
            OfflineAutoMixPolicy.shouldPreferDirectFileUri(
                uriString = "content://media/external/audio/media/51",
                localPath = "/storage/emulated/0/Music/ChordPlay/Artist - Video.mp4",
                isReadableFile = isReadable,
            ),
        )
        assertTrue(
            OfflineAutoMixPolicy.shouldPreferDirectFileUri(
                uriString = "content://media/external/audio/media/54",
                localPath = "/storage/emulated/0/Music/ChordPlay/Artist - Track.opus",
                isReadableFile = isReadable,
            ),
        )
        assertTrue(
            OfflineAutoMixPolicy.shouldPreferDirectFileUri(
                uriString = "content://media/external/audio/media/55",
                localPath = "/storage/emulated/0/Music/ChordPlay/Artist - Track.ogg",
                isReadableFile = isReadable,
            ),
        )
        assertTrue(
            OfflineAutoMixPolicy.shouldPreferDirectFileUri(
                uriString = "content://media/external/audio/media/56",
                localPath = "/storage/emulated/0/Music/ChordPlay/Artist - Track.oga",
                isReadableFile = isReadable,
            ),
        )
        assertTrue(
            OfflineAutoMixPolicy.shouldPreferDirectFileUri(
                uriString = "content://media/external/audio/media/57",
                localPath = "/storage/emulated/0/Music/ChordPlay/Artist - Track.webm",
                isReadableFile = isReadable,
            ),
        )
        assertTrue(
            OfflineAutoMixPolicy.shouldPreferDirectFileUri(
                uriString = "content://media/external/audio/media/58",
                localPath = "/storage/emulated/0/Music/ChordPlay/Artist - Track.mka",
                isReadableFile = isReadable,
            ),
        )
        // Unreadable on scoped storage -> fall back safely to content:// URI.
        assertFalse(
            OfflineAutoMixPolicy.shouldPreferDirectFileUri(
                uriString = "content://media/external/audio/media/52",
                localPath = "/storage/emulated/0/Music/ChordPlay/Protected.m4a",
                isReadableFile = isReadable,
            ),
        )
        assertFalse(
            OfflineAutoMixPolicy.shouldPreferDirectFileUri(
                uriString = "content://media/external/audio/media/59",
                localPath = "/storage/emulated/0/Music/ChordPlay/Protected.opus",
                isReadableFile = isReadable,
            ),
        )
        // Already a file:// URI -> no rewrite needed.
        assertFalse(
            OfflineAutoMixPolicy.shouldPreferDirectFileUri(
                uriString = "file:///storage/emulated/0/Music/ChordPlay/Artist - Track.opus",
                localPath = "/storage/emulated/0/Music/ChordPlay/Artist - Track.opus",
                isReadableFile = isReadable,
            ),
        )
        // FLAC seeks fine through content:// and stays on content://.
        assertFalse(
            OfflineAutoMixPolicy.shouldPreferDirectFileUri(
                uriString = "content://media/external/audio/media/53",
                localPath = "/storage/emulated/0/Music/ChordPlay/Artist - Lossless.flac",
                isReadableFile = isReadable,
            ),
        )
    }

    @Test
    fun crossfadePairEligibility_rejectsManifestsLiveAndUnplayableOfflineNext() {
        // Offline + unplayable online-only next track -> rejected.
        assertFalse(
            OfflineAutoMixPolicy.isPairEligibleForCrossfade(
                isOffline = true,
                currentIsManifest = false,
                nextIsManifest = false,
                currentIsLive = false,
                nextIsLive = false,
                nextIsOfflinePlayable = false,
            ),
        )
        // Offline + downloaded/local/complete-cached next track -> allowed.
        assertTrue(
            OfflineAutoMixPolicy.isPairEligibleForCrossfade(
                isOffline = true,
                currentIsManifest = false,
                nextIsManifest = false,
                currentIsLive = false,
                nextIsLive = false,
                nextIsOfflinePlayable = true,
            ),
        )
        // Online + online next track -> allowed.
        assertTrue(
            OfflineAutoMixPolicy.isPairEligibleForCrossfade(
                isOffline = false,
                currentIsManifest = false,
                nextIsManifest = false,
                currentIsLive = false,
                nextIsLive = false,
                nextIsOfflinePlayable = false,
            ),
        )
        // Either side is offline HLS/DASH manifest -> rejected.
        assertFalse(
            OfflineAutoMixPolicy.isPairEligibleForCrossfade(
                isOffline = true,
                currentIsManifest = true,
                nextIsManifest = false,
                currentIsLive = false,
                nextIsLive = false,
                nextIsOfflinePlayable = true,
            ),
        )
        assertFalse(
            OfflineAutoMixPolicy.isPairEligibleForCrossfade(
                isOffline = false,
                currentIsManifest = false,
                nextIsManifest = true,
                currentIsLive = false,
                nextIsLive = false,
                nextIsOfflinePlayable = true,
            ),
        )
        // Live tracks -> rejected.
        assertFalse(
            OfflineAutoMixPolicy.isPairEligibleForCrossfade(
                isOffline = false,
                currentIsManifest = false,
                nextIsManifest = false,
                currentIsLive = false,
                nextIsLive = true,
                nextIsOfflinePlayable = false,
            ),
        )
    }

    @Test
    fun fullPairEligibility_reportsExactReasonsForManifestsOfflineAndExclusions() {
        val localAudio = AutoMixTrackDescriptor(isOfflinePlayable = true)
        val onlineAudio = AutoMixTrackDescriptor(isOfflinePlayable = false)
        val manifest = AutoMixTrackDescriptor(isManifest = true, isOfflinePlayable = true)
        val live = AutoMixTrackDescriptor(isLive = true)
        val spoken = AutoMixTrackDescriptor(isSpokenWord = true, isOfflinePlayable = true)

        assertEquals(
            AutoMixEligibilityReason.ELIGIBLE,
            OfflineAutoMixPolicy.evaluatePairEligibility(isOffline = true, current = localAudio, next = localAudio),
        )
        assertEquals(
            AutoMixEligibilityReason.NEXT_UNPLAYABLE_OFFLINE,
            OfflineAutoMixPolicy.evaluatePairEligibility(isOffline = true, current = localAudio, next = onlineAudio),
        )
        assertEquals(
            AutoMixEligibilityReason.ELIGIBLE,
            OfflineAutoMixPolicy.evaluatePairEligibility(isOffline = false, current = localAudio, next = onlineAudio),
        )
        assertEquals(
            AutoMixEligibilityReason.MANIFEST_PACKAGE,
            OfflineAutoMixPolicy.evaluatePairEligibility(isOffline = true, current = manifest, next = localAudio),
        )
        assertEquals(
            AutoMixEligibilityReason.MANIFEST_PACKAGE,
            OfflineAutoMixPolicy.evaluatePairEligibility(isOffline = true, current = localAudio, next = manifest),
        )
        assertEquals(
            AutoMixEligibilityReason.NEXT_EXCLUDED,
            OfflineAutoMixPolicy.evaluatePairEligibility(isOffline = false, current = localAudio, next = live),
        )
        assertEquals(
            AutoMixEligibilityReason.CURRENT_EXCLUDED,
            OfflineAutoMixPolicy.evaluatePairEligibility(isOffline = true, current = spoken, next = localAudio),
        )
    }

    @Test
    fun armingAndEndOfItemHold_abortOnStandbyErrorsAndNeverHangHeldTracks() {
        // Standby error aborts immediately without waiting for arm timeout.
        assertEquals(
            ArmingAction.ABORT,
            OfflineAutoMixPolicy.resolveArmingAction(
                stillWorthFading = true,
                outgoingPlayWhenReady = true,
                outgoingHasError = false,
                outgoingState = StandbyState.READY,
                standbyHasError = true,
                standbyState = StandbyState.BUFFERING,
                armExpired = false,
                atFadePoint = false,
            ),
        )
        // Standby drop to IDLE aborts immediately without waiting for arm timeout.
        assertEquals(
            ArmingAction.ABORT,
            OfflineAutoMixPolicy.resolveArmingAction(
                stillWorthFading = true,
                outgoingPlayWhenReady = true,
                outgoingHasError = false,
                outgoingState = StandbyState.READY,
                standbyHasError = false,
                standbyState = StandbyState.IDLE,
                armExpired = false,
                atFadePoint = true,
            ),
        )
        // Standby buffering before deadline waits; once ready at fade point starts fade.
        assertEquals(
            ArmingAction.WAIT,
            OfflineAutoMixPolicy.resolveArmingAction(
                stillWorthFading = true,
                outgoingPlayWhenReady = true,
                outgoingHasError = false,
                outgoingState = StandbyState.READY,
                standbyHasError = false,
                standbyState = StandbyState.BUFFERING,
                armExpired = false,
                atFadePoint = true,
            ),
        )
        assertEquals(
            ArmingAction.START_FADE,
            OfflineAutoMixPolicy.resolveArmingAction(
                stillWorthFading = true,
                outgoingPlayWhenReady = true,
                outgoingHasError = false,
                outgoingState = StandbyState.READY,
                standbyHasError = false,
                standbyState = StandbyState.READY,
                armExpired = false,
                atFadePoint = true,
            ),
        )

        // Pre-handoff fade standby failures bail, post-handoff do not.
        assertTrue(
            OfflineAutoMixPolicy.shouldBailFadeBeforeHandoff(
                handedOff = false,
                standbyHasError = true,
                standbyState = StandbyState.READY,
            ),
        )
        assertTrue(
            OfflineAutoMixPolicy.shouldBailFadeBeforeHandoff(
                handedOff = false,
                standbyHasError = false,
                standbyState = StandbyState.IDLE,
            ),
        )
        assertFalse(
            OfflineAutoMixPolicy.shouldBailFadeBeforeHandoff(
                handedOff = true,
                standbyHasError = true,
                standbyState = StandbyState.IDLE,
            ),
        )

        // End-of-item hold completes handoff if fade is running and standby is healthy.
        assertEquals(
            EndOfItemHoldAction.COMPLETE_HANDOFF,
            OfflineAutoMixPolicy.resolveEndOfItemHoldAction(
                isSessionPlayer = true,
                wasHeldAtEnd = true,
                inActiveFade = true,
                alreadyHandedOff = false,
                standbyHealthy = true,
            ),
        )
        // End-of-item hold during arming or with unhealthy standby releases hold & advances.
        assertEquals(
            EndOfItemHoldAction.RELEASE_HOLD_AND_ADVANCE,
            OfflineAutoMixPolicy.resolveEndOfItemHoldAction(
                isSessionPlayer = true,
                wasHeldAtEnd = true,
                inActiveFade = false,
                alreadyHandedOff = false,
                standbyHealthy = true,
            ),
        )
        assertEquals(
            EndOfItemHoldAction.RELEASE_HOLD_AND_ADVANCE,
            OfflineAutoMixPolicy.resolveEndOfItemHoldAction(
                isSessionPlayer = true,
                wasHeldAtEnd = true,
                inActiveFade = true,
                alreadyHandedOff = false,
                standbyHealthy = false,
            ),
        )
        assertEquals(
            EndOfItemHoldAction.IGNORE,
            OfflineAutoMixPolicy.resolveEndOfItemHoldAction(
                isSessionPlayer = false,
                wasHeldAtEnd = true,
                inActiveFade = true,
                alreadyHandedOff = false,
                standbyHealthy = true,
            ),
        )
    }

    @Test
    fun failedPairSuppression_blocksMatchingPairOnly() {
        assertFalse(OfflineAutoMixPolicy.shouldSuppressFailedPair(null, "a->b"))
        assertFalse(OfflineAutoMixPolicy.shouldSuppressFailedPair("", "a->b"))
        assertFalse(OfflineAutoMixPolicy.shouldSuppressFailedPair("   ", "a->b"))
        assertTrue(OfflineAutoMixPolicy.shouldSuppressFailedPair("a->b", "a->b"))
        assertFalse(OfflineAutoMixPolicy.shouldSuppressFailedPair("a->b", "a->c"))
        assertFalse(OfflineAutoMixPolicy.shouldSuppressFailedPair("a->b", "b->c"))
    }

    @Test
    fun nearEndReadAheadError_triggersOnlyForAudibleTracksNearEndWithNextItem() {
        assertTrue(
            OfflineAutoMixPolicy.isNearEndReadAheadError(
                durationMs = 200_000L,
                positionMs = 194_000L,
                hasNextItem = true,
                wasAudible = true,
            ),
        )
        // Exact boundary of default 10s window.
        assertTrue(
            OfflineAutoMixPolicy.isNearEndReadAheadError(
                durationMs = 200_000L,
                positionMs = 190_000L,
                hasNextItem = true,
                wasAudible = true,
            ),
        )
        // Slight decoder overshoot past duration.
        assertTrue(
            OfflineAutoMixPolicy.isNearEndReadAheadError(
                durationMs = 200_000L,
                positionMs = 200_250L,
                hasNextItem = true,
                wasAudible = true,
            ),
        )
        // Outside window.
        assertFalse(
            OfflineAutoMixPolicy.isNearEndReadAheadError(
                durationMs = 200_000L,
                positionMs = 189_999L,
                hasNextItem = true,
                wasAudible = true,
            ),
        )
        // Not yet audible.
        assertFalse(
            OfflineAutoMixPolicy.isNearEndReadAheadError(
                durationMs = 200_000L,
                positionMs = 195_000L,
                hasNextItem = true,
                wasAudible = false,
            ),
        )
        // Last item in queue.
        assertFalse(
            OfflineAutoMixPolicy.isNearEndReadAheadError(
                durationMs = 200_000L,
                positionMs = 195_000L,
                hasNextItem = false,
                wasAudible = true,
            ),
        )
        // Unknown duration.
        assertFalse(
            OfflineAutoMixPolicy.isNearEndReadAheadError(
                durationMs = 0L,
                positionMs = 195_000L,
                hasNextItem = true,
                wasAudible = true,
            ),
        )
        // Custom window.
        assertTrue(
            OfflineAutoMixPolicy.isNearEndReadAheadError(
                durationMs = 200_000L,
                positionMs = 185_000L,
                hasNextItem = true,
                wasAudible = true,
                windowMs = 15_000L,
            ),
        )
    }
}
