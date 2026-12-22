package info.genzj.yaime.keyboard.layouts

import info.genzj.yaime.keyboard.model.InputMode
import info.genzj.yaime.keyboard.model.KeyAction
import info.genzj.yaime.keyboard.model.KeySpec
import info.genzj.yaime.keyboard.model.KeyStyle
import info.genzj.yaime.keyboard.model.KeyboardLayout
import info.genzj.yaime.keyboard.model.LanguageIndicatorState
import info.genzj.yaime.keyboard.model.PopupOption
import info.genzj.yaime.keyboard.model.ShiftState

/**
 * English 26-Key QWERTY and English 9-Key T9 keyboard layouts.
 */
object EnglishLayouts {

    private fun opt(text: String) = PopupOption(text, KeyAction.CommitText(text))
    private fun pairOpt(open: String, close: String) =
        PopupOption("$open$close", KeyAction.CommitPair(open, close))

    fun buildQwerty26(
        shiftState: ShiftState,
        enterLabel: String = "Enter",
        directCommit: Boolean = false,
        isHeightResizeActive: Boolean = false
    ): KeyboardLayout {
        val upper = shiftState != ShiftState.LOWER
        val keys = mutableListOf<KeySpec>()
        val rowH = 0.25f

        fun charAction(ch: Char): KeyAction {
            val out = if (upper) ch.uppercaseChar() else ch.lowercaseChar()
            return if (directCommit) {
                KeyAction.CommitText(out.toString())
            } else {
                KeyAction.RimeKey(out.code, out)
            }
        }

        // Row 1: q..p with flick-up digits 1..0 and flick-down common symbols
        val row1 = listOf(
            Triple('q', "1", "~"), Triple('w', "2", "@"), Triple('e', "3", "#"),
            Triple('r', "4", "$"), Triple('t', "5", "%"), Triple('y', "6", "^"),
            Triple('u', "7", "&"), Triple('i', "8", "*"), Triple('o', "9", "("),
            Triple('p', "0", ")")
        )
        val col10 = 0.10f
        row1.forEachIndexed { idx, (ch, up, down) ->
            val display = if (upper) ch.uppercase() else ch.toString()
            keys.add(
                KeySpec(
                    id = "en26_$ch",
                    primaryLabel = display,
                    flickUpLabel = up,
                    flickUpAction = KeyAction.CommitText(up),
                    flickDownLabel = down,
                    flickDownAction = KeyAction.CommitText(down),
                    longPressOptions = listOf(opt(ch.uppercase()), opt(ch.lowercase()), opt(up), opt(down)),
                    primaryAction = charAction(ch),
                    style = KeyStyle.NORMAL,
                    left = idx * col10,
                    top = 0f,
                    right = (idx + 1) * col10,
                    bottom = rowH
                )
            )
        }

        // Row 2: a..l centered with 0.05 margin on each side
        val row2 = listOf(
            Triple('a', "@", "_"), Triple('s', "#", "-"), Triple('d', "$", "+"),
            Triple('f', "%", "="), Triple('g', "&", "/"), Triple('h', "-", "\\"),
            Triple('j', "+", ";"), Triple('k', "(", ":"), Triple('l', ")", "\"")
        )
        val r2Offset = 0.05f
        row2.forEachIndexed { idx, (ch, up, down) ->
            val display = if (upper) ch.uppercase() else ch.toString()
            keys.add(
                KeySpec(
                    id = "en26_$ch",
                    primaryLabel = display,
                    flickUpLabel = up,
                    flickUpAction = KeyAction.CommitText(up),
                    flickDownLabel = down,
                    flickDownAction = KeyAction.CommitText(down),
                    longPressOptions = listOf(opt(ch.uppercase()), opt(ch.lowercase()), opt(up), opt(down)),
                    primaryAction = charAction(ch),
                    style = KeyStyle.NORMAL,
                    left = r2Offset + idx * col10,
                    top = rowH,
                    right = r2Offset + (idx + 1) * col10,
                    bottom = 2 * rowH
                )
            )
        }

        // Row 3: Shift (0.15), z..m (7 * 0.10), Backspace (0.15)
        val shiftLabel = when (shiftState) {
            ShiftState.LOWER -> "⇧"
            ShiftState.SHIFTED -> "⬆"
            ShiftState.CAPS_LOCK -> "⇪"
        }
        keys.add(
            KeySpec(
                id = "en26_shift",
                primaryLabel = shiftLabel,
                longPressAction = KeyAction.ToggleCapsLock,
                primaryAction = KeyAction.Shift,
                style = if (shiftState == ShiftState.LOWER) KeyStyle.FUNCTION else KeyStyle.ACCENT,
                left = 0f, top = 2 * rowH, right = 0.15f, bottom = 3 * rowH
            )
        )

        val row3 = listOf(
            Triple('z', "*", "'"), Triple('x', "\"", "<"), Triple('c', "'", ">"),
            Triple('v', ":", "["), Triple('b', ";", "]"), Triple('n', "!", "{"),
            Triple('m', "?", "}")
        )
        row3.forEachIndexed { idx, (ch, up, down) ->
            val display = if (upper) ch.uppercase() else ch.toString()
            keys.add(
                KeySpec(
                    id = "en26_$ch",
                    primaryLabel = display,
                    flickUpLabel = up,
                    flickUpAction = KeyAction.CommitText(up),
                    flickDownLabel = down,
                    flickDownAction = KeyAction.CommitText(down),
                    longPressOptions = listOf(opt(ch.uppercase()), opt(ch.lowercase()), opt(up), opt(down)),
                    primaryAction = charAction(ch),
                    style = KeyStyle.NORMAL,
                    left = 0.15f + idx * col10,
                    top = 2 * rowH,
                    right = 0.15f + (idx + 1) * col10,
                    bottom = 3 * rowH
                )
            )
        }

        keys.add(
            KeySpec(
                id = "en26_backspace",
                primaryLabel = "⌫",
                flickUpLabel = "Clear",
                flickUpAction = KeyAction.ClearComposition,
                primaryAction = KeyAction.Backspace,
                style = KeyStyle.FUNCTION,
                repeatable = true,
                left = 0.85f, top = 2 * rowH, right = 1f, bottom = 3 * rowH
            )
        )

        // Row 4: 123 (0.13), 符 (0.10), , (0.09), Space (0.32), . (0.09), 中/En (0.12), Enter (0.15)
        val r4Top = 3 * rowH
        val r4Bot = 1f
        val widths = floatArrayOf(0.13f, 0.10f, 0.09f, 0.32f, 0.09f, 0.12f, 0.15f)
        var x = 0f
        fun nextRect(idx: Int): Pair<Float, Float> {
            val l = x
            x += widths[idx]
            return l to x.coerceAtMost(1f)
        }

        val (l0, r0) = nextRect(0)
        keys.add(
            KeySpec(
                id = "en26_123",
                primaryLabel = "123",
                flickUpLabel = "📋",
                flickUpAction = KeyAction.OpenClipboard,
                primaryAction = KeyAction.SwitchMode(InputMode.NUMPAD_9),
                style = KeyStyle.FUNCTION,
                left = l0, top = r4Top, right = r0, bottom = r4Bot
            )
        )

        val (l1, r1) = nextRect(1)
        keys.add(
            KeySpec(
                id = "en26_sym",
                primaryLabel = "符",
                flickUpLabel = "😀",
                flickUpAction = KeyAction.OpenEmoji,
                flickDownAction = KeyAction.OpenEmoji,
                longPressAction = KeyAction.OpenEmoji,
                primaryAction = KeyAction.OpenSymbols,
                style = KeyStyle.FUNCTION,
                left = l1, top = r4Top, right = r1, bottom = r4Bot
            )
        )

        val (l2, r2) = nextRect(2)
        keys.add(
            KeySpec(
                id = "en26_comma",
                primaryLabel = ",",
                flickUpLabel = "?",
                flickUpAction = KeyAction.CommitText("?"),
                flickDownLabel = "'",
                flickDownAction = KeyAction.CommitText("'"),
                longPressOptions = listOf(opt(","), opt("?"), opt("!"), opt("'"), opt("\"")),
                primaryAction = KeyAction.CommitText(","),
                style = KeyStyle.FUNCTION,
                left = l2, top = r4Top, right = r2, bottom = r4Bot
            )
        )

        val (l3, r3) = nextRect(3)
        keys.add(
            KeySpec(
                id = "en26_space",
                primaryLabel = "Space",
                secondaryLabel = "EN",
                flickUpLabel = "中/En",
                flickUpAction = KeyAction.ToggleLanguage,
                longPressAction = KeyAction.ToggleLanguage,
                primaryAction = KeyAction.Space,
                style = KeyStyle.SPACE,
                left = l3, top = r4Top, right = r3, bottom = r4Bot
            )
        )

        val (l4, r4) = nextRect(4)
        keys.add(
            KeySpec(
                id = "en26_period",
                primaryLabel = ".",
                flickUpLabel = "!",
                flickUpAction = KeyAction.CommitText("!"),
                flickDownLabel = "/",
                flickDownAction = KeyAction.CommitText("/"),
                longPressOptions = listOf(opt("."), opt("!"), opt("?"), opt("/"), opt("@"), opt(".com")),
                primaryAction = KeyAction.CommitText("."),
                style = KeyStyle.FUNCTION,
                left = l4, top = r4Top, right = r4, bottom = r4Bot
            )
        )

        val (l5, r5) = nextRect(5)
        keys.add(
            LanguageKeyFactory.build(
                id = "en26_lang",
                indicator = LanguageIndicatorState.ENGLISH,
                left = l5,
                top = r4Top,
                right = r5,
                bottom = r4Bot,
                isHeightResizeActive = isHeightResizeActive
            )
        )

        val (l6, r6) = nextRect(6)
        keys.add(KeySpec("en26_enter", enterLabel, primaryAction = KeyAction.Enter, style = KeyStyle.ACCENT, left = l6, top = r4Top, right = r6, bottom = r4Bot))

        return KeyboardLayout(
            id = "en_qwerty_26",
            mode = InputMode.ENGLISH,
            keys = keys,
            isCompactKeys = true,
            showCapsLockLed = true,
            capsLockActive = shiftState == ShiftState.CAPS_LOCK
        )
    }

