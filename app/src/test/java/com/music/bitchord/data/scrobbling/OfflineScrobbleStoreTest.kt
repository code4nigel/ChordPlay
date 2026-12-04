package com.music.bitchord.data.scrobbling

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OfflineScrobbleStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun persistsAcrossReloadAndFlushesSucceededWhileKeepingFailed() = runBlocking {
        val dir = tempFolder.newFolder("scrobbles")
        val nowSec = 1_700_000_000L
        OfflineScrobbleStore.initForDirectory(dir, reset = true)

        OfflineScrobbleStore.enqueueLastFm(
            artist = "Artist 1",
            track = "Track 1",
            timestampSeconds = nowSec - 60L,
            album = "Album 1",
            durationSeconds = 200,
            nowSeconds = { nowSec },
        )
        OfflineScrobbleStore.enqueueLastFm(
            artist = "Artist 2",
            track = "Track 2",
            timestampSeconds = nowSec - 30L,
            nowSeconds = { nowSec },
        )
        OfflineScrobbleStore.enqueueListenBrainz(
            artist = "Artist 3",
            track = "Track 3",
            album = "Album 3",
            startMs = (nowSec - 15L) * 1000L,
            endMs = nowSec * 1000L,
            durationMs = 180_000L,
            nowSeconds = { nowSec },
        )

        // Simulate app restart by resetting in-memory state from disk.
        OfflineScrobbleStore.initForDirectory(dir, reset = true)
        assertEquals(3, OfflineScrobbleStore.snapshot().size)

        // Flush while offline should do nothing.
        OfflineScrobbleStore.flush(
            isOnline = false,
            lastFmEnabled = true,
            listenBrainzToken = "lb-token",
            nowSeconds = { nowSec },
        )
        assertEquals(3, OfflineScrobbleStore.snapshot().size)

        // First Last.fm item succeeds, second fails; ListenBrainz succeeds.
        val submittedLfm = mutableListOf<String>()
        val submittedLb = mutableListOf<String>()
        OfflineScrobbleStore.flush(
            isOnline = true,
            lastFmEnabled = true,
            listenBrainzToken = "lb-token",
            nowSeconds = { nowSec },
            submitLastFm = { item ->
                submittedLfm.add(item.track)
                item.track == "Track 1"
            },
            submitListenBrainz = { _, item ->
                submittedLb.add(item.track)
                true
            },
        )

        assertEquals(listOf("Track 1", "Track 2"), submittedLfm)
        assertEquals(listOf("Track 3"), submittedLb)

        val remaining = OfflineScrobbleStore.snapshot()
        assertEquals(1, remaining.size)
        assertEquals("Track 2", remaining.single().track)
        assertEquals(ScrobbleService.LASTFM, remaining.single().service)

        // Reload again from disk to confirm Track 2 remained persisted.
        OfflineScrobbleStore.initForDirectory(dir, reset = true)
        assertEquals("Track 2", OfflineScrobbleStore.snapshot().single().track)
    }

    @Test
    fun prunesExpiredAndCapsQueueSize() = runBlocking {
        val dir = tempFolder.newFolder("scrobbles-prune")
        val nowSec = 1_700_000_000L
        OfflineScrobbleStore.initForDirectory(dir, reset = true)

        // Expired (> 14 days old)
        OfflineScrobbleStore.enqueueLastFm(
            artist = "Old",
            track = "Expired",
            timestampSeconds = nowSec - OfflineScrobbleStore.MAX_AGE_SECONDS - 10L,
            nowSeconds = { nowSec },
        )
        assertTrue(OfflineScrobbleStore.snapshot().isEmpty())

        // Cap at MAX_ENTRIES
        for (i in 1..(OfflineScrobbleStore.MAX_ENTRIES + 5)) {
            OfflineScrobbleStore.enqueueLastFm(
                artist = "Artist",
                track = "Track $i",
                timestampSeconds = nowSec + i,
                nowSeconds = { nowSec + i },
            )
        }
        val snap = OfflineScrobbleStore.snapshot()
        assertEquals(OfflineScrobbleStore.MAX_ENTRIES, snap.size)
        assertEquals("Track 6", snap.first().track)
        assertEquals("Track ${OfflineScrobbleStore.MAX_ENTRIES + 5}", snap.last().track)
    }
}
