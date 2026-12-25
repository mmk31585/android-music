package ir.muse.app.data.music

import ir.muse.app.domain.model.Lyrics
import ir.muse.app.domain.model.LyricsLine

object LrcParser {
    private val lineRegex = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]\s*(.*)""")

    fun parse(trackId: String, raw: String?): Lyrics {
        if (raw.isNullOrBlank()) {
            return Lyrics(trackId = trackId, lines = emptyList(), isSynced = false, plainText = "")
        }

        val syncedLines = mutableListOf<LyricsLine>()
        val rawLines = raw.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()

        for (line in rawLines) {
            val match = lineRegex.matchEntire(line) ?: continue
            val min = match.groupValues[1].toLongOrNull() ?: continue
            val sec = match.groupValues[2].toLongOrNull() ?: continue
            val fracStr = match.groupValues[3]
            val fracMs = when (fracStr.length) {
                0 -> 0L
                1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                else -> fracStr.take(3).toLongOrNull() ?: 0L
            }
            val text = match.groupValues[4].trim()
            if (text.isNotEmpty()) {
                syncedLines += LyricsLine(
                    timeMs = (min * 60_000L) + (sec * 1_000L) + fracMs,
                    text = text,
                )
            }
        }

        return if (syncedLines.isNotEmpty()) {
            val sorted = syncedLines.sortedBy { it.timeMs }
            Lyrics(
                trackId = trackId,
                lines = sorted,
                isSynced = true,
                plainText = sorted.joinToString("\n") { it.text },
            )
        } else {
            val plain = rawLines.joinToString("\n")
            Lyrics(
                trackId = trackId,
                lines = rawLines.map { LyricsLine(timeMs = 0L, text = it) },
                isSynced = false,
                plainText = plain,
            )
        }
    }

    fun activeLineIndex(lines: List<LyricsLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var active = 0
        for (i in lines.indices) {
            if (lines[i].timeMs <= positionMs) active = i else break
        }
        return active
    }
}
