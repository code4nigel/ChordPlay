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

/**
 * Stream bitrate ceiling on the YouTube fallback path — MEDIUM, HIGH and
 * LOSSLESS all mean "whatever the best available Opus format is" there; what
 * actually tells them apart is which other sources are allowed to answer
 * *before* YouTube gets asked. That part is [permits], and the rungs read:
 *
 * - [LOSSLESS] — the user's own addons and JioSaavn both asked.
 * - [HIGH] — the addons skipped, JioSaavn asked.
 * - [MEDIUM] and [LOW] — both skipped; YouTube's own Opus ladder is all there
 *   is, capped at [maxKbps].
 *
 * [hourly] is what the ceiling costs in data over an hour of listening, which
 * is the only part of this a user actually cares about on a metered plan.
 */
enum class AudioQuality(
    val maxKbps: Int,
    val label: String,
    val detail: String,
    val hourly: String,
) {
    LOW(64, "Low", "~64 kbps · smallest download", "29 MB/hr"),
    MEDIUM(Int.MAX_VALUE, "Medium", "Best available · ~171 kbps Opus", "77 MB/hr"),
    HIGH(Int.MAX_VALUE, "High", "JioSaavn up to 320kbps, YouTube fallback", "144 MB/hr"),
    LOSSLESS(Int.MAX_VALUE, "Lossless", "Your addons + JioSaavn, bit-exact where available", "300+ MB/hr"),
    ;
}

/** The surface that was last open inside the expanded player. */
enum class LastPlayerScreen {
    MAIN,
    LYRICS,
    PLAY_ALONG,
    QUEUE,
}

/** Global design style aesthetic: ChordPlay Modern is the unified design system. */
enum class AppDesignStyle(val label: String, val detail: String) {
    CHORDPLAY("ChordPlay Modern", "Atmospheric glowing glass, vibrant palettes, tactile controls, and dynamic discovery"),
}

/** Player screen visual layout and audio stage presentation. */
enum class PlayerLayoutMode(val label: String, val detail: String) {
    MODERN_AMBIENT("Modern Ambient", "Floating cover with breathing aura, frosted capsule deck, and quick actions"),
    VINYL_RECORD("Vinyl Turntable", "Spinning vinyl record sliding out from sleeve with moving tonearm"),
}

/** Presentation style for player quick options on Now Playing. */
enum class PlayerOptionsStyle(val label: String, val detail: String) {
    COMPACT("Compact", "Minimal 3-dot action capsule beside the track title"),
    SCROLLING_PILLS("Scrolling Pill Strip", "Horizontal glass action pills beneath the track title"),
}

/** Player interface style: WavePlay is the unified player interface. */
enum class PlayerInterfaceStyle(val label: String, val detail: String) {
    WAVEPLAY("WavePlay", "Synesthesia ribbons, dynamic waveform seekbar, and 5-button glowing orb deck"),
}

/** Visual presentation style for one-line lyrics in fullscreen Canvas / artwork mode. */
enum class FullscreenArtworkLyricsStyle(val label: String) {
    FLOATING_CAPSULE("Floating Capsule (Above Title)"),
    PLAYER_STRIP("Player Strip (Below Title)"),
    OFF("Hidden"),
}

/** Configurable swipe action on track rows in playlist, library, and search. */
enum class SongSwipeAction(val label: String) {
    PLAY_NEXT("Play Next"),
    ADD_TO_QUEUE("Add to Queue"),
    TOGGLE_LIKE("Like / Favorite"),
    DOWNLOAD("Download"),
    REMOVE_FROM_PLAYLIST("Remove from Playlist"),
    OPEN_MENU("Open Menu"),
    NONE("None");
}

/** Video stream resolution tiers. */
enum class VideoQuality(val label: String, val badge: String, val maxHeight: Int) {
    AUTO("Auto", "AUTO", Int.MAX_VALUE),
    Q_360P("360p SD", "SD", 360),
    Q_480P("480p SD", "SD", 480),
    Q_720P("720p HD", "HD", 720),
    Q_1080P("1080p FHD", "FHD", 1080);

    val isAuto: Boolean get() = this == AUTO
}

/** Global typography font choice. */
enum class AppFontChoice(val label: String, val detail: String) {
    APPLE_SF_PRO("SF Pro Display", "Signature Apple Music clean grotesque typography"),
    POPPINS("Poppins", "Modern geometric sans with generous curves"),
    PARKINSANS("Parkinsans", "Playful grotesque with distinctive curves and character"),
    SYSTEM_DEFAULT("System Default", "Standard Android system sans-serif"),
}

/** Typography font scaling for landscape and In-Car / Android Auto mode. */
enum class LandscapeFontScale(val label: String, val detail: String, val scaleFactor: Float) {
    STANDARD("Standard", "Compact typography for handheld devices", 1.0f),
    LARGE("Large (Recommended)", "Bigger title, artist, and lyrics strip", 1.25f),
    CAR_MODE("In-Car / Extra Large", "Maximum legibility optimized for car head units & driving distance", 1.5f),
}

/** Variant of the Samsung One UI aurora progress bar. */
enum class OneUiProgressVariant(val storageKey: String, val label: String) {
    ONE_UI("one_ui", "One UI"),
    THIN("thin", "Thin"),
    ;

    companion object {
        fun fromStorage(raw: String?): OneUiProgressVariant =
            entries.firstOrNull { it.storageKey == raw } ?: ONE_UI
    }
}

/** Unified visual style of the player progress bar configured from Customize Player UI & Player Style. */
enum class ProgressBarStyle(val storageKey: String, val label: String) {
    OG_WAVE("og_wave", "OG Wave"),
    AURORA_SILK("aurora_silk", "Aurora Silk"),
    NEON_WAVE("neon_wave", "Neon Wave"),
    SILK_STRANDS("silk_strands", "Silk Strands"),
    AUDIO_GRAPH("audio_graph", "Audio Graph"),
    GLOW("glow", "Glow"),
    PLAIN("plain", "Plain"),
    SQUIGGLE("squiggle", "Squiggle"),
    ONE_UI("one_ui", "One UI"),
    ;

    fun toPlayerWaveStyle(): PlayerWaveStyle? = when (this) {
        OG_WAVE -> PlayerWaveStyle.OG_WAVE
        AURORA_SILK -> PlayerWaveStyle.AURORA_SILK
        AUDIO_GRAPH -> PlayerWaveStyle.AUDIO_GRAPH
        NEON_WAVE, SILK_STRANDS, GLOW, PLAIN, SQUIGGLE, ONE_UI -> null
    }

    companion object {
        fun fromPlayerWaveStyle(wave: PlayerWaveStyle): ProgressBarStyle = when (wave) {
            PlayerWaveStyle.OG_WAVE -> OG_WAVE
            PlayerWaveStyle.AURORA_SILK -> AURORA_SILK
            PlayerWaveStyle.AUDIO_GRAPH -> AUDIO_GRAPH
        }

        fun fromStorage(raw: String?): ProgressBarStyle = when (raw) {
            "wave" -> AURORA_SILK
            else -> entries.firstOrNull { it.storageKey == raw } ?: AURORA_SILK
        }
    }
}

