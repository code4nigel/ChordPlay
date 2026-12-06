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

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.playalong.ChordAnalysisState
import com.music.bitchord.playback.playalong.AndroidChordTimelineSource
import com.music.bitchord.ui.player.AudioImportUiState
import com.music.bitchord.ui.player.PlayerPlatform
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

/**
 * Handles Android `ACTION_SEND` (audio MIME), `ACTION_VIEW` (audio MIME), and document picker URIs
 * for Play Along without mixing web URL playback into local audio chord analysis.
 */
object AudioImportLink {

    private const val EXTRA_CONSUMED = "bitchord.audioImportConsumed"
    private const val IMPORTS_DIR = "playalong_imports"
    private const val MAX_CACHED_IMPORTS = 10

    private val SUPPORTED_EXTENSIONS = setOf(
        "mp3", "flac", "m4a", "wav", "ogg", "oga", "aac", "opus", "mka", "webm", "mp4",
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null
    private var lastUri: Uri? = null

    private val _state = MutableStateFlow<AudioImportUiState?>(null)
    val state: StateFlow<AudioImportUiState?> = _state.asStateFlow()

    /**
     * Reads an incoming share/view intent after [MusicLink.consume].
     * Returns true when this intent targets Audio Import / unsupported URL notice.
     */
    fun consume(context: Context, intent: Intent?): Boolean {
        if (intent == null || intent.getBooleanExtra(EXTRA_CONSUMED, false)) return false
        val appContext = context.applicationContext
        val action = intent.action
        val mime = intent.type?.lowercase(Locale.ROOT)

        when (action) {
            Intent.ACTION_SEND -> {
                val streamUri = readStreamExtra(intent)
                if (streamUri != null) {
                    intent.putExtra(EXTRA_CONSUMED, true)
                    if (mime != null && !mime.startsWith("audio/") && mime != "application/ogg") {
                        val name = resolveDisplayName(appContext, streamUri)
                        _state.value = AudioImportUiState.UnsupportedFormat(name, mime)
                    } else {
                        importUri(appContext, streamUri)
                    }
                    return true
                }
                val text = intent.getStringExtra(Intent.EXTRA_TEXT)
                val sharedUrl = text?.let(::extractWebUrl)
                if (sharedUrl != null) {
                    intent.putExtra(EXTRA_CONSUMED, true)
                    _state.value = AudioImportUiState.UnsupportedSource(sourceLabel = sharedUrl)
                    return true
                }
            }

            Intent.ACTION_VIEW -> {
                val data = intent.data ?: return false
                val scheme = data.scheme?.lowercase(Locale.ROOT)
                val isLocalScheme = scheme == "content" || scheme == "file"
                val isAudioMime = mime?.startsWith("audio/") == true || mime == "application/ogg"
                if (isLocalScheme || isAudioMime) {
                    intent.putExtra(EXTRA_CONSUMED, true)
                    importUri(appContext, data)
                    return true
                }
            }
        }
        return false
    }

    /** Copies [uri] safely into private cache, extracts metadata & embedded art, and prepares Play Along. */
    fun importUri(context: Context, uri: Uri) {
        val appContext = context.applicationContext
        lastUri = uri
        activeJob?.cancel()

        val initialName = resolveDisplayName(appContext, uri)
        _state.value = AudioImportUiState.Preparing(initialName)

        activeJob = scope.launch {
            val fileName = resolveDisplayName(appContext, uri) ?: "audio"
            val mimeType = runCatching { appContext.contentResolver.getType(uri) }.getOrNull()
            val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
            val mimeAllowed = mimeType == null ||
                mimeType.startsWith("audio/") ||
                mimeType == "application/ogg" ||
                mimeType == "application/octet-stream"
            val extAllowed = ext.isEmpty() || ext in SUPPORTED_EXTENSIONS

            if (!mimeAllowed && ext !in SUPPORTED_EXTENSIONS) {
                _state.value = AudioImportUiState.UnsupportedFormat(fileName = fileName, mimeType = mimeType)
                return@launch
            }
            if (!extAllowed && (mimeType == null || mimeType == "application/octet-stream")) {
                _state.value = AudioImportUiState.UnsupportedFormat(fileName = fileName, mimeType = mimeType)
                return@launch
            }

            try {
                val cacheDir = File(appContext.cacheDir, IMPORTS_DIR).apply { mkdirs() }
                trimOldImports(cacheDir)

                val safeExt = ext.takeIf { it in SUPPORTED_EXTENSIONS }
                    ?: mimeToExtension(mimeType)
                    ?: "audio"
                val token = UUID.randomUUID().toString().take(8)
                val cachedAudioFile = File(cacheDir, "import_$token.$safeExt")

                var copiedBytes = 0L
                val opened = appContext.contentResolver.openInputStream(uri)
                if (opened == null) {
                    _state.value = AudioImportUiState.Failed(
                        fileName = fileName,
                        message = "Couldn't read the shared audio file.",
                    )
                    return@launch
                }
                opened.use { input ->
                    FileOutputStream(cachedAudioFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            copiedBytes += read
                        }
                    }
                }
                if (copiedBytes <= 0L) {
                    cachedAudioFile.delete()
                    _state.value = AudioImportUiState.Failed(
                        fileName = fileName,
                        message = "The selected audio file was empty.",
                    )
                    return@launch
                }

                val meta = extractMetadata(cachedAudioFile, fallbackName = fileName)
                val artworkUri = meta.artworkBytes?.let { bytes ->
                    runCatching {
                        val artFile = File(cacheDir, "import_${token}_art.jpg")
                        artFile.writeBytes(bytes)
                        Uri.fromFile(artFile).toString()
                    }.getOrNull()
                }
                val durationText = meta.durationMs.takeIf { it > 0L }?.let(::formatDuration)

                _state.value = AudioImportUiState.Analyzing(
                    fileName = fileName,
                    title = meta.title,
                    artist = meta.artist,
                    album = meta.album,
                    durationText = durationText,
                    artworkUrl = artworkUri,
                    metadataDetected = meta.metadataDetected,
                )

                val localFileUri = Uri.fromFile(cachedAudioFile).toString()
                val song = Song(
                    videoId = localFileUri,
                    title = meta.title,
                    artist = meta.artist ?: "Local audio",
                    thumbnailUrl = artworkUri,
                    durationText = durationText,
                    albumName = meta.album,
                    localUri = localFileUri,
                    localPath = cachedAudioFile.absolutePath,
                )

                val source = PlayerPlatform.host.chordTimelineSource
                val analysisFlow = source.stateFor(song.videoId)
                source.requestAnalysis(song, meta.durationMs)

                val terminal = try {
                    analysisFlow.first { state ->
                        state is ChordAnalysisState.Ready ||
                            state is ChordAnalysisState.UnsupportedSource ||
                            state is ChordAnalysisState.UnsupportedFormat ||
                            state is ChordAnalysisState.Failed
                    }
                } catch (ce: CancellationException) {
                    (source as? AndroidChordTimelineSource)?.cancelAnalysis(song.videoId)
                    throw ce
                }

                _state.value = when (terminal) {
                    is ChordAnalysisState.Ready -> AudioImportUiState.Ready(
                        fileName = fileName,
                        song = song,
                        durationMs = meta.durationMs,
                        metadataDetected = meta.metadataDetected,
                        timeline = terminal.timeline,
                    )

                    is ChordAnalysisState.UnsupportedSource -> AudioImportUiState.UnsupportedSource(
                        sourceLabel = terminal.detail ?: fileName,
                    )

                    is ChordAnalysisState.UnsupportedFormat -> AudioImportUiState.UnsupportedFormat(
                        fileName = terminal.fileName ?: fileName,
                        mimeType = terminal.mimeType ?: mimeType,
                    )

                    is ChordAnalysisState.Failed -> AudioImportUiState.Failed(
                        fileName = fileName,
                        message = terminal.message,
                        reason = terminal.reason,
                    )

                    is ChordAnalysisState.Idle,
                    is ChordAnalysisState.Preparing,
                    is ChordAnalysisState.Analyzing,
                    -> AudioImportUiState.Failed(fileName = fileName, message = null)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _state.value = AudioImportUiState.Failed(
                    fileName = fileName,
                    message = t.localizedMessage,
                )
            }
        }
    }

    fun retry(context: Context) {
        val target = lastUri ?: return
        importUri(context, target)
    }

    fun dismiss() {
        activeJob?.cancel()
        activeJob = null
        _state.value = null
    }

    @Suppress("DEPRECATION")
    private fun readStreamExtra(intent: Intent): Uri? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }

