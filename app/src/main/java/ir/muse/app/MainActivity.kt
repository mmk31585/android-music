package ir.muse.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalHapticFeedback
import ir.muse.app.core.designsystem.MuseHaptics
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.ui.draw.shadow
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.widget.ImageView
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import ir.muse.app.core.designsystem.CanvasObsidian
import ir.muse.app.core.designsystem.MuseBrandMark
import ir.muse.app.core.designsystem.MuseTheme
import ir.muse.app.core.designsystem.Surface1
import ir.muse.app.core.designsystem.Surface2
import ir.muse.app.core.designsystem.TextPrimary
import ir.muse.app.core.designsystem.TextSecondary
import ir.muse.app.core.designsystem.TextTertiary
import ir.muse.app.core.designsystem.Turquoise
import ir.muse.app.core.designsystem.TurquoiseSubtle
import ir.muse.app.core.update.AppUpdateInfo
import ir.muse.app.core.update.AppUpdater
import ir.muse.app.data.auth.AuthState
import ir.muse.app.feature.auth.AuthScreen
import ir.muse.app.feature.detail.DetailScreen
import ir.muse.app.feature.detail.DetailTarget
import ir.muse.app.feature.home.HomeScreen
import ir.muse.app.feature.library.LibraryScreen
import ir.muse.app.feature.onboarding.TasteOnboardingScreen
import ir.muse.app.feature.onboarding.WelcomeTourDialog
import ir.muse.app.feature.party.AdminPartyScreen
import ir.muse.app.feature.player.FullscreenPlayerScreen
import ir.muse.app.feature.player.MiniPlayerBar
import ir.muse.app.feature.profile.ProfileScreen
import ir.muse.app.feature.search.SearchScreen
import ir.muse.app.playback.service.MusePlaybackService

private enum class MainTab { HOME, SEARCH, LIBRARY }

class MainActivity : ComponentActivity() {
    private var openPlayerSignal by mutableStateOf(0)
    private var deepLinkTrackId by mutableStateOf<String?>(null)
    private var hasNotificationPermission by mutableStateOf(false)
    private var hasOverlayPermission by mutableStateOf(false)

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            hasNotificationPermission = granted
        }

    private fun checkNotificationPermission(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }

    private fun checkOverlayPermission(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
            android.provider.Settings.canDrawOverlays(this)
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !checkNotificationPermission()) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            hasNotificationPermission = true
        }
    }

    private fun requestOverlayPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !checkOverlayPermission()) {
            val intent = Intent(
                android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                android.net.Uri.parse("package:$packageName"),
            )
            runCatching { startActivity(intent) }
        } else {
            hasOverlayPermission = true
        }
    }

    private fun extractTrackIdFromIntent(intent: Intent?): String? {
        val data = intent?.data ?: return null
        val scheme = data.scheme?.lowercase()
        val segments = data.pathSegments
        return when {
            scheme == "muse" && data.host?.lowercase() == "track" -> segments.firstOrNull()?.takeIf { it.isNotBlank() }
            (scheme == "https" || scheme == "http") && segments.size >= 2 && segments[0] == "track" ->
                segments[1].takeIf { it.isNotBlank() }
            else -> null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        hasNotificationPermission = checkNotificationPermission()
        hasOverlayPermission = checkOverlayPermission()
        enableEdgeToEdge()

        if (intent?.getBooleanExtra(MusePlaybackService.EXTRA_OPEN_PLAYER, false) == true) {
            openPlayerSignal++
        }
        extractTrackIdFromIntent(intent)?.let { id ->
            deepLinkTrackId = id
        }

        val container = (application as MuseApplication).container
        container.playbackController.connect()

        setContent {
            MuseAppRoot(
                container = container,
                openPlayerSignal = openPlayerSignal,
                deepLinkTrackId = deepLinkTrackId,
                onDeepLinkConsumed = { deepLinkTrackId = null },
                hasTrackControlsAccess = hasNotificationPermission,
                onRequestTrackControlsAccess = { requestNotificationPermission() },
                hasOverlayAccess = hasOverlayPermission,
                onRequestOverlayAccess = { requestOverlayPermission() },
            )
        }
    }

    override fun onResume() {
        super.onResume()
        hasNotificationPermission = checkNotificationPermission()
        hasOverlayPermission = checkOverlayPermission()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(MusePlaybackService.EXTRA_OPEN_PLAYER, false)) {
            openPlayerSignal++
        }
        extractTrackIdFromIntent(intent)?.let { id ->
            deepLinkTrackId = id
        }
    }
}

