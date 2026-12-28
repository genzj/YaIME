package info.genzj.yaime.prefs

/**
 * Controls the display language of symbol/emoji panel UI, mode badges, and
 * auxiliary keys (Sym/符, Back/返回, Space/空格, Enter/换行).
 */
enum class UiLabelLanguage(val displayName: String, val summary: String) {
    FOLLOW_INPUT_LAYOUT(
        displayName = "跟随输入布局",
        summary = "中文输入用中文，英文输入用英文（默认）"
    ),
    FOLLOW_SYSTEM(
        displayName = "跟随系统语言",
        summary = "无论当前输入布局，跟随系统语言（非中文系统显示英文）"
    ),
    FORCE_CHINESE(
        displayName = "强制中文",
        summary = "无论输入布局或系统语言，符号/数字键与面板均显示中文"
    ),
    FORCE_ENGLISH(
        displayName = "强制英文",
        summary = "无论输入布局或系统语言，符号/数字键与面板均显示英文"
    );

    fun resolveEnglishUi(
        isEnglishInputLayout: Boolean,
        systemLocaleLanguage: String
    ): Boolean = when (this) {
        FOLLOW_INPUT_LAYOUT -> isEnglishInputLayout
        FOLLOW_SYSTEM -> !systemLocaleLanguage.startsWith("zh", ignoreCase = true)
        FORCE_CHINESE -> false
        FORCE_ENGLISH -> true
    }

    companion object {
        val DEFAULT: UiLabelLanguage = FOLLOW_INPUT_LAYOUT

        fun fromName(raw: String?): UiLabelLanguage {
            if (raw.isNullOrBlank()) return DEFAULT
            return entries.firstOrNull { it.name == raw } ?: DEFAULT
        }
    }
}
