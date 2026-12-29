# YaIME AVD Troubleshooting & Visual-Review Checklist

## 1. Visual-Loopback Inspection Checklist

When reviewing PNG screenshots with `read_file`, check every item:

- **Navigation Bar Overlap**: Ensure Row 4 (`123`, `Space`, `Enter`) is completely above the system gesture bar / 3-button nav bar and never clipped or overlapping navigation controls.
- **Typography & Density**: On Luanxu 17 keys, verify flick-up hint (top), primary label (`HP`, `oXv`, `Q~`), finals hint (`a ia ua`, `ang iao`), and flick-down hint do not collide—especially at minimum height (`180 dp`) and default height (`268 dp`).
- **Composing & Real Pinyin Bar**: Verify the real pinyin hint (`zhong guo`, `h/p`, `q/~`) sits cleanly above the candidate strip without clipping descenders or colliding with candidates.
- **Popups & Bubbles**: Verify Row 1 press bubbles and long-press option bars render cleanly above the key inside the IME window (not cut off at the top of the IME window or overflowing left/right edges on edge keys like `HP` or `MS`).
- **Dark / Light Mode Contrast**: Ensure text, key strokes, dividers, and toolbar icons have clear contrast in both Day and Night modes.
- **Height Resize Visual Proof**: Confirm the keyboard height noticeably expands/shrinks between `before`, `inline_height_resized`, and `reset`, and that font sizes scale proportionally.

## 2. Common Failure Patterns & Root-Cause Mapping

| Symptom | Likely Layer | Where to Check & How to Fix |
|---|---|---|
| Soft keyboard never appears on AVD | AVD config / Harness | Ensure `hw.keyboard=no` in `~/.android/avd/yaime_api35.avd/config.ini` and `settings put secure show_ime_with_hard_keyboard 1`; check `dumpsys input_method` for `mCurMethodId=info.genzj.yaime/.ime.YaImeService`. |
| `wait_for_rime_ready` times out or `RIME deploy failed` | Native JNI / Assets | Inspect `logcat.txt` for `YaIME-RimeJNI` / `UnsatisfiedLinkError` / missing `rime_files.txt`. Verify `x86_64/libyaime_rime.so` is packaged in APK and run `python3 scripts/verify_rime_schemas.py` on host (see `yaime-rime-verifier` skill). |
| Taps hit the wrong row (shifted vertically) | Window Insets / Geometry | Compare HUD `imeInsetPx` & `navBarInsetPx` against screenshot. On Android 15 edge-to-edge IME windows, verify whether `YaImeService` adds bottom system bar inset padding below `deckContainer`. |
| Long-press popup clipped at top of Row 1 | `KeyPopupOverlayView` / IME Window | `InputMethodService` window height equals its root view height; if Row 1 popup draws above `candidateBar` top (`y < 0`), add top headroom or clamp `topY >= 4dp` / use `PopupWindow` / `onComputeInsets`. |
| Flick gesture triggers tap instead of flick | Gesture Threshold / Swipe Speed | Check `flickThresholdPx` (`24dp`) vs swipe distance (`48dp`) and duration (`110ms`); check `KeyGestureDetectorTest.kt` for vertical-dominance rule (`abs(dy) >= abs(dx) * 1.15f`). |
| Paired punctuation cursor is at end (`[2..2]`) instead of middle (`[1..1]`) | `InputConnection` | Inspect `KeyAction.CommitPair` in `YaImeService.kt` (`commitText(open, 1)` + `commitText(close, 0)`). Some editors need `setSelection` fallback if `commitText(close, 0)` advances cursor. |
| Wrong candidates in Luanxu 17 or T9 | RIME Schema Algebra | Reproduce locally in <5s by adding/filtering TOML cases in `tests/rime_schema/cases/` via `python3 scripts/verify_rime_schemas.py --schema <id> --filter <substr>` before touching Android code. |
| `FATAL EXCEPTION` or `SIGSEGV` in `logcat.txt` | Kotlin UI or C++ JNI | Check stack trace in `test-artifacts/.../logcat.txt`. Verify all `RimeNative` calls go strictly through `RimeEngine`'s single-threaded `rimeDispatcher`. |
