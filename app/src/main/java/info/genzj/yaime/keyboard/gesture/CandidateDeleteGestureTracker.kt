package info.genzj.yaime.keyboard.gesture

import kotlin.math.abs
import kotlin.math.hypot

data class CandidateDeleteGestureConfig(
    val touchSlopPx: Float,
    val immediateDragUpThresholdPx: Float,
    val verticalDominanceRatio: Float = 1.2f,
    val dropZoneDisarmHysteresisPx: Float = 24f,
    val allowImmediateUpDrag: Boolean = true
)

sealed interface CandidateDragAction {
    data object None : CandidateDragAction
    data object CancelPending : CandidateDragAction
    data class Tap(val candidateIndex: Int) : CandidateDragAction
    data class DragStarted(
        val candidateIndex: Int,
        val candidateText: String,
        val rawX: Float,
        val rawY: Float,
        val isArmed: Boolean
    ) : CandidateDragAction
    data class DragMoved(
        val candidateIndex: Int,
        val candidateText: String,
        val rawX: Float,
        val rawY: Float,
        val isArmed: Boolean,
        val armedChanged: Boolean
    ) : CandidateDragAction
    data class ConfirmDelete(
        val candidateIndex: Int,
        val candidateText: String
    ) : CandidateDragAction
    data object DragCancelled : CandidateDragAction
}

/**
 * Pure-Kotlin gesture state machine for candidate tap vs scroll vs press-and-drag-up-to-delete.
 *
 * Supports two complementary entry paths:
 * - Immediate upward drag (enabled on horizontal CandidateBarView): dragging straight up beyond
 *   [CandidateDeleteGestureConfig.immediateDragUpThresholdPx] with vertical dominance engages
 *   drag-to-delete immediately without stealing horizontal scrolls.
 * - Long-press hold then drag up (enabled on both CandidateBarView and vertical ExpandedCandidateView):
 *   holding still until timeout grabs the candidate so the user sees the drop target before dragging.
 */
class CandidateDeleteGestureTracker(
    private val config: CandidateDeleteGestureConfig
) {
    private enum class Phase {
        IDLE,
        PENDING,
        DEFERRED_TO_SCROLL,
        DRAGGING
    }

    private var phase: Phase = Phase.IDLE
    private var activeIndex: Int = -1
    private var activeText: String = ""
    private var downRawX: Float = 0f
    private var downRawY: Float = 0f
    private var lastRawX: Float = 0f
    private var lastRawY: Float = 0f
    private var isArmed: Boolean = false

    val isDragging: Boolean
        get() = phase == Phase.DRAGGING

    val isPending: Boolean
        get() = phase == Phase.PENDING

    fun onDown(candidateIndex: Int, candidateText: String, rawX: Float, rawY: Float) {
        phase = Phase.PENDING
        activeIndex = candidateIndex
        activeText = candidateText
        downRawX = rawX
        downRawY = rawY
        lastRawX = rawX
        lastRawY = rawY
        isArmed = false
    }

    fun onLongPressTimeout(dropZoneArmRawY: Float): CandidateDragAction {
        if (phase != Phase.PENDING) return CandidateDragAction.None
        phase = Phase.DRAGGING
        isArmed = lastRawY <= dropZoneArmRawY
        return CandidateDragAction.DragStarted(
            candidateIndex = activeIndex,
            candidateText = activeText,
            rawX = lastRawX,
            rawY = lastRawY,
            isArmed = isArmed
        )
    }

    fun onMove(rawX: Float, rawY: Float, dropZoneArmRawY: Float): CandidateDragAction {
        lastRawX = rawX
        lastRawY = rawY
        when (phase) {
            Phase.IDLE, Phase.DEFERRED_TO_SCROLL -> return CandidateDragAction.None
            Phase.PENDING -> {
                val dx = rawX - downRawX
                val dy = rawY - downRawY
                val upwardDominant = dy < 0f && (-dy) >= abs(dx) * config.verticalDominanceRatio

                if (config.allowImmediateUpDrag && upwardDominant) {
                    if (-dy >= config.immediateDragUpThresholdPx) {
                        phase = Phase.DRAGGING
                        isArmed = rawY <= dropZoneArmRawY
                        return CandidateDragAction.DragStarted(
                            candidateIndex = activeIndex,
                            candidateText = activeText,
                            rawX = rawX,
                            rawY = rawY,
                            isArmed = isArmed
                        )
                    }
                    // Still travelling upward toward the immediate-drag threshold; do not cancel to scroll yet.
                    return CandidateDragAction.None
                }

                if (hypot(dx, dy) > config.touchSlopPx) {
                    phase = Phase.DEFERRED_TO_SCROLL
                    return CandidateDragAction.CancelPending
                }
                return CandidateDragAction.None
            }
            Phase.DRAGGING -> {
                val nextArmed = if (isArmed) {
                    rawY <= dropZoneArmRawY + config.dropZoneDisarmHysteresisPx
                } else {
                    rawY <= dropZoneArmRawY
                }
                val changed = nextArmed != isArmed
                isArmed = nextArmed
                return CandidateDragAction.DragMoved(
                    candidateIndex = activeIndex,
                    candidateText = activeText,
                    rawX = rawX,
                    rawY = rawY,
                    isArmed = nextArmed,
                    armedChanged = changed
                )
            }
        }
    }

    fun onUp(rawX: Float, rawY: Float, dropZoneArmRawY: Float): CandidateDragAction {
        lastRawX = rawX
        lastRawY = rawY
        val currentPhase = phase
        val idx = activeIndex
        val text = activeText
        val wasArmed = if (currentPhase == Phase.DRAGGING) {
            if (isArmed) {
                rawY <= dropZoneArmRawY + config.dropZoneDisarmHysteresisPx
            } else {
                rawY <= dropZoneArmRawY
            }
        } else {
            false
        }
        reset()

        return when (currentPhase) {
            Phase.PENDING -> CandidateDragAction.Tap(idx)
            Phase.DRAGGING -> if (wasArmed) {
                CandidateDragAction.ConfirmDelete(idx, text)
            } else {
                CandidateDragAction.DragCancelled
            }
            Phase.IDLE, Phase.DEFERRED_TO_SCROLL -> CandidateDragAction.None
        }
    }

    fun onCancel(): CandidateDragAction {
        val currentPhase = phase
        reset()
        return when (currentPhase) {
            Phase.DRAGGING -> CandidateDragAction.DragCancelled
            Phase.PENDING -> CandidateDragAction.CancelPending
            Phase.IDLE, Phase.DEFERRED_TO_SCROLL -> CandidateDragAction.None
        }
    }

    fun reset() {
        phase = Phase.IDLE
        activeIndex = -1
        activeText = ""
        downRawX = 0f
        downRawY = 0f
        lastRawX = 0f
        lastRawY = 0f
        isArmed = false
    }

    companion object {
        fun truncateForUi(text: String, maxCodePoints: Int = 8): String {
            if (text.isEmpty()) return ""
            val count = text.codePointCount(0, text.length)
            if (count <= maxCodePoints) return text
            val endOffset = text.offsetByCodePoints(0, maxCodePoints)
            return text.substring(0, endOffset) + "…"
        }
    }
}
