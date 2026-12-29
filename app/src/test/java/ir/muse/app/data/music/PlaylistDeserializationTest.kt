package ir.muse.app.data.music

import io.mockk.coEvery
import io.mockk.mockk
import ir.muse.app.core.network.ApiEnvelope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistDeserializationTest {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    @Test
    fun `PlaylistDto deserializes tracks missing id when track_id is present`() = runTest {
        val raw = """
            {
              "success": true,
              "data": {
                "id": "pl-1",
                "name": "شبانه",
                "is_public": false,
                "tracks": [
                  {
                    "playlist_track_id": "pt-1",
                    "track_id": "tr-101",
                    "position": 1,
                    "title": "آهنگ اول",
                    "artist_name": "هنرمند الف",
                    "cover_url": "/uploads/covers/c1.jpg",
                    "duration_seconds": 215
                  },
                  {
                    "playlist_track_id": "pt-2",
                    "track": {
                      "id": "tr-102",
                      "title": "آهنگ تودرتو",
                      "artist_name": "هنرمند ب",
                      "duration_seconds": 180
                    }
                  },
                  {
                    "title": "ردیف خراب بدون شناسه"
                  }
                ]
              }
            }
        """.trimIndent()

        val env = json.decodeFromString(ApiEnvelope.serializer(PlaylistDto.serializer()), raw)
        val api = mockk<MusicApi>()
        coEvery { api.getPlaylist("pl-1") } returns env

        val repo = MusicRepository(api = api, apiBaseUrl = "https://music.example.com/api/v1/")
        val playlist = repo.getPlaylist("pl-1").getOrThrow()

        assertEquals("pl-1", playlist.id)
        assertEquals("شبانه", playlist.name)
        assertEquals(false, playlist.isPublic)
        // Corrupt ID-less row is filtered out; track_id and nested track are preserved cleanly.
        assertEquals(listOf("tr-101", "tr-102"), playlist.tracks.map { it.id })
        assertEquals("آهنگ اول", playlist.tracks[0].title)
        assertEquals("هنرمند الف", playlist.tracks[0].artistName)
        assertEquals("https://music.example.com/uploads/covers/c1.jpg", playlist.tracks[0].coverUrl)
        assertEquals("https://music.example.com/api/v1/player/tracks/tr-101/stream", playlist.tracks[0].streamUrl)
        assertEquals("آهنگ تودرتو", playlist.tracks[1].title)
        assertEquals("هنرمند ب", playlist.tracks[1].artistName)
        assertTrue(playlist.tracks.all { it.id.isNotBlank() })
    }

    @Test
    fun `TrackDto resolves id across id, track_id, trackId, and nested track`() {
        val fromSnake = json.decodeFromString(TrackDto.serializer(), """{"track_id":"abc","title":"T"}""")
        val fromCamel = json.decodeFromString(TrackDto.serializer(), """{"trackId":"def","title":"T"}""")
        val fromNested = json.decodeFromString(TrackDto.serializer(), """{"track":{"track_id":"ghi","title":"T"}}""")
        val empty = json.decodeFromString(TrackDto.serializer(), """{"title":"No ID"}""")

        assertEquals("abc", fromSnake.resolvedId())
        assertEquals("def", fromCamel.resolvedId())
        assertEquals("ghi", fromNested.resolvedId())
        assertEquals("", empty.resolvedId())
    }
}