    private fun resolveDisplayName(context: Context, uri: Uri): String? {
        if (uri.scheme == "content") {
            runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (idx >= 0) {
                                val name = cursor.getString(idx)
                                if (!name.isNullOrBlank()) return name
                            }
                        }
                    }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
    }

    private data class ExtractedAudioMeta(
        val title: String,
        val artist: String?,
        val album: String?,
        val durationMs: Long,
        val artworkBytes: ByteArray?,
        val metadataDetected: Boolean,
    )

    private fun extractMetadata(file: File, fallbackName: String): ExtractedAudioMeta {
        val baseName = fallbackName.substringBeforeLast('.').ifBlank { fallbackName }
        var metaTitle: String? = null
        var metaArtist: String? = null
        var metaAlbum: String? = null
        var durationMs = 0L
        var artworkBytes: ByteArray? = null

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            metaTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.trim()
                ?.takeIf { it.isNotEmpty() }
            metaArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.trim()
                ?.takeIf { it.isNotEmpty() }
            metaAlbum = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.trim()
                ?.takeIf { it.isNotEmpty() }
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            artworkBytes = runCatching { retriever.embeddedPicture }.getOrNull()
        } catch (_: Throwable) {
            // Fall back honestly to filename when tags are missing or unreadable
        } finally {
            runCatching { retriever.release() }
        }

        val metadataDetected = metaTitle != null || metaArtist != null || metaAlbum != null || artworkBytes != null
        return ExtractedAudioMeta(
            title = metaTitle ?: baseName,
            artist = metaArtist,
            album = metaAlbum,
            durationMs = durationMs,
            artworkBytes = artworkBytes,
            metadataDetected = metadataDetected,
        )
    }

    private fun trimOldImports(cacheDir: File) {
        val files = cacheDir.listFiles()?.sortedByDescending { it.lastModified() } ?: return
        if (files.size <= MAX_CACHED_IMPORTS * 2) return
        files.drop(MAX_CACHED_IMPORTS * 2).forEach { runCatching { it.delete() } }
    }

    private fun mimeToExtension(mimeType: String?): String? = when (mimeType?.lowercase(Locale.ROOT)) {
        "audio/mpeg", "audio/mp3" -> "mp3"
        "audio/flac", "audio/x-flac" -> "flac"
        "audio/mp4", "audio/m4a", "audio/x-m4a", "audio/aac" -> "m4a"
        "audio/wav", "audio/x-wav", "audio/wave" -> "wav"
        "audio/ogg", "application/ogg" -> "ogg"
        "audio/opus" -> "opus"
        "audio/webm" -> "webm"
        else -> null
    }

    private fun formatDuration(ms: Long): String {
        val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.ROOT, "%d:%02d", minutes, seconds)
    }

    private fun extractWebUrl(text: String): String? =
        text.split(Regex("\\s+")).firstOrNull {
            it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
        }
}
