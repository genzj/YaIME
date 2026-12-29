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
import re
import struct
import sys
import time
import zlib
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


def _png_region_mean_luma(png_path: Path, x0: int, y0: int, x1: int, y1: int) -> float:
    """Decode an 8-bit RGB/RGBA PNG using Python stdlib and return mean relative luma [0..255] in [x0:x1, y0:y1]."""
    data = png_path.read_bytes()
    assert data[:8] == b"\x89PNG\r\n\x1a\n", f"Invalid PNG header in {png_path}"
    pos = 8
    width = height = bit_depth = color_type = 0
    idat_chunks: List[bytes] = []
    while pos < len(data):
        length, ctype = struct.unpack(">I4s", data[pos : pos + 8])
        chunk = data[pos + 8 : pos + 8 + length]
        pos += 12 + length
        if ctype == b"IHDR":
            width, height, bit_depth, color_type = struct.unpack(">IIBB", chunk[:10])
        elif ctype == b"IDAT":
            idat_chunks.append(chunk)
        elif ctype == b"IEND":
            break
    assert bit_depth == 8 and color_type in (2, 6), f"Unsupported PNG format depth={bit_depth} color={color_type}"
    bpp = 4 if color_type == 6 else 3
    stride = width * bpp
    raw = zlib.decompress(b"".join(idat_chunks))

    rx0 = max(0, min(width - 1, x0))
    rx1 = max(rx0 + 1, min(width, x1))
    ry0 = max(0, min(height - 1, y0))
    ry1 = max(ry0 + 1, min(height, y1))

    prev = bytearray(stride)
    total_luma = 0.0
    count = 0
    offset = 0
    for y in range(ry1):
        ftype = raw[offset]
        offset += 1
        row = bytearray(raw[offset : offset + stride])
        offset += stride
        if ftype == 1:
            for i in range(bpp, stride):
                row[i] = (row[i] + row[i - bpp]) & 0xFF
        elif ftype == 2:
            for i in range(stride):
                row[i] = (row[i] + prev[i]) & 0xFF
        elif ftype == 3:
            for i in range(stride):
                left = row[i - bpp] if i >= bpp else 0
                row[i] = (row[i] + ((left + prev[i]) >> 1)) & 0xFF
        elif ftype == 4:
            for i in range(stride):
                a = row[i - bpp] if i >= bpp else 0
                b = prev[i]
                c = prev[i - bpp] if i >= bpp else 0
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                pr = a if (pa <= pb and pa <= pc) else (b if pb <= pc else c)
                row[i] = (row[i] + pr) & 0xFF
        if y >= ry0:
            for x in range(rx0, rx1, 4):
                idx = x * bpp
                total_luma += 0.2126 * row[idx] + 0.7152 * row[idx + 1] + 0.0722 * row[idx + 2]
                count += 1
        prev = row
    return total_luma / max(1, count)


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

    # Flick up HP -> "？"
    d.flick_key("luanxu17_uniform", "h", direction="up", state=s)
    assert_eq(d.query_state().text, "？", "Flick up HP should commit ？")

    # Flick down HP -> "+"
    d.flick_key("luanxu17_uniform", "h", direction="down", state=s)
    assert_eq(d.query_state().text, "？+", "Flick down HP should commit +")

    # Flick up MS -> paired quotes “” with cursor inside [1..1]
    d.clear_text()
    d.flick_key("luanxu17_uniform", "m", direction="up", state=s)
    st = d.query_state()
    assert_eq(st.text, "“”", "Flick up MS should commit paired quotes")
    assert_eq((st.sel_start, st.sel_end), (1, 1), "Cursor should sit between paired quotes")

    # Long-press HP (2D cross: UP='？', DOWN='+', RIGHT 2x3=[h p a]/[H P A]) -> slide right to 'p'
    d.clear_text()
    d.long_press_slide_key(
        layout_name="luanxu17_uniform",
        key_name="h",
        slide_dx_dp=104.0,
        slide_dy_dp=-18.0,
        hold_ms=420,
        on_popup_open=lambda: d.checkpoint("longpress_popup_open"),
        on_popup_slide=lambda: d.checkpoint("longpress_popup_slide"),
        state=s,
    )
    st = d.query_state()
    assert_true(st.text in ("h", "p", "a", "H", "P", "A", "？", "+"), f"Long-press slide on HP should commit a popup option, got {st.text!r}")

    # Issue #40: verify T9 digits (Sh=1..T=0), ×/÷, pairs, and NR='#', Q~='～', G='@', CF='<', T='>'
    d.clear_text()
    for k in ("s", "z", "b", "d", "y", "w", "q", "g", "f", "t"):
        d.flick_key("luanxu17_uniform", k, direction="up", state=s)
    assert_eq(d.query_state().text, "1234567890", "Issue #40: T9 flick-up digits must commit 1234567890")

    d.clear_text()
    for k in ("h", "s", "z", "b", "n", "q", "g", "f", "t"):
        d.flick_key("luanxu17_uniform", k, direction="down", state=s)
    assert_eq(d.query_state().text, "+-×÷#～@<>", "Issue #40: flick-down ops and symbols must commit +-×÷#～@<>")

    d.clear_text()
    for k in ("h", "l", "x", "j"):
        d.flick_key("luanxu17_uniform", k, direction="up", state=s)
    assert_eq(d.query_state().text, "？！：；", "Issue #40: adjacent flick-up pairs must commit ？！：；")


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
    d.set_pref(grid_style="UNIFORM_6COL", english_mode="QWERTY_26", english_auto_cap=False)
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
    d.set_pref(english_mode="QWERTY_26", english_auto_cap=True)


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

    # Long-press 中/En key and select "↕ 高度调节" (right option in floating menu)
    d.long_press_slide_key(
        "luanxu17_uniform",
        "lang",
        slide_dx_dp=20.0,
        hold_ms=420,
        state=s0,
    )
    time.sleep(0.25)

    # Drag resize bar grip UP by 60dp to increase keyboard height
    s_open = d.query_state()
    assert_true(
        s_open.ime_inset_px > orig_inset + int(20 * s0.density),
        f"Long-pressing lang key -> height resize should expand IME inset (orig={orig_inset}, now={s_open.ime_inset_px})",
    )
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

    # Open HeightPreviewActivity (always shows the real YaIME with its inline resize bar atop)
    d.open_height_preview()
    d.checkpoint("height_preview_activity")

    # Test interactive input box and 4-mode switcher (Text, URL, Email, Number — no Password)
    assert_true(d.tap_ui_text("URL", pause_s=0.6), "Should find and tap 'URL' mode button in HeightPreviewActivity")
    assert_true(d.ime_input_shown(), "Real IME should stay open in 'URL' mode")
    d.checkpoint("height_preview_url_ime")

    assert_true(d.tap_ui_text("邮箱", pause_s=0.6), "Should switch test box to '邮箱' mode")
    d.checkpoint("height_preview_email_ime")

    assert_true(d.tap_ui_text("数字", pause_s=0.6), "Should switch test box to '数字' mode")
    d.checkpoint("height_preview_number_ime")

    assert_true(d.tap_ui_text("收起键盘", pause_s=0.6), "Should tap '收起键盘' to dismiss the real keyboard cleanly")
    d.checkpoint("height_preview_collapsed_back")


def sc_settings_and_editors(d: AvdImeDriver) -> None:
    d.open_settings()
    d.checkpoint("settings_activity")

    # Visual checkpoint of system App Info showing the YaIME adaptive launcher icon
    d.shell("am", "start", "-a", "android.settings.APPLICATION_DETAILS_SETTINGS", "-d", "package:info.genzj.yaime")
    time.sleep(1.2)
    d.checkpoint("yaime_app_info_icon")

    # Numeric editor auto-switches to 9-key numpad
    s_num = d.open_harness(mode="number", clear=True)
    d.tap_keys("numpad9", ["4", "2"], state=s_num)
    assert_eq(d.query_state().text, "42", "Numeric editor should auto-switch to 9-key numpad")

    # Password editor auto-switches to direct-commit English 26-key
    s_pwd = d.open_harness(mode="password", clear=True)
    d.checkpoint("password_direct_en")
    d.tap_keys("en_qwerty26", ["a", "b"], state=s_pwd)
    assert_eq(d.query_state().text, "ab", "Password editor should commit letters directly without RIME composing")

    # Verify YaIME's subtype declares isAsciiCapable=true and stays active under IME_FLAG_FORCE_ASCII
    ime_dump = d.shell("dumpsys", "input_method", check=False)
    yaime_block_match = re.search(
        r"mId=info\.genzj\.yaime/\.ime\.YaImeService\b.*?(?=\n\s*InputMethod #\d+:|\Z)",
        ime_dump,
        re.DOTALL,
    )
    assert_true(yaime_block_match is not None, "dumpsys input_method should list YaIME service")
    yaime_block = yaime_block_match.group(0)
    assert_true(
        "mSubtypeLocale=zh_CN" in yaime_block and "mIsAsciiCapable=true" in yaime_block,
        f"YaIME zh_CN subtype should declare mIsAsciiCapable=true; got:\n{yaime_block[-400:]}",
    )

    s_ascii = d.open_harness(mode="password_force_ascii", clear=True)
    d.checkpoint("password_force_ascii_yaime")
    post_ascii_dump = d.shell("dumpsys", "input_method", check=False)
    assert_true(
        "mCurMethodId=info.genzj.yaime/.ime.YaImeService" in post_ascii_dump,
        "IME_FLAG_FORCE_ASCII editor should keep YaIME active instead of falling back to another IME",
    )
    d.tap_keys("en_qwerty26", ["x", "y"], state=s_ascii)
    assert_eq(d.query_state().text, "xy", "IME_FLAG_FORCE_ASCII password editor should commit ASCII letters directly")


def sc_uri_pinyin_switch(d: AvdImeDriver) -> None:
    """Issue #28 regression test:
    - URI/URL address bar stays in Luanxu 17 Pinyin by default (no forced switch to English).
    - Switching to English in URI ignores EN T9 preference and uses QWERTY 26-key.
    - Inline literal token direct-commit lets 'https://www.test.com' commit with no candidates,
      no trailing space, no auto-capitalization, and single-tap Search/Go submission.
    - Opening 符 in URI or EMAIL auto-switches to and scrolls to the '网络' tab.
    - EMAIL still auto-switches to direct-commit English 26-key.
    """
    d.set_pref(grid_style="UNIFORM_6COL", finals_hint=True, english_mode="QWERTY_26", english_auto_cap=True, height_portrait_dp=268)
    d.open_harness(mode="text", clear=True)

    # 1. Focus URI editor -> stays in Luanxu 17 Pinyin by default
    s_uri = d.open_harness(mode="uri", clear=True)
    d.checkpoint("uri_01_stays_luanxu17")
    d.tap_keys("luanxu17_uniform", ["z", "t", "g", "m"], state=s_uri)
    time.sleep(0.25)
    d.tap_key("luanxu17_uniform", "space", state=s_uri, pause_s=0.25)
    assert_eq(
        d.query_state().text,
        "中国",
        "URI editor should stay in Luanxu 17 Pinyin and compose Chinese directly",
    )

    # 2. Clear and manually switch to English in URI -> type https://www.test.com
    d.clear_text()
    d.tap_key("luanxu17_uniform", "lang", state=s_uri, pause_s=0.35)
    d.checkpoint("uri_02_en_qwerty_no_autocap")
    d.tap_keys("en_qwerty26", ["h", "t", "t", "p", "s"], state=s_uri)
    d.flick_key("en_qwerty26", "k", direction="down", state=s_uri)  # ':'
    d.flick_key("en_qwerty26", "g", direction="down", state=s_uri)  # '/'
    d.flick_key("en_qwerty26", "g", direction="down", state=s_uri)  # '/'
    d.tap_keys("en_qwerty26", ["w", "w", "w"], state=s_uri)
    d.tap_key("en_qwerty26", "period", state=s_uri)
    d.tap_keys("en_qwerty26", ["t", "e", "s", "t"], state=s_uri)
    d.tap_key("en_qwerty26", "period", state=s_uri)
    d.tap_keys("en_qwerty26", ["c", "o", "m"], state=s_uri)
    time.sleep(0.25)
    assert_eq(
        d.query_state().text,
        "https://www.test.com",
        "URI inline direct-commit should produce exact 'https://www.test.com' without caps or trailing space",
    )
    d.checkpoint("uri_03_inline_url_typed")

    # Single Enter/Search tap should immediately submit IME_ACTION_SEARCH (com is NOT composing)
    d.tap_key("en_qwerty26", "enter", state=s_uri, pause_s=0.3)
    assert_eq(
        d.query_state().last_submitted_text,
        "https://www.test.com",
        "Single Enter tap after inline direct-commit 'com' must submit search action immediately",
    )

    # 3. Open 符 in URI -> auto-selects and scrolls to '网络' tab (visual loopback: Light)
    d.tap_key("en_qwerty26", "sym", state=s_uri, pause_s=0.4)
    d.checkpoint("uri_04_web_symbols_light")

    # Tap row 0 col 0 ('https://') from '网络' tab (single-shot closes panel)
    d.clear_text()
    dl, dt, dr, db = d.keyboard_deck_bounds(s_uri)
    d.tap(dl + int((dr - dl) * (1.0 / 6.0)), dt + int(60 * s_uri.density), pause_s=0.3)
    assert_eq(d.query_state().text, "https://", "Tapping first '网络' chip should commit 'https://'")

    # 4. EN T9 preference is ignored in URI and EMAIL (forced EN 26-key)
    d.set_pref(english_mode="T9_9")
    s_email = d.open_harness(mode="email", clear=True)
    d.checkpoint("email_01_forced_qwerty26")
    d.tap_keys("en_qwerty26", ["a", "b"], state=s_email)
    assert_eq(d.query_state().text, "ab", "Email editor must auto-switch to direct-commit EN 26-key even when T9 is preferred")

    # Dark mode visual checkpoint of '网络' tab auto-selected in EMAIL
    d.set_night_mode(True)
    time.sleep(0.5)
    d.tap_key("en_qwerty26", "sym", state=s_email, pause_s=0.45)
    d.checkpoint("email_02_web_symbols_dark")
    # Return button closes panel
    d.tap(dl + int((dr - dl) * 0.2), db - int(22 * s_email.density), pause_s=0.3)
    d.set_night_mode(False)
    time.sleep(0.4)

    # Switch back to Luanxu 17 and restore QWERTY_26 default
    d.set_pref(english_mode="QWERTY_26")
    d.tap_key("en_qwerty26", "lang", state=s_email, pause_s=0.3)
    d.open_harness(mode="text", clear=True)


