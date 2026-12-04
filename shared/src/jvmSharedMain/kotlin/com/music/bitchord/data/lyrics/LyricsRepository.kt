package com.music.bitchord.data.lyrics

import com.music.bitchord.data.Http
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * Where the player gets its lyrics.
 *
 * Sources tried in [order] — the user's own priority list in Settings,
 * defaulting to [LyricsSource.offered]; a [hidden][LyricsSource.hidden] one is
 * never asked, whatever the saved settings say:
 *
 *  - [LrcRed] — Apple Music TTML filed by ISRC, and the catalogue
 *    [BiniLyrics] itself answers from.
 *  - [BetterLyrics], [PaxSenix] and [BiniLyrics] — Apple Music TTML,
 *    per-syllable, from three independent hosts so one having a bad day
 *    doesn't cost the timing.
 *  - [LyricsPlus] — the YouLy+ backend; finest timing of the lot, flakiest hosting.
 *  - [SimpMusicLyrics] — keyed on the video id, so it can't fetch the wrong edit.
 *  - [Unison] — contributed rather than licensed; thin, and occasionally the
 *    only place a track exists.
 *  - [LrcLib], [Musixmatch], [KuGou] — line-synced only, but between them
 *    almost always up, and [KuGou] carries a lot that the others don't.
 *
 * Every enabled source is asked *at the same time*, but their answers are
 * taken in [order]: the loop awaits them one at a time in that sequence, so a
 * lower-priority source finishing first never preempts one still pending
 * ahead of it. Asked one after another instead, a miss on each source would
 * cost its own round trip before the next was even tried, and a track with no
 * lyrics anywhere would spend the best part of a minute finding that out with
 * eight of them. Run together, a miss costs whatever the slowest one needed
 * to still be waited on took.
 *
 * A word-timed answer wins outright. Failing that, a line-timed one is taken
 * from the highest-priority source that had it — better a whole line lighting
 * up in sync than the right animation on lyrics that don't exist.
 *
 * ### Matching on the recording
 *
 * Everything above matches a *name*, and a name is ambiguous in a way that
 * matters: a single and its album cut share a title, an artist and very nearly
 * a length, and routinely differ in the words. An ISRC names one recording and
 * settles it. Two sources accept one — [BiniLyrics] and [LyricsPlus] — and
 * [BiniLyrics] is also the one that hands them out, reporting the ISRC of
 * whatever its own search matched.
 *
 * So the recording is settled *before* anybody is asked for words: one small
 * search against [BiniLyrics], whose answer is a name every other source can
 * use. It costs a round trip at the head of the lookup, which is why it is
 * capped at [IDENTIFY_TIMEOUT_MS] and why its result is kept against the video
 * id — a track asked about twice pays for this once. A downloaded or local file
 * can skip it entirely: its own tags name the recording, which is what the
 * [isrc] parameter is for.
 *
 * Only run when the user has [LyricsSource.BINI_LYRICS] enabled. It is a
 * request to a third party like any other, and a source somebody has turned off
 * is a source this app does not contact — not even for something it would only
 * use to help the sources they left on.
 */
object LyricsRepository {

    /** Lyrics, and which source they turned out to come from. */
    data class Result(val source: LyricsSource, val lines: List<LyricLine>)

    private const val TIER_SIZE = 3
    private const val TIER_STAGGER_MIN_MS = 50L
    private const val TIER_STAGGER_MAX_MS = 100L
    private const val ERROR_COOLDOWN_BASE_MS = 30_000L
    private const val ERROR_COOLDOWN_MAX_MS = 5 * 60_000L
    private const val CONSECUTIVE_MISS_THRESHOLD = 5
    private const val MISS_COOLDOWN_MS = 60_000L

    private class ProviderHealth(
        var consecutiveErrors: Int = 0,
        var consecutiveMisses: Int = 0,
        var lastMissedVideoId: String? = null,
        var cooldownUntilMs: Long = 0L,
    )

    private val providerHealth = ConcurrentHashMap<LyricsSource, ProviderHealth>()

