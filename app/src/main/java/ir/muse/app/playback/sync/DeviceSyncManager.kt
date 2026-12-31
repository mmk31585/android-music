package ir.muse.app.playback.sync

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.util.Log
import ir.muse.app.core.network.ApiEnvelope
import ir.muse.app.data.music.MusicRepository
import ir.muse.app.domain.model.PlaybackState
import ir.muse.app.domain.model.RepeatMode
import ir.muse.app.domain.model.ShuffleMode
import ir.muse.app.domain.model.Track
import ir.muse.app.playback.controller.PlaybackController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query
import java.util.UUID

/**
 * Backend contract (`backend/internal/modules/realtime/dto.go`):
 * `deviceType` is validated with `oneof=phone tablet web desktop tv speaker`.
 * Sending `"android"` returns HTTP 422, so Android devices register as `"phone"` or `"tablet"`.
 */
@Serializable
data class DeviceRegisterBody(
    val deviceId: String = "",
    val deviceName: String = "",
    val deviceType: String = "",
)

@Serializable
data class ConnectedDeviceDto(
    val id: String = "",
    val deviceId: String = "",
    val deviceName: String? = null,
    val deviceType: String = "web",
    val online: Boolean = false,
    val lastSeenAt: String? = null,
    val revokedAt: String? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)

@Serializable
data class DevicesListDto(
    val devices: List<ConnectedDeviceDto> = emptyList(),
    val total: Int = 0,
)

@Serializable
data class RevokeDeviceBody(
    val deviceId: String = "",
)

@Serializable
data class RevokeAllDevicesDto(
    val revoked: Int = 0,
)

@Serializable
data class RelayCommandDto(
    val command: String = "",
    val targetDeviceId: String = "",
    val sourceDeviceId: String? = null,
    val transferId: String? = null,
    val payload: JsonObject? = null,
    val createdAt: Long = 0L,
)

@Serializable
data class TicketResponseDto(
    val ticket: String = "",
    val expiresIn: Long = 0L,
)

@Serializable
data class RemotePlaybackStateDto(
    val activeDeviceId: String = "",
    val trackId: String = "",
    val title: String = "",
    val artist: String = "",
    val coverUrl: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffle: Boolean = false,
    val shuffleMode: String? = null,
    val repeatMode: String? = null,
    val volume: Float? = null,
    val queueTrackIds: List<String> = emptyList(),
    val updatedAt: Long = 0L,
)

enum class DeviceIconKind {
    PHONE,
    TABLET,
    LAPTOP,
    DESKTOP,
    WEB,
    TV,
    SPEAKER,
}

data class ConnectedDeviceItem(
    val id: String,
    val deviceId: String,
    val displayName: String,
    val rawDeviceName: String?,
    val deviceType: String,
    val typeLabelFa: String,
    val iconKind: DeviceIconKind,
    val online: Boolean,
    val isCurrent: Boolean,
    val isActivePlayback: Boolean,
    val lastSeenAt: String?,
    val currentTrackSubtitle: String?,
    val isPlayingRemote: Boolean,
    val hasCustomAlias: Boolean,
)

fun resolveDeviceType(isTablet: Boolean): String = if (isTablet) "tablet" else "phone"

fun resolveFriendlyDeviceName(
    manufacturer: String?,
    model: String?,
    customName: String? = null,
): String {
    val custom = customName?.trim()?.takeIf { it.isNotEmpty() }
    if (custom != null) return custom.take(100)
    val mfg = manufacturer?.trim().orEmpty()
    val mdl = model?.trim().orEmpty()
    val combined = when {
        mdl.isBlank() && mfg.isBlank() -> "Phone"
        mdl.isBlank() -> mfg
        mfg.isBlank() -> mdl
        mdl.startsWith(mfg, ignoreCase = true) -> mdl
        else -> "$mfg $mdl"
    }
    return "MUSE Android ($combined)".take(100)
}

fun normalizeRemoteCommand(raw: String): String {
    val normalized = raw.trim().uppercase()
    return when (normalized) {
        "PREV" -> "PREVIOUS"
        "VOLUME" -> "SET_VOLUME"
        "TOGGLE_PLAY", "PLAY_PAUSE" -> "PLAY_PAUSE"
        else -> normalized
    }
}

fun mapDeviceIconKind(deviceType: String, deviceName: String?): DeviceIconKind {
    val type = deviceType.trim().lowercase()
    val name = deviceName.orEmpty().lowercase()
    return when (type) {
        "phone", "mobile", "android", "ios" -> DeviceIconKind.PHONE
        "tablet", "ipad" -> DeviceIconKind.TABLET
        "tv" -> DeviceIconKind.TV
        "speaker" -> DeviceIconKind.SPEAKER
        "desktop" -> if (name.contains("macbook") || name.contains("laptop") || name.contains("notebook")) {
            DeviceIconKind.LAPTOP
        } else {
            DeviceIconKind.DESKTOP
        }
        "web" -> when {
            name.contains("laptop") || name.contains("macbook") -> DeviceIconKind.LAPTOP
            name.contains("android") || name.contains("iphone") || name.contains("موبایل") -> DeviceIconKind.PHONE
            name.contains("ipad") || name.contains("تبلت") -> DeviceIconKind.TABLET
            name.contains("desktop") || name.contains("دسکتاپ") -> DeviceIconKind.DESKTOP
            else -> DeviceIconKind.WEB
        }
        else -> DeviceIconKind.WEB
    }
}

fun deviceTypeLabelFa(deviceType: String, iconKind: DeviceIconKind = mapDeviceIconKind(deviceType, null)): String =
    when (iconKind) {
        DeviceIconKind.PHONE -> "موبایل"
        DeviceIconKind.TABLET -> "تبلت"
        DeviceIconKind.LAPTOP -> "لپ‌تاپ"
        DeviceIconKind.DESKTOP -> "دسکتاپ"
        DeviceIconKind.WEB -> "مرورگر وب"
        DeviceIconKind.TV -> "تلویزیون"
        DeviceIconKind.SPEAKER -> "اسپیکر"
    }

