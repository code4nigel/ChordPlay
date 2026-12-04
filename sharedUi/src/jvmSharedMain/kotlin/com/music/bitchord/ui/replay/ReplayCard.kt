package com.music.bitchord.ui.replay

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.default_replay_holder
import com.music.bitchord.sharedui.resources.ic_logo
import com.music.bitchord.sharedui.resources.member_since
import com.music.bitchord.sharedui.resources.your_listening_experience
import com.music.bitchord.ui.components.SmoothCornerShape
import com.music.bitchord.ui.components.press3D
import com.music.bitchord.ui.player.MeshGradientBackground
import com.music.bitchord.ui.player.PlayerPlatform
import com.music.bitchord.ui.player.rememberArtworkColors
import com.music.bitchord.ui.player.rememberLiftedArtworkAccents
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import java.util.Locale

/**
 * Formats [this] into word-level Title Case (first letter of each word capitalized, rest lowercase)
 * for clean ChordPlay card headers and stat labels.
 */
fun String.toWordTitleCase(locale: Locale = Locale.getDefault()): String {
    if (isEmpty()) return this
    val result = StringBuilder(length)
    var startOfWord = true
    var index = 0
    while (index < length) {
        val codePoint = Character.codePointAt(this, index)
        val charCount = Character.charCount(codePoint)
        if (Character.isWhitespace(codePoint)) {
            result.appendCodePoint(codePoint)
            startOfWord = true
        } else {
            val slice = substring(index, index + charCount)
            result.append(
                if (startOfWord) slice.replaceFirstChar { ch -> ch.titlecase(locale) }
                else slice.lowercase(locale),
            )
            startOfWord = false
        }
        index += charCount
    }
    return result.toString()
}

/**
 * One Replay headline fact rendered in ChordPlay's frosted glass card grammar.
 *
 * Keeps the 85.6 × 54mm card proportions (`1.586:1`) and personal footer (`holder` +
 * `MEMBER SINCE`), while adopting ChordPlay's `24.dp` smooth corners, OKLCH-lifted
 * artwork aura, top-lit specular glass rim, frosted logo medallion, and `press3D`
 * tactile spring feedback.
 */
