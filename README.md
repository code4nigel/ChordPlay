<div align="center">

<img src="https://github.com/code4nigel/ChordPlay/blob/main/Images%2FIcons%2FLogo.png" alt="ChordPlay Logo" width="160" />

# ChordPlay

**An aesthetic YouTube Music client for Android.**

<br/>

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg?style=flat-square)](LICENSE)
[![Latest Release](https://img.shields.io/github/v/release/code4nigel/ChordPlay?style=flat-square&label=Release&color=7C4DFF)](https://github.com/code4nigel/ChordPlay/releases)
[![Downloads](https://img.shields.io/github/downloads/code4nigel/ChordPlay/total?style=flat-square&label=Downloads&color=6E56CF)](https://github.com/code4nigel/ChordPlay/releases)
[![Platform](https://img.shields.io/badge/Platform-Android-3DDC84.svg?style=flat-square)](https://github.com/code4nigel/ChordPlay/releases)
[![Kotlin Multiplatform](https://img.shields.io/badge/Architecture-Kotlin%20Compose-7F52FF.svg?style=flat-square)](https://kotlinlang.org/)
[![Reddit](https://img.shields.io/badge/Reddit-r%2FChordPlay-FF4500?style=flat-square&logo=reddit&logoColor=white)](https://www.reddit.com/r/ChordPlay/)

<br/>

[Overview](#overview) • [Demo Video](#demo-video) • [Screenshots](#screenshots) • [Custom App Icons](#custom-app-icons) • [Key Features](#key-features) • [Design System](#design-system--aesthetics) • [Changelog](CHANGELOG.md) • [Downloads](#downloads) • [Community](#community) • [Acknowledgments](#acknowledgments) • [Disclaimer](#disclaimer--legal-notice) • [License](#license) • [Support](#support-the-project)

</div>

---

## Overview

> [!IMPORTANT]
> **Lyrics Providers Notice**: If any lyrics provider has an issue with offline lyrics downloads, please message or email at [impemailsyuses@gmail.com](mailto:impemailsyuses@gmail.com).
>
> ChordPlay is not affiliated with, endorsed by, or connected to YouTube or Google in any way. Use it at your own discretion.

ChordPlay is a modern, high-performance music client designed for listeners who care about both audio quality and visual craft. Engineered with Jetpack Compose and Kotlin Multiplatform, ChordPlay combines the extensive streaming catalog of YouTube Music with a fluid, tactile interface inspired by modern glassmorphic design systems.

> [!NOTE]
> ChordPlay is developed and maintained by **Shivanshu (code4nigel)**, featuring the original **ChordPlay Design System**, **Global Surface Style Engine** (`Liquid Glass` / `Frost` / `Solid`), **Adaptive Speed Dial & Atomic Media Widgets**, **Living Library** (Source Switcher, 2×3 Hero Grid & Activity Sorting), **Scrolling Player Action Strip & YouTube Comments Sheet**, **Unified Offline Home/Search & OPUS AutoMix**, **Waveform Disk Cache**, **Replay Year**, **ChordPlay Pass**, **Live Stations**, **Melody / Tuner**, **Automix Studio**, **SpacePlay**, **WavePlay**, **Onboarding**, **Your Space**, and modular live-preview settings, built on top of the open-source streaming and audio baseline of [BitChord](https://github.com/kushagrasinghx/BitChord) by Kushagra Singh.

---

## Demo Video

<div align="center">
  <a href="https://youtube.com/shorts/GABddWzZBOg">
    <img src="Images/Thumbnail.jpg" alt="ChordPlay UI Demonstration Video" width="280" />
  </a>
  <br/>
  <sub>▶ Watch the ChordPlay UI Demonstration on YouTube Shorts</sub>
</div>

---

## Screenshots

<div align="center">
  <table>
    <tr>
      <td align="center" width="25%"><b>Player UI</b></td>
      <td align="center" width="25%"><b>Living Player</b></td>
      <td align="center" width="25%"><b>Canvas UI</b></td>
      <td align="center" width="25%"><b>Canvas UI (Alt)</b></td>
    </tr>
    <tr>
      <td valign="top"><img src="Images/UI%20demo%20v3/Chordplay_PlayerUI1.jpg" width="220" alt="Player UI" /></td>
      <td valign="top"><img src="Images/UI%20demo%20v3/ChordPlay_player_3.jpg" width="220" alt="Living Player" /></td>
      <td valign="top"><img src="Images/UI%20demo%20v3/Chordplay_Canvas_UI.jpg" width="220" alt="Canvas UI" /></td>
      <td valign="top"><img src="Images/UI%20demo%20v3/Chordplay_CanvasUI2.jpg" width="220" alt="Canvas UI Alt" /></td>
    </tr>
    <tr>
      <td align="center" width="25%"><b>Synced Lyrics</b></td>
      <td align="center" width="25%"><b>Album &amp; Playlist View</b></td>
      <td align="center" width="25%"><b>Settings &amp; Customization</b></td>
      <td align="center" width="25%"><b>Canvas Waveform Player</b></td>
    </tr>
    <tr>
      <td valign="top"><img src="Images/UI%20demo%20v3/Chordplay_LyricsUI.jpg" width="220" alt="Synced Lyrics UI" /></td>
      <td valign="top"><img src="Images/UI%20demo%20v3/Chordplay_Album%26PlaylistView.jpg" width="220" alt="Album and Playlist View" /></td>
      <td valign="top"><img src="Images/UI%20demo%20v3/ChordPlay_settings.jpg" width="220" alt="Settings and Customization" /></td>
      <td valign="top"><img src="Images/UI%20demo%20v3/Screenshot_20261116_180633_ChordPlay.jpg" width="220" alt="Canvas Waveform Player" /></td>
    </tr>
  </table>
</div>

### Car Mode (Landscape)

<div align="center">
  <table>
    <tr>
      <td align="center" width="50%"><b>Car Mode</b></td>
      <td align="center" width="50%"><b>Car Mode Lyrics</b></td>
    </tr>
    <tr>
      <td valign="top"><img src="Images/UI%20demo%20v3/Chordplay_Carplay.jpg" width="440" alt="Car Mode UI" /></td>
      <td valign="top"><img src="Images/UI%20demo%20v3/Chordplay_CarPlayLyricsUI.jpg" width="440" alt="Car Mode Lyrics UI" /></td>
    </tr>
  </table>
</div>

---

## Custom App Icons

<div align="center">
  <img src="Images/Banners/ChordPlay-Custom-Icons-banner.png" alt="ChordPlay Custom App Icons Showcase" width="100%" />
</div>

<br/>

Personalize ChordPlay's identity on both your Android home screen and inside the app with **8 handcrafted adaptive icon styles** — switchable anytime from **Settings → Support**:

| Style | Aesthetic | Style | Aesthetic |
| :--- | :--- | :--- | :--- |
| **Classic Glass** | Signature glossy magenta glass | **Verdant Leaf** | Botanical emerald & sunlit leaf veins |
| **Liquid Metal** | Sculpted liquid chrome & ripples | **Thunder Gold** | Anime cel-shaded golden lightning |
| **Doomsday** | Cracked volcanic obsidian & lava | **Neon Wave** | Luminous synth equalizer pulse |
| **Vinyl Gold** | Brushed gold on micro-grooved vinyl | **Midnight OLED** | Minimal dark pearl glass |

---

## Key Features

### 1. Living Audio Stages & Enhanced Player UX
- **Modern Ambient / WavePlay**: Breathing album-art aura lighting, floating frosted transport deck, seamless continuous waveform ring around the play button, and real-time audio bitrate badges (`OPUS` / `AAC`).
- **Vinyl Turntable**: Interactive spinning vinyl with groove texture and an animated tone-arm pickup that moves on play/pause.
- **SpacePlay & Classic Clean**: Celestial meteor scrubber and revolving controls for podcasts & audiobooks, plus a minimalist distraction-free playback view.
- **Scrolling Action Pill Strip & Options Style**: Compact horizontally scrolling player action pills paired with customizable options styling and subtle **Paused Artwork Shrink** feedback.
- **Read-Only YouTube Comments Sheet**: View YouTube comments inside Now Playing and tap any timestamp to seek directly to that moment.
- **Custom Sleep Timer & Lyrics Card Typography**: Direct custom sleep timer in the `⋯` song actions menu, plus selected lyrics font presets and weights rendered directly on the lyrics card.
- **Fluid Screen-Space Swipe-Down Dismissal**: Un-translated screen-space gesture velocity tracking with inner-scroll overshoot protection, tuned flick/distance thresholds, and clean push-back-to-top reset.

### 2. Living Library, "Your Space" & Discovery
- **Animated Library Source Switcher**: Morphing header icon toggling seamlessly between **All**, **YouTube Music**, **Downloads**, and **Local**.
- **2×3 Library Hero Grid**: Pinned vibrant **Liked Music** tile in slot #1 alongside up to 5 deduplicated items, center-aligned non-clipping labels, 2×2 cover collages, and deterministic gradient+icon placeholders for missing playlist art.
- **Smart Activity Sorting**: Local `ActivityStatsStore` tracks play counts, last-played timestamps, and playlist modification dates to power **Recently Played**, **Most Played**, **Recently Added**, and **Recently Modified** sorting in Library and Detail views.
- **Library Tab State Persistence**: Active filters, search state, and detail sub-screens persist across bottom-nav tab switches; re-tapping Library pops to root or scrolls to top.
- **Detail Play Orb & Spring Search Morph**: Elevated artwork-tinted Play orb with WCAG icon contrast and soft radial caustic glow, paired with an in-place spring search morph.
- **"Your Space" Grid**: Distinct card styles for Artists (circular frames), Albums (vinyl sleeves), Playlists (stacked cards), and Tracks (squircles) with instant pinning and 1×4 track column list mode.
- **Mixes, Lucky Radio & Home Shelves**: Direct integration with custom mixes, quick picks, contextual radios, one-tap Lucky Radio discovery dice across 25+ genres, and full home shelf toggling/reordering.

### 3. Home-Screen Widgets (Speed Dial & Atomic Now Playing)
- **Adaptive Speed Dial Widget (`4×2`–`4×4`)**: Resizable home-screen widget scaling from compact `4×2` to full-page `4×4` with circular artist tiles, proportional rounded-square song/album/playlist tiles across all display densities, hero strip, playback progress, and filled Play/Pause bubble controls.
- **Atomic Song Transitions**: Single atomic widget update per settled track across Now Playing (`MediaWidget`, `MediaWidgetPill`) and Speed Dial widgets — eliminating multi-frame Binder bitmap wipe stutter on rapid skips.

### 4. Dynamic Theming & Global Surface Styles
- **Global Surface Style Switcher**: Instantly switch the app's material language between **Liquid Glass**, **Frost**, and **Solid** with unbroken backdrop blur across overlays and sheets.
- **Dynamic Artwork Palette**: Real-time theme extracting adaptive colors directly from whatever song is currently playing, with high-contrast text and adaptive top bar navigation.
- **Morphing Transport Controls**: Player controls dynamically morph and expand when opening the queue, while repeat/shuffle gently fade.
- **Preserve Style**: Freeze and save active dynamic artwork colorways as reusable custom presets directly from the Profile Selector.
- **Liquid Glass Intensity & Tactile Motion**: Frosted-glass navigation with fluid spring micro-interactions, intensity slider, deferred-commit Customize sheets, and immediate tap responsiveness during scroll/overscroll settle.

### 5. Fast Playlist Management & In-Playlist Search
- **In-Playlist Direct Add**: Tap the `+` button directly within any playlist to search YouTube Music or suggested recommendations and add songs without leaving the page.
- **Two-Way Reactive Toggling**: Easily check or uncheck songs to add or remove them instantly with haptic feedback.
- **Height-Locked Sheet**: Bottom sheet stays fixed when the keyboard opens—no accidental collapses.
- **Zero-Lag Performance**: Fast local caching, robust membership tracking, and optimistic UI eliminates stutter.

### 6. Modular Settings & Checkout Hub
- **Top Settings Search**: Clean pill search bar to instantly find any preference or option.
- **Featured Checkout**: Fast access to Account & Integrations, Listen Together (Play Together), Spotify Login, and Liquid Glass intensity.
- **Live Preview Cards**: Real-time interactive previews for Theme and Player settings before applying.
- **Custom Typography**: Bundled **Poppins** (Indian Type Foundry) and **Parkinsans** (Red Stone & Indian Type Foundry) under SIL OFL 1.1, Serif, plus custom `.ttf`/`.otf` font file import.

### 7. Audiophile Streaming, Unified Offline Hub & Integrations
- **Unified On-Device Hub & Offline Search**: Dedicated offline home feed and offline search with source badges for browsing downloaded and local music seamlessly without internet.
- **Organized Download Bundles & Metadata Recovery**: Clean bundles with Gallery isolation, `OfflineSongInfoStore` persistence, multi-folder local music picker, and automatic metadata recovery after reinstalls.
- **Waveform Disk Cache & OPUS/WebM AutoMix**: Persistent `WaveformDiskCache` with prefetching and sparse-seek decoding, plus reliable AutoMix transitions for local and downloaded OPUS/WebM tracks and smart offline skip/autoplay.
- **Offline Synced Lyrics**: Save synchronized (word-by-word and line-by-line) lyrics offline alongside downloaded songs, with personal offline usage agreement.
- **High-Bitrate Audio**: Streams up to 289K Opus & 256K AAC with gapless playback and crossfade.
- **Synchronized Lyrics & Canvas**: Syllable-level and line-by-line animations via `lrc.red`, BiniLyrics, BetterLyrics, PaxSenix, LyricsPlus, Unison, KuGou, LRCLIB, Musixmatch, Genius, and community canvas via `vivimusicanvas` (see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for full provider and integration details).
- **Unified Integrations Hub**: YouTube Music account, channel switching, Spotify, Discord Rich Presence, Listen Together, Last.fm, and ListenBrainz in one unnested screen.

---

## Design System & Aesthetics

ChordPlay is built on the **ChordPlay Design System**, adhering to strict aesthetic tokens:

| Token / Layer | Implementation | Purpose |
| :--- | :--- | :--- |
| **Canvas (L0)** | Fullscreen blurred artwork aura + mesh gradient | Living ambient atmosphere that shifts with track art |
| **Base Scrim (L1)** | Deep background (`#0D0E12` or OLED `#000000`) | High-contrast foundation ensuring WCAG AA legibility |
| **Frosted Cards (L2)** | Translucent panels with Haze blur and 1dp border stroke | Structural separation without visual heaviness |
| **Floating Deck (L3)** | Floating pill capsule with haptic transport controls | Ergonomic one-handed thumb reachability |
| **Modal Sheets (L4)** | Full-height sheets with keyboard-resilient layout | Smooth drag dismiss and stable in-sheet search |

---

## Downloads

Download the latest pre-compiled APK from the [Releases](https://github.com/code4nigel/ChordPlay/releases) page:

| Package | Architecture | Description |
| :--- | :--- | :--- |
| **Universal APK** (Recommended) | All ABIs (`arm64-v8a`, `armeabi-v7a`, `x86_64`) | Compatible with all modern and legacy Android devices |
| **ARM64-v8a APK** | `arm64-v8a` | Optimized, lightweight package for modern 64-bit Android smartphones |

### Automatic In-App Updates
ChordPlay contains a built-in update detector. When a new release is published on GitHub, the app alerts you with the update changelog and provides one-tap in-app download and installation.

---

## Community

Join the official ChordPlay community on Reddit to share feedback, report bugs, request features, and connect with other listeners:

<div align="center">
  <a href="https://www.reddit.com/r/ChordPlay/">
    <img src="chordplay_banner_reddit.png" alt="Join r/ChordPlay on Reddit" width="760" />
  </a>
  <br/>
  <br/>
  <a href="https://www.reddit.com/r/ChordPlay/">
    <img src="https://img.shields.io/badge/Join%20the%20Subreddit-r%2FChordPlay-FF4500?style=for-the-badge&logo=reddit&logoColor=white" alt="Join r/ChordPlay on Reddit" />
  </a>
</div>

---

## Acknowledgments

- **[BitChord](https://github.com/kushagrasinghx/BitChord)** by Kushagra Singh ([@kushagrasinghx](https://github.com/kushagrasinghx)) — upstream open-source baseline (audio service, streaming, download pipeline, multiplatform core).
- **[InnerTubeX](https://github.com/MetrolistGroup/innertubex)** & **[NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor)** — YouTube Music catalog, cipher tiers, and stream extraction engines.
- **[Dial](https://github.com/steeben/Dial)** by [@steeben](https://github.com/steeben) — 10 adapted UI/filter components (AI music filtering using the [Flow AI music list](https://ailist.flow-tube.org/v1/aimusic/) CC BY 4.0, [Spotify AI Blocker](https://github.com/CennoxX/spotify-ai-blocker) MIT, and [aimusic-blocklist](https://github.com/mankidev/aimusic-blocklist) MIT, plus content country, segmented controls, switches, glass alert, and docking search).

Full third-party notices, libraries, vendored UI, fonts, ML models, ported components, and license texts live in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) and [LICENSES/](LICENSES/).

---

## Disclaimer & Legal Notice

ChordPlay is an independent, community-driven third-party audio player and client. It is not affiliated with, endorsed by, or connected to Google LLC, YouTube, YouTube Music, Spotify AB, Dolby Laboratories, Deezer, Discord, Telegram, or any of their parent companies.

- **Trademarks**: Dolby, Dolby Atmos, and the double-D symbol (`ic_dolby_atmos.xml`) are trademarks of Dolby Laboratories Licensing Corporation. Spotify and the Spotify logo (`spotify_logo.webp`) are trademarks of Spotify AB. YouTube and YouTube Music are trademarks of Google LLC. All trademarks belong to their respective owners.
- **No Media Hosting**: ChordPlay does not host, upload, or store copyrighted music files. It operates strictly as an interface to scan local device storage or stream media directly from public, public-facing, or user-authenticated APIs.
- **Fair Use & API Usage**: This software is created solely for personal research, educational, and fair-use purposes. The user is entirely responsible for ensuring their usage aligns with their local copyright laws and YouTube Terms of Service.
- **No Ad-Blocking Guarantee**: While ChordPlay focuses on providing a clean listening environment, it does not guarantee permanent bypasses or modifications to commercial third-party platform conditions.

---

## License

ChordPlay is licensed under the **GNU General Public License v3.0 (GPLv3)**.

- **ChordPlay**: Copyright (C) 2026 Shivanshu (code4nigel).
- **BitChord (Upstream)**: Copyright (C) 2024-2026 Kushagra Singh and BitChord contributors.
- **Redistribution & Attribution**: Any fork or derivative reusing ChordPlay's code or UI must remain open-source under GPLv3, preserve all copyright and attribution notices, and clearly mark modifications.
- **Branding & Trademarks (GPLv3 §7e)**: The **ChordPlay** name, logo (`Logo.png`), banners, and app branding and unique ui are not granted under GPLv3 and may not be reused to distribute modified versions or impersonate ChordPlay.

See [LICENSE](LICENSE), [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md), and [LICENSES/](LICENSES/) for full license texts and third-party notices.

---

## Support the Project

If you enjoy using ChordPlay and would like to support ongoing development, you can contribute via UPI:

<div align="center">
  <img src="Images/Shivanshu_UPI_support.jpg" alt="Support ChordPlay via UPI (PhonePe)" width="260" />
  <br/>
  <sub>Scan with PhonePe or any UPI app to support ChordPlay (Shivanshu Yadav)</sub>
</div>
