#!/usr/bin/env python3
"""
Baseline E2E + visual-loopback test suite for YaIME on AVD (yaime_api35).

Usage:
  python3 tests/e2e/run_e2e.py --scenario all
  python3 tests/e2e/run_e2e.py --scenario luanxu17_uniform
  python3 tests/e2e/run_e2e.py --scenario gestures_flick_longpress --skip-install
"""
from __future__ import annotations

import argparse
import sys
import time
from pathlib import Path
from typing import Callable, Dict, List

ROOT_DIR = Path(__file__).resolve().parent.parent.parent
sys.path.insert(0, str(ROOT_DIR / "scripts"))

from avd_driver import AvdImeDriver, ScenarioResult  # noqa: E402


def assert_eq(actual, expected, msg: str) -> None:
    if actual != expected:
        raise AssertionError(f"{msg}: expected={expected!r}, actual={actual!r}")


def assert_true(cond: bool, msg: str) -> None:
    if not cond:
        raise AssertionError(msg)


# --- Scenarios ---

def sc_luanxu17_uniform(d: AvdImeDriver) -> None:
    d.set_night_mode(False)
    d.set_pref(grid_style="UNIFORM_6COL", finals_hint=True, english_mode="QWERTY_26", height_portrait_dp=268)
    s = d.open_harness(mode="text", clear=True)
    d.checkpoint("lx17_uniform_light")

    # Type z t g m -> real pinyin "zhong guo" -> Space commits 中国
    d.tap_keys("luanxu17_uniform", ["z", "t", "g", "m"], state=s)
    time.sleep(0.25)
    d.checkpoint("lx17_composing_real_pinyin")

    d.tap_key("luanxu17_uniform", "space", state=s)
    time.sleep(0.2)
    st = d.query_state()
    assert_eq(st.text, "中国", "ztgm + space should commit 中国")

    # Zero-initial: q + l -> 爱
    d.clear_text()
    d.tap_keys("luanxu17_uniform", ["q", "l"], state=s)
    d.tap_key("luanxu17_uniform", "space", state=s)
    time.sleep(0.2)
    st = d.query_state()
    assert_true("爱" in st.text or len(st.text) > 0, f"Zero-initial ql should commit a Chinese char, got {st.text!r}")

    # Dark mode visual checkpoint
    d.set_night_mode(True)
    d.open_harness(mode="text", clear=True)
    d.checkpoint("lx17_uniform_dark")
    d.set_night_mode(False)


def sc_luanxu17_expanded(d: AvdImeDriver) -> None:
    d.set_pref(grid_style="UNIFORM_6COL", finals_hint=True)
    s = d.open_harness(mode="text", clear=True)
    d.tap_keys("luanxu17_uniform", ["h", "l"], state=s)
    time.sleep(0.2)

    # Tap expand button (right edge of candidate bar bottom row)
    cl, ct, cr, cb = d.candidate_bar_bounds(s)
    expand_x = cr - int(22 * s.density)
    expand_y = cb - int(17 * s.density)
    d.tap(expand_x, expand_y, pause_s=0.35)
    d.checkpoint("lx17_expanded_candidates")

    # Tap second candidate cell in 4-column grid (row 0, col 1)
    dl, dt, dr, _ = d.keyboard_deck_bounds(s)
    cell_x = dl + int((dr - dl) * 0.375)
    cell_y = dt + int(24 * s.density)
    d.tap(cell_x, cell_y, pause_s=0.25)
    st = d.query_state()
    assert_true(len(st.text) >= 1, f"Selecting expanded candidate should commit text, got {st.text!r}")


def sc_gestures_flick_longpress(d: AvdImeDriver) -> None:
    d.set_pref(grid_style="UNIFORM_6COL", finals_hint=True)
    s = d.open_harness(mode="text", clear=True)

    # Flick up HP -> "1"
    d.flick_key("luanxu17_uniform", "h", direction="up", state=s)
    assert_eq(d.query_state().text, "1", "Flick up HP should commit 1")

    # Flick down HP -> "+"
    d.flick_key("luanxu17_uniform", "h", direction="down", state=s)
    assert_eq(d.query_state().text, "1+", "Flick down HP should commit +")

    # Flick up MS -> paired quotes “” with cursor inside [1..1]
    d.clear_text()
    d.flick_key("luanxu17_uniform", "m", direction="up", state=s)
    st = d.query_state()
    assert_eq(st.text, "“”", "Flick up MS should commit paired quotes")
    assert_eq((st.sel_start, st.sel_end), (1, 1), "Cursor should sit between paired quotes")

    # Long-press HP ("h", "p", "1", "+", "±") -> slide right across popup -> release
    d.clear_text()
    d.long_press_slide_key(
        layout_name="luanxu17_uniform",
        key_name="h",
        slide_dx_dp=92.0,
        hold_ms=420,
        on_popup_open=lambda: d.checkpoint("longpress_popup_open"),
        on_popup_slide=lambda: d.checkpoint("longpress_popup_slide"),
        state=s,
    )
    st = d.query_state()
    assert_true(st.text in ("p", "1", "+", "±"), f"Long-press slide on HP should commit a popup option, got {st.text!r}")


