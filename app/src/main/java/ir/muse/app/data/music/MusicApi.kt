package ir.muse.app.data.music

import ir.muse.app.core.network.ApiEnvelope
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

@Serializable
data class PagedTracksDto(
    val items: List<TrackDto> = emptyList(),
)

@Serializable
data class NewReleasesPageDto(
    val items: List<TrackDto> = emptyList(),
    @SerialName("has_more") val hasMore: Boolean = false,
    @SerialName("next_cursor") val nextCursor: String? = null,
)

@Serializable
data class FeaturedItemDto(
    val card: TrackDto? = null,
)

@Serializable
data class FeaturedListDto(
    val items: List<FeaturedItemDto> = emptyList(),
    @SerialName("has_more") val hasMore: Boolean = false,
    @SerialName("next_cursor") val nextCursor: String? = null,
)

@Serializable
data class TrackArtistDto(
    @SerialName("artist_id") val artistIdSnake: String? = null,
    val artistId: String? = null,
    val id: String? = null,
    val name: String = "",
    val role: String = "primary",
    val position: Int = 0,
)

@Serializable
data class TrackDto(
    val id: String = "",
    @SerialName("track_id") val trackIdSnake: String? = null,
    val trackId: String? = null,
    @SerialName("playlist_track_id") val playlistTrackIdSnake: String? = null,
    val playlistTrackId: String? = null,
    val title: String = "",
    @SerialName("artist_id") val artistIdSnake: String? = null,
    val artistId: String? = null,
    @SerialName("artist_name") val artistNameSnake: String? = null,
    val artistName: String? = null,
    val artists: List<TrackArtistDto> = emptyList(),
    @SerialName("album_id") val albumIdSnake: String? = null,
    val albumId: String? = null,
    @SerialName("album_title") val albumTitleSnake: String? = null,
    val albumTitle: String? = null,
    @SerialName("cover_url") val coverUrlSnake: String? = null,
    val coverUrl: String? = null,
    @SerialName("cover_small") val coverSmall: String? = null,
    val coverSmallCamel: String? = null,
    @SerialName("cover_large") val coverLarge: String? = null,
    val coverLargeCamel: String? = null,
    @SerialName("cover_key") val coverKeySnake: String? = null,
    val coverKey: String? = null,
    @SerialName("image_url") val imageUrlSnake: String? = null,
    val imageUrl: String? = null,
    @SerialName("artwork_url") val artworkUrlSnake: String? = null,
    val artworkUrl: String? = null,
    @SerialName("thumbnail_url") val thumbnailUrlSnake: String? = null,
    val thumbnailUrl: String? = null,
    @SerialName("audio_url") val audioUrlSnake: String? = null,
    val audioUrl: String? = null,
    @SerialName("duration_seconds") val durationSnake: Int? = null,
    val durationSeconds: Int? = null,
    @SerialName("stream_url") val streamUrlSnake: String? = null,
    val streamUrl: String? = null,
    val track: TrackDto? = null,
) {
    /**
     * Resolves the canonical track ID from `id`, `track_id`, `trackId`, or nested `track`.
     * Returns empty string only when the row is genuinely ID-less / corrupt.
     */
    fun resolvedId(): String {
        val nested = track
        return listOf(id, trackIdSnake, trackId, nested?.id, nested?.trackIdSnake, nested?.trackId)
            .firstOrNull { !it.isNullOrBlank() }
            ?.trim()
            .orEmpty()
    }
}

@Serializable
data class ArtistOverviewDto(
    val artist: ArtistDto? = null,
    @SerialName("top_tracks") val topTracks: List<TrackDto> = emptyList(),
    val albums: List<AlbumDto> = emptyList(),
    val singles: List<AlbumDto> = emptyList(),
    @SerialName("appears_on") val appearsOn: List<TrackDto> = emptyList(),
    @SerialName("related_artists") val relatedArtists: List<ArtistDto> = emptyList(),
    @SerialName("follower_count") val followerCount: Long = 0L,
)

