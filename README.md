# YaIME (Yet Another IME)

A modern, native Android Chinese **Baidu Luanxu 17 Pinyin (百度乱序17拼音)** input method application powered by **RIME (`librime` + `librime-lua`)** and the **Rime-ICE (`iDvel/rime-ice`)** word library.

## Features (v1)

- **Baidu Luanxu 17 Pinyin (`yaime_luanxu17`)**
  - Two selectable grid styles in Settings: **6-Column Uniform Grid** and **Split 3+3 Grid with Center Punctuation Column**.
  - Dual-layer real pinyin hints: toggleable finals hints on keys (e.g. `a ia ua`) and decoded real pinyin in the composing bar (`zhong guo`, `h/p`, `q/~`).
- **English Input**
  - **26-Key QWERTY** (`yaime_en_qwerty`) or **9-Key T9 Predictive** (`yaime_en_t9`), configurable in Settings.
  - Direct-commit bypass for password, URI, and email fields.
- **9-Key Numpad (`123`) & More Punctuation Panel (`符`)**
  - Categorized punctuation/symbol sets (`常用`, `中文`, `英文`, `数学`, `括号`, `特殊`) with smart paired-bracket cursor placement.
- **Gestures & Haptics**
  - Click/tap to input, slide up/down for quick numbers & punctuation, long-press + slide & release for additional letters/symbols, multi-touch rollover, and natural Android `VibrationEffect` haptic feedback.
- **Live Drag-and-Drop Keyboard Height**
  - Adjust portrait/landscape height live with magnetic default detent and a one-tap **Reset** button (both in Settings Preview and inline from the IME toolbar).

## Architecture & Updating Rime-ICE

Upstream `iDvel/rime-ice` is kept strictly separate from YaIME's own schemas so upstream dictionary updates never cause merge conflicts:

- `rime-data/upstream-rime-ice/` — Immutable upstream `iDvel/rime-ice` checkout (gitignored; pinned SHA in `rime-data/rime-ice.lock`).
- `rime-data/yaime-overlay/` — YaIME's own schema overlays (`default.custom.yaml`, `yaime_luanxu17.schema.yaml`, `yaime_en_t9.schema.yaml`, `yaime_en_qwerty.schema.yaml`).
- `third_party/fcitx5-prebuilt/` — Prebuilt Android static `librime` + `librime-lua` + dependencies fetched via `./scripts/fetch_librime_prebuilt.sh`.

### Updating the Rime-ICE Word Library

```bash
./scripts/update_rime_ice.sh   # Pulls latest iDvel/rime-ice, updates rime-ice.lock, validates schemas
./gradlew assembleDebug        # Rebuilds APK with updated dictionaries
```

### Building & Testing

```bash
./scripts/fetch_librime_prebuilt.sh   # First-time native prebuilt fetch
./scripts/update_rime_ice.sh          # First-time rime-ice fetch & host validation
./gradlew testDebugUnitTest           # Run JVM unit tests
./gradlew assembleDebug               # Build app/build/outputs/apk/debug/app-debug.apk
```

### AVD Automated E2E & Visual-Loopback Testing

YaIME includes a KVM-accelerated Android 15 (API 35 x86_64) AVD test environment and a project-level agent skill at [.agents/skills/yaime-avd-e2e/SKILL.md](.agents/skills/yaime-avd-e2e/SKILL.md):

```bash
./scripts/avd_setup.sh                                # One-time AVD provisioning (yaime_api35)
./scripts/avd_session.sh start                        # Start headless AVD from clean-base snapshot
python3 tests/e2e/run_e2e.py --scenario all           # Run E2E scenarios & capture PNG checkpoints
./scripts/avd_session.sh stop                         # Stop AVD cleanly
```
