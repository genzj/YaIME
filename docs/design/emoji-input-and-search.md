# Design Decision Record: Emoji Input & Bilingual Search

- **Status**: Implemented
- **Scope**: Shared `符` (Symbol/Emoji) entrance, Emoji picker tab (Top-10 frequent + category filtering), inline Chinese/English Emoji search, and Rime-ICE emoji data integration.

---

## 1. Goals & Requirements

1. **Shared Entrance on Symbol (`符`) Key**:
   - Short tap on `符` opens the Symbol panel on its default `常用` symbol tab (preserving existing behavior).
   - Swipe up, swipe down, or long-press on `符` opens the Symbol panel and switches directly to the **Emoji (`表情`)** tab across every keyboard layout (Luanxu 17 Uniform 6-col, Luanxu 17 Split 3+3, English 26-key QWERTY, English 9-key T9, and 9-key Numpad).
2. **Top-10 Frequently Used Emojis**:
   - Always displayed at the top of the Emoji tab, automatically ranked by user usage frequency and persisted across sessions.
3. **Category Browsing**:
   - Filter emojis cleanly by standard Unicode emoji groups (`全部`, `表情与情感`, `人物与手势`, `动物与自然`, `食物与饮品`, `旅行与地点`, `活动与娱乐`, `日常物品`, `符号标志`, `旗帜`).
4. **Bilingual Search (Chinese & English)**:
   - A pinned `🔍 搜索` button in the Emoji tab opens an inline search experience allowing users to input Chinese or English queries and select from ranked matching emojis.
5. **Rime-ICE Alignment & Native Minimalism**:
   - Reuse upstream `iDvel/rime-ice` emoji mappings without modifying the immutable `rime-data/upstream-rime-ice/` Git submodule and without adding third-party dependencies.

---

## 2. Rime-ICE Exploration & Upstream Alignment

### How Rime-ICE Implements Emoji
- **Master source**: `rime-data/upstream-rime-ice/others/emoji-map.txt` (~1,800 entries) organizes emojis under Unicode category headers (`### Smileys & Emotion`, `### People & Body`, `### Animals & Nature`, `### Food & Drink`, `### Travel & Places`, `### Activities`, `### Objects`, `### Symbols`, `### Flags`, plus dated/uncategorized headers) and English subgroup comments (`# face-smiling`, `# food-fruit`, `# country-flag`, etc.), pairing each emoji with hand-crafted Chinese keywords and ~150 common English keywords (`love`, `kiss`, `angry`, `party`, `OK`, `cool`, etc.).
- **Compiled runtime format**: `others/script/rime/emoji.go` inverts `emoji-map.txt` into `opencc/emoji.txt` (`<keyword>\t<keyword> <emoji1> ...`), which `opencc/emoji.json` combines with `opencc/others.txt` for Rime's `simplifier@emoji` filter.

### Design Decision: Direct Read-Only Bundling of `others/emoji-map.txt`
- **Decision**: Copy `rime-data/upstream-rime-ice/others/emoji-map.txt` read-only into generated APK assets (`assets/emoji/emoji-map.txt`) during Gradle's `prepareRimeAssets` task (`app/build.gradle.kts`), and parse it directly in Kotlin (`EmojiCatalogParser`).
- **Why not parse `opencc/emoji.txt`?** `emoji.txt` is an inverted keyword-to-emoji index that strips category headers, subgroup comments, and canonical emoji ordering. `others/emoji-map.txt` preserves all three in a single ~82 KB file.
- **Why not enable `simplifier@emoji` on `yaime_luanxu17.schema.yaml` by default?** Rime-ICE's `opencc/emoji.json` bundles both `emoji.txt` and `others.txt` (which injects entries like `一月 → Jan. January` and radical glyphs into normal Pinyin candidates), altering normal typing candidate positions. Keeping `yaime_luanxu17` focused on clean Pinyin while feeding live RIME candidates into `EmojiSearchEngine` during Emoji Search gives the best of both worlds.
- **Invariant preserved**: `rime-data/upstream-rime-ice/` remains completely untouched; running `./scripts/update_rime_ice.sh` automatically updates the bundled emoji catalog on the next build.

---

## 3. Architecture & UI Design

### 3.1 Shared Symbol/Emoji Key Gesture Contract
- Added `KeyAction.OpenEmoji` alongside `KeyAction.OpenSymbols` in `keyboard/model/KeySpec.kt`.
- Every layout's `符` key sets:
  - `primaryAction = KeyAction.OpenSymbols`
  - `flickUpLabel = "😀"`
  - `flickUpAction = KeyAction.OpenEmoji`
  - `flickDownAction = KeyAction.OpenEmoji` (no duplicate bottom label on the key face; `KeyPopupOverlayView` falls back to `flickUpLabel` when `flickDownAction == flickUpAction` so both up and down flick bubbles display `😀`)
  - `longPressAction = KeyAction.OpenEmoji` (fires directly on timeout via `KeyGestureDetector` and suppresses tap on release)

