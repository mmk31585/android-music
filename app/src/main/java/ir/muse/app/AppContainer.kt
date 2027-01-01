package ir.muse.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import ir.muse.app.core.datastore.UserPreferencesStore
import ir.muse.app.core.network.AuthInterceptor
import ir.muse.app.core.network.TokenRefreshAuthenticator
import ir.muse.app.core.security.SecureTokenStorage
import ir.muse.app.data.auth.AuthApi
import ir.muse.app.data.auth.AuthRepository
import ir.muse.app.data.music.MusicApi
import ir.muse.app.data.music.MusicRepository
import ir.muse.app.data.music.NotificationApi
import ir.muse.app.data.music.OfflineLyricsStore
import ir.muse.app.data.music.OfflinePlaylistStore
import ir.muse.app.data.music.OfflineTrackStore
import ir.muse.app.data.onboarding.OnboardingApi
import ir.muse.app.feature.party.PartyApi
import ir.muse.app.playback.controller.PlaybackController
import ir.muse.app.playback.sync.DeviceRealtimeApi
import ir.muse.app.playback.sync.DeviceSyncManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import kotlinx.serialization.json.Json
import okhttp3.Cache
import okhttp3.CacheControl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Clean manual DI container mirroring the Go backend's internal/app/container.go.
 */