@Serializable
data class ArtistDto(
    val id: String = "",
    @SerialName("artist_id") val artistIdSnake: String? = null,
    val artistId: String? = null,
    val name: String = "",
    @SerialName("image_url") val imageUrlSnake: String? = null,
    val imageUrl: String? = null,
    @SerialName("image_key") val imageKeySnake: String? = null,
    val imageKey: String? = null,
    @SerialName("avatar_url") val avatarUrlSnake: String? = null,
    val avatarUrl: String? = null,
    @SerialName("cover_url") val coverUrlSnake: String? = null,
    val coverUrl: String? = null,
    @SerialName("photo_url") val photoUrlSnake: String? = null,
    val photoUrl: String? = null,
    @SerialName("picture_url") val pictureUrlSnake: String? = null,
    val pictureUrl: String? = null,
    @SerialName("thumbnail_url") val thumbnailUrlSnake: String? = null,
    val thumbnailUrl: String? = null,
    val bio: String? = null,
    @SerialName("followers_count") val followersCount: Int = 0,
    @SerialName("monthly_listeners") val monthlyListeners: Long = 0L,
    @SerialName("is_verified") val isVerified: Boolean = false,
    @SerialName("is_following") val isFollowing: Boolean? = null,
) {
    /**
     * Resolves the canonical artist ID across catalog (`id`) and library (`artist_id`) payloads.
     */
    fun resolvedId(): String =
        listOf(id, artistIdSnake, artistId)
            .firstOrNull { !it.isNullOrBlank() }
            ?.trim()
            .orEmpty()
}

@Serializable
data class AlbumDto(
    val id: String = "",
    @SerialName("album_id") val albumIdSnake: String? = null,
    val albumId: String? = null,
    val title: String = "",
    @SerialName("artist_id") val artistIdSnake: String? = null,
    val artistId: String? = null,
    @SerialName("artist_name") val artistNameSnake: String? = null,
    val artistName: String? = null,
    val artists: List<TrackArtistDto> = emptyList(),
    @SerialName("cover_url") val coverUrlSnake: String? = null,
    val coverUrl: String? = null,
    @SerialName("cover_large") val coverLargeSnake: String? = null,
    val coverLarge: String? = null,
    @SerialName("cover_small") val coverSmallSnake: String? = null,
    val coverSmall: String? = null,
    @SerialName("cover_key") val coverKeySnake: String? = null,
    val coverKey: String? = null,
    @SerialName("image_url") val imageUrlSnake: String? = null,
    val imageUrl: String? = null,
    @SerialName("thumbnail_url") val thumbnailUrlSnake: String? = null,
    val thumbnailUrl: String? = null,
    @SerialName("release_year") val releaseYear: Int? = null,
    @SerialName("release_date") val releaseDateSnake: String? = null,
    @SerialName("album_type") val albumTypeSnake: String? = null,
    val albumType: String? = null,
) {
    /**
     * Resolves the canonical album ID across catalog (`id`) and library (`album_id`) payloads.
     */
    fun resolvedId(): String =
        listOf(id, albumIdSnake, albumId)
            .firstOrNull { !it.isNullOrBlank() }
            ?.trim()
            .orEmpty()
}

@Serializable
data class PlaylistDto(
    val id: String = "",
    val name: String? = null,
    val title: String? = null,
    val description: String? = null,
    @SerialName("cover_url") val coverUrlSnake: String? = null,
    val coverUrl: String? = null,
    @SerialName("cover_key") val coverKeySnake: String? = null,
    val coverKey: String? = null,
    @SerialName("image_url") val imageUrlSnake: String? = null,
    val imageUrl: String? = null,
    @SerialName("thumbnail_url") val thumbnailUrlSnake: String? = null,
    val thumbnailUrl: String? = null,
    @SerialName("track_count") val trackCountSnake: Int? = null,
    val trackCount: Int? = null,
    @SerialName("is_public") val isPublicSnake: Boolean? = null,
    val isPublic: Boolean? = null,
    @SerialName("is_collaborative") val isCollaborativeSnake: Boolean? = null,
    val isCollaborative: Boolean? = null,
    val version: Int = 1,
    val tracks: List<TrackDto> = emptyList(),
)

@Serializable
data class SearchResponseDto(
    val tracks: List<TrackDto> = emptyList(),
    val artists: List<ArtistDto> = emptyList(),
    val albums: List<AlbumDto> = emptyList(),
    val playlists: List<PlaylistDto> = emptyList(),
)

