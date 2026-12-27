package ir.muse.app.feature.search

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Nightlight
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.material.icons.rounded.Search
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ir.muse.app.core.datastore.UserPreferencesStore
import ir.muse.app.core.designsystem.MuseArtworkImage
import ir.muse.app.core.designsystem.MuseEmptyState
import ir.muse.app.core.designsystem.MuseErrorState
import ir.muse.app.core.designsystem.MuseSectionHeader
import ir.muse.app.core.designsystem.MuseShimmerBox
import ir.muse.app.core.designsystem.MuseTrackActionsSheet
import ir.muse.app.core.designsystem.MuseTrackCard
import ir.muse.app.core.designsystem.MuseTrackRow
import ir.muse.app.data.music.MusicRepository
import ir.muse.app.domain.model.SearchResults
import ir.muse.app.domain.model.Track
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class BrowseCategory(
    val title: String,
    val query: String,
    val genreSlug: String,
    val bgColor: Color,
    val icon: ImageVector,
)

private val browseCategories = listOf(
    BrowseCategory("پاپ فارسی", "پاپ", "pop", Color(0xFF0F766E), Icons.Rounded.MusicNote),
    BrowseCategory("سنتی و اصیل", "سنتی", "traditional", Color(0xFFB45309), Icons.Rounded.AutoAwesome),
    BrowseCategory("رپ و هیپ‌هاپ", "رپ", "hip-hop", Color(0xFF6D28D9), Icons.Rounded.GraphicEq),
    BrowseCategory("بی‌کلام", "بی‌کلام", "instrumental", Color(0xFF0369A1), Icons.Rounded.Piano),
    BrowseCategory("راک و آلترناتیو", "راک", "rock", Color(0xFFBE123C), Icons.Rounded.Headphones),
    BrowseCategory("الکترونیک", "الکترونیک", "electronic", Color(0xFF1D4ED8), Icons.Rounded.GraphicEq),
    BrowseCategory("آرام و شبانه", "آرام", "ambient", Color(0xFF334155), Icons.Rounded.Nightlight),
    BrowseCategory("کلاسیک و جاز", "جاز", "jazz", Color(0xFF4338CA), Icons.Rounded.Album),
)

