package ir.muse.app.core.network

import ir.muse.app.core.security.SecureTokenStorage
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.Route

class AuthInterceptor(
    private val tokenStorage: SecureTokenStorage,
    private val apiHost: String,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        // Never leak Bearer or X-Device-ID to S3 presigned URLs or third-party CDNs
        // (AWS S3 rejects requests containing both X-Amz-Signature and Authorization: Bearer).
        if (!original.url.host.equals(apiHost, ignoreCase = true)) {
            return chain.proceed(original)
        }
        val builder = original.newBuilder()
            .header("X-Device-ID", tokenStorage.getDeviceIdBlocking())

        val token = tokenStorage.getAccessTokenBlocking()
        if (!token.isNullOrBlank() && original.header("Authorization") == null) {
            builder.header("Authorization", "Bearer $token")
        }
        return chain.proceed(builder.build())
    }
}

@Serializable
private data class RefreshRequestDto(
    @SerialName("refreshToken") val refreshToken: String = "",
)

@Serializable
private data class RefreshResponseDataDto(
    @SerialName("access_token") val accessToken: String = "",
    @SerialName("refresh_token") val refreshToken: String = "",
)

/**
 * Serializes concurrent HTTP 401 refresh calls so the backend token-family
 * never receives duplicate simultaneous refresh requests.
 */
class TokenRefreshAuthenticator(
    private val baseUrl: String,
    private val tokenStorage: SecureTokenStorage,
    private val json: Json,
    private val refreshClient: OkHttpClient,
    private val onSessionExpired: () -> Unit,
) : Authenticator {

    private val lock = Any()

    override fun authenticate(route: Route?, response: Response): Request? {
        // Avoid infinite retry loops.
        if (responseCount(response) >= 2) return null
        val path = response.request.url.encodedPath
        if (path.endsWith("/auth/refresh") || path.contains("/auth/otp/")) return null

        synchronized(lock) {
            val currentToken = tokenStorage.getAccessTokenBlocking()
            val requestAuth = response.request.header("Authorization")

            // Another thread already refreshed while we waited for the lock.
            if (!currentToken.isNullOrBlank() && requestAuth != null && requestAuth != "Bearer $currentToken") {
                return response.request.newBuilder()
                    .header("Authorization", "Bearer $currentToken")
                    .build()
            }

            val refreshToken = tokenStorage.getRefreshTokenBlocking()
            if (refreshToken.isNullOrBlank()) {
                runBlocking { tokenStorage.clearTokens() }
                onSessionExpired()
                return null
            }

            val bodyJson = json.encodeToString(
                RefreshRequestDto.serializer(),
                RefreshRequestDto(
                    refreshToken = refreshToken,
                ),
            )
            val refreshUrl = "${baseUrl.trimEnd('/')}/auth/refresh"
            val refreshReq = Request.Builder()
                .url(refreshUrl)
                .post(bodyJson.toRequestBody("application/json".toMediaType()))
                .build()

            val refreshResp = runCatching { refreshClient.newCall(refreshReq).execute() }.getOrNull()
                ?: return null

            refreshResp.use { resp ->
                if (!resp.isSuccessful) {
                    // Only invalidate the persisted session on explicit auth/validation rejection.
                    // Transient 5xx / gateway / rate-limit errors must NOT log the user out.
                    if (resp.code == 401 || resp.code == 403 || resp.code == 400 || resp.code == 422) {
                        runBlocking { tokenStorage.clearTokens() }
                        onSessionExpired()
                    }
                    return null
                }
                val raw = resp.body?.string() ?: return null
                val parsed = runCatching {
                    json.decodeFromString(ApiEnvelope.serializer(RefreshResponseDataDto.serializer()), raw)
                }.getOrNull()
                val tokens = parsed?.data ?: return null

                runBlocking {
                    tokenStorage.saveTokens(tokens.accessToken, tokens.refreshToken)
                }

                return response.request.newBuilder()
                    .header("Authorization", "Bearer ${tokens.accessToken}")
                    .build()
            }
        }
    }

    private fun responseCount(response: Response): Int {
        var count = 1
        var prior = response.priorResponse
        while (prior != null) {
            count++
            prior = prior.priorResponse
        }
        return count
    }
}
