package info.genzj.yaime.keyboard.model

enum class InputMode {
    LUANXU_17,
    ENGLISH,
    NUMPAD_9,
    SYMBOLS,
    CLIPBOARD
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
    val action: KeyAction
)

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
    val longPressOptions: List<PopupOption> = emptyList(),
    val longPressAction: KeyAction? = null,
    val primaryAction: KeyAction,
    val style: KeyStyle = KeyStyle.NORMAL,
    val repeatable: Boolean = false,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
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
