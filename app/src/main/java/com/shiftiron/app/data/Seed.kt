package com.shiftiron.app.data

import com.shiftiron.app.domain.nowIso
import com.shiftiron.app.domain.uid
import com.shiftiron.app.model.Exercise
import com.shiftiron.app.model.LATE_NIGHT_PROGRAM_ID
import com.shiftiron.app.model.Program
import com.shiftiron.app.model.ProgramDay
import com.shiftiron.app.model.Settings
import com.shiftiron.app.model.Snapshot

private const val LATE_NIGHT =
    "45–55 minute sessions at Main Line Gym, Paoli, around 11:00 PM after a 2:30–10:30 shift at GSK Upper Merion. Working sets stop at 1–2 reps in reserve, not failure. No finishers and no high-heart-rate conditioning — the priority is muscle retention and progressive strength. Commute home toward Malvern, PA via Paoli."

private fun exercise(
    id: String,
    name: String,
    equipment: String,
    muscles: List<String>,
    cues: List<String>,
    diagramId: String,
    defaultSets: Int,
    repRange: String,
    restSeconds: Int,
    load: String = "weight",
): Exercise {
    return Exercise(
        id = id,
        name = name,
        equipment = equipment,
        muscles = muscles,
        cues = cues,
        diagramId = diagramId,
        notes = "",
        customImage = null,
        defaultSets = defaultSets,
        repRange = repRange,
        restSeconds = restSeconds,
        load = load,
        seeded = true,
    )
}

fun seedExercises(): List<Exercise> = listOf(
    exercise(
        "ex-belt-squat",
        "Belt squat",
        "Belt squat",
        listOf("quads", "glutes"),
        listOf(
            "Stand tall in the belt, feet under the hips.",
            "Sit straight down. Knees track over the middle of the foot.",
            "Drive up without a hard lockout. Leave 1–2 reps in reserve.",
        ),
        "belt-squat",
        3,
        "6–8",
        150,
    ),
    exercise(
        "ex-leg-press",
        "Leg press",
        "Leg press",
        listOf("quads", "glutes"),
        listOf(
            "Feet mid-platform, about hip width.",
            "Lower until the thighs approach the torso without the pelvis tucking under.",
            "Press up smooth. Don't slam the lockout.",
        ),
        "leg-press",
        3,
        "8–10",
        120,
    ),
    exercise(
        "ex-reverse-lunge",
        "Dumbbell reverse lunge",
        "Dumbbells",
        listOf("quads", "glutes"),
        listOf(
            "Short step back. Front heel stays down.",
            "Torso stays quiet. Finish all reps on one side, then switch.",
            "If the knee caves, shorten the step and lighten the bells.",
        ),
        "reverse-lunge",
        2,
        "8 / side",
        90,
    ),
    exercise(
        "ex-hip-adduction",
        "Seated hip adduction",
        "Hip adductor",
        listOf("adductors"),
        listOf(
            "Sit tall and bring the pads together without yanking the stack.",
            "Pause in the squeeze, then return under control.",
        ),
        "hip-adduction",
        2,
        "12–15",
        60,
    ),
    exercise(
        "ex-pull-through",
        "Cable pull-through",
        "Cable, low pulley",
        listOf("glutes", "hamstrings"),
        listOf(
            "Hinge from the hips with soft knees. The cable passes between the legs.",
            "Stand tall and squeeze the glutes. Keep the low back quiet.",
            "Stay light. This is a finish, not a max-effort hinge.",
        ),
        "cable-pull-through",
        2,
        "12–15",
        60,
    ),
    exercise(
        "ex-bench",
        "Barbell bench press",
        "Barbell, rack",
        listOf("chest", "triceps", "shoulders"),
        listOf(
            "Shoulder blades set, feet planted, bar to the mid-chest.",
            "Stop 1–2 reps before a grind. No missed reps this late.",
        ),
        "bench-press",
        3,
        "6–8",
        150,
    ),
    exercise(
        "ex-low-row",
        "Seated cable row",
        "Low row station",
        listOf("lats", "upper-back"),
        listOf(
            "Tall chest. Pull toward the lower ribs and pause.",
            "Don't swing the torso open to finish the rep.",
        ),
        "seated-row",
        3,
        "8–10",
        120,
    ),
    exercise(
        "ex-incline-db",
        "Incline dumbbell press",
        "Dumbbells, bench",
        listOf("chest", "shoulders"),
        listOf(
            "Bench around 30 degrees.",
            "Lower the bells to chest line, then press up and slightly in.",
        ),
        "incline-press",
        2,
        "8–10",
        120,
    ),
    exercise(
        "ex-single-arm-row",
        "Single-arm cable row",
        "Cable, low pulley",
        listOf("lats"),
        listOf(
            "Split stance. Row the elbow toward the hip.",
            "Keep the chest square. Don't rotate open at the top.",
        ),
        "single-arm-row",
        2,
        "10 / side",
        90,
    ),
    exercise(
        "ex-pressdown",
        "Cable pressdown",
        "Cable, high pulley",
        listOf("triceps"),
        listOf(
            "Elbows pinned to your sides.",
            "Extend without shrugging. Leave the last hard reps in the stack.",
        ),
        "pressdown",
        2,
        "10–12",
        60,
    ),
    exercise(
        "ex-rdl",
        "Barbell Romanian deadlift",
        "Barbell",
        listOf("hamstrings", "glutes"),
        listOf(
            "Soft knees, bar close to the legs.",
            "Hinge until the hamstrings load. Stop before the low back rounds.",
            "Stand by driving the hips forward, not by leaning back.",
        ),
        "rdl",
        3,
        "6–8",
        150,
    ),
    exercise(
        "ex-reverse-hyper",
        "Reverse hyper",
        "Reverse hyper",
        listOf("glutes", "hamstrings"),
        listOf(
            "Hips at the edge of the pad, ribs down.",
            "Let the legs swing, then own the squeeze at the top.",
            "Light load. Don't throw the legs into a whip.",
        ),
        "reverse-hyper",
        3,
        "10–12",
        90,
    ),
    exercise(
        "ex-bulgarian",
        "Bulgarian split squat",
        "Dumbbells, bench",
        listOf("quads", "glutes"),
        listOf(
            "Rear foot on a low bench, short stance.",
            "Front knee tracks over the shoe. Drop straight down.",
            "Use a bench height you can control at 11 pm.",
        ),
        "bulgarian-split",
        2,
        "8 / side",
        90,
    ),
    exercise(
        "ex-ghd",
        "GHD hip extension",
        "Glute-ham developer",
        listOf("glutes", "hamstrings"),
        listOf(
            "Pad at the hip crease, feet locked in.",
            "Squeeze to a straight line. Do not turn this into a sit-up.",
            "Stop when the low back wants to hyperextend.",
        ),
        "ghd-hip",
        2,
        "8–10",
        90,
        "bodyweight",
    ),
    exercise(
        "ex-hip-abduction",
        "Seated hip abduction",
        "Hip abductor",
        listOf("abductors", "glutes"),
        listOf(
            "Sit tall and press the pads out with control.",
            "Pause wide, then return without letting the stack crash.",
        ),
        "hip-abduction",
        2,
        "12–15",
        60,
    ),
    exercise(
        "ex-pulldown",
        "Lat pulldown",
        "Lat pulldown",
        listOf("lats", "biceps"),
        listOf(
            "Lean slightly back and pull the bar to the upper chest.",
            "Elbows travel down, not behind you.",
            "No yank from the low back.",
        ),
        "lat-pulldown",
        3,
        "8–10",
        120,
    ),
    exercise(
        "ex-shoulder-press",
        "Seated dumbbell shoulder press",
        "Dumbbells, bench",
        listOf("shoulders", "triceps"),
        listOf(
            "Back supported. Bells start near cheek height.",
            "Press up just short of a hard lockout. Keep the neck quiet.",
        ),
        "shoulder-press",
        3,
        "8–10",
        120,
    ),
    exercise(
        "ex-pull-up",
        "Pull-up",
        "Pull-up bar",
        listOf("lats", "biceps"),
        listOf(
            "Dead hang, then pull the chest toward the bar.",
            "If you can't leave 1–2 reps in reserve, add a band or a light jump and control the lowering.",
            "Stop the set while the form is still clean.",
        ),
        "pull-up",
        2,
        "5–8",
        120,
        "bodyweight",
    ),
    exercise(
        "ex-lateral-raise",
        "Dumbbell lateral raise",
        "Dumbbells",
        listOf("shoulders"),
        listOf(
            "Slight bend in the elbows. Raise to shoulder height.",
            "Lead with the elbows, not the hands. Stay light.",
        ),
        "lateral-raise",
        2,
        "12–15",
        60,
    ),
    exercise(
        "ex-cable-curl",
        "Cable curl",
        "Cable, low pulley",
        listOf("biceps"),
        listOf(
            "Elbows stay still. Curl without swinging the torso.",
            "Return to a full extension you can own.",
        ),
        "cable-curl",
        2,
        "10–12",
        60,
    ),
)