@Composable
private fun MuseAppRoot(
    container: AppContainer,
    openPlayerSignal: Int,
    deepLinkTrackId: String?,
    onDeepLinkConsumed: () -> Unit,
    hasTrackControlsAccess: Boolean,
    onRequestTrackControlsAccess: () -> Unit,
    hasOverlayAccess: Boolean,
    onRequestOverlayAccess: () -> Unit,
) {
    val authState by container.authRepository.authState.collectAsState()
    // Recomposition isolation: only observe trackId & presence at root so 500ms position ticks
    // never recompose Home, Search, Library, Detail, or NavigationBar.
    val currentTrackId by remember(container) {
        container.playbackController.state.map { it.currentTrack?.id }.distinctUntilChanged()
    }.collectAsState(initial = null)
    val hasTrack = currentTrackId != null
    val isRtl by container.userPreferences.isRtl.collectAsState(initial = true)
    val accentName by container.userPreferences.accentColor.collectAsState(initial = "turquoise")
    val hasSeenTour by container.userPreferences.hasSeenTour.collectAsState(initial = true)
    val offlineCacheLimitMb by container.userPreferences.offlineCacheLimitMb.collectAsState(
        initial = ir.muse.app.core.datastore.UserPreferencesStore.DEFAULT_OFFLINE_CACHE_LIMIT_MB,
    )
    LaunchedEffect(offlineCacheLimitMb) {
        container.applyOfflineCacheLimitMb(offlineCacheLimitMb)
    }
    var showTour by remember { mutableStateOf(false) }
    var downloadJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var availableUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var updateProgress by remember { mutableStateOf<Float?>(null) }
    var updateDownloadedBytes by remember { mutableStateOf(0L) }
    var updateTotalBytes by remember { mutableStateOf(-1L) }
    var updateSpeedBytesPerSec by remember { mutableStateOf(0L) }
    var updateError by remember { mutableStateOf<String?>(null) }
    var downloadedApkFile by remember { mutableStateOf<java.io.File?>(null) }
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        AppUpdater.cleanupOldApks(context)
        if (!BuildConfig.DEBUG) {
            availableUpdate = AppUpdater.checkForUpdate()
        }
    }

    LaunchedEffect(hasSeenTour, authState) {
        if (!hasSeenTour && authState !is AuthState.Loading) {
            showTour = true
        }
    }

    var activeTab by remember { mutableStateOf(MainTab.HOME) }
    var detailStack by remember { mutableStateOf<List<DetailTarget>>(emptyList()) }
    val activeDetail = detailStack.lastOrNull()
    val pushDetail: (DetailTarget) -> Unit = { target -> detailStack = detailStack + target }
    var showPlayer by remember { mutableStateOf(false) }
    LaunchedEffect(deepLinkTrackId) {
        val targetId = deepLinkTrackId ?: return@LaunchedEffect
        onDeepLinkConsumed()
        container.musicRepository.resolvePlaybackTrack(targetId)
            .onSuccess { track ->
                container.playbackController.playTrack(track)
                showPlayer = true
            }
            .onFailure {
                pushDetail(DetailTarget.Track(targetId))
            }
    }
    var showProfile by remember { mutableStateOf(false) }
    var showParty by remember { mutableStateOf(false) }
    var showTasteOnboarding by remember { mutableStateOf(false) }
    var showAuth by remember { mutableStateOf(false) }
    var isOnline by remember { mutableStateOf(container.isOnline()) }
    val appScope = rememberCoroutineScope()
    val popDetail: () -> Unit = { if (detailStack.isNotEmpty()) detailStack = detailStack.dropLast(1) }

    DisposableEffect(context) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                isOnline = true
            }
            override fun onLost(network: Network) {
                isOnline = container.isOnline()
            }
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                isOnline = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            }
        }
        runCatching { cm?.registerDefaultNetworkCallback(callback) }
        onDispose { runCatching { cm?.unregisterNetworkCallback(callback) } }
    }

    LaunchedEffect(Unit) {
        container.authRepository.restoreSession()
    }

    LaunchedEffect(authState) {
        if (authState is AuthState.Authenticated) {
            container.deviceSyncManager.start()
            launch { container.musicRepository.getLikedTracks() }
            launch { container.musicRepository.getFollowedArtists() }
        } else if (authState is AuthState.Unauthenticated) {
            container.deviceSyncManager.stop()
            container.musicRepository.clearSessionData()
            detailStack = detailStack.filterNot { it is DetailTarget.Favorites || it is DetailTarget.Playlist }
        }
    }

    LaunchedEffect(openPlayerSignal, currentTrackId) {
        if (openPlayerSignal > 0 && currentTrackId != null) {
            showPlayer = true
        }
    }

    MuseTheme(isRtl = isRtl, accentName = accentName) {
        when (val state = authState) {
            is AuthState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF06090B)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            AndroidView(
                                factory = { ctx ->
                                    ImageView(ctx).apply {
                                        scaleType = ImageView.ScaleType.FIT_CENTER
                                        runCatching {
                                            val source = ImageDecoder.createSource(ctx.resources, R.raw.muse_splash)
                                            val drawable = ImageDecoder.decodeDrawable(source)
                                            setImageDrawable(drawable)
                                            if (drawable is AnimatedImageDrawable) {
                                                drawable.start()
                                            }
                                        }.onFailure {
                                            setImageResource(R.drawable.muse_wordmark)
                                        }
                                    }
                                },
                                modifier = Modifier.size(220.dp),
                            )
                        } else {
                            Image(
                                painter = painterResource(id = R.drawable.muse_wordmark),
                                contentDescription = "MUSE",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(220.dp),
                            )
                        }
                        Text(
                            text = "صدایِ لحظه‌هایِ تو",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            modifier = Modifier
                                .width(132.dp)
                                .height(3.dp)
                                .clip(RoundedCornerShape(50)),
                            color = Turquoise,
                            trackColor = Surface2,
                        )
                    }
                }
            }

            is AuthState.Unauthenticated, is AuthState.Authenticated -> {
                val isGuest = state is AuthState.Unauthenticated
                val authedUser = (state as? AuthState.Authenticated)?.user
                BackHandler(
                    enabled = showPlayer || showProfile || (showAuth && isGuest) || detailStack.isNotEmpty() || activeTab != MainTab.HOME,
                ) {
                    when {
                        showPlayer -> showPlayer = false
                        showProfile -> showProfile = false
                        showAuth && isGuest -> showAuth = false
                        detailStack.isNotEmpty() -> popDetail()
                        activeTab != MainTab.HOME -> activeTab = MainTab.HOME
                    }
                }
                if (showAuth && isGuest) {
                    AuthScreen(
                        authRepository = container.authRepository,
                        onAuthenticated = {
                            showAuth = false
                            activeTab = MainTab.HOME
                        },
                        onNewUserAuthenticated = {
                            showAuth = false
                            showTasteOnboarding = true
                            activeTab = MainTab.HOME
                        },
                        onContinueAsGuest = { showAuth = false },
                    )
                } else if (showTasteOnboarding && authedUser != null) {
                    TasteOnboardingScreen(
                        onboardingApi = container.onboardingApi,
                        apiBaseUrl = BuildConfig.API_BASE_URL,
                        onFinished = {
                            showTasteOnboarding = false
                            activeTab = MainTab.HOME
                        },
                    )
                } else {
                    val ambientTint = remember { ir.muse.app.core.designsystem.timeOfDayAmbientTint() }
                    val primaryAccent = MaterialTheme.colorScheme.primary
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        ambientTint,
                                        CanvasObsidian,
                                        CanvasObsidian,
                                    ),
                                ),
                            )
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        primaryAccent.copy(alpha = 0.08f),
                                        Color.Transparent,
                                    ),
                                    radius = 900f,
                                ),
                            ),
                    ) {
                        availableUpdate?.let { update ->
                            LaunchedEffect(update.versionTag) {
                                updateError = null
                                updateDownloadedBytes = 0L
                                updateTotalBytes = update.expectedSizeBytes
                                downloadedApkFile = AppUpdater.findReadyCachedApk(context, update)
                            }
                            androidx.compose.material3.AlertDialog(
                                onDismissRequest = { if (updateProgress == null) availableUpdate = null },
                                containerColor = Surface2,
                                title = {
                                    Text(
                                        text = "نسخه جدید میوز (${update.versionTag})",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold,
                                    )
                                },
                                text = {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text(
                                            text = "نسخه ${update.versionTag} آماده نصب است (نسخه فعلی: v${BuildConfig.VERSION_NAME}).",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary,
                                        )
                                        updateProgress?.let { progress ->
                                            val knownTotal = updateTotalBytes
                                            val smoothProgress by androidx.compose.animation.core.animateFloatAsState(
                                                targetValue = progress.coerceIn(0f, 1f),
                                                animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
                                                label = "updateSmoothProgress",
                                            )
                                            val pct = (progress * 100).toInt().coerceIn(0, 100)
                                            if (knownTotal > 0L) {
                                                LinearProgressIndicator(
                                                    progress = { smoothProgress },
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(6.dp)
                                                        .clip(RoundedCornerShape(50)),
                                                    color = Turquoise,
                                                    trackColor = Surface1,
                                                )
                                            } else {
                                                LinearProgressIndicator(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(6.dp)
                                                        .clip(RoundedCornerShape(50)),
                                                    color = Turquoise,
                                                    trackColor = Surface1,
                                                )
                                            }
                                            val speedText = if (updateSpeedBytesPerSec > 10_000L) {
                                                val mbps = String.format(java.util.Locale.US, "%.1f", updateSpeedBytesPerSec / (1024.0 * 1024.0))
                                                " • $mbps MB/s"
                                            } else ""
                                            val sizeText = if (knownTotal > 0L) {
                                                val dlMb = String.format(java.util.Locale.US, "%.1f", updateDownloadedBytes / (1024.0 * 1024.0))
                                                val totMb = String.format(java.util.Locale.US, "%.1f", knownTotal / (1024.0 * 1024.0))
                                                " ($pct٪ • $dlMb / $totMb MB$speedText)"
                                            } else if (updateDownloadedBytes > 0L) {
                                                val dlMb = String.format(java.util.Locale.US, "%.1f", updateDownloadedBytes / (1024.0 * 1024.0))
                                                " ($dlMb MB$speedText)"
                                            } else {
                                                ""
                                            }
                                            Text(
                                                text = if (knownTotal > 0L && pct >= 100) {
                                                    "دانلود کامل شد! در حال آماده‌سازی نصب..."
                                                } else {
                                                    "در حال دریافت فایل به‌روزرسانی$sizeText..."
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Turquoise,
                                            )
                                        }
                                        if (updateProgress == null && downloadedApkFile?.exists() == true && updateError == null) {
                                            Text(
                                                text = "فایل نسخه جدید آماده است. برای نصب روی دکمه زیر بزنید (بدون نیاز به دانلود مجدد).",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Turquoise,
                                            )
                                        }
                                        updateError?.let { err ->
                                            Text(
                                                text = err,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (downloadedApkFile?.exists() == true) Color(0xFFFBBF24) else Color(0xFFF87171),
                                            )
                                        }
                                    }
                                },
                                confirmButton = {
                                    val cachedReady = downloadedApkFile?.takeIf { it.exists() }
                                    androidx.compose.material3.TextButton(
                                        enabled = updateProgress == null,
                                        onClick = {
                                            updateError = null
                                            // Already downloaded -> launch installer immediately without re-downloading
                                            if (cachedReady != null) {
                                                val launched = AppUpdater.installApk(context, cachedReady)
                                                if (launched) {
                                                    downloadedApkFile = null
                                                    availableUpdate = null
                                                } else {
                                                    updateError = "مجوز نصب از منابع ناشناس فعال نیست. لطفاً مجوز را روشن کنید و دوباره «نصب نسخه جدید» را بزنید (فایل دوباره دانلود نمی‌شود)."
                                                }
                                                return@TextButton
                                            }
                                            updateProgress = 0f
                                            updateDownloadedBytes = 0L
                                            updateTotalBytes = update.expectedSizeBytes
                                            updateSpeedBytesPerSec = 0L
                                            downloadJob?.cancel()
                                            downloadJob = appScope.launch {
                                                var lastBytes = 0L
                                                var lastSpeedTs = System.currentTimeMillis()
                                                runCatching {
                                                    val apk = AppUpdater.downloadApk(
                                                        context = context,
                                                        update = update,
                                                        onProgress = { p -> updateProgress = p },
                                                        onBytesProgress = { dl, tot ->
                                                            updateDownloadedBytes = dl
                                                            updateTotalBytes = tot
                                                            val now = System.currentTimeMillis()
                                                            val dt = now - lastSpeedTs
                                                            if (dt >= 400L && dl >= lastBytes) {
                                                                updateSpeedBytesPerSec = ((dl - lastBytes) * 1000L) / dt
                                                                lastBytes = dl
                                                                lastSpeedTs = now
                                                            }
                                                        },
                                                    )
                                                    downloadedApkFile = apk
                                                    val launched = AppUpdater.installApk(context, apk)
                                                    updateProgress = null
                                                    updateSpeedBytesPerSec = 0L
                                                    if (launched) {
                                                        downloadedApkFile = null
                                                        availableUpdate = null
                                                    } else {
                                                        updateError = "فایل دانلود شد! لطفاً مجوز نصب از منابع ناشناس را فعال کنید و پس از بازگشت روی «نصب نسخه جدید» بزنید (بدون نیاز به دانلود مجدد)."
                                                    }
                                                }.onFailure {
                                                    updateProgress = null
                                                    updateSpeedBytesPerSec = 0L
                                                    updateError = it.message ?: "خطا در دانلود نسخه جدید. لطفاً اتصال اینترنت را بررسی کنید."
                                                }
                                            }
                                        },
                                    ) {
                                        Text(
                                            text = when {
                                                updateProgress != null -> "در حال دانلود..."
                                                cachedReady != null -> "نصب نسخه جدید"
                                                else -> "دانلود و نصب"
                                            },
                                            color = Turquoise,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                },
                                dismissButton = {
                                    if (updateProgress == null) {
                                        androidx.compose.material3.TextButton(
                                            onClick = {
                                                downloadedApkFile = null
                                                availableUpdate = null
                                            },
                                        ) {
                                            Text("بعداً", color = TextSecondary)
                                        }
                                    }
                                },
                            )
                        }
                        if (showTour) {
                            WelcomeTourDialog(
                                hasTrackControlsAccess = hasTrackControlsAccess,
                                onRequestTrackControlsAccess = onRequestTrackControlsAccess,
                                hasOverlayAccess = hasOverlayAccess,
                                onRequestOverlayAccess = onRequestOverlayAccess,
                                userDisplayName = authedUser?.displayName?.ifBlank { authedUser.username },
                                onFinish = {
                                    showTour = false
                                    appScope.launch { container.userPreferences.setHasSeenTour(true) }
                                },
                            )
                        }
                        val isAdmin = authedUser != null && (
                            authedUser.role.equals("admin", ignoreCase = true) ||
                                authedUser.role.equals("superadmin", ignoreCase = true)
                            )
                        if (showParty && isAdmin) {
                            AdminPartyScreen(
                                partyApi = container.partyApi,
                                playbackController = container.playbackController,
                                onBack = { showParty = false },
                            )
                        } else if (showProfile && authedUser != null) {
                            ProfileScreen(
                                user = authedUser,
                                authRepository = container.authRepository,
                                onBack = { showProfile = false },
                                onLoggedOut = {
                                    showProfile = false
                                    showParty = false
                                },
                                musicRepository = container.musicRepository,
                                onOpenPlaylist = { playlistId ->
                                    showProfile = false
                                    pushDetail(DetailTarget.Playlist(playlistId))
                                },
                                onOpenFavorites = {
                                    showProfile = false
                                    pushDetail(DetailTarget.Favorites)
                                },
                                onPlayTrack = { track, queue ->
                                    container.playbackController.playTrack(track, queue)
                                },
                                userPreferences = container.userPreferences,
                                onClearAudioCache = { container.clearAudioCache() },
                                onCheckForUpdate = {
                                    val found = AppUpdater.checkForUpdate()
                                    if (found != null) {
                                        availableUpdate = found
                                        showProfile = false
                                    }
                                    found != null
                                },
                                onOpenParty = if (isAdmin) {
                                    {
                                        showProfile = false
                                        showParty = true
                                    }
                                } else {
                                    null
                                },
                            )
                        } else {
                            Box(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                                val navHaptics = LocalHapticFeedback.current
                                val tabStateHolder = rememberSaveableStateHolder()
                                val detail = activeDetail
                                AnimatedContent(
                                    targetState = detail to activeTab,
                                    transitionSpec = {
                                        val isDetailPush = targetState.first != null && initialState.first == null
                                        val isDetailPop = targetState.first == null && initialState.first != null
                                        when {
                                            isDetailPush -> (slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { it / 6 } + fadeIn(tween(200))) togetherWith
                                                (slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { -it / 10 } + fadeOut(tween(140)))
                                            isDetailPop -> (slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 10 } + fadeIn(tween(180))) togetherWith
                                                (slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { it / 6 } + fadeOut(tween(140)))
                                            else -> fadeIn(tween(190, easing = FastOutSlowInEasing)) togetherWith
                                                fadeOut(tween(140, easing = FastOutSlowInEasing))
                                        }
                                    },
                                    label = "main_nav_transition",
                                ) { (targetDetail, targetTab) ->
                                if (targetDetail != null) {
                                    DetailScreen(
                                        target = targetDetail,
                                        musicRepository = container.musicRepository,
                                        currentTrackId = currentTrackId,
                                        onBack = popDetail,
                                        onPlayTrack = { track, queue -> container.playbackController.playTrack(track, queue) },
                                        isGuest = isGuest,
                                        onPlayNext = { container.playbackController.playNext(it) },
                                        onAddToQueue = { container.playbackController.addToQueue(it) },
                                        onStartRadio = { container.playbackController.startTrackRadio(it) },
                                        onOpenArtist = { pushDetail(DetailTarget.Artist(it)) },
                                        onOpenAlbum = { pushDetail(DetailTarget.Album(it)) },
                                        onOpenTrack = { pushDetail(DetailTarget.Track(it.id, it)) },
                                    )
                                } else {
                                    tabStateHolder.SaveableStateProvider(key = targetTab.name) {
                                    when (targetTab) {
                                        MainTab.HOME -> HomeScreen(
                                            musicRepository = container.musicRepository,
                                            currentTrackId = currentTrackId,
                                            onPlayTrack = { track, queue -> container.playbackController.playTrack(track, queue) },
                                            onOpenProfile = {
                                                if (isGuest) showAuth = true else showProfile = true
                                            },
                                            isGuest = isGuest,
                                            userAvatarUrl = authedUser?.avatarUrl,
                                            userDisplayName = authedUser?.displayName?.ifBlank { authedUser.username },
                                            currentUserId = authedUser?.id,
                                            onSignInClick = { showAuth = true },
                                            onSeeMoreNewReleases = { pushDetail(DetailTarget.NewReleases) },
                                            onSeeMorePopular = { pushDetail(DetailTarget.Popular) },
                                            onPlayNext = { container.playbackController.playNext(it) },
                                            onAddToQueue = { container.playbackController.addToQueue(it) },
                                            notificationApi = if (!isGuest) container.notificationApi else null,
                                            onStartRadio = { container.playbackController.startTrackRadio(it) },
                                            onOpenArtist = { pushDetail(DetailTarget.Artist(it)) },
                                            onOpenAlbum = { pushDetail(DetailTarget.Album(it)) },
                                            onOpenPlaylist = { pushDetail(DetailTarget.Playlist(it)) },
                                            onOpenTrack = { pushDetail(DetailTarget.Track(it)) },
                                            isOnline = isOnline,
                                        )
                                        MainTab.SEARCH -> SearchScreen(
                                            musicRepository = container.musicRepository,
                                            currentTrackId = currentTrackId,
                                            onPlayTrack = { track, queue -> container.playbackController.playTrack(track, queue) },
                                            onOpenArtist = { pushDetail(DetailTarget.Artist(it)) },
                                            onOpenAlbum = { pushDetail(DetailTarget.Album(it)) },
                                            onOpenPlaylist = { pushDetail(DetailTarget.Playlist(it)) },
                                            userPreferences = container.userPreferences,
                                            isGuest = isGuest,
                                            onPlayNext = { container.playbackController.playNext(it) },
                                            onAddToQueue = { container.playbackController.addToQueue(it) },
                                            onStartRadio = { container.playbackController.startTrackRadio(it) },
                                            isOnline = isOnline,
                                        )
                                        MainTab.LIBRARY -> LibraryScreen(
                                            musicRepository = container.musicRepository,
                                            currentTrackId = currentTrackId,
                                            onPlayTrack = { track, queue -> container.playbackController.playTrack(track, queue) },
                                            isGuest = isGuest,
                                            onSignInClick = { showAuth = true },
                                            onOpenPlaylist = { pushDetail(DetailTarget.Playlist(it)) },
                                            onOpenArtist = { pushDetail(DetailTarget.Artist(it)) },
                                            onOpenFavorites = { pushDetail(DetailTarget.Favorites) },
                                            onPlayNext = { container.playbackController.playNext(it) },
                                            onAddToQueue = { container.playbackController.addToQueue(it) },
                                            onStartRadio = { container.playbackController.startTrackRadio(it) },
                                            onOpenAlbum = { pushDetail(DetailTarget.Album(it)) },
                                            onOpenTrack = { pushDetail(DetailTarget.Track(it.id, it)) },
                                            isOnline = isOnline,
                                            offlineCacheLimitMb = offlineCacheLimitMb,
                                            onChangeOfflineCacheLimitMb = { newLimitMb ->
                                                appScope.launch {
                                                    container.userPreferences.setOfflineCacheLimitMb(newLimitMb)
                                                    container.applyOfflineCacheLimitMb(newLimitMb)
                                                }
                                            },
                                            onClearAllOffline = {
                                                appScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                                    container.clearAudioCache()
                                                    container.musicRepository.refreshOfflineTracks()
                                                }
                                            },
                                        )
                                    }
                                    }
                                }
                                }

                                Column(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .navigationBarsPadding(),
                                ) {
                                    AnimatedVisibility(
                                        visible = !isOnline,
                                        enter = fadeIn(tween(180)),
                                        exit = fadeOut(tween(160)),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color(0xFF451A03))
                                                .padding(horizontal = 12.dp, vertical = 6.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = "آفلاین — در حال استفاده از فایل‌های ذخیره‌شده",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFFFCD34D),
                                            )
                                        }
                                    }

                                    AnimatedVisibility(
                                        visible = hasTrack,
                                        enter = slideInVertically(tween(220, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(180)),
                                        exit = slideOutVertically(tween(180, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(150)),
                                    ) {
                                        val miniState by container.playbackController.state.collectAsState()
                                        val likedIds by container.musicRepository.likedTrackIds.collectAsState()
                                        val miniLiked = miniState.currentTrack?.id?.let { likedIds.contains(it) } ?: false
                                        MiniPlayerBar(
                                            state = miniState,
                                            isLiked = miniLiked,
                                            onTogglePlay = { container.playbackController.togglePlayPause() },
                                            onNext = { container.playbackController.skipNext() },
                                            onPrevious = { container.playbackController.skipPrevious() },
                                            onExpand = { showPlayer = true },
                                            onToggleLike = if (!isGuest) {
                                                {
                                                    miniState.currentTrack?.let { t ->
                                                        appScope.launch { container.musicRepository.toggleLikeTrack(t) }
                                                    }
                                                }
                                            } else null,
                                        )
                                    }

                                    // Floating pill bottom dock matching mobile web design
                                    val dockTabs = listOf(
                                        Triple(MainTab.HOME, "خانه", Icons.Rounded.Home),
                                        Triple(MainTab.SEARCH, "جستجو", Icons.Rounded.Search),
                                        Triple(MainTab.LIBRARY, "کتابخانه", Icons.AutoMirrored.Rounded.QueueMusic),
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 6.dp)
                                            .shadow(
                                                elevation = 16.dp,
                                                shape = RoundedCornerShape(32.dp),
                                                ambientColor = Color.Black.copy(alpha = 0.55f),
                                                spotColor = Color.Black.copy(alpha = 0.55f),
                                            )
                                            .clip(RoundedCornerShape(32.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f))
                                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(32.dp))
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        dockTabs.forEach { (tab, label, icon) ->
                                            val selected = activeTab == tab && activeDetail == null
                                            val pillBg by animateColorAsState(
                                                targetValue = if (selected) {
                                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                                } else {
                                                    Color.Transparent
                                                },
                                                animationSpec = tween(220, easing = FastOutSlowInEasing),
                                                label = "dock_pill_bg",
                                            )
                                            val contentTint by animateColorAsState(
                                                targetValue = if (selected) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                animationSpec = tween(200),
                                                label = "dock_content_tint",
                                            )
                                            val iconScale by animateFloatAsState(
                                                targetValue = if (selected) 1.08f else 1f,
                                                animationSpec = spring(
                                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                                    stiffness = Spring.StiffnessMedium,
                                                ),
                                                label = "dock_icon_scale",
                                            )
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(26.dp))
                                                    .background(pillBg)
                                                    .clickable(
                                                        interactionSource = remember { MutableInteractionSource() },
                                                        indication = null,
                                                    ) {
                                                        if (!selected) MuseHaptics.tick(navHaptics)
                                                        detailStack = emptyList()
                                                        activeTab = tab
                                                    }
                                                    .padding(vertical = 8.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Icon(
                                                    imageVector = icon,
                                                    contentDescription = label,
                                                    tint = contentTint,
                                                    modifier = Modifier
                                                        .size(22.dp)
                                                        .graphicsLayer {
                                                            scaleX = iconScale
                                                            scaleY = iconScale
                                                        },
                                                )
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                    color = contentTint,
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = showPlayer && hasTrack,
                            enter = slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 2 } + fadeIn(tween(200)),
                            exit = slideOutVertically(tween(210, easing = FastOutSlowInEasing)) { it / 2 } + fadeOut(tween(160)),
                        ) {
                            val fullState by container.playbackController.state.collectAsState()
                            FullscreenPlayerScreen(
                                state = fullState,
                                controller = container.playbackController,
                                musicRepository = container.musicRepository,
                                onDismiss = { showPlayer = false },
                                isGuest = isGuest,
                                deviceSyncManager = container.deviceSyncManager,
                                onOpenArtist = { id -> pushDetail(DetailTarget.Artist(id)) },
                                onOpenAlbum = { id -> pushDetail(DetailTarget.Album(id)) },
                            )
                        }
                    }
                }
            }
        }
    }
}
