package info.genzj.yaime.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.View
import android.widget.PopupWindow
import info.genzj.yaime.keyboard.gesture.CandidateDeleteGestureTracker
import info.genzj.yaime.theme.ThemeCatalog
import info.genzj.yaime.theme.ThemeColorUtils
import info.genzj.yaime.theme.ThemePalette
import info.genzj.yaime.rime.CandidateDeleteOutcome

/**
 * Shared callback contract between candidate surfaces ([CandidateBarView], [ExpandedCandidateView])
 * and [YaImeService] for press-and-drag-up dictionary word deletion.
 */
interface CandidateDragDeleteListener {
    /** Screen Y coordinate at or above which the floating delete drop zone becomes armed. */
    fun getDropZoneArmRawY(): Float
    fun onCandidateDragStarted(
        originalIndex: Int,
        candidateText: String,
        rawX: Float,
        rawY: Float,
        isArmed: Boolean
    )
    fun onCandidateDragMoved(rawX: Float, rawY: Float, isArmed: Boolean, armedChanged: Boolean)
    fun onCandidateDeleteConfirmed(originalIndex: Int, candidateText: String)
    fun onCandidateDragCancelled()
}

/**
 * Floating non-focusable, non-touchable overlay anchored directly above [CandidateBarView].
 *
 * Displays:
 * 1. During candidate drag-to-delete: a wide rounded delete drop-zone bar with a crisp vector
 *    trash-can icon (lid tilts open when armed) plus a floating dragged candidate chip tracking
 *    the user's finger cleanly above the thumb without shifting IME insets or host app layout.
 * 2. After release in the drop zone: a brief, non-blocking inline feedback pill confirming
 *    removal, frequency reset, or built-in word notice.
 */
class CandidateDeleteOverlay(context: Context) {

