package com.safetrack.app.service

import com.safetrack.app.util.Constants
import kotlin.math.sqrt

class ShakeDetectorLogic(
    private val thresholdG: Float = Constants.SHAKE_THRESHOLD_G,
    private val slopTimeMs: Long = Constants.SHAKE_SLOP_TIME_MS,
    private val countThreshold: Int = Constants.SHAKE_COUNT_THRESHOLD
) {
    private var shakeTimestamp = 0L
    private var shakeCount = 0

    fun processSample(x: Float, y: Float, z: Float, timestampMs: Long): Boolean {
        val gX = x / 9.80665f
        val gY = y / 9.80665f
        val gZ = z / 9.80665f

        val gForce = sqrt(gX * gX + gY * gY + gZ * gZ)

        if (gForce > thresholdG) {
            if (shakeTimestamp + slopTimeMs > timestampMs) {
                return false
            }

            if (shakeTimestamp + 3000L < timestampMs) {
                shakeCount = 0
            }

            shakeTimestamp = timestampMs
            shakeCount++

            if (shakeCount >= countThreshold) {
                shakeCount = 0
                return true
            }
        }
        return false
    }

    fun reset() {
        shakeCount = 0
        shakeTimestamp = 0L
    }
}
