package com.shiftiron.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiftiron.app.data.ImageStore
import com.shiftiron.app.data.setReadyToLog
import com.shiftiron.app.domain.formatMinutes
import com.shiftiron.app.domain.formatSetLoad
import com.shiftiron.app.domain.formatShortDate
import com.shiftiron.app.domain.previousTopSet
import com.shiftiron.app.domain.restSecondsFor
import com.shiftiron.app.domain.shiftChoiceLabel
import com.shiftiron.app.domain.warmupNote
import com.shiftiron.app.domain.trimNumber
import com.shiftiron.app.model.SetLog
import com.shiftiron.app.ui.theme.ShiftColors
import kotlinx.coroutines.delay
import java.time.LocalDate
import kotlin.math.roundToInt

private sealed interface WorkoutPopup {
    data object Shift : WorkoutPopup
    data object Fuel : WorkoutPopup
    data object Intensity : WorkoutPopup
    data class Cues(val exerciseId: String) : WorkoutPopup
    data class Sets(val exerciseId: String) : WorkoutPopup
}

@Composable
fun WorkoutScreen(state: AppState, vm: ShiftIronViewModel, sessionId: String?, onDone: () -> Unit) {
    val session = if (sessionId == null) {
        state.activeSession
    } else {
        state.sessions.find { it.id == sessionId }
    }
    val editingPast = session?.completed == true
    val context = LocalContext.current
    val restUntil by vm.restUntil.collectAsState()
    var howToId by remember { mutableStateOf<String?>(null) }
    var popup by remember { mutableStateOf<WorkoutPopup?>(null) }
    var remaining by remember { mutableIntStateOf(0) }
    var restSpan by remember { mutableIntStateOf(1) }
    LaunchedEffect(restUntil) {
        val until = restUntil
        if (until == null) {
            remaining = 0
            return@LaunchedEffect
        }
        restSpan = ((until - System.currentTimeMillis()) / 1000).toInt().coerceAtLeast(1)
        while (true) {
            val left = ((until - System.currentTimeMillis()) / 1000).toInt()
            remaining = left.coerceAtLeast(0)
            if (left <= 0) break
            delay(200)
        }
    }
    val restProgress by animateFloatAsState(
        targetValue = if (remaining <= 0) 0f else remaining / restSpan.toFloat(),
        animationSpec = tween(Motion.Status),
        label = "rest",
    )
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
    val shift = session.shiftLoad
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MotionText(
            "${session.programName.uppercase()} · $doneSets/$totalSets SETS",
            color = ShiftColors.Cyan,
            fontSize = 11.sp,
            letterSpacing = 1.2.sp,
        )
        Text(session.dayName, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
        if (editingPast) {
            Text("Editing a finished workout. Change any set, including weight and reps.", color = ShiftColors.Muted)
        }
        TouchButton(if (editingPast) "Back to history" else "Minimize workout", outline = true, onClick = onDone)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TouchButton(formatShortDate(session.date), Modifier.weight(1f), outline = true) {
                popup = null
                howToId = null
                pickingDate = true
            }
            TouchButton("Shift · ${shiftChoiceLabel(shift)}", Modifier.weight(1f), outline = true) {
                pickingDate = false
                howToId = null
                popup = WorkoutPopup.Shift
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TouchButton("Intensity", Modifier.weight(1f), outline = true) {
                pickingDate = false
                howToId = null
                popup = WorkoutPopup.Intensity
            }
            TouchButton(fuelButtonLabel(state.fuelToday), Modifier.weight(1f), outline = true) {
                pickingDate = false
                howToId = null
                popup = WorkoutPopup.Fuel
            }
        }
        AnimatedVisibility(
            visible = remaining > 0,
            enter = fadeIn(tween(Motion.Status)),
            exit = fadeOut(tween(Motion.Fade)),
        ) {
            SectionCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Rest ${formatMinutes(remaining)}", fontSize = 28.sp, fontWeight = FontWeight.SemiBold, color = ShiftColors.Cyan)
                    LinearProgressIndicator(
                        progress = { restProgress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = ShiftColors.Cyan,
                        trackColor = ShiftColors.Secondary,
                    )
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
            key(block.exerciseId) {
            val template = state.exercise(block.exerciseId)
            val open = openId == block.exerciseId
            val exerciseName = template?.name ?: block.name
            val warmup = if (open) warmupNote(shift, exerciseName, template?.equipment.orEmpty()) else null
            val previous = if (open) previousTopSet(state.sessions, block.exerciseId, session.id) else null
            val previousText = if (!open) {
                null
            } else if (previous == null) {
                "No previous session."
            } else {
                "Last ${formatSetLoad(previous.weight, previous.reps, template?.load ?: "weight")}"
            }
            val current = block.sets.firstOrNull { !it.completed } ?: block.sets.lastOrNull()
            SectionCard {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            openId = if (open) null else block.exerciseId
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(exerciseName, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                            if (previousText != null) Text(previousText, color = ShiftColors.Steel)
                        }
                        MotionText(
                            "${block.sets.count { it.completed }}/${block.sets.size}",
                            color = ShiftColors.Cyan,
                        )
                    }
                    QuietButton(if (open) "Minimize" else "Expand") {
                        openId = if (open) null else block.exerciseId
                    }
                    val rest = restSecondsFor(
                        exerciseName,
                        template?.equipment ?: "",
                        template?.restSeconds ?: state.settings.restSeconds,
                        state.fuelToday,
                        shift,
                    )
                    if (open) {
                        FadeIn {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val howToPress = remember { MutableInteractionSource() }
                            val cuePress = remember { MutableInteractionSource() }
                            TextButton(
                                onClick = {
                                    popup = null
                                    pickingDate = false
                                    howToId = block.exerciseId
                                },
                                interactionSource = howToPress,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.heightIn(min = 48.dp).tapScale(interaction = howToPress),
                            ) { Text("How to") }
                            TextButton(
                                onClick = {
                                    howToId = null
                                    pickingDate = false
                                    popup = WorkoutPopup.Cues(block.exerciseId)
                                },
                                interactionSource = cuePress,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.heightIn(min = 48.dp).tapScale(interaction = cuePress),
                            ) { Text(if (warmup != null) "Warm-up" else "Cues") }
                        }
                        Text(
                            template?.let { "${it.repRange} · rest ${rest}s" } ?: "Custom · rest ${rest}s",
                            color = ShiftColors.Muted,
                        )
                        }
                        if (editingPast) {
                            if (block.sets.isEmpty()) {
                                Text("No sets yet.", color = ShiftColors.Muted)
                            } else {
                                block.sets.forEachIndexed { index, set ->
                                    SetRow(
                                        index = index,
                                        set = set,
                                        onWeight = { vm.updateSet(session.id, block.exerciseId, set.id, weight = it, weightSet = true) },
                                        onReps = { vm.updateSet(session.id, block.exerciseId, set.id, reps = it, repsSet = true) },
                                        onRir = { vm.updateSet(session.id, block.exerciseId, set.id, rir = it, rirSet = true) },
                                        onNote = { vm.updateSet(session.id, block.exerciseId, set.id, note = it) },
                                        onLog = { vm.logSet(session.id, block.exerciseId, set.id, rest) },
                                        onRemove = { vm.removeSet(session.id, block.exerciseId, set.id) },
                                    )
                                }
                            }
                        } else if (current == null) {
                            Text("No sets yet.", color = ShiftColors.Muted)
                        } else {
                            SetRow(
                                index = block.sets.indexOf(current),
                                set = current,
                                onWeight = { vm.updateSet(session.id, block.exerciseId, current.id, weight = it, weightSet = true) },
                                onReps = { vm.updateSet(session.id, block.exerciseId, current.id, reps = it, repsSet = true) },
                                onRir = { vm.updateSet(session.id, block.exerciseId, current.id, rir = it, rirSet = true) },
                                onNote = { vm.updateSet(session.id, block.exerciseId, current.id, note = it) },
                                onLog = { vm.logSet(session.id, block.exerciseId, current.id, rest) },
                                onRemove = { vm.removeSet(session.id, block.exerciseId, current.id) },
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TouchButton("Sets", Modifier.weight(1f), outline = true) {
                                howToId = null
                                pickingDate = false
                                popup = WorkoutPopup.Sets(block.exerciseId)
                            }
                            TouchButton("Add set", Modifier.weight(1f), outline = true) {
                                vm.addSet(session.id, block.exerciseId)
                            }
                        }
                    }
                }
            }
            }
        }
        if (editingPast) {
            TouchButton("Done editing", onClick = onDone)
        } else {
            TouchButton("Finish session") {
                vm.completeSession(session.id)
                vm.setRestUntil(null)
                onDone()
            }
            AnimatedVisibility(
                visible = confirmDiscard,
                enter = fadeIn(tween(Motion.Status)),
                exit = fadeOut(tween(Motion.Fade)),
            ) {
                Text("Discard this session? Logged sets from tonight are removed. Older history stays.")
            }
            if (confirmDiscard) {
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
    when (val currentPopup = popup) {
        WorkoutPopup.Shift -> ShiftSheet(
            current = shift,
            detail = "Changes this session only. Rest, warm-up, and intensity follow it.",
            onShift = { vm.changeSessionShift(session.id, it) },
            onDismiss = { popup = null },
        )
        WorkoutPopup.Fuel -> FuelSheet(
            today = state.fuelToday,
            onSave = { vm.saveFuel(it) },
            onDismiss = { popup = null },
        )
        WorkoutPopup.Intensity -> IntensitySheet(
            fuel = state.fuelToday,
            shift = shift,
            onDismiss = { popup = null },
        )
        is WorkoutPopup.Cues -> {
            val block = session.exercises.find { it.exerciseId == currentPopup.exerciseId }
            if (block != null) {
                val template = state.exercise(block.exerciseId)
                val name = template?.name ?: block.name
                val warmup = warmupNote(shift, name, template?.equipment.orEmpty())
                val previous = previousTopSet(state.sessions, block.exerciseId, session.id)
                val previousText = if (previous == null) {
                    "No previous session — start conservative and leave 2 RIR."
                } else {
                    "Last ${formatSetLoad(previous.weight, previous.reps, template?.load ?: "weight")} @ RIR ${previous.rir ?: "—"} · ${formatShortDate(previous.date)}"
                }
                DetailSheet(onDismiss = { popup = null }) {
                    Text(name, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    Text(previousText, color = ShiftColors.Steel)
                    if (warmup != null) Text(warmup, color = ShiftColors.Warn)
                    Text("Leave 1–2 RIR. Not failure.", color = ShiftColors.Muted)
                    val cues = template?.cues.orEmpty()
                    if (cues.isEmpty()) {
                        Text("Follow the start and finish positions.", color = ShiftColors.Muted)
                    } else {
                        cues.forEach { cue -> Text("• $cue") }
                    }
                }
            }
        }
        is WorkoutPopup.Sets -> {
            val block = session.exercises.find { it.exerciseId == currentPopup.exerciseId }
            if (block != null) {
                val template = state.exercise(block.exerciseId)
                val rest = restSecondsFor(
                    template?.name ?: block.name,
                    template?.equipment ?: "",
                    template?.restSeconds ?: state.settings.restSeconds,
                    state.fuelToday,
                    shift,
                )
                DetailSheet(onDismiss = { popup = null }) {
                    Text(template?.name ?: block.name, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    Text("Every set in this exercise.", color = ShiftColors.Muted)
                    block.sets.forEachIndexed { index, set ->
                        SetRow(
                            index = index,
                            set = set,
                            onWeight = { vm.updateSet(session.id, block.exerciseId, set.id, weight = it, weightSet = true) },
                            onReps = { vm.updateSet(session.id, block.exerciseId, set.id, reps = it, repsSet = true) },
                            onRir = { vm.updateSet(session.id, block.exerciseId, set.id, rir = it, rirSet = true) },
                            onNote = { vm.updateSet(session.id, block.exerciseId, set.id, note = it) },
                            onLog = { vm.logSet(session.id, block.exerciseId, set.id, rest) },
                            onRemove = { vm.removeSet(session.id, block.exerciseId, set.id) },
                        )
                    }
                    TouchButton("Add set", outline = true) { vm.addSet(session.id, block.exerciseId) }
                    NoteField(block.note, block.exerciseId) { vm.updateExerciseNote(session.id, block.exerciseId, it) }
                }
            }
        }
        null -> Unit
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

@OptIn(ExperimentalLayoutApi::class)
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
    val statusColor by animateColorAsState(
        targetValue = if (set.completed) ShiftColors.Cyan else ShiftColors.Ink,
        animationSpec = tween(Motion.Status),
        label = "set",
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Set ${index + 1}${if (set.completed) " · logged" else ""}",
            fontWeight = FontWeight.SemiBold,
            color = statusColor,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField("Weight", set.weight, set.id, onWeight, Modifier.weight(1f))
            NumberField("Reps", set.reps, set.id, onReps, Modifier.weight(1f))
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(0, 1, 2, 3, 4).forEach { value ->
                val selected = set.rir == value
                PressChip(
                    label = "$value",
                    selected = selected,
                    onClick = { onRir(if (selected) null else value) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
        NoteField(set.note, set.id, placeholder = "Set note") { onNote(it) }
        val ready = setReadyToLog(set.weight, set.reps)
        TouchButton(
            if (set.completed) "Logged" else "Log set",
            enabled = !set.completed && ready,
            onClick = onLog,
        )
        if (!set.completed && !ready) {
            Text("Enter weight and reps before logging this set.", color = ShiftColors.Muted)
        }
        if (!set.completed) QuietButton("Remove set", onClick = onRemove)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NumberField(label: String, value: Double?, identity: String, onValue: (Double?) -> Unit, modifier: Modifier) {
    var text by remember(identity, label) { mutableStateOf(value?.let(::trimNumber) ?: "") }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(value) {
        if (!focused) text = value?.let(::trimNumber) ?: ""
    }
    Column(modifier) {
        ShiftField(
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
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
            onFocusChange = { focused = it },
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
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
    ShiftField(
        value = text,
        onValueChange = {
            text = it
            onValue(it)
        },
        placeholder = { Text(placeholder) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
        onFocusChange = { focused = it },
    )
}

private fun sanitizeDecimal(raw: String): String {
    val filtered = raw.filter { it.isDigit() || it == '.' }
    val parts = filtered.split('.')
    return if (parts.size <= 2) filtered else parts[0] + "." + parts.drop(1).joinToString("")
}
