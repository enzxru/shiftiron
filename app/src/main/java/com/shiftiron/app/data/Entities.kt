package com.shiftiron.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.shiftiron.app.model.Exercise
import com.shiftiron.app.model.FuelDay
import com.shiftiron.app.model.Program
import com.shiftiron.app.model.Session
import com.shiftiron.app.model.Settings
import org.json.JSONArray

@Entity(tableName = "exercises")
data class ExerciseEntity(
    @PrimaryKey val id: String,
    val sortIndex: Int,
    val name: String,
    val equipment: String,
    val musclesJson: String,
    val cuesJson: String,
    val diagramId: String,
    val notes: String,
    val customImage: String?,
    val defaultSets: Int,
    val repRange: String,
    val restSeconds: Int,
    val load: String,
    val seeded: Boolean,
)

@Entity(tableName = "programs")
data class ProgramEntity(
    @PrimaryKey val id: String,
    val sortIndex: Int,
    val name: String,
    val description: String,
    val archived: Boolean,
    val createdAt: String,
    val nextDayIndex: Int,
    val daysJson: String,
)

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey val id: String,
    val programId: String,
    val programName: String,
    val dayId: String,
    val dayName: String,
    val date: String,
    val shiftLoad: String,
    val startedAt: String,
    val finishedAt: String?,
    val completed: Boolean,
    val exercisesJson: String,
)

@Entity(tableName = "settings")
data class SettingsEntity(
    @PrimaryKey val id: Int = 1,
    val activeProgramId: String?,
    val shiftLoad: String,
    @ColumnInfo(defaultValue = "''") val shiftSource: String = "",
    val reminderEnabled: Boolean,
    val reminderTime: String,
    val restSeconds: Int,
    val patrolDismissedOn: String,
    val activeSessionId: String?,
    val lastReminderOn: String,
    @ColumnInfo(defaultValue = "''") val shiftSetOn: String = "",
)

fun Exercise.toEntity(sortIndex: Int) = ExerciseEntity(
    id = id,
    sortIndex = sortIndex,
    name = name,
    equipment = equipment,
    musclesJson = JSONArray(muscles).toString(),
    cuesJson = JSONArray(cues).toString(),
    diagramId = diagramId,
    notes = notes,
    customImage = customImage,
    defaultSets = defaultSets,
    repRange = repRange,
    restSeconds = restSeconds,
    load = load,
    seeded = seeded,
)

fun ExerciseEntity.toModel() = Exercise(
    id = id,
    name = name,
    equipment = equipment,
    muscles = JsonCodec.stringList(musclesJson),
    cues = JsonCodec.stringList(cuesJson),
    diagramId = diagramId,
    notes = notes,
    customImage = customImage,
    defaultSets = defaultSets,
    repRange = repRange,
    restSeconds = restSeconds,
    load = load,
    seeded = seeded,
)

fun Program.toEntity(sortIndex: Int) = ProgramEntity(
    id = id,
    sortIndex = sortIndex,
    name = name,
    description = description,
    archived = archived,
    createdAt = createdAt,
    nextDayIndex = nextDayIndex,
    daysJson = JsonCodec.daysJson(days),
)

fun ProgramEntity.toModel() = Program(
    id = id,
    name = name,
    description = description,
    archived = archived,
    createdAt = createdAt,
    nextDayIndex = nextDayIndex,
    days = JsonCodec.days(daysJson),
)

fun Session.toEntity() = SessionEntity(
    id = id,
    programId = programId,
    programName = programName,
    dayId = dayId,
    dayName = dayName,
    date = date,
    shiftLoad = shiftLoad,
    startedAt = startedAt,
    finishedAt = finishedAt,
    completed = completed,
    exercisesJson = JsonCodec.sessionExercisesJson(exercises),
)

fun SessionEntity.toModel() = Session(
    id = id,
    programId = programId,
    programName = programName,
    dayId = dayId,
    dayName = dayName,
    date = date,
    shiftLoad = shiftLoad,
    startedAt = startedAt,
    finishedAt = finishedAt,
    completed = completed,
    exercises = JsonCodec.sessionExercises(exercisesJson),
)

fun Settings.toEntity() = SettingsEntity(
    activeProgramId = activeProgramId,
    shiftLoad = shiftLoad,
    shiftSource = shiftSource,
    shiftSetOn = shiftSetOn,
    reminderEnabled = reminderEnabled,
    reminderTime = reminderTime,
    restSeconds = restSeconds,
    patrolDismissedOn = patrolDismissedOn,
    activeSessionId = activeSessionId,
    lastReminderOn = lastReminderOn,
)

@Entity(tableName = "fuel_updates")
data class FuelUpdateEntity(
    @PrimaryKey val date: String,
    val caloriesConsumed: Int,
    val calorieCeiling: Int,
    val proteinG: Int,
    val carbsG: Int,
    val fatG: Int,
    val fatHardCapG: Int,
    val stepsToday: Int,
    val updatedAtEpoch: Long,
    val source: String,
    @ColumnInfo(defaultValue = "0") val receivedAtEpoch: Long = 0,
    @ColumnInfo(defaultValue = "0") val receivedCalories: Int = 0,
    @ColumnInfo(defaultValue = "0") val receivedProtein: Int = 0,
    @ColumnInfo(defaultValue = "0") val receivedCarbs: Int = 0,
    @ColumnInfo(defaultValue = "0") val receivedFat: Int = 0,
)

fun FuelDay.toEntity() = FuelUpdateEntity(
    date = date,
    caloriesConsumed = caloriesConsumed,
    calorieCeiling = calorieCeiling,
    proteinG = proteinG,
    carbsG = carbsG,
    fatG = fatG,
    fatHardCapG = fatHardCapG,
    stepsToday = stepsToday,
    updatedAtEpoch = updatedAtEpoch,
    source = source,
    receivedAtEpoch = receivedAtEpoch,
    receivedCalories = receivedCalories,
    receivedProtein = receivedProtein,
    receivedCarbs = receivedCarbs,
    receivedFat = receivedFat,
)

fun FuelUpdateEntity.toModel() = FuelDay(
    date = date,
    caloriesConsumed = caloriesConsumed,
    calorieCeiling = calorieCeiling,
    proteinG = proteinG,
    carbsG = carbsG,
    fatG = fatG,
    fatHardCapG = fatHardCapG,
    stepsToday = stepsToday,
    updatedAtEpoch = updatedAtEpoch,
    source = source,
    receivedAtEpoch = receivedAtEpoch,
    receivedCalories = receivedCalories,
    receivedProtein = receivedProtein,
    receivedCarbs = receivedCarbs,
    receivedFat = receivedFat,
)

fun SettingsEntity.toModel() = Settings(
    activeProgramId = activeProgramId,
    shiftLoad = com.shiftiron.app.domain.normalizeShift(shiftLoad),
    shiftSource = shiftSource,
    shiftSetOn = shiftSetOn,
    reminderEnabled = reminderEnabled,
    reminderTime = reminderTime,
    restSeconds = restSeconds,
    patrolDismissedOn = patrolDismissedOn,
    activeSessionId = activeSessionId,
    lastReminderOn = lastReminderOn,
)
