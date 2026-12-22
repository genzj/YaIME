package info.genzj.yaime.keyboard.layouts

import info.genzj.yaime.keyboard.model.KeyAction
import info.genzj.yaime.keyboard.model.KeyboardLayout
import info.genzj.yaime.keyboard.model.LanguageIndicatorState
import info.genzj.yaime.keyboard.model.ShiftState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutIntegrityTest {

    private val expectedLuanxu17Codes = "hszbxmldywjncqgft".toSet()

    @Test
    fun luanxu17UniformHasAll17CanonicalCodesAndValidBounds() {
        val layoutWithHints = Luanxu17Layouts.buildUniform6Col(showFinalsHint = true)
        assertValidBounds(layoutWithHints)
        assertAll17CodesPresent(layoutWithHints)

        val rimeKeys = layoutWithHints.keys.filter { it.primaryAction is KeyAction.RimeKey }
        assertTrue(rimeKeys.all { !it.secondaryLabel.isNullOrEmpty() })

        val layoutNoHints = Luanxu17Layouts.buildUniform6Col(showFinalsHint = false)
        val noHintRimeKeys = layoutNoHints.keys.filter { it.primaryAction is KeyAction.RimeKey }
        assertTrue(noHintRimeKeys.all { it.secondaryLabel == null })

        assertLuanxuLongPressCoversAll26UpperAndLowerLetters(layoutWithHints)
        val uniformSpace = layoutWithHints.keys.first { it.id == "lx_space" }
        assertEquals(KeyAction.ToggleLanguage, uniformSpace.longPressAction)
        assertEquals("拼音", uniformSpace.secondaryLabel)
    }

    @Test
    fun luanxu17Split3x3HasAll17CanonicalCodesAndCenterPunctuation() {
        val layout = Luanxu17Layouts.buildSplit3x3(showFinalsHint = true)
        assertValidBounds(layout)
        assertAll17CodesPresent(layout)
        assertLuanxuLongPressCoversAll26UpperAndLowerLetters(layout)
        val splitSpace = layout.keys.first { it.id == "lx_split_space" }
        assertEquals(KeyAction.ToggleLanguage, splitSpace.longPressAction)
        assertEquals("拼音", splitSpace.secondaryLabel)

        val centerPuncts = layout.keys.filter { it.id.startsWith("lx_split_p") }
        assertEquals(4, centerPuncts.size)
        assertNotNull(layout.keys.find { it.primaryAction == KeyAction.OpenSymbols })
    }

    @Test
    fun english26HasAll26LettersAndValidBounds() {
        val lower = EnglishLayouts.buildQwerty26(ShiftState.LOWER)
        assertValidBounds(lower)
        val chars = lower.keys.mapNotNull { (it.primaryAction as? KeyAction.RimeKey)?.rawChar }.toSet()
        assertEquals(('a'..'z').toSet(), chars)
        assertEquals(KeyAction.ToggleCapsLock, lower.keys.first { it.id == "en26_shift" }.longPressAction)
        assertEquals(KeyAction.ToggleLanguage, lower.keys.first { it.id == "en26_space" }.longPressAction)
        assertTrue(lower.showCapsLockLed)
        assertTrue(!lower.capsLockActive)

        val upper = EnglishLayouts.buildQwerty26(ShiftState.CAPS_LOCK, directCommit = true)
        assertTrue(upper.capsLockActive)
        val directTexts = upper.keys
            .filter { it.id.startsWith("en26_") && it.id.length == 6 }
            .mapNotNull { (it.primaryAction as? KeyAction.CommitText)?.text }
            .toSet()
        assertEquals(('A'..'Z').map { it.toString() }.toSet(), directTexts)
    }

    @Test
    fun englishT9HasDigits2To9WithLongPressLetters() {
        val t9 = EnglishLayouts.buildT9(ShiftState.LOWER)
        assertValidBounds(t9)
        val t9Codes = t9.keys.mapNotNull { (it.primaryAction as? KeyAction.RimeKey)?.rawChar }.toSet()
        assertEquals(('2'..'9').toSet(), t9Codes)
        assertEquals(KeyAction.ToggleCapsLock, t9.keys.first { it.id == "ent9_shift" }.longPressAction)
        assertEquals(KeyAction.ToggleLanguage, t9.keys.first { it.id == "ent9_space" }.longPressAction)

        val t9Keys = t9.keys.filter { it.primaryAction is KeyAction.RimeKey }
        assertTrue(t9Keys.all { it.longPressOptions.size >= 7 })
    }

    private fun assertLuanxuLongPressCoversAll26UpperAndLowerLetters(layout: KeyboardLayout) {
        val singleLetterCommits = layout.keys
            .flatMap { it.longPressOptions }
            .mapNotNull { (it.action as? KeyAction.CommitText)?.text }
            .filter { it.length == 1 && it[0].isLetter() }
            .map { it[0] }
            .toSet()
        for (ch in 'a'..'z') {
            assertTrue("Missing lowercase '$ch' in Luanxu 17 long-press options", ch in singleLetterCommits)
        }
        for (ch in 'A'..'Z') {
            assertTrue("Missing uppercase '$ch' in Luanxu 17 long-press options", ch in singleLetterCommits)
        }
    }

    @Test
    fun numpad9HasDigits0To9AndValidBounds() {
        val num = Numpad9Layout.build()
        assertValidBounds(num)
        val digits = num.keys
            .filter { it.id.startsWith("num_") && it.id.length == 5 }
            .mapNotNull { (it.primaryAction as? KeyAction.CommitText)?.text }
            .toSet()
        assertEquals(('0'..'9').map { it.toString() }.toSet(), digits)
        assertNull(num.keys.find { it.primaryAction is KeyAction.RimeKey })
    }

    @Test
    fun symbolCatalogCategoriesAreNonEmpty() {
        assertTrue(SymbolCatalog.categories.size >= 5)
        assertTrue(SymbolCatalog.categories.all { it.items.isNotEmpty() })
    }

    @Test
    fun allLayoutsWireSharedSymbolKeyToOpenEmojiOnFlickUpDownAndLongPress() {
        val layouts = listOf(
            Luanxu17Layouts.buildUniform6Col(showFinalsHint = true),
            Luanxu17Layouts.buildSplit3x3(showFinalsHint = true),
            EnglishLayouts.buildQwerty26(ShiftState.LOWER),
            EnglishLayouts.buildT9(ShiftState.LOWER),
            Numpad9Layout.build()
        )
        for (layout in layouts) {
            val symKey = layout.keys.firstOrNull { it.primaryAction == KeyAction.OpenSymbols }
            assertNotNull("Layout ${layout.id} must have a Symbol key", symKey)
            assertEquals("Layout ${layout.id} sym flickUp must open Emoji", KeyAction.OpenEmoji, symKey!!.flickUpAction)
            assertEquals("Layout ${layout.id} sym flickDown must open Emoji", KeyAction.OpenEmoji, symKey.flickDownAction)
            assertEquals("Layout ${layout.id} sym longPress must open Emoji", KeyAction.OpenEmoji, symKey.longPressAction)
            assertEquals("😀", symKey.flickUpLabel)
        }
    }

    @Test
    fun chineseAndEnglishLayoutsWire123KeyFlickUpToOpenClipboard() {
        val layouts = listOf(
            Luanxu17Layouts.buildUniform6Col(showFinalsHint = true),
            Luanxu17Layouts.buildSplit3x3(showFinalsHint = true),
            EnglishLayouts.buildQwerty26(ShiftState.LOWER),
            EnglishLayouts.buildT9(ShiftState.LOWER)
        )
        for (layout in layouts) {
            val numKey = layout.keys.firstOrNull { it.primaryLabel == "123" }
            assertNotNull("Layout ${layout.id} must have a 123 key", numKey)
            assertEquals("Layout ${layout.id} 123 flickUp must open Clipboard", KeyAction.OpenClipboard, numKey!!.flickUpAction)
            assertEquals("📋", numKey.flickUpLabel)
        }
    }

    @Test
    fun allLanguageKeysExposeIndicatorFlickUpSettingsAndLongPressMenu() {
        assertEquals("中/En", LanguageKeyFactory.PRIMARY_LABEL)
        val chineseLayouts = listOf(
            Luanxu17Layouts.buildUniform6Col(showFinalsHint = true, isHeightResizeActive = false),
            Luanxu17Layouts.buildSplit3x3(showFinalsHint = true, isHeightResizeActive = false)
        )
        val englishLayouts = listOf(
            EnglishLayouts.buildQwerty26(ShiftState.LOWER, isHeightResizeActive = false),
            EnglishLayouts.buildT9(ShiftState.LOWER, isHeightResizeActive = false)
        )

        for (layout in chineseLayouts) {
            val langKey = layout.keys.firstOrNull { it.primaryAction == KeyAction.ToggleLanguage }
            assertNotNull("Layout ${layout.id} must have a language toggle key", langKey)
            assertEquals(LanguageKeyFactory.PRIMARY_LABEL, langKey!!.primaryLabel)
            assertEquals(LanguageIndicatorState.CHINESE, langKey.languageIndicator)
            assertEquals(LanguageKeyFactory.FLICK_UP_SETTINGS_LABEL, langKey.flickUpLabel)
            assertEquals(KeyAction.OpenSettings, langKey.flickUpAction)
            assertEquals(
                listOf(KeyAction.OpenSettings, KeyAction.ToggleHeightResize),
                langKey.longPressOptions.map { it.action }
            )
            assertEquals(LanguageKeyFactory.OPTION_HEIGHT_RESIZE_LABEL, langKey.longPressOptions[1].label)
        }

        for (layout in englishLayouts) {
            val langKey = layout.keys.firstOrNull { it.primaryAction == KeyAction.ToggleLanguage }
            assertNotNull("Layout ${layout.id} must have a language toggle key", langKey)
            assertEquals(LanguageKeyFactory.PRIMARY_LABEL, langKey!!.primaryLabel)
            assertEquals(LanguageIndicatorState.ENGLISH, langKey.languageIndicator)
            assertEquals(LanguageKeyFactory.FLICK_UP_SETTINGS_LABEL, langKey.flickUpLabel)
            assertEquals(KeyAction.OpenSettings, langKey.flickUpAction)
            assertEquals(
                listOf(KeyAction.OpenSettings, KeyAction.ToggleHeightResize),
                langKey.longPressOptions.map { it.action }
            )
            assertEquals(LanguageKeyFactory.OPTION_HEIGHT_RESIZE_LABEL, langKey.longPressOptions[1].label)
        }

        val activeZh = Luanxu17Layouts.buildUniform6Col(showFinalsHint = true, isHeightResizeActive = true)
            .keys.first { it.id == "lx_lang" }
        val activeEn = EnglishLayouts.buildQwerty26(ShiftState.LOWER, isHeightResizeActive = true)
            .keys.first { it.id == "en26_lang" }
        assertEquals(LanguageKeyFactory.OPTION_HEIGHT_RESIZE_ACTIVE_LABEL, activeZh.longPressOptions[1].label)
        assertEquals(LanguageKeyFactory.OPTION_HEIGHT_RESIZE_ACTIVE_LABEL, activeEn.longPressOptions[1].label)
    }

    @Test
    fun luanxu17FlickDownHintsMatchCommittedEllipsisEmDashAndDistinctUnderscore() {
        val layouts = listOf(
            Luanxu17Layouts.buildUniform6Col(showFinalsHint = true),
            Luanxu17Layouts.buildSplit3x3(showFinalsHint = true)
        )
        for (layout in layouts) {
            val lKey = layout.keys.first { it.id.endsWith("_l") }
            val dKey = layout.keys.first { it.id.endsWith("_d") }
            val yKey = layout.keys.first { it.id.endsWith("_y") }
            val tKey = layout.keys.first { it.id.endsWith("_t") }

            assertEquals("……", lKey.flickDownLabel)
            assertEquals(KeyAction.CommitText("……"), lKey.flickDownAction)
            assertEquals("_", dKey.flickDownLabel)
            assertEquals(KeyAction.CommitText("_"), dKey.flickDownAction)
            assertEquals("——", yKey.flickDownLabel)
            assertEquals(KeyAction.CommitText("——"), yKey.flickDownAction)
            assertTrue(dKey.flickDownLabel != yKey.flickDownLabel)
            assertEquals("！", tKey.flickUpLabel)
        }
    }

    private fun assertAll17CodesPresent(layout: KeyboardLayout) {
        val codes = layout.keys.mapNotNull { (it.primaryAction as? KeyAction.RimeKey)?.rawChar }
        assertEquals(17, codes.size)
        assertEquals(expectedLuanxu17Codes, codes.toSet())
    }

    private fun assertValidBounds(layout: KeyboardLayout) {
        for (k in layout.keys) {
            assertTrue("left >= 0 for ${k.id}", k.left >= -0.001f)
            assertTrue("top >= 0 for ${k.id}", k.top >= -0.001f)
            assertTrue("right <= 1 for ${k.id}", k.right <= 1.001f)
            assertTrue("bottom <= 1 for ${k.id}", k.bottom <= 1.001f)
            assertTrue("width > 0 for ${k.id}", k.right > k.left)
            assertTrue("height > 0 for ${k.id}", k.bottom > k.top)
        }
    }
}
