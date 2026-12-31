package ir.muse.app.feature.library

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.platform.LocalHapticFeedback
import ir.muse.app.core.designsystem.MuseHaptics
import ir.muse.app.core.designsystem.bounceClick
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Person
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import android.content.Context
import androidx.media3.common.util.UnstableApi
import ir.muse.app.MuseApplication
import ir.muse.app.core.designsystem.MuseAddToPlaylistDialog
import ir.muse.app.core.designsystem.MuseArtworkImage
import ir.muse.app.core.designsystem.MuseEmptyState
import ir.muse.app.core.designsystem.MuseErrorState
import ir.muse.app.core.designsystem.MuseOfflineBanner
import ir.muse.app.core.designsystem.MuseOfflineTracksView
import ir.muse.app.core.designsystem.MusePlaylistCover
import ir.muse.app.core.designsystem.MuseSectionHeader
import ir.muse.app.core.designsystem.MuseShimmerBox
import ir.muse.app.core.designsystem.MuseTrackActionsSheet
import ir.muse.app.core.designsystem.MuseTrackRow
import ir.muse.app.data.music.MusicRepository
import ir.muse.app.data.music.OfflineTrackStore
import ir.muse.app.data.music.formatCachedBytes
import ir.muse.app.domain.model.Album
import ir.muse.app.domain.model.Artist
import ir.muse.app.domain.model.Playlist
import ir.muse.app.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class LibraryTab(val label: String) {
    ALL("همه"),
    OFFLINE("آفلاین"),
    PLAYLISTS("پلی‌لیست‌ها"),
    FAVORITES("موردعلاقه‌ها"),
    ARTISTS("هنرمندان"),
    ALBUMS("آلبوم‌ها"),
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
    onOpenTrack: ((Track) -> Unit)? = null,
    isOnline: Boolean = true,
    offlineCacheLimitMb: Int = ir.muse.app.core.datastore.UserPreferencesStore.DEFAULT_OFFLINE_CACHE_LIMIT_MB,
    onChangeOfflineCacheLimitMb: ((Int) -> Unit)? = null,
    onClearAllOffline: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme
    val likedIds by musicRepository.likedTrackIds.collectAsState()
    val offlineTracks by musicRepository.offlineTracks.collectAsState()
    val offlineTrackSizes by musicRepository.offlineTrackSizes.collectAsState()
    val totalOfflineBytes by musicRepository.totalOfflineBytes.collectAsState()
    var actionTrack by remember { mutableStateOf<Track?>(null) }
    var playlistDialogTrack by remember { mutableStateOf<Track?>(null) }
    var activeTab by remember { mutableStateOf(LibraryTab.ALL) }
    var likedTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var playlists by remember { mutableStateOf<List<Playlist>>(if (isGuest) emptyList() else musicRepository.getCachedPlaylists()) }
    var artists by remember { mutableStateOf<List<Artist>>(emptyList()) }
    var albums by remember { mutableStateOf<List<Album>>(emptyList()) }
    var loading by remember { mutableStateOf(!isGuest && playlists.isEmpty()) }
    var isOfflineFallback by remember { mutableStateOf(!isOnline) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }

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
            onOpenTrack = onOpenTrack,
        )
    }
    playlistDialogTrack?.let { t ->
        MuseAddToPlaylistDialog(
            track = t,
            musicRepository = musicRepository,
            onDismiss = { playlistDialogTrack = null },
        )
    }

    LaunchedEffect(isGuest, reloadKey, isOnline) {
        withContext(Dispatchers.IO) {
            musicRepository.refreshOfflineTracks()
        }
        if (isGuest) {
            likedTracks = emptyList()
            playlists = emptyList()
            artists = emptyList()
            albums = emptyList()
            error = null
            isOfflineFallback = !isOnline
            loading = false
            return@LaunchedEffect
        }
        // Stale-while-revalidate: hydrate cached playlists immediately so Library never blanks out offline
        val cachedPlaylists = musicRepository.getCachedPlaylists()
        if (cachedPlaylists.isNotEmpty() && playlists.isEmpty()) {
            playlists = cachedPlaylists
        }
        loading = playlists.isEmpty() && likedTracks.isEmpty() && artists.isEmpty() && albums.isEmpty()
        error = null
        isOfflineFallback = !isOnline
        coroutineScope {
            val likesDef = async { musicRepository.getLikedTracks() }
            val plDef = async { musicRepository.getMyPlaylists() }
            val arDef = async { musicRepository.getFollowedArtists() }
            val alDef = async { musicRepository.getLikedAlbums() }

            val likesRes = likesDef.await()
            val plRes = plDef.await()
            val arRes = arDef.await()
            val alRes = alDef.await()

            likesRes.onSuccess { likedTracks = it }
            plRes.onSuccess { playlists = it }
            arRes.onSuccess { artists = it }
            alRes.onSuccess { albums = it }

            val allRemoteFailed = likesRes.isFailure && arRes.isFailure && alRes.isFailure
            if (!isOnline || allRemoteFailed) {
                isOfflineFallback = true
            }
            if (likesRes.isFailure && plRes.isFailure && arRes.isFailure && alRes.isFailure) {
                // Only show an error screen if there is truly no cached playlist or offline audio content
                if (playlists.isEmpty() && offlineTracks.isEmpty()) {
                    error = likesRes.exceptionOrNull()?.message ?: "خطا در دریافت کتابخانه"
                }
            }
        }
        loading = false
    }

    // Keep likedTracks preview synced when user toggles likes elsewhere or inside Library
    LaunchedEffect(likedIds, loading) {
        if (!isGuest && !loading) {
            val currentIds = likedTracks.map { it.id }.toSet()
            val hasRemoved = currentIds.any { it !in likedIds }
            val hasAdded = likedIds.any { it !in currentIds }
            if (hasRemoved) {
                likedTracks = likedTracks.filter { it.id in likedIds }
            }
            if (hasAdded) {
                musicRepository.getLikedTracks().onSuccess { likedTracks = it }
            }
        }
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
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colorScheme.primary,
                        contentColor = colorScheme.onPrimary,
                    ),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(if (creating) "در حال ساخت..." else "ساختن")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showCreateDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("انصراف", color = colorScheme.onSurfaceVariant)
                }
            },
        )
    }

    PullToRefreshBox(
        isRefreshing = loading && (playlists.isNotEmpty() || likedTracks.isNotEmpty() || artists.isNotEmpty() || albums.isNotEmpty()),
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
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "ساخت پلی‌لیست",
                            tint = colorScheme.primary,
                        )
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
                        "در حالت مهمان می‌توانی آزادانه موسیقی گوش کنی. برای ذخیره لایک‌ها، دنبال کردن هنرمندان و ساخت پلی‌لیست وارد حساب شو.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    if (onSignInClick != null) {
                        Button(
                            onClick = onSignInClick,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colorScheme.primary,
                                contentColor = colorScheme.onPrimary,
                            ),
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                        ) {
                            Text("ورود / ثبت‌نام", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            } else {
                val chipHaptics = LocalHapticFeedback.current
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(LibraryTab.entries, key = { it.name }) { tab ->
                        val selected = tab == activeTab
                        val chipBg by animateColorAsState(
                            targetValue = if (selected) colorScheme.primary else colorScheme.surfaceContainerHigh,
                            animationSpec = tween(200),
                            label = "lib_chip_bg",
                        )
                        val chipFg by animateColorAsState(
                            targetValue = if (selected) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                            animationSpec = tween(200),
                            label = "lib_chip_fg",
                        )
                        val count = when (tab) {
                            LibraryTab.ALL -> 0
                            LibraryTab.OFFLINE -> offlineTracks.size
                            LibraryTab.PLAYLISTS -> playlists.size
                            LibraryTab.FAVORITES -> maxOf(likedIds.size, likedTracks.size)
                            LibraryTab.ARTISTS -> artists.size
                            LibraryTab.ALBUMS -> albums.size
                        }
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .bounceClick(pressedScale = 0.94f)
                                .clip(CircleShape)
                                .background(chipBg)
                                .clickable {
                                    if (!selected) MuseHaptics.tick(chipHaptics)
                                    activeTab = tab
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = chipFg,
                            )
                            if (count > 0) {
                                Text(
                                    text = count.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = chipFg.copy(alpha = if (selected) 0.85f else 0.78f),
                                )
                            }
                        }
                    }
                }

                if (isOfflineFallback && activeTab != LibraryTab.OFFLINE) {
                    MuseOfflineBanner(
                        onRetry = { reloadKey++ },
                        modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
                    )
                }

                when {
                    loading && activeTab != LibraryTab.OFFLINE -> {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            repeat(5) {
                                MuseShimmerBox(Modifier.fillMaxWidth().height(64.dp), MaterialTheme.shapes.large)
                            }
                        }
                    }

                    error != null && activeTab != LibraryTab.OFFLINE && playlists.isEmpty() && offlineTracks.isEmpty() -> {
                        MuseErrorState(message = error.orEmpty(), onRetry = { reloadKey++ })
                    }

                    else -> {
                        Crossfade(
                            targetState = activeTab,
                            animationSpec = tween(durationMillis = 180),
                            label = "libraryTab",
                            modifier = Modifier.weight(1f),
                        ) { tab ->
                            when (tab) {
                                LibraryTab.OFFLINE -> {
                                    LazyColumn(
                                        contentPadding = PaddingValues(bottom = 168.dp, top = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        item(key = "offline_full_view") {
                                            MuseOfflineTracksView(
                                                tracks = offlineTracks,
                                                cachedSizes = offlineTrackSizes,
                                                totalCachedBytes = totalOfflineBytes,
                                                currentTrackId = currentTrackId,
                                                likedIds = likedIds,
                                                onPlayTrack = onPlayTrack,
                                                onToggleLike = { t -> scope.launch { musicRepository.toggleLikeTrack(t) } },
                                                onRemoveTrack = { t ->
                                                    scope.launch(Dispatchers.IO) {
                                                        evictMedia3CachedTrack(context, t.id)
                                                        musicRepository.removeOfflineTrack(t.id)
                                                    }
                                                },
                                                onMoreClick = { t -> actionTrack = t },
                                                cacheLimitMb = offlineCacheLimitMb,
                                                onChangeCacheLimitMb = onChangeOfflineCacheLimitMb,
                                                onClearAll = onClearAllOffline,
                                            )
                                        }
                                    }
                                }

                                LibraryTab.ALL -> {
                                    val likedCount = maxOf(likedIds.size, likedTracks.size)
                                    val hasAnyContent = likedCount > 0 ||
                                        offlineTracks.isNotEmpty() ||
                                        playlists.isNotEmpty() ||
                                        artists.isNotEmpty() ||
                                        albums.isNotEmpty()

                                    LazyColumn(
                                        contentPadding = PaddingValues(bottom = 168.dp, top = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        // 0) Offline tracks quick entry card
                                        if (offlineTracks.isNotEmpty()) {
                                            item(key = "offline_summary_row") {
                                                OfflinePlaylistRow(
                                                    count = offlineTracks.size,
                                                    totalBytes = totalOfflineBytes,
                                                    limitMb = offlineCacheLimitMb,
                                                    onClick = { activeTab = LibraryTab.OFFLINE },
                                                )
                                            }
                                        }

                                        // 1) Liked tracks preview
                                        item(key = "all_favorites_header") {
                                            MuseSectionHeader(
                                                title = "موردعلاقه‌ها",
                                                actionLabel = if (likedTracks.isNotEmpty()) "مشاهده همه" else null,
                                                onActionClick = if (likedTracks.isNotEmpty()) {
                                                    { activeTab = LibraryTab.FAVORITES }
                                                } else {
                                                    null
                                                },
                                            )
                                        }
                                        item(key = "favorites_playlist") {
                                            FavoritesPlaylistRow(
                                                count = likedCount,
                                                onClick = onOpenFavorites,
                                            )
                                        }
                                        if (likedTracks.isNotEmpty()) {
                                            items(likedTracks.distinctBy { it.id }.take(3), key = { "fav_prev_${it.id}" }) { track ->
                                                MuseTrackRow(
                                                    track = track,
                                                    isActive = track.id == currentTrackId,
                                                    isLiked = likedIds.contains(track.id),
                                                    onToggleLike = { scope.launch { musicRepository.toggleLikeTrack(track) } },
                                                    onMoreClick = { actionTrack = track },
                                                    onClick = { onPlayTrack(track, likedTracks) },
                                                    modifier = Modifier.padding(horizontal = 10.dp),
                                                )
                                            }
                                        }

                                        // 2) Playlists preview
                                        if (playlists.isNotEmpty()) {
                                            item(key = "all_playlists_header") {
                                                Spacer(Modifier.height(6.dp))
                                                MuseSectionHeader(
                                                    title = "پلی‌لیست‌ها",
                                                    actionLabel = if (playlists.size > 4) "مشاهده همه" else null,
                                                    onActionClick = if (playlists.size > 4) {
                                                        { activeTab = LibraryTab.PLAYLISTS }
                                                    } else {
                                                        null
                                                    },
                                                )
                                            }
                                            items(playlists.distinctBy { it.id }.take(4), key = { "pl_${it.id}" }) { pl ->
                                                PlaylistRowItem(
                                                    playlist = pl,
                                                    onClick = { onOpenPlaylist(pl.id) },
                                                )
                                            }
                                        }

                                        // 3) Followed artists horizontal shelf
                                        if (artists.isNotEmpty()) {
                                            item(key = "all_artists_header") {
                                                Spacer(Modifier.height(6.dp))
                                                MuseSectionHeader(
                                                    title = "هنرمندان دنبال‌شده",
                                                    actionLabel = if (artists.size > 3) "مشاهده همه" else null,
                                                    onActionClick = if (artists.size > 3) {
                                                        { activeTab = LibraryTab.ARTISTS }
                                                    } else {
                                                        null
                                                    },
                                                )
                                            }
                                            item(key = "all_artists_shelf") {
                                                LazyRow(
                                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                                ) {
                                                    items(artists.distinctBy { it.id }, key = { "ar_card_${it.id}" }) { artist ->
                                                        Column(
                                                            modifier = Modifier
                                                                .width(88.dp)
                                                                .clip(RoundedCornerShape(14.dp))
                                                                .clickable {
                                                                    if (artist.id.isNotBlank()) onOpenArtist(artist.id)
                                                                }
                                                                .padding(vertical = 4.dp),
                                                            horizontalAlignment = Alignment.CenterHorizontally,
                                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                                        ) {
                                                            MuseArtworkImage(
                                                                url = artist.imageUrl,
                                                                contentDescription = artist.name,
                                                                modifier = Modifier.size(80.dp),
                                                                shape = CircleShape,
                                                                iconSize = 28.dp,
                                                                fallbackIcon = Icons.Rounded.Person,
                                                            )
                                                            Text(
                                                                text = artist.name,
                                                                style = MaterialTheme.typography.labelMedium,
                                                                color = colorScheme.onSurface,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                                textAlign = TextAlign.Center,
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        // 4) Saved albums horizontal shelf
                                        if (albums.isNotEmpty()) {
                                            item(key = "all_albums_header") {
                                                Spacer(Modifier.height(6.dp))
                                                MuseSectionHeader(
                                                    title = "آلبوم‌های ذخیره‌شده",
                                                    actionLabel = if (albums.size > 3) "مشاهده همه" else null,
                                                    onActionClick = if (albums.size > 3) {
                                                        { activeTab = LibraryTab.ALBUMS }
                                                    } else {
                                                        null
                                                    },
                                                )
                                            }
                                            item(key = "all_albums_shelf") {
                                                LazyRow(
                                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                ) {
                                                    items(albums.distinctBy { it.id }, key = { "al_card_${it.id}" }) { album ->
                                                        Column(
                                                            modifier = Modifier
                                                                .width(128.dp)
                                                                .clip(RoundedCornerShape(16.dp))
                                                                .clickable {
                                                                    if (album.id.isNotBlank()) onOpenAlbum?.invoke(album.id)
                                                                }
                                                                .padding(vertical = 4.dp),
                                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                                        ) {
                                                            MuseArtworkImage(
                                                                url = album.coverUrl,
                                                                contentDescription = album.title,
                                                                modifier = Modifier.size(128.dp),
                                                                shape = RoundedCornerShape(16.dp),
                                                                iconSize = 32.dp,
                                                                fallbackIcon = Icons.Rounded.Album,
                                                            )
                                                            Text(
                                                                text = album.title,
                                                                style = MaterialTheme.typography.labelLarge,
                                                                color = colorScheme.onSurface,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                            )
                                                            if (album.artistName.isNotBlank()) {
                                                                Text(
                                                                    text = album.artistName,
                                                                    style = MaterialTheme.typography.bodySmall,
                                                                    color = colorScheme.onSurfaceVariant,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis,
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        if (!hasAnyContent) {
                                            item(key = "all_empty") {
                                                MuseEmptyState(
                                                    title = "کتابخانه تو هنوز خالی است",
                                                    subtitle = "آهنگ‌های موردعلاقه‌ات را لایک کن، هنرمندان را دنبال کن یا یک پلی‌لیست بساز",
                                                    actionLabel = "ساخت پلی‌لیست",
                                                    onAction = { showCreateDialog = true },
                                                )
                                            }
                                        }
                                    }
                                }

                                LibraryTab.PLAYLISTS -> {
                                    LazyColumn(
                                        contentPadding = PaddingValues(bottom = 168.dp, top = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        item(key = "favorites_playlist_tab") {
                                            FavoritesPlaylistRow(
                                                count = maxOf(likedIds.size, likedTracks.size),
                                                onClick = onOpenFavorites,
                                            )
                                        }
                                        if (playlists.isEmpty()) {
                                            item(key = "pl_empty") {
                                                MuseEmptyState(
                                                    title = "پلی‌لیستی نداری",
                                                    subtitle = "اولین پلی‌لیست شخصی خودت را بساز",
                                                    actionLabel = "ساخت پلی‌لیست",
                                                    onAction = { showCreateDialog = true },
                                                )
                                            }
                                        } else {
                                            items(playlists.distinctBy { it.id }, key = { it.id }) { pl ->
                                                PlaylistRowItem(
                                                    playlist = pl,
                                                    onClick = { onOpenPlaylist(pl.id) },
                                                )
                                            }
                                        }
                                    }
                                }

                                LibraryTab.FAVORITES -> {
                                    if (likedTracks.isEmpty()) {
                                        if (isOfflineFallback) {
                                            MuseEmptyState(
                                                title = "اتصال به اینترنت برقرار نیست",
                                                subtitle = "برای مشاهده آهنگ‌های پسندیده، اینترنت را متصل کنید یا دوباره تلاش کنید",
                                                actionLabel = "تلاش مجدد",
                                                onAction = { reloadKey++ },
                                            )
                                        } else {
                                            MuseEmptyState(
                                                title = "هنوز آهنگی لایک نکرده‌ای",
                                                subtitle = "با لمس آیکون قلب روی هر آهنگ، اینجا ذخیره می‌شود",
                                            )
                                        }
                                    } else {
                                        LazyColumn(
                                            contentPadding = PaddingValues(bottom = 168.dp, top = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            items(likedTracks.distinctBy { it.id }, key = { "fav_${it.id}" }) { track ->
                                                MuseTrackRow(
                                                    track = track,
                                                    isActive = track.id == currentTrackId,
                                                    isLiked = likedIds.contains(track.id),
                                                    onToggleLike = { scope.launch { musicRepository.toggleLikeTrack(track) } },
                                                    onMoreClick = { actionTrack = track },
                                                    onClick = { onPlayTrack(track, likedTracks) },
                                                    modifier = Modifier.padding(horizontal = 10.dp),
                                                )
                                            }
                                        }
                                    }
                                }

                                LibraryTab.ARTISTS -> {
                                    if (artists.isEmpty()) {
                                        if (isOfflineFallback) {
                                            MuseEmptyState(
                                                title = "اتصال به اینترنت برقرار نیست",
                                                subtitle = "برای مشاهده هنرمندان دنبال‌شده، اینترنت را متصل کنید یا دوباره تلاش کنید",
                                                actionLabel = "تلاش مجدد",
                                                onAction = { reloadKey++ },
                                            )
                                        } else {
                                            MuseEmptyState(
                                                title = "هنرمندی دنبال نکرده‌ای",
                                                subtitle = "هنرمندان مورد علاقه‌ات را از جستجو پیدا و دنبال کن",
                                            )
                                        }
                                    } else {
                                        LazyColumn(
                                            contentPadding = PaddingValues(bottom = 168.dp, top = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            items(artists.distinctBy { it.id }, key = { "ar_${it.id}" }) { artist ->
                                                ArtistRowItem(
                                                    artist = artist,
                                                    onClick = {
                                                        if (artist.id.isNotBlank()) onOpenArtist(artist.id)
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }

                                LibraryTab.ALBUMS -> {
                                    if (albums.isEmpty()) {
                                        if (isOfflineFallback) {
                                            MuseEmptyState(
                                                title = "اتصال به اینترنت برقرار نیست",
                                                subtitle = "برای مشاهده آلبوم‌های ذخیره‌شده، اینترنت را متصل کنید یا دوباره تلاش کنید",
                                                actionLabel = "تلاش مجدد",
                                                onAction = { reloadKey++ },
                                            )
                                        } else {
                                            MuseEmptyState(
                                                title = "آلبومی ذخیره نکرده‌ای",
                                                subtitle = "آلبوم‌های مورد علاقه‌ات اینجا نمایش داده می‌شوند",
                                            )
                                        }
                                    } else {
                                        LazyColumn(
                                            contentPadding = PaddingValues(bottom = 168.dp, top = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            items(albums.distinctBy { it.id }, key = { "al_${it.id}" }) { album ->
                                                AlbumRowItem(
                                                    album = album,
                                                    onClick = {
                                                        if (album.id.isNotBlank()) onOpenAlbum?.invoke(album.id)
                                                    },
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
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
private fun evictMedia3CachedTrack(context: Context, trackId: String) {
    runCatching {
        (context.applicationContext as? MuseApplication)
            ?.container
            ?.audioCache
            ?.removeResource(trackId)
    }
}

@Composable
private fun OfflinePlaylistRow(
    count: Int,
    totalBytes: Long,
    limitMb: Int,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(MaterialTheme.shapes.large)
                .background(colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.CloudDone,
                contentDescription = "آهنگ‌های آفلاین",
                tint = colorScheme.onPrimaryContainer,
                modifier = Modifier.size(26.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "آهنگ‌های آفلاین",
                style = MaterialTheme.typography.titleMedium,
                color = colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = buildString {
                append("$count آهنگ آماده پخش")
                if (totalBytes > 0L) {
                    append(" • ")
                    append(formatCachedBytes(totalBytes))
                    append(" / ")
                    append(
                        if (limitMb <= 0) "نامحدود"
                        else formatCachedBytes(limitMb.toLong() * 1024L * 1024L),
                    )
                }
            }
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
            )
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
            .heightIn(min = 64.dp)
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
            .heightIn(min = 64.dp)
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
            .heightIn(min = 64.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MuseArtworkImage(
            url = artist.imageUrl,
            contentDescription = artist.name,
            modifier = Modifier.size(54.dp),
            shape = CircleShape,
            iconSize = 24.dp,
            fallbackIcon = Icons.Rounded.Person,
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
            val sub = if (artist.followersCount > 0) {
                "${artist.followersCount} دنبال‌کننده"
            } else {
                "هنرمند دنبال‌شده"
            }
            Text(
                text = sub,
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AlbumRowItem(
    album: Album,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MuseArtworkImage(
            url = album.coverUrl,
            contentDescription = album.title,
            modifier = Modifier.size(54.dp),
            shape = RoundedCornerShape(14.dp),
            iconSize = 24.dp,
            fallbackIcon = Icons.Rounded.Album,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = album.title,
                style = MaterialTheme.typography.titleMedium,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(
                album.artistName.takeIf { it.isNotBlank() },
                album.releaseYear?.toString(),
            ).joinToString(" • ").ifBlank { "آلبوم ذخیره‌شده" }
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
