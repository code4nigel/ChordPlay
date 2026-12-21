package com.music.bitchord.data.canvas

import com.music.bitchord.data.CanvasAudioFixes
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.CanvasProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CanvasRepositoryTest {

    private fun clip(
        provider: CanvasProvider,
        title: String = "Midnight City",
        artist: String = "M83",
        album: String? = "Hurry Up, We're Dreaming",
    ) = CanvasArtwork(
        url = "https://cdn.example/${provider.name.lowercase()}.mp4",
        title = title,
        artist = artist,
        album = album,
        source = when (provider) {
            CanvasProvider.SPOTIFY -> CanvasSource.SPOTIFY
            CanvasProvider.APPLE_MUSIC -> CanvasSource.APPLE
            else -> CanvasSource.OTHER
        },
    )

    @Test
    fun respectsCustomProviderOrderAndSkipsDisabledProviders() = runBlocking {
        val called = mutableListOf<CanvasProvider>()
        val engine = CanvasLookupEngine(
            lookupProvider = { provider, _, _, _ ->
                called += provider
                when (provider) {
                    CanvasProvider.TIDAL -> clip(provider)
                    CanvasProvider.APPLE_MUSIC -> clip(provider)
                    else -> null
                }
            },
            spotifyConfigured = { true },
        )

        val order = listOf(CanvasProvider.TIDAL, CanvasProvider.SPOTIFY, CanvasProvider.APPLE_MUSIC)
        val result = engine.resolve(
            baseKey = "song|abc",
            title = "Midnight City",
            artist = "M83",
            album = "Hurry Up, We're Dreaming",
            order = order,
        ) { it.matches("Midnight City", "M83", "Hurry Up, We're Dreaming") }

        assertEquals(clip(CanvasProvider.TIDAL).url, result?.url)
        assertEquals(listOf(CanvasProvider.TIDAL), called)
    }

    @Test
    fun cancellationDuringTopProviderRethrowsWithoutFallingBackOrCaching() = runBlocking {
        val called = mutableListOf<CanvasProvider>()
        val engine = CanvasLookupEngine(
            lookupProvider = { provider, _, _, _ ->
                called += provider
                if (provider == CanvasProvider.SPOTIFY) {
                    throw CancellationException("album arrived")
                }
                clip(provider)
            },
            spotifyConfigured = { true },
        )

        val order = listOf(CanvasProvider.SPOTIFY, CanvasProvider.APPLE_MUSIC)
        var cancelled = false
        try {
            engine.resolve(
                baseKey = "song|cancel1",
                title = "Midnight City",
                artist = "M83",
                album = null,
                order = order,
            ) { it.matches("Midnight City", "M83", null) }
        } catch (_: CancellationException) {
            cancelled = true
        }

        assertTrue("CancellationException must propagate", cancelled)
        assertEquals(listOf(CanvasProvider.SPOTIFY), called)
        assertNull(engine.cached("song|cancel1", order))
    }

    @Test
    fun fallbackHitUpgradesOnlyStrictlyHigherPriorityProvidersOnAlbumArrivalAndTtl() = runBlocking {
        var now = 1_000L
        var spotifyClip: CanvasArtwork? = null
        val calls = mutableListOf<CanvasProvider>()
        val apple = clip(CanvasProvider.APPLE_MUSIC)

        val engine = CanvasLookupEngine(
            lookupProvider = { provider, _, _, _ ->
                calls += provider
                when (provider) {
                    CanvasProvider.SPOTIFY -> spotifyClip
                    CanvasProvider.APPLE_MUSIC -> apple
                    else -> null
                }
            },
            spotifyConfigured = { true },
            nowMs = { now },
            fallbackRetryTtlMs = 60_000L,
        )

        val order = listOf(CanvasProvider.SPOTIFY, CanvasProvider.APPLE_MUSIC, CanvasProvider.TIDAL)

        // Initial lookup without album: Spotify misses, Apple hits (provisional fallback).
        val first = engine.resolve(
            baseKey = "song|upgrade1",
            title = "Midnight City",
            artist = "M83",
            album = null,
            order = order,
        ) { it.matches("Midnight City", "M83", null) }
        assertEquals(apple.url, first?.url)
        assertEquals(listOf(CanvasProvider.SPOTIFY, CanvasProvider.APPLE_MUSIC), calls)

        // Album arrives while Spotify still misses: retry ONLY Spotify, keep Apple.
        calls.clear()
        val withAlbumMiss = engine.resolve(
            baseKey = "song|upgrade1",
            title = "Midnight City",
            artist = "M83",
            album = "Hurry Up, We're Dreaming",
            order = order,
        ) { it.matches("Midnight City", "M83", "Hurry Up, We're Dreaming") }
        assertEquals(apple.url, withAlbumMiss?.url)
        assertEquals(listOf(CanvasProvider.SPOTIFY), calls)

        // Within TTL: served straight from cache with zero network calls.
        calls.clear()
        now += 10_000L
        val cachedHit = engine.resolve(
            baseKey = "song|upgrade1",
            title = "Midnight City",
            artist = "M83",
            album = "Hurry Up, We're Dreaming",
            order = order,
        ) { it.matches("Midnight City", "M83", "Hurry Up, We're Dreaming") }
        assertEquals(apple.url, cachedHit?.url)
        assertTrue(calls.isEmpty())

        // After TTL, Spotify now has a Canvas: retry ONLY Spotify and upgrade!
        val spotify = clip(CanvasProvider.SPOTIFY)
        spotifyClip = spotify
        now += 60_000L
        val upgraded = engine.resolve(
            baseKey = "song|upgrade1",
            title = "Midnight City",
            artist = "M83",
            album = "Hurry Up, We're Dreaming",
            order = order,
        ) { it.matches("Midnight City", "M83", "Hurry Up, We're Dreaming") }
        assertEquals(spotify.url, upgraded?.url)
        assertEquals(listOf(CanvasProvider.SPOTIFY), calls)

        // Now that Spotify (#1) won, future calls are final and never re-query.
        calls.clear()
        now += 600_000L
        val finalHit = engine.resolve(
            baseKey = "song|upgrade1",
            title = "Midnight City",
            artist = "M83",
            album = "Hurry Up, We're Dreaming",
            order = order,
        ) { it.matches("Midnight City", "M83", "Hurry Up, We're Dreaming") }
        assertEquals(spotify.url, finalHit?.url)
        assertTrue(calls.isEmpty())
    }

    @Test
    fun unconfiguredSpotifyPromotesSecondProviderToEffectiveTopPriority() = runBlocking {
        var now = 1_000L
        val calls = mutableListOf<CanvasProvider>()
        val apple = clip(CanvasProvider.APPLE_MUSIC)

        val engine = CanvasLookupEngine(
            lookupProvider = { provider, _, _, _ ->
                calls += provider
                if (provider == CanvasProvider.APPLE_MUSIC) apple else null
            },
            spotifyConfigured = { false },
            nowMs = { now },
            fallbackRetryTtlMs = 60_000L,
        )

        val order = listOf(CanvasProvider.SPOTIFY, CanvasProvider.APPLE_MUSIC, CanvasProvider.TIDAL)

        val first = engine.resolve(
            baseKey = "song|nospdc",
            title = "Midnight City",
            artist = "M83",
            album = null,
            order = order,
        ) { it.matches("Midnight City", "M83", null) }
        assertEquals(apple.url, first?.url)
        assertEquals(listOf(CanvasProvider.APPLE_MUSIC), calls)

        // Even after album arrives and TTL elapses, Apple is effective #1 so no retry happens.
        calls.clear()
        now += 120_000L
        val second = engine.resolve(
            baseKey = "song|nospdc",
            title = "Midnight City",
            artist = "M83",
            album = "Hurry Up, We're Dreaming",
            order = order,
        ) { it.matches("Midnight City", "M83", "Hurry Up, We're Dreaming") }
        assertEquals(apple.url, second?.url)
        assertTrue(calls.isEmpty())
    }

    @Test
    fun matchesAcceptsFeatureAndEditionVariantsWhileRejectingMismatches() {
        assertTrue(titlesMatchForCanvas("Blinding Lights - Radio Edit", "Blinding Lights"))
        assertTrue(titlesMatchForCanvas("Sunflower (with Swae Lee)", "Sunflower"))
        assertTrue(titlesMatchForCanvas("Peaches (feat. Daniel Caesar & Giveon)", "Peaches"))
        assertTrue(titlesMatchForCanvas("One Dance (Remastered 2024)", "One Dance"))
        assertFalse(titlesMatchForCanvas("Halo", "Crazy in Love"))

        assertTrue(
            artistsMatchForCanvas(
                gotArtists = listOf("Post Malone"),
                wantArtist = "Post Malone, Swae Lee",
                gotTitle = "Sunflower (with Swae Lee)",
            ),
        )
        assertTrue(
            artistsMatchForCanvas(
                gotArtists = listOf("Justin Bieber", "Daniel Caesar", "Giveon"),
                wantArtist = "Justin Bieber",
            ),
        )
        assertFalse(
            artistsMatchForCanvas(
                gotArtists = listOf("Someone Else"),
                wantArtist = "Post Malone",
                gotTitle = "Sunflower (with Post Malone)",
            ),
        )

        val spotifyHit = CanvasArtwork(
            url = "https://canvaz.scdn.co/upload/x.cnvs.mp4",
            title = "Sunflower (with Swae Lee)",
            artist = "Post Malone",
            album = "Spider-Man: Into the Spider-Verse",
            source = CanvasSource.SPOTIFY,
        )
        assertTrue(spotifyHit.matches("Sunflower", "Post Malone & Swae Lee", null))
        assertFalse(spotifyHit.matches("Circles", "Post Malone", null))
        assertFalse(spotifyHit.matches("Sunflower", "Post Malone", "Different Album"))

        assertEquals("Kesariya", "Kesariya [Lyrical] | Brahmastra".cleanedForCanvas())
    }

    @Test
    fun albumArtOverrideWithoutAlbumReturnsNullInsteadOfTrackFallback() = runBlocking {
        val song = Song(
            videoId = "JCcUifiu3UU",
            title = "Opalite",
            artist = "Taylor Swift",
            thumbnailUrl = null,
            albumName = null,
        )
        CanvasAudioFixes.load(CanvasAudioFixes.State())
        try {
            CanvasAudioFixes.useAlbumArt(song.videoId)
            assertNull(CanvasRepository.cached(song))
            assertNull(CanvasRepository.canvasFor(song))
        } finally {
            CanvasAudioFixes.load(CanvasAudioFixes.State())
        }
    }
}
