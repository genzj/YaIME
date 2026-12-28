package info.genzj.yaime.keyboard.gesture

import info.genzj.yaime.keyboard.model.KeyAction
import info.genzj.yaime.keyboard.model.KeySpec
import info.genzj.yaime.keyboard.model.PopupLayoutMode
import info.genzj.yaime.keyboard.model.PopupOption
import kotlin.math.abs

enum class FlickDirection {
    NONE,
    UP,
    DOWN
}

data class ActiveKeyVisualState(
    val pressedKey: KeySpec? = null,
    val flickDirection: FlickDirection = FlickDirection.NONE,
    val popupOptions: List<PopupOption> = emptyList(),
    val popupSelectedIndex: Int = -1,
    val popupCrossGeometry: CrossPopupGeometry? = null
) {
    val isFloatingPopupActive: Boolean
        get() = popupCrossGeometry != null || popupOptions.isNotEmpty()

    val crossPreviewOption: PopupOption?
        get() = if (popupCrossGeometry != null && popupSelectedIndex in popupOptions.indices) {
            popupOptions[popupSelectedIndex]
        } else {
            null
        }

    /**
     * Label displayed inside the pressed anchor key as a live preview while a 2D cross popup
     * is open so the user can always see the exact character/symbol beneath their sliding finger.
     * Returns null when no 2D cross popup is active or when the selection is cancelled (-1).
     */
    val crossPreviewLabel: String?
        get() = crossPreviewOption?.label

    /**
     * Optional micro-badge (e.g. "EN" for half-width English symbols in Chinese input mode)
     * shown alongside [crossPreviewLabel] inside the live center preview key.
     */
    val crossPreviewBadge: String?
        get() = crossPreviewOption?.badge
}

interface GestureCallbacks {
    fun onKeyAction(action: KeyAction)
    fun onVisualStateChanged(state: ActiveKeyVisualState)
    fun onHapticTap(isModifier: Boolean)
    fun onHapticFlick()
    fun onHapticLongPressOpen()
    fun onHapticPopupStep()
    fun scheduleLongPress(delayMs: Long, token: Int)
    fun cancelLongPress()
    fun scheduleRepeat(delayMs: Long, token: Int)
    fun cancelRepeat()
}

/**
 * Pure state-machine gesture engine decoupled from Android MotionEvent for deterministic testing.
 * Supports tap, flick up/down, long-press popup with finger slide-and-release,
 * multi-touch rollover for rapid two-thumb typing, and hold-to-repeat on Backspace/Space.
 */
