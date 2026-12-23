package com.shiftiron.app

import android.app.Application
import com.shiftiron.app.reminder.ReminderScheduler
import com.shiftiron.app.reminder.RestTimerController

class ShiftIronApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ReminderScheduler.ensureChannel(this)
        RestTimerController.ensureChannel(this)
        ReminderScheduler.refresh(this)
    }
}
