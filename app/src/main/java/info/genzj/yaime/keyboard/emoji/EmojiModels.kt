package info.genzj.yaime.keyboard.emoji

/**
 * Standard Unicode emoji browsing categories mapped directly from Rime-ICE's `others/emoji-map.txt`.
 */
enum class EmojiCategory(
    val id: String,
    val title: String,
    val titleEn: String,
    val icon: String,
    val iconEn: String = icon
) {
    ALL("all", "全部表情", "All Emojis", "全部", "All"),
    SMILEYS("smileys", "表情与情感", "Smileys & Emotion", "😀"),
    PEOPLE("people", "人物与手势", "People & Body", "👋"),
    NATURE("nature", "动物与自然", "Animals & Nature", "🐶"),
    FOOD("food", "食物与饮品", "Food & Drink", "🍔"),
    TRAVEL("travel", "旅行与地点", "Travel & Places", "✈️"),
    ACTIVITIES("activities", "活动与娱乐", "Activities", "⚽"),
    OBJECTS("objects", "日常物品", "Objects", "💡"),
    SYMBOLS("symbols", "符号标志", "Symbols", "🔣"),
    FLAGS("flags", "旗帜", "Flags", "🏳️");

    fun displayTitle(english: Boolean): String = if (english) titleEn else title

    fun displayIcon(english: Boolean): String = if (english) iconEn else icon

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
