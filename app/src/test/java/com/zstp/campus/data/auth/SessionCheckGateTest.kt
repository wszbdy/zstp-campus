package com.zstp.campus.data.auth

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionCheckGateTest {
    @Test
    fun debouncesAndSkipsInProgress() {
        val gate = SessionCheckGate(60_000L)
        assertTrue(gate.shouldCheck(now = 100_000, lastCompletedAt = 0, inProgress = false))
        assertFalse(gate.shouldCheck(now = 100_000, lastCompletedAt = 50_000, inProgress = false))
        assertFalse(gate.shouldCheck(now = 120_000, lastCompletedAt = 50_000, inProgress = true))
        assertTrue(gate.shouldCheck(now = 110_000, lastCompletedAt = 50_000, inProgress = false))
    }

    @Test
    fun powerRefreshUsesFiveMinuteWindow() {
        val gate = SessionCheckGate(300_000L)
        assertFalse(gate.shouldCheck(now = 349_999, lastCompletedAt = 50_000, inProgress = false))
        assertTrue(gate.shouldCheck(now = 350_000, lastCompletedAt = 50_000, inProgress = false))
        assertFalse(gate.shouldCheck(now = 400_000, lastCompletedAt = 50_000, inProgress = true))
    }
}
