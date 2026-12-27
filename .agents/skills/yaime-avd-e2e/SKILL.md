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
- **Reusable Driver**: `scripts/avd_driver.py` (`AvdImeDriver`, Python 3 stdlib only). Computes screen pixel targets dynamically from live `imeInsetPx` + normalized `[0..1]` key rects—never hardcode raw screen pixels.
- **Detailed Protocol**: See [references/harness-protocol.md](./references/harness-protocol.md) for all intent extras, broadcast actions, preference keys, and layout coordinate formulas.

---

## 2. Start, Stop, or Restart the Environment

First-time provisioning (idempotent; skips already-completed steps):
```bash
./scripts/avd_setup.sh
```

Day-to-day lifecycle via `scripts/avd_ctl.py` (or `scripts/avd_session.sh`):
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

## 3. Write Test Cases with Interactions & Screenshot Checkpoints

Baseline suite lives in `tests/e2e/run_e2e.py`:
```bash
./gradlew assembleDebug
python3 tests/e2e/run_e2e.py --scenario all
python3 tests/e2e/run_e2e.py --scenario luanxu17_uniform --skip-install
```

When writing a new test case or bug reproduction script (start from [examples/sample_repro_test.py](./examples/sample_repro_test.py)):
1. **Set deterministic preconditions**: call `driver.set_pref(...)` and `driver.open_harness(mode="text|number|password|uri", clear=True)`.
2. **Use high-level interaction primitives**:
   - Tap: `driver.tap_key(layout, key)` or `driver.tap_keys(layout, [...])`
   - Flick up/down: `driver.flick_key(layout, key, direction="up"|"down")`
   - Long-press + slide: `driver.long_press_slide_key(layout, key, slide_dx_dp=..., on_popup_open=..., on_popup_slide=...)` (uses `input motionevent DOWN|MOVE|UP` so popups stay open for screenshots)
   - Live drag (e.g., height resize): `driver.drag(x1, y1, x2, y2)`
3. **Place visual checkpoints at key state transitions**:
   - Before/after layout switches, Light/Dark mode toggles, mid-composition (real pinyin + candidates), expanded candidate grid, mid-long-press popup, mid-slide highlight, and before/after height drag.
   - Always call `driver.checkpoint("descriptive_name")` — outputs sequential PNGs (`01_...png`) into `test-artifacts/avd-run-<timestamp>/`.
4. **Assert machine-readable state**:
   - Use `state = driver.query_state()` to verify exact UTF-8 `state.text`, cursor `(state.sel_start, state.sel_end)`, `state.ime_visible`, `state.height_portrait_dp`, and `state.ime_inset_px`.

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
1. Copy [examples/sample_repro_test.py](./examples/sample_repro_test.py) to a temporary script (e.g., in the conversation scratch directory or `tests/e2e/`) reproducing the exact sequence of actions.
2. Clear logcat (`adb -s emulator-5554 logcat -c`), run the repro script, and capture screenshots right before and after the failure.
3. Collect full diagnostics via `driver.collect_diagnostics()` (or `./scripts/avd_session.sh logcat <out.txt>`), which records:
   - `YaIME-RimeJNI`, `YaIME-RimeEngine`, `YAIME_HARNESS`, `AndroidRuntime:E`, `DEBUG:F`
   - `dumpsys input_method`
4. If geometry or windowing looks wrong, also collect:
   ```bash
   ~/Android/Sdk/platform-tools/adb -s emulator-5554 shell dumpsys window windows | grep -A 25 "InputMethod"
   ```

---

## 6. Analyze Root Cause & Plan the Fix

Use [references/troubleshooting-checklist.md](./references/troubleshooting-checklist.md) to classify the root cause across YaIME's layers:
- **RIME Schema / Dictionary** (`rime-data/yaime-overlay/*.schema.yaml`) → verify fastest on host via `python3 scripts/verify_rime_schemas.py`.
- **Native JNI / Asset Sync** (`app/src/main/cpp/yaime_rime_jni.cpp`, `RimeAssetManager.kt`, `RimeEngine.kt`).
- **Gesture State Machine** (`KeyGestureDetector.kt`) → add a deterministic JVM unit test in `KeyGestureDetectorTest.kt` first.
- **Canvas Rendering / Insets / Popup Positioning** (`KeyboardView.kt`, `KeyPopupOverlayView.kt`, `YaImeService.kt`).
- **InputConnection / Editor Quirks** (`YaImeService.kt` composing, cursor selection, password/numeric auto-switch).

Before closing the loop:
1. Add or update an automated assertion + screenshot checkpoint in `tests/e2e/run_e2e.py` (and a JVM unit test if pure logic).
2. Rebuild (`./gradlew testDebugUnitTest assembleDebug`), re-run the failing scenario and `all`, and visually re-verify the updated screenshot checkpoint.
3. Stop the AVD (`./scripts/avd_session.sh stop`) when finished.
4. **Always build the release APK after E2E passes**: run `./gradlew assembleRelease -PyaimeSignReleaseWithDebug=true` to verify release compilation/R8 shrinking + the `>= 5 MiB` release size guardrail, and leave `app/build/outputs/apk/release/app-release.apk` ready for physical device installation. If the size guardrail aborts, stop and ask the developer for confirmation before fixing or updating `scripts/release/footprint-baseline.json`.
