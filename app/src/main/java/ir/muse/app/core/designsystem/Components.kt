package ir.muse.app.core.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ir.muse.app.R
import ir.muse.app.data.music.MusicRepository
import ir.muse.app.data.music.OfflineTrackStore
import ir.muse.app.data.music.formatCachedBytes
import ir.muse.app.domain.model.Playlist
import ir.muse.app.domain.model.Track
import ir.muse.app.domain.model.avatarInitials

@Composable
fun MuseBrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    cornerRadius: Dp = 18.dp,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                shape = RoundedCornerShape(cornerRadius),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_muse_logo),
            contentDescription = "MUSE",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * Produces a stable cache key for cover/avatar URLs by stripping only volatile AWS SigV4
 * query parameters (`X-Amz-*`) so rotating presigned URLs reuse the exact same Coil
 * memory and disk cache entries. Google avatar URLs (`googleusercontent.com`, e.g. `=s96-c`
 * or `?sz=96`) and all non-AWS query parameters are always preserved verbatim.
 */
fun stableCoverCacheKey(rawUrl: String): String {
    val trimmed = rawUrl.trim()
    if (trimmed.contains("googleusercontent.com", ignoreCase = true)) {
        return trimmed
    }
    val qIdx = trimmed.indexOf('?')
    if (qIdx == -1) return trimmed
    val query = trimmed.substring(qIdx + 1)
    val hasAwsSig = query.contains("X-Amz-Signature", ignoreCase = true) ||
        query.contains("X-Amz-Algorithm", ignoreCase = true) ||
        query.contains("X-Amz-Credential", ignoreCase = true) ||
        query.contains("X-Amz-Date", ignoreCase = true) ||
        query.contains("X-Amz-Expires", ignoreCase = true) ||
        query.contains("X-Amz-Security-Token", ignoreCase = true) ||
        query.contains("X-Amz-SignedHeaders", ignoreCase = true)
    if (!hasAwsSig) return trimmed

    val hashIdx = query.indexOf('#')
    val queryPart = if (hashIdx >= 0) query.substring(0, hashIdx) else query
    val fragment = if (hashIdx >= 0) query.substring(hashIdx) else ""
    val kept = queryPart.split('&').filter { param ->
        val key = param.substringBefore('=').trim()
        key.isNotEmpty() && !key.startsWith("X-Amz-", ignoreCase = true)
    }
    val base = trimmed.substring(0, qIdx)
    return if (kept.isEmpty()) "$base$fragment" else "$base?${kept.joinToString("&")}$fragment"
}

/**
 * Circular user avatar using Coil with memory/disk caching, bounded retry,
 * and clean initials fallback when the URL is blank or fails to load.
 */
