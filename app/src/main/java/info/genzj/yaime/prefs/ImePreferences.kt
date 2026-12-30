package info.genzj.yaime.prefs

import android.content.Context
import android.content.SharedPreferences
import info.genzj.yaime.haptics.ClassicHapticDuration
import info.genzj.yaime.haptics.HapticStrength
import info.genzj.yaime.haptics.HapticTheme
import info.genzj.yaime.keyboard.model.ChineseLayoutMode
import info.genzj.yaime.keyboard.model.EnglishLayoutMode
import info.genzj.yaime.keyboard.model.Luanxu17GridStyle
import info.genzj.yaime.theme.ThemeAppearanceMode
import info.genzj.yaime.theme.ThemeCatalog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ImeSettings(
    val chineseMode: ChineseLayoutMode = ChineseLayoutMode.FULL_PINYIN_26,
    val luanxu17GridStyle: Luanxu17GridStyle = Luanxu17GridStyle.UNIFORM_6COL,
    val showLuanxuFinalsHint: Boolean = true,
    val englishMode: EnglishLayoutMode = EnglishLayoutMode.QWERTY_26,
    val englishAutoCapitalize: Boolean = true,
    val uiLabelLanguage: UiLabelLanguage = UiLabelLanguage.DEFAULT,
    val keyboardHeightPortraitDp: Int = ImePreferences.DEFAULT_HEIGHT_PORTRAIT_DP,
    val keyboardHeightLandscapeDp: Int = ImePreferences.DEFAULT_HEIGHT_LANDSCAPE_DP,
    val hapticEnabled: Boolean = true,
    val hapticStrength: HapticStrength = HapticStrength.MEDIUM,
    val hapticTheme: HapticTheme = HapticTheme.DEFAULT,
    val hapticClassicDuration: ClassicHapticDuration = ClassicHapticDuration.DEFAULT,
    val themeId: String = ThemeCatalog.DEFAULT_THEME_ID,
    val themeAppearanceMode: ThemeAppearanceMode = ThemeAppearanceMode.DEFAULT,
    val clipboardTtlDays: Int = ImePreferences.DEFAULT_CLIPBOARD_TTL_DAYS,
    val setupWizardCompleted: Boolean = false
)

class ImePreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<ImeSettings> = _settings.asStateFlow()

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        _settings.value = readSettings()
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun release() {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    fun current(): ImeSettings = _settings.value

    fun setChineseMode(mode: ChineseLayoutMode) {
        prefs.edit().putString(KEY_CHINESE_MODE, mode.name).apply()
    }

    fun setSetupWizardCompleted(completed: Boolean) {
        prefs.edit().putBoolean(KEY_SETUP_WIZARD_COMPLETED, completed).apply()
    }

    fun setLuanxu17GridStyle(style: Luanxu17GridStyle) {
        prefs.edit().putString(KEY_GRID_STYLE, style.name).apply()
    }

    fun setShowLuanxuFinalsHint(show: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_FINALS_HINT, show).apply()
    }

    fun setEnglishMode(mode: EnglishLayoutMode) {
        prefs.edit().putString(KEY_ENGLISH_MODE, mode.name).apply()
    }

    fun setEnglishAutoCapitalize(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENGLISH_AUTO_CAPITALIZE, enabled).apply()
    }

    fun setUiLabelLanguage(language: UiLabelLanguage) {
        prefs.edit().putString(KEY_UI_LABEL_LANGUAGE, language.name).apply()
    }

    fun setKeyboardHeightDp(heightDp: Int, isLandscape: Boolean) {
        if (isLandscape) {
            prefs.edit().putInt(KEY_HEIGHT_LANDSCAPE, clampLandscapeHeight(heightDp)).apply()
        } else {
            prefs.edit().putInt(KEY_HEIGHT_PORTRAIT, clampPortraitHeight(heightDp)).apply()
        }
    }

    fun resetKeyboardHeight(isLandscape: Boolean) {
        setKeyboardHeightDp(
            if (isLandscape) DEFAULT_HEIGHT_LANDSCAPE_DP else DEFAULT_HEIGHT_PORTRAIT_DP,
            isLandscape
        )
    }

    fun setHapticEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HAPTIC_ENABLED, enabled).apply()
    }

    fun setHapticStrength(strength: HapticStrength) {
        prefs.edit().putString(KEY_HAPTIC_STRENGTH, strength.name).apply()
    }

    fun setHapticTheme(theme: HapticTheme) {
        prefs.edit().putString(KEY_HAPTIC_THEME, theme.name).apply()
    }

    fun setHapticClassicDuration(duration: ClassicHapticDuration) {
        prefs.edit().putString(KEY_HAPTIC_CLASSIC_DURATION, duration.name).apply()
    }

    fun setThemeId(themeId: String) {
        prefs.edit().putString(KEY_THEME_ID, ThemeCatalog.normalizeId(themeId)).apply()
    }

    fun setThemeAppearanceMode(mode: ThemeAppearanceMode) {
        prefs.edit().putString(KEY_THEME_APPEARANCE_MODE, mode.name).apply()
    }

    fun setClipboardTtlDays(days: Int) {
        prefs.edit().putInt(KEY_CLIPBOARD_TTL_DAYS, clampClipboardTtlDays(days)).apply()
    }

    private fun readSettings(): ImeSettings {
        val chineseMode = runCatching {
            ChineseLayoutMode.valueOf(
                prefs.getString(KEY_CHINESE_MODE, ChineseLayoutMode.FULL_PINYIN_26.name)!!
            )
        }.getOrDefault(ChineseLayoutMode.FULL_PINYIN_26)

        val gridStyle = runCatching {
            Luanxu17GridStyle.valueOf(
                prefs.getString(KEY_GRID_STYLE, Luanxu17GridStyle.UNIFORM_6COL.name)!!
            )
        }.getOrDefault(Luanxu17GridStyle.UNIFORM_6COL)

        val englishMode = runCatching {
            EnglishLayoutMode.valueOf(
                prefs.getString(KEY_ENGLISH_MODE, EnglishLayoutMode.QWERTY_26.name)!!
            )
        }.getOrDefault(EnglishLayoutMode.QWERTY_26)

        val hapticStrength = HapticStrength.fromName(
            prefs.getString(KEY_HAPTIC_STRENGTH, HapticStrength.MEDIUM.name)
        )

        val hapticTheme = HapticTheme.fromName(
            prefs.getString(KEY_HAPTIC_THEME, HapticTheme.DEFAULT.name)
        )

        val hapticClassicDuration = ClassicHapticDuration.fromName(
            prefs.getString(KEY_HAPTIC_CLASSIC_DURATION, ClassicHapticDuration.DEFAULT.name)
        )

        val themeId = ThemeCatalog.normalizeId(
            prefs.getString(KEY_THEME_ID, ThemeCatalog.DEFAULT_THEME_ID)
        )

        val themeAppearanceMode = ThemeAppearanceMode.fromName(
            prefs.getString(KEY_THEME_APPEARANCE_MODE, ThemeAppearanceMode.DEFAULT.name)
        )

        val uiLabelLanguage = UiLabelLanguage.fromName(
            prefs.getString(KEY_UI_LABEL_LANGUAGE, UiLabelLanguage.DEFAULT.name)
        )

        return ImeSettings(
            chineseMode = chineseMode,
            luanxu17GridStyle = gridStyle,
            showLuanxuFinalsHint = prefs.getBoolean(KEY_SHOW_FINALS_HINT, true),
            englishMode = englishMode,
            englishAutoCapitalize = prefs.getBoolean(KEY_ENGLISH_AUTO_CAPITALIZE, true),
            uiLabelLanguage = uiLabelLanguage,
            keyboardHeightPortraitDp = clampPortraitHeight(
                prefs.getInt(KEY_HEIGHT_PORTRAIT, DEFAULT_HEIGHT_PORTRAIT_DP)
            ),
            keyboardHeightLandscapeDp = clampLandscapeHeight(
                prefs.getInt(KEY_HEIGHT_LANDSCAPE, DEFAULT_HEIGHT_LANDSCAPE_DP)
            ),
            hapticEnabled = prefs.getBoolean(KEY_HAPTIC_ENABLED, true),
            hapticStrength = hapticStrength,
            hapticTheme = hapticTheme,
            hapticClassicDuration = hapticClassicDuration,
            themeId = themeId,
            themeAppearanceMode = themeAppearanceMode,
            clipboardTtlDays = clampClipboardTtlDays(
                prefs.getInt(KEY_CLIPBOARD_TTL_DAYS, DEFAULT_CLIPBOARD_TTL_DAYS)
            ),
            setupWizardCompleted = prefs.getBoolean(KEY_SETUP_WIZARD_COMPLETED, false)
        )
    }

    companion object {
        private const val PREFS_NAME = "yaime_settings"
        private const val KEY_CHINESE_MODE = "chinese_layout_mode"
        private const val KEY_SETUP_WIZARD_COMPLETED = "setup_wizard_completed"
        private const val KEY_GRID_STYLE = "luanxu17_grid_style"
        private const val KEY_SHOW_FINALS_HINT = "show_luanxu_finals_hint"
        private const val KEY_ENGLISH_MODE = "english_layout_mode"
        private const val KEY_ENGLISH_AUTO_CAPITALIZE = "english_auto_capitalize"
        private const val KEY_UI_LABEL_LANGUAGE = "ui_label_language"
        private const val KEY_HEIGHT_PORTRAIT = "keyboard_height_portrait_dp"
        private const val KEY_HEIGHT_LANDSCAPE = "keyboard_height_landscape_dp"
        private const val KEY_HAPTIC_ENABLED = "haptic_enabled"
        private const val KEY_HAPTIC_STRENGTH = "haptic_strength"
        private const val KEY_HAPTIC_THEME = "haptic_theme"
        private const val KEY_HAPTIC_CLASSIC_DURATION = "haptic_classic_duration"
        private const val KEY_THEME_ID = "theme_id"
        private const val KEY_THEME_APPEARANCE_MODE = "theme_appearance_mode"
        private const val KEY_CLIPBOARD_TTL_DAYS = "clipboard_ttl_days"

        const val MIN_HEIGHT_PORTRAIT_DP = 180
        const val MAX_HEIGHT_PORTRAIT_DP = 420
        const val DEFAULT_HEIGHT_PORTRAIT_DP = 268

        const val MIN_HEIGHT_LANDSCAPE_DP = 150
        const val MAX_HEIGHT_LANDSCAPE_DP = 280
        const val DEFAULT_HEIGHT_LANDSCAPE_DP = 196

        const val MIN_CLIPBOARD_TTL_DAYS = 1
        const val MAX_CLIPBOARD_TTL_DAYS = 365
        const val DEFAULT_CLIPBOARD_TTL_DAYS = 7

        fun clampPortraitHeight(dp: Int): Int = dp.coerceIn(MIN_HEIGHT_PORTRAIT_DP, MAX_HEIGHT_PORTRAIT_DP)
        fun clampLandscapeHeight(dp: Int): Int = dp.coerceIn(MIN_HEIGHT_LANDSCAPE_DP, MAX_HEIGHT_LANDSCAPE_DP)
        fun clampClipboardTtlDays(days: Int): Int = days.coerceIn(MIN_CLIPBOARD_TTL_DAYS, MAX_CLIPBOARD_TTL_DAYS)
    }
}
