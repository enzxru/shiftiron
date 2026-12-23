package com.shiftiron.app

import android.app.Application
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import com.shiftiron.app.fuel.ShiftFuelUpdateReceiver
import com.shiftiron.app.reminder.ReminderScheduler

class ShiftIronApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ContextCompat.registerReceiver(
            this,
            ShiftFuelUpdateReceiver(),
            IntentFilter(ShiftFuelUpdateReceiver.ACTION),
            ContextCompat.RECEIVER_EXPORTED,
        )
        ReminderScheduler.ensureChannel(this)
        ReminderScheduler.refresh(this)
    }
}
