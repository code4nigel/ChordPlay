package com.music.bitchord.ui.components

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.SurfaceStyle
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

/** How long a toast stays and how it is treated. */
enum class ToastKind { CONFIRMATION, STATUS, ACTION }

/** One toast: its words, kind, optional action, error flag, placement, and semantic leading glyph. */
data class DialToastMessage(
    val id: Long,
    val text: String,
    val kind: ToastKind = ToastKind.CONFIRMATION,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null,
    val error: Boolean = false,
    val atTop: Boolean = true,
    val glyph: ToastGlyph = ToastGlyph.NONE,
)

/** Semantic leading glyph for a toast pill. */
enum class ToastGlyph {
    NONE,
    DONE,
    REMOVED,
    STOPPED,
    ERROR,
    BLOCKED,
    DOWNLOAD,
    SYNC,
    SHUFFLE,
    SKIPPED,
    WARNING,
    INFO,
    LOCK,
    PEOPLE,
    WIFI_OFF,
    DICE,
}

internal const val TOAST_TEXT_LIMIT = 40
internal const val TOAST_CONFIRMATION_MS = 2_500L
internal const val TOAST_STATUS_MS = 3_000L
internal const val TOAST_ACTION_MS = 4_300L
internal const val TOAST_EXIT_MS = 220

internal const val MIN_TOAST_INK_CONTRAST: Float = 4.5f

/** WCAG contrast ratio between [a] and [b]. Pure, for the tests. */
internal fun toastInkContrast(a: Color, b: Color): Float {
    val la = a.luminance()
    val lb = b.luminance()
    return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
}

private fun hslTriple(color: Color): Triple<Float, Float, Float> {
    val r = color.red
    val g = color.green
    val b = color.blue
    val mx = maxOf(r, g, b)
    val mn = minOf(r, g, b)
    val l = (mx + mn) / 2f
    val d = mx - mn
    if (d == 0f) return Triple(0f, 0f, l)
    val s = (d / (1f - abs(2f * l - 1f))).coerceIn(0f, 1f)
    val h = when (mx) {
        r -> 60f * (((g - b) / d) % 6f)
        g -> 60f * ((b - r) / d + 2f)
        else -> 60f * ((r - g) / d + 4f)
    }
    return Triple((h + 360f) % 360f, s, l)
}

internal fun readableToastInkOn(
    color: Color,
    fill: Color,
    min: Float = MIN_TOAST_INK_CONTRAST,
    darker: Boolean = fill.copy(alpha = 1f).luminance() > 0.18f,
): Color {
    val solid = fill.copy(alpha = 1f)
    val (h, s, l0) = hslTriple(color.copy(alpha = 1f))
    var l = l0
    var out = color.copy(alpha = 1f)
    var steps = 0
    while (toastInkContrast(out, solid) < min && steps < 40) {
        l = (if (darker) l - 0.025f else l + 0.025f).coerceIn(0f, 1f)
        out = Color.hsl(h, s, l)
        steps++
        if (l <= 0f || l >= 1f) break
    }
    return out
}

/** [message] where it is short enough for a toast, else [fallback]. Pure, for the tests. */
internal fun shortToastText(message: String?, fallback: String): String =
    message?.takeIf { it.isNotBlank() && it.length <= TOAST_TEXT_LIMIT } ?: fallback

/**
 * Semantic glyph color on a toast with container brightness [lightContainer]:
 * system green, red, and orange tuned for light/dark glass contrast.
 * Neutral glyphs return [Color.Unspecified] and inherit the toast text ink.
 */