@Composable
fun ReplayCreditCard(
    label: String,
    value: String,
    detail: String?,
    artworkUrl: String?,
    /** Whose card it is. Empty falls back to the localized listener label. */
    holder: String,
    /** `MM/YY`, or null when there is nothing to date it from. */
    memberSince: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = Locale.getDefault()
    val palette = rememberArtworkColors(artworkUrl)
    val accents = rememberLiftedArtworkAccents(palette)
    val reduceAnimation by PlayerPlatform.host.settings.reduceAnimation.collectAsStateWithLifecycle()

    Box(
        modifier = modifier
            .aspectRatio(CARD_RATIO)
            .press3D(enabled = !reduceAnimation)
            .shadow(
                elevation = 16.dp,
                shape = CardShape,
                clip = false,
                ambientColor = accents.primary.copy(alpha = 0.24f),
                spotColor = accents.primary.copy(alpha = 0.34f),
            )
            .clip(CardShape)
            .clickable(onClick = onClick),
    ) {
        MeshGradientBackground(
            palette = palette,
            trackKey = artworkUrl ?: label,
            blurRadius = 34.dp,
            animated = false,
        )

        // Subtle OKLCH artwork nebula + top-lit frosted glass sheen + legibility scrim
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accents.secondary.copy(alpha = 0.22f),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 0.88f, size.height * 0.16f),
                            radius = size.width * 0.62f,
                        ),
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accents.primary.copy(alpha = 0.14f),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 0.16f, size.height * 0.62f),
                            radius = size.width * 0.58f,
                        ),
                    )
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color.White.copy(alpha = 0.14f),
                            0.36f to Color.Transparent,
                        ),
                    )
                }
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.14f),
                        0.50f to Color.Black.copy(alpha = 0.28f),
                        1.0f to Color.Black.copy(alpha = 0.58f),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(Res.string.your_listening_experience).toWordTitleCase(locale),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.15.sp,
                        lineHeight = 16.sp,
                        shadow = SoftContrastShadow,
                    ),
                    color = Color.White.copy(alpha = 0.88f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.verticalGradient(
                                0f to Color.White.copy(alpha = 0.20f),
                                1f to Color.White.copy(alpha = 0.08f),
                            ),
                        )
                        .border(
                            width = 0.75.dp,
                            brush = Brush.verticalGradient(
                                0f to Color.White.copy(alpha = 0.36f),
                                1f to accents.primary.copy(alpha = 0.22f),
                            ),
                            shape = CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_logo),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = 28.sp,
                    lineHeight = 32.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                    fontFeatureSettings = "tnum",
                    brush = PolishedInk,
                    shadow = SoftContrastShadow,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label.toWordTitleCase(locale),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.2.sp,
                    shadow = SoftContrastShadow,
                ),
                color = accents.filament.copy(alpha = 0.90f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(Modifier.weight(0.8f))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(
                        Brush.horizontalGradient(
                            0.0f to Color.White.copy(alpha = 0.18f),
                            0.65f to Color.White.copy(alpha = 0.09f),
                            1.0f to Color.Transparent,
                        ),
                    ),
            )
            Spacer(Modifier.height(9.dp))

            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = holder.ifBlank { stringResource(Res.string.default_replay_holder) }
                            .uppercase(locale),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.1.sp,
                            brush = PolishedInk,
                            shadow = SoftContrastShadow,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (detail != null) {
                        Spacer(Modifier.height(1.dp))
                        Text(
                            text = detail,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 0.1.sp,
                            ),
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (memberSince != null) {
                    Spacer(Modifier.width(10.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = stringResource(Res.string.member_since).uppercase(locale),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 7.5.sp,
                                lineHeight = 8.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.9.sp,
                            ),
                            color = Color.White.copy(alpha = 0.62f),
                            textAlign = TextAlign.End,
                        )
                        Spacer(Modifier.height(1.dp))
                        Text(
                            text = memberSince,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.9.sp,
                                fontFeatureSettings = "tnum",
                                brush = PolishedInk,
                                shadow = SoftContrastShadow,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // Specular frosted glass rim around the perimeter
        Box(
            Modifier
                .fillMaxSize()
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        0.0f to Color.White.copy(alpha = 0.34f),
                        0.45f to Color.White.copy(alpha = 0.10f),
                        1.0f to accents.primary.copy(alpha = 0.26f),
                    ),
                    shape = CardShape,
                ),
        )
    }
}

/**
 * A rank badge. Number one is the accent; the rest are quiet, because a chart
 * where every position shouts has no first place.
 */
@Composable
fun RankBadge(rank: Int, accent: Color, modifier: Modifier = Modifier) {
    Text(
        text = rank.toString(),
        style = if (rank == 1) {
            MaterialTheme.typography.titleLarge
        } else {
            MaterialTheme.typography.titleMedium
        },
        fontWeight = FontWeight.W800,
        color = if (rank == 1) accent else Color.White.copy(alpha = 0.45f),
        modifier = modifier.width(28.dp),
    )
}

/**
 * A stand-in cover for a row that has no artwork — a genre, which is a word
 * rather than a release. Its initial on a colour derived from the word itself,
 * so the same genre is the same colour every time the page is opened.
 */
@Composable
fun InitialTile(text: String, size: Dp, shape: Shape) {
    val hue = (text.hashCode().toFloat() % 360f + 360f) % 360f
    val color = Color.hsl(hue, 0.55f, 0.45f)
    Box(
        Modifier
            .size(size)
            .clip(shape)
            .background(Brush.linearGradient(listOf(color, color.copy(alpha = 0.55f)))),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text.take(1).uppercase(Locale.ROOT),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.W800,
            color = Color.White,
        )
    }
}

/** Bright, pearlescent ink for primary numbers and cardholder identity. */
private val PolishedInk = Brush.verticalGradient(
    listOf(Color(0xFFFFFFFF), Color(0xFFF6F7FB), Color(0xFFDCE0EC)),
)

/** Soft contrast lift so text remains WCAG AA legible over bright artwork meshes. */
private val SoftContrastShadow = Shadow(
    color = Color(0x66000000),
    offset = Offset(0f, 1.5f),
    blurRadius = 6f,
)

private val CardShape = SmoothCornerShape(24.dp)

/** 85.6mm × 54mm, which is what makes the shape read as a card. */
private const val CARD_RATIO = 1.586f