### 3.2 Unified `SymbolPanelView` (Symbol + Emoji Tabs)
- **Top tab bar (38 dp)**: `常用 | 表情 | 中文 | 英文 | 数学 | 括号 | 特殊`. Keeping `常用` at index 0 preserves existing Symbol panel UX and tests, while placing `表情` at index 1 keeps it immediately visible without scrolling.
- **Emoji feed (`RecyclerView` with 7-column `GridLayoutManager` & `SpanSizeLookup`)**:
  - **Item 0 (full span)**: Compact `常用` card rendering **10 evenly weighted emoji slots** across a single row so all 10 most frequently used emojis are visible immediately without horizontal scrolling.
  - **Item 1 (full span)**: Active category title + count (e.g., `动物与自然 (153)`).
  - **Items 2+ (span 1)**: 7-column rounded emoji tiles. Because the Top-10 card scrolls with the feed, users see ~2 full rows of the category grid immediately at default 268 dp height and get the full viewport when scrolling.
- **Bottom emoji tools bar (34 dp, separated by a 1 dp divider)**:
  - Left (pinned): `🔍 搜索` pill button.
  - Right (`HorizontalScrollView` with horizontal fading edge): category filter pills (`全部`, `😀`, `👋`, `🐶`, `🍔`, `✈️`, `⚽`, `💡`, `🔣`, `🏳️`).
- **Bottom control bar (44 dp)**: `返回 | 单次输入 / 已锁定 | ⌫`, shared consistently across Symbol and Emoji tabs.

### 3.3 Inline Emoji Search Mode (`EmojiSearchBarView` + `YaImeService`)
- **Constraint on Android `InputMethodService`**: An IME cannot host a focusable `EditText` inside its own window and route its own soft keyboard input into it without losing or corrupting the host application's `InputConnection`.
- **Solution — Inline IME Search Bar**:
  - Clicking `🔍 搜索` sets `isEmojiSearchActive = true`, shows `EmojiSearchBarView` (40 dp query bar with `←`, search pill + cursor indicator, `✕` clear button + 48 dp horizontal emoji result strip) directly above `CandidateBarView`, switches back to the active keyboard (`Luanxu 17`, `English 26`, or `T9`), and labels the Enter key `搜索` and toolbar badge `搜表情`.
  - **Zero host leakage**: While `isEmojiSearchActive == true`, all `RimeKey`, `Space`, `Enter`, `Backspace`, `CommitText`, `CommitPair`, and candidate-selection actions operate strictly on YaIME's internal `emojiSearchQuery` and RIME session—never calling `currentInputConnection.commitText()` or `setComposingText()` for search text.
  - **Seamless language switching**: Tapping `中/En` or long-pressing `Space` toggles between Chinese (Luanxu 17) and English (QWERTY 26 / T9) inside search mode without closing the search bar.
  - **Live RIME candidate integration**: Even before pressing Space, `YaImeService.refreshEmojiSearchBar()` feeds active RIME candidates into `EmojiSearchEngine`:
    - In Luanxu 17 / T9: passes top filtered candidates, filtering out 1-char partial prefix fallbacks (e.g. `"中"` → `中指 🖕`) whenever candidate #0 has length ≥ 2 (e.g. `"中国"`).
    - In English QWERTY: passes `rawInput` plus `melt_eng` completions (so typing `coff` also surfaces `coffee` → `☕`).
  - **Selecting a search result**: Commits the emoji directly to `currentInputConnection`, updates Top-10 frequency immediately, and clears any in-progress RIME composition while keeping the search bar open for consecutive inserts (until tapping `←`, `符`, or closing the IME).
  - **`restartInput` resilience**: `onStartInputView(info, restarting)` only exits search mode when `restarting == false` (switching fields/apps); `restarting == true` (same editor restarting input on text update) preserves the active search session, while `onFinishInputView` always cleans up search state.

---

## 4. Detailed Implementation & Design Q&A

### Q1: How is the default frequently used list generated? Is it hardcoded?
- **Initial fallback defaults are hardcoded** in `EmojiFrequencyTracker.DEFAULT_FREQUENT_EMOJIS` (`keyboard/emoji/EmojiFrequencyStore.kt`):
  `😂`, `❤️`, `👍`, `😊`, `😭`, `🙏`, `🔥`, `🎉`, `😍`, `🤔`