class KeyGestureDetector(
    private val callbacks: GestureCallbacks,
    private val flickThresholdPxProvider: () -> Float,
    private val popupCellWidthPxProvider: () -> Float,
    private val popupBoundsProvider: ((key: KeySpec, optionCount: Int) -> Pair<Float, Float>)? = null,
    private val crossPopupGeometryProvider: ((key: KeySpec) -> CrossPopupGeometry?)? = null,
    private val longPressTimeoutMs: Long = 290L,
    private val repeatInitialDelayMs: Long = DEFAULT_REPEAT_INITIAL_DELAY_MS,
    private val repeatIntervalMs: Long = DEFAULT_REPEAT_INTERVAL_MS
) {
    private var activePointerId: Int = -1
    private var activeKey: KeySpec? = null
    private var downX: Float = 0f
    private var downY: Float = 0f
    private var currentFlick: FlickDirection = FlickDirection.NONE
    private var popupActive: Boolean = false
    private var popupOptions: List<PopupOption> = emptyList()
    private var popupSelectedIndex: Int = -1
    private var activeCrossGeometry: CrossPopupGeometry? = null
    private var popupOriginX: Float = 0f
    private var popupOriginY: Float = 0f
    private var repeatActive: Boolean = false
    private var longPressActionFired: Boolean = false
    private var tokenCounter: Int = 0

    fun onPointerDown(pointerId: Int, x: Float, y: Float, key: KeySpec?) {
        if (key == null) return

        // Multi-touch rollover: immediately commit any pending single-key press before starting new key
        if (activePointerId != -1 && activePointerId != pointerId && activeKey != null) {
            commitCurrentActiveKey()
        }

        cancelTimers()
        activePointerId = pointerId
        activeKey = key
        downX = x
        downY = y
        currentFlick = FlickDirection.NONE
        popupActive = false
        popupOptions = emptyList()
        popupSelectedIndex = -1
        activeCrossGeometry = null
        repeatActive = false
        longPressActionFired = false

        val token = ++tokenCounter
        val isModifier = key.primaryAction is KeyAction.Backspace ||
            key.primaryAction is KeyAction.Space ||
            key.primaryAction is KeyAction.Enter ||
            key.primaryAction is KeyAction.Shift
        callbacks.onHapticTap(isModifier)

        if (key.repeatable) {
            callbacks.scheduleRepeat(repeatInitialDelayMs, token)
        } else if (key.hasLongPressPopup || key.longPressAction != null) {
            callbacks.scheduleLongPress(longPressTimeoutMs, token)
        }

        publishVisualState()
    }

    fun onPointerMove(pointerId: Int, x: Float, y: Float) {
        if (pointerId != activePointerId) return
        val key = activeKey ?: return

        if (popupActive) {
            updatePopupSelection(x, y)
            return
        }

        val dx = x - downX
        val dy = y - downY
        val threshold = flickThresholdPxProvider().coerceAtLeast(16f)

        // Cancel pending long-press if finger moved significantly
        if (abs(dx) > threshold * 0.65f || abs(dy) > threshold * 0.65f) {
            callbacks.cancelLongPress()
            if (key.repeatable && abs(dy) > threshold * 0.65f) {
                callbacks.cancelRepeat()
            }
        }

        val newFlick = when {
            dy <= -threshold && abs(dy) >= abs(dx) * 1.15f && key.flickUpAction != null ->
                FlickDirection.UP
            dy >= threshold && abs(dy) >= abs(dx) * 1.15f && key.flickDownAction != null ->
                FlickDirection.DOWN
            else -> FlickDirection.NONE
        }

        if (newFlick != currentFlick) {
            if (newFlick != FlickDirection.NONE) {
                callbacks.onHapticFlick()
            }
            currentFlick = newFlick
            publishVisualState()
        }
    }

    fun onPointerUp(pointerId: Int, x: Float, y: Float) {
        if (pointerId != activePointerId) return
        if (popupActive) {
            updatePopupSelection(x, y)
        }
        commitCurrentActiveKey()
    }

    fun onCancel() {
        cancelTimers()
        resetState()
        publishVisualState()
    }

    fun onLongPressTimeout(token: Int) {
        if (token != tokenCounter) return
        val key = activeKey ?: return
        if (currentFlick != FlickDirection.NONE) return

        val directAction = key.longPressAction
        if (directAction != null) {
            longPressActionFired = true
            callbacks.onHapticLongPressOpen()
            callbacks.onKeyAction(directAction)
            publishVisualState()
            return
        }

        if (!key.hasLongPressPopup) return

        // Prefer 2D four-way cross layout when configured and geometry provider is attached
        if (key.popupLayoutMode == PopupLayoutMode.CROSS_2D && key.crossPopup != null && !key.crossPopup.isEmpty) {
            val crossGeom = crossPopupGeometryProvider?.invoke(key)
            if (crossGeom != null && crossGeom.cells.isNotEmpty()) {
                popupActive = true
                activeCrossGeometry = crossGeom
                popupOptions = crossGeom.cells.map { it.option }
                popupOriginX = downX
                popupOriginY = downY
                popupSelectedIndex = crossGeom.defaultSelectedIndex
                callbacks.onHapticLongPressOpen()
                publishVisualState()
                return
            }
        }

        val fallbackOptions = key.longPressOptions.ifEmpty { key.crossPopup?.allOptions.orEmpty() }
        if (fallbackOptions.isEmpty()) return

        popupActive = true
        activeCrossGeometry = null
        popupOptions = fallbackOptions
        popupOriginX = downX
        popupOriginY = downY
        popupSelectedIndex = computePopupIndex(key, downX, popupOptions.size)
        callbacks.onHapticLongPressOpen()
        publishVisualState()
    }

    fun onRepeatTimeout(token: Int) {
        if (token != tokenCounter) return
        val key = activeKey ?: return
        if (!key.repeatable || currentFlick != FlickDirection.NONE) return

        repeatActive = true
        callbacks.onHapticTap(isModifier = true)
        callbacks.onKeyAction(key.primaryAction)
        callbacks.scheduleRepeat(repeatIntervalMs, token)
    }

    private fun computePopupIndex(key: KeySpec, x: Float, count: Int): Int {
        if (count <= 0) return -1
        val bounds = popupBoundsProvider?.invoke(key, count)
        return if (bounds != null) {
            val (leftPx, cellW) = bounds
            val safeCellW = cellW.coerceAtLeast(24f)
            kotlin.math.floor((x - leftPx) / safeCellW).toInt().coerceIn(0, count - 1)
        } else {
            val cellW = popupCellWidthPxProvider().coerceAtLeast(32f)
            val dx = x - popupOriginX
            kotlin.math.floor((dx + cellW * 0.5f) / cellW).toInt().coerceIn(0, count - 1)
        }
    }

    private fun updatePopupSelection(x: Float, y: Float) {
        val options = popupOptions
        val key = activeKey ?: return
        if (options.isEmpty()) return

        val crossGeom = activeCrossGeometry
        if (crossGeom != null) {
            val hitIndex = crossGeom.hitTest(x, y)
            if (hitIndex != popupSelectedIndex) {
                popupSelectedIndex = hitIndex
                if (hitIndex != -1) {
                    callbacks.onHapticPopupStep()
                }
                publishVisualState()
            }
            return
        }

        val cellW = popupCellWidthPxProvider().coerceAtLeast(32f)
        // Cancel selection if user drags far downward away from the popup
        if (y - popupOriginY > cellW * 2.5f) {
            if (popupSelectedIndex != -1) {
                popupSelectedIndex = -1
                publishVisualState()
            }
            return
        }

        val clamped = computePopupIndex(key, x, options.size)
        if (clamped != popupSelectedIndex) {
            popupSelectedIndex = clamped
            callbacks.onHapticPopupStep()
            publishVisualState()
        }
    }

    private fun commitCurrentActiveKey() {
        val key = activeKey
        val flick = currentFlick
        val wasPopup = popupActive
        val selectedIdx = popupSelectedIndex
        val options = popupOptions
        val wasRepeating = repeatActive
        val wasDirectLongPress = longPressActionFired

        cancelTimers()
        resetState()
        publishVisualState()

        if (key == null) return

        when {
            wasDirectLongPress -> {
                // Direct long-press action already fired on timeout; suppress primary action on lift
            }
            wasPopup -> {
                if (selectedIdx in options.indices) {
                    callbacks.onKeyAction(options[selectedIdx].action)
                }
            }
            flick == FlickDirection.UP && key.flickUpAction != null -> {
                callbacks.onKeyAction(key.flickUpAction)
            }
            flick == FlickDirection.DOWN && key.flickDownAction != null -> {
                callbacks.onKeyAction(key.flickDownAction)
            }
            wasRepeating -> {
                // Repeats already fired during hold; avoid extra trailing action on lift
            }
            else -> {
                callbacks.onKeyAction(key.primaryAction)
            }
        }
    }

    private fun cancelTimers() {
        callbacks.cancelLongPress()
        callbacks.cancelRepeat()
    }

    private fun resetState() {
        activePointerId = -1
        activeKey = null
        currentFlick = FlickDirection.NONE
        popupActive = false
        popupOptions = emptyList()
        popupSelectedIndex = -1
        activeCrossGeometry = null
        repeatActive = false
        longPressActionFired = false
    }

    private fun publishVisualState() {
        callbacks.onVisualStateChanged(
            ActiveKeyVisualState(
                pressedKey = activeKey,
                flickDirection = currentFlick,
                popupOptions = if (popupActive) popupOptions else emptyList(),
                popupSelectedIndex = if (popupActive) popupSelectedIndex else -1,
                popupCrossGeometry = if (popupActive) activeCrossGeometry else null
            )
        )
    }

    companion object {
        const val DEFAULT_REPEAT_INITIAL_DELAY_MS = 350L
        const val DEFAULT_REPEAT_INTERVAL_MS = 55L
    }
}
