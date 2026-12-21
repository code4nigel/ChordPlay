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
 * Pure priority, caching, upgrade-only retry, and cancellation logic backing
 * [CanvasRepository], extracted so it can be unit-tested without Android or network I/O.
 */
internal class CanvasLookupEngine(
    private val lookupProvider: suspend (CanvasProvider, String, String, String?) -> CanvasArtwork?,
    private val spotifyConfigured: () -> Boolean,
    private val nowMs: () -> Long = System::currentTimeMillis,
    private val fallbackRetryTtlMs: Long = FALLBACK_RETRY_TTL_MS,
    private val cacheSize: Int = CACHE_SIZE,
) {
    private class LookupHit(
        val artwork: CanvasArtwork,
        val providerIndex: Int,
        val isTopPriority: Boolean,
    )

    private class Entry(
        val artwork: CanvasArtwork?,
        val withAlbum: Boolean,
        val providerIndex: Int,
        val isTopPriorityHit: Boolean,
        val cachedAtMs: Long,
    )

    private val cache = object : LinkedHashMap<String, Entry>(cacheSize, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>) =
            size > cacheSize
    }

    // Skipping through a queue fires a lookup per track. Serialising them
    // keeps four providers' worth of requests off the wire at once, and means
    // a track that was already resolved by the time its turn comes up is
    // answered from the cache instead of fetched again.
    private val lock = Mutex()

    suspend fun resolve(
        baseKey: String,
        title: String,
        artist: String,
        album: String?,
        order: List<CanvasProvider>,
        accept: (CanvasArtwork) -> Boolean,
    ): CanvasArtwork? {
        if (order.isEmpty()) return null
        val key = cacheKey(baseKey, order)
        val withAlbum = album != null
        val effectiveTopIndex = order.indexOfFirst {
            it != CanvasProvider.SPOTIFY || spotifyConfigured()
        }.coerceAtLeast(0)

        return lock.withLock {
            val now = nowMs()
            val previous = synchronized(cache) { cache[key] }
            if (previous != null && previous.reusable(withAlbum, now)) {
                Log.d(
                    TAG,
                    "cache hit for $baseKey (provider=${order.getOrNull(previous.providerIndex)}, " +
                        "top=${previous.isTopPriorityHit}, order=${order.joinToString(",")})",
                )
                return@withLock previous.artwork
            }

            val maxIndexExclusive = if (previous?.artwork != null) {
                previous.providerIndex
            } else {
                order.size
            }
            if (maxIndexExclusive <= 0) {
                return@withLock previous?.artwork
            }

            val hit = withContext(Dispatchers.IO) {
                firstHit(
                    order = order,
                    maxIndexExclusive = maxIndexExclusive,
                    effectiveTopIndex = effectiveTopIndex,
                    title = title,
                    artist = artist,
                    album = album,
                    accept = accept,
                )
            }

            if (hit != null) {
                if (previous?.artwork != null && hit.providerIndex < previous.providerIndex) {
                    Log.d(
                        TAG,
                        "upgraded $baseKey from ${order.getOrNull(previous.providerIndex)} " +
                            "to ${order[hit.providerIndex]} (order=${order.joinToString(",")})",
                    )
                } else {
                    Log.d(
                        TAG,
                        "resolved $baseKey via ${order[hit.providerIndex]} " +
                            "(top=${hit.isTopPriority}, order=${order.joinToString(",")})",
                    )
                }
                synchronized(cache) {
                    cache[key] = Entry(
                        artwork = hit.artwork,
                        withAlbum = withAlbum,
                        providerIndex = hit.providerIndex,
                        isTopPriorityHit = hit.isTopPriority,
                        cachedAtMs = nowMs(),
                    )
                }
                return@withLock hit.artwork
            }

            if (previous?.artwork != null) {
                synchronized(cache) {
                    cache[key] = Entry(
                        artwork = previous.artwork,
                        withAlbum = withAlbum || previous.withAlbum,
                        providerIndex = previous.providerIndex,
                        isTopPriorityHit = previous.isTopPriorityHit,
                        cachedAtMs = nowMs(),
                    )
                }
                return@withLock previous.artwork
            }

            synchronized(cache) {
                cache[key] = Entry(
                    artwork = null,
                    withAlbum = withAlbum,
                    providerIndex = order.size,
                    isTopPriorityHit = false,
                    cachedAtMs = nowMs(),
                )
            }
            null
        }
    }

    fun cached(baseKey: String, order: List<CanvasProvider>): CanvasArtwork? {
        if (order.isEmpty()) return null
        val key = cacheKey(baseKey, order)
        return synchronized(cache) { cache[key]?.artwork }
    }

    fun forget(prefix: String, albumPrefix: String?) {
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

    fun clear() {
        synchronized(cache) { cache.clear() }
    }

    private fun Entry.reusable(withAlbum: Boolean, nowMs: Long): Boolean = when {
        artwork != null && isTopPriorityHit -> true
        artwork != null -> !(withAlbum && !this.withAlbum) && (nowMs - cachedAtMs) < fallbackRetryTtlMs
        else -> this.withAlbum || !withAlbum
    }

    private suspend fun firstHit(
        order: List<CanvasProvider>,
        maxIndexExclusive: Int,
        effectiveTopIndex: Int,
        title: String,
        artist: String,
        album: String?,
        accept: (CanvasArtwork) -> Boolean,
    ): LookupHit? {
        for (index in 0 until maxIndexExclusive) {
            val provider = order[index]
            if (provider == CanvasProvider.SPOTIFY && !spotifyConfigured()) continue
            val found = try {
                lookupProvider(provider, title, artist, album)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.d(TAG, "$provider failed: ${t.message}")
                null
            } ?: continue
            if (!accept(found)) {
                Log.d(TAG, "$provider rejected '${found.title}' by '${found.artist}'")
                continue
            }
            return LookupHit(
                artwork = found,
                providerIndex = index,
                isTopPriority = index <= effectiveTopIndex,
            )
        }
        return null
    }

    /** Priority and enabled sources are part of the question, so changes never reuse another answer. */
    private fun cacheKey(base: String, order: List<CanvasProvider>): String =
        "$base|order=${order.joinToString(",") { it.name }}"

    companion object {
        private const val TAG = "CanvasRepository"
        const val CACHE_SIZE = 64
        const val FALLBACK_RETRY_TTL_MS = 60_000L
    }
}

