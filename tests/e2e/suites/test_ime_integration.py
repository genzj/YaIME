"""IME integration E2E tests: URI/email editors, focus/cursor auto-commit, and SurfaceFlinger alignment."""
from __future__ import annotations

import time

import pytest

from yaime_e2e import IME_ID, PKG
from yaime_e2e.helpers import CandidateBar, EmojiPanel, ImeSession, PanelBottomBar


@pytest.mark.integration
def test_uri_pinyin_switch(ime_session: ImeSession) -> None:
    """Issue #28: URI stays Luanxu 17, EN URI forces QWERTY26 direct-commit, EMAIL forces EN 26-key, '网络' tab."""
    d, _ = ime_session.start(mode="text")

    # 1. Focus URI editor -> stays in Chinese Pinyin by default
    s_uri = d.open_harness(mode="uri", clear=True)
    d.checkpoint("uri_01_stays_chinese")
    d.tap_keys("pinyin26", list("zhongguo"), state=s_uri)
    time.sleep(0.25)
    d.tap_key("pinyin26", "space", state=s_uri, pause_s=0.25)
    assert d.query_state().text == "中国", "URI editor should stay in Chinese Pinyin and compose Chinese directly"

    # 2. Switch to English in URI -> type https://www.test.com
    d.clear_text()
    ime_session.switch_to_english(s_uri, english_layout="en_qwerty26", pause_s=0.35)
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
    assert d.query_state().text == "https://www.test.com", (
        "URI inline direct-commit should produce exact 'https://www.test.com' without caps or trailing space"
    )
    d.checkpoint("uri_03_inline_url_typed")

    d.tap_key("en_qwerty26", "enter", state=s_uri, pause_s=0.3)
    assert d.query_state().last_submitted_text == "https://www.test.com", (
        "Single Enter tap after inline direct-commit 'com' must submit search action immediately"
    )

    # 3. Open 符 in URI -> auto-selects '网络' tab
    d.tap_key("en_qwerty26", "sym", state=s_uri, pause_s=0.4)
    d.checkpoint("uri_04_web_symbols_light")
    d.clear_text()
    dl, dt, dr, _ = d.keyboard_deck_bounds(s_uri)
    d.tap(dl + int((dr - dl) * (1.0 / 6.0)), dt + int(60 * s_uri.density), pause_s=0.3)
    assert d.query_state().text == "https://", "Tapping first '网络' chip should commit 'https://'"

    # 4. EN T9 preference is ignored in EMAIL (forced EN 26-key)
    ime_session.set_pref(english_mode="T9_9")
    s_email = d.open_harness(mode="email", clear=True)
    d.checkpoint("email_01_forced_qwerty26")
    d.tap_keys("en_qwerty26", ["a", "b"], state=s_email)
    assert d.query_state().text == "ab", (
        "Email editor must auto-switch to direct-commit EN 26-key even when T9 is preferred"
    )

    ime_session.set_night_mode(True)
    time.sleep(0.5)
    d.tap_key("en_qwerty26", "sym", state=s_email, pause_s=0.45)
    d.checkpoint("email_02_web_symbols_dark")
    PanelBottomBar(d, s_email).tap_return(pause_s=0.3)
    ime_session.set_night_mode(False)
    time.sleep(0.4)

    ime_session.set_pref(english_mode="QWERTY_26")
    ime_session.switch_to_chinese(s_email, from_layout="en_qwerty26", pause_s=0.3)
    d.open_harness(mode="text", clear=True)


