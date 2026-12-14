package com.music.bitchord.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.model.BrowseItem
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.music.bitchord.sharedui.resources.*
import com.music.bitchord.ui.components.PillSegmentedControl
import com.music.bitchord.ui.components.SearchField
import com.music.bitchord.ui.components.SongRow
import com.music.bitchord.ui.components.elasticMenuTouch
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.screens.BrowseRow
import com.music.bitchord.ui.utils.containSheetGestures
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

internal data class QueueActions(
    val save: (() -> Unit)?,
    val search: (() -> Unit)?,
    val accentColor: Color? = null,
)

internal val LocalQueueActions = staticCompositionLocalOf<QueueActions?> { null }

private val QUEUE_SHEET_SHAPE = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
private const val QUEUE_SHEET_DISMISS_FRACTION = 0.25f

class NowPlayingQueueTools(
    val search: suspend (String, SearchFilter) -> Result<List<SearchResult>>,
    val loadAlbum: suspend (BrowseItem) -> Result<List<Song>>,
    val onQueue: (List<Song>, Boolean) -> Unit,
    val onSave: () -> Unit,
    val saveOpen: Boolean,
    val saveContent: @Composable () -> Unit,
)

@Composable
internal fun QueueToolDialogs(
    tools: NowPlayingQueueTools,
    overlays: PlayerOverlayState,
    accent: Color?,
    controlsLocked: Boolean,
    hazeState: HazeState? = LocalPlayerHazeState.current,
) {
    LaunchedEffect(controlsLocked) {
        if (controlsLocked) overlays.queueSearch = false
    }
    if (overlays.queueSearch && !controlsLocked) {
        QueueSearchDialog(
            accent = accent,
            hazeState = hazeState,
            search = tools.search,
            loadAlbum = tools.loadAlbum,
            onQueue = tools.onQueue,
            onDismiss = { overlays.queueSearch = false },
        )
    }
    tools.saveContent()
}

@Composable
internal fun QueueActionsPill(canSave: Boolean, locked: Boolean) {
    val actions = LocalQueueActions.current ?: return
    if (actions.save == null && actions.search == null) return
    val hazeState = LocalPlayerHazeState.current
    val accent = actions.accentColor
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        actions.save?.let { save ->
            QueueHeaderGlassPill(
                icon = Icons.Rounded.Save,
                label = "Save",
                contentDescription = stringResource(Res.string.queue_save_playlist),
                enabled = canSave && !locked,
                accentColor = accent,
                hazeState = hazeState,
                onClick = save,
            )
        }
        actions.search?.let { search ->
            QueueHeaderGlassPill(
                icon = Icons.Rounded.Add,
                label = "Add",
                contentDescription = stringResource(Res.string.queue_search_title),
                enabled = !locked,
                accentColor = accent,
                hazeState = hazeState,
                onClick = search,
            )
        }
    }
}

