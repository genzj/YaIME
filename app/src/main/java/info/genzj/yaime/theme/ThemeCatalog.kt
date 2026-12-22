package info.genzj.yaime.theme

import android.content.Context
import android.content.res.Configuration

/**
 * Centralized single source of truth for all YaIME theme families and palette resolution.
 *
 * To add a new theme in the future, append a single [ThemeSpec] to [ALL]; Settings, Theme Preview,
 * preference persistence, live IME theming, and automated contrast unit tests pick it up
 * automatically.
 */
object ThemeCatalog {

    const val DEFAULT_THEME_ID = "default"

    val DEFAULT = ThemeSpec(
        id = DEFAULT_THEME_ID,
        displayName = "默认",
        subtitle = "清爽现代 · Material 质感",
        lightVariantLabel = "浅色",
        darkVariantLabel = "深色",
        light = ThemePalette.build(
            isDark = false,
            settingsBackground = 0xFFEFF2F7.toInt(),
            keyboardBackground = 0xFFECEFF4.toInt(),
            toolbarBackground = 0xFFF4F6FA.toInt(),
            normalKeyFill = 0xFFFFFFFF.toInt(),
            normalKeyPressed = 0xFFDCE6F5.toInt(),
            functionKeyFill = 0xFFD8DFE9.toInt(),
            functionKeyPressed = 0xFFC5D0E0.toInt(),
            punctStripFill = 0xFFE1E7F0.toInt(),
            punctStripPressed = 0xFFCBD6E6.toInt(),
            accentKeyFill = 0xFF1A73E8.toInt(),
            accentKeyPressed = 0xFF1558B0.toInt(),
            accentText = 0xFFFFFFFF.toInt(),
            accentReadable = 0xFF1863C7.toInt(),
            accentSoftText = 0xFF1558B0.toInt(),
            primaryText = 0xFF1A1C1E.toInt(),
            secondaryText = 0xFF4B5563.toInt(),
            hintText = 0xFF6B7280.toInt(),
            popupSurface = 0xFFFFFFFF.toInt(),
            dangerSurface = 0xFFFFF5F5.toInt(),
            dangerText = 0xFFB91C1C.toInt(),
            dangerArmedFill = 0xFFDC2626.toInt(),
            dangerArmedText = 0xFFFFFFFF.toInt(),
            toastSurface = 0xFF1F2937.toInt(),
            toastText = 0xFFFFFFFF.toInt(),
            successColor = 0xFF16A34A.toInt(),
            infoColor = 0xFF60A5FA.toInt(),
            keyStroke = 0x12000000,
            popupStroke = 0x22000000,
            divider = 0x18000000
        ),
        dark = ThemePalette.build(
            isDark = true,
            settingsBackground = 0xFF121417.toInt(),
            keyboardBackground = 0xFF15171A.toInt(),
            toolbarBackground = 0xFF1B1E23.toInt(),
            normalKeyFill = 0xFF2A2E35.toInt(),
            normalKeyPressed = 0xFF3E4756.toInt(),
            functionKeyFill = 0xFF20242A.toInt(),
            functionKeyPressed = 0xFF323842.toInt(),
            punctStripFill = 0xFF232830.toInt(),
            punctStripPressed = 0xFF353D4A.toInt(),
            accentKeyFill = 0xFF4C8DF6.toInt(),
            accentKeyPressed = 0xFF6BA3F9.toInt(),
            accentText = 0xFF0B1629.toInt(),
            accentReadable = 0xFF78B0FF.toInt(),
            accentSoftText = 0xFF8AB9FF.toInt(),
            primaryText = 0xFFF1F3F5.toInt(),
            secondaryText = 0xFFA8B1BE.toInt(),
            hintText = 0xFF8892A0.toInt(),
            popupSurface = 0xFF2F3540.toInt(),
            dangerSurface = 0xFF2E2326.toInt(),
            dangerText = 0xFFFCA5A5.toInt(),
            dangerArmedFill = 0xFFC62828.toInt(),
            dangerArmedText = 0xFFFFFFFF.toInt(),
            toastSurface = 0xFF2F3540.toInt(),
            toastText = 0xFFF1F3F5.toInt(),
            successColor = 0xFF34D399.toInt(),
            infoColor = 0xFF93C5FD.toInt(),
            keyStroke = 0x18FFFFFF,
            popupStroke = 0x30FFFFFF,
            divider = 0x1FFFFFFF
        )
    )

