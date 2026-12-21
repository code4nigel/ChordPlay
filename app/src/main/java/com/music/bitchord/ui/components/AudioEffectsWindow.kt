package com.music.bitchord.ui.components

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.AudioFx
import com.music.bitchord.data.settings.SongAudioFx
import com.music.bitchord.playback.audio.FxFilterProcessor
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.player.PlayFx
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * One visit to Audio Effects: what was set when it opened ([before], with its
 * two switches), what it is set to now ([draft], heard at once through
 * [preview]), and the one place it ends: [save] keeps the draft and both
 * switches, [dismiss] puts back what was there. [reset] sets all parameters to
 * normal as an unsaved draft while leaving switches untouched.
 *
 * - [lock]: always apply to this song (its own effects, kept per song).
 * - [chain]: keep between songs (the effects carry on to subsequent songs).
 */
class AudioFxSession(
    private val before: AudioFx,
    chainBefore: Boolean,
    lockBefore: Boolean,
    private val preview: (AudioFx) -> Unit,
    /** Keeps the draft with the chain and the lock: see [AppSettings.saveAudioFx]. */
    private val keep: (fx: AudioFx, chain: Boolean, lock: Boolean) -> Unit,
) {
    var draft by mutableStateOf(before)
        private set
    var lock by mutableStateOf(lockBefore)
        private set
    var chain by mutableStateOf(chainBefore)
        private set

    fun change(fx: AudioFx) {
        if (fx == draft) return
        draft = fx
        preview(fx)
    }

    fun toggleLock() {
        lock = !lock
    }

    fun toggleChain() {
        chain = !chain
    }

    fun reset() = change(AudioFx.NORMAL)

    fun save() = keep(draft, chain, lock)

    fun dismiss() = preview(before)
}

/**
 * Audio Effects controller: holds the active [session], visibility, and anchor
 * rect for the floating glass window opened from the player's Play button hold
 * or the player's `⋯` menu.
 */
object AudioEffects {
    var session by mutableStateOf<AudioFxSession?>(null)
        private set
    var visible by mutableStateOf(false)
        private set
    var anchor by mutableStateOf<Rect?>(null)
        private set

    fun open(from: Rect?) {
        if (visible) return
        anchor = from
        val songId = SongAudioFx.playingId
        session = AudioFxSession(
            before = AppSettings.audioFx(),
            chainBefore = AppSettings.playbackFxChain.value,
            lockBefore = SongAudioFx.of(songId) != null,
            preview = AppSettings::previewAudioFx,
            keep = { fx, chain, lock -> AppSettings.saveAudioFx(fx, chain, lock, songId) },
        )
        visible = true
    }

    /** Closes, keeping the draft when [saved], else reverting to what was there. */
    fun close(saved: Boolean) {
        val now = session ?: return
        if (!visible) return
        if (saved) now.save() else now.dismiss()
        visible = false
    }

    internal fun gone() {
        if (!visible) session = null
    }

    /** Connects the shared player UI's Play button hold / menu hook to this window. */
    fun install() {
        PlayFx.openWindow = { open(it) }
    }
}

/**
 * Renders [AudioEffectsWindow] over the app when an [AudioFxSession] is active.
 */
@Composable
fun AudioEffectsHost(hazeState: HazeState?) {
    val session = AudioEffects.session ?: return
    AudioEffectsWindow(
        session = session,
        visible = AudioEffects.visible,
        anchor = AudioEffects.anchor,
        hazeState = hazeState,
    )
}

