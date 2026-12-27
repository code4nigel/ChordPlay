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

import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.listentogether.ListenTogether
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.QueueTier
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.isEpisode
import com.music.bitchord.data.model.isSpokenWord
import com.music.bitchord.data.podcasts.EpisodeAutoplay
import com.music.bitchord.data.podcasts.KnownEpisodes
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.sources.SourceRegistry
import com.music.bitchord.data.sources.TrackMatcher
import com.music.bitchord.playback.QueueCoordinator.asQueueEntry
import kotlinx.coroutines.CancellationException
import java.util.Locale
import kotlin.random.Random

/** Most AutoPlay-suggested tracks kept queued ahead of the current one at once. */
const val MAX_QUEUED_AUTOPLAY = 10

/**
 * An on-device audio candidate considered for Offline AutoPlay.
 *
 * Only candidates marked [isDownloaded] or [isPermittedLocal] are eligible;
 * unpermitted local files and online-only rows are filtered out.
 */
data class OfflineAutoplayCandidate(
    val song: Song,
    val isDownloaded: Boolean = false,
    val isPermittedLocal: Boolean = false,
) {
    val isEligibleOnDevice: Boolean
        get() = (isDownloaded || isPermittedLocal) && !song.isLive && !song.isSpokenWord
}

/**
 * Whether AutoPlay is on for the music this device is playing.
 *
 * In a party it is the party's setting and not this phone's: AutoPlay is shared
 * there, so one member's preference cannot be what decides. [localPreference] is
 * `AppSettings.autoplay` and applies everywhere else.
 *
 * Shared by the playback service and by every surface that draws the toggle,
 * because they went their own ways once and the result was a button that lied:
 * the player read the local preference while the service obeyed the party's, so
 * a listener could sit under "AutoPlay on" getting no suggestions at all, press
 * it, and watch the label stay exactly as it was.
 */
fun autoplayEnabledFor(party: ListenTogether.State, localPreference: Boolean): Boolean =
    if (party.inParty) party.playback.autoplayEnabled else localPreference

/**
 * The one device in a party that tops the queue up, or null if there is none.
 *
 * Everybody runs this over the same membership and gets the same answer, which
 * is what stops five phones appending five different sets of suggestions to one
 * queue. The host supplies while it is connected; otherwise the lowest member id
 * takes over, chosen for being stable rather than for meaning anything.
 *
 * Except in a party locked to its host, where there is no stand-in. The server
 * refuses a `queueAdd` from a listener outright — `host_only`, whatever the
 * listener believes it is doing — so electing one produced a control that was
 * always refused, an error on that listener's phone and suggestions for nobody.
 * Returning null instead lets AutoPlay wait for the host, which is what the
 * party's own policy already says should happen.
 */
fun autoplaySupplierId(party: ListenTogether.State): String? {
    if (!party.inParty) return null
    val host = party.members.firstOrNull { it.isHost && it.connected }?.memberId
    if (party.hostOnlyControl) return host
    return host ?: party.members.asSequence()
        .filter { it.connected }
        .minByOrNull { it.memberId }
        ?.memberId
}

/**
 * Whether AutoPlay should forget its last seed and try the current track again.
 *
 * A completed load normally leaves its seed behind to de-duplicate the several
 * player callbacks caused by one queue edit. If that edit leaves the current
 * track with nothing after it, however, the seed is no longer useful: keeping
 * it would make an enabled AutoPlay queue stay empty forever.
 */
fun autoplayQueueNeedsRefresh(
    enabled: Boolean,
    repeatAll: Boolean,
    currentIndex: Int,
    itemCount: Int,
    loadInProgress: Boolean,
): Boolean = enabled &&
    !repeatAll &&
    !loadInProgress &&
    currentIndex >= 0 &&
    currentIndex == itemCount - 1

/**
 * Finds the YouTube id that should seed AutoPlay for a song. Module tracks do not
 * carry YouTube ids, so they are matched on YouTube before the radio request.
 */
