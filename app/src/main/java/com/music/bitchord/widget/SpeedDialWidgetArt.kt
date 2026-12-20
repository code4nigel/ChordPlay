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
package com.music.bitchord.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.util.LruCache
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.music.bitchord.data.model.CARD_ART_PX
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.artworkAt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/**
 * Loads, caches, and masks tile artwork for the 4×2 Speed Dial widget.
 *
 * - Songs, albums, and playlists are masked to rounded squares.
 * - Artists are masked to circles.
 * - Missing or unreachable artwork falls back to a dark gradient placeholder
 *   with a crisp minimalist glyph drawn on Canvas.
 *
 * Results are cached in memory ([LruCache]) and on disk under
 * `cacheDir/speed_dial_widget_art` so widgets render quickly offline and after
 * process restarts without re-fetching artwork.
 */
internal data class NowPlayingVisuals(
    val cover: Bitmap,
    val glow: Bitmap,
    val tintColor: Int,
)

internal object SpeedDialWidgetArt {

    /** Semi-transparent dark fallback tint (alpha 204, strictly in 1..254 for One UI blur). */
    const val DEFAULT_TINT_COLOR: Int = 0xCC14161B.toInt()

    /**
     * Returns cached Now Playing visuals from memory without blocking, or null
     * if they still need to be loaded and rendered.
     */
    fun peekNowPlaying(artworkUrl: String?, coverSizePx: Int): NowPlayingVisuals? {
        val url = artworkUrl?.takeIf { it.isNotBlank() } ?: return null
        val key = nowPlayingCacheKey(url, coverSizePx.coerceAtLeast(1))
        return nowPlayingCache[key]?.takeIf { !it.cover.isRecycled && !it.glow.isRecycled }
    }

    /**
     * Loads and builds the rounded cover, feathered blurred top glow, and
     * darkened semi-transparent dominant tint color for the Now Playing bar.
     */
    suspend fun renderNowPlaying(
        context: Context,
        artworkUrl: String?,
        coverSizePx: Int,
        coverRadiusPx: Float,
    ): NowPlayingVisuals? {
        val url = artworkUrl?.takeIf { it.isNotBlank() } ?: return null
        val safeCoverSize = coverSizePx.coerceAtLeast(1)
        val safeRadius = coverRadiusPx.coerceIn(0f, safeCoverSize / 2f)
        val key = nowPlayingCacheKey(url, safeCoverSize)
        nowPlayingCache[key]
            ?.takeIf { !it.cover.isRecycled && !it.glow.isRecycled }
            ?.let { return it }

        if (isCoolingOff(url)) return null

        val source = loadSourceBitmap(context, url, maxOf(safeCoverSize, 128))
        if (source == null) {
            failures[url] = SystemClock.elapsedRealtime()
            return null
        }

        val visuals = withContext(Dispatchers.Default) {
            val cover = maskCenterCropped(source, safeCoverSize, safeRadius)
            val tintColor = extractDominantTint(source)
            val glow = createFeatheredGlow(source)
            NowPlayingVisuals(cover = cover, glow = glow, tintColor = tintColor)
        }
        nowPlayingCache.put(key, visuals)
        return visuals
    }

    /**
     * Resolves the corner radius for a tile bitmap: artists always render as
     * full circles (`sizePx / 2f`), while songs, albums, and playlists stay
     * clamped rounded squares.
     */
    internal fun effectiveCornerRadius(
        kind: SpeedDialTileKind,
        sizePx: Int,
        cornerRadiusPx: Float,
    ): Float {
        val safeSize = sizePx.coerceAtLeast(1)
        return if (kind == SpeedDialTileKind.ARTIST) {
            safeSize / 2f
        } else {
            cornerRadiusPx.coerceIn(0f, safeSize / 2f)
        }
    }

    /**
     * Returns a cached masked tile bitmap from memory without blocking, or null
     * if it still needs to be loaded from disk or network.
     */
    fun peek(item: SpeedDialWidgetItem, sizePx: Int, cornerRadiusPx: Float): Bitmap? {
        val url = item.thumbnailUrl?.takeIf { it.isNotBlank() } ?: return null
        val safeSize = sizePx.coerceAtLeast(1)
        val effectiveRadius = effectiveCornerRadius(item.kind, safeSize, cornerRadiusPx)
        val key = cacheKey(url, item.kind, safeSize, effectiveRadius)
        return memoryCache[key]?.takeIf { !it.isRecycled }
    }

