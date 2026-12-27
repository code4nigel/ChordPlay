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
package com.music.bitchord.ui.launch

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Build
import android.view.SurfaceControl
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.ChordPlayPalette
import com.music.bitchord.data.settings.ThemeMode
import com.music.bitchord.ui.theme.SeasonalTheme
import com.music.bitchord.ui.theme.SeasonalThemeState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Shared one-shot state signaling when the launch reveal (radial iris or crossfade)
 * settles so [com.music.bitchord.ui.components.HomeMorphingBrandLockup] can trigger its gleam sweep.
 */
object LaunchRevealState {
    private val _irisSettled = MutableStateFlow(false)
    val irisSettled: StateFlow<Boolean> = _irisSettled.asStateFlow()

    private val _splashExitStarted = MutableStateFlow(false)
    val splashExitStarted: StateFlow<Boolean> = _splashExitStarted.asStateFlow()

    fun markSplashExitStarted() {
        _splashExitStarted.value = true
        com.music.bitchord.data.diagnostics.CrashDiagnostics.recordBreadcrumb(
            "ui.lifecycle",
            'I',
            "launch_splash_exit_started",
        )
    }

    fun markIrisSettled() {
        _irisSettled.value = true
        com.music.bitchord.data.diagnostics.CrashDiagnostics.recordBreadcrumb(
            "ui.lifecycle",
            'I',
            "launch_iris_settled",
        )
    }

    fun settleIfUnsettled(): Boolean {
        if (_irisSettled.value) return false
        _irisSettled.value = true
        com.music.bitchord.data.diagnostics.CrashDiagnostics.recordBreadcrumb(
            "ui.lifecycle",
            'I',
            "launch_iris_settled",
        )
        return true
    }

    fun reset() {
        _irisSettled.value = false
        _splashExitStarted.value = false
    }
}

/** Pure timing and geometry constants/helpers for [ChordPlayLaunchIris]. */
object ChordPlayLaunchTimings {
    const val STAGE_1_PULSE_MS = 320L
    const val STAGE_2_IRIS_MS = 640L
    const val REDUCED_FADE_MS = 180L
    const val FIRST_DRAW_WAIT_MS = 400L
    const val SPLASH_EXIT_CALLBACK_TIMEOUT_MS = 600L
    const val LAUNCH_REVEAL_FAILSAFE_MS = 1800L
    const val WAVEFRONT_COUNT = 3

    fun computeStage1PulseScale(t: Float): Float {
        val p = t.coerceIn(0f, 1f)
        if (p < 0.28f) {
            val u = p / 0.28f
            return 1f - 0.035f * sin(PI * 0.5f * u).toFloat()
        }
        val u = (p - 0.28f) / 0.72f
        val eased = 1f - (1f - u) * (1f - u) * (1f - u)
        val base = 0.965f + (1.04f - 0.965f) * eased
        val overshoot = 0.018f * sin(PI * u).toFloat() * (1f - 0.35f * u)
        return base + overshoot
    }

    fun computeWavefrontProgress(
        ringIndex: Int,
        stage1Progress: Float,
        stage2Progress: Float = 0f,
    ): Float {
        val timeline = stage1Progress.coerceIn(0f, 1f) + stage2Progress.coerceIn(0f, 1f) * 0.65f
        val stagger = ringIndex.coerceIn(0, WAVEFRONT_COUNT - 1) * 0.16f
        return ((timeline - stagger) / 1.15f).coerceIn(0f, 1f)
    }

    fun computeIrisRadii(
        progress: Float,
        cx: Float,
        cy: Float,
        width: Float,
        height: Float,
        featherPx: Float,
    ): Pair<Float, Float> {
        val p = progress.coerceIn(0f, 1f)
        val far = hypot(maxOf(cx, width - cx), maxOf(cy, height - cy))
        val outer = p * (far + featherPx)
        val inner = (outer - featherPx).coerceAtLeast(0f)
        return inner to outer
    }
}

