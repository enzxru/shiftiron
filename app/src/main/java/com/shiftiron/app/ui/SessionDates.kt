package com.shiftiron.app.ui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiftiron.app.domain.ShiftMode
import com.shiftiron.app.domain.formatShortDate
import com.shiftiron.app.domain.normalizeShift
import com.shiftiron.app.domain.shiftLabel
import com.shiftiron.app.model.Program
import com.shiftiron.app.ui.theme.ShiftColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionDateDialog(
    initial: LocalDate,
    onDismiss: () -> Unit,
    onDate: (LocalDate) -> Unit,
) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                return !utcDate(utcTimeMillis).isAfter(LocalDate.now())
            }

            override fun isSelectableYear(year: Int): Boolean = year <= LocalDate.now().year
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = state.selectedDateMillis ?: return@TextButton
                    onDate(utcDate(millis))
                },
            ) { Text("Use this date") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    ) {
        DatePicker(state = state)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MissedDaySheet(
    program: Program,
    queuedDayId: String?,
    onDismiss: () -> Unit,
    onStart: (date: String, dayId: String) -> Unit,
) {
    var date by remember { mutableStateOf(LocalDate.now().minusDays(1)) }
    var dayId by remember { mutableStateOf(queuedDayId ?: program.days.firstOrNull { it.exerciseIds.isNotEmpty() }?.id) }
    var picking by remember { mutableStateOf(false) }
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
            Text("Log a missed day", fontSize = 22.sp)
            Text(
                "Starts that plan day on the date you pick. Sessions already in the log stay as they are.",
                color = ShiftColors.Muted,
            )
            MotionText(formatShortDate(date.toString()), fontSize = 20.sp)
            TouchButton("Change date", outline = true) { picking = true }
            program.days.forEach { day ->
                val queued = day.id == queuedDayId
                val detail = when {
                    day.exerciseIds.isEmpty() -> "No exercises"
                    queued -> "Queued next · ${day.focus}"
                    else -> day.focus
                }
                DayChoice(
                    name = day.name,
                    detail = detail,
                    selected = day.id == dayId,
                    enabled = day.exerciseIds.isNotEmpty(),
                    onClick = { dayId = day.id },
                )
            }
            TouchButton(
                "Start this day",
                enabled = dayId != null,
            ) {
                val chosen = dayId ?: return@TouchButton
                onStart(date.toString(), chosen)
            }
        }
        }
    }
    if (picking) {
        SessionDateDialog(
            initial = date,
            onDismiss = { picking = false },
            onDate = {
                date = it
                picking = false
            },
        )
    }
}

@Composable
private fun DayChoice(
    name: String,
    detail: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val label = @Composable {
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Text(name)
            Text(detail, fontSize = 13.sp, color = if (selected) ShiftColors.OnCyan else ShiftColors.Steel)
        }
    }
    val modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).tapScale(enabled, interaction)
    if (selected) {
        Button(onClick = onClick, enabled = enabled, modifier = modifier, interactionSource = interaction, content = { label() })
    } else {
        OutlinedButton(onClick = onClick, enabled = enabled, modifier = modifier, interactionSource = interaction, content = { label() })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShiftSheet(
    current: String,
    detail: String,
    onShift: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    DetailSheet(onDismiss = onDismiss) {
        Text("Shift", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Text(detail, color = ShiftColors.Muted)
        Text(shiftLabel(current), color = ShiftColors.Steel)
        SessionShiftChoices(current, onShift)
    }
}

@Composable
fun SessionShiftChoices(current: String, onShift: (String) -> Unit) {
    val selected = normalizeShift(current)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ShiftChoice("Day Off", ShiftMode.DAY_OFF, selected, Modifier.weight(1f), onShift)
            ShiftChoice("Control Center", ShiftMode.CONTROL_CENTER, selected, Modifier.weight(1f), onShift)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ShiftChoice("5k Tour", ShiftMode.INTERIOR_TOUR, selected, Modifier.weight(1f), onShift)
            ShiftChoice("10k Patrol", ShiftMode.VEHICLE_PATROL, selected, Modifier.weight(1f), onShift)
        }
    }
}

@Composable
private fun ShiftChoice(
    label: String,
    value: String,
    selected: String,
    modifier: Modifier,
    onShift: (String) -> Unit,
) {
    PressChip(
        label = label,
        selected = selected == value,
        onClick = { onShift(value) },
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
    )
}

private fun utcDate(utcTimeMillis: Long): LocalDate {
    return Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate()
}
