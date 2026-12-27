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
package com.music.bitchord.ui.screens

import com.music.bitchord.ui.components.ChordPlaySlider
import com.music.bitchord.ui.components.WinterSantaHatOverlay
import com.music.bitchord.ui.screens.settings.localizedDescription
import com.music.bitchord.ui.screens.settings.localizedLabel

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.BlurOff
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Brightness4
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Cached
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Gradient
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.MotionPhotosOff
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.SwipeRight
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.ViewWeek
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.bitchord.BuildConfig
import com.music.bitchord.R
import com.music.bitchord.data.AppUpdateChecker
import com.music.bitchord.data.listentogether.ListenTogether
import com.music.bitchord.data.model.Account
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.SurfaceStyle
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.spotify_logo
import com.music.bitchord.ui.components.ChordPlayWaveUpdateMark
import com.music.bitchord.ui.components.GitHubIconBadge
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.components.MIN_CHECK_SPIN_MS
import com.music.bitchord.ui.components.RedditIconBadge
import com.music.bitchord.ui.components.backdrop.backdrops.layerBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.rememberLayerBackdrop
import com.music.bitchord.ui.components.isGlassSupported
import com.music.bitchord.ui.components.languageDisplayNameRes
import com.music.bitchord.ui.components.lightweightLiquidGlass
import com.music.bitchord.ui.components.rememberEffectiveSurfaceStyle
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.music.bitchord.ui.player.LyricsStyleManager
import com.music.bitchord.ui.screens.settings.SettingsSection
import com.music.bitchord.ui.screens.settings.sections.AboutSection
import com.music.bitchord.ui.screens.settings.sections.AdvancedPerformanceSection
import com.music.bitchord.ui.screens.settings.sections.LanguageSection
import com.music.bitchord.ui.screens.settings.sections.CoverSection
import com.music.bitchord.ui.screens.settings.sections.AppearanceSection
import com.music.bitchord.ui.screens.settings.sections.AudioSection
import com.music.bitchord.ui.screens.settings.sections.DownloadsSection
import com.music.bitchord.ui.screens.settings.sections.IntegrationsSection
import com.music.bitchord.ui.screens.settings.sections.LyricsSection
import com.music.bitchord.ui.screens.settings.sections.MiniPlayerSection
import com.music.bitchord.ui.screens.settings.sections.PlayerSection
import com.music.bitchord.ui.screens.settings.sections.PlayerWaveStyleSection
import com.music.bitchord.ui.screens.settings.sections.ShelvesSection
import com.music.bitchord.ui.screens.settings.sections.LocalMusicSection
import com.music.bitchord.ui.screens.settings.sections.StorageSection
import com.music.bitchord.ui.screens.settings.sections.SupportSection
import com.music.bitchord.ui.screens.settings.sections.YourDataSection
import org.jetbrains.compose.resources.painterResource

/**
 * Root Settings screen featuring a modern, aesthetic category hub
 * and focused sub-screens with fluid deceleration transitions.
 */
