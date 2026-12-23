package com.shiftiron.app

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TimeText
import androidx.wear.compose.material.Vignette
import androidx.wear.compose.material.VignettePosition
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Cyan = Color(0xFF00D4FF)
private val Ink = Color(0xFFE7EEF5)
private val Muted = Color(0xFF93A1B2)
private val Obsidian = Color(0xFF0E1116)

@Composable
fun ShiftIronWatch() {
    val context = LocalContext.current
    val workout by WatchStore.workout.collectAsStateWithLifecycle()
    val listState = rememberScalingLazyListState()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    val restLeft = rememberRest(workout.restUntilEpoch)
    LaunchedEffect(workout.setId, workout.canLog) {
        busy = false
        note = null
    }
    DisposableEffect(Unit) {
        val listener = WatchLink.listen(context)
        onDispose { WatchLink.stop(context, listener) }
    }
    LaunchedEffect(Unit) { WatchLink.open(context) }
    MaterialTheme(
        colors = MaterialTheme.colors.copy(
            primary = Cyan,
            onPrimary = Color(0xFF041820),
            background = Obsidian,
            onBackground = Ink,
            surface = Color(0xFF161B22),
            onSurface = Ink,
        ),
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            timeText = { TimeText() },
            vignette = { Vignette(vignettePosition = VignettePosition.TopAndBottom) },
            positionIndicator = { PositionIndicator(scalingLazyListState = listState) },
        ) {
            ScalingLazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = listState,
                horizontalAlignment = Alignment.CenterHorizontally,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 28.dp),
            ) {
                if (!workout.active && !workout.finished) {
                    item { Heading("No session") }
                    item { MutedText("Start the day on your phone.") }
                } else {
                    if (workout.programName.isNotBlank()) {
                        item { MutedText(workout.programName.uppercase()) }
                    }
                    item { Heading(workout.dayName.ifBlank { "Workout" }) }
                    if (workout.exerciseName.isNotBlank()) {
                        item { Title(workout.exerciseName) }
                    }
                    if (workout.setCount > 0) {
                        item { Title("Set ${workout.setNumber} of ${workout.setCount}") }
                    }
                    formatLoad(workout.weight, workout.reps)?.let { load ->
                        item { MutedText(load) }
                    }
                    if (workout.totalSets > 0) {
                        item { MutedText("${workout.completedSets}/${workout.totalSets} sets") }
                    }
                    if (restLeft > 0) {
                        item { Text("Rest ${formatRest(restLeft)}", color = Cyan, fontSize = 28.sp, textAlign = TextAlign.Center) }
                    }
                    if (workout.finished) {
                        item { MutedText("Session saved") }
                    }
                    if (workout.canLog) {
                        item {
                            Chip(
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !busy,
                                onClick = {
                                    busy = true
                                    note = null
                                    scope.launch {
                                        note = WatchLink.log(context, workout)
                                        busy = false
                                    }
                                },
                                label = { Text(if (busy) "Logging" else "Log set") },
                            )
                        }
                    }
                    if (!note.isNullOrBlank()) {
                        item { MutedText(note.orEmpty()) }
                    }
                    healthRows(workout).forEach { line ->
                        item { MutedText(line) }
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberRest(until: Long): Int {
    var left by remember(until) { mutableIntStateOf(secondsLeft(until)) }
    val context = LocalContext.current
    LaunchedEffect(until) {
        if (until <= System.currentTimeMillis()) {
            left = 0
            return@LaunchedEffect
        }
        while (true) {
            val remaining = secondsLeft(until)
            left = remaining
            if (remaining <= 0) {
                buzz(context)
                break
            }
            delay(200)
        }
    }
    return left
}

@Composable
private fun Heading(text: String) {
    Text(text, textAlign = TextAlign.Center, fontSize = 16.sp, color = Ink)
}

@Composable
private fun Title(text: String) {
    Text(
        text,
        textAlign = TextAlign.Center,
        fontSize = 22.sp,
        color = Ink,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun MutedText(text: String) {
    Text(text, textAlign = TextAlign.Center, color = Muted, fontSize = 14.sp)
}

private fun secondsLeft(until: Long): Int {
    if (until <= 0L) return 0
    return ((until - System.currentTimeMillis()) / 1000L).toInt().coerceAtLeast(0)
}

private fun formatRest(seconds: Int): String {
    val safe = seconds.coerceAtLeast(0)
    return "${safe / 60}:${(safe % 60).toString().padStart(2, '0')}"
}

private fun formatLoad(weight: Double?, reps: Double?): String? {
    if (weight == null && reps == null) return null
    val weightText = weight?.let(::trim)
    val repsText = reps?.let(::trim)
    return when {
        weightText != null && repsText != null -> "$weightText × $repsText"
        weightText != null -> weightText
        else -> "$repsText reps"
    }
}

private fun trim(value: Double): String {
    val rounded = (value * 100.0).roundToInt() / 100.0
    return if (rounded == rounded.toLong().toDouble()) rounded.toLong().toString() else rounded.toString()
}

private fun healthRows(workout: com.shiftiron.sync.WatchWorkout): List<String> {
    val rows = mutableListOf<String>()
    if (workout.healthWritten) rows.add("Sent to Samsung Health")
    val range = when {
        workout.heartRateMin != null && workout.heartRateMax != null && workout.heartRateMin != workout.heartRateMax ->
            "${workout.heartRateMin}–${workout.heartRateMax}"
        workout.heartRateMin != null -> workout.heartRateMin.toString()
        workout.heartRateMax != null -> workout.heartRateMax.toString()
        else -> null
    }
    when {
        workout.heartRateAvg != null && range != null -> rows.add("Heart rate ${workout.heartRateAvg} · $range")
        workout.heartRateAvg != null -> rows.add("Heart rate ${workout.heartRateAvg}")
        range != null -> rows.add("Heart rate $range")
    }
    val calories = workout.caloriesKcal?.takeIf { it > 0.0 }
    if (calories != null) {
        val nearest = calories.roundToInt().toDouble()
        val text = if (abs(calories - nearest) < 0.05) nearest.toInt().toString() else ((calories * 10.0).roundToInt() / 10.0).toString()
        rows.add("$text kcal")
    }
    return rows
}
