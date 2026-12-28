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

    data class CompactStaggeredHintSlots(
        val topCenterX: Float,
        val topCenterY: Float,
        val bottomCenterX: Float,
        val bottomCenterY: Float,
        val maxHintWidth: Float
    )

    /**
     * Minimum key height (dp) required to render flick-down hints on compact keys (e.g. QWERTY 26).
     * Below this threshold (portrait min 180dp -> ~39.5dp keys, landscape min 150dp -> ~32dp keys),
     * flick-down hints are hidden automatically to prevent crowding and collision.
     */
    const val MIN_COMPACT_FLICK_DOWN_KEY_HEIGHT_DP = 42f

    private const val COMPACT_CORNER_INSET_RATIO = 0.25f
    private const val COMPACT_MAX_CORNER_INSET_DP = 11.5f
    private const val COMPACT_STAGGER_TOP_RATIO = 0.18f
    private const val COMPACT_STAGGER_BOTTOM_RATIO = 0.82f

    fun shouldShowCompactFlickDown(keyHeightPx: Float, density: Float): Boolean {
        if (density <= 0f) return false
        return keyHeightPx >= MIN_COMPACT_FLICK_DOWN_KEY_HEIGHT_DP * density
    }

    /**
     * Computes diagonal corner anchor positions (top-left for flick-up, bottom-right for flick-down)
     * for compact keys that display both hints simultaneously. Horizontal inset scales with key
     * width on narrow portrait keys and caps in dp on wide landscape keys so hints stay tucked in
     * their corners rather than drifting toward the center letter.
     */
    fun computeCompactStaggeredHintSlots(
        rectLeft: Float,
        rectTop: Float,
        rectWidth: Float,
        rectHeight: Float,
        density: Float
    ): CompactStaggeredHintSlots {
        val cornerInset = minOf(rectWidth * COMPACT_CORNER_INSET_RATIO, COMPACT_MAX_CORNER_INSET_DP * density)
        val maxHintWidth = (minOf(cornerInset * 2f, rectWidth * 0.48f) - 2f * density)
            .coerceAtLeast(10f * density)
        return CompactStaggeredHintSlots(
            topCenterX = rectLeft + cornerInset,
            topCenterY = rectTop + rectHeight * COMPACT_STAGGER_TOP_RATIO,
            bottomCenterX = rectLeft + rectWidth - cornerInset,
            bottomCenterY = rectTop + rectHeight * COMPACT_STAGGER_BOTTOM_RATIO,
            maxHintWidth = maxHintWidth
        )
    }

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
     * Returns true for labels containing Han/CJK ideographs and no Latin letters (e.g. "符",
     * "空格", "清空"), so reference-glyph baseline alignment selects `"国"` instead of `"H"`.
     */
    fun isCjkOnlyText(text: String): Boolean {
        if (text.isEmpty() || isEmojiText(text)) return false
        var hasCjk = false
        for (ch in text) {
            val isHan = ch in '\u4E00'..'\u9FFF' || ch in '\u3400'..'\u4DBF'
            if (isHan) {
                hasCjk = true
            } else if (ch.isLetter()) {
                return false
            }
        }
        return hasCjk
    }

    /**
     * Subtle optical size compensation for intrinsically tiny punctuation glyphs so every hint
     * reads at balanced visual weight at both standard and compact keyboard heights.
     */
    fun hintOpticalScale(label: String): Float = when (label) {
        "‘’", "“”" -> 1.24f
        "*" -> 1.22f
        "'" -> 1.16f
        "\"", "_" -> 1.14f
        "……" -> 1.08f
        "、", "。", "，", "；", "：", "！", "？" -> 1.06f
        else -> 1.0f
    }

    const val MIN_CURLY_QUOTE_INK_GAP_EM = 0.20f
    const val MAX_CURLY_QUOTE_EXTRA_SPACING_EM = 0.24f

    fun isPairedCurlyQuote(label: String): Boolean = label == "‘’" || label == "“”"

    /**
     * Computes adaptive `Paint.letterSpacing` (in em) for paired curly quotation marks from the
     * active font's measured ink edges and advances, so opening/closing glyphs stay visibly
     * separated on tight Latin fonts without over-spacing CJK/OEM fonts that already include
     * generous side bearings.
     *
     * Accounts for font kerning via `closeOrigin = pairAdvance - closeAdvance`. Returns `0f` for
     * non-quote labels, fonts that already meet [MIN_CURLY_QUOTE_INK_GAP_EM], or invalid inputs.
     */
    fun computePairedQuoteLetterSpacingEm(
        label: String,
        textSizePx: Float,
        pairAdvancePx: Float,
        openRightPx: Float,
        closeAdvancePx: Float,
        closeLeftPx: Float
    ): Float {
        if (!isPairedCurlyQuote(label) || textSizePx <= 0f || pairAdvancePx <= 0f) {
            return 0f
        }
        val closeOriginPx = pairAdvancePx - closeAdvancePx
        val inkGapEm = ((closeOriginPx + closeLeftPx) - openRightPx) / textSizePx
        return (MIN_CURLY_QUOTE_INK_GAP_EM - inkGapEm)
            .coerceIn(0f, MAX_CURLY_QUOTE_EXTRA_SPACING_EM)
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
     * Computes the baseline `y` coordinate from a cached normalized ink midpoint (in em,
     * negative above baseline), keeping underscore (`_`) anchored cleanly below mid-height symbols.
     */
    fun computeBaselineYFromNormalizedInkMid(
        targetCenterY: Float,
        inkMidYEm: Float,
        isUnderscore: Boolean,
        textSizePx: Float
    ): Float {
        val inkMidPx = inkMidYEm * textSizePx
        if (isUnderscore) {
            return (targetCenterY + textSizePx * 0.24f) - inkMidPx
        }
        return targetCenterY - inkMidPx
    }

    /**
     * Computes a shared flat baseline `y` coordinate using a cached reference glyph midpoint
     * (e.g. `"H"` for Latin/mixed rows, `"国"` for CJK-only labels) so rows never bounce up and
     * down per descender/ascender while remaining immune to asymmetric font `ascent`/`descent`.
     */
    fun computeReferenceBaselineY(
        targetCenterY: Float,
        refMidYEm: Float?,
        textSizePx: Float,
        fontAscent: Float,
        fontDescent: Float
    ): Float {
        if (refMidYEm == null || textSizePx <= 0f) {
            return targetCenterY - (fontAscent + fontDescent) * 0.5f
        }
        return targetCenterY - refMidYEm * textSizePx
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
