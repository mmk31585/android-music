package ir.muse.app.feature.share

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ir.muse.app.core.designsystem.MuseArtworkImage
import ir.muse.app.domain.model.Track
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MuseShareSheet(
    track: Track,
    onDismiss: () -> Unit,
    lyricLines: List<String> = emptyList(),
    initialLyricLine: String? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colorScheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedTheme by remember { mutableStateOf(ShareCardTheme.OBSIDIAN) }
    var selectedFormat by remember { mutableStateOf(ShareCardFormat.POST) }
    var includeCover by remember { mutableStateOf(true) }
    var includeWaveform by remember { mutableStateOf(true) }
    var selectedLyric by remember { mutableStateOf(initialLyricLine?.takeIf { it.isNotBlank() }) }
    var isGenerating by remember { mutableStateOf(false) }

    val availableLyrics = remember(lyricLines, initialLyricLine) {
        buildList {
            if (!initialLyricLine.isNullOrBlank()) add(initialLyricLine.trim())
            lyricLines.map { it.trim() }.filter { it.isNotEmpty() }.forEach { line ->
                if (line !in this) add(line)
            }
        }.take(6)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colorScheme.surfaceContainer,
        contentColor = colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "اشتراک‌گذاری آهنگ",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
            )

            // Live Spotify/SoundCloud card preview
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                Color(selectedTheme.bgTop),
                                Color(selectedTheme.bgBottom),
                            ),
                        ),
                    )
                    .padding(18.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(selectedTheme.cardBg))
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (includeCover) {
                            MuseArtworkImage(
                                url = track.coverUrl,
                                contentDescription = track.title,
                                modifier = Modifier.size(56.dp),
                                shape = RoundedCornerShape(12.dp),
                                iconSize = 24.dp,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color(selectedTheme.textPrimary),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = track.artistName.ifBlank { "MUSE" },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(selectedTheme.textSecondary),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (!selectedLyric.isNullOrBlank()) {
                        Text(
                            text = selectedLyric!!,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color(selectedTheme.textPrimary),
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (includeWaveform) {
                        Row(
                            modifier = Modifier.fillMaxWidth().height(20.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val pattern = listOf(0.35f, 0.7f, 0.5f, 0.95f, 0.6f, 0.8f, 0.4f, 0.9f, 0.55f, 0.75f, 0.3f, 0.85f, 0.65f, 0.45f, 0.7f, 0.35f)
                            pattern.forEachIndexed { idx, frac ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height((20 * frac).dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (idx < 10) Color(selectedTheme.accent)
                                            else Color(selectedTheme.textSecondary).copy(alpha = 0.35f),
                                        ),
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "MUSE",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color(selectedTheme.accent),
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Text(
                            text = selectedFormat.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(selectedTheme.textSecondary),
                        )
                    }
                }
            }

            // Theme swatches
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("تم کارت:", style = MaterialTheme.typography.labelMedium, color = colorScheme.onSurfaceVariant)
                ShareCardTheme.entries.forEach { theme ->
                    val active = theme == selectedTheme
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(theme.bgTop))
                            .border(
                                width = if (active) 2.5.dp else 1.dp,
                                color = if (active) colorScheme.primary else colorScheme.outlineVariant,
                                shape = CircleShape,
                            )
                            .clickable { selectedTheme = theme },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (active) {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = theme.label,
                                tint = Color(theme.textPrimary),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            // Format & toggles
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ShareCardFormat.entries.forEach { fmt ->
                    val active = selectedFormat == fmt
                    ToggleChip(label = fmt.label, selected = active) { selectedFormat = fmt }
                }
                ToggleChip(label = "کاور", selected = includeCover, icon = Icons.Rounded.Image) {
                    includeCover = !includeCover
                }
                ToggleChip(label = "موج صدا", selected = includeWaveform, icon = Icons.Rounded.GraphicEq) {
                    includeWaveform = !includeWaveform
                }
            }

            // Optional lyric quote picker (Spotify style)
            if (availableLyrics.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "انتخاب خط متن ترانه (اختیاری):",
                        style = MaterialTheme.typography.labelMedium,
                        color = colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ToggleChip(label = "بدون متن", selected = selectedLyric == null) {
                            selectedLyric = null
                        }
                        availableLyrics.forEach { line ->
                            ToggleChip(
                                label = line.take(36),
                                selected = selectedLyric == line,
                            ) {
                                selectedLyric = if (selectedLyric == line) null else line
                            }
                        }
                    }
                }
            }

            // Primary action: Share rendered PNG card
            Button(
                onClick = {
                    if (isGenerating) return@Button
                    isGenerating = true
                    scope.launch {
                        runCatching {
                            val uri = ShareCardGenerator.generateAndGetUri(
                                context = context,
                                track = track,
                                theme = selectedTheme,
                                format = selectedFormat,
                                includeCover = includeCover,
                                includeWaveform = includeWaveform,
                                lyricQuote = selectedLyric,
                            )
                            ShareCardGenerator.launchImageShare(context, uri, track, selectedLyric)
                            onDismiss()
                        }.onFailure {
                            Toast.makeText(context, "ساخت کارت تصویر ناموفق بود؛ لینک متنی ارسال می‌شود.", Toast.LENGTH_SHORT).show()
                            ShareCardGenerator.launchTextShare(context, track, selectedLyric)
                            onDismiss()
                        }
                        isGenerating = false
                    }
                },
                enabled = !isGenerating,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colorScheme.primary,
                    contentColor = colorScheme.onPrimary,
                ),
            ) {
                if (isGenerating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("اشتراک‌گذاری کارت تصویر", fontWeight = FontWeight.Bold)
                }
            }

            // Secondary actions: Copy link & Share text
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("MUSE", ShareCardGenerator.trackShareUrl(track)))
                        Toast.makeText(context, "لینک آهنگ کپی شد", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("کپی لینک", textAlign = TextAlign.Center)
                }
                OutlinedButton(
                    onClick = {
                        ShareCardGenerator.launchTextShare(context, track, selectedLyric)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("لینک متنی", textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun ToggleChip(
    label: String,
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) colorScheme.primary.copy(alpha = 0.18f) else colorScheme.surfaceContainerHigh)
            .border(
                width = 1.dp,
                color = if (selected) colorScheme.primary else colorScheme.outlineVariant,
                shape = RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) colorScheme.primary else colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) colorScheme.primary else colorScheme.onSurface,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
