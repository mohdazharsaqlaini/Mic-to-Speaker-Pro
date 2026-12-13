package com.azharprojects.mictospeakerpro

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager

data class AudioDeviceItem(
    val id: Int,
    val name: String,
    val subtitle: String,
    val deviceInfo: AudioDeviceInfo?
)

class AudioDeviceHelper(context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    var onDevicesChanged: (() -> Unit)? = null

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            onDevicesChanged?.invoke()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            onDevicesChanged?.invoke()
        }
    }

    fun registerListener() {
        audioManager.registerAudioDeviceCallback(deviceCallback, null)
    }

    fun unregisterListener() {
        audioManager.unregisterAudioDeviceCallback(deviceCallback)
    }

    fun getAvailableInputDevices(): List<AudioDeviceItem> {
        val devices = audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
        val result = mutableListOf<AudioDeviceItem>()

        for (device in devices) {
            val item = mapInputDevice(device)
            if (item != null && result.none { it.name == item.name }) {
                result.add(item)
            }
        }

        if (result.isEmpty()) {
            result.add(AudioDeviceItem(-1, "Phone Microphone", "Built-in • Default", null))
        }
        return result
    }

    fun getAvailableOutputDevices(): List<AudioDeviceItem> {
        val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val result = mutableListOf<AudioDeviceItem>()

        for (device in devices) {
            val item = mapOutputDevice(device)
            if (item != null && result.none { it.name == item.name }) {
                result.add(item)
            }
        }

        if (result.isEmpty()) {
            result.add(AudioDeviceItem(-1, "Phone Speaker", "Built-in • Default", null))
        }
        return result
    }

    private fun mapInputDevice(info: AudioDeviceInfo): AudioDeviceItem? {
        val productName = info.productName?.toString()?.takeIf { it.isNotBlank() }
        return when (info.type) {
            AudioDeviceInfo.TYPE_BUILTIN_MIC ->
                AudioDeviceItem(info.id, "Phone Microphone", "Built-in", info)

            AudioDeviceInfo.TYPE_WIRED_HEADSET ->
                AudioDeviceItem(info.id, productName ?: "Wired External Mic", "3.5mm Jack / Y-Splitter", info)

            AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET ->
                AudioDeviceItem(info.id, productName ?: "USB Microphone", "USB Audio", info)

            else -> null
        }
    }

    private fun mapOutputDevice(info: AudioDeviceInfo): AudioDeviceItem? {
        val productName = info.productName?.toString()?.takeIf { it.isNotBlank() }
        return when (info.type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER ->
                AudioDeviceItem(info.id, "Phone Speaker", "Built-in", info)

            AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES ->
                AudioDeviceItem(info.id, productName ?: "Wired Speaker / AUX", "3.5mm Jack / Y-Splitter", info)

            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ->
                AudioDeviceItem(info.id, productName ?: "Bluetooth Speaker", "Bluetooth Audio", info)

            AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET ->
                AudioDeviceItem(info.id, productName ?: "USB Speaker / DAC", "USB Audio", info)

            else -> null
        }
    }
}
