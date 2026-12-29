package ir.muse.app.feature.home

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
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
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ir.muse.app.core.designsystem.MuseAddToPlaylistDialog
import ir.muse.app.core.designsystem.MuseArtworkImage
import ir.muse.app.core.designsystem.MuseAvatarImage
import ir.muse.app.core.designsystem.MuseBrandMark
import ir.muse.app.core.designsystem.MuseEmptyState
import ir.muse.app.core.designsystem.MuseErrorState
import ir.muse.app.core.designsystem.MuseOfflineBanner
import ir.muse.app.core.designsystem.MuseOfflineShelf
import ir.muse.app.core.designsystem.MuseSectionHeader
import ir.muse.app.core.designsystem.MuseShimmerBox
import ir.muse.app.core.designsystem.MuseTrackActionsSheet
import ir.muse.app.core.designsystem.MuseTrackCard
import ir.muse.app.core.designsystem.MuseTrackRow
import ir.muse.app.core.designsystem.SaffronAmber
import ir.muse.app.data.music.MusicRepository
import ir.muse.app.data.music.NotificationApi
import ir.muse.app.data.music.NotificationItem
import ir.muse.app.domain.model.HomeFeed
import ir.muse.app.domain.model.HomeFeedSection
import ir.muse.app.domain.model.Track
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

internal fun formatPersianRelativeTime(isoTimestamp: String, nowMs: Long = System.currentTimeMillis()): String {
    val clean = isoTimestamp.trim()
    if (clean.isEmpty()) return ""
    val patterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
    )
    // Trim nanosecond precision from Go time.Time JSON (e.g. .123456789Z -> .123Z)
    val normalized = clean.replace(Regex("\\.(\\d{3})\\d+"), ".$1")
    var parsedMs: Long? = null
    for (pattern in patterns) {
        val sdf = SimpleDateFormat(pattern, Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val date = runCatching { sdf.parse(normalized) }.getOrNull()
        if (date != null) {
            parsedMs = date.time
            break
        }
    }
    val ts = parsedMs ?: return ""
    val diffSec = ((nowMs - ts) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60L -> "لحظاتی پیش"
        diffSec < 3_600L -> "${diffSec / 60L} دقیقه پیش"
        diffSec < 86_400L -> "${diffSec / 3_600L} ساعت پیش"
        diffSec < 172_800L -> "دیروز"
        diffSec < 604_800L -> "${diffSec / 86_400L} روز پیش"
        diffSec < 2_592_000L -> "${diffSec / 604_800L} هفته پیش"
        diffSec < 31_536_000L -> "${diffSec / 2_592_000L} ماه پیش"
        else -> "${diffSec / 31_536_000L} سال پیش"
    }
}

private fun defaultSectionTitleFa(section: HomeFeedSection): String {
    section.titleFa?.takeIf { it.isNotBlank() }?.let { return it }
    return when {
        section.id.equals("from_your_artists", ignoreCase = true) -> "بیشتر از هنرمندان محبوب تو"
        section.id.equals("your_genres", ignoreCase = true) -> "محبوب در سبک‌های مورد علاقه‌ات"
        section.id.equals("trending", ignoreCase = true) -> "داغ و پرشنیده"
        section.tasteBreaker -> "خارج از سلیقه معمول"
        else -> section.title
    }
}

