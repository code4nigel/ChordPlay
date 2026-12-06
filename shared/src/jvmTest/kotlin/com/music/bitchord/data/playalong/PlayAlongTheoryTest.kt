package com.music.bitchord.data.playalong

import com.music.bitchord.data.model.EpisodeInfo
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class PlayAlongTheoryTest {

    @Test
    fun timelineActiveIndexHandlesBoundariesAndTransitions() {
        val timeline = ChordTimeline(
            trackId = "track_1",
            keyLabel = "A minor",
            bpm = 100,
            segments = listOf(
                ChordSegment("s0", ChordSymbol(PitchClass.A, ChordQuality.MINOR), startMs = 1_000L, endMs = 5_000L),
                ChordSegment("s1", ChordSymbol(PitchClass.F, ChordQuality.MAJOR), startMs = 5_000L, endMs = 9_000L),
                ChordSegment("s2", ChordSymbol(PitchClass.C, ChordQuality.MAJOR), startMs = 9_000L, endMs = 13_000L),
                ChordSegment("s3", ChordSymbol(PitchClass.G, ChordQuality.MAJOR), startMs = 13_000L, endMs = 17_000L),
            ),
            isPreview = true,
        )

        assertEquals(0, timeline.activeIndexAt(0L))
        assertEquals(0, timeline.activeIndexAt(1_000L))
        assertEquals(0, timeline.activeIndexAt(4_999L))
        assertEquals(1, timeline.activeIndexAt(5_000L))
        assertEquals(2, timeline.activeIndexAt(9_000L))
        assertEquals(3, timeline.activeIndexAt(16_999L))
        assertEquals(3, timeline.activeIndexAt(17_000L))
        assertEquals(3, timeline.activeIndexAt(25_000L))

        val upcoming = timeline.upcomingAfter(activeIndex = 1, count = 2)
        assertEquals(listOf("s2", "s3"), upcoming.map { it.id })
        assertEquals(emptyList(), timeline.upcomingAfter(activeIndex = 3, count = 2))
    }

    @Test
    fun previewSourceStartsIdleAndMarksReadyTimelineAsPreview() = runBlocking {
        val source = PreviewChordTimelineSource(preparingDelayMs = 0L, analyzingDelayMs = 0L)
        val song = Song(
            videoId = "vid_preview",
            title = "Sample Track",
            artist = "Artist",
            thumbnailUrl = null,
        )
        val stateFlow = source.stateFor(song.videoId)
        assertIs<ChordAnalysisState.Idle>(stateFlow.value)

        source.requestAnalysis(song, durationMs = 180_000L)
        var attempts = 0
        while (stateFlow.value !is ChordAnalysisState.Ready && attempts < 100) {
            Thread.sleep(10)
            attempts++
        }
        val ready = assertIs<ChordAnalysisState.Ready>(stateFlow.value)
        assertTrue(ready.timeline.isPreview)
        assertTrue(ready.timeline.segments.isNotEmpty())
        assertEquals(0L, ready.timeline.segments.first().startMs)
        assertEquals(180_000L, ready.timeline.segments.last().endMs)
    }

    @Test
    fun previewSourceRejectsLiveAndSpokenWordTracks() {
        val source = PreviewChordTimelineSource(preparingDelayMs = 0L, analyzingDelayMs = 0L)
        val live = Song(videoId = "live_1", title = "Radio", artist = "FM", thumbnailUrl = null, isLive = true)
        val podcast = Song(
            videoId = "pod_1",
            title = "Episode",
            artist = "Host",
            thumbnailUrl = null,
            episode = EpisodeInfo(),
        )

        source.requestAnalysis(live, durationMs = 0L)
        val liveState = assertIs<ChordAnalysisState.UnsupportedSource>(source.stateFor(live.videoId).value)
        assertEquals(UnsupportedSourceReason.LIVE_RADIO, liveState.reason)

        source.requestAnalysis(podcast, durationMs = 600_000L)
        val podState = assertIs<ChordAnalysisState.UnsupportedSource>(source.stateFor(podcast.videoId).value)
        assertEquals(UnsupportedSourceReason.SPOKEN_WORD, podState.reason)
    }

    @Test
    fun transposeAndCapoMathAreMusicallyExact() {
        val bMinor = ChordSymbol(PitchClass.B, ChordQuality.MINOR)
        val capo2 = bMinor.resolveForGuitar(transposeSemitones = 0, capoFret = 2, tuning = GuitarTuning.STANDARD)
        assertEquals("Am", capo2.playedShape.displayName())
        assertEquals("Bm", capo2.soundingChord.displayName())
        assertTrue(capo2.differsFromSounding)

        val gMajor = ChordSymbol(PitchClass.G, ChordQuality.MAJOR)
        val ebStandard = gMajor.resolveForGuitar(transposeSemitones = 0, capoFret = 0, tuning = GuitarTuning.HALF_STEP_DOWN)
        assertEquals("G#", ebStandard.playedShape.displayName(preferFlats = false))
        assertEquals("Ab", ebStandard.playedShape.displayName(preferFlats = true))
        assertEquals("G", ebStandard.soundingChord.displayName())

        val ebWithCapo1 = gMajor.resolveForGuitar(transposeSemitones = 0, capoFret = 1, tuning = GuitarTuning.HALF_STEP_DOWN)
        assertEquals("G", ebWithCapo1.playedShape.displayName())
        assertEquals("G", ebWithCapo1.soundingChord.displayName())

        // Wrap around all 12 semitones
        for (pc in PitchClass.entries) {
            assertEquals(pc, pc.transpose(12))
            assertEquals(pc, pc.transpose(-12))
            assertEquals(pc, pc.transpose(5).transpose(-5))
        }
    }

    @Test
    fun allRootsAndQualitiesResolveToValidPlayableVoicingsInStandardAndDropD() {
        for (tuning in listOf(GuitarTuning.STANDARD, GuitarTuning.DROP_D)) {
            for (root in PitchClass.entries) {
                for (quality in ChordQuality.entries) {
                    val chord = ChordSymbol(root, quality)
                    val voicings = GuitarVoicingLibrary.voicingsFor(chord, tuning)
                    assertTrue(
                        voicings.isNotEmpty(),
                        "Expected at least one voicing for $chord in ${tuning.label}",
                    )
                    for (voicing in voicings) {
                        assertTrue(
                            GuitarVoicingLibrary.isValid(voicing, quality),
                            "Invalid voicing ${voicing.id} (${voicing.frets}) for $chord in ${tuning.label}",
                        )
                        val positive = voicing.frets.filter { it > 0 }
                        val expectedBase = if (positive.isEmpty() || positive.max() <= 4) 1 else positive.min()
                        assertEquals(
                            expectedBase,
                            voicing.baseFret,
                            "Unexpected baseFret for ${voicing.id} (${voicing.frets})",
                        )
                    }
                }
            }
        }
    }

    @Test
    fun leftHandedMirrorIsSymmetricAndAccessibilityDescriptionIsComplete() {
        val fMajor = ChordSymbol(PitchClass.F, ChordQuality.MAJOR)
        val fVoicing = GuitarVoicingLibrary.voicingsFor(fMajor, GuitarTuning.STANDARD).first { it.barre != null }
        val mirrored = fVoicing.mirroredForLeftHanded()

        assertEquals(fVoicing.frets.asReversed(), mirrored.frets)
        assertEquals(fVoicing.fingers.asReversed(), mirrored.fingers)
        assertEquals(fVoicing, mirrored.mirroredForLeftHanded())

        val origBarre = fVoicing.barre!!
        val mirBarre = mirrored.barre!!
        assertEquals(5 - origBarre.toString, mirBarre.fromString)
        assertEquals(5 - origBarre.fromString, mirBarre.toString)

        val spoken = fVoicing.accessibilityDescription(
            chord = fMajor,
            voicingIndex = 0,
            totalVoicings = 3,
            leftHanded = true,
        )
        assertTrue(spoken.contains("F major guitar chord"))
        assertTrue(spoken.contains("voicing 1 of 3"))
        assertTrue(spoken.contains("left-handed view"))
        assertTrue(spoken.contains("fret"))
    }

    @Test
    fun emptyTimelineNegativeSeekAndSegmentProgressAreHandledCleanly() {
        val emptyTimeline = ChordTimeline(
            trackId = "empty",
            keyLabel = null,
            bpm = null,
            segments = emptyList(),
            isPreview = true,
        )
        assertEquals(-1, emptyTimeline.activeIndexAt(0L))
        assertEquals(emptyList(), emptyTimeline.upcomingAfter(0, count = 2))

        val segment = ChordSegment(
            id = "s0",
            chord = ChordSymbol(PitchClass.E, ChordQuality.MINOR),
            startMs = 4_000L,
            endMs = 8_000L,
        )
        assertEquals(0f, segment.progressAt(1_000L))
        assertEquals(0f, segment.progressAt(4_000L))
        assertEquals(0.5f, segment.progressAt(6_000L))
        assertEquals(1f, segment.progressAt(8_000L))
        assertEquals(1f, segment.progressAt(12_000L))

        val timeline = ChordTimeline(
            trackId = "track_seek",
            keyLabel = "E minor",
            bpm = 120,
            segments = listOf(
                segment,
                ChordSegment("s1", ChordSymbol(PitchClass.G, ChordQuality.MAJOR), 8_000L, 12_000L),
            ),
            isPreview = true,
        )
        assertEquals(0, timeline.activeIndexAt(-500L))
        assertEquals(1, timeline.activeIndexAt(8_000L))
        // Seek backwards strictly follows new playback position
        assertEquals(0, timeline.activeIndexAt(4_200L))
    }

    @Test
    fun transposeCapoRangesAndDropDAdjustmentsAreValid() {
        // Explicit -6..+6 transpose wrap-around preserves chord quality & bass
        val cSharpMinor = ChordSymbol(PitchClass.C_SHARP, ChordQuality.MINOR, bass = PitchClass.G_SHARP)
        val plus6 = cSharpMinor.resolveForGuitar(transposeSemitones = 6, capoFret = 0, tuning = GuitarTuning.STANDARD)
        assertEquals("Gm/D", plus6.soundingChord.displayName())
        assertEquals(PitchClass.D, plus6.soundingChord.bass)
        val minus6 = cSharpMinor.resolveForGuitar(transposeSemitones = -6, capoFret = 0, tuning = GuitarTuning.STANDARD)
        assertEquals(plus6.soundingChord, minus6.soundingChord)

        // Capo 7 shifts sounding C down to played F while sounding chord stays C
        val cMajor = ChordSymbol(PitchClass.C, ChordQuality.MAJOR)
        val capo7 = cMajor.resolveForGuitar(transposeSemitones = 0, capoFret = ChordSymbol.MAX_CAPO_FRET, tuning = GuitarTuning.STANDARD)
        assertEquals("F", capo7.playedShape.displayName())
        assertEquals("C", capo7.soundingChord.displayName())

        // Drop D lowers 6th string by +2 frets compared to Standard on open/6th-root chords
        val dMajor = ChordSymbol(PitchClass.D, ChordQuality.MAJOR)
        val dDropD = GuitarVoicingLibrary.voicingsFor(dMajor, GuitarTuning.DROP_D).first()
        assertEquals(0, dDropD.frets[0]) // Open 6th string tuned to D

        val gMajor = ChordSymbol(PitchClass.G, ChordQuality.MAJOR)
        val gDropD = GuitarVoicingLibrary.voicingsFor(gMajor, GuitarTuning.DROP_D).first()
        assertEquals(5, gDropD.frets[0]) // G is fret 5 on Drop-D 6th string
    }
}
