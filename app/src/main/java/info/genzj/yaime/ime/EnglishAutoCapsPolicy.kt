package info.genzj.yaime.ime

import info.genzj.yaime.keyboard.model.InputMode
import info.genzj.yaime.keyboard.model.ShiftState

/**
 * Pure-Kotlin sentence-start auto-capitalization policy for English input (Issue #29).
 *
 * Uses editor text before the cursor directly so auto-capitalization works consistently even in
 * plain `TYPE_CLASS_TEXT` fields that omit `TYPE_TEXT_FLAG_CAP_SENTENCES` (while still excluding
 * password, URI/email, numeric, and emoji-search fields).
 */
object EnglishAutoCapsPolicy {

    const val MAX_LOOKBACK = 64

    private val SENTENCE_ENDERS: Set<Char> = setOf('.', '!', '?', '。', '！', '？')
    private val CLOSING_WRAPPERS: Set<Char> = setOf('"', '\'', '”', '’', ')', ']', '}')

    fun isSentenceStart(textBeforeCursor: CharSequence?): Boolean {
        if (textBeforeCursor == null) return false
        if (textBeforeCursor.isEmpty()) return true

        var i = textBeforeCursor.length - 1
        var trailingSpaces = 0
        while (i >= 0 && textBeforeCursor[i].isWhitespace()) {
            val ch = textBeforeCursor[i]
            if (ch == '\n' || ch == '\r') {
                return true
            }
            trailingSpaces++
            i--
        }

        if (i < 0) {
            return textBeforeCursor.length < MAX_LOOKBACK
        }

        if (trailingSpaces == 0) {
            return false
        }

        while (i >= 0 && textBeforeCursor[i] in CLOSING_WRAPPERS) {
            i--
        }
        if (i < 0) return false

        return textBeforeCursor[i] in SENTENCE_ENDERS
    }

    fun shouldAutoCapitalize(
        enabled: Boolean,
        currentMode: InputMode,
        directCommitEnglish: Boolean,
        isEmojiSearchActive: Boolean,
        isComposing: Boolean,
        shiftState: ShiftState,
        textBeforeCursor: CharSequence?,
        isUriEditor: Boolean = false
    ): Boolean {
        if (!enabled ||
            currentMode != InputMode.ENGLISH ||
            directCommitEnglish ||
            isUriEditor ||
            isEmojiSearchActive ||
            isComposing ||
            shiftState == ShiftState.CAPS_LOCK
        ) {
            return false
        }
        return isSentenceStart(textBeforeCursor)
    }
}
