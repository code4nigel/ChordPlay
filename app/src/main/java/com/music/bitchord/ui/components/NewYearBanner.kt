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

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.R
import java.time.LocalDate

/**
 * Celebratory New Year welcome banner shown once per year (Jan 1 – Jan 3).
 *
 * Thanks the listener for being part of ChordPlay over the past year and offers
 * a one-tap switch to the featured Mirrorball Glint app icon (while unlocking
 * all 4 New Year styles under Settings -> Support & Community -> App Icon).
 */
@Composable
fun NewYearBanner(
    onAccept: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val year = remember { LocalDate.now().year }
    val shape = RoundedCornerShape(22.dp)
    val goldAccent = Color(0xFFFBBF24)
    val champagne = Color(0xFFFDE68A)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(elevation = 16.dp, shape = shape, ambientColor = goldAccent.copy(alpha = 0.25f))
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xF01C1226),
                        Color(0xF214101A),
                        Color(0xF21E1520),
                    ),
                ),
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        champagne.copy(alpha = 0.55f),
                        goldAccent.copy(alpha = 0.28f),
                        Color(0xFFF472B6).copy(alpha = 0.35f),
                    ),
                ),
                shape = shape,
            )
            .padding(16.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.dp, champagne.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_app_icon_preview_new_year_mirrorball),
                        contentDescription = "Mirrorball Glint New Year Icon",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(52.dp),
                    )
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Happy New Year, $year! ✨",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                        ),
                        color = champagne,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "Thank you for being with us last year and helping make ChordPlay a blast!",
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 17.sp),
                        color = Color.White.copy(alpha = 0.84f),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Text(
                text = "Tap Let's Go to switch to the Mirrorball Glint icon — plus 3 more limited-edition styles are now unlocked in Settings → Support & Community → App Icon.",
                style = MaterialTheme.typography.labelSmall.copy(lineHeight = 16.sp),
                color = Color.White.copy(alpha = 0.65f),
            )

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Dismiss",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                        color = Color.White.copy(alpha = 0.72f),
                    )
                }

                Spacer(Modifier.width(8.dp))

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(goldAccent, champagne),
                            ),
                        )
                        .clickable(onClick = onAccept)
                        .padding(horizontal = 20.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Let's Go",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFF1A1205),
                    )
                }
            }
        }
    }
}
