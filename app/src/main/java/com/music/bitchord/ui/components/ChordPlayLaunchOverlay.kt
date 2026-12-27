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
package com.music.bitchord.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.launch.ChordPlayLaunchTimings
import com.music.bitchord.ui.launch.LaunchRevealState
import com.music.bitchord.ui.theme.LocalSeasonalTheme
import com.music.bitchord.ui.theme.SeasonalTheme

private val FALLBACK_LOGO_SIZE = 108.dp

/**
 * Fallback launch reveal for Android versions prior to 12 (where Android 12+ native
 * [com.music.bitchord.ui.launch.ChordPlayLaunchIris] splash exit listeners do not apply)
 * or when Reduced Motion is active: performs a calm ~180 ms pure opacity crossfade into
 * Home without any scaling or iris expansion, then signals [LaunchRevealState.markIrisSettled].
 */
@Composable
fun ChordPlayLaunchOverlay(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val alphaAnim = remember { Animatable(1f) }
    val appIconVariant by AppSettings.appIcon.collectAsStateWithLifecycle()
    val isWinterTheme = LocalSeasonalTheme.current == SeasonalTheme.WINTER

    LaunchedEffect(Unit) {
        alphaAnim.animateTo(
            targetValue = 0f,
            animationSpec = tween(
                durationMillis = ChordPlayLaunchTimings.REDUCED_FADE_MS.toInt(),
                easing = FastOutSlowInEasing,
            ),
        )
        LaunchRevealState.markIrisSettled()
        onFinished()
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val a = alphaAnim.value.coerceIn(0f, 1f)
            if (a > 0f) {
                drawRect(Color.Black.copy(alpha = a))
            }
        }
        Image(
            painter = painterResource(appIconVariant.inAppDrawableRes(isWinterTheme)),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(FALLBACK_LOGO_SIZE)
                .clip(CircleShape)
                .graphicsLayer {
                    alpha = alphaAnim.value.coerceIn(0f, 1f)
                },
        )
    }
}