@Composable
private fun QueueHeaderGlassPill(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    enabled: Boolean,
    accentColor: Color?,
    hazeState: HazeState?,
    onClick: () -> Unit,
) {
    val haptics = rememberHaptics()
    val tint = Color.White.copy(alpha = if (enabled) 0.92f else 0.38f)
    val accentWash = remember(accentColor, enabled) {
        accentColor?.copy(alpha = if (enabled) 0.16f else 0.04f) ?: Color.Transparent
    }
    Row(
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .heightIn(min = 48.dp)
            .videoDockGlassPill(hazeState = hazeState, accentColor = accentColor)
            .background(accentWash, CircleShape)
            .clickable(enabled = enabled, role = Role.Button) {
                haptics.play(Haptic.Tap)
                onClick()
            }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(17.dp),
            tint = tint,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun QueueSearchDialog(
    accent: Color?,
    hazeState: HazeState?,
    search: suspend (String, SearchFilter) -> Result<List<SearchResult>>,
    loadAlbum: suspend (BrowseItem) -> Result<List<Song>>,
    onQueue: (List<Song>, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(SearchFilter.SONGS) }
    var attempt by remember { mutableIntStateOf(0) }
    var response by remember { mutableStateOf<Result<List<SearchResult>>?>(null) }
    var album by remember { mutableStateOf<BrowseItem?>(null) }
    var albumResponse by remember { mutableStateOf<Result<List<Song>>?>(null) }
    var albumAttempt by remember { mutableIntStateOf(0) }
    val focusRequester = remember { FocusRequester() }
    val haptics = rememberHaptics()

    val reduceDynamicBlur by PlayerSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val liquidGlass by PlayerSettings.liquidGlass.collectAsStateWithLifecycle()
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val animationSpeed by PlayerSettings.playerAnimationSpeed.collectAsStateWithLifecycle()
    val useLiquidGlassSurface = liquidGlass && !reduceDynamicBlur

    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val slideOffsetPx = with(density) { 44.dp.toPx() }
    val enterProgress = remember { Animatable(0f) }
    var dismissing by remember { mutableStateOf(false) }

    var dragY by remember { mutableFloatStateOf(0f) }
    var sheetHeight by remember { mutableIntStateOf(0) }
    val animatedDragY by animateFloatAsState(
        targetValue = dragY,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "queueSearchSheetDragY",
    )

    val speed = animationSpeed.coerceIn(0.5f, 2.0f)

    LaunchedEffect(Unit) {
        if (reduceAnimation) {
            enterProgress.snapTo(1f)
        } else {
            enterProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.86f,
                    stiffness = 460f * speed * speed,
                ),
            )
        }
    }

    val requestDismiss: () -> Unit = {
        if (!dismissing) {
            dismissing = true
            if (reduceAnimation) {
                onDismiss()
            } else {
                scope.launch {
                    val outDuration = (200f / speed).roundToInt().coerceIn(80, 340)
                    enterProgress.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = outDuration, easing = DreamyEaseOutEasing),
                    )
                    onDismiss()
                }
            }
        }
    }

    PlayerBackHandler(enabled = true) {
        if (album != null) album = null else requestDismiss()
    }

    LaunchedEffect(query, category, attempt) {
        response = null
        val term = query.trim()
        if (term.isNotEmpty()) {
            delay(300L)
            response = search(term, category).map { results ->
                when (category) {
                    SearchFilter.ALBUMS -> results.filterIsInstance<SearchResult.Browse>()
                        .filter { it.item.type == BrowseType.ALBUM }.distinctBy { it.item.browseId }
                    else -> results.filterIsInstance<SearchResult.Track>().distinctBy { it.song.videoId }
                }
            }
        }
    }
    LaunchedEffect(album, albumAttempt) {
        albumResponse = null
        album?.let { albumResponse = loadAlbum(it) }
    }

    val p = enterProgress.value.coerceIn(0f, 1f)
    val dragAlpha = if (sheetHeight > 0) (1f - animatedDragY / sheetHeight).coerceIn(0f, 1f) else 1f
    val combinedAlpha = p * dragAlpha

    Box(
        modifier = Modifier
            .fillMaxSize()
            .containSheetGestures()
            .background(Color.Black.copy(alpha = 0.44f * combinedAlpha))
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = requestDismiss,
            )
            .imePadding(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        val surfaceModifier = playerModalSurfaceModifier(
            shape = QUEUE_SHEET_SHAPE,
            hazeState = hazeState,
            accentColor = accent,
            reduceDynamicBlur = reduceDynamicBlur,
            freezeGeometry = { dismissing || dragY > 0f || enterProgress.isRunning },
        )

        Column(
            modifier = Modifier
                .widthIn(max = DRAWER_MAX_WIDTH)
                .fillMaxWidth()
                .heightIn(min = 320.dp, max = 580.dp)
                .onSizeChanged { sheetHeight = it.height }
                .offset { IntOffset(0, animatedDragY.roundToInt()) }
                .graphicsLayer {
                    alpha = p
                    if (!reduceAnimation) {
                        translationY = (1f - p) * slideOffsetPx
                        val s = lerp(0.95f, 1f, p)
                        scaleX = s
                        scaleY = s
                    }
                }
                .elasticMenuTouch(enabled = !reduceAnimation)
                .shadow(
                    elevation = 24.dp,
                    shape = QUEUE_SHEET_SHAPE,
                    ambientColor = Color.Black.copy(alpha = 0.35f),
                    spotColor = Color.Black.copy(alpha = 0.35f),
                )
                .then(surfaceModifier)
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = {},
                )
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(top = 10.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(sheetHeight) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                if (sheetHeight > 0 && dragY > sheetHeight * QUEUE_SHEET_DISMISS_FRACTION) {
                                    requestDismiss()
                                } else {
                                    dragY = 0f
                                }
                            },
                            onDragCancel = { dragY = 0f },
                        ) { _, delta ->
                            dragY = (dragY + delta).coerceAtLeast(0f)
                        }
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .padding(bottom = 10.dp)
                        .size(width = 36.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.28f)),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (album != null) {
                        SheetHeaderCircleButton(
                            icon = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(Res.string.back),
                            accentColor = accent,
                            onClick = {
                                haptics.play(Haptic.Tap)
                                album = null
                            },
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.90f),
                            modifier = Modifier.padding(start = 4.dp).size(22.dp),
                        )
                    }
                    Text(
                        text = album?.title ?: stringResource(Res.string.queue_search_title),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    SheetHeaderCircleButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = stringResource(Res.string.studio_close),
                        accentColor = accent,
                        onClick = {
                            haptics.play(Haptic.Tap)
                            requestDismiss()
                        },
                    )
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.12f))

            LaunchedEffect(Unit) { focusRequester.requestFocus() }

            MaterialTheme(
                colorScheme = MaterialTheme.colorScheme.copy(
                    onBackground = Color.White,
                    onSurface = Color.White,
                    onSurfaceVariant = Color.White.copy(alpha = 0.68f),
                    primary = accent ?: MaterialTheme.colorScheme.primary,
                ),
            ) {
                val activeAlbum = album
                if (activeAlbum != null) {
                    val result = albumResponse
                    val songs = result?.getOrNull()
                    when {
                        result == null -> QueueSearchLoading()
                        songs == null -> QueueSearchError(Res.string.queue_search_error) { albumAttempt++ }
                        songs.isEmpty() -> Text(
                            stringResource(Res.string.queue_search_empty),
                            color = Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                        else -> {
                            QueueSearchResultActions(
                                songs = songs,
                                onQueue = onQueue,
                                accentColor = accent,
                                liquidGlass = useLiquidGlassSurface,
                                wholeAlbum = true,
                            )
                            LazyColumn(
                                modifier = Modifier.weight(1f, fill = false),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                items(songs) { song ->
                                    QueueSearchSong(
                                        song = song,
                                        onQueue = onQueue,
                                        accentColor = accent,
                                        liquidGlass = useLiquidGlassSurface,
                                    )
                                }
                            }
                        }
                    }
                } else {
                    SearchField(
                        query = query,
                        onQueryChange = { query = it; response = null },
                        onSubmit = { attempt++ },
                        focusRequester = focusRequester,
                        placeholder = stringResource(Res.string.queue_search_hint),
                        containerColor = Color.White.copy(alpha = 0.10f),
                        height = 48.dp,
                        modifier = Modifier.border(0.75.dp, Color.White.copy(alpha = 0.14f), CircleShape),
                    )
                    PillSegmentedControl(
                        options = listOf(stringResource(Res.string.songs), stringResource(Res.string.albums)),
                        selectedIndex = if (category == SearchFilter.SONGS) 0 else 1,
                        onSelect = { index ->
                            val next = if (index == 0) SearchFilter.SONGS else SearchFilter.ALBUMS
                            if (next != category) {
                                response = null
                                category = next
                            }
                        },
                        accentColor = accent,
                        forceDarkSurface = true,
                    )
                    if (query.isNotBlank()) {
                        val result = response
                        val matches = result?.getOrNull()
                        when {
                            result == null -> QueueSearchLoading()
                            matches == null -> QueueSearchError(
                                if (category == SearchFilter.ALBUMS) Res.string.queue_search_albums_error else Res.string.queue_search_error,
                            ) { attempt++ }
                            matches.isEmpty() -> Text(
                                stringResource(if (category == SearchFilter.ALBUMS) Res.string.queue_search_no_albums else Res.string.queue_search_empty),
                                color = Color.White.copy(alpha = 0.78f),
                                modifier = Modifier.padding(vertical = 8.dp),
                            )
                            else -> LazyColumn(
                                modifier = Modifier.weight(1f, fill = false),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                items(matches) { match ->
                                    when (match) {
                                        is SearchResult.Track -> QueueSearchSong(
                                            song = match.song,
                                            onQueue = onQueue,
                                            accentColor = accent,
                                            liquidGlass = useLiquidGlassSurface,
                                        )
                                        is SearchResult.Browse -> Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp),
                                        ) {
                                            BrowseRow(match.item, onClick = { albumResponse = null; album = match.item })
                                        }
                                        is SearchResult.TopTrack -> Unit
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetHeaderCircleButton(
    icon: ImageVector,
    contentDescription: String,
    accentColor: Color?,
    onClick: () -> Unit,
) {
    val fill = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = 0.16f),
            accentColor?.copy(alpha = 0.10f) ?: Color.White.copy(alpha = 0.08f),
        ),
    )
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(fill, CircleShape)
            .border(0.75.dp, Color.White.copy(alpha = 0.18f), CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White.copy(alpha = 0.90f),
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
private fun QueueSearchLoading() {
    Box(Modifier.fillMaxWidth().heightIn(min = 84.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(24.dp), color = Color.White)
    }
}

@Composable
private fun QueueSearchError(message: org.jetbrains.compose.resources.StringResource, retry: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(message), Modifier.weight(1f), color = Color.White.copy(alpha = 0.85f))
        TextButton(retry, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(Res.string.retry), color = Color.White)
        }
    }
}

@Composable
private fun QueueSearchSong(
    song: Song,
    onQueue: (List<Song>, Boolean) -> Unit,
    accentColor: Color?,
    liquidGlass: Boolean,
) {
    val tracks = listOf(song)
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            SongRow(
                song = song,
                onClick = { onQueue(tracks, false) },
                searchPlayingStyle = true,
                subtitleColor = Color.White.copy(alpha = 0.72f),
            )
        }
        QueueSearchResultActions(
            songs = tracks,
            onQueue = onQueue,
            accentColor = accentColor,
            liquidGlass = liquidGlass,
        )
    }
}

