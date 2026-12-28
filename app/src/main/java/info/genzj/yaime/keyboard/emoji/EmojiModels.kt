package info.genzj.yaime.keyboard.emoji

import androidx.annotation.StringRes
import info.genzj.yaime.R

/**
 * Standard Unicode emoji browsing categories mapped directly from Rime-ICE's `others/emoji-map.txt`.
 */
enum class EmojiCategory(
    val id: String,
    @StringRes val titleRes: Int,
    val icon: String = "",
    @StringRes val iconRes: Int = 0
) {
    ALL("all", R.string.emoji_cat_all, iconRes = R.string.emoji_icon_all),
    SMILEYS("smileys", R.string.emoji_cat_smileys, icon = "😀"),
    PEOPLE("people", R.string.emoji_cat_people, icon = "👋"),
    NATURE("nature", R.string.emoji_cat_nature, icon = "🐶"),
    FOOD("food", R.string.emoji_cat_food, icon = "🍔"),
    TRAVEL("travel", R.string.emoji_cat_travel, icon = "✈️"),
    ACTIVITIES("activities", R.string.emoji_cat_activities, icon = "⚽"),
    OBJECTS("objects", R.string.emoji_cat_objects, icon = "💡"),
    SYMBOLS("symbols", R.string.emoji_cat_symbols, icon = "🔣"),
    FLAGS("flags", R.string.emoji_cat_flags, icon = "🏳️");

    companion object {
        val browsingCategories: List<EmojiCategory> = entries
    }
}

/**
 * Single curated emoji entry sourced from Rime-ICE with Chinese keywords and enriched English search tokens.
 */
data class EmojiEntry(
    val emoji: String,
    val category: EmojiCategory,
    val keywords: List<String>,
    val englishTokens: List<String>,
    val orderIndex: Int
)
