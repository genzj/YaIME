# YaIME (Yet Another IME) — Agent Engineering Guide

This file provides project context, architectural invariants, and the iterative development and testing methodology for future agent sessions working in `/home/genzj/proj/yaime`.

## 1. Project Overview

- **App / Namespace**: **YaIME (Yet Another IME)** · `info.genzj.yaime`
- **Target**: Modern, lightweight, native Android multi-layout IME (`minSdk 26`, `targetSdk 35`, `compileSdk 36`). Ships with **Baidu Luanxu 17 Pinyin (百度乱序17拼音)** as its first Chinese layout alongside English (26-key QWERTY & 9-key T9), Numpad, and Symbols.
- **Engine & Word Library**: **RIME (`librime` 1.16.1 + merged `librime-lua`)** compiled into `libyaime_rime.so` (`arm64-v8a`, `armeabi-v7a`, `x86_64`) + **Rime-ICE (`iDvel/rime-ice`)**.
- **Design Rules**:
  - Keep dependencies minimal and native (Kotlin, AndroidX, Material 3, Coroutines — avoid bloated or unsafe third-party libraries).
  - Keyboard surface uses pure native Android `View`/`Canvas` rendering and a pure-Kotlin gesture state machine for sub-frame latency and zero Compose-in-IME lifecycle workarounds.
  - Keep the **YaIME** brand identity (app icon, system IME name, toolbar brand, Settings title) layout-agnostic; scope layout-specific names (e.g., Luanxu 17) strictly to layout selection and layout-specific options so future layouts fit seamlessly.
  - Keep the feature set focused and clean; avoid unrequested aesthetic bloat.

## 2. Repository Map

```text
app/src/main/
├── cpp/                            # CMakeLists.txt + yaime_rime_jni.cpp (C++17 JNI bridge)
└── java/info/genzj/yaime/
    ├── ime/YaImeService.kt         # InputMethodService, window insets, InputConnection routing
    ├── rime/                       # RimeNative, RimeEngine (single-threaded), RimeAssetManager, RealPinyinFormatter
    ├── keyboard/
    │   ├── model/KeySpec.kt        # Normalized [0..1] key rects, KeyAction, InputMode, CrossPopupSpec, PopupLayoutMode
    │   ├── layouts/                # Luanxu17Layouts (Uniform 6-col & Split 3+3), EnglishLayouts (26 & T9), Numpad9Layout, SymbolCatalog
    │   └── gesture/                # KeyGestureDetector & CrossPopupLayout (2D 4-way cross solver/hit-test; pure Kotlin, JVM unit-testable)
    ├── ui/                         # KeyboardView, KeyPopupOverlayView, CandidateBarView, ExpandedCandidateView, SymbolPanelView, HeightResizeBarView, KeyboardThemePalette
    ├── haptics/HapticController.kt # VibrationEffect.Composition primitives + API 26-29 fallbacks
    ├── prefs/ImePreferences.kt     # SharedPreferences + StateFlow<ImeSettings>
    └── settings/                   # SettingsActivity, HeightPreviewActivity (reuses KeyboardView)
app/src/debug/                      # Debug-only ImeTestHarnessActivity (never in release builds)
rime-data/
├── upstream-rime-ice/              # IMMUTABLE upstream iDvel/rime-ice Git submodule (pinned in Git)
└── yaime-overlay/                  # YaIME schemas (default.custom, yaime_luanxu17, yaime_en_t9, yaime_en_qwerty)
third_party/
├── fcitx5-prebuilt.lock            # Pinned repo & commit SHA for prebuilt Android librime + deps
└── fcitx5-prebuilt/                # Sparse-fetched static libs (gitignored; fetched via script from lockfile)
scripts/                            # update_rime_ice.sh, fetch_librime_prebuilt.sh, verify_rime_schemas.py, rime_verifier_setup.sh, avd_ctl.py, avd_setup.sh, release/
pyproject.toml / .python-version    # uv-managed Python toolchain, pytest config, editable yaime-e2e package & `yaime-e2e` CLI
tests/
├── test_check_footprint.py         # Release size & flash footprint guardrail unit tests
├── test_rime_schema_cases.py       # Host-only validation tests for TOML RIME schema cases & verifier CLI
├── rime_schema/                    # Meson + Ninja C++17 host RIME verifier (zero embedded C++ in Python)
│   ├── meson.build                 # Builds `yaime_rime_verifier` & registers `rime-schema-verify` test
│   ├── .clang-format / .clang-tidy # Formatting & static-analysis configs scoped to the verifier
│   ├── src/                        # main.cpp, case_types.hpp, case_loader.{hpp,cpp}, rime_runner.{hpp,cpp}
│   └── cases/                      # Pure data-driven TOML suites (luanxu17, luanxu17_regressions, en_t9, en_qwerty)
└── e2e/
    ├── run_e2e.py                  # Thin backwards-compatible CLI shim -> yaime_e2e.cli:main
    ├── conftest.py                 # Pytest fixtures (session `driver`, auto-reset `ime_session`) & FAIL screenshot/report hooks
    ├── src/yaime_e2e/
    │   ├── cli.py                  # `uv run yaime-e2e` CLI & canonical 39-scenario catalog
    │   ├── driver/                 # Split ADB/harness/layouts/gestures/ui_xml/artifacts driver (`AvdImeDriver`)
    │   └── helpers/                # `ImeSession`, Page Objects (`CandidateBar`, `EmojiPanel`, `ClipboardPanel`, `SettingsNavigator`), `wait_until`, `image`
    ├── suites/                     # 10 domain E2E pytest suites (39 AVD scenarios)
    └── unit/                       # Modular host-only unit tests for driver & helpers (zero AVD required)
.agents/skills/yaime-rime-verifier/ # Project-level skill for Tier 1 Meson/Ninja RIME verifier & TOML cases
.agents/skills/yaime-avd-e2e/       # Project-level skill for autonomous AVD E2E testing & triage
```