@Composable
private fun AudioEffectsWindow(
    session: AudioFxSession,
    visible: Boolean,
    anchor: Rect?,
    hazeState: HazeState?,
) {
    val reduceMotion by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val reduceBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()
    val progress = remember { Animatable(0f) }
    val back = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(visible) {
        if (visible) {
            progress.animateTo(
                1f,
                if (reduceMotion) tween(140) else spring(dampingRatio = 0.74f, stiffness = Spring.StiffnessMediumLow),
            )
        } else {
            progress.animateTo(0f, if (reduceMotion) tween(120) else tween(220))
            back.snapTo(0f)
            AudioEffects.gone()
        }
    }

    PredictiveBackHandler(enabled = visible) { events ->
        try {
            events.collect { back.snapTo(it.progress) }
            AudioEffects.close(saved = false)
        } catch (cancelled: CancellationException) {
            scope.launch { back.animateTo(0f, spring()) }
            throw cancelled
        }
    }

    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.luminance() < 0.5f
    val ink = if (dark) Color.White else Color(0xFF111114)
    val accent = scheme.primary.copy(alpha = 1f)
    val saveInk = if (accent.luminance() > 0.5f) Color(0xFF111114) else Color.White

    var origin by remember { mutableStateOf(Offset.Zero) }
    val shape = RoundedCornerShape(28.dp)
    val fallbackFill = if (dark) Color(0xEB18181D) else Color(0xF0F4F4F8)
    val borderColor = if (dark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f)

    Layout(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionOnScreen() },
        content = {
            // Dimmed scrim: tapping outside dismisses and reverts unsaved draft changes.
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) * (1f - 0.4f * back.value) }
                    .background(if (dark) Color.Black.copy(alpha = 0.52f) else Color.Black.copy(alpha = 0.24f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = visible,
                    ) { AudioEffects.close(saved = false) },
            )
            // Floating glass card growing from anchor (or centred).
            val surfaceMod = if (!reduceBlur && hazeState != null) {
                Modifier
                    .liquidGlass(shape = shape, hazeStateOverride = hazeState)
                    .background(if (dark) Color(0x6616161C) else Color(0x88F6F6FA))
            } else {
                Modifier.background(fallbackFill)
            }
            Box(
                Modifier
                    .graphicsLayer {
                        val p = progress.value
                        val shrink = 1f - 0.12f * back.value
                        alpha = p.coerceIn(0f, 1f)
                        if (!reduceMotion) {
                            scaleX = (0.25f + 0.75f * p) * shrink
                            scaleY = (0.25f + 0.75f * p) * shrink
                        }
                        transformOrigin = AudioEffectsOrigin.value
                        this.shape = RoundedCornerShape(lerpDp(48f, 28f, p.coerceIn(0f, 1f)).dp)
                        clip = true
                    }
                    .clip(shape)
                    .then(surfaceMod)
                    .border(0.8.dp, borderColor, shape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = visible,
                    ) {},
            ) {
                CompositionLocalProvider(LocalContentColor provides ink) {
                    AudioEffectsBody(
                        session = session,
                        visible = visible,
                        dark = dark,
                        ink = ink,
                        active = accent,
                        saveFill = accent,
                        saveInk = saveInk,
                        reduceMotion = reduceMotion,
                        onSaved = {
                            haptics.play(Haptic.Select)
                            AudioEffects.close(saved = true)
                        },
                    )
                }
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val margin = 16.dp.roundToPx()
        val scrim = measurables[0].measure(Constraints.fixed(width, height))
        val cardWidth = minOf(width - margin * 2, 420.dp.roundToPx())
        val card = measurables[1].measure(
            Constraints(
                minWidth = cardWidth,
                maxWidth = cardWidth,
                maxHeight = (height - margin * 4).coerceAtLeast(1),
            ),
        )
        val local = anchor?.let { Rect(it.topLeft - origin, it.size) }
        val centreX = local?.center?.x ?: (width / 2f)
        val x = (centreX - card.width / 2f).roundToInt().coerceIn(margin, (width - margin - card.width).coerceAtLeast(margin))
        val y = when {
            local == null -> (height - card.height) / 2
            local.top - margin - card.height >= margin * 2 -> (local.top - margin - card.height).roundToInt()
            else -> ((height - card.height) / 2).coerceAtLeast(margin)
        }.coerceIn(margin, (height - margin - card.height).coerceAtLeast(margin))
        AudioEffectsOrigin.value = if (local != null && card.width > 0 && card.height > 0) {
            TransformOrigin(
                ((local.center.x - x) / card.width).coerceIn(-0.5f, 1.5f),
                ((local.center.y - y) / card.height).coerceIn(-0.5f, 1.5f),
            )
        } else {
            TransformOrigin(0.5f, 1f)
        }
        layout(width, height) {
            scrim.place(0, 0)
            card.place(x, y)
        }
    }
}

