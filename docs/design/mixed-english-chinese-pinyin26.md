# Design Document: Mixed English-First & Chinese Composing in 26-Key Full Pinyin

- **Status**: Proposed & Option A Implemented (PoC)
- **Scope**: `rime-data/yaime-overlay/yaime_pinyin26.schema.yaml` + `rime-data/yaime-overlay/lua/yaime_mixed_en_cn.lua`
- **Related**: Issue #23 (26-Key Chinese Full Pinyin)

---

## 1. Problem Statement

In 26-Key Chinese Full Pinyin (`yaime_pinyin26`), users frequently type inline English words mixed with Chinese pinyin in a single continuous composing sequence—for example:
- `Test'zhongwen` (explicit `'` syllable separator after a capitalized English word)
- `Testzhongwen` (capitalized English prefix followed directly by Chinese pinyin)
- `testzhongwen` (all-lowercase English prefix followed directly by Chinese pinyin)
- `zhongwentest` (Chinese pinyin followed by an English word)

**Observed defect**:
- Typing `zhongwentest` allows producing `中文test` (by confirming partial prefix `中文` and then selecting `test`, albeit at low weight when unconfirmed).
- Typing `Test'zhongwen`, `Testzhongwen`, or `testzhongwen` produces **zero** mixed candidates (`Test中文` / `test中文`) and does not even offer `Test` or `test` as a selectable prefix candidate.

---

## 2. Root Cause Analysis

Direct `librime` probing against `yaime_pinyin26` shows:

| Input | Stock `librime` Top Candidates | Mechanism |
|---|---|---|
| `zhongwentest` | `中文托尔斯泰`, `中国问题`, `中文台`, **`中文`** *(partial `[0..8)`)* | `script_translator` emits prefix candidate `[0..8)` `"中文"`. Selecting `"中文"` advances the active segment to `[8..12)` (`"test"`), where `table_translator@melt_eng` matches `"test"`. |
| `testzhongwen` | `托尔斯泰中文`, `托尔斯泰`, `特使团`, `特殊`, … | `script_translator` parses `test` as super-jianpin (`t'e's't` → 托尔斯泰). `table_translator@melt_eng` queries the **entire** segment `[0..12)` (`"testzhongwen"`), finds no dictionary entry, and emits nothing. |
| `Testzhongwen` / `Test'zhongwen` | `T而是他中文`, `T` | `rime_ice.dict.yaml` contains single-letter `A`–`Z` entries, so `script_translator` splits `T` + super-jianpin `e's't` (`而是他`) + `zhong'wen` (`中文`). `melt_eng` again queries the full 12/13-char string and returns empty. |

Two architectural properties of stock `librime` cause this asymmetry:
1. **`table_translator` (`melt_eng`) is whole-segment only**: With `enable_sentence: false`, `table_translator::Query` only looks up `[segment.start, segment.end)`. Even with `enable_sentence: true`, it only chains words from its own dictionary (`melt_eng`), never handing off a remainder to `script_translator`.
2. **Translators do not compose across dictionaries**: `MergedTranslation` merges independent candidate streams starting at `segment.start`; `librime` does not natively stitch a `melt_eng` prefix with a `script_translator` suffix into a single candidate.

---

## 3. Key Challenges

