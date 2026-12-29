package ir.muse.app.domain.model

import androidx.annotation.DrawableRes
import ir.muse.app.R

data class User(
    val id: String = "",
    val username: String = "",
    val displayName: String = "",
    val email: String? = null,
    val phone: String? = null,
    val bio: String = "",
    val avatarUrl: String? = null,
    val role: String = "user",
    val followersCount: Int = 0,
    val followingCount: Int = 0,
    val playlistsCount: Int = 0,
    val likedTracksCount: Int = 0,
)

/**
 * Resolves relative media/avatar URLs (e.g. `/uploads/...`, `/assets/...`, `/api/...`)
 * against the API base URL origin while leaving absolute http(s) URLs untouched.
 */
fun resolveAssetUrl(rawUrl: String?, apiBaseUrl: String): String? {
    val clean = rawUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    if (clean.startsWith("http://", ignoreCase = true) ||
        clean.startsWith("https://", ignoreCase = true)
    ) {
        return clean
    }
    if (clean.startsWith("//")) return "https:$clean"
    val origin = apiBaseUrl.trim()
        .substringBefore("/api/")
        .trimEnd('/')
    if (origin.isEmpty()) return clean
    return if (clean.startsWith("/")) "$origin$clean" else "$origin/$clean"
}

/**
 * Computes 1–2 character initials for avatar fallbacks from displayName or username.
 */
fun avatarInitials(displayName: String?, username: String?): String {
    val source = displayName?.trim()?.takeIf { it.isNotEmpty() }
        ?: username?.trim()?.takeIf { it.isNotEmpty() }
        ?: return "م"
    val parts = source.split(Regex("\\s+")).filter { it.isNotBlank() }
    return when {
        parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase()
        else -> source.take(2).uppercase()
    }
}

/**
 * Checks whether two avatar URLs refer to the same asset, matching both
 * relative server paths (e.g. `/assets/avatars/...`) and normalized full URLs.
 */
fun avatarUrlsMatch(selectedUrl: String?, candidateServerUrl: String): Boolean {
    val selected = selectedUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return false
    val candidate = candidateServerUrl.trim()
    return selected == candidate || selected.endsWith(candidate)
}

data class PresetAvatar(
    val id: String,
    val name: String,
    val subtitle: String,
    val serverUrl: String,
    @DrawableRes val drawableRes: Int,
    val accentHex: Long,
)

val PRESET_AVATARS: List<PresetAvatar> = listOf(
    PresetAvatar(
        id = "nava",
        name = "نوا",
        subtitle = "شب‌شنو",
        serverUrl = "/assets/avatars/muse_avatar_01_headphones_lavender.png",
        drawableRes = R.drawable.avatar_nava,
        accentHex = 0xFFA78BFA,
    ),
    PresetAvatar(
        id = "ava",
        name = "آوا",
        subtitle = "ریتم‌ساز",
        serverUrl = "/assets/avatars/muse_avatar_02_sunglasses_coral.png",
        drawableRes = R.drawable.avatar_ava,
        accentHex = 0xFFFB7185,
    ),
    PresetAvatar(
        id = "soroush",
        name = "سروش",
        subtitle = "موجِ آرام",
        serverUrl = "/assets/avatars/muse_avatar_03_earbuds_mint.png",
        drawableRes = R.drawable.avatar_soroush,
        accentHex = 0xFF2DD4BF,
    ),
    PresetAvatar(
        id = "taraneh",
        name = "ترانه",
        subtitle = "دلنشین",
        serverUrl = "/assets/avatars/muse_avatar_04_bun_glasses_peach.png",
        drawableRes = R.drawable.avatar_taraneh,
        accentHex = 0xFFFBBF24,
    ),
    PresetAvatar(
        id = "kian",
        name = "کیان",
        subtitle = "بیت‌باز",
        serverUrl = "/assets/avatars/muse_avatar_05_beanie_sky.png",
        drawableRes = R.drawable.avatar_kian,
        accentHex = 0xFF38BDF8,
    ),
)

data class Track(
    val id: String,
    val title: String,
    val artistId: String = "",
    val artistName: String = "",
    val albumId: String = "",
    val albumTitle: String? = null,
    val coverUrl: String? = null,
    val durationSeconds: Int = 0,
    val streamUrl: String? = null,
    val isLiked: Boolean = false,
)

data class Album(
    val id: String,
    val title: String,
    val artistId: String = "",
    val artistName: String = "",
    val coverUrl: String? = null,
    val releaseYear: Int? = null,
    val albumType: String = "album",
)

data class Artist(
    val id: String,
    val name: String,
    val imageUrl: String? = null,
    val bio: String? = null,
    val followersCount: Int = 0,
    val monthlyListeners: Long = 0L,
    val isVerified: Boolean = false,
)

data class Playlist(
    val id: String,
    val name: String,
    val description: String = "",
    val coverUrl: String? = null,
    val trackCount: Int = 0,
    val isPublic: Boolean = true,
    val tracks: List<Track> = emptyList(),
)

data class LyricsLine(
    val timeMs: Long,
    val text: String,
)

data class Lyrics(
    val trackId: String,
    val lines: List<LyricsLine>,
    val isSynced: Boolean,
    val plainText: String = "",
)

data class HomeFeedSection(
    val id: String,
    val title: String,
    val titleFa: String? = null,
    val subtitle: String? = null,
    val type: String = "track",
    val reasonCode: String? = null,
    val tasteBreaker: Boolean = false,
    val items: List<Track> = emptyList(),
    val seedTrack: Track? = null,
) {
    val displayTitle: String
        get() = titleFa?.takeIf { it.isNotBlank() } ?: title
}

data class HomeFeed(
    val featured: List<Track> = emptyList(),
    val newReleases: List<Track> = emptyList(),
    val popular: List<Track> = emptyList(),
    val recentlyPlayed: List<Track> = emptyList(),
    val forYou: List<Track> = emptyList(),
    val discoverWeekly: List<Track> = emptyList(),
    val becauseYouListened: List<Track> = emptyList(),
    val becauseSeedTitle: String? = null,
    val sections: List<HomeFeedSection> = emptyList(),
    val tasteBreakerTracks: List<Track> = emptyList(),
    val fromCacheOrOffline: Boolean = false,
)

data class SearchResults(
    val tracks: List<Track> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val albums: List<Album> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
)

enum class ShuffleMode {
    OFF,
    QUEUE,
    CATALOG,
    SIMILAR,
}

enum class RepeatMode {
    OFF,
    ALL,
    ONE,
}

data class PlaybackState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val shuffleMode: ShuffleMode = ShuffleMode.OFF,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val autoQueuedIds: Set<String> = emptySet(),
    val autoplayEnabled: Boolean = true,
    val error: String? = null,
) {
    val progress: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}
