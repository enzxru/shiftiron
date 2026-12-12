package com.shiftiron.app

import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.WearableListenerService
import com.shiftiron.sync.WearPaths

class WorkoutListenerService : WearableListenerService() {
    override fun onDataChanged(events: DataEventBuffer) {
        events.forEach { event ->
            if (event.type != DataEvent.TYPE_CHANGED) return@forEach
            val item = event.dataItem
            if (item.uri.path != WearPaths.WORKOUT) return@forEach
            val json = DataMapItem.fromDataItem(item).dataMap.getString(WearPaths.PAYLOAD)
            if (!json.isNullOrBlank()) WatchStore.update(json)
        }
    }
}