## 3. Architectural Invariants & Critical Gotchas

1. **Never edit `rime-data/upstream-rime-ice/`**: It is a pinned Git submodule (`git submodule update --init --depth 1` for reproducible setup). All YaIME schema customizations live in `rime-data/yaime-overlay/`. Only bump upstream intentionally via `./scripts/update_rime_ice.sh` (which runs `git submodule update --remote` and validates merged schemas on host) and commit the gitlink update.
2. **Keep `third_party/fcitx5-prebuilt.lock` as the single source of truth for native prebuilts**: `./scripts/fetch_librime_prebuilt.sh` reads `repo=` and `ref=` strictly from `third_party/fcitx5-prebuilt.lock` with zero fallback.
3. **Explicit `translator/prism`**: Any overlay schema mounting an upstream dictionary (`rime_ice`, `melt_eng`) MUST set `translator/prism: <schema_id>` so RIME compiles a dedicated prism for that schema's `speller/algebra`.
4. **Single-threaded `librime` access**: All JNI calls to `RimeNative` MUST go through `RimeEngine`'s single-threaded `rimeDispatcher`. Never invoke `RimeNative` concurrently.
5. **Whole-archive static linking**: `CMakeLists.txt` links `librime.a` with `-Wl,--whole-archive` so `RIME_MODULE_INITIALIZER` constructors (`core`, `dict`, `gears`, `lua`) are retained.
6. **Android 15 Edge-to-Edge & IME Window Sizing**:
   - `YaImeService` wraps its UI in `ImeRootContainer` so `KeyPopupOverlayView` matches `mainColumn`'s height and NEVER inflates the IME window to full-screen.
   - `mainColumn` applies `WindowInsetsCompat.Type.navigationBars()` bottom padding so Row 4 never sits behind system navigation controls.
   - `KeyboardView.onDraw` MUST use `canvas.drawRect(0f, 0f, width, height, paint)` instead of `canvas.drawColor(...)` because ancestor containers have `clipChildren = false`.
7. **Debug Harness Isolation**: `ImeTestHarnessActivity` and its manifest entries MUST stay strictly under `app/src/debug/`. Always verify `:app:compileReleaseKotlin` when changing shared interfaces.
8. **2D Four-Way Cross Long-Press Popup Invariants**:
   - **Single-source-of-truth geometry**: `CrossPopupLayoutSolver` computes exact `PopupRect` cells/panels in `KeyboardView` coordinates (incorporating `CandidateBarView` headroom above Row 1); `KeyGestureDetector` hit-tests and `KeyPopupOverlayView` renders the same `CrossPopupGeometry`.
   - **Default UP commit & compact wings**: Default selection targets `up[0]` so hold-and-release commits the top symbol. Side wings stay `<= 2` columns on sparse/2-letter keys, wrap `> 2` items into compact 2-row grids (preserving uppercase/lowercase letter pairs in the same column), and automatically flip blocked horizontal/vertical arms at screen edges.
   - **Frosted blur + unblurred preview layering**: `KeyboardView` applies the darkening scrim and GPU `RenderEffect.createBlurEffect` (API 31+, scrim-only fallback on API 26–30) while a floating popup is open; sibling `KeyPopupOverlayView` draws the razor-sharp live center preview key and floating arm cards unblurred on top.
   - **Chinese-mode English symbol badges & linear menu**: Half-width ASCII symbols in `Luanxu17Layouts` carry `badge = "EN"` (rendered in both wing cells and center preview); `中/En` keeps `PopupLayoutMode.LINEAR_MENU`.
