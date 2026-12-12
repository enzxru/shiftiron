package com.shiftiron.app.ui

import android.media.AudioDeviceInfo

/**
 * Where the rest chime should play.
 *
 * A connected headset or Bluetooth output wins. The phone speaker is used only
 * when none of those is present. The earpiece is never chosen, and this choice
 * does not turn speakerphone on.
 */
internal enum class RestSpeakerPolicy {
    Personal,
    PhoneSpeaker,
    System,
}

internal data class RestRoute(
    val deviceType: Int?,
    val policy: RestSpeakerPolicy,
)

internal object RestAudioRoute {
    private val personalPriority = listOf(
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_HEARING_AID,
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLE_SPEAKER,
        AudioDeviceInfo.TYPE_BLE_BROADCAST,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
    )

    fun routeFor(outputTypes: Set<Int>): RestRoute {
        personalPriority.firstOrNull { it in outputTypes }?.let { type ->
            return RestRoute(type, RestSpeakerPolicy.Personal)
        }
        if (AudioDeviceInfo.TYPE_BUILTIN_SPEAKER in outputTypes) {
            return RestRoute(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, RestSpeakerPolicy.PhoneSpeaker)
        }
        if (AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE in outputTypes) {
            return RestRoute(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE, RestSpeakerPolicy.PhoneSpeaker)
        }
        return RestRoute(null, RestSpeakerPolicy.System)
    }
}
