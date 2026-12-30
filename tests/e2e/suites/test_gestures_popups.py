"""Touch gestures, 2D cross long-press popups, hold-to-repeat, and language key shortcut E2E tests."""
from __future__ import annotations

import time

import pytest

from yaime_e2e.helpers import CandidateBar, ImeSession, PanelBottomBar


@pytest.mark.gestures
@pytest.mark.luanxu17
def test_luanxu17_gestures_flick_longpress(ime_session: ImeSession) -> None:
    """Flick up/down symbols, paired quotes cursor centering, long-press slide, and Issue #40 T9 digits."""
    d, s = ime_session.start(mode="text", chinese_mode="LUANXU_17")
    assert s is not None

    d.flick_key("luanxu17_uniform", "h", direction="up", state=s)
    assert d.query_state().text == "？"

    d.flick_key("luanxu17_uniform", "h", direction="down", state=s)
    assert d.query_state().text == "？+"

    d.clear_text()
    d.flick_key("luanxu17_uniform", "m", direction="up", state=s)
    st = d.query_state()
    assert st.text == "“”"
    assert (st.sel_start, st.sel_end) == (1, 1)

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
    assert st.text in ("h", "p", "a", "H", "P", "A", "？", "+"), f"Unexpected popup commit: {st.text!r}"

    # Issue #40: T9 flick-up digits, flick-down ops, adjacent flick-up pairs
    d.clear_text()
    for k in ("s", "z", "b", "d", "y", "w", "q", "g", "f", "t"):
        d.flick_key("luanxu17_uniform", k, direction="up", state=s)
    assert d.query_state().text == "1234567890"

    d.clear_text()
    for k in ("h", "s", "z", "b", "n", "q", "g", "f", "t"):
        d.flick_key("luanxu17_uniform", k, direction="down", state=s)
    assert d.query_state().text == "+-×÷#～@<>"

    d.clear_text()
    for k in ("h", "l", "x", "j"):
        d.flick_key("luanxu17_uniform", k, direction="up", state=s)
    assert d.query_state().text == "？！：；"


@pytest.mark.gestures
@pytest.mark.luanxu17
def test_luanxu17_longpress_26_letters(ime_session: ImeSession) -> None:
    """Bug #5: Long-press lowercase & uppercase letters via 2D cross popup in Luanxu 17."""
    d, s = ime_session.start(mode="text", chinese_mode="LUANXU_17")
    assert s is not None

    d.long_press_slide_key(
        layout_name="luanxu17_uniform",
        key_name="h",
        slide_dx_dp=150.0,
        slide_dy_dp=-20.0,
        hold_ms=420,
        on_popup_open=lambda: d.checkpoint("lx17_hp_longpress_letters"),
        state=s,
    )
    assert d.query_state().text == "a"

    d.long_press_slide_key(
        layout_name="luanxu17_uniform",
        key_name="h",
        slide_dx_dp=150.0,
        slide_dy_dp=20.0,
        hold_ms=420,
        state=s,
    )
    assert d.query_state().text == "aA"


