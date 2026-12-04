package com.music.bitchord.data.audiobooks

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class AudiobookBookmark(
    val book: AudiobookSummary,
    val fileName: String,
    val positionMs: Long,
    val updatedAt: Long,
)

/**
 * Persists resume chapter + playback position for LibriVox audiobooks.
 */
object AudiobookProgress {
    private const val PREFS = "chordplay_audiobooks"
    private const val KEY = "bookmarks"
    private const val MAX_BOOKS = 30

    private val mutableBookmarks = MutableStateFlow<List<AudiobookBookmark>>(emptyList())
    private var appContext: Context? = null
    private var loaded = false

    fun init(context: Context) {
        appContext = context.applicationContext
        load(appContext!!)
    }

    fun bookmarks(context: Context? = appContext): StateFlow<List<AudiobookBookmark>> {
        val ctx = context ?: appContext
        if (ctx != null) load(ctx)
        return mutableBookmarks.asStateFlow()
    }

    fun of(context: Context? = appContext, bookId: String): AudiobookBookmark? {
        val ctx = context ?: appContext
        if (ctx != null) load(ctx)
        return mutableBookmarks.value.firstOrNull { it.book.id == bookId }
    }

    fun start(context: Context? = appContext, book: AudiobookSummary, fileName: String, positionMs: Long = 0L) {
        val ctx = context ?: appContext ?: return
        load(ctx)
        save(ctx, AudiobookBookmark(book, fileName, positionMs, System.currentTimeMillis()))
    }

    fun record(context: Context? = appContext, videoId: String, positionMs: Long) {
        val (bookId, file) = LibriVox.chapterOf(videoId) ?: return
        val ctx = context ?: appContext ?: return
        load(ctx)
        val known = mutableBookmarks.value.firstOrNull { it.book.id == bookId } ?: return
        if (known.fileName == file && kotlin.math.abs(known.positionMs - positionMs) < 1_000L) return
        save(ctx, known.copy(fileName = file, positionMs = positionMs.coerceAtLeast(0L), updatedAt = System.currentTimeMillis()))
    }

    fun forget(context: Context? = appContext, bookId: String) {
        val ctx = context ?: appContext ?: return
        load(ctx)
        mutableBookmarks.value = mutableBookmarks.value.filterNot { it.book.id == bookId }
        write(ctx)
    }

    private fun save(context: Context, bookmark: AudiobookBookmark) {
        mutableBookmarks.value = (listOf(bookmark) + mutableBookmarks.value.filterNot { it.book.id == bookmark.book.id })
            .take(MAX_BOOKS)
        write(context)
    }

    @Synchronized
    private fun load(context: Context) {
        if (loaded) return
        loaded = true
        val raw = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return
        mutableBookmarks.value = runCatching { decode(raw) }.getOrDefault(emptyList())
    }

    private fun write(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY, encode(mutableBookmarks.value)).apply()
    }

    internal fun encode(bookmarks: List<AudiobookBookmark>): String = JSONArray().apply {
        bookmarks.forEach { mark ->
            put(
                JSONObject()
                    .put("id", mark.book.id)
                    .put("title", mark.book.title)
                    .put("author", mark.book.author)
                    .put("runtime", mark.book.runtime)
                    .put("file", mark.fileName)
                    .put("position", mark.positionMs)
                    .put("at", mark.updatedAt),
            )
        }
    }.toString()

    internal fun decode(raw: String): List<AudiobookBookmark> {
        val array = JSONArray(raw)
        return (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id").ifBlank { return@mapNotNull null }
            val file = o.optString("file").ifBlank { return@mapNotNull null }
            AudiobookBookmark(
                AudiobookSummary(id, o.optString("title"), o.optString("author"), o.optString("runtime")),
                file,
                o.optLong("position"),
                o.optLong("at"),
            )
        }
    }
}
