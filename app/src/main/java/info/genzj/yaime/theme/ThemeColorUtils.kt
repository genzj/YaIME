package info.genzj.yaime.theme

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Pure-Kotlin ARGB color utilities (zero Android runtime dependency so themes and contrast
 * invariants can be verified in fast JVM unit tests).
 */
object ThemeColorUtils {

    fun alpha(color: Int): Int = (color ushr 24) and 0xFF
    fun red(color: Int): Int = (color ushr 16) and 0xFF
    fun green(color: Int): Int = (color ushr 8) and 0xFF
    fun blue(color: Int): Int = color and 0xFF

    fun argb(alpha: Int, red: Int, green: Int, blue: Int): Int {
        return ((alpha and 0xFF) shl 24) or
            ((red and 0xFF) shl 16) or
            ((green and 0xFF) shl 8) or
            (blue and 0xFF)
    }

    fun withAlpha(color: Int, alpha: Int): Int {
        return ((alpha.coerceIn(0, 255)) shl 24) or (color and 0x00FFFFFF)
    }

    fun blend(from: Int, to: Int, ratio: Float): Int {
        val t = ratio.coerceIn(0f, 1f)
        val inv = 1f - t
        val a = (alpha(from) * inv + alpha(to) * t).toInt()
        val r = (red(from) * inv + red(to) * t).toInt()
        val g = (green(from) * inv + green(to) * t).toInt()
        val b = (blue(from) * inv + blue(to) * t).toInt()
        return argb(a, r, g, b)
    }

    /**
     * Composites a possibly translucent foreground over an opaque background.
     */
    fun compositeOver(foreground: Int, background: Int): Int {
        val fgA = alpha(foreground) / 255f
        if (fgA >= 1f) return foreground
        val inv = 1f - fgA
        val r = (red(foreground) * fgA + red(background) * inv).toInt()
        val g = (green(foreground) * fgA + green(background) * inv).toInt()
        val b = (blue(foreground) * fgA + blue(background) * inv).toInt()
        return argb(255, r, g, b)
    }

    /**
     * WCAG 2.1 relative luminance for an opaque sRGB color in [0.0, 1.0].
     */
    fun relativeLuminance(color: Int): Double {
        fun channel(c: Int): Double {
            val s = c / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(red(color)) +
            0.7152 * channel(green(color)) +
            0.0722 * channel(blue(color))
    }

    /**
     * WCAG 2.1 contrast ratio between [foreground] (composited over [background] if translucent)
     * and [background]. Returns a value in [1.0, 21.0].
     */
    fun contrastRatio(foreground: Int, background: Int): Double {
        val opaqueFg = compositeOver(foreground, background)
        val l1 = relativeLuminance(opaqueFg)
        val l2 = relativeLuminance(background)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }
}
