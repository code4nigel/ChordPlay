/*
 * Copyright (C) 2024-2026 Kushagra Singh and BitChord contributors <https://github.com/kushagrasinghx/BitChord>
 * Copyright (C) 2026 Shivanshu (code4nigel) <https://github.com/code4nigel/ChordPlay>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.music.bitchord.ui.player

import android.content.Context
import android.database.ContentObserver
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.ui.components.elasticMenuTouch
import com.music.bitchord.ui.utils.containSheetGestures
import kotlin.math.roundToInt
import com.music.bitchord.data.canvas.CanvasArtwork
import com.music.bitchord.data.canvas.CanvasRepository
import com.music.bitchord.data.listentogether.ListenTogether
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsTranslation
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.playalong.ChordTimelineSource
import com.music.bitchord.data.playalong.GuitarTuning
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.DockStyle
import com.music.bitchord.data.settings.LastPlayerScreen
import com.music.bitchord.data.settings.PlayerOptionsStyle
import com.music.bitchord.data.settings.SurfaceStyle
import com.music.bitchord.playback.AndroidCoverPlayback
import com.music.bitchord.playback.AndroidAutomixStudio
import com.music.bitchord.playback.AudioOutputStatus
import com.music.bitchord.playback.AudioRouting
import com.music.bitchord.playback.LocalPlaybackVolume
import com.music.bitchord.playback.LocalVolumeTarget
import com.music.bitchord.playback.localVolumeTarget
import com.music.bitchord.playback.cast.CastController
import com.music.bitchord.playback.playalong.AndroidChordTimelineSource
import com.music.bitchord.playback.playalong.ChordModelManager
import com.music.bitchord.playback.playalong.ChordModelState
import com.music.bitchord.ui.components.ActionRowStyle
import com.music.bitchord.ui.components.LocalActionRowStyle
import com.music.bitchord.ui.components.LocalPlayerControlBackdrop
import com.music.bitchord.ui.components.LocalPlayerOverlayBackdrop
import com.music.bitchord.ui.components.SleepTimerPicker
import com.music.bitchord.ui.components.backdrop.backdrops.layerBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.rememberLayerBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.rememberPacedPlayerBackdropBinding
import com.music.bitchord.ui.components.isGlassSupported
import com.music.bitchord.ui.components.rememberEffectiveNowPlayingSurfaceStyle
import com.music.bitchord.ui.components.rememberPlayerCardSurfaceModifier
import com.music.bitchord.ui.components.rememberPlayerControlLiquidGlassModifier
import com.music.bitchord.ui.components.rememberPlayerLiquidGlassSurfaceModifier
import com.music.bitchord.ui.components.resolveEffectiveSurfaceStyle
import com.music.bitchord.ui.components.sleepTimerStatus
import com.music.bitchord.ui.theme.ArtworkPalette
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.util.Locale

/**
 * The phone's answers to [PlayerHost]: AppSettings, the Media3 Canvas decoder,
 * AudioRouting and the music stream's volume, the party, and the lyric
 * translation endpoint — each exactly what the player read directly before it
 * moved into the shared module.
 */
class AndroidPlayerHost(context: Context) : PlayerHost {
    override val coverTrackChange get() = AndroidCoverPlayback.change
    override val automixStudio: AutomixStudio get() = AndroidAutomixStudio
    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val main = Handler(Looper.getMainLooper())

    private val nowPlayingEffectiveSurfaceFlow: StateFlow<SurfaceStyle> = combine(
        AppSettings.syncSurfaceStyleToNowPlaying,
        AppSettings.surfaceStyle,
        AppSettings.nowPlayingSurfaceStyle,
        AppSettings.reduceDynamicBlur,
    ) { sync, globalStyle, npStyle, reduceBlur ->
        resolveEffectiveSurfaceStyle(
            selected = if (sync) globalStyle else npStyle,
            glassSupported = isGlassSupported(),
            reduceDynamicBlur = reduceBlur,
        )
    }.stateIn(
        scope,
        SharingStarted.Eagerly,
        resolveEffectiveSurfaceStyle(
            selected = if (AppSettings.syncSurfaceStyleToNowPlaying.value) {
                AppSettings.surfaceStyle.value
            } else {
                AppSettings.nowPlayingSurfaceStyle.value
            },
            glassSupported = isGlassSupported(),
            reduceDynamicBlur = AppSettings.reduceDynamicBlur.value,
        ),
    )

    private val liquidGlassFlow: StateFlow<Boolean> = nowPlayingEffectiveSurfaceFlow
        .map { it.isLiquidLike }
        .stateIn(scope, SharingStarted.Eagerly, nowPlayingEffectiveSurfaceFlow.value.isLiquidLike)

