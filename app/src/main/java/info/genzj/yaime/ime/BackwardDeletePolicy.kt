package info.genzj.yaime.ime

import android.icu.text.BreakIterator

/**
 * Computes the UTF-16 `Char` length of the trailing extended grapheme cluster before the cursor
 * using Android's platform ICU [BreakIterator] (API 24+, updated via Android Mainline alongside
 * system emoji fonts on API 29+).
 */
object BackwardDeletePolicy {

    const val MAX_LOOKBACK = 64

    private val icuCharacterIterator = ThreadLocal.withInitial {
        BreakIterator.getCharacterInstance()
    }

    fun computeDeleteLengthBeforeCursor(textBeforeCursor: CharSequence?): Int {
        return computeDeleteLengthBeforeCursor(textBeforeCursor) { text ->
            val iterator = icuCharacterIterator.get() ?: BreakIterator.getCharacterInstance()
            try {
                iterator.setText(text)
                iterator.preceding(text.length)
            } finally {
                // Do not retain user-typed text inside the ThreadLocal iterator
                iterator.setText("")
            }
        }
    }

    internal fun computeDeleteLengthBeforeCursor(
        textBeforeCursor: CharSequence?,
        precedingBoundaryProvider: (String) -> Int
    ): Int {
        if (textBeforeCursor.isNullOrEmpty()) return 0
        val text = textBeforeCursor.toString()
        val end = text.length
        val prevBoundary = precedingBoundaryProvider(text)
        if (prevBoundary < 0 || prevBoundary >= end) {
            val cp = Character.codePointBefore(text, end)
            return Character.charCount(cp)
        }
        return end - prevBoundary
    }

    fun deleteLastCluster(text: String): String {
        if (text.isEmpty()) return text
        val deleteLen = computeDeleteLengthBeforeCursor(text).coerceIn(1, text.length)
        return text.substring(0, text.length - deleteLen)
    }

    internal fun deleteLastCluster(
        text: String,
        precedingBoundaryProvider: (String) -> Int
    ): String {
        if (text.isEmpty()) return text
        val deleteLen = computeDeleteLengthBeforeCursor(text, precedingBoundaryProvider)
            .coerceIn(1, text.length)
        return text.substring(0, text.length - deleteLen)
    }
}
