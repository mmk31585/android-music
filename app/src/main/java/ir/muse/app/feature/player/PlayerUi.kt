package ir.muse.app.feature.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.TabletAndroid
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.muse.app.core.designsystem.DangerCoral
import ir.muse.app.core.designsystem.DangerSubtle
import ir.muse.app.core.designsystem.isPersianText
import ir.muse.app.core.designsystem.lyricsStyleFor
import ir.muse.app.core.designsystem.MuseArtworkImage
import ir.muse.app.core.designsystem.MuseHaptics
import ir.muse.app.core.designsystem.bounceClick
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
import ir.muse.app.playback.sync.ConnectedDeviceItem
import ir.muse.app.playback.sync.DeviceIconKind
import ir.muse.app.playback.sync.DeviceSyncManager
import kotlinx.coroutines.launch

/**
 * Renders single-line text with smooth conditional marquee scrolling and soft horizontal
 * edge fading ONLY when the text actually overflows its available width.
 * Automatically picks RTL or LTR direction per script (Persian vs English).
 */
@Composable
private fun MarqueeTrackText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign = TextAlign.Start,
) {
    val isPersian = remember(text) { isPersianText(text) }
    val textDirection = if (isPersian) LayoutDirection.Rtl else LayoutDirection.Ltr
    val resolvedStyle = style.copy(
        color = color,
        fontWeight = fontWeight ?: style.fontWeight,
        textDirection = if (isPersian) TextDirection.Rtl else TextDirection.Ltr,
        textAlign = textAlign,
    )
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val fadeWidthPx = remember(density) { with(density) { 14.dp.toPx() } }

    BoxWithConstraints(modifier = modifier) {
        val maxWidthPx = if (constraints.hasBoundedWidth) constraints.maxWidth else 0
        val intrinsicWidthPx = remember(text, resolvedStyle, maxWidthPx) {
            if (maxWidthPx <= 0 || text.isEmpty()) {
                0
            } else {
                textMeasurer.measure(
                    text = text,
                    style = resolvedStyle,
                    softWrap = false,
                    maxLines = 1,
                ).size.width
            }
        }
        val shouldMarquee = maxWidthPx > 0 && intrinsicWidthPx > maxWidthPx
        val containerAlignment = if (textAlign == TextAlign.Center && !shouldMarquee) {
            Alignment.Center
        } else {
            Alignment.CenterStart
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (shouldMarquee) {
                        Modifier
                            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                            .drawWithContent {
                                drawContent()
                                val width = size.width
                                if (width > fadeWidthPx * 2f) {
                                    val fadeFrac = (fadeWidthPx / width).coerceIn(0.02f, 0.16f)
                                    drawRect(
                                        brush = Brush.horizontalGradient(
                                            0f to Color.Transparent,
                                            fadeFrac to Color.Black,
                                            (1f - fadeFrac) to Color.Black,
                                            1f to Color.Transparent,
                                        ),
                                        blendMode = BlendMode.DstIn,
                                    )
                                }
                            }
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = containerAlignment,
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides textDirection) {
                Text(
                    text = text,
                    style = resolvedStyle,
                    maxLines = 1,
                    softWrap = false,
                    overflow = if (shouldMarquee) TextOverflow.Clip else TextOverflow.Ellipsis,
                    modifier = if (shouldMarquee) {
                        Modifier.basicMarquee(
                            iterations = Int.MAX_VALUE,
                            initialDelayMillis = 1800,
                            repeatDelayMillis = 1500,
                        )
                    } else {
                        Modifier
                    },
                )
            }
        }
    }
}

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
    val dragY = remember { Animatable(0f) }
    val miniHaptics = LocalHapticFeedback.current
    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
    val smoothProgress by animateFloatAsState(
        targetValue = state.progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "mini_progress_smooth",
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .graphicsLayer {
                translationX = dragX.value * 0.35f
                translationY = dragY.value * 0.45f
            }
            .shadow(8.dp, RoundedCornerShape(26.dp))
            .clip(RoundedCornerShape(26.dp))
            .background(colorScheme.surfaceContainerHigh)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onVerticalDrag = { _, dragAmount ->
                        coroutineScope.launch {
                            dragY.snapTo((dragY.value + dragAmount).coerceIn(-120f, 16f))
                        }
                    },
                    onDragEnd = {
                        val dy = dragY.value
                        coroutineScope.launch {
                            if (dy < -55f) {
                                MuseHaptics.tick(miniHaptics)
                                onExpand()
                            }
                            dragY.animateTo(0f, spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow))
                        }
                    },
                    onDragCancel = {
                        coroutineScope.launch {
                            dragY.animateTo(0f, spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow))
                        }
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
                                dx < -85f -> {
                                    MuseHaptics.tick(miniHaptics)
                                    onNext()
                                }
                                dx > 85f -> {
                                    MuseHaptics.tick(miniHaptics)
                                    onPrevious()
                                }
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
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                MarqueeTrackText(
                    text = track.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                )
                MarqueeTrackText(
                    text = track.artistName,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                )
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onToggleLike != null) {
                        val likeScale by animateFloatAsState(
                            targetValue = if (resolvedLiked) 1.15f else 1f,
                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                            label = "miniLikeScale",
                        )
                        IconButton(
                            onClick = {
                                MuseHaptics.confirm(miniHaptics)
                                onToggleLike()
                            },
                            modifier = Modifier.size(48.dp),
                        ) {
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
                            .size(48.dp)
                            .bounceClick(pressedScale = 0.90f)
                            .clip(CircleShape)
                            .clickable {
                                MuseHaptics.tick(miniHaptics)
                                onTogglePlay()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(accent),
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
                    }
                    IconButton(
                        onClick = {
                            MuseHaptics.tick(miniHaptics)
                            onNext()
                        },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "بعدی", tint = colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            LinearProgressIndicator(
                progress = { smoothProgress },
                modifier = Modifier.fillMaxWidth().height(3.5.dp),
                color = accent,
                trackColor = colorScheme.outlineVariant,
            )
        }
    }
}

