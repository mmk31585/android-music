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

    @Test
    fun `resolvePlaybackTrack replaces presigned S3 streamUrl with API stream endpoint`() = runTest {
        val api = mockk<MusicApi>()
        val expiredS3 = "https://bucket.s3.us-east-1.amazonaws.com/audio.mp3?X-Amz-Expires=900&X-Amz-Signature=deadbeef"
        coEvery { api.getPlaybackTrack("t9") } returns ApiEnvelope(
            success = true,
            data = TrackDto(
                id = "t9",
                title = "Hasrat",
                streamUrl = expiredS3,
            ),
        )
        val repo = MusicRepository(api = api, apiBaseUrl = "https://example.com/api/v1/")

        val track = repo.resolvePlaybackTrack("t9").getOrThrow()

        assertEquals("https://example.com/api/v1/player/tracks/t9/stream", track.streamUrl)
    }

    @Test
    fun `getLikedTracks and toggleLikeTrack keep likedTrackIds in sync`() = runTest {
        val api = mockk<MusicApi>()
        coEvery { api.getLikedTracks(limit = 100) } returns ApiEnvelope(
            success = true,
            data = listOf(LikedTrackDto(trackId = "t1")),
        )
        coEvery { api.getPlaybackTrack("t1") } returns ApiEnvelope(
            success = true,
            data = TrackDto(id = "t1", title = "Song 1"),
        )
        coEvery { api.unlikeTrack("t1") } returns ApiEnvelope(success = true, data = Unit)
        coEvery { api.likeTrack(LikeTrackBody("t2")) } returns ApiEnvelope(success = true, data = Unit)
        val repo = MusicRepository(api = api, apiBaseUrl = "https://example.com/api/v1/")

        val liked = repo.getLikedTracks().getOrThrow()
        assertEquals(setOf("t1"), repo.likedTrackIds.value)
        assertTrue(repo.isTrackLiked("t1"))

        val afterUnlike = repo.toggleLikeTrack(liked.first()).getOrThrow()
        assertEquals(false, afterUnlike)
        assertEquals(emptySet<String>(), repo.likedTrackIds.value)

        val afterLike = repo.toggleLikeTrack(
            ir.muse.app.domain.model.Track(id = "t2", title = "Song 2"),
        ).getOrThrow()
        assertEquals(true, afterLike)
        assertEquals(setOf("t2"), repo.likedTrackIds.value)
    }

    @Test
    fun `getTracksByGenre and getRecentlyPlayed map paged items`() = runTest {
        val api = mockk<MusicApi>()
        coEvery { api.getTracksByGenre("pop", 20) } returns ApiEnvelope(
            success = true,
            data = PagedTracksDto(items = listOf(TrackDto(id = "g1", title = "Pop Track"))),
        )
        coEvery { api.getRecentlyPlayed(30) } returns ApiEnvelope(
            success = true,
            data = PagedTracksDto(items = listOf(TrackDto(id = "r1", title = "Recent Track"))),
        )
        val repo = MusicRepository(api = api, apiBaseUrl = "https://example.com/api/v1/")

        val genre = repo.getTracksByGenre("pop").getOrThrow()
        val recent = repo.getRecentlyPlayed().getOrThrow()

        assertEquals(listOf("g1"), genre.map { it.id })
        assertEquals(listOf("r1"), recent.map { it.id })
    }

    @Test
    fun `getArtistDetail and getAlbumDetail consume raw catalog JSON responses`() = runTest {
        val api = mockk<MusicApi>()
        coEvery { api.getArtist("ar1") } returns ArtistDto(id = "ar1", name = "Artist One")
        coEvery { api.getArtistTopTracks("ar1") } returns listOf(TrackDto(id = "t1", title = "Top Song"))
        coEvery { api.getAlbum("al1") } returns AlbumDto(id = "al1", title = "Album One")
        coEvery { api.getAlbumTracks("al1") } returns listOf(TrackDto(id = "t2", title = "Track Two"))
        val repo = MusicRepository(api = api, apiBaseUrl = "https://example.com/api/v1/")

        val (artist, topTracks) = repo.getArtistDetail("ar1").getOrThrow()
        val (album, albumTracks) = repo.getAlbumDetail("al1").getOrThrow()

        assertEquals("Artist One", artist.name)
        assertEquals(listOf("t1"), topTracks.map { it.id })
        assertEquals("Album One", album.title)
        assertEquals(listOf("t2"), albumTracks.map { it.id })
    }

    @Test
    fun `resolvePlaybackTrack formats multiple primary and featured artists`() = runTest {
        val api = mockk<MusicApi>()
        coEvery { api.getPlaybackTrack("m1") } returns ApiEnvelope(
            success = true,
            data = TrackDto(
                id = "m1",
                title = "Collab",
                artistNameSnake = "Artist A",
                artists = listOf(
                    TrackArtistDto(artistIdSnake = "a2", name = "Artist B", role = "primary", position = 1),
                    TrackArtistDto(artistIdSnake = "a1", name = "Artist A", role = "primary", position = 0),
                    TrackArtistDto(artistIdSnake = "a3", name = "Artist C", role = "featured", position = 2),
                ),
            ),
        )
        val repo = MusicRepository(api = api, apiBaseUrl = "https://example.com/api/v1/")

        val track = repo.resolvePlaybackTrack("m1").getOrThrow()

        assertEquals("a1", track.artistId)
        assertEquals("Artist A, Artist B feat. Artist C", track.artistName)
    }

    @Test
    fun `getHomeFeed passes hour and refresh seed and consumes enriched sections`() = runTest {
        val api = mockk<MusicApi>()
        coEvery { api.getFeatured(limit = 10) } returns ApiEnvelope(success = true, data = FeaturedListDto())
        coEvery { api.getNewReleases(limit = 30) } returns ApiEnvelope(success = true, data = NewReleasesPageDto())
        coEvery { api.getPopular(limit = 20) } returns ApiEnvelope(success = true, data = emptyList())
        coEvery { api.getRecentlyPlayed(limit = 30) } returns ApiEnvelope(
            success = true,
            data = PagedTracksDto(items = listOf(TrackDto(id = "r1", title = "Single Listen"))),
        )
        coEvery { api.getForYou(limit = 15, hour = any(), refresh = any()) } returns ApiEnvelope(
            success = true,
            data = PagedTracksDto(items = listOf(TrackDto(id = "f1", title = "For You 1"))),
        )
        coEvery { api.getDiscoverWeekly() } returns ApiEnvelope(success = true, data = DiscoverWeeklyDto())
        coEvery { api.getHomeFeedSections(hour = any(), refresh = any()) } returns ApiEnvelope(
            success = true,
            data = HomeFeedResponseDto(
                sections = listOf(
                    HomeFeedSectionDto(
                        id = "because_of_r1",
                        title = "Because you listened to Single Listen",
                        seedTrack = TrackDto(id = "r1", title = "Single Listen"),
                        items = listOf(TrackDto(id = "s1", title = "Similar 1")),
                    ),
                    HomeFeedSectionDto(
                        id = "taste_breaker",
                        title = "Out of your comfort zone",
                        titleFaSnake = "کشف تازه خارج از سلیقه",
                        reasonCodeSnake = "taste_breaker_evening",
                        tasteBreaker = true,
                        items = listOf(TrackDto(id = "tb1", title = "Breaker Track")),
                    ),
                ),
            ),
        )
        val repo = MusicRepository(api = api, apiBaseUrl = "https://example.com/api/v1/")

        val feed = repo.getHomeFeed(isGuest = false, forceRefresh = true).getOrThrow()

        // Single non-liked listen should NOT pin "because you listened"
        assertTrue(feed.becauseYouListened.isEmpty())
        assertEquals(null, feed.becauseSeedTitle)
        assertEquals(listOf("tb1"), feed.tasteBreakerTracks.map { it.id })
        assertEquals("کشف تازه خارج از سلیقه", feed.sections.first().displayTitle)
        coVerify(exactly = 1) { api.getForYou(limit = 15, hour = any(), refresh = 0) }
        coVerify(exactly = 1) { api.getHomeFeedSections(hour = any(), refresh = 0) }
    }

    @Test
    fun `getHomeFeed pins becauseYouListened when seed has repeat listen affinity`() = runTest {
        val api = mockk<MusicApi>()
        coEvery { api.getFeatured(limit = 10) } returns ApiEnvelope(success = true, data = FeaturedListDto())
        coEvery { api.getNewReleases(limit = 30) } returns ApiEnvelope(success = true, data = NewReleasesPageDto())
        coEvery { api.getPopular(limit = 20) } returns ApiEnvelope(success = true, data = emptyList())
        coEvery { api.getRecentlyPlayed(limit = 30) } returns ApiEnvelope(
            success = true,
            data = PagedTracksDto(
                items = listOf(
                    TrackDto(id = "r1", title = "Repeat Song"),
                    TrackDto(id = "r1", title = "Repeat Song"),
                ),
            ),
        )
        coEvery { api.getForYou(limit = 15, hour = any(), refresh = any()) } returns ApiEnvelope(success = true, data = PagedTracksDto())
        coEvery { api.getDiscoverWeekly() } returns ApiEnvelope(success = true, data = DiscoverWeeklyDto())
        coEvery { api.getHomeFeedSections(hour = any(), refresh = any()) } returns ApiEnvelope(
            success = true,
            data = HomeFeedResponseDto(
                sections = listOf(
                    HomeFeedSectionDto(
                        id = "because_of_r1",
                        title = "Because you listened to Repeat Song",
                        seedTrack = TrackDto(id = "r1", title = "Repeat Song"),
                        items = listOf(TrackDto(id = "s1", title = "Similar 1")),
                    ),
                ),
            ),
        )
        val repo = MusicRepository(api = api, apiBaseUrl = "https://example.com/api/v1/")

        val feed = repo.getHomeFeed(isGuest = false, forceRefresh = true).getOrThrow()

        assertEquals("Repeat Song", feed.becauseSeedTitle)
        assertEquals(listOf("s1"), feed.becauseYouListened.map { it.id })
    }

    @Test
    fun `getHomeFeed returns cached feed marked offline when network fails`() = runTest {
        val api = mockk<MusicApi>()
        coEvery { api.getFeatured(limit = 10) } returns ApiEnvelope(success = true, data = FeaturedListDto())
        coEvery { api.getNewReleases(limit = 30) } returns ApiEnvelope(
            success = true,
            data = NewReleasesPageDto(items = listOf(TrackDto(id = "n1", title = "New 1"))),
        )
        coEvery { api.getPopular(limit = 20) } returns ApiEnvelope(success = true, data = emptyList())
        val repo = MusicRepository(api = api, apiBaseUrl = "https://example.com/api/v1/")

        val initial = repo.getHomeFeed(isGuest = true, forceRefresh = true).getOrThrow()
        assertEquals(false, initial.fromCacheOrOffline)

        coEvery { api.getFeatured(limit = 10) } throws RuntimeException("offline")
        coEvery { api.getNewReleases(limit = 30) } throws RuntimeException("offline")
        coEvery { api.getPopular(limit = 20) } throws RuntimeException("offline")

        val fallback = repo.getHomeFeed(isGuest = true, forceRefresh = true).getOrThrow()
        assertTrue(fallback.fromCacheOrOffline)
        assertEquals(listOf("n1"), fallback.newReleases.map { it.id })
    }

    @Test
    fun `resolvePlaybackTrack caches for 15 minutes preserves fresh presign caps expiry and clears on logout`() = runTest {
        val dateFormat = java.text.SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", java.util.Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }
        var nowMs = dateFormat.parse("20261229T120000Z")!!.time
        val freshUrl = "https://bucket.s3.amazonaws.com/audio.mp3?X-Amz-Date=20261229T120000Z&X-Amz-Expires=1800&X-Amz-Signature=sig1"
        val shortPresignUrl = "https://bucket.s3.amazonaws.com/short.mp3?X-Amz-Date=20261229T120000Z&X-Amz-Expires=180&X-Amz-Signature=sig2"

        val api = mockk<MusicApi>()
        coEvery { api.getPlaybackTrack("p1") } returns ApiEnvelope(
            success = true,
            data = TrackDto(id = "p1", title = "Fresh Presign", streamUrl = freshUrl),
        )
        coEvery { api.getPlaybackTrack("p2") } returns ApiEnvelope(
            success = true,
            data = TrackDto(id = "p2", title = "Short Presign", streamUrl = shortPresignUrl),
        )
        val repo = MusicRepository(
            api = api,
            apiBaseUrl = "https://example.com/api/v1/",
            clockMs = { nowMs },
        )

        // Fresh presigned URL preserved directly (no /stream bounce)
        val first = repo.resolvePlaybackTrack("p1").getOrThrow()
        assertEquals(freshUrl, first.streamUrl)
        // Within 15-minute TTL -> cache hit
        nowMs += 14L * 60L * 1000L
        val second = repo.resolvePlaybackTrack("p1").getOrThrow()
        assertEquals(freshUrl, second.streamUrl)
        coVerify(exactly = 1) { api.getPlaybackTrack("p1") }

        // Past 15-minute TTL -> re-fetched
        nowMs += 2L * 60L * 1000L
        repo.resolvePlaybackTrack("p1").getOrThrow()
        coVerify(exactly = 2) { api.getPlaybackTrack("p1") }

        // Short presign (180s - 60s buffer = 120s) expires BEFORE 15-min TTL
        nowMs = dateFormat.parse("20261229T120000Z")!!.time
        val shortFirst = repo.resolvePlaybackTrack("p2").getOrThrow()
        assertEquals(shortPresignUrl, shortFirst.streamUrl)
        nowMs += 130_000L
        val shortAfter = repo.resolvePlaybackTrack("p2").getOrThrow()
        // At 130s elapsed, only 50s remain (< 60s buffer), so falls back to /stream
        assertEquals("https://example.com/api/v1/player/tracks/p2/stream", shortAfter.streamUrl)
        coVerify(exactly = 2) { api.getPlaybackTrack("p2") }

        // clearSessionData invalidates playbackTrackCache
        assertTrue(repo.playbackTrackCacheSize() > 0)
        repo.clearSessionData()
        assertEquals(0, repo.playbackTrackCacheSize())
    }

    @Test
    fun `playbackTrackCache enforces max 100 entry LRU cap`() = runTest {
        val nowMs = 1_000_000L
        val api = mockk<MusicApi>()
        coEvery { api.getPlaybackTrack(any()) } answers {
            val id = firstArg<String>()
            ApiEnvelope(success = true, data = TrackDto(id = id, title = "Track $id"))
        }
        val repo = MusicRepository(
            api = api,
            apiBaseUrl = "https://example.com/api/v1/",
            clockMs = { nowMs },
        )

        for (i in 1..105) {
            repo.resolvePlaybackTrack("t$i").getOrThrow()
        }
        assertEquals(MusicRepository.PLAYBACK_CACHE_MAX_ENTRIES, repo.playbackTrackCacheSize())
    }
}
