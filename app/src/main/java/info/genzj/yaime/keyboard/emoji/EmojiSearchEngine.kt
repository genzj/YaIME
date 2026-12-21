package info.genzj.yaime.keyboard.emoji

import java.util.Locale

/**
 * Bilingual (Chinese + English) ranked search engine over the Rime-ICE emoji catalog.
 *
 * Supports:
 * - Chinese exact/prefix/substring matching against Rime-ICE's curated `emoji-map.txt` keywords
 * - English word-boundary matching against Unicode names, ISO country names, Rime-ICE English
 *   keywords, and a curated everyday English synonym bridge (e.g., `smile`, `happy`, `coffee`,
 *   `sad`, `car`, `gift`, `china`, `thanks`)
 * - Live RIME candidate matching so typing Chinese via Luanxu 17 or English via QWERTY/T9 surfaces
 *   matching emojis in real time before pressing Space.
 */
class EmojiSearchEngine(
    private val entries: List<EmojiEntry>
) {
    fun search(
        query: String,
        liveCandidates: List<String> = emptyList(),
        frequencyCounts: Map<String, Int> = emptyMap(),
        limit: Int = DEFAULT_LIMIT
    ): List<EmojiEntry> {
        val trimmed = query.trim()
        val cleanLive = liveCandidates
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(MAX_LIVE_CANDIDATES)

        if (trimmed.isEmpty() && cleanLive.isEmpty()) {
            return emptyList()
        }

        val queryTerms = if (trimmed.isNotEmpty()) {
            val split = trimmed.split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
            if (split.size > 1) listOf(trimmed) + split else split
        } else {
            emptyList()
        }

        val scored = ArrayList<Pair<EmojiEntry, Int>>(64)
        for (entry in entries) {
            var bestScore = 0

            // 1. Score explicit typed query terms
            for (term in queryTerms) {
                val s = scoreTerm(entry, term)
                if (s > bestScore) bestScore = s
            }

            // 2. Score live RIME candidates (e.g., mid-composition Chinese "中国", "开心", or EN completions)
            for ((rank, cand) in cleanLive.withIndex()) {
                val base = scoreTerm(entry, cand)
                if (base > 0) {
                    // Slight rank decay so candidate #0 outranks lower candidates
                    val weighted = (base - rank * 35).coerceAtLeast(100)
                    if (weighted > bestScore) bestScore = weighted
                }
            }

            if (bestScore > 0) {
                val freqBonus = ((frequencyCounts[entry.emoji] ?: 0) * 6).coerceAtMost(60)
                scored.add(entry to (bestScore + freqBonus))
            }
        }

        scored.sortWith(
            compareByDescending<Pair<EmojiEntry, Int>> { it.second }
                .thenBy { it.first.orderIndex }
        )

        return scored.take(limit).map { it.first }
    }

    private fun scoreTerm(entry: EmojiEntry, rawTerm: String): Int {
        if (rawTerm.isEmpty()) return 0
        if (isAsciiQuery(rawTerm)) {
            return scoreEnglishTerm(entry, rawTerm.lowercase(Locale.US))
        }
        return scoreChineseTerm(entry, rawTerm)
    }

    private fun scoreChineseTerm(entry: EmojiEntry, term: String): Int {
        var best = 0
        for (kw in entry.keywords) {
            val s = when {
                kw == term -> 1000
                kw.startsWith(term) -> 650 - (kw.length - term.length).coerceAtMost(80) * 5
                kw.contains(term) -> 360 - (kw.length - term.length).coerceAtMost(40) * 4
                term.length >= 2 && kw.length >= 2 && term.contains(kw) -> 240
                else -> 0
            }
            if (s > best) best = s
        }
        return best
    }

    private fun scoreEnglishTerm(entry: EmojiEntry, term: String): Int {
        var best = 0

        // A. Direct case-insensitive match on Rime-ICE built-in English keywords (e.g. love, kiss, party, OK)
        for (kw in entry.keywords) {
            val lower = kw.lowercase(Locale.US)
            val s = when {
                lower == term -> 980
                term.length >= 2 && lower.startsWith(term) -> 600 - (lower.length - term.length).coerceAtMost(20) * 10
                else -> 0
            }
            if (s > best) best = s
        }

        // B. Curated English synonym bridge -> Rime-ICE Chinese & English keywords
        ENGLISH_SYNONYM_MAP[term]?.let { targets ->
            val s = scoreBridgeTargets(entry, targets, exactMultiplier = 940, prefixMultiplier = 580)
            if (s > best) best = s
        }
        if (term.length >= 3 && best < 700) {
            for ((synKey, targets) in ENGLISH_SYNONYM_MAP) {
                if (synKey.startsWith(term) && synKey != term) {
                    val s = scoreBridgeTargets(entry, targets, exactMultiplier = 680, prefixMultiplier = 380)
                    if (s > best) best = s
                }
            }
        }

        // C. Word-boundary matching against Unicode names, ISO countries, and subgroup tokens
        for (token in entry.englishTokens) {
            val s = when {
                token == term -> 760
                term.length >= 2 && token.startsWith(term) -> {
                    val extra = (token.length - term.length).coerceAtMost(12)
                    440 - extra * 18
                }
                else -> 0
            }
            if (s > best) best = s
        }

        return best
    }

    private fun scoreBridgeTargets(
        entry: EmojiEntry,
        targets: List<String>,
        exactMultiplier: Int,
        prefixMultiplier: Int
    ): Int {
        var best = 0
        for ((idx, target) in targets.withIndex()) {
            val decay = (idx * 12).coerceAtMost(80)
            val isAscii = isAsciiQuery(target)
            if (isAscii) {
                for (tok in entry.englishTokens) {
                    if (tok == target) {
                        val s = exactMultiplier - decay
                        if (s > best) best = s
                    } else if (tok.startsWith(target)) {
                        val s = prefixMultiplier - decay
                        if (s > best) best = s
                    }
                }
            } else {
                for (kw in entry.keywords) {
                    if (kw == target) {
                        val s = exactMultiplier - decay
                        if (s > best) best = s
                    } else if (kw.startsWith(target)) {
                        val s = prefixMultiplier - decay
                        if (s > best) best = s
                    }
                }
            }
        }
        return best
    }

    private fun isAsciiQuery(s: String): Boolean {
        for (ch in s) {
            if (ch.code > 0x7F) return false
        }
        return true
    }

    companion object {
        private const val DEFAULT_LIMIT = 60
        private const val MAX_LIVE_CANDIDATES = 10
        private val WHITESPACE_REGEX = Regex("\\s+")

        /**
         * Curated everyday English query -> Rime-ICE Chinese / Unicode keyword bridge.
         * Covers common conversational English search terms whose literal Unicode names differ
         * (e.g., `coffee` -> "HOT BEVERAGE", `car` -> "AUTOMOBILE", `sad` -> "CRYING/PENSIVE FACE",
         * `smile` -> "SMILING/GRINNING FACE", `happy` -> "开心/高兴").
         */
        private val ENGLISH_SYNONYM_MAP: Map<String, List<String>> = mapOf(
            "smile" to listOf("笑脸", "微笑", "笑", "smiling", "grinning"),
            "happy" to listOf("开心", "高兴", "哈哈", "微笑", "笑脸", "幸福", "grinning"),
            "laugh" to listOf("大笑", "笑哭", "哈哈", "笑死", "笑"),
            "haha" to listOf("哈哈", "大笑", "笑哭", "开心"),
            "lol" to listOf("笑哭", "大笑", "笑死", "哈哈"),
            "lmao" to listOf("笑哭", "大笑", "打滚", "笑死"),
            "joy" to listOf("笑哭", "开心", "喜悦", "高兴"),
            "sad" to listOf("难过", "伤心", "悲伤", "忧伤", "失落", "哭", "委屈"),
            "cry" to listOf("哭", "大哭", "流泪", "眼泪", "笑哭", "伤心"),
            "tear" to listOf("流泪", "眼泪", "哭", "含泪"),
            "tears" to listOf("流泪", "眼泪", "哭", "笑哭"),
            "love" to listOf("爱", "爱心", "红心", "喜欢", "爱情", "比心"),
            "heart" to listOf("红心", "爱心", "心", "心碎", "心动"),
            "kiss" to listOf("亲亲", "飞吻", "亲", "吻"),
            "hug" to listOf("抱抱", "拥抱"),
            "wink" to listOf("眨眼", "媚眼"),
            "blush" to listOf("脸红", "微笑", "害羞"),
            "shy" to listOf("害羞", "脸红", "羞涩"),
            "angry" to listOf("生气", "愤怒", "发火", "怒"),
            "mad" to listOf("生气", "愤怒", "发火", "怒"),
            "rage" to listOf("愤怒", "生气", "发飙"),
            "cool" to listOf("酷", "墨镜", "帅"),
            "ok" to listOf("好", "好的", "OK", "没问题", "赞"),
            "okay" to listOf("好", "好的", "OK", "赞"),
            "yes" to listOf("对", "好的", "赞", "勾", "正确"),
            "no" to listOf("不", "错", "禁止", "叉", "反对"),
            "good" to listOf("赞", "点赞", "棒", "好", "厉害"),
            "great" to listOf("赞", "棒", "厉害", "好"),
            "nice" to listOf("赞", "棒", "好", "微笑"),
            "like" to listOf("赞", "点赞", "喜欢", "爱"),
            "dislike" to listOf("踩", "差评", "倒赞"),
            "thumb" to listOf("赞", "点赞", "大拇指", "踩"),
            "thumbs" to listOf("赞", "点赞", "大拇指", "踩"),
            "thumbsup" to listOf("赞", "点赞", "大拇指"),
            "thumbsdown" to listOf("踩", "倒赞"),
            "clap" to listOf("鼓掌", "拍手"),
            "bravo" to listOf("鼓掌", "赞", "厉害"),
            "pray" to listOf("祈祷", "合十", "拜托", "感谢", "谢谢"),
            "thanks" to listOf("谢谢", "感谢", "祈祷", "合十", "鞠躬"),
            "thank" to listOf("谢谢", "感谢", "祈祷", "合十"),
            "please" to listOf("拜托", "祈祷", "合十", "求求"),
            "sorry" to listOf("抱歉", "对不起", "鞠躬", "委屈"),
            "hi" to listOf("你好", "挥手", "打招呼"),
            "hello" to listOf("你好", "挥手", "打招呼"),
            "bye" to listOf("再见", "拜拜", "挥手"),
            "wave" to listOf("挥手", "再见", "你好", "海浪"),
            "shrug" to listOf("摊手", "耸肩", "无奈"),
            "facepalm" to listOf("捂脸", "无语"),
            "think" to listOf("思考", "深思", "想想", "疑问"),
            "thinking" to listOf("思考", "深思", "想想", "疑问"),
            "hmm" to listOf("思考", "深思", "疑惑"),
            "shock" to listOf("震惊", "惊讶", "吃惊", "惊呆"),
            "wow" to listOf("惊讶", "震惊", "星星眼", "崇拜"),
            "omg" to listOf("震惊", "惊讶", "天哪", "惊呆"),
            "scared" to listOf("害怕", "恐惧", "尖叫", "惊恐"),
            "fear" to listOf("害怕", "恐惧", "尖叫"),
            "sweat" to listOf("汗", "冷汗", "尴尬"),
            "awkward" to listOf("尴尬", "冷汗", "汗"),
            "sleep" to listOf("睡觉", "睡着", "困", "晚安"),
            "sleepy" to listOf("困", "困了", "睡觉", "打哈欠"),
            "tired" to listOf("疲惫", "累", "困", "叹气"),
            "sick" to listOf("生病", "感冒", "发烧", "口罩", "呕吐"),
            "ill" to listOf("生病", "感冒", "发烧", "口罩"),
            "fever" to listOf("发烧", "体温计"),
            "coffee" to listOf("咖啡", "热饮"),
            "tea" to listOf("茶", "绿茶", "奶茶", "茶壶"),
            "drink" to listOf("喝", "饮料", "咖啡", "茶", "啤酒", "干杯"),
            "beer" to listOf("啤酒", "干杯"),
            "wine" to listOf("红酒", "葡萄酒", "香槟"),
            "food" to listOf("美食", "好吃", "汉堡", "披萨", "面条", "米饭"),
            "eat" to listOf("吃", "好吃", "美食", "餐具"),
            "hungry" to listOf("饿", "好吃", "流口水", "美食"),
            "yummy" to listOf("好吃", "美味", "流口水"),
            "cake" to listOf("蛋糕", "生日蛋糕", "生日"),
            "birthday" to listOf("生日", "生日蛋糕", "蛋糕", "礼花", "礼物"),
            "pizza" to listOf("披萨"),
            "burger" to listOf("汉堡"),
            "dog" to listOf("狗", "小狗", "狗狗", "狗头"),
            "puppy" to listOf("小狗", "狗", "狗狗"),
            "cat" to listOf("猫", "猫咪", "小猫", "猫头"),
            "kitty" to listOf("小猫", "猫咪", "猫"),
            "panda" to listOf("熊猫"),
            "monkey" to listOf("猴子", "猴"),
            "car" to listOf("汽车", "小汽车", "轿车", "出租车", "跑车", "automobile"),
            "bus" to listOf("公交车", "巴士", "大巴"),
            "train" to listOf("火车", "高铁", "地铁", "列车"),
            "plane" to listOf("飞机", "航班", "airplane"),
            "flight" to listOf("飞机", "航班", "起飞"),
            "travel" to listOf("旅行", "旅游", "飞机", "行李箱", "地图"),
            "rocket" to listOf("火箭"),
            "fire" to listOf("火", "火焰", "燃烧", "火热"),
            "hot" to listOf("热", "好热", "火", "辣"),
            "lit" to listOf("火", "火焰", "厉害"),
            "cold" to listOf("冷", "好冷", "冻僵", "雪花", "冰"),
            "water" to listOf("水", "水滴", "海浪", "喝水"),
            "sun" to listOf("太阳", "晴天", "阳光", "日出"),
            "sunny" to listOf("晴天", "太阳", "阳光"),
            "moon" to listOf("月亮", "月球", "满月", "月牙"),
            "star" to listOf("星星", "星", "闪亮", "流星"),
            "sparkle" to listOf("闪亮", "星星", "闪烁"),
            "rain" to listOf("下雨", "雨", "雨伞", "暴雨"),
            "snow" to listOf("雪", "下雪", "雪花", "雪人"),
            "weather" to listOf("天气", "太阳", "下雨", "下雪", "多云", "彩虹"),
            "flower" to listOf("花", "玫瑰", "樱花", "向日葵", "花朵"),
            "rose" to listOf("玫瑰", "玫瑰花"),
            "tree" to listOf("树", "大树", "圣诞树", "松树"),
            "gift" to listOf("礼物", "红包", "礼品"),
            "present" to listOf("礼物", "礼品"),
            "party" to listOf("派对", "庆祝", "礼花", "气球", "party"),
            "celebrate" to listOf("庆祝", "礼花", "派对", "干杯"),
            "congrats" to listOf("庆祝", "恭喜", "礼花", "鼓掌"),
            "music" to listOf("音乐", "音符", "唱歌", "耳机", "吉他"),
            "song" to listOf("唱歌", "音乐", "音符", "麦克风"),
            "money" to listOf("钱", "发财", "钞票", "美元", "人民币", "钱包"),
            "cash" to listOf("钞票", "钱", "美元"),
            "rich" to listOf("发财", "钱", "钻石", "皇冠"),
            "phone" to listOf("手机", "电话", "来电"),
            "call" to listOf("电话", "来电", "手机"),
            "computer" to listOf("电脑", "笔记本电脑", "台式电脑"),
            "laptop" to listOf("笔记本电脑", "电脑"),
            "code" to listOf("电脑", "键盘", "笔记本电脑"),
            "work" to listOf("工作", "电脑", "公文包", "办公室"),
            "book" to listOf("书", "书本", "笔记本", "读书"),
            "read" to listOf("书", "读书", "看书", "眼镜"),
            "study" to listOf("学习", "书", "笔记本", "学士帽"),
            "mail" to listOf("邮件", "信封", "信", "邮箱"),
            "email" to listOf("邮件", "电子邮件", "信封"),
            "letter" to listOf("信", "信封", "情书"),
            "time" to listOf("时间", "时钟", "闹钟", "手表", "沙漏"),
            "clock" to listOf("时钟", "闹钟", "钟表"),
            "watch" to listOf("手表", "表"),
            "home" to listOf("家", "房子", "房屋"),
            "house" to listOf("房子", "房屋", "家"),
            "idea" to listOf("灯泡", "电灯泡", "主意"),
            "ghost" to listOf("鬼", "幽灵"),
            "skull" to listOf("骷髅", "头骨", "笑死"),
            "dead" to listOf("骷髅", "头骨", "晕"),
            "poop" to listOf("便便", "大便", "屎"),
            "shit" to listOf("便便", "大便", "屎"),
            "check" to listOf("勾", "对号", "勾选", "完成", "对"),
            "done" to listOf("完成", "勾", "对号", "OK"),
            "warning" to listOf("警告", "注意", "危险"),
            "alert" to listOf("警报", "警告", "铃铛"),
            "win" to listOf("奖杯", "金牌", "胜利", "冠军"),
            "trophy" to listOf("奖杯", "冠军"),
            "medal" to listOf("金牌", "奖牌", "银牌", "铜牌"),
            "sport" to listOf("运动", "足球", "篮球", "跑步", "网球"),
            "ball" to listOf("足球", "篮球", "排球", "网球", "棒球"),
            "game" to listOf("游戏", "手柄", "骰子", "麻将", "扑克"),
            "china" to listOf("中国", "五星红旗"),
            "cn" to listOf("中国"),
            "usa" to listOf("美国"),
            "us" to listOf("美国"),
            "america" to listOf("美国"),
            "uk" to listOf("英国"),
            "japan" to listOf("日本"),
            "korea" to listOf("韩国"),
            "world" to listOf("地球", "世界", "地图"),
            "earth" to listOf("地球", "世界"),
            "eye" to listOf("眼睛", "双眼", "看"),
            "eyes" to listOf("眼睛", "双眼", "偷看"),
            "hand" to listOf("手", "举手", "拍手", "握手", "挥手"),
            "100" to listOf("满分", "一百分", "100"),
            "perfect" to listOf("满分", "赞", "棒", "OK")
        )
    }
}
