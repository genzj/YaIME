"""Clipboard manager, Quick Paste, Pin/Unpin, Clear Active, TTL purge, and Settings E2E tests."""
from __future__ import annotations

import time

import pytest

from yaime_e2e.helpers import CandidateBar, ClipboardPanel, ImeSession, SettingsNavigator


def _verify_quick_paste_and_sensitive(d, bar: CandidateBar) -> None:
    s = d.set_clipboard("QuickPasteHello2026")
    assert s.clipboard_active_count == 1
    assert s.clipboard_active_top == "QuickPasteHello2026"
    d.checkpoint("clip_01_quick_paste_light")

    # Hide & re-show IME -> Quick Paste persists
    d.press_back(pause_s=0.6)
    d.open_harness(mode="text", clear=True)
    d.checkpoint("clip_02_quick_paste_after_reshow")

    bar.tap_quick_paste(pause_s=0.25)
    assert d.query_state().text == "QuickPasteHello2026"

    # Long text ellipsized + X dismiss without pasting
    d.clear_text()
    long_clip = "LongClipboardSnippetForEllipsisVerification_ABCDEFGHIJKLMNOPQRSTUVWXYZ_0123456789"
    d.set_clipboard(long_clip)
    d.checkpoint("clip_03_quick_paste_long_ellipsized")
    bar.dismiss_quick_paste(pause_s=0.25)
    s = d.query_state()
    assert s.text == ""
    d.checkpoint("clip_04_quick_paste_dismissed")

    # Sensitive clip (EXTRA_IS_SENSITIVE) ignored completely
    prev_count = s.clipboard_active_count
    d.set_clipboard("SuperSecretPassword!99", sensitive=True)
    s = d.query_state()
    assert s.clipboard_active_count == prev_count
    assert s.clipboard_active_top != "SuperSecretPassword!99"


def _verify_panel_pin_delete_and_clear(d, ime_session: ImeSession, s, bar: CandidateBar, clip: ClipboardPanel) -> None:
    for item in ("ClipboardDelta", "ClipboardGamma", "ClipboardBeta", "ClipboardAlpha"):
        d.set_clipboard(item)
    bar.dismiss_quick_paste(pause_s=0.2)
    d.flick_key("luanxu17_uniform", "123", "up", state=s)
    time.sleep(0.25)
    d.checkpoint("clip_05_panel_active_light")

    # Unlocked tap pastes & returns
    clip.tap_card0(pause_s=0.3)
    assert d.query_state().text == "ClipboardAlpha"

    # English 26-key 123 flick-up opens Clipboard too -> Lock mode stays in panel
    d.clear_text()
    ime_session.switch_to_english(s, english_layout="en_qwerty26", pause_s=0.25)
    d.flick_key("en_qwerty26", "123", "up", state=s)
    time.sleep(0.25)

    clip.tap_lock(pause_s=0.2)
    clip.tap_card0(pause_s=0.25)
    assert d.query_state().text == "ClipboardAlpha"

    # Long-press Active card -> Delete -> Cancel preserves entry
    clip.long_press_card0()
    d.checkpoint("clip_06_active_longpress_popup")
    clip.tap_popup_offset(38, pause_s=0.3)
    d.checkpoint("clip_07_delete_confirm_popup")
    clip.tap_popup_offset(-32, pause_s=0.3)
    assert d.query_state().clipboard_active_top == "ClipboardAlpha"

    # Long-press -> Pin -> moves to Pinned
    clip.long_press_card0()
    clip.tap_popup_offset(-38, pause_s=0.35)
    st = d.query_state()
    assert st.clipboard_pinned_count == 1
    assert st.clipboard_pinned_top == "ClipboardAlpha"

    # Pinned tab -> long-press -> Unpin back to Active
    clip.tap_pinned_tab(pause_s=0.3)
    d.checkpoint("clip_08_panel_pinned_tab")
    clip.long_press_card0()
    d.checkpoint("clip_09_pinned_longpress_popup")
    clip.tap_popup_offset(0, pause_s=0.35)
    st = d.query_state()
    assert st.clipboard_pinned_count == 0
    assert st.clipboard_active_top == "ClipboardAlpha"

    # Active tab -> long-press -> Delete -> Confirm
    clip.tap_active_tab(pause_s=0.3)
    clip.long_press_card0()
    clip.tap_popup_offset(38, pause_s=0.3)
    clip.tap_popup_offset(32, pause_s=0.35)
    assert d.query_state().clipboard_active_top != "ClipboardAlpha"

    # Pin one remaining item, then verify Clear All Active (cancel vs confirm) leaves pinned intact
    clip.long_press_card0()
    clip.tap_popup_offset(-38, pause_s=0.35)
    st = d.query_state()
    assert st.clipboard_pinned_count == 1
    active_before_clear = st.clipboard_active_count
    assert active_before_clear >= 2

    clip.tap_clear_all(pause_s=0.3)
    d.checkpoint("clip_12_clear_active_confirm_popup")
    clip.tap_clear_cancel(pause_s=0.3)
    st = d.query_state()
    assert st.clipboard_active_count == active_before_clear
    assert st.clipboard_pinned_count == 1

    clip.tap_clear_all(pause_s=0.3)
    clip.tap_clear_confirm(pause_s=0.35)
    st = d.query_state()
    assert st.clipboard_active_count == 0
    assert st.clipboard_pinned_count == 1
    d.checkpoint("clip_13_active_cleared_empty")

    clip.tap_lock(pause_s=0.2)
    clip.tap_return(pause_s=0.25)
    ime_session.switch_to_chinese(s, from_layout="en_qwerty26", pause_s=0.25)