    private val opticalGlassV3Flow: StateFlow<Boolean> = nowPlayingEffectiveSurfaceFlow
        .map { it == SurfaceStyle.OPTICAL_GLASS_V3 }
        .stateIn(scope, SharingStarted.Eagerly, nowPlayingEffectiveSurfaceFlow.value == SurfaceStyle.OPTICAL_GLASS_V3)

    private val solidSurfaceFlow: StateFlow<Boolean> = nowPlayingEffectiveSurfaceFlow
        .map { it == SurfaceStyle.SOLID }
        .stateIn(scope, SharingStarted.Eagerly, nowPlayingEffectiveSurfaceFlow.value == SurfaceStyle.SOLID)

    private val activePlayerPresetFlow = kotlinx.coroutines.flow.combine(
        AppSettings.syncPlayerPresetWithHome,
        AppSettings.activeCustomPaletteId,
        AppSettings.activeNowPlayingPaletteId,
        AppSettings.customPalettes,
    ) { syncWithHome, homeId, nowPlayingId, palettes ->
        val targetId = if (syncWithHome) homeId else nowPlayingId
        palettes.firstOrNull { it.id == targetId }?.let { p ->
            PlayerColorPreset(
                primaryHex = p.primaryHex,
                secondaryHex = p.secondaryHex,
                backgroundHex = p.backgroundHex,
                surfaceHex = p.surfaceHex,
                artworkUrl = p.artworkUrl,
            )
        }
    }.stateIn(scope, SharingStarted.Eagerly, null)

