---
name: yaime-avd-e2e
description: >-
  Run, write, visually inspect, and troubleshoot automated Android Virtual Device (AVD)
  end-to-end tests for YaIME (Yet Another IME). Use this skill whenever testing IME input
  flows, gestures (tap, flick, long-press slide), layouts, height resizing, RIME behavior,
  capturing visual-loopback screenshots, reproducing Android UI/IME bugs, collecting logcat
  diagnostics, or planning fixes backed by E2E regression tests.
---

# YaIME AVD E2E & Visual-Loopback Testing Skill

Use this runbook to execute a complete autonomous E2E testing and troubleshooting loop on the KVM-accelerated Android emulator (`yaime_api35`).

---

## 1. Understand the Test Environment

- **AVD Profile**: `yaime_api35` — AOSP Android 15 (API 35, `x86_64`), Pixel 7 geometry (`1080x2400 @ 420 dpi`), `/dev/kvm` hardware acceleration, `hw.keyboard=no` (forces soft keyboard visible), animations disabled, Quick Boot snapshot `clean-base`.
- **Debug Harness**: `info.genzj.yaime.debug.ImeTestHarnessActivity` (compiled in `app/src/debug/` only; never included in release APKs). Auto-focuses an `EditText`, shows a live HUD (`text`, cursor `[start..end]`, `imeInsetPx`, `navBarInsetPx`, configured height), and exposes broadcast commands for exact state queries and preference updates.
- **Python Toolchain (`uv` + `pytest`)**:
  - Managed via repo-root `pyproject.toml`, `.python-version`, and `uv.lock`.
  - Editable local package **`yaime_e2e`** lives in `tests/e2e/src/yaime_e2e/` (zero `sys.path.insert` hacks):
    - `yaime_e2e.driver` (`client.py`, `adb.py`, `harness.py`, `layouts.py`, `gestures.py`, `ui_xml.py`, `artifacts.py`, `models.py`)
    - `yaime_e2e.helpers` (`session.py`, `panels.py`, `settings.py`, `wait.py`, `image.py`, `keyboard.py`)
    - `yaime_e2e.cli` (`uv run yaime-e2e` entrypoint + canonical `SCENARIO_CATALOG`)
  - Domain E2E suites live in `tests/e2e/suites/test_*.py` (11 modules, 43 scenarios); fixtures & `FAIL_<name>.png`/`report.md` hooks live in `tests/e2e/conftest.py`.
  - Modular host-only unit tests for the driver & helpers live in `tests/e2e/unit/test_*.py` (run in <1s without an AVD).
- **Detailed Protocol**: See [references/harness-protocol.md](./references/harness-protocol.md) for all intent extras, broadcast actions, preference keys, and layout coordinate formulas.

---

## 2. Bootstrap, Start, Stop, or Restart the Environment

First-time provisioning (installs `uv` if needed, provisions AVD + `clean-base` snapshot, and runs `uv sync`):
```bash
# Install uv once if not yet on PATH:
#   Arch/CachyOS: sudo pacman -S uv
#   macOS/Linux:  curl -LsSf https://astral.sh/uv/install.sh | sh
./scripts/avd_setup.sh     # idempotent; also runs `uv sync` at repo root
uv sync                    # sync Python + pytest + editable yaime-e2e package directly
```

Day-to-day AVD lifecycle via `scripts/avd_ctl.py`:
```bash
python3 scripts/avd_ctl.py status              # Check running AVDs and active IME
python3 scripts/avd_ctl.py start               # Headless fast boot from clean-base snapshot
python3 scripts/avd_ctl.py start --gui         # Optional GUI window for manual inspection
python3 scripts/avd_ctl.py restart             # Reset AVD cleanly back to clean-base snapshot
python3 scripts/avd_ctl.py stop                # Gracefully shut down emulator
python3 scripts/avd_ctl.py screenshot /tmp/s.png
python3 scripts/avd_ctl.py logcat /tmp/diag.txt
```

Validation: `start` prints the ADB serial (typically `emulator-5554`) only after `sys.boot_completed=1`.

---

## 3. Run & Author Modular E2E Tests

### Running Existing Tests

