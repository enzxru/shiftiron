package com.shiftiron.app.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.annotation.RequiresApi
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

object RestAlert {
    suspend fun play(context: Context) {
        val app = context.applicationContext
        vibrate(app)
        try {
            playChime(app)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: RuntimeException) {
            // Vibration already fired. A missing tone should not fail the rest timer.
        }
    }

    private suspend fun playChime(context: Context) {
        val audioManager = context.getSystemService(AudioManager::class.java) ?: return
        val attributes = mediaAttributes()
        val focus = requestFocus(audioManager, attributes)
        try {
            val played = try {
                playTracked(audioManager, attributes)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: RuntimeException) {
                false
            }
            if (!played) {
                playMediaTone()
            }
        } finally {
            abandonFocus(audioManager, focus)
        }
    }

    /**
     * Plays on the media stream and pins the track to the connected headset,
     * or to the phone speaker when nothing is connected. A connection change
     * during the tone moves that same track. Speakerphone mode is not changed.
     */
    private suspend fun playTracked(audioManager: AudioManager, attributes: AudioAttributes): Boolean {
        val pcm = chimePcm()
        val track = newTrack(attributes, pcm) ?: return false
        val route = LiveRoute(audioManager, track)
        var registered = false
        try {
            audioManager.registerAudioDeviceCallback(route, Handler(Looper.getMainLooper()))
            registered = true
            route.apply()
            track.play()
            delay(chimeDurationMs(pcm.size) + OUTPUT_DRAIN_MS)
            return true
        } finally {
            route.open = false
            if (registered) {
                runCatching { audioManager.unregisterAudioDeviceCallback(route) }
            }
            runCatching { track.release() }
        }
    }

    private fun pin(track: AudioTrack, devices: Array<out AudioDeviceInfo>) {
        val sinks = devices.filter { it.isSink }
        val route = RestAudioRoute.routeFor(sinks.map { it.type }.toSet())
        val device = route.deviceType?.let { type -> sinks.firstOrNull { it.type == type } }
        // The phone speaker is only in [route] when no headset or Bluetooth output is connected.
        val applied = device != null && track.setPreferredDevice(device)
        if (!applied) {
            track.setPreferredDevice(null)
        }
    }

    private fun newTrack(attributes: AudioAttributes, pcm: ShortArray): AudioTrack? {
        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(pcm.size * Short.SIZE_BYTES)
                .build()
        } catch (_: RuntimeException) {
            return null
        }
        if (track.state != AudioTrack.STATE_INITIALIZED) {
            track.release()
            return null
        }
        val written = track.write(pcm, 0, pcm.size)
        if (written != pcm.size) {
            track.release()
            return null
        }
        track.setVolume(1f)
        return track
    }

    private suspend fun playMediaTone() {
        val tone = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 100) }.getOrNull() ?: return
        try {
            tone.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 420)
            delay(480)
            tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 280)
            delay(320)
        } finally {
            runCatching { tone.release() }
        }
    }

    private fun mediaAttributes(): AudioAttributes {
        return AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
    }

    private fun requestFocus(audioManager: AudioManager, attributes: AudioAttributes): Any? {
        if (Build.VERSION.SDK_INT >= 26) {
            return requestFocusApi26(audioManager, attributes)
        }
        @Suppress("DEPRECATION")
        audioManager.requestAudioFocus(
            null,
            AudioManager.STREAM_MUSIC,
            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK,
        )
        return null
    }

    @RequiresApi(26)
    private fun requestFocusApi26(audioManager: AudioManager, attributes: AudioAttributes): AudioFocusRequest {
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attributes)
            .build()
        audioManager.requestAudioFocus(request)
        return request
    }

    private fun abandonFocus(audioManager: AudioManager, token: Any?) {
        if (Build.VERSION.SDK_INT >= 26) {
            abandonFocusApi26(audioManager, token)
            return
        }
        @Suppress("DEPRECATION")
        audioManager.abandonAudioFocus(null)
    }

    @RequiresApi(26)
    private fun abandonFocusApi26(audioManager: AudioManager, token: Any?) {
        val request = token as? AudioFocusRequest ?: return
        audioManager.abandonAudioFocusRequest(request)
    }

    private fun chimePcm(): ShortArray {
        val first = tone(880.0, 420)
        val second = tone(1320.0, 280)
        val gap = SAMPLE_RATE * 60 / 1000
        val pcm = ShortArray(first.size + gap + second.size)
        first.copyInto(pcm, 0)
        second.copyInto(pcm, first.size + gap)
        return pcm
    }

    private fun tone(frequencyHz: Double, durationMs: Int): ShortArray {
        val count = SAMPLE_RATE * durationMs / 1000
        val attack = SAMPLE_RATE * 12 / 1000
        val release = SAMPLE_RATE * 28 / 1000
        val pcm = ShortArray(count)
        for (i in 0 until count) {
            val envelope = when {
                i < attack -> i.toFloat() / attack
                i >= count - release -> (count - i).toFloat() / release
                else -> 1f
            }
            val angle = 2.0 * PI * frequencyHz * i / SAMPLE_RATE
            pcm[i] = (sin(angle) * envelope * 0.85 * Short.MAX_VALUE).toInt().toShort()
        }
        return pcm
    }

    private fun chimeDurationMs(frames: Int): Long = frames * 1000L / SAMPLE_RATE

    private class LiveRoute(
        private val audioManager: AudioManager,
        private val track: AudioTrack,
    ) : AudioDeviceCallback() {
        @Volatile var open: Boolean = true

        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) = apply()

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) = apply()

        fun apply() {
            if (!open) return
            try {
                pin(track, audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS))
            } catch (_: RuntimeException) {
                // Devices can change as the track is released.
            }
        }
    }

    private fun vibrate(context: Context) {
        val vibrator = if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } ?: return
        val pattern = longArrayOf(0, 250, 120, 250)
        when {
            Build.VERSION.SDK_INT >= 33 -> vibrateApi33(vibrator, pattern)
            Build.VERSION.SDK_INT >= 26 -> {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                @Suppress("DEPRECATION")
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1), attrs)
            }
            else -> {
                @Suppress("DEPRECATION")
                vibrator.vibrate(pattern, -1)
            }
        }
    }

    @RequiresApi(33)
    private fun vibrateApi33(vibrator: Vibrator, pattern: LongArray) {
        val attrs = android.os.VibrationAttributes.Builder()
            .setUsage(android.os.VibrationAttributes.USAGE_ALARM)
            .build()
        vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1), attrs)
    }

    private const val SAMPLE_RATE = 44_100
    private const val OUTPUT_DRAIN_MS = 400L
}