    val SOLARIZED = ThemeSpec(
        id = "solarized",
        displayName = "Solarized",
        subtitle = "经典护眼 · 暖米与深青",
        lightVariantLabel = "Light",
        darkVariantLabel = "Dark",
        light = ThemePalette.build(
            isDark = false,
            settingsBackground = 0xFFF7F0DC.toInt(),
            keyboardBackground = 0xFFE5DEC9.toInt(),
            toolbarBackground = 0xFFEEE8D5.toInt(),
            normalKeyFill = 0xFFFDF6E3.toInt(),
            normalKeyPressed = 0xFFE2DAC3.toInt(),
            functionKeyFill = 0xFFDBD3BC.toInt(),
            functionKeyPressed = 0xFFCCC3AA.toInt(),
            punctStripFill = 0xFFE6DFCA.toInt(),
            punctStripPressed = 0xFFD8D0B9.toInt(),
            accentKeyFill = 0xFF1F75B5.toInt(),
            accentKeyPressed = 0xFF185E93.toInt(),
            accentText = 0xFFFFFFFF.toInt(),
            accentReadable = 0xFF1866A0.toInt(),
            accentSoftText = 0xFF16736D.toInt(),
            primaryText = 0xFF3A4F56.toInt(),
            secondaryText = 0xFF586E75.toInt(),
            hintText = 0xFF657B83.toInt(),
            popupSurface = 0xFFFDF6E3.toInt(),
            dangerSurface = 0xFFFBECE6.toInt(),
            dangerText = 0xFFB02522.toInt(),
            dangerArmedFill = 0xFFCB2B28.toInt(),
            dangerArmedText = 0xFFFFFFFF.toInt(),
            toastSurface = 0xFF073642.toInt(),
            toastText = 0xFFFDF6E3.toInt(),
            successColor = 0xFF6A7D00.toInt(),
            infoColor = 0xFF2AA198.toInt()
        ),
        dark = ThemePalette.build(
            isDark = true,
            settingsBackground = 0xFF00242E.toInt(),
            keyboardBackground = 0xFF00212B.toInt(),
            toolbarBackground = 0xFF002B36.toInt(),
            normalKeyFill = 0xFF0B3F4D.toInt(),
            normalKeyPressed = 0xFF175364.toInt(),
            functionKeyFill = 0xFF06313D.toInt(),
            functionKeyPressed = 0xFF104554.toInt(),
            punctStripFill = 0xFF073642.toInt(),
            punctStripPressed = 0xFF124B5A.toInt(),
            accentKeyFill = 0xFF3598DF.toInt(),
            accentKeyPressed = 0xFF268BD2.toInt(),
            accentText = 0xFF001B22.toInt(),
            accentReadable = 0xFF5AB6F2.toInt(),
            accentSoftText = 0xFF43C9BF.toInt(),
            primaryText = 0xFFC5D2D2.toInt(),
            secondaryText = 0xFF93A1A1.toInt(),
            hintText = 0xFF778F96.toInt(),
            popupSurface = 0xFF104958.toInt(),
            dangerSurface = 0xFF2E1E22.toInt(),
            dangerText = 0xFFF6968F.toInt(),
            dangerArmedFill = 0xFFC82D2A.toInt(),
            dangerArmedText = 0xFFFFFFFF.toInt(),
            toastSurface = 0xFF104958.toInt(),
            toastText = 0xFFEEE8D5.toInt(),
            successColor = 0xFFA4BF1B.toInt(),
            infoColor = 0xFF2AA198.toInt()
        )
    )

