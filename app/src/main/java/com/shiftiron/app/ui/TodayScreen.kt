package com.shiftiron.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiftiron.app.data.ImageStore
import com.shiftiron.app.domain.Intensity
import com.shiftiron.app.domain.ShiftMode
import com.shiftiron.app.domain.formatClock
import com.shiftiron.app.domain.formatShortDate
import com.shiftiron.app.domain.intensityGuidance
import com.shiftiron.app.domain.normalizeShift
import com.shiftiron.app.domain.sessionsLast7Days
import com.shiftiron.app.domain.shiftChoiceLabel
import com.shiftiron.app.domain.todayIso
import com.shiftiron.app.model.Exercise
import com.shiftiron.app.model.GYM_EQUIPMENT
import com.shiftiron.app.model.Session
import com.shiftiron.app.ui.theme.ShiftColors
import kotlinx.coroutines.delay

private enum class TodayPopup {
    Shift,
    Fuel,
    Intensity,
    Schedule,
}

@Composable
fun TodayScreen(
    state: AppState,
    vm: ShiftIronViewModel,
    onStart: () -> Unit,
    onPlans: () -> Unit,
    onHistory: () -> Unit = {},
) {
    val context = LocalContext.current
    var clock by remember { mutableStateOf(formatClock()) }
    LaunchedEffect(Unit) {
        while (true) {
            clock = formatClock()
            delay(30_000)
        }
    }
    val program = state.activeProgram
    val queuedDay = state.nextDay
    var previewDayId by remember(program?.id, queuedDay?.id) { mutableStateOf(queuedDay?.id) }
    val selectedDay = program?.days?.find { it.id == previewDayId } ?: queuedDay

    val shift = normalizeShift(state.settings.shiftLoad)
    val guidance = intensityGuidance(state.fuelToday, shift)
    val patrolWarn = shift == ShiftMode.VEHICLE_PATROL &&
        selectedDay?.lowerBodyHeavy == true &&
        state.settings.patrolDismissedOn != todayIso()
    val completedSessions = remember(state.sessions) {
        state.sessions
            .filter { it.completed }
            .sortedWith(compareByDescending<Session> { it.date }.thenByDescending { it.startedAt })
    }
    val lastSession = completedSessions.firstOrNull()
    val weekCount = remember(state.sessions) { sessionsLast7Days(state.sessions) }
    var popup by remember { mutableStateOf<TodayPopup?>(null) }
    var demoExercise by remember { mutableStateOf<Exercise?>(null) }
    var missed by remember { mutableStateOf(false) }

    val shiftStepsSubtitle = when (shift) {
        ShiftMode.DAY_OFF -> "~1,500–3,500 steps"
        ShiftMode.CONTROL_CENTER -> "~2,000–4,000 steps"
        ShiftMode.VEHICLE_PATROL -> "~10,000 steps"
        else -> "~5,000 steps"
    }
    val intensityDotColor = when (guidance.intensity) {
        Intensity.Push -> ShiftColors.Cyan
        Intensity.Controlled -> ShiftColors.Steel
        Intensity.Gi -> ShiftColors.Warn
    }

    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header matching preview: eyebrow, bold title, schedule subline, and bordered clock pill
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "MAIN LINE · PAOLI",
                    color = ShiftColors.Cyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.6.sp,
                )
                Text(
                    "ShiftIron",
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = ShiftColors.Ink,
                )
                Text(
                    "GSK 2:30–10:30 · gym window ~11:00 PM",
                    color = ShiftColors.Muted,
                    fontSize = 13.sp,
                )
            }
            Surface(
                color = ShiftColors.Charcoal,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, ShiftColors.Line),
            ) {
                MotionText(
                    text = clock,
                    color = ShiftColors.Steel,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }

        // Signature 2-tile segmented bar: Shift (electric cyan) + ShiftFuel (dark slate)
        Surface(
            color = ShiftColors.Charcoal,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, ShiftColors.Line),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ShiftColors.Cyan)
                        .clickable { popup = TodayPopup.Shift }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = shiftChoiceLabel(shift),
                        color = ShiftColors.OnCyan,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = shiftStepsSubtitle,
                        color = ShiftColors.OnCyan.copy(alpha = 0.78f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                val fuel = state.fuelToday
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.Transparent)
                        .clickable { popup = TodayPopup.Fuel }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = if (fuel != null) "Fuel · ${formatTodayNumber(fuel.caloriesConsumed)} kcal" else "ShiftFuel",
                        color = ShiftColors.Ink,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (fuel != null) {
                            "${fuel.proteinG}g P · ${formatTodayNumber(fuel.stepsToday)} steps"
                        } else {
                            "Tap to sync or log"
                        },
                        color = ShiftColors.Muted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Compact secondary utility pills (Intensity + Schedule)
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                color = ShiftColors.Charcoal,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, ShiftColors.Line),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { popup = TodayPopup.Intensity },
            ) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(intensityDotColor))
                    Text(
                        text = guidance.title,
                        color = ShiftColors.Ink,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Surface(
                color = ShiftColors.Charcoal,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, ShiftColors.Line),
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { popup = TodayPopup.Schedule },
            ) {
                Text(
                    text = "Schedule",
                    color = ShiftColors.Steel,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
                )
            }
        }

        // Tappable Last 7 Days momentum card matching preview
        if (lastSession != null) {
            SectionCard(
                modifier = Modifier
                    .clip(RoundedCornerShape(22.dp))
                    .clickable { onHistory() },
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "LAST 7 DAYS · ",
                                color = ShiftColors.Muted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.1.sp,
                            )
                            Text(
                                "$weekCount",
                                color = ShiftColors.Cyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.1.sp,
                            )
                            Text(
                                if (weekCount == 1) " SESSION" else " SESSIONS",
                                color = ShiftColors.Muted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.1.sp,
                            )
                        }
                        Text(
                            "Last: ${lastSession.dayName} · ${formatShortDate(lastSession.date)}",
                            color = ShiftColors.Ink,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text("›", color = ShiftColors.Muted, fontSize = 22.sp, fontWeight = FontWeight.Normal)
                }
            }
        }

        // UP NEXT hero card with inline 2x2 day picker + inline tap-to-demo exercise list
        SectionCard {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "UP NEXT",
                        color = ShiftColors.Steel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.3.sp,
                    )
                    if (selectedDay != null) {
                        Text(
                            "${selectedDay.exerciseIds.size} exercises · ~45–55m",
                            color = ShiftColors.Muted,
                            fontSize = 12.sp,
                        )
                    }
                }

                if (program != null && selectedDay != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        MotionText(selectedDay.name, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = ShiftColors.Ink)
                        Text("${program.name} · ${selectedDay.focus}", color = ShiftColors.Muted, fontSize = 14.sp)
                    }

                    // 2x2 Day rotation selector pills right inside the card
                    if (program.days.size > 1) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            program.days.chunked(2).forEach { pair ->
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    pair.forEach { dayOption ->
                                        val isSelected = dayOption.id == selectedDay.id
                                        val isQueued = dayOption.id == queuedDay?.id
                                        Surface(
                                            color = if (isSelected) Color(0xFF14323C) else ShiftColors.Obsidian,
                                            shape = RoundedCornerShape(14.dp),
                                            border = BorderStroke(
                                                1.dp,
                                                if (isSelected) ShiftColors.Cyan else ShiftColors.Line,
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(14.dp))
                                                .clickable { previewDayId = dayOption.id },
                                        ) {
                                            Row(
                                                Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Text(
                                                    text = dayOption.name,
                                                    color = if (isSelected) ShiftColors.Ink else ShiftColors.Muted,
                                                    fontSize = 13.sp,
                                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                if (isQueued) {
                                                    Box(
                                                        modifier = Modifier
                                                            .padding(start = 6.dp)
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .background(ShiftColors.Cyan.copy(alpha = 0.16f))
                                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                                    ) {
                                                        Text(
                                                            "Next",
                                                            color = ShiftColors.Cyan,
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    Text(
                        "${if (selectedDay.lowerBodyHeavy) "Heavy lower" else "Upper or lighter"} · ${shiftChoiceLabel(shift)} · Tap any exercise for demo",
                        color = ShiftColors.Muted,
                        fontSize = 12.sp,
                    )

                    AnimatedVisibility(
                        visible = patrolWarn,
                        enter = fadeIn(tween(Motion.Status)),
                        exit = fadeOut(tween(Motion.Fade)),
                    ) {
                        Surface(
                            color = ShiftColors.Warn.copy(alpha = 0.10f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, ShiftColors.Warn.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "Vehicle patrol already put ~10,000 steps on the legs. Defer heavy lower tonight, or train it and keep 2 reps in reserve.",
                                    color = ShiftColors.Warn,
                                    fontSize = 13.sp,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TouchButton("Defer tonight", Modifier.weight(1f)) { vm.deferHeavyDay() }
                                    TouchButton("Train it", Modifier.weight(1f), outline = true) { vm.dismissPatrol() }
                                }
                            }
                        }
                    }

                    // Inline tap-to-demo exercise rows matching the preview
                    if (selectedDay.exerciseIds.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            selectedDay.exerciseIds.forEachIndexed { index, id ->
                                val exercise = state.exercise(id)
                                val name = exercise?.name ?: "Missing exercise"
                                val prescription = exercise?.let { "${it.defaultSets}×${it.repRange}" }.orEmpty()
                                Surface(
                                    color = ShiftColors.Obsidian,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, Color(0xFF202833)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable(enabled = exercise != null) {
                                            if (exercise != null) demoExercise = exercise
                                        },
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            "${index + 1}.",
                                            color = ShiftColors.Muted,
                                            fontSize = 13.sp,
                                            modifier = Modifier.padding(end = 8.dp),
                                        )
                                        Text(
                                            name,
                                            color = ShiftColors.Ink,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                                        )
                                        if (prescription.isNotBlank()) {
                                            Text(
                                                prescription,
                                                color = ShiftColors.Muted,
                                                fontSize = 12.sp,
                                                style = TextStyle(fontFeatureSettings = "tnum"),
                                                modifier = Modifier.padding(end = 8.dp),
                                            )
                                        }
                                        if (exercise != null) {
                                            Box(
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .clip(CircleShape)
                                                    .border(1.dp, ShiftColors.Cyan.copy(alpha = 0.7f), CircleShape),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    Icons.Filled.PlayArrow,
                                                    contentDescription = "Demo",
                                                    tint = ShiftColors.Cyan,
                                                    modifier = Modifier.size(13.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(2.dp))

                    val session = state.activeSession
                    if (session != null) {
                        TouchButton("Resume ${session.dayName}", onClick = onStart)
                    } else {
                        val isQueued = selectedDay.id == queuedDay?.id
                        TouchButton(
                            text = if (isQueued) "Start ${selectedDay.name}" else "Start ${selectedDay.name} tonight",
                            onClick = {
                                if (isQueued) {
                                    vm.startSession { started ->
                                        if (started) onStart() else vm.note("Add exercises before starting this day.")
                                    }
                                } else {
                                    vm.startPastSession(todayIso(), selectedDay.id) { started ->
                                        if (started) onStart() else vm.note("Add exercises before starting this day.")
                                    }
                                }
                            },
                            enabled = selectedDay.exerciseIds.isNotEmpty(),
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (program.days.any { it.exerciseIds.isNotEmpty() }) {
                            TouchButton("Log missed day", Modifier.weight(1f), outline = true) { missed = true }
                        }
                        TouchButton("Edit plans", Modifier.weight(1f), outline = true, onClick = onPlans)
                    }
                    if (!patrolWarn && selectedDay.lowerBodyHeavy) {
                        TouchButton("Swap with the next lighter day", outline = true) { vm.deferHeavyDay() }
                    }
                } else {
                    Text("No day queued", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    Text("The active plan is empty or archived. Open Plans and switch one on.", color = ShiftColors.Muted)
                    TouchButton("Open plans", onClick = onPlans)
                }
            }
        }
    }

    if (missed && program != null) {
        MissedDaySheet(
            program = program,
            queuedDayId = queuedDay?.id,
            onDismiss = { missed = false },
            onStart = { date, dayId ->
                missed = false
                vm.startPastSession(date, dayId) { started ->
                    if (started) onStart() else vm.note("Add exercises before starting this day.")
                }
            },
        )
    }

    when (popup) {
        TodayPopup.Shift -> ShiftSheet(
            current = shift,
            detail = "Sets the shift for a new session tonight.",
            onShift = { vm.setShiftLoad(it) },
            onDismiss = { popup = null },
        )
        TodayPopup.Fuel -> FuelSheet(
            today = state.fuelToday,
            onSave = { vm.saveFuel(it) },
            onDismiss = { popup = null },
        )
        TodayPopup.Intensity -> IntensitySheet(
            fuel = state.fuelToday,
            shift = shift,
            onDismiss = { popup = null },
        )
        TodayPopup.Schedule -> ScheduleSheet { popup = null }
        null -> Unit
    }

    val selectedDemo = demoExercise
    if (selectedDemo != null) {
        val photo = remember(selectedDemo.customImage) { ImageStore.bitmap(context, selectedDemo.customImage) }
        HowToSheet(
            name = selectedDemo.name,
            equipment = selectedDemo.equipment,
            diagramId = selectedDemo.diagramId,
            muscles = selectedDemo.muscles,
            cues = selectedDemo.cues,
            photo = photo,
            onDismiss = { demoExercise = null },
        )
    }
}

@Composable
private fun ScheduleSheet(onDismiss: () -> Unit) {
    DetailSheet(onDismiss = onDismiss) {
        Text("Targets and schedule", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Text("22–23 · 5'2\" · 230 lb", fontWeight = FontWeight.SemiBold)
        Text(
            "GSK Upper Merion, 2:30 PM–10:30 PM. Friday and Saturday are control center, about 2,000–4,000 steps. Sunday is a 10k patrol. Monday and Tuesday are interior tours, about 5,000 steps. Wednesday and Thursday are days off, mostly seated, about 1,500–3,500 steps.",
            color = ShiftColors.Muted,
        )
        Text(
            "Commute home toward Malvern, PA via Paoli. Lift around 11:00 PM for 45–55 minutes at Main Line Gym. Working sets stay at 1–2 RIR.",
            color = ShiftColors.Muted,
        )
        Text(GYM_EQUIPMENT.joinToString(" · "), color = ShiftColors.Steel)
    }
}

private fun formatTodayNumber(value: Int): String = java.text.NumberFormat.getIntegerInstance().format(value)