internal fun toastGlyphColor(glyph: ToastGlyph, lightContainer: Boolean): Color = when (glyph) {
    ToastGlyph.DONE -> if (lightContainer) Color(0xFF34C759) else Color(0xFF30D158)
    ToastGlyph.REMOVED, ToastGlyph.STOPPED, ToastGlyph.ERROR, ToastGlyph.BLOCKED ->
        if (lightContainer) Color(0xFFFF3B30) else Color(0xFFFF453A)
    ToastGlyph.WARNING, ToastGlyph.WIFI_OFF -> if (lightContainer) Color(0xFFFF9500) else Color(0xFFFF9F0A)
    ToastGlyph.NONE, ToastGlyph.DOWNLOAD, ToastGlyph.SYNC, ToastGlyph.SHUFFLE, ToastGlyph.SKIPPED,
    ToastGlyph.INFO, ToastGlyph.LOCK, ToastGlyph.PEOPLE, ToastGlyph.DICE,
    -> Color.Unspecified
}

/**
 * Single active toast queue controller. Each new toast replaces the previous one
 * immediately with a fresh id so any pending auto-dismiss coroutine for the old id
 * is cleanly cancelled.
 */
object DialToasts {
    private val _current = MutableStateFlow<DialToastMessage?>(null)
    val current: StateFlow<DialToastMessage?> = _current.asStateFlow()

    private var nextId = 0L

    /** Top floating glass pills by default in ChordPlay. */
    @Volatile
    var showAtTop: Boolean = true

    private val hosts = AtomicInteger(0)
    internal val hostShown: Boolean get() = hosts.get() > 0
    internal fun hostUp() { hosts.incrementAndGet() }
    internal fun hostDown() { hosts.updateAndGet { (it - 1).coerceAtLeast(0) } }

    fun show(
        text: String,
        kind: ToastKind = ToastKind.CONFIRMATION,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null,
        error: Boolean = false,
        glyph: ToastGlyph = ToastGlyph.NONE,
    ): Boolean {
        if (!hostShown || text.isBlank()) return false
        _current.value = replaceToast(
            current = _current.value,
            id = nextId++,
            text = text,
            kind = kind,
            actionLabel = actionLabel,
            onAction = onAction,
            error = error,
            atTop = showAtTop,
            glyph = glyph,
        )
        return true
    }

    fun show(text: String, glyph: ToastGlyph): Boolean =
        show(text = text, kind = ToastKind.CONFIRMATION, glyph = glyph)

    fun dismiss(message: DialToastMessage) {
        if (_current.value?.id == message.id) _current.value = null
    }
}

/** The toast that replaces [current]: always the new one with its own [id]. Pure, for the tests. */
internal fun replaceToast(
    current: DialToastMessage?,
    id: Long,
    text: String,
    kind: ToastKind,
    actionLabel: String?,
    onAction: (() -> Unit)?,
    error: Boolean,
    atTop: Boolean = true,
    glyph: ToastGlyph = ToastGlyph.NONE,
): DialToastMessage = DialToastMessage(
    id = id,
    text = text,
    kind = if (actionLabel != null && onAction != null) ToastKind.ACTION else kind,
    actionLabel = actionLabel,
    onAction = onAction,
    error = error || glyph == ToastGlyph.ERROR,
    atTop = atTop,
    glyph = glyph,
)

/** How long a toast stays visible in ms, honoring longer accessibility recommendations. Pure. */
internal fun toastMillis(kind: ToastKind, recommended: (Long) -> Long = { it }): Long {
    val own = when (kind) {
        ToastKind.CONFIRMATION -> TOAST_CONFIRMATION_MS
        ToastKind.STATUS -> TOAST_STATUS_MS
        ToastKind.ACTION -> TOAST_ACTION_MS
    }
    return maxOf(own, recommended(own))
}

/** Remaining toast time after [step] ms: freezes while [held] under a finger. Pure. */
internal fun toastTimeLeft(left: Long, step: Long, held: Boolean): Long =
    if (held) left else (left - step).coerceAtLeast(0L)

internal data class ToastColors(val container: Color, val ink: Color, val accent: Color)

/** Translucent glass pill fill when [blurred], firmer high-contrast fill when solid. Pure. */
internal fun glassToastFill(dark: Boolean, blurred: Boolean): Color = when {
    dark && blurred -> Color(22, 22, 26).copy(alpha = 0.46f)
    dark -> Color(22, 22, 26).copy(alpha = 0.92f)
    blurred -> Color.White.copy(alpha = 0.58f)
    else -> Color.White.copy(alpha = 0.94f)
}

