package com.shiftiron.sync

import org.json.JSONArray
import org.json.JSONObject

object WearPaths {
    const val WORKOUT = "/shiftiron/workout"
    const val LOG_SET = "/shiftiron/log-set"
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
)

data class WatchLog(
    val sessionId: String,
    val exerciseId: String,
    val setId: String,
    val restSeconds: Int,
) {
    fun encode(): ByteArray {
        return listOf(sessionId, exerciseId, setId, restSeconds.toString())
            .joinToString("\t")
            .toByteArray(Charsets.UTF_8)
    }

    companion object {
        fun decode(bytes: ByteArray): WatchLog? {
            val parts = bytes.toString(Charsets.UTF_8).split('\t')
            if (parts.size != 4) return null
            val rest = parts[3].toIntOrNull() ?: return null
            if (parts[0].isBlank() || parts[1].isBlank() || parts[2].isBlank()) return null
            return WatchLog(parts[0], parts[1], parts[2], rest)
        }
    }
}

data class WatchWorkout(
    val active: Boolean = false,
    val finished: Boolean = false,
    val sessionId: String = "",
    val dayName: String = "",
    val programName: String = "",
    val exerciseId: String = "",
    val exerciseName: String = "",
    val setId: String = "",
    val setNumber: Int = 0,
    val setCount: Int = 0,
    val weight: Double? = null,
    val reps: Double? = null,
    val completedSets: Int = 0,
    val totalSets: Int = 0,
    val restUntilEpoch: Long = 0L,
    val restSeconds: Int = 90,
    val canLog: Boolean = false,
    val healthWritten: Boolean = false,
    val heartRateMin: Int? = null,
    val heartRateMax: Int? = null,
    val heartRateAvg: Int? = null,
    val caloriesKcal: Double? = null,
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
        json.put("setId", setId)
        json.put("setNumber", setNumber)
        json.put("setCount", setCount)
        json.put("weight", weight ?: JSONObject.NULL)
        json.put("reps", reps ?: JSONObject.NULL)
        json.put("completedSets", completedSets)
        json.put("totalSets", totalSets)
        json.put("restUntilEpoch", restUntilEpoch)
        json.put("restSeconds", restSeconds)
        json.put("canLog", canLog)
        json.put("healthWritten", healthWritten)
        json.put("heartRateMin", heartRateMin ?: JSONObject.NULL)
        json.put("heartRateMax", heartRateMax ?: JSONObject.NULL)
        json.put("heartRateAvg", heartRateAvg ?: JSONObject.NULL)
        json.put("caloriesKcal", caloriesKcal ?: JSONObject.NULL)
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
                setId = json.optString("setId"),
                setNumber = json.optInt("setNumber"),
                setCount = json.optInt("setCount"),
                weight = json.optionalDouble("weight"),
                reps = json.optionalDouble("reps"),
                completedSets = json.optInt("completedSets"),
                totalSets = json.optInt("totalSets"),
                restUntilEpoch = json.optLong("restUntilEpoch"),
                restSeconds = json.optInt("restSeconds").takeIf { it > 0 } ?: 90,
                canLog = json.optBoolean("canLog"),
                healthWritten = json.optBoolean("healthWritten"),
                heartRateMin = json.optionalInt("heartRateMin"),
                heartRateMax = json.optionalInt("heartRateMax"),
                heartRateAvg = json.optionalInt("heartRateAvg"),
                caloriesKcal = json.optionalDouble("caloriesKcal"),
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
        exercises.add(WatchExercise(id = item.optString("id"), name = item.optString("name"), sets = sets))
    }
    return exercises
}
