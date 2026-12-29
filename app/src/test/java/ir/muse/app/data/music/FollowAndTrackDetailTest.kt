package ir.muse.app.data.music

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import ir.muse.app.core.network.ApiEnvelope
import ir.muse.app.domain.model.Track
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class FollowAndTrackDetailTest {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    @Test
    fun `getFollowedArtists deserializes library artist_id and cover_url and hydrates StateFlow`() = runTest {
        val raw = """
            {
              "success": true,
              "data": [
                {
                  "artist_id": "ar-101",
                  "name": "محسن چاوشی",
                  "cover_url": "/uploads/artists/chavoshi.jpg",
                  "followed_at": "2026-12-20T12:00:00Z"
                },
                {
                  "name": "ردیف خراب بدون شناسه"
                }
              ],
              "page": 1,
              "limit": 100
            }
        """.trimIndent()
        val env = json.decodeFromString(ApiEnvelope.serializer(kotlinx.serialization.builtins.ListSerializer(ArtistDto.serializer())), raw)
        val api = mockk<MusicApi>()
        coEvery { api.getFollowedArtists(limit = 100) } returns env
        val repo = MusicRepository(api = api, apiBaseUrl = "https://music.example.com/api/v1/")

        val artists = repo.getFollowedArtists().getOrThrow()

        assertEquals(listOf("ar-101"), artists.map { it.id })
        assertEquals("محسن چاوشی", artists[0].name)
        assertEquals("https://music.example.com/uploads/artists/chavoshi.jpg", artists[0].imageUrl)
        assertEquals(setOf("ar-101"), repo.followedArtistIds.value)
        assertTrue(repo.isArtistFollowed("ar-101"))
    }

    @Test
    fun `toggleFollowArtist rolls back on failure and treats unfollow 404 as idempotent`() = runTest {
        val api = mockk<MusicApi>()
        val repo = MusicRepository(api = api, apiBaseUrl = "https://music.example.com/api/v1/")

        // Blank ID rejected without calling API
        assertTrue(repo.toggleFollowArtist("   ", currentlyFollowing = false).isFailure)
        coVerify(exactly = 0) { api.followArtist(any()) }

        // Follow fails -> rolls back followedArtistIds
        coEvery { api.followArtist(FollowArtistBody("ar-1")) } throws RuntimeException("network down")
        val failRes = repo.toggleFollowArtist("ar-1", currentlyFollowing = false)
        assertTrue(failRes.isFailure)
        assertFalse(repo.isArtistFollowed("ar-1"))

        // Follow succeeds -> updates followedArtistIds
        coEvery { api.followArtist(FollowArtistBody("ar-1")) } returns ApiEnvelope(success = true, message = "artist followed")
        val okRes = repo.toggleFollowArtist("ar-1", currentlyFollowing = false)
        assertEquals(true, okRes.getOrThrow())
        assertTrue(repo.isArtistFollowed("ar-1"))

        // Unfollow returns 404 -> treated as already unfollowed
        val notFound = Response.error<ApiEnvelope<Unit>>(
            404,
            """{"success":false,"message":"followed artist not found"}""".toResponseBody("application/json".toMediaType()),
        )
        coEvery { api.unfollowArtist("ar-1") } throws HttpException(notFound)
        val unfollowRes = repo.toggleFollowArtist("ar-1", currentlyFollowing = true)
        assertEquals(false, unfollowRes.getOrThrow())
        assertFalse(repo.isArtistFollowed("ar-1"))
    }

    @Test
    fun `getLikedAlbums deserializes library album_id and release_date year`() = runTest {
        val raw = """
            {
              "success": true,
              "data": [
                {
                  "album_id": "al-55",
                  "title": "شب‌های تهران",
                  "artist_id": "ar-1",
                  "artist_name": "هنرمند تستی",
                  "cover_url": "/uploads/albums/a55.jpg",
                  "release_date": "2024-05-11T00:00:00Z"
                }
              ]
            }
        """.trimIndent()
        val env = json.decodeFromString(ApiEnvelope.serializer(kotlinx.serialization.builtins.ListSerializer(AlbumDto.serializer())), raw)
        val api = mockk<MusicApi>()
        coEvery { api.getLikedAlbums(limit = 100) } returns env
        val repo = MusicRepository(api = api, apiBaseUrl = "https://music.example.com/api/v1/")

        val albums = repo.getLikedAlbums().getOrThrow()

        assertEquals(1, albums.size)
        assertEquals("al-55", albums[0].id)
        assertEquals("ar-1", albums[0].artistId)
        assertEquals(2024, albums[0].releaseYear)
        assertEquals("https://music.example.com/uploads/albums/a55.jpg", albums[0].coverUrl)
    }

    @Test
    fun `getTrackDetail falls back to raw catalog endpoint and merges seedTrack when player endpoint fails`() = runTest {
        val rawCatalog = """
            {
              "id": "tr-77",
              "artist_id": "ar-7",
              "artist_name": "هنرمند کاتالوگ",
              "album_id": "al-7",
              "title": "باران شب",
              "duration_seconds": 240,
              "cover_url": "/uploads/covers/77.jpg"
            }
        """.trimIndent()
        val catalogDto = json.decodeFromString(TrackDto.serializer(), rawCatalog)
        val api = mockk<MusicApi>()
        val notFound = Response.error<ApiEnvelope<TrackDto>>(
            404,
            """{"success":false,"message":"track not found"}""".toResponseBody("application/json".toMediaType()),
        )
        coEvery { api.getPlaybackTrack("tr-77") } throws HttpException(notFound)
        coEvery { api.getCatalogTrack("tr-77") } returns catalogDto
        val repo = MusicRepository(api = api, apiBaseUrl = "https://music.example.com/api/v1/")

        val seed = Track(id = "tr-77", title = "باران شب", albumTitle = "آلبوم نمونه")
        val resolved = repo.getTrackDetail("tr-77", seedTrack = seed).getOrThrow()

        assertEquals("tr-77", resolved.id)
        assertEquals("ar-7", resolved.artistId)
        assertEquals("هنرمند کاتالوگ", resolved.artistName)
        assertEquals("al-7", resolved.albumId)
        assertEquals("آلبوم نمونه", resolved.albumTitle)
        assertEquals(240, resolved.durationSeconds)
        assertEquals("https://music.example.com/uploads/covers/77.jpg", resolved.coverUrl)
        assertEquals("https://music.example.com/api/v1/player/tracks/tr-77/stream", resolved.streamUrl)
    }

    @Test
    fun `getTrackDetail keeps seedTrack alive when both remote endpoints fail`() = runTest {
        val api = mockk<MusicApi>()
        coEvery { api.getPlaybackTrack("tr-seed") } throws RuntimeException("offline")
        coEvery { api.getCatalogTrack("tr-seed") } throws RuntimeException("offline")
        val repo = MusicRepository(api = api, apiBaseUrl = "https://music.example.com/api/v1/")
        val seed = Track(id = "tr-seed", title = "آهنگ آفلاین", artistName = "خواننده")

        val resolved = repo.getTrackDetail("tr-seed", seedTrack = seed).getOrThrow()

        assertEquals(seed, resolved)
    }

    @Test
    fun `getLikedTracks maps library track payload directly without N+1 playback fetches`() = runTest {
        val raw = """
            {
              "success": true,
              "data": [
                {
                  "track_id": "tr-l1",
                  "title": "آهنگ پسندیده",
                  "artist_id": "ar-1",
                  "artist_name": "هنرمند ۱",
                  "album_id": "al-1",
                  "album_title": "آلبوم ۱",
                  "cover_url": "/uploads/covers/l1.jpg",
                  "duration_seconds": 195
                }
              ]
            }
        """.trimIndent()
        val env = json.decodeFromString(ApiEnvelope.serializer(kotlinx.serialization.builtins.ListSerializer(LikedTrackDto.serializer())), raw)
        val api = mockk<MusicApi>()
        coEvery { api.getLikedTracks(limit = 100) } returns env
        val repo = MusicRepository(api = api, apiBaseUrl = "https://music.example.com/api/v1/")

        val tracks = repo.getLikedTracks().getOrThrow()

        assertEquals(listOf("tr-l1"), tracks.map { it.id })
        assertEquals("آهنگ پسندیده", tracks[0].title)
        assertEquals("هنرمند ۱", tracks[0].artistName)
        assertTrue(tracks[0].isLiked)
        coVerify(exactly = 0) { api.getPlaybackTrack(any()) }
    }

    @Test
    fun `getArtistDetailFull aggregates artist, top tracks, releases, and similar artists`() = runTest {
        val api = mockk<MusicApi>()
        coEvery { api.getArtist("ar-1") } returns ArtistDto(
            id = "ar-1",
            name = "هنرمند اصلی",
            monthlyListeners = 12500L,
            isVerified = true,
        )
        coEvery { api.getArtistTopTracks("ar-1") } returns listOf(TrackDto(id = "t-1", title = "تک‌آهنگ ۱"))
        coEvery { api.getArtistAlbums("ar-1") } returns listOf(AlbumDto(id = "al-1", title = "آلبوم ۱", releaseDateSnake = "2023-01-01"))
        coEvery { api.getArtistSingles("ar-1") } returns listOf(AlbumDto(id = "sg-1", title = "تک‌آهنگ", albumTypeSnake = "single"))
        coEvery { api.getRelatedArtists("ar-1") } returns listOf(
            ArtistDto(id = "ar-1", name = "self should be excluded"),
            ArtistDto(id = "ar-2", name = "هنرمند مشابه"),
        )
        val repo = MusicRepository(api = api, apiBaseUrl = "https://music.example.com/api/v1/")

        val detail = repo.getArtistDetailFull("ar-1").getOrThrow()

        assertTrue(detail.artist.isVerified)
        assertEquals(12500L, detail.artist.monthlyListeners)
        assertEquals(listOf("ar-1"), detail.topTracks.map { it.artistId })
        assertEquals(listOf("هنرمند اصلی"), detail.topTracks.map { it.artistName })
        assertEquals(listOf("al-1", "sg-1"), detail.albums.map { it.id })
        assertEquals(listOf(2023, null), detail.albums.map { it.releaseYear })
        assertEquals(listOf("ar-2"), detail.similarArtists.map { it.id })
    }
}