private enum class PlayerTab { ARTWORK, LYRICS, QUEUE }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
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
    val connectedDevices = if (deviceSyncManager != null) {
        deviceSyncManager.devices.collectAsState().value
    } else {
        emptyList()
    }
    val hasOnlineOtherDevice = remember(connectedDevices) {
        connectedDevices.any { !it.isCurrent && it.online }
    }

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
        ConnectedDevicesSheet(
            deviceSyncManager = deviceSyncManager,
            accent = accent,
            onDismiss = { showDevicesDialog = false },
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

    // Pull-down to dismiss offset: smooth spring snap-back when released short of threshold.
    var isDismissDragging by remember { mutableStateOf(false) }
    var dismissDragY by remember { mutableFloatStateOf(0f) }
    val animatedDismissYState = animateFloatAsState(
        targetValue = dismissDragY,
        animationSpec = if (isDismissDragging) {
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 10000f)
        } else {
            spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow)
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

    val auraTransition = rememberInfiniteTransition(label = "player_aura_drift")
    val auraDrift by auraTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9000, easing = LinearEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "aura_drift",
    )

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
                // Multi-stop slow-breathing ambient backdrop derived from cover art
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.42f),
                            accent.copy(alpha = 0.14f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * (0.42f + 0.16f * auraDrift), size.height * (0.26f + 0.06f * auraDrift)),
                        radius = size.maxDimension * 0.72f,
                    ),
                )
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(
                            colorScheme.primary.copy(alpha = 0.18f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * (0.68f - 0.22f * auraDrift), size.height * 0.58f),
                        radius = size.maxDimension * 0.55f,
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
        // Minimal top header (all interactive targets >= 48dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (activeTab != PlayerTab.ARTWORK) headerDragModifier else Modifier),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(48.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(colorScheme.surfaceContainerHigh.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "بستن", tint = colorScheme.onSurface, modifier = Modifier.size(26.dp))
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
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
                    MarqueeTrackText(
                        text = track.albumTitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (track.albumId.isNotBlank() && onOpenAlbum != null) accent else colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = if (track.albumId.isNotBlank() && onOpenAlbum != null) {
                            Modifier.clickable {
                                onDismiss()
                                onOpenAlbum(track.albumId)
                            }
                        } else {
                            Modifier
                        },
                    )
                }
                val outputRoute = rememberAudioOutputRoute()
                AudioOutputBadge(
                    route = outputRoute,
                    accent = accent,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            if (!isGuest && deviceSyncManager != null && hasOnlineOtherDevice) {
                IconButton(
                    onClick = { showDevicesDialog = true },
                    modifier = Modifier.size(48.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Devices,
                            contentDescription = "دستگاه‌های متصل",
                            tint = accent,
                        )
                    }
                }
            } else {
                Spacer(Modifier.size(48.dp))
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

                                // Spring overshoot heart feedback on double-tap
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = showHeartBurst,
                                    enter = fadeIn(tween(110)) + scaleIn(
                                        initialScale = 0.45f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessMedium,
                                        ),
                                    ),
                                    exit = fadeOut(tween(240)) + scaleOut(targetScale = 1.2f, animationSpec = tween(240)),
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
                                    val lineAlpha by animateFloatAsState(
                                        targetValue = when {
                                            !l.isSynced -> 0.92f
                                            isActive -> 1f
                                            else -> 0.44f
                                        },
                                        animationSpec = tween(260, easing = FastOutSlowInEasing),
                                        label = "lyric_alpha",
                                    )
                                    val lineScale by animateFloatAsState(
                                        targetValue = if (isActive && l.isSynced) 1.04f else 0.96f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioLowBouncy,
                                            stiffness = Spring.StiffnessMediumLow,
                                        ),
                                        label = "lyric_scale",
                                    )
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
                                            .graphicsLayer {
                                                alpha = lineAlpha
                                                scaleX = lineScale
                                                scaleY = lineScale
                                            }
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
                                                        ) {
                                                            IconButton(
                                                                onClick = { controller.removeFromQueue(idx) },
                                                                modifier = Modifier.size(48.dp),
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
                                                                    .size(48.dp)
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
                val lyricLines = currentLyrics?.lines
                if (hasLine && !lyricLines.isNullOrEmpty()) {
                    val safeIndex = liveIndex.coerceIn(0, lyricLines.lastIndex)
                    // Pure vertical line move — no fade/rewrite effect, zero cover shift
                    AnimatedContent(
                        targetState = safeIndex,
                        transitionSpec = {
                            slideInVertically(tween(220, easing = FastOutSlowInEasing)) { it } togetherWith
                                slideOutVertically(tween(220, easing = FastOutSlowInEasing)) { -it }
                        },
                        label = "liveLyricMove",
                    ) { idx ->
                        val lineText = lyricLines.getOrNull(idx)?.text.orEmpty()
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
                                playlistMessage?.takeIf { it.isNotBlank() }?.let { msg ->
                                    Text(msg, style = MaterialTheme.typography.labelSmall, color = accent)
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
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AnimatedContent(
                targetState = track.id to track,
                transitionSpec = {
                    (fadeIn(tween(200, easing = FastOutSlowInEasing)) + slideInVertically(tween(200)) { it / 4 }) togetherWith
                        (fadeOut(tween(140)) + slideOutVertically(tween(140)) { -it / 4 })
                },
                modifier = Modifier.weight(1f),
                label = "player_title_transition",
            ) { (_, animTrack) ->
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    MarqueeTrackText(
                        text = animTrack.title,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = 22.sp,
                            lineHeight = 28.sp,
                        ),
                        color = colorScheme.onSurface,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    MarqueeTrackText(
                        text = animTrack.artistName,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 15.sp,
                        ),
                        color = if (animTrack.artistId.isNotBlank() && onOpenArtist != null) accent else colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .heightIn(min = 28.dp)
                            .then(
                                if (animTrack.artistId.isNotBlank() && onOpenArtist != null) {
                                    Modifier.clickable {
                                        onDismiss()
                                        onOpenArtist(animTrack.artistId)
                                    }
                                } else {
                                    Modifier
                                },
                            ),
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
                val scrubHaptics = LocalHapticFeedback.current
                var lastScrubBucket by remember { androidx.compose.runtime.mutableIntStateOf(-1) }
                // Overlay seek-time bubble floats ABOVE the scrubber without shifting layout.
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .pointerInput(state.durationMs) {
                            detectTapGestures { offset ->
                                val frac = (offset.x / size.width).coerceIn(0f, 1f)
                                dragProgress = frac
                                MuseHaptics.tick(scrubHaptics)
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
                                    lastScrubBucket = (dragProgress * 20).toInt()
                                    MuseHaptics.tick(scrubHaptics)
                                },
                                onDragEnd = {
                                    if (state.durationMs > 0L) {
                                        controller.seekTo((dragProgress * state.durationMs).toLong())
                                    }
                                    lastScrubBucket = -1
                                    isDragging = false
                                },
                                onDragCancel = {
                                    lastScrubBucket = -1
                                    isDragging = false
                                },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    dragProgress = (change.position.x / size.width).coerceIn(0f, 1f)
                                    val bucket = (dragProgress * 20).toInt()
                                    if (bucket != lastScrubBucket) {
                                        lastScrubBucket = bucket
                                        MuseHaptics.tick(scrubHaptics)
                                    }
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        formatDuration(displayedPositionMs),
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = if (isDragging) accent else colorScheme.onSurface.copy(alpha = 0.84f),
                        fontWeight = if (isDragging) FontWeight.Bold else FontWeight.Medium,
                    )
                    Text(
                        formatDuration(state.durationMs),
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = colorScheme.onSurface.copy(alpha = 0.78f),
                        fontWeight = FontWeight.Medium,
                    )
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val shuffleHaptics = LocalHapticFeedback.current
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .combinedClickable(
                                    onClick = {
                                        val modes = ShuffleMode.entries
                                        val nextMode = modes[(modes.indexOf(state.shuffleMode) + 1) % modes.size]
                                        controller.setShuffleMode(nextMode)
                                        shuffleHaptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    },
                                    onLongClick = {
                                        shuffleHaptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        showShuffleDialog = true
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            ShuffleModeIcon(
                                mode = state.shuffleMode,
                                tint = if (state.shuffleMode != ShuffleMode.OFF) accent else colorScheme.onSurfaceVariant,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(if (state.shuffleMode != ShuffleMode.OFF) accent else Color.Transparent),
                        )
                    }
                    IconButton(
                        onClick = {
                            MuseHaptics.tick(shuffleHaptics)
                            controller.skipPrevious()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .bounceClick(pressedScale = 0.88f),
                    ) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "قبلی", tint = colorScheme.onSurface, modifier = Modifier.size(34.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .bounceClick(pressedScale = 0.90f)
                            .shadow(6.dp, CircleShape)
                            .clip(CircleShape)
                            .background(accent)
                            .clickable {
                                MuseHaptics.tick(shuffleHaptics)
                                controller.togglePlayPause()
                            },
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
                    IconButton(
                        onClick = {
                            MuseHaptics.tick(shuffleHaptics)
                            controller.skipNext()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .bounceClick(pressedScale = 0.88f),
                    ) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "بعدی", tint = colorScheme.onSurface, modifier = Modifier.size(34.dp))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = { showRepeatDialog = true },
                            modifier = Modifier.size(48.dp),
                        ) {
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

        Spacer(Modifier.height(6.dp))

        // Focused bottom action bar: only the most-used controls (Like, Lyrics, Queue).
        // Secondary actions (Radio, Add to Playlist, Sleep Timer, Devices, Artist, Album, Share)
        // live cleanly inside the More (⋮) sheet.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!isGuest) {
                PlayerQuickActionButton(
                    icon = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = if (isLiked) "حذف از علاقه‌مندی‌ها" else "افزودن به علاقه‌مندی‌ها",
                    tint = if (isLiked) accent else colorScheme.onSurfaceVariant,
                    active = isLiked,
                    accent = accent,
                    onClick = {
                        coroutineScope.launch {
                            musicRepository.toggleLikeTrack(track)
                        }
                    },
                )
            }
            val lyricsCanOpen = !lyricsLoading && (hasLyrics || lyricsError != null)
            PlayerQuickActionButton(
                icon = Icons.Rounded.Lyrics,
                contentDescription = when {
                    hasLyrics -> "متن آهنگ"
                    lyricsError != null -> "خطا در دریافت متن آهنگ؛ برای تلاش مجدد لمس کنید"
                    else -> "متن این آهنگ در دسترس نیست"
                },
                tint = when {
                    !lyricsLoading && !hasLyrics && lyricsError == null -> colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                    activeTab == PlayerTab.LYRICS -> accent
                    else -> colorScheme.onSurfaceVariant
                },
                active = activeTab == PlayerTab.LYRICS && (hasLyrics || lyricsError != null),
                accent = accent,
                enabled = lyricsCanOpen,
                onClick = { activeTab = if (activeTab == PlayerTab.LYRICS) PlayerTab.ARTWORK else PlayerTab.LYRICS },
            )
            PlayerQuickActionButton(
                icon = Icons.AutoMirrored.Rounded.QueueMusic,
                contentDescription = "صف پخش",
                tint = if (activeTab == PlayerTab.QUEUE) accent else colorScheme.onSurfaceVariant,
                active = activeTab == PlayerTab.QUEUE,
                accent = accent,
                onClick = { activeTab = if (activeTab == PlayerTab.QUEUE) PlayerTab.ARTWORK else PlayerTab.QUEUE },
            )
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun PlayerQuickActionButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
    enabled: Boolean = true,
    showBadgeDot: Boolean = false,
) {
    Box(
        modifier = Modifier.size(48.dp),
        contentAlignment = Alignment.Center,
    ) {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.size(48.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (active) accent.copy(alpha = 0.16f) else Color.Transparent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = tint,
                    modifier = Modifier.size(21.dp),
                )
            }
        }
        if (showBadgeDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 8.dp, end = 8.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accent),
            )
        }
    }
}

private fun iconForDeviceKind(kind: DeviceIconKind): ImageVector = when (kind) {
    DeviceIconKind.PHONE -> Icons.Rounded.Smartphone
    DeviceIconKind.TABLET -> Icons.Rounded.TabletAndroid
    DeviceIconKind.LAPTOP -> Icons.Rounded.Laptop
    DeviceIconKind.DESKTOP -> Icons.Rounded.Computer
    DeviceIconKind.WEB -> Icons.Rounded.Language
    DeviceIconKind.TV -> Icons.Rounded.Tv
    DeviceIconKind.SPEAKER -> Icons.Rounded.Speaker
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConnectedDevicesSheet(
    deviceSyncManager: DeviceSyncManager,
    accent: Color,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val devices by deviceSyncManager.devices.collectAsState()
    val isLoading by deviceSyncManager.isLoadingDevices.collectAsState()
    val devicesError by deviceSyncManager.devicesError.collectAsState()
    val actionMessage by deviceSyncManager.actionMessage.collectAsState()
    val isWsConnected by deviceSyncManager.isWsConnected.collectAsState()
    val busyDeviceIds by deviceSyncManager.busyDeviceIds.collectAsState()
    val remoteState by deviceSyncManager.remotePlaybackState.collectAsState()

    var deviceToRename by remember { mutableStateOf<ConnectedDeviceItem?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var deviceToRevoke by remember { mutableStateOf<ConnectedDeviceItem?>(null) }
    var showRevokeAllConfirm by remember { mutableStateOf(false) }

    val otherDevices = remember(devices) { devices.filterNot { it.isCurrent } }
    val hasRemoteActiveTrack = remember(remoteState, devices) {
        val snap = remoteState
        snap != null &&
            snap.trackId.isNotBlank() &&
            snap.activeDeviceId.isNotBlank() &&
            devices.any { !it.isCurrent && it.deviceId == snap.activeDeviceId }
    }

    LaunchedEffect(Unit) {
        deviceSyncManager.clearActionMessage()
        deviceSyncManager.refreshDevices(showLoading = devices.isEmpty())
    }

    deviceToRename?.let { target ->
        AlertDialog(
            onDismissRequest = { deviceToRename = null },
            containerColor = colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = if (target.isCurrent) "تغییر نام این دستگاه" else "تغییر نام نمایشی دستگاه",
                    color = colorScheme.onSurface,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = renameInput,
                        onValueChange = { if (it.length <= 100) renameInput = it },
                        singleLine = true,
                        label = { Text("نام دستگاه") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = if (target.isCurrent) {
                            "این نام روی سرور همگام و در دستگاه‌های دیگر نمایش داده می‌شود."
                        } else {
                            "این نام نمایشی فقط روی این گوشی ذخیره می‌شود."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = renameInput.trim().isNotEmpty(),
                    onClick = {
                        deviceSyncManager.renameDevice(target.deviceId, renameInput)
                        deviceToRename = null
                    },
                ) {
                    Text("ذخیره", color = accent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deviceToRename = null }) {
                    Text("انصراف", color = colorScheme.onSurfaceVariant)
                }
            },
        )
    }

    deviceToRevoke?.let { target ->
        AlertDialog(
            onDismissRequest = { deviceToRevoke = null },
            containerColor = colorScheme.surfaceContainerHigh,
            title = { Text("قطع و حذف دستگاه", color = colorScheme.onSurface) },
            text = {
                Text(
                    text = "آیا می‌خواهید دستگاه «${target.displayName}» را از حساب خود قطع و حذف کنید؟",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deviceSyncManager.revokeDevice(target.deviceId)
                        deviceToRevoke = null
                    },
                ) {
                    Text("قطع دستگاه", color = DangerCoral, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deviceToRevoke = null }) {
                    Text("انصراف", color = colorScheme.onSurfaceVariant)
                }
            },
        )
    }

    if (showRevokeAllConfirm) {
        AlertDialog(
            onDismissRequest = { showRevokeAllConfirm = false },
            containerColor = colorScheme.surfaceContainerHigh,
            title = { Text("قطع همه دستگاه‌های دیگر", color = colorScheme.onSurface) },
            text = {
                Text(
                    text = "تمام دستگاه‌های دیگر از فهرست دستگاه‌های متصل شما قطع و حذف می‌شوند.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRevokeAllConfirm = false
                        deviceSyncManager.revokeAllOtherDevices()
                    },
                ) {
                    Text("قطع همه", color = DangerCoral, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRevokeAllConfirm = false }) {
                    Text("انصراف", color = colorScheme.onSurfaceVariant)
                }
            },
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Sheet Header: title, sync status badge, refresh button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "دستگاه‌های متصل",
                        style = MaterialTheme.typography.titleLarge,
                        color = colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (isWsConnected) accent else SaffronAmber),
                        )
                        Text(
                            text = if (isWsConnected) "اتصال زنده برقرار است" else "حالت همگام‌سازی خودکار",
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(
                    onClick = { deviceSyncManager.refreshDevices(showLoading = true) },
                    enabled = !isLoading,
                    modifier = Modifier.size(48.dp),
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = accent,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "بروزرسانی دستگاه‌ها",
                            tint = colorScheme.onSurface,
                        )
                    }
                }
            }

            if (!actionMessage.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(accent.copy(alpha = 0.14f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = actionMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurface,
                    )
                }
            }

            if (!devicesError.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(DangerSubtle)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = DangerCoral,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = devicesError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = DangerCoral,
                        )
                    }
                    TextButton(
                        onClick = { deviceSyncManager.refreshDevices(showLoading = true) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("تلاش مجدد", color = colorScheme.onSurface, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            if (isLoading && devices.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(
                            color = accent,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(28.dp),
                        )
                        Text(
                            text = "در حال دریافت دستگاه‌ها...",
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    itemsIndexed(devices, key = { _, item -> item.deviceId }) { _, dev ->
                        val isBusy = busyDeviceIds.contains(dev.deviceId)
                        val remoteVolState = remember(dev.deviceId, remoteState?.volume) {
                            mutableFloatStateOf(remoteState?.volume?.coerceIn(0f, 1f) ?: 0.8f)
                        }
                        val cardBg = if (dev.isCurrent || dev.isActivePlayback) {
                            accent.copy(alpha = 0.14f)
                        } else {
                            colorScheme.surfaceContainerHigh
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(cardBg)
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                // Device icon with online dot
                                Box(modifier = Modifier.size(44.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape)
                                            .background(
                                                if (dev.isCurrent || dev.isActivePlayback) accent.copy(alpha = 0.20f)
                                                else colorScheme.surfaceContainerHighest,
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = iconForDeviceKind(dev.iconKind),
                                            contentDescription = dev.typeLabelFa,
                                            tint = if (dev.online) accent else colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(colorScheme.surfaceContainerLow)
                                            .padding(2.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (dev.online) accent else colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                            ),
                                    )
                                }

                                // Name, badge, status & currently playing track subtitle
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = dev.displayName,
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                textDirection = TextDirection.Content,
                                            ),
                                            color = colorScheme.onSurface,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (dev.isCurrent) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(colorScheme.primaryContainer)
                                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                                            ) {
                                                Text(
                                                    text = "این دستگاه",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colorScheme.onPrimaryContainer,
                                                    fontWeight = FontWeight.Bold,
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = buildString {
                                            append(if (dev.online) "آنلاین" else "آفلاین")
                                            append(" · ")
                                            append(dev.typeLabelFa)
                                            if (dev.isActivePlayback) {
                                                append(" · فعال")
                                            }
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (dev.online) accent else colorScheme.onSurfaceVariant,
                                    )
                                    if (!dev.currentTrackSubtitle.isNullOrBlank()) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.MusicNote,
                                                contentDescription = null,
                                                tint = colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(13.dp),
                                            )
                                            Text(
                                                text = dev.currentTrackSubtitle,
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    textDirection = TextDirection.Content,
                                                ),
                                                color = colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }

                                // Rename & remove actions (48dp touch targets)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            renameInput = dev.displayName
                                            deviceToRename = dev
                                        },
                                        enabled = !isBusy,
                                        modifier = Modifier.size(48.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = "تغییر نام دستگاه",
                                            tint = colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                    if (!dev.isCurrent) {
                                        IconButton(
                                            onClick = { deviceToRevoke = dev },
                                            enabled = !isBusy,
                                            modifier = Modifier.size(48.dp),
                                        ) {
                                            if (isBusy) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(18.dp),
                                                    color = DangerCoral,
                                                    strokeWidth = 2.dp,
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Rounded.LinkOff,
                                                    contentDescription = "قطع و حذف دستگاه",
                                                    tint = DangerCoral,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Primary transfer CTA
                            if (dev.isCurrent && hasRemoteActiveTrack) {
                                Button(
                                    onClick = { deviceSyncManager.transferPlaybackHere() },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = accent,
                                        contentColor = contrastOnColor(accent),
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp),
                                ) {
                                    Text("انتقال پخش به اینجا", fontWeight = FontWeight.Bold)
                                }
                            } else if (!dev.isCurrent) {
                                FilledTonalButton(
                                    onClick = {
                                        deviceSyncManager.sendRemoteCommandOrTransfer(dev.deviceId, "TRANSFER")
                                    },
                                    enabled = !isBusy,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Devices,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = if (dev.online) "انتقال پخش به این دستگاه" else "ارسال پخش (آفلاین)",
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }

                            // Remote playback controls for online/active remote device (strictly LTR, 48dp targets)
                            if (!dev.isCurrent && (dev.online || dev.isActivePlayback)) {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceEvenly,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            IconButton(
                                                onClick = {
                                                    deviceSyncManager.sendRemoteCommandOrTransfer(dev.deviceId, "PREVIOUS")
                                                },
                                                modifier = Modifier.size(48.dp),
                                            ) {
                                                Icon(
                                                    Icons.Rounded.SkipPrevious,
                                                    contentDescription = "قبلی روی دستگاه",
                                                    tint = colorScheme.onSurface,
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    val pos = (remoteState?.positionMs ?: 0L) - 10_000L
                                                    deviceSyncManager.sendRemoteCommandOrTransfer(
                                                        dev.deviceId,
                                                        "SEEK",
                                                        positionMs = pos.coerceAtLeast(0L),
                                                    )
                                                },
                                                modifier = Modifier.size(48.dp),
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Replay10,
                                                    contentDescription = "۱۰ ثانیه عقب",
                                                    tint = colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    val cmd = if (dev.isPlayingRemote) "PAUSE" else "PLAY"
                                                    deviceSyncManager.sendRemoteCommandOrTransfer(dev.deviceId, cmd)
                                                },
                                                modifier = Modifier.size(48.dp),
                                            ) {
                                                Icon(
                                                    imageVector = if (dev.isPlayingRemote) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                    contentDescription = if (dev.isPlayingRemote) "توقف روی دستگاه" else "پخش روی دستگاه",
                                                    tint = accent,
                                                    modifier = Modifier.size(28.dp),
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    val pos = (remoteState?.positionMs ?: 0L) + 10_000L
                                                    deviceSyncManager.sendRemoteCommandOrTransfer(
                                                        dev.deviceId,
                                                        "SEEK",
                                                        positionMs = pos,
                                                    )
                                                },
                                                modifier = Modifier.size(48.dp),
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Forward10,
                                                    contentDescription = "۱۰ ثانیه جلو",
                                                    tint = colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    deviceSyncManager.sendRemoteCommandOrTransfer(dev.deviceId, "NEXT")
                                                },
                                                modifier = Modifier.size(48.dp),
                                            ) {
                                                Icon(
                                                    Icons.Rounded.SkipNext,
                                                    contentDescription = "بعدی روی دستگاه",
                                                    tint = colorScheme.onSurface,
                                                )
                                            }
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                                contentDescription = "صدای دستگاه مقصد",
                                                tint = colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Slider(
                                                value = remoteVolState.floatValue,
                                                onValueChange = { remoteVolState.floatValue = it },
                                                onValueChangeFinished = {
                                                    deviceSyncManager.sendRemoteCommandOrTransfer(
                                                        dev.deviceId,
                                                        "SET_VOLUME",
                                                        volume = remoteVolState.floatValue,
                                                    )
                                                },
                                                colors = SliderDefaults.colors(
                                                    thumbColor = accent,
                                                    activeTrackColor = accent,
                                                    inactiveTrackColor = colorScheme.outlineVariant,
                                                ),
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (otherDevices.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(colorScheme.surfaceContainer)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "دستگاه دیگری متصل نیست",
                            style = MaterialTheme.typography.titleSmall,
                            color = colorScheme.onSurface,
                        )
                        Text(
                            text = "برای انتقال و کنترل پخش، نسخه وب یا گوشی دیگری را با همین حساب باز کنید.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    TextButton(
                        onClick = { showRevokeAllConfirm = true },
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .heightIn(min = 48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LinkOff,
                            contentDescription = null,
                            tint = DangerCoral,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "قطع همه دستگاه‌های دیگر",
                            color = DangerCoral,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ShuffleModeIcon(
    mode: ShuffleMode,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    AnimatedContent(
        targetState = mode,
        transitionSpec = {
            (fadeIn(tween(180)) + scaleIn(initialScale = 0.6f, animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow))) togetherWith
                (fadeOut(tween(120)) + scaleOut(targetScale = 0.6f, animationSpec = tween(120)))
        },
        label = "shuffle_mode_icon",
    ) { activeMode ->
        val (icon, description) = when (activeMode) {
            ShuffleMode.CATALOG -> Icons.Rounded.Public to "آهنگ‌های تصادفی"
            ShuffleMode.SIMILAR -> Icons.Rounded.AutoAwesome to "آهنگ‌های مشابه"
            ShuffleMode.QUEUE -> Icons.Rounded.Shuffle to "تصادفی در صف"
            ShuffleMode.OFF -> Icons.Rounded.Shuffle to "پخش تصادفی خاموش"
        }
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = tint,
            modifier = modifier,
        )
    }
}
