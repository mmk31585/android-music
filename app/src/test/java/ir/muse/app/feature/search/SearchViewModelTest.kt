package ir.muse.app.feature.search

import io.mockk.coEvery
import io.mockk.mockk
import ir.muse.app.core.network.ApiEnvelope
import ir.muse.app.data.music.AlbumDto
import ir.muse.app.data.music.ArtistDto
import ir.muse.app.data.music.MusicApi
import ir.muse.app.data.music.MusicRepository
import ir.muse.app.data.music.PlaylistDto
import ir.muse.app.data.music.SearchResponseDto
import ir.muse.app.data.music.TrackArtistDto
import ir.muse.app.data.music.TrackDto
import ir.muse.app.domain.model.Artist
import ir.muse.app.domain.model.SearchResults
import ir.muse.app.domain.model.Track
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchViewModelTest {

    @Test
    fun `normalizePersianQuery unifies Arabic letters digits and ZWNJ`() {
        val normalized = normalizePersianQuery("  كِتابِ\u200Cهای۱۲۳  ")
        assertEquals("کتاب های123", normalized)
    }

    @Test
    fun `computeTopMatch prefers exact artist match and falls back to track match`() {
        val artist = Artist(id = "a1", name = "محسن چاوشی")
        val track = Track(id = "t1", title = "چاوشی شبانه", artistName = "هنرمند دیگر")
        val res = SearchResults(tracks = listOf(track), artists = listOf(artist))

        val artistTop = computeTopMatch("محسن چاوشی", res)
        assertTrue(artistTop is TopMatch.ArtistMatch)
        assertEquals("a1", (artistTop as TopMatch.ArtistMatch).artist.id)

        val trackTop = computeTopMatch("چاوشی شبانه", res)
        assertNotNull(trackTop)
        assertTrue(trackTop is TopMatch.TrackMatch)
        assertEquals("t1", (trackTop as TopMatch.TrackMatch).track.id)

        assertNull(computeTopMatch("عبارت نامرتبط", res))
    }

    @Test
    fun `search resolves relative covers aliases and falls back to player cover endpoint for tracks`() = runTest {
        val api = mockk<MusicApi>()
        coEvery { api.search("شب") } returns ApiEnvelope(
            success = true,
            data = SearchResponseDto(
                tracks = listOf(
                    TrackDto(id = "t-no-cover", title = "بدون کاور", coverKeySnake = "covers/bare-key.jpg"),
                    TrackDto(id = "t-rel", title = "کاور نسبی", imageUrlSnake = "/uploads/covers/rel.jpg"),
                    TrackDto(id = "t-api-rel", title = "مسیر ای‌پی‌آی", coverUrl = "api/v1/player/tracks/t-api-rel/cover"),
                ),
                artists = listOf(
                    ArtistDto(id = "ar-1", name = "هنرمند", photoUrlSnake = "/uploads/artists/ar1.jpg"),
                ),
                albums = listOf(
                    AlbumDto(
                        id = "al-1",
                        title = "آلبوم",
                        imageUrlSnake = "/uploads/albums/al1.jpg",
                        artists = listOf(TrackArtistDto(artistId = "ar-1", name = "هنرمند آلبوم", role = "primary", position = 0)),
                    ),
                ),
                playlists = listOf(
                    PlaylistDto(
                        id = "pl-1",
                        name = "پلی‌لیست",
                        imageUrlSnake = "/uploads/playlists/pl1.jpg",
                    ),
                ),
            ),
        )
        val repo = MusicRepository(api = api, apiBaseUrl = "https://music.example.com/api/v1/")

        val results = repo.search("شب").getOrThrow()

        assertEquals(
            "https://music.example.com/api/v1/player/tracks/t-no-cover/cover",
            results.tracks[0].coverUrl,
        )
        assertEquals(
            "https://music.example.com/uploads/covers/rel.jpg",
            results.tracks[1].coverUrl,
        )
        assertEquals(
            "https://music.example.com/api/v1/player/tracks/t-api-rel/cover",
            results.tracks[2].coverUrl,
        )
        assertEquals("https://music.example.com/uploads/artists/ar1.jpg", results.artists[0].imageUrl)
        assertEquals("https://music.example.com/uploads/albums/al1.jpg", results.albums[0].coverUrl)
        assertEquals("هنرمند آلبوم", results.albums[0].artistName)
        assertEquals("https://music.example.com/uploads/playlists/pl1.jpg", results.playlists[0].coverUrl)
        assertEquals(
            "https://music.example.com/api/v1/player/tracks/t-no-cover/cover",
            repo.trackCoverFallbackUrl("t-no-cover"),
        )
    }
}
