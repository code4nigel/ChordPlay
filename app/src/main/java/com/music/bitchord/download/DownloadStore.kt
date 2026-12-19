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
package com.music.bitchord.download

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.music.bitchord.data.DebugLog as Log
import com.music.bitchord.data.LocalMediaRepository
import com.music.bitchord.data.settings.AppSettings
import androidx.annotation.RequiresApi
import com.music.bitchord.data.model.Song
import java.io.File
import java.io.OutputStream
import java.util.Locale

/**
 * Where a downloaded track goes, and how it gets there.
 *
 * The destination is the device's own Music folder, in a `ChordPlay`
 * subfolder — somewhere the file manager lists, other players can open, and a
 * user can back up or delete without going through this app. That choice is
 * what makes this class necessary at all: an app-private directory would be
 * four lines of [File], but a shared one crosses the scoped-storage line and
 * the two sides of that line have nothing in common.
 *
 * It goes through the audio collection rather than Downloads because that is
 * where audio belongs and where every other player on the device looks. What
 * first ruled Downloads out was narrower and is worth keeping on the record:
 * the files were `.webm` then — a container extension Android's own mime table
 * ties to video regardless of what MIME type this class declares for it — and a
 * Gallery app crawling Downloads for video-looking files does not care what a
 * column says otherwise. Nothing writes `.webm` any more (see [storable] and
 * `StreamResolver.resolveForDownload`), so that particular trap is behind us;
 * the conclusion it led to is still the right one.
 *
 *  - **API 29+** goes through [MediaStore]. There is no filesystem path to
 *    write to; the store mints a row, hands back a content uri, and the file
 *    exists at a location it chooses. `IS_PENDING` keeps the row invisible to
 *    everything else until the bytes are all there, so a cancelled download is
 *    never a half-file somebody can find and play.
 *  - **API 26–28** is a real path and a runtime permission. The file is written
 *    beside its final name with a `.part` suffix and renamed on completion,
 *    which is the same guarantee `IS_PENDING` gives for free above, and the
 *    media scanner is told afterwards or the file stays invisible to everything
 *    that reads the index rather than the disk.
 *
 * Neither side writes tags — this class only ever copies the bytes the server
 * on the other end sent. [MediaTagger] rewrites the finished file afterwards to
 * add them; the filename below is what every downloaded track carries
 * regardless of whether that rewrite finds a layout it recognises.
 */
object DownloadStore {

    private const val TAG = "ChordPlay"

    /** The subfolder of Music that everything lands in. */
    const val FOLDER = "ChordPlay"

    private val relativePath = "${Environment.DIRECTORY_MUSIC}/$FOLDER"
    private val customDefaultRelativePath = "${Environment.DIRECTORY_DOWNLOADS}/Music/$FOLDER"

    /** Whether a user-selected custom SAF tree URI is currently configured. */
    fun usesCustomSafTree(): Boolean {
        if (!AppSettings.saveToCustomDownloadLocation.value) return false
        val uriString = AppSettings.customDownloadLocationUri.value ?: return false
        return runCatching { DocumentsContract.isTreeUri(Uri.parse(uriString)) }.getOrDefault(false)
    }

