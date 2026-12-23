package com.shiftiron.app.ui

import android.media.AudioDeviceInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RestAudioRouteTest {
    @Test
    fun phoneSpeakerWhenNothingPersonalIsConnected() {
        val route = RestAudioRoute.routeFor(setOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER))
        assertEquals(RestSpeakerPolicy.PhoneSpeaker, route.policy)
        assertEquals(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, route.deviceType)
    }

    @Test
    fun connectedOutputBeatsThePhoneSpeaker() {
        val personal = intArrayOf(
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
        for (type in personal) {
            val route = RestAudioRoute.routeFor(
                setOf(
                    type,
                    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
                    AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
                ),
            )
            assertEquals(type, route.deviceType)
            assertEquals(RestSpeakerPolicy.Personal, route.policy)
        }
    }

    @Test
    fun wiredHeadphonesWinOverBluetooth() {
        val route = RestAudioRoute.routeFor(
            setOf(
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
            ),
        )
        assertEquals(AudioDeviceInfo.TYPE_WIRED_HEADPHONES, route.deviceType)
        assertEquals(RestSpeakerPolicy.Personal, route.policy)
    }

    @Test
    fun musicBluetoothWinsOverTheCallLink() {
        val route = RestAudioRoute.routeFor(
            setOf(
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
            ),
        )
        assertEquals(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, route.deviceType)
    }

    @Test
    fun earpieceIsNotThePhoneSpeaker() {
        val route = RestAudioRoute.routeFor(setOf(AudioDeviceInfo.TYPE_BUILTIN_EARPIECE))
        assertEquals(RestSpeakerPolicy.System, route.policy)
        assertNull(route.deviceType)
    }

    @Test
    fun noOutputsLeavesRoutingToTheSystem() {
        val route = RestAudioRoute.routeFor(emptySet())
        assertEquals(RestSpeakerPolicy.System, route.policy)
        assertNull(route.deviceType)
    }
}
