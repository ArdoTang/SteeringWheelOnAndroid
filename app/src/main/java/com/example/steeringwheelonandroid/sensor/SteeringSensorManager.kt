package com.example.steeringwheelonandroid.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.pow

data class SteeringState(
    /** Tilt relative to the calibrated centre in degrees. Positive = tilted clockwise / steering right. */
    val angleDegrees: Float = 0f,
    /** Shaped steering output in -1..1 (negative = steer left, positive = steer right). */
    val steering: Float = 0f,
    val deadzoneDegrees: Float = SteeringSensorManager.DEFAULT_DEADZONE_DEGREES,
    val maxAngleDegrees: Float = SteeringSensorManager.DEFAULT_MAX_ANGLE_DEGREES,
    val sensorAvailable: Boolean = false,
)

/**
 * Turns the phone into a steering wheel using the rotation vector sensor.
 *
 * Coordinate convention: Android's device frame has +X to the right, +Y up and +Z out of the
 * screen (defined in the natural portrait orientation). Holding the phone in landscape like a
 * steering wheel and tilting it in its own plane is a rotation about the device's +Z axis.
 * With a right-handed frame, tilting the left edge down is a positive rotation around +Z, so
 * we negate it: positive [SteeringState.angleDegrees] means "tilted right / steer right".
 *
 * To stay independent of how the phone is held (flat, mounted, vertical) we store the
 * rotation matrix at calibration time (`R_ref`) and extract the Z-twist of the relative
 * rotation `D = R_ref^T * R_cur` in the calibrated device frame:
 *     theta = atan2(D[1,0], D[0,0])
 */
class SteeringSensorManager(context: Context) {

    private val sensorManager: SensorManager? =
        context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    private val rotationSensor: Sensor? = sensorManager?.let { manager ->
        manager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    }

    private val _state = MutableStateFlow(SteeringState(sensorAvailable = rotationSensor != null))
    val state: StateFlow<SteeringState> = _state.asStateFlow()

    private val lock = Any()
    private val currentMatrix = FloatArray(9)
    private val referenceMatrix = FloatArray(9)
    private var referenceValid = false
    private var filteredAngle = 0f

    @Volatile
    private var deadzoneDegrees = DEFAULT_DEADZONE_DEGREES

    @Volatile
    private var maxAngleDegrees = DEFAULT_MAX_ANGLE_DEGREES

    @Volatile
    private var listening = false
    private var lastPublishNanos = 0L

    private val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent?) {
            val e = event ?: return
            if (e.sensor?.type != Sensor.TYPE_GAME_ROTATION_VECTOR &&
                e.sensor?.type != Sensor.TYPE_ROTATION_VECTOR
            ) {
                return
            }
            val values = e.values ?: return
            if (values.size < 3) return
            SensorManager.getRotationMatrixFromVector(currentMatrix, values)

            val snapshot: SteeringState
            synchronized(lock) {
                if (!referenceValid) {
                    System.arraycopy(currentMatrix, 0, referenceMatrix, 0, 9)
                    referenceValid = true
                    filteredAngle = 0f
                }
                val rawAngle = -relativeZTwistDegrees(referenceMatrix, currentMatrix)
                // Low-pass filter hides sensor jitter while keeping response quick enough for steering.
                filteredAngle += SMOOTHING_FACTOR * (rawAngle - filteredAngle)
                val maxA = maxAngleDegrees
                val angle = filteredAngle.coerceIn(-(maxA + OVERRANGE_DEGREES), maxA + OVERRANGE_DEGREES)
                snapshot = buildState(angle, maxA, deadzoneDegrees)
            }

            val now = System.nanoTime()
            if (now - lastPublishNanos >= UI_PUBLISH_INTERVAL_NANOS) {
                lastPublishNanos = now
                _state.value = snapshot
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    /** Registers the rotation vector listener. Safe to call when no sensor exists. */
    fun start() {
        if (listening) return
        val manager = sensorManager ?: return
        val sensor = rotationSensor
        if (sensor == null) {
            _state.value = _state.value.copy(sensorAvailable = false, steering = 0f, angleDegrees = 0f)
            return
        }
        listening = manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        _state.value = _state.value.copy(sensorAvailable = listening)
    }

    /** Unregisters the sensor listener. */
    fun stop() {
        if (!listening) return
        sensorManager?.unregisterListener(listener)
        listening = false
    }

    /** Sets the current phone attitude as the 0 degree centre and clears the steering output. */
    fun calibrate() {
        synchronized(lock) {
            referenceValid = false
            filteredAngle = 0f
        }
        _state.value = _state.value.copy(angleDegrees = 0f, steering = 0f)
    }

    fun setDeadzone(degrees: Float) {
        deadzoneDegrees = degrees.coerceIn(0f, 20f)
    }

    fun setMaxAngle(degrees: Float) {
        maxAngleDegrees = degrees.coerceIn(15f, 75f)
    }

    private fun buildState(angle: Float, maxA: Float, deadzone: Float): SteeringState {
        val usableRange = (maxA - deadzone).coerceAtLeast(1f)
        val magnitude = ((abs(angle) - deadzone) / usableRange).coerceIn(0f, 1f)
        // Progressive (non-linear) curve: finer resolution around the centre, full lock at max angle.
        val curved = magnitude.pow(CURVE_EXPONENT)
        val steering = if (magnitude <= 0f) 0f else curved * (if (angle < 0f) -1f else 1f)
        return SteeringState(
            angleDegrees = angle,
            steering = steering,
            deadzoneDegrees = deadzone,
            maxAngleDegrees = maxA,
            sensorAvailable = true,
        )
    }

    companion object {
        const val DEFAULT_DEADZONE_DEGREES = 1.5f    // 原本 3f，縮小為 1.5 度（由遊戲死區負責防抖即可）
        const val DEFAULT_MAX_ANGLE_DEGREES = 28f    // 原本 40f，改為 28 度滿舵，手感更跟手
        private const val SMOOTHING_FACTOR = 0.28f   // 原本 0.22f，略微加快轉向反應速度
        private const val CURVE_EXPONENT = 1.0f      // 原本 1.6f，改為 1.0f 線性輸出，避免小角度訊號被吃掉
        private const val OVERRANGE_DEGREES = 5f
        private const val UI_PUBLISH_INTERVAL_NANOS = 16_000_000L


        /**
         * Z-axis rotation angle (degrees) of `reference^T * current`.
         * Both matrices are row-major 3x3 rotation matrices mapping device -> world.
         * The first column of the product is the current device X axis expressed in the
         * calibrated device frame; atan2(y, x) is the twist around the calibrated Z axis.
         */
        internal fun relativeZTwistDegrees(reference: FloatArray, current: FloatArray): Float {
            val x = reference[0] * current[0] + reference[3] * current[3] + reference[6] * current[6]
            val y = reference[1] * current[0] + reference[4] * current[3] + reference[7] * current[6]
            return Math.toDegrees(atan2(y.toDouble(), x.toDouble())).toFloat()
        }
    }
}
