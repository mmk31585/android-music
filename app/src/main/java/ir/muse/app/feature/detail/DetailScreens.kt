package ir.muse.app.feature.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ir.muse.app.core.designsystem.BorderSubtle
import ir.muse.app.core.designsystem.CanvasObsidian
import ir.muse.app.core.designsystem.DangerCoral
import ir.muse.app.core.designsystem.MuseArtworkImage
import ir.muse.app.core.designsystem.MuseEmptyState
import ir.muse.app.core.designsystem.MuseErrorState
import ir.muse.app.core.designsystem.MuseShimmerBox
import ir.muse.app.core.designsystem.MuseTrackRow
import ir.muse.app.core.designsystem.OnTurquoise
import ir.muse.app.core.designsystem.Surface2
import ir.muse.app.core.designsystem.SurfaceDialog
import ir.muse.app.core.designsystem.TextPrimary
import ir.muse.app.core.designsystem.TextSecondary
import ir.muse.app.core.designsystem.TextTertiary
import ir.muse.app.core.designsystem.Turquoise
import ir.muse.app.data.music.MusicRepository
import ir.muse.app.domain.model.Track

sealed interface DetailTarget {
    data class Album(val id: String) : DetailTarget
    data class Artist(val id: String) : DetailTarget
    data class Playlist(val id: String) : DetailTarget
}

