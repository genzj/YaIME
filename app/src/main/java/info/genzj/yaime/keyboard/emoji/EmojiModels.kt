package info.genzj.yaime.keyboard.emoji

/**
 * Standard Unicode emoji browsing categories mapped directly from Rime-ICE's `others/emoji-map.txt`.
 */
enum class EmojiCategory(
    val id: String,
    val title: String,
    val icon: String
) {
    ALL("all", "全部表情", "全部"),
    SMILEYS("smileys", "表情与情感", "😀"),
    PEOPLE("people", "人物与手势", "👋"),
    NATURE("nature", "动物与自然", "🐶"),
    FOOD("food", "食物与饮品", "🍔"),
    TRAVEL("travel", "旅行与地点", "✈️"),
    ACTIVITIES("activities", "活动与娱乐", "⚽"),
    OBJECTS("objects", "日常物品", "💡"),
    SYMBOLS("symbols", "符号标志", "🔣"),
    FLAGS("flags", "旗帜", "🏳️");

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
