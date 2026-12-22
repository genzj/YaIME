package info.genzj.yaime.ui

import kotlin.math.abs

/**
 * Pure-Kotlin typography and optical alignment math for [KeyboardView] and [KeyPopupOverlayView].
 *
 * Kept free of Android framework dependencies so every alignment, optical-centering, and
 * height-scaling invariant can be verified deterministically in fast JVM unit tests.
 */
object KeyLabelTypography {

    data class KeyVerticalSlots(
        val topHintCenterY: Float,
        val primaryCenterY: Float,
        val secondaryCenterY: Float,
        val bottomHintCenterY: Float
    )

    private val FULLWIDTH_PUNCT_CHARS = setOf(
        '，', '。', '、', '！', '？', '：', '；',
        '（', '）', '【', '】', '《', '》',
        '“', '”', '‘', '’', '…', '—', '￥'
    )

    fun isEmojiText(text: String): Boolean {
        if (text.isEmpty()) return false
        return text.any { ch -> Character.isSurrogate(ch) }
    }

    fun isFullwidthPunctuation(text: String): Boolean {
        if (text.isEmpty() || isEmojiText(text)) return false
        return text.all { ch -> ch in FULLWIDTH_PUNCT_CHARS }
    }

    /**
     * Multi-letter or Hanzi word hints (e.g. "清空", "Clear", "中/En") use font-metrics vertical
     * centering so baseline rhythm stays consistent across letters/characters.
     */
    fun isTextualHint(text: String): Boolean {
        if (text.isEmpty()) return false
        return text.any { ch -> Character.isLetter(ch) }
    }

    /**
     * Subtle optical size compensation for intrinsically tiny punctuation glyphs so every hint
     * reads at balanced visual weight at both standard and compact keyboard heights.
     */
    fun hintOpticalScale(label: String): Float = when (label) {
        "‘’", "“”" -> 1.24f
        "*" -> 1.22f
        "_" -> 1.14f
        "……" -> 1.08f
        "、", "。", "，", "；", "：", "！", "？" -> 1.06f
        else -> 1.0f
    }

    /**
     * Extra tracking for paired curly quotation marks so opening/closing glyphs stay visibly
     * separated instead of fusing into a single narrow mark.
     */
    fun hintLetterSpacing(label: String): Float = when (label) {
        "‘’", "“”" -> 0.14f
        else -> 0f
    }

    /**
     * Computes the `x` coordinate for `Canvas.drawText(..., Paint.Align.CENTER)` so the glyph's
     * tight ink horizontal center `(boundsLeft + boundsRight) / 2` lands exactly on [targetCenterX].
     *
     * Fullwidth Chinese punctuation like `！`, `：`, `？`, `；`, `，`, `。`, `、` carry generous
     * trailing whitespace in CJK fonts, causing standard advance-width centering to skew left.
     */
    fun computeOpticalCenterX(
        targetCenterX: Float,
        advanceWidth: Float,
        boundsLeft: Float,
        boundsRight: Float
    ): Float {
        if (advanceWidth <= 0f || boundsRight <= boundsLeft) {
            return targetCenterX
        }
        val advanceCenter = advanceWidth * 0.5f
        val inkCenter = (boundsLeft + boundsRight) * 0.5f
        val maxShift = advanceWidth * 0.45f
        val shift = (advanceCenter - inkCenter).coerceIn(-maxShift, maxShift)
        return targetCenterX + shift
    }

    /**
     * Computes the baseline `y` coordinate for `Canvas.drawText` within a vertical slot centered
     * at [targetCenterY].
     *
     * - For punctuation/symbol hints, centers the glyph's actual ink bounds vertically so high
     *   glyphs (`*`, `‘’`, `“”`, `^`), mid glyphs (`+`, `-`, `——`, `=`), and low glyphs (`、`,
     *   `。`, `；`, `……`) align cleanly on a single visual centerline.
     * - For underscore (`_`), preserves its unmistakable low baseline position inside the hint
     *   slot so it stays clearly distinct from `-` and `——` without hugging the key border.
     */
    fun computeOpticalBaselineY(
        targetCenterY: Float,
        boundsTop: Float,
        boundsBottom: Float,
        fontAscent: Float,
        fontDescent: Float,
        useInkVerticalCenter: Boolean,
        isUnderscore: Boolean,
        textSizePx: Float
    ): Float {
        val fontMetricsBaseline = targetCenterY - (fontAscent + fontDescent) * 0.5f
        if (!useInkVerticalCenter || boundsBottom <= boundsTop) {
            return fontMetricsBaseline
        }
        val inkMidY = (boundsTop + boundsBottom) * 0.5f
        if (isUnderscore) {
            // Sit along the lower baseline of the hint band (clearly lower than `-` / `——`,
            // while remaining well inside the key's bottom margin).
            val lowTargetCenterY = targetCenterY + textSizePx * 0.24f
            return lowTargetCenterY - inkMidY
        }
        return targetCenterY - inkMidY
    }

    /**
     * Computes proportional vertical slot centers inside a key rect so 2-, 3-, and 4-tier keys
     * stay cleanly separated, aligned across rows, and never clip at standard or small heights.
     */
    fun computeVerticalSlotCenters(
        rectTop: Float,
        rectHeight: Float,
        rowHeightPx: Float,
        hasFlickUp: Boolean,
        hasSecondary: Boolean,
        hasFlickDown: Boolean
    ): KeyVerticalSlots {
        val isShortStripKey = rowHeightPx > 0f && rectHeight < rowHeightPx * 0.85f
        val topRatio = if (isShortStripKey) 0.21f else 0.152f
        val bottomRatio = if (isShortStripKey) 0.79f else 0.848f

        val (primaryRatio, secondaryRatio) = when {
            hasFlickUp && hasSecondary && hasFlickDown -> 0.395f to 0.628f
            hasFlickUp && hasSecondary && !hasFlickDown -> 0.49f to 0.78f
            !hasFlickUp && hasSecondary && hasFlickDown -> 0.34f to 0.59f
            !hasFlickUp && hasSecondary && !hasFlickDown -> 0.42f to 0.74f
            hasFlickUp && !hasSecondary && hasFlickDown -> 0.50f to 0.72f
            hasFlickUp && !hasSecondary && !hasFlickDown ->
                (if (isShortStripKey) 0.60f else 0.555f) to 0.74f
            !hasFlickUp && !hasSecondary && hasFlickDown -> 0.445f to 0.72f
            else -> 0.50f to 0.74f
        }

        return KeyVerticalSlots(
            topHintCenterY = rectTop + rectHeight * topRatio,
            primaryCenterY = rectTop + rectHeight * primaryRatio,
            secondaryCenterY = rectTop + rectHeight * secondaryRatio,
            bottomHintCenterY = rectTop + rectHeight * bottomRatio
        )
    }

    /**
     * Returns true when a label has meaningful horizontal optical offset worth correcting.
     * Kept helper for diagnostics/tests.
     */
    fun horizontalOpticalOffset(advanceWidth: Float, boundsLeft: Float, boundsRight: Float): Float {
        if (advanceWidth <= 0f || boundsRight <= boundsLeft) return 0f
        val delta = advanceWidth * 0.5f - (boundsLeft + boundsRight) * 0.5f
        return if (abs(delta) < 0.01f) 0f else delta
    }
}
