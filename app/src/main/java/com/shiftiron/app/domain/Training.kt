package com.shiftiron.app.domain

import com.shiftiron.app.model.FuelDay
import com.shiftiron.app.model.FuelTargets
import com.shiftiron.app.model.Program
import com.shiftiron.app.model.ProgramDay
import com.shiftiron.app.model.Session
import com.shiftiron.app.model.SessionExercise
import com.shiftiron.app.model.SetLog
import com.shiftiron.app.model.Settings
import java.time.DayOfWeek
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

/** A log date of today or earlier, or null when the text is not a usable date. */
fun parseSessionDate(raw: String, today: LocalDate = LocalDate.now()): String? {
    val date = runCatching { LocalDate.parse(raw.trim().take(10)) }.getOrNull() ?: return null
    if (date.isAfter(today)) return null
    return date.toString()
}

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
        .sortedWith(compareByDescending<Session> { it.date }.thenByDescending { it.startedAt })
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

object ShiftMode {
    const val DAY_OFF = "DAY_OFF"
    const val CONTROL_CENTER = "CONTROL_CENTER"
    const val INTERIOR_TOUR = "INTERIOR_TOUR"
    const val VEHICLE_PATROL = "VEHICLE_PATROL"
}

object ShiftSource {
    const val MANUAL = "manual"
    const val BROADCAST = "broadcast"
    const val INFERRED = "inferred"
}

fun normalizeShift(raw: String?): String = when (raw?.trim()?.uppercase()) {
    ShiftMode.DAY_OFF -> ShiftMode.DAY_OFF
    ShiftMode.CONTROL_CENTER -> ShiftMode.CONTROL_CENTER
    ShiftMode.VEHICLE_PATROL, "PATROL" -> ShiftMode.VEHICLE_PATROL
    ShiftMode.INTERIOR_TOUR, "TOUR" -> ShiftMode.INTERIOR_TOUR
    else -> ShiftMode.INTERIOR_TOUR
}

fun parseShiftType(raw: String?): String? = when (raw?.trim()?.uppercase()) {
    ShiftMode.DAY_OFF -> ShiftMode.DAY_OFF
    ShiftMode.CONTROL_CENTER -> ShiftMode.CONTROL_CENTER
    ShiftMode.INTERIOR_TOUR -> ShiftMode.INTERIOR_TOUR
    ShiftMode.VEHICLE_PATROL -> ShiftMode.VEHICLE_PATROL
    else -> null
}

/** Weekday profile used until ShiftFuel sends `shift_type` for this date. */
fun scheduledShift(date: LocalDate): String = when (date.dayOfWeek) {
    DayOfWeek.FRIDAY, DayOfWeek.SATURDAY -> ShiftMode.CONTROL_CENTER
    DayOfWeek.SUNDAY -> ShiftMode.VEHICLE_PATROL
    DayOfWeek.MONDAY, DayOfWeek.TUESDAY -> ShiftMode.INTERIOR_TOUR
    else -> ShiftMode.DAY_OFF
}

/**
 * A chip tapped today wins. Today's `shift_type` broadcast is next.
 * Anything else uses the weekday schedule.
 */
fun resolveTodayShift(settings: Settings, today: LocalDate, explicitShift: String?): Settings {
    val todayKey = today.toString()
    if (settings.shiftSource == ShiftSource.MANUAL && settings.shiftSetOn == todayKey) return settings
    val broadcast = parseShiftType(explicitShift)
    if (broadcast != null) {
        return settings.copy(
            shiftLoad = broadcast,
            shiftSource = ShiftSource.BROADCAST,
            shiftSetOn = todayKey,
        )
    }
    if (settings.shiftSource == ShiftSource.BROADCAST && settings.shiftSetOn == todayKey) return settings
    val scheduled = scheduledShift(today)
    if (
        settings.shiftLoad == scheduled &&
        settings.shiftSource == ShiftSource.INFERRED &&
        settings.shiftSetOn == todayKey
    ) {
        return settings
    }
    return settings.copy(
        shiftLoad = scheduled,
        shiftSource = ShiftSource.INFERRED,
        shiftSetOn = todayKey,
    )
}

fun shiftLabel(load: String): String = when (normalizeShift(load)) {
    ShiftMode.DAY_OFF -> "Day off · ~1,500–3,500 steps"
    ShiftMode.CONTROL_CENTER -> "Control center · ~2,000–4,000 steps"
    ShiftMode.VEHICLE_PATROL -> "Patrol · ~10,000 steps"
    else -> "Interior tour · ~5,000 steps"
}