    private fun isInCooldown(source: LyricsSource, now: Long = System.currentTimeMillis()): Boolean {
        val state = providerHealth[source] ?: return false
        return synchronized(state) { now < state.cooldownUntilMs }
    }

    private fun recordProviderSuccess(source: LyricsSource) {
        val state = providerHealth.computeIfAbsent(source) { ProviderHealth() }
        synchronized(state) {
            state.consecutiveErrors = 0
            state.consecutiveMisses = 0
            state.lastMissedVideoId = null
            state.cooldownUntilMs = 0L
        }
    }

    private fun recordProviderError(source: LyricsSource, retryAfterMs: Long? = null) {
        val state = providerHealth.computeIfAbsent(source) { ProviderHealth() }
        synchronized(state) {
            state.consecutiveErrors += 1
            val exp = (ERROR_COOLDOWN_BASE_MS shl (state.consecutiveErrors - 1).coerceAtMost(4))
                .coerceAtMost(ERROR_COOLDOWN_MAX_MS)
            val wait = retryAfterMs?.coerceIn(ERROR_COOLDOWN_BASE_MS, ERROR_COOLDOWN_MAX_MS) ?: exp
            state.cooldownUntilMs = maxOf(state.cooldownUntilMs, System.currentTimeMillis() + wait)
        }
    }

    private fun recordProviderMiss(source: LyricsSource, videoId: String) {
        val state = providerHealth.computeIfAbsent(source) { ProviderHealth() }
        synchronized(state) {
            if (videoId.isNotBlank() && state.lastMissedVideoId == videoId) return
            state.lastMissedVideoId = videoId
            state.consecutiveMisses += 1
            if (state.consecutiveMisses >= CONSECUTIVE_MISS_THRESHOLD) {
                state.consecutiveMisses = 0
                state.cooldownUntilMs = maxOf(state.cooldownUntilMs, System.currentTimeMillis() + MISS_COOLDOWN_MS)
            }
        }
    }

