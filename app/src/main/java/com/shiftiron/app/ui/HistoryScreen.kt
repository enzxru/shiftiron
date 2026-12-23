package com.shiftiron.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiftiron.app.domain.formatSetLoad
import com.shiftiron.app.domain.formatShortDate
import com.shiftiron.app.domain.sessionDurationMinutes
import com.shiftiron.app.domain.sessionVolume
import com.shiftiron.app.domain.sessionsLast7Days
import com.shiftiron.app.domain.shiftLabel
import com.shiftiron.app.domain.trimNumber
import com.shiftiron.app.model.Session
import com.shiftiron.app.ui.theme.ShiftColors
import java.time.LocalDate

@Composable
fun HistoryScreen(state: AppState, vm: ShiftIronViewModel, onOpen: (String) -> Unit, onEdit: (String) -> Unit) {
    var open by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Session?>(null) }
    val completedCount = remember(state.sessions) { state.sessions.count { it.completed } }
    val weekCount = remember(state.sessions) { sessionsLast7Days(state.sessions) }
    val totalSets = remember(state.sessions) {
        state.sessions.filter { it.completed }.sumOf { session ->
            session.exercises.sumOf { block -> block.sets.count { it.completed } }
        }
    }
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(top = 10.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("LOG", color = ShiftColors.Cyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.4.sp)
        Text("History", fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Text(
            "Finished sessions stay here when you archive, switch, or duplicate a program. Change a date without touching the sets.",
            color = ShiftColors.Muted,
        )
        if (state.sessions.isNotEmpty()) {
            SectionCard {
                Row(
                    Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatTile("Sessions", completedCount.toString(), Modifier.weight(1f))
                    StatTile("Last 7d", weekCount.toString(), Modifier.weight(1f), accent = true)
                    StatTile("Sets", totalSets.toString(), Modifier.weight(1f))
                }
            }
        }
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
                    val duration = sessionDurationMinutes(session.startedAt, session.finishedAt)
                    val doneSets = session.exercises.sumOf { block -> block.sets.count { it.completed } }
                    SectionCard {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    formatShortDate(session.date).uppercase() + if (duration != null) " · ${duration}M" else "",
                                    color = ShiftColors.Steel,
                                    fontSize = 11.sp,
                                    letterSpacing = 0.8.sp,
                                )
                                Text(
                                    if (session.completed) "Finished" else "In progress",
                                    color = if (session.completed) ShiftColors.Ok else ShiftColors.Warn,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Text(session.dayName, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                            Text(session.programName, color = ShiftColors.Muted, fontSize = 13.sp)
                            val statusColor by animateColorAsState(
                                targetValue = if (session.completed) ShiftColors.Steel else ShiftColors.Cyan,
                                animationSpec = tween(Motion.Status),
                                label = "session",
                            )
                            MotionText(
                                buildString {
                                    append("$doneSets ${if (doneSets == 1) "set" else "sets"}")
                                    if (volume > 0.0) append(" · ${trimNumber(volume)} lb volume")
                                    append(" · ${shiftLabel(session.shiftLoad)}")
                                },
                                color = statusColor,
                                fontSize = 13.sp,
                            )
                            if (!session.completed) {
                                TouchButton("Open") { onOpen(session.id) }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TouchButton(
                                    if (session.completed) "Edit sets" else "Edit workout",
                                    Modifier.weight(1f),
                                    outline = true,
                                ) { onEdit(session.id) }
                                TouchButton("Change date", Modifier.weight(1f), outline = true) {
                                    editing = session
                                }
                            }
                            SessionShiftChoices(session.shiftLoad) { vm.changeSessionShift(session.id, it) }
                            QuietButton(if (open == session.id) "Hide sets" else "Show sets") {
                                open = if (open == session.id) null else session.id
                            }
                            AnimatedVisibility(
                                visible = open == session.id,
                                enter = fadeIn(tween(Motion.Status)),
                                exit = fadeOut(tween(Motion.Fade)),
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    session.exercises.forEach { block ->
                                        val load = state.exercise(block.exerciseId)?.load ?: "weight"
                                        val logged = block.sets.filter { it.completed }
                                        Surface(
                                            color = ShiftColors.Obsidian,
                                            shape = RoundedCornerShape(14.dp),
                                            border = androidx.compose.foundation.BorderStroke(1.dp, androidx.compose.ui.graphics.Color(0xFF202833)),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text(block.name, fontWeight = FontWeight.SemiBold)
                                                if (logged.isEmpty()) {
                                                    Text("No sets logged", color = ShiftColors.Muted, fontSize = 13.sp)
                                                } else {
                                                    logged.forEachIndexed { idx, set ->
                                                        Text(
                                                            "Set ${idx + 1}: ${formatSetLoad(set.weight, set.reps, load)} · RIR ${set.rir ?: "—"}${if (set.note.isBlank()) "" else " · ${set.note}"}",
                                                            color = ShiftColors.Steel,
                                                            fontSize = 13.sp,
                                                        )
                                                    }
                                                }
                                                if (block.note.isNotBlank()) Text(block.note, color = ShiftColors.Muted, fontSize = 12.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier, accent: Boolean = false) {
    Surface(
        modifier = modifier,
        color = ShiftColors.Obsidian,
        shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (accent) ShiftColors.Cyan.copy(alpha = 0.4f) else androidx.compose.ui.graphics.Color(0xFF202833),
        ),
    ) {
        Column(
            Modifier.padding(horizontal = 6.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(label.uppercase(), color = ShiftColors.Muted, fontSize = 11.sp, letterSpacing = 0.8.sp, fontWeight = FontWeight.Medium)
            Text(
                value,
                color = if (accent) ShiftColors.Cyan else ShiftColors.Ink,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
