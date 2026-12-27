package io.github.rosale137.happysilentroommate.audio

import android.annotation.SuppressLint
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate

/** Which microphone the app listens with. */
enum class MicChoice {
    /** Android decides: usually the phone's own, a plugged-in headset takes over. */
    Automatic,

    /** Always the phone's built-in microphone. */
    Phone,

    /** A wired or USB headset microphone. */
    Headset,

    /**
     * A Bluetooth headset or speakerphone with a microphone, e.g. placed where the noise matters.
     * Experimental: it needs the device's call connection (lower quality, no music on it meanwhile,
     * its battery drains faster).
     */
    Bluetooth,
}

/** What kind of microphone records: shown as a symbol next to the number. */
enum class MicKind {
    Phone, Headset, Bluetooth;

    companion object {
        @SuppressLint("InlinedApi")
        fun of(device: AudioDeviceInfo?): MicKind = when (device?.type) {
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLE_HEADSET -> Bluetooth
            AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE -> Headset
            else -> Phone
        }

        /** The kind a [MicTarget.key] stands for; automatic counts as the phone's until known. */
        fun ofKey(key: String): MicKind = when {
            key == MicTarget.HEADSET -> Headset
            MicTarget.bluetoothName(key) != null -> Bluetooth
            else -> Phone
        }
    }
}

/**
 * The microphone actually used for a [MicChoice] right now.
 *
 * @param key names the microphone for its saved values: "Automatic", "Phone", "Headset", or
 *   "Bluetooth:" plus the device name, so each Bluetooth device keeps its own.
 * @param standIn the wanted microphone is not connected and the phone's is used instead.
 */
data class MicTarget(val choice: MicChoice, val key: String, val standIn: Boolean) {
    val bluetoothName: String? get() = bluetoothName(key)

    companion object {
        const val AUTOMATIC = "Automatic"
        const val PHONE = "Phone"
        const val HEADSET = "Headset"
        const val BLUETOOTH_PREFIX = "Bluetooth:"

        fun bluetoothName(key: String): String? = key.removePrefix(BLUETOOTH_PREFIX).takeIf { key.startsWith(BLUETOOTH_PREFIX) }
    }
}

/**
 * Finds the input device for a [MicTarget] and, for Bluetooth, opens the call connection. Call
 * [open] before recording and [close] afterwards; [close] puts the audio settings back.
 */
internal class MicRoute(private val audio: AudioManager, private val target: MicTarget) {

    /** The input to prefer when recording, or null to let Android decide. */
    var device: AudioDeviceInfo? = null
        private set

    private var modeBefore: Int? = null
    private var communicationDeviceSet = false
    private var scoStarted = false

    fun open() {
        val inputs = audio.getDevices(AudioManager.GET_DEVICES_INPUTS)
        device = when {
            target.key == MicTarget.AUTOMATIC -> null
            target.key == MicTarget.HEADSET -> inputs.firstOrNull { it.type in HEADSET_TYPES }
            target.bluetoothName != null -> openBluetooth(inputs)
            else -> inputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC }
        }
    }

    private fun openBluetooth(inputs: Array<AudioDeviceInfo>): AudioDeviceInfo? {
        val headset = bluetoothDevice(audio) ?: return null
        // The headset's microphone is only reachable through its call connection.
        modeBefore = audio.mode
        audio.mode = AudioManager.MODE_IN_COMMUNICATION
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            communicationDeviceSet = audio.setCommunicationDevice(headset)
            return inputs.firstOrNull { it.type == headset.type }
        }
        @Suppress("DEPRECATION")
        audio.startBluetoothSco()
        @Suppress("DEPRECATION")
        audio.isBluetoothScoOn = true
        scoStarted = true
        return headset
    }

    fun close() {
        if (communicationDeviceSet && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) audio.clearCommunicationDevice()
        if (scoStarted) {
            @Suppress("DEPRECATION")
            audio.isBluetoothScoOn = false
            @Suppress("DEPRECATION")
            audio.stopBluetoothSco()
        }
        modeBefore?.let { audio.mode = it }
        communicationDeviceSet = false
        scoStarted = false
        modeBefore = null
    }

    companion object {
        /** Which microphone [choice] means right now, without changing anything. */
        fun resolve(audio: AudioManager, choice: MicChoice): MicTarget {
            val phone = MicTarget(choice, MicTarget.PHONE, standIn = choice != MicChoice.Phone)
            return when (choice) {
                MicChoice.Automatic -> MicTarget(choice, MicTarget.AUTOMATIC, standIn = false)
                MicChoice.Phone -> phone
                MicChoice.Headset ->
                    if (audio.getDevices(AudioManager.GET_DEVICES_INPUTS).any { it.type in HEADSET_TYPES }) {
                        MicTarget(choice, MicTarget.HEADSET, standIn = false)
                    } else {
                        phone
                    }
                MicChoice.Bluetooth -> bluetoothDevice(audio)?.let {
                    MicTarget(choice, MicTarget.BLUETOOTH_PREFIX + it.productName, standIn = false)
                } ?: phone
            }
        }

        /** Emits once at the start and again whenever a microphone or headset comes or goes. */
        fun deviceChanges(audio: AudioManager): Flow<Unit> = callbackFlow {
            val callback = object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                    trySend(Unit)
                }

                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                    trySend(Unit)
                }
            }
            audio.registerAudioDeviceCallback(callback, null)
            trySend(Unit)
            awaitClose { audio.unregisterAudioDeviceCallback(callback) }
        }.conflate()

        /** A connected Bluetooth headset or speakerphone with a microphone. */
        private fun bluetoothDevice(audio: AudioManager): AudioDeviceInfo? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audio.availableCommunicationDevices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                }
            } else {
                audio.getDevices(AudioManager.GET_DEVICES_INPUTS)
                    .firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }
            }

        // TYPE_USB_HEADSET is from Android 8; the number is the same on older versions, where
        // such a device simply never shows up.
        @SuppressLint("InlinedApi")
        private val HEADSET_TYPES = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE,
        )
    }
}
