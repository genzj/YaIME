package info.genzj.yaime.rime

/**
 * Structured representation of an active Baidu Luanxu 17 composing state.
 *
 * Separating the three parts allows both the destination EditText and the candidate top bar
 * to render unmistakable, human-readable feedback on every keystroke, Backspace, pill filter,
 * and partial candidate selection — without ever leaking raw internal key codes like "sm".
 */
data class LuanxuComposingParts(
    /** Already-selected Hanzi/text prefix from RIME preedit (e.g. "听" in preedit="听sm"). */
    val confirmedPrefix: String = "",
    /** Decoded real-pinyin syllables for complete 2-key active pairs (e.g. ["ting", "shuo"]). */
    val completedSyllables: List<String> = emptyList(),
    /** Initial hint for an incomplete trailing odd key (e.g. "sh" for 's', "h/p" for 'h'). */
    val trailingInitialHint: String? = null
) {
    /** Full human-readable composing text (e.g. "ting shuo", "ting sh", "听 shuo", "听 sh"). */
    fun toDisplayString(): String {
        val parts = ArrayList<String>(completedSyllables.size + 2)
        if (confirmedPrefix.isNotEmpty()) parts.add(confirmedPrefix)
        parts.addAll(completedSyllables)
        if (!trailingInitialHint.isNullOrEmpty()) parts.add(trailingInitialHint)
        return parts.joinToString(" ")
    }

    /** Only the active (unconfirmed) pinyin portion (completed syllables + trailing initial hint). */
    fun activePinyinString(): String {
        val parts = ArrayList<String>(completedSyllables.size + 1)
        parts.addAll(completedSyllables)
        if (!trailingInitialHint.isNullOrEmpty()) parts.add(trailingInitialHint)
        return parts.joinToString(" ")
    }
}

/**
 * Formats the real Mandarin pinyin hint shown in the composing bar and destination input box
 * for Baidu Luanxu 17 Pinyin.
 *
 * Strategy:
 * - Splits RIME `preedit` into any already-selected `confirmedPrefix` (e.g. "听" in "听sm")
 *   and the remaining active Luanxu 17 ASCII key codes (e.g. "sm", "tys", "bdhbs").
 * - Every Luanxu 17 syllable is strictly 2 keys, so `completePairs = activeCode.length / 2`
 *   syllables are decoded from RIME candidate comments (truncated to `completePairs` so RIME's
 *   auto-completion of a trailing odd key never masks Backspace deletion!), with a deterministic
 *   2-key Mandarin syllable fallback so raw internal codes like "sm" never leak.
 * - Any odd trailing key (`activeCode.length % 2 == 1`) is rendered as its initial mapping hint
 *   (e.g. 's' -> "sh", 'h' -> "h/p", 'q' -> "q/~").
 */
object RealPinyinFormatter {

    private val INITIAL_HINTS: Map<Char, String> = mapOf(
        'h' to "h/p",
        's' to "sh",
        'z' to "zh",
        'b' to "b",
        'x' to "x",
        'm' to "m/s",
        'l' to "l",
        'd' to "d",
        'y' to "y",
        'w' to "w/z",
        'j' to "j/k",
        'n' to "n/r",
        'c' to "ch",
        'q' to "q/~",
        'g' to "g",
        'f' to "c/f",
        't' to "t"
    )

    private val KEY_LABELS: Map<Char, String> = mapOf(
        'h' to "HP",
        's' to "Sh",
        'z' to "Zh",
        'b' to "B",
        'x' to "oXv",
        'm' to "MS",
        'l' to "L",
        'd' to "D",
        'y' to "Y",
        'w' to "WZ",
        'j' to "JK",
        'n' to "NR",
        'c' to "Ch",
        'q' to "Q~",
        'g' to "G",
        'f' to "CF",
        't' to "T"
    )

    private val INITIAL_CANDIDATES: Map<Char, List<String>> = mapOf(
        'h' to listOf("h", "p"),
        's' to listOf("sh"),
        'z' to listOf("zh"),
        'b' to listOf("b"),
        'x' to listOf("x"),
        'm' to listOf("m", "s"),
        'l' to listOf("l"),
        'd' to listOf("d"),
        'y' to listOf("y"),
        'w' to listOf("w", "z"),
        'j' to listOf("j", "k"),
        'n' to listOf("n", "r"),
        'c' to listOf("ch"),
        'q' to listOf("q", ""),
        'g' to listOf("g"),
        'f' to listOf("f", "c"),
        't' to listOf("t")
    )

