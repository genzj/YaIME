"""Numpad, Symbol panel localization, and Emoji input/search E2E tests."""
from __future__ import annotations

import time

import pytest

from yaime_e2e.helpers import EmojiPanel, ImeSession, PanelBottomBar


@pytest.mark.panels
def test_numpad_and_symbols(ime_session: ImeSession) -> None:
    """Open 9-key numpad via 123, type digits, then open Symbol panel and tap a symbol tile."""
    d, s = ime_session.start(mode="text")
    assert s is not None

    d.tap_key("luanxu17_uniform", "123", state=s, pause_s=0.3)
    d.checkpoint("numpad9")
    d.tap_keys("numpad9", ["1", "2", "3"], state=s)
    assert d.query_state().text == "123"

    d.tap_key("numpad9", "sym", state=s, pause_s=0.35)
    d.checkpoint("symbol_panel")

    dl, dt, dr, _ = d.keyboard_deck_bounds(s)
    d.tap(dl + int((dr - dl) * (1.0 / 12.0)), dt + int(60 * s.density), pause_s=0.25)
    st = d.query_state()
    assert len(st.text) > 3, f"Tapping symbol should append punctuation, got {st.text!r}"


@pytest.mark.panels
@pytest.mark.visual
def test_en_sym_panel_l10n(ime_session: ImeSession) -> None:
    """Issue #41: English 'Sym' key label, default 'English' symbol tab, Numpad inheritance, and localized panel."""
    d, s = ime_session.start(mode="text", english_auto_cap=False)
    assert s is not None
    dl, dt, dr, _ = d.keyboard_deck_bounds(s)
    sym_tile0 = (dl + int((dr - dl) * (1.0 / 12.0)), dt + int(60 * s.density))
    bottom = PanelBottomBar(d, s)

    # 1. Switch to English 26-key -> verify 'Sym' key label
    ime_session.switch_to_english(s, english_layout="en_qwerty26", pause_s=0.3)
    d.checkpoint("issue41_01_en26_sym_key")

    # 2. Tap 'Sym' -> opens localized English symbol panel on 'English' tab
    d.tap_key("en_qwerty26", "sym", state=s, pause_s=0.45)
    d.checkpoint("issue41_02_en_symbols_panel_light")
    d.tap(*sym_tile0, pause_s=0.3)
    assert d.query_state().text == ","

    # 3. Flick up on 'Sym' -> opens localized English Emoji tab
    d.flick_key("en_qwerty26", "sym", direction="up", state=s)
    time.sleep(0.4)
    d.checkpoint("issue41_03_en_emoji_panel_light")
    bottom.tap_return(pause_s=0.3)

    # 4. Numpad entered from English opens 'English' symbol tab
    d.tap_key("en_qwerty26", "123", state=s, pause_s=0.3)
    d.checkpoint("issue41_04_numpad_from_en_sym_key")
    d.tap_key("numpad9", "sym", state=s, pause_s=0.45)
    d.tap(*sym_tile0, pause_s=0.3)
    assert d.query_state().text == ",,"

    # 5. Dark mode English symbol panel
    ime_session.set_night_mode(True)
    time.sleep(0.45)
    d.tap_key("en_qwerty26", "sym", state=s, pause_s=0.45)
    d.checkpoint("issue41_05_en_symbols_panel_dark")
    bottom.tap_return(pause_s=0.3)
    ime_session.set_night_mode(False)
    time.sleep(0.4)

    # 6. English T9 shows 'Sym' label
    ime_session.set_pref(english_mode="T9_9")
    ime_session.mark_english_active("en_t9")
    s_t9 = d.open_harness(mode="text", clear=True)
    d.checkpoint("issue41_06_ent9_sym_key")

    # 7. Switch back to Chinese and confirm symbol panel reverts to Chinese labels on '常用'
    ime_session.switch_to_chinese(s_t9, from_layout="en_t9", pause_s=0.3)
    ime_session.set_pref(english_mode="QWERTY_26")
    d.tap_key("luanxu17_uniform", "sym", state=s_t9, pause_s=0.45)
    d.checkpoint("issue41_07_cn_symbols_restored")
    PanelBottomBar(d, s_t9).tap_return(pause_s=0.3)


