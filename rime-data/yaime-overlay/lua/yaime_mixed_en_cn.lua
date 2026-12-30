-- YaIME 26-Key Full Pinyin Mixed English-Chinese Translator (Option A)
-- Synthesizes 1-tap mixed candidates (e.g. Test'zhongwen / Testzhongwen / testzhongwen -> Test中文 / test中文,
-- iphonezhongwen -> iPhone中文, zhongwentest -> 中文test) plus English prefix candidates for 2-tap selection,
-- while guarding pure-Chinese pinyin inputs from false splits and keeping per-keystroke overhead minimal.

local M = {}

-- Common Mandarin pinyin syllables that are also short English words.
-- For implicit all-lowercase inputs (no apostrophe, no leading uppercase), we never split on these
-- so normal pure-Chinese words like anquan (安全), hezuo (合作), manman (慢慢), canjia (参加) stay clean.
local PINYIN_SYLLABLES = {}
do
    local list = {
        "a", "ai", "an", "ang", "ao", "e", "ei", "en", "eng", "er", "o", "ou",
        "ba", "bai", "ban", "bang", "bao", "bei", "ben", "beng", "bi", "bian", "biao", "bie", "bin", "bing", "bo", "bu",
        "pa", "pai", "pan", "pang", "pao", "pei", "pen", "peng", "pi", "pian", "piao", "pie", "pin", "ping", "po", "pou", "pu",
        "ma", "mai", "man", "mang", "mao", "me", "mei", "men", "meng", "mi", "mian", "miao", "mie", "min", "ming", "miu", "mo", "mou", "mu",
        "fa", "fan", "fang", "fei", "fen", "feng", "fo", "fou", "fu",
        "da", "dai", "dan", "dang", "dao", "de", "dei", "den", "deng", "di", "dia", "dian", "diao", "die", "ding", "diu", "dong", "dou", "du", "duan", "dui", "dun", "duo",
        "ta", "tai", "tan", "tang", "tao", "te", "tei", "teng", "ti", "tian", "tiao", "tie", "ting", "tong", "tou", "tu", "tuan", "tui", "tun", "tuo",
        "na", "nai", "nan", "nang", "nao", "ne", "nei", "nen", "neng", "ni", "nian", "niang", "niao", "nie", "nin", "ning", "niu", "nong", "nou", "nu", "nuan", "nuo",
        "la", "lai", "lan", "lang", "lao", "le", "lei", "leng", "li", "lia", "lian", "liang", "liao", "lie", "lin", "ling", "liu", "lo", "long", "lou", "lu", "luan", "lun", "luo",
        "ga", "gai", "gan", "gang", "gao", "ge", "gei", "gen", "geng", "gong", "gou", "gu", "gua", "guai", "guan", "guang", "gui", "gun", "guo",
        "ka", "kai", "kan", "kang", "kao", "ke", "kei", "ken", "keng", "kong", "kou", "ku", "kua", "kuai", "kuan", "kuang", "kui", "kun", "kuo",
        "ha", "hai", "han", "hang", "hao", "he", "hei", "hen", "heng", "hong", "hou", "hu", "hua", "huai", "huan", "huang", "hui", "hun", "huo",
        "ji", "jia", "jian", "jiang", "jiao", "jie", "jin", "jing", "jiong", "jiu", "ju", "juan", "jue", "jun",
        "qi", "qia", "qian", "qiang", "qiao", "qie", "qin", "qing", "qiong", "qiu", "qu", "quan", "que", "qun",
        "xi", "xia", "xian", "xiang", "xiao", "xie", "xin", "xing", "xiong", "xiu", "xu", "xuan", "xue", "xun",
        "zha", "zhai", "zhan", "zhang", "zhao", "zhe", "zhei", "zhen", "zheng", "zhi", "zhong", "zhou", "zhu", "zhua", "zhuai", "zhuan", "zhuang", "zhui", "zhun", "zhuo",
        "cha", "chai", "chan", "chang", "chao", "che", "chen", "cheng", "chi", "chong", "chou", "chu", "chua", "chuai", "chuan", "chuang", "chui", "chun", "chuo",
        "sha", "shai", "shan", "shang", "shao", "she", "shei", "shen", "sheng", "shi", "shou", "shu", "shua", "shuai", "shuan", "shuang", "shui", "shun", "shuo",
        "ran", "rang", "rao", "re", "ren", "reng", "ri", "rong", "rou", "ru", "rua", "ruan", "rui", "run", "ruo",
        "za", "zai", "zan", "zang", "zao", "ze", "zei", "zen", "zeng", "zi", "zong", "zou", "zu", "zuan", "zui", "zun", "zuo",
        "ca", "cai", "can", "cang", "cao", "ce", "cen", "ceng", "ci", "cong", "cou", "cu", "cuan", "cui", "cun", "cuo",
        "sa", "sai", "san", "sang", "sao", "se", "sen", "seng", "si", "song", "sou", "su", "suan", "sui", "sun", "suo",
        "ya", "yan", "yang", "yao", "ye", "yi", "yin", "ying", "yo", "yong", "you", "yu", "yuan", "yue", "yun",
        "wa", "wai", "wan", "wang", "wei", "wen", "weng", "wo", "wu",
        -- Also guard common 2-char pinyin abbreviations / short words that overlap English
        "do", "go", "hi", "no", "so", "to"
    }
    for _, s in ipairs(list) do
        PINYIN_SYLLABLES[s] = true
    end
