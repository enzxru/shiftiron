package com.shiftiron.app.fuel

import com.shiftiron.app.data.mergeFuelDay
import com.shiftiron.app.domain.ShiftMode
import com.shiftiron.app.domain.ShiftSource
import com.shiftiron.app.domain.todayIso
import com.shiftiron.app.model.FuelDay
import com.shiftiron.app.model.FuelTargets
import com.shiftiron.app.model.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShiftFuelSyncTest {
    private fun sampleDay(
        date: String = todayIso(),
        calories: Int = 1400,
        ceiling: Int = FuelTargets.KCAL,
        protein: Int = 110,
        carbs: Int = 140,
        fat: Int = 45,
        fatCap: Int = FuelTargets.FAT_GUARDRAIL,
        steps: Int = 6200,
        updatedAt: Long = 1000L,
        source: String = FuelDay.SOURCE_BROADCAST,
        receivedAt: Long = 1100L,
    ) = FuelDay(
        date = date,
        caloriesConsumed = calories,
        calorieCeiling = ceiling,
        proteinG = protein,
        carbsG = carbs,
        fatG = fat,
        fatHardCapG = fatCap,
        stepsToday = steps,
        updatedAtEpoch = updatedAt,
        source = source,
        receivedAtEpoch = receivedAt,
        receivedCalories = calories,
        receivedProtein = protein,
        receivedCarbs = carbs,
        receivedFat = fat,
    )

    @Test
    fun mergeFuelDayPreservesPriorNonZeroStepsOnOmittedOrZeroBroadcast() {
        val prior = sampleDay(steps = 7450)
        val omittedSteps = sampleDay(calories = 1650, steps = 0, updatedAt = 2000L, receivedAt = 2100L)
        val merged = mergeFuelDay(omittedSteps, prior)
        assertEquals(7450, merged.stepsToday)
        assertEquals(1650, merged.caloriesConsumed)

        val fresherSteps = sampleDay(calories = 1650, steps = 8900, updatedAt = 3000L, receivedAt = 3100L)
        assertEquals(8900, mergeFuelDay(fresherSteps, prior).stepsToday)

        val manualZero = sampleDay(steps = 0, source = FuelDay.SOURCE_MANUAL, receivedAt = 0L)
        val mergedManual = mergeFuelDay(manualZero, prior)
        assertEquals(0, mergedManual.stepsToday)
        assertEquals(prior.receivedAtEpoch, mergedManual.receivedAtEpoch)
    }

    @Test
    fun roundingAndZeroCeilingDefaultsWorkForFloatsAndInts() {
        assertEquals(43, parseRoundedNonNegative(42.8f))
        assertEquals(42, parseRoundedNonNegative(42.4f))
        assertEquals(43, parseRoundedNonNegative(42.5))
        assertEquals(43, parseRoundedNonNegative("42.6"))
        assertEquals(0, parseRoundedNonNegative(-5))
        assertEquals(0, parseRoundedNonNegative(Float.NaN))

        assertNull(parsePositiveRounded(0))
        assertNull(parsePositiveRounded(0.0f))
        assertNull(parsePositiveRounded(-10))
        assertNull(parsePositiveRounded(null))
        assertEquals(2000, parsePositiveRounded(2000))
        assertEquals(85, parsePositiveRounded(85.0f))
    }

    @Test
    fun shouldAcceptPullAllowsPreMealUpdatesAndDeletionBackToZero() {
        val preMealShift = FuelBroadcast(
            day = sampleDay(calories = 0, protein = 0, carbs = 0, fat = 0, steps = 0, receivedAt = 0L),
            explicitShift = ShiftMode.VEHICLE_PATROL,
        )
        assertTrue(shouldAcceptPull(entryCount = 0, rawUpdatedAtEpoch = 0L, update = preMealShift, prior = null))

        val preMealSteps = FuelBroadcast(
            day = sampleDay(calories = 0, protein = 0, carbs = 0, fat = 0, steps = 3200, receivedAt = 0L),
            explicitShift = null,
        )
        assertTrue(shouldAcceptPull(entryCount = 0, rawUpdatedAtEpoch = 0L, update = preMealSteps, prior = null))

        val deletedLastMeal = FuelBroadcast(
            day = sampleDay(calories = 0, protein = 0, carbs = 0, fat = 0, steps = 0, receivedAt = 0L),
            explicitShift = null,
        )
        assertTrue(shouldAcceptPull(entryCount = 0, rawUpdatedAtEpoch = 5000L, update = deletedLastMeal, prior = sampleDay()))
        assertFalse(shouldAcceptPull(entryCount = 0, rawUpdatedAtEpoch = 0L, update = deletedLastMeal, prior = null))
    }

    @Test
    fun pullNeedsSaveDetectsStepShiftAndTimestampChanges() {
        val today = todayIso()
        val prior = sampleDay(date = today, steps = 5000, updatedAt = 1000L)
        val settings = Settings(
            shiftLoad = ShiftMode.INTERIOR_TOUR,
            shiftSource = ShiftSource.BROADCAST,
            shiftSetOn = today,
        )

        val unchanged = FuelBroadcast(
            day = sampleDay(date = today, steps = 5000, updatedAt = 1000L, receivedAt = 0L),
            explicitShift = ShiftMode.INTERIOR_TOUR,
        )
        assertFalse(pullNeedsSave(unchanged, prior, settings))

        // Omitted/zero steps with same macros/timestamp should NOT trigger overwrite when prior has steps
        val zeroStepsSameMacros = FuelBroadcast(
            day = sampleDay(date = today, steps = 0, updatedAt = 1000L, receivedAt = 0L),
            explicitShift = ShiftMode.INTERIOR_TOUR,
        )
        assertFalse(pullNeedsSave(zeroStepsSameMacros, prior, settings))

        // Step-only increase must save
        val stepBump = FuelBroadcast(
            day = sampleDay(date = today, steps = 7100, updatedAt = 1000L, receivedAt = 0L),
            explicitShift = ShiftMode.INTERIOR_TOUR,
        )
        assertTrue(pullNeedsSave(stepBump, prior, settings))

        // Shift-only change must save (unless manually overridden today)
        val shiftChange = FuelBroadcast(
            day = sampleDay(date = today, steps = 5000, updatedAt = 1000L, receivedAt = 0L),
            explicitShift = ShiftMode.VEHICLE_PATROL,
        )
        assertTrue(pullNeedsSave(shiftChange, prior, settings))
        val manualSettings = settings.copy(shiftSource = ShiftSource.MANUAL)
        assertFalse(pullNeedsSave(shiftChange, prior, manualSettings))

        // Newer updatedAtEpoch must save
        val newerEpoch = FuelBroadcast(
            day = sampleDay(date = today, steps = 5000, updatedAt = 2000L, receivedAt = 0L),
            explicitShift = ShiftMode.INTERIOR_TOUR,
        )
        assertTrue(pullNeedsSave(newerEpoch, prior, settings))
    }
}
