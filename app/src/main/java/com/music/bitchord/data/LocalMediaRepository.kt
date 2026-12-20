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

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.music.bitchord.data.DebugLog as Log
import androidx.core.content.ContextCompat
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.download.DownloadStore
import com.music.bitchord.download.Downloads
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

object LocalMediaRepository {

    private const val TAG = "ChordPlay"
    private const val MIN_LOCAL_MUSIC_DURATION_MS = 30_000L
    const val LOCAL_ART_SCHEME = "localart"

    data class DiscoveredAudioFolder(
        val path: String,
        val label: String,
        val trackCount: Int,
    )

    /**
     * Builds a `localart://` Coil URI that resolves sibling `Thumbnails/<stem>.jpg`
     * first, then embedded artwork (via `MediaMetadataRetriever` and [com.music.bitchord.data.remote.EmbeddedArt]),
     * and finally any MediaStore album-art fallback URI.
     */
    fun localArtUri(
        audioUri: String,
        localPath: String? = null,
        fallbackAlbumArtUri: String? = null,
    ): String {
        val builder = Uri.Builder()
            .scheme(LOCAL_ART_SCHEME)
            .authority("track")
            .appendQueryParameter("uri", audioUri)
        if (!localPath.isNullOrBlank()) {
            builder.appendQueryParameter("path", localPath)
        }
        if (!fallbackAlbumArtUri.isNullOrBlank()) {
            builder.appendQueryParameter("albumart", fallbackAlbumArtUri)
        }
        return builder.build().toString()
    }

    // `mp4` only ever reaches this list as an audio row — MediaStore files a
    // video .mp4 under Video, not Audio — so it is the audio-only MP4s Dolby
    // and Apple music downloads come as (AC-4, E-AC-3, ALAC). `dsf`/`dff` are
    // DSD, which DsdExtractor plays.
    private val localMusicExtensions = setOf(
        "mp3", "m4a", "mp4", "flac", "ogg", "opus", "aac", "webm", "dsf", "dff",
    )

    private val nonMusicPathSegments = listOf(
        "/alarms/",
        "/notifications/",
        "/ringtones/",
        "/podcasts/",
        "/audiobooks/",
        "/recordings/",
        "/voice recorder/",
        "/sound_recorder/",
        "/call_rec/",
        "/whatsapp voice notes/",
    )

