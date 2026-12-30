"""AVD E2E & visual-loopback suites for 26-Key Chinese Full Pinyin (Issue #23 / #64)."""
from __future__ import annotations

import time

import pytest

from yaime_e2e.driver.client import AvdImeDriver
from yaime_e2e.driver.models import HarnessState
from yaime_e2e.helpers.panels import CandidateBar
from yaime_e2e.helpers.session import ImeSession
from yaime_e2e.helpers.wait import wait_for_text


def _expect_text(d: AvdImeDriver, expected: str, timeout_s: float = 2.5) -> HarnessState:
    st = wait_for_text(d, expected, timeout_s=timeout_s)
    assert st.text == expected, f"Expected text {expected!r}, got {st.text!r}"
    return st


@pytest.mark.chinese
@pytest.mark.pinyin26
@pytest.mark.rime
def test_pinyin26_core_input(ime_session: ImeSession) -> None:
    """Full pinyin phrases, 分词 ('), partial select + Backspace undo, jianpin, v->ü, typos, pins, and mixed EN-CN."""
    d, s = ime_session.start(mode="text", chinese_mode="FULL_PINYIN_26")
    assert s is not None
    assert s.chinese_mode == "FULL_PINYIN_26"
    bar = CandidateBar(d, s)

    # 1. Core full pinyin phrases & long sentence
    d.tap_keys("pinyin26", list("nihao"), state=s, pause_s=0.2)
    d.checkpoint("p26_core_01_composing_nihao_sep")
    d.tap_key("pinyin26", "space", state=s, pause_s=0.22)
    s = _expect_text(d, "你好")

    d.clear_text()
    d.tap_keys("pinyin26", list("zhonghuarenmingongheguo"), state=s, pause_s=0.25)
    d.tap_key("pinyin26", "space", state=s, pause_s=0.25)
    s = _expect_text(d, "中华人民共和国")

    # 2. Syllable separator 分词 (') during active Chinese composing: xi'an -> 西安
    d.clear_text()
    d.tap_keys("pinyin26", ["x", "i"], state=s, pause_s=0.18)
    d.tap_key("pinyin26", "sep", state=s, pause_s=0.18)
    d.tap_keys("pinyin26", ["a", "n"], state=s, pause_s=0.22)
    d.checkpoint("p26_core_02_composing_xian_sep")
    d.tap_key("pinyin26", "space", state=s, pause_s=0.22)
    s = _expect_text(d, "西安")

    # 3. Partial candidate selection ('你' at cand 2, ~145dp) + Backspace undo (highlight reset)
    d.clear_text()
    d.tap_keys("pinyin26", list("nihao"), state=s, pause_s=0.22)
    bar.tap_candidate_dp(145.0, pause_s=0.25)  # select partial 1-char candidate '你'
    d.checkpoint("p26_core_03_partial_selected")
    st_partial = d.query_state()
    assert st_partial.text.startswith("你") and len(st_partial.text) >= 2, (
        f"Partial selection of '你' should remain composing (previewing '你…'), got {st_partial.text!r}"
    )
    d.tap_key("pinyin26", "backspace", state=s, pause_s=0.22)
    d.checkpoint("p26_core_04_partial_backspace_undo")
    assert d.query_state().text == "你好", "Backspace after partial select should revert cleanly to '你好' composing preview"
    d.tap_key("pinyin26", "space", state=s, pause_s=0.22)
    s = _expect_text(d, "你好")

    # 4. Super-jianpin: nh -> 你好, wsm -> 为什么, chsh -> 城市
    for keys, expected in [("nh", "你好"), ("wsm", "为什么"), ("chsh", "城市")]:
        d.clear_text()
        d.tap_keys("pinyin26", list(keys), state=s, pause_s=0.22)
        d.tap_key("pinyin26", "space", state=s, pause_s=0.22)
        got = d.query_state().text
        assert got == expected or (len(got) >= len(expected) and not got.isascii()), (
            f"Super-jianpin {keys!r} expected Chinese (ideally {expected!r}), got {got!r}"
        )

    # 5. v -> ü tolerance: nv -> 女, lve -> 略
    for keys, expected in [("nv", "女"), ("lve", "略")]:
        d.clear_text()
        d.tap_keys("pinyin26", list(keys), state=s, pause_s=0.22)
        d.tap_key("pinyin26", "space", state=s, pause_s=0.22)
        s = _expect_text(d, expected)

    # 6. Typo auto-correction: nihoa -> 你好, zhogn -> 中
    for keys, expected in [("nihoa", "你好"), ("zhogn", "中")]:
        d.clear_text()
        d.tap_keys("pinyin26", list(keys), state=s, pause_s=0.22)
        d.tap_key("pinyin26", "space", state=s, pause_s=0.22)
        s = _expect_text(d, expected)

    # 7. Pinned candidates: d -> 的, m -> 吗
    for key, expected in [("d", "的"), ("m", "吗")]:
        d.clear_text()
        d.tap_key("pinyin26", key, state=s, pause_s=0.2)
        d.tap_key("pinyin26", "space", state=s, pause_s=0.2)
        s = _expect_text(d, expected)

    # 8. Mixed English-first: Test'zhongwen, Testzhongwen, testzhongwen, iphonezhongwen
    d.clear_text()
    d.tap_key("pinyin26", "shift", state=s, pause_s=0.16)
    d.tap_keys("pinyin26", list("test"), state=s, pause_s=0.16)
    d.tap_key("pinyin26", "sep", state=s, pause_s=0.16)
    d.tap_keys("pinyin26", list("zhongwen"), state=s, pause_s=0.25)
    d.checkpoint("p26_core_05_mixed_Test_sep_zhongwen")
    d.tap_key("pinyin26", "space", state=s, pause_s=0.22)
    s = _expect_text(d, "Test中文")

    d.clear_text()
    d.tap_key("pinyin26", "shift", state=s, pause_s=0.16)
    d.tap_keys("pinyin26", list("testzhongwen"), state=s, pause_s=0.25)
    d.tap_key("pinyin26", "space", state=s, pause_s=0.22)
    s = _expect_text(d, "Test中文")

    for keys, expected in [
        ("testzhongwen", "test中文"),
        ("iphonezhongwen", "iPhone中文"),
        ("zhongwentest", "中文test"),
    ]:
        d.clear_text()
        d.tap_keys("pinyin26", list(keys), state=s, pause_s=0.25)
        d.tap_key("pinyin26", "space", state=s, pause_s=0.22)
        s = _expect_text(d, expected)

    # 9. Pure-Chinese non-regression guards: anquan, hezuo, manman, canjia
    for keys, expected in [
        ("anquan", "安全"),
        ("hezuo", "合作"),
        ("manman", "慢慢"),
        ("canjia", "参加"),
    ]:
        d.clear_text()
        d.tap_keys("pinyin26", list(keys), state=s, pause_s=0.22)
        d.tap_key("pinyin26", "space", state=s, pause_s=0.22)
        s = _expect_text(d, expected)


