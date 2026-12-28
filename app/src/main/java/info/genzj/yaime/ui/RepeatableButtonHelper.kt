package info.genzj.yaime.ui

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import info.genzj.yaime.keyboard.gesture.KeyGestureDetector
import info.genzj.yaime.keyboard.gesture.RepeatableButtonCallbacks
import info.genzj.yaime.keyboard.gesture.RepeatableButtonController

/**
 * Attaches hold-to-repeat touch handling (350ms initial delay, 55ms repeat interval) to any
 * Android [View] while preserving accessibility [View.performClick] semantics.
 */
class RepeatableButtonHelper private constructor(
    private val view: View,
    private val controller: RepeatableButtonController
) {
    fun cancel() {
        controller.onCancel()
    }

    companion object {
        @SuppressLint("ClickableViewAccessibility")
        fun attach(
            view: View,
            initialDelayMs: Long = KeyGestureDetector.DEFAULT_REPEAT_INITIAL_DELAY_MS,
            repeatIntervalMs: Long = KeyGestureDetector.DEFAULT_REPEAT_INTERVAL_MS,
            onPressedChanged: ((Boolean) -> Unit)? = null,
            onAction: () -> Unit
        ): RepeatableButtonHelper {
            val handler = Handler(Looper.getMainLooper())
            val touchSlop = ViewConfiguration.get(view.context).scaledTouchSlop.toFloat()
            var repeatRunnable: Runnable? = null

            lateinit var controller: RepeatableButtonController
            controller = RepeatableButtonController(
                callbacks = object : RepeatableButtonCallbacks {
                    override fun onRepeatAction() {
                        onAction()
                    }

                    override fun onTapClick() {
                        view.performClick()
                    }

                    override fun onPressedChanged(pressed: Boolean) {
                        view.isPressed = pressed
                        onPressedChanged?.invoke(pressed)
                    }

                    override fun scheduleRepeat(delayMs: Long, token: Int) {
                        repeatRunnable?.let { handler.removeCallbacks(it) }
                        val r = Runnable { controller.onRepeatTimeout(token) }
                        repeatRunnable = r
                        handler.postDelayed(r, delayMs)
                    }

                    override fun cancelRepeat() {
                        repeatRunnable?.let { handler.removeCallbacks(it) }
                        repeatRunnable = null
                    }
                },
                initialDelayMs = initialDelayMs,
                repeatIntervalMs = repeatIntervalMs
            )

            view.setOnClickListener { onAction() }
            view.setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        controller.onDown()
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        controller.onMove(isPointInside(v, event.x, event.y, touchSlop))
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        controller.onUp(isPointInside(v, event.x, event.y, touchSlop))
                        true
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        controller.onCancel()
                        true
                    }
                    else -> false
                }
            }
            view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = Unit
                override fun onViewDetachedFromWindow(v: View) {
                    controller.onCancel()
                }
            })

            return RepeatableButtonHelper(view, controller)
        }

        private fun isPointInside(view: View, x: Float, y: Float, slop: Float): Boolean {
            return x >= -slop && x <= view.width + slop && y >= -slop && y <= view.height + slop
        }
    }
}
