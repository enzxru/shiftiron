package com.shiftiron.app.wear

import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import com.shiftiron.sync.WatchLog
import com.shiftiron.sync.WearPaths

class WatchCommandService : WearableListenerService() {
    override fun onMessageReceived(event: MessageEvent) {
        when (event.path) {
            WearPaths.LOG_SET -> {
                val log = WatchLog.decode(event.data) ?: return
                WearBridge.onWatchLog(applicationContext, log)
            }
            WearPaths.REFRESH -> WearBridge.onRefresh(applicationContext)
        }
    }
}