    override val settings: PlayerSettingsSource = object : PlayerSettingsSource {
        override val activePlayerPreset get() = activePlayerPresetFlow
        override val coverAnimation get() = AppSettings.coverAnimation
        override val animatedCanvas get() = AppSettings.animatedCanvas
        override val audioQualityCellular get() = AppSettings.audioQualityCellular
        override val audioQualityWifi get() = AppSettings.audioQualityWifi
        override val canvasOverCellular get() = AppSettings.canvasOverCellular
        override val fullBleedArtwork get() = AppSettings.fullBleedArtwork
        override val tapArtworkToToggleFullScreen get() = AppSettings.tapArtworkToToggleFullScreen
        override val hideSongStatus get() = AppSettings.hideSongStatus
        override val hideLyricsPreview get() = AppSettings.hideLyricsPreview
        override val hideVolumeBar get() = AppSettings.hideVolumeBar
        override val lastPlayerScreen get() = AppSettings.lastPlayerScreen
        override val legacyMeshGradient get() = AppSettings.legacyMeshGradient
        override val liveBlur get() = AppSettings.liveBlur
        override val lyricsBlur get() = AppSettings.lyricsBlur
        override val lyricsOffsetMs get() = AppSettings.lyricsOffsetMs
        override val lyricsSourceOrder get() = AppSettings.lyricsSourceOrder
        override val meteredConnection get() = AppSettings.meteredConnection
        override val preferUsbDac get() = AppSettings.preferUsbDac
        override val prioritizeSpotifyCanvas get() = AppSettings.prioritizeSpotifyCanvas
        override val canvasProviderOrder get() = AppSettings.canvasProviderOrder
        override val disabledCanvasProviders get() = AppSettings.disabledCanvasProviders
        override val spotifySpdcToken get() = AppSettings.spotifySpdcToken
        override val reduceAnimation get() = AppSettings.reduceAnimation
        override val disableInfiniteLoops get() = AppSettings.disableInfiniteLoops
        override val idleAnimationFrameMs get() = AppSettings.idleAnimationFrameMs
        override val playerAnimationSpeed get() = AppSettings.playerAnimationSpeed
        override val reduceDynamicBlur get() = AppSettings.reduceDynamicBlur
        override val liquidGlass get() = liquidGlassFlow
        override val opticalGlassV3 get() = opticalGlassV3Flow
        override val solidSurface get() = solidSurfaceFlow
        override val liquidGlassIntensity get() = AppSettings.liquidGlassIntensity
        override val frostBlurIntensity get() = AppSettings.adaptiveDockBlurIntensity
        override val extraLowVolume get() = AppSettings.extraLowVolume
        override fun setExtraLowVolume(value: Boolean) = AppSettings.setExtraLowVolume(value)
        override val showNerdStats get() = AppSettings.showNerdStats
        override val smartAnalysis get() = AppSettings.smartAnalysis
        override val smartFadeEnabled get() = AppSettings.activeSmartFadeEnabled
        override val automixPerformance get() = AppSettings.automixPerformanceMode
        override val automixTempoMatching get() = AppSettings.activeAutomixTempoMatching
        override fun setAutomixPerformance(value: com.music.bitchord.data.settings.AutomixPerformanceMode) =
            AppSettings.setAutomixPerformanceMode(value)
        override fun setAutomixTempoMatching(value: Boolean) = AppSettings.setActiveAutomixTempoMatching(value)
        override val smartMixInProgress get() = AppSettings.smartMixInProgress
        override val smartMixBlend get() = AppSettings.smartMixBlend
        override val smartTransitionWindow get() = AppSettings.smartTransitionWindow
        override val spotifyCanvasAutoHide get() = AppSettings.spotifyCanvasAutoHide
        override val syncedLyrics get() = AppSettings.syncedLyrics
        override val translationLanguage get() = AppSettings.translationLanguage
        override val versionAlignmentInProgress get() = AppSettings.versionAlignmentInProgress
        override val appDesignStyle get() = AppSettings.appDesignStyle
        override val playerLayoutMode get() = AppSettings.playerLayoutMode
        override val playerOptionsStyle get() = AppSettings.playerOptionsStyle
        override fun setPlayerOptionsStyle(value: PlayerOptionsStyle) = AppSettings.setPlayerOptionsStyle(value)
        override val playerInterfaceStyle get() = AppSettings.playerInterfaceStyle
        override fun setPlayerInterfaceStyle(value: com.music.bitchord.data.settings.PlayerInterfaceStyle) = AppSettings.setPlayerInterfaceStyle(value)
        override val playerWaveStyle get() = AppSettings.playerWaveStyle
        override val progressBarStyle get() = AppSettings.progressBarStyle
        override val squiggleFrequency get() = AppSettings.squiggleFrequency
        override val squiggleAmplitude get() = AppSettings.squiggleAmplitude
        override val squiggleStrokeWidthDp get() = AppSettings.squiggleStrokeWidthDp
        override val squiggleSpeed get() = AppSettings.squiggleSpeed
        override val silkStrandsStrokeWidthDp get() = AppSettings.silkStrandsStrokeWidthDp
        override val neonWaveStrokeWidthDp get() = AppSettings.neonWaveStrokeWidthDp
        override val oneUiWaveHeight get() = AppSettings.oneUiWaveHeight
        override val oneUiWaveSpeed get() = AppSettings.oneUiWaveSpeed
        override val oneUiProgressVariant get() = AppSettings.oneUiProgressVariant
        override fun setPlayerWaveStyle(value: com.music.bitchord.data.settings.PlayerWaveStyle) = AppSettings.setPlayerWaveStyle(value)
        override val playerCardOrder get() = AppSettings.playerCardOrder
        override val hiddenPlayerCards get() = AppSettings.hiddenPlayerCards
        override val playerElasticConfig get() = AppSettings.playerElasticConfig
        override fun setPlayerElasticConfig(value: com.music.bitchord.data.settings.PlayerElasticConfig) = AppSettings.setPlayerElasticConfig(value)
        override val activeTrackWaveform get() = AppSettings.activeTrackWaveform
        override val liveAudioLevel get() = AppSettings.liveAudioLevel
        override val fullscreenArtworkLyricsStyle get() = AppSettings.fullscreenArtworkLyricsStyle
        override val enableBreathingAura get() = AppSettings.enableBreathingAura
        override val landscapeFontScale get() = AppSettings.landscapeFontScale
        override fun setLandscapeFontScale(value: com.music.bitchord.data.settings.LandscapeFontScale) = AppSettings.setLandscapeFontScale(value)
        override val videoQuality get() = AppSettings.videoQuality
        override fun setVideoQuality(value: com.music.bitchord.data.settings.VideoQuality) = AppSettings.setVideoQuality(value)
        override val videoFullBleed get() = AppSettings.videoFullBleed
        override fun setVideoFullBleed(value: Boolean) = AppSettings.setVideoFullBleed(value)
        override val videoFill get() = AppSettings.videoFill
        override fun setVideoFill(value: Boolean) = AppSettings.setVideoFill(value)

        override fun setLastPlayerScreen(value: LastPlayerScreen) = AppSettings.setLastPlayerScreen(value)
        override fun setLyricsOffsetMs(value: Int) = AppSettings.setLyricsOffsetMs(value)
        override fun setFullscreenArtworkLyricsStyle(value: com.music.bitchord.data.settings.FullscreenArtworkLyricsStyle) =
            AppSettings.setFullscreenArtworkLyricsStyle(value)
        override fun requestTrackWaveform(trackId: String, durationMs: Long) {
            AppSettings.onTrackWaveformRequested?.invoke(trackId, durationMs)
        }
        override fun setAnimatedCanvas(value: Boolean) = AppSettings.setAnimatedCanvas(value)
        override fun setFullBleedArtwork(value: Boolean) = AppSettings.setFullBleedArtwork(value)
        override fun setTapArtworkToToggleFullScreen(value: Boolean) = AppSettings.setTapArtworkToToggleFullScreen(value)
        override fun setSmartFadeEnabled(value: Boolean) {
            AppSettings.setActiveSmartFadeEnabled(value)
            if (value) {
                com.music.bitchord.playback.smart.AutomixModelManager.ensureModelsDownloaded(app)
            }
        }
        override val playAlongTuning get() = AppSettings.playAlongTuning
        override val playAlongShowFingerNumbers get() = AppSettings.playAlongShowFingerNumbers
        override val playAlongLeftHanded get() = AppSettings.playAlongLeftHanded
        override val playAlongNeuralModelEnabled get() = AppSettings.playAlongNeuralModelEnabled
        override fun setPlayAlongTuning(value: GuitarTuning) = AppSettings.setPlayAlongTuning(value)
        override fun setPlayAlongShowFingerNumbers(value: Boolean) = AppSettings.setPlayAlongShowFingerNumbers(value)
        override fun setPlayAlongLeftHanded(value: Boolean) = AppSettings.setPlayAlongLeftHanded(value)
        override fun setPlayAlongNeuralModelEnabled(value: Boolean) {
            AppSettings.setPlayAlongNeuralModelEnabled(value)
            if (value && ChordModelManager.resolvedVerifiedModelPath(app) == null) {
                ChordModelManager.ensureDownloadedAsync(app)
            }
        }
    }

