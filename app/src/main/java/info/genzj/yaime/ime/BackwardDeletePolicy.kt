package info.genzj.yaime.ime

/**
 * Computes the exact UTF-16 `Char` count to delete for a single Backspace press so surrogate-pair
 * emojis (e.g. `🤣`), variation selectors (`❤️`), skin-tone modifiers (`👍🏽`), keycaps (`1️⃣`),
 * regional-indicator flags (`🇨🇳`), tag sequences (`🏴󠁧󠁢󠁥󠁮󠁧󠁿`), combining marks (`é`), and
 * multi-part ZWJ sequences (`👨‍👩‍👧‍👦`, `🏃🏽‍♀️`) are deleted atomically in one press.
 */
object BackwardDeletePolicy {

    const val MAX_LOOKBACK = 64

    private const val ZWJ = 0x200D
    private const val VARIATION_SELECTOR_TEXT = 0xFE0E
    private const val VARIATION_SELECTOR_EMOJI = 0xFE0F
    private const val COMBINING_ENCLOSING_KEYCAP = 0x20E3
    private const val CANCEL_TAG = 0xE007F
    private const val TAG_SPEC_START = 0xE0020
    private const val TAG_SPEC_END = 0xE007E
    private const val RI_START = 0x1F1E6
    private const val RI_END = 0x1F1FF
    private const val SKIN_TONE_START = 0x1F3FB
    private const val SKIN_TONE_END = 0x1F3FF
    private const val VS_SUPPLEMENT_START = 0xE0100
    private const val VS_SUPPLEMENT_END = 0xE01EF

    fun computeDeleteLengthBeforeCursor(textBeforeCursor: CharSequence?): Int {
        if (textBeforeCursor.isNullOrEmpty()) return 0
        val end = textBeforeCursor.length

        // 1. CRLF pair
        if (end >= 2 && textBeforeCursor[end - 1] == '\n' && textBeforeCursor[end - 2] == '\r') {
            return 2
        }

        val lastCp = Character.codePointBefore(textBeforeCursor, end)
        val lastLen = Character.charCount(lastCp)

        // 2. Regional Indicator flags (e.g. 🇨🇳, 🇺🇸🇨🇳): pair left-to-right per UAX #29 GB12/GB13
        if (isRegionalIndicator(lastCp)) {
            var pos = end
            var riCount = 0
            while (pos > 0) {
                val cp = Character.codePointBefore(textBeforeCursor, pos)
                if (!isRegionalIndicator(cp)) break
                riCount++
                pos -= Character.charCount(cp)
            }
            return if (riCount >= 2 && riCount % 2 == 0) {
                // Delete the trailing pair of regional indicators
                val prevEnd = end - lastLen
                val prevCp = Character.codePointBefore(textBeforeCursor, prevEnd)
                lastLen + Character.charCount(prevCp)
            } else {
                lastLen
            }
        }

        // 3. Emoji Tag Sequences (e.g. 🏴󠁧󠁢󠁥󠁮󠁧󠁿 = U+1F3F4 + tag specs + U+E007F)
        if (lastCp == CANCEL_TAG) {
            var pos = end - lastLen
            var consumedTagSpec = false
            while (pos > 0) {
                val cp = Character.codePointBefore(textBeforeCursor, pos)
                if (cp in TAG_SPEC_START..TAG_SPEC_END) {
                    consumedTagSpec = true
                    pos -= Character.charCount(cp)
                } else {
                    break
                }
            }
            if (consumedTagSpec && pos > 0) {
                val baseCp = Character.codePointBefore(textBeforeCursor, pos)
                if (baseCp != '\n'.code && baseCp != '\r'.code) {
                    pos -= Character.charCount(baseCp)
                }
            }
            return end - pos
        }

        // 4. General grapheme / emoji cluster (combining marks, VS, keycaps, skin tones, ZWJ chains)
        var pos = consumeSingleClusterAtomBackward(textBeforeCursor, end)
        while (pos > 0) {
            val prevCp = Character.codePointBefore(textBeforeCursor, pos)
            if (prevCp != ZWJ) break
            val beforeZwj = pos - Character.charCount(prevCp)
            if (beforeZwj <= 0) break
            val charBeforeZwj = Character.codePointBefore(textBeforeCursor, beforeZwj)
            if (charBeforeZwj == '\n'.code || charBeforeZwj == '\r'.code) break
            pos = consumeSingleClusterAtomBackward(textBeforeCursor, beforeZwj)
        }
        return (end - pos).coerceAtLeast(1)
    }

    private fun consumeSingleClusterAtomBackward(text: CharSequence, fromIndex: Int): Int {
        var pos = fromIndex
        var consumedAny = false
        var sawSkinToneOnly = false

        // Consume trailing modifiers / extenders (variation selectors, keycap, skin tones, combining marks)
        while (pos > 0) {
            val cp = Character.codePointBefore(text, pos)
            when {
                isVariationSelector(cp) || cp == COMBINING_ENCLOSING_KEYCAP || isCombiningMark(cp) -> {
                    pos -= Character.charCount(cp)
                    consumedAny = true
                    sawSkinToneOnly = false
                }
                isSkinToneModifier(cp) -> {
                    pos -= Character.charCount(cp)
                    sawSkinToneOnly = !consumedAny
                    consumedAny = true
                }
                else -> break
            }
        }

        if (pos <= 0) return 0

        val baseCp = Character.codePointBefore(text, pos)
        if (consumedAny) {
            // Standalone skin-tone modifier after ASCII/whitespace (e.g. "a 🏽") should not eat the space
            if (sawSkinToneOnly && !isEmojiBaseCandidate(baseCp)) {
                return pos
            }
            // Do not join trailing extenders across line breaks
            if (baseCp == '\n'.code || baseCp == '\r'.code) {
                return pos
            }
        }
        return pos - Character.charCount(baseCp)
    }

    private fun isRegionalIndicator(cp: Int): Boolean = cp in RI_START..RI_END

    private fun isSkinToneModifier(cp: Int): Boolean = cp in SKIN_TONE_START..SKIN_TONE_END

    private fun isVariationSelector(cp: Int): Boolean =
        cp == VARIATION_SELECTOR_TEXT ||
            cp == VARIATION_SELECTOR_EMOJI ||
            cp in VS_SUPPLEMENT_START..VS_SUPPLEMENT_END

    private fun isCombiningMark(cp: Int): Boolean {
        val type = Character.getType(cp)
        return type == Character.NON_SPACING_MARK.toInt() ||
            type == Character.COMBINING_SPACING_MARK.toInt() ||
            type == Character.ENCLOSING_MARK.toInt()
    }

    private fun isEmojiBaseCandidate(cp: Int): Boolean = cp >= 0x2600
}