@pytest.mark.gestures
@pytest.mark.luanxu17
@pytest.mark.visual
def test_luanxu17_cross_popup_2d(ime_session: ImeSession) -> None:
    """Issue #24: 2D 4-way cross long-press layout, default UP commit, edge flipping, and EN accents."""
    d, s = ime_session.start(mode="text", chinese_mode="LUANXU_17", english_auto_cap=False)
    assert s is not None

    # 1. Center key WZ: hold-release -> UP '6', slide down -> '=', slide right-bottom -> 'E'
    d.long_press_key(
        "luanxu17_uniform",
        "w",
        hold_ms=420,
        on_hold=lambda: d.checkpoint("issue24_01_lx_wz_cross_open"),
        state=s,
    )
    assert d.query_state().text == "6"

    d.long_press_slide_key(
        "luanxu17_uniform",
        "w",
        slide_dx_dp=0.0,
        slide_dy_dp=56.0,
        hold_ms=420,
        on_popup_slide=lambda: d.checkpoint("issue24_02_lx_wz_slide_down"),
        state=s,
    )
    assert d.query_state().text == "6="

    d.long_press_slide_key(
        "luanxu17_uniform",
        "w",
        slide_dx_dp=104.0,
        slide_dy_dp=20.0,
        hold_ms=420,
        on_popup_slide=lambda: d.checkpoint("issue24_03_lx_wz_slide_right_upper"),
        state=s,
    )
    assert d.query_state().text == "6=E"

    # 2. Edge keys in Luanxu 17
    for key, shot, expected in [
        ("l", "issue24_04_lx_l_left_edge", "！"),
        ("m", "issue24_05_lx_ms_right_edge", "“”"),
        ("comma", "issue24_06_lx_row4_comma_flip", "。"),
    ]:
        d.clear_text()
        d.long_press_key("luanxu17_uniform", key, hold_ms=420, on_hold=lambda sh=shot: d.checkpoint(sh), state=s)
        assert d.query_state().text == expected

    # 3. English 26-key QWERTY opposite-case, accents, and left-edge flips
    ime_session.switch_to_english(s, english_layout="en_qwerty26", pause_s=0.3)
    d.clear_text()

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
    assert d.query_state().text == "E"

    d.long_press_slide_key("en_qwerty26", "e", slide_dx_dp=50.0, slide_dy_dp=-18.0, hold_ms=420, state=s)
    assert d.query_state().text in ("Eè", "Eé", "Eê", "Eë", "Eē", "Eė")

    for key, shot, expected in [
        ("q", "issue24_09_en_q_left_edge", "1"),
        ("a", "issue24_10_en_a_near_left_edge", "@"),
    ]:
        d.clear_text()
        d.long_press_key("en_qwerty26", key, hold_ms=420, on_hold=lambda sh=shot: d.checkpoint(sh), state=s)
        assert d.query_state().text == expected

    # 4. Split 3x3 center punctuation strip ('，' -> slide left -> half-width ',')
    ime_session.switch_to_chinese(s, from_layout="en_qwerty26", pause_s=0.3)
    ime_session.set_pref(grid_style="SPLIT_3X3")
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
    assert d.query_state().text == ","
    ime_session.set_pref(grid_style="UNIFORM_6COL")

    # 5. Dark theme visual check on WZ cross popup
    ime_session.set_night_mode(True)
    s_dark = d.open_harness(mode="text", clear=True)
    d.long_press_key(
        "luanxu17_uniform",
        "w",
        hold_ms=420,
        on_hold=lambda: d.checkpoint("issue24_12_dark_lx_wz_cross"),
        state=s_dark,
    )
    ime_session.set_night_mode(False)