    private val FINAL_CANDIDATES: Map<Char, List<String>> = mapOf(
        'q' to listOf("ian", "uang"),
        'c' to listOf("ui", "iang"),
        'z' to listOf("ang", "iao"),
        'b' to listOf("ao", "iong"),
        'y' to listOf("ing", "eng"),
        't' to listOf("ong", "er"),
        'm' to listOf("uo", "ie"),
        'x' to listOf("uan", "o", "uai", "ü"),
        'l' to listOf("ai", "ue", "üe"),
        'n' to listOf("an"),
        'g' to listOf("ei", "un"),
        's' to listOf("en", "in"),
        'h' to listOf("a", "ia", "ua"),
        'f' to listOf("ou", "iu"),
        'w' to listOf("e"),
        'j' to listOf("i"),
        'd' to listOf("u")
    )

    private val VALID_MANDARIN_SYLLABLES: Set<String> = setOf(
        // Zero-initial
        "a", "ai", "an", "ang", "ao", "e", "ei", "en", "eng", "er", "o", "ou",
        // b
        "ba", "bai", "ban", "bang", "bao", "bei", "ben", "beng", "bi", "bian", "biao", "bie", "bin", "bing", "bo", "bu",
        // p
        "pa", "pai", "pan", "pang", "pao", "pei", "pen", "peng", "pi", "pian", "piao", "pie", "pin", "ping", "po", "pou", "pu",
        // m
        "ma", "mai", "man", "mang", "mao", "me", "mei", "men", "meng", "mi", "mian", "miao", "mie", "min", "ming", "miu", "mo", "mou", "mu",
        // f
        "fa", "fan", "fang", "fei", "fen", "feng", "fo", "fou", "fu",
        // d
        "da", "dai", "dan", "dang", "dao", "de", "dei", "den", "deng", "di", "dia", "dian", "diao", "die", "ding", "diu", "dong", "dou", "du", "duan", "dui", "dun", "duo",
        // t
        "ta", "tai", "tan", "tang", "tao", "te", "tei", "teng", "ti", "tian", "tiao", "tie", "ting", "tong", "tou", "tu", "tuan", "tui", "tun", "tuo",
        // n
        "na", "nai", "nan", "nang", "nao", "ne", "nei", "nen", "neng", "ni", "nian", "niang", "niao", "nie", "nin", "ning", "niu", "nong", "nou", "nu", "nuan", "nuo", "nü", "nüe",
        // l
        "la", "lai", "lan", "lang", "lao", "le", "lei", "leng", "li", "lia", "lian", "liang", "liao", "lie", "lin", "ling", "liu", "lo", "long", "lou", "lu", "luan", "lun", "luo", "lü", "lüe",
        // g
        "ga", "gai", "gan", "gang", "gao", "ge", "gei", "gen", "geng", "gong", "gou", "gu", "gua", "guai", "guan", "guang", "gui", "gun", "guo",
        // k
        "ka", "kai", "kan", "kang", "kao", "ke", "kei", "ken", "keng", "kong", "kou", "ku", "kua", "kuai", "kuan", "kuang", "kui", "kun", "kuo",
        // h
        "ha", "hai", "han", "hang", "hao", "he", "hei", "hen", "heng", "hong", "hou", "hu", "hua", "huai", "huan", "huang", "hui", "hun", "huo",
        // j
        "ji", "jia", "jian", "jiang", "jiao", "jie", "jin", "jing", "jiong", "jiu", "ju", "juan", "jue", "jun",
        // q
        "qi", "qia", "qian", "qiang", "qiao", "qie", "qin", "qing", "qiong", "qiu", "qu", "quan", "que", "qun",
        // x
        "xi", "xia", "xian", "xiang", "xiao", "xie", "xin", "xing", "xiong", "xiu", "xu", "xuan", "xue", "xun",
        // zh
        "zha", "zhai", "zhan", "zhang", "zhao", "zhe", "zhei", "zhen", "zheng", "zhi", "zhong", "zhou", "zhu", "zhua", "zhuai", "zhuan", "zhuang", "zhui", "zhun", "zhuo",
        // ch
        "cha", "chai", "chan", "chang", "chao", "che", "chen", "cheng", "chi", "chong", "chou", "chu", "chua", "chuai", "chuan", "chuang", "chui", "chun", "chuo",
        // sh
        "sha", "shai", "shan", "shang", "shao", "she", "shei", "shen", "sheng", "shi", "shou", "shu", "shua", "shuai", "shuan", "shuang", "shui", "shun", "shuo",
        // r
        "ran", "rang", "rao", "re", "ren", "reng", "ri", "rong", "rou", "ru", "rua", "ruan", "rui", "run", "ruo",
        // z
        "za", "zai", "zan", "zang", "zao", "ze", "zei", "zen", "zeng", "zi", "zong", "zou", "zu", "zuan", "zui", "zun", "zuo",
        // c
        "ca", "cai", "can", "cang", "cao", "ce", "cen", "ceng", "ci", "cong", "cou", "cu", "cuan", "cui", "cun", "cuo",
        // s
        "sa", "sai", "san", "sang", "sao", "se", "sen", "seng", "si", "song", "sou", "su", "suan", "sui", "sun", "suo",
        // y
        "ya", "yan", "yang", "yao", "ye", "yi", "yin", "ying", "yo", "yong", "you", "yu", "yuan", "yue", "yun",
        // w
        "wa", "wai", "wan", "wang", "wei", "wen", "weng", "wo", "wu"
    )

