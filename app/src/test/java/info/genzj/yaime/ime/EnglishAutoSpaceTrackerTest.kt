package info.genzj.yaime.ime

import info.genzj.yaime.keyboard.model.InputMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnglishAutoSpaceTrackerTest {

    @Test
    fun shouldAppendAutoSpaceRespectsModeAndTrailingLetter() {
        assertTrue(
            EnglishPunctuationSpacingPolicy.shouldAppendAutoSpace(
                committedText = "hello",
                currentMode = InputMode.ENGLISH,
                directCommitEnglish = false,
                isEmojiSearchActive = false
            )
        )
        assertTrue(
            EnglishPunctuationSpacingPolicy.shouldAppendAutoSpace(
                committedText = "don't",
                currentMode = InputMode.ENGLISH,
                directCommitEnglish = false,
                isEmojiSearchActive = false
            )
        )
        assertFalse(
            EnglishPunctuationSpacingPolicy.shouldAppendAutoSpace(
                committedText = "don'",
                currentMode = InputMode.ENGLISH,
                directCommitEnglish = false,
                isEmojiSearchActive = false
            )
        )
        assertFalse(
            EnglishPunctuationSpacingPolicy.shouldAppendAutoSpace(
                committedText = "hello1",
                currentMode = InputMode.ENGLISH,
                directCommitEnglish = false,
                isEmojiSearchActive = false
            )
        )
        assertFalse(
            EnglishPunctuationSpacingPolicy.shouldAppendAutoSpace(
                committedText = "hello",
                currentMode = InputMode.LUANXU_17,
                directCommitEnglish = false,
                isEmojiSearchActive = false
            )
        )
        assertFalse(
            EnglishPunctuationSpacingPolicy.shouldAppendAutoSpace(
                committedText = "hello",
                currentMode = InputMode.ENGLISH,
                directCommitEnglish = true,
                isEmojiSearchActive = false
            )
        )
        assertFalse(
            EnglishPunctuationSpacingPolicy.shouldAppendAutoSpace(
                committedText = "hello",
                currentMode = InputMode.ENGLISH,
                directCommitEnglish = false,
                isEmojiSearchActive = true
            )
        )
    }

    @Test
    fun retractTokenClassificationMatchesIssue26Review() {
        val shouldRetract = listOf(
            ",", ".", "?", "!", ":", ";", "…", ")", "]", "}", ">",
            ".com"
        )
        for (token in shouldRetract) {
            assertTrue("Expected retract for $token", EnglishPunctuationSpacingPolicy.shouldRetractAutoSpaceBefore(token))
        }

        val shouldKeepSpace = listOf(
            "(", "[", "{", "<", "（", "【", "《",
            "'", "\"", "‘", "’", "“", "”",
            "%", "-", "—",
            "，", "。", "？", "！", "；", "：", "、", "）", "】", "》", "……",
            "@", "#", "$", "^", "&", "*", "+", "=", "_", "/", "\\", "~", "|",
            " ", "https://", "a"
        )
        for (token in shouldKeepSpace) {
            assertFalse("Expected keep-space for $token", EnglishPunctuationSpacingPolicy.shouldRetractAutoSpaceBefore(token))
        }
    }

    @Test
    fun commitEchoKeepsArmedAndRetractsOnceOnComma() {
        val tracker = AutoSpaceTracker()
        // Typing "hel" at start of field: composing [0, 3], cursor at 3
        tracker.onUpdateSelection(2, 2, 3, 3, 0, 3)

        // Commit candidate "hello "
        tracker.onAutoSpaceCommitted("hello ")
        assertTrue(tracker.isArmed)

        // Delayed pre-commit composing echo should be ignored
        tracker.onUpdateSelection(2, 2, 3, 3, 0, 3)
        assertTrue(tracker.isArmed)

        // Commit echo arrives at cursor 6 (0 + "hello ".length)
        tracker.onUpdateSelection(3, 3, 6, 6, -1, -1)
        assertTrue(tracker.isArmed)

        // Comma consumes and retracts once
        assertTrue(tracker.consumeForDirectCommit(","))
        assertFalse(tracker.isArmed)
        assertFalse(tracker.consumeForDirectCommit(","))
    }

    @Test
    fun midTextCommitEchoUsesCandidatesStartAnchor() {
        val tracker = AutoSpaceTracker()
        // "foo hel bar" -> composing span [4, 7]
        tracker.onUpdateSelection(6, 6, 7, 7, 4, 7)

        tracker.onAutoSpaceCommitted("hello ")
        // Expected cursor = 4 + 6 = 10
        tracker.onUpdateSelection(7, 7, 10, 10, -1, -1)
        assertTrue(tracker.isArmed)

        assertTrue(tracker.consumeForDirectCommit("."))
        assertFalse(tracker.isArmed)
    }

    @Test
    fun externalCursorMoveDisarmsAutoSpace() {
        val tracker = AutoSpaceTracker()
        tracker.onUpdateSelection(0, 0, 3, 3, 0, 3)
        tracker.onAutoSpaceCommitted("hello ")
        tracker.onUpdateSelection(3, 3, 6, 6, -1, -1)
        assertTrue(tracker.isArmed)

        // User moves cursor back to position 2
        tracker.onUpdateSelection(6, 6, 2, 2, -1, -1)
        assertFalse(tracker.isArmed)
        assertFalse(tracker.consumeForDirectCommit(","))
    }

    @Test
    fun unexpectedCommitEchoPositionDisarms() {
        val tracker = AutoSpaceTracker()
        tracker.onUpdateSelection(0, 0, 3, 3, 0, 3)
        tracker.onAutoSpaceCommitted("hello ")

        // Host unexpectedly cleared field to cursor 0 instead of 6
        tracker.onUpdateSelection(3, 3, 0, 0, -1, -1)
        assertFalse(tracker.isArmed)
    }

    @Test
    fun nonCollapsedSelectionDisarms() {
        val tracker = AutoSpaceTracker()
        tracker.onUpdateSelection(0, 0, 3, 3, 0, 3)
        tracker.onAutoSpaceCommitted("hello ")
        tracker.onUpdateSelection(3, 3, 2, 5, -1, -1)
        assertFalse(tracker.isArmed)
    }

    @Test
    fun keepingSymbolDisarmsWithoutRetracting() {
        val tracker = AutoSpaceTracker()
        tracker.onUpdateSelection(0, 0, 3, 3, 0, 3)
        tracker.onAutoSpaceCommitted("hello ")
        tracker.onUpdateSelection(3, 3, 6, 6, -1, -1)

        assertFalse(tracker.consumeForDirectCommit("-"))
        assertFalse(tracker.isArmed)
    }

    @Test
    fun sessionBoundaryAndManualResetDisarm() {
        val tracker = AutoSpaceTracker()
        tracker.onUpdateSelection(0, 0, 3, 3, 0, 3)
        tracker.onAutoSpaceCommitted("hello ")
        assertTrue(tracker.isArmed)

        tracker.reset()
        assertFalse(tracker.isArmed)

        // Re-arm without composing span using cached selection at 3
        tracker.onAutoSpaceCommitted("world ")
        // Expected cursor = 3 + 6 = 9
        tracker.onUpdateSelection(3, 3, 9, 9, -1, -1)
        assertTrue(tracker.isArmed)

        tracker.onSessionBoundary()
        assertFalse(tracker.isArmed)
        assertFalse(tracker.consumeForDirectCommit("."))
    }

    @Test
    fun rapidRetractBeforeEchoStillWorks() {
        val tracker = AutoSpaceTracker()
        tracker.onUpdateSelection(0, 0, 5, 5, 0, 5)
        tracker.onAutoSpaceCommitted("hello ")
        // User immediately taps '.' before host sends onUpdateSelection
        assertTrue(tracker.consumeForDirectCommit("."))
        assertFalse(tracker.isArmed)
    }

    @Test
    fun chainedEllipsisRetractsAndRearmsAcrossEchoes() {
        val tracker = AutoSpaceTracker()
        // Typing "Hey" [0, 3], cursor at 3
        tracker.onUpdateSelection(2, 2, 3, 3, 0, 3)

        // Select candidate "Hey" -> "Hey " (cursor 4)
        tracker.onAutoSpaceCommitted("Hey ")
        tracker.onUpdateSelection(3, 3, 4, 4, -1, -1)
        assertTrue(tracker.isArmed)

        // First '.' -> delete ' ', commit ". " -> "Hey. " (cursor 5)
        tracker.onRetractAndAutoSpaceCommitted(". ", deletedChars = 1)
        tracker.onUpdateSelection(4, 4, 5, 5, -1, -1)
        assertTrue(tracker.isArmed)

        // Second '.' -> delete ' ', commit ". " -> "Hey.. " (cursor 6)
        tracker.onRetractAndAutoSpaceCommitted(". ", deletedChars = 1)
        tracker.onUpdateSelection(5, 5, 6, 6, -1, -1)
        assertTrue(tracker.isArmed)

        // Third '.' -> delete ' ', commit ". " -> "Hey... " (cursor 7)
        tracker.onRetractAndAutoSpaceCommitted(". ", deletedChars = 1)
        tracker.onUpdateSelection(6, 6, 7, 7, -1, -1)
        assertTrue(tracker.isArmed)

        // Moving cursor away still disarms after chained retractions
        tracker.onUpdateSelection(7, 7, 4, 4, -1, -1)
        assertFalse(tracker.isArmed)
    }

    @Test
    fun rapidChainedEllipsisBeforeEchoTracksExpectedCursor() {
        val tracker = AutoSpaceTracker()
        tracker.onUpdateSelection(2, 2, 3, 3, 0, 3)
        tracker.onAutoSpaceCommitted("Hey ") // expected 4
        tracker.onRetractAndAutoSpaceCommitted(". ", deletedChars = 1) // expected 5
        tracker.onRetractAndAutoSpaceCommitted(". ", deletedChars = 1) // expected 6
        tracker.onRetractAndAutoSpaceCommitted(". ", deletedChars = 1) // expected 7

        // Final batched echo lands at cursor 7
        tracker.onUpdateSelection(3, 3, 7, 7, -1, -1)
        assertTrue(tracker.isArmed)

        // Cursor jump to 3 disarms
        tracker.onUpdateSelection(7, 7, 3, 3, -1, -1)
        assertFalse(tracker.isArmed)
    }

    @Test
    fun composingWordPlusPunctuationTracksCombinedExpectedCursor() {
        val tracker = AutoSpaceTracker()
        // "Good" composing [0, 4], cursor at 4
        tracker.onUpdateSelection(3, 3, 4, 4, 0, 4)

        // Commit composing word "Good" followed synchronously by ", "
        tracker.reset()
        tracker.onAutoSpaceCommitted("Good, ")
        assertTrue(tracker.isArmed)

        // Host echo lands at cursor 6 (0 + "Good, ".length)
        tracker.onUpdateSelection(4, 4, 6, 6, -1, -1)
        assertTrue(tracker.isArmed)

        // Follow-up '.' retracts space and advances expected cursor to 7
        tracker.onRetractAndAutoSpaceCommitted(". ", deletedChars = 1)
        tracker.onUpdateSelection(6, 6, 7, 7, -1, -1)
        assertTrue(tracker.isArmed)
    }
}
