package com.shiftiron.app.wear

import android.app.Application
import android.content.Context
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.shiftiron.app.data.Repository
import com.shiftiron.app.data.ShiftIronDatabase
import com.shiftiron.app.data.logSet as applyLoggedSet
import com.shiftiron.app.data.setReadyToLog
import com.shiftiron.app.data.toModel
import com.shiftiron.app.domain.dayAt
import com.shiftiron.app.domain.mapBlock
import com.shiftiron.app.domain.nowIso
import com.shiftiron.app.domain.restSecondsFor
import com.shiftiron.app.domain.todayIso
import com.shiftiron.app.model.Session
import com.shiftiron.app.ui.AppState
import com.shiftiron.sync.WatchExercise
import com.shiftiron.sync.WatchFinishCommand
import com.shiftiron.sync.WatchLog
import com.shiftiron.sync.WatchRestCommand
import com.shiftiron.sync.WatchSet
import com.shiftiron.sync.WatchWorkout
import com.shiftiron.sync.WearPaths
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

object WearBridge {
    val latest = MutableStateFlow(WatchWorkout())

    private val io = CoroutineScope(Dispatchers.IO)
    private val gate = Mutex()
    private var onLog: ((WatchLog) -> Unit)? = null
    private var onRest: ((WatchRestCommand) -> Unit)? = null
    private var onStart: (() -> Unit)? = null
    private var onFinish: ((String) -> Unit)? = null
    private var collectJob: Job? = null
    private var trackedId: String? = null
    private var healthKey = ""
    private var healthSessionId: String? = null
    private var healthBits = HealthBits()
    private var lastHealthAttempt = 0L
    @Volatile private var lastState: AppState? = null
    @Volatile private var lastRest: Long? = null
    @Volatile private var lastPushed: WatchWorkout? = null

    fun attach(
        app: Application,
        state: StateFlow<AppState>,
        restUntil: StateFlow<Long?>,
        scope: CoroutineScope,
        onLogSet: (WatchLog) -> Unit,
        onRestAdjust: (WatchRestCommand) -> Unit,
        onStartSession: () -> Unit,
        onFinishSession: (String) -> Unit,
    ) {
        onLog = onLogSet
        onRest = onRestAdjust
        onStart = onStartSession
        onFinish = onFinishSession
        if (trackedId == null) trackedId = WearPrefs.tracked(app)
        collectJob?.cancel()
        collectJob = scope.launch {
            launch {
                combine(state, restUntil) { snapshot, rest -> snapshot to rest }.collect { (snapshot, rest) ->
                    publish(app, snapshot, rest)
                }
            }
            while (isActive) {
                delay(30_000)
                val snapshot = lastState ?: continue
                if (snapshot.activeSession != null) publish(app, snapshot, lastRest)
            }
        }
    }

    fun restoreRest(app: Application, restUntil: StateFlow<Long?>, apply: (Long) -> Unit) {
        val saved = WearPrefs.restUntil(app)
        if (saved != null && saved > System.currentTimeMillis() && restUntil.value == null) {
            apply(saved)
        }
    }

    fun detach() {
        onLog = null
        onRest = null
        onStart = null
        onFinish = null
        collectJob?.cancel()
        collectJob = null
    }

    fun onWatchLog(context: Context, log: WatchLog) {
        val current = latest.value
        if (current.sessionId.isNotBlank() && current.sessionId != log.sessionId) return
        val known = current.exercises.find { it.id == log.exerciseId }?.sets?.find { it.id == log.setId }
        if (known?.completed == true) return
        val handler = onLog
        if (handler != null) {
            handler(log)
            return
        }
        io.launch { logFromDisk(context.applicationContext, log) }
    }

    fun onRestAdjust(context: Context, cmd: WatchRestCommand) {
        val handler = onRest
        if (handler != null) {
            handler(cmd)
            return
        }
        io.launch { adjustRestFromDisk(context.applicationContext, cmd) }
    }

    fun onStartSession(context: Context) {
        val handler = onStart
        if (handler != null) {
            handler()
            return
        }
        io.launch { startFromDisk(context.applicationContext) }
    }