/** Resolves primary and secondary aurora halo colors from the current ChordPlay theme setting. */
fun resolveLaunchAuroraColors(context: Context): Pair<Int, Int> {
    val activeCustomId = AppSettings.activeCustomPaletteId.value
    val activeCustom = activeCustomId?.let { id ->
        AppSettings.customPalettes.value.firstOrNull { it.id == id }
    }
    if (activeCustom != null) {
        return activeCustom.primaryHex.toInt() to activeCustom.secondaryHex.toInt()
    }
    val dark = when (AppSettings.themeMode.value) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM ->
            (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
    }
    return when (AppSettings.colorPalette.value) {
        ChordPlayPalette.ELECTRIC_VIOLET -> 0xFF7C4DFF.toInt() to 0xFF00D2D3.toInt()
        ChordPlayPalette.SUNSET_AMBER -> 0xFFFF9F43.toInt() to 0xFFFF6B6B.toInt()
        ChordPlayPalette.EMERALD_NOIR -> 0xFF00E676.toInt() to 0xFF00B0FF.toInt()
        ChordPlayPalette.MONOCHROME -> {
            if (dark) 0xFFE6E6EA.toInt() to 0xFF9EA0AA.toInt()
            else 0xFF2B2C32.toInt() to 0xFF6B6D78.toInt()
        }
        ChordPlayPalette.CHORDPLAY_CRIMSON,
        ChordPlayPalette.DYNAMIC_ARTWORK,
        ChordPlayPalette.DYNAMIC_MONET,
        -> 0xFFFD3F69.toInt() to 0xFFFF7597.toInt()
    }
}

/**
 * Android 12+ native two-stage launch reveal overlaid cleanly over the Activity decor view:
 * - Atomic handoff matches the system splash icon's exact bounds and circular mask, and hides
 *   the system splash `SurfaceControl` via `applyTransactionOnDraw` on our first draw.
 * - Stage 1 (~320 ms): icon-only Sonic Resonance anticipation-to-elastic-swell beat framed by
 *   3 staggered acoustic wavefront rings and a caustic radial bloom.
 * - Stage 2 (~640 ms): expands a feathered `DST_IN` radial iris with a subtle luminous rim from
 *   center to reveal Home while scaling the icon gently (1.04 → 1.14) and dissolving it in place.
 */
