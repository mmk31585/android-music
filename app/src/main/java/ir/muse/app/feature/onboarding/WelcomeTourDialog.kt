package ir.muse.app.feature.onboarding

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ir.muse.app.R
import ir.muse.app.core.designsystem.SaffronAmber
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

private const val TOUR_PAGE_COUNT = 3

@Composable
fun WelcomeTourDialog(
    hasTrackControlsAccess: Boolean = false,
    onRequestTrackControlsAccess: () -> Unit = {},
    hasOverlayAccess: Boolean = false,
    onRequestOverlayAccess: () -> Unit = {},
    userDisplayName: String? = null,
    onFinish: () -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { TOUR_PAGE_COUNT })
    val scope = rememberCoroutineScope()
    val colorScheme = MaterialTheme.colorScheme
    val isLast = pagerState.currentPage == TOUR_PAGE_COUNT - 1
    val cleanName = userDisplayName?.trim()?.takeIf { it.isNotBlank() }

    val infiniteTransition = rememberInfiniteTransition(label = "tourAmbient")
    val glowPulse by infiniteTransition.animateFloat(
        initialValue = 0.86f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "glowPulse",
    )
    val floatY by infiniteTransition.animateFloat(
        initialValue = -7f,
        targetValue = 7f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "floatY",
    )

    val ambientColor by animateColorAsState(
        targetValue = when (pagerState.currentPage) {
            0 -> colorScheme.primary
            1 -> SaffronAmber
            else -> colorScheme.primary
        },
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "ambientColor",
    )

    Dialog(
        onDismissRequest = onFinish,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF06090D))
                .drawBehind {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                ambientColor.copy(alpha = 0.28f),
                                ambientColor.copy(alpha = 0.08f),
                                Color.Transparent,
                            ),
                            center = center.copy(y = size.height * 0.34f),
                            radius = size.maxDimension * 0.58f * glowPulse,
                        ),
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                SaffronAmber.copy(alpha = if (pagerState.currentPage == 1) 0.16f else 0.07f),
                                Color.Transparent,
                            ),
                            center = center.copy(x = size.width * 0.82f, y = size.height * 0.78f),
                            radius = size.maxDimension * 0.42f,
                        ),
                    )
                },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Minimal top bar: subtle skip button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onFinish,
                        modifier = Modifier.heightIn(min = 44.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = if (isLast) "بستن" else "رد کردن",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White.copy(alpha = 0.72f),
                        )
                    }
                }

                // Swipeable fullscreen slides with parallax motion
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) { page ->
                    val pageOffset = (
                        (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                        ).absoluteValue.coerceIn(0f, 1f)
                    val parallaxAlpha = 1f - (pageOffset * 0.55f)
                    val parallaxScale = 1f - (pageOffset * 0.08f)

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                alpha = parallaxAlpha
                                scaleX = parallaxScale
                                scaleY = parallaxScale
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        when (page) {
                            0 -> WelcomeHeroSlide(
                                userName = cleanName,
                                accent = colorScheme.primary,
                                glowPulse = glowPulse,
                                floatY = floatY,
                            )
                            1 -> PlayerMotionSlide(
                                accent = SaffronAmber,
                                floatY = floatY,
                            )
                            else -> ReadyPermissionsSlide(
                                accent = colorScheme.primary,
                                floatY = floatY,
                                hasTrackControlsAccess = hasTrackControlsAccess,
                                onRequestTrackControlsAccess = onRequestTrackControlsAccess,
                                hasOverlayAccess = hasOverlayAccess,
                                onRequestOverlayAccess = onRequestOverlayAccess,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                // Animated expanding pill indicator
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(TOUR_PAGE_COUNT) { idx ->
                        val active = idx == pagerState.currentPage
                        val dotWidth by animateDpAsState(
                            targetValue = if (active) 28.dp else 8.dp,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "tourDotWidth",
                        )
                        Box(
                            modifier = Modifier
                                .size(width = dotWidth, height = 8.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) ambientColor else Color.White.copy(alpha = 0.22f),
                                )
                                .clickable {
                                    scope.launch { pagerState.animateScrollToPage(idx) }
                                },
                        )
                    }
                }

                Spacer(Modifier.height(22.dp))

                // Single clean primary action button
                Button(
                    onClick = {
                        if (isLast) {
                            onFinish()
                        } else {
                            scope.launch {
                                pagerState.animateScrollToPage(pagerState.currentPage + 1)
                            }
                        }
                    },
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ambientColor,
                        contentColor = Color(0xFF061013),
                    ),
                ) {
                    Text(
                        text = if (isLast) "بزن بریم" else "ادامه",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }

                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun WelcomeHeroSlide(
    userName: String?,
    accent: Color,
    glowPulse: Float,
    floatY: Float,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(26.dp),
    ) {
        // Animated pulsing rings + MUSE logo
        Box(
            modifier = Modifier
                .size(250.dp)
                .graphicsLayer { translationY = floatY },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(230.dp)
                    .graphicsLayer {
                        scaleX = glowPulse
                        scaleY = glowPulse
                    }
                    .clip(CircleShape)
                    .border(1.dp, accent.copy(alpha = 0.20f), CircleShape)
                    .background(accent.copy(alpha = 0.05f)),
            )
            Box(
                modifier = Modifier
                    .size(176.dp)
                    .graphicsLayer {
                        val innerScale = 2f - glowPulse
                        scaleX = innerScale.coerceIn(0.92f, 1.08f)
                        scaleY = innerScale.coerceIn(0.92f, 1.08f)
                    }
                    .clip(CircleShape)
                    .border(1.dp, accent.copy(alpha = 0.34f), CircleShape)
                    .background(accent.copy(alpha = 0.08f)),
            )
            Image(
                painter = painterResource(id = R.drawable.ic_muse_logo),
                contentDescription = "MUSE",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(116.dp)
                    .clip(RoundedCornerShape(30.dp))
                    .shadow(24.dp, RoundedCornerShape(30.dp), ambientColor = accent, spotColor = accent),
            )
            // Floating artist/listener avatar bubbles for visual warmth
            Image(
                painter = painterResource(id = R.drawable.avatar_ava),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = 18.dp, y = 26.dp)
                    .size(46.dp)
                    .clip(CircleShape)
                    .border(2.dp, accent.copy(alpha = 0.65f), CircleShape),
            )
            Image(
                painter = painterResource(id = R.drawable.avatar_kian),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = (-14).dp, y = (-22).dp)
                    .size(50.dp)
                    .clip(CircleShape)
                    .border(2.dp, SaffronAmber.copy(alpha = 0.72f), CircleShape),
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Image(
                painter = painterResource(id = R.drawable.muse_wordmark),
                contentDescription = "MUSE",
                contentScale = ContentScale.Fit,
                modifier = Modifier.height(32.dp),
            )
            Text(
                text = if (userName != null) "خوش‌اومدی، $userName" else "خوش‌اومدی به میوز",
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "صدایِ لحظه‌هایِ تو",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White.copy(alpha = 0.68f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun PlayerMotionSlide(
    accent: Color,
    floatY: Float,
) {
    val eqTransition = rememberInfiniteTransition(label = "tourEq")
    val bar1 by eqTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(520, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq1",
    )
    val bar2 by eqTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 0.30f,
        animationSpec = infiniteRepeatable(tween(680, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq2",
    )
    val bar3 by eqTransition.animateFloat(
        initialValue = 0.40f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(460, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq3",
    )
    val swipeShift by eqTransition.animateFloat(
        initialValue = -10f,
        targetValue = 10f,
        animationSpec = infiniteRepeatable(tween(1900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "swipeShift",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        // Floating animated glass player preview card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        translationY = floatY * 0.8f
                        translationX = swipeShift * 0.35f
                    }
                    .clip(RoundedCornerShape(30.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(30.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.avatar_nava),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(18.dp)),
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.72f)
                                .height(10.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.82f)),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.46f)
                                .height(8.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.34f)),
                        )
                    }
                    // Live animated equalizer bars
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.Bottom,
                        modifier = Modifier.height(28.dp),
                    ) {
                        listOf(bar1, bar2, bar3).forEach { frac ->
                            Box(
                                modifier = Modifier
                                    .width(5.dp)
                                    .height((28f * frac).dp)
                                    .clip(CircleShape)
                                    .background(accent),
                            )
                        }
                    }
                }

                // Transport pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.SkipPrevious,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(30.dp),
                    )
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = Color(0xFF1A1200),
                            modifier = Modifier.size(32.dp),
                        )
                    }
                    Icon(
                        Icons.Rounded.SkipNext,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(30.dp),
                    )
                }
            }

            // Floating gesture + offline badges
            TourFloatingBadge(
                icon = Icons.Rounded.Swipe,
                text = "بکش",
                accent = accent,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-8).dp, y = 4.dp)
                    .graphicsLayer { translationX = swipeShift * 0.5f },
            )
            TourFloatingBadge(
                icon = Icons.Rounded.OfflinePin,
                text = "آفلاین",
                accent = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = 8.dp, y = (-4).dp)
                    .graphicsLayer { translationY = -floatY * 0.6f },
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "یه لمس، همه جا",
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "پخش روان، شعر زنده، حتی بدون اینترنت",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White.copy(alpha = 0.68f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun ReadyPermissionsSlide(
    accent: Color,
    floatY: Float,
    hasTrackControlsAccess: Boolean,
    onRequestTrackControlsAccess: () -> Unit,
    hasOverlayAccess: Boolean,
    onRequestOverlayAccess: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Box(
            modifier = Modifier
                .size(130.dp)
                .graphicsLayer { translationY = floatY * 0.6f }
                .clip(RoundedCornerShape(36.dp))
                .background(accent.copy(alpha = 0.14f))
                .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(36.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_muse_logo),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(20.dp)),
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "آماده شروع؟",
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "اختیاری — برای کنترل سریع‌تر",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.62f),
                textAlign = TextAlign.Center,
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TourPermissionRow(
                icon = Icons.Rounded.NotificationsActive,
                title = "کنترل در نوار اعلان",
                granted = hasTrackControlsAccess,
                accent = accent,
                onClick = onRequestTrackControlsAccess,
            )
            TourPermissionRow(
                icon = Icons.Rounded.Layers,
                title = "پخش‌کننده صفحه قفل",
                granted = hasOverlayAccess,
                accent = accent,
                onClick = onRequestOverlayAccess,
            )
        }
    }
}

@Composable
private fun TourFloatingBadge(
    icon: ImageVector,
    text: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(Color(0xFF101720).copy(alpha = 0.92f))
            .border(1.dp, accent.copy(alpha = 0.42f), CircleShape)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
        )
    }
}

@Composable
private fun TourPermissionRow(
    icon: ImageVector,
    title: String,
    granted: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(
                if (granted) accent.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.07f),
            )
            .border(
                width = 1.dp,
                color = if (granted) accent.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.12f),
                shape = RoundedCornerShape(20.dp),
            )
            .clickable(enabled = !granted, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(if (granted) accent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else icon,
                contentDescription = null,
                tint = if (granted) accent else Color.White.copy(alpha = 0.88f),
                modifier = Modifier.size(22.dp),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = if (granted) "فعال" else "فعال‌سازی",
            style = MaterialTheme.typography.labelMedium,
            color = if (granted) accent else Color.White.copy(alpha = 0.72f),
            fontWeight = FontWeight.Bold,
            modifier = Modifier.alpha(if (granted) 1f else 0.9f),
        )
    }
}
