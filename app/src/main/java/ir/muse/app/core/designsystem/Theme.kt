package ir.muse.app.core.designsystem

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import java.util.Calendar

/**
 * Curated primary accent palette. Default stays "turquoise" (original Muse brand color).
 * "auto" adapts smoothly to the current time of day.
 */
data class AccentOption(
    val id: String,
    val labelFa: String,
    val previewColor: Color,
)

val MuseAccentOptions: List<AccentOption> = listOf(
    AccentOption("turquoise", "فیروزه‌ای", Turquoise),
    AccentOption("lavender", "اسطوخودوس", Color(0xFFB69CFF)),
    AccentOption("auto", "زمان روز", Color(0xFFFFA84D)),
    AccentOption("amber", "کهربایی", SaffronAmber),
    AccentOption("violet", "بنفش", Color(0xFFA78BFA)),
    AccentOption("coral", "مرجانی", Color(0xFFFB7185)),
    AccentOption("ocean", "اقیانوسی", Color(0xFF38BDF8)),
    AccentOption("emerald", "زمردی", Color(0xFF34D399)),
    AccentOption("rose", "رز", Color(0xFFF472B6)),
    AccentOption("sunset", "غروب", Color(0xFFFF8A4C)),
)

fun timeOfDayAccentColor(hour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): Color =
    when (hour) {
        in 5..11 -> Color(0xFFF5B041)   // Morning — warm golden dawn
        in 12..16 -> Turquoise          // Afternoon — crisp turquoise sky
        in 17..20 -> Color(0xFFFF7A59)  // Evening — warm sunset coral
        else -> Color(0xFFA78BFA)       // Night — deep twilight violet
    }

fun timeOfDayAmbientTint(hour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): Color =
    when (hour) {
        in 5..11 -> Color(0xFF2B1D0E)   // Subtle warm dawn glow
        in 12..16 -> Color(0xFF0A2426)  // Subtle fresh teal glow
        in 17..20 -> Color(0xFF2A1412)  // Subtle dusk glow
        else -> Color(0xFF14112B)       // Subtle midnight indigo glow
    }

fun accentColorForName(
    name: String,
    hour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
): Color = when (name) {
    "auto" -> timeOfDayAccentColor(hour)
    "lavender" -> Color(0xFFB69CFF)
    "amber" -> SaffronAmber
    "violet" -> Color(0xFFA78BFA)
    "coral" -> Color(0xFFFB7185)
    "ocean" -> Color(0xFF38BDF8)
    "emerald" -> Color(0xFF34D399)
    "rose" -> Color(0xFFF472B6)
    "sunset" -> Color(0xFFFF8A4C)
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
    val currentHour = remember(accentName) { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val accent = accentColorForName(accentName, currentHour)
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
