# Design Note: 26-Key Chinese Full Pinyin (`26键全拼`, Issue #23 Phase 1)

- **Status**: PoC Implemented & Verified (awaiting full E2E suite expansion & Phase 2 T9 Pinyin)
- **Scope**: 26-Key Chinese Full Pinyin RIME schema, native layout, persistent English CAPS mode, 4-step Quick Setup Wizard, host C++17 RIME benchmark, and mixed English-Chinese Option A translator
- **Related**:
  - [GitHub Issue #23](https://github.com/genzj/YaIME/issues/23) (Full Pinyin: 26-Key & 9-Key)
  - [Mixed English-First & Chinese Composing Design Doc](mixed-english-chinese-pinyin26.md)

---

## 1. Development Process & Key Decisions

1. **Reference Alignment (Yuyan Pinyin vs. Gboard Pinyin vs. YaIME Conventions)**:
   - Evaluated both Yuyan Pinyin (`语燕输入法`) and Gboard Pinyin alongside YaIME's existing `EnglishLayouts.buildQwerty26` and `Luanxu17Layouts`.
   - Adopted **lowercase `q–m` keycaps** with a **single clean top-centered symbol hint** per key (`showFlickDownHint = false`) and full **4-way 2D cross popups** (with `"EN"` badges on half-width ASCII symbols).
   - Aligned the 26-key symbol inventory **strictly with `Luanxu17Layouts`'s proven fixed symbol & `CommitPair` set** (`（）`, `《》`, `“”`, `‘’`, `「」`, `？`, `！`, `：`, `；`, `、`, `……`, `——`, `～`, arithmetic operators, currency, and ASCII symbols) instead of Yuyan's unpaired customizable quotes/brackets.
   - Standardized on YaIME's **6-key Chinese Row 4 bottom bar** (`[123] [符] [，(top hint 。)] [空格 (拼音)] [中/En] [换行]`).
2. **Simplified Shift & Persistent English CAPS Lock**:
   - Shift (`⇧`) and Caps Lock (`⇪`) can **only be toggled before Chinese composing**; during active Chinese composing, Row 3 bottom-left automatically becomes **`分词` (`'`)** (with layout refreshes guarded by `AutoCapsRefreshGuard` so hold-to-repeat Backspace never cancels at the composing → idle boundary).
   - Turning on **`CAPS_LOCK` (`⇪`)** switches RIME to `RimeSchema.ENGLISH_QWERTY` (`melt_eng`) with **ALL-UPPERCASE** candidate labels, inline previews, and commits (`EN 大写` toolbar badge, `EN` spacebar label, active Caps Lock LED). Committing English candidates keeps `CAPS_LOCK` active until the user explicitly turns `⇪` off.
3. **4-Step Quick Setup Wizard & Physical-Device PoC Refinement**:
   - Built `SetupWizardActivity` + pure-Kotlin `SetupWizardController` guiding fresh installs through **Layout → Theme (live `KeyboardView` preview) → Enable/Select YaIME → Ready/Try**, with `ChineseLayoutMode.FULL_PINYIN_26` as the automatic fallback if setup is skipped.
   - Refined after physical-device PoC review (`CPH2583`): removed the card box/pill around the step header in favor of a lightweight borderless Material 3 header (`11.5sp` step label, `16sp` `sans-serif-medium` title, `13sp` muted subtitle), made **完成** the primary filled bottom button on Step 4, and moved **更多设置 ›** into the page body as a borderless accent link.
4. **Mixed English-First & Chinese Composing (Option A)**:
   - Identified why stock `librime` failed on `Test'zhongwen`, `Testzhongwen`, and `testzhongwen` (whole-segment `table_translator@melt_eng` + no cross-translator chaining), documented Options A/B/C in [mixed-english-chinese-pinyin26.md](mixed-english-chinese-pinyin26.md), and implemented Option A (`lua_translator@*yaime_mixed_en_cn`) with pure-Chinese syllable guards and exact-English early-exit guards.
5. **Data-Driven Performance Benchmarking & Footprint Optimization**:
   - Built a standalone Meson + Ninja C++17 host benchmark (`yaime_rime_bench` + `scripts/bench_rime_schemas.py`) comparing `yaime_luanxu17` against 4 progressive `yaime_pinyin26` feature profiles.
   - Avoided flash bloat by setting `melt_eng/prism: yaime_en_qwerty` (reusing the compiled English QWERTY prism for `0 B` extra English prism cost), excluding 7 unused double-pinyin `en_dicts/cn_en_*.txt` files in `prepareRimeAssets`, and preserving `shared/en_dicts/cn_en.txt` (`stabledb`) across post-deploy `.dict.yaml` pruning.

---

## 2. Technical Architecture & File Map

| Layer | Files | Responsibility |
|---|---|---|
| **RIME Overlay** | `rime-data/yaime-overlay/yaime_pinyin26.schema.yaml`, `default.custom.yaml`, `lua/yaime_mixed_en_cn.lua` | 26-key Full Pinyin schema (`prism: yaime_pinyin26`), super-jianpin, `v`↔`ü`/`u`, upstream typo auto-correction, `pin_cand_filter`, `long_word_filter`, `melt_eng` (`prism: yaime_en_qwerty`), `cn_en`, `autocap_filter`, `reduce_english_filter`, and Option A mixed English-Chinese translator. |
| **Asset & Pruning** | `app/build.gradle.kts`, `RimeAssetManager.kt`, `scripts/verify_rime_schemas.py`, `scripts/release/check_footprint.py` | Excludes unused `en_dicts/cn_en_*.txt`, requires `yaime_pinyin26.{schema.yaml,prism.bin}` before pruning, preserves `en_dicts/cn_en.txt`. |
| **Engine & Policies** | `RimeModels.kt`, `RimeEngine.kt`, `RealPinyinFormatter.kt`, `PinyinCandidateFilter.kt`, `CandidateBarView.kt`, `InlineComposingPreviewPolicy.kt` | `RimeSchema.FULL_PINYIN_26` (`isChinese`), `formatFullPinyin26Parts` (confirmed prefix + `ü`/`'` preedit), Backspace highlight reset, inline candidate preview, and `isChineseCapsEnglish` uppercase policy. |
| **Layouts & Prefs** | `KeySpec.kt`, `ImePreferences.kt`, `Pinyin26Layout.kt`, `Luanxu17Layouts.kt`, `YaImeService.kt` | `InputMode.CHINESE` + `ChineseLayoutMode` (`FULL_PINYIN_26` default, `LUANXU_17`), `setupWizardCompleted`, Luanxu-aligned `Pinyin26Layout`, dynamic `⇧`/`分词`, and persistent English CAPS mode routing. |
| **Settings & Wizard** | `SetupWizardController.kt`, `SetupWizardActivity.kt`, `SettingsActivity.kt`, `ChineseSettingsActivity.kt`, `SettingsSummaryFormatter.kt`, `ThemeSettingsActivity.kt` | 4-step Material 3 Quick Setup Wizard, Chinese layout switcher (scoping Luanxu grid/finals options to `LUANXU_17`), live summaries, and Theme Studio Pinyin 26 preview. |
| **Verification & Bench** | `tests/rime_schema/{meson.build,src/bench_main.cpp,cases/pinyin26.toml}`, `scripts/bench_rime_schemas.py`, `tests/e2e/suites/test_pinyin26.py`, JVM & Python unit tests | 97 Tier 1 RIME cases (pre- & post-prune + ASan/UBSan), 5-profile host benchmark, JVM/Python Tier 2 tests, and `pinyin26_poc_smoke` AVD E2E smoke check. |

---

## 3. Performance & Footprint Comparison (`yaime_pinyin26` vs. `yaime_luanxu17`)

Measured on host (`x86_64`) via `python3 scripts/bench_rime_schemas.py` (`yaime_rime_bench`, 3 warmup + 15 measured iterations, 20-candidate page materialization per keystroke):

| Profile | Prism Size | Deploy Time | Host RSS (MiB) | Common+Long Mean (µs/key) | Overall Mean (µs/key) | Overall p50 / p95 / max (µs/key) | Relative vs. Luanxu 17 |
|---|---:|---:|---:|---:|---:|---:|---:|
| **Baseline: Luanxu 17 (`yaime_luanxu17`)** | **11.9 KiB** | **1502 ms** | **29.5** | **131.7** | **131.7** | **135.6 / 185.6 / 2039.1** | **1.00x** |
| Pinyin26 [1] Core + `v`→`ü` + `pin_cand` | 16.2 KiB | 1483 ms | 28.9 | 162.6 | 162.6 | 161.7 / 240.9 / 2468.0 | 1.23x |
| Pinyin26 [2] + Super-Jianpin | 23.7 KiB | 1490 ms | 40.7 | 267.2 | 295.3 | 198.1 / 880.8 / 9359.8 | 2.24x |
| Pinyin26 [3] + Typo Auto-Correction | 39.1 KiB | 1522 ms | 47.1 | 222.7 | 246.8 | 172.7 / 532.4 / 5237.6 | 1.87x |
| **Pinyin26 [4] Full (+ Mixed English & Option A)** | **39.1 KiB** | **1727 ms** | **49.2** | **313.9** | **493.1** | **270.1 / 1723.8 / 5586.9** | **3.74x** *(2.38x on pure Chinese)* |

### Per-Category Mean / p95 Keystroke Latency (µs/key)

| Profile | Common Words | Long Sentences | Super-Jianpin | Typo-Autocorrect | Mixed English |
|---|---:|---:|---:|---:|---:|
| Baseline: Luanxu 17 (`yaime_luanxu17`) | 136.4 / 192.9 | 127.0 / 181.1 | — | — | — |
| Pinyin26 [1] Core + `v`→`ü` + `pin_cand` | 154.2 / 250.6 | 170.6 / 236.1 | — | — | — |
| Pinyin26 [2] + Super-Jianpin | 184.7 / 352.2 | 345.9 / 1009.8 | 438.8 / 1053.7 | — | — |
| Pinyin26 [3] + Typo Auto-Correction | 169.1 / 264.4 | 273.7 / 842.8 | 421.4 / 1014.5 | 198.7 / 305.4 | — |
| **Pinyin26 [4] Full (+ Mixed English & Option A)** | **263.7 / 460.9** | **361.7 / 991.0** | **469.3 / 1055.6** | **269.0 / 339.4** | **748.4 / 2284.5** |

### Release APK & Flash Footprint Impact
- **Universal Release APK**: `26.93 MiB` → `26.96 MiB` (**`+0.02 MiB` / `+26 KiB`**, well under the `5.00 MiB` build gate).
- **Deterministic Post-Deploy Flash**: `60.05 MiB` → `60.14 MiB` (**`+0.09 MiB` / `+96 KiB`**, well under the `10.00 MiB` flash gate; `yaime_pinyin26.prism.bin` is only `39.1 KiB`).

---

## 4. Out-of-Scope & Future Backlog Tasks

1. **Issue #23 Phase 2 — 9-Key T9 Chinese Full Pinyin (`FULL_PINYIN_T9`)**:
   - Add `ChineseLayoutMode.FULL_PINYIN_T9` (`yaime_pinyin_t9.schema.yaml`, referencing upstream `rime-ice` T9 algebra & `lua/t9_preedit.lua`), 9-key Chinese layout with left syllable disambiguation strip, and mixed jianpin + full-pinyin segmentation (`92464` → `我爱你` / `在你` / `外你`).
2. **E2E Suite Refactoring & Expansion** (tracked in [Issue #64](https://github.com/genzj/YaIME/issues/64)):
   - Rename/reorganize legacy Luanxu-17-specific E2E suites and scenarios (currently anchored by `"chinese_mode": "LUANXU_17"` in `tests/e2e/src/yaime_e2e/helpers/session.py`).
   - Expand `tests/e2e/suites/test_pinyin26.py` from PoC smoke (`pinyin26_poc_smoke`) to full regression coverage (2D cross popups, Light/Dark themes, `ChineseSettingsActivity` live switching, fresh-install fallback, mixed English-first UI flows, and full 4-step Setup Wizard traversal) and run `uv run yaime-e2e --scenario all` before merging PR.
3. **Fuzzy Pinyin (`模糊音`) Support**:
   - Configurable fuzzy pinyin toggles (`z/zh`, `c/ch`, `s/sh`, `n/l`, `f/h`, `r/l`, `en/eng`, `in/ing`, `an/ang`) in `ChineseSettingsActivity` and dynamic RIME schema/patch generation.
4. **Mixed English-Chinese Follow-ups (Post User Feedback)**:
   - Tune `yaime_mixed_en_cn.lua` ranking weights or syllable exclusion list based on real-world feedback; optionally investigate Option B (2-tap prefix only) or cross-language userdb learning if users frequently type multi-hop `en + cn + en` strings.
5. **Optional Performance / Feature Toggles** (Super-Jianpin toggle tracked in [Issue #65](https://github.com/genzj/YaIME/issues/65)):
   - If low-end devices ever report jank from Super-Jianpin (`+11–18 MiB` RSS) or mixed English (`+~0.15 ms/key`), expose optional toggles in `ChineseSettingsActivity` or profile presets.
6. **Settings & Wizard Full i18n**:
   - Translate strings in `values/strings_settings_todo.xml` and hardcoded Chinese labels in `SetupWizardActivity` / `ChineseSettingsActivity` / `SettingsSummaryFormatter` into English default resources + `values-zh/`.
7. **Release Footprint Baseline Update**:
   - Update `scripts/release/footprint-baseline.json` when cutting the release that ships 26-Key Full Pinyin (once Phase 1 is merged and final release AAB/APKs are measured).