    val SELENIZED = ThemeSpec(
        id = "selenized",
        displayName = "Selenized",
        subtitle = "感知均衡 · 温润青碧",
        lightVariantLabel = "Light",
        darkVariantLabel = "Dark",
        light = ThemePalette.build(
            isDark = false,
            settingsBackground = 0xFFF5EDD6.toInt(),
            keyboardBackground = 0xFFE2D9C0.toInt(),
            toolbarBackground = 0xFFECE3CC.toInt(),
            normalKeyFill = 0xFFFBF3DB.toInt(),
            normalKeyPressed = 0xFFE0D7BE.toInt(),
            functionKeyFill = 0xFFD5CDB6.toInt(),
            functionKeyPressed = 0xFFC6BEA6.toInt(),
            punctStripFill = 0xFFE3DBC4.toInt(),
            punctStripPressed = 0xFFD4CCB5.toInt(),
            accentKeyFill = 0xFF007D73.toInt(),
            accentKeyPressed = 0xFF00645C.toInt(),
            accentText = 0xFFFFFFFF.toInt(),
            accentReadable = 0xFF006D64.toInt(),
            accentSoftText = 0xFF0065BE.toInt(),
            primaryText = 0xFF3A4D53.toInt(),
            secondaryText = 0xFF53676D.toInt(),
            hintText = 0xFF6B7B7E.toInt(),
            popupSurface = 0xFFFBF3DB.toInt(),
            dangerSurface = 0xFFFBE9E7.toInt(),
            dangerText = 0xFFB41C26.toInt(),
            dangerArmedFill = 0xFFD2212D.toInt(),
            dangerArmedText = 0xFFFFFFFF.toInt(),
            toastSurface = 0xFF184956.toInt(),
            toastText = 0xFFFBF3DB.toInt(),
            successColor = 0xFF489100.toInt(),
            infoColor = 0xFF0072D4.toInt()
        ),
        dark = ThemePalette.build(
            isDark = true,
            settingsBackground = 0xFF0D333E.toInt(),
            keyboardBackground = 0xFF0C303A.toInt(),
            toolbarBackground = 0xFF103C48.toInt(),
            normalKeyFill = 0xFF1C505E.toInt(),
            normalKeyPressed = 0xFF2D5B69.toInt(),
            functionKeyFill = 0xFF154451.toInt(),
            functionKeyPressed = 0xFF235462.toInt(),
            punctStripFill = 0xFF184956.toInt(),
            punctStripPressed = 0xFF275866.toInt(),
            accentKeyFill = 0xFF41C7B9.toInt(),
            accentKeyPressed = 0xFF2EB2A4.toInt(),
            accentText = 0xFF08252D.toInt(),
            accentReadable = 0xFF53D6C8.toInt(),
            accentSoftText = 0xFF6FAEF9.toInt(),
            primaryText = 0xFFCAD8D9.toInt(),
            secondaryText = 0xFFADBCBC.toInt(),
            hintText = 0xFF849CA3.toInt(),
            popupSurface = 0xFF225968.toInt(),
            dangerSurface = 0xFF3A252B.toInt(),
            dangerText = 0xFFFA948F.toInt(),
            dangerArmedFill = 0xFFD23A36.toInt(),
            dangerArmedText = 0xFFFFFFFF.toInt(),
            toastSurface = 0xFF225968.toInt(),
            toastText = 0xFFCAD8D9.toInt(),
            successColor = 0xFF75B938.toInt(),
            infoColor = 0xFF4695F7.toInt()
        )
    )

