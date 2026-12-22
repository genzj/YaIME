package info.genzj.yaime.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import info.genzj.yaime.keyboard.gesture.ActiveKeyVisualState
import info.genzj.yaime.keyboard.gesture.FlickDirection
import info.genzj.yaime.keyboard.model.KeyStyle
import info.genzj.yaime.theme.ThemeCatalog
import info.genzj.yaime.theme.ThemePalette

/**
 * Transparent non-intercepting overlay drawn on top of the IME container so press bubbles,
 * flick indicators, and long-press slide-to-select popups float cleanly above the keyboard without clipping.
 */
class KeyPopupOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var palette: ThemePalette = ThemeCatalog.resolveForContext(context)
        set(value) {
            field = value
            invalidate()
        }

    private var state: ActiveKeyVisualState = ActiveKeyVisualState()
    private var anchorRect: RectF? = null
    private var popupLeftPx: Float = 0f
    private var popupCellWidthPx: Float = 0f

    private val density = resources.displayMetrics.density
    private val rect = RectF()
    private val cellRect = RectF()
    private val textBounds = Rect()

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }

    init {
        isClickable = false
        isFocusable = false
    }

    fun updateState(
        visualState: ActiveKeyVisualState,
        keyRectInOverlay: RectF?,
        popupLeft: Float = 0f,
        popupCellWidth: Float = 0f
    ) {
        state = visualState
        anchorRect = keyRectInOverlay
        popupLeftPx = popupLeft
        popupCellWidthPx = popupCellWidth
        invalidate()
    }

    fun clear() {
        state = ActiveKeyVisualState()
        anchorRect = null
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val anchor = anchorRect ?: return
        val key = state.pressedKey ?: return
        val pal = palette

        // 1. Long-press multi-option picker bar
        if (state.popupOptions.isNotEmpty()) {
            val count = state.popupOptions.size
            val cellW = popupCellWidthPx.coerceAtLeast(36f * density)
            val totalW = cellW * count
            val barH = 48f * density
            val pad = 4f * density
            val bottomY = (anchor.top - 8f * density).coerceAtLeast(barH + 4f * density)
            val topY = bottomY - barH

            rect.set(popupLeftPx - pad, topY - pad, popupLeftPx + totalW + pad, bottomY + pad)
            bgPaint.color = pal.popupSurface
            strokePaint.color = pal.popupStroke
            canvas.drawRoundRect(rect, 12f * density, 12f * density, bgPaint)
            canvas.drawRoundRect(rect, 12f * density, 12f * density, strokePaint)

            val hasWideOption = state.popupOptions.any { it.label.length > 2 }
            val baseTextSize = (if (hasWideOption) 14.5f else 16f) * density
            val maxTextW = (cellW - 10f * density).coerceAtLeast(16f * density)

            state.popupOptions.forEachIndexed { idx, opt ->
                val l = popupLeftPx + idx * cellW
                cellRect.set(l + 2f * density, topY + 2f * density, l + cellW - 2f * density, bottomY - 2f * density)
                val selected = idx == state.popupSelectedIndex
                if (selected) {
                    bgPaint.color = pal.popupSelectedFill
                    canvas.drawRoundRect(cellRect, 8f * density, 8f * density, bgPaint)
                    textPaint.color = pal.popupSelectedText
                } else {
                    textPaint.color = pal.primaryText
                }
                textPaint.textSize = baseTextSize
                val measured = textPaint.measureText(opt.label)
                if (measured > maxTextW && measured > 0f) {
                    textPaint.textSize = baseTextSize * (maxTextW / measured)
                }
                drawOpticallyCenteredText(canvas, opt.label, cellRect.centerX(), cellRect.centerY())
            }
            return
        }

        // 2. Press / Flick preview bubble (skip Space/Enter/Backspace unless actively flicking)
        val isFlicking = state.flickDirection != FlickDirection.NONE
        if (!isFlicking && (key.style == KeyStyle.SPACE || key.style == KeyStyle.ACCENT || key.style == KeyStyle.FUNCTION)) {
            return
        }

        val label = when (state.flickDirection) {
            FlickDirection.UP -> key.flickUpLabel ?: key.primaryLabel
            FlickDirection.DOWN -> key.flickDownLabel
                ?: (if (key.flickDownAction == key.flickUpAction) key.flickUpLabel else null)
                ?: key.primaryLabel
            FlickDirection.NONE -> key.primaryLabel
        }

        val bubbleW = (anchor.width() * 1.12f).coerceIn(48f * density, 88f * density)
        val bubbleH = 46f * density
        val left = (anchor.centerX() - bubbleW * 0.5f).coerceIn(6f * density, (width - bubbleW - 6f * density).coerceAtLeast(6f * density))
        val bottom = (anchor.top - 6f * density).coerceAtLeast(bubbleH + 4f * density)
        val top = bottom - bubbleH

        rect.set(left, top, left + bubbleW, bottom)
        bgPaint.color = if (isFlicking) pal.popupSelectedFill else pal.popupSurface
        strokePaint.color = pal.popupStroke
        canvas.drawRoundRect(rect, 10f * density, 10f * density, bgPaint)
        canvas.drawRoundRect(rect, 10f * density, 10f * density, strokePaint)

        textPaint.textSize = (if (label.length > 2) 15f else 20f) * density
        textPaint.color = if (isFlicking) pal.popupSelectedText else pal.primaryText
        drawOpticallyCenteredText(canvas, label, rect.centerX(), rect.centerY())
    }

    private fun drawOpticallyCenteredText(canvas: Canvas, text: String, centerX: Float, centerY: Float) {
        val useOptical = KeyLabelTypography.isFullwidthPunctuation(text)
        if (!useOptical) {
            val baseline = centerY - (textPaint.descent() + textPaint.ascent()) * 0.5f
            canvas.drawText(text, centerX, baseline, textPaint)
            return
        }
        val advance = textPaint.measureText(text)
        textPaint.getTextBounds(text, 0, text.length, textBounds)
        val drawX = KeyLabelTypography.computeOpticalCenterX(
            targetCenterX = centerX,
            advanceWidth = advance,
            boundsLeft = textBounds.left.toFloat(),
            boundsRight = textBounds.right.toFloat()
        )
        val baseline = KeyLabelTypography.computeOpticalBaselineY(
            targetCenterY = centerY,
            boundsTop = textBounds.top.toFloat(),
            boundsBottom = textBounds.bottom.toFloat(),
            fontAscent = textPaint.ascent(),
            fontDescent = textPaint.descent(),
            useInkVerticalCenter = true,
            isUnderscore = false,
            textSizePx = textPaint.textSize
        )
        canvas.drawText(text, drawX, baseline, textPaint)
    }
}
