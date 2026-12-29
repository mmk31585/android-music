package ir.muse.app.data.music

import android.content.SharedPreferences
import io.mockk.coEvery
import io.mockk.mockk
import ir.muse.app.core.network.ApiEnvelope
import ir.muse.app.domain.model.Lyrics
import ir.muse.app.domain.model.LyricsLine
import ir.muse.app.feature.party.PartyQueueStateDto
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

private class FakeSharedPreferences : SharedPreferences {
    private val store = LinkedHashMap<String, Any?>()

    override fun getAll(): MutableMap<String, *> = LinkedHashMap(store)
    override fun getString(key: String?, defValue: String?): String? = (store[key] as? String) ?: defValue
    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
        (store[key] as? MutableSet<String>) ?: defValues
    override fun getInt(key: String?, defValue: Int): Int = (store[key] as? Int) ?: defValue
    override fun getLong(key: String?, defValue: Long): Long = (store[key] as? Long) ?: defValue
    override fun getFloat(key: String?, defValue: Float): Float = (store[key] as? Float) ?: defValue
    override fun getBoolean(key: String?, defValue: Boolean): Boolean = (store[key] as? Boolean) ?: defValue
    override fun contains(key: String?): Boolean = store.containsKey(key)
    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        private val pending = LinkedHashMap<String, Any?>()
        private var clearAll = false
        override fun putString(key: String?, value: String?) = apply { if (key != null) pending[key] = value }
        override fun putStringSet(key: String?, values: MutableSet<String>?) = apply { if (key != null) pending[key] = values }
        override fun putInt(key: String?, value: Int) = apply { if (key != null) pending[key] = value }
        override fun putLong(key: String?, value: Long) = apply { if (key != null) pending[key] = value }
        override fun putFloat(key: String?, value: Float) = apply { if (key != null) pending[key] = value }
        override fun putBoolean(key: String?, value: Boolean) = apply { if (key != null) pending[key] = value }
        override fun remove(key: String?) = apply { if (key != null) pending[key] = null }
        override fun clear() = apply { clearAll = true }
        override fun commit(): Boolean {
            apply()
            return true
        }
        override fun apply() {
            if (clearAll) store.clear()
            pending.forEach { (k, v) -> if (v == null) store.remove(k) else store[k] = v }
        }
    }
    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
}

class NotificationOfflinePartyTest {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    @Test
    fun `NotificationListResponse deserializes raw camelCase JSON without wrapper`() {
        val raw = """
            {
              "notifications": [
                {
                  "id": "n-1",
                  "type": "artist_published_track",
                  "title": "آهنگ جدید منتشر شد",
                  "body": "شجریان یک اثر جدید منتشر کرد",
                  "entityType": "track",
                  "entityId": "tr-42",
                  "isRead": false,
                  "readAt": null,
                  "createdAt": "2026-12-29T12:00:00Z",
                  "payload": {"extra": "ignored"}
                },
                {
                  "id": "n-2",
                  "type": "playlist_shared",
                  "title": "پلی‌لیست اشتراکی",
                  "body": "یک پلی‌لیست با شما به اشتراک گذاشته شد",
                  "entity_type": "playlist",
                  "entity_id": "pl-9",
                  "is_read": true,
                  "created_at": "2026-12-28T10:30:00Z"
                }
              ],
              "unreadCount": 1
            }
        """.trimIndent()

        val decoded = json.decodeFromString(NotificationListResponse.serializer(), raw)

        assertEquals(1, decoded.unreadCount)
        assertEquals(2, decoded.notifications.size)
        assertEquals("n-1", decoded.notifications[0].id)
        assertEquals("track", decoded.notifications[0].entityType)
        assertEquals("tr-42", decoded.notifications[0].entityId)
        assertFalse(decoded.notifications[0].isRead)
        assertNull(decoded.notifications[0].readAt)
        assertEquals("playlist", decoded.notifications[1].entityType)
        assertEquals("pl-9", decoded.notifications[1].entityId)
        assertTrue(decoded.notifications[1].isRead)
    }

    @Test
    fun `PartyQueueStateDto deserializes backend queue state response with safe defaults`() {
        val raw = """
            {
              "success": true,
              "data": {
                "now_playing": {
                  "track": {
                    "id": "t-1",
                    "title": "شبانه",
                    "artist_name": "هنرمند تست",
                    "album_title": "آلبوم تست",
                    "cover_url": "https://cdn.example.com/c.jpg",
                    "duration_seconds": 210
                  },
                  "started_at": "2026-12-29T15:00:00Z",
                  "suggested_by": {
                    "id": "u-1",
                    "username": "sara"
                  },
                  "source": "vote"
                },
                "candidates": [
                  {
                    "id": "cand-1",
                    "room_id": "room-9",
                    "track": {
                      "id": "t-2",
                      "title": "باران",
                      "artist_name": "خواننده"
                    },
                    "suggested_by": {
                      "id": "u-2",
                      "username": "ali"
                    },
                    "vote_count": 7,
                    "has_voted": true,
                    "created_at": "2026-12-29T15:01:00Z"
                  }
                ]
              }
            }
        """.trimIndent()

        val env = json.decodeFromString(ApiEnvelope.serializer(PartyQueueStateDto.serializer()), raw)
        val state = env.data

        assertNotNull(state)
        assertEquals("t-1", state!!.nowPlaying?.track?.id)
        assertEquals("آلبوم تست", state.nowPlaying?.track?.albumTitle)
        assertEquals("sara", state.nowPlaying?.suggestedBy?.username)
        assertEquals(1, state.candidates.size)
        assertEquals("cand-1", state.candidates[0].id)
        assertEquals("room-9", state.candidates[0].roomId)
        assertEquals(7, state.candidates[0].voteCount)
        assertTrue(state.candidates[0].hasVoted)
        assertEquals("ali", state.candidates[0].suggestedBy.username)
    }