    fun onFinishSession(context: Context, cmd: WatchFinishCommand) {
        val handler = onFinish
        if (handler != null) {
            handler(cmd.sessionId)
            return
        }
        io.launch { finishFromDisk(context.applicationContext, cmd.sessionId) }
    }

    fun onRefresh(context: Context) {
        io.launch {
            val state = lastState
            if (collectJob?.isActive == true && state != null) {
                publish(context.applicationContext, state, lastRest, forcePush = true)
            } else {
                publishFromDisk(context.applicationContext, forcePush = true)
            }
        }
    }

    private suspend fun logFromDisk(context: Context, log: WatchLog) {
        val repo = Repository(context, ShiftIronDatabase.get(context))
        var logged = false
        repo.edit { current ->
            val session = current.sessions.find { it.id == log.sessionId && !it.completed } ?: return@edit current
            val set = session.exercises
                .find { it.exerciseId == log.exerciseId }
                ?.sets
                ?.find { it.id == log.setId }
            val load = current.exercises.find { it.id == log.exerciseId }?.load ?: "weight"
            val effectiveWeight = if (log.weightOverride) log.weight else set?.weight
            val effectiveReps = if (log.repsOverride) log.reps else set?.reps
            if (set == null || set.completed || !setReadyToLog(effectiveWeight, effectiveReps, load)) return@edit current
            logged = true
            current.copy(
                sessions = current.sessions.map { item ->
                    if (item.id != log.sessionId) item
                    else {
                        val patched = if (log.weightOverride || log.repsOverride) {
                            item.copy(
                                exercises = mapBlock(item.exercises, log.exerciseId) { block ->
                                    block.copy(
                                        sets = block.sets.map { target ->
                                            if (target.id != log.setId) target
                                            else target.copy(
                                                weight = effectiveWeight,
                                                reps = effectiveReps,
                                            )
                                        },
                                    )
                                },
                            )
                        } else {
                            item
                        }
                        applyLoggedSet(patched, log.exerciseId, log.setId, load)
                    }
                },
            )
        }
        if (logged) {
            val until = System.currentTimeMillis() + log.restSeconds.coerceAtLeast(15) * 1000L
            WearPrefs.saveRest(context, until)
            com.shiftiron.app.reminder.RestTimerController.schedule(context, until)
        }
        publishFromDisk(context, forcePush = true)
    }

    private suspend fun adjustRestFromDisk(context: Context, cmd: WatchRestCommand) {
        val now = System.currentTimeMillis()
        val next = computeAdjustedRest(WearPrefs.restUntil(context), cmd, now)
        WearPrefs.saveRest(context, next)
        com.shiftiron.app.reminder.RestTimerController.schedule(context, next)
        publishFromDisk(context, forcePush = true)
    }

    private suspend fun startFromDisk(context: Context) {
        val repo = Repository(context, ShiftIronDatabase.get(context))
        repo.ensureSeeded()
        repo.startSession()
        publishFromDisk(context, forcePush = true)
    }

    private suspend fun finishFromDisk(context: Context, sessionId: String) {
        val repo = Repository(context, ShiftIronDatabase.get(context))
        repo.edit { current ->
            val session = current.sessions.find { it.id == sessionId && !it.completed } ?: return@edit current
            val finished = session.copy(completed = true, finishedAt = nowIso())
            current.copy(
                sessions = current.sessions.map { if (it.id == sessionId) finished else it },
                programs = current.programs.map { program ->
                    if (program.id != session.programId || program.days.isEmpty()) program
                    else if (dayAt(program)?.id != session.dayId) program
                    else program.copy(nextDayIndex = (program.nextDayIndex + 1) % program.days.size)
                },
                settings = if (current.settings.activeSessionId == sessionId) {
                    current.settings.copy(activeSessionId = null)
                } else {
                    current.settings
                },
            )
        }
        WearPrefs.saveRest(context, null)
        com.shiftiron.app.reminder.RestTimerController.cancel(context)
        publishFromDisk(context, forcePush = true)
    }

