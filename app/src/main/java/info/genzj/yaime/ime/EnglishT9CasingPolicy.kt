package info.genzj.yaime.ime

import info.genzj.yaime.keyboard.model.ShiftState

data class T9ShiftTransition(
    val wordCasing: ShiftState,
    val consumeSingleShift: Boolean
)

/**
 * Pure-Kotlin word-level Shift/CapsLock casing rules for English T9 (Issue #37).
 *
 * Mixed-case mid-word single-shift (e.g. "NaMe") is intentionally out of scope:
 * - Typing the first letter key (`2`..`9`) while [ShiftState.SHIFTED] latches the word as
 *   capitalized (`SHIFTED`) and immediately extinguishes the Shift key back to `LOWER`.
 * - Backspacing inside a non-empty composition keeps `SHIFTED` latched and the Shift key off;
 *   deleting the last character resets word casing so auto-cap can re-arm at sentence start.
 * - Entering [ShiftState.CAPS_LOCK] (double-tap or long-press) upgrades the whole composing
 *   word and candidate labels to uppercase; exiting `CAPS_LOCK` reverts the word to `LOWER`.
 */
object EnglishT9CasingPolicy {

    fun onLetterKeyPressed(
        isComposing: Boolean,
        shiftState: ShiftState,
        wordCasing: ShiftState
    ): T9ShiftTransition {
        return when {
            shiftState == ShiftState.CAPS_LOCK -> T9ShiftTransition(
                wordCasing = ShiftState.CAPS_LOCK,
                consumeSingleShift = false
            )
            !isComposing && shiftState == ShiftState.SHIFTED -> T9ShiftTransition(
                wordCasing = ShiftState.SHIFTED,
                consumeSingleShift = true
            )
            !isComposing -> T9ShiftTransition(
                wordCasing = ShiftState.LOWER,
                consumeSingleShift = false
            )
            else -> T9ShiftTransition(
                wordCasing = wordCasing,
                consumeSingleShift = false
            )
        }
    }

    fun onShiftStateChanged(
        newShiftState: ShiftState,
        previousWordCasing: ShiftState,
        isComposing: Boolean
    ): ShiftState {
        if (!isComposing) return ShiftState.LOWER
        return when (newShiftState) {
            ShiftState.CAPS_LOCK -> ShiftState.CAPS_LOCK
            ShiftState.LOWER -> if (previousWordCasing == ShiftState.CAPS_LOCK) {
                ShiftState.LOWER
            } else {
                previousWordCasing
            }
            ShiftState.SHIFTED -> previousWordCasing
        }
    }

    fun resolveEffectiveCasing(
        shiftState: ShiftState,
        wordCasing: ShiftState
    ): ShiftState {
        return when {
            shiftState == ShiftState.CAPS_LOCK -> ShiftState.CAPS_LOCK
            shiftState == ShiftState.SHIFTED || wordCasing == ShiftState.SHIFTED -> ShiftState.SHIFTED
            else -> ShiftState.LOWER
        }
    }

    fun shouldUppercaseCandidates(
        isEnglishT9: Boolean,
        isEmojiSearchActive: Boolean,
        effectiveCasing: ShiftState
    ): Boolean {
        return isEnglishT9 && !isEmojiSearchActive && effectiveCasing == ShiftState.CAPS_LOCK
    }
}
