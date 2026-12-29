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

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntSize
import com.music.bitchord.data.canvas.CanvasArtwork
import com.music.bitchord.data.listentogether.PartyMember
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsSource
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.playalong.ChordTimelineSource
import com.music.bitchord.data.playalong.GuitarTuning
import com.music.bitchord.data.playalong.PreviewChordTimelineSource
import com.music.bitchord.data.settings.AppDesignStyle
import com.music.bitchord.data.settings.CanvasProvider
import com.music.bitchord.data.settings.CoverAnimationMode
import com.music.bitchord.data.settings.AudioQuality
import com.music.bitchord.data.settings.AutomixPerformanceMode
import com.music.bitchord.data.settings.FullscreenArtworkLyricsStyle
import com.music.bitchord.data.settings.OneUiProgressVariant
import com.music.bitchord.data.settings.PlayerLayoutMode
import com.music.bitchord.data.settings.PlayerOptionsStyle
import com.music.bitchord.data.settings.ProgressBarStyle
import com.music.bitchord.data.settings.LastPlayerScreen
import com.music.bitchord.data.settings.PlayerWaveStyle
import com.music.bitchord.data.settings.SmartAnalysis
import com.music.bitchord.data.settings.TrackAudioWaveform
import com.music.bitchord.data.settings.MixBlend
import com.music.bitchord.data.settings.TransitionWindow
import com.music.bitchord.data.settings.VideoQuality
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private val noCoverChange = MutableStateFlow<CoverTrackChange?>(null)
private val defaultCoverAnimation = MutableStateFlow(CoverAnimationMode.NONE)
private val defaultCanvasProviderOrder = MutableStateFlow(CanvasProvider.defaultOrder)
private val defaultDisabledCanvasProviders = MutableStateFlow<Set<CanvasProvider>>(emptySet())
private val emptySpotifySpdcToken = MutableStateFlow("")

/**
 * Everything the player takes from the application it is drawn in.
 *
 * The player itself — its layout, its gestures, its animations, the lyric sheet
 * and the queue — is one piece of code for the phone and the desktop alike.
 * What differs is underneath it: where settings are kept, how a looping clip is
 * decoded, what an audio output is, which party this device is in. Each
 * application answers those once, here, and installs its answer with
 * [PlayerPlatform.install] before the player is first drawn.
 */
interface PlayerHost {
    val coverTrackChange: StateFlow<CoverTrackChange?> get() = noCoverChange
    val automixStudio: AutomixStudio? get() = null
    val settings: PlayerSettingsSource

    /** A Canvas already settled for [song], without a lookup. */
    fun cachedCanvas(song: Song): CanvasArtwork?

    /** Looks a Canvas up for [song]; null is the normal answer. */
    suspend fun canvasFor(song: Song): CanvasArtwork?

    /** The looping clip over the cover, decoded however this platform decodes video. */
    @Composable
    fun CanvasVideo(spec: CanvasVideoSpec, modifier: Modifier)

    /**
     * Whether this platform shows a music video's picture over the playing
     * audio. False keeps every video surface out of the player altogether.
     */
    val musicVideoSupported: Boolean get() = false

    /** Whether this platform supports Picture-in-Picture. */
    /** Whether this platform supports Picture-in-Picture for music videos. */
    val pipSupported: Boolean get() = false

    /** Whether the host window is currently presented in Picture-in-Picture mode. */
    val inPictureInPicture: StateFlow<Boolean> get() = NotInPictureInPicture

    /** Enters Picture-in-Picture mode for music video. Returns true if successful. */
    fun enterPip(): Boolean = false

    /**
     * The playing music video's picture, fitted into these bounds ([fit]) or
     * cropped to fill them. Draws nothing until a frame of [videoId] has
     * landed, reported through [onRenderedChanged], so the caller keeps its
     * still artwork under it until then.
     */
    @Composable
    fun MusicVideo(
        videoId: String,
        fit: Boolean,
        onRenderedChanged: (Boolean) -> Unit,
        modifier: Modifier,
        bottomFade: Float,
    ) = Unit

    /** Whether [videoId] shows its picture, rather than playing as audio by the listener's choice. */
    fun showsMusicVideoPicture(videoId: String): Boolean = true

    /** Videos known to have no playable picture in this session (reactive for UI fallback). */
    val musicVideoNoPictureIds: StateFlow<Set<String>> get() = EmptyStringSet

    /** The playing music video's width over its height. */
    val musicVideoAspect: StateFlow<Float> get() = DefaultVideoAspect

    /** The heights the playing music video offers, and which one is held. */
    val musicVideoQuality: StateFlow<MusicVideoQualityUi> get() = NoVideoQuality

    /** Holds the picture at [height] from now on, or lets it choose with null. Remembered. */
    fun setMusicVideoQuality(height: Int?) = Unit

    /**
     * Artwork for [song], resolving covers that live inside a remote file
     * (WebDAV, SMB) where the platform can. Returns [Song.thumbnailUrl] otherwise.
     */
    @Composable
    fun rememberRemoteArtworkUrl(song: Song?): String?

    /** The system output level the player's volume bar drives, if it drives one. */
    val volume: SystemVolume

    /** The outputs the output drawer lists, the active one marked. */
    @Composable
    fun rememberAudioOutputs(): List<AudioOutputDevice>

