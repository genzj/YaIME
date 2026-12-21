package info.genzj.yaime.keyboard.emoji

import java.io.InputStream
import java.util.Locale

/**
 * Pure-Kotlin parser for Rime-ICE's `others/emoji-map.txt`.
 *
 * Extracts:
 * - Standard Unicode category grouping from `### ...` headers
 * - Curated Chinese & built-in English keywords per emoji
 * - Enriched English word tokens from Unicode official names ([Character.getName]),
 *   ISO 3166-1 country names for flags, and subgroup comments (`# face-smiling`, `# food-fruit`, etc.)
 */
object EmojiCatalogParser {

    private val NON_ALNUM_REGEX = Regex("[^a-zA-Z0-9]+")

    private val UNICODE_NAME_STOP_WORDS = setOf(
        "with", "and", "of", "in", "on", "the", "a", "an", "for", "to", "from", "at", "by",
        "sign", "symbol", "heavy", "variation", "selector", "combining", "enclosing",
        "zero", "width", "joiner", "emoji", "modifier", "fitzpatrick", "type"
    )

    private val SUBGROUP_STOP_WORDS = setOf(
        "other", "misc", "prop", "parts", "open", "closed", "partial", "single",
        "neutral", "skeptical", "subdivision", "fingers", "tone", "style"
    )

    private val RECENT_OR_UNCAT_OVERRIDES: Map<String, EmojiCategory> = mapOf(
        "🙂\u200D↔️" to EmojiCategory.SMILEYS,
        "🙂\u200D↕️" to EmojiCategory.SMILEYS,
        "🫩" to EmojiCategory.SMILEYS,
        "🫪" to EmojiCategory.SMILEYS,
        "🕴" to EmojiCategory.PEOPLE,
        "🚶\u200D♂️\u200D➡️" to EmojiCategory.PEOPLE,
        "🚶\u200D♀️\u200D➡️" to EmojiCategory.PEOPLE,
        "🏃\u200D♂️\u200D➡️" to EmojiCategory.PEOPLE,
        "🏃\u200D♀️\u200D➡️" to EmojiCategory.PEOPLE,
        "🫆" to EmojiCategory.PEOPLE,
        "🧑\u200D🩰" to EmojiCategory.PEOPLE,
        "🫈" to EmojiCategory.PEOPLE,
        "🫯" to EmojiCategory.PEOPLE,
        "🐦\u200D🔥" to EmojiCategory.NATURE,
        "🪾" to EmojiCategory.NATURE,
        "🫍" to EmojiCategory.NATURE,
        "🍋\u200D🟩" to EmojiCategory.FOOD,
        "🍄\u200D🟫" to EmojiCategory.FOOD,
        "🫜" to EmojiCategory.FOOD,
        "🗺️" to EmojiCategory.TRAVEL,
        "🛘" to EmojiCategory.TRAVEL,
        "⛓️\u200D💥" to EmojiCategory.OBJECTS,
        "🪉" to EmojiCategory.OBJECTS,
        "🪏" to EmojiCategory.OBJECTS,
        "🫟" to EmojiCategory.OBJECTS,
        "🪎" to EmojiCategory.OBJECTS,
        "🪊" to EmojiCategory.OBJECTS,
        "🇨🇶" to EmojiCategory.FLAGS
    )

    private val ISO_EXTRA_ALIASES: Map<String, List<String>> = mapOf(
        "CN" to listOf("china", "cn", "prc"),
        "US" to listOf("usa", "us", "america", "american"),
        "GB" to listOf("uk", "britain", "british", "england"),
        "KR" to listOf("korea", "kr"),
        "JP" to listOf("japan", "jp"),
        "HK" to listOf("hongkong", "hk"),
        "TW" to listOf("taiwan", "tw"),
        "DE" to listOf("germany", "de"),
        "FR" to listOf("france", "fr"),
        "CA" to listOf("canada", "ca"),
        "AU" to listOf("australia", "au")
    )

    private data class MutableEntry(
        val emoji: String,
        var category: EmojiCategory,
        var isExplicitCategory: Boolean,
        val keywords: LinkedHashSet<String>,
        val englishTokens: LinkedHashSet<String>,
        var orderIndex: Int
    )

    fun parse(input: InputStream): List<EmojiEntry> {
        return input.bufferedReader(Charsets.UTF_8).useLines { lines ->
            parseLines(lines)
        }
    }