@Composable
fun SettingsScreen(
    windowWidth: Dp,
    signedIn: Boolean,
    account: Account?,
    channelName: String? = null,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onSwitchChannel: () -> Unit = {},
    onAccountScrobbling: () -> Unit = {},
    onOpenListenBrainzLogin: () -> Unit = {},
    onOpenLastfmLogin: () -> Unit = {},
    onOpenDiscord: () -> Unit = {},
    onOpenSpotify: () -> Unit = {},
    onEqualizer: () -> Unit,
    onOpenReplay: () -> Unit,
    onLyricsSources: () -> Unit,
    onTranslationLanguage: () -> Unit,
    onSources: () -> Unit,
    onListenTogether: () -> Unit,
    onSpotifyCanvasAuth: () -> Unit,
    onEditSignatureApi: () -> Unit = {},
    onAppLanguage: () -> Unit,
    onShowUpdate: () -> Unit = {},
    contentPadding: PaddingValues,
    homeShelfTitles: List<String> = emptyList(),
    podcastShelfTitles: List<String> = emptyList(),
    currentSection: SettingsSection? = null,
    onSectionChange: ((SettingsSection?) -> Unit)? = null,
    driveAlerts: DriveBackupAlerts = remember { DriveBackupAlerts() },
    searchHost: SettingsSearchHostState? = null,
    modifier: Modifier = Modifier,
) {
    var internalSection by rememberSaveable { mutableStateOf<SettingsSection?>(null) }
    var pendingSectionSearchQuery by rememberSaveable { mutableStateOf<String?>(null) }
    val hubScrollState = rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) }
    val effectiveSection = if (onSectionChange != null) currentSection else internalSection
    val updateSection: (SettingsSection?) -> Unit = { section ->
        if (section == null) {
            pendingSectionSearchQuery = null
        }
        if (onSectionChange != null) {
            onSectionChange(section)
        } else {
            internalSection = section
        }
    }

    BackHandler(enabled = effectiveSection != null) {
        updateSection(effectiveSection?.parentSection())
    }

    val effectiveStyle = rememberEffectiveSurfaceStyle()
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val showSettingsAurora = effectiveStyle == SurfaceStyle.OPTICAL_GLASS_V3 &&
        !reduceDynamicBlur &&
        isGlassSupported()
    val settingsBackdrop = rememberLayerBackdrop()
    val auroraPrimary = MaterialTheme.colorScheme.primary
    val auroraTertiary = MaterialTheme.colorScheme.tertiary
    val settingsBg = MaterialTheme.colorScheme.background
    val isLightBg = settingsBg.luminance() > 0.5f

    Box(modifier = modifier.fillMaxSize()) {
        if (showSettingsAurora) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(settingsBackdrop)
                    .background(settingsBg)
                    .background(
                        Brush.linearGradient(
                            colorStops = arrayOf(
                                0.00f to Color.Transparent,
                                0.16f to auroraPrimary.copy(alpha = if (isLightBg) 0.10f else 0.16f),
                                0.30f to Color.Transparent,
                                0.52f to auroraTertiary.copy(alpha = if (isLightBg) 0.09f else 0.14f),
                                0.68f to Color.Transparent,
                                0.84f to auroraPrimary.copy(alpha = if (isLightBg) 0.08f else 0.12f),
                                1.00f to Color.Transparent,
                            ),
                            start = Offset.Zero,
                            end = Offset(1000f, 1800f),
                        ),
                    ),
            )
        }

        CompositionLocalProvider(
            LocalSettingsSearchHost provides searchHost,
            LocalSettingsBackdrop provides if (showSettingsAurora) settingsBackdrop else null,
        ) {
            AnimatedContent(
                targetState = effectiveSection,
                transitionSpec = {
                    if (targetState != null && initialState == null) {
                        (slideInHorizontally(
                            animationSpec = tween(durationMillis = 260, easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)),
                            initialOffsetX = { fullWidth -> (fullWidth * 0.12f).toInt() },
                        ) + fadeIn(animationSpec = tween(200))) togetherWith
                        (slideOutHorizontally(
                            animationSpec = tween(durationMillis = 200, easing = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)),
                            targetOffsetX = { fullWidth -> -(fullWidth * 0.12f).toInt() },
                        ) + fadeOut(animationSpec = tween(150)))
                    } else if (targetState == null && initialState != null) {
                        (slideInHorizontally(
                            animationSpec = tween(durationMillis = 240, easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)),
                            initialOffsetX = { fullWidth -> -(fullWidth * 0.12f).toInt() },
                        ) + fadeIn(animationSpec = tween(200))) togetherWith
                        (slideOutHorizontally(
                            animationSpec = tween(durationMillis = 200, easing = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)),
                            targetOffsetX = { fullWidth -> (fullWidth * 0.12f).toInt() },
                        ) + fadeOut(animationSpec = tween(150)))
                    } else {
                        fadeIn(animationSpec = tween(180)) togetherWith fadeOut(animationSpec = tween(150))
                    }
                },
                label = "SettingsNavigation",
                modifier = Modifier.fillMaxSize(),
            ) { section ->
            CompositionLocalProvider(LocalSettingsSearchPageActive provides (section == effectiveSection)) {
                val query = pendingSectionSearchQuery ?: ""
                when (section) {
                    null -> SettingsHub(
                        signedIn = signedIn,
                        account = account,
                        channelName = channelName,
                        onSignIn = onSignIn,
                        onSelectSection = { targetSection, targetQuery ->
                            pendingSectionSearchQuery = targetQuery
                            updateSection(targetSection)
                        },
                        onListenTogether = onListenTogether,
                        onOpenSpotify = onOpenSpotify,
                        onAppLanguage = onAppLanguage,
                        onShowUpdate = onShowUpdate,
                        contentPadding = contentPadding,
                        scrollState = hubScrollState,
                    )
            SettingsSection.APPEARANCE -> AppearanceSection(
                onBack = { updateSection(null) },
                onOpenCover = {
                    pendingSectionSearchQuery = null
                    updateSection(SettingsSection.COVER)
                },
                onOpenMiniPlayer = {
                    pendingSectionSearchQuery = null
                    updateSection(SettingsSection.MINIPLAYER)
                },
                onOpenPlayerStyle = {
                    pendingSectionSearchQuery = null
                    updateSection(SettingsSection.PLAYER_STYLE)
                },
                onEditSignatureApi = onEditSignatureApi,
                contentPadding = contentPadding,
                initialSearchQuery = query,
            )
            SettingsSection.COVER -> CoverSection(
                windowWidth = windowWidth,
                onSpotifyCanvasAuth = onSpotifyCanvasAuth,
                onBack = {
                    pendingSectionSearchQuery = null
                    updateSection(SettingsSection.APPEARANCE)
                },
                contentPadding = contentPadding,
                initialSearchQuery = query,
            )
            SettingsSection.MINIPLAYER -> MiniPlayerSection(
                onBack = {
                    pendingSectionSearchQuery = null
                    updateSection(SettingsSection.APPEARANCE)
                },
                contentPadding = contentPadding,
                initialSearchQuery = query,
            )
            SettingsSection.PLAYER_STYLE -> PlayerWaveStyleSection(
                onBack = {
                    pendingSectionSearchQuery = null
                    updateSection(SettingsSection.APPEARANCE)
                },
                contentPadding = contentPadding,
                initialSearchQuery = query,
            )
            SettingsSection.SHELVES -> ShelvesSection(
                onBack = { updateSection(null) },
                onOpenSponsorBlock = { updateSection(SettingsSection.SPONSOR_BLOCK) },
                contentPadding = contentPadding,
                homeShelfTitles = homeShelfTitles,
                podcastShelfTitles = podcastShelfTitles,
                initialSearchQuery = query,
            )
            SettingsSection.SPONSOR_BLOCK -> com.music.bitchord.ui.screens.settings.sections.SponsorBlockSection(
                onBack = {
                    pendingSectionSearchQuery = null
                    updateSection(SettingsSection.SHELVES)
                },
                contentPadding = contentPadding,
            )
            SettingsSection.LOCK_SCREEN -> com.music.bitchord.ui.screens.settings.sections.LockScreenSection(
                onBack = { updateSection(null) },
                contentPadding = contentPadding,
            )
            SettingsSection.PLAYER -> PlayerSection(
                onBack = { updateSection(null) },
                contentPadding = contentPadding,
                initialSearchQuery = query,
            )
            SettingsSection.LYRICS -> LyricsSection(
                onLyricsSources = onLyricsSources,
                onTranslationLanguage = onTranslationLanguage,
                onBack = { updateSection(null) },
                contentPadding = contentPadding,
                initialSearchQuery = query,
            )
            SettingsSection.AUDIO -> AudioSection(
                signedIn = signedIn,
                onSources = onSources,
                onEqualizer = onEqualizer,
                onBack = { updateSection(null) },
                contentPadding = contentPadding,
                initialSearchQuery = query,
            )
            SettingsSection.DOWNLOADS -> DownloadsSection(
                onBack = { updateSection(null) },
                contentPadding = contentPadding,
                initialSearchQuery = query,
            )
            SettingsSection.LOCAL_MUSIC -> LocalMusicSection(
                onBack = { updateSection(null) },
                contentPadding = contentPadding,
                initialSearchQuery = query,
            )
            SettingsSection.STORAGE -> StorageSection(
                onBack = { updateSection(null) },
                contentPadding = contentPadding,
                initialSearchQuery = query,
            )
            SettingsSection.YOUR_DATA -> YourDataSection(
                onOpenReplay = onOpenReplay,
                onOpenDriveBackup = { updateSection(SettingsSection.DRIVE_BACKUP) },
                onBack = { updateSection(null) },
                contentPadding = contentPadding,
                initialSearchQuery = query,
            )
            SettingsSection.DRIVE_BACKUP -> DriveBackupScreen(
                contentPadding = contentPadding,
                onBack = { updateSection(SettingsSection.YOUR_DATA) },
                onOpenDevices = { updateSection(SettingsSection.DRIVE_DEVICES) },
                onConfirmDisconnect = { driveAlerts.disconnect = true },
                onConfirmRemove = { driveAlerts.remove = it },
                onRename = { driveAlerts.renaming = it },
            )
            SettingsSection.DRIVE_DEVICES -> DriveDevicesScreen(
                contentPadding = contentPadding,
                onBack = { updateSection(SettingsSection.DRIVE_BACKUP) },
                onConfirmRestore = { driveAlerts.restore = it },
                onDone = { updateSection(SettingsSection.DRIVE_BACKUP) },
            )
            SettingsSection.ADVANCED_PERFORMANCE -> AdvancedPerformanceSection(
                onBack = { updateSection(null) },
                contentPadding = contentPadding,
                initialSearchQuery = query,
            )
            SettingsSection.SUPPORT -> SupportSection(
                onBack = { updateSection(null) },
                contentPadding = contentPadding,
                initialSearchQuery = query,
                onShowUpdate = onShowUpdate,
            )
            SettingsSection.LANGUAGE -> LanguageSection(
                onBack = { updateSection(null) },
                onAppLanguage = onAppLanguage,
                contentPadding = contentPadding,
                initialSearchQuery = query,
            )
            SettingsSection.INTEGRATIONS -> IntegrationsSection(
                signedIn = signedIn,
                account = account,
                channelName = channelName,
                onSignIn = onSignIn,
                onSignOut = onSignOut,
                onSwitchChannel = onSwitchChannel,
                onOpenListenBrainzLogin = onOpenListenBrainzLogin,
                onOpenLastfmLogin = onOpenLastfmLogin,
                onOpenDiscord = onOpenDiscord,
                onOpenSpotify = onOpenSpotify,
                onListenTogether = onListenTogether,
                onBack = { updateSection(null) },
                contentPadding = contentPadding,
                initialSearchQuery = query,
            )
            SettingsSection.ABOUT -> AboutSection(
                onOpenReplay = onOpenReplay,
                onBack = { updateSection(null) },
                contentPadding = contentPadding,
                initialSearchQuery = query,
                onShowUpdate = onShowUpdate,
            )
                }
            }
        }
    }
    }
}

