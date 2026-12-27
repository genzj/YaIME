package info.genzj.yaime.ime

import info.genzj.yaime.keyboard.model.InputMode

/**
 * Pure-Kotlin spacing policy for English auto-inserted trailing spaces and punctuation retraction
 * (Issue #26).
 */
object EnglishPunctuationSpacingPolicy {

    /**
     * Halfwidth/domain punctuation tokens that retract a preceding IME-inserted English
     * auto-space, append a new trailing auto-space, and re-arm retraction
     * (e.g. "Hey " + "." -> "Hey. " -> "." -> "Hey.. ").
     *
     * Intentionally excludes (keeps preceding space):
     * - Opening brackets and paired insertions: "(", "[", "{", "<", "（", "【", "《", CommitPair(...)
     * - Quotes and borderline symbols per review: "'", "\"", "‘", "’", "“", "”", "%", "-", "—"
     * - Fullwidth CJK punctuation (per PR #34 review)
     * - Other symbols: "@", "#", "$", "^", "&", "*", "+", "=", "_", "/", "\\", "~", "|"
     */
    private val RETRACT_TOKENS: Set<String> = setOf(
        ",", ".", "?", "!", ":", ";", "…", ")", "]", "}", ">",
        ".com"
    )

    fun shouldAppendAutoSpace(
        committedText: String,
        currentMode: InputMode,
        directCommitEnglish: Boolean,
        isEmojiSearchActive: Boolean
    ): Boolean {
        if (isEmojiSearchActive || directCommitEnglish || currentMode != InputMode.ENGLISH) {
            return false
        }
        return committedText.lastOrNull()?.isLetter() == true
    }

    fun shouldRetractAutoSpaceBefore(text: String): Boolean {
        return text in RETRACT_TOKENS
    }
}

/**
 * Pure-Kotlin state machine tracking whether the editor cursor currently sits immediately after an
 * IME-inserted English auto-space so attaching punctuation can retract only auto-inserted spaces
 * (never manual Space taps or spaces before cursor jumps).
 */
class AutoSpaceTracker {

    var isArmed: Boolean = false
        private set

    private var awaitingCommitEcho: Boolean = false
    private var expectedCursor: Int? = null
    private var armedCursor: Int? = null

    private var lastSelStart: Int = -1
    private var lastSelEnd: Int = -1
    private var lastCandidatesStart: Int = -1
    private var lastCandidatesEnd: Int = -1

    /**
     * Records that YaIME is about to commit [committedText] ending with an auto-inserted space.
     * Call immediately before `InputConnection.commitText(committedText, 1)`.
     */
    fun onAutoSpaceCommitted(committedText: String) {
        if (committedText.isEmpty() || !committedText.endsWith(' ')) {
            reset()
            return
        }
        val anchor = when {
            lastCandidatesStart >= 0 -> lastCandidatesStart
            lastSelStart >= 0 && lastSelEnd >= 0 -> minOf(lastSelStart, lastSelEnd)
            else -> null
        }
        isArmed = true
        awaitingCommitEcho = true
        expectedCursor = anchor?.let { it + committedText.length }
        armedCursor = null
        // commitText replaces and terminates any active composing span.
        lastCandidatesStart = -1
        lastCandidatesEnd = -1
    }

    /** Disarms the pending auto-space while retaining the latest known editor selection. */
    fun reset() {
        isArmed = false
        awaitingCommitEcho = false
        expectedCursor = null
        armedCursor = null
    }

    /** Disarms and clears cached selection metadata when an input session starts/finishes. */
    fun onSessionBoundary() {
        reset()
        lastSelStart = -1
        lastSelEnd = -1
        lastCandidatesStart = -1
        lastCandidatesEnd = -1
    }

    /**
     * Re-arms the tracker after deleting [deletedChars] (the previous auto-space) and committing
     * [committedText] ending with a newly auto-inserted space (e.g. `". "`).
     * Call immediately before/during the `InputConnection` batch edit.
     */
    fun onRetractAndAutoSpaceCommitted(committedText: String, deletedChars: Int = 1) {
        if (committedText.isEmpty() || !committedText.endsWith(' ')) {
            reset()
            return
        }
        val baseCursor = when {
            awaitingCommitEcho && expectedCursor != null -> expectedCursor
            armedCursor != null -> armedCursor
            lastCandidatesStart >= 0 -> lastCandidatesEnd.takeIf { it >= 0 }
            lastSelStart >= 0 && lastSelEnd >= 0 -> minOf(lastSelStart, lastSelEnd)
            else -> null
        }
        isArmed = true
        awaitingCommitEcho = true
        expectedCursor = baseCursor?.let { (it - deletedChars).coerceAtLeast(0) + committedText.length }
        armedCursor = null
        lastCandidatesStart = -1
        lastCandidatesEnd = -1
    }

    /**
     * Consumes the armed flag if [text] should retract a preceding auto-space.
     * Always disarms regardless of whether retraction occurred.
     */
    fun consumeForDirectCommit(text: String): Boolean {
        val shouldRetract = isArmed && EnglishPunctuationSpacingPolicy.shouldRetractAutoSpaceBefore(text)
        reset()
        return shouldRetract
    }

    /** Updates cursor tracking from `InputMethodService.onUpdateSelection(...)`. */
    fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int
    ) {
        val hasCandidatesSpan = candidatesStart >= 0 || candidatesEnd >= 0
        if (isArmed && awaitingCommitEcho && hasCandidatesSpan) {
            // Ignore delayed pre-commit composing echoes completely.
            return
        }

        lastSelStart = newSelStart
        lastSelEnd = newSelEnd
        lastCandidatesStart = candidatesStart
        lastCandidatesEnd = candidatesEnd

        if (!isArmed) return

        // Non-collapsed selection always invalidates auto-space retraction.
        if (newSelStart != newSelEnd) {
            reset()
            return
        }

        if (hasCandidatesSpan) {
            reset()
            return
        }

        if (awaitingCommitEcho) {
            val expected = expectedCursor
            if (expected == null || newSelStart == expected) {
                awaitingCommitEcho = false
                armedCursor = newSelStart
            } else {
                reset()
            }
            return
        }

        if (armedCursor != null && newSelStart != armedCursor) {
            reset()
        }
    }
}
