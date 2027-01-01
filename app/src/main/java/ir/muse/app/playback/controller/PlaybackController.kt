package ir.muse.app.playback.controller

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import ir.muse.app.data.music.MusicRepository
import ir.muse.app.domain.model.PlaybackState
import ir.muse.app.domain.model.RepeatMode
import ir.muse.app.domain.model.ShuffleMode
import ir.muse.app.domain.model.Track
import ir.muse.app.playback.service.MusePlaybackService
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import com.google.common.util.concurrent.ListenableFuture
import android.util.Log

/**
 * Single app-wide playback controller bridging Compose UI/ViewModels
 * to the background [MusePlaybackService] via Media3 [MediaController].
 */
class PlaybackController(
    private val context: Context,
    private val musicRepository: MusicRepository,
    private val onPreloadTrack: (suspend (trackId: String, streamUrl: String) -> Unit)? = null,
) {
    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e("MusePlayback", "Unhandled playback error", throwable)
        _state.update { it.copy(isBuffering = false) }
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + exceptionHandler)
    private var controller: MediaController? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var positionJob: Job? = null

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    // Bounded LRU track metadata cache (prevents unbounded heap growth on long sessions)
    private val trackCache = object : LinkedHashMap<String, Track>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Track>?): Boolean {
            return size > 350
        }
    }
    private var prefetchedForTrackId: String? = null
    private var prefetchJob: Job? = null
    private val prefs = context.getSharedPreferences("muse_playback_restore", Context.MODE_PRIVATE)
    private var restoredOnce = false
    private var lastRetriedTrackId: String? = null
    private var expandJob: Job? = null
    private var fadeJob: Job? = null
    private var queueGen: Int = 0

    private suspend fun animateVolume(
        mc: MediaController,
        from: Float,
        to: Float,
        durationMs: Long,
        steps: Int = 8,
    ) {
        val safeSteps = steps.coerceAtLeast(1)
        val stepDelay = (durationMs / safeSteps).coerceAtLeast(12L)
        for (i in 0..safeSteps) {
            val t = i.toFloat() / safeSteps.toFloat()
            val v = (from + (to - from) * t).coerceIn(0f, 1f)
            cachedVolume = v
            runCatching { mc.volume = v }
            if (i < safeSteps) delay(stepDelay)
        }
    }

    private fun fadeIn(mc: MediaController, durationMs: Long = 260L) {
        fadeJob?.cancel()
        fadeJob = scope.launch {
            try {
                animateVolume(mc, from = 0.05f, to = 1f, durationMs = durationMs)
            } finally {
                runCatching { mc.volume = 1f }
            }
        }
    }
    @Volatile private var cachedVolume: Float = 1f
    private var activeListenTrackId: String? = null
    private var activeListenStartMs: Long = 0L
    private var accumulatedListenMs: Long = 0L

    private fun loadSavedAutoplayEnabled(): Boolean = prefs.getBoolean("autoplay_enabled", true)

    private fun saveAutoplayEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("autoplay_enabled", enabled).apply()
    }

    fun setAutoplayEnabled(enabled: Boolean) {
        saveAutoplayEnabled(enabled)
        _state.update { it.copy(autoplayEnabled = enabled) }
    }

    private fun flushQualifiedPlay(completed: Boolean) {
        val now = android.os.SystemClock.elapsedRealtime()
        if (activeListenStartMs > 0L) {
            accumulatedListenMs += (now - activeListenStartMs).coerceAtLeast(0L)
            activeListenStartMs = 0L
        }
        val trackId = activeListenTrackId
        val listenedSeconds = (accumulatedListenMs / 1000L).toInt()
        val trackDurMs = _state.value.durationMs
        accumulatedListenMs = 0L
        activeListenTrackId = null
        if (!trackId.isNullOrBlank() && listenedSeconds > 15) {
            scope.launch(Dispatchers.IO) {
                runCatching {
                    musicRepository.recordPlayHistory(
                        trackId = trackId,
                        durationSeconds = listenedSeconds,
                        completed = completed,
                        trackDurationMs = trackDurMs,
                    )
                }
            }
        }
    }

    private val playedBagLock = Any()
    private val playedBag: MutableList<String> = loadPlayedBag()

    private fun loadPlayedBag(): MutableList<String> {
        val raw = prefs.getString("played_bag", null).orEmpty()
        return raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(250).toMutableList()
    }

    private fun recordPlayedTrack(trackId: String) {
        if (trackId.isBlank()) return
        synchronized(playedBagLock) {
            playedBag.remove(trackId)
            playedBag.add(0, trackId)
            if (playedBag.size > 250) {
                playedBag.subList(250, playedBag.size).clear()
            }
            prefs.edit().putString("played_bag", playedBag.joinToString(",")).apply()
        }
    }

    private fun snapshotPlayedBag(currentTrackId: String? = null, extraIds: Collection<String> = emptyList()): List<String> {
        synchronized(playedBagLock) {
            val out = LinkedHashSet<String>()
            if (!currentTrackId.isNullOrBlank()) out.add(currentTrackId)
            out.addAll(playedBag)
            out.addAll(extraIds)
            return out.take(250)
        }
    }

    private fun loadSavedShuffleMode(): ShuffleMode {
        val raw = prefs.getString("shuffle_mode", null) ?: return ShuffleMode.OFF
        return runCatching { ShuffleMode.valueOf(raw) }.getOrDefault(ShuffleMode.OFF)
    }

    private fun loadSavedRepeatMode(): RepeatMode {
        val raw = prefs.getString("repeat_mode", null) ?: return RepeatMode.OFF
        return runCatching { RepeatMode.valueOf(raw) }.getOrDefault(RepeatMode.OFF)
    }

    private fun saveShuffleMode(mode: ShuffleMode) {
        prefs.edit().putString("shuffle_mode", mode.name).apply()
    }

    private fun saveRepeatMode(mode: RepeatMode) {
        prefs.edit().putString("repeat_mode", mode.name).apply()
    }

    private fun saveLastPlayback(trackId: String?, positionMs: Long) {
        if (trackId.isNullOrBlank()) return
        prefs.edit()
            .putString("last_track_id", trackId)
            .putLong("last_position_ms", positionMs.coerceAtLeast(0L))
            .apply()
    }

    private fun maybeRestoreLastTrack() {
        if (restoredOnce || _state.value.currentTrack != null) return
        restoredOnce = true
        val savedId = prefs.getString("last_track_id", null) ?: return
        val savedPos = prefs.getLong("last_position_ms", 0L).coerceAtLeast(0L)
        scope.launch {
            val restored = musicRepository.resolvePlaybackTrack(savedId).getOrNull()
                ?: musicRepository.getOfflineTracks().firstOrNull { it.id == savedId }
                ?: return@launch
            if (_state.value.currentTrack == null) {
                val durationMs = restored.durationSeconds * 1000L
                val clampedPos = if (durationMs > 0L) savedPos.coerceIn(0L, durationMs) else savedPos
                trackCache[restored.id] = restored
                _state.update {
                    it.copy(
                        currentTrack = restored,
                        queue = listOf(restored),
                        currentIndex = 0,
                        positionMs = clampedPos,
                        durationMs = durationMs,
                    )
                }
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying, error = null) }
            val now = android.os.SystemClock.elapsedRealtime()
            if (isPlaying) {
                lastRetriedTrackId = null
                if (activeListenTrackId == null) {
                    activeListenTrackId = _state.value.currentTrack?.id
                }
                activeListenStartMs = now
                startPositionTicker()
            } else {
                if (activeListenStartMs > 0L) {
                    accumulatedListenMs += (now - activeListenStartMs).coerceAtLeast(0L)
                    activeListenStartMs = 0L
                }
                stopPositionTicker()
                saveLastPlayback(_state.value.currentTrack?.id, controller?.currentPosition ?: _state.value.positionMs)
                musicRepository.refreshOfflineTracks()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val buffering = playbackState == Player.STATE_BUFFERING
            if (playbackState == Player.STATE_ENDED) {
                flushQualifiedPlay(completed = true)
                musicRepository.refreshOfflineTracks()
            }
            _state.update {
                it.copy(
                    isBuffering = buffering,
                    durationMs = controller?.duration?.takeIf { d -> d > 0L } ?: it.durationMs,
                )
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val c = controller ?: return
            val completed = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
            if (activeListenTrackId != null && activeListenTrackId != mediaItem?.mediaId) {
                flushQualifiedPlay(completed = completed)
            }
            val index = c.currentMediaItemIndex
            val track = mediaItem?.mediaId?.let { trackCache[it] } ?: _state.value.queue.getOrNull(index)
            track?.id?.let(::recordPlayedTrack)
            val pos = c.currentPosition.coerceAtLeast(0L)
            activeListenTrackId = track?.id
            accumulatedListenMs = 0L
            activeListenStartMs = if (c.isPlaying) android.os.SystemClock.elapsedRealtime() else 0L
            saveLastPlayback(track?.id, pos)
            if (track != null) {
                musicRepository.recordOfflineCandidate(track)
            }
            musicRepository.refreshOfflineTracks()
            _state.update {
                it.copy(
                    currentTrack = track,
                    currentIndex = index,
                    positionMs = pos,
                    durationMs = c.duration.takeIf { d -> d > 0L } ?: ((track?.durationSeconds ?: 0) * 1000L),
                    error = null,
                )
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _state.update { s ->
                val nextMode = when {
                    !shuffleModeEnabled && s.shuffleMode == ShuffleMode.QUEUE -> ShuffleMode.OFF
                    shuffleModeEnabled && s.shuffleMode == ShuffleMode.OFF -> ShuffleMode.QUEUE
                    else -> s.shuffleMode
                }
                s.copy(shuffleEnabled = nextMode != ShuffleMode.OFF, shuffleMode = nextMode)
            }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            val mapped = when (repeatMode) {
                Player.REPEAT_MODE_ALL -> RepeatMode.ALL
                Player.REPEAT_MODE_ONE -> RepeatMode.ONE
                else -> RepeatMode.OFF
            }
            saveRepeatMode(mapped)
            _state.update { it.copy(repeatMode = mapped) }
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.e("MusePlayback", "Player error: ${error.errorCodeName} - ${error.message}")
            val current = _state.value.currentTrack
            val resumePos = _state.value.positionMs.coerceAtLeast(0L)
            if (current != null && lastRetriedTrackId != current.id) {
                lastRetriedTrackId = current.id
                _state.update { it.copy(isBuffering = true, error = null) }
                scope.launch {
                    val mc = controller
                    val idx = mc?.currentMediaItemIndex ?: -1
                    // Prefer instant offline playback when the track is already cached locally
                    // instead of stalling on a network refresh that may fail or time out.
                    if (mc != null && idx in 0 until mc.mediaItemCount && musicRepository.isTrackCachedOffline(current.id)) {
                        val offlineTrack = current.copy(streamUrl = "https://offline.muse.local/tracks/${current.id}")
                        trackCache[offlineTrack.id] = offlineTrack
                        mc.replaceMediaItem(idx, offlineTrack.toMediaItem())
                        mc.seekTo(idx, resumePos)
                        mc.prepare()
                        mc.play()
                        return@launch
                    }
                    val fresh = musicRepository.resolvePlaybackTrack(current.id, forceRefresh = true)
                        .getOrNull()
                        ?.let { it.copy(isLiked = current.isLiked) }
                    if (fresh != null && !fresh.streamUrl.isNullOrBlank() && mc != null && idx in 0 until mc.mediaItemCount) {
                        trackCache[fresh.id] = fresh
                        mc.replaceMediaItem(idx, fresh.toMediaItem())
                        mc.seekTo(idx, resumePos)
                        mc.prepare()
                        mc.play()
                    } else {
                        _state.update {
                            it.copy(
                                isPlaying = false,
                                isBuffering = false,
                                error = "خطا در پخش آهنگ. لطفاً اتصال اینترنت را بررسی کنید.",
                            )
                        }
                        stopPositionTicker()
                    }
                }
                return
            }
            _state.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    error = "خطا در پخش آهنگ. لطفاً اتصال اینترنت را بررسی کنید.",
                )
            }
            stopPositionTicker()
        }
    }

    fun connect() {
        if (controller != null || controllerFuture != null) return
        val token = SessionToken(context, ComponentName(context, MusePlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching { future.get() }.onSuccess { mc ->
                    if (controller == null) {
                        controller = mc
                        mc.addListener(playerListener)
                        syncFromController(mc)
                    }
                }.onFailure { err ->
                    Log.e("MusePlayback", "Failed to bind MediaController: ${err.message}")
                    controllerFuture = null
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    private suspend fun awaitController(): MediaController? {
        controller?.let { return it }
        connect()
        val future = controllerFuture ?: return null
        return runCatching { future.await() }.onSuccess { mc ->
            if (controller == null) {
                controller = mc
                mc.addListener(playerListener)
                syncFromController(mc)
            }
        }.getOrNull()
    }

    private fun syncFromController(mc: MediaController) {
        val index = mc.currentMediaItemIndex
        val currentId = mc.currentMediaItem?.mediaId
        val track = currentId?.let { trackCache[it] } ?: _state.value.queue.getOrNull(index)
        val savedShuffle = loadSavedShuffleMode()
        val savedRepeat = loadSavedRepeatMode()
        // We always own shuffle ordering in state.queue so ExoPlayer never jumps out of sync with the UI.
        mc.shuffleModeEnabled = false
        mc.repeatMode = when (savedRepeat) {
            RepeatMode.ALL -> Player.REPEAT_MODE_ALL
            RepeatMode.ONE -> Player.REPEAT_MODE_ONE
            RepeatMode.OFF -> Player.REPEAT_MODE_OFF
        }
        val mappedRepeat = when (mc.repeatMode) {
            Player.REPEAT_MODE_ALL -> RepeatMode.ALL
            Player.REPEAT_MODE_ONE -> RepeatMode.ONE
            else -> RepeatMode.OFF
        }
        _state.update {
            it.copy(
                currentTrack = track,
                currentIndex = index,
                isPlaying = mc.isPlaying,
                isBuffering = mc.playbackState == Player.STATE_BUFFERING,
                positionMs = mc.currentPosition.coerceAtLeast(0L),
                durationMs = mc.duration.takeIf { d -> d > 0L } ?: it.durationMs,
                shuffleEnabled = savedShuffle != ShuffleMode.OFF,
                shuffleMode = savedShuffle,
                repeatMode = mappedRepeat,
                autoplayEnabled = loadSavedAutoplayEnabled(),
            )
        }
        if (mc.isPlaying) {
            startPositionTicker()
        } else if (track == null) {
            maybeRestoreLastTrack()
        }
    }

    private fun Track.toMediaItem(): MediaItem {
        val meta = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artistName)
            .setAlbumTitle(albumTitle)
            .apply {
                if (!coverUrl.isNullOrBlank()) {
                    setArtworkUri(Uri.parse(coverUrl))
                }
            }
            .build()
        val effectiveUri = streamUrl?.takeIf { it.isNotBlank() }
            ?: "https://offline.muse.local/tracks/$id"
        return MediaItem.Builder()
            .setMediaId(id)
            .setCustomCacheKey(id)
            .setUri(effectiveUri)
            .setMediaMetadata(meta)
            .build()
    }

    fun playTrack(
        track: Track,
        queue: List<Track> = listOf(track),
        startPositionMs: Long = 0L,
    ) {
        connect()
        expandJob?.cancel()
        val gen = ++queueGen
        scope.launch {
            val effectiveQueue = if (queue.any { it.id == track.id }) queue else listOf(track) + queue
            effectiveQueue.forEach { trackCache[it.id] = it }

            val isCachedOffline = musicRepository.isTrackCachedOffline(track.id)
            // Always prefer instant local SimpleCache playback when the track is already
            // cached offline — zero network wait, instant start (<15ms), instant Next/Prev.
            var resolvedTrack = if (isCachedOffline) {
                track.copy(streamUrl = "https://offline.muse.local/tracks/${track.id}")
            } else {
                musicRepository.resolvePlaybackTrack(track.id)
                    .getOrNull()
                    ?.let { it.copy(isLiked = track.isLiked) }
                    ?: track
            }
            if (resolvedTrack.streamUrl.isNullOrBlank() && !isCachedOffline) {
                resolvedTrack = musicRepository.resolvePlaybackTrack(track.id, forceRefresh = true)
                    .getOrNull()
                    ?.let { it.copy(isLiked = track.isLiked) }
                    ?: resolvedTrack
            }
            if (queueGen != gen) return@launch
            val canPlayOffline = isCachedOffline || musicRepository.isTrackCachedOffline(resolvedTrack.id)
            if (resolvedTrack.streamUrl.isNullOrBlank() && !canPlayOffline) {
                _state.update {
                    it.copy(
                        isBuffering = false,
                        error = "فایل صوتی این آهنگ در دسترس نیست.",
                    )
                }
                return@launch
            }
            if (resolvedTrack.streamUrl.isNullOrBlank() && canPlayOffline) {
                resolvedTrack = resolvedTrack.copy(
                    streamUrl = "https://offline.muse.local/tracks/${resolvedTrack.id}",
                )
            }
            val safeStartMs = startPositionMs.coerceAtLeast(0L)
            trackCache[resolvedTrack.id] = resolvedTrack
            saveLastPlayback(resolvedTrack.id, safeStartMs)
            musicRepository.recordOfflineCandidate(resolvedTrack)
            // Warm lyrics into OfflineLyricsStore in the background so synced/plain
            // lyrics are ready offline even if the user never opens the full player.
            scope.launch(Dispatchers.IO) {
                runCatching { musicRepository.getLyrics(resolvedTrack.id) }
            }

            val updatedQueue = effectiveQueue.map { qTrack ->
                val base = if (qTrack.id == resolvedTrack.id) resolvedTrack else qTrack
                if (musicRepository.isTrackCachedOffline(base.id)) {
                    base.copy(streamUrl = "https://offline.muse.local/tracks/${base.id}")
                } else {
                    base
                }
            }
            val startIndex = updatedQueue.indexOfFirst { it.id == resolvedTrack.id }.coerceAtLeast(0)

            _state.update {
                it.copy(
                    currentTrack = resolvedTrack,
                    queue = updatedQueue,
                    currentIndex = startIndex,
                    positionMs = safeStartMs,
                    durationMs = resolvedTrack.durationSeconds * 1000L,
                    isBuffering = true,
                    autoQueuedIds = emptySet(),
                    error = null,
                )
            }

            val mc = awaitController()
            if (queueGen != gen) return@launch
            if (mc == null) {
                _state.update { it.copy(isBuffering = false, error = "سرویس پخش در دسترس نیست.") }
                return@launch
            }
            if (mc.isPlaying) {
                // Keep track switch snappy (60ms fade) so mc.prepare()/play() starts right away.
                animateVolume(mc, from = 1f, to = 0.05f, durationMs = 60L, steps = 3)
                if (queueGen != gen) {
                    runCatching { mc.volume = 1f }
                    return@launch
                }
            }
            recordPlayedTrack(resolvedTrack.id)
            mc.setMediaItems(updatedQueue.map { it.toMediaItem() }, startIndex, safeStartMs)
            mc.shuffleModeEnabled = false
            mc.prepare()
            mc.play()
            fadeIn(mc, durationMs = 180L)

            // Warm the next track's metadata + presigned URL in the background for instant skips
            // (skip the network call when the next track is already cached offline).
            updatedQueue.getOrNull(startIndex + 1)?.let { nextTrack ->
                if (nextTrack.id.isNotBlank() &&
                    nextTrack.id != resolvedTrack.id &&
                    !musicRepository.isTrackCachedOffline(nextTrack.id)
                ) {
                    scope.launch(Dispatchers.IO) {
                        runCatching { musicRepository.resolvePlaybackTrack(nextTrack.id) }
                    }
                }
            }

            // When playing a single track (e.g. from Search) with autoplay enabled, or in SIMILAR/CATALOG shuffle mode,
            // automatically expand the queue with similar/catalog tracks so playback continues.
            val mode = _state.value.shuffleMode
            if ((updatedQueue.size <= 1 && _state.value.autoplayEnabled) || mode == ShuffleMode.SIMILAR || mode == ShuffleMode.CATALOG) {
                expandQueueForMode(
                    seedTrack = resolvedTrack,
                    mode = if (mode == ShuffleMode.CATALOG) ShuffleMode.CATALOG else ShuffleMode.SIMILAR,
                    playNextIfIdle = false,
                )
            }
        }
    }

    private fun diversifyByArtist(tracks: List<Track>): List<Track> {
        if (tracks.size <= 2) return tracks
        val remaining = tracks.toMutableList()
        val result = ArrayList<Track>(tracks.size)
        var lastArtist = ""
        while (remaining.isNotEmpty()) {
            val pickIdx = if (lastArtist.isNotEmpty()) {
                val idx = remaining.indexOfFirst { (it.artistId ?: it.artistName) != lastArtist }
                if (idx >= 0) idx else 0
            } else {
                0
            }
            val chosen = remaining.removeAt(pickIdx)
            result.add(chosen)
            lastArtist = chosen.artistId ?: chosen.artistName
        }
        return result
    }

    private fun expandQueueForMode(
        seedTrack: Track,
        mode: ShuffleMode,
        playNextIfIdle: Boolean,
    ) {
        expandJob?.cancel()
        val gen = queueGen
        expandJob = scope.launch {
            val initialExistingIds = (_state.value.queue.map { it.id } + _state.value.autoQueuedIds).toSet()
            val excludeBag = snapshotPlayedBag(currentTrackId = seedTrack.id, extraIds = initialExistingIds)
            val candidates: List<Track> = when (mode) {
                ShuffleMode.CATALOG -> {
                    val randomBatch = musicRepository.getRandomTracks(limit = 30, excludeIds = excludeBag)
                        .getOrDefault(emptyList())
                    val unseen = randomBatch.filter { it.id !in initialExistingIds }
                    diversifyByArtist(if (unseen.isNotEmpty()) unseen else randomBatch)
                }
                else -> {
                    val similar = musicRepository.getSimilarTracks(
                        trackId = seedTrack.id,
                        limit = 20,
                        excludeIds = excludeBag.take(200),
                    ).getOrDefault(emptyList())
                        .filter { it.id !in initialExistingIds }
                    val fallback = if (similar.size < 8) {
                        musicRepository.getRandomTracks(limit = 20, excludeIds = excludeBag)
                            .getOrDefault(emptyList())
                            .filter { it.id !in initialExistingIds }
                    } else {
                        emptyList()
                    }
                    diversifyByArtist((similar + fallback).distinctBy { it.id })
                }
            }
            val finalCandidates: List<Track> = if (candidates.isNotEmpty()) {
                candidates
            } else {
                // Offline fallback: keep shuffling through locally cached tracks.
                val offline = musicRepository.getOfflineTracks()
                    .filter { it.id !in initialExistingIds }
                    .shuffled()
                diversifyByArtist(offline)
            }
            if (queueGen != gen || finalCandidates.isEmpty()) return@launch
            val currentIds = _state.value.queue.map { it.id }.toSet()
            val toAdd = finalCandidates.filter { it.id !in currentIds }.take(15)
            if (toAdd.isEmpty()) return@launch
            toAdd.forEach { trackCache[it.id] = it }
            val mc = controller ?: return@launch
            val insertStartIndex = mc.mediaItemCount
            mc.addMediaItems(toAdd.map { it.toMediaItem() })
            _state.update {
                it.copy(
                    queue = it.queue + toAdd,
                    autoQueuedIds = it.autoQueuedIds + toAdd.map { t -> t.id },
                )
            }
            if (playNextIfIdle && insertStartIndex in 0 until mc.mediaItemCount) {
                mc.seekToDefaultPosition(insertStartIndex)
                mc.play()
            }
        }
    }

    fun togglePlayPause() {
        val mc = controller ?: return
        if (mc.mediaItemCount == 0) {
            val saved = _state.value.currentTrack ?: return
            playTrack(
                track = saved,
                queue = _state.value.queue.ifEmpty { listOf(saved) },
                startPositionMs = _state.value.positionMs.coerceAtLeast(0L),
            )
            return
        }
        fadeJob?.cancel()
        if (mc.isPlaying) {
            fadeJob = scope.launch {
                try {
                    animateVolume(mc, from = mc.volume.coerceIn(0f, 1f), to = 0.05f, durationMs = 160L, steps = 6)
                    mc.pause()
                } finally {
                    runCatching { mc.volume = 1f }
                }
            }
        } else {
            mc.volume = 0.05f
            mc.play()
            fadeIn(mc, durationMs = 240L)
        }
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        controller?.seekTo(clamped)
        _state.update { it.copy(positionMs = clamped) }
    }

    private fun runOnMain(block: () -> Unit) {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            block()
        } else {
            scope.launch(Dispatchers.Main.immediate) { block() }
        }
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        cachedVolume = clamped
        runOnMain {
            fadeJob?.cancel()
            runCatching { controller?.volume = clamped }
        }
    }

    fun getVolume(): Float = cachedVolume

    fun skipNext() {
        val mc = controller ?: return
        val mode = _state.value.shuffleMode
        if (mc.hasNextMediaItem()) {
            fadeJob?.cancel()
            fadeJob = scope.launch {
                try {
                    if (mc.isPlaying) {
                        animateVolume(mc, from = mc.volume.coerceIn(0f, 1f), to = 0.05f, durationMs = 160L, steps = 6)
                    }
                    mc.seekToNextMediaItem()
                    animateVolume(mc, from = 0.05f, to = 1f, durationMs = 260L, steps = 8)
                } finally {
                    runCatching { mc.volume = 1f }
                }
            }
        } else if (mode == ShuffleMode.SIMILAR || mode == ShuffleMode.CATALOG) {
            val current = _state.value.currentTrack ?: return
            expandQueueForMode(seedTrack = current, mode = mode, playNextIfIdle = true)
        }
    }

    fun skipPrevious() {
        val mc = controller ?: return
        if (mc.currentPosition > 3_000L) {
            mc.seekTo(0L)
        } else if (mc.hasPreviousMediaItem()) {
            mc.seekToPreviousMediaItem()
        } else {
            mc.seekTo(0L)
        }
    }

    fun setShuffleMode(mode: ShuffleMode) {
        saveShuffleMode(mode)
        val mc = controller
        // We manage queue order directly in real time for QUEUE / SIMILAR / CATALOG so the Queue UI
        // always matches actual upcoming playback order immediately.
        mc?.shuffleModeEnabled = false
        _state.update {
            it.copy(
                shuffleEnabled = mode != ShuffleMode.OFF,
                shuffleMode = mode,
            )
        }
        val current = _state.value.currentTrack ?: return
        val curIdx = _state.value.currentIndex
        when (mode) {
            ShuffleMode.QUEUE -> {
                val curQueue = _state.value.queue
                if (curIdx in curQueue.indices && curIdx + 1 < curQueue.size) {
                    val beforeAndCurrent = curQueue.subList(0, curIdx + 1)
                    val shuffledUpcoming = diversifyByArtist(curQueue.subList(curIdx + 1, curQueue.size).shuffled())
                    val updatedQueue = beforeAndCurrent + shuffledUpcoming
                    if (mc != null && mc.mediaItemCount > curIdx + 1) {
                        for (i in mc.mediaItemCount - 1 downTo curIdx + 1) {
                            mc.removeMediaItem(i)
                        }
                        mc.addMediaItems(shuffledUpcoming.map { it.toMediaItem() })
                    }
                    _state.update { it.copy(queue = updatedQueue) }
                }
            }
            ShuffleMode.SIMILAR, ShuffleMode.CATALOG -> {
                val curQueue = _state.value.queue
                val autoIds = _state.value.autoQueuedIds
                // Drop old auto-queued upcoming tracks so the queue visibly refreshes for the new mode.
                if (curIdx in curQueue.indices && autoIds.isNotEmpty()) {
                    val keptUpcoming = curQueue.subList(curIdx + 1, curQueue.size).filter { it.id !in autoIds }
                    val updatedQueue = curQueue.subList(0, curIdx + 1) + keptUpcoming
                    if (mc != null && mc.mediaItemCount > curIdx + 1) {
                        for (i in mc.mediaItemCount - 1 downTo curIdx + 1) {
                            mc.removeMediaItem(i)
                        }
                        if (keptUpcoming.isNotEmpty()) {
                            mc.addMediaItems(keptUpcoming.map { it.toMediaItem() })
                        }
                    }
                    _state.update { it.copy(queue = updatedQueue, autoQueuedIds = emptySet()) }
                }
                expandQueueForMode(seedTrack = current, mode = mode, playNextIfIdle = false)
            }
            ShuffleMode.OFF -> Unit
        }
    }

    fun toggleShuffle() {
        val modes = ShuffleMode.entries
        val next = modes[(modes.indexOf(_state.value.shuffleMode) + 1) % modes.size]
        setShuffleMode(next)
    }

    fun setRepeatMode(mode: RepeatMode) {
        saveRepeatMode(mode)
        controller?.repeatMode = when (mode) {
            RepeatMode.ALL -> Player.REPEAT_MODE_ALL
            RepeatMode.ONE -> Player.REPEAT_MODE_ONE
            RepeatMode.OFF -> Player.REPEAT_MODE_OFF
        }
        _state.update { it.copy(repeatMode = mode) }
    }

    fun cycleRepeatMode() {
        val next = when (_state.value.repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        setRepeatMode(next)
    }

    fun addToQueue(track: Track) {
        trackCache[track.id] = track
        controller?.addMediaItem(track.toMediaItem())
        _state.update { it.copy(queue = it.queue + track) }
    }

    fun playNext(track: Track) {
        val mc = controller
        if (mc == null || mc.mediaItemCount == 0 || _state.value.queue.isEmpty()) {
            playTrack(track)
            return
        }
        trackCache[track.id] = track
        val insertIdx = (mc.currentMediaItemIndex + 1).coerceIn(0, mc.mediaItemCount)
        mc.addMediaItem(insertIdx, track.toMediaItem())
        _state.update { s ->
            val nextQueue = s.queue.toMutableList()
            val listIdx = insertIdx.coerceIn(0, nextQueue.size)
            nextQueue.add(listIdx, track)
            s.copy(queue = nextQueue)
        }
    }

    fun startTrackRadio(seedTrack: Track) {
        setShuffleMode(ShuffleMode.SIMILAR)
        playTrack(seedTrack, listOf(seedTrack))
    }

    fun playFromQueueIndex(index: Int) {
        val mc = controller ?: return
        if (index in 0 until mc.mediaItemCount) {
            mc.seekToDefaultPosition(index)
            mc.play()
        }
    }

    fun removeFromQueue(index: Int) {
        val mc = controller ?: return
        if (index in 0 until mc.mediaItemCount) {
            mc.removeMediaItem(index)
            _state.update { s ->
                val nextQueue = s.queue.toMutableList().apply {
                    if (index in indices) removeAt(index)
                }
                val nextIdx = when {
                    index < s.currentIndex -> (s.currentIndex - 1).coerceAtLeast(0)
                    else -> s.currentIndex.coerceIn(0, (nextQueue.size - 1).coerceAtLeast(0))
                }
                s.copy(queue = nextQueue, currentIndex = nextIdx)
            }
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val mc = controller ?: return
        val curQueue = _state.value.queue
        if (fromIndex == toIndex) return
        if (fromIndex !in curQueue.indices || toIndex !in curQueue.indices) return
        if (fromIndex in 0 until mc.mediaItemCount && toIndex in 0 until mc.mediaItemCount) {
            mc.moveMediaItem(fromIndex, toIndex)
        }
        _state.update { s ->
            val mutable = s.queue.toMutableList()
            val moved = mutable.removeAt(fromIndex)
            mutable.add(toIndex, moved)
            val newCurrentIndex = when {
                s.currentIndex == fromIndex -> toIndex
                fromIndex < s.currentIndex && toIndex >= s.currentIndex -> s.currentIndex - 1
                fromIndex > s.currentIndex && toIndex <= s.currentIndex -> s.currentIndex + 1
                else -> s.currentIndex
            }
            s.copy(queue = mutable, currentIndex = newCurrentIndex)
        }
    }

    fun clearQueue() {
        expandJob?.cancel()
        queueGen++
        val mc = controller ?: return
        val currentIdx = mc.currentMediaItemIndex
        val currentTrack = _state.value.currentTrack
        if (mc.mediaItemCount <= 1 || currentTrack == null) return
        // Keep only the currently playing track
        for (i in mc.mediaItemCount - 1 downTo 0) {
            if (i != currentIdx) mc.removeMediaItem(i)
        }
        _state.update { it.copy(queue = listOf(currentTrack), currentIndex = 0, autoQueuedIds = emptySet()) }
    }

    private fun startPositionTicker() {
        if (positionJob?.isActive == true) return
        positionJob = scope.launch {
            while (true) {
                val mc = controller
                if (mc != null && mc.isPlaying) {
                    val pos = mc.currentPosition.coerceAtLeast(0L)
                    val dur = mc.duration.takeIf { d -> d > 0L }
                    _state.update { s ->
                        val nextDur = dur ?: s.durationMs
                        if (s.positionMs == pos && s.durationMs == nextDur) s
                        else s.copy(positionMs = pos, durationMs = nextDur)
                    }
                    // Prefetch metadata + pre-buffer the opening 2 MB of the next track early
                    // (<= 35s remaining or >= 55% played) for instant transitions on slow networks.
                    val totalDur = dur ?: _state.value.durationMs
                    val currentId = _state.value.currentTrack?.id
                    if (
                        currentId != null &&
                        totalDur > 0L &&
                        prefetchedForTrackId != currentId &&
                        (totalDur - pos <= 35_000L || pos.toFloat() / totalDur.toFloat() >= 0.55f)
                    ) {
                        prefetchedForTrackId = currentId
                        prefetchNextTrack()
                    }
                    val curState = _state.value
                    val remaining = curState.queue.size - 1 - curState.currentIndex
                    val mode = curState.shuffleMode
                    if (
                        (mode == ShuffleMode.SIMILAR || mode == ShuffleMode.CATALOG) &&
                        remaining <= 2 &&
                        expandJob?.isActive != true
                    ) {
                        val seed = curState.currentTrack
                        if (seed != null) {
                            expandQueueForMode(
                                seedTrack = seed,
                                mode = mode,
                                playNextIfIdle = false,
                            )
                        }
                    }
                }
                delay(500L)
            }
        }
    }

    private fun prefetchNextTrack() {
        val state = _state.value
        val nextIndex = when {
            state.currentIndex + 1 in state.queue.indices -> state.currentIndex + 1
            state.repeatMode == RepeatMode.ALL && state.queue.isNotEmpty() -> 0
            else -> return
        }
        val nextTrack = state.queue.getOrNull(nextIndex) ?: return
        prefetchJob?.cancel()
        prefetchJob = scope.launch {
            val resolved = musicRepository.resolvePlaybackTrack(nextTrack.id)
                .getOrNull()
                ?.let { it.copy(isLiked = nextTrack.isLiked) }
                ?: return@launch
            trackCache[resolved.id] = resolved
            val mc = controller ?: return@launch
            val currentNextItem = if (nextIndex in 0 until mc.mediaItemCount) mc.getMediaItemAt(nextIndex) else null
            if (currentNextItem?.mediaId == resolved.id && resolved.streamUrl != null) {
                val existingUri = currentNextItem.localConfiguration?.uri?.toString()
                if (existingUri != resolved.streamUrl) {
                    mc.replaceMediaItem(nextIndex, resolved.toMediaItem())
                }
            }
            _state.update { s ->
                val q = s.queue.toMutableList()
                if (nextIndex in q.indices && q[nextIndex].id == resolved.id) {
                    q[nextIndex] = resolved
                    s.copy(queue = q)
                } else {
                    s
                }
            }
            val nextUrl = resolved.streamUrl
            if (!nextUrl.isNullOrBlank()) {
                onPreloadTrack?.invoke(resolved.id, nextUrl)
            }
        }
    }

    private fun stopPositionTicker() {
        positionJob?.cancel()
        positionJob = null
    }
}