@Composable
private fun SettingsHub(
    signedIn: Boolean,
    account: Account?,
    channelName: String?,
    onSignIn: () -> Unit,
    onSelectSection: (SettingsSection, String?) -> Unit,
    onListenTogether: () -> Unit,
    onOpenSpotify: () -> Unit,
    onAppLanguage: () -> Unit,
    onShowUpdate: () -> Unit,
    contentPadding: PaddingValues,
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
) {
    var searchQuery by remember { mutableStateOf("") }
    val selectedLanguage = AppCompatDelegate.getApplicationLocales().get(0)?.toLanguageTag()
        ?: Locale.getDefault().toLanguageTag()
    val languageLabel = stringResource(languageDisplayNameRes(selectedLanguage))

    val matchingSections = remember(searchQuery) {
        if (searchQuery.isBlank()) {
            listOf(
                SettingsSection.APPEARANCE,
                SettingsSection.LOCK_SCREEN,
                SettingsSection.SHELVES,
                SettingsSection.PLAYER,
                SettingsSection.LYRICS,
                SettingsSection.AUDIO,
                SettingsSection.DOWNLOADS,
                SettingsSection.LOCAL_MUSIC,
                SettingsSection.STORAGE,
                SettingsSection.YOUR_DATA,
                SettingsSection.ADVANCED_PERFORMANCE,
                SettingsSection.LANGUAGE,
                SettingsSection.SUPPORT,
                SettingsSection.ABOUT,
            )
        } else {
            val q = searchQuery.trim().lowercase()
            SettingsSection.entries.filter { section ->
                val keywords = when (section) {
                    SettingsSection.APPEARANCE -> "appearance theme dark light oled black liquid glass dock style dock bar customisation customization navigation bar tabs reorder miniplayer cover player style keep screen on awake timeout sleep display indefinitely artist signatures signature api url autograph handwritten"
                    SettingsSection.COVER -> "cover artwork animation fade 3d canvas spotify fullscreen"
                    SettingsSection.MINIPLAYER -> "miniplayer timeline animation og circle aurora wave silk pill progress"
                    SettingsSection.PLAYER_STYLE -> "player style wave progress scrubber og wave aurora silk audio graph"
                    SettingsSection.SHELVES -> "preferences your preferences content shelves home your space speed dial quick picks top picks remixes videos arrangement customize melody replay hide show library square prefer music swipe sponsorblock"
                    SettingsSection.SPONSOR_BLOCK -> "sponsorblock sponsor skip segment intro outro non-music selfpromo interaction preview filler"
                    SettingsSection.LOCK_SCREEN -> "lock screen lockscreen overlay clock large compact seekbar animated artwork tall flashlight quick actions keep awake"
                    SettingsSection.PLAYER -> "playback player queue lyrics miniplayer animation speed expand minimize fast smooth artwork sleeve full bleed canvas spotify mesh gradient volume bar song status seek nerd stats play along chord neural onnx model"
                    SettingsSection.LYRICS -> "lyrics typography font style scale size alignment center left sync syllable source translation"
                    SettingsSection.AUDIO -> "audio quality streaming wifi cellular premium opus 256 774 crossfade smart fade automix dolby atmos spatial equalizer usb dac loudness normalization silence smooth pause play resume fade extra low volume quiet 85% hide ai music artificial slop filter betterytalgo algorithm youtube up next"
                    SettingsSection.DOWNLOADS -> "downloads save custom location offline lyrics folder quality wifi"
                    SettingsSection.LOCAL_MUSIC -> "local music folder device audio filter recording wav"
                    SettingsSection.STORAGE -> "storage cache clear limit download offline backup restore export import"
                    SettingsSection.YOUR_DATA -> "your data replay insights stats listening history backup restore export import cache clear google drive sync identity"
                    SettingsSection.DRIVE_BACKUP -> "google drive backup cloud sync identity restore devices"
                    SettingsSection.DRIVE_DEVICES -> "google drive devices restore device"
                    SettingsSection.ADVANCED_PERFORMANCE -> "advance advanced experimental performance 120hz refresh rate display smoothness reduce blur reduce animations live previews preview automix cpu nerd stats diagnostics enable logging log crash bug report"
                    SettingsSection.SUPPORT -> "support community reddit r/chordplay subreddit feedback github code4nigel repository developer profile shivanshu yadav extra chordplay message welcome setup onboarding pass app icon custom icon launcher"
                    SettingsSection.LANGUAGE -> "language location country region app language locale translate english"
                    SettingsSection.INTEGRATIONS -> "account sign in out google youtube music premium opus 256 774 scrobble last.fm lastfm listenbrainz listen together discord rpc spotify"
                    SettingsSection.ABOUT -> "miscellaneous about chordplay version updates release notes github developer licenses open source credits notices third party bitchord upstream replay welcome setup onboarding"
                }
                keywords.contains(q) || section.name.lowercase().contains(q)
            }
        }
    }

    val allSettings = if (searchQuery.isBlank()) emptyList() else rememberGlobalSettings()
    val matchingSettings = remember(searchQuery, allSettings) {
        if (searchQuery.isBlank()) {
            emptyList()
        } else {
            allSettings.filter { setting ->
                matchesSearch(searchQuery, setting.title, setting.subtitle, *setting.keywords.toTypedArray())
            }
        }
    }

    val cardShape = RoundedCornerShape(20.dp)
    val fallbackSurface = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
    val cardModifier = Modifier
        .fillMaxWidth()
        .lightweightLiquidGlass(cardShape, fallbackColor = fallbackSurface)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(contentPadding)
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(8.dp))

        Text(
            text = stringResource(R.string.settings),
            style = MaterialTheme.typography.displayLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Spacer(Modifier.height(14.dp))

        SettingsSearchSlot(
            searchHost = LocalSettingsSearchHost.current,
            isActivePage = LocalSettingsSearchPageActive.current,
            scrollState = scrollState,
            query = searchQuery,
            onQueryChange = { searchQuery = it },
        )

        Spacer(Modifier.height(18.dp))

        // Offline Mode Card when searching directly in Settings Hub
        if (searchQuery.isNotBlank() && matchesSearch(
                searchQuery,
                stringResource(R.string.offline_mode),
                stringResource(R.string.offline_mode_desc),
                "offline",
                "network",
                "airplane",
                "downloads",
            )
        ) {
            Column(modifier = cardModifier) {
                OfflineModeQuickRow()
            }
            Spacer(Modifier.height(20.dp))
        }

        // CHECKOUT Section (Hub Highlights)
        if (searchQuery.isBlank()) {
            Text(
                text = stringResource(R.string.checkout).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.1.sp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
            )

            Column(modifier = cardModifier) {
                // 1. Account & Integrations
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectSection(SettingsSection.INTEGRATIONS, null) }
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (signedIn && account != null && !account.thumbnailUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = account.thumbnailUrl,
                                contentDescription = null,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AccountCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                        WinterSantaHatOverlay(avatarSize = 38.dp)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (signedIn && account != null) {
                                    channelName ?: account.name
                                } else {
                                    stringResource(R.string.account_integrations)
                                },
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (signedIn && account != null) {
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                        Text(
                            text = if (signedIn) {
                                stringResource(R.string.youtube_music_account)
                            } else {
                                stringResource(R.string.tap_to_sign_in_google)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(14.dp),
                    )
                }

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f),
                    thickness = 0.5.dp,
                    modifier = Modifier.padding(start = 68.dp),
                )

                // 2. Play Together (scoped collector prevents party ticks from recomposing SettingsHub)
                PlayTogetherQuickRow(onListenTogether = onListenTogether)

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f),
                    thickness = 0.5.dp,
                    modifier = Modifier.padding(start = 68.dp),
                )

                // 3. Spotify Login / Connect & Quick Animated Artwork Toggle
                SpotifyQuickCardSection(onOpenSpotify = onOpenSpotify)

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f),
                    thickness = 0.5.dp,
                    modifier = Modifier.padding(start = 68.dp),
                )

                // 4. Liquid Glass & Intensity Slider
                LiquidGlassQuickSection()

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f),
                    thickness = 0.5.dp,
                    modifier = Modifier.padding(start = 68.dp),
                )

                // 5. Offline Mode
                OfflineModeQuickRow()
            }

            Spacer(Modifier.height(20.dp))
        }

        if (searchQuery.isBlank()) {
            // PREFERENCES Section
            Text(
                text = stringResource(R.string.preferences_header),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.1.sp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
            )

            Column(modifier = cardModifier) {
                matchingSections.forEachIndexed { index, section ->
                    CleanCategoryRow(
                        section = section,
                        value = if (section == SettingsSection.LANGUAGE) languageLabel else null,
                        onClick = { onSelectSection(section, null) },
                    )
                    if (index < matchingSections.lastIndex) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f),
                            thickness = 0.5.dp,
                            modifier = Modifier.padding(start = 68.dp),
                        )
                    }
                }
            }

            SettingsColophon(
                version = BuildConfig.VERSION_NAME,
                onShowUpdate = onShowUpdate,
            )
            Spacer(Modifier.height(16.dp))
        } else {
            // Global Search Results: Categories & Individual Settings
            if (matchingSections.isEmpty() && matchingSettings.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.settings_search_empty, searchQuery),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                if (matchingSections.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.categories_header),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.1.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
                    )

                    Column(modifier = cardModifier) {
                        matchingSections.forEachIndexed { index, section ->
                            CleanCategoryRow(
                                section = section,
                                value = if (section == SettingsSection.LANGUAGE) languageLabel else null,
                                onClick = { onSelectSection(section, searchQuery) },
                            )
                            if (index < matchingSections.lastIndex) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f),
                                    thickness = 0.5.dp,
                                    modifier = Modifier.padding(start = 68.dp),
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(20.dp))
                }

                if (matchingSettings.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.settings_header),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.1.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
                    )

                    Column(modifier = cardModifier) {
                        matchingSettings.forEachIndexed { index, item ->
                            CleanSettingItemRow(
                                item = item,
                                onClick = { onSelectSection(item.section, item.queryTarget) },
                            )
                            if (index < matchingSettings.lastIndex) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f),
                                    thickness = 0.5.dp,
                                    modifier = Modifier.padding(start = 68.dp),
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun PlayTogetherQuickRow(
    onListenTogether: () -> Unit,
) {
    val party by ListenTogether.state.collectAsStateWithLifecycle()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onListenTogether)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Groups,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.play_together),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = if (party != null) stringResource(R.string.play_together_active_desc) else stringResource(R.string.play_together_inactive_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.size(14.dp),
        )
    }
}

