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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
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
import ir.muse.app.core.designsystem.TextMuted
import ir.muse.app.core.designsystem.formatDuration
import ir.muse.app.data.music.LrcParser
import ir.muse.app.domain.model.Lyrics
import ir.muse.app.playback.service.MusePlaybackService
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Minimal Samsung Music / One UI style Lock Screen Player.
 * Shows live clock & date, compact artwork, track metadata, synced lyrics preview
 * (tap to expand/collapse full lyrics), slim progress bar, and ONLY Previous / Play-Pause / Next.
 */
class LockScreenPlayerActivity : ComponentActivity() {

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

    if (track == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }

    val colorScheme = MaterialTheme.colorScheme
    val accent = rememberTrackAccentColor(track.coverUrl, colorScheme.primary)
    val onAccent = contrastOnColor(accent)
    var showFullLyrics by remember { mutableStateOf(false) }
    var lyrics by remember(track.id) { mutableStateOf<Lyrics?>(null) }

    var isDragging by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableFloatStateOf(0f) }
    val displayedProgress = if (isDragging) dragProgress else state.progress.coerceIn(0f, 1f)
    val displayedPositionMs = if (isDragging && state.durationMs > 0L) {
        (dragProgress * state.durationMs).toLong()
    } else {
        state.positionMs
    }

    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val dateFormat = remember { SimpleDateFormat("EEEE، d MMMM", Locale.getDefault()) }
    var clockText by remember { mutableStateOf(timeFormat.format(Date())) }
    var dateText by remember { mutableStateOf(dateFormat.format(Date())) }
    LaunchedEffect(Unit) {
        while (true) {
            val now = Date()
            clockText = timeFormat.format(now)
            dateText = dateFormat.format(now)
            delay(15_000L)
        }
    }

    LaunchedEffect(track.id) {
        lyrics = null
        showFullLyrics = false
        musicRepository.getLyrics(track.id).onSuccess { lyrics = it }
    }

    val currentLyrics = lyrics
    val hasLyrics = currentLyrics?.lines?.isNotEmpty() == true
    val liveIndex = remember(currentLyrics, state.positionMs) {
        val l = currentLyrics ?: return@remember -1
        if (l.lines.isEmpty() || !l.isSynced) return@remember -1
        LrcParser.activeLineIndex(l.lines, state.positionMs)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(Color(0xFF07090D))
                drawRect(
                    Brush.verticalGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.28f),
                            accent.copy(alpha = 0.10f),
                            Color(0xFF07090D).copy(alpha = 0.96f),
                            Color(0xFF07090D),
                        ),
                    ),
                )
            }
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Minimal top dismiss row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f)),
            ) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "بستن",
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        // Samsung One UI Lock Screen Clock + Date
        Text(
            text = clockText,
            style = MaterialTheme.typography.displayMedium.copy(
                fontSize = 54.sp,
                lineHeight = 58.sp,
                fontFeatureSettings = "tnum",
            ),
            color = Color.White,
            fontWeight = FontWeight.ExtraLight,
        )
        Text(
            text = dateText,
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.65f),
        )

        Spacer(Modifier.height(24.dp))

        // Main center area: Artwork + Title/Artist OR expanded synced Lyrics (tap to toggle)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            if (showFullLyrics && hasLyrics && currentLyrics != null) {
                val hasTimestamps = currentLyrics.isSynced
                val listState = rememberLazyListState()
                LaunchedEffect(liveIndex, hasTimestamps) {
                    if (hasTimestamps && liveIndex >= 0) {
                        listState.animateScrollToItem((liveIndex - 2).coerceAtLeast(0))
                    }
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable { showFullLyrics = false },
                    contentPadding = PaddingValues(vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(currentLyrics.lines, key = { idx, line -> "${idx}_${line.timeMs}" }) { idx, line ->
                        val isActive = hasTimestamps && idx == liveIndex
                        Text(
                            text = line.text,
                            style = LyricsLineStyle.copy(
                                fontSize = if (isActive) 20.sp else 16.sp,
                                textDirection = TextDirection.Content,
                                textAlign = TextAlign.Center,
                            ),
                            color = when {
                                !hasTimestamps -> Color.White.copy(alpha = 0.9f)
                                isActive -> accent
                                else -> TextMuted
                            },
                            fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = hasTimestamps) { controller.seekTo(line.timeMs) }
                                .padding(horizontal = 12.dp, vertical = 2.dp),
                        )
                    }
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    MuseArtworkImage(
                        url = track.coverUrl,
                        contentDescription = track.title,
                        modifier = Modifier
                            .size(216.dp)
                            .shadow(
                                elevation = 24.dp,
                                shape = RoundedCornerShape(28.dp),
                                ambientColor = accent.copy(alpha = 0.35f),
                                spotColor = accent.copy(alpha = 0.35f),
                            )
                            .clickable(enabled = hasLyrics) { showFullLyrics = true },
                        shape = RoundedCornerShape(28.dp),
                        iconSize = 56.dp,
                    )
                    Spacer(Modifier.height(20.dp))
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleLarge.copy(
                            textDirection = TextDirection.Content,
                            textAlign = TextAlign.Center,
                        ),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = track.artistName,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            textDirection = TextDirection.Content,
                            textAlign = TextAlign.Center,
                        ),
                        color = Color.White.copy(alpha = 0.65f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    )

                    Spacer(Modifier.height(18.dp))

                    // Live synced lyric line preview (tap to expand full lyrics)
                    val hasLiveLine = currentLyrics != null &&
                        currentLyrics.isSynced &&
                        liveIndex in currentLyrics.lines.indices
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clipToBounds()
                            .clickable(enabled = hasLyrics) { showFullLyrics = true }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            hasLiveLine -> {
                                val lines = currentLyrics!!.lines
                                val safeIndex = liveIndex.coerceIn(0, lines.lastIndex)
                                AnimatedContent(
                                    targetState = safeIndex,
                                    transitionSpec = {
                                        slideInVertically(tween(220, easing = FastOutSlowInEasing)) { it } togetherWith
                                            slideOutVertically(tween(220, easing = FastOutSlowInEasing)) { -it }
                                    },
                                    label = "lockLyricPreview",
                                ) { idx ->
                                    Text(
                                        text = lines.getOrNull(idx)?.text.orEmpty(),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            lineHeight = 22.sp,
                                            textDirection = TextDirection.Content,
                                            textAlign = TextAlign.Center,
                                        ),
                                        color = accent,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                            hasLyrics -> {
                                Text(
                                    text = "برای مشاهده متن آهنگ لمس کنید",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.50f),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Minimal One UI glass playback card: slim time bar + ONLY Previous / Play-Pause / Next
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(28.dp))
                .padding(horizontal = 18.dp, vertical = 14.dp),
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(30.dp)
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
                    val h = if (isDragging) 6.dp else 4.dp
                    Box(modifier = Modifier.fillMaxWidth().height(h).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)))
                    Box(modifier = Modifier.fillMaxWidth(displayedProgress).height(h).clip(CircleShape).background(accent))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        formatDuration(displayedPositionMs),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = Color.White.copy(alpha = 0.65f),
                    )
                    Text(
                        formatDuration(state.durationMs),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = Color.White.copy(alpha = 0.65f),
                    )
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = { controller.skipPrevious() },
                        modifier = Modifier.size(54.dp),
                    ) {
                        Icon(
                            Icons.Rounded.SkipPrevious,
                            contentDescription = "قبلی",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(accent)
                            .clickable { controller.togglePlayPause() },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (state.isBuffering) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                color = onAccent,
                                strokeWidth = 2.5.dp,
                            )
                        } else {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (state.isPlaying) "توقف" else "پخش",
                                tint = onAccent,
                                modifier = Modifier.size(32.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = { controller.skipNext() },
                        modifier = Modifier.size(54.dp),
                    ) {
                        Icon(
                            Icons.Rounded.SkipNext,
                            contentDescription = "بعدی",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Subtle unlock pill
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.08f))
                .clickable(onClick = onRequestUnlock)
                .padding(horizontal = 18.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                Icons.Rounded.LockOpen,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.78f),
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "باز کردن برنامه",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.85f),
            )
        }
    }
}