- **Dynamic ranking & persistence**:
  - Every emoji selection (from the Top-10 row, category grid, or Emoji Search results) calls `EmojiFrequencyStore.recordUsage(emoji)`, incrementing `count` and stamping a monotonic sequence counter `lastUsedSeq`, persisted compactly in `SharedPreferences` (`yaime_emoji_freq`).
  - `getTopEmojis()` sorts all used emojis by **`count` descending**, breaking ties by **`lastUsedSeq` descending** (most recently used first).
  - The hardcoded default list only **pads remaining slots up to 10** (deduplicated) when fewer than 10 distinct emojis have been used.

### Q2: How do searching and matching work?
1. **Startup Indexing (`EmojiCatalogParser` + `EmojiRepository`)**:
   - Loaded asynchronously on `Dispatchers.IO` during `YaImeService.onCreate()`.
   - Non-emoji currency symbols (`### 金钱符号`) and bare Fitzpatrick skin-tone/hair modifiers (`### Component`) are excluded.
   - Keycap `#️⃣` (`#️⃣ 井号 井号键`) is explicitly preserved rather than skipped as a `#` comment, and duplicate entries (e.g. `🕴`) are merged.
   - Canonical ordering places standard Unicode sections ahead of dated/uncategorized additions so categories always open with familiar emojis (`😀 😃 😄`, `🐵 🐒 🦍`, `🍇 🍈 🍉`).
   - `EmojiRepository` filters entries via `Paint.hasGlyph(emoji)` (with VS-16 stripped fallback) so glyphs unsupported by the device's system `NotoColorEmoji` font (such as Unicode 17.0 code points on Android 15) never appear as missing-glyph tofu boxes.
2. **Ranked Scoring (`EmojiSearchEngine`, ~1–2 ms in-memory over ~1,760 entries, top 60 returned)**:
   - **Chinese terms**:
     - Exact Rime-ICE keyword match: `1000`
     - Prefix match: `~650` (shorter keywords favored)
     - Substring match: `~360`
     - Query contains keyword (≥ 2 chars, e.g. `"生日快乐"` matches `"生日"`): `240`
   - **English terms (case-insensitive)**:
     - Direct match on Rime-ICE built-in English keywords: `980` (exact) / `~600` (prefix ≥ 2 chars)
     - Curated synonym bridge (`ENGLISH_SYNONYM_MAP`, ~150 everyday terms like `coffee → 咖啡`, `car → 汽车`, `happy → 开心`, `sad → 难过`, `smile → 笑脸/smiling`): `940` (exact) / `680` (prefix ≥ 3 chars)
     - **Word-boundary only** matching on `englishTokens` (Unicode names, ISO country names, subgroup tags): `760` (exact word) / `~440` (word prefix ≥ 2 chars). Arbitrary mid-word substrings are disallowed to prevent false positives such as `rain` → `brain` (`🧠`) or `cat` → `indicator` flags.
   - **Live RIME candidates**: scored with slight rank decay (`-35 * rank`) so top candidates outrank lower ones.
   - **Tie-breakers**: gentle user-frequency bonus (`+min(count * 6, 60)`), then canonical `orderIndex` ascending.

### Q3: Where do official Unicode character names and ISO 3166-1 country names come from, how are they stored, and how are they updated?
- **Sources & Storage**:
  - **Neither dataset is stored as a static file in the repository.** Both are queried dynamically at runtime from Android's platform ICU/Unicode database:
    - Official Unicode character names: `java.lang.Character.getName(cp)` (`EmojiCatalogParser.buildEnglishTokens()`).
    - ISO 3166-1 country names: Regional-indicator pairs (e.g. `🇨🇳` → `"CN"`) are decoded and passed to `java.util.Locale("", iso).getDisplayCountry(Locale.ENGLISH)`.
  - **What is stored in the repository**:
    1. `rime-data/upstream-rime-ice/others/emoji-map.txt` (via pinned Git submodule, copied to `assets/emoji/emoji-map.txt` at build time).
    2. Three small Kotlin maps:
       - `ISO_EXTRA_ALIASES` (`EmojiCatalogParser.kt`) — short country aliases (`usa`, `uk`, `cn`, `prc`, etc.).
       - `RECENT_OR_UNCAT_OVERRIDES` (`EmojiCatalogParser.kt`) — category overrides for emojis placed under Rime-ICE's dated (`2023`/`2024`/`2025`) or `未分类` headers.
       - `ENGLISH_SYNONYM_MAP` (`EmojiSearchEngine.kt`) — everyday conversational English synonyms whose literal Unicode names differ (e.g. `HOT BEVERAGE` for `☕`, `AUTOMOBILE` for `🚗`).
