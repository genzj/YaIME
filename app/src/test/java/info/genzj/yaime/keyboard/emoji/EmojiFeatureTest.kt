package info.genzj.yaime.keyboard.emoji

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File

class EmojiFeatureTest {

    companion object {
        private lateinit var entries: List<EmojiEntry>
        private lateinit var engine: EmojiSearchEngine

        @JvmStatic
        @BeforeClass
        fun loadRimeIceEmojiMap() {
            val candidates = listOf(
                File("rime-data/upstream-rime-ice/others/emoji-map.txt"),
                File("../rime-data/upstream-rime-ice/others/emoji-map.txt")
            )
            val file = candidates.firstOrNull { it.isFile }
                ?: error("Could not locate rime-data/upstream-rime-ice/others/emoji-map.txt from ${File(".").absolutePath}")

            entries = file.inputStream().use { EmojiCatalogParser.parse(it) }
            engine = EmojiSearchEngine(entries)
        }
    }

    @Test
    fun parserLoadsRimeIceCatalogWithAllCategoriesAndNoDuplicates() {
        assertTrue("Expected >1700 emojis from Rime-ICE, got ${entries.size}", entries.size > 1700)
        assertEquals("Entries should be deduplicated by emoji string", entries.size, entries.map { it.emoji }.toSet().size)

        for (cat in EmojiCategory.entries) {
            if (cat == EmojiCategory.ALL) continue
            val count = entries.count { it.category == cat }
            assertTrue("Category ${cat.id} should be non-empty", count > 0)
        }

        // Non-emoji currency symbols & bare skin-tone modifiers should be skipped
        val allEmojiSet = entries.map { it.emoji }.toSet()
        assertFalse("Currency symbol ¥ should not be in Emoji catalog", "¥" in allEmojiSet)
        assertFalse("Currency symbol HK$ should not be in Emoji catalog", "HK$" in allEmojiSet)
        assertFalse("Bare skin-tone modifier should not be in Emoji catalog", "🏻" in allEmojiSet)

        // Keycap '#' emoji starts with '#' and must NOT be discarded as a comment
        assertTrue("Keycap #️⃣ should be preserved", "#️⃣" in allEmojiSet)
    }

    @Test
    fun chineseSearchMatchesRimeIceKeywords() {
        assertTopContains("中国", "🇨🇳", topN = 3)
        assertTopContains("笑", "😄", topN = 10)
        assertTopContains("开心", "😄", topN = 5)
        assertTopContains("笑哭", "😂", topN = 5)
        assertTopContains("狗", "🐶", topN = 5)
        assertTopContains("猫", "🐱", topN = 5)
        assertTopContains("咖啡", "☕", topN = 5)
        assertTopContains("火箭", "🚀", topN = 3)
        assertTopContains("生日", "🎂", topN = 5)
        assertTopContains("爱", "❤️", topN = 5)
    }

    @Test
    fun englishSearchMatchesSynonymsUnicodeNamesAndFlagsWithoutSubstringNoise() {
        assertTopContains("smile", "😀", topN = 10)
        assertTopContains("happy", "😄", topN = 10)
        assertTopContains("laugh", "😂", topN = 10)
        assertTopContains("sad", "😢", topN = 10)
        assertTopContains("cry", "😭", topN = 10)
        assertTopContains("dog", "🐶", topN = 5)
        assertTopContains("cat", "🐱", topN = 5)
        assertTopContains("coffee", "☕", topN = 5)
        assertTopContains("car", "🚗", topN = 5)
        assertTopContains("fire", "🔥", topN = 5)
        assertTopContains("heart", "❤️", topN = 5)
        assertTopContains("love", "❤️", topN = 5)
        assertTopContains("rocket", "🚀", topN = 3)
        assertTopContains("pizza", "🍕", topN = 3)
        assertTopContains("gift", "🎁", topN = 5)
        assertTopContains("china", "🇨🇳", topN = 3)
        assertTopContains("usa", "🇺🇸", topN = 3)
        assertTopContains("ok", "👌", topN = 5)

        // Prefix matching works while typing
        assertTopContains("smil", "😀", topN = 10)
        assertTopContains("coff", "☕", topN = 5)
        assertTopContains("rock", "🚀", topN = 5)

        // Word-boundary check: no mid-word false matches (e.g., rain != brain, cat != indicator flag)
        val rainTop = engine.search("rain").take(10).map { it.emoji }
        assertFalse("'rain' must not match brain 🧠 in top results: $rainTop", "🧠" in rainTop)
        val catTop = engine.search("cat").take(10).map { it.emoji }
        assertFalse("'cat' must not match regional flag 🇨🇶: $catTop", "🇨🇶" in catTop)
    }

    @Test
    fun liveRimeCandidatesSurfaceMatchingEmojisBeforeCommit() {
        val cnMatches = engine.search("", liveCandidates = listOf("中国", "中共")).map { it.emoji }
        assertTrue("Live RIME candidate '中国' should surface 🇨🇳, got $cnMatches", cnMatches.firstOrNull() == "🇨🇳")

        val happyMatches = engine.search("", liveCandidates = listOf("开心", "开始")).map { it.emoji }
        assertTrue("Live RIME candidate '开心' should surface 😄, got $happyMatches", "😄" in happyMatches.take(5))
    }

    @Test
    fun frequencyTrackerRanksTop10WithRecencyTieBreakAndPersistsCleanly() {
        val tracker = EmojiFrequencyTracker()

        val initial = tracker.getTopEmojis()
        assertEquals(10, initial.size)
        assertEquals(EmojiFrequencyTracker.DEFAULT_FREQUENT_EMOJIS, initial)

        // Newly used emoji rises to #1, still 10 unique emojis
        tracker.recordUsage("🚀")
        val afterRocket = tracker.getTopEmojis()
        assertEquals(10, afterRocket.size)
        assertEquals(10, afterRocket.toSet().size)
        assertEquals("🚀", afterRocket[0])

        // Higher count beats lower count; recency breaks ties
        tracker.recordUsage("🐼")
        tracker.recordUsage("🐼")
        tracker.recordUsage("🍕")
        val ranked = tracker.getTopEmojis()
        assertEquals("🐼", ranked[0]) // count 2
        assertEquals("🍕", ranked[1]) // count 1, more recent than 🚀
        assertEquals("🚀", ranked[2]) // count 1, older
        assertEquals(10, ranked.size)
        assertEquals(10, ranked.toSet().size)

        // Using a default emoji promotes it without duplicating
        tracker.recordUsage("🔥")
        tracker.recordUsage("🔥")
        tracker.recordUsage("🔥")
        val afterDefault = tracker.getTopEmojis()
        assertEquals("🔥", afterDefault[0])
        assertEquals(10, afterDefault.size)
        assertEquals(10, afterDefault.toSet().size)

        // Serialization round-trip preserves exact ranking
        val serialized = tracker.serialize()
        val restored = EmojiFrequencyTracker()
        restored.loadSerialized(serialized)
        assertEquals(afterDefault, restored.getTopEmojis())
        assertEquals(tracker.frequencyMap(), restored.frequencyMap())

        restored.clear()
        assertEquals(EmojiFrequencyTracker.DEFAULT_FREQUENT_EMOJIS, restored.getTopEmojis())
    }

    private fun assertTopContains(query: String, expectedEmoji: String, topN: Int) {
        val results = engine.search(query).take(topN).map { it.emoji }
        assertTrue(
            "Expected query '$query' top $topN to contain $expectedEmoji, got $results",
            expectedEmoji in results
        )
    }
}
