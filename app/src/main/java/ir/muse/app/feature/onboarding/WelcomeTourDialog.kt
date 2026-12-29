package ir.muse.app.feature.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import ir.muse.app.core.designsystem.SurfaceDialog

private enum class TourPermissionKind {
    NONE,
    NOTIFICATIONS,
    OVERLAY,
}

private data class TourStep(
    val icon: ImageVector,
    val title: String,
    val description: String,
    val permissionKind: TourPermissionKind = TourPermissionKind.NONE,
)

private val tourSteps = listOf(
    TourStep(
        icon = Icons.Rounded.AutoAwesome,
        title = "خوش‌اومدی به میوز",
        description = "هر روز آهنگ‌هایی که به سلیقه‌ات می‌خورن توی خانه منتظرتن — فقط پلی کن و لذت ببر.",
    ),
    TourStep(
        icon = Icons.Rounded.Search,
        title = "هر چی توی ذهنته پیدا کن",
        description = "بر اساس حال‌وهوا یا سبک بگرد، یا اسم آهنگ و هنرمند رو بنویس تا سریع برسی بهش.",
    ),
    TourStep(
        icon = Icons.Rounded.Swipe,
        title = "یه حرکت دست، کلِ کنترل",
        description = "کاور رو چپ و راست بکش برای آهنگ بعدی و قبلی، پایین بکش تا جمع شه و شعر رو زنده دنبال کن.",
    ),
    TourStep(
        icon = Icons.Rounded.OfflinePin,
        title = "حتی آفلاین هم موزیک داری",
        description = "آهنگ‌هایی که گوش می‌دی خودکار ذخیره می‌شن تا توی مسیر و بدون اینترنت هم قطع نشن.",
    ),
    TourStep(
        icon = Icons.Rounded.NotificationsActive,
        title = "کنترل سریع از نوار اعلان",
        description = "اگه اجازه بدی، می‌تونی بدون باز کردن اپ آهنگ رو عوض کنی، لایک بزنی و شعر رو ببینی.",
        permissionKind = TourPermissionKind.NOTIFICATIONS,
    ),
    TourStep(
        icon = Icons.Rounded.Layers,
        title = "موزیک روی صفحه قفل",
        description = "با فعال کردن این مجوز، موقع قفل بودن گوشی هم پخش‌کننده تمام‌صفحه برات باز می‌شه.",
        permissionKind = TourPermissionKind.OVERLAY,
    ),
)

@Composable
fun WelcomeTourDialog(
    hasTrackControlsAccess: Boolean = false,
    onRequestTrackControlsAccess: () -> Unit = {},
    hasOverlayAccess: Boolean = false,
    onRequestOverlayAccess: () -> Unit = {},
    userDisplayName: String? = null,
    onFinish: () -> Unit,
) {
    var stepIndex by remember { mutableIntStateOf(0) }
    val isFirst = stepIndex == 0
    val isLast = stepIndex == tourSteps.lastIndex
    val colorScheme = MaterialTheme.colorScheme
    val cleanName = userDisplayName?.trim()?.takeIf { it.isNotBlank() }

    Dialog(onDismissRequest = onFinish) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 400.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(SurfaceDialog)
                .border(1.dp, colorScheme.outlineVariant, RoundedCornerShape(28.dp))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Top bar: step counter + effortless skip/close
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "قدم ${stepIndex + 1} از ${tourSteps.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = colorScheme.onSurfaceVariant,
                )
                TextButton(
                    onClick = onFinish,
                    modifier = Modifier.heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = if (isLast) "بستن" else "رد کردن",
                        style = MaterialTheme.typography.labelLarge,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
            }

            AnimatedContent(
                targetState = stepIndex,
                transitionSpec = {
                    fadeIn(tween(180, easing = FastOutSlowInEasing)) togetherWith
                        fadeOut(tween(140, easing = FastOutSlowInEasing))
                },
                label = "tourStep",
            ) { idx ->
                val current = tourSteps[idx]
                val displayTitle = if (idx == 0 && cleanName != null) {
                    "خوش‌اومدی، $cleanName"
                } else {
                    current.title
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(horizontal = 4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = current.icon,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = colorScheme.onSurface,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = current.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    if (current.permissionKind != TourPermissionKind.NONE) {
                        val isGranted = if (current.permissionKind == TourPermissionKind.NOTIFICATIONS) {
                            hasTrackControlsAccess
                        } else {
                            hasOverlayAccess
                        }
                        val onRequest = if (current.permissionKind == TourPermissionKind.NOTIFICATIONS) {
                            onRequestTrackControlsAccess
                        } else {
                            onRequestOverlayAccess
                        }
                        val grantedLabel = if (current.permissionKind == TourPermissionKind.NOTIFICATIONS) {
                            "عالیه، کنترل‌ها فعاله"
                        } else {
                            "فعاله و آماده‌ست"
                        }
                        val requestLabel = if (current.permissionKind == TourPermissionKind.NOTIFICATIONS) {
                            "روشن کردن کنترل‌ها"
                        } else {
                            "فعال‌سازی نمایش"
                        }
                        Spacer(Modifier.height(2.dp))
                        if (isGranted) {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(colorScheme.primary.copy(alpha = 0.14f))
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = grantedLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        } else {
                            OutlinedButton(
                                onClick = onRequest,
                                shape = CircleShape,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Icon(
                                    imageVector = current.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.size(8.dp))
                                Text(requestLabel)
                            }
                        }
                    }
                }
            }

            // Progress dots
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 4.dp),
            ) {
                tourSteps.indices.forEach { idx ->
                    val active = idx == stepIndex
                    val dotWidth by animateDpAsState(
                        targetValue = if (active) 22.dp else 6.dp,
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                        label = "tourDotWidth",
                    )
                    Box(
                        modifier = Modifier
                            .size(width = dotWidth, height = 6.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    active -> colorScheme.primary
                                    idx < stepIndex -> colorScheme.primary.copy(alpha = 0.45f)
                                    else -> colorScheme.outlineVariant
                                },
                            ),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (isFirst) Arrangement.End else Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!isFirst) {
                    TextButton(
                        onClick = { stepIndex-- },
                        modifier = Modifier.heightIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = "قبلی",
                            style = MaterialTheme.typography.labelLarge,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Button(
                    onClick = {
                        if (isLast) onFinish() else stepIndex++
                    },
                    shape = CircleShape,
                    modifier = Modifier.heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colorScheme.primary,
                        contentColor = colorScheme.onPrimary,
                    ),
                ) {
                    Text(
                        text = if (isLast) "بزن بریم" else "بعدی",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}
