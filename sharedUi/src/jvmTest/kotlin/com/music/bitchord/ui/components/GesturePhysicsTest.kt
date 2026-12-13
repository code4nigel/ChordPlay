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
package com.music.bitchord.ui.components

import androidx.compose.runtime.snapshots.Snapshot
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GesturePhysicsTest {

    @Test
    fun menuTransformDeadZoneKeepsNeutralShiftAndTilt() {
        val result = computeElasticMenuTransform(
            rawDx = 1.2f,
            rawDy = -1.4f,
            widthPx = 256f,
            heightPx = 520f,
            deadZonePx = 1.5f,
            maxShiftPx = 36f,
            refSpanMinPx = 360f,
        )
        assertEquals(0f, result.shiftX, 1e-4f)
        assertEquals(0f, result.shiftY, 1e-4f)
        assertEquals(0f, result.tiltX, 1e-4f)
        assertEquals(0f, result.tiltY, 1e-4f)
    }

    @Test
    fun menuTransformScalesSymmetricallyBetweenHorizontalAndVerticalDrags() {
        val horiz = computeElasticMenuTransform(
            rawDx = 120f,
            rawDy = 0f,
            widthPx = 256f,
            heightPx = 520f,
            deadZonePx = 3f,
            maxShiftPx = 36f,
            refSpanMinPx = 360f,
        )
        val vert = computeElasticMenuTransform(
            rawDx = 0f,
            rawDy = 120f,
            widthPx = 256f,
            heightPx = 520f,
            deadZonePx = 3f,
            maxShiftPx = 36f,
            refSpanMinPx = 360f,
        )
        assertEquals(horiz.shiftX, vert.shiftY, 1e-4f)
        assertEquals(horiz.scaleX, vert.scaleY, 1e-4f)
        assertEquals(horiz.scaleY, vert.scaleX, 1e-4f)
        assertTrue(horiz.shiftX > 0f && horiz.scaleX > 1f && horiz.scaleY < 1f)
    }

    @Test
    fun menuTransformStaysWithinBoundedLimitsOnExtremeDrags() {
        val extreme = computeElasticMenuTransform(
            rawDx = -5000f,
            rawDy = 5000f,
            widthPx = 256f,
            heightPx = 520f,
            deadZonePx = 3f,
            maxShiftPx = 36f,
            refSpanMinPx = 360f,
        )
        assertTrue(abs(extreme.shiftX) <= 36f + 1e-4f)
        assertTrue(abs(extreme.shiftY) <= 36f + 1e-4f)
        assertTrue(extreme.scaleX in 0.9f..1.086f)
        assertTrue(extreme.scaleY in 0.9f..1.086f)
    }

    @Test
    fun swipeLockAcceptsSlightDiagonalInBothDirectionsAndRejectsSteepVertical() {
        val slop = 10f
        assertTrue(shouldLockHorizontalSwipe(totalX = 12f, totalY = 10f, horizontalSlop = slop))
        assertTrue(shouldLockHorizontalSwipe(totalX = -12f, totalY = -10f, horizontalSlop = slop))
        assertFalse(shouldLockHorizontalSwipe(totalX = 4f, totalY = 20f, horizontalSlop = slop))
        assertFalse(shouldLockHorizontalSwipe(totalX = 8f, totalY = 0f, horizontalSlop = slop))
    }

    @Test
    fun elasticSwipeOffsetIsLinearUntilThresholdAndSymmetricBoundedBeyond() {
        val threshold = 100f
        val maxTravel = 160f

        assertEquals(60f, computeElasticSwipeOffset(60f, threshold, maxTravel), 1e-4f)
        assertEquals(-60f, computeElasticSwipeOffset(-60f, threshold, maxTravel), 1e-4f)

        val overRight = computeElasticSwipeOffset(400f, threshold, maxTravel)
        val overLeft = computeElasticSwipeOffset(-400f, threshold, maxTravel)
        assertEquals(overRight, -overLeft, 1e-4f)
        assertTrue(overRight > threshold && overRight < maxTravel)
    }

    @Test
    fun swipeRubberSourceMetricsTriggerSnapshotReadObservers() {
        val observed = mutableSetOf<Any>()
        val snapshot = Snapshot.takeSnapshot { value -> observed.add(value) }
        try {
            snapshot.enter {
                // Reading sourceTop and sourceHeight in graphicsLayer must subscribe to state reads.
                val top = SwipeRubber.sourceTop
                val height = SwipeRubber.sourceHeight
                assertTrue(top >= 0f || top < 0f)
                assertTrue(height >= 0f || height < 0f)
            }
        } finally {
            snapshot.dispose()
        }
        assertEquals(2, observed.size)
    }
}