private object AudioEffectsOrigin {
    var value = TransformOrigin.Center
}

private fun lerpDp(from: Float, to: Float, t: Float): Float = from + (to - from) * t

@Composable
private fun AudioEffectsBody(
    session: AudioFxSession,
    visible: Boolean,
    dark: Boolean,
    ink: Color,
    active: Color,
    saveFill: Color,
    saveInk: Color,
    reduceMotion: Boolean,
    onSaved: () -> Unit,
) {
    val fx = session.draft
    var saving by remember { mutableStateOf(false) }
    val lineFill = if (dark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.04f)

    Column(Modifier.padding(top = 20.dp, bottom = 16.dp)) {
        AudioEffectsHeader(
            locked = session.lock,
            chained = session.chain,
            ink = ink,
            accent = active,
            reduceMotion = reduceMotion,
            onToggleLock = session::toggleLock,
            onToggleChain = session::toggleChain,
        )
        Column(
            Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StaggeredLine(0, visible, reduceMotion) {
                FxLine(lineFill) {
                    FxSliderRow(
                        title = stringResource(R.string.fx_speed),
                        value = AudioFx.speedText(fx.speed),
                        position = fx.speed,
                        range = AudioFx.MIN_SPEED..AudioFx.MAX_SPEED,
                        steps = ((AudioFx.MAX_SPEED - AudioFx.MIN_SPEED) / AudioFx.SPEED_STEP).roundToInt() - 1,
                        neutral = 1f,
                        ink = ink,
                        active = active,
                    ) { session.change(fx.copy(speed = AudioFx.snapSpeed(it))) }
                    Spacer(Modifier.height(10.dp))
                    PillSegmentedControl(
                        options = listOf(stringResource(R.string.fx_normal), stringResource(R.string.fx_pitch_shifted)),
                        selectedIndex = if (fx.pitchShift) 1 else 0,
                        onSelect = { session.change(fx.copy(pitchShift = it == 1)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            StaggeredLine(1, visible, reduceMotion) {
                FxLine(lineFill) {
                    FxSliderRow(
                        title = stringResource(R.string.fx_reverb),
                        value = percentText(fx.reverb),
                        position = fx.reverb.toFloat(),
                        range = 0f..100f,
                        steps = 100 / AudioFx.REVERB_STEP - 1,
                        neutral = 0f,
                        ink = ink,
                        active = active,
                    ) { session.change(fx.copy(reverb = AudioFx.snapStep(it, AudioFx.REVERB_STEP))) }
                }
            }
            StaggeredLine(2, visible, reduceMotion) {
                FxLine(lineFill) {
                    FxSliderRow(
                        title = stringResource(R.string.fx_muffle),
                        value = if (fx.muffle == 0) stringResource(R.string.off) else muffleText(fx.muffle),
                        position = fx.muffle.toFloat(),
                        range = 0f..100f,
                        steps = 100 / AudioFx.MUFFLE_STEP - 1,
                        neutral = 0f,
                        ink = ink,
                        active = active,
                    ) { session.change(fx.copy(muffle = AudioFx.snapStep(it, AudioFx.MUFFLE_STEP))) }
                }
            }
            StaggeredLine(3, visible, reduceMotion) {
                FxLine(lineFill) {
                    FxSliderRow(
                        title = stringResource(R.string.fx_circle),
                        value = if (fx.circle == 0) stringResource(R.string.off) else circleText(fx.circle),
                        position = fx.circle.toFloat(),
                        range = 0f..100f,
                        steps = 100 / AudioFx.CIRCLE_STEP - 1,
                        neutral = 0f,
                        ink = ink,
                        active = active,
                    ) { session.change(fx.copy(circle = AudioFx.snapStep(it, AudioFx.CIRCLE_STEP))) }
                }
            }
        }
        StaggeredLine(4, visible, reduceMotion) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 16.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PressBounce(onClick = { session.reset() }, enabled = !fx.isNormal) { pressedScale ->
                    Text(
                        stringResource(R.string.fx_reset),
                        color = ink.copy(alpha = if (fx.isNormal) 0.4f else 1f),
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.sp,
                        modifier = Modifier
                            .graphicsLayer {
                                scaleX = pressedScale()
                                scaleY = pressedScale()
                            }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                PressBounce(
                    onClick = { if (!saving) saving = true },
                    enabled = visible && !saving,
                ) { pressedScale ->
                    Box(
                        Modifier
                            .graphicsLayer {
                                scaleX = pressedScale()
                                scaleY = pressedScale()
                            }
                            .clip(CircleShape)
                            .background(saveFill)
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 28.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AnimatedContent(
                            targetState = saving,
                            transitionSpec = {
                                (fadeIn(tween(160)) + scaleIn(initialScale = 0.6f)) togetherWith
                                    (fadeOut(tween(120)) + scaleOut(targetScale = 0.6f))
                            },
                            label = "fxSave",
                        ) { done ->
                            if (done) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = saveInk,
                                    modifier = Modifier.padding(vertical = 12.dp).size(24.dp),
                                )
                            } else {
                                Text(
                                    stringResource(R.string.save),
                                    color = saveInk,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 16.sp,
                                    modifier = Modifier.padding(vertical = 13.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(saving) {
        if (!saving) return@LaunchedEffect
        delay(if (reduceMotion) 100 else 340)
        onSaved()
    }
}

/** What the two switches mean together, as the subtitle under the title says it. */
internal fun fxStateLine(lock: Boolean, chain: Boolean): Int = when {
    lock && chain -> R.string.fx_always_song_and_next
    lock -> R.string.fx_always_song
    chain -> R.string.fx_lock_on
    else -> R.string.fx_lock_off
}

@Composable
private fun AudioEffectsHeader(
    locked: Boolean,
    chained: Boolean,
    ink: Color,
    accent: Color,
    reduceMotion: Boolean,
    onToggleLock: () -> Unit,
    onToggleChain: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.audio_effects),
                color = ink,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
            )
            AnimatedContent(
                targetState = fxStateLine(locked, chained),
                transitionSpec = {
                    if (reduceMotion) {
                        fadeIn(tween(120)) togetherWith fadeOut(tween(90))
                    } else {
                        (slideInVertically { it / 2 } + fadeIn()) togetherWith
                            (slideOutVertically { -it / 2 } + fadeOut())
                    }
                },
                label = "fxStateLine",
            ) { line ->
                Text(stringResource(line), color = ink.copy(alpha = 0.7f), fontSize = 13.sp)
            }
        }
        FxSwitch(
            on = chained,
            onIcon = Icons.Rounded.Link,
            offIcon = Icons.Rounded.LinkOff,
            description = stringResource(R.string.fx_chain_desc),
            onTint = readableAccent(accent, ink),
            ink = ink,
            label = "fxChain",
            onToggle = onToggleChain,
        )
        Spacer(Modifier.width(4.dp))
        FxSwitch(
            on = locked,
            onIcon = Icons.Rounded.Lock,
            offIcon = Icons.Rounded.LockOpen,
            description = stringResource(R.string.fx_lock_desc),
            onTint = ink,
            ink = ink,
            label = "fxLock",
            onToggle = onToggleLock,
        )
    }
}

private fun readableAccent(accent: Color, ink: Color): Color {
    val solid = accent.copy(alpha = 1f)
    val inkLight = ink.luminance() > 0.5f
    val accentLight = solid.luminance() > 0.25f
    return if (inkLight == accentLight) solid else ink
}

@Composable
private fun FxSwitch(
    on: Boolean,
    onIcon: ImageVector,
    offIcon: ImageVector,
    description: String,
    onTint: Color,
    ink: Color,
    label: String,
    onToggle: () -> Unit,
) {
    val haptics = rememberHaptics()
    PressBounce(
        onClick = {
            haptics.play(if (on) Haptic.ToggleOff else Haptic.ToggleOn)
            onToggle()
        },
        enabled = true,
    ) { pressedScale ->
        Box(
            Modifier
                .size(48.dp)
                .graphicsLayer {
                    scaleX = pressedScale()
                    scaleY = pressedScale()
                }
                .clip(CircleShape)
                .background(ink.copy(alpha = if (on) 0.18f else 0.07f))
                .semantics {
                    contentDescription = description
                    toggleableState = ToggleableState(on)
                },
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = on,
                transitionSpec = {
                    (fadeIn(tween(140)) + scaleIn(initialScale = 0.5f, animationSpec = spring(dampingRatio = 0.5f))) togetherWith
                        (fadeOut(tween(90)) + scaleOut(targetScale = 0.5f))
                },
                label = label,
            ) { isOn ->
                Icon(
                    if (isOn) onIcon else offIcon,
                    contentDescription = null,
                    tint = if (isOn) onTint else ink,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun FxLine(fill: Color, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(fill)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) { content() }
}

@Composable
private fun StaggeredLine(
    index: Int,
    visible: Boolean,
    reduceMotion: Boolean,
    content: @Composable () -> Unit,
) {
    val shown = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(visible) {
        if (!visible || reduceMotion) return@LaunchedEffect
        delay(55L + 40L * index)
        shown.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow))
    }
    Box(
        Modifier.graphicsLayer {
            alpha = shown.value.coerceIn(0f, 1f)
            translationY = (1f - shown.value) * 18.dp.toPx()
        },
    ) { content() }
}

@Composable
private fun FxSliderRow(
    title: String,
    value: String,
    position: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    neutral: Float,
    ink: Color,
    active: Color,
    onChange: (Float) -> Unit,
) {
    val haptics = rememberHaptics()
    var last by remember { mutableStateOf(position) }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
        Text(
            title,
            color = ink,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        AnimatedContent(
            targetState = value,
            transitionSpec = {
                (slideInVertically { it / 2 } + fadeIn(tween(140))) togetherWith
                    (slideOutVertically { -it / 2 } + fadeOut(tween(100)))
            },
            label = "fxValue",
        ) { shown ->
            Text(shown, color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
    ChordPlaySlider(
        value = position,
        onValueChange = { v ->
            if (abs(v - last) > 0.001f) {
                haptics.play(if (abs(v - neutral) < 0.001f) Haptic.Select else Haptic.Tick)
                last = v
            }
            onChange(v)
        },
        valueRange = range,
        steps = steps,
        activeColor = active,
        inactiveTrackColor = ink.copy(alpha = 0.18f),
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
    )
}

@Composable
private fun PressBounce(
    onClick: () -> Unit,
    enabled: Boolean,
    content: @Composable (() -> Float) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.92f else 1f,
        spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium),
        label = "fxPress",
    )
    Box(
        Modifier.clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            role = Role.Button,
            onClick = onClick,
        ),
    ) { content { scale } }
}

private fun percentText(value: Int): String = "$value%"

/** Muffle as the cutoff frequency it leaves: "6.3 kHz", "400 Hz". */
internal fun muffleText(value: Int): String {
    val hz = FxFilterProcessor.cutoffFor(value / 100f)
    return if (hz >= 1000f) "${(hz / 100f).roundToInt() / 10f} kHz" else "${hz.roundToInt()} Hz"
}

/** 8D as one round's duration: "12 s" at the slowest, "4 s" at the fastest. */
internal fun circleText(value: Int): String {
    val rate = FxFilterProcessor.panRateHz(value / 100f)
    return "${(1f / rate).roundToInt()} s"
}