    override val chordTimelineSource: ChordTimelineSource by lazy {
        AndroidChordTimelineSource(app)
    }

    override val playAlongNeuralModelSupported: Boolean get() = true

    override val playAlongNeuralModelStatus: StateFlow<PlayAlongNeuralModelStatus> by lazy {
        ChordModelManager.refreshState(app)
        ChordModelManager.state
            .map { it.toPlayerStatus() }
            .stateIn(
                scope = scope,
                started = SharingStarted.Eagerly,
                initialValue = ChordModelManager.state.value.toPlayerStatus(),
            )
    }

    override fun downloadPlayAlongNeuralModel() {
        ChordModelManager.ensureDownloadedAsync(app)
    }

    override val playAlongDebugEnabled: Boolean get() = com.music.bitchord.BuildConfig.DEBUG

    override val audioImportSupported: Boolean get() = onLaunchAudioImportPicker != null

    override fun launchAudioImportPicker(): Boolean {
        val cb = onLaunchAudioImportPicker ?: return false
        main.post { cb() }
        return true
    }

    override fun cachedCanvas(song: Song): CanvasArtwork? = CanvasRepository.cached(song)

    override suspend fun canvasFor(song: Song): CanvasArtwork? = CanvasRepository.canvasFor(song)

    @Composable
    override fun CanvasVideo(spec: CanvasVideoSpec, modifier: Modifier) = AndroidCanvasVideo(spec, modifier)

    override val musicVideoSupported: Boolean get() = true

    override val pipSupported: Boolean
        get() = pipSupportedProvider?.invoke() ?: false

    override val inPictureInPicture: StateFlow<Boolean> get() = pipState.asStateFlow()

    override fun enterPip(): Boolean =
        onEnterPip?.invoke() ?: false

    companion object {
        var onEnterPip: (() -> Boolean)? = null
        var pipSupportedProvider: (() -> Boolean)? = null
        var onLaunchAudioImportPicker: (() -> Unit)? = null
        private val pipState = MutableStateFlow(false)

        fun setInPipMode(active: Boolean) {
            pipState.value = active
        }
    }

    @Composable
    override fun MusicVideo(
        videoId: String,
        fit: Boolean,
        onRenderedChanged: (Boolean) -> Unit,
        modifier: Modifier,
        bottomFade: Float,
    ) = AndroidMusicVideo(videoId, fit, onRenderedChanged, modifier, bottomFade = bottomFade)

    override fun showsMusicVideoPicture(videoId: String): Boolean =
        (!AppSettings.preferMusicOnly.value ||
            MusicVideoEngine.isExplicitVideoOverride(videoId) ||
            com.music.bitchord.data.innertube.StreamResolver.isKnownLive(videoId)) &&
            !MusicVideoEngine.isPictureless(videoId)

