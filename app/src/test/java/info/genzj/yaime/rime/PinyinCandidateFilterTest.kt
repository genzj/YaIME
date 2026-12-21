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
}
