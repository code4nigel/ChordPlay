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

import com.music.bitchord.data.model.ArtistRef
import com.music.bitchord.data.model.EpisodeInfo
import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.data.model.QueueTier
import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class OfflineAutoplayTest {

    private fun song(
        id: String,
        title: String = "Title $id",
        artist: String = "Artist $id",
        albumName: String? = null,
        albumId: String? = null,
        artistId: String? = null,
        artists: List<ArtistRef> = emptyList(),
        localUri: String? = null,
        localPath: String? = null,
        isLive: Boolean = false,
        isAudiobook: Boolean = false,
        episode: EpisodeInfo? = null,
    ) = Song(
        videoId = id,
        title = title,
        artist = artist,
        thumbnailUrl = null,
        artistId = artistId,
        artists = artists,
        albumId = albumId,
        albumName = albumName,
        localUri = localUri,
        localPath = localPath,
        isLive = isLive,
        episode = episode,
        isAudiobook = isAudiobook,
    )

    @Test
    fun filtersStrictlyToDownloadedAndPermittedLocalNonLiveMusic() {
        val seed = song(id = "seed", artist = "Seed Artist")
        val downloaded = song(id = "dl1", title = "DL 1", artist = "Other", localUri = "content://dl/1")
        val local = song(id = "loc1", title = "Loc 1", artist = "Other 2", localUri = "content://loc/1")
        val unpermitted = song(id = "unperm", title = "Unpermitted", artist = "Other 3", localUri = "content://loc/2")
        val online = song(id = "online1", title = "Online", artist = "Seed Artist")
        val live = song(id = "live1", title = "Live", artist = "Seed Artist", localUri = "content://dl/live", isLive = true)
        val podcast = song(
            id = "ep1",
            title = "Episode",
            artist = "Seed Artist",
            localUri = "content://dl/ep",
            episode = EpisodeInfo(),
        )
        val audiobook = song(
            id = "book1",
            title = "Chapter 1",
            artist = "Seed Artist",
            localUri = "content://dl/book",
            isAudiobook = true,
        )

        val result = buildOfflineAutoplayTracks(
            candidates = listOf(
                OfflineAutoplayCandidate(downloaded, isDownloaded = true),
                OfflineAutoplayCandidate(local, isPermittedLocal = true),
                OfflineAutoplayCandidate(unpermitted, isDownloaded = false, isPermittedLocal = false),
                OfflineAutoplayCandidate(online, isDownloaded = false, isPermittedLocal = false),
                OfflineAutoplayCandidate(live, isDownloaded = true),
                OfflineAutoplayCandidate(podcast, isDownloaded = true),
                OfflineAutoplayCandidate(audiobook, isDownloaded = true),
            ),
            seedSong = seed,
            random = Random(1),
        )

        assertEquals(setOf("dl1", "loc1"), result.map { it.videoId }.toSet())
        assertTrue(result.all { it.queueTier == QueueTier.AUTOPLAY && it.fromAutoplay })
        assertTrue(result.all { !it.queueEntryId.isNullOrBlank() })
    }

    @Test
    fun excludesLocalSongsWhenStoragePermissionIsMissing() {
        val seed = song(id = "seed", artist = "Seed Artist")
        val downloaded = song(id = "dl1", title = "DL 1", artist = "Other", localUri = "content://dl/1")
        val local = song(id = "loc1", title = "Loc 1", artist = "Seed Artist", localUri = "content://loc/1")

        val result = buildOfflineAutoplayTracks(
            existing = listOf(seed),
            seedSong = seed,
            downloadedSongs = listOf(downloaded),
            localSongs = listOf(local),
            hasLocalPermission = false,
            random = Random(1),
        )

        assertEquals(listOf("dl1"), result.map { it.videoId })
    }

    @Test
    fun excludesSeedQueuedRecentlyPlayedAndDuplicateRecordings() {
        val seed = song(
            id = "seed",
            title = "Seed Track",
            artist = "Seed Artist",
            localUri = "content://dl/seed",
        )
        val queued = song(id = "q1", title = "Queued", artist = "Artist Q")
        val recent = song(id = "r1", title = "Recent", artist = "Artist R")
        val sameRecordingAsQueued = song(
            id = "q1-video",
            title = "Queued (Official Video)",
            artist = "Artist Q",
            localUri = "content://dl/q1v",
        )
        val sameUriAsSeed = song(
            id = "seed-alias",
            title = "Different Title",
            artist = "Seed Artist",
            localUri = "content://dl/seed",
        )
        val dlDup = song(
            id = "dl-shared",
            title = "Shared Track",
            artist = "Shared Artist",
            localUri = "content://media/42",
        )
        val localDup = song(
            id = "content://media/42",
            title = "Shared Track",
            artist = "Shared Artist",
            albumName = "Shared Album",
            localUri = "content://media/42",
            localPath = "/music/shared.m4a",
        )
        val fresh = song(
            id = "fresh1",
            title = "Fresh Track",
            artist = "Fresh Artist",
            localUri = "content://dl/fresh",
        )

        val result = buildOfflineAutoplayTracks(
            existing = listOf(seed, queued),
            seedSong = seed,
            downloadedSongs = listOf(seed, sameRecordingAsQueued, sameUriAsSeed, dlDup, fresh),
            localSongs = listOf(recent, localDup),
            hasLocalPermission = true,
            queuedIds = setOf("q1"),
            recentlyPlayedIds = setOf("r1"),
            random = Random(42),
        )

        assertEquals(setOf("dl-shared", "fresh1"), result.map { it.videoId }.toSet())
        val enrichedShared = result.first { it.videoId == "dl-shared" }
        assertEquals("Shared Album", enrichedShared.albumName)
        assertEquals("/music/shared.m4a", enrichedShared.localPath)
    }

    @Test
    fun prioritizesSameArtistAndSameAlbumAheadOfRemainingTracksAndRespectsLimit() {
        val seed = song(
            id = "seed",
            title = "Opening",
            artist = "Arijit Singh, Pritam",
            albumName = "Brahmastra",
            albumId = "alb-1",
        )
        val sameArtist = song(
            id = "a1",
            title = "Track A1",
            artist = "Pritam",
            albumName = "Other Album",
            localUri = "content://dl/a1",
        )
        val sameAlbum = song(
            id = "b1",
            title = "Track B1",
            artist = "Jonita Gandhi",
            albumName = "brahmastra",
            localUri = "content://dl/b1",
        )
        val sameAlbumId = song(
            id = "b2",
            title = "Track B2",
            artist = "Amitabh Bhattacharya",
            albumId = "alb-1",
            localUri = "content://dl/b2",
        )
        val other1 = song(id = "o1", title = "Other 1", artist = "Other X", localUri = "content://dl/o1")
        val other2 = song(id = "o2", title = "Other 2", artist = "Other Y", localUri = "content://dl/o2")
        val other3 = song(id = "o3", title = "Other 3", artist = "Other Z", localUri = "content://dl/o3")

        val pool = listOf(other1, other2, sameArtist, other3, sameAlbum, sameAlbumId)
            .map { OfflineAutoplayCandidate(it, isDownloaded = true) }

        val full = buildOfflineAutoplayTracks(
            candidates = pool,
            seedSong = seed,
            limit = 10,
            random = Random(7),
        )
        assertEquals(6, full.size)
        assertEquals(setOf("a1", "b1", "b2"), full.take(3).map { it.videoId }.toSet())
        assertEquals(setOf("o1", "o2", "o3"), full.drop(3).map { it.videoId }.toSet())

        // Limit smaller than priority tier keeps only prioritized items.
        val limited = buildOfflineAutoplayTracks(
            candidates = pool,
            seedSong = seed,
            limit = 2,
            random = Random(7),
        )
        assertEquals(2, limited.size)
        assertTrue(limited.all { it.videoId in setOf("a1", "b1", "b2") })

        // Limit 0 returns empty.
        assertTrue(buildOfflineAutoplayTracks(candidates = pool, seedSong = seed, limit = 0).isEmpty())
    }

    @Test
    fun unknownArtistPlaceholderDoesNotCountAsArtistMatch() {
        val seed = song(id = "seed", title = "Track 0", artist = "Unknown Artist", albumName = null)
        val untagged1 = song(id = "u1", title = "Track 1", artist = "Unknown Artist", localUri = "content://loc/1")
        val untagged2 = song(id = "u2", title = "Track 2", artist = "Unknown Artist", localUri = "content://loc/2")
        val tagged = song(id = "t1", title = "Track 3", artist = "Real Artist", localUri = "content://loc/3")

        val orders = (1..20).map { seedNum ->
            buildOfflineAutoplayTracks(
                candidates = listOf(untagged1, untagged2, tagged).map {
                    OfflineAutoplayCandidate(it, isPermittedLocal = true)
                },
                seedSong = seed,
                random = Random(seedNum),
            ).map { it.videoId }
        }

        // Because "Unknown Artist" is ignored, "t1" is in the same tier and can appear first.
        assertTrue(orders.any { it.first() == "t1" })
    }

    @Test
    fun shufflesWithinTiersAndPropagatesSeedSourceMetadata() {
        val seed = song(
            id = "seed",
            title = "Seed",
            artist = "Match Artist",
            localUri = "content://dl/seed",
        ).copy(
            radioName = "My Radio",
            playbackSource = "Downloads",
            playbackSourceType = PlaybackSourceType.BROWSE,
            playbackSourceId = "local:downloads",
        )
        val prioritySongs = (1..6).map { i ->
            song(id = "p$i", title = "P $i", artist = "Match Artist", localUri = "content://dl/p$i")
        }
        val otherSongs = (1..6).map { i ->
            song(id = "o$i", title = "O $i", artist = "Other $i", localUri = "content://dl/o$i")
        }
        val candidates = (prioritySongs + otherSongs).map { OfflineAutoplayCandidate(it, isDownloaded = true) }

        val run1 = buildOfflineAutoplayTracks(candidates, seed, limit = 12, random = Random(10))
        val run2 = buildOfflineAutoplayTracks(candidates, seed, limit = 12, random = Random(99))

        assertEquals((1..6).map { "p$it" }.toSet(), run1.take(6).map { it.videoId }.toSet())
        assertEquals((1..6).map { "p$it" }.toSet(), run2.take(6).map { it.videoId }.toSet())
        assertNotEquals(run1.map { it.videoId }, run2.map { it.videoId })

        val sample = run1.first()
        assertNotNull(sample.queueEntryId)
        assertEquals(QueueTier.AUTOPLAY, sample.queueTier)
        assertEquals("My Radio", sample.radioName)
        assertEquals("Downloads", sample.playbackSource)
        assertEquals(PlaybackSourceType.BROWSE, sample.playbackSourceType)
        assertEquals("local:downloads", sample.playbackSourceId)
    }

    @Test
    fun spokenWordSeedsProduceNoOfflineAutoplayTracks() {
        val candidate = OfflineAutoplayCandidate(
            song(id = "dl1", artist = "Author", localUri = "content://dl/1"),
            isDownloaded = true,
        )
        val audiobookSeed = song(id = "book", artist = "Author", isAudiobook = true)
        val episodeSeed = song(id = "ep", artist = "Author", episode = EpisodeInfo())

        assertTrue(buildOfflineAutoplayTracks(listOf(candidate), audiobookSeed).isEmpty())
        assertTrue(buildOfflineAutoplayTracks(listOf(candidate), episodeSeed).isEmpty())
    }

    @Test
    fun unplayedOnlineAutoplayPruningTargetsOnlyUnplayableAutoplayAheadOfCurrent() {
        data class Entry(val autoplay: Boolean, val offlinePlayable: Boolean)

        val queue = listOf(
            Entry(autoplay = true, offlinePlayable = false),  // 0: played earlier, leave untouched
            Entry(autoplay = false, offlinePlayable = true),  // 1: current track
            Entry(autoplay = false, offlinePlayable = false), // 2: online user/context track, keep for smart skip
            Entry(autoplay = true, offlinePlayable = false),  // 3: unplayed online autoplay -> prune
            Entry(autoplay = true, offlinePlayable = true),   // 4: unplayed downloaded/cached autoplay -> keep
            Entry(autoplay = true, offlinePlayable = false),  // 5: unplayed online autoplay -> prune
        )

        val toPrune = OfflinePlaybackPolicy.unplayedOnlineAutoplayIndices(
            currentIndex = 1,
            itemCount = queue.size,
            isAutoplayAt = { queue[it].autoplay },
            isOfflinePlayableAt = { queue[it].offlinePlayable },
        )

        assertEquals(listOf(3, 5), toPrune)
        assertTrue(
            OfflinePlaybackPolicy.unplayedOnlineAutoplayIndices(
                currentIndex = -1,
                itemCount = queue.size,
                isAutoplayAt = { queue[it].autoplay },
                isOfflinePlayableAt = { queue[it].offlinePlayable },
            ).isEmpty(),
        )
        assertTrue(
            OfflinePlaybackPolicy.unplayedOnlineAutoplayIndices(
                currentIndex = 0,
                itemCount = 0,
                isAutoplayAt = { true },
                isOfflinePlayableAt = { false },
            ).isEmpty(),
        )
    }
}