@OptIn(UnstableApi::class)
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val json: Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    val tokenStorage = SecureTokenStorage(appContext)
    val userPreferences = UserPreferencesStore(appContext)

    private val cacheConfigPrefs = appContext.getSharedPreferences("muse_cache_config", Context.MODE_PRIVATE)

    // Persistent audio cache (default 1 GB, user-configurable up to Unlimited via NoOpCacheEvictor).
    // Uses Media3's built-in LeastRecentlyUsedCacheEvictor / NoOpCacheEvictor for maximum reliability.
    val audioCache: SimpleCache by lazy {
        val cacheDir = File(appContext.filesDir, "muse_audio_cache")
        val limitMb = cacheConfigPrefs.getInt(
            "limit_mb",
            UserPreferencesStore.DEFAULT_OFFLINE_CACHE_LIMIT_MB,
        )
        val evictor = if (limitMb <= 0) {
            NoOpCacheEvictor()
        } else {
            LeastRecentlyUsedCacheEvictor(limitMb.toLong() * 1024L * 1024L)
        }
        val dbProvider = StandaloneDatabaseProvider(appContext)
        try {
            SimpleCache(cacheDir, evictor, dbProvider)
        } catch (_: Throwable) {
            // Recover cleanly if a previous app version left a corrupted cache index
            runCatching { cacheDir.deleteRecursively() }
            cacheDir.mkdirs()
            SimpleCache(cacheDir, evictor, dbProvider)
        }
    }

    fun applyOfflineCacheLimitMb(limitMb: Int) {
        val safe = if (limitMb <= 0) 0 else limitMb.coerceAtLeast(250)
        cacheConfigPrefs.edit().putInt("limit_mb", safe).apply()
    }

    /**
     * Pre-caches the opening 2 MB of the upcoming track into [audioCache] so
     * next-track transitions start immediately even on slow or unstable networks.
     */
    suspend fun preloadNextTrackAudio(trackId: String, streamUrl: String) = withContext(Dispatchers.IO) {
        if (trackId.isBlank() || streamUrl.isBlank()) return@withContext
        val preloadBytes = 2L * 1024L * 1024L // ~2 MB (~60-90s of instant start)
        val alreadyCached = runCatching {
            audioCache.getCachedSpans(trackId)
                .filter { it.isCached }
                .sumOf { it.length }
        }.getOrDefault(0L)
        if (alreadyCached >= 512L * 1024L) return@withContext

        val upstreamFactory = OkHttpDataSource.Factory(streamingOkHttpClient)
        val cacheDataSource = CacheDataSource.Factory()
            .setCache(audioCache)
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
            .createDataSource()

        val dataSpec = DataSpec.Builder()
            .setUri(Uri.parse(streamUrl))
            .setKey(trackId)
            .setPosition(0L)
            .setLength(preloadBytes)
            .build()

        val buffer = ByteArray(32 * 1024)
        try {
            cacheDataSource.open(dataSpec)
            var totalRead = 0L
            while (totalRead < preloadBytes) {
                coroutineContext.ensureActive()
                val read = cacheDataSource.read(buffer, 0, buffer.size)
                if (read <= 0) break
                totalRead += read
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // Non-fatal: ExoPlayer will stream normally if preload is interrupted.
        } finally {
            runCatching { cacheDataSource.close() }
        }
    }

    fun clearAudioCache() {
        runCatching {
            val keys = audioCache.keys.toList()
            keys.forEach { key -> audioCache.removeResource(key) }
        }
        offlineTrackStore.clear()
    }

    val offlineTrackStore: OfflineTrackStore by lazy {
        val prefs = appContext.getSharedPreferences(OfflineTrackStore.PREFS_NAME, Context.MODE_PRIVATE)
        OfflineTrackStore(
            prefs = prefs,
            json = json,
            cachedBytesProvider = { trackId ->
                runCatching {
                    audioCache.getCachedSpans(trackId)
                        .filter { it.isCached }
                        .sumOf { it.length }
                }.getOrDefault(0L)
            },
            removeCachedTrack = { trackId ->
                runCatching { audioCache.removeResource(trackId) }
            },
        )
    }

    // 20 MB HTTP disk cache for GET catalog / lyrics / playlist metadata
    val httpCache: Cache = Cache(
        directory = File(appContext.cacheDir, "muse_http_cache"),
        maxSize = 20L * 1024L * 1024L,
    )

    fun isOnline(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        // Do NOT require NET_CAPABILITY_VALIDATED: on VPNs or networks where
        // Google's captive-portal probe is blocked/slow, VALIDATED stays false
        // even when our API is completely reachable, causing onlyIfCached() 504s.
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    // Serve cached GET responses (up to 7 days stale) when truly offline.
    private val offlineCacheInterceptor = Interceptor { chain ->
        val original = chain.request()
        if (original.method == "GET" && !isOnline()) {
            val cacheControl = CacheControl.Builder()
                .onlyIfCached()
                .maxStale(7, TimeUnit.DAYS)
                .build()
            val cachedResp = chain.proceed(
                original.newBuilder()
                    .cacheControl(cacheControl)
                    .build(),
            )
            // If there is no cached entry (504), let the request try the live network once.
            if (cachedResp.code != 504) {
                return@Interceptor cachedResp
            }
            cachedResp.close()
        }
        chain.proceed(original)
    }

    // Apply a short 60s disk cache window on public read-only catalog/search/lyrics GETs
    // when the server omits Cache-Control headers, so rapid tab switching is instant.
    private val onlineCacheInterceptor = Interceptor { chain ->
        val request = chain.request()
        val response = chain.proceed(request)
        val path = request.url.encodedPath
        val isCacheableEndpoint = request.method == "GET" &&
            response.isSuccessful &&
            !path.contains("/auth/") &&
            !path.contains("/stream") &&
            !path.contains("/library/") &&
            !path.contains("/playlists/") &&
            !path.contains("/devices") &&
            !path.contains("/realtime/")
        if (isCacheableEndpoint && response.header("Cache-Control").isNullOrBlank()) {
            response.newBuilder()
                .header("Cache-Control", "public, max-age=60")
                .build()
        } else {
            response
        }
    }

    private val refreshClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    lateinit var authRepository: AuthRepository
        private set

    private val apiHost: String = BuildConfig.API_BASE_URL.toHttpUrlOrNull()?.host.orEmpty()
    private val authInterceptor = AuthInterceptor(tokenStorage, apiHost)

    private val authenticator = TokenRefreshAuthenticator(
        baseUrl = BuildConfig.API_BASE_URL,
        tokenStorage = tokenStorage,
        json = json,
        refreshClient = refreshClient,
        onSessionExpired = {
            if (::authRepository.isInitialized) authRepository.onSessionExpired()
        },
    )

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .cache(httpCache)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .addInterceptor(offlineCacheInterceptor)
        .addInterceptor(authInterceptor)
        .addNetworkInterceptor(onlineCacheInterceptor)
        .authenticator(authenticator)
        .build()

    val streamingOkHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .addInterceptor(authInterceptor)
        .authenticator(authenticator)
        .build()

    private val retrofit: Retrofit = Retrofit.Builder()
        .baseUrl(BuildConfig.API_BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    val authApi: AuthApi = retrofit.create(AuthApi::class.java)
    val musicApi: MusicApi = retrofit.create(MusicApi::class.java)
    val deviceRealtimeApi: DeviceRealtimeApi = retrofit.create(DeviceRealtimeApi::class.java)
    val onboardingApi: OnboardingApi = retrofit.create(OnboardingApi::class.java)
    val partyApi: PartyApi = retrofit.create(PartyApi::class.java)
    val notificationApi: NotificationApi = retrofit.create(NotificationApi::class.java)

    val offlineLyricsStore: OfflineLyricsStore by lazy {
        val prefs = appContext.getSharedPreferences(OfflineLyricsStore.PREFS_NAME, Context.MODE_PRIVATE)
        OfflineLyricsStore(prefs = prefs, json = json)
    }

    val offlinePlaylistStore: OfflinePlaylistStore by lazy {
        val prefs = appContext.getSharedPreferences(OfflinePlaylistStore.PREFS_NAME, Context.MODE_PRIVATE)
        OfflinePlaylistStore(prefs = prefs, json = json)
    }

    val musicRepository = MusicRepository(
        api = musicApi,
        apiBaseUrl = BuildConfig.API_BASE_URL,
        offlineTrackStore = offlineTrackStore,
        offlineLyricsStore = offlineLyricsStore,
        offlinePlaylistStore = offlinePlaylistStore,
    )

    val playbackController = PlaybackController(
        context = appContext,
        musicRepository = musicRepository,
        onPreloadTrack = { trackId, streamUrl -> preloadNextTrackAudio(trackId, streamUrl) },
    )

    val deviceSyncManager = DeviceSyncManager(
        context = appContext,
        api = deviceRealtimeApi,
        apiBaseUrl = BuildConfig.API_BASE_URL,
        wsClient = okHttpClient,
        json = json,
        playbackController = playbackController,
        musicRepository = musicRepository,
    )

    init {
        authRepository = AuthRepository(authApi, tokenStorage, json, BuildConfig.API_BASE_URL)
    }
}
