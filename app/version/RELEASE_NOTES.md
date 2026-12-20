# ChordPlay v2.3.7 — Surface Styles, Speed Dial Widget, Living Library, YouTube Comments & Unified Offline Release

Welcome to ChordPlay v2.3.7! This release delivers a major leap across the entire app — global Surface Styles, a resizable `4×2`–`4×4` Speed Dial home-screen widget with atomic transitions, a living Library with source switching and activity sorting, read-only YouTube comments with timestamp seeking, a unified offline hub with OPUS AutoMix, and rock-solid player gestures and startup stability:

### Highlights of v2.3.7:
- **Global Surface Style Switcher**: Switch between **Liquid Glass**, **Frost**, and **Solid** globally from Appearance settings, with unbroken backdrop blur across playlist and save-queue overlays.
- **Adaptive Speed Dial Widget & Atomic Transitions**:
  - Brand-new resizable home-screen widget (`4×2` compact up to `4×4` full-page) with circular artist tiles, proportional rounded-square song/album/playlist tiles across all display densities, and filled Play/Pause bubble controls.
  - Replaced multi-frame Binder bitmap wipe loops across all media and Speed Dial widgets with crisp single atomic updates per settled track.
- **Living Library & Detail Experience**:
  - Animated **Library Source Switcher** with a morphing header icon across All, YouTube Music, Downloads, and Local.
  - Renamed `"Liked Music"` pinned to slot #1 in the 2×3 Hero Grid with 2×2 cover collages and deterministic gradient placeholders.
  - **Activity Sorting**: Sort Library and Detail views by **Recently Played**, **Most Played**, **Recently Added**, and **Recently Modified** (persisted locally via `ActivityStatsStore`).
  - Library tab state persistence across bottom-nav switches plus re-tap to pop to root or scroll to top.
  - Elevated artwork-tinted **Play Orb** with radial caustic glow and in-place spring **Search Morph** on Detail pages.
- **Now Playing & Player UX**:
  - Scrolling **Action Pill Strip**, customizable Options Style setting, and **Paused Artwork Shrink**.
  - Read-only **YouTube Comments Sheet** with clickable timestamp seeking right from the player.
  - **Custom Sleep Timer** integrated into the `⋯` song actions menu.
  - Selected lyrics font preset and weight applied consistently to the lyrics card.
  - Fixed full-screen player **swipe-down dismissal** using un-translated screen-space velocity tracking, tuned distance/flick thresholds (`min(100dp, 16% travel)`, `40%` downward flick, `65%` upward-flick cancel), inner-scroll overshoot guard, and clean push-back-to-top reset.
- **Unified Offline Hub, Downloads & Audio Engine**:
  - Unified On-Device Hub with Offline Home feed, Offline Search with source badges, smart offline skip, and offline autoplay.
  - Organized Download bundles with Gallery isolation and persistent offline song info.
  - Multi-folder local music picker with reinstall metadata recovery.
  - Reliable **OPUS/WebM AutoMix** transitions for local and downloaded tracks.
  - Persistent **Waveform Disk Cache** with prefetching, sparse-seek decoding, and smooth morph transitions.
