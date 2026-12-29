package ir.muse.app.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ir.muse.app.core.designsystem.MuseAddToPlaylistDialog
import ir.muse.app.core.designsystem.MuseArtworkImage
import ir.muse.app.core.designsystem.MuseEmptyState
import ir.muse.app.core.designsystem.MuseErrorState
import ir.muse.app.core.designsystem.MusePlaylistCover
import ir.muse.app.core.designsystem.MuseSectionHeader
import ir.muse.app.core.designsystem.MuseShimmerBox
import ir.muse.app.core.designsystem.MuseTrackActionsSheet
import ir.muse.app.core.designsystem.MuseTrackRow
import ir.muse.app.data.music.MusicRepository
import ir.muse.app.domain.model.Artist
import ir.muse.app.domain.model.Playlist
import ir.muse.app.domain.model.Track
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private enum class LibraryTab(val label: String) {
    ALL("همه"),
    PLAYLISTS("پلی‌لیست‌ها"),
    ARTISTS("هنرمندان"),
    RECENT("اخیراً"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    musicRepository: MusicRepository,
    currentTrackId: String?,
    onPlayTrack: (Track, List<Track>) -> Unit,
    isGuest: Boolean = false,
    onSignInClick: (() -> Unit)? = null,
    onOpenPlaylist: (String) -> Unit = {},
    onOpenArtist: (String) -> Unit = {},
    onOpenFavorites: () -> Unit = {},
    onPlayNext: ((Track) -> Unit)? = null,
    onAddToQueue: ((Track) -> Unit)? = null,
    onStartRadio: ((Track) -> Unit)? = null,
    onOpenAlbum: ((String) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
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
    val colorScheme = MaterialTheme.colorScheme
    val likedIds by musicRepository.likedTrackIds.collectAsState()
    var activeTab by remember { mutableStateOf(LibraryTab.ALL) }
    var recentTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var playlists by remember { mutableStateOf<List<Playlist>>(emptyList()) }
    var artists by remember { mutableStateOf<List<Artist>>(emptyList()) }
    var loading by remember { mutableStateOf(!isGuest) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }

    LaunchedEffect(isGuest, reloadKey) {
        if (isGuest) {
            recentTracks = emptyList()
            playlists = emptyList()
            artists = emptyList()
            error = null
            loading = false
            return@LaunchedEffect
        }
        loading = true
        error = null
        val (likesRes, recentRes, plRes, arRes) = coroutineScope {
            val likesDeferred = async { musicRepository.getLikedTracks() }
            val recentDeferred = async { musicRepository.getRecentlyPlayed() }
            val plDeferred = async { musicRepository.getMyPlaylists() }
            val arDeferred = async { musicRepository.getFollowedArtists() }
            listOf(likesDeferred.await(), recentDeferred.await(), plDeferred.await(), arDeferred.await())
        }
        @Suppress("UNCHECKED_CAST")
        (recentRes as Result<List<Track>>).onSuccess { recentTracks = it }
        @Suppress("UNCHECKED_CAST")
        (plRes as Result<List<Playlist>>).onSuccess { playlists = it }
        @Suppress("UNCHECKED_CAST")
        (arRes as Result<List<Artist>>).onSuccess { artists = it }
        if (likesRes.isFailure && recentRes.isFailure && plRes.isFailure && arRes.isFailure) {
            error = likesRes.exceptionOrNull()?.message ?: "خطا در دریافت کتابخانه"
        }
        loading = false
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { if (!creating) showCreateDialog = false },
            containerColor = colorScheme.surfaceContainerHigh,
            title = { Text("پلی‌لیست جدید", color = colorScheme.onSurface) },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    placeholder = { Text("نام پلی‌لیست...") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.large,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = newPlaylistName.trim()
                        if (trimmed.isEmpty()) return@Button
                        creating = true
                        scope.launch {
                            musicRepository.createPlaylist(trimmed).onSuccess { created ->
                                playlists = listOf(created) + playlists
                                newPlaylistName = ""
                                showCreateDialog = false
                                if (created.id.isNotBlank()) {
                                    onOpenPlaylist(created.id)
                                }
                            }
                            creating = false
                        }
                    },
                    enabled = newPlaylistName.isNotBlank() && !creating,
                    colors = ButtonDefaults.buttonColors(containerColor = colorScheme.primary, contentColor = colorScheme.onPrimary),
                ) {
                    Text(if (creating) "در حال ساخت..." else "ساختن")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("انصراف", color = colorScheme.onSurfaceVariant)
                }
            },
        )
    }

    PullToRefreshBox(
        isRefreshing = loading && (playlists.isNotEmpty() || recentTracks.isNotEmpty() || artists.isNotEmpty()),
        onRefresh = { if (!isGuest) reloadKey++ },
        modifier = Modifier.fillMaxSize(),
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colorScheme.background)
            .padding(top = 12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "کتابخانه من",
                style = MaterialTheme.typography.headlineSmall,
                color = colorScheme.onBackground,
                fontWeight = FontWeight.ExtraBold,
            )
            if (!isGuest) {
                IconButton(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(colorScheme.surfaceContainerHigh),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "ساخت پلی‌لیست", tint = colorScheme.primary)
                }
            }
        }

        if (isGuest) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 24.dp)
                    .clip(MaterialTheme.shapes.extraLarge)
                    .background(colorScheme.surfaceContainer)
                    .border(1.dp, colorScheme.outlineVariant, MaterialTheme.shapes.extraLarge)
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("کتابخانه شخصی تو", style = MaterialTheme.typography.titleLarge, color = colorScheme.onSurface)
                Text(
                    "در حالت مهمان می‌توانی آزادانه موسیقی گوش کنی. برای ذخیره لایک‌ها و ساخت پلی‌لیست وارد حساب شو.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                if (onSignInClick != null) {
                    Button(
                        onClick = onSignInClick,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = colorScheme.primary, contentColor = colorScheme.onPrimary),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        Text("ورود / ثبت‌نام", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        } else {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(LibraryTab.entries) { tab ->
                    val selected = tab == activeTab
                    val count = when (tab) {
                        LibraryTab.ALL -> 0
                        LibraryTab.PLAYLISTS -> playlists.size + 1 // +1 for Favorites playlist
                        LibraryTab.ARTISTS -> artists.size
                        LibraryTab.RECENT -> recentTracks.size
                    }
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) colorScheme.primary else colorScheme.surfaceContainerHigh)
                            .clickable { activeTab = tab }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                        )
                        if (count > 0) {
                            Text(
                                count.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) colorScheme.onPrimary.copy(alpha = 0.8f) else colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            )
                        }
                    }
                }
            }

            when {
                loading -> {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        repeat(4) {
                            MuseShimmerBox(Modifier.fillMaxWidth().height(62.dp), MaterialTheme.shapes.large)
                        }
                    }
                }

                error != null -> {
                    MuseErrorState(message = error!!, onRetry = { reloadKey++ })
                }

                activeTab == LibraryTab.ALL -> {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 168.dp, top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item {
                            MuseSectionHeader(title = "پلی‌لیست‌ها")
                        }
                        // Pinned Favorites playlist (liked tracks live here as a playlist, not a separate panel)
                        item(key = "favorites_playlist") {
                            FavoritesPlaylistRow(
                                count = likedIds.size,
                                onClick = onOpenFavorites,
                            )
                        }
                        items(playlists, key = { "pl_${it.id}" }) { pl ->
                            PlaylistRowItem(
                                playlist = pl,
                                onClick = { onOpenPlaylist(pl.id) },
                            )
                        }

                        if (artists.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(8.dp))
                                MuseSectionHeader(title = "هنرمندان دنبال‌شده")
                            }
                            items(artists, key = { "ar_${it.id}" }) { artist ->
                                ArtistRowItem(
                                    artist = artist,
                                    onClick = { onOpenArtist(artist.id) },
                                )
                            }
                        }

                        if (recentTracks.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(8.dp))
                                MuseSectionHeader(title = "اخیراً شنیده‌شده")
                            }
                            items(recentTracks.take(10), key = { "rec_${it.id}" }) { track ->
                                MuseTrackRow(
                                    track = track,
                                    isActive = track.id == currentTrackId,
                                    isLiked = likedIds.contains(track.id),
                                    onToggleLike = { scope.launch { musicRepository.toggleLikeTrack(track) } },
                                    onMoreClick = { actionTrack = track },
                                    onClick = { onPlayTrack(track, recentTracks) },
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                )
                            }
                        }
                    }
                }

                activeTab == LibraryTab.PLAYLISTS -> {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 168.dp, top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        item(key = "favorites_playlist_tab") {
                            FavoritesPlaylistRow(
                                count = likedIds.size,
                                onClick = onOpenFavorites,
                            )
                        }
                        items(playlists, key = { it.id }) { pl ->
                            PlaylistRowItem(
                                playlist = pl,
                                onClick = { onOpenPlaylist(pl.id) },
                            )
                        }
                    }
                }

                activeTab == LibraryTab.ARTISTS && artists.isEmpty() -> {
                    MuseEmptyState(
                        title = "هنرمندی دنبال نکرده‌ای",
                        subtitle = "هنرمندان مورد علاقه‌ات را از جستجو پیدا و دنبال کن",
                    )
                }

                activeTab == LibraryTab.ARTISTS -> {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 168.dp, top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(artists, key = { it.id }) { artist ->
                            ArtistRowItem(
                                artist = artist,
                                onClick = { onOpenArtist(artist.id) },
                            )
                        }
                    }
                }

                activeTab == LibraryTab.RECENT && recentTracks.isEmpty() -> {
                    MuseEmptyState(
                        title = "هنوز آهنگی پخش نکرده‌ای",
                        subtitle = "آهنگ‌هایی که اخیراً گوش دادی اینجا نمایش داده می‌شوند",
                    )
                }

                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 168.dp, top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(recentTracks, key = { it.id }) { track ->
                            MuseTrackRow(
                                track = track,
                                isActive = track.id == currentTrackId,
                                isLiked = likedIds.contains(track.id),
                                onToggleLike = { scope.launch { musicRepository.toggleLikeTrack(track) } },
                                onMoreClick = { actionTrack = track },
                                onClick = { onPlayTrack(track, recentTracks) },
                                modifier = Modifier.padding(horizontal = 10.dp),
                            )
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun FavoritesPlaylistRow(
    count: Int,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(MaterialTheme.shapes.large)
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
                contentDescription = "آهنگ‌های پسندیده",
                tint = Color(0xFF042F2E),
                modifier = Modifier.size(26.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "آهنگ‌های پسندیده",
                style = MaterialTheme.typography.titleMedium,
                color = colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "پلی‌لیست علاقه‌مندی‌ها • $count آهنگ",
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PlaylistRowItem(
    playlist: Playlist,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MusePlaylistCover(
            coverUrl = playlist.coverUrl,
            tracks = playlist.tracks,
            contentDescription = playlist.name,
            modifier = Modifier.size(54.dp),
            shape = MaterialTheme.shapes.large,
            iconSize = 24.dp,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.titleMedium,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val visibilityLabel = if (playlist.isPublic) "عمومی" else "خصوصی"
            Text(
                text = "${playlist.trackCount} آهنگ • $visibilityLabel",
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ArtistRowItem(
    artist: Artist,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MuseArtworkImage(
            url = artist.imageUrl,
            contentDescription = artist.name,
            modifier = Modifier.size(54.dp),
            shape = CircleShape,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = artist.name,
                style = MaterialTheme.typography.titleMedium,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${artist.followersCount} دنبال‌کننده",
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
            )
        }
    }
}
