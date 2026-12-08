package com.shiftiron.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.shiftiron.app.model.FuelTargets
import com.shiftiron.app.ui.theme.ShiftColors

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
fun SectionCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = ShiftColors.Charcoal,
        shape = RoundedCornerShape(20.dp),
        content = content,
    )
}

@Composable
fun ShiftFuelCard() {
    SectionCard {
        Column(Modifier.padding(16.dp)) {
            Row {
                Text(
                    "SHIFTFUEL",
                    color = ShiftColors.Steel,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text("${FuelTargets.KCAL} kcal ceiling")
            }
            Row(Modifier.padding(top = 12.dp)) {
                Macro("Protein", "${FuelTargets.PROTEIN} g", Modifier.weight(1f))
                Macro("Carbs", "${FuelTargets.CARBS} g", Modifier.weight(1f).padding(horizontal = 6.dp))
                Macro("Fat", "${FuelTargets.FAT} g", Modifier.weight(1f))
            }
            Row(Modifier.padding(top = 12.dp)) {
                Text("FAT TARGET", color = ShiftColors.Muted, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
                Text("Hard stop ${FuelTargets.FAT_GUARDRAIL} g", color = ShiftColors.Warn, style = MaterialTheme.typography.labelSmall)
            }
            LinearProgressIndicator(
                progress = { FuelTargets.FAT / FuelTargets.FAT_GUARDRAIL.toFloat() },
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                color = ShiftColors.Cyan,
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
            Text(
                "These are your daily limits, stored on this phone. ShiftIron does not track meals.",
                color = ShiftColors.Muted,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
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