```bash
# Fast host-only unit tests for yaime_e2e driver/helpers, footprint checks, and TOML RIME schema cases (no AVD needed):
uv run pytest tests/e2e/unit tests/test_check_footprint.py tests/test_rime_schema_cases.py

# Build debug APK & run full AVD E2E suite (all 43 scenarios):
./gradlew assembleDebug
uv run yaime-e2e --scenario all
# (Backwards-compatible shim also works: uv run python tests/e2e/run_e2e.py --scenario all)

# Inspect all suites, scenarios, and tags:
uv run yaime-e2e --list

# Fast targeted iteration (reuse installed APK with --skip-install):
uv run yaime-e2e --scenario pinyin26_core_input,luanxu17_uniform,luanxu17_cross_popup_2d --skip-install
uv run yaime-e2e --tag english --fail-fast --skip-install
uv run pytest tests/e2e/suites -m "chinese and not slow" -k disambiguation -x --skip-install
```

### Suite Ownership Map (`tests/e2e/suites/`)

Never append scenarios to `tests/e2e/run_e2e.py` (CLI shim only). Place every new or updated test in its matching domain file and register any new scenario in `SCENARIO_CATALOG` (`tests/e2e/src/yaime_e2e/cli.py`):

- `test_pinyin26.py` (`@pytest.mark.chinese`, `@pytest.mark.pinyin26`) — 26-Key Full Pinyin core input, mixed EN-CN, Shift/CapsLock English mode, gestures & Light/Dark themes
- `test_luanxu17_core.py` (`@pytest.mark.chinese`, `@pytest.mark.luanxu17`) — Uniform/Split layouts, expanded candidates, composing UI feedback, backspace/enter
- `test_luanxu17_rime.py` (`@pytest.mark.chinese`, `@pytest.mark.luanxu17`, `@pytest.mark.rime`) — Luanxu-17 Pinyin disambiguation pills, userdb drag-delete, RIME redeploy
- `test_english_input.py` (`@pytest.mark.english`) — QWERTY/T9 modes, Enter/Backspace/Space, OOV candidate tap, auto-space retraction
- `test_english_caps_hints.py` (`@pytest.mark.english`, `@pytest.mark.visual`) — Shift/CapsLock LED, auto-capitalization, QWERTY flick-down hints, T9 Shift LED
- `test_gestures_popups.py` (`@pytest.mark.gestures`) — Flick/long-press, 26-letter long-press, 2D cross popup, hold-to-repeat, lang-key shortcuts
- `test_panels_emoji.py` (`@pytest.mark.panels`) — Numpad, Symbol panel localization, Emoji input & inline search
- `test_clipboard.py` (`@pytest.mark.panels`, `@pytest.mark.clipboard`) — Quick Paste, Pin/Unpin, Delete/Clear confirm, TTL purge
- `test_themes_visuals.py` (`@pytest.mark.theme`, `@pytest.mark.visual`) — Theme palettes, Force Dark luminance, dismiss button, hint alignment, UI label language
- `test_settings.py` (`@pytest.mark.settings`) — Height resize & preview, Settings hub/sub-pages, single-Back task hygiene, haptics, editor modes
- `test_ime_integration.py` (`@pytest.mark.integration`) — URI/email switching, focus/cursor auto-commit, SurfaceFlinger alignment

### Authoring Rules for Clean, Isolated Tests

1. **Always use the `ime_session` fixture**:
   - Call `d, s = ime_session.start(mode="text", **pref_overrides)` to apply `BASELINE_PREFS`, set Light mode, and open the harness.
   - Mutate night mode / prefs / rotation / English mode through `ime_session.set_night_mode(...)`, `ime_session.set_pref(...)`, `ime_session.set_landscape()`, and `ime_session.switch_to_english(...)` so `conftest.py`'s `yield` teardown guarantees restoration even if an assertion fails mid-test.
2. **Use Page Objects & high-level helpers instead of raw pixel math or regexes**:
   - `CandidateBar(d, s)`, `ExpandedCandidates(d, s)`, `EmojiPanel(d, s)`, `ClipboardPanel(d, s)`, `PanelBottomBar(d, s)` (`yaime_e2e.helpers.panels`)
   - `SettingsNavigator(d, s.screen_w, s.screen_h)` (`yaime_e2e.helpers.settings` — uses stdlib `ElementTree` on `uiautomator dump`)
   - `wait_until(...)` / `wait_for_text(...)` / `wait_for_activity(...)` (`yaime_e2e.helpers.wait`)
   - `png_region_mean_luma(...)` (`yaime_e2e.helpers.image`)
3. **Place visual checkpoints at key state transitions**:
   - Call `d.checkpoint("descriptive_name")` — outputs sequential PNGs (`01_...png`) into `test-artifacts/avd-run-<timestamp>/`.
   - Any failing test automatically captures `FAIL_<scenario>.png` via `conftest.py`.
