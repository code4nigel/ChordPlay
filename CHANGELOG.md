# Changelog

All notable changes to **ChordPlay** (developed and maintained by **Shivanshu / code4nigel**, based on [BitChord](https://github.com/kushagrasinghx/BitChord)) are documented in this file.

For full historical per-release announcements (v2.0.0–v2.1.0), see [app/version/RELEASE_NOTES.md](app/version/RELEASE_NOTES.md).

---

## [v2.3.8] — 2026-12-28 (vc186)

### Added
- **Wave Glass (Optical Glass v3)** (`OpticalGlassV3`, `OpticalGlassV3Shaders`, `LiquidGlass`): Physically grounded 3D optical glass surface engine with AGSL bevel refraction, specular highlights, live page backdrop wiring, and customizable Glass Depth & Blur Strength sliders.
- **Dedicated Lock Screen Player** (`LockScreenActivity`, `LockScreenPlayer`, `LockScreenNowPlaying`, `LockScreenController`, `LockScreenSection`): Full lock screen playback interface with dedicated settings and policy controls.
- **Custom App Icons (8 Styles)** (`AppIconVariant`, `SeasonalIconManager`, `SupportSection`, `AndroidManifest.xml`): Selectable adaptive launcher and in-app icons — **Classic Glass**, **Liquid Metal**, **Doomsday**, **Vinyl Gold**, **Verdant Leaf**, **Thunder Gold**, **Neon Wave**, and **Midnight OLED**.
- **Built-In SponsorBlock** (`SponsorBlock`, `SponsorBlockSkipper`, `SponsorBlockStore`, `SponsorBlockSection`): Configurable automatic skipping of non-music segments, intros, outros, and sponsor sections.
- **Direct Source Stream & Audio Cache** (`DirectSourceGate`, `AudioCache`, `SourceResolver`): Direct audio source gating with local audio caching and improved stream quality upgrades.
- **BetterYTAlgo Recommendations** (`Innertube`, `InnertubeParser`, `QueueBuilder`, `Autoplay`): Improved YouTube Music algorithm parsing and autoplay queue discovery.
- **Per-Song Lyrics Provider Persistence** (`AppSettings`, `LyricsSourcesDialog`, `LyricsSection`): Persists the user's preferred lyrics provider per track alongside redesigned ChordPlay lyrics source menus.

### Changed & Improved
- **R8 Release Compatibility for Wave Glass**: Preserved Optical Glass v3 host modifiers across R8 minification and wired live page backdrops across Home, Library, and Player hosts.
- **Lyrics Provider Cleanup**: Removed deprecated Musixmatch and PaxSenix providers (`Musixmatch.kt`, `PaxSenix.kt`, `MusixmatchTest.kt`) and streamlined `LyricsRepository`.
- **Library, Action Strip & Share Sheets**: Refined `LibraryScreen`, `DetailScreen`, `PlayerActionPillStrip`, `ThinSlider`, `AndroidSongShareSheet`, `AndroidLyricsShareSheet`, and `ReplayShareSheet`.
- **Localization**: Added translated strings across 18 language resource packs.

### Tests Added
- `OpticalGlassV3SpecTest`, `LockScreenPolicyTest`, `SponsorBlockTest`, `BetterYtAlgoParserTest`, updated `ProviderLyricsTest`, `TrackCommentsParserTest`, and `LibraryActivitySortingTest`.

---

## [v2.3.7.2] — 2026-12-21 (vc184)

### Added
- **Audio Effects Studio (DSP)** (`AudioEffectsWindow`, `AudioFx`, `SongAudioFx`, `FxFilterProcessor`, `ReverbProcessor`, `DspChain`, `DialSpeed`): Live Speed, Pitch Shifted, Reverb, Muffle, and 8D spatial circle effects with per-song memory ("Always for this song") and queue chaining ("Keep between songs").
- **Per-Song Fixes Suite** (`CanvasAudioFixes`, `SongMetadataFixes`, `SongFixSheet`, `SongActionsMenu`): Find song (audio), Find video (Canvas), Find/Restore local song details, toggleable **Use album art Canvas** switch, per-song Lyrics & controls brightness over Art/Canvas (Auto / Light / Dark), and one-tap **Reset to default**.
- **Speed Dial Widget Styles & Direct Background Playback** (`SpeedDialWidgetStyle`, `AppearanceSection`, `SpeedDialWidget`, `MediaWidgetActions`, `PlaybackService`): Frosted Glass, Wallpaper, and Artwork widget backgrounds plus background playback for Speed Dial song, album, and playlist tiles without opening the app.
- **Mini Lyrics Card Word-Sync & Backing Vocals** (`PortraitLyricsCard`, `LyricMarqueeMath`): Word-synced sweep rendering (`SweptLyricLine`) and timed backing vocals directly on the Now Playing lyrics card.
- **Progress Bar Fine-Tuning** (`PlayerCustomizeSheet`, `ThinSlider`): Squiggle Amplitude control plus stroke-width customization for Silk Strands and Neon Wave progress bars.
- **Dial Toast Confirmations** (`DialToast`): Tactile toast feedback for Like/Unlike, Your Space pin/unpin/hide, downloads, and Song Fixes.
- **Opt-In Crash & Diagnostic Reports** (`CrashDiagnostics`, `LoggingSettings`, `OnboardingPages`): Privacy-first, off-by-default Sentry diagnostics with automatic redaction of tokens, cookies, URLs, and emails, plus 1-tap **Send Diagnostic Report** with a copyable short Report ID.

### Changed & Improved
- **Canvas Priority & Spotify Canvas Reliability** (`CanvasRepository`, `CanvasLookupEngine`, `SpotifyToken`, `SpotifyCanvas`, `CanvasArtwork`): App-scoped WebView token harvesting that survives mid-lookup album metadata updates, transient-failure-aware caching with album-free fallback search and `(feat. ...)` / edition matching, upgrade-only provisional fallback retry TTL (60 s), `CancellationException` propagation, and `DebugLog` tracing.
- **Mini Canvas Deck Collapse, Queue Motion & Playlist Picker**: Continuous deck collapse in Mini Canvas mode without bottom-edge snap-back, unified queue collapse ownership (`queueOwnsRestCollapse`), parallelized playlist batch updates (`MainViewModel`), streamlined `PlaylistPickerSheet`, and off-main-thread offline autoplay assembly (`PlaybackService`).
- **Launch Iris Failsafe** (`ChordPlayLaunchIris`, `LaunchRevealState`): Splash-exit timeout (`600ms`) and reveal failsafe (`1800ms`) preventing stalled launch animations.

### Fixed
- **Spotify Canvas 1-Frame Flash & Stuck Album-Art Override** (`CanvasArtworkPlayer`, `CanvasRepository`, `CanvasAudioFixes`, `SongActionsMenu`, `CanvasCache`): Eliminated the 1-frame stale clip flash on URL swaps, stopped `albumArtCanvas` overrides from falling through to track Canvas while `song.albumName` is still loading, added frame-0 cached album canvas lookups, guarded `CanvasCache` cold-start init, ignored `0x0` unknown video sizes, and made "Use album art Canvas" toggleable with a Reset option.

### Tests Added
- `CanvasRepositoryTest` (6 tests), `CanvasCrossfadeTest` (10 tests), `SongFixesTest` (4 tests), `AudioEffectsTest`, `CrashDiagnosticsTest`, `DialToastTest`, `LyricMarqueeMathTest`, `ProgressBarSettingsTest`, `ChordPlayLaunchTimingTest`.

---

## [v2.3.7] — 2026-12-21 (vc178)

### Added

#### Now Playing & Player UX
- **Scrolling Action Pill Strip & Options Style** (`PlayerActionPillStrip`): Added a horizontally scrolling pill action strip in the player alongside a customizable options style setting in Player Customize.
- **Paused Artwork Shrink**: Smoothly scales album artwork back when playback is paused for immediate visual playback state feedback.
- **Read-Only YouTube Comments Sheet with Timestamp Seek** (`NowPlayingCommentsSheet`, `TrackCommentsRepository`): Browse YouTube comments directly from Now Playing and tap any timestamp in a comment to jump straight to that moment in the track.
- **Custom Sleep Timer in `⋯` Song Actions Menu**: Added direct access to the custom sleep timer picker from the 3-dot track menu.
- **Lyrics Card Preset Font & Weight**: Applied the user's selected lyrics font preset and font weight consistently to the Now Playing lyrics card.

#### Living Library & Detail Pages
- **Animated Library Source Switcher** (`LibrarySourceSwitcher`): Morphing header icon switching smoothly between **All**, **YouTube Music**, **Downloads**, and **Local** library views.
- **2×3 Hero Grid & Liked Music Pin**: Renamed `"Songs / Liked Music"` to `"Liked Music"`, pinned the vibrant **Liked Music** tile in slot #1 followed by up to 5 deduplicated items, center-aligned tile labels without outer corner clipping, and added 2×2 cover collages and deterministic gradient+icon placeholders for missing/failed playlist artwork.
- **Activity Sorting** (`ActivityStatsStore`, `ActivityStats`): Local persistence for per-song and per-collection `playCount`, `lastPlayedAt`, and playlist `modifiedAt`. Added **Recently Played**, **Most Played**, **Recently Added**, and **Recently Modified** sorting options in Library and Detail compact Sort menus (persisted across sessions).
- **Library Tab State Persistence**: Preserves active Library filter, search query/expanded state, and sub-screen/detail stack across bottom-nav tab switches. Re-tapping the Library tab pops to root or scrolls to the top.
- **Detail Screen Elevated Play Orb & Search Morph**: Upgraded the Detail screen Play button to an elevated artwork-tinted orb (`54–62.dp`) with WCAG-compliant icon contrast, glossy sheen, and soft radial caustic glow, paired with an in-place spring search morph.

#### Home-Screen Widgets
- **Adaptive Speed Dial Widget (`4×2` to `4×4`)** (`SpeedDialWidget`, `SpeedDialWidgetArt`, `SpeedDialWidgetSnapshot`): New resizable home-screen widget scaling from compact `4×2` to full-page `4×4` layouts with quick-access tiles, hero strip, playback progress, and filled Play/Pause controls.

#### Appearance & Surface Engine
- **Global Surface Style Switcher** (`SurfaceStyle`): Switch the entire app's material language globally between **Liquid Glass**, **Frost**, and **Solid** from Appearance settings.

#### Unified Offline Hub, Downloads & Audio Engine
- **Unified On-Device Hub** (`OfflineHomeScreen`, `OfflineHomeProjection`, `OfflineSearchProjection`, `OnDeviceMusicProjection`): Dedicated offline home feed and offline search with source badges (`OfflineSearchBadge`) for seamlessly browsing local and downloaded music without a connection.
- **Organized Download Bundles & Offline Song Info** (`DownloadStore`, `OfflineSongInfoStore`): Structured download bundles under `Download/Music/ChordPlay` with Gallery isolation (`.nomedia`), offline song metadata persistence, and improved defaults.
- **Multi-Folder Local Music Picker & Reinstall Metadata Recovery**: Select multiple local music folders and automatically recover metadata after app reinstalls.
- **Smart Offline Skip & Offline Autoplay**: Intelligent track skipping and offline autoplay queue continuation when offline.
- **Persistent Waveform Disk Cache & Sparse-Seek Decode** (`WaveformDiskCache`, `TrackWaveformExtractor`): Disk-cached waveform envelopes with prefetching, sparse-seek decoding, and smooth morphing transitions.

### Changed & Improved
- **Atomic Widget Song Transitions** (`WidgetWipeTransition`, `MediaWidget`, `MediaWidgetPill`, `SpeedDialWidget`): Replaced multi-frame Binder bitmap wipe loops with a single atomic widget update per settled track, cancelling superseded per-widget render jobs on rapid skips to eliminate launcher lag.
- **Speed Dial Tile Shapes & Expanded Play/Pause Bubble**: Fixed high-density tile radius clamping so artists stay circular while songs, albums, and playlists remain proportional rounded squares at every tier and density (`1.5×`–`4.0×`). Upgraded the expanded (`FULL_PAGE_4X4`) toggle to filled Play/Pause vector icons with a solid white bubble + dark pause icon when playing and a translucent glass bubble + white play icon when paused.
- **Reliable Full-Screen Player Swipe-Down Dismissal** (`PlayerPanel`, `PlayerSheetMotion`): Moved gesture tracking outside the vertically translated player layer for accurate screen-space velocity tracking; tuned dismissal thresholds (`min(100dp, 16% travel)`, `40%` downward flick, `65%` upward-flick cancel); guarded against accidental flick-dismissal from inner-scroll overshoot; preserved dismissal on minor upward jitter past distance; and cleanly exited pull mode when pushed back to `0`.
- **Customize Sheet Stability**: Deferred preference commits until close for smoother dragging inside Customize sheets.
- **Scroll & Overscroll Tap Responsiveness** (`ImmediateTapDuringFling`): Made Customize and header controls immediately responsive during list scroll and overscroll settle.
- **Licensing Hygiene**: Added GPLv3 copyright headers across `dev-local` Kotlin source files.

### Fixed
- **Startup `VerifyError` Crash (`MainActivityKt`)**: Grouped 21 transient UI flags inside `BitChordApp` into `@Stable private class BitChordTransientUiState` to stay under the DEX 255-argument-register ceiling on ART.
- **Glass Blur Continuity**: Fixed broken backdrop blur inside playlist picker and save-queue overlays.
- **Queue Save Overlay Scoping**: Scoped `queueSaveState` inside its overlay and `IsolatedScope` to prevent unintended state leaks and recomposition jank.
- **OPUS/WebM AutoMix Transitions**: Fixed AutoMix crossfade reliability for local and downloaded OPUS/WebM tracks.
- **Waveform Cache Constructor Ambiguity**: Resolved constructor ambiguity and code review warnings in `WaveformDiskCache`.

### Tests Added
- `PlayerSheetMotionTest` (10 tests: slow pulls, 16% travel cap, downward flicks, zero-lift-velocity screen-space tracking, short snap-back, upward-flick cancel, upward jitter tolerance, inner-scroll overshoot guard, push-back-to-top reset).
- `SpeedDialWidgetSizingTest` & `WidgetWipeTransitionTest` (proportional corner radii across tiers/densities and atomic widget transitions).
- `LibraryActivitySortingTest` & `DetailActivitySortingTest` (activity stat sorting across Library and Detail views).
- `PlayerActionPillStripTest`, `PlayerCollapseTest`, `TrackCommentsParserTest`.
- `OfflineHomeProjectionTest`, `OfflineSearchProjectionTest`, `OnDeviceMusicProjectionTest`, `LibraryProjectionTest`, `WaveformDiskCacheTest`, `OfflineAutoMixPolicyTest`, `OfflineAutoplayTest`, `OfflinePlaybackPolicyTest`, `OfflineSongInfoStoreTest`, `EmbeddedLyricsId3Test`, `LocalPlaylistAndAlbumTest`.

---

## Previous Notable Releases

- **v2.3.6 (vc177)** — Player UI polish, queue UX improvements, WavePlay refinements, vinyl layout, and custom sleep timer.
- **v2.3.1** — **SpacePlay** player for podcasts & audiobooks, celestial meteor scrubber, revolving controls, dedicated Podcasts hub, and crossfade curves.
- **v2.3.0** — Signing key rotation & Phase 2 security milestone (private release key migration).
- **v2.2.9** — **WavePlay** living player, `3×3` Your Space artwork dials, Aurora Silk, Hide AI Music, and frosted settings redesign.
- **v2.1.0** — Complete 18-language localization, dynamic seasonal/festival theming engine, rich markdown update experience, and localized shelf matching.
- **v2.0.9** — Living header touch controls, theme persistence, and memory/coroutine optimizations.
- **v2.0.7** — 120Hz zero-stutter smoothness, async cold launch, home feed memoization, and R8 `prodRelease` builds.
- **v2.0.3** — Modular Settings & Checkout Hub, offline synced lyrics (with agreement gate), home shelves reordering, and in-playlist direct add.
- **v2.0.2** — Squircle pill search, unified segmented category capsule, **Preserve Style** custom palettes, and multi-weight Poppins/Parkinsans typography.
- **v2.0.1** — Spotify playlist import reliability fix, direct Library Spotify Playlists entry, and back-navigation fix.
- **v2.0.0** — Official package ID migration to `com.chordplay.music` and major ChordPlay rebrand.