fun lateNightProgram(now: String = nowIso()): Program {
    val days = listOf(
        ProgramDay(
            id = "day-lower-a",
            name = "Lower Body A",
            focus = "Quad & Glute",
            lowerBodyHeavy = true,
            exerciseIds = listOf(
                "ex-belt-squat",
                "ex-leg-press",
                "ex-reverse-lunge",
                "ex-hip-adduction",
                "ex-pull-through",
            ),
        ),
        ProgramDay(
            id = "day-upper-a",
            name = "Upper Body A",
            focus = "Push & Horizontal Pull",
            lowerBodyHeavy = false,
            exerciseIds = listOf(
                "ex-bench",
                "ex-low-row",
                "ex-incline-db",
                "ex-single-arm-row",
                "ex-pressdown",
            ),
        ),
        ProgramDay(
            id = "day-lower-b",
            name = "Lower Body B",
            focus = "Posterior Chain & Unilateral",
            lowerBodyHeavy = true,
            exerciseIds = listOf(
                "ex-rdl",
                "ex-reverse-hyper",
                "ex-bulgarian",
                "ex-ghd",
                "ex-hip-abduction",
            ),
        ),
        ProgramDay(
            id = "day-upper-b",
            name = "Upper Body B",
            focus = "Vertical Push/Pull & Shoulders/Arms",
            lowerBodyHeavy = false,
            exerciseIds = listOf(
                "ex-pulldown",
                "ex-shoulder-press",
                "ex-pull-up",
                "ex-lateral-raise",
                "ex-cable-curl",
            ),
        ),
    )
    return Program(
        id = LATE_NIGHT_PROGRAM_ID,
        name = "4-Day Late-Night Split",
        description = LATE_NIGHT,
        archived = false,
        createdAt = now,
        nextDayIndex = 0,
        days = days,
    )
}

fun cloneProgram(source: Program): Program {
    return source.copy(
        id = uid("prog"),
        name = "${source.name} copy",
        archived = false,
        createdAt = nowIso(),
        nextDayIndex = 0,
        days = source.days.map { day ->
            day.copy(id = uid("day"), exerciseIds = day.exerciseIds.toList())
        },
    )
}

fun freshSnapshot(): Snapshot {
    val program = lateNightProgram()
    return Snapshot(
        exercises = seedExercises(),
        programs = listOf(program),
        sessions = emptyList(),
        settings = Settings(activeProgramId = program.id),
    )
}
