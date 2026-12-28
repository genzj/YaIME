package info.genzj.yaime.keyboard.gesture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RepeatableButtonControllerTest {

    private class FakeCallbacks : RepeatableButtonCallbacks {
        var repeatActions = 0
        var tapClicks = 0
        val pressedHistory = mutableListOf<Boolean>()
        var scheduledDelayMs: Long? = null
        var scheduledToken: Int? = null
        var cancelCount = 0

        override fun onRepeatAction() { repeatActions++ }
        override fun onTapClick() { tapClicks++ }
        override fun onPressedChanged(pressed: Boolean) { pressedHistory.add(pressed) }
        override fun scheduleRepeat(delayMs: Long, token: Int) {
            scheduledDelayMs = delayMs
            scheduledToken = token
        }
        override fun cancelRepeat() {
            scheduledDelayMs = null
            scheduledToken = null
            cancelCount++
        }
    }

    @Test
    fun quickTapInsideBoundsInvokesTapClickOnce() {
        val cb = FakeCallbacks()
        val ctrl = RepeatableButtonController(cb)

        ctrl.onDown()
        assertEquals(listOf(true), cb.pressedHistory)
        assertEquals(KeyGestureDetector.DEFAULT_REPEAT_INITIAL_DELAY_MS, cb.scheduledDelayMs)

        ctrl.onUp(insideBounds = true)
        assertEquals(listOf(true, false), cb.pressedHistory)
        assertEquals(1, cb.tapClicks)
        assertEquals(0, cb.repeatActions)
        assertNull(cb.scheduledToken)
    }

    @Test
    fun holdRepeatsAtConfiguredCadenceAndSkipsTrailingTapOnRelease() {
        val cb = FakeCallbacks()
        val ctrl = RepeatableButtonController(cb)

        ctrl.onDown()
        val token = cb.scheduledToken!!
        assertEquals(350L, cb.scheduledDelayMs)

        ctrl.onRepeatTimeout(token)
        assertEquals(1, cb.repeatActions)
        assertEquals(55L, cb.scheduledDelayMs)

        ctrl.onRepeatTimeout(token)
        ctrl.onRepeatTimeout(token)
        assertEquals(3, cb.repeatActions)

        ctrl.onUp(insideBounds = true)
        assertEquals(0, cb.tapClicks)
        assertEquals(3, cb.repeatActions)
        assertEquals(listOf(true, false), cb.pressedHistory)
        assertNull(cb.scheduledToken)

        // Stale timer callback after release is ignored
        ctrl.onRepeatTimeout(token)
        assertEquals(3, cb.repeatActions)
    }

    @Test
    fun draggingOutsideBoundsCancelsRepeatAndSuppressesTap() {
        val cb = FakeCallbacks()
        val ctrl = RepeatableButtonController(cb)

        ctrl.onDown()
        val token = cb.scheduledToken!!
        ctrl.onMove(insideBounds = false)
        assertEquals(listOf(true, false), cb.pressedHistory)
        assertNull(cb.scheduledToken)

        // Stale repeat and release do nothing
        ctrl.onRepeatTimeout(token)
        ctrl.onUp(insideBounds = false)
        assertEquals(0, cb.repeatActions)
        assertEquals(0, cb.tapClicks)
    }

    @Test
    fun cancelMidRepeatStopsFurtherTicksImmediately() {
        val cb = FakeCallbacks()
        val ctrl = RepeatableButtonController(cb)

        ctrl.onDown()
        val token = cb.scheduledToken!!
        ctrl.onRepeatTimeout(token)
        assertEquals(1, cb.repeatActions)

        ctrl.onCancel()
        assertEquals(listOf(true, false), cb.pressedHistory)
        assertNull(cb.scheduledToken)

        ctrl.onRepeatTimeout(token)
        assertEquals(1, cb.repeatActions)
    }
}
