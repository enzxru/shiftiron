package com.shiftiron.app.reminder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RestTimerTest {
    @Test
    fun restFireTrackerFiresOncePerScheduledDeadlineAndIgnoresStaleOrCancelled() {
        val tracker = RestFireTracker()
        assertFalse(tracker.claimFire(10_000L))

        tracker.schedule(10_000L)
        assertEquals(10_000L, tracker.active())
        assertFalse(tracker.claimFire(9_000L))
        assertTrue(tracker.claimFire(10_000L))
        // Second call (e.g. AlarmReceiver after ForegroundService) must not double-fire
        assertFalse(tracker.claimFire(10_000L))
        assertEquals(0L, tracker.active())

        // Extending/cancelling prevents old deadline from firing
        tracker.schedule(20_000L)
        tracker.schedule(50_000L)
        assertFalse(tracker.claimFire(20_000L))
        tracker.cancel()
        assertFalse(tracker.claimFire(50_000L))
    }
}
