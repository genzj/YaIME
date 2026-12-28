package info.genzj.yaime.ime

import info.genzj.yaime.keyboard.emoji.EmojiCatalogParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BackwardDeletePolicyTest {

    private fun backspaceOnce(text: String): String {
        val len = BackwardDeletePolicy.computeDeleteLengthBeforeCursor(text)
        return text.dropLast(len)
    }

    @Test
    fun deletesSurrogatePairEmojiInOneBackspace() {
        assertEquals("", backspaceOnce("🤣"))
        assertEquals("hi", backspaceOnce("hi🤣"))
        assertEquals("😀", backspaceOnce("😀🤣"))
    }

    @Test
    fun deletesCompositeEmojisInOneBackspace() {
        // Variation selector (❤️ = U+2764 + U+FE0F)
        assertEquals("a", backspaceOnce("a❤️"))
        // Skin-tone modifier (👍🏽 = U+1F44D + U+1F3FD)
        assertEquals("a", backspaceOnce("a👍🏽"))
        // Keycap sequence (1️⃣ = '1' + U+FE0F + U+20E3)
        assertEquals("a", backspaceOnce("a1️⃣"))
        // Multi-part ZWJ family (👨‍👩‍👧‍👦)
        assertEquals("a", backspaceOnce("a👨‍👩‍👧‍👦"))
        // ZWJ + skin tone + variation selector (🏃🏽‍♀️)
        assertEquals("a", backspaceOnce("a🏃🏽‍♀️"))
        // ZWJ heart on fire (❤️‍🔥)
        assertEquals("a", backspaceOnce("a❤️‍🔥"))
        // Regional indicator flags (🇨🇳, and adjacent flags 🇺🇸🇨🇳)
        assertEquals("", backspaceOnce("🇨🇳"))
        assertEquals("🇺🇸", backspaceOnce("🇺🇸🇨🇳"))
        assertEquals("a", backspaceOnce("a🇺🇸"))
        // Tag sequence flag (🏴󠁧󠁢󠁥󠁮󠁧󠁿)
        assertEquals("a", backspaceOnce("a🏴󠁧󠁢󠁥󠁮󠁧󠁿"))
    }

    @Test
    fun deletesNormalCharsCombiningMarksAndCrLfCorrectly() {
        assertEquals("ab", backspaceOnce("abc"))
        assertEquals("中", backspaceOnce("中国"))
        assertEquals("a", backspaceOnce("ae\u0301"))
        assertEquals("line", backspaceOnce("line\r\n"))
        assertEquals("a ", backspaceOnce("a 🏽"))
        assertEquals(0, BackwardDeletePolicy.computeDeleteLengthBeforeCursor(""))
        assertEquals(0, BackwardDeletePolicy.computeDeleteLengthBeforeCursor(null))
    }

    @Test
    fun deletesEveryBundledRimeIceEmojiInOneBackspace() {
        val candidates = listOf(
            File("rime-data/upstream-rime-ice/others/emoji-map.txt"),
            File("../rime-data/upstream-rime-ice/others/emoji-map.txt")
        )
        val emojiFile = candidates.firstOrNull { it.exists() }
        assertTrue("Expected upstream-rime-ice/others/emoji-map.txt to exist", emojiFile != null)

        val entries = emojiFile!!.inputStream().use { EmojiCatalogParser.parse(it) }
        assertTrue("Expected hundreds of bundled emojis, got ${entries.size}", entries.size > 500)

        for (entry in entries) {
            val emoji = entry.emoji
            val after = backspaceOnce("prefix$emoji")
            assertEquals(
                "Emoji '${entry.emoji}' (${emoji.codePoints().toArray().joinToString(" ") { "U+%04X".format(it) }}) must delete cleanly in 1 backspace",
                "prefix",
                after
            )
        }
    }
}
