package ir.muse.app.feature.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import ir.muse.app.core.designsystem.SaffronAmber
import ir.muse.app.data.music.ArtistDto
import ir.muse.app.data.onboarding.GenreDto
import ir.muse.app.data.onboarding.OnboardingApi
import ir.muse.app.data.onboarding.OnboardingCompleteBody
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private enum class TasteStep { GENRES, ARTISTS }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TasteOnboardingScreen(
    onboardingApi: OnboardingApi,
    apiBaseUrl: String,
    onFinished: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val glowTransition = rememberInfiniteTransition(label = "onboardingGlow")
    val glowScale by glowTransition.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.10f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "onboardingGlowScale",
    )

    var step by remember { mutableStateOf(TasteStep.GENRES) }
    var genres by remember { mutableStateOf<List<GenreDto>>(emptyList()) }
    var artists by remember { mutableStateOf<List<ArtistDto>>(emptyList()) }
    var selectedGenreIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedArtistIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }

    fun resolveImageUrl(raw: String?): String? {
        val value = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (value.startsWith("http://") || value.startsWith("https://")) return value
        val origin = apiBaseUrl.trimEnd('/').removeSuffix("/api/v1").removeSuffix("/v1")
        return "$origin/${value.trimStart('/')}"
    }

    suspend fun loadCatalog() {
        isLoading = true
        loadError = false
        try {
            coroutineScope {
                val genresDeferred = async {
                    runCatching { onboardingApi.getGenres(limit = 40, offset = 0, onboarding = true) }
                        .recoverCatching { onboardingApi.getGenres(limit = 40, offset = 0) }
                }
                val artistsDeferred = async { runCatching { onboardingApi.getArtists(limit = 40, offset = 0) } }
                val rawGenres = genresDeferred.await().getOrDefault(emptyList())
                val cleanGenres = rawGenres
                    .filterNot { it.isJunkGenre() }
                    .let { list ->
                        val flagged = list.filter { it.isOnboarding }
                        if (flagged.size >= 6) flagged else list
                    }
                    .distinctBy { it.displayNameFa().lowercase() }
                    .take(12)
                val loadedArtists = artistsDeferred.await().getOrDefault(emptyList())
                genres = cleanGenres
                artists = loadedArtists
                loadError = cleanGenres.isEmpty() && loadedArtists.isEmpty()
            }
        } finally {
            isLoading = false
        }
    }

    LaunchedEffect(Unit) {
        loadCatalog()
    }

    fun skipAndFinish() {
        if (isSubmitting) return
        isSubmitting = true
        scope.launch {
            runCatching { onboardingApi.skipOnboarding() }
            isSubmitting = false
            onFinished()
        }
    }

    fun completeAndFinish() {
        if (isSubmitting) return
        isSubmitting = true
        scope.launch {
            if (selectedGenreIds.isNotEmpty() || selectedArtistIds.isNotEmpty()) {
                runCatching {
                    onboardingApi.completeOnboarding(
                        OnboardingCompleteBody(
                            genreIds = selectedGenreIds.toList(),
                            favoriteArtistIds = selectedArtistIds.toList(),
                        ),
                    )
                }
            } else {
                runCatching { onboardingApi.skipOnboarding() }
            }
            isSubmitting = false
            onFinished()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Tehran After Dark subtle ambient glow
        Box(
            modifier = Modifier
                .size(280.dp)
                .offset(x = 90.dp, y = (-60).dp)
                .align(Alignment.TopEnd)
                .graphicsLayer {
                    scaleX = glowScale
                    scaleY = glowScale
                }
                .background(
                    Brush.radialGradient(
                        colors = listOf(colorScheme.primary.copy(alpha = 0.16f), Color.Transparent),
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .size(220.dp)
                .offset(x = (-60).dp, y = 40.dp)
                .align(Alignment.BottomStart)
                .graphicsLayer {
                    scaleX = 2f - glowScale
                    scaleY = 2f - glowScale
                }
                .background(
                    Brush.radialGradient(
                        colors = listOf(SaffronAmber.copy(alpha = 0.10f), Color.Transparent),
                    ),
                ),
        )

        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar: back (on step 2), 2-step indicator, skip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    if (step == TasteStep.ARTISTS) {
                        IconButton(onClick = { step = TasteStep.GENRES }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "بازگشت",
                                tint = colorScheme.onSurface,
                            )
                        }
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TasteStep.entries.forEach { entry ->
                            val active = entry == step
                            val width by animateDpAsState(
                                targetValue = if (active) 28.dp else 10.dp,
                                animationSpec = tween(220, easing = FastOutSlowInEasing),
                                label = "stepPillWidth",
                            )
                            Box(
                                modifier = Modifier
                                    .height(5.dp)
                                    .size(width = width, height = 5.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (active || entry.ordinal < step.ordinal) {
                                            colorScheme.primary
                                        } else {
                                            colorScheme.outlineVariant
                                        },
                                    ),
                            )
                        }
                    }
                    Text(
                        text = "قدم ${step.ordinal + 1} از ${TasteStep.entries.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                }

                TextButton(
                    onClick = { skipAndFinish() },
                    enabled = !isSubmitting,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(
                        text = "رد کردن",
                        style = MaterialTheme.typography.labelLarge,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Content area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                when {
                    isLoading -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                color = colorScheme.primary,
                                strokeWidth = 2.5.dp,
                            )
                        }
                    }

                    loadError -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = "الان لیست سبک‌ها و هنرمندا نیومد",
                                style = MaterialTheme.typography.titleMedium,
                                color = colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "یه بار دیگه امتحان کن یا فعلاً رد شو و بعداً تنظیمش کن.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(18.dp))
                            TextButton(
                                onClick = { scope.launch { loadCatalog() } },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.size(6.dp))
                                Text("تلاش مجدد")
                            }
                        }
                    }

                    else -> {
                        AnimatedContent(
                            targetState = step,
                            transitionSpec = {
                                val dir = if (targetState == TasteStep.ARTISTS) 1 else -1
                                (fadeIn(tween(200)) + slideInHorizontally(tween(220)) { dir * (it / 5) }) togetherWith
                                    (fadeOut(tween(150)) + slideOutHorizontally(tween(180)) { -dir * (it / 5) })
                            },
                            label = "tasteOnboardingStep",
                        ) { currentStep ->
                            when (currentStep) {
                                TasteStep.GENRES -> Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState())
                                        .padding(horizontal = 20.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        text = "چه سبک‌هایی به دلت می‌شینه؟",
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = colorScheme.onSurface,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = "چند تا رو انتخاب کن تا صفحه خانه‌ات دقیقاً همون چیزی باشه که می‌خوای.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(Modifier.height(22.dp))

                                    if (genres.isEmpty()) {
                                        Text(
                                            text = "فعلاً سبکی اینجا نیست؛ می‌تونی مستقیم بری مرحله بعد.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colorScheme.onSurfaceVariant,
                                        )
                                    } else {
                                        val genreRows = genres.distinctBy { it.id }.chunked(2)
                                        val palettePairs = listOf(
                                            Color(0xFF0F766E) to Color(0xFF134E4A),
                                            Color(0xFFB45309) to Color(0xFF78350F),
                                            Color(0xFF1D4ED8) to Color(0xFF1E3A8A),
                                            Color(0xFF7E22CE) to Color(0xFF4C1D95),
                                            Color(0xFFBE123C) to Color(0xFF881337),
                                            Color(0xFF047857) to Color(0xFF064E3B),
                                        )
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            genreRows.forEachIndexed { rowIdx, pair ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                ) {
                                                    pair.forEachIndexed { colIdx, genre ->
                                                        val isSelected = selectedGenreIds.contains(genre.id)
                                                        val (c1, c2) = palettePairs[(rowIdx * 2 + colIdx) % palettePairs.size]
                                                        val cardScale by animateFloatAsState(
                                                            targetValue = if (isSelected) 0.96f else 1f,
                                                            animationSpec = spring(
                                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                                stiffness = Spring.StiffnessMedium,
                                                            ),
                                                            label = "genreCardScale",
                                                        )
                                                        Box(
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .height(78.dp)
                                                                .graphicsLayer {
                                                                    scaleX = cardScale
                                                                    scaleY = cardScale
                                                                }
                                                                .semantics { selected = isSelected }
                                                                .clip(RoundedCornerShape(20.dp))
                                                                .background(
                                                                    Brush.linearGradient(
                                                                        colors = if (isSelected) {
                                                                            listOf(colorScheme.primary, c1)
                                                                        } else {
                                                                            listOf(c1.copy(alpha = 0.65f), c2.copy(alpha = 0.85f))
                                                                        },
                                                                    ),
                                                                )
                                                                .border(
                                                                    width = if (isSelected) 2.5.dp else 1.dp,
                                                                    color = if (isSelected) Color.White else Color.White.copy(alpha = 0.14f),
                                                                    shape = RoundedCornerShape(20.dp),
                                                                )
                                                                .clickable {
                                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                    selectedGenreIds = if (isSelected) {
                                                                        selectedGenreIds - genre.id
                                                                    } else {
                                                                        selectedGenreIds + genre.id
                                                                    }
                                                                }
                                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                                        ) {
                                                            Column(
                                                                modifier = Modifier.align(Alignment.BottomStart),
                                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                                            ) {
                                                                val faLabel = genre.displayNameFa()
                                                                Text(
                                                                    text = faLabel,
                                                                    style = MaterialTheme.typography.titleMedium,
                                                                    color = Color.White,
                                                                    fontWeight = FontWeight.ExtraBold,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis,
                                                                )
                                                                if (genre.name.isNotBlank() && !genre.name.equals(faLabel, ignoreCase = true)) {
                                                                    Text(
                                                                        text = genre.name,
                                                                        style = MaterialTheme.typography.labelSmall,
                                                                        color = Color.White.copy(alpha = 0.78f),
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis,
                                                                    )
                                                                }
                                                            }
                                                            if (isSelected) {
                                                                Box(
                                                                    modifier = Modifier
                                                                        .align(Alignment.TopEnd)
                                                                        .size(24.dp)
                                                                        .clip(CircleShape)
                                                                        .background(Color.White),
                                                                    contentAlignment = Alignment.Center,
                                                                ) {
                                                                    Icon(
                                                                        imageVector = Icons.Rounded.Check,
                                                                        contentDescription = null,
                                                                        tint = Color(0xFF061013),
                                                                        modifier = Modifier.size(16.dp),
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                    if (pair.size == 1) {
                                                        Spacer(Modifier.weight(1f))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(24.dp))
                                }

                                TasteStep.ARTISTS -> Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 20.dp),
                                ) {
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = "کی‌ها رو بیشتر گوش می‌دی؟",
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = colorScheme.onSurface,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = "هنرمندای محبوبت رو بزن تا بهتر سلیقه‌ات رو بشناسیم.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(Modifier.height(18.dp))

                                    if (artists.isEmpty()) {
                                        Text(
                                            text = "فعلاً هنرمندی ثبت نشده؛ مستقیم وارد میوز شو و گوش بده.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colorScheme.onSurfaceVariant,
                                        )
                                    } else {
                                        LazyVerticalGrid(
                                            columns = GridCells.Fixed(2),
                                            modifier = Modifier.fillMaxSize(),
                                            contentPadding = PaddingValues(bottom = 28.dp),
                                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(20.dp),
                                        ) {
                                            items(artists.distinctBy { it.id }, key = { it.id }) { artist ->
                                                val isSelected = selectedArtistIds.contains(artist.id)
                                                val imageUrl = resolveImageUrl(artist.imageUrlSnake ?: artist.avatarUrlSnake)
                                                val portraitScale by animateFloatAsState(
                                                    targetValue = if (isSelected) 0.96f else 1f,
                                                    animationSpec = spring(
                                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                                        stiffness = Spring.StiffnessMedium,
                                                    ),
                                                    label = "artistPortraitScale",
                                                )
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .graphicsLayer {
                                                            scaleX = portraitScale
                                                            scaleY = portraitScale
                                                        }
                                                        .semantics { selected = isSelected }
                                                        .clip(RoundedCornerShape(20.dp))
                                                        .clickable {
                                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            selectedArtistIds = if (isSelected) {
                                                                selectedArtistIds - artist.id
                                                            } else {
                                                                selectedArtistIds + artist.id
                                                            }
                                                        }
                                                        .padding(vertical = 6.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        val avatarModifier = Modifier
                                                            .size(124.dp)
                                                            .clip(CircleShape)
                                                            .background(colorScheme.surfaceContainerHigh)
                                                            .border(
                                                                width = if (isSelected) 3.dp else 1.5.dp,
                                                                color = if (isSelected) {
                                                                    colorScheme.primary
                                                                } else {
                                                                    colorScheme.outlineVariant
                                                                },
                                                                shape = CircleShape,
                                                            )

                                                        Box(
                                                            modifier = avatarModifier,
                                                            contentAlignment = Alignment.Center,
                                                        ) {
                                                            ArtistInitialFallback(artist.name)
                                                            if (imageUrl != null) {
                                                                AsyncImage(
                                                                    model = imageUrl,
                                                                    contentDescription = artist.name,
                                                                    contentScale = ContentScale.Crop,
                                                                    modifier = Modifier.fillMaxSize(),
                                                                )
                                                            }
                                                        }

                                                        if (isSelected) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .align(Alignment.BottomEnd)
                                                                    .offset(x = (-4).dp, y = (-4).dp)
                                                                    .size(30.dp)
                                                                    .clip(CircleShape)
                                                                    .background(colorScheme.primary)
                                                                    .border(2.dp, colorScheme.background, CircleShape),
                                                                contentAlignment = Alignment.Center,
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Rounded.Check,
                                                                    contentDescription = null,
                                                                    tint = colorScheme.onPrimary,
                                                                    modifier = Modifier.size(14.dp),
                                                                )
                                                            }
                                                        }
                                                    }
                                                    Spacer(Modifier.height(8.dp))
                                                    Text(
                                                        text = artist.name,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = if (isSelected) {
                                                            colorScheme.primary
                                                        } else {
                                                            colorScheme.onSurface
                                                        },
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                        textAlign = TextAlign.Center,
                                                        maxLines = 2,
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
                }
            }

            // Bottom anchored action button
            val primaryLabel = when {
                step == TasteStep.GENRES && selectedGenreIds.isNotEmpty() ->
                    "ادامه (${selectedGenreIds.size} سبک)"
                step == TasteStep.GENRES -> "ادامه"
                selectedArtistIds.isNotEmpty() ->
                    "بزن بریم (${selectedArtistIds.size} هنرمند)"
                else -> "بزن بریم"
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, colorScheme.background),
                        ),
                    )
                    .padding(horizontal = 20.dp, vertical = 14.dp),
            ) {
                Button(
                    onClick = {
                        if (step == TasteStep.GENRES) {
                            step = TasteStep.ARTISTS
                        } else {
                            completeAndFinish()
                        }
                    },
                    enabled = !isSubmitting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colorScheme.primary,
                        contentColor = colorScheme.onPrimary,
                    ),
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Text(
                            text = primaryLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistInitialFallback(name: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = name.trim().firstOrNull()?.toString().orEmpty().ifEmpty { "♪" },
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
        )
    }
}
