package ir.muse.app.playback.sync

import ir.muse.app.core.network.ApiEnvelope
import ir.muse.app.domain.model.PlaybackState
import ir.muse.app.domain.model.Track
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceSyncManagerTest {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    @Test
    fun `DevicesListDto deserializes full backend payload and ignores unknown fields`() {
        val raw = """
            {
              "success": true,
              "message": "devices listed",
              "data": {
                "devices": [
                  {
                    "id": "uuid-1",
                    "deviceId": "android-abc123",
                    "deviceName": "MUSE Android (Samsung SM-S918B)",
                    "deviceType": "phone",
                    "online": true,
                    "lastSeenAt": "2026-12-29T20:00:00Z",
                    "revokedAt": null,
                    "createdAt": "2026-12-20T10:00:00Z",
                    "updatedAt": "2026-12-29T20:00:00Z",
                    "extraServerField": "ignored"
                  },
                  {
                    "id": "uuid-2",
                    "deviceId": "web-xyz789",
                    "deviceName": null,
                    "deviceType": "web",
                    "online": false
                  }
                ],
                "total": 2
              }
            }
        """.trimIndent()

        val envelope = json.decodeFromString(
            ApiEnvelope.serializer(DevicesListDto.serializer()),
            raw,
        )

        assertTrue(envelope.success)
        val data = envelope.data
        assertNotNull(data)
        assertEquals(2, data!!.total)
        assertEquals(2, data.devices.size)

        val phone = data.devices[0]
        assertEquals("android-abc123", phone.deviceId)
        assertEquals("phone", phone.deviceType)
        assertTrue(phone.online)
        assertEquals("2026-12-29T20:00:00Z", phone.lastSeenAt)
        assertNull(phone.revokedAt)

        val web = data.devices[1]
        assertEquals("web-xyz789", web.deviceId)
        assertNull(web.deviceName)
        assertFalse(web.online)
        assertNull(web.lastSeenAt)
    }

    @Test
    fun `ConnectedDeviceDto and RelayCommandDto use safe defaults for empty JSON`() {
        val emptyDevice = json.decodeFromString(ConnectedDeviceDto.serializer(), "{}")
        assertEquals("", emptyDevice.id)
        assertEquals("", emptyDevice.deviceId)
        assertNull(emptyDevice.deviceName)
        assertEquals("web", emptyDevice.deviceType)
        assertFalse(emptyDevice.online)
        assertNull(emptyDevice.lastSeenAt)
        assertNull(emptyDevice.revokedAt)

        val emptyCmd = json.decodeFromString(RelayCommandDto.serializer(), "{}")
        assertEquals("", emptyCmd.command)
        assertEquals("", emptyCmd.targetDeviceId)
        assertNull(emptyCmd.sourceDeviceId)
        assertNull(emptyCmd.transferId)
        assertNull(emptyCmd.payload)
        assertEquals(0L, emptyCmd.createdAt)

        val emptyState = json.decodeFromString(RemotePlaybackStateDto.serializer(), "{}")
        assertEquals("", emptyState.activeDeviceId)
        assertEquals("", emptyState.trackId)
        assertFalse(emptyState.isPlaying)
        assertEquals(0L, emptyState.positionMs)
        assertTrue(emptyState.queueTrackIds.isEmpty())
    }

    @Test
    fun `RemotePlaybackStateDto handles partial serverless payload with null fields`() {
        val raw = """
            {
              "activeDeviceId": "web-desktop-1",
              "trackId": "tr-99",
              "title": "شب‌های تهران",
              "artist": "رضا صادقی",
              "coverUrl": null,
              "isPlaying": true,
              "positionMs": 42000,
              "durationMs": 210000,
              "shuffleMode": "similar",
              "repeatMode": "all",
              "volume": 0.65,
              "queueTrackIds": ["tr-99", "tr-100"]
            }
        """.trimIndent()

        val state = json.decodeFromString(RemotePlaybackStateDto.serializer(), raw)
        assertEquals("web-desktop-1", state.activeDeviceId)
        assertEquals("tr-99", state.trackId)
        assertEquals("شب‌های تهران", state.title)
        assertEquals("رضا صادقی", state.artist)
        assertNull(state.coverUrl)
        assertTrue(state.isPlaying)
        assertEquals(42_000L, state.positionMs)
        assertEquals(210_000L, state.durationMs)
        assertEquals("similar", state.shuffleMode)
        assertEquals("all", state.repeatMode)
        assertEquals(0.65f, state.volume ?: -1f, 0.001f)
        assertEquals(listOf("tr-99", "tr-100"), state.queueTrackIds)
    }

    @Test
    fun `resolveDeviceType returns only backend-valid values`() {
        assertEquals("phone", resolveDeviceType(isTablet = false))
        assertEquals("tablet", resolveDeviceType(isTablet = true))
        val encoded = json.encodeToString(
            DeviceRegisterBody.serializer(),
            DeviceRegisterBody(
                deviceId = "android-1",
                deviceName = "MUSE Android (Pixel 8)",
                deviceType = resolveDeviceType(isTablet = false),
            ),
        )
        assertTrue(encoded.contains("\"deviceType\":\"phone\""))
        assertFalse(encoded.contains("\"deviceType\":\"android\""))
    }

    @Test
    fun `resolveFriendlyDeviceName deduplicates manufacturer and respects custom override`() {
        assertEquals(
            "MUSE Android (Samsung SM-S918B)",
            resolveFriendlyDeviceName("Samsung", "SM-S918B"),
        )
        assertEquals(
            "MUSE Android (Google Pixel 9 Pro)",
            resolveFriendlyDeviceName("Google", "Google Pixel 9 Pro"),
        )
        assertEquals(
            "گوشی من",
            resolveFriendlyDeviceName("Samsung", "SM-S918B", customName = "  گوشی من  "),
        )
        assertEquals(
            "MUSE Android (Phone)",
            resolveFriendlyDeviceName("", null),
        )
    }

    @Test
    fun `normalizeRemoteCommand maps aliases and trims casing`() {
        assertEquals("PREVIOUS", normalizeRemoteCommand(" prev "))
        assertEquals("PREVIOUS", normalizeRemoteCommand("previous"))
        assertEquals("SET_VOLUME", normalizeRemoteCommand("volume"))
        assertEquals("SET_VOLUME", normalizeRemoteCommand("SET_VOLUME"))
        assertEquals("PLAY_PAUSE", normalizeRemoteCommand("toggle_play"))
        assertEquals("PLAY_PAUSE", normalizeRemoteCommand("play_pause"))
        assertEquals("SEEK", normalizeRemoteCommand("seek"))
        assertEquals("TRANSFER", normalizeRemoteCommand(" transfer "))
    }

    @Test
    fun `mapDeviceIconKind and deviceTypeLabelFa classify all device families`() {
        assertEquals(DeviceIconKind.PHONE, mapDeviceIconKind("phone", "Galaxy"))
        assertEquals(DeviceIconKind.TABLET, mapDeviceIconKind("tablet", "Tab S9"))
        assertEquals(DeviceIconKind.LAPTOP, mapDeviceIconKind("desktop", "MacBook Pro"))
        assertEquals(DeviceIconKind.DESKTOP, mapDeviceIconKind("desktop", "Windows PC"))
        assertEquals(DeviceIconKind.WEB, mapDeviceIconKind("web", "Chrome Browser"))
        assertEquals(DeviceIconKind.TV, mapDeviceIconKind("tv", "Living Room TV"))
        assertEquals(DeviceIconKind.SPEAKER, mapDeviceIconKind("speaker", "Studio Monitor"))
        assertEquals("موبایل", deviceTypeLabelFa("phone"))
        assertEquals("لپ‌تاپ", deviceTypeLabelFa("desktop", DeviceIconKind.LAPTOP))
        assertEquals("مرورگر وب", deviceTypeLabelFa("web"))
    }

    @Test
    fun `extractRemotePlaybackState handles positionSeconds fallback and ignores empty payload`() {
        assertNull(extractRemotePlaybackState(buildJsonObject {}))

        val payload = buildJsonObject {
            put("activeDeviceId", "web-1")
            put("trackId", "t-55")
            put("title", "Baroon")
            put("artist", "Artist")
            put("isPlaying", true)
            put("positionSeconds", 37L)
            put("volume", 0.5f)
        }
        val parsed = extractRemotePlaybackState(payload)
        assertNotNull(parsed)
        assertEquals("web-1", parsed!!.activeDeviceId)
        assertEquals("t-55", parsed.trackId)
        assertEquals(37_000L, parsed.positionMs)
        assertTrue(parsed.isPlaying)
        assertEquals(0.5f, parsed.volume ?: -1f, 0.001f)
    }

    @Test
    fun `mapConnectedDevices keeps current device first attaches subtitles and applies aliases`() {
        val raw = listOf(
            ConnectedDeviceDto(
                id = "1",
                deviceId = "web-offline",
                deviceName = "Firefox (دسکتاپ)",
                deviceType = "web",
                online = false,
            ),
            ConnectedDeviceDto(
                id = "2",
                deviceId = "macbook-online",
                deviceName = "MacBook Pro",
                deviceType = "desktop",
                online = true,
            ),
            ConnectedDeviceDto(
                id = "3",
                deviceId = "android-self",
                deviceName = "MUSE Android (Pixel 8)",
                deviceType = "phone",
                online = true,
            ),
            ConnectedDeviceDto(
                id = "4",
                deviceId = "revoked-old",
                deviceName = "Old Phone",
                deviceType = "phone",
                online = false,
                revokedAt = "2026-12-01T00:00:00Z",
            ),
        )
        val remote = RemotePlaybackStateDto(
            activeDeviceId = "macbook-online",
            trackId = "t-remote",
            title = "Midnight",
            artist = "Kian",
            isPlaying = true,
            positionMs = 15_000L,
        )
        val local = PlaybackState(
            currentTrack = Track(id = "t-local", title = "صبحانه", artistName = "آوا"),
            isPlaying = false,
        )

        val mapped = mapConnectedDevices(
            rawList = raw,
            localDeviceId = "android-self",
            sessionDeviceId = "dev_session-uuid",
            localDeviceName = "MUSE Android (Pixel 8)",
            localDeviceType = "phone",
            remoteState = remote,
            localState = local,
            aliases = mapOf("macbook-online" to "لپ‌تاپ دفتر"),
        )

        // Revoked device is filtered out; current device is kept first.
        assertEquals(3, mapped.size)
        assertEquals("android-self", mapped[0].deviceId)
        assertTrue(mapped[0].isCurrent)
        assertEquals("صبحانه — آوا", mapped[0].currentTrackSubtitle)
        assertFalse(mapped[0].isActivePlayback)

        // Online active remote device comes second with alias & currently playing subtitle.
        assertEquals("macbook-online", mapped[1].deviceId)
        assertEquals("لپ‌تاپ دفتر", mapped[1].displayName)
        assertTrue(mapped[1].hasCustomAlias)
        assertEquals(DeviceIconKind.LAPTOP, mapped[1].iconKind)
        assertTrue(mapped[1].isActivePlayback)
        assertTrue(mapped[1].isPlayingRemote)
        assertEquals("Midnight — Kian", mapped[1].currentTrackSubtitle)

        // Offline remote device comes last.
        assertEquals("web-offline", mapped[2].deviceId)
        assertFalse(mapped[2].online)
        assertNull(mapped[2].currentTrackSubtitle)
    }

    @Test
    fun `mapConnectedDevices synthesizes current device entry when missing from server list`() {
        val mapped = mapConnectedDevices(
            rawList = emptyList(),
            localDeviceId = "android-local-1",
            sessionDeviceId = null,
            localDeviceName = "MUSE Android (Galaxy)",
            localDeviceType = "phone",
            remoteState = null,
            localState = null,
        )
        assertEquals(1, mapped.size)
        assertTrue(mapped[0].isCurrent)
        assertTrue(mapped[0].online)
        assertEquals("android-local-1", mapped[0].deviceId)
        assertEquals("MUSE Android (Galaxy)", mapped[0].displayName)
    }
}
