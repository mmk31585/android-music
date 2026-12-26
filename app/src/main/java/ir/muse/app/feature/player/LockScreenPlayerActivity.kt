package ir.muse.app.feature.player

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.muse.app.AppContainer
import ir.muse.app.MuseApplication
import ir.muse.app.core.designsystem.LyricsLineStyle
import ir.muse.app.core.designsystem.MuseArtworkImage
import ir.muse.app.core.designsystem.MuseTheme
import ir.muse.app.core.designsystem.MuseTrackRow
import ir.muse.app.core.designsystem.TextMuted
import ir.muse.app.core.designsystem.formatDuration
import ir.muse.app.data.music.LrcParser
import ir.muse.app.domain.model.Lyrics
import ir.muse.app.domain.model.RepeatMode
import ir.muse.app.playback.service.MusePlaybackService
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Samsung Music-style fullscreen Lock Screen Player Activity.
 * Displays artwork, cover-derived gradient, synced lyrics, playback controls,
 * and Shuffle / Queue / Favorite / Lyrics bar above the lock screen.
 */
class LockScreenPlayerActivity : ComponentActivity() {

    // Close immediately once the user unlocks the device so only the lock screen shows it
    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_USER_PRESENT) {
                finish()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MusePlaybackService.cancelLockScreenPlayerNotification(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(false)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }
        enableEdgeToEdge()

        // Never linger if launched while already unlocked
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km != null && !km.isKeyguardLocked) {
            finish()
            return
        }

        runCatching {
            registerReceiver(unlockReceiver, IntentFilter(Intent.ACTION_USER_PRESENT))
        }

        val container = (application as MuseApplication).container
        container.playbackController.connect()

        setContent {
            val isRtl by container.userPreferences.isRtl.collectAsState(initial = true)
            MuseTheme(isRtl = isRtl) {
                LockScreenPlayerScreen(
                    container = container,
                    onClose = { finish() },
                    onRequestUnlock = {
                        val keyguard = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && keyguard != null) {
                            keyguard.requestDismissKeyguard(this, null)
                        }
                        finish()
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km != null && !km.isKeyguardLocked) {
            finish()
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(unlockReceiver) }
        super.onDestroy()
    }
}

private enum class LockOverlay { NONE, LYRICS, QUEUE }

