package com.music.bitchord.ui.components.glassv3

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.components.backdrop.backdrops.layerBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.rememberLayerBackdrop

@Composable
private fun SlateTealStudioBackdrop(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.background(
            Brush.verticalGradient(
                0.0f to Color(0xFF0C1A22),
                0.38f to Color(0xFF283E46),
                0.76f to Color(0xFF63767A),
                1.0f to Color(0xFF7B8E90),
            ),
        ),
    )
}

@Composable
private fun SilverSlateStudioBackdrop(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.background(
            Brush.linearGradient(
                colors = listOf(
                    Color(0xFF566368),
                    Color(0xFF6C7A7E),
                    Color(0xFF839194),
                    Color(0xFF4C595E),
                ),
            ),
        ),
    )
}

@Composable
private fun DiagonalStreakMotionBackdrop(modifier: Modifier = Modifier) {
    Canvas(
        modifier = modifier
            .background(
                Brush.verticalGradient(
                    0.0f to Color(0xFF8D9C98),
                    0.48f to Color(0xFF6D7B77),
                    0.78f to Color(0xFFC2CECB),
                    1.0f to Color(0xFFD6DFDC),
                ),
            )
            .blur(18.dp),
    ) {
        val w = size.width
        val h = size.height
        rotate(degrees = -26f, pivot = Offset(w * 0.5f, h * 0.5f)) {
            drawLine(
                color = Color(0xFF101815).copy(alpha = 0.85f),
                start = Offset(w * 0.14f, h * 0.20f),
                end = Offset(w * 0.30f, h * 0.56f),
                strokeWidth = w * 0.16f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = Color(0xFF0A100E).copy(alpha = 0.90f),
                start = Offset(w * 0.54f, h * 0.14f),
                end = Offset(w * 0.72f, h * 0.62f),
                strokeWidth = w * 0.20f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = Color(0xFF0C1412).copy(alpha = 0.86f),
                start = Offset(w * 0.88f, h * 0.18f),
                end = Offset(w * 1.04f, h * 0.58f),
                strokeWidth = w * 0.18f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = Color(0xFFF2F6F5).copy(alpha = 0.82f),
                start = Offset(w * 0.36f, h * 0.36f),
                end = Offset(w * 0.50f, h * 0.76f),
                strokeWidth = w * 0.15f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = Color(0xFF18221F).copy(alpha = 0.72f),
                start = Offset(-w * 0.04f, h * 0.52f),
                end = Offset(w * 0.12f, h * 0.82f),
                strokeWidth = w * 0.12f,
                cap = StrokeCap.Round,
            )
        }
    }
}

/** Matches `ref_1_segmented_pill.jpg` (`Inbox | Draft`). */
@Preview(name = "V3 Segmented Pill (ref_1)", widthDp = 420, heightDp = 240, showBackground = true)
@Composable
fun OpticalGlassV3SegmentedPreview() {
    val backdrop = rememberLayerBackdrop()
    var selected by remember { mutableIntStateOf(0) }

    Box(modifier = Modifier.fillMaxSize()) {
        SlateTealStudioBackdrop(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 44.dp),
            contentAlignment = Alignment.Center,
        ) {
            OpticalGlassSegmentedPill(
                backdrop = backdrop,
                options = listOf("Inbox", "Draft"),
                selectedIndex = selected,
                onSelect = { selected = it },
                modifier = Modifier.width(260.dp),
            )
        }
    }
}

/** Matches `ref_2_orb_and_button.jpg` (`↑` orb + `Button` pill). */
@Preview(name = "V3 Orb & Pill (ref_2)", widthDp = 420, heightDp = 240, showBackground = true)
@Composable
fun OpticalGlassV3ButtonsPreview() {
    val backdrop = rememberLayerBackdrop()

    Box(modifier = Modifier.fillMaxSize()) {
        SilverSlateStudioBackdrop(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop),
        )
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OpticalGlassOrbButton(
                backdrop = backdrop,
                icon = Icons.Rounded.ArrowUpward,
                contentDescription = "Scroll up",
                onClick = {},
                size = 76.dp,
            )
            Spacer(modifier = Modifier.width(18.dp))
            OpticalGlassPillButton(
                backdrop = backdrop,
                text = "Button",
                onClick = {},
                height = 76.dp,
            )
        }
    }
}

