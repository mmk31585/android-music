package ir.muse.app.feature.share

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ir.muse.app.core.designsystem.MuseArtworkImage
import ir.muse.app.domain.model.Track
import kotlinx.coroutines.delay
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

    var selectedTheme by remember { mutableStateOf(ShareCardTheme.COVER) }
    var selectedFormat by remember { mutableStateOf(ShareCardFormat.STORY) }
    var includeCover by remember { mutableStateOf(true) }
    var includeWaveform by remember { mutableStateOf(true) }
    var compactPadding by remember { mutableStateOf(false) }
    var animateLyrics by remember { mutableStateOf(true) }
    var selectedLyrics by remember {
        mutableStateOf(
            initialLyricLine?.trim()?.takeIf { it.isNotEmpty() }?.let { listOf(it) } ?: emptyList(),
        )
    }
    var animatedLineIndex by remember { mutableIntStateOf(0) }
    var isGenerating by remember { mutableStateOf(false) }

    val selectedLyricQuote: String? = remember(selectedLyrics) {
        selectedLyrics.takeIf { it.isNotEmpty() }?.joinToString("\n")
    }

    LaunchedEffect(animateLyrics, selectedLyrics) {
        if (!animateLyrics || selectedLyrics.size <= 1) {
            animatedLineIndex = 0
            return@LaunchedEffect
        }
        while (true) {
            delay(1_500L)
            animatedLineIndex = (animatedLineIndex + 1) % selectedLyrics.size
        }
    }

    // Show ALL available lyric lines (scrollable) instead of truncating to 6.
    val availableLyrics = remember(lyricLines, initialLyricLine) {
        buildList {
            if (!initialLyricLine.isNullOrBlank()) add(initialLyricLine.trim())
            lyricLines.map { it.trim() }.filter { it.isNotEmpty() }.forEach { line ->
                if (line !in this) add(line)
            }
        }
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

                    if (selectedLyrics.isNotEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            selectedLyrics.forEachIndexed { idx, line ->
                                val isRtl = ShareCardGenerator.isRtlText(line)
                                val isHighlighted = !animateLyrics || selectedLyrics.size == 1 || idx == animatedLineIndex
                                val lineColor by animateColorAsState(
                                    targetValue = if (isHighlighted) {
                                        Color(selectedTheme.textPrimary)
                                    } else {
                                        Color(selectedTheme.textSecondary).copy(alpha = 0.55f)
                                    },
                                    animationSpec = tween(280),
                                    label = "shareLyricHighlight",
                                )
                                AnimatedContent(
                                    targetState = line,
                                    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
                                    label = "shareLyricLine",
                                ) { text ->
                                    Text(
                                        text = text,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            textDirection = if (isRtl) TextDirection.Rtl else TextDirection.Ltr,
                                            textAlign = if (isRtl) TextAlign.Right else TextAlign.Left,
                                        ),
                                        color = lineColor,
                                        fontWeight = if (isHighlighted) FontWeight.ExtraBold else FontWeight.Medium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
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

            // Theme swatches (scrollable row — 9 curated palettes including Cover Auto)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("تم:", style = MaterialTheme.typography.labelMedium, color = colorScheme.onSurfaceVariant)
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
                if (selectedLyrics.isNotEmpty()) {
                    ToggleChip(label = "فشرده", selected = compactPadding) {
                        compactPadding = !compactPadding
                    }
                }
            }

            // Full scrollable multi-line lyric quote picker (1 to 6 lines)
            if (availableLyrics.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "انتخاب متن ترانه (۱ تا ۶ خط):",
                            style = MaterialTheme.typography.labelMedium,
                            color = colorScheme.onSurfaceVariant,
                        )
                        if (selectedLyrics.size > 1) {
                            ToggleChip(label = "انیمیشن متن", selected = animateLyrics) {
                                animateLyrics = !animateLyrics
                            }
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(168.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(colorScheme.surfaceContainerLow)
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ToggleChip(label = "بدون متن", selected = selectedLyrics.isEmpty()) {
                            selectedLyrics = emptyList()
                        }
                        availableLyrics.forEach { line ->
                            val isSelected = line in selectedLyrics
                            val isRtl = ShareCardGenerator.isRtlText(line)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isSelected) colorScheme.primary.copy(alpha = 0.16f)
                                        else colorScheme.surfaceContainerHigh.copy(alpha = 0.55f),
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) colorScheme.primary else Color.Transparent,
                                        shape = RoundedCornerShape(10.dp),
                                    )
                                    .clickable {
                                        selectedLyrics = if (isSelected) {
                                            selectedLyrics.filterNot { it == line }
                                        } else if (selectedLyrics.size < 6) {
                                            selectedLyrics + line
                                        } else {
                                            selectedLyrics.drop(1) + line
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = line,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        textDirection = if (isRtl) TextDirection.Rtl else TextDirection.Ltr,
                                        textAlign = if (isRtl) TextAlign.Right else TextAlign.Left,
                                    ),
                                    color = if (isSelected) colorScheme.primary else colorScheme.onSurface,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth(),
                                )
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
                                lyricQuote = selectedLyricQuote,
                                compactPadding = compactPadding,
                            )
                            ShareCardGenerator.launchImageShare(context, uri, track, selectedLyricQuote)
                            onDismiss()
                        }.onFailure {
                            Toast.makeText(context, "ساخت کارت تصویر ناموفق بود؛ لینک متنی ارسال می‌شود.", Toast.LENGTH_SHORT).show()
                            ShareCardGenerator.launchTextShare(context, track, selectedLyricQuote)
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
                        ShareCardGenerator.launchTextShare(context, track, selectedLyricQuote)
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
