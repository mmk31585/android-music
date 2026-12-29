package ir.muse.app.data.music

import android.content.SharedPreferences
import ir.muse.app.domain.model.Track
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

@Serializable
data class CachedTrackEntry(
    val id: String = "",
    val title: String = "",
    val artistId: String = "",
    val artistName: String = "",
    val albumId: String = "",
    val albumTitle: String? = null,
    val coverUrl: String? = null,
    val durationSeconds: Int = 0,
    val streamUrl: String? = null,
    val lastPlayedAtMs: Long = 0L,
    val cachedBytes: Long = 0L,
) {
    fun toTrack(): Track = Track(
        id = id,
        title = title,
        artistId = artistId,
        artistName = artistName,
        albumId = albumId,
        albumTitle = albumTitle,
        coverUrl = coverUrl,
        durationSeconds = durationSeconds,
        streamUrl = streamUrl,
    )
}

/**
 * Lightweight persistent LRU metadata index (up to [MAX_ENTRIES] played tracks)
 * cross-referenced against Media3 SimpleCache cached bytes so the UI can surface
 * genuinely playable offline tracks without hitting the network.
 */
class OfflineTrackStore(
    private val prefs: SharedPreferences? = null,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    },
    private val cachedBytesProvider: (trackId: String) -> Long = { 0L },
    private val minCachedBytes: Long = DEFAULT_MIN_CACHED_BYTES,
    private val maxEntries: Int = MAX_ENTRIES,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    companion object {
        const val PREFS_NAME = "muse_offline_track_index"
        private const val KEY_ENTRIES = "lru_entries_v1"
        const val MAX_ENTRIES = 100
        const val DEFAULT_MIN_CACHED_BYTES = 32L * 1024L
    }

    private val lock = Any()
    private val entries = LinkedHashMap<String, CachedTrackEntry>(32, 0.75f, false)

    private val _offlineTracks = MutableStateFlow<List<Track>>(emptyList())
    val offlineTracks: StateFlow<List<Track>> = _offlineTracks.asStateFlow()

    init {
        loadFromPrefs()
        _offlineTracks.value = synchronized(lock) { computePlayableLocked() }
    }

    private fun sanitizeStreamUrl(url: String?): String? {
        val trimmed = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val lower = trimmed.lowercase()
        val isPresigned = lower.contains("x-amz-expires=") ||
            lower.contains("x-amz-signature=") ||
            lower.contains("x-amz-security-token=")
        return if (isPresigned) null else trimmed
    }

    private fun loadFromPrefs() {
        val raw = prefs?.getString(KEY_ENTRIES, null)?.takeIf { it.isNotBlank() } ?: return
        val decoded = runCatching {
            json.decodeFromString(ListSerializer(CachedTrackEntry.serializer()), raw)
        }.getOrDefault(emptyList())
        synchronized(lock) {
            entries.clear()
            decoded
                .sortedByDescending { it.lastPlayedAtMs }
                .take(maxEntries)
                .forEach { entry ->
                    if (entry.id.isNotBlank()) {
                        entries[entry.id] = entry
                    }
                }
        }
    }

    private fun persistLocked() {
        val snapshot = entries.values
            .sortedByDescending { it.lastPlayedAtMs }
            .take(maxEntries)
        runCatching {
            val encoded = json.encodeToString(ListSerializer(CachedTrackEntry.serializer()), snapshot)
            prefs?.edit()?.putString(KEY_ENTRIES, encoded)?.apply()
        }
    }

    fun recordPlayed(track: Track) {
        if (track.id.isBlank()) return
        val now = clockMs()
        val cachedNow = runCatching { cachedBytesProvider(track.id) }.getOrDefault(0L)
        val playableList = synchronized(lock) {
            val existing = entries.remove(track.id)
            val entry = CachedTrackEntry(
                id = track.id,
                title = track.title.ifBlank { existing?.title.orEmpty() },
                artistId = track.artistId.ifBlank { existing?.artistId.orEmpty() },
                artistName = track.artistName.ifBlank { existing?.artistName.orEmpty() },
                albumId = track.albumId.ifBlank { existing?.albumId.orEmpty() },
                albumTitle = track.albumTitle ?: existing?.albumTitle,
                coverUrl = track.coverUrl ?: existing?.coverUrl,
                durationSeconds = if (track.durationSeconds > 0) track.durationSeconds else (existing?.durationSeconds ?: 0),
                streamUrl = sanitizeStreamUrl(track.streamUrl) ?: existing?.streamUrl,
                lastPlayedAtMs = now,
                cachedBytes = maxOf(cachedNow, existing?.cachedBytes ?: 0L),
            )
            // Re-insert so iteration order reflects insertion order; evict oldest beyond maxEntries.
            entries[entry.id] = entry
            if (entries.size > maxEntries) {
                val oldestIds = entries.values
                    .sortedBy { it.lastPlayedAtMs }
                    .take(entries.size - maxEntries)
                    .map { it.id }
                oldestIds.forEach { entries.remove(it) }
            }
            persistLocked()
            computePlayableLocked()
        }
        _offlineTracks.value = playableList
    }

    /**
     * Re-checks every indexed track against Media3 SimpleCache cached bytes.
     * Drops stale cachedBytes values if SimpleCache evicted the underlying audio file.
     */
    fun refresh(): List<Track> {
        val playableList = synchronized(lock) {
            var changed = false
            val updated = entries.values.toList()
            updated.forEach { entry ->
                val actualBytes = runCatching { cachedBytesProvider(entry.id) }.getOrDefault(0L)
                if (actualBytes != entry.cachedBytes) {
                    entries[entry.id] = entry.copy(cachedBytes = actualBytes)
                    changed = true
                }
            }
            if (changed) {
                persistLocked()
            }
            computePlayableLocked()
        }
        _offlineTracks.value = playableList
        return playableList
    }

    private fun computePlayableLocked(): List<Track> {
        return entries.values
            .filter { it.cachedBytes >= minCachedBytes }
            .sortedByDescending { it.lastPlayedAtMs }
            .map { it.toTrack() }
    }

    fun getPlayableTracks(): List<Track> = refresh()

    fun isTrackCached(trackId: String): Boolean {
        if (trackId.isBlank()) return false
        val actualBytes = runCatching { cachedBytesProvider(trackId) }.getOrDefault(0L)
        return actualBytes >= minCachedBytes
    }

    fun indexedCount(): Int = synchronized(lock) { entries.size }

    fun clear() {
        synchronized(lock) {
            entries.clear()
            prefs?.edit()?.remove(KEY_ENTRIES)?.apply()
        }
        _offlineTracks.value = emptyList()
    }
}
