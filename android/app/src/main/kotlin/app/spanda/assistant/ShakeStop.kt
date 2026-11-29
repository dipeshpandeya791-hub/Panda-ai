package app.spanda.assistant

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import app.spanda.core.input.ShakeDetector
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Listens for a shake only while something is running. */
@Singleton
class ShakeStop @Inject constructor(@ApplicationContext context: Context) : SensorEventListener {
    private val sensors = context.getSystemService(SensorManager::class.java)
    private var onShake: (() -> Unit)? = null
    private var detector = ShakeDetector()

    fun start(action: () -> Unit) {
        stop()
        val accelerometer = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        detector = ShakeDetector()
        onShake = action
        sensors.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_GAME)
    }

    fun stop() {
        onShake = null
        sensors.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val v = event.values
        if (detector.sample(v[0], v[1], v[2], SystemClock.elapsedRealtime())) onShake?.invoke()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
