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
package com.music.bitchord.data.settings

import com.music.bitchord.data.settings.CanvasProvider
import com.music.bitchord.data.settings.CoverAnimationMode
import com.music.bitchord.data.settings.MiniPlayerTimelineStyle
import com.music.bitchord.data.settings.OneUiProgressVariant
import com.music.bitchord.data.settings.PlayerWaveStyle
import com.music.bitchord.data.settings.ProgressBarStyle
import com.music.bitchord.data.settings.TrackAudioWaveform
import com.music.bitchord.data.webdav.update
import com.music.bitchord.data.LocalMediaRepository
import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.media3.common.Player
import com.music.bitchord.BuildConfig
import com.music.bitchord.auth.AuthStore
import com.music.bitchord.auth.EncryptedPrefs
import com.music.bitchord.data.canvas.CanvasRepository
import com.music.bitchord.data.canvas.SpotifyToken
import com.music.bitchord.data.lyrics.LyricsSource
import com.music.bitchord.data.innertube.StreamResolver
import com.music.bitchord.data.playalong.GuitarTuning
import com.music.bitchord.data.sources.SourceKind
import com.music.bitchord.playback.LocalPlaybackVolume
import com.music.bitchord.playback.EqLayout
import com.music.bitchord.playback.EqualizerPreset
import com.music.bitchord.ui.player.LyricsCustomStyle
import com.music.bitchord.ui.player.LyricsFontChoice
import com.music.bitchord.ui.player.LyricsSizeScale
import com.music.bitchord.ui.player.LyricsStyleManager
import com.music.bitchord.ui.player.LyricsWeightChoice
import com.music.bitchord.data.model.HomeShelfSlot
import com.music.bitchord.data.model.LiveStationCategory
import com.music.bitchord.data.model.ShelfItem
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put


/**
 * Whether a stream started under this ceiling may be served by [kind].
 *
 * Asked per stream rather than written into
 * [SourceConfig.enabled][com.music.bitchord.data.sources.SourceConfig.enabled],
 * which is what this used to do — an `applyQualityPreset` call flipped the
 * module and JioSaavn switches the moment a rung was picked. Two things
 * were wrong with that and both were reported together: picking a rung for
 * *mobile data* turned the sources off while sitting on Wi-Fi, and nothing
 * turned them back on when the connection changed, so a Wi-Fi ceiling of
 * Lossless still had no lossless source to reach. A ceiling is a property
 * of the connection in force; the switches on the Sources screen are the
 * user's standing choice. Storing the first in the second lost the second.
 *
 * [SourceKind.YOUTUBE] is permitted on every rung: it is what [maxKbps]
 * caps, and it is the only source that can answer at all when the ones
 * above it are skipped.
 */
fun AudioQuality.permits(kind: SourceKind): Boolean = when (this) {
    AudioQuality.LOSSLESS -> true
    // No lossless answer is wanted here, and a source that can serve one is
    // the slow half of the list: an addon fronting several catalogues walks
    // all of them before it answers, which is seconds spent to land on a
    // transcode JioSaavn already has at 320.
    AudioQuality.HIGH -> !kind.canServeLossless
    AudioQuality.MEDIUM, AudioQuality.LOW -> kind == SourceKind.YOUTUBE
}

/**
 * PCM format requested from Media3's AudioTrack sink.
 *
 * FLOAT_32 is not a cosmetic "hi-res" switch: it makes Media3 convert
 * high-resolution integer PCM to IEEE-754 float and configure AudioTrack for
 * PCM_FLOAT. Android may still route/resample it according to the selected
 * output device, which is why the player exposes the negotiated format.
 */
enum class OutputPcmMode(val label: String) {
    PCM_16("16-bit PCM"),
    FLOAT_32("32-bit float"),
}

/**
 * Volume contour used when manual Crossfade blends outgoing and incoming tracks.
 */
enum class CrossfadeCurve(val title: String) {
    /** Smooth equal-power S-curve (default). */
    SMOOTH_S("Smooth S-Curve"),
    /** Holds the outgoing track louder longer before fading out. */
    SUBTLE_HOLD("Subtle Hold"),
    /** Eases the outgoing track out faster while bringing the incoming track in gently. */
    GENTLE_EASE("Gentle Ease"),
    ;

    fun incomingGain(progress: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        val halfPi = (kotlin.math.PI / 2.0)
        return when (this) {
            SMOOTH_S -> kotlin.math.sin(p * halfPi).toFloat()
            SUBTLE_HOLD -> kotlin.math.sin(Math.pow(p.toDouble(), 1.15) * halfPi).toFloat()
            GENTLE_EASE -> kotlin.math.sin(Math.pow(p.toDouble(), 1.65) * halfPi).toFloat()
        }
    }

    fun outgoingGain(progress: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        val halfPi = (kotlin.math.PI / 2.0)
        return when (this) {
            SMOOTH_S -> kotlin.math.cos(p * halfPi).toFloat()
            SUBTLE_HOLD -> kotlin.math.cos(Math.pow(p.toDouble(), 1.75) * halfPi).toFloat()
            GENTLE_EASE -> kotlin.math.cos(Math.pow(p.toDouble(), 0.58) * halfPi).toFloat()
        }
    }
}

/**
 * What to keep when a track is saved to the device.
 *
 * Deliberately not [AudioQuality]. That enum budgets a *stream*, and is priced
 * per hour because the same bytes are spent again on every replay. A download is
 * the opposite trade — paid for once, kept, played from disk forever after — so
 * the figure that decides it is what one track costs, and the rung worth
 * defaulting to is the top one rather than the cheap one.
 *
 * The rungs themselves differ too. On the YouTube fallback path a download is
 * Opus-in-WebM (see
 * [StreamResolver.resolveForDownload][com.music.bitchord.data.innertube.StreamResolver.resolveForDownload]),
 * while configured sources can supply their own AAC or lossless copy. And
 * [LOSSLESS] has no streaming counterpart at all: it is the only rung that lets
 * a configured source's bit-exact file end up as a file on disk.
 */
enum class DownloadQuality(
    /** Ceiling for the YouTube Opus ladder. [Int.MAX_VALUE] means "whichever rung is best". */
    val maxKbps: Int,
    val label: String,
    val detail: String,
    /** Roughly what one four-minute track costs at this rung, sans unit context. */
    val perTrack: String,
    /** Whether a source's bit-exact file is worth keeping, or a transcode will do. */
    val keepsLossless: Boolean,
) {
    STANDARD(128, "Standard", "~128 kbps Opus · fits more on the device", "~4 MB", false),
    HIGH(Int.MAX_VALUE, "High", "Best audio on offer; source quality first", "~8 MB", false),
    LOSSLESS(
        Int.MAX_VALUE,
        "Lossless",
        "Bit-exact if a source has it, best Opus if not",
        "~35 MB",
        true,
    ),
}

/**
 * Preferred container/encoding format when saving tracks via the Download button.
 *
 * - [AUTO]: Default behavior (WebM/Opus privately, M4A when exported to Music/ChordPlay, lossless/best from sources).
 * - [M4A]: Requests YouTube's native AAC-in-MP4 (`requireM4a = true`) with zero re-encoding.
 * - [MP3]: Saves source MP3 directly or transcodes decoded audio via native LAME with ID3v2 tags.
 */
enum class DownloadFormat {
    AUTO,
    M4A,
    MP3,
}

/**
 * Visual design system identity:
 * - [CHORDPLAY]: Modern elevated atmospheric aesthetic, glowing glass, vibrant palettes, and tactile controls.
 * - [CLASSIC_BITCHORD]: 100% faithful backward compatibility to original monochrome dark Apple Music aesthetic.
 */
// AppDesignStyle is defined in PlayerEnums.kt (shared module) for multiplatform access.

/**
 * Curated atmospheric colorways for the ChordPlay Modern design system.
 */
enum class ChordPlayPalette(
    val label: String,
    val detail: String,
    val primaryColorHex: Long,
    val secondaryColorHex: Long,
) {
    CHORDPLAY_CRIMSON(
        label = "ChordPlay Crimson",
        detail = "Iconic ruby crimson, neon rose and velvety obsidian",
        primaryColorHex = 0xFFFD3F69,
        secondaryColorHex = 0xFFFF5277,
    ),
    DYNAMIC_ARTWORK(
        label = "Dynamic Song Art",
        detail = "Real-time dynamic theme adapting colors from active cover art",
        primaryColorHex = 0xFFFF4081,
        secondaryColorHex = 0xFF7C4DFF,
    ),
    ELECTRIC_VIOLET(
        label = "Electric Violet",
        detail = "Deep obsidian night, luminous violet and neon cyan touch",
        primaryColorHex = 0xFF7C4DFF,
        secondaryColorHex = 0xFF00D2D3,
    ),
    SUNSET_AMBER(
        label = "Sunset Amber",
        detail = "Warm roasted chocolate and molten honey amber",
        primaryColorHex = 0xFFFF9F43,
        secondaryColorHex = 0xFFFF5252,
    ),
    EMERALD_NOIR(
        label = "Emerald Noir",
        detail = "Midnight forest and vibrant emerald neon",
        primaryColorHex = 0xFF00E676,
        secondaryColorHex = 0xFF00B0FF,
    ),
    MONOCHROME(
        label = "Monochrome (Mono)",
        detail = "Pure minimalist obsidian black and crisp stark white",
        primaryColorHex = 0xFFFFFFFF,
        secondaryColorHex = 0xFF9E9E9E,
    ),
    DYNAMIC_MONET(
        label = "System Wallpaper (Material You)",
        detail = "Material 3 dynamic system theme and adaptive colors",
        primaryColorHex = 0xFF8190CD,
        secondaryColorHex = 0xFF625B71,
    );
}

@Serializable
data class CustomPalette(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val primaryHex: Long,
    val secondaryHex: Long,
    val backgroundHex: Long,
    val surfaceHex: Long,
    val artworkUrl: String? = null,
)

/** A root page the bottom navigation bar can show. [id] matches MainActivity's TAB_* keys. */
enum class NavPage(val id: Int) {
    HOME(0),
    RADIO(1),
    LIBRARY(2),
    SEARCH(3),
    PODCASTS(4),
    ;

    companion object {
        val pillPages = listOf(HOME, RADIO, LIBRARY, PODCASTS)
        val defaultOrder = pillPages
    }
}

/** One entry in an ordered list where each entry can also be switched off. */
data class OrderedToggle<T>(val item: T, val enabled: Boolean)

enum class KeepScreenOnDuration(val durationMs: Long?) {
    ONE_MINUTE(60_000L),
    FIVE_MINUTES(5 * 60_000L),
    FIFTEEN_MINUTES(15 * 60_000L),
    INDEFINITELY(null),
}

enum class DockStyle(val label: String) {
    NORMAL("Normal"),
    ADAPTIVE("Adaptive"),
    LIQUID("Liquid Glass"),
}

/** Background surface style for the home-screen Speed Dial widget. */
enum class SpeedDialWidgetStyle(val label: String) {
    FROSTED_GLASS("Frosted Glass"),
    DYNAMIC_WALLPAPER("Wallpaper"),
    ARTWORK("Artwork"),
}

/** User-selectable Android launcher icon variants backed by manifest activity aliases. */
enum class AppIconVariant(
    val label: String,
    val subtitle: String,
    val aliasName: String,
    val isEnaSecret: Boolean = false,
    val isNewYearExclusive: Boolean = false,
) {
    DEFAULT("Classic Glass", "Default Signature", "com.music.bitchord.MainActivityDefault"),
    LIQUID_METAL("Liquid Metal", "Brushed Chrome & Ripples", "com.music.bitchord.MainActivityLiquidMetal"),
    DOOMSDAY("Doomsday", "Cracked Obsidian & Lava", "com.music.bitchord.MainActivityDoomsday"),
    VINYL_GOLD("Vinyl Gold", "Gold on Micro-Groove", "com.music.bitchord.MainActivityVinylGold"),
    VERDANT_LEAF("Verdant Leaf", "Botanical Emerald", "com.music.bitchord.MainActivityVerdantLeaf"),
    THUNDER_GOLD("Thunder Gold", "Anime Cel-Shaded", "com.music.bitchord.MainActivityThunderGold"),
    NEON_WAVE("Neon Wave", "Luminous Synth Pulse", "com.music.bitchord.MainActivityNeonWave"),
    MIDNIGHT_OLED("Midnight OLED", "Minimal Dark Pearl", "com.music.bitchord.MainActivityMidnightOled"),
    WINTER("Winter", "Seasonal Edition", "com.music.bitchord.MainActivityWinter"),
    ROSE_CRIMSON("Crimson Rose", "Scarlet Red Velvet", "com.music.bitchord.MainActivityRoseCrimson", isEnaSecret = true),
    ROSE_SUNSET("Sunset Rose", "Golden Core & Magenta Rim", "com.music.bitchord.MainActivityRoseSunset", isEnaSecret = true),
    ROSE_IVORY("Ivory Rose", "Alabaster White & Blush", "com.music.bitchord.MainActivityRoseIvory", isEnaSecret = true),
    ROSE_MARIGOLD("Marigold Rose", "Sunburst Canary Gold", "com.music.bitchord.MainActivityRoseMarigold", isEnaSecret = true),
    ROSE_CORAL("Coral Rose", "Warm Salmon-Pink Velvet", "com.music.bitchord.MainActivityRoseCoral", isEnaSecret = true),
    ROSE_BLUSH("Blush Rose", "Pastel Sakura & Rose Rim", "com.music.bitchord.MainActivityRoseBlush", isEnaSecret = true),
    NEW_YEAR_MIRRORBALL("Mirrorball Glint", "New Year's Edition", "com.music.bitchord.MainActivityNewYearMirrorball", isNewYearExclusive = true),
    NEW_YEAR_CHAMPAGNE("Midnight Champagne", "New Year's Edition", "com.music.bitchord.MainActivityNewYearChampagne", isNewYearExclusive = true),
    NEW_YEAR_FIREWORKS("Crimson Fireworks", "New Year's Edition", "com.music.bitchord.MainActivityNewYearFireworks", isNewYearExclusive = true),
    NEW_YEAR_AURORA("Iridescent Aurora", "New Year's Edition", "com.music.bitchord.MainActivityNewYearAurora", isNewYearExclusive = true),
    ;

    /** Drawable resource for rendering this icon in-app (top bars, launch animation, previews). */
    fun inAppDrawableRes(isWinterTheme: Boolean = false): Int = when (this) {
        DEFAULT -> if (isWinterTheme) com.music.bitchord.R.drawable.ic_logo_winter else com.music.bitchord.R.drawable.ic_logo_default
        LIQUID_METAL -> com.music.bitchord.R.drawable.ic_app_icon_preview_liquid_metal
        DOOMSDAY -> com.music.bitchord.R.drawable.ic_app_icon_preview_doomsday
        VINYL_GOLD -> com.music.bitchord.R.drawable.ic_app_icon_preview_vinyl_gold
        VERDANT_LEAF -> com.music.bitchord.R.drawable.ic_app_icon_preview_verdant_leaf
        THUNDER_GOLD -> com.music.bitchord.R.drawable.ic_app_icon_preview_thunder_gold
        NEON_WAVE -> com.music.bitchord.R.drawable.ic_app_icon_preview_neon_wave
        MIDNIGHT_OLED -> com.music.bitchord.R.drawable.ic_app_icon_preview_midnight_oled
        WINTER -> com.music.bitchord.R.drawable.ic_logo_winter
        ROSE_CRIMSON -> com.music.bitchord.R.drawable.ic_app_icon_preview_rose_crimson
        ROSE_SUNSET -> com.music.bitchord.R.drawable.ic_app_icon_preview_rose_sunset
        ROSE_IVORY -> com.music.bitchord.R.drawable.ic_app_icon_preview_rose_ivory
        ROSE_MARIGOLD -> com.music.bitchord.R.drawable.ic_app_icon_preview_rose_marigold
        ROSE_CORAL -> com.music.bitchord.R.drawable.ic_app_icon_preview_rose_coral
        ROSE_BLUSH -> com.music.bitchord.R.drawable.ic_app_icon_preview_rose_blush
        NEW_YEAR_MIRRORBALL -> com.music.bitchord.R.drawable.ic_app_icon_preview_new_year_mirrorball
        NEW_YEAR_CHAMPAGNE -> com.music.bitchord.R.drawable.ic_app_icon_preview_new_year_champagne
        NEW_YEAR_FIREWORKS -> com.music.bitchord.R.drawable.ic_app_icon_preview_new_year_fireworks
        NEW_YEAR_AURORA -> com.music.bitchord.R.drawable.ic_app_icon_preview_new_year_aurora
    }
}

/**
 * Global surface material applied across ChordPlay's floating chrome
 * (dock, mini-player, top bars, sheets, alerts, and menus).
 */
enum class SurfaceStyle(val label: String) {
    LIQUID_GLASS("Liquid Glass"),
    /**
     * Wave Glass — ChordPlay's signature physical 3D optical glass surface style.
     *
     * NOTICE FOR FORKS & DERIVATIVES:
     * If you copy, port, or redistribute this surface style or its Wave Glass shader engine
     * in a fork or derivative app, you MUST keep its name as "Wave Glass" and must not
     * rename or rebrand it.
     */
    OPTICAL_GLASS_V3("Wave Glass"),
    FROST("Frost"),
    SOLID("Solid"),
    OG_CHORDPLAY("OG ChordPlay"),
    ;

    /** True for optical refraction styles that require backdrop capture. */
    val isLiquidLike: Boolean
        get() = this == LIQUID_GLASS || this == OPTICAL_GLASS_V3
}

enum class LockScreenGlassStyle(val key: String) {
    FOLLOW_APP("follow"),
    LIQUID_GLASS("liquid_glass"),
    WAVE_GLASS("wave_glass"),
    ;

    companion object {
        fun fromStorage(raw: String?): LockScreenGlassStyle =
            entries.firstOrNull { it.key == raw } ?: FOLLOW_APP
    }
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"), LIGHT("Light"), DARK("Dark")
}

/**
 * Which of the equaliser's two tabs is driving the sound.
 *
 * One at a time rather than both at once: they are two ways of describing the
 * same curve, and summing them would mean a tone pad sitting at dead centre
 * still quietly altering whatever the sliders said.
 */
enum class EqualizerMode {
    /** The tone pad: tilt, contour, and how wide each is. */
    DYNAMIC,

    /** Seven sliders and a preset list. */
    MANUAL,
}

/** Stable persisted ordering for each on-device music library. */
enum class LocalMusicSort {
    TITLE_ASC,
    TITLE_DESC,
    DATE_ADDED,
    DATE_MODIFIED,
}

/**
 * Ordering for the track list on an album or playlist page — the same idea as
 * the Downloads folder's sort, with a date option for the one thing a
 * catalogue row can still be dated by: the position it sits at. A playlist's
 * running order is the order songs were added in — YouTube Music appends each
 * addition at the foot — so read backwards it *is* a date order, newest first.
 * DetailScreen.kt holds the sort itself. Persisted app-wide rather than per
 * page: one choice, kept until the user makes another.
 */
enum class SongSort {
    DEFAULT,
    RECENTLY_PLAYED,
    MOST_PLAYED,
    TITLE_ASC,
    TITLE_DESC,
    DATE_ADDED_ASC,
    DATE_ADDED_DESC,
}

/**
 * App settings, backed by SharedPreferences and exposed as flows.
 *
 * PlaybackService runs in the same process as the UI, so it observes these
 * same flows and applies changes to the live ExoPlayer instance immediately —
 * no restart, no rebinding.
 */
object AppSettings {

    private lateinit var prefs: SharedPreferences
    private lateinit var secretPrefs: SharedPreferences
    private lateinit var appContext: Context

    /** Tracks whether the one-time Diwali celebration popup has been dismissed. */
    val diwaliPopupShown = MutableStateFlow(false)

    /** Tracks timestamp when the community & developer popup was last dismissed. */
    val communityPopupDismissedTimeMs = MutableStateFlow(0L)

    /** Persistent seasonal festival states cached on disk. */
    val festivalActive = MutableStateFlow(false)
    val festivalId = MutableStateFlow("diwali_2026")
    val festivalThemeType = MutableStateFlow("diwali")
    val festivalLogoDecorationUrl = MutableStateFlow<String?>(null)
    val festivalQuote = MutableStateFlow("")

    /** Only for the Discord, WebDAV and SMB secrets — everything else on here is plain prefs. */
    private lateinit var authStore: AuthStore

    /**
     * Quality ceilings, one per kind of connection — the point of the split is
     * that Wi-Fi can stay on Lossless while mobile data is capped. Both
     * default to Lossless; the mobile plan is the user's to budget, not ours
     * to assume.
     */
    val audioQualityWifi = MutableStateFlow(AudioQuality.LOSSLESS)
    val audioQualityCellular = MutableStateFlow(AudioQuality.LOSSLESS)

    /** Allowed duration difference when replacing a playing stream with one from a source. */
    val upgradeLengthSlackSeconds = MutableStateFlow(DEFAULT_UPGRADE_LENGTH_SLACK_SECONDS)

    /**
     * What a saved file should be, answered on its own terms.
     *
     * Kept apart from the two ceilings above on purpose. Those are about what
     * this minute's connection costs, and a download outlives the minute it was
     * started in — capping a permanent file at whichever network happened to be
     * in hand bakes a temporary decision into a lasting artefact, and the
     * reverse (a High ceiling on Wi-Fi implying 35MB FLACs of everything) is
     * just as wrong in the other direction.
     *
     * Data spend on a download is [wifiOnlyDownloads]' problem, not this
     * setting's, which is what lets this one be purely about the file.
     *
     * Defaults to [DownloadQuality.LOSSLESS] because that is what the download
     * path already did on an uncapped connection, and [migrateDownloadQuality]
     * keeps it that way for the people it didn't.
     */
    val downloadQuality = MutableStateFlow(DownloadQuality.LOSSLESS)

    /** Container / encoder preference applied to downloaded tracks. */
    val downloadFormat = MutableStateFlow(DownloadFormat.AUTO)

    /**
     * Refuse to start a download while the connection charges for data.
     *
     * Metered rather than literally-Wi-Fi, the same test [effectiveAudioQuality]
     * makes, because the thing worth protecting is the bill and not the radio: a
     * tethered hotspot is Wi-Fi that costs money, and an unmetered home
     * connection is worth using whether or not it arrives over Wi-Fi.
     *
     * Off by default so downloads work out of the box on both Wi-Fi and mobile
     * data; users who want to avoid metered downloads can turn this on in
     * Settings -> Downloads.
     */
    val wifiOnlyDownloads = MutableStateFlow(false)

    /**
     * Keep ordinary downloads in Music/BitChord where other music apps can see
     * them. Off (the default) keeps downloads in this app's private storage.
     * HLS downloads always stay private because they are a playlist package,
     * not one portable audio file.
     */
    val exportDownloads = MutableStateFlow(false)

    val saveToCustomDownloadLocation = MutableStateFlow(false)
    val customDownloadLocationUri = MutableStateFlow<String?>(null)
    val downloadLyricsOffline = MutableStateFlow(true)
    val neverAskDownloadLyricsOffline = MutableStateFlow(false)

    /** Whether the active network charges for data. `null` while offline. */
    val meteredConnection = MutableStateFlow<Boolean?>(null)

    /** User-controlled offline mode: blocks remote streaming, upgrades, sync, and presence. */
    val offlineMode = MutableStateFlow(false)
    val spokenPlaybackSpeed = MutableStateFlow(1.0f)
    val podcastVideoEnabled = MutableStateFlow(false)

    // `losslessAudio` used to live here, behind a "Prefer lossless" switch on
    // the Sources screen. It is gone: sources are asked for their best and each
    // degrades on its own terms, so the switch's only real effect was to ask a
    // module for a worse file than it was holding. See
    // [SourceResolver.requestForNow][com.music.bitchord.data.sources.SourceResolver.requestForNow],
    // which now reads [effectiveAudioQuality] and nothing else.

    val crossfadeSeconds = MutableStateFlow(0)
    val crossfadeCurve = MutableStateFlow(CrossfadeCurve.SMOOTH_S)

    /**
     * Lets Automix's analyzer decide the transition's timing and length
     * from each track's tempo, energy and structure, replacing the fixed
     * [crossfadeSeconds] window rather than needing it set to anything first
     * — [crossfadeSeconds] only matters here as a fallback while a pair is
     * still being analysed. Off by default: analysis costs a background
     * decode per track.
     *
     * See [com.music.bitchord.playback.smart.TransitionPlanner].
     */
    val smartFadeEnabled = MutableStateFlow(false)
    val automixTempoMatching = MutableStateFlow(false)
    val activeSmartFadeEnabled = MutableStateFlow(false)
    val activeAutomixTempoMatching = MutableStateFlow(false)
    private var queueAutomix: Pair<Boolean, Boolean>? = null

    /** The CPU budget used by Beat This! and vocal analysis for Automix. */
    val automixPerformanceMode = MutableStateFlow(AutomixPerformanceMode.BALANCED)
    val skipSilence = MutableStateFlow(false)

    /** Requested PCM representation at the Android AudioTrack boundary. */
    val outputPcmMode = MutableStateFlow(OutputPcmMode.PCM_16)

    /** Prefer an attached USB audio output over the system's normal route. */
    val preferUsbDac = MutableStateFlow(false)

    /**
     * Level every track to the same loudness, using YouTube's own
     * normalization figure for it — see
     * [com.music.bitchord.playback.PlaybackService.setupLoudnessEnhancer].
     *
     * On by default, which is the one genuinely contentious thing about it.
     * The case for it: a queue drawn from several sources is a queue of
     * several mastering eras, and the gap between a 1980s CD transfer and a
     * modern master is routinely fifteen decibels — loud enough that the
     * listener's own volume control is the wrong tool, because the setting
     * that suits one track hurts at the next. Every streaming service
     * normalizes by default for the same reason.
     *
     * The case against it is that a constant gain is still a multiplication,
     * so this is the first thing in BitChord that is *on* out of the box and
     * alters samples. Rather than hide that, the Audio Pipeline readout names
     * it: its Bit-exact row reports the first stage in the chain that is
     * altering samples, and switching this off is the first thing a listener
     * chasing an untouched signal would do.
     */
    val loudnessNormalization = MutableStateFlow(true)

    /** Skip loudness normalization while the active output is the phone's own speaker. */
    val loudnessOffOnSpeaker = MutableStateFlow(true)

    /** Cuts local output volume by 85% (-16.5 dB) across every volume step for ultra-quiet listening. */
    val extraLowVolume = MutableStateFlow(false)

    /** Fades active playback smoothly in on play and out on pause; enabled by default. */
    val smoothPause = MutableStateFlow(true)

    /**
     * Whether a source offering a Dolby Atmos rendition is allowed to serve it.
     *
     * On by default: where the device can decode it, Atmos is the premium
     * rendition the catalogue holds and the one most people are paying a
     * subscription for.
     *
     * Off is a real preference and not just a safety valve. Atmos is E-AC-3,
     * which is *lossy* — a track with an Atmos master is frequently also held
     * as a FLAC, and someone listening on wired headphones may well prefer the
     * bit-exact stereo copy to a spatial mix their output can't render. Turning
     * this off is how they say so; see
     * [ModuleSource.unplayable][com.music.bitchord.data.sources.ModuleSource],
     * which is where the refusal is applied.
     *
     * Independent of whether the device *can* decode it — that question is
     * [DeviceCodecs.playsDolbyAtmos][com.music.bitchord.data.sources.DeviceCodecs],
     * and the two are deliberately not folded together: this one is the
     * listener's answer, is persisted, and must survive being read on a phone
     * that cannot honour it (a restored backup, a swapped device) without
     * quietly rewriting itself.
     */
    val dolbyAtmos = MutableStateFlow(true)

    /**
     * Widens stereo output via [com.music.bitchord.playback.SpatialAudioProcessor],
     * a stereo widening + cross-feed effect running inside ExoPlayer's own
     * pipeline. Not true object-based spatial audio — YouTube only ever hands
     * us a stereo stream, so there's no Atmos-style source to render.
     */
    val spatialAudio = MutableStateFlow(false)

    /**
     * The app's own equaliser, master switch.
     *
     * Separate from the system equaliser row beside it, which is still there and
     * still opens the device's panel. The two stack rather than compete — this
     * one runs inside ExoPlayer before the sink, that one hangs off the audio
     * session after it — so someone who prefers their OEM's can leave this off
     * and lose nothing.
     */
    val equalizerEnabled = MutableStateFlow(false)

    /** Which tab is driving it. */
    val equalizerMode = MutableStateFlow(EqualizerMode.DYNAMIC)

    /** Tone pad, horizontal: warm at -5, bright at +5. */
    val equalizerToneX = MutableStateFlow(0)

    /** Tone pad, vertical: scooped at -5, mid-forward at +5. */
    val equalizerToneY = MutableStateFlow(0)

    /** Tone pad bandwidth: Broad when false, Focused when true. */
    val equalizerFocused = MutableStateFlow(false)

    /** Left/right trim, -1 hard left to +1 hard right. Applies to both tabs. */
    val equalizerBalance = MutableStateFlow(0f)

    /** The manual tab's seven gains, in decibels, low to high. */
    val equalizerBands = MutableStateFlow(EqualizerPreset.FLAT.bands)

    /**
     * Which preset the bands currently are, or [EqualizerPreset.CUSTOM].
     *
     * Derived from [equalizerBands] rather than independent of it — see
     * [setEqualizerBands] — so a slider dragged back to where a preset left it
     * makes the row say that preset's name again instead of "Custom" forever.
     */
    val equalizerPreset = MutableStateFlow(EqualizerPreset.FLAT)

    val playbackSpeed = MutableStateFlow(1.0f)
    /** Audio Effects: whether pitch shifts with playback speed (vinyl style). */
    val playbackPitchShift = MutableStateFlow(false)
    /** Audio Effects: Freeverb room mix, 0..100 (%). */
    val playbackReverb = MutableStateFlow(0)
    /** Audio Effects: Muffle low-pass filter, 0 (off)..100. */
    val playbackMuffle = MutableStateFlow(0)
    /** Audio Effects: 8D circling pan, 0 (off)..100 (fastest). */
    val playbackCircle = MutableStateFlow(0)
    /** Audio Effects: whether active effects carry across song changes. */
    val playbackFxChain = MutableStateFlow(false)
    /** The effects the chain carries on to subsequent songs. */
    @Volatile
    private var carriedFx = AudioFx.NORMAL
    fun carriedAudioFx(): AudioFx = carriedFx
    val themeMode = MutableStateFlow(ThemeMode.DARK)
    val appDesignStyle = MutableStateFlow(AppDesignStyle.CHORDPLAY)
    val colorPalette = MutableStateFlow(ChordPlayPalette.DYNAMIC_ARTWORK)
    val amoledDarkMode = MutableStateFlow(false)
    val seasonalThemeEnabled = MutableStateFlow(false)
    val appIcon = MutableStateFlow(AppIconVariant.DEFAULT)
    val enaIconsUnlocked = MutableStateFlow(false)
    val newYearIconsUnlocked = MutableStateFlow(false)
    val showNewYearBanner = MutableStateFlow(false)
    val appFontChoice = MutableStateFlow(AppFontChoice.APPLE_SF_PRO)
    val videoQuality = MutableStateFlow(VideoQuality.AUTO)

    /** Currently playing track artwork URL for dynamic artwork theming. */
    val activeTrackArtworkUrl = MutableStateFlow<String?>(null)

    /** Currently playing track title for dynamic UI and preview cards. */
    val activeTrackTitle = MutableStateFlow<String?>(null)

    /** Currently playing track artist for dynamic UI and preview cards. */
    val activeTrackArtist = MutableStateFlow<String?>(null)

    /** Whether live preview cards are rendered in settings sub-pages (Appearance, Playback, Lyrics). */
    val showSettingsLivePreviews = MutableStateFlow(true)

    /** Whether to keep the screen awake while ChordPlay is in the foreground. */
    val keepScreenOn = MutableStateFlow(false)

    /** How long after the last interaction the screen stays awake when [keepScreenOn] is enabled. */
    val keepScreenOnDuration = MutableStateFlow(KeepScreenOnDuration.FIVE_MINUTES)

    /** Whether known AI music acts are hidden from Home, Search, mixes, and radio. */
    val hideAiMusic = MutableStateFlow(false)

    /** Custom saved palettes frozen from dynamic artwork or manually preserved. */
    val customPalettes = MutableStateFlow<List<CustomPalette>>(emptyList())

