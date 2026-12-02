// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.security

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.abs

/**
 * Detects a deliberate face-down phone flip ("Flip-to-Escape") using the device accelerometer.
 * Requires the phone to first be observed face-up / upright, then held face-down (z < -7.5 m/s²)
 * steadily for ~320 ms to prevent accidental triggers while remaining near-instantaneous.
 */
class FlipToEscapeDetector(
    context: Context,
    private val onFlipDetected: () -> Unit
) : SensorEventListener {

    companion object {
        private const val FACE_UP_THRESHOLD = 2.5f
        private const val FACE_DOWN_THRESHOLD = -7.5f
        private const val MAX_LATERAL_TILT = 5.0f
        private const val HOLD_DURATION_MS = 320L
    }

    private val sensorManager = context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val sensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var wasFaceUp = false
    private var faceDownStartMs = 0L
    private var triggered = false
    private var registered = false

    fun start() {
        if (registered || sensor == null) return
        wasFaceUp = false
        faceDownStartMs = 0L
        triggered = false
        sensorManager?.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
        registered = true
    }

    fun stop() {
        if (!registered) return
        sensorManager?.unregisterListener(this)
        registered = false
        wasFaceUp = false
        faceDownStartMs = 0L
        triggered = false
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || triggered || event.values.size < 3) return
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]

        // Armed once the device has been held normally (face-up / upright)
        if (z > FACE_UP_THRESHOLD) {
            wasFaceUp = true
            faceDownStartMs = 0L
            return
        }

        if (!wasFaceUp) return

        val isFaceDown = z < FACE_DOWN_THRESHOLD && abs(x) < MAX_LATERAL_TILT && abs(y) < MAX_LATERAL_TILT
        val now = System.currentTimeMillis()
        if (isFaceDown) {
            if (faceDownStartMs == 0L) {
                faceDownStartMs = now
            } else if (now - faceDownStartMs >= HOLD_DURATION_MS) {
                triggered = true
                onFlipDetected()
            }
        } else {
            faceDownStartMs = 0L
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
