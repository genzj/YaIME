package info.genzj.yaime.keyboard.layouts

import info.genzj.yaime.keyboard.model.KeyAction

data class SymbolItem(
    val label: String,
    val action: KeyAction,
    val span: Int = 1
)

data class SymbolCategory(
    val id: String,
    val title: String,
    val titleEn: String = title,
    val items: List<SymbolItem>
) {
    fun displayTitle(english: Boolean): String = if (english) titleEn else title
}

/**
 * Categorized punctuation & symbol sets for the More Punctuation panel (符).
 */
object SymbolCatalog {

    const val COMMON_CATEGORY_ID = "common"
    const val ENGLISH_CATEGORY_ID = "en"
    const val WEB_CATEGORY_ID = "web"

    fun defaultCategoryId(usesWebSymbolTab: Boolean, isEnglishMode: Boolean): String = when {
        usesWebSymbolTab -> WEB_CATEGORY_ID
        isEnglishMode -> ENGLISH_CATEGORY_ID
        else -> COMMON_CATEGORY_ID
    }

    val WEB_PREFIXES: List<String> = listOf("https://", "http://", "www.")
    val WEB_SYMBOLS: List<String> = listOf("@", "/", ":", "?", "=", "&")
    val DOMAIN_SUFFIXES: List<String> = listOf(
        ".com", ".cn", ".com.cn",
        ".net", ".org", ".io",
        ".gov.cn", ".edu.cn", ".co",
        ".me", ".app", ".dev"
    )
    val EMAIL_SUFFIXES: List<String> = listOf(
        "@qq.com", "@163.com", "@126.com",
        "@sina.com", "@gmail.com",
        "@outlook.com", "@hotmail.com",
        "@foxmail.com", "@icloud.com"
    )

    /**
     * Domain and email suffixes that retract a preceding IME-inserted English auto-space
     * (without appending a trailing auto-space). Prefixes like "https://" / "www." and
     * standalone "@" intentionally remain outside this set so leading spaces are preserved.
     */
    val RETRACT_SPACE_WEB_TOKENS: Set<String> = (DOMAIN_SUFFIXES + EMAIL_SUFFIXES).toSet()

    private fun text(s: String, span: Int = 1) = SymbolItem(s, KeyAction.CommitText(s), span)
    private fun pair(open: String, close: String) =
        SymbolItem("$open$close", KeyAction.CommitPair(open, close))

    val categories: List<SymbolCategory> = listOf(
        SymbolCategory(
            id = COMMON_CATEGORY_ID,
            title = "常用",
            titleEn = "Common",
            items = listOf(
                text("，"), text("。"), text("？"), text("！"), text("、"), text("："),
                text("；"), pair("“", "”"), pair("‘", "’"), pair("（", "）"), pair("《", "》"), pair("【", "】"),
                text("……"), text("——"), text("~"), text("@"), text("#"), text("￥"),
                text("$"), text("%"), text("&"), text("*"), text("-"), text("_"),
                text("+"), text("="), text("/"), text("\\"), text("·"), text("|")
            )
        ),
        SymbolCategory(
            id = "cn",
            title = "中文",
            titleEn = "Chinese",
            items = listOf(
                text("，"), text("。"), text("、"), text("；"), text("："), text("？"),
                text("！"), text("……"), text("——"), text("·"), text("～"), text("￥"),
                pair("“", "”"), pair("‘", "’"), pair("（", "）"), pair("【", "】"), pair("《", "》"), pair("〈", "〉"),
                pair("「", "」"), pair("『", "』"), pair("〔", "〕"), pair("〖", "〗"), text("※"), text("§")
            )
        ),
        SymbolCategory(
            id = ENGLISH_CATEGORY_ID,
            title = "英文",
            titleEn = "English",
            items = listOf(
                text(","), text("."), text("?"), text("!"), text(":"), text(";"),
                text("'"), text("\""), text("`"), text("~"), text("@"), text("#"),
                text("$"), text("%"), text("^"), text("&"), text("*"), text("_"),
                text("-"), text("+"), text("="), text("/"), text("\\"), text("|"),
                pair("(", ")"), pair("[", "]"), pair("{", "}"), pair("<", ">")
            )
        ),
        SymbolCategory(
            id = WEB_CATEGORY_ID,
            title = "网络",
            titleEn = "Web",
            items = buildList {
                WEB_PREFIXES.forEach { add(text(it, span = 2)) }
                WEB_SYMBOLS.forEach { add(text(it, span = 1)) }
                DOMAIN_SUFFIXES.forEach { add(text(it, span = 2)) }
                EMAIL_SUFFIXES.forEach { suffix ->
                    add(text(suffix, span = if (suffix.length >= 9) 3 else 2))
                }
            }
        ),
        SymbolCategory(
            id = "math",
            title = "数学",
            titleEn = "Math",
            items = listOf(
                text("+"), text("-"), text("×"), text("÷"), text("="), text("≠"),
                text("≈"), text("≡"), text("<"), text(">"), text("≤"), text("≥"),
                text("±"), text("√"), text("∞"), text("π"), text("°"), text("℃"),
                text("℉"), text("%"), text("‰"), text("∑"), text("∏"), text("∫"),
                text("∂"), text("∆"), text("∈"), text("∉"), text("⊂"), text("∪")
            )
        ),
        SymbolCategory(
            id = "brackets",
            title = "括号",
            titleEn = "Brackets",
            items = listOf(
                pair("（", "）"), pair("(", ")"), pair("【", "】"), pair("[", "]"), pair("《", "》"), pair("<", ">"),
                pair("{", "}"), pair("「", "」"), pair("『", "』"), pair("〈", "〉"), pair("〔", "〕"), pair("〖", "〗"),
                pair("“", "”"), pair("‘", "’"), pair("\"", "\""), pair("'", "'"), text("（"), text("）"),
                text("【"), text("】"), text("《"), text("》"), text("("), text(")")
            )
        ),
        SymbolCategory(
            id = "misc",
            title = "特殊",
            titleEn = "Misc",
            items = listOf(
                text("→"), text("←"), text("↑"), text("↓"), text("↔"), text("✓"),
                text("✗"), text("★"), text("☆"), text("♥"), text("♦"), text("♠"),
                text("♣"), text("●"), text("○"), text("■"), text("□"), text("▲"),
                text("△"), text("©"), text("®"), text("™"), text("€"), text("£"),
                text("①"), text("②"), text("③"), text("④"), text("⑤"), text("⑥")
            )
        )
    )
}
