package info.genzj.yaime.rime

data class IndexedCandidate(
    val originalIndex: Int,
    val candidate: RimeCandidate
)

data class PinyinSelectorState(
    val pinyinOptions: List<String>,
    val selectedPinyin: String?,
    val filteredCandidates: List<IndexedCandidate>,
    val displayHint: String
)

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

    fun compute(state: RimeUiState, selectedPinyin: String?): PinyinSelectorState {
        val allIndexed = state.candidates.mapIndexed { idx, cand -> IndexedCandidate(idx, cand) }
        if (!state.isComposing || state.activeSchema != RimeSchema.LUANXU_17) {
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
        val activeCode = (state.preedit.ifEmpty { state.rawInput })
            .filter { it in 'a'..'z' || it in 'A'..'Z' }
        if (activeCode.length < 2) {
            return PinyinSelectorState(
                pinyinOptions = emptyList(),
                selectedPinyin = null,
                filteredCandidates = allIndexed,
                displayHint = state.realPinyinHint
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
            return PinyinSelectorState(
                pinyinOptions = emptyList(),
                selectedPinyin = null,
                filteredCandidates = allIndexed,
                displayHint = state.realPinyinHint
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

        val hint = if (activeFilter != null) {
            val topComment = cleanComment(filtered.firstOrNull()?.candidate?.comment.orEmpty())
            topComment.ifEmpty { activeFilter }
        } else {
            state.realPinyinHint
        }

        return PinyinSelectorState(
            pinyinOptions = options,
            selectedPinyin = activeFilter,
            filteredCandidates = filtered,
            displayHint = hint
        )
    }
}