/**
 * Finds the looping video that belongs behind a track's or a release's cover
 * art — Spotify's Canvas, Apple's motion artwork.
 *
 * Four sources, asked in the listener's configured priority order until one
 * answers. They cover genuinely different ground rather than being four routes
 * to the same catalogue: Apple has the most, Tidal has square covers on a lot
 * of what Apple misses, the community index is the only one that reaches back
 * catalogue, and Spotify has the original Canvas when the listener's `sp_dc`
 * cookie is configured (see [SpotifyCanvas]).
 *
 * Results are cached, misses included. Fallback hits (from a lower-priority
 * provider than the effective #1 source) are provisional and retry only
 * strictly higher-priority providers when album metadata arrives or after
 * [CanvasLookupEngine.FALLBACK_RETRY_TTL_MS].
 */
object CanvasRepository {

    private const val TAG = "CanvasRepository"

    private val trackEngine = CanvasLookupEngine(
        lookupProvider = { provider, title, artist, album ->
            when (provider) {
                CanvasProvider.SPOTIFY -> SpotifyCanvas.search(title, artist, album)
                CanvasProvider.APPLE_MUSIC -> AppleMusicCanvas.search(title, artist, album)
                CanvasProvider.TIDAL -> TidalCanvas.search(title, artist, album)
                CanvasProvider.COMMUNITY -> CommunityCanvas.search(title, artist, album)
            }
        },
        spotifyConfigured = { AppSettings.spotifySpdcToken.value.isNotBlank() },
    )

    private val albumEngine = CanvasLookupEngine(
        lookupProvider = { provider, album, artist, _ ->
            when (provider) {
                CanvasProvider.SPOTIFY -> SpotifyCanvas.searchAlbum(album, artist)
                CanvasProvider.APPLE_MUSIC -> AppleMusicCanvas.searchAlbum(album, artist)
                CanvasProvider.TIDAL -> TidalCanvas.searchAlbum(album, artist)
                CanvasProvider.COMMUNITY -> CommunityCanvas.searchAlbum(album, artist)
            }
        },
        spotifyConfigured = { AppSettings.spotifySpdcToken.value.isNotBlank() },
    )

