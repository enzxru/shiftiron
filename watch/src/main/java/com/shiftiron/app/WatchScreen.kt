package com.shiftiron.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.AutoCenteringParams
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.rotary.rotaryScrollable
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.CircularProgressIndicator
import androidx.wear.compose.material.CompactChip
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TimeText
import androidx.wear.compose.material.Vignette
import androidx.wear.compose.material.VignettePosition
import com.shiftiron.sync.WatchExercise
import com.shiftiron.sync.WatchLog
import com.shiftiron.sync.WatchSet
import com.shiftiron.sync.WatchWorkout
import com.shiftiron.sync.formatWatchLoad
import com.shiftiron.sync.trimWatchNumber
import com.shiftiron.sync.watchSetReadyToLog
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Cyan = Color(0xFF00D4FF)
private val OnCyan = Color(0xFF041820)
private val Ok = Color(0xFF3DDC97)
private val OnOk = Color(0xFF052014)
private val Amber = Color(0xFFF5A623)
private val Ink = Color(0xFFE7EEF5)
private val Muted = Color(0xFF93A1B2)
private val Obsidian = Color(0xFF0E1116)
private val CardBg = Color(0xFF161B22)
private val CardBgAlt = Color(0xFF1C232D)
private val CardBorder = Color(0xFF252D3A)

private val WATCH_MUSCLE_LABEL = mapOf(
    "quads" to "Quads",
    "hamstrings" to "Hamstrings",
    "glutes" to "Glutes",
    "calves" to "Calves",
    "chest" to "Chest",
    "lats" to "Lats",
    "upper-back" to "Upper Back",
    "shoulders" to "Shoulders",
    "biceps" to "Biceps",
    "triceps" to "Triceps",
    "core" to "Core",
    "adductors" to "Adductors",
    "abductors" to "Abductors",
)

private sealed interface WatchView {
    data object Home : WatchView
    data class Form(val exerciseId: String) : WatchView
    data object Exercises : WatchView
    data object ConfirmFinish : WatchView
}

private data class ActiveTarget(
    val exerciseId: String,
    val exerciseName: String,
    val load: String,
    val repRange: String,
    val targetRir: String,
    val equipment: String,
    val restSeconds: Int,
    val diagramId: String,
    val muscles: List<String>,
    val cues: List<String>,
    val set: WatchSet?,
    val setNumber: Int,
    val setCount: Int,
)