    val GRUVBOX = ThemeSpec(
        id = "gruvbox",
        displayName = "Gruvbox",
        subtitle = "复古暖棕 · 经典终端质感",
        lightVariantLabel = "Light",
        darkVariantLabel = "Dark",
        light = ThemePalette.build(
            isDark = false,
            settingsBackground = 0xFFF4E7BE.toInt(),
            keyboardBackground = 0xFFE2D3A8.toInt(),
            toolbarBackground = 0xFFEBDBB2.toInt(),
            normalKeyFill = 0xFFFBF1C7.toInt(),
            normalKeyPressed = 0xFFE4D4AC.toInt(),
            functionKeyFill = 0xFFD5C4A1.toInt(),
            functionKeyPressed = 0xFFC4B28E.toInt(),
            punctStripFill = 0xFFE3D3AC.toInt(),
            punctStripPressed = 0xFFD4C39F.toInt(),
            accentKeyFill = 0xFFAF3A03.toInt(),
            accentKeyPressed = 0xFF8F2F02.toInt(),
            accentText = 0xFFFBF1C7.toInt(),
            accentReadable = 0xFF9D3202.toInt(),
            accentSoftText = 0xFF076678.toInt(),
            primaryText = 0xFF282828.toInt(),
            secondaryText = 0xFF504945.toInt(),
            hintText = 0xFF665C54.toInt(),
            popupSurface = 0xFFFBF1C7.toInt(),
            dangerSurface = 0xFFF9E5DF.toInt(),
            dangerText = 0xFF9D0006.toInt(),
            dangerArmedFill = 0xFFCC241D.toInt(),
            dangerArmedText = 0xFFFBF1C7.toInt(),
            toastSurface = 0xFF3C3836.toInt(),
            toastText = 0xFFFBF1C7.toInt(),
            successColor = 0xFF79740E.toInt(),
            infoColor = 0xFF076678.toInt()
        ),
        dark = ThemePalette.build(
            isDark = true,
            settingsBackground = 0xFF222120.toInt(),
            keyboardBackground = 0xFF1D2021.toInt(),
            toolbarBackground = 0xFF282828.toInt(),
            normalKeyFill = 0xFF3C3836.toInt(),
            normalKeyPressed = 0xFF504945.toInt(),
            functionKeyFill = 0xFF32302F.toInt(),
            functionKeyPressed = 0xFF45403D.toInt(),
            punctStripFill = 0xFF353230.toInt(),
            punctStripPressed = 0xFF494340.toInt(),
            accentKeyFill = 0xFFFE8019.toInt(),
            accentKeyPressed = 0xFFE86E10.toInt(),
            accentText = 0xFF1D2021.toInt(),
            accentReadable = 0xFFFE9640.toInt(),
            accentSoftText = 0xFFFABD2F.toInt(),
            primaryText = 0xFFFBF1C7.toInt(),
            secondaryText = 0xFFD5C4A1.toInt(),
            hintText = 0xFFA89984.toInt(),
            popupSurface = 0xFF48423F.toInt(),
            dangerSurface = 0xFF3D2523.toInt(),
            dangerText = 0xFFFB8D7C.toInt(),
            dangerArmedFill = 0xFFCC241D.toInt(),
            dangerArmedText = 0xFFFBF1C7.toInt(),
            toastSurface = 0xFF48423F.toInt(),
            toastText = 0xFFFBF1C7.toInt(),
            successColor = 0xFFB8BB26.toInt(),
            infoColor = 0xFF83A598.toInt()
        )
    )

