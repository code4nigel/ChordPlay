# ChordPlay

ChordPlay is a cross-platform music player and instrument practice companion built around artwork-reactive frosted glass surfaces and synchronized musical experiences.

## Play Along

**Play Along**:
The interactive instrument companion experience integrated into ChordPlay's Now Playing screen that displays playback-synchronized chords and playable guitar fingerings.
_Avoid_: Guitar Mode, Strum Mode

**Chord Timeline**:
The time-ordered progression of chords synchronized to a specific track's real playback position.
_Avoid_: Chord Sheet, Tab Track, Chords Array

**Chord Segment**:
A single contiguous time span within a Chord Timeline representing one active chord from its start timestamp to its end timestamp.
_Avoid_: Chord Item, Beat Block

**Chord Voicing**:
A specific playable six-string guitar fingering shape (frets, fingers, barre span, and open or muted strings) for a chord in a given tuning.
_Avoid_: Chord Diagram, Fingering Shape

**Capo Offset**:
A per-track fret shift (`0` to `7`) that transforms displayed guitar shapes downward to match a physical capo while preserving the track's sounding pitch.
_Avoid_: Fret Shift

**Play Along Panel**:
The expanded Play Along workspace rendered inside Now Playing (mid-screen above the live transport deck in portrait, or in the right stage in landscape and desktop) showing the active Chord Voicing, upcoming chords, and Chord Timeline.
_Avoid_: Chord Drawer, Chord Modal

**Audio Import Sheet**:
The frosted modal flow shown when a user shares or picks an audio file for Play Along, surfacing file metadata, honest analysis progress, unsupported source or format explanations, and direct handoff to playback.
_Avoid_: Upload Dialog, Share Popup