    /**
     * Wraps opening the output drawer in whatever it needs first — on Android,
     * the Bluetooth permission that lets it name headphones.
     */
    @Composable
    fun rememberOutputPicker(onOpen: () -> Unit): () -> Unit

    fun selectAudioOutput(id: Int?)

    /** The negotiated output format, as the pipeline row and the hi-res shine read it. */
    val outputFormat: StateFlow<OutputFormatUi>

    /** The Listen Together party this device is in, as the player draws it. */
    val party: StateFlow<PartyUi>

    suspend fun translateLyrics(
        trackId: String,
        lines: List<LyricLine>,
        targetLanguageTag: String,
    ): LyricsTranslationResult

    suspend fun romanizeLyrics(
        trackId: String,
        lines: List<LyricLine>,
        targetLanguageTag: String,
    ): LyricsRomanizationResult

    /** A short, non-blocking notice — a Toast on the phone. */
    fun showMessage(message: String)

    /** The full signal-chain readout, opened from the output drawer. */
    @Composable
    fun AudioPipelineDialog(hazeState: HazeState, isPlaying: Boolean, onDismiss: () -> Unit, accentColor: Color? = null)

    /** Live sleep timer status for player chrome (pill strip, headers). */
    @Composable
    fun rememberSleepTimerUi(): SleepTimerUi = SleepTimerUi()

    /** The sleep timer picker sheet (presets, end-of-track, custom slider). */
    @Composable
    fun SleepTimerSheet(hazeState: HazeState, accentColor: Color?, onDismiss: () -> Unit) = Unit

    /** Casting to a network receiver. Absent, and so never drawn, where the platform has none. */
    val castState: StateFlow<CastUi> get() = NoCast

    /** The device picker the output drawer's Cast row opens, in the pipeline dialog's card. */
    @Composable
    fun CastDialog(hazeState: HazeState, onDismiss: () -> Unit, accentColor: Color?)

    /**
     * Whether lines can be put on a share card here. False hides the pick mode
     * altogether rather than offering a mode with nowhere to put its result.
     */
    val lyricsShareAvailable: Boolean get() = false

    /**
     * The picked lines, drawn as a picture this platform can write out and send.
     * Absent, and so never called, where [lyricsShareAvailable] is false.
     */
    @Composable
    fun LyricsShareSheet(hazeState: HazeState, request: LyricsShareRequest, onDismiss: () -> Unit) = Unit

    /**
     * Provides a performance-paced backdrop source modifier for the player content
     * behind modal overlays (Audio options, Audio Pipeline, etc.) so overlays sample
     * only the layer underneath them.
     */
    @Composable
    fun ProvidePlayerOverlayBackdrop(
        overlayActive: Boolean,
        isPlaying: Boolean,
        liveCanvasVisible: Boolean,
        trackKey: String,
        content: @Composable (backdropSourceModifier: Modifier) -> Unit,
    ) {
        content(Modifier)
    }

    /**
     * Captures the player backdrop layer alone (mesh/artwork/video/canvas) so
     * always-visible player controls can perform optical Liquid Glass lens
     * refraction against the live artwork without recursive self-capture.
     */
    @Composable
    fun ProvidePlayerControlBackdrop(
        isPlaying: Boolean,
        liveCanvasVisible: Boolean,
        trackKey: String,
        content: @Composable (controlBackdropSourceModifier: Modifier) -> Unit,
    ) {
        content(Modifier)
    }

    /**
     * Non-default-parameter implementation hook for [playerModalGlassModifier].
     *
     * Kept free of default parameter values because `@Composable` interface
     * methods with both default parameters and a default body (`= null`) can
     * be constant-folded to `null` by R8 through Compose's generated
     * `$ComposeDefaultImpls.*$default` bridge.
     */
    @Composable
    fun resolvePlayerModalGlassModifier(
        shape: CornerBasedShape,
        accentColor: Color?,
        freezeGeometry: () -> Boolean,
    ): Modifier? = null

    /**
     * Non-default-parameter implementation hook for [playerControlGlassModifier].
     */
    @Composable
    fun resolvePlayerControlGlassModifier(
        shape: CornerBasedShape,
        accentColor: Color?,
        showBorder: Boolean,
        active: Boolean,
        isHeroControl: Boolean,
        isContainer: Boolean,
        isTopBar: Boolean,
    ): Modifier? = null

    /**
     * Non-default-parameter implementation hook for [playerCardGlassModifier].
     */
    @Composable
    fun resolvePlayerCardGlassModifier(
        shape: CornerBasedShape,
        accentColor: Color?,
        freezeGeometry: () -> Boolean,
    ): Modifier? = null

    /** Spoken-word (podcast & audiobook) playback speed multiplier. */
    val playbackSpeed: StateFlow<Float> get() = DefaultPlaybackSpeed

    /** Updates spoken-word playback speed multiplier. */
    fun setPlaybackSpeed(speed: Float) = Unit

    /** Whether video stream mode is enabled for podcast episodes (vs calm artwork). */
    val podcastVideoEnabled: StateFlow<Boolean> get() = DefaultPodcastVideoDisabled

    /** Updates podcast episode video toggle state. */
    fun setPodcastVideoEnabled(enabled: Boolean) = Unit

