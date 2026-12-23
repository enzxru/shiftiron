package com.shiftiron.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiftiron.app.model.ProgramDay
import com.shiftiron.app.ui.theme.ShiftColors

@Composable
fun ProgramsScreen(
    state: AppState,
    vm: ShiftIronViewModel,
    onOpen: (String) -> Unit,
    onExercise: (String) -> Unit,
) {
    var showArchived by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    val visible = state.programs.filter { showArchived || !it.archived }
    val archivedCount = state.programs.count { it.archived }
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(top = 10.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("PLANS", color = ShiftColors.Cyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.4.sp)
        Text("Programs", fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Text("Swap blocks without losing the log. The late-night split is fully editable.", color = ShiftColors.Muted)
        if (visible.isEmpty()) {
            SectionCard {
                Text("Nothing active. Restore an archived plan or create one.", Modifier.padding(16.dp))
            }
        }
        visible.forEach { program ->
            val isActive = state.settings.activeProgramId == program.id
            SectionCard(borderColor = if (isActive) ShiftColors.Cyan.copy(alpha = 0.55f) else ShiftColors.Line) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(program.name, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        if (isActive) {
                            Text(
                                "ACTIVE",
                                color = ShiftColors.Cyan,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                            )
                        }
                    }
                    Text(
                        "${program.days.size} days" +
                            (if (program.archived) " · archived" else ""),
                        color = ShiftColors.Muted,
                        fontSize = 13.sp,
                    )
                    if (program.description.isNotBlank()) Text(program.description, color = ShiftColors.Steel, fontSize = 14.sp)
                    TouchButton("Edit plan") { onOpen(program.id) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!isActive && !program.archived) {
                            TouchButton("Make active", Modifier.weight(1f), outline = true) { vm.setActiveProgram(program.id) }
                        }
                        TouchButton("Duplicate", Modifier.weight(1f), outline = true) { vm.duplicateProgram(program.id) }
                    }
                    QuietButton(if (program.archived) "Restore" else "Archive") {
                        vm.setArchived(program.id, !program.archived)
                    }
                }
            }
        }
        if (archivedCount > 0) {
            QuietButton(if (showArchived) "Hide archived" else "Show archived ($archivedCount)") {
                showArchived = !showArchived
            }
        }
        TouchButton("New plan") { creating = true }
        QuietButton("Exercise library") { onExercise("") }
    }
    if (creating) {
        NewPlanDialog(
            onDismiss = { creating = false },
            onCreate = { late, name ->
                creating = false
                vm.createProgram(late, name) { onOpen(it) }
            },
        )
    }
}

