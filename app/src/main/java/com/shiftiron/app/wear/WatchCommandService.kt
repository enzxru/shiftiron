package com.shiftiron.app.wear

import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import com.shiftiron.sync.WatchFinishCommand
import com.shiftiron.sync.WatchLog
import com.shiftiron.sync.WatchRestCommand
import com.shiftiron.sync.WearPaths

class WatchCommandService : WearableListenerService() {
    override fun onMessageReceived(event: MessageEvent) {
        when (event.path) {
            WearPaths.LOG_SET -> {
                val log = WatchLog.decode(event.data) ?: return
                WearBridge.onWatchLog(applicationContext, log)
            }
            WearPaths.REST_ADJUST -> {
                val cmd = WatchRestCommand.decode(event.data) ?: return
                WearBridge.onRestAdjust(applicationContext, cmd)
            }
            WearPaths.START_SESSION -> {
                WearBridge.onStartSession(applicationContext)
            }
            WearPaths.FINISH_SESSION -> {
                val cmd = WatchFinishCommand.decode(event.data) ?: return
                WearBridge.onFinishSession(applicationContext, cmd)
            }
            WearPaths.REFRESH -> WearBridge.onRefresh(applicationContext)
        }
    }
}
