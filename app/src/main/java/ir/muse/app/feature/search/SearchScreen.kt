package ir.muse.app.feature.search

import androidx.compose.ui.platform.LocalHapticFeedback
import ir.muse.app.core.designsystem.MuseHaptics
import ir.muse.app.core.designsystem.bounceClick
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Nightlight
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import ir.muse.app.core.datastore.UserPreferencesStore
import ir.muse.app.core.designsystem.MuseAddToPlaylistDialog
import ir.muse.app.core.designsystem.MuseArtworkImage
import ir.muse.app.core.designsystem.MuseEmptyState
import ir.muse.app.core.designsystem.MuseErrorState
import ir.muse.app.core.designsystem.MuseOfflineBanner
import ir.muse.app.core.designsystem.MuseOfflineShelf
import ir.muse.app.core.designsystem.MuseSectionHeader
import ir.muse.app.core.designsystem.MuseShimmerBox
import ir.muse.app.core.designsystem.MuseTrackActionsSheet
import ir.muse.app.core.designsystem.MuseTrackCard
import ir.muse.app.core.designsystem.MuseTrackRow
import ir.muse.app.core.designsystem.formatDuration
import ir.muse.app.data.music.MusicRepository
import ir.muse.app.domain.model.Album
import ir.muse.app.domain.model.Artist
import ir.muse.app.domain.model.Playlist
import ir.muse.app.domain.model.Track

private data class BrowseCategory(
    val title: String,
    val query: String,
    val genreSlug: String,
    val bgColor: Color,
    val icon: ImageVector,
)

private val browseCategories = listOf(
    BrowseCategory("پاپ فارسی", "پاپ فارسی", "persian-pop", Color(0xFF0F766E), Icons.Rounded.MusicNote),
    BrowseCategory("سنتی و اصیل", "سنتی", "traditional", Color(0xFFB45309), Icons.Rounded.AutoAwesome),
    BrowseCategory("رپ و هیپ‌هاپ", "رپ", "hip-hop", Color(0xFF6D28D9), Icons.Rounded.GraphicEq),
    BrowseCategory("آرام و لو-فای", "آرام", "lofi", Color(0xFF334155), Icons.Rounded.Nightlight),
    BrowseCategory("راک و آلترناتیو", "راک", "rock", Color(0xFFBE123C), Icons.Rounded.Headphones),
    BrowseCategory("ایندی و آلترناتیو", "ایندی", "indie", Color(0xFF9333EA), Icons.Rounded.Album),
    BrowseCategory("الکترونیک", "الکترونیک", "electronic", Color(0xFF1D4ED8), Icons.Rounded.GraphicEq),
    BrowseCategory("بی‌کلام و کلاسیک", "بی‌کلام", "instrumental", Color(0xFF0369A1), Icons.Rounded.Piano),
    BrowseCategory("محلی و تلفیقی", "محلی", "folk", Color(0xFF92400E), Icons.Rounded.AutoAwesome),
    BrowseCategory("جاز و بلوز", "جاز", "jazz", Color(0xFF4338CA), Icons.Rounded.Album),
    BrowseCategory("آر اند بی و سول", "سول", "rnb", Color(0xFF9D174D), Icons.Rounded.Headphones),
    BrowseCategory("پاپ بین‌المللی", "pop", "pop", Color(0xFF0E7490), Icons.Rounded.MusicNote),
)

private enum class SearchContentState {
    BROWSE,
    LOADING,
    ERROR,
    EMPTY,
    RESULTS,
}

private data class SearchSuggestion(
    val label: String,
    val type: String,
    val id: String,
    val track: Track? = null,
)

