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
package com.music.bitchord.ui.components

import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import kotlinx.coroutines.delay
import com.music.bitchord.data.settings.LibrarySort
import com.music.bitchord.ui.screens.LibrarySortMenu
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.SurfaceStyle
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import java.util.concurrent.ConcurrentHashMap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import com.music.bitchord.ui.PlaylistPickerMembershipState
import com.music.bitchord.data.spotify.LocalPlaylistStore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.data.model.PlaylistPrivacy
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UserPlaylist
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.ui.components.thumbnailBorder
import com.music.bitchord.ui.icons.BitChordIcons
import java.util.Locale

private val UserPlaylist.id: String get() = playlistId

private fun UserPlaylist.isPinned(pinned: List<String>): Boolean =
    id in pinned || browseId in pinned || "VL$id" in pinned || (id.removePrefix("VL") in pinned)

/**
 * Where a track goes: one of the account's playlists, or a new one.
 *
 * Supports multi-selection with explicit Done action:
 * - Playlists already containing the song are initially checked.
 * - Tapping an already-present playlist unchecks it (marks for removal).
 * - Tapping an unchecked playlist checks it (marks for addition).
 * - Clicking Done executes both additions and removals.
 */
@Composable
internal fun PlaylistPickerSheet(
    playlists: List<UserPlaylist>,
    loading: Boolean,
    onAdd: (List<UserPlaylist>) -> Unit,
    onCreate: (String, PlaylistPrivacy) -> Unit,
    modifier: Modifier = Modifier,
    song: Song? = null,
    startCreating: Boolean = false,
    pinnedPlaylists: List<String> = emptyList(),
    onDismiss: (() -> Unit)? = null,
    onCommit: ((toAdd: List<UserPlaylist>, toRemove: List<UserPlaylist>) -> Unit)? = null,
    collectionTitle: String? = null,
    collectionSubtitle: String? = null,
    collectionArtworkUrl: String? = null,
    collectionSongs: List<Song> = emptyList(),
    excludePlaylistId: String? = null,
    membership: PlaylistPickerMembershipState = PlaylistPickerMembershipState(),
    isSignedIn: Boolean = true,
    onCreateLocal: ((String) -> Unit)? = null,
) {
    val chordplayPlaylistIds by AppSettings.chordplayPlaylistIds.collectAsStateWithLifecycle()
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val liquidGlass = rememberEffectiveSurfaceStyle() != SurfaceStyle.SOLID
    val glassSupported = true
    val haptics = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var creating by remember { mutableStateOf(startCreating) }
    var playlistSearchQuery by remember { mutableStateOf("") }
    var sortOrder by remember { mutableStateOf(LibrarySort.DEFAULT) }
    var sortMenuOpen by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val localPlaylists by LocalPlaylistStore.playlists.collectAsStateWithLifecycle()
    val localMembership = remember(song?.videoId, localPlaylists) {
        localPlaylists.filter { playlist -> playlist.songs.any { it.videoId == song?.videoId } }
            .mapTo(hashSetOf()) { it.id }
    }
    val initiallyPresent = remember(playlists, localMembership, membership.present, song?.videoId) {
        if (song == null) emptySet()
        else playlists.mapNotNullTo(hashSetOf()) { playlist ->
            val id = playlist.playlistId.removePrefix("VL")
            val localId = id.removePrefix("local:playlist:")
            playlist.playlistId.takeIf { localId in localMembership || id in membership.present }
        }
    }
    val isCheckingMembership = membership.checking && membership.present.isEmpty()
    var userSelection by remember(song?.videoId, collectionTitle) { mutableStateOf(emptyMap<String, Boolean>()) }
    val selected = remember(playlists, userSelection, initiallyPresent) {
        playlists.mapNotNullTo(hashSetOf()) { playlist ->
            val id = playlist.playlistId
            id.takeIf { userSelection[id] ?: (id in initiallyPresent) }
        }
    }

    val isLocalOnlyTarget = song?.isLocalOnly == true ||
        (collectionSongs.isNotEmpty() && collectionSongs.all { it.isLocalOnly })

    val cleanExclude = excludePlaylistId?.removePrefix("VL")?.removePrefix("local:playlist:")
    val filteredByExclusion = remember(playlists, excludePlaylistId) {
        if (excludePlaylistId.isNullOrBlank()) playlists
        else playlists.filterNot { pl ->
            val pid = pl.playlistId.removePrefix("VL").removePrefix("local:playlist:")
            pid == cleanExclude || pl.playlistId == excludePlaylistId || pl.browseId == excludePlaylistId
        }
    }

    val compatiblePlaylists = remember(filteredByExclusion, isLocalOnlyTarget, localPlaylists) {
        if (!isLocalOnlyTarget) {
            filteredByExclusion
        } else {
            val localIds = localPlaylists.mapTo(hashSetOf()) { it.id }
            filteredByExclusion.filter { pl ->
                val rawId = pl.playlistId.removePrefix("VL").removePrefix("local:playlist:")
                pl.playlistId.startsWith("local:playlist:") || rawId in localIds
            }
        }
    }

    val displayedPlaylists = remember(compatiblePlaylists, playlistSearchQuery) {
        if (playlistSearchQuery.isBlank()) compatiblePlaylists
        else compatiblePlaylists.filter { it.title.contains(playlistSearchQuery, ignoreCase = true) }
    }

    val sortedPlaylists = remember(displayedPlaylists, pinnedPlaylists, sortOrder, initiallyPresent) {
        val inPlaylistComparator = compareByDescending<UserPlaylist> {
            it.playlistId in initiallyPresent
        }
        val pinnedComparator = compareByDescending<UserPlaylist> {
            it.id in pinnedPlaylists || it.isPinned(pinnedPlaylists)
        }
        when (sortOrder) {
            LibrarySort.TITLE_ASC -> displayedPlaylists.sortedWith(
                pinnedComparator.thenBy { it.title.lowercase(Locale.getDefault()) }
            )
            LibrarySort.TITLE_DESC -> displayedPlaylists.sortedWith(
                pinnedComparator.thenByDescending { it.title.lowercase(Locale.getDefault()) }
            )
            LibrarySort.DATE_NEWEST, LibrarySort.DATE_OLDEST -> {
                val (local, cloud) = displayedPlaylists.partition { it.playlistId.startsWith("local:playlist:") }
                val byDate = if (sortOrder == LibrarySort.DATE_NEWEST) {
                    local + cloud
                } else {
                    local.asReversed() + cloud.asReversed()
                }
                byDate.sortedWith(pinnedComparator)
            }
            LibrarySort.DEFAULT,
            LibrarySort.RECENTLY_PLAYED,
            LibrarySort.MOST_PLAYED,
            LibrarySort.RECENTLY_MODIFIED -> displayedPlaylists.sortedWith(
                inPlaylistComparator.then(pinnedComparator)
            )
        }
    }

    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    val toAdd = remember(playlists, selected, initiallyPresent) {
        playlists.filter { it.playlistId in selected && it.playlistId !in initiallyPresent }
    }
    val toRemove = remember(playlists, selected, initiallyPresent) {
        playlists.filter { it.playlistId !in selected && it.playlistId in initiallyPresent }
    }
    val hasChanges = toAdd.isNotEmpty() || toRemove.isNotEmpty()

    val commitAction: () -> Unit = {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        if (onCommit != null) {
            onCommit(toAdd, toRemove)
        } else {
            onAdd(toAdd)
        }
    }

    val doneContainerColor = MaterialTheme.colorScheme.primary
    val doneContentColor = if (doneContainerColor.luminance() > 0.5f) Color.Black else Color.White

    // Consume all unconsumed vertical/horizontal scroll and fling deltas so
    // scrolling the playlist list never propagates down to NowPlaying's sheet.
    val blockParentScroll = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset = available

            override suspend fun onPostFling(
                consumed: Velocity,
                available: Velocity,
            ): Velocity = available
        }
    }
    val sheetModifier = modifier.nestedScroll(blockParentScroll)

    if (creating) {
        NewPlaylistForm(
            onBack = if (startCreating) null else ({ creating = false }),
            onCreate = onCreate,
            onDismiss = onDismiss,
            isLocalOnly = isLocalOnlyTarget,
            isSignedIn = isSignedIn,
            onCreateLocal = onCreateLocal,
            modifier = sheetModifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)),
        )
        return
    }

    if (isLandscape) {
        Row(
            modifier = sheetModifier
                .fillMaxWidth()
                .heightIn(max = 310.dp)
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Left Pane (Track / Search / Done)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Track Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (song != null) {
                            AsyncImage(
                                model = song.artworkAt(ROW_ART_PX),
                                contentDescription = null,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .thumbnailBorder(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                ExplicitSongTitle(
                                    song = song,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Text(
                                    text = song.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        } else if (collectionTitle != null) {
                            AsyncImage(
                                model = collectionArtworkUrl.artworkAt(ROW_ART_PX),
                                contentDescription = null,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .thumbnailBorder(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = collectionTitle,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val countText = if (collectionSongs.isNotEmpty()) {
                                    pluralStringResource(R.plurals.song_count_plural, collectionSongs.size, collectionSongs.size)
                                } else {
                                    collectionSubtitle.orEmpty()
                                }
                                if (countText.isNotBlank()) {
                                    Text(
                                        text = countText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = stringResource(R.string.your_playlists).uppercase(Locale.getDefault()),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Action row: + Button & Search Bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // Circular +
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .then(
                                    if (liquidGlass && glassSupported) {
                                        Modifier.lightweightLiquidGlass(
                                            shape = CircleShape,
                                            fallbackColor = MaterialTheme.colorScheme.primary.copy(alpha = if (reduceDynamicBlur) 0.28f else 0.16f),
                                        )
                                    } else {
                                        Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = if (reduceDynamicBlur) 0.28f else 0.16f))
                                    }
                                )
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    creating = true
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.new_playlist),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        // Search
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clip(CircleShape)
                                .then(
                                    if (liquidGlass && glassSupported) {
                                        Modifier.lightweightLiquidGlass(
                                            shape = CircleShape,
                                            fallbackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (reduceDynamicBlur) 0.88f else 0.55f),
                                        )
                                    } else {
                                        Modifier.background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (reduceDynamicBlur) 0.88f else 0.55f))
                                    }
                                )
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                if (playlistSearchQuery.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.search_playlists),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                BasicTextField(
                                    value = playlistSearchQuery,
                                    onValueChange = { playlistSearchQuery = it },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(
                                        onSearch = {
                                            focusManager.clearFocus()
                                            keyboardController?.hide()
                                        },
                                    ),
                                    textStyle = MaterialTheme.typography.bodySmall.copy(
                                        color = MaterialTheme.colorScheme.onSurface,
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            if (playlistSearchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { playlistSearchQuery = "" },
                                    modifier = Modifier.size(20.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.clear_search),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Centered Done Button (no tick icon)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Button(
                        onClick = commitAction,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = doneContainerColor,
                            contentColor = doneContentColor,
                        ),
                        elevation = ButtonDefaults.buttonElevation(
                            defaultElevation = 4.dp,
                            pressedElevation = 2.dp,
                        ),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 0.dp),
                        modifier = Modifier
                            .widthIn(min = 128.dp, max = 200.dp)
                            .height(42.dp),
                    ) {
                        Text(
                            text = when {
                                hasChanges && toAdd.isNotEmpty() && toRemove.isNotEmpty() ->
                                    "${stringResource(R.string.done)} (+${toAdd.size}, -${toRemove.size})"
                                hasChanges && toAdd.isNotEmpty() ->
                                    "${stringResource(R.string.done)} (+${toAdd.size})"
                                hasChanges && toRemove.isNotEmpty() ->
                                    "${stringResource(R.string.done)} (-${toRemove.size})"
                                else -> stringResource(R.string.done)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            // Vertical Divider between columns
            Box(
                modifier = Modifier
                    .width(0.5.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
            )

            // Right Pane: Header + Full-height LazyColumn of Playlists
            Column(
                modifier = Modifier
                    .weight(1.3f)
                    .fillMaxHeight(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.your_playlists).uppercase(Locale.getDefault()),
                            style = MaterialTheme.typography.labelSmall.copy(
                                letterSpacing = 1.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.primary,
                        )
                        if (isCheckingMembership && song != null && collectionTitle == null) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(12.dp),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // Circular Sort Button + Menu
                        val isSorted = sortOrder != LibrarySort.DEFAULT
                        Box {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isSorted) MaterialTheme.colorScheme.primary.copy(alpha = if (reduceDynamicBlur) 0.35f else 0.22f)
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (reduceDynamicBlur) 0.88f else 0.55f),
                                    )
                                    .clickable {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        sortMenuOpen = true
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Sort,
                                    contentDescription = "Sort (${sortOrder.label})",
                                    tint = if (isSorted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            LibrarySortMenu(
                                expanded = sortMenuOpen,
                                selected = sortOrder,
                                onSelect = { option ->
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    sortOrder = option
                                },
                                onDismiss = { sortMenuOpen = false },
                            )
                        }

                        // Close button
                        if (onDismiss != null) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (reduceDynamicBlur) 0.90f else 0.65f))
                                    .clickable(onClick = onDismiss),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.close),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                )

                if (playlists.isNotEmpty() && sortedPlaylists.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.size(28.dp),
                            )
                            Text(
                                text = stringResource(R.string.no_results),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    ) {
                        items(sortedPlaylists, key = { it.playlistId }) { playlist ->
                            val isTicked = playlist.playlistId in selected
                            val wasPresent = playlist.playlistId in initiallyPresent
                            val isChordplay = playlist.playlistId in chordplayPlaylistIds
                            val isPinned = playlist.isPinned(pinnedPlaylists)
                            PlaylistRow(
                                playlist = playlist,
                                selected = isTicked,
                                wasInitiallyThere = wasPresent,
                                isChordPlayPlaylist = isChordplay,
                                isPinned = isPinned,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    userSelection = userSelection + (playlist.playlistId to !isTicked)
                                },
                            )
                        }
                    }
                }
            }
        }
    } else {
        Column(
            modifier = sheetModifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)),
        ) {
            // Track Header or Sheet Header with Circular Cross button at top right
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (song != null) {
                    AsyncImage(
                        model = song.artworkAt(ROW_ART_PX),
                        contentDescription = null,
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .thumbnailBorder(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        ExplicitSongTitle(
                            song = song,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = song.artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else if (collectionTitle != null) {
                    AsyncImage(
                        model = collectionArtworkUrl.artworkAt(ROW_ART_PX),
                        contentDescription = null,
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .thumbnailBorder(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = collectionTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val countText = if (collectionSongs.isNotEmpty()) {
                            pluralStringResource(R.plurals.song_count_plural, collectionSongs.size, collectionSongs.size)
                        } else {
                            collectionSubtitle.orEmpty()
                        }
                        if (countText.isNotBlank()) {
                            Text(
                                text = countText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                } else {
                    Text(
                        text = stringResource(R.string.your_playlists).uppercase(Locale.getDefault()),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp,
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f),
                    )
                }

                if (onDismiss != null) {
                    Spacer(Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .then(
                                if (liquidGlass && glassSupported) {
                                    Modifier.lightweightLiquidGlass(
                                        shape = CircleShape,
                                        fallbackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (reduceDynamicBlur) 0.90f else 0.65f),
                                    )
                                } else {
                                    Modifier.background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (reduceDynamicBlur) 0.90f else 0.65f))
                                }
                            )
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.close),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 22.dp, end = 20.dp, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(
                        if (collectionTitle != null) R.string.add_to_other_playlist
                        else if (song != null) R.string.add_to_playlist
                        else R.string.your_playlists,
                    ).uppercase(Locale.getDefault()),
                    style = MaterialTheme.typography.labelSmall.copy(
                        letterSpacing = 1.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = MaterialTheme.colorScheme.primary,
                )
                if (isCheckingMembership && song != null && collectionTitle == null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(12.dp),
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = stringResource(R.string.checking),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            // Action Bar Row: Circular '+' Button | Pill Search Bar | Circular Sort Icon Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Left: Circular + Button (matches playlist add song round button)
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .then(
                            if (liquidGlass && glassSupported) {
                                Modifier.lightweightLiquidGlass(
                                    shape = CircleShape,
                                    fallbackColor = MaterialTheme.colorScheme.primary.copy(alpha = if (reduceDynamicBlur) 0.28f else 0.16f),
                                )
                            } else {
                                Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = if (reduceDynamicBlur) 0.28f else 0.16f))
                            }
                        )
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            creating = true
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.new_playlist),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                }

                // Center: Pill-Shaped Search Bar
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(CircleShape)
                        .then(
                            if (liquidGlass && glassSupported) {
                                Modifier.lightweightLiquidGlass(
                                    shape = CircleShape,
                                    fallbackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (reduceDynamicBlur) 0.88f else 0.55f),
                                )
                            } else {
                                Modifier.background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (reduceDynamicBlur) 0.88f else 0.55f))
                            }
                        )
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (playlistSearchQuery.isEmpty()) {
                            Text(
                                text = stringResource(R.string.search_playlists),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = playlistSearchQuery,
                            onValueChange = { playlistSearchQuery = it },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                },
                            ),
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (playlistSearchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { playlistSearchQuery = "" },
                            modifier = Modifier.size(22.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.clear_search),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }

                // Right: Circular Sort / Filter Icon Button + Menu
                val isSorted = sortOrder != LibrarySort.DEFAULT
                Box {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .then(
                                if (liquidGlass && glassSupported) {
                                    Modifier.lightweightLiquidGlass(
                                        shape = CircleShape,
                                        fallbackColor = if (isSorted) MaterialTheme.colorScheme.primary.copy(alpha = if (reduceDynamicBlur) 0.35f else 0.22f)
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (reduceDynamicBlur) 0.88f else 0.55f),
                                    )
                                } else {
                                    Modifier.background(
                                        if (isSorted) MaterialTheme.colorScheme.primary.copy(alpha = if (reduceDynamicBlur) 0.35f else 0.22f)
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (reduceDynamicBlur) 0.88f else 0.55f),
                                    )
                                }
                            )
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                sortMenuOpen = true
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = "Sort (${sortOrder.label})",
                            tint = if (isSorted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    LibrarySortMenu(
                        expanded = sortMenuOpen,
                        selected = sortOrder,
                        onSelect = { option ->
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            sortOrder = option
                        },
                        onDismiss = { sortMenuOpen = false },
                    )
                }
            }

            when {
                loading && playlists.isEmpty() -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(26.dp),
                    )
                }

                playlists.isEmpty() -> Text(
                    text = stringResource(R.string.no_playlists_yet),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 18.dp),
                )

                else -> {
                    Spacer(Modifier.height(4.dp))

                    val density = LocalDensity.current
                    var capturedListHeight by remember(configuration.screenHeightDp) { mutableStateOf(0.dp) }
                    val stableListMinHeight = maxOf(200.dp, capturedListHeight)

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .heightIn(min = stableListMinHeight)
                            .onSizeChanged { size ->
                                if (playlistSearchQuery.isBlank() && size.height > 0) {
                                    val measured = with(density) { size.height.toDp() }
                                    if (measured > capturedListHeight) {
                                        capturedListHeight = measured
                                    }
                                }
                            },
                    ) {
                        if (sortedPlaylists.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .padding(horizontal = 24.dp)
                                    .padding(bottom = 72.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                        modifier = Modifier.size(28.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.no_results),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                state = listState,
                                contentPadding = PaddingValues(bottom = 84.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                items(sortedPlaylists, key = { it.playlistId }) { playlist ->
                                    val isTicked = playlist.playlistId in selected
                                    val wasPresent = playlist.playlistId in initiallyPresent
                                    val isChordplay = playlist.playlistId in chordplayPlaylistIds
                                    val isPinned = playlist.isPinned(pinnedPlaylists)
                                    PlaylistRow(
                                        playlist = playlist,
                                        selected = isTicked,
                                        wasInitiallyThere = wasPresent,
                                        isChordPlayPlaylist = isChordplay,
                                        isPinned = isPinned,
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            userSelection = userSelection + (playlist.playlistId to !isTicked)
                                        },
                                    )
                                }
                            }
                        }

                        // Centered Floating Pill Done Button (no solid bottom bar behind it)
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Button(
                                onClick = commitAction,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = doneContainerColor,
                                    contentColor = doneContentColor,
                                ),
                                elevation = ButtonDefaults.buttonElevation(
                                    defaultElevation = 6.dp,
                                    pressedElevation = 2.dp,
                                ),
                                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .height(44.dp)
                                    .widthIn(min = 128.dp, max = 200.dp)
                                    .animateContentSize(
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessLow,
                                        ),
                                    ),
                            ) {
                                Text(
                                    text = when {
                                        hasChanges && toAdd.isNotEmpty() && toRemove.isNotEmpty() ->
                                            "${stringResource(R.string.done)} (+${toAdd.size}, -${toRemove.size})"
                                        hasChanges && toAdd.isNotEmpty() ->
                                            "${stringResource(R.string.done)} (+${toAdd.size})"
                                        hasChanges && toRemove.isNotEmpty() ->
                                            "${stringResource(R.string.done)} (-${toRemove.size})"
                                        else -> stringResource(R.string.done)
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistRow(
    playlist: UserPlaylist,
    selected: Boolean,
    wasInitiallyThere: Boolean,
    isChordPlayPlaylist: Boolean = false,
    isPinned: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = playlist.thumbnailUrl.artworkAt(ROW_ART_PX),
            contentDescription = null,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .thumbnailBorder(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = playlist.title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (isPinned) {
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = "Pinned",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                }
                if (isChordPlayPlaylist) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "ChordPlay",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            if (playlist.subtitle.isNotBlank()) {
                Text(
                    text = playlist.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        when {
            selected && wasInitiallyThere -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0xFF34C759).copy(alpha = 0.16f))
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = Color(0xFF34C759),
                        modifier = Modifier.size(12.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.in_playlist),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF34C759),
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.width(8.dp))
            }
            !selected && wasInitiallyThere -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.error.copy(alpha = 0.16f))
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RemoveCircleOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(12.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.will_remove),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.width(8.dp))
            }
            selected && !wasInitiallyThere -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(12.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.will_add),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.width(8.dp))
            }
        }
        Icon(
            imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
internal fun NewPlaylistForm(
    onBack: (() -> Unit)?,
    onCreate: (String, PlaylistPrivacy) -> Unit,
    modifier: Modifier = Modifier,
    onDismiss: (() -> Unit)? = null,
    title: String? = null,
    isLocalOnly: Boolean = false,
    isSignedIn: Boolean = true,
    onCreateLocal: ((String) -> Unit)? = null,
    additionalOptions: @Composable () -> Unit = {},
) {
    var name by remember { mutableStateOf("") }
    var privacy by remember { mutableStateOf(PlaylistPrivacy.PRIVATE) }
    var createLocal by remember(isLocalOnly, isSignedIn, onCreateLocal) {
        mutableStateOf((isLocalOnly || !isSignedIn) && onCreateLocal != null)
    }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val liquidGlass = rememberEffectiveSurfaceStyle() != SurfaceStyle.SOLID
    val glassSupported = true

    // The form exists to be typed into; opening it with the keyboard already
    // up saves the tap that would otherwise always follow.
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    val submit: () -> Unit = {
        if (name.isNotBlank()) {
            focusManager.clearFocus()
            if (createLocal && onCreateLocal != null) {
                onCreateLocal(name)
            } else {
                onCreate(name, privacy)
            }
        }
    }

    Column(
        modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = if (onBack != null) 16.dp else 22.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            onBack?.let {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                        .clickable(onClick = it),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = title ?: stringResource(R.string.new_playlist),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = stringResource(
                        if (createLocal) R.string.saved_on_device else R.string.saved_to_youtube_music_account,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    minLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (onDismiss != null) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .then(
                            if (liquidGlass && glassSupported) {
                                Modifier.lightweightLiquidGlass(
                                    shape = CircleShape,
                                    fallbackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                )
                            } else {
                                Modifier
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                                    .border(0.5.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                            }
                        )
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.close),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 16.dp)
                .clip(RoundedCornerShape(14.dp))
                .then(
                    if (liquidGlass && glassSupported) {
                        Modifier.lightweightLiquidGlass(
                            shape = RoundedCornerShape(14.dp),
                            fallbackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        )
                    } else {
                        Modifier
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                    }
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                if (name.isEmpty()) {
                    Text(
                        text = stringResource(R.string.playlist_name),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    )
                }
                BasicTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onBackground,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                )
            }
            if (name.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable { name = "" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.clear_name),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        if ((!isLocalOnly && isSignedIn) || onCreateLocal == null) {
            Text(
                text = stringResource(R.string.who_can_see_it).uppercase(Locale.getDefault()),
                style = MaterialTheme.typography.labelSmall.copy(
                    letterSpacing = 1.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 22.dp, top = 4.dp, bottom = 8.dp),
            )
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PlaylistPrivacy.entries.forEach { option ->
                    PrivacyPill(
                        icon = option.icon,
                        label = option.label,
                        selected = !createLocal && option == privacy,
                        onClick = {
                            createLocal = false
                            privacy = option
                        },
                    )
                }
                if (onCreateLocal != null) {
                    PrivacyPill(
                        icon = Icons.Rounded.Smartphone,
                        label = stringResource(R.string.playlist_type_local),
                        selected = createLocal,
                        onClick = { createLocal = true },
                    )
                }
            }
        }

        additionalOptions()
        Spacer(Modifier.height(24.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp),
            contentAlignment = Alignment.Center,
        ) {
            Button(
                onClick = submit,
                enabled = name.isNotBlank(),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp),
                modifier = Modifier
                    .height(46.dp)
                    .widthIn(min = 180.dp, max = 280.dp),
            ) {
                Text(
                    text = stringResource(R.string.create_playlist),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Spacer(Modifier.height(28.dp))
    }
}

/**
 * The rename panel of [BrowseActionsSheet], which swaps itself out for this
 * rather than opening a dialog over itself — same reason the create form lives
 * inside [PlaylistPickerSheet].
 */
@Composable
internal fun RenamePlaylistForm(
    playlist: UserPlaylist,
    onBack: () -> Unit,
    onRename: (String) -> Unit,
    modifier: Modifier = Modifier,
    onDismiss: (() -> Unit)? = null,
) {
    var name by remember { mutableStateOf(playlist.title) }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val liquidGlass = rememberEffectiveSurfaceStyle() != SurfaceStyle.SOLID
    val glassSupported = true

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    val submit: () -> Unit = {
        if (name.isNotBlank()) {
            focusManager.clearFocus()
            onRename(name)
        }
    }

    // The form opens with the keyboard already up, which on a bottom sheet
    // would otherwise sit over the button the form exists to reach.
    Column(
        modifier
            .fillMaxWidth()
            .imePadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.rename_playlist),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            if (onDismiss != null) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .then(
                            if (liquidGlass && glassSupported) {
                                Modifier.lightweightLiquidGlass(
                                    shape = CircleShape,
                                    fallbackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                )
                            } else {
                                Modifier
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                                    .border(0.5.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                            }
                        )
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.close),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 16.dp)
                .clip(RoundedCornerShape(14.dp))
                .then(
                    if (liquidGlass && glassSupported) {
                        Modifier.lightweightLiquidGlass(
                            shape = RoundedCornerShape(14.dp),
                            fallbackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        )
                    } else {
                        Modifier
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                    }
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onBackground,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester),
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp),
            contentAlignment = Alignment.Center,
        ) {
            Button(
                onClick = submit,
                enabled = name.isNotBlank() && name != playlist.title,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp),
                modifier = Modifier
                    .height(46.dp)
                    .widthIn(min = 180.dp, max = 280.dp),
            ) {
                Text(
                    text = stringResource(R.string.save_name),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Spacer(Modifier.height(28.dp))
    }
}

/**
 * The glyph that says what a visibility actually means — a padlock, a shared
 * link, a globe. Three words that all sound like degrees of the same thing
 * read much faster as three different shapes.
 */
private val PlaylistPrivacy.icon: ImageVector
    get() = when (this) {
        PlaylistPrivacy.PRIVATE -> Icons.Rounded.Lock
        PlaylistPrivacy.UNLISTED -> Icons.Rounded.Link
        PlaylistPrivacy.PUBLIC -> Icons.Rounded.Public
    }

/** The search filters' pill, carrying an icon ahead of its label. */
@Composable
private fun PrivacyPill(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val content = if (selected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val pillBackground = if (selected) {
        MaterialTheme.colorScheme.primary
    } else if (isDark) {
        Color.White.copy(alpha = 0.10f)
    } else {
        Color.Black.copy(alpha = 0.06f)
    }
    val pillBorder = remember(selected, isDark) {
        if (selected) {
            Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
        } else if (isDark) {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.24f),
                    Color.White.copy(alpha = 0.08f),
                ),
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.65f),
                    Color.Black.copy(alpha = 0.10f),
                ),
            )
        }
    }
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(pillBackground, CircleShape)
            .border(0.75.dp, pillBorder, CircleShape)
            .clickable(onClick = onClick)
            .padding(start = 14.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
