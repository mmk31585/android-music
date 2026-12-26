package ir.muse.app.feature.party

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ir.muse.app.core.designsystem.MuseArtworkImage
import ir.muse.app.core.designsystem.MuseEmptyState
import ir.muse.app.domain.model.Track
import ir.muse.app.playback.controller.PlaybackController
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Admin-only Listening Party screen (hidden from regular users).
 * Supports listing active parties, creating a new party, joining a party,
 * viewing live queue (5s polling sync), voting, and playing the current party track.
 */
@Composable
fun AdminPartyScreen(
    partyApi: PartyApi,
    playbackController: PlaybackController,
    onBack: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()

    var parties by remember { mutableStateOf<List<ListeningPartyDto>>(emptyList()) }
    var selectedParty by remember { mutableStateOf<ListeningPartyDto?>(null) }
    var queueState by remember { mutableStateOf<PartyQueueStateDto?>(null) }
    var loading by remember { mutableStateOf(true) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var newTitle by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }

    fun refreshParties() {
        scope.launch {
            loading = true
            runCatching { partyApi.listParties().data.orEmpty() }
                .onSuccess { parties = it }
            loading = false
        }
    }

    suspend fun refreshQueue(roomId: String) {
        runCatching { partyApi.getQueueState(roomId).data }
            .onSuccess { queueState = it }
    }

    LaunchedEffect(Unit) { refreshParties() }

    LaunchedEffect(selectedParty?.id) {
        val id = selectedParty?.id ?: return@LaunchedEffect
        while (true) {
            refreshQueue(id)
            delay(5_000L)
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = colorScheme.surfaceContainerHigh,
            title = { Text("ساخت Listening Party جدید") },
            text = {
                OutlinedTextField(
                    value = newTitle,
                    onValueChange = { newTitle = it.take(80) },
                    label = { Text("عنوان Party") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    enabled = newTitle.trim().isNotEmpty() && !creating,
                    onClick = {
                        creating = true
                        scope.launch {
                            val currentTrackId = playbackController.state.value.currentTrack?.id
                            runCatching {
                                partyApi.createParty(
                                    CreatePartyBody(
                                        title = newTitle.trim(),
                                        isPublic = true,
                                        trackId = currentTrackId,
                                    ),
                                ).data
                            }.onSuccess { created ->
                                showCreateDialog = false
                                newTitle = ""
                                if (created != null) {
                                    selectedParty = created
                                }
                                refreshParties()
                            }
                            creating = false
                        }
                    },
                ) {
                    Text(if (creating) "در حال ساخت..." else "ساخت")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("انصراف") }
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colorScheme.background)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = {
                    if (selectedParty != null) selectedParty = null else onBack()
                }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "بازگشت", tint = colorScheme.onBackground)
                }
                Column {
                    Text(
                        text = selectedParty?.title ?: "Listening Party",
                        style = MaterialTheme.typography.titleLarge,
                        color = colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "ویژه مدیران",
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.primary,
                    )
                }
            }
            Row {
                IconButton(onClick = {
                    val p = selectedParty
                    if (p != null) scope.launch { refreshQueue(p.id) } else refreshParties()
                }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "به‌روزرسانی", tint = colorScheme.onSurfaceVariant)
                }
                if (selectedParty == null) {
                    IconButton(onClick = { showCreateDialog = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = "ساخت Party", tint = colorScheme.primary)
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        val activeParty = selectedParty
        if (activeParty == null) {
            // Parties List
            when {
                loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = colorScheme.primary)
                    }
                }
                parties.isEmpty() -> {
                    MuseEmptyState(
                        title = "هیچ Party فعالی وجود ندارد",
                        subtitle = "اولین اتاق هم‌شنوی را برای تست ایجاد کنید",
                        actionLabel = "ساخت Party",
                        onAction = { showCreateDialog = true },
                    )
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 120.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(parties, key = { it.id }) { party ->
                            val cover = party.currentTrackCover ?: party.coverUrl
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(colorScheme.surfaceContainer)
                                    .border(1.dp, colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                                    .clickable {
                                        selectedParty = party
                                        scope.launch { runCatching { partyApi.joinParty(party.id) } }
                                    }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MuseArtworkImage(
                                    url = cover,
                                    contentDescription = party.title,
                                    modifier = Modifier.size(56.dp),
                                    shape = RoundedCornerShape(12.dp),
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        party.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            Icons.Rounded.Groups,
                                            contentDescription = null,
                                            tint = colorScheme.primary,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            "${party.participantCount} شنونده • ${if (party.status == "active") "زنده" else party.status}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "ورود", tint = colorScheme.primary)
                            }
                        }
                    }
                }
            }
        } else {
            // Party Detail & Live Queue
            val nowPlaying = queueState?.nowPlaying?.track
            val candidates = queueState?.candidates.orEmpty()

            if (nowPlaying != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(colorScheme.primaryContainer.copy(alpha = 0.35f))
                        .border(1.dp, colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MuseArtworkImage(
                        url = nowPlaying.coverUrl,
                        contentDescription = nowPlaying.title,
                        modifier = Modifier.size(64.dp),
                        shape = RoundedCornerShape(14.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("در حال پخش", style = MaterialTheme.typography.labelSmall, color = colorScheme.primary)
                        Text(
                            nowPlaying.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            nowPlaying.artistName,
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(colorScheme.primary)
                            .clickable {
                                val t = Track(
                                    id = nowPlaying.id,
                                    title = nowPlaying.title,
                                    artistName = nowPlaying.artistName,
                                    coverUrl = nowPlaying.coverUrl,
                                    durationSeconds = nowPlaying.durationSeconds ?: 0,
                                )
                                playbackController.playTrack(t, listOf(t))
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "پخش", tint = colorScheme.onPrimary)
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            // Suggest current local track button
            val localTrack = playbackController.state.value.currentTrack
            if (localTrack != null) {
                Button(
                    onClick = {
                        scope.launch {
                            runCatching {
                                partyApi.suggestTrack(activeParty.id, SuggestTrackBody(localTrack.id))
                            }
                            refreshQueue(activeParty.id)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colorScheme.surfaceContainerHigh,
                        contentColor = colorScheme.onSurface,
                    ),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("پیشنهاد آهنگ فعلی: ${localTrack.title}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(12.dp))
            }

            Text(
                text = "صف پیشنهادی (${candidates.size})",
                style = MaterialTheme.typography.titleMedium,
                color = colorScheme.onBackground,
            )
            Spacer(Modifier.height(8.dp))

            if (candidates.isEmpty()) {
                MuseEmptyState(
                    title = "صف خالی است",
                    subtitle = "آهنگ فعلی را به صف Party پیشنهاد دهید",
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 120.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(candidates, key = { it.id }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colorScheme.surfaceContainer)
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MuseArtworkImage(
                                url = item.track.coverUrl,
                                contentDescription = item.track.title,
                                modifier = Modifier.size(46.dp),
                                shape = RoundedCornerShape(10.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.track.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(item.track.artistName, style = MaterialTheme.typography.bodySmall, color = colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (item.hasVoted) colorScheme.primary else colorScheme.surfaceContainerHigh)
                                    .clickable {
                                        scope.launch {
                                            runCatching { partyApi.castVote(activeParty.id, item.id) }
                                            refreshQueue(activeParty.id)
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.KeyboardArrowUp,
                                    contentDescription = "رأی",
                                    tint = if (item.hasVoted) colorScheme.onPrimary else colorScheme.onSurface,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    "${item.voteCount}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (item.hasVoted) colorScheme.onPrimary else colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
