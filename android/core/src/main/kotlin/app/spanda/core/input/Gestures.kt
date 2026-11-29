package app.spanda.core.input

import kotlin.math.sqrt

/**
 * Groups quick taps. One tap talks, two open the app, three stop everything.
 * Call [tap] for each tap and [flush] after [WINDOW_MS] of silence.
 */
class TapCounter {
    private var count = 0
    private var last = 0L

    /** Returns 3 immediately on the third tap so that STOP is never delayed. */
    fun tap(now: Long): Int? {
        count = if (now - last <= WINDOW_MS) count + 1 else 1
        last = now
        if (count >= 3) {
            count = 0
            return 3
        }
        return null
    }

    fun flush(now: Long): Int? {
        if (count == 0 || now - last < WINDOW_MS) return null
        val result = count
        count = 0
        return result
    }

    companion object {
        const val WINDOW_MS = 320L
    }
}

/** Detects a deliberate shake: several strong movements within a short time. */
class ShakeDetector {
    private val peaks = ArrayDeque<Long>()

    /** Accelerometer values in m/s². Returns true once per shake. */
    fun sample(x: Float, y: Float, z: Float, now: Long): Boolean {
        val force = sqrt(x * x + y * y + z * z) / 9.80665f
        if (force < FORCE) return false
        if (peaks.isNotEmpty() && now - peaks.last() < GAP_MS) return false
        peaks.addLast(now)
        while (peaks.isNotEmpty() && now - peaks.first() > WINDOW_MS) peaks.removeFirst()
        if (peaks.size < PEAKS) return false
        peaks.clear()
        return true
    }

    private companion object {
        const val FORCE = 2.3f
        const val GAP_MS = 90L
        const val WINDOW_MS = 900L
        const val PEAKS = 3
    }
}