    /** On-device episode played percentage per videoId (0..100). */
    val episodePlayedPercent: StateFlow<Map<String, Int>> get() = DefaultEmptyEpisodePlayed

    /** On-device episode saved playback position in ms per videoId. */
    val episodePositionMs: StateFlow<Map<String, Long>> get() = DefaultEmptyEpisodePositions

    /** Pluggable source of playback-synchronized Play Along chord timelines (ADR-0002). */
    val chordTimelineSource: ChordTimelineSource get() = DefaultChordTimelineSource

    /** Whether debug-only Play Along preview state controls should be shown. */
    val playAlongDebugEnabled: Boolean get() = false

    /** Whether this platform supports launching a local audio file picker for Play Along import. */
    val audioImportSupported: Boolean get() = false

    /** Launches the platform local audio file picker for Play Along import; returns true if supported. */
    fun launchAudioImportPicker(): Boolean = false

    /** Whether on-demand Stage B neural chord detection weights are supported on this platform. */
    val playAlongNeuralModelSupported: Boolean get() = false

    /** Live download, SHA-256 verification, and readiness state for the Stage B neural chord model. */
    val playAlongNeuralModelStatus: StateFlow<PlayAlongNeuralModelStatus> get() = DefaultPlayAlongNeuralModelStatus

    /** Starts an asynchronous download + verification of the Stage B neural chord model. */
    fun downloadPlayAlongNeuralModel() = Unit
}

/** Platform-agnostic status for the on-demand downloadable Stage B neural chord model. */
sealed interface PlayAlongNeuralModelStatus {
    data object NotDownloaded : PlayAlongNeuralModelStatus
    data class Downloading(val progress: Float) : PlayAlongNeuralModelStatus
    data object Verifying : PlayAlongNeuralModelStatus
    data class Ready(val sizeBytes: Long) : PlayAlongNeuralModelStatus
    data class Error(val message: String) : PlayAlongNeuralModelStatus
}

private val DefaultChordTimelineSource: ChordTimelineSource = PreviewChordTimelineSource()
private val DefaultPlayAlongNeuralModelStatus: StateFlow<PlayAlongNeuralModelStatus> =
    MutableStateFlow(PlayAlongNeuralModelStatus.NotDownloaded)

private val DefaultPlaybackSpeed = MutableStateFlow(1.0f)
private val DefaultPodcastVideoDisabled = MutableStateFlow(false)
private val DefaultEmptyEpisodePlayed = MutableStateFlow<Map<String, Int>>(emptyMap())
private val DefaultEmptyEpisodePositions = MutableStateFlow<Map<String, Long>>(emptyMap())

private val NoCast = MutableStateFlow(CastUi())
private val NotInPictureInPicture = MutableStateFlow(false)

/** What the output drawer needs to know about casting to draw its row. */
data class CastUi(
    /** Whether this device can cast at all. False hides the row. */
    val supported: Boolean = false,
    /** The receiver the music is on now, or null when it is on this device. */
    val connectedName: String? = null,
    val connecting: Boolean = false,
)

/** Where the installed [PlayerHost] lives. */
object PlayerPlatform {
    @Volatile
    private var installed: PlayerHost? = null

    val host: PlayerHost
        get() = installed ?: error("PlayerPlatform.install() was never called")

    fun install(host: PlayerHost) {
        installed = host
    }
}

/**
 * Returns a Liquid Glass modal surface modifier when Liquid Glass is active
 * and dynamic blur is permitted, or `null` to fall back to Haze/solid tinting.
 */
@Composable
fun PlayerHost.playerModalGlassModifier(
    shape: CornerBasedShape,
    accentColor: Color?,
    freezeGeometry: () -> Boolean = { false },
): Modifier? = resolvePlayerModalGlassModifier(
    shape = shape,
    accentColor = accentColor,
    freezeGeometry = freezeGeometry,
)

/**
 * Returns a lightweight Liquid Glass modifier for always-visible player controls
 * (top bar buttons, bottom quality pill, action pill) when Liquid Glass is enabled,
 * or `null` when disabled or unsupported.
 */
@Composable
fun PlayerHost.playerControlGlassModifier(
    shape: CornerBasedShape,
    accentColor: Color? = null,
    showBorder: Boolean = true,
    active: Boolean = false,
    isHeroControl: Boolean = false,
    isContainer: Boolean = false,
    isTopBar: Boolean = false,
): Modifier? = resolvePlayerControlGlassModifier(
    shape = shape,
    accentColor = accentColor,
    showBorder = showBorder,
    active = active,
    isHeroControl = isHeroControl,
    isContainer = isContainer,
    isTopBar = isTopBar,
)

/**
 * Returns a 4-style surface modifier for large swappable Player cards
 * (`PortraitLyricsCard`, `PlayAlongCard`, `PortraitArtistCard`, `PortraitSongInfoCard`),
 * or `null` when unavailable (e.g. Desktop JVM) so callers fall back to Haze/opaque styling.
 */
@Composable
fun PlayerHost.playerCardGlassModifier(
    shape: CornerBasedShape,
    accentColor: Color? = null,
    freezeGeometry: () -> Boolean = { false },
): Modifier? = resolvePlayerCardGlassModifier(
    shape = shape,
    accentColor = accentColor,
    freezeGeometry = freezeGeometry,
)

