package com.shiftiron.app.data

import com.shiftiron.app.model.Exercise
import com.shiftiron.app.model.MUSCLES
import com.shiftiron.app.model.Program
import com.shiftiron.app.model.ProgramDay
import com.shiftiron.app.model.Session
import com.shiftiron.app.model.SessionExercise
import com.shiftiron.app.model.SetLog
import com.shiftiron.app.model.Settings
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

object JsonCodec {
    fun stringList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            List(array.length()) { index -> array.optString(index) }.filter { it.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun days(raw: String?): List<ProgramDay> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            List(array.length()) { index -> day(array.getJSONObject(index)) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun daysJson(days: List<ProgramDay>): String {
        val array = JSONArray()
        days.forEach { array.put(dayJson(it)) }
        return array.toString()
    }

    fun sessionExercises(raw: String?): List<SessionExercise> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            List(array.length()) { index -> sessionExercise(array.getJSONObject(index)) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun sessionExercisesJson(exercises: List<SessionExercise>): String {
        val array = JSONArray()
        exercises.forEach { array.put(sessionExerciseJson(it)) }
        return array.toString()
    }

    fun exportBackup(
        exercises: List<Exercise>,
        programs: List<Program>,
        sessions: List<Session>,
        settings: Settings,
        exportedAt: String,
        imageData: (Exercise) -> String?,
    ): String {
        val root = JSONObject()
        root.put("version", 1)
        root.put("app", "shiftiron")
        root.put("exportedAt", exportedAt)
        root.put("exercises", JSONArray().apply {
            exercises.forEach { put(exerciseJson(it, imageData(it))) }
        })
        root.put("programs", JSONArray().apply { programs.forEach { put(programJson(it)) } })
        root.put("sessions", JSONArray().apply { sessions.forEach { put(sessionJson(it)) } })
        root.put("settings", settingsJson(settings))
        return root.toString(2)
    }

    fun parseBackup(raw: String): SnapshotDraft {
        if (raw.length > 12_000_000) error("That file is too large to import.")
        val record = try {
            JSONObject(raw)
        } catch (_: Exception) {
            error("That file is not a ShiftIron backup.")
        }
        if (record.optString("app") != "shiftiron" || record.optInt("version") != 1) {
            error("This backup is not a ShiftIron v1 file.")
        }
        val exercises = arrayOf(record, "exercises").map { exercise(it as JSONObject) }
        val programs = arrayOf(record, "programs").map { program(it as JSONObject) }
        val sessions = arrayOf(record, "sessions").map { session(it as JSONObject) }
        val settings = settings(record.optJSONObject("settings"))
        val exerciseIds = exercises.map { it.id }.toSet()
        val cleanedPrograms = programs.map { item ->
            item.copy(
                days = item.days.map { day ->
                    day.copy(exerciseIds = day.exerciseIds.filter { exerciseIds.contains(it) })
                },
            )
        }
        val active = when {
            settings.activeProgramId != null &&
                cleanedPrograms.any { it.id == settings.activeProgramId } -> settings.activeProgramId
            else -> cleanedPrograms.firstOrNull { !it.archived }?.id
        }
        val activeSession = when {
            settings.activeSessionId != null &&
                sessions.any { it.id == settings.activeSessionId } -> settings.activeSessionId
            else -> null
        }
        return SnapshotDraft(
            exercises = exercises,
            programs = cleanedPrograms,
            sessions = sessions,
            settings = settings.copy(activeProgramId = active, activeSessionId = activeSession),
            exportedAt = record.optString("exportedAt"),
        )
    }

    private fun arrayOf(record: JSONObject, label: String): List<Any> {
        val value = record.opt(label)
        if (value !is JSONArray) error("Backup is missing $label.")
        return List(value.length()) { index ->
            value.opt(index) ?: error("A $label entry is unreadable.")
        }
    }

    private fun exercise(record: JSONObject): Exercise {
        return Exercise(
            id = id(record, "exercise"),
            name = text(record, "name", "Exercise").take(80).ifBlank { "Exercise" },
            equipment = text(record, "equipment").take(80),
            muscles = muscles(record.optJSONArray("muscles")),
            cues = strings(record.optJSONArray("cues"), 12),
            diagramId = text(record, "diagramId", "generic").take(80).ifBlank { "generic" },
            notes = text(record, "notes").take(2000),
            customImage = image(record.opt("customImage")),
            defaultSets = integer(record.opt("defaultSets"), 3, 1, 8),
            repRange = text(record, "repRange", "8–10").take(20).ifBlank { "8–10" },
            restSeconds = integer(record.opt("restSeconds"), 90, 15, 600),
            load = if (record.optString("load") == "bodyweight") "bodyweight" else "weight",
            seeded = record.optBoolean("seeded", false),
        )
    }

    private fun day(record: JSONObject): ProgramDay {
        return ProgramDay(
            id = id(record, "day"),
            name = text(record, "name", "Day").take(80).ifBlank { "Day" },
            focus = text(record, "focus").take(160),
            lowerBodyHeavy = record.optBoolean("lowerBodyHeavy", false),
            exerciseIds = strings(record.optJSONArray("exerciseIds"), 30),
        )
    }

    private fun program(record: JSONObject): Program {
        val daysValue = record.optJSONArray("days") ?: JSONArray()
        return Program(
            id = id(record, "program"),
            name = text(record, "name", "Program").take(80).ifBlank { "Program" },
            description = text(record, "description").take(2000),
            archived = record.optBoolean("archived", false),
            createdAt = text(record, "createdAt"),
            nextDayIndex = integer(record.opt("nextDayIndex"), 0, 0, 999),
            days = List(daysValue.length()) { index -> day(daysValue.getJSONObject(index)) },
        )
    }

    private fun setLog(record: JSONObject): SetLog {
        val rir = number(record.opt("rir"))
        return SetLog(
            id = id(record, "set"),
            weight = number(record.opt("weight")),
            reps = number(record.opt("reps")),
            rir = rir?.roundToInt()?.coerceIn(0, 10),
            note = text(record, "note").take(280),
            completed = record.optBoolean("completed", false),
        )
    }

    private fun sessionExercise(record: JSONObject): SessionExercise {
        val sets = record.optJSONArray("sets") ?: JSONArray()
        return SessionExercise(
            exerciseId = id(record, "logged exercise", "exerciseId"),
            name = text(record, "name", "Exercise").take(80).ifBlank { "Exercise" },
            note = text(record, "note").take(2000),
            sets = List(sets.length()) { index -> setLog(sets.getJSONObject(index)) },
        )
    }

    private fun session(record: JSONObject): Session {
        val exercises = record.optJSONArray("exercises") ?: JSONArray()
        val finished = record.opt("finishedAt")
        return Session(
            id = id(record, "session"),
            programId = text(record, "programId"),
            programName = text(record, "programName", "Program"),
            dayId = text(record, "dayId"),
            dayName = text(record, "dayName", "Day"),
            date = text(record, "date", "1970-01-01").take(10),
            shiftLoad = com.shiftiron.app.domain.normalizeShift(record.optString("shiftLoad")),
            startedAt = text(record, "startedAt"),
            finishedAt = if (finished == null || finished == JSONObject.NULL) null else finished.toString().take(40),
            completed = record.optBoolean("completed", false),
            exercises = List(exercises.length()) { index ->
                sessionExercise(exercises.getJSONObject(index))
            },
        )
    }

    private fun settings(record: JSONObject?): Settings {
        val source = record ?: JSONObject()
        val time = text(source, "reminderTime", "22:15")
        val clock = if (Regex("^\\d{2}:\\d{2}$").matches(time)) time else "22:15"
        return Settings(
            activeProgramId = source.optString("activeProgramId").takeIf { it.isNotBlank() },
            shiftLoad = com.shiftiron.app.domain.normalizeShift(source.optString("shiftLoad")),
            shiftSource = text(source, "shiftSource").take(20),
            shiftSetOn = text(source, "shiftSetOn").take(10),
            reminderEnabled = source.optBoolean("reminderEnabled", false),
            reminderTime = clock,
            restSeconds = integer(source.opt("restSeconds"), 90, 15, 600),
            patrolDismissedOn = text(source, "patrolDismissedOn").take(40),
            activeSessionId = source.optString("activeSessionId").takeIf { it.isNotBlank() },
            lastReminderOn = text(source, "lastReminderOn").take(40),
        )
    }

    private fun exerciseJson(exercise: Exercise, image: String?): JSONObject {
        return JSONObject()
            .put("id", exercise.id)
            .put("name", exercise.name)
            .put("equipment", exercise.equipment)
            .put("muscles", JSONArray(exercise.muscles))
            .put("cues", JSONArray(exercise.cues))
            .put("diagramId", exercise.diagramId)
            .put("notes", exercise.notes)
            .put("customImage", image ?: JSONObject.NULL)
            .put("defaultSets", exercise.defaultSets)
            .put("repRange", exercise.repRange)
            .put("restSeconds", exercise.restSeconds)
            .put("load", exercise.load)
            .put("seeded", exercise.seeded)
    }

    private fun dayJson(day: ProgramDay): JSONObject {
        return JSONObject()
            .put("id", day.id)
            .put("name", day.name)
            .put("focus", day.focus)
            .put("lowerBodyHeavy", day.lowerBodyHeavy)
            .put("exerciseIds", JSONArray(day.exerciseIds))
    }

    private fun programJson(program: Program): JSONObject {
        return JSONObject()
            .put("id", program.id)
            .put("name", program.name)
            .put("description", program.description)
            .put("archived", program.archived)
            .put("createdAt", program.createdAt)
            .put("nextDayIndex", program.nextDayIndex)
            .put("days", JSONArray().apply { program.days.forEach { put(dayJson(it)) } })
    }

    private fun setJson(set: SetLog): JSONObject {
        return JSONObject()
            .put("id", set.id)
            .put("weight", set.weight ?: JSONObject.NULL)
            .put("reps", set.reps ?: JSONObject.NULL)
            .put("rir", set.rir ?: JSONObject.NULL)
            .put("note", set.note)
            .put("completed", set.completed)
    }

    private fun sessionExerciseJson(exercise: SessionExercise): JSONObject {
        return JSONObject()
            .put("exerciseId", exercise.exerciseId)
            .put("name", exercise.name)
            .put("note", exercise.note)
            .put("sets", JSONArray().apply { exercise.sets.forEach { put(setJson(it)) } })
    }

    private fun sessionJson(session: Session): JSONObject {
        return JSONObject()
            .put("id", session.id)
            .put("programId", session.programId)
            .put("programName", session.programName)
            .put("dayId", session.dayId)
            .put("dayName", session.dayName)
            .put("date", session.date)
            .put("shiftLoad", session.shiftLoad)
            .put("startedAt", session.startedAt)
            .put("finishedAt", session.finishedAt ?: JSONObject.NULL)
            .put("completed", session.completed)
            .put("exercises", JSONArray().apply {
                session.exercises.forEach { put(sessionExerciseJson(it)) }
            })
    }

    private fun settingsJson(settings: Settings): JSONObject {
        return JSONObject()
            .put("activeProgramId", settings.activeProgramId ?: JSONObject.NULL)
            .put("shiftLoad", settings.shiftLoad)
            .put("shiftSource", settings.shiftSource)
            .put("shiftSetOn", settings.shiftSetOn)
            .put("reminderEnabled", settings.reminderEnabled)
            .put("reminderTime", settings.reminderTime)
            .put("restSeconds", settings.restSeconds)
            .put("patrolDismissedOn", settings.patrolDismissedOn)
            .put("activeSessionId", settings.activeSessionId ?: JSONObject.NULL)
            .put("lastReminderOn", settings.lastReminderOn)
    }

    private fun id(record: JSONObject, label: String, key: String = "id"): String {
        val value = record.optString(key)
        if (value.isBlank() || value.length > 80) error("A $label is missing an id.")
        return value
    }

    private fun text(record: JSONObject, key: String, fallback: String = ""): String {
        if (!record.has(key) || record.isNull(key)) return fallback
        val value = record.opt(key)
        return if (value is String) value.take(4000) else fallback
    }

    private fun number(value: Any?): Double? {
        if (value == null || value == JSONObject.NULL) return null
        val number = when (value) {
            is Number -> value.toDouble()
            is String -> value.toDoubleOrNull()
            else -> null
        } ?: return null
        if (!number.isFinite()) return null
        return (number * 100.0).roundToInt() / 100.0
    }

    private fun integer(value: Any?, fallback: Int, min: Int, max: Int): Int {
        val number = number(value) ?: return fallback
        return number.roundToInt().coerceIn(min, max)
    }

    private fun muscles(value: JSONArray?): List<String> {
        if (value == null) return emptyList()
        val known = MUSCLES.toSet()
        return List(value.length()) { index -> value.optString(index) }.filter { known.contains(it) }
    }

    private fun strings(value: JSONArray?, max: Int): List<String> {
        if (value == null) return emptyList()
        return List(value.length()) { index -> value.optString(index) }
            .filter { it.isNotBlank() }
            .take(max)
            .map { it.take(280) }
    }

    private fun image(value: Any?): String? {
        if (value == null || value == JSONObject.NULL || value == "") return null
        val text = value as? String ?: return null
        val ok = Regex("^data:image/(png|jpeg|jpg|webp|gif);base64,", RegexOption.IGNORE_CASE)
            .containsMatchIn(text) && text.length < 1_500_000
        return if (ok) text else null
    }
}

data class SnapshotDraft(
    val exercises: List<Exercise>,
    val programs: List<Program>,
    val sessions: List<Session>,
    val settings: Settings,
    val exportedAt: String,
)
