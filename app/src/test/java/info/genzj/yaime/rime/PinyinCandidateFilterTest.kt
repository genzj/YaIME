package info.genzj.yaime.rime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PinyinCandidateFilterTest {

    @Test
    fun extractsDistinctSyllablesForMsWzAndFiltersToMe() {
        val state = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.LUANXU_17,
            rawInput = "mw",
            realPinyinHint = "se",
            candidates = listOf(
                RimeCandidate("色", "se"),
                RimeCandidate("瑟", "se"),
                RimeCandidate("涩", "se"),
                RimeCandidate("么", "me")
            )
        )

        val unfiltered = PinyinCandidateFilter.compute(state, selectedPinyin = null)
        assertEquals(listOf("se", "me"), unfiltered.pinyinOptions)
        assertNull(unfiltered.selectedPinyin)
        assertEquals(4, unfiltered.filteredCandidates.size)

        val filteredMe = PinyinCandidateFilter.compute(state, selectedPinyin = "me")
        assertEquals("me", filteredMe.selectedPinyin)
        assertEquals(1, filteredMe.filteredCandidates.size)
        assertEquals(3, filteredMe.filteredCandidates[0].originalIndex)
        assertEquals("么", filteredMe.filteredCandidates[0].candidate.text)
    }

    @Test
    fun extractsDistinctSyllablesForNrNrAndFiltersToNan() {
        val state = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.LUANXU_17,
            rawInput = "nn",
            realPinyinHint = "ran",
            candidates = listOf(
                RimeCandidate("然", "ran"),
                RimeCandidate("难", "nan"),
                RimeCandidate("男", "nan"),
                RimeCandidate("染", "ran")
            )
        )

        val filteredNan = PinyinCandidateFilter.compute(state, selectedPinyin = "nan")
        assertEquals(listOf("ran", "nan"), filteredNan.pinyinOptions)
        assertEquals("nan", filteredNan.selectedPinyin)
        assertEquals(listOf("难", "男"), filteredNan.filteredCandidates.map { it.candidate.text })
        assertEquals(listOf(1, 2), filteredNan.filteredCandidates.map { it.originalIndex })
    }

    @Test
    fun multiSyllableFilterMatchesLeadingSyllable() {
        val state = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.LUANXU_17,
            rawInput = "mwnn",
            realPinyinHint = "se nan",
            candidates = listOf(
                RimeCandidate("色男", "se nan"),
                RimeCandidate("色", "se"),
                RimeCandidate("么南", "me nan"),
                RimeCandidate("么", "me")
            )
        )

        val filtered = PinyinCandidateFilter.compute(state, selectedPinyin = "me")
        assertEquals(listOf("se", "me"), filtered.pinyinOptions)
        assertEquals(listOf("么南", "么"), filtered.filteredCandidates.map { it.candidate.text })
        assertEquals(listOf(2, 3), filtered.filteredCandidates.map { it.originalIndex })
    }

    @Test
    fun unambiguousSequenceHidesSelectorPills() {
        val state = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.LUANXU_17,
            rawInput = "ztws",
            realPinyinHint = "zhong wen",
            candidates = listOf(
                RimeCandidate("中文", "zhong wen"),
                RimeCandidate("中", "zhong")
            )
        )

        val res = PinyinCandidateFilter.compute(state, selectedPinyin = null)
        assertTrue(res.pinyinOptions.isEmpty())
        assertEquals("zhong wen", res.displayHint)
    }

    @Test
    fun englishModeDoesNotExposePinyinPills() {
        val state = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.ENGLISH_QWERTY,
            rawInput = "go",
            realPinyinHint = "go",
            candidates = listOf(RimeCandidate("Go", ""), RimeCandidate("go", ""))
        )

        val res = PinyinCandidateFilter.compute(state, selectedPinyin = "go")
        assertTrue(res.pinyinOptions.isEmpty())
        assertNull(res.selectedPinyin)
        assertEquals(2, res.filteredCandidates.size)
    }

    @Test
    fun singleKeyInputHidesPinyinPillsAndKeepsInitialHint() {
        val state = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.LUANXU_17,
            rawInput = "b",
            preedit = "b",
            realPinyinHint = "b",
            candidates = listOf(
                RimeCandidate("把", "ba"),
                RimeCandidate("被", "bei"),
                RimeCandidate("不", "bu"),
                RimeCandidate("本", "ben")
            )
        )

        val res = PinyinCandidateFilter.compute(state, selectedPinyin = "bu")
        assertTrue(res.pinyinOptions.isEmpty())
        assertNull(res.selectedPinyin)
        assertEquals("b", res.displayHint)
        assertEquals(4, res.filteredCandidates.size)
    }

    @Test
    fun partialSelectionWithSingleRemainingKeyHidesPinyinPills() {
        val state = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.LUANXU_17,
            rawInput = "bdhbs",
            preedit = "不好s",
            realPinyinHint = "不好 sh",
            candidates = listOf(
                RimeCandidate("是", "shi"),
                RimeCandidate("说", "shuo"),
                RimeCandidate("上", "shang")
            )
        )

        val res = PinyinCandidateFilter.compute(state, selectedPinyin = null)
        assertTrue(res.pinyinOptions.isEmpty())
        assertNull(res.selectedPinyin)
        assertEquals("不好", res.confirmedPrefix)
        assertEquals("sh", res.trailingInitialHint)
        assertEquals("不好 sh", res.displayHint)
        assertEquals("不好 sh", res.composingText)
    }

    @Test
    fun partialSelectionWithAmbiguousTwoKeyRemainderShowsPills() {
        val state = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.LUANXU_17,
            rawInput = "bdhbsm",
            preedit = "不hb sm",
            realPinyinHint = "不 hao shuo",
            candidates = listOf(
                RimeCandidate("好说", "hao shuo"),
                RimeCandidate("好", "hao"),
                RimeCandidate("跑", "pao")
            )
        )

        val res = PinyinCandidateFilter.compute(state, selectedPinyin = "pao")
        assertEquals(listOf("hao", "pao"), res.pinyinOptions)
        assertEquals("pao", res.selectedPinyin)
        assertEquals("不", res.confirmedPrefix)
        assertEquals(listOf("pao", "shuo"), res.completedSyllables)
        assertEquals(listOf("shuo"), res.remainingSyllablesAfterLeading)
        assertEquals("不 pao shuo", res.composingText)
        assertEquals(listOf("跑"), res.filteredCandidates.map { it.candidate.text })
    }

    @Test
    fun oddLengthBackspaceWithUnambiguousLeadHidesPillsAndKeepsSingleChars() {
        val state = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.LUANXU_17,
            rawInput = "bdhbs",
            preedit = "bd hb s",
            realPinyinHint = "bu hao sh",
            candidates = listOf(
                RimeCandidate("不好说", "bu hao shuo"),
                RimeCandidate("不好受", "bu hao shou"),
                RimeCandidate("不好", "bu hao"),
                RimeCandidate("不", "bu"),
                RimeCandidate("部", "bu")
            )
        )

        val res = PinyinCandidateFilter.compute(state, selectedPinyin = null)
        assertTrue(res.pinyinOptions.isEmpty())
        assertEquals(listOf("bu", "hao"), res.completedSyllables)
        assertEquals("sh", res.trailingInitialHint)
        assertEquals("bu hao sh", res.displayHint)
        assertEquals("bu hao sh", res.composingText)
        assertEquals(5, res.filteredCandidates.size)
    }

    @Test
    fun tysmToTysBackspaceGivesClearComposingAndTailFeedback() {
        val beforeBs = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.LUANXU_17,
            rawInput = "tysm",
            preedit = "ty sm",
            realPinyinHint = "ting shuo",
            commitPreview = "听说",
            candidates = listOf(
                RimeCandidate("听说", "ting shuo"),
                RimeCandidate("听", "ting"),
                RimeCandidate("疼", "teng")
            )
        )
        val resBefore = PinyinCandidateFilter.compute(beforeBs, selectedPinyin = null)
        assertEquals(listOf("ting", "teng"), resBefore.pinyinOptions)
        assertEquals(listOf("shuo"), resBefore.remainingSyllablesAfterLeading)
        assertNull(resBefore.trailingInitialHint)
        assertEquals("ting shuo", resBefore.composingText)

        // Filtering to "teng" keeps remaining "shuo" visible
        val resTeng = PinyinCandidateFilter.compute(beforeBs, selectedPinyin = "teng")
        assertEquals(listOf("shuo"), resTeng.remainingSyllablesAfterLeading)
        assertEquals("teng shuo", resTeng.composingText)

        // Backspace removes 'm' -> tys: remaining syllable "shuo" clears to trailing initial "sh"
        val afterBs = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.LUANXU_17,
            rawInput = "tys",
            preedit = "ty s",
            realPinyinHint = "ting sh",
            commitPreview = "听说",
            candidates = listOf(
                RimeCandidate("听说", "ting shuo"),
                RimeCandidate("停水", "ting shui"),
                RimeCandidate("腾升", "teng sheng")
            )
        )
        val resAfter = PinyinCandidateFilter.compute(afterBs, selectedPinyin = null)
        assertEquals(listOf("ting", "teng"), resAfter.pinyinOptions)
        assertTrue(resAfter.remainingSyllablesAfterLeading.isEmpty())
        assertEquals("sh", resAfter.trailingInitialHint)
        assertEquals("ting sh", resAfter.composingText)
    }

    @Test
    fun tysmSelectSingleCharTingShowsConfirmedPrefixAndShuo() {
        val afterSelect = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.LUANXU_17,
            rawInput = "tysm",
            preedit = "听sm",
            realPinyinHint = "听 shuo",
            commitPreview = "听说",
            candidates = listOf(
                RimeCandidate("说", "shuo"),
                RimeCandidate("烁", "shuo")
            )
        )
        val res = PinyinCandidateFilter.compute(afterSelect, selectedPinyin = null)
        assertTrue(res.pinyinOptions.isEmpty())
        assertEquals("听", res.confirmedPrefix)
        assertEquals(listOf("shuo"), res.completedSyllables)
        assertNull(res.trailingInitialHint)
        assertEquals("听 shuo", res.composingText)
    }

    @Test
    fun retainSelectionAcrossBackspaceAndContinuationKeepsChosenLeadingPinyin() {
        val tysm = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.LUANXU_17,
            rawInput = "tysm",
            preedit = "ty sm"
        )
        val tys = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.LUANXU_17,
            rawInput = "tys",
            preedit = "ty s"
        )
        val ty = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.LUANXU_17,
            rawInput = "ty",
            preedit = "ty"
        )
        val singleT = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.LUANXU_17,
            rawInput = "t",
            preedit = "t"
        )
        val tysy = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.LUANXU_17,
            rawInput = "tysy",
            preedit = "ty sy"
        )

        // tysm -> BS -> tys keeps "teng"
        assertEquals("teng", PinyinCandidateFilter.retainSelectionAcrossEdit(tysm, tys, "teng"))
        // tys -> BS -> ty keeps "teng"
        assertEquals("teng", PinyinCandidateFilter.retainSelectionAcrossEdit(tys, ty, "teng"))
        // tys -> type 'y' -> tysy keeps "teng"
        assertEquals("teng", PinyinCandidateFilter.retainSelectionAcrossEdit(tys, tysy, "teng"))
        // ty -> BS -> t clears "teng" (leading 2-key pair no longer intact)
        assertNull(PinyinCandidateFilter.retainSelectionAcrossEdit(ty, singleT, "teng"))

        // Confirmed prefix change clears selection
        val withPrefix = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.LUANXU_17,
            rawInput = "bdhbsm",
            preedit = "不hb sm"
        )
        val withPrefixBs = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.LUANXU_17,
            rawInput = "bdhbs",
            preedit = "不hb s"
        )
        val prefixUndone = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.LUANXU_17,
            rawInput = "bdhbsm",
            preedit = "bd hb sm"
        )
        assertEquals("pao", PinyinCandidateFilter.retainSelectionAcrossEdit(withPrefix, withPrefixBs, "pao"))
        assertNull(PinyinCandidateFilter.retainSelectionAcrossEdit(withPrefix, prefixUndone, "pao"))
    }

    @Test
    fun fullPinyin26SplitsConfirmedPrefixAndHidesDisambiguationPills() {
        val state = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.FULL_PINYIN_26,
            rawInput = "nihaoma",
            preedit = "你hao ma",
            realPinyinHint = "你 hao ma",
            candidates = listOf(RimeCandidate("好吗", "hao ma"), RimeCandidate("好嘛", "hao ma"))
        )
        val sel = PinyinCandidateFilter.compute(state, selectedPinyin = null)
        assertTrue(sel.pinyinOptions.isEmpty())
        assertNull(sel.selectedPinyin)
        assertEquals("你", sel.confirmedPrefix)
        assertEquals("hao ma", sel.displayHint)
        assertEquals(2, sel.filteredCandidates.size)
    }
}