@Composable
private fun SpotifyQuickCardSection(
    onOpenSpotify: () -> Unit,
) {
    val spotifyToken by AppSettings.spotifySpdcToken.collectAsStateWithLifecycle()
    val animatedCanvas by AppSettings.animatedCanvas.collectAsStateWithLifecycle()
    val spotifyConnected = !spotifyToken.isNullOrBlank()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenSpotify)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(Color(0xFF1DB954).copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(Res.drawable.spotify_logo),
                contentDescription = null,
                tint = Color(0xFF1DB954),
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = "Spotify",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = if (spotifyConnected) stringResource(R.string.spotify_connected_desc) else stringResource(R.string.spotify_connect_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        if (spotifyConnected) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF1DB954).copy(alpha = 0.18f))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(
                    text = "Active",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1DB954),
                )
            }
        } else {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(14.dp),
            )
        }
    }

    // Quick Animated Artwork Toggle when Spotify is connected
    AnimatedVisibility(
        visible = spotifyConnected,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.15f),
                thickness = 0.5.dp,
                modifier = Modifier.padding(start = 68.dp),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { AppSettings.setAnimatedCanvas(!animatedCanvas) }
                    .padding(start = 68.dp, end = 16.dp, top = 9.dp, bottom = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.animated_cover_art),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(R.string.animated_cover_art_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                IosSwitch(
                    checked = animatedCanvas,
                    onCheckedChange = AppSettings::setAnimatedCanvas,
                )
            }
        }
    }
}

@Composable
private fun OfflineModeQuickRow() {
    val offlineMode by AppSettings.offlineMode.collectAsStateWithLifecycle()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { AppSettings.setOfflineMode(!offlineMode) }
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.CloudOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.offline_mode),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = stringResource(R.string.offline_mode_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IosSwitch(
            checked = offlineMode,
            onCheckedChange = AppSettings::setOfflineMode,
        )
    }
}

@Composable
private fun LiquidGlassQuickSection() {
    val surfaceStyle by AppSettings.surfaceStyle.collectAsStateWithLifecycle()
    val syncToNowPlaying by AppSettings.syncSurfaceStyleToNowPlaying.collectAsStateWithLifecycle()
    val nowPlayingSurfaceStyle by AppSettings.nowPlayingSurfaceStyle.collectAsStateWithLifecycle()
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val liquidGlassIntensity by AppSettings.liquidGlassIntensity.collectAsStateWithLifecycle()
    val opticalGlassV3Blur by AppSettings.opticalGlassV3Blur.collectAsStateWithLifecycle()
    val opticalGlassV3Depth by AppSettings.opticalGlassV3Depth.collectAsStateWithLifecycle()
    val adaptiveDockBlurIntensity by AppSettings.adaptiveDockBlurIntensity.collectAsStateWithLifecycle()
    val glassSupported = isGlassSupported()
    val activeNowPlayingStyle = if (syncToNowPlaying) surfaceStyle else nowPlayingSurfaceStyle
    val anyLiquidLike = surfaceStyle.isLiquidLike || activeNowPlayingStyle.isLiquidLike
    val anyGlassV3 = surfaceStyle == com.music.bitchord.data.settings.SurfaceStyle.OPTICAL_GLASS_V3 ||
        activeNowPlayingStyle == com.music.bitchord.data.settings.SurfaceStyle.OPTICAL_GLASS_V3
    val anyFrost = surfaceStyle == com.music.bitchord.data.settings.SurfaceStyle.FROST ||
        activeNowPlayingStyle == com.music.bitchord.data.settings.SurfaceStyle.FROST ||
        (anyLiquidLike && !glassSupported)
    val subtitle = when {
        reduceDynamicBlur -> stringResource(R.string.surface_style_blur_reduced)
        surfaceStyle.isLiquidLike && !glassSupported -> stringResource(R.string.surface_style_unavailable)
        else -> surfaceStyle.localizedDescription()
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 13.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.WaterDrop,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.surface_style),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }

        SurfaceStyleChipRow(
            options = com.music.bitchord.data.settings.SurfaceStyle.entries.map { it.localizedLabel() },
            selectedIndex = com.music.bitchord.data.settings.SurfaceStyle.entries.indexOf(surfaceStyle),
            onSelect = { index ->
                AppSettings.setSurfaceStyle(com.music.bitchord.data.settings.SurfaceStyle.entries[index])
            },
            modifier = Modifier.padding(top = 10.dp),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                .clickable { AppSettings.setSyncSurfaceStyleToNowPlaying(!syncToNowPlaying) },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = stringResource(R.string.surface_style_sync_now_playing),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.surface_style_sync_now_playing_desc),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IosSwitch(
                checked = syncToNowPlaying,
                onCheckedChange = AppSettings::setSyncSurfaceStyleToNowPlaying,
            )
        }

        AnimatedVisibility(
            visible = !syncToNowPlaying,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
            ) {
                Text(
                    text = stringResource(R.string.now_playing_surface_style),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SurfaceStyleChipRow(
                    options = com.music.bitchord.data.settings.SurfaceStyle.entries.map { it.localizedLabel() },
                    selectedIndex = com.music.bitchord.data.settings.SurfaceStyle.entries.indexOf(nowPlayingSurfaceStyle),
                    onSelect = { index ->
                        AppSettings.setNowPlayingSurfaceStyle(com.music.bitchord.data.settings.SurfaceStyle.entries[index])
                    },
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }

        AnimatedVisibility(
            visible = anyLiquidLike && glassSupported && !reduceDynamicBlur,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.glass_intensity),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${(liquidGlassIntensity * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                ChordPlaySlider(
                    value = liquidGlassIntensity,
                    onValueChange = AppSettings::setLiquidGlassIntensity,
                    valueRange = 0.1f..1f,
                )
            }
        }

        AnimatedVisibility(
            visible = anyGlassV3 && glassSupported && !reduceDynamicBlur,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.glass_depth),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${(opticalGlassV3Depth * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                ChordPlaySlider(
                    value = opticalGlassV3Depth,
                    onValueChange = AppSettings::setOpticalGlassV3Depth,
                    valueRange = 0f..1f,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Blur Strength",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${(opticalGlassV3Blur * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                ChordPlaySlider(
                    value = opticalGlassV3Blur,
                    onValueChange = AppSettings::setOpticalGlassV3Blur,
                    valueRange = 0f..1f,
                )
            }
        }

        AnimatedVisibility(
            visible = anyFrost && !reduceDynamicBlur,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.frost_blur_intensity),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${(adaptiveDockBlurIntensity * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                ChordPlaySlider(
                    value = adaptiveDockBlurIntensity,
                    onValueChange = AppSettings::setAdaptiveDockBlurIntensity,
                    valueRange = 0f..1f,
                )
            }
        }
    }
}

private data class GlobalSettingItem(
    val title: String,
    val subtitle: String?,
    val section: SettingsSection,
    val icon: ImageVector,
    val queryTarget: String,
    val keywords: List<String> = emptyList(),
)

@Composable
private fun CleanSettingItemRow(
    item: GlobalSettingItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val sectionName = stringResource(item.section.titleRes)
            val detail = if (!item.subtitle.isNullOrBlank()) {
                "$sectionName • ${item.subtitle}"
            } else {
                sectionName
            }
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.size(14.dp),
        )
    }
}

