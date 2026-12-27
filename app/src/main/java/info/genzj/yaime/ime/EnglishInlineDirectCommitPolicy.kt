package info.genzj.yaime.ime

/**
 * Pure-Kotlin inline context detector for Gboard-style direct commit inside URL, email,
 * path, and similar literal tokens during English 26-key typing (Issue #28).
 *
 * Stateless: inspects the contiguous non-whitespace token immediately before the cursor so
 * cursor jumps and backspaces automatically resynchronize without extra mode flags.
 */
object EnglishInlineDirectCommitPolicy {

    const val MAX_LOOKBACK = 64

    /**
     * Trigger characters that mark an in-progress URL/email/path/code token.
     * Intentionally excludes:
     * - Hyphen '-' (per Issue #28 decision: keep English hyphenated word prediction)
     * - Apostrophes '\'' / '’' (contractions like "don't", "it's")
     * - Opening brackets/quotes '(', '[', '{', '<', '"', '“', '‘'
     * - Clause/sentence punctuation ',', '!', ';'
     */
    private val TRIGGER_CHARS: Set<Char> = setOf(
        '.', '/', ':', '@', '?', '=', '&', '_', '#', '%', '~', '\\', '+'
    )

    fun isInsideLiteralToken(textBeforeCursor: CharSequence?): Boolean {
        if (textBeforeCursor.isNullOrEmpty()) return false
        var i = textBeforeCursor.length - 1
        while (i >= 0) {
            val ch = textBeforeCursor[i]
            if (ch.isWhitespace()) {
                return false
            }
            if (ch in TRIGGER_CHARS) {
                return true
            }
            i--
        }
        return false
    }
}
