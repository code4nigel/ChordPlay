package com.music.bitchord.data.audiobooks

import android.util.Log
import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

data class AudiobookSummary(
    val id: String,
    val title: String,
    val author: String,
    val runtime: String = "",
) {
    val coverUrl: String get() = LibriVox.coverOf(id)
}

data class AudiobookChapter(
    val fileName: String,
    val title: String,
    val durationSec: Int?,
)

data class Audiobook(
    val id: String,
    val title: String,
    val author: String,
    val description: String,
    val runtime: String,
    val language: String,
    val chapters: List<AudiobookChapter>,
) {
    val coverUrl: String get() = LibriVox.coverOf(id)
    val summary: AudiobookSummary get() = AudiobookSummary(id, title, author, runtime)

    fun tracks(): List<Song> = chapters.map { chapter ->
        Song(
            videoId = LibriVox.trackIdOf(id, chapter.fileName),
            title = chapter.title,
            artist = author.ifBlank { "LibriVox" },
            thumbnailUrl = coverUrl,
            durationText = formatDuration(chapter.durationSec),
            albumId = "${LibriVox.ID}:$id",
            albumName = title,
            playbackSource = title,
            playbackSourceType = PlaybackSourceType.BROWSE,
            playbackSourceId = "${LibriVox.ID}:$id",
            isAudiobook = true,
        )
    }

    private fun formatDuration(sec: Int?): String? {
        if (sec == null || sec <= 0) return null
        val h = sec / 3600
        val m = (sec % 3600) / 60
        val s = sec % 60
        return if (h > 0) {
            String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.ROOT, "%d:%02d", m, s)
        }
    }
}

data class AudiobookPage(val books: List<AudiobookSummary>, val hasMore: Boolean)

/**
 * LibriVox public-domain audiobooks hosted on archive.org.
 */
object LibriVox {
    const val ID = "librivox"
    private const val PREFIX = "librivox:"
    private const val TAG = "ChordPlayLibriVox"
    private const val ARCHIVE = "https://archive.org"
    const val PAGE_SIZE = 30

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    suspend fun search(query: String, page: Int = 1): AudiobookPage {
        val url = "$ARCHIVE/advancedsearch.php".toHttpUrl().newBuilder()
            .addQueryParameter("q", searchQuery(query))
            .apply { listOf("identifier", "title", "creator", "runtime").forEach { addQueryParameter("fl[]", it) } }
            .addQueryParameter("sort[]", "downloads desc")
            .addQueryParameter("rows", PAGE_SIZE.toString())
            .addQueryParameter("page", page.coerceAtLeast(1).toString())
            .addQueryParameter("output", "json")
            .build()
        val body = get(url) ?: throw java.io.IOException("LibriVox could not be reached.")
        return parseSearch(body, page)
    }

    suspend fun book(id: String): Audiobook? {
        if (!isItemId(id)) return null
        val body = get("$ARCHIVE/metadata/$id".toHttpUrl())
            ?: throw java.io.IOException("LibriVox could not be reached.")
        return parseBook(id, body)
    }

    fun isChapterId(videoId: String?): Boolean = chapterOf(videoId) != null

    fun streamUrlForVideoId(videoId: String): String? {
        val (item, file) = chapterOf(videoId) ?: return null
        return streamUrl(item, file)
    }

    fun coverOf(id: String): String = "$ARCHIVE/services/img/$id"

    fun trackIdOf(item: String, fileName: String): String = "$PREFIX$item/$fileName"

    fun chapterOf(videoId: String?): Pair<String, String>? {
        if (videoId == null || !videoId.startsWith(PREFIX)) return null
        return splitTrackId(videoId.removePrefix(PREFIX))
    }

    internal fun splitTrackId(trackId: String): Pair<String, String>? {
        val item = trackId.substringBefore('/', "")
        val file = trackId.substringAfter('/', "")
        if (!isItemId(item) || !isChapterFile(file)) return null
        return item to file
    }

    internal fun streamUrl(item: String, file: String): String =
        "$ARCHIVE/download/".toHttpUrl().newBuilder().addPathSegment(item).addPathSegments(file).build().toString()

    private val ITEM_ID = Regex("[A-Za-z0-9._-]+")
    private fun isItemId(id: String) =
        id.isNotEmpty() && id.length <= 120 && ITEM_ID.matches(id) && id != "." && id != ".."

    private fun isChapterFile(file: String) =
        file.isNotBlank() && file.endsWith(".mp3", ignoreCase = true) &&
            file.split('/').none { it.isEmpty() || it == "." || it == ".." }

