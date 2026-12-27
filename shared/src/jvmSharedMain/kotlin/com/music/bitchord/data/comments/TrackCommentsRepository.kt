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
package com.music.bitchord.data.comments

import com.music.bitchord.data.Http
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.compactCount
import com.music.bitchord.data.innertube.Innertube
import com.music.bitchord.data.model.Song
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.content.TextContent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.util.concurrent.ConcurrentHashMap

/** One read-only YouTube comment or reply entry. Counts remain YouTube's display text (e.g. "250K"). */
data class TrackComment(
    val id: String,
    val author: String,
    val avatarUrl: String?,
    val text: String,
    val published: String?,
    val likes: String?,
    val replies: String?,
    val byCreator: Boolean = false,
    val repliesToken: String? = null,
)

/** Compact engagement counts extracted from a YouTube watch `next` response. */
data class TrackEngagementSummary(
    val commentsCount: String? = null,
    val likesCount: String? = null,
)

/** A parsed page of top-level comments or replies for a specific YouTube video ID. */
data class TrackCommentsPage(
    val comments: List<TrackComment>,
    val continuation: String? = null,
    val total: String? = null,
    val commentsOff: Boolean = false,
    val fromMusicVideo: Boolean = false,
    val sourceVideoId: String = "",
)

/** Result of loading the initial page of comments for a track. */
sealed interface TrackCommentResult {
    data class Loaded(val page: TrackCommentsPage) : TrackCommentResult
    data class CommentsOff(
        val sourceVideoId: String,
        val fromMusicVideo: Boolean = false,
    ) : TrackCommentResult
    data class Error(
        val message: String? = null,
        val cause: Throwable? = null,
    ) : TrackCommentResult
}

/** A timestamp reference (`mm:ss` or `h:mm:ss`) extracted from a comment's text. */
data class TrackCommentTimestamp(
    val range: IntRange,
    val label: String,
    val targetMs: Long,
)

private val YOUTUBE_VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
private val TIMESTAMP_REGEX = Regex("""(?<![A-Za-z0-9:/_])(\d{1,2}):([0-5]\d)(?::([0-5]\d))?(?![A-Za-z0-9:])""")
private val URL_SPAN_REGEX = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)

/**
 * Extracts valid, tappable `mm:ss` / `h:mm:ss` timestamps from [text] in document order.
 * Skips timestamps embedded inside URLs, identifiers, or malformed strings like `12:99` or `1:2:3`.
 */
fun parseCommentTimestamps(text: String): List<TrackCommentTimestamp> {
    if (text.isEmpty() || !text.contains(':')) return emptyList()
    val urlRanges = URL_SPAN_REGEX.findAll(text).map { it.range }.toList()
    val results = mutableListOf<TrackCommentTimestamp>()
    for (match in TIMESTAMP_REGEX.findAll(text)) {
        val range = match.range
        if (urlRanges.any { range.first >= it.first && range.last <= it.last }) continue
        val p1 = match.groupValues[1].toLongOrNull() ?: continue
        val p2 = match.groupValues[2].toLongOrNull() ?: continue
        val p3Str = match.groupValues[3]
        val targetSeconds = if (p3Str.isNotEmpty()) {
            val seconds = p3Str.toLongOrNull() ?: continue
            // When 3 components exist, p1=hours, p2=minutes (already 00..59), p3=seconds (00..59).
            p1 * 3600L + p2 * 60L + seconds
        } else {
            p1 * 60L + p2
        }
        val targetMs = targetSeconds * 1000L
        results += TrackCommentTimestamp(
            range = range,
            label = match.value,
            targetMs = targetMs,
        )
    }
    return results
}

/** Formats a raw YouTube comment total string into a short badge count for the player pill. */
fun formatCompactCommentCount(raw: String?): String? {
    val cleaned = raw?.trim()?.takeIf { it.isNotEmpty() && it.any(Char::isDigit) } ?: return null
    val firstToken = cleaned.substringBefore(' ').trim().takeIf { it.any(Char::isDigit) } ?: cleaned
    val digitsOnly = firstToken.replace(",", "").replace("\u00A0", "").replace(".", "")
    val plainInteger = firstToken.replace(",", "").replace("\u00A0", "")
    return if (plainInteger.isNotEmpty() && plainInteger.all(Char::isDigit)) {
        compactCount(plainInteger)
    } else if (digitsOnly.isNotEmpty() && digitsOnly.all(Char::isDigit)) {
        compactCount(digitsOnly)
    } else {
        firstToken
    }
}

