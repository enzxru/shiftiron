package com.shiftiron.app.domain

import com.shiftiron.app.model.FuelDay
import com.shiftiron.app.model.FuelTargets
import com.shiftiron.app.model.Program
import com.shiftiron.app.model.ProgramDay
import com.shiftiron.app.model.Session
import com.shiftiron.app.model.SessionExercise
import com.shiftiron.app.model.SetLog
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

fun uid(prefix: String): String = "$prefix-${UUID.randomUUID()}"

fun nowIso(): String = Instant.now().toString()

fun todayIso(date: LocalDate = LocalDate.now()): String = date.toString()

fun formatClock(time: LocalTime = LocalTime.now()): String =
    time.format(DateTimeFormatter.ofPattern("h:mm a", Locale.US))

fun formatShortDate(iso: String): String {
    val date = runCatching { LocalDate.parse(iso.take(10)) }.getOrNull() ?: return iso
    return date.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US))
}

fun formatMinutes(total: Int): String {
    val safe = total.coerceAtLeast(0)
    val minutes = safe / 60
    val seconds = safe % 60
    return "$minutes:${seconds.toString().padStart(2, '0')}"
}

fun formatReminderLabel(time: String): String {
    val match = Regex("^(\\d{2}):(\\d{2})$").matchEntire(time) ?: return time
    val hour = match.groupValues[1].toInt()
    val minute = match.groupValues[2]
    val suffix = if (hour >= 12) "PM" else "AM"
    val clock = when {
        hour == 0 -> 12
        hour > 12 -> hour - 12
        else -> hour
    }
    return "$clock:$minute $suffix"
}

fun normalizeClock(raw: String): String? {
    val match = Regex("^(\\d{1,2}):(\\d{2})$").matchEntire(raw.trim()) ?: return null
    val hour = match.groupValues[1].toInt()
    val minute = match.groupValues[2].toInt()
    if (hour !in 0..23 || minute !in 0..59) return null
    return "%02d:%02d".format(hour, minute)
}

fun <T> moveItem(items: List<T>, from: Int, to: Int): List<T> {
    if (from == to || from !in items.indices || to !in items.indices) return items
    val next = items.toMutableList()
    val item = next.removeAt(from)
    next.add(to, item)
    return next
}

fun <T> swapItem(items: List<T>, left: Int, right: Int): List<T> {
    if (left == right || left !in items.indices || right !in items.indices) return items
    val next = items.toMutableList()
    val hold = next[left]
    next[left] = next[right]
    next[right] = hold
    return next
}

fun dayAt(program: Program?): ProgramDay? {
    if (program == null || program.days.isEmpty()) return null
    val length = program.days.size
    val index = ((program.nextDayIndex % length) + length) % length
    return program.days[index]
}

fun deferHeavy(days: List<ProgramDay>, index: Int): List<ProgramDay> {
    if (days.size < 2) return days
    val length = days.size
    val current = ((index % length) + length) % length
    var target = (current + 1) % length
    for (step in 1 until length) {
        val candidate = (current + step) % length
        if (days[candidate].lowerBodyHeavy.not()) {
            target = candidate
            break
        }
    }
    return swapItem(days, current, target)
}

data class PreviousSet(
    val weight: Double?,
    val reps: Double?,
    val rir: Int?,
    val date: String,
)

fun previousTopSet(
    sessions: List<Session>,
    exerciseId: String,
    excludeSessionId: String? = null,
): PreviousSet? {
    val ordered = sessions
        .filter { it.completed && it.id != excludeSessionId }
        .sortedByDescending { it.startedAt }
    for (session in ordered) {
        val block = session.exercises.find { it.exerciseId == exerciseId } ?: continue
        val done = block.sets.filter { it.completed && (it.reps ?: 0.0) > 0.0 }
        if (done.isEmpty()) continue
        val top = done.reduce { best, set ->
            val weight = set.weight ?: 0.0
            val bestWeight = best.weight ?: 0.0
            when {
                weight > bestWeight -> set
                weight == bestWeight && (set.reps ?: 0.0) > (best.reps ?: 0.0) -> set
                else -> best
            }
        }
        return PreviousSet(top.weight, top.reps, top.rir, session.date)
    }
    return null
}

fun trimNumber(value: Double): String {
    val rounded = (value * 100.0).roundToInt() / 100.0
    return if (rounded == rounded.toLong().toDouble()) {
        rounded.toLong().toString()
    } else {
        rounded.toString()
    }
}

fun formatSetLoad(weight: Double?, reps: Double?, load: String = "weight"): String {
    val repText = if (reps == null) "—" else trimNumber(reps)
    if (weight == null || (load == "bodyweight" && weight == 0.0)) return "BW × $repText"
    return "${trimNumber(weight)} lb × $repText"
}

fun sessionVolume(session: Session): Double {
    return session.exercises.sumOf { exercise ->
        exercise.sets.sumOf { set ->
            if (!set.completed || set.weight == null || set.reps == null) 0.0
            else set.weight * set.reps
        }
    }
}

fun blankSet(id: String = uid("set"), weight: Double? = null): SetLog {
    return SetLog(id = id, weight = weight, reps = null, rir = null, note = "", completed = false)
}

fun shiftLabel(load: String): String {
    return if (load == "patrol") "Patrol · ~10,000 steps" else "Tour · ~5,000 steps"
}