    /**
     * [sources] is the user's pick from Settings; anything not in it is not
     * contacted at all. An empty set means no lyrics, which is the same answer
     * as switching the feature off. [order] is tried first-to-last; a source
     * missing from it (an upgrade that added one after the order was last
     * saved) falls in after everything named, in [LyricsSource]'s own order.
     *
     * [prioritizeSyllableSync] decides what happens once *something* has come
     * back: off, the highest-priority source's own answer is taken as-is,
     * word-synced or not — priority is priority, and second-guessing it with
     * more network calls after it has already answered is not what "first"
     * was supposed to mean. On, a merely line-synced answer is kept only as a
     * fallback, and the search keeps going through the rest of [order] for a
     * word-synced one, taking the top-priority source that has one.
     */
    suspend fun lyrics(
        videoId: String,
        title: String,
        artist: String,
        durationMs: Long,
        album: String? = null,
        sources: Set<LyricsSource> = LyricsSource.entries.toSet(),
        order: List<LyricsSource> = LyricsSource.entries,
        prioritizeSyllableSync: Boolean = false,
        isrc: String? = null,
        /** Called from the provider job itself, including for lazily-started providers. */
        onSourceStarted: ((LyricsSource) -> Unit)? = null,
        /**
         * Reports a completed provider attempt. A null result is a genuine miss;
         * a cancelled race loser is deliberately not reported as one.
         */
        onSourceResult: ((LyricsSource, Result?) -> Unit)? = null,
        /** Lets callers turn a cancelled race loser back into "not fetched". */
        onSourceCancelled: ((LyricsSource) -> Unit)? = null,
    ): Result? = coroutineScope {
        val sequence = (order + LyricsSource.offered)
            .distinct()
            .filter { it in sources && !it.hidden }
        if (sequence.isEmpty()) return@coroutineScope null

        val isManualSingleSource = sources.size == 1
        val activeSequence = if (isManualSingleSource) {
            sequence
        } else {
            sequence.filterNot { isInCooldown(it) }
        }
        if (activeSequence.isEmpty()) return@coroutineScope null

        // Every source but [SimpMusicLyrics] is asked for a name, and
        // YouTube's is not the name anyone catalogued. Cleaned once, here,
        // rather than by whichever source thought to do it for itself.
        val searchTitle = title.forLyricsSearch()
        val searchArtist = artist.artistForLyricsSearch()

        // Settled lazily before the first tier that can use an ISRC, so users who
        // prioritise non-ISRC sources (or when BiniLyrics is in cooldown) pay nothing.
        val known = isrc?.takeIf { it.isNotBlank() } ?: isrcs[videoId]
        var identifyAttempted = known != null
        var hit: BiniLyrics.Hit? = null
        var recording: String? = known
        val documents = SharedDocuments(this)

        // Partition into priority-ordered tiers of TIER_SIZE, keeping GENIUS in the
        // final fallback tier unless the user explicitly placed it in the top tier.
        val tiers: List<List<LyricsSource>> = if (isManualSingleSource) {
            listOf(activeSequence)
        } else {
            val geniusIdx = activeSequence.indexOf(LyricsSource.GENIUS)
            val deferGenius = geniusIdx >= TIER_SIZE
            val mainSources = if (deferGenius) activeSequence.filter { it != LyricsSource.GENIUS } else activeSequence
            val chunked = mainSources.chunked(TIER_SIZE).toMutableList()
            if (deferGenius) chunked.add(listOf(LyricsSource.GENIUS))
            chunked
        }

        val inFlightTier = mutableListOf<Deferred<Result?>>()
        try {
            var lineSynced: Result? = null
            for ((tierIndex, rawTier) in tiers.withIndex()) {
                // Once we have a line-synced answer (when prioritizeSyllableSync is on),
                // skip lower-tier sources that only provide line-synced or plain lyrics.
                val tier = if (lineSynced != null) {
                    rawTier.filter { it.wordSynced }
                } else {
                    rawTier
                }
                if (tier.isEmpty()) continue

                if (tierIndex > 0) {
                    delay(Random.nextLong(TIER_STAGGER_MIN_MS, TIER_STAGGER_MAX_MS))
                }

                if (!identifyAttempted && tier.any { it == LyricsSource.LRC_RED || it == LyricsSource.BINI_LYRICS || it == LyricsSource.LYRICS_PLUS }) {
                    identifyAttempted = true
                    if (LyricsSource.BINI_LYRICS in activeSequence) {
                        hit = identify(videoId, searchTitle, searchArtist, durationMs, album, activeSequence)
                        recording = hit?.isrc?.takeIf { it.isNotBlank() }
                    }
                }

                inFlightTier.clear()
                val jobs = tier.map { source ->
                    val deferred = async(Dispatchers.IO) {
                        onSourceStarted?.invoke(source)
                        try {
                            val found = fetch(
                                source,
                                videoId,
                                searchTitle,
                                searchArtist,
                                durationMs,
                                album,
                                recording,
                                hit,
                                documents::get,
                            )?.let { result(source, it) }
                            val httpFailure = documents.lastFailure(source)
                            if (found != null) {
                                recordProviderSuccess(source)
                            } else if (httpFailure != null) {
                                recordProviderError(source, httpFailure.retryAfterMs)
                            } else if (!isManualSingleSource) {
                                recordProviderMiss(source, videoId)
                            }
                            onSourceResult?.invoke(source, found)
                            found
                        } catch (cancelled: CancellationException) {
                            onSourceCancelled?.invoke(source)
                            throw cancelled
                        } catch (_: Exception) {
                            recordProviderError(source)
                            onSourceResult?.invoke(source, null)
                            null
                        }
                    }
                    inFlightTier.add(deferred)
                    source to deferred
                }

                for ((_, job) in jobs) {
                    val found = runCatching { job.await() }.getOrNull() ?: continue
                    if (found.lines.any { it.isWordSynced }) return@coroutineScope found
                    if (!prioritizeSyllableSync && found.lines.any { it.timeMs > 0 }) {
                        return@coroutineScope found
                    }
                    if (lineSynced == null) lineSynced = found
                }
                // Cancel any stragglers in this tier before moving on.
                jobs.forEach { it.second.cancel() }
                inFlightTier.clear()
            }
            lineSynced
        } finally {
            // Whoever lost the race is no longer worth waiting on, and
            // coroutineScope will not return while they are still running.
            inFlightTier.forEach { it.cancel() }
            documents.cancel()
        }
    }

