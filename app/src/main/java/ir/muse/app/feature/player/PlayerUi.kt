package ir.muse.app.feature.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.muse.app.core.designsystem.DangerCoral
import ir.muse.app.core.designsystem.DangerSubtle
import ir.muse.app.core.designsystem.lyricsStyleFor
import ir.muse.app.core.designsystem.MuseArtworkImage
import ir.muse.app.core.designsystem.MusePlaylistCover
import ir.muse.app.core.designsystem.MuseTrackRow
import ir.muse.app.core.designsystem.SaffronAmber
import ir.muse.app.core.designsystem.Surface3
import ir.muse.app.core.designsystem.TextMuted
import ir.muse.app.core.designsystem.formatDuration
import ir.muse.app.data.music.LrcParser
import ir.muse.app.data.music.MusicRepository
import ir.muse.app.domain.model.Lyrics
import ir.muse.app.domain.model.PlaybackState
import ir.muse.app.domain.model.Playlist
import ir.muse.app.domain.model.RepeatMode
import ir.muse.app.domain.model.ShuffleMode
import ir.muse.app.playback.controller.PlaybackController
import ir.muse.app.playback.sync.DeviceSyncManager
import kotlinx.coroutines.launch

@Composable
fun MiniPlayerBar(
    state: PlaybackState,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
    onPrevious: () -> Unit = {},
    isLiked: Boolean? = null,
    onToggleLike: (() -> Unit)? = null,
) {
    val track = state.currentTrack ?: return
    val resolvedLiked = isLiked ?: track.isLiked
    val colorScheme = MaterialTheme.colorScheme
    val accent = rememberTrackAccentColor(track.coverUrl, MaterialTheme.colorScheme.primary)
    val onAccent = contrastOnColor(accent)
    val dragX = remember { Animatable(0f) }
    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .graphicsLayer {
                translationX = dragX.value * 0.35f
            }
            .shadow(8.dp, RoundedCornerShape(26.dp))
            .clip(RoundedCornerShape(26.dp))
            .background(colorScheme.surfaceContainerHigh)
            .pointerInput(Unit) {
                var totalDragY = 0f
                detectVerticalDragGestures(
                    onDragStart = { totalDragY = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        totalDragY += dragAmount
                    },
                    onDragEnd = {
                        if (totalDragY < -55f) onExpand()
                    },
                )
            }
            .pointerInput(track.id) {
                detectHorizontalDragGestures(
                    onHorizontalDrag = { _, dragAmount ->
                        coroutineScope.launch {
                            dragX.snapTo((dragX.value + dragAmount).coerceIn(-180f, 180f))
                        }
                    },
                    onDragEnd = {
                        val dx = dragX.value
                        coroutineScope.launch {
                            when {
                                dx < -85f -> onNext()
                                dx > 85f -> onPrevious()
                            }
                            dragX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                        }
                    },
                    onDragCancel = {
                        coroutineScope.launch {
                            dragX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                        }
                    },
                )
            }
            .clickable(onClick = onExpand),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val miniCoverScale by animateFloatAsState(
                targetValue = if (state.isPlaying) 1f else 0.91f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
                label = "miniCoverScale",
            )
            MuseArtworkImage(
                url = track.coverUrl,
                contentDescription = track.title,
                modifier = Modifier
                    .size(46.dp)
                    .graphicsLayer {
                        scaleX = miniCoverScale
                        scaleY = miniCoverScale
                    },
                shape = RoundedCornerShape(16.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(track.artistName, style = MaterialTheme.typography.bodySmall, color = colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onToggleLike != null) {
                        val likeScale by animateFloatAsState(
                            targetValue = if (resolvedLiked) 1.15f else 1f,
                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                            label = "miniLikeScale",
                        )
                        IconButton(onClick = onToggleLike, modifier = Modifier.size(44.dp)) {
                            Icon(
                                imageVector = if (resolvedLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = if (resolvedLiked) "حذف لایک" else "لایک",
                                tint = if (resolvedLiked) accent else colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(20.dp)
                                    .graphicsLayer {
                                        scaleX = likeScale
                                        scaleY = likeScale
                                    },
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(accent)
                            .clickable(onClick = onTogglePlay),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (state.isBuffering) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = onAccent, strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (state.isPlaying) "توقف" else "پخش",
                                tint = onAccent,
                            )
                        }
                    }
                    IconButton(onClick = onNext) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "بعدی", tint = colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            LinearProgressIndicator(
                progress = { state.progress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(3.5.dp),
                color = accent,
                trackColor = colorScheme.outlineVariant,
            )
        }
    }
}

private enum class PlayerTab { ARTWORK, LYRICS, QUEUE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullscreenPlayerScreen(
    state: PlaybackState,
    controller: PlaybackController,
    musicRepository: MusicRepository,
    onDismiss: () -> Unit,
    isGuest: Boolean = false,
    deviceSyncManager: DeviceSyncManager? = null,
    onOpenArtist: ((String) -> Unit)? = null,
    onOpenAlbum: ((String) -> Unit)? = null,
) {
    val track = state.currentTrack ?: return
    val colorScheme = MaterialTheme.colorScheme
    val accent = rememberTrackAccentColor(track.coverUrl, MaterialTheme.colorScheme.primary)
    val onAccent = contrastOnColor(accent)
    var activeTab by remember { mutableStateOf(PlayerTab.ARTWORK) }
    var lyrics by remember(track.id) { mutableStateOf<Lyrics?>(null) }
    var lyricsLoading by remember(track.id) { mutableStateOf(true) }
    var lyricsError by remember(track.id) { mutableStateOf<String?>(null) }
    var lyricsRetryKey by remember(track.id) { mutableStateOf(0) }

    // Smooth local slider drag state so positionTicker never fights the user's thumb
    var isDragging by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableFloatStateOf(0f) }

    val displayedProgress = if (isDragging) dragProgress else state.progress.coerceIn(0f, 1f)
    val displayedPositionMs = if (isDragging && state.durationMs > 0L) {
        (dragProgress * state.durationMs).toLong()
    } else {
        state.positionMs
    }

    val hasLyrics = remember(lyrics) { lyrics?.lines?.isNotEmpty() == true }

    LaunchedEffect(lyricsLoading, hasLyrics, activeTab) {
        if (!lyricsLoading && !hasLyrics && activeTab == PlayerTab.LYRICS) {
            activeTab = PlayerTab.ARTWORK
        }
    }

    LaunchedEffect(track.id, lyricsRetryKey) {
        lyrics = null
        lyricsError = null
        lyricsLoading = true
        musicRepository.getLyrics(track.id)
            .onSuccess { lyrics = it }
            .onFailure { lyricsError = it.message }
        lyricsLoading = false
    }

    val artworkScaleState = animateFloatAsState(
        targetValue = if (state.isPlaying) 1f else 0.93f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "artworkScale",
    )

    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
    val likedIds by musicRepository.likedTrackIds.collectAsState()
    val isLiked = likedIds.contains(track.id)
    var showHeartBurst by remember { mutableStateOf(false) }
    var sleepTimerMinutes by remember { mutableStateOf<Int?>(null) }
    var showSleepDialog by remember { mutableStateOf(false) }
    var showDevicesDialog by remember { mutableStateOf(false) }
    var showShuffleDialog by remember { mutableStateOf(false) }
    var showRepeatDialog by remember { mutableStateOf(false) }
    var showMoreSheet by remember { mutableStateOf(false) }
    var showShareSheet by remember { mutableStateOf(false) }

    if (showShuffleDialog) {
        val shuffleOptions = listOf(
            Triple(ShuffleMode.OFF, "خاموش", Icons.Rounded.Block),
            Triple(ShuffleMode.QUEUE, "تصادفی در صف", Icons.Rounded.Shuffle),
            Triple(ShuffleMode.CATALOG, "آهنگ‌های تصادفی", Icons.Rounded.Public),
            Triple(ShuffleMode.SIMILAR, "آهنگ‌های مشابه", Icons.Rounded.AutoAwesome),
        )
        AlertDialog(
            onDismissRequest = { showShuffleDialog = false },
            containerColor = colorScheme.surfaceContainerHigh,
            title = { Text("انتخاب حالت پخش تصادفی", color = colorScheme.onSurface) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    shuffleOptions.forEach { (mode, label, icon) ->
                        val selected = state.shuffleMode == mode
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .background(if (selected) accent.copy(alpha = 0.16f) else Color.Transparent)
                                .clickable {
                                    controller.setShuffleMode(mode)
                                    showShuffleDialog = false
                                }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (selected) accent else colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (selected) accent else colorScheme.onSurface,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "فعال",
                                    tint = accent,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showShuffleDialog = false }) {
                    Text("بستن", color = colorScheme.onSurfaceVariant)
                }
            },
        )
    }

    if (showRepeatDialog) {
        val repeatOptions = listOf(
            Triple(RepeatMode.OFF, "بدون تکرار", Icons.Rounded.Block),
            Triple(RepeatMode.ALL, "تکرار همه", Icons.Rounded.Repeat),
            Triple(RepeatMode.ONE, "تکرار یک آهنگ", Icons.Rounded.RepeatOne),
        )
        AlertDialog(
            onDismissRequest = { showRepeatDialog = false },
            containerColor = colorScheme.surfaceContainerHigh,
            title = { Text("انتخاب حالت تکرار", color = colorScheme.onSurface) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeatOptions.forEach { (mode, label, icon) ->
                        val selected = state.repeatMode == mode
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .background(if (selected) accent.copy(alpha = 0.16f) else Color.Transparent)
                                .clickable {
                                    controller.setRepeatMode(mode)
                                    showRepeatDialog = false
                                }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (selected) accent else colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (selected) accent else colorScheme.onSurface,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "فعال",
                                    tint = accent,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRepeatDialog = false }) {
                    Text("بستن", color = colorScheme.onSurfaceVariant)
                }
            },
        )
    }

    if (showDevicesDialog && deviceSyncManager != null) {
        val remoteDevices = deviceSyncManager.devices.collectAsState().value
        LaunchedEffect(Unit) { deviceSyncManager.refreshDevices() }
        AlertDialog(
            onDismissRequest = { showDevicesDialog = false },
            containerColor = colorScheme.surfaceContainerHigh,
            title = { Text("دستگاه‌های متصل", color = colorScheme.onSurface) },
            text = {
                if (remoteDevices.isEmpty()) {
                    Text(
                        text = "دستگاه آنلاین دیگری روی این حساب پیدا نشد. برنامه وب را باز کن.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        remoteDevices.forEach { dev ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.medium)
                                    .background(colorScheme.surfaceContainerHigh)
                                    .clickable {
                                        deviceSyncManager.sendRemoteCommandOrTransfer(dev.deviceId, "TRANSFER")
                                        showDevicesDialog = false
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = dev.deviceName?.takeIf { it.isNotBlank() } ?: dev.deviceType,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = if (dev.online) "آنلاین — لمس برای انتقال پخش" else "آفلاین",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (dev.online) accent else colorScheme.onSurfaceVariant,
                                    )
                                }
                                Icon(Icons.Rounded.Devices, contentDescription = null, tint = if (dev.online) accent else colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDevicesDialog = false }) {
                    Text("بستن", color = colorScheme.onSurfaceVariant)
                }
            },
        )
    }

    LaunchedEffect(sleepTimerMinutes != null) {
        while (true) {
            val mins = sleepTimerMinutes ?: break
            kotlinx.coroutines.delay(60_000L)
            if (mins <= 1) {
                if (controller.state.value.isPlaying) {
                    controller.togglePlayPause()
                }
                sleepTimerMinutes = null
                break
            } else {
                sleepTimerMinutes = mins - 1
            }
        }
    }

    if (showSleepDialog) {
        AlertDialog(
            onDismissRequest = { showSleepDialog = false },
            containerColor = colorScheme.surfaceContainerHigh,
            title = { Text("تایمر خواب", color = colorScheme.onSurface) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(null to "خاموش", 15 to "۱۵ دقیقه", 30 to "۳۰ دقیقه", 60 to "۶۰ دقیقه").forEach { (mins, label) ->
                        val selected = sleepTimerMinutes == mins
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .background(if (selected) accent.copy(alpha = 0.16f) else Color.Transparent)
                                .clickable {
                                    sleepTimerMinutes = mins
                                    showSleepDialog = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(label, style = MaterialTheme.typography.bodyMedium, color = if (selected) accent else colorScheme.onSurface)
                            if (selected) {
                                Text("فعال", style = MaterialTheme.typography.labelSmall, color = accent)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSleepDialog = false }) {
                    Text("بستن", color = colorScheme.onSurfaceVariant)
                }
            },
        )
    }

    // Pull-down to dismiss offset: synchronous float state read only in graphicsLayer
    // (zero coroutine spawns per touch event, no flash-back during exit animation)
    var isDismissDragging by remember { mutableStateOf(false) }
    var dismissDragY by remember { mutableFloatStateOf(0f) }
    val animatedDismissYState = animateFloatAsState(
        targetValue = if (isDismissDragging) dismissDragY else dismissDragY,
        animationSpec = if (isDismissDragging) {
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 10000f)
        } else {
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)
        },
        label = "dismissY",
    )

    // Swipe cover left/right carousel offset using a single persistent Animatable
    // so track switches glide off-screen seamlessly before swapping (zero jump/snap).
    val coverDragX = remember { Animatable(0f) }
    var isCoverSettling by remember { mutableStateOf(false) }
    val prevTrack = remember(state.queue, state.currentIndex) {
        state.queue.getOrNull(state.currentIndex - 1)
    }
    val nextTrack = remember(state.queue, state.currentIndex) {
        state.queue.getOrNull(state.currentIndex + 1)
    }

    LaunchedEffect(showHeartBurst) {
        if (showHeartBurst) {
            kotlinx.coroutines.delay(520L)
            showHeartBurst = false
        }
    }

    val headerDragModifier = Modifier.pointerInput(Unit) {
        detectVerticalDragGestures(
            onDragStart = { isDismissDragging = true },
            onVerticalDrag = { _, dragAmount ->
                dismissDragY = (dismissDragY + dragAmount).coerceAtLeast(0f)
            },
            onDragEnd = {
                isDismissDragging = false
                if (dismissDragY > 180f) {
                    onDismiss()
                } else {
                    dismissDragY = 0f
                }
            },
            onDragCancel = {
                isDismissDragging = false
                dismissDragY = 0f
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val dy = if (isDismissDragging) dismissDragY else animatedDismissYState.value
                translationY = dy
                alpha = (1f - dy / 1400f).coerceIn(0.65f, 1f)
            }
            .drawBehind {
                drawRect(colorScheme.background)
                // Soft cover-derived radial aura centered behind artwork
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.40f),
                            accent.copy(alpha = 0.14f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.30f),
                        radius = size.width * 0.95f,
                    ),
                )
                // Smooth vertical vignette for crisp text & control contrast
                drawRect(
                    Brush.verticalGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.22f),
                            Color.Transparent,
                            colorScheme.background.copy(alpha = 0.88f),
                            colorScheme.background,
                        ),
                    ),
                )
            }
            .then(if (activeTab == PlayerTab.ARTWORK) headerDragModifier else Modifier)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        // Subtle mobile drag handle pill (push down to close)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (activeTab != PlayerTab.ARTWORK) headerDragModifier else Modifier)
                .padding(bottom = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.26f)),
            )
        }
        // Minimal top header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (activeTab != PlayerTab.ARTWORK) headerDragModifier else Modifier),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(colorScheme.surfaceContainerHigh.copy(alpha = 0.65f)),
            ) {
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "بستن", tint = colorScheme.onSurface, modifier = Modifier.size(26.dp))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("در حال پخش", style = MaterialTheme.typography.labelLarge, color = colorScheme.onSurface, fontWeight = FontWeight.Bold)
                    if (sleepTimerMinutes != null) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.18f))
                                .clickable { showSleepDialog = true }
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = "خواب: ${sleepTimerMinutes}د",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
                if (!track.albumTitle.isNullOrBlank()) {
                    Text(
                        text = track.albumTitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (track.albumId.isNotBlank() && onOpenAlbum != null) accent else colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = if (track.albumId.isNotBlank() && onOpenAlbum != null) {
                            Modifier.clickable {
                                onDismiss()
                                onOpenAlbum(track.albumId)
                            }
                        } else Modifier,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(
                    onClick = { activeTab = if (activeTab == PlayerTab.LYRICS) PlayerTab.ARTWORK else PlayerTab.LYRICS },
                    enabled = !lyricsLoading && hasLyrics,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (activeTab == PlayerTab.LYRICS && hasLyrics) accent.copy(alpha = 0.18f) else Color.Transparent),
                ) {
                    Icon(
                        Icons.Rounded.Lyrics,
                        contentDescription = if (hasLyrics) "متن آهنگ" else "متن این آهنگ در دسترس نیست",
                        tint = when {
                            !lyricsLoading && !hasLyrics -> colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                            activeTab == PlayerTab.LYRICS -> accent
                            else -> colorScheme.onSurfaceVariant
                        },
                    )
                }
                IconButton(
                    onClick = { activeTab = if (activeTab == PlayerTab.QUEUE) PlayerTab.ARTWORK else PlayerTab.QUEUE },
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (activeTab == PlayerTab.QUEUE) accent.copy(alpha = 0.18f) else Color.Transparent),
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = "صف پخش",
                        tint = if (activeTab == PlayerTab.QUEUE) accent else colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Inline playback error banner
        if (!state.error.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(DangerSubtle)
                    .border(1.dp, DangerCoral.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = DangerCoral, modifier = Modifier.size(18.dp))
                Text(state.error, style = MaterialTheme.typography.bodySmall, color = DangerCoral, maxLines = 2)
            }
        }

        // Center content area
        val currentLyrics = lyrics
        val liveIndex = remember(currentLyrics, state.positionMs) {
            val l = currentLyrics ?: return@remember -1
            if (l.lines.isEmpty()) return@remember -1
            if (l.isSynced) LrcParser.activeLineIndex(l.lines, state.positionMs) else -1
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            AnimatedContent(
                targetState = activeTab,
                transitionSpec = {
                    fadeIn(tween(180, easing = FastOutSlowInEasing)) togetherWith
                        fadeOut(tween(140, easing = FastOutSlowInEasing))
                },
                label = "playerTab",
            ) { tab ->
                when (tab) {
                    PlayerTab.ARTWORK -> {
                        // Artwork stays locked vertically; swipe left/right glides smoothly to next/prev track; double-tap likes
                        val dragPx = coverDragX.value
                        val peekTrack = if (dragPx < -8f) nextTrack else if (dragPx > 8f) prevTrack else null
                        val peekLabel = if (dragPx < -8f) "بعدی" else "قبلی"
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxSize()
                                .clipToBounds()
                                .pointerInput(track.id) {
                                    detectTapGestures(
                                        onDoubleTap = {
                                            if (!isGuest) {
                                                val prev = isLiked
                                                showHeartBurst = true
                                                coroutineScope.launch {
                                                    musicRepository.toggleLikeTrack(track.copy(isLiked = prev))
                                                }
                                            }
                                        },
                                    )
                                }
                                .pointerInput(track.id, nextTrack?.id, prevTrack?.id) {
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    val threshold = w * 0.22f
                                    detectHorizontalDragGestures(
                                        onHorizontalDrag = { _, dragAmount ->
                                            if (isCoverSettling) return@detectHorizontalDragGestures
                                            val maxLeft = if (nextTrack != null) -w else -w * 0.14f
                                            val maxRight = if (prevTrack != null) w else w * 0.14f
                                            val nextVal = (coverDragX.value + dragAmount).coerceIn(maxLeft, maxRight)
                                            coroutineScope.launch { coverDragX.snapTo(nextVal) }
                                        },
                                        onDragEnd = {
                                            if (isCoverSettling) return@detectHorizontalDragGestures
                                            val dx = coverDragX.value
                                            when {
                                                dx < -threshold && nextTrack != null -> {
                                                    isCoverSettling = true
                                                    coroutineScope.launch {
                                                        coverDragX.animateTo(
                                                            targetValue = -w,
                                                            animationSpec = tween(220, easing = FastOutSlowInEasing),
                                                        )
                                                        controller.skipNext()
                                                        coverDragX.snapTo(0f)
                                                        isCoverSettling = false
                                                    }
                                                }
                                                dx > threshold && prevTrack != null -> {
                                                    isCoverSettling = true
                                                    coroutineScope.launch {
                                                        coverDragX.animateTo(
                                                            targetValue = w,
                                                            animationSpec = tween(220, easing = FastOutSlowInEasing),
                                                        )
                                                        controller.skipPrevious()
                                                        coverDragX.snapTo(0f)
                                                        isCoverSettling = false
                                                    }
                                                }
                                                else -> {
                                                    coroutineScope.launch {
                                                        coverDragX.animateTo(
                                                            targetValue = 0f,
                                                            animationSpec = spring(
                                                                dampingRatio = 0.78f,
                                                                stiffness = Spring.StiffnessMediumLow,
                                                            ),
                                                        )
                                                    }
                                                }
                                            }
                                        },
                                        onDragCancel = {
                                            if (!isCoverSettling) {
                                                coroutineScope.launch {
                                                    coverDragX.animateTo(
                                                        targetValue = 0f,
                                                        animationSpec = spring(
                                                            dampingRatio = 0.78f,
                                                            stiffness = Spring.StiffnessMediumLow,
                                                        ),
                                                    )
                                                }
                                            }
                                        },
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            val containerWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                            val dragFraction = (kotlin.math.abs(dragPx) / containerWidthPx).coerceIn(0f, 1f)

                            // Adjacent track peek card — matches active cover size at progress=1 so handoff is seamless
                            if (peekTrack != null) {
                                Box(
                                    modifier = Modifier
                                        .graphicsLayer {
                                            val dir = if (dragPx < 0f) 1f else -1f
                                            translationX = dragPx + dir * containerWidthPx
                                            val s = 0.90f + dragFraction * 0.10f
                                            scaleX = s
                                            scaleY = s
                                            alpha = (0.45f + dragFraction * 0.55f).coerceIn(0f, 1f)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    MuseArtworkImage(
                                        url = peekTrack.coverUrl,
                                        contentDescription = peekTrack.title,
                                        modifier = Modifier
                                            .fillMaxWidth(0.98f)
                                            .aspectRatio(1f),
                                        shape = RoundedCornerShape(28.dp),
                                        iconSize = 64.dp,
                                    )
                                    Text(
                                        text = "$peekLabel: ${peekTrack.title}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White.copy(alpha = (1f - dragFraction).coerceIn(0f, 0.92f)),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .padding(bottom = 14.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.58f))
                                            .padding(horizontal = 12.dp, vertical = 4.dp),
                                    )
                                }
                            }

                            // Active track artwork — full-bleed square centered evenly between header & lyrics
                            Box(contentAlignment = Alignment.Center) {
                                MuseArtworkImage(
                                    url = track.coverUrl,
                                    contentDescription = track.title,
                                    modifier = Modifier
                                        .fillMaxWidth(0.98f)
                                        .aspectRatio(1f)
                                        .graphicsLayer {
                                            val s = artworkScaleState.value * (1f - dragFraction * 0.10f)
                                            translationX = dragPx
                                            scaleX = s
                                            scaleY = s
                                            alpha = (1f - dragFraction * 0.35f).coerceIn(0.6f, 1f)
                                        },
                                    shape = RoundedCornerShape(28.dp),
                                    iconSize = 64.dp,
                                )

                                // Brief heart feedback on double-tap
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = showHeartBurst,
                                    enter = fadeIn(tween(120)),
                                    exit = fadeOut(tween(260)),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(84.dp)
                                            .clip(CircleShape)
                                            .background(colorScheme.background.copy(alpha = 0.6f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                            contentDescription = null,
                                            tint = if (isLiked) accent else colorScheme.onSurface,
                                            modifier = Modifier.size(44.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    PlayerTab.LYRICS -> {
                        val l = lyrics
                        if (lyricsLoading) {
                            CircularProgressIndicator(color = colorScheme.primary, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
                        } else if (lyricsError != null) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text("خطا در دریافت متن آهنگ.", color = DangerCoral, style = MaterialTheme.typography.bodyMedium)
                                androidx.compose.material3.TextButton(onClick = { lyricsRetryKey++ }) {
                                    Text("تلاش مجدد", color = accent, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        } else if (l == null || l.lines.isEmpty()) {
                            Text("متنی برای این آهنگ ثبت نشده است.", color = colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        } else {
                            val activeIndex = remember(l.lines, l.isSynced, state.positionMs) {
                                if (l.isSynced) LrcParser.activeLineIndex(l.lines, state.positionMs) else -1
                            }
                            val listState = rememberLazyListState()
                            LaunchedEffect(activeIndex) {
                                if (activeIndex >= 0) listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
                            }
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(vertical = 28.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                itemsIndexed(l.lines, key = { idx, line -> "${idx}_${line.timeMs}" }) { idx, line ->
                                    val isActive = idx == activeIndex
                                    Text(
                                        text = line.text,
                                        style = lyricsStyleFor(line.text).copy(
                                            textDirection = TextDirection.Content,
                                            textAlign = TextAlign.Center,
                                        ),
                                        color = when {
                                            !l.isSynced -> colorScheme.onSurface
                                            isActive -> accent
                                            else -> TextMuted
                                        },
                                        fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(enabled = l.isSynced) { controller.seekTo(line.timeMs) }
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }

                    PlayerTab.QUEUE -> {
                        val haptics = LocalHapticFeedback.current
                        val density = LocalDensity.current
                        val queueListState = rememberLazyListState()
                        val itemStepPx = remember(density) { with(density) { 74.dp.toPx() } }

                        // Build stable unique keys per queue entry so reordering preserves identity
                        // even when the same track ID appears more than once in the queue.
                        val queueKeys = remember(state.queue) {
                            val counts = mutableMapOf<String, Int>()
                            state.queue.map { track ->
                                val seen = (counts[track.id] ?: 0) + 1
                                counts[track.id] = seen
                                "${track.id}#$seen"
                            }
                        }

                        var draggingKey by remember { mutableStateOf<String?>(null) }
                        var dragOffsetY by remember { mutableFloatStateOf(0f) }
                        val latestKeys by rememberUpdatedState(queueKeys)
                        val latestCurrentIndex by rememberUpdatedState(state.currentIndex)

                        val upcomingCount = (state.queue.size - state.currentIndex - 1).coerceAtLeast(0)

                        fun handleDragDelta(key: String, deltaY: Float) {
                            dragOffsetY += deltaY
                            val keys = latestKeys
                            val fromIdx = keys.indexOf(key)
                            if (fromIdx < 0) return

                            val currentIdx = latestCurrentIndex
                            if (dragOffsetY > itemStepPx * 0.55f && fromIdx < keys.lastIndex) {
                                val targetIdx = fromIdx + 1
                                if (targetIdx != currentIdx && fromIdx != currentIdx) {
                                    controller.moveQueueItem(fromIdx, targetIdx)
                                    dragOffsetY -= itemStepPx
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            } else if (dragOffsetY < -itemStepPx * 0.55f && fromIdx > 0) {
                                val targetIdx = fromIdx - 1
                                if (targetIdx != currentIdx && fromIdx != currentIdx) {
                                    controller.moveQueueItem(fromIdx, targetIdx)
                                    dragOffsetY += itemStepPx
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                        }

                        Column(modifier = Modifier.fillMaxSize()) {
                            // Header bar with count pill and clear action
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp, bottom = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = "صف پخش",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colorScheme.onSurface,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(accent.copy(alpha = 0.14f))
                                            .padding(horizontal = 8.dp, vertical = 2.dp),
                                    ) {
                                        Text(
                                            text = "${state.queue.size} آهنگ",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = accent,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                                if (state.queue.size > 1) {
                                    TextButton(
                                        onClick = { controller.clearQueue() },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    ) {
                                        Text(
                                            "پاکسازی",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = accent,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }

                            // Compact autoplay toggle card
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(colorScheme.surfaceContainerHigh.copy(alpha = 0.65f))
                                    .border(1.dp, colorScheme.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "پخش خودکار مشابه",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colorScheme.onSurface,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        text = if (upcomingCount > 0) "برای جابه‌جایی، دستگیره یا ردیف را بکشید" else "پس از پایان، آهنگ مشابه اضافه می‌شود",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = state.autoplayEnabled,
                                    onCheckedChange = { controller.setAutoplayEnabled(it) },
                                )
                            }

                            Spacer(Modifier.height(10.dp))

                            if (state.queue.isEmpty()) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.QueueMusic,
                                            contentDescription = null,
                                            tint = colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                            modifier = Modifier.size(36.dp),
                                        )
                                        Text(
                                            "صف پخش خالی است.",
                                            color = colorScheme.onSurfaceVariant,
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                    }
                                }
                            } else {
                                LazyColumn(
                                    state = queueListState,
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(bottom = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    itemsIndexed(
                                        items = state.queue,
                                        key = { idx, _ -> queueKeys.getOrElse(idx) { "q_$idx" } },
                                    ) { idx, item ->
                                        val itemKey = queueKeys.getOrElse(idx) { "q_$idx" }
                                        val isCurrent = idx == state.currentIndex
                                        val isDragging = draggingKey == itemKey
                                        val rowScale by animateFloatAsState(
                                            targetValue = if (isDragging) 1.03f else 1f,
                                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                            label = "queueRowScale",
                                        )

                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .zIndex(if (isDragging) 10f else 0f)
                                                .animateItem()
                                                .graphicsLayer {
                                                    translationY = if (isDragging) dragOffsetY else 0f
                                                    scaleX = rowScale
                                                    scaleY = rowScale
                                                    shadowElevation = if (isDragging) 18f else 0f
                                                }
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(
                                                    when {
                                                        isDragging -> colorScheme.surfaceContainerHighest
                                                        isCurrent -> accent.copy(alpha = 0.14f)
                                                        else -> colorScheme.surfaceContainer.copy(alpha = 0.45f)
                                                    },
                                                )
                                                .border(
                                                    width = if (isDragging || isCurrent) 1.dp else 0.dp,
                                                    color = when {
                                                        isDragging -> accent.copy(alpha = 0.85f)
                                                        isCurrent -> accent.copy(alpha = 0.4f)
                                                        else -> Color.Transparent
                                                    },
                                                    shape = RoundedCornerShape(16.dp),
                                                )
                                                .then(
                                                    if (!isCurrent) {
                                                        Modifier.pointerInput(itemKey) {
                                                            detectDragGesturesAfterLongPress(
                                                                onDragStart = {
                                                                    draggingKey = itemKey
                                                                    dragOffsetY = 0f
                                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                },
                                                                onDragEnd = {
                                                                    draggingKey = null
                                                                    dragOffsetY = 0f
                                                                },
                                                                onDragCancel = {
                                                                    draggingKey = null
                                                                    dragOffsetY = 0f
                                                                },
                                                                onDrag = { change, dragAmount ->
                                                                    change.consume()
                                                                    handleDragDelta(itemKey, dragAmount.y)
                                                                },
                                                            )
                                                        }
                                                    } else {
                                                        Modifier
                                                    },
                                                ),
                                        ) {
                                            MuseTrackRow(
                                                track = item,
                                                isActive = isCurrent,
                                                subtitleBadge = when {
                                                    isCurrent -> "در حال پخش"
                                                    item.id in state.autoQueuedIds -> "پیشنهاد خودکار"
                                                    else -> null
                                                },
                                                onClick = {
                                                    if (isCurrent) activeTab = PlayerTab.ARTWORK
                                                    else controller.playFromQueueIndex(idx)
                                                },
                                                trailing = if (!isCurrent) {
                                                    {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                        ) {
                                                            IconButton(
                                                                onClick = { controller.removeFromQueue(idx) },
                                                                modifier = Modifier.size(34.dp),
                                                            ) {
                                                                Icon(
                                                                    Icons.Rounded.Close,
                                                                    contentDescription = "حذف از صف",
                                                                    tint = colorScheme.onSurfaceVariant,
                                                                    modifier = Modifier.size(18.dp),
                                                                )
                                                            }
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(36.dp)
                                                                    .clip(RoundedCornerShape(10.dp))
                                                                    .pointerInput(itemKey) {
                                                                        detectDragGestures(
                                                                            onDragStart = {
                                                                                draggingKey = itemKey
                                                                                dragOffsetY = 0f
                                                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                            },
                                                                            onDragEnd = {
                                                                                draggingKey = null
                                                                                dragOffsetY = 0f
                                                                            },
                                                                            onDragCancel = {
                                                                                draggingKey = null
                                                                                dragOffsetY = 0f
                                                                            },
                                                                            onDrag = { change, dragAmount ->
                                                                                change.consume()
                                                                                handleDragDelta(itemKey, dragAmount.y)
                                                                            },
                                                                        )
                                                                    },
                                                                contentAlignment = Alignment.Center,
                                                            ) {
                                                                Icon(
                                                                    Icons.Rounded.DragHandle,
                                                                    contentDescription = "کشیدن برای تغییر ترتیب",
                                                                    tint = if (isDragging) accent else colorScheme.onSurfaceVariant,
                                                                    modifier = Modifier.size(22.dp),
                                                                )
                                                            }
                                                        }
                                                    }
                                                } else {
                                                    null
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

        // Fixed-height live line-by-line lyric strip strictly between cover and controls
        if (activeTab == PlayerTab.ARTWORK) {
            val hasLine = currentLyrics != null &&
                currentLyrics.isSynced &&
                currentLyrics.lines.isNotEmpty() &&
                liveIndex in currentLyrics.lines.indices
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clipToBounds()
                    .clickable(enabled = hasLine) { activeTab = PlayerTab.LYRICS }
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (hasLine) {
                    val lines = currentLyrics!!.lines
                    val safeIndex = liveIndex.coerceIn(0, lines.lastIndex)
                    // Pure vertical line move — no fade/rewrite effect, zero cover shift
                    AnimatedContent(
                        targetState = safeIndex,
                        transitionSpec = {
                            slideInVertically(tween(220, easing = FastOutSlowInEasing)) { it } togetherWith
                                slideOutVertically(tween(220, easing = FastOutSlowInEasing)) { -it }
                        },
                        label = "liveLyricMove",
                    ) { idx ->
                        val lineText = lines.getOrNull(idx)?.text.orEmpty()
                        Text(
                            text = lineText,
                            style = MaterialTheme.typography.titleMedium.copy(
                                lineHeight = 22.sp,
                                textDirection = TextDirection.Content,
                                textAlign = TextAlign.Center,
                            ),
                            color = accent,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Track title, artist, Add-to-Playlist & Like toggle
        var showAddToPlaylist by remember { mutableStateOf(false) }
        var playlists by remember { mutableStateOf<List<Playlist>>(emptyList()) }
        var playlistsLoading by remember { mutableStateOf(false) }
        var playlistMessage by remember { mutableStateOf<String?>(null) }

        LaunchedEffect(showAddToPlaylist) {
            if (!showAddToPlaylist) return@LaunchedEffect
            playlistsLoading = true
            playlistMessage = null
            musicRepository.getMyPlaylists()
                .onSuccess { playlists = it }
                .onFailure { playlistMessage = it.message ?: "خطا در دریافت پلی‌لیست‌ها" }
            playlistsLoading = false
        }

        if (showAddToPlaylist) {
            AlertDialog(
                onDismissRequest = { showAddToPlaylist = false },
                containerColor = colorScheme.surfaceContainerHigh,
                title = { Text("افزودن به پلی‌لیست", color = colorScheme.onSurface) },
                text = {
                    when {
                        playlistsLoading -> {
                            Box(modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = accent, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
                            }
                        }
                        playlists.isEmpty() -> {
                            Text(
                                text = playlistMessage ?: "هنوز پلی‌لیستی نداری. از کتابخانه یک پلی‌لیست بساز.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                            )
                        }
                        else -> {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (!playlistMessage.isNullOrBlank()) {
                                    Text(playlistMessage!!, style = MaterialTheme.typography.labelSmall, color = accent)
                                }
                                playlists.forEach { pl ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(MaterialTheme.shapes.medium)
                                            .clickable {
                                                if (track.id.isBlank()) {
                                                    playlistMessage = "شناسه آهنگ نامعتبر است."
                                                    return@clickable
                                                }
                                                coroutineScope.launch {
                                                    musicRepository.addTrackToPlaylist(pl.id, track.id)
                                                        .onSuccess { showAddToPlaylist = false }
                                                        .onFailure { playlistMessage = it.message ?: "خطا در افزودن به پلی‌لیست" }
                                                }
                                            }
                                            .padding(horizontal = 8.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        MusePlaylistCover(
                                            coverUrl = pl.coverUrl,
                                            tracks = pl.tracks,
                                            contentDescription = pl.name,
                                            modifier = Modifier.size(40.dp),
                                            shape = MaterialTheme.shapes.small,
                                            iconSize = 18.dp,
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(pl.name, style = MaterialTheme.typography.titleSmall, color = colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${pl.trackCount} آهنگ", style = MaterialTheme.typography.labelSmall, color = colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showAddToPlaylist = false }) {
                        Text("بستن", color = colorScheme.onSurfaceVariant)
                    }
                },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                val titleFontSize = when {
                    track.title.length > 36 -> 15.sp
                    track.title.length > 22 -> 18.sp
                    else -> 22.sp
                }
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = titleFontSize,
                        lineHeight = titleFontSize * 1.25f,
                        textDirection = TextDirection.Content,
                    ),
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = track.artistName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (track.artistId.isNotBlank() && onOpenArtist != null) accent else colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (track.artistId.isNotBlank() && onOpenArtist != null) {
                        Modifier.clickable {
                            onDismiss()
                            onOpenArtist(track.artistId)
                        }
                    } else Modifier,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!isGuest) {
                    IconButton(
                        onClick = {
                            coroutineScope.launch {
                                musicRepository.toggleLikeTrack(track)
                            }
                        },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = if (isLiked) "حذف از علاقه‌مندی‌ها" else "افزودن به علاقه‌مندی‌ها",
                            tint = if (isLiked) accent else colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(
                    onClick = { showMoreSheet = true },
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

        if (showMoreSheet) {
            val moreContext = LocalContext.current
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { showMoreSheet = false },
                sheetState = sheetState,
                containerColor = colorScheme.surfaceContainerHigh,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                showMoreSheet = false
                                controller.startTrackRadio(track)
                            }
                            .padding(horizontal = 12.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = colorScheme.onSurfaceVariant)
                        Text("رادیو این آهنگ", style = MaterialTheme.typography.bodyLarge, color = colorScheme.onSurface)
                    }
                    if (!isGuest) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    showMoreSheet = false
                                    showAddToPlaylist = true
                                }
                                .padding(horizontal = 12.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null, tint = colorScheme.onSurfaceVariant)
                            Text("افزودن به پلی‌لیست", style = MaterialTheme.typography.bodyLarge, color = colorScheme.onSurface)
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                showMoreSheet = false
                                showSleepDialog = true
                            }
                            .padding(horizontal = 12.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Icon(Icons.Rounded.Timer, contentDescription = null, tint = if (sleepTimerMinutes != null) accent else colorScheme.onSurfaceVariant)
                            Text("تایمر خواب", style = MaterialTheme.typography.bodyLarge, color = colorScheme.onSurface)
                        }
                        if (sleepTimerMinutes != null) {
                            Text("${sleepTimerMinutes} دقیقه", style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (!isGuest && deviceSyncManager != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    showMoreSheet = false
                                    showDevicesDialog = true
                                }
                                .padding(horizontal = 12.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Icon(Icons.Rounded.Devices, contentDescription = null, tint = colorScheme.onSurfaceVariant)
                            Text("دستگاه‌های متصل", style = MaterialTheme.typography.bodyLarge, color = colorScheme.onSurface)
                        }
                    }
                    if (track.artistId.isNotBlank() && onOpenArtist != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    showMoreSheet = false
                                    onDismiss()
                                    onOpenArtist(track.artistId)
                                }
                                .padding(horizontal = 12.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Icon(Icons.Rounded.Person, contentDescription = null, tint = colorScheme.onSurfaceVariant)
                            Text("مشاهده هنرمند", style = MaterialTheme.typography.bodyLarge, color = colorScheme.onSurface)
                        }
                    }
                    if (track.albumId.isNotBlank() && onOpenAlbum != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    showMoreSheet = false
                                    onDismiss()
                                    onOpenAlbum(track.albumId)
                                }
                                .padding(horizontal = 12.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Icon(Icons.Rounded.Album, contentDescription = null, tint = colorScheme.onSurfaceVariant)
                            Text("مشاهده آلبوم", style = MaterialTheme.typography.bodyLarge, color = colorScheme.onSurface)
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                showMoreSheet = false
                                showShareSheet = true
                            }
                            .padding(horizontal = 12.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, tint = colorScheme.onSurfaceVariant)
                        Text("اشتراک‌گذاری", style = MaterialTheme.typography.bodyLarge, color = colorScheme.onSurface)
                    }
                }
            }
        }

        if (showShareSheet) {
            val loadedLines = lyrics?.lines?.map { it.text }.orEmpty()
                .ifEmpty { lyrics?.plainText?.lines()?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty() }
            ir.muse.app.feature.share.MuseShareSheet(
                track = track,
                lyricLines = loadedLines,
                initialLyricLine = loadedLines.firstOrNull(),
                onDismiss = { showShareSheet = false },
            )
        }

        Spacer(Modifier.height(12.dp))

        // SoundCloud-style waveform scrubber + transport controls kept strictly LTR
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Column(modifier = Modifier.fillMaxWidth()) {
                val waveformBars = remember(track.id) {
                    val rng = java.util.Random(track.id.hashCode().toLong())
                    FloatArray(44) { 0.24f + rng.nextFloat() * 0.76f }
                }
                // Overlay seek-time bubble floats ABOVE the scrubber without shifting layout.
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .pointerInput(state.durationMs) {
                            detectTapGestures { offset ->
                                val frac = (offset.x / size.width).coerceIn(0f, 1f)
                                dragProgress = frac
                                if (state.durationMs > 0L) {
                                    controller.seekTo((frac * state.durationMs).toLong())
                                }
                            }
                        }
                        .pointerInput(state.durationMs) {
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    isDragging = true
                                    dragProgress = (offset.x / size.width).coerceIn(0f, 1f)
                                },
                                onDragEnd = {
                                    if (state.durationMs > 0L) {
                                        controller.seekTo((dragProgress * state.durationMs).toLong())
                                    }
                                    isDragging = false
                                },
                                onDragCancel = { isDragging = false },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    dragProgress = (change.position.x / size.width).coerceIn(0f, 1f)
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    val inactiveBarColor = Color.White.copy(alpha = 0.20f)
                    val totalWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(36.dp),
                    ) {
                        val count = waveformBars.size
                        val slotWidth = size.width / count
                        val barWidth = (slotWidth * 0.62f).coerceAtLeast(2f)
                        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)
                        for (i in 0 until count) {
                            val barProgress = (i + 0.5f) / count
                            val barHeight = (size.height * waveformBars[i]).coerceAtLeast(4f)
                            val x = i * slotWidth + (slotWidth - barWidth) / 2f
                            val y = (size.height - barHeight) / 2f
                            drawRoundRect(
                                color = if (barProgress <= displayedProgress) accent else inactiveBarColor,
                                topLeft = Offset(x, y),
                                size = Size(barWidth, barHeight),
                                cornerRadius = radius,
                            )
                        }
                        if (isDragging) {
                            val thumbX = (displayedProgress * size.width).coerceIn(2f, size.width - 2f)
                            drawRoundRect(
                                color = accent,
                                topLeft = Offset(thumbX - 2.dp.toPx() / 2f, 0f),
                                size = Size(2.dp.toPx(), size.height),
                                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                            )
                        }
                    }
                    if (isDragging) {
                        val density = androidx.compose.ui.platform.LocalDensity.current.density
                        val pillHalfEstimatePx = 30f * density
                        val rawXPx = displayedProgress * totalWidthPx - pillHalfEstimatePx
                        val clampedXPx = rawXPx.coerceIn(0f, (totalWidthPx - pillHalfEstimatePx * 2f).coerceAtLeast(0f))
                        val offsetYPx = -(36f * density).toInt()
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .offset { androidx.compose.ui.unit.IntOffset(clampedXPx.toInt(), offsetYPx) }
                                .clip(CircleShape)
                                .background(Color(0xE6141922))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = formatDuration(displayedPositionMs),
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = accent,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        formatDuration(displayedPositionMs),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = if (isDragging) accent else colorScheme.onSurfaceVariant,
                        fontWeight = if (isDragging) FontWeight.Bold else FontWeight.Normal,
                    )
                    Text(
                        formatDuration(state.durationMs),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val shuffleBadge = when (state.shuffleMode) {
                        ShuffleMode.QUEUE -> "ص"
                        ShuffleMode.CATALOG -> "ک"
                        ShuffleMode.SIMILAR -> "م"
                        ShuffleMode.OFF -> null
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(contentAlignment = Alignment.Center) {
                            IconButton(onClick = { showShuffleDialog = true }) {
                                Icon(
                                    Icons.Rounded.Shuffle,
                                    contentDescription = "انتخاب حالت پخش تصادفی",
                                    tint = if (state.shuffleMode != ShuffleMode.OFF) accent else colorScheme.onSurfaceVariant,
                                )
                            }
                            if (shuffleBadge != null) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 4.dp, end = 4.dp)
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(accent),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = shuffleBadge,
                                        color = onAccent,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(if (state.shuffleMode != ShuffleMode.OFF) accent else Color.Transparent),
                        )
                    }
                    IconButton(onClick = { controller.skipPrevious() }) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "قبلی", tint = colorScheme.onSurface, modifier = Modifier.size(34.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .shadow(6.dp, CircleShape)
                            .clip(CircleShape)
                            .background(accent)
                            .clickable { controller.togglePlayPause() },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (state.isBuffering) {
                            CircularProgressIndicator(modifier = Modifier.size(26.dp), color = onAccent, strokeWidth = 2.5.dp)
                        } else {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (state.isPlaying) "توقف" else "پخش",
                                tint = onAccent,
                                modifier = Modifier.size(34.dp),
                            )
                        }
                    }
                    IconButton(onClick = { controller.skipNext() }) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "بعدی", tint = colorScheme.onSurface, modifier = Modifier.size(34.dp))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(onClick = { showRepeatDialog = true }) {
                            Icon(
                                imageVector = if (state.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                contentDescription = "انتخاب حالت تکرار",
                                tint = if (state.repeatMode != RepeatMode.OFF) accent else colorScheme.onSurfaceVariant,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(if (state.repeatMode != RepeatMode.OFF) accent else Color.Transparent),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}
