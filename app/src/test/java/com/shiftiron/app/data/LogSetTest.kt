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
