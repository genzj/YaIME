package info.genzj.yaime.keyboard.layouts

import info.genzj.yaime.keyboard.model.CrossPopupColumn
import info.genzj.yaime.keyboard.model.CrossPopupSpec
import info.genzj.yaime.keyboard.model.InputMode
import info.genzj.yaime.keyboard.model.KeyAction
import info.genzj.yaime.keyboard.model.KeySpec
import info.genzj.yaime.keyboard.model.KeyStyle
import info.genzj.yaime.keyboard.model.KeyboardLayout
import info.genzj.yaime.keyboard.model.LanguageIndicatorState
import info.genzj.yaime.keyboard.model.PopupOption
import info.genzj.yaime.keyboard.model.ShiftState

/**
 * 26-Key Chinese Full Pinyin (`26键全拼`) keyboard layout.
 *
 * Design invariants:
 * - Lowercase `q–m` primary keycaps (shifting to `Q–M` when [ShiftState.SHIFTED] or [ShiftState.CAPS_LOCK]
 *   is active while not composing Chinese pinyin), with a single clean top-centered symbol hint per key
 *   (`showFlickDownHint = false`) and a 4-way 2D cross popup.
 * - Symbol inventory aligns strictly with [Luanxu17Layouts]'s proven Chinese/math/ASCII symbol and
 *   `CommitPair` (`“”`, `‘’`, `（）`, `《》`, `「」`) selection, marking half-width ASCII symbols with `badge = "EN"`.
 * - Dynamic Row 3 bottom-left key: renders Shift (`⇧`/`⬆`/`⇪`) before Chinese composing (or while in
 *   persistent English CAPS mode), and switches to `分词` (`'`) during active Chinese pinyin composing.
 * - Row 4 uses the standard 6-key Chinese bottom bar (`123`, `符`, `，`, `空格`, `中/En`, `换行`).
 */
object Pinyin26Layout {

    private fun isEnglishAsciiSymbol(text: String): Boolean =
        text.isNotEmpty() && text.all { it in '\u0021'..'\u007E' && !it.isLetterOrDigit() }

    private fun englishSymbolBadge(text: String): String? =
        if (isEnglishAsciiSymbol(text)) "EN" else null

    private fun opt(text: String) = PopupOption(
        label = text,
        action = KeyAction.CommitText(text),
        badge = englishSymbolBadge(text)
    )

    private fun pairOpt(open: String, close: String) =
        PopupOption("$open$close", KeyAction.CommitPair(open, close))

    private fun col(text: String) = CrossPopupColumn(opt(text))
    private fun col(option: PopupOption) = CrossPopupColumn(option)

    private data class Cn26KeyDef(
        val ch: Char,
        val upOption: PopupOption,
        val downOption: PopupOption,
        val rightCols: List<CrossPopupColumn>
    ) {
        fun buildCrossPopup(upper: Boolean): CrossPopupSpec {
            val oppositeCase = if (upper) ch.lowercase() else ch.uppercase()
            return CrossPopupSpec(
                up = listOf(upOption),
                down = listOf(downOption),
                left = listOf(CrossPopupColumn(PopupOption(oppositeCase, KeyAction.CommitText(oppositeCase)))),
                right = rightCols
            )
        }
    }

    // Row 1: q..p with digits 1..0 on top and Luanxu-aligned arithmetic/ASCII symbols in down + right wing
    private val ROW1_DEFS = listOf(
        Cn26KeyDef('q', opt("1"), opt("+"), listOf(col("±"))),
        Cn26KeyDef('w', opt("2"), opt("_"), listOf(col("°"))),
        Cn26KeyDef('e', opt("3"), opt("×"), listOf(col("*"))),
        Cn26KeyDef('r', opt("4"), opt("÷"), listOf(col("="))),
        Cn26KeyDef('t', opt("5"), opt("%"), listOf(col("^"))),
        Cn26KeyDef('y', opt("6"), opt("&"), listOf(col("|"))),
        Cn26KeyDef('u', opt("7"), opt("`"), listOf(col("~"))),
        Cn26KeyDef('i', opt("8"), opt("$"), listOf(col("€"))),
        Cn26KeyDef('o', opt("9"), opt("("), listOf(col("<"))),
        Cn26KeyDef('p', opt("0"), opt(")"), listOf(col(">")))
    )

