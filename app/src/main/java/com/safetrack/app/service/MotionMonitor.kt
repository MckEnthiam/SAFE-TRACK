package com.safetrack.app.service

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager

/**
 * Détection de secousse et de chute à partir de l'accéléromètre, utilisée par le service
 * de protection (fonctionne écran éteint grâce au verrou de veille du service).
 */
class MotionMonitor(
    context: Context,
    private val onShake: () -> Unit,
    private val onFall: () -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelerometer: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val shakeLogic = ShakeDetectorLogic()
    private val fallLogic = FallDetectionLogic()

    private var listening = false
    private var shakeEnabled = false
    private var fallEnabled = false

    fun start(shake: Boolean, fall: Boolean) {
        shakeEnabled = shake
        fallEnabled = fall
        if (!shake && !fall) {
            stop()
            return
        }
        if (!listening && accelerometer != null) {
            shakeLogic.reset()
            fallLogic.reset()
            listening = sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    fun stop() {
        if (listening) {
            sensorManager.unregisterListener(this)
            listening = false
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        val now = System.currentTimeMillis()
        val (x, y, z) = Triple(event.values[0], event.values[1], event.values[2])
        if (shakeEnabled && shakeLogic.processSample(x, y, z, now)) onShake()
        if (fallEnabled && fallLogic.processSample(x, y, z, now) == FallDetectionLogic.State.FALL_CONFIRMED) {
            fallLogic.reset()
            onFall()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
