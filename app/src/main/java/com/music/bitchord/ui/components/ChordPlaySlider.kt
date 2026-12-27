package com.music.bitchord.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.SurfaceStyle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt

/**
 * ChordPlay's frosted-glass slider inspired by Melo's tactile controls:
 * - A 6dp frosted pill track filled with [activeColor] and topped with a subtle sheen.
 * - A translucent glass capsule handle that pops up and clears into a transparent glass
 *   lens when pressed or dragged, revealing the track underneath.
 * - Optional segment-tick haptics when crossing discrete [steps].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChordPlaySlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveTrackColor: Color? = null,
    interactionSource: MutableInteractionSource? = null,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val effectiveStyle = rememberEffectiveSurfaceStyle()
    val glassIntensity by AppSettings.liquidGlassIntensity.collectAsStateWithLifecycle()
    val frostIntensity by AppSettings.adaptiveDockBlurIntensity.collectAsStateWithLifecycle()
    val densityFactor = when (effectiveStyle) {
        SurfaceStyle.LIQUID_GLASS,
        SurfaceStyle.OPTICAL_GLASS_V3,
        -> (1f - 0.35f * glassIntensity).coerceIn(0.60f, 1.0f)
        SurfaceStyle.FROST,
        SurfaceStyle.OG_CHORDPLAY,
        -> (1f - 0.22f * frostIntensity).coerceIn(0.72f, 1.0f)
        SurfaceStyle.SOLID -> 1f
    }

    val interaction = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val dragged by interaction.collectIsDraggedAsState()
    val held = pressed || dragged

    val popScale by animateFloatAsState(
        targetValue = if (held) 1.24f else 1f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 780f),
        label = "chordPlaySliderPopScale",
    )
    val popLift by animateDpAsState(
        targetValue = if (held) (-1.5).dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 760f),
        label = "chordPlaySliderPopLift",
    )
    val clarity by animateFloatAsState(
        targetValue = if (held) 0.42f else 1f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 900f),
        label = "chordPlaySliderClarity",
    )
    val rimAlpha by animateFloatAsState(
        targetValue = if (held) 0.88f else 0.62f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 850f),
        label = "chordPlaySliderRimAlpha",
    )

    val emptyTrack = inactiveTrackColor ?: if (isDark) {
        Color.White.copy(alpha = (0.16f * densityFactor).coerceIn(0.08f, 0.24f))
    } else {
        Color.Black.copy(alpha = (0.10f * densityFactor).coerceIn(0.06f, 0.16f))
    }
    val trackRim = if (isDark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.55f)
    val activeFill = if (enabled) activeColor else activeColor.copy(alpha = 0.38f)
    val baseThumbAlpha = if (isDark) 0.78f else 0.86f

    val haptics = LocalHapticFeedback.current
    val stepIndex = if (steps > 0) {
        val span = valueRange.endInclusive - valueRange.start
        if (span > 0f) {
            (((value - valueRange.start) / span) * (steps + 1)).roundToInt()
        } else {
            0
        }
    } else {
        -1
    }
    var lastStep by remember { mutableIntStateOf(stepIndex) }
    LaunchedEffect(stepIndex) {
        if (stepIndex >= 0 && stepIndex != lastStep && held) {
            haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        }
        lastStep = stepIndex
    }

    Slider(
        value = value.coerceIn(valueRange.start, valueRange.endInclusive),
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        valueRange = valueRange,
        steps = steps,
        onValueChangeFinished = onValueChangeFinished,
        interactionSource = interaction,
        thumb = {
            Box(
                modifier = Modifier
                    .size(SLIDER_THUMB_WIDTH, SLIDER_THUMB_HEIGHT)
                    .graphicsLayer {
                        scaleX = popScale
                        scaleY = popScale
                        translationY = popLift.toPx()
                        alpha = if (enabled) 1f else 0.55f
                    }
                    .shadow(if (held) 4.dp else 2.dp, CircleShape, clip = false)
                    .drawBehind {
                        val radius = CornerRadius(size.height / 2f)
                        drawRoundRect(
                            color = Color.White.copy(alpha = baseThumbAlpha * clarity),
                            cornerRadius = radius,
                        )
                        drawRoundRect(brush = THUMB_GLASS_SHEEN, cornerRadius = radius)
                    }
                    .border(0.6.dp, Color.White.copy(alpha = rimAlpha), CircleShape),
            )
        },
        track = { state ->
            val start = state.valueRange.start
            val end = state.valueRange.endInclusive
            val span = end - start
            val fraction = if (span > 0f) {
                ((state.value.coerceIn(start, end) - start) / span).coerceIn(0f, 1f)
            } else {
                0f
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(SLIDER_TRACK_HEIGHT)
                    .drawBehind {
                        val radius = CornerRadius(size.height / 2f)
                        drawRoundRect(color = emptyTrack, cornerRadius = radius)
                        val fillWidth = size.width * fraction
                        if (fillWidth > 0f) {
                            val rtl = layoutDirection == LayoutDirection.Rtl
                            drawRoundRect(
                                color = activeFill,
                                topLeft = Offset(if (rtl) size.width - fillWidth else 0f, 0f),
                                size = Size(fillWidth, size.height),
                                cornerRadius = radius,
                            )
                        }
                        drawRoundRect(brush = TRACK_GLASS_SHEEN, cornerRadius = radius)
                    }
                    .border(0.5.dp, trackRim, CircleShape),
            )
        },
    )
}

private val SLIDER_TRACK_HEIGHT = 6.dp
private val SLIDER_THUMB_WIDTH = 30.dp
private val SLIDER_THUMB_HEIGHT = 20.dp

private val TRACK_GLASS_SHEEN = Brush.verticalGradient(
    0f to Color.White.copy(alpha = 0.20f),
    0.55f to Color.White.copy(alpha = 0.03f),
    1f to Color.Transparent,
)

private val THUMB_GLASS_SHEEN = Brush.verticalGradient(
    0f to Color.White.copy(alpha = 0.58f),
    0.5f to Color.White.copy(alpha = 0.10f),
    1f to Color.Black.copy(alpha = 0.08f),
)
