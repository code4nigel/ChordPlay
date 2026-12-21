package com.music.bitchord.data.canvas

import com.music.bitchord.data.DebugLog as Log
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.CanvasProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Finds the looping video that belongs behind a track's or a release's cover
 * art — Spotify's Canvas, Apple's motion artwork.
 *
 * Four sources, asked in turn until one answers. They cover genuinely
 * different ground rather than being four routes to the same catalogue:
 * Apple has the most, Tidal has square covers on a lot of what Apple misses,
 * the community index is the only one that reaches back catalogue, and
 * Spotify has the original Canvas but needs the listener's own session
 * cookie to reach (see [SpotifyCanvas]) and is a free no-op without one.
 * Spotify goes last by default even once it's set up: it's the heaviest of the
 * four to reach (an offscreen WebView, not just a request) and the other three
 * between them already cover most of what it would have answered. The Spotify
 * integration setting can deliberately put it first when its original Canvas
 * is more important to the listener than that lookup cost.
 *
 * Every one of them is a public endpoint belonging to someone else, reached
 * without an account, and all of them will confidently answer a search with
 * the wrong record. So the shape of this is: ask, then re-check the answer
 * against what was asked for ([CanvasArtwork.matches]), and treat any failure
 * — network, parse, mismatch — as simply no canvas. The still art is always
 * underneath, so nothing here can break the player or the album page.
 *
 * Results are cached, misses included: nothing having a canvas is the common
 * case, and without negative caching every revisit would pay for three
 * lookups again to learn the same thing.
 */
object CanvasRepository {

    private const val TAG = "CanvasRepository"
    private const val CACHE_SIZE = 64
    private const val FALLBACK_RETRY_TTL_MS = 60_000L

    private class LookupHit(val artwork: CanvasArtwork, val isTopPriority: Boolean)

    /**
     * A settled answer for one track or release.
     *
     * [withAlbum] records whether the album name was known when this was
     * worked out. It is the one thing that can turn a miss into a hit later:
     * the album is what makes the catalogue searches land, and on the player
     * it resolves a beat after the track starts. A miss reached without it is
     * therefore provisional; everything else is final.
     *
     * [isTopPriorityHit] marks whether [artwork] came from the listener's #1
     * provider. Fallback hits are provisional so a higher-priority source
     * (e.g. Spotify) can upgrade them once album metadata arrives or after
     * [FALLBACK_RETRY_TTL_MS].
     */
    private class Entry(
        val artwork: CanvasArtwork?,
        val withAlbum: Boolean,
        val isTopPriorityHit: Boolean,
        val cachedAtMs: Long = System.currentTimeMillis(),
    )

