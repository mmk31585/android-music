package ir.muse.app.data.music

import ir.muse.app.domain.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineTrackStoreTest {

    @Test
    fun `recordPlayed enforces LRU cap and cross-references SimpleCache bytes`() {
        var now = 1_000L
        val cacheBytes = mutableMapOf<String, Long>()
        val store = OfflineTrackStore(
            prefs = null,
            cachedBytesProvider = { id -> cacheBytes[id] ?: 0L },
            minCachedBytes = 32L * 1024L,
            maxEntries = 3,
            clockMs = { now += 100L; now },
        )

        cacheBytes["t1"] = 128L * 1024L
        cacheBytes["t2"] = 10L * 1024L // below threshold
        cacheBytes["t3"] = 64L * 1024L
        cacheBytes["t4"] = 96L * 1024L

        store.recordPlayed(Track(id = "t1", title = "One"))
        store.recordPlayed(Track(id = "t2", title = "Two"))
        store.recordPlayed(Track(id = "t3", title = "Three"))
        // Adding t4 evicts t1 (oldest) because maxEntries = 3
        store.recordPlayed(Track(id = "t4", title = "Four"))

        assertEquals(3, store.indexedCount())
        val playable = store.getPlayableTracks()
        assertEquals(listOf("t4", "t3"), playable.map { it.id })
        assertFalse(store.isTrackCached("t2"))
        assertTrue(store.isTrackCached("t4"))

        // Evicting t3 from SimpleCache removes it from playable offline list on refresh
        cacheBytes["t3"] = 0L
        assertEquals(listOf("t4"), store.refresh().map { it.id })
    }

    @Test
    fun `recordPlayed strips presigned S3 streamUrl and clear resets state`() {
        val cacheBytes = mapOf("t1" to 256L * 1024L)
        val store = OfflineTrackStore(
            prefs = null,
            cachedBytesProvider = { cacheBytes[it] ?: 0L },
            minCachedBytes = 32L * 1024L,
        )

        store.recordPlayed(
            Track(
                id = "t1",
                title = "Song",
                streamUrl = "https://s3.example.com/t1.mp3?X-Amz-Signature=abc",
            ),
        )

        val playable = store.offlineTracks.value
        assertEquals(1, playable.size)
        assertNull(playable.first().streamUrl)

        store.clear()
        assertEquals(0, store.indexedCount())
        assertTrue(store.offlineTracks.value.isEmpty())
        assertEquals(0L, store.getTotalCachedBytes())
        assertTrue(store.cachedBytesByTrack.value.isEmpty())
    }

    @Test
    fun `exposes per-track cached bytes and total cached size`() {
        val cacheBytes = mapOf(
            "t1" to 4L * 1024L * 1024L,
            "t2" to 512L * 1024L,
            "t3" to 10L * 1024L, // below minCachedBytes threshold
        )
        val store = OfflineTrackStore(
            prefs = null,
            cachedBytesProvider = { cacheBytes[it] ?: 0L },
            minCachedBytes = 32L * 1024L,
        )

        store.recordPlayed(Track(id = "t1", title = "One"))
        store.recordPlayed(Track(id = "t2", title = "Two"))
        store.recordPlayed(Track(id = "t3", title = "Three"))

        assertEquals(4L * 1024L * 1024L, store.getCachedBytes("t1"))
        assertEquals(512L * 1024L, store.cachedBytesByTrack.value["t2"])
        assertEquals((4L * 1024L * 1024L) + (512L * 1024L), store.getTotalCachedBytes())
        assertEquals("4.0 MB", formatCachedBytes(4L * 1024L * 1024L))
        assertEquals("512 KB", formatCachedBytes(512L * 1024L))
    }

    @Test
    fun `removeTrack deletes single cached entry invokes eviction hook and updates totals`() {
        val cacheBytes = mutableMapOf(
            "t1" to 4L * 1024L * 1024L,
            "t2" to 2L * 1024L * 1024L,
        )
        val evicted = mutableListOf<String>()
        val store = OfflineTrackStore(
            prefs = null,
            cachedBytesProvider = { cacheBytes[it] ?: 0L },
            minCachedBytes = 32L * 1024L,
            removeCachedTrack = { id ->
                evicted.add(id)
                cacheBytes.remove(id)
            },
        )

        store.recordPlayed(Track(id = "t1", title = "One"))
        store.recordPlayed(Track(id = "t2", title = "Two"))

        assertEquals(1024L * 1024L * 1024L, OfflineTrackStore.MAX_CACHE_BYTES)
        assertEquals(500, OfflineTrackStore.MAX_ENTRIES)
        assertEquals(6L * 1024L * 1024L, store.getTotalCachedBytes())

        assertFalse(store.removeTrack("   "))
        assertFalse(store.removeTrack("missing"))
        assertTrue(store.removeTrack("t1"))

        assertEquals(listOf("t1"), evicted)
        assertEquals(listOf("t2"), store.offlineTracks.value.map { it.id })
        assertEquals(2L * 1024L * 1024L, store.getTotalCachedBytes())
        assertEquals(0L, store.getCachedBytes("t1"))
        assertFalse(store.cachedBytesByTrack.value.containsKey("t1"))
        assertFalse(store.isTrackCached("t1"))
        assertTrue(store.refresh().map { it.id } == listOf("t2"))
    }
}