    fun parseLines(lines: Sequence<String>): List<EmojiEntry> {
        var currentCategory: EmojiCategory? = null
        var isExplicitSection = false
        var skipSection = false
        var currentSubgroupTokens: List<String> = emptyList()

        val map = LinkedHashMap<String, MutableEntry>(1900)
        var orderCounter = 0

        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            if (line.startsWith("### ")) {
                val header = line.removePrefix("### ").trim()
                val mapped = mapSectionHeader(header)
                skipSection = mapped.skip
                currentCategory = mapped.category
                isExplicitSection = mapped.explicit
                currentSubgroupTokens = extractSubgroupTokens(mapped.inlineSubgroup)
                continue
            }

            // Preserve the keycap '#' emoji (`#️⃣ 井号 井号键`), skip true comments
            if (line.startsWith("#") && !line.startsWith("#\uFE0F")) {
                val comment = line.removePrefix("#").trim()
                if (comment.isNotEmpty() && comment[0].code in 0x41..0x7A) {
                    currentSubgroupTokens = extractSubgroupTokens(comment)
                }
                continue
            }

            if (skipSection) continue

            val parts = line.split(' ').filter { it.isNotEmpty() }
            if (parts.size < 2) continue

            val emoji = parts[0]
            val kws = parts.subList(1, parts.size)

            val resolvedCategory = currentCategory ?: classifyUncategorized(emoji)
            val enTokens = buildEnglishTokens(emoji, kws, currentSubgroupTokens)

            val existing = map[emoji]
            if (existing != null) {
                existing.keywords.addAll(kws)
                existing.englishTokens.addAll(enTokens)
                if (!existing.isExplicitCategory && isExplicitSection) {
                    existing.category = resolvedCategory
                    existing.isExplicitCategory = true
                    existing.orderIndex = orderCounter++
                }
            } else {
                map[emoji] = MutableEntry(
                    emoji = emoji,
                    category = resolvedCategory,
                    isExplicitCategory = isExplicitSection,
                    keywords = LinkedHashSet(kws),
                    englishTokens = LinkedHashSet(enTokens),
                    orderIndex = orderCounter++
                )
            }
        }