    private val cache = object : LinkedHashMap<String, Entry>(CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>) =
            size > CACHE_SIZE
    }

    // Skipping through a queue fires a lookup per track. Serialising them
    // keeps three providers' worth of requests off the wire at once, and means
    // a track that was already resolved by the time its turn comes up is
    // answered from the cache instead of fetched again.
    private val lock = Mutex()

    /**
     * The canvas for [song], or null when there isn't one. Never throws.
     *
     * A local file with no catalogue identity (no [Song.videoId]) is answered
     * as a miss without a request — there is nothing to search on.  Downloaded
     * tracks carry a videoId and full metadata, so they get the same canvas
     * lookup as streaming ones; network guards live in the caller
     * ([NowPlayingScreen], which checks [AppSettings.canvasOverCellular]).
     */
    suspend fun canvasFor(song: Song): CanvasArtwork? {
        val fixes = com.music.bitchord.data.CanvasAudioFixes.state.value
        val pairedVideoId = fixes.pairedVideo[song.videoId]
        if (pairedVideoId != null) {
            val maxH = AppSettings.videoQuality.value.let { if (it.isAuto) 1080 else it.maxHeight }
            val resolved = com.music.bitchord.data.innertube.StreamResolver.resolveVideoStream(
                videoId = pairedVideoId,
                maxHeight = maxH,
                isLive = false,
            )
            if (resolved != null) {
                return CanvasArtwork(
                    url = resolved.url,
                    fallbackUrl = resolved.fallbackUrl,
                    title = song.title,
                    artist = song.artist,
                    album = song.albumName,
                    source = CanvasSource.OTHER,
                )
            }
        }
        val songAlbum = song.albumName
        if (song.videoId in fixes.albumArtCanvas && !songAlbum.isNullOrBlank()) {
            canvasForAlbum(songAlbum, song.artist)?.let { return it }
        }
        if (song.videoId in fixes.hiddenCanvas && song.videoId !in fixes.albumArtCanvas) {
            return null
        }
        if ((song.isVideo || song.isLive) && song.videoId.isNotBlank()) {
            val maxH = AppSettings.videoQuality.value.let { if (it.isAuto) 1080 else it.maxHeight }
            val resolved = com.music.bitchord.data.innertube.StreamResolver.resolveVideoStream(
                videoId = song.videoId,
                maxHeight = maxH,
                isLive = song.isLive,
            )
            return if (resolved != null) {
                CanvasArtwork(
                    url = resolved.url,
                    fallbackUrl = resolved.fallbackUrl,
                    title = song.title,
                    artist = song.artist,
                    album = song.albumName,
                    source = CanvasSource.OTHER,
                )
            } else {
                null
            }
        }
        // Only skip when there is no catalogue identity to search on.
        if (song.videoId.isBlank() && (song.localUri != null || song.localPath != null)) return null

        val title = song.title.cleaned()
        val artist = song.artist.cleaned()
        if (title.isBlank() || artist.isBlank()) return null

        // Keyed on the track alone. The album is deliberately not part of
        // this: it arrives after the player opens, and keying on it made the
        // late arrival look like a different question and run the whole chain
        // a second time. [reusable] decides when the earlier answer still
        // stands instead.
        val album = song.albumName
        val order = AppSettings.activeCanvasProviders()
        if (order.isEmpty()) return null
        val key = cacheKey("song|${song.videoId}", order)

        return resolve(key, album != null) {
            val lookups: List<suspend () -> CanvasArtwork?> = order.map { provider ->
                when (provider) {
                    CanvasProvider.SPOTIFY -> suspend { SpotifyCanvas.search(title, artist, album) }
                    CanvasProvider.APPLE_MUSIC -> suspend { AppleMusicCanvas.search(title, artist, album) }
                    CanvasProvider.TIDAL -> suspend { TidalCanvas.search(title, artist, album) }
                    CanvasProvider.COMMUNITY -> suspend { CommunityCanvas.search(title, artist, album) }
                }
            }
            firstHit(*lookups.toTypedArray()) { it.matches(title, artist, album) }
        }
    }

    /**
     * A canvas already worked out for [song], without going near the network.
     *
     * Lets a caller paint what it knows before it starts waiting on anything —
     * reopening the player on a track resolved a minute ago should not go
     * through the settling delay again to arrive back at the same clip.
     */
    fun cached(song: Song): CanvasArtwork? {
        if (song.isVideo || song.isLive) return null
        val order = AppSettings.activeCanvasProviders()
        if (order.isEmpty()) return null
        val key = cacheKey(
            base = "song|${song.videoId}",
            order = order,
        )
        return synchronized(cache) { cache[key]?.artwork }
    }

    /**
     * Resolves Apple and Spotify motion covers for [song] in parallel so the share drawers
     * can offer all available video/canvas backgrounds alongside the player gradient.
     */
    suspend fun shareClipsFor(song: Song): Map<CanvasSource, CanvasArtwork> = coroutineScope {
        val playing = cached(song)
        val title = song.title.cleaned()
        val artist = song.artist.cleaned()
        if (title.isBlank() || artist.isBlank()) {
            return@coroutineScope playing?.let { mapOf(it.source to it) }.orEmpty()
        }
        val album = song.albumName ?: playing?.album
        fun CanvasArtwork?.ok() = this?.takeIf { it.matches(title, artist, album) }
        val apple = async(Dispatchers.IO) {
            if (playing?.source == CanvasSource.APPLE) playing
            else try {
                AppleMusicCanvas.search(title, artist, album)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }.ok()
        }
        val spotify = async(Dispatchers.IO) {
            if (playing?.source == CanvasSource.SPOTIFY) playing
            else try {
                SpotifyCanvas.search(title, artist, album)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }.ok()
        }
        buildMap {
            if (playing?.source == CanvasSource.OTHER) put(CanvasSource.OTHER, playing)
            apple.await()?.let { put(CanvasSource.APPLE, it) }
            spotify.await()?.let { put(CanvasSource.SPOTIFY, it) }
        }
    }

    /** Drops cached lookups for [song] so overrides take effect immediately. */
    fun forget(song: Song) {
        val prefix = "song|${song.videoId}|"
        val albumPrefix = song.albumName?.takeIf { it.isNotBlank() }?.let { "album|${it.cleaned()}|" }
        synchronized(cache) {
            val it = cache.entries.iterator()
            while (it.hasNext()) {
                val k = it.next().key
                if (k.startsWith(prefix) || (albumPrefix != null && k.startsWith(albumPrefix))) {
                    it.remove()
                }
            }
        }
    }

    /** Drops cached lookups so changes to credentials or provider settings take effect immediately. */
    fun clearCache() {
        synchronized(cache) { cache.clear() }
    }

    /**
     * The canvas for a release, for the album page's header artwork.
     *
     * A separate lookup rather than the first track's: the services hang
     * motion artwork off the album, so asking for it directly is both fewer
     * requests and a better match than picking a song and hoping it sits on
     * the right edition.
     */
    suspend fun canvasForAlbum(album: String, artist: String): CanvasArtwork? {
        val name = album.cleaned()
        val credit = artist.cleaned()
        if (name.isBlank() || credit.isBlank()) return null

        val order = AppSettings.activeCanvasProviders()
        if (order.isEmpty()) return null
        return resolve(cacheKey("album|$name|$credit", order), withAlbum = true) {
            val lookups: List<suspend () -> CanvasArtwork?> = order.map { provider ->
                when (provider) {
                    CanvasProvider.SPOTIFY -> suspend { SpotifyCanvas.searchAlbum(name, credit) }
                    CanvasProvider.APPLE_MUSIC -> suspend { AppleMusicCanvas.searchAlbum(name, credit) }
                    CanvasProvider.TIDAL -> suspend { TidalCanvas.searchAlbum(name, credit) }
                    CanvasProvider.COMMUNITY -> suspend { CommunityCanvas.searchAlbum(name, credit) }
                }
            }
            firstHit(*lookups.toTypedArray()) { it.matches(name, credit, name) }
        }
    }

    /** Priority and enabled sources are part of the question, so changes never reuse another answer. */
    private fun cacheKey(base: String, order: List<CanvasProvider>): String =
        "$base|order=${order.joinToString(",") { it.name }}"

    private suspend fun resolve(
        key: String,
        withAlbum: Boolean,
        lookUp: suspend () -> LookupHit?,
    ): CanvasArtwork? = lock.withLock {
        val nowMs = System.currentTimeMillis()
        val previous = synchronized(cache) { cache[key] }
        if (previous != null && previous.reusable(withAlbum, nowMs)) {
            return@withLock previous.artwork
        }
        val hit = withContext(Dispatchers.IO) { lookUp() }
        if (hit != null) {
            synchronized(cache) {
                cache[key] = Entry(hit.artwork, withAlbum, hit.isTopPriority)
            }
            return@withLock hit.artwork
        }
        if (previous?.artwork != null) {
            synchronized(cache) {
                cache[key] = Entry(
                    artwork = previous.artwork,
                    withAlbum = withAlbum || previous.withAlbum,
                    isTopPriorityHit = previous.isTopPriorityHit,
                )
            }
            return@withLock previous.artwork
        }
        synchronized(cache) { cache[key] = Entry(null, withAlbum, isTopPriorityHit = false) }
        null
    }

    /**
     * Whether this answer can stand in for a lookup that now knows [withAlbum].
     *
     * A hit from the #1 provider is final. A fallback hit is provisional and
     * retries when album metadata arrives or once [FALLBACK_RETRY_TTL_MS] has
     * elapsed. A miss stands too, unless it was reached blind and there is now
     * an album name to try.
     */
    private fun Entry.reusable(withAlbum: Boolean, nowMs: Long): Boolean = when {
        artwork != null && isTopPriorityHit -> true
        artwork != null -> !(withAlbum && !this.withAlbum) && (nowMs - cachedAtMs) < FALLBACK_RETRY_TTL_MS
        else -> this.withAlbum || !withAlbum
    }

    /**
     * The first source that answers with something that survives [accept].
     *
     * Sources are passed unevaluated so each is only reached — and only paid
     * for — if the ones before it came up empty. One that throws is treated as
     * one that found nothing: none of these hosts are ours, and a missing
     * canvas is not worth surfacing as an error.
     */
    private suspend fun firstHit(
        vararg sources: suspend () -> CanvasArtwork?,
        accept: (CanvasArtwork) -> Boolean,
    ): LookupHit? {
        for ((index, source) in sources.withIndex()) {
            val found = try {
                source()
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.d(TAG, "source failed: ${t.message}")
                null
            } ?: continue
            if (!accept(found)) {
                Log.d(TAG, "rejected '${found.title}' by '${found.artist}'")
                continue
            }
            return LookupHit(found, isTopPriority = index == 0)
        }
        return null
    }

    /**
     * YouTube Music titles carry packaging the catalogue services never see —
     * "| Official Video", bracketed tags, "(Lyrical)". Searching with it finds
     * nothing and matching against it rejects everything, so it comes off
     * before either. Same treatment as the lyrics lookup gives it.
     */
    private fun String.cleaned(): String = replace(NOISE, " ")
        .substringBefore(" | ")
        .replace(Regex("\\s+"), " ")
        .trim()
        .ifBlank { this }

    private val NOISE = Regex(
        """\((?:from|official|lyrical|video|audio)[^)]*\)|\[[^]]*]|""" +
            """\b(?:official (?:video|audio|music video)|lyrical|full song|4k video)\b""",
        RegexOption.IGNORE_CASE,
    )
}