    override val musicVideoNoPictureIds: StateFlow<Set<String>>
        get() = MusicVideoEngine.noPictureIds

    override val musicVideoAspect: StateFlow<Float> get() = MusicVideoEngine.aspect

    override val musicVideoQuality: StateFlow<MusicVideoQualityUi> get() = MusicVideoEngine.quality

    override fun setMusicVideoQuality(height: Int?) = MusicVideoEngine.setQuality(height)

    @Composable
    override fun rememberRemoteArtworkUrl(song: Song?): String? =
        com.music.bitchord.ui.components.rememberRemoteArtworkUrl(song)

    // Lazy, all three: the player is not the first thing the process does, and
    // none of these objects should be woken for a launch that never opens it.
    override val volume: SystemVolume by lazy { CastAwareVolume(MusicStreamVolume(app, scope), scope) }

    @Composable
    override fun rememberAudioOutputs(): List<AudioOutputDevice> {
        val outputs = rememberAndroidAudioOutputs()
        val cast by CastController.state.collectAsStateWithLifecycle()
        // While a receiver is the speaker no output of this phone is the one
        // playing, so none of them is lit; the Cast row is.
        return if (cast.casting) outputs.map { it.copy(isActive = false) } else outputs
    }

    @Composable
    override fun rememberOutputPicker(onOpen: () -> Unit): () -> Unit = rememberAndroidOutputPicker(onOpen)

    override fun selectAudioOutput(id: Int?) {
        // Picking an output of this phone is picking this phone: the receiver
        // is let go of, and the music carries on here if it was playing.
        if (CastController.state.value.casting) CastController.disconnect(resumeHere = true)
        AudioRouting.select(id)
    }

    override val playbackSpeed: StateFlow<Float> get() = AppSettings.spokenPlaybackSpeed

    override fun setPlaybackSpeed(speed: Float) {
        AppSettings.setSpokenPlaybackSpeed(speed)
    }

    override val podcastVideoEnabled: StateFlow<Boolean> get() = AppSettings.podcastVideoEnabled

    override fun setPodcastVideoEnabled(enabled: Boolean) {
        AppSettings.setPodcastVideoEnabled(enabled)
    }

    override val episodePlayedPercent: StateFlow<Map<String, Int>>
        get() = com.music.bitchord.data.podcasts.EpisodeProgress.played

    override val episodePositionMs: StateFlow<Map<String, Long>>
        get() = com.music.bitchord.data.podcasts.EpisodeProgress.positions

    override val outputFormat: StateFlow<OutputFormatUi> by lazy {
        AudioOutputStatus.current
            .map { it.toOutputFormat() }
            .stateIn(scope, SharingStarted.Eagerly, AudioOutputStatus.current.value.toOutputFormat())
    }

    override val party: StateFlow<PartyUi> by lazy {
        ListenTogether.state
            .map { it.toPartyUi() }
            .stateIn(scope, SharingStarted.Eagerly, ListenTogether.state.value.toPartyUi())
    }

    override suspend fun translateLyrics(
        trackId: String,
        lines: List<LyricLine>,
        targetLanguageTag: String,
    ): LyricsTranslationResult =
        when (val result = LyricsTranslation.translate(trackId, lines, targetLanguageTag)) {
            is LyricsTranslation.Result.Translated -> LyricsTranslationResult.Translated(result.lines)
            is LyricsTranslation.Result.SameLanguage -> LyricsTranslationResult.SameLanguage(result.language)
            LyricsTranslation.Result.Unavailable -> LyricsTranslationResult.Unavailable
        }

    override suspend fun romanizeLyrics(
        trackId: String,
        lines: List<LyricLine>,
        targetLanguageTag: String,
    ): LyricsRomanizationResult =
        when (val result = LyricsTranslation.romanize(trackId, lines, targetLanguageTag)) {
            is LyricsTranslation.RomanizationResult.Romanized -> LyricsRomanizationResult.Romanized(result.lines)
            LyricsTranslation.RomanizationResult.AlreadyRomanized -> LyricsRomanizationResult.AlreadyRomanized
            LyricsTranslation.RomanizationResult.Unavailable -> LyricsRomanizationResult.Unavailable
        }

    override fun showMessage(message: String) {
        main.post { Toast.makeText(app, message, Toast.LENGTH_SHORT).show() }
    }