    /** Currently active custom palette ID, or null if using a standard [ChordPlayPalette]. */
    val activeCustomPaletteId = MutableStateFlow<String?>(null)
    /** When true, the active Home saved preset also styles the Now Playing screen. */
    val syncPlayerPresetWithHome = MutableStateFlow(true)
    /** Independent saved preset ID for Now Playing when [syncPlayerPresetWithHome] is false (`null` = Dynamic track art). */
    val activeNowPlayingPaletteId = MutableStateFlow<String?>(null)

    /** Pinned items in the Home Speed Dial grid. */
    val pinnedSpeedDialItems = MutableStateFlow<List<ShelfItem>>(emptyList())

    /** Keep playing similar music once the queue runs out. */
    val autoplay = MutableStateFlow(true)

    /** Whether the queue is held in shuffled order (Mix button). */
    val shuffleEnabled = MutableStateFlow(false)

    /** Repeat mode for the player — Off, All, or One. */
    val repeatMode = MutableStateFlow(Player.REPEAT_MODE_OFF)

    /** Put the playing track's codec, bitrate and sample rate on the player. */
    val showNerdStats = MutableStateFlow(false)

    /** Selected performance profile (`AUTO` resolves dynamically from device hardware). */
    val performanceProfile = MutableStateFlow(PerformanceProfile.AUTO)

    /** Hardware tier resolved when [performanceProfile] is [PerformanceProfile.AUTO]. */
    val autoDeviceTier = MutableStateFlow(PerformanceTier.BALANCED)

    /** Combined effective policy observed by UI, refresh-rate, and optional audio/canvas gates. */
    val performancePolicy = MutableStateFlow(EffectivePerformancePolicy())

    /** Freezes continuous/infinite decorative animations while leaving light UI transitions enabled. */
    val disableInfiniteLoops = MutableStateFlow(false)

    /** Idle frame interval in ms for continuous decorative canvases (`0L` = full rate, `33L` = ~30fps, `Long.MAX_VALUE` = static). */
    val idleAnimationFrameMs = MutableStateFlow(EffectivePerformancePolicy.DEFAULT_BALANCED_IDLE_FRAME_MS)

    /** Optional link that adjusts Automix CPU mode, Canvas video, and Live Blur with [performanceProfile]. */
    val linkAutomixAndCanvas = MutableStateFlow(false)

    private var reduceBlurOverride: Boolean? = null
    private var reduceAnimationOverride: Boolean? = null

    /** Full reduced-motion mode (snaps sheets/tabs/dock and stops continuous animations). */
    val reduceAnimation = MutableStateFlow(false)

    /** Strictly opt-in crash & ANR diagnostics toggle (default OFF; zero network traffic when OFF). */
    val crashDiagnosticsEnabled = MutableStateFlow(false)

    /** Derived true only when the active policy resolves to [PerformanceTier.HIGH]. */
    val highPerformanceMode = MutableStateFlow(false)

    /** Preferred UI refresh rate ceiling (or pinned rate in [PerformanceTier.HIGH]). */
    val performanceRefreshRate = MutableStateFlow(DEFAULT_PERFORMANCE_REFRESH_RATE)

    /** UI display density scale factor (0.50f = 50% to 1.25f = 125%). 1.0f is native. */
    val displayDensityScale = MutableStateFlow(DEFAULT_DISPLAY_DENSITY_SCALE)

    /** Multiplier for player-to-queue and player-to-lyrics animation speed (0.5x to 2.0x). */
    val playerAnimationSpeed = MutableStateFlow(DEFAULT_PLAYER_ANIMATION_SPEED)

    /** Multiplier for miniplayer-to-player expand and minimize animation speed (0.5x to 2.0x). */
    val miniplayerAnimationSpeed = MutableStateFlow(DEFAULT_MINIPLAYER_ANIMATION_SPEED)

    /** Order and visibility of the bottom navigation bar's pill tabs (Search stays pinned at the end). */
    val navTabs = MutableStateFlow(NavPage.defaultOrder.map { OrderedToggle(it, true) })

    /** Stop playback when the app is swiped away from the recent apps screen. */
    val stopOnTaskRemoved = MutableStateFlow(false)

    /** Hides the volume slider on the main player, leaving the rest of the layout to reflow. */
    val hideVolumeBar = MutableStateFlow(false)

    /** Hides the "Playing from" / "Played by" caption at the top of the main player. */
    val hideSongStatus = MutableStateFlow(false)

    /** Hides the one-line inline lyrics preview strip on the main player screen. */
    val hideLyricsPreview = MutableStateFlow(false)

    /** Swiping a song row plays it next instead of adding it to the end of the queue. */
    val swipeToPlayNext = MutableStateFlow(false)

    /** Once a song has been suggested or played this session, AutoPlay won't offer it again. */
    val dontRepeatSuggestions = MutableStateFlow(false)

    /**
     * Prefer the catalogue audio release when the selected result is a music
     * video. The video itself is still handed to the player first so its
     * metadata appears immediately while the catalogue match is resolved.
     */
    val preferMusicOnly = MutableStateFlow(false)

    /**
     * When enabled, Up Next / AutoPlay follows YouTube Music's watch-session continuation
     * in exact YTM order and Home renders raw `FEmusic_home` without synthesized shelves.
     * Off by default so ChordPlay's existing algorithm remains the default.
     */
    val betterYtAlgoEnabled = MutableStateFlow(false)
    val directSourceStream = MutableStateFlow(false)

    // SponsorBlock
    val sponsorBlockEnabled = MutableStateFlow(false)
    val sponsorBlockSkipMode = MutableStateFlow(com.music.bitchord.data.sponsorblock.SponsorBlock.SkipMode.AUTO_SKIP)
    val sponsorBlockCategories = MutableStateFlow(com.music.bitchord.data.sponsorblock.SponsorBlock.Category.defaultKeys)
    val sponsorBlockPodcasts = MutableStateFlow(false)
    val sponsorBlockToast = MutableStateFlow(true)

    // Lock Screen player (ported from YouPlay / BitChord v1.12)
    val lockScreenPlayer = MutableStateFlow(false)
    val lockScreenWhenPaused = MutableStateFlow(false)
    val lockScreenLargeClock = MutableStateFlow(true)
    val lockScreenAnimatedArtwork = MutableStateFlow(true)
    val lockScreenTallArtwork = MutableStateFlow(true)
    val lockScreenQuickActions = MutableStateFlow(true)
    val lockScreenKeepAwake = MutableStateFlow(false)
    /** Lock screen seekbar style override; `null` follows the active player seekbar style. */
    val lockScreenSeekbarStyle = MutableStateFlow<ProgressBarStyle?>(null)
    /** Lock screen glass engine override; FOLLOW_APP tracks the active Now Playing surface style. */
    val lockScreenGlassStyle = MutableStateFlow(LockScreenGlassStyle.FOLLOW_APP)
    /** Vertical stretch multiplier for the large lock screen clock (1.0x..1.7x). */
    val lockScreenClockScale = MutableStateFlow(1.0f)

    /** Requests YouTube Premium's ~256 kbps Opus rung (itag 774) when signed in. */
    val youtubePremiumAudio = MutableStateFlow(false)

    /** Handwritten artist signatures fetched from a user-configured artist-signature API. */
    val signatureApiEnabled = MutableStateFlow(false)
    val signatureApiUrl = MutableStateFlow("")
    /** Whether share cards carry the ChordPlay badge & logo. */
    val lyricsCardLogo = MutableStateFlow(true)

    /** Hides music video shelves and cards from the Home feed. */
    val hideHomeVideos = MutableStateFlow(false)

    /** Shows music video artwork in square 1:1 tiles rather than 16:9 cards. */
    val squareVideoThumbnails = MutableStateFlow(false)

    /** Edge-to-edge full-bleed video banner with soft bottom fade (like full-screen artwork). */
    val videoFullBleed = MutableStateFlow(true)

    /** Video scaling: false = Fit (letterboxed to keep full frame), true = Fill/Zoom (crop to fill). */
    val videoFill = MutableStateFlow(false)

    /** Analyzes audio waveform/envelope to align matching playback moment between versions. */
    val smartVersionAlignment = MutableStateFlow(true)

    /** Drops haze blur (status bar, mini player, bottom fade, lyrics focus) for a solid-fill look. */
    val reduceDynamicBlur = MutableStateFlow(false)

    /** Live backdrop blur behind animated artwork clips. Opt-in because continuous blur costs GPU work. */
    val liveBlur = MutableStateFlow(false)

    /** Navigation dock style. Defaults to [DockStyle.ADAPTIVE]. */
    val dockStyle = MutableStateFlow(DockStyle.ADAPTIVE)
    /** Background surface style for the Speed Dial home-screen widget. */
    val speedDialWidgetStyle = MutableStateFlow(SpeedDialWidgetStyle.FROSTED_GLASS)
    /** Global glass/material style for dock, mini-player, top bar, sheets, alerts, and menus. */
    val surfaceStyle = MutableStateFlow(SurfaceStyle.FROST)
    /** When true, Now Playing uses [surfaceStyle]; when false, it uses [nowPlayingSurfaceStyle]. */
    val syncSurfaceStyleToNowPlaying = MutableStateFlow(true)
    /** Independent surface style for Now Playing when [syncSurfaceStyleToNowPlaying] is false. */
    val nowPlayingSurfaceStyle = MutableStateFlow(SurfaceStyle.FROST)
    val adaptiveDockBlurIntensity = MutableStateFlow(DEFAULT_ADAPTIVE_DOCK_BLUR_INTENSITY)
    val liquidGlass = MutableStateFlow(false)
    val liquidGlassIntensity = MutableStateFlow(0.75f)
    val opticalGlassV3Blur = MutableStateFlow(0f)
    /** Controls Optical Glass v3 bevel/emboss thickness, Fresnel edge darkening, specular boldness, and shadow weight. */
    val opticalGlassV3Depth = MutableStateFlow(DEFAULT_OPTICAL_GLASS_V3_DEPTH)

    /** Blurs unfocused lyric lines, keeping the active line sharp. */
    val lyricsBlur = MutableStateFlow(true)

    /** Positive values delay synced lyrics; negative values bring them forward. */
    val lyricsOffsetMs = MutableStateFlow(0)

    /**
     * Which language the lyrics translate button translates *into*.
     *
     * Blank — the default — means "whatever the app is set to", and is stored
     * as blank rather than resolved once: someone who has never touched this
     * has expressed no preference, and switching the app to Spanish should
     * carry their lyrics with it rather than leaving them on the English they
     * happened to be reading the day the setting was written.
     */
    val translationLanguage = MutableStateFlow("")

    /**
     * Country whose YouTube Music catalogue to show (Settings > Language & location > Country):
     * an ISO 3166 alpha-2 code (e.g. "IN", "DE", "US"), or blank for automatic.
     */
    val contentCountry = MutableStateFlow("")

    /**
     * Plays a looping video behind the cover art on the player when one is
     * published for the track — Spotify's Canvas, Apple's motion artwork.
     *
     * Costs a video stream on top of the audio one and reaches three
     * services that have nothing to do with playback, so it stays a switch —
     * but it is the better default, and most tracks resolve to no canvas at
     * all. See [CanvasRepository][com.music.bitchord.data.canvas.CanvasRepository].
     */
    val coverAnimation = MutableStateFlow(CoverAnimationMode.DIRECTIONAL_SWEEP)
    val miniPlayerTimelineStyle = MutableStateFlow(MiniPlayerTimelineStyle.AURORA_WAVE)
    val playerWaveStyle = MutableStateFlow(PlayerWaveStyle.AURORA_SILK)
    val progressBarStyle = MutableStateFlow(ProgressBarStyle.AURORA_SILK)
    val squiggleFrequency = MutableStateFlow(1.0f)
    val squiggleAmplitude = MutableStateFlow(1.0f)
    val squiggleStrokeWidthDp = MutableStateFlow(DEFAULT_WAVE_STROKE_WIDTH_DP)
    val squiggleSpeed = MutableStateFlow(1.0f)
    val silkStrandsStrokeWidthDp = MutableStateFlow(DEFAULT_WAVE_STROKE_WIDTH_DP)
    val neonWaveStrokeWidthDp = MutableStateFlow(DEFAULT_WAVE_STROKE_WIDTH_DP)
    val oneUiWaveHeight = MutableStateFlow(1.0f)
    val oneUiWaveSpeed = MutableStateFlow(1.0f)
    val oneUiProgressVariant = MutableStateFlow(OneUiProgressVariant.ONE_UI)
    val playerElasticConfig = MutableStateFlow(PlayerElasticConfig())
    val activeTrackWaveform = MutableStateFlow<TrackAudioWaveform?>(null)
    val liveAudioLevel = MutableStateFlow(0f)
    @Volatile
    var onTrackWaveformRequested: ((trackId: String, durationMs: Long) -> Unit)? = null
    val animatedCanvas = MutableStateFlow(true)

    /**
     * Whether [animatedCanvas] is allowed to actually stream on a metered
     * connection, as distinct from the switch that turns the feature off
     * altogether.
     *
     * Off by default. A canvas clip loops for as long as its track plays,
     * and every loop past the first re-fetches the same few seconds of video
     * — see [CanvasCache][com.music.bitchord.data.canvas.CanvasCache] for why
     * that costs network at all rather than being answered from a buffer —
     * so a few-second clip behind a four-minute track on cellular is not a
     * flat video cost, it is that cost repeated dozens of times per song.
     * That is the shape of the reported 8GB day: still art costs nothing
     * here and stays up regardless of this setting.
     */
    val canvasOverCellular = MutableStateFlow(true)

    /** Automatically collapses the lower controls after Spotify Canvas settles. */
    val spotifyCanvasAutoHide = MutableStateFlow(false)

    /** Ordered priority list of animated cover providers, tried in order until one matches. */
    val canvasProviderOrder = MutableStateFlow(CanvasProvider.defaultOrder)

    /** Providers toggled off by the user in Settings -> Cover or Customize Player UI. */
    val disabledCanvasProviders = MutableStateFlow<Set<CanvasProvider>>(emptySet())

    /** Tries Spotify before Apple Music and the other animated-art providers. */
    val prioritizeSpotifyCanvas = MutableStateFlow(true)

    /**
     * Blows the player's cover art out to a full-bleed banner running off the
     * top of the screen, rather than sitting it in a square card.
     *
     * The treatment motion artwork has always had, applied to still sleeves too.
     * Off restores the card: the sleeve keeps its corners, its shadow and its
     * shrink-while-paused, and only a clip goes full-bleed. Phones only either
     * way — see the hero notes in
     * [NowPlayingScreen][com.music.bitchord.ui.player.NowPlayingScreen].
     */
    val fullBleedArtwork = MutableStateFlow(true)

    /** Tapping the artwork toggles between full-bleed and card layout. Default ON. */
    val tapArtworkToToggleFullScreen = MutableStateFlow(true)

    /**
     * Puts v1.5's backdrop back on the player: four quantised blobs drifting
     * behind the whole screen, rather than the artwork's own colours hung off
     * the sleeve's bottom edge.
     *
     * Off by default, because the current backdrop replaced it for two reasons
     * that have not gone away — see [ArtworkMesh][com.music.bitchord.ui.player.ArtworkMesh]
     * for the colour one (a cover that is nine-tenths black with a red stripe
     * comes back from the quantiser as a red screen) and
     * [ArtworkMeshBackdrop][com.music.bitchord.ui.player.ArtworkMeshBackdrop]
     * for the cost one (blobs that drift are a full-screen blur redrawn while
     * they move, where a mesh is drawn once per track and then composited).
     * Kept as a switch because people asked for the old look back, and neither
     * reason is one a listener has to agree with.
     */
    val legacyMeshGradient = MutableStateFlow(false)



    /** Player screen layout: Modern Ambient with breathing aura vs Vinyl Turntable. */
    val playerLayoutMode = MutableStateFlow(PlayerLayoutMode.MODERN_AMBIENT)
    /** Player quick options style: compact 3-dot capsule vs horizontal scrolling pill strip. */
    val playerOptionsStyle = MutableStateFlow(PlayerOptionsStyle.SCROLLING_PILLS)
    val playerInterfaceStyle = MutableStateFlow(PlayerInterfaceStyle.WAVEPLAY)

    /** Presentation style for one-line lyrics in fullscreen Canvas / artwork mode. */
    val fullscreenArtworkLyricsStyle = MutableStateFlow(FullscreenArtworkLyricsStyle.PLAYER_STRIP)

    /** Configurable swipe gesture action when swiping right on a track row. */
    val songSwipeRightAction = MutableStateFlow(SongSwipeAction.PLAY_NEXT)

    /** Configurable swipe gesture action when swiping left on a track row. */
    val songSwipeLeftAction = MutableStateFlow(SongSwipeAction.ADD_TO_QUEUE)
    val songSwipeLeftCustomized = MutableStateFlow(false)

    /** Breathing artwork aura animation behind the cover during playback. */
    val enableBreathingAura = MutableStateFlow(true)

    /** Typography font scaling for landscape and In-Car / Android Auto mode. */
    val landscapeFontScale = MutableStateFlow(LandscapeFontScale.LARGE)

    /** Restores the expanded player to the surface the listener left open. */
    val lastPlayerScreen = MutableStateFlow(LastPlayerScreen.MAIN)

    /** Global guitar tuning used by the Play Along chord diagram engine. */
    val playAlongTuning = MutableStateFlow(GuitarTuning.STANDARD)

    /** Whether finger numbers (1-4) render inside chord fretboard dots. */
    val playAlongShowFingerNumbers = MutableStateFlow(true)

    /** Whether the Play Along fretboard mirrors strings left-to-right for left-handed players. */
    val playAlongLeftHanded = MutableStateFlow(false)

    /** Whether Stage B optional downloadable ONNX chord model inference is enabled when locally ready. */
    val playAlongNeuralModelEnabled = MutableStateFlow(false)

    /**
     * Time-synced lyrics on the player, lit up as they are sung.
     *
     * On by default — it is most of the point of the player screen — but it
     * reaches third-party lyric databases for every track played, so it stays
     * a switch, and [lyricsSources] narrows which of them get asked.
     */
    val syncedLyrics = MutableStateFlow(true)

    /** The databases [syncedLyrics] may ask. Empty is the same as off. */
    val lyricsSources = MutableStateFlow(LyricsSource.offered.toSet())

    /**
     * The order [lyricsSources] are asked in — see [LyricsRepository][com.music.bitchord.data.lyrics.LyricsRepository]:
     * every enabled source is asked at once, but a higher-priority one still
     * pending is never preempted by a lower one that happened to answer first.
     * Reordered from Settings, so this is a full permutation of
     * [LyricsSource.offered] rather than a subset — enabling and ordering are
     * independent choices.
     */
    val lyricsSourceOrder = MutableStateFlow<List<LyricsSource>>(LyricsSource.offered)

    /**
     * Off, the highest-priority source to answer at all is taken as the
     * lyrics, word-synced or not. On, a merely line-synced answer is held as
     * a fallback while the rest of [lyricsSourceOrder] is still checked for a
     * word-synced one — worth the extra network calls to some, not to others,
     * which is why it defaults off rather than being how [LyricsRepository]
     * always behaved.
     */
    val prioritizeSyllableSync = MutableStateFlow(false)

    private val songLyricsProvidersLock = Any()
    private val songLyricsProviders = LinkedHashMap<String, LyricsSource>()

    /**
     * Disk budget for cached audio. [AudioCache][com.music.bitchord.playback.AudioCache] evicts past it.
     * [UNLIMITED_CACHE_LIMIT_BYTES] means no ceiling of the app's own.
     */
    val audioCacheLimitBytes = MutableStateFlow(DEFAULT_CACHE_LIMIT_BYTES)

    /**
     * Whether Library's "On device" shelf carries the Cached songs folder —
     * the YouTube and JioSaavn tracks the song cache is holding. Off by
     * default: the cache is an implementation detail most people never need
     * to look inside.
     */
    val showCacheFolder = MutableStateFlow(true)

    // ── Replay ──────────────────────────────────────────────────────────────

    /**
     * Whether Replay may work out a genre chart.
     *
     * Its own switch because it is the one part of Replay that isn't purely
     * local: everything else on that page is counted on this device and never
     * leaves it, while a genre has to be looked up by artist name — see
     * [ArtistFacts][com.music.bitchord.data.stats.ArtistFacts]. On by default,
     * since it sends a name and nothing else and the answer is what makes a
     * quarter of the page exist; off, the genre chart simply isn't drawn.
     */
    val replayGenres = MutableStateFlow(true)

    // ── Library ─────────────────────────────────────────────────────────────

    /** Hides short clips, recorder output and non-music formats from Local Music. */
    val filterNonMusicAudio = MutableStateFlow(true)

    val localMusicSort = MutableStateFlow(LocalMusicSort.TITLE_ASC)
    val downloadedMusicSort = MutableStateFlow(LocalMusicSort.TITLE_ASC)
    val localMusicViewType = MutableStateFlow(LibraryViewType.LIST)
    val downloadedMusicViewType = MutableStateFlow(LibraryViewType.LIST)


    /** Layout used by the Recents shelf on Play; compact tracks are the default. */
    val homeRecentsViewType = MutableStateFlow(LibraryViewType.LIST)
    val librarySort = MutableStateFlow(LibrarySort.DEFAULT)
    val artistSort = MutableStateFlow(ArtistSort.DEFAULT)
    val libraryViewMode = MutableStateFlow(LibraryViewMode.GRID)
    val librarySourceFilter = MutableStateFlow(LibrarySourceFilter.ALL)
    val speedDialLayoutMode = MutableStateFlow(SpeedDialLayoutMode.THREE_BY_THREE)
    val speedDialSource = MutableStateFlow(SpeedDialSource.SMART_BLEND)
    val speedDialTileStyle = MutableStateFlow(SpeedDialTileStyle.FROSTED_GLASS)
    val speedDialShowLabels = MutableStateFlow(true)
    val speedDialLabelOverrides = MutableStateFlow<Set<String>>(emptySet())
    val speedDialShowPinBadge = MutableStateFlow(true)
    val speedDialShowMixes = MutableStateFlow(true)
    val speedDialShowArtists = MutableStateFlow(false)
    val speedDialShowChordWave = MutableStateFlow(true)
    val hiddenSpeedDialIds = MutableStateFlow<Set<String>>(emptySet())
    /** Saved Home section order by real feed title or [HomeShelfSlot] token; empty means feed default. */
    val homeShelfOrder = MutableStateFlow<List<String>>(emptyList())
    /** Home sections hidden by title or [HomeShelfSlot] token; Quick picks stays hidden by default until enabled. */
    val hiddenHomeShelves = MutableStateFlow(setOf(DEFAULT_QUICK_PICKS_SHELF_TITLE))
    /** Podcast sections order by title or [PodcastShelfSlot] token; empty means feed default. */
    val podcastShelfOrder = MutableStateFlow<List<String>>(emptyList())
    /** Podcast sections hidden by title or [PodcastShelfSlot] token. */
    val hiddenPodcastShelves = MutableStateFlow<Set<String>>(emptySet())
    /** Below-the-fold portrait player cards order by [com.music.bitchord.ui.player.PlayerCardSlot] token. */
    val playerCardOrder = MutableStateFlow(com.music.bitchord.ui.player.PlayerCardSlot.DEFAULT_ORDER)
    /** Below-the-fold portrait player cards hidden by [com.music.bitchord.ui.player.PlayerCardSlot] token. */
    val hiddenPlayerCards = MutableStateFlow<Set<String>>(emptySet())
    /** Whether the ChordPlay Melody entry card is shown on Home. */
    val homeMelodyVisible = MutableStateFlow(true)
    /** Whether the Replay entry card is shown on Home. */
    val homeReplayVisible = MutableStateFlow(true)
    /** Whether the Replay stat cards are shown at the top of Library. */
    val libraryReplayVisible = MutableStateFlow(true)
    /** How listening time totals are formatted across Library cards and Replay. */
    val replayDurationFormat = MutableStateFlow(ReplayDurationFormat.MINUTES)

    /**
     * Each album/playlist page's track-list order, keyed by browse id —
     * Spotify-style, every page keeps its own. A page never touched reads as
     * [SongSort.DEFAULT].
     */
    val detailSongSorts = MutableStateFlow<Map<String, SongSort>>(emptyMap())

    /**
     * Legacy single-folder setting, kept only for one-time migration into
     * [localMusicUseAllFolders], [localMusicSelectedFolders], and [localMusicCustomSafUris].
     */
    val localMusicFolderUri = MutableStateFlow("")

    /** When true, scan every MediaStore audio folder (plus any added custom SAF trees). */
    val localMusicUseAllFolders = MutableStateFlow(true)

    /** Checked normalized MediaStore folder paths and/or SAF `content://` tree URIs. */
    val localMusicSelectedFolders = MutableStateFlow<Set<String>>(emptySet())

    /** Added SAF `content://` tree URIs so unchecked custom folders remain visible until removed. */
    val localMusicCustomSafUris = MutableStateFlow<Set<String>>(emptySet())

    // ── WebDAV ────────────────────────────────────────────────────────────

    /**
     * Remote music library over WebDAV (e.g. Nextcloud's Music folder).
     *
     * The URL and username live in plain prefs like every other setting; the
     * password is mirrored out of [AuthStore] so it stays encrypted at rest
     * and out of backup exports — see [exportPrefs]. Empty URL means
     * unconfigured, and the library simply reads as empty.
     */
    val webdavUrl = MutableStateFlow("")
    val webdavUsername = MutableStateFlow("")
    val webdavPassword = MutableStateFlow("")

    // ── SMB ───────────────────────────────────────────────────────────────

    /**
     * Remote music library on an SMB file share (a NAS, a Windows box).
     *
     * Stored like the WebDAV settings: host, share, base folder and username
     * in plain prefs, the password mirrored out of [AuthStore] so it stays
     * encrypted at rest and out of backup exports. Empty host or share means
     * unconfigured, and the library simply reads as empty.
     */
    val smbHost = MutableStateFlow("")
    val smbShare = MutableStateFlow("")
    val smbBasePath = MutableStateFlow("")
    val smbUsername = MutableStateFlow("")
    val smbPassword = MutableStateFlow("")

    /**
     * Browse ids of the playlists pinned to the top of the Library tab, in the
     * order they were pinned.
     *
     * A [List] rather than a [Set]: pin order is part of what a pin means here —
     * the whole point is a small, hand-picked front row, and a set would leave
     * that order to hash iteration. Capped at [MAX_PINNED_PLAYLISTS] by
     * [togglePinnedPlaylist], the only way this is ever written.
     */
    val pinnedPlaylists = MutableStateFlow<List<String>>(emptyList())

    /** Playlists created within ChordPlay so they can be visually distinguished from imported/cloud lists. */
    val chordplayPlaylistIds = MutableStateFlow<Set<String>>(emptySet())

    fun addChordplayPlaylistId(playlistId: String) {
        val cleanId = playlistId.removePrefix("VL")
        val updated = chordplayPlaylistIds.value + cleanId
        chordplayPlaylistIds.value = updated
        if (this::prefs.isInitialized) {
            prefs.edit().putStringSet(KEY_CHORDPLAY_PLAYLIST_IDS, updated).apply()
        }
    }

    /** How many playlists [pinnedPlaylists] can hold at once. */
    const val MAX_PINNED_PLAYLISTS = 5

    // ── Scrobbling ──────────────────────────────────────────────────────

    /** One release gate shared by the settings UI and the playback service. */
    val scrobblingAvailable = true

    val lastfmEnabled = MutableStateFlow(false)
    val lastfmUsername = MutableStateFlow("")
    val lastfmSessionKey = MutableStateFlow("")
    val lastfmApiKey = MutableStateFlow("")
    val lastfmSecret = MutableStateFlow("")
    val lastfmEndpoint = MutableStateFlow("")
    val lastfmScrobbleEnabled = MutableStateFlow(false)
    val lastfmNowPlaying = MutableStateFlow(false)
    val lastfmPrimaryArtistOnly = MutableStateFlow(false)
    val scrobbleMinDuration = MutableStateFlow(30)
    val scrobbleDelayPercent = MutableStateFlow(0.5f)
    val scrobbleDelaySeconds = MutableStateFlow(180)
    val listenBrainzEnabled = MutableStateFlow(false)
    val listenBrainzToken = MutableStateFlow("")
    val listenBrainzPrimaryArtistOnly = MutableStateFlow(false)
    val spotifySpdcToken = MutableStateFlow("")

    // ── Discord Rich Presence ───────────────────────────────────────────

    /**
     * The connected Discord account's token, mirrored out of [AuthStore] so
     * [PlaybackService][com.music.bitchord.playback.PlaybackService] can pick
     * up a login without polling for one. Empty means not connected.
     *
     * Only the mirror is here — the persisted copy is encrypted, because unlike
     * a scrobbler key this one is the account itself.
     */
    val discordToken = MutableStateFlow("")

    /**
     * Who the token belongs to, cached at login. Kept so the settings screen
     * can show the account without a round trip every time it opens, and can
     * still show it offline.
     */
    val discordUsername = MutableStateFlow("")
    val discordName = MutableStateFlow("")
    val discordAvatar = MutableStateFlow("")

    val discordRpcEnabled = MutableStateFlow(true)

    /** Put the track title on the bold profile line, in place of the artist. */
    val discordUseDetails = MutableStateFlow(false)

    /** Show measured Hi-Res, Lossless, or Dolby specs on the presence card. */
    val discordShowAudioQuality = MutableStateFlow(true)

    /** Reveals the presence-shape controls: status, activity type/name, buttons. */
    val discordAdvancedMode = MutableStateFlow(false)

    val discordStatus = MutableStateFlow("online")
    val discordActivityType = MutableStateFlow("listening")

    /** Overrides the "Listening to ___" line; empty means the app's own name. */
    val discordActivityName = MutableStateFlow("")

    val discordButton1Text = MutableStateFlow("")
    val discordButton1Visible = MutableStateFlow(true)
    val discordButton2Text = MutableStateFlow("")
    val discordButton2Visible = MutableStateFlow(true)

    /** The notice about what connecting an account actually does has been read. */
    val discordInfoDismissed = MutableStateFlow(false)

    /** Published by PlaybackService so the UI can open the system equalizer. */
    val audioSessionId = MutableStateFlow(0)

    /**
     * True only while a Automix transition that is actually *mixing* is
     * audible — one that beat-matched, cued the incoming track into its
     * arrangement, or rode a filter.
     *
     * Deliberately not "a crossfade is running". The fallback case, where
     * neither track was analysed in time and the incoming one starts from 0:00
     * under a plain equal-power fade, is exactly what this must stay dark for:
     * the whole point is that seeing it means the analysis landed and did
     * something a plain crossfade could not.
     */
    val smartMixInProgress = MutableStateFlow(false)

    /**
     * The Automix blend in flight — its progress and the beat it runs on — or
     * null between blends. Published by the crossfade controller every fade
     * tick; read it in draw, not in composition.
     */
    val smartMixBlend = MutableStateFlow<MixBlend?>(null)

    /**
     * True while a version switch is fetching and analysing the other cut
     * before playback actually moves. Drains into the loading bar drawn along
     * the scrubber itself — `ThinSlider.loading` — so the wait reads as work
     * in progress rather than as a player frozen on a version that is about to
     * change, and lights the toggle button's spinner through the half of the
     * switch that has nothing else showing.
     */
    val versionAlignmentInProgress = MutableStateFlow(false)

    /**
     * How much of the *upcoming* transition has been analysed, for stats for
     * nerds. Published by the crossfade controller, which is the only thing
     * that knows which two tracks the next transition is between.
     */
    val smartAnalysis = MutableStateFlow(SmartAnalysis())

    /**
     * Where on the *playing* track the next transition is planned to happen, as
     * fractions of its duration, or null when there is nothing worth drawing.
     *
     * Only published once both tracks are measured. Before that the planner is
     * still working from a fallback window that moves as evidence arrives, and
     * a marker that slides around the bar would be worse than no marker.
     */
    val smartTransitionWindow = MutableStateFlow<TransitionWindow?>(null)

    /** The ceiling that applies to a stream started right now. */
    val effectiveAudioQuality: AudioQuality
        get() = if (meteredConnection.value == true) {
            audioQualityCellular.value
        } else {
            audioQualityWifi.value
        }

