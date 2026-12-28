package info.genzj.yaime.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import info.genzj.yaime.haptics.HapticController
import info.genzj.yaime.haptics.HapticEvent
import info.genzj.yaime.keyboard.gesture.ActiveKeyVisualState
import info.genzj.yaime.keyboard.gesture.CrossPopupGeometry
import info.genzj.yaime.keyboard.gesture.CrossPopupLayoutSolver
import info.genzj.yaime.keyboard.gesture.CrossPopupMetrics
import info.genzj.yaime.keyboard.gesture.FlickDirection
import info.genzj.yaime.keyboard.gesture.GestureCallbacks
import info.genzj.yaime.keyboard.gesture.KeyGestureDetector
import info.genzj.yaime.keyboard.gesture.PopupRect
import info.genzj.yaime.keyboard.model.KeyAction
import info.genzj.yaime.keyboard.model.KeySpec
import info.genzj.yaime.keyboard.model.KeyStyle
import info.genzj.yaime.keyboard.model.KeyboardLayout
import info.genzj.yaime.keyboard.model.LanguageIndicatorState
import info.genzj.yaime.keyboard.model.PopupLayoutMode
import info.genzj.yaime.theme.ThemeCatalog
import info.genzj.yaime.theme.ThemeColorUtils
import info.genzj.yaime.theme.ThemePalette
import kotlin.math.max
import kotlin.math.min

/**
 * High-performance native Canvas keyboard view shared by both the live InputMethodService
 * and the interactive Height/Theme Preview activities.
 */
class KeyboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var palette: ThemePalette = ThemeCatalog.resolveForContext(context)
        set(value) {
            field = value
            invalidate()
        }

    var hapticController: HapticController? = null
    var onKeyActionListener: ((KeyAction) -> Unit)? = null
    var onVisualStateListener: ((ActiveKeyVisualState, RectF?) -> Unit)? = null
    var popupTopHeadroomPxProvider: (() -> Float)? = null
    var previewOnly: Boolean = false

    private var layout: KeyboardLayout? = null
    private var visualState: ActiveKeyVisualState = ActiveKeyVisualState()
    private var isPopupBlurApplied: Boolean = false

    private val handler = Handler(Looper.getMainLooper())
    private var longPressRunnable: Runnable? = null
    private var repeatRunnable: Runnable? = null

    private val density = resources.displayMetrics.density
    private val keyGapPx = 3.5f * density
    private val edgePadHPx = 4f * density
    private val edgePadVPx = 4f * density
    private val cornerRadiusPx = 8f * density
    private val shadowOffsetPx = 1.2f * density

    private val keyRect = RectF()
    private val shadowRect = RectF()

    private val hintNormalTypeface: Typeface = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        Typeface.create(Typeface.SANS_SERIF, 500, false)
    } else {
        Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 0.8f * density
    }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val primaryTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    private val secondaryTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.SANS_SERIF
    }
    private val hintTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.SANS_SERIF
    }
    private val popupMeasurePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }

    private val gestureDetector: KeyGestureDetector = KeyGestureDetector(
        callbacks = object : GestureCallbacks {
            override fun onKeyAction(action: KeyAction) {
                onKeyActionListener?.invoke(action)
            }

            override fun onVisualStateChanged(state: ActiveKeyVisualState) {
                visualState = state
                syncPopupBlurEffect(state.isFloatingPopupActive)
                val pressedRect = state.pressedKey?.let { computeKeyRectCopy(it) }
                onVisualStateListener?.invoke(state, pressedRect)
                invalidate()
            }

            override fun onHapticTap(isModifier: Boolean) {
                hapticController?.perform(
                    if (isModifier) HapticEvent.KEY_MODIFIER else HapticEvent.KEY_TAP
                )
            }

            override fun onHapticFlick() {
                hapticController?.perform(HapticEvent.FLICK_TRIGGER)
            }

            override fun onHapticLongPressOpen() {
                hapticController?.perform(HapticEvent.LONG_PRESS_OPEN)
            }

            override fun onHapticPopupStep() {
                hapticController?.perform(HapticEvent.POPUP_SLIDE_STEP)
            }

            override fun scheduleLongPress(delayMs: Long, token: Int) {
                cancelLongPress()
                val r = Runnable { gestureDetector.onLongPressTimeout(token) }
                longPressRunnable = r
                handler.postDelayed(r, delayMs)
            }

            override fun cancelLongPress() {
                longPressRunnable?.let { handler.removeCallbacks(it) }
                longPressRunnable = null
            }

            override fun scheduleRepeat(delayMs: Long, token: Int) {
                cancelRepeat()
                val r = Runnable { gestureDetector.onRepeatTimeout(token) }
                repeatRunnable = r
                handler.postDelayed(r, delayMs)
            }

            override fun cancelRepeat() {
                repeatRunnable?.let { handler.removeCallbacks(it) }
                repeatRunnable = null
            }
        },
        flickThresholdPxProvider = { 24f * density },
        popupCellWidthPxProvider = { 44f * density },
        popupBoundsProvider = { key, count -> computePopupHorizontalBounds(key, count) },
        crossPopupGeometryProvider = { key -> computeCrossPopupGeometry(key) }
    )

    fun setKeyboardLayout(newLayout: KeyboardLayout) {
        if (layout == newLayout) return
        gestureDetector.onCancel()
        layout = newLayout
        invalidate()
    }

    fun cancelActiveTouches() {
        gestureDetector.onCancel()
    }

    fun setPreviewVisualState(state: ActiveKeyVisualState) {
        visualState = state
        syncPopupBlurEffect(state.isFloatingPopupActive)
        invalidate()
    }

    private fun syncPopupBlurEffect(active: Boolean) {
        if (isPopupBlurApplied == active) return
        isPopupBlurApplied = active
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            setRenderEffect(
                if (active) {
                    val radius = 4.5f * density
                    RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP)
                } else {
                    null
                }
            )
        }
    }

    fun computeKeyRectForPreview(key: KeySpec): RectF = computeKeyRectCopy(key)

    fun computeCrossPopupGeometry(key: KeySpec, topHeadroomPx: Float? = null): CrossPopupGeometry? {
        if (key.popupLayoutMode != PopupLayoutMode.CROSS_2D) return null
        val spec = key.crossPopup ?: return null
        if (spec.isEmpty || width <= 0 || height <= 0) return null

        val keyRectCopy = computeKeyRectCopy(key)
        val anchor = PopupRect(keyRectCopy.left, keyRectCopy.top, keyRectCopy.right, keyRectCopy.bottom)
        val headroom = (topHeadroomPx ?: popupTopHeadroomPxProvider?.invoke() ?: (CandidateBarView.BAR_HEIGHT_DP * density))
            .coerceAtLeast(0f)
        val usableBounds = PopupRect(
            left = 0f,
            top = -headroom,
            right = width.toFloat(),
            bottom = height.toFloat()
        )
        val metrics = CrossPopupMetrics.fromDensity(density)
        popupMeasurePaint.textSize = 15.5f * density
        return CrossPopupLayoutSolver.solve(
            spec = spec,
            anchorRect = anchor,
            usableBounds = usableBounds,
            metrics = metrics,
            labelWidthProvider = { label -> popupMeasurePaint.measureText(label) }
        )
    }

    fun computePopupHorizontalBounds(key: KeySpec, optionCount: Int): Pair<Float, Float> {
        val count = optionCount.coerceAtLeast(1)
        val margin = 8f * density
        val maxAvail = (width - margin * 2f).coerceAtLeast(120f * density)
        val hasWideOption = key.longPressOptions.any { it.label.length > 2 }
        var desiredCellW = 46f * density
        if (hasWideOption) {
            popupMeasurePaint.textSize = 14.5f * density
            val maxLabelW = key.longPressOptions.maxOfOrNull { popupMeasurePaint.measureText(it.label) } ?: 0f
            desiredCellW = max(desiredCellW, maxLabelW + 24f * density)
        }
        val cellW = min(desiredCellW, maxAvail / count)
        val totalW = cellW * count
        val rect = computeKeyRectCopy(key)
        val idealLeft = rect.centerX() - totalW * 0.5f
        val clampedLeft = idealLeft.coerceIn(margin, (width - margin - totalW).coerceAtLeast(margin))
        return clampedLeft to cellW
    }

    private fun computeKeyRect(key: KeySpec, out: RectF) {
        val availW = (width - edgePadHPx * 2f).coerceAtLeast(1f)
        val availH = (height - edgePadVPx * 2f).coerceAtLeast(1f)
        out.set(
            edgePadHPx + key.left * availW + keyGapPx * 0.5f,
            edgePadVPx + key.top * availH + keyGapPx * 0.5f,
            edgePadHPx + key.right * availW - keyGapPx * 0.5f,
            edgePadVPx + key.bottom * availH - keyGapPx * 0.5f
        )
    }

    private fun computeKeyRectCopy(key: KeySpec): RectF {
        val r = RectF()
        computeKeyRect(key, r)
        return r
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (previewOnly) return false
        val currentLayout = layout ?: return false
        val availW = (width - edgePadHPx * 2f).coerceAtLeast(1f)
        val availH = (height - edgePadVPx * 2f).coerceAtLeast(1f)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val idx = event.actionIndex
                val pid = event.getPointerId(idx)
                val x = event.getX(idx)
                val y = event.getY(idx)
                val nx = ((x - edgePadHPx) / availW).coerceIn(0f, 1f)
                val ny = ((y - edgePadVPx) / availH).coerceIn(0f, 1f)
                val hitKey = currentLayout.findKeyAt(nx, ny)
                gestureDetector.onPointerDown(pid, x, y, hitKey)
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until event.pointerCount) {
                    gestureDetector.onPointerMove(
                        event.getPointerId(i),
                        event.getX(i),
                        event.getY(i)
                    )
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val idx = event.actionIndex
                gestureDetector.onPointerUp(
                    event.getPointerId(idx),
                    event.getX(idx),
                    event.getY(idx)
                )
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                gestureDetector.onCancel()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val currentLayout = layout ?: return
        val pal = palette

        fillPaint.color = pal.keyboardBackground
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fillPaint)

        val rowHeightPx = ((height - edgePadVPx * 2f) / 4f).coerceAtLeast(36f * density)
        val heightScale = (rowHeightPx / (64f * density)).coerceIn(0.74f, 1.32f)

        shadowPaint.color = pal.keyShadow
        strokePaint.color = pal.keyStroke

        for (key in currentLayout.keys) {
            computeKeyRect(key, keyRect)
            val isPressed = visualState.pressedKey?.id == key.id
            val flick = if (isPressed) visualState.flickDirection else FlickDirection.NONE

            // Key background shadow + fill
            if (!isPressed) {
                shadowRect.set(
                    keyRect.left,
                    keyRect.top + shadowOffsetPx,
                    keyRect.right,
                    keyRect.bottom + shadowOffsetPx
                )
                canvas.drawRoundRect(shadowRect, cornerRadiusPx, cornerRadiusPx, shadowPaint)
            }

            fillPaint.color = when (key.style) {
                KeyStyle.NORMAL, KeyStyle.SPACE -> if (isPressed) pal.normalKeyPressed else pal.normalKeyFill
                KeyStyle.FUNCTION -> if (isPressed) pal.functionKeyPressed else pal.functionKeyFill
                KeyStyle.PUNCT_STRIP -> if (isPressed) pal.punctStripPressed else pal.punctStripFill
                KeyStyle.ACCENT -> if (isPressed) pal.accentKeyPressed else pal.accentKeyFill
            }
            canvas.drawRoundRect(keyRect, cornerRadiusPx, cornerRadiusPx, fillPaint)
            canvas.drawRoundRect(keyRect, cornerRadiusPx, cornerRadiusPx, strokePaint)

            drawKeyLabels(canvas, key, keyRect, pal, rowHeightPx, heightScale, currentLayout.isCompactKeys, flick)
            if (key.showCapsLockLedBar) {
                drawShiftCapsLockLedBar(canvas, key, keyRect, pal, heightScale)
            }
        }

        // CapsLock LED-like square indicator in the left margin beside key 'a' on English 26-key
        if (currentLayout.showCapsLockLed) {
            val availW = (width - edgePadHPx * 2f).coerceAtLeast(1f)
            val availH = (height - edgePadVPx * 2f).coerceAtLeast(1f)
            val cx = edgePadHPx + 0.025f * availW
            val cy = edgePadVPx + 0.375f * availH
            val half = (4.5f * density * heightScale).coerceIn(3.5f * density, 6.5f * density)
            val r = 2.2f * density
            drawCapsLockLedIndicator(
                canvas = canvas,
                left = cx - half,
                top = cy - half,
                right = cx + half,
                bottom = cy + half,
                cornerRadius = r,
                active = currentLayout.capsLockActive,
                onAccentSurface = false,
                pal = pal
            )
        }

        // Dim the keyboard surface while a floating long-press popup is active (paired with
        // GPU RenderEffect blur on API 31+); the crisp anchor preview key and floating arms
        // are rendered unblurred on top in KeyPopupOverlayView.
        if (visualState.isFloatingPopupActive) {
            val hasBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            val scrimAlpha = when {
                pal.isDark && hasBlur -> 0x58
                pal.isDark -> 0x66
                hasBlur -> 0x3C
                else -> 0x46
            }
            fillPaint.color = ThemeColorUtils.withAlpha(Color.BLACK, scrimAlpha)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fillPaint)
        }
    }

    private fun drawKeyLabels(
        canvas: Canvas,
        key: KeySpec,
        rect: RectF,
        pal: ThemePalette,
        rowHeightPx: Float,
        heightScale: Float,
        isCompact: Boolean,
        activeFlick: FlickDirection
    ) {
        val cx = rect.centerX()
        val hasSecondary = !key.secondaryLabel.isNullOrEmpty()
        val hasFlickUp = !key.flickUpLabel.isNullOrEmpty()
        val hasFlickDown = !key.flickDownLabel.isNullOrEmpty() &&
            key.showFlickDownHint &&
            (!isCompact || KeyLabelTypography.shouldShowCompactFlickDown(rect.height(), density))
        val useCompactStaggeredHints = isCompact && hasFlickUp && hasFlickDown
        val keyHeightScale = (rect.height() / (61.5f * density)).coerceIn(0.64f, 1.32f)
        val slots = KeyLabelTypography.computeVerticalSlotCenters(
            rectTop = rect.top,
            rectHeight = rect.height(),
            rowHeightPx = rowHeightPx,
            hasFlickUp = hasFlickUp,
            hasSecondary = hasSecondary,
            hasFlickDown = hasFlickDown
        )
        val staggerSlots = if (useCompactStaggeredHints) {
            KeyLabelTypography.computeCompactStaggeredHintSlots(
                rectLeft = rect.left,
                rectTop = rect.top,
                rectWidth = rect.width(),
                rectHeight = rect.height(),
                density = density
            )
        } else {
            null
        }

        // Flick-up hint (top-left staggered on compact 3-tier keys, top-center otherwise)
        if (hasFlickUp) {
            drawHintLabel(
                canvas = canvas,
                label = key.flickUpLabel!!,
                targetCenterX = staggerSlots?.topCenterX ?: cx,
                targetCenterY = staggerSlots?.topCenterY ?: slots.topHintCenterY,
                maxWidth = staggerSlots?.maxHintWidth ?: (rect.width() * 0.84f),
                pal = pal,
                keyHeightScale = keyHeightScale,
                isCompact = isCompact,
                isActive = activeFlick == FlickDirection.UP
            )
        }

        // Primary label
        val langIndicator = key.languageIndicator
        if (langIndicator != null) {
            drawLanguageIndicatorLabel(canvas, langIndicator, rect, pal, heightScale, isCompact, hasFlickUp, slots.primaryCenterY)
        } else {
            val basePrimarySp = when {
                key.style == KeyStyle.SPACE -> 13.5f
                key.style == KeyStyle.FUNCTION || key.style == KeyStyle.ACCENT ->
                    if (key.primaryLabel.length > 2) 12.5f else 15.5f
                key.style == KeyStyle.PUNCT_STRIP -> 16f
                isCompact -> 15.5f
                key.primaryLabel.length >= 3 -> if (hasSecondary && hasFlickDown) 15.5f else 16.5f
                hasSecondary && hasFlickDown -> 17.5f
                else -> 18.5f
            }
            primaryTextPaint.textSize = (basePrimarySp * density * keyHeightScale)
                .coerceAtMost(rect.width() * 0.56f)
            primaryTextPaint.color = if (key.style == KeyStyle.ACCENT) pal.accentText else pal.primaryText

            val primaryLabel = key.primaryLabel
            val useOpticalPunct = KeyLabelTypography.isFullwidthPunctuation(primaryLabel)
            val primaryCenterY = if (key.showCapsLockLedBar && !hasFlickUp && !hasSecondary && !hasFlickDown) {
                rect.top + rect.height() * 0.56f
            } else {
                slots.primaryCenterY
            }
            if (useOpticalPunct) {
                val metrics = GlyphMetricsCache.getLabelMetrics(primaryTextPaint.typeface, primaryLabel)
                val drawX = cx + metrics.opticalCenterOffsetXEm * primaryTextPaint.textSize
                val baseline = if (metrics.hasValidBounds) {
                    KeyLabelTypography.computeBaselineYFromNormalizedInkMid(
                        targetCenterY = primaryCenterY,
                        inkMidYEm = metrics.inkMidYEm,
                        isUnderscore = false,
                        textSizePx = primaryTextPaint.textSize
                    )
                } else {
                    GlyphMetricsCache.computeReferenceBaselineY(primaryTextPaint, primaryLabel, primaryCenterY)
                }
                canvas.drawText(primaryLabel, drawX, baseline, primaryTextPaint)
            } else {
                val primaryBaseline = GlyphMetricsCache.computeReferenceBaselineY(
                    primaryTextPaint,
                    primaryLabel,
                    primaryCenterY
                )
                canvas.drawText(primaryLabel, cx, primaryBaseline, primaryTextPaint)
            }
        }

        // Secondary label (e.g., Luanxu 17 finals hint like "a ia ua")
        if (hasSecondary) {
            val secLabel = key.secondaryLabel!!
            val secBase = if (key.style == KeyStyle.SPACE) 9.5f else 9.4f
            var secSize = (secBase * density * keyHeightScale)
                .coerceAtLeast(7.4f * density)
            secondaryTextPaint.textSize = secSize
            val maxSecW = rect.width() * 0.88f
            val measuredSecW = secondaryTextPaint.measureText(secLabel)
            if (measuredSecW > maxSecW && measuredSecW > 0f) {
                secSize *= (maxSecW / measuredSecW)
                secondaryTextPaint.textSize = secSize
            }
            secondaryTextPaint.color = pal.secondaryText
            val secBaseline = GlyphMetricsCache.computeReferenceBaselineY(
                secondaryTextPaint,
                secLabel,
                slots.secondaryCenterY
            )
            canvas.drawText(secLabel, cx, secBaseline, secondaryTextPaint)
        }

        // Flick-down hint (bottom-right staggered on compact 3-tier keys with same font/color as flick-up)
        if (hasFlickDown) {
            drawHintLabel(
                canvas = canvas,
                label = key.flickDownLabel!!,
                targetCenterX = staggerSlots?.bottomCenterX ?: cx,
                targetCenterY = staggerSlots?.bottomCenterY ?: slots.bottomHintCenterY,
                maxWidth = staggerSlots?.maxHintWidth ?: (rect.width() * 0.84f),
                pal = pal,
                keyHeightScale = keyHeightScale,
                isCompact = isCompact,
                isActive = activeFlick == FlickDirection.DOWN
            )
        }
    }

    private fun drawShiftCapsLockLedBar(
        canvas: Canvas,
        key: KeySpec,
        rect: RectF,
        pal: ThemePalette,
        heightScale: Float
    ) {
        val barW = (rect.width() * 0.42f).coerceIn(18f * density, 30f * density)
        val barH = (3.4f * density * heightScale).coerceIn(2.6f * density, 4.2f * density)
        val barTop = rect.top + (rect.height() * 0.145f).coerceIn(4.5f * density, 9.5f * density)
        val barLeft = rect.centerX() - barW * 0.5f
        drawCapsLockLedIndicator(
            canvas = canvas,
            left = barLeft,
            top = barTop,
            right = barLeft + barW,
            bottom = barTop + barH,
            cornerRadius = barH * 0.5f,
            active = key.capsLockLedActive,
            onAccentSurface = key.style == KeyStyle.ACCENT,
            pal = pal
        )
    }

    private fun drawCapsLockLedIndicator(
        canvas: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        cornerRadius: Float,
        active: Boolean,
        onAccentSurface: Boolean,
        pal: ThemePalette
    ) {
        if (active) {
            // Layered soft outer glow halos (hardware-accelerated on all API levels 26+)
            val glowColor = pal.successColor
            for (h in LED_GLOW_HALOS) {
                val gx = h[0] * density
                val gy = h[1] * density
                fillPaint.color = ThemeColorUtils.withAlpha(glowColor, h[2].toInt())
                shadowRect.set(left - gx, top - gy, right + gx, bottom + gy)
                canvas.drawRoundRect(shadowRect, cornerRadius + gy, cornerRadius + gy, fillPaint)
            }

            // Lit LED core
            fillPaint.color = glowColor
            shadowRect.set(left, top, right, bottom)
            canvas.drawRoundRect(shadowRect, cornerRadius, cornerRadius, fillPaint)

            // Subtle inner highlight filament for crisp LED read on both light and dark themes
            val w = right - left
            val h = bottom - top
            val hlW = w * 0.68f
            val hlH = (h * 0.34f).coerceAtLeast(1f * density)
            val hlLeft = (left + right - hlW) * 0.5f
            val hlTop = top + h * 0.22f
            fillPaint.color = ThemeColorUtils.withAlpha(Color.WHITE, 0x58)
            shadowRect.set(hlLeft, hlTop, hlLeft + hlW, hlTop + hlH)
            canvas.drawRoundRect(shadowRect, hlH * 0.5f, hlH * 0.5f, fillPaint)
        } else {
            fillPaint.color = if (onAccentSurface) {
                ThemeColorUtils.withAlpha(Color.BLACK, if (pal.isDark) 0x36 else 0x26)
            } else {
                ThemeColorUtils.withAlpha(pal.secondaryText, if (pal.isDark) 0x38 else 0x24)
            }
            strokePaint.color = if (onAccentSurface) {
                ThemeColorUtils.withAlpha(Color.WHITE, 0x1E)
            } else {
                ThemeColorUtils.withAlpha(pal.keyStroke, 0xB0)
            }
            shadowRect.set(left, top, right, bottom)
            canvas.drawRoundRect(shadowRect, cornerRadius, cornerRadius, fillPaint)
            canvas.drawRoundRect(shadowRect, cornerRadius, cornerRadius, strokePaint)
            strokePaint.color = pal.keyStroke
        }
    }

    companion object {
        // (expandXDp, expandYDp, alpha) from outermost soft halo to innermost glow
        private val LED_GLOW_HALOS = arrayOf(
            floatArrayOf(6.2f, 5.2f, 0x16.toFloat()),
            floatArrayOf(4.2f, 3.6f, 0x26.toFloat()),
            floatArrayOf(2.5f, 2.2f, 0x40.toFloat()),
            floatArrayOf(1.2f, 1.1f, 0x64.toFloat())
        )
    }

    private fun drawHintLabel(
        canvas: Canvas,
        label: String,
        targetCenterX: Float,
        targetCenterY: Float,
        maxWidth: Float,
        pal: ThemePalette,
        keyHeightScale: Float,
        isCompact: Boolean,
        isActive: Boolean
    ) {
        val baseSp = if (isCompact) 9.2f else 10.5f
        val minSp = if (isCompact) 7.4f else 8.0f
        val opticalScale = KeyLabelTypography.hintOpticalScale(label)
        var textSize = (baseSp * density * keyHeightScale).coerceAtLeast(minSp * density) * opticalScale
        val isEmoji = KeyLabelTypography.isEmojiText(label)
        val useInkVertical = !isEmoji && !KeyLabelTypography.isTextualHint(label)

        hintTextPaint.typeface = if (isActive) Typeface.DEFAULT_BOLD else hintNormalTypeface
        hintTextPaint.color = if (isActive) pal.accentReadable else pal.hintText
        val metrics = if (isEmoji) null else GlyphMetricsCache.getLabelMetrics(hintTextPaint.typeface, label)
        val letterSpacing = metrics?.letterSpacingEm ?: 0f
        hintTextPaint.letterSpacing = letterSpacing
        hintTextPaint.textSize = textSize

        val measured = hintTextPaint.measureText(label)
        if (measured > maxWidth && measured > 0f) {
            textSize *= (maxWidth / measured)
            hintTextPaint.textSize = textSize
        }

        val drawX: Float
        val baselineY: Float

        if (isEmoji || metrics == null) {
            drawX = targetCenterX
            baselineY = targetCenterY - (hintTextPaint.descent() + hintTextPaint.ascent()) * 0.5f
        } else {
            drawX = targetCenterX + metrics.opticalCenterOffsetXEm * textSize
            baselineY = if (useInkVertical && metrics.hasValidBounds) {
                KeyLabelTypography.computeBaselineYFromNormalizedInkMid(
                    targetCenterY = targetCenterY,
                    inkMidYEm = metrics.inkMidYEm,
                    isUnderscore = label == "_",
                    textSizePx = textSize
                )
            } else {
                GlyphMetricsCache.computeReferenceBaselineY(hintTextPaint, label, targetCenterY)
            }
        }

        canvas.drawText(label, drawX, baselineY, hintTextPaint)
        if (letterSpacing != 0f) {
            hintTextPaint.letterSpacing = 0f
        }
    }

    private fun drawLanguageIndicatorLabel(
        canvas: Canvas,
        indicator: LanguageIndicatorState,
        rect: RectF,
        pal: ThemePalette,
        heightScale: Float,
        isCompact: Boolean,
        hasFlickUp: Boolean,
        primaryCenterY: Float
    ) {
        val activeSp = if (isCompact) 14.5f else 15.0f
        val inactiveSp = if (isCompact) 10.0f else 10.5f
        var activeSize = activeSp * density * heightScale
        var inactiveSize = inactiveSp * density * heightScale
        val slashGap = 0.8f * density * heightScale

        primaryTextPaint.textSize = activeSize
        primaryTextPaint.color = pal.primaryText
        secondaryTextPaint.textSize = inactiveSize
        secondaryTextPaint.color = pal.hintText

        val activeIsChinese = indicator == LanguageIndicatorState.CHINESE
        val zhPaint = if (activeIsChinese) primaryTextPaint else secondaryTextPaint
        val enPaint = if (activeIsChinese) secondaryTextPaint else primaryTextPaint

        var zhW = zhPaint.measureText("中")
        var slashW = secondaryTextPaint.measureText("/")
        var enW = enPaint.measureText("En")
        var totalW = zhW + slashGap + slashW + slashGap + enW
        val maxW = rect.width() * 0.86f
        if (totalW > maxW && totalW > 0f) {
            val scale = maxW / totalW
            activeSize *= scale
            inactiveSize *= scale
            primaryTextPaint.textSize = activeSize
            secondaryTextPaint.textSize = inactiveSize
            zhW = zhPaint.measureText("中")
            slashW = secondaryTextPaint.measureText("/")
            enW = enPaint.measureText("En")
            totalW = zhW + slashGap + slashW + slashGap + enW
        }

        val centerY = if (hasFlickUp) primaryCenterY else rect.centerY()
        val baseline = GlyphMetricsCache.computeReferenceBaselineY(primaryTextPaint, "En", centerY)
        var x = rect.centerX() - totalW * 0.5f

        canvas.drawText("中", x + zhW * 0.5f, baseline, zhPaint)
        x += zhW + slashGap
        canvas.drawText("/", x + slashW * 0.5f, baseline, secondaryTextPaint)
        x += slashW + slashGap
        canvas.drawText("En", x + enW * 0.5f, baseline, enPaint)
    }
}