/** Minimal transport interface so comment loading and music-video fallback are unit-testable. */
internal interface TrackCommentsClient {
    suspend fun fetchWatch(videoId: String): JsonObject
    suspend fun fetchContinuation(token: String): JsonObject
}

/** Default Innertube `WEB` client implementation targeting youtube.com watch `next` anonymously. */
internal object InnertubeTrackCommentsClient : TrackCommentsClient {
    private const val NEXT_URL = "https://www.youtube.com/youtubei/v1/next"
    private const val WEB_CLIENT_VERSION = "2.20250101.00.00"
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/131.0.0.0 Safari/537.36"

    private val client = HttpClient(OkHttp) {
        engine { preconfigured = Http.client }
        install(HttpTimeout) { requestTimeoutMillis = 15_000 }
    }
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun fetchWatch(videoId: String): JsonObject = post {
        put("videoId", videoId)
    }

    override suspend fun fetchContinuation(token: String): JsonObject = post {
        put("continuation", token)
    }

    private suspend fun post(body: JsonObjectBuilder.() -> Unit): JsonObject {
        val request = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB")
                    put("clientVersion", WEB_CLIENT_VERSION)
                    put("hl", Innertube.currentLanguage)
                    put("gl", Innertube.currentRegion)
                }
            }
            body()
        }
        val response = client.post(NEXT_URL) {
            parameter("prettyPrint", "false")
            header("User-Agent", USER_AGENT)
            header("Origin", "https://www.youtube.com")
            header("Referer", "https://www.youtube.com/")
            header("Cookie", "SOCS=CAI")
            setBody(TextContent(request.toString(), ContentType.Application.Json))
        }
        check(response.status.value == 200) { "YouTube comments request failed (HTTP ${response.status.value})" }
        return json.parseToJsonElement(response.bodyAsText()) as JsonObject
    }
}

/**
 * Pure parser for YouTube's anonymous `WEB` `next` comment watch, page, and reply payloads.
 */
internal object TrackCommentsParser {

    /**
     * Extracts the continuation token that loads the first page of Top Comments.
     * Returns null when the video has no comment section (typically comments turned off).
     */
    fun startToken(watch: JsonObject): String? =
        watch.findObjects("itemSectionRenderer")
            .filter { it.str("sectionIdentifier") == "comment-item-section" }
            .firstNotNullOfOrNull { section ->
                section.findObjects("continuationCommand").firstNotNullOfOrNull {
                    it.str("token")?.takeIf(String::isNotBlank)
                }
            }

