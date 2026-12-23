package com.shiftiron.app.domain

import com.shiftiron.app.model.Settings
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class ScheduledShiftTest {
    @Test
    fun weekFollowsTheUpdatedSchedule() {
        assertEquals(ShiftMode.VEHICLE_PATROL, scheduledShift(LocalDate.of(2026, 12, 13)))
        assertEquals(ShiftMode.INTERIOR_TOUR, scheduledShift(LocalDate.of(2026, 12, 14)))
        assertEquals(ShiftMode.INTERIOR_TOUR, scheduledShift(LocalDate.of(2026, 12, 15)))
        assertEquals(ShiftMode.DAY_OFF, scheduledShift(LocalDate.of(2026, 12, 16)))
        assertEquals(ShiftMode.DAY_OFF, scheduledShift(LocalDate.of(2026, 12, 17)))
        assertEquals(ShiftMode.CONTROL_CENTER, scheduledShift(LocalDate.of(2026, 12, 18)))
        assertEquals(ShiftMode.CONTROL_CENTER, scheduledShift(LocalDate.of(2026, 12, 19)))
    }

    @Test
    fun aChipTappedTodayBeatsABroadcast() {
        val today = LocalDate.of(2026, 12, 16)
        val manual = Settings(
            shiftLoad = ShiftMode.CONTROL_CENTER,
            shiftSource = ShiftSource.MANUAL,
            shiftSetOn = today.toString(),
        )
        val next = resolveTodayShift(manual, today, ShiftMode.VEHICLE_PATROL)
        assertEquals(ShiftMode.CONTROL_CENTER, next.shiftLoad)
        assertEquals(ShiftSource.MANUAL, next.shiftSource)
    }

    @Test
    fun aShiftTypeBroadcastBeatsTheWeekday() {
        val today = LocalDate.of(2026, 12, 16)
        val next = resolveTodayShift(Settings(), today, ShiftMode.INTERIOR_TOUR)
        assertEquals(ShiftMode.INTERIOR_TOUR, next.shiftLoad)
        assertEquals(ShiftSource.BROADCAST, next.shiftSource)
        assertEquals(today.toString(), next.shiftSetOn)
    }

    @Test
    fun weekdayFillsInUntilAShiftTypeArrives() {
        val today = LocalDate.of(2026, 12, 13)
        val yesterday = Settings(
            shiftLoad = ShiftMode.INTERIOR_TOUR,
            shiftSource = ShiftSource.MANUAL,
            shiftSetOn = "2026-12-12",
        )
        val next = resolveTodayShift(yesterday, today, null)
        assertEquals(ShiftMode.VEHICLE_PATROL, next.shiftLoad)
        assertEquals(ShiftSource.INFERRED, next.shiftSource)
        assertEquals(today.toString(), next.shiftSetOn)
    }

    @Test
    fun aMealWithoutShiftTypeKeepsTodaysBroadcast() {
        val today = LocalDate.of(2026, 12, 18)
        val broadcast = Settings(
            shiftLoad = ShiftMode.DAY_OFF,
            shiftSource = ShiftSource.BROADCAST,
            shiftSetOn = today.toString(),
        )
        val next = resolveTodayShift(broadcast, today, null)
        assertEquals(ShiftMode.DAY_OFF, next.shiftLoad)
        assertEquals(ShiftSource.BROADCAST, next.shiftSource)
    }
}
