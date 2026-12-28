package info.genzj.yaime.prefs

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import info.genzj.yaime.R
import java.util.Locale

/**
 * Controls the display language of symbol/emoji panel UI, mode badges, and
 * auxiliary keys (Sym/符, Back/返回, Space/空格, Enter/换行).
 */
enum class UiLabelLanguage(
    @StringRes val displayNameRes: Int,
    @StringRes val summaryRes: Int
) {
    FOLLOW_INPUT_LAYOUT(
        displayNameRes = R.string.ui_lang_follow_input_layout,
        summaryRes = R.string.ui_lang_follow_input_layout_summary
    ),
    FOLLOW_SYSTEM(
        displayNameRes = R.string.ui_lang_follow_system,
        summaryRes = R.string.ui_lang_follow_system_summary
    ),
    FORCE_CHINESE(
        displayNameRes = R.string.ui_lang_force_chinese,
        summaryRes = R.string.ui_lang_force_chinese_summary
    ),
    FORCE_ENGLISH(
        displayNameRes = R.string.ui_lang_force_english,
        summaryRes = R.string.ui_lang_force_english_summary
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

    /**
     * Returns a [Context] configured to resolve `@StringRes` IDs from the
     * matching Android `res/values` / `res/values-*` resource bucket.
     *
     * For [FOLLOW_SYSTEM], returns [base] directly so Android's native locale
     * resolution handles any installed translation automatically.
     */
    fun localizedContext(base: Context, isEnglishInputLayout: Boolean): Context {
        val targetLocale = when (this) {
            FOLLOW_INPUT_LAYOUT -> if (isEnglishInputLayout) Locale.ENGLISH else Locale.SIMPLIFIED_CHINESE
            FOLLOW_SYSTEM -> return base
            FORCE_CHINESE -> Locale.SIMPLIFIED_CHINESE
            FORCE_ENGLISH -> Locale.ENGLISH
        }
        val config = Configuration(base.resources.configuration)
        config.setLocale(targetLocale)
        return base.createConfigurationContext(config)
    }

    companion object {
        val DEFAULT: UiLabelLanguage = FOLLOW_INPUT_LAYOUT

        fun fromName(raw: String?): UiLabelLanguage {
            if (raw.isNullOrBlank()) return DEFAULT
            return entries.firstOrNull { it.name == raw } ?: DEFAULT
        }
    }
}
