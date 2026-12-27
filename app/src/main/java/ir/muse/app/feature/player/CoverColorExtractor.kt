package ir.muse.app.feature.player

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

private val accentCache = ConcurrentHashMap<String, Color>()

/**
 * Extracts a vibrant, dark-background-friendly accent color from [coverUrl].
 * Falls back to [fallbackColor] (the user's chosen primary theme color) when
 * no cover is available or extraction fails. Results are cached in memory.
 */
@Composable
fun rememberTrackAccentColor(
    coverUrl: String?,
    fallbackColor: Color,
): Color {
    val context = LocalContext.current
    var targetColor by remember(coverUrl, fallbackColor) {
        mutableStateOf(
            if (coverUrl.isNullOrBlank()) fallbackColor
            else accentCache[coverUrl] ?: fallbackColor,
        )
    }

    LaunchedEffect(coverUrl, fallbackColor) {
        if (coverUrl.isNullOrBlank()) {
            targetColor = fallbackColor
            return@LaunchedEffect
        }
        accentCache[coverUrl]?.let { cached ->
            targetColor = cached
            return@LaunchedEffect
        }

        val extracted = withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(coverUrl)
                    .size(32, 32)
                    .allowHardware(false)
                    .build()
                val result = SingletonImageLoader.get(context).execute(request)
                val bitmap = result.image?.toBitmap(32, 32) ?: return@runCatching null
                extractVibrantColor(bitmap)
            }.getOrNull()
        }

        if (extracted != null) {
            accentCache[coverUrl] = extracted
            targetColor = extracted
        } else {
            targetColor = fallbackColor
        }
    }

    val animated by animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(durationMillis = 360),
        label = "trackAccentColor",
    )
    return animated
}

fun contrastOnColor(bg: Color): Color =
    if (bg.luminance() > 0.42f) Color(0xFF042F2E) else Color.White

private fun extractVibrantColor(bitmap: Bitmap): Color? {
    val hsv = FloatArray(3)
    var bestScore = 0f
    var bestR = 0
    var bestG = 0
    var bestB = 0
    var sumR = 0L
    var sumG = 0L
    var sumB = 0L
    var count = 0

    for (y in 0 until bitmap.height) {
        for (x in 0 until bitmap.width) {
            val px = bitmap.getPixel(x, y)
            val a = (px ushr 24) and 0xFF
            if (a < 180) continue
            val r = (px shr 16) and 0xFF
            val g = (px shr 8) and 0xFF
            val b = px and 0xFF
            sumR += r
            sumG += g
            sumB += b
            count++
            android.graphics.Color.RGBToHSV(r, g, b, hsv)
            val sat = hsv[1]
            val valBright = hsv[2]
            // Prefer saturated mid-to-bright colors readable on obsidian backgrounds
            if (sat < 0.16f || valBright < 0.22f) continue
            val score = sat * 0.72f + valBright * 0.28f
            if (score > bestScore) {
                bestScore = score
                bestR = r
                bestG = g
                bestB = b
            }
        }
    }
    if (bestScore <= 0f) {
        if (count == 0) return null
        bestR = (sumR / count).toInt()
        bestG = (sumG / count).toInt()
        bestB = (sumB / count).toInt()
    }

    // Gently lift very dark shades so controls always pop on #07080B obsidian
    android.graphics.Color.RGBToHSV(bestR, bestG, bestB, hsv)
    if (hsv[2] < 0.65f) hsv[2] = 0.74f
    if (hsv[1] > 0.85f) hsv[1] = 0.78f
    return Color(android.graphics.Color.HSVToColor(hsv))
}
