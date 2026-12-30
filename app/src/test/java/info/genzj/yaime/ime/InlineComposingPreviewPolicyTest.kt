package info.genzj.yaime.ime

import info.genzj.yaime.keyboard.model.InputMode
import info.genzj.yaime.keyboard.model.ShiftState
import info.genzj.yaime.rime.PinyinCandidateFilter
import info.genzj.yaime.rime.RimeCandidate
import info.genzj.yaime.rime.RimeSchema
import info.genzj.yaime.rime.RimeUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InlineComposingPreviewPolicyTest {

    @Test
    fun luanxu17FullPhrasePreviewsTopCandidate() {
        val state = RimeUiState(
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
        val selector = PinyinCandidateFilter.compute(state, selectedPinyin = null)

        val preview = InlineComposingPreviewPolicy.resolveInlinePreview(
            state = state,
            selector = selector,
            currentMode = InputMode.CHINESE,
            isEnglishQwerty = false,
            shiftState = ShiftState.LOWER,
            isEmojiSearchActive = false
        )
        assertEquals("听说", preview)

        val plan = InlineComposingPreviewPolicy.resolveAutoCommitPlan(
            state = state,
            selector = selector,
            currentMode = InputMode.CHINESE,
            isEnglishQwerty = false,
            shiftState = ShiftState.LOWER,
            isEmojiSearchActive = false
        )
        assertEquals(AutoCommitPlan(commitCandidateIndex = 0, commitToLearn = true, consumeSingleShift = false), plan)
    }

    @Test
    fun luanxu17OptionBSingleKeyAndOddKeyPreviewTopCompletionCandidate() {
        val singleKeyD = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.LUANXU_17,
            rawInput = "d",
            preedit = "d",
            realPinyinHint = "d",
            commitPreview = "的",
            candidates = listOf(
                RimeCandidate("的", "de"),
                RimeCandidate("大", "da")
            )
        )
        val selectorD = PinyinCandidateFilter.compute(singleKeyD, selectedPinyin = null)
        assertEquals(
            "的",
            InlineComposingPreviewPolicy.resolveInlinePreview(
                singleKeyD, selectorD, InputMode.CHINESE, false, ShiftState.LOWER, false
            )
        )
        assertEquals(
            AutoCommitPlan(commitCandidateIndex = 0, commitToLearn = true, consumeSingleShift = false),
            InlineComposingPreviewPolicy.resolveAutoCommitPlan(
                singleKeyD, selectorD, InputMode.CHINESE, false, ShiftState.LOWER, false
            )
        )

        val oddKeyWxd = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.LUANXU_17,
            rawInput = "wxd",
            preedit = "wx d",
            realPinyinHint = "wo d",
            commitPreview = "我的",
            candidates = listOf(
                RimeCandidate("我的", "wo de"),
                RimeCandidate("我都", "wo dou")
            )
        )
        val selectorWxd = PinyinCandidateFilter.compute(oddKeyWxd, selectedPinyin = null)
        assertEquals(
            "我的",
            InlineComposingPreviewPolicy.resolveInlinePreview(
                oddKeyWxd, selectorWxd, InputMode.CHINESE, false, ShiftState.LOWER, false
            )
        )
    }

    @Test
    fun luanxu17DisambiguationPillUsesFilteredTopCandidateAndOriginalIndex() {
        val state = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.LUANXU_17,
            rawInput = "tysm",
            preedit = "ty sm",
            realPinyinHint = "ting shuo",
            commitPreview = "听说",
            candidates = listOf(
                RimeCandidate("听说", "ting shuo"),
                RimeCandidate("听", "ting"),
                RimeCandidate("疼", "teng"),
                RimeCandidate("腾", "teng")
            )
        )
        val selector = PinyinCandidateFilter.compute(state, selectedPinyin = "teng")

        val preview = InlineComposingPreviewPolicy.resolveInlinePreview(
            state, selector, InputMode.CHINESE, false, ShiftState.LOWER, false
        )
        assertEquals("疼", preview)

        val plan = InlineComposingPreviewPolicy.resolveAutoCommitPlan(
            state, selector, InputMode.CHINESE, false, ShiftState.LOWER, false
        )
        assertEquals(AutoCommitPlan(commitCandidateIndex = 2, commitToLearn = true, consumeSingleShift = false), plan)
    }

    @Test
    fun luanxu17PartialSelectionPrependsConfirmedPrefixToTopRemainingCandidate() {
        val state = RimeUiState(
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
        val selector = PinyinCandidateFilter.compute(state, selectedPinyin = null)

        val preview = InlineComposingPreviewPolicy.resolveInlinePreview(
            state, selector, InputMode.CHINESE, false, ShiftState.LOWER, false
        )
        assertEquals("听说", preview)

        // Partial selection + disambiguation pill on remaining syllables ("不" + "跑")
        val partialAmbiguous = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.LUANXU_17,
            rawInput = "bdhbsm",
            preedit = "不hb sm",
            realPinyinHint = "不 hao shuo",
            commitPreview = "不好说",
            candidates = listOf(
                RimeCandidate("好说", "hao shuo"),
                RimeCandidate("好", "hao"),
                RimeCandidate("跑", "pao")
            )
        )
        val selPao = PinyinCandidateFilter.compute(partialAmbiguous, selectedPinyin = "pao")
        assertEquals(
            "不跑",
            InlineComposingPreviewPolicy.resolveInlinePreview(
                partialAmbiguous, selPao, InputMode.CHINESE, false, ShiftState.LOWER, false
            )
        )
        assertEquals(
            2,
            InlineComposingPreviewPolicy.resolveAutoCommitPlan(
                partialAmbiguous, selPao, InputMode.CHINESE, false, ShiftState.LOWER, false
            )?.commitCandidateIndex
        )
    }

    @Test
    fun luanxu17EmptyCandidatesFallsBackToConfirmedPrefixOrRaw() {
        val withPrefix = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.LUANXU_17,
            rawInput = "tybt",
            preedit = "听bt",
            realPinyinHint = "听 B·T",
            commitPreview = "听bt",
            candidates = emptyList()
        )
        val selPrefix = PinyinCandidateFilter.compute(withPrefix, selectedPinyin = null)
        assertEquals(
            "听",
            InlineComposingPreviewPolicy.resolveInlinePreview(
                withPrefix, selPrefix, InputMode.CHINESE, false, ShiftState.LOWER, false
            )
        )
        val plan = InlineComposingPreviewPolicy.resolveAutoCommitPlan(
            withPrefix, selPrefix, InputMode.CHINESE, false, ShiftState.LOWER, false
        )
        assertEquals(AutoCommitPlan(commitCandidateIndex = null, commitToLearn = false, consumeSingleShift = false), plan)

        val noPrefix = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.LUANXU_17,
            rawInput = "bt",
            preedit = "bt",
            realPinyinHint = "B·T",
            commitPreview = "",
            candidates = emptyList()
        )
        val selEmpty = PinyinCandidateFilter.compute(noPrefix, selectedPinyin = null)
        assertEquals(
            "bt",
            InlineComposingPreviewPolicy.resolveInlinePreview(
                noPrefix, selEmpty, InputMode.CHINESE, false, ShiftState.LOWER, false
            )
        )
    }

    @Test
    fun englishT9AppliesShiftCasingWithoutTrailingSpace() {
        val state = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.ENGLISH_T9,
            rawInput = "43556",
            preedit = "43556",
            commitPreview = "hello",
            candidates = listOf(RimeCandidate("hello", ""), RimeCandidate("hell", ""))
        )
        val selector = PinyinCandidateFilter.compute(state, selectedPinyin = null)

        assertEquals(
            "hello",
            InlineComposingPreviewPolicy.resolveInlinePreview(
                state, selector, InputMode.ENGLISH, false, ShiftState.LOWER, false
            )
        )
        assertEquals(
            "Hello",
            InlineComposingPreviewPolicy.resolveInlinePreview(
                state, selector, InputMode.ENGLISH, false, ShiftState.SHIFTED, false
            )
        )
        assertEquals(
            "HELLO",
            InlineComposingPreviewPolicy.resolveInlinePreview(
                state, selector, InputMode.ENGLISH, false, ShiftState.CAPS_LOCK, false
            )
        )

        val shiftedPlan = InlineComposingPreviewPolicy.resolveAutoCommitPlan(
            state, selector, InputMode.ENGLISH, false, ShiftState.SHIFTED, false
        )
        assertEquals(AutoCommitPlan(commitCandidateIndex = 0, commitToLearn = true, consumeSingleShift = true), shiftedPlan)

        val capsPlan = InlineComposingPreviewPolicy.resolveAutoCommitPlan(
            state, selector, InputMode.ENGLISH, false, ShiftState.CAPS_LOCK, false
        )
        assertFalse(capsPlan!!.consumeSingleShift)
        assertTrue(capsPlan.commitToLearn)
    }

    @Test
    fun englishQwertyPreservesLiteralRawInputAndDoesNotExpandPredictions() {
        val state = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.ENGLISH_QWERTY,
            rawInput = "hai",
            preedit = "hai",
            commitPreview = "hail",
            candidates = listOf(RimeCandidate("hai", ""), RimeCandidate("hail", ""))
        )
        val selector = PinyinCandidateFilter.compute(state, selectedPinyin = null)

        assertEquals(
            "hai",
            InlineComposingPreviewPolicy.resolveInlinePreview(
                state, selector, InputMode.ENGLISH, isEnglishQwerty = true, ShiftState.LOWER, false
            )
        )
        assertEquals(
            AutoCommitPlan(commitCandidateIndex = null, commitToLearn = false, consumeSingleShift = false),
            InlineComposingPreviewPolicy.resolveAutoCommitPlan(
                state, selector, InputMode.ENGLISH, isEnglishQwerty = true, ShiftState.LOWER, false
            )
        )
    }

    @Test
    fun emojiSearchAndIdleStatesReturnNull() {
        val composing = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.LUANXU_17,
            rawInput = "ztgm",
            preedit = "zt gm",
            candidates = listOf(RimeCandidate("中国", "zhong guo"))
        )
        val selector = PinyinCandidateFilter.compute(composing, selectedPinyin = null)

        assertNull(
            InlineComposingPreviewPolicy.resolveInlinePreview(
                composing, selector, InputMode.CHINESE, false, ShiftState.LOWER, isEmojiSearchActive = true
            )
        )
        assertNull(
            InlineComposingPreviewPolicy.resolveAutoCommitPlan(
                composing, selector, InputMode.CHINESE, false, ShiftState.LOWER, isEmojiSearchActive = true
            )
        )

        val idle = RimeUiState(isReady = true, activeSchema = RimeSchema.LUANXU_17)
        val idleSelector = PinyinCandidateFilter.compute(idle, selectedPinyin = null)
        assertNull(
            InlineComposingPreviewPolicy.resolveInlinePreview(
                idle, idleSelector, InputMode.CHINESE, false, ShiftState.LOWER, isEmojiSearchActive = false
            )
        )
        assertNull(
            InlineComposingPreviewPolicy.resolveAutoCommitPlan(
                idle, idleSelector, InputMode.CHINESE, false, ShiftState.LOWER, isEmojiSearchActive = false
            )
        )
    }

    @Test
    fun fullPinyin26PreviewsTopCandidateAndChineseCapsLockForcesUppercase() {
        val p26State = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.FULL_PINYIN_26,
            rawInput = "nihaoma",
            preedit = "你hao ma",
            realPinyinHint = "你 hao ma",
            candidates = listOf(RimeCandidate("好吗", ""), RimeCandidate("好嘛", ""))
        )
        val p26Selector = PinyinCandidateFilter.compute(p26State, selectedPinyin = null)
        assertEquals(
            "你好吗",
            InlineComposingPreviewPolicy.resolveInlinePreview(
                p26State, p26Selector, InputMode.CHINESE, false, ShiftState.LOWER, false
            )
        )
        assertEquals(
            AutoCommitPlan(commitCandidateIndex = 0, commitToLearn = true, consumeSingleShift = false),
            InlineComposingPreviewPolicy.resolveAutoCommitPlan(
                p26State, p26Selector, InputMode.CHINESE, false, ShiftState.LOWER, false
            )
        )

        val capsEnState = RimeUiState(
            isReady = true,
            activeSchema = RimeSchema.ENGLISH_QWERTY,
            rawInput = "hel",
            preedit = "hel",
            candidates = listOf(RimeCandidate("hello", ""))
        )
        val capsSelector = PinyinCandidateFilter.compute(capsEnState, selectedPinyin = null)
        assertEquals(
            "HEL",
            InlineComposingPreviewPolicy.resolveInlinePreview(
                capsEnState,
                capsSelector,
                InputMode.CHINESE,
                isEnglishQwerty = false,
                shiftState = ShiftState.CAPS_LOCK,
                isEmojiSearchActive = false,
                isChineseCapsEnglish = true
            )
        )
        assertEquals(
            AutoCommitPlan(commitCandidateIndex = null, commitToLearn = false, consumeSingleShift = false),
            InlineComposingPreviewPolicy.resolveAutoCommitPlan(
                capsEnState,
                capsSelector,
                InputMode.CHINESE,
                isEnglishQwerty = false,
                shiftState = ShiftState.CAPS_LOCK,
                isEmojiSearchActive = false,
                isChineseCapsEnglish = true
            )
        )
    }
}