@Composable
private fun QueueSearchResultActions(
    songs: List<Song>,
    onQueue: (List<Song>, Boolean) -> Unit,
    accentColor: Color?,
    liquidGlass: Boolean,
    wholeAlbum: Boolean = false,
) {
    val haptics = rememberHaptics()
    FlowRow(
        modifier = Modifier.padding(start = 12.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        QueueActionSheetChip(
            label = stringResource(if (wholeAlbum) Res.string.queue_search_play_album_next else Res.string.play_next),
            highlighted = true,
            accentColor = accentColor,
            liquidGlass = liquidGlass,
            onClick = {
                haptics.play(Haptic.Tap)
                onQueue(songs, true)
            },
        )
        QueueActionSheetChip(
            label = stringResource(if (wholeAlbum) Res.string.queue_search_add_album else Res.string.queue_search_add),
            highlighted = false,
            accentColor = accentColor,
            liquidGlass = liquidGlass,
            onClick = {
                haptics.play(Haptic.Tap)
                onQueue(songs, false)
            },
        )
    }
}

@Composable
private fun QueueActionSheetChip(
    label: String,
    highlighted: Boolean,
    accentColor: Color?,
    liquidGlass: Boolean,
    onClick: () -> Unit,
) {
    val effectiveAccent = accentColor ?: Color(0xFF4F5D8A)
    val bgBrush = remember(highlighted, effectiveAccent, liquidGlass) {
        if (highlighted) {
            Brush.verticalGradient(
                listOf(
                    effectiveAccent.copy(alpha = if (liquidGlass) 0.28f else 0.22f),
                    Color.White.copy(alpha = 0.12f),
                ),
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = if (liquidGlass) 0.14f else 0.10f),
                    Color.White.copy(alpha = 0.05f),
                ),
            )
        }
    }
    val rimColor = if (highlighted) {
        effectiveAccent.copy(alpha = 0.42f)
    } else {
        Color.White.copy(alpha = 0.14f)
    }
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .background(bgBrush, CircleShape)
            .border(0.8.dp, rimColor, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White.copy(alpha = if (highlighted) 0.96f else 0.84f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