@pytest.mark.gestures
def test_repeat_space_and_backspace(ime_session: ImeSession) -> None:
    """Issue #38: Hold-to-repeat Space & Backspace across layouts/panels + atomic ICU emoji deletion."""
    d, s = ime_session.start(mode="text", english_auto_cap=True)
    assert s is not None
    bottom = PanelBottomBar(d, s)

    # 1a. Chinese (26-Key Full Pinyin) Space idle hold-to-repeat
    d.checkpoint("repeat_01_cn_space_clean")
    d.long_press_key("pinyin26", "space", hold_ms=720, state=s)
    st = d.query_state()
    assert len(st.text) >= 4 and all(ch == " " for ch in st.text), f"Got {st.text!r}"

    # 1b. Chinese Space hold while composing commits then repeats spaces
    d.clear_text()
    d.tap_keys("pinyin26", list("zhongguo"), state=s)
    time.sleep(0.2)
    d.long_press_key("pinyin26", "space", hold_ms=780, state=s)
    st = d.query_state()
    assert st.text.startswith("中国") and len(st.text) >= 5 and all(ch == " " for ch in st.text[2:]), f"Got {st.text!r}"

    # 2a. English 26-key Space hold across '.' + deferred auto-caps on lift
    ime_session.switch_to_english(s, english_layout="en_qwerty26", pause_s=0.3)
    d.set_text("Hello.", cursor=6)
    time.sleep(0.2)
    d.checkpoint("repeat_02_en26_space_clean")
    d.long_press_key("en_qwerty26", "space", hold_ms=720, state=s)
    st = d.query_state()
    assert st.text.startswith("Hello.") and len(st.text) >= 10 and all(ch == " " for ch in st.text[6:]), f"Got {st.text!r}"
    d.tap_key("en_qwerty26", "w", state=s, pause_s=0.2)
    d.tap_key("en_qwerty26", "enter", state=s, pause_s=0.25)
    assert d.query_state().text.endswith("W")

    # 2b. Numpad space hold-to-repeat
    d.set_text("12", cursor=2)
    d.tap_key("en_qwerty26", "123", state=s, pause_s=0.25)
    d.long_press_key("numpad9", "space", hold_ms=720, state=s)
    st = d.query_state()
    assert st.text.startswith("12") and len(st.text) >= 6 and all(ch == " " for ch in st.text[2:]), f"Got {st.text!r}"
    d.tap_key("numpad9", "return", state=s, pause_s=0.25)

    # 3. English Backspace hold across sentence boundaries + deferred auto-caps flush
    d.set_text("Hello. World. End", cursor=17)
    time.sleep(0.25)
    d.long_press_key("en_qwerty26", "backspace", hold_ms=1450, state=s)
    assert len(d.query_state().text) < len("Hello. ")

    d.set_text("Hi. ab", cursor=6)
    time.sleep(0.25)
    d.long_press_key("en_qwerty26", "backspace", hold_ms=950, state=s)
    assert d.query_state().text == ""
    d.tap_key("en_qwerty26", "a", state=s, pause_s=0.2)
    d.tap_key("en_qwerty26", "enter", state=s, pause_s=0.25)
    assert d.query_state().text == "A"

    # 4a. Symbol panel Backspace hold + single tap
    d.set_text("0123456789abcdefghij", cursor=20)
    d.tap_key("en_qwerty26", "sym", state=s, pause_s=0.3)
    d.checkpoint("repeat_03_symbol_panel")
    bottom.hold_backspace(hold_ms=850, pause_after_up_s=0.25)
    after_sym_hold = d.query_state().text
    assert len(after_sym_hold) <= 13, f"Got len={len(after_sym_hold)} ({after_sym_hold!r})"
    if after_sym_hold:
        bottom.tap_backspace(pause_s=0.2)
        assert len(d.query_state().text) == len(after_sym_hold) - 1
    bottom.tap_return(pause_s=0.25)

    # 4b. Clipboard panel Backspace hold + single tap
    d.set_text("0123456789abcdefghij", cursor=20)
    d.flick_key("en_qwerty26", "123", "up", state=s)
    time.sleep(0.25)
    d.checkpoint("repeat_04_clipboard_panel")
    bottom.hold_backspace(hold_ms=850, pause_after_up_s=0.25)
    after_clip_hold = d.query_state().text
    assert len(after_clip_hold) <= 13, f"Got len={len(after_clip_hold)} ({after_clip_hold!r})"
    if after_clip_hold:
        bottom.tap_backspace(pause_s=0.2)
        assert len(d.query_state().text) == len(after_clip_hold) - 1
    bottom.tap_return(pause_s=0.25)

    # 5. Atomic ICU BreakIterator emoji Backspace deletion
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
        assert d.query_state().text == exp

    ime_session.switch_to_chinese(s, from_layout="en_qwerty26", pause_s=0.25)


