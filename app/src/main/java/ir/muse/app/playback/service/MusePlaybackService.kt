package ir.muse.app.playback.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import ir.muse.app.MainActivity
import ir.muse.app.MuseApplication
import ir.muse.app.domain.model.ShuffleMode
import ir.muse.app.domain.model.Track
import ir.muse.app.feature.player.LockScreenPlayerActivity
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.media3.common.util.BitmapLoader
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.session.CacheBitmapLoader
import com.google.common.util.concurrent.MoreExecutors
import java.util.Collections
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Dedicated MediaSessionService owning the single ExoPlayer instance.
 * Provides background playback, system MediaStyle notification, lock screen controls
 * with custom Shuffle / Repeat / Like buttons, headset/Bluetooth controls,
 * audio focus, and HTTP Range streaming via OkHttp.
 */
class MusePlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private val serviceExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e("MusePlaybackService", "Unhandled playback service error", throwable)
    }
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + serviceExceptionHandler)

    // Automatically bring up Samsung Music-style LockScreenPlayerActivity when phone locks while playing,
    // even when Muse is in the background, using a silent full-screen intent notification (Android 10-15).
    private val lockStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    val player = mediaSession?.player
                    if (player != null && player.isPlaying) {
                        val lockIntent = Intent(context, LockScreenPlayerActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                        }
                        if (Settings.canDrawOverlays(context)) {
                            // Allowed to launch directly over lock screen even from background (Samsung One UI / Android 10+)
                            runCatching { context.startActivity(lockIntent) }
                        } else {
                            // Fallback: silent high-priority full-screen intent notification
                            showLockScreenPlayerNotification(context, player)
                            runCatching { context.startActivity(lockIntent) }
                        }
                    }
                }
                Intent.ACTION_USER_PRESENT -> {
                    cancelLockScreenPlayerNotification(context)
                }
            }
        }
    }

    companion object {
        const val EXTRA_OPEN_PLAYER = "ir.muse.app.extra.OPEN_PLAYER"
        const val LOCKSCREEN_CHANNEL_ID = "muse_lockscreen_player"
        const val LOCKSCREEN_NOTIFICATION_ID = 4102
        private const val ACTION_TOGGLE_SHUFFLE = "ir.muse.app.action.TOGGLE_SHUFFLE"
        private const val ACTION_CYCLE_REPEAT = "ir.muse.app.action.CYCLE_REPEAT"
        private const val ACTION_TOGGLE_LIKE = "ir.muse.app.action.TOGGLE_LIKE"

        fun cancelLockScreenPlayerNotification(context: Context) {
            runCatching {
                NotificationManagerCompat.from(context).cancel(LOCKSCREEN_NOTIFICATION_ID)
            }
        }
    }

    private fun ensureLockScreenChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(LOCKSCREEN_CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    LOCKSCREEN_CHANNEL_ID,
                    "پخش‌کننده صفحه قفل",
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = "نمایش پخش‌کننده تمام‌صفحه هنگام قفل بودن گوشی و پخش موسیقی"
                    setSound(null, null)
                    enableVibration(false)
                    setShowBadge(false)
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    private fun showLockScreenPlayerNotification(context: Context, player: Player) {
        ensureLockScreenChannel()
        val fullScreenIntent = Intent(context, LockScreenPlayerActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            LOCKSCREEN_NOTIFICATION_ID,
            fullScreenIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val title = player.currentMediaItem?.mediaMetadata?.title?.toString()?.takeIf { it.isNotBlank() } ?: "MUSE"
        val artist = player.currentMediaItem?.mediaMetadata?.artist?.toString().orEmpty()
        val notification = NotificationCompat.Builder(context, LOCKSCREEN_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText(artist)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setSilent(true)
            .setAutoCancel(true)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setContentIntent(fullScreenPendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(LOCKSCREEN_NOTIFICATION_ID, notification)
        }
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        val app = application as MuseApplication
        val upstreamFactory = OkHttpDataSource.Factory(app.container.streamingOkHttpClient)
        val cachedDataSourceFactory = CacheDataSource.Factory()
            .setCache(app.container.audioCache)
            .setUpstreamDataSourceFactory(upstreamFactory)
            // Stable cache key strips volatile AWS SigV4 query parameters so cached
            // audio tracks stay playable offline even after presigned URLs rotate.
            .setCacheKeyFactory { dataSpec ->
                val raw = dataSpec.key ?: dataSpec.uri.toString()
                val qIdx = raw.indexOf('?')
                if (qIdx != -1 && (
                        raw.contains("X-Amz-Signature", ignoreCase = true) ||
                            raw.contains("X-Amz-Algorithm", ignoreCase = true)
                        )
                ) {
                    raw.substring(0, qIdx)
                } else {
                    raw
                }
            }
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()

        // Tuned for fast start + resilient playback on slow or unstable mobile connections:
        // - 1.5s initial playback start
        // - 4s cushion after a rebuffer stall (avoids rapid stuttering)
        // - 60s forward read-ahead buffer to survive brief dropouts
        // - 30s back-buffer for instant seek-back without re-downloading
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 15_000,
                /* maxBufferMs = */ 60_000,
                /* bufferForPlaybackMs = */ 1_500,
                /* bufferForPlaybackAfterRebufferMs = */ 4_000,
            )
            .setBackBuffer(/* backBufferDurationMs = */ 30_000, /* retainBackBufferFromKeyframe = */ true)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val mediaSourceFactory = DefaultMediaSourceFactory(cachedDataSourceFactory)
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(/* minimumLoadableRetryCount = */ 5))

        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        val sessionActivityIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                putExtra(EXTRA_OPEN_PLAYER, true)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val callback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
            ): MediaSession.ConnectionResult {
                val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                    .buildUpon()
                    .add(SessionCommand(ACTION_TOGGLE_SHUFFLE, Bundle.EMPTY))
                    .add(SessionCommand(ACTION_CYCLE_REPEAT, Bundle.EMPTY))
                    .add(SessionCommand(ACTION_TOGGLE_LIKE, Bundle.EMPTY))
                    .build()
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(sessionCommands)
                    .setMediaButtonPreferences(buildCustomButtons(session.player))
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle,
            ): ListenableFuture<SessionResult> {
                val p = session.player
                when (customCommand.customAction) {
                    ACTION_TOGGLE_SHUFFLE -> {
                        app.container.playbackController.toggleShuffle()
                        updateCustomButtons(session)
                    }
                    ACTION_CYCLE_REPEAT -> {
                        p.repeatMode = when (p.repeatMode) {
                            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                            else -> Player.REPEAT_MODE_OFF
                        }
                        updateCustomButtons(session)
                    }
                    ACTION_TOGGLE_LIKE -> {
                        val item = p.currentMediaItem
                        val mediaId = item?.mediaId
                        if (!mediaId.isNullOrBlank()) {
                            val prev = app.container.musicRepository.isTrackLiked(mediaId)
                            serviceScope.launch {
                                val track = Track(
                                    id = mediaId,
                                    title = item.mediaMetadata.title?.toString().orEmpty(),
                                    artistName = item.mediaMetadata.artist?.toString().orEmpty(),
                                    isLiked = prev,
                                )
                                app.container.musicRepository.toggleLikeTrack(track)
                                updateCustomButtons(session)
                            }
                        }
                    }
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
        }

        val failedArtworkUris: MutableSet<String> = Collections.synchronizedSet(
            Collections.newSetFromMap(
                object : LinkedHashMap<String, Boolean>(64, 0.75f, true) {
                    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?): Boolean {
                        return size > 200
                    }
                },
            ),
        )
        val rawBitmapLoader = DataSourceBitmapLoader(this@MusePlaybackService)
        val cachedBitmapLoader = CacheBitmapLoader(
            object : BitmapLoader {
                override fun supportsMimeType(mimeType: String): Boolean =
                    rawBitmapLoader.supportsMimeType(mimeType)

                override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> =
                    rawBitmapLoader.decodeBitmap(data)

                override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
                    val key = uri.toString()
                    if (failedArtworkUris.contains(key)) {
                        return Futures.immediateFailedFuture(IllegalStateException("Cached 404/failed artwork"))
                    }
                    val future = rawBitmapLoader.loadBitmap(uri)
                    future.addListener(
                        {
                            runCatching { future.get() }.onFailure {
                                failedArtworkUris.add(key)
                            }
                        },
                        MoreExecutors.directExecutor(),
                    )
                    return future
                }
            },
        )

        val session = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivityIntent)
            .setBitmapLoader(cachedBitmapLoader)
            .setCallback(callback)
            .build()
        mediaSession = session

        player.addListener(object : Player.Listener {
            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                updateCustomButtons(session)
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                updateCustomButtons(session)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                updateCustomButtons(session)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying) {
                    cancelLockScreenPlayerNotification(this@MusePlaybackService)
                }
            }
        })

        ensureLockScreenChannel()
        updateCustomButtons(session)
        serviceScope.launch {
            app.container.musicRepository.likedTrackIds.collect {
                updateCustomButtons(session)
            }
        }
        serviceScope.launch {
            app.container.playbackController.state
                .map { it.shuffleMode }
                .distinctUntilChanged()
                .collect {
                    updateCustomButtons(session)
                }
        }
        runCatching {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            registerReceiver(lockStateReceiver, filter)
        }
    }

    @OptIn(UnstableApi::class)
    private fun buildCustomButtons(player: Player): List<CommandButton> {
        val app = application as MuseApplication
        val currentId = player.currentMediaItem?.mediaId
        val isLiked = currentId != null && app.container.musicRepository.isTrackLiked(currentId)

        val likeButton = CommandButton.Builder(
            if (isLiked) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED,
        )
            .setDisplayName(if (isLiked) "حذف لایک" else "لایک")
            .setSessionCommand(SessionCommand(ACTION_TOGGLE_LIKE, Bundle.EMPTY))
            .build()

        val shuffleMode = app.container.playbackController.state.value.shuffleMode
        val isShuffling = shuffleMode != ShuffleMode.OFF
        val shuffleButton = CommandButton.Builder(
            if (isShuffling) CommandButton.ICON_SHUFFLE_ON else CommandButton.ICON_SHUFFLE_OFF,
        )
            .setDisplayName(if (isShuffling) "پخش تصادفی روشن" else "پخش تصادفی خاموش")
            .setSessionCommand(SessionCommand(ACTION_TOGGLE_SHUFFLE, Bundle.EMPTY))
            .build()

        val repeatIcon = when (player.repeatMode) {
            Player.REPEAT_MODE_ALL -> CommandButton.ICON_REPEAT_ALL
            Player.REPEAT_MODE_ONE -> CommandButton.ICON_REPEAT_ONE
            else -> CommandButton.ICON_REPEAT_OFF
        }
        val repeatButton = CommandButton.Builder(repeatIcon)
            .setDisplayName("تکرار")
            .setSessionCommand(SessionCommand(ACTION_CYCLE_REPEAT, Bundle.EMPTY))
            .build()

        return listOf(likeButton, shuffleButton, repeatButton)
    }

    @OptIn(UnstableApi::class)
    private fun updateCustomButtons(session: MediaSession) {
        if (mediaSession == null) return
        runCatching {
            session.setMediaButtonPreferences(buildCustomButtons(session.player))
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        cancelLockScreenPlayerNotification(this)
        runCatching { unregisterReceiver(lockStateReceiver) }
        serviceScope.cancel()
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }
}