@Composable
fun ShiftIronWatch() {
    val context = LocalContext.current
    val workout by WatchStore.workout.collectAsStateWithLifecycle()
    val connection by WatchStore.connection.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var view by remember { mutableStateOf<WatchView>(WatchView.Home) }
    var selectedExerciseId by remember(workout.sessionId) { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }

    val target = remember(workout, selectedExerciseId) { resolveTarget(workout, selectedExerciseId) }
    val restLeft = rememberRest(workout.restUntilEpoch)
    val elapsedMin = rememberElapsedMinutes(workout.startedAtEpoch, workout.active)

    // Draft weight/reps for the currently targeted set
    var draftWeight by remember(target.set?.id) { mutableStateOf(target.set?.weight) }
    var draftReps by remember(target.set?.id) { mutableStateOf(target.set?.reps) }
    var weightTouched by remember(target.set?.id) { mutableStateOf(false) }
    var repsTouched by remember(target.set?.id) { mutableStateOf(false) }

    // Keep draft synced with phone updates unless user actively edited this exact set on watch
    LaunchedEffect(target.set?.id, target.set?.weight, target.set?.reps) {
        if (!weightTouched) draftWeight = target.set?.weight
        if (!repsTouched) draftReps = target.set?.reps
    }

    LaunchedEffect(target.set?.id, workout.completedSets, workout.active, workout.finished) {
        busy = false
        note = null
        if (!workout.active && view != WatchView.Home) {
            view = WatchView.Home
        }
    }

    // Clear manual exercise override once that exercise is finished
    LaunchedEffect(workout.exercises, selectedExerciseId) {
        val sel = selectedExerciseId ?: return@LaunchedEffect
        val ex = workout.exercises.find { it.id == sel }
        if (ex == null || ex.sets.none { !it.completed }) {
            selectedExerciseId = null
        }
    }

    DisposableEffect(Unit) {
        val listener = WatchLink.listen(context)
        onDispose { WatchLink.stop(context, listener) }
    }
    LaunchedEffect(Unit) { WatchLink.open(context) }

    BackHandler(enabled = view != WatchView.Home) {
        view = WatchView.Home
    }

    MaterialTheme(
        colors = MaterialTheme.colors.copy(
            primary = Cyan,
            onPrimary = OnCyan,
            background = Obsidian,
            onBackground = Ink,
            surface = CardBg,
            onSurface = Ink,
        ),
    ) {
        when (val current = view) {
            WatchView.Home -> WatchHomeScreen(
                workout = workout,
                target = target,
                connection = connection,
                restLeft = restLeft,
                elapsedMin = elapsedMin,
                draftWeight = draftWeight,
                draftReps = draftReps,
                busy = busy,
                note = note,
                onWeightDelta = { delta ->
                    buzzTick(context)
                    weightTouched = true
                    val base = draftWeight ?: if (target.load == "bodyweight") 0.0 else if (delta > 0) 20.0 else 0.0
                    val next = (base + delta).coerceAtLeast(0.0)
                    draftWeight = if (target.load == "bodyweight" && next <= 0.0) null else next
                },
                onRepsDelta = { delta ->
                    buzzTick(context)
                    repsTouched = true
                    val base = draftReps ?: if (delta > 0) 9.0 else 1.0
                    draftReps = (base + delta).coerceAtLeast(1.0)
                },
                onLogSet = {
                    val activeSet = target.set ?: return@WatchHomeScreen
                    busy = true
                    note = null
                    buzzSuccess(context)
                    scope.launch {
                        val err = WatchLink.log(
                            context,
                            WatchLog(
                                sessionId = workout.sessionId,
                                exerciseId = target.exerciseId,
                                setId = activeSet.id,
                                restSeconds = target.restSeconds,
                                weight = draftWeight,
                                reps = draftReps,
                                weightOverride = weightTouched,
                                repsOverride = repsTouched,
                            ),
                        )
                        if (err != null) {
                            note = err
                            busy = false
                        }
                    }
                },
                onAdjustRest = { delta, skip ->
                    buzzTick(context)
                    scope.launch {
                        val err = WatchLink.adjustRest(context, deltaSeconds = delta, skip = skip)
                        if (err != null) note = err
                    }
                },
                onStartSession = {
                    busy = true
                    note = null
                    buzzSuccess(context)
                    scope.launch {
                        val err = WatchLink.startSession(context)
                        if (err != null) {
                            note = err
                            busy = false
                        }
                    }
                },
                onOpenForm = {
                    if (target.exerciseId.isNotBlank()) view = WatchView.Form(target.exerciseId)
                },
                onOpenExercises = { view = WatchView.Exercises },
                onRequestFinish = { view = WatchView.ConfirmFinish },
                onRefresh = {
                    buzzTick(context)
                    note = null
                    scope.launch {
                        val err = WatchLink.refresh(context)
                        if (err != null) note = err
                    }
                },
            )

            is WatchView.Form -> {
                val ex = workout.exercises.find { it.id == current.exerciseId }
                WatchFormScreen(
                    name = ex?.name ?: target.exerciseName,
                    diagramId = ex?.diagramId?.ifBlank { target.diagramId } ?: target.diagramId,
                    equipment = ex?.equipment ?: target.equipment,
                    repRange = ex?.repRange ?: target.repRange,
                    restSeconds = ex?.restSeconds ?: target.restSeconds,
                    muscles = ex?.muscles?.ifEmpty { target.muscles } ?: target.muscles,
                    cues = ex?.cues?.ifEmpty { target.cues } ?: target.cues,
                    onBack = { view = WatchView.Home },
                )
            }

            WatchView.Exercises -> WatchExercisesScreen(
                workout = workout,
                selectedExerciseId = target.exerciseId,
                onSelect = { exercise ->
                    buzzTick(context)
                    if (exercise.sets.any { !it.completed }) {
                        selectedExerciseId = exercise.id
                        view = WatchView.Home
                    } else {
                        view = WatchView.Form(exercise.id)
                    }
                },
                onBack = { view = WatchView.Home },
            )

            WatchView.ConfirmFinish -> WatchConfirmFinishScreen(
                workout = workout,
                busy = busy,
                note = note,
                onConfirm = {
                    busy = true
                    note = null
                    buzzSuccess(context)
                    scope.launch {
                        val err = WatchLink.finishSession(context, workout.sessionId)
                        if (err != null) {
                            note = err
                            busy = false
                        } else {
                            view = WatchView.Home
                        }
                    }
                },
                onCancel = { view = WatchView.Home },
            )
        }
    }
}