end

local MAX_CACHE_ENTRIES = 512

function M.init(env)
    env.en_mem = Memory(env.engine, Schema("yaime_en_qwerty"))
    env.cn_translator = Component.Translator(env.engine, env.engine.schema, "translator", "script_translator")
    env.en_cache = {}
    env.en_cache_size = 0
end

function M.fini(env)
    env.en_mem = nil
    env.cn_translator = nil
    env.en_cache = nil
end

local function lookup_english_exact(env, word)
    if not env.en_mem or #word < 2 then
        return nil
    end
    local lower = word:lower()
    local cached = env.en_cache[lower]
    if cached ~= nil then
        return cached or nil
    end

    local found = false
    if env.en_mem:dict_lookup(lower, false, 4) then
        for entry in env.en_mem:iter_dict() do
            local text = entry.text
            if text and text:lower() == lower then
                found = text
                break
            end
        end
    end

    if env.en_cache_size >= MAX_CACHE_ENTRIES then
        env.en_cache = {}
        env.en_cache_size = 0
    end
    env.en_cache[lower] = found
    env.en_cache_size = env.en_cache_size + 1
    return found or nil
end

local function format_english_surface(raw, dict_text)
    -- If user explicitly typed uppercase (e.g. Test, TEST, YaIME), preserve their exact casing.
    if raw:find("%u") then
        return raw
    end
    -- For all-lowercase input, prefer dictionary casing for mixed-case brands (e.g. iphone -> iPhone).
    if dict_text and dict_text:find("%u") and dict_text:lower() == raw then
        return dict_text
    end
    return raw
end

