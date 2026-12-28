package ir.muse.app.core.designsystem

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

fun accentColorForName(name: String): Color = when (name) {
    "amber" -> SaffronAmber
    "violet" -> Color(0xFFA78BFA)
    "coral" -> Color(0xFFFB7185)
    else -> Turquoise
}

val MuseShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private val MuseDarkColorScheme = darkColorScheme(
    primary = Turquoise,
    onPrimary = OnTurquoise,
    primaryContainer = TurquoiseSubtle,
    onPrimaryContainer = TurquoiseHover,
    secondary = SaffronAmber,
    onSecondary = CanvasObsidian,
    secondaryContainer = SaffronAmberSubtle,
    onSecondaryContainer = SaffronAmber,
    tertiary = TurquoiseHover,
    onTertiary = OnTurquoise,
    background = CanvasObsidian,
    onBackground = TextPrimary,
    surface = Surface1,
    onSurface = TextPrimary,
    surfaceVariant = Surface2,
    onSurfaceVariant = TextSecondary,
    surfaceTint = Turquoise,
    inverseSurface = TextPrimary,
    inverseOnSurface = CanvasObsidian,
    surfaceContainerLowest = CanvasObsidian,
    surfaceContainerLow = Surface1,
    surfaceContainer = Surface2,
    surfaceContainerHigh = Surface3,
    surfaceContainerHighest = Surface4,
    outline = BorderDefault,
    outlineVariant = BorderSubtle,
    error = DangerCoral,
    onError = CanvasObsidian,
    errorContainer = DangerSubtle,
    onErrorContainer = DangerCoral,
)

@Composable
fun MuseTheme(
    isRtl: Boolean = true,
    accentName: String = "turquoise",
    content: @Composable () -> Unit,
) {
    val accent = accentColorForName(accentName)
    val colorScheme = MuseDarkColorScheme.copy(
        primary = accent,
        primaryContainer = accent.copy(alpha = 0.16f),
        onPrimaryContainer = accent,
        surfaceTint = accent,
    )
    val direction = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalLayoutDirection provides direction) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MuseTypography,
            shapes = MuseShapes,
            content = content,
        )
    }
}