    // Row 2: a..l with Luanxu-aligned structural symbols, CommitPair delimiters, and clause punctuation
    private val ROW2_DEFS = listOf(
        Cn26KeyDef('a', opt("～"), opt("~"), listOf(col("`"))),
        Cn26KeyDef('s', opt("-"), opt("—"), listOf(col("+"), col("="))),
        Cn26KeyDef('d', opt("——"), opt("_"), listOf(col("×"), col("÷"))),
        Cn26KeyDef('f', opt("/"), opt("\\"), listOf(col("|"))),
        Cn26KeyDef('g', pairOpt("（", "）"), opt("("), listOf(col(")"))),
        Cn26KeyDef('h', pairOpt("《", "》"), opt("<"), listOf(col(">"))),
        Cn26KeyDef('j', opt("："), opt(":"), listOf(col(";"))),
        Cn26KeyDef('k', opt("；"), opt(";"), listOf(col(":"))),
        Cn26KeyDef('l', pairOpt("“", "”"), pairOpt("‘", "’"), listOf(col("\""), col("'")))
    )

    // Row 3: z..m with Luanxu-aligned web/currency/Chinese sentence punctuation
    private val ROW3_DEFS = listOf(
        Cn26KeyDef('z', opt("@"), opt("&"), listOf(col("*"))),
        Cn26KeyDef('x', opt("."), opt("·"), listOf(col(pairOpt("「", "」")))),
        Cn26KeyDef('c', opt("#"), opt("￥"), listOf(col("$"), col("€"))),
        Cn26KeyDef('v', opt("、"), opt("/"), listOf(col("\\"))),
        Cn26KeyDef('b', opt("？"), opt("?"), listOf(col("！"))),
        Cn26KeyDef('n', opt("！"), opt("!"), listOf(col("？"))),
        Cn26KeyDef('m', opt("……"), opt("·"), listOf(col("—")))
    )

