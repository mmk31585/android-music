package ir.muse.app.data.auth

import ir.muse.app.core.security.SecureTokenStorage
import ir.muse.app.domain.model.User
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface AuthState {
    data object Loading : AuthState
    data object Unauthenticated : AuthState
    data class Authenticated(val user: User) : AuthState
}

class AuthRepository(
    private val api: AuthApi,
    private val tokenStorage: SecureTokenStorage,
) {
    private val _authState = MutableStateFlow<AuthState>(AuthState.Loading)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    private fun AuthUserDto.toDomain(): User = User(
        id = id,
        username = username.orEmpty(),
        displayName = displayName ?: displayNameSnake ?: username.orEmpty(),
        bio = bio.orEmpty(),
        avatarUrl = avatarUrl ?: avatarUrlSnake,
        role = role,
    )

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
        val token = tokenStorage.getAccessToken()
        if (token.isNullOrBlank()) {
            _authState.value = AuthState.Unauthenticated
            return
        }
        runCatching { api.me() }
            .onSuccess { env ->
                val user = env.data?.toDomain()
                _authState.value = if (user != null) AuthState.Authenticated(user) else AuthState.Unauthenticated
            }
            .onFailure {
                _authState.value = AuthState.Unauthenticated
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
            tokenStorage.saveTokens(data.accessToken, data.refreshToken)
            val user = data.user?.toDomain() ?: api.me().data?.toDomain()
            if (user != null) _authState.value = AuthState.Authenticated(user)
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
            tokenStorage.saveTokens(data.accessToken, data.refreshToken)
        }
        if (!avatarUrl.isNullOrBlank()) {
            runCatching { api.updateProfile(UpdateProfileBody(avatarUrl = avatarUrl)) }
        }
        val user = runCatching { api.me().data?.toDomain() }.getOrNull()
            ?: data.user?.toDomain()
            ?: error("اطلاعات کاربری دریافت نشد.")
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
        _authState.value = AuthState.Authenticated(user)
        user
    }

    suspend fun logout() {
        runCatching { api.logout() }
        tokenStorage.clearTokens()
        _authState.value = AuthState.Unauthenticated
    }

    fun onSessionExpired() {
        _authState.value = AuthState.Unauthenticated
    }
}