@pytest.mark.integration
def test_focus_cursor_autocommit(ime_session: ImeSession) -> None:
    """Issue #27: Auto-commit on cursor & focus change across Luanxu 17, T9, QWERTY, and Emoji search."""
    d, s = ime_session.start(mode="multi_focus", chinese_mode="LUANXU_17", english_auto_cap=False)
    assert s is not None
    bar = CandidateBar(d, s)

    # 1. Same-field cursor move to START (offset 0) during Luanxu 17 composing
    d.set_text("甲乙", cursor=2)
    d.tap_keys("luanxu17_uniform", ["z", "t", "g", "m"], state=s)
    time.sleep(0.25)
    assert d.query_state().text == "甲乙中国"
    d.checkpoint("issue27_01_composing_before_cursor_move")

    x0, y0 = d.query_char_pos(0)
    d.tap(max(4, x0 - int(4 * s.density)), y0, pause_s=0.3)
    st = d.query_state()
    assert st.text == "甲乙中国"
    assert st.sel_start == 0
    d.checkpoint("issue27_02_after_cursor_move_start")

    d.tap_key("luanxu17_uniform", "d", state=s, pause_s=0.2)
    d.tap_key("luanxu17_uniform", "space", state=s, pause_s=0.25)
    assert d.query_state().text == "的甲乙中国"

    # 2. Same-field cursor move to END and MIDDLE
    d.set_text("前后", cursor=1)
    d.tap_keys("luanxu17_uniform", ["t", "y", "s", "m"], state=s)
    time.sleep(0.25)
    assert d.query_state().text == "前听说后"
    x_end, y_end = d.query_char_pos(4)
    d.tap(x_end + int(10 * s.density), y_end, pause_s=0.3)
    st = d.query_state()
    assert st.text == "前听说后"
    assert st.sel_start == 4

    d.set_text("前", cursor=1)
    d.tap_keys("luanxu17_uniform", ["t", "y", "s", "m"], state=s)
    time.sleep(0.25)
    x_mid, y_mid = d.query_char_pos(2)
    d.tap(x_mid, y_mid, pause_s=0.3)
    st = d.query_state()
    assert st.text == "前听说"
    assert st.sel_start in (1, 2), f"Expected cursor near 2, got {st.sel_start}"

    # 3. Option B: single key 'd' -> '的' and odd 3-key 'wxd' -> '我的' via Submit button
    s_mf = d.clear_text()
    d.tap_key("luanxu17_uniform", "d", state=s, pause_s=0.25)
    assert d.query_state().text == "的"
    d.checkpoint("issue27_03_option_b_single_key_d")
    d.tap_rect_center(s_mf.submit_rect, pause_s=0.3)
    assert d.query_state().last_submitted_text == "的"

    d.clear_text()
    d.tap_keys("luanxu17_uniform", ["w", "x", "d"], state=s)
    time.sleep(0.25)
    assert d.query_state().text == "我的"
    d.tap_rect_center(s_mf.submit_rect, pause_s=0.3)
    assert d.query_state().last_submitted_text == "我的"

    # 4. Disambiguation pill + partial selection auto-commit on focus switch
    d.clear_text()
    d.tap_keys("luanxu17_uniform", ["t", "y", "s", "m"], state=s)
    time.sleep(0.25)
    bar.tap_pill_dp(84)
    teng_top = d.query_state().text
    assert len(teng_top) >= 1 and teng_top != "听说" and not teng_top.isascii()
    d.tap_rect_center(s_mf.secondary_rect, pause_s=0.35)
    st = d.query_state()
    assert st.text == teng_top
    assert st.focused_field == "secondary"

    d.clear_text()
    d.tap_keys("luanxu17_uniform", ["t", "y", "s", "m"], state=s)
    time.sleep(0.25)
    bar.tap_candidate_dp(85)
    partial_preview = d.query_state().text
    assert len(partial_preview) == 2 and partial_preview.startswith("听") and not partial_preview.isascii()
    d.tap_rect_center(s_mf.secondary_rect, pause_s=0.35)
    assert d.query_state().text == partial_preview

    # 5. Cross-field focus switch + follow-up typing in Secondary
    d.clear_text()
    d.tap_keys("luanxu17_uniform", ["t", "y", "s", "m"], state=s)
    time.sleep(0.25)
    d.tap_rect_center(s_mf.secondary_rect, pause_s=0.35)
    st = d.query_state()
    assert st.text == "听说"
    assert st.secondary_text == ""
    assert st.focused_field == "secondary"
    d.checkpoint("issue27_04_after_focus_switch")

    d.tap_keys("luanxu17_uniform", ["z", "t", "g", "m"], state=s)
    d.tap_key("luanxu17_uniform", "space", state=s, pause_s=0.25)
    st = d.query_state()
    assert st.text == "听说"
    assert st.secondary_text == "中国"

    # 6. Submit & Clear (restarting=true chat-send flow)
    d.clear_text()
    d.tap_keys("luanxu17_uniform", ["z", "t", "g", "m"], state=s)
    time.sleep(0.25)
    d.tap_rect_center(s_mf.submit_clear_rect, pause_s=0.35)
    st = d.query_state()
    assert st.last_submitted_text == "中国"
    assert st.text == ""
    d.checkpoint("issue27_05_after_submit_clear")

    # 7. English T9 (Shift + 43556 -> 'Hello', NO trailing space on focus switch)
    ime_session.set_pref(english_mode="T9_9")
    d.clear_text()
    ime_session.switch_to_english(s, english_layout="en_t9", pause_s=0.35)
    d.tap_key("en_t9", "shift", state=s, pause_s=0.15)
    d.tap_keys("en_t9", ["4", "3", "5", "5", "6"], state=s)
    time.sleep(0.25)
    assert d.query_state().text == "Hello"
    d.checkpoint("issue27_06_en_t9_composing")
    d.tap_rect_center(s_mf.secondary_rect, pause_s=0.35)
    assert d.query_state().text == "Hello"

    # 8. English 26-key QWERTY: literal rawInput 'hai' preserved
    ime_session.set_pref(english_mode="QWERTY_26")
    ime_session.mark_english_active("en_qwerty26")
    d.clear_text()
    d.tap_keys("en_qwerty26", ["h", "a", "i"], state=s)
    time.sleep(0.25)
    d.tap_rect_center(s_mf.secondary_rect, pause_s=0.35)
    assert d.query_state().text == "hai"

    ime_session.switch_to_chinese(s, from_layout="en_qwerty26", pause_s=0.3)

    # 9. Emoji inline search isolation
    d.set_text("已有", cursor=2)
    d.flick_key("luanxu17_uniform", "sym", direction="up", state=s)
    time.sleep(0.3)
    EmojiPanel(d, s).open_search(pause_s=0.35)
    d.tap_keys("luanxu17_uniform", ["z", "t", "g", "m"], state=s)
    time.sleep(0.25)
    assert d.query_state().text == "已有"
    x_e, y_e = d.query_char_pos(0)
    d.tap(x_e, y_e, pause_s=0.3)
    assert d.query_state().text == "已有"

    # 10. Dark mode visual checkpoint
    ime_session.set_night_mode(True)
    s_dark = d.open_harness(mode="multi_focus", clear=True)
    d.tap_keys("luanxu17_uniform", ["t", "y", "s", "m"], state=s_dark)
    time.sleep(0.25)
    d.checkpoint("issue27_07_dark_composing")
    d.tap_rect_center(s_dark.secondary_rect, pause_s=0.35)
    assert d.query_state().text == "听说"
    d.checkpoint("issue27_08_dark_after_switch")
    ime_session.set_night_mode(False)


@pytest.mark.integration
@pytest.mark.slow
def test_ime_surface_alignment(ime_session: ImeSession) -> None:
    """Issue #47: Fresh IME starts must not strand the insets_animation leash at +navBarInsetPx."""
    d, _ = ime_session.start(open_harness=False)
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
        assert state.ime_visible, f"iter {i}: IME should be visible"
        sf_ty = d.ime_surface_top()
        assert sf_ty is not None, f"iter {i}: SurfaceFlinger InputMethod layer ty missing"
        expected_top = state.screen_h - state.ime_inset_px
        offset = sf_ty - expected_top
        assert abs(offset) <= 2.0, (
            f"iter {i}: IME surface offset={offset:+.1f}px "
            f"(sf_ty={sf_ty}, expectedTop={expected_top}, nav={state.nav_bar_inset_px})"
        )
    d.checkpoint("ime_surface_aligned_portrait")
    d.wait_for_rime_ready(timeout_s=60.0)
