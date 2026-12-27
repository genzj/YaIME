package info.genzj.yaime.ime

import info.genzj.yaime.keyboard.model.InputMode
import info.genzj.yaime.keyboard.model.ShiftState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnglishAutoCapsPolicyTest {

    @Test
    fun detectsStartOfFieldAndNewlines() {
        assertTrue(EnglishAutoCapsPolicy.isSentenceStart(""))
        assertTrue(EnglishAutoCapsPolicy.isSentenceStart("   "))
        assertTrue(EnglishAutoCapsPolicy.isSentenceStart("Hello\n"))
        assertTrue(EnglishAutoCapsPolicy.isSentenceStart("Hello\n  "))
        assertTrue(EnglishAutoCapsPolicy.isSentenceStart("Hello\r\n"))
    }

    @Test
    fun detectsSentenceEndingPunctuationWithSpace() {
        assertTrue(EnglishAutoCapsPolicy.isSentenceStart("Hello. "))
        assertTrue(EnglishAutoCapsPolicy.isSentenceStart("Hey... "))
        assertTrue(EnglishAutoCapsPolicy.isSentenceStart("Hi! "))
        assertTrue(EnglishAutoCapsPolicy.isSentenceStart("Wait? "))
        assertTrue(EnglishAutoCapsPolicy.isSentenceStart("Hello.   "))
        assertTrue(EnglishAutoCapsPolicy.isSentenceStart("He said \"yes!\" "))
        assertTrue(EnglishAutoCapsPolicy.isSentenceStart("(Done?) "))
        assertTrue(EnglishAutoCapsPolicy.isSentenceStart("你好。 "))
    }

    @Test
    fun rejectsNonSentenceBoundariesAndNull() {
        assertFalse(EnglishAutoCapsPolicy.isSentenceStart(null))
        assertFalse(EnglishAutoCapsPolicy.isSentenceStart("hello"))
        assertFalse(EnglishAutoCapsPolicy.isSentenceStart("hello "))
        assertFalse(EnglishAutoCapsPolicy.isSentenceStart("example."))
        assertFalse(EnglishAutoCapsPolicy.isSentenceStart("Hello!"))
        assertFalse(EnglishAutoCapsPolicy.isSentenceStart("Hello, "))
        assertFalse(EnglishAutoCapsPolicy.isSentenceStart("Hello: "))
        assertFalse(EnglishAutoCapsPolicy.isSentenceStart("Hello; "))
        assertFalse(EnglishAutoCapsPolicy.isSentenceStart("foo (bar) "))
        assertFalse(EnglishAutoCapsPolicy.isSentenceStart("\" "))
        assertFalse(EnglishAutoCapsPolicy.isSentenceStart(" ".repeat(EnglishAutoCapsPolicy.MAX_LOOKBACK)))
    }

    @Test
    fun shouldAutoCapitalizeEnforcesAllGuards() {
        assertTrue(
            EnglishAutoCapsPolicy.shouldAutoCapitalize(
                enabled = true,
                currentMode = InputMode.ENGLISH,
                directCommitEnglish = false,
                isEmojiSearchActive = false,
                isComposing = false,
                shiftState = ShiftState.LOWER,
                textBeforeCursor = ""
            )
        )
        assertFalse(
            EnglishAutoCapsPolicy.shouldAutoCapitalize(
                enabled = false,
                currentMode = InputMode.ENGLISH,
                directCommitEnglish = false,
                isEmojiSearchActive = false,
                isComposing = false,
                shiftState = ShiftState.LOWER,
                textBeforeCursor = ""
            )
        )
        assertFalse(
            EnglishAutoCapsPolicy.shouldAutoCapitalize(
                enabled = true,
                currentMode = InputMode.LUANXU_17,
                directCommitEnglish = false,
                isEmojiSearchActive = false,
                isComposing = false,
                shiftState = ShiftState.LOWER,
                textBeforeCursor = ""
            )
        )
        assertFalse(
            EnglishAutoCapsPolicy.shouldAutoCapitalize(
                enabled = true,
                currentMode = InputMode.ENGLISH,
                directCommitEnglish = true,
                isEmojiSearchActive = false,
                isComposing = false,
                shiftState = ShiftState.LOWER,
                textBeforeCursor = ""
            )
        )
        assertFalse(
            EnglishAutoCapsPolicy.shouldAutoCapitalize(
                enabled = true,
                currentMode = InputMode.ENGLISH,
                directCommitEnglish = false,
                isEmojiSearchActive = true,
                isComposing = false,
                shiftState = ShiftState.LOWER,
                textBeforeCursor = ""
            )
        )
        assertFalse(
            EnglishAutoCapsPolicy.shouldAutoCapitalize(
                enabled = true,
                currentMode = InputMode.ENGLISH,
                directCommitEnglish = false,
                isEmojiSearchActive = false,
                isComposing = true,
                shiftState = ShiftState.LOWER,
                textBeforeCursor = ""
            )
        )
        assertFalse(
            EnglishAutoCapsPolicy.shouldAutoCapitalize(
                enabled = true,
                currentMode = InputMode.ENGLISH,
                directCommitEnglish = false,
                isEmojiSearchActive = false,
                isComposing = false,
                shiftState = ShiftState.CAPS_LOCK,
                textBeforeCursor = ""
            )
        )
        assertFalse(
            EnglishAutoCapsPolicy.shouldAutoCapitalize(
                enabled = true,
                currentMode = InputMode.ENGLISH,
                directCommitEnglish = false,
                isEmojiSearchActive = false,
                isComposing = false,
                shiftState = ShiftState.LOWER,
                textBeforeCursor = "",
                isUriEditor = true
            )
        )
        assertFalse(
            EnglishAutoCapsPolicy.shouldAutoCapitalize(
                enabled = true,
                currentMode = InputMode.ENGLISH,
                directCommitEnglish = false,
                isEmojiSearchActive = false,
                isComposing = false,
                shiftState = ShiftState.LOWER,
                textBeforeCursor = "Hello. ",
                isUriEditor = true
            )
        )
    }
}