private fun JsonElement?.asPrimitiveOrNull(): JsonPrimitive? =
    this as? JsonPrimitive

private fun JsonElement?.asStringOrNull(): String? {
    val prim = asPrimitiveOrNull() ?: return null
    if (prim is JsonNull) return null
    return prim.contentOrNull
}

private fun JsonElement?.asLongOrNull(): Long? {
    val prim = asPrimitiveOrNull() ?: return null
    if (prim is JsonNull) return null
    return prim.longOrNull
}

private fun JsonElement?.asFloatOrNull(): Float? {
    val prim = asPrimitiveOrNull() ?: return null
    if (prim is JsonNull) return null
    return prim.floatOrNull
}

private fun JsonElement?.asBooleanOrNull(): Boolean? {
    val prim = asPrimitiveOrNull() ?: return null
    if (prim is JsonNull) return null
    return prim.booleanOrNull
}

fun extractRemotePlaybackState(payload: JsonObject): RemotePlaybackStateDto? {
    val trackId = payload["trackId"].asStringOrNull().orEmpty().trim()
    val activeDeviceId = payload["activeDeviceId"].asStringOrNull().orEmpty().trim()
    if (trackId.isEmpty() && activeDeviceId.isEmpty()) return null
    val posMs = payload["positionMs"].asLongOrNull()
        ?: payload["positionSeconds"].asLongOrNull()?.times(1000L)
        ?: 0L
    val queueIds = (payload["queueTrackIds"] as? JsonArray)
        ?.mapNotNull { it.asStringOrNull()?.trim()?.takeIf(String::isNotEmpty) }
        .orEmpty()
    val volume = payload["volume"].asFloatOrNull()?.coerceIn(0f, 1f)
    return RemotePlaybackStateDto(
        activeDeviceId = activeDeviceId,
        trackId = trackId,
        title = payload["title"].asStringOrNull().orEmpty(),
        artist = payload["artist"].asStringOrNull().orEmpty(),
        coverUrl = payload["coverUrl"].asStringOrNull(),
        isPlaying = payload["isPlaying"].asBooleanOrNull() ?: false,
        positionMs = posMs.coerceAtLeast(0L),
        durationMs = payload["durationMs"].asLongOrNull()?.coerceAtLeast(0L) ?: 0L,
        shuffle = payload["shuffle"].asBooleanOrNull() ?: false,
        shuffleMode = payload["shuffleMode"].asStringOrNull(),
        repeatMode = payload["repeatMode"].asStringOrNull(),
        volume = volume,
        queueTrackIds = queueIds,
        updatedAt = payload["updatedAt"].asLongOrNull() ?: 0L,
    )
}

private fun formatNowPlayingSubtitle(title: String, artist: String): String? {
    val t = title.trim()
    val a = artist.trim()
    return when {
        t.isNotEmpty() && a.isNotEmpty() -> "$t — $a"
        t.isNotEmpty() -> t
        a.isNotEmpty() -> a
        else -> null
    }
}

fun mapConnectedDevices(
    rawList: List<ConnectedDeviceDto>,
    localDeviceId: String,
    sessionDeviceId: String?,
    localDeviceName: String,
    localDeviceType: String,
    remoteState: RemotePlaybackStateDto?,
    localState: PlaybackState?,
    aliases: Map<String, String> = emptyMap(),
): List<ConnectedDeviceItem> {
    fun matchesLocal(id: String?): Boolean {
        if (id.isNullOrBlank()) return false
        return id == localDeviceId || (!sessionDeviceId.isNullOrBlank() && id == sessionDeviceId)
    }

    val activeRemoteId = remoteState?.activeDeviceId?.takeIf { it.isNotBlank() }
    val remoteSubtitle = remoteState?.let { formatNowPlayingSubtitle(it.title, it.artist) }
    val localSubtitle = localState?.currentTrack?.let { formatNowPlayingSubtitle(it.title, it.artistName) }

    val mapped = rawList
        .filter { it.revokedAt.isNullOrBlank() && it.deviceId.isNotBlank() }
        .map { dto ->
            val isCurrent = matchesLocal(dto.deviceId)
            val alias = aliases[dto.deviceId]?.trim()?.takeIf { it.isNotEmpty() }
            val fallbackName = dto.deviceName?.trim()?.takeIf { it.isNotEmpty() }
            val iconKind = mapDeviceIconKind(dto.deviceType, fallbackName ?: alias)
            val typeLabel = deviceTypeLabelFa(dto.deviceType, iconKind)
            val displayName = when {
                alias != null -> alias
                fallbackName != null -> fallbackName
                isCurrent -> localDeviceName
                else -> typeLabel
            }
            val isActivePlayback = when {
                isCurrent -> localState?.currentTrack != null && (localState.isPlaying || activeRemoteId == null || matchesLocal(activeRemoteId))
                else -> activeRemoteId != null && activeRemoteId == dto.deviceId
            }
            val subtitle = when {
                isCurrent && localSubtitle != null -> localSubtitle
                !isCurrent && activeRemoteId == dto.deviceId && remoteSubtitle != null -> remoteSubtitle
                else -> null
            }
            ConnectedDeviceItem(
                id = dto.id.ifBlank { dto.deviceId },
                deviceId = dto.deviceId,
                displayName = displayName,
                rawDeviceName = fallbackName,
                deviceType = dto.deviceType.ifBlank { "web" },
                typeLabelFa = typeLabel,
                iconKind = iconKind,
                online = if (isCurrent) true else dto.online,
                isCurrent = isCurrent,
                isActivePlayback = isActivePlayback,
                lastSeenAt = dto.lastSeenAt,
                currentTrackSubtitle = subtitle,
                isPlayingRemote = if (isCurrent) localState?.isPlaying == true else (activeRemoteId == dto.deviceId && remoteState?.isPlaying == true),
                hasCustomAlias = alias != null,
            )
        }
        .toMutableList()

    if (mapped.none { it.isCurrent } && localDeviceId.isNotBlank()) {
        val iconKind = mapDeviceIconKind(localDeviceType, localDeviceName)
        mapped.add(
            0,
            ConnectedDeviceItem(
                id = localDeviceId,
                deviceId = localDeviceId,
                displayName = aliases[localDeviceId]?.takeIf { it.isNotBlank() } ?: localDeviceName,
                rawDeviceName = localDeviceName,
                deviceType = localDeviceType,
                typeLabelFa = deviceTypeLabelFa(localDeviceType, iconKind),
                iconKind = iconKind,
                online = true,
                isCurrent = true,
                isActivePlayback = localState?.currentTrack != null && (localState.isPlaying || activeRemoteId == null || matchesLocal(activeRemoteId)),
                lastSeenAt = null,
                currentTrackSubtitle = localSubtitle,
                isPlayingRemote = localState?.isPlaying == true,
                hasCustomAlias = !aliases[localDeviceId].isNullOrBlank(),
            ),
        )
    }

    return mapped.sortedWith(
        compareByDescending<ConnectedDeviceItem> { it.isCurrent }
            .thenByDescending { it.isActivePlayback }
            .thenByDescending { it.online }
            .thenBy { it.displayName.lowercase() },
    )
}