def sc_en_enter_backspace_space(d: AvdImeDriver) -> None:
    """Regression tests for Bugs #2, #3, and #9 (English Enter, Backspace, and out-of-dict Space)."""
    d.set_pref(grid_style="UNIFORM_6COL", english_mode="QWERTY_26", english_auto_cap=False, height_portrait_dp=268)
    s = d.open_harness(mode="text", clear=True)
    # Switch to English 26-key
    d.tap_key("luanxu17_uniform", "lang", state=s, pause_s=0.3)

    # Bug #2a: out-of-dict word 'hai' + Enter -> exact 'hai' (never 'hailhai')
    d.tap_keys("en_qwerty26", ["h", "a", "i"], state=s)
    d.tap_key("en_qwerty26", "enter", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "hai", "Bug #2a: EN 'hai' + Enter must commit literal 'hai'")

    # Bug #2b: in-dict word 'go' + Enter -> exact 'go' (never 'gogo')
    d.clear_text()
    d.tap_keys("en_qwerty26", ["g", "o"], state=s)
    d.tap_key("en_qwerty26", "enter", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "go", "Bug #2b: EN 'go' + Enter must commit literal 'go'")

    # Bug #3: 'a' + Backspace -> empty '' (never 'A1')
    d.clear_text()
    d.tap_key("en_qwerty26", "a", state=s)
    d.tap_key("en_qwerty26", "backspace", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "", "Bug #3: EN 'a' + Backspace must clear composing to ''")

    # Bug #9: out-of-dict word 'asdfg' + Space -> literal 'asdfg '
    d.clear_text()
    d.tap_keys("en_qwerty26", ["a", "s", "d", "f", "g"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "asdfg ", "Bug #9: EN out-of-dict 'asdfg' + Space must commit literal 'asdfg '")

    # Also verify 'hai' + Space commits 'hai ' cleanly
    d.clear_text()
    d.tap_keys("en_qwerty26", ["h", "a", "i"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "hai ", "Bug #9: EN 'hai' + Space must commit literal 'hai '")

    # Switch back to Luanxu 17
    d.tap_key("en_qwerty26", "lang", state=s, pause_s=0.25)
    d.set_pref(english_auto_cap=True)


def sc_en_oov_candidate_tap(d: AvdImeDriver) -> None:
    """Verify out-of-dict and capitalized English words appear in the candidate strip and commit on tap."""
    d.set_pref(grid_style="UNIFORM_6COL", english_mode="QWERTY_26", english_auto_cap=False, height_portrait_dp=268)
    s = d.open_harness(mode="text", clear=True)
    d.tap_key("luanxu17_uniform", "lang", state=s, pause_s=0.3)

    cl, ct, cr, cb = d.candidate_bar_bounds(s)
    cand_y = cb - int(17 * s.density)

    # 1. Completely out-of-dict proper noun 'Jacky' -> candidate 0 is 'Jacky' -> tap commits 'Jacky '
    d.tap_key("en_qwerty26", "shift", state=s, pause_s=0.12)
    d.tap_keys("en_qwerty26", ["j", "a", "c", "k", "y"], state=s)
    time.sleep(0.25)
    d.checkpoint("en_oov_jacky_candidate")
    d.tap(cl + int(36 * s.density), cand_y, pause_s=0.25)
    assert_eq(d.query_state().text, "Jacky ", "Tapping OOV candidate 'Jacky' must commit 'Jacky '")

    # 2. Prefix OOV word 'hai' (has completions hail/hair/...) -> candidate 0 is 'hai' -> tap commits 'hai '
    d.clear_text()
    d.tap_keys("en_qwerty26", ["h", "a", "i"], state=s)
    time.sleep(0.25)
    d.checkpoint("en_oov_hai_candidate")
    d.tap(cl + int(24 * s.density), cand_y, pause_s=0.25)
    assert_eq(d.query_state().text, "hai ", "Tapping prefix OOV candidate 'hai' must commit 'hai '")

    # 3. Capitalized dictionary word 'Hello' -> candidate 0 is 'Hello' -> tap commits 'Hello '
    d.clear_text()
    d.tap_key("en_qwerty26", "shift", state=s, pause_s=0.12)
    d.tap_keys("en_qwerty26", ["h", "e", "l", "l", "o"], state=s)
    time.sleep(0.25)
    d.checkpoint("en_cap_hello_candidate")
    d.tap(cl + int(34 * s.density), cand_y, pause_s=0.25)
    assert_eq(d.query_state().text, "Hello ", "Tapping capitalized candidate 'Hello' must commit 'Hello '")

    # 4. Single-letter word 'I' -> candidate 0 is 'I' -> tap commits 'I '
    d.clear_text()
    d.tap_key("en_qwerty26", "shift", state=s, pause_s=0.12)
    d.tap_key("en_qwerty26", "i", state=s, pause_s=0.25)
    d.tap(cl + int(16 * s.density), cand_y, pause_s=0.25)
    assert_eq(d.query_state().text, "I ", "Tapping single-letter candidate 'I' must commit 'I '")

    # Switch back to Luanxu 17
    d.tap_key("en_qwerty26", "lang", state=s, pause_s=0.25)
    d.set_pref(english_auto_cap=True)


def sc_en_shift_capslock_led(d: AvdImeDriver) -> None:
    """Regression test for Bug #4 (Shift single-cap, double-tap CapsLock, long-press CapsLock, LED)."""
    d.set_pref(grid_style="UNIFORM_6COL", english_mode="QWERTY_26", english_auto_cap=False, height_portrait_dp=268)
    s = d.open_harness(mode="text", clear=True)
    d.tap_key("luanxu17_uniform", "lang", state=s, pause_s=0.3)

    # Single-press Shift + a + n + Space -> 'An ' (NOT 'AN ')
    d.tap_key("en_qwerty26", "shift", state=s, pause_s=0.12)
    d.tap_keys("en_qwerty26", ["a", "n"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "An ", "Bug #4: Short-press Shift + a + n must produce 'An '")

    # Double-tap Shift -> CapsLock ON (LED lit) -> 'AN '
    d.clear_text()
    d.tap_key("en_qwerty26", "shift", state=s, pause_s=0.05)
    d.tap_key("en_qwerty26", "shift", state=s, pause_s=0.2)
    d.checkpoint("en_capslock_led_on")
    d.tap_keys("en_qwerty26", ["a", "n"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "AN ", "Bug #4: Double-tap Shift must enable CapsLock ('AN ')")

    # Tap Shift once to exit CapsLock
    d.tap_key("en_qwerty26", "shift", state=s, pause_s=0.2)
    d.checkpoint("en_capslock_led_off")

    # Long-press Shift -> CapsLock ON -> 'AN '
    d.clear_text()
    d.long_press_key("en_qwerty26", "shift", hold_ms=420, state=s)
    d.tap_keys("en_qwerty26", ["a", "n"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "AN ", "Bug #4: Long-press Shift must enable CapsLock ('AN ')")

    # Exit CapsLock & return to Luanxu 17
    d.tap_key("en_qwerty26", "shift", state=s, pause_s=0.15)
    d.tap_key("en_qwerty26", "lang", state=s, pause_s=0.25)
    d.set_pref(english_auto_cap=True)


def sc_lx17_longpress_26_letters(d: AvdImeDriver) -> None:
    """Regression test for Bug #5 (long-press a, A, e, i, v in Luanxu 17 mode) using 2D cross popup."""
    d.set_pref(grid_style="UNIFORM_6COL", finals_hint=True, height_portrait_dp=268)
    s = d.open_harness(mode="text", clear=True)

    # Long-press HP (left edge -> RIGHT 2x3 wing: top [h, p, a], bottom [H, P, A])
    # Col 2 ('a'/'A') sits around dx=+150dp, top row dy=-20dp ('a'), bottom row dy=+20dp ('A')
    d.long_press_slide_key(
        layout_name="luanxu17_uniform",
        key_name="h",
        slide_dx_dp=150.0,
        slide_dy_dp=-20.0,
        hold_ms=420,
        on_popup_open=lambda: d.checkpoint("lx17_hp_longpress_letters"),
        state=s,
    )
    assert_eq(d.query_state().text, "a", "Bug #5: Long-press HP should allow selecting 'a'")

    # Slide right-down to bottom row col 2 ('A') — much shorter than old 1D 226dp slide!
    d.long_press_slide_key(
        layout_name="luanxu17_uniform",
        key_name="h",
        slide_dx_dp=150.0,
        slide_dy_dp=20.0,
        hold_ms=420,
        state=s,
    )
    assert_eq(d.query_state().text, "aA", "Bug #5: Long-press HP should allow selecting uppercase 'A'")


def sc_lx17_backspace_enter_space_switch(d: AvdImeDriver) -> None:
    """Regression tests for Bugs #6, #7, and #8 (Luanxu 17 Backspace cancel, Space long-press switch, Enter raw commit)."""
    d.set_pref(grid_style="UNIFORM_6COL", finals_hint=True, english_mode="QWERTY_26", english_auto_cap=False, height_portrait_dp=268)
    s = d.open_harness(mode="text", clear=True)

    # Bug #6: H L Sh JK ('haishi') + 4x Backspace -> empty '' (never '还')
    d.tap_keys("luanxu17_uniform", ["h", "l", "s", "j"], state=s)
    for _ in range(4):
        d.tap_key("luanxu17_uniform", "backspace", state=s, pause_s=0.16)
    time.sleep(0.2)
    assert_eq(d.query_state().text, "", "Bug #6: 4x Backspace after 'hlsj' must cancel composition cleanly to ''")

    # Bug #8: Zh T W Sh ('中文') + Enter -> literal 'ztws' (never '中文ztws')
    d.clear_text()
    d.tap_keys("luanxu17_uniform", ["z", "t", "w", "s"], state=s)
    d.tap_key("luanxu17_uniform", "enter", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "ztws", "Bug #8: Pinyin 'ztws' + Enter must commit only 'ztws' (not '中文ztws')")

    # Dedicated language key switches Luanxu 17 -> English -> Luanxu 17 (Space long-press repeats spaces per Issue #38)
    d.clear_text()
    d.tap_key("luanxu17_uniform", "lang", state=s, pause_s=0.3)
    d.checkpoint("lang_tap_to_en")
    d.tap_keys("en_qwerty26", ["h", "i"], state=s)
    d.tap_key("en_qwerty26", "enter", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "hi", "Tapping lang key in Luanxu 17 must switch to English")

    d.clear_text()
    d.tap_key("en_qwerty26", "lang", state=s, pause_s=0.3)
    d.tap_keys("luanxu17_uniform", ["z", "t", "g", "m"], state=s)
    d.tap_key("luanxu17_uniform", "space", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "中国", "Tapping lang key in English must switch back to Luanxu 17")

    d.set_pref(english_auto_cap=True)


def sc_pinyin_disambiguation(d: AvdImeDriver) -> None:
    """Regression test for Bug #1 (Pinyin candidate selector UI for ambiguous combinations like MS+WZ, NR+NR).
    Under Issue #27 Route 2, host EditText previews the live top candidate while CandidateBarView
    shows the real-pinyin disambiguation pills."""
    d.set_pref(grid_style="UNIFORM_6COL", finals_hint=True, height_portrait_dp=268)
    s = d.open_harness(mode="text", clear=True)

    se_chars = ("色", "瑟", "涩", "塞", "啬", "穑")
    me_chars = ("么", "嚒", "庅")

    # MS + WZ ('mw') -> pinyin candidates ['se', 'me'] (or ['me', 'se'] after userdb learning)
    # Tapping second pill switches the inline top-candidate preview and Space commits a matching character
    d.tap_keys("luanxu17_uniform", ["m", "w"], state=s)
    time.sleep(0.25)
    initial_mw = d.query_state().text
    assert_true(
        initial_mw in se_chars or initial_mw in me_chars,
        f"Bug #1 (Route 2): MS+WZ inline composing preview should be a se/me char, got {initial_mw!r}",
    )
    d.checkpoint("pinyin_selector_mw")

    cl, ct, cr, cb = d.candidate_bar_bounds(s)
    # Top pinyin pill row is ~25dp tall; pill 0 starts at ~8dp (~48dp wide), pill 1 sits around ~82dp
    pill1_x = cl + int(82 * s.density)
    pill_y = ct + int(12 * s.density)
    d.tap(pill1_x, pill_y, pause_s=0.25)
    expected_mw_chars = me_chars if initial_mw in se_chars else se_chars
    filtered_mw = d.query_state().text
    assert_true(
        filtered_mw in expected_mw_chars,
        f"Bug #1 (Route 2): Tapping pill 1 for MS+WZ should switch inline preview to {expected_mw_chars}, got {filtered_mw!r}",
    )
    d.checkpoint("pinyin_selector_mw_me_filtered")

    d.tap_key("luanxu17_uniform", "space", state=s, pause_s=0.25)
    mw_committed = d.query_state().text
    assert_true(
        mw_committed in expected_mw_chars,
        f"Bug #1: Selecting alternate pinyin pill for MS+WZ should commit one of {expected_mw_chars}, got {mw_committed!r}",
    )

    ran_chars = ("然", "染", "燃", "冉", "髯")
    nan_chars = ("难", "男", "南", "楠", "喃")

    # NR + NR ('nn') -> pinyin candidates ['ran', 'nan'] (or ['nan', 'ran']) -> tap second pill -> Space commits matching char
    d.clear_text()
    d.tap_keys("luanxu17_uniform", ["n", "n"], state=s)
    time.sleep(0.25)
    initial_nn = d.query_state().text
    assert_true(
        initial_nn in ran_chars or initial_nn in nan_chars,
        f"Bug #1 (Route 2): NR+NR inline composing preview should be a ran/nan char, got {initial_nn!r}",
    )
    d.checkpoint("pinyin_selector_nn")

    # Pill 0 ('ran'/'nan') is ~54dp wide, so pill 1 center sits around ~90dp
    d.tap(cl + int(90 * s.density), pill_y, pause_s=0.25)
    expected_nn_chars = nan_chars if initial_nn in ran_chars else ran_chars
    filtered_nn = d.query_state().text
    assert_true(
        filtered_nn in expected_nn_chars,
        f"Bug #1 (Route 2): Tapping pill 1 for NR+NR should switch inline preview to {expected_nn_chars}, got {filtered_nn!r}",
    )
    d.checkpoint("pinyin_selector_nn_nan_filtered")
    d.tap_key("luanxu17_uniform", "space", state=s, pause_s=0.25)
    st = d.query_state()
    assert_true(
        st.text in expected_nn_chars,
        f"Bug #1: Selecting alternate pill for NR+NR should commit one of {expected_nn_chars}, got {st.text!r}",
    )


def sc_lx17_multichar_backspace_syllables(d: AvdImeDriver) -> None:
    """Regression test for GitHub Issue #1: multi-char Luanxu 17 BackSpace syllable & single-char candidates."""
    d.set_pref(grid_style="UNIFORM_6COL", finals_hint=True, height_portrait_dp=268)
    s = d.open_harness(mode="text", clear=True)
    cl, ct, cr, cb = d.candidate_bar_bounds(s)
    expand_x = cr - int(22 * s.density)
    expand_y = cb - int(17 * s.density)

    # 1. Single initial key 'b' should show initial hint 'b' (no 16 b* disambiguation pills)
    d.tap_key("luanxu17_uniform", "b", state=s, pause_s=0.25)
    d.checkpoint("issue1_single_key_b")
    d.tap_key("luanxu17_uniform", "backspace", state=s, pause_s=0.2)

    # 2. Type bdhbsm (bu hao shuo), then press BackSpace once -> bdhbs
    #    Must NOT show spurious b* syllable pills (bei/ben/bai/...) and MUST keep single chars (不/部/步/...)
    d.tap_keys("luanxu17_uniform", ["b", "d", "h", "b", "s", "m"], state=s)
    time.sleep(0.25)
    d.checkpoint("issue1_bdhbsm_before_bs")

    d.tap_key("luanxu17_uniform", "backspace", state=s, pause_s=0.25)
    d.checkpoint("issue1_bdhbs_after_bs")

    # Open expanded candidate grid to visually confirm single chars (不, 部, 步, ...) are present
    d.tap(expand_x, expand_y, pause_s=0.35)
    d.checkpoint("issue1_bdhbs_expanded_single_chars")

    # Collapse back and commit top candidate with Space -> 不好说
    d.tap(expand_x, expand_y, pause_s=0.25)
    d.tap_key("luanxu17_uniform", "space", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "不好说", "Issue #1: bdhbsm + BackSpace + Space should commit '不好说'")

    # 3. Ambiguous multi-char + BackSpace: hlsj (hai/pai + shi) -> BackSpace -> hls
    #    Must show only ['hai', 'pai'] pills (not 35 h*/p* pills) + trailing 'sh' hint in CandidateBarView;
    #    under Route 2, EditText shows the live top candidate and tapping pill 1 switches reading.
    d.clear_text()
    d.tap_keys("luanxu17_uniform", ["h", "l", "s", "j"], state=s)
    d.tap_key("luanxu17_uniform", "backspace", state=s, pause_s=0.25)
    d.checkpoint("issue1_hls_after_bs")
    hai_chars = ("还", "海", "孩", "害", "亥", "骇", "氦", "骸")
    pai_chars = ("拍", "排", "派", "牌", "徘", "迫", "湃")
    before_pill_text = d.query_state().text
    assert_true(
        len(before_pill_text) >= 1 and (before_pill_text[0] in hai_chars or before_pill_text[0] in pai_chars),
        f"Issue #1 (Route 2): hlsj + BackSpace inline preview should start with a hai/pai char, got {before_pill_text!r}",
    )

    pill_y = ct + int(12 * s.density)
    d.tap(cl + int(82 * s.density), pill_y, pause_s=0.25)
    d.checkpoint("issue1_hls_alt_pill_filtered")
    d.tap_key("luanxu17_uniform", "space", state=s, pause_s=0.25)
    st = d.query_state()
    expected_alt = pai_chars if before_pill_text[0] in hai_chars else hai_chars
    assert_true(
        len(st.text) >= 1 and st.text[0] in expected_alt,
        f"Issue #1: Tapping alternate pill after hlsj+BackSpace (before={before_pill_text!r}) should commit alternate reading, got {st.text!r}",
    )


def sc_lx17_composing_ui_feedback(d: AvdImeDriver) -> None:
    """
    Verifies Luanxu 17 composing UX under Issue #27 Route 2:
    1. T Y Sh MS ('tysm') previews top candidate ('听说') inline in EditText while CandidateBarView
       shows pills [ting][teng] | shuo.
    2. Backspace ('tysm' -> 'tys' -> 'ty' -> 't' -> '') updates CandidateBarView immediately
       (ting shuo -> ting [sh] -> ting -> t) and keeps EditText showing the live top candidate.
    3. Tapping alternate pill ('teng') updates EditText inline preview to the 'teng' top candidate
       and retains 'teng' across Backspace until the leading pair is deleted.
    4. Selecting single char '听' from 'tysm' previews '听说' (confirmedPrefix '听' + top '说',
       never raw '听sm'), while CandidateBarView shows '[听] shuo'; Backspace reverts cleanly.
    5. Unambiguous odd-length Backspace ('bdhbsm' -> 'bdhbs') and Dark mode visual contrast.
    """
    d.set_night_mode(False)
    d.set_pref(grid_style="UNIFORM_6COL", finals_hint=True, english_mode="QWERTY_26", height_portrait_dp=268)
    s = d.open_harness(mode="text", clear=True)
    cl, ct, cr, cb = d.candidate_bar_bounds(s)
    pill_y = ct + int(12 * s.density)
    cand_y = ct + int(41 * s.density)

    # 1. Type T Y Sh MS -> EditText previews '听说', top bar shows [ting][teng] | shuo
    d.tap_keys("luanxu17_uniform", ["t", "y", "s", "m"], state=s)
    time.sleep(0.25)
    assert_eq(d.query_state().text, "听说", "Route 2: tysm composing EditText should preview '听说'")
    d.checkpoint("composing_tysm_light")

    # 2. Backspace once -> 'tys' -> EditText keeps top completion '听说', top bar updates to [ting][teng] | [sh]
    d.tap_key("luanxu17_uniform", "backspace", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "听说", "Route 2 (Option B): tysm + Backspace previews top completion '听说'")
    d.checkpoint("composing_tys_after_bs_light")

    # 3. Backspace again -> 'ty' -> single ting/teng char; Backspace -> 't' -> single-key completion char; Backspace -> ''
    d.tap_key("luanxu17_uniform", "backspace", state=s, pause_s=0.25)
    ty_preview = d.query_state().text
    assert_true(len(ty_preview) >= 1 and not ty_preview.isascii(), f"Route 2: ty should preview Hanzi candidate, got {ty_preview!r}")
    d.checkpoint("composing_ty_after_2bs_light")

    d.tap_key("luanxu17_uniform", "backspace", state=s, pause_s=0.25)
    t_preview = d.query_state().text
    assert_true(len(t_preview) >= 1 and not t_preview.isascii(), f"Route 2 (Option B): single 't' should preview Hanzi candidate, got {t_preview!r}")
    d.tap_key("luanxu17_uniform", "backspace", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "", "t + Backspace must clear composing text")

    # 4. Type T Y Sh MS, tap 2nd pill ('teng') -> EditText switches to 'teng' top candidate (not '听说'),
    #    retains 'teng' across Backspace until deleting into first syllable.
    d.tap_keys("luanxu17_uniform", ["t", "y", "s", "m"], state=s)
    time.sleep(0.25)
    d.tap(cl + int(84 * s.density), pill_y, pause_s=0.25)
    teng_preview = d.query_state().text
    assert_true(
        len(teng_preview) >= 1 and teng_preview != "听说" and not teng_preview.isascii(),
        f"Route 2: Selecting 'teng' pill on tysm should preview a 'teng' Hanzi candidate, got {teng_preview!r}",
    )
    d.checkpoint("composing_tysm_teng_pill_light")

    d.tap_key("luanxu17_uniform", "backspace", state=s, pause_s=0.25)
    teng_tys_preview = d.query_state().text
    assert_true(
        len(teng_tys_preview) >= 1 and teng_tys_preview != "听说" and not teng_tys_preview.isascii(),
        f"Route 2: Backspace after selecting 'teng' must retain 'teng' filter, got {teng_tys_preview!r}",
    )
    d.checkpoint("composing_tys_teng_retained_after_bs_light")

    d.tap_key("luanxu17_uniform", "backspace", state=s, pause_s=0.25)
    teng_ty_preview = d.query_state().text
    assert_true(
        len(teng_ty_preview) >= 1 and not teng_ty_preview.isascii(),
        f"Route 2: Second Backspace after selecting 'teng' must still preview Hanzi, got {teng_ty_preview!r}",
    )

    d.tap_key("luanxu17_uniform", "backspace", state=s, pause_s=0.25)
    assert_true(len(d.query_state().text) >= 1, "Deleting into first syllable keeps single-key candidate preview")

    # Clear composition via top-bar X button
    d.tap(cr - int(18 * s.density), pill_y, pause_s=0.25)
    assert_eq(d.query_state().text, "", "Clear button should clear composing text")

    # 5. Type T Y Sh MS, tap single-char candidate '听' (cand #1) -> EditText previews '听说' (never '听sm')
    d.tap_keys("luanxu17_uniform", ["t", "y", "s", "m"], state=s)
    time.sleep(0.25)
    d.tap(cl + int(85 * s.density), cand_y, pause_s=0.25)
    assert_eq(d.query_state().text, "听说", "Route 2: Selecting single char '听' on tysm must preview '听说' (never '听sm')")
    d.checkpoint("composing_tysm_select_ting_light")

    # 6. Press Backspace right after selecting '听' -> cleanly reverts to full '听说' (never '听sm')
    d.tap_key("luanxu17_uniform", "backspace", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "听说", "Route 2: Backspace after selecting '听' must revert cleanly (never '听sm')")
    d.checkpoint("composing_tysm_select_ting_bs_light")

    # 7. Select '听' again and press Space to commit '听说'
    d.tap(cl + int(85 * s.density), cand_y, pause_s=0.25)
    assert_eq(d.query_state().text, "听说", "Re-selecting '听' should preview '听说'")
    d.tap_key("luanxu17_uniform", "space", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "听说", "Space after selecting '听' should commit '听说'")

    # 8. Unambiguous multi-syllable Backspace: bdhbsm -> bdhbs ('不好说' inline, 'bu hao [sh]' in bar)
    d.clear_text()
    d.tap_keys("luanxu17_uniform", ["b", "d", "h", "b", "s", "m"], state=s)
    time.sleep(0.25)
    assert_eq(d.query_state().text, "不好说", "Route 2: bdhbsm should preview '不好说'")
    d.tap_key("luanxu17_uniform", "backspace", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "不好说", "Route 2 (Option B): bdhbsm + Backspace should preview '不好说'")
    d.checkpoint("composing_bdhbs_light")
    d.tap(cr - int(18 * s.density), pill_y, pause_s=0.2)

    # 9. Dark mode visual checkpoints: tysm, tys (after BS), and tysm -> select 听
    d.set_night_mode(True)
    s_dark = d.open_harness(mode="text", clear=True)
    cl_d, ct_d, cr_d, _ = d.candidate_bar_bounds(s_dark)
    cand_y_d = ct_d + int(41 * s_dark.density)

    d.tap_keys("luanxu17_uniform", ["t", "y", "s", "m"], state=s_dark)
    time.sleep(0.25)
    assert_eq(d.query_state().text, "听说", "Dark mode tysm should preview '听说'")
    d.checkpoint("composing_tysm_dark")

    d.tap_key("luanxu17_uniform", "backspace", state=s_dark, pause_s=0.25)
    assert_eq(d.query_state().text, "听说", "Dark mode tysm + BS should preview '听说'")
    d.checkpoint("composing_tys_dark")

    d.tap_key("luanxu17_uniform", "m", state=s_dark, pause_s=0.25)
    d.tap(cl_d + int(85 * s_dark.density), cand_y_d, pause_s=0.25)
    assert_eq(d.query_state().text, "听说", "Dark mode tysm -> select '听' should preview '听说'")
    d.checkpoint("composing_select_ting_dark")
    d.set_night_mode(False)


def sc_emoji_input(d: AvdImeDriver) -> None:
    """
    End-to-end verification of Emoji input:
    - Shared Symbol (符) key: flick up, flick down, and long-press open Symbol UI directly on Emoji tab
    - Top 10 most frequently used emojis pinned at top & dynamically updated by usage count
    - Category switching filters emoji groups (Nature, Food, etc.)
    - Inline Chinese & English emoji search powered by Rime-ICE emoji-map.txt
    - Light & Dark visual verification
    """
    d.set_night_mode(False)
    d.set_pref(
        grid_style="UNIFORM_6COL",
        finals_hint=True,
        english_mode="QWERTY_26",
        height_portrait_dp=268,
        reset_emoji_freq=True,
    )
    s = d.open_harness(mode="text", clear=True)
    dl, dt, dr, db = d.keyboard_deck_bounds(s)
    dens = s.density

    def freq_slot_xy(slot: int):
        pad = 8 * dens
        cell_w = ((dr - dl) - 2 * pad) / 10.0
        return int(dl + pad + (slot + 0.5) * cell_w), int(dt + 71 * dens)

    def grid_cell_xy(col: int):
        pad = 4 * dens
        cell_w = ((dr - dl) - 2 * pad) / 7.0
        return int(dl + pad + (col + 0.5) * cell_w), int(dt + 123 * dens)

    cat_bar_y = int(db - 62 * dens)
    search_btn_x = int(dl + 38 * dens)
    return_btn_x = int(dl + (dr - dl) * 0.18)
    return_btn_y = int(db - 22 * dens)

    # 1. Flick UP on 符 opens Symbol panel switched to Emoji tab -> tap frequent slot 0 (😂)
    d.flick_key("luanxu17_uniform", "sym", direction="up", state=s)
    time.sleep(0.3)
    d.checkpoint("emoji_open_flick_up")
    fx0, fy0 = freq_slot_xy(0)
    d.tap(fx0, fy0, pause_s=0.25)
    assert_eq(d.query_state().text, "😂", "Flick up 符 -> Emoji tab frequent slot 0 should commit 😂")

    # 2. Flick DOWN on 符 opens Emoji tab -> tap frequent slot 2 (👍)
    d.clear_text()
    d.flick_key("luanxu17_uniform", "sym", direction="down", state=s)
    time.sleep(0.3)
    fx2, fy2 = freq_slot_xy(2)
    d.tap(fx2, fy2, pause_s=0.25)
    assert_eq(d.query_state().text, "👍", "Flick down 符 -> Emoji tab frequent slot 2 should commit 👍")

    # 3. Long-press on 符 opens Emoji tab -> switch category to Nature (🐶) & Food (🍔), promote a Nature emoji to Top-10 #1
    d.clear_text()
    d.long_press_key("luanxu17_uniform", "sym", hold_ms=420, state=s)
    time.sleep(0.35)
    d.checkpoint("emoji_open_longpress")

    # Tap Nature (🐶) category pill (~215dp from left)
    d.tap(int(dl + 215 * dens), cat_bar_y, pause_s=0.25)
    d.checkpoint("emoji_category_nature")
    gx0, gy0 = grid_cell_xy(0)
    d.tap(gx0, gy0, pause_s=0.25)
    nature_emoji = d.query_state().text
    assert_true(
        nature_emoji in ("🐵", "🐒", "🐶", "🐱"),
        f"Nature category first tile should commit a classic animal emoji (🐵), got {nature_emoji!r}",
    )

    # Tap that same Nature emoji twice more so its count (3) beats 😂 (1) and promotes to Top-10 slot 0!
    for _ in range(2):
        d.long_press_key("luanxu17_uniform", "sym", hold_ms=420, state=s)
        time.sleep(0.25)
        d.tap(gx0, gy0, pause_s=0.25)

    # Verify it is now #1 in Top-10 frequent emojis at top
    d.clear_text()
    d.flick_key("luanxu17_uniform", "sym", direction="up", state=s)
    time.sleep(0.3)
    d.checkpoint("emoji_frequent_promoted")
    d.tap(fx0, fy0, pause_s=0.25)
    assert_eq(d.query_state().text, nature_emoji, f"Most frequently used emoji {nature_emoji!r} must rise to Top-10 slot 0")

    # 4. Open Emoji Search (🔍 搜索) -> Chinese search via Luanxu 17 ("中国" -> 🇨🇳)
    d.clear_text()
    d.flick_key("luanxu17_uniform", "sym", direction="up", state=s)
    time.sleep(0.3)
    d.tap(search_btn_x, cat_bar_y, pause_s=0.35)
    s_search = d.query_state()
    d.checkpoint("emoji_search_idle")
    assert_true(
        s_search.ime_inset_px > s.ime_inset_px + int(40 * dens),
        f"Emoji search bar should expand IME inset cleanly (normal={s.ime_inset_px}, search={s_search.ime_inset_px})",
    )

    # Type z t g m (Luanxu 17 for 中国) -> verify NO leaked text in host EditText, live result 🇨🇳 appears
    d.tap_keys("luanxu17_uniform", ["z", "t", "g", "m"], state=s)
    time.sleep(0.3)
    d.checkpoint("emoji_search_cn_live")
    assert_eq(d.query_state().text, "", "Typing Chinese in Emoji Search must NOT leak text into host EditText")

    # Tap first result tile in EmojiSearchBarView results row (40..88dp below ime_top)
    search_ime_top = s_search.screen_h - s_search.ime_inset_px
    res0_x = int(28 * dens)
    res0_y = int(search_ime_top + 64 * dens)
    d.tap(res0_x, res0_y, pause_s=0.3)
    assert_eq(d.query_state().text, "🇨🇳", "Tapping first Chinese search result for 中国 should commit 🇨🇳")

    # 5. Switch to English (中/En) inside Emoji Search -> search "coffee" -> ☕
    d.clear_text()
    d.tap_key("luanxu17_uniform", "lang", state=s, pause_s=0.25)
    d.tap_keys("en_qwerty26", list("coffee"), state=s)
    time.sleep(0.3)
    d.checkpoint("emoji_search_en_live")
    assert_eq(d.query_state().text, "", "Typing English in Emoji Search must NOT leak text into host EditText")
    d.tap(res0_x, res0_y, pause_s=0.3)
    assert_eq(d.query_state().text, "☕", "Tapping first English search result for 'coffee' should commit ☕")

    # Switch back to Luanxu 17 before exiting search
    d.tap_key("en_qwerty26", "lang", state=s, pause_s=0.2)

    # 6. Tap ← Back in EmojiSearchBarView -> returns to Emoji tab
    d.tap(int(20 * dens), int(search_ime_top + 20 * dens), pause_s=0.35)
    d.checkpoint("emoji_search_back_to_tab")

    # 7. Dark mode visual checkpoint for Emoji tab & Emoji search
    d.set_night_mode(True)
    s_dark = d.open_harness(mode="text", clear=True)
    d.flick_key("luanxu17_uniform", "sym", direction="up", state=s_dark)
    time.sleep(0.3)
    d.checkpoint("emoji_tab_dark")
    d.tap(return_btn_x, return_btn_y, pause_s=0.2)
    d.set_night_mode(False)


def sc_candidate_drag_delete(d: AvdImeDriver) -> None:
    """
    Verifies press-and-drag-up user-dictionary word deletion:
    1. Creates a custom user phrase via partial selection in Luanxu 17 ('tysm' -> '听' + 2nd 'shuo' char).
    2. Verifies dragging up partway (unarmed) and releasing cancels cleanly without deleting or committing.
    3. Verifies dragging up into the floating delete region arms the red open-lid trash bar and removes
       the user phrase immediately and permanently from userdb (Space commits '听说' again).
    4. Verifies built-in dictionary word ('中国') shows honest non-removable notice and stays intact.
    5. Verifies long-press + drag-up deletion from ExpandedCandidateView in Dark mode.
    """
    d.set_night_mode(False)
    d.set_pref(grid_style="UNIFORM_6COL", finals_hint=True, english_mode="QWERTY_26", height_portrait_dp=268)
    s = d.open_harness(mode="text", clear=True)
    cl, ct, cr, cb = d.candidate_bar_bounds(s)
    dens = s.density
    cand_y = ct + int(41 * dens)
    cand0_x = cl + int(32 * dens)

    def reset_tysm_top_userdb(state) -> None:
        """Clear any prior userdb boost on 'tysm' top candidate so custom phrases deterministically rank at slot 0."""
        c_l, c_t, c_r, _ = d.candidate_bar_bounds(state)
        c_y = c_t + int(41 * state.density)
        d.clear_text()
        d.tap_keys("luanxu17_uniform", ["t", "y", "s", "m"], state=state)
        time.sleep(0.2)
        d.drag(
            c_l + int(32 * state.density),
            c_y,
            c_l + int(32 * state.density),
            c_t - int(32 * state.density),
            steps=5,
            hold_before_move_ms=60,
            pause_after_up_s=0.2,
        )
        # Clear composition via X button
        d.tap(c_r - int(18 * state.density), c_t + int(12 * state.density), pause_s=0.2)

    def create_tysm_user_phrase(state) -> str:
        c_l, c_t, _, _ = d.candidate_bar_bounds(state)
        c_y = c_t + int(41 * state.density)
        d.clear_text()
        d.tap_keys("luanxu17_uniform", ["t", "y", "s", "m"], state=state)
        time.sleep(0.25)
        # Tap single char '听' (candidate 1 at ~85dp), leaving 'shuo'
        d.tap(c_l + int(85 * state.density), c_y, pause_s=0.25)
        # Tap 2nd candidate for 'shuo' (~68dp, e.g. '烁' / '硕') to form a non-dict user phrase
        d.tap(c_l + int(68 * state.density), c_y, pause_s=0.25)
        word = d.query_state().text
        assert_true(
            len(word) == 2 and word.startswith("听") and word != "听说",
            f"Expected 2-char custom user phrase starting with '听' (not '听说'), got {word!r}",
        )
        return word

    # Ensure clean 'tysm' userdb state even across repeated runs on the same emulator
    reset_tysm_top_userdb(s)

    # 1. Create custom user phrase in Light mode
    user_word = create_tysm_user_phrase(s)
    d.clear_text()
    d.tap_keys("luanxu17_uniform", ["t", "y", "s", "m"], state=s)
    time.sleep(0.25)
    d.checkpoint("delete_user_word_present_light")

    # 2. Press & drag up partway (unarmed: stay below candidate bar top) -> release cancels cleanly
    d.drag(
        cand0_x,
        cand_y,
        cand0_x,
        ct + int(18 * dens),
        steps=4,
        hold_before_move_ms=60,
        on_before_up=lambda: d.checkpoint("delete_drag_unarmed_light"),
        pause_after_up_s=0.25,
    )
    assert_eq(
        d.query_state().text,
        user_word,
        "Releasing candidate drag below drop zone must cancel without committing or clearing composition",
    )

    # 3. Press & drag up into floating drop zone above CandidateBarView -> armed -> release deletes!
    d.drag(
        cand0_x,
        cand_y,
        cand0_x,
        ct - int(32 * dens),
        steps=6,
        hold_before_move_ms=60,
        on_before_up=lambda: d.checkpoint("delete_drag_armed_light"),
        pause_after_up_s=0.25,
    )
    d.checkpoint("delete_toast_removed_light")

    # Space should now commit built-in '听说' (not the deleted custom user phrase)
    d.tap_key("luanxu17_uniform", "space", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "听说", f"After deleting user word {user_word!r}, Space must commit '听说'")

    # Retype 'tysm' + Space to verify deletion persisted in userdb
    d.clear_text()
    d.tap_keys("luanxu17_uniform", ["t", "y", "s", "m"], state=s)
    d.tap_key("luanxu17_uniform", "space", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "听说", f"Deleted user word {user_word!r} must remain gone on retype")

    # Reset '听说' userdb frequency so Dark-mode custom user phrase ranks deterministically at cell 0
    reset_tysm_top_userdb(s)

    # 4. Built-in word ('中国') dragged into drop zone shows honest notice and remains intact
    d.clear_text()
    d.tap_keys("luanxu17_uniform", ["z", "t", "g", "m"], state=s)
    time.sleep(0.25)
    d.drag(
        cand0_x,
        cand_y,
        cand0_x,
        ct - int(32 * dens),
        steps=6,
        hold_before_move_ms=60,
        pause_after_up_s=0.25,
    )
    d.checkpoint("delete_toast_builtin_light")
    d.tap_key("luanxu17_uniform", "space", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "中国", "Built-in dictionary word '中国' must stay available")

    # 5. Dark mode + ExpandedCandidateView long-press & drag-up deletion
    d.set_night_mode(True)
    s_dark = d.open_harness(mode="text", clear=True)
    cl_d, ct_d, cr_d, cb_d = d.candidate_bar_bounds(s_dark)
    dl_d, dt_d, dr_d, _ = d.keyboard_deck_bounds(s_dark)
    dens_d = s_dark.density

    user_word_dark = create_tysm_user_phrase(s_dark)
    d.clear_text()
    d.tap_keys("luanxu17_uniform", ["t", "y", "s", "m"], state=s_dark)
    time.sleep(0.25)

    # Expand candidate grid
    expand_x = cr_d - int(22 * dens_d)
    expand_y = cb_d - int(17 * dens_d)
    d.tap(expand_x, expand_y, pause_s=0.35)

    # Cell (row 0, col 0) in 4-column ExpandedCandidateView
    cell0_x = dl_d + int((dr_d - dl_d) * 0.125)
    cell0_y = dt_d + int(24 * dens_d)
    d.drag(
        cell0_x,
        cell0_y,
        cell0_x,
        ct_d - int(32 * dens_d),
        steps=6,
        hold_before_move_ms=360,
        on_after_hold=lambda: d.checkpoint("delete_expanded_longpress_dark"),
        on_before_up=lambda: d.checkpoint("delete_expanded_armed_dark"),
        pause_after_up_s=0.25,
    )
    d.checkpoint("delete_expanded_toast_dark")

    # Tap cell 0 in expanded grid -> should now commit '听说' (not deleted user_word_dark)
    d.tap(cell0_x, cell0_y, pause_s=0.25)
    assert_eq(
        d.query_state().text,
        "听说",
        f"After deleting {user_word_dark!r} from ExpandedCandidateView, cell 0 must commit '听说'",
    )
    reset_tysm_top_userdb(s_dark)
    d.set_night_mode(False)


def sc_theme_palettes(d: AvdImeDriver) -> None:
    """Verify extended color palettes, themed Settings UI, second-level Theme Preview (Light/Dark + 3 scenes), and live IME theming."""
    d.set_night_mode(False)
    d.set_pref(
        grid_style="UNIFORM_6COL",
        finals_hint=True,
        height_portrait_dp=268,
        theme_id="catppuccin",
        theme_appearance_mode="FOLLOW_SYSTEM",
    )
    s = d.open_harness(mode="text", clear=True)
    assert_eq(s.theme_id, "catppuccin", "Theme preference should persist 'catppuccin'")

    # 1. SettingsActivity styled with Catppuccin Latte (Light OS theme)
    d.open_settings()
    d.checkpoint("theme_settings_catppuccin_light")

    # 2. Second-level ThemeSettingsActivity: Light & Dark previews + all 3 IME preview scenes
    d.open_harness(mode="text", clear=True)
    d.open_theme_settings(preview_dark=False, preview_scene=0)
    d.checkpoint("theme_preview_catppuccin_light_composing")

    # Tap the Solarized theme card to verify interactive selection from ThemeSettingsActivity
    assert_true(
        d.tap_ui_text("Solarized", pause_s=0.45),
        "Should find and tap Solarized card in ThemeSettingsActivity",
    )
    d.checkpoint("theme_preview_solarized_light_selected")

    d.open_harness(mode="text", clear=True)
    assert_eq(d.query_state().theme_id, "solarized", "Tapping Solarized card in ThemeSettingsActivity should persist 'solarized'")

    # Switch to Catppuccin and inspect Dark preview across all 3 preview scenes while OS is still Light
    d.set_pref(theme_id="catppuccin")
    d.open_theme_settings(preview_dark=True, preview_scene=0)
    d.checkpoint("theme_preview_catppuccin_dark_composing")

    d.open_harness(mode="text", clear=True)
    d.open_theme_settings(preview_dark=True, preview_scene=1)
    d.checkpoint("theme_preview_catppuccin_dark_symbols")

    d.open_harness(mode="text", clear=True)
    d.open_theme_settings(preview_dark=True, preview_scene=2)
    d.checkpoint("theme_preview_catppuccin_dark_feedback")

    # 3. Live IME & Settings UI under Dark OS theme with Gruvbox Dark
    d.set_night_mode(True)
    d.set_pref(theme_id="gruvbox")
    d.open_settings()
    d.checkpoint("theme_settings_gruvbox_dark")

    s_dark = d.open_harness(mode="text", clear=True)
    assert_eq(s_dark.theme_id, "gruvbox", "Theme preference should be 'gruvbox'")
    d.tap_keys("luanxu17_uniform", ["m", "w"], state=s_dark)
    d.checkpoint("theme_live_ime_gruvbox_dark")

    # 4. Live IME under Light OS theme with Rosé Pine Dawn + Tokyo Night Dark preview
    d.set_night_mode(False)
    d.set_pref(theme_id="rose_pine")
    s_light = d.open_harness(mode="text", clear=True)
    d.tap_keys("luanxu17_uniform", ["m", "w"], state=s_light)
    d.checkpoint("theme_live_ime_rose_pine_light")

    d.set_pref(theme_id="tokyo_night")
    d.open_theme_settings(preview_dark=True, preview_scene=0)
    d.checkpoint("theme_preview_tokyo_night_dark")

    # Restore clean default theme & Light OS mode for subsequent scenarios
    d.set_night_mode(False)
    d.set_pref(theme_id="default", theme_appearance_mode="FOLLOW_SYSTEM")
    s_reset = d.open_harness(mode="text", clear=True)
    assert_eq(s_reset.theme_id, "default", "Theme should cleanly restore to 'default'")


def sc_theme_appearance_mode(d: AvdImeDriver) -> None:
    """Issue #12: Verify Follow System / Force Dark toggle persistence, live IME (keyboard/bar/popup/symbols), and Settings UI."""
    d.set_night_mode(False)
    d.set_pref(
        grid_style="UNIFORM_6COL",
        finals_hint=True,
        height_portrait_dp=268,
        theme_id="catppuccin",
        theme_appearance_mode="FOLLOW_SYSTEM",
    )
    s = d.open_harness(mode="text", clear=True)
    assert_eq(s.theme_appearance_mode, "FOLLOW_SYSTEM", "Default appearance mode should be FOLLOW_SYSTEM")

    # Helper bands for programmatic dark/light luminance verification
    kb_top = s.screen_h - s.ime_inset_px + int(56 * s.density)
    kb_bot = s.screen_h - s.nav_bar_inset_px - int(12 * s.density)

    # 1. Light OS + FOLLOW_SYSTEM: live IME & SettingsActivity render Light
    shot_ime_light = d.checkpoint("issue12_01_follow_system_light_ime")
    luma_ime_light = _png_region_mean_luma(shot_ime_light, 40, kb_top, s.screen_w - 40, kb_bot)
    assert_true(
        luma_ime_light > 165.0,
        f"FOLLOW_SYSTEM under Light OS should render light IME keyboard, got luma={luma_ime_light:.1f}",
    )

    d.open_settings()
    shot_settings_light = d.checkpoint("issue12_02_settings_follow_system_light")
    luma_settings_light = _png_region_mean_luma(shot_settings_light, 40, int(s.screen_h * 0.25), s.screen_w - 40, int(s.screen_h * 0.70))
    assert_true(
        luma_settings_light > 165.0,
        f"SettingsActivity in FOLLOW_SYSTEM under Light OS should be light, got luma={luma_settings_light:.1f}",
    )

    # 2. Navigate into "外观主题" (ThemeSettingsActivity) and tap "强制深色" -> both turn Dark while OS stays Light
    assert_true(
        d.tap_ui_text("外观主题", pause_s=0.7),
        "Should find and tap '外观主题' row in SettingsActivity",
    )
    assert_true(
        d.tap_ui_text("强制深色", pause_s=0.5),
        "Should find and tap '强制深色' toggle in ThemeSettingsActivity",
    )
    d.press_back(pause_s=0.6)
    shot_settings_force_dark = d.checkpoint("issue12_03_settings_force_dark_under_light_os")
    luma_settings_dark = _png_region_mean_luma(
        shot_settings_force_dark, 40, int(s.screen_h * 0.25), s.screen_w - 40, int(s.screen_h * 0.70)
    )
    assert_true(
        luma_settings_dark < 85.0,
        f"SettingsActivity after enabling '强制深色' under Light OS must turn dark, got luma={luma_settings_dark:.1f}",
    )

    # 3. Return to harness -> preference persisted & live IME (composing, popup, symbol panel) renders Dark under Light OS
    s_fd = d.open_harness(mode="text", clear=True)
    assert_eq(s_fd.theme_appearance_mode, "FORCE_DARK", "Tapping '强制深色' in Settings must persist FORCE_DARK")

    d.tap_keys("luanxu17_uniform", ["m", "w"], state=s_fd)
    time.sleep(0.25)
    shot_ime_fd_composing = d.checkpoint("issue12_04_force_dark_live_ime_composing")
    luma_ime_fd = _png_region_mean_luma(shot_ime_fd_composing, 40, kb_top, s_fd.screen_w - 40, kb_bot)
    assert_true(
        luma_ime_fd < 85.0,
        f"FORCE_DARK under Light OS must render dark IME keyboard & candidate bar, got luma={luma_ime_fd:.1f}",
    )

    # Clear composing, then capture long-press popup in Force Dark
    d.tap_key("luanxu17_uniform", "space", state=s_fd)
    d.clear_text()
    d.long_press_slide_key(
        "luanxu17_uniform",
        "m",
        slide_dx_dp=0.0,
        hold_ms=420,
        on_popup_open=lambda: d.checkpoint("issue12_05_force_dark_live_ime_popup"),
        state=s_fd,
    )

    # Open symbol panel in Force Dark under Light OS
    d.tap_key("luanxu17_uniform", "sym", state=s_fd, pause_s=0.3)
    shot_sym_fd = d.checkpoint("issue12_06_force_dark_live_ime_symbols")
    luma_sym_fd = _png_region_mean_luma(shot_sym_fd, 40, kb_top, s_fd.screen_w - 40, kb_bot)
    assert_true(
        luma_sym_fd < 85.0,
        f"FORCE_DARK under Light OS must render dark symbol panel, got luma={luma_sym_fd:.1f}",
    )

    # Return to main keyboard before navigating to sub-activities
    d.open_harness(mode="text", clear=True)

    # 4. HeightPreviewActivity also follows Force Dark under Light OS
    d.open_height_preview()
    shot_height_fd = d.checkpoint("issue12_07_height_preview_force_dark")
    luma_height_fd = _png_region_mean_luma(
        shot_height_fd, 40, int(s.screen_h * 0.25), s.screen_w - 40, int(s.screen_h * 0.60)
    )
    assert_true(
        luma_height_fd < 85.0,
        f"HeightPreviewActivity in FORCE_DARK under Light OS must be dark, got luma={luma_height_fd:.1f}",
    )

    # 5. ThemeSettingsActivity opens in Force Dark under Light OS, and tapping "跟随系统" switches back to Light live
    d.open_harness(mode="text", clear=True)
    d.open_theme_settings()
    shot_theme_fd = d.checkpoint("issue12_08_theme_settings_force_dark")
    luma_theme_fd = _png_region_mean_luma(
        shot_theme_fd, 40, int(s.screen_h * 0.20), s.screen_w - 40, int(s.screen_h * 0.85)
    )
    assert_true(
        luma_theme_fd < 95.0,
        f"ThemeSettingsActivity in FORCE_DARK under Light OS must be dark, got luma={luma_theme_fd:.1f}",
    )

    assert_true(
        d.tap_ui_text("跟随系统", pause_s=0.5),
        "Should find and tap '跟随系统' toggle in ThemeSettingsActivity",
    )
    shot_theme_follow = d.checkpoint("issue12_09_theme_settings_follow_system_light")
    luma_theme_follow = _png_region_mean_luma(
        shot_theme_follow, 40, int(s.screen_h * 0.20), s.screen_w - 40, int(s.screen_h * 0.85)
    )
    assert_true(
        luma_theme_follow > 155.0,
        f"ThemeSettingsActivity after tapping '跟随系统' under Light OS must turn light, got luma={luma_theme_follow:.1f}",
    )

    # 6. Verify FOLLOW_SYSTEM persisted and follows OS Light -> Dark -> Light transitions
    s_fs = d.open_harness(mode="text", clear=True)
    assert_eq(s_fs.theme_appearance_mode, "FOLLOW_SYSTEM", "Tapping '跟随系统' in ThemeSettings must persist FOLLOW_SYSTEM")
    shot_ime_back_light = d.checkpoint("issue12_10_follow_system_back_to_light_ime")
    luma_ime_back_light = _png_region_mean_luma(shot_ime_back_light, 40, kb_top, s_fs.screen_w - 40, kb_bot)
    assert_true(
        luma_ime_back_light > 165.0,
        f"Live IME after returning to FOLLOW_SYSTEM under Light OS should be light, got luma={luma_ime_back_light:.1f}",
    )

    d.set_night_mode(True)
    s_os_dark = d.open_harness(mode="text", clear=True)
    shot_ime_os_dark = d.checkpoint("issue12_11_follow_system_os_dark_ime")
    luma_ime_os_dark = _png_region_mean_luma(shot_ime_os_dark, 40, kb_top, s_os_dark.screen_w - 40, kb_bot)
    assert_true(
        luma_ime_os_dark < 85.0,
        f"FOLLOW_SYSTEM under Dark OS must automatically render dark IME, got luma={luma_ime_os_dark:.1f}",
    )

    # Restore clean defaults
    d.set_night_mode(False)
    d.set_pref(theme_id="default", theme_appearance_mode="FOLLOW_SYSTEM")
    s_done = d.open_harness(mode="text", clear=True)
    assert_eq(s_done.theme_id, "default", "Theme should cleanly restore to 'default'")
    assert_eq(s_done.theme_appearance_mode, "FOLLOW_SYSTEM", "Appearance mode should cleanly restore to FOLLOW_SYSTEM")


def sc_haptic_settings(d: AvdImeDriver) -> None:
    """Verify HapticSettingsActivity, haptic themes, classic duration selector, live try-out pad, and persistence."""
    d.set_night_mode(False)
    d.set_pref(
        theme_id="default",
        haptic_enabled=True,
        haptic_theme="CRISP",
        haptic_strength="MEDIUM",
        haptic_classic_duration="MEDIUM",
    )
    s = d.open_harness(mode="text", clear=True)
    assert_eq(s.haptic_theme, "CRISP", "Default haptic theme should be CRISP")
    assert_eq(s.haptic_strength, "MEDIUM", "Default haptic strength should be MEDIUM")

    # 1. Open HapticSettingsActivity in Light mode (CRISP) and test the live try-out pad
    d.open_haptic_settings()
    d.checkpoint("haptic_studio_crisp_light")

    # Tap the bottom-left try-out key ('拼') to verify instant ACTION_DOWN feedback status update
    d.tap(int(s.screen_w * 0.16), int(s.screen_h * 0.855), pause_s=0.35)
    d.checkpoint("haptic_studio_tryout_tap")

    # Tap '连击试震' button near top-right of the bottom try-out panel
    d.tap(int(s.screen_w * 0.84), int(s.screen_h * 0.795), pause_s=0.75)

    # 2. Switch to CLASSIC + STRONG + LONG and verify conditional duration toggle renders cleanly
    d.open_harness(mode="text", clear=True)
    s_classic = d.set_pref(
        haptic_theme="CLASSIC",
        haptic_strength="STRONG",
        haptic_classic_duration="LONG",
    )
    assert_eq(s_classic.haptic_theme, "CLASSIC", "Haptic theme should persist CLASSIC")
    assert_eq(s_classic.haptic_strength, "STRONG", "Haptic strength should persist STRONG")
    assert_eq(s_classic.haptic_classic_duration, "LONG", "Classic duration should persist LONG")

    d.open_haptic_settings()
    d.drag(s.screen_w // 2, int(s.screen_h * 0.65), s.screen_w // 2, int(s.screen_h * 0.30), steps=6, pause_after_up_s=0.35)
    d.checkpoint("haptic_studio_classic_light")

    # 3. Verify Dark mode with MECHANICAL theme + WOOD theme persistence and live IME typing
    d.set_night_mode(True)
    d.open_harness(mode="text", clear=True)
    s_mech = d.set_pref(haptic_theme="MECHANICAL", haptic_strength="STRONG")
    assert_eq(s_mech.haptic_theme, "MECHANICAL", "Haptic theme should persist MECHANICAL")
    d.open_haptic_settings()
    d.checkpoint("haptic_studio_mechanical_dark")

    # Also verify SettingsActivity hub shows the updated Haptic summary row in Dark mode
    d.open_settings()
    d.checkpoint("haptic_card_in_settings_dark")

    # Verify WOOD theme + typing on live IME executes smoothly with zero crashes
    d.set_night_mode(False)
    s_wood = d.open_harness(mode="text", clear=True)
    s_wood = d.set_pref(haptic_theme="WOOD", haptic_strength="LIGHT")
    assert_eq(s_wood.haptic_theme, "WOOD", "Haptic theme should persist WOOD")
    assert_eq(s_wood.haptic_strength, "LIGHT", "Haptic strength should persist LIGHT")
    d.tap_keys("luanxu17_uniform", ["m", "w", "space"], state=s_wood)
    assert_true(len(d.query_state().text.strip()) >= 1, "Typing with WOOD haptic theme should commit text cleanly")

    # Restore clean defaults
    d.set_pref(
        haptic_enabled=True,
        haptic_theme="CRISP",
        haptic_strength="MEDIUM",
        haptic_classic_duration="MEDIUM",
    )


def sc_settings_single_back(d: AvdImeDriver) -> None:
    """
    Regression test for Issue #13:
    Entering SettingsActivity from the IME idle toolbar must return directly to the
    host App with a SINGLE system Back press even when a prior SettingsActivity task
    (or sub-settings page) already exists in the background, while preserving normal
    launcher and sub-settings back stack navigation.
    """
    d.set_night_mode(False)
    d.set_pref(grid_style="UNIFORM_6COL", finals_hint=True, height_portrait_dp=268, theme_id="default")

    def tap_button_scrolling(label: str, screen_w: int, screen_h: int) -> None:
        for _ in range(5):
            if d.tap_ui_text(label, pause_s=0.8):
                return
            d.drag(
                screen_w // 2,
                int(screen_h * 0.78),
                screen_w // 2,
                int(screen_h * 0.22),
                steps=6,
                pause_after_up_s=0.35,
            )
        raise AssertionError(f"Could not find UI button with text {label!r}")

    # 1. Pre-existing launcher SettingsActivity in background -> Harness (separate host task) -> IME gear -> Back x1
    d.open_settings_from_launcher()
    assert_true(
        "SettingsActivity" in d.top_resumed_activity(),
        f"Expected SettingsActivity from launcher, got {d.top_resumed_activity()}",
    )
    d.press_home()

    s = d.open_harness(mode="text", clear=True)
    assert_true(s.ime_visible, "IME should be visible on host harness before flicking lang key to Settings")
    d.flick_lang_to_settings("luanxu17_uniform", state=s)
    assert_true(
        "SettingsActivity" in d.top_resumed_activity(),
        f"Flicking up on lang key should open SettingsActivity, got {d.top_resumed_activity()}",
    )
    assert_eq(
        d.task_activity_count("info.genzj.yaime "),
        1,
        "SettingsActivity task must contain only 1 instance (no duplicate stacked SettingsActivity)",
    )
    d.checkpoint("issue13_settings_from_ime_existing_task")

    # Single Back press must return directly to host harness with interactive IME
    d.press_back(pause_s=0.9)
    assert_true(
        "ImeTestHarnessActivity" in d.top_resumed_activity(),
        f"Single Back should return directly to host harness, got {d.top_resumed_activity()}",
    )
    s_back = d.query_state()
    assert_true(s_back.ime_visible, "IME should remain visible/restored after returning to host harness")
    d.tap_keys("luanxu17_uniform", ["m", "w", "space"], state=s_back)
    assert_true(
        len(d.query_state().text.strip()) >= 1,
        "IME input must work normally after returning from SettingsActivity via single Back",
    )
    d.checkpoint("issue13_returned_single_back_typed")

    # 2. Pre-existing launcher SettingsActivity + stale sub-page (ThemeSettingsActivity) -> Host -> IME gear -> Back x1
    d.open_settings_from_launcher()
    tap_button_scrolling("外观主题", s.screen_w, s.screen_h)
    assert_true(
        "ThemeSettingsActivity" in d.top_resumed_activity(),
        f"Expected ThemeSettingsActivity, got {d.top_resumed_activity()}",
    )
    d.press_home()

    s2 = d.open_harness(mode="text", clear=True)
    d.flick_lang_to_settings("luanxu17_uniform", state=s2)
    assert_true(
        "SettingsActivity" in d.top_resumed_activity(),
        f"Flicking up on lang key should clear stale sub-page and show SettingsActivity, got {d.top_resumed_activity()}",
    )
    assert_eq(
        d.task_activity_count("info.genzj.yaime "),
        1,
        "Stale sub-settings above SettingsActivity must be cleared so task size is 1",
    )
    d.press_back(pause_s=0.9)
    assert_true(
        "ImeTestHarnessActivity" in d.top_resumed_activity(),
        f"Single Back after clearing stale sub-page should return directly to host harness, got {d.top_resumed_activity()}",
    )

    # 3. External third-party host app (Android Settings Search) with pre-existing SettingsActivity -> IME gear -> Back x1
    d.open_settings_from_launcher()
    d.press_home()
    d.shell("am", "start", "--activity-clear-task", "-a", "android.settings.APP_SEARCH_SETTINGS")
    time.sleep(1.5)
    assert_true(
        "SearchActivity" in d.top_resumed_activity(),
        f"Expected external SearchActivity, got {d.top_resumed_activity()}",
    )
    assert_true(d.ime_input_shown(), "YaIME should be shown on external SearchActivity")
    d.flick_lang_to_settings("luanxu17_uniform", state=None)
    assert_true(
        "SettingsActivity" in d.top_resumed_activity(),
        f"Flicking up on lang key in external app should open SettingsActivity, got {d.top_resumed_activity()}",
    )
    assert_eq(
        d.task_activity_count("info.genzj.yaime "),
        1,
        "SettingsActivity task size must be 1 when opened from external host app",
    )
    d.press_back(pause_s=0.9)
    assert_true(
        "SearchActivity" in d.top_resumed_activity(),
        f"Single Back must return directly to external SearchActivity, got {d.top_resumed_activity()}",
    )
    assert_true(d.ime_input_shown(), "YaIME should re-appear on external SearchActivity after single Back")
    d.checkpoint("issue13_external_host_single_back")

    # 4. Normal desktop launcher entry + sub-settings back stack integrity (Theme, Height Preview, About -> Licenses)
    d.press_home()
    d.open_settings_from_launcher()
    assert_true("SettingsActivity" in d.top_resumed_activity(), "Launcher should open SettingsActivity")

    tap_button_scrolling("外观主题", s.screen_w, s.screen_h)
    assert_true(
        "ThemeSettingsActivity" in d.top_resumed_activity(),
        f"Expected ThemeSettingsActivity from Settings, got {d.top_resumed_activity()}",
    )
    d.press_back(pause_s=0.75)
    assert_true(
        "SettingsActivity" in d.top_resumed_activity(),
        f"Back from ThemeSettingsActivity should return to SettingsActivity, got {d.top_resumed_activity()}",
    )

    tap_button_scrolling("键盘高度与输入测试", s.screen_w, s.screen_h)
    assert_true(
        "HeightPreviewActivity" in d.top_resumed_activity(),
        f"Expected HeightPreviewActivity from Settings, got {d.top_resumed_activity()}",
    )
    # HeightPreviewActivity auto-opens the real YaIME keyboard; dismiss it first, then Back returns to SettingsActivity
    if d.ime_input_shown():
        d.press_back(pause_s=0.5)
    d.press_back(pause_s=0.75)
    assert_true(
        "SettingsActivity" in d.top_resumed_activity(),
        f"Back from HeightPreviewActivity should return to SettingsActivity, got {d.top_resumed_activity()}",
    )

    tap_button_scrolling("关于与开源许可", s.screen_w, s.screen_h)
    assert_true(
        "AboutActivity" in d.top_resumed_activity(),
        f"Expected AboutActivity from Settings, got {d.top_resumed_activity()}",
    )
    tap_button_scrolling("开源许可与致谢", s.screen_w, s.screen_h)
    assert_true(
        "LicensesActivity" in d.top_resumed_activity(),
        f"Expected LicensesActivity from AboutActivity, got {d.top_resumed_activity()}",
    )
    d.press_back(pause_s=0.75)
    assert_true(
        "AboutActivity" in d.top_resumed_activity(),
        f"Back from LicensesActivity should return to AboutActivity, got {d.top_resumed_activity()}",
    )
    d.press_back(pause_s=0.75)
    assert_true(
        "SettingsActivity" in d.top_resumed_activity(),
        f"Back from AboutActivity should return to SettingsActivity, got {d.top_resumed_activity()}",
    )


def sc_clipboard(d: AvdImeDriver) -> None:
    """Issue #6: Clipboard manager, 123 flick-up entry, Quick Paste, Pin/Unpin, Delete confirm, TTL & Settings."""
    d.set_night_mode(False)
    d.set_pref(
        grid_style="UNIFORM_6COL",
        finals_hint=True,
        english_mode="QWERTY_26",
        height_portrait_dp=268,
        theme_id="default",
        clipboard_ttl_days=7,
        reset_clipboard=True,
    )
    s = d.open_harness(mode="text", clear=True)
    density = s.density
    cand_l, cand_t, cand_r, cand_b = d.candidate_bar_bounds(s)
    cand_cy = (cand_t + cand_b) // 2
    qp_chip_x = s.screen_w // 2 - int(36 * density)
    qp_close_x = s.screen_w - int(22 * density)

    deck_l, deck_t, deck_r, deck_b = d.keyboard_deck_bounds(s)
    active_tab_x = deck_l + int(48 * density)
    pinned_tab_x = deck_l + int(134 * density)
    tab_y = deck_t + int(19 * density)
    # 2-column grid (no timestamp footer -> ~52dp cards, 6 items visible without scrolling)
    card0_x = deck_l + (deck_r - deck_l) // 4
    card0_y = deck_t + int(72 * density)
    popup_y = deck_t + int(128 * density)
    bottom_y = deck_b - int(22 * density)
    return_btn_x = int(s.screen_w * 0.18)
    lock_btn_x = int(s.screen_w * 0.53)

    # 1. Copy text -> Quick Paste appears in CandidateBarView, persists across IME hide & re-show
    s = d.set_clipboard("QuickPasteHello2026")
    assert_eq(s.clipboard_active_count, 1, "Copied text should enter active clipboard")
    assert_eq(s.clipboard_active_top, "QuickPasteHello2026", "Copied text should be newest in active clipboard")
    d.checkpoint("clip_01_quick_paste_light")

    # Hide IME with Back, verify hidden, then re-show -> Quick Paste must STILL be active
    d.press_back(pause_s=0.6)
    s = d.open_harness(mode="text", clear=True)
    d.checkpoint("clip_02_quick_paste_after_reshow")

    # Tap Quick Paste chip -> pastes text and dismisses Quick Paste
    d.tap(qp_chip_x, cand_cy, pause_s=0.25)
    s = d.query_state()
    assert_eq(s.text, "QuickPasteHello2026", "Tapping Quick Paste must commit copied text")

    # 2. Copy long text -> tap right-side X button -> dismisses Quick Paste without pasting
    d.clear_text()
    long_clip = "LongClipboardSnippetForEllipsisVerification_ABCDEFGHIJKLMNOPQRSTUVWXYZ_0123456789"
    d.set_clipboard(long_clip)
    d.checkpoint("clip_03_quick_paste_long_ellipsized")
    d.tap(qp_close_x, cand_cy, pause_s=0.25)
    s = d.query_state()
    assert_eq(s.text, "", "Dismissing Quick Paste via X must not commit text")
    d.checkpoint("clip_04_quick_paste_dismissed")

    # 3. Sensitive clipboard content (EXTRA_IS_SENSITIVE) is completely ignored
    prev_count = s.clipboard_active_count
    d.set_clipboard("SuperSecretPassword!99", sensitive=True)
    s = d.query_state()
    assert_eq(s.clipboard_active_count, prev_count, "Sensitive clip must not be added to active clipboard")
    assert_true(s.clipboard_active_top != "SuperSecretPassword!99", "Sensitive clip must not become top active item")

    # 4. Copy four more normal items (6 total across 3 rows x 2 cols, all visible without scrolling)
    d.set_clipboard("ClipboardDelta")
    d.set_clipboard("ClipboardGamma")
    d.set_clipboard("ClipboardBeta")
    d.set_clipboard("ClipboardAlpha")
    d.tap(qp_close_x, cand_cy, pause_s=0.2)
    d.flick_key("luanxu17_uniform", "123", "up", state=s)
    time.sleep(0.25)
    d.checkpoint("clip_05_panel_active_light")

    # Tap top active card -> pastes ClipboardAlpha and auto-returns to keyboard (unlocked mode)
    d.tap(card0_x, card0_y, pause_s=0.3)
    s = d.query_state()
    assert_eq(s.text, "ClipboardAlpha", "Tapping top clipboard item must paste it")

    # 5. Switch to English 26-key mode and verify `123` flick-up opens Clipboard panel too
    d.clear_text()
    d.tap_key("luanxu17_uniform", "lang", state=s)
    time.sleep(0.25)
    d.flick_key("en_qwerty26", "123", "up", state=s)
    time.sleep(0.25)

    # Toggle Lock ("单次输入" -> "已锁定"), tap top item -> stays in clipboard panel
    d.tap(lock_btn_x, bottom_y, pause_s=0.2)
    d.tap(card0_x, card0_y, pause_s=0.25)
    s = d.query_state()
    assert_eq(s.text, "ClipboardAlpha", "Locked clipboard paste must commit text")

    # 6. Long-press Active top card -> floating popup with Pin & Delete
    d.long_press_point(card0_x, card0_y)
    d.checkpoint("clip_06_active_longpress_popup")

    # Tap "删除" (right button) -> transitions inline to balanced "取消" / "确认" confirmation
    d.tap(card0_x + int(38 * density), popup_y, pause_s=0.3)
    d.checkpoint("clip_07_delete_confirm_popup")

    # Tap "取消" (left button) -> entry must remain intact
    d.tap(card0_x - int(32 * density), popup_y, pause_s=0.3)
    s = d.query_state()
    assert_eq(s.clipboard_active_top, "ClipboardAlpha", "Cancelling delete must preserve entry")

    # Long-press again -> tap "📌 固定" (left button) -> moves entry to Pinned
    d.long_press_point(card0_x, card0_y)
    d.tap(card0_x - int(38 * density), popup_y, pause_s=0.35)
    s = d.query_state()
    assert_eq(s.clipboard_pinned_count, 1, "Pinning active item must add it to pinned clipboard")
    assert_eq(s.clipboard_pinned_top, "ClipboardAlpha", "Pinned top item must be ClipboardAlpha")

    # 7. Switch to Pinned tab -> long-press -> popup shows only "↩ 移回活动" -> tap to unpin
    d.tap(pinned_tab_x, tab_y, pause_s=0.3)
    d.checkpoint("clip_08_panel_pinned_tab")
    d.long_press_point(card0_x, card0_y)
    d.checkpoint("clip_09_pinned_longpress_popup")
    d.tap(card0_x, popup_y, pause_s=0.35)
    s = d.query_state()
    assert_eq(s.clipboard_pinned_count, 0, "Unpinning must remove item from pinned clipboard")
    assert_eq(s.clipboard_active_top, "ClipboardAlpha", "Unpinned item must become newest in active clipboard")

    # 8. Switch back to Active tab -> long-press -> tap "删除" -> tap "确认" -> entry deleted
    d.tap(active_tab_x, tab_y, pause_s=0.3)
    d.long_press_point(card0_x, card0_y)
    d.tap(card0_x + int(38 * density), popup_y, pause_s=0.3)
    d.tap(card0_x + int(32 * density), popup_y, pause_s=0.35)
    s = d.query_state()
    assert_true(s.clipboard_active_top != "ClipboardAlpha", "Confirming delete must remove ClipboardAlpha")

    # 8b. Pin one remaining item, then test "清空" (Clear All Active) confirmation -> cancel preserves, confirm clears ONLY active
    d.long_press_point(card0_x, card0_y)
    d.tap(card0_x - int(38 * density), popup_y, pause_s=0.35)
    s = d.query_state()
    assert_eq(s.clipboard_pinned_count, 1, "Should have 1 pinned entry before clear-all active test")
    active_before_clear = s.clipboard_active_count
    assert_true(active_before_clear >= 2, "Should have >=2 active entries before clear-all active test")

    clear_btn_x = deck_r - int(28 * density)
    clear_confirm_y = deck_t + int(88 * density)
    d.tap(clear_btn_x, tab_y, pause_s=0.3)
    d.checkpoint("clip_12_clear_active_confirm_popup")

    # Tap "取消" -> active & pinned counts must be unchanged
    d.tap(deck_r - int(118 * density), clear_confirm_y, pause_s=0.3)
    s = d.query_state()
    assert_eq(s.clipboard_active_count, active_before_clear, "Cancelling clear-all must keep active entries")
    assert_eq(s.clipboard_pinned_count, 1, "Cancelling clear-all must keep pinned entries")

    # Tap "清空" again -> tap "确认" -> active cleared to 0, pinned remains 1
    d.tap(clear_btn_x, tab_y, pause_s=0.3)
    d.tap(deck_r - int(46 * density), clear_confirm_y, pause_s=0.35)
    s = d.query_state()
    assert_eq(s.clipboard_active_count, 0, "Confirming clear-all must remove all active entries")
    assert_eq(s.clipboard_pinned_count, 1, "Confirming clear-all must NOT touch pinned clipboard")
    d.checkpoint("clip_13_active_cleared_empty")

    # Unlock and return to keyboard, switch back to Chinese
    d.tap(lock_btn_x, bottom_y, pause_s=0.2)
    d.tap(return_btn_x, bottom_y, pause_s=0.25)
    d.tap_key("en_qwerty26", "lang", state=s)
    time.sleep(0.25)

    # 9. TTL auto-cleanup before opening clipboard panel: 10-day active expires, 30-day pinned survives
    d.set_pref(reset_clipboard=True, clipboard_ttl_days=7)
    d.set_pref(seed_clipboard_active="ExpiredOldActive", seed_clipboard_age_days=10)
    d.set_pref(seed_clipboard_active="FreshRecentActive", seed_clipboard_age_days=1)
    d.set_pref(seed_clipboard_pinned="ImmortalOldPinned", seed_clipboard_age_days=30)
    s = d.query_state()
    assert_eq(s.clipboard_active_count, 2, "Seeded active count should start at 2 before TTL cleanup")
    assert_eq(s.clipboard_pinned_count, 1, "Seeded pinned count should be 1")

    # Switch to Dark mode to also inspect dark theme visuals of clipboard panel
    d.set_night_mode(True)
    s = d.open_harness(mode="text", clear=True)
    d.flick_key("luanxu17_uniform", "123", "up", state=s)
    time.sleep(0.35)
    s = d.query_state()
    assert_eq(s.clipboard_active_count, 1, "Opening clipboard panel must purge expired 10-day active entry")
    assert_eq(s.clipboard_active_top, "FreshRecentActive", "Fresh 1-day active entry must survive TTL purge")
    assert_eq(s.clipboard_pinned_count, 1, "Pinned 30-day entry must NEVER be purged by TTL")
    assert_eq(s.clipboard_pinned_top, "ImmortalOldPinned", "Pinned item must remain intact")
    d.checkpoint("clip_10_panel_active_dark_after_ttl")

    # Return & verify GeneralSettingsActivity clipboard TTL card
    d.tap(return_btn_x, bottom_y, pause_s=0.2)
    d.set_night_mode(False)
    d.open_settings()
    assert_true(d.tap_ui_text("通用与剪贴板", pause_s=0.6), "Should open GeneralSettingsActivity")
    # Scroll to clipboard card and tap "30天" preset
    for _ in range(5):
        if d.tap_ui_text("30天", pause_s=0.4):
            break
        d.shell(
            "input", "swipe",
            str(s.screen_w // 2), str(int(s.screen_h * 0.78)),
            str(s.screen_w // 2), str(int(s.screen_h * 0.30)),
            "260",
        )
        time.sleep(0.35)
    d.checkpoint("clip_11_settings_ttl_card")
    d.press_back(pause_s=0.4)
    d.press_back(pause_s=0.6)
    s = d.query_state()
    assert_eq(s.clipboard_ttl_days, 30, "Selecting 30天 in Settings must persist clipboardTtlDays=30")

    # Restore clean defaults for subsequent scenarios
    d.set_pref(clipboard_ttl_days=7, reset_clipboard=True)


def sc_lang_key_shortcuts(d: AvdImeDriver) -> None:
    """Issue #9: Bold 中/En language indicator, lang-key flick-up Settings & long-press floating menu, and clean idle toolbar."""
    d.set_night_mode(False)
    d.set_pref(
        grid_style="UNIFORM_6COL",
        finals_hint=True,
        english_mode="QWERTY_26",
        height_portrait_dp=268,
        theme_id="default",
    )
    s = d.open_harness(mode="text", clear=True)
    orig_inset = s.ime_inset_px

    # 1. Idle toolbar must NOT have old height resize or settings buttons; tapping those spots must do nothing
    _, ct, cr, cb = d.candidate_bar_bounds(s)
    cy = (ct + cb) // 2
    d.tap(cr - int(71 * s.density), cy, pause_s=0.35)
    assert_true(
        "ImeTestHarnessActivity" in d.top_resumed_activity(),
        f"Old settings gear spot in idle toolbar must not launch SettingsActivity, got {d.top_resumed_activity()}",
    )
    d.tap(cr - int(112 * s.density), cy, pause_s=0.35)
    assert_true(
        abs(d.query_state().ime_inset_px - orig_inset) <= 8,
        "Old height resize spot in idle toolbar must not open resize bar",
    )
    d.checkpoint("issue9_01_lx17_uniform_light_zh_bold")

    # 2. Switch to English 26-key -> 中/En highlights bold 'En'
    d.tap_key("luanxu17_uniform", "lang", state=s, pause_s=0.3)
    d.checkpoint("issue9_02_en26_light_en_bold")

    # 3. Flick up on English 26-key lang key -> opens SettingsActivity directly
    d.flick_lang_to_settings("en_qwerty26", state=s)
    assert_true(
        "SettingsActivity" in d.top_resumed_activity(),
        f"Flicking up on en26 lang key should open SettingsActivity, got {d.top_resumed_activity()}",
    )
    d.press_back(pause_s=0.8)
    assert_true(
        "ImeTestHarnessActivity" in d.top_resumed_activity(),
        f"Back from Settings should return to harness, got {d.top_resumed_activity()}",
    )

    # 4. Switch to English T9 (still in English mode) -> verify bold 'en' on T9 layout
    d.set_pref(english_mode="T9_9")
    s_t9 = d.query_state()
    d.checkpoint("issue9_03_ent9_light_en_bold")

    # Switch back to Chinese & verify Split 3x3 bold '中'
    d.tap_key("en_t9", "lang", state=s_t9, pause_s=0.3)
    d.set_pref(grid_style="SPLIT_3X3", english_mode="QWERTY_26")
    d.checkpoint("issue9_04_lx17_split_light_zh_bold")

    # 5. Back to Uniform 6-col: Long-press 中/En -> slide left to "⚙ 设置" -> launches SettingsActivity
    d.set_pref(grid_style="UNIFORM_6COL")
    s_u = d.open_harness(mode="text", clear=True)
    orig_u_inset = s_u.ime_inset_px
    d.long_press_slide_key(
        "luanxu17_uniform",
        "lang",
        slide_dx_dp=-65.0,
        hold_ms=420,
        on_popup_open=lambda: d.checkpoint("issue9_05_lang_popup_open"),
        on_popup_slide=lambda: d.checkpoint("issue9_06_lang_popup_slide_settings"),
        state=s_u,
    )
    time.sleep(0.6)
    assert_true(
        "SettingsActivity" in d.top_resumed_activity(),
        f"Long-press lang -> slide to Settings must open SettingsActivity, got {d.top_resumed_activity()}",
    )
    d.press_back(pause_s=0.8)
    assert_true(
        "ImeTestHarnessActivity" in d.top_resumed_activity(),
        f"Back from Settings should return to harness, got {d.top_resumed_activity()}",
    )

    # 6. Long-press 中/En -> select "↕ 高度调节" -> opens inline height resize bar; repeat -> closes it
    s_u2 = d.query_state()
    d.long_press_slide_key(
        "luanxu17_uniform",
        "lang",
        slide_dx_dp=20.0,
        hold_ms=420,
        state=s_u2,
    )
    time.sleep(0.3)
    s_resizing = d.query_state()
    assert_true(
        s_resizing.ime_inset_px > orig_u_inset + int(20 * s_u2.density),
        f"Selecting height resize from lang popup must show resize bar (orig={orig_u_inset}, now={s_resizing.ime_inset_px})",
    )
    d.long_press_slide_key(
        "luanxu17_uniform",
        "lang",
        slide_dx_dp=20.0,
        hold_ms=420,
        on_popup_open=lambda: d.checkpoint("issue9_07_lang_popup_height_active"),
        state=s_resizing,
        resize_bar_visible=True,
    )
    time.sleep(0.3)
    assert_true(
        abs(d.query_state().ime_inset_px - orig_u_inset) <= 8,
        "Selecting active height resize toggle from lang popup must close inline resize bar",
    )

    # 7. Dark mode visual verification for both Chinese and English bold indicators
    d.set_night_mode(True)
    s_dark = d.open_harness(mode="text", clear=True)
    d.checkpoint("issue9_08_lx17_dark_zh_bold")
    d.tap_key("luanxu17_uniform", "lang", state=s_dark, pause_s=0.3)
    d.checkpoint("issue9_09_en26_dark_en_bold")

    # Restore clean Light mode & Chinese main mode
    d.tap_key("en_qwerty26", "lang", state=s_dark, pause_s=0.3)
    d.set_night_mode(False)


def sc_dismiss_button(d: AvdImeDriver) -> None:
    """Issue #10: Crisp Canvas-drawn idle toolbar dismiss chevron, vertical centering, 48dp hit target, and Light/Dark themes."""
    d.set_night_mode(False)
    d.set_pref(
        grid_style="UNIFORM_6COL",
        finals_hint=True,
        english_mode="QWERTY_26",
        height_portrait_dp=268,
        theme_id="default",
    )
    s = d.open_harness(mode="text", clear=True)
    assert_true(s.ime_visible, "IME must be visible before tapping dismiss button (light)")
    d.checkpoint("issue10_01_dismiss_light_default")

    # 1. Tap center of 48dp dismiss button hotzone in Light mode -> IME hides cleanly
    _, ct, cr, cb = d.candidate_bar_bounds(s)
    dismiss_x = cr - int(24 * s.density)
    dismiss_y = (ct + cb) // 2
    d.tap(dismiss_x, dismiss_y, pause_s=0.45)
    s_hidden = d.query_state()
    assert_true(
        not s_hidden.ime_visible and s_hidden.ime_inset_px == 0,
        f"Tapping dismiss button in light mode must hide IME (visible={s_hidden.ime_visible}, inset={s_hidden.ime_inset_px})",
    )
    d.checkpoint("issue10_02_dismiss_hidden_light")

    # 2. Switch to Dark mode (default theme), re-show IME, inspect chevron & tap within 48dp hit target
    d.set_night_mode(True)
    s_dark = d.open_harness(mode="text", clear=True)
    assert_true(s_dark.ime_visible, "IME must be visible in dark mode before tapping dismiss button")
    d.checkpoint("issue10_03_dismiss_dark_default")

    _, ct_d, cr_d, cb_d = d.candidate_bar_bounds(s_dark)
    d.tap(cr_d - int(12 * s_dark.density), (ct_d + cb_d) // 2, pause_s=0.45)
    s_dark_hidden = d.query_state()
    assert_true(
        not s_dark_hidden.ime_visible and s_dark_hidden.ime_inset_px == 0,
        f"Tapping dismiss button hotzone in dark mode must hide IME (visible={s_dark_hidden.ime_visible}, inset={s_dark_hidden.ime_inset_px})",
    )

    # 3. Verify theme palette updates dismiss chevron cleanly on non-default theme (Solarized Dark)
    d.set_pref(theme_id="solarized")
    s_sol = d.open_harness(mode="text", clear=True)
    assert_true(s_sol.ime_visible, "IME must be visible for Solarized Dark theme check")
    d.checkpoint("issue10_04_dismiss_dark_solarized")

    _, ct_s, cr_s, cb_s = d.candidate_bar_bounds(s_sol)
    d.tap(cr_s - int(24 * s_sol.density), (ct_s + cb_s) // 2, pause_s=0.45)
    s_sol_hidden = d.query_state()
    assert_true(
        not s_sol_hidden.ime_visible and s_sol_hidden.ime_inset_px == 0,
        f"Tapping dismiss button in Solarized Dark must hide IME (visible={s_sol_hidden.ime_visible}, inset={s_sol_hidden.ime_inset_px})",
    )

    # Restore clean defaults
    d.set_pref(theme_id="default")
    d.set_night_mode(False)


def sc_key_hint_alignment(d: AvdImeDriver) -> None:
    """Issue #11: Optical centering of fullwidth punctuation (！, ：, ？, 、, ，, 。) and readable, aligned flick-down hints (*, ……, ‘’, _, ——)."""
    d.set_night_mode(False)
    d.set_pref(
        grid_style="UNIFORM_6COL",
        finals_hint=True,
        english_mode="QWERTY_26",
        height_portrait_dp=268,
        theme_id="default",
    )
    s = d.open_harness(mode="text", clear=True)
    assert_true(s.ime_visible, "IME must be visible for Issue #11 uniform 268dp light check")
    d.checkpoint("issue11_01_uniform_268dp_light")

    # Verify flick gestures on the Issue #11 / #40 spotlight keys still commit exact symbols
    d.flick_key("luanxu17_uniform", "z", direction="down", state=s)
    d.flick_key("luanxu17_uniform", "l", direction="down", state=s)
    d.flick_key("luanxu17_uniform", "d", direction="down", state=s)
    d.flick_key("luanxu17_uniform", "y", direction="down", state=s)
    d.flick_key("luanxu17_uniform", "l", direction="up", state=s)
    s_sym = d.query_state()
    assert_eq(s_sym.text, "×……_——！", "Flick hints on Zh/L/D/Y/L-up must commit ×……_——！")

    d.flick_key("luanxu17_uniform", "m", direction="down", state=s)
    s_quote = d.query_state()
    assert_eq(s_quote.text, "×……_——！‘’", "Flick down on MS must commit paired ‘’")
    assert_eq(s_quote.sel_start, len("×……_——！‘"), "Cursor must land inside paired ‘’")

    # Dark mode at standard height
    d.set_night_mode(True)
    s_dark = d.open_harness(mode="text", clear=True)
    assert_true(s_dark.ime_visible, "IME must be visible for Issue #11 uniform 268dp dark check")
    d.checkpoint("issue11_02_uniform_268dp_dark")

    # Smaller keyboard height (200dp) in Light mode (Uniform 6-col)
    d.set_night_mode(False)
    d.set_pref(height_portrait_dp=200)
    s_small = d.open_harness(mode="text", clear=True)
    assert_eq(s_small.height_portrait_dp, 200, "Portrait height must apply 200dp")
    d.checkpoint("issue11_03_uniform_200dp_light")

    # Split 3x3 at standard height (268dp) and smaller height (200dp)
    d.set_pref(grid_style="SPLIT_3X3", height_portrait_dp=268)
    s_split = d.open_harness(mode="text", clear=True)
    assert_true(s_split.ime_visible, "IME must be visible for Issue #11 split 268dp check")
    d.checkpoint("issue11_04_split_268dp_light")

    d.set_pref(height_portrait_dp=200)
    s_split_small = d.open_harness(mode="text", clear=True)
    assert_eq(s_split_small.height_portrait_dp, 200, "Split portrait height must apply 200dp")
    d.checkpoint("issue11_05_split_200dp_light")

    # Uniform 6-col with finals hints disabled
    d.set_pref(grid_style="UNIFORM_6COL", finals_hint=False, height_portrait_dp=268)
    s_no_finals = d.open_harness(mode="text", clear=True)
    assert_true(s_no_finals.ime_visible, "IME must be visible for Issue #11 no-finals check")
    d.checkpoint("issue11_06_uniform_no_finals")

    # Restore clean defaults
    d.set_pref(grid_style="UNIFORM_6COL", finals_hint=True, height_portrait_dp=268, theme_id="default")
    d.set_night_mode(False)


def sc_cross_popup_2d(d: AvdImeDriver) -> None:
    """Issue #24: Verify 2D 4-way cross long-press layout, default UP commit, edge flipping, and EN accents."""
    d.set_night_mode(False)
    d.set_pref(
        grid_style="UNIFORM_6COL",
        finals_hint=True,
        english_mode="QWERTY_26",
        english_auto_cap=False,
        height_portrait_dp=268,
        theme_id="default",
        theme_appearance_mode="FOLLOW_SYSTEM",
    )
    s = d.open_harness(mode="text", clear=True)

    # 1. Luanxu 17 center key WZ (UP='9', DOWN='=', LEFT=[w, W], RIGHT 2x2=[z e]/[Z E])
    # 1a. Hold & release in place -> commits UP default '9'
    d.long_press_key(
        "luanxu17_uniform",
        "w",
        hold_ms=420,
        on_hold=lambda: d.checkpoint("issue24_01_lx_wz_cross_open"),
        state=s,
    )
    assert_eq(d.query_state().text, "6", "Issue #24: Release without sliding on WZ must commit UP symbol '6'")

    # 1b. Slide DOWN on WZ -> commits '='
    d.long_press_slide_key(
        "luanxu17_uniform",
        "w",
        slide_dx_dp=0.0,
        slide_dy_dp=56.0,
        hold_ms=420,
        on_popup_slide=lambda: d.checkpoint("issue24_02_lx_wz_slide_down"),
        state=s,
    )
    assert_eq(d.query_state().text, "6=", "Issue #24: Slide down on WZ must commit '='")

    # 1c. Slide RIGHT bottom row on WZ -> commits 'E'
    d.long_press_slide_key(
        "luanxu17_uniform",
        "w",
        slide_dx_dp=104.0,
        slide_dy_dp=20.0,
        hold_ms=420,
        on_popup_slide=lambda: d.checkpoint("issue24_03_lx_wz_slide_right_upper"),
        state=s,
    )
    assert_eq(d.query_state().text, "6=E", "Issue #24: Slide right-bottom on WZ must commit 'E'")

    # 2. Edge keys in Luanxu 17: left edge 'L' flips to RIGHT; right edge 'MS' flips to LEFT; Row 4 comma flips DOWN->UP
    d.clear_text()
    d.long_press_key(
        "luanxu17_uniform",
        "l",
        hold_ms=420,
        on_hold=lambda: d.checkpoint("issue24_04_lx_l_left_edge"),
        state=s,
    )
    assert_eq(d.query_state().text, "！", "Issue #24: Hold-release on left-edge L commits UP '！'")

    d.clear_text()
    d.long_press_key(
        "luanxu17_uniform",
        "m",
        hold_ms=420,
        on_hold=lambda: d.checkpoint("issue24_05_lx_ms_right_edge"),
        state=s,
    )
    assert_eq(d.query_state().text, "“”", "Issue #24: Hold-release on right-edge MS commits UP '“”'")

    d.clear_text()
    d.long_press_key(
        "luanxu17_uniform",
        "comma",
        hold_ms=420,
        on_hold=lambda: d.checkpoint("issue24_06_lx_row4_comma_flip"),
        state=s,
    )
    assert_eq(d.query_state().text, "。", "Issue #24: Hold-release on Row 4 comma commits UP '。'")

    # 3. Switch to English 26-key QWERTY -> verify opposite-case, accents, and left-edge 'q' & 'a' flip
    d.tap_key("luanxu17_uniform", "lang", state=s, pause_s=0.3)
    d.clear_text()

    # 3a. Key 'e' (UP='3', DOWN='#', LEFT='E', RIGHT=2x3 accents)
    d.long_press_slide_key(
        "en_qwerty26",
        "e",
        slide_dx_dp=-48.0,
        slide_dy_dp=0.0,
        hold_ms=420,
        on_popup_open=lambda: d.checkpoint("issue24_07_en_e_cross_open"),
        on_popup_slide=lambda: d.checkpoint("issue24_08_en_e_slide_left_upper"),
        state=s,
    )
    assert_eq(d.query_state().text, "E", "Issue #24: Slide left on lowercase 'e' must commit opposite-case 'E'")

    # 3b. Slide right on 'e' -> commits accented vowel
    d.long_press_slide_key(
        "en_qwerty26",
        "e",
        slide_dx_dp=50.0,
        slide_dy_dp=-18.0,
        hold_ms=420,
        state=s,
    )
    assert_true(
        d.query_state().text in ("Eè", "Eé", "Eê", "Eë", "Eē", "Eė"),
        f"Issue #24: Slide right on 'e' should commit accented e, got {d.query_state().text!r}",
    )

    # 3c. Left-edge 'q' and near-left 'a' flip all candidates to RIGHT
    d.clear_text()
    d.long_press_key(
        "en_qwerty26",
        "q",
        hold_ms=420,
        on_hold=lambda: d.checkpoint("issue24_09_en_q_left_edge"),
        state=s,
    )
    assert_eq(d.query_state().text, "1", "Issue #24: Hold-release on EN 'q' commits UP '1'")

    d.clear_text()
    d.long_press_key(
        "en_qwerty26",
        "a",
        hold_ms=420,
        on_hold=lambda: d.checkpoint("issue24_10_en_a_near_left_edge"),
        state=s,
    )
    assert_eq(d.query_state().text, "@", "Issue #24: Hold-release on EN 'a' commits UP '@'")

    # 4. Switch back to Chinese and verify Split 3x3 center punctuation strip ('，' -> slide left -> English ',')
    d.tap_key("en_qwerty26", "lang", state=s, pause_s=0.3)
    d.set_pref(grid_style="SPLIT_3X3")
    s_split = d.open_harness(mode="text", clear=True)
    d.long_press_slide_key(
        "luanxu17_split",
        "p0",
        slide_dx_dp=-44.0,
        slide_dy_dp=0.0,
        hold_ms=420,
        on_popup_slide=lambda: d.checkpoint("issue24_11_split_p0_en_comma_badge"),
        state=s_split,
    )
    assert_eq(d.query_state().text, ",", "Issue #24: Split 3x3 p0 slide left must commit half-width English ','")
    d.set_pref(grid_style="UNIFORM_6COL")

    # 5. Dark theme visual check on Luanxu 17 WZ cross popup
    d.set_night_mode(True)
    s_dark = d.open_harness(mode="text", clear=True)
    d.long_press_key(
        "luanxu17_uniform",
        "w",
        hold_ms=420,
        on_hold=lambda: d.checkpoint("issue24_12_dark_lx_wz_cross"),
        state=s_dark,
    )
    d.set_night_mode(False)
    d.set_pref(english_auto_cap=True)


def sc_focus_cursor_autocommit(d: AvdImeDriver) -> None:
    """
    End-to-end verification for Issue #27 (Auto-commit on cursor & focus change):
    - Route 2: inline top-candidate preview in EditText + real pinyin/pills in CandidateBarView
    - Option B: single/odd Luanxu 17 keys ('d' -> '的', 'wxd' -> '我的') auto-commit top candidate
    - Same-field cursor moves (start, middle, end) auto-commit cleanly and place cursor accurately
    - Disambiguation pill & partial selection auto-commit without leaking pinyin/raw codes
    - Cross-field focus switch (Primary -> Secondary EditText) commits Primary without polluting Secondary
    - External Submit & Submit+Clear (restarting=true) read top candidate directly and clear RIME
    - English T9 (shifted, NO trailing space), English 26-key QWERTY (literal rawInput), Emoji search isolation
    """
    d.set_night_mode(False)
    d.set_pref(grid_style="UNIFORM_6COL", finals_hint=True, english_mode="QWERTY_26", english_auto_cap=False, height_portrait_dp=268)
    s = d.open_harness(mode="multi_focus", clear=True)
    cl, ct, cr, cb = d.candidate_bar_bounds(s)
    pill_y = ct + int(12 * s.density)
    cand_y = ct + int(41 * s.density)

    # 1. Same-field cursor move to START (offset 0) during Luanxu 17 composing:
    #    Seed "甲乙", compose "ztgm" ("中国") -> tap before "甲" (pos 0) -> auto-commits "甲乙中国",
    #    cursor lands at 0, candidate bar clears, next input inserts at pos 0.
    d.set_text("甲乙", cursor=2)
    d.tap_keys("luanxu17_uniform", ["z", "t", "g", "m"], state=s)
    time.sleep(0.25)
    assert_eq(d.query_state().text, "甲乙中国", "Issue #27: inline preview should show '甲乙中国'")
    d.checkpoint("issue27_01_composing_before_cursor_move")

    x0, y0 = d.query_char_pos(0)
    d.tap(max(4, x0 - int(4 * s.density)), y0, pause_s=0.3)
    st = d.query_state()
    assert_eq(st.text, "甲乙中国", "Issue #27: moving cursor to start must auto-commit '中国'")
    assert_eq(st.sel_start, 0, "Issue #27: cursor must land at offset 0")
    d.checkpoint("issue27_02_after_cursor_move_start")

    # Typing 'd' + Space at offset 0 inserts '的' right at the beginning
    d.tap_key("luanxu17_uniform", "d", state=s, pause_s=0.2)
    d.tap_key("luanxu17_uniform", "space", state=s, pause_s=0.25)
    st = d.query_state()
    assert_eq(st.text, "的甲乙中国", "Issue #27: typing after cursor move to 0 must insert at position 0")

    # 2. Same-field cursor move to MIDDLE & END when trailing text exists:
    #    Seed "前后" with cursor at 1 -> compose "tysm" ("听说") -> tap after "后" (end, offset 4)
    d.set_text("前后", cursor=1)
    d.tap_keys("luanxu17_uniform", ["t", "y", "s", "m"], state=s)
    time.sleep(0.25)
    assert_eq(d.query_state().text, "前听说后", "Issue #27: mid-text composing should preview '前听说后'")
    x_end, y_end = d.query_char_pos(4)
    d.tap(x_end + int(10 * s.density), y_end, pause_s=0.3)
    st = d.query_state()
    assert_eq(st.text, "前听说后", "Issue #27: tapping after composing span must auto-commit '听说'")
    assert_eq(st.sel_start, 4, "Issue #27: cursor must land at end offset 4")

    # Tap inside composed text (offset 2, between 听 and 说) while composing again
    d.set_text("前", cursor=1)
    d.tap_keys("luanxu17_uniform", ["t", "y", "s", "m"], state=s)
    time.sleep(0.25)
    x_mid, y_mid = d.query_char_pos(2)
    d.tap(x_mid, y_mid, pause_s=0.3)
    st = d.query_state()
    assert_eq(st.text, "前听说", "Issue #27: tapping inside composing span must keep '听说' committed")
    assert_true(st.sel_start in (1, 2), f"Issue #27: cursor should move near tapped offset 2, got {st.sel_start}")

    # 3. Option B: single key 'd' -> '的' and odd 3-key 'wxd' -> '我的' submitted directly via Submit button
    s_mf = d.clear_text()
    d.tap_key("luanxu17_uniform", "d", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "的", "Issue #27 Option B: single key 'd' must preview '的'")
    d.checkpoint("issue27_03_option_b_single_key_d")
    d.tap_rect_center(s_mf.submit_rect, pause_s=0.3)
    assert_eq(d.query_state().last_submitted_text, "的", "Issue #27 Option B: Submit after 'd' must read '的'")

    d.clear_text()
    d.tap_keys("luanxu17_uniform", ["w", "x", "d"], state=s)
    time.sleep(0.25)
    assert_eq(d.query_state().text, "我的", "Issue #27 Option B: odd 3-key 'wxd' must preview '我的'")
    d.tap_rect_center(s_mf.submit_rect, pause_s=0.3)
    assert_eq(d.query_state().last_submitted_text, "我的", "Issue #27 Option B: Submit after 'wxd' must read '我的'")

    # 4. Disambiguation pill + partial selection auto-commit on focus switch
    d.clear_text()
    d.tap_keys("luanxu17_uniform", ["t", "y", "s", "m"], state=s)
    time.sleep(0.25)
    d.tap(cl + int(84 * s.density), pill_y, pause_s=0.25)
    teng_top = d.query_state().text
    assert_true(
        len(teng_top) >= 1 and teng_top != "听说" and not teng_top.isascii(),
        f"Issue #27: 'teng' pill preview should be non-ASCII Hanzi, got {teng_top!r}",
    )
    d.tap_rect_center(s_mf.secondary_rect, pause_s=0.35)
    st = d.query_state()
    assert_eq(st.text, teng_top, "Issue #27: switching focus after 'teng' pill must auto-commit filtered top candidate")
    assert_eq(st.focused_field, "secondary", "Issue #27: focus must move cleanly to secondary field")

    # Partial selection: tysm -> select '听' -> switch focus to secondary -> Primary keeps confirmedPrefix+top (never '听sm')
    d.clear_text()
    d.tap_keys("luanxu17_uniform", ["t", "y", "s", "m"], state=s)
    time.sleep(0.25)
    d.tap(cl + int(85 * s.density), cand_y, pause_s=0.25)
    partial_preview = d.query_state().text
    assert_true(
        len(partial_preview) == 2 and partial_preview.startswith("听") and not partial_preview.isascii(),
        f"Issue #27: partial selection '听' on tysm should preview 2-char Hanzi starting with '听', got {partial_preview!r}",
    )
    d.tap_rect_center(s_mf.secondary_rect, pause_s=0.35)
    assert_eq(
        d.query_state().text,
        partial_preview,
        "Issue #27: focus switch after partial selection '听' must keep exact inline preview (never '听sm')",
    )

    # 5. Cross-field focus switch (Primary -> Secondary) + follow-up typing in Secondary
    d.clear_text()
    d.tap_keys("luanxu17_uniform", ["t", "y", "s", "m"], state=s)
    time.sleep(0.25)
    d.tap_rect_center(s_mf.secondary_rect, pause_s=0.35)
    st = d.query_state()
    assert_eq(st.text, "听说", "Issue #27: Primary EditText must auto-commit '听说' on focus switch")
    assert_eq(st.secondary_text, "", "Issue #27: Secondary EditText must start empty without pollution")
    assert_eq(st.focused_field, "secondary", "Issue #27: Secondary EditText must hold focus")
    d.checkpoint("issue27_04_after_focus_switch")

    d.tap_keys("luanxu17_uniform", ["z", "t", "g", "m"], state=s)
    d.tap_key("luanxu17_uniform", "space", state=s, pause_s=0.25)
    st = d.query_state()
    assert_eq(st.text, "听说", "Issue #27: Typing in Secondary must not modify Primary")
    assert_eq(st.secondary_text, "中国", "Issue #27: Follow-up input must land cleanly in Secondary")

    # 6. Submit & Clear (restarting=true chat-send flow)
    d.clear_text()
    d.tap_keys("luanxu17_uniform", ["z", "t", "g", "m"], state=s)
    time.sleep(0.25)
    d.tap_rect_center(s_mf.submit_clear_rect, pause_s=0.35)
    st = d.query_state()
    assert_eq(st.last_submitted_text, "中国", "Issue #27: Submit & Clear must synchronously capture '中国'")
    assert_eq(st.text, "", "Issue #27: Submit & Clear must leave Primary empty without writing back stale text")
    d.checkpoint("issue27_05_after_submit_clear")

    # 7. English T9 (Shift + 43556 -> 'Hello', NO trailing space on focus switch)
    d.set_pref(english_mode="T9_9")
    d.clear_text()
    d.tap_key("luanxu17_uniform", "lang", state=s, pause_s=0.35)
    d.tap_key("en_t9", "shift", state=s, pause_s=0.15)
    d.tap_keys("en_t9", ["4", "3", "5", "5", "6"], state=s)
    time.sleep(0.25)
    assert_eq(d.query_state().text, "Hello", "Issue #27: English T9 shifted preview should be 'Hello' (no trailing space)")
    d.checkpoint("issue27_06_en_t9_composing")
    d.tap_rect_center(s_mf.secondary_rect, pause_s=0.35)
    assert_eq(d.query_state().text, "Hello", "Issue #27: English T9 auto-commit must NOT append trailing space")

    # 8. English 26-key QWERTY: literal rawInput 'hai' preserved (NOT expanded to 'hail')
    d.set_pref(english_mode="QWERTY_26")
    d.clear_text()
    d.tap_keys("en_qwerty26", ["h", "a", "i"], state=s)
    time.sleep(0.25)
    d.tap_rect_center(s_mf.secondary_rect, pause_s=0.35)
    assert_eq(d.query_state().text, "hai", "Issue #27: English 26-key QWERTY auto-commit must keep literal 'hai'")

    # Switch back to Luanxu 17
    d.tap_key("en_qwerty26", "lang", state=s, pause_s=0.3)

    # 9. Emoji inline search isolation: tapping Primary EditText during emoji search must not leak text
    d.set_text("已有", cursor=2)
    d.flick_key("luanxu17_uniform", "sym", direction="up", state=s)
    time.sleep(0.3)
    dl, dt, dr, db = d.keyboard_deck_bounds(s)
    d.tap(int(dl + 38 * s.density), int(db - 62 * s.density), pause_s=0.35)
    d.tap_keys("luanxu17_uniform", ["z", "t", "g", "m"], state=s)
    time.sleep(0.25)
    assert_eq(d.query_state().text, "已有", "Issue #27: Emoji search composing must not leak into host EditText")
    x_e, y_e = d.query_char_pos(0)
    d.tap(x_e, y_e, pause_s=0.3)
    assert_eq(d.query_state().text, "已有", "Issue #27: Cursor tap during emoji search must not commit into host EditText")

    # 10. Dark mode visual checkpoint
    d.set_night_mode(True)
    s_dark = d.open_harness(mode="multi_focus", clear=True)
    d.tap_keys("luanxu17_uniform", ["t", "y", "s", "m"], state=s_dark)
    time.sleep(0.25)
    d.checkpoint("issue27_07_dark_composing")
    d.tap_rect_center(s_dark.secondary_rect, pause_s=0.35)
    assert_eq(d.query_state().text, "听说", "Issue #27 Dark: focus switch must auto-commit '听说'")
    d.checkpoint("issue27_08_dark_after_switch")
    d.set_night_mode(False)
    d.set_pref(english_auto_cap=True)


def sc_rime_redeploy(d: AvdImeDriver) -> None:
    """Regression test: tapping Redeploy in Settings must preserve live Chinese IME input."""
    import re

    d.set_night_mode(False)
    s = d.open_harness(mode="text", clear=True)
    d.set_pref(grid_style="UNIFORM_6COL", finals_hint=True, english_mode="QWERTY_26", height_portrait_dp=268)
    s = d.open_harness(mode="text", clear=True)

    # Confirm Chinese composing works before redeploy
    d.tap_keys("luanxu17_uniform", ["z", "t", "g", "m"], state=s)
    time.sleep(0.25)
    d.tap_key("luanxu17_uniform", "space", state=s)
    time.sleep(0.2)
    assert_eq(d.query_state().text, "中国", "Before redeploy, ztgm+space should commit 中国")

    # Open Settings -> General & Clipboard, scroll to the RIME redeploy button, and tap it
    d.shell("logcat", "-c")
    d.shell("am", "start", "-n", "info.genzj.yaime/.settings.SettingsActivity")
    time.sleep(0.8)
    assert_true(d.tap_ui_text("通用与剪贴板", pause_s=0.6), "Should open GeneralSettingsActivity")
    for _ in range(4):
        d.shell("input", "swipe", "540", "1900", "540", "400", "250")
        time.sleep(0.3)
    d.shell("uiautomator", "dump", "/sdcard/yaime_redeploy_ui.xml")
    xml = d.shell("cat", "/sdcard/yaime_redeploy_ui.xml")
    m = re.search(r'text="重新部署 RIME 词库"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
    assert_true(m is not None, "Could not locate Redeploy button in GeneralSettingsActivity")
    bx = (int(m.group(1)) + int(m.group(3))) // 2
    by = (int(m.group(2)) + int(m.group(4))) // 2
    d.checkpoint("rime_redeploy_settings_button")
    d.shell("input", "tap", str(bx), str(by))

    # Wait for deploy: success and post-deploy pruning
    deadline = time.time() + 45.0
    deploy_ok = False
    while time.time() < deadline:
        logs = d.shell("logcat", "-d", "-s", "YaIME-RimeJNI", "YaIME-RimeEngine")
        if "deploy: success" in logs and "Pruned raw dictionary sources" in logs:
            deploy_ok = True
            break
        time.sleep(0.5)
    assert_true(deploy_ok, "Redeploy did not complete and prune raw dictionary sources in time")
    time.sleep(0.5)
    d.press_back(pause_s=0.3)

    # Return to harness and verify Chinese input still composes (not raw ASCII passthrough)
    s = d.open_harness(mode="text", clear=True)
    d.tap_keys("luanxu17_uniform", ["z", "t", "g", "m"], state=s)
    time.sleep(0.25)
    d.checkpoint("rime_redeploy_after_composing")
    d.tap_key("luanxu17_uniform", "space", state=s)
    time.sleep(0.2)
    assert_eq(d.query_state().text, "中国", "After redeploy, ztgm+space must still commit 中国")

    # Also verify yaime_extras overlay entry works on device: ltltlt -> 龘
    d.clear_text()
    d.tap_keys("luanxu17_uniform", ["l", "t", "l", "t", "l", "t"], state=s)
    time.sleep(0.25)
    d.tap_key("luanxu17_uniform", "space", state=s)
    time.sleep(0.2)
    assert_eq(d.query_state().text, "龘", "After redeploy, ltltlt+space should commit 龘")


def sc_en_auto_space_punct(d: AvdImeDriver) -> None:
    """Regression test for Issues #26 & #28 (English auto-space retraction WITHOUT trailing space)."""
    d.set_pref(grid_style="UNIFORM_6COL", english_mode="QWERTY_26", english_auto_cap=False, height_portrait_dp=268)
    s = d.open_harness(mode="text", clear=True)
    d.tap_key("luanxu17_uniform", "lang", state=s, pause_s=0.3)

    cl, ct, cr, cb = d.candidate_bar_bounds(s)
    cand_y = cb - int(17 * s.density)

    # 1. QWERTY candidate tap -> 'hello ' -> ',' retracts auto-space with NO trailing space -> 'hello,'
    d.tap_keys("en_qwerty26", ["h", "e", "l", "l", "o"], state=s)
    time.sleep(0.25)
    d.tap(cl + int(34 * s.density), cand_y, pause_s=0.25)
    assert_eq(d.query_state().text, "hello ", "Issue #26: Candidate tap should insert trailing space")
    d.tap_key("en_qwerty26", "comma", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "hello,", "Issue #26+#28: ',' after candidate tap must retract auto-space without appending space")
    d.checkpoint("issue26_01_qwerty_cand_comma")

    # 2. Chained ellipsis: 'Hey' + '.' + '.' + '.' -> 'Hey.' -> 'Hey..' -> 'Hey...'
    d.clear_text()
    d.tap_key("en_qwerty26", "shift", state=s, pause_s=0.12)
    d.tap_keys("en_qwerty26", ["h", "e", "y"], state=s)
    time.sleep(0.25)
    d.tap(cl + int(28 * s.density), cand_y, pause_s=0.25)
    assert_eq(d.query_state().text, "Hey ", "Issue #26: Candidate tap 'Hey' should insert trailing space")
    d.tap_key("en_qwerty26", "period", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "Hey.", "Issue #26+#28: First '.' should produce 'Hey.'")
    d.tap_key("en_qwerty26", "period", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "Hey..", "Issue #26+#28: Second '.' should produce 'Hey..'")
    d.tap_key("en_qwerty26", "period", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "Hey...", "Issue #26+#28: Third '.' should produce 'Hey...'")
    d.checkpoint("issue26_02_hey_ellipsis")

    # 2b. Manual Space after 'Hey...' followed by word resumes normal RIME composing
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.2)
    d.tap_keys("en_qwerty26", ["w", "o", "r", "l", "d"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "Hey... world ", "Issue #26+#28: Typing after 'Hey... ' should yield 'Hey... world '")

    # 2c. Manual Space after 'hey.' must not be retracted by ','
    d.clear_text()
    d.tap_keys("en_qwerty26", ["h", "e", "y"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    d.tap_key("en_qwerty26", "period", state=s, pause_s=0.25)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    d.tap_key("en_qwerty26", "comma", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "hey. ,", "Issue #26+#28: Manual Space after 'hey.' must not be retracted")

    # 2d. Composing word directly into triggering symbol (no candidate tap): 'Good' + ',' -> 'Good,' -> '.' -> 'Good,.'
    d.clear_text()
    d.tap_key("en_qwerty26", "shift", state=s, pause_s=0.12)
    d.tap_keys("en_qwerty26", ["g", "o", "o", "d"], state=s)
    d.tap_key("en_qwerty26", "comma", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "Good,", "Issue #26+#28: 'Good' + ',' must commit 'Good,' without trailing space")
    d.tap_key("en_qwerty26", "period", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "Good,.", "Issue #26+#28: '.' after 'Good,' must produce 'Good,.'")
    d.checkpoint("issue26_02b_good_direct_comma_dot")

    # 2e. Composing word directly into non-triggering symbol keeps no space: 'Good' + '-' -> 'Good-'
    d.clear_text()
    d.tap_key("en_qwerty26", "shift", state=s, pause_s=0.12)
    d.tap_keys("en_qwerty26", ["g", "o", "o", "d"], state=s)
    d.flick_key("en_qwerty26", "s", direction="down", state=s)
    time.sleep(0.25)
    assert_eq(d.query_state().text, "Good-", "Issue #26: 'Good' + '-' without candidate tap must not add trailing space")

    # 3. QWERTY composing + Space -> 'hello ' -> '.' retracts space -> 'hello.'
    d.clear_text()
    d.tap_keys("en_qwerty26", ["h", "e", "l", "l", "o"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "hello ", "Issue #26: QWERTY Space should insert trailing space")
    d.tap_key("en_qwerty26", "period", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "hello.", "Issue #26+#28: '.' after QWERTY Space must retract space without appending space")

    # 4. QWERTY candidate tap + flick '?' retracts space -> 'hello?'
    d.clear_text()
    d.tap_keys("en_qwerty26", ["h", "e", "l", "l", "o"], state=s)
    time.sleep(0.25)
    d.tap(cl + int(34 * s.density), cand_y, pause_s=0.25)
    d.flick_key("en_qwerty26", "comma", direction="up", state=s)
    time.sleep(0.25)
    assert_eq(d.query_state().text, "hello?", "Issue #26+#28: '?' flick after candidate tap must produce 'hello?'")

    # 5. Keep-space symbols: '-', '%', '(', "'" must NOT retract auto-space
    for key, direction, expected, label in [
        ("s", "down", "hello -", "-"),
        ("t", "down", "hello %", "%"),
        ("o", "down", "hello (", "("),
        ("comma", "down", "hello '", "'"),
    ]:
        d.clear_text()
        d.tap_keys("en_qwerty26", ["h", "e", "l", "l", "o"], state=s)
        d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
        d.flick_key("en_qwerty26", key, direction=direction, state=s)
        time.sleep(0.25)
        assert_eq(d.query_state().text, expected, f"Issue #26: '{label}' must keep auto-space")

    # 6. Manual Space after word must NOT be retracted by ','
    d.clear_text()
    d.tap_keys("en_qwerty26", ["h", "e", "l", "l", "o"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    d.tap_key("en_qwerty26", "comma", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "hello  ,", "Issue #26: Manual Space must NOT be retracted by ','")

    # 7. Switching to Chinese and back to English resets auto-space state
    d.clear_text()
    d.tap_keys("en_qwerty26", ["h", "e", "l", "l", "o"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    d.tap_key("en_qwerty26", "lang", state=s, pause_s=0.3)
    d.tap_key("luanxu17_uniform", "lang", state=s, pause_s=0.3)
    d.tap_key("en_qwerty26", "comma", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "hello ,", "Issue #26: Switching EN->ZH->EN must reset auto-space state")

    # 8. External cursor movement resets auto-space state (DPAD_LEFT then DPAD_RIGHT)
    d.clear_text()
    d.tap_keys("en_qwerty26", ["h", "e", "l", "l", "o"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    d.shell("input", "keyevent", "21")  # KEYCODE_DPAD_LEFT
    time.sleep(0.15)
    d.shell("input", "keyevent", "22")  # KEYCODE_DPAD_RIGHT
    time.sleep(0.15)
    d.tap_key("en_qwerty26", "comma", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "hello ,", "Issue #26: Cursor move must reset auto-space state")

    # 9. Mid-text candidate tap + ',' retracts space without adding trailing space
    d.set_text("foo-bar", cursor=4)
    time.sleep(0.2)
    d.tap_keys("en_qwerty26", ["h", "e", "l", "l", "o"], state=s)
    time.sleep(0.2)
    d.tap(cl + int(34 * s.density), cand_y, pause_s=0.25)
    assert_eq(d.query_state().text, "foo-hello bar", "Issue #26: Mid-text candidate tap should commit 'foo-hello bar'")
    d.tap_key("en_qwerty26", "comma", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "foo-hello,bar", "Issue #26+#28: Mid-text ',' should retract auto-space without adding space")

    # 10. T9 English: 43556 + Space + ',' -> 'hello,' -> '.' -> 'hello,.'
    d.set_pref(english_mode="T9_9")
    d.clear_text()
    time.sleep(0.3)
    d.tap_keys("en_t9", ["4", "3", "5", "5", "6"], state=s)
    d.tap_key("en_t9", "space", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "hello ", "Issue #26: T9 Space should insert trailing space")
    d.tap_key("en_t9", "p0", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "hello,", "Issue #26+#28: T9 ',' after Space must produce 'hello,'")
    d.tap_key("en_t9", "p1", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "hello,.", "Issue #26+#28: T9 chained '.' after ',' must produce 'hello,.'")
    d.checkpoint("issue26_03_t9_chained_punct")

    # 11. T9 English composing directly into ',' commits 'hello,' and chains '.' -> 'hello,.'
    d.clear_text()
    d.tap_keys("en_t9", ["4", "3", "5", "5", "6"], state=s)
    d.tap_key("en_t9", "p0", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "hello,", "Issue #26+#28: T9 composing directly into ',' must commit 'hello,'")
    d.tap_key("en_t9", "p1", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "hello,.", "Issue #26+#28: T9 '.' after 'hello,' must produce 'hello,.'")

    # Restore default modes
    d.tap_key("en_t9", "lang", state=s, pause_s=0.25)
    d.set_pref(english_mode="QWERTY_26", english_auto_cap=True)


def sc_en_auto_capitalize(d: AvdImeDriver) -> None:
    """Regression test for Issue #29 (English sentence-start auto-capitalization + Settings toggle)."""
    d.set_pref(grid_style="UNIFORM_6COL", english_mode="QWERTY_26", english_auto_cap=True, height_portrait_dp=268)
    s = d.open_harness(mode="text", clear=True)
    d.tap_key("luanxu17_uniform", "lang", state=s, pause_s=0.3)

    # 1. Fresh empty field auto-shifts QWERTY -> 'Hello world '
    d.checkpoint("issue29_01_qwerty_autoshift_on")
    d.tap_keys("en_qwerty26", ["h", "e", "l", "l", "o"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    d.tap_keys("en_qwerty26", ["w", "o", "r", "l", "d"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "Hello world ", "Issue #29: Empty field should capitalize first word only")

    # 2. Chained with Issue #26+#28: '.' retracts space -> manual Space -> auto-shifts next sentence
    d.tap_key("en_qwerty26", "period", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "Hello world.", "Issue #29+#28: '.' should produce 'Hello world.'")
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.2)
    d.tap_keys("en_qwerty26", ["n", "e", "x", "t"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "Hello world. Next ", "Issue #29: Word after '. ' must auto-capitalize")
    d.checkpoint("issue29_02_after_period_space")

    # 3. Single Shift tap cancels auto-cap to LOWER without triggering CapsLock
    d.clear_text()
    time.sleep(0.2)
    d.tap_key("en_qwerty26", "shift", state=s, pause_s=0.1)
    d.tap_keys("en_qwerty26", ["h", "i"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "hi ", "Issue #29: Tapping Shift must cancel auto-cap without entering CapsLock")

    # 4. Backspacing back to empty re-enables auto-cap
    d.clear_text()
    time.sleep(0.2)
    d.tap_key("en_qwerty26", "a", state=s)
    d.tap_key("en_qwerty26", "backspace", state=s, pause_s=0.2)
    d.tap_keys("en_qwerty26", ["h", "i"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "Hi ", "Issue #29: Backspacing to empty must re-enable auto-cap")

    # 5. Newline triggers auto-cap for next line (first Enter commits 'One', second inserts '\n')
    d.clear_text()
    time.sleep(0.2)
    d.tap_keys("en_qwerty26", ["o", "n", "e"], state=s)
    d.tap_key("en_qwerty26", "enter", state=s, pause_s=0.2)
    d.tap_key("en_qwerty26", "enter", state=s, pause_s=0.25)
    d.tap_keys("en_qwerty26", ["t", "w", "o"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "One\nTwo ", "Issue #29: Word after newline must auto-capitalize")

    # 6. T9 English auto-capitalizes at sentence start and after manual '. '
    d.set_pref(english_mode="T9_9")
    d.clear_text()
    time.sleep(0.3)
    d.tap_keys("en_t9", ["4", "3", "5", "5", "6"], state=s)
    d.tap_key("en_t9", "p1", state=s, pause_s=0.25)  # '.' -> 'Hello.'
    d.tap_key("en_t9", "space", state=s, pause_s=0.2)  # manual space -> 'Hello. '
    d.tap_keys("en_t9", ["4", "3", "5", "5", "6"], state=s)
    d.tap_key("en_t9", "space", state=s, pause_s=0.25)
    assert_eq(d.query_state().text, "Hello. Hello ", "Issue #29: T9 must auto-capitalize at start and after '. '")
    d.checkpoint("issue29_03_t9_autocap")

    # 7. URI mode must NOT auto-capitalize (stays in current EN mode and forces QWERTY 26 even with T9 preference)
    s_uri = d.open_harness(mode="uri", clear=True)
    d.tap_keys("en_qwerty26", ["a", "b"], state=s_uri)
    time.sleep(0.2)
    assert_eq(d.query_state().text, "ab", "Issue #29+#28: URI field must force EN 26-key and not auto-capitalize")

    # 8. Settings switch OFF disables auto-cap completely
    d.set_pref(english_mode="QWERTY_26", english_auto_cap=False)
    s_off = d.open_harness(mode="text", clear=True)
    d.tap_keys("en_qwerty26", ["h", "i"], state=s_off)
    d.tap_key("en_qwerty26", "space", state=s_off, pause_s=0.25)
    assert_eq(d.query_state().text, "hi ", "Issue #29: Disabling auto-cap switch must keep input lowercase")

    # 9. Verify EnglishSettingsActivity renders the toggle cleanly
    d.open_settings()
    assert_true(d.tap_ui_text("英文输入", pause_s=0.6), "Should open EnglishSettingsActivity")
    time.sleep(0.4)
    d.checkpoint("issue29_04_settings_toggle")
    d.press_back(pause_s=0.3)
    d.press_back(pause_s=0.4)

    # Restore defaults & Chinese mode
    d.set_pref(english_mode="QWERTY_26", english_auto_cap=True)
    s_end = d.open_harness(mode="text", clear=True)
    d.tap_key("en_qwerty26", "lang", state=s_end, pause_s=0.25)


def sc_en_sym_panel_l10n(d: AvdImeDriver) -> None:
    """Issue #41: Verify English 'Sym' key label, default 'English' symbol tab, Numpad inheritance, and localized panel UI."""
    d.set_pref(grid_style="UNIFORM_6COL", english_mode="QWERTY_26", english_auto_cap=False, height_portrait_dp=268)
    s = d.open_harness(mode="text", clear=True)

    # 1. Switch to English 26-key -> verify 'Sym' key label beside '123' and ','
    d.tap_key("luanxu17_uniform", "lang", state=s, pause_s=0.3)
    d.checkpoint("issue41_01_en26_sym_key")

    # 2. Tap 'Sym' -> opens localized English symbol panel on 'English' tab
    d.tap_key("en_qwerty26", "sym", state=s, pause_s=0.45)
    d.checkpoint("issue41_02_en_symbols_panel_light")

    # Row 0 col 0 on 'English' tab is half-width ',' (closes panel in single-shot mode)
    dl, dt, dr, db = d.keyboard_deck_bounds(s)
    d.tap(dl + int((dr - dl) * (1.0 / 12.0)), dt + int(60 * s.density), pause_s=0.3)
    assert_eq(d.query_state().text, ",", "First tile on English symbol tab must commit half-width ','")

    # 3. Flick up on 'Sym' -> opens localized English Emoji tab
    d.flick_key("en_qwerty26", "sym", direction="up", state=s)
    time.sleep(0.4)
    d.checkpoint("issue41_03_en_emoji_panel_light")
    # Tap 'Back' button (left bottom bar)
    d.tap(dl + int((dr - dl) * 0.2), db - int(22 * s.density), pause_s=0.3)

    # 4. Numpad entered from English shows 'Sym' and opens 'English' symbol tab
    d.tap_key("en_qwerty26", "123", state=s, pause_s=0.3)
    d.checkpoint("issue41_04_numpad_from_en_sym_key")
    d.tap_key("numpad9", "sym", state=s, pause_s=0.45)
    d.tap(dl + int((dr - dl) * (1.0 / 12.0)), dt + int(60 * s.density), pause_s=0.3)
    assert_eq(d.query_state().text, ",,", "Numpad Sym opened from English must default to English tab (',')")

    # 5. Dark mode English symbol panel
    d.set_night_mode(True)
    time.sleep(0.45)
    d.tap_key("en_qwerty26", "sym", state=s, pause_s=0.45)
    d.checkpoint("issue41_05_en_symbols_panel_dark")
    d.tap(dl + int((dr - dl) * 0.2), db - int(22 * s.density), pause_s=0.3)
    d.set_night_mode(False)
    time.sleep(0.4)

    # 6. English T9 shows 'Sym' label
    d.set_pref(english_mode="T9_9")
    s_t9 = d.open_harness(mode="text", clear=True)
    d.checkpoint("issue41_06_ent9_sym_key")

    # 7. Switch back to Chinese and confirm symbol panel reverts to Chinese labels on '常用'
    d.tap_key("en_t9", "lang", state=s_t9, pause_s=0.3)
    d.set_pref(english_mode="QWERTY_26")
    d.tap_key("luanxu17_uniform", "sym", state=s_t9, pause_s=0.45)
    d.checkpoint("issue41_07_cn_symbols_restored")
    d.tap(dl + int((dr - dl) * 0.2), db - int(22 * s_t9.density), pause_s=0.3)
    d.set_pref(english_auto_cap=True)


def sc_ui_label_language(d: AvdImeDriver) -> None:
    """Verify UiLabelLanguage preference: FOLLOW_INPUT_LAYOUT, FORCE_ENGLISH, FORCE_CHINESE, FOLLOW_SYSTEM + Settings UI."""
    d.set_pref(
        grid_style="UNIFORM_6COL",
        english_mode="QWERTY_26",
        english_auto_cap=False,
        ui_label_language="FOLLOW_INPUT_LAYOUT",
        height_portrait_dp=268,
    )
    s = d.open_harness(mode="text", clear=True)
    assert_eq(s.ui_label_language, "FOLLOW_INPUT_LAYOUT", "Default uiLabelLanguage must be FOLLOW_INPUT_LAYOUT")
    dl, dt, dr, db = d.keyboard_deck_bounds(s)

    # 1. FORCE_ENGLISH while typing in Chinese Luanxu 17
    d.set_pref(ui_label_language="FORCE_ENGLISH")
    time.sleep(0.35)
    assert_eq(d.query_state().ui_label_language, "FORCE_ENGLISH", "uiLabelLanguage should persist FORCE_ENGLISH")
    d.checkpoint("uilang_01_lx17_force_en")
    # Symbol panel UI is English while default tab stays 'Common' (input layout is Chinese)
    d.tap_key("luanxu17_uniform", "sym", state=s, pause_s=0.45)
    d.checkpoint("uilang_02_lx17_sym_force_en")
    d.tap(dl + int((dr - dl) * (1.0 / 12.0)), dt + int(60 * s.density), pause_s=0.3)
    assert_eq(d.query_state().text, "，", "FORCE_ENGLISH on Chinese layout must still default symbol tab to Common ('，')")
    # Numpad from Luanxu 17 renders English labels
    d.tap_key("luanxu17_uniform", "123", state=s, pause_s=0.35)
    d.checkpoint("uilang_03_numpad_force_en")
    d.tap_key("numpad9", "return", state=s, pause_s=0.3)

    # 2. FORCE_CHINESE while typing in English 26-key
    d.tap_key("luanxu17_uniform", "lang", state=s, pause_s=0.3)
    d.set_pref(ui_label_language="FORCE_CHINESE")
    time.sleep(0.35)
    d.checkpoint("uilang_04_en26_force_cn")
    # Symbol panel UI is Chinese while default tab stays '英文' (input layout is English)
    d.tap_key("en_qwerty26", "sym", state=s, pause_s=0.45)
    d.checkpoint("uilang_05_en26_sym_force_cn")
    d.tap(dl + int((dr - dl) * (1.0 / 12.0)), dt + int(60 * s.density), pause_s=0.3)
    assert_eq(d.query_state().text, "，,", "FORCE_CHINESE on English layout must still default symbol tab to 英文 (',')")
    # Numpad from English renders Chinese labels
    d.tap_key("en_qwerty26", "123", state=s, pause_s=0.35)
    d.checkpoint("uilang_06_numpad_force_cn")
    d.tap_key("numpad9", "return", state=s, pause_s=0.3)

    # 3. FOLLOW_SYSTEM (emulator OS locale is en-US) while typing in Chinese Luanxu 17
    d.tap_key("en_qwerty26", "lang", state=s, pause_s=0.3)
    d.set_pref(ui_label_language="FOLLOW_SYSTEM")
    time.sleep(0.35)
    d.checkpoint("uilang_07_lx17_follow_system_en")

    # 4. GeneralSettingsActivity renders the 4-option UI label language card cleanly
    d.open_settings()
    assert_true(d.tap_ui_text("通用与剪贴板", pause_s=0.6), "Should open GeneralSettingsActivity")
    time.sleep(0.4)
    d.checkpoint("uilang_08_settings_card")
    d.press_back(pause_s=0.3)
    d.press_back(pause_s=0.4)

    # Restore defaults
    d.set_pref(ui_label_language="FOLLOW_INPUT_LAYOUT", english_auto_cap=True)


def sc_repeat_space_and_backspace(d: AvdImeDriver) -> None:
    """Issue #38 regression tests:
    1. Hold-to-repeat Space on Luanxu 17 (idle & while composing), English 26-key (across '.'), and Numpad.
    2. Hold-to-repeat Backspace in English does not stop at auto-caps sentence boundaries ('. '),
       and deferred auto-caps flushes properly upon key release.
    3. Hold-to-repeat Backspace in SymbolPanelView and ClipboardPanelView.
    """
    d.set_pref(
        grid_style="UNIFORM_6COL",
        finals_hint=True,
        english_mode="QWERTY_26",
        english_auto_cap=True,
        height_portrait_dp=268,
    )
    s = d.open_harness(mode="text", clear=True)
    density = s.density
    deck_l, deck_t, deck_r, deck_b = d.keyboard_deck_bounds(s)
    bottom_y = deck_b - int(22 * density)
    panel_return_x = int(s.screen_w * 0.18)
    panel_bs_x = int(s.screen_w * 0.84)

    # 1a. Luanxu 17 Space visual check (no 中/En flick-up hint) & idle hold-to-repeat
    d.checkpoint("repeat_01_lx17_space_clean")
    d.long_press_key("luanxu17_uniform", "space", hold_ms=720, state=s)
    st = d.query_state()
    assert_true(
        len(st.text) >= 4 and all(ch == " " for ch in st.text),
        f"Holding Space in Luanxu 17 must repeat spaces (>=4), got {st.text!r}",
    )

    # 1b. Luanxu 17 Space hold while composing: 1st repeat commits '中国', subsequent repeats insert spaces
    d.clear_text()
    d.tap_keys("luanxu17_uniform", ["z", "t", "g", "m"], state=s)
    time.sleep(0.2)
    d.long_press_key("luanxu17_uniform", "space", hold_ms=780, state=s)
    st = d.query_state()
    assert_true(
        st.text.startswith("中国") and len(st.text) >= 5 and all(ch == " " for ch in st.text[2:]),
        f"Holding Space while composing '中国' must commit candidate then repeat spaces, got {st.text!r}",
    )

    # 2a. Switch to English 26-key, verify Space hold across sentence-ending '.' is uninterrupted
    #     and deferred auto-caps activates after finger lift
    d.tap_key("luanxu17_uniform", "lang", state=s, pause_s=0.3)
    d.set_text("Hello.", cursor=6)
    time.sleep(0.2)
    d.checkpoint("repeat_02_en26_space_clean")
    d.long_press_key("en_qwerty26", "space", hold_ms=720, state=s)
    st = d.query_state()
    assert_true(
        st.text.startswith("Hello.") and len(st.text) >= 10 and all(ch == " " for ch in st.text[6:]),
        f"Holding Space after 'Hello.' must insert >=4 spaces without auto-caps cancellation, got {st.text!r}",
    )
    # After lifting Space, deferred auto-caps should be active -> next letter is uppercase
    d.tap_key("en_qwerty26", "w", state=s, pause_s=0.2)
    d.tap_key("en_qwerty26", "enter", state=s, pause_s=0.25)
    st = d.query_state()
    assert_true(
        st.text.endswith("W"),
        f"Deferred auto-caps must flush after lifting Space so next char is 'W', got {st.text!r}",
    )

    # 2b. Numpad num_space hold-to-repeat
    d.set_text("12", cursor=2)
    d.tap_key("en_qwerty26", "123", state=s, pause_s=0.25)
    d.long_press_key("numpad9", "space", hold_ms=720, state=s)
    st = d.query_state()
    assert_true(
        st.text.startswith("12") and len(st.text) >= 6 and all(ch == " " for ch in st.text[2:]),
        f"Holding Numpad Space must repeat spaces (>=4), got {st.text!r}",
    )
    d.tap_key("numpad9", "return", state=s, pause_s=0.25)

    # 3. English Backspace hold across sentence boundaries ('. ') must never stop mid-hold
    d.set_text("Hello. World. End", cursor=17)
    time.sleep(0.25)
    d.long_press_key("en_qwerty26", "backspace", hold_ms=1450, state=s)
    st = d.query_state()
    assert_true(
        len(st.text) < len("Hello. "),
        f"Holding Backspace across 'Hello. World. End' must pass both '. ' boundaries, got {st.text!r}",
    )

    # Clear completely via hold-to-repeat and verify deferred auto-caps flushes on release
    d.set_text("Hi. ab", cursor=6)
    time.sleep(0.25)
    d.long_press_key("en_qwerty26", "backspace", hold_ms=950, state=s)
    st = d.query_state()
    assert_eq(st.text, "", f"Holding Backspace on 'Hi. ab' must delete all the way to empty, got {st.text!r}")
    d.tap_key("en_qwerty26", "a", state=s, pause_s=0.2)
    d.tap_key("en_qwerty26", "enter", state=s, pause_s=0.25)
    assert_eq(
        d.query_state().text,
        "A",
        "After holding Backspace to empty and lifting finger, deferred auto-caps must capitalize 'A'",
    )

    # 4a. Symbol panel Backspace hold-to-repeat + single tap
    d.set_text("0123456789abcdefghij", cursor=20)
    d.tap_key("en_qwerty26", "sym", state=s, pause_s=0.3)
    d.checkpoint("repeat_03_symbol_panel")
    d.long_press_point(panel_bs_x, bottom_y, hold_ms=850, pause_after_up_s=0.25)
    after_sym_hold = d.query_state().text
    assert_true(
        len(after_sym_hold) <= 13,
        f"Holding Symbol panel ⌫ must continuously delete >=7 chars from 20, got len={len(after_sym_hold)} ({after_sym_hold!r})",
    )
    if len(after_sym_hold) > 0:
        d.tap(panel_bs_x, bottom_y, pause_s=0.2)
        after_sym_tap = d.query_state().text
        assert_eq(
            len(after_sym_tap),
            len(after_sym_hold) - 1,
            f"Single tap on Symbol panel ⌫ must delete exactly 1 char, got {after_sym_tap!r}",
        )
    d.tap(panel_return_x, bottom_y, pause_s=0.25)

    # 4b. Clipboard panel Backspace hold-to-repeat + single tap
    d.set_text("0123456789abcdefghij", cursor=20)
    d.flick_key("en_qwerty26", "123", "up", state=s)
    time.sleep(0.25)
    d.checkpoint("repeat_04_clipboard_panel")
    d.long_press_point(panel_bs_x, bottom_y, hold_ms=850, pause_after_up_s=0.25)
    after_clip_hold = d.query_state().text
    assert_true(
        len(after_clip_hold) <= 13,
        f"Holding Clipboard panel ⌫ must continuously delete >=7 chars from 20, got len={len(after_clip_hold)} ({after_clip_hold!r})",
    )
    if len(after_clip_hold) > 0:
        d.tap(panel_bs_x, bottom_y, pause_s=0.2)
        after_clip_tap = d.query_state().text
        assert_eq(
            len(after_clip_tap),
            len(after_clip_hold) - 1,
            f"Single tap on Clipboard panel ⌫ must delete exactly 1 char, got {after_clip_tap!r}",
        )
    d.tap(panel_return_x, bottom_y, pause_s=0.25)

    # 5. Platform ICU BreakIterator Backspace must delete every emoji cluster atomically in 1 tap
    #    (surrogate pair, variation selector, skin tone, keycap, adjacent flags, tag flag, ZWJ chains)
    composite_seq = "ok🤣❤️👍🏽1️⃣🇺🇸🇨🇳🏴󠁧󠁢󠁥󠁮󠁧󠁿👨‍👩‍👧‍👦🏃🏽‍♀️"
    d.set_text(composite_seq)
    time.sleep(0.2)
    expected_steps = [
        "ok🤣❤️👍🏽1️⃣🇺🇸🇨🇳🏴󠁧󠁢󠁥󠁮󠁧󠁿👨‍👩‍👧‍👦",
        "ok🤣❤️👍🏽1️⃣🇺🇸🇨🇳🏴󠁧󠁢󠁥󠁮󠁧󠁿",
        "ok🤣❤️👍🏽1️⃣🇺🇸🇨🇳",
        "ok🤣❤️👍🏽1️⃣🇺🇸",
        "ok🤣❤️👍🏽1️⃣",
        "ok🤣❤️👍🏽",
        "ok🤣❤️",
        "ok🤣",
        "ok",
        "o",
    ]
    for exp in expected_steps:
        d.tap_key("en_qwerty26", "backspace", state=s, pause_s=0.18)
        assert_eq(
            d.query_state().text,
            exp,
            f"Single Backspace via Android ICU BreakIterator must delete emoji atomically -> expected {exp!r}",
        )

    # Switch back to Luanxu 17 so subsequent scenarios start cleanly
    d.tap_key("en_qwerty26", "lang", state=s, pause_s=0.25)


def sc_en_qwerty_flick_down_hints(d: AvdImeDriver) -> None:
    """Issue #39: EN 26-key staggered flick-up/down hints, height-threshold auto-hide, and Row 4 ,/. kept hidden."""
    d.set_night_mode(False)
    d.set_pref(
        grid_style="UNIFORM_6COL",
        finals_hint=True,
        english_mode="QWERTY_26",
        english_auto_cap=False,
        height_portrait_dp=268,
        theme_id="default",
    )
    try:
        # 1. Default height (268dp) Light mode — staggered top-left / bottom-right hints on all 26 letters
        s = d.open_harness(mode="text", clear=True)
        d.tap_key("luanxu17_uniform", "lang", state=s, pause_s=0.35)
        d.checkpoint("issue39_01_en26_268dp_light")

        # Verify flick-down actions on Issue #39 spotlight symbols + Row 4 comma/period still commit properly
        d.flick_key("en_qwerty26", "a", direction="down", state=s)  # _
        d.flick_key("en_qwerty26", "s", direction="down", state=s)  # -
        d.flick_key("en_qwerty26", "z", direction="down", state=s)  # '
        d.flick_key("en_qwerty26", "c", direction="down", state=s)  # >
        d.flick_key("en_qwerty26", "i", direction="down", state=s)  # *
        d.flick_key("en_qwerty26", "y", direction="down", state=s)  # ^
        d.flick_key("en_qwerty26", "l", direction="down", state=s)  # "
        d.flick_key("en_qwerty26", "comma", direction="down", state=s)   # '
        d.flick_key("en_qwerty26", "period", direction="down", state=s)  # /
        st_syms = d.query_state()
        assert_eq(
            st_syms.text,
            "_-'>*^\"'/",
            f"EN 26-key flick-down symbols must commit accurately, got {st_syms.text!r}",
        )

        # 2. Shifted / uppercase state at 268dp Light
        d.clear_text()
        d.tap_key("en_qwerty26", "shift", state=s, pause_s=0.2)
        d.checkpoint("issue39_02_en26_shifted_268dp_light")
        d.tap_key("en_qwerty26", "shift", state=s, pause_s=0.15)  # back to lowercase

        # 3. Default height (268dp) Dark mode
        d.set_night_mode(True)
        time.sleep(0.35)
        d.checkpoint("issue39_03_en26_268dp_dark")
        d.set_night_mode(False)

        # 4. Compact height (200dp -> ~44.5dp key height >= 42dp): flick-down still visible & staggered
        d.set_pref(height_portrait_dp=200)
        s_200 = d.open_harness(mode="text", clear=True)
        assert_eq(s_200.height_portrait_dp, 200, "Portrait height must apply 200dp")
        d.checkpoint("issue39_04_en26_200dp_light")

        # 5. Minimum height (180dp -> ~39.5dp key height < 42dp): flick-down auto-hidden
        d.set_pref(height_portrait_dp=180)
        s_180 = d.open_harness(mode="text", clear=True)
        assert_eq(s_180.height_portrait_dp, 180, "Portrait height must apply 180dp")
        d.checkpoint("issue39_05_en26_180dp_min_hidden_light")

        # 6. Landscape default (196dp -> ~43.5dp key height >= 42dp): corner inset clamped so hints stay in corners
        d.set_pref(height_portrait_dp=268)
        d.shell("input", "keyevent", "KEYCODE_BACK")
        time.sleep(0.4)
        d.shell("settings", "put", "system", "accelerometer_rotation", "0")
        d.shell("settings", "put", "system", "user_rotation", "1")
        time.sleep(1.2)
        d.open_harness(mode="text", clear=True)
        time.sleep(0.5)
        d.checkpoint("issue39_06_en26_landscape_light")
    finally:
        d.shell("input", "keyevent", "KEYCODE_BACK")
        time.sleep(0.4)
        d.shell("settings", "put", "system", "user_rotation", "0")
        d.shell("settings", "put", "system", "accelerometer_rotation", "0")
        time.sleep(1.5)
        s_restore = d.open_harness(mode="text", clear=True)
        d.set_pref(
            grid_style="UNIFORM_6COL",
            finals_hint=True,
            english_mode="QWERTY_26",
            english_auto_cap=True,
            height_portrait_dp=268,
            theme_id="default",
        )
        d.set_night_mode(False)
        try:
            d.tap_key("en_qwerty26", "lang", state=s_restore, pause_s=0.25)
        except Exception:
            pass


def sc_en_t9_shift_led(d: AvdImeDriver) -> None:
    """Issue #37: T9 simplified key faces, Shift LED bar with glow, single-shift consumption, and mid-word double-shift CAPS."""
    try:
        d.set_pref(
            grid_style="UNIFORM_6COL",
            english_mode="T9_9",
            english_auto_cap=True,
            height_portrait_dp=268,
            theme_id="default",
        )
        d.set_night_mode(False)
        s = d.open_harness(mode="text", clear=True)
        d.tap_key("luanxu17_uniform", "lang", state=s, pause_s=0.35)
        s = d.query_state()
        d.checkpoint("issue37_01_t9_autocap_light")

        # 1. Type first key '4' (ghi) under auto-cap -> Shift immediately extinguishes while preview stays capitalized
        d.tap_key("en_t9", "4", state=s, pause_s=0.25)
        first_preview = d.query_state().text
        assert_true(
            len(first_preview) >= 1 and first_preview[0].isupper(),
            f"Issue #37: first T9 preview under auto-cap must start uppercase, got {first_preview!r}",
        )
        d.checkpoint("issue37_02_t9_after_first_key_shift_off")

        # 2. Finish '43556' -> 'Hello' with Shift remaining OFF
        d.tap_keys("en_t9", ["3", "5", "5", "6"], state=s)
        time.sleep(0.25)
        assert_eq(d.query_state().text, "Hello", "Issue #37: T9 composing word should remain 'Hello' after Shift extinguishes")
        d.checkpoint("issue37_03_t9_composing_hello_shift_off")

        # 3. Backspace from 5 chars down to 1 key ('4') -> Shift stays OFF and preview stays capitalized
        for _ in range(4):
            d.tap_key("en_t9", "backspace", state=s, pause_s=0.14)
        time.sleep(0.2)
        one_left = d.query_state().text
        assert_true(
            len(one_left) >= 1 and one_left[0].isupper(),
            f"Issue #37: backspacing to 1 key must preserve capitalized preview, got {one_left!r}",
        )
        d.checkpoint("issue37_04_t9_backspace_to_1_shift_still_off")

        # 4. Backspace last char -> empty composition at sentence start re-enables auto-cap Shift
        d.tap_key("en_t9", "backspace", state=s, pause_s=0.25)
        assert_eq(d.query_state().text, "", "Issue #37: backspacing last char must clear text")
        d.checkpoint("issue37_05_t9_backspace_empty_autocap_back_on")

        # 5. Type '43556' + Space -> commits 'Hello ', next word starts lowercase
        d.tap_keys("en_t9", ["4", "3", "5", "5", "6"], state=s)
        d.tap_key("en_t9", "space", state=s, pause_s=0.25)
        assert_eq(d.query_state().text, "Hello ", "Issue #37: committing auto-capped T9 word should output 'Hello '")

        # 6. Type lowercase '43556' ('hello'), then double-tap Shift mid-word -> whole word & candidates turn 'HELLO'
        d.tap_keys("en_t9", ["4", "3", "5", "5", "6"], state=s)
        time.sleep(0.2)
        assert_eq(d.query_state().text, "Hello hello", "Issue #37: mid-sentence T9 word should start lowercase")
        d.tap_key("en_t9", "shift", state=s, pause_s=0.09)
        d.tap_key("en_t9", "shift", state=s, pause_s=0.25)
        assert_eq(
            d.query_state().text,
            "Hello HELLO",
            "Issue #37: double-tapping Shift mid-word must upgrade whole composing word to 'HELLO'",
        )
        d.checkpoint("issue37_06_t9_double_shift_caps_light")

        # 7. Commit while in CAPS_LOCK -> outputs 'HELLO '
        d.tap_key("en_t9", "space", state=s, pause_s=0.25)
        assert_eq(d.query_state().text, "Hello HELLO ", "Issue #37: committing under CAPS_LOCK must output 'HELLO '")

        # 8. Tokyo Night Dark + active CAPS_LOCK LED bar glow + uppercase candidates
        d.set_pref(theme_id="tokyo_night")
        d.set_night_mode(True)
        time.sleep(0.6)
        s_dark = d.open_harness(mode="text", clear=True)
        d.tap_keys("en_t9", ["4", "3", "5", "5", "6"], state=s_dark)
        d.tap_key("en_t9", "shift", state=s_dark, pause_s=0.09)
        d.tap_key("en_t9", "shift", state=s_dark, pause_s=0.25)
        assert_eq(d.query_state().text, "HELLO", "Issue #37: Tokyo Night Dark CAPS_LOCK composing must be 'HELLO'")
        d.checkpoint("issue37_07_t9_caps_tokyo_night_dark")

        # 9. Minimum portrait height (180dp) visual check with glowing LED bar and 3-tier T9 keys
        d.set_pref(height_portrait_dp=180)
        time.sleep(0.45)
        d.checkpoint("issue37_08_t9_min_height_caps_dark")
        s_min = d.query_state()
        d.tap_key("en_t9", "shift", state=s_min, pause_s=0.15)
    finally:
        # Restore defaults & Chinese mode
        d.set_pref(
            grid_style="UNIFORM_6COL",
            english_mode="QWERTY_26",
            english_auto_cap=True,
            height_portrait_dp=268,
            theme_id="default",
        )
        d.set_night_mode(False)
        time.sleep(0.4)
        s_end = d.open_harness(mode="text", clear=True)
        try:
            d.tap_key("en_qwerty26", "lang", state=s_end, pause_s=0.25)
        except Exception:
            pass


def sc_settings_multilevel(d: AvdImeDriver) -> None:
    """Issue #30: Verify multi-level Settings hub, hidden setup card when active, sub-pages, live summaries, and system IME entry."""
    d.set_night_mode(False)
    d.set_pref(
        grid_style="UNIFORM_6COL",
        finals_hint=True,
        english_mode="QWERTY_26",
        english_auto_cap=True,
        ui_label_language="FOLLOW_INPUT_LAYOUT",
        clipboard_ttl_days=7,
        theme_id="default",
        theme_appearance_mode="FOLLOW_SYSTEM",
        height_portrait_dp=268,
        haptic_enabled=True,
        haptic_theme="CRISP",
        haptic_strength="MEDIUM",
    )

    def dump_ui_xml() -> str:
        d.shell("uiautomator", "dump", "/sdcard/yaime_ui.xml", check=False)
        return d.shell("cat", "/sdcard/yaime_ui.xml", check=False)

    try:
        # 1. Main hub in Light mode (YaIME is already enabled & selected -> setup card must be hidden)
        d.open_settings_from_launcher()
        time.sleep(0.6)
        xml_hub = dump_ui_xml()
        assert_true("启用输入法" not in xml_hub, "Setup card ('启用输入法') must be hidden when YaIME is enabled and active")
        for expected in ("中文输入", "英文输入", "外观主题", "键盘高度与输入测试", "触感反馈", "通用与剪贴板", "系统输入法与键盘设置", "关于与开源许可"):
            assert_true(expected in xml_hub, f"Settings hub must contain entry {expected!r}")
        d.checkpoint("issue30_01_hub_light")

        # 2. ChineseSettingsActivity: switch to split grid and verify live summary updates on return
        assert_true(d.tap_ui_text("中文输入", pause_s=0.6), "Should open ChineseSettingsActivity")
        assert_true("ChineseSettingsActivity" in d.top_resumed_activity(), f"Expected ChineseSettingsActivity, got {d.top_resumed_activity()}")
        d.checkpoint("issue30_02_chinese_light")
        assert_true(d.tap_ui_text("左右分离+中栏标点", pause_s=0.4), "Should select SPLIT_3X3 in ChineseSettingsActivity")
        d.press_back(pause_s=0.5)
        xml_after_cn = dump_ui_xml()
        assert_true("左右分离" in xml_after_cn, "Settings hub summary must reflect updated Chinese split grid")

        # 3. EnglishSettingsActivity: switch to T9 and verify live summary updates on return
        assert_true(d.tap_ui_text("英文输入", pause_s=0.6), "Should open EnglishSettingsActivity")
        assert_true("EnglishSettingsActivity" in d.top_resumed_activity(), f"Expected EnglishSettingsActivity, got {d.top_resumed_activity()}")
        d.checkpoint("issue30_03_english_light")
        assert_true(d.tap_ui_text("9键 T9 预测", pause_s=0.4), "Should select T9_9 in EnglishSettingsActivity")
        d.press_back(pause_s=0.5)
        xml_after_en = dump_ui_xml()
        assert_true("9键 T9 预测" in xml_after_en, "Settings hub summary must reflect updated English T9 mode")

        # 4. GeneralSettingsActivity: UI label language, clipboard TTL, RIME redeploy
        assert_true(d.tap_ui_text("通用与剪贴板", pause_s=0.6), "Should open GeneralSettingsActivity")
        assert_true("GeneralSettingsActivity" in d.top_resumed_activity(), f"Expected GeneralSettingsActivity, got {d.top_resumed_activity()}")
        d.checkpoint("issue30_04_general_light")
        assert_true(d.tap_ui_text("30天", pause_s=0.4), "Should select 30-day clipboard TTL")
        d.press_back(pause_s=0.5)
        xml_after_gen = dump_ui_xml()
        assert_true("剪贴板保留 30 天" in xml_after_gen, "Settings hub summary must reflect updated clipboard TTL")

        # 5. AboutActivity + LicensesActivity
        assert_true(d.tap_ui_text("关于与开源许可", pause_s=0.7), "Should open AboutActivity")
        assert_true("AboutActivity" in d.top_resumed_activity(), f"Expected AboutActivity, got {d.top_resumed_activity()}")
        time.sleep(0.4)
        d.checkpoint("issue30_05_about_light")
        assert_true(d.tap_ui_text("开源许可与致谢", pause_s=0.6), "Should open LicensesActivity from AboutActivity")
        assert_true("LicensesActivity" in d.top_resumed_activity(), f"Expected LicensesActivity, got {d.top_resumed_activity()}")
        d.press_back(pause_s=0.5)
        assert_true("AboutActivity" in d.top_resumed_activity(), "Back from LicensesActivity must return to AboutActivity")
        d.press_back(pause_s=0.5)

        # 6. Dark mode visual check on hub & AboutActivity
        d.set_night_mode(True)
        time.sleep(0.5)
        d.open_settings_from_launcher()
        time.sleep(0.5)
        d.checkpoint("issue30_06_hub_dark")

        # 7. System IME settings button opens Android system keyboard settings
        assert_true(d.tap_ui_text("系统输入法与键盘设置", pause_s=0.8), "Should tap system IME settings entry")
        top_sys = d.top_resumed_activity()
        assert_true(
            "settings" in top_sys.lower() and "yaime" not in top_sys.lower(),
            f"System IME settings entry must open Android Settings, got {top_sys}",
        )
        d.checkpoint("issue30_07_system_ime_settings")
        d.press_back(pause_s=0.5)
    finally:
        d.set_night_mode(False)
        d.set_pref(
            grid_style="UNIFORM_6COL",
            finals_hint=True,
            english_mode="QWERTY_26",
            english_auto_cap=True,
            ui_label_language="FOLLOW_INPUT_LAYOUT",
            clipboard_ttl_days=7,
            theme_id="default",
            theme_appearance_mode="FOLLOW_SYSTEM",
            height_portrait_dp=268,
        )


def sc_ime_surface_alignment(d: AvdImeDriver) -> None:
    """Regression for #47: fresh IME starts must not strand the insets_animation leash at +navBarInsetPx."""
    from avd_driver import IME_ID, PKG

    d.set_pref(grid_style="UNIFORM_6COL", height_portrait_dp=268)
    for i in range(1, 6):
        d.shell("am", "force-stop", PKG, check=False)
        d.shell("ime", "reset", check=False)
        time.sleep(0.25)
        d.shell("ime", "enable", IME_ID)
        d.shell("ime", "set", IME_ID)
        time.sleep(0.35)

        state = d.open_harness(mode="text", clear=True, wait_ime_s=12.0, auto_recover_offset=False)
        time.sleep(0.4)
        state = d.query_state()
        assert_true(state.ime_visible, f"iter {i}: IME should be visible")
        sf_ty = d.ime_surface_top()
        assert_true(sf_ty is not None, f"iter {i}: SurfaceFlinger InputMethod layer ty missing")
        expected_top = state.screen_h - state.ime_inset_px
        offset = sf_ty - expected_top
        assert_true(
            abs(offset) <= 2.0,
            f"iter {i}: IME surface offset={offset:+.1f}px (sf_ty={sf_ty}, expectedTop={expected_top}, nav={state.nav_bar_inset_px})",
        )
    d.checkpoint("ime_surface_aligned_portrait")
    d.wait_for_rime_ready(timeout_s=60.0)


SCENARIOS: Dict[str, Callable[[AvdImeDriver], None]] = {
    "luanxu17_uniform": sc_luanxu17_uniform,
    "luanxu17_expanded": sc_luanxu17_expanded,
    "gestures_flick_longpress": sc_gestures_flick_longpress,
    "luanxu17_split": sc_luanxu17_split,
    "english_modes": sc_english_modes,
    "numpad_and_symbols": sc_numpad_and_symbols,
    "emoji_input": sc_emoji_input,
    "height_resize": sc_height_resize,
    "settings_and_editors": sc_settings_and_editors,
    "uri_pinyin_switch": sc_uri_pinyin_switch,
    "pinyin_disambiguation": sc_pinyin_disambiguation,
    "en_enter_backspace_space": sc_en_enter_backspace_space,
    "en_oov_candidate_tap": sc_en_oov_candidate_tap,
    "en_shift_capslock_led": sc_en_shift_capslock_led,
    "lx17_longpress_26_letters": sc_lx17_longpress_26_letters,
    "lx17_backspace_enter_space_switch": sc_lx17_backspace_enter_space_switch,
    "lx17_multichar_backspace_syllables": sc_lx17_multichar_backspace_syllables,
    "lx17_composing_ui_feedback": sc_lx17_composing_ui_feedback,
    "candidate_drag_delete": sc_candidate_drag_delete,
    "theme_palettes": sc_theme_palettes,
    "theme_appearance_mode": sc_theme_appearance_mode,
    "haptic_settings": sc_haptic_settings,
    "settings_single_back": sc_settings_single_back,
    "clipboard": sc_clipboard,
    "lang_key_shortcuts": sc_lang_key_shortcuts,
    "dismiss_button": sc_dismiss_button,
    "key_hint_alignment": sc_key_hint_alignment,
    "cross_popup_2d": sc_cross_popup_2d,
    "focus_cursor_autocommit": sc_focus_cursor_autocommit,
    "rime_redeploy": sc_rime_redeploy,
    "en_auto_space_punct": sc_en_auto_space_punct,
    "en_auto_capitalize": sc_en_auto_capitalize,
    "en_sym_panel_l10n": sc_en_sym_panel_l10n,
    "ui_label_language": sc_ui_label_language,
    "repeat_space_and_backspace": sc_repeat_space_and_backspace,
    "en_qwerty_flick_down_hints": sc_en_qwerty_flick_down_hints,
    "en_t9_shift_led": sc_en_t9_shift_led,
    "settings_multilevel": sc_settings_multilevel,
    "ime_surface_alignment": sc_ime_surface_alignment,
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