fun reminderCopy(program: Program?, shift: String): Pair<String, String> {
    val day = dayAt(program)
    if (day == null) {
        return "ShiftIron" to "No workout is queued. Open Plans and choose a program."
    }
    val steps = if (shift == "patrol") {
        "Vehicle patrol day, about 10,000 steps."
    } else {
        "Interior tour day, about 5,000 steps."
    }
    val caution = if (day.lowerBodyHeavy && shift == "patrol") {
        " Heavy lower day after patrol — defer it if your legs are cooked."
    } else {
        ""
    }
    return "Tonight: ${day.name}" to
        "${day.focus}. $steps$caution Leave 1–2 reps in reserve. Main Line Gym, Paoli."
}

fun reminderDue(time: String, now: LocalTime = LocalTime.now(), windowMinutes: Long = 180): Boolean {
    val clock = normalizeClock(time) ?: return false
    val parts = clock.split(":")
    val target = LocalTime.of(parts[0].toInt(), parts[1].toInt())
    val delta = java.time.Duration.between(target, now).toMinutes()
    return delta in 0..windowMinutes
}

enum class Intensity {
    Push,
    Controlled,
    Gi,
}

data class IntensityGuidance(
    val intensity: Intensity,
    val title: String,
    val body: String,
    val trimAccessory: Boolean,
)

fun intensityGuidance(fuel: FuelDay): IntensityGuidance {
    val lowCarb = fuel.carbsG < SOLID_CARBS
    val lowProtein = fuel.proteinG < SOLID_PROTEIN
    val lowCalorie = fuel.caloriesConsumed < FUELED_CALORIES
    val highSteps = fuel.stepsToday >= STEP_LIMIT
    val fatHigh = fuel.fatG > FuelTargets.FAT
    val shortFuel = lowCarb || lowProtein || lowCalorie || highSteps
    val cap = fuel.fatHardCapG.takeIf { it > 0 } ?: FuelTargets.FAT_GUARDRAIL
    if (fatHigh) {
        val fatWhere = when {
            fuel.fatG > cap -> "over the $cap g cap"
            fuel.fatG == cap -> "at the $cap g cap"
            else -> "approaching the $cap g cap"
        }
        val volume = if (shortFuel) {
            " Stay at 2 RIR and drop one accessory set as well. ${volumeBecause(lowCarb, lowProtein, lowCalorie, highSteps)}"
        } else {
            ""
        }
        return IntensityGuidance(
            intensity = Intensity.Gi,
            title = "GI-Friendly Pace",
            body = "Fat is ${fuel.fatG} g, over the ${FuelTargets.FAT} g target and $fatWhere. Take longer rest on the squat rack, leg press, and belt squat.$volume",
            trimAccessory = shortFuel,
        )
    }
    if (shortFuel) {
        return IntensityGuidance(
            intensity = Intensity.Controlled,
            title = "Controlled Volume",
            body = "Stay at 2 RIR. A new session drops one set on accessory work, anything programmed for 2 sets or fewer. ${volumeBecause(lowCarb, lowProtein, lowCalorie, highSteps)}",
            trimAccessory = true,
        )
    }
    return IntensityGuidance(
        intensity = Intensity.Push,
        title = "Push Progression",
        body = "Protein is at least $SOLID_PROTEIN g, carbs at least $SOLID_CARBS g, calories at least $FUELED_CALORIES, steps under $STEP_LIMIT, and fat at or under ${FuelTargets.FAT_GUARDRAIL} g. Working sets at 1–2 RIR. Add a little load or a rep when the top set is clean.",
        trimAccessory = false,
    )
}

fun longerRestLift(name: String, equipment: String): Boolean {
    val text = "$name $equipment".lowercase()
    return "belt squat" in text || "leg press" in text || "squat rack" in text
}

fun restSecondsFor(name: String, equipment: String, base: Int, fuel: FuelDay?): Int {
    val guidance = fuel?.let(::intensityGuidance) ?: return base
    if (guidance.intensity != Intensity.Gi || !longerRestLift(name, equipment)) return base
    return maxOf(base, GI_REST_SECONDS)
}

private fun volumeBecause(lowCarb: Boolean, lowProtein: Boolean, lowCalorie: Boolean, highSteps: Boolean): String {
    val reasons = buildList {
        if (lowCalorie) add("calories are under $FUELED_CALORIES")
        if (lowCarb) add("carbs are under $SOLID_CARBS g")
        if (lowProtein) add("protein is under $SOLID_PROTEIN g")
        if (highSteps) add("steps are $STEP_LIMIT or more")
    }
    if (reasons.isEmpty()) return ""
    val sentence = reasons.joinToString(", ")
    return sentence.replaceFirstChar { it.uppercase() } + "."
}

private const val SOLID_PROTEIN = 100
private const val SOLID_CARBS = 160
private const val FUELED_CALORIES = 1500
private const val STEP_LIMIT = 8500
private const val GI_REST_SECONDS = 180

fun mapBlock(
    exercises: List<SessionExercise>,
    exerciseId: String,
    recipe: (SessionExercise) -> SessionExercise,
): List<SessionExercise> {
    return exercises.map { if (it.exerciseId == exerciseId) recipe(it) else it }
}