interface DeviceRealtimeApi {
    @POST("devices")
    suspend fun registerDevice(@Body body: DeviceRegisterBody): ApiEnvelope<ConnectedDeviceDto>

    @GET("devices")
    suspend fun listDevices(): ApiEnvelope<DevicesListDto>

    @POST("devices/revoke")
    suspend fun revokeDevice(@Body body: RevokeDeviceBody): ApiEnvelope<JsonObject>

    @POST("devices/revoke-all")
    suspend fun revokeAllDevices(): ApiEnvelope<RevokeAllDevicesDto>

    @POST("devices/state")
    suspend fun postPlaybackState(@Body body: JsonObject): ApiEnvelope<JsonObject>

    @GET("devices/state")
    suspend fun getPlaybackState(): ApiEnvelope<RemotePlaybackStateDto>

    @POST("devices/commands")
    suspend fun sendCommand(@Body body: JsonObject): ApiEnvelope<JsonObject>

    @GET("devices/commands")
    suspend fun pollCommands(@Query("deviceId") deviceId: String): ApiEnvelope<List<RelayCommandDto>>

    @POST("realtime/ticket")
    suspend fun issueTicket(@Body body: JsonObject = buildJsonObject {}): ApiEnvelope<TicketResponseDto>
}

/**
 * Cross-device Connect & Transfer manager for Android.
 * Mirrors the Web frontend's `stores/device.ts` + `useDevicePlaybackSync.ts`
 * so Web & Android in the same account see and control each other live,
 * with REST polling fallback for serverless deployments (e.g. Vercel).
 */
