/*
 * Ported from TeamBitChord/BitChord v1.12 & Sayan201/YouPlay, adapted for ChordPlay.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.music.bitchord.lockscreen

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.util.Log
import com.music.bitchord.data.settings.AppSettings

/**
 * Coordinates showing [LockScreenActivity] over the keyguard when the screen
 * turns off (or on while still locked) during playback.
 */
internal object LockScreenController {

    /** The lock screen player activity is currently visible. */
    @Volatile
    var isVisible: Boolean = false

    /**
     * Dismissed back to the system lock screen for the remainder of this lock
     * session so waking the screen again does not re-open it.
     */
    @Volatile
    var dismissedWhileLocked: Boolean = false

    /** Whether lyrics were expanded when the lock screen player last closed. */
    @Volatile
    var lyricsOpen: Boolean = false

    internal fun shouldShowOnScreenOff(
        enabled: Boolean,
        permitted: Boolean,
        playing: Boolean,
    ): Boolean = enabled && permitted && playing

    internal fun shouldShowOnScreenOn(
        enabled: Boolean,
        permitted: Boolean,
        playing: Boolean,
        dismissed: Boolean,
        visible: Boolean,
        keyguardLocked: Boolean,
    ): Boolean = enabled && permitted && playing && !dismissed && !visible && keyguardLocked

    private fun wanted(context: Context): Boolean =
        AppSettings.lockScreenPlayer.value && LockScreenAccess.granted(context)

    fun onScreenOff(context: Context, playing: Boolean) {
        dismissedWhileLocked = false
        if (!playing || !wanted(context)) return
        launch(context)
    }

    fun onScreenOn(context: Context, playing: Boolean) {
        if (!playing || dismissedWhileLocked || isVisible || !wanted(context)) return
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (keyguard?.isKeyguardLocked != true) return
        launch(context)
    }

    fun onUserPresent() {
        dismissedWhileLocked = false
    }

    private fun launch(context: Context) {
        runCatching {
            context.startActivity(
                Intent(context, LockScreenActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP,
                ),
            )
        }.onFailure { Log.d(TAG, "Lock screen player start refused", it) }
    }

    private const val TAG = "ChordPlayLockScreen"
}