/** Frozen color + artwork preset applied to the Now Playing screen when Preserve Style / Saved Presets are active. */
data class PlayerColorPreset(
    val primaryHex: Long,
    val secondaryHex: Long,
    val backgroundHex: Long,
    val surfaceHex: Long,
    val artworkUrl: String? = null,
)

private val EMPTY_PLAYER_PRESET: StateFlow<PlayerColorPreset?> = MutableStateFlow(null)

/** The settings the player reads, named and typed as the phone's AppSettings has them. */
interface PlayerSettingsSource {
    val activePlayerPreset: StateFlow<PlayerColorPreset?> get() = EMPTY_PLAYER_PRESET
    val coverAnimation: StateFlow<CoverAnimationMode> get() = defaultCoverAnimation
    val animatedCanvas: StateFlow<Boolean>
    val audioQualityCellular: StateFlow<AudioQuality>
    val audioQualityWifi: StateFlow<AudioQuality>
    val canvasOverCellular: StateFlow<Boolean>
    val fullBleedArtwork: StateFlow<Boolean>
    val hideSongStatus: StateFlow<Boolean>
    val hideLyricsPreview: StateFlow<Boolean> get() = MutableStateFlow(false)
    val hideVolumeBar: StateFlow<Boolean>
    val lastPlayerScreen: StateFlow<LastPlayerScreen>
    val legacyMeshGradient: StateFlow<Boolean>
    val liveBlur: StateFlow<Boolean> get() = MutableStateFlow(false)
    val lyricsBlur: StateFlow<Boolean>
    val lyricsOffsetMs: StateFlow<Int>
    val lyricsSourceOrder: StateFlow<List<LyricsSource>>
    val meteredConnection: StateFlow<Boolean?>
    val preferUsbDac: StateFlow<Boolean>
    val prioritizeSpotifyCanvas: StateFlow<Boolean>
    val canvasProviderOrder: StateFlow<List<CanvasProvider>> get() = defaultCanvasProviderOrder
    val disabledCanvasProviders: StateFlow<Set<CanvasProvider>> get() = defaultDisabledCanvasProviders
    val spotifySpdcToken: StateFlow<String> get() = emptySpotifySpdcToken
    val reduceAnimation: StateFlow<Boolean>
    val disableInfiniteLoops: StateFlow<Boolean> get() = reduceAnimation
    val idleAnimationFrameMs: StateFlow<Long> get() = ZERO_IDLE_FRAME_MS
    val playerAnimationSpeed: StateFlow<Float> get() = DEFAULT_PLAYER_ANIMATION_SPEED
    val reduceDynamicBlur: StateFlow<Boolean>
    val liquidGlass: StateFlow<Boolean> get() = DEFAULT_LIQUID_GLASS
    val opticalGlassV3: StateFlow<Boolean> get() = DEFAULT_OPTICAL_GLASS_V3
    val solidSurface: StateFlow<Boolean> get() = DEFAULT_SOLID_SURFACE
    val liquidGlassIntensity: StateFlow<Float> get() = DEFAULT_LIQUID_GLASS_INTENSITY
    val frostBlurIntensity: StateFlow<Float> get() = DEFAULT_FROST_BLUR_INTENSITY
    val extraLowVolume: StateFlow<Boolean> get() = DEFAULT_EXTRA_LOW_VOLUME
    val showNerdStats: StateFlow<Boolean>
    val smartAnalysis: StateFlow<SmartAnalysis>
    val smartFadeEnabled: StateFlow<Boolean>
    val automixPerformance: StateFlow<AutomixPerformanceMode>? get() = null
    val automixTempoMatching: StateFlow<Boolean>? get() = null
    /** True only while an analysed Automix transition is audibly mixing two tracks. */
    val smartMixInProgress: StateFlow<Boolean>
    /** The Automix blend in flight, for the scrubber's beat glow; null between blends. */
    val smartMixBlend: StateFlow<MixBlend?>
    val smartTransitionWindow: StateFlow<TransitionWindow?>
    val spotifyCanvasAutoHide: StateFlow<Boolean>
    val syncedLyrics: StateFlow<Boolean>
    val translationLanguage: StateFlow<String>
    val versionAlignmentInProgress: StateFlow<Boolean>
    val appDesignStyle: StateFlow<AppDesignStyle>
    val playerLayoutMode: StateFlow<PlayerLayoutMode>
    val playerOptionsStyle: StateFlow<PlayerOptionsStyle> get() = DEFAULT_PLAYER_OPTIONS_STYLE
    val playerInterfaceStyle: StateFlow<com.music.bitchord.data.settings.PlayerInterfaceStyle> get() = MutableStateFlow(com.music.bitchord.data.settings.PlayerInterfaceStyle.WAVEPLAY)
    val playerWaveStyle: StateFlow<PlayerWaveStyle> get() = DEFAULT_PLAYER_WAVE_STYLE
    val progressBarStyle: StateFlow<ProgressBarStyle> get() = DEFAULT_PROGRESS_BAR_STYLE
    val squiggleFrequency: StateFlow<Float> get() = DEFAULT_SQUIGGLE_FREQUENCY
    val squiggleAmplitude: StateFlow<Float> get() = DEFAULT_SQUIGGLE_AMPLITUDE
    val squiggleStrokeWidthDp: StateFlow<Float> get() = DEFAULT_SQUIGGLE_STROKE_WIDTH_DP
    val squiggleSpeed: StateFlow<Float> get() = DEFAULT_SQUIGGLE_SPEED
    val silkStrandsStrokeWidthDp: StateFlow<Float> get() = DEFAULT_SILK_STRANDS_STROKE_WIDTH_DP
    val neonWaveStrokeWidthDp: StateFlow<Float> get() = DEFAULT_NEON_WAVE_STROKE_WIDTH_DP
    val oneUiWaveHeight: StateFlow<Float> get() = DEFAULT_ONE_UI_WAVE_HEIGHT
    val oneUiWaveSpeed: StateFlow<Float> get() = DEFAULT_ONE_UI_WAVE_SPEED
    val oneUiProgressVariant: StateFlow<OneUiProgressVariant> get() = DEFAULT_ONE_UI_PROGRESS_VARIANT
    val playerElasticConfig: StateFlow<com.music.bitchord.data.settings.PlayerElasticConfig> get() = DEFAULT_PLAYER_ELASTIC_CONFIG
    val activeTrackWaveform: StateFlow<TrackAudioWaveform?> get() = EMPTY_TRACK_WAVEFORM
    val liveAudioLevel: StateFlow<Float> get() = ZERO_AUDIO_LEVEL
    val fullscreenArtworkLyricsStyle: StateFlow<FullscreenArtworkLyricsStyle>
    val enableBreathingAura: StateFlow<Boolean>
    val videoQuality: StateFlow<com.music.bitchord.data.settings.VideoQuality> get() = MutableStateFlow(com.music.bitchord.data.settings.VideoQuality.AUTO)
    val landscapeFontScale: StateFlow<com.music.bitchord.data.settings.LandscapeFontScale> get() = MutableStateFlow(com.music.bitchord.data.settings.LandscapeFontScale.LARGE)
    val videoFullBleed: StateFlow<Boolean> get() = MutableStateFlow(true)
    val videoFill: StateFlow<Boolean> get() = MutableStateFlow(false)

