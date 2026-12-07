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
import com.music.bitchord.data.DebugLog
import com.music.bitchord.data.Http
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

/** State of the on-demand downloadable Stage B ONNX chord model. */
sealed interface ChordModelState {
    data object NotDownloaded : ChordModelState
    data class Downloading(val progress: Float) : ChordModelState
    data object Verifying : ChordModelState
    data class Ready(val sizeBytes: Long) : ChordModelState
    data class Error(val message: String) : ChordModelState
}

/**
 * Pure filesystem + SHA-256 verified storage engine for Stage B neural chord weights.
 * Extracted from Android [Context] / [Http] so [ChordModelManagerTest] can exercise
 * real downloads, checksum mismatches, `.tmp` cleanup, and deletion deterministically.
 */
internal class ChordModelStorage(
    private val directoryOf: () -> File,
    private val fileName: String,
    private val expectedSha256: String,
    private val minValidBytes: Long,
    private val streamDownload: (out: OutputStream, onProgress: (Float) -> Unit) -> Unit,
) {
    private val _state = MutableStateFlow<ChordModelState>(ChordModelState.NotDownloaded)
    val state: StateFlow<ChordModelState> = _state.asStateFlow()

    private val inFlight = AtomicBoolean(false)
    private val lock = Any()

    @Volatile
    private var verifiedStamp: Pair<Long, Long>? = null

    fun targetFile(): File = File(directoryOf(), fileName)

    fun tempFile(): File = File(directoryOf(), "$fileName.tmp")

    fun refreshState(): ChordModelState {
        if (inFlight.get()) return _state.value
        val file = targetFile()
        val next = if (verifyInstalledFile(file)) {
            ChordModelState.Ready(file.length())
        } else {
            if (file.exists()) {
                runCatching { file.delete() }
            }
            ChordModelState.NotDownloaded
        }
        _state.value = next
        return next
    }

    fun resolvedVerifiedPath(): String? {
        val file = targetFile()
        return if (verifyInstalledFile(file)) file.absolutePath else null
    }

    fun downloadAndVerifySync(): ChordModelState {
        if (!inFlight.compareAndSet(false, true)) {
            return _state.value
        }
        val tmp = tempFile()
        return try {
            val existing = targetFile()
            if (verifyInstalledFile(existing)) {
                val ready = ChordModelState.Ready(existing.length())
                _state.value = ready
                return ready
            }

            synchronized(lock) {
                existing.parentFile?.mkdirs()
                runCatching { tmp.delete() }
                _state.value = ChordModelState.Downloading(0f)

                tmp.outputStream().buffered().use { out ->
                    streamDownload(out) { progress ->
                        _state.value = ChordModelState.Downloading(progress.coerceIn(0f, 1f))
                    }
                    out.flush()
                }

                _state.value = ChordModelState.Verifying
                val size = tmp.length()
                if (size <= 0L || size < minValidBytes) {
                    throw IOException("Downloaded model is incomplete ($size bytes)")
                }
                val actualSha = computeSha256(tmp)
                if (!actualSha.equals(expectedSha256, ignoreCase = true)) {
                    throw IOException("Checksum mismatch for chord model ($actualSha)")
                }

                if (existing.exists()) {
                    existing.delete()
                }
                if (!tmp.renameTo(existing)) {
                    tmp.copyTo(existing, overwrite = true)
                    tmp.delete()
                }
                if (!verifyInstalledFile(existing)) {
                    throw IOException("Failed to verify installed chord model")
                }
                val ready = ChordModelState.Ready(existing.length())
                _state.value = ready
                ready
            }
        } catch (ce: CancellationException) {
            runCatching { tmp.delete() }
            _state.value = if (verifyInstalledFile(targetFile())) {
                ChordModelState.Ready(targetFile().length())
            } else {
                ChordModelState.NotDownloaded
            }
            throw ce
        } catch (t: Throwable) {
            runCatching { tmp.delete() }
            verifiedStamp = null
            val error = ChordModelState.Error(t.message ?: "Download failed")
            _state.value = error
            error
        } finally {
            runCatching {
                if (tmp.exists()) tmp.delete()
            }
            inFlight.set(false)
        }
    }

    fun deleteModel(): ChordModelState {
        synchronized(lock) {
            verifiedStamp = null
            runCatching { tempFile().delete() }
            runCatching { targetFile().delete() }
            if (!inFlight.get()) {
                _state.value = ChordModelState.NotDownloaded
            }
            return _state.value
        }
    }

    internal fun verifyInstalledFile(file: File): Boolean {
        if (!file.exists() || !file.isFile) return false
        val len = file.length()
        if (len <= 0L || len < minValidBytes) return false
        val stamp = len to file.lastModified()
        if (verifiedStamp == stamp) return true
        val actual = runCatching { computeSha256(file) }.getOrNull() ?: return false
        val valid = actual.equals(expectedSha256, ignoreCase = true)
        if (valid) {
            verifiedStamp = stamp
        } else {
            verifiedStamp = null
        }
        return valid
    }

    companion object {
        fun computeSha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(16 * 1024)
            file.inputStream().use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}

/**
 * On-demand Stage B ONNX chord model manager (modeled after [com.music.bitchord.playback.smart.AutomixModelManager])
 * keeping the base APK slim while offering SHA-256 verified storage and clean deletion.
 */
object ChordModelManager {

    private const val TAG = "ChordModelManager"
    private const val BASE_URL = "https://raw.githubusercontent.com/code4nigel/ChordPlay/main/models/"
    const val MODEL_FILE_NAME = "chord_recognition_int8.onnx"
    const val MODEL_BYTES = 4_939_585L
    const val EXPECTED_SHA256 = "ba6d4fee9e2867644465ca24957c9edf6865bd84f070e46b11964c46d9855f56"

    typealias ModelState = ChordModelState

    @Volatile
    private var storage: ChordModelStorage? = null
    private val initLock = Any()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow<ChordModelState>(ChordModelState.NotDownloaded)
    val state: StateFlow<ChordModelState> = _state.asStateFlow()

    private fun storageFor(context: Context): ChordModelStorage {
        storage?.let { return it }
        return synchronized(initLock) {
            storage ?: createStorage(context.applicationContext).also { created ->
                storage = created
                scope.launch {
                    created.state.collect { s -> _state.value = s }
                }
                created.refreshState()
            }
        }
    }

    private fun createStorage(appContext: Context): ChordModelStorage =
        ChordModelStorage(
            directoryOf = { File(appContext.filesDir, "playalong_models") },
            fileName = MODEL_FILE_NAME,
            expectedSha256 = EXPECTED_SHA256,
            minValidBytes = MODEL_BYTES,
            streamDownload = { out, onProgress ->
                val request = Request.Builder().url("$BASE_URL$MODEL_FILE_NAME").build()
                Http.client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("HTTP ${response.code} downloading $MODEL_FILE_NAME")
                    }
                    val body = response.body ?: throw IOException("Empty response body for $MODEL_FILE_NAME")
                    val total = body.contentLength()
                    val buf = ByteArray(16 * 1024)
                    var copied = 0L
                    body.byteStream().use { input ->
                        while (true) {
                            val read = input.read(buf)
                            if (read == -1) break
                            out.write(buf, 0, read)
                            copied += read
                            if (total > 0L) {
                                onProgress((copied.toFloat() / total).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
                onProgress(1f)
            },
        )

    fun refreshState(context: Context): ChordModelState =
        storageFor(context).refreshState().also { _state.value = it }

    fun ensureDownloadedAsync(context: Context) {
        val store = storageFor(context)
        scope.launch {
            runCatching { store.downloadAndVerifySync() }
                .onFailure { DebugLog.w(TAG, "Stage B chord model download failed: ${it.message}") }
        }
    }

    fun deleteModel(context: Context) {
        val result = storageFor(context).deleteModel()
        _state.value = result
    }

    fun resolvedVerifiedModelPath(context: Context): String? =
        storageFor(context).resolvedVerifiedPath()
}