1. **English vs. Pinyin Prefix Ambiguity**: Many short English words are also high-frequency Mandarin pinyin syllables (`an`, `he`, `man`, `can`, `ban`, `bang`, `fan`, `gang`, `jin`, `pin`, `sun`, `tan`, `wen`, `you`, …). Naively splitting lowercase inputs like `anquan` (`安全`), `hezuo` (`合作`), or `manman` (`慢慢`) would both waste CPU and pollute candidates with bogus results (`an全`, `he作`, `man慢`).
2. **Multi-Syllable Chinese Remainder Translation**: A simple dictionary lookup (`Memory:dict_lookup`) only resolves single-phrase dictionary entries (`zhongwen` → `中文`), failing on multi-word sentences (`Testnihaoshijie` → `Test你好世界`), super-jianpin (`Testwsm` → `Test为什么`), or `v`→`ü` (`testnvren` → `test女人`). Translating the Chinese remainder requires invoking `script_translator` itself.
3. **Capitalization & Brand Preservation**: `Testzhongwen` should preserve `"Test中文"`, `TESTzhongwen` should preserve `"TEST中文"`, while lowercase `iphonezhongwen` should respect dictionary casing (`"iPhone中文"`).
4. **Latency & Allocation Budget**: `yaime_pinyin26` currently averages `0.315 ms/key` (`p95 = 0.572 ms/key`). Any mixed-input translator must exit in `O(1)` on normal pure-Chinese keystrokes and bound prefix scan depth so keystroke latency stays well below the 60 Hz (`16.6 ms`) / 120 Hz (`8.3 ms`) frame budget.
5. **User Dictionary Learning & Ranking**: Synthetic Lua candidates do not automatically record cross-language phrase frequency into `rime_ice.userdb`, and their `quality` must be balanced so English-first mixed inputs surface reliably without displacing pure-Chinese phrases on lowercase inputs.

---

## 4. Candidate Solutions & Trade-off Comparison

### Option A (Recommended & Implemented): Prefix/Suffix-Aware Mixed Lua Translator (`yaime_mixed_en_cn.lua`)
A `lua_translator@*yaime_mixed_en_cn` mounted alongside `script_translator` and `table_translator@melt_eng` in `yaime_pinyin26.schema.yaml`:
- Uses `Memory(env.engine, Schema("yaime_en_qwerty"))` (reusing the existing `melt_eng.table.bin` + `yaime_en_qwerty.prism.bin` with zero extra flash files) for exact English prefix/suffix validation, backed by a bounded memoization cache.
- Uses `Component.Translator(env.engine, env.engine.schema, "translator", "script_translator")` to translate the Chinese pinyin remainder (supporting full phrases, sentences, super-jianpin, `v`→`ü`, and typo auto-correction).
- **Split rules & pollution guards**:
  1. **Explicit separator (`Test'zhongwen`, `YaIME'zhongwen`)**: Splits at `'`. Accepts `melt_eng` words or any capitalized/explicit ASCII token `>= 2` chars before `'` when the suffix translates as full-span Chinese pinyin.
  2. **Capitalized implicit prefix (`Testzhongwen`, `AIzhongwen`)**: Scans English prefixes (`2..12` chars) matching `melt_eng`, followed by lowercase pinyin.
  3. **Lowercase implicit prefix (`testzhongwen`, `iphonezhongwen`)**: Scans English prefixes (`3..12` chars) matching `melt_eng`, **excluding** a curated set of standalone Mandarin pinyin syllables (`an`, `he`, `man`, `can`, `ban`, `bang`, …) so pure-Chinese typing is never polluted.
  4. **Chinese-first 1-tap suffix (`zhongwentest`, `zhongwenAI`)**: Symmetrically detects a valid English suffix (`3..10` chars, or `2+` if uppercase, excluding ambiguous pinyin syllables) and stitches `script_translator(cn_prefix) .. en_suffix` into a 1-tap candidate (`中文test`).
- Emits both **1-tap combined candidates** (`Test中文`, `test中文`, `中文test`) and, for English-first inputs, a **partial prefix candidate** (`Test`, `test`) so users can also pick alternate Chinese candidates in 2 taps.

