package ir.muse.app.data.auth

import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import ir.muse.app.core.designsystem.stableCoverCacheKey
import ir.muse.app.core.network.ApiEnvelope
import ir.muse.app.core.security.SecureTokenStorage
import ir.muse.app.domain.model.avatarUrlsMatch
import ir.muse.app.domain.model.resolveAssetUrl
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileAndAvatarTest {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    @Test
    fun `MeResponseDto deserializes Google-only user without phone`() {
        val raw = """
            {
              "success": true,
              "data": {
                "user": {
                  "id": "u-google-1",
                  "email": "sara@gmail.com",
                  "username": "sara",
                  "name": "سارا رضایی",
                  "picture": "https://lh3.googleusercontent.com/a/ACg8ocXYZ=s96-c",
                  "role": "listener",
                  "followers_count": 12,
                  "following_count": 8,
                  "playlists_count": 3,
                  "liked_tracks_count": 24
                }
              }
            }
        """.trimIndent()

        val env = json.decodeFromString(ApiEnvelope.serializer(MeResponseDto.serializer()), raw)
        val user = env.data?.user!!

        assertEquals("u-google-1", user.id)
        assertEquals("sara@gmail.com", user.email)
        assertNull(user.phone)
        assertEquals("سارا رضایی", user.resolvedDisplayName())
        assertEquals("https://lh3.googleusercontent.com/a/ACg8ocXYZ=s96-c", user.resolvedAvatarUrl())
        assertEquals(12, user.followersCountSnake)
        assertEquals(8, user.followingCountSnake)
        assertEquals(3, user.playlistsCountSnake)
        assertEquals(24, user.likedTracksCountSnake)
    }

    @Test
    fun `MeResponseDto deserializes Phone-only user without email`() {
        val raw = """
            {
              "success": true,
              "data": {
                "user": {
                  "id": "u-phone-1",
                  "phone": "+989123456789",
                  "username": "ali_m",
                  "display_name": "علی محمدی",
                  "profile_image_url": "/assets/avatars/muse_avatar_03_earbuds_mint.png",
                  "role": "listener"
                }
              }
            }
        """.trimIndent()

        val env = json.decodeFromString(ApiEnvelope.serializer(MeResponseDto.serializer()), raw)
        val user = env.data?.user!!

        assertEquals("u-phone-1", user.id)
        assertNull(user.email)
        assertEquals("+989123456789", user.phone)
        assertEquals("علی محمدی", user.resolvedDisplayName())
        assertEquals("/assets/avatars/muse_avatar_03_earbuds_mint.png", user.resolvedAvatarUrl())
    }

    @Test
    fun `AuthRepository hydrates and persists normalized avatarUrl after Google login`() = runTest {
        val savedUser = mutableListOf<String>()
        val storage = mockk<SecureTokenStorage>(relaxed = true)
        every { storage.getDeviceIdBlocking() } returns "dev-1"
        coEvery { storage.saveUserJson(capture(savedUser)) } returns Unit

        val api = mockk<AuthApi>()
        coEvery { api.loginWithGoogle(any()) } returns ApiEnvelope(
            success = true,
            data = OtpVerifyResponseDto(
                user = AuthUserDto(
                    id = "u-1",
                    email = "test@gmail.com",
                    username = "tester",
                    displayName = "تستر",
                    avatarUrl = "/uploads/avatars/me.png",
                ),
                accessToken = "acc-1",
                refreshToken = "ref-1",
            ),
        )
        coEvery { api.me() } returns ApiEnvelope(
            success = true,
            data = MeResponseDto(
                user = AuthUserDto(
                    id = "u-1",
                    email = "test@gmail.com",
                    username = "tester",
                    displayName = "تستر",
                    avatarUrlSnake = "https://lh3.googleusercontent.com/a/abc=s96-c",
                ),
            ),
        )

        val repo = AuthRepository(
            api = api,
            tokenStorage = storage,
            json = json,
            apiBaseUrl = "https://music-three-coral.vercel.app/api/v1/",
        )
        repo.loginWithGoogle("google-id-token").getOrThrow()

        val authed = repo.authState.value as AuthState.Authenticated
        assertEquals("https://lh3.googleusercontent.com/a/abc=s96-c", authed.user.avatarUrl)
        assertTrue(savedUser.isNotEmpty())
        assertEquals(
            "https://music-three-coral.vercel.app/uploads/avatars/me.png",
            resolveAssetUrl("/uploads/avatars/me.png", "https://music-three-coral.vercel.app/api/v1/"),
        )
        assertTrue(
            avatarUrlsMatch(
                "https://music-three-coral.vercel.app/assets/avatars/muse_avatar_01_headphones_lavender.png",
                "/assets/avatars/muse_avatar_01_headphones_lavender.png",
            ),
        )
    }

    @Test
    fun `stableCoverCacheKey preserves Google avatar sizing params and strips AWS X-Amz params`() {
        val googleWithSuffix = "https://lh3.googleusercontent.com/a/ACg8ocXYZ=s96-c"
        val googleWithQuery = "https://lh3.googleusercontent.com/a/ACg8ocXYZ?sz=96&token=keep"
        val s3Presigned = "https://bucket.s3.amazonaws.com/covers/art.jpg?v=2&X-Amz-Algorithm=AWS4-HMAC-SHA256&X-Amz-Signature=deadbeef&X-Amz-Expires=3600"

        assertEquals(googleWithSuffix, stableCoverCacheKey(googleWithSuffix))
        assertEquals(googleWithQuery, stableCoverCacheKey(googleWithQuery))
        assertEquals("https://bucket.s3.amazonaws.com/covers/art.jpg?v=2", stableCoverCacheKey(s3Presigned))
    }
}
