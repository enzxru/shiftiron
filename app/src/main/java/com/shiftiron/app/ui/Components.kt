package com.shiftiron.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiftiron.app.domain.Intensity
import com.shiftiron.app.domain.ShiftMode
import com.shiftiron.app.domain.intensityGuidance
import com.shiftiron.app.domain.normalizeShift
import com.shiftiron.app.domain.shiftLabel
import com.shiftiron.app.domain.todayIso
import com.shiftiron.app.model.FuelDay
import com.shiftiron.app.model.FuelTargets
import com.shiftiron.app.ui.theme.ShiftColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun TouchButton(
    text: String,
    modifier: Modifier = Modifier,
    outline: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val mod = modifier.fillMaxWidth().heightIn(min = 56.dp)
    if (outline) {
        OutlinedButton(onClick = onClick, modifier = mod, enabled = enabled) { Text(text) }
    } else {
        Button(onClick = onClick, modifier = mod, enabled = enabled) { Text(text) }
    }
}

@Composable
fun QuietButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = modifier.heightIn(min = 48.dp)) { Text(text) }
}

@Composable
fun HowToContent(
    name: String,
    equipment: String,
    diagramId: String,
    muscles: List<String>,
    cues: List<String>,
    photo: ImageBitmap?,
    modifier: Modifier = Modifier,
    showTitle: Boolean = true,
) {
    val context = LocalContext.current
    val diagram = remember(diagramId) { DiagramCatalog.get(context, diagramId.ifBlank { "generic" }) }
    val shownMuscles = muscles.ifEmpty { diagram.start.muscles }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (showTitle && name.isNotBlank()) {
            Text(name, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        }
        Text(diagram.name.ifBlank { equipment.ifBlank { "Setup" } }, color = ShiftColors.Steel)
        PoseDiagram(diagram.start, diagram.end, shownMuscles, photo)
        Text("Setup", color = ShiftColors.Steel, fontWeight = FontWeight.SemiBold)
        if (cues.isEmpty()) {
            Text("Follow the start and finish positions.", color = ShiftColors.Muted)
        } else {
            cues.forEach { cue -> Text("• $cue") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HowToSheet(
    name: String,
    equipment: String,
    diagramId: String,
    muscles: List<String>,
    cues: List<String>,
    photo: ImageBitmap?,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ShiftColors.Charcoal,
    ) {
        HowToContent(
            name = name,
            equipment = equipment,
            diagramId = diagramId,
            muscles = muscles,
            cues = cues,
            photo = photo,
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        )
    }
}

@Composable
fun SectionCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = ShiftColors.Charcoal,
        shape = RoundedCornerShape(20.dp),
        content = content,
    )
}

@Composable
fun IntensityBanner(fuel: FuelDay?, shift: String) {
    val guidance = intensityGuidance(fuel, shift)
    val accent = when (guidance.intensity) {
        Intensity.Push -> ShiftColors.Cyan
        Intensity.Controlled -> ShiftColors.Steel
        Intensity.Gi -> ShiftColors.Warn
    }
    SectionCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "TONIGHT'S TRAINING INTENSITY GUIDANCE",
                color = accent,
                fontSize = 11.sp,
                letterSpacing = 1.1.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(guidance.title, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = accent)
            Text(guidance.body, color = ShiftColors.Ink)
            if (fuel == null) {
                Text(
                    "No ShiftFuel update today. The shift profile still applies. Enter macros when you have them.",
                    color = ShiftColors.Muted,
                )
            }
        }
    }
}

