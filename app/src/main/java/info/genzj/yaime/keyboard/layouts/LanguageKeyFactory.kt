package info.genzj.yaime.keyboard.layouts

import info.genzj.yaime.keyboard.model.KeyAction
import info.genzj.yaime.keyboard.model.KeySpec
import info.genzj.yaime.keyboard.model.KeyStyle
import info.genzj.yaime.keyboard.model.LanguageIndicatorState
import info.genzj.yaime.keyboard.model.PopupLayoutMode
import info.genzj.yaime.keyboard.model.PopupOption

/**
 * Shared builder for the Chinese/English toggle key across all keyboard layouts so language
 * indicator state, flick-up Settings shortcut, and long-press floating menu stay consistent.
 */
internal object LanguageKeyFactory {
    const val CHINESE_SEGMENT = "中"
    const val ENGLISH_SEGMENT = "En"
    const val PRIMARY_LABEL = "$CHINESE_SEGMENT/$ENGLISH_SEGMENT"
    const val FLICK_UP_SETTINGS_LABEL = "⚙"
    const val OPTION_SETTINGS_LABEL = "⚙ 设置"
    const val OPTION_HEIGHT_RESIZE_LABEL = "↕ 高度调节"
    const val OPTION_HEIGHT_RESIZE_ACTIVE_LABEL = "✓ 高度调节"

    fun build(
        id: String,
        indicator: LanguageIndicatorState,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        isHeightResizeActive: Boolean = false
    ): KeySpec = KeySpec(
        id = id,
        primaryLabel = PRIMARY_LABEL,
        languageIndicator = indicator,
        flickUpLabel = FLICK_UP_SETTINGS_LABEL,
        flickUpAction = KeyAction.OpenSettings,
        longPressOptions = listOf(
            PopupOption(OPTION_SETTINGS_LABEL, KeyAction.OpenSettings),
            PopupOption(
                label = if (isHeightResizeActive) OPTION_HEIGHT_RESIZE_ACTIVE_LABEL else OPTION_HEIGHT_RESIZE_LABEL,
                action = KeyAction.ToggleHeightResize
            )
        ),
        popupLayoutMode = PopupLayoutMode.LINEAR_MENU,
        primaryAction = KeyAction.ToggleLanguage,
        style = KeyStyle.FUNCTION,
        left = left,
        top = top,
        right = right,
        bottom = bottom
    )
}
