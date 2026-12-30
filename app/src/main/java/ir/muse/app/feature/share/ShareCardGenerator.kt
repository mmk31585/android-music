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
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.FileProvider
import ir.muse.app.BuildConfig
import ir.muse.app.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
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
    ROSE(
        label = "رز",
        bgTop = Color.parseColor("#881337"),
        bgBottom = Color.parseColor("#1A0710"),
        cardBg = Color.parseColor("#260E18"),
        accent = Color.parseColor("#FB7185"),
        textPrimary = Color.parseColor("#FFF1F2"),
        textSecondary = Color.parseColor("#FECDD3"),
    ),
    VIOLET(
        label = "بنفش",
        bgTop = Color.parseColor("#4C1D95"),
        bgBottom = Color.parseColor("#0D0817"),
        cardBg = Color.parseColor("#1A102E"),
        accent = Color.parseColor("#C4B5FD"),
        textPrimary = Color.parseColor("#F5F3FF"),
        textSecondary = Color.parseColor("#DDD6FE"),
    ),
    MIDNIGHT(
        label = "شب آبی",
        bgTop = Color.parseColor("#0C4A6E"),
        bgBottom = Color.parseColor("#050B14"),
        cardBg = Color.parseColor("#0E1A2B"),
        accent = Color.parseColor("#38BDF8"),
        textPrimary = Color.parseColor("#F0F9FF"),
        textSecondary = Color.parseColor("#BAE6FD"),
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
    COVER(
        label = "رنگ کاور",
        bgTop = Color.parseColor("#1E293B"),
        bgBottom = Color.parseColor("#07090C"),
        cardBg = Color.parseColor("#121720"),
        accent = Color.parseColor("#2DD4BF"),
        textPrimary = Color.parseColor("#F8FAFC"),
        textSecondary = Color.parseColor("#CBD5E1"),
    ),
}

enum class ShareCardFormat(val label: String, val width: Int, val height: Int) {
    SQUARE("مربع ۱:۱", 1080, 1080),
    POST("کارت ۴:۵", 1080, 1350),
    STORY("استوری ۹:۱۶", 1080, 1920),
}

object ShareCardGenerator {
    val SHARE_WEB_BASE: String
        get() = BuildConfig.WEB_BASE_URL.trimEnd('/')

    internal fun buildTrackShareUrl(baseUrl: String, trackId: String): String {
        val normalizedBase = baseUrl.trim().trimEnd('/')
        val encodedId = URLEncoder.encode(trackId.trim(), "UTF-8").replace("+", "%20")
        return "$normalizedBase/track/$encodedId"
    }

    fun trackShareUrl(track: Track): String = buildTrackShareUrl(SHARE_WEB_BASE, track.id)

    private val RTL_CHAR_REGEX = Regex("[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF\\uFB50-\\uFDFF\\uFE70-\\uFEFF]")
    private val LTR_CHAR_REGEX = Regex("[A-Za-z]")

    /**
     * Counts RTL vs LTR characters (matching frontend `detectTextDirection`).
     * Falls back to `true` (RTL) for neutral/empty strings in this Persian-first app.
     */
    fun isRtlText(text: String): Boolean {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return true
        val rtlCount = RTL_CHAR_REGEX.findAll(cleaned).count()
        val ltrCount = LTR_CHAR_REGEX.findAll(cleaned).count()
        if (rtlCount == 0 && ltrCount > 0) return false
        if (ltrCount == 0 && rtlCount > 0) return true
        if (rtlCount == 0 && ltrCount == 0) return true
        return rtlCount >= ltrCount
    }

    internal data class LyricCardMetrics(
        val innerPad: Float,
        val miniArt: Float,
        val verticalGap: Float,
        val quoteGap: Float,
        val waveformReserve: Float,
        val footerReserve: Float,
        val minHeight: Float,
    )

    internal fun computeLyricCardMetrics(
        lineCount: Int,
        includeWaveform: Boolean,
        compactPadding: Boolean,
    ): LyricCardMetrics {
        val singleLine = lineCount <= 1
        return when {
            singleLine -> LyricCardMetrics(
                innerPad = if (compactPadding) 40f else 50f,
                miniArt = if (compactPadding) 108f else 120f,
                verticalGap = if (compactPadding) 28f else 38f,
                quoteGap = 14f,
                waveformReserve = if (includeWaveform) 96f else 0f,
                footerReserve = if (compactPadding) 88f else 104f,
                minHeight = if (compactPadding) 380f else 430f,
            )
            else -> LyricCardMetrics(
                innerPad = if (compactPadding) 46f else 60f,
                miniArt = if (compactPadding) 112f else 128f,
                verticalGap = if (compactPadding) 34f else 50f,
                quoteGap = 18f,
                waveformReserve = if (includeWaveform) 112f else 0f,
                footerReserve = if (compactPadding) 96f else 116f,
                minHeight = 480f,
            )
        }
    }

