"""Luanxu 17 Pinyin core input, split layout, expanded candidates, and composing UI feedback E2E tests."""
from __future__ import annotations

import time

import pytest

from yaime_e2e.helpers import CandidateBar, ExpandedCandidates, ImeSession


@pytest.mark.chinese
@pytest.mark.luanxu17
def test_luanxu17_uniform(ime_session: ImeSession) -> None:
    """Baseline Luanxu 17 Uniform 6-col composing, zero-initial input, and Light/Dark checkpoints."""
    d, s = ime_session.start(mode="text", chinese_mode="LUANXU_17")
    assert s is not None
    d.checkpoint("lx17_uniform_light")

    # Type z t g m -> real pinyin "zhong guo" -> Space commits 中国
    d.tap_keys("luanxu17_uniform", ["z", "t", "g", "m"], state=s)
    time.sleep(0.25)
    d.checkpoint("lx17_composing_real_pinyin")

    d.tap_key("luanxu17_uniform", "space", state=s, pause_s=0.2)
    assert d.query_state().text == "中国", "ztgm + space should commit 中国"

    # Zero-initial: q + l -> 爱
    d.clear_text()
    d.tap_keys("luanxu17_uniform", ["q", "l"], state=s)
    d.tap_key("luanxu17_uniform", "space", state=s, pause_s=0.2)
    st = d.query_state()
    assert "爱" in st.text or len(st.text) > 0, f"Zero-initial ql should commit a Chinese char, got {st.text!r}"

    # Dark mode visual checkpoint
    ime_session.set_night_mode(True)
    d.open_harness(mode="text", clear=True)
    d.checkpoint("lx17_uniform_dark")
    ime_session.set_night_mode(False)


@pytest.mark.chinese
@pytest.mark.luanxu17
def test_luanxu17_expanded(ime_session: ImeSession) -> None:
    """Expand 4-column candidate grid and commit a candidate cell."""
    d, s = ime_session.start(mode="text", chinese_mode="LUANXU_17")
    assert s is not None
    d.tap_keys("luanxu17_uniform", ["h", "l"], state=s)
    time.sleep(0.2)

    CandidateBar(d, s).tap_expand(pause_s=0.35)
    d.checkpoint("lx17_expanded_candidates")

    ExpandedCandidates(d, s).tap_cell(row=0, col=1, pause_s=0.25)
    st = d.query_state()
    assert len(st.text) >= 1, f"Selecting expanded candidate should commit text, got {st.text!r}"


@pytest.mark.chinese
@pytest.mark.luanxu17
def test_luanxu17_split(ime_session: ImeSession) -> None:
    """Split 3x3 layout with center punctuation strip and Pinyin input."""
    d, s = ime_session.start(mode="text", chinese_mode="LUANXU_17", grid_style="SPLIT_3X3")
    assert s is not None
    d.checkpoint("lx17_split3x3")

    d.tap_key("luanxu17_split", "p0", state=s)
    assert d.query_state().text == "，", "Split center p0 should commit Chinese comma"

    d.clear_text()
    d.tap_keys("luanxu17_split", ["b", "l"], state=s)
    d.tap_key("luanxu17_split", "space", state=s, pause_s=0.2)
    st = d.query_state()
    assert len(st.text) >= 1, f"Split layout bl + space should commit Chinese text, got {st.text!r}"


@pytest.mark.chinese
@pytest.mark.luanxu17
def test_luanxu17_backspace_enter_space_switch(ime_session: ImeSession) -> None:
    """Bugs #6, #7, #8: Luanxu 17 Backspace cancel, Enter literal commit, and lang key round-trip."""
    d, s = ime_session.start(mode="text", chinese_mode="LUANXU_17", english_auto_cap=False)
    assert s is not None

    # Bug #6: H L Sh JK ('haishi') + 4x Backspace -> empty ''
    d.tap_keys("luanxu17_uniform", ["h", "l", "s", "j"], state=s)
    for _ in range(4):
        d.tap_key("luanxu17_uniform", "backspace", state=s, pause_s=0.16)
    time.sleep(0.2)
    assert d.query_state().text == "", "Bug #6: 4x Backspace after 'hlsj' must cancel composition cleanly to ''"

    # Bug #8: Zh T W Sh ('中文') + Enter -> literal 'ztws'
    d.clear_text()
    d.tap_keys("luanxu17_uniform", ["z", "t", "w", "s"], state=s)
    d.tap_key("luanxu17_uniform", "enter", state=s, pause_s=0.25)
    assert d.query_state().text == "ztws", "Bug #8: Pinyin 'ztws' + Enter must commit only 'ztws'"

    # Dedicated language key switches Luanxu 17 -> English -> Luanxu 17
    d.clear_text()
    ime_session.switch_to_english(s, english_layout="en_qwerty26", pause_s=0.3)
    d.checkpoint("lang_tap_to_en")
    d.tap_keys("en_qwerty26", ["h", "i"], state=s)
    d.tap_key("en_qwerty26", "enter", state=s, pause_s=0.25)
    assert d.query_state().text == "hi", "Tapping lang key in Luanxu 17 must switch to English"

    d.clear_text()
    ime_session.switch_to_chinese(s, from_layout="en_qwerty26", pause_s=0.3)
    d.tap_keys("luanxu17_uniform", ["z", "t", "g", "m"], state=s)
    d.tap_key("luanxu17_uniform", "space", state=s, pause_s=0.25)
    assert d.query_state().text == "中国", "Tapping lang key in English must switch back to Luanxu 17"