fun shiftChoiceLabel(load: String): String = when (normalizeShift(load)) {
    ShiftMode.DAY_OFF -> "Day Off"
    ShiftMode.CONTROL_CENTER -> "Control Center"
    ShiftMode.VEHICLE_PATROL -> "10k Patrol"
    else -> "5k Tour"
}

fun reminderCopy(program: Program?, shift: String): Pair<String, String> {
    val day = dayAt(program)
    if (day == null) {
        return "ShiftIron" to "No workout is queued. Open Plans and choose a program."
    }
    val mode = normalizeShift(shift)
    val steps = when (mode) {
        ShiftMode.DAY_OFF -> "Day off, Wednesday or Thursday, mostly seated, about 1,500–3,500 steps."
        ShiftMode.CONTROL_CENTER -> "Control center, Friday or Saturday, about 2,000–4,000 steps."
        ShiftMode.VEHICLE_PATROL -> "Vehicle patrol, Sunday, about 10,000 steps."
        else -> "Interior tour, Monday or Tuesday, about 5,000 steps."
    }
    val caution = when {
        mode == ShiftMode.VEHICLE_PATROL && day.lowerBodyHeavy ->
            " Heavy lower day after patrol — defer it if your legs are cooked."
        mode == ShiftMode.DAY_OFF ->
            " Add 5 minutes of hip and thoracic mobility before heavy lower-body or pressing."
        mode == ShiftMode.CONTROL_CENTER && day.lowerBodyHeavy ->
            " Warm up hip flexors and hamstrings before squats, leg press, belt squat, or GHD."
        else -> ""
    }
    val reserve = if (mode == ShiftMode.VEHICLE_PATROL) "Stay at 2 reps in reserve." else "Leave 1–2 reps in reserve."
    return "Tonight: ${day.name}" to "${day.focus}. $steps$caution $reserve Main Line Gym, Paoli."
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

fun intensityGuidance(fuel: FuelDay?, shift: String): IntensityGuidance {
    val mode = normalizeShift(shift)
    val profile = shiftProfile(mode)
    val cap = fuel?.fatHardCapG?.takeIf { it > 0 } ?: FuelTargets.FAT_GUARDRAIL
    val fat = fuel?.fatG
    val fatHigh = fat != null && fat >= cap - 5
    val lowCarb = fuel != null && fuel.carbsG < SOLID_CARBS
    val lowCalorie = fuel != null && fuel.caloriesConsumed < FUELED_CALORIES
    val lowProtein = fuel != null && fuel.proteinG < SOLID_PROTEIN && mode == ShiftMode.INTERIOR_TOUR
    val nudge = macroNudge(lowCarb, lowCalorie, lowProtein)
    if (fatHigh) {
        val where = when {
            fat > cap -> "over the $cap g cap"
            fat == cap -> "at the $cap g cap"
            else -> "near the $cap g cap"
        }
        val extra = buildString {
            if (profile.trimAccessory) append(" Patrol still stays at 2 RIR and drops one accessory set.")
            if (nudge.isNotEmpty()) append(" $nudge")
        }
        return IntensityGuidance(
            intensity = Intensity.Gi,
            title = "GI-Friendly Pace",
            body = "Fat is $fat g, $where. Take longer rest on the squat rack, leg press, and belt squat. This pace holds on every shift.$extra ${profile.body}",
            trimAccessory = profile.trimAccessory,
        )
    }
    if (nudge.isNotEmpty()) {
        return profile.copy(
            intensity = Intensity.Controlled,
            body = "${profile.body} $nudge",
        )
    }
    return profile
}

fun warmupNote(shift: String, name: String, equipment: String): String? {
    val mode = normalizeShift(shift)
    return when (mode) {
        ShiftMode.DAY_OFF -> if (rampUpLift(name, equipment)) "5-minute hip and thoracic mobility, then a ramp-up, before this." else null
        ShiftMode.CONTROL_CENTER -> if (hipWarmupLift(name, equipment)) "Hip-flexor and hamstring warm-up before this." else null
        else -> null
    }
}

fun longerRestLift(name: String, equipment: String): Boolean {
    val text = "$name $equipment".lowercase()
    return "belt squat" in text || "leg press" in text || "squat rack" in text
}

fun hipWarmupLift(name: String, equipment: String): Boolean {
    val text = "$name $equipment".lowercase()
    return "squat" in text || "leg press" in text || "ghd" in text || "glute-ham" in text
}

fun rampUpLift(name: String, equipment: String): Boolean {
    val text = "$name $equipment".lowercase()
    if ("pressdown" in text || "lateral" in text) return false
    return hipWarmupLift(name, equipment) || "bench" in text || "deadlift" in text || "rdl" in text || "shoulder press" in text || "incline" in text
}

fun restSecondsFor(name: String, equipment: String, base: Int, fuel: FuelDay?, shift: String): Int {
    val guidance = intensityGuidance(fuel, shift)
    if (guidance.intensity != Intensity.Gi || !longerRestLift(name, equipment)) return base
    return maxOf(base, GI_REST_SECONDS)
}

private fun shiftProfile(mode: String): IntensityGuidance = when (mode) {
    ShiftMode.DAY_OFF -> IntensityGuidance(
        intensity = Intensity.Push,
        title = "High Readiness + Extra Warm-Up",
        body = "Day off, Wednesday or Thursday, mostly seated, about 1,500–3,500 steps. Full working sets at 1–2 RIR. Before heavy lower-body or pressing, do 5 minutes of hip and thoracic mobility and a ramp-up.",
        trimAccessory = false,
    )
    ShiftMode.CONTROL_CENTER -> IntensityGuidance(
        intensity = Intensity.Push,
        title = "Fresh Legs, Stiff Hips",
        body = "Control center, Friday or Saturday, about 2,000–4,000 steps. Working sets at 1–2 RIR. Warm up hip flexors and hamstrings before squats, leg press, belt squat, or RDLs.",
        trimAccessory = false,
    )
    ShiftMode.VEHICLE_PATROL -> IntensityGuidance(
        intensity = Intensity.Controlled,
        title = "Controlled Volume",
        body = "Vehicle patrol, Sunday, about 10,000 steps or more. Stay at 2 RIR. A new session drops one set on accessory work, anything programmed for 2 sets or fewer.",
        trimAccessory = true,
    )
    else -> IntensityGuidance(
        intensity = Intensity.Push,
        title = "Balanced Progression",
        body = "Interior tour, Monday or Tuesday, about 5,000 steps. Working sets at 1–2 RIR. Keep the normal sets when protein and carbs are on track and fat is at or under ${FuelTargets.FAT_GUARDRAIL} g.",
        trimAccessory = false,
    )
}

private fun macroNudge(lowCarb: Boolean, lowCalorie: Boolean, lowProtein: Boolean): String {
    val reasons = buildList {
        if (lowCalorie) add("calories are under $FUELED_CALORIES")
        if (lowCarb) add("carbs are under $SOLID_CARBS g")
        if (lowProtein) add("protein is under $SOLID_PROTEIN g")
    }
    if (reasons.isEmpty()) return ""
    val why = reasons.joinToString(" and ").replaceFirstChar { it.uppercase() }
    return "$why, so stay at 2 RIR."
}

private const val SOLID_PROTEIN = 100
private const val SOLID_CARBS = 160
private const val FUELED_CALORIES = 1500
private const val GI_REST_SECONDS = 180

fun mapBlock(
    exercises: List<SessionExercise>,
    exerciseId: String,
    recipe: (SessionExercise) -> SessionExercise,
): List<SessionExercise> {
    return exercises.map { if (it.exerciseId == exerciseId) recipe(it) else it }
}

fun sessionDurationMinutes(startedAt: String, finishedAt: String?): Int? {
    if (finishedAt.isNullOrBlank()) return null
    val start = runCatching { Instant.parse(startedAt).toEpochMilli() }.getOrNull() ?: return null
    val end = runCatching { Instant.parse(finishedAt).toEpochMilli() }.getOrNull() ?: return null
    if (end < start) return null
    val minutes = ((end - start) / 60_000.0).roundToInt()
    return minutes.takeIf { it in 1..360 }
}

fun sessionsLast7Days(sessions: List<Session>, today: LocalDate = LocalDate.now()): Int {
    val cutoff = today.minusDays(6).toString()
    val todayText = today.toString()
    return sessions.count { it.completed && it.date >= cutoff && it.date <= todayText }
}