    fun buildT9(
        shiftState: ShiftState,
        enterLabel: String = "Enter",
        isHeightResizeActive: Boolean = false
    ): KeyboardLayout {
        val upper = shiftState != ShiftState.LOWER
        val keys = mutableListOf<KeySpec>()
        val rowH = 0.25f

        val leftStripW = 0.16f
        val rightStripW = 0.18f
        val midColW = (1f - leftStripW - rightStripW) / 3f

        // Left vertical quick punctuation strip (4 stacked keys across rows 0..2)
        val leftPuncts = listOf(
            Triple(",", "'", listOf(opt(","), opt("'"), opt(";"))),
            Triple(".", "/", listOf(opt("."), opt("/"), opt("@"), opt(".com"))),
            Triple("?", "!", listOf(opt("?"), opt("!"), opt(":"))),
            Triple("-", "_", listOf(opt("-"), opt("_"), pairOpt("(", ")")))
        )
        val pH = (3 * rowH) / leftPuncts.size
        leftPuncts.forEachIndexed { idx, (mainP, flickP, extras) ->
            keys.add(
                KeySpec(
                    id = "ent9_p$idx",
                    primaryLabel = mainP,
                    flickUpLabel = flickP,
                    flickUpAction = KeyAction.CommitText(flickP),
                    longPressOptions = extras,
                    primaryAction = KeyAction.CommitText(mainP),
                    style = KeyStyle.PUNCT_STRIP,
                    left = 0f,
                    top = idx * pH,
                    right = leftStripW,
                    bottom = (idx + 1) * pH
                )
            )
        }

        // Center 3x3 T9 keys
        data class T9Cell(
            val row: Int,
            val col: Int,
            val digit: Char,
            val letters: String,
            val flickDown: String,
            val isPunctKey: Boolean = false
        )

        val cells = listOf(
            T9Cell(0, 0, '1', "@ / .", "1", isPunctKey = true),
            T9Cell(0, 1, '2', "abc", "@"),
            T9Cell(0, 2, '3', "def", "#"),
            T9Cell(1, 0, '4', "ghi", "$"),
            T9Cell(1, 1, '5', "jkl", "%"),
            T9Cell(1, 2, '6', "mno", "&"),
            T9Cell(2, 0, '7', "pqrs", "*"),
            T9Cell(2, 1, '8', "tuv", "("),
            T9Cell(2, 2, '9', "wxyz", ")")
        )

        cells.forEach { cell ->
            val l = leftStripW + cell.col * midColW
            val r = l + midColW
            val t = cell.row * rowH
            val b = (cell.row + 1) * rowH

            if (cell.isPunctKey) {
                keys.add(
                    KeySpec(
                        id = "ent9_1",
                        primaryLabel = "@ .",
                        secondaryLabel = "1",
                        flickUpLabel = "1",
                        flickUpAction = KeyAction.CommitText("1"),
                        flickDownLabel = "/",
                        flickDownAction = KeyAction.CommitText("/"),
                        longPressOptions = listOf(opt("."), opt("@"), opt("/"), opt(":"), opt("_"), opt("1")),
                        primaryAction = KeyAction.CommitText("."),
                        style = KeyStyle.NORMAL,
                        left = l, top = t, right = r, bottom = b
                    )
                )
            } else {
                val displayLetters = if (upper) cell.letters.uppercase() else cell.letters
                val popupLetters = cell.letters.map { ch ->
                    val out = if (upper) ch.uppercase() else ch.lowercase()
                    opt(out)
                } + cell.letters.map { ch ->
                    val alt = if (upper) ch.lowercase() else ch.uppercase()
                    opt(alt)
                } + listOf(opt(cell.digit.toString()))

                keys.add(
                    KeySpec(
                        id = "ent9_${cell.digit}",
                        primaryLabel = displayLetters.uppercase(),
                        secondaryLabel = if (upper) "CAPS" else cell.letters,
                        flickUpLabel = cell.digit.toString(),
                        flickUpAction = KeyAction.CommitText(cell.digit.toString()),
                        flickDownLabel = cell.flickDown,
                        flickDownAction = KeyAction.CommitText(cell.flickDown),
                        longPressOptions = popupLetters,
                        primaryAction = KeyAction.RimeKey(cell.digit.code, cell.digit),
                        style = KeyStyle.NORMAL,
                        left = l, top = t, right = r, bottom = b
                    )
                )
            }
        }

        // Right column across rows 0..2: Backspace, Shift, 符
        val rightL = 1f - rightStripW
        keys.add(
            KeySpec(
                id = "ent9_backspace",
                primaryLabel = "⌫",
                flickUpLabel = "Clear",
                flickUpAction = KeyAction.ClearComposition,
                primaryAction = KeyAction.Backspace,
                style = KeyStyle.FUNCTION,
                repeatable = true,
                left = rightL, top = 0f, right = 1f, bottom = rowH
            )
        )

        val shiftLabel = when (shiftState) {
            ShiftState.LOWER -> "⇧"
            ShiftState.SHIFTED -> "⬆"
            ShiftState.CAPS_LOCK -> "⇪"
        }
        keys.add(
            KeySpec(
                id = "ent9_shift",
                primaryLabel = shiftLabel,
                longPressAction = KeyAction.ToggleCapsLock,
                primaryAction = KeyAction.Shift,
                style = if (shiftState == ShiftState.LOWER) KeyStyle.FUNCTION else KeyStyle.ACCENT,
                left = rightL, top = rowH, right = 1f, bottom = 2 * rowH
            )
        )

        keys.add(
            KeySpec(
                id = "ent9_sym",
                primaryLabel = "符",
                flickUpLabel = "😀",
                flickUpAction = KeyAction.OpenEmoji,
                flickDownAction = KeyAction.OpenEmoji,
                longPressAction = KeyAction.OpenEmoji,
                primaryAction = KeyAction.OpenSymbols,
                style = KeyStyle.FUNCTION,
                left = rightL, top = 2 * rowH, right = 1f, bottom = 3 * rowH
            )
        )

        // Row 4: 123 (0.16), 中/En (0.16), Space (0.50), Enter (0.18)
        val r4Top = 3 * rowH
        val r4Bot = 1f
        keys.add(
            KeySpec(
                id = "ent9_123",
                primaryLabel = "123",
                flickUpLabel = "📋",
                flickUpAction = KeyAction.OpenClipboard,
                primaryAction = KeyAction.SwitchMode(InputMode.NUMPAD_9),
                style = KeyStyle.FUNCTION,
                left = 0f, top = r4Top, right = 0.16f, bottom = r4Bot
            )
        )
        keys.add(
            LanguageKeyFactory.build(
                id = "ent9_lang",
                indicator = LanguageIndicatorState.ENGLISH,
                left = 0.16f,
                top = r4Top,
                right = 0.32f,
                bottom = r4Bot,
                isHeightResizeActive = isHeightResizeActive
            )
        )
        keys.add(
            KeySpec(
                id = "ent9_space",
                primaryLabel = "Space",
                secondaryLabel = "T9 EN",
                flickUpLabel = "中/En",
                flickUpAction = KeyAction.ToggleLanguage,
                longPressAction = KeyAction.ToggleLanguage,
                primaryAction = KeyAction.Space,
                style = KeyStyle.SPACE,
                left = 0.32f, top = r4Top, right = 0.82f, bottom = r4Bot
            )
        )
        keys.add(KeySpec("ent9_enter", enterLabel, primaryAction = KeyAction.Enter, style = KeyStyle.ACCENT, left = 0.82f, top = r4Top, right = 1f, bottom = r4Bot))

        return KeyboardLayout(
            id = "en_t9_9",
            mode = InputMode.ENGLISH,
            keys = keys
        )
    }
}