suspend fun youtubeSeedFor(song: Song): String? {
    if (SourceRegistry.parseTrackKey(song.videoId) == null) return song.videoId
    val target = TrackMatcher.targetOf(song)
    val query = TrackMatcher.queries(target).firstOrNull() ?: return null
    return YtMusicRepository.search(query, SearchFilter.SONGS)
        .getOrNull()
        ?.filterIsInstance<SearchResult.Track>()
        ?.map { it.song }
        ?.let { TrackMatcher.best(it, target) }
        ?.videoId
}

/** One resolved AutoPlay page plus an optional YouTube Music continuation token and buffered tail. */
data class AutoplayBatch(
    val tracks: List<Song>,
    val continuation: String? = null,
    val bufferedRemainder: List<Song> = emptyList(),
)

/**
 * Selects up to [limit] AutoPlay tracks from [candidates], plus any unqueued tail
 * when [useYtmAlgorithm] is true so long YouTube Music watch pages drain in exact
 * YTM order before requesting the next continuation page.
 */
fun splitAutoplayBatch(
    existing: List<Song>,
    candidates: List<Song>,
    limit: Int,
    useYtmAlgorithm: Boolean,
): Pair<List<Song>, List<Song>> {
    val safeLimit = limit.coerceAtLeast(0)
    if (!useYtmAlgorithm) {
        return if (safeLimit == 0) {
            emptyList<Song>() to emptyList()
        } else {
            QueueBuilder.extend(existing, candidates, safeLimit) to emptyList()
        }
    }
    val ordered = QueueBuilder.extendExactOrder(existing, candidates)
    val head = ordered.take(safeLimit)
    val remainder = if (ordered.size > safeLimit) ordered.drop(safeLimit) else emptyList()
    return head to remainder
}

/**
 * Loads, de-duplicates and resolves one AutoPlay batch. The playback service is
 * the only caller for the AutoPlay toggle; the player UI's explicit radio start
 * uses this same helper for its initial station batch.
 */
suspend fun loadAutoplayTracks(
    existing: List<Song>,
    seedSong: Song,
    limit: Int = MAX_QUEUED_AUTOPLAY,
    useYtmAlgorithm: Boolean = AppSettings.betterYtAlgoEnabled.value,
): Result<List<Song>> =
    loadAutoplayTracksPage(
        existing = existing,
        seedSong = seedSong,
        limit = limit,
        useYtmAlgorithm = useYtmAlgorithm,
    ).map { it.tracks }

/**
 * Loads an AutoPlay batch, optionally continuing an active YouTube Music watch-next
 * radio [continuation] when [useYtmAlgorithm] is true so recommendations progress
 * identically to the official YouTube Music queue.
 */
suspend fun loadAutoplayTracksPage(
    existing: List<Song>,
    seedSong: Song,
    limit: Int = MAX_QUEUED_AUTOPLAY,
    continuation: String? = null,
    useYtmAlgorithm: Boolean = false,
): Result<AutoplayBatch> {
    // Audiobooks play chapters strictly in order without suggestions.
    if (seedSong.isAudiobook) return Result.success(AutoplayBatch(emptyList()))
    // Podcast episodes only autoplay other podcast episodes (never music tracks).
    if (seedSong.isEpisode || KnownEpisodes.contains(seedSong.videoId)) {
        val nextEpisodes = EpisodeAutoplay.tracks(existing, seedSong, limit)
        KnownEpisodes.add(nextEpisodes.map { it.videoId })
        return Result.success(
            AutoplayBatch(
                tracks = nextEpisodes.map {
                    it.copy(
                        playbackSource = seedSong.playbackSource ?: it.artist,
                        playbackSourceType = seedSong.playbackSourceType,
                        playbackSourceId = seedSong.playbackSourceId ?: it.episode?.showId,
                    ).asQueueEntry(QueueTier.AUTOPLAY)
                },
            ),
        )
    }

    val page = if (useYtmAlgorithm && !continuation.isNullOrBlank()) {
        YtMusicRepository.radioPage(
            continuation = continuation,
            useYtmAlgorithm = true,
        ).getOrElse {
            val seed = youtubeSeedFor(seedSong) ?: return Result.success(AutoplayBatch(emptyList()))
            YtMusicRepository.radioPage(
                videoId = seed,
                playlistId = seedSong.playbackSourceId?.takeIf { it.startsWith("RD") },
                useYtmAlgorithm = true,
            ).getOrElse { err -> return Result.failure(err) }
        }
    } else {
        val seed = youtubeSeedFor(seedSong) ?: return Result.success(AutoplayBatch(emptyList()))
        YtMusicRepository.radioPage(
            videoId = seed,
            playlistId = if (useYtmAlgorithm) seedSong.playbackSourceId?.takeIf { it.startsWith("RD") } else null,
            useYtmAlgorithm = useYtmAlgorithm,
        ).getOrElse { return Result.failure(it) }
    }

    val related = page.songs.filterNot { it.isSpokenWord || KnownEpisodes.contains(it.videoId) }
    val (head, remainder) = splitAutoplayBatch(
        existing = existing,
        candidates = related,
        limit = limit,
        useYtmAlgorithm = useYtmAlgorithm,
    )
    val asQueueItem: (Song) -> Song = { song ->
        song.copy(
            radioName = seedSong.radioName,
            playbackSource = seedSong.playbackSource,
            playbackSourceType = seedSong.playbackSourceType,
            playbackSourceId = seedSong.playbackSourceId,
        ).asQueueEntry(QueueTier.AUTOPLAY)
    }

    return Result.success(
        AutoplayBatch(
            tracks = head.map(asQueueItem),
            continuation = page.continuation,
            bufferedRemainder = remainder.map(asQueueItem),
        ),
    )
}

