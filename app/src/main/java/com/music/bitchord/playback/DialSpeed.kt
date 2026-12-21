package com.music.bitchord.playback

import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import com.music.bitchord.data.settings.AppSettings

/**
 * Sets [speed] as the player's rate, with pitch kept at 1.0 normally or shifted
 * with the listener's speed when pitch shift is enabled (like a vinyl record).
 */
fun Player.setDialSpeed(speed: Float) {
    playbackParameters = PlaybackParameters(
        speed,
        dialPitch(AppSettings.playbackPitchShift.value, AppSettings.playbackSpeed.value),
    )
}

/** The pitch for the listener's [speed], shifted with it or kept. Pure, for the tests. */
fun dialPitch(pitchShift: Boolean, speed: Float): Float =
    if (pitchShift) speed.coerceIn(0.1f, 8f) else 1f
