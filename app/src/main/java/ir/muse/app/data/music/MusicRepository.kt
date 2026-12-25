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
import kotlinx.coroutines.coroutineScope
import java.util.concurrent.ConcurrentHashMap

class MusicRepository(
    private val api: MusicApi,
    private val apiBaseUrl: String,
) {
    private val lyricsCache = ConcurrentHashMap<String, Lyrics>()
    private fun isPresignedUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("x-amz-expires=") ||
            lower.contains("x-amz-signature=") ||
            lower.contains("x-amz-security-token=")
    }

    private fun TrackDto.toDomain(): Track {
        val resolvedCover = (coverUrl ?: coverUrlSnake ?: coverLarge ?: coverSmall)?.let { normalizeUrl(it) }
        val resolvedStream = streamUrl
            ?.takeIf { it.isNotBlank() && !isPresignedUrl(it) }
            ?.let { normalizeUrl(it) }
            ?: "${apiBaseUrl.trimEnd('/')}/player/tracks/$id/stream"
        return Track(
            id = id,
            title = title,
            artistId = artistId ?: artistIdSnake.orEmpty(),
            artistName = artistName ?: artistNameSnake.orEmpty(),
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

    suspend fun getHomeFeed(): Result<HomeFeed> = runCatching {
        coroutineScope {
            val featured = async { runCatching { api.getFeatured().data?.items.orEmpty().map { it.toDomain() } }.getOrDefault(emptyList()) }
            val newReleases = async { runCatching { api.getNewReleases().data?.items.orEmpty().map { it.toDomain() } }.getOrDefault(emptyList()) }
            val popular = async { runCatching { api.getPopular().data?.items.orEmpty().map { it.toDomain() } }.getOrDefault(emptyList()) }
            val recent = async { runCatching { api.getRecentlyPlayed().data?.items.orEmpty().map { it.toDomain() } }.getOrDefault(emptyList()) }
            val forYou = async { runCatching { api.getForYou().data?.items.orEmpty().map { it.toDomain() } }.getOrDefault(emptyList()) }
            val discover = async { runCatching { api.getDiscoverWeekly().data?.tracks.orEmpty().map { it.toDomain() } }.getOrDefault(emptyList()) }
            val recentItems = recent.await()
            val popularItems = popular.await()
            val seedTrack = recentItems.firstOrNull() ?: popularItems.firstOrNull()
            val similarItems = if (seedTrack != null) {
                runCatching {
                    api.getSimilarTracks(seedTrack.id).data?.items.orEmpty()
                        .filter { it.id != seedTrack.id }
                        .map { it.toDomain() }
                }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            HomeFeed(
                featured = featured.await(),
                newReleases = newReleases.await(),
                popular = popularItems,
                recentlyPlayed = recentItems,
                forYou = forYou.await(),
                discoverWeekly = discover.await(),
                becauseYouListened = similarItems,
                becauseSeedTitle = if (similarItems.isNotEmpty()) seedTrack?.title else null,
            )
        }
    }

    suspend fun resolvePlaybackTrack(trackId: String): Result<Track> = runCatching {
        val res = api.getPlaybackTrack(trackId)
        (res.data ?: error(res.message ?: "آهنگ یافت نشد.")).toDomain()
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
            val album = async { api.getAlbum(albumId).data?.toDomain() ?: error("آلبوم یافت نشد.") }
            val tracks = async { api.getAlbumTracks(albumId).data.orEmpty().map { it.toDomain() } }
            album.await() to tracks.await()
        }
    }

    suspend fun getArtistDetail(artistId: String): Result<Pair<Artist, List<Track>>> = runCatching {
        coroutineScope {
            val artist = async { api.getArtist(artistId).data?.toDomain() ?: error("هنرمند یافت نشد.") }
            val tracks = async { api.getArtistTopTracks(artistId).data.orEmpty().map { it.toDomain() } }
            artist.await() to tracks.await()
        }
    }

    suspend fun getLikedTracks(): Result<List<Track>> = runCatching {
        api.getLikedTracks().data.orEmpty().map { it.toDomain().copy(isLiked = true) }
    }

    suspend fun toggleLikeTrack(track: Track): Result<Boolean> = runCatching {
        if (track.isLiked) {
            api.unlikeTrack(track.id)
            false
        } else {
            api.likeTrack(LikeTrackBody(track.id))
            true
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
