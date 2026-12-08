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
package com.music.bitchord.ui.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.content.res.ResourcesCompat
import com.music.bitchord.R
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.replay.Fonts
import com.music.bitchord.ui.replay.drawArtwork
import com.music.bitchord.ui.replay.drawBackdrop
import com.music.bitchord.ui.replay.ellipsised
import com.music.bitchord.ui.replay.loadBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Renders a shareable artwork card for [song] at full 1080px width in either 9:16 Story
 * or 4:5 Card proportions using the app's artwork backdrop and typography.
 */
internal suspend fun renderSongShareCard(
    context: Context,
    song: Song,
    artworkUrl: String?,
    story: Boolean = true,
    showLogo: Boolean = true,
    transparent: Boolean = false,
): Bitmap = withContext(Dispatchers.Default) {
    val type = Fonts(context)
    val cover = artworkUrl?.let { loadBitmap(context, it) }
    val width = CARD_W
    val height = if (story) STORY_H else CARD_H

    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    if (!transparent) {
        drawBackdrop(canvas, cover, 0f, height.toFloat())
        val vignette = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                0f,
                height.toFloat(),
                intArrayOf(0x28000000, 0x10000000, 0x64000000),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), vignette)
    }

    val panelW = if (story) 840f else 900f
    val panelPad = if (story) 64f else 60f
    val artSize = panelW - panelPad * 2f
    val albumLine = song.albumName?.takeIf {
        it.isNotBlank() && !it.equals(song.title, ignoreCase = true)
    }

    val titlePaint = type.heading(if (story) 52f else 48f, Color.WHITE)
    val artistPaint = type.body(if (story) 38f else 36f, 0xCCFFFFFF.toInt(), bold = true)
    val albumPaint = type.body(30f, 0x8AFFFFFF.toInt())

    val titleLines = wrapTitle(song.title.ifBlank { song.videoId }, titlePaint, artSize, maxLines = 2)
    val titleLineHeight = (titlePaint.descent() - titlePaint.ascent()) * 1.12f
    val artistHeight = artistPaint.descent() - artistPaint.ascent()
    val albumHeight = if (albumLine != null) (albumPaint.descent() - albumPaint.ascent()) + 12f else 0f
    val logoBlockHeight = if (showLogo) 74f else 0f

    val panelH = panelPad +
        artSize +
        48f +
        titleLines.size * titleLineHeight +
        14f +
        artistHeight +
        albumHeight +
        logoBlockHeight +
        panelPad

    val left = (width - panelW) / 2f
    val top = (height - panelH) / 2f
    val panelRect = RectF(left, top, left + panelW, top + panelH)

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    fillPaint.color = 0x22000000
    canvas.drawRoundRect(panelRect, PANEL_RADIUS, PANEL_RADIUS, fillPaint)
    fillPaint.color = 0x1AFFFFFF
    canvas.drawRoundRect(panelRect, PANEL_RADIUS, PANEL_RADIUS, fillPaint)
    val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f
        color = 0x28FFFFFF
    }
    canvas.drawRoundRect(panelRect, PANEL_RADIUS, PANEL_RADIUS, rimPaint)

    val artX = left + panelPad
    val artY = top + panelPad
    val artShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x44000000
        setShadowLayer(44f, 0f, 18f, 0x70000000)
    }
    val artBounds = RectF(artX, artY, artX + artSize, artY + artSize)
    canvas.drawRoundRect(artBounds, artSize * 0.10f, artSize * 0.10f, artShadowPaint)
    drawArtwork(canvas, cover, song.title, artX, artY, artSize, circular = false)

    var cursorY = artY + artSize + 50f - titlePaint.ascent()
    titleLines.forEachIndexed { idx, line ->
        canvas.drawText(line, artX, cursorY, titlePaint)
        if (idx < titleLines.lastIndex) cursorY += titleLineHeight
    }

    cursorY += titlePaint.descent() + 18f - artistPaint.ascent()
    canvas.drawText(ellipsised(song.artist, artistPaint, artSize), artX, cursorY, artistPaint)

    if (albumLine != null) {
        cursorY += artistPaint.descent() + 12f - albumPaint.ascent()
        canvas.drawText(ellipsised(albumLine, albumPaint, artSize), artX, cursorY, albumPaint)
    }

    if (showLogo) {
        val brandY = top + panelH - panelPad
        val brandPaint = type.body(30f, 0xB8FFFFFF.toInt(), bold = true)
        val mark = runCatching {
            ResourcesCompat.getDrawable(context.resources, R.drawable.ic_logo, null)
        }.getOrNull()
        var brandX = artX
        if (mark != null) {
            val markH = 26f
            val markW = markH * mark.intrinsicWidth / mark.intrinsicHeight.coerceAtLeast(1)
            mark.setTint(0xCCFFFFFF.toInt())
            mark.setBounds(
                brandX.toInt(),
                (brandY - markH + 2f).toInt(),
                (brandX + markW).toInt(),
                (brandY + 2f).toInt(),
            )
            mark.draw(canvas)
            brandX += markW + 10f
        }
        canvas.drawText(BRAND, brandX, brandY, brandPaint)
    }

    bitmap
}

private fun wrapTitle(
    title: String,
    paint: Paint,
    maxWidth: Float,
    maxLines: Int,
): List<String> {
    val clean = title.trim()
    if (clean.isEmpty()) return listOf("")
    val out = mutableListOf<String>()
    var remaining = clean
    while (remaining.isNotEmpty() && out.size < maxLines) {
        if (out.size == maxLines - 1) {
            out += ellipsised(remaining, paint, maxWidth)
            break
        }
        val fit = paint.breakText(remaining, true, maxWidth, null)
        if (fit <= 0 || fit >= remaining.length) {
            out += remaining
            break
        }
        val space = remaining.lastIndexOf(' ', fit - 1)
        val take = if (space > 0) space else fit
        out += remaining.substring(0, take).trimEnd()
        remaining = remaining.substring(take).trimStart()
    }
    return out
}

private const val CARD_W = 1080
private const val CARD_H = 1350
private const val STORY_H = 1920
private const val PANEL_RADIUS = 50f
private const val BRAND = "ChordPlay"