- **Update Workflow**:
  - **Rime-ICE emoji / Chinese keyword updates**: Run `./scripts/update_rime_ice.sh` and rebuild. Emojis under standard Unicode headers categorize automatically; emojis under temporary dated headers auto-classify flags as `FLAGS` and default others to `OBJECTS` unless mapped in `RECENT_OR_UNCAT_OVERRIDES`.
  - **Unicode & ISO 3166-1 name updates**: Delivered automatically by Android OS and Google Play System (Mainline ART/ICU) updates on the user's device.
  - **Trade-off on older Android versions**: On older Android releases (e.g. API 26–32) with older ICU tables, `Character.getName(cp)` returns `null` for newer Unicode code points—and even for supported code points, formal Unicode names lack rich conversational CLDR annotations. Currently, `Paint.hasGlyph()` hides unrenderable newer emojis on those devices and `ENGLISH_SYNONYM_MAP` covers common conversational queries, but English search coverage on older Android platforms can still be narrower than on API 34–35.

---

## 5. Verification Summary

- **Tier 1 (Host RIME schemas)**: `python3 scripts/verify_rime_schemas.py` — runs the Meson/Ninja C++17 verifier against data-driven TOML suites in `tests/rime_schema/cases/` to verify schema deployment and candidate/comment integrity.
- **Tier 2 (JVM unit tests & builds)**:
  - `EmojiFeatureTest`: parses the real `rime-data/upstream-rime-ice/others/emoji-map.txt`, verifies >1,700 deduplicated entries, category coverage, `#️⃣` preservation, Chinese & English search accuracy, word-boundary noise exclusion, live RIME candidate search, and Top-10 frequency ranking/serialization.
  - `LayoutIntegrityTest`: verifies all 5 layouts wire `OpenSymbols` + `OpenEmoji` (flick up/down/long-press) on `符`.
  - `KeyGestureDetectorTest`: verifies tap vs flick-up vs flick-down vs direct long-press suppression on the shared `符` key.
  - Release compilation check: `./gradlew testDebugUnitTest assembleDebug compileReleaseKotlin`.
- **Tier 3 (AVD E2E + visual loopback)**:
  - `tests/e2e/run_e2e.py --scenario emoji_input` (and full `--scenario all` 15/15 pass) verifies flick-up/down/long-press entrances, category switching, Top-10 promotion, Chinese & English inline search with zero host leakage, back navigation, and Light/Dark visual rendering.

---

## 6. Backlog

### [B-1] Bundle Unicode CLDR English Annotations as a Fallback for Older Android Platforms
- **Problem / Motivation**:
  - On older Android versions (`minSdk 26` through ~API 32), `java.lang.Character.getName(cp)` relies on the device's older platform ICU tables and may return `null` or outdated names for newer Unicode emojis, and formal Unicode character names (e.g. `HOT BEVERAGE`, `AUTOMOBILE`, `GRINNING FACE WITH SMILING EYES`) miss many everyday English search keywords.
- **Proposed Approach**:
  1. Add a reproducible build/update script (e.g. `scripts/update_cldr_emoji_en.py`) that fetches a pinned Unicode CLDR release's `common/annotations/en.xml` (and `annotationsDerived/en.xml`), intersects it strictly with the emojis present in `rime-data/upstream-rime-ice/others/emoji-map.txt`, and outputs a compact tab-separated file (e.g. `app/src/main/assets/emoji/cldr-en-fallback.tsv`, ~60–90 KB uncompressed / ~20 KB in APK zip).
  2. Record the pinned CLDR version and license attribution in `THIRD_PARTY_LICENSES.md` (Unicode License v3).
  3. In `EmojiCatalogParser`:
     - Load `cldr-en-fallback.tsv` (if present) and merge its short names + keywords into each `EmojiEntry.englishTokens` as a fallback/enrichment alongside `Character.getName(cp)` and `Locale.getDisplayCountry()`.
     - Keep `Character.getName(cp)` + `Locale` active so any brand-new emoji added by Rime-ICE before the next CLDR refresh still gets English search coverage automatically on modern Android OS versions.
     - Trim redundant entries from `ENGLISH_SYNONYM_MAP` once covered by CLDR annotations, keeping only slang/abbreviations not present in CLDR (e.g. `lol`, `lmao`, `omg`, `bday`).
- **Acceptance Criteria**:
  - Consistent English search results across API 26–35 even when `Character.getName(cp)` returns `null` (verified via JVM unit tests simulating missing `Character.getName` responses).
  - APK size impact stays under ~30 KB compressed and startup parse time stays under 25 ms on `Dispatchers.IO`.