    /**
     * The canvas for [song], or null when there isn't one. Never throws.
     *
     * A local file with no catalogue identity (no [Song.videoId]) is answered
     * as a miss without a request — there is nothing to search on. Downloaded
     * tracks carry a videoId and full metadata, so they get the same canvas
     * lookup as streaming ones; network guards live in the caller
     * ([NowPlayingScreen], which checks [AppSettings.canvasOverCellular]).
     */
    suspend fun canvasFor(song: Song): CanvasArtwork? {
        val fixes = com.music.bitchord.data.CanvasAudioFixes.state.value
        val pairedVideoId = fixes.pairedVideo[song.videoId]
        if (pairedVideoId != null) {
            Log.d(TAG, "pairedVideo override active for ${song.videoId}")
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
        if (song.videoId in fixes.albumArtCanvas) {
            if (songAlbum.isNullOrBlank()) {
                Log.d(TAG, "albumArtCanvas override active for ${song.videoId}; waiting for album name")
                return null
            }
            Log.d(TAG, "albumArtCanvas override active for ${song.videoId}; resolving album '$songAlbum'")
            return canvasForAlbum(songAlbum, song.artist)
        }
        if (song.videoId in fixes.hiddenCanvas && song.videoId !in fixes.albumArtCanvas) {
            Log.d(TAG, "hiddenCanvas override active for ${song.videoId}")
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

        val title = song.title.cleanedForCanvas()
        val artist = song.artist.cleanedForCanvas()
        if (title.isBlank() || artist.isBlank()) return null

        val album = song.albumName
        val order = AppSettings.activeCanvasProviders()
        if (order.isEmpty()) return null

        return trackEngine.resolve(
            baseKey = "song|${song.videoId}",
            title = title,
            artist = artist,
            album = album,
            order = order,
        ) { it.matches(title, artist, album) }
    }

    /**
     * A canvas already worked out for [song], without going near the network.
     *
     * Respects per-song [CanvasAudioFixes] overrides so a hidden, paired-video,
     * or album-art override never briefly paints a stale track canvas.
     */
    fun cached(song: Song): CanvasArtwork? {
        if (song.isVideo || song.isLive) return null
        val fixes = com.music.bitchord.data.CanvasAudioFixes.state.value
        if (fixes.pairedVideo[song.videoId] != null) return null
        if (song.videoId in fixes.albumArtCanvas) {
            val songAlbum = song.albumName?.cleanedForCanvas()
            val artist = song.artist.cleanedForCanvas()
            if (songAlbum.isNullOrBlank() || artist.isBlank()) return null
            val order = AppSettings.activeCanvasProviders()
            if (order.isEmpty()) return null
            return albumEngine.cached(baseKey = "album|$songAlbum|$artist", order = order)
        }
        if (song.videoId in fixes.hiddenCanvas) return null
        val order = AppSettings.activeCanvasProviders()
        if (order.isEmpty()) return null
        return trackEngine.cached(baseKey = "song|${song.videoId}", order = order)
    }

    /**
     * Resolves Apple and Spotify motion covers for [song] in parallel so the share drawers
     * can offer all available video/canvas backgrounds alongside the player gradient.
     */
    suspend fun shareClipsFor(song: Song): Map<CanvasSource, CanvasArtwork> = coroutineScope {
        val playing = cached(song)
        val title = song.title.cleanedForCanvas()
        val artist = song.artist.cleanedForCanvas()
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
        val albumPrefix = song.albumName?.takeIf { it.isNotBlank() }?.let { "album|${it.cleanedForCanvas()}|" }
        trackEngine.forget(prefix, albumPrefix)
        albumEngine.forget(prefix, albumPrefix)
    }

    /** Drops cached lookups so changes to credentials or provider settings take effect immediately. */
    fun clearCache() {
        trackEngine.clear()
        albumEngine.clear()
        SpotifyCanvas.clearCache()
        Log.d(TAG, "cleared canvas repository and Spotify caches")
    }

    /**
     * The canvas for a release, for the album page's header artwork.
     */
    suspend fun canvasForAlbum(album: String, artist: String): CanvasArtwork? {
        val name = album.cleanedForCanvas()
        val credit = artist.cleanedForCanvas()
        if (name.isBlank() || credit.isBlank()) return null

        val order = AppSettings.activeCanvasProviders()
        if (order.isEmpty()) return null
        return albumEngine.resolve(
            baseKey = "album|$name|$credit",
            title = name,
            artist = credit,
            album = name,
            order = order,
        ) { it.matches(name, credit, name) }
    }
}
