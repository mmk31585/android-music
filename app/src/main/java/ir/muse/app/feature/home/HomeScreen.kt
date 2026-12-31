package ir.muse.app.feature.home

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.ui.platform.LocalHapticFeedback
import ir.muse.app.core.designsystem.MuseHaptics
import ir.muse.app.core.designsystem.bounceClick
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

internal fun formatNotificationBadgeCount(count: Int): String? = when {
    count <= 0 -> null
    count > 99 -> "99+"
    else -> count.toString()
}

internal data class HomeGreeting(
    val headline: String,
    val subtitle: String,
)

internal fun buildHomeGreeting(
    hourOfDay: Int,
    displayName: String? = null,
    isGuest: Boolean = false,
): HomeGreeting {
    val normalizedHour = ((hourOfDay % 24) + 24) % 24
    val base = when (normalizedHour) {
        in 5..11 -> "صبح بخیر"
        in 12..16 -> "ظهر بخیر"
        in 17..20 -> "عصر بخیر"
        else -> "شب بخیر"
    }
    val subtitle = when (normalizedHour) {
        in 5..11 -> if (isGuest) "یه شروع خوب با آهنگای تازه" else "یه شروع آروم و دلنشین برای امروزت"
        in 12..16 -> if (isGuest) "چه حس‌وحالی به کارت میاد؟" else "وسط روزتو با یه موسیقی خوب بساز"
        in 17..20 -> if (isGuest) "وقتِ استراحت و شنیدن آهنگای محبوبته" else "وقتِ استراحته، پلی کن و نفس بکش"
        else -> if (isGuest) "آهنگای نرم و شبانه آماده پخشه" else "یه پلی‌لیست شبانه و آروم منتظرته"
    }
    val cleanName = if (isGuest) {
        null
    } else {
        displayName?.trim()?.removePrefix("@")?.trim()?.takeIf { it.isNotBlank() }
    }
    val headline = if (cleanName != null) "$base، $cleanName" else base
    return HomeGreeting(headline = headline, subtitle = subtitle)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    musicRepository: MusicRepository,
    currentTrackId: String?,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onOpenProfile: () -> Unit,
    isGuest: Boolean = false,
    userAvatarUrl: String? = null,
    userDisplayName: String? = null,
    currentUserId: String? = null,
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
    var markingReadIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var markingAllRead by remember { mutableStateOf(false) }
    var lastNotificationsUserId by remember { mutableStateOf<String?>(null) }
    var lifecycleResumeTick by remember { mutableIntStateOf(0) }
    var currentHour by remember { mutableIntStateOf(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) }
    var selectedMoodKey by remember { mutableStateOf<String?>(null) }
    val colorScheme = MaterialTheme.colorScheme
    val lifecycleOwner = LocalLifecycleOwner.current
    val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val homeGreeting = remember(currentHour, userDisplayName, isGuest) {
        buildHomeGreeting(
            hourOfDay = currentHour,
            displayName = userDisplayName,
            isGuest = isGuest,
        )
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                lifecycleResumeTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(notificationApi, isGuest, currentUserId) {
        val accountSwitched =
            lastNotificationsUserId != null &&
                currentUserId != null &&
                lastNotificationsUserId != currentUserId
        if (notificationApi == null || isGuest || accountSwitched) {
            notifications = emptyList()
            notificationsError = null
            unreadCount = 0
            markingReadIds = emptySet()
            markingAllRead = false
        }
        if (notificationApi == null || isGuest) {
            showNotifications = false
            lastNotificationsUserId = null
        } else if (currentUserId != null) {
            lastNotificationsUserId = currentUserId
        }
    }

    LaunchedEffect(notificationApi, isGuest, currentUserId, reloadKey, lifecycleResumeTick, isOnline) {
        if (notificationApi == null || isGuest || !isOnline) {
            return@LaunchedEffect
        }
        runCatching { notificationApi.unreadCount().unreadCount.coerceAtLeast(0) }
            .onSuccess { count ->
                if (markingReadIds.isEmpty() && !markingAllRead) {
                    unreadCount = count
                }
            }
    }

    if (showNotifications && notificationApi != null) {
        LaunchedEffect(showNotifications, notificationsReloadKey) {
            // Keep existing notifications visible while refreshing so they never flash away.
            if (notifications.isEmpty()) {
                notificationsLoading = true
            }
            notificationsError = null
            runCatching { notificationApi.listNotifications(limit = 50) }
                .onSuccess { res ->
                    notifications = res.notifications
                    unreadCount = res.unreadCount.coerceAtLeast(0)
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
            markingAllRead = markingAllRead,
            onDismiss = { showNotifications = false },
            onRetry = { notificationsReloadKey++ },
            onOpenProfile = {
                showNotifications = false
                onOpenProfile()
            },
            onMarkAllRead = {
                if (markingAllRead || (unreadCount == 0 && notifications.none { !it.isRead })) {
                    return@NotificationsSheet
                }
                val previousNotifications = notifications
                val previousUnread = unreadCount
                markingAllRead = true
                notificationsError = null
                unreadCount = 0
                notifications = notifications.map { it.copy(isRead = true) }
                scope.launch {
                    runCatching { notificationApi.markAllAsRead() }
                        .onFailure { err ->
                            notifications = previousNotifications
                            unreadCount = previousUnread
                            notificationsError = err.message ?: "خطا در علامت‌گذاری اعلان‌ها"
                        }
                    markingAllRead = false
                }
            },
            onNotificationClick = { item ->
                if (!item.isRead && item.id.isNotBlank() && item.id !in markingReadIds) {
                    val targetId = item.id
                    markingReadIds = markingReadIds + targetId
                    notificationsError = null
                    notifications = notifications.map {
                        if (it.id == targetId) it.copy(isRead = true) else it
                    }
                    unreadCount = (unreadCount - 1).coerceAtLeast(0)
                    scope.launch {
                        runCatching { notificationApi.markAsRead(targetId) }
                            .onFailure {
                                if (!markingAllRead) {
                                    notifications = notifications.map {
                                        if (it.id == targetId) it.copy(isRead = false) else it
                                    }
                                    unreadCount = unreadCount + 1
                                }
                            }
                        markingReadIds = markingReadIds - targetId
                        if (markingReadIds.isEmpty() && !markingAllRead && isOnline) {
                            runCatching { notificationApi.unreadCount().unreadCount.coerceAtLeast(0) }
                                .onSuccess { serverCount -> unreadCount = serverCount }
                        }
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
        contentPadding = PaddingValues(top = 12.dp, bottom = 176.dp + navBarBottomPadding),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        // Sticky Top App Header
        stickyHeader(key = "home_sticky_header") {
            val badgeText = if (!isGuest) formatNotificationBadgeCount(unreadCount) else null
            val avatarActionDesc = when {
                isGuest -> "ورود به حساب"
                unreadCount > 0 -> "پروفایل و اعلان‌ها، $unreadCount اعلان خوانده‌نشده"
                else -> "پروفایل و اعلان‌ها"
            }
            val avatarInteraction = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colorScheme.background.copy(alpha = 0.96f))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MuseBrandMark(size = 42.dp, cornerRadius = 13.dp)
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = homeGreeting.headline,
                            style = MaterialTheme.typography.titleMedium,
                            color = colorScheme.onBackground,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = homeGreeting.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                // Outer touch target is intentionally NOT clipped so the unread badge never clips.
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .semantics { contentDescription = avatarActionDesc }
                        .clickable(
                            interactionSource = avatarInteraction,
                            indication = ripple(bounded = false, radius = 24.dp),
                            role = Role.Button,
                            onClickLabel = avatarActionDesc,
                        ) {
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
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(colorScheme.surfaceContainerHigh)
                            .border(
                                width = if (badgeText != null) 2.dp else 1.dp,
                                color = if (badgeText != null) colorScheme.primary else colorScheme.outlineVariant,
                                shape = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!isGuest && (!userAvatarUrl.isNullOrBlank() || !userDisplayName.isNullOrBlank())) {
                            MuseAvatarImage(
                                url = userAvatarUrl,
                                displayName = userDisplayName,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = colorScheme.onBackground,
                            )
                        }
                    }
                    if (badgeText != null) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 2.dp, y = (-2).dp)
                                .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
                                .background(SaffronAmber, CircleShape)
                                .border(2.dp, colorScheme.background, CircleShape)
                                .padding(
                                    horizontal = if (badgeText.length > 1) 6.dp else 4.dp,
                                    vertical = 2.dp,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    lineHeight = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                ),
                                color = colorScheme.onSecondary,
                                maxLines = 1,
                                softWrap = false,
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
            val errMsg = error.orEmpty()
            item {
                MuseErrorState(message = errMsg, onRetry = { reloadKey++ })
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
                                val moodHaptics = LocalHapticFeedback.current
                                val (meta, accent) = moments[idx]
                                val (moodKey, label, subtitle) = meta
                                val isSelected = selectedMoodKey == moodKey
                                Column(
                                    modifier = Modifier
                                        .width(136.dp)
                                        .bounceClick(pressedScale = 0.94f)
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
                                            MuseHaptics.tick(moodHaptics)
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
                        val forYouItems = data.forYou.distinctBy { it.id }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(forYouItems, key = { "fy_${it.id}" }) { track ->
                                MuseTrackCard(
                                    track = track,
                                    onClick = { onPlayTrack(track, forYouItems) },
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
                        val becauseItems = data.becauseYouListened.distinctBy { it.id }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(becauseItems, key = { "byl_${it.id}" }) { track ->
                                MuseTrackCard(
                                    track = track,
                                    onClick = { onPlayTrack(track, becauseItems) },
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
                        val discoverItems = data.discoverWeekly.distinctBy { it.id }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(discoverItems, key = { "dw_${it.id}" }) { track ->
                                MuseTrackCard(
                                    track = track,
                                    onClick = { onPlayTrack(track, discoverItems) },
                                )
                            }
                        }
                    }
                }
            }

            // Suggested Artists shelf so users can jump straight into Artist Profiles
            if (onOpenArtist != null) {
                val suggestedArtists = (
                    data.discoverWeekly + data.popular + data.newReleases
                )
                    .filter { it.artistId.isNotBlank() && it.artistName.isNotBlank() }
                    .distinctBy { it.artistId }
                    .take(12)
                if (suggestedArtists.isNotEmpty()) {
                    item(key = "home_suggested_artists") {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            MuseSectionHeader(title = "هنرمندان پیشنهادی")
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                items(suggestedArtists, key = { "sug_ar_${it.artistId}" }) { item ->
                                    Column(
                                        modifier = Modifier
                                            .width(92.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { onOpenArtist(item.artistId) }
                                            .padding(vertical = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        MuseArtworkImage(
                                            url = item.coverUrl,
                                            contentDescription = item.artistName,
                                            modifier = Modifier.size(84.dp),
                                            shape = CircleShape,
                                            iconSize = 28.dp,
                                            fallbackIcon = Icons.Rounded.Person,
                                            fallbackLabel = item.artistName,
                                        )
                                        Text(
                                            text = item.artistName,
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
            }.distinctBy { it.id }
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
                        val sectionItems = section.items.distinctBy { it.id }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(sectionItems, key = { "sec_${section.id}_${it.id}" }) { track ->
                                MuseTrackCard(
                                    track = track,
                                    onClick = { onPlayTrack(track, sectionItems) },
                                )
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
                        val newReleaseItems = data.newReleases.distinctBy { it.id }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(newReleaseItems, key = { it.id }) { track ->
                                MuseTrackCard(
                                    track = track,
                                    onClick = { onPlayTrack(track, newReleaseItems) },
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
                items(data.popular.distinctBy { it.id }.take(15), key = { "pop_${it.id}" }) { track ->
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
                        val recentItems = data.recentlyPlayed.distinctBy { it.id }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(recentItems, key = { "rec_${it.id}" }) { track ->
                                MuseTrackCard(
                                    track = track,
                                    onClick = { onPlayTrack(track, recentItems) },
                                )
                            }
                        }
                    }
                }
            }

            // Suggested Artists — placed lower on Home and fetches each artist's real portrait image
            // (instead of reusing the track's cover artwork).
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
                item(key = "home_suggested_artists") {
                    var artistAvatars by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
                    val artistIdsKey = remember(suggestedArtists) { suggestedArtists.joinToString(",") { it.artistId } }
                    LaunchedEffect(artistIdsKey) {
                        val resolved = mutableMapOf<String, String>()
                        suggestedArtists.forEach { t ->
                            val cached = artistAvatars[t.artistId]
                            if (!cached.isNullOrBlank()) {
                                resolved[t.artistId] = cached
                            } else {
                                runCatching {
                                    musicRepository.getArtistDetail(t.artistId).getOrNull()?.first?.imageUrl
                                }.getOrNull()?.takeIf { it.isNotBlank() }?.let { url ->
                                    resolved[t.artistId] = url
                                }
                            }
                        }
                        if (resolved.isNotEmpty()) {
                            artistAvatars = artistAvatars + resolved
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        MuseSectionHeader(title = "هنرمندان پیشنهادی")
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            items(suggestedArtists, key = { "art_${it.artistId}" }) { track ->
                                val realArtistAvatar = artistAvatars[track.artistId]
                                Column(
                                    modifier = Modifier
                                        .width(104.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable {
                                            if (onOpenArtist != null) onOpenArtist(track.artistId)
                                            else onPlayTrack(track, listOf(track))
                                        }
                                        .padding(vertical = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(92.dp)
                                            .clip(CircleShape)
                                            .border(1.5.dp, colorScheme.primary.copy(alpha = 0.28f), CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        MuseArtworkImage(
                                            url = realArtistAvatar,
                                            contentDescription = track.artistName,
                                            modifier = Modifier.fillMaxSize(),
                                            shape = CircleShape,
                                            iconSize = 34.dp,
                                            fallbackIcon = Icons.Rounded.Person,
                                        )
                                    }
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
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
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
                        val uniqueRandomTracks = randomTracks.distinctBy { it.id }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(uniqueRandomTracks, key = { "random_${it.id}" }) { track ->
                                MuseTrackCard(
                                    track = track,
                                    onClick = { onPlayTrack(track, uniqueRandomTracks) },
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

private enum class NotificationFilter {
    ALL,
    UNREAD,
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
    markingAllRead: Boolean,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onOpenProfile: () -> Unit,
    onMarkAllRead: () -> Unit,
    onNotificationClick: (NotificationItem) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    var selectedFilter by remember { mutableStateOf(NotificationFilter.ALL) }
    val filteredNotifications = remember(notifications, selectedFilter) {
        if (selectedFilter == NotificationFilter.UNREAD) {
            notifications.filter { !it.isRead }
        } else {
            notifications
        }
    }
    val hasUnread = unreadCount > 0 || notifications.any { !it.isRead }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colorScheme.surfaceContainer,
        dragHandle = {
            BottomSheetDefaults.DragHandle(color = colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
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
                if (hasUnread) {
                    TextButton(
                        onClick = onMarkAllRead,
                        enabled = !markingAllRead,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DoneAll,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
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
                            .padding(horizontal = 10.dp, vertical = 4.dp),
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
            // Filter chips: همه / خوانده‌نشده
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val allSelected = selectedFilter == NotificationFilter.ALL
                val unreadSelected = selectedFilter == NotificationFilter.UNREAD
                val chipColors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = colorScheme.primaryContainer,
                    selectedLabelColor = colorScheme.onPrimaryContainer,
                    selectedLeadingIconColor = colorScheme.onPrimaryContainer,
                    containerColor = colorScheme.surfaceContainerHigh,
                    labelColor = colorScheme.onSurfaceVariant,
                )
                FilterChip(
                    selected = allSelected,
                    onClick = { selectedFilter = NotificationFilter.ALL },
                    label = {
                        Text(
                            text = if (notifications.isNotEmpty()) "همه (${notifications.size})" else "همه",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    },
                    leadingIcon = if (allSelected) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    } else null,
                    shape = CircleShape,
                    colors = chipColors,
                    modifier = Modifier.heightIn(min = 48.dp),
                )
                FilterChip(
                    selected = unreadSelected,
                    onClick = { selectedFilter = NotificationFilter.UNREAD },
                    label = {
                        Text(
                            text = if (unreadCount > 0) "خوانده‌نشده ($unreadCount)" else "خوانده‌نشده",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    },
                    leadingIcon = if (unreadSelected) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    } else null,
                    shape = CircleShape,
                    colors = chipColors,
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
            if (error != null && notifications.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colorScheme.errorContainer)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onErrorContainer,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = onRetry,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = "تلاش مجدد",
                            style = MaterialTheme.typography.labelMedium,
                            color = colorScheme.onErrorContainer,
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
                        subtitle = "آهنگ‌های جدید هنرمندان محبوبت، پلی‌لیست‌های اشتراکی و خبرهای مهم اینجا میان.",
                    )
                }
                filteredNotifications.isEmpty() -> {
                    MuseEmptyState(
                        title = "همه اعلان‌ها خوانده شده‌اند",
                        subtitle = "هیچ اعلان خوانده‌نشده‌ای باقی نمونده.",
                        actionLabel = "مشاهده همه",
                        onAction = { selectedFilter = NotificationFilter.ALL },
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
                        val uniqueNotifications = filteredNotifications.distinctBy { "${it.id}_${it.createdAt}" }
                        items(uniqueNotifications, key = { "notif_${it.id}_${it.createdAt}" }) { item ->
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
    val kind = "${item.entityType.orEmpty()} ${item.type}".lowercase()
    val (icon, iconTint, iconBg) = when {
        kind.contains("album") -> Triple(
            Icons.Rounded.Album,
            colorScheme.onPrimaryContainer,
            colorScheme.primaryContainer,
        )
        kind.contains("track") || kind.contains("release") -> Triple(
            Icons.Rounded.MusicNote,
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
        kind.contains("subscription") || kind.contains("welcome") -> Triple(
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