    internal fun searchQuery(query: String): String {
        val words = query.lowercase(Locale.ROOT)
            .split(Regex("[^\\p{L}\\p{N}']+"))
            .map { it.trim('\'') }
            .filter { it.isNotEmpty() }
            .take(8)
        val base = "collection:librivoxaudio AND mediatype:audio"
        if (words.isEmpty()) return base
        val all = words.joinToString(" AND ")
        return "$base AND (title:($all) OR creator:($all))"
    }

    internal fun parseSearch(body: String, page: Int): AudiobookPage {
        val response = JSONObject(body).optJSONObject("response") ?: return AudiobookPage(emptyList(), false)
        val docs = response.optJSONArray("docs") ?: JSONArray()
        val books = (0 until docs.length()).mapNotNull { i ->
            val doc = docs.optJSONObject(i) ?: return@mapNotNull null
            val id = doc.optString("identifier").takeIf(::isItemId) ?: return@mapNotNull null
            val title = text(doc.opt("title")).ifBlank { return@mapNotNull null }
            AudiobookSummary(id, cleanTitle(title), text(doc.opt("creator")), text(doc.opt("runtime")))
        }
        val found = response.optInt("numFound", 0)
        return AudiobookPage(books, page * PAGE_SIZE < found)
    }

    internal fun parseBook(id: String, body: String): Audiobook? {
        val root = JSONObject(body)
        val meta = root.optJSONObject("metadata") ?: return null
        val files = root.optJSONArray("files") ?: return null
        val mp3s = (0 until files.length()).mapNotNull { files.optJSONObject(it) }
            .filter { it.optString("name").endsWith(".mp3", ignoreCase = true) && isChapterFile(it.optString("name")) }
        val chosen = FORMAT_PREFERENCE.firstNotNullOfOrNull { format ->
            mp3s.filter { it.optString("format").equals(format, ignoreCase = true) }.takeIf { it.isNotEmpty() }
        } ?: mp3s
        val chapters = chosen
            .sortedWith(compareBy<JSONObject>({ trackNumber(it.optString("track")) ?: Int.MAX_VALUE }, { it.optString("name") }))
            .map { file ->
                val name = file.optString("name")
                AudiobookChapter(
                    fileName = name,
                    title = text(file.opt("title")).ifBlank {
                        name.substringAfterLast('/').removeSuffix(".mp3").removeSuffix("_64kb")
                    },
                    durationSec = parseLength(file.optString("length")),
                )
            }
        if (chapters.isEmpty()) return null
        return Audiobook(
            id = id,
            title = cleanTitle(text(meta.opt("title")).ifBlank { id }),
            author = text(meta.opt("creator")),
            description = plainText(text(meta.opt("description"))),
            runtime = text(meta.opt("runtime")),
            language = text(meta.opt("language")),
            chapters = chapters,
        )
    }

    private val FORMAT_PREFERENCE = listOf("VBR MP3", "128Kbps MP3", "64Kbps MP3")

    internal fun trackNumber(track: String): Int? = track.substringBefore('/').trim().toIntOrNull()

    internal fun parseLength(length: String): Int? {
        val value = length.trim().ifEmpty { return null }
        if (':' !in value) return value.toDoubleOrNull()?.takeIf { it > 0 }?.toInt()
        val parts = value.split(':').map { it.trim().toDoubleOrNull() ?: return null }
        if (parts.size > 3) return null
        return parts.fold(0.0) { total, part -> total * 60 + part }.toInt().takeIf { it > 0 }
    }

    private fun cleanTitle(title: String): String =
        title.replace(Regex("\\s*\\((?:LibriVox|Librivox)[^)]*\\)\\s*$"), "").trim()

    private fun text(value: Any?): String = when (value) {
        is JSONArray -> (0 until value.length()).map { value.optString(it) }.filter(String::isNotBlank).joinToString(", ")
        null, JSONObject.NULL -> ""
        else -> value.toString()
    }.trim()

    internal fun plainText(html: String): String = html
        .replace(Regex("(?i)<br\\s*/?>|</p>"), "\n")
        .replace(Regex("<[^>]+>"), "")
        .replace("&nbsp;", " ").replace("&quot;", "\"").replace("&#039;", "'").replace("&apos;", "'")
        .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
        .lines().joinToString("\n") { it.trim() }
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()

    private suspend fun get(url: HttpUrl): String? = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("Accept", "application/json").build()
        runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "HTTP ${response.code}")
                    null
                } else {
                    response.body?.string()
                }
            }
        }.onFailure { Log.w(TAG, "request: ${it.javaClass.simpleName}") }.getOrNull()
    }
}