    /**
     * Whether saving needs `WRITE_EXTERNAL_STORAGE` asked for at runtime.
     *
     * Only below API 29. From there on the app writes through the media store,
     * which grants access to rows it created and needs no permission for them —
     * and the permission it would ask for isn't grantable anyway.
     *
     * Every version check in this file is written out inline rather than
     * routed through this, deliberately: lint reads an inline `SDK_INT`
     * comparison as a guard around the API-29 calls beside it and does not
     * read a boolean property the same way, so hiding the check behind a name
     * costs a `NewApi` error on the release build.
     */
    fun needsLegacyPermission(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q

    // ---- Naming -------------------------------------------------------------

    /**
     * What the file is called: `Artist - Title.ext`.
     *
     * Artist first because a Music folder is sorted by name and nothing
     * else — no tags to group by — so leading with the artist is the only thing
     * that puts an album back together in the listing.
     */
    fun fileNameFor(song: Song, extension: String): String =
        fileNameFor(song.artist, song.title, song.videoId, extension)

    fun fileNameFor(artistRaw: String, titleRaw: String, videoId: String, extension: String): String {
        val artist = sanitise(artistRaw)
        val title = sanitise(titleRaw)
        val stem = when {
            artist.isEmpty() -> title
            title.isEmpty() -> artist
            else -> "$artist - $title"
        }.ifEmpty { videoId }
        val extPart = if (extension.isBlank()) "" else ".$extension"
        return "${stem.take(MAX_STEM_CHARS).trimEnd()}$extPart"
    }

    /**
     * Everything a FAT32 volume, the media store or a shell would each object
     * to for its own reasons, plus the whitespace that survives them.
     */
    private fun sanitise(raw: String): String = raw
        .replace(ILLEGAL, " ")
        .replace(WHITESPACE, " ")
        .trim()
        .trim('.')

    private val ILLEGAL = Regex("""[\\/:*?"<>|\x00-\x1F]""")
    private val WHITESPACE = Regex("""\s+""")

    /** Long enough for anything real, short of the 255-byte filename ceiling. */
    private const val MAX_STEM_CHARS = 120

    /** What a file of some codec is called and what the store is told it is. */
    class Storable(val extension: String, val mimeType: String)

    /**
     * How to file a track of [codec], or null if this device won't have it.
     *
     * A source that can serve lossless does not thereby serve something Android
     * will keep: the media store's audio collection accepts a closed list of
     * MIME types, and one it doesn't recognise is refused outright at [begin] —
     * which is a download that cannot start rather than one that sounds worse
     * than hoped. Anything not answered for here falls the caller back to
     * YouTube's AAC, so an unfamiliar codec costs quality and not the download.
     *
     * Kept as a table rather than derived from the codec string because two of
     * these are not the identity mapping they look like. WAV's registered type
     * is `audio/x-wav` on Android, and ALAC ships inside an MP4 container, so an
     * ALAC file is an `.m4a` as far as both the store and [Mp4Tagger] are
     * concerned — the tagger works on the box tree and never asks what the
     * samples inside are.
     */
    fun storable(codec: String?): Storable? = when (codec?.lowercase(Locale.ROOT)?.trim()) {
        "flac", "x-flac" -> Storable("flac", "audio/flac")
        "wav", "x-wav", "wave" -> Storable("wav", "audio/x-wav")
        "alac", "m4a", "mp4", "eac3-joc", "ec3-joc", "dolby-atmos" -> Storable("m4a", "audio/mp4")
        "mp3", "mpeg", "audio/mpeg" -> Storable("mp3", "audio/mpeg")
        else -> null
    }

    // ---- Lookup -------------------------------------------------------------

    /**
     * The uri of a file already saved under this name, or null.
     *
     * Worth asking before every download because the media store does not
     * refuse a duplicate — it silently renames it to `… (1)`, and a user who
     * taps download twice gets two copies rather than being told they already
     * have one.
     */
    fun existing(context: Context, name: String): Uri? {
        val customLocEnabled = AppSettings.saveToCustomDownloadLocation.value
        if (customLocEnabled) {
            val customUri = AppSettings.customDownloadLocationUri.value
            if (!customUri.isNullOrBlank()) {
                val parsedUri = Uri.parse(customUri)
                if (DocumentsContract.isTreeUri(parsedUri)) {
                    return findSafDocument(context, parsedUri, name)
                }
                val folder = LocalMediaRepository.selectedFolder(customUri)
                if (folder != null) {
                    val file = File(folder.absolutePath, name)
                    if (file.exists()) return Uri.fromFile(file)
                }
                return null
            }
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                mediaStoreEntry(
                    context = context,
                    name = name,
                    collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    relativeFilter = "%Music/$FOLDER%",
                )
            } else {
                File(customDefaultLegacyDir(), name).takeIf { it.exists() }?.let(Uri::fromFile)
            }
        }
        return if (!AppSettings.exportDownloads.value && !customLocEnabled) {
            privateFile(context, name).takeIf { it.exists() }?.let(Uri::fromFile)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            mediaStoreEntry(
                context = context,
                name = name,
                collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                relativeFilter = "%$FOLDER%",
            )
        } else {
            legacyFile(name).takeIf { it.exists() }?.let(Uri::fromFile)
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun mediaStoreEntry(
        context: Context,
        name: String,
        collection: Uri,
        relativeFilter: String,
    ): Uri? = runCatching {
        context.contentResolver.query(
            collection,
            arrayOf(MediaStore.MediaColumns._ID),
            "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND " +
                "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?",
            arrayOf(name, relativeFilter),
            null,
        )?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            collection.buildUpon()
                .appendPath(cursor.getLong(0).toString())
                .build()
        }
    }.onFailure { Log.w(TAG, "media store lookup failed for $name: ${it.message}") }.getOrNull()

    private fun findSafDocument(context: Context, treeUri: Uri, name: String): Uri? = runCatching {
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootDocId)
        context.contentResolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            ),
            null,
            null,
            null,
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            if (idIdx < 0 || nameIdx < 0) return@use null
            while (cursor.moveToNext()) {
                if (cursor.getString(nameIdx) == name) {
                    val docId = cursor.getString(idIdx) ?: continue
                    return@use DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                }
            }
            null
        }
    }.onFailure { Log.w(TAG, "SAF lookup failed for $name: ${it.message}") }.getOrNull()

    /**
     * Whether [uri] still names a file that is there.
     *
     * The record of what has been downloaded is kept by this app, but the files
     * are not this app's to keep: they sit in a folder built for the user to
     * manage, and one deleted from a file manager leaves the record behind
     * claiming a download that no longer exists. Cheap to ask, and the answer
     * is what stops the menu offering to delete nothing.
     */
    fun exists(context: Context, uri: Uri): Boolean = runCatching {
        if (uri.scheme == "file") return uri.path?.let { File(it).exists() } == true
        context.contentResolver.openFileDescriptor(uri, "r")?.use { true } == true
    }.getOrDefault(false)

    /**
     * Resolves a directly readable filesystem path for [uri], or null when [uri]
     * is backed by a SAF/scoped provider that does not expose a readable [File].
     *
     * MediaStore `content://` rows created by this app expose their backing path
     * via `MediaColumns.DATA`; returning it only when [File.isFile] and
     * [File.canRead] succeed allows cued AutoMix seeks on M4A/MP4 containers to
     * bypass `ContentDataSource` while safely falling back to [uri] otherwise.
     */
    fun readableFilePath(context: Context, uri: Uri): String? {
        if (uri.scheme.equals("file", ignoreCase = true)) {
            val file = uri.path?.takeIf { it.isNotBlank() }?.let(::File) ?: return null
            return if (file.isFile && file.canRead()) file.absolutePath else null
        }
        if (!uri.scheme.equals("content", ignoreCase = true)) return null
        val path = runCatching {
            @Suppress("DEPRECATION")
            context.contentResolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.DATA),
                null,
                null,
                null,
            )?.use { cursor ->
                @Suppress("DEPRECATION")
                val dataCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                if (dataCol < 0 || !cursor.moveToFirst()) return@use null
                cursor.getString(dataCol)?.takeIf { it.isNotBlank() }
            }
        }.getOrNull() ?: return null
        val file = File(path)
        return if (file.isFile && file.canRead()) file.absolutePath else null
    }

    fun delete(context: Context, uri: Uri): Boolean = runCatching {
        if (uri.scheme == "file") {
            uri.path?.let { path ->
                val file = File(path)
                if (file.name == "playlist.m3u8" && file.parentFile?.parentFile?.name == "offline-hls") {
                    file.parentFile?.deleteRecursively() == true
                } else file.delete()
            } == true
        } else if (DocumentsContract.isDocumentUri(context, uri)) {
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
                .getOrElse { context.contentResolver.delete(uri, null, null) > 0 }
        } else {
            context.contentResolver.delete(uri, null, null) > 0
        }
    }.onFailure { Log.w(TAG, "could not delete $uri: ${it.message}") }.getOrDefault(false)

    // ---- Writing ------------------------------------------------------------

    /**
     * A destination that exists but is not yet a file anyone else can see.
     *
     * Every path out of here is either [commit] or [abort]; there is no third
     * option, because the thing being protected against is a partial file
     * surviving a failure and looking like a whole one.
     */
    class Pending internal constructor(
        private val context: Context,
        val uri: Uri,
        val name: String,
        /** Set on the legacy/file path only: the `.part` file being written. */
        private val part: File?,
        /** Set on the legacy/file path only: what [part] is renamed to. */
        private val target: File?,
        private val isMediaStorePending: Boolean = false,
        private val isSafDocument: Boolean = false,
    ) {
        /** The bytes being built, whether this is a MediaStore row, SAF doc, or `.part` file. */
        val tagUri: Uri get() = part?.let(Uri::fromFile) ?: uri

        fun openStream(): OutputStream =
            part?.outputStream()
                ?: context.contentResolver.openOutputStream(uri)
                ?: error("Could not open $name for writing")

        /** @return the uri the finished file can be reached at. */
        fun commit(): Uri {
            if (part != null && target != null) {
                if (!part.renameTo(target)) error("Could not finish writing $name")
                // Nothing indexes a file that simply appeared; without this it
                // is on disk and invisible to every app that lists media.
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(target.absolutePath),
                    null,
                    null,
                )
                return Uri.fromFile(target)
            }
            if (isMediaStorePending) {
                runCatching {
                    context.contentResolver.update(
                        uri,
                        ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                        null,
                        null,
                    )
                }.onFailure { Log.w(TAG, "could not clear IS_PENDING on $uri: ${it.message}") }
            }
            return uri
        }

        fun abort() {
            part?.delete()
            if (part == null) {
                if (isSafDocument) {
                    runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
                } else {
                    runCatching { context.contentResolver.delete(uri, null, null) }
                }
            }
        }
    }

    /**
     * Reserve [name] and return somewhere to write it.
     *
     * @throws IllegalStateException if the folder or the store row can't be
     *   made — a failure worth surfacing, since every one of them means the
     *   download cannot start rather than that it might not finish.
     */
    fun begin(context: Context, name: String, mimeType: String): Pending {
        val customLocEnabled = AppSettings.saveToCustomDownloadLocation.value
        if (customLocEnabled) {
            val customUri = AppSettings.customDownloadLocationUri.value
            if (!customUri.isNullOrBlank()) {
                val parsedUri = Uri.parse(customUri)
                if (DocumentsContract.isTreeUri(parsedUri)) {
                    val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(
                        parsedUri,
                        DocumentsContract.getTreeDocumentId(parsedUri),
                    )
                    findSafDocument(context, parsedUri, name)?.let { existingDoc ->
                        runCatching { DocumentsContract.deleteDocument(context.contentResolver, existingDoc) }
                    }
                    val docUri = runCatching {
                        DocumentsContract.createDocument(context.contentResolver, parentDocUri, mimeType, name)
                    }.getOrElse { cause ->
                        Log.w(TAG, "SAF createDocument failed for $name: ${cause.message}")
                        error("Could not create $name in selected download folder")
                    } ?: error("Could not create $name in selected download folder")
                    return Pending(
                        context = context,
                        uri = docUri,
                        name = name,
                        part = null,
                        target = null,
                        isSafDocument = true,
                    )
                }
                val selected = LocalMediaRepository.selectedFolder(customUri)
                    ?: error("Selected download folder is unavailable")
                val folder = File(selected.absolutePath)
                if (!folder.exists() && !folder.mkdirs()) error("Could not create ${folder.path}")
                val target = File(folder, name)
                val part = File(folder, ".$name.part")
                part.delete()
                return Pending(context, Uri.fromFile(target), name, part = part, target = target)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, customDefaultRelativePath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = runCatching {
                    context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                }.getOrElse { cause ->
                    Log.w(TAG, "the downloads store refused $mimeType for $name: ${cause.message}")
                    error("Android won't store ${name.substringAfterLast('.', mimeType)} files in Downloads")
                } ?: error("Could not create $name in Downloads")
                return Pending(
                    context = context,
                    uri = uri,
                    name = name,
                    part = null,
                    target = null,
                    isMediaStorePending = true,
                )
            }
            val folder = customDefaultLegacyDir()
            if (!folder.exists() && !folder.mkdirs()) error("Could not create ${folder.path}")
            val target = File(folder, name)
            val part = File(folder, ".$name.part")
            part.delete()
            return Pending(context, Uri.fromFile(target), name, part = part, target = target)
        }

        if (!AppSettings.exportDownloads.value) {
            val target = privateFile(context, name)
            val folder = target.parentFile ?: error("No download folder")
            if (!folder.exists() && !folder.mkdirs()) error("Could not create ${folder.path}")
            val part = File(folder, ".$name.part")
            part.delete()
            return Pending(context, Uri.fromFile(target), name, part = part, target = target)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            // A MIME type the audio collection doesn't recognise is not a null
            // return but an IllegalArgumentException thrown from inside the
            // resolver, several frames away from anything that names the
            // download it belongs to. Every type written here came from
            // [storable] or from the stream resolver, so landing in this branch
            // means one of those two is wrong about this device — worth saying
            // in those words the first time it happens again.
            val uri = runCatching {
                context.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
            }.getOrElse { cause ->
                Log.w(TAG, "the media store refused $mimeType for $name: ${cause.message}")
                error("Android won't store ${name.substringAfterLast('.', mimeType)} files in Music")
            } ?: error("Could not create $name in Music")
            return Pending(
                context = context,
                uri = uri,
                name = name,
                part = null,
                target = null,
                isMediaStorePending = true,
            )
        }

        val target = legacyFile(name)
        val folder = target.parentFile ?: error("No Music folder on this device")
        if (!folder.exists() && !folder.mkdirs()) error("Could not create ${folder.path}")
        val part = File(folder, "$name.part")
        part.delete()
        return Pending(context, Uri.fromFile(target), name, part = part, target = target)
    }

    @Suppress("DEPRECATION")
    private fun legacyFile(name: String) = File(
        File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), FOLDER),
        name,
    )

    @Suppress("DEPRECATION")
    private fun customDefaultLegacyDir() = File(
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
        "Music/$FOLDER",
    )

    private fun privateFile(context: Context, name: String) =
        File(File(context.filesDir, "downloads"), name)
}