@Composable
fun ShiftFuelCard(today: FuelDay?, shift: String, onSave: (FuelDay) -> Unit, onShift: (String) -> Unit) {
    val ceiling = today?.calorieCeiling?.takeIf { it > 0 } ?: FuelTargets.KCAL
    val cap = today?.fatHardCapG?.takeIf { it > 0 } ?: FuelTargets.FAT_GUARDRAIL
    var editing by remember(today?.date, today?.updatedAtEpoch, today?.source) { mutableStateOf(false) }
    val selected = normalizeShift(shift)
    SectionCard {
        Column(Modifier.padding(16.dp)) {
            Text("READINESS", color = ShiftColors.Steel, fontSize = 11.sp, letterSpacing = 1.1.sp, fontWeight = FontWeight.SemiBold)
            Text(shiftLabel(selected), color = ShiftColors.Muted, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ShiftChip("Day Off", ShiftMode.DAY_OFF, selected, Modifier.weight(1f), onShift)
                ShiftChip("Control Center", ShiftMode.CONTROL_CENTER, selected, Modifier.weight(1f), onShift)
            }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ShiftChip("5k Tour", ShiftMode.INTERIOR_TOUR, selected, Modifier.weight(1f), onShift)
                ShiftChip("10k Patrol", ShiftMode.VEHICLE_PATROL, selected, Modifier.weight(1f), onShift)
            }
            Row(Modifier.padding(top = 16.dp)) {
                Text(
                    "SHIFTFUEL",
                    color = ShiftColors.Steel,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text("$ceiling kcal ceiling")
            }
            if (today == null) {
                Text(
                    "No update for ${formatDay(todayIso())}. The plan stays ${FuelTargets.KCAL} kcal, ${FuelTargets.PROTEIN} g protein, ${FuelTargets.CARBS} g carbs, ${FuelTargets.FAT} g fat, hard stop ${FuelTargets.FAT_GUARDRAIL} g.",
                    color = ShiftColors.Muted,
                    modifier = Modifier.padding(top = 8.dp),
                )
            } else {
                Text(
                    if (today.fromShiftFuel) "From ShiftFuel · ${formatEpoch(today.updatedAtEpoch)}" else "Entered on this phone · ${formatEpoch(today.updatedAtEpoch)}",
                    color = ShiftColors.Steel,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Text(
                    "${formatCount(today.caloriesConsumed)} / ${formatCount(ceiling)} kcal · ${formatCount(today.stepsToday)} steps",
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 8.dp),
                )
                LinearProgressIndicator(
                    progress = { (today.caloriesConsumed / ceiling.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    color = ShiftColors.Cyan,
                    trackColor = ShiftColors.Secondary,
                )
            }
            Row(Modifier.padding(top = 12.dp)) {
                Macro("Protein", if (today == null) "${FuelTargets.PROTEIN} g" else "${today.proteinG} g", Modifier.weight(1f))
                Macro("Carbs", if (today == null) "${FuelTargets.CARBS} g" else "${today.carbsG} g", Modifier.weight(1f).padding(horizontal = 6.dp))
                Macro("Fat", if (today == null) "${FuelTargets.FAT} g" else "${today.fatG} g", Modifier.weight(1f))
            }
            val fatNow = today?.fatG ?: FuelTargets.FAT
            val fatColor = if (fatNow > cap) ShiftColors.Danger else if (fatNow > FuelTargets.FAT) ShiftColors.Warn else ShiftColors.Cyan
            Row(Modifier.padding(top = 12.dp)) {
                Text("FAT ${if (today == null) "TARGET" else "$fatNow g"}", color = ShiftColors.Muted, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
                Text("Hard stop $cap g", color = ShiftColors.Warn, style = MaterialTheme.typography.labelSmall)
            }
            LinearProgressIndicator(
                progress = { (fatNow / cap.toFloat()).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                color = fatColor,
                trackColor = ShiftColors.Secondary,
            )
            Text(
                "Late meal stays low-fat: whey isolate, 0% Greek yogurt, rice cakes, cream of rice, banana, applesauce.",
                color = ShiftColors.Muted,
                modifier = Modifier.padding(top = 12.dp),
            )
            Text(
                "Skip fried food and heavy cheese after the shift. Fat slows the meal, and nausea shows up faster.",
                color = ShiftColors.Muted,
                modifier = Modifier.padding(top = 6.dp),
            )
            if (!editing) {
                TouchButton(
                    if (today == null) "Enter today's numbers" else if (today.fromShiftFuel) "Override today's numbers" else "Edit today's numbers",
                    outline = true,
                    modifier = Modifier.padding(top = 12.dp),
                ) { editing = true }
            }
            if (editing) {
                FuelEditor(today, ceiling, cap, onSave)
            }
        }
    }
}

@Composable
private fun FuelEditor(today: FuelDay?, ceiling: Int, cap: Int, onSave: (FuelDay) -> Unit) {
    var calories by remember(today?.updatedAtEpoch) { mutableStateOf(today?.caloriesConsumed?.toString().orEmpty()) }
    var protein by remember(today?.updatedAtEpoch) { mutableStateOf(today?.proteinG?.toString().orEmpty()) }
    var carbs by remember(today?.updatedAtEpoch) { mutableStateOf(today?.carbsG?.toString().orEmpty()) }
    var fat by remember(today?.updatedAtEpoch) { mutableStateOf(today?.fatG?.toString().orEmpty()) }
    var steps by remember(today?.updatedAtEpoch) { mutableStateOf(today?.stepsToday?.toString().orEmpty()) }
    var calorieCap by remember(today?.updatedAtEpoch) { mutableStateOf(ceiling.toString()) }
    var fatCap by remember(today?.updatedAtEpoch) { mutableStateOf(cap.toString()) }
    var error by remember { mutableStateOf<String?>(null) }
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            if (today == null) "Enter today's numbers" else "Override today's numbers",
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            "Used when ShiftFuel has not sent an update today. Saving replaces the numbers on this phone until the next broadcast.",
            color = ShiftColors.Muted,
        )
        CountField("Calories eaten", calories) { calories = it }
        CountField("Calorie ceiling", calorieCap) { calorieCap = it }
        CountField("Protein g", protein) { protein = it }
        CountField("Carbs g", carbs) { carbs = it }
        CountField("Fat g", fat) { fat = it }
        CountField("Fat hard cap g", fatCap) { fatCap = it }
        CountField("Steps today", steps) { steps = it }
        if (error != null) Text(error!!, color = ShiftColors.Warn)
        TouchButton("Save today's fuel") {
            val parsed = parseFuel(calories, calorieCap, protein, carbs, fat, fatCap, steps)
            if (parsed == null) {
                error = "Use whole numbers. Calories up to 20,000, macros up to 1,000, steps up to 200,000."
            } else {
                error = null
                onSave(parsed)
            }
        }
    }
}

@Composable
private fun ShiftChip(label: String, value: String, selected: String, modifier: Modifier, onShift: (String) -> Unit) {
    FilterChip(
        selected = selected == value,
        onClick = { onShift(value) },
        label = { Text(label, maxLines = 1) },
        modifier = modifier.heightIn(min = 48.dp),
    )
}

@Composable
private fun CountField(label: String, value: String, onValue: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValue(it.filter { ch -> ch.isDigit() }.take(6)) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
}

private fun parseFuel(
    calories: String,
    ceiling: String,
    protein: String,
    carbs: String,
    fat: String,
    fatCap: String,
    steps: String,
): FuelDay? {
    val eaten = count(calories, 20_000) ?: return null
    val capKcal = count(ceiling, 20_000) ?: return null
    val proteinG = count(protein, 1_000) ?: return null
    val carbsG = count(carbs, 1_000) ?: return null
    val fatG = count(fat, 1_000) ?: return null
    val hardCap = count(fatCap, 1_000) ?: return null
    val stepsToday = count(steps, 200_000) ?: return null
    if (capKcal == 0 || hardCap == 0) return null
    return FuelDay(
        date = todayIso(),
        caloriesConsumed = eaten,
        calorieCeiling = capKcal,
        proteinG = proteinG,
        carbsG = carbsG,
        fatG = fatG,
        fatHardCapG = hardCap,
        stepsToday = stepsToday,
        updatedAtEpoch = System.currentTimeMillis(),
        source = FuelDay.SOURCE_MANUAL,
    )
}

private fun count(raw: String, max: Int): Int? {
    if (raw.isBlank()) return null
    val value = raw.toIntOrNull() ?: return null
    if (value !in 0..max) return null
    return value
}

private fun formatCount(value: Int): String = "%,d".format(Locale.US, value)

private fun formatDay(iso: String): String {
    val date = runCatching { java.time.LocalDate.parse(iso) }.getOrNull() ?: return iso
    return date.format(DateTimeFormatter.ofPattern("MMM d", Locale.US))
}

private fun formatEpoch(epoch: Long): String {
    val millis = if (epoch in 1..9_999_999_999L) epoch * 1000 else epoch
    val time = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    return time.format(DateTimeFormatter.ofPattern("h:mm a", Locale.US))
}

@Composable
private fun Macro(label: String, value: String, modifier: Modifier) {
    Surface(modifier, color = ShiftColors.Obsidian, shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.padding(vertical = 8.dp), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
            Text(label.uppercase(), color = ShiftColors.Muted, style = MaterialTheme.typography.labelSmall)
            Text(value, fontWeight = FontWeight.SemiBold)
        }
    }
}
