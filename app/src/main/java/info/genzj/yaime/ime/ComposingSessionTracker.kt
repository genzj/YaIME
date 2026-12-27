package info.genzj.yaime.ime

/**
 * Action returned by [ComposingSessionTracker.onUpdateSelection] to guide synchronous main-thread
 * handling of external cursor/selection changes.
 */
enum class SelectionUpdateAction {
    /** Normal IME typing echo, idle state, emoji search, or stale pre-composing callback. */
    IGNORE,

    /**
     * Host editor still holds the composing span while selection moved away from its end.
     * Call `ic.finishComposingText()` synchronously and finalize RIME in the background.
     */
    FINALIZE_WITH_FINISH_COMPOSING,

    /**
     * Host editor (e.g. WebView / Compose / app `setText("")`) already stripped the composing span
     * after it had been acknowledged. Reset UI and finalize RIME in the background without writing
     * to InputConnection.
     */
    FINALIZE_RIME_ONLY
}

/**
 * Generation snapshot captured before suspending on the RIME dispatcher so stale coroutines from
 * a prior editor focus or already-finalized composing session cannot write to InputConnection.
 */
data class ComposingSessionToken(
    val inputSessionId: Long,
    val composingGeneration: Long,
    val externalResetGeneration: Long
)

/**
 * Pure-Kotlin state machine tracking the active InputConnection composing span across
 * `onUpdateSelection`, `onStartInput`, `onFinishInput`, and `onFinishInputView`.
 */
class ComposingSessionTracker {

    var inputSessionId: Long = 0L
        private set

    var composingGeneration: Long = 0L
        private set

    var externalResetGeneration: Long = 0L
        private set

    var isComposingActive: Boolean = false
        private set

    var composingSpanAcknowledged: Boolean = false
        private set

    fun captureToken(): ComposingSessionToken = ComposingSessionToken(
        inputSessionId = inputSessionId,
        composingGeneration = composingGeneration,
        externalResetGeneration = externalResetGeneration
    )

    fun isSameInputSession(token: ComposingSessionToken): Boolean =
        token.inputSessionId == inputSessionId

    /**
     * True as long as neither editor focus nor an external cursor/focus reset occurred since
     * [token] was captured. Safe for rapid IME keystrokes immediately following Space/Enter.
     */
    fun isUninterruptedByExternalEvent(token: ComposingSessionToken): Boolean =
        token.inputSessionId == inputSessionId &&
            token.externalResetGeneration == externalResetGeneration

    fun isCurrentGeneration(token: ComposingSessionToken): Boolean =
        token.inputSessionId == inputSessionId &&
            token.composingGeneration == composingGeneration &&
            token.externalResetGeneration == externalResetGeneration

    /** Records that YaIME just wrote a non-empty composing span via `ic.setComposingText(text, 1)`. */
    fun onComposingWrittenByIme() {
        isComposingActive = true
    }

    /** Records that YaIME itself is committing or clearing the composing span. */
    fun onComposingClearedByIme() {
        if (isComposingActive || composingSpanAcknowledged) {
            isComposingActive = false
            composingSpanAcknowledged = false
            composingGeneration++
        }
    }

    /**
     * Classifies an `InputMethodService.onUpdateSelection(...)` callback.
     * Synchronously resets composing flags and advances [composingGeneration] and
     * [externalResetGeneration] whenever a `FINALIZE_*` action is returned so re-entrant callbacks
     * and in-flight pre-move coroutines are guaranteed to be ignored.
     */
    fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int,
        isEmojiSearchActive: Boolean
    ): SelectionUpdateAction {
        if (isEmojiSearchActive || !isComposingActive) {
            return SelectionUpdateAction.IGNORE
        }

        val hasCandidatesSpan = candidatesStart >= 0 && candidatesEnd >= 0
        if (hasCandidatesSpan) {
            // YaIME always passes newCursorPosition = 1 to setComposingText, placing cursor at candidatesEnd.
            if (newSelStart == candidatesEnd && newSelEnd == candidatesEnd) {
                composingSpanAcknowledged = true
                return SelectionUpdateAction.IGNORE
            }
            isComposingActive = false
            composingSpanAcknowledged = false
            composingGeneration++
            externalResetGeneration++
            return SelectionUpdateAction.FINALIZE_WITH_FINISH_COMPOSING
        }

        // candidatesStart == -1 && candidatesEnd == -1:
        // Only finalize if a composing span was previously acknowledged in this composing session;
        // otherwise this is a delayed pre-composing callback from before our first setComposingText.
        if (composingSpanAcknowledged) {
            isComposingActive = false
            composingSpanAcknowledged = false
            composingGeneration++
            externalResetGeneration++
            return SelectionUpdateAction.FINALIZE_RIME_ONLY
        }

        return SelectionUpdateAction.IGNORE
    }

    /** Called from `InputMethodService.onStartInput(attribute, restarting)`. */
    fun onStartInput(restarting: Boolean): Boolean {
        val hadActive = isComposingActive
        if (!restarting) {
            inputSessionId++
        }
        isComposingActive = false
        composingSpanAcknowledged = false
        composingGeneration++
        externalResetGeneration++
        return hadActive
    }

    /** Called from `InputMethodService.onFinishInput()`. */
    fun onFinishInput(): Boolean {
        val hadActive = isComposingActive
        inputSessionId++
        isComposingActive = false
        composingSpanAcknowledged = false
        composingGeneration++
        externalResetGeneration++
        return hadActive
    }

    /** Called from `InputMethodService.onFinishInputView(finishingInput)`. */
    fun onFinishInputView(): Boolean {
        val hadActive = isComposingActive
        inputSessionId++
        isComposingActive = false
        composingSpanAcknowledged = false
        composingGeneration++
        externalResetGeneration++
        return hadActive
    }
}