@pytest.mark.gestures
@pytest.mark.visual
def test_lang_key_shortcuts(ime_session: ImeSession) -> None:
    """Issue #9: Bold 中/En indicator, lang-key flick-up Settings, long-press menu, and clean idle toolbar."""
    d, s = ime_session.start(mode="text")
    assert s is not None
    orig_inset = s.ime_inset_px
    bar = CandidateBar(d, s)

    # 1. Old toolbar gear / height resize spots must do nothing
    d.tap(bar.right - int(71 * s.density), bar.center_y, pause_s=0.35)
    assert "ImeTestHarnessActivity" in d.top_resumed_activity()
    d.tap(bar.right - int(112 * s.density), bar.center_y, pause_s=0.35)
    assert abs(d.query_state().ime_inset_px - orig_inset) <= 8
    d.checkpoint("issue9_01_lx17_uniform_light_zh_bold")

    # 2. Switch to English 26-key -> bold 'En'
    ime_session.switch_to_english(s, english_layout="en_qwerty26", pause_s=0.3)
    d.checkpoint("issue9_02_en26_light_en_bold")

    # 3. Flick up on EN 26-key lang key -> opens SettingsActivity
    d.flick_lang_to_settings("en_qwerty26", state=s)
    assert "SettingsActivity" in d.top_resumed_activity()
    d.press_back(pause_s=0.8)
    assert "ImeTestHarnessActivity" in d.top_resumed_activity()

    # 4. English T9 bold 'en' -> back to Chinese Split 3x3 bold '中'
    ime_session.set_pref(english_mode="T9_9")
    ime_session.mark_english_active("en_t9")
    s_t9 = d.query_state()
    d.checkpoint("issue9_03_ent9_light_en_bold")

    ime_session.switch_to_chinese(s_t9, from_layout="en_t9", pause_s=0.3)
    ime_session.set_pref(chinese_mode="LUANXU_17", grid_style="SPLIT_3X3", english_mode="QWERTY_26")
    d.checkpoint("issue9_04_lx17_split_light_zh_bold")

    # 5. Chinese 26-key: Long-press 中/En -> slide left to Settings
    ime_session.set_pref(chinese_mode="FULL_PINYIN_26", grid_style="UNIFORM_6COL")
    s_u = d.open_harness(mode="text", clear=True)
    orig_u_inset = s_u.ime_inset_px
    d.long_press_slide_key(
        "pinyin26",
        "lang",
        slide_dx_dp=-65.0,
        hold_ms=420,
        on_popup_open=lambda: d.checkpoint("issue9_05_lang_popup_open"),
        on_popup_slide=lambda: d.checkpoint("issue9_06_lang_popup_slide_settings"),
        state=s_u,
    )
    time.sleep(0.6)
    assert "SettingsActivity" in d.top_resumed_activity()
    d.press_back(pause_s=0.8)
    assert "ImeTestHarnessActivity" in d.top_resumed_activity()

    # 6. Long-press 中/En -> toggle inline height resize bar open & closed
    s_u2 = d.query_state()
    d.long_press_slide_key("pinyin26", "lang", slide_dx_dp=20.0, hold_ms=420, state=s_u2)
    time.sleep(0.3)
    s_resizing = d.query_state()
    assert s_resizing.ime_inset_px > orig_u_inset + int(20 * s_u2.density)

    d.long_press_slide_key(
        "pinyin26",
        "lang",
        slide_dx_dp=20.0,
        hold_ms=420,
        on_popup_open=lambda: d.checkpoint("issue9_07_lang_popup_height_active"),
        state=s_resizing,
        resize_bar_visible=True,
    )
    time.sleep(0.3)
    assert abs(d.query_state().ime_inset_px - orig_u_inset) <= 8

    # 7. Dark mode bold indicators
    ime_session.set_night_mode(True)
    s_dark = d.open_harness(mode="text", clear=True)
    d.checkpoint("issue9_08_lx17_dark_zh_bold")
    ime_session.switch_to_english(s_dark, english_layout="en_qwerty26", pause_s=0.3)
    d.checkpoint("issue9_09_en26_dark_en_bold")

    ime_session.switch_to_chinese(s_dark, from_layout="en_qwerty26", pause_s=0.3)
    ime_session.set_night_mode(False)
