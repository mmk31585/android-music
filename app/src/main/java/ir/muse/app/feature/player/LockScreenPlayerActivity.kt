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
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowUp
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
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.window.Dialog
import ir.muse.app.AppContainer
import ir.muse.app.MuseApplication
import ir.muse.app.core.designsystem.lyricsStyleFor
import ir.muse.app.core.designsystem.MuseArtworkImage
import ir.muse.app.core.designsystem.MuseTheme
import ir.muse.app.core.designsystem.TextMuted
import ir.muse.app.data.music.LrcParser
import ir.muse.app.domain.model.Lyrics
import ir.muse.app.domain.model.Playlist
import ir.muse.app.domain.model.RepeatMode
import ir.muse.app.domain.model.ShuffleMode
import ir.muse.app.playback.service.MusePlaybackService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
            val accentName by container.userPreferences.accentColor.collectAsState(initial = "turquoise")
            MuseTheme(isRtl = isRtl, accentName = accentName) {
                LockScreenPlayerScreen(
                    container = container,
                    onClose = { finish() },
                    onRequestUnlock = {
                        val keyguard = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && keyguard != null) {
                            keyguard.requestDismissKeyguard(
                                this,
                                object : KeyguardManager.KeyguardDismissCallback() {
                                    override fun onDismissSucceeded() {
                                        finish()
                                    }

                                    override fun onDismissCancelled() {
                                        finish()
                                    }

                                    override fun onDismissError() {
                                        finish()
                                    }
                                },
                            )
                        } else {
                            finish()
                        }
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
    val scope = rememberCoroutineScope()
    val likedIds by musicRepository.likedTrackIds.collectAsState()
    val isLiked = likedIds.contains(track.id)
    var showFullLyrics by remember { mutableStateOf(false) }
    var lyrics by remember(track.id) { mutableStateOf<Lyrics?>(null) }
    var showPlaylistPicker by remember { mutableStateOf(false) }
    var showQueueDialog by remember { mutableStateOf(false) }
    var playlists by remember { mutableStateOf<List<Playlist>>(emptyList()) }
    var isLoadingPlaylists by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(statusMessage) {
        if (statusMessage != null) {
            delay(2_200L)
            statusMessage = null
        }
    }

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
            // Minimal top action row: Like + Add to Playlist on one side, Close on the other
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = {
                            scope.launch {
                                val result = musicRepository.toggleLikeTrack(track)
                                result.onSuccess { liked ->
                                    statusMessage = if (liked) "به علاقه‌مندی‌ها اضافه شد" else "از علاقه‌مندی‌ها حذف شد"
                                }.onFailure {
                                    statusMessage = "خطا در ثبت لایک"
                                }
                            }
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.10f)),
                    ) {
                        Icon(
                            imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = if (isLiked) "حذف از علاقه‌مندی‌ها" else "افزودن به علاقه‌مندی‌ها",
                            tint = if (isLiked) accent else Color.White.copy(alpha = 0.88f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = { showQueueDialog = true },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.10f)),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = "صف پخش",
                            tint = Color.White.copy(alpha = 0.88f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            showPlaylistPicker = true
                            isLoadingPlaylists = true
                            scope.launch {
                                musicRepository.getMyPlaylists()
                                    .onSuccess { playlists = it }
                                    .onFailure { statusMessage = "دریافت پلی‌لیست‌ها ناموفق بود" }
                                isLoadingPlaylists = false
                            }
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.10f)),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            contentDescription = "افزودن به پلی‌لیست",
                            tint = Color.White.copy(alpha = 0.88f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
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

            val outputRoute = rememberAudioOutputRoute()
            AudioOutputBadge(
                route = outputRoute,
                accent = accent,
                modifier = Modifier.padding(top = 6.dp),
            )

            // One UI Lock Screen Clock + Date
            Text(
                text = clockText,
                style = MaterialTheme.typography.displayMedium.copy(
                    fontSize = 46.sp,
                    lineHeight = 50.sp,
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

            Spacer(Modifier.height(14.dp))

            // Main center area: Large Artwork + Title/Artist + Readable Lyrics OR Full Lyrics
            AnimatedContent(
                targetState = showFullLyrics && currentLyrics != null && currentLyrics.lines.isNotEmpty(),
                transitionSpec = {
                    (fadeIn(tween(260, easing = FastOutSlowInEasing)) +
                        scaleIn(initialScale = 0.96f, animationSpec = tween(260, easing = FastOutSlowInEasing))) togetherWith
                        (fadeOut(tween(180, easing = FastOutSlowInEasing)) +
                            scaleOut(targetScale = 0.96f, animationSpec = tween(180, easing = FastOutSlowInEasing)))
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
                label = "lockLyricsMode",
            ) { isFullLyricsMode ->
                if (isFullLyricsMode && currentLyrics != null && currentLyrics.lines.isNotEmpty()) {
                    val hasTimestamps = currentLyrics.isSynced
                    val listState = rememberLazyListState()
                    LaunchedEffect(liveIndex, hasTimestamps) {
                        if (hasTimestamps && liveIndex >= 0) {
                            listState.animateScrollToItem((liveIndex - 2).coerceAtLeast(0))
                        }
                    }
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                                    .clickable { showFullLyrics = false }
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "بازگشت به کاور",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "بازگشت به کاور",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clickable { showFullLyrics = false },
                            contentPadding = PaddingValues(vertical = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp),
                        ) {
                        itemsIndexed(currentLyrics.lines, key = { idx, line -> "${idx}_${line.timeMs}" }) { idx, line ->
                            val isActive = hasTimestamps && idx == liveIndex
                            val distance = if (hasTimestamps && liveIndex >= 0) kotlin.math.abs(idx - liveIndex) else 0
                            // GPU-only scale & alpha animations prevent text relayout jank when lines change.
                            val lineScale by animateFloatAsState(
                                targetValue = when {
                                    !hasTimestamps -> 1f
                                    isActive -> 1.08f
                                    else -> 0.94f
                                },
                                animationSpec = tween(280, easing = FastOutSlowInEasing),
                                label = "lockLineScale",
                            )
                            val lineAlpha by animateFloatAsState(
                                targetValue = when {
                                    !hasTimestamps -> 0.92f
                                    isActive -> 1f
                                    distance == 1 -> 0.56f
                                    else -> 0.30f
                                },
                                animationSpec = tween(280, easing = FastOutSlowInEasing),
                                label = "lockLineAlpha",
                            )
                            val lineColor by animateColorAsState(
                                targetValue = when {
                                    !hasTimestamps -> Color.White.copy(alpha = 0.92f)
                                    isActive -> accent
                                    else -> Color.White
                                },
                                animationSpec = tween(260, easing = FastOutSlowInEasing),
                                label = "lockLineColor",
                            )
                            Text(
                                text = line.text,
                                style = lyricsStyleFor(line.text).copy(
                                    fontSize = 24.sp,
                                    lineHeight = 38.sp,
                                    textDirection = TextDirection.Content,
                                    textAlign = TextAlign.Center,
                                ),
                                color = lineColor,
                                fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        scaleX = lineScale
                                        scaleY = lineScale
                                        alpha = lineAlpha
                                    }
                                    .clickable(enabled = hasTimestamps) { controller.seekTo(line.timeMs) }
                                    .padding(horizontal = 18.dp, vertical = 2.dp),
                            )
                        }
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
                                .size(296.dp)
                                .shadow(
                                    elevation = 32.dp,
                                    shape = RoundedCornerShape(36.dp),
                                    ambientColor = accent.copy(alpha = 0.45f),
                                    spotColor = accent.copy(alpha = 0.45f),
                                )
                                .clickable(enabled = hasLyrics) { showFullLyrics = true },
                            shape = RoundedCornerShape(36.dp),
                            iconSize = 72.dp,
                        )
                        Spacer(Modifier.height(16.dp))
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

                        Spacer(Modifier.height(16.dp))

                        // Larger, readable line-by-line synced lyrics preview (tap to expand full lyrics)
                        val hasLiveLine = currentLyrics != null &&
                            currentLyrics.isSynced &&
                            liveIndex in currentLyrics.lines.indices
                        val lyricEase = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(126.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .clipToBounds()
                                .clickable(enabled = hasLyrics) { showFullLyrics = true }
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            when {
                                hasLiveLine -> {
                                    val lines = currentLyrics.lines
                                    val safeIndex = liveIndex.coerceIn(0, lines.lastIndex)
                                    AnimatedContent(
                                        targetState = safeIndex,
                                        transitionSpec = {
                                            val forward = targetState >= initialState
                                            val enterOffset: (Int) -> Int = { h -> if (forward) h / 3 else -h / 3 }
                                            val exitOffset: (Int) -> Int = { h -> if (forward) -h / 3 else h / 3 }
                                            (fadeIn(tween(320, easing = lyricEase)) +
                                                slideInVertically(tween(380, easing = lyricEase), enterOffset)) togetherWith
                                                (fadeOut(tween(220, easing = lyricEase)) +
                                                    slideOutVertically(tween(300, easing = lyricEase), exitOffset)) using
                                                SizeTransform(clip = false)
                                        },
                                        label = "lockLyricPreview",
                                    ) { animatedIdx ->
                                        // Use animatedIdx (NOT outer safeIndex) so exiting & entering lines
                                        // display their own true text during the transition.
                                        val prevText = lines.getOrNull(animatedIdx - 1)?.text.orEmpty()
                                        val activeText = lines.getOrNull(animatedIdx)?.text.orEmpty()
                                        val nextText = lines.getOrNull(animatedIdx + 1)?.text.orEmpty()
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text(
                                                text = prevText.ifBlank { " " },
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontSize = 15.sp,
                                                    lineHeight = 22.sp,
                                                    textDirection = TextDirection.Content,
                                                    textAlign = TextAlign.Center,
                                                ),
                                                color = Color.White.copy(alpha = if (prevText.isBlank()) 0f else 0.44f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                            Text(
                                                text = activeText,
                                                style = lyricsStyleFor(activeText).copy(
                                                    fontSize = 25.sp,
                                                    lineHeight = 36.sp,
                                                    textDirection = TextDirection.Content,
                                                    textAlign = TextAlign.Center,
                                                ),
                                                color = accent,
                                                fontWeight = FontWeight.ExtraBold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                            Text(
                                                text = nextText.ifBlank { " " },
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontSize = 15.sp,
                                                    lineHeight = 22.sp,
                                                    textDirection = TextDirection.Content,
                                                    textAlign = TextAlign.Center,
                                                ),
                                                color = Color.White.copy(alpha = if (nextText.isBlank()) 0f else 0.52f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.fillMaxWidth(),
                                            )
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

            if (statusMessage != null) {
                Text(
                    text = statusMessage.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }

            // One UI glass transport pill: Like / Previous / Play-Pause / Next / Add to Playlist
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(32.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(32.dp))
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = {
                                controller.toggleShuffle()
                                val nextIdx = (ShuffleMode.entries.indexOf(state.shuffleMode) + 1) % ShuffleMode.entries.size
                                statusMessage = when (ShuffleMode.entries[nextIdx]) {
                                    ShuffleMode.OFF -> "پخش تصادفی خاموش"
                                    ShuffleMode.QUEUE -> "پخش تصادفی صف"
                                    ShuffleMode.CATALOG -> "پخش تصادفی کاتالوگ"
                                    ShuffleMode.SIMILAR -> "پخش تصادفی مشابه"
                                }
                            },
                            modifier = Modifier.size(48.dp),
                        ) {
                            ShuffleModeIcon(
                                mode = state.shuffleMode,
                                tint = if (state.shuffleMode != ShuffleMode.OFF) accent else Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        IconButton(
                            onClick = { controller.skipPrevious() },
                            modifier = Modifier.size(52.dp),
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
                                .size(68.dp)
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
                            modifier = Modifier.size(52.dp),
                        ) {
                            Icon(
                                Icons.Rounded.SkipNext,
                                contentDescription = "بعدی",
                                tint = Color.White,
                                modifier = Modifier.size(34.dp),
                            )
                        }
                        IconButton(
                            onClick = {
                                controller.cycleRepeatMode()
                                statusMessage = when (state.repeatMode) {
                                    RepeatMode.OFF -> "تکرار همه"
                                    RepeatMode.ALL -> "تکرار یک آهنگ"
                                    RepeatMode.ONE -> "تکرار خاموش"
                                }
                            },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = if (state.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                contentDescription = "تکرار",
                                tint = if (state.repeatMode != RepeatMode.OFF) accent else Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
            }

            if (showQueueDialog) {
                Dialog(onDismissRequest = { showQueueDialog = false }) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color(0xFF141922))
                            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(24.dp))
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "صف پخش (${state.queue.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                            )
                            TextButton(onClick = { showQueueDialog = false }) {
                                Text("بستن", color = Color.White.copy(alpha = 0.72f))
                            }
                        }
                        if (state.queue.isEmpty()) {
                            Text(
                                text = "صف پخش خالی است.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.65f),
                                modifier = Modifier.padding(vertical = 12.dp),
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(300.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                itemsIndexed(
                                    items = state.queue,
                                    key = { idx, item -> "lock_q_${idx}_${item.id}" },
                                ) { idx, qTrack ->
                                    val isCurrent = idx == state.currentIndex
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(
                                                if (isCurrent) accent.copy(alpha = 0.18f)
                                                else Color.White.copy(alpha = 0.06f),
                                            )
                                            .clickable {
                                                controller.playFromQueueIndex(idx)
                                                showQueueDialog = false
                                            }
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        MuseArtworkImage(
                                            url = qTrack.coverUrl,
                                            contentDescription = qTrack.title,
                                            modifier = Modifier.size(40.dp),
                                            shape = RoundedCornerShape(10.dp),
                                            iconSize = 18.dp,
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = qTrack.title,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = if (isCurrent) accent else Color.White,
                                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = qTrack.artistName,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White.copy(alpha = 0.62f),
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
            }

            if (showPlaylistPicker) {
                Dialog(onDismissRequest = { showPlaylistPicker = false }) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color(0xFF141922))
                            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(24.dp))
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "افزودن به پلی‌لیست",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                        when {
                            isLoadingPlaylists -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 20.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(24.dp),
                                        color = accent,
                                        strokeWidth = 2.dp,
                                    )
                                }
                            }
                            playlists.isEmpty() -> {
                                Text(
                                    text = "پلی‌لیستی پیدا نشد.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.65f),
                                    modifier = Modifier.padding(vertical = 12.dp),
                                )
                            }
                            else -> {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(220.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    itemsIndexed(playlists, key = { _, pl -> pl.id }) { _, pl ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(Color.White.copy(alpha = 0.06f))
                                                .clickable {
                                                    showPlaylistPicker = false
                                                    scope.launch {
                                                        musicRepository.addTrackToPlaylist(pl.id, track.id)
                                                            .onSuccess {
                                                                statusMessage = "به «${pl.name}» اضافه شد"
                                                            }
                                                            .onFailure {
                                                                statusMessage = "افزودن به پلی‌لیست ناموفق بود"
                                                            }
                                                    }
                                                }
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = pl.name,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = Color.White,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = "${pl.trackCount} آهنگ",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color.White.copy(alpha = 0.55f),
                                                )
                                            }
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = null,
                                                tint = accent.copy(alpha = 0.7f),
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            TextButton(onClick = { showPlaylistPicker = false }) {
                                Text("بستن", color = Color.White.copy(alpha = 0.75f))
                            }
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