@Serializable
data class LyricsLineDto(
    @SerialName("time_seconds") val timeSeconds: Double = 0.0,
    val text: String = "",
)

@Serializable
data class LyricsDto(
    @SerialName("track_id") val trackId: String? = null,
    val type: String? = null,
    val language: String? = null,
    val content: String? = null,
    @SerialName("lrc_content") val lrcContent: String? = null,
    @SerialName("plain_text") val plainText: String? = null,
    @SerialName("is_synced") val isSynced: Boolean = false,
    val lines: List<LyricsLineDto> = emptyList(),
)

@Serializable
data class LikedTrackDto(
    @SerialName("track_id") val trackId: String = "",
    val id: String = "",
    val title: String = "",
    @SerialName("artist_id") val artistIdSnake: String? = null,
    @SerialName("artist_name") val artistNameSnake: String? = null,
    @SerialName("album_id") val albumIdSnake: String? = null,
    @SerialName("album_title") val albumTitleSnake: String? = null,
    @SerialName("cover_url") val coverUrlSnake: String? = null,
    val coverUrl: String? = null,
    @SerialName("cover_key") val coverKeySnake: String? = null,
    @SerialName("image_url") val imageUrlSnake: String? = null,
    @SerialName("audio_url") val audioUrlSnake: String? = null,
    @SerialName("duration_seconds") val durationSeconds: Int? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("added_at") val addedAt: String? = null,
) {
    fun resolvedTrackId(): String =
        listOf(trackId, id)
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            .orEmpty()
}

@Serializable
data class LikeTrackBody(@SerialName("track_id") val trackId: String = "")

@Serializable
data class LikeAlbumBody(@SerialName("album_id") val albumId: String = "")

@Serializable
data class FollowArtistBody(@SerialName("artist_id") val artistId: String = "")

@Serializable
data class CreatePlaylistBody(
    val name: String = "",
    val description: String = "",
    @SerialName("is_public") val isPublic: Boolean = true,
)

@Serializable
data class UpdatePlaylistBody(
    val name: String = "",
    val description: String? = null,
    @SerialName("cover_url") val coverUrl: String? = null,
    @SerialName("is_public") val isPublic: Boolean = true,
)

@Serializable
data class AddPlaylistTrackBody(@SerialName("track_id") val trackId: String = "")

@Serializable
data class SocialUserDto(
    val id: String = "",
    val username: String = "",
    @SerialName("display_name") val displayNameSnake: String? = null,
    val displayName: String? = null,
    @SerialName("avatar_url") val avatarUrlSnake: String? = null,
    val avatarUrl: String? = null,
)

@Serializable
data class FollowersResponseDto(
    val items: List<SocialUserDto> = emptyList(),
    @SerialName("total_count") val totalCountSnake: Int? = null,
    val totalCount: Int? = null,
    val limit: Int = 20,
    val offset: Int = 0,
) {
    fun resolvedTotalCount(): Int = totalCount ?: totalCountSnake ?: items.size
}

@Serializable
data class MusicStatusTrackDto(
    val id: String = "",
    @SerialName("track_id") val trackIdSnake: String? = null,
    val title: String = "",
    @SerialName("artist_name") val artistNameSnake: String? = null,
    val artistName: String? = null,
    @SerialName("cover_url") val coverUrlSnake: String? = null,
    val coverUrl: String? = null,
)

@Serializable
data class MusicStatusDto(
    val playing: Boolean = false,
    val track: MusicStatusTrackDto? = null,
)

@Serializable
data class DiscoverWeeklyDto(
    val tracks: List<TrackDto> = emptyList(),
)

@Serializable
data class HomeFeedSectionDto(
    val id: String = "",
    val title: String = "",
    @SerialName("title_fa") val titleFaSnake: String? = null,
    val titleFa: String? = null,
    val subtitle: String? = null,
    @SerialName("subtitle_fa") val subtitleFaSnake: String? = null,
    val subtitleFa: String? = null,
    val type: String = "track",
    @SerialName("reason_code") val reasonCodeSnake: String? = null,
    val reasonCode: String? = null,
    @SerialName("taste_breaker") val tasteBreaker: Boolean = false,
    val items: List<TrackDto> = emptyList(),
    @SerialName("seed_track") val seedTrack: TrackDto? = null,
)