@pytest.mark.chinese
@pytest.mark.pinyin26
@pytest.mark.rime
@pytest.mark.visual
def test_pinyin26_caps_and_shift(ime_session: ImeSession) -> None:
    """Idle single-shift (⇧->⬆), locked Shift during Chinese composing, persistent EN CAPS mode, and clean exit."""
    d, s = ime_session.start(mode="text", chinese_mode="FULL_PINYIN_26")
    assert s is not None
    bar = CandidateBar(d, s)

    # 1. Idle single-shift (⇧ -> ⬆) capitalizes first letter then auto-returns to lowercase
    d.tap_key("pinyin26", "shift", state=s, pause_s=0.22)
    d.checkpoint("p26_caps_01_single_shifted")
    d.tap_keys("pinyin26", list("hello"), state=s, pause_s=0.25)
    d.tap_key("pinyin26", "space", state=s, pause_s=0.22)
    s = _expect_text(d, "Hello")

    # 2. Shift/CapsLock cannot toggle during active Chinese composing (分词 is shown instead)
    d.clear_text()
    d.tap_keys("pinyin26", ["x", "i"], state=s, pause_s=0.2)
    d.long_press_key("pinyin26", "sep", hold_ms=460, state=s)
    d.tap_keys("pinyin26", ["a", "n"], state=s, pause_s=0.25)
    d.tap_key("pinyin26", "space", state=s, pause_s=0.22)
    s = _expect_text(d, "西安")

    # 3. Persistent English CAPS dictionary mode (⇪ + EN 大写 badge + CapsLock LED)
    d.clear_text()
    d.long_press_key("pinyin26", "shift", hold_ms=460, state=s)
    d.checkpoint("p26_caps_02_capslock_idle")

    # First commit via candidate tap -> ALL-UPPERCASE and keeps CAPS_LOCK ON
    d.tap_keys("pinyin26", list("hel"), state=s, pause_s=0.25)
    d.checkpoint("p26_caps_03_capslock_candidates")
    bar.tap_candidate_dp(92.0, pause_s=0.25)
    s = d.query_state()
    assert s.text.startswith("HE") and s.text == s.text.upper(), (
        f"Expected ALL-UPPERCASE English dict candidate commit, got {s.text!r}"
    )
    prefix1 = s.text

    # Second commit via Space -> still ALL-UPPERCASE without re-pressing Caps Lock
    d.tap_keys("pinyin26", ["a", "i"], state=s, pause_s=0.22)
    d.tap_key("pinyin26", "space", state=s, pause_s=0.22)
    s = _expect_text(d, prefix1 + "AI")
    prefix2 = s.text

    # Third commit via Enter -> still ALL-UPPERCASE literal commit
    d.tap_keys("pinyin26", ["o", "k"], state=s, pause_s=0.22)
    d.tap_key("pinyin26", "enter", state=s, pause_s=0.22)
    s = _expect_text(d, prefix2 + "OK")

    # 4. Tap ⇪ to exit English CAPS mode cleanly back to yaime_pinyin26
    d.tap_key("pinyin26", "shift", state=s, pause_s=0.22)
    d.checkpoint("p26_caps_04_exited_to_pinyin26")
    d.tap_keys("pinyin26", list("nihao"), state=s, pause_s=0.25)
    d.tap_key("pinyin26", "space", state=s, pause_s=0.22)
    _expect_text(d, prefix2 + "OK你好")