@pytest.mark.panels
@pytest.mark.clipboard
def test_clipboard(ime_session: ImeSession) -> None:
    """Issue #6: Clipboard manager, 123 flick-up entry, Quick Paste, Pin/Unpin, Delete confirm, TTL & Settings."""
    d, s = ime_session.start(mode="text", clipboard_ttl_days=7, reset_clipboard=True)
    assert s is not None
    bar = CandidateBar(d, s)
    clip = ClipboardPanel(d, s)
    nav = SettingsNavigator(d, s.screen_w, s.screen_h)

    try:
        _verify_quick_paste_and_sensitive(d, bar)
        _verify_panel_pin_delete_and_clear(d, ime_session, s, bar, clip)

        # TTL auto-cleanup: 10-day active expires, 30-day pinned survives
        ime_session.set_pref(reset_clipboard=True, clipboard_ttl_days=7)
        d.set_pref(seed_clipboard_active="ExpiredOldActive", seed_clipboard_age_days=10)
        d.set_pref(seed_clipboard_active="FreshRecentActive", seed_clipboard_age_days=1)
        d.set_pref(seed_clipboard_pinned="ImmortalOldPinned", seed_clipboard_age_days=30)
        st = d.query_state()
        assert st.clipboard_active_count == 2
        assert st.clipboard_pinned_count == 1

        ime_session.set_night_mode(True)
        s_dark = d.open_harness(mode="text", clear=True)
        d.flick_key("luanxu17_uniform", "123", "up", state=s_dark)
        time.sleep(0.35)
        st = d.query_state()
        assert st.clipboard_active_count == 1
        assert st.clipboard_active_top == "FreshRecentActive"
        assert st.clipboard_pinned_count == 1
        assert st.clipboard_pinned_top == "ImmortalOldPinned"
        d.checkpoint("clip_10_panel_active_dark_after_ttl")

        ClipboardPanel(d, s_dark).tap_return(pause_s=0.2)
        ime_session.set_night_mode(False)

        # GeneralSettingsActivity clipboard TTL card
        d.open_settings()
        assert nav.tap_text("通用与剪贴板", pause_s=0.6), "Should open GeneralSettingsActivity"
        nav.tap_scrolling("30天", max_swipes=5, pause_s=0.4)
        d.checkpoint("clip_11_settings_ttl_card")
        d.press_back(pause_s=0.4)
        d.press_back(pause_s=0.6)
        assert d.query_state().clipboard_ttl_days == 30
    finally:
        d.set_pref(clipboard_ttl_days=7, reset_clipboard=True)