    private suspend fun fetch(
        source: LyricsSource,
        videoId: String,
        title: String,
        artist: String,
        durationMs: Long,
        album: String?,
        isrc: String?,
        /** What [identify] already found, where it ran; saves a second search. */
        hit: BiniLyrics.Hit?,
        /** Fetches a document once per lookup, however many sources want it. */
        get: suspend (LyricsSource, String) -> String?,
    ): List<LyricLine>? {
        val found = when (source) {
            LyricsSource.LRC_RED -> LrcRed.lyrics(title, artist, durationMs, isrc) { get(source, it) }
            LyricsSource.BETTER_LYRICS -> BetterLyrics.lyrics(title, artist, durationMs, album)
            LyricsSource.BETTER_LYRICS_PORTATO -> BetterLyrics.portato(title, artist, durationMs, album)
            LyricsSource.LYRICS_PLUS -> LyricsPlus.lyrics(title, artist, durationMs, album, isrc)
            LyricsSource.BINI_LYRICS ->
                (hit?.let { BiniLyrics.lyricsFor(it) { url -> get(source, url) } }
                    ?: BiniLyrics.lyrics(title, artist, durationMs, album, isrc) { url -> get(source, url) })
                    ?.also { remember(videoId, it.isrc) }
                    ?.lines
            LyricsSource.UNISON -> Unison.lyrics(title, artist, durationMs, album)
            LyricsSource.SIMP_MUSIC -> SimpMusicLyrics.lyrics(videoId, durationMs)
            LyricsSource.YOUTUBE_TRANSCRIPT -> YouTubeTranscriptLyrics.lyrics(videoId)
            LyricsSource.YOUTUBE_MUSIC -> YouTubeMusicLyrics.lyrics(videoId)
            LyricsSource.LRCLIB -> LrcLib.lyrics(title, artist, durationMs)
            LyricsSource.MUSIXMATCH -> Musixmatch.lyrics(title, artist, durationMs)
            LyricsSource.PAXSENIX -> PaxSenix.lyrics(title, artist, durationMs, album)
            LyricsSource.PAXSENIX_SPOTIFY -> PaxSenix.spotifyLyrics(title, artist, durationMs)
            LyricsSource.PAXSENIX_MUSIXMATCH -> PaxSenix.musixmatchLyrics(title, artist, durationMs)
            LyricsSource.KUGOU -> KuGou.lyrics(title, artist, durationMs, album)
            LyricsSource.MEGALOBIZ -> Megalobiz.lyrics(title, artist)
            LyricsSource.GENIUS -> Genius.lyrics(title, artist)
        }
        return found
    }

    /**
     * Whichever source won, its lines get the same last pass: the answering
     * vocal split off the lead so it can be drawn under it. Done here rather
     * than in each parser because most of them write it as a bracket and only
     * [TtmlLyrics] knows it structurally — [withBackgroundVocals] leaves that
     * one's own split alone.
     */
    private fun result(source: LyricsSource, lines: List<LyricLine>) =
        Result(source, lines.withBackgroundVocals())

    /**
     * Longest the lookup will wait to find out which recording this is.
     *
     * Short on purpose. Knowing the recording makes every match better, but not
     * knowing it only puts things back where they were a release ago, and a
     * lyrics panel sitting empty because one host is having a slow morning is a
     * worse failure than a fuzzy match.
     */
    private const val IDENTIFY_TIMEOUT_MS = 2_500L