    fun setVideoQuality(value: com.music.bitchord.data.settings.VideoQuality) {}
    fun setLandscapeFontScale(value: com.music.bitchord.data.settings.LandscapeFontScale) {}
    fun setVideoFullBleed(value: Boolean) {}
    fun setVideoFill(value: Boolean) {}
    fun setLastPlayerScreen(value: LastPlayerScreen)
    fun setLyricsOffsetMs(value: Int)
    fun setFullscreenArtworkLyricsStyle(value: FullscreenArtworkLyricsStyle)
    fun setPlayerInterfaceStyle(value: com.music.bitchord.data.settings.PlayerInterfaceStyle) {}
    fun setPlayerOptionsStyle(value: PlayerOptionsStyle) {}
    fun setPlayerWaveStyle(value: PlayerWaveStyle) {}
    fun setPlayerElasticConfig(value: com.music.bitchord.data.settings.PlayerElasticConfig) {}
    fun requestTrackWaveform(trackId: String, durationMs: Long) {}
    fun setAnimatedCanvas(value: Boolean) {}
    fun setFullBleedArtwork(value: Boolean) {}
    val tapArtworkToToggleFullScreen: StateFlow<Boolean> get() = MutableStateFlow(true)
    fun setTapArtworkToToggleFullScreen(value: Boolean) {}
    fun setSmartFadeEnabled(value: Boolean) {}
    fun setAutomixPerformance(value: AutomixPerformanceMode) {}
    fun setAutomixTempoMatching(value: Boolean) {}
    fun setExtraLowVolume(value: Boolean) {}

    val playAlongTuning: StateFlow<GuitarTuning> get() = DEFAULT_PLAY_ALONG_TUNING
    val playAlongShowFingerNumbers: StateFlow<Boolean> get() = DEFAULT_PLAY_ALONG_FINGER_NUMBERS
    val playAlongLeftHanded: StateFlow<Boolean> get() = DEFAULT_PLAY_ALONG_LEFT_HANDED
    val playAlongNeuralModelEnabled: StateFlow<Boolean> get() = DEFAULT_PLAY_ALONG_NEURAL_MODEL
    val playerCardOrder: StateFlow<List<String>> get() = DEFAULT_PLAYER_CARD_ORDER
    val hiddenPlayerCards: StateFlow<Set<String>> get() = DEFAULT_HIDDEN_PLAYER_CARDS

    fun setPlayAlongTuning(value: GuitarTuning) {}
    fun setPlayAlongShowFingerNumbers(value: Boolean) {}
    fun setPlayAlongLeftHanded(value: Boolean) {}
    fun setPlayAlongNeuralModelEnabled(value: Boolean) {}
}

private val DEFAULT_PLAY_ALONG_TUNING = MutableStateFlow(GuitarTuning.STANDARD)
private val DEFAULT_PLAY_ALONG_FINGER_NUMBERS = MutableStateFlow(true)
private val DEFAULT_PLAY_ALONG_LEFT_HANDED = MutableStateFlow(false)
private val DEFAULT_PLAY_ALONG_NEURAL_MODEL = MutableStateFlow(false)
private val DEFAULT_PLAYER_CARD_ORDER = MutableStateFlow(PlayerCardSlot.DEFAULT_ORDER)
private val DEFAULT_HIDDEN_PLAYER_CARDS = MutableStateFlow<Set<String>>(emptySet())

