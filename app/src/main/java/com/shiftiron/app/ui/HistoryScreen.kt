package com.shiftiron.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiftiron.app.domain.formatSetLoad
import com.shiftiron.app.domain.formatShortDate
import com.shiftiron.app.domain.sessionVolume
import com.shiftiron.app.domain.shiftLabel
import com.shiftiron.app.domain.trimNumber
import com.shiftiron.app.model.Session
import com.shiftiron.app.ui.theme.ShiftColors
import java.time.LocalDate

@Composable
fun HistoryScreen(state: AppState, vm: ShiftIronViewModel, onOpen: (String) -> Unit, onEdit: (String) -> Unit) {
    var open by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Session?>(null) }
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("LOG", color = ShiftColors.Cyan, fontSize = 11.sp, letterSpacing = 1.2.sp)
        Text("History", fontSize = 32.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "Finished sessions stay here when you archive, switch, or duplicate a program. Change a date without touching the sets.",
            color = ShiftColors.Muted,
        )
        val editingSession = editing
        if (editingSession != null) {
            val initial = runCatching { LocalDate.parse(editingSession.date.take(10)) }.getOrDefault(LocalDate.now())
            SessionDateDialog(
                initial = initial,
                onDismiss = { editing = null },
                onDate = { date ->
                    vm.changeSessionDate(editingSession.id, date.toString())
                    editing = null
                },
            )
        }
        if (state.sessions.isEmpty()) {
            SectionCard {
                Text("No sessions yet. Start tonight's day from Today.", Modifier.padding(16.dp), color = ShiftColors.Muted)
            }
        }
        state.sessions
            .sortedWith(compareByDescending<Session> { it.date }.thenByDescending { it.startedAt })
            .forEach { session ->
            key(session.id) {
            val volume = sessionVolume(session)
            SectionCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(session.dayName, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${formatShortDate(session.date)} · ${session.programName} · ${shiftLabel(session.shiftLoad)}",
                        color = ShiftColors.Muted,
                    )
                    val statusColor by animateColorAsState(
                        targetValue = if (session.completed) ShiftColors.Steel else ShiftColors.Cyan,
                        animationSpec = tween(Motion.Status),
                        label = "session",
                    )
                    MotionText(
                        if (session.completed) "${trimNumber(volume)} lb volume" else "In progress",
                        color = statusColor,
                    )
                    if (!session.completed) {
                        TouchButton("Open", outline = true) { onOpen(session.id) }
                    }
                    TouchButton(if (session.completed) "Edit sets" else "Edit workout", outline = true) {
                        onEdit(session.id)
                    }
                    TouchButton("Change date", outline = true) { editing = session }
                    SessionShiftChoices(session.shiftLoad) { vm.changeSessionShift(session.id, it) }
                    QuietButton(if (open == session.id) "Hide" else "Sets") {
                        open = if (open == session.id) null else session.id
                    }
                    AnimatedVisibility(
                        visible = open == session.id,
                        enter = fadeIn(tween(Motion.Status)),
                        exit = fadeOut(tween(Motion.Fade)),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            session.exercises.forEach { block ->
                                Text(block.name, fontWeight = FontWeight.SemiBold)
                                block.sets.filter { it.completed }.forEach { set ->
                                    Text(
                                        "${formatSetLoad(set.weight, set.reps)} · RIR ${set.rir ?: "—"}${if (set.note.isBlank()) "" else " · ${set.note}"}",
                                        color = ShiftColors.Steel,
                                    )
                                }
                                if (block.note.isNotBlank()) Text(block.note, color = ShiftColors.Muted)
                            }
                        }
                    }
                }
            }
            }
        }
    }
}
