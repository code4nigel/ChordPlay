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
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.cos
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

    fun markIrisSettled() {
        _irisSettled.value = true
    }

    fun reset() {
        _irisSettled.value = false
    }
}

/** Pure timing and geometry constants/helpers for [ChordPlayLaunchIris]. */
object ChordPlayLaunchTimings {
    const val STAGE_1_PULSE_MS = 280L
    const val STAGE_2_IRIS_MS = 680L
    const val REDUCED_FADE_MS = 180L
    const val FIRST_DRAW_WAIT_MS = 400L

    fun computeStage1PulseScale(t: Float): Float {
        val p = t.coerceIn(0f, 1f)
        return 1f + 0.02f * p + 0.045f * sin(PI * p).toFloat()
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
 * - Atomic handoff hides the system splash `SurfaceControl` via `applyTransactionOnDraw` on our first draw.
 * - Stage 1 (~280 ms): softly pulses `ic_logo` inside a feathered Aurora wave halo ring.
 * - Stage 2 (~680 ms): expands a feathered `DST_IN` radial iris from center to reveal Home while
 *   scaling `ic_logo` gently (~1.2x) and dissolving it to 0f alpha.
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

    private val splashDrawable: Drawable? = runCatching {
        context.getDrawable(R.drawable.ic_launcher_foreground)
    }.getOrNull()
    private val logoDrawable: Drawable? = runCatching {
        context.getDrawable(R.drawable.ic_logo)
    }.getOrNull() ?: splashDrawable

    private val splashBox = Rect()
    private val logoBox = Rect()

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
        if (splashBox.isEmpty || logoBox.isEmpty) {
            centreBoxesOn(width / 2, height / 2)
        }

        val cx = logoBox.exactCenterX()
        val cy = logoBox.exactCenterY()
        val density = resources.displayMetrics.density
        val layer = canvas.saveLayer(0f, 0f, w, h, null)

        // Obsidian splash field that opens via the radial iris in Stage 2
        canvas.drawColor(SPLASH_BLACK)

        if (drawsLogo) {
            drawAuroraWaveHalo(canvas, cx, cy, density)
            drawStageLogos(canvas, cx, cy)
        }

        if (stage == STAGE_IRIS && irisProgress > 0f) {
            val featherPx = FEATHER_DP * density
            val (inner, outer) = ChordPlayLaunchTimings.computeIrisRadii(
                progress = irisProgress,
                cx = cx,
                cy = cy,
                width = w,
                height = h,
                featherPx = featherPx,
            )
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
        firstDrawn()
    }

    private fun drawAuroraWaveHalo(canvas: Canvas, cx: Float, cy: Float, density: Float) {
        val p = pulseProgress.coerceIn(0f, 1f)
        val i = irisProgress.coerceIn(0f, 1f)
        val bloomIn = if (stage == STAGE_HANDOFF) 0f else (p / 0.55f).coerceIn(0f, 1f)
        val fadeOut = if (stage == STAGE_IRIS) (1f - (i / 0.58f)).coerceIn(0f, 1f) else 1f
        val haloAlpha = bloomIn * fadeOut
        if (haloAlpha <= 0.005f) return

        val glowRadius = (74f + 16f * p + 42f * i) * density
        haloGlowPaint.shader = RadialGradient(
            cx,
            cy,
            glowRadius,
            intArrayOf(
                withAlpha(primaryAccent, 0.36f * haloAlpha),
                withAlpha(secondaryAccent, 0.16f * haloAlpha),
                Color.TRANSPARENT,
            ),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, glowRadius, haloGlowPaint)

        // Subtle feathered dual wave ring echoing Aurora Silk motion
        val ringBaseR = (52f + 12f * p + 34f * i) * density
        haloRingPaint.strokeWidth = 1.6f * density
        haloRingPaint.color = withAlpha(primaryAccent, 0.34f * haloAlpha)
        canvas.drawCircle(cx, cy, ringBaseR, haloRingPaint)

        val outerWaveR = (64f + 18f * p + 48f * i) * density
        val waveBreath = 1f + 0.04f * cos(p * PI).toFloat()
        haloRingPaint.strokeWidth = 1.1f * density
        haloRingPaint.color = withAlpha(secondaryAccent, 0.22f * haloAlpha)
        canvas.drawCircle(cx, cy, outerWaveR * waveBreath, haloRingPaint)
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

        val logoBlend = if (stage == STAGE_HANDOFF) 0f else (pulseProgress / 0.55f).coerceIn(0f, 1f)
        val splashAlpha = ((1f - logoBlend) * overallAlpha * 255f).roundToInt().coerceIn(0, 255)
        val logoAlpha = (logoBlend * overallAlpha * 255f).roundToInt().coerceIn(0, 255)

        if (splashAlpha > 0) {
            splashDrawable?.let { d ->
                d.bounds = splashBox
                d.alpha = splashAlpha
                canvas.save()
                canvas.scale(scale, scale, cx, cy)
                d.draw(canvas)
                canvas.restore()
            }
        }
        if (logoAlpha > 0) {
            logoDrawable?.let { d ->
                d.bounds = logoBox
                d.alpha = logoAlpha
                canvas.save()
                canvas.scale(scale, scale, cx, cy)
                d.draw(canvas)
                canvas.restore()
            }
        }
    }

    private fun centreBoxesOn(cx: Int, cy: Int) {
        val density = resources.displayMetrics.density
        val halfSplash = (SPLASH_BOX_DP * density / 2f).roundToInt()
        splashBox.set(cx - halfSplash, cy - halfSplash, cx + halfSplash, cy + halfSplash)

        // ic_logo applies 1.75x path scale inside its vector viewport relative to ic_launcher_foreground
        val halfLogo = ((SPLASH_BOX_DP / IC_LOGO_SCALE_FACTOR) * density / 2f).roundToInt()
        logoBox.set(cx - halfLogo, cy - halfLogo, cx + halfLogo, cy + halfLogo)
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
        const val LOGO_IRIS_END_SCALE = 1.2f
        const val SPLASH_BOX_DP = 288f
        const val IC_LOGO_SCALE_FACTOR = 1.75f
    }
}
