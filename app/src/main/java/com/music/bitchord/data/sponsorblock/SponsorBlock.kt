package com.music.bitchord.data.sponsorblock

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import java.net.URLEncoder
import java.security.MessageDigest

/**
 * SponsorBlock's shapes and pure parsing/planning helpers.
 * A read-only client of the SponsorBlock community's data
 * (https://sponsor.ajay.app, https://github.com/ajayyy/SponsorBlock): ChordPlay
 * never submits, votes, or sends a user id, and queries by a 5-char SHA-256
 * hash prefix of the video id only, never the id itself.
 */
object SponsorBlock {
    const val API = "https://sponsor.ajay.app/api"
    const val SITE = "https://sponsor.ajay.app"
    const val REPO = "https://github.com/ajayyy/SponsorBlock"

    /** The data's licence (the API and database): CC BY-NC-SA 4.0, with attribution. */
    const val LICENSE_URL = "https://creativecommons.org/licenses/by-nc-sa/4.0/"

    /** 5-char SHA-256 hash prefix per SponsorBlock privacy API recommendations. */
    const val HASH_PREFIX_LENGTH = 5

    /** Segments shorter than this are ignored to avoid jarring micro-skips. */
    const val MIN_SEGMENT_MS = 1_000L

    /** Adjacent segments closer than this are merged into one continuous skip. */
    const val MERGE_GAP_MS = 500L

    /** Maximum difference between playing audio duration and SponsorBlock videoDuration. */
    const val LENGTH_SLACK_MS = 3_000L

    enum class SkipMode(val key: String) {
        AUTO_SKIP("auto_skip"),
        MANUAL_SKIP("manual_skip"),
        ;

        companion object {
            fun of(key: String?): SkipMode =
                entries.firstOrNull { it.key == key } ?: AUTO_SKIP
        }
    }

    /** Supported SponsorBlock categories in UI display order, with sensible music defaults. */
    enum class Category(val key: String, val onByDefault: Boolean) {
        MUSIC_OFFTOPIC("music_offtopic", true),
        SPONSOR("sponsor", true),
        SELFPROMO("selfpromo", true),
        INTERACTION("interaction", true),
        INTRO("intro", false),
        OUTRO("outro", false),
        PREVIEW("preview", false),
        FILLER("filler", false),
        ;

        companion object {
            fun of(key: String): Category? = entries.firstOrNull { it.key == key }
            val defaultKeys: Set<String> = entries.filter { it.onByDefault }.map { it.key }.toSet()
        }
    }

    @Serializable
    data class Segment(
        val startMs: Long,
        val endMs: Long,
        val category: String,
        val uuid: String,
        /** Total duration of the video when marked; 0 when omitted by the API. */
        val videoMs: Long = 0L,
    ) {
        val lengthMs: Long get() = endMs - startMs
    }

    val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

    /** First [HASH_PREFIX_LENGTH] hex characters of SHA-256 of [videoId]. */
    fun hashPrefix(videoId: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(videoId.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(HASH_PREFIX_LENGTH)
    }

    /** Privacy-preserving hash-prefix lookup URL for skip segments. */
    fun lookupUrl(videoId: String, categories: Collection<String>): String =
        lookupUrlForPrefix(hashPrefix(videoId), categories)

    fun lookupUrlForPrefix(prefix: String, categories: Collection<String>): String {
        val cats = categories.sorted().joinToString(",", "[", "]") { "\"$it\"" }
        return "$API/skipSegments/$prefix?categories=${enc(cats)}&actionTypes=${enc("[\"skip\"]")}"
    }

    /**
     * Parses every video returned in a hash-prefix bucket response so sibling
     * videos sharing the same 5-char prefix can be cached together.
     */
    fun parseAll(text: String, categories: Collection<String>): Map<String, List<Segment>> {
        val root = runCatching { json.parseToJsonElement(text) as? JsonArray }.getOrNull() ?: return emptyMap()
        val result = LinkedHashMap<String, List<Segment>>(root.size)
        for (element in root) {
            val entry = element as? JsonObject ?: continue
            val vid = entry.str("videoID")?.takeIf { it.isNotBlank() } ?: continue
            val list = entry["segments"] as? JsonArray ?: continue
            val parsed = list.mapNotNull { segEl ->
                val obj = segEl as? JsonObject ?: return@mapNotNull null
                val category = obj.str("category") ?: return@mapNotNull null
                if (category !in categories) return@mapNotNull null
                val action = obj.str("actionType")
                if (action != null && action != "skip") return@mapNotNull null
                val times = obj["segment"] as? JsonArray ?: return@mapNotNull null
                val start = (times.getOrNull(0) as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
                val end = (times.getOrNull(1) as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
                if (start < 0 || end <= start) return@mapNotNull null
                Segment(
                    startMs = (start * 1000).toLong(),
                    endMs = (end * 1000).toLong(),
                    category = category,
                    uuid = obj.str("UUID") ?: "$category@$start",
                    videoMs = ((obj["videoDuration"] as? JsonPrimitive)?.doubleOrNull ?: 0.0).let { (it * 1000).toLong() },
                )
            }
            result[vid] = parsed
        }
        return result
    }

    /** Segments listed in [text] for [videoId], filtered to [categories]. */
    fun parse(text: String, videoId: String, categories: Collection<String>): List<Segment> =
        parseAll(text, categories)[videoId].orEmpty()

    /**
     * Builds the skip plan for [enabled] categories: merges overlapping/nearby
     * segments within [MERGE_GAP_MS] and filters out segments shorter than [MIN_SEGMENT_MS].
     */
    fun plan(segments: List<Segment>, enabled: Collection<String>): List<Segment> {
        val sorted = segments.filter { it.category in enabled }.sortedBy { it.startMs }
        val merged = ArrayList<Segment>()
        for (s in sorted) {
            val last = merged.lastOrNull()
            if (last != null && s.startMs <= last.endMs + MERGE_GAP_MS) {
                if (s.endMs > last.endMs) merged[merged.lastIndex] = last.copy(endMs = s.endMs)
            } else {
                merged += s
            }
        }
        return merged.filter { it.lengthMs >= MIN_SEGMENT_MS }
    }

    /**
     * Guards against skipping at mismatched timestamps when an official audio track
     * has a different duration from the music video the segments were submitted on.
     */
    fun timingsMatch(parts: List<Segment>, playingMs: Long): Boolean {
        val lengths = parts.map { it.videoMs }.filter { it > 0 }
        if (lengths.isEmpty()) return true
        if (playingMs <= 0) return false
        return lengths.any { kotlin.math.abs(it - playingMs) <= LENGTH_SLACK_MS }
    }

    private fun JsonObject.str(name: String): String? =
        (this[name] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")
}
