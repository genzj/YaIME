"""Luanxu 17 RIME disambiguation, userdb drag-delete, and live redeploy E2E tests."""
from __future__ import annotations

import time

import pytest

from yaime_e2e.helpers import CandidateBar, ExpandedCandidates, ImeSession, SettingsNavigator, wait_until


@pytest.mark.chinese
@pytest.mark.luanxu17
@pytest.mark.rime
def test_luanxu17_pinyin_disambiguation(ime_session: ImeSession) -> None:
    """Bug #1: Pinyin disambiguation pills for ambiguous combinations (MS+WZ, NR+NR)."""
    d, s = ime_session.start(mode="text", chinese_mode="LUANXU_17")
    assert s is not None
    bar = CandidateBar(d, s)

    se_chars = ("色", "瑟", "涩", "塞", "啬", "穑")
    me_chars = ("么", "嚒", "庅")

    # MS + WZ ('mw') -> pinyin candidates ['se', 'me'] (or ['me', 'se'] after userdb learning)
    d.tap_keys("luanxu17_uniform", ["m", "w"], state=s)
    time.sleep(0.25)
    initial_mw = d.query_state().text
    assert initial_mw in se_chars or initial_mw in me_chars, (
        f"Bug #1 (Route 2): MS+WZ inline composing preview should be a se/me char, got {initial_mw!r}"
    )
    d.checkpoint("pinyin_selector_mw")

    bar.tap_pill_dp(82)
    expected_mw_chars = me_chars if initial_mw in se_chars else se_chars
    filtered_mw = d.query_state().text
    assert filtered_mw in expected_mw_chars, (
        f"Bug #1 (Route 2): Tapping pill 1 for MS+WZ should switch inline preview to {expected_mw_chars}, got {filtered_mw!r}"
    )
    d.checkpoint("pinyin_selector_mw_me_filtered")

    d.tap_key("luanxu17_uniform", "space", state=s, pause_s=0.25)
    mw_committed = d.query_state().text
    assert mw_committed in expected_mw_chars, (
        f"Bug #1: Selecting alternate pinyin pill for MS+WZ should commit one of {expected_mw_chars}, got {mw_committed!r}"
    )

    ran_chars = ("然", "染", "燃", "冉", "髯")
    nan_chars = ("难", "男", "南", "楠", "喃")

    # NR + NR ('nn') -> pinyin candidates ['ran', 'nan']
    d.clear_text()
    d.tap_keys("luanxu17_uniform", ["n", "n"], state=s)
    time.sleep(0.25)
    initial_nn = d.query_state().text
    assert initial_nn in ran_chars or initial_nn in nan_chars, (
        f"Bug #1 (Route 2): NR+NR inline composing preview should be a ran/nan char, got {initial_nn!r}"
    )
    d.checkpoint("pinyin_selector_nn")

    bar.tap_pill_dp(90)
    expected_nn_chars = nan_chars if initial_nn in ran_chars else ran_chars
    filtered_nn = d.query_state().text
    assert filtered_nn in expected_nn_chars, (
        f"Bug #1 (Route 2): Tapping pill 1 for NR+NR should switch inline preview to {expected_nn_chars}, got {filtered_nn!r}"
    )
    d.checkpoint("pinyin_selector_nn_nan_filtered")

    d.tap_key("luanxu17_uniform", "space", state=s, pause_s=0.25)
    st = d.query_state()
    assert st.text in expected_nn_chars, (
        f"Bug #1: Selecting alternate pill for NR+NR should commit one of {expected_nn_chars}, got {st.text!r}"
    )


def _reset_tysm_top_userdb(d, state) -> None:
    """Clear any prior userdb boost on 'tysm' top candidate so custom phrases rank deterministically."""
    bar = CandidateBar(d, state)
    d.clear_text()
    d.tap_keys("luanxu17_uniform", ["t", "y", "s", "m"], state=state)
    time.sleep(0.2)
    bar.drag_candidate_up(x_dp=32.0, target_y_offset_from_top_dp=-32.0, steps=5, pause_after_up_s=0.2)
    bar.tap_clear(pause_s=0.2)


def _create_tysm_user_phrase(d, state) -> str:
    bar = CandidateBar(d, state)
    d.clear_text()
    d.tap_keys("luanxu17_uniform", ["t", "y", "s", "m"], state=state)
    time.sleep(0.25)
    bar.tap_candidate_dp(85)
    bar.tap_candidate_dp(68)
    word = d.query_state().text
    assert len(word) == 2 and word.startswith("听") and word != "听说", (
        f"Expected 2-char custom user phrase starting with '听' (not '听说'), got {word!r}"
    )
    return word


