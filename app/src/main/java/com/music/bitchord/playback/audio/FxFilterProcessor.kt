package com.music.bitchord.playback.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Audio Effects' low-pass ("Muffle") and 8D (the song circling the head), in
 * ChordPlay's float chain next to the reverb ([ReverbProcessor]).
 *
 * The low-pass is one 12 dB/octave filter per channel whose cutoff eases toward
 * the target, so changes sweep rather than click; fully open it bypasses cleanly.
 * 8D pans the stereo mix slowly from side to side at equal power, easing depth
 * in and out. [lowPassTarget] and [panTarget] are shared by both players' chains.
 */
class FxFilterProcessor : FloatAudioProcessor {
    private var sampleRate = 0
    private var channels = 0
    private var cutoff = OPEN_HZ
    private var z1 = FloatArray(0)
    private var z2 = FloatArray(0)
    private var b0 = 1f
    private var b1 = 0f
    private var b2 = 0f
    private var a1 = 0f
    private var a2 = 0f
    private var depth = 0f
    private var phase = 0.0

    override fun configure(sampleRate: Int, channelCount: Int) {
        this.sampleRate = sampleRate
        channels = channelCount
        z1 = FloatArray(channelCount)
        z2 = FloatArray(channelCount)
        design(cutoff)
    }

    /** True when [process] would leave every block as it is. */
    val isIdle: Boolean
        get() = cutoff == OPEN_HZ && cutoffFor(lowPassTarget) >= OPEN_HZ && panTarget <= 0f && depth == 0f

    override fun process(block: AudioBlock) {
        if (sampleRate <= 0 || block.channelCount != channels || block.frameCount == 0) return
        lowPass(block)
        pan(block)
    }

    private fun lowPass(block: AudioBlock) {
        val goal = cutoffFor(lowPassTarget)
        if (goal >= OPEN_HZ && cutoff >= OPEN_HZ * 0.98f) {
            if (cutoff != OPEN_HZ) {
                cutoff = OPEN_HZ
                z1.fill(0f)
                z2.fill(0f)
            }
            return
        }
        val samples = block.samples
        val ch = channels
        var frame = 0
        while (frame < block.frameCount) {
            // The cutoff glides a little every few milliseconds, on a log scale.
            if (cutoff != goal) {
                val next = (cutoff * (goal / cutoff).pow(GLIDE)).let { if (kotlin.math.abs(it - goal) < 1f) goal else it }
                cutoff = next
                design(cutoff)
            }
            val end = minOf(block.frameCount, frame + GLIDE_FRAMES)
            for (f in frame until end) {
                val base = f * ch
                for (c in 0 until ch) {
                    val x = samples[base + c]
                    val y = b0 * x + z1[c]
                    z1[c] = b1 * x - a1 * y + z2[c]
                    z2[c] = b2 * x - a2 * y
                    samples[base + c] = y
                }
            }
            frame = end
        }
    }

    private fun pan(block: AudioBlock) {
        val goal = if (panTarget > 0f) 1f else 0f
        if (goal == 0f && depth <= 0.0005f) {
            depth = 0f
            return
        }
        if (channels != 2) return
        val rate = panRateHz(panTarget.coerceAtLeast(0.2f))
        val step = 2.0 * PI * rate / sampleRate
        val samples = block.samples
        for (f in 0 until block.frameCount) {
            depth += (goal - depth) * PAN_EASE
            val p = (sin(phase) * depth).toFloat()
            phase += step
            if (phase > 2.0 * PI) phase -= 2.0 * PI
            // Equal power, unity in the middle.
            val angle = (p + 1f) * (PI / 4).toFloat()
            val gl = (cos(angle) * SQRT2).toFloat()
            val gr = (sin(angle) * SQRT2).toFloat()
            val i = f * 2
            samples[i] *= gl
            samples[i + 1] *= gr
        }
    }

    /** RBJ's low-pass at [hz], Butterworth Q. */
    private fun design(hz: Float) {
        if (sampleRate <= 0) return
        val w0 = 2.0 * PI * hz.coerceAtMost(sampleRate * 0.45f) / sampleRate
        val alpha = sin(w0) / (2.0 * Q)
        val cosw = cos(w0)
        val a0 = 1.0 + alpha
        b0 = ((1.0 - cosw) / 2.0 / a0).toFloat()
        b1 = ((1.0 - cosw) / a0).toFloat()
        b2 = b0
        a1 = (-2.0 * cosw / a0).toFloat()
        a2 = ((1.0 - alpha) / a0).toFloat()
    }

    override fun flush() {
        z1.fill(0f)
        z2.fill(0f)
    }

    override fun reset() {
        sampleRate = 0
        channels = 0
        cutoff = OPEN_HZ
        depth = 0f
        phase = 0.0
    }

    companion object {
        /** Muffle asked for, 0 (off) to 1 (the most), for every chain. */
        @Volatile
        var lowPassTarget: Float = 0f

        /** 8D asked for, 0 (off) to 1 (the fastest circling), for every chain. */
        @Volatile
        var panTarget: Float = 0f

        /** The cutoff for a Muffle of [amount]: open at none, then from 20 kHz down to 400 Hz on a log scale. Pure. */
        fun cutoffFor(amount: Float): Float =
            if (amount <= 0f) OPEN_HZ else (MAX_HZ * (MIN_HZ / MAX_HZ).pow(amount.coerceIn(0f, 1f)))

        /** How fast 8D circles at [amount]: a slow 12 s round at the least, 4 s at the most. Pure. */
        fun panRateHz(amount: Float): Float = 0.04f + 0.21f * amount.coerceIn(0f, 1f)

        const val OPEN_HZ = 22_000f
        private const val MAX_HZ = 20_000f
        private const val MIN_HZ = 400f
        private const val Q = 0.7071
        private const val GLIDE = 0.12f
        private const val GLIDE_FRAMES = 64
        private const val PAN_EASE = 0.0004f
        private val SQRT2 = sqrt(2.0)
    }
}