    fun format(schema: RimeSchema, snapshot: RimeContextSnapshot): String {
        if (!snapshot.isComposing) return ""
        return when (schema) {
            RimeSchema.FULL_PINYIN_26 -> {
                val (prefix, active) = formatFullPinyin26Parts(snapshot.preedit, snapshot.rawInput)
                when {
                    prefix.isNotEmpty() && active.isNotEmpty() -> "$prefix $active"
                    prefix.isNotEmpty() -> prefix
                    else -> active
                }
            }
            RimeSchema.LUANXU_17 -> formatLuanxu17Parts(
                rawInput = snapshot.rawInput,
                preedit = snapshot.preedit,
                candidates = snapshot.candidates.asList(),
                highlightedIndex = snapshot.highlightedIndex
            ).toDisplayString()
            RimeSchema.ENGLISH_T9 -> formatEnglishT9(snapshot)
            RimeSchema.ENGLISH_QWERTY -> snapshot.preedit.ifEmpty { snapshot.rawInput }
        }
    }

    /**
     * Splits a 26-key Full Pinyin `preedit` into `(confirmedPrefix, activePinyin)`.
     * Preserves RIME's syllable spaces, `'` separators, and `ü` formatting:
     * - "ni hao"   -> ("", "ni hao")
     * - "xi'an"    -> ("", "xi'an")
     * - "nü ren"   -> ("", "nü ren")
     * - "你hao ma" -> ("你", "hao ma")
     */
    fun formatFullPinyin26Parts(preedit: String, rawInput: String): Pair<String, String> {
        val source = preedit.ifEmpty { rawInput }
        if (source.isEmpty()) return "" to ""

        var splitIdx = source.length
        while (splitIdx > 0) {
            val ch = source[splitIdx - 1]
            if (isFullPinyinCodeChar(ch)) {
                splitIdx--
            } else {
                break
            }
        }
        val confirmedPrefix = source.substring(0, splitIdx).trim()
        val activePinyin = source.substring(splitIdx).trim()
        return confirmedPrefix to activePinyin
    }

    /**
     * Splits RIME `preedit` into `(confirmedPrefix, activeCodeLetters)`.
     * Example:
     * - "ty sm"   -> (""   , "tysm")
     * - "ty s"    -> (""   , "tys")
     * - "听sm"    -> ("听" , "sm")
     * - "听s"     -> ("听" , "s")
     * - "不hb sm" -> ("不" , "hbsm")
     */
    fun splitPreedit(preedit: String, rawInput: String): Pair<String, String> {
        val source = preedit.ifEmpty { rawInput }
        if (source.isEmpty()) return "" to ""

        var splitIdx = source.length
        while (splitIdx > 0) {
            val ch = source[splitIdx - 1]
            if (isActiveCodeChar(ch)) {
                splitIdx--
            } else {
                break
            }
        }
        val confirmedPrefix = source.substring(0, splitIdx).trim()
        val activeLetters = source.substring(splitIdx).filter { it.isAsciiLetter() }
        return confirmedPrefix to activeLetters
    }

