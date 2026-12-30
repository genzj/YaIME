package info.genzj.yaime.keyboard.layouts

import info.genzj.yaime.R
import info.genzj.yaime.keyboard.model.KeyAction
import info.genzj.yaime.keyboard.model.KeyboardLayout
import info.genzj.yaime.keyboard.model.LanguageIndicatorState
import info.genzj.yaime.keyboard.model.PopupLayoutMode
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
        assertTrue(uniformSpace.repeatable)
        assertNull(uniformSpace.longPressAction)
        assertNull(uniformSpace.flickUpAction)
        assertNull(uniformSpace.flickUpLabel)
        assertEquals("拼音", uniformSpace.secondaryLabel)
        assertEquals("符", layoutWithHints.keys.first { it.id == "lx_sym" }.primaryLabel)
        val uniformEnSym = Luanxu17Layouts.buildUniform6Col(showFinalsHint = true, symbolLabel = "Sym")
        assertEquals("Sym", uniformEnSym.keys.first { it.id == "lx_sym" }.primaryLabel)
    }

    @Test
    fun luanxu17Split3x3HasAll17CanonicalCodesAndCenterPunctuation() {
        val layout = Luanxu17Layouts.buildSplit3x3(showFinalsHint = true)
        assertValidBounds(layout)
        assertAll17CodesPresent(layout)
        assertLuanxuLongPressCoversAll26UpperAndLowerLetters(layout)
        val splitSpace = layout.keys.first { it.id == "lx_split_space" }
        assertTrue(splitSpace.repeatable)
        assertNull(splitSpace.longPressAction)
        assertNull(splitSpace.flickUpAction)
        assertNull(splitSpace.flickUpLabel)
        assertEquals("拼音", splitSpace.secondaryLabel)
        assertEquals("符", layout.keys.first { it.id == "lx_split_sym" }.primaryLabel)
        val splitEnSym = Luanxu17Layouts.buildSplit3x3(showFinalsHint = true, symbolLabel = "Sym")
        assertEquals("Sym", splitEnSym.keys.first { it.id == "lx_split_sym" }.primaryLabel)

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
        val en26Space = lower.keys.first { it.id == "en26_space" }
        assertTrue(en26Space.repeatable)
        assertNull(en26Space.longPressAction)
        assertNull(en26Space.flickUpAction)
        assertNull(en26Space.flickUpLabel)
        assertEquals("Sym", lower.keys.first { it.id == "en26_sym" }.primaryLabel)
        val lowerCnSym = EnglishLayouts.buildQwerty26(ShiftState.LOWER, symbolLabel = "符")
        assertEquals("符", lowerCnSym.keys.first { it.id == "en26_sym" }.primaryLabel)
        assertTrue(lower.showCapsLockLed)
        assertTrue(!lower.capsLockActive)

        // Issue #39: All 26 letter keys display flick-down hints, while Row 4 comma/period stay hidden.
        val letterKeys = lower.keys.filter { it.id.startsWith("en26_") && it.id.length == 6 }
        assertEquals(26, letterKeys.size)
        assertTrue(letterKeys.all { !it.flickDownLabel.isNullOrEmpty() && it.showFlickDownHint })
        val enComma = lower.keys.first { it.id == "en26_comma" }
        val enPeriod = lower.keys.first { it.id == "en26_period" }
        assertTrue(!enComma.showFlickDownHint)
        assertTrue(!enPeriod.showFlickDownHint)
        assertEquals("'", enComma.flickDownLabel)
        assertEquals("/", enPeriod.flickDownLabel)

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
        val ent9Space = t9.keys.first { it.id == "ent9_space" }
        assertTrue(ent9Space.repeatable)
        assertNull(ent9Space.longPressAction)
        assertNull(ent9Space.flickUpAction)
        assertNull(ent9Space.flickUpLabel)
        assertEquals("Sym", t9.keys.first { it.id == "ent9_sym" }.primaryLabel)
        val t9CnSym = EnglishLayouts.buildT9(ShiftState.LOWER, symbolLabel = "符")
        assertEquals("符", t9CnSym.keys.first { it.id == "ent9_sym" }.primaryLabel)

        val t9Keys = t9.keys.filter { it.primaryAction is KeyAction.RimeKey }
        assertTrue(t9Keys.all { it.longPressOptions.size >= 7 })

        // Issue #37: T9 keys show uppercase primary labels without redundant secondary hints,
        // ent9_1 drops duplicate secondary "1", and ent9_shift carries its own CapsLock LED bar
        // while keeping QWERTY 26's layout-level LED untouched.
        assertTrue(t9Keys.all { it.primaryLabel == it.primaryLabel.uppercase() && it.secondaryLabel == null })
        val ent9Key1 = t9.keys.first { it.id == "ent9_1" }
        assertEquals("@ .", ent9Key1.primaryLabel)
        assertNull(ent9Key1.secondaryLabel)
        assertEquals("1", ent9Key1.flickUpLabel)
        assertTrue(!t9.showCapsLockLed)
        val t9ShiftLower = t9.keys.first { it.id == "ent9_shift" }
        assertTrue(t9ShiftLower.showCapsLockLedBar)
        assertTrue(!t9ShiftLower.capsLockLedActive)

        val t9Shifted = EnglishLayouts.buildT9(ShiftState.SHIFTED)
        assertTrue(t9Shifted.keys.filter { it.primaryAction is KeyAction.RimeKey }.all { it.secondaryLabel == null })
        val t9ShiftSingle = t9Shifted.keys.first { it.id == "ent9_shift" }
        assertTrue(t9ShiftSingle.showCapsLockLedBar)
        assertTrue(!t9ShiftSingle.capsLockLedActive)

        val t9Caps = EnglishLayouts.buildT9(ShiftState.CAPS_LOCK)
        assertTrue(t9Caps.keys.filter { it.primaryAction is KeyAction.RimeKey }.all { it.secondaryLabel == null })
        val t9ShiftCaps = t9Caps.keys.first { it.id == "ent9_shift" }
        assertTrue(t9ShiftCaps.showCapsLockLedBar)
        assertTrue(t9ShiftCaps.capsLockLedActive)

        // Ensure QWERTY 26 shift key does NOT enable the T9 LED bar.
        val qwertyShift = EnglishLayouts.buildQwerty26(ShiftState.CAPS_LOCK).keys.first { it.id == "en26_shift" }
        assertTrue(!qwertyShift.showCapsLockLedBar)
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
        assertEquals("符", num.keys.first { it.id == "num_sym" }.primaryLabel)
        val numSpace = num.keys.first { it.id == "num_space" }
        assertEquals("空格", numSpace.primaryLabel)
        assertTrue(numSpace.repeatable)
        assertNull(numSpace.longPressAction)
        assertEquals("返回", num.keys.first { it.id == "num_return" }.primaryLabel)
        val numEn = Numpad9Layout.build(
            enterLabel = "Enter",
            symbolLabel = "Sym",
            spaceLabel = "Space",
            returnLabel = "Back"
        )
        assertEquals("Sym", numEn.keys.first { it.id == "num_sym" }.primaryLabel)
        assertEquals("Space", numEn.keys.first { it.id == "num_space" }.primaryLabel)
        assertEquals("Back", numEn.keys.first { it.id == "num_return" }.primaryLabel)
        assertEquals("Enter", numEn.keys.first { it.id == "num_enter" }.primaryLabel)
    }

    @Test
    fun symbolCatalogCategoriesAreNonEmpty() {
        assertTrue(SymbolCatalog.categories.size >= 7)
        assertTrue(SymbolCatalog.categories.all { it.items.isNotEmpty() })

        val webIdx = SymbolCatalog.categories.indexOfFirst { it.id == SymbolCatalog.WEB_CATEGORY_ID }
        val mathIdx = SymbolCatalog.categories.indexOfFirst { it.id == "math" }
        assertTrue("web category should exist", webIdx >= 0)
        assertEquals("web category should sit immediately before math", mathIdx - 1, webIdx)
        val web = SymbolCatalog.categories[webIdx]
        assertEquals(R.string.symbol_cat_web, web.titleRes)
        assertEquals(web.items.size, web.items.map { it.label }.distinct().size)
        assertEquals(0, web.items.sumOf { it.span } % 6)

        val en = SymbolCatalog.categories.first { it.id == "en" }
        assertTrue(en.items.none { it.label == ".com" || it.label == "https://" })
        assertTrue(SymbolCatalog.categories.all { it.titleRes != 0 })
        assertEquals(
            SymbolCatalog.categories.size,
            SymbolCatalog.categories.map { it.titleRes }.distinct().size
        )
        assertEquals(
            SymbolCatalog.WEB_CATEGORY_ID,
            SymbolCatalog.defaultCategoryId(usesWebSymbolTab = true, isEnglishMode = true)
        )
        assertEquals(
            SymbolCatalog.WEB_CATEGORY_ID,
            SymbolCatalog.defaultCategoryId(usesWebSymbolTab = true, isEnglishMode = false)
        )
        assertEquals(
            SymbolCatalog.ENGLISH_CATEGORY_ID,
            SymbolCatalog.defaultCategoryId(usesWebSymbolTab = false, isEnglishMode = true)
        )
        assertEquals(
            SymbolCatalog.COMMON_CATEGORY_ID,
            SymbolCatalog.defaultCategoryId(usesWebSymbolTab = false, isEnglishMode = false)
        )
    }

    @Test
    fun allLayoutsWireSharedSymbolKeyToOpenEmojiOnFlickUpDownAndLongPress() {
        val layouts = listOf(
            Pinyin26Layout.build(),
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
            Pinyin26Layout.build(),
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
            Pinyin26Layout.build(isHeightResizeActive = false),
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
            assertEquals(PopupLayoutMode.LINEAR_MENU, langKey.popupLayoutMode)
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
            assertEquals(PopupLayoutMode.LINEAR_MENU, langKey.popupLayoutMode)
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
            assertEquals("！", lKey.flickUpLabel)
            assertEquals("0", tKey.flickUpLabel)
        }
    }

    @Test
    fun luanxu17Issue40RemapEnforcesT9DigitsOperatorsPairsAndCompactRightWings() {
        val layouts = listOf(
            Luanxu17Layouts.buildUniform6Col(showFinalsHint = true),
            Luanxu17Layouts.buildSplit3x3(showFinalsHint = true)
        )
        for (layout in layouts) {
            fun key(suffix: String) = layout.keys.first { it.id.endsWith("_$suffix") }

            // T9 3-row digits: 123 / 456 / 7890 starting on Sh
            val expectedDigits = mapOf(
                "sh" to "1", "zh" to "2", "b" to "3",
                "d" to "4", "y" to "5", "wz" to "6",
                "q" to "7", "g" to "8", "cf" to "9", "t" to "0"
            )
            for ((suffix, digit) in expectedDigits) {
                assertEquals("${layout.id}/$suffix flickUp digit", digit, key(suffix).flickUpLabel)
                assertEquals(KeyAction.CommitText(digit), key(suffix).flickUpAction)
            }

            // Consecutive arithmetic operators on Row 1: + - × ÷
            assertEquals("+", key("hp").flickDownLabel)
            assertEquals("-", key("sh").flickDownLabel)
            assertEquals("×", key("zh").flickDownLabel)
            assertEquals("÷", key("b").flickDownLabel)

            // Adjacent pairs & freed slots
            assertEquals("？", key("hp").flickUpLabel)
            assertEquals("！", key("l").flickUpLabel)
            assertEquals("：", key("oxv").flickUpLabel)
            assertEquals("；", key("jk").flickUpLabel)
            assertEquals("#", key("nr").flickDownLabel)
            assertEquals("～", key("q").flickDownLabel)
            assertEquals("@", key("g").flickDownLabel)
            assertEquals("<", key("cf").flickDownLabel)
            assertEquals(">", key("t").flickDownLabel)

            // Moved ASCII symbols in right wings with compact <= 2 columns
            val rimeKeys = layout.keys.filter { it.primaryAction is KeyAction.RimeKey }
            for (k in rimeKeys) {
                val rightSize = k.crossPopup!!.right.size
                assertTrue("${layout.id}/${k.id} right wing must have <= 2 cols, got $rightSize", rightSize <= 2)
            }
            val allNonLetterLabels = rimeKeys
                .flatMap { it.crossPopup!!.allOptions }
                .map { it.label }
                .filterNot { it.length == 1 && it[0].isLetter() }
            assertEquals(allNonLetterLabels.size, allNonLetterLabels.distinct().size)
            assertTrue("【】" !in allNonLetterLabels)
            assertTrue("?" !in allNonLetterLabels)
            assertTrue(allNonLetterLabels.containsAll(listOf("*", "/", "&", "^", "\\", "#", "×", "÷", "～", "<", ">")))
        }
    }

    @Test
    fun luanxu17CrossPopupUpAndDownMatchFlickActions() {
        val layouts = listOf(
            Luanxu17Layouts.buildUniform6Col(showFinalsHint = true),
            Luanxu17Layouts.buildSplit3x3(showFinalsHint = true)
        )
        for (layout in layouts) {
            val rimeKeys = layout.keys.filter { it.primaryAction is KeyAction.RimeKey }
            for (key in rimeKeys) {
                val popup = key.crossPopup
                assertNotNull("Luanxu key ${key.id} must define crossPopup", popup)
                assertEquals(key.flickUpLabel, popup!!.up.first().label)
                assertEquals(key.flickUpAction, popup.up.first().action)
                assertEquals(key.flickDownLabel, popup.down.first().label)
                assertEquals(key.flickDownAction, popup.down.first().action)
            }
        }
    }

    @Test
    fun english26CrossPopupExcludesCurrentCaseIncludesOppositeCaseAccentsAndConsonantSymbols() {
        for (shift in listOf(ShiftState.LOWER, ShiftState.CAPS_LOCK)) {
            val upper = shift != ShiftState.LOWER
            val layout = EnglishLayouts.buildQwerty26(shift)
            val letterKeys = layout.keys.filter { it.id.startsWith("en26_") && it.id.length == 6 }
            assertEquals(26, letterKeys.size)
            for (key in letterKeys) {
                val ch = key.id.last()
                val currentCase = if (upper) ch.uppercase() else ch.lowercase()
                val oppositeCase = if (upper) ch.lowercase() else ch.uppercase()
                val popup = key.crossPopup
                assertNotNull("EN26 key ${key.id} must define crossPopup", popup)
                assertEquals(key.flickUpLabel, popup!!.up.first().label)
                assertEquals(key.flickDownLabel, popup.down.first().label)

                val sideLabels = (popup.left + popup.right).flatMap { it.options }.map { it.label }
                assertTrue("${key.id} ($shift) must include opposite case '$oppositeCase'", oppositeCase in sideLabels)
                assertTrue("${key.id} ($shift) must not repeat current case '$currentCase'", currentCase !in sideLabels)
                assertTrue("${key.id} ($shift) should include accents or handy symbols beyond opposite case", sideLabels.size >= 3)
            }

            // Verify accent case adaptation on 'a' and 's'
            val aSide = layout.keys.first { it.id == "en26_a" }.crossPopup!!.right.flatMap { it.options }.map { it.label }
            val sSide = layout.keys.first { it.id == "en26_s" }.crossPopup!!.right.flatMap { it.options }.map { it.label }
            if (upper) {
                assertTrue("À" in aSide)
                assertTrue("ẞ" in sSide)
            } else {
                assertTrue("à" in aSide)
                assertTrue("ß" in sSide)
            }
        }
    }

    @Test
    fun chineseModeMarksHalfWidthEnglishSymbolsWithEnBadgeOnly() {
        val uniform = Luanxu17Layouts.buildUniform6Col(showFinalsHint = true)
        val uniformComma = uniform.keys.first { it.id == "lx_comma" }.crossPopup!!
        assertEquals(listOf(",", "."), uniformComma.left.map { it.primary.label })
        assertEquals(listOf("EN", "EN"), uniformComma.left.map { it.primary.badge })
        assertTrue(uniformComma.right.all { it.primary.badge == null })

        val split = Luanxu17Layouts.buildSplit3x3(showFinalsHint = true)
        val p0 = split.keys.first { it.id == "lx_split_p0" }.crossPopup!!
        assertEquals("EN", p0.left.first().primary.badge) // ","
        assertNull(p0.up.first().badge) // "、"
        assertNull(p0.right.first().primary.badge) // "；"

        val p2 = split.keys.first { it.id == "lx_split_p2" }.crossPopup!!
        assertEquals("EN", p2.left.first().primary.badge) // "?"
        assertEquals("EN", p2.right.first().primary.badge) // "!"
        assertNull(p2.up.first().badge) // "！"

        val gKey = split.keys.first { it.id == "lx_split_g" }.crossPopup!!
        assertNull(gKey.up.first().badge) // "8"
        assertEquals("EN", gKey.down.first().badge) // "@"
        assertNull(gKey.left.first().primary.badge) // "g"
        assertNull(gKey.left.first().secondary?.badge) // "G"
        assertEquals(listOf(":", "^"), gKey.right.map { it.primary.label })
        assertEquals(listOf("EN", "EN"), gKey.right.map { it.primary.badge })

        val qKey = split.keys.first { it.id == "lx_split_q" }.crossPopup!!
        assertNull(qKey.down.first().badge) // "～"
        val qRight = qKey.right.map { it.primary }
        assertEquals(listOf("`", "~"), qRight.map { it.label })
        assertEquals(listOf("EN", "EN"), qRight.map { it.badge })

        val shKey = split.keys.first { it.id == "lx_split_sh" }.crossPopup!!
        assertEquals(listOf("—", "&"), shKey.right.map { it.primary.label })
        assertEquals(listOf(null, "EN"), shKey.right.map { it.primary.badge })

        val zhKey = split.keys.first { it.id == "lx_split_zh" }.crossPopup!!
        assertNull(zhKey.down.first().badge) // "×"
        assertEquals(listOf("*"), zhKey.right.map { it.primary.label })
        assertEquals(listOf("EN"), zhKey.right.map { it.primary.badge })

        val bKey = split.keys.first { it.id == "lx_split_b" }.crossPopup!!
        assertNull(bKey.down.first().badge) // "÷"
        assertEquals(listOf("/", "|"), bKey.right.map { it.primary.label })
        assertEquals(listOf("EN", "EN"), bKey.right.map { it.primary.badge })

        val cfKey = split.keys.first { it.id == "lx_split_cf" }.crossPopup!!
        assertEquals("EN", cfKey.down.first().badge) // "<"
        assertEquals(listOf("\\"), cfKey.right.map { it.primary.label })
        assertEquals(listOf("EN"), cfKey.right.map { it.primary.badge })

        val nrKey = split.keys.first { it.id == "lx_split_nr" }.crossPopup!!
        assertEquals("EN", nrKey.down.first().badge) // "#"

        val yKey = split.keys.first { it.id == "lx_split_y" }.crossPopup!!
        assertEquals(listOf("\"", "'"), yKey.right.map { it.primary.label })
        assertEquals(listOf("EN", "EN"), yKey.right.map { it.primary.badge })

        // English and Numpad layouts must not add EN badges; EN 26-key includes pipe '|' on 'h'
        val en26 = EnglishLayouts.buildQwerty26(ShiftState.LOWER)
        assertTrue(en26.keys.flatMap { it.longPressOptions }.all { it.badge == null })
        assertTrue("|" in en26.keys.first { it.id == "en26_h" }.longPressOptions.map { it.label })
        val numpad = Numpad9Layout.build()
        assertTrue(numpad.keys.flatMap { it.longPressOptions }.all { it.badge == null })
    }

    @Test
    fun pinyin26HasAll26LettersLuanxuSymbolParityAndDynamicShiftOrSep() {
        val idleLower = Pinyin26Layout.build(shiftState = ShiftState.LOWER, isChineseComposing = false)
        assertValidBounds(idleLower)
        val letterKeys = idleLower.keys.filter { it.id.startsWith("cn26_") && it.id.length == 6 }
        assertEquals(26, letterKeys.size)
        val chars = letterKeys.mapNotNull { (it.primaryAction as? KeyAction.RimeKey)?.rawChar }.toSet()
        assertEquals(('a'..'z').toSet(), chars)
        assertTrue(letterKeys.all { !it.showFlickDownHint && !it.flickUpLabel.isNullOrEmpty() })
        assertTrue(letterKeys.all { it.crossPopup != null && it.crossPopup!!.right.size <= 2 })

        // Idle shows Shift key with long-press CapsLock
        val shiftKey = idleLower.keys.first { it.id == "cn26_shift" }
        assertEquals("⇧", shiftKey.primaryLabel)
        assertEquals(KeyAction.Shift, shiftKey.primaryAction)
        assertEquals(KeyAction.ToggleCapsLock, shiftKey.longPressAction)
        assertEquals("拼音", idleLower.keys.first { it.id == "cn26_space" }.secondaryLabel)

        // Composing switches Row 3 left key to 分词 (') with no Shift/CapsLock action
        val composing = Pinyin26Layout.build(shiftState = ShiftState.LOWER, isChineseComposing = true)
        assertNull(composing.keys.find { it.id == "cn26_shift" })
        val sepKey = composing.keys.first { it.id == "cn26_sep" }
        assertEquals("分词", sepKey.primaryLabel)
        assertEquals(KeyAction.RimeKey('\''.code, '\''), sepKey.primaryAction)
        assertNull(sepKey.longPressAction)

        // CapsLock keeps ⇪ active, sets CapsLock LED, uppercases letters, and sets Space badge to EN
        val caps = Pinyin26Layout.build(shiftState = ShiftState.CAPS_LOCK, isChineseComposing = false)
        assertTrue(caps.capsLockActive)
        assertEquals("⇪", caps.keys.first { it.id == "cn26_shift" }.primaryLabel)
        assertEquals("EN", caps.keys.first { it.id == "cn26_space" }.secondaryLabel)
        val upperChars = caps.keys
            .filter { it.id.startsWith("cn26_") && it.id.length == 6 }
            .mapNotNull { (it.primaryAction as? KeyAction.RimeKey)?.rawChar }
            .toSet()
        assertEquals(('A'..'Z').toSet(), upperChars)

        // Verify 100% parity with Luanxu 17's non-letter symbol & CommitPair inventory
        val lxUniform = Luanxu17Layouts.buildUniform6Col(showFinalsHint = true)
        val lxSymbols = lxUniform.keys
            .flatMap { it.crossPopup?.allOptions.orEmpty() }
            .map { it.label }
            .filterNot { it.length == 1 && it[0].isLetter() }
            .toSet()
        val p26Symbols = idleLower.keys
            .flatMap { it.crossPopup?.allOptions.orEmpty() }
            .map { it.label }
            .filterNot { it.length == 1 && it[0].isLetter() }
            .toSet()
        assertTrue(
            "Pinyin26 must include every Luanxu 17 symbol; missing=${lxSymbols - p26Symbols}",
            p26Symbols.containsAll(lxSymbols)
        )

        // Half-width ASCII symbols carry "EN" badge; full-width Chinese & paired delimiters do not
        val gPopup = idleLower.keys.first { it.id == "cn26_g" }.crossPopup!!
        assertNull(gPopup.up.first().badge) // "（）"
        assertEquals("EN", gPopup.down.first().badge) // "("
        assertEquals("EN", gPopup.right.first().primary.badge) // ")"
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
