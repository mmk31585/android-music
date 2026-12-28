package ir.muse.app.data.auth

import ir.muse.app.core.security.SecureTokenStorage
import ir.muse.app.domain.model.User
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.util.concurrent.atomic.AtomicInteger

sealed interface AuthState {
    data object Loading : AuthState
    data object Unauthenticated : AuthState
    data class Authenticated(val user: User) : AuthState
}

class AuthRepository(
    private val api: AuthApi,
    private val tokenStorage: SecureTokenStorage,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    private val _authState = MutableStateFlow<AuthState>(AuthState.Loading)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()
    private val sessionGen = AtomicInteger(0)

    private fun AuthUserDto.toDomain(): User = User(
        id = id,
        username = username.orEmpty(),
        displayName = displayName ?: displayNameSnake ?: username.orEmpty(),
        bio = bio.orEmpty(),
        avatarUrl = avatarUrl ?: avatarUrlSnake,
        role = role,
    )

    private fun User.toDto(): AuthUserDto = AuthUserDto(
        id = id,
        username = username,
        displayName = displayName,
        bio = bio,
        avatarUrl = avatarUrl,
        role = role,
    )

    private suspend fun persistUser(user: User) {
        runCatching {
            val encoded = json.encodeToString(AuthUserDto.serializer(), user.toDto())
            tokenStorage.saveUserJson(encoded)
        }
    }

    private suspend fun loadCachedUser(): User? {
        val raw = tokenStorage.getUserJson() ?: return null
        return runCatching {
            json.decodeFromString(AuthUserDto.serializer(), raw).toDomain()
        }.getOrNull()
    }

    private fun MeResponseDto.toDomain(): User? {
        user?.let { return it.toDomain() }
        val userId = id ?: return null
        return User(
            id = userId,
            username = username.orEmpty(),
            displayName = displayName ?: displayNameSnake ?: username.orEmpty(),
            bio = bio.orEmpty(),
            avatarUrl = avatarUrl ?: avatarUrlSnake,
            role = role,
        )
    }

    suspend fun restoreSession() {
        val gen = sessionGen.get()
        val accessToken = tokenStorage.getAccessToken()
        val refreshToken = tokenStorage.getRefreshToken()
        if (accessToken.isNullOrBlank() && refreshToken.isNullOrBlank()) {
            if (sessionGen.get() == gen) {
                _authState.value = AuthState.Unauthenticated
            }
            return
        }

        // Restore cached user immediately so cold starts stay logged in offline or on slow networks.
        val cachedUser = loadCachedUser()
        if (cachedUser != null && sessionGen.get() == gen) {
            _authState.value = AuthState.Authenticated(cachedUser)
        }

        runCatching { api.me() }
            .onSuccess { env ->
                if (sessionGen.get() != gen) return@onSuccess
                val user = env.data?.toDomain()
                if (user != null) {
                    persistUser(user)
                    _authState.value = AuthState.Authenticated(user)
                } else if (cachedUser == null) {
                    _authState.value = AuthState.Unauthenticated
                }
            }
            .onFailure { err ->
                if (sessionGen.get() != gen) return@onFailure
                val code = (err as? HttpException)?.code()
                if (code == 401 || code == 403) {
                    tokenStorage.clearTokens()
                    _authState.value = AuthState.Unauthenticated
                } else if (cachedUser != null) {
                    // Keep the cached session on transient network/server errors.
                    _authState.value = AuthState.Authenticated(cachedUser)
                } else {
                    // No cached user and unreachable network: keep tokens persisted for retry
                    // rather than destroying the user's login session.
                    _authState.value = AuthState.Unauthenticated
                }
            }
    }

    suspend fun requestOtp(phone: String): Result<OtpRequestResultDto> = runCatching {
        val deviceId = tokenStorage.getOrCreateDeviceId()
        val res = api.requestOtp(OtpRequestBody(phone = phone.trim(), deviceId = deviceId))
        res.data ?: error(res.message ?: "درخواست کد تأیید ناموفق بود.")
    }

    suspend fun resendOtp(requestId: String): Result<OtpRequestResultDto> = runCatching {
        val deviceId = tokenStorage.getOrCreateDeviceId()
        val res = api.resendOtp(OtpResendBody(requestId = requestId, deviceId = deviceId))
        res.data ?: error(res.message ?: "ارسال مجدد کد ناموفق بود.")
    }

    suspend fun verifyOtp(requestId: String, code: String): Result<OtpVerifyResponseDto> = runCatching {
        val res = api.verifyOtp(OtpVerifyBody(requestId = requestId, code = code.trim()))
        val data = res.data ?: error(res.message ?: "کد تأیید نامعتبر است.")
        if (!data.requiresCompletion && !data.accessToken.isNullOrBlank() && !data.refreshToken.isNullOrBlank()) {
            sessionGen.incrementAndGet()
            tokenStorage.saveTokens(data.accessToken, data.refreshToken)
            val user = data.user?.toDomain() ?: api.me().data?.toDomain()
            if (user != null) {
                persistUser(user)
                _authState.value = AuthState.Authenticated(user)
            }
        }
        data
    }

    suspend fun loginWithGoogle(idToken: String): Result<OtpVerifyResponseDto> = runCatching {
        val res = api.loginWithGoogle(GoogleLoginBody(idToken = idToken))
        val data = res.data ?: error(res.message ?: "ورود با گوگل ناموفق بود.")
        if (data.accessToken.isNullOrBlank() || data.refreshToken.isNullOrBlank()) {
            error("توکن نشست از سرور دریافت نشد.")
        }
        sessionGen.incrementAndGet()
        tokenStorage.saveTokens(data.accessToken, data.refreshToken)
        val user = data.user?.toDomain() ?: api.me().data?.toDomain()
        if (user != null) {
            persistUser(user)
            _authState.value = AuthState.Authenticated(user)
        }
        data
    }

    suspend fun completeProfile(
        completionToken: String,
        username: String,
        avatarUrl: String?,
    ): Result<User> = runCatching {
        val res = api.completeOtp(
            OtpCompleteBody(
                completionToken = completionToken,
                username = username.trim(),
                displayName = username.trim(),
            ),
        )
        val data = res.data ?: error(res.message ?: "ثبت پروفایل ناموفق بود.")
        if (!data.accessToken.isNullOrBlank() && !data.refreshToken.isNullOrBlank()) {
            sessionGen.incrementAndGet()
            tokenStorage.saveTokens(data.accessToken, data.refreshToken)
        }
        if (!avatarUrl.isNullOrBlank()) {
            runCatching { api.updateProfile(UpdateProfileBody(avatarUrl = avatarUrl)) }
        }
        val user = runCatching { api.me().data?.toDomain() }.getOrNull()
            ?: data.user?.toDomain()
            ?: error("اطلاعات کاربری دریافت نشد.")
        persistUser(user)
        _authState.value = AuthState.Authenticated(user)
        user
    }

    suspend fun updateProfile(
        displayName: String? = null,
        bio: String? = null,
        avatarUrl: String? = null,
    ): Result<User> = runCatching {
        val res = api.updateProfile(
            UpdateProfileBody(
                displayName = displayName,
                bio = bio,
                avatarUrl = avatarUrl,
            ),
        )
        val user = res.data?.toDomain() ?: api.me().data?.toDomain() ?: error("به‌روزرسانی پروفایل ناموفق بود.")
        sessionGen.incrementAndGet()
        persistUser(user)
        _authState.value = AuthState.Authenticated(user)
        user
    }

    suspend fun logout() {
        sessionGen.incrementAndGet()
        runCatching { api.logout() }
        tokenStorage.clearTokens()
        _authState.value = AuthState.Unauthenticated
    }

    fun onSessionExpired() {
        sessionGen.incrementAndGet()
        _authState.value = AuthState.Unauthenticated
    }
}
