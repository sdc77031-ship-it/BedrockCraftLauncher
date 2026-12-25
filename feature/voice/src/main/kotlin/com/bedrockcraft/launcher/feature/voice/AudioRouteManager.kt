package com.bedrockcraft.launcher.feature.voice

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import com.bedrockcraft.launcher.core.model.AudioOutputDevice
import com.bedrockcraft.launcher.core.model.AudioOutputDeviceType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manages real Android audio output routing (Speaker, Earpiece, Wired Headset, Bluetooth SCO/BLE)
 * for low-latency VoIP communication. Uses API 31+ `setCommunicationDevice` with graceful fallback.
 */
class AudioRouteManager(private val context: Context) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _devices = MutableStateFlow<List<AudioOutputDevice>>(emptyList())
    val devices: StateFlow<List<AudioOutputDevice>> = _devices.asStateFlow()

    private val _selectedDevice = MutableStateFlow<AudioOutputDevice?>(null)
    val selectedDevice: StateFlow<AudioOutputDevice?> = _selectedDevice.asStateFlow()

    private var active = false
    private var previousMode = AudioManager.MODE_NORMAL
    private var preferredDeviceId: Int? = null

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refreshDevices()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refreshDevices()
        }
    }

    private val scoReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refreshDevices()
        }
    }

    fun startCommunicationAudio() {
        if (active) return
        active = true
        previousMode = audioManager.mode
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        audioManager.registerAudioDeviceCallback(deviceCallback, null)
        runCatching {
            val filter = IntentFilter(AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(scoReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                context.registerReceiver(scoReceiver, filter)
            }
        }
        refreshDevices()
        // Prefer Bluetooth or wired headset, otherwise speakerphone for gaming comfort
        val defaultPick = _devices.value.firstOrNull { it.type == AudioOutputDeviceType.BLUETOOTH }
            ?: _devices.value.firstOrNull { it.type == AudioOutputDeviceType.WIRED_HEADSET }
            ?: _devices.value.firstOrNull { it.type == AudioOutputDeviceType.SPEAKER }
            ?: _devices.value.firstOrNull()
        if (defaultPick != null) selectDevice(defaultPick.id)
    }

    fun stopCommunicationAudio() {
        if (!active) return
        active = false
        runCatching { audioManager.unregisterAudioDeviceCallback(deviceCallback) }
        runCatching { context.unregisterReceiver(scoReceiver) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { audioManager.clearCommunicationDevice() }
        } else {
            @Suppress("DEPRECATION")
            runCatching {
                audioManager.stopBluetoothSco()
                audioManager.isBluetoothScoOn = false
                audioManager.isSpeakerphoneOn = false
            }
        }
        runCatching { audioManager.mode = previousMode }
        preferredDeviceId = null
        refreshDevices()
    }

    fun refreshDevices() {
        val list = mutableListOf<AudioOutputDevice>()
        val rawDevices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val seenTypes = mutableSetOf<AudioOutputDeviceType>()

        for (d in rawDevices) {
            val mappedType = when (d.type) {
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> AudioOutputDeviceType.SPEAKER
                AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> AudioOutputDeviceType.EARPIECE
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_USB_HEADSET -> AudioOutputDeviceType.WIRED_HEADSET
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_BLE_HEADSET -> AudioOutputDeviceType.BLUETOOTH
                else -> null
            } ?: continue

            if (mappedType == AudioOutputDeviceType.SPEAKER || mappedType == AudioOutputDeviceType.EARPIECE) {
                if (!seenTypes.add(mappedType)) continue
            }
            val label = when (mappedType) {
                AudioOutputDeviceType.SPEAKER -> "Speaker"
                AudioOutputDeviceType.EARPIECE -> "Earpiece"
                AudioOutputDeviceType.WIRED_HEADSET -> d.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Wired Headset"
                AudioOutputDeviceType.BLUETOOTH -> d.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Bluetooth"
            }
            list.add(
                AudioOutputDevice(
                    id = d.id,
                    name = label,
                    type = mappedType,
                    isSelected = d.id == preferredDeviceId
                )
            )
        }
        if (list.none { it.isSelected } && list.isNotEmpty()) {
            val first = list.first()
            list[0] = first.copy(isSelected = true)
        }
        _devices.value = list
        _selectedDevice.value = list.firstOrNull { it.isSelected }
    }

    fun selectDevice(deviceId: Int) {
        preferredDeviceId = deviceId
        val rawDevices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val target = rawDevices.firstOrNull { it.id == deviceId }
        if (target != null && active) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching {
                    val commDevices = audioManager.availableCommunicationDevices
                    val match = commDevices.firstOrNull { it.id == target.id }
                        ?: commDevices.firstOrNull { it.type == target.type }
                    if (match != null) audioManager.setCommunicationDevice(match)
                }
            } else {
                @Suppress("DEPRECATION")
                when (target.type) {
                    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> {
                        audioManager.stopBluetoothSco()
                        audioManager.isBluetoothScoOn = false
                        audioManager.isSpeakerphoneOn = true
                    }
                    AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
                    AudioDeviceInfo.TYPE_WIRED_HEADSET,
                    AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> {
                        audioManager.stopBluetoothSco()
                        audioManager.isBluetoothScoOn = false
                        audioManager.isSpeakerphoneOn = false
                    }
                    AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> {
                        audioManager.isSpeakerphoneOn = false
                        audioManager.startBluetoothSco()
                        audioManager.isBluetoothScoOn = true
                    }
                    else -> {}
                }
            }
        }
        refreshDevices()
    }
}
