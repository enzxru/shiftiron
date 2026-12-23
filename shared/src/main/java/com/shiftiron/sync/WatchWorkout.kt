package com.shiftiron.sync

import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject

object WearPaths {
    const val WORKOUT = "/shiftiron/workout"
    const val LOG_SET = "/shiftiron/log-set"
    const val REST_ADJUST = "/shiftiron/rest-adjust"
    const val START_SESSION = "/shiftiron/start-session"
    const val FINISH_SESSION = "/shiftiron/finish-session"
    const val REFRESH = "/shiftiron/refresh"
    const val PAYLOAD = "payload"
}

data class WatchSet(
    val id: String,
    val weight: Double?,
    val reps: Double?,
    val completed: Boolean,
)

data class WatchExercise(
    val id: String,
    val name: String,
    val sets: List<WatchSet>,
    val load: String = "weight",
    val repRange: String = "",
    val equipment: String = "",
    val restSeconds: Int = 90,
    val diagramId: String = "",
    val muscles: List<String> = emptyList(),
    val cues: List<String> = emptyList(),
)

data class WatchLog(
    val sessionId: String,
    val exerciseId: String,
    val setId: String,
    val restSeconds: Int,
    val weight: Double? = null,
    val reps: Double? = null,
    val weightOverride: Boolean = false,
    val repsOverride: Boolean = false,
) {
    fun encode(): ByteArray {
        val parts = mutableListOf(
            sessionId,
            exerciseId,
            setId,
            restSeconds.toString(),
        )
        if (weightOverride || repsOverride) {
            parts.add(if (weightOverride) weight?.toString().orEmpty() else KEEP_TOKEN)
            parts.add(if (repsOverride) reps?.toString().orEmpty() else KEEP_TOKEN)
        }
        return parts.joinToString("\t").toByteArray(Charsets.UTF_8)
    }

    companion object {
        private const val KEEP_TOKEN = "~"

        fun decode(bytes: ByteArray): WatchLog? {
            val parts = bytes.toString(Charsets.UTF_8).split('\t')
            if (parts.size != 4 && parts.size != 6) return null
            val rest = parts[3].toIntOrNull() ?: return null
            if (parts[0].isBlank() || parts[1].isBlank() || parts[2].isBlank()) return null
            if (parts.size == 4) {
                return WatchLog(parts[0], parts[1], parts[2], rest)
            }
            val wRaw = parts[4]
            val rRaw = parts[5]
            val weightOverride = wRaw != KEEP_TOKEN
            val repsOverride = rRaw != KEEP_TOKEN
            val weight = if (weightOverride && wRaw.isNotBlank()) wRaw.toDoubleOrNull()?.takeIf { !it.isNaN() } else null
            val reps = if (repsOverride && rRaw.isNotBlank()) rRaw.toDoubleOrNull()?.takeIf { !it.isNaN() } else null
            return WatchLog(
                sessionId = parts[0],
                exerciseId = parts[1],
                setId = parts[2],
                restSeconds = rest,
                weight = weight,
                reps = reps,
                weightOverride = weightOverride,
                repsOverride = repsOverride,
            )
        }
    }
}

data class WatchRestCommand(
    val deltaSeconds: Int = 0,
    val skip: Boolean = false,
) {
    fun encode(): ByteArray {
        val raw = if (skip) "skip" else deltaSeconds.toString()
        return raw.toByteArray(Charsets.UTF_8)
    }

    companion object {
        fun decode(bytes: ByteArray): WatchRestCommand? {
            val raw = bytes.toString(Charsets.UTF_8).trim()
            if (raw.isEmpty()) return null
            if (raw.equals("skip", ignoreCase = true)) return WatchRestCommand(0, skip = true)
            val delta = raw.toIntOrNull() ?: return null
            return WatchRestCommand(deltaSeconds = delta, skip = false)
        }
    }
}

data class WatchFinishCommand(
    val sessionId: String,
) {
    fun encode(): ByteArray = sessionId.toByteArray(Charsets.UTF_8)

    companion object {
        fun decode(bytes: ByteArray): WatchFinishCommand? {
            val id = bytes.toString(Charsets.UTF_8).trim()
            return if (id.isBlank()) null else WatchFinishCommand(id)
        }
    }
}

fun watchSetReadyToLog(weight: Double?, reps: Double?, load: String = "weight"): Boolean {
    if (reps == null || reps <= 0.0) return false
    if (load == "bodyweight") return weight == null || weight >= 0.0
    return weight != null && weight >= 0.0
}

