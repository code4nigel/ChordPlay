package com.music.bitchord.ui.components

import com.music.bitchord.R
import com.music.bitchord.data.settings.AudioFx
import com.music.bitchord.data.settings.SongAudioFx
import com.music.bitchord.playback.audio.AudioBlock
import com.music.bitchord.playback.audio.FxFilterProcessor
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** Audio Effects: steps, session save/dismiss/reset, per-song lock, chain, Muffle, and 8D. */
class AudioEffectsTest {
    @After
    fun off() {
        FxFilterProcessor.lowPassTarget = 0f
        FxFilterProcessor.panTarget = 0f
    }

    @Test
    fun speedsAreFifthsOfOneAndTheOthersTheirOwnSteps() {
        assertEquals(1.4f, AudioFx.snapSpeed(1.37f), 0.001f)
        assertEquals(0.2f, AudioFx.snapSpeed(0.05f), 0.001f)
        assertEquals(2.0f, AudioFx.snapSpeed(2.3f), 0.001f)
        assertEquals(40, AudioFx.snapStep(43f, AudioFx.REVERB_STEP))
        assertEquals(30, AudioFx.snapStep(26f, AudioFx.MUFFLE_STEP))
        assertEquals(60, AudioFx.snapStep(55f, AudioFx.CIRCLE_STEP))
        assertEquals("1x", AudioFx.speedText(1f))
        assertEquals("1.4x", AudioFx.speedText(1.4000001f))
    }

    private class Recorder {
        val heard = ArrayList<AudioFx>()
        var kept: Triple<AudioFx, Boolean, Boolean>? = null
    }

    private fun session(before: AudioFx = AudioFx.NORMAL, chain: Boolean = false, lock: Boolean = false): Pair<AudioFxSession, Recorder> {
        val r = Recorder()
        return AudioFxSession(before, chain, lock, { r.heard += it }, { fx, c, l -> r.kept = Triple(fx, c, l) }) to r
    }

    @Test
    fun changesAreHeardAtOnceAndADismissPutsBackWhatWasThere() {
        val before = AudioFx(speed = 1.2f, reverb = 20)
        val (s, r) = session(before)
        s.change(before.copy(reverb = 70))
        s.toggleLock()
        assertEquals(70, r.heard.last().reverb)
        s.dismiss()
        assertEquals(before, r.heard.last())
        assertEquals(null, r.kept)
    }

    @Test
    fun saveKeepsTheDraftAndBothSwitchesTogether() {
        val (s, r) = session()
        s.change(AudioFx(speed = 0.8f, pitchShift = true))
        s.toggleChain()
        s.save()
        assertEquals(Triple(AudioFx(speed = 0.8f, pitchShift = true), true, false), r.kept)
        val (t, q) = session(chain = true)
        t.toggleLock()
        t.toggleChain()
        t.save()
        assertEquals(Triple(AudioFx.NORMAL, false, true), q.kept)
    }

    @Test
    fun theLineSaysWhatTheSwitchesMeanTogether() {
        assertEquals(R.string.fx_lock_off, fxStateLine(lock = false, chain = false))
        assertEquals(R.string.fx_lock_on, fxStateLine(lock = false, chain = true))
        assertEquals(R.string.fx_always_song, fxStateLine(lock = true, chain = false))
        assertEquals(R.string.fx_always_song_and_next, fxStateLine(lock = true, chain = true))
    }

    @Test
    fun resetIsAllOfItNormalStillToBeSaved() {
        val (s, r) = session(AudioFx(reverb = 50, muffle = 30, circle = 40), chain = true, lock = true)
        s.reset()
        assertTrue(s.chain && s.lock)
        assertTrue(s.draft.isNormal)
        assertTrue(r.heard.last().isNormal)
        assertEquals(null, r.kept)
    }

    @Test
    fun withTheChainBrokenTheNextSongStartsAtNormal() {
        val on = AudioFx(reverb = 30)
        assertTrue(AudioFx.resetsOnSongChange(chain = false, fx = on, fromId = "a", toId = "b", repeat = false))
        assertFalse(AudioFx.resetsOnSongChange(chain = false, fx = on, fromId = "a", toId = "a", repeat = false))
        assertFalse(AudioFx.resetsOnSongChange(chain = false, fx = on, fromId = "a", toId = "b", repeat = true))
        assertFalse(AudioFx.resetsOnSongChange(chain = false, fx = on, fromId = null, toId = "b", repeat = false))
        assertFalse(AudioFx.resetsOnSongChange(chain = false, fx = AudioFx.NORMAL, fromId = "a", toId = "b", repeat = false))
    }

    @Test
    fun withTheChainConnectedTheyCarryOn() {
        assertFalse(AudioFx.resetsOnSongChange(chain = true, fx = AudioFx(speed = 1.4f), fromId = "a", toId = "b", repeat = false))
    }

    @Test
    fun muffleRunsFromOpenToFourHundredHertz() {
        assertEquals(FxFilterProcessor.OPEN_HZ, FxFilterProcessor.cutoffFor(0f), 0f)
        assertEquals(400f, FxFilterProcessor.cutoffFor(1f), 1f)
        assertTrue(FxFilterProcessor.cutoffFor(0.1f) > 10_000f)
        assertEquals("400 Hz", muffleText(100))
        assertEquals("12 s", circleText(20))
        assertEquals("4 s", circleText(100))
    }

