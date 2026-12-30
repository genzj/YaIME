package info.genzj.yaime.rime

import org.junit.Assert.assertEquals
import org.junit.Test

class RealPinyinFormatterTest {

    @Test
    fun singleKeyShowsInitialMappingHint() {
        val snap = RimeContextSnapshot(
            rawInput = "h",
            preedit = "h",
            commitPreview = "好",
            highlightedIndex = 0,
            candidates = arrayOf(RimeCandidate("好", "hao")),
            hasMoreCandidates = false
        )
        assertEquals("h/p", RealPinyinFormatter.format(RimeSchema.LUANXU_17, snap))

        val qSnap = snap.copy(rawInput = "q", preedit = "q")
        assertEquals("q/~", RealPinyinFormatter.format(RimeSchema.LUANXU_17, qSnap))
    }

    @Test
    fun completeSyllablesShowDecodedRealPinyin() {
        val snap = RimeContextSnapshot(
            rawInput = "ztgm",
            preedit = "zt gm",
            commitPreview = "中国",
            highlightedIndex = 0,
            candidates = arrayOf(
                RimeCandidate("中国", "zhong guo"),
                RimeCandidate("重国", "zhong guo")
            ),
            hasMoreCandidates = false
        )
        assertEquals("zhong guo", RealPinyinFormatter.format(RimeSchema.LUANXU_17, snap))
    }

    @Test
    fun trailingMidSyllableKeyAppendsInitialHint() {
        val snap = RimeContextSnapshot(
            rawInput = "ztgmh",
            preedit = "zt gm h",
            commitPreview = "中国好",
            highlightedIndex = 0,
            candidates = arrayOf(RimeCandidate("中国", "zhong guo")),
            hasMoreCandidates = false
        )
        assertEquals("zhong guo h/p", RealPinyinFormatter.format(RimeSchema.LUANXU_17, snap))
    }

    @Test
    fun rimeAutoCompletedOddTrailingKeyShowsInitialHintInsteadOfFullSyllable() {
        // tysm + Backspace -> tys: RIME still auto-completes cand[0] to "听说" ("ting shuo"),
        // but active code has only 3 keys (1 complete pair + trailing 's' = "sh").
        val snap = RimeContextSnapshot(
            rawInput = "tys",
            preedit = "ty s",
            commitPreview = "听说",
            highlightedIndex = 0,
            candidates = arrayOf(
                RimeCandidate("听说", "ting shuo"),
                RimeCandidate("停水", "ting shui")
            ),
            hasMoreCandidates = false
        )
        assertEquals("ting sh", RealPinyinFormatter.format(RimeSchema.LUANXU_17, snap))

        val bdhbs = RimeContextSnapshot(
            rawInput = "bdhbs",
            preedit = "bd hb s",
            commitPreview = "不好说",
            highlightedIndex = 0,
            candidates = arrayOf(RimeCandidate("不好说", "bu hao shuo")),
            hasMoreCandidates = false
        )
        assertEquals("bu hao sh", RealPinyinFormatter.format(RimeSchema.LUANXU_17, bdhbs))
    }

    @Test
    fun partialSelectionFormatsConfirmedPrefixWithDecodedRemainder() {
        // tysm -> select 听 -> preedit="听sm", cand[0]=说("shuo")
        val snapComplete = RimeContextSnapshot(
            rawInput = "tysm",
            preedit = "听sm",
            commitPreview = "听说",
            highlightedIndex = 0,
            candidates = arrayOf(RimeCandidate("说", "shuo")),
            hasMoreCandidates = false
        )
        val partsComplete = RealPinyinFormatter.formatLuanxu17Parts(
            rawInput = snapComplete.rawInput,
            preedit = snapComplete.preedit,
            candidates = snapComplete.candidates.asList(),
            highlightedIndex = 0
        )
        assertEquals("听", partsComplete.confirmedPrefix)
        assertEquals(listOf("shuo"), partsComplete.completedSyllables)
        assertEquals(null, partsComplete.trailingInitialHint)
        assertEquals("听 shuo", partsComplete.toDisplayString())

        // tys -> select 听 -> preedit="听s", cand[0]=是("shi") (auto-completed)
        val snapOdd = RimeContextSnapshot(
            rawInput = "tys",
            preedit = "听s",
            commitPreview = "听是",
            highlightedIndex = 0,
            candidates = arrayOf(RimeCandidate("是", "shi"), RimeCandidate("说", "shuo")),
            hasMoreCandidates = false
        )
        val partsOdd = RealPinyinFormatter.formatLuanxu17Parts(
            rawInput = snapOdd.rawInput,
            preedit = snapOdd.preedit,
            candidates = snapOdd.candidates.asList(),
            highlightedIndex = 0
        )
        assertEquals("听", partsOdd.confirmedPrefix)
        assertEquals(emptyList<String>(), partsOdd.completedSyllables)
        assertEquals("sh", partsOdd.trailingInitialHint)
        assertEquals("听 sh", partsOdd.toDisplayString())
    }