    override val castState: StateFlow<CastUi> by lazy {
        CastController.ensureStarted(app)
        CastController.state
            .map { CastUi(supported = it.supported, connectedName = it.connectedName, connecting = it.connecting) }
            .stateIn(scope, SharingStarted.Eagerly, CastUi())
    }

    @Composable
    override fun CastDialog(hazeState: HazeState, onDismiss: () -> Unit, accentColor: Color?) =
        com.music.bitchord.ui.components.CastDialog(
            hazeState = hazeState,
            onDismiss = onDismiss,
            accentColor = accentColor,
        )

    @Composable
    override fun AudioPipelineDialog(hazeState: HazeState, isPlaying: Boolean, onDismiss: () -> Unit, accentColor: Color?) =
        com.music.bitchord.ui.components.AudioPipelineDialog(
            hazeState = hazeState,
            onDismiss = onDismiss,
            isPlaying = isPlaying,
            accentColor = accentColor,
        )

    @Composable
    override fun rememberSleepTimerUi(): SleepTimerUi {
        val status = sleepTimerStatus()
        return SleepTimerUi(active = status != null, label = status)
    }

    @Composable
    override fun SleepTimerSheet(hazeState: HazeState, accentColor: Color?, onDismiss: () -> Unit) {
        val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
        val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
        val animationSpeed by AppSettings.playerAnimationSpeed.collectAsStateWithLifecycle()
        val effectiveAccent = accentColor ?: MaterialTheme.colorScheme.primary
        val palette = remember(effectiveAccent) {
            ArtworkPalette(
                background = Color.Transparent,
                wash = Color.White.copy(alpha = 0.08f),
                elevated = Color.White.copy(alpha = 0.14f),
                accent = effectiveAccent,
                onBackground = Color.White,
                onBackgroundVariant = Color.White.copy(alpha = 0.70f),
                divider = Color.White.copy(alpha = 0.12f),
            )
        }

        val scope = rememberCoroutineScope()
        val density = LocalDensity.current
        val slideOffsetPx = with(density) { 40.dp.toPx() }
        val enterProgress = remember { Animatable(0f) }
        var dismissing by remember { mutableStateOf(false) }
        val speed = animationSpeed.coerceIn(0.5f, 2.0f)

        LaunchedEffect(Unit) {
            if (reduceAnimation) {
                enterProgress.snapTo(1f)
            } else {
                enterProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = 0.86f,
                        stiffness = 460f * speed * speed,
                    ),
                )
            }
        }

        val requestDismiss: () -> Unit = {
            if (!dismissing) {
                dismissing = true
                if (reduceAnimation) {
                    onDismiss()
                } else {
                    scope.launch {
                        val outDuration = (200f / speed).roundToInt().coerceIn(80, 340)
                        enterProgress.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = outDuration, easing = DreamyEaseOutEasing),
                        )
                        onDismiss()
                    }
                }
            }
        }

        BackHandler(enabled = true, onBack = requestDismiss)

        val p = enterProgress.value.coerceIn(0f, 1f)
        val sheetShape = RoundedCornerShape(30.dp)
        val surfaceModifier = playerModalSurfaceModifier(
            shape = sheetShape,
            hazeState = hazeState,
            accentColor = effectiveAccent,
            reduceDynamicBlur = reduceDynamicBlur,
            freezeGeometry = { dismissing || enterProgress.isRunning },
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .containSheetGestures()
                .background(Color.Black.copy(alpha = 0.44f * p))
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = requestDismiss,
                ),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 400.dp)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 12.dp)
                    .heightIn(max = 560.dp)
                    .graphicsLayer {
                        alpha = p
                        if (!reduceAnimation) {
                            translationY = (1f - p) * slideOffsetPx
                            val s = lerp(0.95f, 1f, p)
                            scaleX = s
                            scaleY = s
                        }
                    }
                    .elasticMenuTouch(enabled = !reduceAnimation)
                    .shadow(
                        elevation = 24.dp,
                        shape = sheetShape,
                        ambientColor = Color.Black.copy(alpha = 0.35f),
                        spotColor = Color.Black.copy(alpha = 0.35f),
                    )
                    .then(surfaceModifier)
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        onClick = {},
                    )
                    .padding(top = 10.dp, bottom = 6.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .padding(bottom = 8.dp)
                        .size(width = 36.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.28f)),
                )
                CompositionLocalProvider(LocalActionRowStyle provides ActionRowStyle.Sheet) {
                    SleepTimerPicker(palette = palette, onBack = requestDismiss)
                }
            }
        }
    }

    // The phone is the platform that can turn picked lyrics into a picture: a
    // bitmap, a canvas, the gallery and the chooser are all Android's here. The
    // desktop has no answer to it, so it never sees the pick mode at all.
    override val lyricsShareAvailable: Boolean get() = true

    @Composable
    override fun LyricsShareSheet(
        hazeState: HazeState,
        request: LyricsShareRequest,
        onDismiss: () -> Unit,
    ) = AndroidLyricsShareSheet(hazeState = hazeState, request = request, onDismiss = onDismiss)

    @Composable
    override fun ProvidePlayerOverlayBackdrop(
        overlayActive: Boolean,
        isPlaying: Boolean,
        liveCanvasVisible: Boolean,
        trackKey: String,
        content: @Composable (backdropSourceModifier: Modifier) -> Unit,
    ) {
        val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
        val effectiveStyle = rememberEffectiveNowPlayingSurfaceStyle()
        val captureEnabled = effectiveStyle != SurfaceStyle.SOLID &&
            effectiveStyle != SurfaceStyle.OG_CHORDPLAY &&
            !reduceDynamicBlur &&
            isGlassSupported()
        val binding = rememberPacedPlayerBackdropBinding(
            overlayOpen = overlayActive,
            reduceDynamicBlur = reduceDynamicBlur,
            liveCanvasVisible = liveCanvasVisible,
            isPlaying = isPlaying,
            trackKey = trackKey,
            releaseDelayMs = PLAYER_OVERLAY_STILL_RELEASE_MS,
            captureEnabled = captureEnabled,
        )
        CompositionLocalProvider(
            LocalPlayerOverlayBackdrop provides if (captureEnabled) binding.backdrop else null,
        ) {
            content(binding.sourceModifier)
        }
    }

    @Composable
    override fun ProvidePlayerControlBackdrop(
        isPlaying: Boolean,
        liveCanvasVisible: Boolean,
        trackKey: String,
        content: @Composable (controlBackdropSourceModifier: Modifier) -> Unit,
    ) {
        val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
        val effectiveStyle = rememberEffectiveNowPlayingSurfaceStyle()
        val captureEnabled = effectiveStyle != SurfaceStyle.SOLID &&
            effectiveStyle != SurfaceStyle.OG_CHORDPLAY &&
            !reduceDynamicBlur &&
            isGlassSupported()
        val controlBackdrop = rememberLayerBackdrop()
        CompositionLocalProvider(
            LocalPlayerControlBackdrop provides if (captureEnabled) controlBackdrop else null,
        ) {
            content(if (captureEnabled) Modifier.layerBackdrop(controlBackdrop) else Modifier)
        }
    }

    @Composable
    override fun resolvePlayerModalGlassModifier(
        shape: CornerBasedShape,
        accentColor: Color?,
        freezeGeometry: () -> Boolean,
    ): Modifier? = rememberPlayerLiquidGlassSurfaceModifier(
        shape = shape,
        accentColor = accentColor,
        freezeGeometry = freezeGeometry,
    )

    @Composable
    override fun resolvePlayerControlGlassModifier(
        shape: CornerBasedShape,
        accentColor: Color?,
        showBorder: Boolean,
        active: Boolean,
        isHeroControl: Boolean,
        isContainer: Boolean,
        isTopBar: Boolean,
    ): Modifier? = rememberPlayerControlLiquidGlassModifier(
        shape = shape,
        accentColor = accentColor,
        showBorder = showBorder,
        active = active,
        isHeroControl = isHeroControl,
        isContainer = isContainer,
        isTopBar = isTopBar,
    )

    @Composable
    override fun resolvePlayerCardGlassModifier(
        shape: CornerBasedShape,
        accentColor: Color?,
        freezeGeometry: () -> Boolean,
    ): Modifier? = rememberPlayerCardSurfaceModifier(
        shape = shape,
        accentColor = accentColor,
        freezeGeometry = freezeGeometry,
    )
}