@pytest.mark.chinese
@pytest.mark.luanxu17
@pytest.mark.rime
def test_luanxu17_candidate_drag_delete(ime_session: ImeSession) -> None:
    """Press-and-drag-up user-dictionary word deletion in CandidateBarView and ExpandedCandidateView."""
    d, s = ime_session.start(mode="text", chinese_mode="LUANXU_17")
    assert s is not None
    bar = CandidateBar(d, s)

    _reset_tysm_top_userdb(d, s)

    # 1. Create custom user phrase in Light mode
    user_word = _create_tysm_user_phrase(d, s)
    d.clear_text()
    d.tap_keys("luanxu17_uniform", ["t", "y", "s", "m"], state=s)
    time.sleep(0.25)
    d.checkpoint("delete_user_word_present_light")

    # 2. Unarmed partial drag cancels cleanly
    bar.drag_candidate_up(
        x_dp=32.0,
        target_y_offset_from_top_dp=18.0,
        steps=4,
        on_before_up=lambda: d.checkpoint("delete_drag_unarmed_light"),
    )
    assert d.query_state().text == user_word, (
        "Releasing candidate drag below drop zone must cancel without committing or clearing composition"
    )

    # 3. Armed drag above CandidateBarView deletes user phrase permanently
    bar.drag_candidate_up(
        x_dp=32.0,
        target_y_offset_from_top_dp=-32.0,
        steps=6,
        on_before_up=lambda: d.checkpoint("delete_drag_armed_light"),
    )
    d.checkpoint("delete_toast_removed_light")

    d.tap_key("luanxu17_uniform", "space", state=s, pause_s=0.25)
    assert d.query_state().text == "听说", f"After deleting user word {user_word!r}, Space must commit '听说'"

    d.clear_text()
    d.tap_keys("luanxu17_uniform", ["t", "y", "s", "m"], state=s)
    d.tap_key("luanxu17_uniform", "space", state=s, pause_s=0.25)
    assert d.query_state().text == "听说", f"Deleted user word {user_word!r} must remain gone on retype"

    _reset_tysm_top_userdb(d, s)

    # 4. Built-in word ('中国') stays intact
    d.clear_text()
    d.tap_keys("luanxu17_uniform", ["z", "t", "g", "m"], state=s)
    time.sleep(0.25)
    bar.drag_candidate_up(x_dp=32.0, target_y_offset_from_top_dp=-32.0, steps=6)
    d.checkpoint("delete_toast_builtin_light")
    d.tap_key("luanxu17_uniform", "space", state=s, pause_s=0.25)
    assert d.query_state().text == "中国", "Built-in dictionary word '中国' must stay available"

    # 5. Dark mode + ExpandedCandidateView long-press & drag-up deletion
    ime_session.set_night_mode(True)
    s_dark = d.open_harness(mode="text", clear=True)
    bar_dark = CandidateBar(d, s_dark)
    grid_dark = ExpandedCandidates(d, s_dark)

    user_word_dark = _create_tysm_user_phrase(d, s_dark)
    d.clear_text()
    d.tap_keys("luanxu17_uniform", ["t", "y", "s", "m"], state=s_dark)
    time.sleep(0.25)

    bar_dark.tap_expand(pause_s=0.35)
    grid_dark.drag_cell_to_delete(
        row=0,
        col=0,
        hold_before_move_ms=360,
        on_after_hold=lambda: d.checkpoint("delete_expanded_longpress_dark"),
        on_before_up=lambda: d.checkpoint("delete_expanded_armed_dark"),
    )
    d.checkpoint("delete_expanded_toast_dark")

    grid_dark.tap_cell(row=0, col=0, pause_s=0.25)
    assert d.query_state().text == "听说", (
        f"After deleting {user_word_dark!r} from ExpandedCandidateView, cell 0 must commit '听说'"
    )
    _reset_tysm_top_userdb(d, s_dark)
    ime_session.set_night_mode(False)


@pytest.mark.chinese
@pytest.mark.luanxu17
@pytest.mark.rime
@pytest.mark.slow
def test_luanxu17_rime_redeploy(ime_session: ImeSession) -> None:
    """Tapping Redeploy in Settings must preserve live Chinese IME input and yaime_extras overlay."""
    d, s = ime_session.start(mode="text", chinese_mode="LUANXU_17")
    assert s is not None
    nav = SettingsNavigator(d, s.screen_w, s.screen_h)

    # Confirm Chinese composing works before redeploy
    d.tap_keys("luanxu17_uniform", ["z", "t", "g", "m"], state=s)
    time.sleep(0.25)
    d.tap_key("luanxu17_uniform", "space", state=s, pause_s=0.2)
    assert d.query_state().text == "中国", "Before redeploy, ztgm+space should commit 中国"

    # Open Settings -> General & Clipboard, locate Redeploy button via ElementTree XML, and tap it
    d.adb_client.clear_logcat()
    d.open_settings()
    assert nav.tap_text("通用与剪贴板", pause_s=0.6), "Should open GeneralSettingsActivity"
    node = None
    for attempt in range(5):
        node = d.ui.find_text("重新部署 RIME 词库", exact=True)
        if node is not None:
            break
        if attempt < 4:
            d.shell("input", "swipe", "540", "1900", "540", "400", "250")
            time.sleep(0.3)
    assert node is not None, "Could not locate Redeploy button in GeneralSettingsActivity"
    d.checkpoint("rime_redeploy_settings_button")
    d.tap(*node.center, pause_s=0.2)

    def _deploy_done() -> bool:
        logs = d.adb_client.read_logcat("YaIME-RimeJNI", "YaIME-RimeEngine")
        return "deploy: success" in logs and "Pruned raw dictionary sources" in logs

    wait_until(_deploy_done, timeout_s=45.0, poll_s=0.5, desc="RIME redeploy & source pruning")
    time.sleep(0.5)

    # Return to harness and verify Chinese input still composes
    s = d.open_harness(mode="text", clear=True)
    d.tap_keys("luanxu17_uniform", ["z", "t", "g", "m"], state=s)
    time.sleep(0.25)
    d.checkpoint("rime_redeploy_after_composing")
    d.tap_key("luanxu17_uniform", "space", state=s, pause_s=0.2)
    assert d.query_state().text == "中国", "After redeploy, ztgm+space must still commit 中国"

    # Verify yaime_extras overlay entry works on device: ltltlt -> 龘
    d.clear_text()
    d.tap_keys("luanxu17_uniform", ["l", "t", "l", "t", "l", "t"], state=s)
    time.sleep(0.25)
    d.tap_key("luanxu17_uniform", "space", state=s, pause_s=0.2)
    assert d.query_state().text == "龘", "After redeploy, ltltlt+space should commit 龘"
