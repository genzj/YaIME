"""Theme palettes, Force Dark appearance mode, dismiss button, hint alignment, and UI label language E2E tests."""
from __future__ import annotations

import time

import pytest

from yaime_e2e.helpers import CandidateBar, ImeSession, SettingsNavigator, png_region_mean_luma


@pytest.mark.theme
@pytest.mark.visual
def test_theme_palettes(ime_session: ImeSession) -> None:
    """Extended color palettes, themed Settings UI, Theme Preview (Light/Dark + 3 scenes), and live IME theming."""
    d, s = ime_session.start(mode="text", theme_id="catppuccin", theme_appearance_mode="FOLLOW_SYSTEM")
    assert s is not None
    assert s.theme_id == "catppuccin"

    # 1. SettingsActivity styled with Catppuccin Latte
    d.open_settings()
    d.checkpoint("theme_settings_catppuccin_light")

    # 2. Second-level ThemeSettingsActivity: Light & Dark previews + all 3 scenes
    d.open_harness(mode="text", clear=True)
    d.open_theme_settings(preview_dark=False, preview_scene=0)
    d.checkpoint("theme_preview_catppuccin_light_composing")

    assert d.tap_ui_text("Solarized", pause_s=0.45), "Should find and tap Solarized card in ThemeSettingsActivity"
    d.checkpoint("theme_preview_solarized_light_selected")

    d.open_harness(mode="text", clear=True)
    assert d.query_state().theme_id == "solarized"

    ime_session.set_pref(theme_id="catppuccin")
    for scene_idx, shot in [
        (0, "theme_preview_catppuccin_dark_composing"),
        (1, "theme_preview_catppuccin_dark_symbols"),
        (2, "theme_preview_catppuccin_dark_feedback"),
    ]:
        if scene_idx > 0:
            d.open_harness(mode="text", clear=True)
        d.open_theme_settings(preview_dark=True, preview_scene=scene_idx)
        d.checkpoint(shot)

    # 3. Live IME & Settings UI under Dark OS theme with Gruvbox Dark
    ime_session.set_night_mode(True)
    ime_session.set_pref(theme_id="gruvbox")
    d.open_settings()
    d.checkpoint("theme_settings_gruvbox_dark")

    s_dark = d.open_harness(mode="text", clear=True)
    assert s_dark.theme_id == "gruvbox"
    d.tap_keys("pinyin26", list("nihao"), state=s_dark)
    d.checkpoint("theme_live_ime_gruvbox_dark")

    # 4. Live IME under Light OS with Rose Pine Dawn + Tokyo Night Dark preview
    ime_session.set_night_mode(False)
    ime_session.set_pref(theme_id="rose_pine")
    s_light = d.open_harness(mode="text", clear=True)
    d.tap_keys("pinyin26", list("nihao"), state=s_light)
    d.checkpoint("theme_live_ime_rose_pine_light")

    ime_session.set_pref(theme_id="tokyo_night")
    d.open_theme_settings(preview_dark=True, preview_scene=0)
    d.checkpoint("theme_preview_tokyo_night_dark")

    ime_session.set_night_mode(False)
    ime_session.set_pref(theme_id="default", theme_appearance_mode="FOLLOW_SYSTEM")
    assert d.open_harness(mode="text", clear=True).theme_id == "default"


