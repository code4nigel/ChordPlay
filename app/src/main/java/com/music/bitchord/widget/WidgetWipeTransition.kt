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

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

internal object WidgetWipeTransition {
    const val MIN_BLUR_ALPHA = 1
    const val MAX_BLUR_ALPHA = 254

    /**
     * Clamps an ARGB tint color's alpha strictly within `1..254` using pure
     * integer bit-shift math so JVM unit tests can exercise it without
     * Robolectric. This keeps Samsung One UI native wallpaper blur active.
     */
    internal fun clampBlurTintColor(argb: Int): Int {
        val alpha = ((argb ushr 24) and 0xFF).coerceIn(MIN_BLUR_ALPHA, MAX_BLUR_ALPHA)
        return (alpha shl 24) or (argb and 0x00FFFFFF)
    }
}

/**
 * Tracks the single active render coroutine per widget instance so rapid skips
 * and widget deletions cancel any superseded in-flight render cleanly.
 */
internal class WidgetRenderCoordinator {
    private val activeRenders = ConcurrentHashMap<Int, Job>()

    fun cancel(widgetId: Int) {
        activeRenders.remove(widgetId)?.cancel()
    }

    fun cancelAll() {
        val snapshot = activeRenders.values.toList()
        activeRenders.clear()
        for (job in snapshot) {
            job.cancel()
        }
    }

    fun isActive(widgetId: Int): Boolean = activeRenders[widgetId]?.isActive == true

    fun launchRender(
        scope: CoroutineScope,
        widgetId: Int,
        block: suspend CoroutineScope.() -> Unit,
    ): Job {
        cancel(widgetId)
        val job = scope.launch(block = block)
        activeRenders[widgetId] = job
        job.invokeOnCompletion {
            activeRenders.remove(widgetId, job)
        }
        return job
    }
}
