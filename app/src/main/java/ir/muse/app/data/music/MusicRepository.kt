package ir.muse.app.data.music

import ir.muse.app.domain.model.Album
import ir.muse.app.domain.model.Artist
import ir.muse.app.domain.model.HomeFeed
import ir.muse.app.domain.model.HomeFeedSection
import ir.muse.app.domain.model.Lyrics
import ir.muse.app.domain.model.LyricsLine
import ir.muse.app.domain.model.Playlist
import ir.muse.app.domain.model.SearchResults
import ir.muse.app.domain.model.Track
import ir.muse.app.domain.model.resolveAssetUrl
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URI
import java.net.URLDecoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import retrofit2.HttpException

data class NewReleasesPage(
    val items: List<Track>,
    val hasMore: Boolean,
    val nextCursor: String?,
)

data class ArtistDetailData(
    val artist: Artist,
    val topTracks: List<Track>,
    val albums: List<Album> = emptyList(),
    val similarArtists: List<Artist> = emptyList(),
)

class MusicRepository(
    private val api: MusicApi,
    private val apiBaseUrl: String,
    private val offlineTrackStore: OfflineTrackStore? = null,
    private val offlineLyricsStore: OfflineLyricsStore? = null,
    private val offlinePlaylistStore: OfflinePlaylistStore? = null,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    companion object {
        const val PLAYBACK_CACHE_TTL_MS = 15L * 60L * 1000L
        const val PLAYBACK_CACHE_MAX_ENTRIES = 100
        const val PRESIGN_EXPIRY_SAFETY_BUFFER_MS = 60L * 1000L
    }

    private data class CachedPlaybackTrack(
        val track: Track,
        val expiresAtMs: Long,
    )

    private val lyricsCache = ConcurrentHashMap<String, Lyrics>()
    private val trackMetaCache = ConcurrentHashMap<String, Track>()
    private val playbackCacheLock = Any()
    private val playbackTrackCache = object : LinkedHashMap<String, CachedPlaybackTrack>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedPlaybackTrack>?): Boolean {
            return size > PLAYBACK_CACHE_MAX_ENTRIES
        }
    }
    private val pendingLikeTrackIds = ConcurrentHashMap.newKeySet<String>()
    private val pendingFollowArtistIds = ConcurrentHashMap.newKeySet<String>()
    private val _likedTrackIds = MutableStateFlow<Set<String>>(emptySet())
    val likedTrackIds: StateFlow<Set<String>> = _likedTrackIds.asStateFlow()
    private val _followedArtistIds = MutableStateFlow<Set<String>>(emptySet())
    val followedArtistIds: StateFlow<Set<String>> = _followedArtistIds.asStateFlow()
    private val emptyOfflineTracks = MutableStateFlow<List<Track>>(emptyList())
    val offlineTracks: StateFlow<List<Track>>
        get() = offlineTrackStore?.offlineTracks ?: emptyOfflineTracks
    private val emptyOfflineSizes = MutableStateFlow<Map<String, Long>>(emptyMap())
    val offlineTrackSizes: StateFlow<Map<String, Long>>
        get() = offlineTrackStore?.cachedBytesByTrack ?: emptyOfflineSizes
    private val zeroOfflineBytes = MutableStateFlow(0L)
    val totalOfflineBytes: StateFlow<Long>
        get() = offlineTrackStore?.totalCachedBytes ?: zeroOfflineBytes
    @Volatile private var cachedHomeFeed: HomeFeed? = null
    @Volatile private var cachedSeedCursor: Int = 0

    fun recordOfflineCandidate(track: Track) {
        offlineTrackStore?.recordPlayed(track)
    }

    fun refreshOfflineTracks() {
        offlineTrackStore?.refresh()
    }

    fun getOfflineTracks(): List<Track> = offlineTrackStore?.getPlayableTracks().orEmpty()

    fun removeOfflineTrack(trackId: String): Boolean =
        offlineTrackStore?.removeTrack(trackId) ?: false

    fun trackCoverFallbackUrl(trackId: String): String? {
        val cleanId = trackId.trim()
        if (cleanId.isBlank()) return null
        return "${apiBaseUrl.trimEnd('/')}/player/tracks/$cleanId/cover"
    }

    fun getTrackCachedBytes(trackId: String): Long =
        offlineTrackStore?.getCachedBytes(trackId) ?: 0L

    fun isTrackCachedOffline(trackId: String): Boolean =
        offlineTrackStore?.isTrackCached(trackId) == true

    fun getCachedPlaylists(): List<Playlist> =
        offlinePlaylistStore?.getPlaylists().orEmpty()

    fun getCachedPlaylistDetail(playlistId: String): Playlist? =
        offlinePlaylistStore?.getPlaylistDetail(playlistId)

    /** Optional hook wired by DeviceSyncManager to broadcast like updates to sibling devices over WS. */
    @Volatile var onLikeChanged: ((trackId: String, liked: Boolean) -> Unit)? = null

    fun applyRemoteLikeUpdate(trackId: String, liked: Boolean) {
        _likedTrackIds.value = if (liked) {
            _likedTrackIds.value + trackId
        } else {
            _likedTrackIds.value - trackId
        }
    }

    fun isTrackLiked(trackId: String): Boolean = _likedTrackIds.value.contains(trackId)

    fun isArtistFollowed(artistId: String): Boolean = _followedArtistIds.value.contains(artistId)

    fun clearSessionData() {
        _likedTrackIds.value = emptySet()
        _followedArtistIds.value = emptySet()
        cachedHomeFeed = null
        trackMetaCache.clear()
        synchronized(playbackCacheLock) { playbackTrackCache.clear() }
        offlinePlaylistStore?.clear()
    }

    internal fun playbackTrackCacheSize(): Int = synchronized(playbackCacheLock) { playbackTrackCache.size }

    private fun isPresignedUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.US)
        return lower.contains("x-amz-expires=") ||
            lower.contains("x-amz-signature=") ||
            lower.contains("x-amz-security-token=")
    }

    /**
     * Parses AWS SigV4 `X-Amz-Date` + `X-Amz-Expires` and returns the expiry timestamp in ms,
     * or null when the URL is not a dated SigV4 presigned URL.
     */
    private fun parsePresignExpiryMs(url: String): Long? {
        if (!isPresignedUrl(url)) return null
        val query = runCatching { URI(url).rawQuery }.getOrNull() ?: return null
        if (query.isBlank()) return null
        var amzDate: String? = null
        var amzExpiresSec: Long? = null
        query.split('&').forEach { pair ->
            val eq = pair.indexOf('=')
            if (eq <= 0) return@forEach
            val k = pair.substring(0, eq).lowercase(Locale.US)
            val v = runCatching { URLDecoder.decode(pair.substring(eq + 1), "UTF-8") }.getOrDefault(pair.substring(eq + 1))
            when (k) {
                "x-amz-date" -> amzDate = v.trim()
                "x-amz-expires" -> amzExpiresSec = v.trim().toLongOrNull()
            }
        }
        val dateStr = amzDate?.takeIf { it.isNotBlank() } ?: return null
        val expiresSec = amzExpiresSec?.takeIf { it > 0L } ?: return null
        val signedAtMs = runCatching {
            SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
                isLenient = false
            }.parse(dateStr)?.time
        }.getOrNull() ?: return null
        return signedAtMs + (expiresSec * 1000L)
    }

    private fun isFreshStreamUrl(url: String, nowMs: Long = clockMs()): Boolean {
        if (!isPresignedUrl(url)) return true
        val expiryMs = parsePresignExpiryMs(url) ?: return false
        return expiryMs - nowMs > PRESIGN_EXPIRY_SAFETY_BUFFER_MS
    }

    private fun putPlaybackTrackCache(track: Track) {
        val streamUrl = track.streamUrl?.takeIf { it.isNotBlank() } ?: return
        val now = clockMs()
        val defaultExpiry = now + PLAYBACK_CACHE_TTL_MS
        val expiresAtMs = if (isPresignedUrl(streamUrl)) {
            val presignExpiry = parsePresignExpiryMs(streamUrl) ?: return
            minOf(defaultExpiry, presignExpiry - PRESIGN_EXPIRY_SAFETY_BUFFER_MS)
        } else {
            defaultExpiry
        }
        if (expiresAtMs <= now) return
        synchronized(playbackCacheLock) {
            playbackTrackCache[track.id] = CachedPlaybackTrack(track = track, expiresAtMs = expiresAtMs)
        }
    }

    private fun getCachedPlaybackTrack(trackId: String): Track? {
        val now = clockMs()
        synchronized(playbackCacheLock) {
            val entry = playbackTrackCache[trackId] ?: return null
            if (entry.expiresAtMs <= now) {
                playbackTrackCache.remove(trackId)
                return null
            }
            return entry.track
        }
    }

    private fun isUsableCoverCandidate(raw: String): Boolean {
        val clean = raw.trim()
        if (clean.isEmpty()) return false
        val lower = clean.lowercase(Locale.US)
        if (lower.startsWith("http://") ||
            lower.startsWith("https://") ||
            lower.startsWith("//") ||
            clean.startsWith("/") ||
            lower.startsWith("api/") ||
            lower.startsWith("uploads/") ||
            lower.startsWith("assets/")
        ) {
            return true
        }
        return false
    }

    private fun resolveCoverCandidate(vararg candidates: String?): String? {
        for (raw in candidates) {
            val clean = raw?.trim()?.takeIf { it.isNotEmpty() } ?: continue
            if (isUsableCoverCandidate(clean)) {
                return normalizeUrl(clean)
            }
        }
        return null
    }

    private fun formatArtists(artists: List<TrackArtistDto>, fallbackName: String): String {
        val valid = artists
            .filter { it.name.isNotBlank() }
            .sortedBy { it.position }
        if (valid.isEmpty()) return fallbackName
        val primary = valid.filter {
            it.role.isBlank() || it.role.equals("primary", ignoreCase = true) || it.role.equals("main", ignoreCase = true)
        }.map { it.name.trim() }.distinct()
        val featured = valid.filter {
            it.role.equals("featured", ignoreCase = true) || it.role.equals("feat", ignoreCase = true)
        }.map { it.name.trim() }.distinct()
        val others = valid.filter { artist ->
            val r = artist.role.lowercase()
            r.isNotBlank() && r != "primary" && r != "main" && r != "featured" && r != "feat"
        }.map { it.name.trim() }.distinct()
        val mainNames = if (primary.isNotEmpty()) primary + others else others
        return when {
            mainNames.isNotEmpty() && featured.isNotEmpty() ->
                "${mainNames.joinToString(", ")} feat. ${featured.joinToString(", ")}"
            mainNames.isNotEmpty() -> mainNames.joinToString(", ")
            featured.isNotEmpty() -> featured.joinToString(", ")
            else -> fallbackName
        }
    }

    private fun TrackDto.toDomainOrNull(): Track? {
        val resolvedId = resolvedId()
        if (resolvedId.isBlank()) return null
        val nested = track
        val resolvedTitle = title.ifBlank { nested?.title.orEmpty() }
        val resolvedCover = resolveCoverCandidate(
            coverUrl, coverUrlSnake, coverLarge, coverLargeCamel, coverSmall, coverSmallCamel,
            imageUrl, imageUrlSnake, artworkUrl, artworkUrlSnake, thumbnailUrl, thumbnailUrlSnake,
            coverKey, coverKeySnake,
            nested?.coverUrl, nested?.coverUrlSnake, nested?.coverLarge, nested?.coverLargeCamel,
            nested?.coverSmall, nested?.coverSmallCamel, nested?.imageUrl, nested?.imageUrlSnake,
            nested?.artworkUrl, nested?.artworkUrlSnake, nested?.thumbnailUrl, nested?.thumbnailUrlSnake,
            nested?.coverKey, nested?.coverKeySnake,
        ) ?: trackCoverFallbackUrl(resolvedId)
        val rawStream = listOfNotNull(
            streamUrl, streamUrlSnake, audioUrl, audioUrlSnake,
            nested?.streamUrl, nested?.streamUrlSnake, nested?.audioUrl, nested?.audioUrlSnake,
        ).firstOrNull { it.isNotBlank() && isFreshStreamUrl(it) }
        val resolvedStream = rawStream
            ?.let { normalizeUrl(it) }
            ?: "${apiBaseUrl.trimEnd('/')}/player/tracks/$resolvedId/stream"
        val mergedArtists = artists.ifEmpty { nested?.artists.orEmpty() }
        val fallbackArtistName = listOfNotNull(artistName, artistNameSnake, nested?.artistName, nested?.artistNameSnake)
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
        val resolvedArtistId = listOfNotNull(artistId, artistIdSnake, nested?.artistId, nested?.artistIdSnake)
            .firstOrNull { it.isNotBlank() }
            ?: mergedArtists.sortedBy { it.position }
                .firstOrNull {
                    !it.artistIdSnake.isNullOrBlank() ||
                        !it.artistId.isNullOrBlank() ||
                        !it.id.isNullOrBlank()
                }
                ?.let { it.artistIdSnake ?: it.artistId ?: it.id }
                .orEmpty()
        val resolvedAlbumId = listOfNotNull(albumId, albumIdSnake, nested?.albumId, nested?.albumIdSnake)
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
        val resolvedAlbumTitle = listOfNotNull(albumTitle, albumTitleSnake, nested?.albumTitle, nested?.albumTitleSnake)
            .firstOrNull { it.isNotBlank() }
        val resolvedDuration = durationSeconds ?: durationSnake ?: nested?.durationSeconds ?: nested?.durationSnake ?: 0
        return Track(
            id = resolvedId,
            title = resolvedTitle,
            artistId = resolvedArtistId,
            artistName = formatArtists(mergedArtists, fallbackArtistName),
            albumId = resolvedAlbumId,
            albumTitle = resolvedAlbumTitle,
            coverUrl = resolvedCover,
            durationSeconds = resolvedDuration,
            streamUrl = resolvedStream,
        )
    }

    private fun ArtistDto.toDomain(): Artist = Artist(
        id = resolvedId(),
        name = name,
        imageUrl = resolveCoverCandidate(
            imageUrlSnake,
            imageUrl,
            avatarUrlSnake,
            avatarUrl,
            coverUrlSnake,
            coverUrl,
            photoUrlSnake,
            photoUrl,
            pictureUrlSnake,
            pictureUrl,
            thumbnailUrlSnake,
            thumbnailUrl,
            imageKeySnake,
            imageKey,
        ),
        bio = bio,
        followersCount = followersCount,
        monthlyListeners = monthlyListeners,
        isVerified = isVerified,
    )

    private fun AlbumDto.toDomain(): Album {
        val fallbackArtistId = artists.sortedBy { it.position }
            .firstOrNull {
                !it.artistIdSnake.isNullOrBlank() || !it.artistId.isNullOrBlank() || !it.id.isNullOrBlank()
            }
            ?.let { it.artistIdSnake ?: it.artistId ?: it.id }
            .orEmpty()
        val fallbackArtistName = listOfNotNull(artistNameSnake, artistName).firstOrNull { it.isNotBlank() }.orEmpty()
        return Album(
            id = resolvedId(),
            title = title,
            artistId = listOfNotNull(artistIdSnake, artistId).firstOrNull { it.isNotBlank() } ?: fallbackArtistId,
            artistName = formatArtists(artists, fallbackArtistName),
            coverUrl = resolveCoverCandidate(
                coverUrlSnake,
                coverUrl,
                coverLargeSnake,
                coverLarge,
                coverSmallSnake,
                coverSmall,
                imageUrlSnake,
                imageUrl,
                thumbnailUrlSnake,
                thumbnailUrl,
                coverKeySnake,
                coverKey,
            ),
            releaseYear = releaseYear ?: releaseDateSnake?.take(4)?.toIntOrNull(),
            albumType = (albumTypeSnake ?: albumType)?.takeIf { it.isNotBlank() } ?: "album",
        )
    }

    private fun LikedTrackDto.toDomainOrNull(): Track? {
        val resolvedId = resolvedTrackId()
        if (resolvedId.isBlank() || title.isBlank()) return null
        val rawAudio = audioUrlSnake?.takeIf { it.isNotBlank() && isFreshStreamUrl(it) }
        val resolvedStream = rawAudio?.let { normalizeUrl(it) }
            ?: "${apiBaseUrl.trimEnd('/')}/player/tracks/$resolvedId/stream"
        return Track(
            id = resolvedId,
            title = title,
            artistId = artistIdSnake.orEmpty(),
            artistName = artistNameSnake.orEmpty(),
            albumId = albumIdSnake.orEmpty(),
            albumTitle = albumTitleSnake?.takeIf { it.isNotBlank() },
            coverUrl = resolveCoverCandidate(coverUrlSnake, coverUrl, imageUrlSnake, coverKeySnake)
                ?: trackCoverFallbackUrl(resolvedId),
            durationSeconds = durationSeconds ?: 0,
            streamUrl = resolvedStream,
            isLiked = true,
        )
    }

    private fun PlaylistDto.toDomain(): Playlist {
        val mappedTracks = tracks.mapNotNull { it.toDomainOrNull() }.distinctBy { it.id }
        val resolvedCount = trackCount ?: trackCountSnake ?: 0
        return Playlist(
            id = id,
            name = name ?: title.orEmpty(),
            description = description.orEmpty(),
            coverUrl = resolveCoverCandidate(
                coverUrlSnake,
                coverUrl,
                imageUrlSnake,
                imageUrl,
                thumbnailUrlSnake,
                thumbnailUrl,
                coverKeySnake,
                coverKey,
            ) ?: mappedTracks.firstOrNull { !it.coverUrl.isNullOrBlank() }?.coverUrl,
            trackCount = if (resolvedCount > 0) resolvedCount else mappedTracks.size,
            isPublic = isPublic ?: isPublicSnake ?: true,
            tracks = mappedTracks,
        )
    }

    private fun HomeFeedSectionDto.toDomain(): HomeFeedSection {
        val resolvedTitleFa = (titleFaSnake ?: titleFa)?.takeIf { it.isNotBlank() }
        val resolvedSubtitle = (subtitleFaSnake ?: subtitleFa ?: subtitle)?.takeIf { it.isNotBlank() }
        val resolvedReason = (reasonCodeSnake ?: reasonCode)?.takeIf { it.isNotBlank() }
        val isTasteBreaker = tasteBreaker ||
            id.contains("taste_breaker", ignoreCase = true) ||
            resolvedReason?.contains("taste_breaker", ignoreCase = true) == true
        return HomeFeedSection(
            id = id,
            title = title,
            titleFa = resolvedTitleFa,
            subtitle = resolvedSubtitle,
            type = type,
            reasonCode = resolvedReason,
            tasteBreaker = isTasteBreaker,
            items = items.mapNotNull { it.toDomainOrNull() }.distinctBy { it.id },
            seedTrack = seedTrack?.toDomainOrNull(),
        )
    }

    private fun normalizeUrl(url: String): String =
        resolveAssetUrl(url, apiBaseUrl) ?: url.trim()

    suspend fun getHomeFeed(isGuest: Boolean = false, forceRefresh: Boolean = false): Result<HomeFeed> = runCatching {
        if (!forceRefresh) {
            cachedHomeFeed?.let { return@runCatching it }
        }
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val refreshSeed = cachedSeedCursor++
        val rng = kotlin.random.Random(System.currentTimeMillis() + refreshSeed * 7919L)

        coroutineScope {
            val featuredDef = async {
                runCatching {
                    api.getFeatured(limit = 10).data?.items.orEmpty()
                        .mapNotNull { it.card?.toDomainOrNull() }
                        .distinctBy { it.id }
                }
            }
            val newReleasesDef = async {
                runCatching {
                    api.getNewReleases(limit = 30).data?.items.orEmpty()
                        .mapNotNull { it.toDomainOrNull() }
                        .distinctBy { it.id }
                }
            }
            val popularDef = async {
                runCatching {
                    api.getPopular(limit = 20).data.orEmpty()
                        .mapNotNull { it.toDomainOrNull() }
                        .distinctBy { it.id }
                }
            }
            val recentDef = if (!isGuest) {
                async {
                    runCatching { api.getRecentlyPlayed(limit = 30).data?.items.orEmpty().mapNotNull { it.toDomainOrNull() } }
                }
            } else {
                null
            }
            val forYouDef = if (!isGuest) {
                async {
                    runCatching {
                        api.getForYou(limit = 15, hour = hour, refresh = refreshSeed)
                            .data?.items.orEmpty()
                            .mapNotNull { it.toDomainOrNull() }
                            .distinctBy { it.id }
                    }
                }
            } else {
                null
            }
            val homeSectionsDef = if (!isGuest) {
                async {
                    runCatching {
                        api.getHomeFeedSections(hour = hour, refresh = refreshSeed)
                            .data?.sections.orEmpty()
                            .map { it.toDomain() }
                            .filter { it.items.isNotEmpty() }
                    }
                }
            } else {
                null
            }
            val discoverDef = if (!isGuest) {
                async {
                    runCatching {
                        api.getDiscoverWeekly().data?.tracks.orEmpty()
                            .mapNotNull { it.toDomainOrNull() }
                            .distinctBy { it.id }
                    }
                }
            } else {
                null
            }

            val featuredRes = featuredDef.await()
            val newReleasesRes = newReleasesDef.await()
            val popularRes = popularDef.await()
            val recentRes = recentDef?.await()
            val forYouRes = forYouDef?.await()
            val homeSectionsRes = homeSectionsDef?.await()
            val discoverRes = discoverDef?.await()

            val anyPrimarySuccess = featuredRes.isSuccess ||
                newReleasesRes.isSuccess ||
                popularRes.isSuccess ||
                (recentRes?.isSuccess == true) ||
                (forYouRes?.isSuccess == true) ||
                (homeSectionsRes?.isSuccess == true)

            if (!anyPrimarySuccess) {
                offlineTrackStore?.refresh()
                val stale = cachedHomeFeed
                if (stale != null) {
                    return@coroutineScope stale.copy(fromCacheOrOffline = true)
                }
                val cause = featuredRes.exceptionOrNull()
                    ?: newReleasesRes.exceptionOrNull()
                    ?: popularRes.exceptionOrNull()
                    ?: Exception("خطا در اتصال به سرور")
                throw cause
            }

            val featuredRaw = featuredRes.getOrDefault(emptyList())
            val newReleasesItems = newReleasesRes.getOrDefault(emptyList())
            val popularItems = popularRes.getOrDefault(emptyList())
            val recentRaw = recentRes?.getOrDefault(emptyList()).orEmpty()
            val recentItems = recentRaw.distinctBy { it.id }
            val backendSections = homeSectionsRes?.getOrDefault(emptyList()).orEmpty()
            val discoverRaw = discoverRes?.getOrDefault(emptyList()).orEmpty()

            // Merge /recommendations/for-you with any for_you section from /recommendations/home
            val forYouFromSections = backendSections
                .firstOrNull { it.id.equals("for_you", ignoreCase = true) }
                ?.items
                .orEmpty()
            val forYouRaw = forYouRes?.getOrDefault(emptyList()).orEmpty()
                .ifEmpty { forYouFromSections }

            // Compute repeat play counts from raw recently played list before deduplication
            val playCounts = HashMap<String, Int>()
            recentRaw.forEach { t ->
                playCounts[t.id] = (playCounts[t.id] ?: 0) + 1
            }
            val likedIds = _likedTrackIds.value

            fun hasStrongAffinity(trackId: String, reasonCode: String? = null): Boolean {
                if (likedIds.contains(trackId)) return true
                if ((playCounts[trackId] ?: 0) >= 2) return true
                if (reasonCode.equals("liked_seed", ignoreCase = true) ||
                    reasonCode.equals("repeat_seed", ignoreCase = true)
                ) {
                    return true
                }
                return false
            }

            // Collect taste-breaker tracks exposed by enriched backend sections
            val tasteBreakerFromSections = backendSections
                .filter { it.tasteBreaker }
                .flatMap { it.items }
                .distinctBy { it.id }
                .shuffled(rng)

            // Rotate enriched backend sections cleanly on pull-to-refresh
            val filteredSections = backendSections.filter { sec ->
                if (sec.id.startsWith("because_of_", ignoreCase = true)) {
                    val seedId = sec.seedTrack?.id
                    seedId != null && hasStrongAffinity(seedId, sec.reasonCode)
                } else {
                    true
                }
            }
            val rotatedSections = if (filteredSections.size > 2 && refreshSeed > 0) {
                val shift = refreshSeed % filteredSections.size
                val rotated = filteredSections.drop(shift) + filteredSections.take(shift)
                // Always keep recently_played / for_you anchored near the top
                val anchored = rotated.filter { it.id == "recently_played" || it.id == "for_you" }
                val movable = rotated.filterNot { it.id == "recently_played" || it.id == "for_you" }
                anchored + movable
            } else {
                filteredSections
            }

            // Require repeat or liked affinity before pinning "چون به ... گوش دادید"
            val backendBecauseSection = rotatedSections.firstOrNull {
                it.id.startsWith("because_of_", ignoreCase = true) && it.seedTrack != null
            }
            var chosenSeed: Track? = null
            var similarItems: List<Track> = emptyList()
            if (backendBecauseSection != null && backendBecauseSection.items.isNotEmpty()) {
                chosenSeed = backendBecauseSection.seedTrack
                similarItems = backendBecauseSection.items.shuffled(rng)
            } else if (!isGuest) {
                val affinityCandidates = buildList {
                    addAll(recentItems.filter { likedIds.contains(it.id) })
                    addAll(forYouRaw.filter { likedIds.contains(it.id) })
                    addAll(recentItems.filter { (playCounts[it.id] ?: 0) >= 2 })
                }.distinctBy { it.id }.shuffled(rng)

                for (candidate in affinityCandidates.take(3)) {
                    val found = runCatching {
                        api.getSimilarTracks(candidate.id).data?.items.orEmpty()
                            .filter { it.resolvedId() != candidate.id }
                            .mapNotNull { it.toDomainOrNull() }
                            .distinctBy { it.id }
                    }.getOrDefault(emptyList())
                    if (found.isNotEmpty()) {
                        chosenSeed = candidate
                        similarItems = found.shuffled(rng)
                        break
                    }
                }
            }

            // Rotate recommendation shelves cleanly on each fetch/refresh
            val forYouRotated = if (forYouRaw.size > 2 && refreshSeed > 0) {
                val shift = refreshSeed % forYouRaw.size
                (forYouRaw.drop(shift) + forYouRaw.take(shift)).let { list ->
                    list.take(2) + list.drop(2).shuffled(rng)
                }
            } else if (forYouRaw.size > 2) {
                forYouRaw.take(2) + forYouRaw.drop(2).shuffled(rng)
            } else {
                forYouRaw
            }
            val forYouIds = forYouRotated.map { it.id }.toSet()
            val diversifiedSimilar = similarItems
                .filter { it.id !in forYouIds }
                .ifEmpty { similarItems }
                .shuffled(rng)

            HomeFeed(
                featured = featuredRaw.shuffled(rng),
                newReleases = newReleasesItems,
                popular = popularItems,
                recentlyPlayed = recentItems,
                forYou = forYouRotated,
                discoverWeekly = discoverRaw.shuffled(rng),
                becauseYouListened = diversifiedSimilar,
                becauseSeedTitle = if (diversifiedSimilar.isNotEmpty()) chosenSeed?.title else null,
                sections = rotatedSections,
                tasteBreakerTracks = tasteBreakerFromSections,
                fromCacheOrOffline = false,
            ).also { cachedHomeFeed = it }
        }
    }

    suspend fun getRandomTracks(limit: Int = 20, excludeIds: List<String> = emptyList()): Result<List<Track>> = runCatching {
        val excludeParam = excludeIds.distinct().take(250).takeIf { it.isNotEmpty() }?.joinToString(",")
        api.getRandomTracks(limit = limit, exclude = excludeParam).mapNotNull { it.toDomainOrNull() }.distinctBy { it.id }
    }

    suspend fun recordPlayHistory(
        trackId: String,
        durationSeconds: Int,
        completed: Boolean = false,
        trackDurationMs: Long = 0L,
    ): Result<Unit> = runCatching {
        val resp = api.recordPlay(
            RecordPlayBody(
                trackId = trackId,
                duration = durationSeconds.coerceAtLeast(0),
                completed = completed,
                trackDurationMs = trackDurationMs.coerceAtLeast(0L),
            ),
        )
        if (!resp.isSuccessful) error("HTTP ${resp.code()}")
        Unit
    }

    suspend fun getNewReleasesPage(limit: Int = 50, cursor: String? = null): Result<NewReleasesPage> = runCatching {
        val data = api.getNewReleases(limit = limit, cursor = cursor).data
        val items = data?.items.orEmpty().mapNotNull { it.toDomainOrNull() }.distinctBy { it.id }
        NewReleasesPage(
            items = items,
            hasMore = data != null && data.hasMore && !data.nextCursor.isNullOrBlank(),
            nextCursor = data?.nextCursor,
        )
    }

    suspend fun getSimilarTracks(trackId: String, limit: Int = 20, excludeIds: List<String> = emptyList()): Result<List<Track>> = runCatching {
        val excludeParam = excludeIds.distinct().take(200).takeIf { it.isNotEmpty() }?.joinToString(",")
        api.getSimilarTracks(trackId = trackId, limit = limit, exclude = excludeParam).data?.items.orEmpty()
            .filter { it.resolvedId() != trackId }
            .mapNotNull { it.toDomainOrNull() }
            .distinctBy { it.id }
    }

    suspend fun getPopularTracks(limit: Int = 30): Result<List<Track>> = runCatching {
        api.getPopular(limit = limit).data.orEmpty().mapNotNull { it.toDomainOrNull() }.distinctBy { it.id }
    }

    suspend fun resolvePlaybackTrack(trackId: String, forceRefresh: Boolean = false): Result<Track> = runCatching {
        if (!forceRefresh) {
            getCachedPlaybackTrack(trackId)
                ?.takeIf { !it.streamUrl.isNullOrBlank() }
                ?.let { return@runCatching it }
        }
        val res = api.getPlaybackTrack(trackId)
        val domain = res.data?.toDomainOrNull() ?: error(res.message ?: "آهنگ یافت نشد.")
        if (!domain.streamUrl.isNullOrBlank()) {
            trackMetaCache[trackId] = domain
            putPlaybackTrackCache(domain)
        }
        domain
    }

    /**
     * Resolves full track details resiliently across player and catalog endpoints.
     * Falls back to [seedTrack] or cached metadata when remote endpoints fail (e.g.
     * private/no-audio tracks where `/player/tracks/{id}` returns 404/403).
     */
    suspend fun getTrackDetail(trackId: String, seedTrack: Track? = null): Result<Track> = runCatching {
        val cleanId = trackId.trim().ifBlank { seedTrack?.id?.trim().orEmpty() }
        if (cleanId.isBlank()) {
            return@runCatching seedTrack ?: error("شناسه آهنگ نامعتبر است.")
        }

        val playback = runCatching { api.getPlaybackTrack(cleanId).data?.toDomainOrNull() }.getOrNull()
        val catalog = if (playback == null || playback.artistId.isBlank() || playback.albumId.isBlank() || playback.coverUrl.isNullOrBlank()) {
            runCatching { api.getCatalogTrack(cleanId).toDomainOrNull() }.getOrNull()
        } else {
            null
        }

        val merged = when {
            playback != null && catalog != null -> playback.copy(
                title = playback.title.ifBlank { catalog.title },
                artistId = playback.artistId.ifBlank { catalog.artistId },
                artistName = playback.artistName.ifBlank { catalog.artistName },
                albumId = playback.albumId.ifBlank { catalog.albumId },
                albumTitle = playback.albumTitle ?: catalog.albumTitle,
                coverUrl = playback.coverUrl ?: catalog.coverUrl,
                durationSeconds = if (playback.durationSeconds > 0) playback.durationSeconds else catalog.durationSeconds,
                streamUrl = playback.streamUrl?.takeIf { it.isNotBlank() } ?: catalog.streamUrl,
                isLiked = _likedTrackIds.value.contains(cleanId),
            )
            playback != null -> playback.copy(isLiked = _likedTrackIds.value.contains(cleanId))
            catalog != null -> catalog.copy(isLiked = _likedTrackIds.value.contains(cleanId))
            else -> null
        }

        val resolved = merged?.let { fresh ->
            if (seedTrack == null) fresh else fresh.copy(
                title = fresh.title.ifBlank { seedTrack.title },
                artistId = fresh.artistId.ifBlank { seedTrack.artistId },
                artistName = fresh.artistName.ifBlank { seedTrack.artistName },
                albumId = fresh.albumId.ifBlank { seedTrack.albumId },
                albumTitle = fresh.albumTitle ?: seedTrack.albumTitle,
                coverUrl = fresh.coverUrl ?: seedTrack.coverUrl,
                durationSeconds = if (fresh.durationSeconds > 0) fresh.durationSeconds else seedTrack.durationSeconds,
                streamUrl = fresh.streamUrl?.takeIf { it.isNotBlank() } ?: seedTrack.streamUrl,
            )
        } ?: trackMetaCache[cleanId] ?: seedTrack ?: error("آهنگ یافت نشد.")

        if (resolved.id.isNotBlank()) {
            trackMetaCache[resolved.id] = resolved
        }
        resolved
    }

    suspend fun getLyrics(trackId: String): Result<Lyrics> {
        lyricsCache[trackId]?.let { return Result.success(it) }
        return try {
            val dto = api.getTrackLyrics(trackId).data
            if (dto != null && dto.lines.isNotEmpty()) {
                val mapped = dto.lines
                    .filter { it.text.isNotBlank() }
                    .map { LyricsLine(timeMs = (it.timeSeconds * 1000.0).toLong().coerceAtLeast(0L), text = it.text.trim()) }
                if (mapped.isNotEmpty()) {
                    val synced = !dto.type.equals("plain", ignoreCase = true) &&
                        (dto.isSynced || dto.type.equals("lrc", ignoreCase = true)) &&
                        mapped.any { it.timeMs > 0L }
                    val result = Lyrics(
                        trackId = trackId,
                        lines = mapped,
                        isSynced = synced,
                        plainText = mapped.joinToString("\n") { it.text },
                    )
                    lyricsCache[trackId] = result
                    offlineLyricsStore?.save(result)
                    return Result.success(result)
                }
            }
            val raw = dto?.lrcContent ?: dto?.content ?: dto?.plainText
            val parsed = LrcParser.parse(trackId, raw)
            if (parsed.lines.isNotEmpty()) {
                lyricsCache[trackId] = parsed
                offlineLyricsStore?.save(parsed)
                return Result.success(parsed)
            }
            // Fall back to persistent offline lyrics if API returned empty
            offlineLyricsStore?.get(trackId)?.let { cached ->
                lyricsCache[trackId] = cached
                return Result.success(cached)
            }
            Result.success(parsed)
        } catch (err: Throwable) {
            if (err is kotlinx.coroutines.CancellationException) throw err
            offlineLyricsStore?.get(trackId)?.let { cached ->
                lyricsCache[trackId] = cached
                return Result.success(cached)
            }
            Result.failure(err)
        }
    }

    suspend fun search(query: String): Result<SearchResults> = runCatching {
        val data = api.search(query.trim()).data ?: SearchResponseDto()
        SearchResults(
            tracks = data.tracks.mapNotNull { it.toDomainOrNull() }.distinctBy { it.id },
            artists = data.artists.map { it.toDomain() }.distinctBy { it.id },
            albums = data.albums.map { it.toDomain() }.distinctBy { it.id },
            playlists = data.playlists.map { it.toDomain() }.distinctBy { it.id },
        )
    }

    suspend fun getAlbumDetail(albumId: String): Result<Pair<Album, List<Track>>> = runCatching {
        coroutineScope {
            val album = async { api.getAlbum(albumId).toDomain() }
            val tracks = async { api.getAlbumTracks(albumId).mapNotNull { it.toDomainOrNull() }.distinctBy { it.id } }
            album.await() to tracks.await()
        }
    }

    suspend fun getArtistDetail(artistId: String): Result<Pair<Artist, List<Track>>> = runCatching {
        val cleanId = artistId.trim()
        require(cleanId.isNotBlank()) { "شناسه هنرمند نامعتبر است." }
        coroutineScope {
            val artist = async { api.getArtist(cleanId).toDomain() }
            val tracks = async { api.getArtistTopTracks(cleanId).mapNotNull { it.toDomainOrNull() }.distinctBy { it.id } }
            artist.await() to tracks.await()
        }
    }

    suspend fun getArtistDetailFull(artistId: String): Result<ArtistDetailData> = runCatching {
        val cleanId = artistId.trim()
        require(cleanId.isNotBlank()) { "شناسه هنرمند نامعتبر است." }

        // Fast path: single aggregated & Redis-cached overview request (replaces 5 round-trips).
        val overview = runCatching { api.getArtistOverview(cleanId) }.getOrNull()
        val overviewArtist = overview?.artist?.toDomain()
        if (overview != null && overviewArtist != null) {
            val resolvedArtist = if (overview.followerCount > 0L && overviewArtist.followersCount == 0) {
                overviewArtist.copy(followersCount = overview.followerCount.toInt())
            } else {
                overviewArtist
            }
            val topTracks = overview.topTracks
                .mapNotNull { it.toDomainOrNull() }
                .distinctBy { it.id }
                .map { track ->
                    track.copy(
                        artistId = track.artistId.ifBlank { resolvedArtist.id },
                        artistName = track.artistName.ifBlank { resolvedArtist.name },
                    )
                }
            val releases = (overview.albums.map { it.toDomain() } + overview.singles.map { it.toDomain() })
                .filter { it.id.isNotBlank() }
                .distinctBy { it.id }
            val related = overview.relatedArtists
                .map { it.toDomain() }
                .filter { it.id.isNotBlank() && it.id != cleanId }
                .distinctBy { it.id }
            return@runCatching ArtistDetailData(
                artist = resolvedArtist,
                topTracks = topTracks,
                albums = releases,
                similarArtists = related,
            )
        }

        // Legacy fallback for older backends without full overview payload.
        coroutineScope {
            val artistDef = async { api.getArtist(cleanId).toDomain() }
            val topTracksDef = async {
                runCatching {
                    api.getArtistTopTracks(cleanId)
                        .mapNotNull { it.toDomainOrNull() }
                        .distinctBy { it.id }
                }.getOrDefault(emptyList())
            }
            val albumsDef = async {
                runCatching {
                    api.getArtistAlbums(cleanId)
                        .map { it.toDomain() }
                        .filter { it.id.isNotBlank() }
                }.getOrDefault(emptyList())
            }
            val singlesDef = async {
                runCatching {
                    api.getArtistSingles(cleanId)
                        .map { it.toDomain() }
                        .filter { it.id.isNotBlank() }
                }.getOrDefault(emptyList())
            }
            val relatedDef = async {
                runCatching {
                    api.getRelatedArtists(cleanId)
                        .map { it.toDomain() }
                        .filter { it.id.isNotBlank() && it.id != cleanId }
                        .distinctBy { it.id }
                }.getOrDefault(emptyList())
            }

            val artist = artistDef.await()
            val topTracks = topTracksDef.await().map { track ->
                track.copy(
                    artistId = track.artistId.ifBlank { artist.id },
                    artistName = track.artistName.ifBlank { artist.name },
                )
            }
            val releases = (albumsDef.await() + singlesDef.await()).distinctBy { it.id }
            ArtistDetailData(
                artist = artist,
                topTracks = topTracks,
                albums = releases,
                similarArtists = relatedDef.await(),
            )
        }
    }

    suspend fun getLikedTracks(): Result<List<Track>> = runCatching {
        val dtos = api.getLikedTracks(limit = 100).data.orEmpty()
        val ids = dtos.map { it.resolvedTrackId() }.filter { it.isNotBlank() }.distinct()
        _likedTrackIds.value = ids.toSet()
        if (ids.isEmpty()) return@runCatching emptyList()
        coroutineScope {
            dtos
                .filter { it.resolvedTrackId().isNotBlank() }
                .distinctBy { it.resolvedTrackId() }
                .map { dto ->
                    async {
                        dto.toDomainOrNull()
                            ?: resolvePlaybackTrack(dto.resolvedTrackId()).getOrNull()?.copy(isLiked = true)
                    }
                }.awaitAll().filterNotNull()
        }
    }

    suspend fun getLikedAlbums(): Result<List<Album>> = runCatching {
        api.getLikedAlbums(limit = 100).data.orEmpty()
            .map { it.toDomain() }
            .filter { it.id.isNotBlank() }
            .distinctBy { it.id }
    }

    suspend fun getRecentlyPlayed(limit: Int = 30): Result<List<Track>> = runCatching {
        api.getRecentlyPlayed(limit).data?.items.orEmpty().mapNotNull { it.toDomainOrNull() }.distinctBy { it.id }
    }

    suspend fun getTracksByGenre(genre: String, limit: Int = 20): Result<List<Track>> = runCatching {
        api.getTracksByGenre(genre, limit).data?.items.orEmpty().mapNotNull { it.toDomainOrNull() }.distinctBy { it.id }
    }

    suspend fun toggleLikeTrack(track: Track): Result<Boolean> {
        if (!pendingLikeTrackIds.add(track.id)) {
            return Result.success(_likedTrackIds.value.contains(track.id))
        }
        val currentlyLiked = _likedTrackIds.value.contains(track.id)
        val nextLiked = !currentlyLiked
        _likedTrackIds.value = if (nextLiked) {
            _likedTrackIds.value + track.id
        } else {
            _likedTrackIds.value - track.id
        }
        return try {
            runCatching {
                if (currentlyLiked) {
                    api.unlikeTrack(track.id)
                    onLikeChanged?.invoke(track.id, false)
                    false
                } else {
                    api.likeTrack(LikeTrackBody(track.id))
                    onLikeChanged?.invoke(track.id, true)
                    true
                }
            }.onFailure {
                _likedTrackIds.value = if (currentlyLiked) {
                    _likedTrackIds.value + track.id
                } else {
                    _likedTrackIds.value - track.id
                }
            }
        } finally {
            pendingLikeTrackIds.remove(track.id)
        }
    }

    suspend fun getFollowedArtists(): Result<List<Artist>> = runCatching {
        val list = api.getFollowedArtists(limit = 100).data.orEmpty()
            .map { it.toDomain() }
            .filter { it.id.isNotBlank() }
            .distinctBy { it.id }
        _followedArtistIds.value = list.map { it.id }.toSet()
        list
    }

    suspend fun getMyPlaylists(): Result<List<Playlist>> {
        return try {
            val fresh = api.getMyPlaylists().data.orEmpty().map { it.toDomain() }
            offlinePlaylistStore?.savePlaylists(fresh)
            Result.success(fresh)
        } catch (err: Throwable) {
            if (err is kotlinx.coroutines.CancellationException) throw err
            val cached = offlinePlaylistStore?.getPlaylists().orEmpty()
            if (cached.isNotEmpty()) {
                Result.success(cached)
            } else {
                Result.failure(err)
            }
        }
    }

    suspend fun getPlaylist(playlistId: String): Result<Playlist> {
        return try {
            val fresh = api.getPlaylist(playlistId).data?.toDomain() ?: error("پلی‌لیست یافت نشد.")
            offlinePlaylistStore?.savePlaylistDetail(fresh)
            Result.success(fresh)
        } catch (err: Throwable) {
            if (err is kotlinx.coroutines.CancellationException) throw err
            val cached = offlinePlaylistStore?.getPlaylistDetail(playlistId)
            if (cached != null) {
                Result.success(cached)
            } else {
                Result.failure(err)
            }
        }
    }

    suspend fun createPlaylist(name: String, description: String = ""): Result<Playlist> = runCatching {
        val created = api.createPlaylist(CreatePlaylistBody(name = name.trim(), description = description.trim()))
            .data?.toDomain() ?: error("ساخت پلی‌لیست ناموفق بود.")
        offlinePlaylistStore?.upsertPlaylist(created)
        created
    }

    suspend fun deletePlaylist(playlistId: String): Result<Unit> = runCatching {
        api.deletePlaylist(playlistId)
        offlinePlaylistStore?.removePlaylist(playlistId)
        Unit
    }

    suspend fun updatePlaylist(
        playlistId: String,
        name: String,
        description: String? = null,
        coverUrl: String? = null,
        isPublic: Boolean = true,
    ): Result<Playlist> = runCatching {
        val updated = api.updatePlaylist(
            playlistId,
            UpdatePlaylistBody(
                name = name.trim(),
                description = description?.takeIf { it.isNotBlank() },
                coverUrl = coverUrl?.takeIf { it.isNotBlank() },
                isPublic = isPublic,
            ),
        ).data?.toDomain() ?: error("به‌روزرسانی پلی‌لیست ناموفق بود.")
        offlinePlaylistStore?.upsertPlaylist(updated)
        updated
    }

    suspend fun renamePlaylist(
        playlistId: String,
        newName: String,
        description: String? = null,
        coverUrl: String? = null,
        isPublic: Boolean = true,
    ): Result<Playlist> = updatePlaylist(
        playlistId = playlistId,
        name = newName,
        description = description,
        coverUrl = coverUrl,
        isPublic = isPublic,
    )

    suspend fun getFollowersCount(userId: String): Result<Int> = runCatching {
        if (userId.isBlank()) return@runCatching 0
        api.getUserFollowers(userId, limit = 1, offset = 0).resolvedTotalCount()
    }

    suspend fun getFollowingCount(userId: String): Result<Int> = runCatching {
        if (userId.isBlank()) return@runCatching 0
        api.getUserFollowing(userId, limit = 1, offset = 0).resolvedTotalCount()
    }

    suspend fun getUserMusicStatus(userId: String): Result<Track?> = runCatching {
        if (userId.isBlank()) return@runCatching null
        val dto = api.getUserMusicStatus(userId).data ?: return@runCatching null
        if (!dto.playing) return@runCatching null
        val t = dto.track ?: return@runCatching null
        val tid = t.id.ifBlank { t.trackIdSnake.orEmpty() }
        if (tid.isBlank()) return@runCatching null
        Track(
            id = tid,
            title = t.title,
            artistName = t.artistName ?: t.artistNameSnake.orEmpty(),
            coverUrl = (t.coverUrl ?: t.coverUrlSnake)?.let { normalizeUrl(it) },
            streamUrl = "${apiBaseUrl.trimEnd('/')}/player/tracks/$tid/stream",
        )
    }

    suspend fun addTrackToPlaylist(playlistId: String, trackId: String): Result<Unit> = runCatching {
        api.addTrackToPlaylist(playlistId, AddPlaylistTrackBody(trackId = trackId))
        Unit
    }

    suspend fun removeTrackFromPlaylist(playlistId: String, trackId: String): Result<Unit> = runCatching {
        api.removeTrackFromPlaylist(playlistId, trackId)
        Unit
    }

    suspend fun reorderPlaylistTrack(playlistId: String, trackId: String, newPosition1Based: Int): Result<Unit> = runCatching {
        api.reorderPlaylistTrack(playlistId, ReorderPlaylistTrackBody(trackId = trackId, newPosition = newPosition1Based.coerceAtLeast(1)))
        Unit
    }

    suspend fun toggleFollowArtist(artistId: String, currentlyFollowing: Boolean): Result<Boolean> {
        val cleanId = artistId.trim()
        if (cleanId.isBlank()) {
            return Result.failure(IllegalArgumentException("شناسه هنرمند نامعتبر است."))
        }
        if (!pendingFollowArtistIds.add(cleanId)) {
            return Result.success(_followedArtistIds.value.contains(cleanId))
        }
        val prevIds = _followedArtistIds.value
        val nextFollowing = !currentlyFollowing
        _followedArtistIds.value = if (nextFollowing) prevIds + cleanId else prevIds - cleanId

        return try {
            runCatching {
                if (currentlyFollowing) {
                    val res = try {
                        api.unfollowArtist(cleanId)
                    } catch (http: HttpException) {
                        // Treat 404 on DELETE as already unfollowed (idempotent sync).
                        if (http.code() == 404) {
                            return@runCatching false
                        }
                        throw http
                    }
                    if (!res.success) {
                        error(res.message ?: "خطا در لغو دنبال کردن هنرمند")
                    }
                    false
                } else {
                    val res = api.followArtist(FollowArtistBody(cleanId))
                    if (!res.success) {
                        error(res.message ?: "خطا در دنبال کردن هنرمند")
                    }
                    true
                }
            }.onSuccess { resultState ->
                _followedArtistIds.value = if (resultState) {
                    _followedArtistIds.value + cleanId
                } else {
                    _followedArtistIds.value - cleanId
                }
            }.onFailure {
                _followedArtistIds.value = prevIds
            }
        } finally {
            pendingFollowArtistIds.remove(cleanId)
        }
    }
}