@pytest.mark.theme
@pytest.mark.visual
def test_theme_appearance_mode(ime_session: ImeSession) -> None:
    """Issue #12: Follow System / Force Dark toggle persistence, live IME, and Settings UI luminance."""
    d, s = ime_session.start(mode="text", theme_id="catppuccin", theme_appearance_mode="FOLLOW_SYSTEM")
    assert s is not None
    assert s.theme_appearance_mode == "FOLLOW_SYSTEM"

    kb_top = s.screen_h - s.ime_inset_px + int(56 * s.density)
    kb_bot = s.screen_h - s.nav_bar_inset_px - int(12 * s.density)

    # 1. Light OS + FOLLOW_SYSTEM
    shot_ime_light = d.checkpoint("issue12_01_follow_system_light_ime")
    luma_ime_light = png_region_mean_luma(shot_ime_light, 40, kb_top, s.screen_w - 40, kb_bot)
    assert luma_ime_light > 165.0, f"Expected light IME keyboard, got luma={luma_ime_light:.1f}"

    d.open_settings()
    shot_settings_light = d.checkpoint("issue12_02_settings_follow_system_light")
    luma_settings_light = png_region_mean_luma(
        shot_settings_light, 40, int(s.screen_h * 0.25), s.screen_w - 40, int(s.screen_h * 0.70)
    )
    assert luma_settings_light > 165.0, f"Expected light SettingsActivity, got luma={luma_settings_light:.1f}"

    # 2. Switch to "强制深色" under Light OS
    assert d.tap_ui_text("外观主题", pause_s=0.7)
    assert d.tap_ui_text("强制深色", pause_s=0.5)
    d.press_back(pause_s=0.6)
    shot_settings_fd = d.checkpoint("issue12_03_settings_force_dark_under_light_os")
    luma_settings_dark = png_region_mean_luma(
        shot_settings_fd, 40, int(s.screen_h * 0.25), s.screen_w - 40, int(s.screen_h * 0.70)
    )
    assert luma_settings_dark < 85.0, f"Expected dark SettingsActivity, got luma={luma_settings_dark:.1f}"

    # 3. Live IME (composing, popup, symbol panel) renders Dark under Light OS
    s_fd = d.open_harness(mode="text", clear=True)
    assert s_fd.theme_appearance_mode == "FORCE_DARK"

    d.tap_keys("pinyin26", list("nihao"), state=s_fd)
    time.sleep(0.25)
    shot_ime_fd = d.checkpoint("issue12_04_force_dark_live_ime_composing")
    assert png_region_mean_luma(shot_ime_fd, 40, kb_top, s_fd.screen_w - 40, kb_bot) < 85.0

    d.tap_key("pinyin26", "space", state=s_fd)
    d.clear_text()
    d.long_press_slide_key(
        "pinyin26",
        "g",
        slide_dx_dp=0.0,
        hold_ms=420,
        on_popup_open=lambda: d.checkpoint("issue12_05_force_dark_live_ime_popup"),
        state=s_fd,
    )

    d.tap_key("pinyin26", "sym", state=s_fd, pause_s=0.3)
    shot_sym_fd = d.checkpoint("issue12_06_force_dark_live_ime_symbols")
    assert png_region_mean_luma(shot_sym_fd, 40, kb_top, s_fd.screen_w - 40, kb_bot) < 85.0

    # 4. HeightPreviewActivity follows Force Dark
    d.open_harness(mode="text", clear=True)
    d.open_height_preview()
    shot_height_fd = d.checkpoint("issue12_07_height_preview_force_dark")
    assert png_region_mean_luma(
        shot_height_fd, 40, int(s.screen_h * 0.25), s.screen_w - 40, int(s.screen_h * 0.60)
    ) < 85.0

    # 5. ThemeSettingsActivity Force Dark -> tap "跟随系统" switches back to Light live
    d.open_harness(mode="text", clear=True)
    d.open_theme_settings()
    shot_theme_fd = d.checkpoint("issue12_08_theme_settings_force_dark")
    assert png_region_mean_luma(
        shot_theme_fd, 40, int(s.screen_h * 0.20), s.screen_w - 40, int(s.screen_h * 0.85)
    ) < 95.0

    assert d.tap_ui_text("跟随系统", pause_s=0.5)
    shot_theme_follow = d.checkpoint("issue12_09_theme_settings_follow_system_light")
    assert png_region_mean_luma(
        shot_theme_follow, 40, int(s.screen_h * 0.20), s.screen_w - 40, int(s.screen_h * 0.85)
    ) > 155.0

    # 6. FOLLOW_SYSTEM persisted & tracks OS Light -> Dark transitions
    s_fs = d.open_harness(mode="text", clear=True)
    assert s_fs.theme_appearance_mode == "FOLLOW_SYSTEM"
    shot_back_light = d.checkpoint("issue12_10_follow_system_back_to_light_ime")
    assert png_region_mean_luma(shot_back_light, 40, kb_top, s_fs.screen_w - 40, kb_bot) > 165.0

    ime_session.set_night_mode(True)
    s_os_dark = d.open_harness(mode="text", clear=True)
    shot_os_dark = d.checkpoint("issue12_11_follow_system_os_dark_ime")
    assert png_region_mean_luma(shot_os_dark, 40, kb_top, s_os_dark.screen_w - 40, kb_bot) < 85.0

    ime_session.set_night_mode(False)
    ime_session.set_pref(theme_id="default", theme_appearance_mode="FOLLOW_SYSTEM")
    s_done = d.open_harness(mode="text", clear=True)
    assert s_done.theme_id == "default"
    assert s_done.theme_appearance_mode == "FOLLOW_SYSTEM"