/** Glass toast ink and readable accent color. Pure. */
internal fun glassToastColors(dark: Boolean, accent: Color, error: Color? = null): ToastColors {
    val ground = if (dark) Color(0xFF16161A) else Color(0xFFF5F5F7)
    val ink = if (dark) Color.White else Color(0xFF1C1C1E)
    val mark = readableToastInkOn(error ?: accent, ground, MIN_TOAST_INK_CONTRAST)
    return ToastColors(ground, ink, mark)
}

/** Drop-in replacement for [android.widget.Toast.makeText] with system fallback off-screen. */
object DialToast {
    class Request(
        private val context: Context,
        private val text: CharSequence,
        private val duration: Int,
        private val glyph: ToastGlyph,
    ) {
        fun show() {
            val kind = if (duration == android.widget.Toast.LENGTH_LONG) {
                ToastKind.STATUS
            } else {
                ToastKind.CONFIRMATION
            }
            if (!DialToasts.show(text.toString(), kind = kind, glyph = glyph)) {
                android.widget.Toast.makeText(context, text, duration).show()
            }
        }
    }

    fun makeText(
        context: Context,
        text: CharSequence,
        duration: Int = android.widget.Toast.LENGTH_SHORT,
        glyph: ToastGlyph = ToastGlyph.NONE,
    ): Request = Request(context, text, duration, glyph)

    fun makeText(
        context: Context,
        resId: Int,
        duration: Int = android.widget.Toast.LENGTH_SHORT,
        glyph: ToastGlyph = ToastGlyph.NONE,
    ): Request = Request(context, context.getString(resId), duration, glyph)
}

/**
 * Animated top-anchored floating glass confirmation pill host.
 * Slides in from the top over the open player and library, pauses while pressed,
 * dismisses via timer or swipe, and respects Reduce Dynamic Blur / Reduced Animation.
 */
@Composable
fun DialToastHost(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    atTop: Boolean = true,
    hazeState: HazeState? = null,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, enabled) {
        if (!enabled) return@DisposableEffect onDispose { }
        var counted = false
        fun up() {
            if (!counted) {
                counted = true
                DialToasts.hostUp()
            }
        }
        fun down() {
            if (counted) {
                counted = false
                DialToasts.hostDown()
            }
        }
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) up()
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> up()
                Lifecycle.Event.ON_STOP -> down()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            down()
        }
    }
    if (!enabled) return
    val toast by DialToasts.current.collectAsStateWithLifecycle()
    val shown = toast?.takeIf { it.atTop == atTop } ?: return
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = if (atTop) Alignment.TopCenter else Alignment.BottomCenter,
    ) {
        key(shown.id) {
            GlassToastSurface(toast = shown, atTop = atTop, hazeState = hazeState)
        }
    }
}

