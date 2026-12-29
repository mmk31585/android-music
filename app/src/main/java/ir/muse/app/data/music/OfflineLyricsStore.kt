package ir.muse.app.data.music

import android.content.SharedPreferences
import ir.muse.app.domain.model.Lyrics
import ir.muse.app.domain.model.LyricsLine
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

@Serializable
data class CachedLyricsLine(
    val timeMs: Long = 0L,
    val text: String = "",
)

@Serializable
data class CachedLyricsEntry(
    val trackId: String = "",
    val isSynced: Boolean = false,
    val plainText: String = "",
    val lines: List<CachedLyricsLine> = emptyList(),
    val savedAtMs: Long = 0L,
) {
    fun toLyrics(): Lyrics = Lyrics(
        trackId = trackId,
        lines = lines.map { LyricsLine(timeMs = it.timeMs, text = it.text) },
        isSynced = isSynced,
        plainText = plainText.ifBlank { lines.joinToString("\n") { it.text } },
    )
}

/**
 * Lightweight persistent LRU cache (up to [MAX_ENTRIES] tracks) storing both
 * plain and synced LRC lyrics locally so lyrics remain available and synced offline.
 */
class OfflineLyricsStore(
    private val prefs: SharedPreferences? = null,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    },
    private val maxEntries: Int = MAX_ENTRIES,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    companion object {
        const val PREFS_NAME = "muse_offline_lyrics_cache"
        private const val KEY_ENTRIES = "lyrics_lru_v1"
        const val MAX_ENTRIES = 150
    }

    private val lock = Any()
    private val entries = LinkedHashMap<String, CachedLyricsEntry>(32, 0.75f, true)

    init {
        loadFromPrefs()
    }

    private fun loadFromPrefs() {
        val raw = prefs?.getString(KEY_ENTRIES, null)?.takeIf { it.isNotBlank() } ?: return
        val decoded = runCatching {
            json.decodeFromString(ListSerializer(CachedLyricsEntry.serializer()), raw)
        }.getOrDefault(emptyList())
        synchronized(lock) {
            entries.clear()
            // Insert oldest first so iteration order matches access-order LRU.
            decoded
                .sortedBy { it.savedAtMs }
                .takeLast(maxEntries)
                .forEach { entry ->
                    if (entry.trackId.isNotBlank()) {
                        entries[entry.trackId] = entry
                    }
                }
        }
    }

    private fun persistLocked() {
        val snapshot = entries.values
            .sortedByDescending { it.savedAtMs }
            .take(maxEntries)
        runCatching {
            val encoded = json.encodeToString(ListSerializer(CachedLyricsEntry.serializer()), snapshot)
            prefs?.edit()?.putString(KEY_ENTRIES, encoded)?.apply()
        }
    }

    fun save(lyrics: Lyrics) {
        val cleanId = lyrics.trackId.trim()
        if (cleanId.isBlank()) return
        if (lyrics.lines.isEmpty() && lyrics.plainText.isBlank()) return
        val now = clockMs()
        val entry = CachedLyricsEntry(
            trackId = cleanId,
            isSynced = lyrics.isSynced,
            plainText = lyrics.plainText.ifBlank { lyrics.lines.joinToString("\n") { it.text } },
            lines = lyrics.lines.map { CachedLyricsLine(timeMs = it.timeMs.coerceAtLeast(0L), text = it.text) },
            savedAtMs = now,
        )
        synchronized(lock) {
            entries[cleanId] = entry
            evictOverflowLocked()
            persistLocked()
        }
    }

    fun get(trackId: String): Lyrics? {
        val cleanId = trackId.trim()
        if (cleanId.isBlank()) return null
        return synchronized(lock) {
            val entry = entries[cleanId] ?: return@synchronized null
            val touched = entry.copy(savedAtMs = clockMs())
            entries[cleanId] = touched
            touched.toLyrics()
        }
    }

    fun contains(trackId: String): Boolean {
        val cleanId = trackId.trim()
        if (cleanId.isBlank()) return false
        return synchronized(lock) { entries.containsKey(cleanId) }
    }

    fun size(): Int = synchronized(lock) { entries.size }

    fun remove(trackId: String) {
        val cleanId = trackId.trim()
        if (cleanId.isBlank()) return
        synchronized(lock) {
            if (entries.remove(cleanId) != null) {
                persistLocked()
            }
        }
    }

    fun clear() {
        synchronized(lock) {
            entries.clear()
            prefs?.edit()?.remove(KEY_ENTRIES)?.apply()
        }
    }

    private fun evictOverflowLocked() {
        while (entries.size > maxEntries) {
            val oldestKey = entries.values.minByOrNull { it.savedAtMs }?.trackId ?: break
            entries.remove(oldestKey)
        }
    }
}
