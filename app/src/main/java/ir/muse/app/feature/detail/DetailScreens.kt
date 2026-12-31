package ir.muse.app.feature.detail

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ir.muse.app.core.designsystem.DangerCoral
import ir.muse.app.core.designsystem.MuseAddToPlaylistDialog
import ir.muse.app.core.designsystem.MuseArtworkImage
import ir.muse.app.core.designsystem.MuseEmptyState
import ir.muse.app.core.designsystem.MuseErrorState
import ir.muse.app.core.designsystem.MusePlaylistCover
import ir.muse.app.core.designsystem.MuseSectionHeader
import ir.muse.app.core.designsystem.MuseShimmerBox
import ir.muse.app.core.designsystem.MuseTrackActionsSheet
import ir.muse.app.core.designsystem.MuseTrackRow
import ir.muse.app.core.designsystem.formatDuration
import ir.muse.app.data.music.MusicRepository
import ir.muse.app.domain.model.Album
import ir.muse.app.domain.model.Artist
import ir.muse.app.domain.model.Track
import kotlinx.coroutines.launch

sealed interface DetailTarget {
    data class Album(val id: String) : DetailTarget
    data class Artist(val id: String) : DetailTarget
    data class Track(
        val id: String,
        val seedTrack: ir.muse.app.domain.model.Track? = null,
    ) : DetailTarget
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
    onOpenTrack: ((Track) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val colorScheme = MaterialTheme.colorScheme
    val snackbarHostState = remember { SnackbarHostState() }
    val likedIds by musicRepository.likedTrackIds.collectAsState()
    val followedArtistIds by musicRepository.followedArtistIds.collectAsState()

    var actionTrack by remember { mutableStateOf<Track?>(null) }
    var playlistDialogTrack by remember { mutableStateOf<Track?>(null) }

    var title by remember(target) {
        mutableStateOf(
            when (target) {
                is DetailTarget.Track -> target.seedTrack?.title.orEmpty()
                else -> ""
            },
        )
    }
    var subtitle by remember(target) {
        mutableStateOf(
            when (target) {
                is DetailTarget.Track -> target.seedTrack?.artistName.orEmpty()
                else -> ""
            },
        )
    }
    var playlistDescription by remember(target) { mutableStateOf("") }
    var playlistIsPublic by remember(target) { mutableStateOf(true) }
    var coverUrl by remember(target) {
        mutableStateOf(
            when (target) {
                is DetailTarget.Track -> target.seedTrack?.coverUrl
                else -> null
            },
        )
    }
    var tracks by remember(target) { mutableStateOf<List<Track>>(emptyList()) }
    var artistDetail by remember(target) { mutableStateOf<Artist?>(null) }
    var artistAlbums by remember(target) { mutableStateOf<List<Album>>(emptyList()) }
    var similarArtists by remember(target) { mutableStateOf<List<Artist>>(emptyList()) }
    var bioExpanded by remember(target) { mutableStateOf(false) }
    var followLoading by remember(target) { mutableStateOf(false) }
    var followerDelta by remember(target) { mutableIntStateOf(0) }
    var trackDetail by remember(target) {
        mutableStateOf(
            when (target) {
                is DetailTarget.Track -> target.seedTrack
                else -> null
            },
        )
    }
    var loading by remember(target) {
        mutableStateOf(
            when (target) {
                is DetailTarget.Track -> target.seedTrack == null
                else -> true
            },
        )
    }
    var loadingMore by remember(target) { mutableStateOf(false) }
    var hasMoreNewReleases by remember(target) { mutableStateOf(false) }
    var newReleasesCursor by remember(target) { mutableStateOf<String?>(null) }
    var error by remember(target) { mutableStateOf<String?>(null) }
    var retryKey by remember { mutableIntStateOf(0) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameText by remember(title) { mutableStateOf(title) }
    var suggestedTracks by remember(target) { mutableStateOf<List<Track>>(emptyList()) }
    var addingTrackIds by remember(target) { mutableStateOf<Set<String>>(emptySet()) }

    val isArtist = target is DetailTarget.Artist
    val isTrack = target is DetailTarget.Track
    val isFollowing = if (target is DetailTarget.Artist) {
        followedArtistIds.contains(target.id)
    } else {
        false
    }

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
            suggestedTracks = pool
                .filter { it.id.isNotBlank() && it.id !in existing }
                .distinctBy { it.id }
                .take(8)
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
                            ).onSuccess { title = it.name.ifBlank { trimmed } }
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("ذخیره", color = colorScheme.primary)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showRenameDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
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
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        scope.launch {
                            musicRepository.deletePlaylist(target.id).onSuccess { onBack() }
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("حذف", color = DangerCoral)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirm = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("انصراف", color = colorScheme.onSurfaceVariant)
                }
            },
        )
    }

    LaunchedEffect(target, retryKey) {
        if (target !is DetailTarget.Track || target.seedTrack == null) {
            loading = true
        }
        error = null
        when (target) {
            is DetailTarget.Album -> musicRepository.getAlbumDetail(target.id)
                .onSuccess { (album, list) ->
                    title = album.title
                    subtitle = listOfNotNull(
                        album.artistName.takeIf { it.isNotBlank() },
                        album.releaseYear?.toString(),
                    ).joinToString(" • ")
                    coverUrl = album.coverUrl
                    tracks = list.distinctBy { it.id }
                }
                .onFailure { error = it.message ?: "خطا در دریافت آلبوم" }

            is DetailTarget.Artist -> {
                followerDelta = 0
                if (!isGuest) {
                    launch { musicRepository.getFollowedArtists() }
                }
                musicRepository.getArtistDetailFull(target.id)
                    .onSuccess { data ->
                        artistDetail = data.artist
                        title = data.artist.name
                        subtitle = formatFollowerSubtitle(
                            followersCount = data.artist.followersCount,
                            monthlyListeners = data.artist.monthlyListeners,
                        )
                        coverUrl = data.artist.imageUrl
                        tracks = data.topTracks.distinctBy { it.id }
                        artistAlbums = data.albums
                        similarArtists = data.similarArtists
                    }
                    .onFailure { error = it.message ?: "خطا در دریافت هنرمند" }
            }

            is DetailTarget.Track -> {
                musicRepository.getTrackDetail(target.id, target.seedTrack)
                    .onSuccess { resolved ->
                        trackDetail = resolved
                        title = resolved.title
                        subtitle = resolved.artistName
                        coverUrl = resolved.coverUrl
                        val similar = musicRepository.getSimilarTracks(resolved.id, limit = 10)
                            .getOrDefault(emptyList())
                            .filterNot { it.id == resolved.id }
                        tracks = similar
                    }
                    .onFailure { err ->
                        if (target.seedTrack == null) {
                            error = err.message ?: "آهنگ یافت نشد"
                        }
                    }
            }

            is DetailTarget.Playlist -> {
                musicRepository.getCachedPlaylistDetail(target.id)?.let { cached ->
                    title = cached.name
                    playlistDescription = cached.description
                    playlistIsPublic = cached.isPublic
                    val distinctTracks = cached.tracks.distinctBy { it.id }
                    subtitle = "${distinctTracks.size} آهنگ • ${if (cached.isPublic) "عمومی" else "خصوصی"}"
                    coverUrl = cached.coverUrl
                    tracks = distinctTracks
                    loading = false
                }
                musicRepository.getPlaylist(target.id)
                    .onSuccess { pl ->
                        title = pl.name
                        playlistDescription = pl.description
                        playlistIsPublic = pl.isPublic
                        val distinctTracks = pl.tracks.distinctBy { it.id }
                        subtitle = "${distinctTracks.size} آهنگ • ${if (pl.isPublic) "عمومی" else "خصوصی"}"
                        coverUrl = pl.coverUrl
                        tracks = distinctTracks
                        error = null
                    }
                    .onFailure {
                        if (tracks.isEmpty() && title.isBlank()) {
                            error = it.message ?: "خطا در دریافت پلی‌لیست"
                        }
                    }
            }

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

    val handleToggleFollow: () -> Unit = {
        if (target is DetailTarget.Artist && !followLoading && !isGuest) {
            val artistId = artistDetail?.id?.takeIf { it.isNotBlank() } ?: target.id
            val prevFollowing = isFollowing
            followLoading = true
            followerDelta += if (prevFollowing) -1 else 1
            scope.launch {
                musicRepository.toggleFollowArtist(artistId, prevFollowing)
                    .onFailure { err ->
                        followerDelta -= if (prevFollowing) -1 else 1
                        snackbarHostState.showSnackbar(
                            message = err.message ?: "خطا در تغییر وضعیت دنبال کردن. دوباره تلاش کنید.",
                        )
                    }
                followLoading = false
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        colorScheme.primary.copy(alpha = if (isArtist) 0.22f else 0.14f),
                        colorScheme.background,
                        colorScheme.background,
                    ),
                ),
            )
            .then(if (isArtist) Modifier else Modifier.statusBarsPadding()),
    ) {
        val viewState = when {
            loading -> 0
            error != null -> 1
            else -> 2
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar (stacked for non-artist screens; floating overlay for Artist hero below)
            if (!isArtist) {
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
                            .background(colorScheme.surfaceContainerHigh),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "بازگشت",
                            tint = colorScheme.onSurface,
                        )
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
                                        ).onSuccess {
                                            snackbarHostState.showSnackbar(
                                                message = if (nextPublic) "پلی‌لیست عمومی شد" else "پلی‌لیست خصوصی شد",
                                                duration = SnackbarDuration.Short,
                                            )
                                        }.onFailure {
                                            playlistIsPublic = !nextPublic
                                            subtitle = "${tracks.size} آهنگ • ${if (!nextPublic) "عمومی" else "خصوصی"}"
                                            snackbarHostState.showSnackbar(
                                                message = "تغییر وضعیت پلی‌لیست انجام نشد",
                                                duration = SnackbarDuration.Short,
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(colorScheme.surfaceContainerHigh),
                            ) {
                                Icon(
                                    imageVector = if (playlistIsPublic) Icons.Rounded.Public else Icons.Rounded.Lock,
                                    contentDescription = if (playlistIsPublic) "تبدیل به خصوصی" else "تبدیل به عمومی",
                                    tint = if (playlistIsPublic) colorScheme.primary else colorScheme.onSurfaceVariant,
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
                                    .background(colorScheme.surfaceContainerHigh),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "تغییر نام پلی‌لیست",
                                    tint = colorScheme.onSurface,
                                )
                            }
                            IconButton(
                                onClick = { showDeleteConfirm = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(colorScheme.surfaceContainerHigh),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "حذف پلی‌لیست",
                                    tint = colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }

            Crossfade(
                targetState = viewState,
                animationSpec = tween(durationMillis = 200),
                label = "detailContent",
                modifier = Modifier.weight(1f),
            ) { state ->
                when (state) {
                    0 -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            MuseShimmerBox(
                                Modifier.size(if (isArtist) 156.dp else 172.dp),
                                if (isArtist) CircleShape else MaterialTheme.shapes.extraLarge,
                            )
                            MuseShimmerBox(Modifier.fillMaxWidth(0.55f).height(26.dp), MaterialTheme.shapes.medium)
                            MuseShimmerBox(Modifier.fillMaxWidth(0.35f).height(16.dp), MaterialTheme.shapes.small)
                            Spacer(Modifier.height(4.dp))
                            repeat(4) {
                                MuseShimmerBox(Modifier.fillMaxWidth().height(60.dp), MaterialTheme.shapes.large)
                            }
                        }
                    }

                    1 -> {
                        MuseErrorState(message = error.orEmpty(), onRetry = { retryKey++ })
                    }

                    else -> when (target) {
                        is DetailTarget.Artist -> {
                            val artist = artistDetail
                            val displayFollowers = ((artist?.followersCount ?: 0) + followerDelta).coerceAtLeast(0)
                            val displaySubtitle = formatFollowerSubtitle(
                                followersCount = displayFollowers,
                                monthlyListeners = artist?.monthlyListeners ?: 0L,
                            )
                            val artistListState = rememberLazyListState()
                            val density = LocalDensity.current
                            val heroHeight = 420.dp
                            val heroHeightPx = with(density) { heroHeight.toPx() }
                            val scrollOffsetPx by remember {
                                derivedStateOf {
                                    if (artistListState.firstVisibleItemIndex == 0) {
                                        artistListState.firstVisibleItemScrollOffset.toFloat()
                                    } else {
                                        heroHeightPx
                                    }
                                }
                            }
                            val collapseFraction by remember {
                                derivedStateOf {
                                    (scrollOffsetPx / (heroHeightPx * 0.72f)).coerceIn(0f, 1f)
                                }
                            }
                            val topBarTitleAlpha by remember {
                                derivedStateOf {
                                    ((collapseFraction - 0.58f) / 0.32f).coerceIn(0f, 1f)
                                }
                            }

                            Box(modifier = Modifier.fillMaxSize()) {
                                // Fixed parallax cover pinned behind the scrolling sheet
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(heroHeight)
                                        .align(Alignment.TopCenter)
                                        .clipToBounds()
                                        .background(colorScheme.surfaceContainerLow),
                                ) {
                                    MuseArtworkImage(
                                        url = upgradeHighResArtistUrl(coverUrl),
                                        contentDescription = title,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer {
                                                val scale = 1f + collapseFraction * 0.08f
                                                scaleX = scale
                                                scaleY = scale
                                                translationY = -(scrollOffsetPx * 0.28f)
                                                alpha = 1f - collapseFraction * 0.40f
                                            },
                                        shape = RoundedCornerShape(0.dp),
                                        iconSize = 96.dp,
                                        fallbackIcon = Icons.Rounded.Person,
                                    )
                                    // Atmospheric top + deep bottom scrim
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.verticalGradient(
                                                    0f to Color.Black.copy(alpha = 0.34f),
                                                    0.28f to Color.Transparent,
                                                    0.60f to colorScheme.background.copy(alpha = 0.42f),
                                                    0.90f to colorScheme.background.copy(alpha = 0.88f),
                                                    1f to colorScheme.background,
                                                ),
                                            ),
                                    )
                                    // Smooth fade-to-background dimmer as sheet glides over
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer { alpha = collapseFraction * 0.65f }
                                            .background(colorScheme.background),
                                    )
                                }

                                // Scrolling content gliding smoothly over the fixed parallax cover
                                LazyColumn(
                                    state = artistListState,
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(bottom = 176.dp),
                                    verticalArrangement = Arrangement.spacedBy(0.dp),
                                ) {
                                    // Transparent hero window displaying artist title over the fixed cover
                                    item(key = "artist_hero_overlay") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(352.dp),
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .align(Alignment.BottomStart)
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 20.dp, vertical = 18.dp)
                                                    .graphicsLayer {
                                                        alpha = (1f - collapseFraction * 1.25f).coerceIn(0f, 1f)
                                                        translationY = scrollOffsetPx * 0.14f
                                                    },
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    Text(
                                                        text = title,
                                                        style = MaterialTheme.typography.displaySmall.copy(
                                                            textDirection = TextDirection.Content,
                                                        ),
                                                        color = Color.White,
                                                        fontWeight = FontWeight.Black,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    if (artist?.isVerified == true) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Verified,
                                                            contentDescription = "هنرمند تأییدشده",
                                                            tint = colorScheme.primary,
                                                            modifier = Modifier.size(24.dp),
                                                        )
                                                    }
                                                }
                                                if (displaySubtitle.isNotBlank()) {
                                                    Text(
                                                        text = displaySubtitle,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = Color.White.copy(alpha = 0.84f),
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // Rounded dark sheet header gliding smoothly over the pinned cover
                                    item(key = "artist_sheet_actions") {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                                                .background(colorScheme.background)
                                                .padding(top = 12.dp, bottom = 10.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            // Subtle drag/sheet pill indicator
                                            Box(
                                                modifier = Modifier
                                                    .width(36.dp)
                                                    .height(4.dp)
                                                    .clip(CircleShape)
                                                    .background(colorScheme.onSurfaceVariant.copy(alpha = 0.28f)),
                                            )

                                            val bio = artist?.bio?.trim()?.takeIf { it.isNotEmpty() }
                                            if (bio != null) {
                                                Text(
                                                    text = bio,
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        textDirection = TextDirection.Content,
                                                    ),
                                                    color = colorScheme.onSurfaceVariant,
                                                    textAlign = TextAlign.Center,
                                                    maxLines = if (bioExpanded) 8 else 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier
                                                        .fillMaxWidth(0.92f)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .clickable { bioExpanded = !bioExpanded }
                                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                                        .animateContentSize(),
                                                )
                                            }

                                            // Clean action row: پخش, رادیو, دنبال کردن
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                if (tracks.isNotEmpty()) {
                                                    Button(
                                                        onClick = { onPlayTrack(tracks.first(), tracks) },
                                                        shape = CircleShape,
                                                        colors = ButtonDefaults.buttonColors(
                                                            containerColor = colorScheme.primary,
                                                            contentColor = colorScheme.onPrimary,
                                                        ),
                                                        contentPadding = PaddingValues(horizontal = 20.dp),
                                                        modifier = Modifier.heightIn(min = 48.dp),
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.PlayArrow,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(20.dp),
                                                        )
                                                        Spacer(Modifier.width(6.dp))
                                                        Text(
                                                            text = "پخش",
                                                            style = MaterialTheme.typography.labelLarge,
                                                            fontWeight = FontWeight.Bold,
                                                        )
                                                    }
                                                    FilledTonalButton(
                                                        onClick = {
                                                            val seed = tracks.first()
                                                            if (onStartRadio != null) {
                                                                onStartRadio(seed)
                                                            } else {
                                                                val shuffled = tracks.shuffled()
                                                                onPlayTrack(shuffled.first(), shuffled)
                                                            }
                                                        },
                                                        shape = CircleShape,
                                                        colors = ButtonDefaults.filledTonalButtonColors(
                                                            containerColor = colorScheme.surfaceContainerHigh,
                                                            contentColor = colorScheme.onSurface,
                                                        ),
                                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                                        modifier = Modifier.heightIn(min = 48.dp),
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.AutoAwesome,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(18.dp),
                                                        )
                                                        Spacer(Modifier.width(6.dp))
                                                        Text(
                                                            text = "رادیو",
                                                            style = MaterialTheme.typography.labelLarge,
                                                        )
                                                    }
                                                }
                                                if (!isGuest) {
                                                    FollowArtistButton(
                                                        isFollowing = isFollowing,
                                                        isLoading = followLoading,
                                                        onClick = handleToggleFollow,
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // Top Tracks list with solid sheet background (zero bleed-through)
                                    if (tracks.isNotEmpty()) {
                                        item(key = "artist_top_tracks_header") {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(colorScheme.background)
                                                    .padding(top = 8.dp, bottom = 6.dp),
                                            ) {
                                                MuseSectionHeader(title = "آهنگ‌های محبوب")
                                            }
                                        }
                                        itemsIndexed(tracks, key = { _, t -> "at_${t.id}" }) { index, track ->
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(colorScheme.background)
                                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                            ) {
                                                ArtistTopTrackRow(
                                                    rank = index + 1,
                                                    track = track,
                                                    isActive = track.id == currentTrackId,
                                                    onPlay = { onPlayTrack(track, tracks) },
                                                    onAddToQueue = onAddToQueue?.let { cb -> { cb(track) } },
                                                    onMoreClick = { actionTrack = track },
                                                )
                                            }
                                        }
                                    } else {
                                        item(key = "artist_tracks_empty") {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(colorScheme.background)
                                                    .padding(vertical = 12.dp),
                                            ) {
                                                MuseEmptyState(
                                                    title = "هنوز آهنگی منتشر نشده",
                                                    subtitle = "به‌زودی آهنگ‌های این هنرمند اضافه می‌شوند",
                                                )
                                            }
                                        }
                                    }

                                    // Horizontal Albums shelf with rounded covers
                                    if (artistAlbums.isNotEmpty()) {
                                        item(key = "artist_albums_header") {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(colorScheme.background)
                                                    .padding(top = 18.dp, bottom = 6.dp),
                                            ) {
                                                MuseSectionHeader(title = "آلبوم‌ها")
                                            }
                                        }
                                        item(key = "artist_albums_shelf") {
                                            LazyRow(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(colorScheme.background),
                                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            ) {
                                                items(artistAlbums.distinctBy { it.id }, key = { "art_alb_${it.id}" }) { album ->
                                                    Column(
                                                        modifier = Modifier
                                                            .width(136.dp)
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
                                                            modifier = Modifier.size(136.dp),
                                                            shape = RoundedCornerShape(16.dp),
                                                            iconSize = 34.dp,
                                                            fallbackIcon = Icons.Rounded.Album,
                                                        )
                                                        Text(
                                                            text = album.title,
                                                            style = MaterialTheme.typography.titleSmall.copy(
                                                                textDirection = TextDirection.Content,
                                                            ),
                                                            color = colorScheme.onSurface,
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                        val typeLabel = when (album.albumType.lowercase()) {
                                                            "single" -> "تک‌آهنگ"
                                                            "ep" -> "EP"
                                                            else -> "آلبوم"
                                                        }
                                                        val meta = listOfNotNull(
                                                            album.releaseYear?.toString(),
                                                            typeLabel,
                                                        ).joinToString(" • ")
                                                        Text(
                                                            text = meta,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Horizontal Similar Artists shelf with circular avatars
                                    if (similarArtists.isNotEmpty()) {
                                        item(key = "artist_similar_header") {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(colorScheme.background)
                                                    .padding(top = 18.dp, bottom = 6.dp),
                                            ) {
                                                MuseSectionHeader(title = "هنرمندان مشابه")
                                            }
                                        }
                                        item(key = "artist_similar_shelf") {
                                            LazyRow(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(colorScheme.background),
                                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                            ) {
                                                items(similarArtists.distinctBy { it.id }, key = { "sim_ar_${it.id}" }) { sim ->
                                                    Column(
                                                        modifier = Modifier
                                                            .width(92.dp)
                                                            .clip(RoundedCornerShape(14.dp))
                                                            .clickable {
                                                                if (sim.id.isNotBlank()) onOpenArtist?.invoke(sim.id)
                                                            }
                                                            .padding(vertical = 4.dp),
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                                    ) {
                                                        MuseArtworkImage(
                                                            url = upgradeHighResArtistUrl(sim.imageUrl),
                                                            contentDescription = sim.name,
                                                            modifier = Modifier.size(88.dp),
                                                            shape = CircleShape,
                                                            iconSize = 28.dp,
                                                            fallbackIcon = Icons.Rounded.Person,
                                                        )
                                                        Text(
                                                            text = sim.name,
                                                            style = MaterialTheme.typography.labelMedium.copy(
                                                                textDirection = TextDirection.Content,
                                                            ),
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

                                    // Solid filler below content so overscroll never flashes the pinned image
                                    item(key = "artist_bottom_cap") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(16.dp)
                                                .background(colorScheme.background),
                                        )
                                    }
                                }

                                // Sticky collapsing top bar with smooth title reveal + pill-to-flat back button
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .fillMaxWidth()
                                        .background(colorScheme.background.copy(alpha = (collapseFraction * 0.96f).coerceIn(0f, 0.96f))),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .statusBarsPadding()
                                            .height(56.dp)
                                            .padding(horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        IconButton(
                                            onClick = onBack,
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    Color.Black.copy(alpha = 0.42f * (1f - collapseFraction)),
                                                ),
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                                contentDescription = "بازگشت",
                                                tint = if (collapseFraction > 0.6f) colorScheme.onSurface else Color.White,
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.titleLarge.copy(
                                                textDirection = TextDirection.Content,
                                            ),
                                            color = colorScheme.onSurface,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .weight(1f)
                                                .graphicsLayer {
                                                    alpha = topBarTitleAlpha
                                                    translationY = (1f - topBarTitleAlpha) * 18f
                                                },
                                        )
                                        Spacer(Modifier.width(12.dp))
                                    }
                                    if (collapseFraction > 0.85f) {
                                        HorizontalDivider(
                                            color = colorScheme.outlineVariant.copy(alpha = ((collapseFraction - 0.85f) / 0.15f) * 0.45f),
                                        )
                                    }
                                }
                            }
                        }

                        is DetailTarget.Track -> {
                            val current = trackDetail ?: target.seedTrack
                            val liked = current != null && likedIds.contains(current.id)
                            LazyColumn(
                                contentPadding = PaddingValues(bottom = 176.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (current != null) {
                                    item(key = "track_hero") {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 20.dp, vertical = 8.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            MuseArtworkImage(
                                                url = current.coverUrl,
                                                contentDescription = current.title,
                                                modifier = Modifier.size(188.dp),
                                                shape = MaterialTheme.shapes.extraLarge,
                                                iconSize = 56.dp,
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = current.title.ifBlank { "آهنگ" },
                                                style = MaterialTheme.typography.headlineSmall.copy(
                                                    textDirection = TextDirection.Content,
                                                ),
                                                color = colorScheme.onBackground,
                                                fontWeight = FontWeight.ExtraBold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = TextAlign.Center,
                                            )
                                            if (current.artistName.isNotBlank()) {
                                                Text(
                                                    text = current.artistName,
                                                    style = MaterialTheme.typography.titleSmall.copy(
                                                        textDirection = TextDirection.Content,
                                                    ),
                                                    color = if (current.artistId.isNotBlank() && onOpenArtist != null) {
                                                        colorScheme.primary
                                                    } else {
                                                        colorScheme.onSurfaceVariant
                                                    },
                                                    modifier = if (current.artistId.isNotBlank() && onOpenArtist != null) {
                                                        Modifier
                                                            .clip(CircleShape)
                                                            .clickable { onOpenArtist(current.artistId) }
                                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                                    } else {
                                                        Modifier
                                                    },
                                                )
                                            }
                                            val metaParts = listOfNotNull(
                                                current.albumTitle?.takeIf { it.isNotBlank() },
                                                if (current.durationSeconds > 0) formatDuration(current.durationSeconds * 1000L) else null,
                                            )
                                            if (metaParts.isNotEmpty()) {
                                                Text(
                                                    text = metaParts.joinToString(" • "),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colorScheme.onSurfaceVariant,
                                                    modifier = if (current.albumId.isNotBlank() && onOpenAlbum != null) {
                                                        Modifier
                                                            .clip(CircleShape)
                                                            .clickable { onOpenAlbum(current.albumId) }
                                                            .padding(horizontal = 12.dp, vertical = 4.dp)
                                                    } else {
                                                        Modifier
                                                    },
                                                )
                                            }
                                            Spacer(Modifier.height(4.dp))
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Button(
                                                    onClick = { onPlayTrack(current, listOf(current) + tracks) },
                                                    shape = CircleShape,
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = colorScheme.primary,
                                                        contentColor = colorScheme.onPrimary,
                                                    ),
                                                    modifier = Modifier.heightIn(min = 48.dp),
                                                ) {
                                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("پخش", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                                }
                                                if (onStartRadio != null) {
                                                    FilledTonalButton(
                                                        onClick = { onStartRadio(current) },
                                                        shape = CircleShape,
                                                        modifier = Modifier.heightIn(min = 48.dp),
                                                    ) {
                                                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                                        Spacer(Modifier.width(6.dp))
                                                        Text("رادیو", style = MaterialTheme.typography.labelLarge)
                                                    }
                                                }
                                                if (!isGuest) {
                                                    IconButton(
                                                        onClick = { scope.launch { musicRepository.toggleLikeTrack(current) } },
                                                        modifier = Modifier
                                                            .size(48.dp)
                                                            .clip(CircleShape)
                                                            .background(colorScheme.surfaceContainerHigh),
                                                    ) {
                                                        Icon(
                                                            imageVector = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                                            contentDescription = if (liked) "حذف از علاقه‌مندی‌ها" else "افزودن به علاقه‌مندی‌ها",
                                                            tint = if (liked) colorScheme.primary else colorScheme.onSurfaceVariant,
                                                        )
                                                    }
                                                    IconButton(
                                                        onClick = { playlistDialogTrack = current },
                                                        modifier = Modifier
                                                            .size(48.dp)
                                                            .clip(CircleShape)
                                                            .background(colorScheme.surfaceContainerHigh),
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                                            contentDescription = "افزودن به پلی‌لیست",
                                                            tint = colorScheme.onSurfaceVariant,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    if (tracks.isNotEmpty()) {
                                        item(key = "track_similar_header") {
                                            MuseSectionHeader(
                                                title = "آهنگ‌های مشابه",
                                                modifier = Modifier.padding(top = 12.dp),
                                            )
                                        }
                                        items(tracks.distinctBy { it.id }, key = { "tsim_${it.id}" }) { sim ->
                                            MuseTrackRow(
                                                track = sim,
                                                isActive = sim.id == currentTrackId,
                                                isLiked = likedIds.contains(sim.id),
                                                onToggleLike = if (!isGuest) {
                                                    { scope.launch { musicRepository.toggleLikeTrack(sim) } }
                                                } else null,
                                                onMoreClick = { actionTrack = sim },
                                                onClick = { onPlayTrack(sim, tracks) },
                                                modifier = Modifier.padding(horizontal = 10.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        else -> {
                            LazyColumn(
                                contentPadding = PaddingValues(bottom = 176.dp),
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
                                                shape = MaterialTheme.shapes.extraLarge,
                                                iconSize = 52.dp,
                                            )
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.headlineSmall.copy(
                                                textDirection = TextDirection.Content,
                                            ),
                                            color = colorScheme.onBackground,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center,
                                        )
                                        if (subtitle.isNotBlank()) {
                                            Text(
                                                text = subtitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        if (tracks.isNotEmpty()) {
                                            Spacer(Modifier.height(4.dp))
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Button(
                                                    onClick = { onPlayTrack(tracks.first(), tracks) },
                                                    shape = CircleShape,
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = colorScheme.primary,
                                                        contentColor = colorScheme.onPrimary,
                                                    ),
                                                    modifier = Modifier.heightIn(min = 48.dp),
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
                                                        modifier = Modifier.heightIn(min = 48.dp),
                                                    ) {
                                                        Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                                                        Spacer(Modifier.width(6.dp))
                                                        Text("تصادفی", style = MaterialTheme.typography.labelLarge)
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

                                if (tracks.isNotEmpty() && target is DetailTarget.NewReleases && hasMoreNewReleases) {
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

        if (isArtist && (loading || error != null)) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(colorScheme.surfaceContainerHigh.copy(alpha = 0.85f)),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "بازگشت",
                    tint = colorScheme.onSurface,
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 148.dp, start = 16.dp, end = 16.dp),
        )
    }
}

@Composable
private fun FollowArtistButton(
    isFollowing: Boolean,
    isLoading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    if (isFollowing) {
        OutlinedButton(
            onClick = onClick,
            enabled = !isLoading,
            shape = CircleShape,
            border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.55f)),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = colorScheme.primaryContainer.copy(alpha = 0.4f),
                contentColor = colorScheme.primary,
                disabledContainerColor = colorScheme.primaryContainer.copy(alpha = 0.25f),
                disabledContentColor = colorScheme.primary.copy(alpha = 0.7f),
            ),
            contentPadding = PaddingValues(horizontal = 16.dp),
            modifier = modifier
                .heightIn(min = 48.dp)
                .animateContentSize(),
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = colorScheme.primary,
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(6.dp))
            Text(
                text = "دنبال شده",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
        }
    } else {
        Button(
            onClick = onClick,
            enabled = !isLoading,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = colorScheme.primary,
                contentColor = colorScheme.onPrimary,
                disabledContainerColor = colorScheme.primary.copy(alpha = 0.6f),
                disabledContentColor = colorScheme.onPrimary.copy(alpha = 0.8f),
            ),
            contentPadding = PaddingValues(horizontal = 16.dp),
            modifier = modifier
                .heightIn(min = 48.dp)
                .animateContentSize(),
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = colorScheme.onPrimary,
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.PersonAdd,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(6.dp))
            Text(
                text = "دنبال کردن",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun ArtistTopTrackRow(
    rank: Int,
    track: Track,
    isActive: Boolean,
    onPlay: () -> Unit,
    onAddToQueue: (() -> Unit)?,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        color = if (isActive) colorScheme.primaryContainer.copy(alpha = 0.6f) else Color.Transparent,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onPlay),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = rank.toString(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                color = if (isActive) colorScheme.primary else colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(24.dp),
            )
            Spacer(Modifier.width(8.dp))
            MuseArtworkImage(
                url = track.coverUrl,
                contentDescription = track.title,
                modifier = Modifier.size(52.dp),
                shape = RoundedCornerShape(10.dp),
                iconSize = 20.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall.copy(textDirection = TextDirection.Content),
                    color = if (isActive) colorScheme.primary else colorScheme.onSurface,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (track.durationSeconds > 0) {
                    Text(
                        text = formatDuration(track.durationSeconds * 1000L),
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (onAddToQueue != null) {
                IconButton(
                    onClick = onAddToQueue,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = "افزودن به صف",
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            IconButton(
                onClick = onMoreClick,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "گزینه‌های بیشتر",
                    tint = colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

private fun upgradeHighResArtistUrl(url: String?): String? {
    val clean = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return clean
        .replace("/250x250-", "/1000x1000-")
        .replace("/500x500-", "/1000x1000-")
        .replace("picture_medium", "picture_xl")
}

private fun formatCompactCount(count: Long): String = when {
    count >= 1_000_000L -> String.format(java.util.Locale.US, "%.1f", count / 1_000_000.0).removeSuffix(".0") + "M"
    count >= 1_000L -> String.format(java.util.Locale.US, "%.1f", count / 1_000.0).removeSuffix(".0") + "K"
    else -> count.toString()
}

private fun formatFollowerSubtitle(
    followersCount: Int,
    monthlyListeners: Long,
): String {
    val parts = buildList {
        if (followersCount > 0) {
            add("${formatCompactCount(followersCount.toLong())} دنبال‌کننده")
        }
        if (monthlyListeners > 0L) {
            add("${formatCompactCount(monthlyListeners)} شنونده ماهانه")
        }
    }
    return parts.joinToString(" • ")
}
