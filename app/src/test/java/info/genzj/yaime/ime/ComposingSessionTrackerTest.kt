package info.genzj.yaime.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ComposingSessionTrackerTest {

    @Test
    fun normalTypingEchoesAcknowledgeSpanAndDoNotAutoCommit() {
        val tracker = ComposingSessionTracker()
        tracker.onComposingWrittenByIme()
        assertTrue(tracker.isComposingActive)
        assertFalse(tracker.composingSpanAcknowledged)

        // First key "的" at [0, 1], cursor at 1
        assertEquals(
            SelectionUpdateAction.IGNORE,
            tracker.onUpdateSelection(0, 0, 1, 1, 0, 1, isEmojiSearchActive = false)
        )
        assertTrue(tracker.isComposingActive)
        assertTrue(tracker.composingSpanAcknowledged)

        // Second key updates composing span to "听说" at [0, 2], cursor at 2
        tracker.onComposingWrittenByIme()
        assertEquals(
            SelectionUpdateAction.IGNORE,
            tracker.onUpdateSelection(1, 1, 2, 2, 0, 2, isEmojiSearchActive = false)
        )
        assertTrue(tracker.isComposingActive)
    }

    @Test
    fun staleMinusOneCallbackBeforeAckIsIgnoredSoFirstKeyIsNotDropped() {
        val tracker = ComposingSessionTracker()
        tracker.onComposingWrittenByIme()

        // Delayed pre-composing callback arrives before first setComposingText echo
        assertEquals(
            SelectionUpdateAction.IGNORE,
            tracker.onUpdateSelection(0, 0, 0, 0, -1, -1, isEmojiSearchActive = false)
        )
        assertTrue(tracker.isComposingActive)
        assertFalse(tracker.composingSpanAcknowledged)

        // Next callback acknowledges the composing span normally
        assertEquals(
            SelectionUpdateAction.IGNORE,
            tracker.onUpdateSelection(0, 0, 1, 1, 0, 1, isEmojiSearchActive = false)
        )
        assertTrue(tracker.composingSpanAcknowledged)
    }

    @Test
    fun externalCursorMoveBeforeInsideAfterOrSelectionTriggersFinishComposing() {
        // Text: "甲乙听说丙丁", composing span [2, 4] ("听说"), cursor at 4
        val moveCases = listOf(
            // Move before composing span (pos 0, pos 2)
            Triple(0, 0, "before start"),
            Triple(2, 2, "at span start"),
            // Move inside composing span (pos 3)
            Triple(3, 3, "inside span"),
            // Move after composing span (pos 5, pos 6)
            Triple(5, 5, "after span"),
            // Drag text selection covering part or all of span
            Triple(1, 4, "selection range ending at span end"),
            Triple(4, 6, "selection range starting at span end")
        )

        for ((selStart, selEnd, label) in moveCases) {
            val tracker = ComposingSessionTracker()
            tracker.onComposingWrittenByIme()
            assertEquals(
                SelectionUpdateAction.IGNORE,
                tracker.onUpdateSelection(2, 2, 4, 4, 2, 4, isEmojiSearchActive = false)
            )
            val beforeGen = tracker.composingGeneration

            assertEquals(
                "Case '$label' should trigger FINALIZE_WITH_FINISH_COMPOSING",
                SelectionUpdateAction.FINALIZE_WITH_FINISH_COMPOSING,
                tracker.onUpdateSelection(4, 4, selStart, selEnd, 2, 4, isEmojiSearchActive = false)
            )
            assertFalse("Case '$label' must reset isComposingActive", tracker.isComposingActive)
            assertFalse("Case '$label' must reset composingSpanAcknowledged", tracker.composingSpanAcknowledged)
            assertTrue("Case '$label' must bump composingGeneration", tracker.composingGeneration > beforeGen)

            // Re-entrant callback immediately following finishComposingText() must be ignored
            assertEquals(
                "Re-entrant callback for '$label' must be ignored",
                SelectionUpdateAction.IGNORE,
                tracker.onUpdateSelection(selStart, selEnd, selStart, selEnd, -1, -1, isEmojiSearchActive = false)
            )
        }
    }

    @Test
    fun webViewOrAppClearStrippingSpanAfterAckTriggersRimeOnlyFinalize() {
        val tracker = ComposingSessionTracker()
        tracker.onComposingWrittenByIme()
        assertEquals(
            SelectionUpdateAction.IGNORE,
            tracker.onUpdateSelection(0, 0, 2, 2, 0, 2, isEmojiSearchActive = false)
        )

        // Editor strips composing span (e.g. WebView tap or chat app EditText.setText(""))
        assertEquals(
            SelectionUpdateAction.FINALIZE_RIME_ONLY,
            tracker.onUpdateSelection(2, 2, 0, 0, -1, -1, isEmojiSearchActive = false)
        )
        assertFalse(tracker.isComposingActive)

        // Duplicate callback is ignored
        assertEquals(
            SelectionUpdateAction.IGNORE,
            tracker.onUpdateSelection(0, 0, 0, 0, -1, -1, isEmojiSearchActive = false)
        )
    }

    @Test
    fun imeClearedComposingSuppressesSubsequentCallbackAndImmediateNextKey() {
        val tracker = ComposingSessionTracker()
        tracker.onComposingWrittenByIme()
        tracker.onUpdateSelection(0, 0, 2, 2, 0, 2, isEmojiSearchActive = false)

        // IME commits via Space
        tracker.onComposingClearedByIme()
        assertFalse(tracker.isComposingActive)
        assertFalse(tracker.composingSpanAcknowledged)

        // User rapidly presses next key before old (-1, -1) IPC arrives
        tracker.onComposingWrittenByIme()
        assertEquals(
            SelectionUpdateAction.IGNORE,
            tracker.onUpdateSelection(2, 2, 2, 2, -1, -1, isEmojiSearchActive = false)
        )
        assertTrue(tracker.isComposingActive)
    }

    @Test
    fun emojiSearchIgnoresAllSelectionUpdates() {
        val tracker = ComposingSessionTracker()
        tracker.onComposingWrittenByIme()
        tracker.onUpdateSelection(0, 0, 2, 2, 0, 2, isEmojiSearchActive = false)

        assertEquals(
            SelectionUpdateAction.IGNORE,
            tracker.onUpdateSelection(2, 2, 0, 0, 0, 2, isEmojiSearchActive = true)
        )
        assertEquals(
            SelectionUpdateAction.IGNORE,
            tracker.onUpdateSelection(2, 2, 0, 0, -1, -1, isEmojiSearchActive = true)
        )
    }

    @Test
    fun lifecycleTransitionsAdvanceSessionIdsAndInvalidatePriorTokens() {
        val tracker = ComposingSessionTracker()
        val tokenA = tracker.captureToken()
        assertTrue(tracker.isSameInputSession(tokenA))
        assertTrue(tracker.isCurrentGeneration(tokenA))

        tracker.onComposingWrittenByIme()
        assertTrue(tracker.onFinishInput())
        assertFalse(tracker.isSameInputSession(tokenA))
        assertFalse(tracker.isCurrentGeneration(tokenA))
        assertFalse(tracker.isComposingActive)

        val tokenB = tracker.captureToken()
        // Restarting same editor keeps inputSessionId but bumps composingGeneration and resets active composing
        tracker.onComposingWrittenByIme()
        assertTrue(tracker.onStartInput(restarting = true))
        assertTrue(tracker.isSameInputSession(tokenB))
        assertFalse(tracker.isCurrentGeneration(tokenB))

        // Non-restarting onStartInput (switching to another editor) bumps inputSessionId
        val sessionBeforeSwitch = tracker.inputSessionId
        assertFalse(tracker.onStartInput(restarting = false))
        assertNotEquals(sessionBeforeSwitch, tracker.inputSessionId)

        // onFinishInputView also bumps inputSessionId and clears active composing
        tracker.onComposingWrittenByIme()
        val sessionBeforeHide = tracker.inputSessionId
        assertTrue(tracker.onFinishInputView())
        assertNotEquals(sessionBeforeHide, tracker.inputSessionId)
        assertFalse(tracker.isComposingActive)
    }

    @Test
    fun externalResetGenerationDistinguishesImeCommitFromExternalCursorMove() {
        val tracker = ComposingSessionTracker()
        tracker.onComposingWrittenByIme()
        tracker.onUpdateSelection(0, 0, 2, 2, 0, 2, isEmojiSearchActive = false)

        // Rapid key pressed right after Space: IME commit bumps composingGeneration but NOT externalResetGeneration
        val rapidKeyToken = tracker.captureToken()
        tracker.onComposingClearedByIme()
        assertFalse(tracker.isCurrentGeneration(rapidKeyToken))
        assertTrue(tracker.isUninterruptedByExternalEvent(rapidKeyToken))

        // External cursor move bumps externalResetGeneration so stale pre-move keystrokes are rejected
        tracker.onComposingWrittenByIme()
        tracker.onUpdateSelection(2, 2, 4, 4, 2, 4, isEmojiSearchActive = false)
        val preMoveToken = tracker.captureToken()
        assertEquals(
            SelectionUpdateAction.FINALIZE_WITH_FINISH_COMPOSING,
            tracker.onUpdateSelection(4, 4, 0, 0, 2, 4, isEmojiSearchActive = false)
        )
        assertFalse(tracker.isUninterruptedByExternalEvent(preMoveToken))
    }
}
