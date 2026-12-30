"""Host-only unit tests for HarnessState JSON parsing and package constants."""
from __future__ import annotations

from yaime_e2e.driver.models import IME_ID, PKG, ROOT_DIR, HarnessState


def test_root_dir_points_to_repo_root() -> None:
    assert (ROOT_DIR / "settings.gradle.kts").exists()
    assert (ROOT_DIR / "pyproject.toml").exists()
    assert PKG == "info.genzj.yaime"
    assert IME_ID == "info.genzj.yaime/.ime.YaImeService"


def test_harness_state_from_json_defaults() -> None:
    st = HarnessState.from_json({})
    assert st.mode == "text"
    assert st.text == ""
    assert st.ime_visible is False
    assert st.screen_w == 1080
    assert st.screen_h == 2400
    assert st.chinese_mode == "FULL_PINYIN_26"
    assert st.setup_wizard_completed is False
    assert st.grid_style == "UNIFORM_6COL"
    assert st.english_mode == "QWERTY_26"
    assert st.height_portrait_dp == 268
    assert st.primary_rect is None
    assert st.secondary_rect is None


def test_harness_state_from_json_full_payload_and_rects() -> None:
    st = HarnessState.from_json(
        {
            "mode": "multi_focus",
            "text": "中国",
            "selStart": 2,
            "selEnd": 2,
            "imeVisible": True,
            "imeInsetPx": 980,
            "navBarInsetPx": 63,
            "statusBarInsetPx": 118,
            "screenW": 1080,
            "screenH": 2400,
            "density": 2.625,
            "gridStyle": "SPLIT_3X3",
            "finalsHint": False,
            "englishMode": "T9_9",
            "englishAutoCap": False,
            "uiLabelLanguage": "FORCE_ENGLISH",
            "heightPortraitDp": 220,
            "themeId": "tokyo_night",
            "themeAppearanceMode": "FORCE_DARK",
            "clipboardTtlDays": 30,
            "clipboardActiveCount": 3,
            "clipboardPinnedCount": 1,
            "clipboardActiveTop": "Hello",
            "clipboardPinnedTop": "Pinned",
            "secondaryText": "sec",
            "focusedField": "secondary",
            "lastSubmittedText": "中国",
            "primaryRect": [10, 20, 300, 120],
            "secondaryRect": [10, 140, 300, 240],
            "submitRect": [10, 260, 150, 320],
            "submitClearRect": [160, 260, 300, 320],
        }
    )
    assert st.mode == "multi_focus"
    assert st.text == "中国"
    assert st.grid_style == "SPLIT_3X3"
    assert st.finals_hint is False
    assert st.english_mode == "T9_9"
    assert st.english_auto_cap is False
    assert st.theme_id == "tokyo_night"
    assert st.clipboard_ttl_days == 30
    assert st.primary_rect == (10, 20, 300, 120)
    assert st.submit_clear_rect == (160, 260, 300, 320)


def test_harness_state_ignores_malformed_rect() -> None:
    st = HarnessState.from_json({"primaryRect": [1, 2], "secondaryRect": "bad"})
    assert st.primary_rect is None
    assert st.secondary_rect is None
