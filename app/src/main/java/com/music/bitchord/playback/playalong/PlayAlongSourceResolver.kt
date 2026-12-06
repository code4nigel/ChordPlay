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
package com.music.bitchord.playback.playalong

import android.content.Context
import android.media.MediaDataSource
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import com.music.bitchord.data.Http
import com.music.bitchord.data.innertube.StreamResolver
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.isSpokenWord
import com.music.bitchord.data.playalong.UnsupportedSourceReason
import com.music.bitchord.download.Downloads
import com.music.bitchord.playback.AudioCache
import com.music.bitchord.playback.smart.AutomixAnalysisSource
import com.music.bitchord.playback.smart.LocalAudioSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.net.URI
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.coroutineContext

/** Detailed failure categories emitted by [PlayAlongSourceResolver] before or during resolution. */
enum class PlayAlongFailureReason {
    DURATION_EXCEEDED,
    STREAM_TOO_LARGE,
    NETWORK_ERROR,
    SOURCE_UNREADABLE,
    DECODE_FAILED,
    TIMED_OUT,
    NATIVE_UNAVAILABLE,
}

/** Provenance of a resolved Play Along audio source. */
enum class PlayAlongSourceOrigin {
    LOCAL_URI,
    AUDIO_CACHE,
    HTTP_TEMP_FILE,
}

/**
 * Seekable, closeable audio input for Play Along analysis.
 *
 * Owns cleanup of any opened [MediaDataSource] and any temporary file created during bounded HTTP resolution.
 */
class PlayAlongAudioSource(
    val origin: PlayAlongSourceOrigin,
    val label: String,
    val tempFile: File? = null,
    private val mediaDataSourceFactory: () -> MediaDataSource,
    private val onClose: () -> Unit = {},
) : Closeable {

    private val closed = AtomicBoolean(false)
    private val lock = Any()
    private val openedDataSources = ArrayList<MediaDataSource>(2)

    fun openMediaDataSource(): MediaDataSource {
        check(!closed.get()) { "PlayAlongAudioSource already closed: $label" }
        val dataSource = mediaDataSourceFactory()
        synchronized(lock) {
            if (closed.get()) {
                runCatching { dataSource.close() }
                throw IllegalStateException("PlayAlongAudioSource closed while opening: $label")
            }
            openedDataSources.add(dataSource)
        }
        return dataSource
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        val toClose = synchronized(lock) {
            openedDataSources.toList().also { openedDataSources.clear() }
        }
        toClose.forEach { ds -> runCatching { ds.close() } }
        runCatching { onClose() }
        tempFile?.let { file ->
            runCatching {
                if (file.exists()) file.delete()
            }
        }
    }
}

/** Result of resolving a [Song] into a seekable [PlayAlongAudioSource] or an honest guardrail rejection. */
sealed interface PlayAlongSourceOutcome {
    data class Resolved(val source: PlayAlongAudioSource) : PlayAlongSourceOutcome
    data class UnsupportedSource(
        val reason: UnsupportedSourceReason,
        val detail: String? = null,
    ) : PlayAlongSourceOutcome
    data class UnsupportedFormat(
        val fileName: String? = null,
        val mimeType: String? = null,
    ) : PlayAlongSourceOutcome
    data class Failed(
        val reason: PlayAlongFailureReason,
        val message: String,
    ) : PlayAlongSourceOutcome
}

/** Abstraction over local `file://` / `content://` / downloaded files for unit testability without Robolectric. */
interface LocalSourceGateway {
    fun downloadedUriFor(videoId: String): String?
    fun probeMimeType(uriString: String): String?
    fun openLocalUri(uriString: String): PlayAlongAudioSource?
    fun openFile(file: File): PlayAlongAudioSource?
}

/** Abstraction over ChordPlay's complete on-disk playback cache. */
interface AudioCacheGateway {
    fun openCompleteCached(videoId: String): PlayAlongAudioSource?
}

/** Abstraction over YouTube / source stream URL resolution. */
fun interface StreamUrlGateway {
    suspend fun resolveStreamUrl(videoId: String): String?
}