4. **Unit-test new driver/helper capabilities**:
   - Whenever you extend `yaime_e2e.driver` or `yaime_e2e.helpers`, add host-only unit tests in `tests/e2e/unit/test_<module>.py` and verify with `uv run pytest tests/e2e/unit`.

---

## 4. Review Results (Functional + Visual Loopback)

After every test run:
1. Read `test-artifacts/avd-run-<timestamp>/report.md` and check that **every scenario is PASS** and **Crash Markers is `None`**.
2. Inspect the captured PNG checkpoints directly using `read_file` (visual loopback). Verify:
   - Keys, primary labels, finals hints, and flick labels are legible, centered, and never overlap or clip.
   - Composing bar displays decoded real pinyin clearly above candidates without truncation or overlap with the keyboard.
   - Long-press popups and press bubbles float cleanly above Row 1 and stay within screen edges.
   - Navigation bar does not obscure Row 4 (`Space` / `Enter` / `123`).
   - Light & Dark modes both have crisp contrast.
   - Live height resize visibly changes keyboard height and **重置** restores default `268 dp`.

---

## 5. Reproduce Issues & Collect Diagnostics

When investigating a bug or user report:
1. Copy [examples/sample_repro_test.py](./examples/sample_repro_test.py) to a temporary script in the conversation scratch directory and run it with `uv run python /path/to/repro.py` (imports `yaime_e2e` directly with zero `sys.path` patching).
2. Clear logcat (`adb -s emulator-5554 logcat -c`), run the repro script, and capture screenshots right before and after the failure.
3. Collect full diagnostics via `driver.collect_diagnostics()` (or `python3 scripts/avd_ctl.py logcat <out.txt>`), which records:
   - `YaIME-RimeJNI`, `YaIME-RimeEngine`, `YAIME_HARNESS`, `AndroidRuntime:E`, `DEBUG:F`
   - `dumpsys input_method`
4. If geometry or windowing looks wrong, also collect:
   ```bash
   ~/Android/Sdk/platform-tools/adb -s emulator-5554 shell dumpsys window windows | grep -A 25 "InputMethod"
   ```

---

## 6. Analyze Root Cause & Plan the Fix

Use [references/troubleshooting-checklist.md](./references/troubleshooting-checklist.md) to classify the root cause across YaIME's layers:
- **RIME Schema / Dictionary** (`rime-data/yaime-overlay/*.schema.yaml`) → verify fastest on host using the `yaime-rime-verifier` skill: add/run TOML cases under `tests/rime_schema/cases/` via `python3 scripts/verify_rime_schemas.py`.
- **Native JNI / Asset Sync** (`app/src/main/cpp/yaime_rime_jni.cpp`, `RimeAssetManager.kt`, `RimeEngine.kt`).
- **Gesture State Machine** (`KeyGestureDetector.kt`) → add a deterministic JVM unit test in `KeyGestureDetectorTest.kt` first.
- **Canvas Rendering / Insets / Popup Positioning** (`KeyboardView.kt`, `KeyPopupOverlayView.kt`, `YaImeService.kt`).
- **InputConnection / Editor Quirks** (`YaImeService.kt` composing, cursor selection, password/numeric auto-switch).

Before closing the loop:
1. Add or update an automated assertion + screenshot checkpoint in the matching domain suite under `tests/e2e/suites/test_<domain>.py` (and register any new scenario in `SCENARIO_CATALOG` in `tests/e2e/src/yaime_e2e/cli.py`; add unit tests in `tests/e2e/unit/` for any new helper logic and JVM unit tests if pure Kotlin logic).
2. Rebuild (`./gradlew testDebugUnitTest assembleDebug`), run `uv run pytest tests/e2e/unit`, re-run the failing scenario and `uv run yaime-e2e --scenario all`, and visually re-verify the updated screenshot checkpoint.
3. Stop the AVD (`python3 scripts/avd_ctl.py stop`) when finished.
4. **Always build the release APK after E2E passes**: run `./gradlew assembleRelease -PyaimeSignReleaseWithDebug=true` to verify release compilation/R8 shrinking + the `>= 5 MiB` release size guardrail, and leave `app/build/outputs/apk/release/app-release.apk` ready for physical device installation. If the size guardrail aborts, stop and ask the developer for confirmation before fixing or updating `scripts/release/footprint-baseline.json`.
