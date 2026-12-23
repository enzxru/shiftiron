package com.shiftiron.app

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import com.shiftiron.sync.WatchFinishCommand
import com.shiftiron.sync.WatchLog
import com.shiftiron.sync.WatchRestCommand
import com.shiftiron.sync.WatchWorkout
import com.shiftiron.sync.WearPaths
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.tasks.await

enum class WatchConnection { SYNCING, CONNECTED, OFFLINE }

object WatchStore {
    val workout = MutableStateFlow(WatchWorkout())
    val connection = MutableStateFlow(WatchConnection.SYNCING)
    val lastSyncedEpoch = MutableStateFlow(0L)

    fun update(json: String) {
        if (json.isBlank()) return
        workout.value = WatchWorkout.fromJson(json)
        connection.value = WatchConnection.CONNECTED
        lastSyncedEpoch.value = System.currentTimeMillis()
    }
}

object WatchLink {
    suspend fun open(context: Context) {
        WatchStore.connection.value = WatchConnection.SYNCING
        runCatching {
            val client = Wearable.getDataClient(context)
            val buffer = client.dataItems.await()
            try {
                for (item in buffer) {
                    if (item.uri.path == WearPaths.WORKOUT) {
                        val json = DataMapItem.fromDataItem(item).dataMap.getString(WearPaths.PAYLOAD)
                        if (!json.isNullOrBlank()) WatchStore.update(json)
                    }
                }
            } finally {
                buffer.release()
            }
            val node = findPhoneNode(context)
            if (node == null) {
                WatchStore.connection.value = WatchConnection.OFFLINE
                return
            }
            Wearable.getMessageClient(context).sendMessage(node, WearPaths.REFRESH, byteArrayOf()).await()
            WatchStore.connection.value = WatchConnection.CONNECTED
        }.onFailure {
            WatchStore.connection.value = WatchConnection.OFFLINE
        }
    }

    suspend fun refresh(context: Context): String? {
        WatchStore.connection.value = WatchConnection.SYNCING
        return send(context, WearPaths.REFRESH, byteArrayOf())
    }

    fun listen(context: Context): DataClient.OnDataChangedListener {
        val listener = DataClient.OnDataChangedListener { events ->
            events.forEach { event ->
                if (event.type != DataEvent.TYPE_CHANGED) return@forEach
                val item = event.dataItem
                if (item.uri.path != WearPaths.WORKOUT) return@forEach
                val json = DataMapItem.fromDataItem(item).dataMap.getString(WearPaths.PAYLOAD)
                if (!json.isNullOrBlank()) WatchStore.update(json)
            }
        }
        Wearable.getDataClient(context).addListener(listener)
        return listener
    }

    fun stop(context: Context, listener: DataClient.OnDataChangedListener) {
        runCatching { Wearable.getDataClient(context).removeListener(listener) }
    }

    suspend fun log(context: Context, log: WatchLog): String? {
        if (log.sessionId.isBlank() || log.exerciseId.isBlank() || log.setId.isBlank()) {
            return "Nothing to log."
        }
        return send(context, WearPaths.LOG_SET, log.encode())
    }

    suspend fun adjustRest(context: Context, deltaSeconds: Int, skip: Boolean = false): String? {
        val payload = WatchRestCommand(deltaSeconds = deltaSeconds, skip = skip).encode()
        return send(context, WearPaths.REST_ADJUST, payload)
    }

    suspend fun startSession(context: Context): String? {
        return send(context, WearPaths.START_SESSION, byteArrayOf())
    }

    suspend fun finishSession(context: Context, sessionId: String): String? {
        if (sessionId.isBlank()) return "No active session."
        return send(context, WearPaths.FINISH_SESSION, WatchFinishCommand(sessionId).encode())
    }

    private suspend fun send(context: Context, path: String, payload: ByteArray): String? {
        return runCatching {
            val node = findPhoneNode(context) ?: run {
                WatchStore.connection.value = WatchConnection.OFFLINE
                return "Phone isn't connected."
            }
            Wearable.getMessageClient(context).sendMessage(node, path, payload).await()
            WatchStore.connection.value = WatchConnection.CONNECTED
            null
        }.getOrElse {
            WatchStore.connection.value = WatchConnection.OFFLINE
            "Couldn't reach the phone."
        }
    }

    private suspend fun findPhoneNode(context: Context): String? {
        val nodes = Wearable.getNodeClient(context).connectedNodes.await()
        return (nodes.firstOrNull { it.isNearby } ?: nodes.firstOrNull())?.id
    }
}

private fun vibratorFor(context: Context): Vibrator? {
    return runCatching {
        if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }.getOrNull()
}

fun buzzRestDone(context: Context) {
    val vibrator = vibratorFor(context) ?: return
    val timings = longArrayOf(0, 180, 100, 180, 100, 260)
    val amplitudes = intArrayOf(0, 210, 0, 225, 0, 255)
    runCatching {
        vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
    }.onFailure {
        vibrator.vibrate(VibrationEffect.createOneShot(320, VibrationEffect.DEFAULT_AMPLITUDE))
    }
}

fun buzzSuccess(context: Context) {
    val vibrator = vibratorFor(context) ?: return
    val timings = longArrayOf(0, 45, 55, 70)
    val amplitudes = intArrayOf(0, 160, 0, 220)
    runCatching {
        vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
    }.onFailure {
        vibrator.vibrate(VibrationEffect.createOneShot(70, VibrationEffect.DEFAULT_AMPLITUDE))
    }
}

fun buzzTick(context: Context) {
    val vibrator = vibratorFor(context) ?: return
    runCatching {
        vibrator.vibrate(VibrationEffect.createOneShot(22, 110))
    }
}