private fun greetingForNow(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
    in 5..11 -> "صبح بخیر"
    in 12..16 -> "ظهر بخیر"
    in 17..20 -> "عصر بخیر"
    else -> "شب بخیر"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    musicRepository: MusicRepository,
    currentTrackId: String?,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onOpenProfile: () -> Unit,
    isGuest: Boolean = false,
    userAvatarUrl: String? = null,
    userDisplayName: String? = null,
    onSignInClick: () -> Unit = onOpenProfile,
    onSeeMoreNewReleases: () -> Unit = {},
    onSeeMorePopular: () -> Unit = {},
    onPlayNext: ((Track) -> Unit)? = null,
    onAddToQueue: ((Track) -> Unit)? = null,
    onStartRadio: ((Track) -> Unit)? = null,
    onOpenArtist: ((String) -> Unit)? = null,
    onOpenAlbum: ((String) -> Unit)? = null,
    onOpenPlaylist: ((String) -> Unit)? = null,
    onOpenTrack: ((String) -> Unit)? = null,
    notificationApi: NotificationApi? = null,
    isOnline: Boolean = true,
) {
    val scope = rememberCoroutineScope()
    val likedIds by musicRepository.likedTrackIds.collectAsState()
    val offlineTracks by musicRepository.offlineTracks.collectAsState()
    val offlineTrackSizes by musicRepository.offlineTrackSizes.collectAsState()
    val totalOfflineBytes by musicRepository.totalOfflineBytes.collectAsState()
    var feed by remember { mutableStateOf<HomeFeed?>(null) }
    var randomTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var randomReloadKey by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var actionTrack by remember { mutableStateOf<Track?>(null) }
    var playlistDialogTrack by remember { mutableStateOf<Track?>(null) }
    var showNotifications by remember { mutableStateOf(false) }
    var notifications by remember { mutableStateOf<List<NotificationItem>>(emptyList()) }
    var notificationsLoading by remember { mutableStateOf(false) }
    var notificationsError by remember { mutableStateOf<String?>(null) }
    var notificationsReloadKey by remember { mutableIntStateOf(0) }
    var unreadCount by remember { mutableIntStateOf(0) }
    var selectedMoodKey by remember { mutableStateOf<String?>(null) }
    val colorScheme = MaterialTheme.colorScheme

    LaunchedEffect(notificationApi, isGuest, reloadKey) {
        if (notificationApi == null || isGuest) {
            notifications = emptyList()
            unreadCount = 0
            return@LaunchedEffect
        }
        runCatching { notificationApi.unreadCount().unreadCount }
            .onSuccess { unreadCount = it }
    }

    if (showNotifications && notificationApi != null) {
        LaunchedEffect(showNotifications, notificationsReloadKey) {
            notificationsLoading = true
            notificationsError = null
            runCatching { notificationApi.listNotifications(limit = 30) }
                .onSuccess { res ->
                    notifications = res.notifications
                    unreadCount = res.unreadCount
                }
                .onFailure {
                    notificationsError = it.message ?: "خطا در دریافت اعلان‌ها"
                }
            notificationsLoading = false
        }
        NotificationsSheet(
            userAvatarUrl = userAvatarUrl,
            userDisplayName = userDisplayName,
            notifications = notifications,
            unreadCount = unreadCount,
            loading = notificationsLoading,
            error = notificationsError,
            onDismiss = { showNotifications = false },
            onRetry = { notificationsReloadKey++ },
            onOpenProfile = {
                showNotifications = false
                onOpenProfile()
            },
            onMarkAllRead = {
                scope.launch {
                    runCatching { notificationApi.markAllAsRead() }
                        .onSuccess {
                            unreadCount = 0
                            notifications = notifications.map { it.copy(isRead = true) }
                        }
                }
            },
            onNotificationClick = { item ->
                if (!item.isRead && item.id.isNotBlank()) {
                    notifications = notifications.map {
                        if (it.id == item.id) it.copy(isRead = true) else it
                    }
                    unreadCount = (unreadCount - 1).coerceAtLeast(0)
                    scope.launch {
                        runCatching { notificationApi.markAsRead(item.id) }
                    }
                }
                val entityType = item.entityType?.lowercase().orEmpty()
                val entityId = item.entityId?.trim().orEmpty()
                val kind = entityType.ifBlank { item.type.lowercase() }
                when {
                    kind.contains("track") || kind.contains("release") -> {
                        if (entityId.isNotBlank() && onOpenTrack != null) {
                            showNotifications = false
                            onOpenTrack(entityId)
                        }
                    }
                    kind.contains("album") -> {
                        if (entityId.isNotBlank() && onOpenAlbum != null) {
                            showNotifications = false
                            onOpenAlbum(entityId)
                        }
                    }
                    kind.contains("artist") -> {
                        if (entityId.isNotBlank() && onOpenArtist != null) {
                            showNotifications = false
                            onOpenArtist(entityId)
                        }
                    }
                    kind.contains("playlist") -> {
                        if (entityId.isNotBlank() && onOpenPlaylist != null) {
                            showNotifications = false
                            onOpenPlaylist(entityId)
                        }
                    }
                    kind.contains("profile") || kind.contains("user") || kind.contains("follow") || kind.contains("subscription") -> {
                        showNotifications = false
                        onOpenProfile()
                    }
                }
            },
        )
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

    LaunchedEffect(reloadKey, isGuest, isOnline) {
        withContext(Dispatchers.IO) {
            musicRepository.refreshOfflineTracks()
        }
        if (!isOnline && feed == null) {
            loading = false
            error = "اتصال اینترنت برقرار نیست."
            return@LaunchedEffect
        }
        loading = true
        error = null
        musicRepository.getHomeFeed(isGuest = isGuest, forceRefresh = reloadKey > 0)
            .onSuccess { feed = it }
            .onFailure { error = it.message ?: "خطا در دریافت صفحه خانه" }
        loading = false
    }

    LaunchedEffect(randomReloadKey, feed, isOnline) {
        if (!isOnline) return@LaunchedEffect
        val currentFeed = feed
        val tbTracks = currentFeed?.tasteBreakerTracks
        if (!tbTracks.isNullOrEmpty() && randomReloadKey == 0) {
            randomTracks = tbTracks.take(12)
            return@LaunchedEffect
        }
        musicRepository.getRandomTracks(limit = 24)
            .onSuccess { fetched ->
                val knownIds = buildSet {
                    currentFeed?.forYou?.forEach { add(it.id) }
                    currentFeed?.discoverWeekly?.forEach { add(it.id) }
                    currentFeed?.recentlyPlayed?.forEach { add(it.id) }
                    currentFeed?.featured?.forEach { add(it.id) }
                    currentFeed?.popular?.forEach { add(it.id) }
                    currentFeed?.becauseYouListened?.forEach { add(it.id) }
                }
                val previousIds = randomTracks.map { it.id }.toSet()
                val tbPool = currentFeed?.tasteBreakerTracks.orEmpty()
                val combined = (tbPool + fetched).distinctBy { it.id }
                val outside = combined.filter { it.id !in knownIds && (randomReloadKey == 0 || it.id !in previousIds) }
                val fallback = combined.filter { it.id !in knownIds }
                randomTracks = when {
                    outside.size >= 4 -> outside.shuffled().take(12)
                    fallback.size >= 4 -> fallback.shuffled().take(12)
                    else -> combined.shuffled().take(12)
                }
            }
    }

    val isOfflineState = !isOnline || error != null || feed?.fromCacheOrOffline == true

    PullToRefreshBox(
        isRefreshing = loading && feed != null,
        onRefresh = {
            reloadKey++
            randomReloadKey++
        },
        modifier = Modifier.fillMaxSize(),
    ) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        colorScheme.primary.copy(alpha = 0.06f),
                        colorScheme.background,
                        colorScheme.background,
                    ),
                ),
            ),
        contentPadding = PaddingValues(top = 12.dp, bottom = 168.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        // Top App Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MuseBrandMark(size = 40.dp, cornerRadius = 12.dp)
                    Column {
                        Text(
                            text = greetingForNow(),
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "میوز",
                            style = MaterialTheme.typography.titleLarge,
                            color = colorScheme.onBackground,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable {
                            if (!isGuest && notificationApi != null) {
                                showNotifications = true
                            } else {
                                onOpenProfile()
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(colorScheme.surfaceContainerHigh)
                            .border(
                                width = if (!isGuest && unreadCount > 0) 2.dp else 1.dp,
                                color = if (!isGuest && unreadCount > 0) colorScheme.primary else colorScheme.outlineVariant,
                                shape = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!isGuest && (!userAvatarUrl.isNullOrBlank() || !userDisplayName.isNullOrBlank())) {
                            MuseAvatarImage(
                                url = userAvatarUrl,
                                displayName = userDisplayName,
                                contentDescription = userDisplayName ?: "پروفایل و اعلان‌ها",
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(
                                Icons.Rounded.Person,
                                contentDescription = if (isGuest) "ورود" else "پروفایل و اعلان‌ها",
                                tint = colorScheme.onBackground,
                            )
                        }
                    }
                    if (!isGuest && unreadCount > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(SaffronAmber)
                                .border(1.5.dp, colorScheme.background, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (unreadCount > 9) "9+" else unreadCount.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.onSecondary,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                    }
                }
            }
        }

        // Guest Sign-In Banner — encourages users to log in for personalized experience
        if (isOfflineState) {
            item(key = "home_offline_banner") {
                MuseOfflineBanner(
                    onRetry = {
                        reloadKey++
                        randomReloadKey++
                    },
                )
            }
        }

        if (isOfflineState && offlineTracks.isNotEmpty()) {
            item(key = "home_offline_shelf") {
                MuseOfflineShelf(
                    tracks = offlineTracks,
                    cachedSizes = offlineTrackSizes,
                    totalCachedBytes = totalOfflineBytes,
                    onPlayTrack = onPlayTrack,
                )
            }
        }

        if (isGuest) {
            item(key = "guest_login_banner") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(colorScheme.surfaceContainer)
                        .border(
                            width = 1.dp,
                            color = colorScheme.outlineVariant,
                            shape = RoundedCornerShape(22.dp),
                        )
                        .clickable { onSignInClick() }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(colorScheme.primary.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = colorScheme.primary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "وارد شو و تجربه کامل‌تر داشته باش",
                                style = MaterialTheme.typography.labelLarge,
                                color = colorScheme.onSurface,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "ذخیره علاقه‌مندی‌ها، پلی‌لیست و پیشنهادهای شخصی",
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Button(
                            onClick = onSignInClick,
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colorScheme.primary,
                                contentColor = colorScheme.onPrimary,
                            ),
                        ) {
                            Text(
                                text = "ورود",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }

        if (loading) {
            item {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    MuseShimmerBox(Modifier.fillMaxWidth().height(124.dp), RoundedCornerShape(28.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        MuseShimmerBox(Modifier.size(148.dp), RoundedCornerShape(20.dp))
                        MuseShimmerBox(Modifier.size(148.dp), RoundedCornerShape(20.dp))
                    }
                    MuseShimmerBox(Modifier.fillMaxWidth().height(64.dp), RoundedCornerShape(18.dp))
                    MuseShimmerBox(Modifier.fillMaxWidth().height(64.dp), RoundedCornerShape(18.dp))
                    MuseShimmerBox(Modifier.fillMaxWidth().height(64.dp), RoundedCornerShape(18.dp))
                }
            }
        } else if (error != null) {
            item {
                MuseErrorState(message = error!!, onRetry = { reloadKey++ })
            }
        } else {
            val data = feed ?: HomeFeed()
            val heroQueue = when {
                data.forYou.isNotEmpty() -> data.forYou
                data.becauseYouListened.isNotEmpty() -> data.becauseYouListened
                data.discoverWeekly.isNotEmpty() -> data.discoverWeekly
                data.featured.isNotEmpty() -> data.featured
                data.popular.isNotEmpty() -> data.popular
                else -> data.newReleases
            }
            val hero = heroQueue.firstOrNull()

            if (hero != null) {
                item {
                    SpotlightHeroCard(
                        track = hero,
                        onPlay = { onPlayTrack(hero, heroQueue) },
                    )
                }
            }

            // Minimal Mood Explorer block strip (mirrors frontend PageAIMoodExplorer.vue)
            val moodPool = (data.forYou + data.popular + data.newReleases + randomTracks).distinctBy { it.id }
            if (moodPool.isNotEmpty()) {
                val moments = listOf(
                    Triple("chill", "شبانه و آرام", "اتمسفریک · نرم") to Color(0xFF334155),
                    Triple("energetic", "پرانرژی", "ریتم بالا · هیجان") to Color(0xFFD97706),
                    Triple("focus", "تمرکز", "آرام · بی‌حاشیه") to Color(0xFF0F766E),
                    Triple("nostalgic", "نوستالژی", "خاطره · گرم") to Color(0xFF6D28D9),
                    Triple("happy", "شاد", "سبک · مثبت") to Color(0xFF0284C7),
                    Triple("fresh", "کشف تازه", "خارج از سلیقه") to Color(0xFFBE123C),
                )
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        MuseSectionHeader(title = "حال‌وهوای لحظه‌ای")
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(moments.size, key = { "mm_${moments[it].first.first}" }) { idx ->
                                val (meta, accent) = moments[idx]
                                val (moodKey, label, subtitle) = meta
                                val isSelected = selectedMoodKey == moodKey
                                Column(
                                    modifier = Modifier
                                        .width(136.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(
                                            Brush.linearGradient(
                                                colors = listOf(
                                                    accent.copy(alpha = if (isSelected) 0.92f else 0.72f),
                                                    accent.copy(alpha = if (isSelected) 0.65f else 0.38f),
                                                ),
                                            ),
                                        )
                                        .border(
                                            width = if (isSelected) 1.5.dp else 1.dp,
                                            color = if (isSelected) Color.White.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.12f),
                                            shape = RoundedCornerShape(18.dp),
                                        )
                                        .clickable {
                                            selectedMoodKey = moodKey
                                            val slice = if (moodKey == "fresh" && randomTracks.isNotEmpty()) {
                                                randomTracks.shuffled().take(12)
                                            } else {
                                                moodPool.shuffled().take(12).ifEmpty { moodPool }
                                            }
                                            slice.firstOrNull()?.let { first ->
                                                onPlayTrack(first, slice)
                                            }
                                        }
                                        .padding(horizontal = 14.dp, vertical = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.80f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (data.forYou.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        MuseSectionHeader(title = "برای تو")
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(data.forYou, key = { "fy_${it.id}" }) { track ->
                                MuseTrackCard(
                                    track = track,
                                    onClick = { onPlayTrack(track, data.forYou) },
                                )
                            }
                        }
                    }
                }
            }

            if (data.becauseYouListened.isNotEmpty() && !data.becauseSeedTitle.isNullOrBlank()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        MuseSectionHeader(title = "چون به «${data.becauseSeedTitle}» گوش دادید")
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(data.becauseYouListened, key = { "byl_${it.id}" }) { track ->
                                MuseTrackCard(
                                    track = track,
                                    onClick = { onPlayTrack(track, data.becauseYouListened) },
                                )
                            }
                        }
                    }
                }
            }

            if (data.discoverWeekly.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        MuseSectionHeader(title = "کشف هفتگی")
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(data.discoverWeekly, key = { "dw_${it.id}" }) { track ->
                                MuseTrackCard(
                                    track = track,
                                    onClick = { onPlayTrack(track, data.discoverWeekly) },
                                )
                            }
                        }
                    }
                }
            }

            // Enriched backend recommendation shelves (titleFa, reasonCode, taste_breaker)
            val extraSections = data.sections.filter { sec ->
                sec.items.isNotEmpty() &&
                    !sec.id.equals("recently_played", ignoreCase = true) &&
                    !sec.id.equals("for_you", ignoreCase = true) &&
                    !sec.id.equals("trending", ignoreCase = true) &&
                    !sec.id.startsWith("because_of_", ignoreCase = true) &&
                    !sec.tasteBreaker
            }
            if (extraSections.isNotEmpty()) {
                items(extraSections, key = { "sec_${it.id}" }) { section ->
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            MuseSectionHeader(title = defaultSectionTitleFa(section))
                            if (!section.subtitle.isNullOrBlank()) {
                                Text(
                                    text = section.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(section.items, key = { "sec_${section.id}_${it.id}" }) { track ->
                                MuseTrackCard(
                                    track = track,
                                    onClick = { onPlayTrack(track, section.items) },
                                )
                            }
                        }
                    }
                }
            }

            // Suggested Artists (circular avatars to distinguish from square track covers)
            val suggestedArtists = buildList {
                addAll(data.becauseYouListened)
                addAll(data.recentlyPlayed)
                addAll(data.forYou)
                addAll(data.featured)
                addAll(data.popular)
                addAll(data.newReleases)
            }.filter { it.artistId.isNotBlank() && it.artistName.isNotBlank() }
                .distinctBy { it.artistId }
                .take(10)

            if (suggestedArtists.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        MuseSectionHeader(title = "هنرمندان پیشنهادی")
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            items(suggestedArtists, key = { "art_${it.artistId}" }) { track ->
                                Column(
                                    modifier = Modifier
                                        .width(96.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            if (onOpenArtist != null) onOpenArtist(track.artistId)
                                            else onPlayTrack(track, listOf(track))
                                        }
                                        .padding(vertical = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    MuseArtworkImage(
                                        url = track.coverUrl,
                                        contentDescription = track.artistName,
                                        modifier = Modifier.size(86.dp),
                                        shape = CircleShape,
                                        iconSize = 28.dp,
                                    )
                                    Text(
                                        text = track.artistName,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Trends section (distinct from Popular — prioritizes featured / fresh tracks)
            val popularIds = data.popular.map { it.id }.toSet()
            val trendingTracks = (data.featured + data.discoverWeekly + data.newReleases)
                .distinctBy { it.id }
                .filter { it.id !in popularIds }
                .ifEmpty { data.featured.distinctBy { it.id } }
                .take(8)

            if (trendingTracks.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        MuseSectionHeader(title = "ترندهای امروز")
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(trendingTracks.size, key = { "trnd_${trendingTracks[it].id}" }) { idx ->
                                val track = trendingTracks[idx]
                                Box(modifier = Modifier.width(148.dp)) {
                                    MuseTrackCard(
                                        track = track,
                                        onClick = { onPlayTrack(track, trendingTracks) },
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(6.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.72f))
                                            .padding(horizontal = 8.dp, vertical = 2.dp),
                                    ) {
                                        Text(
                                            text = "#${idx + 1}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SaffronAmber,
                                            fontWeight = FontWeight.ExtraBold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (data.newReleases.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        MuseSectionHeader(
                            title = "جدیدترین‌ها",
                            actionLabel = "مشاهده همه",
                            onActionClick = onSeeMoreNewReleases,
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(data.newReleases, key = { it.id }) { track ->
                                MuseTrackCard(
                                    track = track,
                                    onClick = { onPlayTrack(track, data.newReleases) },
                                )
                            }
                        }
                    }
                }
            }

            if (data.popular.isNotEmpty()) {
                item {
                    MuseSectionHeader(
                        title = "محبوب‌ترین‌ها",
                        actionLabel = "مشاهده همه",
                        onActionClick = onSeeMorePopular,
                    )
                }
                items(data.popular.take(15), key = { "pop_${it.id}" }) { track ->
                    val isLiked = likedIds.contains(track.id)
                    MuseTrackRow(
                        track = track,
                        isActive = track.id == currentTrackId,
                        isLiked = isLiked,
                        subtitleBadge = if (offlineTrackSizes.containsKey(track.id)) "آفلاین" else null,
                        onToggleLike = if (!isGuest) {
                            { scope.launch { musicRepository.toggleLikeTrack(track) } }
                        } else null,
                        onMoreClick = { actionTrack = track },
                        onClick = { onPlayTrack(track, data.popular) },
                        modifier = Modifier.padding(horizontal = 10.dp),
                    )
                }
            }

            if (data.recentlyPlayed.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        MuseSectionHeader(title = "اخیراً شنیده‌شده")
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(data.recentlyPlayed, key = { "rec_${it.id}" }) { track ->
                                MuseTrackCard(
                                    track = track,
                                    onClick = { onPlayTrack(track, data.recentlyPlayed) },
                                )
                            }
                        }
                    }
                }
            }

            if (isGuest) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        colorScheme.primary.copy(alpha = 0.14f),
                                        colorScheme.surfaceContainer,
                                        SaffronAmber.copy(alpha = 0.08f),
                                    ),
                                ),
                            )
                            .border(1.dp, colorScheme.outlineVariant, RoundedCornerShape(22.dp))
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = colorScheme.primary,
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = "تجربه شخصی در میوز",
                                style = MaterialTheme.typography.titleMedium,
                                color = colorScheme.onSurface,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Text(
                            text = "وارد حساب شو تا آهنگ‌های مورد علاقه‌ات را ذخیره کنی، پلی‌لیست بسازی و پیشنهادهای مخصوص خودت را دریافت کنی.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = onSignInClick,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colorScheme.primary,
                                contentColor = colorScheme.onPrimary,
                            ),
                            modifier = Modifier.fillMaxWidth().height(44.dp),
                        ) {
                            Text("ورود / ثبت‌نام", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            if (randomTracks.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(SaffronAmber.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shuffle,
                                        contentDescription = null,
                                        tint = SaffronAmber,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Column {
                                    Text(
                                        text = "خارج از سلیقه معمول",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colorScheme.onSurface,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = "آهنگ‌های تصادفی برای کشف تجربه‌های تازه",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(CircleShape)
                                    .background(colorScheme.surfaceContainerHigh)
                                    .border(1.dp, colorScheme.outlineVariant, CircleShape)
                                    .clickable {
                                        randomReloadKey++
                                        if (feed?.tasteBreakerTracks?.isNotEmpty() == true) {
                                            reloadKey++
                                        }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "تغییر پیشنهادها",
                                    tint = colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "تغییر",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colorScheme.onSurface,
                                )
                            }
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(randomTracks, key = { "random_${it.id}" }) { track ->
                                MuseTrackCard(
                                    track = track,
                                    onClick = { onPlayTrack(track, randomTracks) },
                                )
                            }
                        }
                    }
                }
            }

            if (
                data.forYou.isEmpty() &&
                data.discoverWeekly.isEmpty() &&
                data.becauseYouListened.isEmpty() &&
                data.recentlyPlayed.isEmpty() &&
                data.featured.isEmpty() &&
                data.newReleases.isEmpty() &&
                data.popular.isEmpty()
            ) {
                item {
                    MuseEmptyState(
                        title = "فعلاً محتوایی در این بخش نیست",
                        subtitle = "کمی بعد دوباره سر بزن یا موسیقی جستجو کن",
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun SpotlightHeroCard(
    track: Track,
    onPlay: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .shadow(18.dp, RoundedCornerShape(22.dp), ambientColor = Color.Black.copy(alpha = 0.55f))
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        colorScheme.primary.copy(alpha = 0.18f),
                        colorScheme.surfaceContainer,
                        SaffronAmber.copy(alpha = 0.10f),
                    ),
                ),
            )
            .border(1.dp, colorScheme.outlineVariant, RoundedCornerShape(22.dp))
            .clickable(onClick = onPlay)
            .padding(16.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            MuseArtworkImage(
                url = track.coverUrl,
                contentDescription = track.title,
                modifier = Modifier.size(84.dp),
                shape = RoundedCornerShape(16.dp),
                iconSize = 36.dp,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(colorScheme.primary.copy(alpha = 0.15f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(12.dp),
                    )
                    Text(
                        text = "پیشنهاد ویژه",
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = colorScheme.onSurface,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = track.artistName,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .shadow(12.dp, CircleShape, ambientColor = colorScheme.primary.copy(alpha = 0.45f), spotColor = colorScheme.primary.copy(alpha = 0.45f))
                    .clip(CircleShape)
                    .background(colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = "پخش",
                    tint = colorScheme.onPrimary,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotificationsSheet(
    userAvatarUrl: String?,
    userDisplayName: String?,
    notifications: List<NotificationItem>,
    unreadCount: Int,
    loading: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onOpenProfile: () -> Unit,
    onMarkAllRead: () -> Unit,
    onNotificationClick: (NotificationItem) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenProfile)
                        .padding(vertical = 4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(colorScheme.surfaceContainerHigh)
                            .border(1.dp, colorScheme.primary.copy(alpha = 0.4f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!userAvatarUrl.isNullOrBlank() || !userDisplayName.isNullOrBlank()) {
                            MuseAvatarImage(
                                url = userAvatarUrl,
                                displayName = userDisplayName,
                                contentDescription = userDisplayName ?: "پروفایل",
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = "پروفایل",
                                tint = colorScheme.onSurface,
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = userDisplayName?.takeIf { it.isNotBlank() } ?: "حساب کاربری من",
                            style = MaterialTheme.typography.titleSmall,
                            color = colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "مشاهده پروفایل و تنظیمات",
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.primary,
                        )
                    }
                }
                if (unreadCount > 0) {
                    TextButton(
                        onClick = onMarkAllRead,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = "همه خوانده شد",
                            style = MaterialTheme.typography.labelLarge,
                            color = colorScheme.primary,
                        )
                    }
                }
            }
            HorizontalDivider(color = colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "اعلان‌ها",
                    style = MaterialTheme.typography.titleMedium,
                    color = colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                )
                if (unreadCount > 0) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colorScheme.primaryContainer)
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = "$unreadCount خوانده‌نشده",
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            when {
                loading && notifications.isEmpty() -> {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(vertical = 8.dp),
                    ) {
                        repeat(3) {
                            MuseShimmerBox(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(72.dp),
                                shape = RoundedCornerShape(16.dp),
                            )
                        }
                    }
                }
                error != null && notifications.isEmpty() -> {
                    MuseErrorState(
                        message = error,
                        onRetry = onRetry,
                    )
                }
                notifications.isEmpty() -> {
                    MuseEmptyState(
                        title = "فعلاً اعلانی ندارید",
                        subtitle = "انتشار آهنگ جدید، دنبال‌شدن و پلی‌لیست‌های اشتراکی اینجا نمایش داده می‌شوند",
                    )
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 16.dp),
                    ) {
                        items(notifications, key = { "notif_${it.id}_${it.createdAt}" }) { item ->
                            NotificationCard(
                                item = item,
                                onClick = { onNotificationClick(item) },
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun NotificationCard(
    item: NotificationItem,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val kind = (item.entityType ?: item.type).lowercase()
    val (icon, iconTint, iconBg) = when {
        kind.contains("track") || kind.contains("release") || kind.contains("album") -> Triple(
            Icons.Rounded.Album,
            colorScheme.onPrimaryContainer,
            colorScheme.primaryContainer,
        )
        kind.contains("follow") || kind.contains("user") || kind.contains("profile") -> Triple(
            Icons.Rounded.PersonAdd,
            colorScheme.onSecondaryContainer,
            colorScheme.secondaryContainer,
        )
        kind.contains("playlist") -> Triple(
            Icons.AutoMirrored.Rounded.QueueMusic,
            colorScheme.onPrimaryContainer,
            colorScheme.primaryContainer,
        )
        kind.contains("subscription") -> Triple(
            Icons.Rounded.AutoAwesome,
            colorScheme.onSecondaryContainer,
            colorScheme.secondaryContainer,
        )
        else -> Triple(
            Icons.Rounded.Notifications,
            colorScheme.onSurfaceVariant,
            colorScheme.surfaceContainerHigh,
        )
    }
    val relativeTime = remember(item.createdAt) { formatPersianRelativeTime(item.createdAt) }
    val cardBg = if (!item.isRead) {
        colorScheme.primaryContainer.copy(alpha = 0.24f)
    } else {
        colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)
    }
    val borderColor = if (!item.isRead) {
        colorScheme.primary.copy(alpha = 0.28f)
    } else {
        colorScheme.outlineVariant.copy(alpha = 0.5f)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(1.dp, borderColor, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(iconBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = item.title.ifBlank { "اعلان جدید" },
                    style = MaterialTheme.typography.titleSmall,
                    color = colorScheme.onSurface,
                    fontWeight = if (!item.isRead) FontWeight.ExtraBold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (!item.isRead) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(colorScheme.primary),
                    )
                }
            }
            if (item.body.isNotBlank()) {
                Text(
                    text = item.body,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (relativeTime.isNotBlank()) {
                Text(
                    text = relativeTime,
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                )
            }
        }
    }
}