@Serializable
data class HomeFeedResponseDto(
    val sections: List<HomeFeedSectionDto> = emptyList(),
)

@Serializable
data class ReorderPlaylistTrackBody(
    @SerialName("track_id") val trackId: String = "",
    @SerialName("new_position") val newPosition: Int = 1,
)

@Serializable
data class RecordPlayBody(
    @SerialName("track_id") val trackId: String = "",
    val duration: Int = 0,
    val completed: Boolean = false,
    @SerialName("track_duration_ms") val trackDurationMs: Long = 0L,
)

interface MusicApi {
    // Home discovery
    @GET("tracks/featured")
    suspend fun getFeatured(
        @Query("limit") limit: Int = 10,
        @Query("cursor") cursor: String? = null,
    ): ApiEnvelope<FeaturedListDto>

    @GET("tracks/new-releases")
    suspend fun getNewReleases(
        @Query("limit") limit: Int = 15,
        @Query("cursor") cursor: String? = null,
    ): ApiEnvelope<NewReleasesPageDto>

    @GET("tracks/popular")
    suspend fun getPopular(
        @Query("limit") limit: Int = 15,
    ): ApiEnvelope<List<TrackDto>>

    @GET("tracks/random")
    suspend fun getRandomTracks(
        @Query("limit") limit: Int = 20,
        @Query("exclude") exclude: String? = null,
    ): List<TrackDto>

    @POST("history/record")
    suspend fun recordPlay(
        @Body body: RecordPlayBody,
    ): retrofit2.Response<Unit>

    @GET("home/recently-played")
    suspend fun getRecentlyPlayed(@Query("limit") limit: Int = 15): ApiEnvelope<PagedTracksDto>

    @GET("recommendations/home")
    suspend fun getHomeFeedSections(
        @Query("hour") hour: Int? = null,
        @Query("refresh") refresh: Int? = null,
    ): ApiEnvelope<HomeFeedResponseDto>

    @GET("recommendations/for-you")
    suspend fun getForYou(
        @Query("limit") limit: Int = 15,
        @Query("hour") hour: Int? = null,
        @Query("refresh") refresh: Int? = null,
    ): ApiEnvelope<PagedTracksDto>

    @GET("recommendations/discover-weekly")
    suspend fun getDiscoverWeekly(@Query("limit") limit: Int = 15): ApiEnvelope<DiscoverWeeklyDto>

    @GET("recommendations/similar/{trackId}")
    suspend fun getSimilarTracks(
        @Path("trackId") trackId: String,
        @Query("limit") limit: Int = 12,
        @Query("exclude") exclude: String? = null,
    ): ApiEnvelope<PagedTracksDto>

    @GET("recommendations/genre/{genre}")
    suspend fun getTracksByGenre(
        @Path("genre") genre: String,
        @Query("limit") limit: Int = 20,
    ): ApiEnvelope<PagedTracksDto>

    // Player & Lyrics
    @GET("player/tracks/{id}")
    suspend fun getPlaybackTrack(@Path("id") trackId: String): ApiEnvelope<TrackDto>

    @GET("tracks/{trackId}/lyrics")
    suspend fun getTrackLyrics(@Path("trackId") trackId: String): ApiEnvelope<LyricsDto>

    // Search
    @GET("search")
    suspend fun search(
        @Query("q") query: String,
        @Query("limit") limit: Int = 20,
    ): ApiEnvelope<SearchResponseDto>

    // Catalog details (backend catalog handlers return raw JSON, not ApiEnvelope)
    @GET("catalog/tracks/{trackId}")
    suspend fun getCatalogTrack(@Path("trackId") trackId: String): TrackDto

    @GET("catalog/albums/{albumID}")
    suspend fun getAlbum(@Path("albumID") albumId: String): AlbumDto

    @GET("catalog/albums/{albumID}/tracks")
    suspend fun getAlbumTracks(@Path("albumID") albumId: String): List<TrackDto>

    @GET("catalog/artists/{artistID}/overview")
    suspend fun getArtistOverview(@Path("artistID") artistId: String): ArtistOverviewDto

    @GET("catalog/artists/{artistID}")
    suspend fun getArtist(@Path("artistID") artistId: String): ArtistDto