    /**
     * Loads and masks [item]'s artwork at [sizePx] × [sizePx] off the main
     * thread, falling back to a styled placeholder bitmap when missing or
     * offline.
     */
    suspend fun render(
        context: Context,
        item: SpeedDialWidgetItem,
        sizePx: Int,
        cornerRadiusPx: Float,
    ): Bitmap {
        val safeSize = sizePx.coerceAtLeast(1)
        val effectiveRadius = effectiveCornerRadius(item.kind, safeSize, cornerRadiusPx)
        val url = item.thumbnailUrl?.takeIf { it.isNotBlank() }
        if (url == null) {
            return placeholder(item.kind, safeSize, effectiveRadius)
        }

        val key = cacheKey(url, item.kind, safeSize, effectiveRadius)
        memoryCache[key]?.takeIf { !it.isRecycled }?.let { return it }

        // Check pre-masked disk cache first so offline/cold renders are instant.
        readFromDisk(context, key)?.let { diskBitmap ->
            memoryCache.put(key, diskBitmap)
            return diskBitmap
        }

        if (isCoolingOff(url)) {
            return placeholder(item.kind, safeSize, effectiveRadius)
        }

        val source = loadSourceBitmap(context, url, safeSize)
        if (source == null) {
            failures[url] = SystemClock.elapsedRealtime()
            return placeholder(item.kind, safeSize, effectiveRadius)
        }

        val masked = withContext(Dispatchers.Default) {
            maskCenterCropped(source, safeSize, effectiveRadius)
        }
        memoryCache.put(key, masked)
        writeToDisk(context, key, masked)
        return masked
    }

    /** Drops cached bitmaps, failure cooldowns, and optionally the disk cache. */
    fun clear(context: Context? = null) {
        memoryCache.evictAll()
        nowPlayingCache.evictAll()
        failures.clear()
        if (context != null) {
            runCatching {
                cacheDir(context).deleteRecursively()
            }
        }
    }

    private fun cacheKey(
        url: String,
        kind: SpeedDialTileKind,
        sizePx: Int,
        cornerRadiusPx: Float,
    ): String = "${kind.name}|$sizePx|${cornerRadiusPx.roundToInt()}|$url"

    /**
     * Returns cached wide hero banner visuals from memory without blocking, or
     * null if they still need to be loaded and rendered.
     */
    fun peekNowPlayingBanner(
        artworkUrl: String?,
        widthPx: Int,
        heightPx: Int,
    ): NowPlayingVisuals? {
        val url = artworkUrl?.takeIf { it.isNotBlank() } ?: return null
        val key = nowPlayingBannerCacheKey(url, widthPx.coerceAtLeast(1), heightPx.coerceAtLeast(1))
        return nowPlayingCache[key]?.takeIf { !it.cover.isRecycled && !it.glow.isRecycled }
    }

    /**
     * Loads and builds the rounded-top wide hero banner, feathered blurred top
     * glow, and darkened semi-transparent dominant tint color for full-page widgets.
     */
    suspend fun renderNowPlayingBanner(
        context: Context,
        artworkUrl: String?,
        widthPx: Int,
        heightPx: Int,
        topCornerRadiusPx: Float,
    ): NowPlayingVisuals? {
        val url = artworkUrl?.takeIf { it.isNotBlank() } ?: return null
        val safeW = widthPx.coerceAtLeast(1)
        val safeH = heightPx.coerceAtLeast(1)
        val safeRadius = topCornerRadiusPx.coerceIn(0f, minOf(safeW, safeH) / 2f)
        val key = nowPlayingBannerCacheKey(url, safeW, safeH)
        nowPlayingCache[key]
            ?.takeIf { !it.cover.isRecycled && !it.glow.isRecycled }
            ?.let { return it }

        if (isCoolingOff(url)) return null

        val source = loadSourceBitmap(context, url, maxOf(safeW, safeH, 128))
        if (source == null) {
            failures[url] = SystemClock.elapsedRealtime()
            return null
        }

        val visuals = withContext(Dispatchers.Default) {
            val cover = maskCenterCroppedTopRounded(source, safeW, safeH, safeRadius)
            val tintColor = extractDominantTint(source)
            val glow = createFeatheredGlow(source)
            NowPlayingVisuals(cover = cover, glow = glow, tintColor = tintColor)
        }
        nowPlayingCache.put(key, visuals)
        return visuals
    }