@pytest.mark.chinese
@pytest.mark.pinyin26
@pytest.mark.gestures
@pytest.mark.visual
def test_pinyin26_gestures_and_themes(ime_session: ImeSession) -> None:
    """Flick-up digits/pairs, flick-down actions, 2D cross popups with EN badges, Light/Dark themes, and 中/En switch."""
    d, s = ime_session.start(mode="text", chinese_mode="FULL_PINYIN_26", english_auto_cap=False)
    assert s is not None
    d.checkpoint("p26_gest_01_light_idle")

    # 1. Flick-up digits 1-0 on Row 1 (q..p)
    for k in "qwertyuiop":
        d.flick_key("pinyin26", k, "up", state=s)
    assert d.query_state().text == "1234567890"

    # 2. Flick-up Luanxu-aligned CommitPair delimiters & punctuation
    for k, expected_pair in [("g", "（）"), ("h", "《》"), ("l", "“”")]:
        d.clear_text()
        d.flick_key("pinyin26", k, "up", state=s)
        st = _expect_text(d, expected_pair)
        assert (st.sel_start, st.sel_end) == (1, 1), f"CommitPair {expected_pair} should center cursor, got {st.sel_start}"

    d.clear_text()
    for k in ("b", "n", "m"):
        d.flick_key("pinyin26", k, "up", state=s)
    assert d.query_state().text == "？！……"

    # 3. Flick-down symbols & pair
    d.clear_text()
    for k in ("q", "e", "r", "b", "n"):
        d.flick_key("pinyin26", k, "down", state=s)
    assert d.query_state().text == "+×÷?!"

    d.clear_text()
    d.flick_key("pinyin26", "l", "down", state=s)
    st = _expect_text(d, "‘’")
    assert (st.sel_start, st.sel_end) == (1, 1)

    # 4. 2D four-way cross popups: default UP, EN-badged down/right wings, opposite-case left, edge flips
    d.clear_text()
    d.long_press_key(
        "pinyin26",
        "g",
        hold_ms=500,
        on_hold=lambda: d.checkpoint("p26_gest_02_cross_g_open"),
        state=s,
    )
    assert d.query_state().text == "（）"

    d.clear_text()
    d.long_press_slide_key(
        "pinyin26",
        "g",
        slide_dx_dp=0.0,
        slide_dy_dp=52.0,
        hold_ms=420,
        on_popup_slide=lambda: d.checkpoint("p26_gest_03_cross_g_en_badge_down"),
        state=s,
    )
    assert d.query_state().text == "("

    d.long_press_slide_key(
        "pinyin26",
        "g",
        slide_dx_dp=-48.0,
        slide_dy_dp=0.0,
        hold_ms=420,
        state=s,
    )
    assert d.query_state().text == "(G"

    for key, shot, expected in [
        ("q", "p26_gest_04_cross_q_left_edge", "1"),
        ("comma", "p26_gest_05_cross_comma_row4", "。"),
    ]:
        d.clear_text()
        d.long_press_key("pinyin26", key, hold_ms=420, on_hold=lambda sh=shot: d.checkpoint(sh), state=s)
        assert d.query_state().text == expected

    # 5. Dark theme visual checkpoints (idle + 2D cross popup)
    ime_session.set_night_mode(True)
    s_dark = d.open_harness(mode="text", clear=True)
    d.checkpoint("p26_gest_06_dark_idle")
    d.long_press_key(
        "pinyin26",
        "g",
        hold_ms=420,
        on_hold=lambda: d.checkpoint("p26_gest_07_dark_cross_popup"),
        state=s_dark,
    )
    ime_session.set_night_mode(False)

    # 6. 中/En round-trip switching
    s_rt = d.open_harness(mode="text", clear=True)
    ime_session.switch_to_english(s_rt, from_layout="pinyin26", english_layout="en_qwerty26", pause_s=0.3)
    d.tap_keys("en_qwerty26", ["h", "i"], state=s_rt)
    d.tap_key("en_qwerty26", "enter", state=s_rt, pause_s=0.25)
    assert d.query_state().text == "hi"

    ime_session.switch_to_chinese(s_rt, from_layout="en_qwerty26", pause_s=0.3)
    d.tap_keys("pinyin26", list("nihao"), state=s_rt, pause_s=0.22)
    d.tap_key("pinyin26", "space", state=s_rt, pause_s=0.22)
    _expect_text(d, "hi你好")
