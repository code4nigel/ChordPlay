package com.music.bitchord.data.settings

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Audio Effects kept for one song: what its lock (closed) saved, played every
 * time that song plays. Keyed by the song's id, one entry per key in a file of
 * its own.
 *
 * An entry goes when the listener opens the lock on that song and saves; it
 * never expires on its own.
 */
object SongAudioFx {
    const val PREFS = "song_audio_fx"

    private var prefs: SharedPreferences? = null

    // Held: the prefs keep only a weak reference to their listeners.
    private var listener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    private val _entries = MutableStateFlow<Map<String, AudioFx>>(emptyMap())
    val entries: StateFlow<Map<String, AudioFx>> = _entries.asStateFlow()

    /** Keep entries in memory only when true (e.g. debug testing). */
    @Volatile var unsaved: Boolean = false

    /** The song playing now, as the player service last saw it start: whose lock the window shows. */
    @Volatile var playingId: String? = null

    fun install(context: Context) {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        reload(p)
        listener = SharedPreferences.OnSharedPreferenceChangeListener { shared, _ -> if (!unsaved) reload(shared) }
            .also(p::registerOnSharedPreferenceChangeListener)
    }

    private fun reload(p: SharedPreferences) {
        _entries.value = p.all.mapNotNull { (key, value) -> (value as? String)?.let(::decode)?.let { key to it } }.toMap()
    }

    /** The effects [songId] always plays with, or null. */
    fun of(songId: String?): AudioFx? = songId?.let { _entries.value[it] }

    fun put(songId: String, fx: AudioFx) {
        _entries.value = _entries.value + (songId to fx)
        if (!unsaved) prefs?.edit()?.putString(songId, encode(fx))?.apply()
    }

    fun remove(songId: String) {
        if (songId !in _entries.value) return
        _entries.value = _entries.value - songId
        if (!unsaved) prefs?.edit()?.remove(songId)?.apply()
    }

    /** For tests: a store of its own, in memory. */
    internal fun loadForTest(entries: Map<String, AudioFx>) {
        prefs = null
        _entries.value = entries
    }

    /** One entry as written: `speed;pitch;reverb;muffle;circle`. */
    fun encode(fx: AudioFx): String = "${fx.speed};${fx.pitchShift};${fx.reverb};${fx.muffle};${fx.circle}"

    fun decode(text: String): AudioFx? {
        val p = text.split(';')
        if (p.size != 5) return null
        return AudioFx(
            speed = p[0].toFloatOrNull()?.coerceIn(AudioFx.MIN_SPEED, AudioFx.MAX_SPEED) ?: return null,
            pitchShift = p[1].toBooleanStrictOrNull() ?: return null,
            reverb = p[2].toIntOrNull()?.coerceIn(0, 100) ?: return null,
            muffle = p[3].toIntOrNull()?.coerceIn(0, 100) ?: return null,
            circle = p[4].toIntOrNull()?.coerceIn(0, 100) ?: return null,
        )
    }
}
