package ir.muse.app.feature.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import ir.muse.app.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.abs

enum class ShareCardTheme(
    val label: String,
    val bgTop: Int,
    val bgBottom: Int,
    val cardBg: Int,
    val accent: Int,
    val textPrimary: Int,
    val textSecondary: Int,
) {
    OBSIDIAN(
        label = "تاریک",
        bgTop = Color.parseColor("#11161D"),
        bgBottom = Color.parseColor("#07090C"),
        cardBg = Color.parseColor("#161B24"),
        accent = Color.parseColor("#2DD4BF"),
        textPrimary = Color.parseColor("#F8FAFC"),
        textSecondary = Color.parseColor("#94A3B8"),
    ),
    TURQUOISE(
        label = "فیروزه‌ای",
        bgTop = Color.parseColor("#0F766E"),
        bgBottom = Color.parseColor("#042F2E"),
        cardBg = Color.parseColor("#0B3B3A"),
        accent = Color.parseColor("#5EEAD4"),
        textPrimary = Color.parseColor("#F0FDFA"),
        textSecondary = Color.parseColor("#99F6E4"),
    ),
    AMBER(
        label = "گرم",
        bgTop = Color.parseColor("#92400E"),
        bgBottom = Color.parseColor("#1C1917"),
        cardBg = Color.parseColor("#292524"),
        accent = Color.parseColor("#FBBF24"),
        textPrimary = Color.parseColor("#FFFBEB"),
        textSecondary = Color.parseColor("#FDE68A"),
    ),
    LIGHT(
        label = "روشن",
        bgTop = Color.parseColor("#F1F5F9"),
        bgBottom = Color.parseColor("#E2E8F0"),
        cardBg = Color.parseColor("#FFFFFF"),
        accent = Color.parseColor("#0D9488"),
        textPrimary = Color.parseColor("#0F172A"),
        textSecondary = Color.parseColor("#475569"),
    ),
}

enum class ShareCardFormat(val label: String, val width: Int, val height: Int) {
    POST("کارت ۴:۵", 1080, 1350),
    STORY("استوری ۹:۱۶", 1080, 1920),
}

object ShareCardGenerator {
    const val SHARE_WEB_BASE = "https://music-frontend-umber-delta.vercel.app"

    fun trackShareUrl(track: Track): String = "$SHARE_WEB_BASE/tracks/${track.id}"

    fun shareText(track: Track, lyricQuote: String? = null): String = buildString {
        if (!lyricQuote.isNullOrBlank()) {
            append("«")
            append(lyricQuote.trim())
            append("»\n\n")
        }
        append(track.title)
        if (track.artistName.isNotBlank()) {
            append(" — ")
            append(track.artistName)
        }
        append("\n")
        append(trackShareUrl(track))
    }

