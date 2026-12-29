package ir.muse.app.feature.party

import ir.muse.app.core.network.ApiEnvelope
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

@Serializable
data class ListeningPartyDto(
    val id: String = "",
    @SerialName("host_id") val hostId: String = "",
    val title: String = "",
    val description: String? = null,
    @SerialName("cover_url") val coverUrl: String? = null,
    @SerialName("current_track_cover") val currentTrackCover: String? = null,
    @SerialName("current_track_id") val currentTrackId: String? = null,
    @SerialName("is_public") val isPublic: Boolean = true,
    val status: String = "active",
    @SerialName("participant_count") val participantCount: Int = 0,
)

@Serializable
data class CreatePartyBody(
    val title: String = "",
    @SerialName("is_public") val isPublic: Boolean = true,
    val description: String? = null,
    @SerialName("track_id") val trackId: String? = null,
)

@Serializable
data class PartyTrackSummaryDto(
    val id: String = "",
    val title: String = "",
    @SerialName("artist_name") val artistName: String = "",
    @SerialName("album_title") val albumTitle: String? = null,
    @SerialName("cover_url") val coverUrl: String? = null,
    @SerialName("duration_seconds") val durationSeconds: Int? = null,
)

@Serializable
data class PartyUserSummaryDto(
    val id: String = "",
    val username: String = "",
    @SerialName("avatar_url") val avatarUrl: String? = null,
)

@Serializable
data class PartyNowPlayingDto(
    val track: PartyTrackSummaryDto = PartyTrackSummaryDto(),
    @SerialName("started_at") val startedAt: String = "",
    @SerialName("suggested_by") val suggestedBy: PartyUserSummaryDto? = null,
    val source: String = "vote",
)

@Serializable
data class PartyCandidateDto(
    val id: String = "",
    @SerialName("room_id") val roomId: String = "",
    val track: PartyTrackSummaryDto = PartyTrackSummaryDto(),
    @SerialName("suggested_by") val suggestedBy: PartyUserSummaryDto = PartyUserSummaryDto(),
    @SerialName("vote_count") val voteCount: Int = 0,
    @SerialName("has_voted") val hasVoted: Boolean = false,
    @SerialName("created_at") val createdAt: String = "",
)

@Serializable
data class PartyQueueStateDto(
    @SerialName("now_playing") val nowPlaying: PartyNowPlayingDto? = null,
    val candidates: List<PartyCandidateDto> = emptyList(),
)

@Serializable
data class SuggestTrackBody(
    @SerialName("track_id") val trackId: String = "",
)

interface PartyApi {
    @GET("social/parties")
    suspend fun listParties(
        @Query("limit") limit: Int = 30,
        @Query("offset") offset: Int = 0,
    ): ApiEnvelope<List<ListeningPartyDto>>

    @POST("social/parties")
    suspend fun createParty(@Body body: CreatePartyBody): ApiEnvelope<ListeningPartyDto>

    @POST("social/parties/{id}/join")
    suspend fun joinParty(@Path("id") partyId: String): ApiEnvelope<Unit>

    @GET("social/rooms/{id}/queue/state")
    suspend fun getQueueState(@Path("id") roomId: String): ApiEnvelope<PartyQueueStateDto>

    @POST("social/rooms/{id}/queue/suggest")
    suspend fun suggestTrack(
        @Path("id") roomId: String,
        @Body body: SuggestTrackBody,
    ): ApiEnvelope<Unit>

    @POST("social/rooms/{id}/queue/{candidateId}/vote")
    suspend fun castVote(
        @Path("id") roomId: String,
        @Path("candidateId") candidateId: String,
    ): ApiEnvelope<Unit>
}
