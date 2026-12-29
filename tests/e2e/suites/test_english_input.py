"""English QWERTY 26-key & T9 core input, OOV candidate tap, and auto-space punctuation E2E tests."""
from __future__ import annotations

import time

import pytest

from yaime_e2e.helpers import CandidateBar, ImeSession


@pytest.mark.english
def test_english_modes(ime_session: ImeSession) -> None:
    """Verify switching between English 26-key QWERTY and 9-key T9 modes."""
    d, s = ime_session.start(mode="text", english_auto_cap=False)
    assert s is not None

    ime_session.switch_to_english(s, english_layout="en_qwerty26", pause_s=0.3)
    d.checkpoint("en_qwerty26")

    d.tap_keys("en_qwerty26", ["h", "i"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    st = d.query_state()
    assert "hi" in st.text.lower(), f"EN 26-key 'hi' + space should commit hi, got {st.text!r}"

    # Switch English mode to 9-key T9
    ime_session.set_pref(english_mode="T9_9")
    ime_session.mark_english_active("en_t9")
    d.clear_text()
    time.sleep(0.3)
    d.tap_keys("en_t9", ["4", "3", "5", "5", "6"], state=s)
    time.sleep(0.25)
    d.checkpoint("en_t9_composing")

    d.tap_key("en_t9", "space", state=s, pause_s=0.25)
    st = d.query_state()
    assert "hello" in st.text.lower(), f"EN T9 43556 + space should commit hello, got {st.text!r}"

    ime_session.switch_to_chinese(s, from_layout="en_t9", pause_s=0.25)


@pytest.mark.english
def test_en_enter_backspace_space(ime_session: ImeSession) -> None:
    """Bugs #2, #3, #9: English Enter literal commit, Backspace clear, and out-of-dict Space."""
    d, s = ime_session.start(mode="text", english_auto_cap=False)
    assert s is not None
    ime_session.switch_to_english(s, english_layout="en_qwerty26", pause_s=0.3)

    # Bug #2a: out-of-dict word 'hai' + Enter -> exact 'hai'
    d.tap_keys("en_qwerty26", ["h", "a", "i"], state=s)
    d.tap_key("en_qwerty26", "enter", state=s, pause_s=0.25)
    assert d.query_state().text == "hai"

    # Bug #2b: in-dict word 'go' + Enter -> exact 'go'
    d.clear_text()
    d.tap_keys("en_qwerty26", ["g", "o"], state=s)
    d.tap_key("en_qwerty26", "enter", state=s, pause_s=0.25)
    assert d.query_state().text == "go"

    # Bug #3: 'a' + Backspace -> empty ''
    d.clear_text()
    d.tap_key("en_qwerty26", "a", state=s)
    d.tap_key("en_qwerty26", "backspace", state=s, pause_s=0.25)
    assert d.query_state().text == ""

    # Bug #9: out-of-dict 'asdfg' + Space -> 'asdfg '
    d.clear_text()
    d.tap_keys("en_qwerty26", ["a", "s", "d", "f", "g"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    assert d.query_state().text == "asdfg "

    d.clear_text()
    d.tap_keys("en_qwerty26", ["h", "a", "i"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    assert d.query_state().text == "hai "

    ime_session.switch_to_chinese(s, from_layout="en_qwerty26", pause_s=0.25)


@pytest.mark.english
def test_en_oov_candidate_tap(ime_session: ImeSession) -> None:
    """Out-of-dict and capitalized English words appear in the candidate strip and commit on tap."""
    d, s = ime_session.start(mode="text", english_auto_cap=False)
    assert s is not None
    ime_session.switch_to_english(s, english_layout="en_qwerty26", pause_s=0.3)
    bar = CandidateBar(d, s)

    # 1. Completely out-of-dict proper noun 'Jacky'
    d.tap_key("en_qwerty26", "shift", state=s, pause_s=0.12)
    d.tap_keys("en_qwerty26", ["j", "a", "c", "k", "y"], state=s)
    time.sleep(0.25)
    d.checkpoint("en_oov_jacky_candidate")
    bar.tap_candidate_dp(36)
    assert d.query_state().text == "Jacky "

    # 2. Prefix OOV word 'hai'
    d.clear_text()
    d.tap_keys("en_qwerty26", ["h", "a", "i"], state=s)
    time.sleep(0.25)
    d.checkpoint("en_oov_hai_candidate")
    bar.tap_candidate_dp(24)
    assert d.query_state().text == "hai "

    # 3. Capitalized dictionary word 'Hello'
    d.clear_text()
    d.tap_key("en_qwerty26", "shift", state=s, pause_s=0.12)
    d.tap_keys("en_qwerty26", ["h", "e", "l", "l", "o"], state=s)
    time.sleep(0.25)
    d.checkpoint("en_cap_hello_candidate")
    bar.tap_candidate_dp(34)
    assert d.query_state().text == "Hello "

    # 4. Single-letter word 'I'
    d.clear_text()
    d.tap_key("en_qwerty26", "shift", state=s, pause_s=0.12)
    d.tap_key("en_qwerty26", "i", state=s, pause_s=0.25)
    bar.tap_candidate_dp(16)
    assert d.query_state().text == "I "

    ime_session.switch_to_chinese(s, from_layout="en_qwerty26", pause_s=0.25)


@pytest.mark.english
def test_en_auto_space_punct(ime_session: ImeSession) -> None:
    """Issues #26 & #28: English auto-space retraction WITHOUT trailing space across QWERTY and T9."""
    d, s = ime_session.start(mode="text", english_auto_cap=False)
    assert s is not None
    ime_session.switch_to_english(s, english_layout="en_qwerty26", pause_s=0.3)
    bar = CandidateBar(d, s)

    # 1. QWERTY candidate tap -> 'hello ' -> ',' retracts auto-space -> 'hello,'
    d.tap_keys("en_qwerty26", ["h", "e", "l", "l", "o"], state=s)
    time.sleep(0.25)
    bar.tap_candidate_dp(34)
    assert d.query_state().text == "hello "
    d.tap_key("en_qwerty26", "comma", state=s, pause_s=0.25)
    assert d.query_state().text == "hello,"
    d.checkpoint("issue26_01_qwerty_cand_comma")

    # 2. Chained ellipsis: 'Hey' + '.' + '.' + '.' -> 'Hey...'
    d.clear_text()
    d.tap_key("en_qwerty26", "shift", state=s, pause_s=0.12)
    d.tap_keys("en_qwerty26", ["h", "e", "y"], state=s)
    time.sleep(0.25)
    bar.tap_candidate_dp(28)
    assert d.query_state().text == "Hey "
    for expected in ("Hey.", "Hey..", "Hey..."):
        d.tap_key("en_qwerty26", "period", state=s, pause_s=0.25)
        assert d.query_state().text == expected
    d.checkpoint("issue26_02_hey_ellipsis")

    # 2b. Manual Space after 'Hey...' followed by word
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.2)
    d.tap_keys("en_qwerty26", ["w", "o", "r", "l", "d"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    assert d.query_state().text == "Hey... world "

    # 2c. Manual Space after 'hey.' must not be retracted by ','
    d.clear_text()
    d.tap_keys("en_qwerty26", ["h", "e", "y"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    d.tap_key("en_qwerty26", "period", state=s, pause_s=0.25)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    d.tap_key("en_qwerty26", "comma", state=s, pause_s=0.25)
    assert d.query_state().text == "hey. ,"

    # 2d. Composing word directly into triggering symbol
    d.clear_text()
    d.tap_key("en_qwerty26", "shift", state=s, pause_s=0.12)
    d.tap_keys("en_qwerty26", ["g", "o", "o", "d"], state=s)
    d.tap_key("en_qwerty26", "comma", state=s, pause_s=0.25)
    assert d.query_state().text == "Good,"
    d.tap_key("en_qwerty26", "period", state=s, pause_s=0.25)
    assert d.query_state().text == "Good,."
    d.checkpoint("issue26_02b_good_direct_comma_dot")

    # 2e. Composing word directly into non-triggering symbol
    d.clear_text()
    d.tap_key("en_qwerty26", "shift", state=s, pause_s=0.12)
    d.tap_keys("en_qwerty26", ["g", "o", "o", "d"], state=s)
    d.flick_key("en_qwerty26", "s", direction="down", state=s)
    time.sleep(0.25)
    assert d.query_state().text == "Good-"

    # 3. QWERTY composing + Space -> '.' retracts space
    d.clear_text()
    d.tap_keys("en_qwerty26", ["h", "e", "l", "l", "o"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    assert d.query_state().text == "hello "
    d.tap_key("en_qwerty26", "period", state=s, pause_s=0.25)
    assert d.query_state().text == "hello."

    # 4. Candidate tap + flick '?'
    d.clear_text()
    d.tap_keys("en_qwerty26", ["h", "e", "l", "l", "o"], state=s)
    time.sleep(0.25)
    bar.tap_candidate_dp(34)
    d.flick_key("en_qwerty26", "comma", direction="up", state=s)
    time.sleep(0.25)
    assert d.query_state().text == "hello?"

    # 5. Keep-space symbols: '-', '%', '(', "'"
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
        assert d.query_state().text == expected, f"Issue #26: '{label}' must keep auto-space"

    # 6. Manual Space must NOT be retracted by ','
    d.clear_text()
    d.tap_keys("en_qwerty26", ["h", "e", "l", "l", "o"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    d.tap_key("en_qwerty26", "comma", state=s, pause_s=0.25)
    assert d.query_state().text == "hello  ,"

    # 7. Switching EN -> ZH -> EN resets auto-space state
    d.clear_text()
    d.tap_keys("en_qwerty26", ["h", "e", "l", "l", "o"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    d.tap_key("en_qwerty26", "lang", state=s, pause_s=0.3)
    d.tap_key("luanxu17_uniform", "lang", state=s, pause_s=0.3)
    d.tap_key("en_qwerty26", "comma", state=s, pause_s=0.25)
    assert d.query_state().text == "hello ,"

    # 8. External cursor movement resets auto-space state
    d.clear_text()
    d.tap_keys("en_qwerty26", ["h", "e", "l", "l", "o"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    d.shell("input", "keyevent", "21")  # KEYCODE_DPAD_LEFT
    time.sleep(0.15)
    d.shell("input", "keyevent", "22")  # KEYCODE_DPAD_RIGHT
    time.sleep(0.15)
    d.tap_key("en_qwerty26", "comma", state=s, pause_s=0.25)
    assert d.query_state().text == "hello ,"

    # 9. Mid-text candidate tap + ','
    d.set_text("foo-bar", cursor=4)
    time.sleep(0.2)
    d.tap_keys("en_qwerty26", ["h", "e", "l", "l", "o"], state=s)
    time.sleep(0.2)
    bar.tap_candidate_dp(34)
    assert d.query_state().text == "foo-hello bar"
    d.tap_key("en_qwerty26", "comma", state=s, pause_s=0.25)
    assert d.query_state().text == "foo-hello,bar"

    # 10. T9 English: 43556 + Space + ',' -> '.'
    ime_session.set_pref(english_mode="T9_9")
    ime_session.mark_english_active("en_t9")
    d.clear_text()
    time.sleep(0.3)
    d.tap_keys("en_t9", ["4", "3", "5", "5", "6"], state=s)
    d.tap_key("en_t9", "space", state=s, pause_s=0.25)
    assert d.query_state().text == "hello "
    d.tap_key("en_t9", "p0", state=s, pause_s=0.25)
    assert d.query_state().text == "hello,"
    d.tap_key("en_t9", "p1", state=s, pause_s=0.25)
    assert d.query_state().text == "hello,."
    d.checkpoint("issue26_03_t9_chained_punct")

    # 11. T9 composing directly into ',' then '.'
    d.clear_text()
    d.tap_keys("en_t9", ["4", "3", "5", "5", "6"], state=s)
    d.tap_key("en_t9", "p0", state=s, pause_s=0.25)
    assert d.query_state().text == "hello,"
    d.tap_key("en_t9", "p1", state=s, pause_s=0.25)
    assert d.query_state().text == "hello,."

    ime_session.switch_to_chinese(s, from_layout="en_t9", pause_s=0.25)
