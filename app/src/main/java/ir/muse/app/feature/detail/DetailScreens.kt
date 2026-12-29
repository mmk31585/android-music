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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Shuffle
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
import androidx.compose.runtime.collectAsState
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
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.Color
import ir.muse.app.core.designsystem.DangerCoral
import ir.muse.app.core.designsystem.MuseAddToPlaylistDialog
import ir.muse.app.core.designsystem.MuseArtworkImage
import ir.muse.app.core.designsystem.MuseEmptyState
import ir.muse.app.core.designsystem.MuseErrorState
import ir.muse.app.core.designsystem.MusePlaylistCover
import ir.muse.app.core.designsystem.MuseShimmerBox
import ir.muse.app.core.designsystem.MuseTrackActionsSheet
import ir.muse.app.core.designsystem.MuseTrackRow
import ir.muse.app.data.music.MusicRepository
import ir.muse.app.domain.model.Track

sealed interface DetailTarget {
    data class Album(val id: String) : DetailTarget
    data class Artist(val id: String) : DetailTarget
    data class Playlist(val id: String) : DetailTarget
    data object Favorites : DetailTarget
    data object NewReleases : DetailTarget
    data object Popular : DetailTarget
}

@Composable
fun DetailScreen(
    target: DetailTarget,
    musicRepository: MusicRepository,
    currentTrackId: String?,
    onBack: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    isGuest: Boolean = false,
    onPlayNext: ((Track) -> Unit)? = null,
    onAddToQueue: ((Track) -> Unit)? = null,
    onStartRadio: ((Track) -> Unit)? = null,
    onOpenArtist: ((String) -> Unit)? = null,
    onOpenAlbum: ((String) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val colorScheme = MaterialTheme.colorScheme
    val likedIds by musicRepository.likedTrackIds.collectAsState()
    var actionTrack by remember { mutableStateOf<Track?>(null) }
    var playlistDialogTrack by remember { mutableStateOf<Track?>(null) }
    actionTrack?.let { t ->
        MuseTrackActionsSheet(
            track = t,
            onDismiss = { actionTrack = null },
            isGuest = isGuest,
            onPlayNext = onPlayNext?.let { cb -> { cb(t) } },
            onAddToQueue = onAddToQueue?.let { cb -> { cb(t) } },
            onStartRadio = onStartRadio?.let { cb -> { cb(t) } },
            onAddToPlaylist = if (!isGuest) { { playlistDialogTrack = t } } else null,
            onOpenArtist = onOpenArtist,
            onOpenAlbum = onOpenAlbum,
        )
    }
    playlistDialogTrack?.let { t ->
        MuseAddToPlaylistDialog(
            track = t,
            musicRepository = musicRepository,
            onDismiss = { playlistDialogTrack = null },
        )
    }
    var title by remember(target) { mutableStateOf("") }
    var subtitle by remember(target) { mutableStateOf("") }
    var playlistDescription by remember(target) { mutableStateOf("") }
    var playlistIsPublic by remember(target) { mutableStateOf(true) }
    var coverUrl by remember(target) { mutableStateOf<String?>(null) }
    var tracks by remember(target) { mutableStateOf<List<Track>>(emptyList()) }
    var loading by remember(target) { mutableStateOf(true) }
    var loadingMore by remember(target) { mutableStateOf(false) }
    var hasMoreNewReleases by remember(target) { mutableStateOf(false) }
    var newReleasesCursor by remember(target) { mutableStateOf<String?>(null) }
    var error by remember(target) { mutableStateOf<String?>(null) }
    var retryKey by remember { mutableIntStateOf(0) }
    var isFollowing by remember(target) { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameText by remember(title) { mutableStateOf(title) }
    var suggestedTracks by remember(target) { mutableStateOf<List<Track>>(emptyList()) }
    var addingTrackIds by remember(target) { mutableStateOf<Set<String>>(emptySet()) }

    LaunchedEffect(target, isGuest, tracks.firstOrNull()?.id) {
        if (target is DetailTarget.Playlist && !isGuest) {
            val seedId = tracks.firstOrNull()?.id?.takeIf { it.isNotBlank() }
            val smart = if (seedId != null) {
                musicRepository.getSimilarTracks(seedId, limit = 12).getOrDefault(emptyList())
            } else {
                emptyList()
            }
            val pool = smart.ifEmpty {
                musicRepository.getRandomTracks(limit = 16).getOrDefault(emptyList())
            }
            val existing = tracks.map { it.id }.toSet()
            suggestedTracks = pool.filter { it.id.isNotBlank() && it.id !in existing }.distinctBy { it.id }.take(8)
        }
    }

    if (showRenameDialog && target is DetailTarget.Playlist) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = colorScheme.surfaceContainerHigh,
            title = { Text("تغییر نام پلی‌لیست", color = colorScheme.onSurface) },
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
                            musicRepository.renamePlaylist(
                                playlistId = target.id,
                                newName = trimmed,
                                description = playlistDescription,
                                coverUrl = coverUrl,
                                isPublic = playlistIsPublic,
                            )
                                .onSuccess { title = it.name.ifBlank { trimmed } }
                        }
                    },
                ) {
                    Text("ذخیره", color = colorScheme.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("انصراف", color = colorScheme.onSurfaceVariant)
                }
            },
        )
    }

    if (showDeleteConfirm && target is DetailTarget.Playlist) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = colorScheme.surfaceContainerHigh,
            title = { Text("حذف پلی‌لیست", color = colorScheme.onSurface) },
            text = { Text("آیا از حذف «$title» مطمئن هستی؟", color = colorScheme.onSurfaceVariant) },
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
                    Text("انصراف", color = colorScheme.onSurfaceVariant)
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
                    tracks = list.distinctBy { it.id }
                }
                .onFailure { error = it.message ?: "خطا در دریافت آلبوم" }

            is DetailTarget.Artist -> musicRepository.getArtistDetail(target.id)
                .onSuccess { (artist, list) ->
                    title = artist.name
                    subtitle = "${artist.followersCount} دنبال‌کننده"
                    coverUrl = artist.imageUrl
                    tracks = list.distinctBy { it.id }
                    if (!isGuest) {
                        val followed = musicRepository.getFollowedArtists().getOrDefault(emptyList())
                        isFollowing = followed.any { it.id == artist.id }
                    }
                }
                .onFailure { error = it.message ?: "خطا در دریافت هنرمند" }

            is DetailTarget.Playlist -> musicRepository.getPlaylist(target.id)
                .onSuccess { pl ->
                    title = pl.name
                    playlistDescription = pl.description
                    playlistIsPublic = pl.isPublic
                    val distinctTracks = pl.tracks.distinctBy { it.id }
                    subtitle = "${distinctTracks.size} آهنگ • ${if (pl.isPublic) "عمومی" else "خصوصی"}"
                    coverUrl = pl.coverUrl
                    tracks = distinctTracks
                }
                .onFailure { error = it.message ?: "خطا در دریافت پلی‌لیست" }

            is DetailTarget.Favorites -> {
                title = "آهنگ‌های پسندیده"
                coverUrl = null
                musicRepository.getLikedTracks()
                    .onSuccess { list ->
                        tracks = list.distinctBy { it.id }
                        subtitle = "${tracks.size} آهنگ"
                    }
                    .onFailure { error = it.message ?: "خطا در دریافت علاقه‌مندی‌ها" }
            }

            is DetailTarget.NewReleases -> {
                title = "جدیدترین‌ها"
                coverUrl = null
                newReleasesCursor = null
                musicRepository.getNewReleasesPage(limit = 50, cursor = null)
                    .onSuccess { page ->
                        tracks = page.items.distinctBy { it.id }
                        subtitle = "${tracks.size} آهنگ جدید"
                        hasMoreNewReleases = page.hasMore
                        newReleasesCursor = page.nextCursor
                    }
                    .onFailure { error = it.message ?: "خطا در دریافت جدیدترین آهنگ‌ها" }
            }

            is DetailTarget.Popular -> {
                title = "محبوب‌ترین‌ها"
                coverUrl = null
                musicRepository.getPopularTracks(limit = 50)
                    .onSuccess { list ->
                        tracks = list.distinctBy { it.id }
                        subtitle = "${tracks.size} آهنگ محبوب"
                    }
                    .onFailure { error = it.message ?: "خطا در دریافت محبوب‌ترین آهنگ‌ها" }
            }
        }
        loading = false
    }

    // Keep Favorites screen synced in real time when a track is liked/unliked or rolled back
    LaunchedEffect(likedIds, target) {
        if (target is DetailTarget.Favorites && !loading) {
            val currentIds = tracks.map { it.id }.toSet()
            val hasRemoved = currentIds.any { it !in likedIds }
            val hasAdded = likedIds.any { it !in currentIds }
            if (hasAdded) {
                musicRepository.getLikedTracks().onSuccess { list ->
                    tracks = list.distinctBy { it.id }
                    subtitle = "${tracks.size} آهنگ"
                }
            } else if (hasRemoved) {
                tracks = tracks.filter { likedIds.contains(it.id) }
                subtitle = "${tracks.size} آهنگ"
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(colorScheme.primary.copy(alpha = 0.14f), colorScheme.background, colorScheme.background),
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
                            val nextPublic = !playlistIsPublic
                            playlistIsPublic = nextPublic
                            subtitle = "${tracks.size} آهنگ • ${if (nextPublic) "عمومی" else "خصوصی"}"
                            scope.launch {
                                musicRepository.updatePlaylist(
                                    playlistId = target.id,
                                    name = title,
                                    description = playlistDescription,
                                    coverUrl = coverUrl,
                                    isPublic = nextPublic,
                                ).onFailure {
                                    playlistIsPublic = !nextPublic
                                    subtitle = "${tracks.size} آهنگ • ${if (!nextPublic) "عمومی" else "خصوصی"}"
                                }
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    ) {
                        Icon(
                            imageVector = if (playlistIsPublic) Icons.Rounded.Public else Icons.Rounded.Lock,
                            contentDescription = if (playlistIsPublic) "تبدیل به خصوصی" else "تبدیل به عمومی",
                            tint = if (playlistIsPublic) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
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
                            if (target is DetailTarget.Favorites) {
                                Box(
                                    modifier = Modifier
                                        .size(172.dp)
                                        .clip(MaterialTheme.shapes.extraLarge)
                                        .background(
                                            Brush.linearGradient(
                                                colors = listOf(
                                                    Color(0xFF14B8A6),
                                                    Color(0xFF10B981),
                                                    Color(0xFFF59E0B),
                                                ),
                                            ),
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Favorite,
                                        contentDescription = title,
                                        tint = Color(0xFF042F2E),
                                        modifier = Modifier.size(64.dp),
                                    )
                                }
                            } else if (target is DetailTarget.Playlist) {
                                MusePlaylistCover(
                                    coverUrl = coverUrl,
                                    tracks = tracks,
                                    contentDescription = title,
                                    modifier = Modifier.size(172.dp),
                                    shape = MaterialTheme.shapes.extraLarge,
                                    iconSize = 52.dp,
                                )
                            } else {
                                MuseArtworkImage(
                                    url = coverUrl,
                                    contentDescription = title,
                                    modifier = Modifier.size(172.dp),
                                    shape = if (isArtist) CircleShape else MaterialTheme.shapes.extraLarge,
                                    iconSize = 52.dp,
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = title,
                                style = MaterialTheme.typography.headlineSmall,
                                color = colorScheme.onBackground,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (subtitle.isNotBlank()) {
                                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colorScheme.onSurfaceVariant)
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
                                        if (tracks.size > 1) {
                                            OutlinedButton(
                                                onClick = {
                                                    val shuffled = tracks.shuffled()
                                                    onPlayTrack(shuffled.first(), shuffled)
                                                },
                                                shape = CircleShape,
                                                modifier = Modifier.height(48.dp),
                                            ) {
                                                Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("تصادفی", style = MaterialTheme.typography.labelLarge)
                                            }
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
                                                color = if (isFollowing) colorScheme.primary else colorScheme.onSurface,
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
                                isLiked = likedIds.contains(track.id),
                                onToggleLike = if (!isGuest) {
                                    { scope.launch { musicRepository.toggleLikeTrack(track) } }
                                } else null,
                                onMoreClick = { actionTrack = track },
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
                                                    modifier = Modifier.size(48.dp),
                                                ) {
                                                    Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "انتقال به بالا", tint = colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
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
                                                    modifier = Modifier.size(48.dp),
                                                ) {
                                                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "انتقال به پایین", tint = colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                                                }
                                            }
                                            IconButton(
                                                onClick = {
                                                    scope.launch {
                                                        musicRepository.removeTrackFromPlaylist(target.id, track.id)
                                                            .onSuccess {
                                                                tracks = tracks.filterNot { it.id == track.id }
                                                                subtitle = "${tracks.size} آهنگ • ${if (playlistIsPublic) "عمومی" else "خصوصی"}"
                                                            }
                                                    }
                                                },
                                                modifier = Modifier.size(48.dp),
                                            ) {
                                                Icon(Icons.Rounded.Close, contentDescription = "حذف از پلی‌لیست", tint = colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                                            }
                                        }
                                    }
                                } else null,
                                modifier = Modifier.padding(horizontal = 10.dp),
                            )
                        }
                    }

                    if (target is DetailTarget.Playlist && !isGuest) {
                        val existingIds = tracks.map { it.id }.toSet()
                        val availableSuggestions = suggestedTracks.filter { it.id !in existingIds }
                        if (availableSuggestions.isNotEmpty()) {
                            item(key = "playlist_suggestions_header") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = "پیشنهاد آهنگ برای این پلی‌لیست",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colorScheme.onSurface,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = "با یک ضربه به پلی‌لیست اضافه کنید",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            items(
                                items = availableSuggestions,
                                key = { "sug_${it.id}" },
                            ) { sugTrack ->
                                val isAdding = sugTrack.id in addingTrackIds
                                MuseTrackRow(
                                    track = sugTrack,
                                    isActive = sugTrack.id == currentTrackId,
                                    isLiked = sugTrack.id in likedIds,
                                    onClick = { onPlayTrack(sugTrack, availableSuggestions) },
                                    trailing = {
                                        IconButton(
                                            enabled = !isAdding,
                                            onClick = {
                                                if (sugTrack.id.isBlank()) return@IconButton
                                                addingTrackIds = addingTrackIds + sugTrack.id
                                                scope.launch {
                                                    musicRepository.addTrackToPlaylist(target.id, sugTrack.id)
                                                        .onSuccess {
                                                            tracks = (tracks + sugTrack).distinctBy { it.id }
                                                            suggestedTracks = suggestedTracks.filterNot { it.id == sugTrack.id }
                                                            subtitle = "${tracks.size} آهنگ • ${if (playlistIsPublic) "عمومی" else "خصوصی"}"
                                                        }
                                                    addingTrackIds = addingTrackIds - sugTrack.id
                                                }
                                            },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .background(colorScheme.primaryContainer),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Add,
                                                contentDescription = "افزودن به پلی‌لیست",
                                                tint = colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    },
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                )
                            }
                        }
                    }

                    if (tracks.isNotEmpty()) {
                        if (target is DetailTarget.NewReleases && hasMoreNewReleases) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            if (loadingMore) return@OutlinedButton
                                            val cursor = newReleasesCursor ?: run {
                                                hasMoreNewReleases = false
                                                return@OutlinedButton
                                            }
                                            loadingMore = true
                                            scope.launch {
                                                musicRepository.getNewReleasesPage(limit = 50, cursor = cursor)
                                                    .onSuccess { page ->
                                                        val existing = tracks.map { it.id }.toSet()
                                                        val uniqueMore = page.items.filter { it.id !in existing }
                                                        tracks = tracks + uniqueMore
                                                        subtitle = "${tracks.size} آهنگ جدید"
                                                        newReleasesCursor = page.nextCursor
                                                        hasMoreNewReleases = page.hasMore && uniqueMore.isNotEmpty()
                                                    }
                                                loadingMore = false
                                            }
                                        },
                                        enabled = !loadingMore,
                                        shape = CircleShape,
                                        modifier = Modifier.fillMaxWidth().height(48.dp),
                                    ) {
                                        Text(
                                            text = if (loadingMore) "در حال بارگذاری..." else "بارگذاری آهنگ‌های بیشتر",
                                            style = MaterialTheme.typography.labelLarge,
                                        )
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
