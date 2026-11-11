package com.safetrack.app

import com.safetrack.app.util.HaversineUtil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HaversineTest {

    @Test
    fun testSamePointReturnsZeroDistance() {
        val distance = HaversineUtil.distanceKm(48.8566, 2.3522, 48.8566, 2.3522)
        assertEquals(0.0, distance, 0.001)
    }

    @Test
    fun testParisToLondonDistance() {
        // Paris (48.8566, 2.3522) to London (51.5074, -0.1278) is approx ~343 km
        val distanceKm = HaversineUtil.distanceKm(48.8566, 2.3522, 51.5074, -0.1278)
        assertTrue(distanceKm > 330.0 && distanceKm < 360.0)
    }

    @Test
    fun testMetersConversion() {
        val distanceKm = HaversineUtil.distanceKm(48.8566, 2.3522, 48.8576, 2.3522)
        val distanceMeters = HaversineUtil.distanceMeters(48.8566, 2.3522, 48.8576, 2.3522)
        assertEquals(distanceKm * 1000.0, distanceMeters, 0.01)
    }
}