fun formatWatchLoad(weight: Double?, reps: Double?, load: String = "weight"): String? {
    val weightText = weight?.takeIf { it > 0.0 || (load != "bodyweight" && it >= 0.0) }?.let(::trimWatchNumber)
    val repsText = reps?.let(::trimWatchNumber)
    if (load == "bodyweight") {
        val added = weight?.takeIf { it > 0.0 }?.let(::trimWatchNumber)
        return when {
            added != null && repsText != null -> "BW +$added lb × $repsText"
            added != null -> "BW +$added lb"
            repsText != null -> "BW × $repsText"
            else -> "BW"
        }
    }
    if (weightText == null && repsText == null) return null
    return when {
        weightText != null && repsText != null -> "$weightText lb × $repsText"
        weightText != null -> "$weightText lb"
        else -> "$repsText reps"
    }
}

fun trimWatchNumber(value: Double): String {
    val rounded = (value * 100.0).roundToInt() / 100.0
    return if (rounded == rounded.toLong().toDouble()) rounded.toLong().toString() else rounded.toString()
}

data class WatchWorkout(
    val active: Boolean = false,
    val finished: Boolean = false,
    val sessionId: String = "",
    val dayName: String = "",
    val programName: String = "",
    val exerciseId: String = "",
    val exerciseName: String = "",
    val load: String = "weight",
    val repRange: String = "",
    val targetRir: String = "",
    val equipment: String = "",
    val diagramId: String = "",
    val muscles: List<String> = emptyList(),
    val cues: List<String> = emptyList(),
    val setId: String = "",
    val setNumber: Int = 0,
    val setCount: Int = 0,
    val weight: Double? = null,
    val reps: Double? = null,
    val completedSets: Int = 0,
    val totalSets: Int = 0,
    val restUntilEpoch: Long = 0L,
    val restSeconds: Int = 90,
    val startedAtEpoch: Long = 0L,
    val canLog: Boolean = false,
    val healthWritten: Boolean = false,
    val heartRateMin: Int? = null,
    val heartRateMax: Int? = null,
    val heartRateAvg: Int? = null,
    val caloriesKcal: Double? = null,
    val nextDayName: String = "",
    val nextProgramName: String = "",
    val nextExerciseCount: Int = 0,
    val exercises: List<WatchExercise> = emptyList(),
) {
    fun withHealth(
        written: Boolean,
        heartRateMin: Int?,
        heartRateMax: Int?,
        heartRateAvg: Int?,
        caloriesKcal: Double?,
    ): WatchWorkout = copy(
        healthWritten = written,
        heartRateMin = heartRateMin,
        heartRateMax = heartRateMax,
        heartRateAvg = heartRateAvg,
        caloriesKcal = caloriesKcal,
    )

    fun toJson(): String {
        val json = JSONObject()
        json.put("updatedAt", System.currentTimeMillis())
        json.put("active", active)
        json.put("finished", finished)
        json.put("sessionId", sessionId)
        json.put("dayName", dayName)
        json.put("programName", programName)
        json.put("exerciseId", exerciseId)
        json.put("exerciseName", exerciseName)
        json.put("load", load)
        json.put("repRange", repRange)
        json.put("targetRir", targetRir)
        json.put("equipment", equipment)
        json.put("diagramId", diagramId)
        json.put("muscles", JSONArray(muscles))
        json.put("cues", JSONArray(cues))
        json.put("setId", setId)
        json.put("setNumber", setNumber)
        json.put("setCount", setCount)
        json.put("weight", weight ?: JSONObject.NULL)
        json.put("reps", reps ?: JSONObject.NULL)
        json.put("completedSets", completedSets)
        json.put("totalSets", totalSets)
        json.put("restUntilEpoch", restUntilEpoch)
        json.put("restSeconds", restSeconds)
        json.put("startedAtEpoch", startedAtEpoch)
        json.put("canLog", canLog)
        json.put("healthWritten", healthWritten)
        json.put("heartRateMin", heartRateMin ?: JSONObject.NULL)
        json.put("heartRateMax", heartRateMax ?: JSONObject.NULL)
        json.put("heartRateAvg", heartRateAvg ?: JSONObject.NULL)
        json.put("caloriesKcal", caloriesKcal ?: JSONObject.NULL)
        json.put("nextDayName", nextDayName)
        json.put("nextProgramName", nextProgramName)
        json.put("nextExerciseCount", nextExerciseCount)
        val exerciseJson = JSONArray()
        exercises.forEach { exercise ->
            val sets = JSONArray()
            exercise.sets.forEach { set ->
                sets.put(
                    JSONObject()
                        .put("id", set.id)
                        .put("weight", set.weight ?: JSONObject.NULL)
                        .put("reps", set.reps ?: JSONObject.NULL)
                        .put("completed", set.completed),
                )
            }
            exerciseJson.put(
                JSONObject()
                    .put("id", exercise.id)
                    .put("name", exercise.name)
                    .put("load", exercise.load)
                    .put("repRange", exercise.repRange)
                    .put("equipment", exercise.equipment)
                    .put("restSeconds", exercise.restSeconds)
                    .put("diagramId", exercise.diagramId)
                    .put("muscles", JSONArray(exercise.muscles))
                    .put("cues", JSONArray(exercise.cues))
                    .put("sets", sets),
            )
        }
        json.put("exercises", exerciseJson)
        return json.toString()
    }

    companion object {
        fun fromJson(raw: String): WatchWorkout {
            val json = runCatching { JSONObject(raw) }.getOrNull() ?: return WatchWorkout()
            return WatchWorkout(
                active = json.optBoolean("active"),
                finished = json.optBoolean("finished"),
                sessionId = json.optString("sessionId"),
                dayName = json.optString("dayName"),
                programName = json.optString("programName"),
                exerciseId = json.optString("exerciseId"),
                exerciseName = json.optString("exerciseName"),
                load = json.optString("load").ifBlank { "weight" },
                repRange = json.optString("repRange"),
                targetRir = json.optString("targetRir"),
                equipment = json.optString("equipment"),
                diagramId = json.optString("diagramId"),
                muscles = json.optionalStrings("muscles"),
                cues = json.optionalStrings("cues"),
                setId = json.optString("setId"),
                setNumber = json.optInt("setNumber"),
                setCount = json.optInt("setCount"),
                weight = json.optionalDouble("weight"),
                reps = json.optionalDouble("reps"),
                completedSets = json.optInt("completedSets"),
                totalSets = json.optInt("totalSets"),
                restUntilEpoch = json.optLong("restUntilEpoch"),
                restSeconds = json.optInt("restSeconds").takeIf { it > 0 } ?: 90,
                startedAtEpoch = json.optLong("startedAtEpoch"),
                canLog = json.optBoolean("canLog"),
                healthWritten = json.optBoolean("healthWritten"),
                heartRateMin = json.optionalInt("heartRateMin"),
                heartRateMax = json.optionalInt("heartRateMax"),
                heartRateAvg = json.optionalInt("heartRateAvg"),
                caloriesKcal = json.optionalDouble("caloriesKcal"),
                nextDayName = json.optString("nextDayName"),
                nextProgramName = json.optString("nextProgramName"),
                nextExerciseCount = json.optInt("nextExerciseCount"),
                exercises = json.optionalExercises(),
            )
        }
    }
}