    private suspend fun publishFromDisk(context: Context, forcePush: Boolean = false) {
        val repo = Repository(context, ShiftIronDatabase.get(context))
        val snapshot = repo.read()
        val fuel = ShiftIronDatabase.get(context).fuel().forDate(todayIso())?.toModel()
        val state = AppState(
            ready = true,
            exercises = snapshot.exercises,
            programs = snapshot.programs,
            sessions = snapshot.sessions,
            settings = snapshot.settings,
            fuelToday = fuel,
        )
        publish(context, state, WearPrefs.restUntil(context), forcePush = forcePush)
    }

    private suspend fun publish(
        context: Context,
        state: AppState,
        restUntil: Long?,
        forcePush: Boolean = false,
    ) {
        withContext(Dispatchers.IO) {
            gate.withLock {
                if (!state.ready) return@withLock
                lastState = state
                lastRest = restUntil
                WearPrefs.saveRest(context, restUntil)
                if (trackedId == null) trackedId = WearPrefs.tracked(context)
                val active = state.activeSession
                val previous = trackedId
                if (previous != null && state.sessions.none { it.id == previous }) {
                    SamsungHealthShare.delete(context, previous)
                    trackedId = null
                    WearPrefs.saveTracked(context, null)
                    healthKey = ""
                    healthBits = HealthBits()
                    healthSessionId = null
                }
                val session = when {
                    active != null -> active.also {
                        trackedId = it.id
                        WearPrefs.saveTracked(context, it.id)
                    }
                    else -> trackedId?.let { id ->
                        state.sessions.find { it.id == id && it.completed && recent(it) }
                    }
                }
                if (session == null) {
                    val idle = describeIdle(state)
                    if (forcePush || idle != lastPushed) {
                        lastPushed = idle
                        latest.value = idle
                        push(context, idle)
                    }
                    return@withLock
                }
                var workout = describe(state, session, live = active != null, restUntil = restUntil)
                val shouldWrite = session.completed || session.exercises.any { block -> block.sets.any { it.completed } }
                val key = "${session.id}|$shouldWrite|${session.completed}|${workout.completedSets}|${session.finishedAt}"
                if (session.id != healthSessionId) {
                    healthBits = HealthBits()
                    healthSessionId = session.id
                    healthKey = ""
                }
                val due = key != healthKey || System.currentTimeMillis() - lastHealthAttempt > 30_000
                if (due) {
                    val names = state.exercises.associate { it.id to it.name }
                    healthBits = SamsungHealthShare.sync(context, session, names, shouldWrite)
                    healthKey = key
                    lastHealthAttempt = System.currentTimeMillis()
                }
                workout = workout.withHealth(
                    written = healthBits.written,
                    heartRateMin = healthBits.heartRateMin,
                    heartRateMax = healthBits.heartRateMax,
                    heartRateAvg = healthBits.heartRateAvg,
                    caloriesKcal = healthBits.caloriesKcal,
                )
                if (!forcePush && workout == lastPushed) return@withLock
                lastPushed = workout
                latest.value = workout
                push(context, workout)
            }
        }
    }

    private suspend fun push(context: Context, workout: WatchWorkout) {
        runCatching {
            val request = PutDataMapRequest.create(WearPaths.WORKOUT).apply {
                dataMap.putString(WearPaths.PAYLOAD, workout.toJson())
            }.asPutDataRequest().setUrgent()
            Wearable.getDataClient(context).putDataItem(request).await()
        }
    }

    private fun describeIdle(state: AppState): WatchWorkout {
        val next = state.nextDay
        val program = state.activeProgram
        return WatchWorkout(
            nextDayName = next?.name.orEmpty(),
            nextProgramName = program?.name.orEmpty(),
            nextExerciseCount = next?.exerciseIds?.size ?: 0,
        )
    }

