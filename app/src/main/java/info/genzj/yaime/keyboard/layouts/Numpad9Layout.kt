package info.genzj.yaime.keyboard.layouts

import info.genzj.yaime.keyboard.model.CrossPopupColumn
import info.genzj.yaime.keyboard.model.CrossPopupSpec
import info.genzj.yaime.keyboard.model.InputMode
import info.genzj.yaime.keyboard.model.KeyAction
import info.genzj.yaime.keyboard.model.KeySpec
import info.genzj.yaime.keyboard.model.KeyStyle
import info.genzj.yaime.keyboard.model.KeyboardLayout
import info.genzj.yaime.keyboard.model.PopupOption

/**
 * 9-key numeric keypad with common numeric punctuation, flick extras, and symbol picker access.
 */
object Numpad9Layout {

    private fun opt(text: String) = PopupOption(text, KeyAction.CommitText(text))
    private fun col(text: String) = CrossPopupColumn(opt(text))

    fun build(
        enterLabel: String = "换行",
        symbolLabel: String = "符",
        spaceLabel: String = "空格",
        returnLabel: String = "返回"
    ): KeyboardLayout {
        val keys = mutableListOf<KeySpec>()
        val rowH = 0.25f
        val leftW = 0.18f
        val rightW = 0.20f
        val colW = (1f - leftW - rightW) / 3f

        // Left column: +, -, *, / (left edge -> side items sit cleanly on right)
        val leftOps = listOf(
            Triple("+", "±", listOf("=", "≈")),
            Triple("-", "_", listOf("—", "~")),
            Triple("*", "×", listOf("#", "·")),
            Triple("/", "÷", listOf("%", ":"))
        )
        leftOps.forEachIndexed { row, (sym, up, rightExtras) ->
            val popup = CrossPopupSpec(
                up = listOf(opt(up)),
                right = rightExtras.map { col(it) }
            )
            keys.add(
                KeySpec(
                    id = "num_op_$row",
                    primaryLabel = sym,
                    flickUpLabel = up,
                    flickUpAction = KeyAction.CommitText(up),
                    longPressOptions = popup.allOptions,
                    crossPopup = popup,
                    primaryAction = KeyAction.CommitText(sym),
                    style = KeyStyle.PUNCT_STRIP,
                    left = 0f,
                    top = row * rowH,
                    right = leftW,
                    bottom = (row + 1) * rowH
                )
            )
        }

        // Center 3x3 digits 1..9
        data class DigitDef(val digit: String, val up: String, val left: List<String>, val right: List<String>)
        val digits = listOf(
            DigitDef("1", "!", listOf("①"), listOf("一")),
            DigitDef("2", "@", listOf("②"), listOf("二")),
            DigitDef("3", "#", listOf("③"), listOf("三")),
            DigitDef("4", "￥", listOf("$"), listOf("€")),
            DigitDef("5", "%", listOf("‰"), listOf("⑤")),
            DigitDef("6", "^", listOf("°"), listOf("⑥")),
            DigitDef("7", "&", listOf("§"), listOf("⑦")),
            DigitDef("8", "(", listOf(")"), listOf("⑧")),
            DigitDef("9", ")", listOf("["), listOf("]"))
        )

        digits.forEachIndexed { index, def ->
            val r = index / 3
            val c = index % 3
            val l = leftW + c * colW
            val popup = CrossPopupSpec(
                up = listOf(opt(def.up)),
                left = def.left.map { col(it) },
                right = def.right.map { col(it) }
            )
            keys.add(
                KeySpec(
                    id = "num_${def.digit}",
                    primaryLabel = def.digit,
                    flickUpLabel = def.up,
                    flickUpAction = KeyAction.CommitText(def.up),
                    longPressOptions = popup.allOptions,
                    crossPopup = popup,
                    primaryAction = KeyAction.CommitText(def.digit),
                    style = KeyStyle.NORMAL,
                    left = l,
                    top = r * rowH,
                    right = l + colW,
                    bottom = (r + 1) * rowH
                )
            )
        }

        // Center Row 4: . | 0 | Space
        val r4Top = 3 * rowH
        val r4Bot = 1f
        val dotPopup = CrossPopupSpec(
            up = listOf(opt(",")),
            down = listOf(opt(":")),
            left = listOf(col(";")),
            right = listOf(col("…"))
        )
        keys.add(
            KeySpec(
                id = "num_dot",
                primaryLabel = ".",
                flickUpLabel = ",",
                flickUpAction = KeyAction.CommitText(","),
                flickDownLabel = ":",
                flickDownAction = KeyAction.CommitText(":"),
                longPressOptions = dotPopup.allOptions,
                crossPopup = dotPopup,
                primaryAction = KeyAction.CommitText("."),
                style = KeyStyle.NORMAL,
                left = leftW, top = r4Top, right = leftW + colW, bottom = r4Bot
            )
        )
        val zeroPopup = CrossPopupSpec(
            up = listOf(opt("00")),
            left = listOf(col("°")),
            right = listOf(col("○"))
        )
        keys.add(
            KeySpec(
                id = "num_0",
                primaryLabel = "0",
                flickUpLabel = "00",
                flickUpAction = KeyAction.CommitText("00"),
                longPressOptions = zeroPopup.allOptions,
                crossPopup = zeroPopup,
                primaryAction = KeyAction.CommitText("0"),
                style = KeyStyle.NORMAL,
                left = leftW + colW, top = r4Top, right = leftW + 2 * colW, bottom = r4Bot
            )
        )
        keys.add(
            KeySpec(
                id = "num_space",
                primaryLabel = spaceLabel,
                primaryAction = KeyAction.Space,
                style = KeyStyle.SPACE,
                repeatable = true,
                left = leftW + 2 * colW, top = r4Top, right = 1f - rightW, bottom = r4Bot
            )
        )

        // Right column: Backspace, 符, 返回, Enter
        val rightL = 1f - rightW
        keys.add(
            KeySpec(
                id = "num_backspace",
                primaryLabel = "⌫",
                primaryAction = KeyAction.Backspace,
                style = KeyStyle.FUNCTION,
                repeatable = true,
                left = rightL, top = 0f, right = 1f, bottom = rowH
            )
        )
        keys.add(
            KeySpec(
                id = "num_sym",
                primaryLabel = symbolLabel,
                flickUpLabel = "😀",
                flickUpAction = KeyAction.OpenEmoji,
                flickDownAction = KeyAction.OpenEmoji,
                longPressAction = KeyAction.OpenEmoji,
                primaryAction = KeyAction.OpenSymbols,
                style = KeyStyle.FUNCTION,
                left = rightL, top = rowH, right = 1f, bottom = 2 * rowH
            )
        )
        keys.add(
            KeySpec(
                id = "num_return",
                primaryLabel = returnLabel,
                primaryAction = KeyAction.ReturnPreviousMode,
                style = KeyStyle.FUNCTION,
                left = rightL, top = 2 * rowH, right = 1f, bottom = 3 * rowH
            )
        )
        keys.add(
            KeySpec(
                id = "num_enter",
                primaryLabel = enterLabel,
                primaryAction = KeyAction.Enter,
                style = KeyStyle.ACCENT,
                left = rightL, top = 3 * rowH, right = 1f, bottom = 1f
            )
        )

        return KeyboardLayout(
            id = "numpad_9",
            mode = InputMode.NUMPAD_9,
            keys = keys
        )
    }
}