    @GET("catalog/artists/{artistID}/top-tracks")
    suspend fun getArtistTopTracks(@Path("artistID") artistId: String): List<TrackDto>

    @GET("catalog/artists/{artistID}/albums")
    suspend fun getArtistAlbums(@Path("artistID") artistId: String): List<AlbumDto>

    @GET("catalog/artists/{artistID}/singles")
    suspend fun getArtistSingles(@Path("artistID") artistId: String): List<AlbumDto>

    @GET("catalog/artists/{artistID}/related")
    suspend fun getRelatedArtists(@Path("artistID") artistId: String): List<ArtistDto>

    // Library
    @GET("library/tracks")
    suspend fun getLikedTracks(@Query("limit") limit: Int = 100): ApiEnvelope<List<LikedTrackDto>>

    @POST("library/tracks/like")
    suspend fun likeTrack(@Body body: LikeTrackBody): ApiEnvelope<Unit>

    @DELETE("library/tracks/{trackId}/like")
    suspend fun unlikeTrack(@Path("trackId") trackId: String): ApiEnvelope<Unit>

    @GET("library/albums")
    suspend fun getLikedAlbums(@Query("limit") limit: Int = 100): ApiEnvelope<List<AlbumDto>>

    @POST("library/albums/like")
    suspend fun likeAlbum(@Body body: LikeAlbumBody): ApiEnvelope<Unit>

    @DELETE("library/albums/{albumId}/like")
    suspend fun unlikeAlbum(@Path("albumId") albumId: String): ApiEnvelope<Unit>

    @GET("library/artists")
    suspend fun getFollowedArtists(@Query("limit") limit: Int = 100): ApiEnvelope<List<ArtistDto>>

    @POST("library/artists/follow")
    suspend fun followArtist(@Body body: FollowArtistBody): ApiEnvelope<Unit>

    @DELETE("library/artists/{artistId}/follow")
    suspend fun unfollowArtist(@Path("artistId") artistId: String): ApiEnvelope<Unit>

    // Playlists
    @GET("playlists/me")
    suspend fun getMyPlaylists(): ApiEnvelope<List<PlaylistDto>>

    @GET("playlists/{id}")
    suspend fun getPlaylist(@Path("id") playlistId: String): ApiEnvelope<PlaylistDto>

    @POST("playlists")
    suspend fun createPlaylist(@Body body: CreatePlaylistBody): ApiEnvelope<PlaylistDto>

    @DELETE("playlists/{id}")
    suspend fun deletePlaylist(@Path("id") playlistId: String): ApiEnvelope<Unit>

    @PUT("playlists/{id}")
    suspend fun updatePlaylist(
        @Path("id") playlistId: String,
        @Body body: UpdatePlaylistBody,
    ): ApiEnvelope<PlaylistDto>

    @POST("playlists/{id}/tracks")
    suspend fun addTrackToPlaylist(
        @Path("id") playlistId: String,
        @Body body: AddPlaylistTrackBody,
    ): ApiEnvelope<Unit>

    @DELETE("playlists/{id}/tracks/{trackId}")
    suspend fun removeTrackFromPlaylist(
        @Path("id") playlistId: String,
        @Path("trackId") trackId: String,
    ): ApiEnvelope<Unit>

    @PUT("playlists/{id}/tracks/reorder")
    suspend fun reorderPlaylistTrack(
        @Path("id") playlistId: String,
        @Body body: ReorderPlaylistTrackBody,
    ): ApiEnvelope<Unit>

    // Social & Profile stats
    @GET("social/followers/{userId}")
    suspend fun getUserFollowers(
        @Path("userId") userId: String,
        @Query("limit") limit: Int = 1,
        @Query("offset") offset: Int = 0,
    ): FollowersResponseDto

    @GET("social/following/{userId}")
    suspend fun getUserFollowing(
        @Path("userId") userId: String,
        @Query("limit") limit: Int = 1,
        @Query("offset") offset: Int = 0,
    ): FollowersResponseDto

    @GET("users/{userId}/music-status")
    suspend fun getUserMusicStatus(
        @Path("userId") userId: String,
    ): ApiEnvelope<MusicStatusDto>
}
