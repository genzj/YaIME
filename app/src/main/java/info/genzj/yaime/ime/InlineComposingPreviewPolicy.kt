package info.genzj.yaime.ime

import info.genzj.yaime.keyboard.model.InputMode
import info.genzj.yaime.keyboard.model.ShiftState
import info.genzj.yaime.rime.PinyinSelectorState
import info.genzj.yaime.rime.RimeSchema
import info.genzj.yaime.rime.RimeUiState

/**
 * Background RIME finalization instruction executed after a composing span is auto-committed
 * due to external cursor movement or focus change. Never writes back to InputConnection.
 */
data class AutoCommitPlan(
    val commitCandidateIndex: Int?,
    val commitToLearn: Boolean,
    val consumeSingleShift: Boolean
)

/**
 * Pure-Kotlin policy for Issue #27 (Route 2 + Option B + no T9 trailing space):
 * - Computes the inline composing preview written to the host InputConnection via setComposingText.
 * - Computes the matching background RIME finalization plan so userdb word frequencies stay accurate
 *   without ever writing back to an already-finalized or deactivated InputConnection.
 */
object InlineComposingPreviewPolicy {

    fun applyEnglishCasing(text: String, shiftState: ShiftState): String {
        if (text.isEmpty()) return text
        return when (shiftState) {
            ShiftState.LOWER -> text
            ShiftState.SHIFTED -> text.replaceFirstChar { it.uppercaseChar() }
            ShiftState.CAPS_LOCK -> text.uppercase()
        }
    }

    /**
     * Resolves the inline composing string to display inside the host editor's composing span.
     * Returns null when no host composing span should be written (idle or emoji search active).
     */
    fun resolveInlinePreview(
        state: RimeUiState,
        selector: PinyinSelectorState,
        currentMode: InputMode,
        isEnglishQwerty: Boolean,
        shiftState: ShiftState,
        isEmojiSearchActive: Boolean,
        isChineseCapsEnglish: Boolean = false
    ): String? {
        if (isEmojiSearchActive || !state.isComposing) return null

        if (isChineseCapsEnglish) {
            return state.rawInput.uppercase()
        }

        if (isEnglishQwerty) {
            return state.rawInput
        }

        if (currentMode == InputMode.ENGLISH) {
            val topCandidate = resolvePrimaryCandidateText(state)
            val base = topCandidate?.takeIf { it.isNotEmpty() }
                ?: state.commitPreview.ifEmpty { state.rawInput }
            return applyEnglishCasing(base, shiftState)
        }

        if (state.activeSchema.isChinese) {
            // Option B: whenever the candidate list is non-empty (including single/odd-key
            // prefix completions like 'd' -> "的" or 'wxd' -> "我的"), preview the top candidate
            // (with any already-confirmed partial prefix prepended).
            val topCandidate = if (selector.selectedPinyin != null) {
                selector.filteredCandidates.firstOrNull()?.candidate?.text
            } else {
                resolvePrimaryCandidateText(state)
            }
            if (!topCandidate.isNullOrEmpty()) {
                return selector.confirmedPrefix + topCandidate
            }
            return selector.confirmedPrefix.ifEmpty {
                state.commitPreview.ifEmpty { state.rawInput }
            }
        }

        return state.commitPreview.ifEmpty { state.realPinyinHint.ifEmpty { state.rawInput } }
    }

    /**
     * Resolves how RIME should finalize the active composition in the background after the host
     * editor has auto-committed the inline preview (via finishComposingText or focus loss).
     */
    fun resolveAutoCommitPlan(
        state: RimeUiState,
        selector: PinyinSelectorState,
        currentMode: InputMode,
        isEnglishQwerty: Boolean,
        shiftState: ShiftState,
        isEmojiSearchActive: Boolean,
        isChineseCapsEnglish: Boolean = false
    ): AutoCommitPlan? {
        if (isEmojiSearchActive || !state.isComposing) return null

        if (isEnglishQwerty || isChineseCapsEnglish) {
            return AutoCommitPlan(
                commitCandidateIndex = null,
                commitToLearn = false,
                consumeSingleShift = false
            )
        }

        if (currentMode == InputMode.ENGLISH) {
            val targetIdx = resolvePrimaryCandidateIndex(state)
            return AutoCommitPlan(
                commitCandidateIndex = targetIdx,
                commitToLearn = targetIdx != null,
                consumeSingleShift = shiftState == ShiftState.SHIFTED
            )
        }

        if (state.activeSchema.isChinese) {
            val targetIdx = if (selector.selectedPinyin != null) {
                selector.filteredCandidates.firstOrNull()?.originalIndex
            } else {
                resolvePrimaryCandidateIndex(state)
            }
            return AutoCommitPlan(
                commitCandidateIndex = targetIdx,
                commitToLearn = targetIdx != null,
                consumeSingleShift = false
            )
        }

        val targetIdx = resolvePrimaryCandidateIndex(state)
        return AutoCommitPlan(
            commitCandidateIndex = targetIdx,
            commitToLearn = targetIdx != null,
            consumeSingleShift = false
        )
    }

    private fun resolvePrimaryCandidateIndex(state: RimeUiState): Int? {
        if (state.candidates.isEmpty()) return null
        return if (state.highlightedIndex in state.candidates.indices) {
            state.highlightedIndex
        } else {
            0
        }
    }

    private fun resolvePrimaryCandidateText(state: RimeUiState): String? {
        val idx = resolvePrimaryCandidateIndex(state) ?: return null
        return state.candidates[idx].text
    }
}