private val DEFAULT_PLAYER_ANIMATION_SPEED = MutableStateFlow(1.0f)
private val DEFAULT_LIQUID_GLASS = MutableStateFlow(false)
private val DEFAULT_OPTICAL_GLASS_V3 = MutableStateFlow(false)
private val DEFAULT_SOLID_SURFACE = MutableStateFlow(false)
private val DEFAULT_PLAYER_OPTIONS_STYLE = MutableStateFlow(PlayerOptionsStyle.SCROLLING_PILLS)
private val DEFAULT_LIQUID_GLASS_INTENSITY = MutableStateFlow(0.75f)
private val DEFAULT_FROST_BLUR_INTENSITY = MutableStateFlow(0.65f)
private val DEFAULT_EXTRA_LOW_VOLUME = MutableStateFlow(false)
private val ZERO_IDLE_FRAME_MS = MutableStateFlow(0L)
private val DEFAULT_PLAYER_WAVE_STYLE = MutableStateFlow(PlayerWaveStyle.AURORA_SILK)
private val DEFAULT_PROGRESS_BAR_STYLE = MutableStateFlow(ProgressBarStyle.AURORA_SILK)
private val DEFAULT_SQUIGGLE_FREQUENCY = MutableStateFlow(1.0f)
private val DEFAULT_SQUIGGLE_AMPLITUDE = MutableStateFlow(1.0f)
private val DEFAULT_SQUIGGLE_STROKE_WIDTH_DP = MutableStateFlow(5.5f)
private val DEFAULT_SQUIGGLE_SPEED = MutableStateFlow(1.0f)
private val DEFAULT_SILK_STRANDS_STROKE_WIDTH_DP = MutableStateFlow(5.5f)
private val DEFAULT_NEON_WAVE_STROKE_WIDTH_DP = MutableStateFlow(5.5f)
private val DEFAULT_ONE_UI_WAVE_HEIGHT = MutableStateFlow(1.0f)
private val DEFAULT_ONE_UI_WAVE_SPEED = MutableStateFlow(1.0f)
private val DEFAULT_ONE_UI_PROGRESS_VARIANT = MutableStateFlow(OneUiProgressVariant.ONE_UI)
private val DEFAULT_PLAYER_ELASTIC_CONFIG = MutableStateFlow(com.music.bitchord.data.settings.PlayerElasticConfig())
private val EMPTY_TRACK_WAVEFORM = MutableStateFlow<TrackAudioWaveform?>(null)
private val ZERO_AUDIO_LEVEL = MutableStateFlow(0f)

/** The player's name for the installed host's settings, read where AppSettings used to be. */
internal val PlayerSettings: PlayerSettingsSource
    get() = PlayerPlatform.host.settings

/** The lyric offset sheet's range, in milliseconds either way. */
const val MIN_LYRICS_OFFSET_MS = -15_000
const val MAX_LYRICS_OFFSET_MS = 15_000

/** A system output level, 0..1, and the means to set it. */
interface SystemVolume {
    /** The level as the system reports it, following hardware keys and other apps. */
    val level: StateFlow<Float>
    fun set(level: Float)

    /**
     * Reads the level again. Android keeps one media volume per output and
     * swaps which is in force on a route change without announcing it.
     */
    fun refresh()
}

enum class AudioOutputKind { PHONE, WIRED, USB, BLUETOOTH, HDMI, OTHER }

data class AudioOutputDevice(
    val id: Int,
    /** Blank for a device with no name of its own; the drawer supplies one. */
    val name: String,
    val kind: AudioOutputKind,
    val isActive: Boolean = false,
)

data class OutputFormatUi(
    /** "24-bit PCM · 48 kHz" — whichever parts are known. */
    val summary: String = "",
    /** Whether the negotiated output could carry more than 16-bit / 48 kHz. */
    val carriesHiRes: Boolean = false,
)

data class PartyUi(
    val inParty: Boolean = false,
    val controlsLocked: Boolean = false,
    val members: List<PartyMember> = emptyList(),
    val you: PartyMember? = null,
    val code: String? = null,
)

/** Live sleep timer status exposed to sharedUi player surfaces. */
data class SleepTimerUi(
    val active: Boolean = false,
    val label: String? = null,
)

sealed interface LyricsTranslationResult {
    data class Translated(val lines: List<LyricLine>) : LyricsTranslationResult
    data class SameLanguage(val language: String) : LyricsTranslationResult
    data object Unavailable : LyricsTranslationResult
}

sealed interface LyricsRomanizationResult {
    data class Romanized(val lines: List<LyricLine>) : LyricsRomanizationResult
    data object AlreadyRomanized : LyricsRomanizationResult
    data object Unavailable : LyricsRomanizationResult
}

private val DefaultVideoAspect = MutableStateFlow(16f / 9f)
private val EmptyStringSet = MutableStateFlow<Set<String>>(emptySet())
private val NoVideoQuality = MutableStateFlow(MusicVideoQualityUi())

data class MusicVideoQualityUi(
    /** Every height the loaded video offers, largest first. */
    val heights: List<Int> = emptyList(),
    /** The listener's pick, or null for Auto. */
    val held: Int? = null,
    /** The height actually on screen. */
    val activeHeight: Int? = null,
)