/**
 * Builds Offline AutoPlay tracks strictly from on-device [candidates]
 * (downloaded songs and permitted local audio tracks).
 *
 * Excludes [seedSong], tracks already in [existing], and IDs in [queuedIds] or
 * [recentlyPlayedIds]. Candidates matching [seedSong]'s artist or album are
 * placed first (shuffled within that priority tier), followed by the remaining
 * shuffled on-device tracks, capped at [limit].
 */
fun buildOfflineAutoplayTracks(
    candidates: List<OfflineAutoplayCandidate>,
    seedSong: Song,
    existing: List<Song> = emptyList(),
    queuedIds: Set<String> = emptySet(),
    recentlyPlayedIds: Set<String> = emptySet(),
    limit: Int = MAX_QUEUED_AUTOPLAY,
    random: Random = Random.Default,
): List<Song> {
    if (limit <= 0) return emptyList()
    if (seedSong.isAudiobook || seedSong.isEpisode) return emptyList()

    val excludedIds = HashSet<String>().apply {
        add(seedSong.videoId)
        addAll(queuedIds)
        addAll(recentlyPlayedIds)
        existing.forEach { add(it.videoId) }
    }
    val excludedUris = HashSet<String>().apply {
        seedSong.localUri?.takeIf { it.isNotBlank() }?.let(::add)
        existing.forEach { song -> song.localUri?.takeIf { it.isNotBlank() }?.let(::add) }
    }
    val excludedPaths = HashSet<String>().apply {
        seedSong.localPath?.takeIf { it.isNotBlank() }?.let(::add)
        existing.forEach { song -> song.localPath?.takeIf { it.isNotBlank() }?.let(::add) }
    }
    val excludedSongs = existing + seedSong
    val acceptedSongs = mutableListOf<Song>()

    // Evaluate downloaded entries before local entries so richer download metadata wins on duplicates.
    val orderedCandidates = candidates.sortedByDescending { it.isDownloaded }
    for (candidate in orderedCandidates) {
        if (!candidate.isEligibleOnDevice) continue
        val song = candidate.song
        if (song.videoId.isBlank() || song.videoId in excludedIds) continue
        val uri = song.localUri?.takeIf { it.isNotBlank() }
        if (uri != null && uri in excludedUris) continue
        val path = song.localPath?.takeIf { it.isNotBlank() }
        if (path != null && path in excludedPaths) continue
        if (excludedSongs.any { QueueBuilder.isSameRecording(it, song) }) continue
        if (acceptedSongs.any { QueueBuilder.isSameRecording(it, song) }) continue

        excludedIds += song.videoId
        if (uri != null) excludedUris += uri
        if (path != null) excludedPaths += path
        acceptedSongs += song
    }

    if (acceptedSongs.isEmpty()) return emptyList()

    val seedArtists = offlineArtistKeys(seedSong)
    val seedAlbum = offlineAlbumKey(seedSong)
    val (priority, remaining) = acceptedSongs.partition { candidate ->
        matchesSeedArtistOrAlbum(seedSong, seedArtists, seedAlbum, candidate)
    }
    val selected = (priority.shuffled(random) + remaining.shuffled(random)).take(limit)
    return selected.map { song ->
        with(QueueTimeline) {
            song.copy(
                radioName = seedSong.radioName,
                playbackSource = seedSong.playbackSource,
                playbackSourceType = seedSong.playbackSourceType,
                playbackSourceId = seedSong.playbackSourceId,
            ).asQueueEntry(QueueTier.AUTOPLAY, forceNewId = true)
        }
    }
}