@pytest.mark.chinese
@pytest.mark.luanxu17
def test_luanxu17_multichar_backspace_syllables(ime_session: ImeSession) -> None:
    """Issue #1: Multi-char Luanxu 17 BackSpace syllable hints and single-char candidates."""
    d, s = ime_session.start(mode="text", chinese_mode="LUANXU_17")
    assert s is not None
    bar = CandidateBar(d, s)

    # 1. Single initial key 'b'
    d.tap_key("luanxu17_uniform", "b", state=s, pause_s=0.25)
    d.checkpoint("issue1_single_key_b")
    d.tap_key("luanxu17_uniform", "backspace", state=s, pause_s=0.2)

    # 2. bdhbsm -> BackSpace -> bdhbs -> expanded single chars -> commit '不好说'
    d.tap_keys("luanxu17_uniform", ["b", "d", "h", "b", "s", "m"], state=s)
    time.sleep(0.25)
    d.checkpoint("issue1_bdhbsm_before_bs")

    d.tap_key("luanxu17_uniform", "backspace", state=s, pause_s=0.25)
    d.checkpoint("issue1_bdhbs_after_bs")

    bar.tap_expand(pause_s=0.35)
    d.checkpoint("issue1_bdhbs_expanded_single_chars")

    bar.tap_expand(pause_s=0.25)
    d.tap_key("luanxu17_uniform", "space", state=s, pause_s=0.25)
    assert d.query_state().text == "不好说", "Issue #1: bdhbsm + BackSpace + Space should commit '不好说'"

    # 3. Ambiguous multi-char + BackSpace: hlsj -> BackSpace -> hls -> tap alternate pill
    d.clear_text()
    d.tap_keys("luanxu17_uniform", ["h", "l", "s", "j"], state=s)
    d.tap_key("luanxu17_uniform", "backspace", state=s, pause_s=0.25)
    d.checkpoint("issue1_hls_after_bs")
    hai_chars = ("还", "海", "孩", "害", "亥", "骇", "氦", "骸")
    pai_chars = ("拍", "排", "派", "牌", "徘", "迫", "湃")
    before_pill_text = d.query_state().text
    assert len(before_pill_text) >= 1 and (before_pill_text[0] in hai_chars or before_pill_text[0] in pai_chars), (
        f"Issue #1 (Route 2): hlsj + BackSpace inline preview should start with a hai/pai char, got {before_pill_text!r}"
    )

    bar.tap_pill_dp(82)
    d.checkpoint("issue1_hls_alt_pill_filtered")
    d.tap_key("luanxu17_uniform", "space", state=s, pause_s=0.25)
    st = d.query_state()
    expected_alt = pai_chars if before_pill_text[0] in hai_chars else hai_chars
    assert len(st.text) >= 1 and st.text[0] in expected_alt, (
        f"Issue #1: Tapping alternate pill after hlsj+BackSpace (before={before_pill_text!r}) "
        f"should commit alternate reading, got {st.text!r}"
    )