    /**
     * Parses a Luanxu 17 composing state into structured parts:
     * confirmed Hanzi prefix, decoded complete 2-key syllables, and optional trailing initial hint.
     */
    fun formatLuanxu17Parts(
        rawInput: String,
        preedit: String,
        candidates: List<RimeCandidate>,
        highlightedIndex: Int = 0,
        selectedLeadingSyllable: String? = null
    ): LuanxuComposingParts {
        val (confirmedPrefix, activeLetters) = splitPreedit(preedit, rawInput)
        if (activeLetters.isEmpty()) {
            val fallbackComment = extractCommentSyllables(
                candidates.getOrNull(highlightedIndex)?.comment
                    ?: candidates.firstOrNull()?.comment.orEmpty()
            )
            return LuanxuComposingParts(
                confirmedPrefix = confirmedPrefix,
                completedSyllables = fallbackComment,
                trailingInitialHint = null
            )
        }

        val completePairs = activeLetters.length / 2
        val trailingHint = if (activeLetters.length % 2 == 1) {
            val lastChar = activeLetters.last()
            INITIAL_HINTS[lastChar.lowercaseChar()] ?: lastChar.toString()
        } else {
            null
        }

        if (completePairs == 0) {
            return LuanxuComposingParts(
                confirmedPrefix = confirmedPrefix,
                completedSyllables = emptyList(),
                trailingInitialHint = trailingHint
            )
        }

        // Prefer a candidate comment that covers all `completePairs` syllables.
        // If `selectedLeadingSyllable` is active, prefer a full-length candidate starting with it;
        // otherwise keep the tail syllables from a full-length candidate and override syllable 0.
        val highlighted = candidates.getOrNull(highlightedIndex) ?: candidates.firstOrNull()
        val highlightedSyllables = extractCommentSyllables(highlighted?.comment.orEmpty())

        val baseSyllables: List<String> = when {
            selectedLeadingSyllable != null -> {
                val matchedFull = candidates.firstOrNull { cand ->
                    val syls = extractCommentSyllables(cand.comment)
                    syls.size >= completePairs && syls.firstOrNull() == selectedLeadingSyllable
                }?.let { extractCommentSyllables(it.comment) }

                if (matchedFull != null) {
                    matchedFull.take(completePairs)
                } else {
                    val anyFull = when {
                        highlightedSyllables.size >= completePairs -> highlightedSyllables
                        else -> candidates.firstOrNull { extractCommentSyllables(it.comment).size >= completePairs }
                            ?.let { extractCommentSyllables(it.comment) }
                    }
                    if (anyFull != null) {
                        buildList(completePairs) {
                            add(selectedLeadingSyllable)
                            addAll(anyFull.drop(1).take(completePairs - 1))
                        }
                    } else {
                        listOf(selectedLeadingSyllable)
                    }
                }
            }
            highlightedSyllables.size >= completePairs -> highlightedSyllables.take(completePairs)
            else -> {
                val fullCand = candidates.firstOrNull { extractCommentSyllables(it.comment).size >= completePairs }
                if (fullCand != null) {
                    extractCommentSyllables(fullCand.comment).take(completePairs)
                } else {
                    highlightedSyllables
                }
            }
        }

        // Fill any remaining uncovered 2-key pairs deterministically so raw ASCII codes like "sm" never leak.
        val completed = ArrayList<String>(completePairs)
        for (i in 0 until completePairs) {
            if (i < baseSyllables.size) {
                completed.add(baseSyllables[i])
            } else {
                val k1 = activeLetters[i * 2]
                val k2 = activeLetters[i * 2 + 1]
                completed.add(decodePairFallback(k1, k2))
            }
        }

        return LuanxuComposingParts(
            confirmedPrefix = confirmedPrefix,
            completedSyllables = completed,
            trailingInitialHint = trailingHint
        )
    }

    /**
     * Deterministically decodes a 2-key Luanxu 17 pair to a valid Mandarin syllable when RIME's
     * candidate comments do not cover that trailing pair, falling back to key labels (e.g. "B·T")
     * if the pair does not correspond to any valid Mandarin syllable.
     */
    fun decodePairFallback(firstKey: Char, secondKey: Char): String {
        val k1 = firstKey.lowercaseChar()
        val k2 = secondKey.lowercaseChar()
        val initials = INITIAL_CANDIDATES[k1]
        val finals = FINAL_CANDIDATES[k2]
        if (initials != null && finals != null) {
            for (init in initials) {
                for (fin in finals) {
                    val candidate = init + fin
                    if (candidate in VALID_MANDARIN_SYLLABLES) {
                        return candidate
                    }
                }
            }
        }
        val l1 = KEY_LABELS[k1] ?: firstKey.uppercaseChar().toString()
        val l2 = KEY_LABELS[k2] ?: secondKey.uppercaseChar().toString()
        return "$l1·$l2"
    }

    private fun extractCommentSyllables(comment: String): List<String> {
        val clean = comment.trim().removePrefix("［").removeSuffix("］").trim()
        if (clean.isEmpty()) return emptyList()
        return clean.split(Regex("\\s+")).filter { it.isNotEmpty() }
    }

    private fun isActiveCodeChar(ch: Char): Boolean {
        return ch.isAsciiLetter() || ch == ' ' || ch == '\''
    }

    private fun isFullPinyinCodeChar(ch: Char): Boolean {
        return ch.isAsciiLetter() || ch == ' ' || ch == '\'' || ch == 'ü' || ch == 'Ü'
    }

    private fun Char.isAsciiLetter(): Boolean = this in 'a'..'z' || this in 'A'..'Z'

    private fun formatEnglishT9(snapshot: RimeContextSnapshot): String {
        val topWord = snapshot.candidates.getOrNull(snapshot.highlightedIndex)?.text
            ?: snapshot.candidates.firstOrNull()?.text
        return if (!topWord.isNullOrEmpty() && snapshot.rawInput.isNotEmpty()) {
            "$topWord (${snapshot.rawInput})"
        } else {
            snapshot.rawInput
        }
    }

    fun initialHintFor(code: Char): String? = INITIAL_HINTS[code.lowercaseChar()]
}
