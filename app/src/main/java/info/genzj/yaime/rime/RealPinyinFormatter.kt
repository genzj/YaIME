package info.genzj.yaime.rime

/**
 * Formats the real Mandarin pinyin hint shown in the composing bar for Baidu Luanxu 17 Pinyin.
 *
 * Strategy:
 * - When Rime provides a candidate with a real-pinyin `comment` (populated via `spelling_hints`),
 *   we show that decoded real pinyin (e.g., `zhong guo`, `lü`, `ai`).
 * - When the user is mid-syllable (an odd trailing key with no completed syllable yet),
 *   we show the initial code-mapping hint for that key (e.g., `h` -> `h/p`, `q` -> `q/~`, `z` -> `zh`).
 */
object RealPinyinFormatter {

    private val INITIAL_HINTS: Map<Char, String> = mapOf(
        'h' to "h/p",
        's' to "sh",
        'z' to "zh",
        'b' to "b",
        'x' to "x",
        'm' to "m/s",
        'l' to "l",
        'd' to "d",
        'y' to "y",
        'w' to "w/z",
        'j' to "j/k",
        'n' to "n/r",
        'c' to "ch",
        'q' to "q/~",
        'g' to "g",
        'f' to "c/f",
        't' to "t"
    )

    fun format(schema: RimeSchema, snapshot: RimeContextSnapshot): String {
        if (!snapshot.isComposing) return ""
        return when (schema) {
            RimeSchema.LUANXU_17 -> formatLuanxu17(snapshot)
            RimeSchema.ENGLISH_T9 -> formatEnglishT9(snapshot)
            RimeSchema.ENGLISH_QWERTY -> snapshot.preedit.ifEmpty { snapshot.rawInput }
        }
    }

    private fun formatLuanxu17(snapshot: RimeContextSnapshot): String {
        val raw = snapshot.rawInput.trim()
        val highlighted = snapshot.candidates.getOrNull(snapshot.highlightedIndex)
            ?: snapshot.candidates.firstOrNull()

        val rawComment = highlighted?.comment?.trim().orEmpty()
            .removePrefix("［").removeSuffix("］")
            .trim()

        if (raw.isEmpty()) {
            return rawComment.ifEmpty { snapshot.preedit }
        }

        // Single unmatched key (e.g., user just tapped 'h' or 'z' or 'q')
        if (raw.length == 1) {
            val hint = INITIAL_HINTS[raw[0].lowercaseChar()]
            return if (hint != null) hint else raw
        }

        // If Rime decoded real pinyin comment for the highlighted candidate
        if (rawComment.isNotEmpty()) {
            val cleanRawLetters = raw.filter { it.isLetter() }
            val commentSyllables = rawComment.split(Regex("\\s+")).filter { it.isNotEmpty() }
            // Check if there is a trailing unmatched single key (odd length where comment covers floor(len/2) syllables)
            val isTrailingSingleKey = cleanRawLetters.length % 2 == 1 &&
                commentSyllables.size * 2 == cleanRawLetters.length - 1
            if (isTrailingSingleKey) {
                val trailingHint = INITIAL_HINTS[cleanRawLetters.last().lowercaseChar()]
                if (trailingHint != null) {
                    return "$rawComment $trailingHint"
                }
            }
            return rawComment
        }

        // Fallback: split raw input into 2-char syllable hints when no comment exists
        return snapshot.preedit.ifEmpty { raw }
    }

    private fun formatEnglishT9(snapshot: RimeContextSnapshot): String {
        val topWord = snapshot.candidates.getOrNull(snapshot.highlightedIndex)?.text
            ?: snapshot.candidates.firstOrNull()?.text
        return if (!topWord.isNullOrEmpty() && snapshot.rawInput.isNotEmpty()) {
            "$topWord (${snapshot.rawInput})"
        } else {
            snapshot.rawInput
        }
    }

    fun initialHintFor(code: Char): String? = INITIAL_HINTS[code.lowercaseChar()]
}
