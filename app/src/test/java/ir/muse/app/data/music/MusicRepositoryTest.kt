package ir.muse.app.data.music

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import ir.muse.app.core.network.ApiEnvelope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicRepositoryTest {

    @Test
    fun `getLyrics caches result and avoids duplicate network calls`() = runTest {
        val api = mockk<MusicApi>()
        coEvery { api.getTrackLyrics("t1") } returns ApiEnvelope(
            success = true,
            data = LyricsDto(
                trackId = "t1",
                type = "lrc",
                isSynced = true,
                lines = listOf(
                    LyricsLineDto(timeSeconds = 1.5, text = "سطر اول"),
                    LyricsLineDto(timeSeconds = 4.0, text = "سطر دوم"),
                ),
            ),
        )
        val repo = MusicRepository(api = api, apiBaseUrl = "https://example.com/api/v1/")

        val first = repo.getLyrics("t1").getOrThrow()
        val second = repo.getLyrics("t1").getOrThrow()

        assertTrue(first.isSynced)
        assertEquals(2, first.lines.size)
        assertEquals(1_500L, first.lines[0].timeMs)
        assertEquals(first, second)
        coVerify(exactly = 1) { api.getTrackLyrics("t1") }
    }

    @Test
    fun `toggleFollowArtist calls follow and unfollow endpoints`() = runTest {
        val api = mockk<MusicApi>()
        coEvery { api.followArtist(any()) } returns ApiEnvelope(success = true, data = Unit)
        coEvery { api.unfollowArtist("a1") } returns ApiEnvelope(success = true, data = Unit)
        val repo = MusicRepository(api = api, apiBaseUrl = "https://example.com/api/v1/")

        assertEquals(true, repo.toggleFollowArtist("a1", currentlyFollowing = false).getOrThrow())
        assertEquals(false, repo.toggleFollowArtist("a1", currentlyFollowing = true).getOrThrow())
        coVerify(exactly = 1) { api.followArtist(FollowArtistBody("a1")) }
        coVerify(exactly = 1) { api.unfollowArtist("a1") }
    }
}
