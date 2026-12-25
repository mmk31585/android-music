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
import ir.muse.app.domain.model.Track
import ir.muse.app.playback.service.MusePlaybackService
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
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controller: MediaController? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var positionJob: Job? = null

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val trackCache = LinkedHashMap<String, Track>()
    private val prefs = context.getSharedPreferences("muse_playback_restore", Context.MODE_PRIVATE)
    private var restoredOnce = false
    private var lastRetriedTrackId: String? = null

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
            musicRepository.resolvePlaybackTrack(savedId).onSuccess { track ->
                if (_state.value.currentTrack == null) {
                    trackCache[track.id] = track
                    _state.update {
                        it.copy(
                            currentTrack = track,
                            queue = listOf(track),
                            currentIndex = 0,
                            positionMs = savedPos,
                            durationMs = track.durationSeconds * 1000L,
                        )
                    }
                }
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying, error = null) }
            if (isPlaying) {
                lastRetriedTrackId = null
                startPositionTicker()
            } else {
                stopPositionTicker()
                saveLastPlayback(_state.value.currentTrack?.id, controller?.currentPosition ?: _state.value.positionMs)
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val buffering = playbackState == Player.STATE_BUFFERING
            _state.update {
                it.copy(
                    isBuffering = buffering,
                    durationMs = controller?.duration?.takeIf { d -> d > 0L } ?: it.durationMs,
                )
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val c = controller ?: return
            val index = c.currentMediaItemIndex
            val track = mediaItem?.mediaId?.let { trackCache[it] } ?: _state.value.queue.getOrNull(index)
            val pos = c.currentPosition.coerceAtLeast(0L)
            saveLastPlayback(track?.id, pos)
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
            _state.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            val mapped = when (repeatMode) {
                Player.REPEAT_MODE_ALL -> RepeatMode.ALL
                Player.REPEAT_MODE_ONE -> RepeatMode.ONE
                else -> RepeatMode.OFF
            }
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
                    val fresh = musicRepository.resolvePlaybackTrack(current.id)
                        .getOrNull()
                        ?.let { it.copy(isLiked = current.isLiked) }
                    val mc = controller
                    if (fresh != null && mc != null) {
                        trackCache[fresh.id] = fresh
                        val idx = mc.currentMediaItemIndex.coerceAtLeast(0)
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
                    controller = mc
                    mc.addListener(playerListener)
                    syncFromController(mc)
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
                shuffleEnabled = mc.shuffleModeEnabled,
                repeatMode = mappedRepeat,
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
        return MediaItem.Builder()
            .setMediaId(id)
            .setCustomCacheKey(id)
            .setUri(streamUrl.orEmpty())
            .setMediaMetadata(meta)
            .build()
    }

    fun playTrack(track: Track, queue: List<Track> = listOf(track)) {
        connect()
        scope.launch {
            val effectiveQueue = if (queue.any { it.id == track.id }) queue else listOf(track) + queue
            effectiveQueue.forEach { trackCache[it.id] = it }

            val resolvedTrack = musicRepository.resolvePlaybackTrack(track.id)
                .getOrNull()
                ?.let { it.copy(isLiked = track.isLiked) }
                ?: track
            trackCache[resolvedTrack.id] = resolvedTrack
            saveLastPlayback(resolvedTrack.id, 0L)

            val updatedQueue = effectiveQueue.map { if (it.id == resolvedTrack.id) resolvedTrack else it }
            val startIndex = updatedQueue.indexOfFirst { it.id == resolvedTrack.id }.coerceAtLeast(0)

            _state.update {
                it.copy(
                    currentTrack = resolvedTrack,
                    queue = updatedQueue,
                    currentIndex = startIndex,
                    positionMs = 0L,
                    durationMs = resolvedTrack.durationSeconds * 1000L,
                    isBuffering = true,
                    error = null,
                )
            }

            val mc = awaitController()
            if (mc == null) {
                _state.update { it.copy(isBuffering = false, error = "سرویس پخش در دسترس نیست.") }
                return@launch
            }
            mc.setMediaItems(updatedQueue.map { it.toMediaItem() }, startIndex, 0L)
            mc.prepare()
            mc.play()
        }
    }

    fun togglePlayPause() {
        val mc = controller ?: return
        if (mc.mediaItemCount == 0) {
            val saved = _state.value.currentTrack ?: return
            playTrack(saved, _state.value.queue.ifEmpty { listOf(saved) })
            return
        }
        if (mc.isPlaying) mc.pause() else mc.play()
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        controller?.seekTo(clamped)
        _state.update { it.copy(positionMs = clamped) }
    }

    fun skipNext() {
        val mc = controller ?: return
        if (mc.hasNextMediaItem()) {
            mc.seekToNextMediaItem()
        } else if (mc.shuffleModeEnabled && mc.mediaItemCount > 1) {
            // Pick a fresh random index other than the current track
            val currentIdx = mc.currentMediaItemIndex
            val candidates = (0 until mc.mediaItemCount).filter { it != currentIdx }
            val nextIdx = candidates.randomOrNull() ?: return
            mc.seekToDefaultPosition(nextIdx)
            mc.play()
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

    fun toggleShuffle() {
        val mc = controller ?: return
        val next = !mc.shuffleModeEnabled
        mc.shuffleModeEnabled = next
        _state.update { it.copy(shuffleEnabled = next) }
    }

    fun cycleRepeatMode() {
        val mc = controller ?: return
        mc.repeatMode = when (mc.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun addToQueue(track: Track) {
        trackCache[track.id] = track
        controller?.addMediaItem(track.toMediaItem())
        _state.update { it.copy(queue = it.queue + track) }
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
                s.copy(queue = nextQueue)
            }
        }
    }

    fun clearQueue() {
        val mc = controller ?: return
        val currentIdx = mc.currentMediaItemIndex
        val currentTrack = _state.value.currentTrack
        if (mc.mediaItemCount <= 1 || currentTrack == null) return
        // Keep only the currently playing track
        for (i in mc.mediaItemCount - 1 downTo 0) {
            if (i != currentIdx) mc.removeMediaItem(i)
        }
        _state.update { it.copy(queue = listOf(currentTrack), currentIndex = 0) }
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
                }
                delay(500L)
            }
        }
    }

    private fun stopPositionTicker() {
        positionJob?.cancel()
        positionJob = null
    }
}
