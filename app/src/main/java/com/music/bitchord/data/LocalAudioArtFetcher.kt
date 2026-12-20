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
package com.music.bitchord.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import coil3.ImageLoader
import coil3.Uri as CoilUri
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import com.music.bitchord.data.remote.EmbeddedArt
import com.music.bitchord.download.DownloadStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.buffer
import okio.source
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.security.MessageDigest

/**
 * Coil fetcher for `localart://` URIs emitted by [LocalMediaRepository].
 *
 * Resolution order:
 * 1. Disk cache (`cacheDir/local_art_cache`), keeping Coil scrolling fast.
 * 2. Sibling `Thumbnails/<stem>.jpg` (or `.png`) for organized download bundles
 *    across both filesystem paths and SAF trees (including nested `Audio/` folders),
 *    plus the default public `Download/Music/ChordPlay/Downloads/Thumbnails/` bundle.
 * 3. `MediaMetadataRetriever.embeddedPicture` (safely released in `try/finally`).
 * 4. [EmbeddedArt.extract] (MP3 ID3v2, FLAC, MP4/M4A, Ogg/Opus, and Matroska/WebM).
 * 5. MediaStore `albumart` fallback URI when supplied in the `albumart` query param.
 */
class LocalAudioArtFetcher private constructor(
    private val context: Context,
    private val requestUri: Uri,
) : Fetcher {

    override suspend fun fetch(): FetchResult? = withContext(Dispatchers.IO) {
        val audioUriString = requestUri.getQueryParameter("uri")?.takeIf { it.isNotBlank() }
            ?: return@withContext null
        val localPath = requestUri.getQueryParameter("path")?.takeIf { it.isNotBlank() }
        val fallbackAlbumArt = requestUri.getQueryParameter("albumart")?.takeIf { it.isNotBlank() }
        val audioUri = runCatching { Uri.parse(audioUriString) }.getOrNull() ?: return@withContext null

        val cacheDir = File(context.cacheDir, CACHE_DIR_NAME).apply { mkdirs() }
        val cacheKey = sha256(requestUri.toString())
        val cachedFile = File(cacheDir, cacheKey)
        val negativeMarker = File(cacheDir, "$cacheKey.none")

        // 1. Check cached image bytes (or fresh negative marker).
        if (cachedFile.isFile && cachedFile.length() > 0L) {
            val bytes = runCatching { cachedFile.readBytes() }.getOrNull()
            if (bytes != null && bytes.isNotEmpty()) {
                return@withContext sourceResult(bytes, sniffMime(bytes))
            }
        }
        if (negativeMarker.isFile && System.currentTimeMillis() - negativeMarker.lastModified() < NEGATIVE_TTL_MS) {
            return@withContext null
        }

        // 2. Sibling Thumbnails/<stem>.jpg (file path, SAF tree, or MediaStore bundle).
        readSiblingThumbnail(audioUri, localPath)?.let { (bytes, mime) ->
            writeCache(cachedFile, negativeMarker, bytes)
            return@withContext sourceResult(bytes, mime)
        }

        // 3. MediaMetadataRetriever embeddedPicture.
        extractWithRetriever(audioUri, localPath)?.let { bytes ->
            writeCache(cachedFile, negativeMarker, bytes)
            return@withContext sourceResult(bytes, sniffMime(bytes))
        }

        // 4. Direct container parsing (covers Matroska/WebM, ID3v2, FLAC, MP4, Ogg/Opus).
        extractWithEmbeddedArt(audioUri, localPath)?.let { picture ->
            writeCache(cachedFile, negativeMarker, picture.bytes)
            return@withContext sourceResult(picture.bytes, picture.mime)
        }

        // 5. MediaStore album art URI fallback.
        if (fallbackAlbumArt != null) {
            readFallbackAlbumArt(fallbackAlbumArt)?.let { bytes ->
                writeCache(cachedFile, negativeMarker, bytes)
                return@withContext sourceResult(bytes, sniffMime(bytes))
            }
        }

        runCatching { negativeMarker.writeBytes(ByteArray(0)) }
        null
    }

    private fun readSiblingThumbnail(audioUri: Uri, localPath: String?): Pair<ByteArray, String>? {
        val filePath = localPath
            ?: audioUri.path?.takeIf { audioUri.scheme.equals("file", ignoreCase = true) }

        val candidateStems = LinkedHashSet<String>()
        if (!filePath.isNullOrBlank()) {
            val file = File(filePath)
            file.nameWithoutExtension.takeIf { it.isNotBlank() }?.let(candidateStems::add)

            val parentDir = file.parentFile
            if (parentDir != null) {
                val thumbDirs = buildList {
                    if (parentDir.name.equals(DownloadStore.SUBFOLDER_AUDIO, ignoreCase = true)) {
                        parentDir.parentFile?.let { add(File(it, DownloadStore.SUBFOLDER_THUMBNAILS)) }
                    }
                    add(File(parentDir, DownloadStore.SUBFOLDER_THUMBNAILS))
                }
                for (dir in thumbDirs) {
                    if (!dir.isDirectory) continue
                    for (stem in candidateStems) {
                        for ((ext, mime) in THUMB_EXTENSIONS) {
                            val candidate = File(dir, "$stem.$ext")
                            if (candidate.isFile && candidate.length() in 1..EmbeddedArt.MAX_PICTURE_BYTES.toLong()) {
                                val bytes = runCatching { candidate.readBytes() }.getOrNull()
                                if (bytes != null && bytes.isNotEmpty()) return bytes to mime
                            }
                        }
                    }
                }
            }
        }

        if (DocumentsContract.isTreeUri(audioUri)) {
            DownloadStore.safDocumentStem(context, audioUri)?.let(candidateStems::add)
            for (stem in candidateStems) {
                for ((ext, mime) in THUMB_EXTENSIONS) {
                    val bytes = DownloadStore.readSafCompanionFile(
                        context = context,
                        treeOrDocUri = audioUri,
                        subfolderName = DownloadStore.SUBFOLDER_THUMBNAILS,
                        fileName = "$stem.$ext",
                    )
                    if (bytes != null && bytes.size in 1..EmbeddedArt.MAX_PICTURE_BYTES) {
                        return bytes to mime
                    }
                }
            }
        }

        if (candidateStems.isNotEmpty()) {
            for (stem in candidateStems) {
                for ((ext, mime) in THUMB_EXTENSIONS) {
                    val bytes = DownloadStore.readCompanionFile(
                        context = context,
                        subfolderName = DownloadStore.SUBFOLDER_THUMBNAILS,
                        fileName = "$stem.$ext",
                    )
                    if (bytes != null && bytes.size in 1..EmbeddedArt.MAX_PICTURE_BYTES) {
                        return bytes to mime
                    }
                }
            }
        }
        return null
    }

    private fun extractWithRetriever(audioUri: Uri, localPath: String?): ByteArray? = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            val readableFile = localPath?.let(::File)?.takeIf { it.isFile && it.canRead() }
            if (readableFile != null) {
                retriever.setDataSource(readableFile.absolutePath)
            } else if (audioUri.scheme.equals("file", ignoreCase = true) && !audioUri.path.isNullOrBlank()) {
                retriever.setDataSource(audioUri.path)
            } else {
                retriever.setDataSource(context, audioUri)
            }
            retriever.embeddedPicture?.takeIf { it.size in 1..EmbeddedArt.MAX_PICTURE_BYTES }
        } finally {
            runCatching { retriever.release() }
        }
    }.getOrNull()

    private fun extractWithEmbeddedArt(audioUri: Uri, localPath: String?): EmbeddedArt.Picture? {
        val readableFile = localPath?.let(::File)?.takeIf { it.isFile && it.canRead() }
            ?: audioUri.path
                ?.takeIf { audioUri.scheme.equals("file", ignoreCase = true) }
                ?.let(::File)
                ?.takeIf { it.isFile && it.canRead() }

        if (readableFile != null) {
            return runCatching {
                RandomAccessFile(readableFile, "r").use { raf ->
                    val reader = object : EmbeddedArt.Reader {
                        override val size: Long = raf.length()
                        override fun read(offset: Long, length: Int): ByteArray {
                            if (offset < 0 || offset >= size || length <= 0) return ByteArray(0)
                            val count = minOf(length.toLong(), size - offset).toInt()
                            val buf = ByteArray(count)
                            raf.seek(offset)
                            val n = raf.read(buf)
                            return if (n <= 0) ByteArray(0) else if (n == count) buf else buf.copyOf(n)
                        }
                        override fun close() {
                            runCatching { raf.close() }
                        }
                    }
                    EmbeddedArt.extract(reader)
                }
            }.getOrNull()
        }

        return runCatching {
            val afd = context.contentResolver.openAssetFileDescriptor(audioUri, "r") ?: return@runCatching null
            try {
                FileInputStream(afd.fileDescriptor).use { fis ->
                    val channel = fis.channel
                    val baseOffset = afd.startOffset.coerceAtLeast(0L)
                    val declaredSize = if (afd.declaredLength > 0L) afd.declaredLength else (channel.size() - baseOffset).coerceAtLeast(0L)
                    val reader = object : EmbeddedArt.Reader {
                        override val size: Long = declaredSize
                        override fun read(offset: Long, length: Int): ByteArray {
                            if (offset < 0 || offset >= size || length <= 0) return ByteArray(0)
                            val count = minOf(length.toLong(), size - offset).toInt()
                            val buffer = ByteBuffer.allocate(count)
                            var pos = baseOffset + offset
                            while (buffer.hasRemaining()) {
                                val read = channel.read(buffer, pos)
                                if (read <= 0) break
                                pos += read
                            }
                            val total = buffer.position()
                            return if (total <= 0) ByteArray(0) else buffer.array().copyOf(total)
                        }
                        override fun close() {
                            runCatching { fis.close() }
                            runCatching { afd.close() }
                        }
                    }
                    EmbeddedArt.extract(reader)
                }
            } finally {
                runCatching { afd.close() }
            }
        }.getOrNull()
    }

    private fun readFallbackAlbumArt(albumArtUriString: String): ByteArray? = runCatching {
        val uri = Uri.parse(albumArtUriString)
        context.contentResolver.openInputStream(uri)?.use { stream ->
            stream.readBytes().takeIf { it.size in 1..EmbeddedArt.MAX_PICTURE_BYTES }
        }
    }.getOrNull()

    private fun sourceResult(bytes: ByteArray, mime: String): SourceFetchResult = SourceFetchResult(
        source = ImageSource(bytes.inputStream().source().buffer(), FileSystem.SYSTEM),
        mimeType = mime,
        dataSource = DataSource.DISK,
    )

    private fun writeCache(cachedFile: File, negativeMarker: File, bytes: ByteArray) {
        runCatching {
            negativeMarker.delete()
            cachedFile.writeBytes(bytes)
        }
    }

    private fun sha256(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return buildString(digest.size * 2) {
            for (b in digest) append("%02x".format(b.toInt() and 0xFF))
        }
    }

    private fun sniffMime(bytes: ByteArray): String {
        if (bytes.size >= 4) {
            if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()) return "image/jpeg"
            if (bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte()) return "image/png"
            if (bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte()) return "image/gif"
            if (bytes[0] == 'B'.code.toByte() && bytes[1] == 'M'.code.toByte()) return "image/bmp"
            if (bytes.size >= 12 && bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte()) return "image/webp"
        }
        return "image/jpeg"
    }

    class Factory(context: Context) : Fetcher.Factory<CoilUri> {
        private val appContext = context.applicationContext

        override fun create(data: CoilUri, options: Options, imageLoader: ImageLoader): Fetcher? {
            if (!data.scheme.equals(LocalMediaRepository.LOCAL_ART_SCHEME, ignoreCase = true)) {
                return null
            }
            val androidUri = runCatching { Uri.parse(data.toString()) }.getOrNull() ?: return null
            return LocalAudioArtFetcher(appContext, androidUri)
        }
    }

    companion object {
        private const val CACHE_DIR_NAME = "local_art_cache"
        private const val NEGATIVE_TTL_MS = 5L * 60L * 1000L
        private val THUMB_EXTENSIONS = listOf(
            "jpg" to "image/jpeg",
            "jpeg" to "image/jpeg",
            "png" to "image/png",
            "webp" to "image/webp",
        )
    }
}
