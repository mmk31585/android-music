package ir.muse.app.playback.sync

import android.content.Context
import android.os.Build
import android.util.Log
import ir.muse.app.core.network.ApiEnvelope
import ir.muse.app.data.music.MusicRepository
import ir.muse.app.domain.model.PlaybackState
import ir.muse.app.domain.model.RepeatMode
import ir.muse.app.domain.model.ShuffleMode
import ir.muse.app.playback.controller.PlaybackController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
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

@Serializable
data class DeviceRegisterBody(
    val deviceId: String = "",
    val deviceName: String = "",
    val deviceType: String = "phone",
)

@Serializable
data class ConnectedDeviceDto(
    val id: String = "",
    val deviceId: String = "",
    val deviceName: String? = null,
    val deviceType: String = "web",
    val online: Boolean = false,
)

@Serializable
data class DevicesListDto(
    val devices: List<ConnectedDeviceDto> = emptyList(),
)

@Serializable
data class RelayCommandDto(
    val command: String = "",
    val targetDeviceId: String = "",
    val sourceDeviceId: String? = null,
    val transferId: String? = null,
    val payload: JsonObject? = null,
)

@Serializable
data class TicketResponseDto(
    val ticket: String = "",
    val expiresIn: Long = 0L,
)

interface DeviceRealtimeApi {
    @POST("devices")
    suspend fun registerDevice(@Body body: DeviceRegisterBody): ApiEnvelope<JsonObject>

    @GET("devices")
    suspend fun listDevices(): ApiEnvelope<DevicesListDto>

    @POST("devices/state")
    suspend fun postPlaybackState(@Body body: JsonObject): ApiEnvelope<JsonObject>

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
 * so Web & Android in the same account see and control each other live.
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
    private val prefs = context.getSharedPreferences("muse_device_sync", Context.MODE_PRIVATE)
    val deviceId: String = prefs.getString("device_id", null) ?: run {
        val created = "android-${UUID.randomUUID().toString().take(12)}"
        prefs.edit().putString("device_id", created).apply()
        created
    }
    private val deviceName: String = "MUSE Android (${Build.MODEL.orEmpty().ifBlank { "Phone" }})"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var active = false
    private var sessionDeviceId: String? = null
    private var ws: WebSocket? = null
    private val wsConnected = MutableStateFlow(false)
    private var connectJob: Job? = null
    private var heartbeatJob: Job? = null
    private var stateBroadcastJob: Job? = null
    private var restPollJob: Job? = null

    private val _devices = MutableStateFlow<List<ConnectedDeviceDto>>(emptyList())
    val devices: StateFlow<List<ConnectedDeviceDto>> = _devices.asStateFlow()

    fun refreshDevices() {
        scope.launch {
            runCatching { api.listDevices().data?.devices.orEmpty() }
                .onSuccess { list ->
                    _devices.value = list.filter { it.deviceId != deviceId && it.deviceId != sessionDeviceId }
                }
        }
    }

