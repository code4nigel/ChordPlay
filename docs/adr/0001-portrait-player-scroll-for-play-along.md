---
status: accepted
---

# Portrait Now Playing vertical scroll for Play Along

We switched the resting portrait Now Playing screen from a fixed viewport with an upward artwork-drag-to-queue gesture (`dragQueueIn`) to a vertically scrollable Spotify-style layout so a frosted Play Along card can sit cleanly beneath the bottom action row without crowding the album sleeve, inline lyrics strip, waveform scrubber, or WavePlay transport deck.

## Considered Options

- **Inline card inside the lyrics slot**: Crowded the resting player and competed directly with synced lyrics.
- **Persistent floating action button or bottom pill**: Added chrome to an intentionally restrained player surface and broke parity with Lyrics and Queue droplets.
- **Vertically scrollable resting portrait screen (chosen)**: Reveals a subtle ~32 dp frosted Play Along peek lip below the action row at scroll `0` and scrolls smoothly to the full Play Along card, while delegating downward overscroll at scroll `0` directly to `PlayerPanel`'s existing `NestedScrollConnection` (`playerPullDown`).

## Consequences

- Upward dragging on the album sleeve no longer opens Queue; Queue remains one tap away on the bottom-right Queue droplet button.
- Portrait vertical scroll is disabled automatically when Play Along, Lyrics, or Queue panels are open, or when playing Live Radio or Podcasts/Audiobooks.
- Opening the Play Along Panel collapses the sleeve into the compact top header (matching Lyrics and Queue), keeping the real WavePlay play/pause orb and waveform scrubber live underneath with zero duplicate playback controls.
