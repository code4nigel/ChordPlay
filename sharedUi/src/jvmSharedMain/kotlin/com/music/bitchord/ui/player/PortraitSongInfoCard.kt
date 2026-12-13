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
package com.music.bitchord.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.SongInfo
import com.music.bitchord.data.SongInfoRepository
import com.music.bitchord.data.compactCount
import com.music.bitchord.data.model.Song
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.portrait_song_info
import com.music.bitchord.sharedui.resources.portrait_song_info_album
import com.music.bitchord.sharedui.resources.portrait_song_info_comments
import com.music.bitchord.sharedui.resources.portrait_song_info_error
import com.music.bitchord.sharedui.resources.portrait_song_info_likes
import com.music.bitchord.sharedui.resources.portrait_song_info_release_date
import com.music.bitchord.sharedui.resources.portrait_song_info_unavailable
import com.music.bitchord.sharedui.resources.portrait_song_info_views
import com.music.bitchord.sharedui.resources.retry
import com.music.bitchord.ui.components.optimizedHazeEffect
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import com.music.bitchord.ui.components.cluelessFrostedAcrylic
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import dev.chrisbanes.haze.HazeState
import org.jetbrains.compose.resources.stringResource

internal val PORTRAIT_CARD_SHAPE = RoundedCornerShape(26.dp)
private const val SONG_INFO_CACHE_LIMIT = 32

private object PortraitSongInfoCache {
    private val entries = object : LinkedHashMap<String, SongInfo>(SONG_INFO_CACHE_LIMIT, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SongInfo>?): Boolean =
            size > SONG_INFO_CACHE_LIMIT
    }

    @Synchronized
    fun get(videoId: String): SongInfo? = entries[videoId]

    @Synchronized
    fun put(videoId: String, info: SongInfo) {
        entries[videoId] = info
    }
}

/**
 * Shared frosted-glass card decoration matching [PlayAlongCard] for resting portrait player cards.
 */
@Composable
internal fun rememberPortraitCardSurface(
    accents: ChordPlayLiftedAccents,
    hazeState: HazeState?,
    reduceDynamicBlur: Boolean,
    shape: Shape = PORTRAIT_CARD_SHAPE,
): Pair<Color, Modifier> {
    val isClueless = PlayerSettings.appDesignStyle.collectAsStateWithLifecycle().value.isClueless
    val tintedBase = remember(accents.primary) {
        lerpColor(Color(0xFF14161E), accents.primary, 0.14f)
    }
    val surfaceGradient = remember(accents.primary, accents.secondary, tintedBase) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.12f),
                accents.primary.copy(alpha = 0.08f),
                tintedBase.copy(alpha = 0.22f),
            ),
        )
    }
    val opaque = reduceDynamicBlur || hazeState == null
    val rimBrush = remember(accents.primary, accents.secondary, opaque) {
        Brush.verticalGradient(
            listOf(
                if (opaque) accents.primary.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.34f),
                accents.secondary.copy(alpha = 0.12f),
                Color.White.copy(alpha = 0.08f),
            ),
        )
    }
    val modifier = when {
        isClueless -> {
            val hazePart = if (!reduceDynamicBlur && hazeState != null) {
                val frost = remember(tintedBase) {
                    HazeStyle(
                        backgroundColor = tintedBase,
                        tints = listOf(HazeTint(tintedBase.copy(alpha = 0.12f))),
                        blurRadius = 32.dp,
                        noiseFactor = 0f,
                        fallbackTint = HazeTint(tintedBase),
                    )
                }
                Modifier
                    .clip(shape)
                    .optimizedHazeEffect(state = hazeState, style = frost)
            } else {
                Modifier
            }
            hazePart.cluelessFrostedAcrylic(
                shape = shape,
                causticColor = accents.primary,
                reduceDynamicBlur = reduceDynamicBlur,
                isElevated = false,
                darkTheme = true,
                fallbackContainerColor = tintedBase,
                fallbackBorderColor = accents.primary.copy(alpha = 0.30f),
            )
        }
        reduceDynamicBlur || hazeState == null -> {
            Modifier
                .clip(shape)
                .background(tintedBase.copy(alpha = 0.90f), shape)
                .background(surfaceGradient, shape)
                .border(0.9.dp, rimBrush, shape)
        }
        else -> {
            val frost = remember(tintedBase) {
                HazeStyle(
                    backgroundColor = tintedBase,
                    tints = listOf(HazeTint(tintedBase.copy(alpha = 0.14f))),
                    blurRadius = 32.dp,
                    noiseFactor = 0f,
                    fallbackTint = HazeTint(tintedBase),
                )
            }
            Modifier
                .clip(shape)
                .optimizedHazeEffect(state = hazeState, style = frost)
                .background(surfaceGradient, shape)
                .border(1.dp, rimBrush, shape)
        }
    }
    return tintedBase to modifier
}

