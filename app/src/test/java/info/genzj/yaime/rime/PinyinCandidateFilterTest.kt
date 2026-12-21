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
            realPinyinHint = "shi",
            candidates = listOf(
                RimeCandidate("是", "shi"),
                RimeCandidate("说", "shuo"),
                RimeCandidate("上", "shang")
            )
        )

        val res = PinyinCandidateFilter.compute(state, selectedPinyin = null)
        assertTrue(res.pinyinOptions.isEmpty())
        assertNull(res.selectedPinyin)
        assertEquals("shi", res.displayHint)
    }

    @Test
    fun partialSelectionWithAmbiguousTwoKeyRemainderShowsPills() {
        val state = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.LUANXU_17,
            rawInput = "bdhbsm",
            preedit = "不hb sm",
            realPinyinHint = "hao shuo",
            candidates = listOf(
                RimeCandidate("好说", "hao shuo"),
                RimeCandidate("好", "hao"),
                RimeCandidate("跑", "pao")
            )
        )

        val res = PinyinCandidateFilter.compute(state, selectedPinyin = "pao")
        assertEquals(listOf("hao", "pao"), res.pinyinOptions)
        assertEquals("pao", res.selectedPinyin)
        assertEquals(listOf("跑"), res.filteredCandidates.map { it.candidate.text })
    }

    @Test
    fun oddLengthBackspaceWithUnambiguousLeadHidesPillsAndKeepsSingleChars() {
        val state = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.LUANXU_17,
            rawInput = "bdhbs",
            preedit = "bd hb s",
            realPinyinHint = "bu hao shuo",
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
        assertEquals("bu hao shuo", res.displayHint)
        assertEquals(5, res.filteredCandidates.size)
    }
}
