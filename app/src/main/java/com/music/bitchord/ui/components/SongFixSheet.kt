package com.music.bitchord.ui.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.session.MediaController
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.data.CanvasAudioFixes
import com.music.bitchord.data.SongFixSearch
import com.music.bitchord.data.SongMetadataFixes
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.canvas.CanvasRepository
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.swapToVersion
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * Coordinates Song Fixes requests triggered from the player menu without bloating `MainActivity`.
 */
object SongFixRequests {
    enum class Kind { SONG, VIDEO, DETAILS, RESTORE_DETAILS }

    data class Request(val kind: Kind, val song: Song)

    val request = MutableStateFlow<Request?>(null)

    fun open(kind: Kind, song: Song) {
        request.value = Request(kind, song)
    }

    fun dismiss() {
        request.value = null
    }
}

/**
 * Hosts the Song Fixes search sheet, handles one-tap metadata restore, and auto-applies
 * persisted audio track picks whenever the matching song plays again.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongFixHost(
    controller: MediaController?,
    currentSong: Song?,
    hazeState: HazeState?,
    onNotice: (ToastGlyph, String) -> Unit,
) {
    val context = LocalContext.current
    val request by SongFixRequests.request.collectAsStateWithLifecycle()
    val fixes by CanvasAudioFixes.state.collectAsStateWithLifecycle()

    // Auto-apply a persisted audio override when its original track starts playing.
    LaunchedEffect(currentSong?.videoId, fixes.songPicks) {
        val playing = currentSong ?: return@LaunchedEffect
        val picked = CanvasAudioFixes.songPick(playing.videoId) ?: return@LaunchedEffect
        if (picked.videoId != playing.videoId) {
            controller?.swapToVersion(picked)
        }
    }

    // Handle one-tap metadata restore immediately without opening a sheet.
    LaunchedEffect(request) {
        val req = request ?: return@LaunchedEffect
        if (req.kind == SongFixRequests.Kind.RESTORE_DETAILS) {
            val restored = SongMetadataFixes.restore(req.song)
            if (restored != null) {
                controller?.updateCurrentMetadata(req.song, restored)
                onNotice(ToastGlyph.REMOVED, context.getString(R.string.song_fix_restored_details))
            }
            SongFixRequests.dismiss()
        }
    }

    val activeRequest = request?.takeIf { it.kind != SongFixRequests.Kind.RESTORE_DETAILS } ?: return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val containerColor = if (dark) Color(0xFF1A1A1E) else Color(0xFFF6F6F9)

    ModalBottomSheet(
        onDismissRequest = { SongFixRequests.dismiss() },
        sheetState = sheetState,
        containerColor = containerColor,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        SongFixSearchSheetContent(
            request = activeRequest,
            onDismiss = { SongFixRequests.dismiss() },
            onSelect = { match ->
                when (activeRequest.kind) {
                    SongFixRequests.Kind.SONG -> {
                        CanvasAudioFixes.pickSong(activeRequest.song.videoId, match)
                        controller?.swapToVersion(match)
                        onNotice(ToastGlyph.DONE, context.getString(R.string.song_fix_applied_song))
                    }
                    SongFixRequests.Kind.VIDEO -> {
                        CanvasAudioFixes.pairVideo(activeRequest.song.videoId, match.videoId)
                        CanvasRepository.forget(activeRequest.song)
                        onNotice(ToastGlyph.DONE, context.getString(R.string.song_fix_applied_video))
                    }
                    SongFixRequests.Kind.DETAILS -> {
                        val updated = SongMetadataFixes.fix(activeRequest.song, match)
                        if (updated != null) {
                            controller?.updateCurrentMetadata(activeRequest.song, updated)
                            onNotice(ToastGlyph.DONE, context.getString(R.string.song_fix_applied_details))
                        }
                    }
                    SongFixRequests.Kind.RESTORE_DETAILS -> Unit
                }
                SongFixRequests.dismiss()
            },
        )
    }
}

@Composable
private fun SongFixSearchSheetContent(
    request: SongFixRequests.Request,
    onDismiss: () -> Unit,
    onSelect: (Song) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val initialQuery = remember(request.song.videoId, request.kind) {
        SongFixSearch.songQuery(request.song)
    }
    var query by remember(request.song.videoId, request.kind) { mutableStateOf(initialQuery) }
    var results by remember(request.song.videoId, request.kind) { mutableStateOf<List<Song>>(emptyList()) }
    var loading by remember(request.song.videoId, request.kind) { mutableStateOf(false) }
    var searched by remember(request.song.videoId, request.kind) { mutableStateOf(false) }

    fun runSearch(q: String) {
        val trimmed = q.trim()
        if (trimmed.isEmpty()) return
        scope.launch {
            loading = true
            searched = true
            val filter = when (request.kind) {
                SongFixRequests.Kind.VIDEO -> SearchFilter.VIDEOS
                SongFixRequests.Kind.SONG, SongFixRequests.Kind.DETAILS -> SearchFilter.SONGS
                SongFixRequests.Kind.RESTORE_DETAILS -> SearchFilter.SONGS
            }
            val rows = YtMusicRepository.search(trimmed, filter).getOrNull().orEmpty()
            results = when (request.kind) {
                SongFixRequests.Kind.VIDEO -> SongFixSearch.videosOf(rows)
                else -> SongFixSearch.songsOf(rows)
            }
            loading = false
        }
    }

    LaunchedEffect(initialQuery, request.kind) {
        if (initialQuery.isNotBlank()) runSearch(initialQuery)
    }

    val titleRes = when (request.kind) {
        SongFixRequests.Kind.SONG -> R.string.song_fix_find_song
        SongFixRequests.Kind.VIDEO -> R.string.song_fix_find_video
        SongFixRequests.Kind.DETAILS -> R.string.song_fix_find_details
        SongFixRequests.Kind.RESTORE_DETAILS -> R.string.song_fix_restore_details
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(titleRes),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${request.song.title} · ${request.song.artist}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close))
            }
        }

        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(stringResource(R.string.song_fix_search_hint)) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { runSearch(query) }),
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(14.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 180.dp, max = 420.dp),
            contentAlignment = Alignment.Center,
        ) {
            when {
                loading -> CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                searched && results.isEmpty() -> Text(
                    text = stringResource(R.string.song_fix_no_matches),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                else -> LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(results, key = { it.videoId }) { candidate ->
                        SongFixResultRow(song = candidate, onClick = { onSelect(candidate) })
                    }
                }
            }
        }
    }
}

@Composable
private fun SongFixResultRow(song: Song, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = song.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(
                song.artist.takeIf { it.isNotBlank() },
                song.albumName?.takeIf { it.isNotBlank() },
                song.durationText?.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun MediaController.updateCurrentMetadata(original: Song, updated: Song) {
    val index = currentMediaItemIndex
    if (index < 0 || index >= mediaItemCount) return
    val current = getMediaItemAt(index)
    val matchesCurrent = current.mediaId == original.videoId ||
        (original.localUri != null && current.mediaId == original.localUri)
    if (!matchesCurrent) return
    val newMeta = current.mediaMetadata.buildUpon()
        .setTitle(updated.title)
        .setArtist(updated.artist)
        .setAlbumTitle(updated.albumName)
        .apply {
            updated.thumbnailUrl?.let { setArtworkUri(Uri.parse(it)) }
        }
        .build()
    val replaced: MediaItem = current.buildUpon().setMediaMetadata(newMeta).build()
    replaceMediaItem(index, replaced)
}