        // Order by canonical category first, placing standard Unicode-ordered sections ahead of
        // dated/uncategorized additions so each category leads with familiar primary emojis.
        return map.values
            .sortedWith(
                compareBy<MutableEntry> { it.category.ordinal }
                    .thenByDescending { it.isExplicitCategory }
                    .thenBy { it.orderIndex }
            )
            .mapIndexed { idx, entry ->
                EmojiEntry(
                    emoji = entry.emoji,
                    category = entry.category,
                    keywords = entry.keywords.toList(),
                    englishTokens = entry.englishTokens.toList(),
                    orderIndex = idx
                )
            }
    }

    private data class SectionMapping(
        val category: EmojiCategory?,
        val explicit: Boolean,
        val skip: Boolean,
        val inlineSubgroup: String = ""
    )

    private fun mapSectionHeader(header: String): SectionMapping {
        return when {
            header.startsWith("金钱符号") || header.startsWith("Component") ->
                SectionMapping(null, explicit = false, skip = true)
            header.startsWith("Smileys") ->
                SectionMapping(EmojiCategory.SMILEYS, explicit = true, skip = false)
            header.startsWith("People") ->
                SectionMapping(
                    EmojiCategory.PEOPLE,
                    explicit = true,
                    skip = false,
                    inlineSubgroup = header.removePrefix("People & Body").trim()
                )
            header.startsWith("Animals") ->
                SectionMapping(
                    EmojiCategory.NATURE,
                    explicit = true,
                    skip = false,
                    inlineSubgroup = header.removePrefix("Animals & Nature").trim()
                )
            header.startsWith("Food") ->
                SectionMapping(
                    EmojiCategory.FOOD,
                    explicit = true,
                    skip = false,
                    inlineSubgroup = header.removePrefix("Food & Drink").trim()
                )
            header.startsWith("Travel") ->
                SectionMapping(
                    EmojiCategory.TRAVEL,
                    explicit = true,
                    skip = false,
                    inlineSubgroup = header.removePrefix("Travel & Places").trim()
                )
            header.startsWith("Activities") || header.startsWith("arts") ->
                SectionMapping(EmojiCategory.ACTIVITIES, explicit = true, skip = false, inlineSubgroup = header)
            header.startsWith("Objects") || header.startsWith("light") ->
                SectionMapping(EmojiCategory.OBJECTS, explicit = true, skip = false, inlineSubgroup = header)
            header.startsWith("Symbols") ->
                SectionMapping(EmojiCategory.SYMBOLS, explicit = true, skip = false)
            header.startsWith("Flags") ->
                SectionMapping(EmojiCategory.FLAGS, explicit = true, skip = false)
            else ->
                // Dated sections (2023, 2024, 2025 Unicode 17.0) or 未分类
                SectionMapping(null, explicit = false, skip = false)
        }
    }

    private fun classifyUncategorized(emoji: String): EmojiCategory {
        RECENT_OR_UNCAT_OVERRIDES[emoji]?.let { return it }
        if (extractRegionalIndicatorIso(emoji) != null) return EmojiCategory.FLAGS
        return EmojiCategory.OBJECTS
    }

    private fun extractSubgroupTokens(comment: String): List<String> {
        if (comment.isBlank()) return emptyList()
        return comment.lowercase(Locale.US)
            .split(NON_ALNUM_REGEX)
            .filter { it.length >= 2 && it !in SUBGROUP_STOP_WORDS }
            .distinct()
    }

    private fun buildEnglishTokens(
        emoji: String,
        keywords: List<String>,
        subgroupTokens: List<String>
    ): List<String> {
        val tokens = LinkedHashSet<String>()

        // 1. Built-in English/ASCII keywords from Rime-ICE emoji-map.txt (e.g. love, kiss, party, OK, Doge)
        for (kw in keywords) {
            val parts = kw.lowercase(Locale.US).split(NON_ALNUM_REGEX)
            for (p in parts) {
                if (p.length >= 2 && p.all { it in 'a'..'z' || it in '0'..'9' }) {
                    tokens.add(p)
                }
            }
        }

        // 2. Flag ISO country names via JDK/Android Locale
        val iso = extractRegionalIndicatorIso(emoji)
        if (iso != null) {
            tokens.add("flag")
            tokens.add(iso.lowercase(Locale.US))
            val countryName = Locale("", iso).getDisplayCountry(Locale.ENGLISH)
            if (countryName.isNotBlank() && !countryName.equals(iso, ignoreCase = true)) {
                for (w in countryName.lowercase(Locale.US).split(NON_ALNUM_REGEX)) {
                    if (w.length >= 2 && w !in UNICODE_NAME_STOP_WORDS) {
                        tokens.add(w)
                    }
                }
            }
            ISO_EXTRA_ALIASES[iso]?.let { tokens.addAll(it) }
            return tokens.toList()
        }

        // 3. Official Unicode character names via standard Character.getName(cp)
        var i = 0
        while (i < emoji.length) {
            val cp = emoji.codePointAt(i)
            i += Character.charCount(cp)
            if (cp == 0xFE0F || cp == 0xFE0E || cp == 0x200D || cp == 0x20E3) continue
            if (cp in 0x1F3FB..0x1F3FF) continue // skin tone modifiers
            val name = runCatching { Character.getName(cp) }.getOrNull() ?: continue
            for (word in name.lowercase(Locale.US).split(NON_ALNUM_REGEX)) {
                if (word.length >= 2 && word !in UNICODE_NAME_STOP_WORDS) {
                    tokens.add(word)
                }
            }
        }

        // 4. Subgroup tags
        tokens.addAll(subgroupTokens)
        return tokens.toList()
    }

    internal fun extractRegionalIndicatorIso(emoji: String): String? {
        val cps = ArrayList<Int>(4)
        var i = 0
        while (i < emoji.length) {
            val cp = emoji.codePointAt(i)
            i += Character.charCount(cp)
            if (cp != 0xFE0F) cps.add(cp)
        }
        if (cps.size != 2) return null
        if (cps[0] !in 0x1F1E6..0x1F1FF || cps[1] !in 0x1F1E6..0x1F1FF) return null
        val c1 = ('A'.code + (cps[0] - 0x1F1E6)).toChar()
        val c2 = ('A'.code + (cps[1] - 0x1F1E6)).toChar()
        return "$c1$c2"
    }
}
