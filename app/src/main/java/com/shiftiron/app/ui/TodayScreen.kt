package com.shiftiron.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import com.shiftiron.app.domain.formatClock
import com.shiftiron.app.domain.shiftLabel
import com.shiftiron.app.domain.todayIso
import com.shiftiron.app.model.GYM_EQUIPMENT
import com.shiftiron.app.ui.theme.ShiftColors
import kotlinx.coroutines.delay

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
    val patrolWarn = state.settings.shiftLoad == "patrol" &&
        day?.lowerBodyHeavy == true &&
        state.settings.patrolDismissedOn != todayIso()
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Column(Modifier.weight(1f)) {
                Text("MAIN LINE · PAOLI", color = ShiftColors.Cyan, fontSize = 11.sp, letterSpacing = 1.5.sp)
                Text("ShiftIron", fontSize = 32.sp, fontWeight = FontWeight.SemiBold)
                Text("GSK 2:30–10:30 · gym window ~11:00 PM", color = ShiftColors.Muted)
            }
            Text(clock, color = ShiftColors.Steel)
        }
        SectionCard {
            Row(Modifier.padding(4.dp)) {
                ShiftChoice("Tour day", "~5,000 steps", "7:30 PM interior", state.settings.shiftLoad == "tour", Modifier.weight(1f)) {
                    vm.setShiftLoad("tour")
                }
                ShiftChoice("Patrol day", "~10,000 steps", "Multi-building", state.settings.shiftLoad == "patrol", Modifier.weight(1f)) {
                    vm.setShiftLoad("patrol")
                }
            }
        }
        IntensityBanner(state.fuelToday)
        SectionCard {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("UP NEXT", color = ShiftColors.Steel, fontSize = 11.sp, letterSpacing = 1.2.sp)
                if (program != null && day != null) {
                    Text(day.name, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                    Text("${program.name} · ${day.focus}", color = ShiftColors.Muted)
                    Text(
                        "${day.exerciseIds.size} exercises · ${if (day.lowerBodyHeavy) "Heavy lower" else "Upper or lighter"} · ${shiftLabel(state.settings.shiftLoad)}",
                        color = ShiftColors.Steel,
                    )
                    day.exerciseIds.forEachIndexed { index, id ->
                        val exercise = state.exercise(id)
                        Row {
                            Text("${index + 1}. ${exercise?.name ?: "Missing exercise"}", modifier = Modifier.weight(1f))
                            Text(
                                exercise?.let { "${it.defaultSets}×${it.repRange}" } ?: "",
                                color = ShiftColors.Muted,
                            )
                        }
                    }
                } else {
                    Text("No day queued", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    Text("The active plan is empty or archived. Open Plans and switch one on.", color = ShiftColors.Muted)
                }
                if (patrolWarn) {
                    Text(
                        "Vehicle patrol already put ~10,000 steps on the legs. This is a heavy lower day. Defer it, or train it and keep 2 reps in reserve.",
                        color = ShiftColors.Warn,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TouchButton("Defer tonight", Modifier.weight(1f)) { vm.deferHeavyDay() }
                        TouchButton("Train it", Modifier.weight(1f), outline = true) { vm.dismissPatrol() }
                    }
                }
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
                if (!patrolWarn && day?.lowerBodyHeavy == true) {
                    TouchButton("Swap with the next lighter day", outline = true) { vm.deferHeavyDay() }
                }
                QuietButton("Edit plans", onClick = onPlans)
            }
        }
        SectionCard {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("YOUR TARGETS AND SCHEDULE", color = ShiftColors.Steel, fontSize = 11.sp, letterSpacing = 1.2.sp)
                Text("22–23 · 5'2\" · 230 lb", fontWeight = FontWeight.SemiBold)
                Text("GSK Upper Merion, 2:30 PM–10:30 PM. Interior tour days around 7:30 PM are about 5,000 steps. Multi-building vehicle patrol days are about 10,000 steps.", color = ShiftColors.Muted)
                Text("Commute home toward Malvern, PA via Paoli. Lift around 11:00 PM for 45–55 minutes at Main Line Gym. Working sets stay at 1–2 RIR.", color = ShiftColors.Muted)
                Text(GYM_EQUIPMENT.joinToString(" · "), color = ShiftColors.Steel)
            }
        }
        ShiftFuelCard(state.fuelToday) { vm.saveFuel(it) }
    }
}

@Composable
private fun ShiftChoice(
    title: String,
    detail: String,
    extra: String,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val color = if (selected) ShiftColors.Cyan else ShiftColors.Charcoal
    val ink = if (selected) ShiftColors.OnCyan else ShiftColors.Ink
    val muted = if (selected) ShiftColors.OnCyan.copy(alpha = 0.75f) else ShiftColors.Muted
    androidx.compose.material3.Surface(
        onClick = onClick,
        modifier = modifier,
        color = color,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(title, color = ink, fontWeight = FontWeight.SemiBold)
            Text(detail, color = muted)
            Text(extra, color = muted)
        }
    }
}
