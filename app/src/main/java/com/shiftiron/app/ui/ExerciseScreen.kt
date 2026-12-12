package com.shiftiron.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiftiron.app.data.ImageStore
import com.shiftiron.app.domain.uid
import com.shiftiron.app.model.Exercise
import com.shiftiron.app.model.MUSCLE_LABEL
import com.shiftiron.app.model.MUSCLES
import com.shiftiron.app.ui.theme.ShiftColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExerciseScreen(
    exerciseId: String?,
    dayId: String?,
    programId: String?,
    state: AppState,
    vm: ShiftIronViewModel,
    onBack: () -> Unit,
) {
    val existing = exerciseId?.let { state.exercise(it) }
    if (exerciseId != null && existing == null && state.ready) {
        Column(Modifier.padding(top = 24.dp)) {
            Text("That exercise is gone.")
            TouchButton("Back", onClick = onBack)
        }
        return
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val draftId = remember(exerciseId) { exerciseId ?: uid("ex") }
    var name by remember(draftId) { mutableStateOf(existing?.name ?: "") }
    var equipment by remember(draftId) { mutableStateOf(existing?.equipment ?: "") }
    var muscles by remember(draftId) { mutableStateOf(existing?.muscles ?: emptyList()) }
    var cues by remember(draftId) { mutableStateOf(existing?.cues?.joinToString("\n") ?: "") }
    var notes by remember(draftId) { mutableStateOf(existing?.notes ?: "") }
    var repRange by remember(draftId) { mutableStateOf(existing?.repRange ?: "8–10") }
    var sets by remember(draftId) { mutableIntStateOf(existing?.defaultSets ?: 3) }
    var rest by remember(draftId) { mutableIntStateOf(existing?.restSeconds ?: 90) }
    var load by remember(draftId) { mutableStateOf(existing?.load ?: "weight") }
    var diagramId by remember(draftId) { mutableStateOf(existing?.diagramId ?: "generic") }
    var imageRef by remember(draftId) { mutableStateOf(existing?.customImage) }
    var pending by remember(draftId) { mutableStateOf<String?>(null) }
    var pickingDiagram by remember { mutableStateOf(false) }
    var showHowTo by remember { mutableStateOf(false) }
    var showCues by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val diagrams = remember { DiagramCatalog.all(context) }
    val photo = remember(imageRef, pending) {
        ImageStore.bitmap(context, pending ?: imageRef)
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val data = vm.readPhoto(uri)
            if (data == null) vm.note("Could not read that image.") else pending = data
        }
    }
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        QuietButton("Back", onClick = onBack)
        Text(if (existing == null) "New exercise" else existing.name, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
        Text("Working sets stop at 1–2 reps in reserve.", color = ShiftColors.Muted)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TouchButton("How to", Modifier.weight(1f), outline = true) { showHowTo = true }
            TouchButton("Cues", Modifier.weight(1f), outline = true) { showCues = true }
        }
        TouchButton("Choose diagram", outline = true) { pickingDiagram = true }
        TouchButton("Choose demo photo") { picker.launch("image/*") }
        if (imageRef != null || pending != null) {
            QuietButton("Remove photo") {
                pending = null
                imageRef = null
            }
        }
        OutlinedTextField(name, { name = it }, label = { Text("Name") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(equipment, { equipment = it }, label = { Text("Equipment") }, modifier = Modifier.fillMaxWidth())
        Text("Muscles", color = ShiftColors.Steel)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MUSCLES.forEach { muscle ->
                FilterChip(
                    selected = muscle in muscles,
                    onClick = {
                        muscles = if (muscle in muscles) muscles - muscle else muscles + muscle
                    },
                    label = { Text(MUSCLE_LABEL[muscle] ?: muscle) },
                )
            }
        }
        OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(repRange, { repRange = it }, label = { Text("Rep range") }, modifier = Modifier.fillMaxWidth())
        Text("Sets $sets", fontWeight = FontWeight.SemiBold)
        RowSteppers({ if (sets > 1) sets -= 1 }, { if (sets < 8) sets += 1 })
        Text("Rest ${rest}s", fontWeight = FontWeight.SemiBold)
        RowSteppers({ rest = (rest - 15).coerceAtLeast(15) }, { rest = (rest + 15).coerceAtMost(600) })
        TouchButton(if (load == "bodyweight") "Bodyweight" else "Loaded", outline = true) {
            load = if (load == "bodyweight") "weight" else "bodyweight"
        }
        TouchButton("Save exercise") {
            val exercise = Exercise(
                id = draftId,
                name = name.ifBlank { "Exercise" },
                equipment = equipment,
                muscles = muscles,
                cues = cues.lines().map { it.trim() }.filter { it.isNotEmpty() },
                diagramId = diagramId,
                notes = notes,
                customImage = imageRef,
                defaultSets = sets,
                repRange = repRange.ifBlank { "8–10" },
                restSeconds = rest,
                load = load,
                seeded = existing?.seeded ?: false,
            )
            vm.saveExercise(exercise, pending) {
                if (existing == null && programId != null && dayId != null) {
                    vm.addExerciseToDay(programId, dayId, draftId)
                }
                onBack()
            }
        }
        if (existing != null) {
            if (confirmDelete) {
                Text("Delete this exercise from the library? Past logs keep the name.")
                TouchButton("Delete exercise") { vm.deleteExercise(existing.id, onBack) }
            } else {
                QuietButton("Delete exercise") { confirmDelete = true }
            }
        }
    }
    if (pickingDiagram) {
        AlertDialog(
            onDismissRequest = { pickingDiagram = false },
            title = { Text("Diagram") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    diagrams.forEach { item ->
                        TextButton(onClick = {
                            diagramId = item.id
                            pickingDiagram = false
                        }) { Text(item.name) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickingDiagram = false }) { Text("Close") } },
        )
    }
    if (showHowTo) {
        HowToSheet(
            name = name.ifBlank { "Exercise" },
            equipment = equipment,
            diagramId = diagramId,
            muscles = muscles,
            cues = cues.lines().map { it.trim() }.filter { it.isNotEmpty() },
            photo = photo,
            onDismiss = { showHowTo = false },
        )
    }
    if (showCues) {
        DetailSheet(onDismiss = { showCues = false }) {
            Text("Cues", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            Text("One cue per line. They show on the workout screen from the Cues button.", color = ShiftColors.Muted)
            OutlinedTextField(
                cues,
                { cues = it },
                label = { Text("Cues, one per line") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 4,
            )
            TouchButton("Done") { showCues = false }
        }
    }
}

@Composable
private fun RowSteppers(down: () -> Unit, up: () -> Unit) {
    androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TouchButton("−", Modifier.weight(1f), outline = true, onClick = down)
        TouchButton("+", Modifier.weight(1f), outline = true, onClick = up)
    }
}

@Composable
fun ExerciseLibraryScreen(state: AppState, onOpen: (String) -> Unit, onCreate: () -> Unit, onBack: () -> Unit) {
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        QuietButton("Back", onClick = onBack)
        Text("Exercises", fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
        state.exercises.forEach { exercise ->
            TouchButton(exercise.name, outline = true) { onOpen(exercise.id) }
        }
        TouchButton("New exercise", onClick = onCreate)
    }
}
