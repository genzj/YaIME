package info.genzj.yaime.settings

import info.genzj.yaime.haptics.ClassicHapticDuration
import info.genzj.yaime.haptics.HapticStrength
import info.genzj.yaime.haptics.HapticTheme
import info.genzj.yaime.keyboard.model.ChineseLayoutMode
import info.genzj.yaime.keyboard.model.EnglishLayoutMode
import info.genzj.yaime.keyboard.model.Luanxu17GridStyle
import info.genzj.yaime.prefs.ImeSettings
import info.genzj.yaime.theme.ThemeAppearanceMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSummaryFormatterTest {

    @Test
    fun setupCardVisibilityFollowsEnableAndSelectState() {
        val notEnabled = SettingsSummaryFormatter.resolveImeSetupState(isEnabled = false, isSelected = false)
        assertEquals(ImeSetupState.NOT_ENABLED, notEnabled)
        assertTrue(SettingsSummaryFormatter.shouldShowSetupCard(notEnabled))

        val enabledOnly = SettingsSummaryFormatter.resolveImeSetupState(isEnabled = true, isSelected = false)
        assertEquals(ImeSetupState.ENABLED_NOT_SELECTED, enabledOnly)
        assertTrue(SettingsSummaryFormatter.shouldShowSetupCard(enabledOnly))

        val active = SettingsSummaryFormatter.resolveImeSetupState(isEnabled = true, isSelected = true)
        assertEquals(ImeSetupState.ACTIVE, active)
        assertFalse(SettingsSummaryFormatter.shouldShowSetupCard(active))
    }

    @Test
    fun chineseAndEnglishSummariesReflectSettings() {
        assertEquals(
            "26键全拼 · 简拼纠错 · 中英混输",
            SettingsSummaryFormatter.chineseSummary(ImeSettings())
        )
        val cn = SettingsSummaryFormatter.chineseSummary(
            ImeSettings(
                chineseMode = ChineseLayoutMode.LUANXU_17,
                luanxu17GridStyle = Luanxu17GridStyle.SPLIT_3X3,
                showLuanxuFinalsHint = false
            )
        )
        assertEquals("百度乱序17拼音 · 左右分离 · 隐藏韵母提示", cn)

        val en = SettingsSummaryFormatter.englishSummary(
            ImeSettings(englishMode = EnglishLayoutMode.T9_9, englishAutoCapitalize = false)
        )
        assertEquals("9键 T9 预测 · 关闭句首大写", en)
    }

    @Test
    fun themeHapticHeightAndGeneralSummariesFormatCleanly() {
        assertEquals(
            "默认 · 跟随系统（浅色）",
            SettingsSummaryFormatter.themeSummary("默认", ThemeAppearanceMode.FOLLOW_SYSTEM, isDark = false)
        )
        assertEquals(
            "默认 · 强制深色",
            SettingsSummaryFormatter.themeSummary("默认", ThemeAppearanceMode.FORCE_DARK, isDark = true)
        )

        assertEquals("已关闭", SettingsSummaryFormatter.hapticSummary(ImeSettings(hapticEnabled = false)))
        val classic = SettingsSummaryFormatter.hapticSummary(
            ImeSettings(
                hapticEnabled = true,
                hapticTheme = HapticTheme.CLASSIC,
                hapticStrength = HapticStrength.STRONG,
                hapticClassicDuration = ClassicHapticDuration.MEDIUM
            )
        )
        assertTrue(classic.contains(HapticTheme.CLASSIC.displayName))
        assertTrue(classic.contains(HapticStrength.STRONG.displayName))
        assertTrue(classic.contains(ClassicHapticDuration.MEDIUM.shortLabel))

        assertEquals(
            "竖屏 280 dp · 横屏 200 dp",
            SettingsSummaryFormatter.heightSummary(
                ImeSettings(keyboardHeightPortraitDp = 280, keyboardHeightLandscapeDp = 200)
            )
        )
        assertEquals(
            "标签：跟随输入布局 · 剪贴板保留 14 天",
            SettingsSummaryFormatter.generalSummary("跟随输入布局", 14)
        )
    }
}
