package com.example.midi

import android.content.Context
import android.content.pm.PackageManager
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiManager
import android.media.midi.MidiOutputPort
import android.media.midi.MidiReceiver
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.AudioEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class MidiHandler(private val context: Context) {
    private val TAG = "MidiHandler"
    private var midiManager: MidiManager? = null
    private val openDevices = mutableListOf<MidiDevice>()
    private val openPorts = mutableListOf<MidiOutputPort>()

    private val _midiDeviceStatus = MutableStateFlow("No MIDI Controller Connected")
    val midiDeviceStatus: StateFlow<String> = _midiDeviceStatus.asStateFlow()

    private val deviceCallback = object : MidiManager.DeviceCallback() {
        override fun onDeviceAdded(device: MidiDeviceInfo?) {
            Log.i(TAG, "MIDI device connected: ${device?.properties?.getString(MidiDeviceInfo.PROPERTY_NAME)}")
            scanAndOpenMidiDevices()
        }

        override fun onDeviceRemoved(device: MidiDeviceInfo?) {
            Log.i(TAG, "MIDI device disconnected: ${device?.properties?.getString(MidiDeviceInfo.PROPERTY_NAME)}")
            scanAndOpenMidiDevices()
        }
    }

    fun start() {
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_MIDI)) {
            _midiDeviceStatus.value = "Hardware MIDI not supported on device"
            return
        }

        midiManager = context.getSystemService(Context.MIDI_SERVICE) as? MidiManager
        if (midiManager == null) {
            _midiDeviceStatus.value = "MIDI Service unavailable"
            return
        }

        midiManager?.registerDeviceCallback(deviceCallback, Handler(Looper.getMainLooper()))
        scanAndOpenMidiDevices()
    }

    fun stop() {
        midiManager?.unregisterDeviceCallback(deviceCallback)
        closeAllDevices()
    }

    private fun closeAllDevices() {
        openPorts.forEach {
            try { it.close() } catch (e: Exception) { Log.w(TAG, "Error closing MIDI port", e) }
        }
        openPorts.clear()

        openDevices.forEach {
            try { it.close() } catch (e: Exception) { Log.w(TAG, "Error closing MIDI device", e) }
        }
        openDevices.clear()
    }

    private fun scanAndOpenMidiDevices() {
        closeAllDevices()
        val devices = midiManager?.devices ?: emptyArray()

        if (devices.isEmpty()) {
            _midiDeviceStatus.value = "Virtual Keyboard Active (No USB/BT MIDI)"
            return
        }

        val deviceNames = mutableListOf<String>()

        for (deviceInfo in devices) {
            val name = deviceInfo.properties.getString(MidiDeviceInfo.PROPERTY_NAME) ?: "USB/BT MIDI Keyboard"
            val manufacturer = deviceInfo.properties.getString(MidiDeviceInfo.PROPERTY_MANUFACTURER) ?: ""
            val fullName = if (manufacturer.isNotEmpty()) "$manufacturer $name" else name
            deviceNames.add(fullName)

            midiManager?.openDevice(deviceInfo, { midiDevice ->
                if (midiDevice != null) {
                    openDevices.add(midiDevice)
                    // Connect to all output ports (data coming FROM the hardware keyboard into rsDAWroid)
                    for (portIndex in 0 until deviceInfo.outputPortCount) {
                        val outputPort = midiDevice.openOutputPort(portIndex)
                        if (outputPort != null) {
                            openPorts.add(outputPort)
                            outputPort.connect(MidiDataReceiver())
                            Log.i(TAG, "Connected to MIDI port $portIndex on $fullName")
                        }
                    }
                }
            }, Handler(Looper.getMainLooper()))
        }

        _midiDeviceStatus.value = "Connected: ${deviceNames.joinToString(", ")}"
    }

    // Direct trigger from on-screen touch keyboard
    fun triggerNoteOn(note: Int, velocity: Float = 0.85f) {
        AudioEngine.synthNoteOn(note, velocity)
    }

    fun triggerNoteOff(note: Int) {
        AudioEngine.synthNoteOff(note)
    }

    private inner class MidiDataReceiver : MidiReceiver() {
        private var runningStatus: Int = 0

        override fun onSend(msg: ByteArray?, offset: Int, count: Int, timestamp: Long) {
            if (msg == null || count <= 0) return

            var index = offset
            val endIndex = offset + count

            while (index < endIndex) {
                var status = msg[index].toInt() and 0xFF

                if (status >= 0x80) {
                    runningStatus = status
                    index++
                } else {
                    // Running status
                    status = runningStatus
                }

                val command = status and 0xF0

                when (command) {
                    0x90 -> { // Note On
                        if (index + 1 < endIndex) {
                            val note = msg[index].toInt() and 0x7F
                            val velocity = msg[index + 1].toInt() and 0x7F
                            index += 2
                            if (velocity > 0) {
                                AudioEngine.synthNoteOn(note, velocity / 127.0f)
                            } else {
                                AudioEngine.synthNoteOff(note)
                            }
                        } else break
                    }
                    0x80 -> { // Note Off
                        if (index + 1 < endIndex) {
                            val note = msg[index].toInt() and 0x7F
                            index += 2
                            AudioEngine.synthNoteOff(note)
                        } else break
                    }
                    0xB0 -> { // Control Change
                        if (index + 1 < endIndex) {
                            val controller = msg[index].toInt() and 0x7F
                            val value = msg[index + 1].toInt() and 0x7F
                            index += 2
                            // CC 74 = Filter Cutoff
                            if (controller == 74) {
                                val cutoffHz = 80f + (value / 127f) * 16000f
                                AudioEngine.setSynthCutoff(cutoffHz)
                            }
                        } else break
                    }
                    else -> {
                        // Skip unhandled bytes
                        index++
                    }
                }
            }
        }
    }
}