/** How a height is named on screen: the marketing name where there is one, the height otherwise. */
internal fun videoQualityLabel(height: Int): String = when {
    height >= 4320 -> "8K"
    height >= 2160 -> "4K"
    height >= 1440 -> "2K"
    height >= 1080 -> "FullHD"
    height >= 720 -> "HD"
    else -> "${height}p"
}

/** Compact quality badge code for compact UI chrome (e.g. `4K`, `2K`, `FHD`, `HD`, `480P`). */
internal fun videoQualityHeightBadge(height: Int): String = when {
    height >= 2160 -> "4K"
    height >= 1440 -> "2K"
    height >= 1080 -> "FHD"
    height >= 720 -> "HD"
    else -> "${height}P"
}

/** Resolves the pill quality badge combining explicit stream override with global preference. */
internal fun videoQualityBadge(mvQuality: MusicVideoQualityUi, fallback: VideoQuality): String = when {
    mvQuality.held != null -> videoQualityHeightBadge(mvQuality.held)
    fallback.isAuto -> mvQuality.activeHeight?.takeIf { it > 0 }?.let(::videoQualityHeightBadge) ?: fallback.badge
    else -> fallback.badge
}

/** Human-readable quality summary for menus and badges (e.g. `Auto · 1080p` or `2160p (4K)`). */
fun videoQualitySummary(mvQuality: MusicVideoQualityUi, fallback: VideoQuality): String {
    val held = mvQuality.held
    if (held != null) {
        val label = videoQualityLabel(held)
        return if (label == "${held}p") label else "${held}p · $label"
    }
    if (fallback.isAuto) {
        return mvQuality.activeHeight?.takeIf { it > 0 }?.let { "Auto · ${it}p" } ?: "Auto"
    }
    return fallback.label
}

/** Whether [song]'s picture can be shown here — a music video or live station, on a platform that plays one. */
internal fun showsMusicVideo(song: Song): Boolean =
    (song.isVideo || song.isLive) && PlayerPlatform.host.musicVideoSupported &&
        (song.isLive || PlayerPlatform.host.showsMusicVideoPicture(song.videoId))

/** @see PlayerHost.MusicVideo */
@Composable
internal fun MusicVideoSurface(
    videoId: String,
    modifier: Modifier = Modifier,
    fit: Boolean = true,
    bottomFade: Float = 0f,
    onRenderedChanged: (Boolean) -> Unit = {},
) = PlayerPlatform.host.MusicVideo(videoId, fit, onRenderedChanged, modifier, bottomFade)

/** How a clip fills the bounds supplied by its caller. */
enum class CanvasContentMode {
    CROP,
    FIT_PORTRAIT,
}

data class CanvasRevealAlpha(val videoAlpha: Float, val coverAlpha: Float)

fun computeCanvasRevealAlpha(
    reveal: Float,
    presentationAlpha: Float,
    underStillCover: Boolean,
): CanvasRevealAlpha {
    val t = reveal.coerceIn(0f, 1f)
    val p = presentationAlpha.coerceIn(0f, 1f)
    if (!underStillCover) {
        val a = t * p
        return CanvasRevealAlpha(videoAlpha = a, coverAlpha = a)
    }
    // Video sits behind the still cover in hero mode: ramp video to 1.0 behind
    // the opaque still cover first (0..0.25), then dissolve the still cover
    // away (0.25..1.0) so combined SrcOver opacity stays 1.0 throughout.
    val video = (t / 0.25f).coerceIn(0f, 1f) * p
    val cover = ((t - 0.25f) / 0.75f).coerceIn(0f, 1f) * p
    return CanvasRevealAlpha(videoAlpha = video, coverAlpha = cover)
}

fun isCanvasFrameReady(
    rendered: Boolean,
    awaitingFirstFrame: Boolean,
    awaitingSurfaceRepaint: Boolean,
    surfaceAvailable: Boolean,
    viewSize: IntSize,
    clipAspect: Float,
    contentMode: CanvasContentMode,
    portraitRevealBounds: IntSize,
): Boolean {
    if (rendered || awaitingFirstFrame || awaitingSurfaceRepaint) return false
    if (!surfaceAvailable || viewSize.width <= 0 || viewSize.height <= 0) return false
    val transformed = clipAspect.isFinite() && clipAspect > 0f
    val portrait = contentMode == CanvasContentMode.FIT_PORTRAIT && transformed && clipAspect < 1f
    val layoutReady = !portrait ||
        (portraitRevealBounds != IntSize.Zero && viewSize == portraitRevealBounds)
    return (contentMode == CanvasContentMode.CROP || transformed) && layoutReady
}

/** Ignores transient `VideoSize.UNKNOWN` (`0x0`) emissions during source swaps. */
fun isValidCanvasVideoSize(width: Int, height: Int): Boolean = width > 0 && height > 0

/**
 * In portrait-fit mode, only drop the rendered frame on a surface resize when
 * the new surface size does not match the expected full-player reveal bounds.
 */
