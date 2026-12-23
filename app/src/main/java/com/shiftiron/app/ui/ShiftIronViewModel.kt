package com.shiftiron.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.shiftiron.app.data.ImageStore
import com.shiftiron.app.data.Repository
import com.shiftiron.app.data.ShiftIronDatabase
import com.shiftiron.app.data.cloneProgram
import com.shiftiron.app.data.logSet
import com.shiftiron.app.data.nextActiveId
import com.shiftiron.app.data.patchProgram
import com.shiftiron.app.data.setReadyToLog
import com.shiftiron.app.domain.blankSet
import com.shiftiron.app.domain.deferHeavy
import com.shiftiron.app.domain.dayAt
import com.shiftiron.app.domain.mapBlock
import com.shiftiron.app.domain.moveItem
import com.shiftiron.app.domain.nowIso
import com.shiftiron.app.domain.parseSessionDate
import com.shiftiron.app.domain.parseShiftType
import com.shiftiron.app.domain.swapItem
import com.shiftiron.app.domain.ShiftSource
import com.shiftiron.app.domain.normalizeShift
import com.shiftiron.app.domain.todayIso
import com.shiftiron.app.domain.uid
import com.shiftiron.app.model.Exercise
import com.shiftiron.app.model.FuelDay
import com.shiftiron.app.model.FuelTargets
import com.shiftiron.app.model.Program
import com.shiftiron.app.model.ProgramDay
import com.shiftiron.app.model.Session
import com.shiftiron.app.model.Settings
import com.shiftiron.app.model.Snapshot
import com.shiftiron.app.reminder.ReminderScheduler
import com.shiftiron.app.wear.WearBridge
import com.shiftiron.app.wear.computeAdjustedRest
import com.shiftiron.sync.WatchLog
import com.shiftiron.sync.WatchRestCommand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AppState(
    val ready: Boolean = false,
    val exercises: List<Exercise> = emptyList(),
    val programs: List<Program> = emptyList(),
    val sessions: List<Session> = emptyList(),
    val settings: Settings = Settings(),
    val fuelToday: FuelDay? = null,
    val message: String? = null,
) {
    val activeProgram: Program?
        get() = programs.find { it.id == settings.activeProgramId }

    val nextDay: ProgramDay?
        get() = dayAt(activeProgram)

    val activeSession: Session?
        get() = sessions.find { it.id == settings.activeSessionId && !it.completed }

    fun exercise(id: String): Exercise? = exercises.find { it.id == id }
}

class ShiftIronViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Repository(app, ShiftIronDatabase.get(app))
    private val message = MutableStateFlow<String?>(null)
    val restUntil = MutableStateFlow<Long?>(null)
    private var restJob: Job? = null

    private val snapshots = flow {
        repo.ensureSeeded()
        repo.syncArchive()
        repo.ensureTodayShift()
        ReminderScheduler.refresh(getApplication())
        emitAll(repo.observe())
    }.flowOn(Dispatchers.IO)

    val state: StateFlow<AppState> = combine(snapshots, repo.observeFuel(), message) { snapshot, fuel, note ->
        AppState(
            ready = true,
            exercises = snapshot.exercises,
            programs = snapshot.programs,
            sessions = snapshot.sessions,
            settings = snapshot.settings,
            fuelToday = fuel,
            message = note,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppState())

    init {
        WearBridge.restoreRest(getApplication(), restUntil, ::setRestUntil)
        WearBridge.attach(
            app = getApplication(),
            state = state,
            restUntil = restUntil,
            scope = viewModelScope,
            onLogSet = ::logSetFromWatch,
            onRestAdjust = ::adjustRestFromWatch,
            onStartSession = { startSession {} },
            onFinishSession = { id ->
                completeSession(id)
                setRestUntil(null)
            },
        )
    }

    fun clearMessage() {
        message.value = null
    }

    fun note(text: String) {
        message.value = text
    }

    fun setRestUntil(until: Long?) {
        restUntil.value = until
        restJob?.cancel()
        restJob = null
        if (until == null) return
        val deadline = until
        restJob = viewModelScope.launch {
            val wait = deadline - System.currentTimeMillis()
            if (wait > 0) delay(wait)
            if (restUntil.value != deadline) return@launch
            restUntil.value = null
            RestAlert.play(getApplication())
        }
    }

    fun saveFuel(day: FuelDay) {
        viewModelScope.launch(Dispatchers.IO) {
            val saved = day.copy(
                date = todayIso(),
                calorieCeiling = day.calorieCeiling.takeIf { it > 0 } ?: FuelTargets.KCAL,
                fatHardCapG = day.fatHardCapG.takeIf { it > 0 } ?: FuelTargets.FAT_GUARDRAIL,
                updatedAtEpoch = System.currentTimeMillis(),
                source = FuelDay.SOURCE_MANUAL,
            )
            repo.saveFuel(saved)
            repo.ensureTodayShift()
            message.value = "Today's fuel is saved on this phone."
        }
    }

    fun setShiftLoad(load: String) = mutate { current ->
        current.copy(
            settings = current.settings.copy(
                shiftLoad = normalizeShift(load),
                shiftSource = ShiftSource.MANUAL,
                shiftSetOn = todayIso(),
            ),
        )
    }

    fun dismissPatrol() = mutate { current ->
        current.copy(settings = current.settings.copy(patrolDismissedOn = todayIso()))
    }

    fun deferHeavyDay() = mutate { current ->
        val program = current.activeProgram() ?: return@mutate current
        patchProgram(current, program.id) { item ->
            item.copy(days = deferHeavy(item.days, item.nextDayIndex))
        }
    }

    fun startSession(onStarted: (Boolean) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val id = repo.startSession()
            withContext(Dispatchers.Main) { onStarted(id != null) }
        }
    }

    fun startPastSession(date: String, dayId: String, onStarted: (Boolean) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val id = repo.startSession(date, dayId)
            withContext(Dispatchers.Main) { onStarted(id != null) }
        }
    }

    fun changeSessionShift(id: String, shift: String) {
        val parsed = parseShiftType(shift) ?: return
        mutate { current ->
            if (current.sessions.none { it.id == id }) return@mutate current
            current.copy(
                sessions = current.sessions.map { session ->
                    if (session.id == id) session.copy(shiftLoad = parsed) else session
                },
            )
        }
    }

    fun changeSessionDate(id: String, date: String) {
        val parsed = parseSessionDate(date)
        if (parsed == null) {
            note("Pick a date that is today or earlier.")
            return
        }
        mutate { current ->
            if (current.sessions.none { it.id == id }) return@mutate current
            current.copy(
                sessions = current.sessions.map { session ->
                    if (session.id == id) session.copy(date = parsed) else session
                },
            )
        }
    }

    fun resumeSession(id: String, onResumed: (Boolean) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            var opened = false
            repo.edit { current ->
                val session = current.sessions.find { it.id == id && !it.completed }
                if (session == null) {
                    current
                } else {
                    opened = true
                    current.copy(settings = current.settings.copy(activeSessionId = id))
                }
            }
            withContext(Dispatchers.Main) { onResumed(opened) }
        }
    }

    fun discardSession(id: String) = mutate { current ->
        current.copy(
            sessions = current.sessions.filter { it.id != id },
            settings = if (current.settings.activeSessionId == id) {
                current.settings.copy(activeSessionId = null)
            } else {
                current.settings
            },
        )
    }

    fun completeSession(id: String) = mutate { current ->
        val session = current.sessions.find { it.id == id } ?: return@mutate current
        val finished = session.copy(completed = true, finishedAt = nowIso())
        current.copy(
            sessions = current.sessions.map { if (it.id == id) finished else it },
            programs = current.programs.map { program ->
                if (program.id != session.programId || program.days.isEmpty()) program
                else if (dayAt(program)?.id != session.dayId) program
                else program.copy(nextDayIndex = (program.nextDayIndex + 1) % program.days.size)
            },
            settings = if (current.settings.activeSessionId == id) {
                current.settings.copy(activeSessionId = null)
            } else {
                current.settings
            },
        )
    }

    fun updateExerciseNote(sessionId: String, exerciseId: String, note: String) = mutate { current ->
        current.patchSession(sessionId) { session ->
            session.copy(
                exercises = session.exercises.map { block ->
                    if (block.exerciseId == exerciseId) block.copy(note = note.take(2000)) else block
                },
            )
        }
    }

    fun updateSet(
        sessionId: String,
        exerciseId: String,
        setId: String,
        weight: Double? = null,
        reps: Double? = null,
        rir: Int? = null,
        note: String? = null,
        weightSet: Boolean = false,
        repsSet: Boolean = false,
        rirSet: Boolean = false,
    ) = mutate { current ->
        current.patchSession(sessionId) { session ->
            session.copy(
                exercises = mapBlock(session.exercises, exerciseId) { block ->
                    block.copy(
                        sets = block.sets.map { set ->
                            if (set.id != setId) set
                            else set.copy(
                                weight = if (weightSet) weight else set.weight,
                                reps = if (repsSet) reps else set.reps,
                                rir = if (rirSet) rir else set.rir,
                                note = note?.take(280) ?: set.note,
                            )
                        },
                    )
                },
            )
        }
    }

    fun logSet(sessionId: String, exerciseId: String, setId: String, restSeconds: Int) {
        val session = state.value.sessions.find { it.id == sessionId } ?: return
        val set = session.exercises.find { it.exerciseId == exerciseId }?.sets?.find { it.id == setId } ?: return
        if (set.completed) return
        val load = state.value.exercise(exerciseId)?.load ?: "weight"
        if (!setReadyToLog(set.weight, set.reps, load)) {
            note(
                if (load == "bodyweight") "Enter reps before logging this set."
                else "Enter weight and reps before logging this set.",
            )
            return
        }
        mutate { current ->
            current.patchSession(sessionId) { logSet(it, exerciseId, setId, load) }
        }
        setRestUntil(System.currentTimeMillis() + restSeconds.coerceAtLeast(15) * 1000L)
    }

    fun logSetFromWatch(log: WatchLog) {
        val session = state.value.sessions.find { it.id == log.sessionId } ?: return
        val set = session.exercises.find { it.exerciseId == log.exerciseId }?.sets?.find { it.id == log.setId } ?: return
        if (set.completed) return
        val load = state.value.exercise(log.exerciseId)?.load ?: "weight"
        val effectiveWeight = if (log.weightOverride) log.weight else set.weight
        val effectiveReps = if (log.repsOverride) log.reps else set.reps
        if (!setReadyToLog(effectiveWeight, effectiveReps, load)) return
        mutate { current ->
            current.patchSession(log.sessionId) { targetSession ->
                val patched = if (log.weightOverride || log.repsOverride) {
                    targetSession.copy(
                        exercises = mapBlock(targetSession.exercises, log.exerciseId) { block ->
                            block.copy(
                                sets = block.sets.map { item ->
                                    if (item.id != log.setId) item
                                    else item.copy(weight = effectiveWeight, reps = effectiveReps)
                                },
                            )
                        },
                    )
                } else {
                    targetSession
                }
                logSet(patched, log.exerciseId, log.setId, load)
            }
        }
        setRestUntil(System.currentTimeMillis() + log.restSeconds.coerceAtLeast(15) * 1000L)
    }

    fun adjustRestFromWatch(cmd: WatchRestCommand) {
        val next = computeAdjustedRest(restUntil.value, cmd, System.currentTimeMillis())
        setRestUntil(next)
    }

    fun addSet(sessionId: String, exerciseId: String) = mutate { current ->
        current.patchSession(sessionId) { session ->
            session.copy(
                exercises = mapBlock(session.exercises, exerciseId) { block ->
                    val last = block.sets.lastOrNull()
                    block.copy(
                        sets = block.sets + blankSet().copy(
                            weight = last?.weight,
                            reps = last?.reps,
                            rir = last?.rir,
                        ),
                    )
                },
            )
        }
    }

    fun removeSet(sessionId: String, exerciseId: String, setId: String) = mutate { current ->
        current.patchSession(sessionId) { session ->
            session.copy(
                exercises = mapBlock(session.exercises, exerciseId) { block ->
                    block.copy(
                        sets = if (block.sets.size <= 1) block.sets else block.sets.filter { it.id != setId },
                    )
                },
            )
        }
    }

    fun createProgram(fromLateNight: Boolean, name: String?, onCreated: (String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val id = repo.createProgram(fromLateNight, name)
            withContext(Dispatchers.Main) { onCreated(id) }
        }
    }

    fun duplicateProgram(id: String) = mutate { current ->
        val source = current.programs.find { it.id == id } ?: return@mutate current
        current.copy(programs = listOf(cloneProgram(source)) + current.programs)
    }

    fun setArchived(id: String, archived: Boolean) = mutate { current ->
        current.copy(
            programs = current.programs.map { if (it.id == id) it.copy(archived = archived) else it },
            settings = if (archived && current.settings.activeProgramId == id) {
                current.settings.copy(activeProgramId = nextActiveId(current.programs, id))
            } else {
                current.settings
            },
        )
    }

    fun deleteProgram(id: String) = mutate { current ->
        current.copy(
            programs = current.programs.filter { it.id != id },
            settings = if (current.settings.activeProgramId == id) {
                current.settings.copy(activeProgramId = nextActiveId(current.programs, id))
            } else {
                current.settings
            },
        )
    }

    fun setActiveProgram(id: String) = mutate { current ->
        current.copy(settings = current.settings.copy(activeProgramId = id))
    }

    fun updateProgramMeta(id: String, name: String, description: String) = mutate { current ->
        patchProgram(current, id) { program ->
            program.copy(name = name.take(80).ifBlank { program.name }, description = description.take(2000))
        }
    }

    fun addDay(programId: String) = mutate { current ->
        patchProgram(current, programId) { program ->
            program.copy(
                days = program.days + ProgramDay(
                    id = uid("day"),
                    name = "Day ${program.days.size + 1}",
                    focus = "",
                    lowerBodyHeavy = false,
                    exerciseIds = emptyList(),
                ),
            )
        }
    }

    fun updateDay(programId: String, day: ProgramDay) = mutate { current ->
        patchProgram(current, programId) { program ->
            program.copy(
                days = program.days.map { if (it.id == day.id) day.copy(name = day.name.take(80), focus = day.focus.take(160)) else it },
            )
        }
    }

    fun removeDay(programId: String, dayId: String) = mutate { current ->
        patchProgram(current, programId) { program ->
            val days = program.days.filter { it.id != dayId }
            program.copy(
                days = days,
                nextDayIndex = if (days.isEmpty()) 0 else minOf(program.nextDayIndex, days.lastIndex),
            )
        }
    }

    fun moveDay(programId: String, from: Int, to: Int) = mutate { current ->
        patchProgram(current, programId) { it.copy(days = moveItem(it.days, from, to)) }
    }

    fun swapDay(programId: String, left: Int, right: Int) = mutate { current ->
        patchProgram(current, programId) { it.copy(days = swapItem(it.days, left, right)) }
    }

    fun addExerciseToDay(programId: String, dayId: String, exerciseId: String) = mutate { current ->
        patchProgram(current, programId) { program ->
            program.copy(
                days = program.days.map { day ->
                    if (day.id == dayId && exerciseId !in day.exerciseIds) {
                        day.copy(exerciseIds = day.exerciseIds + exerciseId)
                    } else {
                        day
                    }
                },
            )
        }
    }

    fun removeExerciseFromDay(programId: String, dayId: String, exerciseId: String) = mutate { current ->
        patchProgram(current, programId) { program ->
            program.copy(
                days = program.days.map { day ->
                    if (day.id == dayId) day.copy(exerciseIds = day.exerciseIds.filter { it != exerciseId }) else day
                },
            )
        }
    }

    fun moveExercise(programId: String, dayId: String, from: Int, to: Int) = mutate { current ->
        patchProgram(current, programId) { program ->
            program.copy(
                days = program.days.map { day ->
                    if (day.id == dayId) day.copy(exerciseIds = moveItem(day.exerciseIds, from, to)) else day
                },
            )
        }
    }

    fun swapExercise(programId: String, dayId: String, left: Int, right: Int) = mutate { current ->
        patchProgram(current, programId) { program ->
            program.copy(
                days = program.days.map { day ->
                    if (day.id == dayId) day.copy(exerciseIds = swapItem(day.exerciseIds, left, right)) else day
                },
            )
        }
    }

    fun saveExercise(exercise: Exercise, pendingImage: String?, onSaved: () -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.saveExercise(exercise, pendingImage)
            withContext(Dispatchers.Main) { onSaved() }
        }
    }

    fun deleteExercise(id: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.deleteExercise(id)
            withContext(Dispatchers.Main) { onDeleted() }
        }
    }

    fun updateSettings(patch: (Settings) -> Settings, reschedule: Boolean = false) {
        mutate(reschedule = reschedule) { current ->
            current.copy(settings = patch(current.settings))
        }
    }

    fun exportTo(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val json = repo.exportJson()
            val wrote = getApplication<Application>().contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(json.toByteArray())
                true
            } ?: false
            message.value = if (wrote) "Backup saved." else "Could not write that file."
        }
    }

    fun importFrom(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val text = getApplication<Application>().contentResolver.openInputStream(uri)?.use {
                it.readBytes().toString(Charsets.UTF_8)
            }
            if (text == null) {
                message.value = "Could not read that file."
                return@launch
            }
            val error = repo.importJson(text)
            ReminderScheduler.refresh(getApplication())
            message.value = error ?: "Backup imported. This phone now uses that file."
        }
    }

    suspend fun readPhoto(uri: Uri): String? = withContext(Dispatchers.IO) {
        ImageStore.readAndCompress(getApplication(), uri)
    }

    private fun mutate(reschedule: Boolean = false, block: (Snapshot) -> Snapshot) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.edit(block)
            if (reschedule) ReminderScheduler.refresh(getApplication())
        }
    }

    override fun onCleared() {
        WearBridge.detach()
        super.onCleared()
    }
}

private fun Snapshot.activeProgram(): Program? = programs.find { it.id == settings.activeProgramId }

private fun Snapshot.patchSession(sessionId: String, recipe: (Session) -> Session): Snapshot {
    return copy(sessions = sessions.map { if (it.id == sessionId) recipe(it) else it })
}