@Composable
private fun NewPlanDialog(onDismiss: () -> Unit, onCreate: (Boolean, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var late by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New plan") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Start from the late-night split or a blank day.")
                ShiftField(name, { name = it }, label = { Text("Name") }, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (late) "Late-night split" else "Blank day", modifier = Modifier.weight(1f))
                    Switch(checked = late, onCheckedChange = { late = it })
                }
            }
        },
        confirmButton = { TextButton(onClick = { onCreate(late, name) }) { Text("Create") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun ProgramEditorScreen(
    programId: String,
    state: AppState,
    vm: ShiftIronViewModel,
    onExercise: (String?, String) -> Unit,
    onBack: () -> Unit,
) {
    val program = state.programs.find { it.id == programId }
    if (program == null) {
        Column(Modifier.padding(top = 24.dp)) {
            Text("That plan is gone.")
            TouchButton("Back", onClick = onBack)
        }
        return
    }
    var name by remember(program.id) { mutableStateOf(program.name) }
    var description by remember(program.id) { mutableStateOf(program.description) }
    var addForDay by remember { mutableStateOf<String?>(null) }
    var swapDay by remember { mutableStateOf<Int?>(null) }
    var swapExercise by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val queue = ((program.nextDayIndex % program.days.size.coerceAtLeast(1)) + program.days.size.coerceAtLeast(1)) % program.days.size.coerceAtLeast(1)
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        QuietButton("Back") { onBack() }
        Text(program.name, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
        ShiftField(name, { name = it }, label = { Text("Name") }, modifier = Modifier.fillMaxWidth())
        ShiftField(description, { description = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
        TouchButton("Save name") { vm.updateProgramMeta(program.id, name, description) }
        program.days.forEachIndexed { index, day ->
            DayEditor(
                day = day,
                index = index,
                queued = index == queue && program.days.isNotEmpty(),
                exerciseName = { state.exercise(it)?.name ?: "Missing exercise" },
                onSave = { vm.updateDay(program.id, it) },
                onMove = { to -> vm.moveDay(program.id, index, to) },
                onSwap = { swapDay = index },
                onDelete = { vm.removeDay(program.id, day.id) },
                onAdd = { addForDay = day.id },
                onOpen = { onExercise(it, day.id) },
                onMoveExercise = { from, to -> vm.moveExercise(program.id, day.id, from, to) },
                onSwapExercise = { position -> swapExercise = day.id to position },
                onRemoveExercise = { vm.removeExerciseFromDay(program.id, day.id, it) },
                last = index == program.days.lastIndex,
            )
        }
        TouchButton("Add day") { vm.addDay(program.id) }
        if (confirmDelete) {
            Text("Delete this plan? Logged sessions stay in History.")
            TouchButton("Delete plan") {
                vm.deleteProgram(program.id)
                onBack()
            }
        } else {
            QuietButton("Delete plan") { confirmDelete = true }
        }
    }
    val dayId = addForDay
    if (dayId != null) {
        val day = program.days.find { it.id == dayId }
        AlertDialog(
            onDismissRequest = { addForDay = null },
            title = { Text("Add exercise") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    state.exercises.filter { day == null || it.id !in day.exerciseIds }.forEach { exercise ->
                        TextButton(onClick = {
                            vm.addExerciseToDay(program.id, dayId, exercise.id)
                            addForDay = null
                        }) { Text(exercise.name) }
                    }
                    TextButton(onClick = {
                        addForDay = null
                        onExercise(null, dayId)
                    }) { Text("Create new exercise") }
                }
            },
            confirmButton = { TextButton(onClick = { addForDay = null }) { Text("Close") } },
        )
    }
    val swapIndex = swapDay
    if (swapIndex != null) {
        AlertDialog(
            onDismissRequest = { swapDay = null },
            title = { Text("Swap day") },
            text = {
                Column {
                    program.days.forEachIndexed { index, day ->
                        if (index != swapIndex) {
                            TextButton(onClick = {
                                vm.swapDay(program.id, swapIndex, index)
                                swapDay = null
                            }) { Text(day.name) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { swapDay = null }) { Text("Close") } },
        )
    }
    val swapEx = swapExercise
    if (swapEx != null) {
        val day = program.days.find { it.id == swapEx.first }
        AlertDialog(
            onDismissRequest = { swapExercise = null },
            title = { Text("Swap exercise") },
            text = {
                Column {
                    day?.exerciseIds?.forEachIndexed { index, id ->
                        if (index != swapEx.second) {
                            TextButton(onClick = {
                                vm.swapExercise(program.id, day.id, swapEx.second, index)
                                swapExercise = null
                            }) { Text(state.exercise(id)?.name ?: "Exercise") }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { swapExercise = null }) { Text("Close") } },
        )
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun DayEditor(
    day: ProgramDay,
    index: Int,
    queued: Boolean,
    exerciseName: (String) -> String,
    onSave: (ProgramDay) -> Unit,
    onMove: (Int) -> Unit,
    onSwap: () -> Unit,
    onDelete: () -> Unit,
    onAdd: () -> Unit,
    onOpen: (String) -> Unit,
    onMoveExercise: (Int, Int) -> Unit,
    onSwapExercise: (Int) -> Unit,
    onRemoveExercise: (String) -> Unit,
    last: Boolean,
) {
    var name by remember(day.id) { mutableStateOf(day.name) }
    var focus by remember(day.id) { mutableStateOf(day.focus) }
    SectionCard {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (queued) "Up next · queue slot ${index + 1}" else "Queue slot ${index + 1}", color = ShiftColors.Cyan, fontSize = 12.sp)
            ShiftField(name, { name = it }, label = { Text("Day") }, modifier = Modifier.fillMaxWidth())
            ShiftField(focus, { focus = it }, label = { Text("Focus") }, modifier = Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Heavy lower body", modifier = Modifier.weight(1f))
                Switch(checked = day.lowerBodyHeavy, onCheckedChange = {
                    onSave(day.copy(name = name, focus = focus, lowerBodyHeavy = it))
                })
            }
            TouchButton("Save day") { onSave(day.copy(name = name, focus = focus)) }
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (index > 0) QuietButton("Up") { onMove(index - 1) }
                if (!last) QuietButton("Down") { onMove(index + 1) }
                QuietButton("Swap") { onSwap() }
                QuietButton("Delete") { onDelete() }
            }
            day.exerciseIds.forEachIndexed { position, id ->
                Text("${position + 1}. ${exerciseName(id)}", fontWeight = FontWeight.SemiBold)
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    QuietButton("Open") { onOpen(id) }
                    if (position > 0) QuietButton("Up") { onMoveExercise(position, position - 1) }
                    if (position < day.exerciseIds.lastIndex) QuietButton("Down") { onMoveExercise(position, position + 1) }
                    QuietButton("Swap") { onSwapExercise(position) }
                    QuietButton("Remove") { onRemoveExercise(id) }
                }
            }
            TouchButton("Add exercise", outline = true, onClick = onAdd)
        }
    }
}
