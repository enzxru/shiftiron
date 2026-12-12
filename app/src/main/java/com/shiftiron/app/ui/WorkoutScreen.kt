package com.shiftiron.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiftiron.app.data.ImageStore
import com.shiftiron.app.domain.formatMinutes
import com.shiftiron.app.domain.formatSetLoad
import com.shiftiron.app.domain.formatShortDate
import com.shiftiron.app.domain.shiftLabel
import com.shiftiron.app.domain.previousTopSet
import com.shiftiron.app.domain.restSecondsFor
import com.shiftiron.app.domain.warmupNote
import com.shiftiron.app.domain.trimNumber
import com.shiftiron.app.model.SetLog
import com.shiftiron.app.ui.theme.ShiftColors
import kotlinx.coroutines.delay
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
fun WorkoutScreen(state: AppState, vm: ShiftIronViewModel, onDone: () -> Unit) {
    val session = state.activeSession
    val context = LocalContext.current
    val restUntil by vm.restUntil.collectAsState()
    var howToId by remember { mutableStateOf<String?>(null) }
    var remaining by remember { mutableIntStateOf(0) }
    LaunchedEffect(restUntil) {
        val until = restUntil
        if (until == null) {
            remaining = 0
            return@LaunchedEffect
        }
        while (true) {
            val left = ((until - System.currentTimeMillis()) / 1000).toInt()
            remaining = left.coerceAtLeast(0)
            if (left <= 0) break
            delay(200)
        }
    }
    if (session == null) {
        Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("No session open", fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
            Text("Start tonight's day from the home screen.", color = ShiftColors.Muted)
            TouchButton("Back to today", onClick = onDone)
        }
        return
    }
    val doneSets = session.exercises.sumOf { block -> block.sets.count { it.completed } }
    val totalSets = session.exercises.sumOf { it.sets.size }
    var openId by remember(session.id) {
        mutableStateOf(
            session.exercises.firstOrNull { block -> block.sets.any { !it.completed } }?.exerciseId
                ?: session.exercises.firstOrNull()?.exerciseId,
        )
    }
    var confirmDiscard by remember { mutableStateOf(false) }
    var pickingDate by remember { mutableStateOf(false) }
    var pickingShift by remember { mutableStateOf(false) }
    val shift = session.shiftLoad
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "${session.programName.uppercase()} · $doneSets/$totalSets SETS",
            color = ShiftColors.Cyan,
            fontSize = 11.sp,
            letterSpacing = 1.2.sp,
        )
        Text(session.dayName, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
        Text(formatShortDate(session.date), color = ShiftColors.Steel, fontSize = 18.sp)
        Text(shiftLabel(shift), color = ShiftColors.Muted)
        QuietButton("Change date") { pickingDate = true }
        QuietButton("Change shift") { pickingShift = true }
        Text("Leave 1–2 RIR. Fat hard stop 85 g after you eat.", color = ShiftColors.Muted)
        IntensityBanner(state.fuelToday, shift)
        if (remaining > 0) {
            SectionCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Rest ${formatMinutes(remaining)}", fontSize = 28.sp, fontWeight = FontWeight.SemiBold, color = ShiftColors.Cyan)
                    Text("A buzz and a tone play when this hits zero.", color = ShiftColors.Muted)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TouchButton("+15s", Modifier.weight(1f), outline = true) {
                            vm.setRestUntil(System.currentTimeMillis() + (remaining + 15) * 1000L)
                        }
                        TouchButton("Skip", Modifier.weight(1f), outline = true) { vm.setRestUntil(null) }
                    }
                }
            }
        }
        SamsungHealthLine(session.id)
        session.exercises.forEach { block ->
            val template = state.exercise(block.exerciseId)
            val previous = previousTopSet(state.sessions, block.exerciseId, session.id)
            val previousText = if (previous == null) {
                "No previous session — start conservative and leave 2 RIR."
            } else {
                "Last ${formatSetLoad(previous.weight, previous.reps, template?.load ?: "weight")} @ RIR ${previous.rir ?: "—"} · ${formatShortDate(previous.date)}"
            }
            SectionCard {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(template?.name ?: block.name, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                            Text(previousText, color = ShiftColors.Steel)
                            val warmup = warmupNote(shift, template?.name ?: block.name, template?.equipment.orEmpty())
                            if (warmup != null) Text(warmup, color = ShiftColors.Warn, fontSize = 13.sp)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                "${block.sets.count { it.completed }}/${block.sets.size}",
                                color = ShiftColors.Cyan,
                            )
                            TextButton(
                                onClick = { howToId = block.exerciseId },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text("How to") }
                        }
                    }
                    TouchButton(
                        if (openId == block.exerciseId) "Hide sets" else "Log sets",
                        outline = openId != block.exerciseId,
                    ) { openId = if (openId == block.exerciseId) null else block.exerciseId }
                    if (openId == block.exerciseId) {
                        val rest = restSecondsFor(
                            template?.name ?: block.name,
                            template?.equipment ?: "",
                            template?.restSeconds ?: state.settings.restSeconds,
                            state.fuelToday,
                            shift,
                        )
                        Text(
                            template?.let { "${it.repRange} · rest ${rest}s" } ?: "Custom · rest ${rest}s",
                            color = ShiftColors.Muted,
                        )
                        block.sets.forEachIndexed { index, set ->
                            SetRow(
                                index = index,
                                set = set,
                                onWeight = { vm.updateSet(session.id, block.exerciseId, set.id, weight = it, weightSet = true) },
                                onReps = { vm.updateSet(session.id, block.exerciseId, set.id, reps = it, repsSet = true) },
                                onRir = { vm.updateSet(session.id, block.exerciseId, set.id, rir = it, rirSet = true) },
                                onNote = { vm.updateSet(session.id, block.exerciseId, set.id, note = it) },
                                onLog = {
                                    vm.logSet(session.id, block.exerciseId, set.id, rest)
                                },
                                onRemove = { vm.removeSet(session.id, block.exerciseId, set.id) },
                            )
                        }
                        TouchButton("Add set", outline = true) { vm.addSet(session.id, block.exerciseId) }
                        NoteField(block.note, block.exerciseId) { vm.updateExerciseNote(session.id, block.exerciseId, it) }
                    }
                }
            }
        }
        TouchButton("Finish session") {
            vm.completeSession(session.id)
            vm.setRestUntil(null)
            onDone()
        }
        if (confirmDiscard) {
            Text("Discard this session? Logged sets from tonight are removed. Older history stays.")
            TouchButton("Discard", outline = true) {
                vm.discardSession(session.id)
                vm.setRestUntil(null)
                onDone()
            }
            QuietButton("Keep logging") { confirmDiscard = false }
        } else {
            QuietButton("Discard session") { confirmDiscard = true }
        }
    }
    if (pickingShift) {
        SessionShiftSheet(
            current = shift,
            onDismiss = { pickingShift = false },
            onShift = { chosen ->
                vm.changeSessionShift(session.id, chosen)
                pickingShift = false
            },
        )
    }
    if (pickingDate) {
        val initial = runCatching { LocalDate.parse(session.date.take(10)) }.getOrDefault(LocalDate.now())
        SessionDateDialog(
            initial = initial,
            onDismiss = { pickingDate = false },
            onDate = { date ->
                vm.changeSessionDate(session.id, date.toString())
                pickingDate = false
            },
        )
    }
    val howToBlock = howToId?.let { id -> session.exercises.find { it.exerciseId == id } }
    if (howToBlock != null) {
        val template = state.exercise(howToBlock.exerciseId)
        val photo = remember(template?.customImage) { ImageStore.bitmap(context, template?.customImage) }
        HowToSheet(
            name = template?.name ?: howToBlock.name,
            equipment = template?.equipment.orEmpty(),
            diagramId = template?.diagramId ?: "generic",
            muscles = template?.muscles ?: emptyList(),
            cues = template?.cues ?: emptyList(),
            photo = photo,
            onDismiss = { howToId = null },
        )
    }
}

