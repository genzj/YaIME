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

/**
 * Baidu Luanxu 17 Pinyin (百度乱序17拼音) keyboard definitions.
 * Supports both 6-column uniform grid and split 3+3 grid with center punctuation column.
 */
object Luanxu17Layouts {

    private data class LxKeyDef(
        val id: String,
        val label: String,
        val code: Char,
        val finalsHint: String,
        val flickUpLabel: String,
        val flickUpAction: KeyAction,
        val flickDownLabel: String,
        val flickDownAction: KeyAction,
        val leftCols: List<CrossPopupColumn>,
        val rightCols: List<CrossPopupColumn>
    ) {
        fun buildCrossPopup(): CrossPopupSpec = CrossPopupSpec(
            up = listOf(PopupOption(flickUpLabel, flickUpAction, badge = englishSymbolBadge(flickUpLabel))),
            down = listOf(PopupOption(flickDownLabel, flickDownAction, badge = englishSymbolBadge(flickDownLabel))),
            left = leftCols,
            right = rightCols
        )
    }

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
    private fun casePair(lower: String) = CrossPopupColumn(opt(lower), opt(lower.uppercase()))

    // Exact 17 keys of Baidu Luanxu 17 Pinyin (3 rows: 6, 6, 5).
    // Up/Down align strictly with flickUp/flickDown; Left/Right hold paired English letters
    // (covering all 26 a-z and A-Z with same-letter upper/lower kept on the same side) plus
    // handy extra symbols on sparse keys.
    private val ROW1_DEFS = listOf(
        LxKeyDef(
            "hp", "HP", 'h', "a ia ua", "1", KeyAction.CommitText("1"), "+", KeyAction.CommitText("+"),
            leftCols = listOf(casePair("h")),
            rightCols = listOf(casePair("p"), casePair("a"))
        ),
        LxKeyDef(
            "sh", "Sh", 's', "en in", "2", KeyAction.CommitText("2"), "-", KeyAction.CommitText("-"),
            leftCols = listOf(casePair("s")),
            rightCols = listOf(col("—"), col("×"))
        ),
        LxKeyDef(
            "zh", "Zh", 'z', "ang iao", "3", KeyAction.CommitText("3"), "*", KeyAction.CommitText("*"),
            leftCols = listOf(casePair("z")),
            rightCols = listOf(col("<"), col(">"))
        ),
        LxKeyDef(
            "b", "B", 'b', "ao iong", "4", KeyAction.CommitText("4"), "/", KeyAction.CommitText("/"),
            leftCols = listOf(casePair("b")),
            rightCols = listOf(col("÷"), col("|"))
        ),
        LxKeyDef(
            "oxv", "oXv", 'x', "uai uan", "5", KeyAction.CommitText("5"), "%", KeyAction.CommitText("%"),
            leftCols = listOf(casePair("o"), casePair("x")),
            rightCols = listOf(casePair("v"))
        ),
        LxKeyDef(
            "ms", "MS", 'm', "ie uo", "“”", KeyAction.CommitPair("“", "”"), "‘’", KeyAction.CommitPair("‘", "’"),
            leftCols = listOf(casePair("m")),
            rightCols = listOf(casePair("s"))
        )
    )

    private val ROW2_DEFS = listOf(
        LxKeyDef(
            "l", "L", 'l', "ai ue", "6", KeyAction.CommitText("6"), "……", KeyAction.CommitText("……"),
            leftCols = listOf(casePair("l")),
            rightCols = listOf(col("·"), col(pairOpt("「", "」")))
        ),
        LxKeyDef(
            "d", "D", 'd', "u", "7", KeyAction.CommitText("7"), "_", KeyAction.CommitText("_"),
            leftCols = listOf(casePair("d")),
            rightCols = listOf(casePair("u"), CrossPopupColumn(opt("±"), opt("°")))
        ),
        LxKeyDef(
            "y", "Y", 'y', "eng ing", "8", KeyAction.CommitText("8"), "——", KeyAction.CommitText("——"),
            leftCols = listOf(casePair("y")),
            rightCols = listOf(col("\""), col("'"))
        ),
        LxKeyDef(
            "wz", "WZ", 'w', "e", "9", KeyAction.CommitText("9"), "=", KeyAction.CommitText("="),
            leftCols = listOf(casePair("w")),
            rightCols = listOf(casePair("z"), casePair("e"))
        ),
        LxKeyDef(
            "jk", "JK", 'j', "i", "0", KeyAction.CommitText("0"), "《》", KeyAction.CommitPair("《", "》"),
            leftCols = listOf(casePair("j"), casePair("k")),
            rightCols = listOf(casePair("i"))
        ),
        LxKeyDef(
            "nr", "NR", 'n', "an", "（）", KeyAction.CommitPair("（", "）"), "【】", KeyAction.CommitPair("【", "】"),
            leftCols = listOf(casePair("n")),
            rightCols = listOf(casePair("r"))
        )
    )