local function query_chinese_full(env, cn_input, max_results)
    if not env.cn_translator or #cn_input == 0 then
        return {}
    end
    local sub_seg = Segment(0, #cn_input)
    sub_seg.tags = Set({ "abc" })
    local trans = env.cn_translator:query(cn_input, sub_seg)
    if not trans then
        return {}
    end
    local results = {}
    local seen = {}
    local scanned = 0
    for cand in trans:iter() do
        scanned = scanned + 1
        if cand._end == #cn_input and cand.text and #cand.text > 0 then
            -- Skip ASCII-only fallbacks so we only stitch actual CJK text
            if cand.text:find("[^\x00-\x7f]") and not seen[cand.text] then
                seen[cand.text] = true
                results[#results + 1] = cand.text
                if #results >= max_results then
                    break
                end
            end
        end
        if scanned >= 16 then
            break
        end
    end
    return results
end

local function emit_mixed(seg, text, span_end, quality)
    local cand = Candidate("mixed_en_cn", seg.start, span_end, text, "")
    cand.quality = quality
    yield(cand)
end

function M.func(input, seg, env)
    if not seg:has_tag("abc") then
        return
    end
    local len = #input
    if len < 3 or len > 32 then
        return
    end
    if input:find("[^A-Za-z']") then
        return
    end

    -- 1. Explicit apostrophe English-first split: e.g. Test'zhongwen, test'zhongwen, YaIME'zhongwen
    local en_sep, cn_sep = input:match("^([A-Za-z][A-Za-z]+)'([a-z']+)$")
    if en_sep and cn_sep then
        local en_dict = lookup_english_exact(env, en_sep)
        local has_upper = en_sep:find("%u") ~= nil
        if en_dict or has_upper then
            local en_surface = format_english_surface(en_sep, en_dict)
            local cn_list = query_chinese_full(env, cn_sep, 3)
            if #cn_list > 0 then
                for idx, cn_text in ipairs(cn_list) do
                    emit_mixed(seg, en_surface .. cn_text, seg._end, 2.0 - idx * 0.05)
                end
                emit_mixed(seg, en_surface, seg.start + #en_sep + 1, 1.35)
                return
            end
        end
    end

    -- Skip further implicit heuristics if input contains apostrophe (handled above or pure pinyin xi'an)
    if input:find("'", 1, true) then
        return
    end

    -- Never split an input that is itself already an exact English word in melt_eng (e.g. Hello -> He + llo)
    if lookup_english_exact(env, input) then
        return
    end

    local starts_upper = input:find("^%u") ~= nil
    local matched_en_first = false

    -- 2. Implicit English-first split: e.g. Testzhongwen, testzhongwen, iphonezhongwen
    if len >= 4 then
        local min_en = starts_upper and 2 or 3
        local max_en = math.min(12, len - 2)
        for k = max_en, min_en, -1 do
            local en_raw = input:sub(1, k)
            local cn_raw = input:sub(k + 1)
            -- Require Chinese remainder to be lowercase letters
            if cn_raw:find("^[a-z]+$") then
                local en_lower = en_raw:lower()
                if starts_upper or not PINYIN_SYLLABLES[en_lower] then
                    local en_dict = lookup_english_exact(env, en_raw)
                    if en_dict then
                        local en_surface = format_english_surface(en_raw, en_dict)
                        local cn_list = query_chinese_full(env, cn_raw, 3)
                        if #cn_list > 0 then
                            local base_q = starts_upper and 1.9 or 1.05
                            for idx, cn_text in ipairs(cn_list) do
                                emit_mixed(seg, en_surface .. cn_text, seg._end, base_q - idx * 0.05)
                            end
                            emit_mixed(seg, en_surface, seg.start + k, base_q - 0.35)
                            matched_en_first = true
                            break
                        end
                    end
                end
            end
        end
    end

    -- 3. Implicit Chinese-first 1-tap suffix: e.g. zhongwentest -> 中文test, zhongwenAI -> 中文AI
    if not matched_en_first and len >= 5 then
        local max_suf = math.min(10, len - 2)
        for m = max_suf, 2, -1 do
            local cn_raw = input:sub(1, len - m)
            local en_raw = input:sub(len - m + 1)
            local suf_upper = en_raw:find("^%u") ~= nil
            if (suf_upper or m >= 3) and cn_raw:find("^[a-z]+$") then
                local en_lower = en_raw:lower()
                if suf_upper or not PINYIN_SYLLABLES[en_lower] then
                    local en_dict = lookup_english_exact(env, en_raw)
                    if en_dict then
                        local en_surface = format_english_surface(en_raw, en_dict)
                        local cn_list = query_chinese_full(env, cn_raw, 2)
                        if #cn_list > 0 then
                            local base_q = suf_upper and 1.6 or 0.95
                            for idx, cn_text in ipairs(cn_list) do
                                emit_mixed(seg, cn_text .. en_surface, seg._end, base_q - idx * 0.05)
                            end
                            break
                        end
                    end
                end
            end
        end
    end
end

return M
