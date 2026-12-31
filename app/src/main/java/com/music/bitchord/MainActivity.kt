/*
 * Copyright (C) 2024-2026 Kushagra Singh and BitChord contributors <https://github.com/kushagrasinghx/BitChord>
 * Copyright (C) 2026 Shivanshu (code4nigel) <https://github.com/code4nigel/ChordPlay>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.music.bitchord

import android.Manifest
import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Rational
import android.view.View
import android.view.WindowManager
import com.music.bitchord.ui.player.AndroidPlayerHost
import com.music.bitchord.ui.player.PlayerPlatform
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.draw.shadow
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.focusGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SelectAll

import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.Upgrade
import com.music.bitchord.data.listentogether.ServerConnectionState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.music.bitchord.auth.DiscordLoginScreen
import com.music.bitchord.auth.SpotifyLoginScreen
import com.music.bitchord.auth.WebSessionMode
import com.music.bitchord.auth.YtMusicLoginScreen
import com.music.bitchord.data.AppUpdateChecker
import com.music.bitchord.data.LocalMediaRepository
import com.music.bitchord.data.listentogether.JamInviteLink
import com.music.bitchord.data.listentogether.ListenTogether
import com.music.bitchord.data.listentogether.partyQueueIndexOf
import com.music.bitchord.data.NerdStats
import com.music.bitchord.data.TrackLog
import com.music.bitchord.data.innertube.InnertubeParser
import com.music.bitchord.data.innertube.StreamResolver
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.isUnresolvedSpotify
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.model.UserPlaylist
import com.music.bitchord.data.model.EntityType
import com.music.bitchord.data.model.SearchHistoryEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.data.scrobbling.LastFM
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.DockStyle
import com.music.bitchord.data.settings.LibraryViewMode
import com.music.bitchord.data.settings.ThemeMode
import com.music.bitchord.ui.components.AddSongToPlaylistSheet
import com.music.bitchord.ui.components.AccountProfileSelector
import com.music.bitchord.data.spotify.CsvPlaylistParser
import com.music.bitchord.ui.components.CsvImportAlert
import com.music.bitchord.ui.components.CsvImportDraft
import com.music.bitchord.ui.components.SpotifyImportAlert
import com.music.bitchord.ui.screens.AccountAndScrobblingScreen
import com.music.bitchord.ui.screens.DiscordDialog
import com.music.bitchord.ui.screens.DiscordDialogHost
import com.music.bitchord.ui.screens.DiscordScreen
import com.music.bitchord.ui.screens.EqualizerScreen
import com.music.bitchord.ui.screens.HistoryScreen
import com.music.bitchord.ui.screens.LibraryReplayEntry
import com.music.bitchord.ui.screens.libraryDeviceItems
import com.music.bitchord.ui.screens.SPOTIFY_BROWSE_ID
import com.music.bitchord.ui.screens.libraryLinks
import com.music.bitchord.ui.screens.CACHE_FOLDER_BROWSE_ID
import com.music.bitchord.ui.screens.ON_DEVICE_BROWSE_ID
import com.music.bitchord.ui.screens.OnDevicePlaylistSource
import com.music.bitchord.ui.screens.OnDeviceSourceFilter
import com.music.bitchord.ui.screens.ListenTogetherScreen
import com.music.bitchord.ui.screens.PartyServerEditor
import com.music.bitchord.data.settings.NavPage
import com.music.bitchord.ui.components.artworkPageSurface
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import com.music.bitchord.ui.screens.SettingsDockingSearchField
import com.music.bitchord.ui.screens.SettingsScreen
import com.music.bitchord.ui.screens.SettingsSearchHostState
import com.music.bitchord.ui.screens.settings.SettingsSection
import com.music.bitchord.ui.screens.SourceEditorAlert
import com.music.bitchord.ui.screens.SourcesScreen
import com.music.bitchord.data.sources.TrackMatcher
import com.music.bitchord.ui.screens.SpotifyCanvasAuthScreen
import com.music.bitchord.ui.screens.SpotifyLibraryScreen
import com.music.bitchord.data.spotify.SPOTIFY_PAGE_PREFIX
import com.music.bitchord.playback.AudioCache
import com.music.bitchord.playback.AudioImportLink
import com.music.bitchord.playback.LinkRequest
import com.music.bitchord.playback.MusicLink
import com.music.bitchord.playback.OriginalVersion
import com.music.bitchord.playback.PlayerDeepLink
import com.music.bitchord.widget.SpeedDialTileKind
import com.music.bitchord.widget.SpeedDialWidget
import com.music.bitchord.playback.QueueBuilder
import com.music.bitchord.playback.QueueCoordinator
import com.music.bitchord.playback.QueueCoordinator.asQueueEntry
import com.music.bitchord.playback.QueueShuffle
import com.music.bitchord.playback.QueueSource
import com.music.bitchord.data.model.QueueTier
import com.music.bitchord.playback.autoplayEnabledFor
import com.music.bitchord.playback.autoplaySectionStart
import com.music.bitchord.playback.beginRadioQueue
import com.music.bitchord.playback.commitRadioQueue
import com.music.bitchord.playback.fromAutoplay
import com.music.bitchord.playback.hasYouTubeOriginal
import com.music.bitchord.playback.loadAutoplayTracks
import com.music.bitchord.playback.playLiveStations
import com.music.bitchord.playback.playSongs
import com.music.bitchord.playback.toMediaItem
import com.music.bitchord.playback.toSong
import com.music.bitchord.playback.toDirectYouTubeMediaItem
import com.music.bitchord.playback.toggleAutoplay
import com.music.bitchord.playback.toggleShuffle
import com.music.bitchord.playback.upgradeQuality
import com.music.bitchord.playback.revertToOriginal
import com.music.bitchord.playback.swapToVersion
import com.music.bitchord.playback.smart.VersionAudioAligner
import com.music.bitchord.download.DownloadSession
import com.music.bitchord.download.DownloadState
import com.music.bitchord.download.DownloadStore
import com.music.bitchord.download.MediaTagger
import com.music.bitchord.download.DownloadTarget
import com.music.bitchord.download.Downloads
import com.music.bitchord.download.PlaylistDownloadUpdate
import com.music.bitchord.download.isSyncableYouTubePlaylist
import com.music.bitchord.ui.components.BrowseActionsSheet
import com.music.bitchord.ui.components.BrowseTarget
import com.music.bitchord.ui.components.BulkAddProgressDialog
import com.music.bitchord.ui.BulkAddProgress
import com.music.bitchord.ui.components.AlertAction
import com.music.bitchord.ui.components.AlertRule
import com.music.bitchord.ui.components.ConfirmationAlert
import com.music.bitchord.ui.components.DownloadManagerSheet
import com.music.bitchord.ui.components.GlassAlert
import com.music.bitchord.ui.components.PlaylistPickerSheet
import com.music.bitchord.ui.components.QueuePlaylistSaveDialog
import com.music.bitchord.ui.components.ReorderPlaylistSheet
import com.music.bitchord.ui.components.LongPressOrigin
import com.music.bitchord.ui.components.MenuAnchor
import com.music.bitchord.ui.components.IosMenuPopover
import com.music.bitchord.ui.components.elasticMenuTouch
import com.music.bitchord.ui.components.iosMenuPanel
import com.music.bitchord.ui.components.backdrop.backdrops.SnapshotBackdrop
import com.music.bitchord.ui.theme.rememberArtworkPalette
import com.music.bitchord.ui.utils.containSheetGestures
import androidx.compose.ui.zIndex
import androidx.compose.ui.input.pointer.pointerInput
import com.music.bitchord.ui.components.DialToastHost
import com.music.bitchord.ui.components.DialToasts
import com.music.bitchord.ui.components.ToastGlyph
import com.music.bitchord.ui.components.SongActionsMenu
import com.music.bitchord.ui.components.SongActionsPresentation
import com.music.bitchord.ui.components.SongActionsSheet
import com.music.bitchord.ui.components.HeldContextMenu
import com.music.bitchord.ui.components.HeldItem
import androidx.media3.session.MediaController
import com.music.bitchord.playback.QualityUpgrade
import com.music.bitchord.playback.rememberMediaController
import com.music.bitchord.playback.rememberPlayerReads
import com.music.bitchord.playback.setQueueDragActive
import com.music.bitchord.ui.MainViewModel
import com.music.bitchord.ui.MainDialogsHost
import com.music.bitchord.ui.FrostedSortMenu
import com.music.bitchord.ui.LocalCarConnected
import com.music.bitchord.ui.SearchSource
import com.music.bitchord.ui.components.BottomFadeScrim
import com.music.bitchord.ui.onboarding.OnboardingState
import com.music.bitchord.ui.onboarding.SetupWizard
import com.music.bitchord.ui.components.FloatingBarsTapGuard
import com.music.bitchord.ui.components.BottomTab
import com.music.bitchord.ui.components.FLOATING_BAR_MAX_WIDTH
import com.music.bitchord.ui.components.FloatingBottomBar
import com.music.bitchord.ui.components.GlassNavBar
import com.music.bitchord.ui.components.floatingtabbar.rememberFloatingTabBarScrollConnection
import com.music.bitchord.ui.components.FrostedTopBar
import com.music.bitchord.ui.components.PillSegmentedControl
import com.music.bitchord.ui.components.GlassMotion
import com.music.bitchord.ui.components.LastfmLoginAlert
import com.music.bitchord.ui.components.LocalAppBackdrop
import com.music.bitchord.ui.components.LocalAppBackdropFrozen
import com.music.bitchord.ui.components.LocalAppHazeState
import com.music.bitchord.ui.components.LocalPageBackgroundBackdrop
import com.music.bitchord.ui.components.LocalFrostedGlassDensity
import com.music.bitchord.ui.components.LocalLiquidGlassEnabled
import com.music.bitchord.ui.components.LocalSurfaceStyle
import com.music.bitchord.ui.components.rememberEffectiveSurfaceStyle
import com.music.bitchord.ui.components.resolveEffectiveSurfaceStyle
import com.music.bitchord.data.settings.SurfaceStyle
import com.music.bitchord.ui.components.LocalPageActive
import com.music.bitchord.ui.components.backdrop.backdrops.LayerBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.layerBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.rememberLayerBackdrop
import com.music.bitchord.ui.components.isGlassSupported
import com.music.bitchord.data.sources.SourceConfig
import com.music.bitchord.data.sources.SourceKind
import com.music.bitchord.data.sources.SourceRegistry
import com.music.bitchord.ui.components.ListenBrainzTokenAlert
import com.music.bitchord.ui.components.MiniPlayer
import com.music.bitchord.ui.components.rememberRemoteArtworkUrl
import com.music.bitchord.ui.components.QueueActionNotice
import com.music.bitchord.ui.components.QueueActionNoticeHost
import com.music.bitchord.ui.components.TopBarAccountButton
import com.music.bitchord.ui.screens.SegmentedControl
import com.music.bitchord.ui.components.SearchField
import com.music.bitchord.sharedui.resources.Res as SharedRes
import com.music.bitchord.sharedui.resources.offline_search_hint
import com.music.bitchord.sharedui.resources.search_hint
import com.music.bitchord.sharedui.resources.search_library_hint
import com.music.bitchord.sharedui.resources.search_addons_hint
import com.music.bitchord.ui.components.TopBarDownloadButton
import com.music.bitchord.ui.components.optimizedHazeEffect
import com.music.bitchord.ui.components.topBarContentPadding
import com.music.bitchord.ui.components.AppLanguageDialog
import com.music.bitchord.ui.components.TranslationLanguageDialog
import com.music.bitchord.ui.components.LyricsSourcesDialog
import com.music.bitchord.ui.components.ServerEditorHost
import com.music.bitchord.ui.components.UpdateAvailableDialog
import com.music.bitchord.ui.components.YourSpaceCustomizeSheet
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import com.music.bitchord.ui.components.DiwaliCelebrationDialog
import com.music.bitchord.ui.utils.FestivalTheme
import com.music.bitchord.ui.components.WebDavConflictAlert
import com.music.bitchord.ui.components.FieldConfig
import com.music.bitchord.ui.icons.BitChordIcons
import androidx.media3.common.Player
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.ui.player.AudioImportSheet
import com.music.bitchord.ui.player.NowPlayingScreen
import com.music.bitchord.data.settings.LastPlayerScreen
import com.music.bitchord.ui.player.NowPlayingQueueTools
import com.music.bitchord.ui.player.PlayerDownloadUiState
import com.music.bitchord.ui.player.PlayerPanelHost
import com.music.bitchord.ui.player.rememberFullArtworkBlurImage
import com.music.bitchord.ui.player.FullArtworkBlurBackdrop
import com.music.bitchord.ui.player.PlayerSheetMotion
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.offset
import com.music.bitchord.ui.components.MiniPlayerPull
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.layout.onSizeChanged
import com.music.bitchord.ui.player.LocalPlayerDock
import com.music.bitchord.ui.player.PlayerDock
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.music.bitchord.ui.screens.assignDetailSongKeys
import com.music.bitchord.ui.screens.DetailScreen
import com.music.bitchord.ui.screens.ExploreScreen
import com.music.bitchord.ui.screens.LocalMusicScreen
import com.music.bitchord.ui.screens.HomeScreen
import com.music.bitchord.ui.screens.OfflineHomeScreen
import com.music.bitchord.ui.screens.buildOfflineSearchQueue
import com.music.bitchord.data.podcasts.PodcastsDial
import com.music.bitchord.ui.screens.settings.sections.HomeShelvesCustomizeSheet
import com.music.bitchord.ui.screens.settings.sections.PlayerCustomizeSheet
import com.music.bitchord.ui.screens.settings.sections.PodcastShelvesCustomizeSheet
import com.music.bitchord.data.model.DetailPage
import com.music.bitchord.ui.screens.LibraryFilter
import com.music.bitchord.ui.screens.LibraryGridPage
import com.music.bitchord.ui.screens.LibraryScreen
import com.music.bitchord.ui.screens.LibrarySortMenu
import com.music.bitchord.ui.screens.PlaylistSourceFilter
import com.music.bitchord.ui.screens.MelodySaveDialog
import com.music.bitchord.ui.screens.MelodyScreen
import com.music.bitchord.ui.screens.MoodGenrePlaylistsScreen
import com.music.bitchord.ui.screens.RadioScreen
import com.music.bitchord.ui.screens.SearchScreen
import com.music.bitchord.ui.screens.LiveStationsScreen
import com.music.bitchord.data.melody.MelodyMood
import com.music.bitchord.data.melody.MelodyRules
import com.music.bitchord.data.melody.MelodyStore
import com.music.bitchord.data.settings.AppDesignStyle
import com.music.bitchord.data.settings.LibrarySourceFilter
import com.music.bitchord.data.settings.SongSort
import com.music.bitchord.data.settings.SongSwipeAction
import com.music.bitchord.ui.components.HomeBrandLockupConfig
import com.music.bitchord.ui.components.LibrarySourceLockupConfig
import com.music.bitchord.ui.components.LibrarySourceSwitcher
import com.music.bitchord.ui.components.NewYearBanner
import com.music.bitchord.ui.components.WinterSnowOverlay
import com.music.bitchord.ui.components.topBarHeight
import com.music.bitchord.ui.player.rememberArtworkColors
import com.music.bitchord.ui.replay.ReplayScreen
import com.music.bitchord.ui.replay.cards
import com.music.bitchord.ui.replay.ReplayShareSheet
import com.music.bitchord.ui.replay.ReplayStories
import com.music.bitchord.ui.replay.ReplayStoryPage
import com.music.bitchord.ui.replay.rememberReplayState
import com.music.bitchord.ui.theme.BitChordTheme
import com.music.bitchord.ui.theme.LocalSeasonalTheme
import com.music.bitchord.ui.theme.SeasonalTheme
import com.music.bitchord.ui.theme.SeasonalThemeState
import com.music.bitchord.ui.theme.rememberArtworkPalette
import com.music.bitchord.data.canvas.AppleArtistArtRepository
import com.music.bitchord.data.canvas.keyColors
import com.music.bitchord.ui.theme.SystemBarIcons
import com.music.bitchord.ui.utils.rememberIosOverscrollFactory
import com.music.bitchord.ui.performance.applyPerformanceRefreshRate
import com.music.bitchord.ui.performance.resolvePerformanceRefreshRate
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.materials.HazeMaterials
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import java.util.Locale

/** A full first screen of a native YouTube Music radio before AutoPlay tops it up. */
/** How much of an artist page's header scrolls away before the top fade begins. */
private const val TOP_FADE_START = 0.55f

/** How much of the header's height the fade takes to reach full strength. */
private const val TOP_FADE_RAMP = 0.3f

private const val INITIAL_RADIO_TRACKS = 24

internal fun shouldSkipAfterDislike(
    previousStatus: LikeStatus,
    targetVideoId: String,
    currentVideoId: String?,
): Boolean = previousStatus != LikeStatus.DISLIKE && targetVideoId == currentVideoId


@Composable
private fun KeepScreenOnEffect(
    window: android.view.Window,
    interactionAtFlow: StateFlow<Long>,
    onResetInteraction: () -> Unit,
) {
    val keepScreenOn by AppSettings.keepScreenOn.collectAsStateWithLifecycle()
    val keepScreenOnDuration by AppSettings.keepScreenOnDuration.collectAsStateWithLifecycle()
    var isActivityResumed by remember { mutableStateOf(false) }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> {
                    isActivityResumed = true
                    onResetInteraction()
                }
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> isActivityResumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(keepScreenOn, keepScreenOnDuration, isActivityResumed) {
        if (!keepScreenOn || !isActivityResumed) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            return@LaunchedEffect
        }
        interactionAtFlow.collectLatest { interactedAt ->
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val timeoutMs = keepScreenOnDuration.durationMs
            if (timeoutMs != null) {
                val elapsed = (SystemClock.elapsedRealtime() - interactedAt).coerceAtLeast(0L)
                val remaining = (timeoutMs - elapsed).coerceAtLeast(0L)
                delay(remaining)
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }
}

class MainActivity : AppCompatActivity() {

    private val lastUserInteractionAt = MutableStateFlow(SystemClock.elapsedRealtime())

    override fun onUserInteraction() {
        super.onUserInteraction()
        lastUserInteractionAt.value = SystemClock.elapsedRealtime()
    }

    fun triggerPictureInPicture(): Boolean {
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return false
        val aspect = PlayerPlatform.host.musicVideoAspect.value.coerceIn(0.42f, 2.39f)
        val num = (aspect * 1000).toInt().coerceAtLeast(1)
        val den = 1000
        val rational = Rational(num, den)
        val params = PictureInPictureParams.Builder()
            .setAspectRatio(rational)
            .apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setAutoEnterEnabled(false)
                    setSeamlessResizeEnabled(true)
                }
            }
            .build()
        return runCatching { enterPictureInPictureMode(params) }.getOrDefault(false)
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        AndroidPlayerHost.setInPipMode(isInPictureInPictureMode)
    }

    override fun onDestroy() {
        super.onDestroy()
        AndroidPlayerHost.setInPipMode(false)
        AndroidPlayerHost.onEnterPip = null
        AndroidPlayerHost.pipSupportedProvider = null
    }

    private var handledNativeSplashTransition = false
    private val splashHydrationReady = java.util.concurrent.atomic.AtomicBoolean(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        if (savedInstanceState == null && !OnboardingState.shouldShow(this)) {
            val gateDeadlineMs = android.os.SystemClock.elapsedRealtime() + 350L
            splashScreen.setKeepOnScreenCondition {
                !splashHydrationReady.get() &&
                    android.os.SystemClock.elapsedRealtime() < gateDeadlineMs
            }
        } else {
            splashHydrationReady.set(true)
        }
        super.onCreate(savedInstanceState)
        handledNativeSplashTransition = attachLaunchSplashTransition(splashScreen, savedInstanceState)
        AndroidPlayerHost.setInPipMode(isInPictureInPictureMode)
        AndroidPlayerHost.pipSupportedProvider = {
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        }
        AndroidPlayerHost.onEnterPip = {
            triggerPictureInPicture()
        }
        enableEdgeToEdge()
        // Lock to high refresh rate (e.g. 120Hz) immediately at startup so the window
        // renders smoothly with zero display-mode switch stutter from the very first frame.
        val activityDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display
        } else {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay
        }
        window.applyPerformanceRefreshRate(
            display = activityDisplay,
            policy = AppSettings.performancePolicy.value.refreshRatePolicy,
            preferredRate = AppSettings.performanceRefreshRate.value,
        )
        // Before the composition, so a cold launch from a widget's artwork has
        // the request already standing by the time BitChordApp first reads it.
        PlayerDeepLink.consume(intent)
        SpeedDialWidget.consumeIntent(intent)
        JamInviteLink.consume(intent)
        // Likewise for a link tapped or shared from another app — see [MusicLink].
        val handledByMusicLink = MusicLink.consume(intent)
        if (!handledByMusicLink) {
            AudioImportLink.consume(this, intent)
        }
        setContent {
            val theme by AppSettings.themeMode.collectAsStateWithLifecycle()
            val performancePolicy by AppSettings.performancePolicy.collectAsStateWithLifecycle()
            val liquidGlassEnabled by AppSettings.liquidGlass.collectAsStateWithLifecycle()
            val surfaceStyle by AppSettings.surfaceStyle.collectAsStateWithLifecycle()
            val iosOverscrollFactory = rememberIosOverscrollFactory()
            val performanceRefreshRate by AppSettings.performanceRefreshRate.collectAsStateWithLifecycle()
            val displayDensityScale by AppSettings.displayDensityScale.collectAsStateWithLifecycle()
            KeepScreenOnEffect(
                window = window,
                interactionAtFlow = lastUserInteractionAt,
                onResetInteraction = { lastUserInteractionAt.value = SystemClock.elapsedRealtime() },
            )
            val composeView = LocalView.current
            LaunchedEffect(performancePolicy.refreshRatePolicy, performanceRefreshRate, composeView) {
                val currentDisplay = composeView.display ?: activityDisplay
                window.applyPerformanceRefreshRate(
                    display = currentDisplay,
                    policy = performancePolicy.refreshRatePolicy,
                    preferredRate = performanceRefreshRate,
                    targetView = composeView,
                )
            }
            val darkTheme = when (theme) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            BitChordTheme(darkTheme = darkTheme) {
                // The glass surfaces sample this layer, and a layer records only
                // what is drawn into it — which, for BitChord, is a page that
                // paints no background of its own. Everywhere a page is not
                // showing artwork the recording is transparent, so the glass had
                // nothing to blur there and you saw straight through it to the
                // sharp page underneath: album art came through the bar blurred
                // and text came through it untouched. The window's background is
                // the floor the pages have always been drawn against, so it is
                // laid down here too and the recording is opaque like the screen.
                val windowBackground = MaterialTheme.colorScheme.background
                val paintBackdrop: ContentDrawScope.() -> Unit = remember(windowBackground) {
                    {
                        drawRect(windowBackground)
                        drawContent()
                    }
                }
                val appBackdrop = rememberLayerBackdrop(onDraw = paintBackdrop)
                val currentDensity = LocalDensity.current
                val scaledDensity = remember(currentDensity, displayDensityScale) {
                    Density(
                        density = currentDensity.density * displayDensityScale,
                        fontScale = currentDensity.fontScale,
                    )
                }
                val liquidGlassIntensity by AppSettings.liquidGlassIntensity.collectAsStateWithLifecycle()
                val adaptiveBlurIntensity by AppSettings.adaptiveDockBlurIntensity.collectAsStateWithLifecycle()
                val reduceDynamicBlurRoot by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
                val effectiveSurfaceStyle = resolveEffectiveSurfaceStyle(
                    selected = surfaceStyle,
                    glassSupported = isGlassSupported(),
                    reduceDynamicBlur = reduceDynamicBlurRoot,
                )
                val seasonalTheme by SeasonalThemeState.current.collectAsStateWithLifecycle()
                val frostedGlassDensity = when (effectiveSurfaceStyle) {
                    SurfaceStyle.LIQUID_GLASS,
                    SurfaceStyle.OPTICAL_GLASS_V3,
                    -> (0.65f + 0.55f * liquidGlassIntensity).coerceIn(0.55f, 1.25f)
                    SurfaceStyle.FROST,
                    SurfaceStyle.OG_CHORDPLAY,
                    -> (0.78f + 0.40f * adaptiveBlurIntensity).coerceIn(0.65f, 1.18f)
                    SurfaceStyle.SOLID -> 1f
                }
                CompositionLocalProvider(
                    LocalDensity provides scaledDensity,
                    LocalOverscrollFactory provides iosOverscrollFactory,
                    LocalLiquidGlassEnabled provides effectiveSurfaceStyle.isLiquidLike,
                    LocalSurfaceStyle provides surfaceStyle,
                    LocalFrostedGlassDensity provides frostedGlassDensity,
                    LocalSeasonalTheme provides seasonalTheme,
                    LocalAppBackdrop provides appBackdrop,
                    LocalAppBackdropFrozen provides {
                        GlassMotion.sheet.frozen() || GlassMotion.nav.frozen() || GlassMotion.scroll.frozen()
                    },
                ) {
                // The window's width, measured rather than asked for.
                //
                // `Configuration.screenWidthDp` is the wrong question here: in a
                // freeform or desktop window it can report the display rather
                // than the window it is actually in, and it lands a beat late
                // when that window is dragged. The layout downstream splits in
                // two on the strength of this number and sizes both halves from
                // it, so a stale one is a player pane sized for a window that no
                // longer exists and a page squeezed to a sliver to pay for it.
                // A measured constraint cannot be stale — it is the very width
                // the split is about to be laid out in.
                val onboardingReplay by OnboardingState.replay.collectAsStateWithLifecycle()
                var showOnboarding by rememberSaveable {
                    mutableStateOf(OnboardingState.shouldShow(this@MainActivity))
                }
                var onboardingReveal by remember { mutableFloatStateOf(0f) }
                var launchAnimDone by rememberSaveable {
                    mutableStateOf(handledNativeSplashTransition || savedInstanceState != null)
                }
                LaunchedEffect(Unit) {
                    androidx.compose.runtime.withFrameNanos { }
                    splashHydrationReady.set(true)
                }
                LaunchedEffect(Unit) {
                    androidx.compose.runtime.withFrameNanos { }
                    if (com.music.bitchord.ui.launch.LaunchRevealState.irisSettled.value) {
                        launchAnimDone = true
                        return@LaunchedEffect
                    }
                    kotlinx.coroutines.delay(
                        com.music.bitchord.ui.launch.ChordPlayLaunchTimings.SPLASH_EXIT_CALLBACK_TIMEOUT_MS,
                    )
                    if (!com.music.bitchord.ui.launch.LaunchRevealState.splashExitStarted.value) {
                        com.music.bitchord.ui.launch.LaunchRevealState.settleIfUnsettled()
                        launchAnimDone = true
                        return@LaunchedEffect
                    }
                    val remaining = com.music.bitchord.ui.launch.ChordPlayLaunchTimings.LAUNCH_REVEAL_FAILSAFE_MS -
                        com.music.bitchord.ui.launch.ChordPlayLaunchTimings.SPLASH_EXIT_CALLBACK_TIMEOUT_MS
                    if (remaining > 0L) {
                        kotlinx.coroutines.delay(remaining)
                    }
                    com.music.bitchord.ui.launch.LaunchRevealState.settleIfUnsettled()
                    launchAnimDone = true
                }
                LaunchedEffect(showOnboarding) {
                    if (showOnboarding) {
                        com.music.bitchord.ui.launch.LaunchRevealState.markIrisSettled()
                        launchAnimDone = true
                    }
                }
                LaunchedEffect(onboardingReplay) {
                    if (onboardingReplay) {
                        OnboardingState.replayHandled()
                        showOnboarding = true
                    }
                }
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val windowWidth = maxWidth
                    val windowHeight = maxHeight
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val p = onboardingReveal
                                val scale = 1f - 0.06f * p
                                scaleX = scale
                                scaleY = scale
                                translationY = -size.height * 0.02f * p
                                clip = p > 0f
                                shape = RoundedCornerShape((30f * p).dp)
                            },
                    ) {
                        BitChordApp(
                            darkTheme = darkTheme,
                            windowWidth = windowWidth,
                            windowHeight = windowHeight,
                            appBackdrop = appBackdrop,
                        )
                    }
                    if (showOnboarding) {
                        SetupWizard(
                            onFinished = { showOnboarding = false },
                            onReveal = { onboardingReveal = it },
                        )
                    } else if (!launchAnimDone) {
                        com.music.bitchord.ui.components.ChordPlayLaunchOverlay(
                            onFinished = { launchAnimDone = true },
                        )
                    }
                }
                }
            }
        }
    }

    private fun attachLaunchSplashTransition(
        splashScreen: androidx.core.splashscreen.SplashScreen,
        savedInstanceState: Bundle?,
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return false
        }
        if (savedInstanceState != null) {
            com.music.bitchord.ui.launch.LaunchRevealState.markIrisSettled()
            return true
        }
        val showOnboarding = OnboardingState.shouldShow(this)
        val reducedMotion = AppSettings.reduceAnimation.value ||
            AppSettings.disableInfiniteLoops.value ||
            !android.animation.ValueAnimator.areAnimatorsEnabled()
        val nativeIrisEligible = !showOnboarding && !reducedMotion

        splashScreen.setOnExitAnimationListener { splashProvider ->
            com.music.bitchord.ui.launch.LaunchRevealState.markSplashExitStarted()
            val decor = window.decorView as? android.view.ViewGroup
            if (decor == null || !nativeIrisEligible) {
                splashProvider.view.animate()
                    .alpha(0f)
                    .setDuration(com.music.bitchord.ui.launch.ChordPlayLaunchTimings.REDUCED_FADE_MS)
                    .withEndAction {
                        splashProvider.remove()
                        com.music.bitchord.ui.launch.LaunchRevealState.markIrisSettled()
                    }
                    .start()
            } else {
                val (primary, secondary) = com.music.bitchord.ui.launch.resolveLaunchAuroraColors(this)
                com.music.bitchord.ui.launch.ChordPlayLaunchIris(this, primary, secondary).runOver(
                    root = decor,
                    iconView = runCatching { splashProvider.iconView }.getOrNull(),
                    onCovered = { splashProvider.remove() },
                    onSettled = { com.music.bitchord.ui.launch.LaunchRevealState.markIrisSettled() },
                )
            }
        }
        return true
    }

    private fun applyPerformanceMode(enabled: Boolean, refreshRate: Int, composeView: View) {
        window.applyPerformanceRefreshRate(
            display = composeView.display,
            enabled = enabled,
            preferredRate = refreshRate,
            targetView = composeView,
        )
    }

    /**
     * The other half of the relay. This activity is `singleTask`, so once it is
     * running a second tap on the widget does not rebuild anything — it arrives
     * here, and [onCreate] never runs again.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Replaces what getIntent() returns, so the extra this consumes is the
        // one that just arrived and not the one the task was started with.
        setIntent(intent)
        PlayerDeepLink.consume(intent)
        SpeedDialWidget.consumeIntent(intent)
        JamInviteLink.consume(intent)
        val handledByMusicLink = MusicLink.consume(intent)
        if (!handledByMusicLink) {
            AudioImportLink.consume(this, intent)
        }
    }
}

private fun buildAudioVersionToggle(
    song: Song,
    hasAlternateVersion: Boolean,
    switchingAudioVersion: Boolean,
    versionAlignmentInProgress: Boolean,
    pendingVersionTargetIsVideo: Boolean?,
    optimisticVersionSong: Song?,
    convertedFromVideo: Song?,
    convertedFromAudio: Song?,
    convertedAudioId: String?,
    convertedVideoId: String?,
    keepVideoId: String?,
    currentMediaId: String?,
    hasController: Boolean,
    scope: kotlinx.coroutines.CoroutineScope,
    onSetPendingTarget: (Boolean?) -> Unit,
    onSetKeepVideoId: (String?) -> Unit,
    onSetConvertedFromVideo: (Song?) -> Unit,
    onSetConvertedAudioId: (String?) -> Unit,
    onSetConvertedFromAudio: (Song?) -> Unit,
    onSetConvertedVideoId: (String?) -> Unit,
    onSetOptimisticVersionSong: (Song?) -> Unit,
    onSwapToVersion: (Song) -> Unit,
    onSwitchToMusicOnly: suspend (Song) -> Unit,
    onSwitchToVideo: suspend (Song) -> Unit,
): Pair<Boolean, (() -> Unit)?> {
    val versionEffectiveSong = optimisticVersionSong?.takeIf {
        it.videoId == convertedAudioId || it.videoId == convertedVideoId || it.videoId == keepVideoId ||
            it.videoId == YtMusicRepository.cachedAudioVersion(song.videoId)?.videoId ||
            it.videoId == YtMusicRepository.cachedVideoVersion(song.videoId)?.videoId
    } ?: song
    fun versionAlignmentPending(targetId: String): Boolean =
        AppSettings.smartVersionAlignment.value &&
            VersionAudioAligner.getCachedOffsetMs(song.videoId, targetId) == null
    val versionSwitchBusy = switchingAudioVersion || versionAlignmentInProgress
    val isAudio = when {
        pendingVersionTargetIsVideo != null -> !pendingVersionTargetIsVideo
        optimisticVersionSong != null -> !optimisticVersionSong.isVideo
        else -> !song.isVideo && convertedVideoId != song.videoId
    }
    val toggle: (() -> Unit)? = if (hasAlternateVersion &&
        (currentMediaId == song.videoId || versionSwitchBusy)
    ) {
        {
            if (!versionSwitchBusy) {
                onSetPendingTarget(isAudio)
                when {
                    !hasController -> onSetPendingTarget(null)
                    convertedFromVideo != null && (
                        convertedAudioId == song.videoId ||
                            convertedAudioId == versionEffectiveSong.videoId ||
                            convertedAudioId == optimisticVersionSong?.videoId
                        ) -> {
                        val original = convertedFromVideo
                        onSetKeepVideoId(original.videoId)
                        com.music.bitchord.ui.player.MusicVideoEngine.setExplicitVideoOverride(original.videoId)
                        onSetConvertedFromVideo(null)
                        onSetConvertedAudioId(null)
                        if (!versionAlignmentPending(original.videoId)) onSetOptimisticVersionSong(original)
                        onSwapToVersion(original)
                    }
                    convertedFromAudio != null && (
                        convertedVideoId == song.videoId ||
                            convertedVideoId == versionEffectiveSong.videoId ||
                            convertedVideoId == optimisticVersionSong?.videoId
                        ) -> {
                        val originalAudio = convertedFromAudio
                        onSetKeepVideoId(null)
                        com.music.bitchord.ui.player.MusicVideoEngine.setExplicitVideoOverride(null)
                        onSetConvertedFromAudio(null)
                        onSetConvertedVideoId(null)
                        if (!versionAlignmentPending(originalAudio.videoId)) onSetOptimisticVersionSong(originalAudio)
                        onSwapToVersion(originalAudio)
                    }
                    versionEffectiveSong.isVideo || song.isVideo -> {
                        val cached = YtMusicRepository.cachedAudioVersion(song.videoId)
                            ?: YtMusicRepository.cachedAudioVersion(versionEffectiveSong.videoId)
                        if (cached != null && cached.videoId != song.videoId &&
                            !versionAlignmentPending(cached.videoId)
                        ) {
                            onSetKeepVideoId(null)
                            com.music.bitchord.ui.player.MusicVideoEngine.setExplicitVideoOverride(null)
                            onSetOptimisticVersionSong(
                                cached.copy(
                                    isVideoOrigin = true,
                                    queueTier = song.queueTier,
                                    queueEntryId = song.queueEntryId,
                                    radioName = song.radioName,
                                    playbackSource = song.playbackSource,
                                    playbackSourceType = song.playbackSourceType,
                                    playbackSourceId = song.playbackSourceId,
                                ),
                            )
                        }
                        scope.launch { onSwitchToMusicOnly(song) }
                    }
                    else -> {
                        val cached = YtMusicRepository.cachedVideoVersion(song.videoId)
                            ?: YtMusicRepository.cachedVideoVersion(versionEffectiveSong.videoId)
                        if (cached != null && cached.videoId != song.videoId &&
                            !versionAlignmentPending(cached.videoId)
                        ) {
                            onSetKeepVideoId(cached.videoId)
                            com.music.bitchord.ui.player.MusicVideoEngine.setExplicitVideoOverride(cached.videoId)
                            onSetOptimisticVersionSong(
                                cached.copy(
                                    queueTier = song.queueTier,
                                    queueEntryId = song.queueEntryId,
                                    radioName = song.radioName,
                                    playbackSource = song.playbackSource,
                                    playbackSourceType = song.playbackSourceType,
                                    playbackSourceId = song.playbackSourceId,
                                ),
                            )
                        }
                        scope.launch { onSwitchToVideo(song) }
                    }
                }
            }
        }
    } else {
        null
    }
    return isAudio to toggle
}

@Stable
private class BitChordTransientUiState {
    var showSpotifyCanvasAuth by mutableStateOf(false)
    var editingSource by mutableStateOf<SourceConfig?>(null)
    var confirmJioSaavn by mutableStateOf(false)
    var editingPartyServer by mutableStateOf(false)
    var editingSignatureApi by mutableStateOf(false)
    var showHistory by mutableStateOf(false)
    var showMelodySave by mutableStateOf(false)
    var melodySaveName by mutableStateOf("My Melody")
    var savedLibraryDetailStack by mutableStateOf<List<DetailPage>>(emptyList())
    var savedLibraryShowAll by mutableStateOf<HomeShelf?>(null)
    var librarySortMenuOpen by mutableStateOf(false)
    var showLyricsSources by mutableStateOf(false)
    var showAppLanguage by mutableStateOf(false)
    var showTranslationLanguage by mutableStateOf(false)
    var showAccountSelector by mutableStateOf(false)
    var showListenBrainzLogin by mutableStateOf(false)
    var showLastfmLogin by mutableStateOf(false)
    var showWebDavEditor by mutableStateOf(false)
    var showSmbEditor by mutableStateOf(false)
    var showDownloadManager by mutableStateOf(false)
    var showDiscord by mutableStateOf(false)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BitChordApp(
    darkTheme: Boolean,
    /** The width of the window this is laid out in — see the call site. */
    windowWidth: Dp,
    /**
     * The window's height, measured the same way and for the same reason as
     * [windowWidth] — and needed alongside it for exactly one thing: telling
     * a portrait window apart from a landscape one. Width alone can't; a
     * big tablet's portrait width comfortably clears a phone's landscape
     * width, so the two-column player (see [landscapePlayerAvailable])
     * would fire in portrait too if it only ever asked about width.
     */
    windowHeight: Dp,
    appBackdrop: LayerBackdrop,
    viewModel: MainViewModel = viewModel(),
) {
    val context = LocalContext.current
    var hasStoragePermission by remember {
        mutableStateOf(LocalMediaRepository.hasStoragePermission(context))
    }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> {
                    viewModel.checkLocaleChange()
                    viewModel.playlistDownloadSync.setForeground(true)
                    val granted = LocalMediaRepository.hasStoragePermission(context)
                    if (granted && !hasStoragePermission) {
                        hasStoragePermission = true
                        viewModel.reloadLocalDetail(ON_DEVICE_BROWSE_ID)
                        viewModel.reloadLocalDetail("local:all")
                        viewModel.reloadLocalDetail("local:downloads")
                        viewModel.loadLibrarySongs()
                        viewModel.refreshOfflineHome()
                    } else {
                        hasStoragePermission = granted
                        if (AppSettings.offlineMode.value) {
                            viewModel.refreshOfflineHome()
                        }
                    }
                }
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> viewModel.playlistDownloadSync.setForeground(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.playlistDownloadSync.setForeground(false)
        }
    }
    val clipboard = LocalClipboardManager.current
    val hazeState = remember { HazeState() }
    // Recording the backdrop layer costs a draw pass, so it only runs when a
    // liquid-glass surface (the nav bar or artwork-page back button) can sample it.
    val isCarConnected by com.music.bitchord.playback.PlaybackService.isCarConnected.collectAsStateWithLifecycle()
    val isCarMode = isCarConnected || (context.getSystemService(android.content.Context.UI_MODE_SERVICE) as? android.app.UiModeManager)?.currentModeType == android.content.res.Configuration.UI_MODE_TYPE_CAR
    val dockStyle by AppSettings.dockStyle.collectAsStateWithLifecycle()
    val useIntegratedDock = dockStyle != DockStyle.NORMAL
    val effectiveSurfaceStyle = rememberEffectiveSurfaceStyle()
    val glassActive = effectiveSurfaceStyle.isLiquidLike
    // "Reduce dynamic blur" keeps the glass bar's *shape* — the folding
    // now-playing-and-tabs component is a layout, not an effect, and dropping
    // back to the two stacked bars would be answering a question about material
    // with a different screen. What it drops is the sampling: the surfaces fill
    // solid (see [Modifier.liquidGlass]) and the whole-page layer recording
    // below goes with them, which is the part that costs a draw pass.
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val glassSamplesBackdrop = glassActive && !reduceDynamicBlur
    // What folds [GlassNavBar] between its expanded and inline shapes. Held here
    // rather than inside the bar because the page's scroll is what drives it,
    // and the page is a sibling of the bar rather than a child.
    val navBarScroll = rememberFloatingTabBarScrollConnection()
    val navTabConfig by AppSettings.navTabs.collectAsStateWithLifecycle()
    val barPages = remember(navTabConfig) {
        AppSettings.visibleNavPages(navTabConfig).map { page ->
            when (page) {
                NavPage.HOME -> TAB_HOME
                NavPage.RADIO -> TAB_RADIO
                NavPage.LIBRARY -> TAB_LIBRARY
                NavPage.PODCASTS -> TAB_PODCASTS
                NavPage.SEARCH -> TAB_SEARCH
            }
        }
    }
    val startTab = if (TAB_HOME in barPages) TAB_HOME else barPages.first()
    var selectedTab by rememberSaveable { mutableIntStateOf(startTab) }
    val selectedBarIndex = barPages.indexOf(selectedTab).coerceAtLeast(0)
    LaunchedEffect(barPages) {
        if (selectedTab !in barPages) {
            selectedTab = barPages.first()
        }
    }
    val settingsSearchHost = remember { SettingsSearchHostState() }
    /**
     * Whether the player's sheet is up. The player is always a full-screen
     * take-over raised over the page, on every window size — the library
     * stays full-screen behind a mini player rather than losing a lane to a
     * permanent pane.
     */
    var showNowPlaying by remember { mutableStateOf(false) }
    var openPlayAlongNonce by remember { mutableIntStateOf(0) }
    var openCommentsNonce by remember { mutableIntStateOf(0) }
    var queueSaveOpen by rememberSaveable { mutableStateOf(false) }
    // Where the two ends of opening and closing the player meet: the mini
    // player's cover reports itself here, the sheet its offset, and the player
    // flies its artwork between them — see [PlayerDock].
    val playerDock = remember { PlayerDock() }
    // Who moves the player sheet when the app does rather than M3: a tap's
    // open, the pull up from the mini player, and every close — see
    // [PlayerSheetMotion].
    val playerSheetScope = rememberCoroutineScope()
    val playerSheetMotion = remember {
        PlayerSheetMotion(
            scope = playerSheetScope,
            dock = playerDock,
            shown = { showNowPlaying },
            setShown = { showNowPlaying = it },
        )
    }
    playerSheetMotion.windowInfo = LocalWindowInfo.current
    // "Reduce animation" keeps the player as it always was: M3's own slide up
    // and down, its own scrim and window animations, no pull from the mini
    // player and no artwork flying between the two. Everything below that
    // takes part in the docking asks for [activeDock] / this, never for the
    // dock or the motion directly.
    val reducePlayerMotion by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val miniplayerAnimationSpeed by AppSettings.miniplayerAnimationSpeed.collectAsStateWithLifecycle()
    val activeDock = playerDock.takeIf { !reducePlayerMotion }
    playerSheetMotion.animationSpeed = miniplayerAnimationSpeed
    playerSheetMotion.flingVelocity = with(LocalDensity.current) { PLAYER_PULL_FLING_VELOCITY.toPx() }
    playerSheetMotion.dismissDistancePx = with(LocalDensity.current) { PLAYER_PULL_DISMISS_DISTANCE.toPx() }
    // How the app takes the player down, whatever for: a back press, or a page
    // opened from inside it. Set straight to false, the sheet left in one frame
    // on its window's own exit animation — the old fast drop, with a copy of the
    // artwork slipping down out of the mini player's cover after it.
    val dismissPlayer: () -> Unit = {
        queueSaveOpen = false
        if (reducePlayerMotion) showNowPlaying = false else playerSheetMotion.close()
    }
    // The far end of the relay from a widget's artwork. Cleared here rather than
    // where it was set, so the request is spent by being served — see
    // [PlayerDeepLink.handled]. The sheet itself is gated on there being a track,
    // so on a cold launch this simply arms it and it opens as the controller
    // connects.
    val openPlayerRequested by PlayerDeepLink.pending.collectAsStateWithLifecycle()
    LaunchedEffect(openPlayerRequested) {
        if (openPlayerRequested) {
            showNowPlaying = true
            PlayerDeepLink.handled()
        }
    }
    /**
     * What the in-app browser is open for, or null while it is closed —
     * signing in, or picking a channel in YouTube Music's own Accounts list.
     */
    var webSession by remember { mutableStateOf<WebSessionMode?>(null) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    // Replay: the page, the stories over it, and the share sheet over those.
    // Three states rather than one enum because they stack — the stories are
    // opened from the page and the share sheet from either, and closing one
    // has to reveal what it was opened from.
    var showReplay by rememberSaveable { mutableStateOf(false) }
    // Library cards use the same Replay page as every other entry point, but
    // category cards ask it to start at their matching ranked section.
    var replayLandingPage by rememberSaveable { mutableStateOf(ReplayStoryPage.INTRO) }
    var replayStory by rememberSaveable { mutableStateOf<ReplayStoryPage?>(null) }
    var showReplayShare by rememberSaveable { mutableStateOf(false) }
    /** Which story card the share sheet is for, or null for the whole Replay. */
    var replaySharePage by rememberSaveable { mutableStateOf<ReplayStoryPage?>(null) }
    var yearStoryOpen by rememberSaveable { mutableStateOf(false) }
    // Track which sub-screen was opened from Settings so AnimatedContent keeps
    // SettingsSheet mounted underneath and back navigation restores scroll.
    // null = no sub-screen overlay; non-null = that key is rendered as overlay.
    var settingsSubScreen by rememberSaveable { mutableStateOf<String?>(null) }
    var currentSettingsSection by rememberSaveable { mutableStateOf<SettingsSection?>(null) }
    val driveAlerts = remember { com.music.bitchord.ui.screens.DriveBackupAlerts() }
    var showAccountScrobbling by rememberSaveable { mutableStateOf(false) }
    var showSources by rememberSaveable { mutableStateOf(false) }
    var showListenTogether by rememberSaveable { mutableStateOf(false) }
    var showEqualizer by rememberSaveable { mutableStateOf(false) }
    val transientUi = remember { BitChordTransientUiState() }

    // Hosted here rather than inside SourcesScreen so its frosted card has
    // something to blur: that screen is drawn inside the `hazeSource` subtree,
    // and a haze effect sampling the layer it is itself part of renders with no
    // background at all. Hosting it here also puts the scrim over the tab bar
    // and the mini player, like every other alert in the app.
    var showMelody by rememberSaveable { mutableStateOf(false) }
    var showYourSpaceCustomize by rememberSaveable { mutableStateOf(false) }
    var showGenres by rememberSaveable { mutableStateOf(false) }
    var showAllLiveStations by rememberSaveable { mutableStateOf(false) }
    // A Library shelf's "Show all" — the shelf it was opened from, so its own
    // cards can be laid out again as a full-screen grid. See [LibraryGridPage].
    var libraryShowAll by remember { mutableStateOf<HomeShelf?>(null) }
    var librarySelectedFilter by rememberSaveable { mutableStateOf(LibraryFilter.ALL) }
    var libraryPlaylistSourceFilter by rememberSaveable { mutableStateOf(PlaylistSourceFilter.ALL) }
    var librarySearchQuery by rememberSaveable { mutableStateOf("") }
    var librarySearchExpanded by rememberSaveable { mutableStateOf(false) }
    var detailActiveShelf by remember { mutableStateOf<HomeShelf?>(null) }
    /**
     * Whether the download manager is open.
     *
     * Not [rememberSaveable]: the list behind it does not survive the process
     * either (see [com.music.bitchord.download.DownloadSession]), and a sheet
     * restored over an empty one would be a manager with nothing to manage.
     */
    // Discord Rich Presence: its own page under Account & integrations, its own
    // full-screen sign-in, and one slot for whichever of its alerts is open.
    // The alerts live out here rather than on the page because their scrim has
    // to cover the tab bar and mini player, which are drawn after it.
    var showSpotify by remember { mutableStateOf(false) }
    var showDiscordLogin by remember { mutableStateOf(false) }
    var showSpotifyLogin by remember { mutableStateOf(false) }
    var discordDialog by remember { mutableStateOf<DiscordDialog?>(null) }
    var songActions by remember { mutableStateOf<Song?>(null) }
    var playlistSongMenu by remember { mutableStateOf<PlaylistTrackTarget?>(null) }
    var confirmPlaylistRemoval by remember { mutableStateOf<PlaylistTrackTarget?>(null) }
    var detailSelectionMode by remember { mutableStateOf(false) }
    var selectedDetailSongs by remember { mutableStateOf<Map<String, Song>>(emptyMap()) }
    var visibleDetailSelectionItems by remember { mutableStateOf<List<Pair<String, Song>>>(emptyList()) }
    var confirmBulkPlaylistRemoval by remember { mutableStateOf<Pair<String, List<Song>>?>(null) }
    var showLyricsOffset by remember { mutableStateOf(false) }
    /**
     * Whether the track menu that is up was opened from the player.
     *
     * Its copy of the menu carries rows nothing else offers — a sleep timer,
     * the track log, share — and until now "opened from the player" and "the
     * player is on screen" were the same sentence, because the player was a
     * sheet and nothing else could be up behind it. On a tablet the player is
     * never *the* thing on screen: it is always beside whatever is, so the
     * question has to be answered by whoever opened the menu.
     */
    var menuFromPlayer by remember { mutableStateOf(false) }
    /**
     * The row or card that was held to open the track menu, or null when it
     * was opened any other way. Non-null lifts that item into
     * [HeldContextMenu]; null keeps the bottom sheet — which is what the ⋮ on
     * the very same row still opens.
     */
    var songMenuOrigin by remember { mutableStateOf<HeldItem?>(null) }
    var songMenuAnchor by remember { mutableStateOf<Rect?>(null) }
    /** Holding a row anywhere but the player — the menu without the player's rows. */
    val openSongMenu: (Song) -> Unit = { song ->
        playlistSongMenu = null
        menuFromPlayer = false
        songMenuOrigin = LongPressOrigin.consume()
        songMenuAnchor = MenuAnchor.consume()
        songActions = song
    }
    // Whether the player's album/artist lookup (below, for the current track)
    // is still in flight — read by the long-press sheet so it can show a
    // loading row instead of the two just being absent while it waits.
    var linksLoading by remember { mutableStateOf(false) }
    var menuLinksLoading by remember { mutableStateOf(false) }
    // Which track the playlist picker is adding, or null when it's closed.
    // Separate from [songActions] so the menu can close behind it — the picker
    // is the next step, not a second sheet stacked on the first.
    var playlistTarget by remember { mutableStateOf<Song?>(null) }
    var shareSongTarget by remember { mutableStateOf<Song?>(null) }
    var collectionPlaylistTarget by remember { mutableStateOf<CollectionPlaylistTarget?>(null) }
    var bulkAddProgress by remember { mutableStateOf<BulkAddProgress?>(null) }
    // The picker opened from the Library tab, where there is no track and
    // creating the playlist is the whole errand.
    var creatingPlaylist by remember { mutableStateOf(false) }
    var showSpotifyImportDialog by remember { mutableStateOf(false) }
    var csvImportDraft by remember { mutableStateOf<CsvImportDraft?>(null) }
    // Which album or playlist the collection menu is open on, or null when it
    // is shut. One slot for every surface that can open it — the shelves on
    // three tabs, the search rows, the artist page's carousels, the release
    // page's own overflow — because only one of them can be held at a time.
    var browseActions by remember { mutableStateOf<BrowseTarget?>(null) }
    var addSongsPlaylistId by rememberSaveable { mutableStateOf<String?>(null) }
    /** The card held to open [browseActions] — see [songMenuOrigin]. */
    var browseMenuOrigin by remember { mutableStateOf<HeldItem?>(null) }
    /** Rename asked for from the popup, which hands it on to the sheet's form. */
    var browseRenameInSheet by remember { mutableStateOf(false) }
    /** The playlist being rearranged, or null when the reorder sheet is shut. */
    var reorderTarget by remember { mutableStateOf<UserPlaylist?>(null) }
    /** Its entries as YouTube has them now — fetched fresh when the sheet opens. */
    var reorderEntries by remember { mutableStateOf<UiState<List<Song>>>(UiState.Loading) }
    var reorderSaving by remember { mutableStateOf(false) }
    /** Holding an album or playlist: the popup when it was a hold, else the sheet. */
    val openBrowseMenu: (BrowseTarget) -> Unit = { target ->
        browseMenuOrigin = LongPressOrigin.consume()
        browseRenameInSheet = false
        browseActions = target
    }
    var showHomeCustomizeSheet by rememberSaveable { mutableStateOf(false) }
    var showPlayerCardsCustomizeDialog by rememberSaveable { mutableStateOf(false) }
    var showPodcastCustomizeSheet by rememberSaveable { mutableStateOf(false) }
    val autoplay by AppSettings.autoplay.collectAsStateWithLifecycle()
    val homeShelfTitles by viewModel.homeShelfTitles.collectAsStateWithLifecycle()
    val libraryReplayVisible by AppSettings.libraryReplayVisible.collectAsStateWithLifecycle()
    val partyState by ListenTogether.state.collectAsStateWithLifecycle()
    // The same answer the playback service acts on, rather than a second one
    // derived here — see [autoplayEnabledFor]. Drawing the local preference in
    // a party made the toggle lie in both directions: a listener whose own
    // switch was on sat under "AutoPlay on" in a party that had it off, got no
    // suggestions, and pressing the button appeared to do nothing, because it
    // turned the party's setting on while the label already said so.
    val autoplayEnabled = autoplayEnabledFor(partyState, autoplay)
    val partyServerStatus by ListenTogether.serverConnectionState.collectAsStateWithLifecycle()
    val listenBrainzToken by AppSettings.listenBrainzToken.collectAsStateWithLifecycle()
    // Set each time the search tab is tapped, which SearchScreen uses as a
    // signal to focus the input field.
    var searchFocusRequested by remember { mutableStateOf(false) }
    val searchFieldFocus = remember { FocusRequester() }
    // Invalidates an in-flight radio lookup when a later play request wins.
    var playRequestGeneration by remember { mutableIntStateOf(0) }
    // Starting radio from the item already playing must not replace that media
    // item just to add UI metadata. This temporary label covers that seed; all
    // following radio items carry radioName in their MediaItem extras.
    var activeRadioSeed by remember { mutableStateOf<Pair<String, String>?>(null) }

    // The modal player owns light status glyphs and its own contrast scrim.
    // Every other surface follows the theme; Replay's page and stories remain
    // dark artwork either way.
    SystemBarIcons(dark = !darkTheme && !showNowPlaying && !showReplay && replayStory == null && !yearStoryOpen)

    val homeState by viewModel.home.collectAsStateWithLifecycle()
    val podcastsFeedState by viewModel.podcastsFeed.collectAsStateWithLifecycle()
    val podcastShelfTitles = remember(podcastsFeedState) {
        (podcastsFeedState as? UiState.Success)?.data
            ?.let { PodcastsDial.shelvesUnder(it).map { shelf -> shelf.title } }
            .orEmpty()
    }
    val homeLoadingMore by viewModel.homeLoadingMore.collectAsStateWithLifecycle()
    val homeRecentlyPlayedLoading by viewModel.homeRecentlyPlayedLoading.collectAsStateWithLifecycle()

    // The top bar's icon is the quiet, always-there nudge; this is the
    // once-per-launch popup version of the same news. `updateDialogShown`
    // rides out configuration changes on rememberSaveable so a rotation
    // doesn't bring it back — only a fresh launch does.
    var updateDialogShown by rememberSaveable { mutableStateOf(false) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    val updateAvailable by viewModel.updateAvailable.collectAsStateWithLifecycle()

    // Diwali celebration popup state: shown once on the first launch of the festival
    val diwaliPopupAlreadyShown by AppSettings.diwaliPopupShown.collectAsStateWithLifecycle()
    var diwaliDialogDismissedThisSession by rememberSaveable { mutableStateOf(false) }
    var showDiwaliDialog by remember { mutableStateOf(false) }

    val dismissDiwaliDialog: () -> Unit = {
        showDiwaliDialog = false
        diwaliDialogDismissedThisSession = true
        AppSettings.markDiwaliPopupShown()
    }

    val isFestivalActive by FestivalTheme.isFestivalActive.collectAsStateWithLifecycle()
    val diwaliTriggerCount by FestivalTheme.requestFestivalPopup.collectAsStateWithLifecycle()

    LaunchedEffect(diwaliPopupAlreadyShown, isFestivalActive, diwaliDialogDismissedThisSession) {
        if (isFestivalActive && !diwaliPopupAlreadyShown && !diwaliDialogDismissedThisSession) {
            showDiwaliDialog = true
        }
    }

    LaunchedEffect(diwaliTriggerCount) {
        if (diwaliTriggerCount > 0 && isFestivalActive) {
            showDiwaliDialog = true
        }
    }

    LaunchedEffect(isFestivalActive) {
        if (!isFestivalActive && showDiwaliDialog) {
            showDiwaliDialog = false
        }
    }

    /**
     * The single gate both surfaces read, so the icon can't announce the update
     * a beat before the popup does — they're one piece of news, and staggering
     * them made the top bar look like it had caught something the app hadn't.
     */
    val updateNotice = updateAvailable

    LaunchedEffect(updateNotice, showDiwaliDialog) {
        if (updateNotice != null && !updateDialogShown && !showDiwaliDialog) {
            updateDialogShown = true
            showUpdateDialog = true
        }
    }
    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val exploreState by viewModel.explore.collectAsStateWithLifecycle()
    val liveStationsState by viewModel.liveStations.collectAsStateWithLifecycle()
    val radioMixes by viewModel.radioMixes.collectAsStateWithLifecycle()
    val fallbackMoodMixes by viewModel.fallbackMoodMixes.collectAsStateWithLifecycle()
    val selectedMoodGenre by viewModel.selectedMoodGenre.collectAsStateWithLifecycle()
    val moodGenreShelves by viewModel.moodGenreShelves.collectAsStateWithLifecycle()
    val melodyStatus by viewModel.melodyStatus.collectAsStateWithLifecycle()
    val melodyQueue by viewModel.melodyQueue.collectAsStateWithLifecycle()
    val melodyLoading by viewModel.melodyLoading.collectAsStateWithLifecycle()
    val melodySaved by viewModel.melodySaved.collectAsStateWithLifecycle()
    val melodySaveNotice by viewModel.melodySaveNotice.collectAsStateWithLifecycle()
    val melodyMood by MelodyStore.mood.collectAsStateWithLifecycle()
    val melodyTuner by MelodyStore.tuner.collectAsStateWithLifecycle()
    val melodyBanned by MelodyStore.bannedIds.collectAsStateWithLifecycle()
    val melodyStarterMoods by MelodyStore.starterMoods.collectAsStateWithLifecycle()
    val melodyStarterArtists by MelodyStore.starterArtists.collectAsStateWithLifecycle()
    val libraryState by viewModel.library.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val searchSource by viewModel.searchSource.collectAsStateWithLifecycle()
    val signedIn by viewModel.signedIn.collectAsStateWithLifecycle()
    val incomingJamInvite by JamInviteLink.pending.collectAsStateWithLifecycle()
    var activeJamInviteCode by rememberSaveable { mutableStateOf<String?>(null) }
    var activeJamInviteServer by rememberSaveable { mutableStateOf<String?>(null) }

    // An invite is navigation and an action: reveal the Jam settings page now,
    // then let that page join once an account is available. Keeping the code
    // here lets a sign-in round trip return to the invite it started from.
    LaunchedEffect(incomingJamInvite) {
        val invite = incomingJamInvite ?: return@LaunchedEffect
        activeJamInviteCode = invite.code
        activeJamInviteServer = invite.serverUrl
        dismissPlayer()
        showReplay = false
        replayStory = null
        showReplayShare = false
        yearStoryOpen = false
        showAccountScrobbling = false
        showSources = false
        showEqualizer = false
        transientUi.showHistory = false
        showMelody = false
        showGenres = false
        transientUi.showDiscord = false
        showSpotify = false
        libraryShowAll = null
        viewModel.clearDetail()
        webSession = null
        showSettings = true
        showListenTogether = true
        JamInviteLink.handled()
    }
    LaunchedEffect(signedIn, activeJamInviteCode) {
        if (signedIn && activeJamInviteCode != null) {
            showSettings = true
            showListenTogether = true
        }
    }
    val account by viewModel.account.collectAsStateWithLifecycle()
    val selectedChannelName by viewModel.selectedChannelName.collectAsStateWithLifecycle()
    val googleAccounts by viewModel.googleAccounts.collectAsStateWithLifecycle()
    val activeAccountId by viewModel.activeAccountId.collectAsStateWithLifecycle()
    val activeProfileId by viewModel.activeProfileId.collectAsStateWithLifecycle()
    val historyState by viewModel.history.collectAsStateWithLifecycle()
    val lyrics by viewModel.lyrics.collectAsStateWithLifecycle()
    val lyricsSource by viewModel.lyricsSource.collectAsStateWithLifecycle()
    val lyricsChecked by viewModel.lyricsChecked.collectAsStateWithLifecycle()
    val lyricsProviderStates by viewModel.lyricsProviderStates.collectAsStateWithLifecycle()
    val detailStack by viewModel.detailStack.collectAsStateWithLifecycle()
    val detail = detailStack.lastOrNull()
    LaunchedEffect(detail?.browseId) {
        detailSelectionMode = false
        selectedDetailSongs = emptyMap()
        visibleDetailSelectionItems = emptyList()
    }
    BackHandler(enabled = detailSelectionMode && detail != null) {
        detailSelectionMode = false
        selectedDetailSongs = emptyMap()
        visibleDetailSelectionItems = emptyList()
    }
    val playlistOwnership by viewModel.playlistOwned.collectAsStateWithLifecycle()
    val leftSwipeCustomized by AppSettings.songSwipeLeftCustomized.collectAsStateWithLifecycle()
    // Local Music has no artwork to wash the top inset in, so it renders with
    // the ordinary bounded status bar rather than the artwork gradient used by
    // album/artist/playlist pages. Downloads is the same page, and the tab row
    // it now carries sits directly under the bar, so it needs that same plain
    // treatment rather than a release-style colour wash over its tabs.
    //
    // A downloaded playlist's page is under `local:` too and is none of that: it
    // has a cover and a track list, so it takes the bar every other release page
    // takes. Hence the folder question rather than the prefix.
    val isLocalDetail = detail?.browseId.isDeviceFolder()
    // Not keyed on the browse id and not remembered here: each page's choice
    // lives in AppSettings keyed by that page — Spotify-style, one playlist's
    // order never imposes itself on another, and every page keeps its own
    // across visits.
    val detailSongSorts by AppSettings.detailSongSorts.collectAsStateWithLifecycle()
    val songSort = detail?.browseId?.let { detailSongSorts[it] } ?: SongSort.DEFAULT
    var songSortMenuOpen by remember { mutableStateOf(false) }
    val likeStatuses by viewModel.likeStatuses.collectAsStateWithLifecycle()
    // Which tracks are being held on YouTube's own upload, so the player's menu
    // offers the way back out of a revert rather than the revert again.
    val pinnedToOriginal by OriginalVersion.pinned.collectAsStateWithLifecycle()
    val qualityUpgradesInFlight by NerdStats.racingLossless.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val playlistsLoading by viewModel.playlistsLoading.collectAsStateWithLifecycle()

    // Settings has no tab of its own — it sits on top of whatever tab was
    // selected. A pushed album/artist page (from the player, search, etc.)
    // should surface above it rather than being hidden behind it.
    LaunchedEffect(detail) { if (detail != null) showSettings = false }
    LaunchedEffect(detail?.browseId) { detailActiveShelf = null }
    LaunchedEffect(showSettings) {
        if (!showSettings) {
            currentSettingsSection = null
            showAccountScrobbling = false
            val inSpotify = showSpotify || detail != null || detail?.browseId?.startsWith(SPOTIFY_PAGE_PREFIX) == true
            if (!inSpotify) {
                showSpotify = false
            }
        }
    }

    // The Downloads page is a snapshot of the folder, taken when it was opened.
    // Saving a track or deleting one while it is on screen changes what belongs
    // on it — and now that the page groups by artist and album, a stale list is
    // stale counts and a missing row in three places rather than one. So it is
    // taken again whenever the record of what's on disk changes.
    val activeDownloads by Downloads.active.collectAsStateWithLifecycle()
    val savedDownloads by Downloads.saved.collectAsStateWithLifecycle()
    val webdavUrl by AppSettings.webdavUrl.collectAsStateWithLifecycle()
    val smbHost by AppSettings.smbHost.collectAsStateWithLifecycle()
    val librarySort by AppSettings.librarySort.collectAsStateWithLifecycle()
    val libraryViewMode by AppSettings.libraryViewMode.collectAsStateWithLifecycle()
    // The releases those files were asked for as — read here rather than in the
    // page so the Downloads folder recomposes when one is added, the same way it
    // does when a file is.
    val savedCollections by Downloads.collections.collectAsStateWithLifecycle()
    val refreshingDownloads by viewModel.playlistDownloadSync.refreshing.collectAsStateWithLifecycle()
    val downloadNetwork by AppSettings.meteredConnection.collectAsStateWithLifecycle()
    val wifiOnlyDownloads by AppSettings.wifiOnlyDownloads.collectAsStateWithLifecycle()
    LaunchedEffect(activeAccountId, activeProfileId, downloadNetwork, wifiOnlyDownloads) {
        viewModel.playlistDownloadSync.refreshEnabled()
    }
    LaunchedEffect(detail?.browseId, activeAccountId, activeProfileId) {
        detail?.let { viewModel.playlistDownloadSync.refresh(it.browseId) }
    }
    // The playlists and albums among them, for the Library page's On Device
    // shelf. Read off both records: the collection record is what says a
    // release was downloaded whole, and what is on disk is what says it still
    // has anything left to open.
    val offlineMode by AppSettings.offlineMode.collectAsStateWithLifecycle()
    val isOffline = offlineMode || !com.music.bitchord.data.NetworkMonitor.online.collectAsStateWithLifecycle().value
    val downloadedReleases = remember(savedCollections, savedDownloads) {
        Downloads.savedReleases()
    }
    // Playlists imported without (or instead of) a YouTube Music account live
    // in the app's own store, and sit on the same shelf as the downloaded ones.
    val localPlaylists by com.music.bitchord.data.spotify.LocalPlaylistStore.playlists.collectAsStateWithLifecycle()
    val localPlaylistItems = localPlaylists.map { playlist ->
        ShelfItem(
            title = playlist.title,
            subtitle = stringResource(R.string.local_playlist_subtitle, playlist.songs.size),
            thumbnailUrl = playlist.songs.firstOrNull { !it.thumbnailUrl.isNullOrBlank() }?.thumbnailUrl,
            videoId = null,
            browseId = playlist.browseId,
            libraryAddedAt = playlist.id.removePrefix("sp_local_").toLongOrNull(),
            browseType = BrowseType.PLAYLIST,
        )
    }
    // What a browse id is recorded under in Downloads.collections, when it names
    // a release downloaded whole — see BrowseTarget.downloadId. A downloaded
    // playlist's own page and its card both carry the id under the
    // `local:playlist:` prefix; a release still reachable by its real id (an
    // album's own page, a search hit) is looked up directly under that instead.
    val downloadIdFor: (String?) -> String? = { id ->
        id?.let { raw ->
            val stripped = Downloads.recordIdOf(raw) ?: raw
            val clean = stripped.removePrefix("VL")
            savedCollections.keys.firstOrNull { it == stripped || it == raw || it.removePrefix("VL") == clean }
        }
    }
    LaunchedEffect(savedDownloads, savedCollections, detail?.browseId) {
        val openPage = detail ?: return@LaunchedEffect
        val open = openPage.browseId
        // A downloaded playlist's page is a snapshot of the same folder and goes
        // stale for the same reasons — and it is the one page a delete can empty
        // out entirely, which is worth saying rather than leaving rows behind
        // that play nothing.
        if (openPage.songs !is UiState.Loading &&
            (open == ON_DEVICE_BROWSE_ID || open == "local:downloads" || open == "local:all" ||
                open == CACHE_FOLDER_BROWSE_ID || Downloads.recordIdOf(open) != null ||
                com.music.bitchord.data.spotify.LocalPlaylistStore.getPlaylist(open) != null)
        ) {
            viewModel.reloadLocalDetail(open)
        }
    }
    LaunchedEffect(webdavUrl) {
        if (detail?.browseId == com.music.bitchord.data.webdav.WebDavConfig.BROWSE_ID) {
            viewModel.reloadLocalDetail(com.music.bitchord.data.webdav.WebDavConfig.BROWSE_ID)
        }
    }
    LaunchedEffect(smbHost) {
        if (detail?.browseId == com.music.bitchord.data.smb.SmbConfig.BROWSE_ID) {
            viewModel.reloadLocalDetail(com.music.bitchord.data.smb.SmbConfig.BROWSE_ID)
        }
    }
    val controller = rememberMediaController()
    val player = rememberPlayerReads(controller)
    // A music video's picture follows this controller's clock — see [MusicVideoEngine].
    DisposableEffect(controller) {
        com.music.bitchord.ui.player.MusicVideoEngine.attach(controller)
        onDispose { com.music.bitchord.ui.player.MusicVideoEngine.attach(null) }
    }
    // A resume in a party is performed on the instant the server schedules, not
    // when it was pressed, and nothing about the player moves in between — so
    // the transport spends that round trip drawn as though the tap never landed.
    // Folded into the buffering flag every play button already answers to, since
    // to a listener the two are the same fact: it is coming, wait.
    val awaitingPartyStart by ListenTogether.awaitingStart.collectAsStateWithLifecycle()
    val playPauseBusy by remember {
        derivedStateOf(structuralEqualityPolicy()) { player.isLoading || awaitingPartyStart }
    }
    val hasPlayerSong by remember {
        derivedStateOf(structuralEqualityPolicy()) { player.song != null }
    }
    // Listening in a party whose host has taken the controls. Read once here
    // and handed to every surface, so the player, the mini player and the glass
    // bar can never disagree about whether this device may drive the music.
    val controlsLocked = partyState.controlsLocked
    var queueNotice by remember { mutableStateOf<QueueActionNotice?>(null) }
    var queueNoticeId by remember { mutableIntStateOf(0) }
    val showQueueNotice: (String) -> Unit = { message ->
        queueNoticeId += 1
        queueNotice = QueueActionNotice(queueNoticeId, message)
    }
    LaunchedEffect(queueNotice?.id) {
        val shown = queueNotice ?: return@LaunchedEffect
        delay(3_000)
        if (queueNotice?.id == shown.id) queueNotice = null
    }
    // Why a control did nothing, on the same strip above the mini player that
    // already answers "added to queue". Reached from every surface that had a
    // control taken away — see [ListenTogether.State.controlsLocked].
    val hostOnlyMessage = stringResource(R.string.listen_together_host_only_notice)
    val showHostOnlyNotice: () -> Unit = { showQueueNotice(hostOnlyMessage) }

    /**
     * Whether the host has taken the music, and say so if they have.
     *
     * Every way the app starts or reorders playback funnels through one of the
     * lambdas below, and each asks this first. Checked here rather than left to
     * the player: the service refuses these actions anyway, but by then the tap
     * has already been half-applied — a queue swapped with nothing to play it,
     * or a resume of whatever the party was on — which is what a listener saw
     * as the music flickering on and off.
     */
    val refusedByHost: () -> Boolean = {
        val locked = ListenTogether.state.value.controlsLocked
        if (locked) showHostOnlyNotice()
        locked
    }

    /**
     * The one play/pause every surface presses.
     *
     * In a locked party this still works — it stops and starts *this* device
     * without touching the party, which is the whole of what a listener is
     * left with. The exception is a party that is itself paused: there is
     * nothing to join and nothing to hold out of, so the tap says why instead
     * of starting a second of audio that [PartySync] then has to stop.
     */
    val togglePlayPause: () -> Unit = {
        controller?.let { c ->
            val party = ListenTogether.state.value
            if (party.controlsLocked && !party.playback.isPlaying && !c.isPlaying) {
                showHostOnlyNotice()
            } else if (c.isPlaying) {
                c.pause()
            } else {
                c.play()
            }
        }
    }
    val shuffleEnabled by QueueShuffle.enabled.collectAsStateWithLifecycle()
    val preferMusicOnly by AppSettings.preferMusicOnly.collectAsStateWithLifecycle()
    // A conversion is deliberately scoped to the current listening session.
    // Keeping the complete original row here lets Revert restore the exact
    // video upload, including its title and playlist identity, rather than
    // trying to reconstruct it from the catalogue match.
    var convertedFromVideo by remember { mutableStateOf<Song?>(null) }
    var convertedAudioId by remember { mutableStateOf<String?>(null) }
    var switchingAudioVersion by remember { mutableStateOf(false) }
    // Revert is an explicit choice for this occurrence of the track. Without
    // remembering it, the automatic preference would see the restored video
    // as a fresh item and immediately convert it again.
    var keepVideoId by remember { mutableStateOf<String?>(null) }
    // Track conversion from audio to video (inverse of above)
    var convertedFromAudio by remember { mutableStateOf<Song?>(null) }
    var convertedVideoId by remember { mutableStateOf<String?>(null) }
    // Optimistically holds the switch position between tap and async swap completion.
    var pendingVersionTargetIsVideo by remember { mutableStateOf<Boolean?>(null) }
    // Optimistically updated track for instant UI updates when switching versions
    var optimisticVersionSong by remember { mutableStateOf<Song?>(null) }
    val versionAlignmentInProgress by AppSettings.versionAlignmentInProgress.collectAsStateWithLifecycle()
    var lastLyricsOffsetSongId by remember { mutableStateOf(player.song?.videoId) }
    LaunchedEffect(player.song?.videoId) {
        val currentId = player.song?.videoId
        if (currentId != lastLyricsOffsetSongId) {
            if (lastLyricsOffsetSongId != null) {
                AppSettings.setLyricsOffsetMs(0)
            }
            lastLyricsOffsetSongId = currentId
        }
    }

    // Track whether alternate (film/video vs release/audio) version exists for current track
    var hasAlternateVersion by remember { mutableStateOf(false) }

    // Lyrics follow whatever is playing; duration lands a beat after the track.
    // Keyed on the lyric settings too, so turning a source on or off applies to
    // the track already playing rather than only the next one.
    val syncedLyricsEnabled by AppSettings.syncedLyrics.collectAsStateWithLifecycle()
    val lyricsSources by AppSettings.lyricsSources.collectAsStateWithLifecycle()
    LaunchedEffect(player.song?.videoId, player.isLive, syncedLyricsEnabled, lyricsSources) {
        val currentSong = player.song ?: return@LaunchedEffect
        if (currentSong.isLive || player.isLive) {
            viewModel.clearLyrics()
            return@LaunchedEffect
        }
        snapshotFlow { player.durationMs }.collectLatest { durationMs ->
            viewModel.loadLyrics(
                currentSong.videoId,
                currentSong.title,
                currentSong.artist,
                // The player's own length, and the catalogue's where it has
                // none yet. Paused, ExoPlayer never finishes preparing the
                // track it was skipped to, so it reports no duration at all —
                // and a lookup that waits for one waits for ever, which left
                // the lyrics of a paused track loading until it was played.
                durationMs.takeIf { ms -> ms > 0L } ?: currentSong.durationMillis(),
                currentSong.albumName,
                currentSong.localUri,
            )
        }
    }

    val homeListState = rememberLazyListState()
    val offlineHomeListState = rememberLazyListState()
    val appDesignStyle by AppSettings.appDesignStyle.collectAsStateWithLifecycle()
    val librarySourceFilter by AppSettings.librarySourceFilter.collectAsStateWithLifecycle()
    val spotifyToken by AppSettings.spotifySpdcToken.collectAsStateWithLifecycle()
    val spotifyLinked = spotifyToken.isNotBlank()
    val festivalThemeType by FestivalTheme.festivalThemeType.collectAsStateWithLifecycle()
    val homeUserName = remember(account?.name) {
        OnboardingState.name(context).takeIf { it.isNotBlank() } ?: account?.name
    }
    val brandCollapseRangePx = with(LocalDensity.current) { 72.dp.toPx() }
    val homeBrandCollapse by remember(homeListState, brandCollapseRangePx) {
        derivedStateOf {
            if (homeListState.firstVisibleItemIndex > 0) 1f
            else (homeListState.firstVisibleItemScrollOffset / brandCollapseRangePx).coerceIn(0f, 1f)
        }
    }
    var homeSpeedDialPage by rememberSaveable { mutableIntStateOf(0) }
    var homeSpeedDialTabName by rememberSaveable { mutableStateOf(com.music.bitchord.data.settings.YourSpaceDialTab.SPACE.name) }
    val radioListState = rememberLazyListState()
    val genresListState = rememberLazyListState()
    val moodGenreListState = rememberLazyListState()
    val melodyListState = rememberLazyListState()
    val libraryListState = rememberLazyListState()
    val libraryVerticalListState = rememberLazyListState()
    val podcastsListState = rememberLazyListState()
    val activeBrandListState = when (selectedTab) {
        TAB_HOME -> homeListState
        TAB_RADIO -> radioListState
        TAB_PODCASTS -> podcastsListState
        TAB_LIBRARY -> if (libraryViewMode == LibraryViewMode.LIST) libraryVerticalListState else libraryListState
        else -> homeListState
    }
    val brandCollapseProgress by remember(activeBrandListState, brandCollapseRangePx) {
        derivedStateOf {
            if (activeBrandListState.firstVisibleItemIndex > 0) 1f
            else (activeBrandListState.firstVisibleItemScrollOffset / brandCollapseRangePx).coerceIn(0f, 1f)
        }
    }
    val historyListState = rememberLazyListState()
    val libraryShowAllGridState = rememberLazyGridState()
    val searchListState = rememberLazyListState()
    val currentListState = when {
        showMelody && detail == null -> melodyListState
        showGenres && detail == null -> if (selectedMoodGenre == null) genresListState else moodGenreListState
        selectedTab == TAB_HOME -> when {
            selectedMoodGenre != null -> moodGenreListState
            offlineMode -> offlineHomeListState
            else -> homeListState
        }
        selectedTab == TAB_RADIO -> if (selectedMoodGenre == null) radioListState else moodGenreListState
        selectedTab == TAB_LIBRARY -> if (libraryViewMode == LibraryViewMode.LIST) libraryVerticalListState else libraryListState
        selectedTab == TAB_PODCASTS -> podcastsListState
        else -> searchListState
    }

    // Pull-to-refresh: the drag lives with the feed, but the indicator is the
    // line under the top bar, so the state has to be visible to both.
    val homePull = rememberPullToRefreshState()
    val radioPull = rememberPullToRefreshState()
    val libraryPull = rememberPullToRefreshState()
    val podcastsPull = rememberPullToRefreshState()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val currentFeed = when {
        showSettings || showAccountScrobbling || showMelody || detail != null -> null
        selectedTab == TAB_HOME -> if (offlineMode) null else MainViewModel.Feed.HOME
        selectedTab == TAB_RADIO || showGenres -> MainViewModel.Feed.EXPLORE
        selectedTab == TAB_LIBRARY -> MainViewModel.Feed.LIBRARY
        selectedTab == TAB_PODCASTS -> MainViewModel.Feed.PODCASTS
        else -> null
    }
    LaunchedEffect(selectedTab, showGenres) {
        if (selectedTab == TAB_RADIO || showGenres) viewModel.ensureExploreLoaded()
        if (selectedTab == TAB_RADIO) viewModel.onRadioShown()
        if (selectedTab == TAB_PODCASTS) viewModel.ensurePodcastsLoaded()
    }
    LaunchedEffect(showMelody) {
        if (showMelody) viewModel.ensureMelodyTracks()
    }
    LaunchedEffect(melodySaveNotice) {
        val msg = melodySaveNotice ?: return@LaunchedEffect
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        viewModel.consumeMelodySaveNotice()
    }
    // The lead shelf is listening history, so opening Home after playing
    // something is exactly when it needs re-fetching.
    LaunchedEffect(currentFeed) {
        if (currentFeed == MainViewModel.Feed.HOME) viewModel.onHomeShown()
        // Likewise for Library: a playlist created or a song liked since it
        // was last fetched is a change to exactly this page.
        if (currentFeed == MainViewModel.Feed.LIBRARY) viewModel.onLibraryShown()
    }

    val currentPull = when (currentFeed) {
        MainViewModel.Feed.HOME -> homePull
        MainViewModel.Feed.EXPLORE -> radioPull
        MainViewModel.Feed.LIBRARY -> libraryPull
        MainViewModel.Feed.PODCASTS -> podcastsPull
        null -> null
    }
    val scrolled by remember(currentListState) {
        derivedStateOf {
            currentListState.firstVisibleItemIndex > 0 ||
                currentListState.firstVisibleItemScrollOffset > 24
        }
    }
    val melodyScrolled by remember(melodyListState) {
        derivedStateOf {
            melodyListState.firstVisibleItemIndex > 0 ||
                melodyListState.firstVisibleItemScrollOffset > 24
        }
    }

    // A pushed album/artist/playlist page has a large header of its own — the
    // sleeve, or an artist's photo running edge to edge — which owns the title
    // until it is scrolled away, exactly as a tab's big heading does. The state
    // is hoisted because the bar lives beside that page rather than inside it,
    // and is rebuilt per page: pushing a second one must not inherit the
    // first's scroll offset.
    // As [detailListState], for Replay: its own large heading owns the title
    // until it is scrolled away, and the bar lives out here rather than on the
    // page. Rebuilt per opening so reopening starts at the top.
    val replayListState = remember(showReplay, replayLandingPage) { LazyListState() }
    val replayScrolled by remember(replayListState) {
        derivedStateOf {
            replayListState.firstVisibleItemIndex > 0 ||
                replayListState.firstVisibleItemScrollOffset > 24
        }
    }

    // AnimatedContent keeps the outgoing page composed during its fade. A
    // single state remembered from only the *current* detail id is therefore
    // handed to both the outgoing and incoming LazyColumns for that interval.
    // Compose lazy state is one-layout state: sharing it between those lists
    // can leave the incoming album attached to the disappearing artist/grid
    // layout and unable to consume scroll gestures. Keep one state per page
    // while it is on the navigation stack instead.
    val detailListStates = remember { mutableMapOf<String, LazyListState>() }
    val detailListState = detail?.browseId?.let { browseId ->
        detailListStates.getOrPut(browseId) { LazyListState() }
    } ?: remember { LazyListState() }
    LaunchedEffect(detailStack.map { it.browseId }, transientUi.savedLibraryDetailStack.map { it.browseId }) {
        val activeIds = detailStack.mapTo(HashSet()) { it.browseId }
        transientUi.savedLibraryDetailStack.forEach { activeIds.add(it.browseId) }
        detailListStates.keys.retainAll(activeIds)
    }
    val detailTitleDrop = with(LocalDensity.current) { DETAIL_TITLE_DROP.toPx() }
    val detailScrolled by remember(detailListState, detailTitleDrop) {
        derivedStateOf {
            detailListState.firstVisibleItemIndex > 0 ||
                detailListState.firstVisibleItemScrollOffset > detailTitleDrop
        }
    }

    // Held, not rebuilt. `listOf` hands back a new instance on every pass, and a
    // List is not a type the compiler can call stable, so under strong skipping
    // the bar this is handed to compares it by identity, never matches, and so
    // can never skip. This composable re-runs on every frame of a scroll — it
    // reads [scrolled] — which made the whole floating bar, both of its states
    // and every glass surface on them recompose once per frame for the length of
    // a fold. Keyed on the labels so a locale change still rebuilds it.
    val homeLabel = stringResource(R.string.home)
    val playLabel = stringResource(R.string.play)
    val radioLabel = stringResource(R.string.radio)
    val libraryLabel = stringResource(R.string.library)
    val podcastsLabel = stringResource(R.string.podcasts)
    val searchLabel = stringResource(R.string.search)
    val historyLabel = stringResource(R.string.history)
    val replayLabel = stringResource(R.string.replay)
    val queueLabel = stringResource(R.string.queue)
    val sharedLinkLabel = stringResource(R.string.shared_link)
    val pageTabs = remember(homeLabel, radioLabel, libraryLabel, podcastsLabel, searchLabel) {
        mapOf(
            TAB_HOME to BottomTab(homeLabel, BitChordIcons.Home, BitChordIcons.Home),
            TAB_RADIO to BottomTab(radioLabel, BitChordIcons.TabRadio, BitChordIcons.TabRadio),
            TAB_LIBRARY to BottomTab(libraryLabel, BitChordIcons.TabLibrary, BitChordIcons.TabLibrary),
            TAB_PODCASTS to BottomTab(podcastsLabel, BitChordIcons.Podcasts, BitChordIcons.Podcasts),
            TAB_SEARCH to BottomTab(searchLabel, BitChordIcons.TabSearch, BitChordIcons.TabSearch),
        )
    }
    val tabs = remember(pageTabs, barPages) {
        barPages.map { pageTabs.getValue(it) }
    }

    val melodyArt = (melodyQueue as? UiState.Success)?.data?.firstOrNull()?.thumbnailUrl
    val melodyLabel = stringResource(R.string.melody)
    val melodyFullLabel = stringResource(R.string.melody_full_name)
    val melodySubtitleLabel = stringResource(R.string.melody_subtitle)
    val melodyTile = remember(melodyArt, melodyLabel, melodyFullLabel, melodySubtitleLabel) {
        ShelfItem(
            title = melodyLabel,
            subtitle = "$melodyFullLabel · $melodySubtitleLabel",
            thumbnailUrl = melodyArt,
            videoId = null,
            browseId = MelodyRules.MELODY_BROWSE_ID,
        )
    }
    val radioSeeds: List<ShelfItem> = remember(homeState, historyState) {
        val recents = (homeState as? UiState.Success)?.data
            ?.firstOrNull { shelf ->
                shelf.title.trim().let { title ->
                    title.equals("Recents", ignoreCase = true) ||
                        title.equals("Recently played", ignoreCase = true) ||
                        title.equals("Listen again", ignoreCase = true)
                }
            }
            ?.items
            ?.filter { !it.videoId.isNullOrBlank() }
            ?.take(10)
            .orEmpty()
        recents.ifEmpty {
            (historyState as? UiState.Success)?.data
                ?.take(10)
                ?.map { song ->
                    ShelfItem(
                        title = song.title,
                        subtitle = song.artist,
                        thumbnailUrl = song.thumbnailUrl,
                        videoId = song.videoId,
                        browseId = null,
                    )
                }.orEmpty()
        }
    }

    val scope = rememberCoroutineScope()

    // Copies tracks to the WebDAV server, leaving the local files alone.
    // A clash suspends the batch on WebDavUploads.conflict until the dialog
    // above answers it, so this needs nothing more than the summary.
    fun uploadToWebDav(songs: List<Song>) {
        scope.launch {
            val summary = com.music.bitchord.data.webdav.WebDavUploads.upload(context, songs)
            if (summary.total > 0) {
                showQueueNotice(
                    context.getString(
                        R.string.webdav_upload_summary,
                        summary.uploaded,
                        summary.skipped,
                        summary.failed,
                    ),
                )
            }
            if (summary.uploaded > 0 &&
                detail?.browseId == com.music.bitchord.data.webdav.WebDavConfig.BROWSE_ID
            ) {
                viewModel.reloadLocalDetail(com.music.bitchord.data.webdav.WebDavConfig.BROWSE_ID)
            }
        }
    }

    /**
     * Resolve and apply the catalogue release without replacing the video row
     * up front. That makes the video's title/artwork visible immediately and
     * leaves it in place as the fallback if matching fails.
     *
     * Automatic requests temporarily hold playback because the music-only
     * preference is the version the listener asked to hear. Manual requests
     * preserve the old behaviour and let the video keep playing meanwhile.
     */
    suspend fun switchToMusicOnly(song: Song, pauseWhileResolving: Boolean) {
        val c = controller ?: return
        val index = c.currentMediaItemIndex
        if (index !in 0 until c.mediaItemCount ||
            c.currentMediaItem?.mediaId != song.videoId ||
            switchingAudioVersion
        ) return

        val resumeAfterResolution = pauseWhileResolving && c.playWhenReady
        switchingAudioVersion = true
        keepVideoId = null
        val holdUntilAligned = AppSettings.smartVersionAlignment.value
        if (holdUntilAligned) AppSettings.versionAlignmentInProgress.value = true
        if (pauseWhileResolving) c.pause()
        try {
            TrackLog.d("Player", "audio switch requested for '${song.title}'", song.videoId)
            val audio = runCatching { YtMusicRepository.resolveAudio(song) }.getOrNull()
            val stillCurrent = c.currentMediaItemIndex == index &&
                c.currentMediaItem?.mediaId == song.videoId

            // The original MediaItem was never removed, so failure only needs
            // to release the loading state and resume it immediately.
            if (audio == null || audio.videoId == song.videoId) {
                TrackLog.w("Player", "audio switch found no distinct official song", song.videoId)
                if (stillCurrent && resumeAfterResolution) c.play()
                return
            }
            if (!stillCurrent) {
                TrackLog.d("Player", "audio switch discarded; listener changed track", song.videoId)
                return
            }

            convertedFromVideo = song
            convertedAudioId = audio.videoId
            keepVideoId = null
            com.music.bitchord.ui.player.MusicVideoEngine.setExplicitVideoOverride(null)
            TrackLog.d("Player", "audio switch applying '${audio.title}' (${audio.videoId})", song.videoId)
            val target = audio.copy(
                isVideoOrigin = true,
                queueTier = song.queueTier,
                queueEntryId = song.queueEntryId,
                radioName = song.radioName,
                playbackSource = song.playbackSource,
                playbackSourceType = song.playbackSourceType,
                playbackSourceId = song.playbackSourceId,
            )
            if (!holdUntilAligned || VersionAudioAligner.getCachedOffsetMs(song.videoId, target.videoId) != null) {
                optimisticVersionSong = target
            }
            // Let go of the bar *before* the command goes out: the service
            // raises it again the moment its own job starts, and releasing
            // first is what makes the handover correct whichever way that
            // command dispatches — inline or on the next turn of the loop.
            // The same line in the finally is the catch-all for every path
            // that never got this far, where nothing else would release it.
            if (holdUntilAligned) AppSettings.versionAlignmentInProgress.value = false
            c.swapToVersion(target, resumePlayback = resumeAfterResolution)
        } finally {
            if (holdUntilAligned) AppSettings.versionAlignmentInProgress.value = false
            switchingAudioVersion = false
        }
    }

    /**
     * Resolve and apply the video version without replacing the audio row
     * up front. This is the inverse of switchToMusicOnly.
     */
    suspend fun switchToVideo(song: Song, pauseWhileResolving: Boolean) {
        val c = controller ?: return
        val index = c.currentMediaItemIndex
        if (index !in 0 until c.mediaItemCount ||
            c.currentMediaItem?.mediaId != song.videoId ||
            switchingAudioVersion
        ) return

        val resumeAfterResolution = pauseWhileResolving && c.playWhenReady
        switchingAudioVersion = true
        // Mirrors the music-only path: the bar lights up for the resolve and
        // the service keeps it lit through the measure-and-cut, and the row
        // stays on the audio version until that swap actually commits — see
        // [alignmentPending] at the toggle.
        val holdUntilAligned = AppSettings.smartVersionAlignment.value
        if (holdUntilAligned) AppSettings.versionAlignmentInProgress.value = true
        if (pauseWhileResolving) c.pause()
        try {
            TrackLog.d("Player", "video switch requested for '${song.title}'", song.videoId)
            val video = runCatching { YtMusicRepository.resolveVideo(song) }.getOrNull()
            val stillCurrent = c.currentMediaItemIndex == index &&
                c.currentMediaItem?.mediaId == song.videoId

            if (video == null || video.videoId == song.videoId) {
                TrackLog.w("Player", "video switch found no distinct video", song.videoId)
                if (stillCurrent && resumeAfterResolution) c.play()
                return
            }
            if (!stillCurrent) {
                TrackLog.d("Player", "video switch discarded; listener changed track", song.videoId)
                return
            }

            convertedFromAudio = song
            convertedVideoId = video.videoId
            keepVideoId = video.videoId
            com.music.bitchord.ui.player.MusicVideoEngine.setExplicitVideoOverride(video.videoId)
            TrackLog.d("Player", "video switch applying '${video.title}' (${video.videoId})", song.videoId)
            val target = video.copy(
                queueTier = song.queueTier,
                queueEntryId = song.queueEntryId,
                radioName = song.radioName,
                playbackSource = song.playbackSource,
                playbackSourceType = song.playbackSourceType,
                playbackSourceId = song.playbackSourceId,
            )
            // Not while an alignment is still owed: claiming the video here
            // would show a version the player is not playing yet, and would
            // make the switch look finished before it had begun.
            if (!holdUntilAligned ||
                VersionAudioAligner.getCachedOffsetMs(song.videoId, target.videoId) != null
            ) {
                optimisticVersionSong = target
            }
            // Released before the handover for the same reason as the
            // music-only path above: the service owns the flag from here, and
            // the finally only exists for the paths that never send.
            if (holdUntilAligned) AppSettings.versionAlignmentInProgress.value = false
            c.swapToVersion(target, resumePlayback = resumeAfterResolution)
        } finally {
            if (holdUntilAligned) AppSettings.versionAlignmentInProgress.value = false
            switchingAudioVersion = false
        }
    }

    val playFrom: (List<Song>, Int, QueueSource) -> Unit = playFrom@{ allSongs, allIndex, source ->
        // A Spotify page lists songs it has not found on YouTube Music yet (or
        // never will); those can't be queued, so play the rest in their order.
        if (allSongs.getOrNull(allIndex)?.isUnresolvedSpotify == true) return@playFrom
        val songs = allSongs.filterNot { it.isUnresolvedSpotify }
        val index = songs.indexOf(allSongs.getOrNull(allIndex)).coerceAtLeast(0)
        playRequestGeneration++
        activeRadioSeed = null
        com.music.bitchord.data.stats.ActivityStatsStore.setActiveCollection(source.id)
        com.music.bitchord.data.stats.ActivityStatsStore.recordCollectionPlayed(source.id)
        scope.launch {
            if (refusedByHost()) return@launch
            val c = controller ?: return@launch
            val currentTimeline = player.queue.takeIf { it.size == c.mediaItemCount }
                ?: (0 until c.mediaItemCount).map { c.getMediaItemAt(it).toSong() }
            val currentIndex = c.currentMediaItemIndex

            if (ListenTogether.state.value.inParty) {
                val selectedSong = songs.getOrNull(index) ?: return@launch
                val party = ListenTogether.state.value
                val partyQueue = party.queue.items
                val partyIndex = partyQueueIndexOf(party.queue, party.playback, party.playback.track?.videoId)
                val upcomingPartyTracks = if (partyIndex >= 0) {
                    partyQueue.drop(partyIndex + 1)
                } else {
                    emptyList()
                }
                val timeline = QueueCoordinator.buildPartyPlaybackQueue(
                    tappedSong = selectedSong,
                    source = source,
                    upcomingPartyTracks = upcomingPartyTracks,
                )
                c.playSongs(timeline, 0)
            } else {
                val result = QueueCoordinator.buildContextQueue(
                    currentTimeline = currentTimeline,
                    currentIndex = currentIndex,
                    newContextSongs = songs,
                    selectedIndex = index,
                    contextSource = source,
                )
                c.playSongs(result.timeline, result.startIndex)
            }
            // Start playback in the mini-player; the user opens the full view by tapping it.
        }
    }
    // Kept for entry points whose rows already carry their origin (notably a
    // collection action fetched before this callback). The explicit wrappers
    // below are preferred because a track's album is not necessarily where it
    // was played from.
    val play: (List<Song>, Int) -> Unit = { songs, index ->
        val first = songs.getOrNull(index)
        val source = QueueSource(
            title = first?.playbackSource ?: first?.albumName ?: queueLabel,
            type = first?.playbackSourceType ?: PlaybackSourceType.QUEUE,
            id = first?.playbackSourceId,
        )
        playFrom(songs, index, source)
    }
    LaunchedEffect(player.song?.videoId) {
        pendingVersionTargetIsVideo = null
        if (optimisticVersionSong?.videoId == player.song?.videoId ||
            (optimisticVersionSong != null && player.song?.videoId != convertedAudioId && player.song?.videoId != convertedVideoId && player.song?.videoId != keepVideoId)
        ) {
            optimisticVersionSong = null
        }
        if (activeRadioSeed?.first != player.song?.videoId) activeRadioSeed = null
        if (keepVideoId != player.song?.videoId && optimisticVersionSong?.videoId != keepVideoId) {
            keepVideoId = null
            com.music.bitchord.ui.player.MusicVideoEngine.setExplicitVideoOverride(null)
        }
        if (player.song?.videoId != convertedAudioId) {
            convertedFromVideo = null
            convertedAudioId = null
            switchingAudioVersion = false
        }
        if (player.song?.videoId != convertedVideoId) {
            convertedFromAudio = null
            convertedVideoId = null
            switchingAudioVersion = false
        }
    }

    // Start with the video MediaItem so the main player is populated at once,
    // then resolve its catalogue counterpart behind the loading indicators.
    // A failed/identical match simply resumes this untouched video.
    LaunchedEffect(player.song?.videoId, preferMusicOnly) {
        val song = player.song ?: return@LaunchedEffect
        if (preferMusicOnly && song.isVideo && song.videoId != keepVideoId) {
            switchToMusicOnly(song, pauseWhileResolving = false)
        }
    }

    // Check if alternate (video vs audio) version exists in background.
    // Skipped entirely in a Listen Together party: the track playing there is
    // shared by everyone in it, and a per-listener version switch would put
    // each member on their own cut of what is supposed to be one song — see
    // [ListenTogether] and the matching guard server-side in
    // [PlaybackService.smoothSwapCurrentTrackVersion].
    LaunchedEffect(player.song?.videoId, convertedAudioId, convertedVideoId, partyState.inParty) {
        val song = player.song
        if (song == null || partyState.inParty) {
            hasAlternateVersion = false
            return@LaunchedEffect
        }
        if ((convertedFromVideo != null && convertedAudioId == song.videoId) ||
            (convertedFromAudio != null && convertedVideoId == song.videoId)) {
            hasAlternateVersion = true
            return@LaunchedEffect
        }
        hasAlternateVersion = false
        val exists = withContext(Dispatchers.IO) {
            if (song.isVideo) {
                runCatching {
                    val resolved = YtMusicRepository.resolveAudio(song)
                    resolved.videoId != song.videoId
                }.getOrDefault(false)
            } else {
                runCatching {
                    YtMusicRepository.resolveVideo(song) != null
                }.getOrDefault(false)
            }
        }
        if (player.song?.videoId == song.videoId) {
            hasAlternateVersion = exists
        }
    }

    /**
     * A song picked on its own — off a home card or a search hit — starts a
     * station rather than queueing the list it was shown in. Searching
     * "Perfect" and tapping the top hit otherwise queues twenty covers and
     * remixes of the same song. Album, artist and playlist pages keep [play],
     * where the surrounding list *is* the thing the user asked for.
     */
    val playRadio: (Song, QueueSource) -> Unit = { song, source ->
        playRequestGeneration++
        activeRadioSeed = null
        com.music.bitchord.data.stats.ActivityStatsStore.setActiveCollection(source.id)
        com.music.bitchord.data.stats.ActivityStatsStore.recordCollectionPlayed(source.id)
        scope.launch {
            if (refusedByHost()) return@launch
            val c = controller ?: return@launch
            val currentTimeline = player.queue.takeIf { it.size == c.mediaItemCount }
                ?: (0 until c.mediaItemCount).map { c.getMediaItemAt(it).toSong() }
            val currentIndex = c.currentMediaItemIndex
            val oneOffQueue = QueueCoordinator.buildOneOffQueue(
                currentTimeline = currentTimeline,
                currentIndex = currentIndex,
                tappedSong = song,
                source = source,
            )
            c.playSongs(oneOffQueue, 0)
            // Start radio in the mini-player; the user opens the full view by tapping it.
        }
    }
    viewModel.playRadioHandler = playRadio

    /**
     * Starts the explicit station offered by every song overflow menu.
     *
     * The related tracks come from YouTube Music's own RDAMVM watch queue.
     * Loading happens before the player is touched so a failed request cannot
     * destroy the queue already playing. Once ready, the whole old queue is
     * replaced in one Media3 operation.
     */
    val startRadio: (Song) -> Unit = startRadio@{ song ->
        if (AppSettings.offlineMode.value || !com.music.bitchord.data.NetworkMonitor.online.value) {
            playFrom(
                listOf(song),
                0,
                QueueSource(song.title, PlaybackSourceType.SHARED_LINK, song.videoId),
            )
            return@startRadio
        }
        val originalController = controller
        if (originalController != null && !refusedByHost()) {
            val request = ++playRequestGeneration
            // Ignore AutoPlay's tail: it may legitimately grow while the
            // request is in flight and does not mean the listener chose a
            // different queue. A new album/song queue does.
            val originalManualQueue = (0 until originalController.mediaItemCount)
                .map { originalController.getMediaItemAt(it) }
                .filterNot { it.fromAutoplay }
                .map { it.mediaId }
            scope.launch {
                val seed = song.copy(
                    radioName = song.title,
                    playbackSource = song.title,
                    playbackSourceType = PlaybackSourceType.SHARED_LINK,
                    playbackSourceId = song.videoId,
                )
                val related = loadAutoplayTracks(
                    existing = listOf(seed),
                    seedSong = seed,
                    limit = INITIAL_RADIO_TRACKS,
                ).getOrElse {
                    if (request == playRequestGeneration) {
                        Toast.makeText(context, R.string.couldnt_load_tracks, Toast.LENGTH_SHORT).show()
                    }
                    return@launch
                }
                if (related.isEmpty()) {
                    if (request == playRequestGeneration) {
                        Toast.makeText(context, R.string.couldnt_load_tracks, Toast.LENGTH_SHORT).show()
                    }
                    return@launch
                }
                val activeController = controller
                val activeManualQueue = (0 until activeController.mediaItemCount)
                    .map { activeController.getMediaItemAt(it) }
                    .filterNot { it.fromAutoplay }
                    .map { it.mediaId }
                if (request != playRequestGeneration || activeManualQueue != originalManualQueue) {
                    return@launch
                }
                // Cancel any armed crossfade/AutoPlay work and erase the old
                // cold-start snapshot before the visible queue is replaced.
                activeController.beginRadioQueue()
                val currentIndex = activeController.currentMediaItemIndex
                val currentItem = activeController.currentMediaItem
                if (currentIndex >= 0 && currentItem?.mediaId == song.videoId) {
                    // Keep the current MediaItem itself untouched. Replacing it,
                    // even with the same song, reparses the source at position
                    // zero and audibly stops/restarts the track.
                    if (currentIndex + 1 < activeController.mediaItemCount) {
                        activeController.removeMediaItems(currentIndex + 1, activeController.mediaItemCount)
                    }
                    if (currentIndex > 0) activeController.removeMediaItems(0, currentIndex)
                    activeController.addMediaItems(1, related.map { it.toMediaItem() })
                    activeRadioSeed = song.videoId to song.title
                } else {
                    activeRadioSeed = null
                    activeController.playSongs(listOf(seed) + related, 0)
                }
                // Make this station — never the queue from before it — what a
                // fresh process restores, even if it is killed immediately.
                activeController.commitRadioQueue()
            }
        }
    }
    /**
     * Starts ChordPlay Melody: endless personalized mix from favorites,
     * history, local tracks, starter picks, skips/bans, and fresh radio.
     */
    val startMelody: (shuffled: Boolean) -> Unit = { shuffled ->
        val originalController = controller
        if (originalController != null && !refusedByHost()) {
            val request = ++playRequestGeneration
            val originalManualQueue = (0 until originalController.mediaItemCount)
                .map { originalController.getMediaItemAt(it) }
                .filterNot { it.fromAutoplay }
                .map { it.mediaId }
            scope.launch {
                val built = viewModel.ensureMelodyTracks()
                val tracks = if (shuffled) built.shuffled() else built
                if (tracks.isEmpty()) {
                    if (request == playRequestGeneration) {
                        Toast.makeText(context, R.string.couldnt_load_tracks, Toast.LENGTH_SHORT).show()
                    }
                    return@launch
                }
                val activeController = controller
                val activeManualQueue = (0 until activeController.mediaItemCount)
                    .map { activeController.getMediaItemAt(it) }
                    .filterNot { it.fromAutoplay }
                    .map { it.mediaId }
                if (request != playRequestGeneration || activeManualQueue != originalManualQueue) {
                    return@launch
                }
                if (activeManualQueue.isNotEmpty() &&
                    activeManualQueue.toSet() == tracks.map { it.videoId }.toSet()
                ) {
                    if (request == playRequestGeneration) activeController.play()
                    return@launch
                }
                activeController.beginRadioQueue()
                activeController.playSongs(tracks, 0)
                activeController.commitRadioQueue()
            }
        }
    }
    val addToQueue: (Song) -> Unit = { song ->
        scope.launch {
            if (refusedByHost()) return@launch
            // The end of what the user queued, not the end of the queue: a song
            // asked for by name outranks whatever AutoPlay lined up behind it.
            controller?.let {
                if (ListenTogether.state.value.inParty) {
                    val upcoming = (it.mediaItemCount - (it.currentMediaItemIndex + 1)).coerceAtLeast(0)
                    if (upcoming >= 25) {
                        showQueueNotice(context.getString(R.string.party_queue_full, 25))
                        return@launch
                    }
                }
                val current = it.currentMediaItem?.toSong()
                val timeline = player.queue.takeIf { q -> q.size == it.mediaItemCount }
                    ?: (0 until it.mediaItemCount).map { idx -> it.getMediaItemAt(idx).toSong() }
                val at = QueueCoordinator.findUserQueueInsertionIndex(
                    timeline = timeline,
                    currentIndex = it.currentMediaItemIndex,
                    isNext = false,
                )
                val queued = song.copy(
                    radioName = current?.radioName,
                    playbackSource = current?.playbackSource ?: queueLabel,
                    playbackSourceType = current?.playbackSourceType ?: PlaybackSourceType.QUEUE,
                    playbackSourceId = current?.playbackSourceId,
                ).asQueueEntry(QueueTier.USER_QUEUE, forceNewId = true)
                it.addMediaItem(at, queued.toMediaItem())
                val queuedMsg = context.getString(R.string.song_added_to_queue)
                DialToasts.show(queuedMsg, ToastGlyph.DONE)
                showQueueNotice(queuedMsg)
            }
        }
    }
    val playNext: (Song) -> Unit = { song ->
        scope.launch {
            if (refusedByHost()) return@launch
            controller?.let {
                if (ListenTogether.state.value.inParty) {
                    val upcoming = (it.mediaItemCount - (it.currentMediaItemIndex + 1)).coerceAtLeast(0)
                    if (upcoming >= 25) {
                        showQueueNotice(context.getString(R.string.party_queue_full, 25))
                        return@launch
                    }
                }
                val current = it.currentMediaItem?.toSong()
                val timeline = player.queue.takeIf { q -> q.size == it.mediaItemCount }
                    ?: (0 until it.mediaItemCount).map { idx -> it.getMediaItemAt(idx).toSong() }
                val at = QueueCoordinator.findUserQueueInsertionIndex(
                    timeline = timeline,
                    currentIndex = it.currentMediaItemIndex,
                    isNext = true,
                )
                val queued = song.copy(
                    radioName = current?.radioName,
                    playbackSource = current?.playbackSource ?: queueLabel,
                    playbackSourceType = current?.playbackSourceType ?: PlaybackSourceType.QUEUE,
                    playbackSourceId = current?.playbackSourceId,
                ).asQueueEntry(QueueTier.USER_QUEUE, forceNewId = true)
                it.addMediaItem(at, queued.toMediaItem())
                val playNextMsg = context.getString(R.string.song_will_play_next)
                DialToasts.show(playNextMsg, ToastGlyph.DONE)
                showQueueNotice(playNextMsg)
            }
        }
    }


    /**
     * Opens an artist or release page given its browse id — or, failing that,
     * its name.
     *
     * Replay's charts are the reason this exists. An artist there is counted by
     * *name*, because a name is the only thing every track carries: a browse id
     * rides along only when the row that queued the track happened to have one,
     * which for a home-feed card or an AutoPlay suggestion it does not. So half
     * the rows on a chart would have nothing to open, and a row that does
     * nothing when tapped is worse than a row that isn't tappable — it reads as
     * the app having failed rather than as the app not offering.
     *
     * Searching for the name is what the user would do next anyway, and it is
     * what the app already does to find a video's catalogue release (see
     * [YtMusicRepository.resolveAudio]). A search that finds nothing says so,
     * which is at least an answer.
     */
    fun openByName(
        browseId: String?,
        name: String,
        subtitle: String?,
        type: BrowseType,
        artwork: String? = null,
    ) {
        if (browseId != null) {
            val credit = subtitle ?: context.getString(
                if (type == BrowseType.ARTIST) R.string.artist else R.string.album,
            )
            viewModel.openDetail(browseId, name, credit, artwork, type)
            return
        }
        scope.launch {
            val filter = if (type == BrowseType.ARTIST) {
                SearchFilter.ARTISTS
            } else {
                SearchFilter.ALBUMS
            }
            val query = listOfNotNull(name, subtitle).joinToString(" ")
            val hit = YtMusicRepository.search(query, filter).getOrNull()
                ?.filterIsInstance<SearchResult.Browse>()
                ?.firstOrNull()
                ?.item
            if (hit == null) {
                Toast.makeText(
                    context,
                    context.getString(R.string.couldnt_find, name),
                    Toast.LENGTH_SHORT,
                ).show()
            } else {
                viewModel.openDetail(
                    hit.browseId,
                    hit.title,
                    hit.subtitle,
                    hit.thumbnailUrl ?: artwork,
                    hit.type,
                )
            }
        }
    }

    /**
     * A whole album, playlist or library list onto the queue in one go.
     *
     * [next] picks which of the two positions the single-track menu already
     * offers it lands in — straight after the current track, or behind
     * everything else the user queued but still ahead of AutoPlay (see
     * [addToQueue]). The list keeps its own running order either way: this
     * *adds* a release, it doesn't start one, so [QueueShuffle] has no say here.
     *
     * There is usually nothing on screen to show for it — the queue panel is
     * shut, the current track carries on — so the count is said out loud, the
     * same way a batch download is.
     */
    val queueSongs: (List<Song>, Boolean) -> Unit = { songs, next ->
        if (songs.isNotEmpty()) {
            scope.launch {
                if (refusedByHost()) return@launch
                val c = controller
                if (c == null || c.mediaItemCount == 0) {
                    // Nothing to queue behind. "Add to queue" on a silent
                    // player can only mean start here — and adding without
                    // preparing would leave the list sitting in a player that
                    // never gets round to it.
                    play(songs, 0)
                } else {
                    val toAdd = if (ListenTogether.state.value.inParty) {
                        val upcoming = (c.mediaItemCount - (c.currentMediaItemIndex + 1)).coerceAtLeast(0)
                        val slotsLeft = (25 - upcoming).coerceAtLeast(0)
                        if (slotsLeft <= 0) {
                            showQueueNotice(context.getString(R.string.party_queue_full, 25))
                            return@launch
                        }
                        songs.take(slotsLeft)
                    } else {
                        songs
                    }
                    val timeline = player.queue.takeIf { q -> q.size == c.mediaItemCount }
                        ?: (0 until c.mediaItemCount).map { idx -> c.getMediaItemAt(idx).toSong() }
                    val at = QueueCoordinator.findUserQueueInsertionIndex(
                        timeline = timeline,
                        currentIndex = c.currentMediaItemIndex,
                        isNext = next,
                    )
                    val current = c.currentMediaItem?.toSong()
                    c.addMediaItems(
                        at,
                        toAdd.map {
                            it.copy(
                                radioName = current?.radioName,
                                playbackSource = current?.playbackSource ?: queueLabel,
                                playbackSourceType = current?.playbackSourceType
                                    ?: PlaybackSourceType.QUEUE,
                                playbackSourceId = current?.playbackSourceId,
                            ).asQueueEntry(QueueTier.USER_QUEUE, forceNewId = true).toMediaItem()
                        },
                    )
                    val message = context.resources.getQuantityString(
                        if (next) R.plurals.songs_will_play_next else R.plurals.songs_added_to_queue,
                        toAdd.size,
                        toAdd.size,
                    )
                    DialToasts.show(message, ToastGlyph.DONE)
                    showQueueNotice(message)
                }
            }
        }
    }
    val addSongsToQueue: (List<Song>) -> Unit = { songs -> queueSongs(songs, false) }
    val playSongsNext: (List<Song>) -> Unit = { songs -> queueSongs(songs, true) }

    // ---- Links from outside the app ----

    /**
     * A YouTube Music link tapped elsewhere on the device, a link shared into
     * BitChord, or "play something" said to the assistant — see [MusicLink].
     *
     * Keyed on the controller as well as the request, because a link is as
     * often as not what cold-starts the app: the session it has to play into is
     * still connecting the first time this runs, and returning empty-handed
     * without spending the request is what lets the second run serve it.
     */
    val linkRequest by MusicLink.pending.collectAsStateWithLifecycle()
    LaunchedEffect(linkRequest, controller) {
        val request = linkRequest ?: return@LaunchedEffect
        // Nothing here can be served without somewhere to play it — even the
        // branches that only push a page are a beat away from a tap on one of
        // its rows, and half-serving a request would spend it.
        val session = controller ?: return@LaunchedEffect
        when (request) {
            is LinkRequest.Track -> {
                val song = YtMusicRepository.trackLinks(request.videoId).getOrNull()
                if (song == null) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.couldnt_open_link),
                        Toast.LENGTH_SHORT,
                    ).show()
                } else {
                    // A link is one song named on purpose, which is exactly the
                    // case [playRadio] exists for: play it and let AutoPlay
                    // carry on, rather than queueing something around it.
                    playRadio(
                        song,
                        QueueSource(sharedLinkLabel, PlaybackSourceType.SHARED_LINK, song.videoId),
                    )
                }
            }
            is LinkRequest.Page -> {
                dismissPlayer()
                // Titled by the page itself once it lands — a link carries a
                // browse id and nothing else. See MainViewModel.openDetail.
                viewModel.openDetail(request.browseId, title = "")
            }
            is LinkRequest.Search -> {
                val offlineNow = AppSettings.offlineMode.value || !com.music.bitchord.data.NetworkMonitor.online.value
                val songs = if (!request.play || offlineNow) null else {
                    YtMusicRepository.search(request.query, SearchFilter.SONGS).getOrNull()
                        ?.filterIsInstance<SearchResult.Track>()
                }
                val top = songs?.firstOrNull()?.song
                if (top != null) {
                    playRadio(top, QueueSource(searchLabel, PlaybackSourceType.SEARCH))
                } else {
                    // Either the link was a search to look at, or "play X"
                    // found nothing to start — and the results are a better
                    // answer to a spoken request than silence is.
                    dismissPlayer()
                    selectedTab = TAB_SEARCH
                    viewModel.searchFor(request.query)
                }
            }
            // "Play music", nothing named. The playback service restores its
            // bounded queue before the controller connects, so this resumes
            // both a live session and one recovered after process death.
            LinkRequest.Resume -> if (session.mediaItemCount > 0) session.play()
        }
        MusicLink.handled()
    }

    // ---- Speed Dial home-screen widget taps ----

    val speedDialWidgetLabel = stringResource(R.string.widget_speed_dial_title)
    val speedDialTileRequest by SpeedDialWidget.pendingTile.collectAsStateWithLifecycle()
    LaunchedEffect(speedDialTileRequest, controller) {
        val request = speedDialTileRequest ?: return@LaunchedEffect
        if (controller == null) return@LaunchedEffect
        when (request.kind) {
            SpeedDialTileKind.ARTIST -> {
                val browseId = request.browseId
                if (browseId != null) {
                    dismissPlayer()
                    viewModel.openDetail(
                        browseId = browseId,
                        title = request.title,
                        subtitle = request.subtitle,
                        thumbnailUrl = request.thumbnailUrl,
                        type = BrowseType.ARTIST,
                    )
                } else if (request.videoId != null) {
                    val song = if (request.title.isNotBlank()) {
                        Song(
                            videoId = request.videoId,
                            title = request.title,
                            artist = InnertubeParser.artistFromSubtitle(request.subtitle),
                            thumbnailUrl = request.thumbnailUrl,
                        )
                    } else {
                        YtMusicRepository.trackLinks(request.videoId).getOrNull()
                    }
                    if (song != null) {
                        playRadio(
                            song,
                            QueueSource(speedDialWidgetLabel, PlaybackSourceType.HOME, song.videoId),
                        )
                    }
                }
            }
            SpeedDialTileKind.SONG -> {
                val videoId = request.videoId
                val browseId = request.browseId
                if (videoId != null) {
                    val song = if (request.title.isNotBlank()) {
                        Song(
                            videoId = videoId,
                            title = request.title,
                            artist = InnertubeParser.artistFromSubtitle(request.subtitle),
                            thumbnailUrl = request.thumbnailUrl,
                        )
                    } else {
                        YtMusicRepository.trackLinks(videoId).getOrNull()
                    }
                    if (song != null) {
                        playRadio(
                            song,
                            QueueSource(speedDialWidgetLabel, PlaybackSourceType.HOME, song.videoId),
                        )
                    } else {
                        Toast.makeText(
                            context,
                            context.getString(R.string.couldnt_open_link),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                } else if (browseId != null) {
                    dismissPlayer()
                    viewModel.openDetail(
                        browseId = browseId,
                        title = request.title,
                        subtitle = request.subtitle,
                        thumbnailUrl = request.thumbnailUrl,
                    )
                }
            }
            SpeedDialTileKind.ALBUM,
            SpeedDialTileKind.PLAYLIST -> {
                val browseId = request.browseId
                val videoId = request.videoId
                val browseType = if (request.kind == SpeedDialTileKind.ALBUM) {
                    BrowseType.ALBUM
                } else {
                    BrowseType.PLAYLIST
                }
                if (browseId != null && !browseId.startsWith(SPOTIFY_PAGE_PREFIX)) {
                    val songs = YtMusicRepository.browseSongs(browseId).getOrNull()?.songs
                    if (!songs.isNullOrEmpty()) {
                        playFrom(
                            songs,
                            0,
                            QueueSource(
                                request.title.ifBlank { speedDialWidgetLabel },
                                PlaybackSourceType.BROWSE,
                                browseId,
                            ),
                        )
                    } else {
                        val mixSeed = videoId ?: browseId
                            .removePrefix("VL")
                            .removePrefix("RDAMVM")
                            .takeIf { browseId.contains("RDAMVM") && it.isNotBlank() }
                        if (mixSeed != null) {
                            playRadio(
                                Song(
                                    videoId = mixSeed,
                                    title = request.title,
                                    artist = InnertubeParser.artistFromSubtitle(request.subtitle),
                                    thumbnailUrl = request.thumbnailUrl,
                                ),
                                QueueSource(
                                    request.title.ifBlank { speedDialWidgetLabel },
                                    PlaybackSourceType.HOME,
                                    mixSeed,
                                ),
                            )
                        } else {
                            dismissPlayer()
                            viewModel.openDetail(
                                browseId = browseId,
                                title = request.title,
                                subtitle = request.subtitle,
                                thumbnailUrl = request.thumbnailUrl,
                                type = browseType,
                            )
                        }
                    }
                } else if (browseId != null) {
                    dismissPlayer()
                    viewModel.openDetail(
                        browseId = browseId,
                        title = request.title,
                        subtitle = request.subtitle,
                        thumbnailUrl = request.thumbnailUrl,
                        type = browseType,
                    )
                } else if (videoId != null) {
                    playRadio(
                        Song(
                            videoId = videoId,
                            title = request.title,
                            artist = InnertubeParser.artistFromSubtitle(request.subtitle),
                            thumbnailUrl = request.thumbnailUrl,
                        ),
                        QueueSource(speedDialWidgetLabel, PlaybackSourceType.HOME, videoId),
                    )
                }
            }
        }
        SpeedDialWidget.handled()
    }

    // ---- Album / playlist menu ----

    /**
     * Holding an album or playlist card, wherever one is drawn.
     *
     * Artists are left out. An artist page is a selection of their work rather
     * than a running order, and "add Radiohead to the queue" has no answer that
     * isn't a guess — so holding an artist card does nothing, as it did before.
     */
    val onBrowseLongPress: (ShelfItem) -> Unit = { item ->
        val id = item.browseId
        val type = id?.let { viewModel.browseTypeOf(it) }
        if (id != null && type != BrowseType.ARTIST) {
            openBrowseMenu(
                BrowseTarget(
                    browseId = id,
                    title = item.title,
                    subtitle = item.subtitle,
                    thumbnailUrl = item.thumbnailUrl,
                    type = type ?: BrowseType.OTHER,
                    downloadId = downloadIdFor(id),
                ),
            )
        }
    }

    /**
     * The track a song card stands for, or null if the card is a collection.
     *
     * The card's own subtitle is billed as "Song • Chelsea Wolfe"; only the
     * credit belongs in the field the player, mini player and everything
     * downstream read.
     */
    val shelfSong: (ShelfItem) -> Song? = { item ->
        item.videoId?.let { videoId ->
            Song(
                videoId = videoId,
                title = item.title,
                artist = InnertubeParser.artistFromSubtitle(item.subtitle),
                thumbnailUrl = item.thumbnailUrl,
                isVideo = item.isVideo,
                isLive = item.isLive,
                liveViewersText = item.liveViewersText,
            )
        }
    }

    val liveStationsLabel = stringResource(R.string.live_stations)
    val startLiveStations: (List<ShelfItem>, Int, QueueSource) -> Unit = { items, startIndex, source ->
        playRequestGeneration++
        activeRadioSeed = null
        val songs = items.mapNotNull { item ->
            shelfSong(item)?.copy(
                isLive = true,
                isVideo = true,
                playbackSource = source.title,
                playbackSourceType = source.type,
                playbackSourceId = source.id,
            )
        }
        val clickedVideoId = items.getOrNull(startIndex)?.videoId
        val songIndex = clickedVideoId
            ?.let { id -> songs.indexOfFirst { it.videoId == id } }
            ?.takeIf { it >= 0 }
            ?: startIndex.coerceIn(0, (songs.size - 1).coerceAtLeast(0))
        songs.getOrNull(songIndex)?.videoId?.let { keepVideoId = it }
        scope.launch {
            if (songs.isEmpty() || refusedByHost()) return@launch
            val c = controller ?: return@launch
            c.playLiveStations(songs, songIndex)
        }
    }

    /**
     * Holding a card on a feed whose shelves mix tracks with collections —
     * Quick picks and Recently played are songs, Listen again is either.
     *
     * [onBrowseLongPress] alone answered only half of them: a track card
     * carries a videoId and no browse id, so holding one fell through its
     * null check and nothing opened. Dispatched on the same test as the tap
     * below, so a card that plays a song offers the track menu and a card that
     * opens a page offers the album / playlist one.
     */
    val onShelfLongPress: (ShelfItem) -> Unit = { item ->
        val song = shelfSong(item)
        if (song != null) openSongMenu(song) else onBrowseLongPress(item)
    }

    /**
     * Hands [action] the target's whole track list.
     *
     * A card has no tracks behind it — its page was never opened — so the
     * listing is fetched first, all of it, and the menu that asked has already
     * closed by the time it lands. A release page's overflow passes the rows it
     * is already showing and this is immediate.
     *
     * Album rows arrive with no album name of their own, the same way they do on
     * the page (see `withAlbum` below), so the title is stamped on here too —
     * otherwise a track queued from an album card reaches the player and the
     * download folder with nothing to file it under.
     */
    val withBrowseSongs: (BrowseTarget, (List<Song>) -> Unit) -> Unit = { target, action ->
        val stamp: (List<Song>) -> Unit = { songs ->
            action(
                songs.map { song ->
                    song.copy(
                        albumName = if (target.type == BrowseType.ALBUM) {
                            song.albumName ?: target.title
                        } else {
                            song.albumName
                        },
                        playbackSource = target.title,
                        playbackSourceType = PlaybackSourceType.BROWSE,
                        playbackSourceId = target.browseId,
                    )
                },
            )
        }
        when {
            target.songs.isNotEmpty() -> stamp(target.songs)
            target.browseId == null ->
                Toast.makeText(context, context.getString(R.string.no_tracks_here), Toast.LENGTH_SHORT).show()
            else -> viewModel.collectSongs(target.browseId, target.thumbnailUrl) { result ->
                result.fold(
                    onSuccess = stamp,
                    onFailure = {
                        val message = it.message ?: context.getString(R.string.couldnt_load_tracks)
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    },
                )
            }
        }
    }

    // ---- Downloads ----
    // Two permissions, and never both on one device: writing to the shared
    // Music folder needs storage access below API 29 and none at all from
    // 29 on, where MediaStore grants an app its own rows; notifications are
    // only asked for from API 33. So the branches below are mutually exclusive
    // by SDK level, and nothing here can stack two dialogs on each other.
    var downloadPending by remember { mutableStateOf<List<Song>>(emptyList()) }
    /**
     * What the pending batch was asked for as, held alongside it for the same
     * reason: the storage-permission dialog is a round trip through another
     * process, and the release has to survive it or a whole album granted
     * permission arrives as forty loose tracks.
     */
    var downloadPendingFrom by remember { mutableStateOf<DownloadTarget?>(null) }
    var pendingOfflineLyricsPrompt by remember { mutableStateOf<Pair<List<Song>, DownloadTarget?>?>(null) }
    var pendingPlaylistOfflineLyricsId by remember { mutableStateOf<String?>(null) }
    val notifyPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* Refusing costs the progress notification, not the download. */ }
    var pendingPlaylistUpdate by remember { mutableStateOf<String?>(null) }
    fun updatePlaylistDownloads(browseId: String) {
        val record = Downloads.collectionFor(browseId) ?: return
        viewModel.playlistDownloadSync.refresh(record.id) { result ->
            val message = when (result) {
                PlaylistDownloadUpdate.UPDATED -> R.string.playlist_downloads_updated
                PlaylistDownloadUpdate.UP_TO_DATE -> R.string.playlist_downloads_up_to_date
                PlaylistDownloadUpdate.WAIT_FOR_NETWORK -> R.string.playlist_downloads_wait_network
                PlaylistDownloadUpdate.WRONG_PROFILE -> R.string.playlist_downloads_wrong_profile
                PlaylistDownloadUpdate.STORAGE_PERMISSION -> R.string.storage_required_save
                PlaylistDownloadUpdate.FAILED -> R.string.playlist_downloads_update_failed
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }
    val playlistUpdatePermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val id = pendingPlaylistUpdate
        pendingPlaylistUpdate = null
        if (granted && id != null) updatePlaylistDownloads(id)
    }
    val requestPlaylistDownloadUpdate: (String) -> Unit = { id ->
        if ((AppSettings.exportDownloads.value || (AppSettings.saveToCustomDownloadLocation.value && !DownloadStore.usesCustomSafTree())) &&
            DownloadStore.needsLegacyPermission() &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingPlaylistUpdate = id
            playlistUpdatePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            updatePlaylistDownloads(id)
        }
    }
    val storagePermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val songs = downloadPending
        val from = downloadPendingFrom
        downloadPending = emptyList()
        downloadPendingFrom = null
        when {
            songs.isEmpty() -> Unit
            granted -> {
                val managed = from?.let { Downloads.collectionFor(it.id)?.syncProfile } ==
                    viewModel.playlistDownloadProfile()
                songs.forEach { Downloads.enqueue(context, it, from?.title, managedPlaylist = managed) }
                if (from != null) Downloads.markRequested(from.id, songs.map { it.videoId })
            }
            // The one case where refusing is fatal: below API 29 there is no
            // other way to reach the Music folder.
            else -> Toast
                .makeText(context, context.getString(R.string.storage_required_save), Toast.LENGTH_SHORT)
                .show()
        }
    }
    val audioImportPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            AudioImportLink.importUri(context, uri)
        }
    }
    DisposableEffect(audioImportPicker) {
        AndroidPlayerHost.onLaunchAudioImportPicker = {
            audioImportPicker.launch(arrayOf("audio/*"))
        }
        onDispose {
            AndroidPlayerHost.onLaunchAudioImportPicker = null
        }
    }
    val audioImportState by AudioImportLink.state.collectAsStateWithLifecycle()

    val csvImportPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val displayName = context.contentResolver.query(
                        uri,
                        arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                        null,
                        null,
                        null,
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    }?.takeIf { it.isNotBlank() }
                        ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                        ?: "Imported Playlist.csv"
                    val raw = context.contentResolver.openInputStream(uri)
                        ?.bufferedReader()
                        ?.use { it.readText() }
                        .orEmpty()
                    val parsed = CsvPlaylistParser.parse(raw)
                    Triple(displayName, displayName.substringBeforeLast('.').ifBlank { displayName }, parsed)
                }
            }
            result.onSuccess { (fileName, defaultTitle, parsed) ->
                if (parsed.tracks.isEmpty()) {
                    showQueueNotice(context.getString(R.string.csv_import_no_songs))
                } else {
                    csvImportDraft = CsvImportDraft(
                        fileName = fileName,
                        defaultTitle = defaultTitle,
                        parsed = parsed,
                    )
                }
            }.onFailure { err ->
                showQueueNotice(context.getString(R.string.csv_import_failed, err.message.orEmpty()))
            }
        }
    }

    val mediaPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasStoragePermission = granted
        if (granted) {
            viewModel.reloadLocalDetail(ON_DEVICE_BROWSE_ID)
            viewModel.reloadLocalDetail("local:all")
            viewModel.reloadLocalDetail("local:downloads")
            viewModel.loadLibrarySongs()
            viewModel.refreshOfflineHome()
        } else {
            Toast.makeText(context, context.getString(R.string.storage_required_read), Toast.LENGTH_SHORT).show()
        }
    }
    val mediaPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    // The Search tab's Local source reads the Local Music folder, so it asks
    // for the same permission opening that folder does.
    val onSearchSourceChange: (SearchSource) -> Unit = { source ->
        if (source == SearchSource.LOCAL &&
            !AppSettings.hasAnyLocalFolderAccess(LocalMediaRepository.hasStoragePermission(context))
        ) {
            mediaPermissionLauncher.launch(mediaPermission)
        }
        viewModel.setSearchSource(source)
    }
    // Shared by the Library tab itself and by a shelf's "Show all" page, so a
    // card opens the same way from either.
    val onLibraryItemClick: (ShelfItem) -> Unit = { item ->
        item.browseId?.let { id ->
            if (id == SPOTIFY_BROWSE_ID) {
                showSpotify = true
                return@let
            }
            // Left set rather than cleared: a card opened from a shelf's
            // "Show all" page stacks a detail page over it exactly as one
            // opened from the Library tab stacks over that, so back from the
            // release lands on the grid rather than skipping past it. Every
            // place that reads `libraryShowAll` alongside `detail` favours
            // `detail` while both are set — see the AnimatedContent below.
            viewModel.openDetail(
                browseId = id,
                title = item.title,
                subtitle = item.subtitle,
                thumbnailUrl = item.thumbnailUrl,
            )
        }
    }
    // Takes a list so a single tap on an album/playlist header can queue the
    // whole thing — the permission dance only needs to happen once for the
    // batch, not once per track.
    //
    // [from] is what the list *is*, when it is a release rather than a
    // selection: an album or a playlist. It is recorded whole, so the Downloads
    // page can offer the thing that was tapped back rather than the forty rows
    // it decomposed into — see [Downloads.rememberCollection]. Null for a single
    // track, which is not a release however many of them are asked for one at a
    // time.
    val executeDownloadNow: (List<Song>, DownloadTarget?) -> Unit = download@{ requested, from ->
        if (from?.playlist == true && Downloads.collectionFor(from.id)?.syncProfile != null) {
            requestPlaylistDownloadUpdate(from.id)
            return@download
        }
        val saved = Downloads.saved.value
        // Already on disk, and already queued or running: neither needs asking
        // again. What's left is what a tap on "Download" actually means.
        //
        // The release's cover is stamped onto any row that hasn't got one, as a
        // last check before the tap becomes a file.
        //
        // An album page bills its artwork once, in the header — its track rows
        // carry no thumbnail at all, see [InnertubeParser.parseResponsiveListItem]
        // — and a row that reaches [MediaTagger.artworkFor] with a null url is a
        // track saved with no cover in the file and none in [SavedSongMetadata]
        // either, so nothing downstream can draw one afterwards.
        // `MainViewModel.withArtwork` normally fills those in as a page loads and
        // covers the usual route here; this is the backstop for a list that
        // reached this function some other way, and it is worth having precisely
        // because the failure is silent and permanent — the file is written
        // without a cover, and re-downloading adopts the untagged copy rather
        // than replacing it.
        val songs = requested
            .filter { it.videoId !in saved }
            .map { song ->
                val cover = from?.thumbnailUrl
                if (song.thumbnailUrl.isNullOrBlank() && !cover.isNullOrBlank()) {
                    song.copy(thumbnailUrl = cover)
                } else {
                    song
                }
            }
        // Asked here as well as inside [Downloads.enqueue] — not instead of it.
        // Enqueue is the invariant and has to refuse whoever calls it, including
        // the storage-permission continuation below, which resumes long enough
        // after this check for the connection to have changed under it. This is
        // the one place that knows the tap was for forty tracks and can say so
        // once, rather than leaving forty identical failed rows to be read.
        val blocked = songs.isNotEmpty() && !AppSettings.downloadsAllowedNow
        // Recorded for everything that was asked for, not just what still has to
        // be fetched: a release whose tracks are already on the device is still
        // that release, and the point of the record is to group them. Skipped
        // only when the whole batch was refused, since then there will be
        // nothing on disk for it to group.
        if (from != null && !blocked) {
            val profile = viewModel.playlistDownloadProfile().takeIf {
                from.playlist && isSyncableYouTubePlaylist(from.id)
            }
            Downloads.rememberCollection(from, requested, profile)
            if (Downloads.collectionFor(from.id)?.syncProfile == null) {
                Downloads.keepDownloads(requested.map { it.videoId })
            }
            // A collection cover is not part of any audio file. Cache the
            // header image separately so its Downloads card still has artwork
            // with no connection, then atomically replace the remote URL in
            // the persisted collection record.
            if (!from.thumbnailUrl.isNullOrBlank()) {
                scope.launch(Dispatchers.IO) {
                    MediaTagger.cacheArtwork(context.applicationContext, from.thumbnailUrl)
                        ?.let { Downloads.rememberCollectionArtwork(from.id, it) }
                }
            }
        }
        if (from == null && !blocked) Downloads.keepDownloads(requested.map { it.videoId })
        if (songs.isNotEmpty() && !blocked) {
            val needsStorage = (AppSettings.exportDownloads.value || (AppSettings.saveToCustomDownloadLocation.value && !DownloadStore.usesCustomSafTree())) &&
                DownloadStore.needsLegacyPermission() &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                ) != PackageManager.PERMISSION_GRANTED

            // Asked for here rather than at launch because here is where it means
            // something: a download is the first thing this app does that the user
            // is expected to walk away from.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }

            if (needsStorage) {
                downloadPending = songs
                downloadPendingFrom = from
                storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            } else {
                val managed = from?.let { Downloads.collectionFor(it.id)?.syncProfile } ==
                    viewModel.playlistDownloadProfile()
                songs.forEach { Downloads.enqueue(context, it, from?.title, managedPlaylist = managed) }
                if (from != null) Downloads.markRequested(from.id, songs.map { it.videoId })
            }
        }
        when {
            // The row's own icon reports a queued download, so a single tap
            // normally needs no toast — but a refused one leaves the row exactly
            // as it was, and a button that visibly does nothing is worse than a
            // long message. So this one is said whatever the count.
            blocked -> DialToasts.show(
                context.getString(R.string.wifi_only_download_refusal),
                ToastGlyph.WIFI_OFF,
            )
            requested.size > 1 -> {
                val message = if (songs.isEmpty()) {
                    context.getString(R.string.already_downloaded)
                } else {
                    context.resources.getQuantityString(
                        R.plurals.downloading_song_count,
                        songs.size,
                        songs.size,
                    )
                }
                DialToasts.show(
                    message,
                    if (songs.isEmpty()) ToastGlyph.INFO else ToastGlyph.DOWNLOAD,
                )
            }
            songs.size == 1 -> DialToasts.show(
                context.getString(R.string.toast_download_started),
                ToastGlyph.DOWNLOAD,
            )
        }
    }
    val startDownload: (List<Song>, DownloadTarget?) -> Unit = start@{ requested, from ->
        if (from?.playlist == true && Downloads.collectionFor(from.id)?.syncProfile != null) {
            if (!AppSettings.downloadLyricsOffline.value && !AppSettings.neverAskDownloadLyricsOffline.value) {
                pendingPlaylistOfflineLyricsId = from.id
                return@start
            }
            requestPlaylistDownloadUpdate(from.id)
            return@start
        }
        val saved = Downloads.saved.value
        val uncached = requested.filter { it.videoId !in saved }
        val blocked = uncached.isNotEmpty() && !AppSettings.downloadsAllowedNow
        if (uncached.isNotEmpty() &&
            !blocked &&
            !AppSettings.downloadLyricsOffline.value &&
            !AppSettings.neverAskDownloadLyricsOffline.value
        ) {
            pendingOfflineLyricsPrompt = requested to from
            return@start
        }
        executeDownloadNow(requested, from)
    }
    /**
     * One track on its own, which is never a release.
     *
     * A track reached through AutoPlay or a radio queue often has no duration
     * string at all — YouTube's watch-queue rows don't always send
     * `lengthText` — while the player itself knows exactly how long the same
     * track runs once it has loaded. Backfilled from there when it's the song
     * on screen, so downloading it isn't handed a duration of zero and
     * silently skipped for lyrics — see [LyricsTag.forTrack].
     */
    val downloadSong: (Song) -> Unit = { song ->
        val withDuration = if (song.durationMillis() <= 0L &&
            player.song?.videoId == song.videoId && player.durationMs > 0L
        ) {
            song.copy(durationText = formatDurationText(player.durationMs))
        } else {
            song
        }
        startDownload(listOf(withDuration), null)
    }

    val executeSongSwipeAction: (SongSwipeAction, Song) -> Unit = { action, song ->
        when (action) {
            SongSwipeAction.PLAY_NEXT -> playNext(song)
            SongSwipeAction.ADD_TO_QUEUE -> addToQueue(song)
            SongSwipeAction.TOGGLE_LIKE -> {
                val wasLiked = viewModel.likeStatusOf(song.videoId) == LikeStatus.LIKE
                viewModel.toggleLike(song.videoId)
                DialToasts.show(
                    context.getString(if (wasLiked) R.string.toast_unliked else R.string.toast_liked),
                    if (wasLiked) ToastGlyph.REMOVED else ToastGlyph.DONE,
                )
            }
            SongSwipeAction.DOWNLOAD -> downloadSong(song)
            SongSwipeAction.REMOVE_FROM_PLAYLIST ->
                showQueueNotice(context.getString(R.string.cannot_remove_not_in_playlist))
            SongSwipeAction.OPEN_MENU -> openSongMenu(song)
            SongSwipeAction.NONE -> Unit
        }
    }
    val onSongSwipeRight: (Song) -> Unit = { song ->
        executeSongSwipeAction(AppSettings.songSwipeRightAction.value, song)
    }
    val onSongSwipeLeft: (Song) -> Unit = { song ->
        executeSongSwipeAction(AppSettings.songSwipeLeftAction.value, song)
    }
    val onSongSwipe: (Song) -> Unit = { song ->
        executeSongSwipeAction(AppSettings.songSwipeRightAction.value, song)
    }

    // Content padding leaves room for the frosted bar above and the tab bar
    // (plus mini player) below, so nothing is ever trapped under the glass.
    //
    // The top is measured off the bar rather than guessed at: the bar is pinned
    // under the status bar inset, and that inset varies by device and by window,
    // so a fixed number only ever lines up on the one device it was picked on.
    // See [topBarContentPadding].
    val listPadding = PaddingValues(
        top = topBarContentPadding(),
        bottom = if (hasPlayerSong) 210.dp else 140.dp,
    )

    // What colour the page currently under the bars is. The fades either end
    // of the screen are flat colour wherever their blur has least to say, so
    // handing them the theme's background puts a black band on a page that is
    // washed in an artwork's colour instead. Off a detail page this resolves
    // to the theme's background anyway, which is exactly right there.
    //
    // An artist page is coloured from Apple's art when it has some, so this has
    // to read the same source the page does or the bars stay the YouTube photo's
    // colour while the page beneath them has moved on.
    val appleArtVersion by AppleArtistArtRepository.updates.collectAsStateWithLifecycle()
    val detailApple = remember(detail?.title, detail?.type, appleArtVersion) {
        detail?.takeIf { it.type == BrowseType.ARTIST }
            ?.let { AppleArtistArtRepository.cached(it.title) }
    }
    val detailPalette = rememberArtworkPalette(
        imageUrl = detailApple?.heroUrl ?: detail?.thumbnailUrl,
        keyColors = detailApple?.keyColors(),
    )

    // One set of numbers for the cards, the page, the stories and the shared
    // picture, so they cannot disagree. Read while any of them is on screen —
    // which includes the Library tab, since the cards live at the top of it.
    // See [rememberReplayState].
    val replayOpen = showReplay || replayStory != null || showReplayShare ||
        (libraryReplayVisible && selectedTab == TAB_LIBRARY && detail == null && !showSettings)
    val replayDurationFormat by AppSettings.replayDurationFormat.collectAsStateWithLifecycle()
    val (replay, setReplayPeriod) = rememberReplayState(replayOpen)
    val replayCards = remember(replay.summary, replayDurationFormat) {
        replay.summary?.takeUnless { it.isEmpty }?.cards(context, replayDurationFormat).orEmpty()
    }
    val replayYear = com.music.bitchord.ui.replay.year.rememberReplayYear(
        active = selectedTab == TAB_HOME || yearStoryOpen,
    )
    val replayYearDescription = replayYear?.let {
        stringResource(R.string.replay_year_open, it.year.toString())
    }
    val replayYearBadge = remember(replayYear, replayYearDescription) {
        replayYear?.let { year ->
            com.music.bitchord.ui.screens.ReplayYearBadge(
                year = year.year,
                artworkUrl = year.data.summary.songs.firstOrNull()?.song?.thumbnailUrl,
                contentDescription = replayYearDescription.orEmpty(),
                onOpen = { yearStoryOpen = true },
            )
        }
    }
    LaunchedEffect(yearStoryOpen) { if (yearStoryOpen) controller?.pause() }

    // ---- The track in the player ----
    // Whatever started this track knew its title and its artwork, but rarely
    // which album or artist page it belongs to. Fill that in while the player
    // is actually up — when the sheet is raised, so playing an album from the
    // mini player still costs nothing.
    val playerShowing = showNowPlaying
    var links by remember { mutableStateOf<Song?>(null) }
    LaunchedEffect(player.song?.videoId, playerShowing) {
        links = null
        linksLoading = false
        if (!playerShowing) return@LaunchedEffect
        val current = player.song ?: return@LaunchedEffect
        if (current.albumId != null && current.artistId != null) return@LaunchedEffect
        linksLoading = true
        links = YtMusicRepository.trackLinks(current.videoId).getOrNull()
        linksLoading = false
    }
    val playerSong = player.song?.let { current ->
        val extra = links?.takeIf { it.videoId == current.videoId } ?: return@let current
        current.copy(
            artistId = current.artistId ?: extra.artistId,
            albumId = current.albumId ?: extra.albumId,
            albumName = current.albumName ?: extra.albumName,
        )
    }
    // The three-dot menu snapshots the track into songActions when it's opened,
    // so a menu opened before the lookup above resolves would otherwise be
    // stuck without album/artist rows even after the ids come in. Keep it in
    // sync while it's showing this track.
    val playerRemoteArt = rememberRemoteArtworkUrl(player.song)
    LaunchedEffect(pendingVersionTargetIsVideo, switchingAudioVersion, versionAlignmentInProgress) {
        if (pendingVersionTargetIsVideo != null && !switchingAudioVersion && !versionAlignmentInProgress) {
            delay(400L)
            pendingVersionTargetIsVideo = null
        }
    }

    LaunchedEffect(player.song?.videoId, playerRemoteArt, playerSong, menuFromPlayer) {
        if (playerSong != null && (
                songActions?.videoId == playerSong.videoId ||
                    (menuFromPlayer && songActions != null && (
                        convertedAudioId == playerSong.videoId ||
                            convertedVideoId == playerSong.videoId ||
                            keepVideoId == playerSong.videoId
                        ))
                )
        ) {
            songActions = playerSong
        }
        AppSettings.activeTrackArtworkUrl.value = playerRemoteArt ?: playerSong?.thumbnailUrl
        AppSettings.activeTrackTitle.value = playerSong?.title ?: player.song?.title
        AppSettings.activeTrackArtist.value = playerSong?.artists?.joinToString { it.name } ?: player.song?.artists?.joinToString { it.name }
    }
    LaunchedEffect(songActions?.videoId, menuFromPlayer) {
        val target = songActions
        if (target == null || menuFromPlayer || target.isLocal || target.videoId.isBlank() || target.videoId.startsWith("local:")) {
            menuLinksLoading = false
            return@LaunchedEffect
        }
        if (target.albumId != null && target.artistId != null) {
            menuLinksLoading = false
            return@LaunchedEffect
        }
        menuLinksLoading = true
        val resolved = YtMusicRepository.trackLinks(target.videoId).getOrNull()
        menuLinksLoading = false
        if (resolved != null && songActions?.videoId == target.videoId) {
            songActions = target.copy(
                artistId = target.artistId ?: resolved.artistId,
                albumId = target.albumId ?: resolved.albumId,
                albumName = target.albumName ?: resolved.albumName,
            )
        }
    }

    val resolveAudioVersionToggle: (Song) -> Pair<Boolean, (() -> Unit)?> = { song ->
        buildAudioVersionToggle(
            song = song,
            hasAlternateVersion = hasAlternateVersion,
            switchingAudioVersion = switchingAudioVersion,
            versionAlignmentInProgress = versionAlignmentInProgress,
            pendingVersionTargetIsVideo = pendingVersionTargetIsVideo,
            optimisticVersionSong = optimisticVersionSong,
            convertedFromVideo = convertedFromVideo,
            convertedFromAudio = convertedFromAudio,
            convertedAudioId = convertedAudioId,
            convertedVideoId = convertedVideoId,
            keepVideoId = keepVideoId,
            currentMediaId = controller?.currentMediaItem?.mediaId,
            hasController = controller != null,
            scope = scope,
            onSetPendingTarget = { pendingVersionTargetIsVideo = it },
            onSetKeepVideoId = { keepVideoId = it },
            onSetConvertedFromVideo = { convertedFromVideo = it },
            onSetConvertedAudioId = { convertedAudioId = it },
            onSetConvertedFromAudio = { convertedFromAudio = it },
            onSetConvertedVideoId = { convertedVideoId = it },
            onSetOptimisticVersionSong = { optimisticVersionSong = it },
            onSwapToVersion = { controller?.swapToVersion(it) },
            onSwitchToMusicOnly = { switchToMusicOnly(it, pauseWhileResolving = false) },
            onSwitchToVideo = { switchToVideo(it, pauseWhileResolving = false) },
        )
    }

    // The player's whole parameter list, kept apart from the sheet that
    // mounts it so the sheet's own setup reads on its own.
    val nowPlaying: @Composable (Song) -> Unit = { song ->
        val queueSaveState by viewModel.queuePlaylistSave.collectAsStateWithLifecycle()
        val effectiveSong = optimisticVersionSong?.takeIf {
            it.videoId == convertedAudioId || it.videoId == convertedVideoId || it.videoId == keepVideoId ||
            it.videoId == YtMusicRepository.cachedAudioVersion(song.videoId)?.videoId ||
            it.videoId == YtMusicRepository.cachedVideoVersion(song.videoId)?.videoId
        } ?: song
        val displayedSong = activeRadioSeed
            ?.takeIf { (videoId, _) -> effectiveSong.radioName == null && videoId == effectiveSong.videoId }
            ?.let { (videoId, name) ->
                effectiveSong.copy(
                    radioName = name,
                    playbackSource = name,
                    playbackSourceType = PlaybackSourceType.SHARED_LINK,
                    playbackSourceId = videoId,
                )
            }
            ?: effectiveSong
        val playedBy = partyState
            .takeIf {
                it.inParty && it.playback.track?.videoId == displayedSong.videoId
            }
            ?.playback
            ?.let { playback ->
                playback.startedByName?.takeIf(String::isNotBlank)
                    ?: partyState.members.firstOrNull {
                        it.memberId == playback.startedBy
                    }?.displayName?.takeIf(String::isNotBlank)
            }
        val (playerIsAudioVersion, onTogglePlayerVersion) = resolveAudioVersionToggle(song)
        NowPlayingScreen(
            song = displayedSong,
            playedBy = playedBy,
            accountName = account?.name,
            windowWidth = windowWidth,
            windowHeight = windowHeight,
            isPlaying = player.isPlaying,
            isLoading = playPauseBusy,
            position = player.position,
            durationMs = player.durationMs,
            isLive = player.isLive,
            isSeekable = player.isSeekable,
            isAtLiveEdge = player.isAtLiveEdge,
            liveOffsetMs = player.liveOffsetMs,
            onJumpToLive = { controller?.seekToDefaultPosition() },
            audioVersionSwitching = switchingAudioVersion,
            qualityUpgraded = player.isQualityUpgraded,
            onPlayPause = {
                togglePlayPause()
            },
            onNext = { controller?.seekToNextMediaItem() },
            onPrevious = {
                if (player.isLive) controller?.seekToPreviousMediaItem() else controller?.seekToPrevious()
            },
            onBlockedControl = showHostOnlyNotice,
            onSeekFraction = { fraction ->
                controller?.let { p ->
                    if (player.isLive || p.isCurrentMediaItemLive) {
                        if (!player.isSeekable) return@let
                        if (fraction >= 0.97f) {
                            p.seekToDefaultPosition()
                            return@let
                        }
                        val liveEdge = com.music.bitchord.playback.liveEdgePositionMs(p)
                        if (liveEdge > 0L) {
                            p.seekTo((fraction * liveEdge).toLong().coerceIn(0L, liveEdge))
                        }
                        return@let
                    }
                    if (!p.isCurrentMediaItemSeekable) return@let
                    // Read at the moment of the seek, not from the
                    // polled snapshot the screen draws with: a track
                    // change updates the current item before it updates
                    // the duration, so a fraction dropped seconds after
                    // a transition would otherwise be scaled by the
                    // previous song's length.
                    val duration = p.duration
                    if (duration > 0) {
                        p.seekTo(
                            (fraction * duration).toLong()
                                .coerceIn(0L, (duration - SEEK_END_GUARD_MS).coerceAtLeast(0L)),
                        )
                    }
                }
            },
            onSeek = { target ->
                controller?.let { p ->
                    if (!p.isCurrentMediaItemSeekable) return@let
                    // Clamped here rather than at each caller because
                    // not every caller can clamp. The scrubber's target
                    // is a fraction of the duration and cannot overrun,
                    // but a tapped lyric line seeks to a timestamp from
                    // whichever transcription matched on title, artist
                    // and duration — and a match against a slightly
                    // longer master puts every line late, so a tap near
                    // the end asks for a position past the end of this
                    // stream. Media3 answers that by clamping to the
                    // final millisecond, which ends the track and starts
                    // the next one: tapping the last line of a song
                    // skipped it.
                    val duration = p.duration
                    p.seekTo(
                        if (duration > 0) {
                            target.coerceIn(0L, (duration - SEEK_END_GUARD_MS).coerceAtLeast(0L))
                        } else {
                            target.coerceAtLeast(0L)
                        },
                    )
                }
            },
            queue = player.queue,
            queueIndex = player.queueIndex,
            hasPrevious = player.hasPrevious,
            hasNext = player.hasNext,
            repeatMode = player.repeatMode,
            shuffleEnabled = shuffleEnabled,
            autoplayEnabled = autoplayEnabled,
            signedIn = signedIn,
            likeStatus = likeStatuses[song.videoId] ?: LikeStatus.INDIFFERENT,
            onToggleLike = {
                val wasLiked = (likeStatuses[song.videoId] ?: LikeStatus.INDIFFERENT) == LikeStatus.LIKE
                viewModel.toggleLike(song.videoId)
                if (signedIn) {
                    DialToasts.show(
                        context.getString(if (wasLiked) R.string.toast_unliked else R.string.toast_liked),
                        if (wasLiked) ToastGlyph.REMOVED else ToastGlyph.DONE,
                    )
                }
            },
            onToggleDislike = {
                val previousStatus = viewModel.toggleDislike(song.videoId)
                if (
                    previousStatus != null &&
                    shouldSkipAfterDislike(
                        previousStatus = previousStatus,
                        targetVideoId = song.videoId,
                        currentVideoId = player.song?.videoId,
                    )
                ) {
                    controller?.seekToNextMediaItem()
                }
            },
            // The service owns both the queue and the Shuffle state. Keeping
            // the toggle on that side prevents the UI from changing the icon
            // before its asynchronous reorder command has actually landed.
            onToggleShuffle = { controller?.toggleShuffle() },
            onCycleRepeat = {
                controller?.let {
                    val next = when (it.repeatMode) {
                        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                        else -> Player.REPEAT_MODE_OFF
                    }
                    // Persist the new repeat mode so it survives app restarts.
                    AppSettings.setRepeatMode(next)
                    // Nothing else to do here: PlaybackService watches the
                    // repeat mode itself and takes AutoPlay's tracks out of
                    // the queue for the duration of repeat-all — and, unlike
                    // this screen, is still around to put them back when the
                    // loop ends.
                    it.repeatMode = next
                }
            },
            onToggleAutoplay = {
                // PlaybackService owns the setting and queue extension so
                // this path and the notification use exactly one loader.
                controller?.toggleAutoplay()
            },
            onJumpTo = { index ->
                controller?.let { c ->
                    QueueCoordinator.jumpToQueueItem(c, index, player.queue)
                }
            },
            onPlayNext = playNext,
            queueTools = NowPlayingQueueTools(
                onQueue = { songs, next ->
                    if (songs.size == 1) {
                        if (next) playNext(songs.single()) else addToQueue(songs.single())
                    } else {
                        queueSongs(songs, next)
                    }
                },
                search = { query, category -> YtMusicRepository.search(query, category) },
                loadAlbum = { album -> YtMusicRepository.allSongs(album.browseId, requireComplete = true) },
                onSave = {
                    viewModel.prepareQueuePlaylistSave(player.queue, player.queueIndex)
                    queueSaveOpen = true
                },
                saveOpen = queueSaveOpen && queueSaveState != null,
                // Hosted in renderPlaylistOverlays so it shares the in-window player/page backdrop.
                saveContent = {},
            ),
            onRemoveFromQueue = { controller?.removeMediaItem(it) },
            onMoveInQueue = { from, to -> controller?.moveMediaItem(from, to) },
            onQueueDragActiveChange = { active -> controller?.setQueueDragActive(active) },
            // The enriched copy, not player.song — otherwise the menu
            // hides the album and artist rows even once their browse
            // ids have been resolved.
            onOpenMenu = {
                menuFromPlayer = true
                songMenuOrigin = null
                songMenuAnchor = MenuAnchor.consume()
                songActions = song
            },
            onShareSong = {
                shareSongTarget = song
            },
            isDownloaded = song.videoId in savedDownloads,
            downloadState = when (val activeDownload = activeDownloads[song.videoId]) {
                is DownloadState.Queued -> PlayerDownloadUiState.Queued
                is DownloadState.Running -> PlayerDownloadUiState.Downloading(activeDownload.fraction)
                is DownloadState.Failed -> PlayerDownloadUiState.Failed(activeDownload.reason)
                null -> if (song.videoId in savedDownloads) {
                    PlayerDownloadUiState.Downloaded
                } else {
                    PlayerDownloadUiState.Idle
                }
            },
            onDownloadSong = {
                when (activeDownloads[song.videoId]) {
                    is DownloadState.Queued,
                    is DownloadState.Running,
                    -> Downloads.cancel(song.videoId)
                    is DownloadState.Failed -> {
                        Downloads.dismissFailure(song.videoId)
                        downloadSong(song)
                    }
                    null -> downloadSong(song)
                }
            },
            isAudioVersion = playerIsAudioVersion,
            onToggleAudioVersion = onTogglePlayerVersion,
            onAddToPlaylist = {
                viewModel.loadPlaylists()
                playlistTarget = song
            },
            onOpenAlbum = { id ->
                dismissPlayer()
                viewModel.openDetail(
                    id,
                    song.albumName ?: song.title,
                    song.artist,
                    song.thumbnailUrl,
                    BrowseType.ALBUM,
                )
            },
            // A credit with a channel id opens that channel straight away.
            // YouTube does not give one to every credited artist - on a two-artist
            // track it linked only the first, and neither the byline nor the
            // album header had the second - so the rest go by name, through a
            // lookup that opens a page only when the answer is that name
            // exactly. Otherwise nothing opens, which beats opening a stranger.
            //
            // No artwork: this track's cover isn't the artist's
            // picture, and the page fills its own in once loaded.
            onOpenArtist = { id, name ->
                dismissPlayer()
                if (id != null) {
                    viewModel.openDetail(
                        id,
                        name,
                        context.getString(R.string.artist),
                        null,
                        BrowseType.ARTIST,
                    )
                } else {
                    scope.launch {
                        val found = YtMusicRepository.findArtistPageId(name).getOrNull()
                        if (found != null) {
                            viewModel.openDetail(
                                found,
                                name,
                                context.getString(R.string.artist),
                                null,
                                BrowseType.ARTIST,
                            )
                        } else {
                            Toast.makeText(
                                context,
                                context.getString(R.string.couldnt_find, name),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                }
            },
            onOpenPlaybackSource = openSource@{
                val sourceType = displayedSong.playbackSourceType ?: PlaybackSourceType.QUEUE
                val sourceTitle = displayedSong.playbackSource
                    ?: displayedSong.albumName
                    ?: queueLabel
                val sourceId = displayedSong.playbackSourceId

                // A context link is navigation, not another page stacked over
                // Now Playing. Clear the current route before restoring it.
                dismissPlayer()
                viewModel.clearDetail()
                showSettings = false
                showAccountScrobbling = false
                showSources = false
                showListenTogether = false
                showEqualizer = false
                showReplay = false
                settingsSubScreen = null
                transientUi.showHistory = false
                showMelody = false
                showGenres = false
                transientUi.showDiscord = false
                showSpotify = false
                libraryShowAll = null

                when (sourceType) {
                    PlaybackSourceType.BROWSE -> {
                        val id = sourceId ?: return@openSource
                        viewModel.closeMoodGenre()
                        viewModel.openDetail(id, sourceTitle)
                    }
                    PlaybackSourceType.HOME -> {
                        viewModel.closeMoodGenre()
                        selectedTab = TAB_HOME
                    }
                    PlaybackSourceType.SEARCH -> {
                        viewModel.closeMoodGenre()
                        selectedTab = TAB_SEARCH
                    }
                    PlaybackSourceType.HISTORY -> transientUi.showHistory = true
                    PlaybackSourceType.REPLAY -> {
                        replayLandingPage = ReplayStoryPage.INTRO
                        showReplay = true
                    }
                    PlaybackSourceType.EXPLORE -> {
                        if (sourceId == MelodyRules.MELODY_BROWSE_ID) {
                            showMelody = true
                        } else {
                            selectedTab = TAB_RADIO
                        }
                    }
                    PlaybackSourceType.SHARED_LINK -> {
                        val id = sourceId ?: return@openSource
                        context.startActivity(
                            Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://music.youtube.com/watch?v=$id"),
                            ),
                        )
                    }
                    // Handled inside NowPlayingScreen by opening its queue.
                    PlaybackSourceType.QUEUE -> Unit
                }
            },
            lyrics = lyrics,
            lyricsSource = lyricsSource,
            lyricsProviderStates = lyricsProviderStates,
            onSelectLyricsProvider = viewModel::selectLyricsProvider,
            lyricsUnavailable = lyricsChecked && lyrics.isNullOrEmpty(),
            lyricsOffsetOpen = showLyricsOffset,
            onDismissLyricsOffset = { showLyricsOffset = false },
            openPlayAlongNonce = openPlayAlongNonce,
            openCommentsNonce = openCommentsNonce,
            onCustomizePlayerCards = { showPlayerCardsCustomizeDialog = true },
            onListenTogether = {
                // The player is a sheet over the page, so it has to come down
                // for the page to be read at all.
                dismissPlayer()
                showSettings = true
                showListenTogether = true
            },
            onClearQueue = {
                // Keep what's playing and context/autoplay; drop user-queued tracks.
                controller?.let { c ->
                    QueueCoordinator.clearUserQueue(c)
                }
            },
        )
    }

    val currentSong = player.song
    val activeCustomPaletteId by AppSettings.activeCustomPaletteId.collectAsStateWithLifecycle()
    val customPalettes by AppSettings.customPalettes.collectAsStateWithLifecycle()
    val activeCustomPalette = remember(activeCustomPaletteId, customPalettes) {
        activeCustomPaletteId?.let { id -> customPalettes.firstOrNull { it.id == id } }
    }

    val effectiveArtworkUrl = if (activeCustomPalette != null) {
        activeCustomPalette.artworkUrl
    } else {
        currentSong?.thumbnailUrl
    }

    val appBlurImage = rememberFullArtworkBlurImage(
        imageUrl = effectiveArtworkUrl,
        prepare = !reduceDynamicBlur && effectiveArtworkUrl != null,
    )

    val windowBackground = MaterialTheme.colorScheme.background
    val paintBackdrop: ContentDrawScope.() -> Unit = remember(windowBackground, appBlurImage, darkTheme) {
        {
            try {
                if (appBlurImage != null && appBlurImage.width > 0 && appBlurImage.height > 0 && size.width > 1f && size.height > 1f) {
                    val scale = maxOf(size.width / appBlurImage.width.toFloat(), size.height / appBlurImage.height.toFloat())
                    if (scale > 0f) {
                        val srcWidth = (size.width / scale).toInt().coerceIn(1, appBlurImage.width)
                        val srcHeight = (size.height / scale).toInt().coerceIn(1, appBlurImage.height)
                        val srcLeft = ((appBlurImage.width - srcWidth) / 2).coerceIn(0, (appBlurImage.width - srcWidth).coerceAtLeast(0))
                        val srcTop = ((appBlurImage.height - srcHeight) / 2).coerceIn(0, (appBlurImage.height - srcHeight).coerceAtLeast(0))
                        drawImage(
                            image = appBlurImage,
                            srcOffset = androidx.compose.ui.unit.IntOffset(srcLeft, srcTop),
                            srcSize = androidx.compose.ui.unit.IntSize(srcWidth, srcHeight),
                            dstOffset = androidx.compose.ui.unit.IntOffset.Zero,
                            dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()),
                        )
                        drawRect(
                            brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.34f),
                                0.55f to Color.Black.copy(alpha = 0.48f),
                                1f to Color.Black.copy(alpha = 0.64f),
                            ),
                        )
                        val overlayAlpha = if (darkTheme) 0.50f else 0.70f
                        drawRect(if (darkTheme) Color.Black.copy(alpha = overlayAlpha) else windowBackground.copy(alpha = overlayAlpha))
                    } else {
                        drawRect(windowBackground)
                    }
                } else {
                    drawRect(windowBackground)
                }
            } catch (_: Throwable) {
                drawRect(windowBackground)
            }
            drawContent()
        }
    }
    val effectiveAppBackdrop = rememberLayerBackdrop(onDraw = paintBackdrop)
    val pageBackgroundBackdrop = rememberLayerBackdrop()
    val capturePageBgBackdrop = rememberEffectiveSurfaceStyle() == SurfaceStyle.OPTICAL_GLASS_V3 &&
        !reduceDynamicBlur &&
        isGlassSupported()

    CompositionLocalProvider(
        LocalAppBackdrop provides effectiveAppBackdrop,
        LocalPageBackgroundBackdrop provides if (capturePageBgBackdrop) pageBackgroundBackdrop else null,
        LocalAppHazeState provides hazeState,
        LocalCarConnected provides isCarMode,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
        Box(
            Modifier
                .fillMaxSize()
                .then(if (capturePageBgBackdrop) Modifier.layerBackdrop(pageBackgroundBackdrop) else Modifier)
                .background(MaterialTheme.colorScheme.background),
        ) {
            if (!reduceDynamicBlur && appBlurImage != null) {
                FullArtworkBlurBackdrop(
                    image = appBlurImage,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            if (darkTheme) Color.Black.copy(alpha = 0.50f)
                            else MaterialTheme.colorScheme.background.copy(alpha = 0.70f),
                        ),
                )
            }
        }
        // A pushed album/artist/playlist page replaces the tab content but
        // leaves the tab bar and mini player in place.
        // Replay's three layers unwind in the order they were opened. Ahead of
        // every other handler because they are drawn over everything else.
        BackHandler(enabled = showReplayShare) { showReplayShare = false }
        BackHandler(enabled = replayStory != null && !showReplayShare) { replayStory = null }
        BackHandler(
            enabled = showReplay && replayStory == null && !showReplayShare,
        ) {
            if (settingsSubScreen == "replay") {
                // Dismiss Replay overlay and return to SettingsSheet beneath.
                showReplay = false
                settingsSubScreen = null
            } else {
                showReplay = false
            }
        }
        BackHandler(
            enabled = (detail != null && showSpotify) || (detail != null && !showSettings && !showAccountScrobbling && !showSources && !showListenTogether &&
                !showEqualizer && !showReplay),
        ) { viewModel.closeDetail() }
        BackHandler(enabled = selectedMoodGenre != null && detail == null && !showSettings && !showReplay && !showMelody) {
            viewModel.closeMoodGenre()
        }
        BackHandler(enabled = showMelody && detail == null && !showSettings && !showReplay) {
            showMelody = false
        }
        BackHandler(enabled = showGenres && selectedMoodGenre == null && detail == null && !showSettings && !showReplay && !showMelody) {
            showGenres = false
        }
        BackHandler(enabled = showAllLiveStations && detail == null && !showSettings && !showReplay && !showMelody) {
            showAllLiveStations = false
        }
        BackHandler(enabled = transientUi.showDiscord) {
            transientUi.showDiscord = false
        }
        BackHandler(enabled = showSpotify && detail == null) {
            showSpotify = false
        }
        BackHandler(enabled = showAccountScrobbling && !transientUi.showDiscord && !showSpotify) {
            showAccountScrobbling = false
            if (settingsSubScreen == "account_scrobbling") settingsSubScreen = null
        }
        BackHandler(enabled = showSources) {
            showSources = false
            if (settingsSubScreen == "sources") settingsSubScreen = null
        }
        BackHandler(enabled = showListenTogether) {
            showListenTogether = false
            if (settingsSubScreen == "listen_together") settingsSubScreen = null
        }
        BackHandler(enabled = showEqualizer) {
            showEqualizer = false
            if (settingsSubScreen == "equalizer") settingsSubScreen = null
        }
        // One back step out of Settings, or out of any tab but Home, lands on
        // Home rather than exiting — only Home itself hands back to the system,
        // which is what actually closes/minimizes the app.
        BackHandler(enabled = showSettings && currentSettingsSection != null) {
            currentSettingsSection = currentSettingsSection?.parentSection()
        }
        BackHandler(enabled = showSettings && currentSettingsSection == null && !showSpotify && !showAccountScrobbling && !showSources && !showListenTogether && !showEqualizer && !showReplay) {
            showSettings = false
            // Only when Settings was the whole of what was on screen. Opened
            // over Replay or over a release page, closing it reveals that again
            // rather than throwing both away.
            if (detail == null && !showReplay) selectedTab = startTab
        }
        BackHandler(
            enabled = detail == null && !showSettings && !showAccountScrobbling && !showSpotify &&
                !showSources && !showListenTogether && !showEqualizer && !showReplay &&
                !showMelody && !showGenres && selectedMoodGenre == null &&
                selectedTab != startTab,
        ) {
            selectedTab = startTab
        }
        BackHandler(enabled = showDiwaliDialog) { dismissDiwaliDialog() }
        BackHandler(enabled = showUpdateDialog) { showUpdateDialog = false }
        BackHandler(enabled = transientUi.showListenBrainzLogin) { transientUi.showListenBrainzLogin = false }
        BackHandler(enabled = transientUi.showLastfmLogin) { transientUi.showLastfmLogin = false }
        BackHandler(enabled = discordDialog != null) { discordDialog = null }
        BackHandler(enabled = transientUi.editingSource != null) { transientUi.editingSource = null }
        BackHandler(enabled = transientUi.editingPartyServer) { transientUi.editingPartyServer = false }
        BackHandler(enabled = transientUi.editingSignatureApi) { transientUi.editingSignatureApi = false }
        BackHandler(enabled = transientUi.showHistory) { transientUi.showHistory = false }
        // Disabled while a detail page is open over the grid: that one's own
        // BackHandler below has to close first, or back would skip past it
        // straight to Library. See [onLibraryItemClick].
        BackHandler(enabled = libraryShowAll != null && detail == null) { libraryShowAll = null }
        BackHandler(enabled = detailActiveShelf != null) { detailActiveShelf = null }

        // The player is drawn over the page in this same window, so while it
        // is up the page leaves the semantics tree: TalkBack must not walk or
        // activate the song rows and buttons the player covers.
        val pageCoveredByPlayer = showNowPlaying && playerSong != null
        val pageFocusManager = LocalFocusManager.current
        val pageKeyboard = LocalSoftwareKeyboardController.current
        LaunchedEffect(pageCoveredByPlayer) {
            if (pageCoveredByPlayer) {
                pageFocusManager.clearFocus(force = true)
                pageKeyboard?.hide()
            }
        }
        val pageHiddenByPlayer by remember(pageCoveredByPlayer, playerDock, reducePlayerMotion) {
            derivedStateOf {
                pageCoveredByPlayer && (reducePlayerMotion || (playerDock.attached && playerDock.openFraction() >= 1f))
            }
        }
        Row(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(
                        if (pageCoveredByPlayer) Modifier.clearAndSetSemantics {} else Modifier,
                    )
                    .focusProperties {
                        onEnter = { if (pageCoveredByPlayer) cancelFocusChange() }
                    }
                    .focusGroup()
                    .drawWithContent {
                        if (!pageHiddenByPlayer) drawContent()
                    },
            ) {
                val pageDestination = when {
                    showSpotify && detail == null -> "spotify"
                    transientUi.showDiscord -> "discord"
                    transientUi.showHistory -> "history"
                    showMelody && detail == null -> "melody"
                    showGenres && detail == null -> if (selectedMoodGenre != null) "genre:${selectedMoodGenre?.browseId}:${selectedMoodGenre?.params}" else "genres"
                    selectedMoodGenre != null && detail == null -> "genre:${selectedMoodGenre?.browseId}:${selectedMoodGenre?.params}"
                    // `&& detail == null`: a card opened from the grid
                    // stacks a detail page over it exactly as one opened
                    // from the Library tab does — see
                    // [onLibraryItemClick] — so with both set this must
                    // give way to the `detail != null` branch below it
                    // rather than keep showing the grid underneath.
                    libraryShowAll != null && detail == null -> "library_show_all"
                    // When a sub-screen overlay is active, keep SettingsSheet
                    // mounted so its scroll position survives.  The overlay is
                    // rendered below the AnimatedContent block.
                    settingsSubScreen != null -> "settings"
                    showAccountScrobbling -> "account_scrobbling"
                    showSources -> "sources"
                    showListenTogether -> "listen_together"
                    showEqualizer -> "equalizer"
                    // Above Replay, not below it. The top bar's account
                    // button sets `showSettings` from every page including
                    // this one, so with Replay winning the tie the button
                    // was live, hit, and changed nothing on screen.
                    showSettings -> "settings"
                    showReplay -> "replay"
                    detail != null -> detail.browseId
                    else -> "$TAB_KEY$selectedTab"
                }
                LaunchedEffect(pageDestination) {
                    val label = if (detail != null && pageDestination == detail.browseId) {
                        "detail"
                    } else {
                        pageDestination
                    }
                    com.music.bitchord.data.diagnostics.CrashDiagnostics.recordBreadcrumb(
                        "ui.lifecycle",
                        'I',
                        "route:$label",
                    )
                }
                AnimatedContent(
                    targetState = pageDestination,
                    // Tabs swap outright; everything else crossfades.
                    //
                    // A tab is not a place you travel to — the bar is the whole
                    // navigation and it carries its own movement — so a fade
                    // between two of them only ever reads as a stutter. And it
                    // cannot read as anything else: neither page paints a
                    // background, so a crossfade dissolves both through to the
                    // window and the switch dips through a dimmer frame in the
                    // middle. Pushing a page or raising Settings is a real
                    // change of context and keeps the fade.
                    //
                    // "Show all" swapping with the Library tab underneath it is
                    // the same case as a tab swap, not a pushed page: it's still
                    // that tab, just laid out as a grid instead of a row, sharing
                    // its background rather than painting its own — so this one
                    // pair gets the tab's no-fade swap too, in both directions, or
                    // the dip through a dim frame shows up on every hold of a
                    // card there. A card opened *from* the grid is a real page
                    // and keeps the fade, same as one opened from the row.
                    transitionSpec = {
                        if (reducePlayerMotion) {
                            fadeIn(tween(140)) togetherWith fadeOut(tween(140))
                        } else {
                            val tabSwap = initialState.startsWith(TAB_KEY) && targetState.startsWith(TAB_KEY)
                            val libraryTabKey = "$TAB_KEY$TAB_LIBRARY"
                            val libraryShowAllSwap = (initialState == "library_show_all" && targetState == libraryTabKey) ||
                                (targetState == "library_show_all" && initialState == libraryTabKey)

                            if (tabSwap) {
                                val fromIdx = initialState.removePrefix(TAB_KEY).toIntOrNull() ?: 0
                                val toIdx = targetState.removePrefix(TAB_KEY).toIntOrNull() ?: 0
                                val forward = toIdx >= fromIdx
                                val slideDuration = 240
                                val fadeDuration = 180
                                if (forward) {
                                    (slideInHorizontally(tween(slideDuration, easing = FastOutSlowInEasing)) { width -> width / 4 } + fadeIn(tween(fadeDuration))) togetherWith
                                        (slideOutHorizontally(tween(slideDuration, easing = FastOutSlowInEasing)) { width -> -width / 4 } + fadeOut(tween(fadeDuration)))
                                } else {
                                    (slideInHorizontally(tween(slideDuration, easing = FastOutSlowInEasing)) { width -> -width / 4 } + fadeIn(tween(fadeDuration))) togetherWith
                                        (slideOutHorizontally(tween(slideDuration, easing = FastOutSlowInEasing)) { width -> width / 4 } + fadeOut(tween(fadeDuration)))
                                }
                            } else if (libraryShowAllSwap) {
                                (slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { width -> width / 4 } + fadeIn(tween(180))) togetherWith
                                    (slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { width -> -width / 4 } + fadeOut(tween(180)))
                            } else {
                                val isEnteringSubpage = initialState.startsWith(TAB_KEY) && !targetState.startsWith(TAB_KEY)
                                val isReturningToTab = !initialState.startsWith(TAB_KEY) && targetState.startsWith(TAB_KEY)
                                if (isEnteringSubpage) {
                                    (slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { width -> width / 4 } + fadeIn(tween(200))) togetherWith
                                        (slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { width -> -width / 4 } + fadeOut(tween(180)))
                                } else if (isReturningToTab) {
                                    (slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { width -> -width / 4 } + fadeIn(tween(200))) togetherWith
                                        (slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { width -> width / 4 } + fadeOut(tween(180)))
                                } else {
                                    (slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { width -> width / 5 } + fadeIn(tween(180))) togetherWith
                                        (slideOutHorizontally(tween(240, easing = FastOutSlowInEasing)) { width -> -width / 5 } + fadeOut(tween(180)))
                                }
                            }
                        }
                    },
                    modifier = Modifier
                        .then(if (reduceDynamicBlur) Modifier else Modifier.hazeSource(hazeState))
                        .then(
                            if (glassSamplesBackdrop) {
                                Modifier.layerBackdrop(effectiveAppBackdrop)
                            } else {
                                Modifier
                            },
                        )
                        .then(
                            if (useIntegratedDock) {
                                Modifier.nestedScroll(navBarScroll)
                            } else {
                                Modifier
                            },
                        ),
                    label = "content",
                ) { key ->
                    // Every branch below reads `key` rather than the state that
                    // produced it. The two are the same thing only for the page
                    // being entered: the one on its way out is still composed,
                    // and asking it what is selected *now* has it redraw itself
                    // as its own replacement — which then fades out from under
                    // the identical copy fading in behind it.
                    val live = detailStack.lastOrNull()?.takeIf {
                        it.browseId == key && key != "settings" && key != "account_scrobbling" &&
                            key != "discord" && key != "replay" && key != "history" &&
                            key != "melody" && key != "genres" &&
                            !key.startsWith("genre:") &&
                            key != "library_show_all"
                    }
                    // Held for the same reason, one step further on: a popped
                    // page is off the stack before it has finished animating
                    // out, so `live` goes null under it and it would spend its
                    // exit drawing whatever is underneath instead of itself.
                    // Per slot, since each is remembered against its own key.
                    val held = remember(key) { mutableStateOf(live) }
                    if (live != null) held.value = live
                    val page = held.value
                    // This state belongs to this AnimatedContent slot, not to
                    // whichever detail happens to be at the top of the stack
                    // while the slot is fading out.
                    val pageDetailListState = remember(key) {
                        detailListStates.getOrPut(key) { LazyListState() }
                    }
                    if (key == "history") {
                        IsolatedScope {
                            HistoryScreen(
                                state = historyState,
                                listState = historyListState,
                                currentSong = player.song,
                                isPlaying = player.isPlaying,
                                onSongClick = { songs, index ->
                                    playFrom(songs, index, QueueSource(historyLabel, PlaybackSourceType.HISTORY))
                                },
                                onSongLongPress = openSongMenu,
                                onSongSwipe = onSongSwipe,
                                onSongSwipeRight = onSongSwipeRight,
                                onSongSwipeLeft = onSongSwipeLeft,
                                onRetry = viewModel::loadHistory,
                                contentPadding = listPadding,
                            )
                        }
                    } else if (key == "melody") {
                        IsolatedScope {
                            MelodyScreen(
                                tracksState = melodyQueue,
                                mood = melodyMood,
                                tuner = melodyTuner,
                                status = melodyStatus,
                                bannedIds = melodyBanned,
                                starterMoods = melodyStarterMoods,
                                starterArtists = melodyStarterArtists,
                                isSaved = melodySaved,
                                isGrowing = !melodySaved,
                                rebuilding = melodyLoading,
                                listState = melodyListState,
                                onPlay = { startMelody(false) },
                                onShuffle = { startMelody(true) },
                                onNewMix = { viewModel.newMelodyMix() },
                                onToggleLike = {
                                    player.song?.let { viewModel.toggleLike(it.videoId) }
                                },
                                currentLiked = player.song?.let {
                                    likeStatuses[it.videoId] == LikeStatus.LIKE
                                } == true,
                                onSave = {
                                    transientUi.melodySaveName = if (melodyMood == MelodyMood.MELODY) {
                                        "My Melody"
                                    } else {
                                        "Melody · ${melodyMood.label}"
                                    }
                                    transientUi.showMelodySave = true
                                },
                                onApply = { mood, discovery, memory, excluded, similarLiked ->
                                    viewModel.applyMelodyConfig(mood, discovery, memory, excluded, similarLiked)
                                },
                                onApplyStarters = { moods, artists ->
                                    viewModel.applyMelodyStarterPicks(moods, artists)
                                },
                                onSeedQuickPicks = { viewModel.seedMelodyFromQuickPicks() },
                                onUnban = { viewModel.unbanFromMelody(it) },
                                onBan = { song ->
                                    viewModel.banFromMelody(song.videoId)
                                    viewModel.refreshMelody()
                                },
                                onSongClick = { songs, index ->
                                    val cur = player.song
                                    if (cur != null && songs.any { it.videoId == cur.videoId }) {
                                        val curIdx = songs.indexOfFirst { it.videoId == cur.videoId }
                                        if (curIdx in 0 until index) {
                                            viewModel.recordMelodySkip(
                                                cur.videoId,
                                                player.position.positionMs,
                                                player.durationMs,
                                            )
                                        }
                                    }
                                    playFrom(
                                        songs,
                                        index,
                                        QueueSource(
                                            MelodyRules.MELODY_RADIO_NAME,
                                            PlaybackSourceType.EXPLORE,
                                            MelodyRules.MELODY_BROWSE_ID,
                                        ),
                                    )
                                },
                                onSongLongPress = openSongMenu,
                                onRetry = { viewModel.refreshMelody() },
                                contentPadding = listPadding,
                                currentSong = player.song,
                                isPlaying = player.isPlaying,
                            )
                        }
                    } else if (key == "genres" || key.startsWith("genre:")) {
                        selectedMoodGenre?.let { category ->
                            MoodGenrePlaylistsScreen(
                                title = category.title,
                                state = moodGenreShelves,
                                listState = moodGenreListState,
                                onItemClick = { item ->
                                    item.videoId?.let { videoId ->
                                        playRadio(
                                            Song(
                                                videoId = videoId,
                                                title = item.title,
                                                artist = InnertubeParser.artistFromSubtitle(item.subtitle),
                                                thumbnailUrl = item.thumbnailUrl,
                                            ),
                                            QueueSource(
                                                category.title,
                                                PlaybackSourceType.EXPLORE,
                                                category.browseId,
                                            ),
                                        )
                                    } ?: item.browseId?.let { browseId ->
                                        viewModel.openDetail(
                                            browseId = browseId,
                                            title = item.title,
                                            subtitle = item.subtitle,
                                            thumbnailUrl = item.thumbnailUrl,
                                        )
                                    }
                                },
                                onRetry = { viewModel.openMoodGenre(category) },
                                contentPadding = listPadding,
                            )
                        } ?: ExploreScreen(
                            state = exploreState,
                            listState = genresListState,
                            onCategoryClick = viewModel::openMoodGenre,
                            onRetry = viewModel::loadExplore,
                            refreshing = MainViewModel.Feed.EXPLORE in refreshing,
                            onRefresh = { viewModel.refresh(MainViewModel.Feed.EXPLORE) },
                            pullState = radioPull,
                            contentPadding = listPadding,
                        )
                    } else if (key == "library_show_all") {
                        IsolatedScope {
                            val downloadedCollectionIds = remember(downloadedReleases) {
                                downloadedReleases.mapTo(HashSet()) { it.id }
                            }
                            val localPlaylistIds = remember(localPlaylists) {
                                localPlaylists.mapTo(HashSet()) { it.id }
                            }
                            libraryShowAll?.let { shelf ->
                                LibraryGridPage(
                                    richLibraryCards = true,
                                    shelf = shelf,
                                    gridState = libraryShowAllGridState,
                                    onItemClick = onLibraryItemClick,
                                    onItemLongPress = onBrowseLongPress,
                                    // Only the Playlists shelf can grow one — see
                                    // [PlaylistShelf].
                                    onNewPlaylist = if (shelf.title == YtMusicRepository.PLAYLISTS_SHELF) {
                                        { creatingPlaylist = true }
                                    } else {
                                        null
                                    },
                                    contentPadding = listPadding,
                                    isOffline = isOffline,
                                    downloadedCollectionIds = downloadedCollectionIds,
                                    localPlaylistIds = localPlaylistIds,
                                )
                            }
                        }
                    } else if (key == "replay") {
                        ReplayScreen(
                            state = replay,
                            holder = account?.name.orEmpty(),
                            onPeriodChange = setReplayPeriod,
                            onOpenStory = { replayStory = it },
                            // A track tapped on a chart is one the user already
                            // knows they like, so it starts a station off itself
                            // rather than queueing the chart it was on — the
                            // same reading [playRadio] makes of a search hit.
                            onPlaySong = { song ->
                                playRadio(song, QueueSource(replayLabel, PlaybackSourceType.REPLAY))
                            },
                            onOpenArtist = { id, name ->
                                showReplay = false
                                openByName(id, name, null, BrowseType.ARTIST)
                            },
                            onOpenAlbum = { id, title, artist, art ->
                                showReplay = false
                                openByName(id, title, artist, BrowseType.ALBUM, art)
                            },
                            onShare = {
                                replaySharePage = null
                                showReplayShare = true
                            },
                            contentPadding = listPadding,
                            listState = replayListState,
                            landingPage = replayLandingPage,
                        )
                    } else if (key == "spotify") {
                        SpotifyLibraryScreen(
                            onOpenPlaylist = { playlist ->
                                viewModel.openDetail(
                                    browseId = SPOTIFY_PAGE_PREFIX + playlist.id,
                                    title = playlist.name,
                                    subtitle = playlist.owner ?: context.getString(R.string.spotify),
                                    thumbnailUrl = playlist.imageUrl,
                                    type = BrowseType.PLAYLIST,
                                )
                            },
                            onOpenLogin = { showSpotifyLogin = true },
                            onOpenTokenSetup = { transientUi.showSpotifyCanvasAuth = true },
                            contentPadding = listPadding,
                        )
                    } else if (key == "discord") {
                        IsolatedScope {
                            DiscordScreen(
                                song = player.song,
                                positionMs = player.position.positionMs,
                                durationMs = player.durationMs,
                                onOpenLogin = { showDiscordLogin = true },
                                onOpenDialog = { discordDialog = it },
                                contentPadding = listPadding,
                            )
                        }
                    } else if (key == "account_scrobbling") {
                        AccountAndScrobblingScreen(
                            signedIn = signedIn,
                            account = account,
                            channelName = selectedChannelName,
                            onSignIn = {
                                showAccountScrobbling = false
                                showSettings = false
                                webSession = WebSessionMode.SIGN_IN
                            },
                            onSwitchChannel = {
                                viewModel.loadChannels()
                                transientUi.showAccountSelector = true
                            },
                            onSignOut = { viewModel.signOut() },
                            onOpenListenBrainzLogin = { transientUi.showListenBrainzLogin = true },
                            onOpenLastfmLogin = { transientUi.showLastfmLogin = true },
                            onOpenDiscord = { transientUi.showDiscord = true },
                            onOpenSpotify = { showSpotify = true },
                            contentPadding = listPadding,
                        )
                    } else if (key == "sources") {
                        SourcesScreen(
                            contentPadding = listPadding,
                            onEditSource = { transientUi.editingSource = it },
                            onEditWebDav = { transientUi.showWebDavEditor = true },
                            onEditSmb = { transientUi.showSmbEditor = true },
                            onConfirmJioSaavn = { transientUi.confirmJioSaavn = true },
                        )
                    } else if (key == "listen_together") {
                        ListenTogetherScreen(
                            signedIn = signedIn,
                            inviteCode = activeJamInviteCode,
                            inviteServer = activeJamInviteServer,
                            onInviteHandled = {
                                activeJamInviteCode = null
                                activeJamInviteServer = null
                            },
                            onSignIn = {
                                showListenTogether = false
                                showSettings = false
                                webSession = WebSessionMode.SIGN_IN
                            },
                            contentPadding = listPadding,
                            onEditServer = { transientUi.editingPartyServer = true },
                        )
                    } else if (key == "equalizer") {
                        EqualizerScreen(contentPadding = listPadding)
                    } else if (key == "settings") {
                        SettingsScreen(
                            windowWidth = windowWidth,
                            signedIn = signedIn,
                            account = account,
                            channelName = selectedChannelName,
                            onSignIn = {
                                showSettings = false
                                webSession = WebSessionMode.SIGN_IN
                            },
                            onSignOut = { viewModel.signOut() },
                            onSwitchChannel = {
                                viewModel.loadChannels()
                                transientUi.showAccountSelector = true
                            },
                            onOpenListenBrainzLogin = { transientUi.showListenBrainzLogin = true },
                            onOpenLastfmLogin = { transientUi.showLastfmLogin = true },
                            onOpenDiscord = { transientUi.showDiscord = true },
                            onOpenSpotify = { showSpotify = true },
                            onAccountScrobbling = {
                                settingsSubScreen = "account_scrobbling"
                                showAccountScrobbling = true
                            },
                            onEqualizer = {
                                settingsSubScreen = "equalizer"
                                showEqualizer = true
                            },
                            onOpenReplay = {
                                settingsSubScreen = "replay"
                                replayLandingPage = ReplayStoryPage.INTRO
                                showReplay = true
                            },
                            onLyricsSources = { transientUi.showLyricsSources = true },
                            onTranslationLanguage = { transientUi.showTranslationLanguage = true },
                            onSources = {
                                settingsSubScreen = "sources"
                                showSources = true
                            },
                            onListenTogether = {
                                settingsSubScreen = "listen_together"
                                showListenTogether = true
                            },
                            onSpotifyCanvasAuth = { transientUi.showSpotifyCanvasAuth = true },
                            onEditSignatureApi = { transientUi.editingSignatureApi = true },
                            onAppLanguage = { transientUi.showAppLanguage = true },
                            onShowUpdate = { showUpdateDialog = true },
                            contentPadding = listPadding,
                            homeShelfTitles = homeShelfTitles,
                            podcastShelfTitles = podcastShelfTitles,
                            currentSection = currentSettingsSection,
                            onSectionChange = { currentSettingsSection = it },
                            driveAlerts = driveAlerts,
                            searchHost = settingsSearchHost,
                        )
                    } else if (page != null && page.browseId.isDeviceFolder()) {
                        // Local Music and Downloads — both the tabbed Songs / Artists /
                        // Albums view. Two folders of tracks already on the device, so
                        // there is nothing to tell them apart on screen beyond what is
                        // in them and what to say when that is nothing.
                        //
                        // A single downloaded playlist is not one of these: it has one
                        // running order and nothing to tab through, so it falls to the
                        // release page below.
                        val localState = page.songs
                        val localSongs = (localState as? com.music.bitchord.data.model.UiState.Success)
                            ?.data.orEmpty()
                        val isUnifiedOnDevice = page.browseId == ON_DEVICE_BROWSE_ID ||
                            page.browseId == "local:downloads" ||
                            page.browseId == "local:all"
                        val initialSourceFilter = when (page.browseId) {
                            "local:downloads" -> OnDeviceSourceFilter.DOWNLOADED
                            "local:all" -> OnDeviceSourceFilter.LOCAL
                            else -> OnDeviceSourceFilter.ALL
                        }
                        val downloadCollections = remember(localSongs, savedCollections, isUnifiedOnDevice) {
                            if (isUnifiedOnDevice) {
                                Downloads.collectionsAmong(localSongs)
                            } else {
                                emptyList()
                            }
                        }
                        IsolatedScope {
                            val onDeviceEntries by viewModel.onDeviceEntries.collectAsStateWithLifecycle()
                            val useAllLocalFolders by AppSettings.localMusicUseAllFolders.collectAsStateWithLifecycle()
                            val selectedLocalFolders by AppSettings.localMusicSelectedFolders.collectAsStateWithLifecycle()
                            val customLocalSafUris by AppSettings.localMusicCustomSafUris.collectAsStateWithLifecycle()
                            val effectiveLocalAccess = hasStoragePermission ||
                                (!useAllLocalFolders && selectedLocalFolders.isNotEmpty()) ||
                                customLocalSafUris.isNotEmpty()
                            LocalMusicScreen(
                                songs = localSongs,
                                collections = downloadCollections,
                                isDownloads = page.browseId == "local:downloads",
                                unifiedMode = isUnifiedOnDevice,
                                sourceEntries = if (isUnifiedOnDevice) onDeviceEntries else emptyList(),
                                initialSourceFilter = initialSourceFilter,
                                localPlaylists = if (isUnifiedOnDevice) localPlaylists else emptyList(),
                                hasStoragePermission = effectiveLocalAccess,
                                onRequestStoragePermission = { mediaPermissionLauncher.launch(mediaPermission) },
                                onOpenPlaylist = { entry ->
                                    val subtitle = when (entry.source) {
                                        OnDevicePlaylistSource.LOCAL -> context.getString(
                                            R.string.local_playlist_subtitle,
                                            entry.songs.size,
                                        )
                                        OnDevicePlaylistSource.DOWNLOADED -> entry.subtitle.ifBlank {
                                            context.getString(R.string.downloaded_playlist)
                                        }
                                    }
                                    viewModel.openDetail(
                                        browseId = entry.browseId,
                                        title = entry.title,
                                        subtitle = subtitle,
                                        thumbnailUrl = entry.thumbnailUrl,
                                        type = BrowseType.PLAYLIST,
                                    )
                                },
                                onPlaylistLongPress = { entry ->
                                    val subtitle = when (entry.source) {
                                        OnDevicePlaylistSource.LOCAL -> context.getString(
                                            R.string.local_playlist_subtitle,
                                            entry.songs.size,
                                        )
                                        OnDevicePlaylistSource.DOWNLOADED -> entry.subtitle.ifBlank {
                                            context.getString(R.string.downloaded_playlist)
                                        }
                                    }
                                    openBrowseMenu(
                                        BrowseTarget(
                                            browseId = entry.browseId,
                                            title = entry.title,
                                            subtitle = subtitle,
                                            thumbnailUrl = entry.thumbnailUrl,
                                            type = BrowseType.PLAYLIST,
                                            songs = entry.songs,
                                            downloadId = downloadIdFor(entry.browseId),
                                        ),
                                    )
                                },
                                onCreateLocalPlaylist = { title -> viewModel.createLocalPlaylist(title) },
                                currentSong = player.song,
                                isPlaying = player.isPlaying,
                                onDeleteDownloads = { selected ->
                                    scope.launch {
                                        selected.forEach { song -> Downloads.delete(context, song.videoId) }
                                        val remaining = Downloads.saved.value
                                        savedCollections.values.forEach { collection ->
                                            if (collection.videoIds.none { it in remaining }) {
                                                Downloads.forgetCollection(collection.id)
                                            }
                                        }
                                    }
                                },
                                onUploadToWebDav =
                                    if (com.music.bitchord.data.webdav.WebDavConfig.isConfigured(webdavUrl)) {
                                        { selected -> uploadToWebDav(selected) }
                                    } else {
                                        null
                                    },
                                onSongClick = { songs, index ->
                                    playFrom(
                                        songs,
                                        index,
                                        QueueSource(page.title, PlaybackSourceType.BROWSE, page.browseId),
                                    )
                                },
                                onSongLongPress = openSongMenu,
                                onSongSwipe = onSongSwipe,
                                onSongSwipeRight = onSongSwipeRight,
                                onSongSwipeLeft = onSongSwipeLeft,
                                onShuffle = { songs ->
                                    QueueShuffle.enableForNextQueue()
                                    playFrom(
                                        songs,
                                        songs.indices.random(),
                                        QueueSource(page.title, PlaybackSourceType.BROWSE, page.browseId),
                                    )
                                },
                                emptyMessage = (localState as? com.music.bitchord.data.model.UiState.Error)
                                    ?.message,
                                // An album or artist here is a grouping of rows rather than
                                // a page, so the menu is handed the rows themselves — there
                                // is no id anything could be fetched with.
                                onCollectionLongPress = { label, grouped ->
                                    // An artist grouping is never one of these — only a
                                    // release downloaded whole has a record to match,
                                    // which is exactly the distinction `asked` draws in
                                    // `albumEntries`.
                                    val downloadId = downloadCollections.firstOrNull {
                                        it.title == label
                                    }?.id ?: downloadCollections.firstOrNull {
                                        val collectionSongIds = it.songs.map { s -> s.videoId }.toSet()
                                        val groupedIds = grouped.map { s -> s.videoId }.toSet()
                                        collectionSongIds.isNotEmpty() && collectionSongIds == groupedIds
                                    }?.id
                                    openBrowseMenu(
                                        BrowseTarget(
                                            browseId = null,
                                            title = label,
                                            subtitle = grouped.firstOrNull()?.artist.orEmpty()
                                                .takeUnless { it == label }
                                                .orEmpty(),
                                            thumbnailUrl = grouped.firstOrNull()?.thumbnailUrl,
                                            songs = grouped,
                                            downloadId = downloadId,
                                        ),
                                    )
                                },
                                contentPadding = listPadding,
                            )
                        }
                    } else if (page != null) {
                        // An album page's rows carry no album name of their own — the
                        // release is billed once, in the header the rows hang under — so
                        // the page title is stamped on as they leave for the download
                        // queue or the track menu. Without it every track saved from an
                        // album arrives in the Downloads folder with nothing to group it
                        // under, and its Albums tab stays empty however much is in it.
                        val withAlbum: (Song) -> Song = { song ->
                            if (page.type == BrowseType.ALBUM) {
                                song.copy(albumName = song.albumName ?: page.title)
                            } else {
                                song
                            }
                        }
                        IsolatedScope {
                            val isPlaylist = page.type == BrowseType.PLAYLIST
                            val isEditable = isPlaylist && (playlistOwnership[page.browseId] == true ||
                                page.browseId.startsWith("local:playlist:")) &&
                                viewModel.canRemovePlaylistTrack(page.browseId)
                            val defaultLeft = SongSwipeAction.REMOVE_FROM_PLAYLIST.takeIf {
                                isEditable && !leftSwipeCustomized
                            }
                            fun target(song: Song): PlaylistTrackTarget? {
                                val songs = (page.songs as? UiState.Success)?.data ?: return null
                                return if (isPlaylist && songs.any { it === song }) {
                                    PlaylistTrackTarget(page.browseId, song, activeAccountId, activeProfileId)
                                } else null
                            }
                            fun openRowMenu(song: Song) {
                                openSongMenu(withAlbum(song))
                                playlistSongMenu = target(song)
                            }
                            fun swipe(action: SongSwipeAction, song: Song) {
                                when (action) {
                                    SongSwipeAction.OPEN_MENU -> openRowMenu(song)
                                    SongSwipeAction.REMOVE_FROM_PLAYLIST -> {
                                        val removal = if (isEditable) target(song) else null
                                        if (removal != null) {
                                            if (removal.accountId == activeAccountId && removal.profileId == activeProfileId) {
                                                viewModel.removeFromPlaylist(removal.browseId, removal.song) { removed ->
                                                    val message = if (removed) R.string.song_removed_from_playlist else R.string.playlist_song_remove_failed
                                                    val text = context.getString(message)
                                                    DialToasts.show(text, if (removed) ToastGlyph.REMOVED else ToastGlyph.ERROR)
                                                    showQueueNotice(text)
                                                }
                                            }
                                        } else {
                                            executeSongSwipeAction(action, song)
                                        }
                                    }
                                    else -> executeSongSwipeAction(action, song)
                                }
                            }
                            val releaseLibrary by viewModel.releaseLibrary.collectAsStateWithLifecycle()
                            DetailScreen(
                                page = page,
                                currentSong = player.song,
                                isPlaying = player.isPlaying,
                                listState = pageDetailListState,
                                activeShelf = detailActiveShelf,
                                onActiveShelfChange = { detailActiveShelf = it },
                                onSongClick = { songs, index ->
                                    playFrom(
                                        songs,
                                        index,
                                        QueueSource(page.title, PlaybackSourceType.BROWSE, page.browseId),
                                    )
                                },
                                onTogglePlayPause = { togglePlayPause() },
                                onSongLongPress = ::openRowMenu,
                                onSongSwipe = { swipe(AppSettings.songSwipeRightAction.value, it) },
                                onSongSwipeRight = { swipe(AppSettings.songSwipeRightAction.value, it) },
                                onSongSwipeLeft = { swipe(defaultLeft ?: AppSettings.songSwipeLeftAction.value, it) },
                                leftSwipeAction = defaultLeft,
                                onUpdateDownloads = downloadIdFor(page.browseId)
                                    ?.takeIf { id -> savedCollections[id]?.playlist == true && isSyncableYouTubePlaylist(id) }
                                    ?.let { id -> { requestPlaylistDownloadUpdate(id) } },
                                updatingDownloads = downloadIdFor(page.browseId) in refreshingDownloads,
                                onShuffle = { songs ->
                                    // Shuffle goes on first so the queue is built shuffled
                                    // as it is set — the random pick here only decides
                                    // which track leads it.
                                    QueueShuffle.enableForNextQueue()
                                    playFrom(
                                        songs,
                                        songs.indices.random(),
                                        QueueSource(page.title, PlaybackSourceType.BROWSE, page.browseId),
                                    )
                                },
                                onSectionItemClick = { item ->
                                    item.browseId?.let { id ->
                                        viewModel.openDetail(
                                            browseId = id,
                                            title = item.title,
                                            subtitle = item.subtitle,
                                            thumbnailUrl = item.thumbnailUrl,
                                            type = BrowseType.ALBUM,
                                        )
                                    }
                                },
                                onSectionItemLongPress = onBrowseLongPress,
                                // The page's own tracks, so the sheet has them already and
                                // Play, Shuffle and Open are the buttons beside the one that
                                // opened it rather than rows on it. Download is the other
                                // way round: the header no longer carries it, so the sheet
                                // is where a whole release is asked for — and the tracks
                                // arrive stamped with the album they came off, which is what
                                // the download record groups them under.
                                onMore = { songs ->
                                    browseActions = BrowseTarget(
                                        browseId = page.browseId,
                                        title = page.title,
                                        subtitle = page.subtitle,
                                        thumbnailUrl = page.thumbnailUrl,
                                        type = page.type,
                                        songs = songs.map(withAlbum),
                                        fromCard = false,
                                        downloadId = downloadIdFor(page.browseId),
                                    )
                                },
                                onArtistClick = { id, name ->
                                    viewModel.openDetail(id, name, "Artist", null, BrowseType.ARTIST)
                                },
                                onAddSuggested = { song -> viewModel.addSuggestedSong(page.browseId, song) },
                                onAddSongs = if (isEditable) {
                                    { addSongsPlaylistId = page.browseId }
                                } else null,
                                // Saving is an account action, so it isn't offered to a
                                // guest at all — same as the like and add-to-playlist rows
                                // in the track menu.
                                onToggleLibrary = if (signedIn) {
                                    { viewModel.toggleLibrary(page.browseId) }
                                } else {
                                    null
                                },
                                // Same rule for the artist page's subscribe circle:
                                // a channel subscription is the account's, so a
                                // guest is never shown the button.
                                onToggleSubscription = if (signedIn) {
                                    { viewModel.toggleSubscription(page.browseId) }
                                } else {
                                    null
                                },
                                releaseLibrary = releaseLibrary,
                                onLoadReleaseLibrary = viewModel::loadReleaseLibrary,
                                onToggleReleaseLibrary = if (signedIn) {
                                    viewModel::toggleReleaseLibrary
                                } else {
                                    null
                                },
                                songSort = songSort,
                                selectionMode = detailSelectionMode,
                                selectedSongKeys = selectedDetailSongs.keys,
                                onToggleSongSelection = { key, song ->
                                    selectedDetailSongs = if (key in selectedDetailSongs) {
                                        selectedDetailSongs - key
                                    } else {
                                        selectedDetailSongs + (key to song)
                                    }
                                },
                                onVisibleSelectionItemsChanged = { visibleDetailSelectionItems = it },
                                liveStations = (liveStationsState as? UiState.Success)?.data.orEmpty(),
                                onLiveStationClick = { stations, idx ->
                                    startLiveStations(
                                        stations,
                                        idx,
                                        QueueSource(stations[idx].title, PlaybackSourceType.EXPLORE),
                                    )
                                },
                                contentPadding = listPadding,
                            )
                        }
                    } else when (key.removePrefix(TAB_KEY).toIntOrNull() ?: selectedTab) {
                        TAB_HOME -> IsolatedScope {
                            if (offlineMode) {
                                val offlineSnapshot by viewModel.offlineHomeSnapshot.collectAsStateWithLifecycle()
                                val offlineHomeSongs = remember(offlineSnapshot.songs) {
                                    offlineSnapshot.songs.map { it.song }
                                }
                                CompositionLocalProvider(LocalPageActive provides !pageHiddenByPlayer) {
                                    OfflineHomeScreen(
                                        snapshot = offlineSnapshot,
                                        listState = offlineHomeListState,
                                        currentSong = player.song,
                                        isPlaying = player.isPlaying,
                                        contentPadding = listPadding,
                                        onGoOnline = { AppSettings.setOfflineMode(false) },
                                        onOpenOnDeviceMusic = {
                                            viewModel.openDetail(
                                                browseId = ON_DEVICE_BROWSE_ID,
                                                title = context.getString(R.string.on_device_music),
                                                subtitle = context.getString(R.string.on_device_music_subtitle),
                                            )
                                        },
                                        onShuffleAll = {
                                            if (offlineHomeSongs.isNotEmpty()) {
                                                QueueShuffle.enableForNextQueue()
                                                playFrom(
                                                    offlineHomeSongs,
                                                    offlineHomeSongs.indices.random(),
                                                    QueueSource(
                                                        context.getString(R.string.offline_home),
                                                        PlaybackSourceType.BROWSE,
                                                        ON_DEVICE_BROWSE_ID,
                                                    ),
                                                )
                                            }
                                        },
                                        onOpenCachedSongs = {
                                            viewModel.openDetail(
                                                browseId = CACHE_FOLDER_BROWSE_ID,
                                                title = context.getString(R.string.cached_songs),
                                                subtitle = context.getString(R.string.cached_songs_subtitle),
                                            )
                                        },
                                        onPlaylistClick = { playlist ->
                                            val entry = playlist.entry
                                            val subtitle = when (entry.source) {
                                                OnDevicePlaylistSource.LOCAL -> context.getString(
                                                    R.string.local_playlist_subtitle,
                                                    entry.songs.size,
                                                )
                                                OnDevicePlaylistSource.DOWNLOADED -> entry.subtitle.ifBlank {
                                                    context.getString(R.string.downloaded_playlist)
                                                }
                                            }
                                            viewModel.openDetail(
                                                browseId = entry.browseId,
                                                title = entry.title,
                                                subtitle = subtitle,
                                                thumbnailUrl = entry.thumbnailUrl,
                                                type = BrowseType.PLAYLIST,
                                            )
                                        },
                                        onPlaylistLongPress = { playlist ->
                                            val entry = playlist.entry
                                            val subtitle = when (entry.source) {
                                                OnDevicePlaylistSource.LOCAL -> context.getString(
                                                    R.string.local_playlist_subtitle,
                                                    entry.songs.size,
                                                )
                                                OnDevicePlaylistSource.DOWNLOADED -> entry.subtitle.ifBlank {
                                                    context.getString(R.string.downloaded_playlist)
                                                }
                                            }
                                            openBrowseMenu(
                                                BrowseTarget(
                                                    browseId = entry.browseId,
                                                    title = entry.title,
                                                    subtitle = subtitle,
                                                    thumbnailUrl = entry.thumbnailUrl,
                                                    type = BrowseType.PLAYLIST,
                                                    songs = entry.songs,
                                                    downloadId = downloadIdFor(entry.browseId),
                                                ),
                                            )
                                        },
                                        onAlbumClick = { album ->
                                            viewModel.openLocalAlbum(album.entry)
                                        },
                                        onAlbumLongPress = { album ->
                                            val entry = album.entry
                                            val collectionId = if (entry.asked) entry.key.removePrefix("asked:") else null
                                            openBrowseMenu(
                                                BrowseTarget(
                                                    browseId = Downloads.ALBUM_PREFIX + (collectionId ?: entry.key),
                                                    title = entry.title,
                                                    subtitle = entry.artist,
                                                    thumbnailUrl = entry.thumbnailUrl,
                                                    type = BrowseType.ALBUM,
                                                    songs = entry.songs,
                                                    downloadId = collectionId,
                                                ),
                                            )
                                        },
                                        onSongClick = { songs, index ->
                                            playFrom(
                                                songs,
                                                index,
                                                QueueSource(
                                                    context.getString(R.string.offline_home),
                                                    PlaybackSourceType.BROWSE,
                                                    ON_DEVICE_BROWSE_ID,
                                                ),
                                            )
                                        },
                                        onSongLongPress = openSongMenu,
                                        onSongSwipe = onSongSwipe,
                                        onSongSwipeRight = onSongSwipeRight,
                                        onSongSwipeLeft = onSongSwipeLeft,
                                        onGrantStorageAccess = { mediaPermissionLauncher.launch(mediaPermission) },
                                    )
                                }
                            } else {
                            val speedDialBase by viewModel.speedDialBaseItems.collectAsStateWithLifecycle()
                            val mixesDialItems by viewModel.mixesDialItems.collectAsStateWithLifecycle()
                            val artistDialItems by viewModel.artistDialItems.collectAsStateWithLifecycle()
                            val selectedHomeMood by viewModel.selectedHomeMood.collectAsStateWithLifecycle()
                            val moodHomeFeed by viewModel.moodHomeFeed.collectAsStateWithLifecycle()
                            CompositionLocalProvider(LocalPageActive provides !pageHiddenByPlayer) {
                                HomeScreen(
                                state = homeState,
                                listState = homeListState,
                                currentSong = player.song,
                                isPlaying = player.isPlaying,
                                title = stringResource(R.string.listen_now),
                                replayYear = replayYearBadge,
                                userName = homeUserName,
                                externalBrandLockup = appDesignStyle == AppDesignStyle.CHORDPLAY,
                                brandCollapseProgress = homeBrandCollapse,
                                selectedHomeMood = selectedHomeMood,
                                moodFeedState = moodHomeFeed,
                                onSelectHomeMood = viewModel::selectHomeMood,
                                signedIn = signedIn,
                                onSignIn = { webSession = WebSessionMode.SIGN_IN },
                                onItemClick = { item, shelfTitle ->
                                    val liveCatalog = (liveStationsState as? UiState.Success)?.data.orEmpty()
                                    val matchedLive = item.videoId?.let { id -> liveCatalog.firstOrNull { it.videoId == id } }
                                    val resolvedLiveItem = when {
                                        item.isLive && !item.videoId.isNullOrBlank() ->
                                            item.copy(isLive = true, isVideo = true)
                                        matchedLive != null ->
                                            item.copy(
                                                isLive = true,
                                                isVideo = true,
                                                liveViewersText = item.liveViewersText ?: matchedLive.liveViewersText,
                                            )
                                        !item.videoId.isNullOrBlank() && StreamResolver.isKnownLive(item.videoId) ->
                                            item.copy(isLive = true, isVideo = true)
                                        else -> null
                                    }
                                    val song = shelfSong(item)
                                    // Hoisted because ShelfItem lives in :shared, and
                                    // Kotlin will not smart-cast a public nullable
                                    // property declared in another module.
                                    val browseId = item.browseId
                                    when {
                                        browseId == MelodyRules.MELODY_BROWSE_ID -> {
                                            showMelody = true
                                        }
                                        resolvedLiveItem != null -> {
                                            val siblings = (homeState as? UiState.Success)?.data
                                                ?.firstOrNull { it.title == shelfTitle }
                                                ?.items
                                                ?.filter { it.isLive && it.videoId != null }
                                                ?.takeIf { it.isNotEmpty() }
                                                ?: liveCatalog.takeIf { matchedLive != null }
                                                ?: listOf(resolvedLiveItem)
                                            val idx = siblings.indexOfFirst { it.videoId == resolvedLiveItem.videoId }
                                                .takeIf { it >= 0 } ?: 0
                                            startLiveStations(
                                                siblings,
                                                idx,
                                                QueueSource(shelfTitle, PlaybackSourceType.HOME),
                                            )
                                        }
                                        browseId != null && (item.videoId == null || browseId.startsWith("RD") || browseId.startsWith("VLRD")) -> {
                                            viewModel.openDetail(
                                                browseId = browseId,
                                                title = item.title,
                                                subtitle = item.subtitle,
                                                thumbnailUrl = item.thumbnailUrl,
                                                type = BrowseType.PLAYLIST,
                                            )
                                        }
                                        song != null -> {
                                            val isVideoTrack = song.isVideo || item.isVideo || shelfTitle.contains("video", ignoreCase = true)
                                            if (isVideoTrack) {
                                                keepVideoId = song.videoId
                                            }
                                            playRadio(
                                                if (isVideoTrack) song.copy(isVideo = true) else song,
                                                QueueSource(shelfTitle, PlaybackSourceType.HOME),
                                            )
                                        }
                                        browseId != null -> viewModel.openDetail(
                                            browseId = browseId,
                                            title = item.title,
                                            subtitle = item.subtitle,
                                            thumbnailUrl = item.thumbnailUrl,
                                        )
                                    }
                                },
                                onPlayMixClick = { item ->
                                    val liveCatalog = (liveStationsState as? UiState.Success)?.data.orEmpty()
                                    val matchedLive = item.videoId?.let { id -> liveCatalog.firstOrNull { it.videoId == id } }
                                    val resolvedLiveItem = when {
                                        item.isLive && !item.videoId.isNullOrBlank() ->
                                            item.copy(isLive = true, isVideo = true)
                                        matchedLive != null ->
                                            item.copy(
                                                isLive = true,
                                                isVideo = true,
                                                liveViewersText = item.liveViewersText ?: matchedLive.liveViewersText,
                                            )
                                        !item.videoId.isNullOrBlank() && StreamResolver.isKnownLive(item.videoId) ->
                                            item.copy(isLive = true, isVideo = true)
                                        else -> null
                                    }
                                    val song = shelfSong(item)
                                        ?: item.browseId?.removePrefix("VL")?.removePrefix("RDAMVM")?.takeIf { !item.browseId.orEmpty().contains("RDTM") && !item.browseId.orEmpty().contains("RDCL") }?.let { vid ->
                                            Song(
                                                videoId = vid,
                                                title = item.title,
                                                artist = InnertubeParser.artistFromSubtitle(item.subtitle),
                                                thumbnailUrl = item.thumbnailUrl,
                                            )
                                        }
                                    if (resolvedLiveItem != null) {
                                        val siblings = liveCatalog.takeIf { matchedLive != null } ?: listOf(resolvedLiveItem)
                                        val idx = siblings.indexOfFirst { it.videoId == resolvedLiveItem.videoId }
                                            .takeIf { it >= 0 } ?: 0
                                        startLiveStations(
                                            siblings,
                                            idx,
                                            QueueSource(item.title, PlaybackSourceType.HOME),
                                        )
                                    } else if (song != null) {
                                        val isVideoTrack = song.isVideo || item.isVideo
                                        if (isVideoTrack) keepVideoId = song.videoId
                                        playRadio(
                                            if (isVideoTrack) song.copy(isVideo = true) else song,
                                            QueueSource(item.title, PlaybackSourceType.HOME),
                                        )
                                    } else {
                                        val browseId = item.browseId
                                        if (browseId != null) {
                                            viewModel.openDetail(
                                                browseId = browseId,
                                                title = item.title,
                                                subtitle = item.subtitle,
                                                thumbnailUrl = item.thumbnailUrl,
                                                type = BrowseType.PLAYLIST,
                                            )
                                        }
                                    }
                                },
                                onItemLongPress = onShelfLongPress,
                                onRetry = viewModel::loadHome,
                                refreshing = MainViewModel.Feed.HOME in refreshing,
                                onRefresh = { viewModel.refresh(MainViewModel.Feed.HOME) },
                                pullState = homePull,
                                contentPadding = listPadding,
                                onLoadMore = viewModel::loadMoreHome,
                                loadingMore = homeLoadingMore,
                                recentlyPlayedLoading = homeRecentlyPlayedLoading,
                                onLuckyDialClick = { viewModel.playLuckyRadio(onPlayRadio = playRadio) },
                                onLuckyDialRoll = { onLanded ->
                                    viewModel.playLuckyRadio(
                                        onPlayRadio = playRadio,
                                        onSongPicked = { picked ->
                                            playerSheetScope.launch {
                                                withTimeoutOrNull(10_000L) {
                                                    snapshotFlow {
                                                        player.song?.videoId == picked.videoId && player.isPlaying
                                                    }.first { it }
                                                }
                                                onLanded()
                                            }
                                        },
                                        onFailed = onLanded,
                                    )
                                },
                                precomputedSpeedDialBase = speedDialBase,
                                mixesDialItems = mixesDialItems,
                                artistDialItems = artistDialItems,
                                savedSpeedDialPage = homeSpeedDialPage,
                                onSpeedDialPageChange = { homeSpeedDialPage = it },
                                savedSpeedDialTab = com.music.bitchord.data.settings.YourSpaceDialTab.entries
                                    .firstOrNull { it.name == homeSpeedDialTabName }
                                    ?: com.music.bitchord.data.settings.YourSpaceDialTab.SPACE,
                                onSpeedDialTabChange = { homeSpeedDialTabName = it.name },
                                onReorderPinnedSpeedDial = AppSettings::reorderPinnedSpeedDial,
                                onOpenYourSpaceCustomize = { showYourSpaceCustomize = true },
                                onCustomize = { showHomeCustomizeSheet = true },
                                melodyItem = melodyTile,
                                onMelodyClick = { showMelody = true },
                                onOpenReplay = {
                                    replayLandingPage = ReplayStoryPage.INTRO
                                    showReplay = true
                                },
                                    onFindMoodClick = viewModel::openMoodGenre,
                                    onFindMoodShowAll = { showGenres = true },
                                )
                            }
                            }
                        }
                        TAB_RADIO -> if (showAllLiveStations) {
                            LiveStationsScreen(
                                liveStations = liveStationsState,
                                currentSong = player.song,
                                isPlaying = player.isPlaying,
                                onBack = { showAllLiveStations = false },
                                onLiveStationClick = { stations, idx ->
                                    startLiveStations(
                                        stations,
                                        idx,
                                        QueueSource(liveStationsLabel, PlaybackSourceType.EXPLORE),
                                    )
                                },
                                onRefresh = { viewModel.loadLiveStations(force = true) },
                                refreshing = MainViewModel.Feed.EXPLORE in refreshing,
                                pullState = radioPull,
                                contentPadding = listPadding,
                                onLiveStationLongPress = onShelfLongPress,
                            )
                        } else selectedMoodGenre?.let { category ->
                            MoodGenrePlaylistsScreen(
                                title = category.title,
                                state = moodGenreShelves,
                                listState = moodGenreListState,
                                onItemClick = { item ->
                                    item.videoId?.let { videoId ->
                                        playRadio(
                                            Song(
                                                videoId = videoId,
                                                title = item.title,
                                                artist = InnertubeParser.artistFromSubtitle(item.subtitle),
                                                thumbnailUrl = item.thumbnailUrl,
                                            ),
                                            QueueSource(
                                                category.title,
                                                PlaybackSourceType.EXPLORE,
                                                category.browseId,
                                            ),
                                        )
                                    } ?: item.browseId?.let { browseId ->
                                        viewModel.openDetail(
                                            browseId = browseId,
                                            title = item.title,
                                            subtitle = item.subtitle,
                                            thumbnailUrl = item.thumbnailUrl,
                                        )
                                    }
                                },
                                onRetry = { viewModel.openMoodGenre(category) },
                                contentPadding = listPadding,
                            )
                        } ?: RadioScreen(
                            state = exploreState,
                            listState = radioListState,
                            melodyItem = melodyTile,
                            onMelodyClick = { showMelody = true },
                            liveStations = liveStationsState,
                            currentSong = player.song,
                            isPlaying = player.isPlaying,
                            onLiveStationClick = { stations, idx ->
                                startLiveStations(
                                    stations,
                                    idx,
                                    QueueSource(liveStationsLabel, PlaybackSourceType.EXPLORE),
                                )
                            },
                            onRetryLiveStations = { viewModel.loadLiveStations(force = true) },
                            onSeeAllLiveStations = { showAllLiveStations = true },
                            onLiveStationLongPress = onShelfLongPress,
                            mixes = radioMixes,
                            fallbackMoodMixes = fallbackMoodMixes,
                            onMixClick = { item ->
                                val browseId = item.browseId
                                val song = shelfSong(item)
                                when {
                                    browseId != null && (item.videoId == null || browseId.startsWith("VL") || browseId.startsWith("RD") || browseId.startsWith("VLRD")) -> {
                                        viewModel.openDetail(
                                            browseId = browseId,
                                            title = item.title,
                                            subtitle = item.subtitle,
                                            thumbnailUrl = item.thumbnailUrl,
                                            type = BrowseType.PLAYLIST,
                                        )
                                    }
                                    song != null -> playRadio(
                                        song,
                                        QueueSource(item.title, PlaybackSourceType.EXPLORE, browseId),
                                    )
                                    browseId != null -> viewModel.openDetail(
                                        browseId = browseId,
                                        title = item.title,
                                        subtitle = item.subtitle,
                                        thumbnailUrl = item.thumbnailUrl,
                                        type = BrowseType.PLAYLIST,
                                    )
                                }
                            },
                            onMixLongPress = onShelfLongPress,
                            seeds = radioSeeds,
                            onSeedClick = { item ->
                                val videoId = item.videoId ?: return@RadioScreen
                                startRadio(
                                    Song(
                                        videoId = videoId,
                                        title = item.title,
                                        artist = InnertubeParser.artistFromSubtitle(item.subtitle),
                                        thumbnailUrl = item.thumbnailUrl,
                                    ),
                                )
                            },
                            onStationClick = viewModel::openMoodGenre,
                            onStartStation = { selectedTab = TAB_SEARCH },
                            onGenresClick = { showGenres = true },
                            onRetry = viewModel::loadExplore,
                            refreshing = MainViewModel.Feed.EXPLORE in refreshing,
                            onRefresh = { viewModel.refresh(MainViewModel.Feed.EXPLORE) },
                            pullState = radioPull,
                            contentPadding = listPadding,
                            externalBrandLockup = appDesignStyle == AppDesignStyle.CHORDPLAY,
                        )
                        TAB_SEARCH -> IsolatedScope {
                            val searchHistory by viewModel.searchHistory.collectAsStateWithLifecycle()
                            val searchSuggestions by viewModel.suggestions.collectAsStateWithLifecycle()
                            val offlineSongBadges by viewModel.offlineSongBadges.collectAsStateWithLifecycle()
                            val offlineBrowseBadges by viewModel.offlineBrowseBadges.collectAsStateWithLifecycle()
                            val searchLoadingMore by viewModel.searchLoadingMore.collectAsStateWithLifecycle()
                            val searchScrollReset by viewModel.searchScrollReset.collectAsStateWithLifecycle()
                            val libraryResults by viewModel.libraryResults.collectAsStateWithLifecycle()
                            LaunchedEffect(isOffline) {
                                if (isOffline) {
                                    viewModel.refreshOfflineSearchIndex()
                                }
                            }
                            SearchScreen(
                            query = query,
                            onQueryChange = viewModel::onQueryChange,
                            filter = filter,
                            currentSong = player.song,
                            isPlaying = player.isPlaying,
                            onFilterChange = viewModel::onFilterChange,
                            results = results,
                            loadingMore = searchLoadingMore,
                            onLoadMore = viewModel::loadMoreSearchResults,
                            listState = searchListState,
                            scrollResetTrigger = searchScrollReset,
                            focusRequested = searchFocusRequested,
                            onFocusHandled = { searchFocusRequested = false },
                            // Search hits are alternatives to each other online, not a running
                            // order — play the one tapped and build a station from it. When offline,
                            // start playback directly from the on-device queue (backed by Offline AutoPlay).
                            onSongClick = { songs, index ->
                                songs.getOrNull(index)?.let { song ->
                                    viewModel.recordEntity(SearchHistoryEntity(
                                        id = song.videoId,
                                        title = song.title,
                                        subtitle = song.artist.ifEmpty { "" },
                                        artworkUrl = song.thumbnailUrl,
                                        entityType = EntityType.TRACK,
                                    ))
                                    if (isOffline) {
                                        val offlineQueue = buildOfflineSearchQueue(songs, index)
                                        playFrom(
                                            offlineQueue.songs,
                                            offlineQueue.startIndex,
                                            QueueSource(searchLabel, PlaybackSourceType.SEARCH),
                                        )
                                    } else {
                                        playRadio(song, QueueSource(searchLabel, PlaybackSourceType.SEARCH))
                                    }
                                }
                            },
                            onSongLongPress = openSongMenu,
                            onSongSwipe = onSongSwipe,
                            onTopResultPlay = { song ->
                                viewModel.recordEntity(SearchHistoryEntity(
                                    id = song.videoId,
                                    title = song.title,
                                    subtitle = song.artist.ifEmpty { "" },
                                    artworkUrl = song.thumbnailUrl,
                                    entityType = EntityType.TRACK,
                                ))
                                if (isOffline) {
                                    val currentSongs = (results as? UiState.Success)?.data
                                        ?.mapNotNull { row ->
                                            when (row) {
                                                is SearchResult.TopTrack -> row.song
                                                is SearchResult.Track -> row.song
                                                is SearchResult.Browse -> null
                                            }
                                        }
                                        .orEmpty()
                                    val tappedIdx = currentSongs.indexOfFirst { it.videoId == song.videoId }.takeIf { it >= 0 } ?: 0
                                    val offlineQueue = buildOfflineSearchQueue(
                                        matchingSongs = if (currentSongs.isNotEmpty()) currentSongs else listOf(song),
                                        tappedIndex = tappedIdx,
                                    )
                                    playFrom(
                                        offlineQueue.songs,
                                        offlineQueue.startIndex,
                                        QueueSource(searchLabel, PlaybackSourceType.SEARCH),
                                    )
                                } else {
                                    playRadio(song, QueueSource(searchLabel, PlaybackSourceType.SEARCH))
                                }
                            },
                            onTopResultPlaylist = { song ->
                                viewModel.recordEntity(SearchHistoryEntity(
                                    id = song.videoId,
                                    title = song.title,
                                    subtitle = song.artist.ifEmpty { "" },
                                    artworkUrl = song.thumbnailUrl,
                                    entityType = EntityType.TRACK,
                                ))
                                viewModel.loadPlaylists()
                                playlistTarget = song
                            },
                            onBrowseClick = { item ->
                                viewModel.recordEntity(SearchHistoryEntity(
                                    id = item.browseId ?: "",
                                    title = item.title,
                                    subtitle = item.subtitle.ifBlank { "" },
                                    artworkUrl = item.thumbnailUrl,
                                    entityType = when (item.type) {
                                        BrowseType.ALBUM -> EntityType.ALBUM
                                        BrowseType.ARTIST -> EntityType.ARTIST
                                        BrowseType.PLAYLIST -> EntityType.PLAYLIST
                                        else -> EntityType.TRACK
                                    },
                                ))
                                viewModel.openDetail(
                                    browseId = item.browseId,
                                    title = item.title,
                                    subtitle = item.subtitle,
                                    thumbnailUrl = item.thumbnailUrl,
                                    type = item.type,
                                )
                            },
                            onBrowseLongPress = { item ->
                                // A search row does say what it is, so its own type is
                                // better than what the browse id can be read to mean.
                                if (item.type != BrowseType.ARTIST) {
                                    openBrowseMenu(
                                        BrowseTarget(
                                            browseId = item.browseId,
                                            title = item.title,
                                            subtitle = item.subtitle,
                                            thumbnailUrl = item.thumbnailUrl,
                                            type = item.type,
                                            downloadId = downloadIdFor(item.browseId),
                                        ),
                                    )
                                }
                            },
                            history = searchHistory,
                            suggestions = searchSuggestions,
                            typeaheadResults = viewModel.typeaheadResults.collectAsStateWithLifecycle().value,
                            onSubmit = viewModel::submitSearch,
                            // Suggestions land in search history via searchFor → recordSearch.
                            // History items (onHistoryClick) navigate/play without re-logging.
                            onSuggestionClick = viewModel::searchFor,
                            onHistoryClick = { entity ->
                                // Tap a history entity: navigate to it or play it directly.
                                // Do NOT recordEntity here — tapping an existing history item
                                // must not update its timestamp and push it to the top.
                                when (entity.entityType) {
                                    EntityType.TRACK -> {
                                        val resolvedSong = viewModel.onDeviceEntries.value.firstOrNull {
                                            it.song.videoId == entity.id || it.song.localUri == entity.id
                                        }?.song ?: com.music.bitchord.data.model.Song(
                                            videoId = entity.id,
                                            title = entity.title,
                                            artist = entity.subtitle,
                                            thumbnailUrl = entity.artworkUrl,
                                        )
                                        if (isOffline) {
                                            playFrom(
                                                listOf(resolvedSong),
                                                0,
                                                QueueSource(entity.title, PlaybackSourceType.SEARCH),
                                            )
                                        } else {
                                            playRadio(
                                                resolvedSong,
                                                QueueSource(entity.title, PlaybackSourceType.SEARCH),
                                            )
                                        }
                                    }
                                    EntityType.ALBUM, EntityType.ARTIST, EntityType.PLAYLIST -> {
                                        viewModel.openDetail(
                                            browseId = entity.id,
                                            title = entity.title,
                                            subtitle = entity.subtitle,
                                            thumbnailUrl = entity.artworkUrl,
                                        )
                                    }
                                }
                            },
                            onHistoryRemove = viewModel::removeSearch,
                            onHistoryClear = viewModel::clearSearchHistory,
                            onTypeaheadLongPress = openSongMenu,
                            contentPadding = listPadding,
                            topPadding = topBarContentPadding(),
                            // The field is in the top bar; see the bar's accessory.
                            showField = false,
                            // The settings page's own two-state selector, so the
                            // app has one look for "pick one of these".
                            sourceSwitcher = {
                                PillSegmentedControl(
                                    options = listOf(
                                        stringResource(R.string.search_source_youtube),
                                        stringResource(R.string.library),
                                        stringResource(R.string.local_music),
                                        stringResource(R.string.search_source_addons),
                                    ),
                                    selectedIndex = searchSource.ordinal,
                                    onSelect = { index -> onSearchSourceChange(SearchSource.entries[index]) },
                                    accentColor = MaterialTheme.colorScheme.primary,
                                )
                            },
                            searchSource = searchSource,
                            searchingLibrary = searchSource != SearchSource.YOUTUBE,
                            libraryResults = libraryResults,
                            userPlaylists = playlists,
                            // The same queue opening the Local Music folder and
                            // tapping the row there would give.
                            onLibrarySongClick = { songs, index ->
                                if (isOffline) {
                                    val offlineQueue = buildOfflineSearchQueue(songs, index)
                                    playFrom(
                                        offlineQueue.songs,
                                        offlineQueue.startIndex,
                                        QueueSource(searchLabel, PlaybackSourceType.SEARCH),
                                    )
                                } else {
                                    playFrom(
                                        songs,
                                        index,
                                        if (searchSource == SearchSource.ADDONS) {
                                            QueueSource(
                                                context.getString(R.string.search_source_addons),
                                                PlaybackSourceType.BROWSE,
                                                "addons:search",
                                            )
                                        } else {
                                            QueueSource(
                                                context.getString(R.string.local_music),
                                                PlaybackSourceType.BROWSE,
                                                "local:all",
                                            )
                                        },
                                    )
                                }
                            },
                            isOffline = isOffline,
                            offlineModeEnabled = offlineMode,
                            onGoOnline = if (offlineMode) ({ AppSettings.setOfflineMode(false) }) else null,
                            songBadges = offlineSongBadges,
                            browseBadges = offlineBrowseBadges,
                        )
                        }
                        TAB_PODCASTS -> IsolatedScope {
                            val podcastsLoadingMore by viewModel.podcastsLoadingMore.collectAsStateWithLifecycle()
                            com.music.bitchord.ui.screens.PodcastsScreen(
                            feedState = podcastsFeedState,
                            loadingMore = podcastsLoadingMore,
                            refreshing = MainViewModel.Feed.PODCASTS in refreshing,
                            pullState = podcastsPull,
                            listState = podcastsListState,
                            currentSong = player.song,
                            isPlaying = player.isPlaying,
                            contentPadding = listPadding,
                            externalBrandLockup = appDesignStyle == AppDesignStyle.CHORDPLAY,
                            onRetry = viewModel::loadPodcasts,
                            onRefresh = { viewModel.refresh(MainViewModel.Feed.PODCASTS) },
                            onLoadMore = viewModel::loadMorePodcasts,
                            onShowClick = { item ->
                                item.browseId?.let { browseId ->
                                    viewModel.openDetail(
                                        browseId = browseId,
                                        title = item.title,
                                        subtitle = item.subtitle,
                                        thumbnailUrl = item.thumbnailUrl,
                                    )
                                }
                            },
                            onPlayEpisode = { item, shelfTitle ->
                                val vid = item.videoId ?: return@PodcastsScreen
                                com.music.bitchord.data.podcasts.EpisodeProgress.know(listOf(vid))
                                com.music.bitchord.data.podcasts.KnownEpisodes.add(vid)
                                val song = Song(
                                    videoId = vid,
                                    title = item.title,
                                    artist = item.subtitle.ifBlank { shelfTitle },
                                    thumbnailUrl = item.thumbnailUrl,
                                    durationText = item.durationText,
                                    playbackSource = item.subtitle.ifBlank { shelfTitle },
                                    playbackSourceType = PlaybackSourceType.EXPLORE,
                                    episode = com.music.bitchord.data.model.EpisodeInfo(
                                        showId = item.artistIds.firstOrNull(),
                                    ),
                                )
                                playFrom(listOf(song), 0, QueueSource(song.artist, PlaybackSourceType.EXPLORE))
                            },
                            onPlaySearchedEpisode = { ep ->
                                com.music.bitchord.data.podcasts.EpisodeProgress.know(listOf(ep.videoId))
                                com.music.bitchord.data.podcasts.KnownEpisodes.add(ep.videoId)
                                val ensured = if (ep.episode != null) ep else ep.copy(episode = com.music.bitchord.data.model.EpisodeInfo())
                                playFrom(listOf(ensured), 0, QueueSource(ensured.artist, PlaybackSourceType.SEARCH))
                            },
                            onItemLongPress = onShelfLongPress,
                            onCustomize = { showPodcastCustomizeSheet = true },
                            onPlayAudiobook = { tracks, chapterIdx, positionMs ->
                                val bookTitle = tracks.getOrNull(chapterIdx)?.albumName ?: podcastsLabel
                                val bookId = tracks.getOrNull(chapterIdx)?.playbackSourceId
                                playFrom(tracks, chapterIdx, QueueSource(bookTitle, PlaybackSourceType.BROWSE, bookId))
                                if (positionMs > 0L) {
                                    scope.launch {
                                        kotlinx.coroutines.delay(450L)
                                        controller?.seekTo(positionMs)
                                    }
                                }
                            },
                        )
                        }
                        else -> IsolatedScope {
                            val downloadedCollectionIds = remember(downloadedReleases) {
                                downloadedReleases.mapTo(HashSet()) { it.id }
                            }
                            val localPlaylistIds = remember(localPlaylists) {
                                localPlaylists.mapTo(HashSet()) { it.id }
                            }
                            val libraryArtworkColors = rememberArtworkColors(currentSong?.thumbnailUrl)
                            LibraryScreen(
                            richLibraryCards = true,
                            signedIn = signedIn,
                            state = libraryState,
                            listState = libraryListState,
                            verticalListState = libraryVerticalListState,
                            externalBrandLockup = appDesignStyle == AppDesignStyle.CHORDPLAY,
                            header = if (appDesignStyle == AppDesignStyle.CHORDPLAY) {
                                null
                            } else {
                                {
                                    LibrarySourceSwitcher(
                                        selectedSource = librarySourceFilter,
                                        onSelectSource = { AppSettings.setLibrarySourceFilter(it) },
                                        showSpotify = spotifyLinked,
                                        artworkAccentColor = libraryArtworkColors.colors.firstOrNull(),
                                        hazeState = hazeState,
                                    )
                                }
                            },
                            spotifyLinked = spotifyLinked,
                            onShelfItemClick = onLibraryItemClick,
                            // Every shelf here has a menu behind it now — the account's
                            // own playlists get rename and delete on top of what a saved
                            // album or a Liked Music card gets. Holding an artist still
                            // does nothing; see [onBrowseLongPress].
                            onShelfItemLongPress = onBrowseLongPress,
                            onNewPlaylist = { creatingPlaylist = true },
                            onImportSpotifyPlaylist = { showSpotifyImportDialog = true },
                            onImportCsvPlaylist = {
                                csvImportPicker.launch(
                                    arrayOf(
                                        "text/csv",
                                        "text/comma-separated-values",
                                        "application/csv",
                                        "text/plain",
                                        "*/*",
                                    ),
                                )
                            },
                            onOpenSpotify = { showSpotify = true },
                            onShowAll = { shelf -> libraryShowAll = shelf },
                            showReplayRow = libraryReplayVisible,
                            selectedFilter = librarySelectedFilter,
                            onSelectedFilterChange = { librarySelectedFilter = it },
                            playlistSourceFilter = libraryPlaylistSourceFilter,
                            onPlaylistSourceFilterChange = { libraryPlaylistSourceFilter = it },
                            searchQuery = librarySearchQuery,
                            onSearchQueryChange = { librarySearchQuery = it },
                            searchExpanded = librarySearchExpanded,
                            onSearchExpandedChange = { librarySearchExpanded = it },
                            onOpenReplay = {
                                replayLandingPage = ReplayStoryPage.INTRO
                                showReplay = true
                            },
                            replay = {
                                if (libraryReplayVisible) {
                                    LibraryReplayEntry(
                                        cards = replayCards,
                                        loading = replay.loading,
                                        holder = account?.name.orEmpty(),
                                        memberSince = replay.memberSince,
                                        onOpenReplay = { page ->
                                            replayLandingPage = page
                                            showReplay = true
                                        },
                                    )
                                }
                            },
                            onSignIn = { webSession = WebSessionMode.SIGN_IN },
                            onRetry = viewModel::loadLibrary,
                            refreshing = MainViewModel.Feed.LIBRARY in refreshing,
                            onRefresh = { viewModel.refresh(MainViewModel.Feed.LIBRARY) },
                            pullState = libraryPull,
                            contentPadding = listPadding,
                            links = libraryLinks(),
                            deviceItems = libraryDeviceItems(downloadedReleases) + localPlaylistItems,
                            isOffline = isOffline,
                            downloadedCollectionIds = downloadedCollectionIds,
                            localPlaylistIds = localPlaylistIds,
                        )
                        }
                    }
                }

                // ---- Settings sub-screen overlays ----
                // When a sub-screen is opened from Settings, AnimatedContent keeps
                // "settings" as target so SettingsSheet stays mounted with its scroll.
                // Each overlay is wrapped in an opaque Surface so it fully obscures
                // the preserved SettingsSheet beneath — without it, both screens bleed
                // through each other and text becomes unreadable.
                //
                // Composed ahead of the top bar, inside the page's own Box: out at
                // the root they were drawn over the bar and swallowed its taps, so
                // these pages had no status-bar scrim, title or back button, and
                // Discord (pushed over Account) was covered by the page it opened
                // from — hence skipped while it is up.
                IsolatedScope {
                when (settingsSubScreen.takeUnless { transientUi.showDiscord || showSpotify }) {
                    "account_scrobbling" -> {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = MaterialTheme.colorScheme.background,
                        ) {
                            AccountAndScrobblingScreen(
                                signedIn = signedIn,
                                account = account,
                                channelName = selectedChannelName,
                                onSignIn = {
                                    settingsSubScreen = null
                                    showSettings = false
                                    webSession = WebSessionMode.SIGN_IN
                                },
                                onSwitchChannel = {
                                    viewModel.loadChannels()
                                    transientUi.showAccountSelector = true
                                },
                                onSignOut = { viewModel.signOut() },
                                onOpenListenBrainzLogin = { transientUi.showListenBrainzLogin = true },
                                onOpenLastfmLogin = { transientUi.showLastfmLogin = true },
                                onOpenDiscord = { transientUi.showDiscord = true },
                                onOpenSpotify = { showSpotify = true },
                                contentPadding = listPadding,
                            )
                        }
                    }
                    "sources" -> {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = MaterialTheme.colorScheme.background,
                        ) {
                            SourcesScreen(
                                contentPadding = listPadding,
                                onEditSource = { transientUi.editingSource = it },
                                onEditWebDav = { transientUi.showWebDavEditor = true },
                                onEditSmb = { transientUi.showSmbEditor = true },
                                onConfirmJioSaavn = { transientUi.confirmJioSaavn = true },
                            )
                        }
                    }
                    "listen_together" -> {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = MaterialTheme.colorScheme.background,
                        ) {
                            ListenTogetherScreen(
                                signedIn = signedIn,
                                inviteCode = activeJamInviteCode,
                                inviteServer = activeJamInviteServer,
                                onInviteHandled = {
                                    activeJamInviteCode = null
                                    activeJamInviteServer = null
                                },
                                onSignIn = {
                                    settingsSubScreen = null
                                    showSettings = false
                                    webSession = WebSessionMode.SIGN_IN
                                },
                                contentPadding = listPadding,
                                onEditServer = { transientUi.editingPartyServer = true },
                            )
                        }
                    }
                    "equalizer" -> {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = MaterialTheme.colorScheme.background,
                        ) {
                            EqualizerScreen(contentPadding = listPadding)
                        }
                    }
                    "replay" -> {
                        if (showReplay && !showReplayShare) {
                            Surface(
                                modifier = Modifier.fillMaxSize(),
                                color = MaterialTheme.colorScheme.background,
                            ) {
                                ReplayScreen(
                                    state = replay,
                                    holder = account?.name.orEmpty(),
                                    onPeriodChange = setReplayPeriod,
                                    onOpenStory = { replayStory = it },
                                    onPlaySong = { song ->
                                        playRadio(song, QueueSource(replayLabel, PlaybackSourceType.REPLAY))
                                    },
                                    onOpenArtist = { id, name ->
                                        settingsSubScreen = null
                                        showReplay = false
                                        openByName(id, name, null, BrowseType.ARTIST)
                                    },
                                    onOpenAlbum = { id, title, artist, art ->
                                        settingsSubScreen = null
                                        showReplay = false
                                        openByName(id, title, artist, BrowseType.ALBUM, art)
                                    },
                                    onShare = {
                                        replaySharePage = null
                                        showReplayShare = true
                                    },
                                    contentPadding = listPadding,
                                    listState = replayListState,
                                    landingPage = replayLandingPage,
                                )
                            }
                        }
                    }
                }
                }

                // The top-bar footprint is transparent on every page so the
                // shared app-level gradient is continuous; its controls float
                // as separate circles in both the glass and blur materials.
                val isDetailVisible = detail != null &&
                    (detail.type == BrowseType.ALBUM ||
                        detail.type == BrowseType.PLAYLIST ||
                        detail.type == BrowseType.ARTIST) &&
                    !isLocalDetail && !transientUi.showDiscord && !transientUi.showHistory && !showMelody && !showGenres && !showSettings &&
                    !showAccountScrobbling && !showSources && !showListenTogether && !showEqualizer && !showReplay
                val chromePageColor = if (isDetailVisible) {
                    detailPalette.background
                } else {
                    MaterialTheme.colorScheme.background
                }
                // This is the bottom floor itself turned upside down, not a
                // separately maintained approximation. Both edges therefore
                // share the same curve, height and page-aware colour — including
                // the white theme background in light mode.
                // On an artist page the photograph and logo run up under the status
                // bar, and a fade across them would only muddy them. It comes in as
                // the page scrolls past that header, when content starts passing
                // under the bar and needs the cover.
                val artistListState = detail
                    ?.takeIf { isDetailVisible && it.type == BrowseType.ARTIST }
                    ?.let { detailListStates.getOrPut(it.browseId) { LazyListState() } }
                val isRootBrandLockupActive = appDesignStyle == AppDesignStyle.CHORDPLAY &&
                    detail == null &&
                    !showSettings && !showAccountScrobbling && !showSources && !showListenTogether &&
                    !showEqualizer && !showReplay && !showSpotify && !transientUi.showDiscord && !transientUi.showHistory &&
                    !showMelody && !showGenres && libraryShowAll == null && selectedMoodGenre == null &&
                    !showAllLiveStations &&
                    when (selectedTab) {
                        TAB_HOME -> !offlineMode
                        TAB_RADIO, TAB_PODCASTS, TAB_LIBRARY -> true
                        else -> false
                    }
                val brandLockupTitle = when (selectedTab) {
                    TAB_RADIO -> stringResource(R.string.radio)
                    TAB_PODCASTS -> stringResource(R.string.podcasts)
                    TAB_LIBRARY -> when (librarySourceFilter) {
                        LibrarySourceFilter.ALL -> stringResource(R.string.library)
                        LibrarySourceFilter.YOUTUBE_MUSIC -> stringResource(R.string.library_source_youtube_music)
                        LibrarySourceFilter.LOCAL -> stringResource(R.string.library_source_local)
                        LibrarySourceFilter.SPOTIFY -> if (spotifyLinked) {
                            stringResource(R.string.library_source_spotify)
                        } else {
                            stringResource(R.string.library)
                        }
                    }
                    else -> "ChordPlay"
                }
                val homeArtworkColors = rememberArtworkColors(currentSong?.thumbnailUrl)
                val topFadeAlpha by remember(artistListState, isRootBrandLockupActive, brandCollapseProgress) {
                    derivedStateOf {
                        if (isRootBrandLockupActive) {
                            return@derivedStateOf (brandCollapseProgress * 1.15f).coerceIn(0f, 1f)
                        }
                        val list = artistListState ?: return@derivedStateOf 1f
                        if (list.firstVisibleItemIndex > 0) return@derivedStateOf 1f
                        val header = list.layoutInfo.visibleItemsInfo
                            .firstOrNull { it.index == 0 }?.size?.toFloat()
                            ?: return@derivedStateOf 0f
                        ((list.firstVisibleItemScrollOffset - header * TOP_FADE_START) /
                            (header * TOP_FADE_RAMP)).coerceIn(0f, 1f)
                    }
                }
                BottomFadeScrim(
                    pageColor = chromePageColor,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .rotate(180f)
                        .graphicsLayer { alpha = topFadeAlpha },
                )

                val settingsSearchActive = showSettings && settingsSubScreen == null &&
                    !showAccountScrobbling && !showSources && !showListenTogether &&
                    !showEqualizer && !showReplay && !transientUi.showDiscord && !showSpotify

                FrostedTopBar(
                    homeBrandLockup = if (isRootBrandLockupActive) {
                        HomeBrandLockupConfig(
                            title = brandLockupTitle,
                            collapseProgress = brandCollapseProgress,
                            primaryGlowColor = homeArtworkColors.colors.firstOrNull(),
                            isFestivalActive = isFestivalActive && selectedTab == TAB_HOME,
                            festivalThemeType = festivalThemeType,
                            onFestivalClick = { FestivalTheme.triggerFestivalPopup() },
                            replayYear = if (selectedTab == TAB_HOME) replayYearBadge else null,
                            onCollapsedClick = {
                                playerSheetScope.launch {
                                    activeBrandListState.animateScrollToItem(0)
                                }
                            },
                            sourceSwitcher = if (selectedTab == TAB_LIBRARY) {
                                LibrarySourceLockupConfig(
                                    selectedSource = librarySourceFilter,
                                    showSpotify = spotifyLinked,
                                    onSelectSource = { AppSettings.setLibrarySourceFilter(it) },
                                    artworkAccentColor = homeArtworkColors.colors.firstOrNull(),
                                )
                            } else {
                                null
                            },
                        )
                    } else {
                        null
                    },
                    title = when {
                        showSpotify && detail == null -> stringResource(R.string.spotify)
                        transientUi.showDiscord -> "Discord"
                        transientUi.showHistory -> stringResource(R.string.history)
                        showMelody && detail == null -> stringResource(R.string.melody)
                        showGenres && selectedMoodGenre == null && detail == null -> stringResource(R.string.explore)
                        showAllLiveStations && detail == null -> stringResource(R.string.live_stations)
                        libraryShowAll != null && detail == null -> libraryShowAll?.title.orEmpty()
                        showAccountScrobbling -> stringResource(R.string.account_scrobbling)
                        showSources -> stringResource(R.string.sources)
                        showListenTogether -> stringResource(R.string.listen_together)
                        showEqualizer -> stringResource(R.string.equalizer)
                        showSettings -> stringResource(R.string.settings)
                        showReplay -> stringResource(R.string.replay)
                        detail != null && detailSelectionMode -> stringResource(R.string.n_selected, selectedDetailSongs.size)
                        detail != null && detailActiveShelf != null -> detailActiveShelf?.title.orEmpty()
                        detail != null -> detail.title
                        selectedMoodGenre != null -> selectedMoodGenre?.title.orEmpty()
                        selectedTab == TAB_HOME && offlineMode -> stringResource(R.string.offline_home)
                        else -> pageTabs.getValue(selectedTab).let {
                            if (it.label == "Play") stringResource(R.string.listen_now) else it.label
                        }
                    },
                    // Every page, in either material, uses separated floating
                    // circles over the shared gradient — no full-width pane.
                    transparentBackdrop = true,
                    artworkPageChrome = true,
                    backButtonHazeState = hazeState,
                    trailingTitle = if (detail != null && detailActiveShelf != null) detail.title else null,
                    // Search has no large in-list header to hand the title back to —
                    // the field takes that space — so its bar title is always up.
                    scrolled = when {
                        showSettings || showAccountScrobbling || showSources || showListenTogether ||
                            showEqualizer ||
                            transientUi.showDiscord || transientUi.showHistory || showGenres || showAllLiveStations ||
                            (libraryShowAll != null && detail == null) ||
                            (detail != null && detailActiveShelf != null) ||
                            selectedMoodGenre != null -> true
                        showMelody -> melodyScrolled
                        // The page leads with its own large "Replay", so the bar
                        // stays out of the way until that has been scrolled off.
                        showReplay -> replayScrolled
                        detail != null && detailSelectionMode -> true
                        detail != null -> detailScrolled
                        else -> scrolled || selectedTab == TAB_SEARCH
                    },
                    refreshing = currentFeed != null && currentFeed in refreshing,
                    pullFraction = { currentPull?.distanceFraction ?: 0f },
                    onBack = when {
                        detail != null && showSpotify -> ({ viewModel.closeDetail(); Unit })
                        showSpotify && detail == null -> ({ showSpotify = false })
                        transientUi.showDiscord -> ({ transientUi.showDiscord = false })
                        transientUi.showHistory -> ({ transientUi.showHistory = false })
                        showMelody && detail == null -> ({ showMelody = false })
                        showGenres && detail == null -> ({
                            if (selectedMoodGenre != null) viewModel.closeMoodGenre() else showGenres = false
                            Unit
                        })
                        showAllLiveStations && detail == null -> ({ showAllLiveStations = false })
                        libraryShowAll != null && detail == null -> ({ libraryShowAll = null })
                        showAccountScrobbling -> ({ showAccountScrobbling = false })
                        showSources -> ({ showSources = false })
                        showListenTogether -> ({ showListenTogether = false })
                        showEqualizer -> ({ showEqualizer = false })
                        settingsSubScreen != null -> ({ settingsSubScreen = null })
                        showSettings -> ({
                            if (currentSettingsSection != null) {
                                currentSettingsSection = currentSettingsSection?.parentSection()
                            } else {
                                showSettings = false
                                if (detail == null && !showReplay) selectedTab = startTab
                            }
                        })
                        showReplay -> ({ showReplay = false })
                        detailActiveShelf != null -> ({ detailActiveShelf = null })
                        detail != null && detailSelectionMode -> ({
                            detailSelectionMode = false
                            selectedDetailSongs = emptyMap()
                        })
                        detail != null -> ({ viewModel.closeDetail(); Unit })
                        selectedMoodGenre != null -> ({ viewModel.closeMoodGenre(); Unit })
                        else -> null
                    },
                    modifier = Modifier.align(Alignment.TopCenter),
                    actionsShown = !settingsSearchActive,
                    accessoryHasOwnSurface = settingsSearchActive,
                    accessory = when {
                        settingsSearchActive -> {
                            {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onGloballyPositioned { settingsSearchHost.dock.slotBounds = it.boundsInRoot() },
                                ) {
                                    SettingsDockingSearchField(
                                        state = settingsSearchHost.dock,
                                        query = settingsSearchHost.query,
                                        onQueryChange = { settingsSearchHost.onQueryChange(it) },
                                        surface = artworkPageSurface(CircleShape, hazeState),
                                    )
                                }
                            }
                        }
                        pageDestination == "$TAB_KEY$TAB_SEARCH" -> {
                            {
                                // The search field lives up here in the bar, beside the
                                // account photo, so it answers the nav bar's Search tap
                                // itself: focus and keyboard, the way the page used to.
                                val keyboard = LocalSoftwareKeyboardController.current
                                LaunchedEffect(searchFocusRequested) {
                                    if (searchFocusRequested) {
                                        searchFieldFocus.requestFocus()
                                        keyboard?.show()
                                        searchFocusRequested = false
                                    }
                                }
                                SearchField(
                                    query = query,
                                    onQueryChange = viewModel::onQueryChange,
                                    onSubmit = viewModel::submitSearch,
                                    focusRequester = searchFieldFocus,
                                    placeholder = org.jetbrains.compose.resources.stringResource(
                                        when {
                                            isOffline -> SharedRes.string.offline_search_hint
                                            searchSource == SearchSource.LOCAL -> SharedRes.string.search_library_hint
                                            searchSource == SearchSource.LIBRARY -> SharedRes.string.search_library_hint
                                            searchSource == SearchSource.ADDONS -> SharedRes.string.search_addons_hint
                                            else -> SharedRes.string.search_hint
                                        },
                                    ),
                                )
                            }
                        }
                        else -> null
                    },
                    actions = {
                        // This is intentionally scoped to Listen together: the
                        // round-trip time is meaningful while coordinating a
                        // party, but would be noise in the rest of the app.
                        if (showListenTogether) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp),
                            ) {
                                when (val state = partyServerStatus) {
                                    is ServerConnectionState.CustomFallback -> {
                                        Icon(
                                            Icons.Rounded.CloudOff,
                                            contentDescription = stringResource(R.string.listen_together_top_bar_fallback, stringResource(R.string.listen_together_ping, state.latencyMs)),
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = stringResource(R.string.listen_together_ping, state.latencyMs),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.error,
                                            maxLines = 1,
                                        )
                                    }
                                    is ServerConnectionState.CustomOnline -> {
                                        Text(
                                            text = stringResource(R.string.listen_together_ping, state.latencyMs),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                        )
                                    }
                                    is ServerConnectionState.DefaultOnline -> {
                                        Text(
                                            text = stringResource(R.string.listen_together_ping, state.latencyMs),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                        )
                                    }
                                    ServerConnectionState.Checking -> {
                                        Text(
                                            text = stringResource(R.string.listen_together_server_checking),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                        )
                                    }
                                    ServerConnectionState.Offline -> {
                                        Text(
                                            text = stringResource(R.string.listen_together_server_offline_dash),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.error,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                        // Only worth surfacing where there's room for it and it won't
                        // be mistaken for a per-page action — Home, at rest.
                        if (!showSettings && !showAccountScrobbling && !showSources && !showListenTogether && !showEqualizer &&
                            detail == null && selectedTab == TAB_HOME
                        ) {
                            updateNotice?.let { update ->
                                IconButton(onClick = { showUpdateDialog = true }) {
                                    Icon(
                                        // An arrow rising out of a bar, not the
                                        // little phone-with-an-arrow: at 24dp the
                                        // handset outline is mush, and the glyph
                                        // has to read as "newer version" rather
                                        // than as "something about your device".
                                        Icons.Rounded.Upgrade,
                                        contentDescription = stringResource(R.string.update_available, update.version),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                        if (!showSettings && !showAccountScrobbling) {
                            // Left of the account photo, and only on Library itself:
                            // a history is a record of what was played, which reads
                            // as that tab's business rather than every tab's.
                            if (!transientUi.showHistory && !showReplay && !transientUi.showDiscord && libraryShowAll == null &&
                                detail == null && selectedTab == TAB_LIBRARY
                            ) {
                                IconButton(
                                    onClick = {
                                        transientUi.showHistory = true
                                        viewModel.loadHistory()
                                    },
                                ) {
                                    Icon(
                                        Icons.Rounded.History,
                                        contentDescription = stringResource(R.string.listening_history),
                                        tint = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                            // Left of the account photo, and only on a Library
                            // "Show all" grid — the same control the Downloads
                            // folder offers (see `LocalSearchField`), adapted to
                            // the one thing a playlist or album card carries: a
                            // title.
                            if (libraryShowAll != null && detail == null) {
                                IconButton(onClick = {
                                    AppSettings.setLibraryViewMode(
                                        if (libraryViewMode == LibraryViewMode.GRID) LibraryViewMode.LIST else LibraryViewMode.GRID,
                                    )
                                }) {
                                    Icon(
                                        imageVector = if (libraryViewMode == LibraryViewMode.GRID) {
                                            Icons.AutoMirrored.Rounded.ViewList
                                        } else {
                                            Icons.Rounded.GridView
                                        },
                                        contentDescription = if (libraryViewMode == LibraryViewMode.GRID) {
                                            "Switch to list view"
                                        } else {
                                            "Switch to grid view"
                                        },
                                        tint = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                Box {
                                    IconButton(onClick = { transientUi.librarySortMenuOpen = true }) {
                                        Icon(
                                            Icons.Rounded.Sort,
                                            contentDescription = stringResource(R.string.sort_library),
                                            tint = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                    LibrarySortMenu(
                                        expanded = transientUi.librarySortMenuOpen,
                                        selected = librarySort,
                                        onSelect = AppSettings::setLibrarySort,
                                        onDismiss = { transientUi.librarySortMenuOpen = false },
                                    )
                                }
                            }
                            // Left of the account photo, and only on an album or
                            // playlist page — an artist page has no single track
                            // list to reorder, and the device folders already
                            // carry this same control themselves (see
                            // `LocalSearchField`).
                            if (detail != null && !isLocalDetail && detail.type != BrowseType.ARTIST) {
                                if (detailSelectionMode) {
                                    val allSongs = (detail.songs as? UiState.Success)?.data.orEmpty()
                                    val targetItems = visibleDetailSelectionItems.ifEmpty {
                                        assignDetailSongKeys(allSongs).map { it.key to it.song }
                                    }
                                    val allSelected = targetItems.isNotEmpty() &&
                                        targetItems.all { (key, _) -> key in selectedDetailSongs }
                                    IconButton(
                                        onClick = {
                                            selectedDetailSongs = if (allSelected) {
                                                selectedDetailSongs - targetItems.map { it.first }.toSet()
                                            } else {
                                                selectedDetailSongs + targetItems.toMap()
                                            }
                                        },
                                    ) {
                                        Icon(
                                            imageVector = if (allSelected) Icons.Rounded.DoneAll else Icons.Rounded.SelectAll,
                                            contentDescription = stringResource(if (allSelected) R.string.deselect_all else R.string.select_all),
                                            tint = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            detailSelectionMode = false
                                            selectedDetailSongs = emptyMap()
                                            visibleDetailSelectionItems = emptyList()
                                        },
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = stringResource(R.string.cancel),
                                            tint = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                } else {
                                    if (detail.type == BrowseType.PLAYLIST || detail.type == BrowseType.ALBUM) {
                                        IconButton(
                                            onClick = {
                                                selectedDetailSongs = emptyMap()
                                                detailSelectionMode = true
                                            },
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Checklist,
                                                contentDescription = stringResource(R.string.select_songs),
                                                tint = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }
                                    // The menu itself is [FrostedSortMenu], composed
                                    // with the app's other frosted overlays further
                                    // down — in the main hierarchy, where the haze
                                    // can see the content it blurs.
                                    IconButton(onClick = { songSortMenuOpen = true }) {
                                        Icon(
                                            Icons.Rounded.Sort,
                                            contentDescription = stringResource(R.string.sort_songs),
                                            tint = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                            // Left of the account photo, on an artist page: iOS's
                            // share glyph, sending the artist's channel link — the
                            // one YouTube Music itself shares for an artist.
                            if (detail != null && !isLocalDetail && detail.type == BrowseType.ARTIST &&
                                detailActiveShelf == null && detail.browseId.startsWith("UC")
                            ) {
                                IconButton(
                                    onClick = {
                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(
                                                Intent.EXTRA_TEXT,
                                                "https://music.youtube.com/channel/${detail.browseId}",
                                            )
                                        }
                                        context.startActivity(Intent.createChooser(sendIntent, detail.title))
                                    },
                                ) {
                                    Icon(
                                        Icons.Rounded.IosShare,
                                        contentDescription = stringResource(R.string.share),
                                        tint = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                            // Left of the account photo, and only there while
                            // there is a batch to report on — see
                            // [TopBarDownloadButton], which decides that for
                            // itself rather than being told.
                            TopBarDownloadButton(onClick = { transientUi.showDownloadManager = true })
                            TopBarAccountButton(
                                account = account,
                                onClick = {
                                    if (signedIn) {
                                        viewModel.loadChannels()
                                        transientUi.showAccountSelector = true
                                    } else showSettings = true
                                },
                                onSwipeProfile = { forward -> viewModel.stepProfile(forward) },
                            )
                        }
                    },
                )

                // Drawn before the bars so their own glass reads on top of it.
                BottomFadeScrim(
                    withMiniPlayer = hasPlayerSong,
                    // Not the wash: by the foot of the screen the page has finished
                    // easing out of it and into this, so this is what is actually
                    // under the tab bar.
                    pageColor = chromePageColor,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )

                // Whichever bar is drawing reports its height here, for the
                // guard to read at layout — never in composition, see the guard.
                val floatingBarsHeight = remember { mutableIntStateOf(0) }
                FloatingBarsTapGuard(
                    barsHeight = { floatingBarsHeight.intValue },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )

                val tabScrollJob = remember { arrayOfNulls<Job>(1) }
                // One tab handler, whichever bar is drawing it.
                val onTabSelected: (Int) -> Unit = { index ->
                    val atRoot = detail == null && !showSettings && !showSpotify && !transientUi.showDiscord &&
                        !transientUi.showHistory && !showMelody && !showGenres && !showAllLiveStations &&
                        !showReplay && libraryShowAll == null
                    if (index == selectedTab) {
                        if (atRoot) {
                            tabScrollJob[0]?.cancel()
                            tabScrollJob[0] = scope.launch {
                                if (currentListState.firstVisibleItemIndex > 8) {
                                    currentListState.scrollToItem(6)
                                }
                                currentListState.animateScrollToItem(0)
                            }
                        }
                        viewModel.clearDetail()
                        viewModel.closeMoodGenre()
                        libraryShowAll = null
                        if (index == TAB_LIBRARY) {
                            transientUi.savedLibraryDetailStack = emptyList()
                            transientUi.savedLibraryShowAll = null
                        }
                    } else {
                        if (selectedTab == TAB_LIBRARY) {
                            transientUi.savedLibraryDetailStack = detailStack
                            transientUi.savedLibraryShowAll = libraryShowAll
                        }
                        viewModel.clearDetail()
                        viewModel.closeMoodGenre()
                        libraryShowAll = null
                        if (index == TAB_LIBRARY) {
                            if (transientUi.savedLibraryDetailStack.isNotEmpty()) {
                                viewModel.restoreDetailStack(transientUi.savedLibraryDetailStack)
                                transientUi.savedLibraryDetailStack = emptyList()
                            }
                            if (transientUi.savedLibraryShowAll != null) {
                                libraryShowAll = transientUi.savedLibraryShowAll
                                transientUi.savedLibraryShowAll = null
                            }
                        }
                    }
                    showSettings = false
                    showAccountScrobbling = false
                    showSources = false
                    showListenTogether = false
                    showEqualizer = false
                    showReplay = false
                    settingsSubScreen = null
                    transientUi.showHistory = false
                    showMelody = false
                    showGenres = false
                    showAllLiveStations = false
                    transientUi.showDiscord = false
                    showSpotify = false
                    selectedTab = index
                    GlassMotion.nav.moved()

                    // Every search tab tap resets the field, focuses it, and opens
                    // the keyboard through SearchScreen's focus request.
                    if (index == TAB_SEARCH) {
                        viewModel.onQueryChange("")
                        searchFocusRequested = true
                    }
                }

                val hideBottomDockForSelection = detailSelectionMode && detail != null && !pageCoveredByPlayer
                LaunchedEffect(hideBottomDockForSelection) {
                    if (hideBottomDockForSelection) {
                        floatingBarsHeight.intValue = 0
                    }
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = hideBottomDockForSelection,
                    enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 2 },
                    exit = fadeOut(tween(150)) + slideOutVertically(tween(180)) { it / 2 },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    val activeDetail = detail
                    val selectedSongs = selectedDetailSongs.values.toList()
                    val canRemoveFromPlaylist = activeDetail != null && viewModel.canRemovePlaylistTrack(activeDetail.browseId)
                    val hasSelection = selectedSongs.isNotEmpty()
                    val barShape = RoundedCornerShape(28.dp)
                    Surface(
                        color = Color.Transparent,
                        shape = barShape,
                        modifier = Modifier
                            .widthIn(max = FLOATING_BAR_MAX_WIDTH)
                            .fillMaxWidth()
                            .then(artworkPageSurface(barShape, hazeState))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), barShape),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SelectionDockAction(
                                icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                label = stringResource(R.string.playlist_short),
                                contentDescription = stringResource(R.string.add_to_playlist),
                                enabled = hasSelection,
                                tint = MaterialTheme.colorScheme.onSurface,
                                onClick = {
                                    if (activeDetail != null && hasSelection) {
                                        collectionPlaylistTarget = CollectionPlaylistTarget(
                                            title = activeDetail.title,
                                            subtitle = activeDetail.subtitle,
                                            thumbnailUrl = activeDetail.thumbnailUrl,
                                            sourceBrowseId = activeDetail.browseId,
                                            songs = selectedSongs,
                                        )
                                        detailSelectionMode = false
                                        selectedDetailSongs = emptyMap()
                                        visibleDetailSelectionItems = emptyList()
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                            SelectionDockAction(
                                icon = Icons.Rounded.Download,
                                label = stringResource(R.string.download),
                                contentDescription = stringResource(R.string.download),
                                enabled = hasSelection,
                                tint = MaterialTheme.colorScheme.onSurface,
                                onClick = {
                                    if (activeDetail != null && hasSelection) {
                                        selectedSongs.forEach { Downloads.enqueue(context, it, activeDetail.title) }
                                        showQueueNotice(context.getString(R.string.downloading_n_songs, selectedSongs.size))
                                        detailSelectionMode = false
                                        selectedDetailSongs = emptyMap()
                                        visibleDetailSelectionItems = emptyList()
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                            if (canRemoveFromPlaylist) {
                                SelectionDockAction(
                                    icon = Icons.Rounded.DeleteOutline,
                                    label = stringResource(R.string.remove),
                                    contentDescription = stringResource(R.string.remove),
                                    enabled = hasSelection,
                                    tint = MaterialTheme.colorScheme.error,
                                    onClick = {
                                        if (activeDetail != null && hasSelection) {
                                            confirmBulkPlaylistRemoval = activeDetail.browseId to selectedSongs
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = !hideBottomDockForSelection,
                    enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 2 },
                    exit = fadeOut(tween(150)) + slideOutVertically(tween(180)) { it / 2 },
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                if (useIntegratedDock) Column(
                    modifier = Modifier
                        .widthIn(max = FLOATING_BAR_MAX_WIDTH)
                        .fillMaxWidth()
                        .onSizeChanged { floatingBarsHeight.intValue = it.height },
                ) {
                    QueueActionNoticeHost(queueNotice)
                    // Liquid glass replaces the two stacked bars with the single
                    // component they are stacked to imitate: the now playing
                    // controls dock into the tab bar rather than riding above it,
                    // and the pair folds together on scroll. See [GlassNavBar].
                    IsolatedScope {
                        GlassNavBar(
                            tabs = tabs,
                            selectedIndex = selectedBarIndex,
                            onTabSelected = { index -> onTabSelected(barPages[index]) },
                            scrollConnection = navBarScroll,
                            song = player.song,
                            isPlaying = player.isPlaying,
                            isLoading = playPauseBusy,
                            playbackPosition = player.position,
                            durationMs = player.durationMs,
                            onSeek = { targetMs ->
                                controller?.let { mediaController ->
                                    val duration = mediaController.duration
                                    if (duration > 0L) {
                                        mediaController.seekTo(targetMs.coerceIn(0L, duration))
                                    }
                                }
                            },
                            onPlayPause = {
                                togglePlayPause()
                            },
                            onNext = { controller?.seekToNextMediaItem() },
                            onPrevious = { controller?.seekToPrevious() },
                            onExpand = if (reducePlayerMotion) {
                                { showNowPlaying = true }
                            } else {
                                playerSheetMotion::open
                            },
                            controlsLocked = controlsLocked,
                            onBlockedControl = showHostOnlyNotice,
                            dock = activeDock,
                            pull = playerSheetMotion.takeIf { !reducePlayerMotion },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                } else Column(
                    modifier = Modifier
                        .widthIn(max = FLOATING_BAR_MAX_WIDTH)
                        .fillMaxWidth()
                        .onSizeChanged { floatingBarsHeight.intValue = it.height },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    QueueActionNoticeHost(queueNotice)
                    if (hasPlayerSong) {
                        IsolatedScope {
                            player.song?.let { song ->
                                MiniPlayer(
                                    song = song,
                                    isPlaying = player.isPlaying,
                                    isLoading = playPauseBusy,
                                    hazeState = hazeState,
                                    playbackPosition = player.position,
                                    durationMs = player.durationMs,
                                    isLive = player.isLive,
                                    onSeek = { targetMs ->
                                        controller?.let { mediaController ->
                                            if (!mediaController.isCurrentMediaItemSeekable) return@let
                                            val duration = mediaController.duration
                                            if (duration > 0L) {
                                                mediaController.seekTo(targetMs.coerceIn(0L, duration))
                                            }
                                        }
                                    },
                                    onPlayPause = {
                                        togglePlayPause()
                                    },
                                    onNext = { controller?.seekToNextMediaItem() },
                                    onPrevious = {
                                        if (player.isLive) controller?.seekToPreviousMediaItem() else controller?.seekToPrevious()
                                    },
                                    onExpand = if (reducePlayerMotion) {
                                        { showNowPlaying = true }
                                    } else {
                                        playerSheetMotion::open
                                    },
                                    controlsLocked = controlsLocked,
                                    onBlockedControl = showHostOnlyNotice,
                                    dock = activeDock,
                                    pull = playerSheetMotion.takeIf { !reducePlayerMotion },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Spacer(Modifier.height(8.dp))
                            }
                        }
                    }
                    FloatingBottomBar(
                        tabs = tabs,
                        selectedIndex = selectedBarIndex,
                        hazeState = hazeState,
                        onTabSelected = { index -> onTabSelected(barPages[index]) },
                    )
                }
                }

                if (LocalSeasonalTheme.current == SeasonalTheme.WINTER &&
                    !showNowPlaying && !showReplay && replayStory == null
                ) {
                    WinterSnowOverlay(modifier = Modifier.fillMaxSize())
                }

                val showNewYearBanner by AppSettings.showNewYearBanner.collectAsStateWithLifecycle()
                androidx.compose.animation.AnimatedVisibility(
                    visible = showNewYearBanner && !showNowPlaying && !showReplay && replayStory == null,
                    enter = slideInVertically(initialOffsetY = { -it / 2 }) + fadeIn(),
                    exit = slideOutVertically(targetOffsetY = { -it / 2 }) + fadeOut(),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(
                            top = topBarHeight() + 8.dp,
                            start = 16.dp,
                            end = 16.dp,
                        ),
                ) {
                    NewYearBanner(
                        onAccept = { AppSettings.acceptNewYearBanner() },
                        onDismiss = { AppSettings.dismissNewYearBanner() },
                    )
                }
            }

        }

        // One body for both presentations of the track menu: the sheet the ⋮
        // and the player open, and the popup a held row lifts into. Every
        // callback below is the same in either; only the frame differs.
        val songMenuBody: @Composable (Song) -> Unit = { song ->
            // Set by whoever opened it — see [menuFromPlayer]. It cannot be
            // read off the player's own visibility any more, because on a
            // tablet the player is visible whatever the menu was opened from.
            val fromPlayer = menuFromPlayer
            val share: () -> Unit = {
                songActions = null
                shareSongTarget = song
            }
            // Navigating has to take the player down with the sheet, or the
            // page it opens lands behind a still-covering player.
            // The track's cover stands in for an album's, but never for an
            // artist's picture — that page loads its own.
            val openPage: (String, String, String, BrowseType) -> Unit = { id, title, sub, type ->
                songActions = null
                dismissPlayer()
                val art = song.thumbnailUrl.takeUnless { type == BrowseType.ARTIST }
                viewModel.openDetail(id, title, sub, art, type)
            }
            // Video vs audio, moved here from the player's own controls: it is
            // the same kind of choice as Revert to original / Upgrade
            // quality just above it — which recording is playing — so it now
            // sits in the same list rather than as a control of its own.
            //
            // Mirrors what the pill used to compute, keyed to this sheet's
            // own [song] rather than a `nowPlaying` lambda parameter: an
            // in-flight optimistic swap is still read off [optimisticVersionSong]
            // so a menu opened mid-switch describes the version actually
            // becoming current, not the one about to be left.
            val versionSwitchBusy = switchingAudioVersion || versionAlignmentInProgress
            val (menuIsAudioVersion, onToggleVersion) = resolveAudioVersionToggle(song)
            // The library toggle needs tokens only YouTube can mint, and the
            // rating it comes back with is more authoritative than anything
            // the library feed knew — so the menu asks as it opens.
            LaunchedEffect(song.videoId) { viewModel.loadSongMenu(song.videoId) }
            val removal = playlistSongMenu?.takeIf {
                !fromPlayer && it.song.videoId == song.videoId &&
                    it.accountId == activeAccountId && it.profileId == activeProfileId &&
                    (playlistOwnership[it.browseId] == true || it.browseId.startsWith("local:playlist:")) &&
                    viewModel.canRemovePlaylistTrack(it.browseId)
            }
            SongActionsMenu(
                song = song,
                signedIn = signedIn,
                likeStatus = likeStatuses[song.videoId] ?: LikeStatus.INDIFFERENT,
                onPlayNext = { playNext(song); songActions = null },
                onAddToQueue = { addToQueue(song); songActions = null },
                onStartRadio = { startRadio(song); songActions = null },
                // Stays open: the row it replaces itself with is the
                // progress, and closing the sheet would hide the only
                // answer to "did that work?".
                onDownload = { downloadSong(song) },
                // The other direction: a device file going up to the
                // server. Closed first, unlike a download — progress and
                // the summary notice live outside the sheet.
                onUploadToWebDav =
                    if (com.music.bitchord.data.webdav.WebDavConfig.isConfigured(webdavUrl) &&
                        com.music.bitchord.data.webdav.WebDavUploads.isUploadable(song)
                    ) {
                        {
                            songActions = null
                            uploadToWebDav(listOf(song))
                        }
                    } else {
                        null
                    },
                // The sheet stays up for a rating: it shows the new state
                // in place, and people often thumb a song and then queue it.
                onToggleLike = {
                    val wasLiked = (likeStatuses[song.videoId] ?: LikeStatus.INDIFFERENT) == LikeStatus.LIKE
                    viewModel.toggleLike(song.videoId)
                    if (signedIn) {
                        DialToasts.show(
                            context.getString(if (wasLiked) R.string.toast_unliked else R.string.toast_liked),
                            if (wasLiked) ToastGlyph.REMOVED else ToastGlyph.DONE,
                        )
                    }
                },
                onToggleDislike = {
                    val previousStatus = viewModel.toggleDislike(song.videoId)
                    if (
                        previousStatus != null &&
                        shouldSkipAfterDislike(
                            previousStatus = previousStatus,
                            targetVideoId = song.videoId,
                            currentVideoId = player.song?.videoId,
                        )
                    ) {
                        controller?.seekToNextMediaItem()
                    }
                },
                onAddToPlaylist = {
                    songActions = null
                    viewModel.loadPlaylists()
                    playlistTarget = song
                },
                onRemoveFromPlaylist = removal?.let {
                    {
                        songActions = null
                        confirmPlaylistRemoval = it
                    }
                },
                onOpenAlbum = { id ->
                    openPage(
                        id,
                        song.albumName ?: song.title,
                        song.artist,
                        BrowseType.ALBUM,
                    )
                },
                onOpenArtist = { id ->
                    openPage(id, song.artist, context.getString(R.string.artist), BrowseType.ARTIST)
                },
                // Only the player's copy of a track is ever missing these
                // and backfilling — a row opened from a list already has
                // whatever ids it's ever going to have.
                resolvingLinks = if (fromPlayer) linksLoading else menuLinksLoading,
                showSleepTimer = fromPlayer || controller?.currentMediaItem != null,
                // Offered for every playing track with a YouTube upload
                // behind it, not only for one an upgrade visibly swapped:
                // a source ranked above YouTube can be playing its own
                // idea of the song from the first second, and a wrong
                // match sounds like a wrong match whether or not anything
                // announced itself. See [Song.hasYouTubeOriginal].
                onRollbackToOriginal = if (song.hasYouTubeOriginal() &&
                    // Nothing to revert *from*: the listener is hearing a
                    // file they saved, not a stream anything chose.
                    song.localUri == null &&
                    // Already there, and the menu says so with the row
                    // below instead.
                    song.videoId !in pinnedToOriginal &&
                    // And the same for a track that got back here without
                    // the listener asking: an upgrade that failed to prove
                    // itself is reverted automatically and pins nothing, so
                    // this row was being offered for a track already on
                    // YouTube's own stream, where it does nothing.
                    !playingYouTubesOwn(song.videoId, controller) &&
                    controller?.currentMediaItem?.mediaId == song.videoId
                ) {
                    {
                        controller?.revertToOriginal()
                        songActions = null
                    }
                } else {
                    null
                },
                // The way back, and for a pinned track the only one: it is
                // held off the automatic search on purpose, so nothing but
                // this will ever offer it a better copy again. Also shown
                // for a track whose upgrade failed and was reverted, which
                // is likewise sitting on YouTube's own stream with nothing
                // due to look at it again — [QualityUpgrade.refuseUpgrades]
                // takes a broken track off the automatic path for the rest
                // of the session, and `askByHand` is what clears that.
                onUpgradeQuality = if ((
                    song.videoId in pinnedToOriginal ||
                        playingYouTubesOwn(song.videoId, controller)
                    ) &&
                    // A track playing off a file the listener saved is not
                    // playing a stream anything could upgrade — the pin on
                    // it is only waiting for the day it is streamed again.
                    song.localUri == null &&
                    controller?.currentMediaItem?.mediaId == song.videoId
                ) {
                    {
                        controller.upgradeQuality()
                        songActions = null
                    }
                } else {
                    null
                },
                upgradeQualityInProgress = song.videoId in qualityUpgradesInFlight,
                onToggleAudioVersion = onToggleVersion,
                isAudioVersion = menuIsAudioVersion,
                versionSwitching = versionSwitchBusy,
                // Hidden outright when there's no real YouTube id behind
                // this row to build a link from — SongActionsSheet already
                // drops it for a local file via `isOffline`, this catches
                // the rest.
                onShare = share.takeIf { song.videoId.isNotBlank() },
                onCopyLog = if (fromPlayer) {
                    {
                        songActions = null
                        scope.launch {
                            val text = TrackLog.forTrack(song, NerdStats.current.value)
                            clipboard.setText(AnnotatedString(text))
                            // The line count, not just "copied": it is the
                            // one thing the system's own paste confirmation
                            // doesn't say, and an empty log is a real
                            // outcome worth seeing rather than a silent one.
                            Toast.makeText(
                                context,
                                context.resources.getQuantityString(
                                    R.plurals.log_copied_line_count,
                                    text.lineSequence().count(),
                                    text.lineSequence().count(),
                                ),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                } else {
                    null
                },
                onLyricsOffset = null,
                onOpenAudioEffects = if (fromPlayer || controller?.currentMediaItem != null) {
                    {
                        songActions = null
                        com.music.bitchord.ui.components.AudioEffects.open(null)
                    }
                } else {
                    null
                },
                showSongFixes = fromPlayer,
                onDismissMenu = { songActions = null },
                onOpenComments = if (fromPlayer && song.localUri == null &&
                    com.music.bitchord.data.comments.TrackCommentsRepository.isValidYouTubeVideoId(song.videoId)
                ) {
                    {
                        songActions = null
                        openCommentsNonce++
                    }
                } else {
                    null
                },
            )
        }

        val renderPlaylistOverlays: @Composable (com.music.bitchord.ui.components.backdrop.Backdrop, HazeState?) -> Unit = { overlayBackdrop, overlayHaze ->
            val pinnedPlaylists by AppSettings.pinnedPlaylists.collectAsStateWithLifecycle()
            val pickerPlaylists = remember(localPlaylists, playlists, context) {
                val localAsUserPlaylists = localPlaylists.map { lp ->
                    UserPlaylist(
                        playlistId = lp.browseId,
                        title = lp.title,
                        subtitle = context.getString(R.string.local_playlist_subtitle, lp.songs.size),
                        thumbnailUrl = lp.songs.firstOrNull { !it.thumbnailUrl.isNullOrBlank() }?.thumbnailUrl,
                    )
                }
                localAsUserPlaylists + playlists.filterNot { it.playlistId.startsWith("local:playlist:") }
            }
            val songRequest = if (playlistTarget != null || creatingPlaylist) {
                SongPlaylistSheetRequest(
                    song = playlistTarget,
                    startCreating = playlistTarget == null && creatingPlaylist,
                )
            } else {
                null
            }
            val dismissSongOverlay = {
                playlistTarget = null
                creatingPlaylist = false
            }
            AnimatedPlaylistOverlaySheet(
                item = songRequest,
                backdrop = overlayBackdrop,
                backdropRecorded = overlayBackdrop !== effectiveAppBackdrop || glassSamplesBackdrop,
                hazeState = overlayHaze,
                thumbnailUrl = { it.song?.thumbnailUrl },
                onDismiss = dismissSongOverlay,
            ) { req ->
                val target = req.song
                key(target?.videoId, activeAccountId, activeProfileId) {
                    val membership = if (target == null || req.startCreating || target.isLocalOnly) {
                        com.music.bitchord.ui.PlaylistPickerMembershipState()
                    } else {
                        val state = remember { viewModel.observePickerMembership(target.videoId) }
                        LaunchedEffect(Unit) { viewModel.refreshPickerMembership(target.videoId) }
                        state.collectAsStateWithLifecycle().value
                    }
                    PlaylistPickerSheet(
                        playlists = pickerPlaylists,
                        loading = playlistsLoading,
                        song = target,
                        membership = membership,
                        startCreating = req.startCreating,
                        pinnedPlaylists = pinnedPlaylists,
                        onDismiss = dismissSongOverlay,
                        onCommit = { toAdd, toRemove ->
                            target?.let { song ->
                                viewModel.updatePlaylistsForSong(toAdd, toRemove, song) { added, removed, alreadyThere, failed ->
                                    val text = when {
                                        added > 0 && removed > 0 -> context.getString(R.string.playlists_updated)
                                        added > 1 -> context.resources.getQuantityString(
                                            R.plurals.added_to_playlists_notice, added, added,
                                        )
                                        added == 1 -> context.getString(R.string.song_added_to_playlist)
                                        removed > 0 -> context.getString(R.string.song_removed_from_playlist)
                                        alreadyThere > 0 && failed == 0 -> context.getString(R.string.song_already_in_playlist)
                                        else -> context.getString(R.string.failed)
                                    }
                                    val glyph = when {
                                        added > 0 -> ToastGlyph.DONE
                                        removed > 0 -> ToastGlyph.REMOVED
                                        alreadyThere > 0 && failed == 0 -> ToastGlyph.INFO
                                        else -> ToastGlyph.ERROR
                                    }
                                    DialToasts.show(text, glyph)
                                    showQueueNotice(text)
                                }
                            }
                            dismissSongOverlay()
                        },
                        onAdd = { picked ->
                            target?.let { song ->
                                viewModel.addToPlaylists(picked, song) { added, alreadyThere, failed ->
                                    val text = when {
                                        added > 1 -> context.resources.getQuantityString(
                                            R.plurals.added_to_playlists_notice, added, added,
                                        )
                                        added == 1 -> context.getString(R.string.song_added_to_playlist)
                                        alreadyThere > 0 && failed == 0 ->
                                            context.getString(R.string.song_already_in_playlist)
                                        else -> context.getString(R.string.failed)
                                    }
                                    val glyph = when {
                                        added > 0 -> ToastGlyph.DONE
                                        alreadyThere > 0 && failed == 0 -> ToastGlyph.INFO
                                        else -> ToastGlyph.ERROR
                                    }
                                    DialToasts.show(text, glyph)
                                    showQueueNotice(text)
                                }
                            }
                            dismissSongOverlay()
                        },
                        onCreate = { title, privacy ->
                            viewModel.createPlaylist(title, privacy, target)
                            dismissSongOverlay()
                        },
                        isSignedIn = signedIn,
                        onCreateLocal = { title ->
                            viewModel.createLocalPlaylist(title, listOfNotNull(target))
                            showQueueNotice(
                                context.getString(
                                    if (target != null) R.string.song_added_to_playlist else R.string.new_playlist,
                                ),
                            )
                            dismissSongOverlay()
                        },
                    )
                }
            }

            val dismissCollectionOverlay = { collectionPlaylistTarget = null }
            AnimatedPlaylistOverlaySheet(
                item = collectionPlaylistTarget,
                backdrop = overlayBackdrop,
                backdropRecorded = overlayBackdrop !== effectiveAppBackdrop || glassSamplesBackdrop,
                hazeState = overlayHaze,
                thumbnailUrl = { it.thumbnailUrl },
                onDismiss = dismissCollectionOverlay,
            ) { col ->
                PlaylistPickerSheet(
                    playlists = pickerPlaylists,
                    loading = playlistsLoading,
                    song = null,
                    collectionTitle = col.title,
                    collectionSubtitle = col.subtitle,
                    collectionArtworkUrl = col.thumbnailUrl,
                    collectionSongs = col.songs,
                    excludePlaylistId = col.sourceBrowseId,
                    startCreating = false,
                    pinnedPlaylists = pinnedPlaylists,
                    onDismiss = dismissCollectionOverlay,
                    onAdd = { picked ->
                        dismissCollectionOverlay()
                        if (picked.isNotEmpty() && col.songs.isNotEmpty()) {
                            viewModel.addSongsToPlaylists(
                                playlists = picked,
                                songs = col.songs,
                                onProgress = { p -> bulkAddProgress = p },
                                onResult = { added, alreadyThere, failed, skippedLocal ->
                                    val names = picked.joinToString(", ") { it.title }
                                    showQueueNotice(
                                        when {
                                            added > 0 && skippedLocal > 0 -> context.getString(
                                                R.string.songs_added_to_playlist_skipped_local,
                                                added,
                                                names,
                                                skippedLocal,
                                            )
                                            added > 0 -> context.getString(
                                                R.string.songs_added_to_playlist,
                                                added,
                                                names,
                                            )
                                            alreadyThere > 0 && failed == 0 -> context.getString(R.string.song_already_in_playlist)
                                            else -> context.getString(R.string.failed)
                                        },
                                    )
                                },
                            )
                        }
                    },
                    onCommit = { toAdd, _ ->
                        dismissCollectionOverlay()
                        if (toAdd.isNotEmpty() && col.songs.isNotEmpty()) {
                            viewModel.addSongsToPlaylists(
                                playlists = toAdd,
                                songs = col.songs,
                                onProgress = { p -> bulkAddProgress = p },
                                onResult = { added, alreadyThere, failed, skippedLocal ->
                                    val names = toAdd.joinToString(", ") { it.title }
                                    showQueueNotice(
                                        when {
                                            added > 0 && skippedLocal > 0 -> context.getString(
                                                R.string.songs_added_to_playlist_skipped_local,
                                                added,
                                                names,
                                                skippedLocal,
                                            )
                                            added > 0 -> context.getString(
                                                R.string.songs_added_to_playlist,
                                                added,
                                                names,
                                            )
                                            alreadyThere > 0 && failed == 0 -> context.getString(R.string.song_already_in_playlist)
                                            else -> context.getString(R.string.failed)
                                        },
                                    )
                                },
                            )
                        }
                    },
                    onCreate = { title, privacy ->
                        dismissCollectionOverlay()
                        val videoIds = col.songs.filter { it.videoId.isNotBlank() && !it.isLocalOnly }.map { it.videoId }
                        viewModel.createPlaylistWithVideoIds(
                            title = title,
                            privacy = privacy,
                            videoIds = videoIds,
                            songs = col.songs,
                            onProgress = { p -> bulkAddProgress = p },
                            onResult = { _, createdTitle, _ ->
                                showQueueNotice(
                                    context.getString(
                                        R.string.songs_added_to_playlist,
                                        col.songs.size,
                                        createdTitle,
                                    ),
                                )
                            },
                        )
                    },
                    isSignedIn = signedIn,
                    onCreateLocal = { title ->
                        dismissCollectionOverlay()
                        viewModel.createLocalPlaylist(title, col.songs)
                        showQueueNotice(
                            context.getString(
                                R.string.songs_added_to_playlist,
                                col.songs.size,
                                title.trim().ifBlank { context.getString(R.string.new_playlist) },
                            ),
                        )
                    },
                )
            }
            if (queueSaveOpen) {
                val activeQueueSave by viewModel.queuePlaylistSave.collectAsStateWithLifecycle()
                activeQueueSave?.let { state ->
                    QueuePlaylistSaveDialog(
                        state = state,
                        backdrop = overlayBackdrop.takeIf { overlayBackdrop !== effectiveAppBackdrop || glassSamplesBackdrop },
                        hazeState = overlayHaze,
                        onDismiss = { queueSaveOpen = false },
                        onSignIn = {
                            queueSaveOpen = false
                            dismissPlayer()
                            webSession = WebSessionMode.SIGN_IN
                        },
                        onCreate = viewModel::createQueuePlaylist,
                        onVerify = viewModel::retryQueuePlaylistVerification,
                        onFinish = {
                            queueSaveOpen = false
                            viewModel.finishQueuePlaylistSave()
                        },
                        onOpen = { browseId, title ->
                            queueSaveOpen = false
                            viewModel.finishQueuePlaylistSave()
                            dismissPlayer()
                            viewModel.openDetail(browseId, title, type = BrowseType.PLAYLIST)
                        },
                    )
                }
            }
        }

        // ---- Now Playing ----
        if (showNowPlaying && playerSong != null) {
            IsolatedScope {
                val activeQueueSave by viewModel.queuePlaylistSave.collectAsStateWithLifecycle()
                PlayerPanelHost(
                    song = playerSong,
                    motion = playerSheetMotion,
                    dock = playerDock,
                    reducePlayerMotion = reducePlayerMotion,
                    reduceDynamicBlur = reduceDynamicBlur,
                    glassPill = useIntegratedDock,
                    hazeState = hazeState,
                    isPlaying = player.isPlaying,
                    isLoading = playPauseBusy,
                    controlsLocked = controlsLocked,
                    onBlockedControl = showHostOnlyNotice,
                    onPlayPause = { togglePlayPause() },
                    onNext = { controller?.seekToNextMediaItem() },
                    onPrevious = { controller?.seekToPrevious() },
                    menuSong = songActions?.takeIf { songMenuOrigin == null && menuFromPlayer },
                    menuAnchor = songMenuAnchor,
                    onDismissMenu = { songActions = null },
                    songMenuBody = songMenuBody,
                    extraOverlaysActive = playlistTarget != null || creatingPlaylist || shareSongTarget != null || (queueSaveOpen && activeQueueSave != null),
                    renderExtraOverlays = renderPlaylistOverlays,
                    nowPlaying = nowPlaying,
                    onDismiss = { showNowPlaying = false },
                )
            }
        }

        // ---- Replay stories ----
        // Mounted out here rather than inside the pane above, because a story
        // covers the window: on a tablet the page is only the left half of the
        // row, and a story laid out inside it would run alongside the player
        // instead of over it.
        replayStory?.let { start ->
            replay.summary?.takeUnless { it.isEmpty }?.let { summary ->
                ReplayStories(
                    summary = summary,
                    start = start,
                    onClose = { replayStory = null },
                    onShare = { card ->
                        replaySharePage = card
                        showReplayShare = true
                    },
                    paused = showReplayShare,
                )
            }
        }

        YourSpaceCustomizeSheet(
            visible = showYourSpaceCustomize,
            onDismiss = { showYourSpaceCustomize = false },
            hazeState = hazeState,
        )

        HomeShelvesCustomizeSheet(
            visible = showHomeCustomizeSheet,
            homeShelfTitles = homeShelfTitles,
            onDismiss = { showHomeCustomizeSheet = false },
        )

        PodcastShelvesCustomizeSheet(
            visible = showPodcastCustomizeSheet,
            podcastShelfTitles = podcastShelfTitles,
            onDismiss = { showPodcastCustomizeSheet = false },
        )

        PlayerCustomizeSheet(
            visible = showPlayerCardsCustomizeDialog,
            onDismiss = { showPlayerCardsCustomizeDialog = false },
        )

        // ---- Share the Replay ----
        if (showReplayShare) {
            replay.summary?.takeUnless { it.isEmpty }?.let { summary ->
                ModalBottomSheet(
                    onDismissRequest = { showReplayShare = false },
                    // Straight to full height. The sheet is a picture and two
                    // buttons, and half-open it showed the picture with both
                    // buttons below the fold — a sheet whose only two controls
                    // need a drag to reach.
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    containerColor = MaterialTheme.colorScheme.background,
                ) {
                    ReplayShareSheet(
                        summary = summary,
                        holder = account?.name.orEmpty(),
                        memberSince = replay.memberSince,
                        page = replaySharePage,
                        onDismiss = { showReplayShare = false },
                    )
                }
            }
        }

        // ---- Replay year story ----
        com.music.bitchord.ui.replay.year.ReplayYearHost(
            year = replayYear,
            open = yearStoryOpen,
            onClose = { yearStoryOpen = false },
        )

        LaunchedEffect(pageCoveredByPlayer) {
            if (!pageCoveredByPlayer && menuFromPlayer) songActions = null
        }
        IosMenuPopover(
            item = songActions?.takeIf { songMenuOrigin == null && !(menuFromPlayer && pageCoveredByPlayer) },
            anchor = songMenuAnchor,
            onDismiss = { songActions = null },
            backdrop = effectiveAppBackdrop.takeIf { glassSamplesBackdrop },
            hazeState = hazeState,
        ) { song ->
            songMenuBody(song)
        }
        // Drawn over everything, tab bar and mini player included, and kept
        // composed through its own exit — so it is not gated on songActions.
        HeldContextMenu(
            item = songActions,
            held = songMenuOrigin,
            hazeState = hazeState,
            onDismiss = { songActions = null },
            // Tapping the lifted track opens its album, as Apple Music's does.
            onPreviewClick = { song ->
                song.albumId?.let { id ->
                    songActions = null
                    viewModel.openDetail(id, song.albumName ?: song.title, song.artist, song.thumbnailUrl, BrowseType.ALBUM)
                }
            },
        ) { song ->
            songMenuBody(song)
        }
        // A closed menu forgets where it was held and what it hung off, so whatever opens it next
        // starts from nothing.
        LaunchedEffect(songActions == null) {
            if (songActions == null) {
                playlistSongMenu = null
                songMenuOrigin = null
                songMenuAnchor = null
            }
        }

        confirmPlaylistRemoval?.let { target ->
            ConfirmationAlert(
                hazeState = hazeState,
                title = stringResource(R.string.remove_from_playlist),
                description = stringResource(R.string.confirm_remove_playlist_song, target.song.title),
                confirmLabel = stringResource(R.string.action_remove_from_playlist),
                onDismiss = { confirmPlaylistRemoval = null },
                onConfirm = {
                    confirmPlaylistRemoval = null
                    if (target.accountId == activeAccountId && target.profileId == activeProfileId) {
                        viewModel.removeFromPlaylist(target.browseId, target.song) { removed ->
                            val message = if (removed) R.string.song_removed_from_playlist else R.string.playlist_song_remove_failed
                            val text = context.getString(message)
                            DialToasts.show(text, if (removed) ToastGlyph.REMOVED else ToastGlyph.ERROR)
                            showQueueNotice(text)
                        }
                    }
                },
            )
        }

        confirmBulkPlaylistRemoval?.let { (browseId, songs) ->
            ConfirmationAlert(
                hazeState = hazeState,
                title = stringResource(R.string.remove_from_playlist),
                description = stringResource(R.string.confirm_remove_playlist_songs, songs.size),
                confirmLabel = stringResource(R.string.action_remove_from_playlist),
                onDismiss = { confirmBulkPlaylistRemoval = null },
                onConfirm = {
                    confirmBulkPlaylistRemoval = null
                    viewModel.removeSongsFromPlaylist(browseId, songs) { removedCount, _ ->
                        val message = if (removedCount > 0) {
                            context.getString(R.string.songs_removed_from_playlist, removedCount)
                        } else {
                            context.getString(R.string.playlist_song_remove_failed)
                        }
                        showQueueNotice(message)
                    }
                    detailSelectionMode = false
                    selectedDetailSongs = emptyMap()
                },
            )
        }

        // ---- Download manager ----
        // The batch view of what the top-bar indicator is counting. Dismissing
        // it is what marks the batch seen, and marking it on the way *out*
        // rather than on the way in is deliberate: it is the outcome the user is
        // signing off on, and while the sheet is up there may not be one yet.
        if (transientUi.showDownloadManager) {
            val closeDownloadManager = {
                transientUi.showDownloadManager = false
                DownloadSession.markSeen()
            }
            BackHandler(onBack = closeDownloadManager)
            ModalBottomSheet(
                onDismissRequest = closeDownloadManager,
                containerColor = MaterialTheme.colorScheme.background,
            ) {
                DownloadManagerSheet(onDismiss = closeDownloadManager)
            }
        }

        // ---- Add to playlist / new playlist ----
        // One sheet for both, because they are one decision: the list of
        // playlists with a way to make another. `creatingPlaylist` opens it
        // straight onto the form, which is what the Library tile means.
        if (!pageCoveredByPlayer) {
            renderPlaylistOverlays(effectiveAppBackdrop, hazeState)
        }
        com.music.bitchord.ui.screens.DriveBackupAlertsHost(
            alerts = driveAlerts,
            hazeState = hazeState,
            onRestoreStarted = {
                if (currentSettingsSection == SettingsSection.DRIVE_DEVICES) {
                    currentSettingsSection = SettingsSection.DRIVE_BACKUP
                }
            },
        )
        }
    }

    CompositionLocalProvider(
        LocalAppBackdrop provides effectiveAppBackdrop,
        LocalAppHazeState provides hazeState,
        LocalCarConnected provides isCarMode,
    ) {
        if (showSpotifyImportDialog) {
            BackHandler { showSpotifyImportDialog = false }
            SpotifyImportAlert(
                hazeState = hazeState,
                signedIn = signedIn,
                onImported = { title, privacy, songs ->
                    viewModel.createPlaylistWithVideoIds(
                        title,
                        privacy,
                        songs.map { it.videoId },
                        songs,
                    ) { browseId, pTitle, savedLocally ->
                        showQueueNotice(
                            context.getString(
                                if (savedLocally && signedIn) R.string.spotify_import_local_fallback
                                else R.string.spotify_import_done,
                                pTitle,
                            ),
                        )
                        browseId?.let { id ->
                            viewModel.openDetail(id, pTitle, "${songs.size} songs", songs.firstOrNull()?.thumbnailUrl)
                        }
                    }
                },
                onDismiss = { showSpotifyImportDialog = false },
            )
        }

        csvImportDraft?.let { draft ->
            BackHandler { csvImportDraft = null }
            CsvImportAlert(
                draft = draft,
                hazeState = hazeState,
                signedIn = signedIn,
                onImportLocal = { title, songs ->
                    val local = com.music.bitchord.data.spotify.LocalPlaylistStore.savePlaylist(title, songs)
                    AppSettings.addChordplayPlaylistId(local.browseId)
                    showQueueNotice(context.getString(R.string.spotify_import_done, local.title))
                    viewModel.openDetail(
                        browseId = local.browseId,
                        title = local.title,
                        subtitle = context.getString(R.string.local_playlist_subtitle, songs.size),
                        thumbnailUrl = songs.firstOrNull { !it.thumbnailUrl.isNullOrBlank() }?.thumbnailUrl,
                    )
                },
                onImportYtm = { title, privacy, songs ->
                    val videoIds = songs.map { it.videoId }.filter { it.isNotBlank() && !it.startsWith("local:") }
                    viewModel.createPlaylistWithVideoIds(
                        title = title,
                        privacy = privacy,
                        videoIds = videoIds,
                        songs = songs,
                        onProgress = { p -> bulkAddProgress = p },
                    ) { browseId, pTitle, savedLocally ->
                        showQueueNotice(
                            context.getString(
                                if (savedLocally && signedIn) R.string.spotify_import_local_fallback
                                else R.string.spotify_import_done,
                                pTitle,
                            ),
                        )
                        browseId?.let { id ->
                            viewModel.openDetail(
                                browseId = id,
                                title = pTitle,
                                subtitle = "${songs.size} songs",
                                thumbnailUrl = songs.firstOrNull { !it.thumbnailUrl.isNullOrBlank() }?.thumbnailUrl,
                            )
                        }
                    }
                },
                onDismiss = { csvImportDraft = null },
            )
        }

        // ---- Album / playlist actions ----
        // Opened by holding a card on any tab, or from the release page's own
        // overflow. What a track's long-press menu is to one song, this is to
        // the whole release — the queue rows above all.
        // One body for the sheet and the popup alike — see songMenuBody.
        val browseMenuBody: @Composable (BrowseTarget, SongActionsPresentation) -> Unit = { target, presentation ->
            // Every row here closes the menu first: the tracks may still have to
            // be fetched, and leaving the sheet up over a request nothing on it
            // reports on reads as a tap that didn't land.
            val act: ((List<Song>) -> Unit) -> () -> Unit = { action ->
                {
                    browseActions = null
                    withBrowseSongs(target, action)
                }
            }
            // Whose playlist this is, asked here rather than carried in by
            // whatever opened the sheet.
            //
            // Only the playlist's own page states it (see
            // InnertubeParser.parsePlaylistOwned), so a card has to send for the
            // answer and the sheet is already up by the time it lands — hence
            // read as state rather than settled once when the target was built.
            // Rename and Delete are absent until the answer says they apply, so
            // the sheet's worst moment is a beat without them on the user's own
            // playlist, rather than offering to delete a stranger's.
            LaunchedEffect(target.browseId) {
                viewModel.resolvePlaylistOwnership(target.browseId)
            }
            // Spelt out here rather than left to MainViewModel.editablePlaylist,
            // which is the same rule over the same two lists: that reads them as
            // plain values, which is right for a click handler and invisible to
            // Compose. Both are read from collected state so this sheet actually
            // recomposes when the answer arrives.
            val ownedPlaylists by viewModel.playlistOwned.collectAsStateWithLifecycle()
            val playlist = target.browseId
                ?.takeIf { signedIn && ownedPlaylists[it] == true }
                ?.let { id -> playlists.firstOrNull { it.browseId == id } }
            val localPlaylist = target.browseId?.let { com.music.bitchord.data.spotify.LocalPlaylistStore.getPlaylist(it) }
            val remote = target.browseId?.startsWith("local:") == false
            val pinnedPlaylists by AppSettings.pinnedPlaylists.collectAsStateWithLifecycle()
            val pinnableId = target.browseId?.takeIf { target.type == BrowseType.PLAYLIST }
            BrowseActionsSheet(
                // The live answer, not the one the target was built with.
                target = target.copy(playlist = playlist),
                presentation = presentation,
                onDismiss = if (target.type == BrowseType.PLAYLIST && presentation == SongActionsPresentation.Sheet) {
                    { browseActions = null }
                } else null,
                onRenameInSheet = {
                    browseRenameInSheet = true
                    browseMenuOrigin = null
                },
                startRenaming = browseRenameInSheet,
                onPlayNext = act(playSongsNext),
                onAddToQueue = act(addSongsToQueue),
                onAddToOtherPlaylist = if (target.type != BrowseType.ARTIST) {
                    act { songs ->
                        if (songs.isNotEmpty()) {
                            collectionPlaylistTarget = CollectionPlaylistTarget(
                                title = target.title,
                                subtitle = target.subtitle,
                                thumbnailUrl = target.thumbnailUrl,
                                sourceBrowseId = target.browseId,
                                songs = songs,
                            )
                        } else {
                            Toast.makeText(context, context.getString(R.string.no_tracks_here), Toast.LENGTH_SHORT).show()
                        }
                    }
                } else null,
                onPlay = act { songs -> play(songs, 0) }.takeIf { target.fromCard },
                onShuffle = act { songs ->
                    // As on a release page: shuffle goes on before the queue
                    // is built, so it is built shuffled rather than played
                    // out of order.
                    QueueShuffle.enableForNextQueue()
                    play(songs, songs.indices.random())
                }.takeIf { target.fromCard },
                onOpen = target.browseId
                    ?.takeIf { target.fromCard }
                    ?.let { id ->
                        {
                            browseActions = null
                            viewModel.openDetail(
                                browseId = id,
                                title = target.title,
                                subtitle = target.subtitle,
                                thumbnailUrl = target.thumbnailUrl,
                                type = target.type,
                            )
                        }
                    },
                // The one place a whole release is asked for, from a card and
                // from the release's own page alike — its header spends that
                // spot on the search now. Nothing on this device needs
                // fetching to be on it, so a local page is the exception.
                // What the target carries that the tracks don't is the
                // release's own name and cover, which is exactly what the
                // record wants.
                onSelectSongs = if (!target.fromCard &&
                    (target.type == BrowseType.PLAYLIST || target.type == BrowseType.ALBUM) &&
                    target.songs.isNotEmpty()
                ) {
                    {
                        browseActions = null
                        selectedDetailSongs = emptyMap()
                        detailSelectionMode = true
                    }
                } else null,
                onDownloadAll = act { songs ->
                    startDownload(
                        songs,
                        target.browseId
                            ?.takeIf { target.type != BrowseType.ARTIST }
                            ?.let { id ->
                                DownloadTarget(
                                    id = id,
                                    title = target.title,
                                    subtitle = target.subtitle,
                                    thumbnailUrl = target.thumbnailUrl,
                                    playlist = target.type == BrowseType.PLAYLIST,
                                )
                            },
                    )
                }.takeIf { remote },
                // The same link a share off YouTube Music's own overflow
                // gives — built from the browse id rather than fetched,
                // since nothing about it depends on the tracks or the
                // account. Left off an artist card (Share there is a
                // channel link, not a release, and nobody asked for it)
                // and off anything with no real browse id behind it.
                onShare = target.browseId
                    ?.takeIf { remote && (target.type == BrowseType.ALBUM || target.type == BrowseType.PLAYLIST) }
                    ?.let { id ->
                        {
                            val url = if (target.type == BrowseType.PLAYLIST) {
                                "https://music.youtube.com/playlist?list=${id.removePrefix("VL")}"
                            } else {
                                "https://music.youtube.com/browse/$id"
                            }
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, url)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, target.title))
                            browseActions = null
                        }
                    },
                isPinned = pinnableId != null && pinnableId in pinnedPlaylists,
                onTogglePin = pinnableId?.let { id ->
                    {
                        val nowPinned = AppSettings.togglePinnedPlaylist(id)
                        if (!nowPinned && id !in pinnedPlaylists) {
                            Toast.makeText(
                                context,
                                context.getString(
                                    R.string.pinned_playlist_limit,
                                    AppSettings.MAX_PINNED_PLAYLISTS,
                                ),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                        browseActions = null
                    }
                },
                onRename = playlist?.let { p ->
                    { name: String ->
                        browseActions = null
                        viewModel.renamePlaylist(p, name)
                    }
                } ?: localPlaylist?.let { lp ->
                    { name: String ->
                        browseActions = null
                        viewModel.renameLocalPlaylist(lp.browseId, name)
                    }
                },
                onReorder = (playlist ?: localPlaylist?.let { lp ->
                    UserPlaylist(
                        playlistId = lp.browseId,
                        title = lp.title,
                        subtitle = context.getString(R.string.local_playlist_subtitle, lp.songs.size),
                        thumbnailUrl = lp.songs.firstOrNull { !it.thumbnailUrl.isNullOrBlank() }?.thumbnailUrl,
                    )
                })?.let { p ->
                    {
                        browseActions = null
                        reorderTarget = p
                        reorderEntries = UiState.Loading
                        reorderSaving = false
                        viewModel.loadPlaylistEntries(p) { result ->
                            if (reorderTarget != p) return@loadPlaylistEntries
                            reorderEntries = result.fold(
                                onSuccess = { UiState.Success(it) },
                                onFailure = { UiState.Error(context.getString(R.string.failed)) },
                            )
                        }
                    }
                },
                onDelete = (playlist?.let { p ->
                    {
                        browseActions = null
                        viewModel.deletePlaylist(p)
                    }
                } ?: localPlaylist?.let { lp ->
                    {
                        browseActions = null
                        com.music.bitchord.data.spotify.LocalPlaylistStore.deletePlaylist(lp.id)
                        val currentOpen = detail?.browseId
                        if (currentOpen == lp.browseId || currentOpen == lp.id) {
                            viewModel.closeDetail()
                        }
                    }
                }),
                onDeleteDownload = target.downloadId?.let { id ->
                    {
                        browseActions = null
                        scope.launch {
                            val success = Downloads.deleteCollection(context, id)
                            if (success) {
                                DialToasts.show(context.getString(R.string.toast_download_removed), ToastGlyph.REMOVED)
                                val currentOpen = detail?.browseId
                                if (currentOpen != null) {
                                    val currentRecordId = Downloads.recordIdOf(currentOpen) ?: currentOpen
                                    if (currentRecordId == id || currentRecordId.removePrefix("VL") == id.removePrefix("VL")) {
                                        viewModel.closeDetail()
                                    }
                                }
                            }
                        }
                    }
                },
            )
        }
        val dismissAddSongs = { addSongsPlaylistId = null }
        val addSongsTarget = detail?.takeIf {
            it.browseId == addSongsPlaylistId && viewModel.canRemovePlaylistTrack(it.browseId)
        }
        LaunchedEffect(activeAccountId, activeProfileId, detail?.browseId) {
            if (addSongsPlaylistId != null && addSongsTarget == null) dismissAddSongs()
        }
        AnimatedPlaylistOverlaySheet(
            item = addSongsTarget,
            darkPlaylistSurface = true,
            backdrop = effectiveAppBackdrop,
            backdropRecorded = glassSamplesBackdrop,
            hazeState = hazeState,
            thumbnailUrl = { it.thumbnailUrl },
            onDismiss = dismissAddSongs,
        ) { page ->
            key(page.browseId, activeAccountId, activeProfileId) {
                AddSongToPlaylistSheet(
                    playlistTitle = page.title,
                    thumbnailUrl = page.thumbnailUrl,
                    initialSongs = (page.songs as? UiState.Success)?.data.orEmpty(),
                    suggestedSongs = page.suggestedSongs,
                    onAddSong = { song, completed ->
                        if (viewModel.canRemovePlaylistTrack(page.browseId)) {
                            viewModel.addSongToPlaylist(page.browseId, song, completed)
                        } else {
                            completed(false)
                        }
                    },
                    onDismiss = dismissAddSongs,
                )
            }
        }
        val playlistActions = browseActions?.takeIf {
            browseMenuOrigin == null && it.type == BrowseType.PLAYLIST
        }
        AnimatedPlaylistOverlaySheet(
            item = playlistActions,
            darkPlaylistSurface = true,
            backdrop = effectiveAppBackdrop,
            backdropRecorded = glassSamplesBackdrop,
            hazeState = hazeState,
            thumbnailUrl = { it.thumbnailUrl },
            onDismiss = { browseActions = null },
        ) { target ->
            key(target.browseId) {
                Column(
                    Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    browseMenuBody(target, SongActionsPresentation.Sheet)
                }
            }
        }
        browseActions?.takeIf { browseMenuOrigin == null && it.type != BrowseType.PLAYLIST }?.let { target ->
            ModalBottomSheet(
                onDismissRequest = { browseActions = null },
                containerColor = MaterialTheme.colorScheme.background,
            ) {
                Box(Modifier.elasticMenuTouch(enabled = !reducePlayerMotion)) {
                    browseMenuBody(target, SongActionsPresentation.Sheet)
                }
            }
        }
        HeldContextMenu(
            item = browseActions,
            held = browseMenuOrigin,
            hazeState = hazeState,
            onDismiss = { browseActions = null },
            // Tapping the lifted card opens it, as a tap on it in the list
            // would have. Not for a Local Music grouping, which has no page.
            onPreviewClick = { target ->
                target.browseId?.let { id ->
                    browseActions = null
                    viewModel.openDetail(
                        browseId = id,
                        title = target.title,
                        subtitle = target.subtitle,
                        thumbnailUrl = target.thumbnailUrl,
                        type = target.type,
                    )
                }
            },
        ) { target ->
            browseMenuBody(target, SongActionsPresentation.Menu)
        }
        LaunchedEffect(browseActions == null) {
            if (browseActions == null) {
                browseMenuOrigin = null
                browseRenameInSheet = false
            }
        }

        // ---- Reorder playlist ----
        // Full height, and the list never hands its leftover scroll to the
        // sheet: every vertical drag inside it is meant for a row or the list,
        // and one that pulled the sheet down instead would throw the new order
        // away. (Material3 1.3 has no sheetGesturesEnabled; the row drags
        // consume their own events, so the list's overscroll is the only path.)
        reorderTarget?.let { target ->
            val close = { reorderTarget = null }
            val keepSheetStill = remember {
                object : NestedScrollConnection {
                    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) = available
                    override suspend fun onPostFling(consumed: Velocity, available: Velocity) = available
                }
            }
            ModalBottomSheet(
                onDismissRequest = close,
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = MaterialTheme.colorScheme.background,
            ) {
                ReorderPlaylistSheet(
                    modifier = Modifier.nestedScroll(keepSheetStill),
                    playlist = target,
                    entries = reorderEntries,
                    saving = reorderSaving,
                    onClose = close,
                    onSave = { reordered ->
                        val original = (reorderEntries as? UiState.Success)?.data.orEmpty()
                        reorderSaving = true
                        viewModel.reorderPlaylist(target, original, reordered) { saved ->
                            reorderSaving = false
                            showQueueNotice(
                                context.getString(if (saved) R.string.playlist_reordered else R.string.reorder_failed),
                            )
                            if (saved && reorderTarget == target) reorderTarget = null
                        }
                    },
                )
            }
        }

        if (transientUi.showMelodySave) {
            MelodySaveDialog(
                initial = transientUi.melodySaveName,
                onDismiss = { transientUi.showMelodySave = false },
                onConfirm = { name ->
                    transientUi.showMelodySave = false
                    viewModel.saveMelody(name)
                },
            )
        }

        if (pendingOfflineLyricsPrompt != null || pendingPlaylistOfflineLyricsId != null) {
            val proceedPendingDownload: () -> Unit = {
                val batch = pendingOfflineLyricsPrompt
                val playlistId = pendingPlaylistOfflineLyricsId
                pendingOfflineLyricsPrompt = null
                pendingPlaylistOfflineLyricsId = null
                if (batch != null) {
                    executeDownloadNow(batch.first, batch.second)
                } else if (playlistId != null) {
                    requestPlaylistDownloadUpdate(playlistId)
                }
            }
            GlassAlert(
                title = stringResource(R.string.offline_lyrics_prompt_title),
                onDismiss = {
                    pendingOfflineLyricsPrompt = null
                    pendingPlaylistOfflineLyricsId = null
                },
                footerActions = {
                    AlertAction(
                        label = stringResource(R.string.okay),
                        emphasised = true,
                        onClick = {
                            AppSettings.setDownloadLyricsOffline(true)
                            proceedPendingDownload()
                        },
                    )
                    AlertRule()
                    AlertAction(
                        label = stringResource(R.string.not_now),
                        emphasised = false,
                        onClick = {
                            proceedPendingDownload()
                        },
                    )
                    AlertRule()
                    AlertAction(
                        label = stringResource(R.string.never),
                        emphasised = false,
                        onClick = {
                            AppSettings.setNeverAskDownloadLyricsOffline(true)
                            proceedPendingDownload()
                        },
                    )
                },
            ) {
                Text(
                    text = stringResource(R.string.offline_lyrics_prompt_message),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp, lineHeight = 19.sp),
                    color = LocalContentColor.current.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    CompositionLocalProvider(
        LocalAppBackdrop provides effectiveAppBackdrop,
        LocalAppHazeState provides hazeState,
        LocalCarConnected provides isCarMode,
    ) {
        MainDialogsHost(
            hazeState = hazeState,
            scope = scope,
            context = context,
            viewModel = viewModel,
            webSession = webSession,
            onWebSessionChange = { webSession = it },
            onSelectTab = { selectedTab = it },
            googleAccounts = googleAccounts,
            activeAccountId = activeAccountId,
            activeProfileId = activeProfileId,
            bulkAddProgress = bulkAddProgress,
            onDismissBulkAdd = { bulkAddProgress = null },
            showDiwaliDialog = showDiwaliDialog,
            onDismissDiwaliDialog = { showDiwaliDialog = false },
            showUpdateDialog = showUpdateDialog,
            onDismissUpdateDialog = { showUpdateDialog = false },
            updateNotice = updateNotice,
            showLyricsSources = transientUi.showLyricsSources,
            onDismissLyricsSources = { transientUi.showLyricsSources = false },
            songSortMenuOpen = songSortMenuOpen,
            onDismissSongSortMenu = { songSortMenuOpen = false },
            songSort = songSort,
            detailBrowseId = detail?.browseId,
            showAccountSelector = transientUi.showAccountSelector,
            onDismissAccountSelector = { transientUi.showAccountSelector = false },
            onOpenSettings = { showSettings = true },
            showAppLanguage = transientUi.showAppLanguage,
            onDismissAppLanguage = { transientUi.showAppLanguage = false },
            showTranslationLanguage = transientUi.showTranslationLanguage,
            onDismissTranslationLanguage = { transientUi.showTranslationLanguage = false },
            showListenBrainzLogin = transientUi.showListenBrainzLogin,
            onDismissListenBrainzLogin = { transientUi.showListenBrainzLogin = false },
            listenBrainzToken = listenBrainzToken,
            showLastfmLogin = transientUi.showLastfmLogin,
            onDismissLastfmLogin = { transientUi.showLastfmLogin = false },
            showWebDavEditor = transientUi.showWebDavEditor,
            onDismissWebDavEditor = { transientUi.showWebDavEditor = false },
            showSmbEditor = transientUi.showSmbEditor,
            onDismissSmbEditor = { transientUi.showSmbEditor = false },
            showDiscordLogin = showDiscordLogin,
            onDismissDiscordLogin = { showDiscordLogin = false },
            showSpotifyLogin = showSpotifyLogin,
            onDismissSpotifyLogin = { showSpotifyLogin = false },
        showSpotifyCanvasAuth = transientUi.showSpotifyCanvasAuth,
        onDismissSpotifyCanvasAuth = { transientUi.showSpotifyCanvasAuth = false },
        discordDialog = discordDialog,
        onDismissDiscordDialog = { discordDialog = null },
        editingPartyServer = transientUi.editingPartyServer,
        onDismissPartyServer = { transientUi.editingPartyServer = false },
        editingSignatureApi = transientUi.editingSignatureApi,
        onDismissSignatureApi = { transientUi.editingSignatureApi = false },
        editingSource = transientUi.editingSource,
        onDismissEditingSource = { transientUi.editingSource = null },
        confirmJioSaavn = transientUi.confirmJioSaavn,
        onDismissConfirmJioSaavn = { transientUi.confirmJioSaavn = false },
        shareSongTarget = shareSongTarget,
        onDismissShareSong = { shareSongTarget = null },
    )
    }

    audioImportState?.let { importState ->
        BackHandler { AudioImportLink.dismiss() }
        AudioImportSheet(
            state = importState,
            hazeState = hazeState,
            accentColor = MaterialTheme.colorScheme.primary,
            onOpenInPlayer = { importedSong, _ ->
                AudioImportLink.dismiss()
                AppSettings.setLastPlayerScreen(LastPlayerScreen.PLAY_ALONG)
                openPlayAlongNonce++
                scope.launch {
                    controller?.playSongs(listOf(importedSong), 0)
                }
                showNowPlaying = true
            },
            onPickLocalFile = {
                audioImportPicker.launch(arrayOf("audio/*"))
            },
            onRetry = {
                AudioImportLink.retry(context)
            },
            onDismiss = {
                AudioImportLink.dismiss()
            },
        )
    }

    com.music.bitchord.ui.components.AudioEffectsHost(hazeState = hazeState)
    com.music.bitchord.ui.components.SongFixHost(
        controller = controller,
        currentSong = player.song,
        hazeState = hazeState,
        onNotice = { glyph, message -> DialToasts.show(message, glyph) },
    )
    Box(modifier = Modifier.fillMaxSize()) {
        DialToastHost(
            atTop = true,
            hazeState = hazeState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 8.dp, start = 16.dp, end = 16.dp),
        )
    }
}

private fun tween(durationMillis: Int) =
    androidx.compose.animation.core.tween<Float>(durationMillis)

/**
 * Whether this page id is one of the two device folders — `local:downloads` and
 * `local:all`, the tabbed Songs / Artists / Albums view.
 *
 * Asked rather than `startsWith("local:")` because that prefix now covers two
 * unlike pages: a folder, and one downloaded playlist, which is a plain track
 * listing under its own cover and wants the same chrome every other release page
 * gets. See [Downloads.PLAYLIST_PREFIX] for why they share a namespace at all.
 */
private fun String?.isDeviceFolder(): Boolean =
    this != null && startsWith("local:") &&
        !startsWith(Downloads.PLAYLIST_PREFIX) &&
        !startsWith(Downloads.ALBUM_PREFIX)

/**
 * Whether [videoId] is the track playing, and is known to be playing YouTube's
 * own copy — which decides whether the player menu leads with "Revert to
 * original" or with "Upgrade quality".
 *
 * See [QualityUpgrade.isKnownToBePlayingYouTubesOwn] for why "known" is doing
 * real work here: an unresolved track playing off the disk cache answers false,
 * and keeps the revert on offer.
 */
private fun playingYouTubesOwn(videoId: String, controller: MediaController?): Boolean {
    val item = controller?.currentMediaItem?.takeIf { it.mediaId == videoId } ?: return false
    return QualityUpgrade.isKnownToBePlayingYouTubesOwn(
        videoId,
        item.localConfiguration?.uri?.let(QualityUpgrade::cacheTag),
    )
}

/** `M:SS`/`H:MM:SS`, the same shape [String?.durationMillis] parses back. */
private fun formatDurationText(ms: Long): String {
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(Locale.ROOT, minutes, seconds)
}

/**
 * How far short of the end a seek is allowed to land.
 *
 * Seeking to the final millisecond is indistinguishable from the track running
 * out, so it starts the next song — which is not what anyone dragging to the end
 * of the bar, or tapping the last line of a lyric, is asking for. A second back
 * from the end plays the outro instead.
 */
private const val SEEK_END_GUARD_MS = 1_000L

/**
 * How far a detail page scrolls before its title moves up into the bar.
 *
 * Roughly the height of the sleeve and the credit stacked above the Play pair,
 * so the two titles hand over as the header one leaves rather than sitting on
 * screen together. The bar cross-fades over 220ms, which absorbs the difference
 * between that estimate and a particular page's real header.
 */
private val DETAIL_TITLE_DROP = 320.dp

/**
 * How fast, a second, a mini-player pull has to be moving when the finger
 * lifts to decide open or closed on its own, wherever it got to — see
 * [MiniPlayerPull]. A flick is a whole gesture; only a slow pull is judged by
 * the distance it covered.
 */
private val PLAYER_PULL_FLING_VELOCITY = 400.dp

/** Distance threshold cap for slow pull-down dismissal on the full-screen player. */
private val PLAYER_PULL_DISMISS_DISTANCE = 100.dp

private const val TAB_HOME = 0
private const val TAB_RADIO = 1
private const val TAB_LIBRARY = 2
private const val TAB_SEARCH = 3
private const val TAB_PODCASTS = 4

/**
 * What a tab's key is prefixed with in the content switcher above.
 *
 * The index is read back off it there rather than off `selectedTab`, so the
 * prefix has to be the one thing both the writing and the reading agree on.
 */
private const val TAB_KEY = "tab:"

private data class SongPlaylistSheetRequest(
    val song: Song?,
    val startCreating: Boolean,
)

private data class PlaylistTrackTarget(
    val browseId: String,
    val song: Song,
    val accountId: String?,
    val profileId: String?,
)

private data class CollectionPlaylistTarget(
    val title: String,
    val subtitle: String? = null,
    val thumbnailUrl: String? = null,
    val sourceBrowseId: String? = null,
    val songs: List<Song>,
)

/** Animated modal wrapper for playlist sheets with spring entrance, drag-to-dismiss, and smooth exit. */
@Composable
private fun <T : Any> AnimatedPlaylistOverlaySheet(
    item: T?,
    backdrop: com.music.bitchord.ui.components.backdrop.Backdrop,
    backdropRecorded: Boolean,
    hazeState: HazeState?,
    thumbnailUrl: (T) -> String?,
    onDismiss: () -> Unit,
    darkPlaylistSurface: Boolean = false,
    content: @Composable (T) -> Unit,
) {
    var last by remember { mutableStateOf<T?>(null) }
    if (item != null && item != last) {
        SideEffect { last = item }
    }
    val shown = item ?: last ?: return
    val open = item != null

    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val animationSpeed by AppSettings.playerAnimationSpeed.collectAsStateWithLifecycle()
    val reduceMotion by rememberUpdatedState(reduceAnimation)
    val speed = animationSpeed.coerceIn(0.5f, 2.0f)
    val isLiquidGlassActive = rememberEffectiveSurfaceStyle().isLiquidLike
    val artworkPalette = thumbnailUrl(shown)?.takeIf { it.isNotBlank() }?.let {
        rememberArtworkPalette(imageUrl = it)
    }

    val playlistColors = if (darkPlaylistSurface) {
        val tint = artworkPalette?.background ?: MaterialTheme.colorScheme.surface
        com.music.bitchord.ui.components.iosMenuColors().copy(
            dark = true,
            fill = androidx.compose.ui.graphics.lerp(Color(0xFF17171D), tint, 0.18f),
            rim = Color.White.copy(alpha = 0.18f),
        )
    } else com.music.bitchord.ui.components.iosMenuColors()
    val playlistPalette = artworkPalette?.let {
        if (darkPlaylistSurface) it.copy(background = playlistColors.fill) else it
    }

    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    val dragY = remember { Animatable(0f) }
    var sheetHeight by remember { mutableIntStateOf(0) }
    var readyToSlide by remember { mutableStateOf(false) }
    var isAnimating by remember { mutableStateOf(false) }

    val density = LocalDensity.current
    val fallbackSlidePx = with(density) { 360.dp.toPx() }
    val bottomMarginPx = with(density) { 16.dp.toPx() }
    val dismissDragThresholdPx = with(density) { 84.dp.toPx() }
    val flingVelocityPx = with(density) { 750.dp.toPx() }

    DisposableEffect(Unit) {
        onDispose { GlassMotion.sheet.settled() }
    }

    LaunchedEffect(open) {
        if (open) {
            dragY.snapTo(0f)
            if (reduceMotion) {
                readyToSlide = true
                progress.snapTo(1f)
                isAnimating = false
            } else {
                isAnimating = true
                if (progress.value == 0f) {
                    readyToSlide = false
                    val snapshotBackdrop = backdrop.takeIf { backdropRecorded } as? SnapshotBackdrop
                    if (snapshotBackdrop != null && !snapshotBackdrop.hasStill && !reduceDynamicBlur) {
                        withTimeoutOrNull(150L) {
                            snapshotFlow { snapshotBackdrop.hasStill }.first { it }
                        }
                    }
                    // Let composition, size measurement, and initial frost settle while invisible.
                    withFrameNanos { }
                    readyToSlide = true
                }
                GlassMotion.sheet.moved()
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = 0.90f,
                        stiffness = 440f * speed * speed,
                        visibilityThreshold = 0.002f,
                    ),
                )
                GlassMotion.sheet.settled()
                isAnimating = false
            }
        } else {
            if (reduceMotion) {
                progress.snapTo(0f)
                dragY.snapTo(0f)
                isAnimating = false
                readyToSlide = false
                last = null
            } else {
                isAnimating = true
                readyToSlide = true
                GlassMotion.sheet.moved()
                progress.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = 620f * speed * speed,
                        visibilityThreshold = 0.004f,
                    ),
                )
                GlassMotion.sheet.settled()
                dragY.snapTo(0f)
                isAnimating = false
                readyToSlide = false
                last = null
            }
        }
    }

    val releaseDrag: (Float) -> Unit = { velocityY ->
        val currentDrag = dragY.value
        val threshold = if (sheetHeight > 0) {
            minOf(sheetHeight * 0.25f, dismissDragThresholdPx)
        } else {
            dismissDragThresholdPx
        }
        if (currentDrag > threshold || (currentDrag > 12f && velocityY > flingVelocityPx)) {
            onDismiss()
        } else if (currentDrag > 0f) {
            scope.launch {
                isAnimating = true
                GlassMotion.sheet.moved()
                dragY.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = 0.88f,
                        stiffness = 520f * speed * speed,
                        visibilityThreshold = 0.5f,
                    ),
                )
                GlassMotion.sheet.settled()
                isAnimating = false
            }
        }
    }

    val sheetNestedScroll = remember(open) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!open || source != NestedScrollSource.UserInput) return Offset.Zero
                val current = dragY.value
                if (current > 0f && available.y < 0f) {
                    val consumed = available.y.coerceAtLeast(-current)
                    scope.launch { dragY.snapTo((current + consumed).coerceAtLeast(0f)) }
                    return Offset(0f, consumed)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (!open || source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
                GlassMotion.sheet.moved()
                scope.launch { dragY.snapTo((dragY.value + available.y).coerceAtLeast(0f)) }
                return Offset(0f, available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (dragY.value > 0f) {
                    releaseDrag(available.y)
                    return available
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (dragY.value > 0f) {
                    releaseDrag(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    BackHandler(enabled = open, onBack = onDismiss)

    CompositionLocalProvider(LocalAppBackdrop provides backdrop) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(100f)
                .containSheetGestures(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val p = progress.value.coerceIn(0f, 1f)
                        val h = sheetHeight.toFloat().coerceAtLeast(1f)
                        val dragFade = (1f - dragY.value / h).coerceIn(0f, 1f)
                        val scrimAlpha = 0.42f * p * dragFade
                        if (scrimAlpha > 0f) {
                            drawRect(Color.Black.copy(alpha = scrimAlpha))
                        }
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = open,
                        onClick = onDismiss,
                    ),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    .padding(horizontal = 8.dp, vertical = 8.dp)
                    .heightIn(max = 620.dp)
                    .onSizeChanged { sheetHeight = it.height }
                    .graphicsLayer {
                        val p = progress.value.coerceIn(0f, 1f)
                        if (!readyToSlide && !reduceMotion) {
                            // Pre-warm at resting coordinates while completely transparent.
                            translationY = 0f
                            alpha = 0f
                        } else {
                            val slideDistance = if (reduceMotion) {
                                0f
                            } else if (sheetHeight > 0) {
                                sheetHeight.toFloat() + bottomMarginPx
                            } else {
                                fallbackSlidePx
                            }
                            val dragOffset = dragY.value.coerceAtLeast(0f)
                            val remainingTravel = (slideDistance - dragOffset).coerceAtLeast(0f)
                            translationY = if (reduceMotion) 0f else dragOffset + (1f - p) * remainingTravel
                            alpha = if (reduceMotion) p else (p * 1.8f).coerceIn(0f, 1f)
                        }
                    }
                    .shadow(
                        elevation = 24.dp,
                        shape = RoundedCornerShape(30.dp),
                        ambientColor = Color.Black.copy(alpha = 0.30f),
                        spotColor = Color.Black.copy(alpha = 0.30f),
                    )
                    .iosMenuPanel(
                        colors = playlistColors,
                        translucent = true,
                        backdrop = backdrop.takeIf { backdropRecorded },
                        hazeState = hazeState,
                        palette = playlistPalette,
                        isLiquidGlass = isLiquidGlassActive && backdropRecorded,
                        fillOverride = when {
                            darkPlaylistSurface && (reduceDynamicBlur || !backdropRecorded && hazeState == null) ->
                                playlistColors.fill.copy(alpha = 0.94f)
                            reduceDynamicBlur || !backdropRecorded && hazeState == null ->
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.70f)
                            else -> null
                        },
                        castsShadow = false,
                        freezeGeometry = { readyToSlide && (isAnimating || dragY.value > 0f) },
                    )
                    .then(
                        if (darkPlaylistSurface && !reduceDynamicBlur && (backdropRecorded || hazeState != null)) {
                            Modifier.background(playlistColors.fill.copy(alpha = 0.55f))
                        } else Modifier,
                    )
                    .nestedScroll(sheetNestedScroll)
                    .pointerInput(open) {
                        if (open) {
                            detectVerticalDragGestures(
                                onDragEnd = { releaseDrag(0f) },
                                onDragCancel = { releaseDrag(0f) },
                            ) { _, dragAmount ->
                                val next = (dragY.value + dragAmount).coerceAtLeast(0f)
                                if (next > 0f || dragY.value > 0f) {
                                    GlassMotion.sheet.moved()
                                    scope.launch { dragY.snapTo(next) }
                                }
                            }
                        }
                    },
            ) {
                if (darkPlaylistSurface) {
                    val scheme = MaterialTheme.colorScheme.copy(
                        background = playlistColors.fill,
                        surface = playlistColors.fill,
                        surfaceVariant = androidx.compose.ui.graphics.lerp(playlistColors.fill, Color.White, 0.10f),
                        onBackground = Color.White,
                        onSurface = Color.White,
                        onSurfaceVariant = Color(0xFFE2DFE8),
                    )
                    MaterialTheme(colorScheme = scheme) {
                        CompositionLocalProvider(LocalContentColor provides Color.White) { content(shown) }
                    }
                } else {
                    content(shown)
                }
            }
        }
    }
}

/** Gives its body an independent recomposition scope. */
@Composable
private fun IsolatedScope(content: @Composable () -> Unit) = content()

@Composable
private fun SelectionDockAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    contentDescription: String,
    enabled: Boolean,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeTint = if (enabled) tint else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.36f)
    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 52.dp)
            .clip(RoundedCornerShape(20.dp))
            .semantics {
                role = Role.Button
                this.contentDescription = contentDescription
            }
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = activeTint,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = activeTint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