    val NORD = ThemeSpec(
        id = "nord",
        displayName = "Nord",
        subtitle = "北欧极地 · 冰蓝与冷灰",
        lightVariantLabel = "Snow Storm",
        darkVariantLabel = "Polar Night",
        light = ThemePalette.build(
            isDark = false,
            settingsBackground = 0xFFECEFF4.toInt(),
            keyboardBackground = 0xFFDCE3EE.toInt(),
            toolbarBackground = 0xFFE5E9F0.toInt(),
            normalKeyFill = 0xFFF7F9FC.toInt(),
            normalKeyPressed = 0xFFD7E2F0.toInt(),
            functionKeyFill = 0xFFCFD8E6.toInt(),
            functionKeyPressed = 0xFFBECAD9.toInt(),
            punctStripFill = 0xFFD8E0EC.toInt(),
            punctStripPressed = 0xFFC7D3E3.toInt(),
            accentKeyFill = 0xFF4C6E99.toInt(),
            accentKeyPressed = 0xFF3E5B80.toInt(),
            accentText = 0xFFFFFFFF.toInt(),
            accentReadable = 0xFF42628B.toInt(),
            accentSoftText = 0xFF356B74.toInt(),
            primaryText = 0xFF2E3440.toInt(),
            secondaryText = 0xFF434C5E.toInt(),
            hintText = 0xFF5B677D.toInt(),
            popupSurface = 0xFFF7F9FC.toInt(),
            dangerSurface = 0xFFF9ECEE.toInt(),
            dangerText = 0xFF9C3A44.toInt(),
            dangerArmedFill = 0xFFB34B56.toInt(),
            dangerArmedText = 0xFFFFFFFF.toInt(),
            toastSurface = 0xFF2E3440.toInt(),
            toastText = 0xFFECEFF4.toInt(),
            successColor = 0xFF6B8E56.toInt(),
            infoColor = 0xFF5E81AC.toInt()
        ),
        dark = ThemePalette.build(
            isDark = true,
            settingsBackground = 0xFF292E39.toInt(),
            keyboardBackground = 0xFF242933.toInt(),
            toolbarBackground = 0xFF2E3440.toInt(),
            normalKeyFill = 0xFF3B4252.toInt(),
            normalKeyPressed = 0xFF4C566A.toInt(),
            functionKeyFill = 0xFF333947.toInt(),
            functionKeyPressed = 0xFF434C5E.toInt(),
            punctStripFill = 0xFF363D4C.toInt(),
            punctStripPressed = 0xFF465063.toInt(),
            accentKeyFill = 0xFF88C0D0.toInt(),
            accentKeyPressed = 0xFF73ACC0.toInt(),
            accentText = 0xFF1F242D.toInt(),
            accentReadable = 0xFF96CBE0.toInt(),
            accentSoftText = 0xFF8FBCBB.toInt(),
            primaryText = 0xFFECEFF4.toInt(),
            secondaryText = 0xFFD8DEE9.toInt(),
            hintText = 0xFF9AA8BE.toInt(),
            popupSurface = 0xFF434C5E.toInt(),
            dangerSurface = 0xFF3E2D34.toInt(),
            dangerText = 0xFFEA9EA6.toInt(),
            dangerArmedFill = 0xFFB84954.toInt(),
            dangerArmedText = 0xFFFFFFFF.toInt(),
            toastSurface = 0xFF434C5E.toInt(),
            toastText = 0xFFECEFF4.toInt(),
            successColor = 0xFFA3BE8C.toInt(),
            infoColor = 0xFF88C0D0.toInt()
        )
    )