/**
 * Resolves Play Along audio sources in strict priority order:
 * 1. Local `file` / `content` URI (including downloaded tracks)
 * 2. Complete/usable [AudioCache] entry
 * 3. Bounded on-demand HTTP fetch (<= 25 MB into a private temp file deleted on close)
 *
 * Rejects live radio, spoken-word tracks, unsupported formats, and >15-minute tracks before
 * allocating decoders or spending bandwidth.
 */
class PlayAlongSourceResolver(
    private val localGateway: LocalSourceGateway,
    private val cacheGateway: AudioCacheGateway,
    private val streamUrlGateway: StreamUrlGateway,
    private val httpClient: OkHttpClient = Http.transportClient,
    private val tempDirProvider: () -> File,
    private val maxDurationMs: Long = MAX_TRACK_DURATION_MS,
    private val maxFetchBytes: Long = MAX_FETCH_BYTES,
    private val clockMs: () -> Long = System::currentTimeMillis,
) {

    constructor(context: Context) : this(
        localGateway = AndroidLocalSourceGateway(context.applicationContext),
        cacheGateway = AndroidAudioCacheGateway(),
        streamUrlGateway = AndroidStreamUrlGateway(),
        httpClient = Http.transportClient,
        tempDirProvider = { File(context.applicationContext.cacheDir, TEMP_DIR_NAME) },
    )

    suspend fun resolve(
        song: Song,
        durationMs: Long,
        isCancelled: () -> Boolean = { false },
    ): PlayAlongSourceOutcome {
        if (isCancelled()) throw CancellationException("Play Along resolution cancelled")

        // Early guardrail rejections before any I/O or network traffic.
        if (song.isLive) {
            return PlayAlongSourceOutcome.UnsupportedSource(UnsupportedSourceReason.LIVE_RADIO)
        }
        if (song.isSpokenWord) {
            return PlayAlongSourceOutcome.UnsupportedSource(UnsupportedSourceReason.SPOKEN_WORD)
        }
        val effectiveDurationMs = durationMs.takeIf { it > 0L } ?: parseDurationTextMs(song.durationText)
        if (effectiveDurationMs != null && effectiveDurationMs > maxDurationMs) {
            return PlayAlongSourceOutcome.Failed(
                reason = PlayAlongFailureReason.DURATION_EXCEEDED,
                message = "Track exceeds the 15-minute Play Along limit.",
            )
        }

        // Priority 1: Local filesystem path, explicit local/content URI, or verified download.
        resolveLocal(song)?.let { return it }

        if (isCancelled()) throw CancellationException("Play Along resolution cancelled")

        // Priority 2: Complete/usable entry in AudioCache (offline, zero extra mobile data).
        cacheGateway.openCompleteCached(song.videoId)?.let { cached ->
            return PlayAlongSourceOutcome.Resolved(cached)
        }

        if (isCancelled()) throw CancellationException("Play Along resolution cancelled")

        // Priority 3: Bounded on-demand HTTP fetch <= 25 MB into private temp file.
        return fetchBoundedHttp(song, isCancelled)
    }

    private fun resolveLocal(song: Song): PlayAlongSourceOutcome? {
        val localPath = song.localPath?.takeIf { it.isNotBlank() }
        val localUriCandidates = buildList {
            song.localUri?.takeIf { it.isNotBlank() }?.let(::add)
            if (song.videoId.startsWith("file://", ignoreCase = true) ||
                song.videoId.startsWith("content://", ignoreCase = true)
            ) {
                add(song.videoId)
            }
            localGateway.downloadedUriFor(song.videoId)?.takeIf { it.isNotBlank() }?.let(::add)
        }.distinct()

        var rejectedFormat: PlayAlongSourceOutcome.UnsupportedFormat? = null

        if (localPath != null) {
            val file = File(localPath)
            val formatError = validateFormat(fileName = file.name, mimeType = null)
            if (formatError != null) {
                rejectedFormat = formatError
            } else {
                localGateway.openFile(file)?.let { return PlayAlongSourceOutcome.Resolved(it) }
            }
        }

        for (uriString in localUriCandidates) {
            val fileName = extractFileName(uriString)
            val mimeType = localGateway.probeMimeType(uriString)
            val formatError = validateFormat(fileName = fileName, mimeType = mimeType)
            if (formatError != null) {
                if (rejectedFormat == null) rejectedFormat = formatError
                continue
            }
            localGateway.openLocalUri(uriString)?.let { return PlayAlongSourceOutcome.Resolved(it) }
        }

        if (rejectedFormat != null) return rejectedFormat
        if (song.isLocal) {
            return PlayAlongSourceOutcome.Failed(
                reason = PlayAlongFailureReason.SOURCE_UNREADABLE,
                message = "Could not open the local audio file.",
            )
        }
        return null
    }

    private suspend fun fetchBoundedHttp(
        song: Song,
        isCancelled: () -> Boolean,
    ): PlayAlongSourceOutcome = withContext(Dispatchers.IO) {
        pruneStaleTempFiles()

        val resolvedUrl = runCatching { streamUrlGateway.resolveStreamUrl(song.videoId) }
            .onFailure {
                if (it is CancellationException) throw it
                Log.w(TAG, "Stream resolution failed for ${song.videoId}", it)
            }
            .getOrNull()
        if (resolvedUrl.isNullOrBlank()) {
            return@withContext PlayAlongSourceOutcome.Failed(
                reason = PlayAlongFailureReason.NETWORK_ERROR,
                message = "Could not resolve audio stream.",
            )
        }
        if (isCancelled()) throw CancellationException("Play Along resolution cancelled")

        val request = Request.Builder().url(resolvedUrl).get().build()
        val call = httpClient.newCall(request)
        val completionHandle = coroutineContext[Job]?.invokeOnCompletion { cause ->
            if (cause != null) runCatching { call.cancel() }
        }

        var tempFile: File? = null
        var transferSucceeded = false
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext PlayAlongSourceOutcome.Failed(
                        reason = PlayAlongFailureReason.NETWORK_ERROR,
                        message = "Audio stream request failed (HTTP ${response.code}).",
                    )
                }
                val contentType = response.header("Content-Type")?.substringBefore(';')?.trim()
                if (contentType != null && !isAllowedNetworkMime(contentType)) {
                    return@withContext PlayAlongSourceOutcome.UnsupportedFormat(
                        fileName = extractFileName(resolvedUrl),
                        mimeType = contentType,
                    )
                }
                val contentLength = response.body.contentLength()
                if (contentLength > maxFetchBytes) {
                    return@withContext PlayAlongSourceOutcome.Failed(
                        reason = PlayAlongFailureReason.STREAM_TOO_LARGE,
                        message = "Audio stream exceeds the 25 MB analysis limit.",
                    )
                }

                val dir = tempDirProvider().apply { mkdirs() }
                val file = File.createTempFile(TEMP_FILE_PREFIX, ".tmp", dir)
                tempFile = file

                var totalBytes = 0L
                val buffer = ByteArray(16 * 1024)
                response.body.byteStream().use { input ->
                    FileOutputStream(file).use { output ->
                        while (true) {
                            coroutineContext.ensureActive()
                            if (isCancelled()) {
                                call.cancel()
                                throw CancellationException("Play Along download cancelled")
                            }
                            val read = input.read(buffer)
                            if (read < 0) break
                            if (read == 0) continue
                            totalBytes += read
                            if (totalBytes > maxFetchBytes) {
                                call.cancel()
                                return@withContext PlayAlongSourceOutcome.Failed(
                                    reason = PlayAlongFailureReason.STREAM_TOO_LARGE,
                                    message = "Audio stream exceeds the 25 MB analysis limit.",
                                )
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                }

                if (totalBytes <= 0L) {
                    return@withContext PlayAlongSourceOutcome.Failed(
                        reason = PlayAlongFailureReason.NETWORK_ERROR,
                        message = "Audio stream returned no data.",
                    )
                }

                transferSucceeded = true
                return@withContext PlayAlongSourceOutcome.Resolved(
                    PlayAlongAudioSource(
                        origin = PlayAlongSourceOrigin.HTTP_TEMP_FILE,
                        label = "http:${song.videoId}",
                        tempFile = file,
                        mediaDataSourceFactory = { FileMediaDataSource(file) },
                    ),
                )
            }
        } catch (cancelled: CancellationException) {
            runCatching { call.cancel() }
            throw cancelled
        } catch (error: IOException) {
            if (isCancelled()) throw CancellationException("Play Along download cancelled", error)
            Log.w(TAG, "HTTP fetch failed for ${song.videoId}", error)
            return@withContext PlayAlongSourceOutcome.Failed(
                reason = PlayAlongFailureReason.NETWORK_ERROR,
                message = error.localizedMessage ?: "Audio stream download failed.",
            )
        } finally {
            completionHandle?.dispose()
            if (!transferSucceeded) {
                tempFile?.let { file ->
                    runCatching { if (file.exists()) file.delete() }
                }
            }
        }
    }

    private fun pruneStaleTempFiles() {
        val dir = runCatching { tempDirProvider() }.getOrNull() ?: return
        if (!dir.isDirectory) return
        val cutoff = clockMs() - STALE_TEMP_AGE_MS
        dir.listFiles { _, name -> name.startsWith(TEMP_FILE_PREFIX) && name.endsWith(".tmp") }
            ?.forEach { file ->
                if (file.lastModified() in 1L until cutoff) {
                    runCatching { file.delete() }
                }
            }
    }

    companion object {
        private const val TAG = "PlayAlongSourceResolver"

        const val MAX_TRACK_DURATION_MS = 15L * 60L * 1000L
        const val MAX_FETCH_BYTES = 25L * 1024L * 1024L
        const val TEMP_DIR_NAME = "playalong_tmp"
        private const val TEMP_FILE_PREFIX = "playalong_"
        private const val STALE_TEMP_AGE_MS = 60L * 60L * 1000L

        val SUPPORTED_EXTENSIONS = setOf(
            "mp3", "flac", "m4a", "wav", "ogg", "oga", "aac", "opus", "mka", "webm", "mp4",
        )

        internal fun parseDurationTextMs(text: String?): Long? {
            val trimmed = text?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val parts = trimmed.split(':')
            if (parts.size !in 2..3) return null
            val nums = parts.map { it.toLongOrNull() ?: return null }
            if (nums.any { it < 0L }) return null
            val seconds = when (nums.size) {
                2 -> nums[0] * 60L + nums[1]
                3 -> nums[0] * 3600L + nums[1] * 60L + nums[2]
                else -> return null
            }
            return seconds * 1000L
        }

        internal fun validateFormat(
            fileName: String?,
            mimeType: String?,
        ): PlayAlongSourceOutcome.UnsupportedFormat? {
            val normalizedMime = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)
            val ext = fileName
                ?.substringAfterLast('/', fileName)
                ?.substringBefore('?')
                ?.substringAfterLast('.', "")
                ?.lowercase(Locale.ROOT)
                .orEmpty()

            val mimeAllowed = normalizedMime == null ||
                normalizedMime.startsWith("audio/") ||
                normalizedMime == "application/ogg" ||
                normalizedMime == "application/octet-stream" ||
                normalizedMime == "video/mp4" ||
                normalizedMime == "video/webm"
            val extAllowed = ext.isEmpty() || ext in SUPPORTED_EXTENSIONS

            if (!mimeAllowed && ext !in SUPPORTED_EXTENSIONS) {
                return PlayAlongSourceOutcome.UnsupportedFormat(fileName = fileName, mimeType = normalizedMime)
            }
            if (!extAllowed && (normalizedMime == null || normalizedMime == "application/octet-stream")) {
                return PlayAlongSourceOutcome.UnsupportedFormat(fileName = fileName, mimeType = normalizedMime)
            }
            return null
        }

        private fun isAllowedNetworkMime(mimeType: String): Boolean {
            val lower = mimeType.lowercase(Locale.ROOT)
            return lower.startsWith("audio/") ||
                lower == "application/ogg" ||
                lower == "application/octet-stream" ||
                lower == "binary/octet-stream" ||
                lower == "video/mp4" ||
                lower == "video/webm"
        }

        private fun extractFileName(uriOrPath: String): String? {
            val clean = uriOrPath.substringBefore('?').substringBefore('#')
            return clean.substringAfterLast('/').takeIf { it.isNotBlank() }
        }
    }
}

