package com.safetrack.app.data.ble

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.safetrack.app.util.PermissionHelper
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Détection des balises Bluetooth Low Energy (porte-clés « iTag », balises anti-perte…)
 * fixées sur les objets à surveiller.
 */
@Singleton
class BleScanner @Inject constructor(
    @ApplicationContext private val context: Context
) {
    data class Device(val address: String, val name: String?, val rssi: Int)

    private fun adapter(): BluetoothAdapter? =
        try { context.getSystemService(BluetoothManager::class.java)?.adapter } catch (_: Exception) { null }

    fun isSupported(): Boolean =
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE) && adapter() != null

    fun isEnabled(): Boolean = try { adapter()?.isEnabled == true } catch (_: Exception) { false }

    fun requiredPermissions(): List<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            listOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    fun hasPermissions(): Boolean = PermissionHelper.hasAll(context, requiredPermissions())

    /** Explique pourquoi la détection est impossible, ou null si tout est prêt. */
    fun unavailableReason(): String? = when {
        !isSupported() -> "Cet appareil ne prend pas en charge le Bluetooth Low Energy."
        !hasPermissions() -> "Autorisez l'accès aux appareils Bluetooth à proximité."
        !isEnabled() -> "Activez le Bluetooth du téléphone."
        else -> null
    }

    /**
     * Flux des balises captées. Avec [addresses], seules ces balises sont recherchées
     * (un balayage filtré continue de fonctionner écran éteint).
     */
    @SuppressLint("MissingPermission")
    fun scan(addresses: Set<String>? = null): Flow<Device> = callbackFlow {
        val scanner = try {
            if (unavailableReason() == null) adapter()?.bluetoothLeScanner else null
        } catch (_: Exception) {
            null
        }
        if (scanner == null) {
            close()
            return@callbackFlow
        }

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val device = result.device ?: return
                val name = try {
                    result.scanRecord?.deviceName ?: device.name
                } catch (_: SecurityException) {
                    null
                }
                trySend(Device(device.address.uppercase(), name, result.rssi))
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                results.forEach { onScanResult(ScanSettings.CALLBACK_TYPE_ALL_MATCHES, it) }
            }

            override fun onScanFailed(errorCode: Int) {
                close()
            }
        }

        val filters = addresses
            ?.filter { BluetoothAdapter.checkBluetoothAddress(it.uppercase()) }
            ?.map { ScanFilter.Builder().setDeviceAddress(it.uppercase()).build() }
        val settings = ScanSettings.Builder()
            .setScanMode(if (addresses == null) ScanSettings.SCAN_MODE_LOW_LATENCY else ScanSettings.SCAN_MODE_BALANCED)
            .build()

        try {
            if (filters != null && filters.isEmpty()) {
                close()
                return@callbackFlow
            }
            scanner.startScan(filters, settings, callback)
        } catch (e: Exception) {
            close()
            return@callbackFlow
        }

        awaitClose {
            try { scanner.stopScan(callback) } catch (_: Exception) {}
        }
    }
}