    val CATPPUCCIN = ThemeSpec(
        id = "catppuccin",
        displayName = "Catppuccin",
        subtitle = "柔和粉彩 · Latte & Mocha",
        lightVariantLabel = "Latte",
        darkVariantLabel = "Mocha",
        light = ThemePalette.build(
            isDark = false,
            settingsBackground = 0xFFEFF1F5.toInt(),
            keyboardBackground = 0xFFDCE0E8.toInt(),
            toolbarBackground = 0xFFE6E9EF.toInt(),
            normalKeyFill = 0xFFFAFBFE.toInt(),
            normalKeyPressed = 0xFFE4DCF5.toInt(),
            functionKeyFill = 0xFFCCD0DA.toInt(),
            functionKeyPressed = 0xFFBCC0CC.toInt(),
            punctStripFill = 0xFFD8DCE6.toInt(),
            punctStripPressed = 0xFFC7CCD8.toInt(),
            accentKeyFill = 0xFF8839EF.toInt(),
            accentKeyPressed = 0xFF7229D4.toInt(),
            accentText = 0xFFFFFFFF.toInt(),
            accentReadable = 0xFF7A2CE0.toInt(),
            accentSoftText = 0xFF1E66F5.toInt(),
            primaryText = 0xFF4C4F69.toInt(),
            secondaryText = 0xFF5C5F77.toInt(),
            hintText = 0xFF6C6F85.toInt(),
            popupSurface = 0xFFFAFBFE.toInt(),
            dangerSurface = 0xFFFCECEF.toInt(),
            dangerText = 0xFFB80D32.toInt(),
            dangerArmedFill = 0xFFD20F39.toInt(),
            dangerArmedText = 0xFFFFFFFF.toInt(),
            toastSurface = 0xFF4C4F69.toInt(),
            toastText = 0xFFEFF1F5.toInt(),
            successColor = 0xFF40A02B.toInt(),
            infoColor = 0xFF04A5E5.toInt()
        ),
        dark = ThemePalette.build(
            isDark = true,
            settingsBackground = 0xFF1B1B29.toInt(),
            keyboardBackground = 0xFF181825.toInt(),
            toolbarBackground = 0xFF1E1E2E.toInt(),
            normalKeyFill = 0xFF313244.toInt(),
            normalKeyPressed = 0xFF45475A.toInt(),
            functionKeyFill = 0xFF262738.toInt(),
            functionKeyPressed = 0xFF3B3D52.toInt(),
            punctStripFill = 0xFF2B2C3E.toInt(),
            punctStripPressed = 0xFF3F4157.toInt(),
            accentKeyFill = 0xFFCBA6F7.toInt(),
            accentKeyPressed = 0xFFB68CE8.toInt(),
            accentText = 0xFF11111B.toInt(),
            accentReadable = 0xFFCBA6F7.toInt(),
            accentSoftText = 0xFF89B4FA.toInt(),
            primaryText = 0xFFCDD6F4.toInt(),
            secondaryText = 0xFFBAC2DE.toInt(),
            hintText = 0xFF9399B2.toInt(),
            popupSurface = 0xFF3B3D52.toInt(),
            dangerSurface = 0xFF382430.toInt(),
            dangerText = 0xFFF6A8BE.toInt(),
            dangerArmedFill = 0xFFC93C61.toInt(),
            dangerArmedText = 0xFFFFFFFF.toInt(),
            toastSurface = 0xFF3B3D52.toInt(),
            toastText = 0xFFCDD6F4.toInt(),
            successColor = 0xFFA6E3A1.toInt(),
            infoColor = 0xFF89DCEB.toInt()
        )
    )