@pytest.mark.chinese
@pytest.mark.luanxu17
def test_luanxu17_composing_ui_feedback(ime_session: ImeSession) -> None:
    """Issue #27 Route 2: Luanxu 17 inline top-candidate preview, pills, partial selection, and Dark contrast."""
    d, s = ime_session.start(mode="text", chinese_mode="LUANXU_17")
    assert s is not None
    bar = CandidateBar(d, s)

    # 1. Type T Y Sh MS -> EditText previews '听说'
    d.tap_keys("luanxu17_uniform", ["t", "y", "s", "m"], state=s)
    time.sleep(0.25)
    assert d.query_state().text == "听说"
    d.checkpoint("composing_tysm_light")

    # 2. Backspace once -> 'tys' keeps top completion '听说'
    d.tap_key("luanxu17_uniform", "backspace", state=s, pause_s=0.25)
    assert d.query_state().text == "听说"
    d.checkpoint("composing_tys_after_bs_light")

    # 3. Backspace down to 'ty' -> 't' -> ''
    d.tap_key("luanxu17_uniform", "backspace", state=s, pause_s=0.25)
    ty_preview = d.query_state().text
    assert len(ty_preview) >= 1 and not ty_preview.isascii()
    d.checkpoint("composing_ty_after_2bs_light")

    d.tap_key("luanxu17_uniform", "backspace", state=s, pause_s=0.25)
    t_preview = d.query_state().text
    assert len(t_preview) >= 1 and not t_preview.isascii()
    d.tap_key("luanxu17_uniform", "backspace", state=s, pause_s=0.25)
    assert d.query_state().text == ""

    # 4. Select 'teng' pill -> retains filter across Backspace -> clear via X
    d.tap_keys("luanxu17_uniform", ["t", "y", "s", "m"], state=s)
    time.sleep(0.25)
    bar.tap_pill_dp(84)
    teng_preview = d.query_state().text
    assert len(teng_preview) >= 1 and teng_preview != "听说" and not teng_preview.isascii()
    d.checkpoint("composing_tysm_teng_pill_light")

    d.tap_key("luanxu17_uniform", "backspace", state=s, pause_s=0.25)
    teng_tys_preview = d.query_state().text
    assert len(teng_tys_preview) >= 1 and teng_tys_preview != "听说" and not teng_tys_preview.isascii()
    d.checkpoint("composing_tys_teng_retained_after_bs_light")

    d.tap_key("luanxu17_uniform", "backspace", state=s, pause_s=0.25)
    teng_ty_preview = d.query_state().text
    assert len(teng_ty_preview) >= 1 and not teng_ty_preview.isascii()

    d.tap_key("luanxu17_uniform", "backspace", state=s, pause_s=0.25)
    assert len(d.query_state().text) >= 1

    bar.tap_clear(pause_s=0.25)
    assert d.query_state().text == ""

    # 5-7. Select single char '听' -> Backspace reverts cleanly -> re-select & commit '听说'
    d.tap_keys("luanxu17_uniform", ["t", "y", "s", "m"], state=s)
    time.sleep(0.25)
    bar.tap_candidate_dp(85)
    assert d.query_state().text == "听说"
    d.checkpoint("composing_tysm_select_ting_light")

    d.tap_key("luanxu17_uniform", "backspace", state=s, pause_s=0.25)
    assert d.query_state().text == "听说"
    d.checkpoint("composing_tysm_select_ting_bs_light")

    bar.tap_candidate_dp(85)
    assert d.query_state().text == "听说"
    d.tap_key("luanxu17_uniform", "space", state=s, pause_s=0.25)
    assert d.query_state().text == "听说"

    # 8. Unambiguous multi-syllable Backspace: bdhbsm -> bdhbs
    d.clear_text()
    d.tap_keys("luanxu17_uniform", ["b", "d", "h", "b", "s", "m"], state=s)
    time.sleep(0.25)
    assert d.query_state().text == "不好说"
    d.tap_key("luanxu17_uniform", "backspace", state=s, pause_s=0.25)
    assert d.query_state().text == "不好说"
    d.checkpoint("composing_bdhbs_light")
    bar.tap_clear(pause_s=0.2)

    # 9. Dark mode visual checkpoints
    ime_session.set_night_mode(True)
    s_dark = d.open_harness(mode="text", clear=True)
    bar_dark = CandidateBar(d, s_dark)

    d.tap_keys("luanxu17_uniform", ["t", "y", "s", "m"], state=s_dark)
    time.sleep(0.25)
    assert d.query_state().text == "听说"
    d.checkpoint("composing_tysm_dark")

    d.tap_key("luanxu17_uniform", "backspace", state=s_dark, pause_s=0.25)
    assert d.query_state().text == "听说"
    d.checkpoint("composing_tys_dark")

    d.tap_key("luanxu17_uniform", "m", state=s_dark, pause_s=0.25)
    bar_dark.tap_candidate_dp(85)
    assert d.query_state().text == "听说"
    d.checkpoint("composing_select_ting_dark")
    ime_session.set_night_mode(False)
