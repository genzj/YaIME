package info.genzj.yaime.theme

/**
 * Unified color palette for a single Light or Dark variant of a YaIME theme.
 *
 * Shared across both the live IME surfaces (keyboard, candidate bar, popups, symbol/emoji panels,
 * drag-delete overlay, height resize bar) and the Settings UI so every screen follows the exact
 * same design palette.
 *
 * All colors are stored as pure ARGB Ints so theme definitions and contrast invariants can be
 * validated in fast JVM unit tests without requiring Android framework mocks.
 */
data class ThemePalette(
    val isDark: Boolean,
    val settingsBackground: Int,
    val cardBackground: Int,
    val cardStroke: Int,
    val keyboardBackground: Int,
    val toolbarBackground: Int,
    val normalKeyFill: Int,
    val normalKeyPressed: Int,
    val functionKeyFill: Int,
    val functionKeyPressed: Int,
    val punctStripFill: Int,
    val punctStripPressed: Int,
    val accentKeyFill: Int,
    val accentKeyPressed: Int,
    val accentText: Int,
    val accentReadable: Int,
    val accentSoftText: Int,
    val keyShadow: Int,
    val keyStroke: Int,
    val primaryText: Int,
    val secondaryText: Int,
    val hintText: Int,
    val popupSurface: Int,
    val popupStroke: Int,
    val popupSelectedFill: Int,
    val popupSelectedText: Int,
    val divider: Int,
    val dangerSurface: Int,
    val dangerStroke: Int,
    val dangerText: Int,
    val dangerArmedFill: Int,
    val dangerArmedText: Int,
    val toastSurface: Int,
    val toastText: Int,
    val successColor: Int,
    val infoColor: Int
) {
    /**
     * Five representative colors rendered in theme picker swatches:
     * background, normal key, function key, accent, and primary ink.
     */
    fun swatchColors(): IntArray = intArrayOf(
        keyboardBackground,
        normalKeyFill,
        functionKeyFill,
        accentKeyFill,
        primaryText
    )

    companion object {
        /**
         * Concise factory that derives subtle borders, shadows, dividers, and danger strokes
         * automatically from core theme tokens while allowing any individual token override.
         */
        fun build(
            isDark: Boolean,
            settingsBackground: Int,
            keyboardBackground: Int,
            toolbarBackground: Int,
            normalKeyFill: Int,
            normalKeyPressed: Int,
            functionKeyFill: Int,
            functionKeyPressed: Int,
            punctStripFill: Int,
            punctStripPressed: Int,
            accentKeyFill: Int,
            accentKeyPressed: Int,
            accentText: Int,
            accentReadable: Int,
            accentSoftText: Int,
            primaryText: Int,
            secondaryText: Int,
            hintText: Int,
            popupSurface: Int,
            dangerSurface: Int,
            dangerText: Int,
            dangerArmedFill: Int,
            dangerArmedText: Int,
            toastSurface: Int,
            toastText: Int,
            successColor: Int,
            infoColor: Int,
            cardBackground: Int = normalKeyFill,
            popupSelectedFill: Int = accentKeyFill,
            popupSelectedText: Int = accentText,
            keyShadow: Int = if (isDark) 0x55000000 else 0x24000000,
            keyStroke: Int = if (isDark) ThemeColorUtils.withAlpha(primaryText, 0x22) else ThemeColorUtils.withAlpha(primaryText, 0x16),
            cardStroke: Int = if (isDark) ThemeColorUtils.withAlpha(primaryText, 0x28) else ThemeColorUtils.withAlpha(primaryText, 0x1E),
            popupStroke: Int = if (isDark) ThemeColorUtils.withAlpha(primaryText, 0x36) else ThemeColorUtils.withAlpha(primaryText, 0x24),
            divider: Int = if (isDark) ThemeColorUtils.withAlpha(primaryText, 0x22) else ThemeColorUtils.withAlpha(primaryText, 0x1A),
            dangerStroke: Int = ThemeColorUtils.withAlpha(dangerArmedFill, if (isDark) 0x7A else 0x55)
        ): ThemePalette = ThemePalette(
            isDark = isDark,
            settingsBackground = settingsBackground,
            cardBackground = cardBackground,
            cardStroke = cardStroke,
            keyboardBackground = keyboardBackground,
            toolbarBackground = toolbarBackground,
            normalKeyFill = normalKeyFill,
            normalKeyPressed = normalKeyPressed,
            functionKeyFill = functionKeyFill,
            functionKeyPressed = functionKeyPressed,
            punctStripFill = punctStripFill,
            punctStripPressed = punctStripPressed,
            accentKeyFill = accentKeyFill,
            accentKeyPressed = accentKeyPressed,
            accentText = accentText,
            accentReadable = accentReadable,
            accentSoftText = accentSoftText,
            keyShadow = keyShadow,
            keyStroke = keyStroke,
            primaryText = primaryText,
            secondaryText = secondaryText,
            hintText = hintText,
            popupSurface = popupSurface,
            popupStroke = popupStroke,
            popupSelectedFill = popupSelectedFill,
            popupSelectedText = popupSelectedText,
            divider = divider,
            dangerSurface = dangerSurface,
            dangerStroke = dangerStroke,
            dangerText = dangerText,
            dangerArmedFill = dangerArmedFill,
            dangerArmedText = dangerArmedText,
            toastSurface = toastSurface,
            toastText = toastText,
            successColor = successColor,
            infoColor = infoColor
        )
    }
}

/**
 * Complete theme family definition with paired Light and Dark palettes.
 * Adding a new theme to YaIME only requires registering one [ThemeSpec] in [ThemeCatalog.ALL].
 */
data class ThemeSpec(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val lightVariantLabel: String,
    val darkVariantLabel: String,
    val light: ThemePalette,
    val dark: ThemePalette
) {
    fun palette(isDark: Boolean): ThemePalette = if (isDark) dark else light
    fun variantLabel(isDark: Boolean): String = if (isDark) darkVariantLabel else lightVariantLabel
}

/**
 * Appearance mode controlling whether YaIME follows the system day/night setting or forces dark mode.
 *
 * Deliberately omits a "force light" mode to avoid conflicting with high-priority system dark
 * policies such as battery saver, bedtime/night mode, or driving mode.
 */
enum class ThemeAppearanceMode(val displayName: String) {
    FOLLOW_SYSTEM("跟随系统"),
    FORCE_DARK("强制深色");

    fun resolveDark(systemIsDark: Boolean): Boolean = when (this) {
        FOLLOW_SYSTEM -> systemIsDark
        FORCE_DARK -> true
    }

    companion object {
        val DEFAULT: ThemeAppearanceMode = FOLLOW_SYSTEM

        fun fromName(raw: String?): ThemeAppearanceMode =
            entries.firstOrNull { it.name == raw } ?: DEFAULT
    }
}
