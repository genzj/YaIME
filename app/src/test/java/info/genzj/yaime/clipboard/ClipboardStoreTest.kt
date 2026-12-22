package info.genzj.yaime.clipboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardStoreTest {

    @Test
    fun activeOrdersNewestFirstAndDeduplicatesByContent() {
        val store = ClipboardStore()
        store.addToActive("alpha", 1_000L)
        store.addToActive("beta", 2_000L)
        store.addToActive("gamma", 3_000L)

        assertEquals(listOf("gamma", "beta", "alpha"), store.snapshot().active.map { it.text })

        // Duplicate content bumps existing record to top with updated timestamp
        val originalAlphaId = store.snapshot().active.last().id
        val bumped = store.addToActive("alpha", 4_000L)
        assertNotNull(bumped)
        assertEquals(originalAlphaId, bumped!!.id)
        assertEquals(4_000L, bumped.timestampMs)
        assertEquals(listOf("alpha", "gamma", "beta"), store.snapshot().active.map { it.text })
    }

    @Test
    fun activeCapsAt30ItemsAndEvictsOldestOnlyForNewContent() {
        val store = ClipboardStore()
        for (i in 1..30) {
            store.addToActive("item-$i", i * 1_000L)
        }
        assertEquals(30, store.snapshot().active.size)
        assertEquals("item-30", store.snapshot().active.first().text)
        assertEquals("item-1", store.snapshot().active.last().text)

        // Re-copying existing item at capacity bumps it without evicting item-1
        store.addToActive("item-5", 31_000L)
        assertEquals(30, store.snapshot().active.size)
        assertEquals("item-5", store.snapshot().active.first().text)
        assertEquals("item-1", store.snapshot().active.last().text)

        // Adding 31st unique item evicts the oldest (item-1)
        store.addToActive("item-31", 32_000L)
        assertEquals(30, store.snapshot().active.size)
        assertEquals("item-31", store.snapshot().active.first().text)
        assertTrue(store.snapshot().active.none { it.text == "item-1" })
        assertEquals("item-2", store.snapshot().active.last().text)
    }

    @Test
    fun pinAndUnpinFollowOrderingAndTimestampRules() {
        val store = ClipboardStore()
        val first = store.addToActive("one", 1_000L)!!
        val second = store.addToActive("two", 2_000L)!!
        store.addToActive("three", 3_000L)

        // Pin "one" at 5_000, then "two" at 6_000 -> pinned sorted by pinned time descending
        val pinnedOne = store.pinActiveItem(first.id, 5_000L)!!
        val pinnedTwo = store.pinActiveItem(second.id, 6_000L)!!
        assertEquals(listOf("three"), store.snapshot().active.map { it.text })
        assertEquals(listOf("two", "one"), store.snapshot().pinned.map { it.text })
        assertEquals(6_000L, pinnedTwo.timestampMs)

        // Unpin "one" at 10_000 -> enters active as newest (timestamp = 10_000), ignoring original 1_000 and pin 5_000
        val unpinned = store.unpinItem(pinnedOne.id, 10_000L)!!
        assertEquals(10_000L, unpinned.timestampMs)
        assertEquals(listOf("one", "three"), store.snapshot().active.map { it.text })
        assertEquals(listOf("two"), store.snapshot().pinned.map { it.text })
    }

    @Test
    fun unpinDeduplicatesAgainstActiveAndEnforces30Cap() {
        val store = ClipboardStore()
        for (i in 1..30) {
            store.addToActive("item-$i", i * 1_000L)
        }
        val pinnedDup = store.addToPinned("item-10", 500L)!!
        val pinnedNew = store.addToPinned("brand-new", 600L)!!

        // Unpinning duplicate content already in active promotes it without eviction
        store.unpinItem(pinnedDup.id, 40_000L)
        assertEquals(30, store.snapshot().active.size)
        assertEquals("item-10", store.snapshot().active.first().text)
        assertEquals("item-1", store.snapshot().active.last().text)

        // Unpinning unique item when active has 30 evicts oldest (item-1)
        store.unpinItem(pinnedNew.id, 41_000L)
        assertEquals(30, store.snapshot().active.size)
        assertEquals("brand-new", store.snapshot().active.first().text)
        assertTrue(store.snapshot().active.none { it.text == "item-1" })
    }

    @Test
    fun pinnedHasNoCapacityCap() {
        val store = ClipboardStore()
        for (i in 1..60) {
            val active = store.addToActive("p-$i", i * 1_000L)!!
            store.pinActiveItem(active.id, i * 1_000L + 500L)
        }
        assertEquals(0, store.snapshot().active.size)
        assertEquals(60, store.snapshot().pinned.size)
        assertEquals("p-60", store.snapshot().pinned.first().text)
        assertEquals("p-1", store.snapshot().pinned.last().text)
    }

    @Test
    fun deleteActiveRemovesOnlyMatchingItem() {
        val store = ClipboardStore()
        val a = store.addToActive("keep", 1_000L)!!
        val b = store.addToActive("drop", 2_000L)!!

        val deleted = store.deleteActiveItem(b.id)
        assertEquals("drop", deleted?.text)
        assertEquals(listOf(a.text), store.snapshot().active.map { it.text })
        assertNull(store.deleteActiveItem("nonexistent"))
    }

    @Test
    fun clearActiveRemovesAllActivePreservesPinnedAndObservedSignature() {
        val store = ClipboardStore()
        store.addToActive("a1", 1_000L)
        store.addToActive("a2", 2_000L)
        store.addToPinned("p1", 3_000L)
        store.addToPinned("p2", 4_000L)
        store.setLastObservedSignature(9_999L, "a2")

        val removed = store.clearActive()
        assertEquals(listOf("a2", "a1"), removed.map { it.text })
        assertTrue(store.snapshot().active.isEmpty())
        assertEquals(listOf("p2", "p1"), store.snapshot().pinned.map { it.text })
        assertEquals(9_999L, store.lastObservedClipTs)
        assertEquals("a2", store.lastObservedClipText)

        // Calling clearActive when already empty is a clean no-op
        assertTrue(store.clearActive().isEmpty())
        assertEquals(2, store.snapshot().pinned.size)
    }

    @Test
    fun ttlPurgeRemovesOnlyExpiredActiveEntriesAndNeverPinned() {
        val store = ClipboardStore()
        val now = 100L * ClipboardStore.DAY_MS

        store.addToActive("expired-8d", now - 8L * ClipboardStore.DAY_MS - 1L)
        store.addToActive("boundary-7d", now - 7L * ClipboardStore.DAY_MS)
        store.addToActive("fresh-2d", now - 2L * ClipboardStore.DAY_MS)
        store.addToPinned("pinned-90d", now - 90L * ClipboardStore.DAY_MS)

        val removed = store.purgeExpiredActive(ttlDays = 7, nowMs = now)
        assertEquals(listOf("expired-8d"), removed.map { it.text })
        assertEquals(listOf("fresh-2d", "boundary-7d"), store.snapshot().active.map { it.text })
        assertEquals(listOf("pinned-90d"), store.snapshot().pinned.map { it.text })
    }

    @Test
    fun blankAndOversizedInputsAreIgnored() {
        val store = ClipboardStore()
        assertNull(store.addToActive("", 1_000L))
        assertNull(store.addToActive("   \n\t  ", 2_000L))
        assertNull(store.addToActive("x".repeat(ClipboardStore.MAX_ENTRY_CHARS + 1), 3_000L))
        assertTrue(store.snapshot().active.isEmpty())
    }

    @Test
    fun serializerRoundTripsComplexMultilineUnicodeAndRecoversFromCorruption() {
        val store = ClipboardStore()
        val multiline = "第一行\t制表符\n第二行 \"quotes\" \\ backslash\r\n😀🚀🇨🇳"
        store.addToActive("simple", 1_000L)
        store.addToActive(multiline, 2_000L)
        val pinned = store.addToPinned("pinned\nwith\nlines", 3_000L)!!
        store.setLastObservedSignature(9_876_543L, multiline)

        val encoded = store.serialize()
        val restored = ClipboardStore()
        restored.loadSerialized(encoded)

        assertEquals(listOf(multiline, "simple"), restored.snapshot().active.map { it.text })
        assertEquals(listOf(pinned.text), restored.snapshot().pinned.map { it.text })
        assertEquals(9_876_543L, restored.lastObservedClipTs)
        assertEquals(multiline, restored.lastObservedClipText)

        // Truncated/corrupted payload should not throw
        val damaged = ClipboardStore()
        damaged.loadSerialized(encoded.take(encoded.length / 2))
        assertTrue(damaged.snapshot().active.size <= 2)
    }

    @Test
    fun quickPasteControllerHandlesSensitiveDuplicatesAndLifecycle() {
        val ctrl = QuickPasteController()

        // Sensitive clip is completely ignored
        assertEquals(
            ClipObservationResult.Ignored,
            ctrl.onSystemClipObserved(ClipboardSystemClip("s3cr3t", 1_000L, isSensitive = true), 1_000L)
        )
        assertNull(ctrl.currentText)

        // Blank clip is ignored
        assertEquals(
            ClipObservationResult.Ignored,
            ctrl.onSystemClipObserved(ClipboardSystemClip("   ", 1_100L, isSensitive = false), 1_100L)
        )
        assertNull(ctrl.currentText)

        // Normal clip arms Quick Paste
        val accepted = ctrl.onSystemClipObserved(ClipboardSystemClip("hello world", 2_000L), 2_000L)
        assertTrue(accepted is ClipObservationResult.Accepted)
        assertEquals("hello world", ctrl.currentText)

        // Re-reading identical (timestamp, text) on IME re-show is deduplicated
        assertEquals(
            ClipObservationResult.Duplicate,
            ctrl.onSystemClipObserved(ClipboardSystemClip("hello world", 2_000L), 5_000L)
        )
        assertEquals("hello world", ctrl.currentText)

        // Consuming for paste clears Quick Paste
        assertEquals("hello world", ctrl.consumeForPaste())
        assertNull(ctrl.currentText)

        // Re-reading the SAME clip after paste does NOT re-arm Quick Paste
        assertEquals(
            ClipObservationResult.Duplicate,
            ctrl.onSystemClipObserved(ClipboardSystemClip("hello world", 2_000L), 6_000L)
        )
        assertNull(ctrl.currentText)

        // Copying the SAME text again with a NEW timestamp DOES re-arm Quick Paste
        assertTrue(
            ctrl.onSystemClipObserved(ClipboardSystemClip("hello world", 7_000L), 7_000L)
                is ClipObservationResult.Accepted
        )
        assertEquals("hello world", ctrl.currentText)

        // Deleting matching active item clears Quick Paste
        ctrl.onActiveEntriesRemoved(listOf("hello world"))
        assertNull(ctrl.currentText)
    }

    @Test
    fun formattingHelpersProduceCleanUiStrings() {
        assertEquals(
            "hello world next",
            ClipboardStore.formatQuickPastePreview("  hello\n\tworld\r\n  next  ")
        )
        assertEquals(
            "line1\nline2",
            ClipboardStore.formatCardPreview("  line1\r\nline2  ")
        )
    }
}