/** Matches `ref_3_stacked_capsules.jpg` (`Qualification / Demo / Job log`). */
@Preview(name = "V3 Stacked Capsules (ref_3)", widthDp = 412, heightDp = 520, showBackground = true)
@Composable
fun OpticalGlassV3StackedCapsulesPreview() {
    val backdrop = rememberLayerBackdrop()
    var activeRow by remember { mutableIntStateOf(0) }

    Box(modifier = Modifier.fillMaxSize()) {
        DiagonalStreakMotionBackdrop(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop),
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 36.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            OpticalGlassCapsuleRow(
                backdrop = backdrop,
                title = "Qualification",
                subtitle = "10 files",
                leadingIcon = Icons.Rounded.Description,
                active = activeRow == 0,
                onClick = { activeRow = 0 },
            )
            OpticalGlassCapsuleRow(
                backdrop = backdrop,
                title = "Qualification",
                subtitle = "10 files",
                leadingIcon = Icons.Rounded.Description,
                active = activeRow == 1,
                onClick = { activeRow = 1 },
            )
            OpticalGlassCapsuleRow(
                backdrop = backdrop,
                title = "Demo",
                subtitle = "8 files",
                leadingIcon = Icons.Rounded.Shield,
                active = activeRow == 2,
                onClick = { activeRow = 2 },
            )
            OpticalGlassCapsuleRow(
                backdrop = backdrop,
                title = "Job log",
                subtitle = "6 files",
                leadingIcon = Icons.Rounded.Inventory2,
                active = activeRow == 3,
                onClick = { activeRow = 3 },
            )
        }
    }
}

/** Full vertical showcase combining all three Optical Liquid Glass v3 anchors. */
@Preview(name = "V3 Optical Glass Showcase", widthDp = 412, heightDp = 860, showBackground = true)
@Composable
fun OpticalGlassV3ShowcasePreview() {
    val clearBackdrop = rememberLayerBackdrop()
    val frostBackdrop = rememberLayerBackdrop()
    var segIndex by remember { mutableIntStateOf(0) }
    var activeRow by remember { mutableIntStateOf(0) }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp),
        ) {
            SlateTealStudioBackdrop(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(clearBackdrop),
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                OpticalGlassSegmentedPill(
                    backdrop = clearBackdrop,
                    options = listOf("Inbox", "Draft"),
                    selectedIndex = segIndex,
                    onSelect = { segIndex = it },
                    modifier = Modifier.width(260.dp),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OpticalGlassOrbButton(
                        backdrop = clearBackdrop,
                        icon = Icons.Rounded.ArrowUpward,
                        contentDescription = "Scroll up",
                        onClick = {},
                        size = 72.dp,
                    )
                    OpticalGlassPillButton(
                        backdrop = clearBackdrop,
                        text = "Button",
                        onClick = {},
                        height = 72.dp,
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            DiagonalStreakMotionBackdrop(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(frostBackdrop),
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                OpticalGlassCapsuleRow(
                    backdrop = frostBackdrop,
                    title = "Qualification",
                    subtitle = "10 files",
                    leadingIcon = Icons.Rounded.Description,
                    active = activeRow == 0,
                    onClick = { activeRow = 0 },
                )
                OpticalGlassCapsuleRow(
                    backdrop = frostBackdrop,
                    title = "Demo",
                    subtitle = "8 files",
                    leadingIcon = Icons.Rounded.Shield,
                    active = activeRow == 1,
                    onClick = { activeRow = 1 },
                )
                OpticalGlassCapsuleRow(
                    backdrop = frostBackdrop,
                    title = "Job log",
                    subtitle = "6 files",
                    leadingIcon = Icons.Rounded.Inventory2,
                    active = activeRow == 2,
                    onClick = { activeRow = 2 },
                )
            }
        }
    }
}
