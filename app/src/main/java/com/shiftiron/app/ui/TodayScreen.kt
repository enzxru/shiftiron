package com.shiftiron.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiftiron.app.domain.ShiftMode
import com.shiftiron.app.domain.formatClock
import com.shiftiron.app.domain.intensityGuidance
import com.shiftiron.app.domain.normalizeShift
import com.shiftiron.app.domain.shiftChoiceLabel
import com.shiftiron.app.domain.todayIso
import com.shiftiron.app.model.GYM_EQUIPMENT
import com.shiftiron.app.ui.theme.ShiftColors
import kotlinx.coroutines.delay

private enum class TodayPopup {
    Shift,
    Fuel,
    Intensity,
    Schedule,
    Exercises,
}

@Composable
fun TodayScreen(state: AppState, vm: ShiftIronViewModel, onStart: () -> Unit, onPlans: () -> Unit) {
    var clock by remember { mutableStateOf(formatClock()) }
    LaunchedEffect(Unit) {
        while (true) {
            clock = formatClock()
            delay(30_000)
        }
    }
    val day = state.nextDay
    val program = state.activeProgram
    val shift = normalizeShift(state.settings.shiftLoad)
    val guidance = intensityGuidance(state.fuelToday, shift)
    val patrolWarn = shift == ShiftMode.VEHICLE_PATROL &&
        day?.lowerBodyHeavy == true &&
        state.settings.patrolDismissedOn != todayIso()
    var popup by remember { mutableStateOf<TodayPopup?>(null) }
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text("MAIN LINE · PAOLI", color = ShiftColors.Cyan, fontSize = 11.sp, letterSpacing = 1.5.sp)
                Text("ShiftIron", fontSize = 32.sp, fontWeight = FontWeight.SemiBold)
            }
            MotionText(clock, color = ShiftColors.Steel)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TouchButton("Shift · ${shiftChoiceLabel(shift)}", Modifier.weight(1f), outline = true) {
                popup = TodayPopup.Shift
            }
            TouchButton(fuelButtonLabel(state.fuelToday), Modifier.weight(1f), outline = true) {
                popup = TodayPopup.Fuel
            }
        }
        TouchButton(guidance.title, outline = true) { popup = TodayPopup.Intensity }
        TouchButton("Schedule", outline = true) { popup = TodayPopup.Schedule }
        SectionCard {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("UP NEXT", color = ShiftColors.Steel, fontSize = 11.sp, letterSpacing = 1.2.sp)
                if (program != null && day != null) {
                    MotionText(day.name, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                    Text("${program.name} · ${day.focus}", color = ShiftColors.Muted)
                    Text(
                        "${day.exerciseIds.size} exercises · ${if (day.lowerBodyHeavy) "Heavy lower" else "Upper or lighter"} · ${shiftChoiceLabel(shift)}",
                        color = ShiftColors.Steel,
                    )
                } else {
                    Text("No day queued", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    Text("The active plan is empty or archived. Open Plans and switch one on.", color = ShiftColors.Muted)
                }
                AnimatedVisibility(
                    visible = patrolWarn,
                    enter = fadeIn(tween(Motion.Status)),
                    exit = fadeOut(tween(Motion.Fade)),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Vehicle patrol already put ~10,000 steps on the legs. This is a heavy lower day. Defer it, or train it and keep 2 reps in reserve.",
                            color = ShiftColors.Warn,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TouchButton("Defer tonight", Modifier.weight(1f)) { vm.deferHeavyDay() }
                            TouchButton("Train it", Modifier.weight(1f), outline = true) { vm.dismissPatrol() }
                        }
                    }
                }
                var missed by remember { mutableStateOf(false) }
                val session = state.activeSession
                if (session != null) {
                    TouchButton("Resume ${session.dayName}", onClick = onStart)
                } else {
                    TouchButton(
                        "Start session",
                        onClick = {
                            vm.startSession { started ->
                                if (started) onStart() else vm.note("Add exercises before starting this day.")
                            }
                        },
                        enabled = day != null && day.exerciseIds.isNotEmpty(),
                    )
                }
                if (program != null && program.days.any { it.exerciseIds.isNotEmpty() }) {
                    TouchButton("Log a missed day", outline = true) { missed = true }
                }
                if (missed && program != null) {
                    MissedDaySheet(
                        program = program,
                        queuedDayId = day?.id,
                        onDismiss = { missed = false },
                        onStart = { date, dayId ->
                            missed = false
                            vm.startPastSession(date, dayId) { started ->
                                if (started) onStart() else vm.note("Add exercises before starting this day.")
                            }
                        },
                    )
                }
                if (day != null && day.exerciseIds.isNotEmpty()) {
                    TouchButton("Exercises", outline = true) { popup = TodayPopup.Exercises }
                }
                if (!patrolWarn && day?.lowerBodyHeavy == true) {
                    TouchButton("Swap with the next lighter day", outline = true) { vm.deferHeavyDay() }
                }
                QuietButton("Edit plans", onClick = onPlans)
            }
        }
    }
    when (popup) {
        TodayPopup.Shift -> ShiftSheet(
            current = shift,
            detail = "Sets the shift for a new session tonight.",
            onShift = { vm.setShiftLoad(it) },
            onDismiss = { popup = null },
        )
        TodayPopup.Fuel -> FuelSheet(
            today = state.fuelToday,
            onSave = { vm.saveFuel(it) },
            onDismiss = { popup = null },
        )
        TodayPopup.Intensity -> IntensitySheet(
            fuel = state.fuelToday,
            shift = shift,
            onDismiss = { popup = null },
        )
        TodayPopup.Schedule -> ScheduleSheet { popup = null }
        TodayPopup.Exercises -> {
            if (day != null) {
                ExerciseListSheet(
                    names = day.exerciseIds.map { id ->
                        val exercise = state.exercise(id)
                        (exercise?.name ?: "Missing exercise") to (exercise?.let { "${it.defaultSets}×${it.repRange}" } ?: "")
                    },
                    onDismiss = { popup = null },
                )
            }
        }
        null -> Unit
    }
}

@Composable
private fun ScheduleSheet(onDismiss: () -> Unit) {
    DetailSheet(onDismiss = onDismiss) {
        Text("Targets and schedule", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Text("22–23 · 5'2\" · 230 lb", fontWeight = FontWeight.SemiBold)
        Text(
            "GSK Upper Merion, 2:30 PM–10:30 PM. Friday and Saturday are control center, about 2,000–4,000 steps. Sunday is a 10k patrol. Monday and Tuesday are interior tours, about 5,000 steps. Wednesday and Thursday are days off, mostly seated, about 1,500–3,500 steps.",
            color = ShiftColors.Muted,
        )
        Text(
            "Commute home toward Malvern, PA via Paoli. Lift around 11:00 PM for 45–55 minutes at Main Line Gym. Working sets stay at 1–2 RIR.",
            color = ShiftColors.Muted,
        )
        Text(GYM_EQUIPMENT.joinToString(" · "), color = ShiftColors.Steel)
    }
}

@Composable
private fun ExerciseListSheet(names: List<Pair<String, String>>, onDismiss: () -> Unit) {
    DetailSheet(onDismiss = onDismiss) {
        Text("Tonight's exercises", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        names.forEachIndexed { index, (name, prescription) ->
            Row(verticalAlignment = Alignment.Top) {
                Text("${index + 1}. $name", modifier = Modifier.weight(1f).padding(end = 8.dp))
                Text(prescription, color = ShiftColors.Muted)
            }
        }
    }
}