@Composable
private fun WatchHomeScreen(
    workout: WatchWorkout,
    target: ActiveTarget,
    connection: WatchConnection,
    restLeft: Int,
    elapsedMin: Int,
    draftWeight: Double?,
    draftReps: Double?,
    busy: Boolean,
    note: String?,
    onWeightDelta: (Double) -> Unit,
    onRepsDelta: (Double) -> Unit,
    onLogSet: () -> Unit,
    onAdjustRest: (Int, Boolean) -> Unit,
    onStartSession: () -> Unit,
    onOpenForm: () -> Unit,
    onOpenExercises: () -> Unit,
    onRequestFinish: () -> Unit,
    onRefresh: () -> Unit,
) {
    val listState = rememberScalingLazyListState()
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }

    Scaffold(
        modifier = Modifier.fillMaxSize().background(Obsidian),
        timeText = { TimeText() },
        vignette = { Vignette(vignettePosition = VignettePosition.TopAndBottom) },
        positionIndicator = { PositionIndicator(scalingLazyListState = listState) },
    ) {
        ScalingLazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .rotaryScrollable(
                    behavior = RotaryScrollableDefaults.behavior(scrollableState = listState),
                    focusRequester = focusRequester,
                ),
            state = listState,
            autoCentering = AutoCenteringParams(itemIndex = 0),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 30.dp, bottom = 44.dp),
        ) {
            when {
                !workout.active && !workout.finished -> {
                    item {
                        Text(
                            text = "SHIFTIRON",
                            color = Cyan,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.2.sp,
                        )
                    }
                    item {
                        WatchCard {
                            Text(
                                text = workout.nextDayName.ifBlank { "No active session" },
                                color = Ink,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val sub = buildString {
                                if (workout.nextProgramName.isNotBlank()) append(workout.nextProgramName)
                                if (workout.nextExerciseCount > 0) {
                                    if (isNotEmpty()) append(" · ")
                                    append("${workout.nextExerciseCount} exercises")
                                }
                            }.ifBlank { "Start from your watch or phone." }
                            Text(
                                text = sub,
                                color = Muted,
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    item {
                        PrimaryPillButton(
                            label = if (busy) "Starting…" else "Start workout",
                            color = Cyan,
                            contentColor = OnCyan,
                            enabled = !busy,
                            onClick = onStartSession,
                        )
                    }
                    if (!note.isNullOrBlank()) {
                        item { NoteBanner(note) }
                    }
                    item { ConnectionFooter(connection = connection, onRefresh = onRefresh) }
                }

                workout.finished && !workout.active -> {
                    item {
                        StatusBadge(text = "✓ SESSION SAVED", color = Ok)
                    }
                    item {
                        WatchCard(borderColor = Ok.copy(alpha = 0.45f)) {
                            Text(
                                text = workout.dayName.ifBlank { "Workout" },
                                color = Ink,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (workout.totalSets > 0) {
                                Text(
                                    text = "${workout.completedSets}/${workout.totalSets} sets logged",
                                    color = Ok,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                            healthRows(workout).forEach { line ->
                                Text(
                                    text = line,
                                    color = Muted,
                                    fontSize = 11.sp,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                    if (workout.nextDayName.isNotBlank()) {
                        item {
                            Text(
                                text = "Next up: ${workout.nextDayName}",
                                color = Muted,
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    item { ConnectionFooter(connection = connection, onRefresh = onRefresh) }
                }

                else -> {
                    // 1. Session header + progress bar
                    item {
                        SessionProgressHeader(
                            dayName = workout.dayName.ifBlank { "Workout" },
                            completedSets = workout.completedSets,
                            totalSets = workout.totalSets,
                            elapsedMin = elapsedMin,
                        )
                    }

                    // 2. Active Rest Timer card (pinned right under header while resting)
                    if (restLeft > 0) {
                        item {
                            RestTimerCard(
                                restLeft = restLeft,
                                restTotal = max(target.restSeconds, restLeft),
                                onMinus15 = { onAdjustRest(-15, false) },
                                onPlus30 = { onAdjustRest(30, false) },
                                onSkip = { onAdjustRest(0, true) },
                            )
                        }
                    }

                    // 3. Active set logging card OR All-sets-done prompt
                    val activeSet = target.set
                    val allDone = workout.totalSets > 0 && workout.completedSets >= workout.totalSets
                    if (activeSet != null && !activeSet.completed) {
                        item {
                            ActiveExerciseCard(
                                target = target,
                                draftWeight = draftWeight,
                                draftReps = draftReps,
                                busy = busy,
                                onWeightDelta = onWeightDelta,
                                onRepsDelta = onRepsDelta,
                                onLogSet = onLogSet,
                            )
                        }
                    } else if (allDone) {
                        item {
                            WatchCard(borderColor = Ok.copy(alpha = 0.5f)) {
                                Text(
                                    text = "✓ All sets complete",
                                    color = Ok,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    text = "${workout.completedSets}/${workout.totalSets} logged",
                                    color = Muted,
                                    fontSize = 11.sp,
                                )
                            }
                        }
                        item {
                            PrimaryPillButton(
                                label = "Finish & save",
                                color = Ok,
                                contentColor = OnOk,
                                enabled = !busy,
                                onClick = onRequestFinish,
                            )
                        }
                    }

                    if (!note.isNullOrBlank()) {
                        item { NoteBanner(note) }
                    }

                    // 4. Secondary navigation chips
                    if (target.exerciseId.isNotBlank()) {
                        item {
                            SecondaryWatchChip(
                                title = "Form & diagram",
                                subtitle = target.equipment.ifBlank { "Animated cues" },
                                accent = Cyan,
                                onClick = onOpenForm,
                            )
                        }
                    }
                    if (workout.exercises.isNotEmpty()) {
                        item {
                            val doneEx = workout.exercises.count { ex -> ex.sets.isNotEmpty() && ex.sets.all { it.completed } }
                            SecondaryWatchChip(
                                title = "Exercises",
                                subtitle = "$doneEx/${workout.exercises.size} done · switch",
                                accent = if (doneEx == workout.exercises.size) Ok else Cyan,
                                onClick = onOpenExercises,
                            )
                        }
                    }
                    if (!allDone) {
                        item {
                            SecondaryWatchChip(
                                title = "Finish workout",
                                subtitle = "Save session",
                                accent = Ok,
                                onClick = onRequestFinish,
                            )
                        }
                    }

                    // 5. Health stats & connection footer
                    val health = healthRows(workout)
                    if (health.isNotEmpty()) {
                        item {
                            WatchCard {
                                health.forEach { line ->
                                    Text(
                                        text = line,
                                        color = Muted,
                                        fontSize = 11.sp,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }
                    item { ConnectionFooter(connection = connection, onRefresh = onRefresh) }
                }
            }
        }
    }
}

@Composable
private fun SessionProgressHeader(
    dayName: String,
    completedSets: Int,
    totalSets: Int,
    elapsedMin: Int,
) {
    val allDone = totalSets > 0 && completedSets >= totalSets
    val progress = if (totalSets > 0) (completedSets.toFloat() / totalSets.toFloat()).coerceIn(0f, 1f) else 0f
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = buildString {
                append(dayName.uppercase())
                if (elapsedMin > 0) append(" · ${elapsedMin}m")
            },
            color = if (allDone) Ok else Cyan,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        if (totalSets > 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(CardBorder),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (allDone) Ok else Cyan),
                    )
                }
                Text(
                    text = "$completedSets/$totalSets",
                    color = if (allDone) Ok else Muted,
                    fontSize = 10.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }
        }
    }
}

@Composable
private fun RestTimerCard(
    restLeft: Int,
    restTotal: Int,
    onMinus15: () -> Unit,
    onPlus30: () -> Unit,
    onSkip: () -> Unit,
) {
    val progress = (restLeft.toFloat() / restTotal.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    WatchCard(borderColor = Cyan.copy(alpha = 0.5f)) {
        Box(
            modifier = Modifier.size(72.dp),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(
                progress = progress,
                modifier = Modifier.fillMaxSize(),
                indicatorColor = Cyan,
                trackColor = CardBorder,
                strokeWidth = 4.dp,
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "REST",
                    color = Muted,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp,
                )
                Text(
                    text = formatRest(restLeft),
                    color = Cyan,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            MiniPillButton(text = "−15s", modifier = Modifier.weight(1f), onClick = onMinus15)
            MiniPillButton(text = "+30s", modifier = Modifier.weight(1f), onClick = onPlus30)
            MiniPillButton(text = "Skip", modifier = Modifier.weight(1f), accent = Cyan, onClick = onSkip)
        }
    }
}

@Composable
private fun ActiveExerciseCard(
    target: ActiveTarget,
    draftWeight: Double?,
    draftReps: Double?,
    busy: Boolean,
    onWeightDelta: (Double) -> Unit,
    onRepsDelta: (Double) -> Unit,
    onLogSet: () -> Unit,
) {
    val isBodyweight = target.load == "bodyweight"
    val ready = watchSetReadyToLog(draftWeight, draftReps, target.load)

    WatchCard {
        Text(
            text = target.exerciseName.ifBlank { "Exercise" },
            color = Ink,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val meta = buildString {
            if (target.setCount > 0) append("Set ${target.setNumber}/${target.setCount}")
            if (target.repRange.isNotBlank()) {
                if (isNotEmpty()) append(" · ")
                append(target.repRange)
            }
            if (isBodyweight) {
                if (isNotEmpty()) append(" · ")
                append("BW")
            }
        }
        if (meta.isNotBlank()) {
            Text(
                text = meta,
                color = Muted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.height(2.dp))

        if (isBodyweight) {
            StepperRow(
                minusLabel = "−1",
                plusLabel = "+1",
                valueLabel = draftReps?.let { "${trimWatchNumber(it)} reps" } ?: "— reps",
                onMinus = { onRepsDelta(-1.0) },
                onPlus = { onRepsDelta(1.0) },
            )
            val addedText = draftWeight?.takeIf { it > 0.0 }?.let { "BW +${trimWatchNumber(it)}" } ?: "BW"
            StepperRow(
                minusLabel = "−5",
                plusLabel = "+5",
                valueLabel = addedText,
                muted = draftWeight == null || draftWeight <= 0.0,
                onMinus = { onWeightDelta(-5.0) },
                onPlus = { onWeightDelta(5.0) },
            )
        } else {
            StepperRow(
                minusLabel = "−5",
                plusLabel = "+5",
                valueLabel = draftWeight?.let { "${trimWatchNumber(it)} lb" } ?: "— lb",
                onMinus = { onWeightDelta(-5.0) },
                onPlus = { onWeightDelta(5.0) },
            )
            StepperRow(
                minusLabel = "−1",
                plusLabel = "+1",
                valueLabel = draftReps?.let { "${trimWatchNumber(it)} reps" } ?: "— reps",
                onMinus = { onRepsDelta(-1.0) },
                onPlus = { onRepsDelta(1.0) },
            )
        }

        Spacer(Modifier.height(2.dp))

        val ctaText = when {
            busy -> "Logging…"
            ready -> {
                val summary = formatWatchLoad(draftWeight, draftReps, target.load)
                if (summary != null) "Log $summary" else "Log set"
            }
            isBodyweight -> "Dial reps first"
            else -> "Dial lb & reps"
        }
        PrimaryPillButton(
            label = ctaText,
            color = if (ready) Cyan else CardBgAlt,
            contentColor = if (ready) OnCyan else Muted,
            enabled = ready && !busy,
            onClick = onLogSet,
        )
    }
}

@Composable
private fun StepperRow(
    minusLabel: String,
    plusLabel: String,
    valueLabel: String,
    muted: Boolean = false,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        StepButton(label = minusLabel, onClick = onMinus)
        Text(
            text = valueLabel,
            modifier = Modifier.weight(1f),
            color = if (muted) Muted else Ink,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
        StepButton(label = plusLabel, onClick = onPlus)
    }
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .width(38.dp)
            .height(30.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(CardBgAlt)
            .border(1.dp, CardBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = Ink,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun MiniPillButton(
    text: String,
    modifier: Modifier = Modifier,
    accent: Color = Ink,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .height(28.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(CardBgAlt)
            .border(1.dp, if (accent == Cyan) Cyan.copy(alpha = 0.45f) else CardBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = accent,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun PrimaryPillButton(
    label: String,
    color: Color,
    contentColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(color)
            .then(if (!enabled) Modifier.border(1.dp, CardBorder, RoundedCornerShape(20.dp)) else Modifier)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = contentColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun SecondaryWatchChip(
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit,
) {
    Chip(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        colors = ChipDefaults.chipColors(
            backgroundColor = CardBg,
            contentColor = Ink,
            secondaryContentColor = Muted,
        ),
        border = ChipDefaults.chipBorder(
            borderStroke = androidx.compose.foundation.BorderStroke(1.dp, CardBorder),
        ),
        icon = {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accent),
            )
        },
        label = {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        secondaryLabel = {
            Text(
                text = subtitle,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    )
}

@Composable
private fun WatchCard(
    borderColor: Color = CardBorder,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CardBg)
            .border(1.dp, borderColor, RoundedCornerShape(16.dp))
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        content()
    }
}

@Composable
private fun StatusBadge(text: String, color: Color) {
    Text(
        text = text,
        color = color,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
private fun NoteBanner(text: String) {
    Text(
        text = text,
        color = Amber,
        fontSize = 11.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Amber.copy(alpha = 0.12f))
            .border(1.dp, Amber.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
    )
}

@Composable
private fun ConnectionFooter(
    connection: WatchConnection,
    onRefresh: () -> Unit,
) {
    val (dotColor, label) = when (connection) {
        WatchConnection.CONNECTED -> Ok to "Phone linked"
        WatchConnection.SYNCING -> Cyan to "Syncing…"
        WatchConnection.OFFLINE -> Amber to "Phone offline"
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(dotColor))
            Text(text = label, color = Muted, fontSize = 10.sp)
        }
        CompactChip(
            onClick = onRefresh,
            colors = ChipDefaults.chipColors(backgroundColor = CardBgAlt, contentColor = Ink),
            label = { Text("Sync", fontSize = 11.sp) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WatchFormScreen(
    name: String,
    diagramId: String,
    equipment: String,
    repRange: String,
    restSeconds: Int,
    muscles: List<String>,
    cues: List<String>,
    onBack: () -> Unit,
) {
    val listState = rememberScalingLazyListState()
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }

    Scaffold(
        modifier = Modifier.fillMaxSize().background(Obsidian),
        timeText = { TimeText() },
        vignette = { Vignette(vignettePosition = VignettePosition.TopAndBottom) },
        positionIndicator = { PositionIndicator(scalingLazyListState = listState) },
    ) {
        ScalingLazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .rotaryScrollable(
                    behavior = RotaryScrollableDefaults.behavior(scrollableState = listState),
                    focusRequester = focusRequester,
                ),
            state = listState,
            autoCentering = AutoCenteringParams(itemIndex = 0),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 30.dp, bottom = 44.dp),
        ) {
            item {
                Text(
                    text = name.ifBlank { "Form" },
                    color = Ink,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            item {
                WatchPoseDiagram(diagramId = diagramId.ifBlank { "generic" })
            }
            if (muscles.isNotEmpty()) {
                item {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        muscles.forEach { key ->
                            Text(
                                text = WATCH_MUSCLE_LABEL[key] ?: key.replaceFirstChar { it.uppercase() },
                                color = Cyan,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Cyan.copy(alpha = 0.14f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
            val meta = listOfNotNull(
                equipment.takeIf { it.isNotBlank() },
                repRange.takeIf { it.isNotBlank() }?.let { "$it reps" },
                "${restSeconds}s rest",
            ).joinToString(" · ")
            if (meta.isNotBlank()) {
                item {
                    Text(
                        text = meta,
                        color = Muted,
                        fontSize = 10.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            if (cues.isNotEmpty()) {
                item {
                    WatchCard {
                        Text(
                            text = "FORM CUES",
                            color = Cyan,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.sp,
                        )
                        cues.forEachIndexed { idx, cue ->
                            Text(
                                text = "${idx + 1}. $cue",
                                color = Ink,
                                fontSize = 11.sp,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Start,
                            )
                        }
                    }
                }
            }
            item {
                CompactChip(
                    onClick = onBack,
                    colors = ChipDefaults.chipColors(backgroundColor = CardBgAlt, contentColor = Ink),
                    label = { Text("Back", fontSize = 11.sp) },
                )
            }
        }
    }
}

@Composable
private fun WatchExercisesScreen(
    workout: WatchWorkout,
    selectedExerciseId: String,
    onSelect: (WatchExercise) -> Unit,
    onBack: () -> Unit,
) {
    val listState = rememberScalingLazyListState()
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }

    Scaffold(
        modifier = Modifier.fillMaxSize().background(Obsidian),
        timeText = { TimeText() },
        vignette = { Vignette(vignettePosition = VignettePosition.TopAndBottom) },
        positionIndicator = { PositionIndicator(scalingLazyListState = listState) },
    ) {
        ScalingLazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .rotaryScrollable(
                    behavior = RotaryScrollableDefaults.behavior(scrollableState = listState),
                    focusRequester = focusRequester,
                ),
            state = listState,
            autoCentering = AutoCenteringParams(itemIndex = 0),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 30.dp, bottom = 44.dp),
        ) {
            item {
                Text(
                    text = "EXERCISES · ${workout.completedSets}/${workout.totalSets}",
                    color = Cyan,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp,
                )
            }
            items(workout.exercises, key = { it.id }) { exercise ->
                val done = exercise.sets.count { it.completed }
                val total = exercise.sets.size
                val isComplete = total > 0 && done >= total
                val isSelected = exercise.id == selectedExerciseId
                val border = when {
                    isSelected -> Cyan
                    isComplete -> Ok.copy(alpha = 0.45f)
                    else -> CardBorder
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(CardBg)
                        .border(1.dp, border, RoundedCornerShape(14.dp))
                        .clickable { onSelect(exercise) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = if (isComplete) "✓ ${exercise.name}" else exercise.name,
                        color = if (isComplete) Ok else Ink,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val detail = buildString {
                        append("$done/$total sets")
                        if (exercise.repRange.isNotBlank()) append(" · ${exercise.repRange}")
                        if (exercise.load == "bodyweight") append(" · BW")
                    }
                    Text(
                        text = detail,
                        color = if (isSelected) Cyan else Muted,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            item {
                CompactChip(
                    onClick = onBack,
                    colors = ChipDefaults.chipColors(backgroundColor = CardBgAlt, contentColor = Ink),
                    label = { Text("Back", fontSize = 11.sp) },
                )
            }
        }
    }
}

@Composable
private fun WatchConfirmFinishScreen(
    workout: WatchWorkout,
    busy: Boolean,
    note: String?,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    val listState = rememberScalingLazyListState()
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }
    val allDone = workout.totalSets > 0 && workout.completedSets >= workout.totalSets

    Scaffold(
        modifier = Modifier.fillMaxSize().background(Obsidian),
        timeText = { TimeText() },
        vignette = { Vignette(vignettePosition = VignettePosition.TopAndBottom) },
        positionIndicator = { PositionIndicator(scalingLazyListState = listState) },
    ) {
        ScalingLazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .rotaryScrollable(
                    behavior = RotaryScrollableDefaults.behavior(scrollableState = listState),
                    focusRequester = focusRequester,
                ),
            state = listState,
            autoCentering = AutoCenteringParams(itemIndex = 0),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 32.dp, bottom = 40.dp),
        ) {
            item {
                Text(
                    text = "Finish workout?",
                    color = Ink,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                )
            }
            item {
                Text(
                    text = "${workout.completedSets}/${workout.totalSets} sets logged",
                    color = if (allDone) Ok else Amber,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                )
            }
            item {
                PrimaryPillButton(
                    label = if (busy) "Saving…" else "Save & finish",
                    color = Ok,
                    contentColor = OnOk,
                    enabled = !busy,
                    onClick = onConfirm,
                )
            }
            item {
                PrimaryPillButton(
                    label = "Keep lifting",
                    color = CardBgAlt,
                    contentColor = Ink,
                    enabled = !busy,
                    onClick = onCancel,
                )
            }
            if (!note.isNullOrBlank()) {
                item { NoteBanner(note) }
            }
        }
    }
}

private fun resolveTarget(workout: WatchWorkout, selectedExerciseId: String?): ActiveTarget {
    val selected = selectedExerciseId?.let { id -> workout.exercises.find { it.id == id } }
    val exercise = selected
        ?: workout.exercises.find { it.id == workout.exerciseId }
        ?: workout.exercises.firstOrNull { ex -> ex.sets.any { !it.completed } }
        ?: workout.exercises.lastOrNull()

    if (exercise != null) {
        val openIdx = exercise.sets.indexOfFirst { !it.completed }
        val idx = when {
            exercise.sets.isEmpty() -> -1
            openIdx >= 0 -> openIdx
            else -> exercise.sets.lastIndex
        }
        val set = if (idx >= 0) exercise.sets[idx] else null
        return ActiveTarget(
            exerciseId = exercise.id,
            exerciseName = exercise.name,
            load = exercise.load,
            repRange = exercise.repRange,
            targetRir = workout.targetRir,
            equipment = exercise.equipment,
            restSeconds = exercise.restSeconds,
            diagramId = exercise.diagramId,
            muscles = exercise.muscles,
            cues = exercise.cues,
            set = set,
            setNumber = if (idx >= 0) idx + 1 else 0,
            setCount = exercise.sets.size,
        )
    }

    val fallbackSet = if (workout.setId.isNotBlank()) {
        WatchSet(
            id = workout.setId,
            weight = workout.weight,
            reps = workout.reps,
            completed = !workout.canLog,
        )
    } else {
        null
    }
    return ActiveTarget(
        exerciseId = workout.exerciseId,
        exerciseName = workout.exerciseName,
        load = workout.load,
        repRange = workout.repRange,
        targetRir = workout.targetRir,
        equipment = workout.equipment,
        restSeconds = workout.restSeconds,
        diagramId = workout.diagramId,
        muscles = workout.muscles,
        cues = workout.cues,
        set = fallbackSet,
        setNumber = workout.setNumber,
        setCount = workout.setCount,
    )
}

@Composable
private fun rememberRest(until: Long): Int {
    var left by remember(until) { mutableIntStateOf(secondsLeft(until)) }
    val context = LocalContext.current
    LaunchedEffect(until) {
        if (until <= System.currentTimeMillis()) {
            left = 0
            return@LaunchedEffect
        }
        while (true) {
            val remaining = secondsLeft(until)
            left = remaining
            if (remaining <= 0) {
                buzzRestDone(context)
                break
            }
            delay(200)
        }
    }
    return left
}

@Composable
private fun rememberElapsedMinutes(startedAtEpoch: Long, active: Boolean): Int {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(startedAtEpoch, active) {
        if (!active || startedAtEpoch <= 0L) return@LaunchedEffect
        while (true) {
            now = System.currentTimeMillis()
            delay(15_000)
        }
    }
    if (!active || startedAtEpoch <= 0L) return 0
    return ((now - startedAtEpoch) / 60_000L).toInt().coerceAtLeast(1)
}

private fun secondsLeft(until: Long): Int {
    if (until <= 0L) return 0
    val diff = until - System.currentTimeMillis()
    if (diff <= 0L) return 0
    return ((diff + 999L) / 1000L).toInt()
}

private fun formatRest(seconds: Int): String {
    val safe = seconds.coerceAtLeast(0)
    return "${safe / 60}:${(safe % 60).toString().padStart(2, '0')}"
}

private fun healthRows(workout: WatchWorkout): List<String> {
    val rows = mutableListOf<String>()
    if (workout.healthWritten) rows.add("Sent to Samsung Health")
    val range = when {
        workout.heartRateMin != null && workout.heartRateMax != null && workout.heartRateMin != workout.heartRateMax ->
            "${workout.heartRateMin}–${workout.heartRateMax}"
        workout.heartRateMin != null -> workout.heartRateMin.toString()
        workout.heartRateMax != null -> workout.heartRateMax.toString()
        else -> null
    }
    when {
        workout.heartRateAvg != null && range != null -> rows.add("HR ${workout.heartRateAvg} bpm · $range")
        workout.heartRateAvg != null -> rows.add("HR ${workout.heartRateAvg} bpm")
        range != null -> rows.add("HR $range bpm")
    }
    val calories = workout.caloriesKcal?.takeIf { it > 0.0 }
    if (calories != null) {
        val nearest = calories.roundToInt().toDouble()
        val text = if (abs(calories - nearest) < 0.05) nearest.toInt().toString() else ((calories * 10.0).roundToInt() / 10.0).toString()
        rows.add("$text kcal")
    }
    return rows
}