    fun shareText(track: Track, lyricQuote: String? = null): String = buildString {
        if (!lyricQuote.isNullOrBlank()) {
            append("«")
            append(lyricQuote.trim())
            append("»\n\n")
        }
        append("🎵 ")
        append(track.title)
        if (track.artistName.isNotBlank()) {
            append(" — ")
            append(track.artistName)
        }
        append("\n✨ همین الان در میوز بشنو:\n")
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
        compactPadding: Boolean = false,
        customAccent: Int? = null,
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
            compactPadding = compactPadding,
            customAccent = customAccent,
        )

        val dir = File(context.cacheDir, "shared_cards").apply { mkdirs() }
        // Clean stale exports older than 1 hour
        dir.listFiles()?.forEach { old ->
            if (old.isFile && System.currentTimeMillis() - old.lastModified() > 3_600_000L) {
                old.delete()
            }
        }
        val file = File(dir, "muse_share_${track.id}_${format.name.lowercase()}.jpg")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 98, out)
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
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, shareText(track, lyricQuote))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "اشتراک‌گذاری کارت آهنگ"))
        }
    }

    fun launchInstagramStory(context: Context, uri: Uri, track: Track, lyricQuote: String?) {
        val storyIntent = Intent("com.instagram.share.ADD_TO_STORY").apply {
            setDataAndType(uri, "image/jpeg")
            putExtra("content_url", trackShareUrl(track))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launched = runCatching {
            context.startActivity(storyIntent)
            true
        }.getOrDefault(false)
        if (!launched) {
            launchImageShare(context, uri, track, lyricQuote)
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
        compactPadding: Boolean = false,
        customAccent: Int? = null,
    ): Bitmap {
        val w = format.width
        val h = format.height
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Resolve dynamic palette from cover bitmap when COVER theme is selected
        val (baseBgTop, baseBgBottom, baseAccent) = if (theme == ShareCardTheme.COVER && cover != null) {
            extractDynamicColors(cover)
        } else {
            Triple(theme.bgTop, theme.bgBottom, theme.accent)
        }
        val effectiveBgTop = baseBgTop
        val effectiveBgBottom = baseBgBottom
        val effectiveAccent = customAccent ?: baseAccent

        // Full-bleed gradient background
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                effectiveBgTop, effectiveBgBottom, Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        // Soft full-bleed darkened cover ambience behind the card for rich Story/Post depth
        if (cover != null) {
            val tiny = Bitmap.createScaledBitmap(cover, 24, 24, true)
            val ambientPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = if (theme == ShareCardTheme.LIGHT) 38 else 72
            }
            val srcRatio = tiny.width.toFloat() / tiny.height.toFloat()
            val dstRatio = w.toFloat() / h.toFloat()
            val ambientRect = if (srcRatio > dstRatio) {
                val drawW = h * srcRatio
                val dx = (drawW - w) / 2f
                RectF(-dx, 0f, w + dx, h.toFloat())
            } else {
                val drawH = w / srcRatio
                val dy = (drawH - h) / 2f
                RectF(0f, -dy, w.toFloat(), h + dy)
            }
            canvas.drawBitmap(tiny, null, ambientRect, ambientPaint)
            tiny.recycle()
        }

        // Subtle vignette overlay for text contrast
        val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(if (theme == ShareCardTheme.LIGHT) 18 else 96, 0, 0, 0)
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), vignettePaint)

        // Elevated rounded inner card (Spotify/SoundCloud style)
        // Dynamically size the card height when lyrics are included so 1-line quotes
        // never leave awkward empty space inside the card.
        val cardMarginX = 76f
        val quoteLines = lyricQuote
            ?.split('\n')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()
        val hasQuote = quoteLines.isNotEmpty()
        val metrics = computeLyricCardMetrics(
            lineCount = quoteLines.size,
            includeWaveform = includeWaveform,
            compactPadding = compactPadding,
        )
        val innerPad = if (hasQuote) metrics.innerPad else if (compactPadding) 46f else 64f

        val quoteWidth = (w - cardMarginX * 2 - innerPad * 2).toInt()
        val quoteLen = lyricQuote?.length ?: 0
        val quoteFontSize = when {
            !hasQuote -> 50f
            quoteLines.size == 1 && quoteLen <= 42 -> 56f
            quoteLen > 130 || quoteLines.size >= 5 -> 38f
            quoteLen > 90 || quoteLines.size >= 4 -> 42f
            else -> 48f
        }
        val quotePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textPrimary
            textSize = quoteFontSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val quoteLayouts = quoteLines.map { line ->
            val rtl = isRtlText(line)
            // In StaticLayout, ALIGN_NORMAL aligns to the paragraph's reading start:
            // RIGHT for RTL paragraphs and LEFT for LTR paragraphs.
            StaticLayout.Builder.obtain(line, 0, line.length, quotePaint, quoteWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setTextDirection(if (rtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR)
                .setLineSpacing(8f, 1.15f)
                .setMaxLines(3)
                .build()
        }
        val quoteGap = metrics.quoteGap
        val totalQuoteHeight = if (quoteLayouts.isEmpty()) 0f else {
            quoteLayouts.sumOf { it.height }.toFloat() + quoteGap * (quoteLayouts.size - 1)
        }

        val maxCardTop = if (format == ShareCardFormat.STORY) 210f else if (format == ShareCardFormat.SQUARE) 72f else 96f
        val maxCardBottom = h - maxCardTop
        val cardTop: Float
        val cardBottom: Float
        if (hasQuote) {
            val desiredHeight = (
                metrics.innerPad +
                    metrics.miniArt +
                    metrics.verticalGap +
                    totalQuoteHeight +
                    metrics.verticalGap +
                    metrics.waveformReserve +
                    metrics.footerReserve
                ).coerceIn(metrics.minHeight, maxCardBottom - maxCardTop)
            cardTop = (h - desiredHeight) / 2f
            cardBottom = cardTop + desiredHeight
        } else {
            cardTop = maxCardTop
            cardBottom = maxCardBottom
        }

        val cardRect = RectF(cardMarginX, cardTop, w - cardMarginX, cardBottom)
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (theme == ShareCardTheme.COVER) Color.argb(232, 16, 20, 28) else theme.cardBg
            setShadowLayer(56f, 0f, 28f, Color.argb(145, 0, 0, 0))
        }
        canvas.drawRoundRect(cardRect, 56f, 56f, cardPaint)

        // Accent top border glow
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = Color.argb(90, Color.red(effectiveAccent), Color.green(effectiveAccent), Color.blue(effectiveAccent))
        }
        canvas.drawRoundRect(cardRect, 56f, 56f, borderPaint)

        var cursorY = cardTop + innerPad

        // Cover artwork row (large centered if no lyric quote, compact header if lyric quote is featured)
        if (!hasQuote) {
            val artSize = (cardRect.width() - innerPad * 2).coerceAtMost(620f)
            val artLeft = (w - artSize) / 2f
            val artRect = RectF(artLeft, cursorY, artLeft + artSize, cursorY + artSize)
            drawArtwork(canvas, cover, track.title, artRect, 36f, theme)
            cursorY += artSize + 52f

            // Track title
            val titleRtl = isRtlText(track.title)
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.textPrimary
                textSize = 54f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val titleLayout = StaticLayout.Builder.obtain(
                track.title, 0, track.title.length, titlePaint, (cardRect.width() - innerPad * 2).toInt(),
            )
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setTextDirection(if (titleRtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR)
                .setMaxLines(2)
                .build()
            canvas.save()
            canvas.translate(cardLeft(cardRect, innerPad), cursorY)
            titleLayout.draw(canvas)
            canvas.restore()
            cursorY += titleLayout.height + 16f

            // Artist name
            val artistText = track.artistName.ifBlank { "MUSE" }
            val artistRtl = isRtlText(artistText)
            val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.textSecondary
                textSize = 36f
            }
            val artistLayout = StaticLayout.Builder.obtain(
                artistText, 0, artistText.length, artistPaint, (cardRect.width() - innerPad * 2).toInt(),
            )
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setTextDirection(if (artistRtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR)
                .setMaxLines(1)
                .build()
            canvas.save()
            canvas.translate(cardLeft(cardRect, innerPad), cursorY)
            artistLayout.draw(canvas)
            canvas.restore()
            cursorY += artistLayout.height + 44f
        } else {
            // Compact Spotify-style header: mini cover + title + artist (auto BiDi)
            val headerRtl = isRtlText(quoteLines.first())
            val miniArt = metrics.miniArt
            val artRect = if (headerRtl) {
                RectF(cardRect.right - innerPad - miniArt, cursorY, cardRect.right - innerPad, cursorY + miniArt)
            } else {
                RectF(cardRect.left + innerPad, cursorY, cardRect.left + innerPad + miniArt, cursorY + miniArt)
            }
            drawArtwork(canvas, cover, track.title, artRect, 24f, theme)

            val metaWidth = (cardRect.width() - innerPad * 2 - miniArt - 28f).toInt()
            val metaLeft = if (headerRtl) cardRect.left + innerPad else artRect.right + 28f
            val titleRtl = isRtlText(track.title)
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.textPrimary
                textSize = 40f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val titleLayout = StaticLayout.Builder.obtain(
                track.title, 0, track.title.length, titlePaint, metaWidth,
            )
                .setAlignment(if (headerRtl == titleRtl) Layout.Alignment.ALIGN_NORMAL else Layout.Alignment.ALIGN_OPPOSITE)
                .setTextDirection(if (titleRtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR)
                .setMaxLines(1)
                .build()
            canvas.save()
            canvas.translate(metaLeft, cursorY + (miniArt * 0.14f))
            titleLayout.draw(canvas)
            canvas.restore()

            val artistText = track.artistName.ifBlank { "MUSE" }
            val artistRtl = isRtlText(artistText)
            val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.textSecondary
                textSize = 30f
            }
            val artistLayout = StaticLayout.Builder.obtain(
                artistText, 0, artistText.length, artistPaint, metaWidth,
            )
                .setAlignment(if (headerRtl == artistRtl) Layout.Alignment.ALIGN_NORMAL else Layout.Alignment.ALIGN_OPPOSITE)
                .setTextDirection(if (artistRtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR)
                .setMaxLines(1)
                .build()
            canvas.save()
            canvas.translate(metaLeft, cursorY + (miniArt * 0.56f))
            artistLayout.draw(canvas)
            canvas.restore()

            cursorY += miniArt + metrics.verticalGap

            // Featured lyric quote block — each line uses its own BiDi direction (EN LTR / FA RTL)
            var ly = cursorY
            quoteLayouts.forEachIndexed { idx, layout ->
                canvas.save()
                canvas.translate(cardRect.left + innerPad, ly)
                layout.draw(canvas)
                canvas.restore()
                ly += layout.height + if (idx < quoteLayouts.lastIndex) quoteGap else 0f
            }
            cursorY = ly
        }

        // Optional SoundCloud-style waveform strip
        if (includeWaveform) {
            val footerReserve = if (hasQuote) metrics.footerReserve else 120f
            val waveHeight = if (hasQuote && quoteLines.size == 1) 52f else 64f
            val waveTop = cardBottom - footerReserve - waveHeight - 8f
            val barCount = 42
            val waveLeft = cardRect.left + innerPad
            val waveWidth = cardRect.width() - innerPad * 2
            val step = waveWidth / barCount
            val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = effectiveAccent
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
        val footerY = if (hasQuote && quoteLines.size == 1 && compactPadding) {
            cardBottom - 40f
        } else if (hasQuote && quoteLines.size == 1) {
            cardBottom - 48f
        } else {
            cardBottom - 62f
        }
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = effectiveAccent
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

    private fun extractDynamicColors(cover: Bitmap): Triple<Int, Int, Int> {
        val sample = Bitmap.createScaledBitmap(cover, 16, 16, true)
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var count = 0L
        var bestAccent = Color.parseColor("#2DD4BF")
        var bestSat = -1f
        val hsv = FloatArray(3)
        for (y in 0 until sample.height) {
            for (x in 0 until sample.width) {
                val px = sample.getPixel(x, y)
                rSum += Color.red(px)
                gSum += Color.green(px)
                bSum += Color.blue(px)
                count++
                Color.colorToHSV(px, hsv)
                if (hsv[2] > 0.35f && hsv[1] > bestSat) {
                    bestSat = hsv[1]
                    bestAccent = px
                }
            }
        }
        sample.recycle()
        val avgR = (rSum / maxOf(1L, count)).toInt()
        val avgG = (gSum / maxOf(1L, count)).toInt()
        val avgB = (bSum / maxOf(1L, count)).toInt()
        val bgTop = Color.rgb((avgR * 0.55f).toInt(), (avgG * 0.55f).toInt(), (avgB * 0.55f).toInt())
        val bgBottom = Color.rgb((avgR * 0.14f).toInt(), (avgG * 0.14f).toInt(), (avgB * 0.14f).toInt())
        return Triple(bgTop, bgBottom, bestAccent)
    }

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