    private fun nowPlayingCacheKey(url: String, coverSizePx: Int): String =
        "now_playing|$coverSizePx|$url"

    private fun nowPlayingBannerCacheKey(url: String, widthPx: Int, heightPx: Int): String =
        "now_playing_banner|${widthPx}x$heightPx|$url"

    /**
     * Computes an average/dominant artwork color from a tiny 16×16 sample,
     * darkens RGB so white controls stay legible, and applies alpha 184 (0xB8)
     * strictly inside 1..254 to trigger Samsung One UI native wallpaper blur.
     */
    private fun extractDominantTint(source: Bitmap): Int {
        val sample = Bitmap.createScaledBitmap(source, 16, 16, true)
        val pixels = IntArray(16 * 16)
        sample.getPixels(pixels, 0, 16, 0, 0, 16, 16)
        if (sample !== source) sample.recycle()

        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var count = 0
        for (px in pixels) {
            if (Color.alpha(px) < 128) continue
            rSum += Color.red(px)
            gSum += Color.green(px)
            bSum += Color.blue(px)
            count++
        }
        if (count == 0) return DEFAULT_TINT_COLOR

        val darken = 0.42f
        val r = ((rSum / count) * darken).roundToInt().coerceIn(0, 255)
        val g = ((gSum / count) * darken).roundToInt().coerceIn(0, 255)
        val b = ((bSum / count) * darken).roundToInt().coerceIn(0, 255)
        return Color.argb(TINT_ALPHA, r, g, b)
    }

    /**
     * Builds a lightweight feathered horizontal glow bitmap (`160 × 64` px)
     * from the current song cover so the Now Playing bar sits on a soft
     * blurred wash that fades seamlessly into the Speed Dial grid below.
     */
    private fun createFeatheredGlow(source: Bitmap): Bitmap {
        val smallW = 40
        val smallH = 16
        val small = Bitmap.createScaledBitmap(source, smallW, smallH, true)
        val argb = if (small.config == Bitmap.Config.ARGB_8888) {
            small
        } else {
            small.copy(Bitmap.Config.ARGB_8888, true).also {
                if (small !== source) small.recycle()
            }
        }
        val pixels = IntArray(smallW * smallH)
        argb.getPixels(pixels, 0, smallW, 0, 0, smallW, smallH)
        val scratch = IntArray(smallW * smallH)
        repeat(2) {
            boxBlurHorizontal(pixels, scratch, smallW, smallH, radius = 3)
            boxBlurVertical(scratch, pixels, smallW, smallH, radius = 2)
        }
        argb.setPixels(pixels, 0, smallW, 0, 0, smallW, smallH)

        val outW = 160
        val outH = 64
        val upscaled = Bitmap.createScaledBitmap(argb, outW, outH, true)
        if (argb !== source && argb !== upscaled) argb.recycle()

        val glow = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(glow)
        canvas.drawBitmap(upscaled, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
        if (upscaled !== glow) upscaled.recycle()

        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            shader = LinearGradient(
                0f, 0f, 0f, outH.toFloat(),
                intArrayOf(0x90FFFFFF.toInt(), 0x38FFFFFF, 0x00FFFFFF),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), maskPaint)
        return glow
    }

