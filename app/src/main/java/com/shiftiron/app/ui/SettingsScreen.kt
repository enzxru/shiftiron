package com.shiftiron.app.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import com.shiftiron.app.domain.formatReminderLabel
import com.shiftiron.app.domain.normalizeClock
import com.shiftiron.app.domain.shiftChoiceLabel
import com.shiftiron.app.domain.todayIso
import com.shiftiron.app.reminder.Notifier
import com.shiftiron.app.reminder.ReminderScheduler
import com.shiftiron.app.ui.theme.ShiftColors
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(state: AppState, vm: ShiftIronViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var custom by remember(state.settings.reminderTime) { mutableStateOf(state.settings.reminderTime) }
    val notificationsOn = NotificationManagerCompat.from(context).areNotificationsEnabled()
    var popup by remember { mutableStateOf<String?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            vm.updateSettings({ it.copy(reminderEnabled = true) }, reschedule = true)
            vm.note("Notifications are on. Send a test before you count on the nudge.")
        } else {
            vm.note("Permission stayed off. You can still log workouts. The reminder will not appear.")
        }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportTo(uri)
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) vm.importFrom(uri)
    }
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(top = 10.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("PHONE", color = ShiftColors.Cyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.4.sp)
        Text("Settings", fontSize = 32.sp, fontWeight = FontWeight.Bold)
        SectionCard {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Rest timer", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "Default rest used when an exercise doesn't set its own, plus a chime and vibration check.",
                    color = ShiftColors.Muted,
                )
                androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(60, 90, 120, 150).forEach { seconds ->
                        TouchButton(
                            "${seconds}s",
                            Modifier.weight(1f),
                            outline = state.settings.restSeconds != seconds,
                        ) { vm.updateSettings({ it.copy(restSeconds = seconds) }, reschedule = false) }
                    }
                }
                TouchButton("Test rest chime", outline = true) {
                    scope.launch { RestAlert.play(context) }
                    vm.note("Played the rest-done chime and vibration.")
                }
            }
        }
        SectionCard {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Workout reminder", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "Names tonight's day in the active routine. AlarmManager fires at the time you pick. WorkManager checks again through the evening if the alarm is delayed.",
                    color = ShiftColors.Muted,
                )
                androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TouchButton(
                        "10:15 PM",
                        Modifier.weight(1f),
                        outline = state.settings.reminderTime != "22:15",
                    ) { vm.updateSettings({ it.copy(reminderTime = "22:15") }, reschedule = true) }
                    TouchButton(
                        "10:45 PM",
                        Modifier.weight(1f),
                        outline = state.settings.reminderTime != "22:45",
                    ) { vm.updateSettings({ it.copy(reminderTime = "22:45") }, reschedule = true) }
                }
                ShiftField(
                    custom,
                    { custom = it },
                    label = { Text("Custom time") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                TouchButton("Save custom time", outline = true) {
                    val clock = normalizeClock(custom)
                    if (clock == null) vm.note("Use a 24-hour time like 22:15.")
                    else vm.updateSettings({ it.copy(reminderTime = clock) }, reschedule = true)
                }
                Text(
                    "Current: ${formatReminderLabel(state.settings.reminderTime)} · ${if (state.settings.reminderEnabled) "on" else "off"} · permission ${if (notificationsOn) "granted" else "off"}",
                    color = ShiftColors.Steel,
                )
                TouchButton(if (notificationsOn) "Notifications allowed" else "Allow notifications") {
                    if (Build.VERSION.SDK_INT >= 33 && !notificationsOn) {
                        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else if (!state.settings.reminderEnabled) {
                        vm.updateSettings({ it.copy(reminderEnabled = true) }, reschedule = true)
                    }
                }
                TouchButton(
                    if (state.settings.reminderEnabled) "Turn reminder off" else "Turn reminder on",
                    outline = true,
                ) {
                    val enable = !state.settings.reminderEnabled
                    if (enable && Build.VERSION.SDK_INT >= 33 && !notificationsOn) {
                        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        vm.updateSettings({ it.copy(reminderEnabled = enable) }, reschedule = true)
                    }
                }
                TouchButton("Send test notification", outline = true) {
                    if (!notificationsOn) {
                        vm.note("Allow notifications first.")
                    } else {
                        scope.launch { Notifier.show(context) }
                    }
                }
                if (!ReminderScheduler.canExact(context)) {
                    Text("Exact alarms are off, so the nudge may land a few minutes late. WorkManager still checks.", color = ShiftColors.Warn)
                    TouchButton("Allow exact alarms", outline = true) {
                        if (Build.VERSION.SDK_INT >= 31) {
                            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                            context.startActivity(intent)
                        }
                    }
                }
                if (state.settings.lastReminderOn == todayIso()) {
                    Text("A reminder already went out today.", color = ShiftColors.Muted)
                }
            }
        }
        SectionCard {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Backup", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "Programs, exercises, logs, and settings live in Room on this phone. Export JSON before you clear app data. Import replaces the on-phone log with that file. History is not tied to the active plan.",
                    color = ShiftColors.Muted,
                )
                TouchButton("Export JSON") {
                    export.launch("shiftiron-${todayIso()}.json")
                }
                TouchButton("Import JSON", outline = true) {
                    import.launch("application/json")
                }
            }
        }
        TouchButton("Shift · ${shiftChoiceLabel(state.settings.shiftLoad)}", outline = true) { popup = "shift" }
        TouchButton(fuelButtonLabel(state.fuelToday), outline = true) { popup = "fuel" }
    }
    if (popup == "shift") {
        ShiftSheet(
            current = state.settings.shiftLoad,
            detail = "Sets the shift for a new session tonight.",
            onShift = { vm.setShiftLoad(it) },
            onDismiss = { popup = null },
        )
    }
    if (popup == "fuel") {
        FuelSheet(
            today = state.fuelToday,
            onSave = { vm.saveFuel(it) },
            onDismiss = { popup = null },
        )
    }
}