@pytest.mark.panels
def test_emoji_input(ime_session: ImeSession) -> None:
    """Emoji tab entrances (flick up/down/long-press), Top-10 frequency promotion, categories, and inline search."""
    d, s = ime_session.start(mode="text", reset_emoji_freq=True)
    assert s is not None
    emoji = EmojiPanel(d, s)

    # 1. Flick UP on 符 -> frequent slot 0 (😂)
    d.flick_key("luanxu17_uniform", "sym", direction="up", state=s)
    time.sleep(0.3)
    d.checkpoint("emoji_open_flick_up")
    emoji.tap_frequent(0, pause_s=0.25)
    assert d.query_state().text == "😂"

    # 2. Flick DOWN on 符 -> frequent slot 2 (👍)
    d.clear_text()
    d.flick_key("luanxu17_uniform", "sym", direction="down", state=s)
    time.sleep(0.3)
    emoji.tap_frequent(2, pause_s=0.25)
    assert d.query_state().text == "👍"

    # 3. Long-press 符 -> switch to Nature category & promote to Top-10 #1
    d.clear_text()
    d.long_press_key("luanxu17_uniform", "sym", hold_ms=420, state=s)
    time.sleep(0.35)
    d.checkpoint("emoji_open_longpress")

    emoji.tap_category(215, pause_s=0.25)
    d.checkpoint("emoji_category_nature")
    emoji.tap_grid(0, pause_s=0.25)
    nature_emoji = d.query_state().text
    assert nature_emoji in ("🐵", "🐒", "🐶", "🐱"), f"Got unexpected Nature emoji {nature_emoji!r}"

    for _ in range(2):
        d.long_press_key("luanxu17_uniform", "sym", hold_ms=420, state=s)
        time.sleep(0.25)
        emoji.tap_grid(0, pause_s=0.25)

    d.clear_text()
    d.flick_key("luanxu17_uniform", "sym", direction="up", state=s)
    time.sleep(0.3)
    d.checkpoint("emoji_frequent_promoted")
    emoji.tap_frequent(0, pause_s=0.25)
    assert d.query_state().text == nature_emoji

    # 4. Inline Emoji Search -> Chinese search ("中国" -> 🇨🇳)
    d.clear_text()
    d.flick_key("luanxu17_uniform", "sym", direction="up", state=s)
    time.sleep(0.3)
    s_search = emoji.open_search(pause_s=0.35)
    d.checkpoint("emoji_search_idle")
    assert s_search.ime_inset_px > s.ime_inset_px + int(40 * s.density)

    d.tap_keys("luanxu17_uniform", ["z", "t", "g", "m"], state=s)
    time.sleep(0.3)
    d.checkpoint("emoji_search_cn_live")
    assert d.query_state().text == "", "Typing Chinese in Emoji Search must NOT leak text into host EditText"

    emoji.tap_search_result(s_search, pause_s=0.3)
    assert d.query_state().text == "🇨🇳"

    # 5. Switch to English inside Emoji Search -> search "coffee" -> ☕
    d.clear_text()
    ime_session.switch_to_english(s, english_layout="en_qwerty26", pause_s=0.25)
    d.tap_keys("en_qwerty26", list("coffee"), state=s)
    time.sleep(0.3)
    d.checkpoint("emoji_search_en_live")
    assert d.query_state().text == "", "Typing English in Emoji Search must NOT leak text into host EditText"
    emoji.tap_search_result(s_search, pause_s=0.3)
    assert d.query_state().text == "☕"

    ime_session.switch_to_chinese(s, from_layout="en_qwerty26", pause_s=0.2)

    # 6. Back to Emoji tab
    emoji.tap_back_from_search(s_search, pause_s=0.35)
    d.checkpoint("emoji_search_back_to_tab")

    # 7. Dark mode visual checkpoint
    ime_session.set_night_mode(True)
    s_dark = d.open_harness(mode="text", clear=True)
    d.flick_key("luanxu17_uniform", "sym", direction="up", state=s_dark)
    time.sleep(0.3)
    d.checkpoint("emoji_tab_dark")
    EmojiPanel(d, s_dark).tap_return(pause_s=0.2)
    ime_session.set_night_mode(False)
