package ir.muse.app.data.auth

import ir.muse.app.core.security.SecureTokenStorage
import ir.muse.app.domain.model.User
import ir.muse.app.domain.model.resolveAssetUrl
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
    private val apiBaseUrl: String = "",
) {
    private val _authState = MutableStateFlow<AuthState>(AuthState.Loading)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()
    private val sessionGen = AtomicInteger(0)

    private fun AuthUserDto.toDomain(): User = User(
        id = id,
        username = username.orEmpty(),
        displayName = resolvedDisplayName(),
        email = email?.takeIf { it.isNotBlank() },
        phone = phone?.takeIf { it.isNotBlank() },
        bio = bio.orEmpty(),
        avatarUrl = resolveAssetUrl(resolvedAvatarUrl(), apiBaseUrl),
        role = role,
        followersCount = followersCount ?: followersCountSnake ?: 0,
        followingCount = followingCount ?: followingCountSnake ?: 0,
        playlistsCount = playlistsCount ?: playlistsCountSnake ?: 0,
        likedTracksCount = likedTracksCount ?: likedTracksCountSnake ?: 0,
    )

    private fun User.toDto(): AuthUserDto = AuthUserDto(
        id = id,
        email = email,
        phone = phone,
        username = username,
        displayName = displayName,
        bio = bio,
        avatarUrl = avatarUrl,
        role = role,
        followersCount = followersCount,
        followingCount = followingCount,
        playlistsCount = playlistsCount,
        likedTracksCount = likedTracksCount,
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
        user?.let {
            if (it.id.isNotBlank()) return it.toDomain()
        }
        val userId = id?.takeIf { it.isNotBlank() } ?: user?.id?.takeIf { it.isNotBlank() } ?: return null
        val resolvedName = listOfNotNull(displayName, displayNameSnake, fullName, fullNameSnake, name, username)
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
        val rawAvatar = listOfNotNull(avatarUrl, avatarUrlSnake, profileImageUrl, profileImageUrlSnake, picture)
            .firstOrNull { it.isNotBlank() }
        return User(
            id = userId,
            username = username.orEmpty(),
            displayName = resolvedName,
            email = email?.takeIf { it.isNotBlank() },
            phone = phone?.takeIf { it.isNotBlank() },
            bio = bio.orEmpty(),
            avatarUrl = resolveAssetUrl(rawAvatar, apiBaseUrl),
            role = role,
            followersCount = followersCount ?: followersCountSnake ?: 0,
            followingCount = followingCount ?: followingCountSnake ?: 0,
            playlistsCount = playlistsCount ?: playlistsCountSnake ?: 0,
            likedTracksCount = likedTracksCount ?: likedTracksCountSnake ?: 0,
        )
    }

    private suspend fun hydrateFromMe(fallback: User?, gen: Int): User? {
        val fresh = runCatching { api.me().data?.toDomain() }.getOrNull()
        val resolved = when {
            fresh != null && fallback != null -> fresh.copy(
                displayName = fresh.displayName.ifBlank { fallback.displayName },
                username = fresh.username.ifBlank { fallback.username },
                email = fresh.email ?: fallback.email,
                phone = fresh.phone ?: fallback.phone,
                bio = fresh.bio.ifBlank { fallback.bio },
                avatarUrl = fresh.avatarUrl ?: fallback.avatarUrl,
                followersCount = maxOf(fresh.followersCount, fallback.followersCount),
                followingCount = maxOf(fresh.followingCount, fallback.followingCount),
                playlistsCount = maxOf(fresh.playlistsCount, fallback.playlistsCount),
                likedTracksCount = maxOf(fresh.likedTracksCount, fallback.likedTracksCount),
            )
            fresh != null -> fresh
            else -> fallback
        }
        if (resolved != null && sessionGen.get() == gen) {
            persistUser(resolved)
            _authState.value = AuthState.Authenticated(resolved)
        }
        return resolved
    }

    suspend fun refreshMe(): Result<User> = runCatching {
        val gen = sessionGen.get()
        val current = (_authState.value as? AuthState.Authenticated)?.user ?: loadCachedUser()
        val fresh = api.me().data?.toDomain() ?: error("اطلاعات کاربری دریافت نشد.")
        val merged = if (current != null) {
            fresh.copy(
                avatarUrl = fresh.avatarUrl ?: current.avatarUrl,
                email = fresh.email ?: current.email,
                phone = fresh.phone ?: current.phone,
            )
        } else {
            fresh
        }
        if (sessionGen.get() == gen) {
            persistUser(merged)
            _authState.value = AuthState.Authenticated(merged)
        }
        merged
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
                    val merged = if (cachedUser != null) {
                        user.copy(
                            avatarUrl = user.avatarUrl ?: cachedUser.avatarUrl,
                            email = user.email ?: cachedUser.email,
                            phone = user.phone ?: cachedUser.phone,
                        )
                    } else {
                        user
                    }
                    persistUser(merged)
                    _authState.value = AuthState.Authenticated(merged)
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
            val gen = sessionGen.incrementAndGet()
            tokenStorage.saveTokens(data.accessToken, data.refreshToken)
            val immediate = data.user?.takeIf { it.id.isNotBlank() }?.toDomain()
            if (immediate != null) {
                persistUser(immediate)
                _authState.value = AuthState.Authenticated(immediate)
            }
            hydrateFromMe(immediate, gen)
        }
        data
    }

    suspend fun loginWithGoogle(idToken: String): Result<OtpVerifyResponseDto> = runCatching {
        val res = api.loginWithGoogle(GoogleLoginBody(idToken = idToken))
        val data = res.data ?: error(res.message ?: "ورود با گوگل ناموفق بود.")
        if (data.accessToken.isNullOrBlank() || data.refreshToken.isNullOrBlank()) {
            error("توکن نشست از سرور دریافت نشد.")
        }
        val gen = sessionGen.incrementAndGet()
        tokenStorage.saveTokens(data.accessToken, data.refreshToken)
        val immediate = data.user?.takeIf { it.id.isNotBlank() }?.toDomain()
        if (immediate != null) {
            persistUser(immediate)
            _authState.value = AuthState.Authenticated(immediate)
        }
        hydrateFromMe(immediate, gen)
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
        val gen = if (!data.accessToken.isNullOrBlank() && !data.refreshToken.isNullOrBlank()) {
            tokenStorage.saveTokens(data.accessToken, data.refreshToken)
            sessionGen.incrementAndGet()
        } else {
            sessionGen.get()
        }
        if (!avatarUrl.isNullOrBlank()) {
            runCatching { api.updateProfile(UpdateProfileBody(avatarUrl = avatarUrl)) }
        }
        val fallback = data.user?.takeIf { it.id.isNotBlank() }?.toDomain()
        hydrateFromMe(fallback, gen) ?: error("اطلاعات کاربری دریافت نشد.")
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
        val current = (_authState.value as? AuthState.Authenticated)?.user
        val updated = res.data?.toDomain() ?: api.me().data?.toDomain() ?: error("به‌روزرسانی پروفایل ناموفق بود.")
        val merged = if (current != null) {
            updated.copy(
                avatarUrl = updated.avatarUrl ?: resolveAssetUrl(avatarUrl, apiBaseUrl) ?: current.avatarUrl,
                email = updated.email ?: current.email,
                phone = updated.phone ?: current.phone,
            )
        } else {
            updated
        }
        sessionGen.incrementAndGet()
        persistUser(merged)
        _authState.value = AuthState.Authenticated(merged)
        merged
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
