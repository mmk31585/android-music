package ir.muse.app.data.music

import ir.muse.app.domain.model.Album
import ir.muse.app.domain.model.Artist
import ir.muse.app.domain.model.HomeFeed
import ir.muse.app.domain.model.Lyrics
import ir.muse.app.domain.model.LyricsLine
import ir.muse.app.domain.model.Playlist
import ir.muse.app.domain.model.SearchResults
import ir.muse.app.domain.model.Track
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

data class NewReleasesPage(
    val items: List<Track>,
    val hasMore: Boolean,
    val nextCursor: String?,
)

class MusicRepository(
    private val api: MusicApi,
    private val apiBaseUrl: String,
) {
    private val lyricsCache = ConcurrentHashMap<String, Lyrics>()
    private val trackMetaCache = ConcurrentHashMap<String, Track>()
    private val pendingLikeTrackIds = ConcurrentHashMap.newKeySet<String>()
    private val _likedTrackIds = MutableStateFlow<Set<String>>(emptySet())
    val likedTrackIds: StateFlow<Set<String>> = _likedTrackIds.asStateFlow()
    @Volatile private var cachedHomeFeed: HomeFeed? = null
    @Volatile private var cachedSeedCursor: Int = 0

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

    fun clearSessionData() {
        _likedTrackIds.value = emptySet()
        cachedHomeFeed = null
        trackMetaCache.clear()
    }
    private fun isPresignedUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("x-amz-expires=") ||
            lower.contains("x-amz-signature=") ||
            lower.contains("x-amz-security-token=")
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

    private fun TrackDto.toDomain(): Track {
        val resolvedCover = (coverUrl ?: coverUrlSnake ?: coverLarge ?: coverSmall)?.let { normalizeUrl(it) }
        val resolvedStream = streamUrl
            ?.takeIf { it.isNotBlank() && !isPresignedUrl(it) }
            ?.let { normalizeUrl(it) }
            ?: "${apiBaseUrl.trimEnd('/')}/player/tracks/$id/stream"
        val fallbackArtistName = artistName ?: artistNameSnake.orEmpty()
        val resolvedArtistId = (artistId ?: artistIdSnake)
            ?.takeIf { it.isNotBlank() }
            ?: artists.sortedBy { it.position }
                .firstOrNull { !it.artistIdSnake.isNullOrBlank() || !it.id.isNullOrBlank() }
                ?.let { it.artistIdSnake ?: it.id }
                .orEmpty()
        return Track(
            id = id,
            title = title,
            artistId = resolvedArtistId,
            artistName = formatArtists(artists, fallbackArtistName),
            albumId = albumId ?: albumIdSnake.orEmpty(),
            albumTitle = albumTitle ?: albumTitleSnake,
            coverUrl = resolvedCover,
            durationSeconds = durationSeconds ?: durationSnake ?: 0,
            streamUrl = resolvedStream,
        )
    }

    private fun ArtistDto.toDomain(): Artist = Artist(
        id = id,
        name = name,
        imageUrl = (imageUrlSnake ?: avatarUrlSnake)?.let { normalizeUrl(it) },
        bio = bio,
        followersCount = followersCount,
    )

    private fun AlbumDto.toDomain(): Album = Album(
        id = id,
        title = title,
        artistName = artistNameSnake.orEmpty(),
        coverUrl = coverUrlSnake?.let { normalizeUrl(it) },
        releaseYear = releaseYear,
    )

    private fun PlaylistDto.toDomain(): Playlist = Playlist(
        id = id,
        name = name ?: title.orEmpty(),
        description = description.orEmpty(),
        coverUrl = coverUrlSnake?.let { normalizeUrl(it) },
        trackCount = if (trackCount > 0) trackCount else tracks.size,
        isPublic = isPublic,
        tracks = tracks.map { it.toDomain() },
    )

    private fun normalizeUrl(url: String): String {
        if (url.startsWith("http://") || url.startsWith("https://")) return url
        val origin = apiBaseUrl.substringBefore("/api/").trimEnd('/')
        return if (url.startsWith("/")) "$origin$url" else "$origin/$url"
    }

    suspend fun getHomeFeed(isGuest: Boolean = false, forceRefresh: Boolean = false): Result<HomeFeed> = runCatching {
        if (!forceRefresh) {
            cachedHomeFeed?.let { return@runCatching it }
        }
        coroutineScope {
            val featured = async {
                runCatching {
                    api.getFeatured(limit = 10).data?.items.orEmpty()
                        .mapNotNull { it.card?.toDomain() }
                        .distinctBy { it.id }
                }.getOrDefault(emptyList())
            }
            val newReleases = async {
                runCatching {
                    api.getNewReleases(limit = 30).data?.items.orEmpty()
                        .map { it.toDomain() }
                        .distinctBy { it.id }
                }.getOrDefault(emptyList())
            }
            val popular = async {
                runCatching {
                    api.getPopular(limit = 20).data.orEmpty()
                        .map { it.toDomain() }
                        .distinctBy { it.id }
                }.getOrDefault(emptyList())
            }
            val recent = if (!isGuest) {
                async<List<Track>> {
                    runCatching { api.getRecentlyPlayed().data?.items.orEmpty().map { it.toDomain() } }
                        .getOrDefault(emptyList())
                }
            } else {
                null
            }
            val forYou = if (!isGuest) {
                async<List<Track>> {
                    runCatching { api.getForYou().data?.items.orEmpty().map { it.toDomain() } }
                        .getOrDefault(emptyList())
                }
            } else {
                null
            }
            val discover = if (!isGuest) {
                async<List<Track>> {
                    runCatching { api.getDiscoverWeekly().data?.tracks.orEmpty().map { it.toDomain() } }
                        .getOrDefault(emptyList())
                }
            } else {
                null
            }
            val recentItems = recent?.await().orEmpty()
            val popularItems = popular.await()
            val forYouRaw = forYou?.await().orEmpty()
            val discoverRaw = discover?.await().orEmpty()
            val featuredRaw = featured.await()

            // Rotate the seed across distinct recent listens and popular tracks so
            // "Because you listened to..." never stays stuck on a single track.
            val rng = kotlin.random.Random(System.currentTimeMillis() + cachedSeedCursor)
            cachedSeedCursor++
            val seedCandidates = buildList {
                addAll(recentItems.distinctBy { it.id }.take(10))
                addAll(forYouRaw.distinctBy { it.id }.take(5))
                addAll(popularItems.distinctBy { it.id }.take(8))
            }.distinctBy { it.id }.shuffled(rng)

            var chosenSeed: Track? = null
            var similarItems: List<Track> = emptyList()
            for (candidate in seedCandidates.take(3)) {
                val found = runCatching {
                    api.getSimilarTracks(candidate.id).data?.items.orEmpty()
                        .filter { it.id != candidate.id }
                        .map { it.toDomain() }
                        .distinctBy { it.id }
                }.getOrDefault(emptyList())
                if (found.isNotEmpty()) {
                    chosenSeed = candidate
                    similarItems = found.shuffled(rng)
                    break
                }
            }

            // Shuffle recommendation shelves on each fetch/refresh while preserving variety
            val forYouShuffled = if (forYouRaw.size > 2) {
                forYouRaw.take(2) + forYouRaw.drop(2).shuffled(rng)
            } else {
                forYouRaw
            }
            val forYouIds = forYouShuffled.map { it.id }.toSet()
            val diversifiedSimilar = similarItems
                .filter { it.id !in forYouIds }
                .ifEmpty { similarItems }
                .shuffled(rng)

            HomeFeed(
                featured = featuredRaw.shuffled(rng),
                newReleases = newReleases.await(),
                popular = popularItems,
                recentlyPlayed = recentItems,
                forYou = forYouShuffled,
                discoverWeekly = discoverRaw.shuffled(rng),
                becauseYouListened = diversifiedSimilar,
                becauseSeedTitle = if (diversifiedSimilar.isNotEmpty()) chosenSeed?.title else null,
            ).also { cachedHomeFeed = it }
        }
    }

    suspend fun getRandomTracks(limit: Int = 20): Result<List<Track>> = runCatching {
        api.getRandomTracks(limit = limit).map { it.toDomain() }.distinctBy { it.id }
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
        val items = data?.items.orEmpty().map { it.toDomain() }.distinctBy { it.id }
        NewReleasesPage(
            items = items,
            hasMore = data != null && data.hasMore && !data.nextCursor.isNullOrBlank(),
            nextCursor = data?.nextCursor,
        )
    }

    suspend fun getSimilarTracks(trackId: String, limit: Int = 20): Result<List<Track>> = runCatching {
        api.getSimilarTracks(trackId = trackId, limit = limit).data?.items.orEmpty()
            .filter { it.id != trackId }
            .map { it.toDomain() }
            .distinctBy { it.id }
    }

    suspend fun getPopularTracks(limit: Int = 30): Result<List<Track>> = runCatching {
        api.getPopular(limit = limit).data.orEmpty().map { it.toDomain() }.distinctBy { it.id }
    }

    suspend fun resolvePlaybackTrack(trackId: String, forceRefresh: Boolean = false): Result<Track> = runCatching {
        if (!forceRefresh) {
            trackMetaCache[trackId]
                ?.takeIf { !it.streamUrl.isNullOrBlank() }
                ?.let { return@runCatching it }
        }
        val res = api.getPlaybackTrack(trackId)
        val domain = (res.data ?: error(res.message ?: "آهنگ یافت نشد.")).toDomain()
        if (!domain.streamUrl.isNullOrBlank()) {
            trackMetaCache[trackId] = domain
        }
        domain
    }

    suspend fun getLyrics(trackId: String): Result<Lyrics> = runCatching {
        lyricsCache[trackId]?.let { return@runCatching it }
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
                return@runCatching result
            }
        }
        val raw = dto?.lrcContent ?: dto?.content ?: dto?.plainText
        val parsed = LrcParser.parse(trackId, raw)
        if (parsed.lines.isNotEmpty()) {
            lyricsCache[trackId] = parsed
        }
        parsed
    }

    suspend fun search(query: String): Result<SearchResults> = runCatching {
        val data = api.search(query.trim()).data ?: SearchResponseDto()
        SearchResults(
            tracks = data.tracks.map { it.toDomain() },
            artists = data.artists.map { it.toDomain() },
            albums = data.albums.map { it.toDomain() },
            playlists = data.playlists.map { it.toDomain() },
        )
    }

    suspend fun getAlbumDetail(albumId: String): Result<Pair<Album, List<Track>>> = runCatching {
        coroutineScope {
            val album = async { api.getAlbum(albumId).toDomain() }
            val tracks = async { api.getAlbumTracks(albumId).map { it.toDomain() } }
            album.await() to tracks.await()
        }
    }

    suspend fun getArtistDetail(artistId: String): Result<Pair<Artist, List<Track>>> = runCatching {
        coroutineScope {
            val artist = async { api.getArtist(artistId).toDomain() }
            val tracks = async { api.getArtistTopTracks(artistId).map { it.toDomain() } }
            artist.await() to tracks.await()
        }
    }

    suspend fun getLikedTracks(): Result<List<Track>> = runCatching {
        val ids = api.getLikedTracks(limit = 100).data.orEmpty()
            .map { it.trackId }
            .filter { it.isNotBlank() }
            .distinct()
        _likedTrackIds.value = ids.toSet()
        if (ids.isEmpty()) return@runCatching emptyList()
        coroutineScope {
            ids.map { id ->
                async {
                    resolvePlaybackTrack(id).getOrNull()?.copy(isLiked = true)
                }
            }.awaitAll().filterNotNull()
        }
    }

    suspend fun getRecentlyPlayed(limit: Int = 30): Result<List<Track>> = runCatching {
        api.getRecentlyPlayed(limit).data?.items.orEmpty().map { it.toDomain() }
    }

    suspend fun getTracksByGenre(genre: String, limit: Int = 20): Result<List<Track>> = runCatching {
        api.getTracksByGenre(genre, limit).data?.items.orEmpty().map { it.toDomain() }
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
        api.getFollowedArtists().data.orEmpty().map { it.toDomain() }
    }

    suspend fun getMyPlaylists(): Result<List<Playlist>> = runCatching {
        api.getMyPlaylists().data.orEmpty().map { it.toDomain() }
    }

    suspend fun getPlaylist(playlistId: String): Result<Playlist> = runCatching {
        api.getPlaylist(playlistId).data?.toDomain() ?: error("پلی‌لیست یافت نشد.")
    }

    suspend fun createPlaylist(name: String, description: String = ""): Result<Playlist> = runCatching {
        api.createPlaylist(CreatePlaylistBody(name = name.trim(), description = description.trim()))
            .data?.toDomain() ?: error("ساخت پلی‌لیست ناموفق بود.")
    }

    suspend fun deletePlaylist(playlistId: String): Result<Unit> = runCatching {
        api.deletePlaylist(playlistId)
        Unit
    }

    suspend fun renamePlaylist(playlistId: String, newName: String): Result<Playlist> = runCatching {
        api.updatePlaylist(playlistId, UpdatePlaylistBody(name = newName.trim()))
            .data?.toDomain() ?: error("تغییر نام پلی‌لیست ناموفق بود.")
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

    suspend fun toggleFollowArtist(artistId: String, currentlyFollowing: Boolean): Result<Boolean> = runCatching {
        if (currentlyFollowing) {
            api.unfollowArtist(artistId)
            false
        } else {
            api.followArtist(FollowArtistBody(artistId))
            true
        }
    }
}