    private fun boxBlurHorizontal(src: IntArray, dst: IntArray, w: Int, h: Int, radius: Int) {
        val window = radius * 2 + 1
        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                var r = 0
                var g = 0
                var b = 0
                var a = 0
                for (dx in -radius..radius) {
                    val px = src[rowOffset + (x + dx).coerceIn(0, w - 1)]
                    a += Color.alpha(px)
                    r += Color.red(px)
                    g += Color.green(px)
                    b += Color.blue(px)
                }
                dst[rowOffset + x] = Color.argb(a / window, r / window, g / window, b / window)
            }
        }
    }

    private fun boxBlurVertical(src: IntArray, dst: IntArray, w: Int, h: Int, radius: Int) {
        val window = radius * 2 + 1
        for (x in 0 until w) {
            for (y in 0 until h) {
                var r = 0
                var g = 0
                var b = 0
                var a = 0
                for (dy in -radius..radius) {
                    val px = src[(y + dy).coerceIn(0, h - 1) * w + x]
                    a += Color.alpha(px)
                    r += Color.red(px)
                    g += Color.green(px)
                    b += Color.blue(px)
                }
                dst[y * w + x] = Color.argb(a / window, r / window, g / window, b / window)
            }
        }
    }

    private fun isCoolingOff(url: String): Boolean {
        val failedAt = failures[url] ?: return false
        val elapsed = SystemClock.elapsedRealtime() - failedAt
        if (elapsed in 0 until FAILURE_COOLDOWN_MS) return true
        failures.remove(url)
        return false
    }

    private suspend fun loadSourceBitmap(context: Context, url: String, sizePx: Int): Bitmap? {
        val targetPx = if (sizePx <= ROW_ART_PX) ROW_ART_PX else CARD_ART_PX
        val fallbackPx = if (targetPx == ROW_ART_PX) CARD_ART_PX else ROW_ART_PX
        return fetchWithCoil(context, url, targetPx)
            ?: fetchWithCoil(context, url, fallbackPx)
            ?: fetchWithCoil(context, url, null)
    }

    private suspend fun fetchWithCoil(context: Context, url: String, ladderPx: Int?): Bitmap? {
        val data = if (ladderPx != null) url.artworkAt(ladderPx) ?: url else url
        val request = ImageRequest.Builder(context)
            .data(data)
            .apply { if (ladderPx != null) size(ladderPx) }
            .allowHardware(false)
            .build()
        val result = runCatching { SingletonImageLoader.get(context).execute(request) }.getOrNull()
        return (result as? SuccessResult)?.image?.toBitmap()
    }

    private fun maskCenterCroppedTopRounded(
        src: Bitmap,
        widthPx: Int,
        heightPx: Int,
        topCornerRadiusPx: Float,
    ): Bitmap {
        val rectBitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val scale = maxOf(widthPx.toFloat() / src.width, heightPx.toFloat() / src.height)
        val sampleW = (widthPx / scale).coerceAtMost(src.width.toFloat())
        val sampleH = (heightPx / scale).coerceAtMost(src.height.toFloat())
        val left = (src.width - sampleW) / 2f
        val top = (src.height - sampleH) / 2f
        Canvas(rectBitmap).drawBitmap(
            src,
            Rect(
                left.toInt(),
                top.toInt(),
                (left + sampleW).toInt(),
                (top + sampleH).toInt(),
            ),
            Rect(0, 0, widthPx, heightPx),
            Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG),
        )
        val out = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val r = topCornerRadiusPx.coerceIn(0f, minOf(widthPx, heightPx) / 2f)
        val path = Path().apply {
            addRoundRect(
                RectF(0f, 0f, widthPx.toFloat(), heightPx.toFloat()),
                floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f),
                Path.Direction.CW,
            )
        }
        Canvas(out).drawPath(
            path,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = BitmapShader(rectBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            },
        )
        rectBitmap.recycle()
        return out
    }

    private fun maskCenterCropped(src: Bitmap, sizePx: Int, cornerRadiusPx: Float): Bitmap {
        val square = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val scale = maxOf(sizePx.toFloat() / src.width, sizePx.toFloat() / src.height)
        val sampleW = (sizePx / scale).coerceAtMost(src.width.toFloat())
        val sampleH = (sizePx / scale).coerceAtMost(src.height.toFloat())
        val left = (src.width - sampleW) / 2f
        val top = (src.height - sampleH) / 2f
        Canvas(square).drawBitmap(
            src,
            Rect(
                left.toInt(),
                top.toInt(),
                (left + sampleW).toInt(),
                (top + sampleH).toInt(),
            ),
            Rect(0, 0, sizePx, sizePx),
            Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG),
        )
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val rect = RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat())
        Canvas(out).drawRoundRect(
            rect,
            cornerRadiusPx,
            cornerRadiusPx,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = BitmapShader(square, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            },
        )
        square.recycle()
        return out
    }

    private fun placeholder(
        kind: SpeedDialTileKind,
        sizePx: Int,
        cornerRadiusPx: Float,
    ): Bitmap {
        val key = "placeholder|${kind.name}|$sizePx|${cornerRadiusPx.roundToInt()}"
        memoryCache[key]?.takeIf { !it.isRecycled }?.let { return it }

        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val rect = RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat())
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, sizePx.toFloat(),
                intArrayOf(0xFF2E3446.toInt(), 0xFF1B2130.toInt(), 0xFF0E121B.toInt()),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(rect, cornerRadiusPx, cornerRadiusPx, bgPaint)

        // Subtle inner rim so dark tiles stay distinct over the card surface.
        val inset = (sizePx * 0.015f).coerceAtLeast(1f)
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = inset
            color = 0x22FFFFFF
        }
        canvas.drawRoundRect(
            RectF(inset / 2f, inset / 2f, sizePx - inset / 2f, sizePx - inset / 2f),
            (cornerRadiusPx - inset / 2f).coerceAtLeast(0f),
            (cornerRadiusPx - inset / 2f).coerceAtLeast(0f),
            borderPaint,
        )

        val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x88FFFFFF.toInt()
            style = Paint.Style.FILL
        }
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        if (kind == SpeedDialTileKind.ARTIST) {
            // Simple minimalist person silhouette for artists.
            canvas.drawCircle(cx, cy - sizePx * 0.11f, sizePx * 0.13f, glyphPaint)
            val shoulders = RectF(
                cx - sizePx * 0.24f,
                cy + sizePx * 0.05f,
                cx + sizePx * 0.24f,
                cy + sizePx * 0.34f,
            )
            canvas.drawArc(shoulders, 180f, 180f, true, glyphPaint)
        } else {
            // Simple minimalist music note for songs, albums, and playlists.
            val stroke = (sizePx * 0.055f).coerceAtLeast(2f)
            val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x88FFFFFF.toInt()
                style = Paint.Style.STROKE
                strokeWidth = stroke
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            val stemX = cx + sizePx * 0.06f
            val topY = cy - sizePx * 0.2f
            val bottomY = cy + sizePx * 0.12f
            val path = Path().apply {
                moveTo(stemX, bottomY)
                lineTo(stemX, topY)
                lineTo(stemX + sizePx * 0.13f, topY + sizePx * 0.06f)
            }
            canvas.drawPath(path, notePaint)
            canvas.drawCircle(cx - sizePx * 0.02f, cy + sizePx * 0.13f, sizePx * 0.09f, glyphPaint)
        }

        memoryCache.put(key, out)
        return out
    }

    // ---- disk cache ----

    private suspend fun readFromDisk(context: Context, key: String): Bitmap? =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(cacheDir(context), fileNameFor(key))
                if (!file.exists() || file.length() == 0L) return@withContext null
                file.setLastModified(System.currentTimeMillis())
                BitmapFactory.decodeFile(file.absolutePath)
            }.getOrNull()
        }

    private suspend fun writeToDisk(context: Context, key: String, bitmap: Bitmap) {
        withContext(Dispatchers.IO) {
            runCatching {
                val dir = cacheDir(context)
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, fileNameFor(key))
                FileOutputStream(file).use { stream ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                }
                pruneDiskCache(dir)
            }
        }
    }

    private fun pruneDiskCache(dir: File) {
        val files = dir.listFiles() ?: return
        if (files.size <= MAX_DISK_FILES) return
        files.sortedBy { it.lastModified() }
            .take(files.size - MAX_DISK_FILES)
            .forEach { runCatching { it.delete() } }
    }

    private fun cacheDir(context: Context): File = File(context.cacheDir, DISK_CACHE_DIR)

    private fun fileNameFor(key: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray())
        val hex = StringBuilder(digest.size * 2)
        for (b in digest) {
            val v = b.toInt() and 0xFF
            hex.append(HEX[v ushr 4])
            hex.append(HEX[v and 0x0F])
        }
        return "$hex.png"
    }

    private const val DISK_CACHE_DIR = "speed_dial_widget_art"
    private const val MAX_DISK_FILES = 48
    private const val FAILURE_COOLDOWN_MS = 30_000L
    private const val TINT_ALPHA = 0xB8 // 184, strictly within 1..254 for Samsung One UI blur.
    private const val HEX = "0123456789abcdef"

    private val memoryCache = object : LruCache<String, Bitmap>(4 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    private val nowPlayingCache = object : LruCache<String, NowPlayingVisuals>(2 * 1024 * 1024) {
        override fun sizeOf(key: String, value: NowPlayingVisuals) =
            value.cover.allocationByteCount + value.glow.allocationByteCount
    }

    private val failures = ConcurrentHashMap<String, Long>()

    init {
        com.music.bitchord.util.MemoryPressure.register {
            memoryCache.evictAll()
            nowPlayingCache.evictAll()
        }
    }
}
