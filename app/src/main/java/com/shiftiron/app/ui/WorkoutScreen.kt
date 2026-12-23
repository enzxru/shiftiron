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
    val sessionProgress = if (totalSets > 0) (doneSets / totalSets.toFloat()).coerceIn(0f, 1f) else 0f
    val allSetsDone = totalSets > 0 && doneSets == totalSets
    var openId by remember(session.id) {
        mutableStateOf(
            session.exercises.firstOrNull { block -> block.sets.any { !it.completed } }?.exerciseId
                ?: session.exercises.firstOrNull()?.exerciseId,
        )
    }
    var confirmDiscard by remember { mutableStateOf(false) }
    var confirmEmptyFinish by remember { mutableStateOf(false) }
    var pickingDate by remember { mutableStateOf(false) }
    var elapsedMin by remember(session.id) { mutableIntStateOf(0) }
    LaunchedEffect(session.id, session.startedAt, editingPast) {
        if (editingPast) return@LaunchedEffect
        val startMs = runCatching { java.time.Instant.parse(session.startedAt).toEpochMilli() }.getOrNull() ?: return@LaunchedEffect
        while (true) {
            elapsedMin = ((System.currentTimeMillis() - startMs) / 60_000L).toInt().coerceAtLeast(0)
            delay(15_000)
        }
    }
    val shift = session.shiftLoad
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(top = 10.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionCard(borderColor = if (allSetsDone) ShiftColors.Ok.copy(alpha = 0.55f) else ShiftColors.Line) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MotionText(
                    session.programName.uppercase(),
                    color = ShiftColors.Cyan,
                    fontSize = 11.sp,
                    letterSpacing = 1.2.sp,
                )
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        session.dayName,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (!editingPast) {
                            Text("${elapsedMin}m", color = ShiftColors.Steel, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                        MotionText(
                            "$doneSets/$totalSets sets",
                            color = if (allSetsDone) ShiftColors.Ok else ShiftColors.Cyan,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                LinearProgressIndicator(
                    progress = { sessionProgress },
                    modifier = Modifier.fillMaxWidth(),
                    color = if (allSetsDone) ShiftColors.Ok else ShiftColors.Cyan,
                    trackColor = ShiftColors.Secondary,
                )
                if (editingPast) {
                    Text("Editing a finished workout. Change any set, including weight and reps.", color = ShiftColors.Muted, fontSize = 13.sp)
                } else {
                    Text("Leave 1–2 RIR · 45–55 min window · 85 g fat hard stop", color = ShiftColors.Muted, fontSize = 13.sp)
                }
            }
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
                        TouchButton("−15s", Modifier.weight(1f), outline = true) {
                            val next = remaining - 15
                            vm.setRestUntil(if (next <= 0) null else System.currentTimeMillis() + next * 1000L)
                        }
                        TouchButton("+30s", Modifier.weight(1f), outline = true) {
                            vm.setRestUntil(System.currentTimeMillis() + (remaining + 30) * 1000L)
                        }
                        TouchButton("Skip", Modifier.weight(1f), outline = true) { vm.setRestUntil(null) }
                    }
                }
            }
        }
        SamsungHealthLine(session.id)
        session.exercises.forEachIndexed { blockIndex, block ->
            key(block.exerciseId) {
            val template = state.exercise(block.exerciseId)
            val load = template?.load ?: "weight"
            val open = openId == block.exerciseId
            val exerciseName = template?.name ?: block.name
            val doneCount = block.sets.count { it.completed }
            val blockDone = block.sets.isNotEmpty() && doneCount == block.sets.size
            val warmup = if (open) warmupNote(shift, exerciseName, template?.equipment.orEmpty()) else null
            val previous = if (open) previousTopSet(state.sessions, block.exerciseId, session.id) else null
            val previousText = if (!open) {
                null
            } else if (previous == null) {
                "No previous session."
            } else {
                "Last ${formatSetLoad(previous.weight, previous.reps, load)}"
            }
            val current = block.sets.firstOrNull { !it.completed } ?: block.sets.lastOrNull()
            val rest = restSecondsFor(
                exerciseName,
                template?.equipment ?: "",
                template?.restSeconds ?: state.settings.restSeconds,
                state.fuelToday,
                shift,
            )
            val prescription = template?.let { "${it.repRange} · rest ${rest}s" } ?: "Custom · rest ${rest}s"
            SectionCard(borderColor = if (blockDone) ShiftColors.Ok.copy(alpha = 0.45f) else ShiftColors.Line) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { openId = if (open) null else block.exerciseId },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                if (blockDone) "✓ $exerciseName" else exerciseName,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (blockDone) ShiftColors.Ok else ShiftColors.Ink,
                            )
                            Text(
                                text = if (previousText != null) "$prescription · $previousText" else prescription,
                                color = ShiftColors.Steel,
                                fontSize = 13.sp,
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MotionText(
                                "$doneCount/${block.sets.size}",
                                color = if (blockDone) ShiftColors.Ok else ShiftColors.Cyan,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = if (open) "Hide" else "Open",
                                color = ShiftColors.Muted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                    if (open) {
                        FadeIn {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CompactActionPill(
                                    label = "How to & demo",
                                    accent = true,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    popup = null
                                    pickingDate = false
                                    howToId = block.exerciseId
                                }
                                CompactActionPill(
                                    label = if (warmup != null) "Warm-up & cues" else "Cues",
                                    accent = false,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    howToId = null
                                    pickingDate = false
                                    popup = WorkoutPopup.Cues(block.exerciseId)
                                }
                            }
                        }
                        if (editingPast) {
                            if (block.sets.isEmpty()) {
                                Text("No sets yet.", color = ShiftColors.Muted)
                            } else {
                                block.sets.forEachIndexed { index, set ->
                                    SetRow(
                                        index = index,
                                        set = set,
                                        load = load,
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
                                load = load,
                                onWeight = { vm.updateSet(session.id, block.exerciseId, current.id, weight = it, weightSet = true) },
                                onReps = { vm.updateSet(session.id, block.exerciseId, current.id, reps = it, repsSet = true) },
                                onRir = { vm.updateSet(session.id, block.exerciseId, current.id, rir = it, rirSet = true) },
                                onNote = { vm.updateSet(session.id, block.exerciseId, current.id, note = it) },
                                onLog = {
                                    val remainingInBlock = block.sets.count { !it.completed }
                                    val finishingBlock = !current.completed && remainingInBlock == 1
                                    vm.logSet(session.id, block.exerciseId, current.id, rest)
                                    if (finishingBlock && setReadyToLog(current.weight, current.reps, load)) {
                                        val nextIncomplete = session.exercises
                                            .drop(blockIndex + 1)
                                            .firstOrNull { ex -> ex.sets.any { !it.completed } }
                                            ?: session.exercises.firstOrNull { ex ->
                                                ex.exerciseId != block.exerciseId && ex.sets.any { !it.completed }
                                            }
                                        if (nextIncomplete != null) {
                                            openId = nextIncomplete.exerciseId
                                        }
                                    }
                                },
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
            if (confirmEmptyFinish) {
                Text("No sets are marked done yet. Finish and save an empty session anyway?", color = ShiftColors.Warn)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TouchButton("Finish anyway", Modifier.weight(1f)) {
                        vm.completeSession(session.id)
                        vm.setRestUntil(null)
                        onDone()
                    }
                    TouchButton("Keep logging", Modifier.weight(1f), outline = true) {
                        confirmEmptyFinish = false
                    }
                }
            } else {
                TouchButton(if (allSetsDone) "Finish session ✓" else "Finish session") {
                    if (doneSets == 0) {
                        confirmEmptyFinish = true
                    } else {
                        vm.completeSession(session.id)
                        vm.setRestUntil(null)
                        vm.note("Saved ${session.dayName} · $doneSets ${if (doneSets == 1) "set" else "sets"}")
                        onDone()
                    }
                }
            }
            AnimatedVisibility(
                visible = confirmDiscard,
                enter = fadeIn(tween(Motion.Status)),
                exit = fadeOut(tween(Motion.Fade)),
            ) {
                Text("Discard this session? Logged sets from tonight are removed. Older history stays.")
            }
            if (confirmDiscard) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TouchButton("Discard", Modifier.weight(1f), outline = true) {
                        vm.discardSession(session.id)
                        vm.setRestUntil(null)
                        onDone()
                    }
                    TouchButton("Keep logging", Modifier.weight(1f), outline = true) {
                        confirmDiscard = false
                    }
                }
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
                val load = template?.load ?: "weight"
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
                            load = load,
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
    load: String,
    onWeight: (Double?) -> Unit,
    onReps: (Double?) -> Unit,
    onRir: (Int?) -> Unit,
    onNote: (String) -> Unit,
    onLog: () -> Unit,
    onRemove: () -> Unit,
) {
    val bodyweight = load == "bodyweight"
    val statusColor by animateColorAsState(
        targetValue = if (set.completed) ShiftColors.Ok else ShiftColors.Ink,
        animationSpec = tween(Motion.Status),
        label = "set",
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Set ${index + 1}${if (set.completed) " · logged ✓" else ""}",
            fontWeight = FontWeight.SemiBold,
            color = statusColor,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(
                label = if (bodyweight) "Added lb (opt)" else "Weight (lb)",
                value = set.weight,
                identity = set.id,
                steps = listOf(-5.0, 5.0),
                onValue = onWeight,
                modifier = Modifier.weight(1f),
            )
            NumberField(
                label = "Reps",
                value = set.reps,
                identity = set.id,
                steps = listOf(-1.0, 1.0),
                onValue = onReps,
                modifier = Modifier.weight(1f),
            )
        }
        Text("Reps in reserve · target 1–2", color = ShiftColors.Muted, fontSize = 12.sp)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(0, 1, 2, 3, 4).forEach { value ->
                val selected = set.rir == value
                CenteredPill(
                    label = if (value == 4) "4+" else "$value",
                    selected = selected,
                    onClick = { onRir(if (selected) null else value) },
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                )
            }
        }
        if (set.rir == 0) {
            Text("0 RIR is a grind. On late nights, leave 1–2.", color = ShiftColors.Warn, fontSize = 12.sp)
        }
        NoteField(set.note, set.id, placeholder = "Set note") { onNote(it) }
        val ready = setReadyToLog(set.weight, set.reps, load)
        TouchButton(
            if (set.completed) "Logged ✓" else "Log set",
            enabled = !set.completed && ready,
            onClick = onLog,
        )
        if (!set.completed && !ready) {
            Text(
                if (bodyweight) "Enter reps before logging this set."
                else "Enter weight and reps before logging this set.",
                color = ShiftColors.Muted,
                fontSize = 13.sp,
            )
        }
        if (!set.completed) QuietButton("Remove set", onClick = onRemove)
    }
}

@Composable
private fun CompactActionPill(
    label: String,
    accent: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    androidx.compose.material3.Surface(
        modifier = modifier
            .heightIn(min = 40.dp)
            .tapScale(interaction = interaction),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
        color = if (accent) androidx.compose.ui.graphics.Color(0xFF14323C) else ShiftColors.Panel,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (accent) ShiftColors.Cyan.copy(alpha = 0.55f) else ShiftColors.Line,
        ),
        onClick = onClick,
        interactionSource = interaction,
    ) {
        androidx.compose.foundation.layout.Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                color = if (accent) ShiftColors.Cyan else ShiftColors.Ink,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun CenteredPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    androidx.compose.material3.Surface(
        modifier = modifier.tapScale(interaction = interaction),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
        color = if (selected) androidx.compose.ui.graphics.Color(0xFF14323C) else ShiftColors.Panel,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (selected) ShiftColors.Cyan else ShiftColors.Line,
        ),
        onClick = onClick,
        interactionSource = interaction,
    ) {
        androidx.compose.foundation.layout.Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                color = if (selected) ShiftColors.Cyan else ShiftColors.Ink,
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun NumberField(
    label: String,
    value: Double?,
    identity: String,
    steps: List<Double>,
    onValue: (Double?) -> Unit,
    modifier: Modifier,
) {
    var text by remember(identity, label) { mutableStateOf(value?.let(::trimNumber) ?: "") }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(value) {
        if (!focused) text = value?.let(::trimNumber) ?: ""
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ShiftField(
            value = text,
            onValueChange = { raw ->
                val cleaned = sanitizeDecimal(raw)
                text = cleaned
                onValue(cleaned.toDoubleOrNull())
            },
            label = { Text(label, maxLines = 1) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            textStyle = androidx.compose.material3.MaterialTheme.typography.titleLarge,
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
            onFocusChange = { focused = it },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            steps.forEach { delta ->
                val caption = if (delta > 0) "+${trimNumber(delta)}" else trimNumber(delta)
                CenteredPill(
                    label = caption,
                    selected = false,
                    onClick = {
                        val next = (((text.toDoubleOrNull() ?: 0.0) + delta).coerceAtLeast(0.0) * 100).roundToInt() / 100.0
                        text = trimNumber(next)
                        onValue(next)
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 42.dp),
                )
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
