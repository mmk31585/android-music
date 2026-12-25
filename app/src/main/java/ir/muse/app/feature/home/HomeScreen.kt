package ir.muse.app.feature.home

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ir.muse.app.core.designsystem.BorderDefault
import ir.muse.app.core.designsystem.BorderSubtle
import ir.muse.app.core.designsystem.CanvasObsidian
import ir.muse.app.core.designsystem.MuseArtworkImage
import ir.muse.app.core.designsystem.MuseBrandMark
import ir.muse.app.core.designsystem.MuseEmptyState
import ir.muse.app.core.designsystem.MuseErrorState
import ir.muse.app.core.designsystem.MuseSectionHeader
import ir.muse.app.core.designsystem.MuseShimmerBox
import ir.muse.app.core.designsystem.MuseTrackCard
import ir.muse.app.core.designsystem.MuseTrackRow
import ir.muse.app.core.designsystem.OnTurquoise
import ir.muse.app.core.designsystem.SaffronAmber
import ir.muse.app.core.designsystem.Surface1
import ir.muse.app.core.designsystem.Surface2
import ir.muse.app.core.designsystem.TextPrimary
import ir.muse.app.core.designsystem.TextSecondary
import ir.muse.app.core.designsystem.TextTertiary
import ir.muse.app.core.designsystem.Turquoise
import ir.muse.app.core.designsystem.TurquoiseSubtle
import ir.muse.app.data.music.MusicRepository
import ir.muse.app.domain.model.HomeFeed
import ir.muse.app.domain.model.Track
import java.util.Calendar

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
) {
    var feed by remember { mutableStateOf<HomeFeed?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(reloadKey) {
        loading = true
        error = null
        musicRepository.getHomeFeed()
            .onSuccess { feed = it }
            .onFailure { error = it.message ?: "خطا در دریافت صفحه خانه" }
        loading = false
    }

    PullToRefreshBox(
        isRefreshing = loading && feed != null,
        onRefresh = { reloadKey++ },
        modifier = Modifier.fillMaxSize(),
    ) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Turquoise.copy(alpha = 0.06f),
                        CanvasObsidian,
                        CanvasObsidian,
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
                            color = Turquoise,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "میوز",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
                IconButton(
                    onClick = onOpenProfile,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Surface2)
                        .border(1.dp, BorderSubtle, CircleShape),
                ) {
                    Icon(Icons.Rounded.Person, contentDescription = "پروفایل", tint = TextPrimary)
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

            if (data.newReleases.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        MuseSectionHeader(title = "جدیدترین‌ها")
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
                item { MuseSectionHeader(title = "محبوب‌ترین‌ها") }
                items(data.popular.take(12), key = { "pop_${it.id}" }) { track ->
                    MuseTrackRow(
                        track = track,
                        isActive = track.id == currentTrackId,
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

            if (data.featured.isEmpty() && data.newReleases.isEmpty() && data.popular.isEmpty()) {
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
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .shadow(18.dp, RoundedCornerShape(22.dp), ambientColor = Color.Black.copy(alpha = 0.55f))
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Turquoise.copy(alpha = 0.18f),
                        Surface1,
                        SaffronAmber.copy(alpha = 0.10f),
                    ),
                ),
            )
            .border(1.dp, BorderDefault, RoundedCornerShape(22.dp))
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
                        .background(TurquoiseSubtle)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = Turquoise,
                        modifier = Modifier.size(12.dp),
                    )
                    Text(
                        text = "پیشنهاد ویژه",
                        style = MaterialTheme.typography.labelSmall,
                        color = Turquoise,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = track.artistName,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .shadow(12.dp, CircleShape, ambientColor = Turquoise.copy(alpha = 0.45f), spotColor = Turquoise.copy(alpha = 0.45f))
                    .clip(CircleShape)
                    .background(Turquoise),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = "پخش",
                    tint = OnTurquoise,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    }
}
