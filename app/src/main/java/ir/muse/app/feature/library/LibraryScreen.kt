package ir.muse.app.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ir.muse.app.core.designsystem.MuseArtworkImage
import ir.muse.app.core.designsystem.MuseEmptyState
import ir.muse.app.core.designsystem.MuseErrorState
import ir.muse.app.core.designsystem.MuseShimmerBox
import ir.muse.app.core.designsystem.MuseTrackRow
import ir.muse.app.data.music.MusicRepository
import ir.muse.app.domain.model.Artist
import ir.muse.app.domain.model.Playlist
import ir.muse.app.domain.model.Track
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private enum class LibraryTab(val label: String) {
    LIKED("لایک‌شده‌ها"),
    RECENT("اخیراً"),
    PLAYLISTS("پلی‌لیست‌ها"),
    ARTISTS("هنرمندان"),
}

@Composable
fun LibraryScreen(
    musicRepository: MusicRepository,
    currentTrackId: String?,
    onPlayTrack: (Track, List<Track>) -> Unit,
    isGuest: Boolean = false,
    onSignInClick: (() -> Unit)? = null,
    onOpenPlaylist: (String) -> Unit = {},
    onOpenArtist: (String) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val colorScheme = MaterialTheme.colorScheme
    var activeTab by remember { mutableStateOf(LibraryTab.LIKED) }
    var likedTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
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
            likedTracks = emptyList()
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
        (likesRes as Result<List<Track>>).onSuccess { likedTracks = it }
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
                            musicRepository.createPlaylist(trimmed).onSuccess {
                                playlists = listOf(it) + playlists
                                newPlaylistName = ""
                                showCreateDialog = false
                                activeTab = LibraryTab.PLAYLISTS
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
            // Horizontally scrollable pill tabs
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(LibraryTab.entries) { tab ->
                    val selected = tab == activeTab
                    val count = when (tab) {
                        LibraryTab.LIKED -> likedTracks.size
                        LibraryTab.RECENT -> recentTracks.size
                        LibraryTab.PLAYLISTS -> playlists.size
                        LibraryTab.ARTISTS -> artists.size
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

                activeTab == LibraryTab.LIKED && likedTracks.isEmpty() -> {
                    MuseEmptyState(
                        title = "آهنگ لایک‌شده‌ای نداری",
                        subtitle = "آهنگ‌های مورد علاقه‌ات را لایک کن تا اینجا نمایش داده شوند",
                    )
                }

                activeTab == LibraryTab.RECENT && recentTracks.isEmpty() -> {
                    MuseEmptyState(
                        title = "هنوز آهنگی پخش نکرده‌ای",
                        subtitle = "آهنگ‌هایی که اخیراً گوش دادی اینجا نمایش داده می‌شوند",
                    )
                }

                activeTab == LibraryTab.PLAYLISTS && playlists.isEmpty() -> {
                    MuseEmptyState(
                        title = "هنوز پلی‌لیستی نساخته‌ای",
                        subtitle = "با دکمه + اولین پلی‌لیست خودت را بساز",
                    )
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
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenArtist(artist.id) }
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
                                    Text(artist.name, style = MaterialTheme.typography.titleMedium, color = colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${artist.followersCount} دنبال‌کننده", style = MaterialTheme.typography.bodySmall, color = colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }

                activeTab == LibraryTab.LIKED -> {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 168.dp, top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(likedTracks, key = { it.id }) { track ->
                            MuseTrackRow(
                                track = track,
                                isActive = track.id == currentTrackId,
                                onClick = { onPlayTrack(track, likedTracks) },
                                modifier = Modifier.padding(horizontal = 10.dp),
                            )
                        }
                    }
                }

                activeTab == LibraryTab.RECENT -> {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 168.dp, top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(recentTracks, key = { it.id }) { track ->
                            MuseTrackRow(
                                track = track,
                                isActive = track.id == currentTrackId,
                                onClick = { onPlayTrack(track, recentTracks) },
                                modifier = Modifier.padding(horizontal = 10.dp),
                            )
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 168.dp, top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(playlists, key = { it.id }) { pl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenPlaylist(pl.id) }
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MuseArtworkImage(
                                    url = pl.coverUrl,
                                    contentDescription = pl.name,
                                    modifier = Modifier.size(54.dp),
                                    shape = MaterialTheme.shapes.large,
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pl.name, style = MaterialTheme.typography.titleMedium, color = colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${pl.trackCount} آهنگ", style = MaterialTheme.typography.bodySmall, color = colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
