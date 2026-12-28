package ir.muse.app.feature.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
        title = "کشف موسیقی هوشمند",
        description = "در صفحه خانه بخش‌های «برای تو»، «کشف هفتگی» و محبوب‌ترین‌ها همیشه آماده پخش هستند.",
    ),
    TourStep(
        icon = Icons.Rounded.Search,
        title = "جستجو و مرور سریع",
        description = "از تب جستجو بر اساس سبک و حال‌وهوا مرور کن یا با پیشنهادهای هوشمند مستقیم به هنرمند و آلبوم برو.",
    ),
    TourStep(
        icon = Icons.Rounded.Swipe,
        title = "ژست‌های لمسی پخش‌کننده",
        description = "کاور را به چپ/راست بکش تا آهنگ بعدی یا قبلی پخش شود، صفحه را پایین بکش تا بسته شود و متن آهنگ را زنده دنبال کن.",
    ),
    TourStep(
        icon = Icons.Rounded.OfflinePin,
        title = "کش دائمی و پخش آفلاین",
        description = "آهنگ‌هایی که گوش می‌دهی در حافظه برنامه ذخیره می‌شوند و حتی بعد از آپدیت یا قطعی اینترنت هم سریع پخش می‌شوند.",
    ),
    TourStep(
        icon = Icons.Rounded.NotificationsActive,
        title = "کنترل آهنگ روی اعلان‌ها",
        description = "برای نمایش کنترل پخش، تغییر آهنگ، لایک و متن آهنگ در نوار اعلان‌ها اجازه دسترسی بده.",
        permissionKind = TourPermissionKind.NOTIFICATIONS,
    ),
    TourStep(
        icon = Icons.Rounded.Layers,
        title = "نمایش پخش‌کننده روی صفحه قفل",
        description = "برای نمایش پخش‌کننده تمام‌صفحه هنگام قفل بودن گوشی، مجوز «نمایش روی برنامه‌های دیگر» را فعال کن.",
        permissionKind = TourPermissionKind.OVERLAY,
    ),
)

@Composable
fun WelcomeTourDialog(
    hasTrackControlsAccess: Boolean = false,
    onRequestTrackControlsAccess: () -> Unit = {},
    hasOverlayAccess: Boolean = false,
    onRequestOverlayAccess: () -> Unit = {},
    onFinish: () -> Unit,
) {
    var stepIndex by remember { mutableIntStateOf(0) }
    val step = tourSteps[stepIndex]
    val isLast = stepIndex == tourSteps.lastIndex
    val colorScheme = MaterialTheme.colorScheme

    Dialog(onDismissRequest = onFinish) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(SurfaceDialog)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    fadeIn(tween(180, easing = FastOutSlowInEasing)) togetherWith
                        fadeOut(tween(140, easing = FastOutSlowInEasing))
                },
                label = "tourStep",
            ) { current ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = current.icon,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                    Text(
                        text = current.title,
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
                            "دسترسی کنترل‌ها فعال است"
                        } else {
                            "مجوز نمایش روی صفحه فعال است"
                        }
                        val requestLabel = if (current.permissionKind == TourPermissionKind.NOTIFICATIONS) {
                            "فعال‌سازی کنترل‌های پخش"
                        } else {
                            "فعال‌سازی نمایش روی صفحه"
                        }
                        Spacer(Modifier.height(2.dp))
                        if (isGranted) {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(colorScheme.primary.copy(alpha = 0.14f))
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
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
            ) {
                tourSteps.indices.forEach { idx ->
                    val active = idx == stepIndex
                    Box(
                        modifier = Modifier
                            .height(6.dp)
                            .size(width = if (active) 20.dp else 6.dp, height = 6.dp)
                            .clip(CircleShape)
                            .background(if (active) colorScheme.primary else colorScheme.outlineVariant),
                    )
                }
            }

            Spacer(Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onFinish) {
                    Text("رد کردن", color = colorScheme.onSurfaceVariant)
                }
                Button(
                    onClick = {
                        if (isLast) onFinish() else stepIndex++
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colorScheme.primary,
                        contentColor = colorScheme.onPrimary,
                    ),
                ) {
                    Text(if (isLast) "شروع کنیم" else "بعدی")
                }
            }
        }
    }
}
