package dev.dumblauncher

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import kotlin.math.abs
import kotlin.math.log10

/** Standing or held on its long edge. Lying flat doesn't count: then there is no telling which way it points. */
fun isSideways(x: Float, y: Float) = abs(x) > 6.5f && abs(y) < 5f

fun isUpright(x: Float, y: Float) = abs(y) > 6.5f && abs(x) < 5f

/**
 * How bright the clock should be in a room of [lux]: a faint glow in the dark, like a phone's always-on screen,
 * and just enough to read it in a lit room. Eyes judge light by its ratio, so this follows the logarithm.
 */
fun clockBrightness(lux: Float): Float {
    val room = log10(lux.coerceIn(1f, 1000f)) / 3
    return 0.02f + 0.28f * room * room
}

/** Reads which way the phone is held, and whether something covers its front. */
class Tilt(context: Context, private val onChange: (x: Float, y: Float, covered: Boolean) -> Unit) : SensorEventListener {
    private val sensors = context.getSystemService(SensorManager::class.java)
    private var covered = false

    fun start() {
        for (type in listOf(Sensor.TYPE_PROXIMITY, Sensor.TYPE_ACCELEROMETER)) {
            sensors.getDefaultSensor(type)?.let { sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
        }
    }

    fun stop() = sensors.unregisterListener(this)

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_PROXIMITY) {
            covered = event.values[0] < minOf(event.sensor.maximumRange, 5f)
        } else {
            onChange(event.values[0], event.values[1], covered)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
}

/** Watches for a few seconds after locking, then reports whether the phone was put on its side. */
fun watchForSideways(context: Context, onDone: (Boolean) -> Unit) {
    val handler = Handler(Looper.getMainLooper())
    var steady = 0
    var finished = false
    lateinit var tilt: Tilt
    fun finish(result: Boolean) {
        if (finished) return
        finished = true
        tilt.stop()
        handler.removeCallbacksAndMessages(null)
        onDone(result)
    }
    tilt = Tilt(context) { x, y, covered ->
        steady = if (isSideways(x, y) && !covered) steady + 1 else 0
        if (steady >= 5) finish(true)
    }
    tilt.start()
    handler.postDelayed({ finish(false) }, 5000)
}