    val TOKYO_NIGHT = ThemeSpec(
        id = "tokyo_night",
        displayName = "Tokyo Night",
        subtitle = "东京霓虹 · 澄日与夜幕",
        lightVariantLabel = "Day",
        darkVariantLabel = "Night",
        light = ThemePalette.build(
            isDark = false,
            settingsBackground = 0xFFE4E6EC.toInt(),
            keyboardBackground = 0xFFD2D4DC.toInt(),
            toolbarBackground = 0xFFD9DBE2.toInt(),
            normalKeyFill = 0xFFF3F4F8.toInt(),
            normalKeyPressed = 0xFFD7E2F7.toInt(),
            functionKeyFill = 0xFFC4C8D6.toInt(),
            functionKeyPressed = 0xFFB3B8CA.toInt(),
            punctStripFill = 0xFFCDD0DC.toInt(),
            punctStripPressed = 0xFFBCC0D0.toInt(),
            accentKeyFill = 0xFF2A6CD4.toInt(),
            accentKeyPressed = 0xFF2058B2.toInt(),
            accentText = 0xFFFFFFFF.toInt(),
            accentReadable = 0xFF225BB8.toInt(),
            accentSoftText = 0xFF6B3FD1.toInt(),
            primaryText = 0xFF343B58.toInt(),
            secondaryText = 0xFF4D587F.toInt(),
            hintText = 0xFF636E94.toInt(),
            popupSurface = 0xFFF3F4F8.toInt(),
            dangerSurface = 0xFFFCEBF0.toInt(),
            dangerText = 0xFFC01D4E.toInt(),
            dangerArmedFill = 0xFFDF225A.toInt(),
            dangerArmedText = 0xFFFFFFFF.toInt(),
            toastSurface = 0xFF24283B.toInt(),
            toastText = 0xFFE1E2E7.toInt(),
            successColor = 0xFF587539.toInt(),
            infoColor = 0xFF007197.toInt()
        ),
        dark = ThemePalette.build(
            isDark = true,
            settingsBackground = 0xFF171822.toInt(),
            keyboardBackground = 0xFF16161E.toInt(),
            toolbarBackground = 0xFF1A1B26.toInt(),
            normalKeyFill = 0xFF292E42.toInt(),
            normalKeyPressed = 0xFF3B4261.toInt(),
            functionKeyFill = 0xFF212436.toInt(),
            functionKeyPressed = 0xFF323852.toInt(),
            punctStripFill = 0xFF24283B.toInt(),
            punctStripPressed = 0xFF353B56.toInt(),
            accentKeyFill = 0xFF7AA2F7.toInt(),
            accentKeyPressed = 0xFF618CE8.toInt(),
            accentText = 0xFF16161E.toInt(),
            accentReadable = 0xFF88AEFA.toInt(),
            accentSoftText = 0xFFBB9AF7.toInt(),
            primaryText = 0xFFC0CAF5.toInt(),
            secondaryText = 0xFFA9B1D6.toInt(),
            hintText = 0xFF7E89B4.toInt(),
            popupSurface = 0xFF323852.toInt(),
            dangerSurface = 0xFF36222C.toInt(),
            dangerText = 0xFFFA9EB0.toInt(),
            dangerArmedFill = 0xFFCC3857.toInt(),
            dangerArmedText = 0xFFFFFFFF.toInt(),
            toastSurface = 0xFF323852.toInt(),
            toastText = 0xFFC0CAF5.toInt(),
            successColor = 0xFF9ECE6A.toInt(),
            infoColor = 0xFF7DCFFF.toInt()
        )
    )