private const val PLAYER_OVERLAY_STILL_RELEASE_MS = 400L

private fun AudioOutputStatus.Snapshot.toOutputFormat(): OutputFormatUi {
    val encoding = AudioOutputStatus.encodingLabel(this)
    val rate = actualSampleRateHz?.takeIf { it > 0 }
    val summary = if (rate == null) {
        encoding
    } else {
        "$encoding · ${"%.1f".format(Locale.ROOT, rate / 1000f).removeSuffix(".0")} kHz"
    }
    // What the route is *capable* of, read off the negotiated AudioTrack.
    val carriesHiRes = when (actualEncoding) {
        AudioFormat.ENCODING_PCM_24BIT_PACKED,
        AudioFormat.ENCODING_PCM_32BIT,
        AudioFormat.ENCODING_PCM_FLOAT,
        -> true
        else -> (actualSampleRateHz ?: 0) > 48_000
    }
    return OutputFormatUi(summary = summary, carriesHiRes = carriesHiRes)
}

private fun ListenTogether.State.toPartyUi() = PartyUi(
    inParty = inParty,
    controlsLocked = controlsLocked,
    members = members,
    you = you,
    code = code,
)

/**
 * The volume bar's level: the receiver's while the music is on one, the music
 * stream's otherwise. The two are different numbers on different devices, and
 * the bar must never show one while moving the other.
 */
