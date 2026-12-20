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

import android.content.ContentUris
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
import java.util.Collections
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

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

    /** The subfolder of Music (or Download/Music) that everything lands in. */
    const val FOLDER = "ChordPlay"

    /** Organized bundle root under `Download/Music/ChordPlay/`. */
    const val DOWNLOADS_BUNDLE_FOLDER = "Downloads"

    /** Organized bundle subfolders inside `Downloads/` or a chosen SAF folder. */
    const val SUBFOLDER_AUDIO = "Audio"
    const val SUBFOLDER_LYRICS = "Lyrics"
    const val SUBFOLDER_INFO = "Info"
    const val SUBFOLDER_THUMBNAILS = "Thumbnails"

    private const val NO_MEDIA_FILE_NAME = ".nomedia"
    private const val MIME_OCTET_STREAM = "application/octet-stream"

    private val NON_AUDIO_SUBFOLDERS = setOf(
        SUBFOLDER_LYRICS,
        SUBFOLDER_INFO,
        SUBFOLDER_THUMBNAILS,
    )

    internal val CUSTOM_DEFAULT_RELATIVE_ROOT =
        "${Environment.DIRECTORY_DOWNLOADS}/Music/$FOLDER/$DOWNLOADS_BUNDLE_FOLDER"
    internal val CUSTOM_DEFAULT_AUDIO_RELATIVE_PATH =
        "$CUSTOM_DEFAULT_RELATIVE_ROOT/$SUBFOLDER_AUDIO"

    private val relativePath = "${Environment.DIRECTORY_MUSIC}/$FOLDER"
    private val customDefaultRelativePath = CUSTOM_DEFAULT_AUDIO_RELATIVE_PATH

    /** Cached SAF document IDs keyed by `"$treeUri|$subfolderName"`. */
    private val safSubfolderCache = ConcurrentHashMap<String, String>()

    /** Relative subdirs / SAF folder keys already verified to contain `.nomedia` this session. */
    private val ensuredNoMediaFolders = Collections.synchronizedSet(mutableSetOf<String>())

    /** Only non-audio companion folders may receive a `.nomedia` file; never `Audio/`. */
    internal fun allowsNoMedia(subfolderName: String): Boolean =
        subfolderName in NON_AUDIO_SUBFOLDERS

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
    /** Filename stem (`Artist - Title`, sanitized, without extension) for bundle sidecars. */
    fun stemFor(song: Song): String = fileNameFor(song, "")

    fun stemFor(artistRaw: String, titleRaw: String, videoId: String): String =
        fileNameFor(artistRaw, titleRaw, videoId, "")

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
                    findSafSubfolderDocId(context, parsedUri, SUBFOLDER_AUDIO)?.let { audioDocId ->
                        findSafDocumentInFolder(context, parsedUri, audioDocId, name)?.let { return it }
                    }
                    // Fallback for legacy pre-bundle files saved at the tree root.
                    return findSafDocument(context, parsedUri, name)
                }
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    val folder = LocalMediaRepository.selectedFolder(customUri)
                    if (folder != null) {
                        val bundled = File(File(folder.absolutePath, SUBFOLDER_AUDIO), name)
                        if (bundled.exists()) return Uri.fromFile(bundled)
                        val legacy = File(folder.absolutePath, name)
                        if (legacy.exists()) return Uri.fromFile(legacy)
                    }
                    return null
                }
                return mediaStoreEntry(
                    context = context,
                    name = name,
                    collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    relativeFilter = "%Music/$FOLDER%",
                )
            }
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                mediaStoreEntry(
                    context = context,
                    name = name,
                    collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    relativeFilter = "%Music/$FOLDER%",
                )
            } else {
                val bundled = File(File(customDefaultLegacyRootDir(), SUBFOLDER_AUDIO), name)
                if (bundled.exists()) {
                    Uri.fromFile(bundled)
                } else {
                    File(customDefaultLegacyDir(), name).takeIf { it.exists() }?.let(Uri::fromFile)
                }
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

    private fun rootTreeUri(uri: Uri): Uri? = runCatching {
        if (!DocumentsContract.isTreeUri(uri)) return@runCatching null
        val authority = uri.authority ?: return@runCatching null
        val treeDocId = DocumentsContract.getTreeDocumentId(uri)
        DocumentsContract.buildTreeDocumentUri(authority, treeDocId)
    }.getOrNull()

    private fun findSafDocument(context: Context, treeUri: Uri, name: String): Uri? {
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return null
        return findSafDocumentInFolder(context, treeUri, rootDocId, name)
    }

    private fun findSafDocumentInFolder(
        context: Context,
        treeUri: Uri,
        parentDocId: String,
        name: String,
    ): Uri? = runCatching {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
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

    private fun findSafSubfolderDocId(
        context: Context,
        treeUri: Uri,
        subfolderName: String,
    ): String? {
        val cacheKey = "$treeUri|$subfolderName"
        safSubfolderCache[cacheKey]?.let { return it }
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return null
        val found = findSafSubfolderDocIdInParent(context, treeUri, rootDocId, subfolderName)
        if (found != null) safSubfolderCache[cacheKey] = found
        return found
    }

    private fun findSafSubfolderDocIdInParent(
        context: Context,
        treeUri: Uri,
        parentDocId: String,
        subfolderName: String,
    ): String? {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        return runCatching {
            context.contentResolver.query(
                childrenUri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                ),
                null,
                null,
                null,
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                if (idIdx < 0 || nameIdx < 0 || mimeIdx < 0) return@use null
                var caseInsensitiveMatch: String? = null
                while (cursor.moveToNext()) {
                    if (cursor.getString(mimeIdx) != DocumentsContract.Document.MIME_TYPE_DIR) continue
                    val displayName = cursor.getString(nameIdx) ?: continue
                    val docId = cursor.getString(idIdx) ?: continue
                    if (displayName == subfolderName) return@use docId
                    if (caseInsensitiveMatch == null && displayName.equals(subfolderName, ignoreCase = true)) {
                        caseInsensitiveMatch = docId
                    }
                }
                caseInsensitiveMatch
            }
        }.onFailure { Log.w(TAG, "SAF subfolder lookup failed for $subfolderName: ${it.message}") }.getOrNull()
    }

    private fun ensureSafSubfolderDocId(
        context: Context,
        treeUri: Uri,
        subfolderName: String,
    ): String? {
        findSafSubfolderDocId(context, treeUri, subfolderName)?.let { return it }
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return null
        val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
        val created = runCatching {
            DocumentsContract.createDocument(
                context.contentResolver,
                rootDocUri,
                DocumentsContract.Document.MIME_TYPE_DIR,
                subfolderName,
            )
        }.onFailure { Log.w(TAG, "SAF create subfolder failed for $subfolderName: ${it.message}") }.getOrNull()
            ?: return null
        val docId = runCatching { DocumentsContract.getDocumentId(created) }.getOrNull() ?: return null
        safSubfolderCache["$treeUri|$subfolderName"] = docId
        return docId
    }

    private fun ensureSafNoMedia(
        context: Context,
        treeUri: Uri,
        parentDocId: String,
        subfolderName: String,
    ) {
        if (!allowsNoMedia(subfolderName)) return
        val key = "saf|$treeUri|$subfolderName"
        if (key in ensuredNoMediaFolders) return
        runCatching {
            if (findSafDocumentInFolder(context, treeUri, parentDocId, NO_MEDIA_FILE_NAME) != null) {
                ensuredNoMediaFolders.add(key)
                return@runCatching
            }
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
            val created = DocumentsContract.createDocument(
                context.contentResolver,
                parentDocUri,
                MIME_OCTET_STREAM,
                NO_MEDIA_FILE_NAME,
            )
            if (created != null) {
                context.contentResolver.openOutputStream(created, "wt")?.use { /* empty .nomedia marker */ }
                ensuredNoMediaFolders.add(key)
            }
        }.onFailure {
            Log.w(TAG, "SAF .nomedia creation failed for $subfolderName: ${it.message}")
        }
    }

    private fun writeSafCompanionFile(
        context: Context,
        treeUri: Uri,
        subfolderName: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
    ): Uri? {
        if (!allowsNoMedia(subfolderName)) return null
        repeat(2) { attempt ->
            val folderDocId = ensureSafSubfolderDocId(context, treeUri, subfolderName) ?: return null
            ensureSafNoMedia(context, treeUri, folderDocId, subfolderName)
            findSafDocumentInFolder(context, treeUri, folderDocId, fileName)?.let { existingDoc ->
                runCatching { DocumentsContract.deleteDocument(context.contentResolver, existingDoc) }
            }
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, folderDocId)
            val created = runCatching {
                DocumentsContract.createDocument(context.contentResolver, parentDocUri, mimeType, fileName)
            }.onFailure { cause ->
                Log.w(TAG, "SAF companion createDocument failed for $subfolderName/$fileName: ${cause.message}")
            }.getOrNull()
            if (created != null) {
                val wrote = runCatching {
                    context.contentResolver.openOutputStream(created, "wt")?.use { out ->
                        out.write(bytes)
                        true
                    } ?: false
                }.getOrDefault(false)
                if (wrote) return created
                runCatching { DocumentsContract.deleteDocument(context.contentResolver, created) }
                return null
            }
            if (attempt == 0) {
                safSubfolderCache.remove("$treeUri|$subfolderName")
                ensuredNoMediaFolders.remove("saf|$treeUri|$subfolderName")
            }
        }
        return null
    }

    /**
     * Reads a companion file from the given SAF tree URI's [subfolderName] without
     * creating any folder. Accepts either a tree URI or a document URI inside a tree
     * (including nested `<bundle>/Audio/<track>` hierarchies when the user picked a
     * parent folder such as `Downloads` or `Music`).
     */
    fun readSafCompanionFile(
        context: Context,
        treeOrDocUri: Uri,
        subfolderName: String,
        fileName: String,
    ): ByteArray? {
        val treeUri = rootTreeUri(treeOrDocUri) ?: return null
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()

        // 1. If treeOrDocUri points to a file inside a nested .../Audio/ folder, check sibling .../<subfolderName>/<fileName>.
        val docId = runCatching { DocumentsContract.getDocumentId(treeOrDocUri) }.getOrNull()
        if (!docId.isNullOrBlank() && docId != rootDocId && ':' in docId) {
            val volume = docId.substringBefore(':')
            val rel = docId.substringAfter(':').trim('/')
            val parentRel = rel.substringBeforeLast('/', "")
            if (parentRel.isNotEmpty() && parentRel.substringAfterLast('/').equals(SUBFOLDER_AUDIO, ignoreCase = true)) {
                val bundleRel = parentRel.substringBeforeLast('/', "")
                val bundleDocId = if (bundleRel.isEmpty()) "$volume:" else "$volume:$bundleRel"
                val nestedFolderId = findSafSubfolderDocIdInParent(context, treeUri, bundleDocId, subfolderName)
                if (nestedFolderId != null) {
                    findSafDocumentInFolder(context, treeUri, nestedFolderId, fileName)?.let { nestedDoc ->
                        readSafBytes(context, nestedDoc, "$subfolderName/$fileName")?.let { return it }
                    }
                }
            }
        }

        // 2. Otherwise check <treeRoot>/<subfolderName>/<fileName>.
        val folderDocId = findSafSubfolderDocId(context, treeUri, subfolderName) ?: return null
        val docUri = findSafDocumentInFolder(context, treeUri, folderDocId, fileName) ?: return null
        return readSafBytes(context, docUri, "$subfolderName/$fileName")
    }

    /**
     * Reads a file sitting directly alongside [docUri] inside the same SAF directory
     * (for example `Track.lrc` right beside `Track.m4a`).
     */
    fun readSafSameDirFile(
        context: Context,
        docUri: Uri,
        fileName: String,
    ): ByteArray? {
        val treeUri = rootTreeUri(docUri) ?: return null
        val docId = runCatching { DocumentsContract.getDocumentId(docUri) }.getOrNull() ?: return null
        if (':' !in docId) return null
        val volume = docId.substringBefore(':')
        val rel = docId.substringAfter(':').trim('/')
        if ('/' !in rel) return null
        val parentRel = rel.substringBeforeLast('/', "")
        val parentDocId = if (parentRel.isEmpty()) "$volume:" else "$volume:$parentRel"
        val siblingUri = findSafDocumentInFolder(context, treeUri, parentDocId, fileName) ?: return null
        return readSafBytes(context, siblingUri, fileName)
    }

    /** Best-effort filename stem (`Artist - Title`) for a SAF document URI. */
    fun safDocumentStem(context: Context, docUri: Uri): String? {
        val fromId = runCatching { DocumentsContract.getDocumentId(docUri) }.getOrNull()
            ?.substringAfter(':', "")
            ?.substringAfterLast('/')
            ?.substringBeforeLast('.')
            ?.takeIf { it.isNotBlank() }
        if (fromId != null) return fromId
        return runCatching {
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                if (nameCol < 0) return@use null
                cursor.getString(nameCol)?.substringBeforeLast('.')?.takeIf { it.isNotBlank() }
            }
        }.getOrNull()
    }

    private fun readSafBytes(context: Context, docUri: Uri, label: String): ByteArray? =
        runCatching {
            context.contentResolver.openInputStream(docUri)?.use { it.readBytes() }
        }.onFailure {
            Log.w(TAG, "SAF companion read failed for $label: ${it.message}")
        }.getOrNull()

    /**
     * Writes a companion file (`.lrc`, `.json`, `.jpg`) into the organized bundle
     * subfolder ([SUBFOLDER_LYRICS], [SUBFOLDER_INFO], or [SUBFOLDER_THUMBNAILS]).
     *
     * Returns null when custom/device download location is disabled. Ensures
     * `.nomedia` exists in non-audio companion folders and never touches [SUBFOLDER_AUDIO].
     */
    fun writeCompanionFile(
        context: Context,
        subfolderName: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
    ): Uri? {
        require(allowsNoMedia(subfolderName)) {
            "Refusing to write companion file into non-companion folder: $subfolderName"
        }
        if (!AppSettings.saveToCustomDownloadLocation.value) return null
        val customUri = AppSettings.customDownloadLocationUri.value
        if (!customUri.isNullOrBlank()) {
            val parsedUri = Uri.parse(customUri)
            if (DocumentsContract.isTreeUri(parsedUri)) {
                return writeSafCompanionFile(context, parsedUri, subfolderName, fileName, mimeType, bytes)
            }
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                val folder = LocalMediaRepository.selectedFolder(customUri) ?: return null
                return writeLegacyCompanionFile(File(folder.absolutePath, subfolderName), subfolderName, fileName, bytes)
            }
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val relativeSubdir = "$CUSTOM_DEFAULT_RELATIVE_ROOT/$subfolderName"
            ensureMediaStoreNoMedia(context, relativeSubdir, subfolderName)
            writeMediaStoreDownload(context, relativeSubdir, fileName, mimeType, bytes)
        } else {
            writeLegacyCompanionFile(File(customDefaultLegacyRootDir(), subfolderName), subfolderName, fileName, bytes)
        }
    }

    /**
     * Reads a companion file from the default custom public bundle
     * (`Download/Music/ChordPlay/Downloads/<subfolderName>/<fileName>`) or the
     * active custom SAF tree when configured. Never creates folders or files.
     */
    fun readCompanionFile(
        context: Context,
        subfolderName: String,
        fileName: String,
    ): ByteArray? {
        val customUri = AppSettings.customDownloadLocationUri.value
        if (AppSettings.saveToCustomDownloadLocation.value && !customUri.isNullOrBlank()) {
            val parsedUri = Uri.parse(customUri)
            if (DocumentsContract.isTreeUri(parsedUri)) {
                readSafCompanionFile(context, parsedUri, subfolderName, fileName)?.let { return it }
            } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                val folder = LocalMediaRepository.selectedFolder(customUri)
                if (folder != null) {
                    val file = File(File(folder.absolutePath, subfolderName), fileName)
                    if (file.isFile && file.canRead()) {
                        return runCatching { file.readBytes() }.getOrNull()
                    }
                }
            }
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            readMediaStoreDownload(context, "$CUSTOM_DEFAULT_RELATIVE_ROOT/$subfolderName", fileName)
        } else {
            val file = File(File(customDefaultLegacyRootDir(), subfolderName), fileName)
            if (file.isFile && file.canRead()) {
                runCatching { file.readBytes() }.getOrNull()
            } else {
                null
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun ensureMediaStoreNoMedia(
        context: Context,
        relativeSubdir: String,
        subfolderName: String,
    ) {
        if (!allowsNoMedia(subfolderName)) return
        val key = "ms|$relativeSubdir"
        if (key in ensuredNoMediaFolders) return
        runCatching {
            val resolver = context.contentResolver
            val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
            val normalizedRelPath = "$relativeSubdir/"
            val alreadyExists = resolver.query(
                collection,
                arrayOf(MediaStore.MediaColumns._ID),
                "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} = ?",
                arrayOf(NO_MEDIA_FILE_NAME, normalizedRelPath),
                null,
            )?.use { cursor -> cursor.moveToFirst() } == true
            if (alreadyExists) {
                ensuredNoMediaFolders.add(key)
                return@runCatching
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, NO_MEDIA_FILE_NAME)
                put(MediaStore.MediaColumns.MIME_TYPE, MIME_OCTET_STREAM)
                put(MediaStore.MediaColumns.RELATIVE_PATH, normalizedRelPath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(collection, values) ?: return@runCatching
            val wrote = runCatching {
                resolver.openOutputStream(uri, "wt")?.use { /* empty .nomedia marker */ }
                true
            }.getOrDefault(false)
            if (wrote) {
                resolver.update(
                    uri,
                    ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                    null,
                    null,
                )
                ensuredNoMediaFolders.add(key)
            } else {
                runCatching { resolver.delete(uri, null, null) }
            }
        }.onFailure {
            Log.w(TAG, "MediaStore .nomedia creation failed for $relativeSubdir: ${it.message}")
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun writeMediaStoreDownload(
        context: Context,
        relativeSubdir: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
    ): Uri? = runCatching {
        val resolver = context.contentResolver
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val normalizedRelPath = "$relativeSubdir/"
        val existingUri = resolver.query(
            collection,
            arrayOf(MediaStore.MediaColumns._ID),
            "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} = ?",
            arrayOf(fileName, normalizedRelPath),
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                ContentUris.withAppendedId(collection, cursor.getLong(0))
            } else {
                null
            }
        }
        if (existingUri != null) {
            val updated = runCatching {
                resolver.openOutputStream(existingUri, "wt")?.use { out ->
                    out.write(bytes)
                    true
                } ?: false
            }.getOrDefault(false)
            if (updated) return@runCatching existingUri
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, normalizedRelPath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val insertedUri = resolver.insert(collection, values) ?: return@runCatching null
        val wrote = runCatching {
            resolver.openOutputStream(insertedUri, "wt")?.use { out ->
                out.write(bytes)
                true
            } ?: false
        }.getOrDefault(false)
        if (wrote) {
            resolver.update(
                insertedUri,
                ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                null,
                null,
            )
            insertedUri
        } else {
            runCatching { resolver.delete(insertedUri, null, null) }
            null
        }
    }.onFailure {
        Log.w(TAG, "MediaStore companion write failed for $relativeSubdir/$fileName: ${it.message}")
    }.getOrNull()

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun readMediaStoreDownload(
        context: Context,
        relativeSubdir: String,
        fileName: String,
    ): ByteArray? = runCatching {
        val resolver = context.contentResolver
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val normalizedRelPath = "$relativeSubdir/"
        val uri = resolver.query(
            collection,
            arrayOf(MediaStore.MediaColumns._ID),
            "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} = ?",
            arrayOf(fileName, normalizedRelPath),
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                ContentUris.withAppendedId(collection, cursor.getLong(0))
            } else {
                null
            }
        } ?: return@runCatching null
        resolver.openInputStream(uri)?.use { it.readBytes() }
    }.onFailure {
        Log.w(TAG, "MediaStore companion read failed for $relativeSubdir/$fileName: ${it.message}")
    }.getOrNull()

    private fun writeLegacyCompanionFile(
        dir: File,
        subfolderName: String,
        fileName: String,
        bytes: ByteArray,
    ): Uri? = runCatching {
        if (!dir.exists() && !dir.mkdirs()) return@runCatching null
        if (allowsNoMedia(subfolderName)) {
            runCatching {
                val nomedia = File(dir, NO_MEDIA_FILE_NAME)
                if (!nomedia.exists()) nomedia.createNewFile()
            }
        }
        val target = File(dir, fileName)
        val part = File(dir, ".$fileName.part")
        try {
            part.writeBytes(bytes)
            if (!part.renameTo(target)) {
                part.copyTo(target, overwrite = true)
            }
        } finally {
            part.delete()
        }
        Uri.fromFile(target)
    }.onFailure {
        Log.w(TAG, "Legacy companion write failed for $subfolderName/$fileName: ${it.message}")
    }.getOrNull()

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
                    var docUri: Uri? = null
                    repeat(2) { attempt ->
                        val audioDocId = ensureSafSubfolderDocId(context, parsedUri, SUBFOLDER_AUDIO)
                            ?: error("Could not create $SUBFOLDER_AUDIO folder in selected download folder")
                        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(parsedUri, audioDocId)
                        findSafDocumentInFolder(context, parsedUri, audioDocId, name)?.let { existingDoc ->
                            runCatching { DocumentsContract.deleteDocument(context.contentResolver, existingDoc) }
                        }
                        docUri = runCatching {
                            DocumentsContract.createDocument(context.contentResolver, parentDocUri, mimeType, name)
                        }.onFailure { cause ->
                            Log.w(TAG, "SAF createDocument failed for $SUBFOLDER_AUDIO/$name: ${cause.message}")
                        }.getOrNull()
                        if (docUri != null) return@repeat
                        if (attempt == 0) {
                            safSubfolderCache.remove("$parsedUri|$SUBFOLDER_AUDIO")
                        }
                    }
                    return Pending(
                        context = context,
                        uri = docUri ?: error("Could not create $name in selected download folder"),
                        name = name,
                        part = null,
                        target = null,
                        isSafDocument = true,
                    )
                }
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    val selected = LocalMediaRepository.selectedFolder(customUri)
                        ?: error("Selected download folder is unavailable")
                    val folder = File(selected.absolutePath, SUBFOLDER_AUDIO)
                    if (!folder.exists() && !folder.mkdirs()) error("Could not create ${folder.path}")
                    val target = File(folder, name)
                    val part = File(folder, ".$name.part")
                    part.delete()
                    return Pending(context, Uri.fromFile(target), name, part = part, target = target)
                }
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
            val folder = File(customDefaultLegacyRootDir(), SUBFOLDER_AUDIO)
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

    @Suppress("DEPRECATION")
    private fun customDefaultLegacyRootDir() = File(
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
        "Music/$FOLDER/$DOWNLOADS_BUNDLE_FOLDER",
    )

    private fun privateFile(context: Context, name: String) =
        File(File(context.filesDir, "downloads"), name)
}
