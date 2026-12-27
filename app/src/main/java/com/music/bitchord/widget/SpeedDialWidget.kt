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

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import com.music.bitchord.MainActivity
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.SpeedDialWidgetStyle
import com.music.bitchord.data.spotify.SPOTIFY_PAGE_PREFIX
import com.music.bitchord.playback.PlayerDeepLink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Responsive layout tiers for the freely resizable Speed Dial widget. */
internal enum class SpeedDialLayoutTier(
    val layoutRes: Int,
    val columns: Int,
    val rows: Int,
    val coverDp: Int,
    val hasSkipControls: Boolean,
    val hasArtist: Boolean,
    val isFullPage: Boolean = false,
) {
    COMPACT_2X2(
        layoutRes = R.layout.widget_speed_dial_compact,
        columns = 2,
        rows = 2,
        coverDp = 30,
        hasSkipControls = false,
        hasArtist = false,
    ),
    WIDE_4X1(
        layoutRes = R.layout.widget_speed_dial,
        columns = 4,
        rows = 1,
        coverDp = 36,
        hasSkipControls = true,
        hasArtist = true,
    ),
    WIDE_4X2(
        layoutRes = R.layout.widget_speed_dial,
        columns = 4,
        rows = 2,
        coverDp = 36,
        hasSkipControls = true,
        hasArtist = true,
    ),
    LARGE_3X4(
        layoutRes = R.layout.widget_speed_dial_large,
        columns = 4,
        rows = 3,
        coverDp = 52,
        hasSkipControls = true,
        hasArtist = true,
    ),
    XLARGE_4X4(
        layoutRes = R.layout.widget_speed_dial_large,
        columns = 4,
        rows = 4,
        coverDp = 52,
        hasSkipControls = true,
        hasArtist = true,
    ),
    FULL_PAGE_4X4(
        layoutRes = R.layout.widget_speed_dial_full_page,
        columns = 4,
        rows = 4,
        coverDp = 52,
        hasSkipControls = true,
        hasArtist = true,
        isFullPage = true,
    );

    val tileCount: Int get() = columns * rows
}

/** Incoming tile-tap request relayed from [SpeedDialWidget] to `MainActivity`. */
data class SpeedDialTileRequest(
    val id: String,
    val title: String,
    val subtitle: String,
    val videoId: String?,
    val browseId: String?,
    val kind: SpeedDialTileKind,
    val thumbnailUrl: String?,
)

/**
 * The freely resizable Speed Dial home-screen widget (2×2 up to 4×4 / full page):
 * a translucent dark rounded card with an adaptive Now Playing header over a
 * feathered artwork glow and up to 16 quick-access tiles (rounded squares for
 * songs, albums, and playlists; circles for artists).
 */
class SpeedDialWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        renderAsync(context, ids)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        id: Int,
        newOptions: Bundle?,
    ) {
        renderAsync(context, intArrayOf(id))
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        for (id in ids) {
            renderCoordinator.cancel(id)
            lastTiles.remove(id)
            lastNowPlaying.remove(id)
        }
    }

    override fun onDisabled(context: Context) {
        renderCoordinator.cancelAll()
        lastTiles.clear()
        lastNowPlaying.clear()
        SpeedDialWidgetArt.clear(context.applicationContext)
    }

    private fun renderAsync(context: Context, ids: IntArray) {
        val pending = goAsync()
        val app = context.applicationContext
        scope.launch {
            try {
                render(app, ids, SystemClock.elapsedRealtime() + BROADCAST_BUDGET_MS)
            } finally {
                runCatching { pending.finish() }
            }
        }
    }

    companion object {
        const val EXTRA_ITEM_ID = "bitchord.speedDial.itemId"
        const val EXTRA_TITLE = "bitchord.speedDial.title"
        const val EXTRA_SUBTITLE = "bitchord.speedDial.subtitle"
        const val EXTRA_VIDEO_ID = "bitchord.speedDial.videoId"
        const val EXTRA_BROWSE_ID = "bitchord.speedDial.browseId"
        const val EXTRA_KIND = "bitchord.speedDial.kind"
        const val EXTRA_THUMBNAIL_URL = "bitchord.speedDial.thumbnailUrl"

        private val _pendingTile = MutableStateFlow<SpeedDialTileRequest?>(null)

        /** Outstanding tile-tap request waiting to be handled by `BitChordApp`. */
        val pendingTile: StateFlow<SpeedDialTileRequest?> = _pendingTile.asStateFlow()

        /**
         * Reads a Speed Dial tile-tap intent if present, strips its extras so
         * configuration changes do not replay it, and queues it in [pendingTile].
         */
        fun consumeIntent(intent: Intent?): Boolean {
            if (intent == null) return false
            val kindName = intent.getStringExtra(EXTRA_KIND) ?: return false
            val videoId = intent.getStringExtra(EXTRA_VIDEO_ID)?.takeIf { it.isNotBlank() }
            val browseId = intent.getStringExtra(EXTRA_BROWSE_ID)?.takeIf { it.isNotBlank() }
            if (videoId == null && browseId == null) return false

            val kind = SpeedDialTileKind.entries.firstOrNull { it.name == kindName }
                ?: SpeedDialTileKind.SONG
            val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
            val subtitle = intent.getStringExtra(EXTRA_SUBTITLE).orEmpty()
            val id = intent.getStringExtra(EXTRA_ITEM_ID).orEmpty()
                .ifBlank { videoId ?: browseId ?: title }
            val thumbnailUrl = intent.getStringExtra(EXTRA_THUMBNAIL_URL)?.takeIf { it.isNotBlank() }

            intent.removeExtra(EXTRA_ITEM_ID)
            intent.removeExtra(EXTRA_TITLE)
            intent.removeExtra(EXTRA_SUBTITLE)
            intent.removeExtra(EXTRA_VIDEO_ID)
            intent.removeExtra(EXTRA_BROWSE_ID)
            intent.removeExtra(EXTRA_KIND)
            intent.removeExtra(EXTRA_THUMBNAIL_URL)

            _pendingTile.value = SpeedDialTileRequest(
                id = id,
                title = title,
                subtitle = subtitle,
                videoId = videoId,
                browseId = browseId,
                kind = kind,
                thumbnailUrl = thumbnailUrl,
            )
            return true
        }

        /** Marks the current [pendingTile] request as served. */
        fun handled() {
            _pendingTile.value = null
        }

        /**
         * Refreshes every placed Speed Dial widget off the calling thread.
         * No-ops immediately if the user has no Speed Dial widget placed.
         */
        fun refresh(context: Context) {
            val app = context.applicationContext
            scope.launch {
                val manager = runCatching { AppWidgetManager.getInstance(app) }.getOrNull()
                    ?: return@launch
                val ids = runCatching {
                    manager.getAppWidgetIds(ComponentName(app, SpeedDialWidget::class.java))
                }.getOrNull()
                if (ids == null || ids.isEmpty()) return@launch
                render(app, ids, deadline = null)
            }
        }

        private suspend fun render(context: Context, ids: IntArray, deadline: Long?) {
            val manager = runCatching { AppWidgetManager.getInstance(context) }.getOrNull() ?: return
            val snapshot = SpeedDialWidgetSnapshot.load(context)
            val nowPlaying = MediaWidgetSnapshot.load(context)
            val items = snapshot.items.take(SpeedDialWidgetSnapshot.MAX_ITEMS)
            val jobs = mutableListOf<Job>()
            for (id in ids) {
                val budget = when (deadline) {
                    null -> RENDER_TIMEOUT_MS
                    else -> minOf(RENDER_TIMEOUT_MS, deadline - SystemClock.elapsedRealtime())
                }
                if (budget <= 0L) break
                jobs += renderCoordinator.launchRender(scope, id) {
                    withTimeoutOrNull(budget) {
                        renderInstance(context, manager, id, items, nowPlaying)
                    }
                }
            }
            if (deadline != null) {
                jobs.joinAll()
            }
        }

        private suspend fun renderInstance(
            context: Context,
            manager: AppWidgetManager,
            id: Int,
            items: List<SpeedDialWidgetItem>,
            nowPlaying: MediaWidgetSnapshot,
        ) {
            val (widthDp, heightDp) = measureWidgetSizeDp(context, manager, id)
            val tier = selectLayoutTier(widthDp, heightDp)
            val visibleItems = items.take(tier.tileCount)
            val density = context.resources.displayMetrics.density
            val coverSizePx = (tier.coverDp * density).roundToInt().coerceIn(56, 112)
            val coverRadiusPx = (coverSizePx * TILE_CORNER_RATIO)
            val tileSizePx = computeTilePx(widthDp, density, tier, coverSizePx)
            val cornerRadiusPx = computeTileCornerRadiusPx(tileSizePx)

            if (!nowPlaying.hasTrack) {
                lastNowPlaying.remove(id)
            }

            val cached = visibleItems.map { item ->
                SpeedDialWidgetArt.peek(item, tileSizePx, cornerRadiusPx)
            }
            val cachedVisuals = if (nowPlaying.hasTrack) {
                if (tier.isFullPage) {
                    SpeedDialWidgetArt.peekNowPlayingBanner(
                        nowPlaying.artworkUrl,
                        HERO_BANNER_WIDTH_PX,
                        HERO_BANNER_HEIGHT_PX,
                    )
                } else {
                    SpeedDialWidgetArt.peekNowPlaying(nowPlaying.artworkUrl, coverSizePx)
                }
            } else {
                null
            }
            val needsTiles = visibleItems.isNotEmpty() && cached.any { it == null }
            val needsNowPlaying = nowPlaying.hasTrack &&
                !nowPlaying.artworkUrl.isNullOrBlank() &&
                cachedVisuals == null
            if (!needsTiles && !needsNowPlaying) {
                coroutineContext.ensureActive()
                if (visibleItems.isEmpty()) lastTiles.remove(id)
                if (nowPlaying.hasTrack && cachedVisuals != null) {
                    lastNowPlaying[id] = cachedVisuals
                }
                manager.push(
                    id,
                    buildViews(context, tier, visibleItems, cached, nowPlaying, cachedVisuals),
                )
                return
            }

            val (bitmaps, visuals) = coroutineScope {
                val tilesDeferred = visibleItems.map { item ->
                    async {
                        SpeedDialWidgetArt.render(context, item, tileSizePx, cornerRadiusPx)
                    }
                }
                val nowPlayingDeferred = if (nowPlaying.hasTrack && !nowPlaying.artworkUrl.isNullOrBlank()) {
                    async {
                        if (tier.isFullPage) {
                            SpeedDialWidgetArt.renderNowPlayingBanner(
                                context,
                                nowPlaying.artworkUrl,
                                HERO_BANNER_WIDTH_PX,
                                HERO_BANNER_HEIGHT_PX,
                                HERO_BANNER_TOP_RADIUS_DP * density,
                            )
                        } else {
                            SpeedDialWidgetArt.renderNowPlaying(
                                context,
                                nowPlaying.artworkUrl,
                                coverSizePx,
                                coverRadiusPx,
                            )
                        }
                    }
                } else {
                    null
                }
                tilesDeferred.awaitAll() to nowPlayingDeferred?.await()
            }
            coroutineContext.ensureActive()
            if (bitmaps.isNotEmpty()) lastTiles[id] = bitmaps else lastTiles.remove(id)
            if (nowPlaying.hasTrack && visuals != null) {
                lastNowPlaying[id] = visuals
            }
            manager.push(
                id,
                buildViews(context, tier, visibleItems, bitmaps, nowPlaying, visuals),
            )
        }

        private fun buildViews(
            context: Context,
            tier: SpeedDialLayoutTier,
            items: List<SpeedDialWidgetItem>,
            bitmaps: List<Bitmap?>,
            nowPlaying: MediaWidgetSnapshot,
            nowPlayingVisuals: NowPlayingVisuals?,
        ): RemoteViews {
            val views = RemoteViews(context.packageName, tier.layoutRes)
            val openApp = openAppIntent(context)
            views.setOnClickPendingIntent(android.R.id.background, openApp)

            // Samsung One UI 7+ native wallpaper blur activates on @android:id/background
            // when its background is a ColorDrawable with alpha strictly in 1..254
            // (paired with integer-flag app:widgetStyle="colorful" and app:widgetSize).
            val widgetStyle = AppSettings.speedDialWidgetStyle.value
            val (tintColor, showGlow) = when (widgetStyle) {
                SpeedDialWidgetStyle.FROSTED_GLASS ->
                    0x4D181C24.toInt() to false
                SpeedDialWidgetStyle.DYNAMIC_WALLPAPER -> {
                    val dynamicTint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        (context.getColor(android.R.color.system_accent1_700) and 0x00FFFFFF) or 0x66000000
                    } else {
                        0x521E2430.toInt()
                    }
                    dynamicTint to false
                }
                SpeedDialWidgetStyle.ARTWORK -> {
                    val rawTint = nowPlayingVisuals?.tintColor ?: SpeedDialWidgetArt.DEFAULT_TINT_COLOR
                    WidgetWipeTransition.clampBlurTintColor(rawTint) to true
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                views.setInt(
                    android.R.id.background,
                    "setBackgroundColor",
                    WidgetWipeTransition.clampBlurTintColor(tintColor),
                )
            }

            // Hybrid feathered artwork glow behind the top Now Playing bar (Artwork style only).
            val glow = nowPlayingVisuals?.glow?.takeIf { !it.isRecycled }
            if (showGlow && nowPlaying.hasTrack && glow != null) {
                views.setViewVisibility(R.id.speed_dial_now_playing_glow, View.VISIBLE)
                views.setImageViewBitmap(R.id.speed_dial_now_playing_glow, glow)
            } else {
                views.setViewVisibility(R.id.speed_dial_now_playing_glow, View.GONE)
            }

            // Now Playing cover, title/artist, and click target.
            val cover = nowPlayingVisuals?.cover?.takeIf { !it.isRecycled }
            if (nowPlaying.hasTrack && cover != null) {
                views.setImageViewBitmap(R.id.speed_dial_now_playing_art, cover)
            } else {
                views.setImageViewResource(
                    R.id.speed_dial_now_playing_art,
                    R.drawable.widget_speed_dial_tile_placeholder,
                )
            }

            if (nowPlaying.hasTrack) {
                val title = nowPlaying.title.ifBlank { context.getString(R.string.app_name) }
                views.setTextViewText(R.id.speed_dial_now_playing_title, title)
                if (tier.hasArtist) {
                    val artist = nowPlaying.artist.trim()
                    if (artist.isNotEmpty()) {
                        views.setViewVisibility(R.id.speed_dial_now_playing_artist, View.VISIBLE)
                        views.setTextViewText(R.id.speed_dial_now_playing_artist, artist)
                    } else {
                        views.setViewVisibility(R.id.speed_dial_now_playing_artist, View.GONE)
                    }
                }
                views.setOnClickPendingIntent(
                    R.id.speed_dial_now_playing_info,
                    openPlayerIntent(context),
                )
                if (tier.isFullPage) {
                    views.setOnClickPendingIntent(
                        R.id.speed_dial_now_playing_art,
                        openPlayerIntent(context),
                    )
                    views.setProgressBar(
                        R.id.speed_dial_progress,
                        1000,
                        nowPlaying.progressPermille,
                        false,
                    )
                }
            } else {
                views.setTextViewText(
                    R.id.speed_dial_now_playing_title,
                    context.getString(R.string.app_name),
                )
                if (tier.hasArtist) {
                    views.setViewVisibility(R.id.speed_dial_now_playing_artist, View.VISIBLE)
                    views.setTextViewText(
                        R.id.speed_dial_now_playing_artist,
                        context.getString(R.string.widget_open_bitchord),
                    )
                }
                views.setOnClickPendingIntent(R.id.speed_dial_now_playing_info, openApp)
                if (tier.isFullPage) {
                    views.setOnClickPendingIntent(R.id.speed_dial_now_playing_art, openApp)
                    views.setProgressBar(R.id.speed_dial_progress, 1000, 0, false)
                }
            }

            // Transport controls wired to MediaWidgetActions (no app launch).
            if (tier.isFullPage) {
                views.setInt(
                    R.id.speed_dial_toggle,
                    "setBackgroundResource",
                    if (nowPlaying.isPlaying) {
                        R.drawable.widget_speed_dial_play_circle_active
                    } else {
                        R.drawable.widget_speed_dial_play_circle
                    },
                )
                views.setImageViewResource(
                    R.id.speed_dial_toggle,
                    if (nowPlaying.isPlaying) {
                        R.drawable.ic_widget_speed_dial_pause_filled
                    } else {
                        R.drawable.ic_widget_speed_dial_play_filled
                    },
                )
            } else {
                views.setImageViewResource(
                    R.id.speed_dial_toggle,
                    if (nowPlaying.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
                )
            }
            views.setContentDescription(
                R.id.speed_dial_toggle,
                context.getString(
                    if (nowPlaying.isPlaying) R.string.widget_pause else R.string.widget_play,
                ),
            )
            if (nowPlaying.hasTrack) {
                views.setInt(R.id.speed_dial_toggle, "setImageAlpha", ALPHA_ENABLED)
                views.setOnClickPendingIntent(
                    R.id.speed_dial_toggle,
                    MediaWidgetActions.pendingIntent(context, MediaWidgetActions.ACTION_TOGGLE),
                )
                if (tier.hasSkipControls) {
                    views.setInt(
                        R.id.speed_dial_previous,
                        "setImageAlpha",
                        if (nowPlaying.hasPrevious) ALPHA_ENABLED else ALPHA_DISABLED,
                    )
                    views.setInt(
                        R.id.speed_dial_next,
                        "setImageAlpha",
                        if (nowPlaying.hasNext) ALPHA_ENABLED else ALPHA_DISABLED,
                    )
                    views.setOnClickPendingIntent(
                        R.id.speed_dial_previous,
                        MediaWidgetActions.pendingIntent(context, MediaWidgetActions.ACTION_PREVIOUS),
                    )
                    views.setOnClickPendingIntent(
                        R.id.speed_dial_next,
                        MediaWidgetActions.pendingIntent(context, MediaWidgetActions.ACTION_NEXT),
                    )
                }
            } else {
                views.setInt(R.id.speed_dial_toggle, "setImageAlpha", ALPHA_DISABLED)
                views.setOnClickPendingIntent(R.id.speed_dial_toggle, openApp)
                if (tier.hasSkipControls) {
                    views.setInt(R.id.speed_dial_previous, "setImageAlpha", ALPHA_DISABLED)
                    views.setInt(R.id.speed_dial_next, "setImageAlpha", ALPHA_DISABLED)
                    views.setOnClickPendingIntent(R.id.speed_dial_previous, openApp)
                    views.setOnClickPendingIntent(R.id.speed_dial_next, openApp)
                }
            }

            // Toggle optional rows when one XML layout serves two row counts.
            when (tier) {
                SpeedDialLayoutTier.WIDE_4X1 -> {
                    views.setViewVisibility(R.id.speed_dial_row_1_spacer, View.GONE)
                    views.setViewVisibility(R.id.speed_dial_row_1, View.GONE)
                }
                SpeedDialLayoutTier.WIDE_4X2 -> {
                    views.setViewVisibility(R.id.speed_dial_row_1_spacer, View.VISIBLE)
                    views.setViewVisibility(R.id.speed_dial_row_1, View.VISIBLE)
                }
                SpeedDialLayoutTier.LARGE_3X4 -> {
                    views.setViewVisibility(R.id.speed_dial_row_3_spacer, View.GONE)
                    views.setViewVisibility(R.id.speed_dial_row_3, View.GONE)
                }
                SpeedDialLayoutTier.XLARGE_4X4 -> {
                    views.setViewVisibility(R.id.speed_dial_row_3_spacer, View.VISIBLE)
                    views.setViewVisibility(R.id.speed_dial_row_3, View.VISIBLE)
                }
                SpeedDialLayoutTier.COMPACT_2X2 -> Unit
                SpeedDialLayoutTier.FULL_PAGE_4X4 -> Unit
            }

            for (slot in 0 until tier.tileCount) {
                val viewId = TILE_IDS[slot]
                val item = items.getOrNull(slot)
                if (item != null) {
                    val bitmap = bitmaps.getOrNull(slot)?.takeIf { !it.isRecycled }
                    if (bitmap != null) {
                        views.setImageViewBitmap(viewId, bitmap)
                    } else {
                        views.setImageViewResource(
                            viewId,
                            if (item.kind == SpeedDialTileKind.ARTIST) {
                                R.drawable.widget_speed_dial_tile_placeholder_circle
                            } else {
                                R.drawable.widget_speed_dial_tile_placeholder
                            },
                        )
                    }
                    views.setContentDescription(viewId, contentDescriptionFor(context, item))
                    views.setOnClickPendingIntent(viewId, tileClickIntent(context, slot, item))
                } else {
                    views.setImageViewResource(viewId, R.drawable.widget_speed_dial_tile_empty)
                    views.setContentDescription(
                        viewId,
                        context.getString(R.string.widget_open_bitchord),
                    )
                    views.setOnClickPendingIntent(viewId, openApp)
                }
            }
            return views
        }

        private fun contentDescriptionFor(context: Context, item: SpeedDialWidgetItem): String {
            val title = item.title.trim().ifBlank { context.getString(R.string.widget_speed_dial_title) }
            val subtitle = item.subtitle.trim()
            return if (subtitle.isNotBlank()) "$title, $subtitle" else title
        }

        private fun openAppIntent(context: Context): PendingIntent {
            val intent = Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            return PendingIntent.getActivity(
                context,
                REQUEST_OPEN_APP,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun openPlayerIntent(context: Context): PendingIntent {
            val intent = Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(PlayerDeepLink.EXTRA_OPEN_PLAYER, true)
            return PendingIntent.getActivity(
                context,
                REQUEST_OPEN_PLAYER,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun tileClickIntent(
            context: Context,
            slot: Int,
            item: SpeedDialWidgetItem,
        ): PendingIntent {
            val isSpotifyBrowse = item.browseId?.startsWith(SPOTIFY_PAGE_PREFIX) == true
            val playsInBackground = when (item.kind) {
                SpeedDialTileKind.SONG -> item.videoId != null
                SpeedDialTileKind.ALBUM,
                SpeedDialTileKind.PLAYLIST -> (item.browseId != null && !isSpotifyBrowse) || item.videoId != null
                SpeedDialTileKind.ARTIST -> false
            }
            if (playsInBackground) {
                return MediaWidgetActions.playSpeedDialIntent(context, slot, item)
            }
            // Explicit component with no action so singleTask MainActivity always
            // delivers onNewIntent when the app is already running.
            val intent = Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(EXTRA_ITEM_ID, item.id)
                .putExtra(EXTRA_TITLE, item.title)
                .putExtra(EXTRA_SUBTITLE, item.subtitle)
                .putExtra(EXTRA_KIND, item.kind.name)
                .apply {
                    item.videoId?.let { putExtra(EXTRA_VIDEO_ID, it) }
                    item.browseId?.let { putExtra(EXTRA_BROWSE_ID, it) }
                    item.thumbnailUrl?.let { putExtra(EXTRA_THUMBNAIL_URL, it) }
                }
            return PendingIntent.getActivity(
                context,
                REQUEST_TILE_BASE + slot,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        /** Picks the responsive layout tier matching the widget's measured size in dp. */
        internal fun selectLayoutTier(widthDp: Int, heightDp: Int): SpeedDialLayoutTier = when {
            widthDp < COMPACT_MAX_WIDTH_DP -> SpeedDialLayoutTier.COMPACT_2X2
            heightDp < WIDE_4X1_MAX_HEIGHT_DP -> SpeedDialLayoutTier.WIDE_4X1
            heightDp < WIDE_4X2_MAX_HEIGHT_DP -> SpeedDialLayoutTier.WIDE_4X2
            heightDp < LARGE_3X4_MAX_HEIGHT_DP -> SpeedDialLayoutTier.LARGE_3X4
            heightDp < XLARGE_4X4_MAX_HEIGHT_DP -> SpeedDialLayoutTier.XLARGE_4X4
            else -> SpeedDialLayoutTier.FULL_PAGE_4X4
        }

        internal fun heroCoverBytes(tier: SpeedDialLayoutTier, coverSizePx: Int): Int =
            if (tier.isFullPage) {
                HERO_BANNER_WIDTH_PX * HERO_BANNER_HEIGHT_PX * BYTES_PER_PIXEL
            } else {
                coverSizePx * coverSizePx * BYTES_PER_PIXEL
            }

        /**
         * Measures a safe square tile bitmap size in pixels using the remaining
         * ARGB_8888 payload budget after subtracting the hero cover and glow so
         * total `RemoteViews` bitmaps stay safely below Android's Binder limit
         * (~512 KB) even at 16 tiles.
         */
        internal fun computeTilePx(
            widthDp: Int,
            density: Float,
            tier: SpeedDialLayoutTier,
            coverSizePx: Int,
        ): Int {
            val coverBytes = heroCoverBytes(tier, coverSizePx)
            val tileBudget = (MAX_PAYLOAD_BYTES - GLOW_BYTES - coverBytes).coerceAtLeast(0)
            val maxTilePxByBudget = sqrt(
                (tileBudget / (tier.tileCount * BYTES_PER_PIXEL)).toDouble(),
            ).toInt().coerceAtLeast(MIN_TILE_PX)
            val tileWidthDp = ((widthDp - HORIZONTAL_CHROME_DP) / tier.columns).coerceAtLeast(36)
            val desiredTilePx = (tileWidthDp * density).roundToInt()
            return desiredTilePx.coerceIn(MIN_TILE_PX, minOf(MAX_TILE_PX, maxTilePxByBudget))
        }

        /**
         * Keeps non-artist tile corners strictly proportional to the rendered bitmap
         * size so shrinking tiles to satisfy the Binder budget never rounds squares
         * into circles on high-density screens.
         */
        internal fun computeTileCornerRadiusPx(tileSizePx: Int): Float =
            (tileSizePx * TILE_CORNER_RATIO).coerceAtLeast(1f)

        private fun measureWidgetSizeDp(
            context: Context,
            manager: AppWidgetManager,
            id: Int,
        ): Pair<Int, Int> {
            val options = runCatching { manager.getAppWidgetOptions(id) }.getOrNull()
            val landscape =
                context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            val widthDp = options?.getInt(
                if (landscape) {
                    AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH
                } else {
                    AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH
                },
            )?.takeIf { it > 0 } ?: FALLBACK_WIDTH_DP
            val heightDp = options?.getInt(
                if (landscape) {
                    AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT
                } else {
                    AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT
                },
            )?.takeIf { it > 0 } ?: FALLBACK_HEIGHT_DP
            return widthDp to heightDp
        }

        private fun AppWidgetManager.push(id: Int, views: RemoteViews) {
            runCatching { updateAppWidget(id, views) }
        }

        private val TILE_IDS = intArrayOf(
            R.id.speed_dial_tile_0,
            R.id.speed_dial_tile_1,
            R.id.speed_dial_tile_2,
            R.id.speed_dial_tile_3,
            R.id.speed_dial_tile_4,
            R.id.speed_dial_tile_5,
            R.id.speed_dial_tile_6,
            R.id.speed_dial_tile_7,
            R.id.speed_dial_tile_8,
            R.id.speed_dial_tile_9,
            R.id.speed_dial_tile_10,
            R.id.speed_dial_tile_11,
            R.id.speed_dial_tile_12,
            R.id.speed_dial_tile_13,
            R.id.speed_dial_tile_14,
            R.id.speed_dial_tile_15,
        )

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        private val lastTiles = ConcurrentHashMap<Int, List<Bitmap>>()
        private val lastNowPlaying = ConcurrentHashMap<Int, NowPlayingVisuals>()
        private val renderCoordinator = WidgetRenderCoordinator()

        private const val FALLBACK_WIDTH_DP = 250
        private const val FALLBACK_HEIGHT_DP = 110
        private const val HORIZONTAL_CHROME_DP = 52
        private const val COMPACT_MAX_WIDTH_DP = 195
        private const val WIDE_4X1_MAX_HEIGHT_DP = 135
        private const val WIDE_4X2_MAX_HEIGHT_DP = 260
        private const val LARGE_3X4_MAX_HEIGHT_DP = 350
        private const val XLARGE_4X4_MAX_HEIGHT_DP = 480

        internal const val HERO_BANNER_WIDTH_PX = 200
        internal const val HERO_BANNER_HEIGHT_PX = 112
        private const val HERO_BANNER_TOP_RADIUS_DP = 14f

        private const val BYTES_PER_PIXEL = 4
        private const val GLOW_BYTES = 160 * 64 * BYTES_PER_PIXEL
        private const val MAX_PAYLOAD_BYTES = 430_080
        private const val MIN_TILE_PX = 48
        private const val MAX_TILE_PX = 128
        private const val TILE_CORNER_RATIO = 0.2f

        private const val ALPHA_ENABLED = 255
        private const val ALPHA_DISABLED = 96

        private const val RENDER_TIMEOUT_MS = 7_500L
        private const val BROADCAST_BUDGET_MS = 8_000L

        private const val REQUEST_OPEN_APP = 200
        private const val REQUEST_OPEN_PLAYER = 201
        private const val REQUEST_TILE_BASE = 210
    }
}