private class CastAwareVolume(
    private val system: SystemVolume,
    scope: CoroutineScope,
) : SystemVolume {
    override val level: StateFlow<Float> = combine(
        system.level,
        CastController.volume,
        CastController.state.map { it.casting },
    ) { phone, receiver, casting -> if (casting) receiver else phone }
        .stateIn(scope, SharingStarted.Eagerly, system.level.value)

    override fun set(level: Float) {
        if (CastController.state.value.casting) CastController.setVolume(level) else system.set(level)
    }

    override fun refresh() = system.refresh()
}

/**
 * The music stream's volume. Hardware keys and the system panel change it
 * behind the app's back, so Settings is watched and the level follows.
 */
private class MusicStreamVolume(context: Context, scope: CoroutineScope) : SystemVolume {
    private val manager = context.getSystemService(AudioManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private data class FineSetting(val target: LocalVolumeTarget, val routeId: Int?)
    private var fineSetting: FineSetting? = null
    private val _level = MutableStateFlow(readIndex().toFloat() / max())
    override val level: StateFlow<Float> = _level.asStateFlow()

    init {
        context.contentResolver.registerContentObserver(
            Settings.System.CONTENT_URI,
            true,
            object : ContentObserver(main) {
                override fun onChange(selfChange: Boolean) = refresh()
            },
        )
        manager?.registerAudioDeviceCallback(object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) = refresh()
            override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = refresh()
        }, main)
        scope.launch(Dispatchers.Main.immediate) {
            AudioRouting.selectedId.collect { refresh() }
        }
    }

    private fun max() = manager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
    private fun readIndex() = manager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0

    private fun route() = manager?.let { audio ->
        AudioRouting.activeOf(audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS), AudioRouting.selectedId.value)
    }

    override fun set(level: Float) {
        val audio = manager ?: return
        if (audio.isVolumeFixed) return
        val route = route()
        val supportsFine = route?.let { AudioRouting.kindOf(it.type) } in setOf(
            AudioRouting.Kind.PHONE, AudioRouting.Kind.BLUETOOTH, AudioRouting.Kind.WIRED,
        )
        val target = localVolumeTarget(
            level, max(), supportsFine,
            min = if (Build.VERSION.SDK_INT >= 28) audio.getStreamMinVolume(AudioManager.STREAM_MUSIC) else 0,
        ) { index ->
            if (Build.VERSION.SDK_INT >= 28 && route != null) {
                runCatching { audio.getStreamVolumeDb(AudioManager.STREAM_MUSIC, index, route.type) }.getOrNull()
            } else null
        }
        val previousIndex = readIndex()
        if (supportsFine) {
            fineSetting = FineSetting(target, route?.id)
            LocalPlaybackVolume.gain = minOf(LocalPlaybackVolume.gain, target.gain)
        } else {
            clearFineSetting()
        }
        if (previousIndex != target.index) {
            runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, target.index, 0) }
        }
        refresh()
    }

    override fun refresh() {
        val index = readIndex()
        val fine = fineSetting?.takeIf { it.target.index == index && it.routeId == route()?.id }
        if (fine == null) clearFineSetting() else LocalPlaybackVolume.gain = fine.target.gain
        _level.value = fine?.target?.displayed ?: index.toFloat() / max()
    }

    private fun clearFineSetting() {
        fineSetting = null
        LocalPlaybackVolume.gain = 1f
    }
}

private fun ChordModelState.toPlayerStatus(): PlayAlongNeuralModelStatus = when (this) {
    ChordModelState.NotDownloaded -> PlayAlongNeuralModelStatus.NotDownloaded
    is ChordModelState.Downloading -> PlayAlongNeuralModelStatus.Downloading(progress)
    ChordModelState.Verifying -> PlayAlongNeuralModelStatus.Verifying
    is ChordModelState.Ready -> PlayAlongNeuralModelStatus.Ready(sizeBytes)
    is ChordModelState.Error -> PlayAlongNeuralModelStatus.Error(message)
}
