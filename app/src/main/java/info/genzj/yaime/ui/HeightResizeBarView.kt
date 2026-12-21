package info.genzj.yaime.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import info.genzj.yaime.haptics.HapticController
import info.genzj.yaime.haptics.HapticEvent
import info.genzj.yaime.theme.ThemeCatalog
import info.genzj.yaime.theme.ThemePalette
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Interactive drag-and-drop height handle bar with live dp readout, default-height detent,
 * Reset button, and Done button. Used both inline in the IME and in HeightPreviewActivity.
 */
class HeightResizeBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    var minHeightDp: Int = 180
    var maxHeightDp: Int = 420
    var defaultHeightDp: Int = 268
    var currentHeightDp: Int = 268
        set(value) {
            field = value.coerceIn(minHeightDp, maxHeightDp)
            heightBadge.text = "${field} dp"
        }

    var hapticController: HapticController? = null
    var onHeightChanged: ((Int) -> Unit)? = null
    var onResetClick: (() -> Unit)? = null
    var onDoneClick: (() -> Unit)? = null

    private var palette = ThemeCatalog.resolveForContext(context)
    private val density = resources.displayMetrics.density

    private val dragHandlePill: View
    private val hintLabel: TextView
    private val heightBadge: TextView
    private val resetBtn: TextView
    private val doneBtn: TextView

    private var dragStartRawY = 0f
    private var dragStartHeightDp = 268
    private var snappedToDefault = false

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(12), dp(6), dp(12), dp(6))
        setBackgroundColor(palette.toolbarBackground)

        // Visual drag grip pill
        dragHandlePill = View(context).apply {
            background = GradientDrawable().apply {
                cornerRadius = 3f * density
                setColor(palette.accentKeyFill)
            }
        }
        addView(dragHandlePill, LayoutParams(dp(44), dp(5)).apply { bottomMargin = dp(6) })

        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        hintLabel = TextView(context).apply {
            text = "上下拖动调整高度"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(palette.secondaryText)
        }

        heightBadge = TextView(context).apply {
            text = "$currentHeightDp dp"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.primaryText)
            setPadding(dp(10), 0, dp(10), 0)
        }

        resetBtn = makePillButton("重置", accent = false) {
            currentHeightDp = defaultHeightDp
            hapticController?.perform(HapticEvent.RESIZE_DETENT)
            onHeightChanged?.invoke(currentHeightDp)
            onResetClick?.invoke()
        }

        doneBtn = makePillButton("完成", accent = true) {
            hapticController?.perform(HapticEvent.KEY_MODIFIER)
            onDoneClick?.invoke()
        }

        row.addView(hintLabel, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        row.addView(heightBadge, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        row.addView(resetBtn, LayoutParams(LayoutParams.WRAP_CONTENT, dp(30)).apply { marginEnd = dp(6) })
        row.addView(doneBtn, LayoutParams(LayoutParams.WRAP_CONTENT, dp(30)))

        addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    fun applyPalette(newPalette: ThemePalette) {
        palette = newPalette
        setBackgroundColor(palette.toolbarBackground)
        hintLabel.setTextColor(palette.secondaryText)
        heightBadge.setTextColor(palette.primaryText)
        (dragHandlePill.background as? GradientDrawable)?.setColor(palette.accentKeyFill)
        stylePill(resetBtn, false)
        stylePill(doneBtn, true)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragStartRawY = event.rawY
                dragStartHeightDp = currentHeightDp
                snappedToDefault = currentHeightDp == defaultHeightDp
                hapticController?.perform(HapticEvent.KEY_TAP)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val deltaPx = dragStartRawY - event.rawY // Dragging UP increases height
                val deltaDp = (deltaPx / density).roundToInt()
                var target = (dragStartHeightDp + deltaDp).coerceIn(minHeightDp, maxHeightDp)

                // Soft magnetic snap within ±4dp of default height
                if (abs(target - defaultHeightDp) <= 4) {
                    target = defaultHeightDp
                    if (!snappedToDefault) {
                        snappedToDefault = true
                        hapticController?.perform(HapticEvent.RESIZE_DETENT)
                    }
                } else {
                    snappedToDefault = false
                }

                if (target != currentHeightDp) {
                    currentHeightDp = target
                    onHeightChanged?.invoke(target)
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> return true
        }
        return super.onTouchEvent(event)
    }

    private fun makePillButton(label: String, accent: Boolean, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(12), 0, dp(12), 0)
            stylePill(this, accent)
            setOnClickListener { onClick() }
        }
    }

    private fun stylePill(tv: TextView, accent: Boolean) {
        tv.setTextColor(if (accent) palette.accentText else palette.primaryText)
        tv.background = GradientDrawable().apply {
            cornerRadius = 15f * density
            setColor(if (accent) palette.accentKeyFill else palette.functionKeyFill)
        }
    }

    private fun dp(v: Int): Int = (v * density).toInt()
}