/** Seekable [MediaDataSource] over a local or temporary [File] using synchronized random-access I/O. */
internal class FileMediaDataSource(file: File) : MediaDataSource() {
    private val raf = RandomAccessFile(file, "r")
    private val length = raf.length()
    private val ioLock = Any()

    override fun getSize(): Long = length

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (position < 0L || position >= length) return -1
        if (size <= 0) return 0
        val toRead = minOf(size.toLong(), length - position).toInt()
        return synchronized(ioLock) {
            raf.seek(position)
            val read = raf.read(buffer, offset, toRead)
            if (read <= 0) -1 else read
        }
    }

    override fun close() {
        runCatching {
            synchronized(ioLock) { raf.close() }
        }
    }
}

private class AndroidLocalSourceGateway(
    private val appContext: Context,
) : LocalSourceGateway {

    override fun downloadedUriFor(videoId: String): String? =
        runCatching { Downloads.verifiedSavedUri(videoId) }.getOrNull()

    override fun probeMimeType(uriString: String): String? {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        if (!uri.scheme.equals("content", ignoreCase = true)) return null
        return runCatching { appContext.contentResolver.getType(uri) }.getOrNull()
    }

    override fun openLocalUri(uriString: String): PlayAlongAudioSource? {
        if (uriString.startsWith("file://", ignoreCase = true)) {
            val file = runCatching { File(URI(uriString)) }.getOrNull()
            if (file != null) return openFile(file)
        }
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        val probe = LocalAudioSource.open(appContext.contentResolver, uri) ?: return null
        runCatching { probe.close() }
        return PlayAlongAudioSource(
            origin = PlayAlongSourceOrigin.LOCAL_URI,
            label = uriString,
            mediaDataSourceFactory = {
                LocalAudioSource.open(appContext.contentResolver, uri)
                    ?: throw IOException("Unable to reopen local URI: $uriString")
            },
        )
    }

    override fun openFile(file: File): PlayAlongAudioSource? {
        if (!file.isFile || !file.canRead() || file.length() <= 0L) return null
        return PlayAlongAudioSource(
            origin = PlayAlongSourceOrigin.LOCAL_URI,
            label = file.absolutePath,
            mediaDataSourceFactory = { FileMediaDataSource(file) },
        )
    }
}

