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
    private val removeCachedTrack: (trackId: String) -> Unit = {},
) {
    companion object {
        const val PREFS_NAME = "muse_offline_track_index"
        private const val KEY_ENTRIES = "lru_entries_v1"
        const val MAX_ENTRIES = 500
        const val DEFAULT_MIN_CACHED_BYTES = 32L * 1024L
        const val MAX_CACHE_BYTES = 1024L * 1024L * 1024L
    }

    private val lock = Any()
    private val entries = LinkedHashMap<String, CachedTrackEntry>(32, 0.75f, false)

    private val _offlineTracks = MutableStateFlow<List<Track>>(emptyList())
    val offlineTracks: StateFlow<List<Track>> = _offlineTracks.asStateFlow()

    private val _cachedBytesByTrack = MutableStateFlow<Map<String, Long>>(emptyMap())
    val cachedBytesByTrack: StateFlow<Map<String, Long>> = _cachedBytesByTrack.asStateFlow()

    private val _totalCachedBytes = MutableStateFlow(0L)
    val totalCachedBytes: StateFlow<Long> = _totalCachedBytes.asStateFlow()

    init {
        loadFromPrefs()
        val initial = synchronized(lock) { computeSnapshotLocked() }
        publishSnapshot(initial)
    }

    private data class OfflineSnapshot(
        val tracks: List<Track>,
        val bytesByTrack: Map<String, Long>,
        val totalBytes: Long,
    )

    private fun publishSnapshot(snapshot: OfflineSnapshot) {
        _offlineTracks.value = snapshot.tracks
        _cachedBytesByTrack.value = snapshot.bytesByTrack
        _totalCachedBytes.value = snapshot.totalBytes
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
        val snapshot = synchronized(lock) {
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
            val evictedIds: List<String> = if (entries.size > maxEntries) {
                val oldestIds = entries.values
                    .sortedBy { it.lastPlayedAtMs }
                    .take(entries.size - maxEntries)
                    .map { it.id }
                oldestIds.forEach { entries.remove(it) }
                oldestIds
            } else {
                emptyList()
            }
            persistLocked()
            evictedIds to computeSnapshotLocked()
        }
        snapshot.first.forEach { evictedId -> runCatching { removeCachedTrack(evictedId) } }
        publishSnapshot(snapshot.second)
    }

    /**
     * Re-checks every indexed track against Media3 SimpleCache cached bytes.
     * Drops stale cachedBytes values if SimpleCache evicted the underlying audio file.
     */
    fun refresh(): List<Track> {
        val snapshot = synchronized(lock) {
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
            computeSnapshotLocked()
        }
        publishSnapshot(snapshot)
        return snapshot.tracks
    }

    private fun computeSnapshotLocked(): OfflineSnapshot {
        val playableEntries = entries.values
            .filter { it.cachedBytes >= minCachedBytes }
            .sortedByDescending { it.lastPlayedAtMs }
        val tracks = playableEntries.map { it.toTrack() }
        val bytesMap = LinkedHashMap<String, Long>(playableEntries.size)
        var total = 0L
        playableEntries.forEach { entry ->
            bytesMap[entry.id] = entry.cachedBytes
            total += entry.cachedBytes
        }
        return OfflineSnapshot(
            tracks = tracks,
            bytesByTrack = bytesMap,
            totalBytes = total,
        )
    }

    fun getPlayableTracks(): List<Track> = refresh()

    fun getCachedBytes(trackId: String): Long {
        if (trackId.isBlank()) return 0L
        return synchronized(lock) { entries[trackId]?.cachedBytes ?: 0L }
    }

    fun getTotalCachedBytes(): Long = _totalCachedBytes.value

    fun isTrackCached(trackId: String): Boolean {
        if (trackId.isBlank()) return false
        val actualBytes = runCatching { cachedBytesProvider(trackId) }.getOrDefault(0L)
        return actualBytes >= minCachedBytes
    }

    fun indexedCount(): Int = synchronized(lock) { entries.size }

    /**
     * Removes a single track from the offline index and notifies the optional
     * [removeCachedTrack] hook so callers can evict its underlying Media3 cache entry.
     */
    fun removeTrack(trackId: String): Boolean {
        val cleanId = trackId.trim()
        if (cleanId.isBlank()) return false
        val removedSnapshot = synchronized(lock) {
            val removed = entries.remove(cleanId) ?: return false
            persistLocked()
            removed to computeSnapshotLocked()
        }
        runCatching { removeCachedTrack(cleanId) }
        publishSnapshot(removedSnapshot.second)
        return true
    }

    fun clear() {
        synchronized(lock) {
            entries.clear()
            prefs?.edit()?.remove(KEY_ENTRIES)?.apply()
        }
        publishSnapshot(OfflineSnapshot(emptyList(), emptyMap(), 0L))
    }
}

fun formatCachedBytes(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    return when {
        safe >= 1024L * 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f GB", safe / (1024.0 * 1024.0 * 1024.0))
        safe >= 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f MB", safe / (1024.0 * 1024.0))
        safe >= 1024L -> "${safe / 1024L} KB"
        else -> "$safe B"
    }
}