@Composable
private fun SetRow(
    index: Int,
    set: SetLog,
    onWeight: (Double?) -> Unit,
    onReps: (Double?) -> Unit,
    onRir: (Int?) -> Unit,
    onNote: (String) -> Unit,
    onLog: () -> Unit,
    onRemove: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Set ${index + 1}${if (set.completed) " · logged" else ""}", fontWeight = FontWeight.SemiBold, color = if (set.completed) ShiftColors.Cyan else ShiftColors.Ink)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField("Weight", set.weight, set.id, onWeight, Modifier.weight(1f))
            NumberField("Reps", set.reps, set.id, onReps, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0, 1, 2, 3, 4).forEach { value ->
                val selected = set.rir == value
                androidx.compose.material3.FilterChip(
                    selected = selected,
                    onClick = { onRir(if (selected) null else value) },
                    label = { Text(if (value == 1 || value == 2) "$value" else "$value") },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
        Text("1–2 RIR is the working target. Not failure.", color = ShiftColors.Muted, fontSize = 12.sp)
        NoteField(set.note, set.id, placeholder = "Set note") { onNote(it) }
        TouchButton(if (set.completed) "Logged" else "Log set", enabled = !set.completed, onClick = onLog)
        if (!set.completed) QuietButton("Remove set", onClick = onRemove)
    }
}

@Composable
private fun NumberField(label: String, value: Double?, identity: String, onValue: (Double?) -> Unit, modifier: Modifier) {
    var text by remember(identity, label) { mutableStateOf(value?.let(::trimNumber) ?: "") }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(value) {
        if (!focused) text = value?.let(::trimNumber) ?: ""
    }
    Column(modifier) {
        OutlinedTextField(
            value = text,
            onValueChange = { raw ->
                val cleaned = sanitizeDecimal(raw)
                text = cleaned
                onValue(cleaned.toDoubleOrNull())
            },
            label = { Text(label) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            textStyle = androidx.compose.material3.MaterialTheme.typography.titleLarge,
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).onFocusChanged { focused = it.isFocused },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(-5.0, -2.5, 2.5, 5.0).forEach { delta ->
                QuietButton(if (delta > 0) "+${trimNumber(delta)}" else trimNumber(delta)) {
                    val next = (((text.toDoubleOrNull() ?: 0.0) + delta).coerceAtLeast(0.0) * 100).roundToInt() / 100.0
                    text = trimNumber(next)
                    onValue(next)
                }
            }
        }
    }
}

@Composable
private fun NoteField(value: String, identity: String, placeholder: String = "Notes for this exercise", onValue: (String) -> Unit) {
    var text by remember(identity, placeholder) { mutableStateOf(value) }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(value) {
        if (!focused) text = value
    }
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            onValue(it)
        },
        placeholder = { Text(placeholder) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).onFocusChanged { focused = it.isFocused },
    )
}

private fun sanitizeDecimal(raw: String): String {
    val filtered = raw.filter { it.isDigit() || it == '.' }
    val parts = filtered.split('.')
    return if (parts.size <= 2) filtered else parts[0] + "." + parts.drop(1).joinToString("")
}
