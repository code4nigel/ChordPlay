![ChordPlay v2.3.7 Release Banner](https://raw.githubusercontent.com/code4nigel/ChordPlay/main/Images/Banners/ChordPlay-v2.3.7-release-banner.png)

## ChordPlay v2.3.7 — Surface Styles, Speed Dial Widget, Living Library & Unified Offline

ChordPlay **v2.3.7** (`vc178`) brings global **Surface Styles** (`Liquid Glass` / `Frost` / `Solid`), a brand-new adaptive **Speed Dial home-screen widget** (`4×2`–`4×4`) with **atomic song transitions**, a **Living Library** featuring an animated source switcher and activity sorting, **YouTube comments with timestamp seek**, a **Unified Offline Hub** with OPUS/WebM AutoMix, and major stability and gesture fixes.

---

### What's New

#### Now Playing & Player UX
- **Scrolling Action Pill Strip & Options Style** — Swipe through player actions in a compact pill strip, with a new Options Style setting in Player Customize.
- **Paused Artwork Shrink** — Artwork subtly scales back when paused for tactile playback state clarity.
- **Read-Only YouTube Comments Sheet** — Open comments straight from Now Playing and tap any timestamp to jump directly to that second in the track.
- **Custom Sleep Timer in `⋯` Menu** — Access the custom sleep timer directly from any song's 3-dot actions menu.
- **Lyrics Card Typography** — Your chosen lyrics font preset and weight now carry through to the Now Playing lyrics card.
- **Reliable Swipe-Down Dismissal** — Gesture tracking and velocity now run in un-translated screen-space coordinates outside the player's vertical translation layer, with tuned thresholds (`min(100dp, 16% travel)`, `40%` downward flick, `65%` upward-flick cancel), inner-scroll overshoot protection, small-jitter tolerance, and clean reset when pushed back to `0`.

#### Living Library & Detail Pages
- **Animated Library Source Switcher** — Morphing header icon switches smoothly between **All**, **YouTube Music**, **Downloads**, and **Local**.
- **2×3 Hero Grid & Pinned Liked Music** — Renamed `"Songs / Liked Music"` to `"Liked Music"`, pinned it to slot #1 with centered non-clipping labels, and added 2×2 cover collages plus deterministic gradient+icon placeholders for missing playlist art.
- **Activity Sorting** — Sort Library and Detail views by **Recently Played**, **Most Played**, **Recently Added**, and **Recently Modified**, backed by persistent local `ActivityStatsStore` metrics.
- **Library Tab State Persistence** — Active filters, search state, and detail sub-screens stay put across bottom-nav switches; re-tapping Library pops to root or scrolls to top.
- **Detail Play Orb & Spring Search Morph** — Elevated artwork-tinted Play orb (`54–62dp`) with WCAG contrast and soft radial caustic glow, plus an in-place spring search morph.

#### Home-Screen Widgets
- **Adaptive Speed Dial Widget (`4×2` → `4×4`)** — Scales from compact `4×2` to full-page `4×4` with circular artist tiles, proportional rounded-square song/album/playlist tiles across all display densities (`1.5×`–`4.0×`), hero strip, progress bar, and crisp filled Play/Pause bubble controls.
- **Atomic Song Transitions** — Replaced multi-frame Binder bitmap wipe loops across Now Playing (`MediaWidget`, `MediaWidgetPill`) and Speed Dial widgets with single atomic updates per settled track, cancelling superseded render jobs on rapid skips.

#### Appearance & Liquid Glass
- **Global Surface Style Switcher** — Choose **Liquid Glass**, **Frost**, or **Solid** globally from Appearance settings.
- **Overlay & Drag Polish** — Unbroken glass blur inside playlist picker and save-queue overlays, deferred-commit Customize sheets for stutter-free dragging, and immediate tap response during scroll/overscroll settle.

#### Unified Offline Hub, Downloads & Audio Engine
- **Unified On-Device Hub** — Dedicated Offline Home feed and Offline Search with source badges so downloaded and local music feel first-class without internet.
- **Organized Download Bundles** — Clean bundles with Gallery isolation, `OfflineSongInfoStore` metadata persistence, and improved defaults.
- **Multi-Folder Local Music & Metadata Recovery** — Pick multiple local folders and recover metadata automatically after reinstalls.
- **Smart Offline Skip, Autoplay & OPUS AutoMix** — Reliable AutoMix transitions for local and downloaded OPUS/WebM tracks alongside smart offline skip/autoplay.
- **Waveform Disk Cache** — Persistent `WaveformDiskCache` with prefetching, sparse-seek decoding, and smooth morph animations.

#### Stability & Fixes
- Resolved startup `java.lang.VerifyError` in `MainActivityKt` caused by DEX's 255-argument-register ceiling by grouping 21 transient UI flags into `@Stable private class BitChordTransientUiState`.
- Scoped `queueSaveState` inside its overlay and `IsolatedScope`.
- Resolved `WaveformDiskCache` constructor ambiguity and added extensive unit tests across player motion, widgets, activity sorting, comments parsing, offline projections, and waveform caching.

---

### Downloads

| File | Architecture | Recommendation |
| :--- | :--- | :--- |
| **`arm64-v8a` APK** | 64-bit ARM (`arm64-v8a`) | Recommended for most modern Android phones (smaller download) |
| **`universal` APK** | All ABIs (`arm64-v8a`, `armeabi-v7a`, `x86_64`) | Use if unsure of your device architecture |

> Existing `v2.3.0+` users can update directly in-app or by installing the APK over the existing app — no uninstall required.

---

### Full Changelog
See [`CHANGELOG.md`](https://github.com/code4nigel/ChordPlay/blob/main/CHANGELOG.md) for the complete changelog and test summary.

---

*Built and maintained by **Shivanshu (code4nigel)** · Based on [BitChord](https://github.com/kushagrasinghx/BitChord) by Kushagra Singh · Licensed under GPLv3.*