@Composable
private fun LockScreenPlayerScreen(
    container: AppContainer,
    onClose: () -> Unit,
    onRequestUnlock: () -> Unit,
) {
    val state by container.playbackController.state.collectAsState()
    val track = state.currentTrack
    val controller = container.playbackController
    val musicRepository = container.musicRepository
    val coroutineScope = rememberCoroutineScope()

    if (track == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }

    val accent = rememberTrackAccentColor(track.coverUrl, MaterialTheme.colorScheme.primary)
    val onAccent = contrastOnColor(accent)
    var overlay by remember { mutableStateOf(LockOverlay.NONE) }
    val likedIds by musicRepository.likedTrackIds.collectAsState()
    val isLiked = likedIds.contains(track.id)
    val colorScheme = MaterialTheme.colorScheme
    var lyrics by remember(track.id) { mutableStateOf<Lyrics?>(null) }

    var isDragging by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableFloatStateOf(0f) }
    val displayedProgress = if (isDragging) dragProgress else state.progress.coerceIn(0f, 1f)
    val displayedPositionMs = if (isDragging && state.durationMs > 0L) {
        (dragProgress * state.durationMs).toLong()
    } else {
        state.positionMs
    }

    var clockText by remember {
        mutableStateOf(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()))
    }
    LaunchedEffect(Unit) {
        while (true) {
            clockText = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            kotlinx.coroutines.delay(15_000L)
        }
    }

    LaunchedEffect(track.id) {
        lyrics = null
        musicRepository.getLyrics(track.id).onSuccess { lyrics = it }
    }

    val currentLyrics = lyrics
    val liveIndex = remember(currentLyrics, state.positionMs) {
        val l = currentLyrics ?: return@remember -1
        if (l.lines.isEmpty()) return@remember -1
        if (l.isSynced) LrcParser.activeLineIndex(l.lines, state.positionMs) else -1
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(colorScheme.background)
                drawRect(
                    Brush.verticalGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.40f),
                            accent.copy(alpha = 0.14f),
                            colorScheme.background.copy(alpha = 0.96f),
                            colorScheme.background,
                        ),
                    ),
                )
            }
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 14.dp),
    ) {
        // Top lockscreen header: Clock + Unlock + Close
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = clockText,
                style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                color = colorScheme.onSurface,
                fontWeight = FontWeight.Light,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(
                    onClick = onRequestUnlock,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(colorScheme.surfaceContainerHigh),
                ) {
                    Icon(Icons.Rounded.LockOpen, contentDescription = "باز کردن قفل", tint = colorScheme.onSurface, modifier = Modifier.size(20.dp))
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(colorScheme.surfaceContainerHigh),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "بستن", tint = colorScheme.onSurface, modifier = Modifier.size(20.dp))
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Main center area: Samsung Music-style Artwork + Title/Artist OR Lyrics/Queue overlay
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (overlay) {
                LockOverlay.NONE -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // Artwork on left/start + title/artist beside it (Samsung Music wide card layout on landscape or stacked cleanly on narrow phones)
                        MuseArtworkImage(
                            url = track.coverUrl,
                            contentDescription = track.title,
                            modifier = Modifier
                                .fillMaxWidth(0.90f)
                                .aspectRatio(1f),
                            shape = RoundedCornerShape(28.dp),
                            iconSize = 60.dp,
                        )
                        Spacer(Modifier.height(20.dp))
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
                                textAlign = TextAlign.Center,
                            ),
                            color = colorScheme.onSurface,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = track.artistName,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                textDirection = TextDirection.Content,
                                textAlign = TextAlign.Center,
                            ),
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                LockOverlay.LYRICS -> {
                    val l = currentLyrics
                    if (l == null || l.lines.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("متنی برای این آهنگ ثبت نشده است.", color = colorScheme.onSurfaceVariant)
                        }
                    } else {
                        val hasTimestamps = l.isSynced
                        val listState = rememberLazyListState()
                        LaunchedEffect(liveIndex, hasTimestamps) {
                            if (hasTimestamps && liveIndex >= 0) {
                                listState.animateScrollToItem((liveIndex - 2).coerceAtLeast(0))
                            }
                        }
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            itemsIndexed(l.lines, key = { idx, line -> "${idx}_${line.timeMs}" }) { idx, line ->
                                val isActive = hasTimestamps && idx == liveIndex
                                Text(
                                    text = line.text,
                                    style = LyricsLineStyle.copy(
                                        textDirection = TextDirection.Content,
                                        textAlign = TextAlign.Center,
                                    ),
                                    color = when {
                                        !hasTimestamps -> colorScheme.onSurface
                                        isActive -> accent
                                        else -> TextMuted
                                    },
                                    fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = hasTimestamps) { controller.seekTo(line.timeMs) }
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }

                LockOverlay.QUEUE -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        itemsIndexed(state.queue, key = { idx, item -> "lq_${idx}_${item.id}" }) { idx, item ->
                            MuseTrackRow(
                                track = item,
                                isActive = idx == state.currentIndex,
                                onClick = {
                                    controller.playFromQueueIndex(idx)
                                    overlay = LockOverlay.NONE
                                },
                            )
                        }
                    }
                }
            }
        }

        // Fixed-height live moving lyric line right between cover and controls
        if (overlay == LockOverlay.NONE) {
            val hasLine = currentLyrics != null &&
                currentLyrics.isSynced &&
                currentLyrics.lines.isNotEmpty() &&
                liveIndex in currentLyrics.lines.indices
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clipToBounds()
                    .clickable(enabled = hasLine) { overlay = LockOverlay.LYRICS }
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (hasLine) {
                    val lines = currentLyrics!!.lines
                    val safeIndex = liveIndex.coerceIn(0, lines.lastIndex)
                    AnimatedContent(
                        targetState = safeIndex,
                        transitionSpec = {
                            slideInVertically(tween(220, easing = FastOutSlowInEasing)) { it } togetherWith
                                slideOutVertically(tween(220, easing = FastOutSlowInEasing)) { -it }
                        },
                        label = "lockLyricMove",
                    ) { idx ->
                        Text(
                            text = lines.getOrNull(idx)?.text.orEmpty(),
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

        Spacer(Modifier.height(8.dp))

        // Seekbar + Primary Controls (LTR)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Column(modifier = Modifier.fillMaxWidth()) {
                val trackHeight = if (isDragging) 8.dp else 5.dp
                val density = LocalDensity.current
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .pointerInput(state.durationMs) {
                            detectTapGestures { offset ->
                                val frac = (offset.x / size.width).coerceIn(0f, 1f)
                                dragProgress = frac
                                if (state.durationMs > 0L) controller.seekTo((frac * state.durationMs).toLong())
                            }
                        }
                        .pointerInput(state.durationMs) {
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    isDragging = true
                                    dragProgress = (offset.x / size.width).coerceIn(0f, 1f)
                                },
                                onDragEnd = {
                                    if (state.durationMs > 0L) controller.seekTo((dragProgress * state.durationMs).toLong())
                                    isDragging = false
                                },
                                onDragCancel = { isDragging = false },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    dragProgress = (change.position.x / size.width).coerceIn(0f, 1f)
                                },
                            )
                        },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    val widthPx = constraints.maxWidth.toFloat()
                    Box(modifier = Modifier.fillMaxWidth().height(trackHeight).clip(CircleShape).background(Color.White.copy(alpha = 0.20f)))
                    Box(modifier = Modifier.fillMaxWidth(displayedProgress).height(trackHeight).clip(CircleShape).background(accent))
                    Box(
                        modifier = Modifier
                            .padding(start = with(density) { ((displayedProgress * widthPx).toDp() - 7.dp).coerceAtLeast(0.dp) })
                            .size(if (isDragging) 20.dp else 14.dp)
                            .clip(CircleShape)
                            .background(accent)
                            .border(2.dp, colorScheme.background, CircleShape),
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        formatDuration(displayedPositionMs),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = colorScheme.onSurfaceVariant,
                    )
                    Text(
                        formatDuration(state.durationMs),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { controller.skipPrevious() }, modifier = Modifier.size(56.dp)) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "قبلی", tint = colorScheme.onSurface, modifier = Modifier.size(36.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(68.dp)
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
                    IconButton(onClick = { controller.skipNext() }, modifier = Modifier.size(56.dp)) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "بعدی", tint = colorScheme.onSurface, modifier = Modifier.size(36.dp))
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Samsung Music-style bottom utility row: Shuffle · Queue · Favorite · Lyrics · Repeat
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(colorScheme.surfaceContainerHigh)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { controller.toggleShuffle() }) {
                Icon(
                    Icons.Rounded.Shuffle,
                    contentDescription = "پخش تصادفی",
                    tint = if (state.shuffleEnabled) accent else colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { overlay = if (overlay == LockOverlay.QUEUE) LockOverlay.NONE else LockOverlay.QUEUE }) {
                Icon(
                    Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = "صف پخش",
                    tint = if (overlay == LockOverlay.QUEUE) accent else colorScheme.onSurfaceVariant,
                )
            }
            IconButton(
                onClick = {
                    val prev = isLiked
                    coroutineScope.launch {
                        musicRepository.toggleLikeTrack(track.copy(isLiked = prev))
                    }
                },
            ) {
                Icon(
                    imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "علاقه‌مندی",
                    tint = if (isLiked) accent else colorScheme.onSurfaceVariant,
                )
            }
            val hasLyrics = currentLyrics?.lines?.isNotEmpty() == true
            IconButton(
                onClick = { overlay = if (overlay == LockOverlay.LYRICS) LockOverlay.NONE else LockOverlay.LYRICS },
                enabled = hasLyrics,
            ) {
                Icon(
                    Icons.Rounded.Lyrics,
                    contentDescription = if (hasLyrics) "متن آهنگ" else "متن این آهنگ در دسترس نیست",
                    tint = when {
                        !hasLyrics -> colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                        overlay == LockOverlay.LYRICS -> accent
                        else -> colorScheme.onSurfaceVariant
                    },
                )
            }
            IconButton(onClick = { controller.cycleRepeatMode() }) {
                Icon(
                    imageVector = if (state.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    contentDescription = "تکرار",
                    tint = if (state.repeatMode != RepeatMode.OFF) accent else colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
