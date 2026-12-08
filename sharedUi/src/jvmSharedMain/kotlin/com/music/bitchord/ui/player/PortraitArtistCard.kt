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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.ArtistPage
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.normalizedArtistName
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.portrait_about_artist
import com.music.bitchord.sharedui.resources.portrait_follow
import com.music.bitchord.sharedui.resources.portrait_following
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private const val ARTIST_CACHE_LIMIT = 24
private val ARTIST_HERO_HEIGHT = 172.dp

private data class CachedArtistCard(
    val browseId: String,
    val page: ArtistPage,
)

private object PortraitArtistCardCache {
    private val entries = object : LinkedHashMap<String, CachedArtistCard>(ARTIST_CACHE_LIMIT, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedArtistCard>?): Boolean =
            size > ARTIST_CACHE_LIMIT
    }

    @Synchronized
    fun get(key: String): CachedArtistCard? = entries[key]

    @Synchronized
    fun put(key: String, data: CachedArtistCard) {
        entries[key] = data
    }
}

/**
 * Spotify-style hero "About the artist" card displayed below [PortraitSongInfoCard] in the
 * scrollable resting portrait player.
 */
@Composable
internal fun PortraitArtistCard(
    song: Song,
    signedIn: Boolean,
    palette: MeshPalette,
    hazeState: HazeState?,
    onOpenArtist: (browseId: String?, name: String) -> Unit,
    interactive: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val credits = remember(song.artist, song.artists, song.artistId) {
        artistCredits(song.artist, song.artists, song.artistId)
    }
    val primaryCredit = credits.firstOrNull()
    val artistName = remember(primaryCredit, song.artist) {
        primaryCredit?.name?.ifBlank { null } ?: song.artist.trim()
    }
    if (artistName.isBlank()) return

    val cacheKey = remember(primaryCredit, artistName) {
        primaryCredit?.browseId ?: normalizedArtistName(artistName)
    }
    val cached = remember(cacheKey) { PortraitArtistCardCache.get(cacheKey) }
    var loading by remember(cacheKey) { mutableStateOf(cached == null) }
    val artistData by produceState<CachedArtistCard?>(initialValue = cached, cacheKey) {
        if (value != null) {
            loading = false
            return@produceState
        }
        loading = true
        val resolvedId = primaryCredit?.browseId
            ?: YtMusicRepository.findArtistPageId(artistName).getOrNull()
        val page = resolvedId?.let { id ->
            YtMusicRepository.artistPage(id).getOrNull()
        }
        if (resolvedId != null && page != null) {
            val loaded = CachedArtistCard(browseId = resolvedId, page = page)
            PortraitArtistCardCache.put(cacheKey, loaded)
            value = loaded
        }
        loading = false
    }

    val page = artistData?.page
    val resolvedBrowseId = artistData?.browseId ?: primaryCredit?.browseId
    val displayName = page?.name?.ifBlank { null } ?: artistName
    val statsLine = page?.monthlyListenerCount?.ifBlank { null }
        ?: page?.subscriberCountText?.ifBlank { null }
    val bio = page?.description?.takeIf { it.isNotBlank() }

    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val accents = rememberLiftedArtworkAccents(palette)
    val reduceDynamicBlur by PlayerSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val (tintedBase, surfaceModifier) = rememberPortraitCardSurface(
        accents = accents,
        hazeState = hazeState,
        reduceDynamicBlur = reduceDynamicBlur,
    )

    val serverSubscription = page?.subscription
    var subscribedOverride by remember(cacheKey, serverSubscription?.subscribed) {
        mutableStateOf<Boolean?>(null)
    }
    var subscribeBusy by remember(cacheKey) { mutableStateOf(false) }
    val isSubscribed = subscribedOverride ?: serverSubscription?.subscribed == true

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(surfaceModifier)
            .clickable(
                enabled = interactive,
                role = Role.Button,
                onClick = {
                    haptics.play(Haptic.Tap)
                    onOpenArtist(resolvedBrowseId, displayName)
                },
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(ARTIST_HERO_HEIGHT)
                .background(
                    Brush.linearGradient(
                        listOf(
                            accents.primary.copy(alpha = 0.28f),
                            tintedBase.copy(alpha = 0.92f),
                        ),
                    ),
                ),
        ) {
            val heroUrl = page?.thumbnailUrl
            if (heroUrl != null) {
                AsyncImage(
                    model = heroUrl,
                    contentDescription = displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.24f),
                    modifier = Modifier
                        .size(56.dp)
                        .align(Alignment.Center),
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.24f),
                                Color.Transparent,
                                tintedBase.copy(alpha = 0.56f),
                            ),
                        ),
                    ),
            )

            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(14.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.46f))
                    .border(0.6.dp, Color.White.copy(alpha = 0.20f), CircleShape)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = stringResource(Res.string.portrait_about_artist),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = Color.White.copy(alpha = 0.96f),
                    maxLines = 1,
                )
            }

            if (loading && heroUrl == null) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(14.dp)
                        .size(18.dp),
                    color = Color.White.copy(alpha = 0.72f),
                    strokeWidth = 2.dp,
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!statsLine.isNullOrBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = statsLine,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (signedIn && serverSubscription != null) {
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .clip(CircleShape)
                            .background(
                                if (isSubscribed) {
                                    Color.White.copy(alpha = 0.14f)
                                } else {
                                    Color.White
                                },
                            )
                            .then(
                                if (isSubscribed) {
                                    Modifier.border(0.8.dp, Color.White.copy(alpha = 0.34f), CircleShape)
                                } else {
                                    Modifier
                                },
                            )
                            .clickable(
                                enabled = interactive && !subscribeBusy,
                                role = Role.Button,
                                onClick = {
                                    val target = !isSubscribed
                                    haptics.play(if (target) Haptic.ToggleOn else Haptic.ToggleOff)
                                    subscribedOverride = target
                                    subscribeBusy = true
                                    scope.launch {
                                        val res = YtMusicRepository.setSubscribed(
                                            channelId = serverSubscription.channelId,
                                            subscribed = target,
                                        )
                                        if (res.isFailure) {
                                            subscribedOverride = !target
                                        }
                                        subscribeBusy = false
                                    }
                                },
                            )
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(
                                if (isSubscribed) Res.string.portrait_following else Res.string.portrait_follow,
                            ),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = if (isSubscribed) Color.White else Color.Black,
                            maxLines = 1,
                        )
                    }
                }
            }

            if (!bio.isNullOrBlank()) {
                Text(
                    text = bio,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                    ),
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