    fun sendRemoteCommandOrTransfer(targetDeviceId: String, command: String = "TRANSFER") {
        val state = playbackController.state.value
        val track = state.currentTrack
        scope.launch {
            val payload = buildJsonObject {
                put("activeDeviceId", deviceId)
                if (track != null) {
                    put("trackId", track.id)
                    put("title", track.title)
                    put("artist", track.artistName)
                    track.coverUrl?.let { put("coverUrl", it) }
                }
                put("positionMs", state.positionMs)
                put("durationMs", state.durationMs)
                put("isPlaying", state.isPlaying)
                put("shuffle", state.shuffleEnabled)
            }
            if (ws != null) {
                val frame = if (command == "TRANSFER") {
                    buildJsonObject {
                        put("type", "device.transfer")
                        put(
                            "payload",
                            buildJsonObject {
                                put("sourceDeviceId", deviceId)
                                put("targetDeviceId", targetDeviceId)
                                put("transferId", UUID.randomUUID().toString())
                                put("snapshot", payload)
                            },
                        )
                    }
                } else {
                    buildJsonObject {
                        put("type", "playback.command")
                        put(
                            "payload",
                            buildJsonObject {
                                put("command", command)
                                put("sourceDeviceId", deviceId)
                                put("targetDeviceId", targetDeviceId)
                            },
                        )
                    }
                }
                ws?.send(frame.toString())
            }
            // Also send via REST relay so serverless deployments receive it too
            runCatching {
                api.sendCommand(
                    buildJsonObject {
                        put("command", command)
                        put("targetDeviceId", targetDeviceId)
                        put("sourceDeviceId", deviceId)
                        put("payload", payload)
                    },
                )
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
                        deviceType = "phone",
                    ),
                )
            }.onFailure {
                Log.w("MuseDeviceSync", "registerDevice failed: ${it.message}")
            }
            refreshDevices()
            connectLoop()
        }
        restPollJob = scope.launch {
            wsConnected.collectLatest { connected ->
                if (!connected) {
                    while (active) {
                        pollRemoteCommands()
                        delay(REST_POLL_FALLBACK_INTERVAL_MS)
                    }
                } else {
                    // Safety-net low-frequency poll for serverless REST relay while WS is healthy.
                    while (active) {
                        delay(REST_POLL_CONNECTED_INTERVAL_MS)
                        if (active) pollRemoteCommands()
                    }
                }
            }
        }
        stateBroadcastJob = scope.launch {
            playbackController.state
                .map { Triple(it.currentTrack?.id, it.isPlaying, it.positionMs / 2000L) }
                .distinctUntilChanged()
                .collect {
                    if (active && playbackController.state.value.currentTrack != null) {
                        broadcastPlaybackState(playbackController.state.value)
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
        wsConnected.value = false
        connectJob = null
        heartbeatJob = null
        stateBroadcastJob = null
        restPollJob = null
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
        cmds.forEach { cmd ->
            scope.launch(Dispatchers.Main.immediate) {
                if (cmd.command == "TRANSFER") {
                    handleTransfer(cmd.transferId, deviceId, cmd.payload)
                } else {
                    applyRemoteCommand(cmd.command, cmd.payload ?: buildJsonObject {})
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
            val closed = kotlinx.coroutines.CompletableDeferred<Unit>()
            val request = Request.Builder().url(wsUrl).build()
            ws = wsClient.newWebSocket(
                request,
                object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        backoffMs = 2_000L
                        if (active) wsConnected.value = true
                        Log.i("MuseDeviceSync", "Connected as $deviceId")
                        startHeartbeat(webSocket)
                        playbackController.state.value.takeIf { it.currentTrack != null }?.let {
                            broadcastPlaybackState(it)
                        }
                    }

                    override fun onMessage(webSocket: WebSocket, text: String) {
                        handleMessage(text)
                    }

                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                        Log.w("MuseDeviceSync", "WS failure: ${t.message}")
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
                delay(20_000L)
            }
        }
    }

    private fun isForThisDevice(targetId: String?): Boolean {
        if (targetId.isNullOrBlank()) return false
        return targetId == deviceId || targetId == sessionDeviceId
    }

    private fun handleMessage(raw: String) {
        val root = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return
        val type = root["type"]?.jsonPrimitive?.contentOrNull ?: return
        val payload = root["payload"] as? JsonObject ?: return

        when (type) {
            "connected" -> {
                sessionDeviceId = payload["deviceId"]?.jsonPrimitive?.contentOrNull
                Log.i("MuseDeviceSync", "Server sessionDeviceId=$sessionDeviceId (local=$deviceId)")
            }

            "playback.command" -> {
                val targetId = payload["targetDeviceId"]?.jsonPrimitive?.contentOrNull
                if (!targetId.isNullOrBlank() && !isForThisDevice(targetId)) return
                val command = payload["command"]?.jsonPrimitive?.contentOrNull ?: return
                Log.i("MuseDeviceSync", "Received command=$command target=$targetId")
                scope.launch(Dispatchers.Main.immediate) {
                    applyRemoteCommand(command, payload)
                }
            }

            "library.like_updated" -> {
                val trackId = payload["trackId"]?.jsonPrimitive?.contentOrNull ?: return
                val liked = payload["liked"]?.jsonPrimitive?.booleanOrNull ?: return
                musicRepository.applyRemoteLikeUpdate(trackId, liked)
            }

            "device.transfer" -> {
                val targetId = payload["targetDeviceId"]?.jsonPrimitive?.contentOrNull ?: return
                Log.i("MuseDeviceSync", "Received transfer target=$targetId (local=$deviceId session=$sessionDeviceId)")
                if (!isForThisDevice(targetId)) return
                val transferId = payload["transferId"]?.jsonPrimitive?.contentOrNull
                val snap = payload["snapshot"] as? JsonObject
                scope.launch(Dispatchers.Main.immediate) {
                    handleTransfer(transferId, targetId, snap)
                }
            }
        }
    }

    private suspend fun applyRemoteCommand(command: String, payload: JsonObject) {
        when (command) {
            "PLAY" -> {
                val trackId = payload["trackId"]?.jsonPrimitive?.contentOrNull
                if (!trackId.isNullOrBlank()) {
                    val track = musicRepository.resolvePlaybackTrack(trackId).getOrNull()
                    if (track != null) playbackController.playTrack(track)
                } else if (!playbackController.state.value.isPlaying) {
                    playbackController.togglePlayPause()
                }
            }
            "PAUSE" -> if (playbackController.state.value.isPlaying) playbackController.togglePlayPause()
            "RESUME" -> if (!playbackController.state.value.isPlaying) playbackController.togglePlayPause()
            "NEXT" -> playbackController.skipNext()
            "PREVIOUS" -> playbackController.skipPrevious()
            "SEEK" -> {
                val posMs = payload["positionMs"]?.jsonPrimitive?.longOrNull
                    ?: payload["positionSeconds"]?.jsonPrimitive?.longOrNull?.times(1000L)
                if (posMs != null) playbackController.seekTo(posMs)
            }
            "SET_SHUFFLE" -> {
                val modeStr = payload["shuffleMode"]?.jsonPrimitive?.contentOrNull
                when (modeStr) {
                    "off" -> playbackController.setShuffleMode(ShuffleMode.OFF)
                    "queue" -> playbackController.setShuffleMode(ShuffleMode.QUEUE)
                    "catalog" -> playbackController.setShuffleMode(ShuffleMode.CATALOG)
                    "similar" -> playbackController.setShuffleMode(ShuffleMode.SIMILAR)
                    else -> {
                        val want = payload["shuffle"]?.jsonPrimitive?.booleanOrNull
                        if (want != null) {
                            playbackController.setShuffleMode(if (want) ShuffleMode.QUEUE else ShuffleMode.OFF)
                        }
                    }
                }
            }
            "SET_REPEAT" -> {
                when (payload["repeatMode"]?.jsonPrimitive?.contentOrNull) {
                    "off" -> playbackController.setRepeatMode(RepeatMode.OFF)
                    "all" -> playbackController.setRepeatMode(RepeatMode.ALL)
                    "one" -> playbackController.setRepeatMode(RepeatMode.ONE)
                    else -> playbackController.cycleRepeatMode()
                }
            }
        }
        broadcastPlaybackState(playbackController.state.value)
    }

    private suspend fun handleTransfer(transferId: String?, targetId: String, snap: JsonObject?) {
        // Send immediate ACK so Web never hits its 6s timeout while audio resolves/buffers
        val ack = buildJsonObject {
            put("type", "device.transfer_ack")
            put(
                "payload",
                buildJsonObject {
                    put("ok", true)
                    put("activeDeviceId", targetId)
                    if (!transferId.isNullOrBlank()) put("transferId", transferId)
                },
            )
        }
        val sent = ws?.send(ack.toString()) ?: false
        Log.i("MuseDeviceSync", "Sent transfer_ack ok=true sent=$sent target=$targetId")

        val trackId = snap?.get("trackId")?.jsonPrimitive?.contentOrNull
        if (!trackId.isNullOrBlank()) {
            val resolved = musicRepository.resolvePlaybackTrack(trackId).getOrNull()
                ?: ir.muse.app.domain.model.Track(
                    id = trackId,
                    title = snap["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    artistName = snap["artist"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    coverUrl = snap["coverUrl"]?.jsonPrimitive?.contentOrNull,
                )
            val queueIds = (snap["queueTrackIds"] as? JsonArray)
                ?.mapNotNull { it.jsonPrimitive.contentOrNull }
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
            when (snap["shuffleMode"]?.jsonPrimitive?.contentOrNull) {
                "off" -> playbackController.setShuffleMode(ShuffleMode.OFF)
                "queue" -> playbackController.setShuffleMode(ShuffleMode.QUEUE)
                "catalog" -> playbackController.setShuffleMode(ShuffleMode.CATALOG)
                "similar" -> playbackController.setShuffleMode(ShuffleMode.SIMILAR)
                else -> {
                    snap["shuffle"]?.jsonPrimitive?.booleanOrNull?.let { want ->
                        playbackController.setShuffleMode(if (want) ShuffleMode.QUEUE else ShuffleMode.OFF)
                    }
                }
            }
            when (snap["repeatMode"]?.jsonPrimitive?.contentOrNull) {
                "off" -> playbackController.setRepeatMode(RepeatMode.OFF)
                "all" -> playbackController.setRepeatMode(RepeatMode.ALL)
                "one" -> playbackController.setRepeatMode(RepeatMode.ONE)
            }
            val fullQueue = (listOf(resolved) + extraQueue).distinctBy { it.id }
            playbackController.playTrack(resolved, fullQueue)
            val posMs = snap["positionMs"]?.jsonPrimitive?.longOrNull ?: 0L
            if (posMs > 0L) playbackController.seekTo(posMs)
            val shouldPlay = snap["isPlaying"]?.jsonPrimitive?.booleanOrNull ?: true
            if (!shouldPlay && playbackController.state.value.isPlaying) {
                playbackController.togglePlayPause()
            }
            broadcastPlaybackState(playbackController.state.value)
        }
    }

    init {
        musicRepository.onLikeChanged = { trackId, liked ->
            broadcastLikeUpdated(trackId, liked)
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

    fun broadcastPlaybackState(state: PlaybackState) {
        val track = state.currentTrack ?: return
        val repeatStr = when (state.repeatMode) {
            RepeatMode.OFF -> "off"
            RepeatMode.ALL -> "all"
            RepeatMode.ONE -> "one"
        }
        val shuffleModeStr = when (state.shuffleMode) {
            ShuffleMode.OFF -> "off"
            ShuffleMode.QUEUE -> "queue"
            ShuffleMode.CATALOG -> "catalog"
            ShuffleMode.SIMILAR -> "similar"
        }
        val queueIdsJson = buildJsonArray {
            state.queue.take(50).forEach { qTrack ->
                add(kotlinx.serialization.json.JsonPrimitive(qTrack.id))
            }
        }
        val statePayload = buildJsonObject {
            put("activeDeviceId", deviceId)
            put("trackId", track.id)
            put("title", track.title)
            put("artist", track.artistName)
            track.coverUrl?.let { put("coverUrl", it) }
            put("isPlaying", state.isPlaying)
            put("positionMs", state.positionMs)
            put("durationMs", state.durationMs)
            put("shuffle", state.shuffleMode != ShuffleMode.OFF)
            put("shuffleMode", shuffleModeStr)
            put("repeatMode", repeatStr)
            put("queueTrackIds", queueIdsJson)
            put("updatedAt", System.currentTimeMillis())
        }
        val socket = ws
        if (socket != null) {
            val frame = buildJsonObject {
                put("type", "playback.state")
                put("payload", statePayload)
            }
            socket.send(frame.toString())
        } else {
            scope.launch {
                runCatching { api.postPlaybackState(statePayload) }
            }
        }
    }

    companion object {
        private const val REST_POLL_FALLBACK_INTERVAL_MS = 3_000L
        private const val REST_POLL_CONNECTED_INTERVAL_MS = 30_000L
    }
}
