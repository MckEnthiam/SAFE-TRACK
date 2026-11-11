package com.safetrack.app

import com.safetrack.app.service.ShakeDetectorLogic
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ShakeDetectorLogicTest {

    private lateinit var logic: ShakeDetectorLogic

    @Before
    fun setUp() {
        logic = ShakeDetectorLogic(
            thresholdG = 2.5f,
            slopTimeMs = 200L,
            countThreshold = 3
        )
    }

    @Test
    fun testNormalMotionDoesNotTriggerShake() {
        // ~1g normal movement
        val triggered = logic.processSample(0f, 9.8f, 0f, 1000L)
        assertFalse(triggered)
    }

    @Test
    fun testThreeShakesTriggerDetection() {
        // 3 consecutive strong shakes (> 2.5g = > 25 m/s²)
        assertFalse(logic.processSample(30f, 0f, 0f, 1000L)) // 1st shake
        assertFalse(logic.processSample(-30f, 0f, 0f, 1300L)) // 2nd shake
        val triggered = logic.processSample(30f, 0f, 0f, 1600L) // 3rd shake
        assertTrue(triggered)
    }

    @Test
    fun testShakesTooFastAreIgnoredBySlopTime() {
        assertFalse(logic.processSample(30f, 0f, 0f, 1000L))
        // Occurs only 50ms later (less than slopTimeMs 200ms)
        assertFalse(logic.processSample(30f, 0f, 0f, 1050L))
    }
}