fun shouldResetPortraitOnSurfaceSizeChange(
    contentMode: CanvasContentMode,
    clipAspect: Float,
    portraitRevealBounds: IntSize,
    newSize: IntSize,
): Boolean = contentMode == CanvasContentMode.FIT_PORTRAIT &&
    clipAspect in 0f..1f &&
    portraitRevealBounds != IntSize.Zero &&
    newSize != portraitRevealBounds

/** Everything [CanvasArtworkPlayer] is asked, handed to the platform's decoder as one value. */
class CanvasVideoSpec(
    val canvas: CanvasArtwork,
    val isPlaying: Boolean,
    val contentMode: CanvasContentMode,
    val alignPortraitTop: Boolean,
    val onAspectRatioChanged: (Float) -> Unit,
    val portraitRevealBounds: IntSize,
    val presentationAlpha: () -> Float,
    val onRenderedChanged: (Boolean) -> Unit,
    val onFrameCaptured: (ImageBitmap) -> Unit,
    val refreshFrameEveryMs: Long?,
    val frameCapturePx: Int,
    val onCoverChanged: (Float) -> Unit,
    val bottomFade: Float,
    val bottomFadeEndPx: Float?,
    val pausedForTransition: Boolean,
    val positionMs: Long = 0L,
    val isScrubbing: Boolean = false,
    val underStillCover: Boolean = false,
)

/**
 * The looping video that plays over a track's cover art — see
 * [PlayerHost.CanvasVideo] for the decoder behind it on each platform.
 */
@Composable
fun CanvasArtworkPlayer(
    canvas: CanvasArtwork,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    contentMode: CanvasContentMode = CanvasContentMode.CROP,
    alignPortraitTop: Boolean = false,
    onAspectRatioChanged: (Float) -> Unit = {},
    portraitRevealBounds: IntSize = IntSize.Zero,
    presentationAlpha: () -> Float = { 1f },
    onRenderedChanged: (Boolean) -> Unit = {},
    onFrameCaptured: (ImageBitmap) -> Unit = {},
    refreshFrameEveryMs: Long? = null,
    frameCapturePx: Int = CANVAS_FRAME_CAPTURE_PX,
    onCoverChanged: (Float) -> Unit = {},
    bottomFade: Float = 0f,
    bottomFadeEndPx: Float? = null,
    pausedForTransition: Boolean = false,
    positionMs: Long = 0L,
    isScrubbing: Boolean = false,
    underStillCover: Boolean = false,
) {
    PlayerPlatform.host.CanvasVideo(
        CanvasVideoSpec(
            canvas = canvas,
            isPlaying = isPlaying,
            contentMode = contentMode,
            alignPortraitTop = alignPortraitTop,
            onAspectRatioChanged = onAspectRatioChanged,
            portraitRevealBounds = portraitRevealBounds,
            presentationAlpha = presentationAlpha,
            onRenderedChanged = onRenderedChanged,
            onFrameCaptured = onFrameCaptured,
            refreshFrameEveryMs = refreshFrameEveryMs,
            frameCapturePx = frameCapturePx,
            onCoverChanged = onCoverChanged,
            bottomFade = bottomFade,
            bottomFadeEndPx = bottomFadeEndPx,
            pausedForTransition = pausedForTransition,
            positionMs = positionMs,
            isScrubbing = isScrubbing,
            underStillCover = underStillCover,
        ),
        modifier,
    )
}

/** The longest edge of a frame handed to [CanvasArtworkPlayer]'s onFrameCaptured. */
const val CANVAS_FRAME_CAPTURE_PX = 128

/**
 * Whether an ambient Canvas clip should actively decode and advance playback.
 *
 * Playback runs only while the app is foregrounded, no sheet/panel transition
 * is in flight, and [isPlaying] is true (from the player transport, or `true`
 * on always-playing release headers).
 */
fun shouldPlayCanvas(
    foreground: Boolean,
    pausedForTransition: Boolean,
    isPlaying: Boolean,
): Boolean = foreground && !pausedForTransition && isPlaying

/** Media3's repeat modes, by value, so the transport can speak them without Media3. */
object RepeatModes {
    const val OFF = 0
    const val ONE = 1
    const val ALL = 2
}

@Composable
internal fun rememberAudioOutputs(): List<AudioOutputDevice> = PlayerPlatform.host.rememberAudioOutputs()

@Composable
internal fun rememberOutputPicker(onOpen: () -> Unit): () -> Unit =
    PlayerPlatform.host.rememberOutputPicker(onOpen)

@Composable
internal fun rememberRemoteArtworkUrl(song: Song?): String? =
    PlayerPlatform.host.rememberRemoteArtworkUrl(song)

@Composable
internal fun AudioPipelineDialog(hazeState: HazeState, isPlaying: Boolean, onDismiss: () -> Unit, accentColor: Color? = null) =
    PlayerPlatform.host.AudioPipelineDialog(hazeState, isPlaying, onDismiss, accentColor)

@Composable
internal fun CastDialog(hazeState: HazeState, onDismiss: () -> Unit, accentColor: Color? = null) =
    PlayerPlatform.host.CastDialog(hazeState, onDismiss, accentColor)

/**
 * Reports whether animated Canvas or live Music Video pixels are visibly playing
 * behind the player's own overlays so the host can keep menu blur live without
 * waking up static-artwork sheets.
 */
val LocalLiveCanvasBackdropReporter = staticCompositionLocalOf<(Boolean) -> Unit> { {} }