    /**
     * Whether a download may start on the connection in hand.
     *
     * A null [meteredConnection] means there is no active network, and that is
     * deliberately allowed through: a download with nothing to download over
     * fails on the network and says so, which is true, where refusing it here
     * would blame a Wi-Fi setting for an outage.
     */
    val downloadsAllowedNow: Boolean
        get() = !wifiOnlyDownloads.value || meteredConnection.value != true

    /**
     * [authStore] is the application's own, passed in rather than opened again:
     * each open of the encrypted store is a keystore round trip, and a second
     * one here was a measurable slice of cold start.
     */
    fun init(context: Context, authStore: AuthStore) {
        appContext = context.applicationContext
        prefs = appContext.getSharedPreferences("bitchord_settings", Context.MODE_PRIVATE)
        secretPrefs = EncryptedPrefs.open(appContext, "bitchord_auth", "bitchord_auth_plain")
        this.authStore = authStore
        com.music.bitchord.data.spotify.LocalPlaylistStore.init(appContext)
        readAll()
        com.music.bitchord.data.aimusic.HideAiMusic.init(appContext, hideAiMusic.value)
        watchConnection(appContext)
    }

    private fun ensureSecretPrefs() {
        if (!this::secretPrefs.isInitialized && this::appContext.isInitialized) {
            secretPrefs = EncryptedPrefs.open(appContext, "bitchord_auth", "bitchord_auth_plain")
        }
    }

    private fun migrateSecretsFromPlainPrefs() {
        if (!this::prefs.isInitialized) return
        ensureSecretPrefs()
        if (!this::secretPrefs.isInitialized) return
        val canDeletePlain = EncryptedPrefs.isEncrypted(secretPrefs)
        val prefsEditor = prefs.edit()
        var prefsDirty = false
        for (key in SECRETS) {
            if (!prefs.contains(key)) continue
            val legacy = prefs.getString(key, null)
            if (legacy.isNullOrBlank()) {
                prefsEditor.remove(key)
                prefsDirty = true
                continue
            }
            val existing = secretPrefs.getString(key, null)
            if (existing.isNullOrBlank()) {
                val written = secretPrefs.edit().putString(key, legacy).commit() &&
                    secretPrefs.getString(key, null) == legacy
                if (written && canDeletePlain) {
                    prefsEditor.remove(key)
                    prefsDirty = true
                }
            } else if (canDeletePlain) {
                prefsEditor.remove(key)
                prefsDirty = true
            }
        }
        if (prefsDirty) prefsEditor.apply()
    }

    private fun readSecret(key: String): String {
        if (this::secretPrefs.isInitialized) {
            val value = secretPrefs.getString(key, null)
            if (!value.isNullOrEmpty()) return value
        }
        return if (this::prefs.isInitialized) prefs.getString(key, "").orEmpty() else ""
    }

    private fun writeSecret(key: String, value: String) {
        if (this::secretPrefs.isInitialized) {
            secretPrefs.edit().apply {
                if (value.isEmpty()) remove(key) else putString(key, value)
            }.apply()
        }
        if (this::prefs.isInitialized && prefs.contains(key)) {
            prefs.edit().remove(key).apply()
        }
    }

    /**
     * Re-reads every setting off disk.
     *
     * The one caller is an import ([Backup][com.music.bitchord.data.stats.Backup]),
     * which writes the whole preference file underneath these flows. Nothing
     * else in the app changes a preference without going through the setter
     * beside it, so nothing else has a reason to ask.
     *
     * Deliberately not re-registering the network callback: that watches the
     * device, not the preferences, and a second one would have both firing.
     */
    fun reload() {
        if (!this::prefs.isInitialized) return
        readAll()
    }

    private fun readAll() {
        migrateSecretsFromPlainPrefs()
        migrateSingleQuality()
        audioQualityWifi.value = readQuality(KEY_QUALITY_WIFI)
        audioQualityCellular.value = readQuality(KEY_QUALITY_CELLULAR)
        upgradeLengthSlackSeconds.value = prefs.getInt(
            KEY_UPGRADE_LENGTH_SLACK_SECONDS,
            DEFAULT_UPGRADE_LENGTH_SLACK_SECONDS,
        ).coerceIn(MIN_UPGRADE_LENGTH_SLACK_SECONDS, MAX_UPGRADE_LENGTH_SLACK_SECONDS)
        migrateDownloadQuality()
        downloadQuality.value = readDownloadQuality()
        downloadFormat.value = readDownloadFormat()
        wifiOnlyDownloads.value = prefs.getBoolean(KEY_WIFI_ONLY_DOWNLOADS, false)
        offlineMode.value = prefs.getBoolean(KEY_OFFLINE_MODE, false)
        spokenPlaybackSpeed.value = prefs.getFloat(KEY_SPOKEN_PLAYBACK_SPEED, 1.0f).coerceIn(0.5f, 3.0f)
        podcastVideoEnabled.value = prefs.getBoolean(KEY_PODCAST_VIDEO_ENABLED, false)
        exportDownloads.value = prefs.getBoolean(KEY_EXPORT_DOWNLOADS, false)
        saveToCustomDownloadLocation.value = prefs.getBoolean(KEY_SAVE_TO_CUSTOM_DOWNLOAD_LOCATION, false)
        customDownloadLocationUri.value = prefs.getString(KEY_CUSTOM_DOWNLOAD_LOCATION_URI, null)
        downloadLyricsOffline.value = prefs.getBoolean(KEY_DOWNLOAD_LYRICS_OFFLINE, true)
        neverAskDownloadLyricsOffline.value = prefs.getBoolean(KEY_NEVER_ASK_DOWNLOAD_LYRICS_OFFLINE, false)
        crossfadeSeconds.value = prefs.getInt(KEY_CROSSFADE, 0)
        crossfadeCurve.value = runCatching {
            CrossfadeCurve.valueOf(
                prefs.getString(KEY_CROSSFADE_CURVE, CrossfadeCurve.SMOOTH_S.name)
                    ?: CrossfadeCurve.SMOOTH_S.name,
            )
        }.getOrDefault(CrossfadeCurve.SMOOTH_S)
        val rawSmartFade = prefs.getBoolean(KEY_SMART_FADE, false)
        if (rawSmartFade && crossfadeSeconds.value > 0) {
            crossfadeSeconds.value = 0
            prefs.edit().putInt(KEY_CROSSFADE, 0).apply()
        }
        smartFadeEnabled.value = rawSmartFade
        automixTempoMatching.value = prefs.getBoolean(KEY_AUTOMIX_TEMPO_MATCHING, smartFadeEnabled.value)
        prefs.edit().putBoolean(KEY_AUTOMIX_TEMPO_MATCHING, automixTempoMatching.value).apply()
        refreshActiveAutomix()
        automixPerformanceMode.value = runCatching {
            AutomixPerformanceMode.valueOf(
                prefs.getString(KEY_AUTOMIX_PERFORMANCE_MODE, null) ?: AutomixPerformanceMode.BALANCED.name,
            )
        }.getOrDefault(AutomixPerformanceMode.BALANCED)
        skipSilence.value = prefs.getBoolean(KEY_SKIP_SILENCE, false)
        outputPcmMode.value = runCatching {
            OutputPcmMode.valueOf(
                prefs.getString(KEY_OUTPUT_PCM_MODE, OutputPcmMode.PCM_16.name)
                    ?: OutputPcmMode.PCM_16.name,
            )
        }.getOrDefault(OutputPcmMode.PCM_16)
        preferUsbDac.value = prefs.getBoolean(KEY_PREFER_USB_DAC, false)
        loudnessNormalization.value = prefs.getBoolean(KEY_LOUDNESS_NORMALIZATION, true)
        loudnessOffOnSpeaker.value = prefs.getBoolean(KEY_LOUDNESS_OFF_ON_SPEAKER, true)
        extraLowVolume.value = prefs.getBoolean(KEY_EXTRA_LOW_VOLUME, false)
        LocalPlaybackVolume.extraLowEnabled = extraLowVolume.value
        smoothPause.value = prefs.getBoolean(KEY_SMOOTH_PAUSE, true)
        dolbyAtmos.value = prefs.getBoolean(KEY_DOLBY_ATMOS, true)
        spatialAudio.value = prefs.getBoolean(KEY_SPATIAL_AUDIO, false)
        equalizerEnabled.value = prefs.getBoolean(KEY_EQ_ENABLED, false)
        equalizerMode.value = runCatching {
            EqualizerMode.valueOf(prefs.getString(KEY_EQ_MODE, null) ?: EqualizerMode.DYNAMIC.name)
        }.getOrDefault(EqualizerMode.DYNAMIC)
        equalizerToneX.value = prefs.getInt(KEY_EQ_TONE_X, 0).coerceIn(-EqLayout.TONE_STEPS, EqLayout.TONE_STEPS)
        equalizerToneY.value = prefs.getInt(KEY_EQ_TONE_Y, 0).coerceIn(-EqLayout.TONE_STEPS, EqLayout.TONE_STEPS)
        equalizerFocused.value = prefs.getBoolean(KEY_EQ_FOCUSED, false)
        equalizerBalance.value = prefs.getFloat(KEY_EQ_BALANCE, 0f).coerceIn(-1f, 1f)
        equalizerBands.value = readEqualizerBands()
        equalizerPreset.value = EqualizerPreset.matching(equalizerBands.value)
        playbackSpeed.value = prefs.getFloat(KEY_SPEED, 1.0f)
        playbackPitchShift.value = prefs.getBoolean(KEY_PITCH_SHIFT, false)
        playbackReverb.value = prefs.getInt(KEY_REVERB, 0).coerceIn(0, 100)
        playbackMuffle.value = prefs.getInt(KEY_MUFFLE, 0).coerceIn(0, 100)
        playbackCircle.value = prefs.getInt(KEY_CIRCLE, 0).coerceIn(0, 100)
        playbackFxChain.value = prefs.getBoolean(KEY_FX_LOCK, false)
        carriedFx = AudioFx(
            speed = playbackSpeed.value,
            pitchShift = playbackPitchShift.value,
            reverb = playbackReverb.value,
            muffle = playbackMuffle.value,
            circle = playbackCircle.value,
        )
        themeMode.value = runCatching {
            ThemeMode.valueOf(prefs.getString(KEY_THEME, null) ?: "DARK")
        }.getOrDefault(ThemeMode.DARK)

        colorPalette.value = runCatching {
            ChordPlayPalette.valueOf(prefs.getString(KEY_COLOR_PALETTE, null) ?: ChordPlayPalette.DYNAMIC_ARTWORK.name)
        }.getOrDefault(ChordPlayPalette.DYNAMIC_ARTWORK)
        autoplay.value = prefs.getBoolean(KEY_AUTOPLAY, true)
        shuffleEnabled.value = prefs.getBoolean(KEY_SHUFFLE_ENABLED, false)
        repeatMode.value = prefs.getInt(KEY_REPEAT_MODE, Player.REPEAT_MODE_OFF)
        showNerdStats.value = prefs.getBoolean(KEY_NERD_STATS, false)
        performanceRefreshRate.value = normalizePerformanceRefreshRate(
            prefs.getInt(KEY_PERFORMANCE_REFRESH_RATE, DEFAULT_PERFORMANCE_REFRESH_RATE),
        )
        displayDensityScale.value = prefs.getFloat(KEY_DISPLAY_DENSITY_SCALE, DEFAULT_DISPLAY_DENSITY_SCALE)
            .coerceIn(MIN_DISPLAY_DENSITY_SCALE, MAX_DISPLAY_DENSITY_SCALE)
        playerAnimationSpeed.value = prefs.getFloat(KEY_PLAYER_ANIMATION_SPEED, DEFAULT_PLAYER_ANIMATION_SPEED)
            .coerceIn(MIN_PLAYER_ANIMATION_SPEED, MAX_PLAYER_ANIMATION_SPEED)
        miniplayerAnimationSpeed.value = prefs.getFloat(KEY_MINIPLAYER_ANIMATION_SPEED, DEFAULT_MINIPLAYER_ANIMATION_SPEED)
            .coerceIn(MIN_MINIPLAYER_ANIMATION_SPEED, MAX_MINIPLAYER_ANIMATION_SPEED)
        navTabs.value = readOrdered(
            prefs.getString(KEY_NAV_TABS, null),
            NavPage.pillPages,
            NavPage.pillPages.toSet(),
            defaultOrder = NavPage.defaultOrder,
        ) { name -> NavPage.entries.firstOrNull { it.name == name } }.let(::ensureOneTab)
        stopOnTaskRemoved.value = prefs.getBoolean(KEY_STOP_ON_TASK_REMOVED, false)
        hideVolumeBar.value = prefs.getBoolean(KEY_HIDE_VOLUME_BAR, false)
        hideSongStatus.value = prefs.getBoolean(KEY_HIDE_SONG_STATUS, false)
        hideLyricsPreview.value = prefs.getBoolean(KEY_HIDE_LYRICS_PREVIEW, false)
        swipeToPlayNext.value = prefs.getBoolean(KEY_SWIPE_TO_PLAY_NEXT, false)
        dontRepeatSuggestions.value = prefs.getBoolean(KEY_DONT_REPEAT_SUGGESTIONS, false)
        preferMusicOnly.value = prefs.getBoolean(KEY_PREFER_MUSIC_ONLY, false)
        betterYtAlgoEnabled.value = prefs.getBoolean(KEY_BETTER_YT_ALGO_ENABLED, false)
        directSourceStream.value = prefs.getBoolean(KEY_DIRECT_SOURCE_STREAM, false)
        sponsorBlockEnabled.value = prefs.getBoolean(KEY_SPONSORBLOCK_ENABLED, false)
        sponsorBlockSkipMode.value = com.music.bitchord.data.sponsorblock.SponsorBlock.SkipMode.of(
            prefs.getString(KEY_SPONSORBLOCK_SKIP_MODE, null),
        )
        sponsorBlockCategories.value = prefs.getStringSet(KEY_SPONSORBLOCK_CATEGORIES, null)?.toSet()
            ?: com.music.bitchord.data.sponsorblock.SponsorBlock.Category.defaultKeys
        sponsorBlockPodcasts.value = prefs.getBoolean(KEY_SPONSORBLOCK_PODCASTS, false)
        sponsorBlockToast.value = prefs.getBoolean(KEY_SPONSORBLOCK_TOAST, true)
        lockScreenPlayer.value = prefs.getBoolean(KEY_LOCK_SCREEN_PLAYER, false)
        lockScreenWhenPaused.value = prefs.getBoolean(KEY_LOCK_SCREEN_WHEN_PAUSED, false)
        lockScreenLargeClock.value = prefs.getBoolean(KEY_LOCK_SCREEN_LARGE_CLOCK, true)
        lockScreenAnimatedArtwork.value = prefs.getBoolean(KEY_LOCK_SCREEN_ANIMATED_ARTWORK, true)
        lockScreenTallArtwork.value = prefs.getBoolean(KEY_LOCK_SCREEN_TALL_ARTWORK, true)
        lockScreenQuickActions.value = prefs.getBoolean(KEY_LOCK_SCREEN_QUICK_ACTIONS, true)
        lockScreenKeepAwake.value = prefs.getBoolean(KEY_LOCK_SCREEN_KEEP_AWAKE, false)
        val rawLockSeekbar = prefs.getString(KEY_LOCK_SCREEN_SEEKBAR_STYLE, null)
        lockScreenSeekbarStyle.value = if (rawLockSeekbar == null || rawLockSeekbar == "follow") {
            null
        } else {
            ProgressBarStyle.fromStorage(rawLockSeekbar)
        }
        lockScreenGlassStyle.value = LockScreenGlassStyle.fromStorage(
            prefs.getString(KEY_LOCK_SCREEN_GLASS_STYLE, null),
        )
        lockScreenClockScale.value = prefs.getFloat(KEY_LOCK_SCREEN_CLOCK_SCALE, 1.0f).coerceIn(1.0f, 1.7f)
        youtubePremiumAudio.value = prefs.getBoolean(KEY_YOUTUBE_PREMIUM_AUDIO, false)
        signatureApiEnabled.value = prefs.getBoolean(KEY_SIGNATURE_API_ENABLED, false)
        signatureApiUrl.value = normalizeSignatureApiUrl(prefs.getString(KEY_SIGNATURE_API_URL, "").orEmpty())
        lyricsCardLogo.value = prefs.getBoolean(KEY_LYRICS_CARD_LOGO, true)
        hideHomeVideos.value = prefs.getBoolean(KEY_HIDE_HOME_VIDEOS, false)
        squareVideoThumbnails.value = prefs.getBoolean(KEY_SQUARE_VIDEO_THUMBNAILS, false)
        videoFullBleed.value = prefs.getBoolean(KEY_VIDEO_FULL_BLEED, true)
        videoFill.value = prefs.getBoolean(KEY_VIDEO_FILL, false)
        smartVersionAlignment.value = prefs.getBoolean(KEY_SMART_VERSION_ALIGNMENT, true)
        val legacyLiquidGlass = prefs.getBoolean(KEY_LIQUID_GLASS, false)
        dockStyle.value = prefs.getString(KEY_DOCK_STYLE, null)?.let {
            runCatching { DockStyle.valueOf(it) }.getOrNull()
        } ?: if (legacyLiquidGlass) DockStyle.LIQUID else DockStyle.ADAPTIVE
        val migratedSurfaceStyle = prefs.getString(KEY_SURFACE_STYLE, null)?.let {
            runCatching { SurfaceStyle.valueOf(it) }.getOrNull()
        } ?: when {
            legacyLiquidGlass || dockStyle.value == DockStyle.LIQUID -> SurfaceStyle.LIQUID_GLASS
            dockStyle.value == DockStyle.NORMAL -> SurfaceStyle.SOLID
            else -> SurfaceStyle.FROST
        }.also { migrated ->
            prefs.edit().putString(KEY_SURFACE_STYLE, migrated.name).apply()
        }
        surfaceStyle.value = migratedSurfaceStyle
        syncSurfaceStyleToNowPlaying.value = prefs.getBoolean(KEY_SYNC_SURFACE_STYLE_TO_NOW_PLAYING, true)
        nowPlayingSurfaceStyle.value = prefs.getString(KEY_NOW_PLAYING_SURFACE_STYLE, null)?.let {
            runCatching { SurfaceStyle.valueOf(it) }.getOrNull()
        } ?: migratedSurfaceStyle
        liquidGlass.value = migratedSurfaceStyle.isLiquidLike
        adaptiveDockBlurIntensity.value = prefs.getFloat(
            KEY_ADAPTIVE_DOCK_BLUR_INTENSITY,
            DEFAULT_ADAPTIVE_DOCK_BLUR_INTENSITY,
        ).coerceIn(0f, 1f)
        liquidGlassIntensity.value = prefs.getFloat(KEY_LIQUID_GLASS_INTENSITY, 0.75f).coerceIn(0.1f, 1f)
        opticalGlassV3Blur.value = prefs.getFloat(KEY_OPTICAL_GLASS_V3_BLUR, 0f).coerceIn(0f, 1f)
        opticalGlassV3Depth.value = prefs.getFloat(
            KEY_OPTICAL_GLASS_V3_DEPTH,
            DEFAULT_OPTICAL_GLASS_V3_DEPTH,
        ).coerceIn(0f, 1f)
        lyricsBlur.value = prefs.getBoolean(KEY_LYRICS_BLUR, true)
        lyricsOffsetMs.value = 0
        if (prefs.contains(KEY_LYRICS_OFFSET_MS)) {
            prefs.edit().remove(KEY_LYRICS_OFFSET_MS).apply()
        }
        translationLanguage.value = prefs.getString(KEY_TRANSLATION_LANGUAGE, "").orEmpty()
        contentCountry.value = prefs.getString(KEY_CONTENT_COUNTRY, "").orEmpty()
        val rawCoverAnim = prefs.getString(KEY_COVER_ANIMATION, null)
        coverAnimation.value = when (rawCoverAnim) {
            null -> CoverAnimationMode.DIRECTIONAL_SWEEP
            "FADE", "THREE_D_FADE" -> {
                prefs.edit().putString(KEY_COVER_ANIMATION, CoverAnimationMode.DIRECTIONAL_SWEEP.name).apply()
                CoverAnimationMode.DIRECTIONAL_SWEEP
            }
            else -> runCatching { CoverAnimationMode.valueOf(rawCoverAnim) }
                .getOrDefault(CoverAnimationMode.DIRECTIONAL_SWEEP)
        }
        val rawMiniPlayerTimeline = prefs.getString(KEY_MINIPLAYER_TIMELINE_STYLE, null)
        miniPlayerTimelineStyle.value = if (rawMiniPlayerTimeline == null) {
            MiniPlayerTimelineStyle.AURORA_WAVE
        } else {
            runCatching { MiniPlayerTimelineStyle.valueOf(rawMiniPlayerTimeline) }
                .getOrDefault(MiniPlayerTimelineStyle.AURORA_WAVE)
        }
        val rawPlayerWaveStyle = prefs.getString(KEY_PLAYER_WAVE_STYLE, null)
        playerWaveStyle.value = if (rawPlayerWaveStyle == null) {
            PlayerWaveStyle.AURORA_SILK
        } else {
            runCatching { PlayerWaveStyle.valueOf(rawPlayerWaveStyle) }
                .getOrDefault(PlayerWaveStyle.AURORA_SILK)
        }
        val rawProgressBarStyle = prefs.getString(KEY_PROGRESS_BAR_STYLE, null)
        progressBarStyle.value = if (rawProgressBarStyle == null || rawProgressBarStyle == "wave") {
            ProgressBarStyle.fromPlayerWaveStyle(playerWaveStyle.value)
        } else {
            ProgressBarStyle.fromStorage(rawProgressBarStyle)
        }
        squiggleFrequency.value = clampSquiggleFrequency(prefs.getFloat(KEY_SQUIGGLE_FREQUENCY, 1.0f))
        squiggleAmplitude.value = clampSquiggleAmplitude(prefs.getFloat(KEY_SQUIGGLE_AMPLITUDE, 1.0f))
        squiggleStrokeWidthDp.value = clampWaveStrokeWidthDp(prefs.getFloat(KEY_SQUIGGLE_STROKE_WIDTH_DP, DEFAULT_WAVE_STROKE_WIDTH_DP))
        squiggleSpeed.value = prefs.getFloat(KEY_SQUIGGLE_SPEED, 1.0f).coerceIn(0.0f, 2.2f)
        silkStrandsStrokeWidthDp.value = clampWaveStrokeWidthDp(prefs.getFloat(KEY_SILK_STRANDS_STROKE_WIDTH_DP, DEFAULT_WAVE_STROKE_WIDTH_DP))
        neonWaveStrokeWidthDp.value = clampWaveStrokeWidthDp(prefs.getFloat(KEY_NEON_WAVE_STROKE_WIDTH_DP, DEFAULT_WAVE_STROKE_WIDTH_DP))
        oneUiWaveHeight.value = clampOneUiWaveHeight(prefs.getFloat(KEY_ONE_UI_WAVE_HEIGHT, 1.0f))
        oneUiWaveSpeed.value = clampOneUiWaveSpeed(prefs.getFloat(KEY_ONE_UI_WAVE_SPEED, 1.0f))
        oneUiProgressVariant.value = OneUiProgressVariant.fromStorage(prefs.getString(KEY_ONE_UI_PROGRESS_VARIANT, null))
        playerElasticConfig.value = PlayerElasticConfig(
            enabled = prefs.getBoolean(KEY_PLAYER_ELASTIC_ENABLED, true),
            podcastEnabled = prefs.getBoolean(KEY_PLAYER_ELASTIC_PODCAST_ENABLED, true),
            playPillInteraction = prefs.getBoolean(KEY_PLAYER_ELASTIC_PLAY_PILL, true),
            shuffle = prefs.getBoolean(KEY_PLAYER_ELASTIC_SHUFFLE, true),
            previous = prefs.getBoolean(KEY_PLAYER_ELASTIC_PREVIOUS, true),
            playPause = prefs.getBoolean(KEY_PLAYER_ELASTIC_PLAY_PAUSE, true),
            next = prefs.getBoolean(KEY_PLAYER_ELASTIC_NEXT, true),
            repeat = prefs.getBoolean(KEY_PLAYER_ELASTIC_REPEAT, true),
            lyrics = prefs.getBoolean(KEY_PLAYER_ELASTIC_LYRICS, true),
            qualityPill = prefs.getBoolean(KEY_PLAYER_ELASTIC_QUALITY_PILL, true),
            queue = prefs.getBoolean(KEY_PLAYER_ELASTIC_QUEUE, true),
        )
        if (prefs.contains("cover_follows_automix")) {
            prefs.edit().remove("cover_follows_automix").apply()
        }
        animatedCanvas.value = prefs.getBoolean(KEY_ANIMATED_CANVAS, true)
        speedDialWidgetStyle.value = runCatching {
            val raw = prefs.getString(KEY_SPEED_DIAL_WIDGET_STYLE, null)
            if (raw.isNullOrBlank()) SpeedDialWidgetStyle.FROSTED_GLASS
            else SpeedDialWidgetStyle.valueOf(raw)
        }.getOrDefault(SpeedDialWidgetStyle.FROSTED_GLASS)
        canvasOverCellular.value = prefs.getBoolean(KEY_CANVAS_OVER_CELLULAR, true)
        spotifyCanvasAutoHide.value = prefs.getBoolean(KEY_SPOTIFY_CANVAS_AUTO_HIDE, false)
        canvasProviderOrder.value = if (prefs.contains(KEY_CANVAS_PROVIDER_ORDER)) {
            CanvasProvider.parse(prefs.getString(KEY_CANVAS_PROVIDER_ORDER, null))
        } else {
            CanvasProvider.defaultOrder
        }
        disabledCanvasProviders.value = prefs.getString(KEY_DISABLED_CANVAS_PROVIDERS, "")
            .orEmpty()
            .split(',')
            .mapNotNull { token ->
                val trimmed = token.trim()
                if (trimmed.isEmpty()) null
                else CanvasProvider.entries.firstOrNull { it.name == trimmed }
            }
            .toSet()
        prioritizeSpotifyCanvas.value =
            canvasProviderOrder.value.firstOrNull() == CanvasProvider.SPOTIFY
        fullBleedArtwork.value = prefs.getBoolean(KEY_FULL_BLEED_ARTWORK, true)
        tapArtworkToToggleFullScreen.value = prefs.getBoolean(KEY_TAP_TOGGLE_FULL_BLEED_ARTWORK, true)
        legacyMeshGradient.value = prefs.getBoolean(KEY_LEGACY_MESH_GRADIENT, false)
        liveBlur.value = prefs.getBoolean(KEY_LIVE_BLUR, false)
        crashDiagnosticsEnabled.value = prefs.getBoolean(KEY_CRASH_DIAGNOSTICS_ENABLED, false)
        readPerformanceState()

        playerInterfaceStyle.value = runCatching {
            PlayerInterfaceStyle.valueOf(prefs.getString(KEY_PLAYER_INTERFACE_STYLE, null) ?: PlayerInterfaceStyle.WAVEPLAY.name)
        }.getOrDefault(PlayerInterfaceStyle.WAVEPLAY)
        playerLayoutMode.value = runCatching {
            PlayerLayoutMode.valueOf(prefs.getString(KEY_PLAYER_LAYOUT_MODE, null) ?: PlayerLayoutMode.MODERN_AMBIENT.name)
        }.getOrDefault(PlayerLayoutMode.MODERN_AMBIENT)
        playerOptionsStyle.value = runCatching {
            PlayerOptionsStyle.valueOf(prefs.getString(KEY_PLAYER_OPTIONS_STYLE, null) ?: PlayerOptionsStyle.SCROLLING_PILLS.name)
        }.getOrDefault(PlayerOptionsStyle.SCROLLING_PILLS)
        fullscreenArtworkLyricsStyle.value = runCatching {
            FullscreenArtworkLyricsStyle.valueOf(prefs.getString(KEY_FULLSCREEN_ARTWORK_LYRICS_STYLE, null) ?: FullscreenArtworkLyricsStyle.PLAYER_STRIP.name)
        }.getOrDefault(FullscreenArtworkLyricsStyle.PLAYER_STRIP)
        songSwipeRightAction.value = runCatching {
            SongSwipeAction.valueOf(prefs.getString(KEY_SONG_SWIPE_RIGHT_ACTION, null) ?: SongSwipeAction.PLAY_NEXT.name)
        }.getOrDefault(SongSwipeAction.PLAY_NEXT)
        songSwipeLeftAction.value = runCatching {
            SongSwipeAction.valueOf(prefs.getString(KEY_SONG_SWIPE_LEFT_ACTION, null) ?: SongSwipeAction.ADD_TO_QUEUE.name)
        }.getOrDefault(SongSwipeAction.ADD_TO_QUEUE)
        songSwipeLeftCustomized.value = prefs.contains(KEY_SONG_SWIPE_LEFT_ACTION)
        enableBreathingAura.value = prefs.getBoolean(KEY_ENABLE_BREATHING_AURA, true)
        landscapeFontScale.value = runCatching {
            LandscapeFontScale.valueOf(prefs.getString(KEY_LANDSCAPE_FONT_SCALE, null) ?: LandscapeFontScale.LARGE.name)
        }.getOrDefault(LandscapeFontScale.LARGE)

        val savedLyricsStyle = LyricsCustomStyle(
            fontChoice = runCatching {
                LyricsFontChoice.valueOf(prefs.getString(KEY_LYRICS_FONT_CHOICE, null) ?: "")
            }.getOrDefault(LyricsFontChoice.DEFAULT),
            sizeScale = runCatching {
                LyricsSizeScale.valueOf(prefs.getString(KEY_LYRICS_SIZE_SCALE, null) ?: "")
            }.getOrDefault(LyricsSizeScale.STANDARD),
            customFontScale = if (prefs.contains(KEY_LYRICS_CUSTOM_FONT_SCALE)) {
                prefs.getFloat(KEY_LYRICS_CUSTOM_FONT_SCALE, 1.0f)
            } else null,
            weightChoice = runCatching {
                LyricsWeightChoice.valueOf(prefs.getString(KEY_LYRICS_WEIGHT_CHOICE, null) ?: "")
            }.getOrDefault(LyricsWeightChoice.HEAVY),
            centerAligned = prefs.getBoolean(KEY_LYRICS_CENTER_ALIGNED, false),
            highlightPosition = runCatching {
                com.music.bitchord.ui.player.LyricsHighlightPosition.valueOf(
                    prefs.getString(KEY_LYRICS_HIGHLIGHT_POSITION, null) ?: ""
                )
            }.getOrDefault(com.music.bitchord.ui.player.LyricsHighlightPosition.UPPER_CENTER),
            customFontName = prefs.getString(KEY_LYRICS_CUSTOM_FONT_NAME, null),
            customFontPath = prefs.getString(KEY_LYRICS_CUSTOM_FONT_PATH, null),
        )
        LyricsStyleManager.setInitialStyle(savedLyricsStyle)
        LyricsStyleManager.setPersister { style ->
            val editor = prefs.edit()
                .putString(KEY_LYRICS_FONT_CHOICE, style.fontChoice.name)
                .putString(KEY_LYRICS_SIZE_SCALE, style.sizeScale.name)
                .putString(KEY_LYRICS_WEIGHT_CHOICE, style.weightChoice.name)
                .putBoolean(KEY_LYRICS_CENTER_ALIGNED, style.centerAligned)
                .putString(KEY_LYRICS_HIGHLIGHT_POSITION, style.highlightPosition.name)
                .putString(KEY_LYRICS_CUSTOM_FONT_NAME, style.customFontName)
                .putString(KEY_LYRICS_CUSTOM_FONT_PATH, style.customFontPath)
            val scale = style.customFontScale
            if (scale != null) {
                editor.putFloat(KEY_LYRICS_CUSTOM_FONT_SCALE, scale)
            } else {
                editor.remove(KEY_LYRICS_CUSTOM_FONT_SCALE)
            }
            editor.apply()
        }
        lastPlayerScreen.value = runCatching {
            LastPlayerScreen.valueOf(
                prefs.getString(KEY_LAST_PLAYER_SCREEN, null) ?: LastPlayerScreen.MAIN.name,
            )
        }.getOrDefault(LastPlayerScreen.MAIN)
        playAlongTuning.value = runCatching {
            GuitarTuning.valueOf(
                prefs.getString(KEY_PLAY_ALONG_TUNING, null) ?: GuitarTuning.STANDARD.name,
            )
        }.getOrDefault(GuitarTuning.STANDARD)
        playAlongShowFingerNumbers.value = prefs.getBoolean(KEY_PLAY_ALONG_FINGER_NUMBERS, true)
        playAlongLeftHanded.value = prefs.getBoolean(KEY_PLAY_ALONG_LEFT_HANDED, false)
        playAlongNeuralModelEnabled.value = prefs.getBoolean(KEY_PLAY_ALONG_NEURAL_MODEL, false)
        syncedLyrics.value = prefs.getBoolean(KEY_SYNCED_LYRICS, true)
        lyricsSources.value = readLyricsSources()
        lyricsSourceOrder.value = readLyricsSourceOrder()
        prioritizeSyllableSync.value = prefs.getBoolean(KEY_PRIORITIZE_SYLLABLE_SYNC, false)
        readSongLyricsProviders()
        audioCacheLimitBytes.value = clampCacheLimit(prefs.getLong(KEY_CACHE_LIMIT, DEFAULT_CACHE_LIMIT_BYTES))
        showCacheFolder.value = prefs.getBoolean(KEY_SHOW_CACHE_FOLDER, true)
        lastfmEnabled.value = prefs.getBoolean(KEY_LASTFM_ENABLED, false)
        lastfmUsername.value = prefs.getString(KEY_LASTFM_USERNAME, "").orEmpty()
        lastfmSessionKey.value = readSecret(KEY_LASTFM_SESSION_KEY)
        lastfmApiKey.value = readSecret(KEY_LASTFM_API_KEY).ifBlank {
            BuildConfig.LASTFM_API_KEY.trim()
        }
        lastfmSecret.value = readSecret(KEY_LASTFM_SECRET).ifBlank {
            BuildConfig.LASTFM_SECRET.trim()
        }
        lastfmEndpoint.value = prefs.getString(KEY_LASTFM_ENDPOINT, "").orEmpty()
        lastfmScrobbleEnabled.value = prefs.getBoolean(KEY_LASTFM_SCROBBLE_ENABLED, false)
        lastfmNowPlaying.value = prefs.getBoolean(KEY_LASTFM_NOW_PLAYING, false) && lastfmScrobbleEnabled.value
        lastfmPrimaryArtistOnly.value = prefs.getBoolean(KEY_LASTFM_PRIMARY_ARTIST_ONLY, false)
        scrobbleMinDuration.value = prefs.getInt(KEY_SCROBBLE_MIN_DURATION, 30)
        scrobbleDelayPercent.value = prefs.getFloat(KEY_SCROBBLE_DELAY_PERCENT, 0.5f)
        scrobbleDelaySeconds.value = prefs.getInt(KEY_SCROBBLE_DELAY_SECONDS, 180)
        listenBrainzEnabled.value = prefs.getBoolean(KEY_LISTENBRAINZ_ENABLED, false)
        listenBrainzToken.value = readSecret(KEY_LISTENBRAINZ_TOKEN)
        listenBrainzPrimaryArtistOnly.value = prefs.getBoolean(KEY_LISTENBRAINZ_PRIMARY_ARTIST_ONLY, false)
        spotifySpdcToken.value = readSecret(KEY_SPOTIFY_SPDC_TOKEN)
        replayGenres.value = prefs.getBoolean(KEY_REPLAY_GENRES, true)
        filterNonMusicAudio.value = prefs.getBoolean(KEY_FILTER_NON_MUSIC_AUDIO, true)
        localMusicSort.value = readLocalMusicSort(KEY_LOCAL_MUSIC_SORT)
        downloadedMusicSort.value = readLocalMusicSort(KEY_DOWNLOADED_MUSIC_SORT)
        localMusicViewType.value = readLibraryViewType(KEY_LOCAL_MUSIC_VIEW_TYPE)
        downloadedMusicViewType.value = readLibraryViewType(KEY_DOWNLOADED_MUSIC_VIEW_TYPE)
        appDesignStyle.value = prefs.getString(KEY_APP_DESIGN_STYLE, null)
            ?.let { saved -> runCatching { AppDesignStyle.valueOf(saved) }.getOrNull() }
            ?: AppDesignStyle.CHORDPLAY
        showSettingsLivePreviews.value = prefs.getBoolean(KEY_SHOW_SETTINGS_LIVE_PREVIEWS, true)
        keepScreenOn.value = prefs.getBoolean(KEY_KEEP_SCREEN_ON, false)
        keepScreenOnDuration.value = prefs.getString(KEY_KEEP_SCREEN_ON_DURATION, null)
            ?.let { saved -> runCatching { KeepScreenOnDuration.valueOf(saved) }.getOrNull() }
            ?: KeepScreenOnDuration.FIVE_MINUTES
        val hideAi = prefs.getBoolean(KEY_HIDE_AI_MUSIC, false)
        if (hideAi != hideAiMusic.value) {
            hideAiMusic.value = hideAi
            com.music.bitchord.data.aimusic.HideAiMusic.apply(hideAi)
        }
        homeRecentsViewType.value = readLibraryViewType(KEY_HOME_RECENTS_VIEW_TYPE)
        librarySort.value = prefs.getString(KEY_LIBRARY_SORT, null)
            ?.let { saved -> LibrarySort.entries.firstOrNull { it.name == saved } }
            ?: LibrarySort.DEFAULT
        artistSort.value = prefs.getString(KEY_ARTIST_SORT, null)
            ?.let { saved -> ArtistSort.entries.firstOrNull { it.name == saved } }
            ?: ArtistSort.DEFAULT
        libraryViewMode.value = prefs.getString(KEY_LIBRARY_VIEW_MODE, null)
            ?.let { saved -> LibraryViewMode.entries.firstOrNull { it.name == saved } }
            ?: LibraryViewMode.GRID
        librarySourceFilter.value = prefs.getString(KEY_LIBRARY_SOURCE_FILTER, null)
            ?.let { saved -> LibrarySourceFilter.entries.firstOrNull { it.name == saved } }
            ?: LibrarySourceFilter.ALL
        speedDialLayoutMode.value = prefs.getString(KEY_SPEED_DIAL_LAYOUT_MODE, null)
            ?.let { saved ->
                when (saved) {
                    "COMPACT_CAROUSEL" -> SpeedDialLayoutMode.ONE_BY_FOUR_LIST
                    "THREE_BY_FOUR" -> SpeedDialLayoutMode.THREE_BY_THREE
                    "TWO_BY_THREE" -> SpeedDialLayoutMode.TWO_BY_FOUR
                    else -> SpeedDialLayoutMode.entries.firstOrNull { it.name == saved }
                }
            }
            ?: SpeedDialLayoutMode.THREE_BY_THREE
        speedDialSource.value = prefs.getString(KEY_SPEED_DIAL_SOURCE, null)
            ?.let { saved -> SpeedDialSource.entries.firstOrNull { it.name == saved } }
            ?: SpeedDialSource.SMART_BLEND
        speedDialTileStyle.value = prefs.getString(KEY_SPEED_DIAL_TILE_STYLE, null)
            ?.let { saved -> SpeedDialTileStyle.entries.firstOrNull { it.name == saved } }
            ?: SpeedDialTileStyle.FROSTED_GLASS
        speedDialShowLabels.value = prefs.getBoolean(KEY_SPEED_DIAL_SHOW_LABELS, true)
        speedDialLabelOverrides.value = prefs.getStringSet(KEY_SPEED_DIAL_LABEL_OVERRIDES, emptySet())?.toSet().orEmpty()
        speedDialShowPinBadge.value = prefs.getBoolean(KEY_SPEED_DIAL_SHOW_PIN_BADGE, true)
        speedDialShowMixes.value = prefs.getBoolean(KEY_SPEED_DIAL_SHOW_MIXES, true)
        speedDialShowArtists.value = prefs.getBoolean(KEY_SPEED_DIAL_SHOW_ARTISTS, false)
        speedDialShowChordWave.value = prefs.getBoolean(KEY_SPEED_DIAL_SHOW_CHORD_WAVE, true)
        hiddenSpeedDialIds.value = prefs.getStringSet(KEY_HIDDEN_SPEED_DIAL_IDS, emptySet())?.toSet().orEmpty()
        detailSongSorts.value = readDetailSongSorts()
        amoledDarkMode.value = prefs.getBoolean("amoled_dark_mode", false)
        val today = java.time.LocalDate.now()
        val activeSeason = com.music.bitchord.ui.theme.SeasonalThemeState.resolveForDate(
            month = today.monthValue,
            dayOfMonth = today.dayOfMonth,
        )
        val seasonalEnabled = activeSeason != com.music.bitchord.ui.theme.SeasonalTheme.OFF
        seasonalThemeEnabled.value = seasonalEnabled
        prefs.edit().putBoolean("seasonal_theme_enabled", seasonalEnabled).apply()
        com.music.bitchord.ui.theme.SeasonalThemeState.setTheme(activeSeason)
        val savedIcon = prefs.getString("app_icon_variant", null)
            ?.let { saved -> AppIconVariant.entries.firstOrNull { it.name == saved } }
        val resolvedIcon = savedIcon
            ?: if (activeSeason == com.music.bitchord.ui.theme.SeasonalTheme.WINTER) {
                AppIconVariant.WINTER
            } else {
                AppIconVariant.DEFAULT
            }
        appIcon.value = resolvedIcon
        enaIconsUnlocked.value = prefs.getBoolean("ena_icons_unlocked", false) || resolvedIcon.isEnaSecret
        val isNewYearActive = activeSeason == com.music.bitchord.ui.theme.SeasonalTheme.NEW_YEAR
        newYearIconsUnlocked.value = isNewYearActive || resolvedIcon.isNewYearExclusive
        showNewYearBanner.value = isNewYearActive &&
            prefs.getInt(KEY_NEW_YEAR_BANNER_HANDLED_YEAR, 0) != today.year
        if (::appContext.isInitialized) {
            com.music.bitchord.ui.theme.SeasonalIconManager.applyVariant(appContext, resolvedIcon)
        }
        appFontChoice.value = prefs.getString("app_font_choice", null)
            ?.let { s -> AppFontChoice.entries.firstOrNull { it.name == s } } ?: AppFontChoice.APPLE_SF_PRO
        videoQuality.value = prefs.getString("video_quality", null)
            ?.let { s -> VideoQuality.entries.firstOrNull { it.name == s } } ?: VideoQuality.AUTO
        val savedTitleOrder = prefs.getString(KEY_HOME_SHELF_ORDER, null)
        homeShelfOrder.value = if (savedTitleOrder.isNullOrEmpty()) {
            emptyList()
        } else {
            savedTitleOrder.split("\u001F").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        }
        val savedHiddenTitles = prefs.getStringSet(KEY_HIDDEN_HOME_SHELVES, null)
        val resolvedHidden = if (savedHiddenTitles != null) {
            savedHiddenTitles.toSet()
        } else {
            // Preserve Speed Dial hide preference from earlier enum-based builds without
            // pulling coarse HomeShelfKey enum names into title-based ordering.
            // Quick picks stays turned off by default until the user enables it.
            val legacyDisabled = prefs.getStringSet("disabled_home_shelves", null).orEmpty()
            buildSet {
                add(DEFAULT_QUICK_PICKS_SHELF_TITLE)
                if (HomeShelfKey.SPEED_DIAL.name in legacyDisabled) {
                    add(HomeShelfSlot.SPEED_DIAL)
                }
            }
        }
        hiddenHomeShelves.value = resolvedHidden
        val savedPlayerCardOrder = prefs.getString(KEY_PLAYER_CARD_ORDER, null)
        playerCardOrder.value = if (savedPlayerCardOrder.isNullOrEmpty()) {
            com.music.bitchord.ui.player.PlayerCardSlot.DEFAULT_ORDER
        } else {
            com.music.bitchord.ui.player.orderPlayerCardIds(
                savedPlayerCardOrder.split("\u001F").map { it.trim() }.filter { it.isNotEmpty() },
            )
        }
        hiddenPlayerCards.value = prefs.getStringSet(KEY_HIDDEN_PLAYER_CARDS, null)?.toSet().orEmpty()
        val savedPodcastOrder = prefs.getString(KEY_PODCAST_SHELF_ORDER, null)
        podcastShelfOrder.value = if (savedPodcastOrder.isNullOrEmpty()) {
            emptyList()
        } else {
            savedPodcastOrder.split("\u001F").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        }
        hiddenPodcastShelves.value = prefs.getStringSet(KEY_HIDDEN_PODCAST_SHELVES, null)?.toSet().orEmpty()
        homeMelodyVisible.value = prefs.getBoolean(KEY_HOME_MELODY_VISIBLE, true) &&
            HomeShelfSlot.MELODY !in resolvedHidden
        homeReplayVisible.value = prefs.getBoolean(KEY_HOME_REPLAY_VISIBLE, true) &&
            HomeShelfSlot.REPLAY !in resolvedHidden
        libraryReplayVisible.value = prefs.getBoolean(KEY_LIBRARY_REPLAY_VISIBLE, true)
        replayDurationFormat.value = prefs.getString(KEY_REPLAY_DURATION_FORMAT, null)
            ?.let { saved -> ReplayDurationFormat.entries.firstOrNull { it.name == saved } }
            ?: ReplayDurationFormat.MINUTES
        val legacyLocalFolder = prefs.getString(KEY_LOCAL_MUSIC_FOLDER_URI, "").orEmpty()
        val hasUseAllKey = prefs.contains(KEY_LOCAL_MUSIC_USE_ALL_FOLDERS)
        val migratedFolders = migrateLegacyLocalFolder(
            legacyUri = legacyLocalFolder,
            hasUseAllKey = hasUseAllKey,
            savedUseAll = prefs.getBoolean(KEY_LOCAL_MUSIC_USE_ALL_FOLDERS, true),
            savedSelected = prefs.getStringSet(KEY_LOCAL_MUSIC_SELECTED_FOLDERS, null),
            savedCustomSaf = prefs.getStringSet(KEY_LOCAL_MUSIC_CUSTOM_SAF_URIS, null),
        )
        localMusicUseAllFolders.value = migratedFolders.useAllFolders
        localMusicSelectedFolders.value = migratedFolders.selectedFolders
        localMusicCustomSafUris.value = migratedFolders.customSafUris
        localMusicFolderUri.value = ""
        if (!hasUseAllKey && legacyLocalFolder.isNotBlank()) {
            prefs.edit()
                .putBoolean(KEY_LOCAL_MUSIC_USE_ALL_FOLDERS, migratedFolders.useAllFolders)
                .putStringSet(KEY_LOCAL_MUSIC_SELECTED_FOLDERS, HashSet(migratedFolders.selectedFolders))
                .putStringSet(KEY_LOCAL_MUSIC_CUSTOM_SAF_URIS, HashSet(migratedFolders.customSafUris))
                .putString(KEY_LOCAL_MUSIC_FOLDER_URI, "")
                .apply()
        }
        webdavUrl.value = prefs.getString(KEY_WEBDAV_URL, "").orEmpty()
        webdavUsername.value = prefs.getString(KEY_WEBDAV_USERNAME, "").orEmpty()
        webdavPassword.value = authStore.webdavPassword.orEmpty()
        smbHost.value = prefs.getString(KEY_SMB_HOST, "").orEmpty()
        smbShare.value = prefs.getString(KEY_SMB_SHARE, "").orEmpty()
        smbBasePath.value = prefs.getString(KEY_SMB_BASE_PATH, "").orEmpty()
        smbUsername.value = prefs.getString(KEY_SMB_USERNAME, "").orEmpty()
        smbPassword.value = authStore.smbPassword.orEmpty()
        com.music.bitchord.data.smb.SmbAuth.update(
            smbHost.value,
            smbShare.value,
            smbBasePath.value,
            smbUsername.value,
            smbPassword.value,
        )
        publishWebDavAuth()
        pinnedPlaylists.value = readPinnedPlaylists()
        pinnedSpeedDialItems.value = readPinnedSpeedDial()
        customPalettes.value = readCustomPalettes()
        val savedActiveCustomPaletteId = prefs.getString(KEY_ACTIVE_CUSTOM_PALETTE_ID, null)
        activeCustomPaletteId.value = if (savedActiveCustomPaletteId != null && customPalettes.value.any { it.id == savedActiveCustomPaletteId }) {
            savedActiveCustomPaletteId
        } else {
            null
        }
        syncPlayerPresetWithHome.value = prefs.getBoolean(KEY_SYNC_PLAYER_PRESET_WITH_HOME, true)
        val savedNowPlayingId = prefs.getString(KEY_ACTIVE_NOW_PLAYING_PALETTE_ID, null)
        activeNowPlayingPaletteId.value = if (savedNowPlayingId != null && customPalettes.value.any { it.id == savedNowPlayingId }) {
            savedNowPlayingId
        } else {
            null
        }
        chordplayPlaylistIds.value = prefs.getStringSet(KEY_CHORDPLAY_PLAYLIST_IDS, emptySet())?.toSet().orEmpty()
        discordToken.value = authStore.discordToken.orEmpty()
        discordUsername.value = prefs.getString(KEY_DISCORD_USERNAME, "").orEmpty()
        discordName.value = prefs.getString(KEY_DISCORD_NAME, "").orEmpty()
        discordAvatar.value = prefs.getString(KEY_DISCORD_AVATAR, "").orEmpty()
        discordRpcEnabled.value = prefs.getBoolean(KEY_DISCORD_RPC_ENABLED, true)
        discordUseDetails.value = prefs.getBoolean(KEY_DISCORD_USE_DETAILS, false)
        discordShowAudioQuality.value = prefs.getBoolean(KEY_DISCORD_SHOW_AUDIO_QUALITY, true)
        discordAdvancedMode.value = prefs.getBoolean(KEY_DISCORD_ADVANCED_MODE, false)
        discordStatus.value = prefs.getString(KEY_DISCORD_STATUS, "online").orEmpty()
        discordActivityType.value = prefs.getString(KEY_DISCORD_ACTIVITY_TYPE, "listening").orEmpty()
        discordActivityName.value = prefs.getString(KEY_DISCORD_ACTIVITY_NAME, "").orEmpty()
        discordButton1Text.value = prefs.getString(KEY_DISCORD_BUTTON_1_TEXT, "").orEmpty()
        discordButton1Visible.value = prefs.getBoolean(KEY_DISCORD_BUTTON_1_VISIBLE, true)
        discordButton2Text.value = prefs.getString(KEY_DISCORD_BUTTON_2_TEXT, "").orEmpty()
        discordButton2Visible.value = prefs.getBoolean(KEY_DISCORD_BUTTON_2_VISIBLE, true)
        discordInfoDismissed.value = prefs.getBoolean(KEY_DISCORD_INFO_DISMISSED, false)
        diwaliPopupShown.value = prefs.getBoolean(KEY_DIWALI_POPUP_SHOWN_2026, false)
        communityPopupDismissedTimeMs.value = prefs.getLong(KEY_COMMUNITY_POPUP_DISMISSED_TIME, 0L)

        festivalActive.value = prefs.getBoolean(KEY_FESTIVAL_ACTIVE, false)
        festivalId.value = prefs.getString(KEY_FESTIVAL_ID, "diwali_2026").orEmpty()
        festivalThemeType.value = prefs.getString(KEY_FESTIVAL_THEME_TYPE, "diwali").orEmpty()
        festivalLogoDecorationUrl.value = prefs.getString(KEY_FESTIVAL_LOGO_DECORATION_URL, null)
        festivalQuote.value = prefs.getString(KEY_FESTIVAL_QUOTE, "").orEmpty()

        com.music.bitchord.ui.utils.FestivalTheme.updateFromSettings(
            active = festivalActive.value,
            themeType = festivalThemeType.value,
            logoDecorationUrl = festivalLogoDecorationUrl.value,
        )
    }

