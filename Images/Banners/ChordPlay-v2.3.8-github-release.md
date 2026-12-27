![ChordPlay v2.3.8 Release Banner](https://github.com/code4nigel/ChordPlay/blob/main/Images/Banners/ChordPlay-v2.3.8-release-banner.png?raw=true)

# ChordPlay v2.3.8 — Wave Glass, Lock Screen & Custom Icons

**Optical Glass v3, Dedicated Lock Screen Player, SponsorBlock, Direct Source Stream, BetterYTAlgo & 8 Custom App Icons**

ChordPlay v2.3.8 (vc186) introduces **Wave Glass** (ChordPlay's physically grounded Optical Glass v3 surface engine), a full-featured **Lock Screen Player**, built-in **SponsorBlock** segment skipping, **Direct Source Stream** with audio caching, **BetterYTAlgo** discovery & recommendations, **8 Custom App Icons** applied both on your home screen and across in-app branding, per-song lyrics provider memory with redesigned ChordPlay lyrics menus, and broad UI/R8 stability polish.

## What's New

### Wave Glass (Optical Glass v3)
- **Physical 3D Optical Glass Engine** — Introduced `Wave Glass` (`OPTICAL_GLASS_V3`) with custom AGSL shaders, bevel refraction, specular rim highlights, and live page backdrop wiring across the dock, mini-player, top bars, sheets, alerts, and player controls.
- **Depth & Blur Strength Controls** — Fine-tune glass depth and blur strength (from crystal-clear lens to frosted acrylic) directly in Appearance settings.
- **R8 & Backdrop Stability** — Preserved Glass v3 host modifiers across R8 release minification and wired live page backdrops cleanly across Home, Library, Search, and Now Playing.

### Dedicated Lock Screen Player
- **Full-Screen Lock Screen Experience** — Added `LockScreenActivity` and `LockScreenPlayer` with dedicated lock screen playback controls, album artwork/Canvas display, and customizable lock screen preferences in **Settings → Lock Screen**.
- **Access & Lifecycle Controls** — Clean lock screen controller and permission/access gating (`LockScreenAccess`, `LockScreenController`) with unit test coverage (`LockScreenPolicyTest`).

### Custom App Icons (Home Screen & In-App)
- **8 Selectable App Icon Styles** — Choose between **Classic Glass**, **Liquid Metal**, **Doomsday**, **Vinyl Gold**, **Verdant Leaf**, **Thunder Gold**, **Neon Wave**, and **Midnight OLED** in **Settings → Support**.
- **Home Screen + In-App Branding** — Selected icons apply seamlessly to Android adaptive launcher icons (`<activity-alias>`) as well as in-app branding, launch overlay, lock screen, and top bar identity.

### SponsorBlock & Playback Engine
- **Built-In SponsorBlock** — Automatically skip non-music segments, intros, outros, and sponsor reads with configurable categories and controls in **Settings → Your Preferences → SponsorBlock** (`SponsorBlockSkipper`, `SponsorBlockStore`, `SponsorBlockTest`).
- **Direct Source Stream & Audio Cache** — Added `DirectSourceGate` and `AudioCache` for cleaner direct audio streaming, improved quality upgrades, and smoother playback continuity.
- **BetterYTAlgo Discovery** — Enhanced InnerTube parsing and autoplay queue generation (`InnertubeParser`, `QueueBuilder`, `BetterYtAlgoParserTest`) for sharper music recommendations and continuous mixes.

### Lyrics Studio & Provider Cleanup
- **Per-Song Lyrics Provider Memory** — ChordPlay now remembers your chosen lyrics provider per song so preferred synced lyrics stay selected across sessions.
- **Redesigned ChordPlay Lyrics Menus** — Streamlined `LyricsSourcesDialog` and `LyricsSection` into cohesive ChordPlay-styled menus.
- **Provider Cleanup** — Removed broken/deprecated Musixmatch and PaxSenix lyrics providers and updated provider test coverage (`ProviderLyricsTest`).

### Library, Sharing & Localization Polish
- **Expanded Activity Stats & Library Polish** — Refined `ActivityStatsStore`, `LibraryScreen`, `DetailScreen`, `PlayerActionPillStrip`, and `ThinSlider` responsiveness and layouts.
- **Improved Song & Replay Share Sheets** — Updated `AndroidSongShareSheet`, `AndroidLyricsShareSheet`, and `ReplayShareSheet` styling.
- **18+ Language Translations** — Added localized strings across 18 language bundles for all new Lock Screen, SponsorBlock, Wave Glass, and customization features.

## Downloads

| File | Architecture | Recommendation |
| :--- | :--- | :--- |
| **arm64-v8a APK** | 64-bit ARM (`arm64-v8a`) | Recommended for most modern Android phones (smaller download) |
| **universal APK** | All ABIs (`arm64-v8a`, `armeabi-v7a`, `x86_64`) | Use if unsure of your device architecture |

Existing v2.3.0+ users can update directly in-app or by installing the APK over the existing app — no uninstall required.

## Full Changelog

See [CHANGELOG.md](https://github.com/code4nigel/ChordPlay/blob/main/CHANGELOG.md) for the complete changelog and test summary.

---

Built and maintained by **Shivanshu (code4nigel)**
