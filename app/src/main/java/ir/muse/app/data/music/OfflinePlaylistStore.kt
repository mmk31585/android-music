package ir.muse.app.data.music

import android.content.SharedPreferences
import ir.muse.app.domain.model.Playlist
import ir.muse.app.domain.model.Track
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

@Serializable
data class CachedPlaylistTrack(
    val id: String = "",
    val title: String = "",
    val artistId: String = "",
    val artistName: String = "",
    val albumId: String = "",
    val albumTitle: String? = null,
    val coverUrl: String? = null,
    val durationSeconds: Int = 0,
    val streamUrl: String? = null,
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

@Serializable
data class CachedPlaylistEntry(
    val id: String = "",
    val name: String = "",
    val description: String = "",
    val coverUrl: String? = null,
    val trackCount: Int = 0,
    val isPublic: Boolean = true,
    val tracks: List<CachedPlaylistTrack> = emptyList(),
    val updatedAtMs: Long = 0L,
) {
    fun toPlaylist(): Playlist = Playlist(
        id = id,
        name = name,
        description = description,
        coverUrl = coverUrl,
        trackCount = if (trackCount > 0) trackCount else tracks.size,
        isPublic = isPublic,
        tracks = tracks.map { it.toTrack() },
    )
}

/**
 * Lightweight persistent JSON LRU cache for the user's Library playlists list
 * and recently opened playlist detail snapshots so Library renders immediately
 * without an error screen when offline.
 */
class OfflinePlaylistStore(
    private val prefs: SharedPreferences? = null,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    },
    private val maxDetailEntries: Int = MAX_DETAIL_ENTRIES,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    companion object {
        const val PREFS_NAME = "muse_offline_playlist_cache"
        private const val KEY_PLAYLISTS = "playlists_list_v1"
        private const val KEY_DETAILS = "playlist_details_lru_v1"
        const val MAX_DETAIL_ENTRIES = 50
    }

    private val lock = Any()
    private var cachedList: List<CachedPlaylistEntry> = emptyList()
    private val detailEntries = LinkedHashMap<String, CachedPlaylistEntry>(16, 0.75f, true)

    init {
        loadFromPrefs()
    }

    private fun sanitizeStreamUrl(url: String?): String? {
        val trimmed = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val lower = trimmed.lowercase()
        val isPresigned = lower.contains("x-amz-expires=") ||
            lower.contains("x-amz-signature=") ||
            lower.contains("x-amz-security-token=")
        return if (isPresigned) null else trimmed
    }

    private fun Playlist.toCachedEntry(timestamp: Long): CachedPlaylistEntry = CachedPlaylistEntry(
        id = id,
        name = name,
        description = description,
        coverUrl = coverUrl,
        trackCount = if (trackCount > 0) trackCount else tracks.size,
        isPublic = isPublic,
        tracks = tracks.map { t ->
            CachedPlaylistTrack(
                id = t.id,
                title = t.title,
                artistId = t.artistId,
                artistName = t.artistName,
                albumId = t.albumId,
                albumTitle = t.albumTitle,
                coverUrl = t.coverUrl,
                durationSeconds = t.durationSeconds,
                streamUrl = sanitizeStreamUrl(t.streamUrl),
            )
        },
        updatedAtMs = timestamp,
    )

    private fun loadFromPrefs() {
        val listRaw = prefs?.getString(KEY_PLAYLISTS, null)?.takeIf { it.isNotBlank() }
        val detailsRaw = prefs?.getString(KEY_DETAILS, null)?.takeIf { it.isNotBlank() }
        synchronized(lock) {
            cachedList = if (listRaw != null) {
                runCatching {
                    json.decodeFromString(ListSerializer(CachedPlaylistEntry.serializer()), listRaw)
                }.getOrDefault(emptyList()).filter { it.id.isNotBlank() }
            } else {
                emptyList()
            }
            detailEntries.clear()
            if (detailsRaw != null) {
                runCatching {
                    json.decodeFromString(ListSerializer(CachedPlaylistEntry.serializer()), detailsRaw)
                }.getOrDefault(emptyList())
                    .sortedBy { it.updatedAtMs }
                    .takeLast(maxDetailEntries)
                    .forEach { entry ->
                        if (entry.id.isNotBlank()) {
                            detailEntries[entry.id] = entry
                        }
                    }
            }
        }
    }

    private fun persistListLocked() {
        runCatching {
            val encoded = json.encodeToString(ListSerializer(CachedPlaylistEntry.serializer()), cachedList)
            prefs?.edit()?.putString(KEY_PLAYLISTS, encoded)?.apply()
        }
    }

    private fun persistDetailsLocked() {
        val snapshot = detailEntries.values
            .sortedByDescending { it.updatedAtMs }
            .take(maxDetailEntries)
        runCatching {
            val encoded = json.encodeToString(ListSerializer(CachedPlaylistEntry.serializer()), snapshot)
            prefs?.edit()?.putString(KEY_DETAILS, encoded)?.apply()
        }
    }

    fun savePlaylists(playlists: List<Playlist>) {
        val now = clockMs()
        synchronized(lock) {
            cachedList = playlists.filter { it.id.isNotBlank() }.map { it.toCachedEntry(now) }
            persistListLocked()
        }
    }

    fun getPlaylists(): List<Playlist> = synchronized(lock) {
        cachedList.map { it.toPlaylist() }
    }

    fun savePlaylistDetail(playlist: Playlist) {
        val cleanId = playlist.id.trim()
        if (cleanId.isBlank()) return
        val now = clockMs()
        val entry = playlist.toCachedEntry(now)
        synchronized(lock) {
            detailEntries[cleanId] = entry
            while (detailEntries.size > maxDetailEntries) {
                val oldestKey = detailEntries.values.minByOrNull { it.updatedAtMs }?.id ?: break
                detailEntries.remove(oldestKey)
            }
            persistDetailsLocked()
            val idx = cachedList.indexOfFirst { it.id == cleanId }
            if (idx >= 0) {
                cachedList = cachedList.toMutableList().apply { set(idx, entry) }
                persistListLocked()
            }
        }
    }

    fun getPlaylistDetail(playlistId: String): Playlist? {
        val cleanId = playlistId.trim()
        if (cleanId.isBlank()) return null
        return synchronized(lock) {
            val detail = detailEntries[cleanId]
            if (detail != null) {
                val touched = detail.copy(updatedAtMs = clockMs())
                detailEntries[cleanId] = touched
                return@synchronized touched.toPlaylist()
            }
            cachedList.firstOrNull { it.id == cleanId }?.toPlaylist()
        }
    }

    fun upsertPlaylist(playlist: Playlist) {
        val cleanId = playlist.id.trim()
        if (cleanId.isBlank()) return
        val now = clockMs()
        val entry = playlist.toCachedEntry(now)
        synchronized(lock) {
            val mutable = cachedList.toMutableList()
            val idx = mutable.indexOfFirst { it.id == cleanId }
            if (idx >= 0) {
                mutable[idx] = entry
            } else {
                mutable.add(0, entry)
            }
            cachedList = mutable
            detailEntries[cleanId] = entry
            persistListLocked()
            persistDetailsLocked()
        }
    }

    fun removePlaylist(playlistId: String) {
        val cleanId = playlistId.trim()
        if (cleanId.isBlank()) return
        synchronized(lock) {
            val nextList = cachedList.filterNot { it.id == cleanId }
            val listChanged = nextList.size != cachedList.size
            cachedList = nextList
            val detailRemoved = detailEntries.remove(cleanId) != null
            if (listChanged) persistListLocked()
            if (detailRemoved) persistDetailsLocked()
        }
    }

    fun detailCount(): Int = synchronized(lock) { detailEntries.size }

    fun clear() {
        synchronized(lock) {
            cachedList = emptyList()
            detailEntries.clear()
            prefs?.edit()?.remove(KEY_PLAYLISTS)?.remove(KEY_DETAILS)?.apply()
        }
    }
}
