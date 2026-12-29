"""English Shift/CapsLock LEDs, auto-capitalization, QWERTY flick-down hints, and T9 Shift LED E2E tests."""
from __future__ import annotations

import time

import pytest

from yaime_e2e.helpers import ImeSession, SettingsNavigator


@pytest.mark.english
@pytest.mark.visual
def test_en_shift_capslock_led(ime_session: ImeSession) -> None:
    """Bug #4: Shift single-cap, double-tap CapsLock, long-press CapsLock, and LED state."""
    d, s = ime_session.start(mode="text", english_auto_cap=False)
    assert s is not None
    ime_session.switch_to_english(s, english_layout="en_qwerty26", pause_s=0.3)

    # Single-press Shift + a + n + Space -> 'An '
    d.tap_key("en_qwerty26", "shift", state=s, pause_s=0.12)
    d.tap_keys("en_qwerty26", ["a", "n"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    assert d.query_state().text == "An "

    # Double-tap Shift -> CapsLock ON (LED lit) -> 'AN '
    d.clear_text()
    d.tap_key("en_qwerty26", "shift", state=s, pause_s=0.05)
    d.tap_key("en_qwerty26", "shift", state=s, pause_s=0.2)
    d.checkpoint("en_capslock_led_on")
    d.tap_keys("en_qwerty26", ["a", "n"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    assert d.query_state().text == "AN "

    # Tap Shift once to exit CapsLock
    d.tap_key("en_qwerty26", "shift", state=s, pause_s=0.2)
    d.checkpoint("en_capslock_led_off")

    # Long-press Shift -> CapsLock ON -> 'AN '
    d.clear_text()
    d.long_press_key("en_qwerty26", "shift", hold_ms=420, state=s)
    d.tap_keys("en_qwerty26", ["a", "n"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    assert d.query_state().text == "AN "

    d.tap_key("en_qwerty26", "shift", state=s, pause_s=0.15)
    ime_session.switch_to_chinese(s, from_layout="en_qwerty26", pause_s=0.25)


@pytest.mark.english
def test_en_auto_capitalize(ime_session: ImeSession) -> None:
    """Issue #29: English sentence-start auto-capitalization in QWERTY & T9 + Settings toggle."""
    d, s = ime_session.start(mode="text", english_auto_cap=True)
    assert s is not None
    nav = SettingsNavigator(d, s.screen_w, s.screen_h)
    ime_session.switch_to_english(s, english_layout="en_qwerty26", pause_s=0.3)

    # 1. Fresh empty field auto-shifts QWERTY -> 'Hello world '
    d.checkpoint("issue29_01_qwerty_autoshift_on")
    d.tap_keys("en_qwerty26", ["h", "e", "l", "l", "o"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    d.tap_keys("en_qwerty26", ["w", "o", "r", "l", "d"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    assert d.query_state().text == "Hello world "

    # 2. Period retracts space -> manual Space -> auto-shifts next sentence
    d.tap_key("en_qwerty26", "period", state=s, pause_s=0.25)
    assert d.query_state().text == "Hello world."
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.2)
    d.tap_keys("en_qwerty26", ["n", "e", "x", "t"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    assert d.query_state().text == "Hello world. Next "
    d.checkpoint("issue29_02_after_period_space")

    # 3. Single Shift tap cancels auto-cap without entering CapsLock
    d.clear_text()
    time.sleep(0.2)
    d.tap_key("en_qwerty26", "shift", state=s, pause_s=0.1)
    d.tap_keys("en_qwerty26", ["h", "i"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    assert d.query_state().text == "hi "

    # 4. Backspacing back to empty re-enables auto-cap
    d.clear_text()
    time.sleep(0.2)
    d.tap_key("en_qwerty26", "a", state=s)
    d.tap_key("en_qwerty26", "backspace", state=s, pause_s=0.2)
    d.tap_keys("en_qwerty26", ["h", "i"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    assert d.query_state().text == "Hi "

    # 5. Newline triggers auto-cap
    d.clear_text()
    time.sleep(0.2)
    d.tap_keys("en_qwerty26", ["o", "n", "e"], state=s)
    d.tap_key("en_qwerty26", "enter", state=s, pause_s=0.2)
    d.tap_key("en_qwerty26", "enter", state=s, pause_s=0.25)
    d.tap_keys("en_qwerty26", ["t", "w", "o"], state=s)
    d.tap_key("en_qwerty26", "space", state=s, pause_s=0.25)
    assert d.query_state().text == "One\nTwo "

    # 6. T9 English auto-capitalizes at sentence start and after '. '
    ime_session.set_pref(english_mode="T9_9")
    ime_session.mark_english_active("en_t9")
    d.clear_text()
    time.sleep(0.3)
    d.tap_keys("en_t9", ["4", "3", "5", "5", "6"], state=s)
    d.tap_key("en_t9", "p1", state=s, pause_s=0.25)
    d.tap_key("en_t9", "space", state=s, pause_s=0.2)
    d.tap_keys("en_t9", ["4", "3", "5", "5", "6"], state=s)
    d.tap_key("en_t9", "space", state=s, pause_s=0.25)
    assert d.query_state().text == "Hello. Hello "
    d.checkpoint("issue29_03_t9_autocap")

    # 7. URI mode forces QWERTY 26 and does NOT auto-capitalize
    s_uri = d.open_harness(mode="uri", clear=True)
    d.tap_keys("en_qwerty26", ["a", "b"], state=s_uri)
    time.sleep(0.2)
    assert d.query_state().text == "ab"

    # 8. Settings switch OFF disables auto-cap completely
    ime_session.set_pref(english_mode="QWERTY_26", english_auto_cap=False)
    ime_session.mark_english_active("en_qwerty26")
    s_off = d.open_harness(mode="text", clear=True)
    d.tap_keys("en_qwerty26", ["h", "i"], state=s_off)
    d.tap_key("en_qwerty26", "space", state=s_off, pause_s=0.25)
    assert d.query_state().text == "hi "

    # 9. EnglishSettingsActivity renders toggle cleanly
    d.open_settings()
    assert nav.tap_text("英文输入", pause_s=0.6), "Should open EnglishSettingsActivity"
    time.sleep(0.4)
    d.checkpoint("issue29_04_settings_toggle")
    d.press_back(pause_s=0.3)
    d.press_back(pause_s=0.4)

    ime_session.set_pref(english_mode="QWERTY_26", english_auto_cap=True)
    s_end = d.open_harness(mode="text", clear=True)
    ime_session.switch_to_chinese(s_end, from_layout="en_qwerty26", pause_s=0.25)


@pytest.mark.english
@pytest.mark.visual
def test_en_qwerty_flick_down_hints(ime_session: ImeSession) -> None:
    """Issue #39: EN 26-key staggered flick-up/down hints, height auto-hide, and landscape clamping."""
    d, s = ime_session.start(mode="text", english_auto_cap=False)
    assert s is not None
    ime_session.switch_to_english(s, english_layout="en_qwerty26", pause_s=0.35)

    # 1. Default height (268dp) Light mode
    d.checkpoint("issue39_01_en26_268dp_light")

    for key in ("a", "s", "z", "c", "i", "y", "l", "comma", "period"):
        d.flick_key("en_qwerty26", key, direction="down", state=s)
    assert d.query_state().text == "_-'>*^\"'/"

    # 2. Shifted / uppercase state at 268dp Light
    d.clear_text()
    d.tap_key("en_qwerty26", "shift", state=s, pause_s=0.2)
    d.checkpoint("issue39_02_en26_shifted_268dp_light")
    d.tap_key("en_qwerty26", "shift", state=s, pause_s=0.15)

    # 3. Default height (268dp) Dark mode
    ime_session.set_night_mode(True)
    time.sleep(0.35)
    d.checkpoint("issue39_03_en26_268dp_dark")
    ime_session.set_night_mode(False)

    # 4. Compact height (200dp): flick-down still visible & staggered
    ime_session.set_pref(height_portrait_dp=200)
    s_200 = d.open_harness(mode="text", clear=True)
    assert s_200.height_portrait_dp == 200
    d.checkpoint("issue39_04_en26_200dp_light")

    # 5. Minimum height (180dp): flick-down auto-hidden
    ime_session.set_pref(height_portrait_dp=180)
    s_180 = d.open_harness(mode="text", clear=True)
    assert s_180.height_portrait_dp == 180
    d.checkpoint("issue39_05_en26_180dp_min_hidden_light")

    # 6. Landscape default (196dp): corner inset clamped
    ime_session.set_pref(height_portrait_dp=268)
    ime_session.set_landscape(pause_s=1.2)
    d.open_harness(mode="text", clear=True)
    time.sleep(0.5)
    d.checkpoint("issue39_06_en26_landscape_light")

    ime_session.restore_portrait(pause_s=1.5)
    s_restore = d.open_harness(mode="text", clear=True)
    ime_session.switch_to_chinese(s_restore, from_layout="en_qwerty26", pause_s=0.25)


@pytest.mark.english
@pytest.mark.visual
def test_en_t9_shift_led(ime_session: ImeSession) -> None:
    """Issue #37: T9 simplified key faces, Shift LED bar glow, single-shift consumption, and mid-word CAPS."""
    d, s = ime_session.start(mode="text", english_mode="T9_9", english_auto_cap=True)
    assert s is not None
    ime_session.switch_to_english(s, english_layout="en_t9", pause_s=0.35)
    s = d.query_state()
    d.checkpoint("issue37_01_t9_autocap_light")

    # 1. Type first key '4' under auto-cap -> Shift extinguishes while preview stays capitalized
    d.tap_key("en_t9", "4", state=s, pause_s=0.25)
    first_preview = d.query_state().text
    assert len(first_preview) >= 1 and first_preview[0].isupper()
    d.checkpoint("issue37_02_t9_after_first_key_shift_off")

    # 2. Finish '43556' -> 'Hello'
    d.tap_keys("en_t9", ["3", "5", "5", "6"], state=s)
    time.sleep(0.25)
    assert d.query_state().text == "Hello"
    d.checkpoint("issue37_03_t9_composing_hello_shift_off")

    # 3. Backspace from 5 chars down to 1 key ('4')
    for _ in range(4):
        d.tap_key("en_t9", "backspace", state=s, pause_s=0.14)
    time.sleep(0.2)
    one_left = d.query_state().text
    assert len(one_left) >= 1 and one_left[0].isupper()
    d.checkpoint("issue37_04_t9_backspace_to_1_shift_still_off")

    # 4. Backspace last char -> empty re-enables auto-cap Shift
    d.tap_key("en_t9", "backspace", state=s, pause_s=0.25)
    assert d.query_state().text == ""
    d.checkpoint("issue37_05_t9_backspace_empty_autocap_back_on")

    # 5. Commit auto-capped T9 word -> 'Hello '
    d.tap_keys("en_t9", ["4", "3", "5", "5", "6"], state=s)
    d.tap_key("en_t9", "space", state=s, pause_s=0.25)
    assert d.query_state().text == "Hello "

    # 6. Mid-word double-tap Shift -> whole word upgrades to 'HELLO'
    d.tap_keys("en_t9", ["4", "3", "5", "5", "6"], state=s)
    time.sleep(0.2)
    assert d.query_state().text == "Hello hello"
    d.tap_key("en_t9", "shift", state=s, pause_s=0.09)
    d.tap_key("en_t9", "shift", state=s, pause_s=0.25)
    assert d.query_state().text == "Hello HELLO"
    d.checkpoint("issue37_06_t9_double_shift_caps_light")

    # 7. Commit while in CAPS_LOCK -> 'HELLO '
    d.tap_key("en_t9", "space", state=s, pause_s=0.25)
    assert d.query_state().text == "Hello HELLO "

    # 8. Tokyo Night Dark + active CAPS_LOCK LED bar glow
    ime_session.set_pref(theme_id="tokyo_night")
    ime_session.set_night_mode(True)
    time.sleep(0.6)
    s_dark = d.open_harness(mode="text", clear=True)
    d.tap_keys("en_t9", ["4", "3", "5", "5", "6"], state=s_dark)
    d.tap_key("en_t9", "shift", state=s_dark, pause_s=0.09)
    d.tap_key("en_t9", "shift", state=s_dark, pause_s=0.25)
    assert d.query_state().text == "HELLO"
    d.checkpoint("issue37_07_t9_caps_tokyo_night_dark")

    # 9. Minimum portrait height (180dp)
    ime_session.set_pref(height_portrait_dp=180)
    time.sleep(0.45)
    d.checkpoint("issue37_08_t9_min_height_caps_dark")
    s_min = d.query_state()
    d.tap_key("en_t9", "shift", state=s_min, pause_s=0.15)

    # Restore baseline prefs & switch cleanly back to Chinese mode
    ime_session.set_pref(english_mode="QWERTY_26", height_portrait_dp=268, theme_id="default")
    ime_session.set_night_mode(False)
    time.sleep(0.4)
    s_end = d.open_harness(mode="text", clear=True)
    ime_session.switch_to_chinese(s_end, from_layout="en_qwerty26", pause_s=0.25)
