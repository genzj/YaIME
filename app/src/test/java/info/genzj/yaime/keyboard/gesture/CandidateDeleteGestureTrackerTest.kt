package info.genzj.yaime.keyboard.gesture

import info.genzj.yaime.rime.CandidateDeleteOutcome
import info.genzj.yaime.rime.RimeEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CandidateDeleteGestureTrackerTest {

    private fun barTracker() = CandidateDeleteGestureTracker(
        CandidateDeleteGestureConfig(
            touchSlopPx = 20f,
            immediateDragUpThresholdPx = 32f,
            verticalDominanceRatio = 1.2f,
            dropZoneDisarmHysteresisPx = 26f,
            allowImmediateUpDrag = true
        )
    )

    private fun gridTracker() = CandidateDeleteGestureTracker(
        CandidateDeleteGestureConfig(
            touchSlopPx = 20f,
            immediateDragUpThresholdPx = 32f,
            verticalDominanceRatio = 1.2f,
            dropZoneDisarmHysteresisPx = 26f,
            allowImmediateUpDrag = false
        )
    )

    @Test
    fun quickTapWithinSlopSelectsCandidate() {
        val tracker = barTracker()
        tracker.onDown(candidateIndex = 3, candidateText = "钟果", rawX = 120f, rawY = 1500f)
        assertEquals(CandidateDragAction.None, tracker.onMove(126f, 1496f, dropZoneArmRawY = 1400f))
        assertEquals(CandidateDragAction.Tap(3), tracker.onUp(126f, 1496f, dropZoneArmRawY = 1400f))
        assertFalse(tracker.isDragging)
        assertFalse(tracker.isPending)
    }

    @Test
    fun horizontalSwipeInBarDefersToScrollWithoutTapOrDelete() {
        val tracker = barTracker()
        tracker.onDown(0, "中国", 200f, 1500f)
        assertEquals(CandidateDragAction.CancelPending, tracker.onMove(228f, 1496f, dropZoneArmRawY = 1400f))
        assertEquals(CandidateDragAction.None, tracker.onMove(280f, 1440f, dropZoneArmRawY = 1400f))
        assertEquals(CandidateDragAction.None, tracker.onUp(280f, 1440f, dropZoneArmRawY = 1400f))
    }

    @Test
    fun immediateUpwardDragInBarEngagesWithoutCancellingBetweenSlopAndThreshold() {
        val tracker = barTracker()
        val armY = 1400f
        tracker.onDown(0, "钟果", 120f, 1500f)

        // Move straight up 24px (> touchSlop 20px, < immediate threshold 32px): must stay pending
        assertEquals(CandidateDragAction.None, tracker.onMove(122f, 1476f, armY))
        assertTrue(tracker.isPending)

        // Continue up to -36px: engages drag-to-delete (not yet armed)
        val started = tracker.onMove(122f, 1464f, armY)
        assertEquals(
            CandidateDragAction.DragStarted(0, "钟果", 122f, 1464f, isArmed = false),
            started
        )
        assertTrue(tracker.isDragging)

        // Drag into drop zone (rawY <= armY): arms!
        val armed = tracker.onMove(122f, 1395f, armY)
        assertEquals(
            CandidateDragAction.DragMoved(0, "钟果", 122f, 1395f, isArmed = true, armedChanged = true),
            armed
        )

        // Small downward jitter within 26px hysteresis keeps armed
        val jitter = tracker.onMove(125f, 1418f, armY)
        assertEquals(
            CandidateDragAction.DragMoved(0, "钟果", 125f, 1418f, isArmed = true, armedChanged = false),
            jitter
        )

        // Release while armed -> ConfirmDelete
        assertEquals(
            CandidateDragAction.ConfirmDelete(0, "钟果"),
            tracker.onUp(125f, 1418f, armY)
        )
    }

    @Test
    fun slidingBackDownBelowHysteresisDisarmsAndCancelsOnRelease() {
        val tracker = barTracker()
        val armY = 1400f
        tracker.onDown(2, "补号说", 300f, 1500f)
        tracker.onMove(300f, 1460f, armY) // engage
        tracker.onMove(300f, 1380f, armY) // arm

        // Slide back below armY + 26f
        val disarmed = tracker.onMove(300f, 1432f, armY)
        assertEquals(
            CandidateDragAction.DragMoved(2, "补号说", 300f, 1432f, isArmed = false, armedChanged = true),
            disarmed
        )
        assertEquals(CandidateDragAction.DragCancelled, tracker.onUp(300f, 1432f, armY))
    }

    @Test
    fun longPressInBarOrExpandedGridGrabsCandidateThenDragUpDeletes() {
        val tracker = gridTracker()
        val armY = 1400f
        tracker.onDown(5, "钟果", 400f, 1700f)

        val started = tracker.onLongPressTimeout(armY)
        assertEquals(
            CandidateDragAction.DragStarted(5, "钟果", 400f, 1700f, isArmed = false),
            started
        )

        // Drag up past armY
        val moved = tracker.onMove(380f, 1390f, armY)
        assertEquals(
            CandidateDragAction.DragMoved(5, "钟果", 380f, 1390f, isArmed = true, armedChanged = true),
            moved
        )
        assertEquals(CandidateDragAction.ConfirmDelete(5, "钟果"), tracker.onUp(380f, 1390f, armY))
    }

    @Test
    fun verticalScrollInExpandedGridCancelsPendingLongPress() {
        val tracker = gridTracker()
        tracker.onDown(5, "钟果", 400f, 1700f)
        assertEquals(CandidateDragAction.CancelPending, tracker.onMove(400f, 1660f, dropZoneArmRawY = 1400f))
        assertEquals(CandidateDragAction.None, tracker.onLongPressTimeout(dropZoneArmRawY = 1400f))
        assertEquals(CandidateDragAction.None, tracker.onUp(400f, 1600f, dropZoneArmRawY = 1400f))
    }

    @Test
    fun longPressReleaseWithoutDraggingCancelsHarmlessly() {
        val tracker = barTracker()
        tracker.onDown(1, "中国", 150f, 1500f)
        tracker.onLongPressTimeout(dropZoneArmRawY = 1400f)
        assertEquals(CandidateDragAction.DragCancelled, tracker.onUp(150f, 1500f, dropZoneArmRawY = 1400f))
    }

    @Test
    fun classifyDeleteOutcomeHandlesAllFourOutcomes() {
        assertEquals(
            CandidateDeleteOutcome.REMOVED,
            RimeEngine.classifyDeleteOutcome(
                nativeSucceeded = true,
                targetText = "钟果",
                targetIndex = 0,
                beforeTexts = listOf("钟果", "中国", "种过"),
                afterTexts = listOf("中国", "种过", "中过")
            )
        )
        assertEquals(
            CandidateDeleteOutcome.DEMOTED,
            RimeEngine.classifyDeleteOutcome(
                nativeSucceeded = true,
                targetText = "中过",
                targetIndex = 0,
                beforeTexts = listOf("中过", "中国", "种过"),
                afterTexts = listOf("中国", "种过", "中过")
            )
        )
        assertEquals(
            CandidateDeleteOutcome.BUILTIN_UNCHANGED,
            RimeEngine.classifyDeleteOutcome(
                nativeSucceeded = true,
                targetText = "中国",
                targetIndex = 0,
                beforeTexts = listOf("中国", "种过", "中过"),
                afterTexts = listOf("中国", "种过", "中过")
            )
        )
        assertEquals(
            CandidateDeleteOutcome.FAILED,
            RimeEngine.classifyDeleteOutcome(
                nativeSucceeded = false,
                targetText = "钟果",
                targetIndex = 0,
                beforeTexts = listOf("钟果"),
                afterTexts = listOf("钟果")
            )
        )
    }

    @Test
    fun truncateForUiPreservesCodePoints() {
        assertEquals("钟果", CandidateDeleteGestureTracker.truncateForUi("钟果", 8))
        assertEquals("一二三四五六七八", CandidateDeleteGestureTracker.truncateForUi("一二三四五六七八", 8))
        assertEquals("一二三四五六七八…", CandidateDeleteGestureTracker.truncateForUi("一二三四五六七八九", 8))
    }
}
