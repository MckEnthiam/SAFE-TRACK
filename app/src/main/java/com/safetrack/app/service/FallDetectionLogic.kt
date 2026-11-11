package com.safetrack.app.service

import com.safetrack.app.util.Constants
import kotlin.math.sqrt

class FallDetectionLogic(
    private val freefallThreshold: Float = Constants.FALL_FREEFALL_THRESHOLD,
    private val impactThreshold: Float = Constants.FALL_IMPACT_THRESHOLD,
    private val immobilityThreshold: Float = Constants.FALL_IMMOBILITY_THRESHOLD,
    private val freefallWindowMs: Long = Constants.FALL_FREEFALL_WINDOW_MS,
    private val immobilityWindowMs: Long = Constants.FALL_IMMOBILITY_WINDOW_MS
) {
    enum class State {
        MONITORING,
        FREEFALL_DETECTED,
        IMPACT_DETECTED,
        FALL_CONFIRMED
    }

    private var state = State.MONITORING
    private var freefallTimestamp = 0L
    private var impactTimestamp = 0L
    private val immobilitySamples = mutableListOf<Float>()

    fun processSample(x: Float, y: Float, z: Float, timestampMs: Long): State {
        val magnitude = sqrt(x * x + y * y + z * z)

        when (state) {
            State.MONITORING -> {
                if (magnitude <= freefallThreshold) {
                    state = State.FREEFALL_DETECTED
                    freefallTimestamp = timestampMs
                }
            }
            State.FREEFALL_DETECTED -> {
                if (timestampMs - freefallTimestamp > freefallWindowMs) {
                    // Freefall window expired without impact
                    state = State.MONITORING
                } else if (magnitude >= impactThreshold) {
                    state = State.IMPACT_DETECTED
                    impactTimestamp = timestampMs
                    immobilitySamples.clear()
                }
            }
            State.IMPACT_DETECTED -> {
                immobilitySamples.add(magnitude)
                if (timestampMs - impactTimestamp >= immobilityWindowMs) {
                    val stdDev = calculateStdDev(immobilitySamples)
                    if (stdDev <= immobilityThreshold) {
                        state = State.FALL_CONFIRMED
                    } else {
                        state = State.MONITORING
                    }
                }
            }
            State.FALL_CONFIRMED -> {
                // Remains confirmed until reset
            }
        }
        return state
    }

    fun reset() {
        state = State.MONITORING
        freefallTimestamp = 0L
        impactTimestamp = 0L
        immobilitySamples.clear()
    }

    private fun calculateStdDev(samples: List<Float>): Float {
        if (samples.isEmpty()) return 0f
        val mean = samples.average().toFloat()
        val variance = samples.map { (it - mean) * (it - mean) }.average().toFloat()
        return sqrt(variance)
    }
}
