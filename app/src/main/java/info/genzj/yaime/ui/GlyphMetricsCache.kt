package info.genzj.yaime.ui

import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import java.util.concurrent.ConcurrentHashMap

/**
 * Process-wide cache of font-normalized glyph optical metrics (in em units).
 *
 * All `Paint.getTextBounds` / `measureText` work runs once per `(typeface, label)` at a large
 * linear reference size ([REF_TEXT_SIZE_PX]) so rounding error stays negligible (`< 0.005em`)
 * and `onDraw` performs zero repeated bounds queries. Changing the OS font restarts the IME
 * process, naturally invalidating this cache.
 */
object GlyphMetricsCache {

    private const val REF_TEXT_SIZE_PX = 200f
    private const val REF_LATIN_GLYPH = "H"
    private const val REF_CJK_GLYPH = "国"

    data class LabelMetrics(
        /** Offset to add to `targetCenterX` (in em) so `Align.CENTER` lands the glyph ink center on target. */
        val opticalCenterOffsetXEm: Float,
        /** Glyph ink vertical midpoint `(boundsTop + boundsBottom) * 0.5f` relative to baseline (in em). */
        val inkMidYEm: Float,
        val hasValidBounds: Boolean,
        /** Adaptive `Paint.letterSpacing` (in em) for paired curly quotation marks; `0f` otherwise. */
        val letterSpacingEm: Float
    )

    private class TypefaceMetrics(val typeface: Typeface) {
        val labels = ConcurrentHashMap<String, LabelMetrics>()
        @Volatile var latinRefMidYEm: Float? = null
        @Volatile var cjkRefMidYEm: Float? = null
    }

    private val byTypeface = ConcurrentHashMap<Typeface, TypefaceMetrics>()
    private val measurePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        isLinearText = true
        isSubpixelText = true
        textSize = REF_TEXT_SIZE_PX
    }
    private val boundsRect = Rect()

    private fun bucket(typeface: Typeface?): TypefaceMetrics {
        val key = typeface ?: Typeface.DEFAULT
        return byTypeface.getOrPut(key) { TypefaceMetrics(key) }
    }

    fun getLabelMetrics(typeface: Typeface?, label: String): LabelMetrics {
        val b = bucket(typeface)
        b.labels[label]?.let { return it }
        return synchronized(this) {
            b.labels[label]?.let { return@synchronized it }
            measurePaint.typeface = b.typeface
            measurePaint.textSize = REF_TEXT_SIZE_PX
            measurePaint.letterSpacing = 0f

            val letterSpacingEm = if (KeyLabelTypography.isPairedCurlyQuote(label)) {
                val pairAdvance = measurePaint.measureText(label, 0, label.length)
                measurePaint.getTextBounds(label, 0, 1, boundsRect)
                val openRight = boundsRect.right.toFloat()
                val closeAdvance = measurePaint.measureText(label, 1, 2)
                measurePaint.getTextBounds(label, 1, 2, boundsRect)
                val closeLeft = boundsRect.left.toFloat()
                KeyLabelTypography.computePairedQuoteLetterSpacingEm(
                    label = label,
                    textSizePx = REF_TEXT_SIZE_PX,
                    pairAdvancePx = pairAdvance,
                    openRightPx = openRight,
                    closeAdvancePx = closeAdvance,
                    closeLeftPx = closeLeft
                )
            } else {
                0f
            }

            // Re-measure with final adaptive letterSpacing so horizontal optical centering stays exact.
            measurePaint.letterSpacing = letterSpacingEm
            val finalAdvance = measurePaint.measureText(label)
            measurePaint.getTextBounds(label, 0, label.length, boundsRect)
            measurePaint.letterSpacing = 0f

            val hasBounds = boundsRect.bottom > boundsRect.top && boundsRect.right > boundsRect.left
            val offsetXEm = if (hasBounds && finalAdvance > 0f) {
                KeyLabelTypography.computeOpticalCenterX(
                    targetCenterX = 0f,
                    advanceWidth = finalAdvance,
                    boundsLeft = boundsRect.left.toFloat(),
                    boundsRight = boundsRect.right.toFloat()
                ) / REF_TEXT_SIZE_PX
            } else {
                0f
            }
            val inkMidYEm = if (hasBounds) {
                ((boundsRect.top + boundsRect.bottom) * 0.5f) / REF_TEXT_SIZE_PX
            } else {
                0f
            }

            LabelMetrics(
                opticalCenterOffsetXEm = offsetXEm,
                inkMidYEm = inkMidYEm,
                hasValidBounds = hasBounds,
                letterSpacingEm = letterSpacingEm
            ).also { b.labels[label] = it }
        }
    }

    /**
     * Returns the normalized ink vertical midpoint (in em, negative above baseline) of a fixed
     * reference glyph (`"国"` for CJK-only labels, `"H"` for Latin/mixed labels) so every key in
     * a row shares a flat, font-independent baseline without per-glyph vertical bouncing.
     */
    fun getReferenceMidYEm(typeface: Typeface?, useCjkReference: Boolean): Float? {
        val b = bucket(typeface)
        val cached = if (useCjkReference) b.cjkRefMidYEm else b.latinRefMidYEm
        if (cached != null) return cached
        return synchronized(this) {
            val rechecked = if (useCjkReference) b.cjkRefMidYEm else b.latinRefMidYEm
            if (rechecked != null) return@synchronized rechecked
            measurePaint.typeface = b.typeface
            measurePaint.textSize = REF_TEXT_SIZE_PX
            measurePaint.letterSpacing = 0f
            val refGlyph = if (useCjkReference) REF_CJK_GLYPH else REF_LATIN_GLYPH
            measurePaint.getTextBounds(refGlyph, 0, refGlyph.length, boundsRect)
            if (boundsRect.bottom <= boundsRect.top) return@synchronized null
            val midYEm = ((boundsRect.top + boundsRect.bottom) * 0.5f) / REF_TEXT_SIZE_PX
            if (useCjkReference) {
                b.cjkRefMidYEm = midYEm
            } else {
                b.latinRefMidYEm = midYEm
            }
            midYEm
        }
    }

    fun computeReferenceBaselineY(paint: Paint, label: String, targetCenterY: Float): Float {
        if (KeyLabelTypography.isEmojiText(label)) {
            return targetCenterY - (paint.descent() + paint.ascent()) * 0.5f
        }
        val useCjk = KeyLabelTypography.isCjkOnlyText(label)
        val refMidYEm = getReferenceMidYEm(paint.typeface, useCjk)
        return KeyLabelTypography.computeReferenceBaselineY(
            targetCenterY = targetCenterY,
            refMidYEm = refMidYEm,
            textSizePx = paint.textSize,
            fontAscent = paint.ascent(),
            fontDescent = paint.descent()
        )
    }
}
