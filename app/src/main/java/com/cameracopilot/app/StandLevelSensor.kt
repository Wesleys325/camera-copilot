package com.cameracopilot.app

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import kotlin.math.atan2

class StandLevelSensor(
    context: Context,
    private val displayRotationProvider: () -> Int,
    private val onStandRollChanged: (Float) -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var filteredRoll = 0f
    private var initialized = false

    fun start() {
        sensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
    }

    fun stop() {
        sensorManager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val gx = event.values[0]
        val gy = event.values[1]
        val (screenRight, screenUp) = when (displayRotationProvider()) {
            Surface.ROTATION_90 -> -gy to gx
            Surface.ROTATION_180 -> -gx to -gy
            Surface.ROTATION_270 -> gy to -gx
            else -> gx to gy
        }
        val rawRoll = Math.toDegrees(atan2(-screenRight.toDouble(), screenUp.toDouble())).toFloat()
        if (!initialized) {
            filteredRoll = rawRoll
            initialized = true
        } else {
            filteredRoll += 0.2f * (rawRoll - filteredRoll)
        }
        onStandRollChanged(filteredRoll)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
