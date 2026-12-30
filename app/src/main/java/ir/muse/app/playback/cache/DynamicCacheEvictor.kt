package ir.muse.app.playback.cache

import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheEvictor
import androidx.media3.datasource.cache.CacheSpan
import java.util.TreeSet
import java.util.concurrent.atomic.AtomicLong

/**
 * Dynamic LRU [CacheEvictor] whose capacity can be updated at runtime without
 * recreating the Media3 [androidx.media3.datasource.cache.SimpleCache] instance.
 *
 * A limit of `<= 0` means **Unlimited** (no automatic eviction).
 */
@UnstableApi
class DynamicCacheEvictor(initialMaxBytes: Long) : CacheEvictor {
    private val maxBytesRef = AtomicLong(initialMaxBytes.coerceAtLeast(0L))
    private val lock = Any()
    private val leastRecentlyUsed = TreeSet<CacheSpan>(
        Comparator { lhs, rhs ->
            val delta = lhs.lastTouchTimestamp - rhs.lastTouchTimestamp
            when {
                delta < 0L -> -1
                delta > 0L -> 1
                else -> lhs.compareTo(rhs)
            }
        },
    )
    private var currentSize = 0L

    fun getMaxBytes(): Long = maxBytesRef.get()

    fun setMaxBytes(newMaxBytes: Long, cache: Cache? = null) {
        val clamped = newMaxBytes.coerceAtLeast(0L)
        maxBytesRef.set(clamped)
        if (cache != null && clamped > 0L) {
            evictCache(cache, requiredSpace = 0L)
        }
    }

    override fun requiresCacheSpanEviction(): Boolean = maxBytesRef.get() > 0L

    override fun onCacheInitialized() {
        // Nothing to initialize.
    }

    override fun onStartFile(cache: Cache, key: String, position: Long, length: Long) {
        if (length != -1L) {
            evictCache(cache, requiredSpace = length)
        }
    }

    override fun onSpanAdded(cache: Cache, span: CacheSpan) {
        synchronized(lock) {
            leastRecentlyUsed.add(span)
            currentSize += span.length
        }
        evictCache(cache, requiredSpace = 0L)
    }

    override fun onSpanRemoved(cache: Cache, span: CacheSpan) {
        synchronized(lock) {
            if (leastRecentlyUsed.remove(span)) {
                currentSize -= span.length
                if (currentSize < 0L) currentSize = 0L
            }
        }
    }

    override fun onSpanTouched(cache: Cache, oldSpan: CacheSpan, newSpan: CacheSpan) {
        onSpanRemoved(cache, oldSpan)
        onSpanAdded(cache, newSpan)
    }

    private fun evictCache(cache: Cache, requiredSpace: Long) {
        val maxBytes = maxBytesRef.get()
        if (maxBytes <= 0L) return
        while (true) {
            val (victim, sizeBefore) = synchronized(lock) {
                if (currentSize + requiredSpace <= maxBytes || leastRecentlyUsed.isEmpty()) {
                    null to currentSize
                } else {
                    leastRecentlyUsed.first() to currentSize
                }
            }
            if (victim == null) break
            val removedOk = runCatching {
                cache.removeSpan(victim)
                true
            }.getOrDefault(false)
            val sizeAfter = synchronized(lock) { currentSize }
            if (!removedOk || sizeAfter >= sizeBefore) {
                // Avoid spinning forever if a span is locked by active playback or couldn't be removed.
                break
            }
        }
    }
}