    /** Check if storage/audio permission is granted to query device local music. */
    fun hasStoragePermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE,
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    /**
     * Retrieves all songs in the `Music/ChordPlay` directory, combining app downloads
     * with any local audio files present in that folder.
     *
     * The download record is the better source for a title and a credit — it
     * holds what the catalogue row said, not what a scanner guessed off a
     * filename — but it only started carrying the album at all recently, and
     * an album page's rows never name their own release. So whatever the media
     * scanner read off each file is collected alongside and used to fill the
     * gaps, which is what keeps the Albums tab from being empty for everything
     * downloaded before that field existed.
     */
    suspend fun getDownloadedSongs(context: Context): List<Song> = withContext(Dispatchers.IO) {
        val appDownloads = Downloads.getDownloadedSongs(context)
        val knownUris = appDownloads.mapNotNull { it.localUri }.toSet()
        val extraSongs = mutableListOf<Song>()

        /** uri to what the media scanner read off that file. */
        val scanned = mutableMapOf<String, ScannedTags>()

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val projection = arrayOf(
                    MediaStore.Audio.Media._ID,
                    MediaStore.Audio.Media.DISPLAY_NAME,
                    MediaStore.Audio.Media.RELATIVE_PATH,
                    MediaStore.Audio.Media.ALBUM,
                    MediaStore.Audio.Media.ALBUM_ID,
                    MediaStore.Audio.Media.DATA,
                    MediaStore.Audio.Media.DATE_ADDED,
                    MediaStore.Audio.Media.DATE_MODIFIED,
                )
                val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
                val selectionArgs = arrayOf("%${DownloadStore.FOLDER}%")

                context.contentResolver.query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    selection,
                    selectionArgs,
                    null,
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                    val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                    val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                    val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                    val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                    val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                    val dateModifiedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)
                    val albumArtBaseUri = Uri.parse("content://media/external/audio/albumart")

                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idCol)
                        val name = cursor.getString(nameCol) ?: continue
                        val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id).toString()
                        val albumId = cursor.getLong(albumIdCol)
                        val readablePath = if (dataCol >= 0) {
                            cursor.getString(dataCol)
                                ?.takeIf { it.isNotBlank() }
                                ?.let(::File)
                                ?.takeIf { it.isFile && it.canRead() }
                                ?.absolutePath
                        } else {
                            null
                        }
                        val tags = ScannedTags(
                            albumName = cursor.getString(albumCol).cleanTag(),
                            artworkUrl = if (albumId > 0) {
                                ContentUris.withAppendedId(albumArtBaseUri, albumId).toString()
                            } else {
                                null
                            },
                            dateAddedSeconds = cursor.getLong(dateAddedCol),
                            dateModifiedSeconds = cursor.getLong(dateModifiedCol),
                            localPath = readablePath,
                        )
                        scanned[contentUri] = tags
                        if (contentUri !in knownUris && isAudioFileName(name)) {
                            extraSongs.add(buildSongFromUri(context, contentUri, name, tags))
                        }
                    }
                }
            } else {
                val folder = File(
                    android.os.Environment.getExternalStoragePublicDirectory(
                        android.os.Environment.DIRECTORY_MUSIC,
                    ),
                    DownloadStore.FOLDER,
                )
                if (folder.exists() && folder.isDirectory) {
                    folder.listFiles()?.forEach { file ->
                        if (file.isFile && isAudioFileName(file.name)) {
                            val uriStr = Uri.fromFile(file).toString()
                            if (uriStr !in knownUris) {
                                val modified = file.lastModified().takeIf { it > 0 }?.div(1_000)
                                val readablePath = file.takeIf { it.isFile && it.canRead() }?.absolutePath
                                extraSongs.add(
                                    buildSongFromUri(
                                        context,
                                        uriStr,
                                        file.name,
                                        ScannedTags(null, null, modified, modified, readablePath),
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }.onFailure { Log.w(TAG, "Failed scanning Music/ChordPlay directory: ${it.message}") }

        val filled = appDownloads.map { song ->
            val uri = song.localUri ?: return@map song
            val tags = scanned[uri] ?: return@map song
            song.copy(
                albumName = song.albumName ?: tags.albumName,
                localPath = song.localPath ?: tags.localPath,
                localDateAddedSeconds = tags.dateAddedSeconds,
                localDateModifiedSeconds = tags.dateModifiedSeconds,
            )
        }

        (filled + extraSongs).distinctBy { it.localUri ?: it.videoId }
    }

    /**
     * The parts of a scanner row worth reading back — everything else about a
     * download is better known from the record that made it.
     */
    private class ScannedTags(
        val albumName: String?,
        val artworkUrl: String?,
        val dateAddedSeconds: Long?,
        val dateModifiedSeconds: Long?,
        val localPath: String? = null,
    )

    /** What MediaStore writes into a column it has nothing for. */
    private fun String?.cleanTag(): String? =
        takeUnless { it.isNullOrBlank() || it == "<unknown>" }

    /**
     * Enumerates device folders containing audio files (MediaStore.Audio plus WebM
     * entries in MediaStore.Files) along with their track counts.
     */
    suspend fun discoverAudioFolders(context: Context): List<DiscoveredAudioFolder> = withContext(Dispatchers.IO) {
        if (!hasStoragePermission(context)) return@withContext emptyList()
        val filterNonMusic = AppSettings.filterNonMusicAudio.value
        val counts = LinkedHashMap<String, Int>()
        val labels = LinkedHashMap<String, String>()
        val displayPaths = LinkedHashMap<String, String>()
        val seenPaths = HashSet<String>()
        val seenKeys = HashSet<String>()

        fun record(path: String?, displayName: String) {
            if (path.isNullOrBlank()) return
            if (isAlreadySeen(path, null, displayName, seenPaths, seenKeys)) return
            val clean = path.replace('\\', '/').trimEnd('/')
            val parent = clean.substringBeforeLast('/', "")
            if (parent.isBlank()) return
            val normParent = parent.normalizedPath()
            markSeen(path, displayName, seenPaths, seenKeys)
            counts[normParent] = (counts[normParent] ?: 0) + 1
            if (normParent !in labels) {
                labels[normParent] = parent.substringAfterLast('/').ifBlank { parent }
                displayPaths[normParent] = parent
            }
        }

        // 1. MediaStore.Audio
        val audioSelection = if (filterNonMusic) {
            buildMusicSelection()
        } else {
            null
        }
        val audioSelectionArgs = if (filterNonMusic) {
            arrayOf(MIN_LOCAL_MUSIC_DURATION_MS.toString())
        } else {
            null
        }
        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                arrayOf(
                    MediaStore.Audio.Media.DISPLAY_NAME,
                    MediaStore.Audio.Media.DURATION,
                    MediaStore.Audio.Media.DATA,
                ),
                audioSelection,
                audioSelectionArgs,
                null,
            )?.use { cursor ->
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                while (cursor.moveToNext()) {
                    val displayName = cursor.getString(nameCol).orEmpty()
                    val durationMs = cursor.getLong(durationCol)
                    val path = cursor.getString(dataCol)
                    if (filterNonMusic && !isEligibleLocalMusic(durationMs, displayName, path)) continue
                    record(path, displayName)
                }
            }
        }.onFailure { Log.w(TAG, "Failed discovering MediaStore audio folders: ${it.message}") }

        // 2. MediaStore.Files WebM audio
        runCatching {
            val filesUri = MediaStore.Files.getContentUri("external")
            context.contentResolver.query(
                filesUri,
                arrayOf(
                    MediaStore.Files.FileColumns.DISPLAY_NAME,
                    MediaStore.Files.FileColumns.DATA,
                ),
                "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?",
                arrayOf("%.webm"),
                null,
            )?.use { cursor ->
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATA)
                while (cursor.moveToNext()) {
                    val displayName = cursor.getString(nameCol).orEmpty()
                    if (!displayName.endsWith(".webm", ignoreCase = true)) continue
                    val path = cursor.getString(dataCol)
                    if (filterNonMusic && !isEligibleLocalMusic(0L, displayName, path)) continue
                    record(path, displayName)
                }
            }
        }.onFailure { Log.w(TAG, "Failed discovering MediaStore WebM folders: ${it.message}") }

        counts.entries
            .map { (normPath, count) ->
                DiscoveredAudioFolder(
                    path = displayPaths[normPath] ?: normPath,
                    label = labels[normPath] ?: normPath.substringAfterLast('/'),
                    trackCount = count,
                )
            }
            .sortedWith(compareBy({ it.label.lowercase(Locale.ROOT) }, { it.path.lowercase(Locale.ROOT) }))
    }

    private fun buildMusicSelection(): String = buildString {
        append("${MediaStore.Audio.Media.IS_MUSIC} != 0")
        // A duration of 0 or NULL is the scanner failing to read one,
        // not a short clip — fragmented MP4 (how ALAC downloads often
        // come) reads as 0, high-rate DSD as NULL — so it is let
        // through to the extension and path checks rather than
        // dropped as too short.
        append(
            " AND (${MediaStore.Audio.Media.DURATION} >= ?" +
                " OR ${MediaStore.Audio.Media.DURATION} <= 0" +
                " OR ${MediaStore.Audio.Media.DURATION} IS NULL)",
        )
        append(" AND ${MediaStore.Audio.Media.IS_ALARM} = 0")
        append(" AND ${MediaStore.Audio.Media.IS_NOTIFICATION} = 0")
        append(" AND ${MediaStore.Audio.Media.IS_RINGTONE} = 0")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            append(" AND ${MediaStore.Audio.Media.IS_PODCAST} = 0")
        }
    }

    /**
     * Queries MediaStore (and, when needed, SAF / MediaStore.Files) for audio
     * files available on the device.
     *
     * MediaStore.Audio often omits `.webm` audio files (Android indexes WebM
     * under Video/None rather than Audio), so a user who points Local Music at
     * a folder containing `.webm` downloads — or scans all folders — needs
     * SAF tree traversal (for selected folders) and `MediaStore.Files` (for
     * all folders) as a fallback, deduplicated against whatever MediaStore.Audio
     * already returned.
     */
    suspend fun getLocalMusic(context: Context): List<Song> = withContext(Dispatchers.IO) {
        val hasPermission = hasStoragePermission(context)
        val filterNonMusic = AppSettings.filterNonMusicAudio.value
        val useAllFolders = AppSettings.localMusicUseAllFolders.value
        val selectedRaw = AppSettings.localMusicSelectedFolders.value
        val customSafUris = AppSettings.localMusicCustomSafUris.value
        if (!AppSettings.hasAnyLocalFolderAccess(hasPermission)) return@withContext emptyList()
        if (!useAllFolders && selectedRaw.isEmpty()) return@withContext emptyList()

        val activeSafUris = if (useAllFolders) {
            customSafUris
        } else {
            selectedRaw.filter { it.startsWith("content://", ignoreCase = true) }.toSet()
        }
        val selectedNormalizedPaths: Set<String>? = if (useAllFolders) {
            null
        } else {
            buildSet {
                selectedRaw.forEach { entry ->
                    if (entry.startsWith("content://", ignoreCase = true)) {
                        selectedFolder(entry)?.absolutePath?.let(::add)
                    } else if (entry.isNotBlank()) {
                        add(entry.normalizedPath())
                    }
                }
            }
        }

        val songs = mutableListOf<Song>()
        val seenPaths = HashSet<String>()
        val seenKeys = HashSet<String>()
        // This scan runs over every audio file on the device, which includes
        // whatever this app has downloaded into Music/ChordPlay alongside
        // everything else — but by content URI, the only thing MediaStore
        // offers here, that download is indistinguishable from a file the
        // user copied on by hand. Reversing [Downloads.saved] hands a
        // downloaded track its real YouTube id back, which is what lets
        // PlaybackTracker recognise it as a video worth registering a play
        // for — a content URI fails its id check on purpose, since most rows
        // here really are just local files with nothing to sync.
        val videoIdByUri = Downloads.saved.value.entries.associate { (id, uri) -> uri to id }

        val shouldQueryMediaStore = hasPermission && (useAllFolders || !selectedNormalizedPaths.isNullOrEmpty())
        if (shouldQueryMediaStore) {
            val projection = arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.DISPLAY_NAME,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.ALBUM_ID,
                MediaStore.Audio.Media.TRACK,
                MediaStore.Audio.Media.DURATION,
                MediaStore.Audio.Media.DATA,
                MediaStore.Audio.Media.DATE_ADDED,
                MediaStore.Audio.Media.DATE_MODIFIED,
            )

            val selection = if (filterNonMusic) buildMusicSelection() else null
            val selectionArgs = if (filterNonMusic) {
                arrayOf(MIN_LOCAL_MUSIC_DURATION_MS.toString())
            } else {
                null
            }
            val sortOrder = "${MediaStore.Audio.Media.TITLE} ASC"

            runCatching {
                context.contentResolver.query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    selection,
                    selectionArgs,
                    sortOrder,
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                    val displayNameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                    val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                    val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                    val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                    val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                    val trackCol = cursor.getColumnIndex(MediaStore.Audio.Media.TRACK)
                    val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                    val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                    val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                    val dateModifiedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)

                    val albumArtBaseUri = Uri.parse("content://media/external/audio/albumart")

                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idCol)
                        val displayName = cursor.getString(displayNameCol).orEmpty()
                        val rawTitle = cursor.getString(titleCol)
                        val rawArtist = cursor.getString(artistCol)
                        val rawAlbum = cursor.getString(albumCol)
                        val albumId = cursor.getLong(albumIdCol)
                        val (discNumber, trackNumber) = if (trackCol >= 0) {
                            decodeMediaStoreTrack(cursor.getInt(trackCol))
                        } else {
                            null to null
                        }
                        val durationMs = cursor.getLong(durationCol)
                        val path = cursor.getString(dataCol)

                        if (filterNonMusic && !isEligibleLocalMusic(durationMs, displayName, path)) continue
                        if (selectedNormalizedPaths != null && !isInAnySelectedFolder(path, selectedNormalizedPaths)) continue

                        val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id).toString()
                        val title = rawTitle.cleanTag()?.removeAudioExtension()
                            ?: displayName.substringBeforeLast('.').takeIf { it.isNotBlank() }
                            ?: "Track $id"
                        val artist = rawArtist.takeUnless { it.isNullOrBlank() || it == "<unknown>" } ?: "Unknown Artist"
                        val albumName = rawAlbum.takeUnless { it.isNullOrBlank() || it == "<unknown>" }
                        val fallbackArt = if (albumId > 0) ContentUris.withAppendedId(albumArtBaseUri, albumId).toString() else null
                        val artworkUrl = localArtUri(contentUri, path, fallbackArt)
                        val durationText = durationMs.takeIf { it > 0 }?.let(::formatDuration)

                        markSeen(path, displayName, seenPaths, seenKeys)
                        songs.add(
                            Song(
                                videoId = videoIdByUri[contentUri] ?: contentUri,
                                title = title,
                                artist = artist,
                                thumbnailUrl = artworkUrl,
                                durationText = durationText,
                                albumName = albumName,
                                localUri = contentUri,
                                localPath = path,
                                localDateAddedSeconds = cursor.getLong(dateAddedCol),
                                localDateModifiedSeconds = cursor.getLong(dateModifiedCol),
                                trackNumber = trackNumber,
                                discNumber = discNumber,
                            ),
                        )
                    }
                }
            }.onFailure { Log.w(TAG, "Failed scanning device local music: ${it.message}") }

            scanMediaStoreWebmFiles(
                context = context,
                selectedNormalizedPaths = selectedNormalizedPaths,
                filterNonMusic = filterNonMusic,
                videoIdByUri = videoIdByUri,
                seenPaths = seenPaths,
                seenKeys = seenKeys,
                outSongs = songs,
            )
        }

        for (safUri in activeSafUris) {
            val folder = selectedFolder(safUri)
            val safSucceeded = scanSelectedTree(
                context = context,
                treeUriString = safUri,
                folder = folder,
                filterNonMusic = filterNonMusic,
                videoIdByUri = videoIdByUri,
                seenPaths = seenPaths,
                seenKeys = seenKeys,
                outSongs = songs,
            )
            if (!safSucceeded && folder != null) {
                scanDirectoryFiles(
                    context = context,
                    rootDir = File(folder.absolutePath),
                    filterNonMusic = filterNonMusic,
                    videoIdByUri = videoIdByUri,
                    seenPaths = seenPaths,
                    seenKeys = seenKeys,
                    outSongs = songs,
                )
            }
        }

        songs.sortedBy { it.title.lowercase(Locale.ROOT) }
    }

    private fun scanSelectedTree(
        context: Context,
        treeUriString: String,
        folder: SelectedFolder?,
        filterNonMusic: Boolean,
        videoIdByUri: Map<String, String>,
        seenPaths: MutableSet<String>,
        seenKeys: MutableSet<String>,
        outSongs: MutableList<Song>,
    ): Boolean {
        val treeUri = runCatching { Uri.parse(treeUriString) }.getOrNull() ?: return false
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return false
        val visitedDirs = HashSet<String>()
        var rootCursorOpened = false

        fun walk(docId: String, parentDirName: String, relativeDir: String) {
            if (!visitedDirs.add(docId)) return
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            )
            runCatching {
                context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    if (docId == rootDocId) rootCursorOpened = true
                    val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val modifiedCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                    while (cursor.moveToNext()) {
                        val childId = if (idCol >= 0) cursor.getString(idCol) else null
                        val displayName = if (nameCol >= 0) cursor.getString(nameCol) else null
                        if (childId.isNullOrBlank() || displayName.isNullOrBlank()) continue
                        val mime = if (mimeCol >= 0) cursor.getString(mimeCol) else null
                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            val nextRel = if (relativeDir.isEmpty()) displayName else "$relativeDir/$displayName"
                            walk(childId, displayName, nextRel)
                            continue
                        }
                        if (!isSupportedTreeAudioName(displayName, filterNonMusic)) continue

                        val approxPath = folder?.let {
                            val rel = if (relativeDir.isEmpty()) displayName else "$relativeDir/$displayName"
                            "${it.absolutePath}/$rel"
                        }
                        if (isAlreadySeen(approxPath, parentDirName, displayName, seenPaths, seenKeys)) continue

                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId).toString()
                        val modifiedSec = if (modifiedCol >= 0) {
                            cursor.getLong(modifiedCol).takeIf { it > 0 }?.div(1_000)
                        } else {
                            null
                        }
                        val extracted = extractSongWithDuration(
                            context = context,
                            uriStr = docUri,
                            fileName = displayName,
                            scanned = ScannedTags(null, null, modifiedSec, modifiedSec),
                            localPath = approxPath,
                        )
                        if (filterNonMusic && !isEligibleLocalMusic(extracted.durationMs, displayName, approxPath)) {
                            continue
                        }
                        markSeen(approxPath, displayName, seenPaths, seenKeys, parentDirName)
                        val resolvedVideoId = videoIdByUri[docUri] ?: extracted.song.videoId
                        outSongs.add(
                            if (resolvedVideoId != extracted.song.videoId) {
                                extracted.song.copy(videoId = resolvedVideoId)
                            } else {
                                extracted.song
                            },
                        )
                    }
                }
            }.onFailure {
                Log.w(TAG, "Failed scanning selected SAF folder ($docId): ${it.message}")
            }
        }

        val rootParentName = folder?.label?.substringAfterLast('/')?.ifBlank { "" }.orEmpty()
        walk(rootDocId, rootParentName, "")
        return rootCursorOpened
    }

    private fun scanDirectoryFiles(
        context: Context,
        rootDir: File,
        filterNonMusic: Boolean,
        videoIdByUri: Map<String, String>,
        seenPaths: MutableSet<String>,
        seenKeys: MutableSet<String>,
        outSongs: MutableList<Song>,
    ) {
        if (!rootDir.exists() || !rootDir.isDirectory) return
        runCatching {
            rootDir.walkTopDown().forEach { file ->
                if (!file.isFile) return@forEach
                if (!isSupportedTreeAudioName(file.name, filterNonMusic)) return@forEach
                val absPath = file.absolutePath
                val parentName = file.parentFile?.name.orEmpty()
                if (isAlreadySeen(absPath, parentName, file.name, seenPaths, seenKeys)) return@forEach

                val fileUri = Uri.fromFile(file).toString()
                val modifiedSec = file.lastModified().takeIf { it > 0 }?.div(1_000)
                val extracted = extractSongWithDuration(
                    context = context,
                    uriStr = fileUri,
                    fileName = file.name,
                    scanned = ScannedTags(null, null, modifiedSec, modifiedSec),
                    localPath = absPath,
                )
                if (filterNonMusic && !isEligibleLocalMusic(extracted.durationMs, file.name, absPath)) {
                    return@forEach
                }
                markSeen(absPath, file.name, seenPaths, seenKeys, parentName)
                val resolvedVideoId = videoIdByUri[fileUri] ?: extracted.song.videoId
                outSongs.add(
                    if (resolvedVideoId != extracted.song.videoId) {
                        extracted.song.copy(videoId = resolvedVideoId)
                    } else {
                        extracted.song
                    },
                )
            }
        }.onFailure { Log.w(TAG, "Failed scanning fallback folder ${rootDir.path}: ${it.message}") }
    }

    private fun scanMediaStoreWebmFiles(
        context: Context,
        selectedNormalizedPaths: Set<String>?,
        filterNonMusic: Boolean,
        videoIdByUri: Map<String, String>,
        seenPaths: MutableSet<String>,
        seenKeys: MutableSet<String>,
        outSongs: MutableList<Song>,
    ) {
        val filesUri = MediaStore.Files.getContentUri("external")
        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.DATA,
            MediaStore.Files.FileColumns.DATE_ADDED,
            MediaStore.Files.FileColumns.DATE_MODIFIED,
        )
        val selection = "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("%.webm")

        runCatching {
            context.contentResolver.query(filesUri, projection, selection, selectionArgs, null)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATA)
                val addedCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_ADDED)
                val modifiedCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_MODIFIED)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val displayName = cursor.getString(nameCol).orEmpty()
                    if (!displayName.endsWith(".webm", ignoreCase = true)) continue
                    val path = cursor.getString(dataCol)
                    if (selectedNormalizedPaths != null && !isInAnySelectedFolder(path, selectedNormalizedPaths)) continue
                    if (isAlreadySeen(path, null, displayName, seenPaths, seenKeys)) continue

                    val contentUri = ContentUris.withAppendedId(filesUri, id).toString()
                    val scanned = ScannedTags(
                        albumName = null,
                        artworkUrl = null,
                        dateAddedSeconds = cursor.getLong(addedCol),
                        dateModifiedSeconds = cursor.getLong(modifiedCol),
                    )
                    val extracted = extractSongWithDuration(
                        context = context,
                        uriStr = contentUri,
                        fileName = displayName,
                        scanned = scanned,
                        localPath = path,
                    )
                    if (filterNonMusic && !isEligibleLocalMusic(extracted.durationMs, displayName, path)) {
                        continue
                    }
                    markSeen(path, displayName, seenPaths, seenKeys)
                    val resolvedVideoId = videoIdByUri[contentUri] ?: extracted.song.videoId
                    outSongs.add(
                        if (resolvedVideoId != extracted.song.videoId) {
                            extracted.song.copy(videoId = resolvedVideoId)
                        } else {
                            extracted.song
                        },
                    )
                }
            }
        }.onFailure { Log.w(TAG, "Failed scanning MediaStore.Files for webm audio: ${it.message}") }
    }

    internal fun isSupportedTreeAudioName(name: String, filterNonMusic: Boolean): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext in localMusicExtensions || (!filterNonMusic && ext == "wav")
    }

    internal fun dedupKey(parentDirName: String?, displayName: String): String {
        val cleanName = displayName.lowercase(Locale.ROOT)
        val cleanParent = parentDirName?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return if (cleanParent.isNotEmpty()) "$cleanParent/$cleanName" else cleanName
    }

    private fun parentDirFromPath(path: String?): String? {
        val norm = path?.replace('\\', '/')?.trimEnd('/') ?: return null
        val parent = norm.substringBeforeLast('/', "")
        return parent.substringAfterLast('/', "").takeIf { it.isNotEmpty() }
    }

    internal fun isAlreadySeen(
        path: String?,
        parentDirName: String?,
        displayName: String,
        seenPaths: Set<String>,
        seenKeys: Set<String>,
    ): Boolean {
        val normPath = path?.normalizedPath()
        if (normPath != null && normPath in seenPaths) return true
        val parent = parentDirName?.takeIf { it.isNotBlank() } ?: parentDirFromPath(path)
        if (dedupKey(parent, displayName) in seenKeys) return true
        if (parent == null && dedupKey(null, displayName) in seenKeys) return true
        return false
    }

    internal fun markSeen(
        path: String?,
        displayName: String,
        seenPaths: MutableSet<String>,
        seenKeys: MutableSet<String>,
        parentDirName: String? = null,
    ) {
        path?.normalizedPath()?.let { seenPaths.add(it) }
        val parent = parentDirName?.takeIf { it.isNotBlank() } ?: parentDirFromPath(path)
        seenKeys.add(dedupKey(parent, displayName))
    }

    /** Human-readable path for the folder setting without exposing provider internals. */
    fun selectedFolderLabel(treeUri: String): String? = selectedFolder(treeUri)?.label

    private fun isInSelectedFolder(path: String?, folder: SelectedFolder): Boolean {
        val candidate = path?.normalizedPath() ?: return false
        return candidate == folder.absolutePath || candidate.startsWith("${folder.absolutePath}/")
    }

    internal fun isInAnySelectedFolder(path: String?, selectedFolders: Set<String>): Boolean {
        val candidate = path?.normalizedPath() ?: return false
        return selectedFolders.any { raw ->
            val normalized = raw.normalizedPath()
            normalized.isNotEmpty() && (candidate == normalized || candidate.startsWith("$normalized/"))
        }
    }

    internal fun normalizeFolderPath(path: String): String = path.normalizedPath()

    internal data class SelectedFolder(val absolutePath: String, val label: String)

    internal fun selectedFolder(treeUri: String): SelectedFolder? = runCatching {
        if (treeUri.isBlank()) return null
        val uri = Uri.parse(treeUri)
        val documentId = DocumentsContract.getTreeDocumentId(uri)
        if (documentId.startsWith("raw:")) {
            if (uri.authority != "com.android.providers.downloads.documents") return null
            val path = documentId.removePrefix("raw:")
            if (!path.startsWith("/storage/")) return null
            return@runCatching SelectedFolder(path.normalizedPath(), path.trimEnd('/').substringAfterLast('/'))
        }
        if (uri.authority != "com.android.externalstorage.documents" || ':' !in documentId) return null
        val volume = documentId.substringBefore(':')
        if (!volume.equals("primary", ignoreCase = true) && !volume.matches(Regex("[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}"))) return null
        val relative = documentId.substringAfter(':', "").trim('/')
        val volumeRoot = if (volume.equals("primary", ignoreCase = true)) {
            "/storage/emulated/0"
        } else {
            "/storage/$volume"
        }
        SelectedFolder(
            absolutePath = listOf(volumeRoot, relative).filter { it.isNotBlank() }.joinToString("/").normalizedPath(),
            label = relative.ifBlank { volume },
        )
    }.getOrNull()

    private fun String.normalizedPath(): String =
        replace('\\', '/').trimEnd('/').lowercase(Locale.ROOT)

    /**
     * MediaStore's `IS_MUSIC` flag is advisory and often includes notification
     * sounds, voice notes and recorder output. Keep this second gate independent
     * of scanner metadata so the same bad rows stay out across Android vendors.
     */
    internal fun isEligibleLocalMusic(durationMs: Long, displayName: String, path: String?): Boolean {
        if (durationMs in 1 until MIN_LOCAL_MUSIC_DURATION_MS) return false

        val fileName = path?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: displayName
        val extension = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (extension !in localMusicExtensions) return false

        val normalizedPath = path
            ?.replace('\\', '/')
            ?.lowercase(Locale.ROOT)
            ?: return true
        return nonMusicPathSegments.none(normalizedPath::contains)
    }

    private fun String.removeAudioExtension(): String {
        val extension = substringAfterLast('.', "").lowercase(Locale.ROOT)
        return if (extension in localMusicExtensions || extension == "wav") {
            substringBeforeLast('.').ifBlank { this }
        } else {
            this
        }
    }

    private fun isAudioFileName(name: String): Boolean {
        val lower = name.lowercase(Locale.ROOT)
        return lower.endsWith(".mp3") || lower.endsWith(".m4a") ||
            lower.endsWith(".flac") || lower.endsWith(".wav") ||
            lower.endsWith(".ogg") || lower.endsWith(".opus") ||
            lower.endsWith(".aac") || lower.endsWith(".webm") ||
            lower.endsWith(".3gp")
    }

    private class ExtractedSong(val song: Song, val durationMs: Long)

    private fun extractSongWithDuration(
        context: Context,
        uriStr: String,
        fileName: String,
        scanned: ScannedTags? = null,
        localPath: String? = null,
    ): ExtractedSong {
        var title = fileName.substringBeforeLast(".")
        var artist = "Unknown Artist"
        var albumName: String? = null
        var durationText: String? = null
        var durationMs = 0L
        var trackNumber: Int? = null
        var discNumber: Int? = null

        runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, Uri.parse(uriStr))
                val metaTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                val metaArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                val metaAlbum = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                val metaDur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                val metaTrack = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
                val metaDisc = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER)

                if (!metaTitle.isNullOrBlank()) title = metaTitle
                if (!metaArtist.isNullOrBlank()) artist = metaArtist
                albumName = metaAlbum.cleanTag()
                trackNumber = parseTagIndex(metaTrack)
                discNumber = parseTagIndex(metaDisc)
                if (metaDur != null && metaDur > 0) {
                    durationMs = metaDur
                    durationText = formatDuration(metaDur)
                }
            } finally {
                retriever.release()
            }
        }

        val song = Song(
            videoId = uriStr,
            title = title,
            artist = artist,
            thumbnailUrl = localArtUri(uriStr, localPath, scanned?.artworkUrl),
            durationText = durationText,
            albumName = albumName ?: scanned?.albumName,
            localUri = uriStr,
            localPath = localPath,
            localDateAddedSeconds = scanned?.dateAddedSeconds,
            localDateModifiedSeconds = scanned?.dateModifiedSeconds,
            trackNumber = trackNumber,
            discNumber = discNumber,
        )
        return ExtractedSong(song, durationMs)
    }

    /**
     * Decodes Android's `MediaStore.Audio.Media.TRACK` integer (`disc * 1000 + track`
     * when `>= 1000`, or plain track number when in `1..999`) into `(discNumber, trackNumber)`.
     */
    internal fun decodeMediaStoreTrack(rawTrack: Int): Pair<Int?, Int?> {
        if (rawTrack <= 0) return null to null
        return if (rawTrack >= 1000) {
            val disc = (rawTrack / 1000).takeIf { it > 0 }
            val track = (rawTrack % 1000).takeIf { it > 0 }
            disc to track
        } else {
            null to rawTrack
        }
    }

    /**
     * Parses tag strings like `"3"` or `"3/12"` into a positive 1-based integer index.
     */
    internal fun parseTagIndex(raw: String?): Int? {
        val numberPart = raw?.trim()?.substringBefore('/')?.trim() ?: return null
        return numberPart.toIntOrNull()?.takeIf { it > 0 }
    }

    /**
     * A song built from a file in the downloads folder the app has no record of
     * — one copied in by hand, or left behind by an install whose record is
     * gone. The file's own tags are the only thing there is to go on; [scanned]
     * fills in what the retriever couldn't read, since the media scanner and
     * `MediaMetadataRetriever` do not agree on every container.
     */
    private fun buildSongFromUri(
        context: Context,
        uriStr: String,
        fileName: String,
        scanned: ScannedTags? = null,
    ): Song = extractSongWithDuration(
        context = context,
        uriStr = uriStr,
        fileName = fileName,
        scanned = scanned,
        localPath = scanned?.localPath,
    ).song

    private fun formatDuration(ms: Long): String {
        val totalSecs = ms / 1000
        val minutes = totalSecs / 60
        val secs = totalSecs % 60
        return String.format(Locale.ROOT, "%d:%02d", minutes, secs)
    }
}
