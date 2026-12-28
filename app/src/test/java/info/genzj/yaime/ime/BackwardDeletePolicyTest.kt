package info.genzj.yaime.ime

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Unit tests for [BackwardDeletePolicy]'s wrapper contract (null/empty handling, boundary
 * slicing, and defensive fallback). Real Android ICU [android.icu.text.BreakIterator] emoji
 * segmentation is verified on-device in AVD E2E (`repeat_space_and_backspace`).
 */
class BackwardDeletePolicyTest {

    @Test
    fun returnsZeroForNullOrEmptyInput() {
        assertEquals(0, BackwardDeletePolicy.computeDeleteLengthBeforeCursor(null) { 0 })
        assertEquals(0, BackwardDeletePolicy.computeDeleteLengthBeforeCursor("") { 0 })
        assertEquals("", BackwardDeletePolicy.deleteLastCluster("") { 0 })
    }

    @Test
    fun computesExactUtf16LengthFromPrecedingBoundary() {
        val sample = "ok🤣👨‍👩‍👧‍👦"
        val familyStart = "ok🤣".length
        assertEquals(
            "👨‍👩‍👧‍👦".length,
            BackwardDeletePolicy.computeDeleteLengthBeforeCursor(sample) { familyStart }
        )
        assertEquals(
            "ok🤣",
            BackwardDeletePolicy.deleteLastCluster(sample) { familyStart }
        )
        assertEquals(
            "ok",
            BackwardDeletePolicy.deleteLastCluster("ok🤣") { "ok".length }
        )
    }

    @Test
    fun fallsBackToCodePointLengthWhenBoundaryIsDoneOrOutOfRange() {
        // DONE (-1) on surrogate pair -> deletes full 2 UTF-16 chars (never leaves orphan surrogate)
        assertEquals(2, BackwardDeletePolicy.computeDeleteLengthBeforeCursor("hi🤣") { -1 })
        assertEquals("hi", BackwardDeletePolicy.deleteLastCluster("hi🤣") { -1 })

        // Out-of-range boundary >= length -> falls back to code point length
        assertEquals(1, BackwardDeletePolicy.computeDeleteLengthBeforeCursor("abc") { 3 })
        assertEquals("ab", BackwardDeletePolicy.deleteLastCluster("abc") { 99 })
    }
}