    /**
     * Updates persistent festival configuration on disk and synchronizes in-memory UI state.
     */
    fun setFestivalConfig(
        active: Boolean,
        id: String,
        themeType: String,
        logoDecorationUrl: String?,
        quote: String,
    ) {
        festivalActive.value = active
        festivalId.value = id
        festivalThemeType.value = themeType
        festivalLogoDecorationUrl.value = logoDecorationUrl
        festivalQuote.value = quote
        prefs.edit()
            .putBoolean(KEY_FESTIVAL_ACTIVE, active)
            .putString(KEY_FESTIVAL_ID, id)
            .putString(KEY_FESTIVAL_THEME_TYPE, themeType)
            .putString(KEY_FESTIVAL_LOGO_DECORATION_URL, logoDecorationUrl)
            .putString(KEY_FESTIVAL_QUOTE, quote)
            .apply()

        com.music.bitchord.ui.utils.FestivalTheme.updateFromSettings(
            active = active,
            themeType = themeType,
            logoDecorationUrl = logoDecorationUrl,
        )
    }

    /**
     * Marks the one-time Diwali celebration popup as shown and dismissed.
     */
    fun markDiwaliPopupShown() {
        diwaliPopupShown.value = true
        prefs.edit().putBoolean(KEY_DIWALI_POPUP_SHOWN_2026, true).apply()
    }

    /**
     * Records dismissal of the community & developer popup with the current epoch millis.
     */
    fun recordCommunityPopupDismissed() {
        val now = System.currentTimeMillis()
        communityPopupDismissedTimeMs.value = now
        if (this::prefs.isInitialized) {
            prefs.edit().putLong(KEY_COMMUNITY_POPUP_DISMISSED_TIME, now).apply()
        }
    }

    /**
     * True the first time this is called after [currentVersionCode] rises above
     * whatever was last recorded — i.e. once per update, on the first launch
     * after it installs. A fresh install has nothing to compare against, so
     * the very first call seeds the stored value from [currentVersionCode]
     * rather than reporting an update.
     *
     * BitChord ships sideloaded (see [com.music.bitchord.data.AppUpdateChecker]),
     * so installing a new APK over the old one is the only "update" there is —
     * app data, this pref included, survives it exactly like a Play Store
     * update. Call once per process start, before anything reads a cache that
     * an update should invalidate.
     */
    fun consumeVersionUpdate(currentVersionCode: Int): Boolean {
        val last = prefs.getInt(KEY_LAST_VERSION_CODE, currentVersionCode)
        if (last != currentVersionCode) {
            prefs.edit().putInt(KEY_LAST_VERSION_CODE, currentVersionCode).apply()
        }
        return currentVersionCode > last
    }

    /**
     * A ceiling saved when there was only one applies to both connections.
     * Someone who picked Low to protect a data plan would not thank us for
     * quietly putting Wi-Fi *and* mobile back on High.
     */
    private fun migrateSingleQuality() {
        val legacy = prefs.getString(KEY_QUALITY_LEGACY, null) ?: return
        prefs.edit()
            .putString(KEY_QUALITY_WIFI, legacy)
            .putString(KEY_QUALITY_CELLULAR, legacy)
            .remove(KEY_QUALITY_LEGACY)
            .apply()
    }

    private fun readQuality(key: String): AudioQuality {
        val stored = prefs.getString(key, null) ?: return AudioQuality.LOSSLESS
        return runCatching { AudioQuality.valueOf(stored) }.getOrDefault(AudioQuality.LOSSLESS)
    }

    /**
     * Write down what the download path was already doing, before it starts
     * being asked instead.
     *
     * Download quality used to be derived rather than chosen: a lossless copy
     * was kept when `SourceResolver.requestForNow()` said Lossless, which meant
     * a download quietly turned on the lossless preference and off again with
     * it. Someone who switched that off on the Sources screen was getting AAC
     * downloads on purpose, and defaulting them to Lossless now would answer a
     * question they had already answered — with thirty-five megabytes a track.
     *
     * The ceilings are deliberately *not* consulted. They were only in that
     * derivation because there was nowhere else to say "not on mobile data",
     * and [wifiOnlyDownloads] is now where that is said.
     */
    private fun migrateDownloadQuality() {
        if (prefs.contains(KEY_QUALITY_DOWNLOAD)) return
        // Was derived from the old `losslessAudio` switch, which defaulted to
        // on; LOSSLESS is what that produced for all but the few installs that
        // had turned it off, and is the default a fresh install gets anyway.
        prefs.edit().putString(KEY_QUALITY_DOWNLOAD, DownloadQuality.LOSSLESS.name).apply()
    }

    private fun readDownloadQuality(): DownloadQuality {
        val stored = prefs.getString(KEY_QUALITY_DOWNLOAD, null) ?: return DownloadQuality.LOSSLESS
        return runCatching { DownloadQuality.valueOf(stored) }.getOrDefault(DownloadQuality.LOSSLESS)
    }

    private fun readDownloadFormat(): DownloadFormat {
        val stored = prefs.getString(KEY_DOWNLOAD_FORMAT, null) ?: return DownloadFormat.AUTO
        return runCatching { DownloadFormat.valueOf(stored) }.getOrDefault(DownloadFormat.AUTO)
    }

