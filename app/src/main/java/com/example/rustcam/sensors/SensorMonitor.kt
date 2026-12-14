package com.example.rustcam.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.atan2
import kotlin.math.sqrt

data class MotionState(
    val rollDegrees: Float = 0f,
    val pitchDegrees: Float = 0f,
    val iconRotationDegrees: Float = 0f,
    val gyroShakeRadPerSec: Float = 0f,
    val isTripodStable: Boolean = false
)

class SensorMonitor(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accel = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val gyro = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

    private val _motion = MutableStateFlow(MotionState())
    val motion: StateFlow<MotionState> = _motion.asStateFlow()

    private var smoothRoll = 0f
    private var smoothShake = 0f

    fun start() {
        accel?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
        gyro?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    fun stop() {
        sensorManager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                val ax = event.values[0]
                val ay = event.values[1]
                val az = event.values[2]
                val roll = Math.toDegrees(atan2(ax.toDouble(), ay.toDouble())).toFloat()
                val pitch = Math.toDegrees(atan2(az.toDouble(), hypot2(ax, ay).toDouble())).toFloat()
                smoothRoll = smoothRoll * 0.85f + roll * 0.15f

                val iconRot = when {
                    roll in 45f..135f -> -90f
                    roll in -135f..-45f -> 90f
                    roll > 135f || roll < -135f -> 180f
                    else -> 0f
                }

                _motion.value = _motion.value.copy(
                    rollDegrees = smoothRoll,
                    pitchDegrees = pitch,
                    iconRotationDegrees = iconRot
                )
            }
            Sensor.TYPE_GYROSCOPE -> {
                val gx = event.values[0]
                val gy = event.values[1]
                val gz = event.values[2]
                val mag = sqrt(gx * gx + gy * gy + gz * gz)
                smoothShake = smoothShake * 0.8f + mag * 0.2f
                _motion.value = _motion.value.copy(
                    gyroShakeRadPerSec = smoothShake,
                    isTripodStable = smoothShake < 0.035f
                )
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun hypot2(a: Float, b: Float): Float = sqrt(a * a + b * b)
}