/**
 * Frosted-glass Song Info card displayed below [PlayAlongCard] in the resting portrait player.
 */
@Composable
internal fun PortraitSongInfoCard(
    song: Song,
    palette: MeshPalette,
    hazeState: HazeState?,
    onOpenAlbum: (String) -> Unit,
    interactive: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    val accents = rememberLiftedArtworkAccents(palette)
    val reduceDynamicBlur by PlayerSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val (_, surfaceModifier) = rememberPortraitCardSurface(
        accents = accents,
        hazeState = hazeState,
        reduceDynamicBlur = reduceDynamicBlur,
    )

    var retryNonce by remember(song.videoId) { mutableIntStateOf(0) }
    val cached = remember(song.videoId) { PortraitSongInfoCache.get(song.videoId) }
    val info by produceState<SongInfo?>(initialValue = cached, song.videoId, retryNonce) {
        if (retryNonce > 0 || value == null) {
            if (retryNonce > 0) value = null
            val loaded = SongInfoRepository.load(song)
            if (!loaded.failed) {
                PortraitSongInfoCache.put(song.videoId, loaded)
            }
            value = loaded
        }
    }

    val unavailable = stringResource(Res.string.portrait_song_info_unavailable)
    val albumValue = info?.album ?: song.albumName
    val albumClickable = interactive && song.albumId != null && !albumValue.isNullOrBlank()
    val statRows: List<Triple<String, String?, (() -> Unit)?>> = listOf(
        Triple(
            stringResource(Res.string.portrait_song_info_album),
            albumValue ?: unavailable.takeIf { info != null },
            song.albumId?.takeIf { albumClickable }?.let { id ->
                {
                    haptics.play(Haptic.Tap)
                    onOpenAlbum(id)
                }
            },
        ),
        Triple(
            stringResource(Res.string.portrait_song_info_release_date),
            (info?.releaseDate ?: info?.releaseYear) ?: unavailable.takeIf { info != null },
            null,
        ),
        Triple(
            stringResource(Res.string.portrait_song_info_views),
            info?.views?.let(::compactCount) ?: unavailable.takeIf { info != null },
            null,
        ),
        Triple(
            stringResource(Res.string.portrait_song_info_likes),
            info?.likes ?: unavailable.takeIf { info != null },
            null,
        ),
        Triple(
            stringResource(Res.string.portrait_song_info_comments),
            info?.comments ?: unavailable.takeIf { info != null },
            null,
        ),
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(surfaceModifier)
            .padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                tint = accents.highlight,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = stringResource(Res.string.portrait_song_info),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 17.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.1.sp,
                ),
                color = Color.White.copy(alpha = 0.96f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.height(12.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Color.White.copy(alpha = 0.06f))
                .border(0.6.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(18.dp)),
        ) {
            statRows.forEachIndexed { index, (label, value, onClick) ->
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        thickness = 0.5.dp,
                        color = Color.White.copy(alpha = 0.09f),
                    )
                }
                PortraitSongInfoStatRow(
                    label = label,
                    value = value,
                    onClick = onClick,
                )
            }
        }

        if (info?.failed == true) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(Res.string.portrait_song_info_error),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.weight(1f).padding(end = 10.dp),
                )
                Row(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 36.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .border(0.6.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                        .clickable(enabled = interactive, role = Role.Button) {
                            haptics.play(Haptic.Tap)
                            retryNonce++
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = stringResource(Res.string.retry),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                    )
                }
            }
        }
    }
}

@Composable
private fun PortraitSongInfoStatRow(
    label: String,
    value: String?,
    onClick: (() -> Unit)?,
) {
    val rowMod = if (onClick != null) {
        Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 46.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    } else {
        Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 42.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    }
    Row(
        modifier = rowMod,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
            color = Color.White.copy(alpha = 0.66f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(12.dp))
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterEnd,
        ) {
            if (value == null) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    color = Color.White.copy(alpha = 0.55f),
                    strokeWidth = 1.75.dp,
                )
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End,
                ) {
                    Text(
                        text = value,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = Color.White.copy(alpha = 0.94f),
                        textAlign = TextAlign.End,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (onClick != null) {
                        Spacer(Modifier.width(2.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.65f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}
