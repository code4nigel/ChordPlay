package com.music.bitchord.data.settings

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * What Audio Effects sets: the speed (0.2x to 2.0x), whether the pitch moves
 * with it, reverb, Muffle (a low-pass) and 8D (the song circling), each of the
 * last three 0 to 100 in its own steps. [NORMAL] is all of them off.
 */
data class AudioFx(
    val speed: Float = 1f,
    val pitchShift: Boolean = false,
    val reverb: Int = 0,
    val muffle: Int = 0,
    val circle: Int = 0,
) {
    val isNormal: Boolean
        get() = abs(speed - 1f) < 0.001f && !pitchShift && reverb == 0 && muffle == 0 && circle == 0

    companion object {
        val NORMAL = AudioFx()

        const val MIN_SPEED = 0.2f
        const val MAX_SPEED = 2.0f
        const val SPEED_STEP = 0.2f
        const val REVERB_STEP = 10
        const val MUFFLE_STEP = 10
        const val CIRCLE_STEP = 20

        /** [speed] on its 0.2x step, within the range. */
        fun snapSpeed(speed: Float): Float =
            (((speed / SPEED_STEP).roundToInt() * SPEED_STEP).coerceIn(MIN_SPEED, MAX_SPEED) * 100f).roundToInt() / 100f

        /** [value] on its [step], 0 to 100. */
        fun snapStep(value: Float, step: Int): Int = ((value / step).roundToInt() * step).coerceIn(0, 100)

        /**
         * Whether the next song puts everything back to normal: with the chain
         * broken, effects on, and a song other than the one before (not the
         * same one again on repeat, nor the first after the app starts).
         */
        fun resetsOnSongChange(chain: Boolean, fx: AudioFx, fromId: String?, toId: String?, repeat: Boolean): Boolean =
            !chain && !fx.isNormal && !repeat && fromId != null && toId != null && fromId != toId

        /**
         * What a song starting ([toId], after [fromId]) plays with, or null to
         * keep what is heard ([heard]):
         * 1. its own effects ([own], its lock closed), always, also as the
         *    first song after the app starts;
         * 2. else, the chain connected: the carried effects ([carried]), never
         *    a locked song's own;
         * 3. else normal.
         * The same song again (repeat), a seek, or the first song after the
         * app starts without its own effects keep what plays.
         */
        fun onSongStart(
            own: AudioFx?,
            chain: Boolean,
            heard: AudioFx,
            carried: AudioFx,
            fromId: String?,
            toId: String?,
            repeat: Boolean,
        ): AudioFx? {
            if (toId == null || repeat || fromId == toId) return null
            val target = when {
                own != null -> own
                fromId == null -> return null
                chain -> carried
                else -> NORMAL
            }
            return target.takeIf { it != heard }
        }

        /**
         * What Save does with the window's two switches:
         * - [SaveRule.forSong]: the lock closed keeps the effects as the
         *   song's own (open, its own are forgotten);
         * - [SaveRule.keep]: the effects kept as the app's (written, and so
         *   heard after a restart), unless only the song keeps them (lock
         *   closed, chain broken: heard now, the app's own untouched);
         * - [SaveRule.carry]: the chain connected carries them to the next
         *   songs.
         */
        data class SaveRule(val forSong: Boolean, val keep: Boolean, val carry: Boolean)

        fun saveRule(chain: Boolean, lock: Boolean): SaveRule =
            SaveRule(forSong = lock, keep = chain || !lock, carry = chain)

        /** Speed as written: "1x", "1.4x". */
        fun speedText(speed: Float): String {
            val r = (speed * 100f).roundToInt() / 100f
            return if (abs(r - r.roundToInt()) < 0.001f) "${r.roundToInt()}x" else "${(r * 10f).roundToInt() / 10f}x"
        }
    }
}