private fun JSONObject.optionalDouble(key: String): Double? {
    if (!has(key) || isNull(key)) return null
    val value = optDouble(key)
    return value.takeIf { !it.isNaN() }
}

private fun JSONObject.optionalInt(key: String): Int? {
    if (!has(key) || isNull(key)) return null
    return optInt(key)
}

private fun JSONObject.optionalStrings(key: String): List<String> {
    val array = optJSONArray(key) ?: return emptyList()
    val result = mutableListOf<String>()
    for (index in 0 until array.length()) {
        val value = array.optString(index)
        if (value.isNotBlank()) result.add(value)
    }
    return result
}

private fun JSONObject.optionalExercises(): List<WatchExercise> {
    val array = optJSONArray("exercises") ?: return emptyList()
    val exercises = mutableListOf<WatchExercise>()
    for (index in 0 until array.length()) {
        val item = array.optJSONObject(index) ?: continue
        val sets = mutableListOf<WatchSet>()
        val setArray = item.optJSONArray("sets")
        if (setArray != null) {
            for (setIndex in 0 until setArray.length()) {
                val set = setArray.optJSONObject(setIndex) ?: continue
                sets.add(
                    WatchSet(
                        id = set.optString("id"),
                        weight = set.optionalDouble("weight"),
                        reps = set.optionalDouble("reps"),
                        completed = set.optBoolean("completed"),
                    ),
                )
            }
        }
        exercises.add(
            WatchExercise(
                id = item.optString("id"),
                name = item.optString("name"),
                sets = sets,
                load = item.optString("load").ifBlank { "weight" },
                repRange = item.optString("repRange"),
                equipment = item.optString("equipment"),
                restSeconds = item.optInt("restSeconds").takeIf { it > 0 } ?: 90,
                diagramId = item.optString("diagramId"),
                muscles = item.optionalStrings("muscles"),
                cues = item.optionalStrings("cues"),
            ),
        )
    }
    return exercises
}