@Composable
private fun rememberGlobalSettings(): List<GlobalSettingItem> {
    return listOf(
        // Appearance
        GlobalSettingItem(
            title = stringResource(R.string.theme),
            subtitle = stringResource(R.string.pure_black_amoled_desc),
            section = SettingsSection.APPEARANCE,
            icon = Icons.Rounded.Brightness4,
            queryTarget = stringResource(R.string.theme),
            keywords = listOf("dark", "light", "oled", "pure black", "amoled", "system"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.color_palette),
            subtitle = stringResource(R.string.color_palette_subtitle),
            section = SettingsSection.APPEARANCE,
            icon = Icons.Rounded.Palette,
            queryTarget = stringResource(R.string.color_palette),
            keywords = listOf("amber", "ruby", "amethyst", "jade", "sapphire", "emerald", "custom palette", "accent"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.system_typography),
            subtitle = stringResource(R.string.appearance),
            section = SettingsSection.APPEARANCE,
            icon = Icons.Rounded.FontDownload,
            queryTarget = stringResource(R.string.system_typography),
            keywords = listOf("font", "slab", "modern", "serif", "sans"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.display_density),
            subtitle = stringResource(R.string.display_density_subtitle),
            section = SettingsSection.APPEARANCE,
            icon = Icons.Rounded.GridView,
            queryTarget = stringResource(R.string.display_density),
            keywords = listOf("scale", "density", "compact", "grid"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.surface_style),
            subtitle = stringResource(R.string.surface_style_frost_desc),
            section = SettingsSection.APPEARANCE,
            icon = Icons.Rounded.WaterDrop,
            queryTarget = stringResource(R.string.surface_style),
            keywords = listOf("surface", "style", "liquid", "glass", "frost", "frosted", "acrylic", "solid", "matte", "intensity", "refraction", "blur"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.dock_style),
            subtitle = stringResource(R.string.adaptive_dock_blur),
            section = SettingsSection.APPEARANCE,
            icon = Icons.Rounded.ViewAgenda,
            queryTarget = stringResource(R.string.dock_style),
            keywords = listOf("dock", "adaptive", "blur", "intensity", "frost"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.nav_bar_tabs),
            subtitle = stringResource(R.string.nav_bar_tabs_subtitle),
            section = SettingsSection.APPEARANCE,
            icon = Icons.Rounded.ViewWeek,
            queryTarget = stringResource(R.string.nav_bar_tabs),
            keywords = listOf("customize dock bar", "customise dock bar", "dock bar customisation", "dock bar customization", "navigation", "bar", "tabs", "reorder", "hide", "home", "radio", "library"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.reduce_dynamic_blur),
            subtitle = stringResource(R.string.reduce_dynamic_blur_subtitle),
            section = SettingsSection.ADVANCED_PERFORMANCE,
            icon = Icons.Rounded.BlurOff,
            queryTarget = stringResource(R.string.reduce_dynamic_blur),
            keywords = listOf("blur", "dynamic", "performance"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.reduce_animation),
            subtitle = stringResource(R.string.reduce_animation_subtitle),
            section = SettingsSection.ADVANCED_PERFORMANCE,
            icon = Icons.Rounded.MotionPhotosOff,
            queryTarget = stringResource(R.string.reduce_animation),
            keywords = listOf("animation", "motion", "reduce"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.settings_live_previews),
            subtitle = stringResource(R.string.settings_live_previews_desc),
            section = SettingsSection.ADVANCED_PERFORMANCE,
            icon = Icons.Rounded.Visibility,
            queryTarget = stringResource(R.string.settings_live_previews),
            keywords = listOf("live", "preview", "previews", "cover", "miniplayer", "player style"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.keep_screen_on),
            subtitle = stringResource(R.string.keep_screen_on_subtitle),
            section = SettingsSection.APPEARANCE,
            icon = Icons.Rounded.WbSunny,
            queryTarget = stringResource(R.string.keep_screen_on),
            keywords = listOf("keep screen on", "screen", "awake", "timeout", "display", "sleep", "indefinitely"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.artist_signatures),
            subtitle = stringResource(R.string.artist_signatures_subtitle),
            section = SettingsSection.APPEARANCE,
            icon = Icons.Rounded.AutoAwesome,
            queryTarget = stringResource(R.string.artist_signatures),
            keywords = listOf("signature", "signatures", "autograph", "artist", "handwritten", "api"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.artist_signatures_url),
            subtitle = stringResource(R.string.artist_signatures),
            section = SettingsSection.APPEARANCE,
            icon = Icons.Rounded.Link,
            queryTarget = stringResource(R.string.artist_signatures_url),
            keywords = listOf("signature", "signatures", "url", "api", "endpoint", "artist"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.enable_logging),
            subtitle = stringResource(R.string.enable_logging_subtitle),
            section = SettingsSection.ADVANCED_PERFORMANCE,
            icon = Icons.Rounded.BugReport,
            queryTarget = stringResource(R.string.enable_logging),
            keywords = listOf("log", "logging", "debug", "bug", "report", "crash", "share", "experimental"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.player_animation_speed),
            subtitle = stringResource(R.string.player_animation_speed_subtitle),
            section = SettingsSection.PLAYER,
            icon = Icons.Rounded.Speed,
            queryTarget = stringResource(R.string.player_animation_speed),
            keywords = listOf("animation", "speed", "player", "queue", "lyrics", "fast", "smooth"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.miniplayer_animation_speed),
            subtitle = stringResource(R.string.miniplayer_animation_speed_subtitle),
            section = SettingsSection.PLAYER,
            icon = Icons.Rounded.Speed,
            queryTarget = stringResource(R.string.miniplayer_animation_speed),
            keywords = listOf("animation", "speed", "miniplayer", "mini player", "expand", "minimize", "fast", "smooth"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.app_language),
            subtitle = stringResource(R.string.language_and_location),
            section = SettingsSection.LANGUAGE,
            icon = Icons.Rounded.Language,
            queryTarget = stringResource(R.string.app_language),
            keywords = listOf("language", "translate", "locale", "english"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.content_country),
            subtitle = stringResource(R.string.content_country_subtitle),
            section = SettingsSection.LANGUAGE,
            icon = Icons.Rounded.Public,
            queryTarget = stringResource(R.string.content_country),
            keywords = listOf("country", "location", "region", "recommendations", "charts"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.swipe_gestures),
            subtitle = stringResource(R.string.right_swipe_action),
            section = SettingsSection.SHELVES,
            icon = Icons.Rounded.SwipeRight,
            queryTarget = stringResource(R.string.swipe_gestures),
            keywords = listOf("swipe", "gesture", "right", "left"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.performance_profile),
            subtitle = stringResource(R.string.performance_profile_balanced_desc),
            section = SettingsSection.ADVANCED_PERFORMANCE,
            icon = Icons.Rounded.Speed,
            queryTarget = stringResource(R.string.performance_profile),
            keywords = listOf("performance", "profile", "auto", "balanced", "saver", "solid", "light motion", "high", "120hz", "90hz", "144hz", "refresh rate", "vrr", "hz", "fps", "battery", "smooth"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.link_automix_canvas),
            subtitle = stringResource(R.string.link_automix_canvas_subtitle),
            section = SettingsSection.ADVANCED_PERFORMANCE,
            icon = Icons.Rounded.Link,
            queryTarget = stringResource(R.string.link_automix_canvas),
            keywords = listOf("link", "automix", "canvas", "live blur", "performance", "profile", "battery"),
        ),

        // Your Preferences (Shelves & Content Preferences)
        GlobalSettingItem(
            title = stringResource(R.string.your_preferences),
            subtitle = stringResource(R.string.your_preferences_subtitle),
            section = SettingsSection.SHELVES,
            icon = Icons.Rounded.ViewAgenda,
            queryTarget = stringResource(R.string.your_preferences),
            keywords = listOf("preferences", "shelves", "order", "arrange", "reorder", "home", "quick picks", "speed dial", "find your mood", "mood", "hide", "show"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.hide_home_videos),
            subtitle = stringResource(R.string.hide_home_videos_subtitle),
            section = SettingsSection.SHELVES,
            icon = Icons.Rounded.ViewAgenda,
            queryTarget = stringResource(R.string.hide_home_videos),
            keywords = listOf("hide", "videos", "home", "music videos", "preferences"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.square_video_thumbnails),
            subtitle = stringResource(R.string.square_video_thumbnails_subtitle),
            section = SettingsSection.SHELVES,
            icon = Icons.Rounded.ViewAgenda,
            queryTarget = stringResource(R.string.square_video_thumbnails),
            keywords = listOf("square", "video", "thumbnails", "aspect", "preferences"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.show_replay_in_library),
            subtitle = stringResource(R.string.show_replay_in_library_subtitle),
            section = SettingsSection.SHELVES,
            icon = Icons.Rounded.ViewAgenda,
            queryTarget = stringResource(R.string.show_replay_in_library),
            keywords = listOf("replay", "library", "show", "hide", "cards", "stats"),
        ),

        // Playback (Player)
        GlobalSettingItem(
            title = stringResource(R.string.player_layout),
            subtitle = stringResource(R.string.playback),
            section = SettingsSection.PLAYER,
            icon = Icons.Rounded.GraphicEq,
            queryTarget = stringResource(R.string.player_layout),
            keywords = listOf("waveplay", "modern ambient", "vinyl turntable", "layout"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.cover_animation),
            subtitle = stringResource(R.string.settings_cover),
            section = SettingsSection.COVER,
            icon = Icons.Rounded.Animation,
            queryTarget = stringResource(R.string.cover_animation),
            keywords = listOf("cover", "artwork", "fade", "3d"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.miniplayer_animation),
            subtitle = stringResource(R.string.settings_miniplayer),
            section = SettingsSection.MINIPLAYER,
            icon = Icons.Rounded.Animation,
            queryTarget = stringResource(R.string.miniplayer_animation),
            keywords = listOf("miniplayer", "timeline", "og circle", "aurora wave", "aurora silk", "silk", "pill", "progress"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.player_wave_style),
            subtitle = stringResource(R.string.settings_player_style),
            section = SettingsSection.PLAYER_STYLE,
            icon = Icons.Rounded.GraphicEq,
            queryTarget = stringResource(R.string.player_wave_style),
            keywords = listOf(
                "player style", "wave", "scrubber", "og wave", "aurora silk", "audio graph",
                "progress", "elastic", "physics", "quality pill", "play", "shuffle", "repeat", "lyrics", "queue",
            ),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.full_screen_cover_art),
            subtitle = stringResource(R.string.full_screen_cover_art_subtitle),
            section = SettingsSection.COVER,
            icon = Icons.Rounded.Fullscreen,
            queryTarget = stringResource(R.string.full_screen_cover_art),
            keywords = listOf("full bleed", "full screen", "cover", "edges"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.tap_artwork_toggle_fullscreen),
            subtitle = stringResource(R.string.tap_artwork_toggle_fullscreen_subtitle),
            section = SettingsSection.COVER,
            icon = Icons.Rounded.TouchApp,
            queryTarget = stringResource(R.string.tap_artwork_toggle_fullscreen),
            keywords = listOf("tap", "artwork", "toggle", "full bleed", "full screen", "cover"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.animated_cover_art),
            subtitle = stringResource(R.string.animated_cover_art_subtitle),
            section = SettingsSection.COVER,
            icon = Icons.Rounded.Animation,
            queryTarget = stringResource(R.string.animated_cover_art),
            keywords = listOf("canvas", "spotify", "video", "loop"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.animated_cover_cellular),
            subtitle = stringResource(R.string.settings_cover),
            section = SettingsSection.COVER,
            icon = Icons.Rounded.SignalCellularAlt,
            queryTarget = stringResource(R.string.animated_cover_cellular),
            keywords = listOf("cellular", "mobile data", "canvas"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.integrate_spotify_canvas),
            subtitle = stringResource(R.string.settings_cover),
            section = SettingsSection.COVER,
            icon = Icons.Rounded.Link,
            queryTarget = stringResource(R.string.integrate_spotify_canvas),
            keywords = listOf("spotify", "canvas", "auth", "token", "spdc"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.hide_song_status),
            subtitle = stringResource(R.string.hide_song_status_subtitle),
            section = SettingsSection.PLAYER,
            icon = Icons.Rounded.VisibilityOff,
            queryTarget = stringResource(R.string.hide_song_status),
            keywords = listOf("status", "playing from", "played by"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.hide_lyrics_on_player),
            subtitle = stringResource(R.string.hide_lyrics_on_player_subtitle),
            section = SettingsSection.PLAYER,
            icon = Icons.Rounded.VisibilityOff,
            queryTarget = stringResource(R.string.hide_lyrics_on_player),
            keywords = listOf("hide lyrics", "lyrics preview", "one line", "chip", "player"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.play_next_on_swipe),
            subtitle = stringResource(R.string.swipe_plays_next),
            section = SettingsSection.PLAYER,
            icon = Icons.Rounded.PlaylistPlay,
            queryTarget = stringResource(R.string.play_next_on_swipe),
            keywords = listOf("swipe", "queue", "next"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.stop_music_on_close),
            subtitle = stringResource(R.string.stop_music_on_close_subtitle),
            section = SettingsSection.PLAYER,
            icon = Icons.Rounded.MusicOff,
            queryTarget = stringResource(R.string.stop_music_on_close),
            keywords = listOf("recents", "task", "stop", "close"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.smart_version_alignment),
            subtitle = stringResource(R.string.smart_version_alignment_subtitle),
            section = SettingsSection.PLAYER,
            icon = Icons.Rounded.GraphicEq,
            queryTarget = stringResource(R.string.smart_version_alignment),
            keywords = listOf("smart", "audio alignment", "waveform"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.play_along_neural_model_title),
            subtitle = stringResource(R.string.play_along_settings_header),
            section = SettingsSection.PLAYER,
            icon = Icons.Rounded.AutoAwesome,
            queryTarget = stringResource(R.string.play_along_neural_model_title),
            keywords = listOf("play along", "chord", "neural", "onnx", "model", "ai", "detection"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.show_nerd_stats),
            subtitle = stringResource(R.string.show_nerd_stats_subtitle),
            section = SettingsSection.PLAYER,
            icon = Icons.Rounded.BarChart,
            queryTarget = stringResource(R.string.show_nerd_stats),
            keywords = listOf("nerd", "stats", "bitrate", "codec"),
        ),

        // Lyrics
        GlobalSettingItem(
            title = stringResource(R.string.font_family),
            subtitle = stringResource(R.string.font_family_subtitle),
            section = SettingsSection.LYRICS,
            icon = Icons.Rounded.FontDownload,
            queryTarget = stringResource(R.string.font_family),
            keywords = listOf("font", "serif", "sans", "mono", "custom font", "ttf"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.size_scale),
            subtitle = stringResource(R.string.size_and_alignment),
            section = SettingsSection.LYRICS,
            icon = Icons.Rounded.FormatSize,
            queryTarget = stringResource(R.string.size_scale),
            keywords = listOf("scale", "size", "font size", "lyrics size"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.font_weight),
            subtitle = stringResource(R.string.size_and_alignment),
            section = SettingsSection.LYRICS,
            icon = Icons.Rounded.FormatBold,
            queryTarget = stringResource(R.string.font_weight),
            keywords = listOf("weight", "bold", "medium", "black", "regular"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.text_alignment),
            subtitle = stringResource(R.string.size_and_alignment),
            section = SettingsSection.LYRICS,
            icon = Icons.Rounded.FormatAlignCenter,
            queryTarget = stringResource(R.string.text_alignment),
            keywords = listOf("alignment", "align", "left", "center"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.synced_lyrics),
            subtitle = stringResource(R.string.synced_lyrics_subtitle),
            section = SettingsSection.LYRICS,
            icon = Icons.AutoMirrored.Rounded.Notes,
            queryTarget = stringResource(R.string.synced_lyrics),
            keywords = listOf("sync", "karaoke", "timing"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.blur_unfocused_lyrics),
            subtitle = stringResource(R.string.blur_unfocused_lyrics_subtitle),
            section = SettingsSection.LYRICS,
            icon = Icons.Rounded.BlurOn,
            queryTarget = stringResource(R.string.blur_unfocused_lyrics),
            keywords = listOf("blur", "focus"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.lyrics_sources),
            subtitle = stringResource(R.string.synced_lyrics),
            section = SettingsSection.LYRICS,
            icon = Icons.Rounded.Language,
            queryTarget = stringResource(R.string.lyrics_sources),
            keywords = listOf("lrclib", "kugou", "genius", "source", "provider"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.translation_language),
            subtitle = stringResource(R.string.translation_language_subtitle),
            section = SettingsSection.LYRICS,
            icon = Icons.Rounded.Translate,
            queryTarget = stringResource(R.string.translation_language),
            keywords = listOf("translate", "language"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.fullscreen_artwork_lyrics),
            subtitle = stringResource(R.string.synced_lyrics),
            section = SettingsSection.LYRICS,
            icon = Icons.Rounded.Fullscreen,
            queryTarget = stringResource(R.string.fullscreen_artwork_lyrics),
            keywords = listOf("fullscreen", "artwork lyrics", "canvas lyrics"),
        ),

        // Audio
        GlobalSettingItem(
            title = stringResource(R.string.on_wifi),
            subtitle = stringResource(R.string.audio_quality),
            section = SettingsSection.AUDIO,
            icon = Icons.Rounded.Wifi,
            queryTarget = stringResource(R.string.on_wifi),
            keywords = listOf("wifi", "quality", "bitrate", "lossless"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.on_mobile_data),
            subtitle = stringResource(R.string.audio_quality),
            section = SettingsSection.AUDIO,
            icon = Icons.Rounded.SignalCellularAlt,
            queryTarget = stringResource(R.string.on_mobile_data),
            keywords = listOf("cellular", "mobile data", "quality", "bitrate"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.youtube_premium_audio),
            subtitle = stringResource(R.string.youtube_premium_audio_subtitle),
            section = SettingsSection.AUDIO,
            icon = Icons.Rounded.AutoAwesome,
            queryTarget = stringResource(R.string.youtube_premium_audio),
            keywords = listOf("youtube", "premium", "opus", "256", "774", "quality", "streaming"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.dolby_atmos),
            subtitle = stringResource(R.string.dolby_atmos_subtitle),
            section = SettingsSection.AUDIO,
            icon = Icons.Rounded.SurroundSound,
            queryTarget = stringResource(R.string.dolby_atmos),
            keywords = listOf("dolby", "atmos", "spatial", "surround"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.spatial_audio),
            subtitle = stringResource(R.string.spatial_audio_subtitle),
            section = SettingsSection.AUDIO,
            icon = Icons.Rounded.SurroundSound,
            queryTarget = stringResource(R.string.spatial_audio),
            keywords = listOf("spatial", "surround", "3d"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.prefer_music_only),
            subtitle = stringResource(R.string.prefer_music_only_subtitle),
            section = SettingsSection.AUDIO,
            icon = Icons.Rounded.MusicNote,
            queryTarget = stringResource(R.string.prefer_music_only),
            keywords = listOf("music only", "catalogue", "video"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.hide_ai_music),
            subtitle = stringResource(R.string.hide_ai_music_subtitle),
            section = SettingsSection.AUDIO,
            icon = Icons.Rounded.SmartToy,
            queryTarget = stringResource(R.string.hide_ai_music),
            keywords = listOf("ai", "ai music", "hide ai", "artificial", "slop", "filter"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.crossfade),
            subtitle = stringResource(R.string.crossfade_subtitle),
            section = SettingsSection.AUDIO,
            icon = Icons.Rounded.GraphicEq,
            queryTarget = stringResource(R.string.crossfade),
            keywords = listOf("crossfade", "fade", "transition", "overlap"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.automix),
            subtitle = stringResource(R.string.automix_enabled_subtitle),
            section = SettingsSection.AUDIO,
            icon = Icons.Rounded.GraphicEq,
            queryTarget = stringResource(R.string.automix),
            keywords = listOf("automix", "smart fade", "seamless"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.skip_silence),
            subtitle = stringResource(R.string.skip_silence_subtitle),
            section = SettingsSection.AUDIO,
            icon = Icons.Rounded.GraphicEq,
            queryTarget = stringResource(R.string.skip_silence),
            keywords = listOf("skip silence", "gapless"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.equalizer),
            subtitle = stringResource(R.string.equalizer_subtitle),
            section = SettingsSection.AUDIO,
            icon = Icons.Rounded.Tune,
            queryTarget = stringResource(R.string.equalizer),
            keywords = listOf("equalizer", "eq", "bass", "treble"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.source),
            subtitle = stringResource(R.string.sources_subtitle),
            section = SettingsSection.AUDIO,
            icon = Icons.Rounded.Extension,
            queryTarget = stringResource(R.string.source),
            keywords = listOf("source", "piped", "youtube music", "invidious"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.output_precision),
            subtitle = stringResource(R.string.audio_quality),
            section = SettingsSection.AUDIO,
            icon = Icons.Rounded.GraphicEq,
            queryTarget = stringResource(R.string.output_precision),
            keywords = listOf("output pcm", "usb dac", "24-bit", "hi-res"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.loudness_normalization),
            subtitle = stringResource(R.string.loudness_normalization_subtitle),
            section = SettingsSection.AUDIO,
            icon = Icons.Rounded.VolumeUp,
            queryTarget = stringResource(R.string.loudness_normalization),
            keywords = listOf("loudness", "volume", "normalization", "replaygain"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.extra_low_volume),
            subtitle = stringResource(R.string.extra_low_volume_subtitle),
            section = SettingsSection.AUDIO,
            icon = Icons.AutoMirrored.Rounded.VolumeDown,
            queryTarget = stringResource(R.string.extra_low_volume),
            keywords = listOf("extra low volume", "low volume", "more low", "85%", "quiet", "trim", "volume"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.smooth_pause),
            subtitle = stringResource(R.string.smooth_pause_subtitle),
            section = SettingsSection.AUDIO,
            icon = Icons.Rounded.GraphicEq,
            queryTarget = stringResource(R.string.smooth_pause),
            keywords = listOf("smooth pause", "smooth play", "pause", "play", "resume", "fade", "soft"),
        ),

        // Downloads
        GlobalSettingItem(
            title = stringResource(R.string.download_quality),
            subtitle = stringResource(R.string.downloads),
            section = SettingsSection.DOWNLOADS,
            icon = Icons.Rounded.Download,
            queryTarget = stringResource(R.string.download_quality),
            keywords = listOf("download", "quality", "bitrate", "lossless"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.download_format),
            subtitle = stringResource(R.string.download_format_subtitle),
            section = SettingsSection.DOWNLOADS,
            icon = Icons.Rounded.MusicNote,
            queryTarget = stringResource(R.string.download_format),
            keywords = listOf("download format", "m4a", "mp3", "webm", "aac", "opus", "codec"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.download_wifi_only),
            subtitle = stringResource(R.string.downloads),
            section = SettingsSection.DOWNLOADS,
            icon = Icons.Rounded.Wifi,
            queryTarget = stringResource(R.string.download_wifi_only),
            keywords = listOf("download wifi", "cellular", "data"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.save_to_custom_download_location),
            subtitle = stringResource(R.string.save_to_custom_download_location_subtitle),
            section = SettingsSection.DOWNLOADS,
            icon = Icons.Rounded.Folder,
            queryTarget = stringResource(R.string.save_to_custom_download_location),
            keywords = listOf("custom location", "folder", "sd card", "download path"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.download_lyrics_offline),
            subtitle = stringResource(R.string.download_lyrics_offline_subtitle),
            section = SettingsSection.DOWNLOADS,
            icon = Icons.AutoMirrored.Rounded.Notes,
            queryTarget = stringResource(R.string.download_lyrics_offline),
            keywords = listOf("offline lyrics", "lyrics download", "synced"),
        ),

        // Storage
        GlobalSettingItem(
            title = stringResource(R.string.show_cache_folder),
            subtitle = stringResource(R.string.show_cache_folder_subtitle),
            section = SettingsSection.STORAGE,
            icon = Icons.Rounded.Cached,
            queryTarget = stringResource(R.string.show_cache_folder),
            keywords = listOf("cache", "folder", "storage"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.song_cache_limit),
            subtitle = stringResource(R.string.song_cache_limit_subtitle),
            section = SettingsSection.STORAGE,
            icon = Icons.Rounded.Storage,
            queryTarget = stringResource(R.string.song_cache_limit),
            keywords = listOf("cache limit", "megabytes", "unlimited", "gb"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.clear_song_cache),
            subtitle = stringResource(R.string.clear_song_cache_subtitle),
            section = SettingsSection.STORAGE,
            icon = Icons.Rounded.DeleteSweep,
            queryTarget = stringResource(R.string.clear_song_cache),
            keywords = listOf("clear cache", "delete songs"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.clear_image_cache),
            subtitle = stringResource(R.string.clear_image_cache_subtitle),
            section = SettingsSection.STORAGE,
            icon = Icons.Rounded.DeleteSweep,
            queryTarget = stringResource(R.string.clear_image_cache),
            keywords = listOf("clear images", "artwork cache"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.local_music_folder),
            subtitle = stringResource(R.string.local_music),
            section = SettingsSection.LOCAL_MUSIC,
            icon = Icons.Rounded.Folder,
            queryTarget = stringResource(R.string.local_music_folder),
            keywords = listOf("local", "folder", "device audio"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.filter_non_music_audio),
            subtitle = stringResource(R.string.filter_non_music_audio_subtitle),
            section = SettingsSection.LOCAL_MUSIC,
            icon = Icons.Rounded.FilterAlt,
            queryTarget = stringResource(R.string.filter_non_music_audio),
            keywords = listOf("filter", "ringtones", "voice notes"),
        ),

        // Your Data
        GlobalSettingItem(
            title = stringResource(R.string.replay),
            subtitle = stringResource(R.string.replay_subtitle),
            section = SettingsSection.YOUR_DATA,
            icon = Icons.Rounded.BarChart,
            queryTarget = stringResource(R.string.replay),
            keywords = listOf("replay", "stats", "insights", "analytics", "year"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.work_out_genres),
            subtitle = stringResource(R.string.your_data),
            section = SettingsSection.YOUR_DATA,
            icon = Icons.Rounded.LocalOffer,
            queryTarget = stringResource(R.string.work_out_genres),
            keywords = listOf("genres", "replay"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.dont_repeat_songs),
            subtitle = stringResource(R.string.dont_repeat_songs_subtitle),
            section = SettingsSection.YOUR_DATA,
            icon = Icons.Rounded.History,
            queryTarget = stringResource(R.string.dont_repeat_songs),
            keywords = listOf("repeat", "suggestions", "history"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.drive_backup_title),
            subtitle = stringResource(R.string.drive_backup_row_subtitle),
            section = SettingsSection.DRIVE_BACKUP,
            icon = Icons.Rounded.BarChart,
            queryTarget = stringResource(R.string.drive_backup_title),
            keywords = listOf("google", "drive", "backup", "cloud", "sync", "identity", "devices"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.export_data),
            subtitle = stringResource(R.string.export_data_subtitle),
            section = SettingsSection.YOUR_DATA,
            icon = Icons.Rounded.FileUpload,
            queryTarget = stringResource(R.string.export_data),
            keywords = listOf("export", "backup", "json", "save"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.import_data),
            subtitle = stringResource(R.string.import_data_subtitle),
            section = SettingsSection.YOUR_DATA,
            icon = Icons.Rounded.FileDownload,
            queryTarget = stringResource(R.string.import_data),
            keywords = listOf("import", "restore", "backup", "json"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.sync_identity_card),
            subtitle = stringResource(R.string.sync_identity_card_subtitle),
            section = SettingsSection.YOUR_DATA,
            icon = Icons.Rounded.Badge,
            queryTarget = stringResource(R.string.sync_identity_card),
            keywords = listOf("identity", "wave", "profile", "you", "downloads", "chordplay"),
        ),

        // Support & Extra
        GlobalSettingItem(
            title = stringResource(R.string.check_for_updates),
            subtitle = stringResource(R.string.miscellaneous),
            section = SettingsSection.ABOUT,
            icon = Icons.Rounded.Update,
            queryTarget = stringResource(R.string.check_for_updates),
            keywords = listOf("update", "version", "check", "download"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.community_hub),
            subtitle = stringResource(R.string.community_hub_subtitle),
            section = SettingsSection.SUPPORT,
            icon = Icons.Rounded.Favorite,
            queryTarget = stringResource(R.string.community_hub),
            keywords = listOf("chordplay message", "message", "community", "extra", "support"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.reddit_community),
            subtitle = stringResource(R.string.reddit_community_subtitle),
            section = SettingsSection.SUPPORT,
            icon = Icons.Rounded.Favorite,
            queryTarget = stringResource(R.string.reddit_community),
            keywords = listOf("reddit", "community", "social", "r/chordplay"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.github_repository),
            subtitle = "github.com/code4nigel/ChordPlay",
            section = SettingsSection.SUPPORT,
            icon = Icons.Rounded.OpenInNew,
            queryTarget = stringResource(R.string.github_repository),
            keywords = listOf("github", "source", "issues", "bugs", "repo", "chordplay"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.latest_releases),
            subtitle = stringResource(R.string.latest_releases_subtitle),
            section = SettingsSection.ABOUT,
            icon = Icons.Rounded.Info,
            queryTarget = stringResource(R.string.latest_releases),
            keywords = listOf("releases", "apk", "changelog"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.developer_profile),
            subtitle = "github.com/code4nigel",
            section = SettingsSection.SUPPORT,
            icon = Icons.Rounded.Person,
            queryTarget = stringResource(R.string.developer_profile),
            keywords = listOf("developer", "profile", "author", "shivanshu yadav", "shivanshu", "nigel", "code4nigel"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.replay_welcome_setup),
            subtitle = stringResource(R.string.replay_welcome_setup_subtitle),
            section = SettingsSection.SUPPORT,
            icon = Icons.Rounded.AutoAwesome,
            queryTarget = stringResource(R.string.replay_welcome_setup),
            keywords = listOf("welcome", "setup", "onboarding", "chordplay pass", "wizard", "extra"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.open_source_licenses),
            subtitle = stringResource(R.string.open_source_licenses_subtitle),
            section = SettingsSection.ABOUT,
            icon = Icons.Rounded.Info,
            queryTarget = stringResource(R.string.open_source_licenses),
            keywords = listOf("licenses", "open source", "credits", "notices", "third-party", "gpl", "upstream", "bitchord", "about"),
        ),

        // Integrations
        GlobalSettingItem(
            title = stringResource(R.string.account_integrations),
            subtitle = stringResource(R.string.default_youtube_profile),
            section = SettingsSection.INTEGRATIONS,
            icon = Icons.Rounded.SwitchAccount,
            queryTarget = stringResource(R.string.account_integrations),
            keywords = listOf("google", "youtube", "profile", "channel", "account", "sign in"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.spotify),
            subtitle = stringResource(R.string.account_integrations),
            section = SettingsSection.INTEGRATIONS,
            icon = Icons.Rounded.Link,
            queryTarget = stringResource(R.string.spotify),
            keywords = listOf("spotify", "canvas", "spdc", "connect"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.discord_rich_presence),
            subtitle = stringResource(R.string.account_integrations),
            section = SettingsSection.INTEGRATIONS,
            icon = Icons.Rounded.Cloud,
            queryTarget = "Discord",
            keywords = listOf("discord", "rpc", "presence", "rich presence"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.listen_together),
            subtitle = stringResource(R.string.listen_together_subtitle),
            section = SettingsSection.INTEGRATIONS,
            icon = Icons.Rounded.Groups,
            queryTarget = stringResource(R.string.listen_together),
            keywords = listOf("listen together", "party", "room", "share", "friends"),
        ),
        GlobalSettingItem(
            title = "ListenBrainz",
            subtitle = stringResource(R.string.scrobbling),
            section = SettingsSection.INTEGRATIONS,
            icon = Icons.Rounded.Cloud,
            queryTarget = "ListenBrainz",
            keywords = listOf("listenbrainz", "scrobble", "token"),
        ),
        GlobalSettingItem(
            title = "Last.fm",
            subtitle = stringResource(R.string.scrobbling),
            section = SettingsSection.INTEGRATIONS,
            icon = Icons.Rounded.History,
            queryTarget = "Last.fm",
            keywords = listOf("last.fm", "lastfm", "scrobble", "now playing"),
        ),
        GlobalSettingItem(
            title = stringResource(R.string.scrobble_timing),
            subtitle = stringResource(R.string.scrobble_delay_subtitle),
            section = SettingsSection.INTEGRATIONS,
            icon = Icons.Rounded.Tune,
            queryTarget = stringResource(R.string.scrobble_timing),
            keywords = listOf("scrobble timing", "delay", "seconds", "duration"),
        ),
    )
}

