/*
 * Copyright (C) 2024-2026 Kushagra Singh and BitChord contributors <https://github.com/kushagrasinghx/BitChord>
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

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import androidx.core.content.FileProvider
import com.music.bitchord.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.Locale

/**
 * ChordPlay ships as a sideloaded APK from GitHub Releases rather than a
 * store. This checks the repository's latest release, selects the matching ABI
 * (or universal) production APK, verifies its size, SHA-256 digest, package ID,
 * and signing certificate, and guides either an in-place install or a clean
 * key-rotation reinstall when the signing certificate changes.
 */
object AppUpdateChecker {

    data class UpdateInfo(
        val version: String,
        val releaseUrl: String,
        val apkUrl: String?,
        /** SHA-256 GitHub published for the asset, without the `sha256:` prefix. */
        val apkSha256: String? = null,
        val apkSize: Long? = null,
        val apkName: String? = null,
        /** The release's own Markdown body, shown as this update's "what's new". */
        val notes: String?,
    )

    internal data class UpdateAsset(
        val name: String,
        val url: String,
        val sha256: String?,
        val size: Long?,
    )

    private const val CACHE_SUBDIR = "updates"
    private const val APK_MIME = "application/vnd.android.package-archive"
    private const val UPDATE_APK_PREFIX = "ChordPlay-"
    private const val MAX_APK_BYTES = 512L * 1024 * 1024

    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/code4nigel/ChordPlay/releases/latest"

    private val KNOWN_ABIS = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
    private val EXCLUDED_VARIANT_TOKENS =
        Regex("""(?:^|[-_])(dev|devdebug|devrelease|benchmark|tv)(?:[-_.]|$)""", RegexOption.IGNORE_CASE)

    private val json = Json { ignoreUnknownKeys = true }

    private val _available = MutableStateFlow<UpdateInfo?>(null)
    val available = _available.asStateFlow()

    /** Where this update's APK download currently stands, for the dialog and Settings row. */
    sealed interface DownloadState {
        data object Idle : DownloadState
        data class Downloading(val fraction: Float) : DownloadState
        data class Ready(val file: File) : DownloadState
        data class SignatureMismatch(
            val file: File,
            val savedUri: Uri? = null,
            val savedName: String? = null,
        ) : DownloadState
        data class Failed(val message: String) : DownloadState
    }

    sealed interface SaveApkResult {
        data class Saved(val uri: Uri, val fileName: String) : SaveApkResult
        data class NeedsDocumentPicker(val suggestedName: String) : SaveApkResult
        data class Error(val message: String) : SaveApkResult
    }

    private val _download = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val download = _download.asStateFlow()

    /** Set from the UI thread when the user cancels; polled between network reads. */
    @Volatile
    private var downloadCancelled = false

    /** What asking for the latest release came back with. */
    enum class CheckResult { UPDATE, UP_TO_DATE, NO_RELEASES, FAILED }

