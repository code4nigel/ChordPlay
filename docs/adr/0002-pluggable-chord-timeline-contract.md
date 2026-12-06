---
status: accepted
---

# Pluggable Chord Timeline source contract

We decoupled all Play Along UI surfaces from audio-analysis internals behind a platform-agnostic `ChordTimelineSource` interface in `shared` so the complete Play Along UX, guitar voicing engine, playback synchronization, and Android audio import flow can ship on `ud` first while Phase 2's on-device C++ chroma/Viterbi or ONNX chord recognizer plugs in later without UI rewrites.

## Considered Options

- **Block UI work until on-device chord detection ships**: Delayed interaction design, portrait scroll validation, fretboard rendering, and import UX until DSP/ML tuning finished.
- **Hardcode fake "detected" chords in UI views**: Misled users into believing arbitrary progressions were analyzed from audio and created throwaway wiring.
- **Pluggable `ChordTimelineSource` with honest preview labeling (chosen)**: All Play Along components consume a single state contract (`Idle`, `Preparing`, `Analyzing`, `Ready`, `UnsupportedSource`, `UnsupportedFormat`, `Failed`) and read real `PlaybackPosition` with zero independent timers.

## Consequences

- Until Phase 2 replaces the default provider, tracks start in `Idle` (`Find chords for this track`) and analyzing loads a clearly badged `Preview · Sample progression` timeline (`isPreview = true`) — never claiming real audio recognition or inventing percentage progress bars.
- Swapping in real on-device chord analysis (via `TrackAnalyzer` and `native/analyzer`) only requires implementing `ChordTimelineSource` and binding it in the platform host.
