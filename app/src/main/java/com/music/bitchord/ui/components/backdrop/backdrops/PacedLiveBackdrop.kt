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
package com.music.bitchord.ui.components.backdrop.backdrops

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.EffectivePerformancePolicy
import com.music.bitchord.ui.components.backdrop.Backdrop
import com.music.bitchord.ui.components.backdrop.internal.recordLayer
import kotlinx.coroutines.delay

/** Balanced-tier live blur cap (~24 fps): smooth behind heavy menu blur while light on battery. */
internal const val BALANCED_LIVE_MENU_BACKDROP_INTERVAL_MS = 42L

/** High-tier live blur cap (~60 fps): crisp motion without redundant 120 Hz blur passes. */
internal const val HIGH_LIVE_MENU_BACKDROP_INTERVAL_MS = 16L

/**
 * Resolves the live Canvas menu backdrop interval in milliseconds for [policy],
 * or `null` when dynamic/live Canvas backdrop updates must stay frozen (static).
 */
internal fun resolveLiveMenuBackdropIntervalMs(
    overlayOpen: Boolean,
    reduceDynamicBlur: Boolean,
    liveCanvasVisible: Boolean,
    isPlaying: Boolean,
    policy: EffectivePerformancePolicy,
): Long? {
    if (!overlayOpen || reduceDynamicBlur || !liveCanvasVisible || !isPlaying) return null
    if (policy.disableInfiniteLoops || policy.reduceAnimation || policy.idleAnimationFrameMs == Long.MAX_VALUE) {
        return null
    }
    return if (policy.idleAnimationFrameMs == 0L) {
        HIGH_LIVE_MENU_BACKDROP_INTERVAL_MS
    } else {
        maxOf(policy.idleAnimationFrameMs, BALANCED_LIVE_MENU_BACKDROP_INTERVAL_MS)
    }
}

/** Pair returned by [rememberPacedPlayerBackdropBinding] for overlays and their source host. */
internal data class PacedPlayerBackdropBinding(
    val backdrop: Backdrop,
    val sourceModifier: Modifier,
)

/**
 * Shared performance-paced static/live backdrop binding for player overlays.
 * Uses a zero-overhead no-op modifier when [captureEnabled] is false, a single
 * one-shot [SnapshotBackdrop] when paused/static/Saver, or a [pacedLiveLayerBackdrop]
 * tick capped to [BALANCED_LIVE_MENU_BACKDROP_INTERVAL_MS] / [HIGH_LIVE_MENU_BACKDROP_INTERVAL_MS]
 * when live Canvas/Video is playing underneath.
 */
@Composable
internal fun rememberPacedPlayerBackdropBinding(
    overlayOpen: Boolean,
    reduceDynamicBlur: Boolean,
    liveCanvasVisible: Boolean,
    isPlaying: Boolean,
    trackKey: Any?,
    releaseDelayMs: Long,
    captureEnabled: Boolean = !reduceDynamicBlur,
): PacedPlayerBackdropBinding {
    val performancePolicy by AppSettings.performancePolicy.collectAsStateWithLifecycle()
    val snapshotBackdrop = rememberSnapshotBackdrop()
    val liveBackdrop = rememberLayerBackdrop()

    val effectiveOverlayOpen = overlayOpen && captureEnabled
    val liveIntervalMs = resolveLiveMenuBackdropIntervalMs(
        overlayOpen = effectiveOverlayOpen,
        reduceDynamicBlur = reduceDynamicBlur || !captureEnabled,
        liveCanvasVisible = liveCanvasVisible,
        isPlaying = isPlaying,
        policy = performancePolicy,
    )
    val useLiveCanvasBackdrop = effectiveOverlayOpen && liveIntervalMs != null
    val overlayNeedsStill = effectiveOverlayOpen && !useLiveCanvasBackdrop

    LaunchedEffect(overlayNeedsStill, effectiveOverlayOpen, trackKey) {
        if (overlayNeedsStill) {
            snapshotBackdrop.capture()
        } else if (!effectiveOverlayOpen) {
            delay(releaseDelayMs)
            snapshotBackdrop.release()
        }
    }

    val sourceModifier = if (!captureEnabled) {
        Modifier
    } else {
        Modifier
            .snapshotBackdropSource(snapshotBackdrop)
            .pacedLiveLayerBackdrop(
                backdrop = liveBackdrop,
                enabled = useLiveCanvasBackdrop,
                captureLive = useLiveCanvasBackdrop,
                tickIntervalMs = liveIntervalMs ?: 0L,
            )
    }

    return PacedPlayerBackdropBinding(
        backdrop = if (useLiveCanvasBackdrop) liveBackdrop else snapshotBackdrop,
        sourceModifier = sourceModifier,
    )
}

