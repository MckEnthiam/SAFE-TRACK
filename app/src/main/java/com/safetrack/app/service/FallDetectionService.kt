package com.safetrack.app.service

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FallDetectionService @Inject constructor(
    @ApplicationContext private val context: Context
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val logic = FallDetectionLogic()

    private val _fallDetectedEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val fallDetectedEvent: SharedFlow<Unit> = _fallDetectedEvent.asSharedFlow()

    private var isListening = false

    fun startListening() {
        if (!isListening && accelerometer != null) {
            sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_GAME)
            isListening = true
            logic.reset()
        }
    }

    fun stopListening() {
        if (isListening) {
            sensorManager.unregisterListener(this)
            isListening = false
            logic.reset()
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        val timestampMs = System.currentTimeMillis()
        val state = logic.processSample(
            event.values[0],
            event.values[1],
            event.values[2],
            timestampMs
        )
        if (state == FallDetectionLogic.State.FALL_CONFIRMED) {
            _fallDetectedEvent.tryEmit(Unit)
            logic.reset()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
