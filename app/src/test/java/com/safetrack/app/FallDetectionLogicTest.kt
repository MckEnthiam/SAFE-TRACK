package com.safetrack.app

import com.safetrack.app.service.FallDetectionLogic
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class FallDetectionLogicTest {

    private lateinit var logic: FallDetectionLogic

    @Before
    fun setUp() {
        logic = FallDetectionLogic(
            freefallThreshold = 2.0f,
            impactThreshold = 25.0f,
            immobilityThreshold = 2.0f,
            freefallWindowMs = 500L,
            immobilityWindowMs = 2000L
        )
    }

    @Test
    fun testNormalMovementStaysMonitoring() {
        // Normal standing/walking is around 9.8 m/s²
        val state = logic.processSample(0f, 9.8f, 0f, 1000L)
        assertEquals(FallDetectionLogic.State.MONITORING, state)
    }

    @Test
    fun testFreefallTriggersFreefallState() {
        // Freefall: low g force (~0 m/s²)
        val state = logic.processSample(0.5f, 0.5f, 0.5f, 1000L)
        assertEquals(FallDetectionLogic.State.FREEFALL_DETECTED, state)
    }

    @Test
    fun testFreefallTimeoutReturnsToMonitoring() {
        logic.processSample(0.5f, 0.5f, 0.5f, 1000L) // freefall
        // Advance time beyond 500ms without impact
        val state = logic.processSample(0f, 9.8f, 0f, 1600L)
        assertEquals(FallDetectionLogic.State.MONITORING, state)
    }

    @Test
    fun testCompleteFallSequenceConfirmed() {
        // 1. Freefall
        var state = logic.processSample(0.5f, 0.5f, 0.5f, 1000L)
        assertEquals(FallDetectionLogic.State.FREEFALL_DETECTED, state)

        // 2. Impact within 500ms (>25 m/s²)
        state = logic.processSample(15f, 20f, 15f, 1200L)
        assertEquals(FallDetectionLogic.State.IMPACT_DETECTED, state)

        // 3. Immobility for 2000ms (stable near 9.8 m/s²)
        logic.processSample(0f, 9.8f, 0f, 1500L)
        logic.processSample(0f, 9.8f, 0.1f, 2000L)
        logic.processSample(0.1f, 9.8f, 0f, 2500L)
        state = logic.processSample(0f, 9.8f, 0f, 3300L) // 1200 + 2100ms

        assertEquals(FallDetectionLogic.State.FALL_CONFIRMED, state)
    }

    @Test
    fun testResetRestoresMonitoring() {
        logic.processSample(0.5f, 0.5f, 0.5f, 1000L)
        logic.reset()
        val state = logic.processSample(0f, 9.8f, 0f, 2000L)
        assertEquals(FallDetectionLogic.State.MONITORING, state)
    }
}
