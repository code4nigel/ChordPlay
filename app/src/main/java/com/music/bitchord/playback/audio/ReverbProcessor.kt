package com.music.bitchord.playback.audio

/**
 * Audio Effects' reverb: a Freeverb-style room of eight damped comb filters
 * and four all-passes per channel, the right channel tuned slightly longer
 * for stereo width, mixed under the dry signal.
 *
 * Runs in ChordPlay's float chain ([DspChain]) alongside the equaliser, so it
 * follows both players through a crossfade. [target] is shared by every chain
 * and each chain eases its own mix toward it so changes never click.
 */
class ReverbProcessor : FloatAudioProcessor {
    private var sampleRate = 0
    private var channels = 0
    private var combs: Array<Array<Comb>> = emptyArray()
    private var allPasses: Array<Array<AllPass>> = emptyArray()

    /** The mix now, easing toward [target] a sample at a time. */
    private var amount = 0f

    override fun configure(sampleRate: Int, channelCount: Int) {
        if (sampleRate == this.sampleRate && channelCount == channels && combs.isNotEmpty()) return
        this.sampleRate = sampleRate
        channels = channelCount
        if (sampleRate <= 0 || channelCount <= 0) {
            combs = emptyArray()
            allPasses = emptyArray()
            return
        }
        val scale = sampleRate / 44_100f
        combs = Array(channelCount) { ch ->
            val spread = if (ch % 2 == 1) STEREO_SPREAD else 0
            Array(COMB_TUNING.size) { Comb(((COMB_TUNING[it] + spread) * scale).toInt().coerceAtLeast(1)) }
        }
        allPasses = Array(channelCount) { ch ->
            val spread = if (ch % 2 == 1) STEREO_SPREAD else 0
            Array(ALLPASS_TUNING.size) { AllPass(((ALLPASS_TUNING[it] + spread) * scale).toInt().coerceAtLeast(1)) }
        }
    }

    /** True when [process] would leave every block as it is. */
    val isIdle: Boolean get() = target <= 0f && amount == 0f

    override fun process(block: AudioBlock) {
        val goal = target
        if (goal <= 0f && amount < SILENT) {
            if (amount != 0f) {
                amount = 0f
                flush()
            }
            return
        }
        if (combs.isEmpty() || block.channelCount != channels) return
        val samples = block.samples
        val frames = block.frameCount
        val ch = channels
        var mix = amount
        for (frame in 0 until frames) {
            mix += (goal - mix) * EASE
            val wet = wetFor(mix)
            val dry = dryFor(mix)
            val feedback = feedbackFor(mix)
            // The room is fed one input, the channels' sum, as Freeverb's is.
            var sum = 0f
            val base = frame * ch
            for (c in 0 until ch) sum += samples[base + c]
            val input = sum / ch * INPUT_GAIN
            for (c in 0 until ch) {
                var out = 0f
                val bank = combs[c]
                for (i in bank.indices) out += bank[i].process(input, feedback)
                val passes = allPasses[c]
                for (i in passes.indices) out = passes[i].process(out)
                val at = base + c
                samples[at] = samples[at] * dry + out * wet
            }
        }
        amount = mix
    }

    override fun flush() {
        combs.forEach { bank -> bank.forEach { it.clear() } }
        allPasses.forEach { bank -> bank.forEach { it.clear() } }
    }

    override fun reset() {
        combs = emptyArray()
        allPasses = emptyArray()
        sampleRate = 0
        channels = 0
        amount = 0f
    }

    private class Comb(size: Int) {
        private val buffer = FloatArray(size)
        private var index = 0
        private var store = 0f

        fun process(input: Float, feedback: Float): Float {
            val output = buffer[index]
            store = output * (1f - DAMP) + store * DAMP
            buffer[index] = input + store * feedback
            if (++index >= buffer.size) index = 0
            return output
        }

        fun clear() {
            buffer.fill(0f)
            store = 0f
            index = 0
        }
    }

    private class AllPass(size: Int) {
        private val buffer = FloatArray(size)
        private var index = 0

        fun process(input: Float): Float {
            val buffered = buffer[index]
            val output = buffered - input
            buffer[index] = input + buffered * ALLPASS_FEEDBACK
            if (++index >= buffer.size) index = 0
            return output
        }

        fun clear() {
            buffer.fill(0f)
            index = 0
        }
    }

    companion object {
        /** The reverb asked for, 0 (none) to 1 (the most), for every chain. */
        @Volatile
        var target: Float = 0f

        /** The setting's 0..100 as [target]. */
        fun amountFor(percent: Int): Float = (percent.coerceIn(0, 100) / 100f)

        /**
         * How loud the room is under the song at [amount]. Pure, for the tests.
         */
        fun wetFor(amount: Float): Float = if (amount <= 0f) 0f else (WET_FLOOR + WET_SPAN * amount) * WET_SCALE

        /** How much of the song itself stays: a little less as the room grows. */
        fun dryFor(amount: Float): Float = 1f - DRY_DIP * amount.coerceIn(0f, 1f)

        /** How long the room rings: a room at a fifth, a hall at the top. */
        fun feedbackFor(amount: Float): Float = ROOM_MIN + (ROOM_MAX - ROOM_MIN) * amount.coerceIn(0f, 1f)

        private val COMB_TUNING = intArrayOf(1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617)
        private val ALLPASS_TUNING = intArrayOf(556, 441, 341, 225)
        private const val STEREO_SPREAD = 23
        private const val INPUT_GAIN = 0.015f
        private const val DAMP = 0.2f
        private const val ALLPASS_FEEDBACK = 0.5f
        private const val ROOM_MIN = 0.80f
        private const val ROOM_MAX = 0.92f
        private const val WET_FLOOR = 0.12f
        private const val WET_SPAN = 0.30f
        private const val WET_SCALE = 3f
        private const val DRY_DIP = 0.3f

        /** Per-sample easing of the mix: about 20 ms to settle at 48 kHz. */
        private const val EASE = 0.0005f

        /** Below this the mix is off, and the room's tail is let go. */
        private const val SILENT = 0.002f
    }
}
