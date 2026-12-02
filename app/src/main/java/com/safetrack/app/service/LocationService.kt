package com.safetrack.app.service

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import com.google.android.gms.location.*
import com.safetrack.app.util.Constants
import com.safetrack.app.util.PermissionHelper
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * Localisation GPS du téléphone (Fused Location Provider, avec repli sur le LocationManager
 * natif si les services Google ne sont pas disponibles). Fonctionne sans Internet.
 */
@Singleton
class LocationService @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val fusedLocationClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(context)

    private val locationManager: LocationManager =
        context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    fun hasPermission(): Boolean =
        PermissionHelper.hasPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) ||
            PermissionHelper.hasPermission(context, android.Manifest.permission.ACCESS_COARSE_LOCATION)

    @SuppressLint("MissingPermission")
    fun getLocationFlow(): Flow<Location> = callbackFlow {
        if (!hasPermission()) {
            close()
            return@callbackFlow
        }

        val fusedCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let { trySend(it) }
            }
        }
        val nativeListener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                trySend(location)
            }
            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }
        var nativeStarted = false

        fun startNative() {
            if (nativeStarted) return
            try {
                listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
                    .filter { locationManager.isProviderEnabled(it) }
                    .forEach { provider ->
                        locationManager.requestLocationUpdates(
                            provider,
                            Constants.LOCATION_INTERVAL_MS,
                            2.0f,
                            nativeListener,
                            Looper.getMainLooper()
                        )
                        nativeStarted = true
                    }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        // Position connue immédiatement disponible (accélère le premier SMS)
        try {
            fusedLocationClient.lastLocation.addOnSuccessListener { loc ->
                if (loc != null && System.currentTimeMillis() - loc.time < 2 * 60_000L) trySend(loc)
            }
        } catch (_: Exception) {}

        try {
            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, Constants.LOCATION_INTERVAL_MS)
                .setMinUpdateIntervalMillis(Constants.LOCATION_FASTEST_INTERVAL_MS)
                .build()
            fusedLocationClient.requestLocationUpdates(request, fusedCallback, Looper.getMainLooper())
                .addOnFailureListener { startNative() }
        } catch (e: Exception) {
            startNative()
        }

        awaitClose {
            try { fusedLocationClient.removeLocationUpdates(fusedCallback) } catch (_: Exception) {}
            if (nativeStarted) {
                try { locationManager.removeUpdates(nativeListener) } catch (_: Exception) {}
            }
        }
    }

    /** Position actuelle (dernière connue récente, sinon nouvelle mesure), ou null après [timeoutMs]. */
    @SuppressLint("MissingPermission")
    suspend fun getCurrentLocation(timeoutMs: Long = 10_000L): Location? {
        if (!hasPermission()) return null
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                try {
                    fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                        .addOnSuccessListener { loc ->
                            if (cont.isActive) cont.resume(loc ?: lastKnownNative())
                        }
                        .addOnFailureListener { if (cont.isActive) cont.resume(lastKnownNative()) }
                } catch (e: Exception) {
                    if (cont.isActive) cont.resume(lastKnownNative())
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun lastKnownNative(): Location? = try {
        listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .mapNotNull { locationManager.getLastKnownLocation(it) }
            .maxByOrNull { it.time }
    } catch (_: Exception) {
        null
    }
}
