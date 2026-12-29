package ir.muse.app.data.onboarding

import ir.muse.app.data.music.ArtistDto
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

@Serializable
data class GenreDto(
    val id: String = "",
    val name: String = "",
    val slug: String = "",
)

@Serializable
data class OnboardingCompleteBody(
    @SerialName("genre_ids") val genreIds: List<String> = emptyList(),
    @SerialName("favorite_artist_ids") val favoriteArtistIds: List<String> = emptyList(),
)

interface OnboardingApi {
    @GET("catalog/genres")
    suspend fun getGenres(
        @Query("limit") limit: Int = 40,
        @Query("offset") offset: Int = 0,
    ): List<GenreDto>

    @GET("catalog/artists")
    suspend fun getArtists(
        @Query("limit") limit: Int = 40,
        @Query("offset") offset: Int = 0,
    ): List<ArtistDto>

    @POST("onboarding/complete")
    suspend fun completeOnboarding(
        @Body body: OnboardingCompleteBody,
    ): Response<Unit>

    @POST("onboarding/skip")
    suspend fun skipOnboarding(): Response<Unit>
}