def sc_luanxu17_split(d: AvdImeDriver) -> None:
    d.set_pref(grid_style="SPLIT_3X3", finals_hint=True)
    s = d.open_harness(mode="text", clear=True)
    d.checkpoint("lx17_split3x3")

    # Tap center punctuation "，" (p0)
    d.tap_key("luanxu17_split", "p0", state=s)
    assert_eq(d.query_state().text, "，", "Split center p0 should commit Chinese comma")

    # Type b + l -> Space commits 白/百
    d.clear_text()
    d.tap_keys("luanxu17_split", ["b", "l"], state=s)
    d.tap_key("luanxu17_split", "space", state=s)
    time.sleep(0.2)
    st = d.query_state()
    assert_true(len(st.text) >= 1, f"Split layout bl + space should commit Chinese text, got {st.text!r}")
    d.set_pref(grid_style="UNIFORM_6COL")


def sc_english_modes(d: AvdImeDriver) -> None:
    d.set_pref(grid_style="UNIFORM_6COL", english_mode="QWERTY_26")
    s = d.open_harness(mode="text", clear=True)

    # Toggle 中/En to enter English 26-key
    d.tap_key("luanxu17_uniform", "lang", state=s, pause_s=0.3)
    d.checkpoint("en_qwerty26")

    d.tap_keys("en_qwerty26", ["h", "i"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    st = d.query_state()
    assert_true("hi" in st.text.lower(), f"EN 26-key 'hi' + space should commit hi, got {st.text!r}")

    # Switch English mode to 9-key T9
    d.set_pref(english_mode="T9_9")
    d.clear_text()
    time.sleep(0.3)
    d.tap_keys("en_t9", ["4", "3", "5", "5", "6"], state=s)
    time.sleep(0.25)
    d.checkpoint("en_t9_composing")

    d.tap_key("en_t9", "space", state=s, pause_s=0.25)
    st = d.query_state()
    assert_true("hello" in st.text.lower(), f"EN T9 43556 + space should commit hello, got {st.text!r}")

    # Toggle back to Luanxu 17
    d.tap_key("en_t9", "lang", state=s, pause_s=0.25)
    d.set_pref(english_mode="QWERTY_26")


def sc_numpad_and_symbols(d: AvdImeDriver) -> None:
    d.set_pref(grid_style="UNIFORM_6COL")
    s = d.open_harness(mode="text", clear=True)

    # Open 9-key numpad via 123
    d.tap_key("luanxu17_uniform", "123", state=s, pause_s=0.3)
    d.checkpoint("numpad9")
    d.tap_keys("numpad9", ["1", "2", "3"], state=s)
    assert_eq(d.query_state().text, "123", "Numpad 1 2 3 should commit 123")

    # Open More Punctuation panel via 符
    d.tap_key("numpad9", "sym", state=s, pause_s=0.35)
    d.checkpoint("symbol_panel")

    # Tap first symbol tile in row 0 col 0 (below 38dp tab bar)
    dl, dt, dr, db = d.keyboard_deck_bounds(s)
    sym_x = dl + int((dr - dl) * (1.0 / 12.0))
    sym_y = dt + int(60 * s.density)
    d.tap(sym_x, sym_y, pause_s=0.25)
    st = d.query_state()
    assert_true(len(st.text) > 3, f"Tapping symbol should append punctuation, got {st.text!r}")


def sc_height_resize(d: AvdImeDriver) -> None:
    d.set_pref(grid_style="UNIFORM_6COL", height_portrait_dp=268)
    s0 = d.open_harness(mode="text", clear=True)
    orig_inset = s0.ime_inset_px

    # Tap "↕ 高度" in idle toolbar (between statusText and ⚙/⌄ on the right)
    cl, ct, cr, cb = d.candidate_bar_bounds(s0)
    resize_btn_x = cr - int(112 * s0.density)
    resize_btn_y = (ct + cb) // 2
    d.tap(resize_btn_x, resize_btn_y, pause_s=0.35)

    # Drag resize bar grip UP by 60dp to increase keyboard height
    s_open = d.query_state()
    grip_x = s_open.screen_w // 2
    grip_y = s_open.screen_h - s_open.ime_inset_px + int(16 * s_open.density)
    d.drag(grip_x, grip_y, grip_x, grip_y - int(60 * s_open.density))
    s_tall = d.query_state()
    d.checkpoint("inline_height_resized")
    assert_true(
        s_tall.height_portrait_dp > 268,
        f"Dragging inline resize bar up should increase configured height, got {s_tall.height_portrait_dp}dp",
    )

    # Tap 重置 button in resize bar (to the left of 完成)
    bar_row_y = s_tall.screen_h - s_tall.ime_inset_px + int(32 * s_tall.density)
    reset_x = s_tall.screen_w - int(96 * s_tall.density)
    d.tap(reset_x, bar_row_y, pause_s=0.35)
    s_reset = d.query_state()
    assert_eq(s_reset.height_portrait_dp, 268, "Reset button should restore default 268dp height")

    # Recompute bar_row_y after height snapped back to 268dp, then tap 完成
    reset_bar_row_y = s_reset.screen_h - s_reset.ime_inset_px + int(32 * s_reset.density)
    done_x = s_reset.screen_w - int(36 * s_reset.density)
    d.tap(done_x, reset_bar_row_y, pause_s=0.35)
    assert_true(abs(d.query_state().ime_inset_px - orig_inset) <= 8, "Closing resize bar should restore original IME inset")

    # Open HeightPreviewActivity visual checkpoint
    d.open_height_preview()
    d.checkpoint("height_preview_activity")


def sc_settings_and_editors(d: AvdImeDriver) -> None:
    d.open_settings()
    d.checkpoint("settings_activity")

    # Numeric editor auto-switches to 9-key numpad
    s_num = d.open_harness(mode="number", clear=True)
    d.tap_keys("numpad9", ["4", "2"], state=s_num)
    assert_eq(d.query_state().text, "42", "Numeric editor should auto-switch to 9-key numpad")

    # Password editor auto-switches to direct-commit English 26-key
    s_pwd = d.open_harness(mode="password", clear=True)
    d.checkpoint("password_direct_en")
    d.tap_keys("en_qwerty26", ["a", "b"], state=s_pwd)
    assert_eq(d.query_state().text, "ab", "Password editor should commit letters directly without RIME composing")


SCENARIOS: Dict[str, Callable[[AvdImeDriver], None]] = {
    "luanxu17_uniform": sc_luanxu17_uniform,
    "luanxu17_expanded": sc_luanxu17_expanded,
    "gestures_flick_longpress": sc_gestures_flick_longpress,
    "luanxu17_split": sc_luanxu17_split,
    "english_modes": sc_english_modes,
    "numpad_and_symbols": sc_numpad_and_symbols,
    "height_resize": sc_height_resize,
    "settings_and_editors": sc_settings_and_editors,
}


def main() -> int:
    parser = argparse.ArgumentParser(description="YaIME AVD E2E & visual-loopback runner")
    parser.add_argument("--serial", default="emulator-5554", help="ADB device serial (default: emulator-5554)")
    parser.add_argument("--scenario", default="all", help=f"Scenario name or 'all' ({', '.join(SCENARIOS)})")
    parser.add_argument("--out-dir", default=None, help="Output directory for screenshots & report")
    parser.add_argument("--skip-install", action="store_true", help="Skip APK reinstall & RIME init wait")
    args = parser.parse_args()

    selected = list(SCENARIOS.keys()) if args.scenario == "all" else [s.strip() for s in args.scenario.split(",")]
    for name in selected:
        if name not in SCENARIOS:
            print(f"Unknown scenario: {name}. Available: {', '.join(SCENARIOS)}", file=sys.stderr)
            return 2

    driver = AvdImeDriver(serial=args.serial, out_dir=Path(args.out_dir) if args.out_dir else None)
    print(f"Artifacts output: {driver.out_dir}")

    if not args.skip_install:
        print("Installing debug APK and activating YaIME ...")
        driver.install_and_activate_yaime()
        driver.open_harness(mode="text", clear=True)
        print("Waiting for RIME dictionary deployment ...")
        driver.wait_for_rime_ready(timeout_s=90.0)
        print("RIME ready.")

    results: List[ScenarioResult] = []
    for name in selected:
        print(f"==> Running scenario: {name}")
        driver.current_scenario_shots = []
        t0 = time.time()
        try:
            SCENARIOS[name](driver)
            res = ScenarioResult(
                name=name,
                passed=True,
                duration_s=time.time() - t0,
                screenshots=list(driver.current_scenario_shots),
            )
            print(f"    [PASS] {name} ({res.duration_s:.1f}s)")
        except Exception as exc:
            # Capture failure screenshot for visual diagnosis
            try:
                driver.checkpoint(f"FAIL_{name}")
            except Exception:
                pass
            res = ScenarioResult(
                name=name,
                passed=False,
                duration_s=time.time() - t0,
                error=str(exc),
                screenshots=list(driver.current_scenario_shots),
            )
            print(f"    [FAIL] {name}: {exc}", file=sys.stderr)
        results.append(res)

    log_path, crash_markers = driver.collect_diagnostics()
    report_path = driver.write_report(results, crash_markers)
    print(f"\nReport: {report_path}")
    print(f"Diagnostics: {log_path}")

    all_ok = all(r.passed for r in results) and not crash_markers
    return 0 if all_ok else 1


if __name__ == "__main__":
    sys.exit(main())