    /**
     * Parses a page of top-level comments or a page of replies.
     */
    fun page(
        response: JsonObject,
        sourceVideoId: String = "",
        fromMusicVideo: Boolean = false,
    ): TrackCommentsPage {
        val items = response.arr("onResponseReceivedEndpoints").orEmpty()
            .mapNotNull { it as? JsonObject }
            .flatMap { endpoint ->
                (endpoint.obj("reloadContinuationItemsCommand") ?: endpoint.obj("appendContinuationItemsAction"))
                    ?.arr("continuationItems").orEmpty()
            }
            .mapNotNull { it as? JsonObject }

        val payloads = response.obj("frameworkUpdates")
            ?.obj("entityBatchUpdate")
            ?.arr("mutations").orEmpty()
            .mapNotNull { (it as? JsonObject)?.obj("payload")?.obj("commentEntityPayload") }
        val payloadByKey = payloads.associateBy { it.str("key") }

        val threads = items.mapNotNull { it.obj("commentThreadRenderer") }
        val orderedKeys = items.mapNotNull { item ->
            item.obj("commentThreadRenderer")?.obj("commentViewModel")?.obj("commentViewModel")?.str("commentKey")
                ?: item.obj("commentViewModel")?.str("commentKey")
        }

        val repliesByKey = threads.mapNotNull { thread ->
            val key = thread.obj("commentViewModel")?.obj("commentViewModel")?.str("commentKey")
                ?: return@mapNotNull null
            val token = thread.obj("replies")
                ?.findObjects("continuationCommand")
                ?.firstNotNullOfOrNull { it.str("token")?.takeIf(String::isNotBlank) }
                ?: return@mapNotNull null
            key to token
        }.toMap()

        val orderedPayloads = orderedKeys.mapNotNull { payloadByKey[it] }
            .ifEmpty { payloads.filter { it.obj("properties")?.get("replyLevel").intOrNull() == 0 } }

        val comments = orderedPayloads.mapNotNull { payload ->
            parseComment(payload)?.copy(repliesToken = repliesByKey[payload.str("key")])
        }.distinctBy { it.id }

        val pageContinuation = items.mapNotNull { it.obj("continuationItemRenderer") }
            .lastOrNull()
            ?.findObjects("continuationCommand")
            ?.firstNotNullOfOrNull { it.str("token")?.takeIf(String::isNotBlank) }

        val total = items.firstNotNullOfOrNull { it.obj("commentsHeaderRenderer") }
            ?.get("countText")
            ?.extractDisplayText()
            ?.let(::extractCountToken)

        return TrackCommentsPage(
            comments = comments,
            continuation = pageContinuation,
            total = total,
            commentsOff = false,
            fromMusicVideo = fromMusicVideo,
            sourceVideoId = sourceVideoId,
        )
    }

    /** True when the watch payload explicitly indicates comments are disabled via a message renderer. */
    fun hasDisabledMessage(watch: JsonObject): Boolean =
        watch.findObjects("messageRenderer").any { renderer ->
            val text = renderer["text"]?.extractDisplayText().orEmpty()
            text.contains("comments are turned off", ignoreCase = true) ||
                text.contains("comments disabled", ignoreCase = true)
        }

    /**
     * Extracts the track's compact comment count directly from a YouTube `next` watch payload,
     * avoiding a second continuation request just to display the badge count.
     */
    fun watchCommentCount(watch: JsonObject): String? {
        watch.findObjects("commentsEntryPointHeaderRenderer").firstNotNullOfOrNull { header ->
            header["commentCount"]?.extractDisplayText()?.let(::formatCompactCommentCount)
        }?.let { return it }

        watch.findObjects("engagementPanelSectionListRenderer").firstNotNullOfOrNull { panel ->
            if (panel.str("panelIdentifier") == "engagement-panel-comments-section") {
                panel.findObjects("engagementPanelTitleHeaderRenderer").firstNotNullOfOrNull { title ->
                    title["contextualInfo"]?.extractDisplayText()?.let(::formatCompactCommentCount)
                }
            } else {
                null
            }
        }?.let { return it }

        return watch.findObjects("commentsHeaderRenderer").firstNotNullOfOrNull { header ->
            header["countText"]?.extractDisplayText()?.let(::formatCompactCommentCount)
        }
    }

    /**
     * Extracts the track's compact like count from a YouTube `next` watch payload.
     * Supports both the current `segmentedLikeDislikeButtonViewModel` schema and legacy renderers.
     */
    fun watchLikeCount(watch: JsonObject): String? {
        watch.findObjects("segmentedLikeDislikeButtonViewModel").firstNotNullOfOrNull { segmented ->
            val likeVm = segmented.obj("likeButtonViewModel")?.obj("likeButtonViewModel")
                ?: segmented.obj("likeButtonViewModel")
            val toggleVm = likeVm?.obj("toggleButtonViewModel")?.obj("toggleButtonViewModel")
                ?: likeVm?.obj("toggleButtonViewModel")
            val raw = toggleVm?.obj("defaultButtonViewModel")?.obj("buttonViewModel")?.str("title")
                ?: toggleVm?.obj("toggledButtonViewModel")?.obj("buttonViewModel")?.str("title")
            formatCompactCommentCount(raw)
        }?.let { return it }

        watch.findObjects("likeCountEntity").firstNotNullOfOrNull { entity ->
            val raw = entity.obj("likeCountIfDisliked")?.str("content")
                ?: entity.obj("likeCountIfIndifferent")?.str("content")
                ?: entity.obj("likeCountIfLiked")?.str("content")
            formatCompactCommentCount(raw)
        }?.let { return it }

        watch.findObjects("segmentedLikeDislikeButtonRenderer").firstNotNullOfOrNull { segmented ->
            val toggle = segmented.obj("likeButton")?.obj("toggleButtonRenderer")
            val raw = toggle?.get("defaultText")?.extractDisplayText()
                ?: toggle?.get("toggledText")?.extractDisplayText()
            formatCompactCommentCount(raw)
        }?.let { return it }

        return null
    }