@Composable
private fun GlassToastSurface(
    toast: DialToastMessage,
    atTop: Boolean,
    hazeState: HazeState?,
) {
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val effectiveStyle = rememberEffectiveSurfaceStyle()
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val primary = MaterialTheme.colorScheme.primary
    val colors = remember(dark, primary, toast.error) {
        glassToastColors(dark, primary, if (toast.error) Color(0xFFFF453A) else null)
    }

    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val enter = remember { Animatable(0f) }
    val dragX = remember { Animatable(0f) }
    val dragY = remember { Animatable(0f) }
    val away = remember { Animatable(0f) }
    var held by remember { mutableStateOf(false) }

    LaunchedEffect(toast.id) {
        enter.animateTo(
            1f,
            if (reduceAnimation) {
                tween(160)
            } else {
                spring(
                    dampingRatio = 0.78f,
                    stiffness = GLASS_TOAST_STIFFNESS,
                    visibilityThreshold = 0.001f,
                )
            },
        )
    }

    val dismiss: () -> Unit = {
        scope.launch {
            away.animateTo(1f, tween(if (reduceAnimation) 120 else TOAST_EXIT_MS))
            DialToasts.dismiss(toast)
        }
    }

    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(toast.id) {
        var left = toastMillis(toast.kind) { ms ->
            accessibility?.calculateRecommendedTimeoutMillis(
                ms,
                containsIcons = toast.error || toast.glyph != ToastGlyph.NONE,
                containsText = true,
                containsControls = toast.actionLabel != null,
            ) ?: ms
        }
        while (left > 0L) {
            if (held) {
                snapshotFlow { held }.first { !it }
                continue
            }
            val step = minOf(left, TOAST_TICK_MS)
            delay(step)
            left = toastTimeLeft(left, step, held)
        }
        away.animateTo(1f, tween(if (reduceAnimation) 120 else TOAST_EXIT_MS))
        DialToasts.dismiss(toast)
    }

    val horizontalAway = with(density) { 65.dp.toPx() }
    val verticalAway = with(density) { 34.dp.toPx() }
    val drop = with(density) { 12.dp.toPx() }
    val rise = with(density) { 26.dp.toPx() }
    val shape = CircleShape
    val blurred = effectiveStyle != SurfaceStyle.SOLID && !reduceDynamicBlur && hazeState != null
    val fill = glassToastFill(dark = dark, blurred = blurred)
    val rimBrush = rememberFrostSpecularRimBrush(isLightSurface = !dark)
    val hairlineBrush = remember(dark) {
        Brush.linearGradient(
            if (dark) {
                listOf(Color.White.copy(alpha = 0.36f), Color.White.copy(alpha = 0.10f))
            } else {
                listOf(Color.White.copy(alpha = 0.92f), Color.Black.copy(alpha = 0.12f))
            },
        )
    }
    val shadowColor = if (dark) Color.Black.copy(alpha = 0.52f) else Color(0xFF0F172A).copy(alpha = 0.16f)
    val withAction = toast.actionLabel != null && toast.onAction != null

    val motion = Modifier.graphicsLayer {
        val t = enter.value
        val gone = away.value
        alpha = t.coerceIn(0f, 1f) * (1f - gone) *
            (1f - (abs(dragX.value) / (horizontalAway * 3f)).coerceIn(0f, 0.6f))
        translationX = dragX.value
        if (reduceAnimation) {
            translationY = dragY.value
            return@graphicsLayer
        }
        val grown = 0.86f + 0.14f * t
        val shrink = 1f - 0.08f * gone
        scaleX = grown * shrink
        scaleY = grown * shrink
        val enterOffset = rise * (1f - t)
        val exitOffset = (if (atTop) -drop else drop) * gone
        translationY = (if (atTop) -enterOffset else enterOffset) + exitOffset + dragY.value
    }

    val gestures = Modifier
        .pointerInput(toast.id) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    held = event.changes.any { it.pressed }
                }
            }
        }
        .pointerInput(toast.id) {
            detectDragGestures(
                onDragEnd = {
                    val sideways = abs(dragX.value) > horizontalAway
                    val vertical = if (atTop) dragY.value < -verticalAway else dragY.value > verticalAway
                    if (sideways || vertical) {
                        dismiss()
                    } else {
                        scope.launch { dragX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
                        scope.launch { dragY.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
                    }
                },
                onDragCancel = {
                    scope.launch { dragX.animateTo(0f) }
                    scope.launch { dragY.animateTo(0f) }
                },
            ) { change, amount ->
                change.consume()
                val dampY = if (atTop && amount.y > 0f) amount.y * GLASS_RUBBER_BAND
                else if (!atTop && amount.y < 0f) amount.y * GLASS_RUBBER_BAND
                else amount.y
                scope.launch { dragX.snapTo(dragX.value + amount.x) }
                scope.launch { dragY.snapTo(dragY.value + dampY) }
            }
        }
        .semantics { liveRegion = LiveRegionMode.Polite }

    val surfaceModifier = if (blurred && hazeState != null) {
        val frostStyle = remember(dark, fill) {
            HazeStyle(
                backgroundColor = if (dark) Color(0xFF16161A) else Color(0xFFF5F5F7),
                tints = listOf(HazeTint(fill)),
                blurRadius = 24.dp,
                noiseFactor = 0.03f,
                fallbackTint = HazeTint(glassToastFill(dark, blurred = false)),
            )
        }
        Modifier
            .clip(shape)
            .optimizedHazeEffect(state = hazeState, style = frostStyle)
            .border(width = 1.dp, brush = rimBrush, shape = shape)
    } else {
        Modifier
            .clip(shape)
            .background(fill, shape)
            .border(width = 1.dp, brush = hairlineBrush, shape = shape)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .widthIn(min = 120.dp, max = 336.dp)
            .then(motion)
            .then(gestures)
            .shadow(
                elevation = 14.dp,
                shape = shape,
                clip = false,
                ambientColor = shadowColor,
                spotColor = shadowColor,
            )
            .then(surfaceModifier)
            .padding(
                start = if (withAction) 15.dp else 18.dp,
                end = if (withAction) 9.dp else 18.dp,
                top = if (withAction) 8.dp else 10.dp,
                bottom = if (withAction) 8.dp else 10.dp,
            ),
    ) {
        if (toast.error) {
            ToastGlyphMark(ToastGlyph.ERROR, colors, 17.dp)
            Spacer(Modifier.width(8.dp))
        } else if (toast.glyph != ToastGlyph.NONE) {
            ToastGlyphMark(toast.glyph, colors, 17.dp)
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = toast.text,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = colors.ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (withAction) {
            Spacer(Modifier.width(10.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.accent.copy(alpha = if (dark) 0.24f else 0.14f))
                    .clickable {
                        toast.onAction?.invoke()
                        DialToasts.dismiss(toast)
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = toast.actionLabel!!,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = colors.accent,
                )
            }
        }
    }
}

@Composable
private fun ToastGlyphMark(glyph: ToastGlyph, colors: ToastColors, size: Dp) {
    val tint = toastGlyphColor(glyph, lightContainer = colors.container.luminance() > 0.5f)
        .takeIf { it != Color.Unspecified } ?: colors.ink
    when (glyph) {
        ToastGlyph.DONE -> Box(
            modifier = Modifier.size(size).clip(CircleShape).background(tint),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(size * 0.72f),
            )
        }
        ToastGlyph.STOPPED -> Box(
            modifier = Modifier.size(size),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(size * 0.78f)
                    .clip(RoundedCornerShape(3.dp))
                    .background(tint),
            )
        }
        else -> {
            val icon = when (glyph) {
                ToastGlyph.REMOVED -> Icons.Rounded.Delete
                ToastGlyph.ERROR -> Icons.Rounded.ErrorOutline
                ToastGlyph.BLOCKED -> Icons.Rounded.Block
                ToastGlyph.DOWNLOAD -> Icons.Rounded.Download
                ToastGlyph.SYNC -> Icons.Rounded.Sync
                ToastGlyph.SHUFFLE -> Icons.Rounded.Shuffle
                ToastGlyph.SKIPPED -> Icons.Rounded.SkipNext
                ToastGlyph.WARNING -> Icons.Rounded.Warning
                ToastGlyph.INFO -> Icons.Rounded.Info
                ToastGlyph.LOCK -> Icons.Rounded.Lock
                ToastGlyph.PEOPLE -> Icons.Rounded.Group
                ToastGlyph.WIFI_OFF -> Icons.Rounded.WifiOff
                ToastGlyph.DICE -> Icons.Rounded.Casino
                ToastGlyph.NONE, ToastGlyph.DONE, ToastGlyph.STOPPED -> return
            }
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(size + 1.dp),
            )
        }
    }
}

private const val GLASS_TOAST_STIFFNESS = 224f
private const val GLASS_RUBBER_BAND = 0.22f
private const val TOAST_TICK_MS = 100L
