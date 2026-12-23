package com.shiftiron.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import com.shiftiron.app.domain.intensityGuidance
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
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(16.dp)
    val mod = modifier.fillMaxWidth().heightIn(min = 52.dp).tapScale(enabled, interaction)
    if (outline) {
        OutlinedButton(
            onClick = onClick,
            modifier = mod,
            enabled = enabled,
            shape = shape,
            border = androidx.compose.foundation.BorderStroke(1.dp, ShiftColors.Line),
            colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                containerColor = ShiftColors.Panel,
                contentColor = ShiftColors.Ink,
                disabledContainerColor = ShiftColors.Charcoal,
                disabledContentColor = ShiftColors.Muted,
            ),
            interactionSource = interaction,
        ) {
            MotionLabel(text, fontWeight = FontWeight.SemiBold)
        }
    } else {
        Button(
            onClick = onClick,
            modifier = mod,
            enabled = enabled,
            shape = shape,
            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                containerColor = ShiftColors.Cyan,
                contentColor = ShiftColors.OnCyan,
                disabledContainerColor = ShiftColors.Secondary,
                disabledContentColor = ShiftColors.Muted,
            ),
            interactionSource = interaction,
        ) {
            MotionLabel(text, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun QuietButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    TextButton(
        onClick = onClick,
        interactionSource = interaction,
        colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = ShiftColors.Cyan),
        modifier = modifier.heightIn(min = 44.dp).tapScale(interaction = interaction),
    ) { MotionLabel(text, fontWeight = FontWeight.Medium) }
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
        sheetState = rememberShiftSheetState(),
        containerColor = ShiftColors.Charcoal,
    ) {
        FadeIn {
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberShiftSheetState(),
        containerColor = ShiftColors.Charcoal,
    ) {
        FadeIn {
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                content()
            }
        }
    }
}

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    borderColor: androidx.compose.ui.graphics.Color = ShiftColors.Line,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = ShiftColors.Charcoal,
        shape = RoundedCornerShape(22.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, borderColor),
        content = content,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IntensitySheet(fuel: FuelDay?, shift: String, onDismiss: () -> Unit) {
    val guidance = intensityGuidance(fuel, shift)
    val accent by animateColorAsState(
        targetValue = when (guidance.intensity) {
            Intensity.Push -> ShiftColors.Cyan
            Intensity.Controlled -> ShiftColors.Steel
            Intensity.Gi -> ShiftColors.Warn
        },
        animationSpec = tween(Motion.Status),
        label = "intensity",
    )
    DetailSheet(onDismiss = onDismiss) {
        Text(
            "Tonight's intensity",
            color = accent,
            fontSize = 12.sp,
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

@Composable
private fun MealReceipt(today: FuelDay?) {
    val meal = today?.takeIf { it.receivedAtEpoch > 0L }
    AnimatedContent(
        targetState = meal,
        contentKey = { it?.receivedAtEpoch to it?.receivedCalories to it?.receivedProtein to it?.receivedCarbs to it?.receivedFat },
        transitionSpec = { statusMove() },
        label = "meal",
    ) { received ->
        if (received == null) {
            Text("No meal received yet", color = ShiftColors.Muted)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Last meal from ShiftFuel", fontWeight = FontWeight.SemiBold)
                Text(
                    "${formatEpoch(received.receivedAtEpoch)} · ${formatCount(received.receivedCalories)} kcal · ${received.receivedProtein} g protein · ${received.receivedCarbs} g carbs · ${received.receivedFat} g fat",
                    color = ShiftColors.Steel,
                )
            }
        }
    }
}

fun fuelButtonLabel(today: FuelDay?): String {
    if (today == null) return "Fuel"
    return "Fuel · ${formatCount(today.caloriesConsumed)} kcal"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FuelSheet(today: FuelDay?, onSave: (FuelDay) -> Unit, onDismiss: () -> Unit) {
    val ceiling = today?.calorieCeiling?.takeIf { it > 0 } ?: FuelTargets.KCAL
    val cap = today?.fatHardCapG?.takeIf { it > 0 } ?: FuelTargets.FAT_GUARDRAIL
    var editing by remember(today?.date, today?.updatedAtEpoch, today?.source) { mutableStateOf(false) }
    DetailSheet(onDismiss = onDismiss) {
        Text("Fuel", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        MealReceipt(today)
        Row {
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
            )
        } else {
            MotionText(
                if (today.fromShiftFuel) "From ShiftFuel · ${formatEpoch(today.updatedAtEpoch)}" else "Entered on this phone · ${formatEpoch(today.updatedAtEpoch)}",
                color = ShiftColors.Steel,
            )
            MotionText(
                "${formatCount(today.caloriesConsumed)} / ${formatCount(ceiling)} kcal · ${formatCount(today.stepsToday)} steps",
                fontWeight = FontWeight.SemiBold,
            )
            val calorieProgress by animateFloatAsState(
                targetValue = (today.caloriesConsumed / ceiling.toFloat()).coerceIn(0f, 1f),
                animationSpec = tween(Motion.Status),
                label = "calories",
            )
            LinearProgressIndicator(
                progress = { calorieProgress },
                modifier = Modifier.fillMaxWidth(),
                color = ShiftColors.Cyan,
                trackColor = ShiftColors.Secondary,
            )
        }
        Row {
            Macro("Protein", if (today == null) "${FuelTargets.PROTEIN} g" else "${today.proteinG} g", Modifier.weight(1f))
            Macro("Carbs", if (today == null) "${FuelTargets.CARBS} g" else "${today.carbsG} g", Modifier.weight(1f).padding(horizontal = 6.dp))
            Macro("Fat", if (today == null) "${FuelTargets.FAT} g" else "${today.fatG} g", Modifier.weight(1f))
        }
        val fatNow = today?.fatG ?: FuelTargets.FAT
        val fatColor by animateColorAsState(
            targetValue = if (fatNow > cap) ShiftColors.Danger else if (fatNow > FuelTargets.FAT) ShiftColors.Warn else ShiftColors.Cyan,
            animationSpec = tween(Motion.Status),
            label = "fatColor",
        )
        val fatProgress by animateFloatAsState(
            targetValue = (fatNow / cap.toFloat()).coerceIn(0f, 1f),
            animationSpec = tween(Motion.Status),
            label = "fat",
        )
        Row {
            MotionText(
                "FAT ${if (today == null) "TARGET" else "$fatNow g"}",
                color = ShiftColors.Muted,
                modifier = Modifier.weight(1f),
                fontSize = 11.sp,
                letterSpacing = 0.5.sp,
            )
            Text("Hard stop $cap g", color = ShiftColors.Warn, style = MaterialTheme.typography.labelSmall)
        }
        LinearProgressIndicator(
            progress = { fatProgress },
            modifier = Modifier.fillMaxWidth(),
            color = fatColor,
            trackColor = ShiftColors.Secondary,
        )
        Text(
            "Late meal stays low-fat: whey isolate, 0% Greek yogurt, rice cakes, cream of rice, banana, applesauce.",
            color = ShiftColors.Muted,
        )
        Text(
            "Skip fried food and heavy cheese after the shift. Fat slows the meal, and nausea shows up faster.",
            color = ShiftColors.Muted,
        )
        if (!editing) {
            TouchButton(
                if (today == null) "Enter today's numbers" else if (today.fromShiftFuel) "Override today's numbers" else "Edit today's numbers",
                outline = true,
            ) { editing = true }
        }
        AnimatedVisibility(
            visible = editing,
            enter = fadeIn(tween(Motion.Status)),
            exit = fadeOut(tween(Motion.Fade)),
        ) {
            FuelEditor(today, ceiling, cap, onSave)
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
private fun CountField(label: String, value: String, onValue: (String) -> Unit) {
    ShiftField(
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
        Column(
            Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
        ) {
            Text(label.uppercase(), color = ShiftColors.Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            MotionText(value, fontWeight = FontWeight.SemiBold)
        }
    }
}