    private fun tone(hz: Float, frames: Int = 48_000): AudioBlock = AudioBlock(2, frames).apply {
        setFrameCount(frames)
        for (i in 0 until frames) {
            val v = sin(2 * PI * hz * i / 48_000).toFloat() * 0.5f
            samples[i * 2] = v
            samples[i * 2 + 1] = v
        }
    }

    private fun AudioBlock.peakAfter(frame: Int): Float = (frame * 2 until frameCount * 2).maxOf { abs(samples[it]) }

    @Test
    fun muffleTakesTheTopOffAndLeavesTheBottom() {
        FxFilterProcessor.lowPassTarget = 1f
        val high = tone(8_000f)
        FxFilterProcessor().apply { configure(48_000, 2) }.process(high)
        assertTrue("high ${high.peakAfter(40_000)}", high.peakAfter(40_000) < 0.05f)
        val low = tone(100f)
        FxFilterProcessor().apply { configure(48_000, 2) }.process(low)
        assertTrue("low ${low.peakAfter(40_000)}", low.peakAfter(40_000) > 0.4f)
    }

    @Test
    fun offLeavesTheSoundAlone() {
        val block = tone(1_000f)
        val copy = block.samples.copyOf()
        FxFilterProcessor().apply { configure(48_000, 2) }.process(block)
        assertTrue(block.samples.contentEquals(copy))
    }

    @Test
    fun eightDMovesTheSongFromSideToSide() {
        FxFilterProcessor.panTarget = 1f
        val block = tone(440f, 4 * 48_000)
        FxFilterProcessor().apply { configure(48_000, 2) }.process(block)
        var widest = 0f
        for (f in 3 * 48_000 until 4 * 48_000 step 480) {
            widest = maxOf(widest, abs(abs(block.samples[f * 2]) - abs(block.samples[f * 2 + 1])))
        }
        assertTrue("widest $widest", widest > 0.15f)
    }

    private val mine = AudioFx(speed = 0.8f, reverb = 40)
    private val carried = AudioFx(speed = 1.2f)

    @Test
    fun aSongsOwnEffectsComeFirstWheneverItStarts() {
        assertEquals(mine, AudioFx.onSongStart(mine, chain = false, heard = AudioFx.NORMAL, carried = carried, fromId = "a", toId = "b", repeat = false))
        assertEquals(mine, AudioFx.onSongStart(mine, chain = true, heard = carried, carried = carried, fromId = "a", toId = "b", repeat = false))
        assertEquals(mine, AudioFx.onSongStart(mine, chain = false, heard = AudioFx.NORMAL, carried = carried, fromId = null, toId = "b", repeat = false))
        assertNull(AudioFx.onSongStart(mine, chain = false, heard = mine, carried = carried, fromId = "a", toId = "b", repeat = false))
    }

    @Test
    fun afterALockedSongTheNextFollowsItsOwnRule() {
        assertEquals(AudioFx.NORMAL, AudioFx.onSongStart(null, chain = false, heard = mine, carried = carried, fromId = "locked", toId = "next", repeat = false))
        assertEquals(carried, AudioFx.onSongStart(null, chain = true, heard = mine, carried = carried, fromId = "locked", toId = "next", repeat = false))
    }

    @Test
    fun theSameSongAgainOrTheFirstAfterAStartKeepsWhatPlays() {
        assertNull(AudioFx.onSongStart(null, chain = false, heard = mine, carried = carried, fromId = "a", toId = "a", repeat = false))
        assertNull(AudioFx.onSongStart(null, chain = false, heard = mine, carried = carried, fromId = "a", toId = "b", repeat = true))
        assertNull(AudioFx.onSongStart(null, chain = false, heard = mine, carried = carried, fromId = null, toId = "b", repeat = false))
        assertNull(AudioFx.onSongStart(mine, chain = false, heard = AudioFx.NORMAL, carried = carried, fromId = "b", toId = "b", repeat = true))
    }

    @Test
    fun saveDoesWhatEachPairOfSwitchesSays() {
        assertEquals(AudioFx.Companion.SaveRule(forSong = false, keep = true, carry = false), AudioFx.saveRule(chain = false, lock = false))
        assertEquals(AudioFx.Companion.SaveRule(forSong = false, keep = true, carry = true), AudioFx.saveRule(chain = true, lock = false))
        assertEquals(AudioFx.Companion.SaveRule(forSong = true, keep = false, carry = false), AudioFx.saveRule(chain = false, lock = true))
        assertEquals(AudioFx.Companion.SaveRule(forSong = true, keep = true, carry = true), AudioFx.saveRule(chain = true, lock = true))
    }

    @Test
    fun aSongsEffectsAreWrittenAndReadBackWhole() {
        val fx = AudioFx(speed = 1.4f, pitchShift = true, reverb = 30, muffle = 20, circle = 60)
        assertEquals(fx, SongAudioFx.decode(SongAudioFx.encode(fx)))
        assertNull(SongAudioFx.decode("rubbish"))
        assertNull(SongAudioFx.decode("1.0;maybe;0;0;0"))
    }
}