/**
 * Modern, clean category row: circular icon badge + title + optional trailing value.
 */
@Composable
private fun CleanCategoryRow(
    section: SettingsSection,
    value: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = section.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Text(
            text = stringResource(section.titleRes),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (!value.isNullOrBlank()) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(6.dp))
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.size(14.dp),
        )
    }
}

/**
 * ChordPlay Settings colophon: Reddit & GitHub badges on the left alongside
 * ChordPlay branding, version, and maintainer credit, followed underneath by
 * the frosted update-check pill and ChordPlay's animated wave emblem.
 */
@Composable
private fun SettingsColophon(
    version: String,
    onShowUpdate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val update by AppUpdateChecker.available.collectAsStateWithLifecycle()
    var checking by remember { mutableStateOf(false) }
    var lastResult by remember { mutableStateOf<AppUpdateChecker.CheckResult?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val onTriggerUpdateCheck: () -> Unit = {
        if (!checking) {
            if (update != null) {
                onShowUpdate()
            } else {
                checking = true
                scope.launch {
                    val started = System.currentTimeMillis()
                    val result = AppUpdateChecker.check()
                    val remaining = MIN_CHECK_SPIN_MS - (System.currentTimeMillis() - started)
                    if (remaining > 0) delay(remaining)
                    checking = false
                    lastResult = result
                    if (result == AppUpdateChecker.CheckResult.UPDATE) {
                        onShowUpdate()
                    }
                }
            }
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.reddit.com/r/ChordPlay/")))
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    RedditIconBadge(size = 38.dp)
                }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/code4nigel/ChordPlay")))
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    GitHubIconBadge(size = 38.dp)
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "ChordPlay",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "v$version",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                        )
                    }
                }

                Text(
                    text = "by Shivanshu (code4nigel)",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        val buttonShape = RoundedCornerShape(50)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .padding(top = 18.dp)
                .lightweightLiquidGlass(
                    shape = buttonShape,
                    fallbackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                )
                .clickable(enabled = !checking, onClick = onTriggerUpdateCheck)
                .animateContentSize(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                    alignment = Alignment.Center,
                )
                .padding(horizontal = 22.dp, vertical = 11.dp),
        ) {
            Text(
                text = when {
                    checking -> stringResource(R.string.checking_updates)
                    update != null -> stringResource(R.string.update_ready, update?.version.orEmpty())
                    lastResult == AppUpdateChecker.CheckResult.UP_TO_DATE ->
                        stringResource(R.string.up_to_date, BuildConfig.VERSION_NAME)
                    lastResult == AppUpdateChecker.CheckResult.NO_RELEASES ->
                        stringResource(R.string.no_releases_yet)
                    lastResult == AppUpdateChecker.CheckResult.FAILED ->
                        stringResource(R.string.update_check_failed)
                    else -> stringResource(R.string.check_for_updates)
                },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        ChordPlayWaveUpdateMark(
            checking = checking,
            size = 46.dp,
            waveWidth = 136.dp,
            modifier = Modifier
                .padding(top = 14.dp)
                .clip(RoundedCornerShape(50))
                .clickable(enabled = !checking, onClick = onTriggerUpdateCheck)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}
