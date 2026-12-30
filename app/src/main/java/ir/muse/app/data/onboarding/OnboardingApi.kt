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
    @SerialName("name_fa") val nameFa: String? = null,
    val slug: String = "",
    @SerialName("is_onboarding") val isOnboarding: Boolean = false,
) {
    /** Display label preferring Persian `name_fa`, falling back to canonical map or English `name`. */
    fun displayNameFa(): String {
        nameFa?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        return canonicalGenreLabelFa(slug.ifBlank { name }) ?: name
    }

    fun isJunkGenre(): Boolean {
        val s = "${name.lowercase()} ${slug.lowercase()}"
        return s.contains(".com") || s.contains(".ir") || s.contains(".net") ||
            s.contains("solahang") || name.trim().lowercase() in setOf("music", "audio", "unknown", "other", "mp3")
    }
}

private val CANONICAL_GENRE_LABELS_FA = mapOf(
    "pop" to "پاپ",
    "hip-hop" to "رپ و هیپ‌هاپ",
    "rap" to "رپ و هیپ‌هاپ",
    "traditional" to "سنتی و اصیل",
    "rock" to "راک",
    "indie" to "آلترناتیو و ایندی",
    "alternative" to "آلترناتیو و ایندی",
    "electronic" to "الکترونیک",
    "electro" to "الکترونیک",
    "rnb" to "آر اند بی و سول",
    "soul" to "آر اند بی و سول",
    "instrumental" to "بی‌کلام",
    "classical" to "کلاسیک",
    "lofi" to "لو-فای و آرام",
    "ambient" to "لو-فای و آرام",
    "folk" to "محلی و تلفیقی",
    "fusion" to "محلی و تلفیقی",
    "jazz" to "جاز و بلوز",
    "blues" to "جاز و بلوز",
    "latin" to "لاتین و رگی",
    "reggae" to "لاتین و رگی",
    "dance" to "الکترونیک",
    "metal" to "راک و متال",
    "funk" to "آر اند بی و سول",
    "country" to "لاتین و رگی",
    "new-age" to "بی‌کلام",
)

internal fun canonicalGenreLabelFa(slugOrName: String): String? {
    val key = slugOrName.trim().lowercase().replace(' ', '-')
    return CANONICAL_GENRE_LABELS_FA[key]
}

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
        @Query("onboarding") onboarding: Boolean? = null,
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