@Composable
fun MuseAvatarImage(
    url: String?,
    displayName: String?,
    username: String? = null,
    contentDescription: String?,
    modifier: Modifier = Modifier,
) {
    val cleanUrl = url?.trim()?.takeIf { it.isNotEmpty() }
    val initials = remember(displayName, username) { avatarInitials(displayName, username) }
    var retryCount by remember(cleanUrl) { mutableIntStateOf(0) }
    var hasFailed by remember(cleanUrl) { mutableStateOf(false) }

    LaunchedEffect(cleanUrl, hasFailed, retryCount) {
        if (cleanUrl != null && hasFailed && retryCount < 2) {
            delay(if (retryCount == 0) 600L else 1400L)
            hasFailed = false
            retryCount++
        }
    }

    val colorScheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        colorScheme.primary.copy(alpha = 0.28f),
                        colorScheme.surfaceContainerHigh,
                    ),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (cleanUrl == null || (hasFailed && retryCount >= 2)) {
            Text(
                text = initials,
                style = MaterialTheme.typography.titleSmall,
                color = colorScheme.onSurface,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
            )
        } else {
            val context = LocalContext.current
            val cacheKey = remember(cleanUrl) { stableCoverCacheKey(cleanUrl) }
            val request = remember(cleanUrl, cacheKey, retryCount, context) {
                ImageRequest.Builder(context)
                    .data(cleanUrl)
                    .memoryCacheKey(if (retryCount > 0) "${cacheKey}_r$retryCount" else cacheKey)
                    .diskCacheKey(cacheKey)
                    .memoryCachePolicy(if (retryCount > 0) CachePolicy.DISABLED else CachePolicy.ENABLED)
                    .diskCachePolicy(if (retryCount > 0) CachePolicy.DISABLED else CachePolicy.ENABLED)
                    .crossfade(200)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                onSuccess = { hasFailed = false },
                onError = { hasFailed = true },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * Displays a playlist's explicit cover URL, or a 2x2 mosaic of up to 4 distinct
 * track covers when `coverUrl` is blank, falling back gracefully to a single cover.
 */
@Composable
fun MusePlaylistCover(
    coverUrl: String?,
    tracks: List<Track>,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    iconSize: Dp = 28.dp,
) {
    val explicit = coverUrl?.trim()?.takeIf { it.isNotEmpty() }
    val mosaicCovers = remember(explicit, tracks) {
        if (explicit != null) emptyList()
        else tracks.mapNotNull { it.coverUrl?.trim()?.takeIf { u -> u.isNotEmpty() } }.distinct().take(4)
    }
    if (explicit != null || mosaicCovers.size < 2) {
        MuseArtworkImage(
            url = explicit ?: mosaicCovers.firstOrNull(),
            contentDescription = contentDescription,
            modifier = modifier,
            shape = shape,
            iconSize = iconSize,
        )
    } else {
        val slots = remember(mosaicCovers) {
            listOf(
                mosaicCovers[0],
                mosaicCovers.getOrElse(1) { mosaicCovers[0] },
                mosaicCovers.getOrElse(2) { mosaicCovers[1] },
                mosaicCovers.getOrElse(3) { mosaicCovers[0] },
            )
        }
        Column(
            modifier = modifier
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                MuseArtworkImage(
                    url = slots[0],
                    contentDescription = null,
                    modifier = Modifier.weight(1f).fillMaxSize(),
                    shape = RoundedCornerShape(0.dp),
                    iconSize = 14.dp,
                )
                MuseArtworkImage(
                    url = slots[1],
                    contentDescription = null,
                    modifier = Modifier.weight(1f).fillMaxSize(),
                    shape = RoundedCornerShape(0.dp),
                    iconSize = 14.dp,
                )
            }
            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                MuseArtworkImage(
                    url = slots[2],
                    contentDescription = null,
                    modifier = Modifier.weight(1f).fillMaxSize(),
                    shape = RoundedCornerShape(0.dp),
                    iconSize = 14.dp,
                )
                MuseArtworkImage(
                    url = slots[3],
                    contentDescription = null,
                    modifier = Modifier.weight(1f).fillMaxSize(),
                    shape = RoundedCornerShape(0.dp),
                    iconSize = 14.dp,
                )
            }
        }
    }
}

/**
 * Reusable dialog to add any track to one of the user's playlists.
 */