    suspend fun check(): CheckResult = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(LATEST_RELEASE_URL)
                .header("Accept", "application/vnd.github+json")
                .build()
            val (code, body) = Http.transportClient.newCall(request).execute().use { response ->
                response.code to if (response.isSuccessful) response.body.string() else null
            }
            if (code == 404) return@runCatching CheckResult.NO_RELEASES
            body ?: return@runCatching CheckResult.FAILED
            val release = json.parseToJsonElement(body) as? JsonObject ?: return@runCatching CheckResult.FAILED
            val tag = release["tag_name"]?.jsonPrimitive?.contentOrNull ?: return@runCatching CheckResult.FAILED
            val url = release["html_url"]?.jsonPrimitive?.contentOrNull ?: return@runCatching CheckResult.FAILED
            val asset = selectUpdateApk(release, Build.SUPPORTED_ABIS.toList(), UPDATE_APK_PREFIX)
            val notes = release["body"]?.jsonPrimitive?.contentOrNull
            val latest = tag.removePrefix("v")
            if (isNewer(latest, BuildConfig.VERSION_NAME)) {
                _available.value = UpdateInfo(
                    version = latest,
                    releaseUrl = url,
                    apkUrl = asset?.url,
                    apkSha256 = asset?.sha256,
                    apkSize = asset?.size,
                    apkName = asset?.name,
                    notes = notes,
                )
                CheckResult.UPDATE
            } else {
                CheckResult.UP_TO_DATE
            }
        }.getOrDefault(CheckResult.FAILED)
    }

    /**
     * Wipes any APK left over from a previous run. Called once at cold start
     * so a downloaded update is only valid for the session that downloaded it.
     */
    suspend fun clearCache(context: Context) = withContext(Dispatchers.IO) {
        File(context.cacheDir, CACHE_SUBDIR).listFiles()?.forEach { it.delete() }
    }

    /** Returns true when [rawUrl] is HTTPS on GitHub or GitHub's release asset CDN. */
    internal fun isAllowedAssetUrl(rawUrl: String): Boolean {
        val parsed = rawUrl.trim().toHttpUrlOrNull() ?: return false
        if (!parsed.isHttps) return false
        val host = parsed.host.lowercase(Locale.ROOT)
        return host == "github.com" ||
            host == "githubusercontent.com" ||
            host.endsWith(".githubusercontent.com")
    }

    /**
     * Selects the best production APK asset for this device from [release]:
     * 1. Device ABI split in [supportedAbis] priority order (`-abi` or `_abi`)
     * 2. Universal APK (`-universal` / `_universal`)
     * 3. Any remaining non-dev / non-TV APK matching [prefix] (such as `-prodRelease`)
     */
    internal fun selectUpdateApk(
        release: JsonObject,
        supportedAbis: List<String>,
        prefix: String = UPDATE_APK_PREFIX,
    ): UpdateAsset? {
        val apks = release["assets"]?.jsonArray
            ?.mapNotNull { it as? JsonObject }
            ?.mapNotNull { asset ->
                val name = asset["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val url = asset["browser_download_url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val state = asset["state"]?.jsonPrimitive?.contentOrNull
                val eligible = name.startsWith(prefix, ignoreCase = true) &&
                    name.endsWith(".apk", ignoreCase = true) &&
                    !EXCLUDED_VARIANT_TOKENS.containsMatchIn(name) &&
                    state == "uploaded" &&
                    isAllowedAssetUrl(url)
                if (!eligible) return@mapNotNull null
                val digest = asset["digest"]?.jsonPrimitive?.contentOrNull
                    ?.removePrefix("sha256:")
                    ?.lowercase(Locale.ROOT)
                    ?.takeIf { hex -> hex.length == 64 && hex.all { it in '0'..'9' || it in 'a'..'f' } }
                val size = asset["size"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()?.takeIf { it > 0L }
                UpdateAsset(name, url, digest, size)
            }
            .orEmpty()

        supportedAbis.forEach { abi ->
            apks.firstOrNull { asset ->
                val base = asset.name.substringBeforeLast('.')
                base.endsWith("-$abi", ignoreCase = true) || base.endsWith("_$abi", ignoreCase = true)
            }?.let { return it }
        }

        apks.firstOrNull { asset ->
            val base = asset.name.substringBeforeLast('.')
            base.endsWith("-universal", ignoreCase = true) || base.endsWith("_universal", ignoreCase = true)
        }?.let { return it }

        apks.firstOrNull { asset ->
            val base = asset.name.substringBeforeLast('.')
            KNOWN_ABIS.none { abi -> base.contains("-$abi", ignoreCase = true) || base.contains("_$abi", ignoreCase = true) }
        }?.let { return it }

        return apks.firstOrNull()
    }

    /**
     * Streams the current update's APK into the app cache, verifies size,
     * SHA-256 digest, package name, and signing certificate, and emits [Ready]
     * or [SignatureMismatch].
     */
    suspend fun downloadApk(context: Context): Unit = withContext(Dispatchers.IO) {
        val info = _available.value ?: return@withContext
        val url = info.apkUrl ?: return@withContext
        if (!isAllowedAssetUrl(url)) {
            _download.value = DownloadState.Failed("Untrusted update download URL")
            return@withContext
        }
        downloadCancelled = false
        _download.value = DownloadState.Downloading(0f)

        runCatching {
            val dir = File(context.cacheDir, CACHE_SUBDIR).apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val fileName = suggestedApkFileName(info)
            val tempTarget = File(dir, "$fileName.part")
            val finalTarget = File(dir, fileName)

            val request = Request.Builder().url(url).build()
            val digest = MessageDigest.getInstance("SHA-256")
            var readTotal = 0L

            Http.transportClient.newCall(request).execute().use { response ->
                check(response.isSuccessful) { "Download failed: HTTP ${response.code}" }
                check(response.request.url.isHttps) { "Download redirected to non-HTTPS URL" }
                val body = response.body
                val expectedBytes = info.apkSize ?: body.contentLength().takeIf { it > 0L }

                body.byteStream().use { input ->
                    tempTarget.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            if (downloadCancelled) {
                                tempTarget.delete()
                                _download.value = DownloadState.Idle
                                return@withContext
                            }
                            val read = input.read(buffer)
                            if (read == -1) break
                            readTotal += read
                            check(readTotal <= MAX_APK_BYTES) { "Downloaded APK exceeded size limit" }
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            expectedBytes?.let { total ->
                                _download.value =
                                    DownloadState.Downloading((readTotal.toFloat() / total).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
            }

            val actualSha = digest.digest().joinToString("") { "%02x".format(Locale.ROOT, it) }
            val failure = when {
                readTotal <= 0L -> "Downloaded APK is empty"
                info.apkSize != null && readTotal != info.apkSize -> "Downloaded APK size does not match release metadata"
                info.apkSha256 != null && !info.apkSha256.equals(actualSha, ignoreCase = true) ->
                    "Downloaded APK failed its SHA-256 verification"
                else -> null
            }
            if (failure != null) {
                tempTarget.delete()
                error(failure)
            }
            if (!tempTarget.renameTo(finalTarget)) {
                tempTarget.copyTo(finalTarget, overwrite = true)
                tempTarget.delete()
            }

            _download.value = classifyDownloadedApk(context, finalTarget)
        }.onFailure { error ->
            _download.value = if (downloadCancelled) {
                DownloadState.Idle
            } else {
                DownloadState.Failed(error.message ?: "Download failed")
            }
        }
    }

    private fun classifyDownloadedApk(context: Context, file: File): DownloadState {
        val archive = getPackageArchiveInfoWithSignatures(context.packageManager, file.absolutePath)
        if (!isExpectedPackage(archive?.packageName, context.packageName)) {
            file.delete()
            return DownloadState.Failed("Downloaded APK is not ${context.packageName}")
        }
        val archiveCerts = certSha256s(archive)
        if (archiveCerts.isEmpty()) {
            file.delete()
            return DownloadState.Failed("Downloaded APK is missing valid signing certificates")
        }
        val installedInfo = getInstalledPackageInfoWithSignatures(context.packageManager, context.packageName)
        val installedCerts = certSha256s(installedInfo)
        return if (installedCerts.isNotEmpty() && !doSigningCertsMatch(installedCerts, archiveCerts)) {
            DownloadState.SignatureMismatch(file = file)
        } else {
            DownloadState.Ready(file = file)
        }
    }

    /** Stops an in-flight download; the next read loop sees this and bails. */
    fun cancelDownload() {
        downloadCancelled = true
    }

    /** Back to square one after a failure, so the dialog offers Download again. */
    fun resetDownload() {
        _download.value = DownloadState.Idle
    }

    /**
     * Hands a downloaded APK to the system installer after re-verifying package
     * identity and signing certificate compatibility.
     */
    fun installApk(context: Context, file: File) {
        if (!file.exists()) {
            _download.value = DownloadState.Failed("Update APK file was removed")
            return
        }
        when (val verified = classifyDownloadedApk(context, file)) {
            is DownloadState.Failed -> {
                _download.value = verified
                return
            }
            is DownloadState.SignatureMismatch -> {
                val existing = _download.value as? DownloadState.SignatureMismatch
                _download.value = existing?.takeIf { it.file == file } ?: verified
                return
            }
            is DownloadState.Ready, is DownloadState.Downloading, DownloadState.Idle -> Unit
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val opened = runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                        .setData(Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }.isSuccess
            if (opened) return
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        context.startActivity(
            Intent(Intent.ACTION_INSTALL_PACKAGE)
                .setDataAndType(uri, APK_MIME)
                .putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
                .putExtra(Intent.EXTRA_RETURN_RESULT, true)
                .addFlags(
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_ACTIVITY_NEW_TASK,
                ),
        )
    }

    /**
     * Copies a verified update APK out of app cache into user-visible Downloads
     * (via MediaStore on API 29+ with zero runtime permissions, or signaling a
     * document picker on API 26–28) so uninstalling the old app does not wipe it.
     */
    suspend fun saveApkToDownloads(context: Context, file: File): SaveApkResult = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext SaveApkResult.Error("Downloaded APK is no longer available")
        val suggested = suggestedApkFileName(_available.value, fallback = file.name)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return@withContext SaveApkResult.NeedsDocumentPicker(suggested)
        }
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, suggested)
            put(MediaStore.Downloads.MIME_TYPE, APK_MIME)
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: return@withContext SaveApkResult.NeedsDocumentPicker(suggested)
        return@withContext runCatching {
            val out = resolver.openOutputStream(itemUri) ?: error("Unable to open Downloads output stream")
            out.use { output ->
                file.inputStream().use { input -> input.copyTo(output, bufferSize = 64 * 1024) }
            }
            ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                .let { clearPending -> resolver.update(itemUri, clearPending, null, null) }
            markSignatureMismatchSaved(file, itemUri, suggested)
            SaveApkResult.Saved(itemUri, suggested)
        }.getOrElse { error ->
            runCatching { resolver.delete(itemUri, null, null) }
            SaveApkResult.Error(error.message ?: "Failed to save APK")
        }
    }

    /** Writes [file] to a user-chosen [destUri] from `ActivityResultContracts.CreateDocument`. */
    suspend fun writeApkToUri(
        context: Context,
        file: File,
        destUri: Uri,
        suggestedName: String,
    ): SaveApkResult = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext SaveApkResult.Error("Downloaded APK is no longer available")
        runCatching {
            val out = context.contentResolver.openOutputStream(destUri)
                ?: error("Unable to open destination file")
            out.use { output ->
                file.inputStream().use { input -> input.copyTo(output, bufferSize = 64 * 1024) }
            }
            markSignatureMismatchSaved(file, destUri, suggestedName)
            SaveApkResult.Saved(destUri, suggestedName)
        }.getOrElse { error ->
            SaveApkResult.Error(error.message ?: "Failed to save APK")
        }
    }

    private fun markSignatureMismatchSaved(file: File, uri: Uri, name: String) {
        if (_download.value is DownloadState.SignatureMismatch) {
            _download.value = DownloadState.SignatureMismatch(
                file = file,
                savedUri = uri,
                savedName = name,
            )
        }
    }

    fun launchUninstallCurrentApp(context: Context) {
        context.startActivity(
            Intent(Intent.ACTION_DELETE, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    internal fun suggestedApkFileName(info: UpdateInfo?, fallback: String = "ChordPlay-update.apk"): String {
        val raw = info?.apkName?.takeIf { it.isNotBlank() }
            ?: info?.version?.let { "ChordPlay-v$it.apk" }
            ?: fallback
        val sanitized = raw.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("""[^A-Za-z0-9._-]"""), "_")
            .ifBlank { "ChordPlay-update.apk" }
        return if (sanitized.endsWith(".apk", ignoreCase = true)) sanitized else "$sanitized.apk"
    }

    internal fun isExpectedPackage(archivePackage: String?, ownPackage: String): Boolean =
        !archivePackage.isNullOrBlank() && archivePackage == ownPackage

    internal fun doSigningCertsMatch(
        installedCertSha256s: Set<String>,
        archiveCertSha256s: Set<String>,
    ): Boolean {
        if (installedCertSha256s.isEmpty() || archiveCertSha256s.isEmpty()) return false
        return installedCertSha256s.any { it in archiveCertSha256s }
    }

    @Suppress("DEPRECATION")
    private fun getPackageArchiveInfoWithSignatures(pm: PackageManager, path: String): PackageInfo? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val modern = runCatching {
                pm.getPackageArchiveInfo(
                    path,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
                )
            }.getOrNull()
            if (modern != null) return modern
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val api28 = runCatching {
                pm.getPackageArchiveInfo(path, PackageManager.GET_SIGNING_CERTIFICATES)
            }.getOrNull()
            if (api28 != null) return api28
        }
        return runCatching { pm.getPackageArchiveInfo(path, PackageManager.GET_SIGNATURES) }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private fun getInstalledPackageInfoWithSignatures(pm: PackageManager, packageName: String): PackageInfo? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val modern = runCatching {
                pm.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
                )
            }.getOrNull()
            if (modern != null) return modern
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val api28 = runCatching {
                pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            }.getOrNull()
            if (api28 != null) return api28
        }
        return runCatching { pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES) }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private fun certSha256s(packageInfo: PackageInfo?): Set<String> {
        packageInfo ?: return emptySet()
        val sigs: Array<out Signature>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo.signingInfo?.let { info ->
                if (info.hasMultipleSigners()) info.apkContentsSigners else info.signingCertificateHistory
            } ?: packageInfo.signatures
        } else {
            packageInfo.signatures
        }
        return sigs.orEmpty()
            .map { sig ->
                MessageDigest.getInstance("SHA-256")
                    .digest(sig.toByteArray())
                    .joinToString("") { "%02x".format(Locale.ROOT, it) }
            }
            .toSet()
    }

    /** A version split into its numeric dotted parts and whether it carries a "-suffix" (e.g. "-beta2"). */
    private data class ParsedVersion(val parts: List<Int>, val isPreRelease: Boolean)

    private fun parseVersion(raw: String): ParsedVersion {
        val dash = raw.indexOf('-')
        val base = if (dash >= 0) raw.substring(0, dash) else raw
        return ParsedVersion(base.split(".").map { it.toIntOrNull() ?: 0 }, dash >= 0)
    }

    internal fun isNewer(latest: String, current: String): Boolean {
        val l = parseVersion(latest)
        val c = parseVersion(current)
        for (i in 0 until maxOf(l.parts.size, c.parts.size)) {
            val a = l.parts.getOrElse(i) { 0 }
            val b = c.parts.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return c.isPreRelease && !l.isPreRelease
    }
}