@Composable
fun DetailScreen(
    target: DetailTarget,
    musicRepository: MusicRepository,
    currentTrackId: String?,
    onBack: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    isGuest: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    var title by remember(target) { mutableStateOf("") }
    var subtitle by remember(target) { mutableStateOf("") }
    var coverUrl by remember(target) { mutableStateOf<String?>(null) }
    var tracks by remember(target) { mutableStateOf<List<Track>>(emptyList()) }
    var loading by remember(target) { mutableStateOf(true) }
    var error by remember(target) { mutableStateOf<String?>(null) }
    var retryKey by remember { mutableIntStateOf(0) }
    var isFollowing by remember(target) { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameText by remember(title) { mutableStateOf(title) }

    if (showRenameDialog && target is DetailTarget.Playlist) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = SurfaceDialog,
            title = { Text("تغییر نام پلی‌لیست", color = TextPrimary) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    shape = MaterialTheme.shapes.large,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = renameText.trim()
                        if (trimmed.isEmpty()) return@TextButton
                        showRenameDialog = false
                        scope.launch {
                            musicRepository.renamePlaylist(target.id, trimmed)
                                .onSuccess { title = it.name.ifBlank { trimmed } }
                        }
                    },
                ) {
                    Text("ذخیره", color = Turquoise)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("انصراف", color = TextSecondary)
                }
            },
        )
    }

    if (showDeleteConfirm && target is DetailTarget.Playlist) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = SurfaceDialog,
            title = { Text("حذف پلی‌لیست", color = TextPrimary) },
            text = { Text("آیا از حذف «$title» مطمئن هستی؟", color = TextSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    scope.launch {
                        musicRepository.deletePlaylist(target.id).onSuccess { onBack() }
                    }
                }) {
                    Text("حذف", color = DangerCoral)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("انصراف", color = TextSecondary)
                }
            },
        )
    }

    val isArtist = target is DetailTarget.Artist

    LaunchedEffect(target, retryKey) {
        loading = true
        error = null
        when (target) {
            is DetailTarget.Album -> musicRepository.getAlbumDetail(target.id)
                .onSuccess { (album, list) ->
                    title = album.title
                    subtitle = album.artistName
                    coverUrl = album.coverUrl
                    tracks = list
                }
                .onFailure { error = it.message ?: "خطا در دریافت آلبوم" }

            is DetailTarget.Artist -> musicRepository.getArtistDetail(target.id)
                .onSuccess { (artist, list) ->
                    title = artist.name
                    subtitle = "${artist.followersCount} دنبال‌کننده"
                    coverUrl = artist.imageUrl
                    tracks = list
                }
                .onFailure { error = it.message ?: "خطا در دریافت هنرمند" }

            is DetailTarget.Playlist -> musicRepository.getPlaylist(target.id)
                .onSuccess { pl ->
                    title = pl.name
                    subtitle = "${pl.trackCount} آهنگ"
                    coverUrl = pl.coverUrl
                    tracks = pl.tracks
                }
                .onFailure { error = it.message ?: "خطا در دریافت پلی‌لیست" }
        }
        loading = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Turquoise.copy(alpha = 0.14f), CanvasObsidian, CanvasObsidian),
                ),
            )
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "بازگشت", tint = MaterialTheme.colorScheme.onSurface)
            }
            if (target is DetailTarget.Playlist && !isGuest) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(
                        onClick = {
                            renameText = title
                            showRenameDialog = true
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = "تغییر نام پلی‌لیست", tint = MaterialTheme.colorScheme.onSurface)
                    }
                    IconButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف پلی‌لیست", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        when {
            loading -> {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    MuseShimmerBox(Modifier.size(168.dp), if (isArtist) CircleShape else MaterialTheme.shapes.extraLarge)
                    MuseShimmerBox(Modifier.fillMaxWidth(0.6f).height(24.dp), MaterialTheme.shapes.medium)
                    repeat(4) {
                        MuseShimmerBox(Modifier.fillMaxWidth().height(60.dp), MaterialTheme.shapes.large)
                    }
                }
            }

            error != null -> {
                MuseErrorState(message = error!!, onRetry = { retryKey++ })
            }

            else -> {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 168.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MuseArtworkImage(
                                url = coverUrl,
                                contentDescription = title,
                                modifier = Modifier.size(172.dp),
                                shape = if (isArtist) CircleShape else MaterialTheme.shapes.extraLarge,
                                iconSize = 52.dp,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = title,
                                style = MaterialTheme.typography.headlineSmall,
                                color = TextPrimary,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (subtitle.isNotBlank()) {
                                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                            if (tracks.isNotEmpty() || (isArtist && !isGuest)) {
                                Spacer(Modifier.height(4.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (tracks.isNotEmpty()) {
                                        Button(
                                            onClick = { onPlayTrack(tracks.first(), tracks) },
                                            shape = CircleShape,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.primary,
                                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                            ),
                                            modifier = Modifier.height(48.dp),
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                            Spacer(Modifier.width(6.dp))
                                            Text("پخش همه", style = MaterialTheme.typography.labelLarge)
                                        }
                                    }
                                    if (!isGuest && target is DetailTarget.Artist) {
                                        OutlinedButton(
                                            onClick = {
                                                val prev = isFollowing
                                                isFollowing = !prev
                                                scope.launch {
                                                    musicRepository.toggleFollowArtist(target.id, prev)
                                                        .onFailure { isFollowing = prev }
                                                }
                                            },
                                            shape = CircleShape,
                                            modifier = Modifier.height(48.dp),
                                        ) {
                                            Text(
                                                text = if (isFollowing) "دنبال می‌شود" else "دنبال کردن",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (isFollowing) Turquoise else TextPrimary,
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                    }

                    if (tracks.isEmpty()) {
                        item {
                            MuseEmptyState(
                                title = "آهنگی در این بخش نیست",
                                subtitle = "بعداً دوباره بررسی کن",
                            )
                        }
                    } else {
                        itemsIndexed(tracks, key = { _, t -> t.id }) { index, track ->
                            MuseTrackRow(
                                track = track,
                                isActive = track.id == currentTrackId,
                                onClick = { onPlayTrack(track, tracks) },
                                trailing = if (target is DetailTarget.Playlist && !isGuest) {
                                    {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (index > 0) {
                                                IconButton(
                                                    onClick = {
                                                        val prevList = tracks
                                                        val nextList = tracks.toMutableList().apply {
                                                            add(index - 1, removeAt(index))
                                                        }
                                                        tracks = nextList
                                                        scope.launch {
                                                            musicRepository.reorderPlaylistTrack(target.id, track.id, index)
                                                                .onFailure { tracks = prevList }
                                                        }
                                                    },
                                                    modifier = Modifier.size(34.dp),
                                                ) {
                                                    Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "انتقال به بالا", tint = TextSecondary, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                            if (index < tracks.lastIndex) {
                                                IconButton(
                                                    onClick = {
                                                        val prevList = tracks
                                                        val nextList = tracks.toMutableList().apply {
                                                            add(index + 1, removeAt(index))
                                                        }
                                                        tracks = nextList
                                                        scope.launch {
                                                            musicRepository.reorderPlaylistTrack(target.id, track.id, index + 2)
                                                                .onFailure { tracks = prevList }
                                                        }
                                                    },
                                                    modifier = Modifier.size(34.dp),
                                                ) {
                                                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "انتقال به پایین", tint = TextSecondary, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                            IconButton(
                                                onClick = {
                                                    scope.launch {
                                                        musicRepository.removeTrackFromPlaylist(target.id, track.id)
                                                            .onSuccess { tracks = tracks.filterNot { it.id == track.id } }
                                                    }
                                                },
                                                modifier = Modifier.size(34.dp),
                                            ) {
                                                Icon(Icons.Rounded.Close, contentDescription = "حذف از پلی‌لیست", tint = TextTertiary, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                } else null,
                                modifier = Modifier.padding(horizontal = 10.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