class ChordPlayLaunchIris(
    context: Context,
    private val primaryAccent: Int,
    private val secondaryAccent: Int,
) : View(context) {

    private val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }
    private val haloGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val haloRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val irisRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }

    private val isWinterTheme = SeasonalThemeState.current.value == SeasonalTheme.WINTER
    private val activeIconDrawable: Drawable? = runCatching {
        context.getDrawable(
            com.music.bitchord.data.settings.AppSettings.appIcon.value.inAppDrawableRes(isWinterTheme),
        )
    }.getOrNull() ?: runCatching {
        context.getDrawable(R.drawable.ic_launcher_foreground)
    }.getOrNull()

    private val iconBox = Rect()
    private val iconRectF = RectF()
    private val iconClipPath = Path()

    private var stage = STAGE_HANDOFF
    private var pulseProgress = 0f
    private var irisProgress = 0f
    private var drawsLogo = true
    private var onFirstDraw: (() -> Unit)? = null

    init {
        isClickable = false
        isFocusable = false
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        if (iconBox.isEmpty) {
            centreBoxesOn(width / 2, height / 2)
        }

        val cx = iconBox.exactCenterX()
        val cy = iconBox.exactCenterY()
        val density = resources.displayMetrics.density
        val layer = canvas.saveLayer(0f, 0f, w, h, null)

        // Obsidian splash field that opens via the radial iris in Stage 2
        canvas.drawColor(SPLASH_BLACK)

        if (drawsLogo) {
            drawSonicResonance(canvas, cx, cy, density)
            drawStageLogos(canvas, cx, cy)
        }

        var rimInner = 0f
        var rimOuter = 0f
        val showIris = stage == STAGE_IRIS && irisProgress > 0f
        if (showIris) {
            val featherPx = FEATHER_DP * density
            val (inner, outer) = ChordPlayLaunchTimings.computeIrisRadii(
                progress = irisProgress,
                cx = cx,
                cy = cy,
                width = w,
                height = h,
                featherPx = featherPx,
            )
            rimInner = inner
            rimOuter = outer
            if (outer > 0f) {
                val innerStop = (inner / outer).coerceIn(0f, 0.999f)
                maskPaint.shader = RadialGradient(
                    cx,
                    cy,
                    outer,
                    intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.BLACK),
                    floatArrayOf(0f, innerStop, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(0f, 0f, w, h, maskPaint)
            }
        }

        canvas.restoreToCount(layer)

        if (showIris && irisProgress < 0.98f) {
            val rimRadius = (rimInner + rimOuter) * 0.5f
            if (rimRadius > 0f) {
                irisRimPaint.strokeWidth = (2.4f + 1.6f * (1f - irisProgress)) * density
                irisRimPaint.color = withAlpha(primaryAccent, sin(PI * irisProgress).toFloat() * 0.30f)
                canvas.drawCircle(cx, cy, rimRadius, irisRimPaint)
            }
        }

        firstDrawn()
    }

    private fun drawSonicResonance(canvas: Canvas, cx: Float, cy: Float, density: Float) {
        val p = pulseProgress.coerceIn(0f, 1f)
        val i = irisProgress.coerceIn(0f, 1f)
        val bloomIn = if (stage == STAGE_HANDOFF) 0f else (p / 0.45f).coerceIn(0f, 1f)
        val fadeOut = if (stage == STAGE_IRIS) (1f - (i / 0.70f)).coerceIn(0f, 1f) else 1f
        val haloAlpha = bloomIn * fadeOut
        if (haloAlpha <= 0.005f) return

        // Richer 4-stop caustic radial bloom behind the icon
        val glowRadius = (iconBox.width() * 0.62f) + (28f * p + 56f * i) * density
        haloGlowPaint.shader = RadialGradient(
            cx,
            cy,
            glowRadius,
            intArrayOf(
                withAlpha(primaryAccent, 0.42f * haloAlpha),
                withAlpha(secondaryAccent, 0.24f * haloAlpha),
                withAlpha(primaryAccent, 0.09f * haloAlpha),
                Color.TRANSPARENT,
            ),
            floatArrayOf(0f, 0.38f, 0.72f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, glowRadius, haloGlowPaint)

        // 3 staggered theme-tinted acoustic wavefront rings with tapered strokes
        val baseRadius = iconBox.width() * 0.48f
        for (ringIndex in 0 until ChordPlayLaunchTimings.WAVEFRONT_COUNT) {
            val w = ChordPlayLaunchTimings.computeWavefrontProgress(ringIndex, p, i)
            if (w <= 0f || w >= 1f) continue
            val ringAlpha = sin(PI * w).toFloat() * (0.44f - ringIndex * 0.08f) * fadeOut
            if (ringAlpha <= 0.005f) continue
            val ringRadius = baseRadius + (48f + ringIndex * 18f) * density * w
            val ringColor = if (ringIndex == 1) secondaryAccent else primaryAccent
            haloRingPaint.strokeWidth =
                ((2.6f - ringIndex * 0.4f) * (1f - 0.72f * w)).coerceAtLeast(0.5f) * density
            haloRingPaint.color = withAlpha(ringColor, ringAlpha)
            canvas.drawCircle(cx, cy, ringRadius, haloRingPaint)
        }
    }

    private fun drawStageLogos(canvas: Canvas, cx: Float, cy: Float) {
        val pulseScale = if (stage == STAGE_HANDOFF) 1f else ChordPlayLaunchTimings.computeStage1PulseScale(pulseProgress)
        val endPulseScale = ChordPlayLaunchTimings.computeStage1PulseScale(1f)
        val dissolveT = irisProgress.coerceIn(0f, 1f)
        val scale = if (stage == STAGE_IRIS) {
            endPulseScale + (LOGO_IRIS_END_SCALE - endPulseScale) * dissolveT
        } else {
            pulseScale
        }
        val overallAlpha = if (stage == STAGE_IRIS) (1f - dissolveT).coerceIn(0f, 1f) else 1f
        val iconAlpha = (overallAlpha * 255f).roundToInt().coerceIn(0, 255)

        if (iconAlpha > 0) {
            activeIconDrawable?.let { d ->
                d.bounds = iconBox
                d.alpha = iconAlpha
                canvas.save()
                canvas.scale(scale, scale, cx, cy)
                canvas.clipPath(iconClipPath)
                d.draw(canvas)
                canvas.restore()
            }
        }
    }

    private fun centreBoxesOn(cx: Int, cy: Int, sizePx: Int? = null) {
        val boxSize = sizePx?.takeIf { it > 0 }
            ?: (LAUNCH_ICON_BOX_DP * resources.displayMetrics.density).roundToInt()
        val halfIcon = boxSize / 2
        iconBox.set(cx - halfIcon, cy - halfIcon, cx + halfIcon, cy + halfIcon)
        iconRectF.set(iconBox)
        iconClipPath.reset()
        iconClipPath.addOval(iconRectF, Path.Direction.CW)
    }

    fun runOver(
        root: ViewGroup,
        iconView: View?,
        onCovered: () -> Unit,
        onSettled: () -> Unit,
    ) {
        if (iconView != null && iconView.width > 0 && iconView.height > 0) {
            val iconAt = IntArray(2)
            val rootAt = IntArray(2)
            iconView.getLocationInWindow(iconAt)
            root.getLocationInWindow(rootAt)
            centreBoxesOn(
                cx = iconAt[0] - rootAt[0] + iconView.width / 2,
                cy = iconAt[1] - rootAt[1] + iconView.height / 2,
                sizePx = minOf(iconView.width, iconView.height),
            )
        }
        root.addView(
            this,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )

        val iconSurface = iconSurfaceOf(iconView)
        drawsLogo = iconSurface == null
        val startSequence = {
            postOnAnimation {
                postOnAnimation {
                    onCovered()
                    playStage1Pulse(root, onSettled)
                }
            }
        }
        onFirstDraw = {
            if (iconSurface == null) {
                startSequence()
            } else {
                postOnAnimation {
                    drawsLogo = true
                    hideWithNextDraw(iconSurface)
                    invalidate()
                    startSequence()
                }
            }
        }
        invalidate()
        postDelayed({ firstDrawn() }, ChordPlayLaunchTimings.FIRST_DRAW_WAIT_MS)
    }

    private fun playStage1Pulse(root: ViewGroup, onSettled: () -> Unit) {
        stage = STAGE_PULSE
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = ChordPlayLaunchTimings.STAGE_1_PULSE_MS
            interpolator = PathInterpolator(0.25f, 0.1f, 0.25f, 1f)
            addUpdateListener {
                pulseProgress = it.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    playStage2Iris(root, onSettled)
                }
            })
            start()
        }
    }

    private fun playStage2Iris(root: ViewGroup, onSettled: () -> Unit) {
        stage = STAGE_IRIS
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = ChordPlayLaunchTimings.STAGE_2_IRIS_MS
            interpolator = PathInterpolator(0.4f, 0f, 0.2f, 1f)
            addUpdateListener {
                irisProgress = it.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    runCatching { root.removeView(this@ChordPlayLaunchIris) }
                    onSettled()
                }
            })
            start()
        }
    }

    private fun iconSurfaceOf(icon: View?): SurfaceControl? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return runCatching { (icon as? SurfaceView)?.surfaceControl?.takeIf { it.isValid } }.getOrNull()
    }

    private fun hideWithNextDraw(surface: SurfaceControl) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        runCatching {
            val hide = SurfaceControl.Transaction().setAlpha(surface, 0f)
            if (rootSurfaceControl?.applyTransactionOnDraw(hide) != true) hide.apply()
        }
    }

    private fun firstDrawn() {
        val then = onFirstDraw ?: return
        onFirstDraw = null
        then()
    }

    private fun withAlpha(color: Int, factor: Float): Int {
        val alpha = (Color.alpha(color) * factor.coerceIn(0f, 1f)).roundToInt().coerceIn(0, 255)
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
    }

    private companion object {
        const val STAGE_HANDOFF = 0
        const val STAGE_PULSE = 1
        const val STAGE_IRIS = 2
        val SPLASH_BLACK = Color.BLACK
        const val FEATHER_DP = 140f
        const val LOGO_IRIS_END_SCALE = 1.14f
        const val LAUNCH_ICON_BOX_DP = 136f
    }
}
