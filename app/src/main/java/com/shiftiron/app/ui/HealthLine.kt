package com.shiftiron.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiftiron.app.ui.theme.ShiftColors
import com.shiftiron.app.wear.WearBridge
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun SamsungHealthLine(sessionId: String) {
    val workout by WearBridge.latest.collectAsState()
    if (workout.sessionId != sessionId) return
    val heart = heartLine(workout.heartRateMin, workout.heartRateMax, workout.heartRateAvg)
    val calories = workout.caloriesKcal?.takeIf { it > 0.0 }
    if (!workout.healthWritten && heart == null && calories == null) return
    SectionCard {
        Column(Modifier.padding(16.dp)) {
            Text("Samsung Health", color = ShiftColors.Cyan, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            if (workout.healthWritten) {
                Text("Sent to Samsung Health.", color = ShiftColors.Ink)
            }
            if (heart != null) Text(heart, color = ShiftColors.Steel)
            if (calories != null) Text("${formatKcal(calories)} kcal", color = ShiftColors.Steel)
        }
    }
}

private fun heartLine(min: Int?, max: Int?, avg: Int?): String? {
    if (avg == null && min == null && max == null) return null
    val range = when {
        min != null && max != null && min != max -> "$min–$max"
        min != null -> min.toString()
        max != null -> max.toString()
        else -> null
    }
    return when {
        avg != null && range != null -> "Heart rate $avg · $range"
        avg != null -> "Heart rate $avg"
        range != null -> "Heart rate $range"
        else -> null
    }
}

private fun formatKcal(value: Double): String {
    val nearest = value.roundToInt().toDouble()
    return if (abs(value - nearest) < 0.05) nearest.toInt().toString() else ((value * 10.0).roundToInt() / 10.0).toString()
}