@Composable
fun SearchScreen(
    musicRepository: MusicRepository,
    currentTrackId: String?,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onOpenArtist: (String) -> Unit = {},
    onOpenAlbum: (String) -> Unit = {},
    onOpenPlaylist: (String) -> Unit = {},
    userPreferences: UserPreferencesStore? = null,
    isGuest: Boolean = false,
    onPlayNext: ((Track) -> Unit)? = null,
    onAddToQueue: ((Track) -> Unit)? = null,
    onStartRadio: ((Track) -> Unit)? = null,
    isOnline: Boolean = true,
) {
    val factory = remember(musicRepository, userPreferences) {
        SearchViewModel.Factory(musicRepository, userPreferences)
    }
    val viewModel: SearchViewModel = viewModel(factory = factory)
    val uiState by viewModel.uiState.collectAsState()
    val offlineTracks by musicRepository.offlineTracks.collectAsState()
    val offlineTrackSizes by musicRepository.offlineTrackSizes.collectAsState()
    val totalOfflineBytes by musicRepository.totalOfflineBytes.collectAsState()
    val recentSearches = if (userPreferences != null) {
        userPreferences.recentSearches.collectAsState(initial = emptyList()).value
    } else {
        emptyList()
    }
    var actionTrack by remember { mutableStateOf<Track?>(null) }
    var playlistDialogTrack by remember { mutableStateOf<Track?>(null) }
    val colorScheme = MaterialTheme.colorScheme

    LaunchedEffect(isOnline) {
        viewModel.loadInitialSuggestions(isOnline)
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
        )
    }
    playlistDialogTrack?.let { t ->
        MuseAddToPlaylistDialog(
            track = t,
            musicRepository = musicRepository,
            onDismiss = { playlistDialogTrack = null },
        )
    }

    val trimmedQuery = uiState.query.trim()
    val showOfflineBanner = !isOnline || uiState.offlineFallbackActive || uiState.error != null
    val contentState = when {
        trimmedQuery.length < 2 -> SearchContentState.BROWSE
        uiState.error != null -> SearchContentState.ERROR
        uiState.searching && uiState.totalCount == 0 -> SearchContentState.LOADING
        !uiState.searching && uiState.totalCount == 0 -> SearchContentState.EMPTY
        else -> SearchContentState.RESULTS
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colorScheme.background)
            .padding(top = 12.dp),
    ) {
        Text(
            text = "جستجو و مرور",
            style = MaterialTheme.typography.headlineSmall,
            color = colorScheme.onBackground,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        OutlinedTextField(
            value = uiState.query,
            onValueChange = { viewModel.onQueryChange(it, isOnline) },
            placeholder = { Text("آهنگ، هنرمند، آلبوم یا پلی‌لیست...") },
            textStyle = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
            leadingIcon = {
                Icon(
                    Icons.Rounded.Search,
                    contentDescription = null,
                    tint = colorScheme.onSurfaceVariant,
                )
            },
            trailingIcon = {
                if (uiState.query.isNotEmpty()) {
                    IconButton(
                        onClick = { viewModel.onQueryChange("", isOnline) },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "پاک کردن",
                            tint = colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            singleLine = true,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colorScheme.primary,
                unfocusedBorderColor = colorScheme.outlineVariant,
                focusedContainerColor = colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = colorScheme.surfaceContainerHigh,
                focusedTextColor = colorScheme.onSurface,
                unfocusedTextColor = colorScheme.onSurface,
            ),
        )

        // Fixed-height progress bar slot so results never jump when search starts/finishes
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(3.dp),
        ) {
            if (uiState.searching) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                    color = colorScheme.primary,
                    trackColor = colorScheme.surfaceContainerHigh,
                )
            }
        }

        // Fixed-height container that animates cleanly for the offline banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)),
        ) {
            if (showOfflineBanner) {
                MuseOfflineBanner(
                    onRetry = { viewModel.retrySearch(isOnline) },
                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                )
            }
        }

        // Stable tab strip slot so results do not jump on query changes
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)),
        ) {
            if (trimmedQuery.length >= 2 && uiState.totalCount > 0 && uiState.error == null) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(SearchTab.entries) { tab ->
                        val count = when (tab) {
                            SearchTab.ALL -> uiState.totalCount
                            SearchTab.TRACKS -> uiState.results.tracks.size
                            SearchTab.ARTISTS -> uiState.results.artists.size
                            SearchTab.ALBUMS -> uiState.results.albums.size
                            SearchTab.PLAYLISTS -> uiState.results.playlists.size
                        }
                        val selected = tab == uiState.activeTab
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(CircleShape)
                                .background(
                                    if (selected) colorScheme.primary else colorScheme.surfaceContainerHigh,
                                )
                                .clickable { viewModel.selectTab(tab) }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                            )
                            if (count > 0) {
                                Text(
                                    text = count.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) {
                                        colorScheme.onPrimary.copy(alpha = 0.85f)
                                    } else {
                                        colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        Crossfade(
            targetState = contentState,
            animationSpec = tween(durationMillis = 220),
            label = "searchContent",
            modifier = Modifier.weight(1f),
        ) { state ->
            when (state) {
                SearchContentState.BROWSE -> {
                    LazyColumn(
                        contentPadding = PaddingValues(top = 8.dp, bottom = 168.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        if (showOfflineBanner && offlineTracks.isNotEmpty()) {
                            item(key = "search_offline_shelf") {
                                MuseOfflineShelf(
                                    tracks = offlineTracks,
                                    cachedSizes = offlineTrackSizes,
                                    totalCachedBytes = totalOfflineBytes,
                                    onPlayTrack = onPlayTrack,
                                )
                            }
                        }

                        if (recentSearches.isNotEmpty()) {
                            item(key = "recent_searches") {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            "جستجوهای اخیر",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = colorScheme.onBackground,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        TextButton(
                                            onClick = { viewModel.clearRecentSearches() },
                                            modifier = Modifier.heightIn(min = 48.dp),
                                        ) {
                                            Text(
                                                "پاک کردن",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colorScheme.primary,
                                            )
                                        }
                                    }
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        items(recentSearches.distinct(), key = { "rec_$it" }) { item ->
                                            Box(
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .clip(CircleShape)
                                                    .background(colorScheme.surfaceContainerHigh)
                                                    .clickable { viewModel.onQueryChange(item, isOnline) }
                                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = item,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = colorScheme.onSurface,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (uiState.suggestedTracks.isNotEmpty()) {
                            item(key = "discover_carousel") {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    MuseSectionHeader(title = "کشف تازه")
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        items(uiState.suggestedTracks.distinctBy { it.id }.take(6), key = { "disc_${it.id}" }) { track ->
                                            MuseTrackCard(
                                                track = track,
                                                onClick = { onPlayTrack(track, uiState.suggestedTracks) },
                                            )
                                        }
                                    }
                                }
                            }

                            item(key = "suggested_header") { MuseSectionHeader(title = "پیشنهادهای پرطرفدار") }
                            items(uiState.suggestedTracks.distinctBy { it.id }, key = { "sug_tr_${it.id}" }) { track ->
                                MuseTrackRow(
                                    track = track,
                                    isActive = track.id == currentTrackId,
                                    subtitleBadge = if (offlineTrackSizes.containsKey(track.id)) "آفلاین" else null,
                                    onMoreClick = { actionTrack = track },
                                    onClick = { onPlayTrack(track, uiState.suggestedTracks) },
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                )
                            }
                        }

                        if (uiState.selectedGenreSlug != null) {
                            item(key = "genre_header") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = uiState.selectedGenreTitle.orEmpty(),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colorScheme.onBackground,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    TextButton(
                                        onClick = { viewModel.clearGenre() },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text(
                                            "بستن",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colorScheme.primary,
                                        )
                                    }
                                }
                            }
                            if (uiState.loadingGenre) {
                                item(key = "genre_loading") {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        repeat(3) {
                                            MuseShimmerBox(
                                                Modifier.fillMaxWidth().height(64.dp),
                                                MaterialTheme.shapes.large,
                                            )
                                        }
                                    }
                                }
                            } else if (uiState.genreTracks.isNotEmpty()) {
                                items(uiState.genreTracks.distinctBy { it.id }, key = { "genre_${it.id}" }) { track ->
                                    MuseTrackRow(
                                        track = track,
                                        isActive = track.id == currentTrackId,
                                        subtitleBadge = if (offlineTrackSizes.containsKey(track.id)) "آفلاین" else null,
                                        onMoreClick = { actionTrack = track },
                                        onClick = { onPlayTrack(track, uiState.genreTracks) },
                                        modifier = Modifier.padding(horizontal = 10.dp),
                                    )
                                }
                            }
                        }

                        item(key = "categories_header") {
                            MuseSectionHeader(title = "مرور بر اساس سبک و حال‌وهوا")
                        }

                        items(browseCategories.chunked(2), key = { row -> row.joinToString { it.title } }) { pair ->
                            val catHaptics = LocalHapticFeedback.current
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                pair.forEach { cat ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(68.dp)
                                            .bounceClick(pressedScale = 0.95f)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                                            .clickable {
                                                MuseHaptics.tick(catHaptics)
                                                viewModel.selectGenre(cat.title, cat.genreSlug, cat.query, isOnline)
                                            },
                                    ) {
                                        // Subtle accent stripe on the start edge (cleaner Material 3 look)
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.CenterStart)
                                                .width(4.dp)
                                                .height(34.dp)
                                                .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                                                .background(cat.bgColor),
                                        )
                                        Text(
                                            text = cat.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .align(Alignment.CenterStart)
                                                .padding(start = 16.dp, end = 44.dp),
                                        )
                                        Icon(
                                            imageVector = cat.icon,
                                            contentDescription = null,
                                            tint = cat.bgColor.copy(alpha = 0.80f),
                                            modifier = Modifier
                                                .align(Alignment.CenterEnd)
                                                .padding(end = 12.dp)
                                                .size(24.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                SearchContentState.LOADING -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MuseShimmerBox(Modifier.fillMaxWidth().height(116.dp), RoundedCornerShape(20.dp))
                        repeat(5) {
                            MuseShimmerBox(Modifier.fillMaxWidth().height(68.dp), RoundedCornerShape(14.dp))
                        }
                    }
                }

                SearchContentState.ERROR -> {
                    LazyColumn(
                        contentPadding = PaddingValues(top = 8.dp, bottom = 168.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        if (offlineTracks.isNotEmpty()) {
                            item(key = "error_offline_shelf") {
                                MuseOfflineShelf(
                                    tracks = offlineTracks,
                                    cachedSizes = offlineTrackSizes,
                                    totalCachedBytes = totalOfflineBytes,
                                    onPlayTrack = onPlayTrack,
                                )
                            }
                        }
                        item(key = "search_error") {
                            MuseErrorState(
                                message = uiState.error.orEmpty(),
                                onRetry = { viewModel.retrySearch(isOnline) },
                            )
                        }
                    }
                }

                SearchContentState.EMPTY -> {
                    LazyColumn(
                        contentPadding = PaddingValues(top = 8.dp, bottom = 168.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        item(key = "search_empty") {
                            MuseEmptyState(
                                title = "نتیجه‌ای پیدا نشد",
                                subtitle = if (showOfflineBanner) {
                                    "در حالت آفلاین فقط آهنگ‌های ذخیره‌شده جستجو می‌شوند"
                                } else {
                                    "عبارت دیگری را امتحان کن"
                                },
                            )
                        }
                        if (showOfflineBanner && offlineTracks.isNotEmpty()) {
                            item(key = "empty_offline_shelf") {
                                MuseOfflineShelf(
                                    tracks = offlineTracks,
                                    cachedSizes = offlineTrackSizes,
                                    totalCachedBytes = totalOfflineBytes,
                                    onPlayTrack = onPlayTrack,
                                )
                            }
                        }
                    }
                }

                SearchContentState.RESULTS -> {
                    val results = uiState.results
                    val suggestions = remember(results, uiState.query) {
                        val q = normalizePersianQuery(uiState.query)
                        val all = buildList {
                            results.artists.forEach { add(SearchSuggestion(it.name, "artist", it.id)) }
                            results.albums.forEach { add(SearchSuggestion(it.title, "album", it.id)) }
                            results.tracks.forEach { add(SearchSuggestion(it.title, "track", it.id, it)) }
                        }
                        all
                            .filter { it.label.isNotBlank() }
                            .distinctBy { "${it.type}:${normalizePersianQuery(it.label)}" }
                            .sortedByDescending { normalizePersianQuery(it.label).startsWith(q) }
                            .take(8)
                    }

                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 168.dp, top = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.animateContentSize(
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        ),
                    ) {
                        // Top Match highlight card ("بهترین نتیجه")
                        val topMatch = uiState.topMatch
                        if (topMatch != null && uiState.activeTab == SearchTab.ALL) {
                            item(key = "top_match_card") {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    MuseSectionHeader(title = "بهترین نتیجه")
                                    TopMatchCard(
                                        match = topMatch,
                                        isLoadingArtist = when (topMatch) {
                                            is TopMatch.ArtistMatch -> uiState.loadingTopArtistId == topMatch.artist.id
                                            is TopMatch.TrackMatch -> false
                                        },
                                        trackCoverFallback = { trackId -> musicRepository.trackCoverFallbackUrl(trackId) },
                                        onPlayTrack = { track -> onPlayTrack(track, results.tracks) },
                                        onPlayArtist = { artist ->
                                            viewModel.playArtistTopTracks(
                                                artistId = artist.id,
                                                onPlayTrack = onPlayTrack,
                                                onFallbackOpenArtist = onOpenArtist,
                                            )
                                        },
                                        onOpenArtist = onOpenArtist,
                                        onAddToQueue = onAddToQueue,
                                        onStartRadio = onStartRadio,
                                        onMoreClick = { track -> actionTrack = track },
                                    )
                                }
                            }
                        }

                        if (suggestions.isNotEmpty() && uiState.activeTab == SearchTab.ALL) {
                            item(key = "quick_suggestions") {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    items(suggestions.distinctBy { "${it.type}_${it.id}" }, key = { "sug_${it.type}_${it.id}" }) { sug ->
                                        val icon = when (sug.type) {
                                            "artist" -> Icons.Rounded.Headphones
                                            "album" -> Icons.Rounded.Album
                                            else -> Icons.Rounded.MusicNote
                                        }
                                        Row(
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .clip(CircleShape)
                                                .background(colorScheme.surfaceContainerHigh)
                                                .clickable {
                                                    when (sug.type) {
                                                        "artist" -> onOpenArtist(sug.id)
                                                        "album" -> onOpenAlbum(sug.id)
                                                        else -> sug.track?.let { onPlayTrack(it, results.tracks) }
                                                            ?: viewModel.onQueryChange(sug.label, isOnline)
                                                    }
                                                }
                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = null,
                                                tint = colorScheme.primary,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                text = sug.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if ((uiState.activeTab == SearchTab.ALL || uiState.activeTab == SearchTab.TRACKS) && results.tracks.isNotEmpty()) {
                            item(key = "header_tracks") { MuseSectionHeader(title = "آهنگ‌ها") }
                            items(results.tracks.distinctBy { it.id }, key = { "tr_${it.id}" }) { track ->
                                SearchTrackRow(
                                    track = track,
                                    coverFallbackUrl = musicRepository.trackCoverFallbackUrl(track.id),
                                    isActive = track.id == currentTrackId,
                                    isOfflineCached = offlineTrackSizes.containsKey(track.id),
                                    onPlay = { onPlayTrack(track, results.tracks) },
                                    onAddToQueue = onAddToQueue?.let { cb -> { cb(track) } },
                                    onMoreClick = { actionTrack = track },
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                )
                            }
                        }

                        if ((uiState.activeTab == SearchTab.ALL || uiState.activeTab == SearchTab.ARTISTS) && results.artists.isNotEmpty()) {
                            item(key = "header_artists") { MuseSectionHeader(title = "هنرمندان") }
                            items(results.artists.distinctBy { it.id }, key = { "ar_${it.id}" }) { artist ->
                                SearchArtistRow(
                                    artist = artist,
                                    onClick = { onOpenArtist(artist.id) },
                                )
                            }
                        }

                        if ((uiState.activeTab == SearchTab.ALL || uiState.activeTab == SearchTab.ALBUMS) && results.albums.isNotEmpty()) {
                            item(key = "header_albums") { MuseSectionHeader(title = "آلبوم‌ها") }
                            items(results.albums.distinctBy { it.id }, key = { "al_${it.id}" }) { album ->
                                SearchAlbumRow(
                                    album = album,
                                    onClick = { onOpenAlbum(album.id) },
                                )
                            }
                        }

                        if ((uiState.activeTab == SearchTab.ALL || uiState.activeTab == SearchTab.PLAYLISTS) && results.playlists.isNotEmpty()) {
                            item(key = "header_playlists") { MuseSectionHeader(title = "پلی‌لیست‌ها") }
                            items(results.playlists.distinctBy { it.id }, key = { "pl_${it.id}" }) { pl ->
                                SearchPlaylistRow(
                                    playlist = pl,
                                    onClick = { onOpenPlaylist(pl.id) },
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
private fun TopMatchCard(
    match: TopMatch,
    isLoadingArtist: Boolean,
    trackCoverFallback: (String) -> String?,
    onPlayTrack: (Track) -> Unit,
    onPlayArtist: (Artist) -> Unit,
    onOpenArtist: (String) -> Unit,
    onAddToQueue: ((Track) -> Unit)?,
    onStartRadio: ((Track) -> Unit)?,
    onMoreClick: (Track) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(colorScheme.surfaceContainer)
            .border(1.dp, colorScheme.outlineVariant, RoundedCornerShape(20.dp))
            .clickable {
                when (match) {
                    is TopMatch.ArtistMatch -> onOpenArtist(match.artist.id)
                    is TopMatch.TrackMatch -> onPlayTrack(match.track)
                }
            }
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when (match) {
                is TopMatch.ArtistMatch -> {
                    MuseArtworkImage(
                        url = match.artist.imageUrl,
                        contentDescription = match.artist.name,
                        modifier = Modifier.size(64.dp),
                        shape = CircleShape,
                        iconSize = 28.dp,
                        fallbackIcon = Icons.Rounded.Person,
                        fallbackLabel = match.artist.name,
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = match.artist.name,
                            style = MaterialTheme.typography.titleLarge.copy(textDirection = TextDirection.Content),
                            color = colorScheme.onSurface,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val artistSub = if (match.artist.followersCount > 0) {
                            "هنرمند · ${match.artist.followersCount} دنبال‌کننده"
                        } else {
                            "هنرمند"
                        }
                        Text(
                            text = artistSub,
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                is TopMatch.TrackMatch -> {
                    MuseArtworkImage(
                        url = match.track.coverUrl,
                        contentDescription = match.track.title,
                        modifier = Modifier.size(64.dp),
                        shape = RoundedCornerShape(12.dp),
                        iconSize = 28.dp,
                        fallbackIcon = Icons.Rounded.MusicNote,
                        fallbackUrl = trackCoverFallback(match.track.id),
                        fallbackLabel = match.track.title,
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = match.track.title,
                            style = MaterialTheme.typography.titleLarge.copy(textDirection = TextDirection.Content),
                            color = colorScheme.onSurface,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val durationText = if (match.track.durationSeconds > 0) {
                            " · ${formatDuration(match.track.durationSeconds * 1000L)}"
                        } else {
                            ""
                        }
                        Text(
                            text = "آهنگ · ${match.track.artistName}$durationText",
                            style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // 48dp Play FAB using MD3 primary (#2DD4BF)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(colorScheme.primary)
                    .clickable {
                        when (match) {
                            is TopMatch.ArtistMatch -> onPlayArtist(match.artist)
                            is TopMatch.TrackMatch -> onPlayTrack(match.track)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (isLoadingArtist) {
                    CircularProgressIndicator(
                        color = colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "پخش",
                        tint = colorScheme.onPrimary,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
        }

        if (match is TopMatch.TrackMatch && (onAddToQueue != null || onStartRadio != null)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onAddToQueue != null) {
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(CircleShape)
                            .background(colorScheme.surfaceContainerHigh)
                            .clickable { onAddToQueue(match.track) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            contentDescription = null,
                            tint = colorScheme.onSurface,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "افزودن به صف",
                            style = MaterialTheme.typography.labelMedium,
                            color = colorScheme.onSurface,
                        )
                    }
                }
                if (onStartRadio != null) {
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(CircleShape)
                            .background(colorScheme.surfaceContainerHigh)
                            .clickable { onStartRadio(match.track) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "شروع رادیو",
                            style = MaterialTheme.typography.labelMedium,
                            color = colorScheme.onSurface,
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = { onMoreClick(match.track) },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "گزینه‌های بیشتر",
                        tint = colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchTrackRow(
    track: Track,
    coverFallbackUrl: String?,
    isActive: Boolean,
    onPlay: () -> Unit,
    onAddToQueue: (() -> Unit)?,
    onMoreClick: () -> Unit,
    isOfflineCached: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (isActive) colorScheme.primaryContainer else Color.Transparent)
            .clickable(onClick = onPlay)
            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(52.dp), contentAlignment = Alignment.Center) {
            MuseArtworkImage(
                url = track.coverUrl,
                contentDescription = track.title,
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(12.dp),
                iconSize = 24.dp,
                fallbackIcon = Icons.Rounded.MusicNote,
                fallbackUrl = coverFallbackUrl,
                fallbackLabel = track.title,
            )
            if (isActive) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black.copy(alpha = 0.52f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "در حال پخش",
                        tint = colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content),
                color = if (isActive) colorScheme.primary else colorScheme.onSurface,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = buildString {
                if (track.artistName.isNotBlank()) append(track.artistName)
                if (track.durationSeconds > 0) {
                    if (isNotEmpty()) append(" · ")
                    append(formatDuration(track.durationSeconds * 1000L))
                }
            }.ifBlank { "آهنگ" }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (isOfflineCached) {
                    Text(
                        text = "آفلاین",
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.primary,
                        maxLines = 1,
                    )
                }
            }
        }
        if (onAddToQueue != null) {
            IconButton(
                onClick = onAddToQueue,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    contentDescription = "افزودن به صف",
                    tint = colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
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

@Composable
private fun SearchArtistRow(
    artist: Artist,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 66.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MuseArtworkImage(
            url = artist.imageUrl,
            contentDescription = artist.name,
            modifier = Modifier.size(52.dp),
            shape = CircleShape,
            iconSize = 24.dp,
            fallbackIcon = Icons.Rounded.Person,
            fallbackLabel = artist.name,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = artist.name,
                style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content),
                color = colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = if (artist.followersCount > 0) {
                "هنرمند · ${artist.followersCount} دنبال‌کننده"
            } else {
                "هنرمند"
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SearchAlbumRow(
    album: Album,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 66.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MuseArtworkImage(
            url = album.coverUrl,
            contentDescription = album.title,
            modifier = Modifier.size(52.dp),
            shape = RoundedCornerShape(12.dp),
            iconSize = 24.dp,
            fallbackIcon = Icons.Rounded.Album,
            fallbackLabel = album.title,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = album.title,
                style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content),
                color = colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = buildString {
                append("آلبوم")
                if (album.artistName.isNotBlank()) {
                    append(" · ")
                    append(album.artistName)
                }
                album.releaseYear?.takeIf { it > 0 }?.let {
                    append(" · ")
                    append(it)
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SearchPlaylistRow(
    playlist: Playlist,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 66.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MuseArtworkImage(
            url = playlist.coverUrl,
            contentDescription = playlist.name,
            modifier = Modifier.size(52.dp),
            shape = RoundedCornerShape(12.dp),
            iconSize = 24.dp,
            fallbackIcon = Icons.AutoMirrored.Rounded.QueueMusic,
            fallbackLabel = playlist.name,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content),
                color = colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "پلی‌لیست · ${playlist.trackCount} آهنگ",
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
