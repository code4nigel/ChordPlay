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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

class SpeedDialWidgetSizingTest {

    @Test
    fun snapshotCapacityIsSixteen() {
        assertEquals(16, SpeedDialWidgetSnapshot.MAX_ITEMS)
    }

    @Test
    fun selectLayoutTierMatchesHomeScreenRatios() {
        assertEquals(
            SpeedDialLayoutTier.COMPACT_2X2,
            SpeedDialWidget.selectLayoutTier(widthDp = 110, heightDp = 110),
        )
        assertEquals(
            SpeedDialLayoutTier.COMPACT_2X2,
            SpeedDialWidget.selectLayoutTier(widthDp = 180, heightDp = 220),
        )
        assertEquals(
            SpeedDialLayoutTier.WIDE_4X1,
            SpeedDialWidget.selectLayoutTier(widthDp = 250, heightDp = 110),
        )
        assertEquals(
            SpeedDialLayoutTier.WIDE_4X2,
            SpeedDialWidget.selectLayoutTier(widthDp = 250, heightDp = 180),
        )
        assertEquals(
            SpeedDialLayoutTier.LARGE_3X4,
            SpeedDialWidget.selectLayoutTier(widthDp = 280, heightDp = 280),
        )
        assertEquals(
            SpeedDialLayoutTier.XLARGE_4X4,
            SpeedDialWidget.selectLayoutTier(widthDp = 320, heightDp = 380),
        )
        assertEquals(
            SpeedDialLayoutTier.XLARGE_4X4,
            SpeedDialWidget.selectLayoutTier(widthDp = 380, heightDp = 479),
        )
        assertEquals(
            SpeedDialLayoutTier.FULL_PAGE_4X4,
            SpeedDialWidget.selectLayoutTier(widthDp = 380, heightDp = 480),
        )
        assertEquals(
            SpeedDialLayoutTier.FULL_PAGE_4X4,
            SpeedDialWidget.selectLayoutTier(widthDp = 380, heightDp = 640),
        )
    }

    @Test
    fun computeTilePxKeepsPayloadUnderBinderLimitAcrossAllTiers() {
        val glowBytes = 160 * 64 * 4
        val binderCeiling = 460_000
        val densities = listOf(1.5f, 2.0f, 3.0f, 4.0f)

        for (tier in SpeedDialLayoutTier.entries) {
            for (density in densities) {
                val widthDp = if (tier == SpeedDialLayoutTier.COMPACT_2X2) 180 else 360
                val coverSizePx = (tier.coverDp * density).roundToInt().coerceIn(56, 112)
                val tilePx = SpeedDialWidget.computeTilePx(widthDp, density, tier, coverSizePx)
                val totalBytes = (tier.tileCount * tilePx * tilePx * 4) +
                    SpeedDialWidget.heroCoverBytes(tier, coverSizePx) +
                    glowBytes

                assertTrue(
                    "Tier $tier at density $density exceeded payload budget: $totalBytes bytes (tilePx=$tilePx)",
                    totalBytes < binderCeiling,
                )
            }
        }
    }

    @Test
    fun mediaWidgetSnapshotProgressPermilleHandlesBoundsAndUnknownDuration() {
        val unknown = MediaWidgetSnapshot.EMPTY.copy(
            mediaId = "id",
            positionMs = 45_000L,
            durationMs = 0L,
        )
        assertEquals(0, unknown.progressPermille)

        val negative = unknown.copy(positionMs = -5_000L, durationMs = 100_000L)
        assertEquals(0, negative.progressPermille)

        val half = unknown.copy(positionMs = 50_000L, durationMs = 100_000L)
        assertEquals(500, half.progressPermille)

        val over = unknown.copy(positionMs = 150_000L, durationMs = 100_000L)
        assertEquals(1000, over.progressPermille)
    }

    @Test
    fun tileCornerRadiusStaysProportionalAcrossAllTiersAndDensities() {
        val densities = listOf(1.5f, 2.0f, 3.0f, 4.0f)

        for (tier in SpeedDialLayoutTier.entries) {
            for (density in densities) {
                val widthDp = if (tier == SpeedDialLayoutTier.COMPACT_2X2) 180 else 360
                val coverSizePx = (tier.coverDp * density).roundToInt().coerceIn(56, 112)
                val tilePx = SpeedDialWidget.computeTilePx(widthDp, density, tier, coverSizePx)
                val cornerRadiusPx = SpeedDialWidget.computeTileCornerRadiusPx(tilePx)

                assertTrue(
                    "Tier $tier at density $density rounded non-artist tile too far: radius=$cornerRadiusPx tilePx=$tilePx",
                    cornerRadiusPx < tilePx / 2f && cornerRadiusPx <= tilePx * 0.25f,
                )

                assertEquals(
                    tilePx / 2f,
                    SpeedDialWidgetArt.effectiveCornerRadius(SpeedDialTileKind.ARTIST, tilePx, cornerRadiusPx),
                    0.001f,
                )
                for (kind in listOf(
                    SpeedDialTileKind.SONG,
                    SpeedDialTileKind.ALBUM,
                    SpeedDialTileKind.PLAYLIST,
                )) {
                    assertEquals(
                        cornerRadiusPx,
                        SpeedDialWidgetArt.effectiveCornerRadius(kind, tilePx, cornerRadiusPx),
                        0.001f,
                    )
                }
            }
        }
    }
}
