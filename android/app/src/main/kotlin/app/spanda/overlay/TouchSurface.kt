package app.spanda.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.ViewConfiguration
import android.widget.FrameLayout
import app.spanda.core.input.TapCounter
import kotlin.math.hypot

interface TouchActions {
    fun onTaps(count: Int)
    fun onLongPress()
    fun onDragStart()
    fun onDrag(dx: Int, dy: Int)

    /** Finger lifted after dragging. Velocities are in pixels per second. */
    fun onDragEnd(velocityX: Float, velocityY: Float)
}

/** The character's window. It takes every touch itself and sorts taps, long presses and drags. */
@SuppressLint("ViewConstructor")
class TouchSurface(context: Context, private val actions: TouchActions) : FrameLayout(context) {
    private val handler = Handler(Looper.getMainLooper())
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val taps = TapCounter()
    private var downX = 0f
    private var downY = 0f
    private var dragging = false
    private var longPressed = false
    private var tracker: VelocityTracker? = null

    private val longPress = Runnable {
        longPressed = true
        actions.onLongPress()
    }

    private val flushTaps = Runnable { taps.flush(SystemClock.uptimeMillis())?.let(actions::onTaps) }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = true

    override fun performClick(): Boolean {
        super.performClick()
        // Reached by accessibility tools such as TalkBack.
        actions.onTaps(1)
        return true
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        // Raw coordinates stay correct while the window moves under the finger.
        val moved = MotionEvent.obtain(event).apply { setLocation(event.rawX, event.rawY) }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.rawX
                downY = event.rawY
                dragging = false
                longPressed = false
                tracker = VelocityTracker.obtain().also { it.addMovement(moved) }
                handler.postDelayed(longPress, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE -> {
                tracker?.addMovement(moved)
                val dx = event.rawX - downX
                val dy = event.rawY - downY
                if (!dragging && !longPressed && hypot(dx, dy) > slop) {
                    dragging = true
                    handler.removeCallbacks(longPress)
                    actions.onDragStart()
                }
                if (dragging) actions.onDrag(dx.toInt(), dy.toInt())
            }
            MotionEvent.ACTION_UP -> {
                handler.removeCallbacks(longPress)
                if (dragging) {
                    tracker?.apply {
                        addMovement(moved)
                        computeCurrentVelocity(1000)
                        actions.onDragEnd(xVelocity, yVelocity)
                    }
                } else if (!longPressed) {
                    val now = SystemClock.uptimeMillis()
                    handler.removeCallbacks(flushTaps)
                    val immediate = taps.tap(now)
                    if (immediate != null) actions.onTaps(immediate)
                    else handler.postDelayed(flushTaps, TapCounter.WINDOW_MS + 10)
                }
                recycle()
            }
            MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longPress)
                if (dragging) actions.onDragEnd(0f, 0f)
                recycle()
            }
        }
        moved.recycle()
        return true
    }

    private fun recycle() {
        tracker?.recycle()
        tracker = null
    }

    fun dispose() {
        handler.removeCallbacksAndMessages(null)
        recycle()
    }
}
