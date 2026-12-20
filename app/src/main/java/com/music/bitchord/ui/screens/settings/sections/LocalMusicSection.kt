/*
 * Copyright (C) 2026 Shivanshu (code4nigel) <https://github.com/code4nigel/ChordPlay>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.music.bitchord.ui.screens.settings.sections

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.LocalMediaRepository
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.screens.RowDivider
import com.music.bitchord.ui.screens.SettingsGroup
import com.music.bitchord.ui.screens.SettingsRow
import com.music.bitchord.ui.screens.SettingsSearchEmpty
import com.music.bitchord.ui.screens.SettingsSubPageHeader
import com.music.bitchord.ui.screens.matchesSearch

@Composable
internal fun LocalMusicSection(
    onBack: () -> Unit,
    contentPadding: PaddingValues,
    initialSearchQuery: String,
) {
    val context = LocalContext.current
    val useAllFolders by AppSettings.localMusicUseAllFolders.collectAsStateWithLifecycle()
    val selectedFolders by AppSettings.localMusicSelectedFolders.collectAsStateWithLifecycle()
    val customSafUris by AppSettings.localMusicCustomSafUris.collectAsStateWithLifecycle()
    val filter by AppSettings.filterNonMusicAudio.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasStoragePermission by remember(context) { mutableStateOf(LocalMediaRepository.hasStoragePermission(context)) }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasStoragePermission = LocalMediaRepository.hasStoragePermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var query by remember(initialSearchQuery) { mutableStateOf(initialSearchQuery) }
    var discoveredFolders by remember { mutableStateOf<List<LocalMediaRepository.DiscoveredAudioFolder>>(emptyList()) }

    LaunchedEffect(hasStoragePermission, filter) {
        discoveredFolders = if (hasStoragePermission) {
            LocalMediaRepository.discoverAudioFolders(context)
        } else {
            emptyList()
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            val uriString = uri.toString()
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            AppSettings.addLocalMusicCustomSafUri(uriString)
        }
    }

    fun removeCustomFolder(uriString: String) {
        AppSettings.removeLocalMusicCustomSafUri(uriString)
        val downloadLocationUri = AppSettings.customDownloadLocationUri.value
        if (downloadLocationUri != uriString) {
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    Uri.parse(uriString),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
        }
    }

    val allTitle = stringResource(R.string.use_all_audio_folders)
    val allSubtitle = stringResource(R.string.use_all_audio_folders_subtitle)
    val addFolderTitle = stringResource(R.string.add_custom_folder)
    val addFolderSubtitle = stringResource(R.string.add_custom_folder_subtitle)
    val removeLabel = stringResource(R.string.remove_folder)
    val filterTitle = stringResource(R.string.filter_non_music_audio)
    val filterSubtitle = stringResource(R.string.filter_non_music_audio_subtitle)
    val customFolderTag = stringResource(R.string.custom_folder_badge)

    val matchingDiscovered = remember(discoveredFolders, query) {
        discoveredFolders.filter { folder ->
            matchesSearch(query, folder.label, folder.path, "device audio folder")
        }
    }
    val matchingCustom = remember(customSafUris, query, customFolderTag) {
        customSafUris.sorted().filter { uri ->
            val label = LocalMediaRepository.selectedFolderLabel(uri) ?: uri
            matchesSearch(query, label, uri, customFolderTag, "custom folder")
        }
    }

    val showAll = matchesSearch(query, allTitle, allSubtitle, "device audio")
    val showAddFolder = matchesSearch(query, addFolderTitle, addFolderSubtitle, "folder")
    val showFilter = matchesSearch(query, filterTitle, filterSubtitle)
    val showDiscoveredChecklist = !useAllFolders && matchingDiscovered.isNotEmpty()
    val showCustomChecklist = matchingCustom.isNotEmpty()
    val showEmptyHint = !useAllFolders && query.isBlank() && discoveredFolders.isEmpty() && customSafUris.isEmpty()

    val scrollState = rememberScrollState()
    Column(Modifier.fillMaxSize().verticalScroll(scrollState).padding(contentPadding)) {
        SettingsSubPageHeader(
            title = stringResource(R.string.local_music),
            onBack = onBack,
            searchQuery = query,
            onSearchQueryChange = { query = it },
            scrollState = scrollState,
        )
        if (!showAll && !showAddFolder && !showFilter && !showDiscoveredChecklist && !showCustomChecklist && !showEmptyHint) {
            SettingsSearchEmpty(query)
        } else {
            SettingsGroup {
                if (showAll) {
                    SettingsRow(
                        icon = Icons.Rounded.LibraryMusic,
                        title = allTitle,
                        subtitle = allSubtitle,
                        trailing = {
                            IosSwitch(
                                checked = useAllFolders,
                                onCheckedChange = AppSettings::setLocalMusicUseAllFolders,
                                modifier = Modifier.semantics { contentDescription = allTitle },
                            )
                        },
                        onClick = { AppSettings.setLocalMusicUseAllFolders(!useAllFolders) },
                    )
                }
                if (showAddFolder) {
                    if (showAll) RowDivider()
                    SettingsRow(
                        icon = Icons.Rounded.Add,
                        title = addFolderTitle,
                        subtitle = addFolderSubtitle,
                        onClick = { picker.launch(null) },
                    )
                }
                if (showFilter) {
                    if (showAll || showAddFolder) RowDivider()
                    SettingsRow(
                        icon = Icons.Rounded.FilterAlt,
                        title = filterTitle,
                        subtitle = filterSubtitle,
                        trailing = {
                            IosSwitch(
                                checked = filter,
                                onCheckedChange = AppSettings::setFilterNonMusicAudio,
                                modifier = Modifier.semantics { contentDescription = filterTitle },
                            )
                        },
                        onClick = { AppSettings.setFilterNonMusicAudio(!filter) },
                    )
                }
            }

            if (showDiscoveredChecklist || showCustomChecklist || showEmptyHint) {
                Text(
                    text = stringResource(R.string.selected_audio_folders),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 8.dp),
                )
                SettingsGroup {
                    var emittedAny = false
                    if (showDiscoveredChecklist) {
                        matchingDiscovered.forEach { folder ->
                            if (emittedAny) RowDivider()
                            emittedAny = true
                            val normKey = LocalMediaRepository.normalizeFolderPath(folder.path)
                            val checked = normKey in selectedFolders || folder.path in selectedFolders
                            val countText = pluralStringResource(
                                id = R.plurals.folder_track_count,
                                count = folder.trackCount,
                                folder.trackCount,
                            )
                            val displayPath = folder.path.removePrefix("/storage/emulated/0/")
                            FolderChecklistRow(
                                title = folder.label,
                                subtitle = "$displayPath · $countText",
                                checked = checked,
                                onToggle = { next ->
                                    AppSettings.toggleLocalMusicFolder(normKey, next)
                                },
                                onRemove = null,
                                removeLabel = removeLabel,
                            )
                        }
                    }
                    if (showCustomChecklist) {
                        matchingCustom.forEach { uriString ->
                            if (emittedAny) RowDivider()
                            emittedAny = true
                            val label = LocalMediaRepository.selectedFolderLabel(uriString)
                                ?: Uri.parse(uriString).lastPathSegment
                                ?: uriString
                            val checked = uriString in selectedFolders
                            FolderChecklistRow(
                                title = label,
                                subtitle = customFolderTag,
                                checked = checked,
                                onToggle = { next ->
                                    AppSettings.toggleLocalMusicFolder(uriString, next)
                                },
                                onRemove = { removeCustomFolder(uriString) },
                                removeLabel = removeLabel,
                            )
                        }
                    }
                    if (showEmptyHint) {
                        SettingsRow(
                            icon = Icons.Rounded.Folder,
                            title = stringResource(R.string.no_folders_selected),
                            subtitle = stringResource(R.string.no_folders_selected_subtitle),
                            onClick = { picker.launch(null) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderChecklistRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
    onRemove: (() -> Unit)?,
    removeLabel: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(!checked) }
            .padding(start = 8.dp, end = if (onRemove != null) 4.dp else 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onToggle,
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            imageVector = Icons.Rounded.Folder,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onRemove != null) {
            IconButton(onClick = onRemove) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = removeLabel,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
