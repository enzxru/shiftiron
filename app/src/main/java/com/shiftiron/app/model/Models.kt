package com.shiftiron.app.model

data class Exercise(
    val id: String,
    val name: String,
    val equipment: String,
    val muscles: List<String>,
    val cues: List<String>,
    val diagramId: String,
    val notes: String,
    val customImage: String?,
    val defaultSets: Int,
    val repRange: String,
    val restSeconds: Int,
    val load: String,
    val seeded: Boolean,
)

data class ProgramDay(
    val id: String,
    val name: String,
    val focus: String,
    val lowerBodyHeavy: Boolean,
    val exerciseIds: List<String>,
)

data class Program(
    val id: String,
    val name: String,
    val description: String,
    val archived: Boolean,
    val createdAt: String,
    val nextDayIndex: Int,
    val days: List<ProgramDay>,
)

data class SetLog(
    val id: String,
    val weight: Double?,
    val reps: Double?,
    val rir: Int?,
    val note: String,
    val completed: Boolean,
)

data class SessionExercise(
    val exerciseId: String,
    val name: String,
    val note: String,
    val sets: List<SetLog>,
)

data class Session(
    val id: String,
    val programId: String,
    val programName: String,
    val dayId: String,
    val dayName: String,
    val date: String,
    val shiftLoad: String,
    val startedAt: String,
    val finishedAt: String?,
    val completed: Boolean,
    val exercises: List<SessionExercise>,
)

data class Settings(
    val activeProgramId: String? = null,
    val shiftLoad: String = "INTERIOR_TOUR",
    val shiftSource: String = "",
    val shiftSetOn: String = "",
    val reminderEnabled: Boolean = false,
    val reminderTime: String = "22:15",
    val restSeconds: Int = 90,
    val patrolDismissedOn: String = "",
    val activeSessionId: String? = null,
    val lastReminderOn: String = "",
)

data class Snapshot(
    val exercises: List<Exercise>,
    val programs: List<Program>,
    val sessions: List<Session>,
    val settings: Settings,
)

object FuelTargets {
    const val KCAL = 2000
    const val PROTEIN = 130
    const val CARBS = 212
    const val FAT = 70
    const val FAT_GUARDRAIL = 85
}

data class FuelDay(
    val date: String,
    val caloriesConsumed: Int,
    val calorieCeiling: Int,
    val proteinG: Int,
    val carbsG: Int,
    val fatG: Int,
    val fatHardCapG: Int,
    val stepsToday: Int,
    val updatedAtEpoch: Long,
    val source: String,
    val receivedAtEpoch: Long = 0,
    val receivedCalories: Int = 0,
    val receivedProtein: Int = 0,
    val receivedCarbs: Int = 0,
    val receivedFat: Int = 0,
) {
    val fromShiftFuel: Boolean get() = source == SOURCE_BROADCAST

    companion object {
        const val SOURCE_BROADCAST = "broadcast"
        const val SOURCE_MANUAL = "manual"
    }
}

val MUSCLE_LABEL: Map<String, String> = mapOf(
    "quads" to "Quads",
    "glutes" to "Glutes",
    "hamstrings" to "Hamstrings",
    "calves" to "Calves",
    "adductors" to "Adductors",
    "abductors" to "Abductors",
    "chest" to "Chest",
    "lats" to "Lats",
    "upper-back" to "Upper back",
    "shoulders" to "Shoulders",
    "biceps" to "Biceps",
    "triceps" to "Triceps",
    "core" to "Core",
)

val MUSCLES: List<String> = MUSCLE_LABEL.keys.toList()

val GYM_EQUIPMENT: List<String> = listOf(
    "Squat racks",
    "Barbells",
    "Bumper plates",
    "Dumbbells",
    "Pull-up bars",
    "Belt squat",
    "GHD",
    "Reverse hyper",
    "Lat pulldown / low row",
    "Cable crossover",
    "Leg press",
    "Adductor / abductor",
    "Ab flexion / extension",
    "Concept2 rower",
    "Ski erg",
    "Air Runner",
)

const val LATE_NIGHT_PROGRAM_ID = "prog-late-night-4"
