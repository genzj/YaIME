package info.genzj.yaime.keyboard.layouts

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

    fun build(enterLabel: String = "换行"): KeyboardLayout {
        val keys = mutableListOf<KeySpec>()
        val rowH = 0.25f
        val leftW = 0.18f
        val rightW = 0.20f
        val colW = (1f - leftW - rightW) / 3f

        // Left column: +, -, *, /
        val leftOps = listOf(
            Triple("+", "±", listOf(opt("+"), opt("±"), opt("="))),
            Triple("-", "_", listOf(opt("-"), opt("_"), opt("—"))),
            Triple("*", "×", listOf(opt("*"), opt("×"), opt("#"))),
            Triple("/", "÷", listOf(opt("/"), opt("÷"), opt("%"), opt(":")))
        )
        leftOps.forEachIndexed { row, (sym, up, extras) ->
            keys.add(
                KeySpec(
                    id = "num_op_$row",
                    primaryLabel = sym,
                    flickUpLabel = up,
                    flickUpAction = KeyAction.CommitText(up),
                    longPressOptions = extras,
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
        val digits = listOf(
            Triple("1", "!", listOf(opt("1"), opt("①"), opt("一"))),
            Triple("2", "@", listOf(opt("2"), opt("②"), opt("二"))),
            Triple("3", "#", listOf(opt("3"), opt("③"), opt("三"))),
            Triple("4", "￥", listOf(opt("4"), opt("￥"), opt("$"), opt("€"))),
            Triple("5", "%", listOf(opt("5"), opt("%"), opt("‰"))),
            Triple("6", "^", listOf(opt("6"), opt("^"), opt("°"))),
            Triple("7", "&", listOf(opt("7"), opt("&"), opt("§"))),
            Triple("8", "(", listOf(opt("8"), opt("("), opt(")"))),
            Triple("9", ")", listOf(opt("9"), opt("["), opt("]")))
        )

        digits.forEachIndexed { index, (d, up, extras) ->
            val r = index / 3
            val c = index % 3
            val l = leftW + c * colW
            keys.add(
                KeySpec(
                    id = "num_$d",
                    primaryLabel = d,
                    flickUpLabel = up,
                    flickUpAction = KeyAction.CommitText(up),
                    longPressOptions = extras,
                    primaryAction = KeyAction.CommitText(d),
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
        keys.add(
            KeySpec(
                id = "num_dot",
                primaryLabel = ".",
                flickUpLabel = ",",
                flickUpAction = KeyAction.CommitText(","),
                flickDownLabel = ":",
                flickDownAction = KeyAction.CommitText(":"),
                longPressOptions = listOf(opt("."), opt(","), opt(":"), opt(";")),
                primaryAction = KeyAction.CommitText("."),
                style = KeyStyle.NORMAL,
                left = leftW, top = r4Top, right = leftW + colW, bottom = r4Bot
            )
        )
        keys.add(
            KeySpec(
                id = "num_0",
                primaryLabel = "0",
                flickUpLabel = "00",
                flickUpAction = KeyAction.CommitText("00"),
                longPressOptions = listOf(opt("0"), opt("00"), opt("°"), opt("○")),
                primaryAction = KeyAction.CommitText("0"),
                style = KeyStyle.NORMAL,
                left = leftW + colW, top = r4Top, right = leftW + 2 * colW, bottom = r4Bot
            )
        )
        keys.add(
            KeySpec(
                id = "num_space",
                primaryLabel = "空格",
                primaryAction = KeyAction.Space,
                style = KeyStyle.SPACE,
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
                primaryLabel = "符",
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
                primaryLabel = "返回",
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