    @Test
    fun `OfflineLyricsStore saves loads persists and enforces LRU eviction`() {
        var now = 1_000L
        val prefs = FakeSharedPreferences()
        val store = OfflineLyricsStore(
            prefs = prefs,
            json = json,
            maxEntries = 2,
            clockMs = { now += 100L; now },
        )

        val l1 = Lyrics(
            trackId = "tr-1",
            isSynced = true,
            plainText = "خط اول\nخط دوم",
            lines = listOf(LyricsLine(1000L, "خط اول"), LyricsLine(3500L, "خط دوم")),
        )
        val l2 = Lyrics(
            trackId = "tr-2",
            isSynced = false,
            plainText = "شعر ساده",
            lines = listOf(LyricsLine(0L, "شعر ساده")),
        )
        val l3 = Lyrics(
            trackId = "tr-3",
            isSynced = true,
            plainText = "خط تازه",
            lines = listOf(LyricsLine(2000L, "خط تازه")),
        )

        store.save(l1)
        store.save(l2)
        // Touch tr-1 so tr-2 becomes least recently used
        assertNotNull(store.get("tr-1"))
        // Saving tr-3 evicts tr-2
        store.save(l3)

        assertEquals(2, store.size())
        assertTrue(store.contains("tr-1"))
        assertFalse(store.contains("tr-2"))
        assertTrue(store.contains("tr-3"))

        // Reload from persisted SharedPreferences
        val reloaded = OfflineLyricsStore(prefs = prefs, json = json, maxEntries = 2)
        val loaded = reloaded.get("tr-1")
        assertNotNull(loaded)
        assertTrue(loaded!!.isSynced)
        assertEquals(2, loaded.lines.size)
        assertEquals(3500L, loaded.lines[1].timeMs)
        assertEquals("خط دوم", loaded.lines[1].text)
        assertNull(reloaded.get("tr-2"))
    }

    @Test
    fun `MusicRepository falls back to offline lyrics and playlist caches on network failure`() = runTest {
        val prefsLyrics = FakeSharedPreferences()
        val prefsPlaylists = FakeSharedPreferences()
        val lyricsStore = OfflineLyricsStore(prefs = prefsLyrics, json = json)
        val playlistStore = OfflinePlaylistStore(prefs = prefsPlaylists, json = json, maxDetailEntries = 2)
        val api = mockk<MusicApi>()

        coEvery { api.getTrackLyrics("t-off") } returns ApiEnvelope(
            success = true,
            data = LyricsDto(
                trackId = "t-off",
                type = "lrc",
                isSynced = true,
                lines = listOf(LyricsLineDto(timeSeconds = 2.0, text = "متن آفلاین")),
            ),
        )
        coEvery { api.getMyPlaylists() } returns ApiEnvelope(
            success = true,
            data = listOf(
                PlaylistDto(id = "p-1", name = "شبانه", trackCount = 1),
            ),
        )
        coEvery { api.getPlaylist("p-1") } returns ApiEnvelope(
            success = true,
            data = PlaylistDto(
                id = "p-1",
                name = "شبانه",
                tracks = listOf(TrackDto(id = "t-off", title = "آهنگ آفلاین", artistName = "خواننده")),
            ),
        )

        val repo = MusicRepository(
            api = api,
            apiBaseUrl = "https://music.example.com/api/v1/",
            offlineLyricsStore = lyricsStore,
            offlinePlaylistStore = playlistStore,
        )

        // Warm caches while online
        assertTrue(repo.getLyrics("t-off").isSuccess)
        assertEquals(1, repo.getMyPlaylists().getOrThrow().size)
        assertEquals(1, repo.getPlaylist("p-1").getOrThrow().tracks.size)

        // Simulate fresh repository instance (empty in-memory map) when offline
        val offlineApi = mockk<MusicApi>()
        coEvery { offlineApi.getTrackLyrics("t-off") } throws IOException("offline")
        coEvery { offlineApi.getMyPlaylists() } throws IOException("offline")
        coEvery { offlineApi.getPlaylist("p-1") } throws IOException("offline")

        val offlineRepo = MusicRepository(
            api = offlineApi,
            apiBaseUrl = "https://music.example.com/api/v1/",
            offlineLyricsStore = OfflineLyricsStore(prefs = prefsLyrics, json = json),
            offlinePlaylistStore = OfflinePlaylistStore(prefs = prefsPlaylists, json = json, maxDetailEntries = 2),
        )

        val cachedLyrics = offlineRepo.getLyrics("t-off").getOrThrow()
        assertTrue(cachedLyrics.isSynced)
        assertEquals("متن آفلاین", cachedLyrics.lines.first().text)

        val cachedPlaylists = offlineRepo.getMyPlaylists().getOrThrow()
        assertEquals(listOf("p-1"), cachedPlaylists.map { it.id })
        assertEquals("شبانه", cachedPlaylists.first().name)

        val cachedDetail = offlineRepo.getPlaylist("p-1").getOrThrow()
        assertEquals(listOf("t-off"), cachedDetail.tracks.map { it.id })

        // Verify session clear wipes private playlist cache while keeping public track lyrics
        offlineRepo.clearSessionData()
        assertTrue(offlineRepo.getCachedPlaylists().isEmpty())
        assertTrue(lyricsStore.contains("t-off"))
    }
}
