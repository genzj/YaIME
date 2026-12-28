package info.genzj.yaime.keyboard.gesture

interface RepeatableButtonCallbacks {
    fun onRepeatAction()
    fun onTapClick()
    fun onPressedChanged(pressed: Boolean)
    fun scheduleRepeat(delayMs: Long, token: Int)
    fun cancelRepeat()
}

/**
 * Pure-Kotlin hold-to-repeat state machine for non-Canvas action buttons (e.g. Symbol and
 * Clipboard panel Backspace buttons), matching [KeyGestureDetector]'s repeat cadence.
 */
class RepeatableButtonController(
    private val callbacks: RepeatableButtonCallbacks,
    private val initialDelayMs: Long = KeyGestureDetector.DEFAULT_REPEAT_INITIAL_DELAY_MS,
    private val repeatIntervalMs: Long = KeyGestureDetector.DEFAULT_REPEAT_INTERVAL_MS
) {
    private var isPressed: Boolean = false
    private var hasRepeated: Boolean = false
    private var tokenCounter: Int = 0

    fun onDown() {
        cancelTimers()
        isPressed = true
        hasRepeated = false
        val token = ++tokenCounter
        callbacks.onPressedChanged(true)
        callbacks.scheduleRepeat(initialDelayMs, token)
    }

    fun onMove(insideBounds: Boolean) {
        if (!isPressed) return
        if (!insideBounds) {
            onCancel()
        }
    }

    fun onUp(insideBounds: Boolean) {
        if (!isPressed) return
        val shouldTap = insideBounds && !hasRepeated
        cancelTimers()
        isPressed = false
        hasRepeated = false
        callbacks.onPressedChanged(false)
        if (shouldTap) {
            callbacks.onTapClick()
        }
    }

    fun onCancel() {
        if (!isPressed && !hasRepeated) {
            cancelTimers()
            return
        }
        cancelTimers()
        isPressed = false
        hasRepeated = false
        callbacks.onPressedChanged(false)
    }

    fun onRepeatTimeout(token: Int) {
        if (!isPressed || token != tokenCounter) return
        hasRepeated = true
        callbacks.onRepeatAction()
        callbacks.scheduleRepeat(repeatIntervalMs, token)
    }

    private fun cancelTimers() {
        tokenCounter++
        callbacks.cancelRepeat()
    }
}