9. **Release Build Size (`>= 5 MiB`) & Flash Disk Usage (`> 10 MiB`) Guardrails**:
   - `scripts/release/footprint-baseline.json` is the committed single source of truth for release artifact sizes and post-deploy flash footprint baselines.
   - `assembleRelease` and `bundleRelease` automatically run `verifyReleaseApkSize` / `verifyReleaseBundleSize` (`scripts/release/check_footprint.py --mode build`) and **abort the build** if any release artifact grows by **`>= 5.00 MiB` (`5,242,880 B`)** over baseline.
   - `.github/workflows/release.yml` runs `verify-flash-usage` (`scripts/release/check_footprint.py --mode flash`) on every tagged release (blocking signing/drafting) and can be triggered manually on any commit (`workflow_dispatch`, `mode=flash_usage_only`, `ref=main` or `<sha>`); it **aborts** if deterministic post-deploy flash usage increases by **`> 10.00 MiB` (`10,485,760 B`)**.
   - **Never silently update `scripts/release/footprint-baseline.json`** when either guardrail aborts: stop, share the component/file delta breakdown, ask the user / release manager for explicit confirmation, and either fix the regression or raise a commit updating the baseline file.
10. **Modular AVD E2E Suite & `uv` + `pytest` Discipline**:
   - Python E2E tooling is managed strictly via **`uv`** (`pyproject.toml` + `.python-version` + `uv.lock`). Never add `sys.path.insert` hacks; import cleanly from `yaime_e2e` and run via `uv run`.
   - **Never append test scenarios to `tests/e2e/run_e2e.py`** (it is strictly a thin CLI shim). Place every AVD test in the matching domain module under `tests/e2e/suites/test_<domain>.py`, tag it with `@pytest.mark.<domain>`, and register any new top-level scenario in `SCENARIO_CATALOG` (`tests/e2e/src/yaime_e2e/cli.py`).
   - Always use the **`ime_session`** fixture so night mode, display rotation, baseline preferences, and Chinese/English mode are guaranteed to reset in teardown even when a test fails mid-way.
   - Centralize new layout geometry, panel coordinates, `uiautomator` XML lookups, and polling helpers inside `tests/e2e/src/yaime_e2e/{driver,helpers}/`, and add matching host-only unit tests in `tests/e2e/unit/`.
11. **Data-Driven Host RIME Schema Verifier (`tests/rime_schema/`)**:
   - **Never embed C/C++ source code inside Python scripts.** The host verifier lives in `tests/rime_schema/src/` and builds with **Meson + Ninja** (`tests/rime_schema/meson.build`, `cpp_std=c++17`, `warning_level=3`, `werror=true`).
   - Keep all schema/dictionary/ranking/regression/userdb assertions strictly in data-driven TOML files under `tests/rime_schema/cases/*.toml` (never hardcoded in `src/*.cpp`). `tests/test_rime_schema_cases.py` validates TOML structure and orchestrator invariants in Tier 2 without requiring `librime`.
   - Use `./scripts/rime_verifier_setup.sh` to check host dependencies (`rime_deployer`, `meson`, `ninja`, `pkg-config`, `librime` + Lua, `tomlplusplus`). `scripts/verify_rime_schemas.py` fails loudly when required tools are missing (pass `--deploy-only` explicitly to skip live assertions).
   - When changing `tests/rime_schema/src/*`, also run `clang-format`, `clang-tidy -p build/rime-verifier`, and an ASan/UBSan build (see `.agents/skills/yaime-rime-verifier/SKILL.md`).

## 4. Three-Tier Test Pyramid

Always run the fastest tier that covers your change before escalating to heavier tiers:

| Tier | Scope | Command | Speed |
|---|---|---|---|
| **Tier 1: Host RIME Schema Verification** | `yaime_luanxu17`, `yaime_en_t9`, `yaime_en_qwerty` algebra, dictionaries, real-pinyin comments, regressions, userdb delete | Activate skill **`yaime-rime-verifier`** (`.agents/skills/yaime-rime-verifier/SKILL.md`):<br>`python3 scripts/verify_rime_schemas.py`<br>*(or `meson test -C build/rime-verifier --verbose`)* | ~5s |
| **Tier 2: Host Unit Tests (JVM + Python)** | Kotlin (`KeyGestureDetector`, `CrossPopupLayout`, `RealPinyinFormatter`, `LayoutIntegrity`, `ImePreferences`) + Python (`yaime_e2e` driver/helpers/CLI, `avd_ctl`, `check_footprint`, TOML RIME cases) | `./gradlew testDebugUnitTest`<br>`uv run pytest tests/e2e/unit tests/test_avd_ctl.py tests/test_check_footprint.py tests/test_rime_schema_cases.py` | ~2–5s |
| **Tier 3: AVD E2E + Visual Loopback** | Real touch/flick/long-press-slide gestures, Android 15 window insets, `InputConnection`, visual rendering (Light/Dark, popups, height resize), `logcat` crash audit | Activate skill **`yaime-avd-e2e`** (`.agents/skills/yaime-avd-e2e/SKILL.md`):<br>`python3 scripts/avd_ctl.py start`<br>`uv run yaime-e2e --scenario all`<br>`python3 scripts/avd_ctl.py stop` | ~30s |
| **Post-E2E: Release Build & Footprint Gate** | Full R8/ProGuard minified release build (`app-release.apk` ready for physical device install) + `>= 5 MiB` build-size check (and optional host flash check) | `./gradlew assembleRelease -PyaimeSignReleaseWithDebug=true`<br>*(optional flash check: `python3 scripts/release/check_footprint.py --mode flash`)* | ~45s |

> **GitHub Actions CI vs. Release gating**: `.github/workflows/ci.yml` runs Tiers 1 & 2 on every PR and push to `main` (skipping Tier 3 to keep PR CI fast). `.github/workflows/release.yml` runs **all three tiers** (`verify` for Tiers 1 & 2, `verify-flash-usage` for build-size/flash gates, and `verify-e2e` for Tier 3 KVM AVD E2E) on tagged releases (`v*.*.*` / `mode=release`), and all three must pass before human reviewers are prompted to approve `build-sign-publish`.

## 5. Iterative Development Methodology

### A. Implementing a New Feature (Build -> Test -> Visual Loopback -> Polish)

1. **Clarify & Scope**: Keep the change minimal and native. Identify which layers change (RIME overlay schema, JNI/engine, pure-Kotlin layout/gesture logic, native View/IME service, or Settings).
2. **Test-First on Pure / Schema Layers (Tiers 1 & 2)**:
   - If modifying RIME schemas/mappings, add data-driven assertions to `tests/rime_schema/cases/*.toml` (no C++ edits needed) and verify via `python3 scripts/verify_rime_schemas.py` and `uv run pytest tests/test_rime_schema_cases.py` first. If modifying `tests/rime_schema/src/*`, also run `clang-format`, `clang-tidy`, and an ASan/UBSan build.
   - Keep gesture/layout/formatting logic decoupled from Android Views so it is tested in `app/src/test/...` via `./gradlew testDebugUnitTest`.
3. **Integrate UI & IME Service**:
   - Wire into `KeyboardView`, `YaImeService`, and/or `SettingsActivity`.
   - Build and check both debug and release compilation: `./gradlew testDebugUnitTest assembleDebug compileReleaseKotlin`.
4. **Add & Run AVD E2E + Visual Checkpoints (Tier 3)**:
   - Follow `.agents/skills/yaime-avd-e2e/SKILL.md`.
   - Add a `test_<scenario>` function (or extend an existing one) in the appropriate domain suite under `tests/e2e/suites/test_<domain>.py` (and register any new scenario in `SCENARIO_CATALOG` in `tests/e2e/src/yaime_e2e/cli.py`). Use the `ime_session` fixture, `yaime_e2e.helpers` Page Objects, native `assert`, and `driver.checkpoint(...)` screenshots for every visual state. If you extend `yaime_e2e.driver` or `yaime_e2e.helpers`, add corresponding host-only unit tests in `tests/e2e/unit/` and run `uv run pytest tests/e2e/unit`.
   - Run the targeted scenario (`uv run yaime-e2e --scenario <name>` or `uv run pytest tests/e2e/suites -k <expr> -x --skip-install`), inspect the PNG checkpoints via `read_file` to verify alignment, typography, popups, insets, and Light/Dark contrast, fix any defects, and repeat until clean.