@OptIn(UnstableApi::class)
private class AndroidAudioCacheGateway : AudioCacheGateway {
    override fun openCompleteCached(videoId: String): PlayAlongAudioSource? {
        if (videoId.isBlank()) return null
        val uri = if (videoId.startsWith("bitchord://", ignoreCase = true)) {
            Uri.parse(videoId)
        } else {
            Uri.parse("bitchord://watch?v=$videoId")
        }
        val canonicalId = uri.getQueryParameter("v") ?: videoId
        val complete = AudioCache.renditionsOf(uri).filter { it.isComplete }
        if (complete.isEmpty()) return null
        val chosen = complete.firstOrNull {
            AutomixAnalysisSource.isCanonicalYouTubeRendition(canonicalId, it.key)
        } ?: complete.first()

        return PlayAlongAudioSource(
            origin = PlayAlongSourceOrigin.AUDIO_CACHE,
            label = "cache:${chosen.key}",
            mediaDataSourceFactory = { AudioCache.renditionDataSource(uri, chosen) },
        )
    }
}

private class AndroidStreamUrlGateway : StreamUrlGateway {
    override suspend fun resolveStreamUrl(videoId: String): String? {
        if (videoId.isBlank()) return null
        return StreamResolver.resolve(videoId)
    }
}