@pytest.mark.visual
def test_dismiss_button(ime_session: ImeSession) -> None:
    """Issue #10: Idle toolbar dismiss chevron hit target across Light, Dark, and Solarized Dark themes."""
    d, s = ime_session.start(mode="text")
    assert s is not None and s.ime_visible
    d.checkpoint("issue10_01_dismiss_light_default")

    # 1. Tap center of 48dp dismiss button in Light mode
    CandidateBar(d, s).tap_dismiss(pause_s=0.45)
    s_hidden = d.query_state()
    assert not s_hidden.ime_visible and s_hidden.ime_inset_px == 0
    d.checkpoint("issue10_02_dismiss_hidden_light")

    # 2. Dark mode default theme (near right edge of 48dp hit target)
    ime_session.set_night_mode(True)
    s_dark = d.open_harness(mode="text", clear=True)
    assert s_dark.ime_visible
    d.checkpoint("issue10_03_dismiss_dark_default")

    bar_dark = CandidateBar(d, s_dark)
    d.tap(bar_dark.right - int(12 * s_dark.density), bar_dark.center_y, pause_s=0.45)
    s_dark_hidden = d.query_state()
    assert not s_dark_hidden.ime_visible and s_dark_hidden.ime_inset_px == 0

    # 3. Solarized Dark theme
    ime_session.set_pref(theme_id="solarized")
    s_sol = d.open_harness(mode="text", clear=True)
    assert s_sol.ime_visible
    d.checkpoint("issue10_04_dismiss_dark_solarized")

    CandidateBar(d, s_sol).tap_dismiss(pause_s=0.45)
    s_sol_hidden = d.query_state()
    assert not s_sol_hidden.ime_visible and s_sol_hidden.ime_inset_px == 0

    ime_session.set_pref(theme_id="default")
    ime_session.set_night_mode(False)


@pytest.mark.visual
@pytest.mark.luanxu17
def test_luanxu17_key_hint_alignment(ime_session: ImeSession) -> None:
    """Issue #11: Optical centering of fullwidth punctuation and aligned flick-down hints across heights/layouts."""
    d, s = ime_session.start(mode="text", chinese_mode="LUANXU_17")
    assert s is not None and s.ime_visible
    d.checkpoint("issue11_01_uniform_268dp_light")

    for key, direction in [("z", "down"), ("l", "down"), ("d", "down"), ("y", "down"), ("l", "up")]:
        d.flick_key("luanxu17_uniform", key, direction=direction, state=s)
    assert d.query_state().text == "×……_——！"

    d.flick_key("luanxu17_uniform", "m", direction="down", state=s)
    s_quote = d.query_state()
    assert s_quote.text == "×……_——！‘’"
    assert s_quote.sel_start == len("×……_——！‘")

    ime_session.set_night_mode(True)
    assert d.open_harness(mode="text", clear=True).ime_visible
    d.checkpoint("issue11_02_uniform_268dp_dark")

    ime_session.set_night_mode(False)
    ime_session.set_pref(height_portrait_dp=200)
    assert d.open_harness(mode="text", clear=True).height_portrait_dp == 200
    d.checkpoint("issue11_03_uniform_200dp_light")

    ime_session.set_pref(grid_style="SPLIT_3X3", height_portrait_dp=268)
    assert d.open_harness(mode="text", clear=True).ime_visible
    d.checkpoint("issue11_04_split_268dp_light")

    ime_session.set_pref(height_portrait_dp=200)
    assert d.open_harness(mode="text", clear=True).height_portrait_dp == 200
    d.checkpoint("issue11_05_split_200dp_light")

    ime_session.set_pref(grid_style="UNIFORM_6COL", finals_hint=False, height_portrait_dp=268)
    assert d.open_harness(mode="text", clear=True).ime_visible
    d.checkpoint("issue11_06_uniform_no_finals")


