package info.genzj.yaime.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import info.genzj.yaime.keyboard.gesture.ActiveKeyVisualState
import info.genzj.yaime.keyboard.gesture.CrossPopupGeometry
import info.genzj.yaime.keyboard.gesture.FlickDirection
import info.genzj.yaime.keyboard.model.KeyStyle
import info.genzj.yaime.theme.ThemeCatalog
import info.genzj.yaime.theme.ThemeColorUtils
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
    private var crossOffsetXPx: Float = 0f
    private var crossOffsetYPx: Float = 0f

    private val density = resources.displayMetrics.density
    private val rect = RectF()
    private val shadowRect = RectF()
    private val cellRect = RectF()
    private val textBounds = Rect()

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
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
        popupCellWidth: Float = 0f,
        crossOffsetX: Float = 0f,
        crossOffsetY: Float = 0f
    ) {
        state = visualState
        anchorRect = keyRectInOverlay
        popupLeftPx = popupLeft
        popupCellWidthPx = popupCellWidth
        crossOffsetXPx = crossOffsetX
        crossOffsetYPx = crossOffsetY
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

        // 0. Long-press 2D four-way cross picker centered around pressed key
        val crossGeom = state.popupCrossGeometry
        if (crossGeom != null && crossGeom.cells.isNotEmpty()) {
            drawCrossPopup(canvas, crossGeom, pal)
            return
        }

        // 1. Long-press multi-option linear picker bar (e.g. language action menu)
        if (state.popupOptions.isNotEmpty()) {
            val count = state.popupOptions.size
            val cellW = popupCellWidthPx.coerceAtLeast(36f * density)
            val totalW = cellW * count
            val barH = 48f * density
            val pad = 4f * density
            val bottomY = (anchor.top - 8f * density).coerceAtLeast(barH + 4f * density)
            val topY = bottomY - barH

            val shadowOffsetY = 2.5f * density
            shadowPaint.color = ThemeColorUtils.withAlpha(Color.BLACK, if (pal.isDark) 0x62 else 0x36)
            shadowRect.set(popupLeftPx - pad, topY - pad + shadowOffsetY, popupLeftPx + totalW + pad, bottomY + pad + shadowOffsetY)
            canvas.drawRoundRect(shadowRect, 12f * density, 12f * density, shadowPaint)

            rect.set(popupLeftPx - pad, topY - pad, popupLeftPx + totalW + pad, bottomY + pad)
            bgPaint.color = pal.popupSurface
            strokePaint.color = pal.popupStroke
            strokePaint.strokeWidth = 1f * density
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

    private fun drawCrossPopup(
        canvas: Canvas,
        geometry: CrossPopupGeometry,
        pal: ThemePalette
    ) {
        val ox = crossOffsetXPx
        val oy = crossOffsetYPx
        val panelRadius = 10f * density
        val cellRadius = 7f * density
        val anchorRadius = 8f * density
        val shadowOffsetY = 2.5f * density
        shadowPaint.color = ThemeColorUtils.withAlpha(Color.BLACK, if (pal.isDark) 0x62 else 0x36)

        // 1. Razor-sharp live preview anchor key drawn unblurred above the darkened+blurred keyboard,
        // displaying the exact character/symbol currently selected under the user's sliding finger.
        drawCrossPreviewAnchorKey(
            canvas = canvas,
            anchorLeft = geometry.anchorRect.left + ox,
            anchorTop = geometry.anchorRect.top + oy,
            anchorRight = geometry.anchorRect.right + ox,
            anchorBottom = geometry.anchorRect.bottom + oy,
            cornerRadius = anchorRadius,
            shadowOffsetY = shadowOffsetY,
            pal = pal,
            previewLabel = state.crossPreviewLabel,
            previewBadge = state.crossPreviewBadge
        )

        // 2. Draw each non-empty directional arm card
        strokePaint.color = pal.popupStroke
        strokePaint.strokeWidth = 1f * density
        for (panel in geometry.panels) {
            val b = panel.bounds
            shadowRect.set(b.left + ox, b.top + oy + shadowOffsetY, b.right + ox, b.bottom + oy + shadowOffsetY)
            canvas.drawRoundRect(shadowRect, panelRadius, panelRadius, shadowPaint)

            rect.set(b.left + ox, b.top + oy, b.right + ox, b.bottom + oy)
            bgPaint.color = pal.popupSurface
            canvas.drawRoundRect(rect, panelRadius, panelRadius, bgPaint)
            canvas.drawRoundRect(rect, panelRadius, panelRadius, strokePaint)
        }

        // Draw all option cells and highlight the active selection
        for (cell in geometry.cells) {
            val r = cell.rect
            cellRect.set(r.left + ox, r.top + oy, r.right + ox, r.bottom + oy)
            val selected = cell.index == state.popupSelectedIndex
            if (selected) {
                bgPaint.color = pal.popupSelectedFill
                canvas.drawRoundRect(cellRect, cellRadius, cellRadius, bgPaint)
                textPaint.color = pal.popupSelectedText
            } else {
                textPaint.color = pal.primaryText
            }

            val label = cell.option.label
            val badge = cell.option.badge
            val hasBadge = !badge.isNullOrEmpty()
            val baseTextSize = (when {
                label.length > 2 -> 13.5f
                label.length == 2 -> 14.5f
                hasBadge -> 15f
                else -> 16f
            }) * density
            val maxTextW = (cellRect.width() - 8f * density).coerceAtLeast(14f * density)
            textPaint.textSize = baseTextSize
            val measured = textPaint.measureText(label)
            if (measured > maxTextW && measured > 0f) {
                textPaint.textSize = baseTextSize * (maxTextW / measured)
            }
            if (hasBadge) {
                val symbolCenterY = cellRect.centerY() - 4.2f * density
                drawOpticallyCenteredText(canvas, label, cellRect.centerX(), symbolCenterY)

                badgeTextPaint.textSize = 7.2f * density
                badgeTextPaint.color = if (selected) {
                    ThemeColorUtils.withAlpha(pal.popupSelectedText, 0xD8)
                } else {
                    pal.hintText
                }
                val badgeCenterY = cellRect.bottom - 5.2f * density
                val badgeBaseline = badgeCenterY - (badgeTextPaint.descent() + badgeTextPaint.ascent()) * 0.5f
                canvas.drawText(badge!!, cellRect.centerX(), badgeBaseline, badgeTextPaint)
            } else {
                drawOpticallyCenteredText(canvas, label, cellRect.centerX(), cellRect.centerY())
            }
        }
    }

    private fun drawCrossPreviewAnchorKey(
        canvas: Canvas,
        anchorLeft: Float,
        anchorTop: Float,
        anchorRight: Float,
        anchorBottom: Float,
        cornerRadius: Float,
        shadowOffsetY: Float,
        pal: ThemePalette,
        previewLabel: String?,
        previewBadge: String?
    ) {
        val hasSelection = !previewLabel.isNullOrEmpty()
        shadowRect.set(anchorLeft, anchorTop + shadowOffsetY, anchorRight, anchorBottom + shadowOffsetY)
        canvas.drawRoundRect(shadowRect, cornerRadius, cornerRadius, shadowPaint)

        rect.set(anchorLeft, anchorTop, anchorRight, anchorBottom)
        bgPaint.color = pal.popupSurface
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, bgPaint)

        strokePaint.color = if (hasSelection) pal.accentReadable else pal.popupStroke
        strokePaint.strokeWidth = (if (hasSelection) 2.0f else 1.2f) * density
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, strokePaint)
        strokePaint.strokeWidth = 1f * density

        val label = previewLabel?.takeIf { it.isNotEmpty() } ?: return
        val hasBadge = !previewBadge.isNullOrEmpty()
        val keyHeightScale = (rect.height() / (61.5f * density)).coerceIn(0.68f, 1.32f)
        val baseSp = when {
            label.length > 2 -> 14.5f
            label.length == 2 -> 18.5f
            hasBadge -> 20.5f
            else -> 23f
        }
        var textSize = baseSp * density * keyHeightScale
        textPaint.textSize = textSize
        val maxW = (rect.width() - 8f * density).coerceAtLeast(16f * density)
        val measured = textPaint.measureText(label)
        if (measured > maxW && measured > 0f) {
            textSize *= (maxW / measured)
            textPaint.textSize = textSize
        }
        textPaint.color = pal.primaryText
        if (hasBadge) {
            val symbolCenterY = rect.centerY() - 5.2f * density
            drawOpticallyCenteredText(canvas, label, rect.centerX(), symbolCenterY)

            badgeTextPaint.textSize = (8.2f * density * keyHeightScale).coerceAtLeast(7.2f * density)
            badgeTextPaint.color = pal.accentReadable
            val badgeCenterY = rect.bottom - 7.0f * density
            val badgeBaseline = badgeCenterY - (badgeTextPaint.descent() + badgeTextPaint.ascent()) * 0.5f
            canvas.drawText(previewBadge!!, rect.centerX(), badgeBaseline, badgeTextPaint)
        } else {
            drawOpticallyCenteredText(canvas, label, rect.centerX(), rect.centerY())
        }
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