class DeviceSyncManager(
    context: Context,
    private val api: DeviceRealtimeApi,
    private val apiBaseUrl: String,
    private val wsClient: OkHttpClient,
    private val json: Json,
    private val playbackController: PlaybackController,
    private val musicRepository: MusicRepository,
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val deviceId: String = prefs.getString(KEY_DEVICE_ID, null)?.takeIf { it.isNotBlank() } ?: run {
        val created = "android-${UUID.randomUUID().toString().take(12)}"
        prefs.edit().putString(KEY_DEVICE_ID, created).apply()
        created
    }
    private val deviceType: String = resolveDeviceType(
        isTablet = (context.resources.configuration.screenLayout and Configuration.SCREENLAYOUT_SIZE_MASK) >=
            Configuration.SCREENLAYOUT_SIZE_LARGE,
    )
    private var deviceName: String = resolveFriendlyDeviceName(
        manufacturer = Build.MANUFACTURER,
        model = Build.MODEL,
        customName = prefs.getString(KEY_CUSTOM_DEVICE_NAME, null),
    )

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e(TAG, "Unhandled error in DeviceSyncManager coroutine", throwable)
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
    private var active = false
    private var sessionDeviceId: String? = null
    private var ws: WebSocket? = null
    private val wsConnected = MutableStateFlow(false)
    val isWsConnected: StateFlow<Boolean> = wsConnected.asStateFlow()

    private var connectJob: Job? = null
    private var heartbeatJob: Job? = null
    private var stateBroadcastJob: Job? = null
    private var restPollJob: Job? = null
    private var deviceRefreshJob: Job? = null
    private var messageClearJob: Job? = null
    @Volatile private var lastDeviceListFailureAtMs = 0L
    @Volatile private var deviceListBackoffMs = 0L
    @Volatile private var lastCommandAtMs = 0L

    private var rawDevices: List<ConnectedDeviceDto> = emptyList()
    private val deviceAliases: MutableMap<String, String> = loadAliases()

    private val _devices = MutableStateFlow<List<ConnectedDeviceItem>>(emptyList())
    val devices: StateFlow<List<ConnectedDeviceItem>> = _devices.asStateFlow()

    private val _remotePlaybackState = MutableStateFlow<RemotePlaybackStateDto?>(null)
    val remotePlaybackState: StateFlow<RemotePlaybackStateDto?> = _remotePlaybackState.asStateFlow()

    private val _isLoadingDevices = MutableStateFlow(false)
    val isLoadingDevices: StateFlow<Boolean> = _isLoadingDevices.asStateFlow()

    private val _devicesError = MutableStateFlow<String?>(null)
    val devicesError: StateFlow<String?> = _devicesError.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _busyDeviceIds = MutableStateFlow<Set<String>>(emptySet())
    val busyDeviceIds: StateFlow<Set<String>> = _busyDeviceIds.asStateFlow()

    init {
        musicRepository.onLikeChanged = { trackId, liked ->
            broadcastLikeUpdated(trackId, liked)
        }
        rebuildDevicesList()
    }

    private fun loadAliases(): MutableMap<String, String> {
        val raw = prefs.getString(KEY_DEVICE_ALIASES, null) ?: return mutableMapOf()
        return runCatching {
            json.decodeFromString(MapSerializer(String.serializer(), String.serializer()), raw).toMutableMap()
        }.getOrDefault(mutableMapOf())
    }

    private fun persistAliases() {
        runCatching {
            val encoded = json.encodeToString(
                MapSerializer(String.serializer(), String.serializer()),
                deviceAliases.toMap(),
            )
            prefs.edit().putString(KEY_DEVICE_ALIASES, encoded).apply()
        }
    }

    private fun showTransientMessage(msg: String) {
        _actionMessage.value = msg
        messageClearJob?.cancel()
        messageClearJob = scope.launch {
            delay(3_200L)
            if (_actionMessage.value == msg) {
                _actionMessage.value = null
            }
        }
    }

    fun clearActionMessage() {
        messageClearJob?.cancel()
        _actionMessage.value = null
    }

    private fun rebuildDevicesList() {
        _devices.value = mapConnectedDevices(
            rawList = rawDevices,
            localDeviceId = deviceId,
            sessionDeviceId = sessionDeviceId,
            localDeviceName = deviceName,
            localDeviceType = deviceType,
            remoteState = _remotePlaybackState.value,
            localState = playbackController.state.value,
            aliases = deviceAliases,
        )
    }

    fun refreshDevices(showLoading: Boolean = true) {
        scope.launch {
            refreshDevicesInternal(showLoading = showLoading)
        }
    }

    private suspend fun refreshDevicesInternal(showLoading: Boolean) {
        if (!showLoading && deviceListBackoffMs > 0L) {
            val elapsed = System.currentTimeMillis() - lastDeviceListFailureAtMs
            if (elapsed in 0L until deviceListBackoffMs) return
        }
        if (showLoading) _isLoadingDevices.value = true
        try {
            val stateResult = runCatching { api.getPlaybackState().data }
            if (stateResult.isSuccess) {
                val latestState = stateResult.getOrNull()
                if (latestState != null && (latestState.trackId.isNotBlank() || latestState.activeDeviceId.isNotBlank())) {
                    _remotePlaybackState.value = latestState
                }
            }
            val listResult = api.listDevices()
            if (!listResult.success && listResult.data == null) {
                _devicesError.value = listResult.message?.takeIf { it.isNotBlank() }
                    ?: "دریافت فهرست دستگاه‌ها ناموفق بود."
            } else {
                rawDevices = listResult.data?.devices.orEmpty()
                _devicesError.value = null
                deviceListBackoffMs = 0L
                lastDeviceListFailureAtMs = 0L
            }
            rebuildDevicesList()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            lastDeviceListFailureAtMs = System.currentTimeMillis()
            deviceListBackoffMs = if (deviceListBackoffMs <= 0L) 15_000L else (deviceListBackoffMs * 2).coerceAtMost(60_000L)
            Log.w(TAG, "listDevices failed (next retry in ${deviceListBackoffMs / 1000}s): ${e.message}")
            _devicesError.value = "دریافت فهرست دستگاه‌ها ناموفق بود. اتصال اینترنت را بررسی کنید."
            rebuildDevicesList()
        } finally {
            if (showLoading) _isLoadingDevices.value = false
        }
    }

    fun renameDevice(targetDeviceId: String, newName: String) {
        val cleaned = newName.trim().take(100)
        if (cleaned.isEmpty()) return
        val isCurrent = isForThisDevice(targetDeviceId)
        scope.launch {
            _busyDeviceIds.update { it + targetDeviceId }
            try {
                if (isCurrent) {
                    deviceName = cleaned
                    prefs.edit().putString(KEY_CUSTOM_DEVICE_NAME, cleaned).apply()
                    deviceAliases.remove(targetDeviceId)
                    persistAliases()
                    runCatching {
                        api.registerDevice(
                            DeviceRegisterBody(
                                deviceId = deviceId,
                                deviceName = deviceName,
                                deviceType = deviceType,
                            ),
                        )
                    }.onSuccess {
                        showTransientMessage("نام این دستگاه ذخیره و همگام شد.")
                    }.onFailure {
                        showTransientMessage("نام محلی ذخیره شد؛ همگام‌سازی با سرور انجام نشد.")
                    }
                    refreshDevicesInternal(showLoading = false)
                } else {
                    deviceAliases[targetDeviceId] = cleaned
                    persistAliases()
                    rebuildDevicesList()
                    showTransientMessage("نام نمایشی دستگاه در این گوشی ذخیره شد.")
                }
            } finally {
                _busyDeviceIds.update { it - targetDeviceId }
            }
        }
    }

    fun revokeDevice(targetDeviceId: String) {
        if (targetDeviceId.isBlank() || isForThisDevice(targetDeviceId)) return
        if (_busyDeviceIds.value.contains(targetDeviceId)) return
        scope.launch {
            _busyDeviceIds.update { it + targetDeviceId }
            try {
                val res = api.revokeDevice(RevokeDeviceBody(deviceId = targetDeviceId))
                if (res.success || res.data != null) {
                    rawDevices = rawDevices.filterNot { it.deviceId == targetDeviceId }
                    deviceAliases.remove(targetDeviceId)
                    persistAliases()
                    rebuildDevicesList()
                    showTransientMessage("دستگاه با موفقیت قطع شد.")
                    refreshDevicesInternal(showLoading = false)
                } else {
                    showTransientMessage(res.message ?: "قطع دستگاه ناموفق بود.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.w(TAG, "revokeDevice failed: ${e.message}")
                showTransientMessage("خطا در قطع دستگاه. دوباره تلاش کنید.")
            } finally {
                _busyDeviceIds.update { it - targetDeviceId }
            }
        }
    }

    fun revokeAllOtherDevices() {
        scope.launch {
            _isLoadingDevices.value = true
            try {
                val res = api.revokeAllDevices()
                val count = res.data?.revoked ?: 0
                rawDevices = rawDevices.filter { isForThisDevice(it.deviceId) }
                deviceAliases.keys.retainAll { isForThisDevice(it) }
                persistAliases()
                rebuildDevicesList()
                showTransientMessage(
                    if (count > 0) "$count دستگاه دیگر قطع شد." else "همه دستگاه‌های دیگر قطع شدند.",
                )
                refreshDevicesInternal(showLoading = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.w(TAG, "revokeAllDevices failed: ${e.message}")
                showTransientMessage("خطا در قطع دستگاه‌های دیگر.")
            } finally {
                _isLoadingDevices.value = false
            }
        }
    }

    /**
     * Pulls the currently active remote playback snapshot onto this Android device
     * and asks the remote device to pause so both don't play simultaneously.
     */
    fun transferPlaybackHere() {
        val snap = _remotePlaybackState.value
        val sourceRemoteId = snap?.activeDeviceId?.takeIf { it.isNotBlank() && !isForThisDevice(it) }
        if (snap == null || snap.trackId.isBlank()) {
            showTransientMessage("پخش فعالی روی دستگاه دیگر پیدا نشد.")
            return
        }
        scope.launch(Dispatchers.Main.immediate) {
            val snapObj = buildJsonObject {
                put("activeDeviceId", deviceId)
                put("trackId", snap.trackId)
                put("title", snap.title)
                put("artist", snap.artist)
                snap.coverUrl?.let { put("coverUrl", it) }
                put("positionMs", snap.positionMs)
                put("durationMs", snap.durationMs)
                put("isPlaying", true)
                put("shuffle", snap.shuffle)
                snap.shuffleMode?.let { put("shuffleMode", it) }
                snap.repeatMode?.let { put("repeatMode", it) }
                if (snap.queueTrackIds.isNotEmpty()) {
                    put("queueTrackIds", buildJsonArray {
                        snap.queueTrackIds.take(50).forEach { add(JsonPrimitive(it)) }
                    })
                }
            }
            handleTransfer(transferId = null, targetId = deviceId, sourceDeviceId = sourceRemoteId, snap = snapObj)
            if (sourceRemoteId != null) {
                sendRemoteCommandOrTransfer(sourceRemoteId, "PAUSE")
            }
            showTransientMessage("پخش به این دستگاه منتقل شد.")
        }
    }

    fun sendRemoteCommandOrTransfer(
        targetDeviceId: String,
        command: String = "TRANSFER",
        positionMs: Long? = null,
        volume: Float? = null,
    ) {
        if (targetDeviceId.isBlank()) return
        val normalizedCommand = normalizeRemoteCommand(command)
        val state = playbackController.state.value
        val track = state.currentTrack
        scope.launch {
            val snapshotPayload = buildJsonObject {
                put("activeDeviceId", deviceId)
                if (track != null) {
                    put("trackId", track.id)
                    put("title", track.title)
                    put("artist", track.artistName)
                    track.coverUrl?.let { put("coverUrl", it) }
                }
                put("positionMs", positionMs ?: state.positionMs)
                put("durationMs", state.durationMs)
                put("isPlaying", state.isPlaying)
                put("shuffle", state.shuffleMode != ShuffleMode.OFF)
                put("shuffleMode", shuffleModeToWire(state.shuffleMode))
                put("repeatMode", repeatModeToWire(state.repeatMode))
                if (volume != null) {
                    put("volume", volume.coerceIn(0f, 1f))
                }
                if (state.queue.isNotEmpty()) {
                    put("queueTrackIds", buildJsonArray {
                        state.queue.take(50).forEach { add(JsonPrimitive(it.id)) }
                    })
                }
            }
            val cmdPayload = buildJsonObject {
                put("command", normalizedCommand)
                put("sourceDeviceId", deviceId)
                put("targetDeviceId", targetDeviceId)
                if (positionMs != null) put("positionMs", positionMs.coerceAtLeast(0L))
                if (volume != null) put("volume", volume.coerceIn(0f, 1f))
            }

            var wsSent = false
            val socket = ws
            if (socket != null && wsConnected.value) {
                val frame = if (normalizedCommand == "TRANSFER") {
                    buildJsonObject {
                        put("type", "device.transfer")
                        put(
                            "payload",
                            buildJsonObject {
                                put("sourceDeviceId", deviceId)
                                put("targetDeviceId", targetDeviceId)
                                put("transferId", UUID.randomUUID().toString())
                                put("snapshot", snapshotPayload)
                            },
                        )
                    }
                } else {
                    buildJsonObject {
                        put("type", "playback.command")
                        put("payload", cmdPayload)
                    }
                }
                wsSent = socket.send(frame.toString())
            }

            // Always send via REST relay too so serverless deployments (Vercel) receive it reliably.
            val restResult = runCatching {
                api.sendCommand(
                    buildJsonObject {
                        put("command", normalizedCommand)
                        put("targetDeviceId", targetDeviceId)
                        put("sourceDeviceId", deviceId)
                        put("payload", if (normalizedCommand == "TRANSFER") snapshotPayload else cmdPayload)
                    },
                )
            }
            if (normalizedCommand == "TRANSFER") {
                if (wsSent || restResult.isSuccess) {
                    val targetName = _devices.value.firstOrNull { it.deviceId == targetDeviceId }?.displayName
                    showTransientMessage(
                        if (!targetName.isNullOrBlank()) "درخواست انتقال پخش به «$targetName» ارسال شد."
                        else "درخواست انتقال پخش ارسال شد.",
                    )
                } else {
                    showTransientMessage("ارسال درخواست انتقال پخش ناموفق بود.")
                }
            }
        }
    }

    fun start() {
        if (active) return
        active = true
        wsConnected.value = false
        connectJob = scope.launch {
            runCatching {
                api.registerDevice(
                    DeviceRegisterBody(
                        deviceId = deviceId,
                        deviceName = deviceName,
                        deviceType = deviceType,
                    ),
                )
            }.onFailure {
                Log.w(TAG, "registerDevice failed: ${it.message}")
            }
            refreshDevicesInternal(showLoading = false)
            connectLoop()
        }
        restPollJob = scope.launch {
            wsConnected.collectLatest { connected ->
                if (!connected) {
                    // Adaptive command-only poll loop: 650ms while playing or within 30s of the last
                    // command for instant remote feel, backing off to 4.5s when paused/idle.
                    while (active) {
                        pollRemoteCommands()
                        val isPlaying = playbackController.state.value.isPlaying
                        val recentCommand = (System.currentTimeMillis() - lastCommandAtMs) < COMMAND_ACTIVE_WINDOW_MS
                        val intervalMs = if (isPlaying || recentCommand) {
                            REST_POLL_ACTIVE_INTERVAL_MS
                        } else {
                            REST_POLL_IDLE_INTERVAL_MS
                        }
                        delay(intervalMs)
                    }
                } else {
                    // Safety-net poll for serverless REST relay even if WS is open on another instance.
                    while (active) {
                        delay(REST_POLL_CONNECTED_INTERVAL_MS)
                        if (active) pollRemoteCommands()
                    }
                }
            }
        }
        deviceRefreshJob = scope.launch {
            while (active) {
                delay(DEVICE_REFRESH_INTERVAL_MS)
                if (active && !wsConnected.value) {
                    refreshDevicesInternal(showLoading = false)
                }
            }
        }
        stateBroadcastJob = scope.launch {
            var lastTrackId: String? = null
            var lastPlaying = false
            var lastSentPosMs = -10_000L
            playbackController.state
                .collect { st ->
                    rebuildDevicesList()
                    val trackId = st.currentTrack?.id
                    if (!active || trackId == null) return@collect
                    val trackChanged = trackId != lastTrackId
                    val playChanged = st.isPlaying != lastPlaying
                    val jumpedOrTick = kotlin.math.abs(st.positionMs - lastSentPosMs) >= 800L
                    if (trackChanged || playChanged || jumpedOrTick) {
                        lastTrackId = trackId
                        lastPlaying = st.isPlaying
                        lastSentPosMs = st.positionMs
                        broadcastPlaybackState(st)
                    }
                }
        }
    }

    fun stop() {
        active = false
        connectJob?.cancel()
        heartbeatJob?.cancel()
        stateBroadcastJob?.cancel()
        restPollJob?.cancel()
        deviceRefreshJob?.cancel()
        messageClearJob?.cancel()
        wsConnected.value = false
        connectJob = null
        heartbeatJob = null
        stateBroadcastJob = null
        restPollJob = null
        deviceRefreshJob = null
        messageClearJob = null
        ws?.close(1000, "logout")
        ws = null
    }

    private suspend fun pollRemoteCommands() {
        val cmds = try {
            api.pollCommands(deviceId).data.orEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            return
        }
        if (cmds.isNotEmpty()) {
            lastCommandAtMs = System.currentTimeMillis()
        }
        cmds.forEach { cmd ->
            val normalized = normalizeRemoteCommand(cmd.command)
            scope.launch(Dispatchers.Main.immediate) {
                if (normalized == "TRANSFER") {
                    handleTransfer(cmd.transferId, deviceId, cmd.sourceDeviceId, cmd.payload)
                } else {
                    applyRemoteCommand(normalized, cmd.payload ?: buildJsonObject {})
                }
            }
        }
    }

    private suspend fun connectLoop() {
        var backoffMs = 2_000L
        while (active) {
            val ticket = runCatching { api.issueTicket().data?.ticket.orEmpty() }.getOrDefault("")
            if (ticket.isBlank()) {
                delay(backoffMs)
                backoffMs = (backoffMs * 2).coerceAtMost(30_000L)
                continue
            }
            val wsUrl = buildWsUrl(ticket)
            val closed = CompletableDeferred<Unit>()
            val request = Request.Builder().url(wsUrl).build()
            ws = wsClient.newWebSocket(
                request,
                object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        backoffMs = 2_000L
                        if (active) wsConnected.value = true
                        Log.i(TAG, "Connected as $deviceId")
                        startHeartbeat(webSocket)
                        playbackController.state.value.takeIf { it.currentTrack != null }?.let {
                            broadcastPlaybackState(it)
                        }
                    }

                    override fun onMessage(webSocket: WebSocket, text: String) {
                        handleMessage(text)
                    }

                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                        Log.w(TAG, "WS failure: ${t.message}")
                        heartbeatJob?.cancel()
                        wsConnected.value = false
                        ws = null
                        closed.complete(Unit)
                    }

                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                        heartbeatJob?.cancel()
                        wsConnected.value = false
                        ws = null
                        closed.complete(Unit)
                    }
                },
            )
            closed.await()
            if (!active) break
            delay(backoffMs)
            backoffMs = (backoffMs * 2).coerceAtMost(30_000L)
        }
    }

    private fun buildWsUrl(ticket: String): String {
        val base = apiBaseUrl.trimEnd('/')
        val wsBase = when {
            base.startsWith("https://") -> "wss://" + base.removePrefix("https://")
            base.startsWith("http://") -> "ws://" + base.removePrefix("http://")
            else -> base
        }
        return "$wsBase/realtime/ws?ticket=$ticket"
    }

    private fun startHeartbeat(webSocket: WebSocket) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (active) {
                val frame = buildJsonObject {
                    put("type", "heartbeat")
                    put(
                        "payload",
                        buildJsonObject {
                            put("deviceId", deviceId)
                        },
                    )
                }
                webSocket.send(frame.toString())
                delay(HEARTBEAT_INTERVAL_MS)
            }
        }
    }

    private fun isForThisDevice(targetId: String?): Boolean {
        if (targetId.isNullOrBlank()) return false
        return targetId == deviceId || (!sessionDeviceId.isNullOrBlank() && targetId == sessionDeviceId)
    }

    private fun handleMessage(raw: String) {
        runCatching {
            val root = json.parseToJsonElement(raw) as? JsonObject ?: return
            val type = root["type"].asStringOrNull() ?: return
            val payload = root["payload"] as? JsonObject ?: return

            when (type) {
                "connected" -> {
                    sessionDeviceId = payload["deviceId"].asStringOrNull()
                    Log.i(TAG, "Server sessionDeviceId=$sessionDeviceId (local=$deviceId)")
                    rebuildDevicesList()
                }

                "device.connected", "device.disconnected" -> {
                    refreshDevices(showLoading = false)
                }

                "playback.state" -> {
                    val parsed = extractRemotePlaybackState(payload) ?: return
                    if (!isForThisDevice(parsed.activeDeviceId)) {
                        _remotePlaybackState.value = parsed
                        rebuildDevicesList()
                    }
                }

                "playback.command" -> {
                    val targetId = payload["targetDeviceId"].asStringOrNull()
                    if (!targetId.isNullOrBlank() && !isForThisDevice(targetId)) return
                    val command = payload["command"].asStringOrNull()?.let(::normalizeRemoteCommand) ?: return
                    lastCommandAtMs = System.currentTimeMillis()
                    Log.i(TAG, "Received command=$command target=$targetId")
                    scope.launch(Dispatchers.Main.immediate) {
                        applyRemoteCommand(command, payload)
                    }
                }

                "library.like_updated" -> {
                    val trackId = payload["trackId"].asStringOrNull() ?: return
                    val liked = payload["liked"].asBooleanOrNull() ?: return
                    musicRepository.applyRemoteLikeUpdate(trackId, liked)
                }

                "device.transfer" -> {
                    val targetId = payload["targetDeviceId"].asStringOrNull() ?: return
                    Log.i(TAG, "Received transfer target=$targetId (local=$deviceId session=$sessionDeviceId)")
                    if (!isForThisDevice(targetId)) return
                    lastCommandAtMs = System.currentTimeMillis()
                    val transferId = payload["transferId"].asStringOrNull()
                    val sourceId = payload["sourceDeviceId"].asStringOrNull()
                    val snap = payload["snapshot"] as? JsonObject
                    scope.launch(Dispatchers.Main.immediate) {
                        handleTransfer(transferId, targetId, sourceId, snap)
                    }
                }

                "device.transfer_ack" -> {
                    val ok = payload["ok"].asBooleanOrNull() ?: false
                    if (!ok) {
                        val err = payload["error"].asStringOrNull()
                        showTransientMessage(
                            if (err == "NO_ONLINE_TARGET_DEVICE") "دستگاه مقصد در دسترس نیست."
                            else "انتقال پخش ناموفق بود.",
                        )
                    }
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "Ignoring malformed WS message: ${err.message}")
        }
    }

    private suspend fun applyRemoteCommand(command: String, payload: JsonObject) {
        var positionOverrideMs: Long? = null
        when (normalizeRemoteCommand(command)) {
            "PLAY" -> {
                val trackId = payload["trackId"].asStringOrNull()
                if (!trackId.isNullOrBlank()) {
                    val track = musicRepository.resolvePlaybackTrack(trackId).getOrNull()
                    if (track != null) playbackController.playTrack(track)
                } else if (!playbackController.state.value.isPlaying) {
                    playbackController.togglePlayPause()
                }
            }
            "PAUSE" -> if (playbackController.state.value.isPlaying) playbackController.togglePlayPause()
            "RESUME" -> if (!playbackController.state.value.isPlaying) playbackController.togglePlayPause()
            "PLAY_PAUSE" -> playbackController.togglePlayPause()
            "NEXT" -> playbackController.skipNext()
            "PREVIOUS" -> playbackController.skipPrevious()
            "SEEK" -> {
                val posMs = payload["positionMs"].asLongOrNull()
                    ?: payload["positionSeconds"].asLongOrNull()?.times(1000L)
                if (posMs != null) {
                    val clamped = posMs.coerceAtLeast(0L)
                    playbackController.seekTo(clamped)
                    positionOverrideMs = clamped
                }
            }
            "SET_VOLUME" -> {
                val rawVol = payload["volume"].asFloatOrNull()
                if (rawVol != null) {
                    val normalized = if (rawVol > 1f) rawVol / 100f else rawVol
                    playbackController.setVolume(normalized.coerceIn(0f, 1f))
                }
            }
            "SET_SHUFFLE" -> {
                when (payload["shuffleMode"].asStringOrNull()) {
                    "off" -> playbackController.setShuffleMode(ShuffleMode.OFF)
                    "queue" -> playbackController.setShuffleMode(ShuffleMode.QUEUE)
                    "catalog" -> playbackController.setShuffleMode(ShuffleMode.CATALOG)
                    "similar" -> playbackController.setShuffleMode(ShuffleMode.SIMILAR)
                    else -> {
                        val want = payload["shuffle"].asBooleanOrNull()
                        if (want != null) {
                            playbackController.setShuffleMode(if (want) ShuffleMode.QUEUE else ShuffleMode.OFF)
                        }
                    }
                }
            }
            "SET_REPEAT" -> {
                when (payload["repeatMode"].asStringOrNull()) {
                    "off" -> playbackController.setRepeatMode(RepeatMode.OFF)
                    "all" -> playbackController.setRepeatMode(RepeatMode.ALL)
                    "one" -> playbackController.setRepeatMode(RepeatMode.ONE)
                    else -> playbackController.cycleRepeatMode()
                }
            }
        }
        broadcastPlaybackState(playbackController.state.value, positionOverrideMs = positionOverrideMs)
    }

    private suspend fun handleTransfer(
        transferId: String?,
        targetId: String,
        sourceDeviceId: String?,
        snap: JsonObject?,
    ) {
        // Send immediate ACK over BOTH WebSocket and REST relay so serverless deployments
        // (e.g. Vercel where WS instances do not share memory) never time out waiting for ACK.
        val ackPayload = buildJsonObject {
            put("ok", true)
            put("activeDeviceId", deviceId)
            if (!transferId.isNullOrBlank()) put("transferId", transferId)
        }
        val ack = buildJsonObject {
            put("type", "device.transfer_ack")
            put("payload", ackPayload)
        }
        val sent = ws?.send(ack.toString()) ?: false
        Log.i(TAG, "Sent transfer_ack ok=true wsSent=$sent target=$targetId source=$sourceDeviceId")

        if (!sourceDeviceId.isNullOrBlank() && !isForThisDevice(sourceDeviceId)) {
            scope.launch(Dispatchers.IO) {
                runCatching {
                    api.sendCommand(
                        buildJsonObject {
                            put("command", "TRANSFER_ACK")
                            put("targetDeviceId", sourceDeviceId)
                            put("sourceDeviceId", deviceId)
                            if (!transferId.isNullOrBlank()) put("transferId", transferId)
                            put("payload", ackPayload)
                        },
                    )
                }.onFailure { err ->
                    Log.w(TAG, "REST transfer_ack failed: ${err.message}")
                }
            }
        }

        val trackId = snap?.get("trackId").asStringOrNull()
        if (!trackId.isNullOrBlank() && snap != null) {
            val resolved = musicRepository.resolvePlaybackTrack(trackId).getOrNull()
                ?: Track(
                    id = trackId,
                    title = snap["title"].asStringOrNull().orEmpty(),
                    artistName = snap["artist"].asStringOrNull().orEmpty(),
                    coverUrl = snap["coverUrl"].asStringOrNull(),
                )
            val queueIds = (snap["queueTrackIds"] as? JsonArray)
                ?.mapNotNull { it.asStringOrNull() }
                ?.filter { it.isNotBlank() && it != trackId }
                ?.distinct()
                ?.take(25)
                .orEmpty()
            val extraQueue = if (queueIds.isNotEmpty()) {
                coroutineScope {
                    queueIds.map { qId ->
                        async { musicRepository.resolvePlaybackTrack(qId).getOrNull() }
                    }.awaitAll().filterNotNull()
                }
            } else {
                emptyList()
            }
            when (snap["shuffleMode"].asStringOrNull()) {
                "off" -> playbackController.setShuffleMode(ShuffleMode.OFF)
                "queue" -> playbackController.setShuffleMode(ShuffleMode.QUEUE)
                "catalog" -> playbackController.setShuffleMode(ShuffleMode.CATALOG)
                "similar" -> playbackController.setShuffleMode(ShuffleMode.SIMILAR)
                else -> {
                    snap["shuffle"].asBooleanOrNull()?.let { want ->
                        playbackController.setShuffleMode(if (want) ShuffleMode.QUEUE else ShuffleMode.OFF)
                    }
                }
            }
            when (snap["repeatMode"].asStringOrNull()) {
                "off" -> playbackController.setRepeatMode(RepeatMode.OFF)
                "all" -> playbackController.setRepeatMode(RepeatMode.ALL)
                "one" -> playbackController.setRepeatMode(RepeatMode.ONE)
            }
            val fullQueue = (listOf(resolved) + extraQueue).distinctBy { it.id }
            val posMs = snap["positionMs"].asLongOrNull()?.coerceAtLeast(0L) ?: 0L
            playbackController.playTrack(resolved, fullQueue, startPositionMs = posMs)
            val shouldPlay = snap["isPlaying"].asBooleanOrNull() ?: true
            if (!shouldPlay && playbackController.state.value.isPlaying) {
                playbackController.togglePlayPause()
            }
            broadcastPlaybackState(playbackController.state.value)
        }
    }

    fun broadcastLikeUpdated(trackId: String, liked: Boolean) {
        val socket = ws ?: return
        val frame = buildJsonObject {
            put("type", "library.like_updated")
            put(
                "payload",
                buildJsonObject {
                    put("trackId", trackId)
                    put("liked", liked)
                    put("sourceDeviceId", deviceId)
                    put("updatedAt", System.currentTimeMillis())
                },
            )
        }
        socket.send(frame.toString())
    }

    fun broadcastPlaybackState(state: PlaybackState, positionOverrideMs: Long? = null) {
        val track = state.currentTrack ?: return
        val repeatStr = repeatModeToWire(state.repeatMode)
        val shuffleModeStr = shuffleModeToWire(state.shuffleMode)
        val queueIdsJson = buildJsonArray {
            state.queue.take(50).forEach { qTrack ->
                add(JsonPrimitive(qTrack.id))
            }
        }
        val statePayload = buildJsonObject {
            put("activeDeviceId", deviceId)
            put("trackId", track.id)
            put("title", track.title)
            put("artist", track.artistName)
            track.coverUrl?.let { put("coverUrl", it) }
            put("isPlaying", state.isPlaying)
            put("positionMs", (positionOverrideMs ?: state.positionMs).coerceAtLeast(0L))
            put("durationMs", state.durationMs)
            put("shuffle", state.shuffleMode != ShuffleMode.OFF)
            put("shuffleMode", shuffleModeStr)
            put("repeatMode", repeatStr)
            put("volume", playbackController.getVolume())
            put("queueTrackIds", queueIdsJson)
            put("updatedAt", System.currentTimeMillis())
        }
        val socket = ws
        if (socket != null && wsConnected.value) {
            val frame = buildJsonObject {
                put("type", "playback.state")
                put("payload", statePayload)
            }
            socket.send(frame.toString())
        }
        // Always persist playback state via REST too so Vercel serverless clients polling
        // GET /devices/state see live track, position, and play/pause state immediately.
        scope.launch(Dispatchers.IO) {
            runCatching { api.postPlaybackState(statePayload) }
        }
    }

    private fun shuffleModeToWire(mode: ShuffleMode): String = when (mode) {
        ShuffleMode.OFF -> "off"
        ShuffleMode.QUEUE -> "queue"
        ShuffleMode.CATALOG -> "catalog"
        ShuffleMode.SIMILAR -> "similar"
    }

    private fun repeatModeToWire(mode: RepeatMode): String = when (mode) {
        RepeatMode.OFF -> "off"
        RepeatMode.ALL -> "all"
        RepeatMode.ONE -> "one"
    }

    companion object {
        private const val TAG = "MuseDeviceSync"
        private const val PREFS_NAME = "muse_device_sync"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_CUSTOM_DEVICE_NAME = "custom_device_name"
        private const val KEY_DEVICE_ALIASES = "device_aliases"
        private const val HEARTBEAT_INTERVAL_MS = 20_000L
        private const val REST_POLL_ACTIVE_INTERVAL_MS = 650L
        private const val REST_POLL_IDLE_INTERVAL_MS = 4_500L
        private const val COMMAND_ACTIVE_WINDOW_MS = 30_000L
        private const val REST_POLL_CONNECTED_INTERVAL_MS = 10_000L
        private const val DEVICE_REFRESH_INTERVAL_MS = 10_000L
    }
}
