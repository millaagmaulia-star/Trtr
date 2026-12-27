package com.example.audio

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.AudioEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AudioDeviceStatus(
    val deviceName: String = "Built-in Speaker / Mic",
    val isUsbSoundcard: Boolean = false,
    val sampleRate: Int = 48000,
    val bufferSizeFrames: Int = 96,
    val estimatedLatencyMs: Float = 5.3f,
    val channelCount: Int = 2
)

class UsbAudioDetector(private val context: Context) {
    private val TAG = "UsbAudioDetector"
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _deviceStatus = MutableStateFlow(AudioDeviceStatus())
    val deviceStatus: StateFlow<AudioDeviceStatus> = _deviceStatus.asStateFlow()

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            Log.i(TAG, "Audio devices added: ${addedDevices?.size ?: 0}")
            evaluateDevices()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            Log.i(TAG, "Audio devices removed: ${removedDevices?.size ?: 0}")
            evaluateDevices()
        }
    }

    fun start() {
        audioManager.registerAudioDeviceCallback(deviceCallback, Handler(Looper.getMainLooper()))
        evaluateDevices()
    }

    fun stop() {
        audioManager.unregisterAudioDeviceCallback(deviceCallback)
    }

    private fun evaluateDevices() {
        val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        var foundUsb = false
        var usbName = "USB Audio Interface"
        var deviceId = -1

        for (device in devices) {
            val type = device.type
            if (type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && type == AudioDeviceInfo.TYPE_USB_ACCESSORY)
            ) {
                foundUsb = true
                usbName = if (device.productName.isNotEmpty()) device.productName.toString() else "USB OTG Soundcard"
                deviceId = device.id
                break
            }
        }

        if (foundUsb) {
            Log.i(TAG, "USB Soundcard detected: $usbName (ID: $deviceId). Routing audio to USB interface.")
            AudioEngine.setAudioDeviceId(deviceId)
            _deviceStatus.value = AudioDeviceStatus(
                deviceName = usbName,
                isUsbSoundcard = true,
                sampleRate = 48000,
                bufferSizeFrames = 96,
                estimatedLatencyMs = 4.8f,
                channelCount = 2
            )
        } else {
            // Check for wired headset or fallback to low-latency built-in device
            val isHeadset = devices.any { it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET || it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES }
            val name = if (isHeadset) "Wired Studio Headset (Low-Latency)" else "Built-in Pro Audio (48kHz)"
            _deviceStatus.value = AudioDeviceStatus(
                deviceName = name,
                isUsbSoundcard = false,
                sampleRate = 48000,
                bufferSizeFrames = 128,
                estimatedLatencyMs = 6.2f,
                channelCount = 2
            )
        }
    }
}