- **Stability & Polish**:
  - Fixed startup `VerifyError` crash in `MainActivityKt` by grouping transient UI flags under `BitChordTransientUiState` (well below DEX's 255-register ceiling).
  - Deferred commits in Customize sheets for fluid dragging and immediate tap response during scroll/overscroll settle.
  - Expanded unit test coverage across player motion, widget sizing/transitions, activity sorting, comments parsing, offline projections, and waveform caching.

---

# ChordPlay v2.1.0 — Global Localization, Dynamic Seasonal Engine & Rich Update Experience

Welcome to ChordPlay v2.1.0! This release brings complete 18-language localization across all screens, a reactive remote festival and seasonal theming engine, and an enhanced update notice experience:

### Highlights of v2.1.0:
- **Comprehensive 18-Language Localization**:
  - Full UI and metadata translation coverage across all 18 supported languages for both Android native and Compose Multiplatform shared layers.
  - Dynamic in-app locale detection updates shelf headers, search filters, and settings on the fly.
  - Integrated translation verification suite ensuring 100% string coverage across all locales.
- **Dynamic Seasonal Theming & Remote Config**:
  - Upgraded seasonal event architecture to dynamically adapt to holidays and festivals via remote configuration.
  - Reactive theme state updates immediately without requiring an application restart.
- **Rich Update Notice & Markdown Changelog**:
  - Redesigned the update dialog with expanded layout, markdown styling, and support for visual banners and feature previews.
- **Localized Home Recommendations & Shelf Matching**:
  - Intelligent shelf categorization and duration/view count parsing adapted to all 18 languages.
  - Streamlined `HomeShelfKey` mapping for recommendation feeds and Quick Picks.

---

# ChordPlay v2.0.9 — Performance Polish, UI Fluidity & Dynamic Experience

Welcome to ChordPlay v2.0.9! This release focuses on overall user experience refinements, interface polish, and stability enhancements across all supported devices:

### Highlights of v2.0.9:
- **UI Fluidity & Living Header Touch Controls**:
  - Interactive touch enhancements across the Home header and branding surfaces with responsive tactile feedback.
  - Smoothed out micro-interaction animations across top navigation and living audio stages.
- **Dynamic Configuration & Seasonal Theming Engine**:
  - Added support for dynamic seasonal updates and remote configuration parsing to deliver timely visual enhancements seamlessly.
  - Enhanced theme state persistence across app cold launches and device rotations.
- **Engine Stability & Memory Optimizations**:
  - Fine-tuned background coroutine dispatchers for remote data queries and metadata caching.
  - Further reduced memory allocation footprint during deep navigation transitions.
  - General bug fixes and internal performance tweaks for all Android architectures.

---

# ChordPlay v2.0.7 — Ultimate Performance, 120Hz Smoothness & Cold Launch Fix

Welcome to ChordPlay v2.0.7! This release resolves the startup latency and frame drops, unlocking sustained 120 FPS smoothness on Android 15/16 flagships and fluid performance on budget and legacy Android devices:

### Highlights of v2.0.7:
- **Zero-Stutter 120Hz & Cold Launch Fix (Android 15/16 & Flagships)**:
  - Fixed the cold launch hang and display stalling by disabling Compose's continuous adaptive refresh rate thread polling (`isAdaptiveRefreshRateEnabled = false`).
  - Refactored high-performance display rate locking to cleanly request 120Hz/high FPS via WindowManager without forcing hardware display mode resets (`preferredDisplayModeId`).
- **Instant Asynchronous Startup**:
  - Removed blocking main-thread synchronization during `Application.onCreate()`, allowing encrypted storage, Keystore, and stream hook initialization to run concurrently in the background.
  - Core UI renders immediately on cold start without frozen blank screens.
- **Home Feed Memoization & Zero Main-Thread Stall**:
  - Memoized home shelf customization ordering (`orderedShelves`, `beforeSpeedDialShelves`, `afterSpeedDialShelves`) so custom shelf orders are 100% preserved while eliminating redundant string operations and sorting during scroll.
  - Added O(1) concurrent memoization for shelf categorization.
  - Deferred secondary bottom shelves (remixes, videos, and supplements) by 400ms so core Quick Picks and living hero items load and draw instantly on the first frame.
- **Official Production Release (R8 Compiler Optimizations)**:
  - Transitioned builds to signed `prodRelease` with full R8 code optimization, dead-code removal, and bytecode devirtualization.
  - Dramatic reduction in CPU overhead and memory footprint across all Android versions.
- **Typography & Image Loading Optimizations**:
  - Cached theme typography instances, eliminating repeated text style allocations on every theme recomposition.
  - Enabled hardware bitmap allocation in Coil image loaders for zero-copy GPU texture rendering.

---

# ChordPlay v2.0.3 — Massive UI Overhaul, Offline Lyrics, Shelves Reordering & "Your Space" Release

Welcome to ChordPlay v2.0.3! This release introduces a comprehensive visual and functional overhaul across the app, including offline synced lyrics, complete home shelf customization, an elevated Settings experience, "Your Space" speed dial enhancements, and robust offline playback:

### Highlights of v2.0.3:
- **Massive Settings Overhaul & Checkout Hub**:
  - **Integrated Settings Search**: Clean squircle pill search bar at the top of Settings with real-time query filtering and clear button.
  - **Featured Checkout Section**: Prominently groups Account & Integrations, Listen Together (Play Together), Spotify Login, and Liquid Glass control with an interactive real-time intensity slider.
  - **Sleek Aesthetic Categories**: Redesigned all settings sections with circular frosted icons, clean titles without redundant cluttering subtext, and full Liquid Glass support.
  - **Refined Naming & Attribution**: Renamed "Synced lyrics" to "Lyrics", "Audio quality" to "Audio", and updated About attribution to highlight ChordPlay by Shivanshu (code4nigel) with GitHub repo links and upstream BitChord attribution.
- **Offline Synced Lyrics Support (With Agreement)**:
  - Downloaded tracks can now store synchronized lyrics (syllable-level word-by-word and line-by-line) offline directly on device!
  - Offline songs automatically display their synced lyrics without requiring any network connection.
  - **User Agreement Gate**: Stored offline lyrics are disabled by default. Enabling the toggle prompts users with an agreement explaining personal offline usage and lyrics provider contact details (`impemailsyuses@gmail.com`).
  - Configurable download destination path (defaults to `Download/Music/ChordPlay`).
- **Home Shelves Customization & Full Reordering**:
  - Reorganized Home Shelves settings allowing users to inspect, toggle, and reorder all recommendation shelves (Quick Picks, Listen Again, Similar To, Mixed for You, Community playlists, etc.).
  - Move community playlists, customized mixes, or favorite genres right to the top of your feed.
- **"Your Space" & Discovery Refinements**:
  - Speed Dial officially renamed to **"Your Space"** across the entire UI and settings.
  - Enhanced mix generation integration for one-tap listening.
  - Enlarged the discovery dice icon for **Lucky Radio** with responsive palette adaptation.
- **Seamless Player & Now Playing Polish**:
  - **Continuous Waveform Animation**: The breathing waveform ring around the play/pause button is now seamless and continuous without abrupt loop cuts or visual jumps.
  - **Adaptive Contrast Top Bar**: Player top down arrow and share button automatically transition to high-contrast dark tones over bright artwork backgrounds.
  - **Theme-Matched Player Action Buttons**: Like, Add-to-playlist, and Overflow buttons now tightly cluster and take dynamic accent colors from the song artwork for enhanced contrast on dark backdrops.
  - **Morphing Transport Controls**: Forward and rewind buttons dynamically morph and expand when entering the queue view, while shuffle and repeat cleanly fade out, returning smoothly on exit.
  - Cleaned one-line lyrics ticker in Now Playing by removing the redundant arrow.
  - **Preserve Style Icon Update**: Updated to a native color palette and paintbrush icon with rich blurred backdrop for custom preset creation.
- **Search Category Chip Styling**:
  - Category filter pills (YouTube, Library, Local Music, Addons) now dynamically inherit theme accent colors from active song artwork instead of remaining flat gray.
- **Robust Offline Library & Downloads**:
  - Resolved the offline library bug where the Library tab displayed "Nothing in your library yet [Retry]".
  - Downloads, downloaded albums, and offline playlists now load immediately without internet connectivity.
- **In-Playlist Direct Add & Two-Way Sync**:
  - Added an in-playlist `+` button in playlist headers to directly search and add tracks from YouTube Music recommendations without leaving the playlist.
  - Tapping an added song or its checkmark removes it immediately with haptic feedback, keeping local and remote state synchronized.
  - Evicts deleted songs from cache and pending additions so songs can be removed and re-added smoothly.
  - Revamped playlist picker and add-song sheets with pill grab handles, 10.dp squircle artwork with `thumbnailBorder`, and glassy contours.
- **Multi-Language Translations**:
  - Added full UI translations for all new ChordPlay features and settings in **Hindi**, **Spanish**, and **Polish**.

---

# ChordPlay v2.0.2 — Modern Search, Preserve Style & Typography Release

Welcome to ChordPlay v2.0.2! This release modernizes the search experience inspired by BitChord, introduces custom theme preservation, expands lyrics typography weights, and polishes queue interaction:

### Highlights of v2.0.2:
- **Modernized Search Experience**:
  - **Squircle Pill Search Bar**: Sleek continuous squircle pill nested naturally within the frosted top bar with full surface continuity and circular icon touch targets.
  - **Unified "All in One" Segmented Category Capsule (`PillSegmentedControl`)**: Single squircle capsule track housing all categories with fluid spring-physics sliding pill indicator, quintic smootherStep edge fading on overflow, and haptic response.
  - **Track Durations in Results**: Song search results now cleanly display track durations (e.g., `3:53`) beside the actions menu.
- **"Preserve Style" (Custom Color Presets)**:
  - Freeze and save any active dynamic artwork colorway as a reusable custom preset directly from the Profile Selector.
  - Sits as a clean, native option matching the profile selector list layout with subtle inline swatch dots.
  - Saved palettes appear in **Settings → Appearance → Color palette** under "Custom Saves" (up to 5 presets), where you can apply, rename, or delete them anytime.
- **Custom Lyrics Typography & Multi-Weight Fonts**:
  - Added full multi-weight font sets for **Poppins** and **Parkinsans** (Medium 500, SemiBold 600, Bold 700, ExtraBold/Heavy 800).
  - Switching between Medium, SemiBold, Bold, and Heavy now visibly alters weight and line presence across both the live preview sheet and player lyrics display.
- **Player Queue Polish**:
  - Resolved stuck pink swipe-to-delete containers with optimistic pending dismissal tracking and timeline index-drift protection during rapid queue edits.
- **Lossless & Hi-Res Source Integration**:
  - Expanded external Addon source compatibility with direct lossless and audio quality badges.

---

# ChordPlay v2.0.1 — Maintenance & Spotify Integration Release

Welcome to ChordPlay v2.0.1! This update focuses on fixing Spotify playlist import, resolving playlist indexing delays, smoothing Spotify web connection, and refining in-app navigation:

### What's Fixed & Improved in v2.0.1:
- **Spotify Playlist Import Fix (No More "No tracks here")**:
  - Fixed an issue where playlists with 50 or fewer songs skipped track insertion due to a batching threshold check. All video IDs are now reliably batched and added to YouTube Music via `addToPlaylist`.
  - Added in-memory pre-seeding so newly created or imported playlists immediately display all tracks without suffering from YouTube Music's backend indexing delay.
- **Direct "Spotify Playlists" Access in Library**:
  - Added a dedicated "Spotify Playlists" action row directly inside the Library's **Playlists** tab, right below "Import Spotify playlist". One tap opens your connected Spotify playlists directly without navigating through Settings.
- **Back Navigation Fix from Spotify Playlists**:
  - Fixed an issue where pressing back from a Spotify playlist detail view prematurely dismissed Settings and dumped the user onto the Home screen. Back navigation now smoothly returns to the Spotify Library screen as expected.
- **Optimized Spotify Web Login**:
  - Improved `sp_dc` cookie detection on redirects, avoiding unnecessary waits for full desktop WebPlayer bundle downloads.

---

# ChordPlay v2.0.0 — Major Release

> [!IMPORTANT]
> **Package ID Migration Notice — Clean Re-install Required**
> - **Old Package ID:** `com.dev.bitchord`
> - **New Official Package ID:** `com.chordplay.music`
>
> **Action Required:**
> Because Android treats different package IDs as separate apps, please **uninstall your previous ChordPlay build (v1.x)** and install **ChordPlay v2.0.0** fresh.
> This migration gives ChordPlay its own independent Android application ID (`com.chordplay.music`), preventing package collision or installation conflicts with BitChord and ensuring seamless future updates!

### Highlights of v2.0.0:
- **Official Production Package (`com.chordplay.music`)**:
  - Independent Android application ID eliminates package conflicts with BitChord and allows both apps to coexist side-by-side.
- **YouTube Music-Style Vertical Library**:
  - Full-width vertical rows, live real-time search, sorting options (A-Z, Z-A, Date Added), and Grid/List toggle.
  - Personal Listening Experience & Recap stats card prominently featured at the top.
- **Speed Dial 1×4 List Mode & 3-Way Layout Switcher**:
  - Switch on the fly between 2×3 Squircle Grid, 3×3 Grid, and 1×4 Track Column List mode matching Recents.
  - Distinct artwork shapes for artists (circles), playlists (folder sleeves), and tracks.
- **Default Dynamic Song Art Palette**:
  - Real-time adaptive color palette extracts vibrant aura lighting and ambient tones directly from active song artwork.
- **Roll a Dice Discovery Tile**:
  - Dedicated dice icon (Casino) and contrast-adaptive theming for instant mood shuffling.
- **Liquid Glass Dialogs & Theme Contrast Refinements**:
  - Fixed white-on-white chip text contrast in light and monochrome palettes.
  - Liquid Glass styling extended to the Account Switcher modal.

---

# ChordPlay v1.9.0

Welcome to ChordPlay v1.9.0! This release introduces branding and attribution refinements, listening experience / recap layout restructuring, and builds upon the complete YouTube Music redesign:

### What's New in v1.9.0:
- **Branding & Upstream Attribution**:
  - Cleaned developer attribution in Settings: removed redundant hyperlink on author name, leaving direct links for GitHub, Developer Profile, and Releases.
  - Added full attribution links for upstream **BitChord by Kushagra Singh** (GitHub, Developer, Releases) mirroring the ChordPlay section.
  - In Miscellaneous settings, reordered **Links & Community** so the upstream BitChord repository is placed cleanly at the bottom.
- **Library Recap Card Placement**:
  - Relocated the personal **Listening Experience / Recap card** to the very top of the Library screen, positioned prominently above the search bar and category filter tabs.
- **YouTube Music-Style Vertical Library**:
  - Full-width vertical rows, live search, sort dropdown (A-Z, Z-A, Date Added), and Grid/List toggle.
- **Speed Dial 1×4 List Mode & 3-Way Layout Switcher**:
  - Switch seamlessly between 2×3 Squircle Grid, 3×3 Grid, and 1×4 Track Column List mode matching Recents.
- **Default Dynamic Song Art Palette**:
  - Adaptive real-time album aura theming active by default.
- **Roll a Dice**:
  - Dedicated dice icon (Casino) and contrast-adaptive theming.

---

# ChordPlay v1.8.9

Welcome to ChordPlay v1.8.9! This update introduces a full YouTube Music-style Library experience with real-time search, sorting, and view switching, adaptive Speed Dial layout modes with a new 1×4 track column list, default Dynamic Song Art theming, high-contrast chip rendering, and Liquid Glass refinements:

### What's New in v1.8.9:
- **Dynamic Song Art Enabled by Default**:
  - The real-time adaptive **Dynamic Song Art** theme is now the default appearance palette, dynamically extracting and matching atmospheric colors and aura lighting from whatever song is currently playing.
- **YouTube Music-Style Vertical Library with Search & Sorting**:
  - **Live Search Bar**: Search across all your saved playlists, albums, artists, and downloads directly from the top of the Library screen.
  - **Sorting Options**: Sort your library by Title (A-Z), Title (Z-A), or Date Added via the dedicated sort menu.
  - **Grid & List View Switcher**: Seamlessly toggle between full-width vertical list rows and clean multi-column card grids.
  - **Category Filter Tabs**: Quick scrollable selector tabs for `All`, `Playlists`, `Albums`, `Artists`, and `Downloads`.
- **Speed Dial Section Header & 3-Way Layout Switcher**:
  - Added a dedicated **Speed Dial** section header with an instantaneous layout toggle button cycling through 3 distinct presentations:
    1. **2×3 Grid**: Elegant squircle cards with page dots and quick-return navigation.
    2. **3×3 Grid**: Compact YouTube Music speed dial grid (9 items per page).
    3. **1×4 List**: Horizontal swipeable columns of 4 tracks per column, matching the Recents layout.
- **"Roll a Dice" Discovery Tile & Theme Contrast**:
  - Transformed the discovery card into a dedicated **Roll a Dice** tile with a dice icon and high-contrast styling that dynamically adapts when white or light theme highlights are selected.
- **Enhanced Speed Dial Artwork Cutouts**:
  - Removed cluttering text badges in favor of distinct tactile artwork cutouts: circular avatars for Artists, stacked folder sleeves with micro-badges for Playlists, and vinyl jackets for Albums.
- **Context Menu "Pin to Library"**:
  - Clarified library pinning action to **Pin to Library** / **Unpin from Library** and elevated it immediately beneath "Pin to Speed Dial".
- **Liquid Glass on Account Switcher**:
  - Extended the tactile Liquid Glass blur and specular highlights to the Account Switcher popup dialog when Liquid Glass is enabled.
- **High-Contrast Mood Filter Chips**:
  - Dynamically flips selected chip text to high-contrast dark obsidian when using light or white highlights (such as Monochrome mode).

---

# ChordPlay v1.8.8

Welcome to ChordPlay v1.8.8! This update introduces a unified single-layer Account & Integrations hub, a revamped Miscellaneous section with live in-app update checking and upstream BitChord credit, a prominent golden accent for Dynamic Song Art, flexible playlist swipe actions, dedicated lyrics offset tuning in the music player, and taste-aware lucky discovery:

### What's New in v1.8.8:
- **Unified Single-Layer Account & Integrations Hub**:
  - Eliminated confusing nested sub-pages: Clicking either the top account profile banner or the "Account & integrations" category row in Settings directly opens one unified integrations screen.
  - Manage your YouTube Music account, switch profiles ("Listen as"), connect/disconnect Spotify, link Discord Rich Presence, monitor Listen Together party sessions, and configure ListenBrainz & Last.fm scrobbler settings—all in one place with zero nested layers.
- **Renamed to "Miscellaneous" & Live In-App Update Checker**:
  - Renamed the bottom settings section from "Software Update" to **Miscellaneous**.
  - Added an interactive **Check for updates** button inside the top ChordPlay card in Miscellaneous, displaying real-time checking status, live download progress percentage, and one-tap install actions.
  - Added an upstream project credit card linking to **BitChord** (`github.com/kushagrasinghx/BitChord`) under "Links & Community" recognizing the project's upstream foundations.
- **Featured Dynamic Song Art Theme (Golden Circle)**:
  - Positioned **Dynamic Song Art** directly beside our default **ChordPlay Crimson** in the Appearance color palette carousel.
  - Adorned with an eye-catching animated golden ring and gold accent typography so users can immediately discover the real-time adaptive artwork colorway.
  - Eliminated transient theme flashbangs: smoothly retains the previous song's color scheme during track transitions while new cover art decodes, strictly respecting light and dark mode settings.
- **Enhanced Swipe Gestures (Remove from Playlist & Open Menu)**:
  - Added **"Remove from Playlist"** as a swipe action for instantaneous playlist cleanup.
  - Added **"Open Menu"** as a swipe action to effortlessly pop up the 3-dot song options sheet with a single swipe gesture.
  - Configurable individually under **Settings → Appearance → Swipe Gestures** for Left and Right swipes.
- **Dedicated Player Lyrics Offset Control**:
  - Moved lyrics offset out of the congested 3-dot overflow menu into dedicated player controls.
  - **Long-Press on Player Lyrics Button**: Holding the lyrics button in the player control deck directly opens the Lyrics Offset tuning sheet.
  - **Quick Tune Button in Lyrics View**: When synced lyrics are open, a quick tuning button (`Tune`) appears right beside the font style and translation toggles.
- **Taste-Aware Lucky Draw Discovery Dice**:
  - Refactored the Speed Dial lucky draw engine to immediately harvest personalized seeds from your listening history, home shelves (Quick picks, Listen again, etc.), and library favorites with 0s latency.
- **Monochrome Theme**:
  - Minimalist pure obsidian black and crisp stark white palette added to predefined color schemes.
- **Fullscreen Lyrics & FastScroller Polish**:
  - Lifted fullscreen artwork mini lyrics comfortably above system gesture navigation bars.
  - Adjusted 3-dot menu padding and scroller touch boundaries in library lists to eliminate accidental gestures.

---

# ChordPlay v1.8.7

Welcome to ChordPlay v1.8.7! This release introduces flexible lyrics presentation styles, a 3-way search division, quick Speed Dial return navigation, and a true YouTube Music style Lucky Draw discovery dice engine:

### What's New in v1.8.7:
- **Fullscreen Artwork Lyrics Presentation Modes**:
  - Choose how lyrics display in fullscreen artwork/Canvas mode under **Settings → Synced Lyrics → Fullscreen Artwork Lyrics Style**:
    - **Floating Capsule**: Sleek, centered frosted glass pill above the song title with fluid width spring morphing.
    - **Main Player Strip**: Matches the main player deck layout, positioned below the song title and action icons with left alignment and a right chevron arrow (`>`).
    - **Hidden**: Option to hide lyrics completely for an uninterrupted visual stage.
- **Three-Way Search Separation (YouTube, Library & Local)**:
  - The search bar now features three dedicated tabs:
    - **YouTube**: Explore the complete online YouTube Music catalogue (tracks, artists, albums, community playlists).
    - **Library**: Search through your personal saved playlists, followed artists, saved albums, and library songs.
    - **Local**: Search exclusively through audio files stored on device storage in your Local Music folder.
- **Speed Dial Quick Return Navigation**:
  - When paging horizontally past Page 0 of the home Speed Dial, a sleek floating frosted glass back button appears on the left edge.
  - Tapping it smoothly springs back to Page 0 with a single tap, granting instant access to the Lucky Draw discovery button.
- **True YouTube Music "Lucky Draw / Dice" Engine**:
  - Completely re-engineered the Lucky Draw dice button into a true genre exploration engine.
  - Randomly selects from a curated matrix of 25+ diverse musical genres and styles (Synthwave, Neo-Soul, City Pop, Afrobeats, 90s Alternative Rock, Deep House, K-Pop, Lo-Fi, Nu-Metal, Jazz, Latin, and more) with infinite dynamic radio generation.
- **Android Target Polish**:
  - Cleaned up cross-platform host bindings and verified APK signing against the permanent repository keystore.

### Download Assets:
- `chordplay-v1.8.7-build33-devDebug-universal.apk` (and alias `chordplay-v1.8.7-build33-devDebug.apk`): Universal build compatible with all Android devices (`arm64-v8a`, `armeabi-v7a`, `x86_64`).
- `chordplay-v1.8.7-build33-devDebug-arm64.apk`: Optimized, lightweight build for modern 64-bit ARM devices.

---

# ChordPlay v1.8.6

Welcome to ChordPlay v1.8.6! This release focuses on stability, fluid micro-animations, fast library navigation, and seamless in-app updating:

### What's New in v1.8.6:
- **Startup Crash Resolution**:
  - Eliminated fatal `NullPointerException` on cold launch caused by coroutine flow initialization timing in `MainViewModel`.
- **Smooth Fullscreen Canvas Lyric Transitions**:
  - Replaced abrupt text swaps with fluid `AnimatedContent` featuring vertical slide (`slideInVertically` / `slideOutVertically`) and alpha cross-fading.
  - Added spring-physics `animateContentSize` to the floating capsule pill so its width morphs dynamically between short and long lines without jarring dimension snaps.
  - Keyed transitions by line index so repeating chorus lyrics always transition cleanly.
- **FastScroller Performance & Touch Precision**:
  - Re-engineered fast scroll thumb touch detection: touches outside the thumb pass through freely, eliminating touch-blocking on playlist 3-dots menus.
  - Throttled 60FPS scroll loop preventing reverse jumping or frame pacing stutter.
- **Library Search & Categorization**:
  - Search within the Library tab across songs, playlists, albums, and artists with real-time debounced queries and offline local media matching.
- **Library View Layout Toggle**:
  - Instant toggle between Grid and List views in the Library tab for playlists and albums.
- **Reliable Playlist Membership Detection**:
  - Integrated `PlaylistMembershipCache` so "Already in Playlist" indicators update instantaneously without duplicate entries or redundant network requests.
  - Playlists already containing the active song are automatically prioritized to the top of the "Add to Playlist" sheet.
- **Lyrics Typography & Frosted Glass Polish**:
  - Frosted glass design applied to lyrics styling controls.
  - Added full typography weight options (Medium, SemiBold, Bold, Heavy) with text alignment options.
- **Permanent Repository Keystore**:
  - Integrated permanent ChordPlay repository signing certificate ensuring all future APK releases update in-place with zero signature mismatches.

### Download Assets:
- `chordplay-v1.8.6-build32-devDebug-universal.apk` (and alias `chordplay-v1.8.6-build32-devDebug.apk`): Universal build compatible with all Android devices (`arm64-v8a`, `armeabi-v7a`, `x86_64`).
- `chordplay-v1.8.6-build32-devDebug-arm64.apk`: Optimized, lightweight build for modern 64-bit ARM devices.

---

# ChordPlay v1.8.5

Welcome to ChordPlay v1.8.5! This major release delivers the complete ChordPlay Evolution experience: content-aware Speed Dial visual differentiation, true Dynamic Song Art theming, iconic ChordPlay Crimson palette, tactile Vinyl Turntable player layout, true-to-life interactive settings previews, and rock-solid playlist sheet persistence.

### What's New in v1.8.5:
- **Intelligent Speed Dial Differentiation**:
  - **Content-Aware Visual Hierarchy**: Content types on the home Speed Dial are now instantly recognizable at a glance:
    - **Artists**: Circular avatar clipping with gold badge icon.
    - **Albums**: Dual-layered vinyl jacket presentation with vinyl disc peek and album badge.
    - **Playlists**: Multi-layered card stack shadow effect with playlist badge and track count.
    - **Songs**: Rounded squircle cover art with track badge.
  - **Clean Subtitles**: Redundant prefixes ("Artist • ", "Album • ", "Playlist • ") are automatically stripped for a clean, modern aesthetic.
  - **Instant Reactive Pin/Unpin**: Toggling "Pin to Speed Dial" / "Unpin from Speed Dial" in track and browse action sheets updates the menu instantaneously with zero lag.
- **Dynamic Theming Suite**:
  - **Dynamic Song Art (True Dynamic Theme)**: Dynamically derives vibrant dominant and glowing accent tones directly from the active song's album artwork, morphing the entire app's backdrop, buttons, and navigation bar in real time as tracks change.
  - **ChordPlay Crimson**: Iconic signature dark theme matching the ChordPlay brand icon (deep obsidian, vivid crimson ruby, and neon accent highlights).
- **Vinyl Turntable Player Layout**:
  - Authentic spinning vinyl record with micro-textured groove rings, spinning center label, and an animated tone-arm pickup that smoothly moves into place on play and lifts on pause.
- **True-to-Life Settings Live Previews**:
  - Appearance and Player settings previews completely rewritten to mirror actual in-app screens (blurred aura backdrop, lyrics teaser, capsule deck, 140K OPUS badge, and home dashboard).
- **Dynamic Context-Aware Home Greetings**:
  - Rotating greeting messages cycling smoothly on launch with user profile name injection.
- **Rock-Solid Playlist Sheet Persistence**:
  - Bottom sheet maintains full user-set height during keyboard interactions, preventing sheet collapse when filtering or naming playlists.
- **Audio Fidelity & Interaction Polish**:
  - Real-time 140K/160K OPUS stream indicators, micro-haptic ticks on transport controls, and perimeter progress glow rings.

### Download Assets:
- `chordplay-v1.8.5-build31-devDebug-universal.apk` (and alias `chordplay-v1.8.5-build31-devDebug.apk`): Universal build compatible with all Android ABIs (`arm64-v8a`, `armeabi-v7a`, `x86_64`).
- `chordplay-v1.8.5-build31-devDebug-arm64.apk`: Optimized, lightweight build for modern 64-bit ARM devices.

---

# ChordPlay v1.8.4

Welcome to ChordPlay v1.8.4! This release implements **Phase 4: MiniPlayer & Interaction Superpowers** of the ChordPlay Evolution Master Plan, introducing horizontal swipe gestures, perimeter progress ring animations, and rich haptic interaction feedback across transport controls and navigation.

### What's New in v1.8.4:
- **MiniPlayer Horizontal Swipe-to-Skip**: Smooth swipe-to-skip gestures directly on the floating MiniPlayer and Glass Nav Bar (drag left for next track, drag right for previous track) with responsive spring physics.
- **Dynamic Artwork Translation**: Album art translations dynamically track horizontal gesture offset during swipes with natural resistance and bounce-back physics.
- **Perimeter Progress Glow Ring**: Clockwise glowing perimeter path tracing the capsule boundary proportional to audio playback progress, themed dynamically with artwork palette accents and fallback to primary theme color.
- **Micro-Haptic Feedback**: Subtle, tactile `CLOCK_TICK` haptics on playback transport controls (Play/Pause, Skip), bottom navigation tab switching, and scrubber dragging.
- **Strict Backward Compatibility**: Selecting **Classic BitChord** style cleanly disables gesture offsets and glowing border rings, reverting immediately to the lightweight classic pill.

### Download Assets:
- `chordplay-v1.8.4-build30-devDebug-universal.apk` (and alias `chordplay-v1.8.4-build30-devDebug.apk`): Universal build for all Android ABIs (`arm64-v8a`, `armeabi-v7a`, `x86_64`).
- `chordplay-v1.8.4-build30-devDebug-arm64.apk`: Lightweight, optimized build for modern 64-bit ARM devices.

---

# ChordPlay v1.8.3

Welcome to ChordPlay v1.8.3! This release implements **Phase 2: The Player Screen Elevation** of the ChordPlay Evolution Master Plan, introducing an atmospheric audio stage with breathing ambient cover auras, frosted-glass capsule controls, and an instant quick action bar.

### What's New in v1.8.3:
- **Atmospheric Breathing Artwork Aura (`ChordPlayAmbientCover`)**: Gently blurred, rhythmic ambient pulse behind album artwork synchronized to playback cadence. Settles smoothly when paused.
- **Frosted Glass Capsule Transport Deck (`ChordPlayTransportDeck`)**: Tactile floating pill deck encasing Previous, elevated luminous Play/Pause (with drop shadow & press-scale physics), and Next controls.
- **Audio Fidelity Badge & Quick Action Row**: Live stream codec & resolution badge (e.g. `HI-RES LOSSLESS`, `LOSSLESS FLAC`, `256K OPUS`) with 1-tap deep link to audio pipeline specs, alongside 1-tap "Add to Playlist" and "More Options".
- **Player Layout & Aura Settings (`PlayerSection`)**: Choose between **Modern Ambient** and **Classic Clean** layouts, with an independent toggle for the breathing aura effect.
- **Live Interactive Player Preview**: Player settings card dynamically reflects layout mode, squircle corner curvature, and breathing aura pulses in real time.
- **100% Backward Compatibility Guard**: Selecting **Classic Clean** or **Classic BitChord** style immediately renders the original BitChord player layout untouched.

### Download Assets:
- `chordplay-v1.8.3-build29-devDebug-universal.apk` (and alias `chordplay-v1.8.3-build29-devDebug.apk`): Universal build for all Android ABIs (`arm64-v8a`, `armeabi-v7a`, `x86_64`).
- `chordplay-v1.8.3-build29-devDebug-arm64.apk`: Optimized for modern 64-bit devices.

---

# ChordPlay v1.8.2

Welcome to ChordPlay v1.8.2! This release introduces a comprehensive modular settings architecture, interactive live preview cards, user-customizable lyrics typography, out-of-the-box Last.fm scrobbling, and fast playlist search ergonomics.

### What's New:
- **Modular Settings Architecture**: Reorganized into clean sub-sections (Appearance & Look, Player & Artwork, Lyrics & Typography, Audio Quality & Engine, Storage & Data, Accounts & Integrations, About & Updates).
- **Live Interactive Preview Cards**: Pinned at the top of Appearance, Lyrics, and Player settings, updating in real time as you adjust themes, font styles, and layouts.
- **Custom Lyrics Typography**: Choose from built-in fonts (Poppins, Parkinsans, Serif, Sans, Monospace, Cursive) or upload custom TTF/OTF font files directly from device storage.
- **Full Last.fm Integration**: Native Last.fm scrobbling configured with direct authentication and scrobble tracking.
- **Instant Playlist Search & Caching**: Search through all your playlists with a dedicated search bar in the "Add to Playlist" sheet.
- **Two-Way Playlist Toggle**: Retap an existing playlist to uncheck and mark it for removal ("Will remove"), retap an unchecked playlist to mark for addition ("Will add"), with batch execution on clicking **Done**.
- **ChordPlay Playlist Badges**: Clear visual indicators distinguishing ChordPlay-created playlists from standard cloud playlists.
- **Smoother Navigation Transitions**: High-friction spring physics replaced with silky cubic-bezier easing curves.
- **Updated Branding**: Scaled vector logos across home header, status cards, and notification media styles.

### Download Assets:
- `chordplay-v1.8.2-build28-devDebug-universal.apk`: Universal APK compatible with all Android devices (`arm64-v8a`, `armeabi-v7a`, `x86_64`).
- `chordplay-v1.8.2-build28-devDebug-arm64.apk`: Lightweight, optimized build for modern 64-bit ARM smartphones.
