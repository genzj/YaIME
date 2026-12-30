package info.genzj.yaime.rime

data class IndexedCandidate(
    val originalIndex: Int,
    val candidate: RimeCandidate
)

data class PinyinSelectorState(
    val pinyinOptions: List<String>,
    val selectedPinyin: String?,
    val filteredCandidates: List<IndexedCandidate>,
    val displayHint: String,
    val confirmedPrefix: String = "",
    val completedSyllables: List<String> = emptyList(),
    val trailingInitialHint: String? = null
) {
    /**
     * Syllables following the leading disambiguation syllable (e.g. ["shuo"] for "ting shuo"
     * when pills show ["ting", "teng"]). Empty for single-syllable inputs like "mw" ("se"/"me").
     */
    val remainingSyllablesAfterLeading: List<String>
        get() = if (completedSyllables.size > 1) completedSyllables.drop(1) else emptyList()

    /**
     * Human-readable composing string shown in the destination input box during Luanxu 17 input
     * (e.g. "ting shuo", "ting sh", "teng shuo", "听 shuo", "听 sh"). Never leaks raw codes like "sm".
     */
    val composingText: String
        get() = displayHint
}

/**
 * Extracts distinct leading real-pinyin syllables from RIME candidate comments for ambiguous
 * Luanxu 17 combinations (e.g. MS+WZ -> ["se", "me"], NR+NR -> ["ran", "nan"], HP+L -> ["hai", "pai"])
 * and filters candidates while preserving each candidate's original RIME index.
 */
object PinyinCandidateFilter {

    fun cleanComment(comment: String): String {
        return comment.trim().removePrefix("［").removeSuffix("］").trim()
    }

    fun leadingSyllable(comment: String): String {
        val clean = cleanComment(comment)
        if (clean.isEmpty()) return ""
        return clean.substringBefore(' ').trim()
    }

    /**
     * Preserves the user's explicit leading-syllable disambiguation choice (e.g. "teng" for "ty")
     * across Backspace or subsequent keystrokes as long as the confirmed prefix and leading 2-key
     * pair remain unchanged (e.g. `tysm` -> BS -> `tys` -> BS -> `ty`, or `tys` -> type `y` -> `tysy`).
     * Clears the choice once the leading pair is modified/deleted or the confirmed prefix changes.
     */
    fun retainSelectionAcrossEdit(
        previousState: RimeUiState,
        newState: RimeUiState,
        currentFilter: String?
    ): String? {
        if (currentFilter == null) return null
        if (!newState.isComposing || newState.activeSchema != RimeSchema.LUANXU_17) return null
        if (previousState.activeSchema != RimeSchema.LUANXU_17) return null

        val (prevPrefix, prevActive) = RealPinyinFormatter.splitPreedit(previousState.preedit, previousState.rawInput)
        val (newPrefix, newActive) = RealPinyinFormatter.splitPreedit(newState.preedit, newState.rawInput)
        if (prevPrefix != newPrefix) return null
        if (prevActive.length < 2 || newActive.length < 2) return null
        if (!prevActive.substring(0, 2).equals(newActive.substring(0, 2), ignoreCase = true)) return null

        return currentFilter
    }

    fun compute(state: RimeUiState, selectedPinyin: String?): PinyinSelectorState {
        val allIndexed = state.candidates.mapIndexed { idx, cand -> IndexedCandidate(idx, cand) }
        if (!state.isComposing) {
            return PinyinSelectorState(
                pinyinOptions = emptyList(),
                selectedPinyin = null,
                filteredCandidates = allIndexed,
                displayHint = state.realPinyinHint
            )
        }
        if (state.activeSchema == RimeSchema.FULL_PINYIN_26) {
            val (confirmedPrefix, activePinyin) = RealPinyinFormatter.formatFullPinyin26Parts(
                preedit = state.preedit,
                rawInput = state.rawInput
            )
            return PinyinSelectorState(
                pinyinOptions = emptyList(),
                selectedPinyin = null,
                filteredCandidates = allIndexed,
                displayHint = activePinyin.ifEmpty { state.realPinyinHint },
                confirmedPrefix = confirmedPrefix
            )
        }
        if (state.activeSchema != RimeSchema.LUANXU_17) {
            return PinyinSelectorState(
                pinyinOptions = emptyList(),
                selectedPinyin = null,
                filteredCandidates = allIndexed,
                displayHint = state.realPinyinHint
            )
        }

        // Every Luanxu 17 syllable is strictly 2 keys; do not show disambiguation pills
        // while only a single unconverted key remains (e.g. initial 'b'/'h' or partial
        // selection remainder "不好s"), so the initial mapping hint remains visible.
        val (_, activeCode) = RealPinyinFormatter.splitPreedit(state.preedit, state.rawInput)
        if (activeCode.length < 2) {
            val parts = RealPinyinFormatter.formatLuanxu17Parts(
                rawInput = state.rawInput,
                preedit = state.preedit,
                candidates = state.candidates,
                highlightedIndex = state.highlightedIndex,
                selectedLeadingSyllable = null
            )
            val hint = parts.toDisplayString().ifEmpty { state.realPinyinHint }
            return PinyinSelectorState(
                pinyinOptions = emptyList(),
                selectedPinyin = null,
                filteredCandidates = allIndexed,
                displayHint = hint,
                confirmedPrefix = parts.confirmedPrefix,
                completedSyllables = parts.completedSyllables,
                trailingInitialHint = parts.trailingInitialHint
            )
        }

        val distinctSyllables = LinkedHashSet<String>()
        for (cand in state.candidates) {
            val syl = leadingSyllable(cand.comment)
            if (syl.isNotEmpty()) {
                distinctSyllables.add(syl)
            }
        }

        // Only show interactive disambiguation pills when 2+ distinct pinyin readings exist
        if (distinctSyllables.size < 2) {
            val parts = RealPinyinFormatter.formatLuanxu17Parts(
                rawInput = state.rawInput,
                preedit = state.preedit,
                candidates = state.candidates,
                highlightedIndex = state.highlightedIndex,
                selectedLeadingSyllable = null
            )
            val hint = parts.toDisplayString().ifEmpty { state.realPinyinHint }
            return PinyinSelectorState(
                pinyinOptions = emptyList(),
                selectedPinyin = null,
                filteredCandidates = allIndexed,
                displayHint = hint,
                confirmedPrefix = parts.confirmedPrefix,
                completedSyllables = parts.completedSyllables,
                trailingInitialHint = parts.trailingInitialHint
            )
        }

        val options = distinctSyllables.toList()
        val activeFilter = selectedPinyin?.takeIf { it in distinctSyllables }
        val filtered = if (activeFilter != null) {
            allIndexed.filter { (_, cand) ->
                val clean = cleanComment(cand.comment)
                clean == activeFilter || clean.startsWith("$activeFilter ")
            }.ifEmpty { allIndexed }
        } else {
            allIndexed
        }

        val parts = RealPinyinFormatter.formatLuanxu17Parts(
            rawInput = state.rawInput,
            preedit = state.preedit,
            candidates = state.candidates,
            highlightedIndex = state.highlightedIndex,
            selectedLeadingSyllable = activeFilter
        )
        val hint = parts.toDisplayString().ifEmpty { activeFilter ?: state.realPinyinHint }

        return PinyinSelectorState(
            pinyinOptions = options,
            selectedPinyin = activeFilter,
            filteredCandidates = filtered,
            displayHint = hint,
            confirmedPrefix = parts.confirmedPrefix,
            completedSyllables = parts.completedSyllables,
            trailingInitialHint = parts.trailingInitialHint
        )
    }
}
