package com.example.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.example.physics.Vec2
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

/**
 * Battery-safe tilt sensor controller providing smoothed, clamped [-1, 1] parallax vectors.
 * Uses TYPE_GRAVITY with TYPE_ACCELEROMETER fallback and no-ops cleanly if unavailable.
 * Call [start] strictly in ON_RESUME and [stop] strictly in ON_PAUSE.
 */
class ParallaxSensorController(
    context: Context,
    initialEnabled: Boolean = true
) : SensorEventListener {

    private val sensorManager: SensorManager? =
        context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    private val activeSensor: Sensor? = sensorManager?.let { manager ->
        manager.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    }

    private val _offset = MutableStateFlow(Vec2.ZERO)
    val offset: StateFlow<Vec2> = _offset.asStateFlow()

    @Volatile private var enabled: Boolean = initialEnabled
    private var registered = false
    private var smoothX = 0f
    private var smoothY = 0f

    fun setEnabled(isEnabled: Boolean) {
        if (enabled == isEnabled) return
        enabled = isEnabled
        if (!isEnabled) {
            stop()
            smoothX = 0f
            smoothY = 0f
            _offset.value = Vec2.ZERO
        } else {
            start()
        }
    }

    fun start() {
        if (!enabled || registered) return
        val manager = sensorManager ?: return
        val sensor = activeSensor ?: return
        registered = runCatching {
            manager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
        }.getOrDefault(false)
    }

    fun stop() {
        if (!registered) return
        registered = false
        runCatching {
            sensorManager?.unregisterListener(this)
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (!enabled || event == null || event.values.size < 2) return
        val rawX = (event.values[0] / MAX_TILT_G).coerceIn(-1f, 1f)
        val rawY = (event.values[1] / MAX_TILT_G).coerceIn(-1f, 1f)
        if (!rawX.isFinite() || !rawY.isFinite()) return

        // Low-pass EMA smoothing (alpha = 0.1f) with small deadzone to prevent jitter
        smoothX += (rawX - smoothX) * EMA_ALPHA
        smoothY += (rawY - smoothY) * EMA_ALPHA

        val outX = if (abs(smoothX) < DEADZONE) 0f else smoothX
        val outY = if (abs(smoothY) < DEADZONE) 0f else smoothY

        // Emit only when visibly changed to avoid redundant Compose recompositions
        val prev = _offset.value
        if (abs(outX - prev.x) >= EMIT_EPSILON || abs(outY - prev.y) >= EMIT_EPSILON) {
            _offset.value = Vec2(outX, outY)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    companion object {
        private const val EMA_ALPHA = 0.10f
        private const val MAX_TILT_G = 6.5f
        private const val DEADZONE = 0.03f
        private const val EMIT_EPSILON = 0.008f
    }
}
