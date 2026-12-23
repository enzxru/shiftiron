package com.shiftiron.app.wear

import com.shiftiron.sync.WatchFinishCommand
import com.shiftiron.sync.WatchLog
import com.shiftiron.sync.WatchRestCommand
import com.shiftiron.sync.formatWatchLoad
import com.shiftiron.sync.watchSetReadyToLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchSyncTest {
    @Test
    fun watchLogEncodesAndDecodesLegacyAndOverridePayloads() {
        val legacy = WatchLog("sess-1", "ex-rdl", "set-1", 90)
        val legacyDecoded = WatchLog.decode(legacy.encode())
        assertEquals(legacy, legacyDecoded)

        val edited = WatchLog(
            sessionId = "sess-1",
            exerciseId = "ex-rdl",
            setId = "set-2",
            restSeconds = 120,
            weight = 185.0,
            reps = 8.0,
            weightOverride = true,
            repsOverride = true,
        )
        val editedDecoded = WatchLog.decode(edited.encode())
        assertEquals(edited, editedDecoded)

        val bodyweight = WatchLog(
            sessionId = "sess-1",
            exerciseId = "ex-hamstring-walkout",
            setId = "set-3",
            restSeconds = 60,
            weight = null,
            reps = 10.0,
            weightOverride = true,
            repsOverride = true,
        )
        val bwDecoded = WatchLog.decode(bodyweight.encode())
        assertNotNull(bwDecoded)
        assertNull(bwDecoded!!.weight)
        assertEquals(10.0, bwDecoded.reps!!, 0.001)
        assertTrue(bwDecoded.weightOverride)
        assertTrue(bwDecoded.repsOverride)
    }

    @Test
    fun watchRestCommandAndComputeAdjustedRestWorkAsExpected() {
        val minus = WatchRestCommand.decode(WatchRestCommand(-15).encode())
        assertEquals(WatchRestCommand(-15, skip = false), minus)

        val skip = WatchRestCommand.decode(WatchRestCommand(0, skip = true).encode())
        assertEquals(WatchRestCommand(0, skip = true), skip)

        val now = 1_000_000L
        assertNull(computeAdjustedRest(now + 45_000L, WatchRestCommand(skip = true), now))
        assertEquals(now + 75_000L, computeAdjustedRest(now + 45_000L, WatchRestCommand(deltaSeconds = 30), now))
        assertEquals(now + 30_000L, computeAdjustedRest(now + 45_000L, WatchRestCommand(deltaSeconds = -15), now))
        assertNull(computeAdjustedRest(now + 10_000L, WatchRestCommand(deltaSeconds = -15), now))
    }

    @Test
    fun watchFinishCommandRoundTrips() {
        val cmd = WatchFinishCommand("sess-42")
        assertEquals(cmd, WatchFinishCommand.decode(cmd.encode()))
        assertNull(WatchFinishCommand.decode("   ".toByteArray()))
    }

    @Test
    fun watchReadinessAndFormattingHandleWeightedAndBodyweight() {
        assertFalse(watchSetReadyToLog(null, 10.0, "weight"))
        assertTrue(watchSetReadyToLog(135.0, 10.0, "weight"))
        assertTrue(watchSetReadyToLog(null, 10.0, "bodyweight"))
        assertFalse(watchSetReadyToLog(null, null, "bodyweight"))

        assertEquals("135 lb × 10", formatWatchLoad(135.0, 10.0, "weight"))
        assertEquals("BW × 10", formatWatchLoad(null, 10.0, "bodyweight"))
        assertEquals("BW +25 lb × 8", formatWatchLoad(25.0, 8.0, "bodyweight"))
    }
}