    private val density = context.resources.displayMetrics.density
    private val topBandPx = (TOP_BAND_DP * density).toInt()
    private val canvasView = OverlayCanvasView(context, topBandPx)
    private val popupWindow = PopupWindow(canvasView, 1, 1, false).apply {
        isFocusable = false
        isTouchable = false
        isOutsideTouchable = false
        isAttachedInDecor = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            isClippingEnabled = false
        }
        setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        elevation = 0f
        animationStyle = 0
    }

    private val toastDismissRunnable = Runnable {
        if (!canvasView.isDragging) {
            dismiss()
        }
    }

    private val barLoc = IntArray(2)
    private val rootLoc = IntArray(2)

    fun applyPalette(palette: ThemePalette) {
        canvasView.palette = palette
        canvasView.invalidate()
    }

    fun showDrag(
        anchorBar: View,
        contentBottomView: View,
        candidateText: String,
        rawX: Float,
        rawY: Float,
        isArmed: Boolean
    ) {
        if (!anchorBar.isAttachedToWindow || anchorBar.windowToken == null || anchorBar.width <= 0) {
            return
        }
        canvasView.removeCallbacks(toastDismissRunnable)
        anchorBar.getLocationOnScreen(barLoc)
        contentBottomView.getLocationOnScreen(rootLoc)

        val popupW = anchorBar.width
        // Stop strictly at deck/content bottom (above navigation bar) so WindowManager never shifts
        // the popup upward to dodge the system navigation bar inset.
        val contentBottom = rootLoc[1] + contentBottomView.height
        val overlayTopScreenY = barLoc[1] - topBandPx
        val popupH = (contentBottom - overlayTopScreenY).coerceAtLeast(topBandPx + anchorBar.height)

        canvasView.fallbackOriginScreenX = barLoc[0].toFloat()
        canvasView.fallbackOriginScreenY = overlayTopScreenY.toFloat()
        canvasView.setDragState(candidateText, rawX, rawY, isArmed)

        showOrUpdatePopup(anchorBar, popupW, popupH)
    }

    fun updateDrag(rawX: Float, rawY: Float, isArmed: Boolean) {
        if (!popupWindow.isShowing) return
        canvasView.updateDragPosition(rawX, rawY, isArmed)
    }

    fun hideDrag() {
        canvasView.clearDragState()
        if (!canvasView.hasToast) {
            dismiss()
        }
    }

    fun showFeedbackToast(
        anchorBar: View,
        deletedText: String,
        outcome: CandidateDeleteOutcome
    ) {
        if (!anchorBar.isAttachedToWindow || anchorBar.windowToken == null || anchorBar.width <= 0) {
            return
        }
        val shortWord = CandidateDeleteGestureTracker.truncateForUi(deletedText, maxCodePoints = 8)
        val (message, isSuccess) = when (outcome) {
            CandidateDeleteOutcome.REMOVED -> "已从词库移除「$shortWord」" to true
            CandidateDeleteOutcome.DEMOTED -> "已重置「$shortWord」词频" to true
            CandidateDeleteOutcome.BUILTIN_UNCHANGED -> "「$shortWord」为内置词条，无法移除" to false
            CandidateDeleteOutcome.FAILED -> return
        }

        canvasView.removeCallbacks(toastDismissRunnable)
        anchorBar.getLocationOnScreen(barLoc)
        canvasView.fallbackOriginScreenX = barLoc[0].toFloat()
        canvasView.fallbackOriginScreenY = (barLoc[1] - topBandPx).toFloat()
        canvasView.setToastState(message, isSuccess)

        showOrUpdatePopup(anchorBar, anchorBar.width, topBandPx)
        canvasView.postDelayed(toastDismissRunnable, TOAST_DURATION_MS)
    }

    fun dismissToastIfShowing() {
        if (!canvasView.isDragging && canvasView.hasToast) {
            dismiss()
        }
    }

    fun dismiss() {
        canvasView.removeCallbacks(toastDismissRunnable)
        canvasView.clearAll()
        if (popupWindow.isShowing) {
            runCatching { popupWindow.dismiss() }
        }
    }

    private fun showOrUpdatePopup(anchorBar: View, popupW: Int, popupH: Int) {
        val yOffset = -(anchorBar.height + topBandPx)
        runCatching {
            if (popupWindow.isShowing) {
                popupWindow.update(anchorBar, 0, yOffset, popupW, popupH)
            } else {
                popupWindow.width = popupW
                popupWindow.height = popupH
                popupWindow.showAsDropDown(anchorBar, 0, yOffset)
            }
        }
    }

    private class OverlayCanvasView(
        context: Context,
        private val topBandPx: Int
    ) : View(context) {

        var palette: ThemePalette = ThemeCatalog.resolveForContext(context)
        var fallbackOriginScreenX: Float = 0f
        var fallbackOriginScreenY: Float = 0f

        var isDragging: Boolean = false
            private set
        var hasToast: Boolean = false
            private set

        private var candidateText: String = ""
        private var fingerRawX: Float = 0f
        private var fingerRawY: Float = 0f
        private var isArmed: Boolean = false

        private var toastMessage: String = ""
        private var toastSuccess: Boolean = true

        private val density = resources.displayMetrics.density
        private val screenLoc = IntArray(2)
        private val dropRect = RectF()
        private val chipRect = RectF()
        private val toastRect = RectF()
        private val iconPath = Path()

        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.LEFT
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        private val chipTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        init {
            isClickable = false
            isFocusable = false
        }

        fun setDragState(text: String, rawX: Float, rawY: Float, armed: Boolean) {
            isDragging = true
            hasToast = false
            candidateText = text
            fingerRawX = rawX
            fingerRawY = rawY
            isArmed = armed
            invalidate()
        }

        fun updateDragPosition(rawX: Float, rawY: Float, armed: Boolean) {
            fingerRawX = rawX
            fingerRawY = rawY
            isArmed = armed
            invalidate()
        }

        fun clearDragState() {
            isDragging = false
            candidateText = ""
            isArmed = false
            invalidate()
        }

        fun setToastState(message: String, isSuccess: Boolean) {
            isDragging = false
            hasToast = true
            toastMessage = message
            toastSuccess = isSuccess
            invalidate()
        }

        fun clearAll() {
            isDragging = false
            hasToast = false
            candidateText = ""
            toastMessage = ""
            isArmed = false
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (width <= 0 || height <= 0) return

            if (isDragging) {
                drawDropZone(canvas)
                // Once armed, the word is visually absorbed into the open-lid red bar ("松手移除「...」"),
                // keeping the space directly above CandidateBarView completely uncluttered.
                if (!isArmed) {
                    drawFloatingCandidateChip(canvas)
                }
            } else if (hasToast && toastMessage.isNotEmpty()) {
                drawFeedbackToast(canvas)
            }
        }

        private fun drawDropZone(canvas: Canvas) {
            val pal = palette
            val padH = if (isArmed) 12f * density else 16f * density
            val barH = if (isArmed) 52f * density else 48f * density
            val bottom = topBandPx - 12f * density
            val top = (bottom - barH).coerceAtLeast(4f * density)
            dropRect.set(padH, top, width - padH, bottom)
            val radius = barH * 0.5f

            // Soft elevation shadow
            fillPaint.color = if (isArmed) ThemeColorUtils.withAlpha(pal.dangerArmedFill, 66) else pal.keyShadow
            canvas.drawRoundRect(
                dropRect.left,
                dropRect.top + 2.5f * density,
                dropRect.right,
                dropRect.bottom + 2.5f * density,
                radius,
                radius,
                fillPaint
            )

            // Pill background & crisp border
            fillPaint.color = if (isArmed) pal.dangerArmedFill else pal.dangerSurface
            canvas.drawRoundRect(dropRect, radius, radius, fillPaint)

            strokePaint.color = if (isArmed) pal.dangerArmedFill else pal.dangerStroke
            strokePaint.strokeWidth = (if (isArmed) 1.5f else 1.2f) * density
            canvas.drawRoundRect(dropRect, radius, radius, strokePaint)

            val contentColor = if (isArmed) pal.dangerArmedText else pal.dangerText
            val label = if (isArmed) {
                val shortWord = CandidateDeleteGestureTracker.truncateForUi(candidateText, maxCodePoints = 8)
                "松手移除「$shortWord」"
            } else {
                "拖到此处移除用户词"
            }

            textPaint.color = contentColor
            textPaint.textSize = (if (isArmed) 14.5f else 13.5f) * density
            val textW = textPaint.measureText(label)
            val iconSize = 18f * density
            val gap = 8f * density
            val totalW = iconSize + gap + textW
            val startX = dropRect.centerX() - totalW * 0.5f
            val centerY = dropRect.centerY()

            drawTrashIcon(
                canvas = canvas,
                cx = startX + iconSize * 0.5f,
                cy = centerY,
                size = iconSize,
                color = contentColor,
                lidOpen = isArmed
            )

            val baseline = centerY - (textPaint.descent() + textPaint.ascent()) * 0.5f
            canvas.drawText(label, startX + iconSize + gap, baseline, textPaint)
        }

        private fun drawFloatingCandidateChip(canvas: Canvas) {
            val pal = palette
            getLocationOnScreen(screenLoc)
            val originX = if (screenLoc[0] == 0 && screenLoc[1] == 0 && fallbackOriginScreenY > 0f) {
                fallbackOriginScreenX
            } else {
                screenLoc[0].toFloat()
            }
            val originY = if (screenLoc[0] == 0 && screenLoc[1] == 0 && fallbackOriginScreenY > 0f) {
                fallbackOriginScreenY
            } else {
                screenLoc[1].toFloat()
            }

            val localX = fingerRawX - originX
            val localY = fingerRawY - originY

            val displayWord = CandidateDeleteGestureTracker.truncateForUi(candidateText, maxCodePoints = 10)
            chipTextPaint.textSize = 17f * density
            val textW = chipTextPaint.measureText(displayWord)
            val chipW = (textW + 28f * density).coerceIn(52f * density, width - 32f * density)
            val chipH = 38f * density

            val cx = localX.coerceIn(chipW * 0.5f + 10f * density, (width - chipW * 0.5f - 10f * density).coerceAtLeast(chipW * 0.5f))
            val desiredCy = localY - 26f * density
            val minCy = dropRect.bottom + chipH * 0.5f + 2f * density
            val maxCy = (height - chipH * 0.5f - 6f * density).coerceAtLeast(minCy)
            val cy = desiredCy.coerceIn(minCy, maxCy)

            chipRect.set(cx - chipW * 0.5f, cy - chipH * 0.5f, cx + chipW * 0.5f, cy + chipH * 0.5f)
            val radius = 10f * density

            // Shadow
            fillPaint.color = pal.keyShadow
            fillPaint.alpha = 55
            canvas.drawRoundRect(
                chipRect.left,
                chipRect.top + 2f * density,
                chipRect.right,
                chipRect.bottom + 2f * density,
                radius,
                radius,
                fillPaint
            )
            fillPaint.alpha = 255

            // Chip surface & border
            fillPaint.color = pal.popupSurface
            fillPaint.alpha = 248
            canvas.drawRoundRect(chipRect, radius, radius, fillPaint)
            fillPaint.alpha = 255

            strokePaint.color = pal.accentKeyFill
            strokePaint.strokeWidth = 1.4f * density
            strokePaint.alpha = 215
            canvas.drawRoundRect(chipRect, radius, radius, strokePaint)
            strokePaint.alpha = 255

            chipTextPaint.color = pal.primaryText
            val baseline = chipRect.centerY() - (chipTextPaint.descent() + chipTextPaint.ascent()) * 0.5f
            canvas.drawText(displayWord, chipRect.centerX(), baseline, chipTextPaint)

            // Draw upward guide chevron only when there is clean breathing room below the drop bar
            if (chipRect.top > dropRect.bottom + 22f * density) {
                val arrowY = chipRect.top - 8f * density
                val halfW = 5.5f * density
                val arrowH = 3.8f * density
                iconPaint.color = pal.dangerText
                iconPaint.strokeWidth = 1.8f * density
                iconPaint.alpha = 200
                iconPath.reset()
                iconPath.moveTo(cx - halfW, arrowY + arrowH * 0.5f)
                iconPath.lineTo(cx, arrowY - arrowH * 0.5f)
                iconPath.lineTo(cx + halfW, arrowY + arrowH * 0.5f)
                canvas.drawPath(iconPath, iconPaint)
                iconPaint.alpha = 255
            }
        }

        private fun drawFeedbackToast(canvas: Canvas) {
            val pal = palette
            textPaint.textSize = 13f * density
            val textW = textPaint.measureText(toastMessage)
            val iconSize = 15f * density
            // Optically compensate for full-width CJK corner brackets' built-in side bearings
            val gap = if (toastMessage.startsWith("「")) 4f * density else 7f * density
            val padLeft = 15f * density
            val padRight = if (toastMessage.endsWith("」")) 12f * density else 15f * density
            val pillH = 38f * density
            val pillW = (padLeft + iconSize + gap + textW + padRight).coerceAtMost(width - 24f * density)

            val cx = width * 0.5f
            val bottom = topBandPx - 14f * density
            val top = (bottom - pillH).coerceAtLeast(4f * density)
            toastRect.set(cx - pillW * 0.5f, top, cx + pillW * 0.5f, bottom)
            val radius = pillH * 0.5f

            // Shadow
            fillPaint.color = pal.keyShadow
            canvas.drawRoundRect(
                toastRect.left,
                toastRect.top + 2f * density,
                toastRect.right,
                toastRect.bottom + 2f * density,
                radius,
                radius,
                fillPaint
            )

            fillPaint.color = pal.toastSurface
            canvas.drawRoundRect(toastRect, radius, radius, fillPaint)

            strokePaint.color = pal.popupStroke
            strokePaint.strokeWidth = 0.8f * density
            canvas.drawRoundRect(toastRect, radius, radius, strokePaint)

            val startX = toastRect.left + padLeft
            val cy = toastRect.centerY()

            if (toastSuccess) {
                // Crisp vector checkmark
                iconPaint.color = pal.successColor
                iconPaint.strokeWidth = 2.0f * density
                iconPath.reset()
                iconPath.moveTo(startX + 2f * density, cy + 0.5f * density)
                iconPath.lineTo(startX + 5.5f * density, cy + 4f * density)
                iconPath.lineTo(startX + 12.5f * density, cy - 4f * density)
                canvas.drawPath(iconPath, iconPaint)
            } else {
                // High-contrast info icon matching checkmark visual weight
                val infoColor = pal.infoColor
                iconPaint.color = infoColor
                iconPaint.strokeWidth = 1.6f * density
                canvas.drawCircle(startX + iconSize * 0.5f, cy, 6.2f * density, iconPaint)
                fillPaint.color = infoColor
                canvas.drawCircle(startX + iconSize * 0.5f, cy - 2.6f * density, 1.0f * density, fillPaint)
                canvas.drawLine(
                    startX + iconSize * 0.5f,
                    cy - 0.3f * density,
                    startX + iconSize * 0.5f,
                    cy + 3.2f * density,
                    iconPaint
                )
            }

            textPaint.color = pal.toastText
            val baseline = cy - (textPaint.descent() + textPaint.ascent()) * 0.5f
            canvas.drawText(toastMessage, startX + iconSize + gap, baseline, textPaint)
        }

        private fun drawTrashIcon(
            canvas: Canvas,
            cx: Float,
            cy: Float,
            size: Float,
            color: Int,
            lidOpen: Boolean
        ) {
            iconPaint.color = color
            iconPaint.strokeWidth = 1.7f * density

            val half = size * 0.5f
            val bodyTop = cy - half * 0.28f
            val bodyBottom = cy + half * 0.86f
            val bodyHalfTop = half * 0.62f
            val bodyHalfBottom = half * 0.48f

            // Bucket outline (clean tapered trapezoid with rounded bottom corners)
            iconPath.reset()
            iconPath.moveTo(cx - bodyHalfTop, bodyTop)
            iconPath.lineTo(cx - bodyHalfBottom, bodyBottom - 1.5f * density)
            iconPath.quadTo(cx - bodyHalfBottom, bodyBottom, cx - bodyHalfBottom + 1.5f * density, bodyBottom)
            iconPath.lineTo(cx + bodyHalfBottom - 1.5f * density, bodyBottom)
            iconPath.quadTo(cx + bodyHalfBottom, bodyBottom, cx + bodyHalfBottom, bodyBottom - 1.5f * density)
            iconPath.lineTo(cx + bodyHalfTop, bodyTop)
            canvas.drawPath(iconPath, iconPaint)

            // Two inner vertical ribs
            val ribTop = bodyTop + 2.6f * density
            val ribBottom = bodyBottom - 2.6f * density
            val ribOffset = half * 0.22f
            canvas.drawLine(cx - ribOffset, ribTop, cx - ribOffset * 0.85f, ribBottom, iconPaint)
            canvas.drawLine(cx + ribOffset, ribTop, cx + ribOffset * 0.85f, ribBottom, iconPaint)

            // Lid + handle (tilts open smoothly when armed)
            val lidY = bodyTop - 1.8f * density
            val lidHalfW = half * 0.78f
            val handleHalfW = half * 0.28f
            val handleH = 2.4f * density

            canvas.save()
            if (lidOpen) {
                canvas.rotate(-22f, cx - lidHalfW, lidY)
                canvas.translate(0f, -1.6f * density)
            }
            canvas.drawLine(cx - lidHalfW, lidY, cx + lidHalfW, lidY, iconPaint)
            iconPath.reset()
            iconPath.moveTo(cx - handleHalfW, lidY)
            iconPath.lineTo(cx - handleHalfW, lidY - handleH)
            iconPath.lineTo(cx + handleHalfW, lidY - handleH)
            iconPath.lineTo(cx + handleHalfW, lidY)
            canvas.drawPath(iconPath, iconPaint)
            canvas.restore()
        }
    }

    companion object {
        const val TOP_BAND_DP = 76
        private const val TOAST_DURATION_MS = 1650L
    }
}