@pytest.mark.visual
@pytest.mark.settings
def test_ui_label_language(ime_session: ImeSession) -> None:
    """UiLabelLanguage preference: FOLLOW_INPUT_LAYOUT, FORCE_ENGLISH, FORCE_CHINESE, FOLLOW_SYSTEM + Settings."""
    d, s = ime_session.start(mode="text", english_auto_cap=False, ui_label_language="FOLLOW_INPUT_LAYOUT")
    assert s is not None
    assert s.ui_label_language == "FOLLOW_INPUT_LAYOUT"
    dl, dt, dr, _ = d.keyboard_deck_bounds(s)
    sym_tile0 = (dl + int((dr - dl) * (1.0 / 12.0)), dt + int(60 * s.density))

    # 1. FORCE_ENGLISH on Chinese 26-key Full Pinyin
    ime_session.set_pref(ui_label_language="FORCE_ENGLISH")
    time.sleep(0.35)
    assert d.query_state().ui_label_language == "FORCE_ENGLISH"
    d.checkpoint("uilang_01_cn_force_en")
    d.tap_key("pinyin26", "sym", state=s, pause_s=0.45)
    d.checkpoint("uilang_02_cn_sym_force_en")
    d.tap(*sym_tile0, pause_s=0.3)
    assert d.query_state().text == "，"
    d.tap_key("pinyin26", "123", state=s, pause_s=0.35)
    d.checkpoint("uilang_03_numpad_force_en")
    d.tap_key("numpad9", "return", state=s, pause_s=0.3)

    # 2. FORCE_CHINESE on English 26-key
    ime_session.switch_to_english(s, english_layout="en_qwerty26", pause_s=0.3)
    ime_session.set_pref(ui_label_language="FORCE_CHINESE")
    time.sleep(0.35)
    d.checkpoint("uilang_04_en26_force_cn")
    d.tap_key("en_qwerty26", "sym", state=s, pause_s=0.45)
    d.checkpoint("uilang_05_en26_sym_force_cn")
    d.tap(*sym_tile0, pause_s=0.3)
    assert d.query_state().text == "，,"
    d.tap_key("en_qwerty26", "123", state=s, pause_s=0.35)
    d.checkpoint("uilang_06_numpad_force_cn")
    d.tap_key("numpad9", "return", state=s, pause_s=0.3)

    # 3. FOLLOW_SYSTEM (en-US emulator) on Chinese Luanxu 17
    ime_session.switch_to_chinese(s, from_layout="en_qwerty26", pause_s=0.3)
    ime_session.set_pref(ui_label_language="FOLLOW_SYSTEM")
    time.sleep(0.35)
    d.checkpoint("uilang_07_lx17_follow_system_en")

    # 4. GeneralSettingsActivity renders the 4-option UI label language card
    d.open_settings()
    assert d.tap_ui_text("通用与剪贴板", pause_s=0.6)
    time.sleep(0.4)
    d.checkpoint("uilang_08_settings_card")
    d.press_back(pause_s=0.3)
    d.press_back(pause_s=0.4)
