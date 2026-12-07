package com.watchringer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchSensorFilterTest {
    @Test
    fun wornStabilizesAfterOneSecondAndOffWristIsImmediate() {
        val filter = WatchSensorFilter(wornStabilizationMs = 1_000L, startupTimeoutMs = 5_000L)
        assertNull(filter.startSession("s1", nowElapsedMs = 1_000L, sensorPresent = true))
        assertEquals(WearState.UNKNOWN, filter.snapshot().state)

        // Raw 1.0f does not emit immediately
        assertNull(filter.onRawSensorValue(1.0f, nowElapsedMs = 1_200L))
        assertNull(filter.onTick(nowElapsedMs = 2_199L))

        // Confirmed at 1_200 + 1_000 = 2_200
        val worn = filter.onTick(nowElapsedMs = 2_200L)
        assertNotNull(worn)
        assertEquals(WearState.WORN, worn!!.state)
        assertEquals(1L, worn.seq)

        // Duplicate 1.0f does not re-emit
        assertNull(filter.onRawSensorValue(1.0f, nowElapsedMs = 2_500L))

        // OFF_WRIST (0.0f) emits immediately
        val off = filter.onRawSensorValue(0.0f, nowElapsedMs = 3_000L)
        assertNotNull(off)
        assertEquals(WearState.OFF_WRIST, off!!.state)
        assertEquals(2L, off.seq)
    }

    @Test
    fun briefZeroOneZeroJitterIsSuppressed() {
        val filter = WatchSensorFilter(wornStabilizationMs = 1_000L, startupTimeoutMs = 5_000L)
        filter.startSession("s1", nowElapsedMs = 0L, sensorPresent = true)
        val initialOff = filter.onRawSensorValue(0.0f, nowElapsedMs = 100L)
        assertEquals(WearState.OFF_WRIST, initialOff!!.state)

        // Brief 1.0f followed by 0.0f before 1s elapses
        assertNull(filter.onRawSensorValue(1.0f, nowElapsedMs = 500L))
        assertNull(filter.onRawSensorValue(0.0f, nowElapsedMs = 900L))
        assertNull(filter.onTick(nowElapsedMs = 2_000L))
        assertEquals(WearState.OFF_WRIST, filter.snapshot().state)
    }

    @Test
    fun startupTimeoutAfterFiveSecondsKeepsUnknown() {
        val filter = WatchSensorFilter(wornStabilizationMs = 1_000L, startupTimeoutMs = 5_000L)
        filter.startSession("s1", nowElapsedMs = 10_000L, sensorPresent = true)
        assertNull(filter.onTick(nowElapsedMs = 14_999L))

        val timeout = filter.onTick(nowElapsedMs = 15_000L)
        assertNotNull(timeout)
        assertEquals(WearState.UNKNOWN, timeout!!.state)
        assertEquals("SENSOR_STARTUP_TIMEOUT", timeout.reason)
        assertTrue(filter.snapshot().startupTimedOut)
    }

    @Test
    fun unexpectedValueAndStopTransitionToUnknown() {
        val filter = WatchSensorFilter(wornStabilizationMs = 0L, startupTimeoutMs = 5_000L)
        filter.startSession("s1", nowElapsedMs = 0L, sensorPresent = true)
        assertEquals(WearState.WORN, filter.onRawSensorValue(1.0f, nowElapsedMs = 100L)!!.state)

        val unexpected = filter.onRawSensorValue(Float.NaN, nowElapsedMs = 200L)
        assertEquals(WearState.UNKNOWN, unexpected!!.state)

        assertEquals(WearState.WORN, filter.onRawSensorValue(1.0f, nowElapsedMs = 300L)!!.state)
        val stopped = filter.stopSession()
        assertEquals(WearState.UNKNOWN, stopped!!.state)
    }
}