    /**
     * The one request made before the race: which recording is this?
     *
     * Skipped entirely when the source that answers it is switched off, and
     * given up on rather than waited out — see [IDENTIFY_TIMEOUT_MS]. What it
     * finds is remembered, so a track pays for this once rather than once per
     * lookup, and the hit is handed back so [BiniLyrics] need not search twice.
     */
    private suspend fun identify(
        videoId: String,
        title: String,
        artist: String,
        durationMs: Long,
        album: String?,
        sequence: List<LyricsSource>,
    ): BiniLyrics.Hit? {
        if (LyricsSource.BINI_LYRICS !in sequence) return null
        val hit = withTimeoutOrNull(IDENTIFY_TIMEOUT_MS) {
            runCatching { BiniLyrics.identify(title, artist, durationMs, album) }.getOrNull()
        }
        if (hit == null) return null
        remember(videoId, hit.isrc)
        return hit
    }

    /** How many recordings to keep in hand; see [isrcs]. */
    private const val REMEMBERED = 100

    /**
     * The recording behind a video id, once something has worked it out.
     *
     * Bounded, least-recently-used, and in memory only. This is a shortcut,
     * not a store: losing it costs one fuzzy match, which is what every lookup
     * did before any of this, and keeping it on disk would mean keeping a
     * wrong answer on disk too.
     */
    private val isrcs: MutableMap<String, String> = Collections.synchronizedMap(
        object : LinkedHashMap<String, String>(REMEMBERED, 0.75f, true) {
            override fun removeEldestEntry(eldest: Map.Entry<String, String>) = size > REMEMBERED
        },
    )

    private fun remember(videoId: String, isrc: String?) {
        if (isrc.isNullOrBlank() || videoId.isEmpty()) return
        isrcs.put(videoId, isrc)
    }

    /**
     * Documents fetched during one lookup, by URL, so two sources after the
     * same file make one request between them. That is the ordinary case, not
     * an edge: [BiniLyrics]' search answers with an [LrcRed] URL, and [LrcRed],
     * handed the ISRC that search found, asks for exactly that URL too.
     *
     * Each download runs in the lookup's own scope rather than the asking
     * source's, so the source that started it losing the race doesn't take
     * the other one's copy down with it; [cancel] ends whatever is left.
     */
    private data class DocumentFailure(val code: Int, val retryAfterMs: Long?)
    private data class DocumentOutcome(val body: String?, val failure: DocumentFailure?)

    private val documentClient by lazy {
        Http.client.newBuilder()
            .callTimeout(6, TimeUnit.SECONDS)
            .connectTimeout(3, TimeUnit.SECONDS)
            .build()
    }

    private fun fetchDocumentWithStatus(url: String): DocumentOutcome = runCatching {
        val request = Request.Builder().url(url)
            .header("User-Agent", LYRICS_AGENT)
            .header("Accept", "application/json, text/plain, */*")
            .build()
        documentClient.newCall(request).execute().use { response ->
            if (response.isSuccessful) {
                DocumentOutcome(response.body?.string(), null)
            } else {
                val code = response.code
                val failure = if (code == 403 || code == 429 || code >= 500) {
                    val retrySec = response.header("Retry-After")?.trim()?.toLongOrNull()
                    DocumentFailure(code, retrySec?.takeIf { it > 0L }?.let { it * 1_000L })
                } else {
                    null
                }
                DocumentOutcome(null, failure)
            }
        }
    }.getOrDefault(DocumentOutcome(null, null))

    private class SharedDocuments(private val scope: CoroutineScope) {
        private val inFlight = ConcurrentHashMap<String, Deferred<DocumentOutcome>>()
        private val sourceFailures = ConcurrentHashMap<LyricsSource, DocumentFailure>()

        suspend fun get(source: LyricsSource, url: String): String? {
            val outcome = inFlight.computeIfAbsent(url) {
                scope.async(Dispatchers.IO) { fetchDocumentWithStatus(url) }
            }.await()
            outcome.failure?.let { sourceFailures[source] = it }
            return outcome.body
        }

        fun lastFailure(source: LyricsSource): DocumentFailure? = sourceFailures[source]

        fun cancel() = inFlight.values.forEach { it.cancel() }
    }
}
