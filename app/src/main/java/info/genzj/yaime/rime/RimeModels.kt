package info.genzj.yaime.rime

data class RimeCandidate(
    val text: String,
    val comment: String
)

data class RimeContextSnapshot(
    val rawInput: String,
    val preedit: String,
    val commitPreview: String,
    val highlightedIndex: Int,
    val candidates: Array<RimeCandidate>,
    val hasMoreCandidates: Boolean
) {
    val isComposing: Boolean
        get() = rawInput.isNotEmpty() || preedit.isNotEmpty() || candidates.isNotEmpty()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RimeContextSnapshot) return false
        return rawInput == other.rawInput &&
            preedit == other.preedit &&
            commitPreview == other.commitPreview &&
            highlightedIndex == other.highlightedIndex &&
            candidates.contentEquals(other.candidates) &&
            hasMoreCandidates == other.hasMoreCandidates
    }

    override fun hashCode(): Int {
        var result = rawInput.hashCode()
        result = 31 * result + preedit.hashCode()
        result = 31 * result + commitPreview.hashCode()
        result = 31 * result + highlightedIndex
        result = 31 * result + candidates.contentHashCode()
        result = 31 * result + hasMoreCandidates.hashCode()
        return result
    }

    companion object {
        val EMPTY = RimeContextSnapshot("", "", "", 0, emptyArray(), false)
    }
}

enum class RimeSchema(val schemaId: String) {
    FULL_PINYIN_26("yaime_pinyin26"),
    LUANXU_17("yaime_luanxu17"),
    ENGLISH_T9("yaime_en_t9"),
    ENGLISH_QWERTY("yaime_en_qwerty");

    val isChinese: Boolean
        get() = this == FULL_PINYIN_26 || this == LUANXU_17
}

data class RimeUiState(
    val isReady: Boolean = false,
    val isDeploying: Boolean = false,
    val activeSchema: RimeSchema = RimeSchema.LUANXU_17,
    val rawInput: String = "",
    val preedit: String = "",
    val realPinyinHint: String = "",
    val commitPreview: String = "",
    val highlightedIndex: Int = 0,
    val candidates: List<RimeCandidate> = emptyList(),
    val hasMoreCandidates: Boolean = false,
    val errorMessage: String? = null
) {
    val isComposing: Boolean
        get() = rawInput.isNotEmpty() || preedit.isNotEmpty() || candidates.isNotEmpty()
}

data class RimeActionResult(
    val handled: Boolean,
    val committedText: String?,
    val uiState: RimeUiState
)

enum class CandidateDeleteOutcome {
    /** User-added word was completely removed from the candidate list and user dictionary. */
    REMOVED,
    /** Learned frequency boost for a built-in dictionary word was cleared (candidate demoted). */
    DEMOTED,
    /** Candidate is a built-in dictionary entry with no user-dict boost to remove. */
    BUILTIN_UNCHANGED,
    /** Deletion could not be executed (engine not ready or invalid candidate index). */
    FAILED
}

data class RimeDeleteCandidateResult(
    val deletedText: String,
    val outcome: CandidateDeleteOutcome,
    val uiState: RimeUiState
)
