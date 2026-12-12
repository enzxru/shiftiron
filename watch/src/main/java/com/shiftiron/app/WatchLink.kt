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
import com.shiftiron.sync.WatchLog
import com.shiftiron.sync.WatchWorkout
import com.shiftiron.sync.WearPaths
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.tasks.await

object WatchStore {
    val workout = MutableStateFlow(WatchWorkout())

    fun update(json: String) {
        if (json.isBlank()) return
        workout.value = WatchWorkout.fromJson(json)
    }
}

object WatchLink {
    suspend fun open(context: Context) {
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
            val nodes = Wearable.getNodeClient(context).connectedNodes.await()
            val node = nodes.firstOrNull { it.isNearby } ?: nodes.firstOrNull() ?: return
            Wearable.getMessageClient(context).sendMessage(node.id, WearPaths.REFRESH, byteArrayOf()).await()
        }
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

    suspend fun log(context: Context, workout: WatchWorkout): String? {
        if (!workout.canLog || workout.setId.isBlank()) return "Nothing to log."
        return runCatching {
            val nodes = Wearable.getNodeClient(context).connectedNodes.await()
            val node = nodes.firstOrNull { it.isNearby } ?: nodes.firstOrNull()
                ?: return "Phone isn't connected."
            val payload = WatchLog(
                sessionId = workout.sessionId,
                exerciseId = workout.exerciseId,
                setId = workout.setId,
                restSeconds = workout.restSeconds,
            ).encode()
            Wearable.getMessageClient(context).sendMessage(node.id, WearPaths.LOG_SET, payload).await()
            null
        }.getOrElse { "Couldn't reach the phone." }
    }
}

fun buzz(context: Context) {
    val vibrator = if (Build.VERSION.SDK_INT >= 31) {
        context.getSystemService(VibratorManager::class.java).defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }
    vibrator.vibrate(VibrationEffect.createOneShot(280, VibrationEffect.DEFAULT_AMPLITUDE))
}
