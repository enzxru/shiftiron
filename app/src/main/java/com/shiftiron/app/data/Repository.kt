package com.shiftiron.app.data

import android.content.Context
import androidx.room.withTransaction
import com.shiftiron.app.domain.blankSet
import com.shiftiron.app.domain.dayAt
import com.shiftiron.app.domain.intensityGuidance
import com.shiftiron.app.domain.resolveTodayShift
import com.shiftiron.app.domain.mapBlock
import com.shiftiron.app.domain.nowIso
import com.shiftiron.app.domain.parseSessionDate
import com.shiftiron.app.domain.previousTopSet
import com.shiftiron.app.domain.todayIso
import com.shiftiron.app.domain.uid
import com.shiftiron.app.model.Exercise
import com.shiftiron.app.model.FuelDay
import com.shiftiron.app.model.LATE_NIGHT_PROGRAM_ID
import com.shiftiron.app.model.Program
import com.shiftiron.app.model.ProgramDay
import com.shiftiron.app.model.Session
import com.shiftiron.app.model.SessionExercise
import com.shiftiron.app.model.Settings
import com.shiftiron.app.model.Snapshot
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class Repository(private val context: Context, private val db: ShiftIronDatabase) {
    fun observe(): Flow<Snapshot> = combine(
        db.exercises().observe(),
        db.programs().observe(),
        db.sessions().observe(),
        db.settings().observe(),
    ) { exercises, programs, sessions, settings ->
        Snapshot(
            exercises = exercises.map { it.toModel() },
            programs = programs.map { it.toModel() },
            sessions = sessions.map { it.toModel() },
            settings = settings?.toModel() ?: Settings(),
        )
    }

    fun observeFuel(): Flow<FuelDay?> = db.fuel().observe().map { rows ->
        rows.firstOrNull { it.date == todayIso() }?.toModel()
    }

    suspend fun fuelFor(date: String): FuelDay? = db.fuel().forDate(date)?.toModel()

    suspend fun saveFuel(day: FuelDay) {
        val prior = db.fuel().forDate(day.date)?.toModel()
        db.fuel().upsert(mergeFuelDay(day, prior).toEntity())
    }

    suspend fun applyBroadcastShift(date: String, explicit: String?) {
        if (date != todayIso()) return
        val today = runCatching { LocalDate.parse(date) }.getOrNull() ?: return
        edit { current ->
            val next = resolveTodayShift(current.settings, today, explicit)
            if (next == current.settings) current else current.copy(settings = next)
        }
    }

    suspend fun ensureTodayShift(today: LocalDate = LocalDate.now()) {
        val current = read()
        val next = resolveTodayShift(current.settings, today, explicitShift = null)
        if (next == current.settings) return
        edit { it.copy(settings = next) }
    }

    suspend fun ensureSeeded() {
        val prefs = context.getSharedPreferences(MIGRATIONS_PREFS, Context.MODE_PRIVATE)
        var fresh = false
        db.withTransaction {
            if (db.settings().get() == null) {
                write(freshSnapshot())
                fresh = true
            }
        }
        if (fresh) {
            prefs.edit()
                .putBoolean(LOWER_B_MIGRATION_KEY, true)
                .putBoolean(UPPER_B_PULLUP_MIGRATION_KEY, true)
                .apply()
            return
        }
        val missing = seedExercises().filter { seed -> read().exercises.none { it.id == seed.id } }
        if (missing.isNotEmpty()) {
            edit { current ->
                val stillMissing = seedExercises().filter { seed -> current.exercises.none { it.id == seed.id } }
                if (stillMissing.isEmpty()) current else current.copy(exercises = current.exercises + stillMissing)
            }
        }
        if (!prefs.getBoolean(LOWER_B_MIGRATION_KEY, false)) {
            applyLowerBMigration()
            prefs.edit().putBoolean(LOWER_B_MIGRATION_KEY, true).apply()
        }
        if (!prefs.getBoolean(UPPER_B_PULLUP_MIGRATION_KEY, false)) {
            applyUpperBPullupMigration()
            prefs.edit().putBoolean(UPPER_B_PULLUP_MIGRATION_KEY, true).apply()
        }
    }

    private suspend fun applyLowerBMigration() {
        val (_, changed) = migrateLowerB(read())
        if (changed) {
            edit { current -> migrateLowerB(current).first }
        }
    }

    private suspend fun applyUpperBPullupMigration() {
        val (_, changed) = migrateUpperBPullup(read())
        if (changed) {
            edit { current -> migrateUpperBPullup(current).first }
        }
    }

    suspend fun edit(block: (Snapshot) -> Snapshot) {
        db.withTransaction {
            write(block(read()))
        }
        refreshArchive()
    }

    /**
     * Restores Downloads/ShiftIron when this install has no logged sessions.
     * Otherwise refreshes that file from Room. Returns true when a copy was restored.
     */
    suspend fun syncArchive(): Boolean {
        if (db.sessions().all().isNotEmpty()) {
            refreshArchive()
            return false
        }
        val json = LogArchive.read(context)?.trim().orEmpty()
        if (json.isEmpty()) return false
        val restored = importJson(json) == null
        if (restored) {
            applyLowerBMigration()
            applyUpperBPullupMigration()
            context.getSharedPreferences(MIGRATIONS_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(LOWER_B_MIGRATION_KEY, true)
                .putBoolean(UPPER_B_PULLUP_MIGRATION_KEY, true)
                .apply()
        }
        return restored
    }

    suspend fun read(): Snapshot {
        return Snapshot(
            exercises = db.exercises().all().map { it.toModel() },
            programs = db.programs().all().map { it.toModel() },
            sessions = db.sessions().all().map { it.toModel() },
            settings = db.settings().get()?.toModel() ?: Settings(),
        )
    }

    suspend fun exportJson(): String {
        val snapshot = read()
        return JsonCodec.exportBackup(
            exercises = snapshot.exercises,
            programs = snapshot.programs,
            sessions = snapshot.sessions,
            settings = snapshot.settings,
            exportedAt = nowIso(),
            imageData = { ImageStore.toDataUrl(context, it.customImage) },
        )
    }

    suspend fun importJson(raw: String): String? {
        return try {
            val draft = JsonCodec.parseBackup(raw)
            val exercises = draft.exercises.map { exercise ->
                val stored = when {
                    exercise.customImage == null -> null
                    exercise.customImage.startsWith("data:image") ->
                        ImageStore.persist(context, exercise.id, exercise.customImage)
                    else -> exercise.customImage
                }
                exercise.copy(customImage = stored)
            }
            db.withTransaction {
                write(
                    Snapshot(
                        exercises = exercises,
                        programs = draft.programs,
                        sessions = draft.sessions,
                        settings = draft.settings,
                    ),
                )
            }
            refreshArchive()
            null
        } catch (error: Exception) {
            error.message ?: "Could not import that file."
        }
    }

    suspend fun startSession(date: String = todayIso(), dayId: String? = null): String? {
        val iso = parseSessionDate(date) ?: return null
        val explicit = dayId != null || iso != todayIso()
        var created: String? = null
        val fuel = db.fuel().forDate(iso)?.toModel()
        edit { current ->
            val trimAccessory = intensityGuidance(fuel, current.settings.shiftLoad).trimAccessory
            if (!explicit) {
                val existing = current.sessions.find {
                    it.id == current.settings.activeSessionId && !it.completed
                }
                if (existing != null) {
                    created = existing.id
                    return@edit current
                }
            }
            val program = current.programs.find { it.id == current.settings.activeProgramId }
            val day = if (dayId == null) dayAt(program) else program?.days?.find { it.id == dayId }
            if (program == null || day == null || day.exerciseIds.isEmpty()) return@edit current
            val session = Session(
                id = uid("ses"),
                programId = program.id,
                programName = program.name,
                dayId = day.id,
                dayName = day.name,
                date = iso,
                shiftLoad = current.settings.shiftLoad,
                startedAt = nowIso(),
                finishedAt = null,
                completed = false,
                exercises = day.exerciseIds.map { exerciseId ->
                    val exercise = current.exercises.find { it.id == exerciseId }
                    val previous = previousTopSet(current.sessions, exerciseId)
                    SessionExercise(
                        exerciseId = exerciseId,
                        name = exercise?.name ?: "Exercise",
                        note = "",
                        sets = List(setCount(exercise, trimAccessory)) {
                            blankSet(weight = previous?.weight)
                        },
                    )
                },
            )
            created = session.id
            current.copy(
                sessions = listOf(session) + current.sessions,
                settings = current.settings.copy(activeSessionId = session.id),
            )
        }
        return created
    }

    suspend fun createProgram(fromLateNight: Boolean, name: String?): String {
        val id = uid("prog")
        edit { current ->
            val source = current.programs.find { it.id == LATE_NIGHT_PROGRAM_ID } ?: lateNightProgram()
            val program = if (fromLateNight) {
                cloneProgram(source).copy(id = id, name = name?.trim().orEmpty().ifBlank { source.name })
            } else {
                Program(
                    id = id,
                    name = name?.trim().orEmpty().ifBlank { "New plan" },
                    description = "",
                    archived = false,
                    createdAt = nowIso(),
                    nextDayIndex = 0,
                    days = listOf(
                        ProgramDay(
                            id = uid("day"),
                            name = "Day 1",
                            focus = "",
                            lowerBodyHeavy = false,
                            exerciseIds = emptyList(),
                        ),
                    ),
                )
            }
            val missing = seedExercises().filter { seed -> current.exercises.none { it.id == seed.id } }
            current.copy(
                exercises = current.exercises + missing,
                programs = listOf(program) + current.programs,
            )
        }
        return id
    }

    suspend fun saveExercise(exercise: Exercise, pendingImage: String?) {
        val previous = read().exercises.find { it.id == exercise.id }?.customImage
        val stored = when {
            pendingImage != null -> {
                if (previous != null && previous != "demos/${exercise.id}.jpg") {
                    ImageStore.delete(context, previous)
                }
                ImageStore.persist(context, exercise.id, pendingImage)
            }
            exercise.customImage == null -> {
                ImageStore.delete(context, previous)
                null
            }
            else -> exercise.customImage
        }
        val saved = exercise.copy(
            name = exercise.name.take(80).ifBlank { "Exercise" },
            equipment = exercise.equipment.take(80),
            notes = exercise.notes.take(2000),
            repRange = exercise.repRange.take(20).ifBlank { "8–10" },
            defaultSets = exercise.defaultSets.coerceIn(1, 8),
            restSeconds = exercise.restSeconds.coerceIn(15, 600),
            cues = exercise.cues.take(12).map { it.take(280) }.filter { it.isNotBlank() },
            customImage = stored,
        )
        edit { current ->
            val exists = current.exercises.any { it.id == saved.id }
            current.copy(
                exercises = if (exists) {
                    current.exercises.map { if (it.id == saved.id) saved else it }
                } else {
                    current.exercises + saved
                },
            )
        }
    }

    suspend fun deleteExercise(id: String) {
        val image = read().exercises.find { it.id == id }?.customImage
        ImageStore.delete(context, image)
        edit { current ->
            current.copy(
                exercises = current.exercises.filter { it.id != id },
                programs = current.programs.map { program ->
                    program.copy(
                        days = program.days.map { day ->
                            day.copy(exerciseIds = day.exerciseIds.filter { it != id })
                        },
                    )
                },
            )
        }
    }

    suspend fun markReminded(day: String) {
        edit { current ->
            current.copy(settings = current.settings.copy(lastReminderOn = day))
        }
    }

    private suspend fun write(snapshot: Snapshot) {
        db.exercises().clear()
        db.programs().clear()
        db.sessions().clear()
        if (snapshot.exercises.isNotEmpty()) {
            db.exercises().upsertAll(snapshot.exercises.mapIndexed { index, exercise -> exercise.toEntity(index) })
        }
        if (snapshot.programs.isNotEmpty()) {
            db.programs().upsertAll(snapshot.programs.mapIndexed { index, program -> program.toEntity(index) })
        }
        if (snapshot.sessions.isNotEmpty()) {
            db.sessions().upsertAll(snapshot.sessions.map { it.toEntity() })
        }
        db.settings().upsert(snapshot.settings.toEntity())
    }

    private suspend fun refreshArchive() {
        runCatching { LogArchive.write(context, exportJson()) }
    }
}

fun patchProgram(snapshot: Snapshot, programId: String, recipe: (Program) -> Program): Snapshot {
    return snapshot.copy(
        programs = snapshot.programs.map { if (it.id == programId) recipe(it) else it },
    )
}

private fun setCount(exercise: Exercise?, trimAccessory: Boolean): Int {
    val programmed = (exercise?.defaultSets ?: 3).coerceIn(1, 8)
    return if (trimAccessory && programmed <= 2) programmed - 1 else programmed
}

fun nextActiveId(programs: List<Program>, removedId: String): String? {
    return programs.firstOrNull { it.id != removedId && !it.archived }?.id
}

fun setReadyToLog(weight: Double?, reps: Double?, load: String = "weight"): Boolean {
    if (reps == null || reps <= 0.0) return false
    return load == "bodyweight" || weight != null
}

fun logSet(session: Session, exerciseId: String, setId: String, load: String = "weight"): Session {
    return session.copy(
        exercises = mapBlock(session.exercises, exerciseId) { exercise ->
            val source = exercise.sets.find { it.id == setId } ?: return@mapBlock exercise
            if (source.completed || !setReadyToLog(source.weight, source.reps, load)) return@mapBlock exercise
            var carried = false
            exercise.copy(
                sets = exercise.sets.map { set ->
                    when {
                        set.id == setId -> source.copy(completed = true)
                        !carried && !set.completed -> {
                            carried = true
                            set.copy(weight = source.weight, reps = source.reps, rir = source.rir)
                        }
                        else -> set
                    }
                },
            )
        },
    )
}

private const val MIGRATIONS_PREFS = "shiftiron_migrations"
private const val LOWER_B_MIGRATION_KEY = "migration_lower_b_no_machine_v1"
private const val UPPER_B_PULLUP_MIGRATION_KEY = "migration_upper_b_replace_pullup_v1"

private val LEGACY_LOWER_B_ORDER = listOf(
    "ex-rdl",
    "ex-reverse-hyper",
    "ex-bulgarian",
    "ex-ghd",
    "ex-hip-abduction",
)

private val UPDATED_LOWER_B_ORDER = listOf(
    "ex-rdl",
    "ex-bulgarian",
    "ex-glute-bridge",
    "ex-hamstring-walkout",
    "ex-hip-abduction",
)

private val LOWER_B_REPLACEMENTS = mapOf(
    "ex-reverse-hyper" to "ex-glute-bridge",
    "ex-ghd" to "ex-hamstring-walkout",
)

fun migrateLowerB(snapshot: Snapshot): Pair<Snapshot, Boolean> {
    val replacementIds = LOWER_B_REPLACEMENTS.values.toSet()
    val existingIds = snapshot.exercises.map { it.id }.toSet()
    val additions = seedExercises().filter { it.id in replacementIds && it.id !in existingIds }

    var changed = additions.isNotEmpty()
    val programs = snapshot.programs.map { program ->
        var programChanged = false
        val days = program.days.map { day ->
            when {
                day.exerciseIds == LEGACY_LOWER_B_ORDER -> {
                    programChanged = true
                    day.copy(exerciseIds = UPDATED_LOWER_B_ORDER)
                }
                day.exerciseIds.any { it in LOWER_B_REPLACEMENTS } -> {
                    val seen = linkedSetOf<String>()
                    day.exerciseIds.forEach { id -> seen.add(LOWER_B_REPLACEMENTS[id] ?: id) }
                    programChanged = true
                    day.copy(exerciseIds = seen.toList())
                }
                else -> day
            }
        }
        if (!programChanged) program else {
            changed = true
            program.copy(days = days)
        }
    }

    val activeSession = snapshot.sessions.find {
        it.id == snapshot.settings.activeSessionId && !it.completed
    }
    val keptLegacyIds = buildSet {
        programs.forEach { program ->
            program.days.forEach { day ->
                day.exerciseIds.forEach { id ->
                    if (id in LOWER_B_REPLACEMENTS) add(id)
                }
            }
        }
        activeSession?.exercises?.forEach { block ->
            if (block.exerciseId in LOWER_B_REPLACEMENTS) add(block.exerciseId)
        }
    }

    val exercises = (snapshot.exercises + additions).filter { exercise ->
        if (exercise.id !in LOWER_B_REPLACEMENTS) true
        else if (exercise.id in keptLegacyIds) true
        else {
            changed = true
            false
        }
    }

    return if (!changed) {
        snapshot to false
    } else {
        snapshot.copy(exercises = exercises, programs = programs) to true
    }
}

fun migrateUpperBPullup(snapshot: Snapshot): Pair<Snapshot, Boolean> {
    val existingIds = snapshot.exercises.map { it.id }.toSet()
    val requiredIds = setOf("ex-db-row", "ex-underhand-pulldown")
    val additions = seedExercises().filter { it.id in requiredIds && it.id !in existingIds }
    val dbRow = (snapshot.exercises + additions).find { it.id == "ex-db-row" }

    var changed = additions.isNotEmpty()
    val programs = snapshot.programs.map { program ->
        var programChanged = false
        val days = program.days.map { day ->
            if ("ex-pull-up" !in day.exerciseIds) {
                day
            } else {
                val seen = linkedSetOf<String>()
                day.exerciseIds.forEach { id -> seen.add(if (id == "ex-pull-up") "ex-db-row" else id) }
                programChanged = true
                day.copy(exerciseIds = seen.toList())
            }
        }
        if (!programChanged) program else {
            changed = true
            program.copy(days = days)
        }
    }

    val activeId = snapshot.settings.activeSessionId
    val sessions = snapshot.sessions.map { session ->
        if (session.id != activeId || session.completed || dbRow == null) {
            session
        } else {
            val hasDbRow = session.exercises.any { it.exerciseId == "ex-db-row" }
            var sessionChanged = false
            val updatedBlocks = session.exercises.map { block ->
                if (block.exerciseId == "ex-pull-up" && !hasDbRow && block.sets.none { it.completed }) {
                    sessionChanged = true
                    block.copy(exerciseId = dbRow.id, name = dbRow.name)
                } else {
                    block
                }
            }
            if (!sessionChanged) session else {
                changed = true
                session.copy(exercises = updatedBlocks)
            }
        }
    }

    return if (!changed) {
        snapshot to false
    } else {
        snapshot.copy(
            exercises = snapshot.exercises + additions,
            programs = programs,
            sessions = sessions,
        ) to true
    }
}

internal fun mergeFuelDay(incoming: FuelDay, prior: FuelDay?): FuelDay {
    if (prior == null) return incoming
    val preserveSteps = incoming.source == FuelDay.SOURCE_BROADCAST &&
        incoming.stepsToday <= 0 &&
        prior.stepsToday > 0
    val withSteps = if (preserveSteps) incoming.copy(stepsToday = prior.stepsToday) else incoming
    return if (withSteps.receivedAtEpoch > 0L) {
        withSteps
    } else {
        withSteps.copy(
            receivedAtEpoch = prior.receivedAtEpoch,
            receivedCalories = prior.receivedCalories,
            receivedProtein = prior.receivedProtein,
            receivedCarbs = prior.receivedCarbs,
            receivedFat = prior.receivedFat,
        )
    }
}