@Composable
fun MuseAddToPlaylistDialog(
    track: Track,
    musicRepository: MusicRepository,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val colorScheme = MaterialTheme.colorScheme
    var playlists by remember { mutableStateOf<List<Playlist>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var message by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(track.id) {
        loading = true
        message = null
        musicRepository.getMyPlaylists()
            .onSuccess { playlists = it }
            .onFailure { message = it.message ?: "خطا در دریافت پلی‌لیست‌ها" }
        loading = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colorScheme.surfaceContainerHigh,
        title = { Text("افزودن به پلی‌لیست", color = colorScheme.onSurface) },
        text = {
            when {
                loading -> {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            color = colorScheme.primary,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
                playlists.isEmpty() -> {
                    Text(
                        text = message ?: "هنوز پلی‌لیستی نداری. از کتابخانه یک پلی‌لیست بساز.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
                else -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        message?.takeIf { it.isNotBlank() }?.let { msg ->
                            Text(msg, style = MaterialTheme.typography.labelSmall, color = colorScheme.primary)
                        }
                        playlists.forEach { pl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable {
                                        if (track.id.isBlank()) {
                                            message = "شناسه آهنگ نامعتبر است."
                                            return@clickable
                                        }
                                        scope.launch {
                                            musicRepository.addTrackToPlaylist(pl.id, track.id)
                                                .onSuccess { onDismiss() }
                                                .onFailure { message = it.message ?: "خطا در افزودن به پلی‌لیست" }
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
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("بستن", color = colorScheme.onSurfaceVariant)
            }
        },
    )
}

@Composable
fun MuseArtworkImage(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    iconSize: Dp = 24.dp,
    fallbackIcon: ImageVector = Icons.Rounded.MusicNote,
    fallbackUrl: String? = null,
    fallbackLabel: String? = null,
) {
    val candidates = remember(url, fallbackUrl) {
        buildList {
            url?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
            fallbackUrl?.trim()?.takeIf { it.isNotEmpty() && !contains(it) }?.let { add(it) }
        }
    }
    var candidateIdx by remember(candidates) { mutableIntStateOf(0) }
    val activeUrl = candidates.getOrNull(candidateIdx)
    val maxRetriesPerCandidate = if (candidates.size > 1 && candidateIdx < candidates.lastIndex) 0 else 1
    var retryCount by remember(activeUrl) { mutableIntStateOf(0) }
    var isLoading by remember(activeUrl) { mutableStateOf(false) }
    var hasSucceeded by remember(activeUrl) { mutableStateOf(false) }
    var hasFailed by remember(activeUrl) { mutableStateOf(false) }

    // Safety cap: never leave shimmer stuck indefinitely on missed Coil callbacks.
    LaunchedEffect(activeUrl, isLoading) {
        if (isLoading) {
            delay(4000L)
            if (isLoading) isLoading = false
        }
    }

    // Automatic bounded retry, then switch seamlessly to fallbackUrl (e.g. /player/tracks/{id}/cover).
    LaunchedEffect(activeUrl, hasFailed, retryCount, candidateIdx, candidates) {
        if (activeUrl != null && hasFailed) {
            if (retryCount < maxRetriesPerCandidate) {
                delay(650L)
                hasFailed = false
                retryCount++
            } else if (candidateIdx < candidates.lastIndex) {
                hasFailed = false
                isLoading = false
                hasSucceeded = false
                candidateIdx++
            }
        }
    }

    val colorScheme = MaterialTheme.colorScheme
    val exhausted = activeUrl == null ||
        (hasFailed && retryCount >= maxRetriesPerCandidate && candidateIdx >= candidates.lastIndex)
    val monogram = remember(fallbackLabel) {
        fallbackLabel?.trim()?.takeIf { it.isNotEmpty() }?.first()?.uppercaseChar()?.toString()
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        colorScheme.primary.copy(alpha = 0.14f),
                        colorScheme.surfaceContainerHigh,
                    ),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (activeUrl == null || exhausted) {
            if (monogram != null && fallbackIcon == Icons.Rounded.Person) {
                Text(
                    text = monogram,
                    style = MaterialTheme.typography.titleMedium,
                    color = colorScheme.onSurface.copy(alpha = 0.85f),
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                )
            } else {
                Icon(
                    imageVector = fallbackIcon,
                    contentDescription = null,
                    tint = colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    modifier = Modifier.size(iconSize),
                )
            }
        } else {
            val context = LocalContext.current
            val cacheKey = remember(activeUrl) { stableCoverCacheKey(activeUrl) }
            val request = remember(activeUrl, cacheKey, retryCount, context) {
                ImageRequest.Builder(context)
                    .data(activeUrl)
                    .memoryCacheKey(cacheKey)
                    .diskCacheKey(cacheKey)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .crossfade(220)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                onLoading = {
                    if (!hasSucceeded) isLoading = true
                    hasFailed = false
                },
                onSuccess = {
                    isLoading = false
                    hasSucceeded = true
                    hasFailed = false
                },
                onError = {
                    isLoading = false
                    hasFailed = true
                },
                modifier = Modifier.fillMaxSize(),
            )
            AnimatedVisibility(
                visible = isLoading && !hasSucceeded && !hasFailed,
                enter = fadeIn(tween(120)),
                exit = fadeOut(tween(180)),
            ) {
                MuseShimmerBox(
                    modifier = Modifier.fillMaxSize(),
                    shape = shape,
                )
            }
        }
    }
}

@Composable
fun MuseShimmerBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val translateState = transition.animateFloat(
        initialValue = 0f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmerTranslate",
    )
    val shimmerBase = MaterialTheme.colorScheme.surfaceContainer
    val shimmerHighlight = MaterialTheme.colorScheme.surfaceContainerHigh
    Box(
        modifier = modifier
            .clip(shape)
            .drawBehind {
                val tx = translateState.value
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(shimmerBase, shimmerHighlight, shimmerBase),
                        start = Offset(tx - 300f, 0f),
                        end = Offset(tx, 200f),
                    ),
                )
            },
    )
}

@Composable
fun MuseSectionHeader(
    title: String,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (actionLabel != null && onActionClick != null) {
            TextButton(onClick = onActionClick) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
fun MuseTrackCard(
    track: Track,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 148.dp,
) {
    Column(
        modifier = modifier
            .width(width)
            .bounceClick(pressedScale = 0.95f)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(4.dp),
    ) {
        Box {
            MuseArtworkImage(
                url = track.coverUrl,
                contentDescription = track.title,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
                shape = RoundedCornerShape(20.dp),
                iconSize = 36.dp,
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .size(34.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "پخش",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = track.title,
            style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content),
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = track.artistName,
            style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
            color = TextTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun MuseTrackRow(
    track: Track,
    isActive: Boolean = false,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
    isLiked: Boolean = false,
    onToggleLike: (() -> Unit)? = null,
    onMoreClick: (() -> Unit)? = null,
    subtitleBadge: String? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .bounceClick(pressedScale = 0.978f)
            .clip(RoundedCornerShape(18.dp))
            .background(if (isActive) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(52.dp), contentAlignment = Alignment.Center) {
            MuseArtworkImage(
                url = track.coverUrl,
                contentDescription = track.title,
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(14.dp),
            )
            if (isActive) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.Black.copy(alpha = 0.52f)),
                    contentAlignment = Alignment.Center,
                ) {
                    MuseEqualizerIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content),
                color = if (isActive) MaterialTheme.colorScheme.primary else TextPrimary,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = track.artistName,
                    style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                    color = TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (!subtitleBadge.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = subtitleBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        if (onToggleLike != null) {
            IconButton(
                onClick = onToggleLike,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = if (isLiked) "حذف از علاقه‌مندی‌ها" else "افزودن به علاقه‌مندی‌ها",
                    tint = if (isLiked) MaterialTheme.colorScheme.primary else TextTertiary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        if (trailing != null) {
            trailing()
        } else if (track.durationSeconds > 0 && onMoreClick == null) {
            Text(
                text = formatDuration(track.durationSeconds * 1000L),
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiary,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
        if (onMoreClick != null) {
            IconButton(
                onClick = onMoreClick,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "گزینه‌های بیشتر",
                    tint = TextTertiary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun MuseEqualizerIndicator(color: Color) {
    val transition = rememberInfiniteTransition(label = "eq")
    val bar1 by transition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse),
        label = "b1",
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.9f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(360, easing = LinearEasing), RepeatMode.Reverse),
        label = "b2",
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.4f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(480, easing = LinearEasing), RepeatMode.Reverse),
        label = "b3",
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.height(16.dp),
    ) {
        listOf(bar1, bar2, bar3).forEach { fraction ->
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .height((16f * fraction).dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(color),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MuseTrackActionsSheet(
    track: Track,
    onDismiss: () -> Unit,
    isGuest: Boolean = false,
    onPlayNext: (() -> Unit)? = null,
    onAddToQueue: (() -> Unit)? = null,
    onStartRadio: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onOpenArtist: ((String) -> Unit)? = null,
    onOpenAlbum: ((String) -> Unit)? = null,
    onOpenTrack: ((Track) -> Unit)? = null,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colorScheme = MaterialTheme.colorScheme
    val showShareSheet = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(bottom = 12.dp),
            ) {
                MuseArtworkImage(
                    url = track.coverUrl,
                    contentDescription = track.title,
                    modifier = Modifier.size(48.dp),
                    shape = RoundedCornerShape(12.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content),
                        color = colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.artistName,
                        style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (onPlayNext != null) {
                MuseActionSheetRow(Icons.AutoMirrored.Rounded.PlaylistPlay, "پخش بعدی") {
                    onPlayNext()
                    onDismiss()
                }
            }
            if (onAddToQueue != null) {
                MuseActionSheetRow(Icons.AutoMirrored.Rounded.QueueMusic, "افزودن به صف") {
                    onAddToQueue()
                    onDismiss()
                }
            }
            if (onStartRadio != null) {
                MuseActionSheetRow(Icons.Rounded.AutoAwesome, "رادیو این آهنگ") {
                    onStartRadio()
                    onDismiss()
                }
            }
            if (!isGuest && onAddToPlaylist != null) {
                MuseActionSheetRow(Icons.AutoMirrored.Rounded.PlaylistAdd, "افزودن به پلی‌لیست") {
                    onAddToPlaylist()
                    onDismiss()
                }
            }
            if (track.id.isNotBlank() && onOpenTrack != null) {
                MuseActionSheetRow(Icons.Rounded.MusicNote, "مشاهده جزئیات آهنگ") {
                    onDismiss()
                    onOpenTrack(track)
                }
            }
            if (track.artistId.isNotBlank() && onOpenArtist != null) {
                MuseActionSheetRow(Icons.Rounded.Person, "مشاهده هنرمند") {
                    onDismiss()
                    onOpenArtist(track.artistId)
                }
            }
            if (track.albumId.isNotBlank() && onOpenAlbum != null) {
                MuseActionSheetRow(Icons.Rounded.Album, "مشاهده آلبوم") {
                    onDismiss()
                    onOpenAlbum(track.albumId)
                }
            }
            MuseActionSheetRow(Icons.Rounded.Share, "اشتراک‌گذاری") {
                showShareSheet.value = true
            }
        }
    }
    if (showShareSheet.value) {
        ir.muse.app.feature.share.MuseShareSheet(
            track = track,
            onDismiss = {
                showShareSheet.value = false
                onDismiss()
            },
        )
    }
}

@Composable
private fun MuseActionSheetRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun MuseEmptyState(
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = TextMuted,
            modifier = Modifier.size(44.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextTertiary,
            )
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onAction,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
fun MuseErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = DangerCoral,
        )
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = onRetry,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(
                containerColor = Surface3,
                contentColor = TextPrimary,
            ),
        ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("تلاش مجدد")
        }
    }
}

@Composable
fun MuseOfflineBanner(
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(colorScheme.secondaryContainer)
            .border(1.dp, colorScheme.secondary.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.CloudOff,
            contentDescription = null,
            tint = colorScheme.onSecondaryContainer,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = "حالت آفلاین — پخش آهنگ‌های ذخیره‌شده در حافظه",
            style = MaterialTheme.typography.labelMedium,
            color = colorScheme.onSecondaryContainer,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (onRetry != null) {
            IconButton(
                onClick = onRetry,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "تلاش مجدد",
                    tint = colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
fun MuseOfflineShelf(
    tracks: List<Track>,
    onPlayTrack: (Track, List<Track>) -> Unit,
    modifier: Modifier = Modifier,
    cachedSizes: Map<String, Long> = emptyMap(),
    totalCachedBytes: Long = 0L,
    onSeeAllClick: (() -> Unit)? = null,
) {
    if (tracks.isEmpty()) return
    val colorScheme = MaterialTheme.colorScheme
    val computedTotal = if (totalCachedBytes > 0L) {
        totalCachedBytes
    } else {
        cachedSizes.values.sum()
    }
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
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
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudDone,
                        contentDescription = null,
                        tint = colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = "آهنگ‌های آفلاین",
                        style = MaterialTheme.typography.titleLarge,
                        color = colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val meta = buildString {
                        append("${tracks.size} آهنگ")
                        if (computedTotal > 0L) {
                            append(" • ")
                            append(formatCachedBytes(computedTotal))
                        }
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
            if (onSeeAllClick != null) {
                TextButton(
                    onClick = onSeeAllClick,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("همه", color = colorScheme.primary)
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(
                onClick = { onPlayTrack(tracks.first(), tracks) },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colorScheme.primary,
                    contentColor = colorScheme.onPrimary,
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("پخش همه", style = MaterialTheme.typography.labelLarge)
            }
            Button(
                onClick = {
                    val shuffled = tracks.shuffled()
                    onPlayTrack(shuffled.first(), shuffled)
                },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colorScheme.surfaceContainerHigh,
                    contentColor = colorScheme.onSurface,
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("پخش تصادفی", style = MaterialTheme.typography.labelLarge)
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(tracks.distinctBy { it.id }, key = { "offline_${it.id}" }) { track ->
                val trackBytes = cachedSizes[track.id] ?: 0L
                Box {
                    MuseTrackCard(
                        track = track,
                        onClick = { onPlayTrack(track, tracks) },
                    )
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                            .clip(CircleShape)
                            .background(colorScheme.surfaceContainerLowest.copy(alpha = 0.90f))
                            .border(1.dp, colorScheme.outlineVariant, CircleShape)
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudDone,
                            contentDescription = "ذخیره‌شده برای پخش آفلاین",
                            tint = colorScheme.primary,
                            modifier = Modifier.size(12.dp),
                        )
                        if (trackBytes > 0L) {
                            Text(
                                text = formatCachedBytes(trackBytes),
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.onSurface,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MuseOfflineTracksView(
    tracks: List<Track>,
    cachedSizes: Map<String, Long>,
    totalCachedBytes: Long,
    currentTrackId: String?,
    likedIds: Set<String> = emptySet(),
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleLike: ((Track) -> Unit)? = null,
    onMoreClick: ((Track) -> Unit)? = null,
    onRemoveTrack: ((Track) -> Unit)? = null,
    cacheLimitMb: Int = ir.muse.app.core.datastore.UserPreferencesStore.DEFAULT_OFFLINE_CACHE_LIMIT_MB,
    onChangeCacheLimitMb: ((Int) -> Unit)? = null,
    onClearAll: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val computedTotal = if (totalCachedBytes > 0L) totalCachedBytes else cachedSizes.values.sum()
    val isUnlimited = cacheLimitMb <= 0
    val safeMaxBytes = if (isUnlimited) 0L else cacheLimitMb.toLong() * 1024L * 1024L
    val usageFraction = if (isUnlimited || safeMaxBytes <= 0L) {
        0f
    } else {
        (computedTotal.toFloat() / safeMaxBytes.toFloat()).coerceIn(0f, 1f)
    }
    val limitLabel = when {
        isUnlimited -> "نامحدود"
        cacheLimitMb >= 1024 && cacheLimitMb % 1024 == 0 -> "${cacheLimitMb / 1024} GB"
        else -> "$cacheLimitMb MB"
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Minimal storage card: used space, live limit bar, and one-tap capacity presets
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(colorScheme.surfaceContainer)
                .border(1.dp, colorScheme.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(24.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudDone,
                            contentDescription = null,
                            tint = colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "حافظه آفلاین",
                            style = MaterialTheme.typography.titleMedium,
                            color = colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "${tracks.size} آهنگ • ${formatCachedBytes(computedTotal)} / $limitLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (tracks.isNotEmpty() && onClearAll != null) {
                    TextButton(
                        onClick = onClearAll,
                        modifier = Modifier.heightIn(min = 40.dp),
                    ) {
                        Text(
                            text = "پاکسازی",
                            style = MaterialTheme.typography.labelMedium,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (!isUnlimited) {
                LinearProgressIndicator(
                    progress = { usageFraction },
                    color = if (usageFraction > 0.85f) colorScheme.secondary else colorScheme.primary,
                    trackColor = colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape),
                )
            }

            if (onChangeCacheLimitMb != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ir.muse.app.core.datastore.UserPreferencesStore.OFFLINE_CACHE_LIMIT_PRESETS_MB.forEach { presetMb ->
                        val selected = presetMb == cacheLimitMb
                        val chipLabel = when {
                            presetMb <= 0 -> "نامحدود"
                            presetMb >= 1024 && presetMb % 1024 == 0 -> "${presetMb / 1024} GB"
                            else -> "$presetMb MB"
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (selected) colorScheme.primary else colorScheme.surfaceContainerHigh,
                                )
                                .clickable { onChangeCacheLimitMb(presetMb) }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = chipLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            if (tracks.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = { onPlayTrack(tracks.first(), tracks) },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colorScheme.primary,
                            contentColor = colorScheme.onPrimary,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 46.dp),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("پخش همه", style = MaterialTheme.typography.labelLarge)
                    }
                    Button(
                        onClick = {
                            val shuffled = tracks.shuffled()
                            onPlayTrack(shuffled.first(), shuffled)
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colorScheme.surfaceContainerHigh,
                            contentColor = colorScheme.onSurface,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 46.dp),
                    ) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("تصادفی", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        if (tracks.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloudOff,
                    contentDescription = null,
                    tint = colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.size(34.dp),
                )
                Text(
                    text = "هنوز آهنگی ذخیره نشده",
                    style = MaterialTheme.typography.titleSmall,
                    color = colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "آهنگ‌هایی که پخش کنید خودکار اینجا ذخیره می‌شن.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                )
            }
        } else {
            tracks.distinctBy { it.id }.forEach { track ->
                val trackBytes = cachedSizes[track.id] ?: 0L
                val badge = if (trackBytes > 0L) formatCachedBytes(trackBytes) else "آفلاین"
                MuseTrackRow(
                    track = track,
                    isActive = track.id == currentTrackId,
                    isLiked = likedIds.contains(track.id),
                    onToggleLike = onToggleLike?.let { cb -> { cb(track) } },
                    trailing = onRemoveTrack?.let { removeCb ->
                        {
                            IconButton(
                                onClick = { removeCb(track) },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "حذف از حافظه",
                                    tint = colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    },
                    onMoreClick = onMoreClick?.let { cb -> { cb(track) } },
                    onClick = { onPlayTrack(track, tracks) },
                    subtitleBadge = badge,
                    modifier = Modifier.padding(horizontal = 10.dp),
                )
            }
        }
    }
}

/**
 * Tactile spring press-scale micro-interaction matching modern streaming apps.
 * Uses pointer pass observation so it composes cleanly with any `.clickable()`.
 */
fun Modifier.bounceClick(pressedScale: Float = 0.94f): Modifier = composed {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessHigh,
        ),
        label = "bounce_click_scale",
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    waitForUpOrCancellation()
                    pressed = false
                }
            }
        }
}

/**
 * Shared haptic vocabulary for Muse tactile feedback.
 */
object MuseHaptics {
    fun tick(haptics: HapticFeedback) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun confirm(haptics: HapticFeedback) {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }
}

fun formatDuration(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L).toInt()
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
