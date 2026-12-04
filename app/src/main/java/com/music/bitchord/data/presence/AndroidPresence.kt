package com.music.bitchord.data.presence

import android.app.Application
import android.content.Context
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import java.util.UUID

/**
 * Counts this phone toward the live open-app figure while BitChord is on
 * screen. Playing in the background with the app closed does not count.
 * ProcessLifecycleOwner already waits out an activity restart before it
 * reports a stop, so rotating the phone does not read as closing the app.
 */
object AndroidPresence {
    private const val PREFS = "presence"
    private const val KEY_INSTALL_ID = "install_id"

    @Volatile
    var isForeground: Boolean = false
        private set

    /** Call once from [Application.onCreate], on the main thread. */
    fun install(app: Application) {
        // Ephemeral per-process UUID and telemetry disabled until an explicit
        // consent toggle is introduced; clear any legacy persisted install_id.
        runCatching {
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_INSTALL_ID).apply()
        }
        val presence = Presence(PresencePlatform.Android, UUID.randomUUID().toString(), enabled = false)
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                isForeground = true
                presence.setOpen(true)
            }

            override fun onStop(owner: LifecycleOwner) {
                isForeground = false
                presence.setOpen(false)
            }
        })
    }
}