    private val ROW3_DEFS = listOf(
        LxKeyDef(
            "ch", "Ch", 'c', "iang ui", "、", KeyAction.CommitText("、"), "￥", KeyAction.CommitText("￥"),
            leftCols = listOf(casePair("c")),
            rightCols = listOf(col("$"), col("€"))
        ),
        LxKeyDef(
            "q", "Q~", 'q', "ian uang", "@", KeyAction.CommitText("@"), "&", KeyAction.CommitText("&"),
            leftCols = listOf(casePair("q")),
            rightCols = listOf(col("～"), col("`"), col("~"), col("#"))
        ),
        LxKeyDef(
            "g", "G", 'g', "ei un", "：", KeyAction.CommitText("："), "^", KeyAction.CommitText("^"),
            leftCols = listOf(casePair("g")),
            rightCols = listOf(col(":"), col(";"))
        ),
        LxKeyDef(
            "cf", "CF", 'f', "iu ou", "？", KeyAction.CommitText("？"), "\\", KeyAction.CommitText("\\"),
            leftCols = listOf(casePair("c"), casePair("f")),
            rightCols = listOf(col("?"), col("/"))
        ),
        LxKeyDef(
            "t", "T", 't', "er ong", "！", KeyAction.CommitText("！"), "；", KeyAction.CommitText("；"),
            leftCols = listOf(casePair("t")),
            rightCols = listOf(col("!"), col(";"))
        )
    )

    fun buildUniform6Col(
        showFinalsHint: Boolean,
        enterLabel: String = "换行",
        isHeightResizeActive: Boolean = false,
        symbolLabel: String = "符"
    ): KeyboardLayout {
        val keys = mutableListOf<KeySpec>()
        val rowH = 0.25f
        val colW = 1f / 6f

        fun addLxKey(def: LxKeyDef, row: Int, col: Int) {
            val popup = def.buildCrossPopup()
            keys.add(
                KeySpec(
                    id = "lx_${def.id}",
                    primaryLabel = def.label,
                    secondaryLabel = if (showFinalsHint) def.finalsHint else null,
                    flickUpLabel = def.flickUpLabel,
                    flickUpAction = def.flickUpAction,
                    flickDownLabel = def.flickDownLabel,
                    flickDownAction = def.flickDownAction,
                    longPressOptions = popup.allOptions,
                    crossPopup = popup,
                    primaryAction = KeyAction.RimeKey(def.code.code, def.code),
                    style = KeyStyle.NORMAL,
                    left = col * colW,
                    top = row * rowH,
                    right = (col + 1) * colW,
                    bottom = (row + 1) * rowH
                )
            )
        }

        ROW1_DEFS.forEachIndexed { c, def -> addLxKey(def, 0, c) }
        ROW2_DEFS.forEachIndexed { c, def -> addLxKey(def, 1, c) }
        ROW3_DEFS.forEachIndexed { c, def -> addLxKey(def, 2, c) }

        // Row 3 Col 6: Backspace
        keys.add(
            KeySpec(
                id = "lx_backspace",
                primaryLabel = "⌫",
                flickUpLabel = "清空",
                flickUpAction = KeyAction.ClearComposition,
                primaryAction = KeyAction.Backspace,
                style = KeyStyle.FUNCTION,
                repeatable = true,
                left = 5 * colW,
                top = 2 * rowH,
                right = 1f,
                bottom = 3 * rowH
            )
        )

        // Row 4: 123 (0.14), 符 (0.12), ，/。(0.12), Space (0.34), 中/En (0.13), Enter (0.15)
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
                id = "lx_123",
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
                id = "lx_sym",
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
                id = "lx_comma",
                primaryLabel = "，",
                flickUpLabel = "。",
                flickUpAction = KeyAction.CommitText("。"),
                flickDownLabel = "、",
                flickDownAction = KeyAction.CommitText("、"),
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
                id = "lx_space",
                primaryLabel = "空格",
                secondaryLabel = "拼音",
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
            LanguageKeyFactory.build(
                id = "lx_lang",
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
                id = "lx_enter",
                primaryLabel = enterLabel,
                primaryAction = KeyAction.Enter,
                style = KeyStyle.ACCENT,
                left = l5, top = r4Top, right = r5, bottom = r4Bot
            )
        )

