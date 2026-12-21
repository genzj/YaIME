package info.genzj.yaime.keyboard.layouts

import info.genzj.yaime.keyboard.model.KeyAction

data class SymbolItem(
    val label: String,
    val action: KeyAction
)

data class SymbolCategory(
    val id: String,
    val title: String,
    val items: List<SymbolItem>
)

/**
 * Categorized punctuation & symbol sets for the More Punctuation panel (符).
 */
object SymbolCatalog {

    private fun text(s: String) = SymbolItem(s, KeyAction.CommitText(s))
    private fun pair(open: String, close: String) =
        SymbolItem("$open$close", KeyAction.CommitPair(open, close))

    val categories: List<SymbolCategory> = listOf(
        SymbolCategory(
            id = "common",
            title = "常用",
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
            items = listOf(
                text("，"), text("。"), text("、"), text("；"), text("："), text("？"),
                text("！"), text("……"), text("——"), text("·"), text("～"), text("￥"),
                pair("“", "”"), pair("‘", "’"), pair("（", "）"), pair("【", "】"), pair("《", "》"), pair("〈", "〉"),
                pair("「", "」"), pair("『", "』"), pair("〔", "〕"), pair("〖", "〗"), text("※"), text("§")
            )
        ),
        SymbolCategory(
            id = "en",
            title = "英文",
            items = listOf(
                text(","), text("."), text("?"), text("!"), text(":"), text(";"),
                text("'"), text("\""), text("`"), text("~"), text("@"), text("#"),
                text("$"), text("%"), text("^"), text("&"), text("*"), text("_"),
                text("-"), text("+"), text("="), text("/"), text("\\"), text("|"),
                pair("(", ")"), pair("[", "]"), pair("{", "}"), pair("<", ">"), text(".com"), text("https://")
            )
        ),
        SymbolCategory(
            id = "math",
            title = "数学",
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