5. **Final Verification & Release Build**:
   - Run full Tiers 1, 2 (including `uv run pytest tests/e2e/unit tests/test_check_footprint.py tests/test_rime_schema_cases.py`), and 3 (`uv run yaime-e2e --scenario all`), verify zero crash markers in `logcat.txt`, and stop the AVD (`python3 scripts/avd_ctl.py stop`).
   - **Always build the release APK right after E2E passes**: run `./gradlew assembleRelease -PyaimeSignReleaseWithDebug=true`. This verifies release packaging/R8 shrinking, enforces the `>= 5 MiB` release size guardrail, and leaves `app/build/outputs/apk/release/app-release.apk` ready to install onto the developer's physical device without extra wait time.
   - If the release build aborts because the size delta is `>= 5 MiB`, **stop and ask the user for confirmation** with the printed component/file delta breakdown, then either fix the regression or (once confirmed) update `scripts/release/footprint-baseline.json`.
   - For changes touching RIME dictionaries, overlays, assets, or native libraries, also run `python3 scripts/release/check_footprint.py --mode flash` locally to catch any `> 10 MiB` flash disk usage regression before pushing.

### B. Fixing a Bug (Reproduce -> Diagnose -> Fix -> Lock Regression)

1. **Reproduce Reliably First**:
   - For RIME mapping/candidate bugs: add a failing TOML case under `tests/rime_schema/cases/*.toml` and reproduce via `python3 scripts/verify_rime_schemas.py` (with `--schema` / `--filter` for fast iteration).
   - For gesture/formatter bugs: add a failing JVM test in `app/src/test/`.
   - For Android UI, inset, popup, or `InputConnection` bugs: copy `.agents/skills/yaime-avd-e2e/examples/sample_repro_test.py`, reproduce on `yaime_api35`, capture failure PNGs + `logcat.txt` + `dumpsys window windows` / `dumpsys input_method`.
2. **Visual & Log Root-Cause Analysis**:
   - Inspect captured PNGs directly via `read_file` alongside `logcat.txt` (`YaIME-RimeJNI`, `YaIME-RimeEngine`, `YAIME_HARNESS`, `AndroidRuntime`, `DEBUG`).
   - Consult `.agents/skills/yaime-avd-e2e/references/troubleshooting-checklist.md` to pinpoint the exact layer before editing code.
3. **Implement a Minimal Root-Cause Fix**:
   - Fix the underlying defect cleanly (avoid sleep hacks or fragile pixel workarounds).
4. **Promote Repro to Permanent Regression Test**:
   - Add the assertion + visual checkpoint to the appropriate domain suite in `tests/e2e/suites/test_<domain>.py` (registering any new scenario in `SCENARIO_CATALOG` in `tests/e2e/src/yaime_e2e/cli.py`, and adding Tier 1/2 unit tests where applicable) so the bug cannot regress silently.
5. **Re-Verify, Release Build & Clean Up**:
   - Rebuild (`./gradlew testDebugUnitTest assembleDebug`), run `uv run pytest tests/e2e/unit`, re-run the failing scenario and `uv run yaime-e2e --scenario all`, visually inspect the updated PNG checkpoints via `read_file`, and stop the AVD cleanly.
   - **Always build the release APK right after E2E passes**: run `./gradlew assembleRelease -PyaimeSignReleaseWithDebug=true` to verify release packaging + the `>= 5 MiB` size guardrail and keep `app/build/outputs/apk/release/app-release.apk` ready for physical device verification. If the size guardrail aborts, stop and ask the user for confirmation before fixing or updating `scripts/release/footprint-baseline.json`.

## 6. GitHub Attribution Convention

- Because agents and the repo owner share the same GitHub account, **always prepend** `🤖 By <agent CLI name> <model name>` (for example, `🤖 By Antigravity Gemini Neon`) before any text you post or append to GitHub issues, pull requests, review comments, discussions, or other GitHub threads.
