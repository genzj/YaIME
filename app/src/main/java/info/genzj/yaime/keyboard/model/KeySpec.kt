package info.genzj.yaime.keyboard.model

enum class InputMode {
    CHINESE,
    ENGLISH,
    NUMPAD_9,
    SYMBOLS,
    CLIPBOARD
}

enum class ChineseLayoutMode {
    FULL_PINYIN_26,
    LUANXU_17
}

enum class Luanxu17GridStyle {
    UNIFORM_6COL,
    SPLIT_3X3
}

enum class EnglishLayoutMode {
    QWERTY_26,
    T9_9
}

enum class ShiftState {
    LOWER,
    SHIFTED,
    CAPS_LOCK
}

enum class KeyStyle {
    NORMAL,
    FUNCTION,
    ACCENT,
    SPACE,
    PUNCT_STRIP
}

enum class LanguageIndicatorState {
    CHINESE,
    ENGLISH
}

sealed class KeyAction {
    data class RimeKey(val keyCode: Int, val rawChar: Char = keyCode.toChar()) : KeyAction()
    data class CommitText(val text: String) : KeyAction()
    data class CommitPair(val open: String, val close: String) : KeyAction()
    data object Backspace : KeyAction()
    data object Space : KeyAction()
    data object Enter : KeyAction()
    data object Shift : KeyAction()
    data object ToggleCapsLock : KeyAction()
    data object ToggleLanguage : KeyAction()
    data class SwitchMode(val mode: InputMode) : KeyAction()
    data object OpenSymbols : KeyAction()
    data object OpenEmoji : KeyAction()
    data object OpenClipboard : KeyAction()
    data object OpenSettings : KeyAction()
    data object ToggleHeightResize : KeyAction()
    data object ReturnPreviousMode : KeyAction()
    data object ClearComposition : KeyAction()
}

data class PopupOption(
    val label: String,
    val action: KeyAction,
    val badge: String? = null
)

enum class PopupLayoutMode {
    CROSS_2D,
    LINEAR_MENU
}

/**
 * One vertical column unit inside a Left or Right wing of a 2D cross popup.
 * Keeping an uppercase/lowercase letter pair in a single column guarantees both cases stay
 * aligned on the same side even when wings wrap or flip across screen edges.
 */
data class CrossPopupColumn(
    val primary: PopupOption,
    val secondary: PopupOption? = null
) {
    val options: List<PopupOption>
        get() = if (secondary != null) listOf(primary, secondary) else listOf(primary)
}

/**
 * Structured four-way long-press popup options centered on a pressed key.
 * [up] and [down] align with the key's flick-up / flick-down symbols; [left] and [right] hold
 * side candidates (English letter pairs, accented variants, or extra symbols).
 */
data class CrossPopupSpec(
    val up: List<PopupOption> = emptyList(),
    val down: List<PopupOption> = emptyList(),
    val left: List<CrossPopupColumn> = emptyList(),
    val right: List<CrossPopupColumn> = emptyList()
) {
    val allOptions: List<PopupOption>
        get() = up + down + left.flatMap { it.options } + right.flatMap { it.options }

    val isEmpty: Boolean
        get() = up.isEmpty() && down.isEmpty() && left.isEmpty() && right.isEmpty()
}

/**
 * A single key positioned in normalized [0f..1f] layout coordinates.
 */
data class KeySpec(
    val id: String,
    val primaryLabel: String,
    val languageIndicator: LanguageIndicatorState? = null,
    val secondaryLabel: String? = null,
    val flickUpLabel: String? = null,
    val flickUpAction: KeyAction? = null,
    val flickDownLabel: String? = null,
    val flickDownAction: KeyAction? = null,
    val showFlickDownHint: Boolean = true,
    val longPressOptions: List<PopupOption> = emptyList(),
    val crossPopup: CrossPopupSpec? = null,
    val popupLayoutMode: PopupLayoutMode = PopupLayoutMode.CROSS_2D,
    val longPressAction: KeyAction? = null,
    val primaryAction: KeyAction,
    val style: KeyStyle = KeyStyle.NORMAL,
    val repeatable: Boolean = false,
    val showCapsLockLedBar: Boolean = false,
    val capsLockLedActive: Boolean = false,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val hasLongPressPopup: Boolean
        get() = (crossPopup != null && !crossPopup.isEmpty) || longPressOptions.isNotEmpty()

    fun containsNormalized(nx: Float, ny: Float): Boolean {
        return nx >= left && nx <= right && ny >= top && ny <= bottom
    }
}

data class KeyboardLayout(
    val id: String,
    val mode: InputMode,
    val keys: List<KeySpec>,
    val isCompactKeys: Boolean = false,
    val showCapsLockLed: Boolean = false,
    val capsLockActive: Boolean = false
) {
    fun findKeyAt(nx: Float, ny: Float): KeySpec? {
        // Direct hit first
        keys.firstOrNull { it.containsNormalized(nx, ny) }?.let { return it }
        // Nearest key fallback for edge touches in gaps
        return keys.minByOrNull { key ->
            val cx = (key.left + key.right) * 0.5f
            val cy = (key.top + key.bottom) * 0.5f
            val dx = nx - cx
            val dy = ny - cy
            dx * dx + dy * dy
        }
    }
}
