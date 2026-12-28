package ir.muse.app.data.auth

import ir.muse.app.core.network.ApiEnvelope
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT

@Serializable
data class OtpRequestBody(
    val phone: String,
    val deviceId: String? = null,
    val purpose: String = "login",
)

@Serializable
data class OtpRequestResultDto(
    val requestId: String,
    val expiresIn: Long = 120,
    val resendAfter: Long = 60,
)

@Serializable
data class OtpResendBody(
    val requestId: String,
    val deviceId: String? = null,
)

@Serializable
data class OtpVerifyBody(
    val requestId: String,
    val code: String,
)

@Serializable
data class OtpCompleteBody(
    val completionToken: String,
    val username: String,
    val displayName: String? = null,
)

@Serializable
data class GoogleLoginBody(
    @SerialName("id_token") val idToken: String,
)

@Serializable
data class AuthUserDto(
    val id: String,
    val username: String? = null,
    @SerialName("display_name") val displayNameSnake: String? = null,
    val displayName: String? = null,
    val bio: String? = null,
    @SerialName("avatar_url") val avatarUrlSnake: String? = null,
    val avatarUrl: String? = null,
    val role: String = "user",
)

@Serializable
data class OtpVerifyResponseDto(
    val user: AuthUserDto? = null,
    val isNewUser: Boolean = false,
    val requiresCompletion: Boolean = false,
    val completionToken: String? = null,
    @SerialName("access_token") val accessToken: String? = null,
    @SerialName("refresh_token") val refreshToken: String? = null,
)

@Serializable
data class UpdateProfileBody(
    val displayName: String? = null,
    val username: String? = null,
    val bio: String? = null,
    val avatarUrl: String? = null,
)

@Serializable
data class MeResponseDto(
    val user: AuthUserDto? = null,
    val id: String? = null,
    val username: String? = null,
    @SerialName("display_name") val displayNameSnake: String? = null,
    val displayName: String? = null,
    val bio: String? = null,
    @SerialName("avatar_url") val avatarUrlSnake: String? = null,
    val avatarUrl: String? = null,
    val role: String = "user",
)

interface AuthApi {
    @POST("auth/otp/request")
    suspend fun requestOtp(@Body body: OtpRequestBody): ApiEnvelope<OtpRequestResultDto>

    @POST("auth/otp/resend")
    suspend fun resendOtp(@Body body: OtpResendBody): ApiEnvelope<OtpRequestResultDto>

    @POST("auth/otp/verify")
    suspend fun verifyOtp(@Body body: OtpVerifyBody): ApiEnvelope<OtpVerifyResponseDto>

    @POST("auth/otp/complete")
    suspend fun completeOtp(@Body body: OtpCompleteBody): ApiEnvelope<OtpVerifyResponseDto>

    @POST("auth/google")
    suspend fun loginWithGoogle(@Body body: GoogleLoginBody): ApiEnvelope<OtpVerifyResponseDto>

    @POST("auth/logout")
    suspend fun logout(): ApiEnvelope<Unit>

    @GET("auth/me")
    suspend fun me(): ApiEnvelope<MeResponseDto>

    @PUT("users/me/profile")
    suspend fun updateProfile(@Body body: UpdateProfileBody): ApiEnvelope<MeResponseDto>
}