    suspend fun generateAndGetUri(
        context: Context,
        track: Track,
        theme: ShareCardTheme,
        format: ShareCardFormat,
        includeCover: Boolean,
        includeWaveform: Boolean,
        lyricQuote: String?,
    ): Uri = withContext(Dispatchers.IO) {
        val coverBitmap = if (includeCover && !track.coverUrl.isNullOrBlank()) {
            fetchBitmap(track.coverUrl)
        } else {
            null
        }

        val bitmap = renderCard(
            track = track,
            cover = coverBitmap,
            theme = theme,
            format = format,
            includeWaveform = includeWaveform,
            lyricQuote = lyricQuote?.trim()?.takeIf { it.isNotEmpty() },
        )

        val dir = File(context.cacheDir, "shared_cards").apply { mkdirs() }
        val file = File(dir, "muse_share_${track.id}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        bitmap.recycle()
        coverBitmap?.recycle()

        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
    }

    fun launchImageShare(context: Context, uri: Uri, track: Track, lyricQuote: String?) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, shareText(track, lyricQuote))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "اشتراک‌گذاری کارت آهنگ"))
        }
    }

    fun launchTextShare(context: Context, track: Track, lyricQuote: String?) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText(track, lyricQuote))
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "اشتراک‌گذاری آهنگ"))
        }
    }

    private fun fetchBitmap(urlString: String): Bitmap? = runCatching {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            connectTimeout = 6000
            readTimeout = 8000
            instanceFollowRedirects = true
        }
        try {
            conn.inputStream.use { BitmapFactory.decodeStream(it) }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun renderCard(
        track: Track,
        cover: Bitmap?,
        theme: ShareCardTheme,
        format: ShareCardFormat,
        includeWaveform: Boolean,
        lyricQuote: String?,
    ): Bitmap {
        val w = format.width
        val h = format.height
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Full-bleed gradient background
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                theme.bgTop, theme.bgBottom, Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        // Elevated rounded inner card (Spotify/SoundCloud style)
        val cardMarginX = 76f
        val cardTop = if (format == ShareCardFormat.STORY) 280f else 110f
        val cardBottom = h - (if (format == ShareCardFormat.STORY) 280f else 110f)
        val cardRect = RectF(cardMarginX, cardTop, w - cardMarginX, cardBottom)
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.cardBg
            setShadowLayer(48f, 0f, 24f, Color.argb(120, 0, 0, 0))
        }
        canvas.drawRoundRect(cardRect, 56f, 56f, cardPaint)

        // Subtle card border
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = Color.argb(38, 255, 255, 255)
        }
        canvas.drawRoundRect(cardRect, 56f, 56f, borderPaint)

        val innerPad = 64f
        var cursorY = cardTop + innerPad

        // Cover artwork row (large centered if no lyric quote, compact header if lyric quote is featured)
        if (lyricQuote == null) {
            val artSize = (cardRect.width() - innerPad * 2).coerceAtMost(620f)
            val artLeft = (w - artSize) / 2f
            val artRect = RectF(artLeft, cursorY, artLeft + artSize, cursorY + artSize)
            drawArtwork(canvas, cover, track.title, artRect, 36f, theme)
            cursorY += artSize + 52f

            // Track title
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.textPrimary
                textSize = 54f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val titleLayout = StaticLayout.Builder.obtain(
                track.title, 0, track.title.length, titlePaint, (cardRect.width() - innerPad * 2).toInt(),
            )
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setMaxLines(2)
                .build()
            canvas.save()
            canvas.translate(cardLeft(cardRect, innerPad), cursorY)
            titleLayout.draw(canvas)
            canvas.restore()
            cursorY += titleLayout.height + 16f

            // Artist name
            val artistText = track.artistName.ifBlank { "MUSE" }
            val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.textSecondary
                textSize = 36f
            }
            val artistLayout = StaticLayout.Builder.obtain(
                artistText, 0, artistText.length, artistPaint, (cardRect.width() - innerPad * 2).toInt(),
            )
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setMaxLines(1)
                .build()
            canvas.save()
            canvas.translate(cardLeft(cardRect, innerPad), cursorY)
            artistLayout.draw(canvas)
            canvas.restore()
            cursorY += artistLayout.height + 44f
        } else {
            // Compact Spotify-style header: mini cover + title + artist
            val miniArt = 132f
            val artRect = RectF(cardRect.right - innerPad - miniArt, cursorY, cardRect.right - innerPad, cursorY + miniArt)
            drawArtwork(canvas, cover, track.title, artRect, 24f, theme)

            val metaWidth = (cardRect.width() - innerPad * 2 - miniArt - 28f).toInt()
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.textPrimary
                textSize = 40f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val titleLayout = StaticLayout.Builder.obtain(
                track.title, 0, track.title.length, titlePaint, metaWidth,
            )
                .setAlignment(Layout.Alignment.ALIGN_OPPOSITE)
                .setMaxLines(1)
                .build()
            canvas.save()
            canvas.translate(cardRect.left + innerPad, cursorY + 18f)
            titleLayout.draw(canvas)
            canvas.restore()

            val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.textSecondary
                textSize = 30f
            }
            val artistText = track.artistName.ifBlank { "MUSE" }
            val artistLayout = StaticLayout.Builder.obtain(
                artistText, 0, artistText.length, artistPaint, metaWidth,
            )
                .setAlignment(Layout.Alignment.ALIGN_OPPOSITE)
                .setMaxLines(1)
                .build()
            canvas.save()
            canvas.translate(cardRect.left + innerPad, cursorY + 74f)
            artistLayout.draw(canvas)
            canvas.restore()

            cursorY += miniArt + 64f

            // Featured lyric quote block
            val quotePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.textPrimary
                textSize = if (lyricQuote.length > 90) 44f else 54f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val quoteWidth = (cardRect.width() - innerPad * 2).toInt()
            val quoteLayout = StaticLayout.Builder.obtain(
                lyricQuote, 0, lyricQuote.length, quotePaint, quoteWidth,
            )
                .setAlignment(Layout.Alignment.ALIGN_OPPOSITE)
                .setLineSpacing(14f, 1.15f)
                .setMaxLines(6)
                .build()
            val quoteAreaBottom = cardBottom - (if (includeWaveform) 230f else 150f)
            val centeredY = (cursorY + quoteAreaBottom - quoteLayout.height) / 2f
            canvas.save()
            canvas.translate(cardRect.left + innerPad, centeredY.coerceAtLeast(cursorY))
            quoteLayout.draw(canvas)
            canvas.restore()
            cursorY = quoteAreaBottom
        }

        // Optional SoundCloud-style waveform strip
        if (includeWaveform) {
            val waveTop = cardBottom - 178f
            val waveHeight = 64f
            val barCount = 42
            val waveLeft = cardRect.left + innerPad
            val waveWidth = cardRect.width() - innerPad * 2
            val step = waveWidth / barCount
            val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.accent
            }
            val dimBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(85, Color.red(theme.textSecondary), Color.green(theme.textSecondary), Color.blue(theme.textSecondary))
            }
            val seed = abs(track.id.hashCode())
            for (i in 0 until barCount) {
                val n = ((seed + i * 37) % 100) / 100f
                val hFactor = 0.25f + 0.75f * abs(kotlin.math.sin((i * 0.45 + n * 2.1))).toFloat()
                val bh = waveHeight * hFactor
                val bx = waveLeft + i * step
                val by = waveTop + (waveHeight - bh) / 2f
                val rect = RectF(bx, by, bx + step * 0.56f, by + bh)
                canvas.drawRoundRect(rect, 6f, 6f, if (i < barCount * 0.62) barPaint else dimBarPaint)
            }
        }

        // Crisp MUSE brand footer
        val footerY = cardBottom - 62f
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.accent
            textSize = 34f
            letterSpacing = 0.22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("MUSE", cardRect.left + innerPad, footerY, brandPaint)

        val taglinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textSecondary
            textSize = 26f
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("شنیدن در میوز", cardRect.right - innerPad, footerY, taglinePaint)

        return bitmap
    }

    private fun cardLeft(cardRect: RectF, pad: Float): Float = cardRect.left + pad

    private fun drawArtwork(
        canvas: Canvas,
        cover: Bitmap?,
        fallbackTitle: String,
        rect: RectF,
        radius: Float,
        theme: ShareCardTheme,
    ) {
        val path = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(60, Color.red(theme.accent), Color.green(theme.accent), Color.blue(theme.accent))
        }
        canvas.drawRoundRect(rect, radius, radius, bgPaint)

        if (cover != null) {
            canvas.save()
            canvas.clipPath(path)
            val srcRatio = cover.width.toFloat() / cover.height.toFloat()
            val dstRatio = rect.width() / rect.height()
            val drawRect = if (srcRatio > dstRatio) {
                val drawW = rect.height() * srcRatio
                val dx = (drawW - rect.width()) / 2f
                RectF(rect.left - dx, rect.top, rect.right + dx, rect.bottom)
            } else {
                val drawH = rect.width() / srcRatio
                val dy = (drawH - rect.height()) / 2f
                RectF(rect.left, rect.top - dy, rect.right, rect.bottom + dy)
            }
            canvas.drawBitmap(cover, null, drawRect, Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.restore()
        } else {
            val glyph = fallbackTitle.trim().firstOrNull()?.toString().orEmpty().ifEmpty { "♪" }
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.accent
                textSize = rect.width() * 0.36f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val y = rect.centerY() - (paint.descent() + paint.ascent()) / 2f
            canvas.drawText(glyph, rect.centerX(), y, paint)
        }
    }
}
