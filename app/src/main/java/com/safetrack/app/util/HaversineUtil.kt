package com.safetrack.app.util

import kotlin.math.*

object HaversineUtil {
    /**
     * Calculates the great-circle distance between two points (in km).
     */
    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = Constants.HAVERSINE_EARTH_RADIUS_KM
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return r * c
    }

    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double =
        distanceKm(lat1, lon1, lat2, lon2) * 1000.0
}