/**
 * Draws its child straight to screen at native frame rate while recording into [backdrop]
 * on a paced tick ([tickIntervalMs]) only when [captureLive] is active and an overlay is open.
 *
 * When [captureLive] is `false`, this adds zero offscreen `recordLayer` passes so normal playback
 * and static-artwork menus stay free of continuous backdrop capture overhead.
 */
@Composable
internal fun Modifier.pacedLiveLayerBackdrop(
    backdrop: LayerBackdrop,
    enabled: Boolean,
    captureLive: Boolean,
    tickIntervalMs: Long,
): Modifier {
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(backdrop, lifecycleOwner, enabled, captureLive, tickIntervalMs) {
        if (!enabled) return@LaunchedEffect
        // Seed initial recording right away so any open overlay gets a live frame immediately.
        backdrop.notifyLiveFrame()
        if (!captureLive || tickIntervalMs <= 0L) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(tickIntervalMs)
                backdrop.notifyLiveFrame()
            }
        }
    }
    return this then PacedLiveBackdropElement(
        backdrop = backdrop,
        enabled = enabled,
    )
}

private class PacedLiveBackdropElement(
    val backdrop: LayerBackdrop,
    val enabled: Boolean,
) : ModifierNodeElement<PacedLiveBackdropNode>() {
    override fun create(): PacedLiveBackdropNode = PacedLiveBackdropNode(backdrop, enabled)

    override fun update(node: PacedLiveBackdropNode) {
        val backdropChanged = node.backdrop !== backdrop
        val enabledChanged = node.enabled != enabled
        if (backdropChanged) {
            node.backdrop.layerCoordinates = null
            node.backdrop = backdrop
            node.resetRecordedTick()
        }
        node.enabled = enabled
        if (backdropChanged || (enabled && enabledChanged)) {
            node.resetRecordedTick()
            node.invalidateDraw()
        }
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "pacedLiveLayerBackdrop"
        properties["backdrop"] = backdrop
        properties["enabled"] = enabled
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PacedLiveBackdropElement) return false
        return backdrop == other.backdrop && enabled == other.enabled
    }

    override fun hashCode(): Int {
        var result = backdrop.hashCode()
        result = 31 * result + enabled.hashCode()
        return result
    }
}

private class PacedLiveBackdropNode(
    var backdrop: LayerBackdrop,
    var enabled: Boolean,
) : DrawModifierNode, GlobalPositionAwareModifierNode, Modifier.Node() {

    private var lastRecordedTick: Int = -1

    fun resetRecordedTick() {
        lastRecordedTick = -1
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (!enabled || size.width < 1f || size.height < 1f) return

        // Subscribe to paced live-frame ticks in the draw phase (zero recomposition).
        val tick = backdrop.liveFrameTick
        if (lastRecordedTick != tick) {
            recordLayer(this@PacedLiveBackdropNode, backdrop.graphicsLayer) {
                this@draw.drawContent()
            }
            backdrop.contentRecorded()
            lastRecordedTick = tick
        }
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        if (coordinates.isAttached) {
            if (backdrop.layerCoordinates !== coordinates) backdrop.geometryChanged()
            backdrop.layerCoordinates = coordinates
        }
    }

    override fun onDetach() {
        backdrop.layerCoordinates = null
        lastRecordedTick = -1
    }
}
