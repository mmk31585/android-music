package ir.muse.app.feature.player

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

data class AudioOutputRoute(
    val label: String,
    val icon: ImageVector,
    val isExternal: Boolean,
)

fun resolveCurrentAudioOutputRoute(context: Context): AudioOutputRoute {
    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        ?: return AudioOutputRoute("بلندگوی گوشی", Icons.Rounded.PhoneAndroid, isExternal = false)

    val outputs = runCatching {
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
    }.getOrDefault(emptyArray())

    // 1. Bluetooth (A2DP / SCO / LE Audio)
    val btDevice = outputs.firstOrNull { dev ->
        dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                (dev.type == AudioDeviceInfo.TYPE_BLE_HEADSET || dev.type == AudioDeviceInfo.TYPE_BLE_SPEAKER))
    }
    if (btDevice != null) {
        val btName = btDevice.productName?.toString()?.trim().orEmpty()
        return AudioOutputRoute(
            label = if (btName.isNotBlank() && !btName.equals("SM-A127F", ignoreCase = true)) btName else "دستگاه بلوتوث",
            icon = Icons.Rounded.BluetoothAudio,
            isExternal = true,
        )
    }

    // 2. Wired / USB headphones
    val wiredDevice = outputs.firstOrNull { dev ->
        dev.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            dev.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            dev.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
            dev.type == AudioDeviceInfo.TYPE_USB_DEVICE
    }
    if (wiredDevice != null) {
        val name = wiredDevice.productName?.toString()?.trim().orEmpty()
        val label = if (wiredDevice.type == AudioDeviceInfo.TYPE_USB_HEADSET && name.isNotBlank()) name else "هدفون سیمی"
        return AudioOutputRoute(
            label = label,
            icon = Icons.Rounded.Headphones,
            isExternal = true,
        )
    }

    // 3. Default phone speaker
    return AudioOutputRoute("بلندگوی گوشی", Icons.Rounded.PhoneAndroid, isExternal = false)
}

@Composable
fun rememberAudioOutputRoute(): AudioOutputRoute {
    val context = LocalContext.current
    var route by remember(context) { mutableStateOf(resolveCurrentAudioOutputRoute(context)) }

    DisposableEffect(context) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                route = resolveCurrentAudioOutputRoute(context)
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                route = resolveCurrentAudioOutputRoute(context)
            }
        }
        runCatching {
            audioManager?.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        }
        onDispose {
            runCatching { audioManager?.unregisterAudioDeviceCallback(callback) }
        }
    }

    return route
}

@Composable
fun AudioOutputBadge(
    route: AudioOutputRoute,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val tint = if (route.isExternal) accent else Color.White.copy(alpha = 0.72f)
    val bg = if (route.isExternal) accent.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.08f)
    val borderColor = if (route.isExternal) accent.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.12f)
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, borderColor, CircleShape)
            .padding(horizontal = 10.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = route.icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(13.dp),
        )
        Text(
            text = route.label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            fontWeight = if (route.isExternal) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
