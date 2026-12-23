package com.shiftiron.app.wear

import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.os.Bundle
import android.widget.TextView

class HealthRationaleActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        val text = TextView(this).apply {
            setPadding(48, 48, 48, 48)
            setTextColor(Color.WHITE)
            textSize = 16f
            text = "ShiftIron sends the workout you log to Samsung Health and reads heart rate and calories only when Samsung Health already has them for that session."
        }
        setContentView(text)
    }
}
