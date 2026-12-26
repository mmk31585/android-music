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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowUp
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
import androidx.compose.ui.draw.alpha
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.muse.app.AppContainer
import ir.muse.app.MuseApplication
import ir.muse.app.core.designsystem.LyricsLineStyle
import ir.muse.app.core.designsystem.MuseArtworkImage
import ir.muse.app.core.designsystem.MuseTheme
import ir.muse.app.core.designsystem.TextMuted
import ir.muse.app.data.music.LrcParser
import ir.muse.app.domain.model.Lyrics
import ir.muse.app.playback.service.MusePlaybackService
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Samsung Music / One UI style Lock Screen Player.
 * - Live clock & date
 * - Large rounded artwork with ambient color glow
 * - Larger, readable line-by-line synced lyrics (tap to expand full lyrics)
 * - Clean transport pill with ONLY Previous / Play-Pause / Next (no progress bar)
 * - Swipe up anywhere (outside lyrics list) to dismiss keyguard / unlock the phone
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

    // Swipe-up drag to unlock phone / dismiss keyguard
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val animatedOffsetY by animateFloatAsState(
        targetValue = dragOffsetY,
        animationSpec = tween(durationMillis = if (dragOffsetY == 0f) 240 else 0),
        label = "lockSwipeOffset",
    )
    val dragProgress = ((-animatedOffsetY) / 260f).coerceIn(0f, 1f)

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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(Color(0xFF06080C))
                drawRect(
                    Brush.verticalGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.34f),
                            accent.copy(alpha = 0.14f),
                            Color(0xFF06080C).copy(alpha = 0.94f),
                            Color(0xFF06080C),
                        ),
                    ),
                )
            }
            .pointerInput(showFullLyrics) {
                if (showFullLyrics) return@pointerInput
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (dragOffsetY < -110f) {
                            onRequestUnlock()
                        } else {
                            dragOffsetY = 0f
                        }
                    },
                    onDragCancel = { dragOffsetY = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        val next = (dragOffsetY + dragAmount).coerceAtMost(0f)
                        dragOffsetY = next
                    },
                )
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .offset { IntOffset(0, animatedOffsetY.roundToInt()) }
                .alpha(1f - dragProgress * 0.45f)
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
                        .background(Color.White.copy(alpha = 0.10f)),
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "بستن",
                        tint = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // One UI Lock Screen Clock + Date
            Text(
                text = clockText,
                style = MaterialTheme.typography.displayMedium.copy(
                    fontSize = 58.sp,
                    lineHeight = 62.sp,
                    fontFeatureSettings = "tnum",
                ),
                color = Color.White,
                fontWeight = FontWeight.ExtraLight,
            )
            Text(
                text = dateText,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.70f),
            )

            Spacer(Modifier.height(22.dp))

            // Main center area: Large Artwork + Title/Artist + Readable Lyrics OR Full Lyrics
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                if (showFullLyrics && currentLyrics != null && currentLyrics.lines.isNotEmpty()) {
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
                        contentPadding = PaddingValues(vertical = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        itemsIndexed(currentLyrics.lines, key = { idx, line -> "${idx}_${line.timeMs}" }) { idx, line ->
                            val isActive = hasTimestamps && idx == liveIndex
                            Text(
                                text = line.text,
                                style = LyricsLineStyle.copy(
                                    fontSize = if (isActive) 24.sp else 18.sp,
                                    lineHeight = if (isActive) 38.sp else 30.sp,
                                    textDirection = TextDirection.Content,
                                    textAlign = TextAlign.Center,
                                ),
                                color = when {
                                    !hasTimestamps -> Color.White.copy(alpha = 0.92f)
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
                                .size(248.dp)
                                .shadow(
                                    elevation = 28.dp,
                                    shape = RoundedCornerShape(32.dp),
                                    ambientColor = accent.copy(alpha = 0.42f),
                                    spotColor = accent.copy(alpha = 0.42f),
                                )
                                .clickable(enabled = hasLyrics) { showFullLyrics = true },
                            shape = RoundedCornerShape(32.dp),
                            iconSize = 64.dp,
                        )
                        Spacer(Modifier.height(22.dp))
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                textDirection = TextDirection.Content,
                                textAlign = TextAlign.Center,
                            ),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = track.artistName,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                textDirection = TextDirection.Content,
                                textAlign = TextAlign.Center,
                            ),
                            color = Color.White.copy(alpha = 0.68f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp),
                        )

                        Spacer(Modifier.height(20.dp))

                        // Larger, readable line-by-line synced lyrics preview (tap to expand full lyrics)
                        val hasLiveLine = currentLyrics != null &&
                            currentLyrics.isSynced &&
                            liveIndex in currentLyrics.lines.indices
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(88.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .clipToBounds()
                                .clickable(enabled = hasLyrics) { showFullLyrics = true }
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            when {
                                hasLiveLine -> {
                                    val lines = currentLyrics.lines
                                    val safeIndex = liveIndex.coerceIn(0, lines.lastIndex)
                                    val prevText = lines.getOrNull(safeIndex - 1)?.text
                                    val activeText = lines.getOrNull(safeIndex)?.text.orEmpty()
                                    val nextText = lines.getOrNull(safeIndex + 1)?.text
                                    AnimatedContent(
                                        targetState = safeIndex,
                                        transitionSpec = {
                                            (fadeIn(tween(220)) + slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 2 }) togetherWith
                                                (fadeOut(tween(180)) + slideOutVertically(tween(220, easing = FastOutSlowInEasing)) { -it / 2 })
                                        },
                                        label = "lockLyricPreview",
                                    ) { _ ->
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            if (!prevText.isNullOrBlank()) {
                                                Text(
                                                    text = prevText,
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontSize = 13.sp,
                                                        textDirection = TextDirection.Content,
                                                        textAlign = TextAlign.Center,
                                                    ),
                                                    color = Color.White.copy(alpha = 0.36f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            Text(
                                                text = activeText,
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontSize = 21.sp,
                                                    lineHeight = 30.sp,
                                                    textDirection = TextDirection.Content,
                                                    textAlign = TextAlign.Center,
                                                ),
                                                color = accent,
                                                fontWeight = FontWeight.ExtraBold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                            if (!nextText.isNullOrBlank()) {
                                                Text(
                                                    text = nextText,
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontSize = 13.sp,
                                                        textDirection = TextDirection.Content,
                                                        textAlign = TextAlign.Center,
                                                    ),
                                                    color = Color.White.copy(alpha = 0.42f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                                hasLyrics -> {
                                    Text(
                                        text = "برای مشاهده متن آهنگ لمس کنید",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White.copy(alpha = 0.58f),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Clean One UI glass transport pill: ONLY Previous / Play-Pause / Next (no progress bar)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(32.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(32.dp))
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = { controller.skipPrevious() },
                            modifier = Modifier.size(58.dp),
                        ) {
                            Icon(
                                Icons.Rounded.SkipPrevious,
                                contentDescription = "قبلی",
                                tint = Color.White,
                                modifier = Modifier.size(36.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(70.dp)
                                .clip(CircleShape)
                                .background(accent)
                                .clickable { controller.togglePlayPause() },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (state.isBuffering) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(26.dp),
                                    color = onAccent,
                                    strokeWidth = 2.5.dp,
                                )
                            } else {
                                Icon(
                                    imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (state.isPlaying) "توقف" else "پخش",
                                    tint = onAccent,
                                    modifier = Modifier.size(36.dp),
                                )
                            }
                        }
                        IconButton(
                            onClick = { controller.skipNext() },
                            modifier = Modifier.size(58.dp),
                        ) {
                            Icon(
                                Icons.Rounded.SkipNext,
                                contentDescription = "بعدی",
                                tint = Color.White,
                                modifier = Modifier.size(36.dp),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Swipe-up unlock cue (also tappable)
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(onClick = onRequestUnlock)
                    .padding(horizontal = 24.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    Icons.Rounded.KeyboardArrowUp,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "برای باز کردن قفل به بالا بکشید",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.65f),
                )
            }
        }
    }
}