    private fun parseComment(payload: JsonObject): TrackComment? {
        val properties = payload.obj("properties") ?: return null
        val text = properties.obj("content")?.str("content")?.trim()?.takeIf { it.isNotEmpty() }
            ?: return null
        val id = properties.str("commentId")?.takeIf(String::isNotBlank)
            ?: payload.str("key")?.takeIf(String::isNotBlank)
            ?: return null
        val author = payload.obj("author")
        val toolbar = payload.obj("toolbar")
        return TrackComment(
            id = id,
            author = author?.str("displayName").orEmpty().ifBlank { "YouTube user" },
            avatarUrl = author?.str("avatarThumbnailUrl")?.takeIf(String::isNotBlank),
            text = text,
            published = properties.str("publishedTime")?.takeIf(String::isNotBlank),
            likes = toolbar?.str("likeCountNotliked")?.trim()?.takeIf { it.isMeaningfulCount() },
            replies = toolbar?.str("replyCount")?.trim()?.takeIf { it.isMeaningfulCount() },
            byCreator = (author?.get("isCreator") as? JsonPrimitive)?.contentOrNull == "true",
        )
    }

    private fun extractCountToken(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || !trimmed.any(Char::isDigit)) return null
        val firstToken = trimmed.substringBefore(' ').trim()
        return if (firstToken.any(Char::isDigit)) firstToken else trimmed
    }

    private fun String.isMeaningfulCount(): Boolean = any(Char::isDigit) && this != "0"

    private fun JsonElement?.intOrNull(): Int? = (this as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
    private fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray
    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonElement.extractDisplayText(): String? = (this as? JsonObject)?.let { obj ->
        obj.str("simpleText") ?: obj.arr("runs")?.joinToString("") { run ->
            (run as? JsonObject)?.str("text").orEmpty()
        }
    }?.takeIf { it.isNotBlank() }

    private fun JsonElement.findObjects(key: String): List<JsonObject> = when (this) {
        is JsonObject -> listOfNotNull(this[key] as? JsonObject) + values.flatMap { it.findObjects(key) }
        is JsonArray -> flatMap { it.findObjects(key) }
        else -> emptyList()
    }
}

/**
 * Orchestrates lazy comment fetching, pagination, reply loading, and automatic fallback
 * from comment-disabled official audio tracks to the song's music video.
 */