| Dimension | Assessment |
|---|---|
| **Pros** | 1-tap UX for `Test'zhongwen`, `Testzhongwen`, `testzhongwen`, and `zhongwentest`; zero C++/Kotlin changes; reuses existing `yaime_en_qwerty` prism (`0 B` extra compiled dict); full sentence/jianpin/`v`→`ü` support on the Chinese half; fast negative-skip on pure Chinese. |
| **Cons** | Heuristic split boundary (picks longest valid English prefix); synthetic candidates do not train a joint cross-language userdb; lowercase words that collide with valid pinyin syllables (e.g. `manzhongwen`) still require `'` (`man'zhongwen`) or capitalization (`Manzhongwen`). |
| **Limits** | Supports 1 English + 1 Chinese boundary per segment (not alternating `en + cn + en + cn` in a single unconfirmed segment). Out-of-vocabulary English tokens require explicit `'` (`MyApp'zhongwen`) to trigger. |
| **Effort** | **Small–Medium (~0.5 day)**: 1 Lua file (~190 lines), 1 schema line, Tier 1 TOML cases + benchmark check. |
| **Risks** | Possible edge-case false splits on rare lowercase 3+ letter English words that match a multi-syllable Chinese prefix (e.g. `jinan` vs `jin`+`an` — mitigated by excluding pinyin syllables and assigning lower quality to lowercase implicit splits than explicit/capitalized splits). |

---

### Option B: 2-Tap English Prefix-Only Lua Translator
A minimal `lua_translator` that only emits the partial prefix candidate `[seg.start, seg.start + k)` (`Test` / `test`) without translating the Chinese remainder.
- **Pros**: Tiny (~50 lines of Lua); near-zero latency (no nested `script_translator` call); lets `librime` natively handle any Chinese candidate selection and userdb learning on the second tap.
- **Cons**: Always requires **2 taps** (tap `Test`, then tap `中文`); feels slower than Gboard/Sogou/Baidu on mobile where 1-tap `Test中文` is expected.
- **Limits**: Never produces a 1-tap combined candidate.
- **Effort**: **Tiny (~2 hours)**.
- **Risks**: Low technical risk; UX may feel clunky compared to 1-tap mixed input.

---

### Option C: Native `librime` C++ Multi-Translator Lattice Chaining
Extend `librime`'s C++ `Segmentation` / `ScriptTranslator` / `TableTranslator` graph so `melt_eng` edges and `rime_ice` edges live in a unified DAG solved by Viterbi/A* search.
- **Pros**: True arbitrary `en ↔ cn ↔ en` interleaving in one segment; optimal statistical joint ranking; native userdb integration.
- **Cons**: Requires maintaining a custom fork of `librime` C++ and rebuilding prebuilt static libraries for `arm64-v8a`, `armeabi-v7a`, and `x86_64` (breaking clean lockfile tracking of upstream `fcitx5-prebuilt.lock`).
- **Limits**: High ongoing maintenance burden across upstream `librime` upgrades.
- **Effort**: **Large (2–4 weeks)**.
- **Risks**: High maintenance & native crash surface; disproportionate to current PoC needs.

---

## 5. Verification & Experimentation Plan

1. **Tier 1 Functional Correctness** ([pinyin26.toml](file:///home/genzj/proj/yaime/tests/rime_schema/cases/pinyin26.toml)):
   - `Test'zhongwen` → `Test中文` (and partial `Test`)
   - `Testzhongwen` → `Test中文`
   - `testzhongwen` → `test中文`
   - `iphonezhongwen` → `iPhone中文`
   - `zhongwentest` → `中文test`
   - Non-regression guards: `anquan` → `安全` (`idx=0`), `hezuo` → `合作` (`idx=0`), `manman` → `慢慢` (`idx=0`), `canjia` → `参加` (`idx=0`).
2. **Tier 1 Performance Impact** ([bench_rime_schemas.py](file:///home/genzj/proj/yaime/scripts/bench_rime_schemas.py)):
   - Measure `yaime_pinyin26` latency before vs. after mounting `yaime_mixed_en_cn` across common words, long sentences, super-jianpin, typo-autocorrect, and mixed English.
3. **User Feedback Loop**:
   - Ship Option A in the PoC release APK; if users report edge-case split ambiguities or want alternating multi-hop mixing, we can tune the quality weights/stopword list or revisit Option B / Option C based on real usage.
