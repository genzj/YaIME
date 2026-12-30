# YaIME Version Planning & Roadmap

This document captures YaIME's planned release milestones across Chinese input schemas, layouts, and platform features.

> Scope & timelines are living plans and may adjust based on user feedback, benchmark data, and device testing.

---

## Release Overview

| Version | Status | Headline Focus | Key Capabilities & Tracked Work |
|---|---|---|---|
| **v1.x** | Shipped (Baseline) | Foundation + Baidu Luanxu 17 | Native Canvas keyboard, `librime` + `rime-ice`, Baidu Luanxu 17 Pinyin (6-col Uniform & Split 3+3), English 26-Key QWERTY & 9-Key T9, Numpad, Symbols & Emoji search, Clipboard, 8 Themes, Haptic Studio, 3-Tier Testing & Footprint Guardrails. |
| **v2.0** | **In Development** | **26-Key Chinese Full Pinyin (`26键全拼`)** | `yaime_pinyin26` schema (super-jianpin, `v`→`ü`, typo auto-correction, `pin_cand`, mixed English-Chinese via Option A `yaime_mixed_en_cn.lua`), Luanxu-aligned `Pinyin26Layout`, dynamic `⇧`/`分词`, persistent English CAPS dictionary mode, 4-step Quick Setup Wizard, host C++17 RIME benchmark. Tracked in [#23](https://github.com/genzj/YaIME/issues/23), [#64](https://github.com/genzj/YaIME/issues/64), [#65](https://github.com/genzj/YaIME/issues/65). |
| **v2.1** | Planned | **9-Key T9 Chinese Full Pinyin (`9键全拼 / T9`)** | `ChineseLayoutMode.FULL_PINYIN_T9`, 9-key Pinyin layout with left syllable disambiguation strip, mixed jianpin + full-pinyin segmentation (e.g. `92464` → `我爱你` / `在你` / `外你`) referencing upstream `rime-ice` T9 schema & `lua/t9_preedit.lua`. Tracked in [#23](https://github.com/genzj/YaIME/issues/23). |
| **v3.0** | Planned | **Double Pinyin (`双拼`) Multi-Variant Suite** | Native 26-key Double Pinyin (`双拼`) support with selectable mapping schemes (Microsoft 微软双拼, Ziguang 紫光双拼, Ziranma 自然码, Xiaohe 小鹤双拼, ABC 智能ABC, Sogou 搜狗双拼, etc.) backed by upstream `rime-ice` `double_pinyin_*.schema.yaml` overlays and optional keycap finals hints. |

---

## Milestone Details

### v2.0 — 26-Key Chinese Full Pinyin *(In Development)*
- **Design Docs**:
  - [26-Key Chinese Full Pinyin Design Note](design/pinyin26-full-pinyin.md)
  - [Mixed English-First & Chinese Composing Design Doc](design/mixed-english-chinese-pinyin26.md)
- **Delivered in PoC**:
  - `yaime_pinyin26.schema.yaml` + `lua/yaime_mixed_en_cn.lua` (1-tap `Test'zhongwen` / `Testzhongwen` / `testzhongwen` / `zhongwentest`).
  - `Pinyin26Layout` (lowercase `q–m`, single centered top hints with 100% Luanxu-17 symbol & `CommitPair` parity, 6-key Chinese Row 4, dynamic `⇧` ↔ `分词`, persistent ALL-UPPERCASE English dictionary mode under `⇪`).
  - `ChineseLayoutMode` (`FULL_PINYIN_26` default fallback, `LUANXU_17`) + 4-step Material 3 `SetupWizardActivity`.
  - Host C++17 Meson/Ninja RIME benchmark (`yaime_rime_bench` + `scripts/bench_rime_schemas.py`).
- **Remaining before v2.0 Release**:
  - Full AVD E2E expansion & legacy Luanxu-17 E2E suite refactoring ([#64](https://github.com/genzj/YaIME/issues/64)).
  - Configurable Super-Jianpin (`超级简拼`) toggle in Settings to reclaim RSS and latency when disabled ([#65](https://github.com/genzj/YaIME/issues/65)).
  - Physical-device PoC sign-off and release footprint baseline update (`scripts/release/footprint-baseline.json`).

---

### v2.1 — 9-Key T9 Chinese Full Pinyin *(Planned)*
- **Scope** (Phase 2 of [#23](https://github.com/genzj/YaIME/issues/23)):
  - Add `ChineseLayoutMode.FULL_PINYIN_T9` and `yaime_pinyin_t9.schema.yaml` (explicit `translator/prism: yaime_pinyin_t9`, referencing upstream `rime-ice` T9 algebra and `lua/t9_preedit.lua`).
  - Build native 9-key Pinyin layout (`2–9` letter groups, left vertical syllable-candidate / punctuation strip, `分词` / `重输` ergonomics matching mainstream Android 9-key Pinyin keyboards).
  - Support mixed jianpin + full-pinyin segmentation (e.g. `92464` → `w'ai'ni` 我爱你 / `zai'ni` 在你 / `wai'ni` 外你) and interactive leading-syllable disambiguation.
  - Benchmark `yaime_pinyin_t9` against `yaime_luanxu17` and `yaime_pinyin26` via `scripts/bench_rime_schemas.py`.
  - Add Tier 1 TOML cases (`tests/rime_schema/cases/pinyin_t9.toml`), JVM layout/policy tests, and AVD E2E scenarios.

---

### v3.0 — Double Pinyin (`双拼`) Multi-Variant Suite *(Planned)*
- **Scope**:
  - Support mainstream Double Pinyin (`双拼`) schemes as clean `rime-data/yaime-overlay/` schemas referencing upstream `rime-ice` dictionaries (never modifying `rime-data/upstream-rime-ice/`):
    - **Microsoft (`微软双拼`, `double_pinyin_mspy`)**
    - **Ziguang (`紫光双拼`, `double_pinyin_ziguang`)**
    - **Ziranma / Natural (`自然码`, `double_pinyin`)**
    - Additional variants as demand dictates (e.g. **Xiaohe `小鹤双拼`**, **Sogou `搜狗双拼`**, **ABC `智能ABC`**).
  - Reuse the `Pinyin26Layout` 26-key chassis with **optional per-scheme keycap finals hints** (similar to Luanxu 17's toggleable finals hints so learners can display each scheme's key-to-final mapping and hide it once memorized).
  - Add scheme-aware `RealPinyinFormatter` decoding (reusing Luanxu 17's 2-key real-pinyin preedit pattern where appropriate so raw double-pinyin key codes never leak into the composing bar).
  - Keep APK and post-deploy flash footprint disciplined (compile/deploy only active or lightweight prisms so shipping multiple double-pinyin variants stays well within release footprint guardrails).

---

## Cross-Version Backlog

- **Fuzzy Pinyin (`模糊音`)**: Configurable fuzzy initial/final pairs (`z/zh`, `c/ch`, `s/sh`, `n/l`, `f/h`, `r/l`, `en/eng`, `in/ing`, `an/ang`) across Full Pinyin and Double Pinyin schemas.
- **Full Settings & Wizard Localization (i18n)**: Migrate `values/strings_settings_todo.xml` and hardcoded Chinese labels into full English default + `values-zh/` string resources.
- **Mixed English-Chinese Tuning**: Iterate on `yaime_mixed_en_cn.lua` ranking/stopwords (or evaluate alternative approaches in [mixed-english-chinese-pinyin26.md](design/mixed-english-chinese-pinyin26.md)) based on v2.0 user feedback.
