package com.shiftiron.app

import android.app.Application
import com.shiftiron.app.reminder.ReminderScheduler

class ShiftIronApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ReminderScheduler.ensureChannel(this)
        ReminderScheduler.refresh(this)
    }
}