    private fun describe(state: AppState, session: Session, live: Boolean, restUntil: Long?): WatchWorkout {
        val block = session.exercises.firstOrNull { exercise -> exercise.sets.any { !it.completed } }
            ?: session.exercises.lastOrNull()
        val openIndex = block?.sets?.indexOfFirst { !it.completed } ?: -1
        val setIndex = when {
            block == null || block.sets.isEmpty() -> -1
            openIndex >= 0 -> openIndex
            else -> block.sets.lastIndex
        }
        val set = if (block != null && setIndex >= 0) block.sets[setIndex] else null
        val template = block?.let { state.exercise(it.exerciseId) }
        val restSeconds = if (block == null) {
            state.settings.restSeconds
        } else {
            restSecondsFor(
                template?.name ?: block.name,
                template?.equipment.orEmpty(),
                template?.restSeconds ?: state.settings.restSeconds,
                state.fuelToday,
                session.shiftLoad,
            )
        }
        val exercises = session.exercises.map { exercise ->
            val info = state.exercise(exercise.exerciseId)
            val name = info?.name ?: exercise.name
            val exRest = restSecondsFor(
                name,
                info?.equipment.orEmpty(),
                info?.restSeconds ?: state.settings.restSeconds,
                state.fuelToday,
                session.shiftLoad,
            )
            WatchExercise(
                id = exercise.exerciseId,
                name = name,
                load = info?.load ?: "weight",
                repRange = info?.repRange.orEmpty(),
                equipment = info?.equipment.orEmpty(),
                restSeconds = exRest,
                diagramId = info?.diagramId.orEmpty(),
                muscles = info?.muscles.orEmpty(),
                cues = info?.cues.orEmpty(),
                sets = exercise.sets.map { item ->
                    WatchSet(id = item.id, weight = item.weight, reps = item.reps, completed = item.completed)
                },
            )
        }
        val completedSets = session.exercises.sumOf { exercise -> exercise.sets.count { it.completed } }
        val totalSets = session.exercises.sumOf { it.sets.size }
        val startedAtEpoch = runCatching { Instant.parse(session.startedAt).toEpochMilli() }.getOrDefault(0L)
        val next = state.nextDay
        val program = state.activeProgram
        return WatchWorkout(
            active = live,
            finished = session.completed,
            sessionId = session.id,
            dayName = session.dayName,
            programName = session.programName,
            exerciseId = block?.exerciseId.orEmpty(),
            exerciseName = template?.name ?: block?.name.orEmpty(),
            load = template?.load ?: "weight",
            repRange = template?.repRange.orEmpty(),
            targetRir = "1–2 RIR",
            equipment = template?.equipment.orEmpty(),
            diagramId = template?.diagramId.orEmpty(),
            muscles = template?.muscles.orEmpty(),
            cues = template?.cues.orEmpty(),
            setId = set?.id.orEmpty(),
            setNumber = if (setIndex >= 0) setIndex + 1 else 0,
            setCount = block?.sets?.size ?: 0,
            weight = set?.weight,
            reps = set?.reps,
            completedSets = completedSets,
            totalSets = totalSets,
            restUntilEpoch = restUntil?.takeIf { it > System.currentTimeMillis() } ?: 0L,
            restSeconds = restSeconds,
            startedAtEpoch = startedAtEpoch,
            canLog = live && set != null && !set.completed,
            nextDayName = next?.name.orEmpty(),
            nextProgramName = program?.name.orEmpty(),
            nextExerciseCount = next?.exerciseIds?.size ?: 0,
            exercises = exercises,
        )
    }

    private fun recent(session: Session): Boolean {
        val raw = session.finishedAt ?: session.startedAt
        val instant = runCatching { Instant.parse(raw) }.getOrNull() ?: return false
        return !instant.isBefore(Instant.now().minus(18, ChronoUnit.HOURS))
    }
}

internal fun computeAdjustedRest(currentUntil: Long?, cmd: WatchRestCommand, nowEpoch: Long): Long? {
    if (cmd.skip) return null
    val base = currentUntil?.takeIf { it > nowEpoch } ?: nowEpoch
    val updated = base + cmd.deltaSeconds * 1000L
    return updated.takeIf { it > nowEpoch }
}

private object WearPrefs {
    private const val PREFS = "shiftiron_wear"
    private const val REST = "rest_until"
    private const val TRACKED = "tracked_session"

    fun restUntil(context: Context): Long? {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(REST, 0L).takeIf { it > 0L }
    }

    fun saveRest(context: Context, until: Long?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(REST, until ?: 0L).apply()
    }

    fun tracked(context: Context): String? {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(TRACKED, null)?.takeIf { it.isNotBlank() }
    }

    fun saveTracked(context: Context, id: String?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(TRACKED, id.orEmpty()).apply()
    }
}