internal class TrackCommentsLoader(
    private val client: TrackCommentsClient,
    private val resolveFallbackVideoId: suspend (String) -> String? = { null },
) {
    suspend fun loadFirstPage(
        videoId: String,
        explicitFallbackVideoId: String? = null,
    ): TrackCommentResult {
        if (!TrackCommentsRepository.isValidYouTubeVideoId(videoId)) {
            return TrackCommentResult.CommentsOff(sourceVideoId = videoId)
        }
        val primary = try {
            loadForSingleVideo(videoId = videoId, fromMusicVideo = false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return TrackCommentResult.Error(message = e.message, cause = e)
        }
        if (primary != null) return TrackCommentResult.Loaded(primary)

        // Primary track has comments turned off — try known/resolved music video fallback.
        val fallbackId = explicitFallbackVideoId
            ?.takeIf { TrackCommentsRepository.isValidYouTubeVideoId(it) && it != videoId }
            ?: runCatching {
                resolveFallbackVideoId(videoId)
            }.onFailure { if (it is CancellationException) throw it }
                .getOrNull()
                ?.takeIf { TrackCommentsRepository.isValidYouTubeVideoId(it) && it != videoId }

        if (fallbackId != null) {
            val fallbackPage = try {
                loadForSingleVideo(videoId = fallbackId, fromMusicVideo = true)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (fallbackPage != null) {
                return TrackCommentResult.Loaded(fallbackPage)
            }
        }
        return TrackCommentResult.CommentsOff(sourceVideoId = videoId, fromMusicVideo = false)
    }

    suspend fun loadMore(
        continuation: String,
        sourceVideoId: String,
        fromMusicVideo: Boolean,
    ): Result<TrackCommentsPage> = attempt {
        TrackCommentsParser.page(
            response = client.fetchContinuation(continuation),
            sourceVideoId = sourceVideoId,
            fromMusicVideo = fromMusicVideo,
        )
    }

    suspend fun loadReplies(
        repliesToken: String,
        sourceVideoId: String,
        fromMusicVideo: Boolean,
    ): Result<TrackCommentsPage> = loadMore(repliesToken, sourceVideoId, fromMusicVideo)

    private suspend fun loadForSingleVideo(
        videoId: String,
        fromMusicVideo: Boolean,
    ): TrackCommentsPage? {
        val watch = client.fetchWatch(videoId)
        val token = TrackCommentsParser.startToken(watch) ?: return null
        val pageJson = client.fetchContinuation(token)
        return TrackCommentsParser.page(
            response = pageJson,
            sourceVideoId = videoId,
            fromMusicVideo = fromMusicVideo,
        )
    }

    private suspend fun <T> attempt(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}

/**
 * Lazy, read-only YouTube comments repository for the player.
 * Never fetches comments until explicitly requested by the Comments sheet.
 */
object TrackCommentsRepository {
    private const val MAX_CACHE_ENTRIES = 40
    private val cache = ConcurrentHashMap<String, TrackCommentsPage>()
    private val engagementCache = ConcurrentHashMap<String, TrackEngagementSummary>()

    private val defaultLoader = TrackCommentsLoader(
        client = InnertubeTrackCommentsClient,
    )

    fun isValidYouTubeVideoId(videoId: String): Boolean = YOUTUBE_VIDEO_ID_REGEX.matches(videoId)

    /** Returns an already-loaded first page for [videoId] without triggering any network call. */
    fun cachedPage(videoId: String): TrackCommentsPage? = cache[videoId]

    /** Returns a compact formatted count only if comments or engagement were already loaded for [videoId]. */
    fun cachedCount(videoId: String): String? =
        formatCompactCommentCount(cache[videoId]?.total) ?: engagementCache[videoId]?.commentsCount

    /** Returns cached engagement counts (comments & likes) without triggering any network call. */
    fun cachedEngagement(videoId: String): TrackEngagementSummary? {
        val pageCount = formatCompactCommentCount(cache[videoId]?.total)
        val cached = engagementCache[videoId]
        return when {
            cached != null && pageCount != null -> cached.copy(commentsCount = pageCount)
            cached != null -> cached
            pageCount != null -> TrackEngagementSummary(commentsCount = pageCount)
            else -> null
        }
    }

    /**
     * Fetches lightweight watch-level engagement counts (like count + comment count) for [song]
     * in a single `next` request, falling back to the song's music video for comment counts when
     * official audio comments are disabled.
     */
    suspend fun prefetchEngagement(song: Song): TrackEngagementSummary? = withContext(Dispatchers.IO) {
        if (song.localUri != null || !isValidYouTubeVideoId(song.videoId)) return@withContext null
        engagementCache[song.videoId]?.let { existing ->
            val pageCount = formatCompactCommentCount(cache[song.videoId]?.total)
            return@withContext if (pageCount != null) existing.copy(commentsCount = pageCount) else existing
        }
        val watch = try {
            InnertubeTrackCommentsClient.fetchWatch(song.videoId)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return@withContext null
        }
        var likesCount = TrackCommentsParser.watchLikeCount(watch)
        var commentsCount = TrackCommentsParser.watchCommentCount(watch)
            ?: formatCompactCommentCount(cache[song.videoId]?.total)

        if (commentsCount == null && TrackCommentsParser.startToken(watch) == null && !song.isVideo) {
            val fallbackId = YtMusicRepository.cachedVideoVersion(song.videoId)?.videoId
                ?: runCatching { YtMusicRepository.resolveVideo(song)?.videoId }
                    .onFailure { if (it is CancellationException) throw it }
                    .getOrNull()
            if (fallbackId != null && isValidYouTubeVideoId(fallbackId) && fallbackId != song.videoId) {
                val fallbackWatch = try {
                    InnertubeTrackCommentsClient.fetchWatch(fallbackId)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                if (fallbackWatch != null) {
                    commentsCount = TrackCommentsParser.watchCommentCount(fallbackWatch)
                    if (likesCount == null) {
                        likesCount = TrackCommentsParser.watchLikeCount(fallbackWatch)
                    }
                }
            }
        }

        val summary = TrackEngagementSummary(
            commentsCount = commentsCount,
            likesCount = likesCount,
        )
        putEngagementCache(song.videoId, summary)
        summary
    }

    /**
     * Loads the first page of Top Comments for [song], falling back to its cached or resolved
     * music video if official audio comments are disabled.
     */
    suspend fun loadFirstPage(
        song: Song,
        forceRefresh: Boolean = false,
    ): TrackCommentResult = withContext(Dispatchers.IO) {
        if (song.localUri != null || !isValidYouTubeVideoId(song.videoId)) {
            return@withContext TrackCommentResult.CommentsOff(sourceVideoId = song.videoId)
        }
        if (!forceRefresh) {
            cache[song.videoId]?.let { cached ->
                return@withContext TrackCommentResult.Loaded(cached)
            }
        }
        val explicitFallback = if (!song.isVideo) {
            YtMusicRepository.cachedVideoVersion(song.videoId)?.videoId
        } else {
            null
        }
        val loader = if (!song.isVideo && explicitFallback == null) {
            TrackCommentsLoader(
                client = InnertubeTrackCommentsClient,
                resolveFallbackVideoId = {
                    YtMusicRepository.resolveVideo(song)?.videoId
                },
            )
        } else {
            defaultLoader
        }
        val result = loader.loadFirstPage(
            videoId = song.videoId,
            explicitFallbackVideoId = explicitFallback,
        )
        if (result is TrackCommentResult.Loaded) {
            putCache(song.videoId, result.page)
        }
        result
    }

    /** Loads the next page of Top Comments using [continuation]. */
    suspend fun loadMore(
        trackVideoId: String,
        continuation: String,
        sourceVideoId: String,
        fromMusicVideo: Boolean,
    ): Result<TrackCommentsPage> = withContext(Dispatchers.IO) {
        defaultLoader.loadMore(
            continuation = continuation,
            sourceVideoId = sourceVideoId,
            fromMusicVideo = fromMusicVideo,
        ).onSuccess { next ->
            val existing = cache[trackVideoId]
            if (existing != null && existing.sourceVideoId == sourceVideoId) {
                putCache(
                    trackVideoId,
                    existing.copy(
                        comments = (existing.comments + next.comments).distinctBy { it.id },
                        continuation = next.continuation,
                    ),
                )
            }
        }
    }

    /** Loads a page of replies for a comment's [repliesToken]. */
    suspend fun loadReplies(
        repliesToken: String,
        sourceVideoId: String,
        fromMusicVideo: Boolean,
    ): Result<TrackCommentsPage> = withContext(Dispatchers.IO) {
        defaultLoader.loadReplies(
            repliesToken = repliesToken,
            sourceVideoId = sourceVideoId,
            fromMusicVideo = fromMusicVideo,
        )
    }

    private fun putCache(key: String, page: TrackCommentsPage) {
        if (cache.size >= MAX_CACHE_ENTRIES && !cache.containsKey(key)) {
            cache.keys.firstOrNull()?.let { cache.remove(it) }
        }
        cache[key] = page
        val formattedTotal = formatCompactCommentCount(page.total)
        if (formattedTotal != null) {
            val existing = engagementCache[key]
            putEngagementCache(
                key,
                existing?.copy(commentsCount = formattedTotal)
                    ?: TrackEngagementSummary(commentsCount = formattedTotal),
            )
        }
    }

    private fun putEngagementCache(key: String, summary: TrackEngagementSummary) {
        if (engagementCache.size >= MAX_CACHE_ENTRIES && !engagementCache.containsKey(key)) {
            engagementCache.keys.firstOrNull()?.let { engagementCache.remove(it) }
        }
        engagementCache[key] = summary
    }
}
