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
package com.music.bitchord.ui.icons

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Thick-stroke, round-capped icons in the spirit of Telegram's modern icon set.
 * Drawn as strokes so the 2.2px weight + round joins read as a single polished
 * family. Tint is applied by [androidx.compose.material3.Icon].
 *
 * [Home] is the exception and says why it is one.
 */
object BitChordIcons {

    private const val STROKE = 2.2f
    private val stroke = SolidColor(Color.Black)

    /** Compact list and quotation-bubble shapes used by the player controls. */
    val Queue: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_queue", defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round) {
                for (y in listOf(6f, 12f, 18f)) {
                    moveTo(8f, y)
                    lineTo(21f, y)
                }
            }
            path(fill = stroke) {
                for (y in listOf(6f, 12f, 18f)) {
                    moveTo(4.35f, y)
                    arcToRelative(1.25f, 1.25f, 0f, true, true, -2.5f, 0f)
                    arcToRelative(1.25f, 1.25f, 0f, true, true, 2.5f, 0f)
                    close()
                }
            }
        }.build()
    }

    /** 3-dot + 3-line queue mark with top-right Repeat All arrows badge. */
    val PlayerQueueRepeat: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_player_queue_repeat",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            queueRowsWithBadge()
            path(
                stroke = stroke,
                strokeLineWidth = 1.25f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(15.85f, 6.20f)
                verticalLineTo(5.65f)
                curveTo(15.85f, 5.18f, 16.22f, 4.82f, 16.68f, 4.82f)
                horizontalLineTo(19.65f)
                moveTo(18.95f, 4.02f)
                lineTo(19.95f, 4.82f)
                lineTo(18.95f, 5.62f)
                moveTo(20.55f, 6.90f)
                verticalLineTo(7.45f)
                curveTo(20.55f, 7.92f, 20.18f, 8.28f, 19.72f, 8.28f)
                horizontalLineTo(16.75f)
                moveTo(17.45f, 7.48f)
                lineTo(16.45f, 8.28f)
                lineTo(17.45f, 9.08f)
            }
        }.build()
    }

    /** 3-dot + 3-line queue mark with top-right Repeat One ("1") badge. */
    val PlayerQueueRepeatOne: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_player_queue_repeat_one",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            queueRowsWithBadge()
            path(
                stroke = stroke,
                strokeLineWidth = 1.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(15.25f, 6.1f)
                verticalLineTo(4.9f)
                curveTo(15.25f, 4.4f, 15.65f, 4.0f, 16.15f, 4.0f)
                horizontalLineTo(19.85f)
                moveTo(19.05f, 3.2f)
                lineTo(20.10f, 4.0f)
                lineTo(19.05f, 4.8f)
                moveTo(20.95f, 7.4f)
                verticalLineTo(8.6f)
                curveTo(20.95f, 9.1f, 20.55f, 9.5f, 20.05f, 9.5f)
                horizontalLineTo(16.35f)
                moveTo(17.15f, 8.7f)
                lineTo(16.10f, 9.5f)
                lineTo(17.15f, 10.3f)
            }
            path(
                stroke = stroke,
                strokeLineWidth = 1.3f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(17.4f, 6.0f)
                lineTo(18.15f, 5.45f)
                lineTo(18.15f, 8.15f)
            }
        }.build()
    }

    /** 3-dot + 3-line queue mark with top-right crossing Shuffle arrows badge. */
    val PlayerQueueShuffle: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_player_queue_shuffle",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            queueRowsWithBadge()
            path(
                stroke = stroke,
                strokeLineWidth = 1.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(15.00f, 4.90f)
                horizontalLineTo(16.90f)
                lineTo(19.40f, 8.60f)
                horizontalLineTo(20.55f)
                moveTo(15.00f, 8.60f)
                horizontalLineTo(16.90f)
                lineTo(19.40f, 4.90f)
                horizontalLineTo(20.55f)
                moveTo(19.60f, 3.95f)
                lineTo(20.70f, 4.90f)
                lineTo(19.60f, 5.85f)
                moveTo(19.60f, 7.65f)
                lineTo(20.70f, 8.60f)
                lineTo(19.60f, 9.55f)
            }
        }.build()
    }

    /** 3-dot + 3-line queue mark with top-right Autoplay infinity badge. */
    val PlayerQueueAutoplay: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_player_queue_autoplay",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            queueRowsWithBadge()
            path(
                stroke = stroke,
                strokeLineWidth = 1.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(18f, 6.75f)
                curveTo(17.4f, 5.60f, 16.9f, 5.05f, 16.1f, 5.05f)
                arcToRelative(1.7f, 1.7f, 0f, isMoreThanHalf = false, isPositiveArc = false, 0f, 3.4f)
                curveTo(16.9f, 8.45f, 17.4f, 7.90f, 18f, 6.75f)
                curveTo(18.6f, 5.60f, 19.1f, 5.05f, 19.9f, 5.05f)
                arcToRelative(1.7f, 1.7f, 0f, isMoreThanHalf = false, isPositiveArc = true, 0f, 3.4f)
                curveTo(19.1f, 8.45f, 18.6f, 7.90f, 18f, 6.75f)
            }
        }.build()
    }

    /** Unified quote marks icon used across portrait, landscape, desktop, and preview lyrics toggles. */
    val LyricsQuoteMarks: ImageVector
        get() = Icons.Rounded.FormatQuote

    /** Stacked playlist bars with an eighth note, unified across Home, Speed Dial, Library, and Desktop. */
    val Playlist: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_playlist",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(
                stroke = stroke,
                strokeLineWidth = 2.05f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(3.5f, 6.5f); lineTo(19.5f, 6.5f)
                moveTo(3.5f, 11.5f); lineTo(14.0f, 11.5f)
                moveTo(3.5f, 16.5f); lineTo(10.8f, 16.5f)
                moveTo(17.8f, 18.2f); lineTo(17.8f, 10.6f); lineTo(21.0f, 12.2f)
            }
            path(fill = stroke) {
                circle(15.55f, 18.2f, 2.45f)
            }
        }.build()
    }

    /** Stacked playlist bars with a "+" mark for Add to playlist actions across Player, Detail, and menus. */
    val PlaylistAdd: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_playlist_add",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(
                stroke = stroke,
                strokeLineWidth = 2.05f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(3.5f, 6.5f); lineTo(19.5f, 6.5f)
                moveTo(3.5f, 11.5f); lineTo(14.5f, 11.5f)
                moveTo(3.5f, 16.5f); lineTo(11.5f, 16.5f)
                moveTo(14.5f, 16.5f); lineTo(20.5f, 16.5f)
                moveTo(17.5f, 13.5f); lineTo(17.5f, 19.5f)
            }
        }.build()
    }

    /** Queue icon with top line highlighted with leading play indicator ("Play next"). */
    val PlayNext: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_play_next", defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(fill = stroke) {
                moveTo(3f, 4f)
                lineTo(7.5f, 6.5f)
                lineTo(3f, 9f)
                close()
            }
            path(stroke = stroke, strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Round) {
                moveTo(10.5f, 6.5f)
                lineTo(21f, 6.5f)
                moveTo(3.5f, 12.5f)
                lineTo(21f, 12.5f)
                moveTo(3.5f, 18.5f)
                lineTo(21f, 18.5f)
            }
        }.build()
    }

    /** Queue icon with bottom line highlighted with leading play indicator ("Add to queue"). */
    val AddToQueue: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_add_to_queue", defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(stroke = stroke, strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Round) {
                moveTo(3.5f, 6.5f)
                lineTo(21f, 6.5f)
                moveTo(3.5f, 12.5f)
                lineTo(21f, 12.5f)
                moveTo(10.5f, 18.5f)
                lineTo(21f, 18.5f)
            }
            path(fill = stroke) {
                moveTo(3f, 16f)
                lineTo(7.5f, 18.5f)
                lineTo(3f, 21f)
                close()
            }
        }.build()
    }

    /** Aspect ratio fit / zoom toggle icon matching Prism & video player conventions. */
    val AspectRatio: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_aspect_ratio", defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(6f, 5f)
                lineTo(18f, 5f)
                arcToRelative(3f, 3f, 0f, false, true, 3f, 3f)
                lineTo(21f, 16f)
                arcToRelative(3f, 3f, 0f, false, true, -3f, 3f)
                lineTo(6f, 19f)
                arcToRelative(3f, 3f, 0f, false, true, -3f, -3f)
                lineTo(3f, 8f)
                arcToRelative(3f, 3f, 0f, false, true, 3f, -3f)
                close()
            }
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(7f, 11f)
                lineTo(7f, 9f)
                lineTo(9.5f, 9f)
                moveTo(17f, 13f)
                lineTo(17f, 15f)
                lineTo(14.5f, 15f)
            }
        }.build()
    }

    /** Edge-to-edge / Full-bleed video expand toggle icon (top-left arrow ↖). */
    val FillIn: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_fill_in", defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(stroke = stroke, strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(17.5f, 17.5f)
                lineTo(7f, 7f)
                moveTo(7f, 14.5f)
                lineTo(7f, 7f)
                lineTo(14.5f, 7f)
            }
        }.build()
    }

    /** Picture-in-Picture mode icon. */
    val PictureInPicture: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_pip", defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(6f, 5f)
                lineTo(18f, 5f)
                arcToRelative(3f, 3f, 0f, false, true, 3f, 3f)
                lineTo(21f, 16f)
                arcToRelative(3f, 3f, 0f, false, true, -3f, 3f)
                lineTo(6f, 19f)
                arcToRelative(3f, 3f, 0f, false, true, -3f, -3f)
                lineTo(3f, 8f)
                arcToRelative(3f, 3f, 0f, false, true, 3f, -3f)
                close()
            }
            path(fill = stroke) {
                moveTo(13f, 12f)
                lineTo(18f, 12f)
                arcToRelative(1f, 1f, 0f, false, true, 1f, 1f)
                lineTo(19f, 16f)
                arcToRelative(1f, 1f, 0f, false, true, -1f, 1f)
                lineTo(13f, 17f)
                arcToRelative(1f, 1f, 0f, false, true, -1f, -1f)
                lineTo(12f, 13f)
                arcToRelative(1f, 1f, 0f, false, true, 1f, -1f)
                close()
            }
        }.build()
    }

    val LyricsQuote: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_lyrics_quote", defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(
                stroke = stroke, strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(6f, 3.5f)
                lineTo(18f, 3.5f)
                quadTo(21f, 3.5f, 21f, 6.5f)
                lineTo(21f, 15f)
                quadTo(21f, 18f, 18f, 18f)
                lineTo(10f, 18f)
                lineTo(6f, 21f)
                lineTo(6f, 18f)
                quadTo(3f, 18f, 3f, 15f)
                lineTo(3f, 6.5f)
                quadTo(3f, 3.5f, 6f, 3.5f)
                close()
            }
            path(fill = stroke) {
                for (x in listOf(7.6f, 12.8f)) {
                    moveTo(x, 8f)
                    lineTo(x + 3f, 8f)
                    lineTo(x + 3f, 11.1f)
                    quadTo(x + 3f, 13.2f, x + 0.5f, 13.7f)
                    lineTo(x + 0.5f, 12.3f)
                    quadTo(x + 1.7f, 12f, x + 1.7f, 11f)
                    lineTo(x, 11f)
                    close()
                }
            }
        }.build()
    }

    val Play: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_play",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(
                stroke = stroke,
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                fill = stroke,
            ) {
                moveTo(6.8f, 4.8f)
                lineTo(19.2f, 12f)
                lineTo(6.8f, 19.2f)
                close()
            }
        }.build()
    }

    /**
     * The one solid icon in the set, and the tab bar is why.
     *
     * Selection here is carried by tint alone — see `GlassNavBar`, where the
     * unselected tabs are the same glyph at 65% — so the home tab is the anchor
     * of the bar rather than a state of it, and a filled silhouette reads as
     * that anchor at 24dp where a four-stroke outline reads as detail.
     *
     * Filled *and* stroked, with the same path. The outline of a house is all
     * corners — an apex, two shoulders, two door jambs — and stroking the fill
     * with a round-joined pen is what rounds every one of them at once, for a
     * geometry that stays nine straight lines. The numbers below are therefore
     * inset by half the stroke: the pen puts back what they give up, and the
     * door notch is drawn oversized for the same reason, since the pen closes
     * in on it from both jambs.
     */
    val Home: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_home",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(
                fill = stroke,
                stroke = stroke,
                strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Roof, flush with the walls rather than overhanging them: an
                // eave narrower than the pen it is drawn with comes out as a
                // blob on the corner instead of a ledge.
                moveTo(12f, 4.05f)
                lineTo(19.75f, 11.35f)
                // Right wall, down to the floor
                lineTo(19.75f, 19.65f)
                // Door, cut up out of the bottom edge
                lineTo(14.95f, 19.65f)
                lineTo(14.95f, 15.6f)
                lineTo(9.05f, 15.6f)
                lineTo(9.05f, 19.65f)
                // Left wall, back up to the apex
                lineTo(4.25f, 19.65f)
                lineTo(4.25f, 11.35f)
                close()
            }
        }.build()
    }

    val HomeOutlined: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_home_outlined",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(
                stroke = stroke,
                strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 4.05f)
                lineTo(19.75f, 11.35f)
                lineTo(19.75f, 19.65f)
                lineTo(14.95f, 19.65f)
                lineTo(14.95f, 15.6f)
                lineTo(9.05f, 15.6f)
                lineTo(9.05f, 19.65f)
                lineTo(4.25f, 19.65f)
                lineTo(4.25f, 11.35f)
                close()
            }
        }.build()
    }

    /**
     * The phone tab bar's Explore, Library and Search glyphs: solid-weight
     * iOS shapes rather than this file's stroked family, taken from the
     * outlines of Flutter's cupertino_icons font (MIT) — square_grid_2x2,
     * square_stack_fill and search.
     *
     * Each is the glyph laid out the way the font sets it: the 512-unit em
     * box is the viewport, the baseline sits at the font's ascent share of
     * it, and the advance is centred. So they keep the font's own optical
     * size and weight against one another at any icon size.
     */
    val TabExplore: ImageVector by lazy {
        fontGlyph(
            "bc_tab_explore",
            "M99.5 230.24Q58.5 230.24 58.5 188.24V93.24Q58.5 51.24 99.5 51.24H197.5Q238.5 51.24 238.5 93.24V188.24Q238.5 230.24 197.5 230.24Z" +
                "M314.5 230.24Q273.5 230.24 273.5 188.24V93.24Q273.5 51.24 314.5 51.24H412.5Q453.5 51.24 453.5 93.24V188.24Q453.5 230.24 412.5 230.24Z" +
                "M99.5 200.24H196.5Q207.5 200.24 207.5 188.24V93.24Q207.5 81.24 196.5 81.24H99.5Q88.5 81.24 88.5 93.24V188.24Q88.5 200.24 99.5 200.24Z" +
                "M314.5 200.24H411.5Q422.5 200.24 422.5 188.24V93.24Q422.5 81.24 411.5 81.24H314.5Q303.5 81.24 303.5 93.24V188.24Q303.5 200.24 314.5 200.24Z" +
                "M99.5 445.24Q58.5 445.24 58.5 403.24V307.24Q58.5 266.24 99.5 266.24H197.5Q238.5 266.24 238.5 307.24V403.24Q238.5 445.24 197.5 445.24Z" +
                "M314.5 445.24Q273.5 445.24 273.5 403.24V307.24Q273.5 266.24 314.5 266.24H412.5Q453.5 266.24 453.5 307.24V403.24Q453.5 445.24 412.5 445.24Z" +
                "M99.5 415.24H196.5Q207.5 415.24 207.5 403.24V308.24Q207.5 296.24 196.5 296.24H99.5Q88.5 296.24 88.5 308.24V403.24Q88.5 415.24 99.5 415.24Z" +
                "M314.5 415.24H411.5Q422.5 415.24 422.5 403.24V308.24Q422.5 296.24 411.5 296.24H314.5Q303.5 296.24 303.5 308.24V403.24Q303.5 415.24 314.5 415.24Z",
        )
    }

    val TabExploreFilled: ImageVector by lazy {
        fontGlyph(
            "bc_tab_explore_filled",
            "M99.5 230.24Q58.5 230.24 58.5 188.24V93.24Q58.5 51.24 99.5 51.24H197.5Q238.5 51.24 238.5 93.24V188.24Q238.5 230.24 197.5 230.24Z" +
                "M314.5 230.24Q273.5 230.24 273.5 188.24V93.24Q273.5 51.24 314.5 51.24H412.5Q453.5 51.24 453.5 93.24V188.24Q453.5 230.24 412.5 230.24Z" +
                "M99.5 445.24Q58.5 445.24 58.5 403.24V307.24Q58.5 266.24 99.5 266.24H197.5Q238.5 266.24 238.5 307.24V403.24Q238.5 445.24 197.5 445.24Z" +
                "M314.5 445.24Q273.5 445.24 273.5 403.24V307.24Q273.5 266.24 314.5 266.24H412.5Q453.5 266.24 453.5 307.24V403.24Q453.5 445.24 412.5 445.24Z",
        )
    }

    val TabRadio: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_tab_radio",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).addPath(
            pathData = addPathNodes(
                "M0,12C0,14.94 1.09,17.67 3.02,19.7C3.4,20.11 3.98,20.1 4.31,19.71C4.64,19.36 4.58,18.84 4.21,18.44C2.6,16.75 1.73,14.48 1.73,12C1.73,9.52 2.6,7.25 4.21,5.56C4.58,5.16 4.64,4.64 4.31,4.28C3.98,3.9 3.4,3.89 3.02,4.3C1.09,6.34 0,9.06 0,12Z" +
                    "M3.26,12C3.26,14.1 4,16.08 5.35,17.55C5.74,17.98 6.34,17.99 6.68,17.59C7.01,17.22 6.94,16.73 6.56,16.31C5.53,15.14 4.98,13.65 4.98,12C4.98,10.36 5.53,8.86 6.56,7.69C6.94,7.27 7.01,6.79 6.68,6.41C6.34,6.01 5.74,6.01 5.35,6.45C4,7.92 3.26,9.9 3.26,12Z" +
                    "M6.51,12C6.51,13.19 6.91,14.33 7.62,15.24C7.98,15.71 8.62,15.72 8.98,15.32C9.31,14.96 9.21,14.51 8.88,14.04C8.46,13.48 8.24,12.79 8.24,12C8.24,11.21 8.46,10.52 8.88,9.96C9.21,9.49 9.31,9.04 8.98,8.68C8.62,8.28 7.98,8.29 7.62,8.76C6.91,9.66 6.51,10.81 6.51,12Z" +
                    "M17.49,12C17.49,10.81 17.09,9.66 16.38,8.76C16.02,8.29 15.38,8.28 15.02,8.68C14.69,9.04 14.78,9.49 15.12,9.96C15.54,10.52 15.76,11.21 15.76,12C15.76,12.79 15.54,13.48 15.12,14.04C14.78,14.51 14.69,14.96 15.02,15.32C15.38,15.72 16.02,15.71 16.38,15.24C17.09,14.33 17.49,13.19 17.49,12Z" +
                    "M20.74,12C20.74,9.9 20,7.92 18.65,6.45C18.26,6.01 17.66,6.01 17.32,6.41C16.98,6.79 17.05,7.27 17.43,7.69C18.47,8.86 19.02,10.36 19.02,12C19.02,13.65 18.47,15.14 17.43,16.31C17.05,16.73 16.98,17.22 17.32,17.59C17.66,17.99 18.26,17.98 18.65,17.55C20,16.08 20.74,14.1 20.74,12Z" +
                    "M24,12C24,9.06 22.91,6.34 20.98,4.3C20.6,3.89 20.02,3.9 19.69,4.28C19.36,4.64 19.41,5.16 19.79,5.56C21.39,7.25 22.27,9.52 22.27,12C22.27,14.48 21.39,16.75 19.79,18.44C19.41,18.84 19.36,19.36 19.69,19.71C20.02,20.1 20.6,20.11 20.98,19.7C22.91,17.67 24,14.94 24,12Z" +
                    "M10.24,12.02C10.24,12.96 11.06,13.75 12.02,13.75C12.97,13.75 13.76,12.96 13.76,12C13.76,11.03 12.99,10.23 12.02,10.23C11.04,10.23 10.24,11.05 10.24,12.02Z",
            ),
            fill = stroke,
        ).build()
    }

    /**
     * Two units lower than the font sets it: the back card's top edge rises
     * just past the em box, and the viewport would clip it flat.
     */
    val TabLibrary: ImageVector by lazy {
        fontGlyph(
            "bc_tab_library",
            "M154 27.24Q156 0.24 185 0.24H322Q352 0.24 353 27.24Z" +
                "M116 87.24Q121 56.24 150 56.24H356Q385 56.24 390 87.24Z" +
                "M133 500.24Q66 500.24 66 434.24V187.24Q66 121.24 133 121.24H378Q446 121.24 446 187.24V434.24Q446 500.24 385 500.24Z",
        )
    }

    val TabLibraryOutlined: ImageVector by lazy {
        fontGlyph(
            "bc_tab_library_outlined",
            "M154 27.24Q156 0.24 185 0.24H322Q352 0.24 353 27.24Z" +
                "M116 87.24Q121 56.24 150 56.24H356Q385 56.24 390 87.24Z" +
                "M133 500.24Q66 500.24 66 434.24V187.24Q66 121.24 133 121.24H378Q446 121.24 446 187.24V434.24Q446 500.24 385 500.24Z" +
                "M133 470.24H385Q416 470.24 416 434.24V187.24Q416 151.24 378 151.24H133Q96 151.24 96 187.24V434.24Q96 470.24 133 470.24Z",
        )
    }

    val TabSearch: ImageVector by lazy {
        fontGlyph(
            "bc_tab_search",
            "M219 374.24Q151 374.24 102.5 325.74Q54 277.24 54 209.24Q54 141.24 102.5 92.74Q151 44.24 219 44.24Q287 44.24 335.5 92.74Q384 141.24 384 209.24Q384 264.24 350 309.24L451 410.24Q458 417.24 458 427.24Q458 438.24 451 445.24Q444 452.24 434 452.24Q423 452.24 416 445.24L315 343.24Q271 374.24 219 374.24Z" +
                "M128 300.24Q166 338.24 219 338.24Q272 338.24 310 300.24Q348 262.24 348 209.24Q348 156.24 310 118.24Q272 80.24 219 80.24Q166 80.24 128 118.24Q90 156.24 90 209.24Q90 262.24 128 300.24Z",
        )
    }

    /** A filled glyph outline in the 512-unit em box — see [TabExplore]. */
    private fun fontGlyph(name: String, pathData: String): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 512f, viewportHeight = 512f,
        ).addPath(pathData = addPathNodes(pathData), fill = stroke).build()

    val Search: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_search",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(
                stroke = stroke,
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Lens (full circle from two arcs)
                moveTo(4.6f, 11f)
                arcToRelative(6.4f, 6.4f, 0f, isMoreThanHalf = true, isPositiveArc = true, 12.8f, 0f)
                arcToRelative(6.4f, 6.4f, 0f, isMoreThanHalf = true, isPositiveArc = true, -12.8f, 0f)
                // Handle
                moveTo(15.9f, 15.9f)
                lineTo(20.4f, 20.4f)
            }
        }.build()
    }

    val Explore: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_explore",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(
                stroke = stroke,
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Compass dial
                moveTo(3.4f, 12f)
                arcToRelative(8.6f, 8.6f, 0f, isMoreThanHalf = true, isPositiveArc = true, 17.2f, 0f)
                arcToRelative(8.6f, 8.6f, 0f, isMoreThanHalf = true, isPositiveArc = true, -17.2f, 0f)
                // Needle
                moveTo(15.4f, 8.6f)
                lineTo(13.6f, 13.6f)
                lineTo(8.6f, 15.4f)
                lineTo(10.4f, 10.4f)
                close()
            }
        }.build()
    }

    val Shuffle: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_shuffle",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(
                stroke = stroke,
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Strand that crosses downwards, with its arrow head
                moveTo(3.4f, 7.4f); lineTo(7f, 7.4f); lineTo(16.6f, 16.6f); lineTo(20.6f, 16.6f)
                moveTo(18.1f, 14.1f); lineTo(20.6f, 16.6f); lineTo(18.1f, 19.1f)
                // Strand that crosses upwards, broken around the intersection
                moveTo(3.4f, 16.6f); lineTo(7f, 16.6f); lineTo(9.8f, 13.9f)
                moveTo(13.9f, 10.1f); lineTo(16.6f, 7.4f); lineTo(20.6f, 7.4f)
                moveTo(18.1f, 4.9f); lineTo(20.6f, 7.4f); lineTo(18.1f, 9.9f)
            }
        }.build()
    }

    val Repeat: ImageVector by lazy { repeatLoop("bc_repeat") }

    /**
     * Two straight runs joined by semicircles, with the arrow heads lying flat
     * at the ends of the straights. Putting them on the curves instead — as a
     * first pass did — makes the glyph read as a refresh/sync symbol.
     */
    private fun repeatLoop(name: String): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(
                stroke = stroke,
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(8.6f, 7.6f)
                lineTo(15.4f, 7.6f)
                arcToRelative(4.4f, 4.4f, 0f, isMoreThanHalf = false, isPositiveArc = true, 0f, 8.8f)
                lineTo(8.6f, 16.4f)
                arcToRelative(4.4f, 4.4f, 0f, isMoreThanHalf = false, isPositiveArc = true, 0f, -8.8f)
                close()
                // Direction of travel: right along the top, left along the bottom.
                moveTo(13.5f, 5.7f); lineTo(15.4f, 7.6f); lineTo(13.5f, 9.5f)
                moveTo(10.5f, 14.5f); lineTo(8.6f, 16.4f); lineTo(10.5f, 18.3f)
            }
        }.build()

    /** AutoPlay's lemniscate. */
    val Infinity: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_infinity",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(
                stroke = stroke,
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 12f)
                curveTo(10.1f, 9.1f, 8.7f, 8f, 7.1f, 8f)
                arcToRelative(4f, 4f, 0f, isMoreThanHalf = false, isPositiveArc = false, 0f, 8f)
                curveTo(8.7f, 16f, 10.1f, 14.9f, 12f, 12f)
                curveTo(13.9f, 9.1f, 15.3f, 8f, 16.9f, 8f)
                arcToRelative(4f, 4f, 0f, isMoreThanHalf = false, isPositiveArc = true, 0f, 8f)
                curveTo(15.3f, 16f, 13.9f, 14.9f, 12f, 12f)
            }
        }.build()
    }

    /** Beamed pair of notes, for instrumental stretches in the lyrics. */
    val MusicNote: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_music_note",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            // Heads are solid; stems and beam keep the family's stroke weight.
            path(fill = stroke) {
                moveTo(4.2f, 17.7f)
                arcToRelative(2.9f, 2.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 5.8f, 0f)
                arcToRelative(2.9f, 2.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, -5.8f, 0f)
                close()
                moveTo(14.2f, 15.9f)
                arcToRelative(2.9f, 2.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 5.8f, 0f)
                arcToRelative(2.9f, 2.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, -5.8f, 0f)
                close()
            }
            path(
                stroke = stroke,
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(10f, 17.7f); lineTo(10f, 6.7f)
                moveTo(20f, 15.9f); lineTo(20f, 4.9f)
                moveTo(10f, 6.7f); lineTo(20f, 4.9f)
            }
        }.build()
    }

    /** Speech bubble with two lines of words. */
    val Lyrics: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_lyrics",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(
                stroke = stroke,
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(6.2f, 4.6f)
                lineTo(17.8f, 4.6f)
                arcToRelative(2.8f, 2.8f, 0f, isMoreThanHalf = false, isPositiveArc = true, 2.8f, 2.8f)
                lineTo(20.6f, 13.6f)
                arcToRelative(2.8f, 2.8f, 0f, isMoreThanHalf = false, isPositiveArc = true, -2.8f, 2.8f)
                lineTo(10.6f, 16.4f)
                lineTo(6.8f, 19.6f)
                lineTo(6.8f, 16.4f)
                lineTo(6.2f, 16.4f)
                arcToRelative(2.8f, 2.8f, 0f, isMoreThanHalf = false, isPositiveArc = true, -2.8f, -2.8f)
                lineTo(3.4f, 7.4f)
                arcToRelative(2.8f, 2.8f, 0f, isMoreThanHalf = false, isPositiveArc = true, 2.8f, -2.8f)
                close()
                moveTo(7.6f, 9f); lineTo(16.4f, 9f)
                moveTo(7.6f, 12.1f); lineTo(13.2f, 12.1f)
            }
        }.build()
    }

    /** Plain chevron — a disclosure hint, not a directional arrow. */
    val ChevronLeft: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_chevron_left",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(
                stroke = stroke,
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(14.5f, 6.2f)
                lineTo(8.7f, 12f)
                lineTo(14.5f, 17.8f)
            }
        }.build()
    }
    val ChevronRight: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_chevron_right",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(
                stroke = stroke,
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(9.5f, 6.2f)
                lineTo(15.3f, 12f)
                lineTo(9.5f, 17.8f)
            }
        }.build()
    }

    /**
     * The player's like control, in two weights.
     *
     * Filled rather than merely tinted when set: the player draws every glyph
     * white on artwork, where a colour change alone is the one signal the
     * backdrop can swallow. A shape change survives any album cover.
     */
    val Heart: ImageVector by lazy { heart("bc_heart", filled = false) }

    val HeartFilled: ImageVector by lazy { heart("bc_heart_filled", filled = true) }

    private fun heart(name: String, filled: Boolean): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(
                stroke = stroke,
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                fill = if (filled) stroke else null,
            ) {
                // Two lobes meeting at the top notch, falling to a single point.
                moveTo(12f, 20f)
                curveTo(12f, 20f, 3.2f, 14.6f, 3.2f, 8.9f)
                arcToRelative(4.5f, 4.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, 8.8f, -1.5f)
                arcToRelative(4.5f, 4.5f, 0f, isMoreThanHalf = false, isPositiveArc = true, 8.8f, 1.5f)
                curveTo(20.8f, 14.6f, 12f, 20f, 12f, 20f)
                close()
            }
        }.build()

    /** Adding something — a new playlist, on the library shelf. */
    val Plus: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_plus",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(
                stroke = stroke,
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 5f); lineTo(12f, 19f)
                moveTo(5f, 12f); lineTo(19f, 12f)
            }
        }.build()
    }

    /**
     * A tick — the other half of [Plus]. Saving something to the library swaps
     * one for the other in place, so the two are drawn on the same 14-unit span
     * and at the same weight; a tick sized to its own bounding box would jump.
     */
    val Check: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_check",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(
                stroke = stroke,
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(5f, 12.8f); lineTo(9.6f, 17.4f); lineTo(19f, 6.9f)
            }
        }.build()
    }

    /** Arrow pointing down into a tray — offline download. */
    val Download: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_download",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(
                stroke = stroke,
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Vertical stem
                moveTo(12f, 4.5f); lineTo(12f, 15.5f)
                // Arrow head
                moveTo(7.5f, 11f); lineTo(12f, 15.5f); lineTo(16.5f, 11f)
                // Tray base
                moveTo(4.5f, 18f); lineTo(19.5f, 18f)
            }
        }.build()
    }

    /**
     * Clock face with two hands — a download asked for but not yet on disk.
     *
     * The dial is the same 8.6 radius as [Explore]'s, so the two sit at the same
     * optical weight when they appear in the same row of header buttons. The
     * hands are one polyline through the centre rather than two strokes: the
     * round join is then the pivot, which is what stops the middle reading as a
     * pair of lines that happen to cross.
     */
    val Clock: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_clock",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(
                stroke = stroke,
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Dial (full circle from two arcs)
                moveTo(3.4f, 12f)
                arcToRelative(8.6f, 8.6f, 0f, isMoreThanHalf = true, isPositiveArc = true, 17.2f, 0f)
                arcToRelative(8.6f, 8.6f, 0f, isMoreThanHalf = true, isPositiveArc = true, -17.2f, 0f)
                // Minute hand up, hour hand down to the right
                moveTo(12f, 7.4f); lineTo(12f, 12f); lineTo(15.4f, 13.8f)
            }
        }.build()
    }

    /**
     * A pushpin, not a map marker: a round head with a straight needle
     * kicked out to one side, the way it sits once it's stuck into something.
     * A teardrop reads as "location" the moment it's this small — the two
     * disjoint strokes here are what keep it read as "pinned" instead.
     */
    val Pin: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_pin",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(
                stroke = stroke,
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Round head.
                moveTo(9.6f, 8.4f)
                arcToRelative(3.4f, 3.4f, 0f, isMoreThanHalf = true, isPositiveArc = true, 6.8f, 0f)
                arcToRelative(3.4f, 3.4f, 0f, isMoreThanHalf = true, isPositiveArc = true, -6.8f, 0f)
                // Needle, kicked out from the underside of the head to a point.
                moveTo(10.8f, 10.8f)
                lineTo(5.6f, 19.6f)
            }
        }.build()
    }

    /** Speed gauge used by high-performance display settings. */
    val Performance: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_performance",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(
                stroke = stroke,
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Open gauge, leaving room for the base line.
                moveTo(4.1f, 16.8f)
                arcToRelative(8.4f, 8.4f, 0f, isMoreThanHalf = true, isPositiveArc = true, 15.8f, 0f)
                // Needle and hub.
                moveTo(12f, 15.8f)
                lineTo(16.7f, 9.3f)
                moveTo(10.9f, 16.9f)
                arcToRelative(1.1f, 1.1f, 0f, isMoreThanHalf = true, isPositiveArc = true, 2.2f, 0f)
                arcToRelative(1.1f, 1.1f, 0f, isMoreThanHalf = true, isPositiveArc = true, -2.2f, 0f)
                // Stable baseline.
                moveTo(5.4f, 19.5f)
                lineTo(18.6f, 19.5f)
            }
        }.build()
    }

    /** Four frame-time bars, used by refresh-rate selection. */
    val FrameRate: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_frame_rate",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(
                stroke = stroke,
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(5f, 15.5f); lineTo(5f, 8.5f)
                moveTo(9.7f, 18.5f); lineTo(9.7f, 5.5f)
                moveTo(14.3f, 16.5f); lineTo(14.3f, 7.5f)
                moveTo(19f, 14.5f); lineTo(19f, 9.5f)
            }
        }.build()
    }

    val Library: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_library",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(
                stroke = stroke,
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Three upright spines + one leaning — Apple Music's library glyph, thickened
                moveTo(4.6f, 4.8f); lineTo(4.6f, 19.2f)
                moveTo(9.2f, 4.8f); lineTo(9.2f, 19.2f)
                moveTo(13.8f, 4.8f); lineTo(13.8f, 19.2f)
                moveTo(17.2f, 5.6f); lineTo(20.6f, 18.9f)
            }
        }.build()
    }

    /** 2x2 grid icon (4 rounded squares) for switching layout to grid view. */
    val GridView: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_grid_view",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(
                stroke = stroke,
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Top-left
                moveTo(6.5f, 4.5f)
                lineTo(8.5f, 4.5f)
                arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 2f, 2f)
                lineTo(10.5f, 8.5f)
                arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, -2f, 2f)
                lineTo(6.5f, 10.5f)
                arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, -2f, -2f)
                lineTo(4.5f, 6.5f)
                arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 2f, -2f)
                close()

                // Top-right
                moveTo(15.5f, 4.5f)
                lineTo(17.5f, 4.5f)
                arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 2f, 2f)
                lineTo(19.5f, 8.5f)
                arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, -2f, 2f)
                lineTo(15.5f, 10.5f)
                arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, -2f, -2f)
                lineTo(13.5f, 6.5f)
                arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 2f, -2f)
                close()

                // Bottom-left
                moveTo(6.5f, 13.5f)
                lineTo(8.5f, 13.5f)
                arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 2f, 2f)
                lineTo(10.5f, 17.5f)
                arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, -2f, 2f)
                lineTo(6.5f, 19.5f)
                arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, -2f, -2f)
                lineTo(4.5f, 15.5f)
                arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 2f, -2f)
                close()

                // Bottom-right
                moveTo(15.5f, 13.5f)
                lineTo(17.5f, 13.5f)
                arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 2f, 2f)
                lineTo(19.5f, 17.5f)
                arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, -2f, 2f)
                lineTo(15.5f, 19.5f)
                arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, -2f, -2f)
                lineTo(13.5f, 15.5f)
                arcToRelative(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = true, 2f, -2f)
                close()
            }
        }.build()
    }

    /** List view icon (horizontal rows) for switching layout to list view. */
    val ListView: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_list_view",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(
                stroke = stroke,
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Three horizontal lines with bullet markers
                moveTo(4.5f, 6.5f); lineTo(5.5f, 6.5f)
                moveTo(9.5f, 6.5f); lineTo(19.5f, 6.5f)

                moveTo(4.5f, 12f); lineTo(5.5f, 12f)
                moveTo(9.5f, 12f); lineTo(19.5f, 12f)

                moveTo(4.5f, 17.5f); lineTo(5.5f, 17.5f)
                moveTo(9.5f, 17.5f); lineTo(19.5f, 17.5f)
            }
        }.build()
    }

    /**
     * Map/location pin teardrop marker with a centered circular cutout,
     * used for pinning songs/playlists to Your Space.
     */
    val LocationPin: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_location_pin",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(fill = stroke) {
                // Outer teardrop (clockwise)
                moveTo(12f, 2.5f)
                curveTo(7.86f, 2.5f, 4.5f, 5.86f, 4.5f, 10f)
                curveTo(4.5f, 15.5f, 12f, 22f, 12f, 22f)
                curveTo(12f, 22f, 19.5f, 15.5f, 19.5f, 10f)
                curveTo(19.5f, 5.86f, 16.14f, 2.5f, 12f, 2.5f)
                close()
                // Center circular hole (counter-clockwise cutout)
                moveTo(12f, 6.8f)
                arcToRelative(3.2f, 3.2f, 0f, isMoreThanHalf = true, isPositiveArc = false, 0f, 6.4f)
                arcToRelative(3.2f, 3.2f, 0f, isMoreThanHalf = true, isPositiveArc = false, 0f, -6.4f)
                close()
            }
        }.build()
    }

    /** 4-pointed sparkle star used in discovery badges / Lucky card. */
    /** Soft rounded S-curve shuffle icon with over/under strand break. */
    val PlayerShuffle: ImageVector by lazy {
        val playerStroke = 2.45f
        ImageVector.Builder(
            name = "bc_player_shuffle",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(
                stroke = stroke,
                strokeLineWidth = playerStroke,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Top-left incoming S-curve segment (stops before crossing)
                moveTo(3.2f, 7.6f)
                curveTo(6.9f, 7.6f, 8.3f, 8.8f, 9.9f, 10.25f)
                // Bottom-right outgoing S-curve segment (resumes after crossing)
                moveTo(14.1f, 13.75f)
                curveTo(15.7f, 15.2f, 17.1f, 16.4f, 19.6f, 16.4f)
                // Unbroken bottom-left -> top-right S-curve
                moveTo(3.2f, 16.4f)
                curveTo(7.8f, 16.4f, 9.8f, 14.2f, 12.0f, 12.0f)
                curveTo(14.2f, 9.8f, 16.2f, 7.6f, 19.6f, 7.6f)
                // Top-right rounded arrowhead
                moveTo(17.2f, 4.9f)
                lineTo(20.4f, 7.6f)
                lineTo(17.2f, 10.3f)
                // Bottom-right rounded arrowhead
                moveTo(17.2f, 13.7f)
                lineTo(20.4f, 16.4f)
                lineTo(17.2f, 19.1f)
            }
        }.build()
    }

    /** Bold curved loop repeat icon with soft rounded arrowheads. */
    val PlayerRepeat: ImageVector by lazy { playerRepeatGlyph("bc_player_repeat", includeOne = false) }

    /** Bold curved loop repeat-one icon with integrated center "1". */
    val PlayerRepeatOne: ImageVector by lazy { playerRepeatGlyph("bc_player_repeat_one", includeOne = true) }

    private fun playerRepeatGlyph(name: String, includeOne: Boolean): ImageVector {
        val loopStroke = 2.45f
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(
                stroke = stroke,
                strokeLineWidth = loopStroke,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Top-left curve up into top horizontal rail
                moveTo(4.1f, 12.8f)
                curveTo(3.5f, 9.4f, 5.4f, 6.8f, 9.0f, 6.8f)
                lineTo(16.4f, 6.8f)
                // Bottom-right curve down into bottom horizontal rail
                moveTo(19.9f, 11.2f)
                curveTo(20.5f, 14.6f, 18.6f, 17.2f, 15.0f, 17.2f)
                lineTo(7.6f, 17.2f)
            }
            // Filled, round-joined triangular arrowheads
            path(
                fill = stroke,
                stroke = stroke,
                strokeLineWidth = 1.1f,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                // Top-right triangle pointing right
                moveTo(15.6f, 3.85f)
                lineTo(19.8f, 6.8f)
                lineTo(15.6f, 9.75f)
                close()
                // Bottom-left triangle pointing left
                moveTo(8.4f, 14.25f)
                lineTo(4.2f, 17.2f)
                lineTo(8.4f, 20.15f)
                close()
            }
            if (includeOne) {
                path(
                    stroke = stroke,
                    strokeLineWidth = 2.0f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                ) {
                    moveTo(10.8f, 10.6f)
                    lineTo(12.25f, 9.5f)
                    lineTo(12.25f, 14.6f)
                    moveTo(10.75f, 14.6f)
                    lineTo(13.65f, 14.6f)
                }
            }
        }.build()
    }

    val Sparkle: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_sparkle",
            defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f,
        ).apply {
            path(fill = stroke) {
                moveTo(12f, 2f)
                quadTo(12f, 12f, 22f, 12f)
                quadTo(12f, 12f, 12f, 22f)
                quadTo(12f, 12f, 2f, 12f)
                quadTo(12f, 12f, 12f, 2f)
                close()
            }
        }.build()
    }

    /**
     * Filled beauty/appearance glyph: sculpted headwrap crown & serene face with
     * negative-space closed eyes, smile, and flanking 4-point sparkles.
     */
    val Appearance: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_appearance",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            // Top bun of the headwrap
            path(fill = stroke) {
                moveTo(8.3f, 5.2f)
                curveTo(8.8f, 3.0f, 10.3f, 2.0f, 12.0f, 2.0f)
                curveTo(13.7f, 2.0f, 15.2f, 3.0f, 15.7f, 5.2f)
                curveTo(14.5f, 4.7f, 13.3f, 4.5f, 12.0f, 4.5f)
                curveTo(10.7f, 4.5f, 9.5f, 4.7f, 8.3f, 5.2f)
                close()
            }
            // Sculpted headwrap + serene face with negative-space crease, eyes, and smile
            path(fill = stroke, pathFillType = PathFillType.EvenOdd) {
                // Outer silhouette: rounded wrap sweeping down around the cheeks & chin
                moveTo(12.0f, 5.3f)
                curveTo(16.5f, 5.3f, 18.8f, 8.4f, 18.6f, 12.4f)
                curveTo(18.5f, 14.3f, 17.8f, 15.7f, 17.0f, 16.7f)
                curveTo(16.2f, 19.3f, 14.3f, 21.2f, 12.0f, 21.2f)
                curveTo(9.7f, 21.2f, 7.8f, 19.3f, 7.0f, 16.7f)
                curveTo(6.2f, 15.7f, 5.5f, 14.3f, 5.4f, 12.4f)
                curveTo(5.2f, 8.4f, 7.5f, 5.3f, 12.0f, 5.3f)
                close()

                // Negative-space wrap parting fold separating turban from forehead
                moveTo(6.9f, 11.4f)
                curveTo(7.4f, 9.0f, 9.5f, 7.7f, 12.0f, 8.5f)
                curveTo(13.8f, 9.1f, 15.6f, 9.8f, 16.8f, 11.5f)
                curveTo(17.1f, 12.0f, 16.4f, 12.6f, 16.0f, 12.1f)
                curveTo(15.0f, 10.6f, 13.4f, 10.0f, 11.7f, 9.5f)
                curveTo(9.7f, 8.9f, 8.1f, 9.8f, 7.7f, 11.7f)
                curveTo(7.6f, 12.2f, 6.8f, 12.0f, 6.9f, 11.4f)
                close()

                // Negative-space left closed eye arc
                moveTo(8.5f, 13.9f)
                curveTo(9.0f, 14.7f, 10.4f, 14.7f, 10.9f, 13.9f)
                curveTo(11.1f, 13.5f, 10.5f, 13.1f, 10.2f, 13.5f)
                curveTo(9.9f, 13.9f, 9.5f, 13.9f, 9.2f, 13.5f)
                curveTo(8.9f, 13.1f, 8.3f, 13.5f, 8.5f, 13.9f)
                close()

                // Negative-space right closed eye arc
                moveTo(13.1f, 13.9f)
                curveTo(13.6f, 14.7f, 15.0f, 14.7f, 15.5f, 13.9f)
                curveTo(15.7f, 13.5f, 15.1f, 13.1f, 14.8f, 13.5f)
                curveTo(14.5f, 13.9f, 14.1f, 13.9f, 13.8f, 13.5f)
                curveTo(13.5f, 13.1f, 12.9f, 13.5f, 13.1f, 13.9f)
                close()

                // Negative-space gentle smile
                moveTo(10.6f, 17.1f)
                curveTo(11.3f, 17.9f, 12.7f, 17.9f, 13.4f, 17.1f)
                curveTo(13.7f, 16.7f, 13.1f, 16.2f, 12.8f, 16.6f)
                curveTo(12.3f, 17.1f, 11.7f, 17.1f, 11.2f, 16.6f)
                curveTo(10.9f, 16.2f, 10.3f, 16.7f, 10.6f, 17.1f)
                close()
            }
            // Lower-left 4-point sparkle
            path(fill = stroke) {
                moveTo(4.5f, 13.5f)
                quadTo(4.5f, 16.2f, 7.2f, 16.2f)
                quadTo(4.5f, 16.2f, 4.5f, 18.9f)
                quadTo(4.5f, 16.2f, 1.8f, 16.2f)
                quadTo(4.5f, 16.2f, 4.5f, 13.5f)
                close()
            }
            // Lower-right 4-point sparkle
            path(fill = stroke) {
                moveTo(19.6f, 16.1f)
                quadTo(19.6f, 18.3f, 21.8f, 18.3f)
                quadTo(19.6f, 18.3f, 19.6f, 20.5f)
                quadTo(19.6f, 18.3f, 17.4f, 18.3f)
                quadTo(19.6f, 18.3f, 19.6f, 16.1f)
                close()
            }
        }.build()
    }

    /**
     * Dual true-wireless stem earbuds (solid silhouette with acoustic cutouts)
     * used for Audio Output controls across ChordPlay.
     */
    val Earbuds: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_earbuds",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).addPath(
            pathData = addPathNodes(
                // Left upright earbud head & stem
                "M4.78,0.12Q4.31,0.09 3.98,0.14Q3.66,0.19 3.28,0.30Q2.91,0.42 2.41,0.70Q1.92,0.98 1.59,1.29Q1.27,1.59 0.98,1.99Q0.70,2.39 0.52,2.79Q0.33,3.19 0.21,3.70Q0.09,4.22 0.09,4.66Q0.09,5.11 0.21,5.62Q0.33,6.14 0.61,6.68Q0.89,7.22 1.31,7.66Q1.73,8.11 2.44,8.53L2.37,7.92Q2.30,7.31 2.09,6.54Q1.88,5.77 1.88,5.60Q1.88,5.44 1.99,5.32Q2.11,5.20 2.25,5.20Q2.39,5.20 2.53,5.37Q2.67,5.53 2.88,6.38Q3.09,7.22 3.16,7.73Q3.23,8.25 3.23,14.81L4.12,14.81Q5.02,14.81 5.16,14.93Q5.30,15.05 5.30,15.21Q5.30,15.38 5.18,15.49Q5.06,15.61 3.23,15.61L3.26,15.84Q3.28,16.08 3.40,16.34Q3.52,16.59 3.70,16.78Q3.89,16.97 4.05,17.06Q4.22,17.16 4.38,17.20Q4.55,17.25 5.11,17.25Q5.67,17.25 5.98,17.13Q6.28,17.02 6.49,16.80Q6.70,16.59 6.84,16.22Q6.98,15.84 6.98,12.40Q6.98,8.95 7.08,8.30Q7.17,7.64 7.38,6.89Q7.59,6.14 7.73,5.98Q7.88,5.81 8.04,5.84Q8.20,5.86 8.30,5.98Q8.39,6.09 8.39,6.23Q8.39,6.38 8.27,6.68Q8.16,6.98 8.02,7.59Q7.88,8.20 7.78,9.61L8.04,9.49Q8.30,9.38 8.60,9.16Q8.91,8.95 9.19,8.67Q9.47,8.39 9.68,8.09Q9.89,7.78 10.05,7.43Q10.22,7.08 10.31,6.75Q10.41,6.42 10.43,5.72Q10.45,5.02 10.38,4.69Q10.31,4.36 10.15,3.94Q9.98,3.52 9.75,3.16Q9.52,2.81 9.16,2.46Q8.81,2.11 8.06,1.57Q7.31,1.03 6.84,0.75Q6.38,0.47 5.81,0.30Q5.25,0.14 4.78,0.12Z" +
                    // Left earbud vertical vent cutout
                    "M4.88,5.04Q5.02,4.88 5.18,4.90Q5.34,4.92 5.44,5.04Q5.53,5.16 5.53,6.45Q5.53,7.73 5.39,7.88Q5.25,8.02 5.13,8.02Q5.02,8.02 4.88,7.85Q4.73,7.69 4.73,6.45Q4.73,5.20 4.88,5.04Z" +
                    // Left earbud ear-tip dome
                    "M11.06,4.08L11.16,4.52Q11.25,4.97 11.25,5.58Q11.25,6.19 11.18,6.54Q11.11,6.89 10.97,7.29Q10.83,7.69 10.66,7.99Q10.50,8.30 10.22,8.67Q9.94,9.05 9.61,9.35Q9.28,9.66 8.98,9.87Q8.67,10.08 7.78,10.45L7.83,10.78L8.16,10.85Q8.48,10.92 8.86,10.92Q9.23,10.92 9.49,10.88Q9.75,10.83 10.20,10.64Q10.64,10.45 11.06,10.10Q11.48,9.75 11.88,9.14Q12.28,8.53 12.45,7.99Q12.61,7.45 12.61,7.01Q12.61,6.56 12.49,6.12Q12.38,5.67 12.16,5.30Q11.95,4.92 11.06,4.08Z" +
                    // Right earbud outer housing
                    "M20.44,6.87Q19.97,6.75 19.36,6.75Q18.75,6.75 18.23,6.89Q17.72,7.03 17.32,7.24Q16.92,7.45 16.10,8.04Q15.28,8.62 14.48,9.42L14.95,9.47Q15.42,9.52 15.70,9.61Q15.98,9.70 16.36,9.91Q16.73,10.12 17.16,10.55Q17.58,10.97 18.12,11.81Q18.66,12.66 18.87,13.22Q19.08,13.78 19.10,14.34Q19.12,14.91 19.01,15.38Q18.89,15.84 18.56,16.50L18.77,16.48Q18.98,16.45 19.31,16.34Q19.64,16.22 20.91,15.49Q22.17,14.77 22.43,14.53Q22.69,14.30 22.97,13.92Q23.25,13.55 23.44,13.15Q23.62,12.75 23.72,12.40Q23.81,12.05 23.84,11.44Q23.86,10.83 23.77,10.38Q23.67,9.94 23.48,9.52Q23.30,9.09 23.09,8.77Q22.88,8.44 22.59,8.13Q22.31,7.83 21.91,7.55Q21.52,7.27 21.21,7.12Q20.91,6.98 20.44,6.87Z" +
                    // Right earbud housing vent cutout
                    "M21.59,9.66Q21.70,9.75 21.73,9.91Q21.75,10.08 21.66,10.20Q21.56,10.31 20.74,10.85Q19.92,11.39 19.80,11.41Q19.69,11.44 19.52,11.32Q19.36,11.20 19.36,11.04Q19.36,10.88 19.48,10.76Q19.59,10.64 20.37,10.12Q21.14,9.61 21.30,9.59Q21.47,9.56 21.59,9.66Z" +
                    // Right earbud front ear-tip dome
                    "M13.99,10.27Q13.73,10.31 13.36,10.48Q12.98,10.64 12.70,10.85Q12.42,11.06 12.16,11.37Q11.91,11.67 11.74,11.98Q11.58,12.28 11.46,12.73Q11.34,13.17 11.34,13.62Q11.34,14.06 11.44,14.44Q11.53,14.81 11.65,15.07Q11.77,15.33 12.09,15.82Q12.42,16.31 12.75,16.62Q13.08,16.92 13.31,17.06Q13.55,17.20 14.09,17.37Q14.62,17.53 15.09,17.53Q15.56,17.53 15.94,17.44Q16.31,17.34 16.83,17.04Q17.34,16.73 17.55,16.50Q17.77,16.27 17.93,15.98Q18.09,15.70 18.21,15.28Q18.33,14.86 18.33,14.51Q18.33,14.16 18.23,13.78Q18.14,13.41 17.51,12.38Q16.88,11.34 16.62,11.09Q16.36,10.83 15.98,10.62Q15.61,10.41 15.35,10.34Q15.09,10.27 14.67,10.24Q14.25,10.22 13.99,10.27Z" +
                    // Right earbud ear-tip inner arc cutout
                    "M12.94,12.73Q13.03,12.61 13.31,12.59Q13.59,12.56 13.88,12.68Q14.16,12.80 14.34,12.96Q14.53,13.12 14.88,13.66Q15.23,14.20 15.35,14.51Q15.47,14.81 15.47,15.07Q15.47,15.33 15.42,15.49Q15.38,15.66 15.23,15.87Q15.09,16.08 14.91,16.10Q14.72,16.12 14.62,16.05Q14.53,15.98 14.51,15.80Q14.48,15.61 14.58,15.42Q14.67,15.23 14.65,15.00Q14.62,14.77 14.20,14.13Q13.78,13.50 13.64,13.43Q13.50,13.36 13.34,13.36Q13.17,13.36 13.03,13.24Q12.89,13.12 12.87,12.98Q12.84,12.84 12.94,12.73Z" +
                    // Right earbud descending stem
                    "M20.72,16.55L20.06,16.85Q19.41,17.16 18.98,17.25Q18.56,17.34 18.16,17.37Q17.77,17.39 17.39,17.62Q17.02,17.86 16.99,20.18Q16.97,22.50 17.02,22.69Q17.06,22.88 17.20,23.11Q17.34,23.34 17.70,23.58Q18.05,23.81 18.84,23.81Q19.64,23.81 19.92,23.65Q20.20,23.48 20.41,23.18Q20.62,22.88 20.72,22.22L19.80,22.22Q18.89,22.22 18.80,22.15Q18.70,22.08 18.66,21.94Q18.61,21.80 18.63,21.73Q18.66,21.66 18.82,21.54Q18.98,21.42 20.72,21.42L20.72,16.55Z",
            ),
            pathFillType = PathFillType.EvenOdd,
            fill = stroke,
        ).build()
    }

    /** Studio podcast microphone inspired by ChordPlay's minimal podcast badge: bold rounded capsule inside a thick U-cradle. */
    val Podcasts: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_podcasts",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            // Bold vertical rounded capsule mic head (concentric with U-cradle below)
            addPath(
                pathData = addPathNodes(
                    "M12,2.6A3.8,3.8 0 0,1 15.8,6.4V12.6A3.8,3.8 0 0,1 8.2,12.6V6.4A3.8,3.8 0 0,1 12,2.6Z",
                ),
                fill = stroke,
            )
            // Thick U-shaped cradle arc with rounded caps (no bottom base bar)
            path(
                stroke = stroke,
                strokeLineWidth = 2.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(5.0f, 12.6f)
                arcToRelative(7.0f, 7.0f, 0f, isMoreThanHalf = false, isPositiveArc = false, 14.0f, 0f)
            }
        }.build()
    }

    /** Minimal acoustic guitar silhouette used by Play Along cards, panels, and side rails. */
    val PlayAlongGuitar: ImageVector by lazy {
        ImageVector.Builder(
            name = "bc_play_along_guitar",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            // Diagonal neck + angled headstock
            path(
                stroke = stroke,
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(13.6f, 10.4f)
                lineTo(18.6f, 5.4f)
                moveTo(17.7f, 4.1f)
                lineTo(19.9f, 6.3f)
                lineTo(20.9f, 5.3f)
                lineTo(18.7f, 3.1f)
                close()
            }
            // Sculpted acoustic guitar body (figure-8 contour rotated 45 deg)
            path(
                stroke = stroke,
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12.2f, 9.2f)
                curveTo(10.6f, 8.2f, 8.5f, 8.6f, 7.5f, 10.1f)
                curveTo(6.9f, 11.0f, 6.8f, 11.7f, 5.8f, 12.4f)
                curveTo(3.8f, 13.7f, 3.4f, 16.5f, 5.1f, 18.4f)
                curveTo(6.8f, 20.3f, 9.8f, 20.4f, 11.6f, 18.6f)
                curveTo(12.5f, 17.7f, 12.9f, 16.9f, 13.9f, 16.4f)
                curveTo(15.4f, 15.5f, 15.8f, 13.3f, 14.8f, 11.8f)
                close()
            }
            // Sound hole dot
            path(fill = stroke) {
                circle(9.5f, 14.5f, 1.35f)
            }
        }.build()
    }

    private fun ImageVector.Builder.queueRowsWithBadge() {
        path(
            stroke = stroke,
            strokeLineWidth = 1.75f,
            strokeLineCap = StrokeCap.Round,
        ) {
            moveTo(6.8f, 10f)
            horizontalLineTo(13.8f)
            moveTo(6.8f, 14f)
            horizontalLineTo(17.2f)
            moveTo(6.8f, 18f)
            horizontalLineTo(17.2f)
        }
        path(fill = stroke) {
            for (y in listOf(10f, 14f, 18f)) {
                circle(3.2f, y, 1.15f)
            }
        }
    }

    private fun PathBuilder.circle(cx: Float, cy: Float, radius: Float) {
        moveTo(cx - radius, cy)
        arcToRelative(radius, radius, 0f, isMoreThanHalf = true, isPositiveArc = true, radius * 2f, 0f)
        arcToRelative(radius, radius, 0f, isMoreThanHalf = true, isPositiveArc = true, -radius * 2f, 0f)
        close()
    }
}