        return KeyboardLayout(
            id = "luanxu17_uniform_6col",
            mode = InputMode.LUANXU_17,
            keys = keys
        )
    }

    fun buildSplit3x3(
        showFinalsHint: Boolean,
        enterLabel: String = "换行",
        isHeightResizeActive: Boolean = false,
        symbolLabel: String = "符"
    ): KeyboardLayout {
        val keys = mutableListOf<KeySpec>()
        val rowH = 0.25f
        val centerW = 0.11f
        val sideColW = (1f - centerW) / 6f // 3 cols left + 3 cols right
        val rightStart = 3 * sideColW + centerW

        fun colBounds(colIndex: Int): Pair<Float, Float> {
            return if (colIndex < 3) {
                (colIndex * sideColW) to ((colIndex + 1) * sideColW)
            } else {
                val rc = colIndex - 3
                (rightStart + rc * sideColW) to (rightStart + (rc + 1) * sideColW)
            }
        }

        fun addLxKey(def: LxKeyDef, row: Int, col: Int) {
            val (l, r) = colBounds(col)
            val popup = def.buildCrossPopup()
            keys.add(
                KeySpec(
                    id = "lx_split_${def.id}",
                    primaryLabel = def.label,
                    secondaryLabel = if (showFinalsHint) def.finalsHint else null,
                    flickUpLabel = def.flickUpLabel,
                    flickUpAction = def.flickUpAction,
                    flickDownLabel = def.flickDownLabel,
                    flickDownAction = def.flickDownAction,
                    longPressOptions = popup.allOptions,
                    crossPopup = popup,
                    primaryAction = KeyAction.RimeKey(def.code.code, def.code),
                    style = KeyStyle.NORMAL,
                    left = l,
                    top = row * rowH,
                    right = r,
                    bottom = (row + 1) * rowH
                )
            )
        }

        ROW1_DEFS.forEachIndexed { c, def -> addLxKey(def, 0, c) }
        ROW2_DEFS.forEachIndexed { c, def -> addLxKey(def, 1, c) }
        ROW3_DEFS.forEachIndexed { c, def -> addLxKey(def, 2, c) }

        // Right R3C3: Backspace
        val (bsL, bsR) = colBounds(5)
        keys.add(
            KeySpec(
                id = "lx_split_backspace",
                primaryLabel = "⌫",
                flickUpLabel = "清空",
                flickUpAction = KeyAction.ClearComposition,
                primaryAction = KeyAction.Backspace,
                style = KeyStyle.FUNCTION,
                repeatable = true,
                left = bsL, top = 2 * rowH, right = bsR, bottom = 3 * rowH
            )
        )

        // Center vertical punctuation column spanning rows 0..2 (height 0.75 divided into 4 stacked keys)
        val centerL = 3 * sideColW
        val centerR = centerL + centerW
        data class CenterPunctDef(val main: String, val up: String, val left: String, val right: String)
        val centerPuncts = listOf(
            CenterPunctDef("，", "、", ",", "；"),
            CenterPunctDef("。", "……", ".", "·"),
            CenterPunctDef("？", "！", "?", "!"),
            CenterPunctDef("：", "；", ":", ";")
        )
        val pH = (3 * rowH) / centerPuncts.size
        centerPuncts.forEachIndexed { idx, def ->
            val popup = CrossPopupSpec(
                up = listOf(opt(def.up)),
                left = listOf(col(def.left)),
                right = listOf(col(def.right))
            )
            keys.add(
                KeySpec(
                    id = "lx_split_p$idx",
                    primaryLabel = def.main,
                    flickUpLabel = def.up,
                    flickUpAction = KeyAction.CommitText(def.up),
                    longPressOptions = popup.allOptions,
                    crossPopup = popup,
                    primaryAction = KeyAction.CommitText(def.main),
                    style = KeyStyle.PUNCT_STRIP,
                    left = centerL,
                    top = idx * pH,
                    right = centerR,
                    bottom = (idx + 1) * pH
                )
            )
        }

        // Row 4: 123 (0.15), 符 (0.13), Space (0.42), 中/En (0.14), Enter (0.16)
        val r4Top = 3 * rowH
        val r4Bot = 1f
        val widths = floatArrayOf(0.15f, 0.13f, 0.42f, 0.14f, 0.16f)
        var x = 0f
        fun nextRect(idx: Int): Pair<Float, Float> {
            val l = x
            x += widths[idx]
            return l to x.coerceAtMost(1f)
        }

        val (l0, r0) = nextRect(0)
        keys.add(
            KeySpec(
                id = "lx_split_123",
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
                id = "lx_split_sym",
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
        keys.add(
            KeySpec(
                id = "lx_split_space",
                primaryLabel = "空格",
                secondaryLabel = "拼音",
                flickUpLabel = "中/En",
                flickUpAction = KeyAction.ToggleLanguage,
                longPressAction = KeyAction.ToggleLanguage,
                primaryAction = KeyAction.Space,
                style = KeyStyle.SPACE,
                left = l2, top = r4Top, right = r2, bottom = r4Bot
            )
        )

        val (l3, r3) = nextRect(3)
        keys.add(
            LanguageKeyFactory.build(
                id = "lx_split_lang",
                indicator = LanguageIndicatorState.CHINESE,
                left = l3,
                top = r4Top,
                right = r3,
                bottom = r4Bot,
                isHeightResizeActive = isHeightResizeActive
            )
        )

        val (l4, r4) = nextRect(4)
        keys.add(
            KeySpec(
                id = "lx_split_enter",
                primaryLabel = enterLabel,
                primaryAction = KeyAction.Enter,
                style = KeyStyle.ACCENT,
                left = l4, top = r4Top, right = r4, bottom = r4Bot
            )
        )

        return KeyboardLayout(
            id = "luanxu17_split_3x3",
            mode = InputMode.LUANXU_17,
            keys = keys
        )
    }
}