    fun build(
        shiftState: ShiftState = ShiftState.LOWER,
        isChineseComposing: Boolean = false,
        enterLabel: String = "换行",
        isHeightResizeActive: Boolean = false,
        symbolLabel: String = "符",
        spaceLabel: String = "空格"
    ): KeyboardLayout {
        val showSyllableSeparator = isChineseComposing && shiftState == ShiftState.LOWER
        val upper = !showSyllableSeparator && shiftState != ShiftState.LOWER
        val keys = mutableListOf<KeySpec>()
        val rowH = 0.25f
        val col10 = 0.10f

        fun addLetterKey(def: Cn26KeyDef, left: Float, top: Float, right: Float, bottom: Float) {
            val outChar = if (upper) def.ch.uppercaseChar() else def.ch.lowercaseChar()
            val display = outChar.toString()
            val popup = def.buildCrossPopup(upper)
            keys.add(
                KeySpec(
                    id = "cn26_${def.ch}",
                    primaryLabel = display,
                    flickUpLabel = def.upOption.label,
                    flickUpAction = def.upOption.action,
                    flickDownLabel = def.downOption.label,
                    flickDownAction = def.downOption.action,
                    showFlickDownHint = false,
                    longPressOptions = popup.allOptions,
                    crossPopup = popup,
                    primaryAction = KeyAction.RimeKey(outChar.code, outChar),
                    style = KeyStyle.NORMAL,
                    left = left,
                    top = top,
                    right = right,
                    bottom = bottom
                )
            )
        }

        // Row 1: q..p (10 * 0.10)
        ROW1_DEFS.forEachIndexed { idx, def ->
            addLetterKey(def, idx * col10, 0f, (idx + 1) * col10, rowH)
        }

        // Row 2: a..l centered with 0.05 margin on each side
        val r2Offset = 0.05f
        ROW2_DEFS.forEachIndexed { idx, def ->
            addLetterKey(def, r2Offset + idx * col10, rowH, r2Offset + (idx + 1) * col10, 2 * rowH)
        }

        // Row 3 Left (0.00..0.15): dynamic Shift/CapsLock when idle vs 分词 (') during Chinese composing
        if (showSyllableSeparator) {
            keys.add(
                KeySpec(
                    id = "cn26_sep",
                    primaryLabel = "分词",
                    primaryAction = KeyAction.RimeKey('\''.code, '\''),
                    style = KeyStyle.FUNCTION,
                    left = 0f,
                    top = 2 * rowH,
                    right = 0.15f,
                    bottom = 3 * rowH
                )
            )
        } else {
            val shiftLabel = when (shiftState) {
                ShiftState.LOWER -> "⇧"
                ShiftState.SHIFTED -> "⬆"
                ShiftState.CAPS_LOCK -> "⇪"
            }
            keys.add(
                KeySpec(
                    id = "cn26_shift",
                    primaryLabel = shiftLabel,
                    longPressAction = KeyAction.ToggleCapsLock,
                    primaryAction = KeyAction.Shift,
                    style = if (shiftState == ShiftState.LOWER) KeyStyle.FUNCTION else KeyStyle.ACCENT,
                    left = 0f,
                    top = 2 * rowH,
                    right = 0.15f,
                    bottom = 3 * rowH
                )
            )
        }

        // Row 3 Letters: z..m (7 * 0.10)
        ROW3_DEFS.forEachIndexed { idx, def ->
            addLetterKey(def, 0.15f + idx * col10, 2 * rowH, 0.15f + (idx + 1) * col10, 3 * rowH)
        }

        // Row 3 Right (0.85..1.00): Backspace
        keys.add(
            KeySpec(
                id = "cn26_backspace",
                primaryLabel = "⌫",
                flickUpLabel = "清空",
                flickUpAction = KeyAction.ClearComposition,
                primaryAction = KeyAction.Backspace,
                style = KeyStyle.FUNCTION,
                repeatable = true,
                left = 0.85f,
                top = 2 * rowH,
                right = 1f,
                bottom = 3 * rowH
            )
        )

        // Row 4: 6-key Chinese bar matching Luanxu 17 Uniform: 123 (0.14), 符 (0.12), ，/。(0.12), Space (0.34), 中/En (0.13), Enter (0.15)
        val r4Top = 3 * rowH
        val r4Bot = 1f
        val widths = floatArrayOf(0.14f, 0.12f, 0.12f, 0.34f, 0.13f, 0.15f)
        var x = 0f
        fun nextRect(idx: Int): Pair<Float, Float> {
            val l = x
            x += widths[idx]
            return l to x.coerceAtMost(1f)
        }

        val (l0, r0) = nextRect(0)
        keys.add(
            KeySpec(
                id = "cn26_123",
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
                id = "cn26_sym",
                primaryLabel = symbolLabel,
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
        val commaPopup = CrossPopupSpec(
            up = listOf(opt("。")),
            down = listOf(opt("、")),
            left = listOf(col(","), col(".")),
            right = listOf(col("？"), col("！"), col("："), col("；"))
        )
        keys.add(
            KeySpec(
                id = "cn26_comma",
                primaryLabel = "，",
                flickUpLabel = "。",
                flickUpAction = KeyAction.CommitText("。"),
                flickDownLabel = "、",
                flickDownAction = KeyAction.CommitText("、"),
                showFlickDownHint = false,
                longPressOptions = commaPopup.allOptions,
                crossPopup = commaPopup,
                primaryAction = KeyAction.CommitText("，"),
                style = KeyStyle.FUNCTION,
                left = l2, top = r4Top, right = r2, bottom = r4Bot
            )
        )

        val (l3, r3) = nextRect(3)
        keys.add(
            KeySpec(
                id = "cn26_space",
                primaryLabel = spaceLabel,
                secondaryLabel = if (shiftState == ShiftState.CAPS_LOCK && !showSyllableSeparator) "EN" else "拼音",
                primaryAction = KeyAction.Space,
                style = KeyStyle.SPACE,
                repeatable = true,
                left = l3, top = r4Top, right = r3, bottom = r4Bot
            )
        )

        val (l4, r4) = nextRect(4)
        keys.add(
            LanguageKeyFactory.build(
                id = "cn26_lang",
                indicator = LanguageIndicatorState.CHINESE,
                left = l4,
                top = r4Top,
                right = r4,
                bottom = r4Bot,
                isHeightResizeActive = isHeightResizeActive
            )
        )

        val (l5, r5) = nextRect(5)
        keys.add(
            KeySpec(
                id = "cn26_enter",
                primaryLabel = enterLabel,
                primaryAction = KeyAction.Enter,
                style = KeyStyle.ACCENT,
                left = l5, top = r4Top, right = r5, bottom = r4Bot
            )
        )

        return KeyboardLayout(
            id = "cn_pinyin_26",
            mode = InputMode.CHINESE,
            keys = keys,
            isCompactKeys = true,
            showCapsLockLed = true,
            capsLockActive = !showSyllableSeparator && shiftState == ShiftState.CAPS_LOCK
        )
    }
}
