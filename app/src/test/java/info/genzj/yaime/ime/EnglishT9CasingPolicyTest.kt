package info.genzj.yaime.ime

import info.genzj.yaime.keyboard.model.ShiftState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnglishT9CasingPolicyTest {

    @Test
    fun firstLetterAfterShiftLatchesWordShiftedAndExtinguishesShiftKey() {
        val first = EnglishT9CasingPolicy.onLetterKeyPressed(
            isComposing = false,
            shiftState = ShiftState.SHIFTED,
            wordCasing = ShiftState.LOWER
        )
        assertEquals(ShiftState.SHIFTED, first.wordCasing)
        assertTrue(first.consumeSingleShift)

        // Subsequent letters keep the word shifted while Shift key remains LOWER
        val second = EnglishT9CasingPolicy.onLetterKeyPressed(
            isComposing = true,
            shiftState = ShiftState.LOWER,
            wordCasing = first.wordCasing
        )
        assertEquals(ShiftState.SHIFTED, second.wordCasing)
        assertFalse(second.consumeSingleShift)

        assertEquals(
            ShiftState.SHIFTED,
            EnglishT9CasingPolicy.resolveEffectiveCasing(ShiftState.LOWER, second.wordCasing)
        )
        assertEquals(
            "Test",
            InlineComposingPreviewPolicy.applyEnglishCasing(
                "test",
                EnglishT9CasingPolicy.resolveEffectiveCasing(ShiftState.LOWER, second.wordCasing)
            )
        )
    }

    @Test
    fun capsLockUpgradesAndLowerExitRevertsMidComposition() {
        // Start lowercase word
        val start = EnglishT9CasingPolicy.onLetterKeyPressed(
            isComposing = false,
            shiftState = ShiftState.LOWER,
            wordCasing = ShiftState.LOWER
        )
        assertEquals(ShiftState.LOWER, start.wordCasing)
        assertFalse(start.consumeSingleShift)

        // Single-tap mid-word does not alter latched word casing (keeps current behavior)
        val afterSingleShift = EnglishT9CasingPolicy.onShiftStateChanged(
            newShiftState = ShiftState.SHIFTED,
            previousWordCasing = start.wordCasing,
            isComposing = true
        )
        assertEquals(ShiftState.LOWER, afterSingleShift)
        assertFalse(
            EnglishT9CasingPolicy.shouldUppercaseCandidates(
                isEnglishT9 = true,
                isEmojiSearchActive = false,
                effectiveCasing = EnglishT9CasingPolicy.resolveEffectiveCasing(ShiftState.SHIFTED, afterSingleShift)
            )
        )

        // Double-tap / long-press enters CAPS_LOCK mid-word -> whole word & candidates uppercase
        val afterCaps = EnglishT9CasingPolicy.onShiftStateChanged(
            newShiftState = ShiftState.CAPS_LOCK,
            previousWordCasing = afterSingleShift,
            isComposing = true
        )
        assertEquals(ShiftState.CAPS_LOCK, afterCaps)
        val capsEffective = EnglishT9CasingPolicy.resolveEffectiveCasing(ShiftState.CAPS_LOCK, afterCaps)
        assertEquals(ShiftState.CAPS_LOCK, capsEffective)
        assertTrue(
            EnglishT9CasingPolicy.shouldUppercaseCandidates(
                isEnglishT9 = true,
                isEmojiSearchActive = false,
                effectiveCasing = capsEffective
            )
        )
        assertFalse(
            EnglishT9CasingPolicy.shouldUppercaseCandidates(
                isEnglishT9 = false,
                isEmojiSearchActive = false,
                effectiveCasing = capsEffective
            )
        )
        assertFalse(
            EnglishT9CasingPolicy.shouldUppercaseCandidates(
                isEnglishT9 = true,
                isEmojiSearchActive = true,
                effectiveCasing = capsEffective
            )
        )

        // Exiting CAPS_LOCK mid-word reverts word and candidates to lowercase
        val afterExitCaps = EnglishT9CasingPolicy.onShiftStateChanged(
            newShiftState = ShiftState.LOWER,
            previousWordCasing = afterCaps,
            isComposing = true
        )
        assertEquals(ShiftState.LOWER, afterExitCaps)
        assertEquals(
            ShiftState.LOWER,
            EnglishT9CasingPolicy.resolveEffectiveCasing(ShiftState.LOWER, afterExitCaps)
        )
    }

    @Test
    fun capsLockAtWordStartDoesNotConsumeShiftAndKeepsWordCaps() {
        val first = EnglishT9CasingPolicy.onLetterKeyPressed(
            isComposing = false,
            shiftState = ShiftState.CAPS_LOCK,
            wordCasing = ShiftState.LOWER
        )
        assertEquals(ShiftState.CAPS_LOCK, first.wordCasing)
        assertFalse(first.consumeSingleShift)
        assertEquals(
            ShiftState.CAPS_LOCK,
            EnglishT9CasingPolicy.resolveEffectiveCasing(ShiftState.CAPS_LOCK, first.wordCasing)
        )
    }

    @Test
    fun idleShiftChangeResetsWordCasingToLower() {
        assertEquals(
            ShiftState.LOWER,
            EnglishT9CasingPolicy.onShiftStateChanged(
                newShiftState = ShiftState.CAPS_LOCK,
                previousWordCasing = ShiftState.SHIFTED,
                isComposing = false
            )
        )
    }
}
