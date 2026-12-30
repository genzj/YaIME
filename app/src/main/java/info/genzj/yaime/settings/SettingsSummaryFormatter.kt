package info.genzj.yaime.settings

import info.genzj.yaime.keyboard.model.ChineseLayoutMode
import info.genzj.yaime.keyboard.model.Luanxu17GridStyle
import info.genzj.yaime.keyboard.model.EnglishLayoutMode
import info.genzj.yaime.prefs.ImeSettings
import info.genzj.yaime.theme.ThemeAppearanceMode

/**
 * Pure-Kotlin state and summary helpers for the multi-level Settings hub.
 * Decoupled from Android Views so all conditional visibility and summary formatting
 * rules stay unit-testable on the JVM.
 */
enum class ImeSetupState {
    NOT_ENABLED,
    ENABLED_NOT_SELECTED,
    ACTIVE
}

object SettingsSummaryFormatter {

    fun resolveImeSetupState(isEnabled: Boolean, isSelected: Boolean): ImeSetupState = when {
        isEnabled && isSelected -> ImeSetupState.ACTIVE
        isEnabled -> ImeSetupState.ENABLED_NOT_SELECTED
        else -> ImeSetupState.NOT_ENABLED
    }

    fun shouldShowSetupCard(state: ImeSetupState): Boolean = state != ImeSetupState.ACTIVE

    fun setupStatusText(state: ImeSetupState): String = when (state) {
        ImeSetupState.ACTIVE -> "状态：已启用并设为当前输入法"
        ImeSetupState.ENABLED_NOT_SELECTED -> "已在系统启用，点击“切换为 YaIME”即可使用"
        ImeSetupState.NOT_ENABLED -> "尚未启用，请先在系统设置中开启 YaIME"
    }

    fun chineseSummary(settings: ImeSettings): String = when (settings.chineseMode) {
        ChineseLayoutMode.FULL_PINYIN_26 -> "26键全拼 · 简拼纠错 · 中英混输"
        ChineseLayoutMode.LUANXU_17 -> {
            val style = when (settings.luanxu17GridStyle) {
                Luanxu17GridStyle.UNIFORM_6COL -> "6列均匀"
                Luanxu17GridStyle.SPLIT_3X3 -> "左右分离"
            }
            val hint = if (settings.showLuanxuFinalsHint) "显示韵母提示" else "隐藏韵母提示"
            "百度乱序17拼音 · $style · $hint"
        }
    }

    fun englishSummary(settings: ImeSettings): String {
        val mode = when (settings.englishMode) {
            EnglishLayoutMode.QWERTY_26 -> "26键全键盘"
            EnglishLayoutMode.T9_9 -> "9键 T9 预测"
        }
        val autoCap = if (settings.englishAutoCapitalize) "句首自动大写" else "关闭句首大写"
        return "$mode · $autoCap"
    }

    fun themeSummary(
        themeDisplayName: String,
        appearanceMode: ThemeAppearanceMode,
        isDark: Boolean
    ): String {
        val modePart = when (appearanceMode) {
            ThemeAppearanceMode.FORCE_DARK -> "强制深色"
            ThemeAppearanceMode.FOLLOW_SYSTEM -> "跟随系统（${if (isDark) "深色" else "浅色"}）"
        }
        return "$themeDisplayName · $modePart"
    }

    fun heightSummary(settings: ImeSettings): String {
        return "竖屏 ${settings.keyboardHeightPortraitDp} dp · 横屏 ${settings.keyboardHeightLandscapeDp} dp"
    }

    fun hapticSummary(settings: ImeSettings): String {
        if (!settings.hapticEnabled) return "已关闭"
        return buildString {
            append(settings.hapticTheme.displayName)
            append(" · ")
            append(settings.hapticStrength.displayName)
            if (settings.hapticTheme.supportsCustomDuration) {
                append(" · ")
                append(settings.hapticClassicDuration.shortLabel)
            }
        }
    }

    fun generalSummary(uiLabelName: String, clipboardTtlDays: Int): String {
        return "标签：$uiLabelName · 剪贴板保留 $clipboardTtlDays 天"
    }
}
