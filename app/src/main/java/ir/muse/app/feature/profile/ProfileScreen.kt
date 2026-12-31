package ir.muse.app.feature.profile

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ir.muse.app.core.datastore.UserPreferencesStore
import ir.muse.app.core.designsystem.MuseAvatarImage
import ir.muse.app.core.designsystem.MusePlaylistCover
import ir.muse.app.core.designsystem.MuseTrackRow
import ir.muse.app.core.designsystem.accentColorForName
import ir.muse.app.data.auth.AuthRepository
import ir.muse.app.data.music.MusicRepository
import ir.muse.app.domain.model.Playlist
import ir.muse.app.domain.model.Track
import ir.muse.app.domain.model.User
import ir.muse.app.domain.model.resolveAssetUrl
import ir.muse.app.feature.auth.NamedAvatarPicker
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import java.io.File

private fun dirSizeMb(dir: File): Double {
    if (!dir.exists()) return 0.0
    val bytes = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    return bytes / (1024.0 * 1024.0)
}

/**
 * Profile & Settings screen built with Material 3 implicit containment:
 * single solid surface, section titles, and subtle outlineVariant dividers
 * instead of nested rounded bordered cards.
 */
@Composable
fun ProfileScreen(
    user: User,
    authRepository: AuthRepository,
    onBack: () -> Unit,
    onLoggedOut: () -> Unit,
    musicRepository: MusicRepository? = null,
    onOpenPlaylist: ((String) -> Unit)? = null,
    onOpenFavorites: (() -> Unit)? = null,
    onPlayTrack: ((Track, List<Track>) -> Unit)? = null,
    userPreferences: UserPreferencesStore? = null,
    onClearAudioCache: (() -> Unit)? = null,
    onCheckForUpdate: (suspend () -> Boolean)? = null,
    onOpenParty: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var displayName by remember(user.displayName) { mutableStateOf(user.displayName) }
    var bio by remember(user.bio) { mutableStateOf(user.bio) }
    var selectedAvatar by remember(user.avatarUrl) { mutableStateOf(user.avatarUrl) }
    var saving by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var selectedTab by remember { mutableIntStateOf(0) }

    var followersCount by remember(user.id) { mutableIntStateOf(user.followersCount) }
    var followingCount by remember(user.id) { mutableIntStateOf(user.followingCount) }
    var myPlaylists by remember(user.id) { mutableStateOf<List<Playlist>>(emptyList()) }
    var likedTracks by remember(user.id) { mutableStateOf<List<Track>>(emptyList()) }
    var recentTracks by remember(user.id) { mutableStateOf<List<Track>>(emptyList()) }
    var listeningNowTrack by remember(user.id) { mutableStateOf<Track?>(null) }

    // Resilient profile hydration: each sub-request runs independently inside supervisorScope
    // so a single failing endpoint never cancels or blanks the entire Profile screen.
    LaunchedEffect(user.id, musicRepository) {
        supervisorScope {
            launch { runCatching { authRepository.refreshMe() } }
            if (musicRepository != null) {
                launch {
                    runCatching { musicRepository.getFollowersCount(user.id) }
                        .onSuccess { res -> res.onSuccess { followersCount = it } }
                }
                launch {
                    runCatching { musicRepository.getFollowingCount(user.id) }
                        .onSuccess { res -> res.onSuccess { followingCount = it } }
                }
                launch {
                    runCatching { musicRepository.getMyPlaylists() }
                        .onSuccess { res -> res.onSuccess { myPlaylists = it } }
                }
                launch {
                    runCatching { musicRepository.getLikedTracks() }
                        .onSuccess { res -> res.onSuccess { likedTracks = it } }
                }
                launch {
                    runCatching { musicRepository.getRecentlyPlayed(limit = 5) }
                        .onSuccess { res -> res.onSuccess { recentTracks = it } }
                }
                launch {
                    runCatching { musicRepository.getUserMusicStatus(user.id) }
                        .onSuccess { res -> res.onSuccess { listeningNowTrack = it } }
                }
            }
        }
    }

    val isRtl = userPreferences?.isRtl?.collectAsState(initial = true)?.value ?: true
    val audioQuality = userPreferences?.audioQuality?.collectAsState(initial = "auto")?.value ?: "auto"
    val accentName = userPreferences?.accentColor?.collectAsState(initial = "turquoise")?.value ?: "turquoise"
    val offlineCacheLimitMb = userPreferences?.offlineCacheLimitMb?.collectAsState(
        initial = UserPreferencesStore.DEFAULT_OFFLINE_CACHE_LIMIT_MB,
    )?.value ?: UserPreferencesStore.DEFAULT_OFFLINE_CACHE_LIMIT_MB
    var overlayEnabled by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var updateCheckMessage by remember { mutableStateOf<String?>(null) }
    var audioCacheMb by remember {
        mutableStateOf(dirSizeMb(File(context.filesDir, "muse_audio_cache")))
    }
    var httpCacheMb by remember {
        mutableStateOf(
            dirSizeMb(File(context.cacheDir, "muse_http_cache")) +
                dirSizeMb(File(context.cacheDir, "muse_image_cache")),
        )
    }

    val colorScheme = MaterialTheme.colorScheme
    val previewAvatarUrl = remember(selectedAvatar) {
        resolveAssetUrl(selectedAvatar, ir.muse.app.BuildConfig.API_BASE_URL)
    }
    val likedIds = musicRepository?.likedTrackIds?.collectAsState()?.value.orEmpty()
    val effectiveLikedCount = if (likedTracks.isNotEmpty()) likedTracks.size else maxOf(likedIds.size, user.likedTracksCount)
    val effectivePlaylistsCount = if (myPlaylists.isNotEmpty()) myPlaylists.size else user.playlistsCount

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colorScheme.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "بازگشت", tint = colorScheme.onBackground)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            MuseAvatarImage(
                url = previewAvatarUrl,
                displayName = displayName.ifBlank { user.displayName },
                username = user.username,
                contentDescription = user.displayName.ifBlank { user.username },
                modifier = Modifier
                    .size(64.dp)
                    .border(1.5.dp, colorScheme.primary.copy(alpha = 0.55f), CircleShape),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    user.displayName.ifBlank { user.username },
                    style = MaterialTheme.typography.headlineSmall,
                    color = colorScheme.onBackground,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "@${user.username}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val contact = user.email?.takeIf { it.isNotBlank() } ?: user.phone?.takeIf { it.isNotBlank() }
                if (!contact.isNullOrBlank()) {
                    Text(
                        contact,
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            ProfileStatItem(count = followersCount, label = "دنبال‌کننده")
            ProfileStatItem(count = followingCount, label = "دنبال‌شده")
            ProfileStatItem(count = effectivePlaylistsCount, label = "پلی‌لیست")
            ProfileStatItem(
                count = effectiveLikedCount,
                label = "پسندیده",
                onClick = onOpenFavorites,
            )
        }

        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = colorScheme.surfaceVariant.copy(alpha = 0.45f),
            contentColor = colorScheme.primary,
            modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large),
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("پروفایل", fontWeight = FontWeight.Bold) },
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("تنظیمات", fontWeight = FontWeight.Bold) },
            )
        }

        if (selectedTab == 0) {
            val activeTrack = listeningNowTrack ?: recentTracks.firstOrNull()
            if (activeTrack != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (listeningNowTrack != null) "در حال گوش دادن" else "آخرین آهنگ شنیده‌شده",
                        style = MaterialTheme.typography.titleSmall,
                        color = colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                    MuseTrackRow(
                        track = activeTrack,
                        onClick = {
                            onPlayTrack?.invoke(activeTrack, recentTracks.ifEmpty { listOf(activeTrack) })
                        },
                    )
                }
                HorizontalDivider(color = colorScheme.outlineVariant)
            }

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = { Text("نام نمایشی") },
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = bio,
                onValueChange = { bio = it.take(160) },
                label = { Text("بیوگرافی کوتاه") },
                maxLines = 3,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth(),
            )

            NamedAvatarPicker(
                selectedUrl = selectedAvatar,
                onSelect = { selectedAvatar = it },
            )

            Button(
                onClick = {
                    saving = true
                    statusMessage = null
                    scope.launch {
                        authRepository.updateProfile(
                            displayName = displayName.trim().takeIf { it.isNotEmpty() },
                            bio = bio.trim(),
                            avatarUrl = selectedAvatar,
                        )
                            .onSuccess { statusMessage = "تغییرات ذخیره شد" }
                            .onFailure { statusMessage = it.message ?: "خطا در ذخیره تغییرات" }
                        saving = false
                    }
                },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colorScheme.primary,
                    contentColor = colorScheme.onPrimary,
                ),
            ) {
                Text(if (saving) "در حال ذخیره..." else "ذخیره تغییرات")
            }

            statusMessage?.takeIf { it.isNotBlank() }?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.primary,
                )
            }

            if (myPlaylists.isNotEmpty()) {
                HorizontalDivider(color = colorScheme.outlineVariant)
                Text(
                    text = "پلی‌لیست‌های من",
                    style = MaterialTheme.typography.titleMedium,
                    color = colorScheme.onBackground,
                    fontWeight = FontWeight.Bold,
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    myPlaylists.take(6).forEach { pl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.large)
                                .clickable(enabled = onOpenPlaylist != null) {
                                    onOpenPlaylist?.invoke(pl.id)
                                }
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            MusePlaylistCover(
                                coverUrl = pl.coverUrl,
                                tracks = pl.tracks,
                                contentDescription = pl.name,
                                modifier = Modifier.size(48.dp),
                                shape = MaterialTheme.shapes.medium,
                                iconSize = 20.dp,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pl.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${pl.trackCount} آهنگ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(
                                imageVector = if (pl.isPublic) Icons.Rounded.Public else Icons.Rounded.Lock,
                                contentDescription = if (pl.isPublic) "عمومی" else "خصوصی",
                                tint = if (pl.isPublic) colorScheme.primary else colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            if (likedTracks.isNotEmpty()) {
                HorizontalDivider(color = colorScheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "آهنگ‌های پسندیده",
                        style = MaterialTheme.typography.titleMedium,
                        color = colorScheme.onBackground,
                        fontWeight = FontWeight.Bold,
                    )
                    if (onOpenFavorites != null) {
                        androidx.compose.material3.TextButton(onClick = onOpenFavorites) {
                            Text("مشاهده همه", color = colorScheme.primary)
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    likedTracks.take(4).forEach { track ->
                        MuseTrackRow(
                            track = track,
                            onClick = { onPlayTrack?.invoke(track, likedTracks) },
                        )
                    }
                }
            }
        } else {

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("چیدمان راست‌به‌چپ (فارسی)", style = MaterialTheme.typography.bodyLarge, color = colorScheme.onBackground)
                Text(
                    if (isRtl) "فعال (RTL)" else "غیرفعال (LTR)",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = isRtl,
                onCheckedChange = { checked -> scope.launch { userPreferences?.setRtl(checked) } },
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("رنگ اصلی برنامه", style = MaterialTheme.typography.bodyLarge, color = colorScheme.onBackground)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ir.muse.app.core.designsystem.MuseAccentOptions.forEach { option ->
                    val swatchColor = if (option.id == "auto") {
                        accentColorForName("auto")
                    } else {
                        option.previewColor
                    }
                    val isSelected = accentName == option.id
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(role = Role.RadioButton) {
                                scope.launch { userPreferences?.setAccentColor(option.id) }
                            }
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(swatchColor)
                                .then(
                                    if (isSelected) {
                                        Modifier.border(3.dp, colorScheme.onBackground, CircleShape)
                                    } else {
                                        Modifier.border(1.dp, colorScheme.outlineVariant, CircleShape)
                                    },
                                )
                                .semantics {
                                    contentDescription = option.labelFa
                                    selected = isSelected
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = colorScheme.onPrimary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        Text(
                            text = option.labelFa,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSelected) colorScheme.primary else colorScheme.onSurfaceVariant,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("کیفیت پخش صدا", style = MaterialTheme.typography.bodyLarge, color = colorScheme.onBackground)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("auto" to "خودکار", "high" to "عالی", "normal" to "معمولی").forEach { (key, label) ->
                    FilterChip(
                        selected = audioQuality == key,
                        onClick = { scope.launch { userPreferences?.setAudioQuality(key) } },
                        label = { Text(label) },
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("پخش‌کننده تمام‌صفحه قفل صفحه", style = MaterialTheme.typography.bodyLarge, color = colorScheme.onBackground)
                Text(
                    if (overlayEnabled) "فعال (نمایش روی صفحه قفل)" else "برای نمایش خودکار روی صفحه قفل مجوز لازم است",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(
                onClick = {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}"),
                    )
                    runCatching { context.startActivity(intent) }
                    overlayEnabled = Settings.canDrawOverlays(context)
                },
                shape = CircleShape,
            ) {
                Text(if (overlayEnabled) "تنظیمات" else "فعال‌سازی")
            }
        }

        if (onCheckForUpdate != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("اطلاعات و بروزرسانی برنامه", style = MaterialTheme.typography.bodyLarge, color = colorScheme.onBackground)
                    Text(
                        text = updateCheckMessage ?: "نسخه v${ir.muse.app.BuildConfig.VERSION_NAME} (بیلد ${ir.muse.app.BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(
                    enabled = !checkingUpdate,
                    onClick = {
                        checkingUpdate = true
                        updateCheckMessage = "در حال بررسی..."
                        scope.launch {
                            val hasUpdate = runCatching { onCheckForUpdate() }.getOrDefault(false)
                            updateCheckMessage = if (hasUpdate) {
                                "نسخه جدید پیدا شد!"
                            } else {
                                "آخرین نسخه (v${ir.muse.app.BuildConfig.VERSION_NAME}) نصب است."
                            }
                            checkingUpdate = false
                        }
                    },
                    shape = CircleShape,
                ) {
                    Text(if (checkingUpdate) "در حال بررسی" else "بررسی")
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("حافظه موقت صدا (آفلاین)", style = MaterialTheme.typography.bodyLarge, color = colorScheme.onBackground)
                val limitLabel = if (offlineCacheLimitMb <= 0) "نامحدود" else "$offlineCacheLimitMb مگابایت"
                Text(
                    String.format(java.util.Locale.US, "%.1f مگابایت از %s", audioCacheMb, limitLabel),
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                )
            }
            if (onClearAudioCache != null) {
                OutlinedButton(
                    onClick = {
                        onClearAudioCache()
                        audioCacheMb = dirSizeMb(File(context.filesDir, "muse_audio_cache"))
                    },
                    shape = CircleShape,
                ) {
                    Text("پاکسازی")
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("حافظه موقت شبکه و تصاویر", style = MaterialTheme.typography.bodyLarge, color = colorScheme.onBackground)
                Text(
                    String.format(java.util.Locale.US, "%.1f مگابایت", httpCacheMb),
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(
                onClick = {
                    runCatching {
                        File(context.cacheDir, "muse_http_cache").deleteRecursively()
                        File(context.cacheDir, "muse_image_cache").deleteRecursively()
                    }
                    httpCacheMb = dirSizeMb(File(context.cacheDir, "muse_http_cache")) +
                        dirSizeMb(File(context.cacheDir, "muse_image_cache"))
                },
                shape = CircleShape,
            ) {
                Text("پاکسازی")
            }
        }

        val isAdmin = user.role.equals("admin", ignoreCase = true) ||
            user.role.equals("superadmin", ignoreCase = true)
        if (isAdmin && onOpenParty != null) {
            HorizontalDivider(color = colorScheme.outlineVariant)
            OutlinedButton(
                onClick = onOpenParty,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = CircleShape,
            ) {
                Text("Listening Party", color = colorScheme.primary)
            }
        }

        }

        HorizontalDivider(color = colorScheme.outlineVariant)

        OutlinedButton(
            onClick = {
                scope.launch {
                    authRepository.logout()
                    onLoggedOut()
                }
            },
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = CircleShape,
        ) {
            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = colorScheme.error)
            Text(" خروج از حساب", color = colorScheme.error)
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun ProfileStatItem(
    count: Int,
    label: String,
    onClick: (() -> Unit)? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .widthIn(min = 48.dp)
            .heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.medium)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.titleMedium,
            color = colorScheme.onBackground,
            fontWeight = FontWeight.ExtraBold,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.onSurfaceVariant,
        )
    }
}