private enum class SearchTab(val label: String) {
    ALL("همه"),
    TRACKS("آهنگ‌ها"),
    ARTISTS("هنرمندان"),
    ALBUMS("آلبوم‌ها"),
    PLAYLISTS("پلی‌لیست‌ها"),
}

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
) {
    val scope = rememberCoroutineScope()
    var actionTrack by remember { mutableStateOf<Track?>(null) }
    actionTrack?.let { t ->
        MuseTrackActionsSheet(
            track = t,
            onDismiss = { actionTrack = null },
            isGuest = isGuest,
            onPlayNext = onPlayNext?.let { cb -> { cb(t) } },
            onAddToQueue = onAddToQueue?.let { cb -> { cb(t) } },
            onStartRadio = onStartRadio?.let { cb -> { cb(t) } },
            onOpenArtist = onOpenArtist,
            onOpenAlbum = onOpenAlbum,
        )
    }
    val recentSearches = if (userPreferences != null) {
        userPreferences.recentSearches.collectAsState(initial = emptyList()).value
    } else {
        emptyList()
    }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(SearchResults()) }
    var searching by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var activeTab by remember { mutableStateOf(SearchTab.ALL) }
    var retryKey by remember { mutableIntStateOf(0) }
    var suggestedTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var selectedGenreTitle by remember { mutableStateOf<String?>(null) }
    var selectedGenreSlug by remember { mutableStateOf<String?>(null) }
    var genreTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var loadingGenre by remember { mutableStateOf(false) }

    LaunchedEffect(selectedGenreSlug) {
        val slug = selectedGenreSlug ?: run {
            genreTracks = emptyList()
            loadingGenre = false
            return@LaunchedEffect
        }
        loadingGenre = true
        val res = musicRepository.getTracksByGenre(slug)
        val tracks = res.getOrDefault(emptyList())
        if (tracks.isNotEmpty()) {
            genreTracks = tracks
            loadingGenre = false
        } else {
            loadingGenre = false
            val cat = browseCategories.firstOrNull { it.genreSlug == slug }
            selectedGenreSlug = null
            selectedGenreTitle = null
            if (cat != null) query = cat.query
        }
    }

    LaunchedEffect(Unit) {
        musicRepository.getHomeFeed().onSuccess { feed ->
            suggestedTracks = buildList {
                addAll(feed.forYou)
                addAll(feed.becauseYouListened)
                addAll(feed.discoverWeekly)
                addAll(feed.popular)
                addAll(feed.featured)
                addAll(feed.newReleases)
            }.distinctBy { it.id }.take(10)
        }
    }

    LaunchedEffect(query, retryKey) {
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            results = SearchResults()
            error = null
            searching = false
            return@LaunchedEffect
        }
        delay(300L)
        searching = true
        error = null
        musicRepository.search(trimmed)
            .onSuccess {
                results = it
                userPreferences?.addRecentSearch(trimmed)
            }
            .onFailure { error = it.message ?: "خطا در جستجو. لطفاً دوباره تلاش کنید." }
        searching = false
    }

    val totalCount = results.tracks.size + results.artists.size + results.albums.size + results.playlists.size
    val colorScheme = MaterialTheme.colorScheme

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
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("آهنگ، هنرمند، آلبوم یا پلی‌لیست...") },
            textStyle = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = colorScheme.onSurfaceVariant) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = "پاک کردن", tint = colorScheme.onSurfaceVariant)
                    }
                }
            },
            singleLine = true,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colorScheme.primary,
                unfocusedBorderColor = colorScheme.outlineVariant,
                focusedContainerColor = colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = colorScheme.surfaceContainerHigh,
                focusedTextColor = colorScheme.onSurface,
                unfocusedTextColor = colorScheme.onSurface,
            ),
        )

        // Reserve fixed vertical height so loading bar never jumps layout
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(3.dp),
        ) {
            if (searching) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                    color = colorScheme.primary,
                    trackColor = colorScheme.surfaceContainerHigh,
                )
            }
        }

        if (query.trim().length >= 2 && totalCount > 0 && error == null) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(SearchTab.entries) { tab ->
                    val count = when (tab) {
                        SearchTab.ALL -> totalCount
                        SearchTab.TRACKS -> results.tracks.size
                        SearchTab.ARTISTS -> results.artists.size
                        SearchTab.ALBUMS -> results.albums.size
                        SearchTab.PLAYLISTS -> results.playlists.size
                    }
                    val selected = tab == activeTab
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable { activeTab = tab }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (count > 0) {
                            Text(
                                text = count.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) colorScheme.onPrimary.copy(alpha = 0.8f) else colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            )
                        }
                    }
                }
            }
        }

        when {
            query.trim().length < 2 -> {
                LazyColumn(
                    contentPadding = PaddingValues(top = 8.dp, bottom = 168.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    if (recentSearches.isNotEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("جستجوهای اخیر", style = MaterialTheme.typography.titleMedium, color = colorScheme.onBackground, fontWeight = FontWeight.Bold)
                                    TextButton(onClick = { scope.launch { userPreferences?.clearRecentSearches() } }) {
                                        Text("پاک کردن", style = MaterialTheme.typography.labelSmall, color = colorScheme.primary)
                                    }
                                }
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    items(recentSearches, key = { "rec_$it" }) { item ->
                                        Text(
                                            text = item,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = colorScheme.onSurface,
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(colorScheme.surfaceContainerHigh)
                                                .clickable { query = item }
                                                .padding(horizontal = 16.dp, vertical = 10.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 1. Discover horizontal carousel first (real music immediately visible)
                    if (suggestedTracks.isNotEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                MuseSectionHeader(title = "کشف تازه")
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    items(suggestedTracks.take(6), key = { "disc_${it.id}" }) { track ->
                                        MuseTrackCard(
                                            track = track,
                                            onClick = { onPlayTrack(track, suggestedTracks) },
                                        )
                                    }
                                }
                            }
                        }

                        // 2. Popular picks list
                        item { MuseSectionHeader(title = "پیشنهادهای پرطرفدار") }
                        items(suggestedTracks, key = { "sug_tr_${it.id}" }) { track ->
                            MuseTrackRow(
                                track = track,
                                isActive = track.id == currentTrackId,
                                onMoreClick = { actionTrack = track },
                                onClick = { onPlayTrack(track, suggestedTracks) },
                                modifier = Modifier.padding(horizontal = 10.dp),
                            )
                        }
                    }

                    // 3. Genre tracks panel (shown when a category below is selected)
                    if (selectedGenreSlug != null) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = selectedGenreTitle.orEmpty(),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colorScheme.onBackground,
                                    fontWeight = FontWeight.Bold,
                                )
                                TextButton(
                                    onClick = {
                                        selectedGenreSlug = null
                                        selectedGenreTitle = null
                                    },
                                ) {
                                    Text("بستن", style = MaterialTheme.typography.labelSmall, color = colorScheme.primary)
                                }
                            }
                        }
                        if (loadingGenre) {
                            item {
                                Column(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    repeat(3) {
                                        MuseShimmerBox(Modifier.fillMaxWidth().height(58.dp), MaterialTheme.shapes.large)
                                    }
                                }
                            }
                        } else if (genreTracks.isNotEmpty()) {
                            items(genreTracks, key = { "genre_${it.id}" }) { track ->
                                MuseTrackRow(
                                    track = track,
                                    isActive = track.id == currentTrackId,
                                    onMoreClick = { actionTrack = track },
                                    onClick = { onPlayTrack(track, genreTracks) },
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                )
                            }
                        }
                    }

                    // 4. Mood & Genre category cards moved to bottom with refined dark-tinted styling
                    item {
                        MuseSectionHeader(title = "مرور بر اساس سبک و حال‌وهوا")
                    }

                    items(browseCategories.chunked(2), key = { row -> row.joinToString { it.title } }) { pair ->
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
                                        .height(78.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(cat.bgColor.copy(alpha = 0.24f))
                                        .border(1.dp, cat.bgColor.copy(alpha = 0.42f), RoundedCornerShape(18.dp))
                                        .clickable {
                                            selectedGenreTitle = cat.title
                                            selectedGenreSlug = cat.genreSlug
                                        }
                                        .padding(14.dp),
                                ) {
                                    Text(
                                        text = cat.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.align(Alignment.TopStart),
                                    )
                                    Icon(
                                        imageVector = cat.icon,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.45f),
                                        modifier = Modifier
                                            .size(30.dp)
                                            .align(Alignment.BottomEnd),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            error != null -> {
                MuseErrorState(message = error!!, onRetry = { retryKey++ })
            }

            searching && totalCount == 0 -> {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    repeat(4) {
                        MuseShimmerBox(Modifier.fillMaxWidth().height(62.dp), MaterialTheme.shapes.large)
                    }
                }
            }

            !searching && totalCount == 0 -> {
                MuseEmptyState(
                    title = "نتیجه‌ای پیدا نشد",
                    subtitle = "عبارت دیگری را امتحان کن",
                )
            }

            else -> {
                data class SearchSuggestion(
                    val label: String,
                    val type: String,
                    val id: String,
                    val track: Track? = null,
                )
                val suggestions = remember(results, query) {
                    val q = query.trim().lowercase()
                    val all = buildList {
                        results.artists.forEach { add(SearchSuggestion(it.name, "artist", it.id)) }
                        results.albums.forEach { add(SearchSuggestion(it.title, "album", it.id)) }
                        results.tracks.forEach { add(SearchSuggestion(it.title, "track", it.id, it)) }
                    }
                    all
                        .filter { it.label.isNotBlank() }
                        .distinctBy { "${it.type}:${it.label.lowercase()}" }
                        .sortedByDescending { it.label.lowercase().startsWith(q) }
                        .take(8)
                }
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 168.dp, top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (suggestions.isNotEmpty() && activeTab == SearchTab.ALL) {
                        item {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(suggestions, key = { "sug_${it.type}_${it.id}" }) { sug ->
                                    val icon = when (sug.type) {
                                        "artist" -> Icons.Rounded.Headphones
                                        "album" -> Icons.Rounded.Album
                                        else -> Icons.Rounded.MusicNote
                                    }
                                    Row(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                            .clickable {
                                                when (sug.type) {
                                                    "artist" -> onOpenArtist(sug.id)
                                                    "album" -> onOpenAlbum(sug.id)
                                                    else -> sug.track?.let { onPlayTrack(it, results.tracks) } ?: run { query = sug.label }
                                                }
                                            }
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = sug.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if ((activeTab == SearchTab.ALL || activeTab == SearchTab.TRACKS) && results.tracks.isNotEmpty()) {
                        item { MuseSectionHeader(title = "آهنگ‌ها") }
                        items(results.tracks, key = { "tr_${it.id}" }) { track ->
                            MuseTrackRow(
                                track = track,
                                isActive = track.id == currentTrackId,
                                onMoreClick = { actionTrack = track },
                                onClick = { onPlayTrack(track, results.tracks) },
                                modifier = Modifier.padding(horizontal = 10.dp),
                            )
                        }
                    }

                    if ((activeTab == SearchTab.ALL || activeTab == SearchTab.ARTISTS) && results.artists.isNotEmpty()) {
                        item { MuseSectionHeader(title = "هنرمندان") }
                        items(results.artists, key = { "ar_${it.id}" }) { artist ->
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
                                    modifier = Modifier.size(50.dp),
                                    shape = CircleShape,
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(artist.name, style = MaterialTheme.typography.titleMedium, color = colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("هنرمند", style = MaterialTheme.typography.bodySmall, color = colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }

                    if ((activeTab == SearchTab.ALL || activeTab == SearchTab.ALBUMS) && results.albums.isNotEmpty()) {
                        item { MuseSectionHeader(title = "آلبوم‌ها") }
                        items(results.albums, key = { "al_${it.id}" }) { album ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenAlbum(album.id) }
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MuseArtworkImage(
                                    url = album.coverUrl,
                                    contentDescription = album.title,
                                    modifier = Modifier.size(50.dp),
                                    shape = MaterialTheme.shapes.large,
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(album.title, style = MaterialTheme.typography.titleMedium, color = colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(album.artistName.ifBlank { "آلبوم" }, style = MaterialTheme.typography.bodySmall, color = colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }

                    if ((activeTab == SearchTab.ALL || activeTab == SearchTab.PLAYLISTS) && results.playlists.isNotEmpty()) {
                        item { MuseSectionHeader(title = "پلی‌لیست‌ها") }
                        items(results.playlists, key = { "pl_${it.id}" }) { pl ->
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
                                    modifier = Modifier.size(50.dp),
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
