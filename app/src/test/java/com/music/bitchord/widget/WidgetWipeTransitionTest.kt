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

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetWipeTransitionTest {

    private fun alpha(argb: Int): Int = (argb ushr 24) and 0xFF
    private fun red(argb: Int): Int = (argb ushr 16) and 0xFF
    private fun green(argb: Int): Int = (argb ushr 8) and 0xFF
    private fun blue(argb: Int): Int = argb and 0xFF
    private fun argb(a: Int, r: Int, g: Int, b: Int): Int =
        (a shl 24) or (r shl 16) or (g shl 8) or b

    @Test
    fun clampBlurTintColorClampsAlphaAndPreservesRgb() {
        val cases = listOf(
            argb(0, 12, 34, 56) to WidgetWipeTransition.MIN_BLUR_ALPHA,
            argb(1, 12, 34, 56) to 1,
            argb(128, 200, 100, 50) to 128,
            argb(254, 255, 0, 127) to 254,
            argb(255, 20, 40, 60) to WidgetWipeTransition.MAX_BLUR_ALPHA,
        )

        for ((input, expectedAlpha) in cases) {
            val clamped = WidgetWipeTransition.clampBlurTintColor(input)
            assertEquals(expectedAlpha, alpha(clamped))
            assertEquals(red(input), red(clamped))
            assertEquals(green(input), green(clamped))
            assertEquals(blue(input), blue(clamped))
        }
    }

    @Test
    fun launchRenderCancelsSupersededJobForSameWidgetOnly() = runBlocking {
        val coordinator = WidgetRenderCoordinator()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val firstStarted = CompletableDeferred<Unit>()
            val otherStarted = CompletableDeferred<Unit>()
            val secondStarted = CompletableDeferred<Unit>()

            val firstJob = coordinator.launchRender(scope, widgetId = 1) {
                firstStarted.complete(Unit)
                awaitCancellation()
            }
            val otherJob = coordinator.launchRender(scope, widgetId = 2) {
                otherStarted.complete(Unit)
                awaitCancellation()
            }
            firstStarted.await()
            otherStarted.await()

            val secondJob = coordinator.launchRender(scope, widgetId = 1) {
                secondStarted.complete(Unit)
                awaitCancellation()
            }
            secondStarted.await()
            firstJob.join()

            assertTrue(firstJob.isCancelled)
            assertTrue(secondJob.isActive)
            assertTrue(otherJob.isActive)
            assertTrue(coordinator.isActive(1))
            assertTrue(coordinator.isActive(2))
        } finally {
            coordinator.cancelAll()
            scope.cancel()
        }
    }

    @Test
    fun cancelAndCancelAllTerminateActiveRenders() = runBlocking {
        val coordinator = WidgetRenderCoordinator()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val started1 = CompletableDeferred<Unit>()
            val started2 = CompletableDeferred<Unit>()
            val started3 = CompletableDeferred<Unit>()

            val job1 = coordinator.launchRender(scope, widgetId = 10) {
                started1.complete(Unit)
                awaitCancellation()
            }
            val job2 = coordinator.launchRender(scope, widgetId = 20) {
                started2.complete(Unit)
                awaitCancellation()
            }
            val job3 = coordinator.launchRender(scope, widgetId = 30) {
                started3.complete(Unit)
                awaitCancellation()
            }
            started1.await()
            started2.await()
            started3.await()

            coordinator.cancel(10)
            job1.join()

            assertTrue(job1.isCancelled)
            assertFalse(coordinator.isActive(10))
            assertTrue(job2.isActive)
            assertTrue(job3.isActive)

            coordinator.cancelAll()
            job2.join()
            job3.join()

            assertTrue(job2.isCancelled)
            assertTrue(job3.isCancelled)
            assertFalse(coordinator.isActive(20))
            assertFalse(coordinator.isActive(30))
        } finally {
            coordinator.cancelAll()
            scope.cancel()
        }
    }
}
