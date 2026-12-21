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
    }
}
