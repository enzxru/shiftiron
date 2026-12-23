package com.shiftiron.app.data

import com.shiftiron.app.model.Session
import com.shiftiron.app.model.SessionExercise
import com.shiftiron.app.model.SetLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogSetTest {
    @Test
    fun emptyWeightOrRepsDoesNotLogTheSet() {
        val session = session(weight = null, reps = null)
        val next = logSet(session, "bench", "set-1")
        assertFalse(next.exercises.first().sets.first().completed)
        assertFalse(setReadyToLog(null, 8.0))
        assertFalse(setReadyToLog(135.0, null))
        assertFalse(setReadyToLog(135.0, 0.0))
    }

    @Test
    fun weightAndRepsLogTheSet() {
        val session = session(weight = 135.0, reps = 8.0)
        val next = logSet(session, "bench", "set-1")
        assertTrue(next.exercises.first().sets.first().completed)
        assertEquals(135.0, next.exercises.first().sets.first().weight)
        assertEquals(8.0, next.exercises.first().sets.first().reps)
    }

    @Test
    fun bodyweightExerciseLogsWithRepsOnly() {
        val session = session(weight = null, reps = 10.0)
        assertTrue(setReadyToLog(null, 10.0, "bodyweight"))
        assertFalse(setReadyToLog(null, 0.0, "bodyweight"))
        val next = logSet(session, "bench", "set-1", load = "bodyweight")
        assertTrue(next.exercises.first().sets.first().completed)
        assertEquals(null, next.exercises.first().sets.first().weight)
        assertEquals(10.0, next.exercises.first().sets.first().reps)
    }

    @Test
    fun migrateLowerBReplacesLegacyMachinesAndPreservesSessions() {
        val legacyProgram = lateNightProgram().copy(
            days = lateNightProgram().days.map { day ->
                if (day.id == "day-lower-b") {
                    day.copy(
                        exerciseIds = listOf(
                            "ex-rdl",
                            "ex-reverse-hyper",
                            "ex-bulgarian",
                            "ex-ghd",
                            "ex-hip-abduction",
                        ),
                    )
                } else {
                    day
                }
            },
        )
        val snapshot = com.shiftiron.app.model.Snapshot(
            exercises = seedExercises().filterNot { it.id in setOf("ex-glute-bridge", "ex-hamstring-walkout") },
            programs = listOf(legacyProgram),
            sessions = listOf(session(135.0, 8.0)),
            settings = com.shiftiron.app.model.Settings(activeProgramId = legacyProgram.id),
        )
        val (migrated, changed) = migrateLowerB(snapshot)
        assertTrue(changed)
        val lowerB = migrated.programs.first().days.first { it.id == "day-lower-b" }
        assertEquals(
            listOf("ex-rdl", "ex-bulgarian", "ex-glute-bridge", "ex-hamstring-walkout", "ex-hip-abduction"),
            lowerB.exerciseIds,
        )
        assertTrue(migrated.exercises.any { it.id == "ex-glute-bridge" })
        assertTrue(migrated.exercises.any { it.id == "ex-hamstring-walkout" })
        assertEquals(1, migrated.sessions.size)
    }

    @Test
    fun migrateUpperBPullupReplacesPullupInProgramAndActiveSession() {
        val base = freshSnapshot()
        val legacyProgram = base.programs.first().let { prog ->
            prog.copy(
                days = prog.days.map { day ->
                    if (day.id == "day-upper-b") {
                        day.copy(exerciseIds = listOf("ex-pulldown", "ex-shoulder-press", "ex-pull-up", "ex-lateral-raise", "ex-cable-curl"))
                    } else {
                        day
                    }
                },
            )
        }
        val activeSession = Session(
            id = "active-upper-b",
            programId = legacyProgram.id,
            programName = legacyProgram.name,
            dayId = "day-upper-b",
            dayName = "Upper Body B",
            date = "2026-12-22",
            shiftLoad = "INTERIOR_TOUR",
            startedAt = "2026-12-22T23:00:00Z",
            finishedAt = null,
            completed = false,
            exercises = listOf(
                SessionExercise("ex-pulldown", "Lat pulldown", "", listOf(SetLog("s1", 30.0, 10.0, 2, "", true))),
                SessionExercise("ex-pull-up", "Pull-up", "", listOf(SetLog("s2", null, 8.0, null, "", false))),
            ),
        )
        val snapshot = base.copy(
            exercises = base.exercises.filterNot { it.id == "ex-underhand-pulldown" },
            programs = listOf(legacyProgram),
            sessions = listOf(activeSession),
            settings = base.settings.copy(activeSessionId = activeSession.id),
        )

        val (migrated, changed) = migrateUpperBPullup(snapshot)
        assertTrue(changed)
        val upperB = migrated.programs.first().days.first { it.id == "day-upper-b" }
        assertEquals(
            listOf("ex-pulldown", "ex-shoulder-press", "ex-db-row", "ex-lateral-raise", "ex-cable-curl"),
            upperB.exerciseIds,
        )
        assertTrue(migrated.exercises.any { it.id == "ex-pull-up" })
        assertTrue(migrated.exercises.any { it.id == "ex-underhand-pulldown" })
        assertEquals("ex-db-row", migrated.sessions.first().exercises[1].exerciseId)
        assertEquals("One-arm dumbbell row", migrated.sessions.first().exercises[1].name)
        assertTrue(migrated.sessions.first().exercises[0].sets.first().completed)

        val (_, secondChanged) = migrateUpperBPullup(migrated)
        assertFalse(secondChanged)
    }

    private fun session(weight: Double?, reps: Double?) = Session(
        id = "session",
        programId = "program",
        programName = "Split",
        dayId = "day",
        dayName = "Upper",
        date = "2026-12-19",
        shiftLoad = "DAY_OFF",
        startedAt = "2026-12-19T23:00:00",
        finishedAt = null,
        completed = false,
        exercises = listOf(
            SessionExercise(
                exerciseId = "bench",
                name = "Bench",
                note = "",
                sets = listOf(
                    SetLog("set-1", weight, reps, 2, "", false),
                    SetLog("set-2", weight, reps, 2, "", false),
                ),
            ),
        ),
    )
}
