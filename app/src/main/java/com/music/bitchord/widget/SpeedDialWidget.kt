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
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Bundle
import android.os.SystemClock
import android.widget.RemoteViews
import com.music.bitchord.MainActivity
import com.music.bitchord.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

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
 * The 4×2 Speed Dial home-screen widget: a translucent dark rounded card titled
 * "Speed dial" holding a 4×2 grid of up to 8 quick-access tiles (rounded
 * squares for songs, albums, and playlists; circles for artists).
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
        for (id in ids) lastTiles.remove(id)
    }

    override fun onDisabled(context: Context) {
        lastTiles.clear()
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
            val items = snapshot.items.take(SpeedDialWidgetSnapshot.MAX_ITEMS)
            for (id in ids) {
                val budget = when (deadline) {
                    null -> RENDER_TIMEOUT_MS
                    else -> minOf(RENDER_TIMEOUT_MS, deadline - SystemClock.elapsedRealtime())
                }
                if (budget <= 0L) return
                withTimeoutOrNull(budget) {
                    renderInstance(context, manager, id, items)
                }
            }
        }

        private suspend fun renderInstance(
            context: Context,
            manager: AppWidgetManager,
            id: Int,
            items: List<SpeedDialWidgetItem>,
        ) {
            val tileSizePx = measureTilePx(context, manager, id)
            val cornerRadiusPx = (tileSizePx * TILE_CORNER_RATIO)
                .coerceAtLeast(context.resources.getDimension(R.dimen.widget_speed_dial_tile_radius))

            // Fast first push using in-memory cached bitmaps (or previous push's
            // bitmaps) so labels and click targets stay live while art loads.
            val cached = items.mapIndexed { index, item ->
                SpeedDialWidgetArt.peek(item, tileSizePx, cornerRadiusPx)
                    ?: lastTiles[id]?.getOrNull(index)?.takeIf { !it.isRecycled }
            }
            val needsFetch = items.isNotEmpty() && items.indices.any { index ->
                SpeedDialWidgetArt.peek(items[index], tileSizePx, cornerRadiusPx) == null
            }
            if (needsFetch || items.isEmpty()) {
                manager.push(id, buildViews(context, items, cached))
            }
            if (items.isEmpty()) {
                lastTiles.remove(id)
                return
            }

            val bitmaps = coroutineScope {
                items.map { item ->
                    async {
                        SpeedDialWidgetArt.render(context, item, tileSizePx, cornerRadiusPx)
                    }
                }.awaitAll()
            }
            lastTiles[id] = bitmaps
            manager.push(id, buildViews(context, items, bitmaps))
        }

        private fun buildViews(
            context: Context,
            items: List<SpeedDialWidgetItem>,
            bitmaps: List<Bitmap?>,
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_speed_dial)
            views.setTextViewText(
                R.id.widget_speed_dial_header,
                context.getString(R.string.widget_speed_dial_title),
            )
            views.setOnClickPendingIntent(R.id.widget_root, openAppIntent(context))

            for (slot in TILE_IDS.indices) {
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
                    views.setOnClickPendingIntent(viewId, openAppIntent(context))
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

        private fun tileClickIntent(
            context: Context,
            slot: Int,
            item: SpeedDialWidgetItem,
        ): PendingIntent {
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

        /**
         * Measures a safe square tile bitmap size in pixels. Capped at
         * [MAX_TILE_PX] so 8 ARGB_8888 bitmaps stay comfortably inside Android's
         * RemoteViews Binder transaction limit (~512 KB total).
         */
        private fun measureTilePx(
            context: Context,
            manager: AppWidgetManager,
            id: Int,
        ): Int {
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
            val density = context.resources.displayMetrics.density
            val tileWidthDp = ((widthDp - HORIZONTAL_CHROME_DP) / COLUMNS).coerceAtLeast(36)
            return (tileWidthDp * density).roundToInt().coerceIn(MIN_TILE_PX, MAX_TILE_PX)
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
        )

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        private val lastTiles = ConcurrentHashMap<Int, List<Bitmap>>()

        private const val COLUMNS = 4
        private const val FALLBACK_WIDTH_DP = 250
        private const val HORIZONTAL_CHROME_DP = 52
        private const val MIN_TILE_PX = 64
        private const val MAX_TILE_PX = 128
        private const val TILE_CORNER_RATIO = 0.2f

        private const val RENDER_TIMEOUT_MS = 7_500L
        private const val BROADCAST_BUDGET_MS = 8_000L

        private const val REQUEST_OPEN_APP = 200
        private const val REQUEST_TILE_BASE = 210
    }
}