/**
 * Convenience overload combining [downloadedSongs] and [localSongs] (included only
 * when [hasLocalPermission] is true) into deduplicated [OfflineAutoplayCandidate]s.
 */
fun buildOfflineAutoplayTracks(
    existing: List<Song>,
    seedSong: Song,
    downloadedSongs: List<Song>,
    localSongs: List<Song>,
    hasLocalPermission: Boolean = true,
    queuedIds: Set<String> = emptySet(),
    recentlyPlayedIds: Set<String> = emptySet(),
    limit: Int = MAX_QUEUED_AUTOPLAY,
    random: Random = Random.Default,
): List<Song> {
    val permittedLocals = if (hasLocalPermission) localSongs else emptyList()
    val localByUri = HashMap<String, Song>(permittedLocals.size)
    val localById = HashMap<String, Song>(permittedLocals.size)
    for (local in permittedLocals) {
        local.localUri?.takeIf { it.isNotBlank() }?.let { localByUri.putIfAbsent(it, local) }
        localById.putIfAbsent(local.videoId, local)
    }
    val candidates = buildList(downloadedSongs.size + permittedLocals.size) {
        for (downloaded in downloadedSongs) {
            val localMatch = downloaded.localUri?.let(localByUri::get) ?: localById[downloaded.videoId]
            val enriched = if (localMatch != null) {
                downloaded.copy(
                    albumName = downloaded.albumName ?: localMatch.albumName,
                    albumId = downloaded.albumId ?: localMatch.albumId,
                    artistId = downloaded.artistId ?: localMatch.artistId,
                    localPath = downloaded.localPath ?: localMatch.localPath,
                )
            } else {
                downloaded
            }
            add(OfflineAutoplayCandidate(song = enriched, isDownloaded = true))
        }
        for (local in permittedLocals) {
            add(OfflineAutoplayCandidate(song = local, isPermittedLocal = true))
        }
    }
    return buildOfflineAutoplayTracks(
        candidates = candidates,
        seedSong = seedSong,
        existing = existing,
        queuedIds = queuedIds,
        recentlyPlayedIds = recentlyPlayedIds,
        limit = limit,
        random = random,
    )
}

private fun matchesSeedArtistOrAlbum(
    seedSong: Song,
    seedArtists: Set<String>,
    seedAlbum: String?,
    candidate: Song,
): Boolean {
    if (!seedSong.artistId.isNullOrBlank() && seedSong.artistId == candidate.artistId) {
        return true
    }
    if (seedArtists.isNotEmpty() && offlineArtistKeys(candidate).any { it in seedArtists }) {
        return true
    }
    if (!seedSong.albumId.isNullOrBlank() && seedSong.albumId == candidate.albumId) {
        return true
    }
    if (seedAlbum != null && seedAlbum == offlineAlbumKey(candidate)) {
        return true
    }
    return false
}

private fun offlineArtistKeys(song: Song): Set<String> {
    val names = buildList {
        if (song.artist.isNotBlank()) add(song.artist)
        song.artists.forEach { ref ->
            if (ref.name.isNotBlank()) add(ref.name)
        }
    }
    return names.asSequence()
        .flatMap { QueueBuilder.artistSet(it).asSequence() }
        .filterNot { it == "unknown artist" }
        .toSet()
}

private fun offlineAlbumKey(song: Song): String? =
    song.albumName
        ?.trim()
        ?.lowercase(Locale.ROOT)
        ?.takeIf { it.isNotEmpty() && it != "<unknown>" }