    /**
     * Track the active network so [effectiveAudioQuality] can answer without
     * touching ConnectivityManager. Stream resolution happens off the main
     * thread mid-playback; a callback keeps that lookup off the hot path and
     * lets the settings page show which ceiling is currently in force.
     */
    private fun watchConnection(context: Context) {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return
        val refresh = {
            meteredConnection.value = runCatching {
                if (manager.activeNetwork == null) null else manager.isActiveNetworkMetered
            }.getOrNull()
        }
        refresh()
        runCatching {
            manager.registerDefaultNetworkCallback(
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) = refresh()
                    override fun onLost(network: Network) = refresh()
                    override fun onCapabilitiesChanged(
                        network: Network,
                        capabilities: NetworkCapabilities,
                    ) = refresh()
                },
            )
        }
    }

    fun setAutoplay(value: Boolean) {
        autoplay.value = value
        prefs.edit().putBoolean(KEY_AUTOPLAY, value).apply()
    }

    fun setShuffleEnabled(value: Boolean) {
        shuffleEnabled.value = value
        prefs.edit().putBoolean(KEY_SHUFFLE_ENABLED, value).apply()
    }

    fun setRepeatMode(value: Int) {
        repeatMode.value = value
        prefs.edit().putInt(KEY_REPEAT_MODE, value).apply()
    }

    fun setAudioQualityWifi(value: AudioQuality) {
        audioQualityWifi.value = value
        prefs.edit().putString(KEY_QUALITY_WIFI, value.name).apply()
    }

    fun setAudioQualityCellular(value: AudioQuality) {
        audioQualityCellular.value = value
        prefs.edit().putString(KEY_QUALITY_CELLULAR, value.name).apply()
    }

    fun setUpgradeLengthSlackSeconds(value: Int) {
        val normalized = value.coerceIn(
            MIN_UPGRADE_LENGTH_SLACK_SECONDS,
            MAX_UPGRADE_LENGTH_SLACK_SECONDS,
        )
        upgradeLengthSlackSeconds.value = normalized
        prefs.edit().putInt(KEY_UPGRADE_LENGTH_SLACK_SECONDS, normalized).apply()
    }

    fun setDownloadQuality(value: DownloadQuality) {
        downloadQuality.value = value
        prefs.edit().putString(KEY_QUALITY_DOWNLOAD, value.name).apply()
    }

    fun setDownloadFormat(value: DownloadFormat) {
        downloadFormat.value = value
        prefs.edit().putString(KEY_DOWNLOAD_FORMAT, value.name).apply()
    }

    fun setWifiOnlyDownloads(value: Boolean) {
        wifiOnlyDownloads.value = value
        prefs.edit().putBoolean(KEY_WIFI_ONLY_DOWNLOADS, value).apply()
    }

    fun setOfflineMode(value: Boolean) {
        offlineMode.value = value
        prefs.edit().putBoolean(KEY_OFFLINE_MODE, value).apply()
    }

    fun setSpokenPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 3.0f)
        spokenPlaybackSpeed.value = clamped
        if (this::prefs.isInitialized) {
            prefs.edit().putFloat(KEY_SPOKEN_PLAYBACK_SPEED, clamped).apply()
        }
    }

    fun setPodcastVideoEnabled(enabled: Boolean) {
        podcastVideoEnabled.value = enabled
        if (this::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_PODCAST_VIDEO_ENABLED, enabled).apply()
        }
    }

    fun setCrossfadeSeconds(value: Int) {
        val clamped = value.coerceIn(0, 12)
        crossfadeSeconds.value = clamped
        prefs.edit().putInt(KEY_CROSSFADE, clamped).apply()
        if (clamped > 0 && smartFadeEnabled.value) {
            setSmartFadeEnabled(false)
        }
    }

    fun setCrossfadeCurve(curve: CrossfadeCurve) {
        crossfadeCurve.value = curve
        if (this::prefs.isInitialized) {
            prefs.edit().putString(KEY_CROSSFADE_CURVE, curve.name).apply()
        }
    }

    fun setSmartFadeEnabled(value: Boolean) {
        smartFadeEnabled.value = value
        prefs.edit().putBoolean(KEY_SMART_FADE, value).apply()
        if (value && crossfadeSeconds.value > 0) {
            crossfadeSeconds.value = 0
            prefs.edit().putInt(KEY_CROSSFADE, 0).apply()
        }
        refreshActiveAutomix()
    }

    fun setActiveSmartFadeEnabled(value: Boolean) {
        val override = queueAutomix
        if (override == null) setSmartFadeEnabled(value) else useQueueAutomix(value to override.second)
    }

    fun setActiveAutomixTempoMatching(value: Boolean) {
        val override = queueAutomix
        if (override != null) {
            useQueueAutomix(override.first to value)
        } else {
            automixTempoMatching.value = value
            prefs.edit().putBoolean(KEY_AUTOMIX_TEMPO_MATCHING, value).apply()
            refreshActiveAutomix()
        }
    }

    fun useQueueAutomix(settings: Pair<Boolean, Boolean>?) {
        queueAutomix = settings
        refreshActiveAutomix()
    }

    private fun refreshActiveAutomix() {
        activeSmartFadeEnabled.value = queueAutomix?.first ?: smartFadeEnabled.value
        activeAutomixTempoMatching.value = queueAutomix?.second ?: automixTempoMatching.value
    }

    fun setAutomixPerformanceMode(value: AutomixPerformanceMode) {
        automixPerformanceMode.value = value
        prefs.edit().apply {
            putString(KEY_AUTOMIX_PERFORMANCE_MODE, value.name)
            if (linkAutomixAndCanvas.value) {
                putString(KEY_PRE_LINK_AUTOMIX_MODE, value.name)
            }
        }.apply()
    }

    fun setSkipSilence(value: Boolean) {
        skipSilence.value = value
        prefs.edit().putBoolean(KEY_SKIP_SILENCE, value).apply()
    }

    fun setDolbyAtmos(value: Boolean) {
        dolbyAtmos.value = value
        prefs.edit().putBoolean(KEY_DOLBY_ATMOS, value).apply()
    }

    fun setSpatialAudio(value: Boolean) {
        spatialAudio.value = value
        prefs.edit().putBoolean(KEY_SPATIAL_AUDIO, value).apply()
    }

    fun setEqualizerEnabled(value: Boolean) {
        equalizerEnabled.value = value
        prefs.edit().putBoolean(KEY_EQ_ENABLED, value).apply()
    }

    fun setEqualizerMode(value: EqualizerMode) {
        equalizerMode.value = value
        prefs.edit().putString(KEY_EQ_MODE, value.name).apply()
    }

    fun setEqualizerTone(x: Int, y: Int) {
        val steps = EqLayout.TONE_STEPS
        val clampedX = x.coerceIn(-steps, steps)
        val clampedY = y.coerceIn(-steps, steps)
        equalizerToneX.value = clampedX
        equalizerToneY.value = clampedY
        prefs.edit().putInt(KEY_EQ_TONE_X, clampedX).putInt(KEY_EQ_TONE_Y, clampedY).apply()
    }

    fun setEqualizerFocused(value: Boolean) {
        equalizerFocused.value = value
        prefs.edit().putBoolean(KEY_EQ_FOCUSED, value).apply()
    }

    fun setEqualizerBalance(value: Float) {
        val clamped = value.coerceIn(-1f, 1f)
        equalizerBalance.value = clamped
        prefs.edit().putFloat(KEY_EQ_BALANCE, clamped).apply()
    }

    /**
     * Writes the manual tab's seven gains, and renames the preset row to suit.
     *
     * Stored as text rather than seven keys of their own so that a backup
     * carries them: [exportPrefs] copies the preference file as it stands, and
     * one string is one thing to keep in step rather than seven.
     */
    fun setEqualizerBands(values: List<Float>) {
        val clamped = List(EqLayout.MANUAL_COUNT) {
            values.getOrElse(it) { 0f }.coerceIn(-EqLayout.MANUAL_RANGE_DB, EqLayout.MANUAL_RANGE_DB)
        }
        equalizerBands.value = clamped
        equalizerPreset.value = EqualizerPreset.matching(clamped)
        prefs.edit().putString(KEY_EQ_BANDS, clamped.joinToString(",")).apply()
    }

    /** Applies a preset's curve. [EqualizerPreset.CUSTOM] carries none, so it does nothing. */
    fun setEqualizerPreset(preset: EqualizerPreset) {
        if (preset == EqualizerPreset.CUSTOM) return
        setEqualizerBands(preset.bands)
    }

    private fun readEqualizerBands(): List<Float> {
        val stored = prefs.getString(KEY_EQ_BANDS, null)
            ?.split(",")
            ?.mapNotNull { it.trim().toFloatOrNull() }
            .orEmpty()
        // Padded rather than rejected: a backup written by a build with a
        // different number of bands should restore the ones it does have.
        return List(EqLayout.MANUAL_COUNT) {
            stored.getOrElse(it) { 0f }.coerceIn(-EqLayout.MANUAL_RANGE_DB, EqLayout.MANUAL_RANGE_DB)
        }
    }

    fun setPlaybackSpeed(value: Float) {
        playbackSpeed.value = value
        prefs.edit().putFloat(KEY_SPEED, value).apply()
    }

    fun setPlaybackPitchShift(value: Boolean) {
        playbackPitchShift.value = value
        prefs.edit().putBoolean(KEY_PITCH_SHIFT, value).apply()
    }

    fun setPlaybackReverb(value: Int) {
        val clamped = value.coerceIn(0, 100)
        playbackReverb.value = clamped
        prefs.edit().putInt(KEY_REVERB, clamped).apply()
    }

    fun setPlaybackMuffle(value: Int) {
        val clamped = value.coerceIn(0, 100)
        playbackMuffle.value = clamped
        prefs.edit().putInt(KEY_MUFFLE, clamped).apply()
    }

    fun setPlaybackCircle(value: Int) {
        val clamped = value.coerceIn(0, 100)
        playbackCircle.value = clamped
        prefs.edit().putInt(KEY_CIRCLE, clamped).apply()
    }

    fun setPlaybackFxChain(value: Boolean) {
        playbackFxChain.value = value
        prefs.edit().putBoolean(KEY_FX_LOCK, value).apply()
    }

    /** Current heard Audio Effects settings. */
    fun audioFx(): AudioFx = AudioFx(
        speed = playbackSpeed.value,
        pitchShift = playbackPitchShift.value,
        reverb = playbackReverb.value,
        muffle = playbackMuffle.value,
        circle = playbackCircle.value,
    )

    /** Applies [fx] immediately in memory without persisting (live preview / undo on dismiss). */
    fun previewAudioFx(fx: AudioFx) {
        // Pitch first so speed lands with it.
        playbackPitchShift.value = fx.pitchShift
        playbackSpeed.value = fx.speed
        playbackReverb.value = fx.reverb.coerceIn(0, 100)
        playbackMuffle.value = fx.muffle.coerceIn(0, 100)
        playbackCircle.value = fx.circle.coerceIn(0, 100)
    }

    /**
     * Persists Audio Effects according to [AudioFx.saveRule].
     * - [lock]: saves [fx] as [songId]'s own (or removes it when unlocked).
     * - [chain]: carries [fx] to subsequent songs.
     */
    fun saveAudioFx(fx: AudioFx, chain: Boolean, lock: Boolean, songId: String?) {
        val rule = AudioFx.saveRule(chain, lock)
        if (songId != null) {
            if (rule.forSong) SongAudioFx.put(songId, fx) else SongAudioFx.remove(songId)
        }
        setPlaybackFxChain(chain)
        if (rule.keep) {
            writeAudioFx(fx)
            if (rule.carry) carriedFx = fx
        } else {
            previewAudioFx(fx)
        }
    }

    private fun writeAudioFx(fx: AudioFx) {
        setPlaybackPitchShift(fx.pitchShift)
        setPlaybackSpeed(fx.speed)
        setPlaybackReverb(fx.reverb)
        setPlaybackMuffle(fx.muffle)
        setPlaybackCircle(fx.circle)
    }

    /** Resets active Audio Effects back to normal and persists. */
    fun resetAudioFxToNormal() = writeAudioFx(AudioFx.NORMAL)

    fun setShowNerdStats(value: Boolean) {
        showNerdStats.value = value
        prefs.edit().putBoolean(KEY_NERD_STATS, value).apply()
    }

    fun setNavTabs(value: List<OrderedToggle<NavPage>>) {
        val guarded = ensureOneTab(value)
        navTabs.value = guarded
        if (this::prefs.isInitialized) {
            prefs.edit().putString(KEY_NAV_TABS, writeOrdered(guarded) { it.name }).apply()
        }
    }

    fun visibleNavPages(config: List<OrderedToggle<NavPage>> = navTabs.value): List<NavPage> =
        config.filter { it.enabled }.map { it.item } + NavPage.SEARCH

    private fun ensureOneTab(list: List<OrderedToggle<NavPage>>): List<OrderedToggle<NavPage>> {
        if (list.any { it.enabled }) return list
        return list.mapIndexed { idx, entry -> if (idx == 0) entry.copy(enabled = true) else entry }
    }

    internal fun <T> readOrdered(
        stored: String?,
        all: List<T>,
        defaultOn: Set<T>,
        defaultOrder: List<T> = all,
        parse: (String) -> T?,
    ): List<OrderedToggle<T>> {
        if (stored.isNullOrBlank()) return defaultOrder.map { OrderedToggle(it, it in defaultOn) }
        val saved: List<OrderedToggle<T>> = stored.split(",").mapNotNull { entry ->
            val item: T = parse(entry.substringBefore(':')) ?: return@mapNotNull null
            OrderedToggle(item, entry.substringAfter(':', "1") != "0")
        }.distinctBy { it.item }
        val ordered = saved.filter { it.item in all }.toMutableList()
        all.forEachIndexed { index, item ->
            if (ordered.any { it.item == item }) return@forEachIndexed
            val followers = all.subList(index + 1, all.size)
            val at = ordered.indexOfFirst { it.item in followers }
            ordered.add(if (at >= 0) at else ordered.size, OrderedToggle(item, item in defaultOn))
        }
        return ordered
    }

    internal fun <T> writeOrdered(value: List<OrderedToggle<T>>, name: (T) -> String): String =
        value.joinToString(",") { "${name(it.item)}:${if (it.enabled) 1 else 0}" }



    /** Blank restores automatic; see [contentCountry]. */
    fun setContentCountry(value: String) {
        contentCountry.value = value
        if (this::prefs.isInitialized) {
            prefs.edit().putString(KEY_CONTENT_COUNTRY, value).apply()
        }
    }

    fun setShowSettingsLivePreviews(value: Boolean) {
        showSettingsLivePreviews.value = value
        if (this::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_SHOW_SETTINGS_LIVE_PREVIEWS, value).apply()
        }
    }

    fun setKeepScreenOn(value: Boolean) {
        keepScreenOn.value = value
        if (this::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_KEEP_SCREEN_ON, value).apply()
        }
    }

    fun setKeepScreenOnDuration(value: KeepScreenOnDuration) {
        keepScreenOnDuration.value = value
        if (this::prefs.isInitialized) {
            prefs.edit().putString(KEY_KEEP_SCREEN_ON_DURATION, value.name).apply()
        }
    }

    fun setHideAiMusic(value: Boolean) {
        hideAiMusic.value = value
        com.music.bitchord.data.aimusic.HideAiMusic.apply(value)
        if (this::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_HIDE_AI_MUSIC, value).apply()
        }
    }

    fun setAppDesignStyle(value: AppDesignStyle) {
        appDesignStyle.value = value
        if (this::prefs.isInitialized) {
            prefs.edit().putString(KEY_APP_DESIGN_STYLE, value.name).apply()
        }
    }

    fun setColorPalette(value: ChordPlayPalette) {
        colorPalette.value = value
        if (this::prefs.isInitialized) {
            prefs.edit().putString(KEY_COLOR_PALETTE, value.name).apply()
        }
        selectCustomPalette(null)
    }

    const val MAX_CUSTOM_PALETTES = 10

    fun saveCustomPalette(palette: CustomPalette): Boolean {
        val current = customPalettes.value.toMutableList()
        val existingIndex = current.indexOfFirst { it.id == palette.id }
        if (existingIndex >= 0) {
            current[existingIndex] = palette
        } else {
            if (current.size >= MAX_CUSTOM_PALETTES) return false
            current.add(palette)
        }
        customPalettes.value = current
        saveCustomPalettes(current)
        return true
    }

    fun renameCustomPalette(id: String, newName: String) {
        val current = customPalettes.value.toMutableList()
        val index = current.indexOfFirst { it.id == id }
        if (index >= 0) {
            current[index] = current[index].copy(name = newName)
            customPalettes.value = current
            saveCustomPalettes(current)
        }
    }

    fun deleteCustomPalette(id: String) {
        val current = customPalettes.value.filter { it.id != id }
        customPalettes.value = current
        saveCustomPalettes(current)
        if (activeCustomPaletteId.value == id) {
            selectCustomPalette(null)
        }
        if (activeNowPlayingPaletteId.value == id) {
            selectNowPlayingPalette(null)
        }
    }

    fun selectCustomPalette(id: String?) {
        activeCustomPaletteId.value = id
        if (this::prefs.isInitialized) {
            if (id != null) {
                prefs.edit().putString(KEY_ACTIVE_CUSTOM_PALETTE_ID, id).apply()
            } else {
                prefs.edit().remove(KEY_ACTIVE_CUSTOM_PALETTE_ID).apply()
            }
        }
    }

    fun setSyncPlayerPresetWithHome(value: Boolean) {
        syncPlayerPresetWithHome.value = value
        if (this::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_SYNC_PLAYER_PRESET_WITH_HOME, value).apply()
        }
    }

    fun selectNowPlayingPalette(id: String?) {
        activeNowPlayingPaletteId.value = id
        if (this::prefs.isInitialized) {
            if (id != null) {
                prefs.edit().putString(KEY_ACTIVE_NOW_PLAYING_PALETTE_ID, id).apply()
            } else {
                prefs.edit().remove(KEY_ACTIVE_NOW_PLAYING_PALETTE_ID).apply()
            }
        }
    }

    fun setThemeMode(value: ThemeMode) {
        themeMode.value = value
        prefs.edit().putString(KEY_THEME, value.name).apply()
    }

    fun setAmoledDarkMode(enabled: Boolean) {
        amoledDarkMode.value = enabled
        prefs.edit().putBoolean("amoled_dark_mode", enabled).apply()
    }

    fun setSeasonalThemeEnabled(enabled: Boolean) {
        seasonalThemeEnabled.value = enabled
        prefs.edit().putBoolean("seasonal_theme_enabled", enabled).apply()
        com.music.bitchord.ui.theme.SeasonalThemeState.setEnabled(enabled)
        if (appIcon.value == AppIconVariant.DEFAULT || appIcon.value == AppIconVariant.WINTER) {
            val target = if (enabled) AppIconVariant.WINTER else AppIconVariant.DEFAULT
            appIcon.value = target
            if (::appContext.isInitialized) {
                com.music.bitchord.ui.theme.SeasonalIconManager.applyVariant(appContext, target)
            }
        }
    }

    fun setAppIcon(variant: AppIconVariant) {
        appIcon.value = variant
        prefs.edit().putString("app_icon_variant", variant.name).apply()
        if (::appContext.isInitialized) {
            com.music.bitchord.ui.theme.SeasonalIconManager.applyVariant(appContext, variant)
        }
    }

    fun setEnaIconsUnlocked(unlocked: Boolean) {
        enaIconsUnlocked.value = unlocked
        prefs.edit().putBoolean("ena_icons_unlocked", unlocked).apply()
    }

    fun acceptNewYearBanner() {
        val year = java.time.LocalDate.now().year
        prefs.edit().putInt(KEY_NEW_YEAR_BANNER_HANDLED_YEAR, year).apply()
        showNewYearBanner.value = false
        setAppIcon(AppIconVariant.NEW_YEAR_MIRRORBALL)
    }

    fun dismissNewYearBanner() {
        val year = java.time.LocalDate.now().year
        prefs.edit().putInt(KEY_NEW_YEAR_BANNER_HANDLED_YEAR, year).apply()
        showNewYearBanner.value = false
    }

    fun setAppFontChoice(choice: AppFontChoice) {
        appFontChoice.value = choice
        prefs.edit().putString("app_font_choice", choice.name).apply()
    }

    fun setVideoQuality(quality: VideoQuality) {
        videoQuality.value = quality
        prefs.edit().putString("video_quality", quality.name).apply()
    }

    private fun readPerformanceState() {
        val autoTier = if (::appContext.isInitialized) {
            com.music.bitchord.ui.performance.DevicePerformanceClassifier.classify(appContext)
        } else {
            PerformanceTier.BALANCED
        }
        autoDeviceTier.value = autoTier

        if (!prefs.contains(KEY_PERFORMANCE_PROFILE)) {
            val legacyReduceBlur = prefs.getBoolean(KEY_REDUCE_BLUR, false)
            val legacyReduceAnim = prefs.getBoolean(KEY_REDUCE_ANIMATION, false)
            val legacyHighExplicit = prefs.contains(KEY_HIGH_PERFORMANCE_MODE) &&
                prefs.getBoolean(KEY_HIGH_PERFORMANCE_MODE, false)

            val migratedProfile = when {
                legacyReduceBlur && legacyReduceAnim -> PerformanceProfile.SAVER
                legacyHighExplicit && !legacyReduceBlur && !legacyReduceAnim -> PerformanceProfile.HIGH
                else -> PerformanceProfile.AUTO
            }
            val basePolicy = resolveEffectivePerformancePolicy(migratedProfile, autoTier)
            val blurOverride = if (legacyReduceBlur != basePolicy.reduceDynamicBlur) legacyReduceBlur else null
            val animOverride = if (legacyReduceAnim != basePolicy.reduceAnimation) legacyReduceAnim else null

            performanceProfile.value = migratedProfile
            reduceBlurOverride = blurOverride
            reduceAnimationOverride = animOverride
            prefs.edit().apply {
                putString(KEY_PERFORMANCE_PROFILE, migratedProfile.name)
                if (blurOverride != null) putBoolean(KEY_REDUCE_BLUR_OVERRIDE, blurOverride) else remove(KEY_REDUCE_BLUR_OVERRIDE)
                if (animOverride != null) putBoolean(KEY_REDUCE_ANIMATION_OVERRIDE, animOverride) else remove(KEY_REDUCE_ANIMATION_OVERRIDE)
            }.apply()
        } else {
            performanceProfile.value = runCatching {
                PerformanceProfile.valueOf(
                    prefs.getString(KEY_PERFORMANCE_PROFILE, null) ?: PerformanceProfile.AUTO.name,
                )
            }.getOrDefault(PerformanceProfile.AUTO)
            reduceBlurOverride = if (prefs.contains(KEY_REDUCE_BLUR_OVERRIDE)) {
                prefs.getBoolean(KEY_REDUCE_BLUR_OVERRIDE, false)
            } else {
                null
            }
            reduceAnimationOverride = if (prefs.contains(KEY_REDUCE_ANIMATION_OVERRIDE)) {
                prefs.getBoolean(KEY_REDUCE_ANIMATION_OVERRIDE, false)
            } else {
                null
            }
        }

        linkAutomixAndCanvas.value = prefs.getBoolean(KEY_LINK_AUTOMIX_CANVAS, false)
        applyPerformancePolicy(syncLinked = false)
    }

    private fun applyPerformancePolicy(syncLinked: Boolean) {
        val policy = resolveEffectivePerformancePolicy(
            selectedProfile = performanceProfile.value,
            autoDeviceTier = autoDeviceTier.value,
            reduceBlurOverride = reduceBlurOverride,
            reduceAnimationOverride = reduceAnimationOverride,
            linkAutomixAndCanvas = linkAutomixAndCanvas.value,
        )
        performancePolicy.value = policy
        highPerformanceMode.value = policy.highPerformanceMode
        reduceDynamicBlur.value = policy.reduceDynamicBlur
        reduceAnimation.value = policy.reduceAnimation
        disableInfiniteLoops.value = policy.disableInfiniteLoops
        idleAnimationFrameMs.value = policy.idleAnimationFrameMs

        if (this::prefs.isInitialized) {
            prefs.edit()
                .putBoolean(KEY_HIGH_PERFORMANCE_MODE, policy.highPerformanceMode)
                .putBoolean(KEY_REDUCE_BLUR, policy.reduceDynamicBlur)
                .putBoolean(KEY_REDUCE_ANIMATION, policy.reduceAnimation)
                .apply()
        }
        if (syncLinked && policy.linkAutomixAndCanvas) {
            syncLinkedAutomixAndCanvas(policy.resolvedTier)
        }
    }

    private fun snapshotStandaloneAutomixAndCanvas() {
        if (!this::prefs.isInitialized) return
        prefs.edit()
            .putString(KEY_PRE_LINK_AUTOMIX_MODE, automixPerformanceMode.value.name)
            .putBoolean(KEY_PRE_LINK_ANIMATED_CANVAS, animatedCanvas.value)
            .putBoolean(KEY_PRE_LINK_LIVE_BLUR, liveBlur.value)
            .apply()
    }

    private fun restoreStandaloneAutomixAndCanvas() {
        if (!this::prefs.isInitialized) return
        val prevAutomix = prefs.getString(KEY_PRE_LINK_AUTOMIX_MODE, null)?.let {
            runCatching { AutomixPerformanceMode.valueOf(it) }.getOrNull()
        }
        if (prevAutomix != null) {
            automixPerformanceMode.value = prevAutomix
            prefs.edit().putString(KEY_AUTOMIX_PERFORMANCE_MODE, prevAutomix.name).apply()
        }
        if (prefs.contains(KEY_PRE_LINK_ANIMATED_CANVAS)) {
            val prevCanvas = prefs.getBoolean(KEY_PRE_LINK_ANIMATED_CANVAS, true)
            animatedCanvas.value = prevCanvas
            prefs.edit().putBoolean(KEY_ANIMATED_CANVAS, prevCanvas).apply()
        }
        if (prefs.contains(KEY_PRE_LINK_LIVE_BLUR)) {
            val prevLiveBlur = prefs.getBoolean(KEY_PRE_LINK_LIVE_BLUR, false)
            liveBlur.value = prevLiveBlur
            prefs.edit().putBoolean(KEY_LIVE_BLUR, prevLiveBlur).apply()
        }
    }

    private fun syncLinkedAutomixAndCanvas(tier: PerformanceTier) {
        if (!this::prefs.isInitialized) return
        when (tier) {
            PerformanceTier.SAVER -> {
                automixPerformanceMode.value = AutomixPerformanceMode.EFFICIENT
                animatedCanvas.value = false
                liveBlur.value = false
                prefs.edit()
                    .putString(KEY_AUTOMIX_PERFORMANCE_MODE, AutomixPerformanceMode.EFFICIENT.name)
                    .putBoolean(KEY_ANIMATED_CANVAS, false)
                    .putBoolean(KEY_LIVE_BLUR, false)
                    .apply()
            }
            PerformanceTier.BALANCED -> {
                val restoredCanvas = if (prefs.contains(KEY_PRE_LINK_ANIMATED_CANVAS)) {
                    prefs.getBoolean(KEY_PRE_LINK_ANIMATED_CANVAS, true)
                } else {
                    animatedCanvas.value
                }
                val restoredLiveBlur = if (prefs.contains(KEY_PRE_LINK_LIVE_BLUR)) {
                    prefs.getBoolean(KEY_PRE_LINK_LIVE_BLUR, false)
                } else {
                    liveBlur.value
                }
                automixPerformanceMode.value = AutomixPerformanceMode.BALANCED
                animatedCanvas.value = restoredCanvas
                liveBlur.value = restoredLiveBlur
                prefs.edit()
                    .putString(KEY_AUTOMIX_PERFORMANCE_MODE, AutomixPerformanceMode.BALANCED.name)
                    .putBoolean(KEY_ANIMATED_CANVAS, restoredCanvas)
                    .putBoolean(KEY_LIVE_BLUR, restoredLiveBlur)
                    .apply()
            }
            PerformanceTier.HIGH -> {
                val restoredCanvas = if (prefs.contains(KEY_PRE_LINK_ANIMATED_CANVAS)) {
                    prefs.getBoolean(KEY_PRE_LINK_ANIMATED_CANVAS, true)
                } else {
                    animatedCanvas.value
                }
                val restoredLiveBlur = if (prefs.contains(KEY_PRE_LINK_LIVE_BLUR)) {
                    prefs.getBoolean(KEY_PRE_LINK_LIVE_BLUR, false)
                } else {
                    liveBlur.value
                }
                automixPerformanceMode.value = AutomixPerformanceMode.PERFORMANCE
                animatedCanvas.value = restoredCanvas
                liveBlur.value = restoredLiveBlur
                prefs.edit()
                    .putString(KEY_AUTOMIX_PERFORMANCE_MODE, AutomixPerformanceMode.PERFORMANCE.name)
                    .putBoolean(KEY_ANIMATED_CANVAS, restoredCanvas)
                    .putBoolean(KEY_LIVE_BLUR, restoredLiveBlur)
                    .apply()
            }
        }
    }

    fun setPerformanceProfile(profile: PerformanceProfile) {
        performanceProfile.value = profile
        reduceBlurOverride = null
        reduceAnimationOverride = null
        if (this::prefs.isInitialized) {
            prefs.edit()
                .putString(KEY_PERFORMANCE_PROFILE, profile.name)
                .remove(KEY_REDUCE_BLUR_OVERRIDE)
                .remove(KEY_REDUCE_ANIMATION_OVERRIDE)
                .apply()
        }
        applyPerformancePolicy(syncLinked = true)
    }

    fun setLinkAutomixAndCanvas(enabled: Boolean) {
        if (linkAutomixAndCanvas.value == enabled) return
        linkAutomixAndCanvas.value = enabled
        if (this::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_LINK_AUTOMIX_CANVAS, enabled).apply()
        }
        if (enabled) {
            snapshotStandaloneAutomixAndCanvas()
            applyPerformancePolicy(syncLinked = true)
        } else {
            restoreStandaloneAutomixAndCanvas()
            applyPerformancePolicy(syncLinked = false)
        }
    }

    fun setReduceAnimation(value: Boolean) {
        val base = resolveEffectivePerformancePolicy(performanceProfile.value, autoDeviceTier.value)
        reduceAnimationOverride = if (value == base.reduceAnimation) null else value
        if (this::prefs.isInitialized) {
            prefs.edit().apply {
                val override = reduceAnimationOverride
                if (override != null) putBoolean(KEY_REDUCE_ANIMATION_OVERRIDE, override)
                else remove(KEY_REDUCE_ANIMATION_OVERRIDE)
            }.apply()
        }
        applyPerformancePolicy(syncLinked = false)
    }

    fun setCrashDiagnosticsEnabled(enabled: Boolean) {
        crashDiagnosticsEnabled.value = enabled
        if (this::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_CRASH_DIAGNOSTICS_ENABLED, enabled).apply()
        }
        if (this::appContext.isInitialized) {
            com.music.bitchord.data.diagnostics.CrashDiagnostics.setEnabled(appContext, enabled)
        }
    }

    fun setStopOnTaskRemoved(value: Boolean) {
        stopOnTaskRemoved.value = value
        prefs.edit().putBoolean(KEY_STOP_ON_TASK_REMOVED, value).apply()
    }

    fun setHideVolumeBar(value: Boolean) {
        hideVolumeBar.value = value
        prefs.edit().putBoolean(KEY_HIDE_VOLUME_BAR, value).apply()
    }

    fun setHideSongStatus(value: Boolean) {
        hideSongStatus.value = value
        prefs.edit().putBoolean(KEY_HIDE_SONG_STATUS, value).apply()
    }

    fun setHideLyricsPreview(value: Boolean) {
        hideLyricsPreview.value = value
        prefs.edit().putBoolean(KEY_HIDE_LYRICS_PREVIEW, value).apply()
    }

    fun setSwipeToPlayNext(value: Boolean) {
        swipeToPlayNext.value = value
        prefs.edit().putBoolean(KEY_SWIPE_TO_PLAY_NEXT, value).apply()
    }

    fun setDontRepeatSuggestions(value: Boolean) {
        dontRepeatSuggestions.value = value
        prefs.edit().putBoolean(KEY_DONT_REPEAT_SUGGESTIONS, value).apply()
    }

    fun setPreferMusicOnly(value: Boolean) {
        preferMusicOnly.value = value
        prefs.edit().putBoolean(KEY_PREFER_MUSIC_ONLY, value).apply()
    }

    fun setBetterYtAlgoEnabled(value: Boolean) {
        betterYtAlgoEnabled.value = value
        prefs.edit().putBoolean(KEY_BETTER_YT_ALGO_ENABLED, value).apply()
    }

    fun setDirectSourceStream(value: Boolean) {
        directSourceStream.value = value
        prefs.edit().putBoolean(KEY_DIRECT_SOURCE_STREAM, value).apply()
    }

    fun setSponsorBlockEnabled(value: Boolean) {
        sponsorBlockEnabled.value = value
        prefs.edit().putBoolean(KEY_SPONSORBLOCK_ENABLED, value).apply()
    }

    fun setSponsorBlockSkipMode(mode: com.music.bitchord.data.sponsorblock.SponsorBlock.SkipMode) {
        sponsorBlockSkipMode.value = mode
        prefs.edit().putString(KEY_SPONSORBLOCK_SKIP_MODE, mode.key).apply()
    }

    fun setSponsorBlockCategory(key: String, enabled: Boolean) {
        val next = if (enabled) sponsorBlockCategories.value + key else sponsorBlockCategories.value - key
        sponsorBlockCategories.value = next
        prefs.edit().putStringSet(KEY_SPONSORBLOCK_CATEGORIES, next).apply()
    }

    fun setSponsorBlockPodcasts(value: Boolean) {
        sponsorBlockPodcasts.value = value
        prefs.edit().putBoolean(KEY_SPONSORBLOCK_PODCASTS, value).apply()
    }

    fun setSponsorBlockToast(value: Boolean) {
        sponsorBlockToast.value = value
        prefs.edit().putBoolean(KEY_SPONSORBLOCK_TOAST, value).apply()
    }

    fun setLockScreenPlayer(value: Boolean) {
        lockScreenPlayer.value = value
        if (this::prefs.isInitialized) prefs.edit().putBoolean(KEY_LOCK_SCREEN_PLAYER, value).apply()
    }

    fun setLockScreenWhenPaused(value: Boolean) {
        lockScreenWhenPaused.value = value
        if (this::prefs.isInitialized) prefs.edit().putBoolean(KEY_LOCK_SCREEN_WHEN_PAUSED, value).apply()
    }

    fun setLockScreenLargeClock(value: Boolean) {
        lockScreenLargeClock.value = value
        if (this::prefs.isInitialized) prefs.edit().putBoolean(KEY_LOCK_SCREEN_LARGE_CLOCK, value).apply()
    }

    fun setLockScreenAnimatedArtwork(value: Boolean) {
        lockScreenAnimatedArtwork.value = value
        if (this::prefs.isInitialized) prefs.edit().putBoolean(KEY_LOCK_SCREEN_ANIMATED_ARTWORK, value).apply()
    }

    fun setLockScreenTallArtwork(value: Boolean) {
        lockScreenTallArtwork.value = value
        if (this::prefs.isInitialized) prefs.edit().putBoolean(KEY_LOCK_SCREEN_TALL_ARTWORK, value).apply()
    }

    fun setLockScreenQuickActions(value: Boolean) {
        lockScreenQuickActions.value = value
        if (this::prefs.isInitialized) prefs.edit().putBoolean(KEY_LOCK_SCREEN_QUICK_ACTIONS, value).apply()
    }

    fun setLockScreenKeepAwake(value: Boolean) {
        lockScreenKeepAwake.value = value
        if (this::prefs.isInitialized) prefs.edit().putBoolean(KEY_LOCK_SCREEN_KEEP_AWAKE, value).apply()
    }

    fun setLockScreenSeekbarStyle(value: ProgressBarStyle?) {
        lockScreenSeekbarStyle.value = value
        if (this::prefs.isInitialized) {
            prefs.edit().putString(KEY_LOCK_SCREEN_SEEKBAR_STYLE, value?.storageKey ?: "follow").apply()
        }
    }

    fun setLockScreenGlassStyle(value: LockScreenGlassStyle) {
        lockScreenGlassStyle.value = value
        if (this::prefs.isInitialized) {
            prefs.edit().putString(KEY_LOCK_SCREEN_GLASS_STYLE, value.key).apply()
        }
    }

    fun setLockScreenClockScale(value: Float) {
        val clamped = value.coerceIn(1.0f, 1.7f)
        lockScreenClockScale.value = clamped
        if (this::prefs.isInitialized) {
            prefs.edit().putFloat(KEY_LOCK_SCREEN_CLOCK_SCALE, clamped).apply()
        }
    }

    fun setYoutubePremiumAudio(value: Boolean) {
        youtubePremiumAudio.value = value
        prefs.edit().putBoolean(KEY_YOUTUBE_PREMIUM_AUDIO, value).apply()
        StreamResolver.forgetResolved()
    }

    fun setSignatureApiEnabled(value: Boolean) {
        signatureApiEnabled.value = value
        prefs.edit().putBoolean(KEY_SIGNATURE_API_ENABLED, value).apply()
    }

    fun setLyricsCardLogo(value: Boolean) {
        lyricsCardLogo.value = value
        prefs.edit().putBoolean(KEY_LYRICS_CARD_LOGO, value).apply()
    }

    /** Trims, strips trailing slashes, and caps length; blank forgets the stored API URL. */
    fun setSignatureApiUrl(value: String) {
        val normalized = normalizeSignatureApiUrl(value)
        signatureApiUrl.value = normalized
        prefs.edit().putString(KEY_SIGNATURE_API_URL, normalized).apply()
    }

    fun normalizeSignatureApiUrl(raw: String): String =
        raw.trim().trimEnd('/').take(com.music.bitchord.data.canvas.ArtistSignatureRepository.MAX_BASE_URL_LENGTH)

    fun setHideHomeVideos(value: Boolean) {
        hideHomeVideos.value = value
        prefs.edit().putBoolean(KEY_HIDE_HOME_VIDEOS, value).apply()
    }

    fun setSquareVideoThumbnails(value: Boolean) {
        squareVideoThumbnails.value = value
        prefs.edit().putBoolean(KEY_SQUARE_VIDEO_THUMBNAILS, value).apply()
    }

    fun setVideoFullBleed(value: Boolean) {
        videoFullBleed.value = value
        prefs.edit().putBoolean(KEY_VIDEO_FULL_BLEED, value).apply()
    }

    fun setVideoFill(value: Boolean) {
        videoFill.value = value
        prefs.edit().putBoolean(KEY_VIDEO_FILL, value).apply()
    }

    fun setSmartVersionAlignment(value: Boolean) {
        smartVersionAlignment.value = value
        prefs.edit().putBoolean(KEY_SMART_VERSION_ALIGNMENT, value).apply()
    }

    fun setReduceDynamicBlur(value: Boolean) {
        val base = resolveEffectivePerformancePolicy(performanceProfile.value, autoDeviceTier.value)
        reduceBlurOverride = if (value == base.reduceDynamicBlur) null else value
        if (this::prefs.isInitialized) {
            prefs.edit().apply {
                val override = reduceBlurOverride
                if (override != null) putBoolean(KEY_REDUCE_BLUR_OVERRIDE, override)
                else remove(KEY_REDUCE_BLUR_OVERRIDE)
            }.apply()
        }
        applyPerformancePolicy(syncLinked = false)
    }

    fun setSurfaceStyle(value: SurfaceStyle) {
        val isLiquid = value.isLiquidLike
        surfaceStyle.value = value
        liquidGlass.value = isLiquid
        val editor = prefs.edit()
            .putString(KEY_SURFACE_STYLE, value.name)
            .putBoolean(KEY_LIQUID_GLASS, isLiquid)
        if (isLiquid && dockStyle.value != DockStyle.NORMAL && dockStyle.value != DockStyle.LIQUID) {
            editor.putString(KEY_PREVIOUS_DOCK_STYLE, dockStyle.value.name)
            dockStyle.value = DockStyle.LIQUID
            editor.putString(KEY_DOCK_STYLE, DockStyle.LIQUID.name)
        } else if (!isLiquid && dockStyle.value == DockStyle.LIQUID) {
            val restored = prefs.getString(KEY_PREVIOUS_DOCK_STYLE, null)
                ?.let { runCatching { DockStyle.valueOf(it) }.getOrNull() }
                ?.takeIf { it != DockStyle.LIQUID }
                ?: DockStyle.ADAPTIVE
            dockStyle.value = restored
            editor.putString(KEY_DOCK_STYLE, restored.name)
        }
        editor.apply()
    }

    fun setDockStyle(value: DockStyle) {
        dockStyle.value = value
        val editor = prefs.edit().putString(KEY_DOCK_STYLE, value.name)
        if (value != DockStyle.LIQUID) {
            editor.putString(KEY_PREVIOUS_DOCK_STYLE, value.name)
            if (surfaceStyle.value.isLiquidLike) {
                val nextSurface = if (value == DockStyle.NORMAL) SurfaceStyle.SOLID else SurfaceStyle.FROST
                surfaceStyle.value = nextSurface
                editor.putString(KEY_SURFACE_STYLE, nextSurface.name)
            }
            liquidGlass.value = false
            editor.putBoolean(KEY_LIQUID_GLASS, false)
        } else {
            surfaceStyle.value = SurfaceStyle.LIQUID_GLASS
            liquidGlass.value = true
            editor.putString(KEY_SURFACE_STYLE, SurfaceStyle.LIQUID_GLASS.name)
            editor.putBoolean(KEY_LIQUID_GLASS, true)
        }
        editor.apply()
    }

    fun setLiquidGlass(value: Boolean) {
        val targetSurface = if (value) {
            SurfaceStyle.LIQUID_GLASS
        } else {
            val fallbackDock = prefs.getString(KEY_PREVIOUS_DOCK_STYLE, null)
                ?.let { runCatching { DockStyle.valueOf(it) }.getOrNull() }
                ?.takeIf { it != DockStyle.LIQUID }
                ?: dockStyle.value.takeIf { it != DockStyle.LIQUID }
                ?: DockStyle.ADAPTIVE
            if (fallbackDock == DockStyle.NORMAL) SurfaceStyle.SOLID else SurfaceStyle.FROST
        }
        setSurfaceStyle(targetSurface)
    }

    fun setAdaptiveDockBlurIntensity(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        adaptiveDockBlurIntensity.value = clamped
        prefs.edit().putFloat(KEY_ADAPTIVE_DOCK_BLUR_INTENSITY, clamped).apply()
    }

    fun setLiquidGlassIntensity(value: Float) {
        val clamped = value.coerceIn(0.1f, 1f)
        liquidGlassIntensity.value = clamped
        prefs.edit().putFloat(KEY_LIQUID_GLASS_INTENSITY, clamped).apply()
    }

    fun setOpticalGlassV3Blur(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        opticalGlassV3Blur.value = clamped
        prefs.edit().putFloat(KEY_OPTICAL_GLASS_V3_BLUR, clamped).apply()
    }

    fun setOpticalGlassV3Depth(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        opticalGlassV3Depth.value = clamped
        prefs.edit().putFloat(KEY_OPTICAL_GLASS_V3_DEPTH, clamped).apply()
    }

    fun setSyncSurfaceStyleToNowPlaying(value: Boolean) {
        syncSurfaceStyleToNowPlaying.value = value
        val editor = prefs.edit().putBoolean(KEY_SYNC_SURFACE_STYLE_TO_NOW_PLAYING, value)
        if (!value && !prefs.contains(KEY_NOW_PLAYING_SURFACE_STYLE)) {
            nowPlayingSurfaceStyle.value = surfaceStyle.value
            editor.putString(KEY_NOW_PLAYING_SURFACE_STYLE, surfaceStyle.value.name)
        }
        editor.apply()
    }

    fun setNowPlayingSurfaceStyle(value: SurfaceStyle) {
        nowPlayingSurfaceStyle.value = value
        prefs.edit().putString(KEY_NOW_PLAYING_SURFACE_STYLE, value.name).apply()
    }

    fun setHighPerformanceMode(value: Boolean) {
        setPerformanceProfile(if (value) PerformanceProfile.HIGH else PerformanceProfile.BALANCED)
    }

    fun setPerformanceRefreshRate(value: Int) {
        val normalized = normalizePerformanceRefreshRate(value)
        performanceRefreshRate.value = normalized
        prefs.edit().putInt(KEY_PERFORMANCE_REFRESH_RATE, normalized).apply()
    }

    fun setDisplayDensityScale(value: Float) {
        val clamped = ((kotlin.math.round(value * 100f)) / 100f)
            .coerceIn(MIN_DISPLAY_DENSITY_SCALE, MAX_DISPLAY_DENSITY_SCALE)
        displayDensityScale.value = clamped
        prefs.edit().putFloat(KEY_DISPLAY_DENSITY_SCALE, clamped).apply()
    }

    fun setPlayerAnimationSpeed(value: Float) {
        val clamped = ((kotlin.math.round(value * 10f)) / 10f)
            .coerceIn(MIN_PLAYER_ANIMATION_SPEED, MAX_PLAYER_ANIMATION_SPEED)
        playerAnimationSpeed.value = clamped
        if (this::prefs.isInitialized) {
            prefs.edit().putFloat(KEY_PLAYER_ANIMATION_SPEED, clamped).apply()
        }
    }

    fun setMiniplayerAnimationSpeed(value: Float) {
        val clamped = ((kotlin.math.round(value * 10f)) / 10f)
            .coerceIn(MIN_MINIPLAYER_ANIMATION_SPEED, MAX_MINIPLAYER_ANIMATION_SPEED)
        miniplayerAnimationSpeed.value = clamped
        if (this::prefs.isInitialized) {
            prefs.edit().putFloat(KEY_MINIPLAYER_ANIMATION_SPEED, clamped).apply()
        }
    }

    fun setLyricsBlur(value: Boolean) {
        lyricsBlur.value = value
        prefs.edit().putBoolean(KEY_LYRICS_BLUR, value).apply()
    }

    /** Per-song in-memory offset; intentionally not persisted so each track starts at 0 ms. */
    fun setLyricsOffsetMs(value: Int) {
        val normalized = value.coerceIn(MIN_LYRICS_OFFSET_MS, MAX_LYRICS_OFFSET_MS)
        if (lyricsOffsetMs.value == normalized) return
        lyricsOffsetMs.value = normalized
    }

    /** Blank restores "follow the app language"; see [translationLanguage]. */
    fun setTranslationLanguage(value: String) {
        translationLanguage.value = value
        prefs.edit().putString(KEY_TRANSLATION_LANGUAGE, value).apply()
    }

    fun setSyncedLyrics(value: Boolean) {
        syncedLyrics.value = value
        prefs.edit().putBoolean(KEY_SYNCED_LYRICS, value).apply()
    }

    fun setLyricsSources(value: Set<LyricsSource>) {
        lyricsSources.value = value
        prefs.edit()
            .putString(KEY_LYRICS_SOURCES, value.joinToString(",") { it.name })
            // Everything that was on the list this choice was made from, so a
            // later build can tell a source the user turned off from one they
            // have never been shown. See [readLyricsSources].
            .putString(KEY_LYRICS_SOURCES_SEEN, LyricsSource.offered.joinToString(",") { it.name })
            .apply()
    }

    /**
     * Stored as a joined list of names rather than a string set: a name that
     * no longer exists — a source dropped in a later build — has to fall out
     * quietly, and the default when nothing has been saved is "all of them",
     * which a missing key and an empty set would otherwise be unable to tell
     * apart.
     *
     * A source *added* by an upgrade is enabled rather than left out. Absence
     * from a saved list is a decision only about the sources that list was
     * chosen from; a new one was never on it, so its absence says nothing, and
     * treating it as "off" would ship a source nobody could discover without
     * first going and looking for it. [KEY_LYRICS_SOURCES_SEEN] is what makes
     * the two cases distinguishable — before it existed, [LEGACY_SOURCES]
     * stands in as the list of everything there was to have an opinion about.
     */
    private fun readLyricsSources(): Set<LyricsSource> {
        val stored = prefs.getString(KEY_LYRICS_SOURCES, null)
            ?: return LyricsSource.offered.toSet()
        val chosen = stored.split(",").toSources()
        val seen = prefs.getString(KEY_LYRICS_SOURCES_SEEN, null)
            ?.split(",")?.toSources()
            ?: LEGACY_SOURCES
        return (chosen + LyricsSource.entries.filter { it !in seen }).filterNot { it.hidden }.toSet()
    }

    private fun List<String>.toSources(): Set<LyricsSource> =
        mapNotNull { name -> LyricsSource.entries.firstOrNull { it.name == name } }.toSet()

    /**
     * The sources that existed before [KEY_LYRICS_SOURCES_SEEN] was written.
     * Fixed forever: it describes what an old build could have saved, so it
     * does not grow when [LyricsSource] does.
     */
    private val LEGACY_SOURCES = setOf(
        LyricsSource.LYRICS_PLUS,
        LyricsSource.BETTER_LYRICS,
        LyricsSource.SIMP_MUSIC,
        LyricsSource.KUGOU,
        LyricsSource.LRCLIB,
        LyricsSource.GENIUS,
    )

    fun setLyricsSourceOrder(value: List<LyricsSource>) {
        lyricsSourceOrder.value = value
        prefs.edit().putString(KEY_LYRICS_SOURCE_ORDER, value.joinToString(",") { it.name }).apply()
    }

    /**
     * A named source dropped from the stored order — an upgrade removed or
     * hid it since it was saved — falls out on read; one added since slots in
     * after its declared neighbour (see [LyricsSource.ordered]), so a fresh
     * install and an upgraded one agree on where a new source lands until the
     * user says otherwise.
     */
    private fun readLyricsSourceOrder(): List<LyricsSource> {
        val stored = prefs.getString(KEY_LYRICS_SOURCE_ORDER, null)
            ?: return LyricsSource.offered
        val saved = stored.split(",")
            .mapNotNull { name -> LyricsSource.entries.firstOrNull { it.name == name } }
        return LyricsSource.ordered(saved)
    }

    fun setPrioritizeSyllableSync(value: Boolean) {
        prioritizeSyllableSync.value = value
        prefs.edit().putBoolean(KEY_PRIORITIZE_SYLLABLE_SYNC, value).apply()
    }

    /** Returns the remembered custom lyrics provider for [videoId], if still offered. */
    fun preferredLyricsProvider(videoId: String): LyricsSource? {
        if (videoId.isBlank()) return null
        return synchronized(songLyricsProvidersLock) {
            songLyricsProviders[videoId]?.takeUnless { it.hidden }
        }
    }

    /** Remembers (or clears) a per-song custom lyrics provider across queue/playlist replays. */
    fun setPreferredLyricsProvider(videoId: String, source: LyricsSource?) {
        if (videoId.isBlank()) return
        val serialized = synchronized(songLyricsProvidersLock) {
            songLyricsProviders.remove(videoId)
            if (source != null && !source.hidden) {
                songLyricsProviders[videoId] = source
                while (songLyricsProviders.size > MAX_SONG_LYRICS_PROVIDERS) {
                    val eldest = songLyricsProviders.entries.iterator().next().key
                    songLyricsProviders.remove(eldest)
                }
            }
            songLyricsProviders.entries.joinToString("\n") { "${it.key}=${it.value.name}" }
        }
        prefs.edit().putString(KEY_SONG_LYRICS_PROVIDERS, serialized).apply()
    }

    private fun readSongLyricsProviders() {
        val raw = prefs.getString(KEY_SONG_LYRICS_PROVIDERS, null).orEmpty()
        synchronized(songLyricsProvidersLock) {
            songLyricsProviders.clear()
            raw.lineSequence().forEach { line ->
                val sep = line.indexOf('=')
                if (sep <= 0 || sep >= line.lastIndex) return@forEach
                val id = line.substring(0, sep)
                val name = line.substring(sep + 1)
                val source = LyricsSource.entries.firstOrNull { it.name == name && !it.hidden }
                    ?: return@forEach
                songLyricsProviders[id] = source
            }
        }
    }

    /**
     * Puts the source list, its order and [prioritizeSyllableSync] back the
     * way a fresh install finds them. [syncedLyrics] itself is left alone —
     * this is "start over on *which* lyrics", not "turn lyrics off".
     */
    fun resetLyricsSourceSettings() {
        setLyricsSources(LyricsSource.offered.toSet())
        setLyricsSourceOrder(LyricsSource.offered)
        setPrioritizeSyllableSync(false)
    }

    fun setCoverAnimation(value: CoverAnimationMode) {
        coverAnimation.value = value
        prefs.edit().putString(KEY_COVER_ANIMATION, value.name).apply()
    }

    fun setMiniPlayerTimelineStyle(value: MiniPlayerTimelineStyle) {
        miniPlayerTimelineStyle.value = value
        prefs.edit().putString(KEY_MINIPLAYER_TIMELINE_STYLE, value.name).apply()
    }

    fun setPlayerWaveStyle(value: PlayerWaveStyle) {
        playerWaveStyle.value = value
        prefs.edit().putString(KEY_PLAYER_WAVE_STYLE, value.name).apply()
        val synced = ProgressBarStyle.fromPlayerWaveStyle(value)
        progressBarStyle.value = synced
        prefs.edit().putString(KEY_PROGRESS_BAR_STYLE, synced.storageKey).apply()
    }

    fun setProgressBarStyle(value: ProgressBarStyle) {
        progressBarStyle.value = value
        prefs.edit().putString(KEY_PROGRESS_BAR_STYLE, value.storageKey).apply()
        value.toPlayerWaveStyle()?.let { wave ->
            playerWaveStyle.value = wave
            prefs.edit().putString(KEY_PLAYER_WAVE_STYLE, wave.name).apply()
        }
    }

    const val MIN_SQUIGGLE_FREQUENCY = 0.10f
    const val MAX_SQUIGGLE_FREQUENCY = 2.2f
    const val MIN_SQUIGGLE_AMPLITUDE = 0.2f
    const val MAX_SQUIGGLE_AMPLITUDE = 2.0f
    const val DEFAULT_WAVE_STROKE_WIDTH_DP = 5.5f
    const val MIN_WAVE_STROKE_WIDTH_DP = 0.5f
    const val MAX_WAVE_STROKE_WIDTH_DP = 10.5f

    fun clampSquiggleFrequency(value: Float): Float =
        value.coerceIn(MIN_SQUIGGLE_FREQUENCY, MAX_SQUIGGLE_FREQUENCY)

    fun clampSquiggleAmplitude(value: Float): Float =
        value.coerceIn(MIN_SQUIGGLE_AMPLITUDE, MAX_SQUIGGLE_AMPLITUDE)

    fun clampWaveStrokeWidthDp(value: Float): Float =
        value.coerceIn(MIN_WAVE_STROKE_WIDTH_DP, MAX_WAVE_STROKE_WIDTH_DP)

    fun setSquiggleFrequency(value: Float) {
        val clamped = clampSquiggleFrequency(value)
        squiggleFrequency.value = clamped
        prefs.edit().putFloat(KEY_SQUIGGLE_FREQUENCY, clamped).apply()
    }

    fun setSquiggleAmplitude(value: Float) {
        val clamped = clampSquiggleAmplitude(value)
        squiggleAmplitude.value = clamped
        prefs.edit().putFloat(KEY_SQUIGGLE_AMPLITUDE, clamped).apply()
    }

    fun setSquiggleStrokeWidthDp(value: Float) {
        val clamped = clampWaveStrokeWidthDp(value)
        squiggleStrokeWidthDp.value = clamped
        prefs.edit().putFloat(KEY_SQUIGGLE_STROKE_WIDTH_DP, clamped).apply()
    }

    fun setSquiggleSpeed(value: Float) {
        val clamped = value.coerceIn(0.0f, 2.2f)
        squiggleSpeed.value = clamped
        prefs.edit().putFloat(KEY_SQUIGGLE_SPEED, clamped).apply()
    }

    fun setSilkStrandsStrokeWidthDp(value: Float) {
        val clamped = clampWaveStrokeWidthDp(value)
        silkStrandsStrokeWidthDp.value = clamped
        prefs.edit().putFloat(KEY_SILK_STRANDS_STROKE_WIDTH_DP, clamped).apply()
    }

    fun setNeonWaveStrokeWidthDp(value: Float) {
        val clamped = clampWaveStrokeWidthDp(value)
        neonWaveStrokeWidthDp.value = clamped
        prefs.edit().putFloat(KEY_NEON_WAVE_STROKE_WIDTH_DP, clamped).apply()
    }

    const val MIN_ONE_UI_WAVE_HEIGHT = 0.4f
    const val MAX_ONE_UI_WAVE_HEIGHT = 1.6f
    const val MIN_ONE_UI_WAVE_SPEED = 0.3f
    const val MAX_ONE_UI_WAVE_SPEED = 2.2f

    fun clampOneUiWaveHeight(value: Float): Float =
        value.coerceIn(MIN_ONE_UI_WAVE_HEIGHT, MAX_ONE_UI_WAVE_HEIGHT)

    fun clampOneUiWaveSpeed(value: Float): Float =
        value.coerceIn(MIN_ONE_UI_WAVE_SPEED, MAX_ONE_UI_WAVE_SPEED)

    fun setOneUiWaveHeight(value: Float) {
        val clamped = clampOneUiWaveHeight(value)
        oneUiWaveHeight.value = clamped
        prefs.edit().putFloat(KEY_ONE_UI_WAVE_HEIGHT, clamped).apply()
    }

    fun setOneUiWaveSpeed(value: Float) {
        val clamped = clampOneUiWaveSpeed(value)
        oneUiWaveSpeed.value = clamped
        prefs.edit().putFloat(KEY_ONE_UI_WAVE_SPEED, clamped).apply()
    }

    fun setOneUiProgressVariant(value: OneUiProgressVariant) {
        oneUiProgressVariant.value = value
        prefs.edit().putString(KEY_ONE_UI_PROGRESS_VARIANT, value.storageKey).apply()
    }

    fun setPlayerElasticConfig(value: PlayerElasticConfig) {
        playerElasticConfig.value = value
        prefs.edit()
            .putBoolean(KEY_PLAYER_ELASTIC_ENABLED, value.enabled)
            .putBoolean(KEY_PLAYER_ELASTIC_PODCAST_ENABLED, value.podcastEnabled)
            .putBoolean(KEY_PLAYER_ELASTIC_PLAY_PILL, value.playPillInteraction)
            .putBoolean(KEY_PLAYER_ELASTIC_SHUFFLE, value.shuffle)
            .putBoolean(KEY_PLAYER_ELASTIC_PREVIOUS, value.previous)
            .putBoolean(KEY_PLAYER_ELASTIC_PLAY_PAUSE, value.playPause)
            .putBoolean(KEY_PLAYER_ELASTIC_NEXT, value.next)
            .putBoolean(KEY_PLAYER_ELASTIC_REPEAT, value.repeat)
            .putBoolean(KEY_PLAYER_ELASTIC_LYRICS, value.lyrics)
            .putBoolean(KEY_PLAYER_ELASTIC_QUALITY_PILL, value.qualityPill)
            .putBoolean(KEY_PLAYER_ELASTIC_QUEUE, value.queue)
            .apply()
    }

    fun updatePlayerElasticConfig(transform: (PlayerElasticConfig) -> PlayerElasticConfig) {
        setPlayerElasticConfig(transform(playerElasticConfig.value))
    }

    fun setAnimatedCanvas(value: Boolean) {
        animatedCanvas.value = value
        prefs.edit().apply {
            putBoolean(KEY_ANIMATED_CANVAS, value)
            if (linkAutomixAndCanvas.value) putBoolean(KEY_PRE_LINK_ANIMATED_CANVAS, value)
        }.apply()
    }

    fun setSpeedDialWidgetStyle(value: SpeedDialWidgetStyle) {
        speedDialWidgetStyle.value = value
        prefs.edit().putString(KEY_SPEED_DIAL_WIDGET_STYLE, value.name).apply()
    }

    fun setCanvasOverCellular(value: Boolean) {
        canvasOverCellular.value = value
        prefs.edit().putBoolean(KEY_CANVAS_OVER_CELLULAR, value).apply()
    }

    fun setSpotifyCanvasAutoHide(value: Boolean) {
        spotifyCanvasAutoHide.value = value
        prefs.edit().putBoolean(KEY_SPOTIFY_CANVAS_AUTO_HIDE, value).apply()
    }

    fun setCanvasProviderOrder(value: List<CanvasProvider>) {
        val normalized = CanvasProvider.normalize(value)
        val spotifyFirst = normalized.firstOrNull() == CanvasProvider.SPOTIFY
        canvasProviderOrder.value = normalized
        prioritizeSpotifyCanvas.value = spotifyFirst
        prefs.edit()
            .putString(KEY_CANVAS_PROVIDER_ORDER, CanvasProvider.serialize(normalized))
            .putBoolean(KEY_PRIORITIZE_SPOTIFY_CANVAS, spotifyFirst)
            .apply()
    }

    fun resetCanvasProviderOrder() {
        setCanvasProviderOrder(CanvasProvider.defaultOrder)
        disabledCanvasProviders.value = emptySet()
        prefs.edit().remove(KEY_DISABLED_CANVAS_PROVIDERS).apply()
    }

    fun setCanvasProviderEnabled(provider: CanvasProvider, enabled: Boolean) {
        val updated = if (enabled) {
            disabledCanvasProviders.value - provider
        } else {
            disabledCanvasProviders.value + provider
        }
        disabledCanvasProviders.value = updated
        prefs.edit()
            .putString(KEY_DISABLED_CANVAS_PROVIDERS, updated.joinToString(",") { it.name })
            .apply()
    }

    fun activeCanvasProviders(): List<CanvasProvider> =
        canvasProviderOrder.value.filterNot { it in disabledCanvasProviders.value }

    fun setPrioritizeSpotifyCanvas(value: Boolean) {
        val rest = canvasProviderOrder.value.filterNot { it == CanvasProvider.SPOTIFY }
        val updated = if (value) {
            listOf(CanvasProvider.SPOTIFY) + rest
        } else {
            rest + CanvasProvider.SPOTIFY
        }
        setCanvasProviderOrder(updated)
    }

    fun setFullBleedArtwork(value: Boolean) {
        fullBleedArtwork.value = value
        if (this::prefs.isInitialized) {
            prefs.edit().apply {
                putBoolean(KEY_FULL_BLEED_ARTWORK, value)
                if (playerLayoutMode.value == PlayerLayoutMode.VINYL_RECORD) {
                    remove(KEY_PRE_VINYL_FULL_BLEED_ARTWORK)
                }
            }.apply()
        }
    }

    fun setTapArtworkToToggleFullScreen(value: Boolean) {
        tapArtworkToToggleFullScreen.value = value
        prefs.edit().putBoolean(KEY_TAP_TOGGLE_FULL_BLEED_ARTWORK, value).apply()
    }

    fun setLegacyMeshGradient(value: Boolean) {
        legacyMeshGradient.value = value
        prefs.edit().putBoolean(KEY_LEGACY_MESH_GRADIENT, value).apply()
    }

    fun setLiveBlur(value: Boolean) {
        liveBlur.value = value
        prefs.edit().apply {
            putBoolean(KEY_LIVE_BLUR, value)
            if (linkAutomixAndCanvas.value) putBoolean(KEY_PRE_LINK_LIVE_BLUR, value)
        }.apply()
    }



    fun setPlayerOptionsStyle(value: PlayerOptionsStyle) {
        playerOptionsStyle.value = value
        if (this::prefs.isInitialized) {
            prefs.edit().putString(KEY_PLAYER_OPTIONS_STYLE, value.name).apply()
        }
    }

    fun setPlayerInterfaceStyle(value: PlayerInterfaceStyle) {
        playerInterfaceStyle.value = value
        if (this::prefs.isInitialized) {
            prefs.edit().putString(KEY_PLAYER_INTERFACE_STYLE, value.name).apply()
        }
    }

    fun setPlayerLayoutMode(value: PlayerLayoutMode) {
        val previous = playerLayoutMode.value
        playerLayoutMode.value = value
        if (!this::prefs.isInitialized) {
            if (previous != PlayerLayoutMode.VINYL_RECORD && value == PlayerLayoutMode.VINYL_RECORD) {
                fullBleedArtwork.value = false
            }
            return
        }
        prefs.edit().apply {
            putString(KEY_PLAYER_LAYOUT_MODE, value.name)
            if (previous != PlayerLayoutMode.VINYL_RECORD && value == PlayerLayoutMode.VINYL_RECORD) {
                putBoolean(KEY_PRE_VINYL_FULL_BLEED_ARTWORK, fullBleedArtwork.value)
                fullBleedArtwork.value = false
                putBoolean(KEY_FULL_BLEED_ARTWORK, false)
            } else if (previous == PlayerLayoutMode.VINYL_RECORD && value != PlayerLayoutMode.VINYL_RECORD) {
                if (prefs.contains(KEY_PRE_VINYL_FULL_BLEED_ARTWORK)) {
                    val saved = prefs.getBoolean(KEY_PRE_VINYL_FULL_BLEED_ARTWORK, false)
                    fullBleedArtwork.value = saved
                    putBoolean(KEY_FULL_BLEED_ARTWORK, saved)
                    remove(KEY_PRE_VINYL_FULL_BLEED_ARTWORK)
                }
            }
        }.apply()
    }

    fun setFullscreenArtworkLyricsStyle(value: FullscreenArtworkLyricsStyle) {
        fullscreenArtworkLyricsStyle.value = value
        if (this::prefs.isInitialized) {
            prefs.edit().putString(KEY_FULLSCREEN_ARTWORK_LYRICS_STYLE, value.name).apply()
        }
    }

    fun setSongSwipeRightAction(value: SongSwipeAction) {
        songSwipeRightAction.value = value
        if (this::prefs.isInitialized) {
            prefs.edit().putString(KEY_SONG_SWIPE_RIGHT_ACTION, value.name).apply()
        }
    }

    fun setSongSwipeLeftAction(value: SongSwipeAction) {
        songSwipeLeftAction.value = value
        songSwipeLeftCustomized.value = true
        if (this::prefs.isInitialized) {
            prefs.edit().putString(KEY_SONG_SWIPE_LEFT_ACTION, value.name).apply()
        }
    }

    fun resetSongSwipeLeftAction() {
        songSwipeLeftAction.value = SongSwipeAction.ADD_TO_QUEUE
        songSwipeLeftCustomized.value = false
        if (this::prefs.isInitialized) prefs.edit().remove(KEY_SONG_SWIPE_LEFT_ACTION).apply()
    }

    fun setEnableBreathingAura(value: Boolean) {
        enableBreathingAura.value = value
        if (this::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_ENABLE_BREATHING_AURA, value).apply()
        }
    }

    fun setLandscapeFontScale(value: LandscapeFontScale) {
        landscapeFontScale.value = value
        if (this::prefs.isInitialized) {
            prefs.edit().putString(KEY_LANDSCAPE_FONT_SCALE, value.name).apply()
        }
    }

    fun setLastPlayerScreen(value: LastPlayerScreen) {
        if (lastPlayerScreen.value == value) return
        lastPlayerScreen.value = value
        prefs.edit().putString(KEY_LAST_PLAYER_SCREEN, value.name).apply()
    }

    fun setPlayAlongTuning(value: GuitarTuning) {
        if (playAlongTuning.value == value) return
        playAlongTuning.value = value
        if (this::prefs.isInitialized) {
            prefs.edit().putString(KEY_PLAY_ALONG_TUNING, value.name).apply()
        }
    }

    fun setPlayAlongShowFingerNumbers(value: Boolean) {
        if (playAlongShowFingerNumbers.value == value) return
        playAlongShowFingerNumbers.value = value
        if (this::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_PLAY_ALONG_FINGER_NUMBERS, value).apply()
        }
    }

    fun setPlayAlongLeftHanded(value: Boolean) {
        if (playAlongLeftHanded.value == value) return
        playAlongLeftHanded.value = value
        if (this::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_PLAY_ALONG_LEFT_HANDED, value).apply()
        }
    }

    fun setPlayAlongNeuralModelEnabled(value: Boolean) {
        if (playAlongNeuralModelEnabled.value == value) return
        playAlongNeuralModelEnabled.value = value
        if (this::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_PLAY_ALONG_NEURAL_MODEL, value).apply()
        }
    }

    /**
     * Clamped to [DEFAULT_CACHE_LIMIT_BYTES]..[MAX_CACHE_LIMIT_BYTES] — the floor is the default, not zero.
     * Anything past [MAX_CACHE_LIMIT_BYTES] is [UNLIMITED_CACHE_LIMIT_BYTES].
     */
    fun setAudioCacheLimitBytes(value: Long) {
        val clamped = clampCacheLimit(value)
        audioCacheLimitBytes.value = clamped
        prefs.edit().putLong(KEY_CACHE_LIMIT, clamped).apply()
    }

    private fun clampCacheLimit(value: Long): Long =
        if (value > MAX_CACHE_LIMIT_BYTES) UNLIMITED_CACHE_LIMIT_BYTES
        else value.coerceAtLeast(DEFAULT_CACHE_LIMIT_BYTES)

    fun setShowCacheFolder(value: Boolean) {
        showCacheFolder.value = value
        prefs.edit().putBoolean(KEY_SHOW_CACHE_FOLDER, value).apply()
    }

    fun setLastfmEnabled(value: Boolean) {
        lastfmEnabled.value = value
        prefs.edit().putBoolean(KEY_LASTFM_ENABLED, value).apply()
    }

    fun setLastfmUsername(value: String) {
        lastfmUsername.value = value
        prefs.edit().putString(KEY_LASTFM_USERNAME, value).apply()
    }

    fun setLastfmSessionKey(value: String) {
        lastfmSessionKey.value = value
        writeSecret(KEY_LASTFM_SESSION_KEY, value)
    }

    fun setLastfmApiKey(value: String) {
        val trimmed = value.trim()
        lastfmApiKey.value = trimmed.ifBlank { BuildConfig.LASTFM_API_KEY.trim() }
        writeSecret(KEY_LASTFM_API_KEY, trimmed)
    }

    fun setLastfmSecret(value: String) {
        val trimmed = value.trim()
        lastfmSecret.value = trimmed.ifBlank { BuildConfig.LASTFM_SECRET.trim() }
        writeSecret(KEY_LASTFM_SECRET, trimmed)
    }

    fun setLastfmEndpoint(value: String) {
        lastfmEndpoint.value = value
        prefs.edit().putString(KEY_LASTFM_ENDPOINT, value).apply()
    }

    fun setSpotifySpdcToken(value: String) {
        spotifySpdcToken.value = value
        writeSecret(KEY_SPOTIFY_SPDC_TOKEN, value)
        SpotifyToken.invalidate()
        com.music.bitchord.data.spotify.SpotifyRateLimit.reset()
        CanvasRepository.clearCache()
    }

    fun setLastfmScrobbleEnabled(value: Boolean) {
        lastfmScrobbleEnabled.value = value
        if (!value) lastfmNowPlaying.value = false
        prefs.edit()
            .putBoolean(KEY_LASTFM_SCROBBLE_ENABLED, value)
            .putBoolean(KEY_LASTFM_NOW_PLAYING, if (value) lastfmNowPlaying.value else false)
            .apply()
    }

    fun setLastfmNowPlaying(value: Boolean) {
        if (!lastfmScrobbleEnabled.value && value) return
        lastfmNowPlaying.value = value
        prefs.edit().putBoolean(KEY_LASTFM_NOW_PLAYING, value).apply()
    }

    fun setOutputPcmMode(value: OutputPcmMode) {
        outputPcmMode.value = value
        prefs.edit().putString(KEY_OUTPUT_PCM_MODE, value.name).apply()
    }

    fun setPreferUsbDac(value: Boolean) {
        preferUsbDac.value = value
        prefs.edit().putBoolean(KEY_PREFER_USB_DAC, value).apply()
    }

    fun setLoudnessOffOnSpeaker(value: Boolean) {
        loudnessOffOnSpeaker.value = value
        prefs.edit().putBoolean(KEY_LOUDNESS_OFF_ON_SPEAKER, value).apply()
    }

    fun setLoudnessNormalization(value: Boolean) {
        loudnessNormalization.value = value
        prefs.edit().putBoolean(KEY_LOUDNESS_NORMALIZATION, value).apply()
    }

    fun setExtraLowVolume(value: Boolean) {
        extraLowVolume.value = value
        LocalPlaybackVolume.extraLowEnabled = value
        prefs.edit().putBoolean(KEY_EXTRA_LOW_VOLUME, value).apply()
    }

    fun setSmoothPause(value: Boolean) {
        smoothPause.value = value
        prefs.edit().putBoolean(KEY_SMOOTH_PAUSE, value).apply()
    }

    fun setExportDownloads(value: Boolean) {
        exportDownloads.value = value
        prefs.edit().putBoolean(KEY_EXPORT_DOWNLOADS, value).apply()
    }

    fun setSaveToCustomDownloadLocation(value: Boolean) {
        saveToCustomDownloadLocation.value = value
        prefs.edit().putBoolean(KEY_SAVE_TO_CUSTOM_DOWNLOAD_LOCATION, value).apply()
    }

    fun setCustomDownloadLocationUri(value: String?) {
        customDownloadLocationUri.value = value
        if (value != null) {
            prefs.edit().putString(KEY_CUSTOM_DOWNLOAD_LOCATION_URI, value).apply()
        } else {
            prefs.edit().remove(KEY_CUSTOM_DOWNLOAD_LOCATION_URI).apply()
        }
    }

    fun setDownloadLyricsOffline(value: Boolean) {
        downloadLyricsOffline.value = value
        prefs.edit().putBoolean(KEY_DOWNLOAD_LYRICS_OFFLINE, value).apply()
    }

    fun setNeverAskDownloadLyricsOffline(value: Boolean) {
        neverAskDownloadLyricsOffline.value = value
        prefs.edit().putBoolean(KEY_NEVER_ASK_DOWNLOAD_LYRICS_OFFLINE, value).apply()
    }

    fun customDownloadLocationDisplay(): String {
        val uri = customDownloadLocationUri.value
        if (uri.isNullOrBlank()) return "Download/Music/ChordPlay/Downloads"
        return LocalMediaRepository.selectedFolderLabel(uri) ?: "Download/Music/ChordPlay/Downloads"
    }

    fun setLastfmPrimaryArtistOnly(value: Boolean) {
        lastfmPrimaryArtistOnly.value = value
        prefs.edit().putBoolean(KEY_LASTFM_PRIMARY_ARTIST_ONLY, value).apply()
    }

    fun setScrobbleMinDuration(value: Int) {
        scrobbleMinDuration.value = value
        prefs.edit().putInt(KEY_SCROBBLE_MIN_DURATION, value).apply()
    }

    fun setScrobbleDelayPercent(value: Float) {
        scrobbleDelayPercent.value = value
        prefs.edit().putFloat(KEY_SCROBBLE_DELAY_PERCENT, value).apply()
    }

    fun setScrobbleDelaySeconds(value: Int) {
        scrobbleDelaySeconds.value = value
        prefs.edit().putInt(KEY_SCROBBLE_DELAY_SECONDS, value).apply()
    }

    fun setListenBrainzEnabled(value: Boolean) {
        listenBrainzEnabled.value = value
        prefs.edit().putBoolean(KEY_LISTENBRAINZ_ENABLED, value).apply()
    }

    fun setListenBrainzToken(value: String) {
        listenBrainzToken.value = value
        writeSecret(KEY_LISTENBRAINZ_TOKEN, value)
    }

    fun setListenBrainzPrimaryArtistOnly(value: Boolean) {
        listenBrainzPrimaryArtistOnly.value = value
        prefs.edit().putBoolean(KEY_LISTENBRAINZ_PRIMARY_ARTIST_ONLY, value).apply()
    }

    /** Writes through to the encrypted store; pass "" to disconnect. */
    fun setDiscordToken(value: String) {
        discordToken.value = value
        authStore.discordToken = value.ifEmpty { null }
    }

    fun setDiscordAccount(username: String, name: String, avatar: String?) {
        discordUsername.value = username
        discordName.value = name
        discordAvatar.value = avatar.orEmpty()
        prefs.edit()
            .putString(KEY_DISCORD_USERNAME, username)
            .putString(KEY_DISCORD_NAME, name)
            .putString(KEY_DISCORD_AVATAR, avatar.orEmpty())
            .apply()
    }

    fun setDiscordRpcEnabled(value: Boolean) {
        discordRpcEnabled.value = value
        prefs.edit().putBoolean(KEY_DISCORD_RPC_ENABLED, value).apply()
    }

    fun setDiscordUseDetails(value: Boolean) {
        discordUseDetails.value = value
        prefs.edit().putBoolean(KEY_DISCORD_USE_DETAILS, value).apply()
    }

    fun setDiscordShowAudioQuality(value: Boolean) {
        discordShowAudioQuality.value = value
        prefs.edit().putBoolean(KEY_DISCORD_SHOW_AUDIO_QUALITY, value).apply()
    }

    fun setDiscordAdvancedMode(value: Boolean) {
        discordAdvancedMode.value = value
        prefs.edit().putBoolean(KEY_DISCORD_ADVANCED_MODE, value).apply()
    }

    fun setDiscordStatus(value: String) {
        discordStatus.value = value
        prefs.edit().putString(KEY_DISCORD_STATUS, value).apply()
    }

    fun setDiscordActivityType(value: String) {
        discordActivityType.value = value
        prefs.edit().putString(KEY_DISCORD_ACTIVITY_TYPE, value).apply()
    }

    fun setDiscordActivityName(value: String) {
        discordActivityName.value = value
        prefs.edit().putString(KEY_DISCORD_ACTIVITY_NAME, value).apply()
    }

    fun setDiscordButton1Text(value: String) {
        discordButton1Text.value = value
        prefs.edit().putString(KEY_DISCORD_BUTTON_1_TEXT, value).apply()
    }

    fun setDiscordButton1Visible(value: Boolean) {
        discordButton1Visible.value = value
        prefs.edit().putBoolean(KEY_DISCORD_BUTTON_1_VISIBLE, value).apply()
    }

    fun setDiscordButton2Text(value: String) {
        discordButton2Text.value = value
        prefs.edit().putString(KEY_DISCORD_BUTTON_2_TEXT, value).apply()
    }

    fun setDiscordButton2Visible(value: Boolean) {
        discordButton2Visible.value = value
        prefs.edit().putBoolean(KEY_DISCORD_BUTTON_2_VISIBLE, value).apply()
    }

    fun setDiscordInfoDismissed(value: Boolean) {
        discordInfoDismissed.value = value
        prefs.edit().putBoolean(KEY_DISCORD_INFO_DISMISSED, value).apply()
    }

    fun setReplayGenres(value: Boolean) {
        replayGenres.value = value
        prefs.edit().putBoolean(KEY_REPLAY_GENRES, value).apply()
    }

    fun setFilterNonMusicAudio(value: Boolean) {
        filterNonMusicAudio.value = value
        prefs.edit().putBoolean(KEY_FILTER_NON_MUSIC_AUDIO, value).apply()
    }

    fun setLocalMusicSort(value: LocalMusicSort) {
        localMusicSort.value = value
        prefs.edit().putString(KEY_LOCAL_MUSIC_SORT, value.name).apply()
    }

    fun setDownloadedMusicSort(value: LocalMusicSort) {
        downloadedMusicSort.value = value
        prefs.edit().putString(KEY_DOWNLOADED_MUSIC_SORT, value.name).apply()
    }

    fun setHomeShelfOrder(ids: List<String>) {
        val clean = ids.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        homeShelfOrder.value = clean
        prefs.edit().putString(KEY_HOME_SHELF_ORDER, clean.joinToString("\u001F")).apply()
    }

    fun setHomeShelfHidden(id: String, hidden: Boolean) {
        val current = hiddenHomeShelves.value.toMutableSet()
        if (hidden) current.add(id) else current.remove(id)
        hiddenHomeShelves.value = current
        val editor = prefs.edit().putStringSet(KEY_HIDDEN_HOME_SHELVES, current)
        when (id) {
            HomeShelfSlot.MELODY -> {
                homeMelodyVisible.value = !hidden
                editor.putBoolean(KEY_HOME_MELODY_VISIBLE, !hidden)
            }
            HomeShelfSlot.REPLAY -> {
                homeReplayVisible.value = !hidden
                editor.putBoolean(KEY_HOME_REPLAY_VISIBLE, !hidden)
            }
        }
        editor.apply()
    }

    fun setHomeMelodyVisible(visible: Boolean) {
        homeMelodyVisible.value = visible
        val currentHidden = hiddenHomeShelves.value.toMutableSet()
        if (visible) currentHidden.remove(HomeShelfSlot.MELODY) else currentHidden.add(HomeShelfSlot.MELODY)
        hiddenHomeShelves.value = currentHidden
        prefs.edit()
            .putBoolean(KEY_HOME_MELODY_VISIBLE, visible)
            .putStringSet(KEY_HIDDEN_HOME_SHELVES, currentHidden)
            .apply()
    }

    fun setHomeReplayVisible(visible: Boolean) {
        homeReplayVisible.value = visible
        val currentHidden = hiddenHomeShelves.value.toMutableSet()
        if (visible) currentHidden.remove(HomeShelfSlot.REPLAY) else currentHidden.add(HomeShelfSlot.REPLAY)
        hiddenHomeShelves.value = currentHidden
        prefs.edit()
            .putBoolean(KEY_HOME_REPLAY_VISIBLE, visible)
            .putStringSet(KEY_HIDDEN_HOME_SHELVES, currentHidden)
            .apply()
    }

    fun setLibraryReplayVisible(visible: Boolean) {
        libraryReplayVisible.value = visible
        prefs.edit().putBoolean(KEY_LIBRARY_REPLAY_VISIBLE, visible).apply()
    }

    fun setReplayDurationFormat(format: ReplayDurationFormat) {
        replayDurationFormat.value = format
        if (this::prefs.isInitialized) {
            prefs.edit().putString(KEY_REPLAY_DURATION_FORMAT, format.name).apply()
        }
    }

    fun showAllHomeShelves() {
        hiddenHomeShelves.value = emptySet()
        homeMelodyVisible.value = true
        homeReplayVisible.value = true
        prefs.edit()
            .putStringSet(KEY_HIDDEN_HOME_SHELVES, emptySet())
            .putBoolean(KEY_HOME_MELODY_VISIBLE, true)
            .putBoolean(KEY_HOME_REPLAY_VISIBLE, true)
            .apply()
    }

    fun resetHomeShelves() {
        homeShelfOrder.value = emptyList()
        hiddenHomeShelves.value = setOf(DEFAULT_QUICK_PICKS_SHELF_TITLE)
        homeMelodyVisible.value = true
        homeReplayVisible.value = true
        libraryReplayVisible.value = true
        prefs.edit()
            .remove(KEY_HOME_SHELF_ORDER)
            .remove(KEY_HIDDEN_HOME_SHELVES)
            .remove("home_shelf_order")
            .remove("disabled_home_shelves")
            .putBoolean(KEY_HOME_MELODY_VISIBLE, true)
            .putBoolean(KEY_HOME_REPLAY_VISIBLE, true)
            .putBoolean(KEY_LIBRARY_REPLAY_VISIBLE, true)
            .apply()
    }

    fun setPodcastShelfOrder(ids: List<String>) {
        val clean = ids.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        podcastShelfOrder.value = clean
        if (this::prefs.isInitialized) {
            prefs.edit().putString(KEY_PODCAST_SHELF_ORDER, clean.joinToString("\u001F")).apply()
        }
    }

    fun setPodcastShelfHidden(id: String, hidden: Boolean) {
        val current = hiddenPodcastShelves.value.toMutableSet()
        if (hidden) current.add(id) else current.remove(id)
        hiddenPodcastShelves.value = current
        if (this::prefs.isInitialized) {
            prefs.edit().putStringSet(KEY_HIDDEN_PODCAST_SHELVES, current).apply()
        }
    }

    fun showAllPodcastShelves() {
        hiddenPodcastShelves.value = emptySet()
        if (this::prefs.isInitialized) {
            prefs.edit().putStringSet(KEY_HIDDEN_PODCAST_SHELVES, emptySet()).apply()
        }
    }

    fun setPlayerCardOrder(ids: List<String>) {
        val clean = com.music.bitchord.ui.player.orderPlayerCardIds(ids)
        playerCardOrder.value = clean
        if (this::prefs.isInitialized) {
            prefs.edit().putString(KEY_PLAYER_CARD_ORDER, clean.joinToString("\u001F")).apply()
        }
    }

    fun setPlayerCardHidden(id: String, hidden: Boolean) {
        val current = hiddenPlayerCards.value.toMutableSet()
        if (hidden) current.add(id) else current.remove(id)
        hiddenPlayerCards.value = current
        if (this::prefs.isInitialized) {
            prefs.edit().putStringSet(KEY_HIDDEN_PLAYER_CARDS, current).apply()
        }
    }

    fun showAllPlayerCards() {
        hiddenPlayerCards.value = emptySet()
        if (this::prefs.isInitialized) {
            prefs.edit().putStringSet(KEY_HIDDEN_PLAYER_CARDS, emptySet()).apply()
        }
    }

    fun resetPlayerCards() {
        playerCardOrder.value = com.music.bitchord.ui.player.PlayerCardSlot.DEFAULT_ORDER
        hiddenPlayerCards.value = emptySet()
        if (this::prefs.isInitialized) {
            prefs.edit()
                .remove(KEY_PLAYER_CARD_ORDER)
                .remove(KEY_HIDDEN_PLAYER_CARDS)
                .apply()
        }
    }

    fun resetPodcastShelves() {
        podcastShelfOrder.value = emptyList()
        hiddenPodcastShelves.value = emptySet()
        if (this::prefs.isInitialized) {
            prefs.edit()
                .remove(KEY_PODCAST_SHELF_ORDER)
                .remove(KEY_HIDDEN_PODCAST_SHELVES)
                .apply()
        }
    }

    fun setLibrarySort(value: LibrarySort) {
        librarySort.value = value
        prefs.edit().putString(KEY_LIBRARY_SORT, value.name).apply()
    }

    fun setArtistSort(value: ArtistSort) {
        artistSort.value = value
        prefs.edit().putString(KEY_ARTIST_SORT, value.name).apply()
    }

    fun setLibraryViewMode(value: LibraryViewMode) {
        libraryViewMode.value = value
        prefs.edit().putString(KEY_LIBRARY_VIEW_MODE, value.name).apply()
    }

    fun setLibrarySourceFilter(value: LibrarySourceFilter) {
        librarySourceFilter.value = value
        if (this::prefs.isInitialized) {
            prefs.edit().putString(KEY_LIBRARY_SOURCE_FILTER, value.name).apply()
        }
    }

    fun setSpeedDialLayoutMode(value: SpeedDialLayoutMode) {
        speedDialLayoutMode.value = value
        if (this::prefs.isInitialized) {
            prefs.edit().putString(KEY_SPEED_DIAL_LAYOUT_MODE, value.name).apply()
        }
    }

    fun setSpeedDialSource(value: SpeedDialSource) {
        speedDialSource.value = value
        if (this::prefs.isInitialized) {
            prefs.edit().putString(KEY_SPEED_DIAL_SOURCE, value.name).apply()
        }
    }

    fun setSpeedDialTileStyle(value: SpeedDialTileStyle) {
        speedDialTileStyle.value = value
        if (this::prefs.isInitialized) {
            prefs.edit().putString(KEY_SPEED_DIAL_TILE_STYLE, value.name).apply()
        }
    }

    fun setSpeedDialShowLabels(value: Boolean) {
        speedDialShowLabels.value = value
        speedDialLabelOverrides.value = emptySet()
        if (this::prefs.isInitialized) {
            prefs.edit()
                .putBoolean(KEY_SPEED_DIAL_SHOW_LABELS, value)
                .putStringSet(KEY_SPEED_DIAL_LABEL_OVERRIDES, emptySet())
                .apply()
        }
    }

    fun toggleSpeedDialTileLabel(item: ShelfItem) {
        val id = item.speedDialStableId()
        if (id.isBlank()) return
        val current = speedDialLabelOverrides.value
        val updated = if (id in current) current - id else current + id
        speedDialLabelOverrides.value = updated
        if (this::prefs.isInitialized) {
            prefs.edit().putStringSet(KEY_SPEED_DIAL_LABEL_OVERRIDES, updated).apply()
        }
    }

    fun isSpeedDialLabelShown(item: ShelfItem): Boolean =
        speedDialShowLabels.value != (item.speedDialStableId() in speedDialLabelOverrides.value)

    fun setSpeedDialShowPinBadge(value: Boolean) {
        speedDialShowPinBadge.value = value
        if (this::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_SPEED_DIAL_SHOW_PIN_BADGE, value).apply()
        }
    }

    fun setSpeedDialShowMixes(value: Boolean) {
        speedDialShowMixes.value = value
        if (this::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_SPEED_DIAL_SHOW_MIXES, value).apply()
        }
    }

    fun setSpeedDialShowArtists(value: Boolean) {
        speedDialShowArtists.value = value
        if (this::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_SPEED_DIAL_SHOW_ARTISTS, value).apply()
        }
    }

    fun setSpeedDialShowChordWave(value: Boolean) {
        speedDialShowChordWave.value = value
        if (this::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_SPEED_DIAL_SHOW_CHORD_WAVE, value).apply()
        }
    }

    fun reorderPinnedSpeedDial(reordered: List<ShelfItem>) {
        val current = pinnedSpeedDialItems.value
        val dedupedReordered = reordered.distinctBy { it.speedDialStableId() }
        val reorderedIds = dedupedReordered.mapTo(HashSet()) { it.speedDialStableId() }
        val remainder = current.filterNot { it.speedDialStableId() in reorderedIds }
        val updated = (dedupedReordered + remainder).distinctBy { it.speedDialStableId() }
        if (updated == current) return
        pinnedSpeedDialItems.value = updated
        if (this::prefs.isInitialized) {
            savePinnedSpeedDial(updated)
        }
    }

    fun hideFromSpeedDial(item: ShelfItem) {
        val id = item.speedDialStableId()
        if (id.isBlank()) return
        val currentPins = pinnedSpeedDialItems.value
        val updatedPins = currentPins.filterNot { it.speedDialStableId() == id }
        if (updatedPins != currentPins) {
            pinnedSpeedDialItems.value = updatedPins
            if (this::prefs.isInitialized) {
                savePinnedSpeedDial(updatedPins)
            }
        }
        val updatedHidden = hiddenSpeedDialIds.value + id
        hiddenSpeedDialIds.value = updatedHidden
        if (this::prefs.isInitialized) {
            prefs.edit().putStringSet(KEY_HIDDEN_SPEED_DIAL_IDS, updatedHidden).apply()
        }
    }

    fun resetHiddenSpeedDial() {
        hiddenSpeedDialIds.value = emptySet()
        if (this::prefs.isInitialized) {
            prefs.edit().putStringSet(KEY_HIDDEN_SPEED_DIAL_IDS, emptySet()).apply()
        }
    }

    fun refreshPinnedSpeedDialArt(freshItems: List<ShelfItem>) {
        if (freshItems.isEmpty() || pinnedSpeedDialItems.value.isEmpty()) return
        val freshArtById = HashMap<String, String>()
        for (item in freshItems) {
            val url = item.thumbnailUrl?.takeIf { it.isNotBlank() } ?: continue
            val id = item.speedDialStableId()
            if (id.isNotBlank()) freshArtById.putIfAbsent(id, url)
        }
        if (freshArtById.isEmpty()) return
        val current = pinnedSpeedDialItems.value
        var changed = false
        val updated = current.map { pin ->
            val freshUrl = freshArtById[pin.speedDialStableId()]
            if (freshUrl != null && freshUrl != pin.thumbnailUrl) {
                changed = true
                pin.copy(thumbnailUrl = freshUrl)
            } else {
                pin
            }
        }
        if (changed) {
            pinnedSpeedDialItems.value = updated
            if (this::prefs.isInitialized) {
                savePinnedSpeedDial(updated)
            }
        }
    }

    fun setDetailSongSort(browseId: String, value: SongSort) {
        detailSongSorts.value = detailSongSorts.value + (browseId to value)
        prefs.edit().putString(
            KEY_DETAIL_SONG_SORTS,
            detailSongSorts.value.entries.joinToString(",") { (id, sort) -> "$id=${sort.name}" },
        ).apply()
    }

    fun setLocalMusicViewType(value: LibraryViewType) {
        localMusicViewType.value = value
        prefs.edit().putString(KEY_LOCAL_MUSIC_VIEW_TYPE, value.name).apply()
    }

    fun setDownloadedMusicViewType(value: LibraryViewType) {
        downloadedMusicViewType.value = value
        prefs.edit().putString(KEY_DOWNLOADED_MUSIC_VIEW_TYPE, value.name).apply()
    }



    fun setHomeRecentsViewType(value: LibraryViewType) {
        homeRecentsViewType.value = value
        prefs.edit().putString(KEY_HOME_RECENTS_VIEW_TYPE, value.name).apply()
    }

    fun setLocalMusicFolderUri(value: String) {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) {
            setLocalMusicUseAllFolders(true)
        } else {
            addLocalMusicCustomSafUri(trimmed)
            setLocalMusicUseAllFolders(false)
        }
        localMusicFolderUri.value = trimmed
        prefs.edit().putString(KEY_LOCAL_MUSIC_FOLDER_URI, "").apply()
    }

    fun setLocalMusicUseAllFolders(value: Boolean) {
        localMusicUseAllFolders.value = value
        prefs.edit().putBoolean(KEY_LOCAL_MUSIC_USE_ALL_FOLDERS, value).apply()
    }

    fun setLocalMusicSelectedFolders(value: Set<String>) {
        val cleaned = value.filter { it.isNotBlank() }.toSet()
        localMusicSelectedFolders.value = cleaned
        prefs.edit().putStringSet(KEY_LOCAL_MUSIC_SELECTED_FOLDERS, HashSet(cleaned)).apply()
    }

    fun toggleLocalMusicFolder(folderKey: String, selected: Boolean) {
        if (folderKey.isBlank()) return
        val updated = if (selected) {
            localMusicSelectedFolders.value + folderKey
        } else {
            localMusicSelectedFolders.value - folderKey
        }
        setLocalMusicSelectedFolders(updated)
    }

    fun addLocalMusicCustomSafUri(uri: String) {
        val trimmed = uri.trim()
        if (trimmed.isEmpty()) return
        val updatedCustom = localMusicCustomSafUris.value + trimmed
        val updatedSelected = localMusicSelectedFolders.value + trimmed
        localMusicCustomSafUris.value = updatedCustom
        localMusicSelectedFolders.value = updatedSelected
        prefs.edit()
            .putStringSet(KEY_LOCAL_MUSIC_CUSTOM_SAF_URIS, HashSet(updatedCustom))
            .putStringSet(KEY_LOCAL_MUSIC_SELECTED_FOLDERS, HashSet(updatedSelected))
            .apply()
    }

    fun removeLocalMusicCustomSafUri(uri: String) {
        val trimmed = uri.trim()
        if (trimmed.isEmpty()) return
        val updatedCustom = localMusicCustomSafUris.value - trimmed
        val updatedSelected = localMusicSelectedFolders.value - trimmed
        localMusicCustomSafUris.value = updatedCustom
        localMusicSelectedFolders.value = updatedSelected
        prefs.edit()
            .putStringSet(KEY_LOCAL_MUSIC_CUSTOM_SAF_URIS, HashSet(updatedCustom))
            .putStringSet(KEY_LOCAL_MUSIC_SELECTED_FOLDERS, HashSet(updatedSelected))
            .apply()
    }

    fun hasAnyLocalFolderAccess(hasStoragePermission: Boolean): Boolean =
        hasStoragePermission ||
            (!localMusicUseAllFolders.value && localMusicSelectedFolders.value.isNotEmpty()) ||
            localMusicCustomSafUris.value.isNotEmpty()

    internal data class LocalFolderMigrationState(
        val useAllFolders: Boolean,
        val selectedFolders: Set<String>,
        val customSafUris: Set<String>,
    )

    internal fun migrateLegacyLocalFolder(
        legacyUri: String?,
        hasUseAllKey: Boolean,
        savedUseAll: Boolean,
        savedSelected: Set<String>?,
        savedCustomSaf: Set<String>?,
    ): LocalFolderMigrationState {
        val cleanLegacy = legacyUri?.trim().orEmpty()
        val existingSelected = savedSelected?.filter { it.isNotBlank() }?.toSet().orEmpty()
        val existingCustom = savedCustomSaf?.filter { it.isNotBlank() }?.toSet().orEmpty()
        if (!hasUseAllKey && cleanLegacy.isNotEmpty()) {
            return LocalFolderMigrationState(
                useAllFolders = false,
                selectedFolders = existingSelected + cleanLegacy,
                customSafUris = existingCustom + cleanLegacy,
            )
        }
        return LocalFolderMigrationState(
            useAllFolders = if (hasUseAllKey) savedUseAll else true,
            selectedFolders = existingSelected,
            customSafUris = existingCustom,
        )
    }

    fun setWebDavUrl(value: String) {
        val normalized = value.trim().trimEnd('/')
        webdavUrl.value = normalized
        prefs.edit().putString(KEY_WEBDAV_URL, normalized).apply()
        publishWebDavAuth()
    }

    fun setWebDavUsername(value: String) {
        val normalized = value.trim()
        webdavUsername.value = normalized
        prefs.edit().putString(KEY_WEBDAV_USERNAME, normalized).apply()
        publishWebDavAuth()
    }

    /** Writes through to the encrypted store; pass "" to forget. */
    fun setWebDavPassword(value: String) {
        webdavPassword.value = value
        authStore.webdavPassword = value.ifEmpty { null }
        publishWebDavAuth()
    }

    fun clearWebDav() {
        setWebDavUrl("")
        setWebDavUsername("")
        setWebDavPassword("")
    }

    fun setSmbHost(value: String) {
        val normalized = value.trim()
        smbHost.value = normalized
        prefs.edit().putString(KEY_SMB_HOST, normalized).apply()
        publishSmbAuth()
    }

    fun setSmbShare(value: String) {
        val normalized = value.trim().trim('/')
        smbShare.value = normalized
        prefs.edit().putString(KEY_SMB_SHARE, normalized).apply()
        publishSmbAuth()
    }

    fun setSmbBasePath(value: String) {
        val normalized = value.trim().trim('/')
        smbBasePath.value = normalized
        prefs.edit().putString(KEY_SMB_BASE_PATH, normalized).apply()
        publishSmbAuth()
    }

    fun setSmbUsername(value: String) {
        val normalized = value.trim()
        smbUsername.value = normalized
        prefs.edit().putString(KEY_SMB_USERNAME, normalized).apply()
        publishSmbAuth()
    }

    /** Writes through to the encrypted store; pass "" to forget. */
    fun setSmbPassword(value: String) {
        smbPassword.value = value
        authStore.smbPassword = value.ifEmpty { null }
        publishSmbAuth()
    }

    fun clearSmb() {
        setSmbHost("")
        setSmbShare("")
        setSmbBasePath("")
        setSmbUsername("")
        setSmbPassword("")
    }

    private fun publishSmbAuth() {
        if (!this::prefs.isInitialized || !this::authStore.isInitialized) return
        com.music.bitchord.data.smb.SmbAuth.update(
            smbHost.value,
            smbShare.value,
            smbBasePath.value,
            smbUsername.value,
            smbPassword.value,
        )
    }

    private fun publishWebDavAuth() {
        if (!this::prefs.isInitialized || !this::authStore.isInitialized) return
        com.music.bitchord.data.webdav.WebDavAuth.updateForUrl(
            webdavUrl.value,
            com.music.bitchord.data.webdav.WebDavConfig.basicAuthHeader(
                webdavUsername.value,
                webdavPassword.value,
            ),
        )
    }

    private fun readLocalMusicSort(key: String): LocalMusicSort =
        prefs.getString(key, null)
            ?.let { saved -> LocalMusicSort.entries.firstOrNull { it.name == saved } }
            ?: LocalMusicSort.TITLE_ASC

    private fun readLibraryViewType(key: String): LibraryViewType =
        prefs.getString(key, null)
            ?.let { saved -> LibraryViewType.entries.firstOrNull { it.name == saved } }
            ?: LibraryViewType.LIST

    /**
     * Pins or unpins [browseId], returning whether it is pinned afterwards.
     *
     * Pinning past [MAX_PINNED_PLAYLISTS] is refused rather than evicting the
     * oldest pin: a silent swap would mean a playlist someone pinned on purpose
     * disappears from the row without them ever having touched it, the moment
     * they pin a sixth. Unpinning always succeeds.
     */
    fun togglePinnedPlaylist(browseId: String): Boolean {
        val current = pinnedPlaylists.value
        val updated = when {
            browseId in current -> current - browseId
            current.size >= MAX_PINNED_PLAYLISTS -> return false
            else -> current + browseId
        }
        pinnedPlaylists.value = updated
        prefs.edit().putString(KEY_PINNED_PLAYLISTS, updated.joinToString(",")).apply()
        return browseId in updated
    }

    /** Checks whether an item ID is pinned in Speed Dial. */
    fun isSpeedDialPinned(id: String?): Boolean {
        if (id.isNullOrBlank()) return false
        val clean = id.removePrefix("VL")
        return pinnedSpeedDialItems.value.any {
            val itBrowseId = it.browseId
            it.videoId == id || itBrowseId == id ||
            (itBrowseId != null && itBrowseId.removePrefix("VL") == clean)
        }
    }

    /** Checks whether a shelf item is pinned in Speed Dial. */
    fun isSpeedDialPinned(item: ShelfItem): Boolean {
        val current = pinnedSpeedDialItems.value
        val itemVideoId = item.videoId
        val itemBrowseId = item.browseId
        return current.any {
            val itBrowseId = it.browseId
            (itemVideoId != null && it.videoId == itemVideoId) ||
            (itemBrowseId != null && itBrowseId != null && (itBrowseId == itemBrowseId || itBrowseId.removePrefix("VL") == itemBrowseId.removePrefix("VL"))) ||
            (item.title.isNotBlank() && it.title == item.title && it.subtitle == item.subtitle)
        }
    }

    /** Toggles the pinned status of an item in Home Speed Dial. Returns true if newly pinned, false if unpinned. */
    fun togglePinSpeedDial(item: ShelfItem): Boolean {
        val current = pinnedSpeedDialItems.value
        val itemVideoId = item.videoId
        val itemBrowseId = item.browseId
        val matchIndex = current.indexOfFirst {
            val itBrowseId = it.browseId
            (itemVideoId != null && it.videoId == itemVideoId) ||
            (itemBrowseId != null && itBrowseId != null && (itBrowseId == itemBrowseId || itBrowseId.removePrefix("VL") == itemBrowseId.removePrefix("VL"))) ||
            (item.title.isNotBlank() && it.title == item.title && it.subtitle == item.subtitle)
        }
        val updated = if (matchIndex >= 0) {
            current.toMutableList().apply { removeAt(matchIndex) }
        } else {
            current + item
        }
        pinnedSpeedDialItems.value = updated
        if (matchIndex < 0) {
            val id = item.speedDialStableId()
            if (id.isNotBlank() && id in hiddenSpeedDialIds.value) {
                val unhidden = hiddenSpeedDialIds.value - id
                hiddenSpeedDialIds.value = unhidden
                if (this::prefs.isInitialized) {
                    prefs.edit().putStringSet(KEY_HIDDEN_SPEED_DIAL_IDS, unhidden).apply()
                }
            }
        }
        if (this::prefs.isInitialized) {
            savePinnedSpeedDial(updated)
        }
        return matchIndex < 0
    }

    private fun savePinnedSpeedDial(items: List<ShelfItem>) {
        prefs.edit().putString(KEY_PINNED_SPEED_DIAL, encodePinnedSpeedDial(items)).apply()
    }

    internal fun encodePinnedSpeedDial(items: List<ShelfItem>): String =
        buildJsonArray {
            items.forEach { item ->
                add(
                    buildJsonObject {
                        put("title", item.title)
                        put("subtitle", item.subtitle)
                        put("thumbnailUrl", item.thumbnailUrl ?: "")
                        put("videoId", item.videoId ?: "")
                        put("browseId", item.browseId ?: "")
                        put("isVideo", item.isVideo || item.isLive)
                        put("isLive", item.isLive)
                        put("liveViewersText", item.liveViewersText ?: "")
                        put("liveCategory", item.liveCategory?.name ?: "")
                    },
                )
            }
        }.toString()

    private val json = Json { ignoreUnknownKeys = true }

    private fun saveCustomPalettes(items: List<CustomPalette>) {
        if (!this::prefs.isInitialized) return
        val raw = json.encodeToString(items)
        prefs.edit().putString(KEY_CUSTOM_PALETTES, raw).apply()
    }

    private fun readCustomPalettes(): List<CustomPalette> {
        val raw = prefs.getString(KEY_CUSTOM_PALETTES, null) ?: return emptyList()
        return runCatching {
            json.decodeFromString<List<CustomPalette>>(raw)
        }.getOrDefault(emptyList())
    }

    private fun readPinnedSpeedDial(): List<ShelfItem> {
        val raw = prefs.getString(KEY_PINNED_SPEED_DIAL, null) ?: return emptyList()
        return decodePinnedSpeedDial(raw)
    }

    internal fun decodePinnedSpeedDial(raw: String): List<ShelfItem> =
        runCatching {
            json.parseToJsonElement(raw).jsonArray.map { elem ->
                val obj = elem.jsonObject
                val live = obj["isLive"]?.jsonPrimitive?.booleanOrNull ?: false
                val video = (obj["isVideo"]?.jsonPrimitive?.booleanOrNull ?: false) || live
                ShelfItem(
                    title = obj["title"]?.jsonPrimitive?.contentOrNull ?: "",
                    subtitle = obj["subtitle"]?.jsonPrimitive?.contentOrNull ?: "",
                    thumbnailUrl = obj["thumbnailUrl"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
                    videoId = obj["videoId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
                    browseId = obj["browseId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
                    isVideo = video,
                    isLive = live,
                    liveViewersText = obj["liveViewersText"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
                    liveCategory = obj["liveCategory"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let { rawCat ->
                        runCatching { LiveStationCategory.valueOf(rawCat) }.getOrNull()
                    },
                )
            }
        }.getOrDefault(emptyList())

    private fun readDetailSongSorts(): Map<String, SongSort> =
        prefs.getString(KEY_DETAIL_SONG_SORTS, null)
            ?.split(",")
            ?.mapNotNull { entry ->
                val id = entry.substringBefore('=', "")
                val sort = SongSort.entries.firstOrNull { it.name == entry.substringAfter('=', "") }
                if (id.isBlank() || sort == null) null else id to sort
            }
            ?.toMap()
            ?: emptyMap()

    private fun readPinnedPlaylists(): List<String> {
        val stored = prefs.getString(KEY_PINNED_PLAYLISTS, null) ?: return emptyList()
        return stored.split(",").filter { it.isNotBlank() }
    }

    /** Forgets the account: token and cached profile. */
    fun clearDiscordAccount() {
        setDiscordToken("")
        setDiscordAccount("", "", null)
    }

    // ── Backup ──────────────────────────────────────────────────────────────

    /**
     * Every stored preference, for an export.
     *
     * Read off the preference file wholesale rather than assembled from the
     * flows above, so a setting added in a later build is in the backup the day
     * it is added instead of the day somebody remembers to list it here. What is
     * *left out* is therefore the part worth stating explicitly, and it is
     * [SECRETS]: an export is a file the user is about to put in Drive or a
     * chat, and a scrobbler session key or an API secret in it is a credential
     * that has left the device in plain text. Signing back in after a restore is
     * a minute; a leaked session key is not recoverable at all.
     *
     * The Discord token is not here for the same reason and one more: it never
     * reaches this file. It lives in the encrypted store — see [AuthStore] — and
     * so does the YouTube cookie, which means neither can be exported by
     * accident.
     */
    fun exportPrefs(): Map<String, Any?> {
        if (!this::prefs.isInitialized) return emptyMap()
        return prefs.all.filterKeys { it !in SECRETS && it !in DEVICE_LOCAL }
    }

    /**
     * Replaces the preference file with [values] and re-reads it.
     *
     * A replace, not a merge: a partial restore leaves a device holding half of
     * one configuration and half of another, which is the one outcome nobody
     * asked for. Keys in [SECRETS] survive untouched — they were never in the
     * file being restored from, and clearing them would sign the user out of
     * services the backup has nothing to say about.
     */
    fun importPrefs(values: Map<String, Any?>) {
        if (!this::prefs.isInitialized) return
        val kept = prefs.all.filterKeys { it in SECRETS || it in DEVICE_LOCAL }
        prefs.edit().apply {
            clear()
            val incoming = values.filterKeys { it !in SECRETS && it !in DEVICE_LOCAL }
            (kept + incoming).forEach { (key, value) ->
                when (value) {
                    is Boolean -> putBoolean(key, value)
                    is Int -> putInt(key, value)
                    is Long -> putLong(key, value)
                    is Float -> putFloat(key, value)
                    is String -> putString(key, value)
                    is Set<*> -> putStringSet(key, value.filterIsInstance<String>().toSet())
                    else -> Unit
                }
            }
        }.apply()
        reload()
    }

    /**
     * Preferences an export must not carry — credentials, not configuration.
     * See [exportPrefs].
     */
    private val SECRETS = setOf(
        KEY_LASTFM_SESSION_KEY,
        KEY_LASTFM_API_KEY,
        KEY_LASTFM_SECRET,
        KEY_LISTENBRAINZ_TOKEN,
        KEY_SPOTIFY_SPDC_TOKEN,
    )

    /**
     * Preferences that describe *this device* rather than this configuration,
     * and so are neither exported nor overwritten by an import.
     *
     * [Downloads][com.music.bitchord.download.Downloads] keeps its record of
     * what is saved in this same preference file, and that record is a list of
     * files on this phone's storage. Carrying it into a backup would restore a
     * folder full of tracks that are not here; clearing it on import would leave
     * the files on disk with nothing pointing at them, which is worse — the
     * Downloads page would read as empty while the space stayed used.
     */
    private val DEVICE_LOCAL = setOf(
        "downloaded_tracks",
        "downloaded_tracks_metadata",
        "downloaded_collections",
        KEY_LOCAL_MUSIC_FOLDER_URI,
        KEY_LOCAL_MUSIC_USE_ALL_FOLDERS,
        KEY_LOCAL_MUSIC_SELECTED_FOLDERS,
        KEY_LOCAL_MUSIC_CUSTOM_SAF_URIS,
        KEY_LAST_VERSION_CODE,
    )

    const val DEFAULT_CACHE_LIMIT_BYTES = 512L * 1024 * 1024
    const val MAX_CACHE_LIMIT_BYTES = 10L * 1024 * 1024 * 1024

    /** The cache limit with no ceiling: only free storage bounds it. */
    const val UNLIMITED_CACHE_LIMIT_BYTES = Long.MAX_VALUE

    const val MIN_LYRICS_OFFSET_MS = -15_000
    const val MAX_LYRICS_OFFSET_MS = 15_000

    const val DEFAULT_UPGRADE_LENGTH_SLACK_SECONDS = 3
    const val MIN_UPGRADE_LENGTH_SLACK_SECONDS = 0
    const val MAX_UPGRADE_LENGTH_SLACK_SECONDS = 10

    private const val DEFAULT_PERFORMANCE_REFRESH_RATE = 120

    private fun normalizePerformanceRefreshRate(value: Int): Int =
        value.takeIf { it in 50..240 } ?: DEFAULT_PERFORMANCE_REFRESH_RATE

    private const val KEY_QUALITY_LEGACY = "audio_quality"
    private const val KEY_QUALITY_WIFI = "audio_quality_wifi"
    private const val KEY_QUALITY_CELLULAR = "audio_quality_cellular"
    private const val KEY_UPGRADE_LENGTH_SLACK_SECONDS = "upgrade_length_slack_seconds"
    private const val KEY_QUALITY_DOWNLOAD = "audio_quality_download"
    private const val KEY_DOWNLOAD_FORMAT = "download_format"
    private const val KEY_WIFI_ONLY_DOWNLOADS = "wifi_only_downloads"
    private const val KEY_OFFLINE_MODE = "offline_mode"
    private const val KEY_SPOKEN_PLAYBACK_SPEED = "spoken_playback_speed"
    private const val KEY_PODCAST_VIDEO_ENABLED = "podcast_video_enabled"
    private const val KEY_EXPORT_DOWNLOADS = "export_downloads"
    private const val KEY_SAVE_TO_CUSTOM_DOWNLOAD_LOCATION = "save_to_custom_download_location"
    private const val KEY_CUSTOM_DOWNLOAD_LOCATION_URI = "custom_download_location_uri"
    private const val KEY_DOWNLOAD_LYRICS_OFFLINE = "download_lyrics_offline"
    private const val KEY_NEVER_ASK_DOWNLOAD_LYRICS_OFFLINE = "never_ask_download_lyrics_offline"
    private const val KEY_NEW_YEAR_BANNER_HANDLED_YEAR = "new_year_banner_handled_year"
    private const val DEFAULT_QUICK_PICKS_SHELF_TITLE = "Quick picks"
    private const val KEY_LOSSLESS = "lossless_audio"
    private const val KEY_CROSSFADE = "crossfade_seconds"
    private const val KEY_CROSSFADE_CURVE = "crossfade_curve"
    private const val KEY_SMART_FADE = "smart_fade_enabled"
    private const val KEY_AUTOMIX_TEMPO_MATCHING = "automix_tempo_matching"
    private const val KEY_AUTOMIX_PERFORMANCE_MODE = "automix_performance_mode"
    private const val KEY_SKIP_SILENCE = "skip_silence"
    private const val KEY_OUTPUT_PCM_MODE = "output_pcm_mode"
    private const val KEY_PREFER_USB_DAC = "prefer_usb_dac"
    private const val KEY_LOUDNESS_NORMALIZATION = "loudness_normalization"
    private const val KEY_LOUDNESS_OFF_ON_SPEAKER = "loudness_off_on_speaker"
    private const val KEY_EXTRA_LOW_VOLUME = "extra_low_volume"
    private const val KEY_SMOOTH_PAUSE = "smooth_pause"
    private const val KEY_DOLBY_ATMOS = "dolby_atmos"
    private const val KEY_SPATIAL_AUDIO = "spatial_audio"
    private const val KEY_EQ_ENABLED = "equalizer_enabled"
    private const val KEY_EQ_MODE = "equalizer_mode"
    private const val KEY_EQ_TONE_X = "equalizer_tone_x"
    private const val KEY_EQ_TONE_Y = "equalizer_tone_y"
    private const val KEY_EQ_FOCUSED = "equalizer_focused"
    private const val KEY_EQ_BALANCE = "equalizer_balance"
    private const val KEY_EQ_BANDS = "equalizer_bands"
    private const val KEY_SPEED = "playback_speed"
    private const val KEY_PITCH_SHIFT = "playback_pitch_shift"
    private const val KEY_REVERB = "playback_reverb"
    private const val KEY_MUFFLE = "playback_muffle"
    private const val KEY_CIRCLE = "playback_circle"
    private const val KEY_FX_LOCK = "playback_fx_lock"
    private const val KEY_APP_DESIGN_STYLE = "app_design_style"
    private const val KEY_SHOW_SETTINGS_LIVE_PREVIEWS = "show_settings_live_previews"
    private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
    private const val KEY_KEEP_SCREEN_ON_DURATION = "keep_screen_on_duration"
    private const val KEY_HIDE_AI_MUSIC = "hide_ai_music"
    private const val KEY_COLOR_PALETTE = "color_palette"
    private const val KEY_CUSTOM_PALETTES = "custom_palettes"
    private const val KEY_ACTIVE_CUSTOM_PALETTE_ID = "active_custom_palette_id"
    private const val KEY_SYNC_PLAYER_PRESET_WITH_HOME = "sync_player_preset_with_home"
    private const val KEY_ACTIVE_NOW_PLAYING_PALETTE_ID = "active_now_playing_palette_id"
    private const val KEY_THEME = "theme_mode"
    private const val KEY_AUTOPLAY = "autoplay"
    private const val KEY_SHUFFLE_ENABLED = "shuffle_enabled"
    private const val KEY_REPEAT_MODE = "repeat_mode"
    private const val KEY_NERD_STATS = "show_nerd_stats"
    private const val KEY_CACHE_LIMIT = "audio_cache_limit_bytes"
    private const val KEY_REDUCE_ANIMATION = "reduce_animation"
    private const val KEY_HIGH_PERFORMANCE_MODE = "high_performance_mode"
    private const val KEY_PERFORMANCE_PROFILE = "performance_profile"
    private const val KEY_REDUCE_BLUR_OVERRIDE = "reduce_dynamic_blur_override"
    private const val KEY_REDUCE_ANIMATION_OVERRIDE = "reduce_animation_override"
    private const val KEY_LINK_AUTOMIX_CANVAS = "link_automix_and_canvas"
    private const val KEY_PRE_LINK_AUTOMIX_MODE = "pre_link_automix_mode"
    private const val KEY_PRE_LINK_ANIMATED_CANVAS = "pre_link_animated_canvas"
    private const val KEY_PRE_LINK_LIVE_BLUR = "pre_link_live_blur"
    private const val KEY_PERFORMANCE_REFRESH_RATE = "performance_refresh_rate"
    private const val KEY_DISPLAY_DENSITY_SCALE = "display_density_scale"
    const val DEFAULT_DISPLAY_DENSITY_SCALE = 1.0f
    const val MIN_DISPLAY_DENSITY_SCALE = 0.50f
    const val MAX_DISPLAY_DENSITY_SCALE = 1.25f
    private const val KEY_PLAYER_ANIMATION_SPEED = "player_animation_speed"
    private const val KEY_MINIPLAYER_ANIMATION_SPEED = "miniplayer_animation_speed"
    private const val KEY_NAV_TABS = "nav_tabs"
    const val DEFAULT_PLAYER_ANIMATION_SPEED = 0.8f
    const val MIN_PLAYER_ANIMATION_SPEED = 0.5f
    const val MAX_PLAYER_ANIMATION_SPEED = 2.0f
    const val DEFAULT_MINIPLAYER_ANIMATION_SPEED = 0.7f
    const val MIN_MINIPLAYER_ANIMATION_SPEED = 0.5f
    const val MAX_MINIPLAYER_ANIMATION_SPEED = 2.0f
    private const val KEY_STOP_ON_TASK_REMOVED = "stop_on_task_removed"
    private const val KEY_HIDE_VOLUME_BAR = "hide_volume_bar"
    private const val KEY_HIDE_SONG_STATUS = "hide_song_status"
    private const val KEY_HIDE_LYRICS_PREVIEW = "hide_lyrics_preview"
    private const val KEY_SWIPE_TO_PLAY_NEXT = "swipe_to_play_next"
    private const val KEY_DONT_REPEAT_SUGGESTIONS = "dont_repeat_suggestions"
    private const val KEY_PREFER_MUSIC_ONLY = "prefer_music_only"
    private const val KEY_BETTER_YT_ALGO_ENABLED = "better_yt_algo_enabled"
    private const val KEY_DIRECT_SOURCE_STREAM = "direct_source_stream"
    private const val KEY_SPONSORBLOCK_ENABLED = "sponsorblock_enabled"
    private const val KEY_SPONSORBLOCK_SKIP_MODE = "sponsorblock_skip_mode"
    private const val KEY_SPONSORBLOCK_CATEGORIES = "sponsorblock_categories"
    private const val KEY_SPONSORBLOCK_PODCASTS = "sponsorblock_podcasts"
    private const val KEY_SPONSORBLOCK_TOAST = "sponsorblock_toast"
    private const val KEY_LOCK_SCREEN_PLAYER = "lock_screen_player"
    private const val KEY_LOCK_SCREEN_WHEN_PAUSED = "lock_screen_when_paused"
    private const val KEY_LOCK_SCREEN_LARGE_CLOCK = "lock_screen_large_clock"
    private const val KEY_LOCK_SCREEN_ANIMATED_ARTWORK = "lock_screen_animated_artwork"
    private const val KEY_LOCK_SCREEN_TALL_ARTWORK = "lock_screen_tall_artwork"
    private const val KEY_LOCK_SCREEN_QUICK_ACTIONS = "lock_screen_quick_actions"
    private const val KEY_LOCK_SCREEN_KEEP_AWAKE = "lock_screen_keep_awake"
    private const val KEY_LOCK_SCREEN_SEEKBAR_STYLE = "lock_screen_seekbar_style"
    private const val KEY_LOCK_SCREEN_GLASS_STYLE = "lock_screen_glass_style"
    private const val KEY_LOCK_SCREEN_CLOCK_SCALE = "lock_screen_clock_scale"
    private const val KEY_YOUTUBE_PREMIUM_AUDIO = "youtube_premium_audio"
    private const val KEY_SIGNATURE_API_ENABLED = "signature_api_enabled"
    private const val KEY_SIGNATURE_API_URL = "signature_api_url"
    private const val KEY_LYRICS_CARD_LOGO = "lyrics_card_logo"
    private const val KEY_HIDE_HOME_VIDEOS = "hide_home_videos"
    private const val KEY_SQUARE_VIDEO_THUMBNAILS = "square_video_thumbnails"
    private const val KEY_VIDEO_FULL_BLEED = "video_full_bleed"
    private const val KEY_VIDEO_FILL = "video_fill"
    private const val KEY_SMART_VERSION_ALIGNMENT = "smart_version_alignment"
    private const val KEY_REDUCE_BLUR = "reduce_dynamic_blur"
    private const val KEY_LIQUID_GLASS = "liquid_glass"
    private const val KEY_SURFACE_STYLE = "surface_style"
    private const val KEY_SYNC_SURFACE_STYLE_TO_NOW_PLAYING = "sync_surface_style_to_now_playing"
    private const val KEY_NOW_PLAYING_SURFACE_STYLE = "now_playing_surface_style"
    private const val KEY_DOCK_STYLE = "dock_style"
    private const val KEY_PREVIOUS_DOCK_STYLE = "previous_non_liquid_dock_style"
    private const val KEY_ADAPTIVE_DOCK_BLUR_INTENSITY = "adaptive_dock_blur_intensity"
    const val DEFAULT_ADAPTIVE_DOCK_BLUR_INTENSITY = 0.60f
    private const val KEY_LIQUID_GLASS_INTENSITY = "liquid_glass_intensity"
    private const val KEY_OPTICAL_GLASS_V3_BLUR = "optical_glass_v3_blur"
    private const val KEY_OPTICAL_GLASS_V3_DEPTH = "optical_glass_v3_depth"
    const val DEFAULT_OPTICAL_GLASS_V3_DEPTH = 0.55f
    private const val KEY_LYRICS_BLUR = "lyrics_blur"
    private const val KEY_LYRICS_OFFSET_MS = "lyrics_offset_ms"
    private const val KEY_TRANSLATION_LANGUAGE = "translation_language"
    private const val KEY_CONTENT_COUNTRY = "content_country"
    private const val KEY_COVER_ANIMATION = "cover_animation"
    private const val KEY_MINIPLAYER_TIMELINE_STYLE = "miniplayer_timeline_style"
    private const val KEY_PLAYER_WAVE_STYLE = "player_wave_style"
    private const val KEY_PROGRESS_BAR_STYLE = "progress_bar_style"
    private const val KEY_SQUIGGLE_FREQUENCY = "squiggle_frequency"
    private const val KEY_SQUIGGLE_AMPLITUDE = "squiggle_amplitude"
    private const val KEY_SQUIGGLE_STROKE_WIDTH_DP = "squiggle_stroke_width_dp"
    private const val KEY_SQUIGGLE_SPEED = "squiggle_speed"
    private const val KEY_SILK_STRANDS_STROKE_WIDTH_DP = "silk_strands_stroke_width_dp"
    private const val KEY_NEON_WAVE_STROKE_WIDTH_DP = "neon_wave_stroke_width_dp"
    private const val KEY_ONE_UI_WAVE_HEIGHT = "one_ui_wave_height"
    private const val KEY_ONE_UI_WAVE_SPEED = "one_ui_wave_speed"
    private const val KEY_ONE_UI_PROGRESS_VARIANT = "one_ui_progress_variant"
    private const val KEY_PLAYER_ELASTIC_ENABLED = "player_elastic_enabled"
    private const val KEY_PLAYER_ELASTIC_PODCAST_ENABLED = "player_elastic_podcast_enabled"
    private const val KEY_PLAYER_ELASTIC_PLAY_PILL = "player_elastic_play_pill"
    private const val KEY_PLAYER_ELASTIC_SHUFFLE = "player_elastic_shuffle"
    private const val KEY_PLAYER_ELASTIC_PREVIOUS = "player_elastic_previous"
    private const val KEY_PLAYER_ELASTIC_PLAY_PAUSE = "player_elastic_play_pause"
    private const val KEY_PLAYER_ELASTIC_NEXT = "player_elastic_next"
    private const val KEY_PLAYER_ELASTIC_REPEAT = "player_elastic_repeat"
    private const val KEY_PLAYER_ELASTIC_LYRICS = "player_elastic_lyrics"
    private const val KEY_PLAYER_ELASTIC_QUALITY_PILL = "player_elastic_quality_pill"
    private const val KEY_PLAYER_ELASTIC_QUEUE = "player_elastic_queue"
    private const val KEY_ANIMATED_CANVAS = "animated_canvas"
    private const val KEY_SPEED_DIAL_WIDGET_STYLE = "speed_dial_widget_style"
    private const val KEY_CANVAS_OVER_CELLULAR = "canvas_over_cellular"
    private const val KEY_SPOTIFY_CANVAS_AUTO_HIDE = "spotify_canvas_auto_hide"
    private const val KEY_CANVAS_PROVIDER_ORDER = "canvas_provider_order"
    private const val KEY_DISABLED_CANVAS_PROVIDERS = "disabled_canvas_providers"
    private const val KEY_PRIORITIZE_SPOTIFY_CANVAS = "prioritize_spotify_canvas"
    private const val KEY_FULL_BLEED_ARTWORK = "full_bleed_artwork"
    private const val KEY_PRE_VINYL_FULL_BLEED_ARTWORK = "pre_vinyl_full_bleed_artwork"
    private const val KEY_TAP_TOGGLE_FULL_BLEED_ARTWORK = "tap_artwork_toggle_full_bleed"
    private const val KEY_LEGACY_MESH_GRADIENT = "legacy_mesh_gradient"
    private const val KEY_LIVE_BLUR = "live_blur"
    private const val KEY_PLAYER_LAYOUT_MODE = "player_layout_mode"
    private const val KEY_PLAYER_OPTIONS_STYLE = "player_options_style"
    private const val KEY_PLAYER_INTERFACE_STYLE = "player_interface_style"
    private const val KEY_FULLSCREEN_ARTWORK_LYRICS_STYLE = "fullscreen_artwork_lyrics_style"
    private const val KEY_LYRICS_FONT_CHOICE = "lyrics_font_choice"
    private const val KEY_LYRICS_SIZE_SCALE = "lyrics_size_scale"
    private const val KEY_LYRICS_CUSTOM_FONT_SCALE = "lyrics_custom_font_scale"
    private const val KEY_LYRICS_HIGHLIGHT_POSITION = "lyrics_highlight_position"
    private const val KEY_LYRICS_WEIGHT_CHOICE = "lyrics_weight_choice"
    private const val KEY_LYRICS_CENTER_ALIGNED = "lyrics_center_aligned"
    private const val KEY_LYRICS_CUSTOM_FONT_NAME = "lyrics_custom_font_name"
    private const val KEY_LYRICS_CUSTOM_FONT_PATH = "lyrics_custom_font_path"
    private const val KEY_SONG_SWIPE_RIGHT_ACTION = "song_swipe_right_action"
    private const val KEY_SONG_SWIPE_LEFT_ACTION = "song_swipe_left_action"
    private const val KEY_ENABLE_BREATHING_AURA = "enable_breathing_aura"
    private const val KEY_LANDSCAPE_FONT_SCALE = "landscape_font_scale"
    private const val KEY_LAST_PLAYER_SCREEN = "last_player_screen"
    private const val KEY_PLAY_ALONG_TUNING = "play_along_tuning"
    private const val KEY_PLAY_ALONG_FINGER_NUMBERS = "play_along_finger_numbers"
    private const val KEY_PLAY_ALONG_LEFT_HANDED = "play_along_left_handed"
    private const val KEY_PLAY_ALONG_NEURAL_MODEL = "play_along_neural_model_enabled"
    private const val KEY_SYNCED_LYRICS = "synced_lyrics"
    private const val KEY_LYRICS_SOURCES = "lyrics_sources"
    private const val KEY_LYRICS_SOURCES_SEEN = "lyrics_sources_seen"
    private const val KEY_LYRICS_SOURCE_ORDER = "lyrics_source_order"
    private const val KEY_PRIORITIZE_SYLLABLE_SYNC = "prioritize_syllable_sync"
    private const val KEY_SONG_LYRICS_PROVIDERS = "song_lyrics_providers"
    private const val MAX_SONG_LYRICS_PROVIDERS = 500
    private const val KEY_REPLAY_GENRES = "replay_genres"
    private const val KEY_FILTER_NON_MUSIC_AUDIO = "filter_non_music_audio"
    private const val KEY_SHOW_CACHE_FOLDER = "show_cache_folder"
    private const val KEY_LOCAL_MUSIC_SORT = "local_music_sort"
    private const val KEY_DOWNLOADED_MUSIC_SORT = "downloaded_music_sort"
    private const val KEY_LIBRARY_SORT = "library_sort"
    private const val KEY_ARTIST_SORT = "artist_sort"
    private const val KEY_LIBRARY_VIEW_MODE = "library_view_mode"
    private const val KEY_LIBRARY_SOURCE_FILTER = "library_source_filter"
    private const val KEY_SPEED_DIAL_LAYOUT_MODE = "speed_dial_layout_mode"
    private const val KEY_SPEED_DIAL_SOURCE = "speed_dial_source"
    private const val KEY_SPEED_DIAL_TILE_STYLE = "speed_dial_tile_style"
    private const val KEY_SPEED_DIAL_SHOW_LABELS = "speed_dial_show_labels"
    private const val KEY_SPEED_DIAL_LABEL_OVERRIDES = "speed_dial_label_overrides"
    private const val KEY_SPEED_DIAL_SHOW_PIN_BADGE = "speed_dial_show_pin_badge"
    private const val KEY_SPEED_DIAL_SHOW_MIXES = "speed_dial_show_mixes"
    private const val KEY_SPEED_DIAL_SHOW_ARTISTS = "speed_dial_show_artists"
    private const val KEY_SPEED_DIAL_SHOW_CHORD_WAVE = "speed_dial_show_chord_wave"
    private const val KEY_HIDDEN_SPEED_DIAL_IDS = "hidden_speed_dial_ids"
    private const val KEY_HOME_SHELF_ORDER = "home_shelf_title_order"
    private const val KEY_HIDDEN_HOME_SHELVES = "hidden_home_shelf_titles"
    private const val KEY_PODCAST_SHELF_ORDER = "podcast_shelf_title_order"
    private const val KEY_HIDDEN_PODCAST_SHELVES = "hidden_podcast_shelves"
    private const val KEY_PLAYER_CARD_ORDER = "player_card_order"
    private const val KEY_HIDDEN_PLAYER_CARDS = "hidden_player_cards"
    private const val KEY_HOME_MELODY_VISIBLE = "home_melody_visible"
    private const val KEY_HOME_REPLAY_VISIBLE = "home_replay_visible"
    private const val KEY_LIBRARY_REPLAY_VISIBLE = "library_replay_visible"
    private const val KEY_REPLAY_DURATION_FORMAT = "replay_duration_format"
    private const val KEY_DETAIL_SONG_SORTS = "detail_song_sorts"
    private const val KEY_LOCAL_MUSIC_VIEW_TYPE = "local_music_view_type"
    private const val KEY_DOWNLOADED_MUSIC_VIEW_TYPE = "downloaded_music_view_type"
    private const val KEY_HOME_RECENTS_VIEW_TYPE = "home_recents_view_type"
    private const val KEY_LOCAL_MUSIC_FOLDER_URI = "local_music_folder_uri"
    private const val KEY_LOCAL_MUSIC_USE_ALL_FOLDERS = "local_music_use_all_folders"
    private const val KEY_LOCAL_MUSIC_SELECTED_FOLDERS = "local_music_selected_folders"
    private const val KEY_LOCAL_MUSIC_CUSTOM_SAF_URIS = "local_music_custom_saf_uris"
    private const val KEY_WEBDAV_URL = "webdav_url"
    private const val KEY_WEBDAV_USERNAME = "webdav_username"
    private const val KEY_SMB_HOST = "smb_host"
    private const val KEY_SMB_SHARE = "smb_share"
    private const val KEY_SMB_BASE_PATH = "smb_base_path"
    private const val KEY_SMB_USERNAME = "smb_username"
    private const val KEY_PINNED_PLAYLISTS = "pinned_playlists"
    private const val KEY_PINNED_SPEED_DIAL = "pinned_speed_dial"
    private const val KEY_CHORDPLAY_PLAYLIST_IDS = "chordplay_playlist_ids"

    private const val KEY_LASTFM_ENABLED = "lastfm_enabled"
    private const val KEY_LASTFM_USERNAME = "lastfm_username"
    private const val KEY_LASTFM_SESSION_KEY = "lastfm_session_key"
    private const val KEY_LASTFM_API_KEY = "lastfm_api_key"
    private const val KEY_LASTFM_SECRET = "lastfm_secret"
    private const val KEY_LASTFM_ENDPOINT = "lastfm_endpoint"
    private const val KEY_LASTFM_SCROBBLE_ENABLED = "lastfm_scrobble_enabled"
    private const val KEY_LASTFM_NOW_PLAYING = "lastfm_now_playing"
    private const val KEY_LASTFM_PRIMARY_ARTIST_ONLY = "lastfm_primary_artist_only"
    private const val KEY_SCROBBLE_MIN_DURATION = "scrobble_min_duration"
    private const val KEY_SCROBBLE_DELAY_PERCENT = "scrobble_delay_percent"
    private const val KEY_SCROBBLE_DELAY_SECONDS = "scrobble_delay_seconds"
    private const val KEY_LISTENBRAINZ_ENABLED = "listenbrainz_enabled"
    private const val KEY_LISTENBRAINZ_TOKEN = "listenbrainz_token"
    private const val KEY_LISTENBRAINZ_PRIMARY_ARTIST_ONLY = "listenbrainz_primary_artist_only"
    private const val KEY_SPOTIFY_SPDC_TOKEN = "spotify_spdc_token"

    private const val KEY_DISCORD_USERNAME = "discord_username"
    private const val KEY_DISCORD_NAME = "discord_name"
    private const val KEY_DISCORD_AVATAR = "discord_avatar"
    private const val KEY_DISCORD_RPC_ENABLED = "discord_rpc_enabled"
    private const val KEY_DISCORD_USE_DETAILS = "discord_use_details"
    private const val KEY_DISCORD_SHOW_AUDIO_QUALITY = "discord_show_audio_quality"
    private const val KEY_DISCORD_ADVANCED_MODE = "discord_advanced_mode"
    private const val KEY_DISCORD_STATUS = "discord_status"
    private const val KEY_DISCORD_ACTIVITY_TYPE = "discord_activity_type"
    private const val KEY_DISCORD_ACTIVITY_NAME = "discord_activity_name"
    private const val KEY_DISCORD_BUTTON_1_TEXT = "discord_button_1_text"
    private const val KEY_DISCORD_BUTTON_1_VISIBLE = "discord_button_1_visible"
    private const val KEY_DISCORD_BUTTON_2_TEXT = "discord_button_2_text"
    private const val KEY_DISCORD_BUTTON_2_VISIBLE = "discord_button_2_visible"
    private const val KEY_DISCORD_INFO_DISMISSED = "discord_info_dismissed"
    private const val KEY_LAST_VERSION_CODE = "last_version_code"
    private const val KEY_DIWALI_POPUP_SHOWN_2026 = "diwali_popup_shown_2026"
    private const val KEY_COMMUNITY_POPUP_DISMISSED_TIME = "community_popup_dismissed_time_ms"
    private const val KEY_FESTIVAL_ACTIVE = "festival_active"
    private const val KEY_FESTIVAL_ID = "festival_id"
    private const val KEY_FESTIVAL_THEME_TYPE = "festival_theme_type"
    private const val KEY_FESTIVAL_LOGO_DECORATION_URL = "festival_logo_decoration_url"
    private const val KEY_FESTIVAL_QUOTE = "festival_quote"
    private const val KEY_CRASH_DIAGNOSTICS_ENABLED = "crash_diagnostics_enabled"
}