    val ROSE_PINE = ThemeSpec(
        id = "rose_pine",
        displayName = "Rosé Pine",
        subtitle = "玫瑰松木 · Dawn & Main",
        lightVariantLabel = "Dawn",
        darkVariantLabel = "Main",
        light = ThemePalette.build(
            isDark = false,
            settingsBackground = 0xFFFAF4ED.toInt(),
            keyboardBackground = 0xFFEAE0D6.toInt(),
            toolbarBackground = 0xFFF2E9E1.toInt(),
            normalKeyFill = 0xFFFFFAF3.toInt(),
            normalKeyPressed = 0xFFF2DFE2.toInt(),
            functionKeyFill = 0xFFDFD6CE.toInt(),
            functionKeyPressed = 0xFFD0C5BC.toInt(),
            punctStripFill = 0xFFE8DFD6.toInt(),
            punctStripPressed = 0xFFDAD0C6.toInt(),
            accentKeyFill = 0xFFB04D68.toInt(),
            accentKeyPressed = 0xFF943D56.toInt(),
            accentText = 0xFFFFFAF3.toInt(),
            accentReadable = 0xFFA2415C.toInt(),
            accentSoftText = 0xFF286983.toInt(),
            primaryText = 0xFF575279.toInt(),
            secondaryText = 0xFF6B6686.toInt(),
            hintText = 0xFF797593.toInt(),
            popupSurface = 0xFFFFFAF3.toInt(),
            dangerSurface = 0xFFFCECEE.toInt(),
            dangerText = 0xFFA63D55.toInt(),
            dangerArmedFill = 0xFFC24663.toInt(),
            dangerArmedText = 0xFFFFFAF3.toInt(),
            toastSurface = 0xFF575279.toInt(),
            toastText = 0xFFFAF4ED.toInt(),
            successColor = 0xFF286983.toInt(),
            infoColor = 0xFF56949F.toInt()
        ),
        dark = ThemePalette.build(
            isDark = true,
            settingsBackground = 0xFF171522.toInt(),
            keyboardBackground = 0xFF14121E.toInt(),
            toolbarBackground = 0xFF191724.toInt(),
            normalKeyFill = 0xFF26233A.toInt(),
            normalKeyPressed = 0xFF393552.toInt(),
            functionKeyFill = 0xFF1F1D2E.toInt(),
            functionKeyPressed = 0xFF312E47.toInt(),
            punctStripFill = 0xFF222034.toInt(),
            punctStripPressed = 0xFF34314B.toInt(),
            accentKeyFill = 0xFFEB6F92.toInt(),
            accentKeyPressed = 0xFFD8587C.toInt(),
            accentText = 0xFF191724.toInt(),
            accentReadable = 0xFFEBBCBA.toInt(),
            accentSoftText = 0xFF9CCFD8.toInt(),
            primaryText = 0xFFE0DEF4.toInt(),
            secondaryText = 0xFFB8B4CE.toInt(),
            hintText = 0xFF908CAA.toInt(),
            popupSurface = 0xFF312E47.toInt(),
            dangerSurface = 0xFF3A2130.toInt(),
            dangerText = 0xFFF6A8BD.toInt(),
            dangerArmedFill = 0xFFC43E63.toInt(),
            dangerArmedText = 0xFFFFFFFF.toInt(),
            toastSurface = 0xFF312E47.toInt(),
            toastText = 0xFFE0DEF4.toInt(),
            successColor = 0xFF9CCFD8.toInt(),
            infoColor = 0xFFC4A7E7.toInt()
        )
    )

    /**
     * Ordered list of all available themes displayed in Settings and Theme Preview.
     */
    val ALL: List<ThemeSpec> = listOf(
        DEFAULT,
        SOLARIZED,
        SELENIZED,
        GRUVBOX,
        NORD,
        CATPPUCCIN,
        TOKYO_NIGHT,
        ROSE_PINE
    )

    private val byId: Map<String, ThemeSpec> = ALL.associateBy { it.id }

    fun findById(themeId: String?): ThemeSpec = byId[themeId] ?: DEFAULT

    fun normalizeId(themeId: String?): String = findById(themeId).id

    fun isNightMode(context: Context): Boolean {
        val nightMode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return nightMode == Configuration.UI_MODE_NIGHT_YES
    }

    fun isDarkMode(
        systemIsDark: Boolean,
        appearanceMode: ThemeAppearanceMode = ThemeAppearanceMode.DEFAULT
    ): Boolean {
        return appearanceMode.resolveDark(systemIsDark)
    }

    fun isDarkMode(
        context: Context,
        appearanceMode: ThemeAppearanceMode = ThemeAppearanceMode.DEFAULT
    ): Boolean {
        return isDarkMode(isNightMode(context), appearanceMode)
    }

    fun resolvePalette(themeId: String?, isDark: Boolean): ThemePalette {
        return findById(themeId).palette(isDark)
    }

    fun resolvePalette(
        themeId: String?,
        systemIsDark: Boolean,
        appearanceMode: ThemeAppearanceMode
    ): ThemePalette {
        return resolvePalette(themeId, isDarkMode(systemIsDark, appearanceMode))
    }

    fun resolveForContext(
        context: Context,
        themeId: String? = DEFAULT_THEME_ID,
        appearanceMode: ThemeAppearanceMode = ThemeAppearanceMode.DEFAULT
    ): ThemePalette {
        return resolvePalette(themeId, isDarkMode(context, appearanceMode))
    }
}