    @Test
    fun highlightedShorterCandidateNeverLeaksRawSmRemainder() {
        // Even if librime highlights cand[1]="听" ("ting") while rawInput="tysm",
        // formatter still decodes both syllables as "ting shuo" (never "听sm" or "ting sm").
        val snap = RimeContextSnapshot(
            rawInput = "tysm",
            preedit = "tysm",
            commitPreview = "听sm",
            highlightedIndex = 1,
            candidates = arrayOf(
                RimeCandidate("听说", "ting shuo"),
                RimeCandidate("听", "ting")
            ),
            hasMoreCandidates = false
        )
        assertEquals("ting shuo", RealPinyinFormatter.format(RimeSchema.LUANXU_17, snap))
    }

    @Test
    fun fallbackDecoderDecodesValidPairsAndUsesKeyLabelsForInvalidPairs() {
        assertEquals("shuo", RealPinyinFormatter.decodePairFallback('s', 'm'))
        assertEquals("ting", RealPinyinFormatter.decodePairFallback('t', 'y'))
        assertEquals("B·T", RealPinyinFormatter.decodePairFallback('b', 't'))

        val invalidTail = RimeContextSnapshot(
            rawInput = "tybt",
            preedit = "tybt",
            commitPreview = "听bt",
            highlightedIndex = 0,
            candidates = arrayOf(RimeCandidate("听", "ting")),
            hasMoreCandidates = false
        )
        assertEquals("ting B·T", RealPinyinFormatter.format(RimeSchema.LUANXU_17, invalidTail))
    }

    @Test
    fun englishT9ShowsTopWordWithDigits() {
        val snap = RimeContextSnapshot(
            rawInput = "43556",
            preedit = "43556",
            commitPreview = "hello",
            highlightedIndex = 0,
            candidates = arrayOf(RimeCandidate("hello", "")),
            hasMoreCandidates = false
        )
        assertEquals("hello (43556)", RealPinyinFormatter.format(RimeSchema.ENGLISH_T9, snap))
    }

    @Test
    fun emptySnapshotReturnsEmptyHint() {
        assertEquals("", RealPinyinFormatter.format(RimeSchema.LUANXU_17, RimeContextSnapshot.EMPTY))
        assertEquals("", RealPinyinFormatter.format(RimeSchema.FULL_PINYIN_26, RimeContextSnapshot.EMPTY))
    }

    @Test
    fun fullPinyin26PreservesSyllablesSeparatorUmlautAndConfirmedPrefix() {
        assertEquals("" to "ni hao", RealPinyinFormatter.formatFullPinyin26Parts("ni hao", "nihao"))
        assertEquals("" to "xi'an", RealPinyinFormatter.formatFullPinyin26Parts("xi'an", "xi'an"))
        assertEquals("" to "nü ren", RealPinyinFormatter.formatFullPinyin26Parts("nü ren", "nvren"))
        assertEquals("你" to "hao ma", RealPinyinFormatter.formatFullPinyin26Parts("你hao ma", "nihaoma"))

        val snap = RimeContextSnapshot(
            rawInput = "nihaoma",
            preedit = "你hao ma",
            commitPreview = "你好吗",
            highlightedIndex = 0,
            candidates = arrayOf(RimeCandidate("好吗", "")),
            hasMoreCandidates = false
        )
        assertEquals("你 hao ma", RealPinyinFormatter.format(RimeSchema.FULL_PINYIN_26, snap))
    }
}
